# OnlyChat v1.0.0 大版本架构改造与执行计划

> **文档定位**：本文件记录 OnlyChat 从 `v0.15.0` 迈向 **`v1.0.0`** 的完整架构改造蓝图，涵盖**当前现状审计、核心问题根因、目标架构设计、分阶段实施步骤、风险防范与工程建议**。供上下文压缩（`/compact`）后无缝衔接执行。
>
> **目标版本**：`versionName = "1.0.0"`、`versionCode = 100`
> **代码基线**：`v0.15.0`（已同步至远端 `https://github.com/pgntgz/only-chat-android`）
> **开源协议与红线**：GNU AGPL-3.0-or-later；100% FOSS / F-Droid 合规；纯聊天客户端（不做 Agent / MCP / 沙盒 / 世界书）；全 UI 严禁使用 Emoji；严禁读取或提交私人备份压缩包。

---

## 一、现状审计（As-Is：v0.15.0 暴露的系统性短板）

经过 `v0.1.0` → `v0.15.0` 的快速功能迭代，OnlyChat 已经具备完整的 API 策略控制、多服务商、角色/模块、历史导入、流式保活与附件能力，但在「长期重度使用」下暴露出三大底层短板：

### 1. 数据库索引与检索现状
* **僵尸 FTS4 表**：`Entities.kt` 中定义了 `@Fts4(contentEntity = MessageVariantEntity::class)` 的 `message_variants_fts`，但**没有任何 DAO 查询使用它**；它既不能正确切分中文，又在写入时额外占用磁盘与 I/O。
* **实质在跑全表 `LIKE` 扫描**：当前搜索由 `SearchQueryParser.kt` 动态拼装 `@RawQuery`，对 `message_variants.plainText` 执行多词 `LIKE '%term%'`。`LIKE '%...%'` 无法命中 B-Tree 索引，面对一年以上积累的海量聊天记录存在明显的线性扫描开销。
* **检索能力残缺**：
  * 只能按 `updatedAt DESC` 粗暴排序，缺少 BM25 相关度排序；
  * 缺少“模糊回忆检索”（如记错个别字、长短语连写、跨消息分散关键词）；
  * 搜索结果仅能打开对话，无法直接定位并滚动到命中的那条历史消息。

### 2. 排版体系、字体与 Markdown 渲染现状
* **排版规则缺失**：`ui/theme/Type.kt` 几乎直接沿用 Material 3 默认西文 `Typography()`，缺少中文长文所需的行高（1.65×~1.72×）、段距、标题“上大下小”亲密性间距、`LocaleList("zh-CN")` 简体字形锁定与 `LineBreak.Paragraph` 避头尾规则。
* **伪粗体（Faux Bold）画质硬伤**：`FontManager.kt` 当前所有可下载字体均只拉取单个 `Regular` 字重，导致各级标题与 Markdown `**加粗**` 全靠 Android 算法硬描边合成伪粗体，中文黑体发虚粘连，整体显得廉价。
* **字体职责未分离**：界面/正文与代码块未做双轨解耦（代码块目前死绑系统 `FontFamily.Monospace`，而将等宽字体套到全局 UI 又会牺牲比例英文的可读性）。
* **Markdown 离完整 GFM + Callout 有明显差距**：
  * 缺 GFM **Autolink**、**表格列对齐（左/中/右）**、真正的**嵌套列表与块内嵌套**（目前嵌套列表被拍平为带 `•` 和换行的单段文本）、结构化矢量任务列表、`<details>` 折叠块；
  * 完全缺失 **Obsidian Callout**（`> [!note]` / `[!tip]` / `[!warning]` / `+/-` 折叠）；
  * 缺少告诉 LLM 客户端排版能力的预置提示词模块。

### 3. 设置页架构现状
* `SettingsScreen.kt` 已膨胀至 1400+ 行单页长列表，二十多个开关/滑块/选择器堆叠在一起，层级扁平、查找困难，且缺少设置项即时搜索。

---

## 二、目标架构设计（To-Be：v1.0.0 三大核心改造）

