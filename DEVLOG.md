# Only-Chat 开发日志与项目基线 (DEVLOG)

> **使用约定**：本文件作为跨会话/上下文压缩后的唯一真相来源（Single Source of Truth）。每次工作结束前，必须在文末的「开发日志」追加本次完成的内容、关键决策、遗留问题与下一步计划。

---

## 0. 上下文压缩快速交接卡片 (Handoff Checkpoint)

* **当前版本**：`v0.12.0` (`versionCode = 12`)，Git Tag `v0.12.0`
* **稳定 APK 输出目录**：`releases/`（已列入 `.gitignore`）
  * **Release（推荐日常使用）**：`releases/OnlyChat-v0.12.0-release.apk`（启用 R8 混淆压缩与 Baseline Profile，包名 `dev.onlychat.app`，debug key 签名便于自用）
  * **Debug**：`releases/OnlyChat-v0.12.0-debug.apk`（包名 `dev.onlychat.app.debug`，可与 Release 并存但数据互相独立）
* **后续版本发布规范**：每次可测里程碑递增 `app/build.gradle.kts` 中的 `versionCode` / `versionName`，执行 `exportDebugApk` 与 `exportReleaseApk` 导出到 `releases/`，更新本 `DEVLOG.md` 并提交 Git Commit + Tag。
* **工具链**：AGP `8.10.1`、`compileSdk = 36`（已安装 `platforms;android-36`）、`minSdk = 29`、`targetSdk = 35`、Compose BOM `2025.10.00`、`material3 = 1.4.0`、`profileinstaller = 1.4.1`。
* **本机已验证构建命令**（Gradle 需要本机 native 库/Maven 访问，需 `BypassSandbox: true`）：
  ```bash
  /home/archuser/.gradle/wrapper/dists/gradle-8.11.1-bin/bpt9gzteqjrbo1mjrsomdt32c/gradle-8.11.1/bin/gradle testDebugUnitTest assembleDebug assembleRelease exportDebugApk exportReleaseApk --no-daemon
  ```
* **不可违背红线（Invariants）**：
  1. **严禁读取工作区内两份私人历史备份压缩包（`cherry-studio.202612191626.zip`、`rikkahub_backup_20261219_162835.zip`）的任何聊天正文内容**；仅允许结构/Schema 级脚本分析，且绝不可提交进 Git。
  2. **100% FOSS / F-Droid 合规**：仅使用 `google()` 与 `mavenCentral()`，禁止 Google Play Services、Firebase、闭源 SDK 与已弃用的 `material-icons-extended`。
  3. **UI 规范**：严格遵循 Material Design 3（参考 sing-box for Android 的清爽风格）+ 统一 Material Symbols Rounded 矢量图标；参数面板必须用直白中文解释每个参数的含义并标注实际线上传输名（如 `便宜优先 (:floor)`），绝不阉割 API 能力。
  4. **拒绝臃肿**：不做本地 Agent、不做 MCP、不做终端沙盒。
* **代码模块地图 (`app/src/main/java/dev/onlychat/app/`)**：
  * `data/model/`：`ApiPolicy.kt`（2026 三大服务商策略 + `autoMinThinking` + 四层合并）、`ThinkingCapabilityRegistry.kt`（热门模型最低思考能力表）、`MessageModels.kt`、`PromptAssembler.kt`
  * `data/db/`：`Entities.kt`、`Daos.kt`、`OnlyChatDatabase.kt`（Room v2 + `MIGRATION_1_2` + `PromptModuleEntity` + `AssistantEntity` + 多版本节点 `MessageNode`/`MessageVariant` + `MessageVariantFtsEntity` FTS4）
  * `data/importer/`：`ImportModels.kt`、`StreamingJsonReader.kt`（零依赖流式 JSON 读取器）、`CherryStudioImporter.kt`（`.zip`/`.json` 流式导入 + 临时 SQLite 块索引）、`RikkaHubImporter.kt`（`.zip`/`.db` 只读游标分页导入 + 全变体与元数据保真）
  * `data/prefs/`：`UiPrefs.kt`（主题模式、动态取色、纯黑背景、触感反馈偏好）
  * `data/repository/`：`ChatRepository.kt`（默认服务商/助手/提示词模块预置与 CRUD）
  * `api/`：`RequestBuilder.kt`（OpenRouter / NanoGPT / Gemini 原生 REST 请求构造）、`LlmStreamingClient.kt`（OkHttp SSE 流式 + `/models` 拉取）
  * `ui/assistants/`：`AssistantsScreen.kt`（`角色 / 提示词模块` 双标签页管理）、`AssistantDetailScreen.kt`（角色编辑、模块挂载排序、实时合成预览）
  * `ui/importer/`：`ImportScreen.kt`（文件选择、Dry-Run 预扫描、冲突策略选择与实时导入进度）
  * `ui/common/`：`Haptics.kt`（统一触感反馈工具）、`SettingsGroup.kt`（连接式分组卡片、`SwitchItem`、`ChoiceItem`、`SegmentedChoice`、`SliderItem`）
  * `ui/markdown/`：`MarkdownBlock.kt`、`MarkdownParser.kt`（CommonMark GFM + 流式未闭合代码块检测）、`CodeHighlighter.kt`（后台词法高亮 + LRU 缓存）、`MarkdownBlockViews.kt`
  * `ui/chat/`：`ChatViewModel.kt`（块级扁平化 + 55ms 节流 + 多版本切换/重生成 + 角色筛选与模块合成 + 自动最低思考降级重试链 + 上下文压缩检查点截断）、`ChatScreen.kt`、`ChatComponents.kt`（含 `CompactionCardView` 与精简 Token/缓存栏）、`Composer.kt`（舒展 8 行输入 + 左侧模型选择/工具图标 + 右侧思考程度滑块面板）、`ConversationDrawer.kt`（角色优先列表 + 弹出式 `RolePickerSheet`）、`TimelineSheet.kt`（长对话楼层时间轴定位）、`CompactionSheet.kt`（上下文压缩预设与编辑）、`ModelPickerSheet.kt`、`SystemPromptDialog.kt`
  * `ui/policy/`：`PolicyBottomSheet.kt`（三标签页 `路由 / 生成 / 高级` + 固定头部 ID 预览 + 底部操作栏）
  * `ui/inspector/`：`WireInspectorSheet.kt`（`请求 / 响应 / 请求头` 三标签页检视器）
  * `ui/settings/`：`SettingsScreen.kt`（`LargeTopAppBar` + 全图标补齐 + 丰富外观/交互/上下文自定义）、`ProvidersScreen.kt`（独立服务商管理二级页，支持搜索与仅看已配置）、`ProviderDetailScreen.kt`（全屏服务商编辑页）
  * `ui/theme/`：`Theme.kt`、`Type.kt`（纯 MD3 默认字阶 + `CodeTextStyle`）、`Motion.kt`（弹簧动效 Token + `pressScale`）
  * 设计规范文档：`docs/DESIGN.md`

---

## 1. 项目定位与核心原则

* **定位**：面向进阶用户/开发者的原生 Android 极简 AI 聊天客户端（Kotlin + Jetpack Compose）。短期自用验证，体验成熟后考虑开源。
* **坚决不做（Anti-Goals）**：
  * 不做本地 Agent 循环、不做 MCP 工具链生态、不做终端/沙盒执行环境、不做复杂角色卡/世界书系统。
  * 不把用户当傻子——不隐藏、不阉割 API 参数，不为了“简化”牺牲可控性。
  * 不自创三流美学、不手绘粗糙图标——严格遵循 **Material Design 3 (MD3)** 成熟设计体系。
* **核心竞争力**：
  1. **API-Policy-First（API 策略优先）**：把厂商原生能力、聚合商路由后缀与参数做成一等公民 UI（选单/Chip），同时保留完整的 Raw JSON (`extra_body`) 与自定义 Header 透传，并提供请求/响应原文检视器。
  2. **超长上下文零卡顿渲染**：针对 Markdown 与代码块在流式输出和长对话下的性能痛点，从底层做块级扁平化虚拟列表与异步高亮架构。
  3. **纯正 Material Design 3 质感**：动态取色（Material You）、规范表面层级、统一 Material Symbols 矢量图标、标准动效与手势。

---

## 2. 本机环境调研结论（可行性确认）

* **工作目录**：`/home/archuser/文档/git/only-chat`（初始为空目录，尚未初始化 Git 与 Gradle 工程）
* **JDK**：OpenJDK `21.0.13.1`（`/usr/bin/java`），完全满足 AGP 8.x / Kotlin 2.x 要求。
* **Android SDK**：已就绪于 `/home/archuser/Android/Sdk`
  * `platforms`: `android-35`（API 35）
  * `build-tools`: `34.0.0`、`35.0.0`
  * `cmdline-tools`、`platform-tools`、`licenses` 均存在。
* **结论**：本机具备直接开发与编译 Android Kotlin 原生 APK 的基础环境，无需重装 SDK。后续初始化工程时使用 Gradle Wrapper (`./gradlew`) 保证构建环境可复现。

---

## 3. 核心架构与技术可行性方案

