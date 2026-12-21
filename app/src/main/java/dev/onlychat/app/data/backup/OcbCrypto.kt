package dev.onlychat.app.data.backup

import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.PushbackInputStream
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Arrays
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class Argon2Params(
    val memKiB: Int = OcbCrypto.DEFAULT_ARGON2_MEM_KIB,
    val iterations: Int = OcbCrypto.DEFAULT_ARGON2_ITERATIONS,
    val parallelism: Int = OcbCrypto.DEFAULT_ARGON2_PARALLELISM
)

data class OcbHeader(
    val version: Byte,
    val cipher: Byte,
    val kdf: Byte,
    val flags: Byte,
    val param1: Int,
    val param2: Int,
    val param3: Int,
    val salt: ByteArray,
    val noncePrefix: ByteArray,
    val reserved: Byte = 0
) {
    fun toBytes(): ByteArray {
        val buf = ByteBuffer.allocate(OcbCrypto.HEADER_SIZE)
        buf.put(OcbCrypto.MAGIC)
        buf.put(version)
        buf.put(cipher)
        buf.put(kdf)
        buf.put(flags)
        buf.putInt(param1)
        buf.putInt(param2)
        buf.putInt(param3)
        buf.put(salt)
        buf.put(noncePrefix)
        buf.put(reserved)
        return buf.array()
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is OcbHeader) return false
        return version == other.version &&
            cipher == other.cipher &&
            kdf == other.kdf &&
            flags == other.flags &&
            param1 == other.param1 &&
            param2 == other.param2 &&
            param3 == other.param3 &&
            salt.contentEquals(other.salt) &&
            noncePrefix.contentEquals(other.noncePrefix) &&
            reserved == other.reserved
    }

    override fun hashCode(): Int {
        var result = version.toInt()
        result = 31 * result + cipher
        result = 31 * result + kdf
        result = 31 * result + flags
        result = 31 * result + param1
        result = 31 * result + param2
        result = 31 * result + param3
        result = 31 * result + salt.contentHashCode()
        result = 31 * result + noncePrefix.contentHashCode()
        result = 31 * result + reserved
        return result
    }
}

class OcbCryptoException(message: String, cause: Throwable? = null) : IOException(message, cause)

object OcbCrypto {
    val MAGIC: ByteArray = byteArrayOf('O'.code.toByte(), 'C'.code.toByte(), 'B'.code.toByte(), 'E'.code.toByte())
    const val HEADER_SIZE = 44
    const val VERSION_1: Byte = 0x01
    const val CIPHER_AES_256_GCM_STREAM: Byte = 0x01
    const val KDF_PBKDF2_SHA256: Byte = 0x01
    const val KDF_ARGON2ID: Byte = 0x02

    const val SALT_SIZE = 16
    const val NONCE_PREFIX_SIZE = 7
    const val NONCE_SIZE = 12
    const val GCM_TAG_BITS = 128
    const val GCM_TAG_BYTES = 16
    const val KEY_SIZE = 32
    const val CHUNK_SIZE = 65_536

    // Tuned for Android ART heap safety & <1.5s unlock on pure-Java Argon2id
    const val DEFAULT_ARGON2_MEM_KIB = 32_768
    const val DEFAULT_ARGON2_ITERATIONS = 3
    const val DEFAULT_ARGON2_PARALLELISM = 1

    const val MIN_ARGON2_MEM_KIB = 1_024
    const val MAX_ARGON2_MEM_KIB = 131_072
    const val MIN_ARGON2_ITERATIONS = 1
    const val MAX_ARGON2_ITERATIONS = 16
    const val MIN_ARGON2_PARALLELISM = 1
    const val MAX_ARGON2_PARALLELISM = 4

    const val DEFAULT_PBKDF2_ITERATIONS = 310_000
    const val MIN_PBKDF2_ITERATIONS = 10_000
    const val MAX_PBKDF2_ITERATIONS = 2_000_000

    private val secureRandom = SecureRandom()

