---
title: 调试会话与附加
description: "同时运行多个会话、launch.json 配置、复合配置、附加到正在运行的程序或远程程序，以及打开核心转储。"
source: 7a7b54d225fe
---

本页属于[调试](/docs/debugging)，该页介绍如何开始会话、“调试”窗口，并列出每个调试器命令。

除了对当前文件使用“开始 / 继续”和**调试文件**之外，会话还可以
从 launch.json 配置、复合配置、已在运行的程序、远程调试服务器或核心转储开始。

## 多个会话

Editora 可以同时调试多个程序，每个程序在各自独立的会话中：例如一个
服务器和它的客户端，或一个程序和它的某个测试。在会话运行时开始调试
另一个文件，无论是按 F5、使用**调试文件**还是**调试光标处的测试**，Editora 都会询问怎么做：

- **都调试**会在独立的会话中调试新文件，与正在运行的会话
  并存。
- **停止并调试**会停止该会话，改为调试新文件。
- **取消**保持现状。

![询问“调试另一个文件？”：main.go 正在调试中。是在独立的会话中同时调试 shelf_test.go，还是停止 main.go 改为调试 shelf_test.go？带有“停止并调试”、“取消”和“都调试”按钮](/screenshots/docs/debug-both-question.png "在会话运行时调试另一个文件会先询问。")

会话暂停时，F5 会继续该会话而不是询问，因此这时要启动另一个
文件，请使用**调试文件**或**调试光标处的测试**。**都调试**只在
已经启动的会话旁提供：当某个会话仍在准备（例如正在构建）时，询问中只有
**停止并调试**和**取消**。
要求调试一个已有会话在调试的文件时，不会启动任何东西：会显示那个
会话，状态栏也会说明这一点。

