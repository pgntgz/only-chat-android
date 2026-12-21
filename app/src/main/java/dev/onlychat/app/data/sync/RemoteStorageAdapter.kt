package dev.onlychat.app.data.sync

import java.io.ByteArrayInputStream
import java.io.InputStream

data class RemoteObjectMeta(
    val path: String,
    val sizeBytes: Long = -1L,
    val lastModifiedMs: Long = 0L
)

/**
 * Unified 6-operation FOSS storage adapter implemented by WebDAV, S3/R2, and Syncthing SAF.
 */
interface RemoteStorageAdapter {
    suspend fun ensureRoot()
    suspend fun list(dir: String): List<RemoteObjectMeta>
    suspend fun exists(path: String): Boolean
    suspend fun get(path: String): ByteArray
    suspend fun put(path: String, stream: InputStream, contentLength: Long)
    suspend fun delete(path: String)

    suspend fun putBytes(path: String, bytes: ByteArray) {
        put(path, ByteArrayInputStream(bytes), bytes.size.toLong())
    }

    suspend fun testConnection(): Result<String> = runCatching {
        ensureRoot()
        val entries = list("")
        "连接成功（根目录共 ${entries.size} 项）"
    }
}