    fun newArgon2Header(params: Argon2Params = Argon2Params()): OcbHeader {
        validateArgon2Params(params.memKiB, params.iterations, params.parallelism)
        val salt = ByteArray(SALT_SIZE).also(secureRandom::nextBytes)
        val noncePrefix = ByteArray(NONCE_PREFIX_SIZE).also(secureRandom::nextBytes)
        return OcbHeader(
            version = VERSION_1,
            cipher = CIPHER_AES_256_GCM_STREAM,
            kdf = KDF_ARGON2ID,
            flags = 0,
            param1 = params.memKiB,
            param2 = params.iterations,
            param3 = params.parallelism,
            salt = salt,
            noncePrefix = noncePrefix,
            reserved = 0
        )
    }

    fun newPbkdf2Header(iterations: Int = DEFAULT_PBKDF2_ITERATIONS): OcbHeader {
        if (iterations !in MIN_PBKDF2_ITERATIONS..MAX_PBKDF2_ITERATIONS) {
            throw OcbCryptoException("PBKDF2 迭代次数越界：$iterations")
        }
        val salt = ByteArray(SALT_SIZE).also(secureRandom::nextBytes)
        val noncePrefix = ByteArray(NONCE_PREFIX_SIZE).also(secureRandom::nextBytes)
        return OcbHeader(
            version = VERSION_1,
            cipher = CIPHER_AES_256_GCM_STREAM,
            kdf = KDF_PBKDF2_SHA256,
            flags = 0,
            param1 = iterations,
            param2 = 0,
            param3 = 0,
            salt = salt,
            noncePrefix = noncePrefix,
            reserved = 0
        )
    }

    fun parseHeader(bytes: ByteArray): OcbHeader {
        if (bytes.size != HEADER_SIZE) {
            throw OcbCryptoException("OCBE 文件头长度无效：${bytes.size}")
        }
        for (i in MAGIC.indices) {
            if (bytes[i] != MAGIC[i]) {
                throw OcbCryptoException("不是有效的 OCBE 加密备份文件（Magic 不匹配）")
            }
        }
        val buf = ByteBuffer.wrap(bytes, 4, HEADER_SIZE - 4)
        val version = buf.get()
        if (version != VERSION_1) {
            throw OcbCryptoException("不支持的 OCBE 容器版本：$version")
        }
        val cipher = buf.get()
        if (cipher != CIPHER_AES_256_GCM_STREAM) {
            throw OcbCryptoException("不支持的加密算法标识：$cipher")
        }
        val kdf = buf.get()
        val flags = buf.get()
        val param1 = buf.getInt()
        val param2 = buf.getInt()
        val param3 = buf.getInt()
        val salt = ByteArray(SALT_SIZE).also { buf.get(it) }
        val noncePrefix = ByteArray(NONCE_PREFIX_SIZE).also { buf.get(it) }
        val reserved = buf.get()

        when (kdf) {
            KDF_ARGON2ID -> validateArgon2Params(param1, param2, param3)
            KDF_PBKDF2_SHA256 -> {
                if (param1 !in MIN_PBKDF2_ITERATIONS..MAX_PBKDF2_ITERATIONS) {
                    throw OcbCryptoException("PBKDF2 参数超出安全范围：$param1")
                }
            }
            else -> throw OcbCryptoException("不支持的 KDF 算法标识：$kdf")
        }

        return OcbHeader(
            version = version,
            cipher = cipher,
            kdf = kdf,
            flags = flags,
            param1 = param1,
            param2 = param2,
            param3 = param3,
            salt = salt,
            noncePrefix = noncePrefix,
            reserved = reserved
        )
    }

