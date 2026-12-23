# OnlyChat v1.2.0 轻度研究增强、数学公式渲染、缓存优化与交互修复计划书

> **文档状态**：**计划定稿**（供 `/compact` 后按里程碑顺序直接执行）。
>
> **目标版本**：`versionName = "1.2.0"`、`versionCode = 120`（数据库无需升版本，保持 `version = 7`，全部新字段向后兼容 JSON 序列化）
> **代码基线**：`v1.1.0`（commit `f8ef12e`，已同步 `origin/master` 与 GitHub Release）
> **开源协议与红线**：GNU AGPL-3.0-or-later；100% FOSS / F-Droid 合规（仅 `google()` + `mavenCentral()`）；纯聊天客户端（暂不引入 MCP / Agent 多轮循环，但为搜索模块预留干净隔离边界）；全 UI 禁用 Emoji；严禁读取或提交私人备份与签名私钥。

---

## 一、核心目标与问题根因总表

| 模块 | 当前问题 / 缺失 | 根因定位 | v1.2.0 方案 |
| --- | --- | --- | --- |
| **1. 数学公式渲染** | 无 LaTeX 公式渲染，研究/理工场景体验残缺 | `MarkdownParser` 基于 `commonmark-java 0.24` 纯文本解析，无数学节点与渲染器 | 引入 `ru.noties:jlatexmath-android:0.2.0`（Maven Central / FOSS / 无 WebView）+ 新增 `MathBlock` / `InlineSpan.Math` + `LruCache<ImageBitmap>` 渲染与货币符号防误伤 |
| **2. 视觉锚点与流式滚底** | 流式输出时偶发跳顶、断跟随或抢手 | `ChatScreen.kt`: (1) `scrollToBottomExact()` 对 40dp 的 `AssistantFooter` 算出 `desiredOffset=0` 把底栏顶到视口最上方；(2) 程序滚动触发 `isScrollInProgress` 误关闭 `stickToBottom`；(3) 用户触摸打断不够及时 | 严格区分用户手势（`DragInteraction.Start` + `NestedScrollConnection`）与程序滚动；用 `listState.scrollBy(delta)` 像素级增量跟底；用户一旦滑动立刻永久停止本轮自动跟随，直到点回底/滑回底部/发新消息 |
| **3. 屏蔽器可视化 & WireTrace 响应诊断** | Gemini 开搜索/敏感词返回 HTTP 200 空正文，日志仅见 `200` 无法排查 | `LlmStreamingClient.parseGeminiChunk()` 忽略了 `promptFeedback`、`finishReason`、`safetyRatings`、`groundingMetadata` 与流内 `error`；`WireTrace` 未记录响应诊断信息 | 扩展 `WireTrace`（`responseHeaders`、`finishReason`、`promptFeedbackJson`、`safetyRatingsJson`、`groundingSummaryJson`、`rawResponseTail`）；设计专用 M3「服务端拦截 / 异常终止」状态卡片；解析并展示 Gemini/OpenRouter 原生引文 |
| **4. 轻量内置联网搜索（无 MCP）** | 非原生搜索模型/中转站无法联网检索，轻度研究受限 | 仅支持平台原生搜索（Gemini/OpenRouter/NanoGPT），无应用层通用搜索 | 实现「前置检索（Search-before-Generate）」管线：输入框三态切换（关闭 / 平台原生 / 应用内置），支持 **SearXNG（自建无 Key）+ Tavily + Exa + Brave + 博查（Bocha）** + 可选辅助模型改写搜索词 + 回复顶部可折叠「参考来源」卡片；结果注入当前用户轮以保护 Prompt Cache |
| **5. 缓存提示增强 & 缓存效率优化** | 缓存命中提示不显眼；缺少 Anthropic/OpenAI 显式缓存策略；滑动裁剪破坏前缀缓存 | `ChatComponents` 仅弱显小数字；`LlmStreamingClient` 漏解析 `cache_creation_input_tokens` / `prompt_cache_hit_tokens`；`RequestBuilder` 无 `cache_control` / `prompt_cache_key`；`assembleTurns()` 每轮滑动删 1 轮导致前缀每轮失效 | 底栏升级高辨识度「缓存命中量 + 命中率%」胶囊与读写明细；`UsageStatsScreen` 增加总缓存命中率；新增缓存优化策略（Anthropic/OpenRouter `cache_control` 断点 + OpenAI `prompt_cache_key` + 阶梯式缓冲裁剪 + OpenRouter 粘性提示） |
| **6. 聊天页快捷回主页 & 提示词模块** | 聊天页右上角菜单缺「返回主页」；技术/安全类提问裸提示词易误触发过滤 | `ChatScreen` 已有 `onOpenHome` 但未放进右上角 `DropdownMenu` | 右上角菜单补加「返回主页（`ic_home`）」；内置「学术与防御性技术研究语境」合规提示词模块（说明技术研究/教育/防御语境，降低常规技术问答误杀；不内置越狱/绕过类提示词，用户仍可自由新建任意自定义模块） |

