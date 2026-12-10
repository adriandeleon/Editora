---
title: Typst
description: "为 .typ 文件提供三种模式的实时预览、tinymist 语言服务器、Markdown 式的编辑，以及导出为 PDF、PNG 或 SVG。"
source: 0ba0bf5f600c
---

独立的 `.typ`（[Typst](https://typst.app)）文件拥有与 Markdown 相同的三种模式视图
（编辑器 / 拆分 / 预览），由外部的 **`typst`** CLI 在后台线程中渲染为**多页**堆叠，每页一张图像。

编辑时，最后一次成功的渲染结果会留在屏幕上，不会闪烁；编译错误时页面仍然可见，上方显示一条小横幅。
缩放会调整页面的大小。

![拆分模式下的 Typst 文件：左侧是源码，右侧是渲染后的页面，包含居中的标题、带编号的标题、正文和排版后的公式](/screenshots/features/typst.png "拆分模式下的 Typst 文档。")

## 编辑

Typst 文件拥有 Markdown 式的便捷编辑：

- Enter 会延续 `-` / `+` / `N.` 列表。
- 选中文本会弹出**格式栏**（粗体 `*`、强调 `_`、原始文本 `` ` ``、
  链接、项目符号、标题），右键菜单和命令面板中也有对应的操作
  （`typst.bold`、`typst.emph`、`typst.raw`、`typst.link`、`typst.bulletList`、
  `typst.headingPromote` / `Demote`）。
- 插入表格、图像或目录（`typst.insertTable`、
  `typst.insertImage`、`typst.outline`）。
- 内置的代码片段涵盖图形、表格等。

编辑操作都归在编辑器右键菜单中的一个 **Typst** 子菜单下。“运行”和“调试”仍留在菜单的顶层。

## 语言服务器

代码智能来自 **tinymist** 语言服务器。Editora 可以为你安装它：打开没有它的
`.typ` 文件时会出现横幅，点击横幅上的**安装**；或者使用 **设置 → LSP** 中它旁边的**安装…**；或者运行
**安装: 语言服务器…**（`install.languageServer`）；见
[一键安装](/docs/lsp#one-click-install)。要自己安装，请使用
`brew install tinymist`，或者把
[tinymist 的发布版本](https://github.com/Myriad-Dreamin/tinymist/releases)中的二进制文件放到你的
`PATH` 中。

## 结构与折叠

`.typ` 文件**按章节折叠和生成大纲**。标题（`=`、`==`、…）同时驱动这两者，因此结构窗口读起来就是文档自己的目录，
一个章节也能像一个整体那样折叠。在 `#align` / `#table` 括号处的折叠照常可用，长的嵌入代码清单可以在其 ` ``` ` 围栏处折叠，
这通常正是你最想收起来的部分。

`#let` 和 `#show` 绑定按文档顺序加入大纲，每个都嵌套在它所在的章节下（位于第一个标题之前的保留在根级），
因此主要由绑定组成的模板文件也有大纲。

有三种形式不会列入：

- **`#set`**，它配置文档，而不定义任何东西。一连串的
  `#set page` / `#set text` 会占据大多数文件的顶部。
- **缩进的 `#let`**，位于函数体内，它命名的东西在函数之外没有意义。
- **解构和 `#show:` 形式**，它们没有命名任何可以跳转到的东西。

解析器必须把章节标记与 Typst 文件中其他所有的 `=` 区分开来
（`#let x = 1` 中的赋值、数学公式中的等号、由 `=` 字符组成的分隔线），也要与写在原始文本块、
行注释或 Typst 可嵌套的块注释中的任何内容区分开来。折叠和大纲共用同一个解析器，因此两者对章节从哪里开始不会有分歧。

## 导出

使用 `typst.export` 导出文档：**PDF**（原生的单个文件）、**PNG**
或 **SVG**（也可使用 `typst.exportPng` / `typst.exportSvg`）。打印时会按页分页。

PNG 和 SVG 每页写一个文件。**单页**文档以你选择的名称写出（`report.png`）；更长的文档会变成带编号的页面文件
（`report-1.png`、`report-2.png`、…）。如果其中任何页面文件已经存在，导出会列出它们并在替换前询问；取消则不替换任何文件。

PDF 由 Typst 自己排版，因此页面大小、方向和页边距来自文档（`#set page(…)`），而不是来自 Editora 的
[导出与打印设置](/docs/print-pdf#settings)。

## 启用

它**默认开启**，并根据检测结果自行启用，因此在找到 `typst` CLI 之前不会起作用。用你的软件包管理器安装它
（`brew install typst`、`cargo install typst-cli`），或者使用应用内的**安装…**
按钮（`install.typstCli`）。开关和工具路径位于 **设置 →
Typst** 下，路径下方有一行**已检测到**，例如在“安装…”按钮旁显示 *typst：已找到
（/usr/local/bin/typst）* 或 *typst：未找到*。
