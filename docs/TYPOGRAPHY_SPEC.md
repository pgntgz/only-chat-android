# OnlyChat 排版与文案规范（TYPOGRAPHY_SPEC）

> 适用范围：OnlyChat v1.0.0 及后续所有 UI 文案、Markdown 渲染、字体加载与代码展示模块。
> 核心参考：`chinese-copywriting-guidelines`（中文文案排版指北）、`赫蹏 (Heti)`（移动端适用的精华子集）、Material Design 3 排版体系。

---

## 一、中文文案规范

1. **中西文混排留白**：中文与英文、数字之间保留合理视觉间隔（UI 静态文案直接书写半角空格；聊天消息正文默认通过纯视觉层「盘古之白」自动实现，严禁修改数据库原文或污染复制结果）。
2. **全角中文标点**：中文语境统一使用全角标点（`，。：；！？（）「」`），禁止在中文句子中混用半角 `,`、`:`、`(`、`)`。
3. **专有名词标准大小写**：
   - 平台与品牌：`OpenRouter`、`NanoGPT`、`Google AI Studio`、`GitHub`、`Android`、`Material Design 3`
   - 技术与协议：`API Key`、`Markdown`、`GFM`、`FTS5`、`JSON`、`Token`、`URL`、`OLED`、`AGPL-3.0`、`SIL OFL`
4. **克制标点**：禁止重复感叹号或问号（如 `!!!`、`??`），省略号统一使用标准 `…`。
5. **零 Emoji 原则**：全 App UI（按钮、标题、Callout、任务列表、状态标签）严禁使用 Emoji，统一使用 Material Symbols Rounded 矢量图标或清晰中文标签。

---

## 二、字阶、行高与垂直韵律

为兼顾中文方块字的视觉密度与移动端长时间阅读舒适度，正文行高控制在 **1.65× ~ 1.72×**，并严格遵循格式塔**亲密性原则**（标题离上文远、离所辖正文近）。

| 角色 / MD3 Slot | 字号 (`sp`) | 行高 (`sp`) | 倍率 | 字重 | 用途 |
| :--- | :---: | :---: | :---: | :---: | :--- |
| `titleLarge` | 21 | 29 | 1.38× | Bold (700) | 页面大标题、Markdown H1 |
| `titleMedium` | 17 | 25 | 1.47× | SemiBold (600) | 卡片标题、Markdown H2 |
| `titleSmall` | 15 | 22 | 1.47× | SemiBold (600) | 列表主标题、Markdown H3+ |
| `bodyLarge` | 16 | 27 | 1.69× | Normal (400) | 聊天正文、长文段落、列表 |
| `bodyMedium` | 14 | 23.5 | 1.68× | Normal (400) | 表格单元、设置副标题、引用 |
| `bodySmall` | 12.5 | 20 | 1.60× | Normal (400) | 搜索摘要、辅助说明、脚注 |
| `labelLarge` | 14 | 20 | 1.43× | Medium (500) | 按钮、表头、分段选择器 |
| `labelMedium` | 12 | 16 | 1.33× | Medium (500) | 代码语言标签、徽标、分组标题 |
| `labelSmall` | 11 | 15 | 1.36× | Medium (500) | 用量栏、时间戳、次级提示 |

### 块间距与阅读行宽

- **段落间距**：`10.dp`
- **块级元素间距**（表格、代码块、Callout、引用、列表、分割线）：`12.dp`
- **标题亲密性间距**（上大下小）：
  - H1：`top = 18.dp`, `bottom = 6.dp`
  - H2：`top = 16.dp`, `bottom = 5.dp`
  - H3+：`top = 12.dp`, `bottom = 4.dp`
- **最大阅读行宽**：宽屏 / 横屏 / 平板环境下聊天阅读列限制在 `680.dp`，避免单行过长导致眼动疲劳。
- **不采用**：传统纸书 2em 段首缩进、竖排布局。

---

## 三、中文断行与 OpenType 特性

- **简体字形锁定**：全局设置 `LocaleList("zh-CN")`，防止在无地区标记环境下落回日文/繁体字形。
- **中文避头尾换行**：正文与段落样式启用 `LineBreak.Paragraph`。
- **标点挤压（默认开启，可开关）**：启用 OpenType `fontFeatureSettings = "chws, halt"`，优化连续全角标点（如 `「“（测试）”」`）与行尾标点留白。
- **等宽数字**：用量栏、时间轴时间戳、搜索结果时间与 Markdown 表格单元启用 `fontFeatureSettings = "tnum"`，消除数字跳动与列不齐。
- **代码连字（默认开启，可开关）**：等宽代码轨启用 `fontFeatureSettings = "calt, liga"`（关闭时显式设为 `"calt 0, liga 0"`）。

