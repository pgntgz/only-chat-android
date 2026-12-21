# OnlyChat v1.1.0 正式发版前加固、备份格式与远端同步定稿计划书

> **文档状态**：**已审定定稿**（纳入全部架构复审修正，供 `/compact` 后按里程碑顺序直接执行）。
>
> **目标版本**：`versionName = "1.1.0"`、`versionCode = 110`、数据库 `version = 7`
> **代码基线**：`v1.0.1`（commit `3d3b7a3`，已同步 `origin/master`）
> **已拍板决策**：
> 1. Release 签名私钥 `onlychat-release.jks`（`CN=pgntgz.org, OU=pgntgz.org, O=pgntgz.org`，RSA 4096，50 年）**绝不入公开仓库**，本机由 `.gitignore` 的 `keystore.properties` 加载，CI 由 Secrets 注入；
> 2. 手机现有 debug 签名正式版的数据过渡：在 **Phase 2 完成 OCB v2 后**，先出一次性 debug 签名过渡包导出加密 `.onlychat.ocbe` 备份 → 卸载旧正式版 → 安装 `pgntgz.org` 正式签名 `v1.1.0` 恢复；
> 3. KDF 选定 **Argon2id**（MIT 协议 BouncyCastle + R8 裁剪 + 真机基准调参）；
> 4. 远端同步优先交付稳健的手动同步（M3.1–M3.3），**后台自动增量同步（M3.4）列为独立可选项**，按实际进度决定是否顺手合入，且严格走 `WorkManager`（严禁后台拉起 FGS）。
>
> **开源协议与红线**：GNU AGPL-3.0-or-later；100% FOSS / F-Droid 合规（仅 `google()` + `mavenCentral()`）；纯聊天客户端（不做 Agent）；全 UI 禁用 Emoji；严禁读取或提交私人备份与签名私钥。

---

## 一、核心避坑总表（定稿硬性约束）

本计划书中每一项高危边界条件均已锁死工程约束，实施时**不得违反**：

| 风险点 | 致命后果 | 硬性防线（实施红线） |
| --- | --- | --- |
| **1. 导入“原子性”自相矛盾** | 50 会话分批 commit 中途失败留下半残库 | 外部 Staging + 全量 SHA-256 校验 → 幂等落盘内容寻址媒体 → **唯一一个 SQLite WAL `immediateTransaction`**（流式逐行读 JSONL，堆内存 $O(1)$）→ 提交后再重建 FTS5 |
| **2. 主线程 / `Application.onCreate()` 跑 `VACUUM`** | 几十 MB 数据库锁表数秒触发冷启动 ANR 或阻塞用户点开对话 | **严禁在 `Application.onCreate()` 跑 `VACUUM`**；改为首屏就绪后由 **`DatabaseMaintenanceMutex`** 保护的 `Dispatchers.IO` 一次性维护流程（附可见维护遮罩提示），执行前校验可用磁盘 `>= 2.5 × dbSize + 32 MB` |
| **3. Android 15 后台拉起前台服务必崩** | Android 12–15 退后台调用 `startForegroundService()` 抛 `ForegroundServiceStartNotAllowedException`，且 `dataSync` 有 24h 累计 6h 配额 | **严格双通道隔离**：用户前台主动触发的导出/恢复/手动同步 → `DataTransferService`（FGS `dataSync` + Android 15 `onTimeout`）；退后台静默自动同步（M3.4）→ **`WorkManager` `CoroutineWorker`**（绝不拉起 FGS） |
| **4. 换 ROM / 锁屏变动导致 Android Keystore 失效** | 换 ROM 或还原备份后解密本地缓存密钥直接抛异常卡死 / 崩溃循环 | Keystore **仅作本机免输密码缓存**，绝不设 `setUserAuthenticationRequired(true)`；捕获一切 `GeneralSecurityException` / `KeyStoreException` 后自动清空失效缓存、降级为 `LOCKED_NEEDS_PASSPHRASE` 友好重输口令；同时支持在加密 `.ocbe` 备份中打包同步配置，刷机后单文件还原 |
| **5. 纯 Java Argon2id 耗时/GC & 明文 ZIP 落盘 & Zip Slip** | 64 MiB 纯 Java Argon2id 可能卡 2–5s 甚至低配机 OOM；先解完整 `.zip` 落盘既双倍占空间又留明文；恶意 ZIP 路径穿越写文件 | M2.1 **必须跑真机基准测试**，若 `64 MiB / t=3` 超过 **1.5s** 立即改默认 **`32 MiB / t=3 / p=1`**，解密端按头参数读取并设 DoS 上限（`<=128 MiB`）；全链路直接管道 **`OcbDecryptInputStream → ZipInputStream`**（零明文 `.zip` 落盘）；强制校验每个 entry 规范路径防 **Zip Slip** |
| **6. 模型主键 `hashCode()` 造“双胞胎”且漏算 `providerId`** | 实查发现 `ChatViewModel.kt:1160` 刷新远程模型就会造双胞胎并清空收藏/策略 | `MIGRATION_6_7` 合并存量重复 `(providerId, baseModelId)` 并重写引用 + 建 **`UNIQUE(providerId, baseModelId)`**；统一自然键 Upsert（命中旧记录保留原 `id`/收藏/策略）；新模型 ID 用 `mdl-` + `SHA-256("$providerId\u0000$baseModelId").take(16)` |
| **7. 历史 `wireTraceJson` 裸奔 + 导出二次泄漏** | 旧版 DB 中存着未脱敏 `Authorization` / `x-goog-api-key` | `MIGRATION_6_7` 原地脱敏 + 维护态 `wal_checkpoint(TRUNCATE); VACUUM;` 物理擦除空闲页；导出默认关闭 `includeWireTraces`（提供显式开关），且导出管线**无条件再过一遍脱敏器做双保险** |
| **8. `ThinkingCapabilityRegistry` 缓存永久锁死错误档位** | 仅持久化不设 TTL，上游改政策或临时网络抽风后永久卡在错误思考等级 | 缓存键锁死 **`(providerId, baseModelId)`**；每条记录带 `learnedAtMs` 与 **14 天 TTL 自动过期**；修改 Provider `baseUrl/type` 或修改/删除 ModelPreset 时**自动定向清除**对应条目 |
| **9. 远端同步 S3 分页漏文件 & `convs/` 碎片爆炸** | S3 `ListObjectsV2` 单页最多 1000 条不翻页会静默漏去重/GC；高频同步在扁平 `convs/` 堆出上千碎片拖慢 WebDAV 限流与 SAF | `S3StorageAdapter.list()` **强制循环翻页** `IsTruncated` + `NextContinuationToken`；后台同步加 **15–30 分钟冷却防抖**；同设备推送后**主动裁剪超出安全窗口的旧未引用分片**（每会话最多保留最近 2 个未引用历史版或 24h 宽限期，7 天作为跨设备终极兜底）+ 本地缓存远端 `blobs/` 集合减少 `PROPFIND` |