### 3.1 设计体系：严格 Material Design 3 (MD3)
* **色彩**：Android 12+ 默认启用 `dynamicLightColorScheme` / `dynamicDarkColorScheme`，低版本使用 Material Theme Builder 生成的标准 tonal palette；严格使用语义化 Token（`surfaceContainerLowest` ~ `surfaceContainerHighest`、`primaryContainer`、`secondaryContainer`、`outlineVariant`），杜绝硬编码色值。
* **图标**：统一采用 Google Fonts **Material Symbols**（锁定单一风格，如 `Rounded`，固定 Weight=400 / Optical Size=24dp）导入为 Android Vector Drawable XML，不引入过时且臃肿的 `material-icons-extended`，绝不混用第三方或手绘图标。
* **布局与交互**：
  * Edge-to-Edge 全面屏适配（正确处理状态栏、导航栏与软键盘 `imePadding`）。
  * `ModalNavigationDrawer` 管理会话列表；`TopAppBar` 展示当前模型与路由后缀状态胶囊；`ModalBottomSheet` 承载单手可操作的 API 策略/后缀/路由快速切换面板。
  * 使用 `FilterChip`、`InputChip`、`SingleChoiceSegmentedButtonRow` 表达后缀与参数开关，所有交互热区满足 ≥ 48dp 规范。

### 3.2 高性能 Markdown / 代码块渲染架构（核心攻坚点）
针对 Cherry Studio (TS/WebView) 等客户端在长上下文/多代码块时卡顿掉帧的根因，采用以下原生架构：
1. **块级扁平化虚拟列表（Block-Level Flattening）**：
   * **禁止**“一条消息 = 一个 `LazyColumn` Item”。
   * 将每条消息解析为不可变（`@Immutable`）的块列表（`Paragraph`、`Heading`、`CodeBlock`、`Quote`、`List`、`Table`、`ThinkingBlock`），以 `(messageId, blockIndex)` 作为稳定 key 扁平展开到 `LazyColumn` 中，配合 `contentType` 复用。即使单条消息上万字含十几个代码块，屏幕也只测量渲染可视区内的少数块。
2. **双区增量流式解析（Frozen Blocks + Active Tail）**：
   * 流式接收 SSE 时，以 ~50–66ms 节流合批刷新 UI（而非逐 token 触发重组）。
   * 段落或围栏代码块一旦闭合即“冻结”为不可变块，后续流式追加绝不触发上方历史块的重新解析与重组，仅更新最末尾的 Active Block。
3. **代码块延迟异步高亮 + LRU 缓存**：
   * 未闭合（正在流式输出）的代码块仅以纯等宽字体渲染，零高亮开销。
   * 闭合后或加载历史消息时，在 `Dispatchers.Default` 后台线程执行轻量词法高亮，按 `(language, codeHash)` 写入 LRU 缓存，生成 `AnnotatedString` 后回填。
   * 支持水平滚动不干扰列表纵向惯性滑动、一键复制、超长代码块折叠。
4. **解析器选型方向**：基于 CommonMark（`org.commonmark`）或 JetBrains `org.jetbrains:markdown` 在后台线程解析为自研轻量 Block AST，保留 100% 掌控权（便于扩展 `<think>` 折叠、表格与后续 LaTeX）。

### 3.3 API-Policy-First：三大主力服务商能力矩阵

采用 **四层策略继承与深度合并**：`Provider 全局默认 → Model 预设 → Session 会话策略 → 单次发送临时覆写`；所有层级均支持自定义 HTTP Headers 与 `extra_body` Raw JSON 深度合并，并提供「请求/响应原文检视器（Wire Inspector）」。

| 服务商 | 协议路线 | 专属一等公民 UI 能力 |
| :--- | :--- | :--- |
| **OpenRouter** | OpenAI 兼容 (`/api/v1/chat/completions`) + `/models` & `/endpoints` 元数据拉取 | • **路由后缀选单**（不改底层模型 ID，动态拼装）：`Default` / `:nitro` / `:floor` / `:exacto`；联网插件 (`web` / `openrouter:web_search`)<br>• **`provider` 路由策略对象**：`order`、`only`、`ignore`、`allow_fallbacks`、`sort` (`price`/`throughput`/`latency`)、`quantizations`、`data_collection`、`zdr`、`require_parameters`、`max_price`<br>• **推理与变换**：`reasoning` (`effort` / `max_tokens` / `exclude`)、`transforms` (`middle-out`) |
| **NanoGPT** | OpenAI 兼容 (`/api/v1/chat/completions`，可选 `/v1legacy`、`/v1thinking`) | • **路由后缀选单**：`:fast` / `:cheap` / `:floor` / `:throughput` / `:latency` / `:official` / `:tools`<br>• **思考/联网后缀与参数**：`:thinking`（含可选预算）、`:reasoning-effort/<level>`、`:reasoning-exclude`、`:online`，以及 Body 内 `reasoning.effort`<br>• **提供商锁定 Header**：`X-Provider: <name>`（UI 明确标注可能走按量计费） |
| **Google AI Studio** | **Gemini 原生 REST API** (`v1beta/models/{model}:streamGenerateContent?alt=sse`)，不走被阉割的 OpenAI 兼容层 | • **`thinkingConfig`**：按模型代际区分 `thinkingLevel` (`minimal`/`low`/`medium`/`high`) 或 `thinkingBudget`（互斥校验，避免 400）+ `includeThoughts`<br>• **`safetySettings`**：按危害类别精细配置阈值（含 `OFF`）<br>• **服务端原生能力开关（非本地 Agent）**：Google Search Grounding (`googleSearch`)、URL Context (`urlContext`)、Code Execution (`codeExecution`)<br>• **完整 `generationConfig`**：`temperature`、`topP`、`topK`、`maxOutputTokens`、`seed`、`presencePenalty`、`frequencyPenalty`、`stopSequences`、`responseMimeType` |
| **通用 OpenAI 兼容** | 标准 OpenAI Chat Completions | 自定义 Base URL、Endpoint Path、Headers、`extra_body` JSON 合并 |

---

## 4. 建议分阶段路线图 (Roadmap)

* **Phase 0（骨架与基建）**：初始化 Git & Kotlin Android 工程（Compose + MD3 + Room + Ktor/OkHttp + Kotlinx Serialization）、配置 Material Symbols 与 MD3 主题。
* **Phase 1（MVP 可用聊天）**：核心数据模型（Provider / Model / Session / Message）、OpenAI 兼容 + Gemini 原生 SSE 流式引擎、块级扁平化 Markdown/代码块渲染器（先跑通真机流畅度压测）。
* **Phase 2（API-Policy-First 核心体验）**：三大服务商（Google AI Studio / OpenRouter / NanoGPT）的后缀与策略选单 BottomSheet、四层策略合并引擎、Raw `extra_body` / Header 编辑器、Wire Inspector（请求/响应/实际路由提供商/耗时/TPS 检视）。
* **Phase 3（日常打磨与可开源化）**：消息编辑/重生成/分支树、多模态图片附件、配置与聊天记录导入导出（纯 JSON）、APK 体积与 R8 性能调优、开源前安全审计与文档整理。

---

## 5. 开发日志 (Session Log)

### 2026-12-19 — Session #1：需求定调、环境核验与可行性调研
* **完成内容**：
  1. 明确项目核心定位：原生 Kotlin + Jetpack Compose + 严格 MD3 体系、拒绝 Agent 臃肿、主打 API 策略优先与超长上下文 Markdown 高性能渲染。
  2. 核验本机开发环境：确认 OpenJDK 21 及 `/home/archuser/Android/Sdk`（含 `android-35`、`build-tools 34.0.0/35.0.0`）已就绪，具备直接本地编译条件。
  3. 调研三大主力服务商（Google AI Studio 原生 REST、OpenRouter、NanoGPT）的最新路由后缀与扩展参数规范，整理为能力矩阵。
  4. 确立 Markdown/代码块高性能渲染核心方案（块级扁平化 `LazyColumn` + 双区增量流式解析 + 闭合后异步语法高亮与 LRU 缓存）。
  5. 创建本文件 `DEVLOG.md`，建立跨会话持久化记录规范。
* **待确认决策**：
  1. 应用包名、最低支持 Android 版本（建议 `minSdk = 26` 或 `29`，`targetSdk = 35`）。
  2. 首期架构确认（是否直接采用单模块清晰分层，先快速跑出可安装自用的 Phase 0 + Phase 1 APK，还是先做更细的 UI/数据模型设计文档）。
  3. Material Symbols 风格偏好（推荐 `Rounded`，更契合 MD3 现代观感，或 `Outlined`）。

