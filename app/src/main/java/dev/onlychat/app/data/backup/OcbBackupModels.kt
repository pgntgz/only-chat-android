package dev.onlychat.app.data.backup

import kotlinx.serialization.Serializable
import java.io.File

@Serializable
data class OcbManifest(
    val format: String = FORMAT_ID,
    val formatVersion: Int = CURRENT_FORMAT_VERSION,
    val minReaderVersion: Int = CURRENT_FORMAT_VERSION,
    val appVersion: String = "1.3.0",
    val dbSchemaVersion: Int = 8,
    val createdAtMs: Long,
    val includeSecrets: Boolean = false,
    val includeWireTraces: Boolean = false,
    val includeAttachments: Boolean = true,
    val includeAvatars: Boolean = true,
    val includeSyncConfig: Boolean = false,
    val encrypted: Boolean = false,
    val counts: OcbCounts = OcbCounts(),
    val sha256: Map<String, String> = emptyMap(),
    val mediaIndex: Map<String, OcbMediaEntry> = emptyMap()
) {
    companion object {
        const val FORMAT_ID = "onlychat-backup"
        const val CURRENT_FORMAT_VERSION = 2
        const val FILE_MANIFEST = "manifest.json"
        const val FILE_PROMPT_MODULES = "prompt_modules.jsonl"
        const val FILE_PROVIDERS = "providers.jsonl"
        const val FILE_MODELS = "models.jsonl"
        const val FILE_ASSISTANTS = "assistants.jsonl"
        const val FILE_CONVERSATIONS = "conversations.jsonl"
        const val FILE_MESSAGES = "messages.jsonl"
        const val FILE_PREFS = "prefs.json"
        const val FILE_SYNC_CONFIG = "sync_config.json"
    }
}

@Serializable
data class OcbCounts(
    val promptModules: Int = 0,
    val providers: Int = 0,
    val models: Int = 0,
    val assistants: Int = 0,
    val conversations: Int = 0,
    val messageNodes: Int = 0,
    val messageVariants: Int = 0,
    val attachments: Int = 0,
    val avatars: Int = 0
)

@Serializable
data class OcbMediaEntry(
    val sha256: String,
    val sizeBytes: Long,
    val mimeType: String = "application/octet-stream",
    val originalName: String = ""
)

@Serializable
data class OcbPromptModuleRecord(
    val id: String,
    val name: String,
    val content: String,
    val description: String = "",
    val sortOrder: Int = 0,
    val createdAtMs: Long? = null,
    val updatedAtMs: Long? = null
)

@Serializable
data class OcbProviderRecord(
    val id: String,
    val name: String,
    val type: String,
    val baseUrl: String,
    val apiKey: String = "",
    val defaultPolicyJson: String = "{}",
    val enabled: Boolean = true,
    val sortOrder: Int = 0,
    val updatedAtMs: Long? = null
)

@Serializable
data class OcbModelRecord(
    val id: String,
    val providerId: String,
    val baseModelId: String,
    val displayName: String,
    val defaultPolicyJson: String = "{}",
    val contextLength: Int? = null,
    val isFavorite: Boolean = false,
    val updatedAtMs: Long? = null
)

@Serializable
data class OcbAssistantRecord(
    val id: String,
    val name: String,
    val description: String = "",
    val corePrompt: String = "",
    val moduleIdsJson: String = "[]",
    val defaultProviderId: String? = null,
    val defaultModelId: String? = null,
    val defaultPolicyJson: String = "{}",
    val avatarRef: String? = null,
    val isDefault: Boolean = false,
    val sourceApp: String? = null,
    val externalId: String? = null,
    val sortOrder: Int = 0,
    val createdAtMs: Long? = null,
    val updatedAtMs: Long? = null
)

@Serializable
data class OcbConversationRecord(
    val id: String,
    val title: String,
    val assistantId: String,
    val systemPrompt: String = "",
    val promptOverrideJson: String = "{}",
    val isResearchMode: Boolean = false,
    val activeProviderId: String? = null,
    val activeModelId: String? = null,
    val policyOverrideJson: String = "{}",
    val preview: String = "",
    val isPinned: Boolean = false,
    val sourceApp: String? = null,
    val externalId: String? = null,
    val contentHash: String? = null,
    val createdAtMs: Long? = null,
    val updatedAtMs: Long? = null
)