---

## 二、精细化任务次序与里程碑依赖图

因为本版本跨度大，拆分为 **11 个严格有序、各自可独立编译+单测+提交检查点的小里程碑**，严禁跨序并发改炸代码库：

```text
Phase 1（安全止血 + 债清 + 正式签名）
  M1.1  DB v6→v7 迁移（wireTrace脱敏 + 模型去重/UNIQUE + updatedAt + sync_tombstones）与单测
  M1.2  安全非阻塞 VACUUM 维护管线（DatabaseMaintenanceMutex + 磁盘余量检查 + 遮罩提示）
  M1.3  技术债清零（25处 CodeTextStyle + 多行 SSE 解析 + ThinkingRegistry 持久化+TTL + 本地内容寻址媒体）
  M1.4  正式 Release 签名配置（pgntgz.org 私钥本机生成不入库 + CI SLSA Workflow + apksigner 验签）
        ──► [CheckPoint 1：全量单测 + Debug/Release 构建 + 验签绿灯]

Phase 2（OCB v2 备份规范与实现 + 前台保活 + 手机数据过渡）
  M2.1  修订 docs/BACKUP_FORMAT.md + 实现 OcbCrypto（流式 AES-256-GCM + BouncyCastle Argon2id + 基准调参）
  M2.2  实现 OcbBackupExporter / OcbBackupImporter（规范排序 + 管道直连零明文ZIP落盘 + Zip Slip + 单事务真ACID）
  M2.3  实现 DataTransferService（FGS dataSync + 进度/取消通知 + WakeLock + Android 15 onTimeout + 孤儿清理）
  M2.4  设置页/导入页 UI 集成（加密导出/WireTrace开关/含同步配置/Dry-run预览/冲突策略）+ 过渡包迁移手机数据
        ──► [CheckPoint 2：全量往返单测 + 真机 3 万条切后台导出恢复验收]

Phase 3（统一远端同步引擎：WebDAV + S3/R2 + Syncthing）
  M3.1  SyncVaultLayout + SyncCryptoEnvelope（DEK + HKDF + Android Keystore 失效无损降级）+ SyncEngine 核心（Push/Pull/冲突副本/Tombstone/Safe GC）
  M3.2  三大纯 FOSS 适配器（WebDavStorageAdapter + S3StorageAdapter[SigV4+分页+R2] + SyncthingSafAdapter[DocumentsContract批量查表]）
  M3.3  设置 → 远端同步 UI + 接入 DataTransferService（手动同步、连接测试、口令管理、冲突报告、Keystore重置解锁引导）
  M3.4  [可选·视进度] WorkManager 后台自动增量同步（严格走 CoroutineWorker，绝不拉 FGS，含防抖冷却与仅 Wi-Fi 约束）
        ──► [CheckPoint 3：SigV4向量/分页/并发冲突单测 + 全套正式发布 v1.1.0]
```

