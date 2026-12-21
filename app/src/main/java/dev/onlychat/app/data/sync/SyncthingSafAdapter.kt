package dev.onlychat.app.data.sync

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream

/**
 * Android SAF adapter for Syncthing / local synced folders (NO `MANAGE_EXTERNAL_STORAGE`).
 * Uses batched `DocumentsContract.queryChildDocuments()` lookups instead of slow `DocumentFile.findFile()`.
 */
class SyncthingSafAdapter(
    private val context: Context,
    private val treeUri: Uri
) : RemoteStorageAdapter {

    private val resolver = context.contentResolver
    private val rootDocId: String = DocumentsContract.getTreeDocumentId(treeUri)

    private fun docUri(docId: String): Uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)

    private fun queryChildren(parentDocId: String): Map<String, ChildDoc> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        val map = LinkedHashMap<String, ChildDoc>()
        resolver.query(childrenUri, projection, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val name = c.getString(1) ?: continue
                val mime = c.getString(2).orEmpty()
                val size = if (c.isNull(3)) -1L else c.getLong(3)
                val mod = if (c.isNull(4)) 0L else c.getLong(4)
                map[name] = ChildDoc(id, name, mime, size, mod)
            }
        }
        return map
    }

    private fun ensureSubDir(name: String): String {
        val existing = queryChildren(rootDocId)[name]
        if (existing != null && existing.mime == DocumentsContract.Document.MIME_TYPE_DIR) {
            return existing.docId
        }
        val created = DocumentsContract.createDocument(
            resolver,
            docUri(rootDocId),
            DocumentsContract.Document.MIME_TYPE_DIR,
            name
        ) ?: throw IOException("无法在 Syncthing 目录创建子文件夹：$name")
        return DocumentsContract.getDocumentId(created)
    }

    private fun resolveParentAndName(path: String, createDirs: Boolean): Pair<String, String>? {
        val clean = path.trim().trim('/')
        if (clean.isEmpty()) return null
        val slash = clean.lastIndexOf('/')
        return if (slash < 0) {
            rootDocId to clean
        } else {
            val dirName = clean.substring(0, slash)
            val fileName = clean.substring(slash + 1)
            val dirDocId = if (createDirs) {
                ensureSubDir(dirName)
            } else {
                val child = queryChildren(rootDocId)[dirName] ?: return null
                if (child.mime != DocumentsContract.Document.MIME_TYPE_DIR) return null
                child.docId
            }
            dirDocId to fileName
        }
    }

    override suspend fun ensureRoot() = withContext(Dispatchers.IO) {
        ensureSubDir(SyncVaultLayout.DIR_HEADS)
        ensureSubDir(SyncVaultLayout.DIR_META)
        ensureSubDir(SyncVaultLayout.DIR_CONVS)
        ensureSubDir(SyncVaultLayout.DIR_BLOBS)
        Unit
    }

    override suspend fun list(dir: String): List<RemoteObjectMeta> = withContext(Dispatchers.IO) {
        val clean = dir.trim().trim('/')
        val parentDocId = if (clean.isEmpty()) {
            rootDocId
        } else {
            val child = queryChildren(rootDocId)[clean] ?: return@withContext emptyList()
            if (child.mime != DocumentsContract.Document.MIME_TYPE_DIR) return@withContext emptyList()
            child.docId
        }
        queryChildren(parentDocId).values
            .filter { it.mime != DocumentsContract.Document.MIME_TYPE_DIR }
            .map { child ->
                val rel = if (clean.isEmpty()) child.name else "$clean/${child.name}"
                RemoteObjectMeta(rel, child.sizeBytes, child.lastModifiedMs)
            }
    }

    override suspend fun exists(path: String): Boolean = withContext(Dispatchers.IO) {
        val (parentId, name) = resolveParentAndName(path, createDirs = false) ?: return@withContext false
        queryChildren(parentId).containsKey(name)
    }

    override suspend fun get(path: String): ByteArray = withContext(Dispatchers.IO) {
        val (parentId, name) = resolveParentAndName(path, createDirs = false)
            ?: throw IOException("Syncthing 文件不存在：$path")
        val child = queryChildren(parentId)[name] ?: throw IOException("Syncthing 文件不存在：$path")
        resolver.openInputStream(docUri(child.docId))?.use { it.readBytes() }
            ?: throw IOException("无法读取 Syncthing 文件：$path")
    }

    override suspend fun put(path: String, stream: InputStream, contentLength: Long) {
        withContext(Dispatchers.IO) {
            val (parentId, name) = resolveParentAndName(path, createDirs = true)
                ?: throw IOException("无效路径：$path")
            val existing = queryChildren(parentId)[name]
            val targetUri = if (existing != null) {
                docUri(existing.docId)
            } else {
                DocumentsContract.createDocument(
                    resolver,
                    docUri(parentId),
                    "application/octet-stream",
                    name
                ) ?: throw IOException("无法创建 Syncthing 文件：$path")
            }
            resolver.openOutputStream(targetUri, "wt")?.use { out ->
                stream.copyTo(out)
            } ?: throw IOException("无法写入 Syncthing 文件：$path")
        }
    }

    override suspend fun delete(path: String) {
        withContext(Dispatchers.IO) {
            val (parentId, name) = resolveParentAndName(path, createDirs = false) ?: return@withContext
            val child = queryChildren(parentId)[name] ?: return@withContext
            runCatching { DocumentsContract.deleteDocument(resolver, docUri(child.docId)) }
        }
    }

    private data class ChildDoc(
        val docId: String,
        val name: String,
        val mime: String,
        val sizeBytes: Long,
        val lastModifiedMs: Long
    )
}
