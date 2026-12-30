# Only-Chat 开发日志与项目基线 (DEVLOG)

> **使用约定**：本文件作为跨会话/上下文压缩后的唯一真相来源（Single Source of Truth）。每次工作结束前更新「快速交接卡片」并在文末追加精炼会话记录。

---

## 0. 上下文压缩快速交接卡片 (Handoff Checkpoint)

* **当前版本**：`v1.6.0` (`versionCode = 160`)，数据库 `version = 8`
* **远端仓库**：`https://github.com/pgntgz/only-chat-android`（`origin/master`）
* **关键架构文档**：[`docs/V1_0_0_PLAN.md`](docs/V1_0_0_PLAN.md)、[`docs/V1_1_0_PLAN.md`](docs/V1_1_0_PLAN.md)、[`docs/V1_2_0_PLAN.md`](docs/V1_2_0_PLAN.md)、[`docs/TYPOGRAPHY_SPEC.md`](docs/TYPOGRAPHY_SPEC.md)、[`docs/BACKUP_FORMAT.md`](docs/BACKUP_FORMAT.md)
* **许可证**：`GNU AGPL-3.0-or-later`（根目录 [`LICENSE`](LICENSE)）
* **稳定 APK 输出目录**：`releases/`（已列入 `.gitignore`）
  * **Release（推荐日常使用）**：`releases/OnlyChat-v1.6.0-release.apk`（`pgntgz.org` 正式签名 + R8 混淆压缩，包名 `dev.onlychat.app`）
  * **Debug**：`releases/OnlyChat-v1.2.0-debug.apk`（包名 `dev.onlychat.app.debug`，可与 Release 并存、数据独立）
* **工具链**：AGP `9.1.1`（内置 Kotlin）、Gradle `9.5.1`、Kotlin `2.3.21`、KSP `2.3.16`、`compileSdk = 37`、`minSdk = 29`、`targetSdk = 35`、Compose BOM `2026.12.00`、`material3 = 1.5.0`（Material 3 Expressive 稳定版）、`material-color-utilities = 6.1.0`、`androidx.palette = 1.1.0`、`Room = 2.7.2` + `androidx.sqlite:sqlite-bundled:2.5.2`、`commonmark = 0.24.0`、`commons-compress = 1.27.1` + `xz = 1.10`、`profileinstaller = 1.4.1`。
* **本机已验证构建命令**（需 `BypassSandbox: true`）：
  ```bash
  /home/archuser/.gradle/wrapper/dists/gradle-9.5.1-bin/iq79hdu3mqx29lgffhp8bfmx/gradle-9.5.1/bin/gradle testDebugUnitTest exportReleaseApk --no-daemon
  ```
* **不可违背红线（Invariants）**：
  1. **严禁读取工作区内私人备份压缩包**（`cherry-studio.*.zip`、`rikkahub_backup_*.zip`）的任何聊天正文内容；绝不可提交进 Git。
  2. **100% FOSS / F-Droid 合规**：仅使用 `google()` 与 `mavenCentral()`，禁止 Play Services、Firebase 与 `material-icons-extended`。
  3. **UI 与产品原则**：严格 Material Design 3 + Material Symbols Rounded 图标 + 无表情符号；API 策略优先，参数用直白中文解释并标注线上传输名；不做 Agent / MCP / 沙盒 / 世界书。
  4. **ADB 安全**：`dev.onlychat.app`（正式）与 `dev.onlychat.app.debug`（调试）严格分离，未经允许不覆盖正式包。
* **核心模块地图 (`app/src/main/java/dev/onlychat/app/`)**：
  * `data/model/`：`ApiPolicy.kt`、`ThinkingCapabilityRegistry.kt`、`MessageModels.kt`、`PromptAssembler.kt`
  * `data/db/`：`Entities.kt`、`Daos.kt`（全 `@Upsert` 防级联误删 + `RoomRawQuery` + 键集分页索引回填）、`OnlyChatDatabase.kt`（Room **v6** + `BundledSQLiteDriver` + 迁移 1→6 + 独立原生 SQL `message_search_fts` FTS5 虚表，已彻底移除僵尸 `message_variants_fts`）
  * `data/search/`：`CjkSearchNormalizer.kt`（NFKC + 轻量简繁折叠 + CJK 单字位置拆分）、`FtsQueryCompiler.kt`（短语防伪命中 + 2-gram 重叠模糊兜底）、`SearchIndexManager.kt`（事务同步 + 分批后台回填 + L1/L2/L3 三层检索漏斗）
  * `data/importer/`：`StreamingJsonReader.kt`、`CherryStudioImporter.kt`、`RikkaHubImporter.kt`、`ProviderRestoreHelper.kt`、`TavernCardParser.kt`（使用 `useWriterConnection { immediateTransaction }` + 导入批量建 FTS5 索引）
  * `data/prefs/`：`UiPrefs.kt`（双轨字体/排版开关/引导状态/FTS5 版本）、`FontManager.kt`（双轨真多字重 Regular+Bold，严格官方 GitHub 源 + `SevenZFile` 解包清理）、`BackgroundStorage.kt`
  * `data/repository/`：`ChatRepository.kt`（FTS5 事务同步 + 预置「OnlyChat 排版协议（GFM + Callout）」模块）、`SearchQueryParser.kt`（简繁折叠高亮定位与居中摘要）
  * `api/`、`service/`：`RequestBuilder.kt`、`LlmStreamingClient.kt`、`StreamKeepAliveService.kt`
  * `ui/markdown/`：`MarkdownBlock.kt`、`MarkdownParser.kt`（完整 GFM 含 Autolink / 表格对齐 / 真嵌套列表 / 矢量任务清单 / `<details>` / 13 类 Obsidian Callout）、`PanguVisualSpacing.kt`（纯视觉 `letterSpacing`，零字符插入不污染复制）、`CodeHighlighter.kt`、`MarkdownBlockViews.kt`
  * `ui/onboarding/`：`FontOnboardingScreen.kt`（现代中文排版预览 + 官方套装下载 + 跳过系统字体）
  * `ui/settings/`：`SettingsRegistry.kt`（内存即时搜索注册表，中英/别名/拼音首字母）、`SettingsScreen.kt`（7 大分类主页）、`SettingsSubScreens.kt`（6 个独立二级页 + 脉冲高亮定位 + FTS5 状态/重建 + 缓存管理）
  * `ui/chat/`、`ui/home/`、`ui/search/`、`ui/assistants/`、`ui/policy/`、`ui/inspector/`、`ui/common/`

---

## 1. 历史里程碑浓缩（v0.1.0 – v0.10.0）

| 版本 | Commit | 核心成果 |
| :--- | :--- | :--- |
| `v0.1.0` | `9c95979` | Phase 0+1 MVP：Room v1、`RequestBuilder`、OkHttp SSE、块级扁平化 Markdown + 异步高亮 LRU |
| `v0.2.0` | `8063190` | MD3 视觉与动效基线（`Motion.kt`、`Haptics.kt`、`SettingsGroup.kt`、`UiPrefs.kt`、`compileSdk=36`、R8 Release） |
| `v0.3.0` | `c1ce3e9` | Room v2（角色 + 提示词模块）、Cherry Studio & RikkaHub OOM 安全流式导入器 |
| `v0.4.0` | `a25f972` | 角色优先抽屉、服务商/Key 一起还原、旧对话时间戳修正、远程模型筛选器、`ThinkingCapabilityRegistry` |
| `v0.5.0` | `6236136` | 30 个去底品牌 Logo、MD3 思考滑块与自动最低降级链、弹出式角色选择、时间轴与上下文压缩初版 |
| `v0.6.0` | `190a00d` | 修复品牌 SVG 弧线、全 UI 去 emoji、Room v3（`isBookmarked`）与消息操作菜单、增强压缩面板、`docs/BACKUP_FORMAT.md` |
| `v0.7.0` | `b53b696` | 修复双向侧滑手势冲突、真机截屏去霓虹配色优化 |
| `v0.8.0` | `a0475dc` | 抽屉搜索 IME 修复、统一输入栏、全屏时间轴、恢复直达 Wire Inspector、6 套配色预设与 `FontManager` |
| `v0.9.0` | `7f61a0d` | 极简 KISS Logo、`BackHandler` 返回链与键盘收起、独立 `HomeScreen` / `SearchScreen`、辅助快速模型 |
| `v0.10.0` | `e09b127` | `@Upsert` 根治级联误删模型、`LIKE`/`EXISTS` 修复中文搜索、本地状态修复光标跳动、模型收藏、首字头像、时段滚动标语 |

---

## 2. 近期开发日志

