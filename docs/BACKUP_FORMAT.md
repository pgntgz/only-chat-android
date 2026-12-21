# OnlyChat Backup Format Specification (OCB v2 + OCBE v1)

> **File extensions**:
> - `.onlychat.zip` — Unencrypted standard ZIP container (UTF-8, LF, forward-compatible JSONL layout).
> - `.onlychat.ocbe` — Encrypted container wrapping the exact same ZIP stream inside the **OCBE v1** chunked `AES-256-GCM-STREAM` + `Argon2id` envelope.
> **Status**: Implemented in `v1.1.0` (DB schema `version = 7`).
> **Design goal**: Zero data loss across years of upgrades, $O(1)$ streaming memory on mobile, zero plaintext `.zip` disk spill, strict secret hygiene, and true single-transaction ACID restore.

---

## 1. Container & Archive Layout

```text
onlychat-backup-2026-12-21.onlychat.zip (or encrypted .onlychat.ocbe)
├── prompt_modules.jsonl       # Canonical order: sortOrder ASC, id ASC
├── providers.jsonl            # Canonical order: sortOrder ASC, id ASC (secrets stripped unless includeSecrets=true)
├── models.jsonl               # Canonical order: providerId ASC, baseModelId ASC, id ASC
├── assistants.jsonl           # Canonical order: isDefault DESC, sortOrder ASC, id ASC
├── conversations.jsonl        # Canonical order: id ASC
├── messages.jsonl             # Canonical order: conversationId ASC, nodeIndex ASC, id ASC (variants sorted variantIndex ASC, id ASC)
├── prefs.json                 # Non-secret UI, context limit, dual-track font & typography settings
├── sync_config.json           # Optional (only when includeSecrets=true && includeSyncConfig=true)
├── attachments/               # Optional (when includeAttachments=true), content-addressed <sha256>.<ext>
│   └── 9f86d081...png
├── avatars/                   # Optional (when includeAvatars=true), content-addressed <sha256>.<ext>
│   └── a1b2c3d4...jpg
└── manifest.json              # ALWAYS written as the LAST ZIP entry (formatVersion, counts, sha256, mediaIndex)
```

* **Derived data excluded**: FTS5 (`message_search_fts`) is never stored; importers trigger a background FTS5 rebuild after commit.
* **Unknown keys/entries**: Readers MUST ignore unknown JSON fields (`ignoreUnknownKeys = true`) and skip unrecognized ZIP paths.
* **Wire traces**: `includeWireTraces` defaults to `false`. Even when enabled, the exporter **unconditionally** runs `PolicyMerger.redactWireTraceJson` (headers + URL query secrets) regardless of `includeSecrets`.
* **Timestamps**: Strict UTC epoch milliseconds (`Long`). Unknown timestamps are serialized as `null`, never fabricated with `now()`.

---

## 2. OCBE v1 Streaming Encryption Envelope (`.onlychat.ocbe`)

44-byte fixed header:

| Offset | Length | Field | Value / Notes |
| --- | --- | --- | --- |
| 0 | 4B | `Magic` | ASCII `"OCBE"` (`4F 43 42 45`) |
| 4 | 1B | `Version` | `0x01` |
| 5 | 1B | `Cipher` | `0x01` (`AES-256-GCM-STREAM`, 64 KiB plaintext chunks) |
| 6 | 1B | `KDF` | `0x02` (`Argon2id`) or `0x01` (`PBKDF2-HMAC-SHA256`) |
| 7 | 1B | `Flags` | `0x00` (reserved) |
| 8 | 12B | `KDF Params` | Big-endian 3×`u32`: Argon2id `(memKiB, iterations, parallelism)` or PBKDF2 `(iterations, 0, 0)` |
| 20 | 16B | `Salt` | CSPRNG salt |
| 36 | 7B | `NoncePrefix` | CSPRNG prefix |
| 43 | 1B | `Reserved` | `0x00` |

* **Default Argon2id params**: `memKiB = 32768` (32 MiB), `iterations = 3`, `parallelism = 1` (tuned for Android ART heap and `<1.5s` unlock).
* **Decryptor DoS bounds**: Argon2id rejects `memKiB` outside `1024..131072`, `iterations` outside `1..16`, `parallelism` outside `1..4`; PBKDF2 rejects `iterations` outside `10_000..2_000_000`.
* **Chunk framing**: Each plaintext chunk (up to 65,536 bytes) is encrypted with:
  * Nonce (12B): `noncePrefix[0..6] || u32_be(chunkIndex) || isFinalByte(0x00/0x01)`
  * AAD (49B): `header[0..43] || u32_be(chunkIndex) || isFinalByte(0x00/0x01)`
  * Wire frame: `u32_be(ciphertextWithTagLen) || ciphertextWithTag`
* **Truncation & reorder detection**: The final frame (including empty 0-byte streams) MUST decrypt with `isFinal = 0x01`, and `chunkIndex` monotonically increments from `0`. Any tampering, reordering, or premature EOF fails GCM authentication immediately.

---

## 3. Streaming Zero-Plaintext-ZIP Pipeline & True ACID Restore

### Export
```text
JSONL / Media streams → ZipOutputStream → [optional OcbEncryptOutputStream] → SAF OutputStream
```
`manifest.json` is written as the final ZIP entry in a single pass. Zero temporary `.zip` files touch disk.

### Import
```text
1. Stream unpack   → SAF InputStream → [auto-detect OCBE → OcbDecryptInputStream] → ZipInputStream → cacheDir/ocb_staging/<jobId>/
                     (Zip Slip canonical path check + 2 GiB unpack cap + streaming SHA-256 per entry)
2. Verify manifest → Check format == "onlychat-backup", minReaderVersion <= 2, and every sha256 / mediaIndex entry.
                     Abort & wipe staging with zero DB writes on any mismatch.
3. Dry-run preview → Read-only diff returning new / conflicting / skipped counts; user picks conflict strategy:
                     SKIP_EXISTING | KEEP_NEWER | OVERWRITE_LOCAL | IMPORT_AS_COPY
4. Media commit    → Idempotently copy verified media to filesDir/attachments/<sha256>.<ext> & filesDir/avatars/<sha256>.<ext>.
5. Single ACID tx  → Acquire DatabaseMaintenanceMutex, open ONE SQLite WAL immediateTransaction, stream JSONL line-by-line
                     (O(1) heap) in dependency order (prompt_modules → providers → models[natural-key dedup] → assistants → conversations → messages).
6. Post-commit     → Apply optional prefs.json / sync_config.json, reset ftsIndexVersion = 0 for background FTS5 rebuild, wipe staging in finally.
```

---

## 4. `manifest.json` Schema

```json
{
  "format": "onlychat-backup",
  "formatVersion": 2,
  "minReaderVersion": 2,
  "appVersion": "1.1.0",
  "dbSchemaVersion": 7,
  "createdAtMs": 1797848000000,
  "includeSecrets": false,
  "includeWireTraces": false,
  "includeAttachments": true,
  "includeAvatars": true,
  "includeSyncConfig": false,
  "encrypted": true,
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
    "providers.jsonl": "...",
    "models.jsonl": "...",
    "assistants.jsonl": "...",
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