---

## 三、Phase 1 详细设计（M1.1 – M1.4）

### M1.1：数据库统一迁移 `OnlyChatDatabase` `v6 → v7`

* **涉及文件**：`Entities.kt`、`Daos.kt`、`OnlyChatDatabase.kt`、`ApiPolicy.kt`、`ModelIdGenerator.kt`（新）、`ChatRepository.kt`、`ChatViewModel.kt`、`ProviderDetailScreen.kt`、`ProviderRestoreHelper.kt`、`app/schemas/.../7.json`。
* **变更清单**：
  1. **增强 `PolicyMerger.redactHeaders` 与 URL 脱敏**：
     * 精准命中：`authorization`、`proxy-authorization`、`x-goog-api-key`、`api-key`、`x-api-key`、`cookie`、`set-cookie`。
     * 子串兜底：Header Key（忽略大小写）含 `auth`、`key`、`token`、`secret`、`cookie` 均脱敏。
     * 新增 `PolicyMerger.redactUrlSecrets(url)`：脱敏 URL 查询参数中 `key=`、`api_key=`、`token=`、`access_token=`。
  2. **`MIGRATION_6_7` 执行步骤**（Room 2.7 `SQLiteConnection` 同步接口）：
     * **Step A（历史 `wireTraceJson` 原地脱敏）**：逐行扫描 `message_variants WHERE wireTraceJson IS NOT NULL AND wireTraceJson != ''`，反序列化 `WireTrace`（或宽松 `JsonObject`），对 `requestHeaders` 与 `url` 脱敏并回写。
     * **Step B（`model_presets` 存量去重与引用重定向）**：
       * 查出重复 `(providerId, baseModelId)` 分组；按 `isFavorite DESC, (defaultPolicyJson != '{}') DESC, referencedCount DESC, id ASC` 选出唯一 Survivor。
       * `UPDATE conversations SET activeModelId = ? WHERE activeModelId = ?`、`UPDATE assistants SET defaultModelId = ? WHERE defaultModelId = ?`，随后删除 Loser 行。
       * 建唯一索引：`CREATE UNIQUE INDEX IF NOT EXISTS index_model_presets_providerId_baseModelId ON model_presets (providerId, baseModelId)`。
     * **Step C（同步时间戳列与墓碑表）**：
       * `ALTER TABLE providers ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0`（回填当前毫秒）；
       * `ALTER TABLE model_presets ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0`（回填当前毫秒）；
       * 建 `sync_tombstones(entityType TEXT NOT NULL, entityId TEXT NOT NULL, deletedAt INTEGER NOT NULL, PRIMARY KEY(entityType, entityId))`。
  3. **新建 `ModelIdGenerator.kt` 与统一自然键 Upsert**：
     ```kotlin
     fun deterministicModelId(providerId: String, baseModelId: String): String {
         val canonical = "${providerId.trim()}\u0000${baseModelId.trim()}"
         return "mdl-" + sha256Hex(canonical).take(16)
     }
     ```
     * `ChatRepository.upsertModelsByNaturalKey(...)`：先按 `findByProviderAndModel(providerId, baseModelId)` 查表；**命中则复用原 `id` 并保留 `isFavorite`、`defaultPolicyJson` 与自定义 `displayName`**，仅更新 `contextLength` 与 `updatedAt`；未命中才用 `ModelIdGenerator` 生成新 ID。
     * 全量替换 `ChatViewModel.importFetchedModels`、`ProviderDetailScreen` 手动添加、`ProviderRestoreHelper`。
     * 在 `ChatRepository` 删除对话/角色/模块/服务商/模型时，同事务写入 `sync_tombstones`（恢复/重建同 ID 时清理对应墓碑）。
  4. **单测**：`DatabaseMigrationV6ToV7Test.kt`（使用 `BundledSQLiteDriver` JVM 测试预构造 v6 库：插入含明文 `Bearer sk-secret-123456` 的 `wireTraceJson` 和 3 条重复 `(providerId, baseModelId)` 模型及对话引用 → 跑 `MIGRATION_6_7` → 断言零明文残留、零双胞胎、外键引用重定向准确、重复插入被 `UNIQUE` 拦截）。