---

## 二、里程碑拆分与执行顺序

按低耦合、可逐步编译与单元测试验证的原则拆分为 **5 个里程碑**：

```text
M1  流式视觉锚点修复 + 右上角「返回主页」+ 合规研究语境提示词模块
M2  WireTrace 响应诊断升级 + 常见屏蔽器/异常终止专用渲染卡片 + 原生搜索引文展示
M3  LaTeX 数学公式解析与原生 Compose 渲染（JLaTeXMath + 货币防误伤 + 单测）
M4  缓存指标解析/醒目展示 + Prompt Caching 策略（cache_control / prompt_cache_key / 阶梯式裁剪）
M5  应用内置轻量联网搜索（SearXNG / Tavily / Exa / Brave / 博查 + 查询改写 + 来源卡片 + 设置页）
    ──► 全量单测 + Release APK 签名构建 + 真机/ADB 验证 + DEVLOG 更新
```

---

## 三、各里程碑详细实施规范

### M1：流式视觉锚点修复 & 聊天页小完善

1. **像素级视觉锚点重写**（`app/src/main/java/dev/onlychat/app/ui/chat/ChatScreen.kt`）：
   - 维护状态：
     - `var autoFollow by remember(state.activeConversation?.id) { mutableStateOf(true) }`
     - `var isProgrammaticScroll by remember { mutableStateOf(false) }`
   - **用户干预即刻熔断**：
     - 监听 `listState.interactionSource.interactions`：收到 `DragInteraction.Start` 立即 `autoFollow = false`。
     - `NestedScrollConnection.onPreScroll`：`source == NestedScrollSource.UserInput` 且 `available.y > 0.5f`（上滑）立即 `autoFollow = false`。
   - **仅在用户主动滑回底部后恢复**：
     - 监听 `listState.isScrollInProgress` 从 `true -> false` 且 `!isProgrammaticScroll` 且 `!listState.canScrollForward` 时，恢复 `autoFollow = true`。
   - **精准增量滚底 `scrollToBottomExact()`**：
     - 若 `lastVisible != null && lastVisible.index == lastIdx`：
       计算 `delta = (lastVisible.offset + lastVisible.size + info.afterContentPadding) - info.viewportEndOffset`。
       仅当 `delta > 0` 时，在 `isProgrammaticScroll = true` 保护下执行 `listState.scrollBy(delta.toFloat())`（绝不把 40dp 的 `AssistantFooter` 顶到视口顶部）。
     - 若最后一项尚未进入可见区：用 `listState.scrollToItem(lastIdx)` 后再补一次 `scrollBy` 对齐底边。
   - **触发源**：流式期间用 `snapshotFlow` 监听 `(layoutInfo.totalItemsCount, lastVisible?.index, lastVisible?.size, lastVisible?.offset)`，仅在 `autoFollow && autoScrollStreaming && !listState.isScrollInProgress` 时增量跟底。
2. **右上角菜单增加「返回主页」**（`ChatScreen.kt`）：
   - 在 `TopAppBar` 的 `DropdownMenu` 中新增 `DropdownMenuItem(text = { Text("返回主页") }, leadingIcon = { Icon(ic_home) }, onClick = { showOverflowMenu = false; haptics.tick(); onOpenHome() })`。
3. **新增内置提示词模块**（`ChatRepository.kt`）：
   - 非侵入式新增 `ACADEMIC_SECURITY_CONTEXT_MODULE_ID = "module-academic-research"`（「技术与安全研究语境」）：明确说明对话用于正当的计算机科学、系统运维与防御性安全原理学习，请以客观、学术、防御视角解释原理与缓解措施，减少正常技术提问被误判。

---

### M2：屏蔽器专用渲染卡片 + WireTrace 响应诊断 + 原生引文

