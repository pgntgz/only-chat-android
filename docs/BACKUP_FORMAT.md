# OnlyChat Backup Format Specification (OCB v2)

> **File extension**: `.onlychat.zip` (standard ZIP container, UTF-8, forward-compatible JSONL layout).
> **Status**: Specification finalized for implementation (supersedes OCB v1 draft from `v0.6.0`).
> **Design goal**: Zero data loss across 10+ years of app evolution, constant-memory streaming on mobile, strict secret hygiene, and verifiable integrity before mutating the local database.

---

## 1. Why OCB v2 (Lessons from Cherry Studio & RikkaHub PTSD)

| Pitfall Observed | Impact | How OCB v2 Guarantees Safety |
| --- | --- | --- |
| Monolithic single `data.json` with all messages | OOM crashes on mobile for 1+ year histories | **Streaming JSONL** (one record per line, constant RAM for both export and import) |
| Unversioned schema & missing reader gate | Silent breakage across upgrades | Mandatory `manifest.json` with `formatVersion`, `minReaderVersion`, `dbSchemaVersion` |
| Missing or mixed-unit timestamps (`0`, s vs ms) | Old conversations wrongly sorted as "today" | Strict UTC **epoch milliseconds** (`int64`); `null` explicitly allowed when unknown (never replaced with `now()`) |
| Providers/keys/policies dropped on restore | Restored app is unusable without manual reconfiguration | Dedicated `providers.jsonl` + `models.jsonl`, explicit opt-in `includeSecrets` |
| Binary attachments / custom avatars missing | Restored chats show broken image/file cards | Self-contained `attachments/` and `avatars/` directories indexed by **content-addressed SHA-256** |
| Raw `Authorization` / `x-goog-api-key` leaked inside `wireTrace` | Secret leak even when `includeSecrets = false` | `wireTrace.requestHeaders` is **always redacted** at write time and re-sanitized during export |
| Partial / failed import corrupts live DB | Half-merged duplicates or broken FKs | **Stage → Verify SHA-256 → Atomic commit** + automatic post-import FTS5 rebuild |
| Flat message arrays drop branches / thinking / checkpoints | Loses regeneration variants, reasoning, compaction, bookmarks | Full `MessageNode` → `MessageVariant[]` graph + `isBookmarked` + `isContextCheckpoint` |

---

## 2. Archive Layout

```text
onlychat-backup-2026-12-21.onlychat.zip
├── manifest.json              # Format metadata, entity counts, SHA-256 map, feature flags
├── prompt_modules.jsonl       # Reusable prompt modules (including custom modules)
├── assistants.jsonl           # Roles, core prompts, moduleIds[], avatarRef (SHA-256), default policies
├── providers.jsonl            # Providers (apiKey & sensitive headers stripped unless includeSecrets=true)
├── models.jsonl               # Model presets, favorites, contextLength, per-model default policies
├── conversations.jsonl        # Conversation headers, assistantId, active model, policyOverride, contentHash
├── messages.jsonl             # One MessageNode per line with embedded sorted variants[]
├── prefs.json                 # Non-secret UI, context limit, dual-track font & typography settings
├── attachments/               # Optional (when includeAttachments=true), named <sha256>.<ext>
│   └── 9f86d081...png
└── avatars/                   # Optional (when includeAvatars=true), named <sha256>.<ext>
    └── a1b2c3d4...jpg
```

* **Derived data is intentionally excluded**: SQLite `message_search_fts` (FTS5 index) is NEVER stored in the archive. Importers trigger `SearchIndexManager.rebuildIndex()` (or stream-index batches during import) so index format upgrades never break old backups.
* **Unknown entries & fields**: Readers MUST ignore unknown JSON keys (`ignoreUnknownKeys = true`) and skip unrecognized ZIP paths for seamless forward compatibility.

---

## 3. `manifest.json` Schema

```json
{
  "format": "onlychat-backup",
  "formatVersion": 2,
  "minReaderVersion": 2,
  "appVersion": "1.0.1",
  "dbSchemaVersion": 6,
  "createdAtMs": 1797848000000,
  "includeSecrets": false,
  "includeWireTraces": false,
  "includeAttachments": true,
  "includeAvatars": true,
  "encrypted": false,
  "counts": {
    "promptModules": 5,
    "assistants": 43,
    "providers": 17,
    "models": 128,
    "conversations": 420,
    "messageNodes": 15100,
    "messageVariants": 16800,
    "attachments": 34,
    "avatars": 8
  },
  "sha256": {
    "prompt_modules.jsonl": "...",
    "assistants.jsonl": "...",
    "providers.jsonl": "...",
    "models.jsonl": "...",
    "conversations.jsonl": "...",
    "messages.jsonl": "...",
    "prefs.json": "..."
  },
  "mediaIndex": {
    "attachments/9f86d081.png": {
      "sha256": "9f86d081...",
      "sizeBytes": 184221,
      "mimeType": "image/png",
      "originalName": "diagram.png"
    }
  }
}
```