### 2026-12-19 — Session #2：真实历史备份数据结构调研（零正文读取）与导入/存储架构修正
* **完成内容**：
  1. 严格遵循隐私边界，仅通过 Python 脚本统计两份备份压缩包的 Schema、字段类型、记录数与长度分布，**未读取任何聊天正文内容**。
  2. **Cherry Studio 备份 (`cherry-studio.202612191626.zip`, 20.1 MB → `data.json` 53.6 MB)** 结构摸底：
     * 规模：2,004 个 Topic、14,900 条消息（单会话最高 **639 条**）、16,104 个 Block（单块最高 **18,334 字符**）、49 个 Assistant（System Prompt 最高 20,053 字符）。
     * 关系：`indexedDB.topics[].messages[]` 通过 `blocks[]` 引用 `indexedDB.message_blocks[]`（类型含 `main_text`/`thinking`/`image`/`file`/`error`/`unknown`/`tool`/`citation`）；Topic 标题与 Assistant 配置藏在双层 JSON 编码的 `localStorage["persist:cherry-studio"]` 中。
  3. **RikkaHub 备份 (`rikkahub_backup_20261219_162835.zip`, 63.6 MB → `rikka_hub.db` 150.2 MB + `settings.json` 90 KB)** 结构摸底：
     * 规模：302 个会话、3,007 个 `message_node`、**13,442 条消息变体**（单会话最高 112 节点）。
     * **关键发现 #1（多版本/重生成节点）**：3,007 个节点中有 **2,224 个节点存在 >1 个变体（最高 34 个变体）**。Only-Chat 数据模型必须从第一天就原生支持 `MessageNode + MessageVariant` 多版本结构，否则会丢失大量历史重生成分支。
     * **关键发现 #2（原生推理元数据）**：`parts[].metadata` 中包含 Gemini 的 `thoughtSignature` 与 OpenRouter 的 `openrouter_reasoning_details`，以及 `isContextCheckpoint`、`cachedTokens`、`generationTimeMs`，Only-Chat 需原生保留透传字段以兼容多轮推理。
  4. **冲突与导入架构设计**：
     * 两份备份 UUID 重叠为 0，但仍需应对重复导入、跨端同内容冲突、孤立 Topic（Cherry Studio 中部分 Topic 无对应 Assistant 条目）及历史模型快照失效问题。
     * 确立方案：`externalId + contentHash` 双指纹预扫描（Dry-Run）+ 冲突解决策略（跳过 / 增量合并 / 覆盖 / 保留副本）；历史消息保留不可变 `modelSnapshot`；大文件采用流式 JSON 解析（Cherry Studio）与临时只读 SQLite 游标分批导入（RikkaHub），避免移动端 OOM。
     * 数据库从第一天启用 **FTS5 全文检索** 与 **会话列表轻量化索引**（不加载消息正文），支撑 2,300+ 会话 / 28,000+ 变体规模。
     * **安全规范**：初始化 Git 时必须将 `*.zip`、`*backup*`、`cherry-studio*`、`rikkahub*` 列入 `.gitignore`，严防私人聊天记录误提交。
* **下一步**：确认基础工程参数（包名、minSdk、图标风格）与推进节奏后，进入 Phase 0 工程骨架搭建与数据层落地。

### 2026-12-19 — Session #3：Phase 0 + Phase 1 初版 MVP 落地与首次编译通过
* **完成内容**：
  1. **工程骨架与安全基线 (Phase 0)**：
     * 初始化 Git 仓库并优先创建 `.gitignore`（严格忽略 `*.zip`、`*backup*`、`cherry-studio*`、`rikkahub*`、`*.db`、`*.sqlite`、`local.properties` 与构建产物）。
     * 建立 `OnlyChat` (`dev.onlychat.app`) Android Kotlin + Jetpack Compose + Material Design 3 工程（AGP `8.7.3`、Kotlin `2.1.0`、KSP `2.1.0-1.0.29`、Compose BOM `2025.02.00`、Room `2.6.1`、OkHttp `4.12.0`、CommonMark `0.24.0`）。
     * SDK 配置：`compileSdk = 35`、`minSdk = 29`、`targetSdk = 35`；100% FOSS 依赖（仅 `google()` 与 `mavenCentral()`，无 Google Play Services / Firebase / `material-icons-extended`），兼容未来 F-Droid 收录。
     * 生成 27 个风格统一的 Material Symbols Rounded 24dp Vector Drawable 图标。
  2. **数据层 (`dev.onlychat.app.data`)**：
     * 实现 `ApiPolicy` 三大主力服务商（OpenRouter / NanoGPT / Google AI Studio）+ 通用 OpenAI 兼容策略模型、`PolicyMerger` 多层继承与 `extra_body` JSON 深度合并工具。
     * Room 数据库原生支持 **`MessageNodeEntity` + `MessageVariantEntity`** 多版本重生成分支、`partsJson` 无损保留 `metadataJson`（兼容 Gemini `thoughtSignature` 与 OpenRouter `openrouter_reasoning_details`），并内置 **`MessageVariantFtsEntity` (`@Fts4`)** 全文检索。
     * 首次启动自动预置 OpenRouter、NanoGPT、Google AI Studio 三个服务商模板及常用入门模型。
  3. **网络与 API 策略引擎 (`dev.onlychat.app.api`)**：
     * `RequestBuilder`：OpenRouter 动态后缀（`:floor`/`:nitro`/`:exacto`）+ `provider` 对象 + `reasoning` + `plugins` + `transforms`；NanoGPT 路由/思考/联网后缀 + `X-Provider` + 端点切换（`/v1`、`/v1legacy`、`/v1thinking`）；Google AI Studio 直连 Gemini 原生 `v1beta` REST（`thinkingLevel` / `thinkingBudget` 自动互斥、`safetySettings`、`googleSearch`/`urlContext`/`codeExecution`）。
     * `LlmStreamingClient`：OkHttp SSE 流式解析、取消中断、使用统计与命中提供商解析、一键拉取远端 `/models` 列表。
  4. **高性能 Markdown 与代码块渲染 (`dev.onlychat.app.ui.markdown`)**：
     * 块级扁平化虚拟列表（按 `(variantId, blockIndex)` + `contentType` 展开到 `LazyColumn`）。
     * 55ms 流式节流合批 + CommonMark GFM 表格/删除线解析 + 未闭合代码块流式跳过高亮 + 闭合后 `Dispatchers.Default` 异步词法高亮与 `LruCache` 缓存 + >30 行自动折叠与横向滚动。
  5. **纯正 Material Design 3 UI (`dev.onlychat.app.ui`)**：
     * 严格动态取色（API 31+）与清爽中性蓝兜底色板。
     * 实现 `ChatScreen`（抽屉会话管理 + FTS 搜索 + 顶部模型与策略胶囊 + 输入栏活跃策略 Chips）、`PolicyBottomSheet`（直白中文说明 + 参数原文标注 + Raw `extra_body` JSON 逃生舱）、`WireInspectorSheet`（请求 URL/Header 脱敏/格式化 JSON 检视）与 `SettingsScreen`（服务商编辑与拉取模型）。
  6. **验证结果**：
     * 新增 `RequestBuilderTest`（3 项）与 `MarkdownParserTest`（3 项）单元测试，全部通过。
     * 执行 `gradle testDebugUnitTest assembleDebug --no-daemon` 成功构建 `app/build/outputs/apk/debug/app-debug.apk`。
* **已知限制与下一步 (Phase 2)**：
  * 暂无 Gradle Wrapper JAR（本机沙盒内限制了 Gradle native 服务，后续可由用户或无沙盒环境补齐 `gradlew` 便于跨机与 CI）。
  * `MarkdownParser.kt` 中 `OrderedList.startNumber` 有 2 处弃用警告（无功能影响，后续可改用 `markerStartNumber`）。
  * 下一阶段重点：**流式导入 Cherry Studio (`.zip`/`.json`) 与 RikkaHub (`.zip`/`.db`) 历史备份**，实现 Dry-Run 冲突预扫描、多版本节点完整导入及 `modelSnapshot` 保真。

### 2026-12-19 — Session #4：建立版本控制规范、固定 APK 发布目录与上下文压缩交接
* **完成内容**：
  1. 在工作区建立固定产物目录 `releases/`（已加入 `.gitignore`），导出首个版本化安装包 `releases/OnlyChat-v0.1.0-debug.apk`（`27 MB`）。
  2. 在 `app/build.gradle.kts` 中新增 `exportDebugApk` 任务，后续构建可直接输出规范命名的 `releases/OnlyChat-v<versionName>-debug.apk`。
  3. 核验 `git status` 确认两份私人备份 `.zip` 与 `local.properties` 均被严格忽略，完成初始 Git 提交并打上 `v0.1.0` 标签。
  4. 在本文件顶部补充「上下文压缩快速交接卡片」，整理当前版本、验证过的构建命令、模块地图与不可违背红线，确保后续 `/compact` 后无缝续接 Phase 2。
* **下一步**：等待用户真机试玩 `v0.1.0` 反馈，并在压缩后的新上下文中启动 **Phase 2（Cherry Studio + RikkaHub 大文件流式导入器与冲突预扫描合并）**。

### 2026-12-19 — Session #5：MD3 设计审查与 v0.2.0 界面、动效、触感与性能重做
* **设计审查发现（问题 → 根因）**：
  1. **卡顿 / 帧率低**：用户此前安装的是 debug 包（无 R8、无 baseline profile）；`collectAsState` 顶层全量订阅导致重组范围过大；流式输出时频繁 `animateScrollToItem` 互相打架。
  2. **图标过旧**：启动图标为旧式纯蓝方块 + 双横线气泡，缺少 Android 13 主题图标 monochrome 图层；窗口主题为亮色导致深色模式启动闪白。
  3. **字阶压平 / 缺少 MD3 质感**：自定义 `Typography` 调小了默认字号；缺少滚动色变、弹性动效、实心激活态图标与规范触控热区（此前存在 15–17dp 图标与 30–34dp 按钮）。
  4. **策略面板混乱、缺少主次**：模型切换、系统提示词、路由、采样参数与原始 JSON 全堆在一个长滚动面板里。
  5. **缺少触感反馈**：项目此前没有任何 haptic 调用。
  6. **抽屉杂乱**：每行会话直接挂载置顶/删除小按钮，视觉噪音大且易误删，缺少日期分组。