@Serializable
data class OcbMessageVariantRecord(
    val id: String,
    val nodeId: String,
    val conversationId: String,
    val variantIndex: Int,
    val role: String,
    val partsJson: String = "[]",
    val plainText: String = "",
    val status: String = "success",
    val modelSnapshotJson: String? = null,
    val usageJson: String? = null,
    val wireTraceJson: String? = null,
    val isContextCheckpoint: Boolean = false,
    val createdAtMs: Long? = null,
    val finishedAtMs: Long? = null
)

@Serializable
data class OcbMessageNodeRecord(
    val id: String,
    val conversationId: String,
    val nodeIndex: Int,
    val selectedVariantIndex: Int = 0,
    val isBookmarked: Boolean = false,
    val createdAtMs: Long? = null,
    val variants: List<OcbMessageVariantRecord> = emptyList()
)

@Serializable
data class OcbPrefsRecord(
    val themeMode: String = "SYSTEM",
    val colorPreset: String = "DYNAMIC",
    val uiFontId: String = "system",
    val uiFontLabel: String = "系统默认",
    val codeFontId: String = "system_mono",
    val codeFontLabel: String = "系统等宽",
    val panguSpacingEnabled: Boolean = true,
    val punctuationCompressionEnabled: Boolean = true,
    val codeLigaturesEnabled: Boolean = true,
    val pureBlack: Boolean = false,
    val haptics: Boolean = true,
    val fontScale: Float = 1.0f,
    val enterToSend: Boolean = false,
    val autoScrollStreaming: Boolean = true,
    val showUsageBar: Boolean = true,
    val showDetailedMetrics: Boolean = false,
    val contextTurnLimit: Int = 0,
    val contextTokenLimit: Int = 0,
    val compactPrompt: String = "",
    val auxThinkingMode: String = "AUTO_MIN",
    val autoTitleEnabled: Boolean = true,
    val chatBackgroundStyle: String = "FOLLOW_THEME",
    val chatBackgroundDim: Float = 0.58f,
    val chatBackgroundBlur: Float = 0f
)

@Serializable
data class OcbSyncConfigRecord(
    val backendType: String,
    val endpointUrl: String = "",
    val bucket: String = "",
    val region: String = "",
    val prefix: String = "",
    val usePathStyle: Boolean = true,
    val username: String = "",
    val secret: String = "",
    val accessKeyId: String = "",
    val secretAccessKey: String = "",
    val e2eeEnabled: Boolean = true
)

enum class OcbConflictStrategy(val label: String, val description: String) {
    SKIP_EXISTING("跳过已存在", "保留本地已有记录，仅补全缺失内容"),
    KEEP_NEWER("保留较新版本", "按更新时间自动保留较新的记录"),
    OVERWRITE_LOCAL("覆盖本地", "使用备份中的数据强制覆盖同 ID 记录"),
    IMPORT_AS_COPY("导入为副本", "为冲突对话生成新 ID 并保留双份")
}

data class OcbExportOptions(
    val includeSecrets: Boolean = false,
    val includeWireTraces: Boolean = false,
    val includeAttachments: Boolean = true,
    val includeAvatars: Boolean = true,
    val includeSyncConfig: Boolean = false,
    val encrypted: Boolean = false,
    val passphrase: CharArray? = null,
    val argon2Params: Argon2Params = Argon2Params(),
    val appVersion: String = "1.1.0",
    val createdAtMs: Long = System.currentTimeMillis(),
    val prefs: OcbPrefsRecord? = null,
    val syncConfig: OcbSyncConfigRecord? = null
)

data class OcbProgress(
    val phase: String,
    val current: Int = 0,
    val total: Int = 0
)

data class OcbStagedBackup(
    val stagingDir: File,
    val manifest: OcbManifest
) {
    fun cleanup() {
        runCatching { stagingDir.deleteRecursively() }
    }
}

data class OcbScanResult(
    val manifest: OcbManifest,
    val newModules: Int,
    val conflictModules: Int,
    val newProviders: Int,
    val conflictProviders: Int,
    val newModels: Int,
    val conflictModels: Int,
    val newAssistants: Int,
    val conflictAssistants: Int,
    val newConversations: Int,
    val conflictConversations: Int,
    val missingMediaCount: Int
) {
    val totalConflicts: Int
        get() = conflictModules + conflictProviders + conflictModels + conflictAssistants + conflictConversations
}

data class OcbImportSummary(
    val modulesImported: Int,
    val providersImported: Int,
    val modelsImported: Int,
    val assistantsImported: Int,
    val conversationsImported: Int,
    val conversationsSkipped: Int,
    val nodesImported: Int,
    val variantsImported: Int,
    val mediaCopied: Int,
    val prefsApplied: Boolean,
    val syncConfigFound: Boolean
)