### M1.2：非阻塞安全 `VACUUM` 维护管线（零 ANR 保证）

* **涉及文件**：`DatabaseMaintenanceCoordinator.kt`（新）、`UiPrefs.kt`、`OnlyChatApplication.kt`、`MainActivity.kt`、`SettingsSubScreens.kt`。
* **核心机制**：
  1. `OnlyChatApplication.onCreate()` **不做任何主线程 DB 阻塞或直接 `VACUUM`**；仅通过 `UiPrefs.wireTraceVacuumVersion`（默认 0，目标 1）标记“待执行物理擦除”。
  2. 提供全局 `DatabaseMaintenanceMutex`（后续 Phase 2 备份恢复与 Phase 3 同步写库也共用此互斥锁，防止并发冲突）。
  3. 首屏 `MainActivity` 渲染完成后触发 `maintenanceCoordinator.runPendingMaintenanceIfNeeded()`（跑在 `Dispatchers.IO`）：
     * 若 `wireTraceVacuumVersion >= 1`，立即 noop。
     * 先检查磁盘余量：`StatFs(dbDir).availableBytes >= dbFile.length() * 2.5 + 32L * 1024 * 1024`；若磁盘不足，不强行 `VACUUM`，将状态设为 `NEEDS_FREE_SPACE`（并在 `设置 → 数据与搜索索引` 显示手动「清理数据库残留页」按钮）。
     * 磁盘充足时获取 `DatabaseMaintenanceMutex`，向 UI 发射 `MaintenanceState.Running("正在安全擦除旧版请求日志残留并整理数据库…")`（渲染轻量非阻塞进度遮罩，防止用户在锁表瞬间误操作引发等待焦虑），在事务外执行 `PRAGMA wal_checkpoint(TRUNCATE);` 与 `VACUUM;`，完成后置 `wireTraceVacuumVersion = 1` 并释放遮罩。
  4. **单测**：对真实临时 `.db` 文件执行脱敏 + `wal_checkpoint(TRUNCATE)` + `VACUUM` 后，**直接以原始字节流扫描整个 `.db` 文件**，断言不存在任何测试用 `sk-secret-` / `AIzaTestKey` 字节串！

### M1.3：技术债清零（排版统一 + SSE 规范 + 思考缓存 TTL + 内容寻址媒体）

1. **统一全部 25 处硬编码 `CodeTextStyle` → `rememberCodeTextStyle()`**：
   * 覆盖 `ModelPickerSheet.kt` (2)、`Composer.kt` (2)、`PolicyBottomSheet.kt` (7)、`ProviderDetailScreen.kt` (5)、`ProvidersScreen.kt` (1)、`SettingsGroup.kt` (3)、`ImportScreen.kt` (5)。
2. **修复 `LlmStreamingClient.kt` 多行 SSE `data:` 解析**：
   * 遵循 WHATWG SSE 规范：累积连续 `data:` 行（`\n` 拼接），遇到空行或 EOF 时派发完整 payload；单行 `[DONE]` 立即结束；忽略 `:` 注释行。补齐 `SseParserTest.kt`（覆盖单行、多行拆分 JSON、注释保活、尾部无换行）。
3. **`ThinkingCapabilityRegistry` 持久化 + 14 天 TTL + 定向失效**：
   * 缓存键锁死 **`"${providerId.trim()}:${baseModelId.trim().lowercase()}"`**（区分不同服务商/代理端点！）。
   * 存储结构 `LearnedThinkingEntry(specType, value, learnedAtMs)`，序列化至 `UiPrefs.learnedThinkingCacheJson`。
   * 读取时若 `now - learnedAtMs > 14L * 86_400_000L` 自动视为过期并移除。
   * **自动定向失效钩子**：在 `ChatRepository` 更新 Provider（`baseUrl` 或 `type` 变更）或更新/删除 `ModelPresetEntity` 时自动调用 `ThinkingCapabilityRegistry.invalidateForProvider(providerId)` / `invalidateForModel(providerId, baseModelId)`。
   * 在 `设置 → API 与高级策略` 增加「清除已学习的思考参数缓存」入口。
4. **本地附件与头像内容寻址（`AttachmentStorage.kt`）**：
   * 新导入的附件/头像计算 SHA-256，写临时文件后原子重命名为 `filesDir/attachments/<sha256>.<ext>`（目标已存在直接复用，零重复存储）；100% 兼容存量 `img_<UUID>.jpg`。