    private fun validateArgon2Params(memKiB: Int, iterations: Int, parallelism: Int) {
        if (memKiB !in MIN_ARGON2_MEM_KIB..MAX_ARGON2_MEM_KIB) {
            throw OcbCryptoException("Argon2id 内存参数超出安全范围：${memKiB} KiB")
        }
        if (iterations !in MIN_ARGON2_ITERATIONS..MAX_ARGON2_ITERATIONS) {
            throw OcbCryptoException("Argon2id 迭代参数超出安全范围：$iterations")
        }
        if (parallelism !in MIN_ARGON2_PARALLELISM..MAX_ARGON2_PARALLELISM) {
            throw OcbCryptoException("Argon2id 并行参数超出安全范围：$parallelism")
        }
    }

    fun isOcbeMagic(pushback: PushbackInputStream): Boolean {
        val peek = ByteArray(4)
        var read = 0
        while (read < 4) {
            val n = pushback.read(peek, read, 4 - read)
            if (n <= 0) break
            read += n
        }
        if (read > 0) {
            pushback.unread(peek, 0, read)
        }
        return read == 4 && peek.contentEquals(MAGIC)
    }

    fun deriveKey(passphrase: CharArray, header: OcbHeader): ByteArray {
        return when (header.kdf) {
            KDF_ARGON2ID -> {
                validateArgon2Params(header.param1, header.param2, header.param3)
                val pwBytes = charsToUtf8Bytes(passphrase)
                try {
                    val params = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                        .withVersion(Argon2Parameters.ARGON2_VERSION_13)
                        .withSalt(header.salt)
                        .withMemoryAsKB(header.param1)
                        .withIterations(header.param2)
                        .withParallelism(header.param3)
                        .build()
                    val gen = Argon2BytesGenerator()
                    gen.init(params)
                    val out = ByteArray(KEY_SIZE)
                    gen.generateBytes(pwBytes, out, 0, out.size)
                    out
                } finally {
                    Arrays.fill(pwBytes, 0.toByte())
                }
            }
            KDF_PBKDF2_SHA256 -> {
                if (header.param1 !in MIN_PBKDF2_ITERATIONS..MAX_PBKDF2_ITERATIONS) {
                    throw OcbCryptoException("PBKDF2 参数超出安全范围：${header.param1}")
                }
                val spec = PBEKeySpec(passphrase, header.salt, header.param1, KEY_SIZE * 8)
                try {
                    val skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    skf.generateSecret(spec).encoded
                } finally {
                    spec.clearPassword()
                }
            }
            else -> throw OcbCryptoException("不支持的 KDF：${header.kdf}")
        }
    }

    internal fun buildChunkNonce(noncePrefix: ByteArray, chunkIndex: Int, isFinal: Boolean): ByteArray {
        val nonce = ByteArray(NONCE_SIZE)
        System.arraycopy(noncePrefix, 0, nonce, 0, NONCE_PREFIX_SIZE)
        nonce[7] = (chunkIndex ushr 24).toByte()
        nonce[8] = (chunkIndex ushr 16).toByte()
        nonce[9] = (chunkIndex ushr 8).toByte()
        nonce[10] = chunkIndex.toByte()
        nonce[11] = if (isFinal) 0x01 else 0x00
        return nonce
    }

    internal fun buildChunkAad(headerBytes: ByteArray, chunkIndex: Int, isFinal: Boolean): ByteArray {
        val aad = ByteArray(HEADER_SIZE + 5)
        System.arraycopy(headerBytes, 0, aad, 0, HEADER_SIZE)
        aad[HEADER_SIZE] = (chunkIndex ushr 24).toByte()
        aad[HEADER_SIZE + 1] = (chunkIndex ushr 16).toByte()
        aad[HEADER_SIZE + 2] = (chunkIndex ushr 8).toByte()
        aad[HEADER_SIZE + 3] = chunkIndex.toByte()
        aad[HEADER_SIZE + 4] = if (isFinal) 0x01 else 0x00
        return aad
    }

    internal fun writeIntBe(out: OutputStream, value: Int) {
        out.write((value ushr 24) and 0xFF)
        out.write((value ushr 16) and 0xFF)
        out.write((value ushr 8) and 0xFF)
        out.write(value and 0xFF)
    }