* **完成内容**：
  1. **工具链与性能**：安装 `platforms;android-36`，升级 AGP `8.10.1`、Compose BOM `2025.10.00`、`material3 1.4.0`、`profileinstaller 1.4.1`；启用 predictive back；改用 `collectAsStateWithLifecycle()` 与智能贴底滚动 + 回到底部 `SmallFloatingActionButton`；`LazyColumn` 接入 `Modifier.animateItem(...)`；为 `release` 构建配置 debug key 签名（保留 R8 minify 与资源收缩），新增 `exportReleaseApk`。
  2. **设计系统与图标**：新增 `Motion.kt`（standard/expressive/effects 弹簧 token 与 `pressScale`）、`Haptics.kt`（覆盖发送、停止、复制、切换、开关、长按、流式结束/报错）、`SettingsGroup.kt`（Android 16 风格连接式分组卡片）、`UiPrefs.kt`（主题模式 / 动态取色 / 纯黑背景 / 触感开关）；恢复纯 MD3 默认字阶并保留 `CodeTextStyle`；从 Material Symbols Rounded 下载并导入 22 个新矢量图标（含 6 个 `_filled` 激活态版本）；重做渐变气泡启动图标 + monochrome 图层与深浅双启动背景色。
  3. **聊天页重做**：拆分 `ChatComponents.kt`、`Composer.kt`、`ConversationDrawer.kt`、`ModelPickerSheet.kt`、`SystemPromptDialog.kt`；顶栏模型胶囊打开独立模型选择器、`tune` 带策略徽标、系统提示词独立全屏对话框；抽屉按置顶/今天/昨天/7 天内/更早分组并改用长按菜单 + Snackbar 撤销删除；空状态分步弹簧入场、流式 `TypingDots`、思考卡片旋转箭头与 shimmer。
  4. **策略面板与设置页重做**：`PolicyBottomSheet` 拆分为 `路由 / 生成 / 高级` 三标签页（带非默认数量徽标）+ 固定头部实际模型 ID 预览 + 固定底部操作栏；`SettingsScreen` 采用 `LargeTopAppBar` + 分组卡片；服务商编辑从 `AlertDialog` 升级为全屏 `ProviderDetailScreen`（含删除确认框）；页面跳转采用 MD3 共享 X 轴动效；`WireInspectorSheet` 改为三标签页；修复 `MarkdownParser.kt` 的 `markerStartNumber` 弃用警告；沉淀设计规范 `docs/DESIGN.md`。
* **关键决策与退路**：
  * 核验 `material3 1.4.0` 中 `MaterialExpressiveTheme` / `MotionScheme` 仍为 `internal`，因此继续使用稳定版 `MaterialTheme` 配合自建 `Motion.kt` 弹簧 Token，避免追逐 alpha 依赖抖动。
  * `release` 包使用 debug key 签名仅供个人自用验证；包名 `dev.onlychat.app` 与 `debug`（`dev.onlychat.app.debug`）不同，可并行安装，但两者的本地数据互相独立。
* **验证结果**：
  * Grep 规范检查通过（`ui/` 下无 15–17dp / 30dp / 34dp 残余尺寸，`performHapticFeedback` 接入完整，29 处 `rememberHaptics` 调用）。
  * `testDebugUnitTest assembleDebug assembleRelease exportDebugApk exportReleaseApk --no-daemon` 全部通过（`BUILD SUCCESSFUL`，R8 minify 与 `lintVitalRelease` 均通过）。
* **下一步**：等待用户安装 **Release 包**进行真机流畅度、动画手感、震动强度、策略面板结构与新图标反馈，随后推进 **Phase 2（Cherry Studio + RikkaHub 大文件流式导入器）**。

### 2026-12-19 — Session #6：v0.3.0 角色/提示词模块化体系 + Phase 2 历史记录流式导入器
* **完成内容**：
  1. **Room 数据库 v1 → v2 迁移与数据模型**：
     * 新增 `PromptModuleEntity`（可复用提示词模块）与 `AssistantEntity`（角色，支持核心提示词 + 有序 `moduleIdsJson` 组合），`ConversationEntity` / `ConversationSummary` 新增 `assistantId`（默认归入 `assistant-default`），并保留 `systemPrompt` 作为单会话临时覆写。
     * 实现无损迁移 `MIGRATION_1_2` 并导出 `app/schemas/dev.onlychat.app.data.db.OnlyChatDatabase/2.json`。
     * 新增 `PromptAssembler.kt`（核心提示词 + 有序模块拼接，单会话覆写优先）与 3 个开箱即用的示例模块（`仅用简体中文`、`简洁直给`、`代码块标注语言`）。
  2. **角色与提示词模块化 UI**：
     * 抽屉顶部新增角色筛选 `FilterChip` 横向栏（带计数徽标），「新对话」按钮文案随所选角色动态变化；对话长按菜单新增「移动到其他角色」；底部新增「角色与提示词模块」入口。
     * 新增 `AssistantsScreen`（`角色 / 提示词模块` 双标签页 + `HorizontalPager` + 新建/编辑模块弹窗）与 `AssistantDetailScreen`（基本信息、核心提示词、已挂载模块上移/下移/移除、未挂载模块一键点击添加、当场新建并自动挂载、最终合成提示词实时预览、删除角色安全迁移历史对话回默认助手）。
     * `SystemPromptDialog` 顶部新增角色继承说明，点击「恢复继承」即可清空单会话覆写。
  3. **Phase 2 历史记录流式导入器 (`data/importer/` + `ui/importer/`)**：
     * 编写零依赖纯 Kotlin `StreamingJsonReader.kt`，避免 50MB+ JSON 解析 OOM。
     * `CherryStudioImporter`：支持 `.zip`/`.json` 流式解包；使用临时 SQLite `BlockStore` 索引 `message_blocks`；解析双层编码的 `persist:cherry-studio` 映射角色与标题；孤立 Topic 自动归入「Cherry Studio（未分类）」；支持 `SKIP / OVERWRITE / IMPORT_AS_COPY` 冲突策略与 Dry-Run 预扫描；结束时在 `finally` 清理临时文件。
     * `RikkaHubImporter`：支持 `.zip`/`.db` 只读 SQLite 游标分页导入；解析 `settings.json` 角色；**完整保留全部多版本变体（1..34）与 `select_index`**；无损保留 `thoughtSignature` / `openrouter_reasoning_details` 至 `metadataJson` 以及 `isContextCheckpoint`、`modelSnapshot`、`usage`；支持 Dry-Run 预扫描与冲突策略；结束时清理临时文件。
     * 新增 `ImportScreen` 并正式启用设置页「导入历史记录」入口（文件选择、自动识别格式、预扫描统计、冲突策略、实时进度与导入汇总）。
  4. **隐私合规与测试验证**：
     * 全程严格只读 Schema / 键名，**未读取任何真实备份聊天正文**。
     * 新增合成数据单元测试：`PromptAssemblerTest`、`CherryStudioImporterTest`、`RikkaHubImporterTest`。
     * 执行 `testDebugUnitTest assembleDebug assembleRelease exportDebugApk exportReleaseApk --no-daemon`，全部通过（`BUILD SUCCESSFUL in 1m 33s`），导出 `releases/OnlyChat-v0.3.0-debug.apk`（`32 MB`）与 `releases/OnlyChat-v0.3.0-release.apk`（`3.7 MB`）。
* **下一步**：用户在真机使用 `v0.3.0` Release 包实际导入两份历史备份并开始日常自用；根据真实体验继续打磨细节、导入性能或 FTS 中文分词检索。

### 2026-12-19 — Session #7：v0.4.0 角色优先抽屉、服务商还原、远程模型筛选、2026 API/自动最低思考、厂商 Logo 与底部快捷栏
* **完成内容**：
  1. **角色优先抽屉交互**：重构 `ConversationDrawer.kt` 与 `ChatViewModel.kt`，去掉默认「全部」列表；一级列表**仅显示当前角色下的对话**，顶部显示角色名与编辑按钮，底部放置横向角色切换栏与「管理」入口，切到其他角色即自动切换到该角色最近对话。
  2. **备份还原同时还原服务商与模型**：新增 `ProviderRestoreHelper.kt` 与 `RestorableProvider`/`RestorableModel`，支持从 Cherry Studio（双层 JSON `persist:cherry-studio.llm`）与 RikkaHub（`settings.json.providers`）提取已填 Key 或已启用的服务商、API Key 与模型列表，自动合并进内置模板或按 `baseUrl` 去重；`ImportScreen` 增加预扫描「可还原服务商」统计与默认开启的开关。
  3. **修复旧对话时间归类错误**：新增 `normalizeEpochMillis`（自动将秒级时间戳转毫秒）；两家导入器无元数据时优先取实际消息 `min/max` 时间戳，仍无则存 `0L`（绝不回退 `System.currentTimeMillis()`）；抽屉 `bucketFor` 将 `updatedAt <= 0L` 归入「更早」。
  4. **远程模型筛选弹窗**：`ProviderDetailScreen.kt` 拉取远程 `/models` 后改为弹出 `FetchedModelsPickerSheet`（支持实时搜索、品牌 Logo、Checkbox 多选、已添加徽标、全选当前/清空、确认添加已选），不再一口气塞入 150 个模型。
  5. **2026 默认模型与最新 API 策略**：
     * 预置模型更新为 2026 阵容：OpenRouter（`claude-opus-5.5`、`claude-fable-5-2`、`gpt-6.3-astra`、`gemini-3.6-flash`、`deepseek-v4.1-flash-1214`）、NanoGPT（`deepseek-v4.1-flash-1214`、`claude-opus-5.5`、`gpt-6.3-astra`）、Google AI Studio（`gemini-3.6-flash`、`gemini-3.1-pro-preview`、`gemini-4-carbon`、`gemini-4-neon`）。
     * OpenRouter `reasoning.effort` 补全 `none / minimal / low / medium / high / xhigh / max`；NanoGPT `reasoningEffort` 补全 `none / low / medium / high / xhigh / max`，并新增 **`X-Provider` 与路由后缀冲突防呆**（填写 `X-Provider` 时自动省略 `:floor/:fast/...`）。
     * 新增 **`ThinkingCapabilityRegistry.kt`** 与 `ApiPolicy.autoMinThinking`，实现一键「自动选择最低思考」：能关的发 `none` / `budget=0`，不能关的（如 Gemini 2.5 Pro / 3.1 Pro / 4 代 / o1-o4 / R1）自动发支持的最低值（`low` / `minimal` / `budget=128`）。
  6. **厂商矢量 Logo (`BrandBadge`)**：新增 9 个简洁单色矢量品牌图标（Google/Gemini、Anthropic/Claude、OpenAI、DeepSeek、OpenRouter、NanoGPT、Meta、Qwen、xAI），接入顶栏模型胶囊、`ModelPickerSheet`、`SettingsScreen`、`EmptyChatState` 与 `AssistantHeaderView`。
  7. **输入框底部紧凑快捷栏**：重构 `Composer.kt`，在文本输入框卡片内正下方放置单行紧凑快捷胶囊（`思考/最低思考/高思考`、`联网`、`路由 :floor/:nitro`、`提示词`、`策略`），不再把高频开关藏进二级菜单。