### M1.4：正式 Release 签名配置与 CI 流水线

* **本机生成私钥**（严禁入库）：
  ```bash
  keytool -genkeypair -v \
    -keystore app/keystore/onlychat-release.jks \
    -storetype PKCS12 \
    -keyalg RSA -keysize 4096 \
    -validity 18250 \
    -alias onlychat \
    -dname "CN=pgntgz.org, OU=pgntgz.org, O=pgntgz.org"
  ```
* **`.gitignore` 补充**：新增 `keystore.properties`（`*.jks` / `*.keystore` 已在 `.gitignore` 第 27–28 行）。
* **`app/build.gradle.kts` 双路签名读取**：
  * 优先环境变量（`ONLYCHAT_KEYSTORE_PATH` / `ONLYCHAT_KEYSTORE_PASSWORD` / `ONLYCHAT_KEY_ALIAS` / `ONLYCHAT_KEY_PASSWORD`），次选项目根目录 `keystore.properties`。
  * 若存在 `ONLYCHAT_REQUIRE_RELEASE_SIGNING=true` 且缺少签名配置，构建直接失败（杜绝 CI 漏签）；无配置且未要求强制签时（F-Droid / 贡献者本地验证），生成未签名 Release APK，不再静默回退 debug 密钥！
  * `debug` buildType 维持默认 debug keystore + `applicationIdSuffix = ".debug"`。
* **新增 `.github/workflows/build-and-release.yml`**：照 `QuietFlow` 风格触发（tag push / `workflow_dispatch`），跑 `testDebugUnitTest`，从 `secrets.ONLYCHAT_KEYSTORE_BASE64` 还原临时 keystore 签名 `assembleRelease`，输出 `.sha256` + GitHub SLSA Build Provenance Attestation + GitHub Release。
* **验证**：用 Android SDK `apksigner verify --print-certs releases/OnlyChat-v1.1.0-release.apk` 确认签名者为 `CN=pgntgz.org, OU=pgntgz.org, O=pgntgz.org`。

---

## 四、Phase 2 详细设计（M2.1 – M2.4）

### M2.1：修订 `docs/BACKUP_FORMAT.md` + `OcbCrypto`（流式 AES-256-GCM + Argon2id）

* **依赖引入**：`gradle/libs.versions.toml` 新增 `org.bouncycastle:bcprov-jdk18on`（MIT 协议，Maven Central），在 `proguard-rules.pro` 仅保留 Argon2id 所需最小类，实测 Release APK 增量（目标 `<100 KB`）。
* **`OCBE` v1 二进制容器规范（`OcbCrypto.kt`）**：
  * 44 字节固定头：`Magic "OCBE"` (4B) + `Version 0x01` (1B) + `Cipher 0x01 (AES-256-GCM-STREAM 64KiB)` (1B) + `KDF 0x02 (Argon2id) | 0x01 (PBKDF2)` (1B) + `Flags` (1B) + `KDF Params` (12B) + `Salt` (16B) + `NoncePrefix` (7B) + `Reserved` (1B)。
  * 每块 Nonce：`noncePrefix[0..6] || u32_be(chunkIndex) || isFinalByte(0x00/0x01)`；每块 AAD：`header[0..43] || u32_be(chunkIndex) || isFinalByte`。
  * 提供标准流封装 **`OcbEncryptOutputStream`** 与 **`OcbDecryptInputStream`**（恒定 ~128 KiB 内存），支持直接与 `ZipOutputStream` / `ZipInputStream` 管道串接。
  * **真机基准调参与 DoS 防护**：
    * 编写基准测试在真机上测 `m=65536 KiB (64 MiB), t=3, p=1` 与 `m=32768 KiB (32 MiB), t=3, p=1` 耗时与 GC 表现；**若 64 MiB 超过 1.5s，立即定默认创建参数为 `32 MiB / t=3 / p=1`**。
    * 解密时校验头部参数边界（`memKiB <= 131072`、`iterations <= 16`、`parallelism <= 4`），防止恶意伪造头触发 OOM。
    * 提供密码字节数组擦除（`Arrays.fill(..., 0)`），KDF 在 `Dispatchers.Default` 运行。

### M2.2：`OcbBackupExporter` & `OcbBackupImporter`