### 模块 A：原生 SQLite FTS5 检索引擎（防伪命中 + 分级模糊 + 零 `.so` 负担）

#### 1. 技术选型结论
* **采用方案**：`Room 2.7.x` + 官方 `androidx.sqlite:sqlite-bundled`（自带最新 SQLite 与原生 FTS5）+ 纯 Kotlin 规范化分词层。
* **为何不选 Rust Tantivy**：个人移动端聊天记录（数万至十余万条消息）远未触及 FTS5 上限；引入 Tantivy 会制造 SQLite ↔ Tantivy 双引擎同步一致性难题、显著增大 APK 体积并大幅提高 F-Droid 交叉编译维护成本。
* **为何不选 `wangfenjin/simple` (`.so`)**：用户对正文拼音搜无强需求；且 Android 系统内置 SQLite 禁用 `load_extension`，接入 `simple` 必须自维护整套 SQLite + NDK/CMake 编译链。

#### 2. 彻底绕开 Room FTS 注解坑
* **移除僵尸实体**：从 `@Database(entities = [...])` 中删除 `MessageVariantFtsEntity`。
* **无损迁移（`MIGRATION_5_6`）**：显式 `DROP TABLE IF EXISTS message_variants_fts`（同时清理 Room 生成的旧 FTS4 触发器，如存在）。
* **原生 SQL 独立 FTS5 虚表**：不给 FTS5 表挂 Room `@Entity`/`@Fts4` 注解，直接在 `MIGRATION_5_6` 与 `RoomDatabase.Callback.onCreate()` 中用标准 SQL 创建：
  ```sql
  CREATE VIRTUAL TABLE IF NOT EXISTS message_search_fts USING fts5(
      variantId UNINDEXED,
      nodeId UNINDEXED,
      conversationId UNINDEXED,
      assistantId UNINDEXED,
      titleTokens,
      contentTokens,
      tokenize = 'unicode61 remove_diacritics 2'
  );
  ```
* **事务同步与存量回填**：由 `SearchIndexManager` 统一在写入/更新/删除/导入事务中维护 `message_search_fts`；通过 `UiPrefs` 记录 `ftsIndexVersion`，老用户升级后在后台分批静默回填存量历史记录，并在设置页展示索引进度与“一键重建索引”入口。

#### 3. 根治“单字切分伪命中” + 三层模糊检索漏斗
* **规范化分词器（`CjkSearchNormalizer`）**：
  * NFKC 全半角统一 + 大小写折叠 + 内置轻量简繁映射表（如 `緩存` ↔ `缓存`）；
  * CJK 字符（汉字/假名）逐字以空格隔开，保留在 FTS5 倒排索引中的**精确位置偏移**；西文与数字保留完整词。
* **防伪命中编译（Phrase Query）**：
  * 空格分隔的每个中文多字关键词均编译为 **FTS5 邻接短语查询**：如用户输入 `中国 路由` → 编译为 `"中 国" "路 由"`。
  * FTS5 强制 `中` 与 `国` 紧邻（offset +1），**彻底消灭“中午…国际”类单字伪命中**；同时支持单字（`猫`）、双字（`"缓 存"`）、任意长词与英文前缀（`openr*`）。
* **三层检索漏斗 + BM25 排序**：
  1. **L1 · 同条消息精准多词命中**：所有关键词同时命中单条消息（不限顺序与间距），按 FTS5 `bm25()` + 邻近度排序。
  2. **L2 · 同对话跨消息交集命中**：各关键词分散在同一对话的不同轮次中，按 `conversationId` 求交集，捞出跨轮次讨论。
  3. **L3 · 重叠 2-gram 模糊兜底**：仅当 L1 + L2 命中过少（如 `< 5` 条）时自动触发；将 ≥3 字的中文词切为重叠 2-gram（如 `开放路由缓存` → `"开 放"`, `"放 路"`, `"路 由"`, `"由 缓"`, `"缓 存"`），按命中比例 + BM25 计分，并在 UI 中明确分区标为「模糊相关」。**最小模糊粒度锁死在 2-gram，绝不做无意义的裸单字 OR**。