* **验证结果**：
  * 新增 `ThinkingCapabilityRegistryTest`，更新 `RequestBuilderTest`（`X-Provider` 冲突防呆与 `autoMinThinking`）与 `RikkaHubImporterTest`（服务商过滤还原）。
  * 执行 `testDebugUnitTest assembleDebug assembleRelease exportDebugApk exportReleaseApk --no-daemon` 全部通过（`BUILD SUCCESSFUL in 1m 27s`）。
* **下一步**：请用户安装 `releases/OnlyChat-v0.4.0-release.apk`（建议清空旧导入数据或覆盖后重新导入一次备份以还原服务商与修正旧对话时间戳），继续反馈真实日常使用体验。

### 2026-12-19 — Session #8：v0.5.0 正版无背景厂商 Logo、舒展输入框与思考滑块、弹出式角色面板、设置页重构、自动最低思考降级链、对话时间轴与上下文压缩
* **完成内容**：
  1. **正版开源无背景品牌 Logo（30 家）+ 全套 Material Symbols 图标补齐**：
     * 从 MIT 开源 `@lobehub/icons-static-svg` 下载转换 29 个正版官方 SVG 品牌矢量图（OpenAI、Claude/Anthropic、Gemini/Google、OpenRouter、DeepSeek、Grok/xAI、Meta、Mistral、Qwen、Kimi/Moonshot、Zhipu/GLM、Groq、Perplexity、Together、Fireworks、Cohere、SiliconFlow、Ollama、NVIDIA、Doubao、MiniMax、Yi、StepFun、HuggingFace、Cloudflare、Azure、Bedrock、VertexAI、GitHub + NanoGPT）。
     * `BrandIcon.kt` 彻底移除丑陋圆圈背景框，直接渲染干净矢量 Logo，黑白系品牌自适应明暗主题。
     * 新增 16 个 Material Symbols Rounded 图标（`ic_compress`、`ic_toc`、`ic_text_fields`、`ic_contrast`、`ic_auto_awesome`、`ic_keyboard_return`、`ic_vertical_align_bottom`、`ic_data_usage`、`ic_layers`、`ic_description`、`ic_swap_horiz`、`ic_restart_alt` 等），给设置页每一项配齐图标。
  2. **输入框 & 底部工具栏彻底重构 + MD3 思考程度滑块 (`Composer.kt`)**：
     * 输入框高度更舒展，展开最高支持 8 行，支持外接键盘「回车直接发送」。
     * 下方工具栏左右分明（46dp 舒适高度）：左侧放置**模型选择器**（品牌 Logo + 模型名）与联网/路由/压缩紧凑图标开关；右侧放置**思考程度按钮**，点击在输入框上方平滑展开 **MD3 滑块面板 (`ThinkingSliderPanel`)**（8 档：`默认 / 自动最低 / 关闭 / 极低 / 低 / 中 / 高 / 极高`，带滑动震动与实时参数预览）。
  3. **自动最低思考降级重试链 (`ThinkingCapabilityRegistry.kt` + `ChatViewModel.kt`)**：
     * 修正 2026 模型能力表：Gemini 4 系列（carbon/neon/hydrogen）、Gemini 3.8、Gemini 3/3.1 Pro 等最低为 `low`，绝不再错误发送 `minimal`。
     * 实现真正的自动降级重试链：`关闭 (none/budget=0)` → 若上游返回 HTTP 400/422 思考参数报错且无输出 → 自动无缝重试 `minimal` → 仍不支持则重试 `low` → 仍不支持则省略参数；成功后自动记住该模型的最低可用档位，并在设置页提供一键清除学习缓存。
  4. **弹出式角色切换面板 (`ConversationDrawer.kt`)**：
     * 取消抽屉底部难滑的横向角色条，改为点击底部角色卡片或顶部角色标题弹出宽敞的 `RolePickerSheet`（支持搜索、显示对话数与简介、快捷编辑与新建/管理入口）。
  5. **设置页层级重整与丰富自定义 (`SettingsScreen.kt` + `ProvidersScreen.kt` + `UiPrefs.kt`)**：
     * 新建独立二级页面 `ProvidersScreen` 收拢全部服务商（支持搜索与「仅看已配置 Key」筛选），设置首页不再被几十个服务商霸屏。
     * 新增丰富实用自定义项：全局字体缩放滑块（85%–130%，通过 `LocalDensity` 实时全局生效）、回车直接发送、流式自动跟随滚底、用量与缓存栏开关、扩展指标开关、默认历史轮数上限（不限/10/20/40/80 轮）、上下文压缩默认提示词模板编辑器（含 3 套预设）、清除最低思考缓存。
  6. **对话时间轴 (`TimelineSheet.kt`)**：
     * 顶栏新增时间轴入口，支持百轮长对话按 `#1..#N` 轮次浏览、楼内关键词/轮次搜索、一键跳顶/跳底、点击任意节点平滑跳转并高亮闪烁 1.3s。
  7. **上下文压缩检查点 (`CompactionSheet.kt` + `CompactionCardView`)**：
     * 复用 Room `MessageVariantEntity.isContextCheckpoint`，支持选择内置预设（标准要点 / 技术代码 / 剧情连续性）或自定义压缩提示词流式生成压缩摘要卡片。
     * 发送请求时自动从最新有效压缩检查点起算上下文（原百轮历史 100% 保留可向上回看），且摘要卡片支持折叠/展开、手动编辑、随时删除恢复完整上下文。
  8. **消息底部元信息栏极简重设计 (`ChatComponents.kt`)**：
     * 默认仅精简展示最关心的上传 / 缓存 / 下载 Token：`↑1.2k  ⚡840  ↓420`（缓存命中高亮显示），点击即可打开 Wire Inspector；耗时与服务商信息收进设置可选的「扩展指标」。
* **验证结果**：
  * 扩展 `ThinkingCapabilityRegistryTest` 验证 2026 Gemini 4/3.8/3.1 Pro 规则、降级链、学习缓存与 400/422 错误识别。
  * 执行 `testDebugUnitTest assembleDebug assembleRelease exportDebugApk exportReleaseApk --no-daemon`，全部通过（`BUILD SUCCESSFUL in 1m 39s`）。
  * 导出 `releases/OnlyChat-v0.5.0-release.apk`（`3.9 MB`）与 `releases/OnlyChat-v0.5.0-debug.apk`（`32 MB`）。
* **下一步**：请用户安装 `releases/OnlyChat-v0.5.0-release.apk` 进行日常真机体验，重点验证新品牌图标、底部模型+右侧思考滑块、弹出式角色面板、设置页层级与自定义项、自动最低思考降级、长对话时间轴与上下文压缩。

