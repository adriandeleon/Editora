---
title: CSS & JSON
description: "来自 vscode-langservers-extracted 的 CSS 和 JSON 语言服务器，随 HTML 服务器一起安装。"
source: 51881141a9f8
---

CSS 和 JSON 文件的代码智能来自 CSS 和 JSON 语言服务器。HTML、它的语言服务器和实时预览见
[HTML](/docs/html) 页面。

## 语言服务器

CSS 和 JSON 文件使用 **vscode-css-language-server** 和
**vscode-json-language-server**，它们是从 VS Code 中提取出来、与 HTML 服务器一起发布在 npm 包
**vscode-langservers-extracted** 中的两个服务器。它们是 Node.js 程序，因此需要
**Node.js**。如果语言服务器已关闭，窗口打开的第一个 CSS 文件会询问 **开启 CSS 代码智能？**，并提供
**开启**和**暂不**，与 [Python 的提示](/docs/python#language-server)相同。

一次安装即可获得 CSS、JSON 和 HTML 三个服务器。横幅上的**安装**、设置 → LSP 中 CSS、JSON 或 HTML
卡片上的**安装…**、诊断中的**安装…** 或**安装: 语言服务器…** 都会把 vscode-langservers-extracted
**4.10.0** 放进 Editora 自己的文件夹；它装在哪里、使用哪个 npm 和 Node.js、旧副本如何更新，见 HTML
页面上的[安装](/docs/html-language-server#installing-it)。CSS 和 JSON
服务器与 HTML 服务器运行在同一个 Node.js 上：**设置 → 构建工具** 下 **Node.js** 卡片中选定的那个，否则是
`PATH` 中的 `node`，绝不会使用项目的 `.nvmrc`。

CSS 服务器会在每个颜色前绘制一个小色块。点击色块，或者把光标放在颜色上运行
**LSP: 选取颜色…**，即可选取另一种颜色；见 HTML 页面上的
[颜色选择器](/docs/html-language-server#colour-picker)。

**带注释的 JSON。** 以下文件允许注释和尾随逗号：
`tsconfig.json` 和 `jsconfig.json`（以及它们的 `tsconfig.*.json` 变体）、
`.eslintrc`、`.eslintrc.json`、`.babelrc`、`.babelrc.json`、`.swcrc`、
`deno.json`、`bun.lock`、`.vscode` 文件夹中的任何 `.json` 文件，以及 `*.jsonc`
和 `*.code-workspace` 文件。其他 `.json` 文件都是严格的 JSON。

**package.json 和 tsconfig.json** 会依照 Editora 内置的 schema 进行检查和补全，因此离线也能使用。JSON
服务器会标出拼错的编译器选项（如 `"strictt"`）、错误的值（如 `"type": "modul"`），
或者不是对象的 `"scripts"`，并会补全和解释 `compilerOptions` 中的键和值。tsconfig schema 涵盖 `tsconfig.json`、
`tsconfig.*.json`、`tsconfig-*.json`、`jsconfig.json` 和 `jsconfig.*.json`。
`package.json` 中未知的顶层键是允许的，因为各种工具会添加它们自己的键。

![编辑器中的 widget.css，“结构”工具窗口列出了它的规则及其行号：:root、body、.widget、.count、.count.negative 和 .buttons button](/screenshots/docs/lang-css.png "“结构”工具窗口中样式表的规则。")
