---
title: HTML 语言服务器
description: "安装 HTML 语言服务器，它带来的补全、悬停提示和检查，颜色选择器，它的设置，以及它不做的事。"
source: f42e420f7a7a
---

属于 [HTML](/docs/html)。

HTML 服务器是 **vscode-html-language-server**，来自
**vscode-langservers-extracted** npm 包：即从 VS Code 中提取出来的 HTML、CSS 和 JSON 服务器。一次安装即可获得全部三个
（还有 `vscode-css-language-server` 和 `vscode-json-language-server`）。它是
Node.js 程序，因此需要 **Node.js**。

如果语言服务器已关闭，窗口打开的第一个 HTML（或 CSS）文件会询问
**开启 HTML 代码智能？**，并提供**开启**和**暂不**。开关是设置 → LSP 中的
**启用 LSP（语言服务器）**。见[语言服务器（LSP）](/docs/lsp)。

服务器读取 `.html`、`.htm` 和 `.xhtml` 文件、Handlebars 文件以及
HTML 模板（见 [HTML 模板](#html-templates)）。它对每个工作区根目录运行一次：项目，否则是最近的一个包含
`package.json` 或 `.git` 的文件夹（位于你的主文件夹或更上层的不算）。两者都没有的静态站点中的零散页面，以其
[站点根目录](/docs/html-live-preview#what-is-served)为根，也就是实时预览所提供的那个文件夹。哪些情况与预览共用同一个根目录，见
[提供哪些内容](/docs/html-live-preview#what-is-served)。HTML 文件在 50,000 行以内都保留其服务器。

## 安装

HTML 文件横幅上的**安装**、设置 → LSP 中 HTML 卡片上的**安装…**、诊断中的**安装…**，或**安装: 语言服务器…**
（`install.languageServer`）会运行 npm，把 **vscode-langservers-extracted
4.10.0** 放进 Editora 自己的文件夹，即[配置文件夹](/docs/configuration)下的 `plugins/lsp/web`，而不是 `npm install -g`。4.10.0 是
Editora 经过测试的版本，而不是 npm 上的最新版本。只需要 Node.js 和 npm。横幅会在你点击之前说明“安装”会做什么：

> 未安装 HTML 语言服务器。“安装”会通过 npm 将
> vscode-langservers-extracted 4.10.0（需要 Node.js）添加到 Editora
> 自己的文件夹；这一个包同时带来 HTML、CSS 和 JSON 服务器。

如果在 **设置 → 构建工具**
下的 **Node.js** 卡片中选定了一个 Node.js，且它旁边有 npm，“安装”就会使用那个 npm，因此即使你的 `PATH` 中什么都没有也能工作；
否则使用你 `PATH` 中的 npm。两者都找不到时，横幅会在你点击之前说明：npm *在 PATH 中以及在设置中所选 Node.js
的旁边都没有找到*，并建议安装 Node.js 或在设置中选择一个。

安装还会链接 HTML 服务器要查找的 TypeScript 库，因此页面中的 JavaScript 能获得 DOM 和标准库。单独用 npm 安装的副本
（`npm install -g vscode-langservers-extracted`）无法加载它们：在 `document.` 之后什么也不会补全，也没有参数提示。
当正在使用的 HTML 服务器是这样的副本时，窗口打开的第一个 HTML 页面会在横幅上说明一次：

> 此 HTML 语言服务器副本（来自早先的 npm 安装）无法加载 TypeScript 的库，因此
> \<script\> 中的 JavaScript 没有 DOM 或标准库补全。“更新”会安装带有这些库的
> Editora 自带副本。

它的**更新**会安装 Editora 的副本，并把正在运行的服务器转移到它上面。
当 HTML 命令是你自己设置的时，不会显示这条横幅。
[诊断](/docs/doctor)中的 HTML 行也会对这样的副本发出警告，
并提供**更新**。

在设置 → LSP 中把 HTML、CSS 和 JSON 命令留空时，Editora
会先运行它自己的副本，然后是你 `PATH` 中的副本。你设置的命令总是优先；只是默认文本的命令
（`vscode-html-language-server --stdio`）视为留空。服务器运行在
**设置 → 构建工具** 下 **Node.js** 卡片中选定的 Node.js 上，否则是你 `PATH` 中的
`node`。项目的 `.nvmrc` 或 `.node-version` 不会改变它，因此为项目固定的旧 Node.js 不会让服务器无法工作。

## 服务器带来的功能

- 元素、属性及其值的**补全**，列表旁会以格式化文本显示每一项的
  MDN 文档，并带有可用的 **MDN
  Reference** 链接。`<style>` 或 `style=""` 中的 CSS 会像样式表一样补全，`<script>` 或 `on…=""` 属性中的 JavaScript 能获得 DOM
  和标准库：`document.` 之后的补全、参数提示和悬停提示。开启自动闭合时，列表不会提供 Editora
  已经插入的结束标签。显示文档时，**Enter** 和 **Tab** 接受所选项；其中的链接点击即可打开。文档面板的高度与文本一致（有上限），
  因此长的说明不会被截断。
- **两步补全。** 接受一个 CSS 属性会打开它的值列表，在 `href` 或 `src` 中接受一个文件夹会打开它的文件列表。
  第二个列表保持打开，就像你在那里请求了补全一样。
- 元素、属性和 CSS 属性的**悬停**文档，从其文本开头处打开。
- 嵌入脚本和样式中的**问题**（每一项都可以关闭，见下文），
  另外还有 Editora 的[标记检查](/docs/html#markup-checks)。
- **颜色色块。** `<style>`、`style=""` 属性或 CSS
  文件中的颜色前面会显示一个该颜色的小方块。你在它们前面输入时，方块会随文本移动；你替换了颜色的方块会消失，
  直到服务器再次响应。方块会打开
  [颜色选择器](#colour-picker)。
- 每个元素的**结构**，如[前文](/docs/html#folding-and-structure)所述。
- **格式化文档**和**格式化选区**，如[前文](/docs/html#formatting)所述。

## 颜色选择器

点击颜色的色块，或者在光标位于颜色上或紧跟在颜色之后时运行 **LSP: 选取颜色…**（在**代码**菜单中），
即可更改颜色：

- 用**色相**、**饱和度**、**亮度**和
  **不透明度**滑块选取颜色，或者在十六进制字段中输入（`#f00`、`#ff000080` …）。
- **写为**列出语言服务器写出该颜色的方式。CSS
  服务器提供 `rgb()`、十六进制、`hsl()`、`hwb()`、`lab()`、`lch()`、`oklab()` 和
  `oklch()`；当前颜色所用的写法处于选中状态。
- **Enter** 用所选写法覆盖该颜色，作为一个撤销步骤；
  **Escape** 或在外部点击会关闭而不写入。**Tab** 在十六进制字段、滑块和列表之间移动，在十六进制字段中按 **Up** 和 **Down**
  可在列表中移动。

如果在选择器打开期间文件发生了更改，则不会写入任何内容。即使服务器没有为某个颜色提供任何写法，你仍然可以按十六进制颜色
自身的形式重写它（新颜色适合时，`#f00` 仍保持三位数字）。

## 设置 → LSP → HTML

设置 → LSP 中的 HTML 卡片包含服务器的开关、它的命令和
**已检测到**行，以及两组服务器自己的设置：

| 设置 | 默认值 | 作用 |
| --- | --- | --- |
| **格式化（HTML 服务器）** | | |
| 在此列换行 | 120 | “格式化文档”会对超过此长度的行换行；0 表示从不换行。文件的 EditorConfig `max_line_length` 优先 |
| 格式化时的属性 | 仅在行过长时换行 | 元素属性的排布方式：还有 *第一个之后每行一个*、*每行一个，与第一个对齐*、*每行一个，各占新的一行*、*过长时换行，与第一个对齐*、*保持原样* 和 *保持原样，与第一个对齐* |
| 保持原样的内容元素 | `pre`, `code`, `textarea` | “格式化文档”完全保持其内容原样的元素，以逗号分隔。`<script>` 代码总是按 JavaScript 格式化，绝不按 HTML 格式化 |
| **嵌入代码（HTML 服务器）** | | |
| 检查嵌入脚本 | 开启 | 报告 HTML 文件中 `<script>` 元素里的问题 |
| 检查嵌入样式 | 开启 | 报告 HTML 文件中 `<style>` 元素里的问题 |

属性在其 `=` 之后得到的引号（无论是输入的还是从补全中选择的）在设置 → 编辑器 → 编辑中设置，即
**自动闭合 HTML/XML 标签** 旁边的 **输入或补全 = 之后的引号**（见[属性引号](/docs/html#editing-tags)）。
在设置中搜索 *attribute quotes*（或 *引号*）即可找到它。

项目可以在其 `.editora/settings.json` 中用一个 `html` 对象为每个打开它的人设置这些选项（见
[配置](/docs/configuration#inside-a-project)）。它使用
VS Code 的 `html.*` 设置的名称，但不带 `html.` 前缀：

```json
{
  "html": {
    "format": { "wrapAttributes": "force-aligned", "wrapLineLength": 100 },
    "validate": { "scripts": false }
  }
}
```

VS Code 带点的键也可以使用，既可以放在对象内（`"format.wrapAttributes"`），
也可以像在 VS Code 的
`settings.json` 中那样，带前缀放在文件的顶层：

```json
{
  "html.format.wrapAttributes": "force-aligned",
  "html.validate.scripts": false
}
```

这些键包括一个 `format` 对象（`wrapLineLength`、`wrapAttributes`、
`contentUnformatted`、`unformatted`、`indentInnerHtml`、`preserveNewLines`、
`maxPreserveNewLines`、`indentHandlebars`、`extraLiners`、`templating`、
`unformattedContentDelimiter`、`endWithNewline`、`wrapAttributesIndentSize`、
`indentScripts`）、`validate`（`scripts`、`styles`）、`suggest`（`html5`）、
`hover`（`documentation`、`references`）和 `completion`
（`attributeDefaultValue`）。`format.endWithNewline` 不会发送给服务器：
它是文件的 EditorConfig 未作规定时 Editora 自己对末尾换行的选择（见[格式化](/docs/html#formatting)）。项目没有设置的键保留你
自己的设置。

窗口一打开页面（包括第一个页面），项目的 `html` 设置就会生效，因此“格式化文档”从一开始就使用它们。

Editora 不使用的键或类型错误的值会被忽略，并且在窗口打开页面时，状态栏会提示一次它的名称，例如对于拼错的键：
*未从
.editora/settings.json (html) 中使用：format.wrapAtributes*。这包括不受支持的
`customData` 和 `dataPaths`，以及
`autoClosingTags`，它总是遵循 Editora 自己的**自动闭合 HTML/XML 标签**开关。

该对象中的任何内容都不会运行程序，因此在不受信任的文件夹中也适用。
它只适用于
项目自己的文件：在同一窗口中打开的另一个文件夹中的页面保留你的设置。文件的 EditorConfig `max_line_length` 和
`insert_final_newline` 仍然优先。

## HTML 模板

HTML 模板（Jinja、Django、Twig、Nunjucks、Liquid、Mustache、ERB、EJS、
EEx 和 HEEx；见 [HTML](/docs/html)）以 HTML 的形式发送给服务器，其中的模板标签被清空，每个字符都保留在原位：

- 在页面中放入值的标签（`{{ user.name }}`、`{{{ html }}}`、
  `<%= @title %>`、`<%- raw %>`）会变成一串下划线。在
  `<script>` 和 `<style>` 中，它周围的代码仍然可以解析，因此
  `var count = {{ items|length }};` 不会被报告为错误，而
  `class="{{ cls }}"` 仍然是一个属性值。
- 语句或注释（`{% for %}`、`{# note #}`、`<% if %>`、
  `<%# note %>`、`{{#each}}`、`{{! note }}`）会变成空格。

因此，模板代码周围的 HTML 与普通页面中一样工作：
- 元素和属性的补全，即使在 `{% for %}` 或
  `<% if %>` 内部也可以；
- 悬停提示；
- **重命名标签**一起编辑的元素对；
- 结构中的大纲；
- 链接和颜色；
- 服务器对页面 `<script>` 和 `<style>` 的检查。

模板语言本身不会被理解。模板变量和过滤器没有补全，在一个 `{% if %}` 分支中打开、
在另一个分支中关闭的元素会被视为两个独立的元素。

**服务器从不格式化模板。** 它只能看到清空后的文本，
因此格式化会用空白替换模板代码。**格式化文档**
和保存时格式化会让模板保持原样。

## 它不做的事

- **不做标记验证。** 服务器不会报告未知的元素或
  属性、错误的嵌套或失效的锚点；它报告的问题只来自
  嵌入的 `<style>` 和 `<script>`。Editora 自己的
  [标记检查](/docs/html#markup-checks)涵盖未闭合的元素、多余的结束标签和
  缺失的本地文件。
- **服务器不提供 Emmet。** Editora 自己展开 Emmet 缩写；见
  [Emmet](/docs/html#emmet)。
- **不格式化 HTML 模板。** 见 [HTML 模板](#html-templates)。
