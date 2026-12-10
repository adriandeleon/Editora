---
title: Lua
description: "用 lua-language-server 获得 Lua 代码智能，并用 Local Lua Debugger 调试。"
source: 887508a09ea9
---

Lua 的代码智能来自 **lua-language-server**，调试来自
**Local Lua Debugger**，即 VS Code 的 Local Lua Debugger 扩展所用的调试器。

![编辑器中的 shelf.lua，“结构”工具窗口列出其局部函数 item、checkout 和 parse_quantity，以及每个函数开始的行号](/screenshots/docs/lang-lua.png "一个 Lua 脚本及其在“结构”工具窗口中的大纲。")

## 语言服务器

<a id="code-intelligence"></a>`lua-language-server` 是 Lua 的[语言服务器](/docs/lsp)：提供诊断、
补全、悬停提示、转到定义、引用、重命名和文档符号。
Editora 会在 `PATH` 中找到它，或使用
**设置 → LSP** 中 Lua 卡片上设置的命令；卡片上的**安装…** 会把适用于你的系统的发布版本
下载到配置文件夹中
（见[一键安装](/docs/lsp#one-click-install)）。

## 运行

Lua 文件没有 ▶，也没有“运行文件”。请用
**调试: 开始 / 继续**在调试器下运行脚本（见[调试](#debugging)），或在
[终端](/docs/terminal)中用 `lua` 运行。

## 调试

在 `.lua` 脚本上使用**调试: 开始 / 继续**（`debug.start`：Emacs 键位映射中为 `C-c C-d d`，
VS Code、CUA 和 Sublime Text 键位映射中为 F5，IntelliJ IDEA 键位映射中为 Shift+F9（macOS 上为 ⌃D））
会调试它，在其所在的文件夹中，并带上用**文件: 带参数运行…** 设置的参数：

- **断点**，支持条件。
- **单步执行**和**调用栈**。
- **变量**：栈帧的局部变量、上值和全局变量。**设置值**
  可以更改变量。
- **监视**、悬停和调试控制台在停止的栈帧中
  对表达式求值。
- 抛出的错误会让程序在抛出的位置**停下**。
- **脚本的输出**显示在调试控制台中。

脚本在 `PATH` 中的 `lua` 上运行；没有时，Editora 会使用
`lua5.4`、`lua5.3`、`luajit`、`lua5.2` 和 `lua5.1` 中第一个找到的。

类型为 `lua-local`、带有 `request: launch` 的 **launch.json** 配置
也可以使用，与在 VS Code 中一样：其 `program` 指定 `lua` 解释器和
要运行的 `file`，并带上其 `args` 和 `cwd`。Local Lua Debugger 只能启动
脚本，因此不支持 `lua-local` 附加。

## 安装 Local Lua Debugger

Editora 按以下顺序查找 Local Lua Debugger 的 `debugAdapter.js`：

- 在**设置 → 调试**中 **Lua (local-lua-debugger)** 卡片上设置的路径
  （该文件或其文件夹）；
- 否则在 Editora 自己的安装中，由卡片上的**安装…** 下载
  （Local Lua Debugger 0.3.3，根据其 SHA-256 校验）；
- 否则在 VS Code 的 Local Lua Debugger 扩展
  （`tomblind.local-lua-debugger-vscode`）中。

调试器运行在 **Node.js** 上，它必须位于 `PATH` 中。卡片上的
**启用 Lua 调试 (local-lua-debugger)** 开关用于关闭和开启 Lua 调试，
[诊断](/docs/doctor)中也有它的一行。