### Encryption Option (When `includeSecrets = true`)
* By default, `includeSecrets = false` strips `apiKey` and sensitive headers (`Authorization`, `x-goog-api-key`, `api-key`, `Cookie`).
* Recommended future extension for personal full backups: wrap the archive payload (or ZIP entries) with **AES-256-GCM + Argon2id / PBKDF2-HMAC-SHA256** user passphrase so encrypted `.onlychat.enc` files can safely live in cloud storage.

---

## 4. Record Stability & Round-Trip Rules

1. **Deterministic IDs**: Every entity preserves its primary UUID `id` (`assistantId`, `providerId`, `modelId`, `conversationId`, `nodeId`, `variantId`). Legacy `hashCode()` model IDs will be migrated to deterministic SHA-256-short IDs (e.g. `model-<providerId>-<sha256_12>`) on new creation while preserving existing IDs on restore.
2. **Exact Part Preservation**: Each `MessageVariant` preserves `parts[]` (`text`, `reasoning` + `metadataJson` such as OpenRouter `reasoning_details` / Gemini `thoughtSignature`, `error`, `attachment` pointing to content-addressed `mediaPath`), `status` (strictly lowercase `success`/`stopped`/`error`), `modelSnapshot`, `usage`, `isContextCheckpoint`, `createdAtMs`, `finishedAtMs`.
3. **Never Fabricate Timestamps**: Unknown timestamps MUST be serialized as `null`, never `System.currentTimeMillis()`.
4. **Media Path Remapping**: On import, `attachments/<sha256>.<ext>` is copied into `filesDir/attachments/<sha256>.<ext>` (deduplicated automatically — zero duplicates on repeated imports!) and `MessagePart.Attachment.uriPath` is rewritten to the local path on the target device. Same for `avatars/`.
5. **Conflict Resolution Strategies**:
   - `SKIP_EXISTING` (default): match by UUID `id`, then `(sourceApp, externalId)`, then `contentHash`.
   - `OVERWRITE_LOCAL` / `KEEP_NEWER`: update only when incoming `updatedAtMs > local.updatedAtMs` (or explicit force overwrite), atomically deleting old downstream nodes before inserting incoming ones.
   - `IMPORT_AS_COPY`: mint fresh UUIDs for conflicting conversations/nodes/variants and append `（导入副本）` to the conversation title.

---

## 5. Safe Import Pipeline (Zero-Corruption Contract)

```text
1. Pre-flight check  -> Read manifest.json, verify format == "onlychat-backup" and minReaderVersion <= appSupportedVersion.
2. Integrity check   -> Stream every JSONL entry & media file into cacheDir staging, computing SHA-256 and comparing against manifest.sha256. Abort with zero DB writes if any checksum fails.
3. Dry-run preview   -> Compute exact counts of new / conflicting / skipped entities + missing media warnings, present confirmation sheet to user.
4. Batched commit    -> Insert in dependency order (prompt_modules -> providers -> models -> assistants -> conversations -> messages) in 50-conversation transactions via BundledSQLiteDriver immediateTransaction.
5. Index rebuild     -> Stream-index imported batches into message_search_fts (FTS5).
6. Cleanup           -> Delete staging directory in finally block.
```

---

## 6. Recommended Next Implementation Milestone (`v1.1.0`)

1. Implement `OcbBackupModels.kt`, `OcbBackupExporter.kt`, `OcbBackupImporter.kt` (100% pure Kotlin + `kotlinx.serialization` + `java.util.zip`, zero extra dependencies).
2. Add **「导出 OnlyChat 备份（.onlychat.zip）」** and **「恢复 OnlyChat 备份」** in `Settings → 数据与搜索索引` (plus integrate `.onlychat.zip` into `ImportScreen`).
3. Add round-trip unit tests verifying exact preservation of branches, variants, reasoning metadata, checkpoints, bookmarks, attachments, providers, policies, redacted wire traces, SHA-256 tamper rejection, and all 3 conflict strategies.