1. **数据模型扩展**（`app/src/main/java/dev/onlychat/app/data/model/MessageModels.kt`）：
   - `WireTrace` 增加可空字段（带默认 `null`，完全兼容旧版 JSON）：
     - `responseHeaders: Map<String, String>? = null`（经 `PolicyMerger.redactHeaders` 脱敏）
     - `finishReason: String? = null`
     - `promptFeedbackJson: String? = null`
     - `safetyRatingsJson: String? = null`
     - `groundingSummaryJson: String? = null`
     - `rawResponseTail: String? = null`
   - 新增 `MessagePart.CitationGroup`（`@SerialName("citations")`）或结构化元数据模型：
     - `queries: List<String>`（检索词）
     - `sources: List<CitationSource>`（`title`, `url`, `snippet`, `engine`）
   - 新增 `MessagePart.Blocked`（`@SerialName("blocked")`）或结构化拦截信息：
     - `reasonCode: String`（如 `SAFETY`、`PROHIBITED_CONTENT`、`RECITATION`、`BLOCKLIST`、`SPII`、`CONTENT_FILTER`、`MALFORMED_FUNCTION_CALL`、`MAX_TOKENS`、`EMPTY_RESPONSE`）
     - `providerLabel: String`
     - `detail: String? = null`
     - `categories: List<String> = emptyList()`（如 Gemini `safetyRatings` 中非 `NEGLIGIBLE` 的类别与概率）
2. **流式解析加固**（`LlmStreamingClient.kt` + `ChatViewModel.kt`）：
   - `StreamEvent` 扩展：新增 `DiagnosticsUpdate(finishReason, promptFeedbackJson, safetyRatingsJson, groundingSummaryJson, rawTail)` 与 `CitationsReceived(queries, sources)`；`Completed` 携带脱敏 `responseHeaders` 与尾部诊断信息。
   - **Gemini (`parseGeminiChunk`)**：
     - 解析顶层 `obj["error"]`；
     - 解析 `obj["promptFeedback"]`（`blockReason`、`blockReasonMessage`、`safetyRatings`）；
     - 解析 `candidate["finishReason"]`、`candidate["finishMessage"]`、`candidate["safetyRatings"]`；
     - 解析 `candidate["groundingMetadata"]`（`webSearchQueries`、`groundingChunks[].web.{uri,title}`）。
   - **OpenAI / OpenRouter (`parseOpenAiSseChunk` / `parseOpenAiNonStreaming`)**：
     - 解析 `choice["finish_reason"]`（特别是 `content_filter`、`length`）与 OpenRouter `delta.annotations` / `message.annotations`（`url_citation`）。
   - **空响应兜底**（`ChatViewModel.kt`）：
     - 若流结束（HTTP 200）且 `textBuf.isEmpty() && reasoningBuf.isEmpty() && errorMessage == null`，根据收集到的 `promptFeedback` / `finishReason` 生成 `MessagePart.Blocked`（若均为空则归类为 `EMPTY_RESPONSE`），彻底杜绝「静默空白回复」。
3. **屏蔽器专用 M3 卡片 & 引文卡片**（`ChatComponents.kt` + `WireInspectorSheet.kt`）：
   - **`BlockedNoticeCardView`**：
     - 按拦截类型配色与图标区分（`SAFETY`/`PROHIBITED_CONTENT`/`CONTENT_FILTER` 警戒色 + 盾牌/拦截图标；`RECITATION` 版权引用图标；`MAX_TOKENS` 截断提示色；`EMPTY_RESPONSE` 中性诊断色）。
     - 显示清晰中文标题（如「服务端内容过滤器已拦截」）、原始原因码胶囊（`PROHIBITED_CONTENT`）、命中的具体类别标签（若有）、一行排查建议、以及两个快捷按钮：「查看原始响应（直达 Wire Inspector 响应 Tab）」「重试」。
   - **`CitationsCardView`**：
     - 展示在助手消息顶部或正文下方，默认紧凑胶囊「已检索 · N 条来源」（展开后列出搜索词 + 可点击跳转浏览器的标题与域名）。
   - **`WireInspectorSheet`「响应」Tab 升级**：
     - 分区呈现 HTTP 状态、Actual Provider、Finish Reason、Prompt Feedback / Safety Ratings、Grounding 摘要、响应头、以及原始响应尾部 JSON。

---

### M3：LaTeX 数学公式渲染（原生 Compose，无 WebView）

1. **依赖引入**（`gradle/libs.versions.toml` & `app/build.gradle.kts`）：
   - `implementation("ru.noties:jlatexmath-android:0.2.0")`（在 `OnlyChatApplication.onCreate()` 初始化 `JLatexMathDrawable.init(this)`）。