* **规范确定性排序（所有 JSONL UTF-8 无 BOM、LF 换行）**：
  * `prompt_modules.jsonl`：`sortOrder ASC, id ASC`
  * `providers.jsonl`：`sortOrder ASC, id ASC`
  * `models.jsonl`：`providerId ASC, baseModelId ASC, id ASC`
  * `assistants.jsonl`：`isDefault DESC, sortOrder ASC, id ASC`
  * `conversations.jsonl`：`id ASC`
  * `messages.jsonl`：**`conversationId ASC, nodeIndex ASC, id ASC`**（单行一节点，内嵌 `variants[]` 按 **`variantIndex ASC, id ASC`** 排序；若未来引入 `parentNodeId` 真树结构，按拓扑序父先于子）。
* **流式零明文 ZIP 落盘管道**：
  * **导出**：`JSONL / Media streams → ZipOutputStream → [可选 OcbEncryptOutputStream] → SAF OutputStream`。`manifest.json`（含全量 `sha256`、`counts`、`mediaIndex`）作为**最后一个 ZIP entry** 写入，单趟完成、零临时 `.zip` 落盘！
  * **导出安全选项**：
    * `includeSecrets`（默认 `false`）：开启时 UI 默认强制启用加密，且可一并包含 `sync_config.json`（WebDAV/S3 端点与凭证，方便刷机后单包无损恢复）。
    * `includeWireTraces`（默认 `false`）：可选开启，且**无论 `includeSecrets` 真假，导出管线均强制再过一遍 `PolicyMerger.redactHeaders` + URL 脱敏**。
  * **导入（真 ACID 单事务）**：
    1. `SAF InputStream → [自动识别 OCBE Magic → OcbDecryptInputStream] → ZipInputStream` 直接流式解入隔离 Staging 目录 `cacheDir/ocb_staging/<jobId>/`，**零明文 `.zip` 落盘**；
    2. 每个 ZIP entry 写入前强制 **Zip Slip 规范路径校验**（`target.canonicalFile.path.startsWith(stagingDir.canonicalFile.path + File.separator)`）+ 解压总量熔断，边解边算 SHA-256；
    3. 读到 `manifest.json` 后校验 `formatVersion`、`minReaderVersion` 与全量 `sha256` / `mediaIndex`（任意不符立刻报错清 Staging，DB 零触碰）；
    4. Dry-run 只读扫描输出新增/冲突/跳过统计，用户确认冲突策略（`SKIP_EXISTING` | `KEEP_NEWER` | `OVERWRITE_LOCAL` | `IMPORT_AS_COPY`）；
    5. 媒体文件先幂等原子落盘至 `filesDir/attachments/<sha256>.<ext>` 与 `filesDir/avatars/<sha256>.<ext>`；
    6. 获取 `DatabaseMaintenanceMutex`，开启**唯一一个** `db.useWriterConnection { immediateTransaction { ... } }` 按依赖序流式逐行入库（模型严格走自然键去重，堆内存 $O(1)$）；
    7. 事务提交后应用 `prefs.json`（及可选 `sync_config.json`，在新设备用本机新 Keystore 封装），重置 `ftsIndexVersion = 0` 触发后台 FTS5 重建，`finally` 清理 Staging。

### M2.3：`DataTransferService`（前台交互任务保活服务）

* **定位**：**仅承载用户前台主动发起的导出、恢复与手动同步**，严禁从后台拉起。
* **实现细节**：
  * `AndroidManifest.xml` 声明 `<service android:name=".service.DataTransferService" android:exported="false" android:foregroundServiceType="dataSync" />`。
  * 持有 `Application` 级任务注册表与 `StateFlow<TransferProgress>`，Activity 旋转/重建/切后台重回可无缝重新绑定进度 UI。
  * 通知栏实时展示阶段、进度条与「取消」按钮；持有 30 分钟超时 `PARTIAL_WAKE_LOCK`；覆写 Android 15 `onTimeout(startId, fgsType)` 优雅取消任务并 `stopSelf()`；调用处包裹 `ForegroundServiceStartNotAllowedException` 防御。
  * `OnlyChatApplication.onCreate()` 异步清理上次强杀遗留的 `cacheDir/ocb_staging/*` 与 `.tmp` 文件。

### M2.4：UI 集成与你手机旧正式版无损过渡

* 在 `SettingsSubScreens.kt`（「数据与搜索索引」）新增「导出 OnlyChat 备份」与「恢复 OnlyChat 备份」入口；`ImportScreen.kt` 支持直接选择 `.onlychat.ocbe` / `.onlychat.zip`。
* **过渡发版节点**：此时为你编译一次性 debug 签名的过渡包导出手机正式版全量加密 `.onlychat.ocbe` → 卸载旧 debug 签名正式版 → 安装 `pgntgz.org` 正式签名版恢复验证。