### 2026-12-20 — Session #14 (`v0.11.0`, `139d340`)
* AIS 默认关闭安全过滤器（`GeminiSafetyPreset.OFF`）；修复思考块流式折叠被弹开；辅助标题误报 Key 改透传真实错误；流式期间缓存时间轴计算；Room v4 角色自定义图片头像；新增文泉驿微米黑/正黑下载；提示词模块拖拽挂载/长按移除；同名重复角色一键合并。

### 2026-12-20 — Session #15 (`v0.12.0`, `c3b89f2`)
* 修复停止后仍显示输出中（`finally` 包裹 `NonCancellable` + `call.cancel()` + 启动清理残留 `STREAMING`）；先 `insertVariant` 再 `selectVariant` + `VariantCacheKey` LRU 缓存消除重生成延迟；新增 `StreamKeepAliveService`（`dataSync`）+ `appScope` 托管防切后台中断；`LazyColumn` 实时贴底随行数上推并在结束后重新锚定底部防弹顶；顺手修复发送按钮对比度、`EmptyChatState` 键盘可滚动与 `MainActivity` `singleTop`。真机实测后台完整收完 300 词回复并立即响应停止。

### 2026-12-20 — Session #16 (`v0.13.0`)
* **完成内容**：
  1. **Markdown 渲染与自定义字体粗体修复** (`FontManager.kt`, `MarkdownParser.kt`, `MarkdownBlockViews.kt`, `MarkdownParserTest.kt`)：改用 `Font(file, FontWeight.Normal)` 正常合成粗斜体；新增 CJK 标点旁的 `**` / `*` / `~~` 边界归一化（保留代码块/行内代码不受影响）、`<br>` 换行、图片链接与 GFM 任务列表 `☑`/`☐`；加粗提升为 `FontWeight.Bold`、支持可点击 `LinkAnnotation.Url`、按列宽对齐表格避免重叠。
  2. **辅助（杂活）模型修复与测试** (`UiPrefs.kt`, `ChatViewModel.kt`, `SettingsScreen.kt`, `OnlyChatApp.kt`)：修复 `sendMessage` 提前覆盖 `"新对话"` 导致自动标题永不触发的根因；抽离统一 `runAuxPrompt(maxTokens=1024)`（合并服务商+模型策略，支持空文本自动降级）；新增 `辅助模型思考档位`（`自动最低` / `关闭思考` / `低思考` / `默认不传`）与「测试连接」按钮。
  3. **重叠渲染与卡顿修复** (`ChatScreen.kt`, `ChatComponents.kt`, `RoleAvatar.kt`)：移除助手子块 `animateItem` 防变体切换/重生成重叠；合并重复的贴底 `LaunchedEffect`；修复 `CompactionCardView` 流式重展开；约束 `AssistantFooterView` 用量栏 `weight(1f)` 防挤压；`RoleAvatarStorage` 增加 32 条内存 `LruCache`。
  4. **上下文大小限制** (`UiPrefs.kt`, `ChatViewModel.kt`, `SettingsScreen.kt`)：新增中英文混排估算的 `contextTokenLimit`（`不限`/`8k`/`16k`/`32k`/`64k`/`128k`/自定义），在保留最新消息与压缩检查点的前提下裁剪超额历史。
  5. **角色机制升级** (`AssistantDetailScreen.kt`)：简介栏旁新增「生成」按钮（调用辅助模型）；核心提示词默认折叠并显示字数与摘要预览；提示词模块升级弹簧缩放/边框/编号动效；新增「默认模型与策略预设」与「一键套用当前对话预设」。
  6. **酒馆角色卡兼容** (`TavernCardParser.kt`, `RoleAvatar.kt`, `AssistantsScreen.kt`, `TavernCardParserTest.kt`)：纯 Kotlin 解析 PNG（`ccv3`/`chara`）与 JSON（V1/V2/V3），默认忽略世界书仅统计提示条数，PNG 卡面自动裁切设为角色头像。
  7. **AGPL-3.0 许可证** (`LICENSE`, `SettingsScreen.kt`)：添加官方 SPDX `AGPL-3.0-or-later` 并在设置页「关于 → 开源许可」标明 `GNU AGPLv3`。
* **验证结果**：
  * `versionCode = 13` / `versionName = "0.13.0"`；完整 Gradle 构建与单元测试通过（`1m 48s`）。
  * 导出 `releases/OnlyChat-v0.13.0-debug.apk` 与 `releases/OnlyChat-v0.13.0-release.apk`，覆盖安装至 `dev.onlychat.app.debug`（未动正式包）。
  * 真机截图复核：`HomeScreen`、`SettingsScreen`（辅助模型思考档位/测试连接、Token 上限、AGPLv3）、`AssistantsScreen`（导入角色卡入口）、`AssistantDetailScreen`（折叠核心提示词、AI 生成简介、默认模型与策略预设）；`logcat` 零 OnlyChat 报错。
* **下一步**：等待用户体验 `v0.13.0`；如需对截图中的某处重叠现象定向排查，请附截图。如需将稳定版同步安装至正式包 `dev.onlychat.app`，请告知后执行。

