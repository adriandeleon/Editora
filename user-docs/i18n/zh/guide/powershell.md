---
title: PowerShell
description: "使用 PowerShell Editor Services 获得 PowerShell 代码智能和调试。"
source: b8df88f76b2a
---

PowerShell 的代码智能和调试来自 PowerShell Editor Services
（PSES），即 VS Code 的 PowerShell 扩展的引擎，它运行在 `pwsh`
（PowerShell 7）上。Editora 不会安装这两者；见
[安装 PSES](#installing-pses)。

![编辑器中的 shelf.ps1，带有 param 块和物品列表，结构面板列出 Invoke-Checkout、ConvertTo-Quantity 和 Invoke-Restock 函数](/screenshots/docs/lang-powershell.png "一个 PowerShell 脚本及其在结构面板中的大纲。")

## 语言服务器

<a id="code-intelligence"></a>PSES 是 PowerShell 的[语言服务器](/docs/lsp)：提供来自
PSScriptAnalyzer 的诊断（脚本中的别名、未使用的变量）、补全、
悬停提示、转到定义、引用、重命名、格式化、文档符号和
折叠。**设置 → LSP** 下的 **PowerShell 服务器命令**留空时，会从调试器找到 PSES 的位置
在 `pwsh` 上启动它；设置你自己的命令可以用其他方式
启动它。

## 运行

`.ps1` 脚本的第一行有一个 ▶。**运行文件**（`file.run`：Emacs 键位映射中为 `C-c r`，
VS Code 中为 Ctrl+Shift+B（macOS 上为 ⌘⇧B））会用
`pwsh -NoLogo -NoProfile -File` 在脚本所在的文件夹中运行它，并带上用
**文件: 带参数运行…** 设置的参数。在没有 `pwsh` 的 Windows 上，由 Windows PowerShell 的
`powershell` 运行它。模块（`.psm1`）或数据文件（`.psd1`）没有 ▶。

## 调试

在 `.ps1` 上使用**调试: 开始 / 继续**（`debug.start`：Emacs 键位映射中为 `C-c C-d d`，
VS Code、CUA 和 Sublime Text 键位映射中为 F5，IntelliJ IDEA 键位映射中为 Shift+F9（macOS 上为 ⌃D））会在 PSES 上调试它，
在其所在的文件夹中，并带上其参数：

- **断点**，支持条件、命中次数和日志消息，以及按命令名称设置的
  **函数断点**。
- **单步执行**、**调用栈**，以及 PowerShell 各作用域中的**变量**：
  Auto、Local、Script 和 Global。**设置值**可以更改变量。
- **调试控制台**在停止的栈帧中对表达式求值。
- **脚本的输出**在运行时进入调试控制台：其输出、
  `Write-Host`、警告（`WARNING:`）、详细消息和调试消息，以及错误，
  格式与 PowerShell 自己的控制台相同。

类型为 `PowerShell`、带有 `request: launch` 的 **launch.json** 配置
以同样的方式运行其 `script`（文件或命令），并带上其 `args` 和 `cwd`。
不支持附加到正在运行的 PowerShell。

PSES 在调试会话中没有自己的控制台（它的控制台需要真正的
终端），因此脚本以包装的方式运行：其各个流会合并，并写入
PSES 的标准错误，由调试控制台显示。用 `Read-Host` 读取
输入的脚本得不到任何输入。

## 安装 PSES

请安装 [PowerShell](https://learn.microsoft.com/powershell/scripting/install/installing-powershell)，
以及 VS Code 的 PowerShell 扩展，或从
[github.com/PowerShell/PowerShellEditorServices](https://github.com/PowerShell/PowerShellEditorServices/releases) 获取 PSES 的发布 zip 包。
Editora 按以下顺序查找 PSES 的 `Start-EditorServices.ps1`：

- 在 **设置 → 调试 → PowerShell** 下设置的路径：该脚本，或
  你解压发布包所在的文件夹；
- 否则在 Editora 自己的文件夹中，即其设置文件夹
  （`~/.editora`）下的 `plugins/dap/powershell`：把发布包解压到那里，就无需任何设置；
- 否则在 VS Code 的 PowerShell 扩展（`ms-vscode.powershell`）中，取最新版本。

**设置 → 调试**中的 **PowerShell** 卡片会显示是否找到了它，
**诊断**中也有它的一行。
