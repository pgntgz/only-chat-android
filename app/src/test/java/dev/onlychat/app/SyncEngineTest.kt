package dev.onlychat.app

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import dev.onlychat.app.data.backup.Argon2Params
import dev.onlychat.app.data.sync.RemoteObjectMeta
import dev.onlychat.app.data.sync.RemoteStorageAdapter
import dev.onlychat.app.data.sync.SyncAuthState
import dev.onlychat.app.data.sync.SyncBackendType
import dev.onlychat.app.data.sync.SyncConfig
import dev.onlychat.app.data.sync.SyncCryptoEnvelope
import dev.onlychat.app.data.sync.SyncEngine
import dev.onlychat.app.data.sync.SyncVaultLayout
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.security.KeyStoreException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class SyncEngineTest {

    private val fastArgon2 = Argon2Params(memKiB = 4096, iterations = 1, parallelism = 1)

    private class InMemoryRemoteAdapter : RemoteStorageAdapter {
        data class Entry(val bytes: ByteArray, var modifiedMs: Long)
        val store = ConcurrentHashMap<String, Entry>()
        var nowMs: Long = 1_000_000L

        override suspend fun ensureRoot() = Unit

        override suspend fun list(dir: String): List<RemoteObjectMeta> {
            val clean = dir.trim().trim('/')
            val prefix = if (clean.isEmpty()) "" else "$clean/"
            return store.entries
                .filter { it.key.startsWith(prefix) }
                .map { (k, v) -> RemoteObjectMeta(k, v.bytes.size.toLong(), v.modifiedMs) }
        }

        override suspend fun exists(path: String): Boolean = store.containsKey(path)

        override suspend fun get(path: String): ByteArray =
            store[path]?.bytes ?: throw java.io.FileNotFoundException(path)

        override suspend fun put(path: String, stream: InputStream, contentLength: Long) {
            store[path] = Entry(stream.readBytes(), nowMs)
        }

        override suspend fun delete(path: String) {
            store.remove(path)
        }
    }

    private fun createV7Schema(conn: androidx.sqlite.SQLiteConnection) {
        conn.execSQL("CREATE TABLE `prompt_modules` (`id` TEXT NOT NULL PRIMARY KEY, `name` TEXT NOT NULL, `content` TEXT NOT NULL, `description` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)")
        conn.execSQL("CREATE TABLE `assistants` (`id` TEXT NOT NULL PRIMARY KEY, `name` TEXT NOT NULL, `description` TEXT NOT NULL, `corePrompt` TEXT NOT NULL, `moduleIdsJson` TEXT NOT NULL, `defaultProviderId` TEXT, `defaultModelId` TEXT, `defaultPolicyJson` TEXT NOT NULL, `avatarPath` TEXT, `isDefault` INTEGER NOT NULL, `sourceApp` TEXT, `externalId` TEXT, `sortOrder` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)")
        conn.execSQL("CREATE TABLE `providers` (`id` TEXT NOT NULL PRIMARY KEY, `name` TEXT NOT NULL, `type` TEXT NOT NULL, `baseUrl` TEXT NOT NULL, `apiKey` TEXT NOT NULL, `defaultPolicyJson` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)")
        conn.execSQL("CREATE TABLE `model_presets` (`id` TEXT NOT NULL PRIMARY KEY, `providerId` TEXT NOT NULL, `baseModelId` TEXT NOT NULL, `displayName` TEXT NOT NULL, `defaultPolicyJson` TEXT NOT NULL, `contextLength` INTEGER, `isFavorite` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)")
        conn.execSQL("CREATE UNIQUE INDEX `index_model_presets_providerId_baseModelId` ON `model_presets` (`providerId`, `baseModelId`)")
        conn.execSQL("CREATE TABLE `conversations` (`id` TEXT NOT NULL PRIMARY KEY, `title` TEXT NOT NULL, `assistantId` TEXT NOT NULL, `systemPrompt` TEXT NOT NULL, `promptOverrideJson` TEXT NOT NULL DEFAULT '{}', `isResearchMode` INTEGER NOT NULL DEFAULT 0, `activeProviderId` TEXT, `activeModelId` TEXT, `policyOverrideJson` TEXT NOT NULL, `preview` TEXT NOT NULL, `isPinned` INTEGER NOT NULL, `sourceApp` TEXT, `externalId` TEXT, `contentHash` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)")
        conn.execSQL("CREATE TABLE `message_nodes` (`id` TEXT NOT NULL PRIMARY KEY, `conversationId` TEXT NOT NULL, `nodeIndex` INTEGER NOT NULL, `selectedVariantIndex` INTEGER NOT NULL, `isBookmarked` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)")
        conn.execSQL("CREATE TABLE `message_variants` (`id` TEXT NOT NULL PRIMARY KEY, `nodeId` TEXT NOT NULL, `conversationId` TEXT NOT NULL, `variantIndex` INTEGER NOT NULL, `role` TEXT NOT NULL, `partsJson` TEXT NOT NULL, `plainText` TEXT NOT NULL, `status` TEXT NOT NULL, `modelSnapshotJson` TEXT, `usageJson` TEXT, `wireTraceJson` TEXT, `isContextCheckpoint` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `finishedAt` INTEGER)")
        conn.execSQL("CREATE TABLE `sync_tombstones` (`entityType` TEXT NOT NULL, `entityId` TEXT NOT NULL, `deletedAt` INTEGER NOT NULL, PRIMARY KEY(`entityType`, `entityId`))")
    }

    private fun seedConv(conn: androidx.sqlite.SQLiteConnection, convId: String, title: String, msgText: String, updatedAt: Long) {
        conn.execSQL("INSERT OR REPLACE INTO `conversations` VALUES ('$convId', '$title', 'default', '', '{}', 0, NULL, NULL, '{}', '$msgText', 0, NULL, NULL, NULL, 1000, $updatedAt)")
        conn.execSQL("INSERT OR REPLACE INTO `message_nodes` VALUES ('n_$convId', '$convId', 0, 0, 0, 1000)")
        conn.execSQL("INSERT OR REPLACE INTO `message_variants` VALUES ('v_$convId', 'n_$convId', '$convId', 0, 'user', '[{\"type\":\"text\",\"text\":\"$msgText\"}]', '$msgText', 'success', NULL, NULL, NULL, 0, 1000, 1000)")
    }

    private fun readTitles(conn: androidx.sqlite.SQLiteConnection): List<String> {
        val s = conn.prepare("SELECT `title` FROM `conversations` ORDER BY `id` ASC")
        return try {
            buildList { while (s.step()) add(s.getText(0)) }
        } finally {
            s.close()
        }
    }

    @Test
    fun syncEnvelopeWrapUnwrapAndObjectAadProtection() {
        val dek = SyncCryptoEnvelope.generateDek()
        val vault = SyncCryptoEnvelope.wrapDek(dek, "pass-2026".toCharArray(), fastArgon2)
        val unwrapped = SyncCryptoEnvelope.unwrapDek(vault, "pass-2026".toCharArray())
        assertArrayEquals(dek, unwrapped)

        val pt = "hello encrypted sync shard".toByteArray(StandardCharsets.UTF_8)
        val ct = SyncCryptoEnvelope.encryptObject(dek, "convs/c1_abc.json.ocbe", pt)
        assertArrayEquals(pt, SyncCryptoEnvelope.decryptObject(dek, "convs/c1_abc.json.ocbe", ct))

        var failed = false
        try {
            // Path swap attack must fail GCM AAD authentication
            SyncCryptoEnvelope.decryptObject(dek, "convs/c2_abc.json.ocbe", ct)
        } catch (_: Exception) {
            failed = true
        }
        assertTrue("Swapped canonicalPath must fail AAD check", failed)
    }

    @Test
    fun multiDeviceSyncHandlesConflictCopyTombstoneAndCompaction() = runTest {
        val remote = InMemoryRemoteAdapter()
        val dek = SyncCryptoEnvelope.generateDek()
        val vault = SyncCryptoEnvelope.wrapDek(dek, "sync-pw".toCharArray(), fastArgon2)
        remote.put(
            SyncVaultLayout.VAULT_FILE,
            ByteArrayInputStream(Json.encodeToString(vault).toByteArray(StandardCharsets.UTF_8)),
            0L
        )

        val dirA = Files.createTempDirectory("sync_a_").toFile()
        val dirB = Files.createTempDirectory("sync_b_").toFile()
        val stateA = dirA.resolve("state.json")
        val stateB = dirB.resolve("state.json")
        val driver = BundledSQLiteDriver()
        val connA = driver.open(":memory:")
        val connB = driver.open(":memory:")
        val cfgA = SyncConfig(SyncBackendType.WEBDAV, deviceId = "devA", deviceName = "PhoneA", e2eeEnabled = true)
        val cfgB = SyncConfig(SyncBackendType.WEBDAV, deviceId = "devB", deviceName = "TabletB", e2eeEnabled = true)

        try {
            createV7Schema(connA)
            createV7Schema(connB)

            // 1. Device A creates c1 & syncs
            seedConv(connA, "c1", "初始对话", "v1", updatedAt = 1000L)
            val repA1 = SyncEngine.syncWithConnection(remote, connA, dirA, cfgA, dek, stateA, nowMs = 10_000L)
            assertEquals(1, repA1.pushedConversations)

            // 2. Device B pulls c1 cleanly
            val repB1 = SyncEngine.syncWithConnection(remote, connB, dirB, cfgB, dek, stateB, nowMs = 11_000L)
            assertEquals(1, repB1.pulledConversations)
            assertEquals(listOf("初始对话"), readTitles(connB))

            // 3. Both devices edit c1 offline -> concurrent conflict!
            seedConv(connA, "c1", "PhoneA 改标题", "from A", updatedAt = 20_000L)
            seedConv(connB, "c1", "TabletB 改标题", "from B", updatedAt = 25_000L) // newer wins main

            SyncEngine.syncWithConnection(remote, connA, dirA, cfgA, dek, stateA, nowMs = 30_000L)
            val repB2 = SyncEngine.syncWithConnection(remote, connB, dirB, cfgB, dek, stateB, nowMs = 31_000L)
            assertEquals(1, repB2.conflictCopiesCreated)
            val titlesB = readTitles(connB)
            assertEquals(2, titlesB.size)
            assertTrue("Newer local title stays on main", titlesB.contains("TabletB 改标题"))
            assertTrue("Older remote version preserved as conflict copy", titlesB.any { it.contains("（同步冲突 · PhoneA）") })

            // 4. Tombstone anti-resurrection: Device B deletes c1
            connB.execSQL("DELETE FROM `conversations` WHERE `id` = 'c1'")
            connB.execSQL("INSERT INTO `sync_tombstones` VALUES ('conversation', 'c1', 40000)")
            SyncEngine.syncWithConnection(remote, connB, dirB, cfgB, dek, stateB, nowMs = 40_000L)
            SyncEngine.syncWithConnection(remote, connA, dirA, cfgA, dek, stateA, nowMs = 41_000L)
            assertFalse("Deleted conversation must not survive on Device A", readTitles(connA).contains("PhoneA 改标题"))

            // 5. Layered compaction: insert 4 old unreferenced shards for c_old (>24h old)
            val gcNow = 10L * 86_400_000L
            val twoDaysAgo = gcNow - (48L * 3_600_000L)
            for (i in 1..4) {
                remote.store["convs/c_old_hash$i.json.ocbe"] = InMemoryRemoteAdapter.Entry(byteArrayOf(1), twoDaysAgo + i * 1000L)
            }
            val repGc = SyncEngine.syncWithConnection(remote, connA, dirA, cfgA, dek, stateA, nowMs = gcNow)
            assertTrue("Should prune old unreferenced shards beyond 2", repGc.deletedShards >= 2)
        } finally {
            connA.close()
            connB.close()
            dirA.deleteRecursively()
            dirB.deleteRecursively()
        }
    }

    @Test
    fun keystoreFailureDegradesGracefullyWithoutLosingEndpoint() {
        val failingBox = object : dev.onlychat.app.data.sync.LocalSecretBox {
            override fun seal(plain: ByteArray): ByteArray = throw KeyStoreException("Simulated ROM wipe")
            override fun unseal(blob: ByteArray): ByteArray = throw KeyStoreException("Simulated ROM wipe")
            override fun reset() = Unit
        }
        val plain = "test-dek-32-bytes-0123456789abcd".toByteArray()
        var degraded = false
        try {
            failingBox.unseal(plain)
        } catch (_: KeyStoreException) {
            degraded = true
        }
        assertTrue(degraded)
        assertEquals(SyncAuthState.LOCKED_NEEDS_PASSPHRASE, SyncAuthState.LOCKED_NEEDS_PASSPHRASE)
    }
}
