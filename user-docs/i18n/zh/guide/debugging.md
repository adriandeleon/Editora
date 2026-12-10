---
title: 调试
description: "通过调试适配器协议开始调试：“调试”窗口、它的按键和控制台，以及每个调试器命令和菜单。"
source: 74f8dddb1091
---

Editora 通过调试适配器协议（Debug Adapter Protocol）调试 [**Java**](/docs/java#debugging)、[**Python**](/docs/python#debugging)、
[**JavaScript 和 TypeScript**](/docs/javascript-typescript#debugging)（Node.js 和浏览器）、
[**Groovy**](/docs/groovy#debugging)、[**Kotlin**](/docs/kotlin#debugging)、
[**Clojure**](/docs/clojure#debugging)、[**Scala**](/docs/scala#debugging)、[**Go**](/docs/go#debugging)、
[**Rust**](/docs/rust#debugging)、[**C 和 C++**](/docs/c-cpp#debugging)、
[**C#**](/docs/csharp#debugging)、[**Ruby**](/docs/ruby#debugging)、
[**PHP**](/docs/php#debugging)、[**Bash**](/docs/shell#debugging)、
[**Elixir**](/docs/elixir#debugging)、[**PowerShell**](/docs/powershell#debugging)、
[**Dart 和 Flutter**](/docs/dart#debugging) 以及 [**Lua**](/docs/lua#debugging)，并提供 IntelliJ 风格的“调试”工具窗口（Emacs 中为 `M-g d`，
CUA 和 Sublime Text 中为 Ctrl+Shift+Y，VS Code 中为 Ctrl+Shift+D，IntelliJ IDEA 中为
Alt+5；在 macOS 上用 ⌘ 代替 Ctrl，IntelliJ IDEA 中为 ⌘5）。调试**默认开启**，每种语言的调试器
在找到其适配器后即可启动（[安装适配器](/docs/debugging-adapters#installing-adapters)）；开关是
**设置 → 调试**中的**启用调试 (DAP)**。项目的
`.vscode/launch.json` 配置会像在 VS Code 中那样启动
（[launch.json 配置](/docs/debugging-sessions#launchjson-configurations)），也可以添加任何其他
支持该协议的调试器
（[自己的调试适配器](/docs/debugging-adapters#debug-adapters-of-your-own)）。可以同时调试
多个程序，每个程序在各自独立的会话中
（[多个会话](/docs/debugging-sessions#several-sessions)），[复合配置](/docs/debugging-sessions#compounds)则会
一起启动多个程序。Bash 以外的 Shell（例如 zsh 或 fish）的脚本
无法调试；[带跟踪运行](/docs/run-debug#run-with-trace)会在脚本运行时显示它的
每一行。

本页介绍如何开始会话，以及“调试”窗口和每个调试器命令；会话、断点、值、线程和适配器各有
自己的页面（[更多调试内容](#more-on-debugging)）。每种语言自己的设置、测试调试和特殊之处，
见侧边栏中**语言**下该语言的页面。

## 开始调试

1. 在程序应停下的行上**设置断点**：点击行号左侧的
   边栏，或在光标所在行上使用**调试: 切换断点**
   （`debug.toggleBreakpoint`）。它的按键在 VS
   Code、CUA 和 Sublime Text 键位映射中为 F9，在 IntelliJ
   IDEA 键位映射中为 Ctrl+F8（macOS 上为 ⌘F8），在 Emacs 中为 `C-c C-b`。该行会出现一个圆点。
2. 用**调试: 开始 / 继续**
   （`debug.start`）在调试器下**启动程序**：VS Code、CUA 和 Sublime Text 键位映射中为 F5，IntelliJ IDEA
   键位映射中为 Shift+F9（macOS 上为 ⌃D），Emacs 中为 `C-c C-d d`。它调试
   当前文件，与编辑器右键菜单中的**调试文件**相同。在 Maven 或 Gradle 项目中，**调试: 调试主类…**
   （`debug.mainClass`）则会选择一个主类来调试。
3. 程序运行到断点时会停在那里：该行会被标记，
   [“调试”窗口](#the-debug-window)会打开，显示调用栈、变量和控制台。用“单步跳过”、
   “单步进入”和“单步跳出”逐步执行代码，用“开始 / 继续”运行到下一个断点，用“停止”结束
   会话。按键见
   [命令和菜单](#commands-and-menus)。

“开始 / 继续”对某个文件运行什么（例如测试、Web 应用的服务器或脚本），见侧边栏中**语言**下
各语言的页面。要以其他方式开始会话，例如从 launch.json 配置、已保存的运行配置或已在运行的
程序开始，请参阅[开始会话](/docs/debugging-sessions)。

当某个文件无法调试时，状态栏会说明原因以及该怎么做：Python
或 JavaScript 调试已关闭，没有为该 Python 解释器找到 debugpy，或者没有找到 vscode-js-debug 或 Node.js。

## “调试”窗口

![一个 Java 程序在 Shelf.java 中的断点处暂停，下方是“调试”工具窗口：调用栈、展开了 items 列表的变量树，以及控制台](/screenshots/features/debugging.png "在断点处暂停：“调试”窗口中的调用栈、变量和控制台。")

“调试”窗口包含线程和调用栈视图、可**设置值**的延迟加载变量树、**监视**、
[求值字段](/docs/debugging-values#evaluating-expressions)和
控制台。挂起时，每行后面会显示**行内值**，
悬停在变量上会显示它的值。
悬停在属性上会显示整个表达式：`p.x` 中的 `x` 显示的是
`p.x`，而不是名为 `x` 的变量。悬停在调用或索引处就会停止，因此
永远不会运行代码。

在“变量”和监视中，每一行的名称、值和类型都按当前编辑器主题像代码一样着色：字符串、数字、
`true`、`null` 和 `None` 这样的常量以及类型名称，列表或字典值的每个元素也是如此。无法求值的
监视会改为以红色斜体显示调试器的消息。

面板足够宽时，调用栈、变量和控制台并排显示；面板较窄时则上下堆叠。很深的调用栈先列出最上面的
50 个栈帧，你要求时再列出更多（[调用栈](/docs/debugging-values#the-call-stack)）。
控制台会自动换行显示长行。
每次启动时控制台会被清空，会话结束后仍会保留，其右键菜单中有**清除控制台**。在控制台中按
键位映射的查找键，或在任何位置使用**调试: 在控制台中查找**（`debug.findInConsole`），会在
控制台上方打开一个随输入即时搜索的查找栏：Enter 转到下一个匹配项，
Shift+Enter 转到上一个，再次运行该命令也会转到下一个匹配项。控制台保留最后 200,000 个字符；
较早的输出被丢弃时，“调试”窗口的状态行会说明这一点。

在启动前构建、会话启动或程序运行期间，“调试”窗口状态旁的旋转图标会一直转动；程序暂停时
（在断点、单步或“暂停”处）它会停下。“暂停”只对正在运行的程序有效，因此程序暂停、启动
或构建期间它会显示为灰色。在 Java 中，“暂停”会停止程序的所有线程，“继续”会恢复所有线程
（请参阅[Java 程序中的线程](/docs/java#threads-in-a-java-program)）。
附加到测试或构建运行的调试器无法使用**重启**（其工具提示会说明原因）；用*调试 → 附加*
启动的会话仍可重启。

### 会话在哪个运行时下运行

在该状态旁，“调试”窗口会显示被调试程序所用的运行时，与[“运行”窗口](/docs/run-debug#which-runtime-a-program-runs-under)
一样：Java 启动所用的 JDK、debugpy 运行脚本所用的 Python，或 JavaScript 启动所用的
Node.js。会话结束时该名称会清除。用*调试 → 附加*启动的会话不显示运行时，因为程序
已经在运行。

### “调试”窗口中的按键

开始会话或在断点处停止都不会把键盘焦点移到“调试”窗口：焦点留在编辑器中，光标位于
停止的行上。如果你关闭了“调试”窗口，停止时它会再次打开。

点击进入“调试”窗口后，单个按键即可控制会话，就像在
gdb 中一样：

| 按键 | 操作 |
| --- | --- |
| `c` | 开始或继续 |
| `p` | 暂停 |
| `n` | 单步跳过 |
| `s` | 单步进入 |
| `f` | 单步跳出（finish） |
| `u` | 运行到光标处 |
| `b` | [单步回退](/docs/debugging-values#stepping-backward) |
| Shift+C | [反向继续](/docs/debugging-values#stepping-backward) |
| Shift+K | 停止 |
| Shift+R | 重启 |

“停止”和“重启”需要按 Shift，因此在列表中误输入的 `k` 或 `r` 不会对程序
产生任何影响。在求值字段或控制台的输入字段中输入时，这些按键不起作用。
单步执行时焦点留在“调试”窗口中，因此你可以一次又一次地单步。
工具栏按钮的工具提示会同时显示它在你的键位映射中的按键和在“调试”窗口中的按键，
例如“单步跳过 (F10 · 在此窗口中：N)”。

### 调试控制台中的程序输入

被调试的 **Java**、**Python**、**JavaScript** 或 **Rust** 程序可以从调试控制台读取
标准输入，因此调用 `input()` 的 Python 程序会等待
在那里输入的一行。
该字段有两种作用，其提示文字会说明是哪一种：

- 程序**运行**时，Enter 会把该行发送给程序（空行
  也算）。
- 程序**暂停**时，Enter 会对表达式求值。

该字段接受你的键位映射中的编辑按键，与
[求值字段](/docs/debugging-values#typing-an-expression)相同。

要结束输入，可在该字段中按 `Ctrl+D`、使用控制台的右键菜单，或使用
*调试: 结束程序输入（EOF）*（`debug.endProgramInput`）。

在此模式下，Editora 自行启动程序，而不是交给
调试器启动，并在“停止”、“重启”、新的启动、启动失败或
关闭窗口时停止它。程序退出时，会话在其最后的输出之后结束，控制台会报告退出码。Python 程序的
输出不经缓冲，因此提示文字会在程序等待输入之前显示。几乎同时写入 stdout
和 stderr 的行可能以任意顺序出现。

它**默认开启**。开关**在调试控制台中运行被调试的程序（程序输入）** 位于
**设置 → 调试**的**被调试的程序**卡片上（也可以使用
*调试: 切换调试控制台中的程序输入*，
`debug.toggleProgramConsole`），从下次启动起生效。它适用于
启动的 Java 或 Rust 程序，以及在本机上启动的 Python 或 JavaScript 程序；远程主机上、WSL 中或
容器中的 Python 或 JavaScript 文件不受影响，附加的会话也不受影响。

紧挨其下的**改为在终端标签页中运行程序**会让该程序在
[终端](/docs/terminal#run-and-debug-programs-in-a-terminal)工具窗口的
标签页中运行，而不是在调试控制台中。对于会在屏幕上绘制内容、读取单个按键或询问密码的程序，
请使用它。程序的输出和输入随后都在该标签页中，标签页的标题为 *Debug: \<file\>*，程序结束后
仍会保留。调试控制台的第一行会给出该标签页的名称。程序退出仍会
结束会话，“停止”会结束程序。它默认关闭，并且需要打开
程序控制台开关。

开关关闭时，由调试器自行启动 Java 程序。这时输出很多的程序，其输出要在写入很久之后才会到达
控制台；会话会在最后的输出到达后才结束并显示退出行。在此之前，
“调试”窗口的状态显示为*程序已结束，输出仍在到达*。当程序在本机上运行时，在 Linux 和 macOS 上
控制台仍会报告程序的退出码。在 Windows 上，以及在远程主机上、WSL 中或容器中，它会
改为显示“程序已结束。”。JavaScript 程序的输出（包括
`process.stdout.write`）仍会到达控制台，但程序无法读取
输入。

### 调试控制台中的值和分组

调试控制台中的对象可以像在“变量”树中一样就地展开。以 ▸ 开头的行带有字段：点击它，或把光标
移到该行上并按 Enter，即可在其下方缩进显示这些字段。自身还有字段的字段也以同样方式
展开，再次点击会收起该值。这适用于：

- 程序暂停时在控制台中求值的表达式，任何调试器都可以。如果程序继续运行后
  调试器不再保有该值（java-debug 会遗忘它们），展开时会说明这一点。
- JavaScript 程序记录的对象（`console.log("user", user)`），前提是
  JavaScript 调试器自己报告了该调用：在浏览器中，以及附加到 Node.js 时。

当 JavaScript 调试器报告 `console.log` 时，还会显示：

- **分组。** `console.group()` 的各行缩进显示在其标签下，
  分组结束后，可以点击该标签折叠和展开。
  `console.groupCollapsed()` 分组在结束时会自动折叠。
- **来源。** 打印该行的文件和行号，显示在行文本之后
  （`app.js:12`）。点击它即可打开那一行。

由 Editora 启动的 Node.js 程序以文本形式显示自己的输出，因此
记录的对象在那里也显示为纯文本。要就地展开它们，请用 `--inspect` 启动
程序，并使用[附加到进程](/docs/debugging-sessions#attach-to-process)。
程序暂停时求值的表达式无论哪种方式都可以就地展开。

## 命令和菜单

每个调试器操作都是一个命令，因此都在命令面板中，也可以在“设置 → 键位映射”中为其
指定按键。

当某个文件因其调试器未安装而无法调试，而 Editora 可以安装它时，该文件会显示一个带有
**安装**按钮的横幅。
**调试: 显示调试适配器日志**（`debug.showAdapterLog`）会打开上一个会话的调试器写入错误输出的
内容；当会话因调试器退出而结束时，消息会指出是哪个调试器，并附上它的最后
几行输出。

**运行**菜单会将窗口无法使用的项显示为灰色，并在你指向该行时说明原因：

- 只适用于某些语言的行会注明这些语言：**调试主类 (Java)…**、
  **附加到远程 Delve (Go)…**、**监听 Xdebug (PHP)**、**在浏览器中调试 (JavaScript)…**、
  **切换方法断点 (Java)**。当前台是其他语言的文件或其他调试器的会话时，
  它会显示为灰色。没有可调试的文件也没有会话时，各启动行保持可用。
- 在调试器无法停止的文件中，断点相关的行显示为灰色。
- 会话运行期间，其调试器不提供的行显示为灰色：视调试器而定，包括智能
  单步进入、按指令单步、重启栈帧、反汇编、内存、已加载的
  源、模块和日志点。

| 操作 | 命令 | Emacs 按键 | 其他键位映射 |
| --- | --- | --- | --- |
| 开始 / 继续 | `debug.start` | `C-c C-d d` | CUA、Sublime Text、VS Code：F5；IntelliJ：Shift+F9 |
| 继续 | `debug.continue` | `C-c C-d c` | IntelliJ：F9 |
| 暂停 | `debug.pause` | `C-c C-d p` | CUA、VS Code：F6 |
| 停止 | `debug.stop` | `C-c C-d k` | CUA、Sublime Text、VS Code：Shift+F5；IntelliJ：Ctrl+F2 |
| 停止所有会话（[多个会话](/docs/debugging-sessions#several-sessions)） | `debug.stopAll` | （命令面板） | — |
| 重启 | `debug.restart` | `C-c C-d r` | CUA、Sublime Text、VS Code：Ctrl+Shift+F5；IntelliJ：Ctrl+F5 |
| 单步跳过 | `debug.stepOver` | `C-c C-d n` | CUA、Sublime Text、VS Code：F10；IntelliJ：F8 |
| 单步进入 | `debug.stepInto` | `C-c C-d i` | VS Code：F11；CUA、Sublime Text：暂停时为 F11（否则为全屏）；IntelliJ：F7 |
| 单步跳出 | `debug.stepOut` | `C-c C-d o` | CUA、Sublime Text、VS Code：Shift+F11；IntelliJ：Shift+F8 |
| 单步跳过 / 进入一条机器指令（[反汇编](/docs/debugging-threads#disassembly-and-memory)） | `debug.stepOverInstruction`、`debug.stepIntoInstruction` | （命令面板） | — |
| 运行到光标处 | `debug.runToCursor` | `C-c C-d u` | IntelliJ：Alt+F9 |
| 越过所有断点运行到光标处 | `debug.forceRunToCursor` | `C-c C-d S-u` | IntelliJ：Ctrl+Alt+F9 |
| 跳转到行 | `debug.jumpToLine` | `C-c C-d j` | — |
| 让“单步进入”跳过某个栈帧的代码（[不单步进入](/docs/debugging-values#dont-step-into)） | `debug.dontStepIntoFrame` | （命令面板） | — |
| [单步回退或反向继续](/docs/debugging-values#stepping-backward) | `debug.stepBack`、`debug.reverseContinue` | （命令面板） | — |
| 让 GDB 录制程序（[录制执行过程](/docs/debugging-values#stepping-backward)） | `debug.toggleRecording` | （命令面板） | — |
| 切换断点 | `debug.toggleBreakpoint` | `C-c C-b` | CUA、Sublime Text、VS Code：F9；IntelliJ：Ctrl+F8 |
| 切换临时断点 | `debug.toggleTemporaryBreakpoint` | `C-c C-d 1` | IntelliJ：Ctrl+Alt+Shift+F8 |
| 切换[记录断点](/docs/debugging-breakpoints#recording-breakpoints) | `debug.toggleRecordingBreakpoint` | （命令面板） | — |
| 切换方法断点（Java） | `debug.toggleMethodBreakpoint` | `C-c C-d S-m` | — |
| 切换字段监视点（Java） | `debug.toggleFieldWatchpoint` | `C-c C-d S-w` | — |
| 切换 [Lambda 断点](/docs/debugging-breakpoints#lambda-breakpoints)（Java、JavaScript、TypeScript） | `debug.toggleLambdaBreakpoint` | `C-c C-d S-l` | CUA、Sublime Text、VS Code：Shift+F9 |
| 切换[行内断点](/docs/debugging-breakpoints#inline-breakpoints)（JavaScript、TypeScript、Java） | `debug.toggleInlineBreakpoint` | （命令面板） | — |
| 编辑断点 | `debug.editBreakpoint` | `C-c C-d e` | — |
| 添加[日志点](/docs/debugging-breakpoints#logpoints) | `debug.addLogpoint` | `C-c C-d g` | — |
| 添加等待另一个断点的[触发式断点](/docs/debugging-breakpoints#triggered-breakpoints) | `debug.addTriggeredBreakpoint` | （命令面板） | — |
| 将光标所在行的断点放入[分组](/docs/debugging-breakpoints#breakpoint-groups) | `debug.moveBreakpointToGroup` | （命令面板） | — |
| 开启或关闭某个分组的断点 | `debug.toggleBreakpointGroup` | （命令面板） | — |
| [导出或导入断点](/docs/debugging-breakpoints#exporting-and-importing-breakpoints) | `debug.exportBreakpoints`、`debug.importBreakpoints` | （命令面板） | — |
| 选择异常断点 | `debug.toggleExceptionBreakpoints` | （命令面板） | — |
| 为异常过滤器设置[由调试器检查的条件](/docs/debugging-breakpoints#exception-filter-conditions) | `debug.exceptionFilterCondition` | （命令面板） | — |
| 在[你指定类型](/docs/debugging-breakpoints#exception-breakpoints-by-type)的异常处停止 | `debug.addExceptionBreakpoint` | （命令面板） | — |
| 再次显示[异常卡片](/docs/debugging-breakpoints#exception-card) | `debug.showException` | （命令面板） | — |
| 单独调试当前文件，与**调试文件**相同 | `debug.debugFile` | （命令面板） | — |
| 调试项目的主类 | `debug.mainClass` | （命令面板） | — |
| 调试光标所在的主类 | `debug.mainClassAtCaret` | （命令面板） | — |
| 调试已保存的运行配置 | `debug.config` | （命令面板） | — |
| 启动 [launch.json 配置](/docs/debugging-sessions#launchjson-configurations) | `debug.startConfiguration` | （命令面板） | — |
| 启动[复合配置](/docs/debugging-sessions#compounds) | `debug.startCompound` | （命令面板） | — |
| 创建或更改项目的复合配置 | `debug.editCompounds` | （命令面板） | — |
| 打开 [`debug-adapters.json`](/docs/debugging-adapters#debug-adapters-of-your-own) | `debug.editCustomAdapters` | （命令面板） | — |
| 通过构建工具调试 | `debug.viaBuild` | （命令面板） | — |
| 附加到正在运行的 JVM 或 Node.js | `debug.attach` | `C-c C-d a` | — |
| 附加到本机上的程序（[附加到进程](/docs/debugging-sessions#attach-to-process)） | `debug.attachToProcess` | （命令面板） | — |
| 附加到别处 gdbserver 下的程序（[附加到远程程序](/docs/debugging-sessions#attach-to-a-remote-program)） | `debug.attachRemote` | （命令面板） | — |
| 附加到无界面 Delve 下的 Go 程序（[附加到远程 Delve](/docs/debugging-sessions#attach-to-a-remote-go-program)） | `debug.attachRemoteGo` | （命令面板） | — |
| 再次附加到上一个地址 | `debug.reattach` | `C-c C-d S-a` | — |
| 打开[核心转储](/docs/debugging-sessions#opening-a-core-dump) | `debug.openCoreDump` | （命令面板） | — |
| [监听 Xdebug](/docs/php#debugging) | `debug.listenXdebug` | （命令面板） | — |
| 打开[求值窗口](/docs/debugging-values#the-evaluate-window) | `debug.evaluate` | `C-c C-d x` | IntelliJ：Alt+F8 |
| 转到“变量”中的[求值字段](/docs/debugging-values#the-evaluate-field-in-variables) | `debug.focusEvaluate` | （命令面板） | — |
| 将值固定到光标所在行（[固定值](/docs/debugging-values#pinned-values)） | `debug.pinValue` | （命令面板） | — |
| 取消固定光标所在行上的值 | `debug.unpinLine` | （命令面板） | — |
| 以十六进制显示数字 | `debug.toggleHex` | （命令面板） | — |
| 以另一种进制显示某个数字（[将值显示为](/docs/debugging-values#show-value-as)） | `debug.showSelectedAsHex`、`debug.showSelectedAsDecimal`、`debug.showSelectedAsBinary`、`debug.showSelectedAsOctal`、`debug.showSelectedAsCharacter`、`debug.showSelectedAsDefault` | （命令面板） | — |
| 不使用你的[类型渲染器](/docs/debugging-values#type-renderers)显示值 | `debug.muteRenderers` | （命令面板） | — |
| 显示所有线程（[线程视图](/docs/debugging-threads#threads-view)） | `debug.threads` | （命令面板） | — |
| 隐藏或列出 Go 运行时的 goroutine，或筛选它们（[Goroutine](/docs/go#goroutines)） | `debug.toggleRuntimeGoroutines`、`debug.filterGoroutines` | （命令面板） | — |
| 生成[线程转储](/docs/debugging-threads#thread-dump) | `debug.threadDump` | （命令面板） | — |
| 将所有线程的栈绘制为一棵树（[并行堆栈](/docs/debugging-threads#parallel-stacks)） | `debug.parallelStacks` | （命令面板） | — |
| 在之前的停止点之间后退或前进（[调试历史](/docs/debugging-threads#debug-history)） | `debug.historyBack`、`debug.historyForward` | （命令面板） | — |
| 列出会话的停止点 | `debug.showHistory` | （命令面板） | — |
| 显示[反汇编或内存视图](/docs/debugging-threads#disassembly-and-memory) | `debug.showDisassembly`、`debug.showMemory` | （命令面板） | — |
| 列出程序的[已加载的源或模块](/docs/debugging-threads#loaded-sources-and-modules) | `debug.loadedSources`、`debug.modules` | （命令面板） | — |
| 开启或关闭任意语言的调试器（Java 和 Firefox 的除外） | `debug.toggleAdapter` | （命令面板） | — |
| 设置适配器的路径 | `debug.setAdapterPath` | （命令面板） | — |
| 更改**设置 → 调试**中的某项设置 | `debug.changeSetting` | （命令面板） | — |

**Emacs 按键**一列是默认的 Emacs 键位映射；**其他键位映射**给出
CUA、Sublime Text、VS Code 和 IntelliJ IDEA 键位映射绑定的组合键（没有绑定时为
—）。在 macOS 上，它们大多用 ⌘ 代替 Ctrl；
[键绑定参考](/keybindings)列出了每个键位映射，
[调试器按键](/docs/keymaps#debugger-keys)对它们做了比较。

单步命令也是
“调试”窗口中的按钮，大多数调试器操作都在**运行**菜单中。
它的顶层有“开始 / 继续”、“调试主类”、“附加”、“停止”、“全部停止”
和“重启”。其余的在四个子菜单中：

- **启动和附加**：运行所选配置和调试所选配置（`run.selectedConfig`、`debug.selectedConfig`）、启动
  配置、启动复合配置、编辑复合配置、附加到进程、附加到
  远程程序、附加到远程 Delve、重新附加、打开核心转储、监听
  Xdebug、在浏览器中调试和附加到浏览器。
- **单步执行**：暂停、按行或按指令单步、智能单步进入
  （[Java](/docs/java#stepping-through-java-code)）、运行到光标处、强制运行到
  光标处、重启栈帧、不要单步进入此项，以及录制执行过程、单步回退
  和反向继续。
- **断点**：切换断点和其他类型的断点（包括
  日志点和触发式断点）、编辑断点、断点列表、
  分组、导出和导入、静音断点、异常断点以及
  添加异常断点。
- **调试器**：应用代码更改、求值、监视、固定值、
  十六进制值、静音类型渲染器、显示异常、调试历史、
  线程视图、线程转储、并行堆栈、已加载的源、模块、
  反汇编和内存视图，以及编辑调试适配器。

## 更多调试内容

调试器的其余部分有各自的页面：

- [调试会话与附加](/docs/debugging-sessions)：同时运行多个会话、launch.json 配置、复合配置、附加到正在运行的程序或远程程序，以及打开核心转储。
- [断点](/docs/debugging-breakpoints)：行断点、条件断点、日志点、临时断点、触发式断点、Lambda 断点、行内断点、方法断点、字段断点和异常断点，以及管理、分组和共享断点。
- [单步执行与查看值](/docs/debugging-values)：单步执行、运行到光标处和单步回退；“变量”树、监视、表达式求值以及查看值的各种方式。
- [线程、历史与内存](/docs/debugging-threads)：调试历史、线程视图、线程转储、并行堆栈、反汇编和内存、已加载的源以及没有文件的代码。
- [调试适配器与远程调试](/docs/debugging-adapters)：安装每种语言的调试适配器、添加你自己的调试器，以及在远程主机上、容器中或 WSL 中调试。

## 相关页面

要从 `.http` 文件发送 HTTP 请求，请参阅
[HTTP 客户端](/docs/http-client)。Maven、Gradle、npm、Cargo、Go、sbt、
Mill、Scala CLI、Clojure CLI、Leiningen 和 Babashka 任务，请参阅
[构建工具](/docs/build-tools)。在某个文件夹中的第一次构建（无论是否使用 wrapper）
都会先要求你[信任该文件夹](/docs/trusted-folders)，
因为构建会运行仓库提供的代码；只有 Go 构建不会
询问，因为 `go build` 从不运行模块的代码。