* **直达历史消息**：点击搜索结果时携带目标 `nodeId`，进入 `ChatScreen` 后自动滚动并短时高亮该条消息。

---

### 模块 B：现代字体双轨体系、中文排版规范与 GFM + Obsidian Callout

#### 1. 排版规范前置（`docs/TYPOGRAPHY_SPEC.md`）
在改 UI 之前先固化规范文件，核心吸收 `chinese-copywriting-guidelines` 与 `赫蹏 (Heti)` 的移动端适用精华：
* **UI 文案规范**：全面审计 App 文案——中英/数字间空格、全角中文标点、专有名词规范大小写、禁用重复标点。
* **垂直韵律与亲密性**：正文行高 `1.65× ~ 1.72×`、明确段距与块间距；标题遵循**上大下小**（离上文远、离所辖正文近）；横屏/大屏限制最大阅读行宽 `680.dp`。不做水土不服的纸书 2em 段首缩进与竖排。
* **中文断行与 OpenType 特性**：
  * 全局启用 `LocaleList("zh-CN")`（锁定简体字形）与 `LineBreak.Paragraph`（中文避头尾）；
  * 启用 `fontFeatureSettings`：标点挤压（`chws, halt`，可开关）、等宽数字（`tnum`，用于用量栏/时间轴/表格）、代码连字（`calt, liga`，用于 `Sarasa Mono SC`，可开关）。
* **盘古之白（中西文自动视觉留白）**：
  * **默认开启**，在设置页提供独立开关；
  * **硬性约束**：仅作用于纯视觉渲染层（严格跳过代码块、行内代码、URL），**严禁篡改数据库原文，严禁污染长按复制出的文本**。

#### 2. 双轨真多字重字体体系 + 首次引导页
* **双轨解耦**：
  * **界面与正文轨** + **代码与指标轨** 独立管理，下载包均成对提供 **`Regular` + `SemiBold/Bold`** 真字重，彻底消灭伪粗体。
* **官方支持与一键下载清单**（SIL OFL / FOSS，存 `filesDir/custom_fonts`，不塞进 APK）：
  1. **更纱黑体推荐套装（Sarasa Gothic · 推荐）**：`Sarasa UI SC`（Regular + Bold）+ `Sarasa Mono SC`（Regular + Bold），支持一键切换「全等宽模式」。
  2. **思源系列（Source Han / Noto CJK）**：`思源黑体 SC`（Regular + Bold）+ `思源等宽黑体 SC`（Regular + Bold）。
  3. **文泉驿系列**：`文泉驿微米黑`、`文泉驿正黑`（轻量怀旧备选，明确标注其字重与 OpenType 特性支持范围）。
  4. **系统默认字体** / **导入本地字体（`.ttf` / `.otf` / `.ttc`）**。
* **首次启动（及设置页可重入）字体与排版引导页**：
  * 向用户说明 OnlyChat 的现代中文排版特性（真粗体、标点挤压、等宽代码对齐）在现代字体下的优势；
  * 内置实时排版样例预览卡片（含标题、加粗、连续全角标点、中英混排、代码片段）；
  * 提供更纱 / 思源 / 文泉驿的一键后台下载按钮，以及「继续使用系统字体」入口，不阻塞首次配置使用。

#### 3. Markdown 渲染器升级（完整 GFM + Obsidian Callout）+ 预置提示词模块
* **完整 GFM**：
  * 表格补齐左/中/右列对齐、合理列宽测量与横向滚动提示；
  * Autolink（自动识别裸 URL 与邮箱）；
  * 真嵌套列表与块级嵌套（列表内嵌子列表、代码块、引用块，保留层级缩进与悬挂对齐）；
  * 矢量图标任务列表（`- [ ]` / `- [x]`）；
  * `<details><summary>` 折叠块；
  * 加固 CJK 强调边界处理，代码块/行内代码联动等宽字体轨。
