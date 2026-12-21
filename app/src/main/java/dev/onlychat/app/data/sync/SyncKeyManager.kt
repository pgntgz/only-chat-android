package dev.onlychat.app.data.sync

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import dev.onlychat.app.data.backup.Argon2Params
import dev.onlychat.app.data.backup.OcbCrypto
import dev.onlychat.app.data.backup.OcbCryptoException
import dev.onlychat.app.data.backup.OcbHeader
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Arrays
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

interface LocalSecretBox {
    fun seal(plain: ByteArray): ByteArray
    fun unseal(blob: ByteArray): ByteArray
    fun reset()
}

/**
 * Local convenience cache backed by Android Keystore AES-256-GCM.
 *
 * Explicitly does NOT require user authentication or invalidate on biometric enrollment so
 * ordinary lock-screen changes never break local cache. Even on full ROM flash / Keystore wipe,
 * callers catch [GeneralSecurityException] and degrade cleanly to [SyncAuthState.LOCKED_NEEDS_PASSPHRASE].
 */
class AndroidKeystoreSecretBox(
    private val alias: String = "onlychat_sync_cache_v1"
) : LocalSecretBox {

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(false)
            .setInvalidatedByBiometricEnrollment(false)
            .build()
        gen.init(spec)
        return gen.generateKey()
    }

    override fun seal(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ct = cipher.doFinal(plain)
        return ByteArray(1 + iv.size + ct.size).apply {
            this[0] = iv.size.toByte()
            System.arraycopy(iv, 0, this, 1, iv.size)
            System.arraycopy(ct, 0, this, 1 + iv.size, ct.size)
        }
    }

    override fun unseal(blob: ByteArray): ByteArray {
        if (blob.size < 14) throw GeneralSecurityException("Invalid sealed blob length")
        val ivLen = blob[0].toInt() and 0xFF
        if (ivLen !in 12..16 || 1 + ivLen >= blob.size) {
            throw GeneralSecurityException("Invalid sealed blob IV length")
        }
        val iv = blob.copyOfRange(1, 1 + ivLen)
        val ct = blob.copyOfRange(1 + ivLen, blob.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(ct)
    }

    override fun reset() {
        runCatching {
            val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            if (ks.containsAlias(alias)) {
                ks.deleteEntry(alias)
            }
        }
    }

    private companion object {
        const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    }
}

/**
 * Pure Kotlin zero-knowledge DEK envelope crypto:
 * - DEK wrapped by Argon2id-derived KEK in remote `vault.json` (single source of truth).
 * - Per-object subkey derived with HKDF-SHA256 using `info = "onlychat-sync-v1:<canonicalPath>"`.
 * - Every encrypted object authenticates `canonicalPath` as GCM AAD (prevents swap attacks).
 */
object SyncCryptoEnvelope {
    private const val DEK_SIZE = 32
    private const val NONCE_SIZE = 12
    private const val TAG_BITS = 128
    private val rng = SecureRandom()

    fun generateDek(): ByteArray = ByteArray(DEK_SIZE).also(rng::nextBytes)