---

## 五、Phase 3 详细设计（M3.1 – M3.4）

### M3.1：统一同步仓库布局 + 零知识加密与 Keystore 无损降级 + `SyncEngine`

* **统一远端布局**（WebDAV / S3-R2 / Syncthing 100% 一致）：
  ```text
  onlychat-sync/
  ├── vault.json                             # formatVersion=1, e2ee, kdfParams, wrappedDek
  ├── heads/
  │   └── dev_<deviceId>.json                # 每设备独占写！列出 catalogHash + 各 convId→revHash
  ├── meta/
  │   └── catalog_<sha256_16>.json[.ocbe]    # 不可变：prompt_modules + assistants + providers(可选密钥) + models + sync_tombstones
  ├── convs/
  │   └── <convId>_<revHash16>.json[.ocbe]   # 不可变单会话规范快照（10–200 KB）
  └── blobs/
      └── <sha256>[.ocbe]                    # 不可变内容寻址媒体池（扁平目录，零多级 MKCOL）
  ```
* **DEK 密钥信封与 Android Keystore 刷机/失效无损降级（`SyncKeyManager.kt`）**：
  * 远端 `vault.json` 存 Argon2id 包装后的 `wrappedDek`（**唯一真相源**）；每对象加密用 `HKDF-SHA256(DEK, info="onlychat-sync-v1:" + canonicalPath)` 派生子密钥并把 `canonicalPath` 绑进 AAD。
  * 本机 Android Keystore 密钥（AES-256-GCM，**明确不设** `setUserAuthenticationRequired(true)` 和 `setInvalidatedByBiometricEnrollment(true)`）仅用于加密缓存已解锁 DEK 与 WebDAV/S3 密码。
  * **失效降级协议**：读取本地缓存时捕获全部 `GeneralSecurityException` / `KeyStoreException` / `IllegalStateException` → 自动删除坏掉的 Keystore 别名与密文缓存 → 状态置为 `SyncAuthState.LOCKED_NEEDS_PASSPHRASE`（保留明文端点 URL / Bucket / 目录 URI 不丢）→ UI 展示温和引导卡片，输入一次同步口令即可从远端 `vault.json` 重新解封 DEK 并用新 ROM 的 Keystore 重建缓存，**绝不闪退、绝不丢云端数据**！
* **增量同步、冲突不丢消息、同设备分片压实与 Safe GC（`SyncEngine.kt`）**：
  * 本地新增轻量状态表/文件 `local_sync_state`（记录各 `convId` 上次同步基线 `baseRevHash` 与已确认存在的远端 `blobs` 集合，省去日常推送的 `blobs/` 全量列举）。
  * **Push**：仅上传新增 `blobs/` → 仅上传变动的 `convs/<id>_<newHash>` → 必要时上传新 `meta/catalog_<hash>` → **最后更新 `heads/dev_<myId>.json`**。
  * **Pull & Merge**：合并全部其他设备的 `heads/dev_*.json`：
    * 单边修改 → 快进覆盖；
    * 双边离线改同一会话（`localRev != baseRev && remoteRev != baseRev`）→ 较新 `updatedAt` 留主会话，另一方存为新 UUID 冲突副本 `（同步冲突 · <设备名>）`，绝不静默丢消息；
    * 删除同步 → 对比 `sync_tombstones.deletedAt` 与 `updatedAt`，防止复活；
    * 元数据（角色/模块/服务商/模型）→ 按 `updatedAt` LWW 合并，模型走自然键防双胞胎；
    * 合并写入本地 DB 时同样在 `DatabaseMaintenanceMutex` 保护下走**单事务 ACID 提交** + 触发增量 FTS5 更新。
  * **防 `convs/` 碎片爆炸的分层清理（Compaction + Safe GC）**：
    * 每次同步完成后扫描未被**任何** `heads/*.json` 引用的 `convs/*.json` / `meta/*.json`：
      * 同一 `convId` 下未被引用的历史碎片超过 **2 个** 且早于 **24 小时** → 主动裁剪最老碎片；
      * 任意未被引用且早于 **7 天** → 终极回收。

### M3.2：三大纯 Kotlin FOSS 存储适配器

统一 6 方法接口 `RemoteStorageAdapter`：`ensureRoot()`, `list(dir)`, `exists(path)`, `get(path)`, `put(path, stream, contentLength)`, `delete(path)`。