* **Obsidian Callout**：
  * 解析 `> [!type]`、自定义标题、`+` 默认展开 / `-` 默认折叠；
  * 完整覆盖 `note / abstract / info / todo / tip / success / question / warning / failure / danger / bug / example / quote`，映射到 MD3 语义 Tonal 容器色 + 左侧色条 + Material Symbols Rounded 矢量图标（零 emoji），自适应浅色/深色与全部阅读背景。
* **新增预置提示词模块 ——「OnlyChat 排版协议（GFM + Callout）」**：
  * 自动预置进提示词模块库（老用户升级无侵入补齐，不强行改动已有角色），用户可拖入任意角色；
  * 清晰告知模型客户端支持 GFM 与 Obsidian Callout（含折叠语法），引导其输出更清晰美观的结构化回复。

---

### 模块 C：设置页全面重构 + 设置项即时搜索

* **顶部常驻设置搜索栏**：
  * 基于纯 Kotlin 内存注册表（标题 + 副标题 + 英文/专业术语别名 + 拼音首字母 + 所属分类 + 锚点 ID），微秒级过滤；
  * 点击结果直接导航至对应二级页面并自动滚动 + 脉冲高亮目标设置项。
* **拆分为 7 大清晰分类入口（独立二级页）**：
  1. **模型与服务商**：服务商与 API Key、模型拉取与收藏、辅助快速模型与思考档位测试
  2. **角色与提示词**：角色列表、提示词模块化库（含排版协议模块）、酒馆角色卡导入
  3. **外观与排版**：主题模式、配色方案、聊天阅读背景与自定义图（含卡片宽度 `92.dp → 100.dp` 修复）、现代字体双轨管理 & 重开引导页、全局字号、中文排版选项（盘古之白 / 标点挤压 / 代码连字）、触感反馈
  4. **对话与上下文**：回车发送、流式自动跟随、上下文轮数与 Token 限制、上下文压缩预设提示词、自动生成标题
  5. **信息与调试显示**：精简用量与缓存栏、扩展路由/耗时指标、API 政策默认偏好
  6. **数据与搜索索引**：Cherry Studio / RikkaHub / 备份导入导出、FTS5 索引状态与一键重建索引、字体与附件缓存管理
  7. **关于与许可**：版本号 `v1.0.0`、GNU AGPL-3.0 协议、开源组件与字体授权说明

---

## 三、分阶段实施步骤（4 个可验证里程碑）

### Phase 1：排版规范落地 + Room 2.7 / FTS5 数据库地基
1. 编写 `docs/TYPOGRAPHY_SPEC.md`，固化字阶、行高、段距、标题亲密性、避头尾与 Callout 色板规范。
2. 升级 `gradle/libs.versions.toml`：`room` 升至 `2.7.x`，引入 `androidx.sqlite:sqlite-bundled`，验证 Gradle 依赖解析与编译通过。
3. 数据库升级至 **v6**（`MIGRATION_5_6`）：
   * 移除 `MessageVariantFtsEntity`；
   * `DROP TABLE IF EXISTS message_variants_fts`；
   * 原生 SQL 创建独立 `message_search_fts`（FTS5）虚表；
   * 编写 `Migration5To6Test` 验证老库无损升级与 FTS5 基础读写。

### Phase 2：FTS5 精准 + 模糊检索引擎与直达定位
1. 实现 `CjkSearchNormalizer.kt`（NFKC + 简繁折叠 + CJK 位置拆分）与 `FtsQueryCompiler.kt`（Phrase Query 防伪命中 + 2-gram 模糊回退）。
2. 实现 `SearchIndexManager.kt`：接入消息写入/编辑/删除/导入事务同步，支持后台分批回填存量历史记录并暴露进度 Flow。
3. 升级 `SearchScreen.kt` 与 `ChatViewModel.kt`：三层漏斗结果分级展示（精准匹配 / 模糊相关）、FTS5 `snippet()` 高亮、点击结果携带 `targetNodeId` 跳转 `ChatScreen` 并滚动高亮定位。
4. 编写 `FtsSearchEngineTest.kt`（覆盖单字、双字、多词乱序、单字伪命中拦截、跨消息交集、简繁兼容、2-gram 模糊回退）。

