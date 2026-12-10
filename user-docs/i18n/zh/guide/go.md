---
title: Go
description: "gopls、运行 Go 程序和测试，以及用 Delve 调试 Go：goroutine、测试和核心转储。"
source: 56b0e4955184
---

Go 的代码智能来自 `gopls`，用 `go` 命令运行和测试，
并用 Delve 调试。

## 语言服务器

Go 的语言服务器是 `gopls`。Editora 会在 PATH 中找到它，或者为你安装它；
见[语言服务器](/docs/lsp#servers-are-auto-detected-never-bundled)。

## 运行

**运行文件**（`file.run`：Emacs 键位映射中为 `C-c r`，VS Code 中为 Ctrl+Shift+B（macOS 上为 ⌘⇧B））会运行带有
`package main` 和 `func main()` 的 Go 文件。Editora 会保存该文件以及模块中
其他已编辑的 Go 文件，然后用 `go build` 把程序构建到其缓存
文件夹中，并在文件所在的文件夹中运行它：

- 模块（其文件夹或上级中有 `go.mod`）中的文件会构建其
  **包**，就像 `go run .` 那样。
- 不属于任何模块的文件会单独构建，就像 `go run file.go` 那样。

构建命令和程序的输出会流式显示在**运行**窗口中。
**文件: 带参数运行…**（`file.runWithArgs`）会询问程序的
参数；它们会为该文件保存，并用于之后的每次“运行文件”。
**重新运行上一次**会再次构建并运行它。Go 构建不会请你
[信任该文件夹](/docs/trusted-folders)。
[远程主机](/docs/remote)上的文件不能运行。

## 测试

在 `_test.go` 文件中，**运行光标处的测试**（`test.runAtCaret`）会构建
包的测试二进制文件（`go test -c`），并运行光标所在的测试函数
（`-test.run ^Name$ -test.v`）；光标不在测试函数中时，运行包的所有测试。
`Benchmark…` 函数会作为基准测试单独运行
（`-test.run ^$ -test.bench ^Name$`）。其输出进入“运行”窗口。
**重新运行上一次**会再次运行同一个测试。在 `_test.go` 文件上使用“运行文件”会运行
包的测试。

在 Go 模块中，**运行测试**（`test.run`）会运行 `go test -json ./...` 并填充
[测试结果](/docs/test-runner)窗口，在那里可以重新运行失败的
测试。调试测试的方法在[调试](#debugging)中介绍。

## 调试

Go 用 [Delve](https://github.com/go-delve/delve) 调试，这是
VS Code 的 Go 扩展所用的调试器。用**调试: 开始 / 继续**
（`debug.start`：Emacs 键位映射中为 `C-c C-d d`，VS Code、CUA 和
Sublime Text 键位映射中为 F5，IntelliJ IDEA 键位映射中为 Shift+F9（macOS 上为 ⌃D）），或用
编辑器右键菜单中的**调试文件**来调试 Go 文件：

- 模块（其文件夹或上级中有 `go.mod`）中的文件会调试其
  **包**，就像 `go run .` 运行它那样。
- 不属于任何模块的文件会单独调试，就像 `go run file.go` 运行它那样。
- 在 `_test.go` 文件中，“调试”和**调试光标处的测试**
  （`test.debugAtCaret`）会单独运行光标所在的测试函数
  （`Benchmark…` 函数会作为基准测试单独运行）；光标不在测试函数中时，运行
  包的所有测试。

**重新启动**会再次运行同一个程序或测试，无论那时光标
在哪里。用**文件: 带参数运行…**（`file.runWithArgs`）设置的参数
会传给程序或测试二进制文件。

Delve 会自己构建程序，关闭优化，使用
[Go 构建工具](/docs/build-tools)所运行的 `go`。它从磁盘上的文件构建，因此
“调试”和“重新启动”会先保存包中已编辑的 Go 文件。其构建输出放在
临时文件夹中，因此不会在你的包中留下 `__debug_bin` 文件。
程序的输出进入调试控制台。

- **断点**支持条件、命中次数和日志消息。只包含注释的行
  不能设置断点。
- **单步执行**、**变量**、**监视**、悬停值和行内值
  都可以使用。结构体、切片或映射会展开为其字段或元素。
- **goroutine 就是线程。** 调用栈的线程列表和
  [线程视图](/docs/debugging-threads#threads-view)会为每个 goroutine 命名，例如
  `[Go 6] main.restock.func1`。Delve 最多列出 1024 个 goroutine。列出哪些 goroutine 见
  [Goroutine](#goroutines)。
- **panic** 会让程序停在发生的位置。Delve 会自己做到这一点，
  因此 Go 没有可供选择的[异常断点](/docs/debugging-breakpoints#exception-breakpoints)。

![restock.go 暂停在第 16 行 restocked++ 处，位于 restock 启动的一个 goroutine 中，上面几行显示行内值，下方是“调试”窗口：线程视图列出程序的 goroutine，例如 [Go 1] sync.runtime_SemacquireWaitGroup、若干 runtime.gopark 以及挂起的 main.restock.func1，变量中有 w、mu、restocked 和 wg，控制台中是程序的输出](/screenshots/docs/debug-go-goroutines.png "停在某个 goroutine 中的 Go 程序：每个 goroutine 都是线程视图中的一个线程。")

[附加到进程](/docs/debugging-sessions#attach-to-process)会把 Delve 附加到
已在运行的 Go 程序上，支持 Linux 和 macOS。“停止”会让该程序继续运行。
[附加到远程 Delve](/docs/debugging-sessions#attach-to-a-remote-go-program) 可以调试另一台机器或
容器中在 Delve 无界面服务器（`dlv debug --headless --listen=:2345`）下运行的 Go 程序，
带有 `"mode": "remote"` 的 launch.json `go` 配置也可以。
[打开核心转储](/docs/debugging-sessions#opening-a-core-dump)会在 Delve 中打开崩溃的 Go 程序
留下的 core 文件。

### Goroutine

线程视图列出你的程序的 goroutine。运行时自己的 goroutine，例如
垃圾回收器的工作线程、finalizer 和 scavenger，会被省略。
在 pprof 标签下（`pprof.Do`）启动的 goroutine 会在名称中显示这些标签：
`[Go 20 job:resize-0] main.worker`。

在线程视图中右键单击可以使用：

- **隐藏运行时 Goroutine**（`debug.toggleRuntimeGoroutines`）：取消勾选即可
  重新列出运行时的 goroutine。
- **筛选 Goroutine…**（`debug.filterGoroutines`）：只列出
  Delve 自己的过滤器保留的 goroutine，例如 `-with label job=*`、
  `-without go runtime.*` 或 `-with user`。留空则列出所有 goroutine。

两者都会立即作用于正在运行的程序，并会被保存。过滤器可能会排除
程序停止时所在的 goroutine。

**设置 → 调试**中的 **Go goroutine** 包含相同的选项：
**隐藏运行时 goroutine**（开启）、**名称中的 pprof 标签**（`*` 表示所有
标签，或者要显示的键，例如 `job, region`；留空则不显示，从
下一个会话开始生效）以及 **Goroutine 筛选器**。

## 安装 Delve

Delve 不随附。Editora 按以下顺序查找 `dlv`：**设置 → 调试**中
**Go (Delve)** 卡片上的设置，然后是 PATH，再然后是 `go install` 放置它的位置
（`$GOBIN`、`$GOPATH/bin` 或 `~/go/bin`），因此在 Editora 运行期间安装的 Delve
也能被找到。卡片上的**安装…** 会运行
`go install github.com/go-delve/delve/cmd/dlv@latest`，这需要 Go。没有
Delve 时，“调试”会提示*未找到 Delve (dlv)*，并说明如何获取它。卡片上的
开关**启用 Go 调试 (Delve)** 默认开启，
[诊断](/docs/doctor)也会检查 Delve。