1. **`WebDavStorageAdapter`**（纯 OkHttp）：`PROPFIND` (Depth: 1)、`MKCOL`、`HEAD`、`GET`、`PUT`、`DELETE`；Basic / Bearer 鉴权；兼容 Nextcloud / Alist / 坚果云 / 自建 Nginx WebDAV；对 429/503 带指数退避重试。
2. **`S3StorageAdapter`**（纯 Kotlin AWS SigV4 over OkHttp，零 AWS SDK）：
   * 完整实现 SigV4 签名（`HMAC-SHA256`、`x-amz-content-sha256`），兼容 **Cloudflare R2**（`region = "auto"`、自定义 Endpoint）、MinIO、Backblaze B2、AWS S3，支持 **Path-style / Virtual-host style** 切换。
   * **强制分页**：`list(dir)` 使用 `ListObjectsV2` 循环拉取，只要 XML 返回 `<IsTruncated>true</IsTruncated>` 就携带 RFC 3986 规范编码的 `continuation-token=<NextContinuationToken>` 继续下一页，直到 `false`——彻底消灭 >1000 文件静默截断。
3. **`SyncthingSafAdapter`**（Android SAF，无 `MANAGE_EXTERNAL_STORAGE`）：
   * `ACTION_OPEN_DOCUMENT_TREE` + `takePersistableUriPermission`。
   * **高性能目录查询**：禁用慢速 `DocumentFile.findFile()`，直接使用 `DocumentsContract.queryChildDocuments()` 单次 Binder IPC 构建 `Map<String, Uri>`。
   * 读取 `heads/` 时对极端情况可能出现的 `.sync-conflict-*` 文件做兼容识别合并。

### M3.3：远端同步 UI 与手动同步闭环

* 在 `设置` 新增「远端同步」独立子页（同步注册进 `SettingsRegistry` 支持设置搜索）：
  * 后端选择：WebDAV / S3 & Cloudflare R2 / Syncthing 文件夹；
  * 一键「测试连接」、初始化/解锁同步加密口令（含 Syncthing 可选明文模式开关）、一键「立即同步」（走 `DataTransferService` 前台服务展示进度）、是否同步服务商 API Key 独立开关、最近同步摘要与冲突记录、Keystore 重置后的「重新输入口令解锁」卡片。

### M3.4：[可选·视进度] `WorkManager` 后台自动增量同步

* 引入 AndroidX `androidx.work:work-runtime-ktx`（FOSS 合规）。
* **执行通道硬隔离**：使用标准 `CoroutineWorker`（**绝对不调用 `startForegroundService` 或 `setForeground`**，零 Android 15 崩溃风险，零 `dataSync` 配额消耗）。
* **防碎片冷却机制**：
  * 退后台/对话变更入队 `OneTimeWorkRequest` 时附加 `setInitialDelay(2, TimeUnit.MINUTES)` + `ExistingWorkPolicy.REPLACE`，并检查距上次自动推送是否已满 **20 分钟冷却期**（可配置 15 / 30 / 60 分钟）；
  * 绑定 `Constraints(requiredNetworkType = if (wifiOnly) UNMETERED else CONNECTED, requiresBatteryNotLow = true)`。
  * 若本机处于 `LOCKED_NEEDS_PASSPHRASE` 状态则静默跳过并在下次打开 App 时温和提示，不刷屏通知。

---

## 六、最终发版验收清单（v1.1.0 Release Gate）

- [ ] `DatabaseMigrationV6ToV7Test`：原始 `.db` 字节扫描零明文 API Key、`model_presets` 零双胞胎且收藏/策略零丢失
- [ ] `SseParserTest` & `ThinkingCapabilityRegistryTest`：多行 SSE 完整解析、`(providerId, baseModelId)` 持久化 + 14 天 TTL + 改配置定向失效
- [ ] `OcbCryptoTest` & `OcbBackupRoundTripTest`：流式加密/解密零明文 `.zip` 落盘、篡改头/块/截断拒收、Zip Slip 拦截、单事务异常回滚零残留、确定性字节一致导出、真机 Argon2id 耗时实测 `<1.5s`
- [ ] `S3SigV4Test` & `SyncEngineTest`：AWS SigV4 官方向量、>1000 对象 `ListObjectsV2` 多页翻页、双端并发冲突保留副本零丢消息、墓碑防复活、Keystore 异常无损降级
- [ ] `apksigner verify --print-certs` 验证 Release APK 签名主体为 `CN=pgntgz.org, OU=pgntgz.org, O=pgntgz.org`，且 `git status` / 历史提交零 `.jks` / `keystore.properties` / 私人备份泄漏
- [ ] 过渡迁移验收：手机旧 debug 签名正式版数据无损导入 `pgntgz.org` 正式签名 `v1.1.0`