    internal fun readFully(input: InputStream, dst: ByteArray, offset: Int, len: Int): Boolean {
        var total = 0
        while (total < len) {
            val n = input.read(dst, offset + total, len - total)
            if (n < 0) {
                if (total == 0) return false
                throw EOFException("加密流意外截断（期望 $len 字节，实际仅读取 $total 字节）")
            }
            total += n
        }
        return true
    }

    private fun charsToUtf8Bytes(chars: CharArray): ByteArray {
        val bb = StandardCharsets.UTF_8.encode(CharBuffer.wrap(chars))
        val out = ByteArray(bb.remaining())
        bb.get(out)
        if (bb.hasArray()) {
            Arrays.fill(bb.array(), 0.toByte())
        }
        return out
    }
}

/**
 * Streaming AES-256-GCM chunked encryptor writing OCBE v1 framing directly to [delegate].
 * Constant memory (~128 KiB), zero temporary plaintext file on disk.
 */
class OcbEncryptOutputStream(
    private val delegate: OutputStream,
    passphrase: CharArray,
    private val header: OcbHeader = OcbCrypto.newArgon2Header(),
    private val closeDelegate: Boolean = true
) : OutputStream() {

    private val headerBytes: ByteArray = header.toBytes()
    private val keyBytes: ByteArray = OcbCrypto.deriveKey(passphrase, header)
    private val keySpec = SecretKeySpec(keyBytes, "AES")
    private val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    private val chunkBuffer = ByteArray(OcbCrypto.CHUNK_SIZE)
    private var buffered = 0
    private var chunkIndex = 0
    private var headerWritten = false
    private var closed = false

    private fun ensureHeaderWritten() {
        if (!headerWritten) {
            delegate.write(headerBytes)
            headerWritten = true
        }
    }

    override fun write(b: Int) {
        ensureOpen()
        if (buffered == chunkBuffer.size) {
            emitChunk(isFinal = false)
        }
        chunkBuffer[buffered++] = b.toByte()
    }

    override fun write(b: ByteArray, off: Int, len: Int) {
        ensureOpen()
        if (off < 0 || len < 0 || off + len > b.size) {
            throw IndexOutOfBoundsException()
        }
        var pos = off
        var remaining = len
        while (remaining > 0) {
            if (buffered == chunkBuffer.size) {
                emitChunk(isFinal = false)
            }
            val copy = minOf(remaining, chunkBuffer.size - buffered)
            System.arraycopy(b, pos, chunkBuffer, buffered, copy)
            buffered += copy
            pos += copy
            remaining -= copy
        }
    }

    override fun flush() {
        ensureOpen()
        delegate.flush()
    }

    override fun close() {
        if (closed) return
        closed = true
        try {
            // Always emit a final chunk (even for 0-byte streams) bound to isFinal=0x01
            emitChunk(isFinal = true)
            delegate.flush()
        } finally {
            Arrays.fill(keyBytes, 0.toByte())
            Arrays.fill(chunkBuffer, 0.toByte())
            if (closeDelegate) {
                delegate.close()
            }
        }
    }

    private fun emitChunk(isFinal: Boolean) {
        ensureHeaderWritten()
        val nonce = OcbCrypto.buildChunkNonce(header.noncePrefix, chunkIndex, isFinal)
        val aad = OcbCrypto.buildChunkAad(headerBytes, chunkIndex, isFinal)
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, GCMParameterSpec(OcbCrypto.GCM_TAG_BITS, nonce))
        cipher.updateAAD(aad)
        val encrypted = cipher.doFinal(chunkBuffer, 0, buffered)
        OcbCrypto.writeIntBe(delegate, encrypted.size)
        delegate.write(encrypted)
        buffered = 0
        chunkIndex++
    }

    private fun ensureOpen() {
        if (closed) throw IOException("OcbEncryptOutputStream 已关闭")
    }
}