    fun wrapDek(
        dek: ByteArray,
        passphrase: CharArray,
        params: Argon2Params = Argon2Params()
    ): SyncVaultManifest {
        val header = OcbCrypto.newArgon2Header(params)
        val kek = OcbCrypto.deriveKey(passphrase, header)
        val nonce = ByteArray(NONCE_SIZE).also(rng::nextBytes)
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(kek, "AES"), GCMParameterSpec(TAG_BITS, nonce))
            cipher.updateAAD("onlychat-sync-vault-v1".toByteArray(StandardCharsets.UTF_8))
            val wrapped = cipher.doFinal(dek)
            val b64 = Base64.getEncoder()
            SyncVaultManifest(
                formatVersion = 1,
                e2ee = true,
                memKiB = params.memKiB,
                iterations = params.iterations,
                parallelism = params.parallelism,
                saltBase64 = b64.encodeToString(header.salt),
                nonceBase64 = b64.encodeToString(nonce),
                wrappedDekBase64 = b64.encodeToString(wrapped),
                createdAtMs = System.currentTimeMillis()
            )
        } finally {
            Arrays.fill(kek, 0.toByte())
        }
    }

    fun unwrapDek(manifest: SyncVaultManifest, passphrase: CharArray): ByteArray {
        if (!manifest.e2ee) throw OcbCryptoException("远端仓库未启用端到端加密")
        val b64 = Base64.getDecoder()
        val salt = b64.decode(manifest.saltBase64)
        val nonce = b64.decode(manifest.nonceBase64)
        val wrapped = b64.decode(manifest.wrappedDekBase64)
        val header = OcbHeader(
            version = OcbCrypto.VERSION_1,
            cipher = OcbCrypto.CIPHER_AES_256_GCM_STREAM,
            kdf = OcbCrypto.KDF_ARGON2ID,
            flags = 0,
            param1 = manifest.memKiB,
            param2 = manifest.iterations,
            param3 = manifest.parallelism,
            salt = salt,
            noncePrefix = ByteArray(OcbCrypto.NONCE_PREFIX_SIZE)
        )
        // Re-validate Argon2id DoS bounds via parseHeader
        OcbCrypto.parseHeader(header.toBytes())
        val kek = OcbCrypto.deriveKey(passphrase, header)
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(kek, "AES"), GCMParameterSpec(TAG_BITS, nonce))
            cipher.updateAAD("onlychat-sync-vault-v1".toByteArray(StandardCharsets.UTF_8))
            cipher.doFinal(wrapped)
        } catch (e: GeneralSecurityException) {
            throw OcbCryptoException("同步口令错误或 vault.json 已损坏", e)
        } finally {
            Arrays.fill(kek, 0.toByte())
        }
    }

    /** RFC 5869 HKDF-SHA256 extract-then-expand producing a 32-byte per-object subkey. */
    fun deriveObjectKey(dek: ByteArray, canonicalPath: String): ByteArray {
        val info = "onlychat-sync-v1:$canonicalPath".toByteArray(StandardCharsets.UTF_8)
        val salt = ByteArray(32) // all-zero salt per RFC 5869 §2.2
        val prk = hmacSha256(salt, dek)
        return try {
            hmacSha256(prk, info + byteArrayOf(0x01))
        } finally {
            Arrays.fill(prk, 0.toByte())
        }
    }

    fun encryptObject(dek: ByteArray, canonicalPath: String, plaintext: ByteArray): ByteArray {
        val subkey = deriveObjectKey(dek, canonicalPath)
        val nonce = ByteArray(NONCE_SIZE).also(rng::nextBytes)
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(subkey, "AES"), GCMParameterSpec(TAG_BITS, nonce))
            cipher.updateAAD(canonicalPath.toByteArray(StandardCharsets.UTF_8))
            val ct = cipher.doFinal(plaintext)
            ByteArray(NONCE_SIZE + ct.size).apply {
                System.arraycopy(nonce, 0, this, 0, NONCE_SIZE)
                System.arraycopy(ct, 0, this, NONCE_SIZE, ct.size)
            }
        } finally {
            Arrays.fill(subkey, 0.toByte())
        }
    }

    fun decryptObject(dek: ByteArray, canonicalPath: String, payload: ByteArray): ByteArray {
        if (payload.size < NONCE_SIZE + 16) {
            throw OcbCryptoException("远端加密对象长度非法：$canonicalPath")
        }
        val subkey = deriveObjectKey(dek, canonicalPath)
        val nonce = payload.copyOfRange(0, NONCE_SIZE)
        val ct = payload.copyOfRange(NONCE_SIZE, payload.size)
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(subkey, "AES"), GCMParameterSpec(TAG_BITS, nonce))
            cipher.updateAAD(canonicalPath.toByteArray(StandardCharsets.UTF_8))
            cipher.doFinal(ct)
        } catch (e: GeneralSecurityException) {
            throw OcbCryptoException("远端对象解密校验失败：$canonicalPath", e)
        } finally {
            Arrays.fill(subkey, 0.toByte())
        }
    }

    private fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }
}

/**
 * Manages non-secret [SyncConfig] alongside Keystore-cached DEK & credentials with
 * ROM-flash / Keystore-reset graceful degradation to [SyncAuthState.LOCKED_NEEDS_PASSPHRASE].
 */
