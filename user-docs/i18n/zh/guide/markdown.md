---
title: Markdown、Mermaid 与预览
description: "实时 Markdown 预览、格式化命令、Wiki 链接、检查、LaTeX 数学公式、Mermaid，以及导出为 PDF、HTML、Word 或 OpenDocument。"
source: f4bb37411445
---

Editora 原生渲染 Markdown（不使用嵌入式浏览器），并在此基础上为 Markdown 文件提供一整套
编辑辅助功能。以 `.md`、`.markdown`、`.mdown`、
`.mkd`、`.mkdn`、`.mdwn`、`.mdx`、`.Rmd` 和 `.qmd` 结尾的文件都会作为 Markdown 打开。

本页介绍[预览](#live-preview)、[编辑](#editing)、
[表格](#tables)、[格式化](#formatting)、
[补全与导航](#completion-and-navigation)、
[链接、Wiki 链接与反向链接](#links-wiki-links-and-backlinks)、
[检查](#linting-math-and-editing-aids)、[Mermaid](#mermaid-diagrams)、
[导出](#export-and-print)以及[设置](#settings)。

## 实时预览

Markdown 文件拥有 IntelliJ 风格的三模式视图，通过编辑器右上角的浮动控件切换：

- **编辑器**：只显示源码。
- **拆分**：左侧是源码，右侧是预览。
- **预览**：只显示渲染后的页面。

![拆分模式下的 Markdown 文件：左侧是源码，右侧是渲染后的预览，包含一个标题、一个任务列表、一个表格和一个代码块，右上角是编辑器 / 拆分 / 预览控件](/screenshots/docs/markdown-preview.png "拆分模式：左侧是源码，右侧是实时预览。")

文件会以上次显示时的视图打开。没有记住视图的文件，以及新建的无标题 Markdown 缓冲区，会以
**设置 → Markdown** 中设置的默认视图打开（*打开 Markdown 文件时使用*，默认为编辑器）。

在拆分模式下，无论滚动哪一侧，两个窗格都会停在同一个块上（可以用
*视图: 切换 Markdown 预览滚动同步*关闭此功能），并且预览中会标出包含光标的块。切换到预览时，
页面会打开在你正在编辑的位置。缩放比例和拆分分隔条的位置会按文件记住。

预览基于 CommonMark + GFM 构建，力求与 GitHub 一致：真正的任务列表复选框、行内代码胶囊、
带下划线的标题、表格和图片
（本地和远程的，包括 SVG 徽标；参见[远程图片](#remote-images)）。
它会随着你的输入实时更新，跟随当前主题或使用它自己的浅色/深色切换，并按文件记住其模式。
一次编辑只会重建它所涉及的块，而长文档会一次构建一部分。

除 GFM 之外，它还会渲染：

- **YAML Front Matter**，以表格形式显示在顶部。*在预览中隐藏 Front Matter*
  会把它省略掉，打印输出中也会省略。
- **GitHub 警示块**：`> [!NOTE]`、`[!TIP]`、`[!IMPORTANT]`、`[!WARNING]` 和
  `[!CAUTION]` 显示为带颜色和标题的框。
- **脚注**，带编号并双向链接，包括行内脚注
  （`^[…]`）。
- **表情短代码**（`:rocket:`）、`==highlight==`、`^superscript^`、
  `~subscript~` 和 `++inserted++` 文本。紧贴在前一个单词后面的单个波浪号对表示下标
  （`H~2~O`）；独立存在时，`~struck~` 表示删除线，
  `~~struck~~` 也是如此。
- **定义列表**和**标题锚点**。
- **LaTeX 数学公式**（参见 [LaTeX 数学公式](#latex-math)）和 **Mermaid** 图表（参见
  [Mermaid 图表](#mermaid-diagrams)）。
- **HTML 的一个安全子集**：`<br>`、`<kbd>`、`<sub>` / `<sup>`、`<b>`、`<i>`、
  `<em>`、`<strong>`、`<code>`、`<a>`、`<img>`、`<details>` / `<summary>` 以及
  `align="center"`。

代码块会显示其语言，并横向滚动而不是自动换行，宽表格也是如此。指向一个围栏代码块或缩进代码块，
其右上角语言标签旁会出现一个复制按钮：点击一次即可复制该块的代码，并以一个对勾表示复制成功。
` ```console ` 或 ` ```shell-session ` 块显示为终端会话：
提示符（`$ `、`# `、`user@host:~$ `、`(venv) $ `）显示为暗色，
其后的命令按 shell 高亮，命令打印的行保持普通样式。缺失的图片会显示其替代文本，磁盘上发生更改的
本地图片会重新加载。空文档会显示*暂无可预览的内容*。结构工具窗口会显示文档的
`#`…`######` 标题大纲，便于快速导航。

如果一个 Markdown 文件超过 200 万个字符，并且同时以
[大文件模式](/docs/troubleshooting#performance)打开，那么预览就无法跟上每一次编辑：一个提示条会
说明这一点，其**刷新**按钮（`preview.refresh`）会重新渲染它。在 200 万个字符以内，即使在大文件
模式下预览也会保持实时更新（粘贴的 `data:` 图片可能让一行长到足以触发大文件模式）。

预览会限制表格单元格数量以及块级和行内的嵌套深度。超出限制的嵌套文本显示为纯文本。超出
**表格上限**的表格（2.3 MB 的表格就会达到上限）会在预览中报告，而不是留下空白。

### 在预览中操作

用 `−` / `+` 控件或 Ctrl+滚轮缩放。在预览模式下，**Space** /
**PageDown** 和 **Backspace** / **PageUp** 可以滚动页面。预览的浅色/深色按钮会依次从跟随应用主题
切换到另一种主题，再切换到固定为应用自身的主题，然后回到跟随应用主题。

**预览中的链接可以点击**，并显示手形光标。`http`、`https`
和 `mailto` 链接会在系统浏览器或邮件客户端中打开；相对链接或
`file:` 链接指向项目或文档所在文件夹中的文件时，会在 Editora 内部打开；`#heading`、`other.md#heading`、引用链接和 Wiki 链接会跳转到其目标（参见[跟随链接](#following-links)）。其他任何链接都会被拒绝，并显示一条状态消息。右键点击链接从不会打开它。

- **任务复选框**可以点击，从而在源码中勾选或取消勾选该项。
- **图片或图表**点击后会放大打开，也可以使用右键菜单中的**放大查看**，或在它拥有键盘焦点时按
  Enter 或 Space。Esc 关闭。
- **Tab** 在页面的链接和图片之间移动。
- 只显示预览时，**查找**会搜索渲染后的文本，并提供与编辑器相同的区分大小写、全字匹配和正则表达式
  选项。
- **转到源码**：在块的文本旁边双击（或在块上任意位置按住
  Ctrl/Cmd 双击），或者从右键菜单中选择**转到源码行**，编辑器的光标就会落在该块所在的源码行上。

只显示预览时，编辑命令会被拒绝并显示一条状态消息，而不会修改隐藏的源码；要编辑，请切换到
编辑器或拆分模式。

### 选择与复制

预览中的文本可以像文档中的文本那样选择：拖动、双击单词、三击一个块、Shift 点击、Shift+方向键以及
全选都可以跨段落、标题、列表、表格、代码块和警示块使用。复制会同时把纯文本和带格式的 HTML 放到
剪贴板上，因此粘贴到文字处理软件或邮件中时会保留格式。

右键菜单提供**复制**（有选区时）、**全部复制**、
**全选**、**转到源码行**、**放大查看**（在图片上）、**复制链接地址**（在链接上）、
**复制代码块**（在代码块上）和**复制为 HTML**，然后是各种导出和**打印…**。

| 操作 | 命令 |
| --- | --- |
| 复制选区，或以富文本形式复制整个渲染页面 | `preview.copy` |
| 以 HTML 标记形式复制渲染页面 | `preview.copyHtml` |
| 复制全部渲染文本 | `preview.copyAll` |
| 复制选区起点所在的代码块或链接 | `preview.copyCode` / `preview.copyLink` |
| 以完整尺寸显示选区所在的图片或图表 | `preview.enlarge` |
| 把编辑器的光标移到选区对应的源码处 | `preview.goToSource` |

### 在侧边或标签页中预览

预览也可以放在它自己的标签页中：

| 操作 | 命令 |
| --- | --- |
| 在下一个编辑器组中打开预览标签页 | `view.markdownPreviewToSide` |
| 在此编辑器组中打开预览标签页 | `view.markdownPreviewTab` |
| 把预览标签页锁定到其文件，或让它重新跟随 | `view.toggleMarkdownPreviewLock` |

预览标签页会跟随当前的 Markdown 文件（其标题栏显示*跟随中*），直到你把它锁定到它所显示的
文件（*已锁定*）。*Markdown: 在侧边打开预览*也位于**视图**菜单中。

### 远程图片

设置 → Markdown 中的**在预览中加载远程图片**决定如何处理来自网络的图片：

- **始终**：加载它们。
- **每个文档询问**（默认）：文档打开时不获取任何内容；预览顶部会出现一个提示条，说明该文档含有
  远程图片，并提供**加载**按钮。这样，你刚克隆的仓库中的 README 就无法在你预览它的那一刻获取
  跟踪图片。
- **从不**：显示它们的替代文本，不获取任何内容。

*Markdown: 设置远程图片加载方式…* 可在三者中选择其一，而*视图: 切换 Markdown 预览中的远程图片*
在始终和从不之间切换。

## 格式栏

在 Markdown 文件中选中文本，选区上方就会出现一个小小的格式栏，其中包括粗体、斜体、删除线、
行内代码、链接、无序列表、编号列表和任务列表、块引用、插入表格，以及一个标题级别选择器。
格式栏会显示当前的标题级别以及哪些样式处于活动状态；当键位映射为某个命令设置了键绑定时，
其工具提示会显示该键绑定。同样的操作也是命令，并带有 Emacs `markdown-mode` 的组合键：

![一个选中了三个单词的 Markdown 文件，其上方是格式栏：粗体、斜体、删除线、代码、链接、无序列表、编号列表和任务列表、块引用、表格，以及显示为“正文”的标题级别选择器](/screenshots/docs/markdown-format-bar.png "选中文本，格式栏就会出现在其上方。")

| 操作 | 命令 | Emacs 按键 |
| --- | --- | --- |
| 粗体 / 斜体 / 删除线 / 代码 | `markdown.bold` … | `C-c C-s b` / `i` / `s` / `c` |
| 无序列表 | `markdown.bulletList` | `C-c C-s u` |
| 插入链接 | `markdown.link` | `C-c C-a l` |
| 提升 / 降低标题级别 | `markdown.headingPromote` / `Demote` | `C-c C-h p` / `d` |
| 打开光标处的链接 | `markdown.openLink` | `C-c C-o` |
| 重新格式化表格 | `markdown.reflowTable` | `C-c C-s t` |

没有选区时，粗体和斜体会切换光标处的单词。按 Enter 时会自动延续列表和引用。按住 Ctrl/Cmd
点击可以打开链接。可以在**设置 → Markdown → 编辑**中（或用
`markdown.toggleFormatBar`）关闭格式栏。

你还可以插入**目录**（`markdown.toc`）和**任务列表**
（`markdown.taskList`，`C-c C-s k`）。

## 编辑

### 编辑命令

这些命令位于命令面板中，也位于编辑器右键菜单的 **Markdown** 子菜单中。Markdown 命令会让光标
保持在原处，而不是选中它们修改的内容；有多个光标时，它们会合并为一个光标并提示这一点。

| 操作 | 命令 | Emacs 按键 |
| --- | --- | --- |
| 切换编号列表 | `markdown.orderedList` | （面板） |
| 切换块引用 | `markdown.blockquote` | （面板） |
| 把这些行包装在围栏代码块中，或解除包装 | `markdown.codeFence` | （面板） |
| 勾选或取消勾选任务项 | `markdown.toggleTaskDone` | （面板） |
| 重新按顺序为有序列表编号 | `markdown.renumberList` | （面板） |
| 插入脚注引用及其定义 | `markdown.insertFootnote` | （面板） |
| 插入今天的日期（YYYY-MM-DD） | `markdown.insertDate` | （面板） |
| 插入水平分隔线 | `markdown.insertHorizontalRule` | （面板） |
| 选择一张图片，把它复制到资源文件夹并链接它 | `markdown.insertImage` | （面板） |
| 把 HTML 或电子表格单元格粘贴为 Markdown | `markdown.pasteAsMarkdown` | （面板） |

在列表行或引用行上执行标题命令，会把标题放在标记之后；提升 H1 的级别时它仍保持为 H1。

### 列表、引用与输入

- **Tab** / **Shift-Tab** 将列表项连同其子项一起增加或减少缩进。
- **Enter** 延续列表或引用；在空的嵌套项上，它会退出一级；在表格空的最后一行上，它会离开表格。
- 按 Enter、移动行，或者删除、剪切并粘贴整个列表项之后，有序列表会重新编号。
- `*` 和 `_` 会像反引号一样成对输入，而在选区上输入 `*`、`_` 或 `~`
  会把选区包裹起来。
- 开启**智能排版**（设置 → Markdown，默认关闭）后，在你输入正文时，直引号、双连字符和三个点
  会变成弯引号、破折号和省略号。
- 列表和块引用可以像其他块一样折叠。

源码本身也带有样式：setext 标题、已勾选和未勾选的任务框、删除线、引用、列表标记、表格竖线、
裸 URL、Front Matter 和行内 HTML 各有各的颜色，围栏代码按其语言高亮。Shell 围栏可以标记为
`sh`、`bash`、`zsh`、`shell` 或
`shellscript`。

### 图片与粘贴

从剪贴板粘贴图片，或把图片文件拖放到已保存的 Markdown 缓冲区上，文件就会写入文档的资源文件夹，
并插入 `![](…)` 链接。文件夹（默认为 `assets`，相对于文档）和文件名（`pasted-image`）在
**设置 → Markdown → 编辑**中设置，该页面还可以设置在每次粘贴时询问替代文本。不询问时，替代文本
就是文件名。从文档自身文件夹下拖入的图片会在原位置被链接，而不会被复制。

保存文档时，在本次会话中粘贴或拖入、但文档已不再引用的图片会被移到回收站（*保存时将未使用的粘贴图片移到回收站*，默认开启）。

普通粘贴会把复制的、包含表格、链接、列表或标题的 HTML 转换为 Markdown；*Markdown: 粘贴为 Markdown*
对任何 HTML 以及电子表格单元格（包括合并单元格、嵌套表格和定义列表）执行同样的转换。
当剪贴板中同时有图片和文本时，粘贴会插入文本。把网页链接拖到文档上会插入一个链接。

### 字数统计与打字机模式

对于 Markdown 和纯文本文件，状态栏会显示**字数**和估计的**阅读时间**（按每分钟 200 个单词计算），
有选区时则显示选区的字数和阅读时间。可以在**设置 → 编辑器 → 显示**中用*在状态栏显示字数*
（或 `view.toggleStatusBarWordCount`）关闭它。

**打字机模式**（`view.toggleTypewriterMode`，位于同一设置页面，默认关闭）会让正在输入的行保持在
窗口中央。

## 表格

Markdown 的编辑操作都位于编辑器右键菜单中的一个 **Markdown** 子菜单下，表格子菜单嵌套在其中。

除了格式栏的重新格式化之外，右键菜单的**表格**子菜单（以及命令面板）还可以编辑光标处的表格：
**插入**表格（`markdown.insertTable`）、**添加 / 删除**行和列
（`markdown.tableAddRow` / `tableAddColumn` / `tableDeleteRow` /
`tableDeleteColumn`），Tab 在单元格之间移动，Enter 添加一行。*表格: 插入…* 的尺寸选择器会在
光标处打开，并且可以用键盘操作。需要表格的菜单项在光标不在表格中时会被禁用，而无法应用的
表格命令会说明原因。

![Markdown 文件上方的插入表格提示框，要求输入以“行 x 列”表示的尺寸，已填入 3x3，并有“取消”和“确定”按钮](/screenshots/docs/markdown-insert-table.png "表格: 插入…会询问尺寸，并在光标处生成表格。")

| 操作 | 命令 | Emacs 按键 |
| --- | --- | --- |
| 在上方插入一行 | `markdown.tableAddRowAbove` | （面板） |
| 在左侧插入一列 | `markdown.tableAddColumnLeft` | （面板） |
| 上移 / 下移行 | `markdown.tableMoveRowUp` / `tableMoveRowDown` | （面板） |
| 左移 / 右移列 | `markdown.tableMoveColumnLeft` / `tableMoveColumnRight` | （面板） |
| 按光标所在列对行排序 | `markdown.tableSortAscending` / `tableSortDescending` | （面板） |
| 设置列的对齐方式 | `markdown.tableAlignLeft` / `tableAlignCenter` / `tableAlignRight` | （面板） |
| 删除整个表格 | `markdown.tableDelete` | （面板） |

排序时按数值比较数字。表格按键不会影响代码块，在块引用内的表格中同样有效，并能对齐 CJK 文本的列。

表格可以与 CSV 和电子表格互通：

- 与 **CSV 相互转换**（`markdown.tableToCsv` / `markdown.tableFromCsv`，
  自动检测分隔符，使用 RFC-4180 引号规则）。
- 把表格导出为 **CSV**、**Excel（`.xlsx`）** 或 **ODF（`.ods`）** 文件
  （`markdown.tableExportCsv` / `tableExportExcel` / `tableExportOds`）。

直接编辑数据文件请参见 [CSV & TSV](/docs/csv)。

## 格式化

*Markdown: 格式化文档*（`markdown.formatDocument`）在不改变内容的前提下，让文档具有统一的形式：
列表标记和编号、强调和加粗的样式、ATX 标题、分隔线样式、块周围的空行、对齐的表格，以及不留行尾
空白。代码、Front Matter 和 HTML 会完全保持原样，对已格式化的文档再次格式化不会改变任何内容。
*Markdown: 格式化选区*（`markdown.formatSelection`）对所选的行或光标所在行执行同样的操作。

*Markdown: 添加/更新标题编号*（`markdown.numberHeadings`）把章节编号（1.、1.1.、…）写入标题，
或重新编号；单个顶层标题被视为文档标题，不会编号。*Markdown: 移除标题编号*
（`markdown.removeHeadingNumbers`）会再把编号去掉。

*Markdown: 插入/更新目录*（`markdown.toc`）在光标处插入目录，或重新生成已有的
`<!-- toc -->` 块。目录中的链接可以像其他链接一样跟随。设置 → Markdown → 编辑用于选择目录列出的
标题级别、是否省略文档标题、是否编号，以及是否在每次保存时更新。

## 补全与导航

在 Markdown 中，除了词典中的单词之外，补全还提供：

- `](` 之后的**相对路径**。
- `#` 之后的**标题锚点**，可以是本文档的，也可以是另一个文件的
  （`guide.md#`）。
- `[text][` 之后的**引用标签**。
- `[[` 之后的 **Wiki 笔记**，以及 `[[note#` 之后的笔记标题。
- `:` 之后的**表情符号**。
- 开始的代码围栏之后的**语言**，以及 Mermaid 围栏内的 **Mermaid 关键字**。

补全文档弹出框中的链接可以跟随。

文件路径导航栏会显示光标处的标题路径，而*项目: 转到 Markdown 标题…*
（`project.gotoMarkdownHeading`）会搜索项目中每个 Markdown 文件的标题，并跳转到你选择的那一个。

## 链接、Wiki 链接与反向链接

### 跟随链接

*Markdown: 打开链接*（`markdown.openLink`，`C-c C-o`）、在源码中按住 Ctrl/Cmd 点击，以及在预览中
点击，都可以跟随：

- 网页和邮件链接，在浏览器或邮件客户端中打开。
- 相对文件链接，在 Editora 内部打开。
- 文档内的 `#heading` 链接、指向另一个文件的 `other.md#heading` 链接，以及引用链接（`[text][label]`）。
- Wiki 链接（见下文）。

跳转会被记录下来，因此*转到: 后退*会回到该链接处。带括号或以 `<…>` 形式书写的链接目标都能被
正确读取。

| 操作 | 命令 | Emacs 按键 |
| --- | --- | --- |
| 编辑链接的文本和地址，或把选区变成链接 | `markdown.editLink` | （面板） |
| 用链接文本替换链接 | `markdown.removeLink` | （面板） |
| 把行内链接转换为引用链接 | `markdown.linkToReference` | （面板） |
| 把引用链接转换为行内链接 | `markdown.linkToInline` | （面板） |
| 把 Wiki 链接转换为 Markdown 链接，或反向转换 | `markdown.convertWikiLink` | （面板） |

### Wiki 链接

`[[note]]`、`[[note|label]]`、`[[note#heading]]` 和 `![[image.png]]` 都是链接，
在预览和每种导出中都是如此。名称按以下方式查找：

1. 名称中带有文件夹时（`[[guides/setup]]`），按该路径查找，路径相对于文档所在的文件夹，
   否则相对于项目根目录。
2. 否则查找文档旁边同名的文件，再否则查找项目中唯一一个同名的文件。有两个候选文件时，链接就有
   歧义，不会指向任何地方。

名称不区分大小写，Markdown 文件的扩展名可以省略。Wiki 链接可以从源码和预览中跟随，在 `[[`
之后会提供补全，在笔记重命名时会被改写，并由检查（`LINK003`）进行校验。可以用设置 → Markdown 中的
**Wiki 链接**（或*视图: 切换 Markdown Wiki 链接*）关闭它们。

### 反向链接

**反向链接**工具窗口（`markdown.showBacklinks`，或*工具窗口:
反向链接*）按文件分组，列出项目 Markdown 文件中所有指向当前文件的链接。

![打开的 ideas.md 及其下方的反向链接工具窗口：有 6 个链接指向此文件，分组在 archive/old-plan.md 和 index.md 之下，每个都带有行号和链接文本](/screenshots/docs/markdown-backlinks.png "反向链接窗口列出所有链接到当前打开的笔记的笔记。")

### 文件被重命名或移动时

在项目中重命名或移动文件时，Editora 会提议更新指向它的 Markdown 链接，以及被移动文档自身的
相对链接。行内链接和引用链接、HTML 的 `src` / `href` 路径以及 Wiki 链接都会被改写。设置 → Markdown
中的*重命名或移动文件时更新链接*可以选择**每次询问**（默认）、**始终**或**从不**。

Editora 打开期间会维护项目链接的索引，因此更新时无需重新读取每个文件。未打开的文件在被修改
之前会获得一个本地历史条目（*链接更新前*），而在另一个窗口中打开的文件会通过该窗口修改，
作为一个撤销步骤。

## 检查、数学公式与编辑辅助

- **检查**：markdownlint 规则集中的一大部分，加上 Editora 自己的三条规则，会以带悬停消息的行内
  波浪线、**滚动条和缩略图条纹**、状态栏中的问题计数以及 **Markdown 检查**工具窗口的形式显示。
  **自动修复**（`markdownLint.fix`）会在一次可撤销的编辑中纠正那些可以安全机械修复的问题，
  并报告修复了多少个、还有多少个需要手动修改。可以在*设置 → Markdown →
  检查*中或用
  `markdownLint.toggleRule` 关闭单条规则，也可以使用行内 `<!-- markdownlint-disable -->` 注释，
  或项目的 markdownlint 配置。默认开启；用*视图: 切换
  Markdown 检查*切换。
- **LaTeX 数学公式**：参见下文的 [LaTeX 数学公式](#latex-math)。
- **图片粘贴和拖放**：参见[图片与粘贴](#images-and-pasting)。
- **智能链接粘贴**：在选区上粘贴 URL，会把它包装为
  `[selection](url)`。
- **表格编辑**：**Tab** / **Shift-Tab** 在竖线表格的单元格之间移动，在最后一行按
  **Enter** 会添加一行，并随时重新排版。

![lint.md 中故意制造的问题下方显示波浪线，下方是 Markdown 检查工具窗口：lint.md 18 个问题，然后是类似“Ln 1:1 MD041 文件的第一行应为顶级标题”和“Ln 6:1 MD001 标题级别每次只应递增一级”的行；状态栏统计出 18 个检查问题](/screenshots/docs/markdown-lint.png "检查问题显示为波浪线，状态栏中有计数，Markdown 检查窗口列出每个问题背后的规则。")

### 检查规则

| 规则 | 检查内容 | 规则 | 检查内容 |
| --- | --- | --- | --- |
| MD001 | 标题级别每次递增一级 | MD031 | 围栏代码前后有空行 |
| MD003 | 标题样式 | MD032 | 列表前后有空行 ✎ |
| MD004 | 无序列表标记样式 ✎ | MD033 | 不使用行内 HTML（关闭） |
| MD005 | 列表项缩进一致 | MD034 | 不使用裸 URL 或电子邮件地址 |
| MD007 | 嵌套无序列表的缩进 | MD035 | 水平分隔线样式 ✎ |
| MD009 | 行尾空白 ✎ | MD036 | 不把强调用作标题 |
| MD010 | 硬制表符 ✎ | MD037 | 强调标记内侧没有空格 ✎ |
| MD011 | 没有颠倒的链接语法 ✎ | MD038 | 代码片段内侧没有空格 ✎ |
| MD012 | 多个连续空行 ✎ | MD039 | 链接文本内侧没有空格 ✎ |
| MD013 | 行长度（关闭） | MD040 | 围栏代码应指定语言 |
| MD018 | 标题标记后缺少空格 ✎ | MD041 | 第一行应为顶级标题 |
| MD019 | 标题标记后有多个空格 ✎ | MD042 | 没有空链接 |
| MD022 | 标题前后有空行 | MD045 | 图片有替代文本 |
| MD023 | 标题从行首开始 ✎ | MD046 | 代码块样式 |
| MD024 | 没有重复的标题（同级之间） | MD047 | 文件应以单个换行符结尾 ✎ |
| MD025 | 只有一个顶级标题 | MD048 | 代码围栏样式 |
| MD026 | 标题末尾没有标点 ✎ | MD049 | 强调样式 ✎ |
| MD029 | 有序列表编号 | MD050 | 加粗样式 ✎ |
| MD030 | 列表标记后的空格 | MD051 | 链接片段与某个标题匹配 |
| LINK001 | 相对链接或图片的文件存在 | MD052 | 引用链接有定义 |
| LINK002 | 链接指向的标题在另一个文件中存在 | MD053 | 引用定义被使用 ✎ |
| LINK003 | Wiki 链接指向某篇笔记 | MD055 | 表格竖线样式 |
| | | MD056 | 表格列数 |
| | | MD058 | 表格前后有空行 ✎ |

✎ 标记自动修复可以纠正的规则。MD013 和 MD033 在你启用之前处于关闭状态。`LINK` 规则是
Editora 自己的规则。与 markdownlint 一样，Front Matter 中的 `title:` 算作文档的顶级标题。检查及每一项
修复都会让代码（围栏的、缩进的，或嵌套在列表和引用中的）、HTML 块和注释，以及 YAML 或 TOML
Front Matter 完全保持原样。

每条规则都有一个**严重程度**（默认为警告，也可以是错误或提示），可以在设置 → Markdown → 检查中
在规则旁设置，或用 **Markdown 检查: 设置规则严重程度…**
（`markdownLint.setRuleSeverity`）设置。**保存时修复检查问题**会在每次保存 Markdown 文件时应用
安全的修复。

### 处理问题

| 操作 | 命令 | Emacs 按键 |
| --- | --- | --- |
| 移到下一个 / 上一个问题 | `markdownLint.next` / `markdownLint.previous` | （面板） |
| 修复光标处的问题 | `markdownLint.fixAtCaret` | （面板） |
| 修复所选行中的问题 | `markdownLint.fixSelection` | （面板） |
| 对此行禁用该规则（一条 `disable-next-line` 注释） | `markdownLint.disableLine` | （面板） |
| 对此文件禁用该规则（一条 `disable-file` 注释） | `markdownLint.disableFile` | （面板） |
| 在项目的 markdownlint 配置中禁用该规则 | `markdownLint.disableProject` | （面板） |
| 在设置中关闭该规则 | `markdownLint.disableRule` | （面板） |
| 打开该规则的 markdownlint 文档 | `markdownLint.ruleHelp` | （面板） |
| 检查项目中的每个 Markdown 文件 | `markdownLint.lintProject` | （面板） |
| 重新检查当前文件 | `markdownLint.refresh` | （面板） |

同样的操作也位于问题上的编辑器右键菜单中，以及 **Markdown 检查**工具窗口
（`tool.markdownLint`）中。该工具窗口跟随当前标签页，显示文件名，带有一个**修复**按钮，并在每一行的
菜单中提供**复制**。**严重程度优先**（`markdownLint.toggleBySeverity`）把错误列在警告和提示之前。
`Markdown Lint: … Selected Issue` 命令
（修复、复制、在其所在行、文件或项目中禁用、打开规则文档）作用于在那里选中的行。*检查项目*按
文件分组列出其结果。*对此项目禁用*在项目还没有配置时会提议创建一个，并且同样可以编辑 JSON、
YAML 和 `.markdownlint-cli2` 配置。显示缩略图时，滚动条条纹会让开，因为缩略图带有相同的标记。

### 项目配置

最近的 `.markdownlint.jsonc`、`.markdownlint.json`、`.markdownlint.yaml`、
`.markdownlint.yml`、`.markdownlint-cli2.jsonc` 或 `.markdownlint-cli2.yaml`
（向上查找至项目根目录或 Git 根目录）会按 markdownlint 的方式读取：
注释、YAML、规则别名和标签、`extends`，以及 Editora 所实现规则的选项。项目开启的规则优先于全局的
“关闭”，设置中的检查卡片会说明项目配置何时更改了规则列表。配置文件更改时，打开的文件会重新检查；
在项目之外，这一更改会在窗口重新获得焦点时被察觉。

行内注释 `markdownlint-disable`、`enable`、`disable-line`、
`disable-next-line`、`disable-file`、`enable-file`、`capture`、`restore` 和
`configure-file` 都会被遵循，可以用代码或别名指定规则。

### LaTeX 数学公式

行内 `$…$` 和独立显示的 `$$…$$` 数学公式会通过 JLaTeXMath 在预览中（以及每种导出中）渲染，
并采用 GitHub 风格的定界符规则，因此正文中的美元金额以及
`$HOME/bin:$PATH` 这样的 shell 变量都不会受影响。```` ```math ````
围栏以及 `\(…\)` / `\[…\]` 定界符同样可用，显示块可以跨越多行，代码中的数学内容
绝不会被当作公式。公式按预览自身的浅色或深色主题绘制。**默认开启**；可以在
**设置 → Markdown → 预览与 PDF**（*渲染 LaTeX 数学公式*）中，或用*视图:
切换数学公式渲染*（`view.toggleMath`）切换。

## Mermaid 图表

Mermaid 在行内渲染。Markdown 中的 ` ```mermaid ` 围栏块会在预览中变成图表，独立的 `.mmd`
文件也拥有同样的三模式预览。在 Mermaid 围栏内，补全会提供 Mermaid 关键字，图表按预览自身的
浅色或深色主题绘制。

![拆分模式下的 Mermaid 流程图文件：左侧是源码，右侧是渲染后的流程图，其中有一个分出“是”和“否”两个分支的判断节点](/screenshots/features/mermaid.png "在预览中渲染的 Mermaid 流程图。")

Mermaid **默认开启**，并通过检测自动启用：在找到
`mmdc`（mermaid-cli）命令之前它保持不活动。用
`npm i -g @mermaid-js/mermaid-cli`（需要 Node.js）安装它，或使用
**设置 → Mermaid** 中的应用内**安装…** 按钮（`install.mermaidSupport`）。同一页面还包含开关和两个
工具路径：`mmdc` 路径留空时，会在你的 `PATH` 中解析
`mmdc`；`maid` 路径（可选的检查工具）留空时，会以
`npx -y @probelabs/maid` 的方式运行它。用 `npm i -g @probelabs/maid` 安装 maid。
在这一默认设置下，Editora 通过文件查找 maid，从不运行 `npx` 来询问，
因为 `npx` 会下载缺失的包。它会查找全局安装（位于设置中指定的 Node.js 旁边、你 `PATH` 上的
`node` 旁边，或你的 npm 前缀下）、你 `PATH` 上属于该包的 `maid`，以及 `npx` 自己的缓存。
你自己设置的 `maid` 路径会被运行以进行检查。每个路径下方都有一行**已检测到**，说明该工具是否存在，例如
*mmdc：已找到（/usr/local/bin/mmdc）* 或
*maid：已找到（0.0.29 · /usr/local/lib/node_modules/@probelabs/maid）*。没有
maid 时，Mermaid 文件不会被检查；图表仍然会渲染。Editora 会保留这一结果，直到路径发生更改，
因此在终端中安装工具后，请按**重新检查**。

`mmdc` 驱动一个无头 Chrome。如果渲染失败并提示 *"Could not find
Chrome"*，请用
`npx puppeteer browsers install chrome-headless-shell` 安装一次；应用内安装程序会为你完成这一步。

渲染使用 `mmdc`，并按图表进行缓存；`.mmd` 文件拥有实时检查，会用精确到行和列的消息为错误加下划线。
用 `mermaid.export` 把图表导出为 SVG、PNG 或 PDF。

## HTML 实时预览

HTML 文件的实时预览会在浏览器中打开页面，并在你编辑时重新加载，它在
[HTML 实时预览](/docs/html-live-preview)页面中介绍。

## 导出与打印

可以把代码导出为带语法高亮的 PDF，或把 Markdown / Mermaid 预览导出为格式丰富的 PDF，其中的
标题、列表、表格、代码块和图片都是原生矢量文本。在命令面板中，它们是用于源码文本的
*文件: 导出为 PDF…* 和用于格式化文档的*文件: 将预览导出为 PDF…*，旁边还有
*文件: 打印…* 和*文件: 打印渲染后的预览…*。你还可以用*文件: 将预览导出为 HTML…* 把 Markdown
文件的预览导出为一个**独立的 `.html` 文件**，结果会在新标签页中打开；或者用
*文件: 将预览导出为 Word (.docx)…* 和*文件: 将预览导出为 OpenDocument (.odt)…* 导出为
**MS Word（`.docx`）** 和 **OpenDocument 文本（`.odt`）**。它们都位于
**文件 ▸ 导出**菜单中。标题、样式、列表、表格、代码、数学公式、
Mermaid 图表和图片都会保留。也可以打印其中任意一种，打印前会先显示逐页预览（所见即所印）。
PDF 和打印输出始终使用浅色主题，所有输出都在 UI 线程之外生成。

在 HTML 页面以及 Word 和 OpenDocument 文件中，文档的标题取自 Front Matter 的 `title:`，否则取第一个
标题，再否则取文件名。在 PDF、Word 和 OpenDocument 中，警示块都带有颜色和标题，定义列表都有
缩进，Wiki 链接会写成链接。

**导出的 HTML 页面**是自包含的：它带有自己的样式表，内嵌文档的本地图片（*在导出的 HTML 中内嵌本地图片*；
来自网络的图片仍保留为链接），高亮代码块（*在导出的 HTML 中高亮代码*），在 Mermaid CLI 可用时
把数学公式和 Mermaid 图表绘制为图片，并为每个标题添加锚点。它会跟随读者的浅色或深色偏好，
代码高亮也是如此，并且禁止脚本。这两项设置都位于
**设置 → Markdown → HTML 导出**中，并且默认开启。

**Word 文档**拥有真正的标题样式、编号列表和项目符号列表、表格对齐、内嵌图片、可用的
`#heading` 链接以及文档标题。**OpenDocument** 文件同样拥有表格对齐。在这两种格式中，软换行
都会写成一个空格，因此段落可以重新排版。

Markdown 的 PDF 或打印输出包含：

- **表格**：单元格内保留粗体、代码和链接，保留列对齐，列宽按内容调整，并在每一页重复表头行。
- **任务列表**及其复选框，`~~strikethrough~~` 显示为删除线。
- **高亮**、**上标**和**下标**，以及用内置的单色表情字体（Noto Emoji）绘制的**表情符号**。
- **围栏代码**：使用等宽字体，按语言进行语法着色，无论代码块多长，每一行都会打印出来。
- **图片**：包括一行文本中的徽标，以及与周围文本同等大小的数学公式和 Mermaid 图表，而不会被
  放大到整页。无法加载的图片会打印其替代文本。
- 在 PDF 中，还有**可点击的链接**（网页、邮件以及文档内的 `#heading` 链接）、由标题生成的
  **书签**，以及标题、创建者和日期。在纸面上，链接会显示其地址。

命令：`editor.exportPdf`、`preview.exportPdf`、`preview.exportHtml`、
`preview.exportDocx`、`preview.exportOdt`、`editor.print`、`preview.print`。行号、
语法高亮、页脚以及 PDF 的页面尺寸、方向和页边距位于
**设置 → 编辑器 → 导出与打印**中。打印预览、保存对话框以及每项设置的作用范围在
[打印与 PDF 导出](/docs/print-pdf)中介绍。

### 长文档

打印的 Markdown 会填满每一页。长列表、引用、代码块、表格或段落会从当前页开始，并延续到下一页，
而不是跳到新的一页；标题会与其后的文本保持在一起。
较长的行内代码会自动换行，而不会超出页面。表格会在行与行之间拆分，并重复其表头。

文本保持为矢量，而不是被切成图片，因此在纸面上也很清晰。较长的文本串会在空白处断开，不会
拆断任何单词。

因此，一份主要由一个超长列表构成的文档，会以完整尺寸打印在其文本所需的页数上。除了无法拆分
的单个块（例如过大的图片）之外，没有任何内容会被缩小以适应页面。

## 设置

**设置 → Markdown** 有四张卡片。每项设置也都是一个命令面板命令。

| 设置 | 默认值 | 命令 |
| --- | --- | --- |
| **编辑** | | |
| 选中文本时显示格式栏 | 开启 | `markdown.toggleFormatBar` |
| 粘贴图片的文件夹 | assets | `markdown.setAssetsFolder` |
| 粘贴图片的文件名 | pasted-image | `markdown.setImageName` |
| 粘贴图片时询问替代文本 | 关闭 | `view.toggleMarkdownImageAltPrompt` |
| 保存时将未使用的粘贴图片移到回收站 | 开启 | `view.toggleMarkdownTrashUnusedImages` |
| 目录级别 | 1–6 | *Markdown: 设置目录最高级别…* / *设置目录最深级别…* |
| 目录中省略文档标题 | 关闭 | `view.toggleMarkdownTocSkipTitle` |
| 为目录编号 | 关闭 | `view.toggleMarkdownTocOrdered` |
| 保存时更新目录 | 关闭 | `view.toggleMarkdownTocOnSave` |
| 智能排版 | 关闭 | `view.toggleMarkdownSmartTypography` |
| Wiki 链接 | 开启 | `view.toggleMarkdownWikiLinks` |
| 重命名或移动文件时更新链接 | 每次询问 | `markdown.setUpdateLinksOnRename` |
| **预览与 PDF** | | |
| 打开 Markdown 文件时使用 | 编辑器 | `markdown.setDefaultViewMode` |
| 预览字号（像素；0 表示内置大小） | 0 | `markdown.setPreviewFontSize` |
| 预览文本宽度（像素；0 表示内置宽度） | 0 | `markdown.setPreviewWidth` |
| 编辑器和预览同步滚动 | 开启 | `view.toggleMarkdownScrollSync` |
| 在预览中隐藏 Front Matter | 关闭 | `view.toggleMarkdownFrontMatter` |
| 预览主题（跟随应用主题 / 浅色 / 深色） | 跟随应用主题 | `view.toggleMarkdownPreviewTheme` |
| 在预览中加载远程图片 | 每个文档询问 | `markdown.setRemoteImagePolicy` |
| 渲染 LaTeX 数学公式（$…$、$$…$$） | 开启 | `view.toggleMath` |
| **HTML 导出** | | |
| 在导出的 HTML 中内嵌本地图片 | 开启 | `view.toggleHtmlExportEmbedImages` |
| 在导出的 HTML 中高亮代码 | 开启 | `view.toggleHtmlExportHighlightCode` |
| **检查** | | |
| 检查 Markdown 文件 | 开启 | `view.toggleMarkdownLint` |
| 保存时修复检查问题 | 关闭 | `view.toggleMarkdownLintFixOnSave` |
| 每条规则：开启或关闭，及其严重程度 | 参见[检查规则](#lint-rules) | `markdownLint.toggleRule` |

粘贴图片的文件名不带扩展名，可以使用 `{name}`
（文档的名称）、`{date}` 和 `{time}`；名称已被占用时会添加一个数字。**设置 → 编辑器 → 显示**
包含*在状态栏显示字数*（开启）和*打字机模式*（关闭），它们同样适用于 Markdown。