有两个或更多会话时，“调试”窗口顶部会有一排标签页，每个会话一个，
显示其文件（或测试）和状态，例如 *main.go ·
已挂起*。点击标签页即可显示该会话。每个会话都有自己的控制台、
调用栈、变量和[调试历史](/docs/debugging-threads#debug-history)。工具栏、
调试器按键、执行行、行内值和悬停提示都跟随所显示的会话。停止的会话会自动显示出来，
这样你就能看到它停在哪里；
在[记录断点](/docs/debugging-breakpoints#recording-breakpoints)处的停止不会切换。
断点、静音、异常断点和十六进制值适用于所有
会话。

![有两个 Go 会话的“调试”窗口：工具栏上方是标签页 main.go · 已挂起和 TestCheckoutTotals · 已挂起，右侧是“全部停止”，显示的是测试的会话，在 shelf_test.go 第 8 行暂停，“变量”中有 lines 和 total](/screenshots/docs/debug-sessions.png "一个程序和它的一个测试，各在独立的会话中。")

**停止**会停止所显示的会话。有两个或更多会话在运行时，标签页右侧的**全部停止**
会结束所有会话；它也在**运行**菜单中，并以
**调试: 停止所有会话**（`debug.stopAll`）出现在命令面板中。结束的会话
会保留它的标签页和输出，并标记为*已结束*，直到你用
标签页上的 × 关闭它，或在显示该会话时使用**调试: 关闭已结束的会话**（`debug.closeEndedSession`）。
**调试: 切换调试会话…**（`debug.switchSession`）可以用键盘选择要显示的
会话。一个窗口最多保留八个会话：超过之后，新会话会取代最早结束的那个。

在会话运行时启动的 [launch.json 配置](#launchjson-configurations)会在其旁边调试，
与 VS Code 一样，不会询问。
[复合配置](#compounds)会一起启动多个程序，Python
程序的[子进程](/docs/python#debugging)会获得各自的会话。

## launch.json 配置

**调试: 启动配置…**（`debug.startConfiguration`，位于**运行 ▸ 启动和附加**中）
会列出项目的 `.vscode/launch.json`（或
当前文件上方最近的那个）中的配置及其[复合配置](#compounds)，并像 VS Code 那样
启动你选择的那个。在会话运行时启动的配置会在其旁边、在
独立的会话中调试
（[多个会话](#several-sessions)）。输入即可筛选列表；你上次启动的配置
排在最前面。没有 `launch.json` 时，状态栏会说明这一点。

| `type` | 调试器 |
| --- | --- |
| `lldb`、`codelldb` | CodeLLDB，用于 Rust、C 或 C++。其 `cargo` 字段会先运行 Cargo，再调试 Cargo 构建的程序 |
| `gdb` | GDB 自带的调试适配器模式（GDB 14 或更高版本）；按 `pid` 附加 |
| `cppdbg` | GDB，`MIMode` 为 `lldb` 时则为 CodeLLDB；按 `processId` 附加 |
| `go` | Delve，`exec` 用于你自己构建的程序；带 `port` 的 `"mode": "remote"` 会附加到无界面 Delve（[附加到远程 Go 程序](#attach-to-a-remote-go-program)） |
| `debugpy`、`python` | debugpy；附加时连接到其 `connect` 地址 |
| `node`、`pwa-node` | vscode-js-debug；附加时连接到其 `address` 和 `port` |
| `java` | Java 调试器：`mainClass`、`projectName`、`args`、`vmArgs`、`cwd` 和 `env`；它无法附加（请使用[调试: 附加到运行中的程序…](/docs/debugging#commands-and-menus)） |
| `coreclr` | netcoredbg，`program` 为构建出的程序集；按 `processId` 附加 |
| `rdbg` | rdbg，`useBundler` 用于 `bundle exec`；附加时连接到本地的 `debugPort` |
| `php` | PHP Debug；没有 `program` 时，它会监听 Xdebug |
| `bashdb` | Bash Debug，在 bashdb 下启动脚本；它无法附加 |
| `lua-local` | [Local Lua Debugger](/docs/lua#debugging)，用其 `args` 启动其 `program`（`lua` 和 `file`）；它无法附加 |
| `PowerShell` | [PowerShell Editor Services](/docs/powershell#debugging)，用其 `args` 启动一个 `script`（文件或命令）；它无法附加 |
| `chrome`、`msedge`、`pwa-chrome`、`pwa-msedge` | 驱动[浏览器](/docs/javascript-typescript#debugging-in-a-browser)的 vscode-js-debug：启动时需要 `url` 或 `file`；附加时连接到其 `port` |
| `firefox` | 驱动 [Firefox](/docs/javascript-typescript#debugging-in-a-browser) 的 vscode-firefox-debug，可启动或附加 |
| `mix_task` | [ElixirLS](/docs/elixir#debugging)，用其 `taskArgs` 运行 Mix `task`；它无法附加 |

[你自己的调试适配器](/docs/debugging-adapters#debug-adapters-of-your-own)也按其
`type` 使用。其他任何类型，例如 C# Dev Kit 的 `dotnet` 或 Dart
扩展的 `dart`，都会被拒绝并给出消息；Dart 和 Flutter 则改为从
[开始 / 继续](/docs/dart#debugging)启动。

该文件按 VS Code 的方式读取：允许注释和尾随逗号，
配置中的 `linux`、`osx` 和 `windows` 部分在对应的系统上生效，
并合并到其余部分中（两处都有的 `env` 会包含两者的变量）。
`envFile`（`.env` 语法）会在会话开始时、
`preLaunchTask` 之后读取，其变量会加入 `env`，同名变量以 env 中已有的为准，
无论由哪个调试器运行该配置都是如此。Python 或 Node.js 的
`attach` 配置会按原样发送，因此其
`pathMappings`、`localRoot`/`remoteRoot`、`justMyCode` 或 `skipFiles` 都会生效。

- **变量：**`${workspaceFolder}`、`${file}` 以及 `${file…}`
  系列中的其余变量、`${relativeFile}`、`${lineNumber}`、`${selectedText}`、`${env:NAME}`、
  `${userHome}` 和 `${pathSeparator}` 都会被填入。`${input:id}` 会在每次启动时、在任何东西运行之前
  询问一次它的值，形式为可选择的列表（`pickString`）或提示框
  （`promptString`）。`${command:…}` 和 `${config:…}` 指代的是
  VS Code 自己的命令和设置，因此会被拒绝并给出消息。
- **`preLaunchTask`：** 如果 `.vscode/tasks.json` 中的任务是 `shell` 或
  `process` 命令，它会先在调试控制台中运行，运行前 Editora 会保存该
  文件夹中已编辑的文件。该命令是文件夹自己的代码，因此在你尚未信任的文件夹中，
  它会先要求你[信任该文件夹](/docs/trusted-folders)，并给出该命令；
  拒绝则什么也不运行。**重启**会再次运行该任务。它在
  其 `options.cwd` 指定的文件夹中运行，使用其 `options.env`，它用到的
  `${input:…}` 也会被询问。其他类型的任务，或带有 `dependsOn` 的任务，
  不会运行：状态栏会提示你先自己运行它。后台任务（`isBackground`、监视进程或服务器）
  也不会运行，因为它永远不会结束：
  请先自己启动它，再开始会话。
- **`postDebugTask`：** `tasks.json` 中同样类型的任务，在
  会话结束时、在程序输出之后于调试控制台中运行。
  **重启**会像 VS Code 那样，先运行它，再运行 `preLaunchTask` 和新的启动，
  即使该任务失败也会再次启动。
- **`serverReadyAction`：** Editora 会在程序的输出中查找
  服务器的地址，第一次看到时，就打开该地址或
  调试它：

  ```json
  {
    "name": "Server", "type": "node", "request": "launch",
    "program": "${workspaceFolder}/server.js",
    "serverReadyAction": { "action": "debugWithChrome", "killOnServerStop": true }
  }
  ```

  - `pattern`：在每行输出中查找的正则表达式，
    不区分大小写，并去掉颜色代码。省略时为 `listening on.* (https?://\S+|[0-9]+)`，
    它能匹配 "listening on port 3000" 和
    "Now listening on: https://localhost:5001"。
  - `uriFormat`：用该模式第一个分组捕获的内容构成的地址，
    其中 `%s` 代表捕获的内容。端口号得到 `http://localhost:%s`，
    地址则就是它本身。没有分组的模式会按原样使用 `uriFormat`。
  - `action`：`openExternally`（默认）会在你的
    浏览器中打开该地址。`debugWithChrome` 和 `debugWithEdge` 会在 Chrome 或 Edge 中
    在调试器下打开它，会话与服务器的会话并存，页面脚本使用 `webRoot`
    （除非你设置了它，否则为工作区文件夹）。
    `startDebugging` 会启动另一个配置：名为 `name` 的那个，或
    以 `config` 给出的那个。
  - `killOnServerStop`：服务器的会话结束时，由该地址启动的
    会话也会停止。

  调试控制台会说明对该地址做了什么。只在调试控制台中监视
  程序的输出：在终端标签页中运行的程序
  （[程序输入](/docs/debugging#program-input-in-the-debug-console)）不会被监视。

## 复合配置

复合配置会一起启动多个配置，每个配置在
独立的会话中（[多个会话](#several-sessions)），按其列出的顺序启动：例如一个
服务器和它的客户端。它来自项目的 `.vscode/launch.json`，
或来自项目自己保存的运行配置。

**launch.json 复合配置**是一个 `compounds` 条目，按 VS Code 的方式读取。
**调试: 启动配置…** 会把它与各配置一起列出，显示为
*复合配置 · 2 个配置*：

```json
{
  "version": "0.2.0",
  "configurations": [
    { "name": "Server", "type": "debugpy", "request": "launch", "program": "${workspaceFolder}/server.py" },
    { "name": "Client", "type": "debugpy", "request": "launch", "program": "${workspaceFolder}/client.py" }
  ],
  "compounds": [
    { "name": "Server and client", "configurations": ["Server", "Client"], "stopAll": true }
  ]
}
```

- `configurations`：它启动的配置，按名称给出。
- `preLaunchTask`：在所有配置之前运行一次的任务。每个
  配置自己的 `preLaunchTask` 仍会在该配置之前运行。
- `stopAll`：停止复合配置中的一个会话会停止所有会话。

多个配置都用到的 `${input:…}` 只询问一次。当
复合配置引用了文件中不存在的配置时，什么也不会启动，
状态栏会指出缺少的那个。

**运行配置的复合配置**会一起调试项目中已保存的
[运行配置](/docs/run-debug#run-configurations)。**调试: 编辑复合配置…**
（`debug.editCompounds`，位于**运行 ▸ 启动和附加**中）会打开
**复合配置**窗口：左侧是项目的复合配置，右侧是所选复合配置的
**名称**、可勾选的**一起调试的运行配置**，
以及**停止其中一个即停止全部**。**添加**（`debug.addCompound`）创建复合配置，**移除**
删除它，**调试**启动它。每项更改都会在你做出时随
项目保存。勾选的配置按运行
配置的列出顺序启动，每个都按**调试: 运行配置…**
的方式调试，因此每个都必须是可以调试的类型（请参阅
[配置可以启动什么](/docs/run-debug#what-a-configuration-can-launch)）。

![“复合配置”窗口：左侧是名为 Server and worker 的复合配置；右侧是它的“名称”、“一起调试的运行配置”列表，其中 API server 和 Restock worker 已勾选，Web client 和 Price check 未勾选，“停止其中一个即停止全部”已勾选，以及“添加”、“移除”、“调试”和“关闭”按钮](/screenshots/docs/debug-compounds.png "由两个已保存的运行配置组成的复合配置，在“调试: 编辑复合配置…”中创建。")

**调试: 启动复合配置…**（`debug.startCompound`，位于**运行 ▸ 启动和附加**中）会列出
两种复合配置，项目自己的排在前面。输入即可筛选；列表最后一项**新建复合配置…**
会在“复合配置”窗口中打开一个新的复合配置。

复合配置的各个会话同时构建。当复合配置设为全部停止时，
在其任一会话中按**停止**都会停止仍在运行的所有会话。
**全部停止**会停止所有会话，无论是否属于复合配置；自行结束的程序
只结束它自己的会话。

## 附加到进程

**调试: 附加到进程…**（`debug.attachToProcess`，位于**运行 ▸ 启动和
附加**中）会列出本机上以你的用户身份运行的 Java、Node.js、Python、Go、Rust、C 和 C++ 程序，
这样你无需输入地址即可附加到其中一个。
它也是 Java 文件在项目附加过之后显示的
[附加列表](/docs/java#starting-a-java-session)的最后一行*本机上的程序…*。
输入即可筛选列表。正在监听
调试器的程序排在最前面：

- 以 JDWP 代理作为固定端口上的服务器启动的 **JVM**，例如
  `-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=5005`（或
  `-Xrunjdwp:…`）。以 `server=n` 或 `address=0` 启动的 JVM 无法
  附加；
- 以 `--inspect`、`--inspect-brk` 或 `--inspect-wait` 启动的 **Node.js**
  （端口为 9229，除非指定了其他端口）；
- 用
  `python -m debugpy --listen 5678 app.py` 在 debugpy 下启动的 **Python** 程序；
- Linux 和 macOS 上的任何 **Go** 程序。Delve 按进程
  ID 附加到它，因此不需要任何标志；Editora 通过读取其
  可执行文件来识别 Go 程序；
- Linux 上带调试信息构建的 **Rust**、**C** 或 **C++** 程序。
  CodeLLDB 按进程 ID 附加到它。Editora 通过读取可执行文件来区分 Rust
  程序和 C 或 C++ 程序，后者列为*原生 (C、C++)*。
  没有调试信息构建的程序不会列出。

每一行给出主类、jar、脚本或程序以及进程 ID，
其下是程序的类型和它监听的位置，例如 *Java · 监听
localhost:5005*、*Go · Delve 按进程 ID 附加*或*原生 (C、C++) ·
CodeLLDB 按进程 ID 附加*。这些类型中未以调试模式启动的程序
也会列出，并说明应改用什么来启动它：*未以调试模式启动
（请用 --inspect 启动）*。选择这样的行会在状态栏中说明同样的内容，
不会附加任何东西。没有这些程序在运行时，列表会说明这一点。

![Main.java 上方的“附加到进程”列表：com.example.inventory.InventoryServer (pid 11)，Java · 监听 localhost:5005；server.js (pid 13)，Node.js · 监听 localhost:9229；worker.py (pid 15)，Python · 监听 localhost:5678；然后是未以调试模式启动的 com.example.inventory.ReportJob (pid 12) 和 watch.js (pid 14)，各自附有应改用什么来启动](/screenshots/docs/debug-attach-to-process.png "附加到进程：正在监听调试器的程序排在前面，然后是未以调试模式启动的程序。")

选择一个正在监听的程序，会为它附加合适的调试器并打开
“调试”窗口。**停止**会分离：程序继续运行，你可以再次
附加。

- **Java** 与[附加到运行中的程序](/docs/java#starting-a-java-session)
  一样，通过程序所在项目的一个 Java 文件附加：如果当前标签页是 Java 文件就用它，
  否则用第一个打开的 Java 标签页。没有打开的 Java 文件时，状态栏会
  请你打开一个，因为调试器要通过它找到程序的类。
  该地址会加入项目的附加列表，因此
  **调试: 重新附加**会回到它。
- **Node.js** 通过 vscode-js-debug 附加，与
  [附加到正在运行的程序](/docs/javascript-typescript#debugging)相同。
- **Python** 连接到程序内部的 debugpy，因此 Editora 不需要
  自己的 debugpy。只在本机的另一个网络地址上监听、而不在 `localhost` 上监听的程序，
  目前还无法附加。
- **Go** 将 [Delve](/docs/go#debugging) 附加到该进程，并带上
  项目中 Go 文件的断点。在 Linux 上，只有当 `kernel.yama.ptrace_scope` 为 0 时，调试器
  才能附加到不是它启动的程序，而许多
  发行版的默认值不是 0；`sudo sysctl kernel.yama.ptrace_scope=0`
  会将其设置到下次重启为止。不支持 Windows。
- **Rust、C 和 C++** 将 [CodeLLDB](/docs/rust#debugging) 按进程 ID
  附加到该进程。同样的 `ptrace_scope` 设置也适用。macOS 程序把调试信息
  保存在可执行文件之外，因此在那里不会列出。

## 附加到远程程序

**调试: 附加到远程程序…**（`debug.attachRemote`，同样位于**运行 ▸
启动和附加**中）可调试在调试服务器下、运行在另一台机器上、容器中或开发板上的 C、C++ 或 Rust 程序：
在那里用 `gdbserver :2345 ./app`（或 `lldb-server gdbserver :2345 ./app`）启动它。Editora
会询问服务器的地址，例如 `board:2345`（只写端口表示本机），
然后询问这里的程序：带调试符号的同一个构建，
这样调试器才知道它的函数和源码行。最后，如果程序
是在那边的另一个文件夹中构建的，例如容器中的 `/build/app`，
请给出那个文件夹；路径相同时留空即可：调试器
随后会把它映射到你的项目（或程序所在的文件夹），这样你的断点就能
绑定，每次停止都会在这里打开文件。下次会再次提供这些
答案。

C 和 C++ 使用在**设置 →
调试**中为它们选择的调试器（CodeLLDB 或 GDB）附加；Rust 使用 CodeLLDB。服务器会在
程序的第一条指令之前挂住程序：Editora 会让它继续运行到你的
断点，而不是显示那次停止。**停止**会结束程序，
服务器也随之结束。

带有 `miDebuggerServerAddress` 的 [launch.json](#launchjson-configurations) `cppdbg` 配置，
或带有 `target` 的 `gdb` 附加，也以
同样的方式附加，与 VS Code 一样。其 `sourceFileMap` 负责映射文件夹，在 GDB 和
CodeLLDB 上都一样（`lldb` 配置使用 CodeLLDB 自己的 `sourceMap`）：

```json
"sourceFileMap": { "/build/app": "${workspaceFolder}" }
```

## 附加到远程 Go 程序

**调试: 附加到远程 Delve…**（`debug.attachRemoteGo`，同样位于**运行 ▸
启动和附加**中）可调试在 Delve 无界面服务器下运行的 Go 程序，无论是在另一台机器上、
容器中还是本机上。在那里这样启动它：

```sh
dlv debug --headless --listen=:2345 --accept-multiclient ./cmd/app
```

`dlv exec --headless … ./app` 运行你构建的二进制文件（用
`-gcflags="all=-N -l"` 可获得最佳的单步效果），
`dlv attach --headless … <pid>` 则接管已在运行的程序。Editora 会询问服务器的
地址，例如 `box:2345`（只写端口表示本机）。如果
程序是从那边的另一个文件夹构建的，例如容器中的 `/app`，
接下来请给出那个文件夹；路径相同时留空即可：
Delve 随后会在你项目的文件和那个文件夹之间来回映射，这样你的
断点就能绑定，每次停止都会在这里打开文件。下次会再次提供这两个
答案。为此 Editora 不需要自己的 Delve：它直接与
服务器通信。

Delve 会让程序一直等到你附加；随后程序运行到你的
断点。**停止**会移除你的断点，让程序继续运行，然后
分离。使用 `--accept-multiclient` 时服务器会保留，因此你之后可以再次
附加；不使用时，服务器会在你停止时结束，并连同它启动的程序
（`dlv debug`、`dlv exec`）一起结束。

带有
`"mode": "remote"`、`port`，以及（如果不是本机）`host` 的 [launch.json](#launchjson-configurations) `go` 配置，
也以同样的方式附加，与 VS Code 一样；其 `substitutePath` 负责映射文件夹：

```json
{
  "name": "Container",
  "type": "go",
  "request": "attach",
  "mode": "remote",
  "host": "127.0.0.1",
  "port": 2345,
  "substitutePath": [{ "from": "${workspaceFolder}", "to": "/app" }]
}
```

## 打开核心转储

**调试: 打开核心转储…**（`debug.openCoreDump`，同样位于**运行 ▸ 启动和
附加**中）会打开崩溃的 **Go**、**C**、**C++** 或 **Rust**
程序留下的核心文件，或用 `gcore` 生成的核心文件，与 GoLand 和 CLion 相同。选择
核心文件；在 Linux 上，核心文件中记录了它所属程序的名称，
因此 Editora 能找到该程序。在其他系统上，或者程序此后移动过位置时，
Editora 也会询问程序的位置。Go 核心文件在 [Delve](/docs/go#debugging) 中打开，
其他的在 [CodeLLDB](/docs/rust#debugging) 中打开。

会话打开时停在程序崩溃的位置，信号显示在
“调试”窗口的状态行上，例如*核心转储：SIGSEGV…*。该停止显示的是
程序自身代码中的第一个栈帧，而不是引发信号的运行时或 C 库的
栈帧，因此标为崩溃的那一行是你的代码行。每个
线程都在，带有其调用栈和变量，
[求值](/docs/debugging-values#evaluating-expressions)、[监视](/docs/debugging-values#watches)、
[线程视图](/docs/debugging-threads#threads-view)和[线程转储](/docs/debugging-threads#thread-dump)都与在任何
停止处一样可用。

核心文件是已结束程序的内存，因此无法运行：继续、
各种单步、运行到光标处、跳转到行、重启栈帧和恢复线程都
被禁用，它们的工具提示和命令面板会说明原因。打开核心文件的
[launch.json 配置](#launchjson-configurations)（例如
Delve 的 `"mode": "core"`）也按同样方式处理。
