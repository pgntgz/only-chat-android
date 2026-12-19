# OnlyChat Backup Format Specification (OCB v1)

File extension: `.onlychat.zip` (standard ZIP container, UTF-8).

## Why Not Reuse Cherry Studio or RikkaHub Formats?

During Phase 2 streaming importer development, we observed real pitfalls in existing backup formats:

| Pitfall Observed | Impact | How OCB v1 Avoids It |
| --- | --- | --- |
| Monolithic single `data.json` containing all messages | OOM crashes on mobile when chat history spans 1+ year | **JSONL streaming layout** (one record per line, read/written with constant memory) |
| Missing/unversioned schema fields | Silent breakage across app upgrades | Mandatory `manifest.json` with `formatVersion`, `minReaderVersion`, `dbSchemaVersion` |
| Missing or mixed-unit timestamps (`0`, seconds vs millis) | Old conversations wrongly sorted as "today" | Strict UTC **epoch milliseconds** (`int64`), `null` explicitly allowed for unknown |
| Providers/API keys/policies omitted or half-stored | Restoring a backup leaves chat unusable until manually reconfigured | Dedicated `providers.jsonl` + `models.jsonl` with **explicit opt-in** `includeSecrets` flag |
| Flat message arrays dropping variants / reasoning / checkpoints | Loses regeneration branches, thinking blocks, compaction summaries, bookmarks | Preserves full `MessageNode` → `MessageVariant[]` graph, `isBookmarked`, `isContextCheckpoint`, `wireTrace` (optional) |
| No stable deduplication key | Re-importing creates duplicates | Every entity carries UUID `id`, optional `sourceApp`/`externalId`, and conversation `contentHash` (SHA-256) |

## Archive Layout

```text
backup-2026-12-19.onlychat.zip
├── manifest.json           # Format metadata, counts, checksums, flags
├── assistants.jsonl        # Roles / assistants + default policies
├── prompt_modules.jsonl    # Reusable prompt modules
├── providers.jsonl         # Providers (apiKey stripped unless includeSecrets=true)
├── models.jsonl            # Model presets & per-model default policies
├── conversations.jsonl     # Conversation headers, active model, policy override, hashes
├── messages.jsonl          # One MessageNode per line with embedded variants[]
└── prefs.json              # Optional UI/compaction preferences (compactPrompt, turnLimit, etc.)
```

## `manifest.json`

```json
{
  "format": "onlychat-backup",
  "formatVersion": 1,
  "minReaderVersion": 1,
  "appVersion": "0.6.0",
  "dbSchemaVersion": 3,
  "createdAtMs": 1797685563000,
  "includeSecrets": false,
  "includeWireTraces": false,
  "counts": {
    "assistants": 12,
    "promptModules": 4,
    "providers": 6,
    "models": 42,
    "conversations": 380,
    "messageNodes": 18420
  },
  "sha256": {
    "conversations.jsonl": "...",
    "messages.jsonl": "..."
  }
}
```

## Security & Conflict Resolution Rules

1. **Secrets are opt-in**: By default `includeSecrets = false` strips `apiKey` and sensitive `customHeaders` (e.g. `Authorization`). Users explicitly toggle inclusion when making personal full backups.
2. **Merge strategies on import**:
   - `SKIP_EXISTING` (default): match by `id`, then `(sourceApp, externalId)`, then `contentHash`.
   - `KEEP_NEWER`: overwrite only when incoming `updatedAtMs > local.updatedAtMs`.
   - `IMPORT_AS_COPY`: mint fresh UUIDs and append `(导入副本)` to conflicting titles.
3. **Never touch `0L` timestamps**: If a record lacks a reliable timestamp, store `createdAtMs: null` rather than `System.currentTimeMillis()`.
4. **Future compatibility**: Unknown JSON fields must be ignored (`ignoreUnknownKeys = true`); future archive entries (e.g. `attachments/` or `archives/`) are skipped gracefully by v1 readers.