/**
 * Streaming AES-256-GCM chunked decryptor reading OCBE v1 framing directly from [source].
 * Uses 1-byte lookahead to authenticate the final frame with `isFinal = 0x01` and reject truncation.
 */
class OcbDecryptInputStream(
    source: InputStream,
    passphrase: CharArray,
    private val closeSource: Boolean = true
) : InputStream() {

    private val pushback = PushbackInputStream(source, 1)
    val header: OcbHeader
    private val headerBytes = ByteArray(OcbCrypto.HEADER_SIZE)
    private val keyBytes: ByteArray
    private val keySpec: SecretKeySpec
    private val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    private val lenBuf = ByteArray(4)

    private var plainChunk = ByteArray(0)
    private var plainPos = 0
    private var chunkIndex = 0
    private var finished = false
    private var closed = false

    init {
        val ok = OcbCrypto.readFully(pushback, headerBytes, 0, OcbCrypto.HEADER_SIZE)
        if (!ok) {
            throw OcbCryptoException("加密文件为空或缺少 OCBE 文件头")
        }
        header = OcbCrypto.parseHeader(headerBytes)
        keyBytes = OcbCrypto.deriveKey(passphrase, header)
        keySpec = SecretKeySpec(keyBytes, "AES")
    }

    override fun read(): Int {
        ensureOpen()
        if (plainPos >= plainChunk.size) {
            if (!loadNextChunk()) return -1
        }
        return plainChunk[plainPos++].toInt() and 0xFF
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        ensureOpen()
        if (len == 0) return 0
        if (off < 0 || len < 0 || off + len > b.size) {
            throw IndexOutOfBoundsException()
        }
        if (plainPos >= plainChunk.size) {
            if (!loadNextChunk()) return -1
        }
        val available = plainChunk.size - plainPos
        val toCopy = minOf(len, available)
        System.arraycopy(plainChunk, plainPos, b, off, toCopy)
        plainPos += toCopy
        return toCopy
    }

    override fun close() {
        if (closed) return
        closed = true
        Arrays.fill(keyBytes, 0.toByte())
        Arrays.fill(plainChunk, 0.toByte())
        if (closeSource) {
            pushback.close()
        }
    }

    private fun loadNextChunk(): Boolean {
        while (true) {
            if (finished) return false
            val hasLen = OcbCrypto.readFully(pushback, lenBuf, 0, 4)
            if (!hasLen) {
                throw OcbCryptoException("加密文件被截断：缺少结尾数据块")
            }
            val frameLen = ByteBuffer.wrap(lenBuf).int
            if (frameLen < OcbCrypto.GCM_TAG_BYTES || frameLen > OcbCrypto.CHUNK_SIZE + OcbCrypto.GCM_TAG_BYTES) {
                throw OcbCryptoException("加密数据块长度非法：$frameLen")
            }
            val frame = ByteArray(frameLen)
            OcbCrypto.readFully(pushback, frame, 0, frameLen)

            // Look ahead 1 byte to know whether this is the final frame
            val nextByte = pushback.read()
            val isFinal = if (nextByte == -1) {
                true
            } else {
                pushback.unread(nextByte)
                false
            }

            val nonce = OcbCrypto.buildChunkNonce(header.noncePrefix, chunkIndex, isFinal)
            val aad = OcbCrypto.buildChunkAad(headerBytes, chunkIndex, isFinal)
            try {
                cipher.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(OcbCrypto.GCM_TAG_BITS, nonce))
                cipher.updateAAD(aad)
                plainChunk = cipher.doFinal(frame)
            } catch (e: GeneralSecurityException) {
                throw OcbCryptoException("解密失败：口令错误、文件已篡改或已截断", e)
            }
            plainPos = 0
            chunkIndex++
            if (isFinal) finished = true
            if (plainChunk.isNotEmpty() || isFinal) {
                return plainChunk.isNotEmpty()
            }
        }
    }

    private fun ensureOpen() {
        if (closed) throw IOException("OcbDecryptInputStream 已关闭")
    }
}
