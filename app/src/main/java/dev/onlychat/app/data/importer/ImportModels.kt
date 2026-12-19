package dev.onlychat.app.data.importer

import java.security.MessageDigest

enum class BackupSource(val label: String, val wireName: String) {
    CHERRY_STUDIO("Cherry Studio", "cherry_studio"),
    RIKKAHUB("RikkaHub", "rikkahub")
}

enum class ConflictStrategy(val label: String, val description: String) {
    SKIP("跳过重复", "保留本地已有对话，不覆盖（推荐首次重复导入时使用）"),
    OVERWRITE("覆盖已有", "删除本地同 ID 对话的旧消息，并用备份重新写入"),
    IMPORT_AS_COPY("保留为新副本", "不修改已有对话，为冲突项生成新 ID 导入")
}

data class ImportScanResult(
    val source: BackupSource,
    val fileName: String,
    val fileSizeBytes: Long,
    val assistantCount: Int,
    val conversationCount: Int,
    val nodeCount: Int,
    val variantCount: Int,
    val orphanTopicCount: Int = 0,
    val conflictCount: Int = 0,
    val warnings: List<String> = emptyList()
)

data class ImportProgress(
    val phase: String,
    val current: Int,
    val total: Int,
    val detail: String = ""
)

data class ImportSummary(
    val source: BackupSource,
    val assistantsImported: Int,
    val conversationsImported: Int,
    val conversationsSkipped: Int,
    val conversationsOverwritten: Int,
    val nodesImported: Int,
    val variantsImported: Int,
    val elapsedMs: Long,
    val warnings: List<String> = emptyList()
)

object ContentHasher {
    fun sha256(parts: List<String>): String {
        val digest = MessageDigest.getInstance("SHA-256")
        for (part in parts) {
            digest.update(part.toByteArray(Charsets.UTF_8))
            digest.update(0)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