---

## 四、纯视觉「盘古之白」规范

- **默认状态**：默认开启，在「设置 → 外观与排版」提供独立开关。
- **硬性复制安全边界**：
  - Android Compose 的 `SelectionContainer` 直接复制 `AnnotatedString.text`。
  - **严禁**向文本字符串中插入任何空格或不可见字符（包括 `\u2009`、`\u200B`、` `）。
  - 实现方式：仅在纯视觉渲染层对未受保护的 CJK↔Latin/数字边界字符施加 `SpanStyle(letterSpacing = 0.16.em)`，确保 `rendered.text == raw.text` 始终成立。
- **严格跳过区域**：行内代码（`` `code` ``）、代码块（```` ``` ````）、链接 URL。

---

## 五、双轨真多字重字体矩阵

| 轨道 | 职责 | 推荐（更纱黑体） | 备选（思源） | 轻量怀旧（文泉驿） |
| :--- | :--- | :--- | :--- | :--- |
| **UI / 正文轨** | 界面、标题、段落、表格 | `SarasaUiSC` (Regular + Bold) / 可选 `SarasaMonoSC` 全等宽 | `NotoSansCJKsc` (Regular + Bold) | `wqy-microhei.ttc` / `wqy-zenhei.ttc`（单字重，无原生粗体与 `chws`） |
| **代码 / 指标轨** | 代码块、行内代码、Wire Inspector | `SarasaMonoSC` (Regular + Bold) | `NotoSansMonoCJKsc` (Regular + Bold) | 回退系统等宽 |

- 字体文件均从官方上游 GitHub 仓库下载至 `filesDir/custom_fonts/`，**不塞入 APK**，不引入不可靠第三方镜像。
- 支持成对加载 `Font(regularFile, FontWeight.Normal)` + `Font(boldFile, FontWeight.Bold)`，彻底消灭 Android 合成伪粗体发虚问题。

---

## 六、Obsidian Callout 语义色板与图标映射

全部 Callout 采用 MD3 Tonal 容器色 + `3.dp` 左侧强调色条 + Material Symbols Rounded 矢量图标（零 Emoji），自适应浅色/深色与全部阅读背景：

| 类型 | 别名 | 默认标题 | 图标 | 语义色调（浅色 / 深色强调） |
| :--- | :--- | :--- | :--- | :--- |
| `NOTE` | — | 笔记 | `ic_edit` | 蓝 (`#2563EB` / `#93C5FD`) |
| `ABSTRACT` | `summary`, `tldr` | 摘要 | `ic_description` | 青 (`#0891B2` / `#67E8F9`) |
| `INFO` | — | 信息 | `ic_info` | 靛蓝 (`#4F46E5` / `#A5B4FC`) |
| `TODO` | — | 待办 | `ic_check_circle` | 蓝青 (`#0284C7` / `#7DD3FC`) |
| `TIP` | `hint`, `important` | 提示 | `ic_lightbulb` | 翠绿 (`#0D9488` / `#5EEAD4`) |
| `SUCCESS` | `check`, `done` | 完成 | `ic_check_circle_filled` | 绿 (`#16A34A` / `#86EFAC`) |
| `QUESTION` | `help`, `faq` | 问题 | `ic_help` | 琥珀 (`#D97706` / `#FCD34D`) |
| `WARNING` | `caution`, `attention` | 注意 | `ic_warning` | 橙 (`#EA580C` / `#FDBA74`) |
| `FAILURE` | `fail`, `missing` | 失败 | `ic_error` | 红 (`#DC2626` / `#FCA5A5`) |
| `DANGER` | `error` | 危险 | `ic_bolt` | 绯红 (`#BE123C` / `#FDA4AF`) |
| `BUG` | — | 缺陷 | `ic_bug_report` | 玫红 (`#E11D48` / `#FDA4AF`) |
| `EXAMPLE` | — | 示例 | `ic_code` | 紫 (`#7C3AED` / `#C4B5FD`) |
| `QUOTE` | `cite` | 引用 | `ic_format_quote` | 中性灰 (`outline` / `onSurfaceVariant`) |
