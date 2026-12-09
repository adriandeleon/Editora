---
title: 调试适配器与远程调试
description: "安装每种语言的调试适配器、添加你自己的调试器，以及在远程主机上、容器中或 WSL 中调试。"
source: d94fc307fdb8
---

本页属于[调试](/docs/debugging)，该页介绍如何开始会话、“调试”窗口，并列出每个调试器命令。

每个调试器从哪里来、如何添加你自己的调试器，以及如何调试运行在另一台机器上、容器中或
WSL 中的程序。

## 安装适配器

调试适配器不随附。**设置 → 调试**中大多数语言的卡片上都有一个
**安装…** 按钮，会把缺少的部分下载到你的配置文件夹：
对于 Java 和 Python，会连同其语言服务器一起下载适配器。同样的安装也可以通过三个命令面板
命令完成：

| 命令 | 安装的内容 | 需要 |
| --- | --- | --- |
| **安装: Java 语言支持**（`install.javaSupport`） | jdtls 和 Microsoft java-debug 插件 | `tar`，以及用于运行 `jdtls` 的 JDK |
| **安装: Python 语言支持（Pyright、debugpy）**（`install.pythonSupport`） | Pyright 和 debugpy | debugpy 需要带 `pip` 的 Python；Pyright 需要带 `npm` 的 Node.js |
| **安装: TypeScript / JavaScript（Node.js）语言支持**（`install.jsSupport`） | `typescript-language-server` 5.3.0 与 TypeScript 5.9.3，以及 vscode-js-debug v1.117.0 | 带 `npm` 的 Node.js，以及 `tar` |

