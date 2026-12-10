---
title: Clojure
description: "clojure-lsp、使用 Clojure CLI、Leiningen 或 Babashka 运行 Clojure 文件，以及调试 Clojure。"
source: bbd802d6db58
---

Clojure 的代码智能来自 `clojure-lsp`；它使用 Clojure CLI、Leiningen 或 Babashka 运行文件，并在 Java 调试器上进行调试。

![编辑器中的 src/shelf/core.clj，ns 形式上有运行标记；“结构”工具窗口列出了 shelf.core 命名空间、items、checkout 和 parse-quantity 及其参数向量](/screenshots/docs/lang-clojure.png "Clojure 命名空间及其在“结构”工具窗口中的大纲。")

## 语言服务器

Clojure 服务器是 clojure-lsp。Editora 使用你 `PATH` 中的 `clojure-lsp`，
或者从服务器在 设置 → LSP 中的卡片、Clojure 文件上的横幅，或**安装: 语言服务器…** 安装它自己的
副本。安装的是适用于你所在平台的本机构建（x64 和 arm64 上的 Linux 和 macOS，x64 上的 Windows），
固定为某一个发行版，并根据其 SHA-256 进行校验。

它为 `.clj`、`.cljs`、`.cljc` 和 `.edn` 文件提供 clj-kondo 的诊断、
补全、悬停、转到定义、引用、重命名、代码操作、大纲和格式化。为了解析项目的依赖项，它会向项目
自己的工具请求类路径（`clojure -Spath`、`lein classpath`、
`bb print-deps` 或 `npx shadow-cljs classpath`），这些工具在 Editora 提供给所有语言服务器的
同一个 `PATH` 中查找。没有该工具时，它仍然可以处理项目自己的文件。在你尚未信任的文件夹中，
`project.clj`、
`build.boot`、`shadow-cljs.edn` 或 `.lsp/config.edn` 会让服务器等到你信任它
（请参阅[会加载项目构建的服务器](/docs/lsp#servers-that-load-a-projects-build)）。

每个项目根目录运行一个服务器：项目根目录是包含 `deps.edn`、`project.clj`、
`bb.edn`、`shadow-cljs.edn` 或 `build.boot` 的文件夹，否则是仓库。项目根目录中的任何一个这类
文件也会让[诊断](/docs/doctor)
期望 Clojure 服务器存在。

## 运行

<a id="running-clojure-files"></a>Clojure 文件使用三种工具之一运行，根据文件及其项目来选择，项目是指文件之上最近的包含 `deps.edn`、`project.clj` 或
`bb.edn` 的文件夹：

| 文件 | 运行方式 |
| --- | --- |
| `deps.edn` 项目中带有 `-main` 的命名空间 | 在项目文件夹中运行 `clojure -M -m my-app.core` |
| `project.clj` 项目中带有 `-main` 的命名空间 | 在项目文件夹中运行 `lein run -m my-app.core` |
| 不属于任何项目、带有 `-main` 的命名空间 | `clojure -M -m hello`，文件所在文件夹位于类路径上 |
| 其他任何 `.clj` 或 `.cljc` 文件 | 作为脚本：`clojure -M <file>`（或 `lein run -m clojure.main <file>`） |
| `.bb` 文件、`#!/usr/bin/env bb` 脚本，或只有 `bb.edn` 的项目中的任何文件 | `bb <file>` |

只有当命名空间的名称与其路径相符时（例如
`src/my_app/core.clj` 中的 `my-app.core`），它才会通过 `-m` 运行，这样工具才能在类路径上找到它。
位于 `src` 之外的命名空间会在运行时被添加到类路径中。同时有 `deps.edn` 和 `project.clj` 的项目
使用 Clojure CLI 运行。

在项目文件夹中运行会加载项目自己的文件，而这些文件可能会运行它们自己的代码：Leiningen 会对
`project.clj` 及其插件求值，`deps.edn` 别名可以添加 `-javaagent` 之类的 JVM 选项，Babashka
会读取 `bb.edn`。因此，在这类项目的文件上执行“运行”和“调试”时，会先要求你
[信任该文件夹](/docs/trusted-folders)，与该工具的
[任务窗口](/docs/build-tools#clojure)相同；拒绝则什么也不运行，如果此后你撤销了信任，“重新运行”
会再次询问。不属于任何项目的文件无需询问即可运行。

Clojure CLI 和 Leiningen 运行在设置中为构建和运行所选的 JDK 上。自 Clojure 1.10.1 起，CLI 会把
未捕获异常的堆栈跟踪写入临时文件，只打印摘要；“运行”会设置
`clojure.main.report=stderr`，因此完整的报告会出现在运行控制台中，其中的栈帧都是链接。

Editora 在你的 `PATH` 中查找 `clojure`、`lein` 和 `bb`。当文件所需的那个缺失时，“运行”会说明
这一点，而不会启动任何东西。在 Windows 上，Clojure CLI 最好在 WSL 下使用；请参阅
[在容器或 WSL 中运行](/docs/run-debug#running-in-a-container-or-wsl)。

Debian 和 Ubuntu 的 `clojure` 软件包（以及 Fedora 的）中的 `clojure` 命令
不是 Clojure CLI：它只启动 `clojure.main`，没有 `-M`、
没有 `deps.edn` 库，也没有别名。当你 `PATH` 中的 `clojure` 是它时，“运行”和“调试”会改为在
`java` 上用该软件包的 Clojure jar 和 `clojure.main` 启动文件（`java -cp <jar>:src clojure.main -m my-app.core`），
状态栏也会说明这一点。列出了库的 `deps.edn` 项目无法以这种方式运行，“运行”会说明需要安装什么。
诊断会在“构建工具”下标出这样的 `clojure`。要获得真正的 CLI，请按照
[Install Clojure](https://clojure.org/guides/install_clojure) 操作。

## 测试

Clojure 测试从 [Clojure CLI、Leiningen 或 Babashka
窗口](/docs/build-tools#clojure)运行，例如 `-M:test` 别名或 `lein test`。
它们的输出留在“输出”控制台中，因为
[测试结果](/docs/test-runner)窗口不读取 Clojure 测试运行器的输出，而且 Clojure 测试文件没有
针对每个测试的 ▶。

## 调试

Clojure 由与 Groovy 相同的内置调试器调试，无需安装任何东西。在 Clojure 文件上执行“调试”会
[像“运行”那样](#running)在
Clojure CLI 或 Leiningen 下运行它，在 Clojure 脚本运行配置上执行“调试”则使用该配置的文件、
参数、文件夹、环境、JDK 和 VM 参数。

- **断点**在命名空间的函数中以及脚本的顶层形式中都有效。Clojure 把
  `src/my_app/core.clj` 编译成以
  `core.clj` 作为源文件的类，断点正是借此找到它们的。
- **单步执行**会在你的代码中逐行前进，并跳过 Clojure 的运行时和 `clojure.core`。
- **栈帧**按 Clojure 为函数起的名称命名，例如
  `my-app.core/greet`（而不是类名 `my_app.core$greet`）。
- **变量**显示栈帧的局部变量，在会话期间它们在整个函数中都保持存活
  （`clojure.compiler.disable-locals-clearing`），因此局部变量在最后一次使用之后仍可读取。值显示
  为它的类，例如 `PersistentVector`；
  展开它可查看其字段。打印它时不会调用程序中的任何东西。
- **异常**：离开你的代码而未被捕获的异常会在抛出处停止，与 Groovy 一样默认开启。

Babashka 脚本无法调试：`bb` 是本机程序，没有可供调试器附加的 JVM。“调试”会说明这一点并且
什么也不运行；请运行该脚本，或在 Clojure CLI 下调试同样的代码。

调试器看到的是程序加载你的文件时它们被编译成的类。你在 REPL 中重新定义的函数会被再次编译成一个新
类，因此在重新定义之前设置的断点不会在其中停止，而在 REPL 中求值的代码没有可供停止的文件。
断点条件和日志消息、对表达式求值，以及在远程主机上调试尚不支持，与 Groovy 相同。
