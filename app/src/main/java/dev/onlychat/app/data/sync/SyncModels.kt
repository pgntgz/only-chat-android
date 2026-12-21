package dev.onlychat.app.data.sync

import dev.onlychat.app.data.backup.OcbAssistantRecord
import dev.onlychat.app.data.backup.OcbConversationRecord
import dev.onlychat.app.data.backup.OcbMessageNodeRecord
import dev.onlychat.app.data.backup.OcbModelRecord
import dev.onlychat.app.data.backup.OcbPromptModuleRecord
import dev.onlychat.app.data.backup.OcbProviderRecord
import kotlinx.serialization.Serializable

@Serializable
enum class SyncBackendType(val label: String) {
    NONE("未启用"),
    WEBDAV("WebDAV"),
    S3("S3 / Cloudflare R2"),
    SYNCTHING_SAF("Syncthing 文件夹")
}

enum class SyncAuthState {
    UNCONFIGURED,
    UNLOCKED,
    LOCKED_NEEDS_PASSPHRASE,
    PLAINTEXT_READY
}

@Serializable
data class SyncConfig(
    val backendType: SyncBackendType = SyncBackendType.NONE,
    val deviceId: String = "",
    val deviceName: String = "Android",
    // WebDAV
    val webDavUrl: String = "",
    val webDavUsername: String = "",
    // S3 / R2
    val s3Endpoint: String = "",
    val s3Bucket: String = "",
    val s3Region: String = "auto",
    val s3Prefix: String = "onlychat-sync",
    val s3UsePathStyle: Boolean = true,
    // Syncthing SAF
    val safTreeUri: String = "",
    // Sync policies
    val e2eeEnabled: Boolean = true,
    val includeProviderApiKeys: Boolean = false,
    val autoSyncEnabled: Boolean = false,
    val autoSyncWifiOnly: Boolean = true,
    val autoSyncCooldownMinutes: Int = 20
)

@Serializable
data class SyncSecrets(
    val webDavPassword: String = "",
    val s3AccessKeyId: String = "",
    val s3SecretAccessKey: String = ""
)

@Serializable
data class SyncVaultManifest(
    val format: String = "onlychat-sync-vault",
    val formatVersion: Int = 1,
    val e2ee: Boolean = true,
    val memKiB: Int = 32_768,
    val iterations: Int = 3,
    val parallelism: Int = 1,
    val saltBase64: String = "",
    val nonceBase64: String = "",
    val wrappedDekBase64: String = "",
    val createdAtMs: Long = 0L
)

@Serializable
data class SyncDeviceHead(
    val deviceId: String,
    val deviceName: String,
    val updatedAtMs: Long,
    val catalogPath: String = "",
    val catalogHash: String = "",
    val conversations: Map<String, SyncHeadConvEntry> = emptyMap()
)

@Serializable
data class SyncHeadConvEntry(
    val path: String,
    val revHash: String,
    val updatedAtMs: Long,
    val deletedAtMs: Long? = null
)

@Serializable
data class SyncTombstoneRecord(
    val entityType: String,
    val entityId: String,
    val deletedAtMs: Long
)

@Serializable
data class SyncCatalogSnapshot(
    val updatedAtMs: Long,
    val promptModules: List<OcbPromptModuleRecord> = emptyList(),
    val providers: List<OcbProviderRecord> = emptyList(),
    val models: List<OcbModelRecord> = emptyList(),
    val assistants: List<OcbAssistantRecord> = emptyList(),
    val tombstones: List<SyncTombstoneRecord> = emptyList()
)

@Serializable
data class SyncConversationSnapshot(
    val conversation: OcbConversationRecord,
    val nodes: List<OcbMessageNodeRecord> = emptyList(),
    val revHash: String = "",
    val blobEntries: List<String> = emptyList()
)

@Serializable
data class SyncConflictRecord(
    val timestampMs: Long,
    val conversationId: String,
    val title: String,
    val copyConversationId: String,
    val remoteDeviceName: String
)

@Serializable
data class LocalSyncState(
    val lastSyncAtMs: Long = 0L,
    val lastAutoSyncAtMs: Long = 0L,
    val lastCatalogHash: String = "",
    val baseConvRevs: Map<String, String> = emptyMap(),
    val knownRemoteBlobs: Set<String> = emptySet(),
    val recentConflicts: List<SyncConflictRecord> = emptyList()
)

data class SyncProgress(
    val message: String,
    val current: Int = 0,
    val total: Int = 0
)

data class SyncReport(
    val pulledConversations: Int = 0,
    val pushedConversations: Int = 0,
    val conflictCopiesCreated: Int = 0,
    val uploadedBlobs: Int = 0,
    val downloadedBlobs: Int = 0,
    val deletedShards: Int = 0,
    val catalogUpdated: Boolean = false,
    val remoteDevicesSeen: Int = 0
) {
    fun summaryText(): String = buildString {
        append("拉取 $pulledConversations 个会话，推送 $pushedConversations 个会话")
        if (conflictCopiesCreated > 0) append("，生成 $conflictCopiesCreated 个冲突副本")
        if (uploadedBlobs > 0 || downloadedBlobs > 0) {
            append("，媒体 ↑$uploadedBlobs/↓$downloadedBlobs")
        }
        if (deletedShards > 0) append("，回收 $deletedShards 个过期分片")
    }
}

object SyncVaultLayout {
    const val VAULT_FILE = "vault.json"
    const val DIR_HEADS = "heads"
    const val DIR_META = "meta"
    const val DIR_CONVS = "convs"
    const val DIR_BLOBS = "blobs"

    fun headPath(deviceId: String): String = "$DIR_HEADS/dev_$deviceId.json"
    fun catalogPath(hash16: String, encrypted: Boolean): String =
        "$DIR_META/catalog_$hash16.json${if (encrypted) ".ocbe" else ""}"
    fun convPath(convId: String, revHash16: String, encrypted: Boolean): String =
        "$DIR_CONVS/${convId}_$revHash16.json${if (encrypted) ".ocbe" else ""}"
    fun blobPath(sha256: String, encrypted: Boolean): String =
        "$DIR_BLOBS/$sha256${if (encrypted) ".ocbe" else ""}"
}