### Phase 3：现代字体双轨、排版引擎与 GFM + Obsidian Callout
1. 升级 `FontManager.kt` 与 `UiPrefs.kt`：支持双轨字体（UI/正文轨 + 代码轨）、成对真字重（Regular + Bold）下载与校验、更纱/思源/文泉驿下载源与备用镜像。
2. 实现首次/可重入 `FontOnboardingScreen.kt`（排版特性说明 + 实时对比预览 + 一键后台下载 / 系统默认）。
3. 升级 `Type.kt`：落地中文排版参数（`LocaleList("zh-CN")`、`LineBreak.Paragraph`、`fontFeatureSettings` 标点挤压/等宽数字/代码连字、真字重阶梯）。
4. 重构 `ui/markdown/`：
   * 扩展 `MarkdownBlock` / `InlineSpan`（表格对齐、真嵌套列表、矢量任务列表、Autolink、`<details>`、`CalloutBlock`）；
   * 实现纯视觉层盘古之白（不改动复制文本，跳过代码与链接）；
   * 代码块与行内代码绑定等宽字体轨；
   * 在 `ChatRepository` 中预置「OnlyChat 排版协议（GFM + Callout）」提示词模块（新老用户均无侵入可用）。
5. 编写 `MarkdownV2ParserTest.kt`（覆盖 GFM 表格对齐、嵌套列表、Autolink、Obsidian Callout 展开/折叠、CJK 加粗边界、盘古之白纯视觉不污染复制）。

### Phase 4：设置页分类重构 + 设置搜索 + `v1.0.0` 验收发布
1. 拆分 `SettingsScreen.kt` 为一级分类主页 + 6~7 个职责清晰的二级页面，建立内存 `SettingsRegistry.kt` 实现顶部即时搜索（中英/别名/拼音首字母）与跨页定位高亮。
2. 顺手清理历史小遗留：背景卡片 `92.dp → 100.dp` 防截断、清理 3 处 `LocalClipboardManager` 与 1 处 `dragAndDropSource` 弃用警告、按 `chinese-copywriting-guidelines` 统一审查 UI 文案。
3. 升级 `app/build.gradle.kts` 至 `versionCode = 100`、`versionName = "1.0.0"`。
4. 全量执行单元测试 + Debug/Release 双包构建与导出，安装至 `dev.onlychat.app.debug` 进行真机 ADB 截图验收（字体引导、Callout/GFM/盘古之白渲染、FTS5 海量历史秒搜与定位、设置搜索），零崩溃后更新 `DEVLOG.md`、提交代码并打 `v1.0.0` Tag 推送远端。

---

## 四、关键风险与工程建议

1. **GitHub 字体下载稳定性**：更纱黑体与思源字体托管在 GitHub Releases/Raw，国内直连偶发超时。建议在 `FontManager` 中为每个字体包配置主备镜像列表、合理的连接/读取超时与断点/临时文件校验，下载失败可一键重试且绝不损坏已应用字体。
2. **首次存量 FTS5 建索引性能**：面对一年以上的海量历史记录，建索引必须在 `Dispatchers.IO` 分批事务（如每批 500 条）执行并让出调度，避免锁库卡住前台聊天；同时在导入新备份时流式批量写入 FTS5。
3. **盘古之白的复制安全边界**：Compose 的 `SelectionContainer` 复制的是 `AnnotatedString.text` 本身——**若往字符串中插入任何字符（哪怕是窄空格 `\u2009`），复制结果都会带上它**。因此优先探索纯绘制层（如自定义 `InlineTextContent` 极窄占位或 `TextLayoutResult` / `SpanStyle(letterSpacing = ...)` 在中英边界字符上微调右侧 `letterSpacing`），从物理上保证 `AnnotatedString.text` 与原文一字不差！
4. **数据库迁移零风险守则**：升级 `v0.15.0` → `v1.0.0` 前，先在 `dev.onlychat.app.debug`（已有完整测试数据）上验证 `MIGRATION_5_6` 与后台建索引全过程无崩溃、无数据丢失，再视用户确认同步至正式包 `dev.onlychat.app`。