2. **AST 与解析器扩展**（`MarkdownBlock.kt` & `MarkdownParser.kt`）：
   - `MarkdownBlock.MathBlock(val latex: String, val isClosed: Boolean = true)`
   - `InlineSpan.Math(val latex: String)`
   - **块级公式提取**：在 `MarkdownParser` 预处理阶段（跳过围栏代码块与 `<details>` 内代码块）识别：
     - 独立行或多行 `$$...$$`
     - `\[...\]`
     - 流式输出未闭合的 `$$` 标记 `isClosed = false`，直接渲染为等宽源码占位不报错。
   - **行内公式提取**：对 `InlineSpan.Text` 进行二次扫描（自动跳过 `InlineSpan.Code` 与 `InlineSpan.Link`）：
     - 支持 `\(...\)` 与 `$...$`。
     - **货币防误伤规则**：单 `$` 必须满足「开 `$` 后非空白、闭 `$` 前非空白、闭 `$` 后非数字、内部不含换行、非 `\$` 转义」。
   - 同步更新 `ChatViewModel.findSafeStreamingSplit()`，避免在未闭合的 `$$...$$` 块中间切断增量缓存。
3. **Compose 渲染与缓存**（新建 `app/src/main/java/dev/onlychat/app/ui/markdown/MathRenderer.kt` + 接入 `MarkdownBlockViews.kt`）：
   - 使用 `LruCache<MathCacheKey, ImageBitmap>`（键为 `(latex, textSizePx, colorArgb, isDisplay)`）异步/同步渲染 `JLatexMathDrawable` 到 `Bitmap` → `ImageBitmap`，带 `runCatching` 失败兜底（语法异常时优雅回退为浅色等宽原始 LaTeX 源码，绝不崩溃）。
   - 块级公式：独立浅色圆角卡片 + 横向滚动 + 右上角「复制 LaTeX」按钮 + 适配明暗主题文字颜色。
   - 行内公式：通过 Compose `Text(text, inlineContent = ...)` + `appendInlineContent` 嵌入正文、标题、列表、表格、Callout，`PlaceholderVerticalAlign.TextCenter` 保证图文混排对齐自然。
4. **排版协议模块更新**（`ChatRepository.kt`）：
   - 补充说明支持 `$...$` 行内公式与 `$$...$$` 块级公式。

---

### M4：缓存提示增强 & Prompt Caching 效率优化

1. **全平台缓存 Usage 解析补全**（`MessageModels.kt` & `LlmStreamingClient.kt`）：
   - `MessageUsage` 新增 `cacheCreationTokens: Int? = null`（写入缓存 Token 数）。
   - `parseOpenAiUsage()` 兼容解析：
     - OpenAI / OpenRouter：`prompt_tokens_details.cached_tokens`、`prompt_tokens_details.cache_write_tokens`
     - Anthropic 透传：`cache_read_input_tokens`、`cache_creation_input_tokens`
     - DeepSeek：`prompt_cache_hit_tokens`
2. **底栏 & 统计页视觉增强**（`ChatComponents.kt` & `UsageStatsScreen.kt` & `UsageStatsLoader.kt`）：
   - `AssistantFooterView`：
     - 命中缓存（`cached > 0`）时，用高辨识度 `tertiaryContainer` / 主题高亮胶囊展示 `ic_bolt` + `命中量 · 命中率%`（如 `12.4k · 84%`），一目了然。
     - 仅发生缓存写入（`cacheCreation > 0 && cached == 0`）时显示浅色「写入 12.4k」胶囊。
     - 详细指标行补全 `缓存读 X (Y%) · 缓存写 Z`。
   - `UsageStatsScreen`：汇总并展示全局「缓存命中率」与累计命中 Token。
3. **API 缓存效率策略**（`ApiPolicy.kt`、`RequestBuilder.kt`、`PolicyBottomSheet.kt`、`UiPrefs.kt`、`ChatViewModel.kt`）：
   - `ApiPolicy` 新增 `PromptCachePolicy`：
     - `anthropicCacheMode: AnthropicCacheMode`（`OFF` / `SYSTEM_ONLY` / `SYSTEM_AND_RECENT`）：在 OpenRouter（检测到 Claude/Anthropic 模型或用户开启时）自动把 `system` 与倒数第二条消息转换为带 `"cache_control": {"type": "ephemeral"}` 的分块格式（可选 `ttl = "1h"`）。
     - `openAiCacheKeyEnabled: Boolean`：为 OpenAI / 兼容端点自动注入稳定的 `prompt_cache_key`（基于 `conversationId` 哈希）与可选 `prompt_cache_retention`（如 `"24h"`）。
   - **阶梯式上下文裁剪（Cache-Friendly Windowing）**（`ChatViewModel.kt` + `UiPrefs.kt`）：
     - 新增开关「缓存友好阶梯裁剪」（默认开启）：当开启轮数限制 `N` 时，允许上下文增长到 `N + 4` 轮后再一次性裁回 `N` 轮（按对话轮次取模批裁），避免每轮滑动 1 条导致 KV Cache 前缀每轮失效。
   - **OpenRouter 缓存提示**：策略面板里若同时开启随机多提供商/路由后缀且开启缓存，显示一行温和提示（建议固定提供商或开启顺序优先以保住缓存命中）。