class SyncKeyManager(
    context: Context,
    private val secretBox: LocalSecretBox = AndroidKeystoreSecretBox()
) {
    private val prefs = context.getSharedPreferences("onlychat_sync_prefs", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _config = MutableStateFlow(loadConfig())
    val config: StateFlow<SyncConfig> = _config.asStateFlow()

    private val _authState = MutableStateFlow(evaluateInitialAuthState())
    val authState: StateFlow<SyncAuthState> = _authState.asStateFlow()

    private val _lastSyncSummary = MutableStateFlow(prefs.getString(KEY_LAST_SUMMARY, "").orEmpty())
    val lastSyncSummary: StateFlow<String> = _lastSyncSummary.asStateFlow()

    private fun loadConfig(): SyncConfig {
        val raw = prefs.getString(KEY_CONFIG_JSON, "").orEmpty()
        val parsed = if (raw.isNotBlank()) {
            runCatching { json.decodeFromString<SyncConfig>(raw) }.getOrNull()
        } else null
        val base = parsed ?: SyncConfig()
        if (base.deviceId.isBlank()) {
            val withId = base.copy(
                deviceId = UUID.randomUUID().toString().replace("-", "").take(12),
                deviceName = android.os.Build.MODEL.orEmpty().ifBlank { "Android" }
            )
            prefs.edit().putString(KEY_CONFIG_JSON, json.encodeToString(withId)).apply()
            return withId
        }
        return base
    }

    fun saveConfig(next: SyncConfig) {
        val normalized = if (next.deviceId.isBlank()) {
            next.copy(deviceId = _config.value.deviceId)
        } else next
        _config.value = normalized
        prefs.edit().putString(KEY_CONFIG_JSON, json.encodeToString(normalized)).apply()
        refreshAuthState()
    }

    private fun evaluateInitialAuthState(): SyncAuthState {
        val cfg = _config.value
        if (cfg.backendType == SyncBackendType.NONE) return SyncAuthState.UNCONFIGURED
        if (!cfg.e2eeEnabled) return SyncAuthState.PLAINTEXT_READY
        val cachedDek = readCachedDekOrDegrade()
        return if (cachedDek != null) SyncAuthState.UNLOCKED else SyncAuthState.LOCKED_NEEDS_PASSPHRASE
    }

    fun refreshAuthState() {
        _authState.value = evaluateInitialAuthState()
    }

    fun saveSecrets(secrets: SyncSecrets) {
        runCatching {
            val sealed = secretBox.seal(json.encodeToString(secrets).toByteArray(StandardCharsets.UTF_8))
            prefs.edit().putString(KEY_SEALED_SECRETS, Base64.getEncoder().encodeToString(sealed)).apply()
        }.onFailure {
            // Reset broken Keystore alias cleanly
            secretBox.reset()
        }
    }

    fun loadSecretsOrNull(): SyncSecrets? {
        val raw = prefs.getString(KEY_SEALED_SECRETS, "").orEmpty()
        if (raw.isBlank()) return SyncSecrets()
        return try {
            val plain = secretBox.unseal(Base64.getDecoder().decode(raw))
            json.decodeFromString<SyncSecrets>(String(plain, StandardCharsets.UTF_8))
        } catch (_: Exception) {
            handleKeystoreInvalidated()
            null
        }
    }

    fun cacheUnlockedDek(dek: ByteArray) {
        runCatching {
            val sealed = secretBox.seal(dek)
            prefs.edit().putString(KEY_SEALED_DEK, Base64.getEncoder().encodeToString(sealed)).apply()
            _authState.value = SyncAuthState.UNLOCKED
        }.onFailure {
            secretBox.reset()
            _authState.value = SyncAuthState.LOCKED_NEEDS_PASSPHRASE
        }
    }

    fun readCachedDekOrDegrade(): ByteArray? {
        val raw = prefs.getString(KEY_SEALED_DEK, "").orEmpty()
        if (raw.isBlank()) return null
        return try {
            secretBox.unseal(Base64.getDecoder().decode(raw))
        } catch (_: Exception) {
            handleKeystoreInvalidated()
            null
        }
    }

    fun clearCachedDek() {
        prefs.edit().remove(KEY_SEALED_DEK).apply()
        refreshAuthState()
    }

    fun handleKeystoreInvalidated() {
        secretBox.reset()
        prefs.edit()
            .remove(KEY_SEALED_DEK)
            .remove(KEY_SEALED_SECRETS)
            .apply()
        val cfg = _config.value
        _authState.value = when {
            cfg.backendType == SyncBackendType.NONE -> SyncAuthState.UNCONFIGURED
            !cfg.e2eeEnabled -> SyncAuthState.PLAINTEXT_READY
            else -> SyncAuthState.LOCKED_NEEDS_PASSPHRASE
        }
    }

    fun recordLastSummary(summary: String) {
        _lastSyncSummary.value = summary
        prefs.edit().putString(KEY_LAST_SUMMARY, summary).apply()
    }

    fun getLastAutoSyncAtMs(): Long = prefs.getLong(KEY_LAST_AUTO_SYNC_MS, 0L)

    fun setLastAutoSyncAtMs(ts: Long) {
        prefs.edit().putLong(KEY_LAST_AUTO_SYNC_MS, ts).apply()
    }

    private companion object {
        const val KEY_CONFIG_JSON = "sync_config_json"
        const val KEY_SEALED_DEK = "sync_sealed_dek"
        const val KEY_SEALED_SECRETS = "sync_sealed_secrets"
        const val KEY_LAST_SUMMARY = "sync_last_summary"
        const val KEY_LAST_AUTO_SYNC_MS = "sync_last_auto_sync_ms"
    }
}