### 2026-12-19 — Session #9：v0.6.0 修复品牌 Logo 弧线裁剪、移除 Emoji 与方形波纹、二级快捷菜单、右滑时间轴、消息编辑/分支/收藏/分享、增强上下文压缩与 OCB v1 备份格式规范
* **完成内容**：
  1. **修复 25 个品牌 Logo SVG 裁剪/失真根因 (`res/drawable/ic_brand_*.xml` + `BrandIcon.kt`)**：
     * 定位根因：SVGO 压缩后的紧凑弧线标志位（如 `a14.147 14.147 0 01-4.45-3.001` / `a5.087 5.087 0 110 10.174`）缺少空格分隔，Android `PathParser` 将其误解析导致 OpenRouter、Google/Gemini、Zhipu、Grok 等严重畸变裁剪。
     * 编写完整 SVG path tokenizer 规范化全部 30 个 `ic_brand_*.xml` 的命令与弧线标志位（100% 显式空格分隔）；同时优化 `Yi`（自适应单色）与 `Cohere`（`#4CA98F`）在深色/OLED 背景下的对比度。
  2. **彻底移除 Emoji + 修复输入框方形波纹 + 二级快捷菜单 (`Composer.kt`, `ChatComponents.kt`, `SettingsScreen.kt`)**：
     * 全局清除 UI 中的 `⚡` Emoji，缓存命中改为 Material Symbols `ic_layers` 矢量图标 + 数字。
     * 所有底部胶囊/图标按钮改为 `Surface(onClick = ...)`（波纹严格按圆角/圆形裁剪，消除方形波纹）。
     * 移除底部晦涩难懂的猪（`ic_savings`）与闪电（`ic_bolt`）路由图标，收拢为一个清晰的 **`更多 / 快捷选项` (`ic_more_horiz`) 二级下拉菜单**（带红点提示激活状态），内含：联网搜索、路由偏好（统一 `ic_route` 图标 + 文字状态）、压缩上下文、完整 API 策略与参数。
  3. **右滑式对话时间轴 (`TimelineSheet.kt` → `RightTimelineOverlay`)**：
     * 移除了顶栏显眼的时间轴按钮，改为在聊天区域**向左滑动时从右侧平滑滑出时间轴面板**（右滑或点遮罩收起），顶栏溢出菜单保留备用入口，并新增「仅看收藏」筛选芯片。
  4. **无妥协消息操作 (`MessageActionsSheet.kt` + `ChatRepository.kt` + Room v2 → v3)**：
     * Room 升至 `v3`，新增无损 `MIGRATION_2_3`（`message_nodes.isBookmarked`）。
     * 下载 5 个 Material Symbols Rounded 图标（`ic_bookmark`、`ic_bookmark_filled`、`ic_share`、`ic_branch`、`ic_more_horiz`）。
     * **长按用户气泡 / AI 标题** 或点击 **AI 底部更多按钮** 弹出 `MessageActionsSheet`，支持：**编辑（用户支持「仅保存」与「保存并重发」，AI 支持直接编辑回复）**、**重新生成**、**从此处建立分支对话**、**收藏/取消收藏（时间轴同步过滤）**、**复制全文**、**系统分享**、**查看实际请求**、**删除消息**。
  5. **增强上下文压缩 (`CompactionSheet.kt` + `ChatViewModel.kt`)**：
     * 支持**自由选择压缩所用模型**（带品牌图标下拉，方便用便宜快速模型做总结）。
     * 支持**3 档压缩详略程度**（`极简` / `标准` / `详细`）。
     * 强化查看与编辑体验（「查看与编辑压缩摘要」对话框）。
  6. **原生备份格式规范设计 (`docs/BACKUP_FORMAT.md`)**：
     * 设计 **OnlyChat Backup Format (`.onlychat.zip`, OCB v1)**：JSONL 流式架构防 OOM、`manifest.json` 版本与 SHA-256 校验、严格 UTC 毫秒时间戳（避免 `0L`）、服务商/API Key 显式 opt-in 开关、完整保留分支变体/思考/压缩检查点/收藏状态与去重哈希。
* **验证结果**：
  * 执行 `testDebugUnitTest assembleDebug assembleRelease exportDebugApk exportReleaseApk --no-daemon` 全部通过（`BUILD SUCCESSFUL in 1m 39s`）。
  * 已通过 ADB 覆盖安装 `releases/OnlyChat-v0.6.0-debug.apk` 到连接设备（`dev.onlychat.app.debug`），未触碰正式包 `dev.onlychat.app`。
* **下一步**：请用户在手机上直接测试 `v0.6.0`（重点查看服务商页面的品牌 Logo 是否全部正常、输入框底部波纹与二级菜单、左滑呼出右侧时间轴、长按消息编辑重发/分支/收藏/分享、上下文压缩选模型与详略程度）。

### 2026-12-19 — Session #10：v0.7.0 ADB 实机截图美学巡检、重绘复杂分层应用图标、修复左右滑动手势冲突与全局去霓虹化打磨
* **完成内容**：
  1. **重新设计分层应用图标 (`ic_launcher_background.xml`, `ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`)**：
     * 替换原版过于简陋的单圆孔气泡，改用深邃黑曜靛蓝渐变 + 双色径向极光 + 精密同心仪表环与斜角网格底纹。
     * 前景在安全区内绘制：柔和投影、错层半透明分支卡片、带顶部高光倒角的珍珠靛白主气泡、内嵌六边形 API 路由底板与 **三卫星节点 + 中心四芒星核心**（象征 OpenRouter / NanoGPT / Google AI Studio 多路由聚合），以及外角星芒与平衡微点；同步更新 Android 主题图标单色版 `ic_launcher_monochrome.xml`。
  2. **修复左右滑动手势冲突 (`ChatScreen.kt`)**：
     * 根因：`detectHorizontalDragGestures` 吞噬了全部水平拖动事件（包括向右滑），导致 `ModalNavigationDrawer` 无法呼出。
     * 修复：改为 `awaitEachGesture` 方向判别——向右滑或纵向滚动时立刻放弃消费，完整交给抽屉与 `LazyColumn`；仅向左滑超过阈值才消费并呼出右侧 `RightTimelineOverlay`；同时在时间轴展开期间设置 `gesturesEnabled = !showTimelinePanel`，确保右滑关闭时间轴而非误开左侧抽屉。
  3. **基于 ADB 真机截图的美学巡检与全面打磨**：
     * **用户气泡去霓虹化 (`ChatComponents.kt`)**：Dynamic Color 在鲜艳绿色壁纸下会把 `primaryContainer` 映射成刺眼荧光绿。将默认用户气泡改为柔和耐看的 `surfaceContainerHighest` + `0.5.dp` `outlineVariant` 细描边 + `onSurface` 文字。
     * **输入框与回到底部按钮 (`Composer.kt`, `ChatScreen.kt`)**：底部模型胶囊自动去除 `provider/` 前缀避免截断（如 `gemini-3-flash-preview` 完整显示）；`...` 快捷菜单按钮去高亮色块改为柔和圆钮 + `primary` 小圆点；回到底部按钮缩小为 `40.dp` 半透明低阴影圆钮，减少正文遮挡；顶栏模型胶囊改用 `Surface(onClick = ...)` 并补细描边。
     * **左侧抽屉去冗余与对齐修复 (`ConversationDrawer.kt`)**：移除顶部重复的角色切换下拉箭头（保留底部统一的 `切换角色` 卡片）；`新对话` 按钮去荧光绿填充改为克制的 `surfaceContainerHighest` + `primary` 图标；自定义 `DrawerConversationRow` 使用 `14.dp` 圆角容器 + 左侧 `3.dp` 主色竖条，修复选中项贴右边缘与波纹越界问题。
     * **模型选择与服务商页降噪 (`ModelPickerSheet.kt`, `ProvidersScreen.kt`)**：当 `displayName == baseModelId` 时隐藏重复副标题；选中模型卡片改为深色底 + `1.dp` `primary` 柔和描边；服务商页 API Key 标签改为低调紧凑的 `••xxxx` 徽章，避免挤压副标题截断。
* **验证结果**：
  * 执行 `testDebugUnitTest assembleDebug assembleRelease exportDebugApk exportReleaseApk --no-daemon` 全部通过（`BUILD SUCCESSFUL in 1m 30s`）。
  * 通过 ADB 覆盖安装 `releases/OnlyChat-v0.7.0-debug.apk` 到 `00152151L001330`（`dev.onlychat.app.debug`），未触碰正式包 `dev.onlychat.app`。
  * 真机截图复核确认：左→右滑动正常呼出抽屉、右→左滑动正常呼出时间轴、在时间轴上右滑正常关闭、用户气泡/输入框/抽屉/模型选择器视觉明显收敛干净。
* **下一步**：请用户确认桌面新图标与 `v0.7.0` 整体观感；后续可按优先级推进 OCB v1 原生备份导出/导入实现或 `ZhiPu` 重复服务商去重提示。

### 2026-12-19 — Session #11：v0.8.0 一体化输入框与现代快捷菜单、全屏时间轴与跳转性能修复、抽屉搜索 IME 截断修复、Wire Inspector 直达入口、多套舒适配色预设与自定义/思源等宽黑体下载
* **完成内容**：
  1. **修复左侧抽屉搜索框在键盘弹出时的渲染截断问题 (`ConversationDrawer.kt`)**：
     * 根据实机截图确认：打开键盘后列表顶部的「今天」标题被裁切成半截。
     * 为抽屉容器补齐 `imePadding()`，为 `LazyColumn` 增加 `clipToBounds()` 并在搜索栏与列表间增加细微分割线；同时在 IME 展开时自动隐藏底部 `切换角色` 卡片，为搜索结果留出充足空间。
  2. **一体化输入框与现代 MD3 快捷工具面板 (`Composer.kt`)**：
     * 移除输入框与底部工具栏之间生硬的分割线，回归清爽整体卡片观感。
     * 移除底部重复显示的完整模型 ID 文字，仅保留精致的**圆形服务商 Logo 按钮**（顶栏已展示模型名）。
     * 将陈旧的 `DropdownMenu` 替换为现代 **MD3 `ModalBottomSheet`「快捷工具」面板**（联网搜索开关卡片、路由偏好切换卡片、压缩上下文与 API 策略操作行）。
  3. **全屏时间轴 + 用户/助手区分 + 长对话跳转性能修复 (`TimelineSheet.kt`, `ChatViewModel.kt`, `ChatScreen.kt`)**：
     * `RightTimelineOverlay` 升级为**全屏滑入页面**（左滑呼出、右滑返回，顶部含返回/顶部/最新按钮、搜索栏与 `全部 / 收藏 / 压缩点` 筛选芯片）。
     * `TimelineEntry` 新增 `assistantPreview`，每轮卡片清晰区分「**你**」的提问正文与缩进带主色竖条的 **AI 回复摘要及模型名**。
     * 优化 `jumpToNode` 跳转性能：距离 `> 10` 项时改用瞬时 `scrollToItem` 避免 `animateScrollToItem` 强制测量中间全部 Markdown 块导致的掉帧卡顿；短距离保留平滑动画。
     * 搜索栏占位符收紧为单行 `搜索消息、模型或 #轮次…`（带省略号保护），实机复核不再换行。
  4. **恢复消息右下角请求详情（Wire Inspector）直达按钮 (`ChatComponents.kt`)**：
     * 在 `AssistantFooterView` 右侧恢复独立的 **`ic_data_object`** 按钮（只要存在 `wireTraceJson` 即可一键查看，不再依赖 Token 用量条是否显示），并同步柔和化缓存命中徽章配色。
  5. **多套舒适配色预设 + 自定义字体与一键下载思源等宽黑体 (`UiPrefs.kt`, `Theme.kt`, `Type.kt`, `FontManager.kt`, `SettingsScreen.kt`, `MainActivity.kt`, `OnlyChatApp.kt`)**：
     * 新增 6 套精心调校的 MD3 双色配色预设：**动态取色**、**静谧靛蓝**、**暖纸阅读**、**深邃墨蓝**、**苔绿护眼**、**暮光雾紫**，在设置页提供横向预览色卡选择（并兼容纯黑背景）。
     * 新增 `FontManager.kt`，不膨胀 APK 体积，支持：
       * **一键下载并校验应用** Google 官方开源单文件 **思源等宽黑体 (`NotoSansMonoCJKsc-Regular.otf`)** 与 **思源黑体 (`NotoSansCJKsc-Regular.otf`)**；
       * **SAF 本地导入** `.ttf` / `.otf` / `.ttc` 字体；
       * 实时中英文/代码预览、下载进度条与一键恢复系统默认。