### 2026-12-20 — Session #17 (`v0.14.0`)
* **完成内容**：
  1. **代码审阅定位搜索返 0 条 / 卡顿三大根因并全面重写** (`Entities.kt`, `OnlyChatDatabase.kt`, `Daos.kt`, `ChatRepository.kt`, `ChatViewModel.kt`, `SearchScreen.kt`)：
     * Room 升至 **v5**（`MIGRATION_4_5`），为 `message_variants` 补上 `conversationId` 索引；将原先 1,845 次重复 `EXISTS` 扫描改写为单次 `IN (SELECT DISTINCT ...)` 查询。
     * 角色筛选下沉到 SQL `LIMIT 150` 之前；转义 `%`/`_`/`\` 通配符；移除 `ChatRepository` 中静默吞异常的 `.getOrDefault(emptyList())`。
     * 新增 `isSearching` / `searchError` 状态与加载条，杜绝查询未完成时闪出「0 条 / 没有找到」；返回居中命中摘要并高亮关键词；查询完成前先展示标题/预览即时命中。
  2. **端到端图片与文件附件功能** (`MessageModels.kt`, `AttachmentStorage.kt`, `RequestBuilder.kt`, `ChatRepository.kt`, `ChatViewModel.kt`, `Composer.kt`, `ChatComponents.kt`, `ChatScreen.kt`)：
     * 新增 `MessagePart.Attachment` 与 `AttachmentStorage`（图片等比缩放至 `1536px` 内并做内存缩略图 LRU 缓存；代码/文本文件提取 UTF-8 内容）。
     * `RequestBuilder` 同时支持 OpenAI 兼容/OpenRouter/NanoGPT（多模态 `image_url`、PDF `file_data`、文本内联）与 Google AI Studio（原生 `inlineData`、文本内联）。
     * `Composer` 新增 `+` 附件菜单（上传图片/上传文件）与发送前预览条（支持纯附件发送）；`UserBubbleView` 支持渲染圆角图片缩略图与文件卡片。
* **验证结果**：
  * `versionCode = 14` / `versionName = "0.14.0"`；完整 Gradle 构建与单元测试一次通过（`2m 2s`），已导出 `releases/OnlyChat-v0.14.0-{debug,release}.apk` 并安装至 `dev.onlychat.app.debug`（未动正式包），`MIGRATION_4_5` 启动零崩溃。
* **下一步**：请用户实测新版搜索与图片/文件附件上传；如需将 `v0.14.0` 正式包同步安装至 `dev.onlychat.app`，请告知。

### 2026-12-20 — Session #18 (`v0.15.0`)
* **完成内容**：
  1. **修复全部品牌矢量图标裁剪/消失问题** (`app/src/main/res/drawable/*.xml`, `BrandIcon.kt`)：统一将 31 个矢量 XML 中 `android:pathData` 的前导小数点（如 `.503`、`-.975`）规范化为 `0.503`、`-0.975`，根治 Compose `FastFloatParser` 截断导致 OpenRouter / Google AI Studio / ZhiPu / Grok 等图标异常；`BrandBadge` 内 `remember` 缓存图标匹配结果。
  2. **附件菜单升级为现代 MD3 弹出面板** (`ic_image.xml`, `Composer.kt`)：移除旧式 `DropdownMenu`，改为紧凑圆角 `ModalBottomSheet`（`选择图片` / `选择文件` 双列大圆角 tonal 卡片 + `pressScale`）；`+` 按钮增加 `0°→45°` 旋转动画；输入框外层增加 `animateContentSize`。
  3. **多关键词 AND 搜索引擎与搜索历史** (`SearchQueryParser.kt`, `Daos.kt`, `ChatRepository.kt`, `ChatViewModel.kt`, `UiPrefs.kt`, `SearchScreen.kt`, `SearchEngineTest.kt`)：支持空格分隔多关键词（最多 6 词，去重、转义 `%`/`_`/`\`）；Room `@RawQuery` + 参数化 `SimpleSQLiteQuery` 实现多词 AND 过滤并优先返回单条含全部关键词的命中片段；支持多词重叠区间合并高亮、即时标题/预览过滤、IME 搜索提交与持久化最近搜索历史（最多 10 条）。
  4. **高对比阅读背景与自定义背景图片** (`BackgroundStorage.kt`, `UiPrefs.kt`, `SettingsScreen.kt`, `ChatScreen.kt`, `OnlyChatApp.kt`)：新增 6 种聊天阅读背景（`跟随主题` / `纯粹纯黑` / `暗夜高对比` / `纸墨高对比` / `护眼墨灰` / `自定义图片`）；聊天区局部覆盖高对比 `MaterialTheme` 提升阅读性；自定义图片支持 IO 异步缩放（最长边 `1920px`）与 `LruCache(2)`、遮罩浓度滑块（`15%–85%`）及 Android 12+ 模糊度调节（`0–20dp`）。
  5. **全局流畅度与动效重构** (`Motion.kt`, `OnlyChatApp.kt`, `ChatScreen.kt`, `ChatViewModel.kt`, `TimelineSheet.kt`, `ProvidersScreen.kt`, `HomeScreen.kt`)：
     * 调优 `Motion.kt` 弹簧曲线消除生硬感；`OnlyChatApp.kt` 下沉状态收集至各 `composable(...)` 内，彻底避免流式分片/设置切换触发 `NavHost` 全树重组，转场升级为 Shared-Axis X + 轻微缩放景深。
     * 将 `inputText` 与 `pendingAttachments` 隔离到 `ChatComposerSection`，打字不再重组消息列表与顶栏；在 `ChatViewModel` 预计算 `errorCount`/`latestWireTraceJson`；`AssistantHeader` 长按改用 `rememberUpdatedState`。
     * `RightTimelineOverlay` 增加跟手右滑拖动位移与 `Animatable` 弹簧回弹；`SearchScreen` / `ProvidersScreen` / `HomeScreen` 补充 `contentType`、`animateItem` 与 `pressScale`。
* **验证结果**：
  * `versionCode = 15` / `versionName = "0.15.0"`；完整 Gradle 构建与单元测试一次通过（`2m 20s`，含新增 `SearchEngineTest`），导出 `releases/OnlyChat-v0.15.0-{debug,release}.apk`。
  * 安装至 `00152151L001330` 的 `dev.onlychat.app.debug`（未动正式包），真机截图确认 OpenRouter / NanoGPT / Google AI Studio / ZhiPu / OpenAI / Grok / Mistral Logo 全部完整清晰、`添加附件` MD3 底部面板美观可用、`SearchScreen` 高亮与加载条正常；`logcat` 零 OnlyChat 崩溃。
* **备注/待微调**：`SettingsScreen` 中「聊天阅读背景」预览卡片宽度（`92.dp`）下「纸墨高对比」略截断为「纸墨高对」，后续可随小版本顺手放宽至 `100.dp`。

### 2026-12-21 — Session #19 (上云备份与 `v1.0.0` 架构定稿)
* **完成内容**：
  1. 全面审计 Git 历史与追踪文件，确认零私人聊天备份、零 APK、零 API Key 泄露。
  2. 创建公开远端仓库 `https://github.com/pgntgz/only-chat-android` 并推送改造前完整基线（`master` 与 `v0.1.0`–`v0.15.0` 全部 15 个 Tag）。
  3. 编写 [`docs/V1_0_0_PLAN.md`](docs/V1_0_0_PLAN.md)，固化现状审计、FTS5 防伪命中 + 三层模糊检索架构、现代双轨真字重字体（更纱/思源/文泉驿）与首次引导、中文排版规范与纯视觉盘古之白、完整 GFM + Obsidian Callout + 排版协议模块、以及设置页分类重构 + 设置搜索的 4 阶段实施步骤。
* **下一步**：用户执行 `/compact` 后，按 `docs/V1_0_0_PLAN.md` 从 Phase 1 开始逐步落地 `v1.0.0`。

### 2026-12-21 — Session #20 (`v1.0.0` 大版本架构改造落地)
* **完成内容**：
  1. **排版规范与 Room 2.7 / 原生 SQLite FTS5 地基** (`docs/TYPOGRAPHY_SPEC.md`, `gradle/libs.versions.toml`, `Entities.kt`, `OnlyChatDatabase.kt`, `Daos.kt`, `Migration5To6Test.kt`)：
     * 固化 `docs/TYPOGRAPHY_SPEC.md`（中文文案规范、1.68×~1.69× 行高、标题亲密性、`LocaleList("zh-CN")`、`LineBreak.Paragraph`、OpenType 特性、纯视觉盘古之白、13 类 Callout 语义色板）。
     * 升级至 `Room 2.7.2` + `androidx.sqlite:sqlite-bundled:2.5.2`，数据库升至 **v6**（`MIGRATION_5_6`）；移除僵尸 `MessageVariantFtsEntity` 并清理旧 FTS4 表/触发器；原生 SQL 创建独立 `message_search_fts` FTS5 虚表；导入器切换至 `useWriterConnection { immediateTransaction }`。
  2. **FTS5 精准防伪命中 + 三层模糊检索与直达定位** (`CjkSearchNormalizer.kt`, `FtsQueryCompiler.kt`, `SearchIndexManager.kt`, `SearchScreen.kt`, `ChatScreen.kt`, `ChatViewModel.kt`, `FtsSearchEngineTest.kt`)：
     * 实现 NFKC + 轻量简繁折叠 + CJK 单字位置拆分 + 短语邻接查询（彻底拦截单字伪命中）；实现 L1 单消息多词 BM25 / L2 同对话跨轮次交集 / L3 重叠 2-gram 模糊兜底。
     * 搜索结果分级展示「精准匹配 / 跨轮次命中 / 模糊相关」；点击结果携带 `targetNodeId` 直达历史消息并短时脉冲高亮。
  3. **双轨真多字重字体、首次引导与 GFM + Obsidian Callout** (`FontManager.kt`, `FontOnboardingScreen.kt`, `Type.kt`, `Theme.kt`, `MainActivity.kt`, `MarkdownBlock.kt`, `MarkdownParser.kt`, `PanguVisualSpacing.kt`, `MarkdownBlockViews.kt`, `MarkdownV2ParserTest.kt`)：
     * 仅使用 **GitHub 官方上游源**（不切第三方镜像），支持更纱黑体 UI/Mono `v1.0.44`（`.7z` 自动解压 Regular+Bold 后删包，含全等宽切换）、思源黑体/等宽 Regular+Bold、文泉驿与本地导入；新增首次/可重入字体与排版引导页。
     * 完整升级 GFM（Autolink、表格对齐 + `tnum` + 横滚渐变提示、真嵌套列表、矢量任务清单、`<details><summary>`）、13 类 Obsidian Callout（含别名与 `+/-` 折叠，零 Emoji）及纯视觉层「盘古之白」（零字符插入、跳过代码/链接、不污染复制）；预置「OnlyChat 排版协议（GFM + Callout）」提示词模块。
  4. **设置页 7 大分类重构、即时搜索与遗留清理** (`SettingsRegistry.kt`, `SettingsScreen.kt`, `SettingsSubScreens.kt`, `OnlyChatApp.kt`, `SettingsRegistryTest.kt`)：
     * 拆分为 7 大分类入口 + 6 个独立二级页，顶部常驻设置搜索栏（中英/别名/拼音首字母）支持跨页直达、脉冲高亮并自动收起键盘。
     * 修复背景预览卡片宽度 `92.dp → 100.dp` 防截断，清理全部 4 处 `LocalClipboardManager` 与 1 处 `dragAndDropSource` 弃用调用。
* **验证结果**：
  * `versionCode = 100` / `versionName = "1.0.0"`；完整 Gradle 构建、R8 Release 压缩与全量单元测试（含新增 4 套测试）一次通过，导出 `releases/OnlyChat-v1.0.0-debug.apk`（45 MB）与 `releases/OnlyChat-v1.0.0-release.apk`（12 MB）。
  * 安装至 `00152151L001330` 的 `dev.onlychat.app.debug`（未动正式包），`MIGRATION_5_6` 无损升级并在数秒内完成 **30,314 条**历史记录 FTS5 索引构建；实测 `openrouter` 秒搜、`pgzb` 拼音首字母直达高亮与键盘收起、字体引导与外观设置截图复核零崩溃零截断。
* **下一步**：请用户体验 `v1.0.0`；如需将稳定版 Release APK 同步覆盖安装至正式包 `dev.onlychat.app`，请明确告知后执行。

### 2026-12-21 — Session #21 (`v1.0.1`：OCB v2 备份规范、视觉锚点/流式丝滑度、编辑重发与技术债清理)
* **完成内容**：
  1. **OCB v2 自有数据转移格式规范** (`docs/BACKUP_FORMAT.md`)：从 `v0.6.0` 草案升级至完整 OCB v2（`dbSchemaVersion = 6`），补齐 `attachments/` 与 `avatars/` 内容寻址（SHA-256 去重）、`prefs.json` 排版配置、禁止导出 FTS5 派生表、强制 `wireTrace` 请求头脱敏、`Stage → Verify SHA-256 → Atomic commit` 零损坏恢复流程及可选加密方案。
  2. **流式丝滑度与视觉锚点稳定性** (`ChatViewModel.kt`, `ChatScreen.kt`)：
     * 新增增量流式 Markdown 前缀冻结解析（仅重解析末尾活跃块，冻结已闭合块引用避免 Compose 无谓重组），发射间隔优化至 `32ms`。
     * `stickToBottom` 改为即时响应任意用户上滑拖动/滚动离开底部（彻底消除强行拉回底部的反扯感），改用单次精确底部偏移计算替代双次 `Int.MAX_VALUE / 4` 钳制抖动；移除历史消息上的 `animateItem` 位移动画消除翻阅时的视觉锚点漂移。
  3. **编辑与重发交互重构** (`MessageActionsSheet.kt`, `ChatComponents.kt`, `ChatRepository.kt`, `ChatViewModel.kt`, `ChatScreen.kt`, `OnlyChatApp.kt`)：
     * 用宽敞的 IME 自适应 `ModalBottomSheet` 替代拥挤的 `AlertDialog`，支持显示并保留附件（允许纯附件保存）。
     * 为用户消息提供清晰三选一：**分支并重发（保留原对话，推荐）**、**仅保存**、**覆盖并重发**（醒目警示删除后续楼层）；最新用户消息气泡旁增加一键快捷编辑按钮。
  4. **高优先级技术债与安全漏洞修复** (`Daos.kt`, `LlmStreamingClient.kt`, `ApiPolicy.kt`, `AndroidManifest.xml`, `MarkdownBlockViews.kt`, `ChatViewModel.kt`)：
     * 修复 `recoverStaleStreamingVariants()` 大小写不匹配 Bug（`'STREAMING'` → `LOWER(status) = 'streaming'`，`'STOPPED'` → `'stopped'`）。
     * 在 `LlmStreamingClient` 创建 `WireTrace` 时即执行 `PolicyMerger.redactHeaders`（并补齐 `cookie` / `proxy-authorization`），杜绝明文 API Key 落盘 SQLite。
     * 将 `markdownCache` 从无界 `HashMap` 替换为 `LruCache(256)`；移除 `ChatViewModel.init` 中与 `OnlyChatApplication` 重复的启动任务。
     * 修复 `CodeBlockView` 误用 `isSystemInDarkTheme()` 导致浅色阅读背景（如纸墨高对比）代码高亮发灰看不清的 Bug。
     * `AndroidManifest.xml` 设置 `android:allowBackup="false"` 防止明文 Key 被系统自动云备份。
* **验证结果**：
  * `versionCode = 101` / `versionName = "1.0.1"`；全量单元测试、R8 Release 压缩与 Lint Vital 均一次通过，已导出 `releases/OnlyChat-v1.0.1-{debug,release}.apk`。
* **下一步**：待用户确认后进入 `v1.1.0` 实现 OCB v2 导出/恢复功能（及视需要清理审计出的中低优先级债务）。

### 2026-12-21 — Session #22 (`v1.1.0`：正式发布版 — 安全加固、OCB v2 流式加密备份、统一远端同步与首页/统计收尾)
* **完成内容**（严格按 [docs/V1_1_0_PLAN.md](docs/V1_1_0_PLAN.md) 执行完毕）：
  1. **Phase 1 — 安全止血、技术债清零与正式 Release 签名**（`9bf2f34`）：
     * **DB `v6 → v7` 迁移**（`OnlyChatDatabase.MIGRATION_6_7`，导出 `schemas/.../7.json`）：原地脱敏存量 `wireTraceJson` 请求头与 URL 密钥；按 `(providerId, baseModelId)` 合并重复模型并重定向 `conversations.activeModelId` / `assistants.defaultModelId` 后建 `UNIQUE` 索引；新增 `ModelIdGenerator`（`mdl-` + SHA-256）与自然键 Upsert；新增 `providers.updatedAt`、`model_presets.updatedAt` 与 `sync_tombstones` 墓碑表。
     * **非阻塞安全 `VACUUM` 维护管线**（`DatabaseMaintenanceCoordinator.kt`）：严禁在 `Application.onCreate()` 阻塞，改为首屏后在 `DatabaseMaintenanceMutex` 保护与磁盘余量检查（`>= 2.5 × dbSize + 32 MB`）下于 `Dispatchers.IO` 执行 `PRAGMA wal_checkpoint(TRUNCATE); VACUUM;`，附轻量进度遮罩与设置页手动入口；单测以原始 `.db` 字节扫描验证零密钥残留。
     * **技术债清零**：统一全部 25 处硬编码 `CodeTextStyle` → `rememberCodeTextStyle()`；`LlmStreamingClient` 实现 WHATWG 多行 SSE `SseEventAccumulator`；`ThinkingCapabilityRegistry` 升级 `(providerId, baseModelId)` 键 + `UiPrefs` 持久化 + 14 天 TTL + 改配置定向失效；`AttachmentStorage` 升级为内容寻址 `<sha256>.<ext>`。
     * **正式签名与 CI**：本机生成 `app/keystore/onlychat-release.jks`（`CN=pgntgz.org, OU=pgntgz.org, O=pgntgz.org`，RSA 4096，50 年，alias `onlychat`）与 `keystore.properties`（严格 `.gitignore`，绝不入库）；`app/build.gradle.kts` 支持环境变量 + `keystore.properties` 双路签名与 `ONLYCHAT_REQUIRE_RELEASE_SIGNING` 强校验；新增 `.github/workflows/build-and-release.yml`（含 SLSA Attestation）。
  2. **Phase 2 — OCB v2 流式加密备份与前台保活服务**（`617115f`）：
     * 引入 MIT 协议 `org.bouncycastle:bcprov-jdk18on:1.80` 并排除 `/org/bouncycastle/**` 无关资源（Release APK 总增量仅 `+161.3 KiB`）；实现 `OcbCrypto.kt`（44B `OCBE` 头、64 KiB 分块 `AES-256-GCM-STREAM`、`Argon2id 32 MiB/t=3/p=1` + DoS 参数上限 + `isFinal` 截断检测）。
     * 实现 `OcbBackupExporter` / `OcbBackupImporter`：全链路管道直连零明文 `.zip` 落盘、`manifest.json` 末尾写入、Zip Slip 规范路径校验、2 GiB 熔断、全量 SHA-256 校验、强制二次脱敏 `wireTrace`，以及 `DatabaseMaintenanceMutex` 下唯一 SQLite WAL `immediateTransaction` 真 ACID 恢复（4 种冲突策略）。
     * 实现 `DataTransferService`（`FOREGROUND_SERVICE_DATA_SYNC`、30 分钟 `PARTIAL_WAKE_LOCK`、Android 15 `onTimeout` 优雅退出、`ForegroundServiceStartNotAllowedException` 防御）与启动孤儿 Staging 清理；接入「设置 → 数据与搜索索引」UI。
  3. **Phase 3 — 统一远端同步（WebDAV + S3/R2 + Syncthing）与 WorkManager 自动同步**（`608483f`）：
     * 实现 `SyncKeyManager`（DEK + Argon2id `vault.json` + `HKDF-SHA256` 对象级子密钥 + Android Keystore 无生物识别绑定缓存与 ROM 刷机失效无损降级至 `LOCKED_NEEDS_PASSPHRASE`）与 `SyncEngine`（每设备独占 `heads/dev_<id>.json`、双端并发冲突保留 `（同步冲突 · <设备名>）` 副本、墓碑防复活、分层压实与 7 天 Safe GC）。
     * 实现三大纯 FOSS 适配器：`WebDavStorageAdapter`（OkHttp + 429/503 退避）、`S3StorageAdapter`（纯 Kotlin AWS SigV4 + Cloudflare R2 `region=auto` + `ListObjectsV2` `IsTruncated` 循环翻页）、`SyncthingSafAdapter`（`DocumentsContract.queryChildDocuments()` 批量查表）。
     * 新增 `RemoteSyncScreen` 与 `SyncAutoWorker`（`androidx.work:work-runtime-ktx:2.10.0`，纯 `CoroutineWorker` 严禁后台拉起 FGS，2 分钟防抖 + 冷却期 + Wi-Fi/电量约束）。
  4. **发版前 UI 收尾**（`cffc8c2`, `f9758a2`）：
     * 首页顶部改为等高 `2 + 1 + 1` 角色快捷行（上次角色 2 格宽 + 2 个次近角色 1×1 方块），下方保持全宽「继续上次」对话列表与底部 2×2 快捷入口。
     * 新增 RikkaHub 风格「使用统计」（`UsageStatsLoader.kt`, `UsageStatsScreen.kt`：KPI、近 7 日活跃柱状图、常用模型 Top 6、常聊角色 Top 6）。
     * 精简角色空对话页（`EmptyChatState`）避免与首页抢重心；左侧边栏顶部角色编辑铅笔图标改为齿轮（`ic_settings`）防误触。
* **真机迁移与发版验证**：
  * `versionCode = 110` / `versionName = "1.1.0"`；**67/67 单元测试全部通过**（含 `DatabaseMigrationV6ToV7Test`、`SseParserTest`、`ThinkingCapabilityRegistryTest`、`OcbCryptoTest`、`OcbBackupRoundTripTest`、`S3SigV4Test`、`SyncEngineTest`）。
  * 通过 KSU root 无损备份手机旧 debug 签名 `v1.0.0` 正式包数据（`/data/local/tmp/onlychat_pre_v110_backup.tar`，369M，`0600`），替换为 `pgntgz.org` 正式签名 `v1.1.0` 并修复新 UID 与 SELinux MCS 标签，零报错启动运行。
  * 已打标签 `v1.1.0` 推送至 `origin/master` 并发布 GitHub Release（附 `OnlyChat-v1.1.0-release.apk` 与 `.sha256`）。
* **交接备忘（供 `/compact` 后继续）**：
  * 本机正式签名密钥：`app/keystore/onlychat-release.jks` + 根目录 `keystore.properties`（均在 `.gitignore`，绝不提交；若需启用 GitHub Actions 自动发版，后续需在仓库 Secrets 配置 `ONLYCHAT_KEYSTORE_BASE64` 等 4 项）。
  * 手机上临时兜底备份 `/data/local/tmp/onlychat_pre_v110_backup.tar` 确认稳定后可由用户随时删除。
  * Gradle 构建在当前网络环境下建议在 `org.gradle.jvmargs` 附带 `-Djdk.tls.client.protocols=TLSv1.2 -Dhttps.protocols=TLSv1.2`。
  * `docs/V1_1_0_PLAN.md` 全部里程碑已交付完毕，后续按用户实际使用反馈进入 `v1.1.x` / `v1.2.0` 迭代。

### 2026-12-24 — Session #23 (`v1.2.0`：LaTeX 数学公式、流式锚点修复、屏蔽器诊断卡片、缓存优化与轻量内置联网搜索)
* **完成内容**（按 [`docs/V1_2_0_PLAN.md`](docs/V1_2_0_PLAN.md) M1–M5 全部落地）：
  1. **M1 — 流式像素级视觉锚点、右上角回主页与工程师提示词模块** (`ChatScreen.kt`, `ChatRepository.kt`, `ic_home.xml`)：
     * 严格隔离用户拖拽（`DragInteraction.Start` + `NestedScrollConnection`）与程序滚动，流式跟底改用 `listState.scrollBy(delta)` 像素级增量推进，根治短底栏跳顶与手势抢焦；用户一动立刻停跟，仅在滑回底部/点悬浮钮/发新消息时恢复。
     * 聊天页右上角 `DropdownMenu` 新增「返回主页」；新增预置提示词模块「网络与系统工程师语境」。
  2. **M2 — 屏蔽器专用 M3 卡片、WireTrace 响应诊断与原生引文** (`MessageModels.kt`, `LlmStreamingClient.kt`, `ChatViewModel.kt`, `ChatComponents.kt`, `WireInspectorSheet.kt`, `ic_shield_alert.xml`)：
     * 扩展 `WireTrace`（`responseHeaders`、`finishReason`、`promptFeedbackJson`、`safetyRatingsJson`、`groundingSummaryJson`、`rawResponseTail`），升级 `WireInspectorSheet`「响应」Tab 并支持点击直达。
     * `LlmStreamingClient` 完整解析 Gemini `promptFeedback.blockReason`、`candidate.finishReason`、`safetyRatings`、`groundingMetadata` 与 OpenAI `finish_reason` / `annotations`；HTTP 200 空正文不再静默吞掉，渲染为按拦截类型配色的 `BlockedNoticeCardView` 与可折叠 `CitationsCardView`。
  3. **M3 — 原生 LaTeX 数学公式渲染** (`libs.versions.toml`, `app/build.gradle.kts`, `OnlyChatApplication.kt`, `MarkdownBlock.kt`, `MarkdownParser.kt`, `MathRenderer.kt`, `MarkdownBlockViews.kt`)：
     * 引入 `ru.noties:jlatexmath-android:0.2.0`（Maven Central / FOSS / 零 WebView），通过 `LruCache<ImageBitmap>` 支持块级（`$$...$$`、`\[...\]`，带横滚与复制）与行内（`$...$`、`\(...\)`，`InlineTextContent` 居中嵌入）渲染，内置货币符号（`\$100`、`$5 to $10`）防误伤与流式未闭合降级。
  4. **M4 — 缓存提示增强与 Prompt Caching 策略** (`ApiPolicy.kt`, `RequestBuilder.kt`, `PolicyBottomSheet.kt`, `ChatComponents.kt`, `UsageStatsScreen.kt`, `UiPrefs.kt`, `ChatViewModel.kt`)：
     * 底栏升级高辨识度「缓存命中量 · 命中率%」与「写入缓存」胶囊；详细指标行补全读写明细；`UsageStatsScreen` 展示总缓存命中率；补全 Anthropic/DeepSeek 缓存 Usage 字段解析。
     * 策略面板新增 Anthropic/OpenRouter 显式 `cache_control` 断点（含 1h TTL）与 OpenAI `prompt_cache_key` / `24h` 保留；上下文限制新增「缓存友好阶梯裁剪」（默认开启，按 4 轮批裁保住前缀缓存）。
  5. **M5 — 轻量内置联网搜索（前置检索，无 MCP）** (`WebSearchModels.kt`, `WebSearchClient.kt`, `Composer.kt`, `ChatScreen.kt`, `ChatViewModel.kt`, `SettingsSubScreens.kt`, `OnlyChatApp.kt`, `SettingsRegistry.kt`)：
     * 支持 **SearXNG（自建无 Key）+ Tavily + Exa + Brave + 博查（Bocha）** 五引擎，输入框快捷工具三态切换（关闭 / 平台原生 / 应用内置），支持可选辅助模型改写搜索词、结果注入当前轮以保护 Prompt Cache、以及设置页「测试搜索」与设置搜索索引。
* **验证结果**：
  * `versionCode = 120` / `versionName = "1.2.0"`；**74/74 单元测试全部通过**（含新增 `V120FeaturesTest` 7 项测试）；Lint Vital + R8 Release 构建绿灯。
  * 导出并验签 `releases/OnlyChat-v1.2.0-release.apk`（13 MB，`CN=pgntgz.org`）与 `releases/OnlyChat-v1.2.0-debug.apk`（52 MB）。
* **v1.2.1 增量微调**：
  * `BlockedNoticeCardView` 直接在标题写明触发阶段（输入/输出）与具体拦截器名称，并将 Gemini 安全类别译为直观中文（如 `危险内容 (已拦截)`）。
  * `WireTrace` 附带本次 `MessageUsage`，`WireInspectorSheet` 顶部新增「缓存与 Token 分布」可视化小图表（缓存命中率、横向堆叠条形图、思考/正文分布、TTFT、总耗时与 `tok/s`）。
* **下一步**：待用户真机体验 `v1.2.0`（如需直接通过 ADB 覆盖安装到手机或推送 GitHub Release 请告知）。

### 2026-12-26 — Session #24 (`v1.3.0`：快速服务商预设、隔离深度研究与远程研究 MCP、对话模块增删与跨角色复制、三模式请求检视器、FTS5 分支性能优化)
* **完成内容**：
  1. **常用服务商快速下拉预设** (`ProviderPresets.kt`, `ProviderDetailScreen.kt`, `BrandIcon.kt`)：新建服务商新增带真实品牌 Logo 与分组的 MD3 `ExposedDropdownMenuBox` 快速预设（覆盖 OpenRouter / NanoGPT / Google AI Studio / OpenAI / xAI / Mistral / Perplexity / Cohere / Anthropic 兼容 / Venice AI / Chutes / Featherless / Groq / Cerebras / Together / Fireworks / DeepInfra / Nebius / Requesty / HF Router / GitHub Models / Ollama / LM Studio / 自定义，严格不含 NVIDIA 与国产厂商），选完一键回填名称、协议与 Base URL。
  2. **隔离的深度研究模式 + 免 Key 检索 + 单个远程研究 MCP** (`WebSearchModels.kt`, `WebSearchClient.kt`, `RemoteResearchMcpClient.kt`, `ResearchPipeline.kt`, `MessageModels.kt`, `ChatComponents.kt`, `ChatViewModel.kt`, `ChatScreen.kt`, `Composer.kt`, `HomeScreen.kt`, `SettingsSubScreens.kt`, `OnlyChatApp.kt`, `UiPrefs.kt`, `SettingsRegistry.kt`)：
     * 新增免 API Key 开箱即用的 **DuckDuckGo** 与 **Wikipedia** 检索后端，以及限定于只读研究场景的**单个远程 Streamable HTTP MCP 客户端**（默认支持 Exa 公共 MCP `https://mcp.exa.ai/mcp` 或自建远程搜索 MCP，纯 OkHttp JSON-RPC 2.0 + SSE，支持一键握手列出并挑选工具，绝不含本地工具/stdio）。
     * 实现 4 步封闭式 `ResearchPipeline`（规划拆解 → 并行检索 + 可选轻量网页正文提取 → 反思缺口补搜，2–5 轮硬上限，默认走辅助模型 → 主模型流式综合），持久化 `MessagePart.ResearchLog` 可折叠卡片且绝不把原始网页证据塞进后续轮次上下文；首页/抽屉提供「新建深度研究」快捷入口，聊天页支持独立模式标识与切换。
  3. **对话跨角色转移/复制与本对话提示词模块增删** (`Entities.kt`, `PromptAssembler.kt`, `SystemPromptDialog.kt`, `TransferConversationSheet.kt`, `ConversationDrawer.kt`, `ChatScreen.kt`, `ChatRepository.kt`, `OcbBackupModels.kt`, `OcbBackupExporter.kt`, `OcbBackupImporter.kt`, `SyncEngine.kt`)：
     * Room 升至 **v8**（`MIGRATION_7_8`），`conversations` 新增 `promptOverrideJson` 与 `isResearchMode` 并同步兼容 OCB v2 备份与远端同步。
     * 「本对话提示词与模块」支持临时禁用角色自带模块、快速挂载/移除额外模块、开关角色核心设定、追加本对话补充指令及实时合成预览。
     * 侧栏长按与聊天页右上角菜单均接入可搜索的 `TransferConversationSheet`，支持「移动到角色」与「复制到角色」（可选保留或清空原对话提示词覆写）。
  4. **请求检视器三模式升级** (`WireTraceFormatter.kt`, `WireInspectorSheet.kt`, `ApiPolicy.kt`, `LlmStreamingClient.kt`)：
     * 新增**「大白话解读」**（将模型后缀、路由/ZDR、思考参数、采样、缓存断点、安全阈值与上下文消息全部译成可读中文并可展开多行正文）、**「折叠树」**（`LazyColumn` 语义高亮 JSON 树，支持全折/核心/全展、真实换行阅读长字符串与单字段复制）与**「原始」**（默认开启自动换行，支持切单行横滑）。
     * 修复 `rawResponseTail` 多帧 `---` 拼接导致 JSON 解析失败的问题；持久化 `WireTrace` 前自动剥离内联 Base64 附件二进制数据防止 DB 膨胀。
  5. **彻底根治创建分支卡顿与 FTS5 全表扫描** (`OnlyChatDatabase.kt`, `SearchIndexManager.kt`, `ChatRepository.kt`, `ChatViewModel.kt`)：
     * `MIGRATION_7_8` 建 `fts_doc_map` B-tree 索引表并一次性线性回填，将所有 FTS5 删除/更新从 $O(M)$ 全表扫描优化为 $O(\log M)$ 按 `rowid` 毫秒级定位；为全新 UUID 新增免 `DELETE` 的 `indexNewBatch()`。
     * 分支与复制改为 `Dispatchers.IO` 单事务原子写入、跳过重复复制历史 `wireTraceJson`、防重入锁保护，并先秒切至新对话再在 `appScope` 后台异步追加 FTS5 索引。
* **验证结果**：
  * `versionCode = 130` / `versionName = "1.3.0"`，数据库 `version = 8`（已生成 `app/schemas/.../8.json`）。
  * **79/79 单元测试全部通过**（含新增 `V130FeaturesTest` 5 项端到端测试）；`lintVitalRelease` + R8 Release 构建绿灯。
  * 导出正式签名包 `releases/OnlyChat-v1.3.0-release.apk`（14 MB，SHA-256 `77432edd47886598b80d13d44e84b6432b2f3adde7a6af4b96c3bab564c724ab`）。
* **下一步**：待用户安装测试 `v1.3.0`；如需推送 GitHub 并发布 `v1.3.0` Release 请告知。

### 2026-12-26 — Session #25 (`v1.4.0`：时间轴自动定位、Google 检索后端、标题 MD 清洗渲染、全屏请求检视器、流式防乱跳与模型图标旋转动效、QuietFlow 风格关于与开源许可页)
* **完成内容**：
  1. **右侧时间轴自动定位当前轮次与高亮标识** (`TimelineSheet.kt`, `ChatViewModel.kt`, `ChatScreen.kt`)：
     * `TimelineEntry` 新增 `assistantNodeId`，保证在长 AI 回复中间打开时间轴也能准确匹配当前轮次。
     * 打开 `RightTimelineOverlay` 自动 `scrollToItem` 定位到当前对话视口所在轮次，高亮显示左侧主题色条 + 边框 + 「当前位置」徽章，顶栏新增「定位当前」按钮。
  2. **研究模式收口与真实 Google 检索后端** (`HomeScreen.kt`, `WebSearchModels.kt`, `WebSearchClient.kt`, `UiPrefs.kt`, `ChatViewModel.kt`, `SettingsSubScreens.kt`)：
     * 移除首页「新建深度研究」横条，保持首页克制纯粹。
     * 新增 3 条零验证码 Google 检索通道：**Google 搜索 (AI Studio Grounding)**（自动复用已配置的 Google AI Studio 密钥，走官方 Gemini `google_search` 工具获取真实 `groundingChunks` 与来源，可喂给任意主模型）、**Google CSE 官方 JSON API**（API Key + `cx`）与 **Serper.dev (Google SERP)**；DuckDuckGo 降为备选并标明代理 IP 限流提示。
  3. **标题 Markdown 渲染与残余符号剥离规则** (`TitleMarkdownFormatter.kt`, `MarkdownParser.kt`, `ChatViewModel.kt`, `HomeScreen.kt`, `ConversationDrawer.kt`, `SearchScreen.kt`, `TransferConversationSheet.kt`)：
     * 新增 `TitleMarkdownFormatter` 与 `FormattedTitleText`：对话标题自动渲染合法行内格式（`**加粗**`、`*斜体*`、`` `代码` ``、`~~删除线~~`），剥离块级前缀（`#`/`>`/`- `）、未闭合残余标记、链接 URL 与原始 HTML 标签；同步加固自动标题生成清洗逻辑。
     * `MarkdownParser` 新增 `normalizeHeadings`（修复 `##标题`/`###**重点**`/7+`#` 漏出原始 `#`）与 `cleanHeadingSpans`（保留标题内合法行内渲染，剥离残余未闭合符号与原始标签）。
  4. **全屏请求检视器重写** (`WireInspectorSheet.kt`)：
     * 抛弃底部抽屉 `ModalBottomSheet` 与无用的顶部 `DragHandle`（拉杆），改为全屏 `Dialog`，消除手势冲突。
     * 顶部改用紧凑单行状态条 + 可折叠「URL 与图表」概览卡 + 单行模式/操作栏，并新增页内关键词筛选，把 75%+ 屏幕空间还给内容阅读区。
  5. **根治流式输出打断后乱跳 + 独立流式吐字方式与指示器小皮肤 + 输出完回顶模式** (`ChatScreen.kt`, `ChatComponents.kt`, `ChatViewModel.kt`, `UiPrefs.kt`, `SettingsSubScreens.kt`, `OnlyChatApp.kt`, `SettingsRegistry.kt`)：
     * 引入 `PointerEventPass.Initial` 触碰感知 + 单调递增 `userInterruptGen` 版本号防竞态，移除误触发的 `!canGoForward` 自动重新吸底逻辑，所有 `jumpToNode`/`jumpTop` 强制解除吸底；仅在用户明确向下滑到底部、点回底 FAB 或发送新消息时重新吸底。
     * 将 **「正文流式吐字方式」**（`平滑打字机` / `柔光渐显` / `即时直出`）与 **「思考与流式指示器小皮肤」**（`模型图标旋转` / `品牌星芒呼吸` / `极简轨道光环` / `三点律动波浪` / `终端极客光标` / `关闭`）彻底解耦；`StreamingLiveFrontierRow` 将选中皮肤实时渲染在流式输出最前沿（思考卡片与回复头部同步生效），设置页改用 2 列带实时动画预览的大选项卡与全宽大卡片。
     * 深度研究模式顶部横幅改为轻量居中悬浮胶囊（带一键「配置」与退出按钮），并修复 `ChatContextSettingsScreen` 的 `focusKey` 自动滚动定位。
     * 新增 3 档「输出完成后滚动」（`停留在底部` / `自动回到回复顶端` / `不做额外滚动`），手动上滑打断时绝不强行打扰。
  6. **复刻 QuietFlow 风格「关于与开源许可」页** (`AboutLicenseScreen.kt`, `ic_gnu_head.xml`, `SettingsSubScreens.kt`)：
     * 完整复用漫流（QuietFlow）的陀螺仪响应彩虹渐变 Hero 卡片、官方 GNU 头像向量卡片（`GNU AGPL v3.0+` + `"help your neighbors！"` + 在线全文/本地条款弹窗）、以及按优先级排列的维护与联系入口（源码仓库 / Issues / Matrix / Discord / 邮箱 / 博客）。
     * 新增完整的「开源技术栈与第三方许可声明」交互列表，逐项列出 OnlyChat 全部真实依赖库与可选字体协议、版本号、维护方与项目主页。
* **验证结果**：
  * `versionCode = 140` / `versionName = "1.4.0"`，数据库 `version = 8`。
  * **83/83 单元测试全部通过**（含新增 `V140FeaturesTest` 4 项测试）；`lintVitalRelease` + R8 Release 构建绿灯。
  * 导出正式签名包 `releases/OnlyChat-v1.4.0-release.apk`（14 MB，SHA-256 `b1b46718632a47eaed5f8d45e14b30ef24fc6603c31bab09dd8608b38463872d`），已通过 ADB 覆盖安装到真机 `A059` 并推送发布 GitHub Release `v1.4.0`。
* **下一步**：待用户长期日常使用与反馈。

---

## 2026-12-30 — v1.5.0：Material 3 Expressive 1.5.0 正式版升级、可变中文字体引擎与滚动锚点状态机重写

* **完成内容**：
  1. **工具链与 Material 3 Expressive 1.5.0 稳定版升级** (`gradle/libs.versions.toml`, `gradle-wrapper.properties`, `build.gradle.kts`, `app/build.gradle.kts`, `ProviderDetailScreen.kt`)：
     * 安装 Android SDK `platforms;android-37.0` 与 `build-tools;37.0.0`，升级至 AGP `9.1.1`（内置 Kotlin）、Gradle `9.5.1`、Kotlin `2.3.21`、KSP `2.3.16`、Compose BOM `2026.12.00`（`material3 = 1.5.0`）。
     * 修复 `ProviderDetailScreen.kt` 适配 `material3:1.5.0` 的 `ExposedDropdownMenu` 扩展函数导入。
  2. **M3E 主题、物理弹簧动效、双轨 CJK 排版与可变字体引擎** (`Theme.kt`, `Type.kt`, `FontManager.kt`)：
     * `OnlyChatTheme` 切换为 `MaterialExpressiveTheme(motionScheme = MotionScheme.expressive())`，为全部 5 套内置配色补齐 `tertiary` / `tertiaryContainer` 角色提升视觉层次。
     * `buildOnlyChatTypography()` 完整填充 15 级基线样式 + 15 级 `*Emphasized` 强调轨，继续锁定 `zh-CN`、`LineBreak.Paragraph` 与 `chws, halt` 标点挤压。
     * `FontManager` 新增可变字体 `FontVariation.Settings(wght)` 支持，上线 **思源黑体 SC 可变版 (`NotoSansSC-VF.ttf`，约 18 MB，SIL OFL-1.1)**；为更纱黑体 UI / Mono 套装增加 `SemiBold` 三档字重解包；字体选择框新增「可变字体 VF」徽章与波浪下载进度条。
  3. **高频组件 M3E 形变升级** (`UiPrefs.kt`, `ChatComponents.kt`, `SettingsGroup.kt`, `ModelPickerSheet.kt`, `Composer.kt`, `HomeScreen.kt`, `AboutLicenseScreen.kt`)：
     * 新增流式/思考皮肤 `StreamingIndicatorSkin.M3E_MORPH`（`LoadingIndicator` / `ContainedLoadingIndicator` 多边形形变）。
     * 深度研究检索中卡片、上下文压缩中卡片与字体下载进度升级为 `LinearWavyProgressIndicator` 波浪进度条。
     * `SegmentedChoice` 与模型选择器「全部 / 已收藏」筛选栏升级为 `ButtonGroupDefaults` 连接式形变 `ToggleButton`；发送/停止按钮增加 `fastSpatialSpec` 圆形⇄圆角矩形平滑形变；首页应用 `*Emphasized` 排版层级与按压缩放反馈；同步更新「关于与开源许可」依赖版本声明。
  4. **从根上重写流式滚动锚点状态机** (`ChatScrollAnchorController.kt`, `ChatScreen.kt`, `ChatViewModel.kt`, `SettingsSubScreens.kt`, `V150ScrollAndM3ETest.kt`)：
     * 抽离零 Compose 依赖的纯 Kotlin 状态机 `ChatScrollAnchorController`，强制锁死 7 项不变量：关闭自动跟随时发送与流式吐字绝不自动下拉、首轮建库不触发二次滚底、手指上滑立即锁定本轮且微小回弹（`< 48px`）绝不误判重新吸底、用户打断后连「回到回复顶端」也绝不抢屏。
     * `ChatViewModel` 新增 `finalizeStreamingMarkdownIntoCache()`，流式结束时复用已冻结段落实例，消除 `isStreaming` 翻转导致的块索引/高度跳变。
     * 将设置页分散的「流式输出自动跟随」与「输出完成后滚动行为」合并置顶到同一分组。
* **验证结果**：
  * `versionCode = 150` / `versionName = "1.5.0"`，数据库 `version = 8`。
  * **91/91 单元测试全部通过**（含新增 `V150ScrollAndM3ETest` 8 项测试）；`lintVitalRelease` + R8 混淆压缩 + 正式签名构建成功。
  * 导出正式签名包 `releases/OnlyChat-v1.5.0-release.apk`（14 MB，SHA-256 `be1016c0166d37a7067f98c0fe203840b31b1ca3230eae3216a40bf706dad5e8`）。
  * 当前未检测到已连接的 ADB 设备（未推送手机，待插线后可直接 `adb install -r`）；暂未推送 GitHub。
* **下一步**：插线安装真机实测 M3E `1.5.0` 视觉动效、思源黑体 SC 可变版与流式滚动控制，确认满意后再发布 GitHub Release `v1.5.0`。

---

## 2026-12-30 — v1.6.0：Material 3 Expressive 全量深化（HCT 2025 八风格色彩引擎、语义化 35 几何形状、全屏字体工作台与高阶 M3E 组件）

* **完成内容**：
  1. **M3E 2025 HCT 色彩引擎与高度自由定制** (`M3EColorEngine.kt`, `Theme.kt`, `UiPrefs.kt`, `MainActivity.kt`, `OnlyChatApp.kt`, `SettingsSubScreens.kt`)：
     * 引入纯 Kotlin 开源 `com.materialkolor:material-color-utilities:6.1.0` 与 `androidx.palette:palette-ktx:1.1.0`（100% FOSS），按 Google Material Color Utilities `SPEC_2025` 生成全部 48 槽位 M3 色彩角色（含 `primaryFixed` / `secondaryFixed` / `tertiaryFixed`）。
     * 开放 **8 种 M3E 配色算法**（`M3E 表现力` / `活力高饱和` / `水果沙拉` / `彩虹流转` / `高保真还原` / `经典柔和` / `克制中性` / `极简黑白灰`）、**3 档 WCAG 对比度**（标准 / 较高 / 极高）、**动态壁纸种子色再合成**（动态壁纸也能套用 `Expressive`/`Vibrant` 摆脱灰淡）、**12 款精选表现力种子色 + 自定义 `#RRGGBB` Hex**，以及可选的 **「角色专属动态主题色」**（进入聊天时按当前角色头像自动提取氛围色）。
  2. **语义化 35 几何形状与形变系统（提升可读性与扫描辨识度）** (`M3EShapes.kt`, `RoleAvatar.kt`, `HomeScreen.kt`, `SettingsScreen.kt`, `UsageStatsScreen.kt`, `AssistantDetailScreen.kt`)：
     * 封装 15 款精选官方 `MaterialShapes`（`Circle` / `Cookie9Sided` / `Clover4Leaf` / `SoftBurst` / `Arch` / `Cookie6Sided` / `Gem` / `Sunny` / `Slanted` / `Clover8Leaf` / `Pill` / `Square` / `Heart` / `Ghostish` / `Flower`）、`MorphPolygonShape` + `rememberAnimatedMorphShape` 实时多边形形变、以及 `SemanticIconMedallion`。
     * 开放 **默认角色头像几何轮廓**、**逐角色独立头像形状覆盖**（零数据库迁移，存于 `UiPrefs`）、**界面圆角风格**（灵动饱满 / 均衡标准 / 利落紧凑）与 **M3E 物理弹簧动效开关**。
     * 为 **首页**（Hero 徽标按下 `SoftBurst ↔ Cookie9Sided` 形变、1×2 主角头像按压形变、2×2 快捷入口 4 种语义几何底座 + 4 色容器）、**设置主页**（9 大类目各自配语义几何徽章）、**使用统计页**（`ContainedLoadingIndicator` 加载器 + 2×2 几何 KPI 卡片 + `LinearWavyProgressIndicator` 排行进度条）建立统一视觉辨识体系。
  3. **重做全屏「字体与排版工作台」** (`FontStudioSheet.kt`, `SettingsSubScreens.kt`)：
     * 彻底移除过时的 `AlertDialog` 字体单选框，改为全屏 M3E 工作台：顶部带**中文大标题 + 盘古之白段落 + 代码连字实时预览卡**、连接式 `ToggleButton` 切换正文/代码轨、几何字样卡片（`"变"` / `"永"` / `"<>"`）、能力标签（`可变字体 VF` / `多档真字重` / `标点挤压` / `代码连字`）、`LinearWavyProgressIndicator` 下载条、本地缓存清理与一键导入本地字体。
  4. **高阶 M3E 1.5.0 原生交互组件** (`AssistantsScreen.kt`, `ConversationDrawer.kt`, `ChatComponents.kt`, `WireInspectorSheet.kt`, `AboutLicenseScreen.kt`)：
     * **角色与提示词页**：升级为 M3E **`FloatingActionButtonMenu`**（`ToggleFloatingActionButton` 旋转展开：新建空白角色 / 导入酒馆角色卡 / 新建提示词模块）。
     * **侧边栏新建入口**：升级为 M3E **`SplitButtonLayout`**（左端一键新对话，右端展开新建深度研究对话）。
     * **消息收藏按钮**：增加 `Circle ↔ SoftBurst` 弹簧微形变与缩放反馈。
     * **请求检视器**：底部增加 M3E 鲜明悬浮 **`HorizontalFloatingToolbar`**（大白话 / 树状 / 原始 + 一键复制）。
* **验证结果**：
  * `versionCode = 160` / `versionName = "1.6.0"`，数据库 `version = 8`。
  * **97/97 单元测试全部通过**（含 `V160M3EColorAndShapesTest` 6 项测试覆盖全部 8×3×3 色彩组合、`StatsTimeRange` 区间计算、crDroid 图标风格与重组后设置注册表）；`lintVitalRelease` + R8 混淆压缩 + 正式签名构建成功。
  * **v1.6.0 二轮体验深化打磨**（同日完成）：
    1. **请求检视器整体重做** (`WireInspectorSheet.kt`)：彻底移除顶部重复模式栏与重复复制按钮、修复「全展」裁切；改为紧凑 Hero 状态/图表概览卡 + M3E 连接式 `ToggleButton` 目标切换（请求/响应/请求头）+ 按需对称子控制栏 + 底部单一悬浮 `HorizontalFloatingToolbar` + JSON 树缩进引导线。
    2. **首页 4 等宽正方形几何快捷入口 + 长按换形** (`HomeScreen.kt`, `UiPrefs.kt`, `OnlyChatApp.kt`)：将 2×2 扁框改为单行 4 列 1:1 等宽 M3E 几何形状（`aspectRatio(1f)`，无外框），按压弹簧形变，长按弹出 15 形状选择器（含随机换一个）并持久化；首页近期对话改为无描边 Android 16 分组层次。
    3. **crDroid 风格设置图标自定义 + 设置架构重组** (`M3EShapes.kt`, `SettingsScreen.kt`, `SettingsSubScreens.kt`, `SettingsRegistry.kt`, `OnlyChatApp.kt`)：新增 5 种设置图标风格（默认「统一柔和胶囊」+ 自选统一几何轮廓，含实时 4 图标预览）；拆分臃肿的「外观与排版」为「主题与色彩」+「形状、图标与排版」，独立拆出「联网与深度研究」（修复条数/轮数按钮换行），将仅 2 项的「信息与调试显示」并入「对话、流式与显示」，并将流式指示器皮肤修复为完美 2×3 对称网格 + 总开关，双轨字体入口合并为单张工作台卡片。
    4. **使用统计时间区间筛选** (`UsageStatsLoader.kt`, `UsageStatsScreen.kt`)：新增 `今天` / `近7天` / `近30天` / `全部` 连接式切换 + `自定义日期区间`（M3 `DateRangePicker`），全部 KPI、自适应趋势图（今日 4 小时分段 / 7 日逐日 / 长周期分桶）、模型排行与角色排行均按所选区间实时计算。
    5. **消灭尖角方框选单 & 重塑聊天发送栏** (`OnlyChatMenus.kt`, `ConversationDrawer.kt`, `ChatScreen.kt`, `CompactionSheet.kt`, `Composer.kt`)：侧边栏 `SplitButtonLayout` 下的尖角下拉改为平滑内联弹簧展开双卡片；全局 `DropdownMenu` 统一升级为 `22.dp` 圆角悬浮 `OnlyChatDropdownMenu`；底部发送栏改为无僵硬边框雕塑胶囊，发送按钮随输入/按压/流式呈现 `Circle ↔ Clover4 ↔ SoftBurst / Sunny` 几何形变，底栏集成模型徽章、旋转 `+`、直达联网/研究状态胶囊与情绪着色的思考深度胶囊。
  * **v1.6.0 三轮收尾打磨**（同日完成）：
    1. **首页长按直换形状 + 设置内完整自定义快捷入口** (`HomeScreen.kt`, `HomeShortcutsEditorSheet.kt`, `UiPrefs.kt`, `SettingsSubScreens.kt`, `SettingsRegistry.kt`, `OnlyChatApp.kt`)：移除「长按更换形状」提示文字，长按首页快捷入口直接震动并弹簧循环切换下一个几何轮廓（不弹菜单）；在「设置 → 形状、图标与排版 → 首页快捷入口」提供完整编辑器，支持从 10 项入口池中自由增删排序（1~8 项）、切换 `每行 4 列 / 每行 2 列（大块）/ 每行 3 列` 布局并逐项指定形状。
    2. **全应用文案去 AI 味精简** (`AboutLicenseScreen.kt`, `SettingsSubScreens.kt`, `SettingsScreen.kt`, `M3EColorEngine.kt`, `M3EShapes.kt`, `UiPrefs.kt`, `FontManager.kt`, `FontStudioSheet.kt`, `HomeScreen.kt`)：关于页精简为「Help your neighbors · 100% 自由开源软件」，删去冗余的仓库依赖自证与营销式副标题，砍掉全设置页大量画蛇添足的括号说教与自明开关的废话副标题。
    3. **升级 4 步初次使用引导** (`FontOnboardingScreen.kt`, `FontStudioSheet.kt`, `OnlyChatApp.kt`)：改为可随时跳过的 4 步流程（欢迎 → 完整中立服务商选单与旧记录导入 → 自由软件 Stallman 中西文混排/等宽易混字示范 + 思源可变 VF 与更纱套装区别说明 → 主题与配色实时点选）。
    4. **请求检视器顶部常驻缓存圆环** (`WireInspectorSheet.kt`)：顶部状态卡直接展示缓存命中/写入环形图（含百分比、输入/输出、首字/总耗时与 tok/s），无需展开即可一眼看清缓存命中情况。
  * 导出正式签名包 `releases/OnlyChat-v1.6.0-release.apk`（14 MB，SHA-256 `2685b4d7c7e176f2889b59cc91140aed3e797405d4173501dbd9b27f27c38505`），已通过 ADB 覆盖安装至真机 `A059`（`dev.onlychat.app`）且 `logcat` 零崩溃，并提交推送发布 GitHub Release `v1.6.0`。
* **下一步**：撰写说明文档或根据日常使用继续迭代。