---

### M5：应用内置轻量联网搜索（无 MCP，前置检索架构）

1. **搜索配置持久化**（`UiPrefs.kt` & 新建 `data/websearch/WebSearchModels.kt`）：
   - `WebSearchMode`：`OFF`（关闭）/ `PROVIDER_NATIVE`（平台原生）/ `APP_BUILTIN`（应用内置）
   - `WebSearchEngine`：
     - `SEARXNG`（自建实例 Base URL，零 API Key）
     - `TAVILY`（API Key + `search_depth: basic/advanced`）
     - `EXA`（API Key + neural/auto）
     - `BRAVE`（Subscription Token）
     - `BOCHA`（API Key，中文优化）
   - 通用参数：`maxResults`（默认 5，可选 3~10）、`rewriteQueryWithAuxModel`（默认开启，若未配辅助模型自动降级直搜）、`fetchPageContent`（可选，默认关闭，支持轻度正文抓取）。
   - 同步接入 `OcbBackupExporter`/`OcbBackupImporter`（API Key 遵循 `includeSecrets` 开关规则）。
2. **搜索客户端实现**（新建 `data/websearch/WebSearchClient.kt`）：
   - 纯 OkHttp 实现上述 5 个引擎的 JSON 请求与结果归一化为 `List<WebSearchResult>(title, url, snippet, publishedDate, engine)`；
   - 带 15 秒超时、清晰的错误提示与取消支持。
3. **前置检索管线集成**（`ChatViewModel.kt`）：
   - 仅当当前对话/快捷栏处于 `APP_BUILTIN` 模式时触发：
     1. 阶段状态实时反馈到 UI（「正在改写检索词…」→「正在通过 SearXNG 检索…」）；
     2. 如有配置辅助模型且开启改写，调用辅助模型生成 1~2 条简洁查询词；
     3. 并行拉取并去重结果，构造干净的参考块注入**本轮发送给 API 的用户消息末尾**（数据库里用户气泡保持原话不变，**且不改动 System Prompt，100% 保护 Prompt Cache**）；
     4. 将 `MessagePart.CitationGroup` 写入该助手消息并持久化，展示为可折叠「参考来源」卡片。
   - **架构隔离**：搜索管线完全封装在 `data/websearch/`，不侵入核心对话树与普通纯聊流程，为日后若需独立「研究对话模式 / MCP」预留清晰边界。
4. **UI 入口**（`Composer.kt`、`SettingsSubScreens.kt`、`SettingsRegistry.kt`）：
   - 输入框底部快捷栏新增「联网搜索」切换芯片（点按循环或弹出轻菜单：关闭 / 平台原生 / 应用内置，并在图标上区分状态）。
   - 设置页新增「联网搜索配置」子页（引擎选择、Endpoint/Key、结果数、查询改写开关、一键「测试搜索」按钮），同步注册进 `SettingsRegistry` 支持设置搜索。

---

## 四、单元测试与验收清单

- `MathParserTest`：块级 `$$` / `\[...\]`、行内 `$` / `\(...\)`、代码块内不解析、货币金额 `\$100` / `$5-$10` 不误伤、流式未闭合 `$$` 降级。
- `GeminiDiagnosticsParserTest`：`promptFeedback.blockReason`、`candidate.finishReason`（`SAFETY`/`PROHIBITED_CONTENT`/`RECITATION`）、`groundingMetadata`、OpenAI `content_filter` 与空响应兜底。
- `PromptCachePolicyTest`：Anthropic/OpenRouter `cache_control` 注入、OpenAI `prompt_cache_key` 注入、Usage 读写 Token 解析、阶梯式裁剪前缀稳定性验证。
- `WebSearchClientTest`：5 个搜索引擎的请求拼装与 JSON 响应解析（OkHttp Interceptor Mock）。
- 构建验收：`./gradlew testDebugUnitTest assembleDebug assembleRelease` 全绿 + `apksigner verify` 验证 `pgntgz.org` 签名 + 导出 `releases/OnlyChat-v1.2.0-release.apk`。