* **验证结果**：
  * 执行 `testDebugUnitTest assembleDebug assembleRelease exportDebugApk exportReleaseApk --no-daemon` 与搜索栏微调后重编译全部通过（`BUILD SUCCESSFUL`）。
  * 通过 ADB 覆盖安装 `releases/OnlyChat-v0.8.0-debug.apk` 到 `00152151L001330`（`dev.onlychat.app.debug`），未触碰正式包 `dev.onlychat.app`。
  * 真机截图复核确认：一体化输入框、现代 `快捷工具` 底部面板、抽屉搜索栏 IME 展开无截断、全屏时间轴清晰区分用户/AI 回复、设置页多套配色预设色卡与字体入口均表现清爽协调。
* **下一步**：等待用户对 `v0.8.0` 配色预设、思源等宽黑体下载/导入体验、全屏时间轴与长对话跳转流畅度的反馈；后续按需推进 OCB v1 原生备份导出/导入、`ZhiPu` 重复服务商去重提示及 `LocalClipboard` 弃用告警清理。

### 2026-12-19 — Session #12：v0.9.0 KISS 极简抽象图标、独立首页与搜索页、系统返回键/软键盘全链路修复与辅助快速模型自动标题
* **完成内容**：
  1. **KISS 极简抽象几何图标重绘 (`ic_launcher_background.xml`, `ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`, `ic_app_glyph.xml`)**：
     * 摒弃此前过于复杂的同心仪表盘/六边形节点设计，回归克制、耐看、现代的双层错位圆角平面抽象几何造型（象征对话与分支），同步统一桌面图标、主题单色图标与应用内品牌标记。
  2. **修复系统返回键误退应用与软键盘滞留 (`ChatScreen.kt`, `OnlyChatApp.kt`)**：
     * 根因：`ChatScreen` 之前未注册任何 `BackHandler`，导致抽屉或时间轴展开时按系统返回键会直接退出整个应用；且打开抽屉/时间轴时未收起软键盘。
     * 修复：注册 `BackHandler` 优先级链（`showTimelinePanel` → 关闭时间轴；`drawerState.isOpen` → 关闭抽屉；其余返回 → 回到 `home` 首页）；在左抽屉打开、时间轴打开及页面跳转时自动调用 `focusManager.clearFocus()` + `keyboardController?.hide()` 收起输入法。
  3. **新增独立全屏首页 (`HomeScreen.kt`)**：
     * 作为新的 `startDestination = "home"`，告别冷启动直接面对空白输入框。
     * 展示极简抽象 Logo、时段问候语与简洁标语、「开始新对话 / 搜索」主操作区、「继续上次」近期对话卡片，以及「服务商与模型 / 角色与提示词 / 外观与字体 / 辅助快速模型」推荐快捷卡片。
  4. **新增独立全屏对话搜索页 (`SearchScreen.kt` + `ConversationDrawer.kt`)**：
     * 从狭窄的侧边抽屉中移除内联 `TextField`，替换为清爽的「搜索对话…」入口胶囊，跳转至全屏 `SearchScreen`。
     * 支持自动聚焦、跨标题与正文 FTS 搜索、`全部角色 / 当前角色` 范围筛选、结果计数、角色标记与一键直达对话（并同步收起键盘）。
     * 抽屉底部改为并排的「首页 / 设置」快捷入口。
  5. **辅助快速模型与自动生成对话标题 (`UiPrefs.kt`, `ChatViewModel.kt`, `SettingsScreen.kt`)**：
     * 在「设置 → 对话与交互」新增「自动生成对话标题」开关与「辅助快速模型」可搜索选择器（默认跟随当前模型，可指定如 Flash / Mini 等低成本快速模型）。
     * 新对话首轮回复完成后，后台静默使用辅助模型生成简短中文标题并自动更新会话。
* **验证结果**：
  * 执行 `testDebugUnitTest assembleDebug assembleRelease exportDebugApk exportReleaseApk --no-daemon` 全部通过（`BUILD SUCCESSFUL in 1m 35s`）。
  * 通过 ADB 覆盖安装 `releases/OnlyChat-v0.9.0-debug.apk` 到 `00152151L001330`（`dev.onlychat.app.debug`），未触碰正式包 `dev.onlychat.app`。
  * 真机截图复核确认：`HomeScreen`（极简新 Logo + 问候 + 继续上次 + 快捷入口）、`SearchScreen`（1841 条全库搜索与筛选）、`ConversationDrawer`（搜索胶囊 + `首页/设置` 并排）、以及**抽屉展开时按系统返回键正确收起抽屉并停留在 `ChatScreen`** 全部正常。
* **下一步**：请用户体验 `v0.9.0` 的首页、独立搜索页、极简新图标、全链路返回键手感与自动生成标题效果。

### 2026-12-19 — Session #13：v0.10.0 根治 AIS 模型级联删除与中文搜索失效、模型收藏、滚动标语、首字头像、长按重命名/重新生成标题、思考参数说明与自定义输入
* **完成内容**：
  1. **根治 AIS（及所有服务商）拉取/保存时清空已有模型的重大 Bug (`Daos.kt`)**：
     * 根因：`@Insert(onConflict = OnConflictStrategy.REPLACE)` 在 SQLite 底层等价于 `DELETE + INSERT`，由于 `model_presets`（以及 `message_nodes` / `message_variants`）设置了 `ForeignKey.CASCADE`，每次调用 `providerDao().upsert()`（包括拉取远程模型前自动保存服务商）都会触发级联删除，将该服务商下已有模型全部抹除。
     * 修复：全面将父子表 DAO 的写入注解升级为 Room `@Upsert`（生成 `INSERT ... ON CONFLICT DO UPDATE`），彻底杜绝级联误删。
  2. **修复中文搜索失效、输入框光标跳回开头与抽屉搜索泄漏 (`Daos.kt`, `ChatRepository.kt`, `ChatViewModel.kt`, `SearchScreen.kt`, `ConversationDrawer.kt`)**：
     * 搜索查询：弃用默认 `simple` 分词器无法匹配中文子串的 FTS4 `MATCH`，改为基于 `title / preview LIKE` + `EXISTS (SELECT 1 FROM message_variants ... LIKE)` 短路匹配的查询，兼顾中文准确率与大库性能；同时支持并发取消旧搜索任务。
     * 光标跳动：`SearchScreen` 改用本地同步 `mutableStateOf` 维护输入状态，配合 `180ms` 防抖触发后端查询，避免每次击键经由大 `combine()` Flow 异步回传导致光标跳到开头。
     * 搜索状态泄漏：`ConversationDrawer` 不再受 `SearchScreen` 全局 `searchQuery` 过滤影响，避免内页搜索后外层抽屉误显示“没有匹配的记录”。
  3. **新增模型收藏 (`ModelPresetDao`, `ChatRepository`, `ChatViewModel`, `ModelPickerSheet.kt`, `ProviderDetailScreen.kt`, `SettingsScreen.kt`)**：
     * 新增星标矢量图标 `ic_star.xml` / `ic_star_filled.xml`；在模型选择器与服务商详情页支持一键收藏/取消收藏。
     * `ModelPickerSheet` 顶部置顶展示「已收藏」分组；设置页辅助快速模型选择弹窗同步标注收藏星标。
  4. **交互细节与视觉打磨 (`HomeScreen.kt`, `ConversationDrawer.kt`, `RoleAvatar.kt`, `ChatScreen.kt`, `Composer.kt`)**：
     * 抽屉底部「设置」与「首页」对调位置（设置居左、首页居右）。
     * `HomeScreen` 标语改为类似 crDroid 的时段问候与简洁趣话轮播动画（每 4.5s 自动切换，点击可立即切换）。
     * 长按对话菜单新增「重命名标题」与「重新生成标题」。
     * 新增 YouTube / Google 通讯录风格的 `RoleAvatar`（取角色名首字 + 确定性柔和配色圆形头像），应用于首页、抽屉顶部与角色切换面板。
     * 移除 `ChatScreen` 右上角策略图标与 `Composer` 快捷按钮上的多余 `BadgedBox` 小红点，改用克制的图标着色反馈。
     * `Composer` 的 `ThinkingSliderPanel` 新增 `(i)` 参数说明与自定义弹窗：逐项展示当前服务商中文思考档位对应的实际线上传输参数，并支持用户手动填入自定义 `effort` 字符串或 Gemini `thinkingBudget` 整数直接生效。