**设置 → 调试**页面上的 Java 和 Python 卡片有同样的
**安装…** 按钮；JavaScript 卡片的**安装…** 只安装
vscode-js-debug。**Go (Delve)** 卡片的**安装…** 会为
Delve 运行 `go install`，**Rust、C 和 C++ (CodeLLDB)** 卡片的会下载 CodeLLDB，**C#
(netcoredbg)** 卡片的会下载 netcoredbg，**Ruby (rdbg)** 卡片的会为 debug gem 运行
`gem install`，**PHP (Xdebug)** 卡片的会下载 PHP
Debug，**Bash (bashdb)** 卡片的会下载 Bash Debug 及其自带的 bashdb，
**Lua (local-lua-debugger)** 卡片的会下载 Local Lua Debugger，
**Firefox (vscode-firefox-debug)** 卡片的会下载 vscode-firefox-debug，
**Elixir (ElixirLS)** 卡片的会下载 ElixirLS。Dart 的调试器随
Dart SDK 提供，PowerShell 的调试器（PowerShell Editor Services）需要你自己
安装，因此这两张卡片没有“安装…”。请参阅
[调试 Go](/docs/go#debugging)、[调试 Rust](/docs/rust#debugging)、
[调试 C#](/docs/csharp#debugging)、[调试 Ruby](/docs/ruby#debugging)、
[调试 PHP](/docs/php#debugging)、[调试 Bash](/docs/shell#debugging)、
[调试 Lua](/docs/lua#debugging)、[调试 Dart](/docs/dart#debugging)、
[在 Firefox 中调试](/docs/javascript-typescript#debugging-in-a-browser)、
[调试 Elixir](/docs/elixir#debugging) 和
[调试 PowerShell](/docs/powershell#debugging)。安装只获取缺少的部分。当某个工具的
运行时缺失时，其他工具仍会安装，状态栏会指出正在等待的那个
（例如，没有 Node.js 时 debugpy 也会安装）。当 Python 没有
`pip` 时，错误消息会说明这一点。如果调试器是在调试关闭时安装的，
状态栏会告诉你在哪里开启调试。

Editora 不会替你安装这些运行时。下载的服务器或适配器
会与固定的 SHA-256 或其发布者列出的 SHA-256（java-debug 插件为 Open VSX）进行校验，
不匹配的不会安装。它会
解压到已安装版本旁边，完整之后才替换旧版本，因此安装失败时，原来可用的版本保持不变。

如果要改为手动安装适配器，Editora 仓库为每种适配器都提供了一个辅助
脚本：

- **Java**：Microsoft java-debug 插件（叠加在 `jdtls` 之上），
  `scripts/install-java-debug.sh`。如果你的 `jdtls` 发行版已经自带
  并自行加载 java-debug（Homebrew 的就是如此），Editora 会检测到这一点，不需要
  第二份。
- **Python**：`debugpy`，`scripts/install-debugpy.sh`。
- **JavaScript**：vscode-js-debug，`scripts/install-js-debug.sh`。

**设置 → 调试**一次只显示一种语言的卡片：在**启用调试 (DAP)** 下方的
**语言**中选择。所有语言共用的卡片
排在其后。在设置中搜索时会忽略这一选择，显示所有语言的
匹配设置。

每种语言的卡片都有一行**已检测到**，例如
*debugpy：已找到（/usr/bin/python3）*（带有 debugpy 的解释器）或
*js-debug：未找到*，即使该语言的调试已关闭也会显示。
除 Python 外，每张卡片还有适配器的路径字段和**浏览…** 按钮（C
和 C++ 使用 Rust 的 CodeLLDB 路径，或 **GDB 路径**），除
Java 外，每张卡片还有一个开启或关闭该语言
调试的开关。**启用调试 (DAP)** 关闭时，这些卡片显示为灰色，
并有一条提示说明需要开启它。Python 卡片上没有路径字段：debugpy 在
Python 解释器下运行，而 **Python 解释器（运行、调试和代码智能的后备选项）** 位于
**设置 → LSP** 的 Python 卡片上，调试关闭时它仍可编辑。项目没有自己的解释器时
使用的就是这个 Python；当项目的解释器无法导入 debugpy 时，也由它来运行 debugpy。
“调试”页面顶部有一个链接通向那里。

![设置 → 调试的“语言”选择器设为 Go (Delve)，其下是 Go (Delve) 卡片：“启用 Go 调试 (Delve)”已开启，空的 Delve (dlv) 路径字段和“浏览…”，以及“已检测到 dlv：已找到（/home/ada/go/bin/dlv）”，安装按钮显示“已安装”](/screenshots/docs/debug-settings-go.png "Go 卡片：在 go install 安装的位置找到了 Delve。")

![设置 → 调试的“语言”选择器已展开，列出 Java、Python、JavaScript (Node.js)、Go (Delve)、Rust、C 和 C++ (CodeLLDB)、C# (netcoredbg)、Ruby (rdbg)、PHP (Xdebug)、Bash (bashdb)、Dart 和 Flutter、Lua (local-lua-debugger)、Firefox、Elixir (ElixirLS) 以及 PowerShell (PowerShell Editor Services)，选中了 C#；其后是 C# (netcoredbg) 卡片，带有启用开关、netcoredbg 路径字段和“安装…”按钮](/screenshots/docs/debug-settings-languages.png "一次一种语言：“语言”选择器列出所有带调试器的语言。")

## 自己的调试适配器

任何支持调试适配器协议的程序都可以在 Editora 中调试，例如
`lldb-dap` 或某种语言自己的调试器。**调试: 编辑调试适配器**
（`debug.editCustomAdapters`，位于**运行 ▸ 调试器**中）会打开你[配置文件夹](/docs/configuration#config-directory)中的
`debug-adapters.json`，
第一次打开时会写入一个带注释的示例。每个适配器包含：

- `type`：launch.json 配置用来指代它的名称。它不能是
  Editora 自己处理的类型之一，例如 `lldb`、`node`、`chrome` 或
  `bashdb`；如果适配器使用了这样的名称，状态栏会说明。
- `command`：程序及其参数，以列表形式给出。
- `transport`：Editora 与它通信的方式：`stdio`（默认）、`port`（Editora
  选择一个空闲端口，并把它放到命令中写 `{port}` 的位置），或 `announce`
  （适配器打印它监听的端口；`announce` 是一个模式，其
  第一个分组就是端口）。
- `languages`：按 F5 时用它调试的文件类型，例如 `["zig"]`。
- `name` 和 `adapterID`，可选。
- `launch`：按 F5 时发送给它的内容，其中 VS Code 的变量会被填入。没有
  该项的适配器只能从 launch.json 配置启动。

```json
{
  "adapters": [
    {
      "type": "lldb-dap",
      "name": "LLDB (lldb-dap)",
      "command": ["lldb-dap"],
      "transport": "stdio",
      "languages": ["zig"],
      "launch": { "program": "${fileDirname}/${fileBasenameNoExtension}", "cwd": "${fileDirname}" }
    }
  ]
}
```

[受信任](/docs/trusted-folders)的项目可以在
`.editora/debug-adapters.json` 中带上自己的适配器；它们会替换你的同类型适配器。无法读取的条目
会在状态栏中指出，其他条目仍然有效。

## 在远程主机上调试

[远程文件夹](/docs/remote)中的文件在其主机上调试，前提是该
主机[允许运行命令](/docs/remote#allowing-a-host-to-run-commands)，断点、单步执行、
变量和调用栈与本地文件相同。
远程文件的断点在重新连接后仍会保留。远程功能处于 Beta 阶段。

- **Python** 在主机上运行 debugpy，主机需要有自己的 debugpy
  （`pip install debugpy`）。程序本身按“运行”在那里的方式运行：在主机上
  项目的虚拟环境下，否则在主机的**用于运行和测试的 Python** 下，并把项目根目录和
  `src/` 加入 `PYTHONPATH`。debugpy
  在主机的**用于调试的 Python** 下运行。程序的输出会到达
  调试控制台，但程序无法在那里读取输入的内容。
- **JavaScript** 在主机上运行 vscode-js-debug 和 `node`，与“运行”一样，从那里的
  脚本所在的包文件夹运行。程序的输出会到达
  调试控制台，但程序无法在那里读取输入的内容。
- Maven 或 Gradle 项目中的 **Java** 通过主机上的 `jdtls`：调试、
  调试主类、附加（其中 `localhost` 指该主机）、调试测试，以及
  已保存的配置。Editora 会把它的 java-debug 插件复制到主机上的
  `~/.cache/editora`。项目之外的 Java 文件会在
  主机上编译，供调试器使用。

适配器的位置可以在“设置 → 远程”中按主机设置（**用于调试的
Python**、**JavaScript 调试器 (vscode-js-debug)**、**Node.js**、
**java-debug 插件 jar**）。其他
语言目前还不能在主机上调试。

在[部署](/docs/deployments#debugging-on-a-deployment)上运行的 Java 配置
也在其主机上调试：程序在那里启动，调试器通过隧道附加，
断点位于本地文件中。

## 在容器或 WSL 中调试

工具[在容器中运行](/docs/remote#tools-in-a-container)
或[在 WSL 发行版中运行](/docs/remote#tools-in-wsl-windows)的项目会在那里调试，
与远程主机一样：Python 使用那里安装的 debugpy（程序在那里的
项目虚拟环境下运行，与“运行”的用法相同），JavaScript 使用那里的
vscode-js-debug 和 `node`，Java 则通过在那里运行的 jdtls，并把
Editora 的 java-debug 插件复制到 `~/.cache/editora`。项目之外的
Java 文件会在那里编译，供调试器使用。无论容器使用何种网络，都可以从这里访问调试器在其中的端口，
这要通过一个中继，它需要容器中有
`nc`、`bash` 或 `python3`（请参阅
[端口和调试器](/docs/remote#ports-and-debuggers)）。容器和 WSL
属于[远程](/docs/remote)功能，该功能处于 Beta 阶段。
