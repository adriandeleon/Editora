---
title: Shell & Bash
description: "Bash 语言服务器、ShellCheck 和 shfmt、运行 Shell 脚本，以及调试 Bash。"
source: b5d240838eca
---

Shell 脚本的代码智能来自 `bash-language-server` 以及 ShellCheck 和 shfmt，可以从边栏运行，Bash 脚本用 bashdb 调试。所有语言共有的内容见[语言服务器](/docs/lsp)、[运行](/docs/run-debug)和[调试](/docs/debugging)页面。

## 语言服务器

Shell 脚本使用 **bash-language-server**（`bash-language-server start`）。
它服务于 `.sh`、`.bash`、`.zsh`、`.ksh`、`.mksh`、`.command` 和 `.bats`
文件，`.bashrc` 和 `.profile` 等 Shell 点文件，shebang
指明某个 Shell 的文件，以及靠近顶部有 `# shellcheck shell=bash`（或 `sh`、`dash`、
`ksh`）行的任何文件，例如被 source 的 `.inc` 文件。`PKGBUILD` 也是
Shell 脚本；其 `pkgname`、`pkgver` 和其他 makepkg 变量不会被
报告为未使用（SC2034）或未设置（SC2154）。

如果语言服务器已关闭（设置 → LSP），窗口打开的第一个 Shell 脚本
会询问**开启 shell 脚本代码智能？** 并提供**开启**和
**暂不**，每个窗口一次，与 [Python 的提示](/docs/python#language-server)相同。

zsh 启动文件（`.zshrc`、`.zshenv`、`.zprofile`、`.zlogin`、`.zlogout`）
不会在 Bash 服务器上打开。ShellCheck 没有 zsh 模式，会在
有效的 zsh 中报告错误，因此这些文件只有高亮和折叠，没有
语言服务器。zsh 脚本（`.zsh` 文件、zsh shebang，或
`# shellcheck shell=zsh` 行）仍留在服务器上，以获得补全、悬停提示和
符号，但不会做任何检查：ShellCheck 的 "only supports sh/bash" 错误会被
隐藏，问题计数器显示**未检查：ShellCheck 没有 zsh
模式**。

位于任何 Git 仓库之外的脚本（在 `~/bin`、`/etc` 或零散文件夹中）
在每个窗口中共用一个 Bash 服务器，它不会在后台读取
其他脚本。

### 安装 Bash 服务器

横幅上、设置 → LSP 中或诊断中的**安装**会用 npm 安装
bash-language-server **5.8.1**（Editora 测试所用的版本），
缺少 ShellCheck 和 shfmt 时也会一并安装。它需要 **Node.js
20 或更新版本**；Node.js 较旧时，安装会停止并说明它找到的
版本。诊断的 **Bash / Shell** 行显示已安装的版本，并在其早于 5.7 时
发出警告，提供**更新**。你在设置中设置的 Bash 命令
如果找不到，会显示一个打开设置的横幅，而不是安装。

bash-language-server 是一个 Node.js 程序。当 Editora 在 `node`
不在 `PATH` 中的环境里启动时（从桌面启动器启动，没有 nvm 的设置），服务器
无法启动：诊断会说明服务器需要 Node.js，问题解决后，其**重启语言
服务器**按钮会重试。

### ShellCheck 和 shfmt

Bash 服务器用 **ShellCheck** 查找问题，用 **shfmt** 格式化。
没有 ShellCheck，脚本就没有诊断；没有 shfmt，**格式化
文档**不会做任何更改。Editora 会显示每个工具是否存在：

- **设置 → LSP** 中的 **Bash / Shell** 卡片为每个工具提供一个命令字段和一行
  检测结果，例如 *ShellCheck：已找到（/usr/bin/shellcheck）*
  或 *shfmt：未找到*。
- [诊断](/docs/doctor)在 Bash / Shell 服务器下有 **ShellCheck** 和 **shfmt**
  两行。
- 已安装服务器但未安装 ShellCheck 或 shfmt 时打开脚本，
  会显示一个横幅，说明缺失了什么（*未安装 ShellCheck 和 shfmt — shell
  脚本没有问题检查和格式化。*），并提供**安装**
  和**暂不**。“暂不”在该窗口内有效。没有 shfmt 时，“格式化文档”
  会说明找不到 shfmt。

要安装它们，可以使用设置中任一行旁边的**安装…** 按钮、
诊断中的“安装…”按钮，或命令面板中的**安装: ShellCheck 和 shfmt**
（`install.shellTools`），它会安装缺少的那个。
Editora 会下载适用于你的系统的官方版本（ShellCheck 0.11.0 和
shfmt 3.14.1，支持 Linux x64 和 arm64、macOS Intel 和 Apple 芯片，以及
Windows x64）。它会用 Editora 内置的 SHA-256 哈希校验每个下载，
拒绝不匹配的下载，因此不会从被篡改或损坏的文件安装任何内容。
这些程序放在配置文件夹的 `plugins/tools` 中。

Bash 卡片上的 **ShellCheck 命令**和 **shfmt 命令**字段决定
服务器运行哪个副本。留空时，使用 Editora 安装的副本，
否则使用 `PATH` 中同名的程序。你输入的路径始终优先。
在[远程主机](/docs/lsp#language-servers-on-a-remote-host)上、在容器中和在
WSL 中，ShellCheck 和 shfmt 是那一侧的 `PATH` 找到的程序。

![带有 ShellCheck 下划线标记的 shelf.sh，问题窗口列出其中三个及其代码：item appears unused (SC2034)、missing_variable is referenced but not assigned (SC2154) 和 Double quote to prevent globbing and word splitting (SC2086)](/screenshots/docs/shell-shellcheck.png "来自 Bash 服务器的 ShellCheck 检查结果，在脚本中加下划线并列在“问题”中。")

### Bash 服务器选项

Bash / Shell 卡片还包含服务器自身的设置：

| 设置 | 作用 |
| --- | --- |
| 使用 ShellCheck 检查 | 默认开启。关闭时：脚本没有 ShellCheck 问题，Editora 也不再提示缺少 ShellCheck；补全、悬停提示和导航仍然有效 |
| 使用 shfmt 格式化 | 默认开启。关闭时：“格式化文档”保持脚本原样，Editora 也不再提示缺少 shfmt |
| ShellCheck 参数 | 添加到每次 ShellCheck 运行中，例如用 `--severity=warning` 隐藏注释和风格提示，或用 `--exclude=SC2034`。包含空格的参数请加引号。被 source 的文件已经会被跟随，因此不需要 `-x` |
| 说明服务器无法跟随的 source 行 | 默认开启。路径是计算得出的 `source` 行，例如 `source "$(dirname "$0")/lib.sh"` 或 `source "${BASH_SOURCE%/*}/lib.sh"`，会得到一个提示。在其上方添加 `# shellcheck source=lib.sh`，“转到定义”、悬停提示和补全就能到达该文件 |
| shfmt 方言 | “格式化文档”读取脚本时采用的 Shell 语法：自动（根据 shebang）、Bash、POSIX sh、mksh 或 Bats |
| 缩进 case 分支、将 && 和 \|\| 放在行首、将函数的左花括号单独放一行、重定向符号后加空格、格式化时简化代码、保持列对齐 | shfmt 的风格开关，默认全部关闭 |
| 忽略 .editorconfig 中的 shfmt 选项 | 如果 `.editorconfig` 设置了**任何** shfmt 属性（例如 `switch_case_indent`），除非开启此项，否则上面所有选项（包括方言）对该文件都会被忽略 |
| 后台读取的脚本数 | 服务器为“转到符号”和跨文件补全读取多少个工作区脚本（默认 500；0 表示关闭） |
| 工作区中所有脚本的符号 | 从所有脚本补全、查找和重命名函数和变量，而不仅是被 source 的脚本 |
| explainshell 服务器 | 一个 [explainshell](https://github.com/idank/explainshell) 服务器的地址，用于在悬停时显示命令选项的帮助。悬停时会把光标下的**整条命令行**发送给它，包括其中的任何密码或令牌。请使用 `https://`；纯 `http://` 只允许用于本机（`localhost`）。等待超过 5 秒的悬停会放弃，并显示 *explainshell 没有响应*。留空（默认）表示关闭 |

项目可以为所有打开它的人设置相同的选项，方法是在其
`.editora/settings.json` 中加入一个 `bashIde` 对象（见
[按项目覆盖](/docs/lsp#per-project-overrides)）。它使用服务器自己的键
名称，与 VS Code 的 Bash IDE 扩展所用的相同：

```json
{
  "bashIde": {
    "shellcheckArguments": ["--severity=warning"],
    "backgroundAnalysisMaxFiles": 2000,
    "globPattern": "**/*@(.sh|.bash|.inc)",
    "shfmt": { "caseIndent": true, "languageDialect": "bash" }
  }
}
```

这些键是 `shellcheckPath`、`shellcheckArguments`（字符串或列表）、
`explainshellEndpoint`、`backgroundAnalysisMaxFiles`、
`includeAllWorkspaceSymbols`、`enableSourceErrorDiagnostics`、`globPattern`、
`logLevel`、`shellcheckExternalSources`、`backgroundAnalysisIgnore`，以及一个
`shfmt` 对象，包含 `path`、`languageDialect`、`simplifyCode`、
`binaryNextLine`、`caseIndent`、`funcNextLine`、`spaceRedirects`、
`keepPadding`、`ignoreEditorconfig` 和 `additionalArguments`。
`shellcheckExternalSources` 和 `backgroundAnalysisIgnore` 需要
bash-language-server 5.7 或更新版本。项目未设置的键保留你自己的
设置，类型错误的值会被忽略。`"shellcheckPath": ""` 或
`"shfmt": {"path": ""}` 会为该项目关闭对应的工具。

项目的 `bashIde` 只适用于该项目中的脚本。在同一窗口中打开的
来自其他文件夹的脚本保留你自己的设置。
ShellCheck 路径、shfmt 路径、explainshell 服务器以及 Editora
不认识的任何键，都指明了要运行的程序或发送代码的地方，因此它们
只在受信任文件夹中生效，就像项目的服务器命令一样；其他
键始终生效。当项目覆盖了选项时，Bash / Shell 卡片
会说明是哪些。

### 在脚本中格式化、重命名和查找引用

- **格式化文档**会说明 shfmt 为什么无法格式化脚本，并给出行号：
  *无法格式化：第 5 行：`for` statement must end with `done`*。使用数组或
  `[[ ]]` 的 `#!/bin/sh` 脚本会被当作 POSIX sh 读取，
  消息会建议把 shebang 改为 bash，或设置 shfmt 方言。
  服务器无法格式化选区，因此“格式化选区”会格式化整个
  文件并说明这一点。
- **重命名**适用于你的函数和变量，跨越相互 source 的
  文件。在 `echo`、`cd` 或 `ls` 等命令上会被拒绝：
  *echo 是一个命令，而不是你的脚本中定义的函数或变量*。
  新名称必须是有效的 Shell 名称；函数名还可以包含 `-`、
  `.` 和 `:`。
- 在调用处执行的**查找引用**会列出每个调用（包括你所在的那个），
  并省略定义。
- **快速修复**会说明它们做什么：*Fix SC2006: Use $(...) notation instead of
  legacy backticks*。*Disable SC2086 for this command* 会在命令上方添加一行
  `# shellcheck disable=SC2086`（bash-language-server 5.8
  还提供针对整个文件的版本）；这些抑制项列在
  **抑制**下，排在修复之后。
- **补全**先列出关键字和代码片段，然后是脚本中的
  函数和变量，再是内置命令和命令，每项都带有标签。在 `$`
  或 `${` 之后，只提供变量。
- 你 `source` 的库在磁盘上发生变化时（`git pull`、其他编辑器），
  会被重新读取，因此“转到定义”和补全无需重启就能跟上它。

在包含表情符号或其他基本多文种平面之外字符的行上，位置
也是正确的：Editora 会转换 ShellCheck 的列号。

bash-language-server 无法跟随 `source` 进入路径中包含
空格或其他需要在 URL 中转义的字符的文件夹（`My Scripts`、
`Proyectos 2026`）。对于那里的脚本，跨文件的转到定义、悬停提示和补全不起
作用；诊断以及单个文件内的所有功能仍然有效。

### ShellCheck 在哪里查找 .shellcheckrc

ShellCheck 会在服务器的工作区根目录（项目或仓库文件夹）
及其上级文件夹中查找 `.shellcheckrc` 文件。位于任何
仓库之外的脚本共用一个根目录在 Editora 配置文件夹中的服务器，因此
这类脚本旁边的 `.shellcheckrc` 不会被读取；请在脚本中使用 `# shellcheck` 指令，
或使用 `~/.shellcheckrc`。项目子文件夹中的 `.shellcheckrc` 不会被
读取，因为服务器交给 ShellCheck 的是脚本的文本，而不是其
路径。请把共享设置放在根目录的
`.shellcheckrc` 中，对于只适用于
某个文件夹或文件的内容，在脚本本身中使用 `# shellcheck disable=SC2086`（或其他
`# shellcheck` 指令）。

## 运行

<a id="running-scripts"></a>Shell 脚本在其 **shebang** 指明的解释器下运行，就像在终端中运行 `./script`
一样，并带上 shebang 的选项：

| 第一行 | 运行 |
| --- | --- |
| `#!/bin/bash -eu` | `/bin/bash -eu script` |
| `#!/usr/bin/env -S bash -e` | `bash -e script` |
| `#!/bin/sh` | `/bin/sh script` |
| `#!/usr/bin/env zsh` | `zsh script` |
| `#!/usr/bin/env python3` | `python3 script` |
| 无 | `bash script`，`.zsh` 文件则为 `zsh` |

`env` 形式按 `env` 的方式读取：`env -u NAME` 在未设置
`NAME` 的情况下运行脚本，`env -C DIR` 在该文件夹中运行它（运行时会报告
不存在的文件夹）。`#!/bin/busybox sh` 运行 busybox 的 Shell。当
shebang 中的解释器路径在本机上不存在时，运行会改用
`PATH` 中同名的命令。
[运行配置](/docs/run-debug#run-configurations)可以设置自己的解释器。

Shell 运行会得到 `TERM=xterm-256color`，因此向 `tput` 请求颜色的脚本
能得到颜色。当 bash 脚本用 `read -p "Name: "` 提问时，
提示会显示在控制台中，尽管 bash 只把这类提示打印到
终端；请在输入框中输入答案。

如果脚本使用 Windows（CRLF）换行符，或以字节顺序标记开头，
运行会先发出警告，因为这时 bash 会失败，而错误信息从不提及
原因。**转换并运行**会以 LF 换行符（以及不带字节顺序标记的 UTF-8）保存文件
并运行它；**仍然运行**则按原样运行。当
`.editorconfig` 要求该文件使用 CRLF 时，只提供“仍然运行”。

在 **Windows** 上，`bash` 和 `sh` 来自 **Git Bash**：先是 `PATH` 中
`git.exe` 旁边的那个，然后是标准的 Git for Windows 安装，再然后是 `PATH` 中的任何其他
`bash`（MSYS2、Cygwin）。从不使用 `System32` 中的 WSL 启动器，
因为它无法打开 Windows 路径。在控制台中输入的行
以 Unix 换行符传给脚本。

Bash 脚本也可以调试：见[调试 Bash](#debugging)。其他
Shell 的脚本，例如 zsh 或 fish，则不能调试；请使用
[带跟踪运行](/docs/run-debug#run-with-trace)来查看运行时的每一行。

## 调试

Bash 脚本通过 Bash Debug（vscode-bash-debug，即 VS Code 的 Bash Debug 扩展所用的
适配器）用 bashdb 调试。**调试: 开始 / 继续**
（`debug.start`：Emacs 键位映射中为 `C-c C-d d`，VS Code、CUA 和
Sublime Text 键位映射中为 F5，IntelliJ IDEA 键位映射中为 Shift+F9（macOS 上为 ⌃D））或**调试文件**会在
Bash Debug 自带的 bashdb 下运行脚本，在脚本所在的文件夹中，带上用**文件: 带参数
运行…** 设置的参数，并运行到你的第一个断点。单步跳过、单步进入和
单步跳出逐行执行，脚本的输出会进入调试控制台。

shebang 指明 `bash` 或 `sh`，或没有
shebang 的脚本可以调试。其他 Shell 的脚本，例如 `.zsh` 或 `.fish` 文件，或
`#!/usr/bin/env zsh` 脚本，则不能：调试会说明这一点，并指向
[带跟踪运行](/docs/run-debug#run-with-trace)。Shell
[运行配置](/docs/run-debug#run-configurations)也不能调试；请打开其
脚本并调试脚本。

“变量”只列出 bashdb 提供的内容，例如 `$PWD` 和 `$?`。要读取
变量，可以使用[监视](/docs/debugging-values#watches)、调试控制台，或将鼠标悬停在变量上：`total`、
`$total` 和 `${total}` 都会给出它的值。Bash 没有异常，因此
没有异常断点。[launch.json](/docs/debugging-sessions#launchjson-configurations)
中的 `bashdb` 配置会像 VS Code 那样启动脚本；Bash Debug 无法
附加到已在运行的脚本。

Bash Debug 运行在 Node.js 上，并使用 `PATH` 中的 `bash`、`cat`、`mkfifo` 和 `pkill`。
Editora 按以下顺序查找 Bash Debug：
**设置 → 调试**中 **Bash (bashdb)** 卡片上的设置（其
`bashDebug.js`），然后是它自己的安装，再然后是 VS Code 的 Bash Debug
扩展（`rogalmic.bash-debug`）。卡片上的**安装…** 会从 Open VSX 下载 Bash Debug
0.3.9 及其自带的 bashdb；Editora 不会安装
Bash 本身。