* **验证结果**：
  * `versionCode = 10` / `versionName = "0.10.0"`；执行 `testDebugUnitTest assembleDebug assembleRelease exportDebugApk exportReleaseApk --no-daemon` 一次通过（`BUILD SUCCESSFUL in 1m 36s`）。
  * 导出 `releases/OnlyChat-v0.10.0-debug.apk`（`33M`）与 `releases/OnlyChat-v0.10.0-release.apk`（`4.0M`），并覆盖安装 Debug 包至 `dev.onlychat.app.debug`（`Success`），未触碰正式包 `dev.onlychat.app`。
  * 真机截图复核 `HomeScreen`（`v0100_home.png`）：新首字头像、时段滚动标语与极简 Logo 均清晰协调。
* **下一步**：请用户体验 `v0.10.0` 全部修复与新功能（重点验证 AIS 添加/拉取模型保留、中文搜索与光标稳定、模型收藏、长按重新生成/重命名标题、思考参数说明与自定义输入）。

### 2026-12-20 — Session #14：v0.11.0 收尾打磨（AIS 默认关过滤器、思考块折叠修复、辅助标题报错修复、流式渲染缓存、角色自定义头像、文泉驿字体、提示词拖拽挂载/长按移除与重复角色一键合并）
* **完成内容**：
  1. **AIS 默认关闭安全过滤器 (`ApiPolicy.kt`)**：`GeminiPolicy.safetyPreset` 默认值改为 `GeminiSafetyPreset.OFF`，无需每次手动关闭。
  2. **修复思考块流式输出时手动折叠被自动弹开 (`ChatComponents.kt`)**：将 `ThinkingCardView` 的 `rememberSaveable(text.hashCode())` 改为仅依赖 `LazyColumn` 稳定项 key 的 `rememberSaveable`，流式新 token 到达不再重置用户的折叠状态。
  3. **修复辅助模型生成标题误报未填 Key (`ChatViewModel.kt`)**：`generateTitleForContent` 改为返回 `Result<String>`，将 `maxTokens` 提升至 `256` 并接入 `RequestBuilder.buildRequest(..., minThinkingOverride = spec)` 思考降级链，真实透传 `StreamEvent.Error(message, statusCode)`，避免因思考耗尽或参数报错误导用户以为未填 Key。
  4. **流式渲染性能优化 (`ChatViewModel.kt`)**：将 `timeline` 与 `activeContextTurns` 计算与 `streamSnap` 解耦并按 `nodes` 引用缓存，避免每 55ms 流式刷新都重建整条时间轴和计数。
  5. **角色自定义图片头像 (`Entities.kt`, `OnlyChatDatabase.kt`, `RoleAvatar.kt`, `AssistantDetailScreen.kt`, `AssistantsScreen.kt`, `HomeScreen.kt`, `ConversationDrawer.kt`, `SearchScreen.kt`)**：Room 升至 v4 并提供无损 `MIGRATION_3_4`（`assistants.avatarPath`）；支持本地选图自动居中裁切为 256×256 PNG 并可随时恢复首字头像。
  6. **新增文泉驿字体一键下载 (`FontManager.kt`)**：新增 **文泉驿微米黑 (`wqy-microhei.ttc`)** 与 **文泉驿正黑 (`wqy-zenhei.ttc`)** 下载预设。
  7. **提示词模块体验升级 (`AssistantDetailScreen.kt`)**：支持通过 Compose 原生 `dragAndDropSource` / `dragAndDropTarget` 将未挂载模块按住拖入已挂载区（保留轻点添加与上下排序），并对已挂载模块支持**长按移除**。
  8. **重复角色一键合并 (`ChatRepository.kt`, `ChatViewModel.kt`, `AssistantsScreen.kt`)**：在角色页自动检测同名重复角色（如导入自双平台的两个 `mzk`），提供顶部一键合并卡片，安全迁移全部对话并保留提示词最完整的一项。
* **验证结果**：
  * `versionCode = 11` / `versionName = "0.11.0"`；执行 `testDebugUnitTest assembleDebug assembleRelease exportDebugApk exportReleaseApk --no-daemon` 全部通过（`BUILD SUCCESSFUL in 1m 51s`）。
  * 导出 `releases/OnlyChat-v0.11.0-debug.apk`（`33M`）与 `releases/OnlyChat-v0.11.0-release.apk`（`4.1M`），已覆盖安装 Debug 包至 `dev.onlychat.app.debug`（`Success`），未触碰正式包 `dev.onlychat.app`。
* **下一步**：请用户体验 `v0.11.0` 收尾版本，可在「设置 → 角色与提示词」顶部直接一键合并同名重复角色（如两个 `mzk`）。

### 2026-12-20 — Session #15：v0.12.0 流式生命周期与滚动体验修复 + 真机实测打磨
* **完成内容**：
  1. **根治停止输出后仍显示正在输出 (`ChatViewModel.kt`, `LlmStreamingClient.kt`, `Daos.kt`, `ChatRepository.kt`, `OnlyChatApplication.kt`)**：
     * 根因：`generateAssistantReply` 与 `runContextCompaction` 的 `finally` 中直接调用 `suspend` 函数 `repository.updateVariant()` 而未包裹 `withContext(NonCancellable)`，协程取消时立即抛出 `CancellationException`，导致 DB 中的 `status` 永远停留在 `STREAMING`、`streamingOverlay` 未清空；同时阻塞式 `source.readUtf8Line()` 不会即时响应取消。
     * 修复：`finally` 落盘包裹 `withContext(NonCancellable)`；`streamingOverlay` 与 `activeStreamJob` 清理加身份校验；`LlmStreamingClient` 通过 `invokeOnCompletion` 在取消时立即 `call.cancel()`；`stopStreaming()` 立即清 UI 状态；启动时调用 `recoverStaleStreamingVariants()` 自动修复历史残留的 `STREAMING` 行。
  2. **修复重新生成渲染延迟与闪帧 (`ChatRepository.kt`, `ChatViewModel.kt`)**：
     * `ChatRepository.createAssistantPlaceholder` 改为先 `insertVariant` 再 `selectVariant`，消除重新生成时的短暂旧变体闪帧。
     * `ChatViewModel` 新增按 `VariantCacheKey` 缓存的非流式变体 `ChatListItem` LRU 缓存（400 条），流式刷新时非活跃历史消息 O(1) 复用，不再每帧重解析 JSON 与 Markdown；首 token 立即 emit，节流间隔优化为 `40ms`。
  3. **后台保活前台服务 (`StreamKeepAliveService.kt`, `AndroidManifest.xml`, `MainActivity.kt`, `OnlyChatApplication.kt`, `ChatViewModel.kt`)**：
     * 新增轻量前台服务 `StreamKeepAliveService`（`foregroundServiceType="dataSync"` + 静音通知 + 通知栏「停止」按钮），仅在流式生成期间运行，结束后自动停止。
     * 流式协程改由 `appScope` 托管（不再绑定 `viewModelScope`），避免切后台或 Activity 重建时被系统冻结/取消。
  4. **流式底部贴合滚动与结束防弹顶 (`ChatScreen.kt`)**：
     * 改为监听 `canScrollForward` 与 `NestedScrollSource.UserInput`：流式期间随新行和 `lastVisibleItem.size` 增长持续贴合最底部（内容向上生长），用户手指主动上滑时立刻让出控制权。
     * 流式结束切换到最终持久化 Markdown 块后，等待两帧布局稳定并重新锚定底部，避免因 `blockIndex` 变化弹回顶部；流式期间禁用 `MarkdownBlockItem` 与流式项的 `animateItem`。
  5. **真机实测顺手修复的 3 个 UI/导航小问题 (`Composer.kt`, `ChatComponents.kt`, `AndroidManifest.xml`)**：
     * `Composer` 发送按钮启用态显式绑定 `primary` / `onPrimary`，改善深色动态取色下箭头对比度。
     * `EmptyChatState` 增加 `verticalScroll(rememberScrollState())`，避免软键盘弹出时「调整路由策略」按钮被压扁。
     * `MainActivity` 添加 `android:launchMode="singleTop"`，避免从后台/通知返回时重新回到首页。
* **验证结果**：
  * `versionCode = 12` / `versionName = "0.12.0"`；两次执行 `testDebugUnitTest assembleDebug assembleRelease exportDebugApk exportReleaseApk --no-daemon` 均一次性通过（`1m 35s` / `1m 13s`）。
  * 导出 `releases/OnlyChat-v0.12.0-debug.apk` 与 `releases/OnlyChat-v0.12.0-release.apk`，已覆盖安装至 `dev.onlychat.app.debug`（未触碰正式包 `dev.onlychat.app`）。
  * 真机实测通过：流式期间 `StreamKeepAliveService` 确认 `isForeground=true (types=0x00000001)`；切后台后完整接收 300 词回复（`9.8s`, `↑2.0k ↓382`）并自动结束服务；返回稳定停在底部；重新生成后立即点停止，脉冲点消失、`< 2/2 >` 可切换、前台服务立即退出；复测键盘弹出态 `EmptyChatState` 按钮完好无压扁。
* **下一步**：等待用户体验 `v0.12.0`；如需将稳定版同步安装到正式包 `dev.onlychat.app`，请告知后执行。
