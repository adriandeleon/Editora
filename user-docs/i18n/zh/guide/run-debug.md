---
title: 运行程序
description: "从边栏运行文件、运行项目的主类，并保存运行配置，可在本地、远程主机或容器中运行。"
source: 831d3358d5ac
---

本页介绍如何运行程序以及保存运行配置。断点、单步执行和“调试”窗口见[调试](/docs/debugging)，
某种语言特有的内容见侧边栏中**语言**下该语言的页面。

## 运行文件

即使关闭了[语言服务](/docs/lsp)，你也可以运行单文件 Java 程序、Python、Node.js、Deno 和 Shell
脚本，Groovy、Kotlin、Clojure、Scala、PHP、Ruby、Elixir、PowerShell 和 Dart 文件，以及 C、C++、
Go 和 Rust 程序。可运行文件的边栏中会出现绿色的 ▶：

- **Java 紧凑源文件**（JEP 512，带有顶层 `void main` 的 `.java`），或带有
  `java --source 25+` shebang 的无扩展名 Java 文件，
- **单文件 Java 程序**：Maven 或 Gradle 项目之外、第一个类带有
  `static void main(String[] args)` 的 `.java`。▶ 位于该 `main` 上，“运行文件”会用源码启动器
  （`java Hello.java`）运行该文件，它会先在内存中编译。`public` 的 main 可在 JDK 11 或更高版本上
  运行；非 `public` 的需要 JDK 25。启动器运行文件中的第一个类，因此后面的类中的 `main` 不会获得
  ▶。在 Maven 或 Gradle 项目中，类的 `main` 会改为通过构建运行，从它自己的 ▶ 启动（见
  [运行项目的主类](#running-a-projects-main-class)），
- **Python** 脚本（▶ 位于 `if __name__ == "__main__"` 守卫上，两边顺序任意、引号任意，或写在括号中；
  见[Python 脚本](/docs/python#running)），
- **JavaScript 或 TypeScript** 文件（`.js`、`.mjs`、`.cjs`、`.ts`、`.mts`、
  `.cts`），或 shebang 指定 `node` 的脚本（见
  [Node.js 脚本](/docs/javascript-typescript#running)）。在 **Deno** 项目中（文件上方最近的、带有
  `deno.json` 或 `deno.jsonc` 的文件夹），文件会在该文件夹中用 `deno run --allow-all` 运行，
  测试文件则用 `deno test` 运行，
- **Shell** 脚本：`.sh`、`.bash`、`.zsh`、`.ksh` 以及其他 Shell 类型，或 shebang 指定某个
  Shell 的文件（见[Shell 脚本](/docs/shell#running)）。Shell 读取而非运行的启动文件，例如
  `.bashrc`、`.profile`、`.zshrc`、`.bash_logout`、`.xinitrc` 和 `.envrc`，不会获得 ▶。
- **Groovy** 脚本或类（`.groovy`）：有 `static void main` 时 ▶ 位于其上，否则位于第一行。见
  [Groovy 脚本](/docs/groovy#running)。
- **Kotlin** 脚本（`.kts`、`.main.kts`），▶ 位于第一行；或带有顶层 `fun main` 的 `.kt`
  文件，▶ 位于该行。见[Kotlin 文件](/docs/kotlin#running)。
- **Clojure** 文件（`.clj`、`.cljc`、`.bb`，或带有 `clojure` 或 `bb` shebang 的脚本）：
  有 `(defn -main` 时 ▶ 位于其上，否则位于第一行。EDN 文件（`deps.edn` 之类）、`project.clj` 和
  ClojureScript（`.cljs`）不会获得 ▶。见[Clojure 文件](/docs/clojure#running)。
- **Scala** 程序：▶ 位于 `@main def`、`object … extends App` 或对象的
  `def main(args: Array[String])` 上，以及 `.sc` 脚本的第一行。构建定义（`build.sbt`、`build.mill`、`build.sc`）
  没有 ▶。见[Scala 文件](/docs/scala#running)。
- 含有自身代码的 **PHP** 脚本、Web 应用的 `index.php`、Laravel 的 `artisan`（▶ 位于第一行），
  或 PHPUnit 测试文件（▶ 位于其类上）。只含类的文件没有 ▶。见[PHP 文件](/docs/php#running)。
- **Ruby** 脚本、RSpec 或 Minitest 文件，或 Rails 或 Rack 应用的入口，例如 `config.ru`。
  只含类、模块和方法的文件没有 ▶。见[Ruby 文件](/docs/ruby#running)。
- **Elixir** 测试文件（`…_test.exs`，▶ 位于其 `defmodule` 上）或脚本（`.exs`，▶ 位于第一行）：
  在 Mix 项目中用 `mix test` 或 `mix run`，项目之外用 `elixir file`。模块（`.ex`）没有 ▶。见
  [Elixir](/docs/elixir#running)。
- **PowerShell** 脚本（`.ps1`），▶ 位于第一行，用 `pwsh` 运行。模块（`.psm1`）或数据文件
  （`.psd1`）没有 ▶。见[PowerShell](/docs/powershell#running)。
- **C、C++、Go 或 Rust** 程序：带有 `main` 的单独 C 或 C++ 文件，或 CMake 或 Make 项目中的此类
  文件；`package main` 的 Go 文件（或 Go 测试文件）；带有 `main` 的 Cargo 包中的 Rust 文件。
  “运行文件”会像[调试文件](/docs/debugging#start-debugging)一样构建它（单独的 C 文件用 `cc -g -O0`，
  否则用项目自己的构建），并在“运行”控制台中运行程序，显示其输出和退出码。
- 带有顶层 `main` 的 **Dart** 文件，用 `dart run` 运行，在 Flutter 应用中用
  `flutter run` 运行。见[Dart](/docs/dart#running)。

点击 ▶、使用右键菜单中的*运行文件*，或按**运行文件**的快捷键
（`file.run`：Emacs 中为 `C-c r`，VS Code 中为 Ctrl+Shift+B）。输出会流式显示到**运行**工具窗口
（`M-9`），该窗口接受 **stdin**，因此控制台式程序可以正常工作。双击**堆栈跟踪行**即可跳转到对应的
文件和行：Java、Kotlin、Groovy、Scala 和 Clojure 代码的 JVM 栈帧
（以及 Clojure 自己的 `at my-app.core/f (core.clj:4)`）、Python 和 Node 栈帧，以及
`deploy.sh: line 12: …` 这样的 Shell 错误。Node 栈帧或 `tsc` 错误还会打开到对应的列，
ES 模块的 `file://` 路径和带空格的路径也一样。
对 Python 来说，这涵盖任何文件的回溯栈帧（包括没有 `.py`
扩展名的脚本）、警告以及 pytest、mypy 或 Ruff 输出中的 `app.py:12:` 位置，
以及 pdb 的 `> app.py(12)` 行；`<stdin>` 和 `<frozen …>` 栈帧没有可打开的文件。

控制台的第一行以暗淡样式显示，是启动脚本或测试运行的命令：运行的是哪个解释器、带什么选项、
针对哪个文件。

![边栏 __main__ 守卫上带有绿色运行箭头的 hello.py，下方的“运行”工具窗口显示 Python 3.13 运行时标签、“进程已结束，退出码 0”、暗淡的命令行以及脚本的输出](/screenshots/docs/run-file.png "运行后的 Python 脚本：边栏中的 ▶、运行时标签，以及输出上方的命令行。")

控制台会解读程序输出的终端代码：颜色以主题的颜色绘制，回车（`\r`）会重写当前行，
因此进度条始终保持在一行上，`clear` 会清空控制台。其他光标代码会被丢弃。“停止”会结束程序
及其启动的所有内容，随后控制台会显示**已停止**。在 macOS 和 Linux 上，在本机启动的 Python 或
Node.js 程序（以及 npm、pnpm、yarn 或 bun）会先收到 Ctrl-C（SIGINT），以便进行清理
（Python 程序的 `finally` 块和 `atexit` 处理程序会运行），只有过了片刻仍在运行时才会被结束。

控制台保留最新的输出。当程序输出的速度快于控制台的显示速度时，会跳过一些行（程序从不会因此
变慢），但最后一屏始终是完整的，控制台也会说明有输出被跳过。当控制台达到大小上限时，它会丢弃
最旧的输出，并在顶部说明这一点。控制台标题栏中的**结束输入**，或在空输入框中按
`Ctrl+D`，会关闭程序的输入，这样逐行读取直到输入结束的循环就能结束（*运行: 结束程序输入*，
`run.endInput`）。

程序运行期间，“运行”窗口的状态旁会有一个小**旋转图标**在转动，从启动（包括配置的启动前命令）
开始，直到程序退出、被停止或启动失败，这样输出很少的脚本也不会看起来像卡住了。工具窗口栏上的
“运行”按钮会在其图标上显示同样的旋转图标，这样即使“运行”窗口已关闭或其位置被另一个窗口占据，
也能看出有运行仍在进行。

### 程序在哪个运行时下运行

“运行”窗口会在状态旁列出程序运行所用的运行时：
**Java 25.0.4 (Temurin)**、**Python 3.13.5**、**Node.js 24.18.1**、
**Groovy 5.1.3 (Java 25.0.4)**、**Kotlin 2.4.21 (Java 25.0.4)**、**Clojure CLI 1.12.6.1673**、
**Leiningen 2.13.0**、**Babashka 1.13.226**、**Scala CLI 1.18.0 (Scala 3.9.0)**、**Bash 5.2.37** 或 **GNU Make 4.4.1**。
当 JDK 指明了发行版时，Java 运行时还会显示其发行版（Temurin、Corretto、Zulu、GraalVM CE 等）。
将鼠标悬停在名称上可查看运行时自己的版本文本，对于 Java 还会显示 JDK 的文件夹。

该名称来自本次运行所启动的那个程序本身，在运行的文件夹中、以运行的环境询问得到。因此它显示的是
运行配置的 JDK、虚拟环境的
`python`、pyenv 选定的版本，以及远程主机或容器自己的运行时，而不是你 PATH 中排在第一的那个。
它在启动片刻后出现（程序不会等待它），在程序退出后仍然保留，并被下一次运行替换。普通的
`sh` 脚本和编译后的程序不显示运行时，配置的启动前命令也不显示。

在“运行”、“测试”或“构建”控制台中点击的 **Java** 栈帧由语言服务器解析，因此依赖项或 JDK 内部的
栈帧会打开其源码，而不是报告“未找到”。你自己代码中的栈帧照常打开，服务器无法定位的内容以及所有
非 Java 的堆栈跟踪则由文件名匹配处理。

用 `file.runWithArgs` 为每个文件传递**程序参数**（跨运行记住，并由调试器复用），
并用 `run.rerun` 重复上一次运行。即使另一个标签页在前面，重新运行也会先保存它要运行的文件。
*运行: 在输出中查找*（`run.findInOutput`）会在“运行”控制台上方打开查找栏，并高亮显示每个匹配项。

日志输出会像终端显示的那样逐部分着色：时间戳、级别、进程 ID、线程、记录器、消息中提到的异常，
以及堆栈跟踪的栈帧及其 `File.java:12` 位置。
Spring Boot、Logback、Log4j、java.util.logging 和 Python 的 `logging` 格式按原样读取；
程序自己着色的行保留其自身的颜色。
**筛选**按钮（漏斗图标）或*运行: 筛选输出*
（`run.filterOutput`）会在控制台上方打开[服务器日志查看器](/docs/log-viewer)的筛选栏：
最低级别、要显示的行的模式以及要隐藏的行的模式。ERROR 行会保留其堆栈跟踪，在设置筛选期间到达的
输出会在到达时被筛选。关闭筛选栏即可再次看到全部内容。
参数的拆分方式与 Shell 相同：给含空格的参数加上引号（`"two words"` 或 `'two words'`），
在空格、引号或反斜杠前加反斜杠可保留该字符（`O\'Brien`）。在双引号内，`\"`
和 `\\` 是转义；反斜杠位于其他任何字符之前时会保留，因此像 `C:\tools\x.exe` 这样的
Windows 路径会按输入保留。未闭合的引号会以一条消息停止运行，而不是把该行剩余部分合并为一个参数。
参数中的 `$NAME` 按原样传递。
Java 紧凑源文件需要 JDK 25 或更高版本；单文件程序需要上面提到的 JDK。Editora 会在运行前检查
它所选的确切启动器，无扩展名的 shebang 可以要求更新的源码版本。

运行 Java 的 JDK 是项目自己指定的 JDK，否则是
**设置 → 构建工具 → 默认 JDK**，否则是 `PATH` 中的 `java`。项目在 `.sdkmanrc` 中指定它；
安装了 [jkit](/docs/build-tools#jkit) 时也可以在 `jkit.toml`、`.tool-versions` 或
`.java-version` 中指定；在受信任的文件夹中还可以在
`.editora/settings.json` 中指定（见
[项目的 JDK](/docs/build-tools#the-projects-jdk-maven-gradle-sbt-and-graalvm)）。
无论是 Maven 项目，还是没有 Maven 或 Gradle 的 Java 文件或文件夹，运行、调试、Maven 类路径解析、
Maven 任务和启动前步骤都使用该 JDK，Java 语言服务器也针对它构建。已安装的 JDK 会从常见的平台位置和
常用的版本管理器中发现。运行配置的 **JDK** 字段可以继承这一选择，也可以为单个配置覆盖它。
更改后的默认 JDK 会立即传给正在运行的语言服务器，无需重启。

### 带跟踪运行

**运行: 带跟踪运行**（`run.trace`，也位于“运行”菜单和 Shell 脚本的编辑器右键菜单中）
会用 `-x` 运行当前 Shell 脚本，并保留 shebang 的解释器。在 bash 下，每条命令在运行前都会连同其
文件和行号一起打印：

```
+/home/me/deploy.sh:12: tar czf site.tgz public
```

双击跟踪行即可打开该行。跟踪行以暗淡样式显示，而不是作为错误显示。由 `sh` 或 `dash`
运行的脚本也会被跟踪，但其跟踪行不带文件和行号，因为这些 Shell 无法打印它们。zsh 脚本和其他
语言的脚本无法跟踪。

要跟踪[运行配置](#run-configurations)，请在其**解释器选项**中加入 `-x`；跟踪行同样会链接到其源码。

### 在远程主机上运行

[远程文件夹](/docs/remote)中的文件会在其主机上运行，前提是该主机
[可以运行命令](/docs/remote#allowing-a-host-to-run-commands)；否则，启动时“运行”会说明这一点。
远程功能处于 Beta 阶段。这包括对文件执行“运行”、Java 项目的主类（边栏 ▶、*运行主类*或已保存的配置，
类路径由主机的 `jdtls` 或 Maven 提供），以及远程项目的脚本、make 和 npm 配置。Shell 脚本在其
shebang 指定的解释器下运行（在主机上查找），“带跟踪运行”在那里也可用；上面描述的
`read -p` 提示仅在本地运行时显示。输出、输入和“停止”的工作方式与本地运行相同，通过同一 SSH
连接进行；远程项目根目录中的 makefile 会像在本地一样显示运行配置工具栏。配置的工作目录是主机上的
文件夹。

使用主机自己的 `java`，或在“设置 → 远程”中为该主机设置的 **JDK 主目录**。你本地的默认 JDK
和配置的 JDK 覆盖是本机上的路径，因此不会发送到主机。

Python 脚本或配置在配置的**解释器**、为项目选择的解释器，或主机上项目的 venv
（那里的 `.venv`、`venv`、`env` 或 `.env` 文件夹）下运行。如果都没有，则使用“设置 → 远程 → 此主机”
中主机的**用于运行和测试的 Python**（见[远程文件（SFTP）](/docs/remote#what-runs-on-the-host)），
然后是 **设置 → LSP → Python** 中的 **Python 解释器**（当它是普通的命令名而非本机上的路径时），
然后是主机的 `python3`。`PYTHONPATH` 会包含项目根目录及其 `src/` 文件夹；主机自己的
`PYTHONPATH` 不会保留，因为 Editora 不知道它。“停止”会立即结束远程程序，不会像本地 Python
程序那样先发送 Ctrl-C。

Node.js 脚本在主机上从其包文件夹运行，即主机上它上方最近的带有 `package.json` 的文件夹，与本地
一样。在容器和 WSL 中也是如此。主机上的 `.nvmrc` 或 `.node-version` 会从主机的 nvm 中选取其
Node.js（见[Node.js 脚本](/docs/javascript-typescript#running)）。

本机上的项目也可以在主机上运行：将配置的**运行位置**设为某个[部署](/docs/deployments)，Editora
会在每次运行前把项目中更改的内容复制到主机上的一个文件夹，然后在那里运行程序。

### 在容器或 WSL 中运行

其工具[在容器中运行](/docs/remote#tools-in-a-container)的项目，或在 Windows 上
[在 WSL 发行版中运行](/docs/remote#tools-in-wsl-windows)的项目，会在那里运行其程序：对文件执行
“运行”、主类以及每种运行配置，使用容器或发行版中的 `java`、解释器和环境。输出、输入和“停止”的
工作方式与本地运行相同，“停止”会结束程序在内部启动的内容。文件以它们在内部的名称传递，配置的
绝对工作目录会被视为那里的文件夹。容器和 WSL 是[远程文件（SFTP）](/docs/remote)的一部分，该功能
处于 Beta 阶段。

Python 脚本像在远程主机上一样选择解释器：配置的**解释器**、项目选定的解释器，或项目的 venv
（在容器或发行版内创建，按其在内部的路径指定），否则使用在内部找到的 `python3`。“停止”会立即
结束它，与在远程主机上一样。

## 运行项目的主类

除了单个文件之外，**运行: 运行主类…**（`run.mainClass`）和
**调试: 调试主类…**（`debug.mainClass`）可以选择当前文件所在 **Maven 或 Gradle 项目**中的
任意主类，并在“运行”控制台中运行它，或带断点调试它。每个
`public static void main` 旁的边栏中也会出现绿色的 ▶，编辑器右键菜单还提供
*运行 '….main()'* 和*调试 '….main()'*（**调试: 调试光标处的主类**，
`debug.mainClassAtCaret`）。

**运行: 运行光标处的上下文**（`run.context`；IntelliJ 键位映射中为 Ctrl+Shift+F10，macOS 上为
⌃⇧R）会运行光标所在的内容：光标处的测试（光标位于测试类声明上方时运行整个测试类），否则像其 ▶
那样运行该类的 `main`，否则运行该文件。两者都没有的 Java 类会说明这一点。

其下有两条路径，会自动选择：

- 设置了 **Java 语言服务器**时，Editora 会向它查询项目的主类和已解析的类路径。这是快速的、覆盖整个
  项目的路径，也是唯一能调试的路径。在你尚未信任的文件夹中，服务器在不加载构建的情况下运行，
  因此它只知道 JDK 的类和项目的源码（见
  [会加载项目构建的服务器](/docs/lsp#servers-that-load-a-projects-build)）。
- 没有它时，普通的**运行**会回退到**构建工具**：Maven 解析类路径
  （`compile dependency:build-classpath`）并运行该文件的
  `main`，Gradle 则委托给其 `run` 任务，在 Spring Boot 项目中委托给 `bootRun`。在多模块 Maven
  构建中，回退路径会通过各 pom 的 `<modules>` 找到模块所在的 reactor（向下一级的聚合器，或没有
  自己 pom 的 `modules/` 文件夹，也算在内；搜索从不离开打开的项目），并且当根 pom 列出该模块时，
  用 `-pl <module> -am` 从根目录运行，这样依赖于未安装的同级模块的子模块仍能运行。reactor 不包含的
  模块会单独构建，以“Could not find the selected project in the reactor”失败的构建会针对该模块单独
  重试；“运行”控制台会说明运行的是哪种模式。Maven 窗口中勾选的配置文件和标志会被追加（其
  *Reactor* 开关除外：回退路径自己决定这一点）。它运行的 Maven 就是 Maven 窗口运行的那个
  （信任后为 `./mvnw`，否则为命令覆盖，再否则为 `PATH` 中的 `mvn`），在“运行”控制台中运行：
  其输出流式显示在那里，“停止”会结束它，它运行期间会拒绝第二次运行。失败时，状态会引用
  Maven 的第一行 `[ERROR]`。程序的类路径只包含 compile 和 runtime 作用域；`src/test`
  下的类会获得测试类路径。程序在默认 JDK 的 `java` 上运行；没有选择时，在
  `$JAVA_HOME/bin/java`（Maven 编译所用的那个）上运行，只有在没有
  `JAVA_HOME` 时才使用 `PATH` 中的 `java`。

回退路径在解析类路径的过程中会进行编译；而在本机上的 Maven 或 Gradle 项目中，语言服务器路径也会
**先构建**：Maven 的 `compile`（`src/test` 下的类为 `test-compile`）或 Gradle 的
`compileJava`（`compileTestJava`）会在启动前于“运行”或“调试”控制台中运行，通过信任后的项目
包装器、命令覆盖或 `PATH` 中的工具运行。当根 pom 列出该模块时，Maven 编译会用
`-pl <module> -am` 从 reactor 根目录构建，否则单独构建该模块，并且与回退路径一样带上 Maven 窗口中
勾选的配置文件和标志。构建失败会中止启动，因此新克隆的项目不会因
`ClassNotFoundException` 而停止，编辑过的文件也绝不会运行之前的二进制文件。要跳过这次构建，请在
**设置 → 构建工具** 中关闭**运行和调试前构建**（默认开启）；自带
[启动前步骤](#a-step-before-the-launch)的运行配置会保留该步骤，不会构建两次。未经构建就运行的
启动在 JVM 找不到主类时会打印一条构建提示。

## 运行测试

在 Editora 能运行其测试的语言中，测试文件里的每个测试旁都有一个 ▶。**运行光标处的测试**
（`test.runAtCaret`）运行光标所在的测试，**调试光标处的测试**（`test.debugAtCaret`）调试它，
**运行测试**（`test.run`）运行构建工具的测试任务。结果会填入
[测试结果](/docs/test-runner)窗口，每个测试一行，可以重新运行、调试或打开。侧边栏中**语言**下每种
语言的页面会说明它运行哪些测试框架。

## 运行配置

运行配置保存某样东西的启动方式：名称、要启动的内容、**程序参数**、**VM 参数**、**环境变量**、
可选的 **JDK 覆盖**，以及工作目录。

运行配置属于某个[项目](/docs/workspace#projects)：每个项目窗口都有自己的列表。“无项目”窗口没有
运行配置；在那里，脚本或紧凑 Java 文件从其边栏 ▶ 或 **文件: 运行**
（`file.run`）运行，如[运行文件](#running-files)中所述。

**环境变量**接受 `KEY=value` 键值对，引号和转义方式与
[程序参数](#running-files)相同。值中的 `$NAME` 和 `${NAME}` 会展开为该变量：同一字段中更早设置的
变量，否则为程序原本就会获得的环境，因此 `PATH=/opt/tools/bin:$PATH` 会向真正的
`PATH` 添加一个文件夹。单引号会让 `$` 保持原样。在远程项目中，未在该字段中更早设置的变量会按原样
传给主机。

不带 `=` 的条目 `@path` 会加载一个 **`.env` 文件**，与 VS Code 的 `envFile` 相同：
`@.env`，或在路径含空格时加引号写成 `"@config/dev env/.env"`。
相对路径相对于配置的工作目录。该文件每行一个 `NAME=value`，读取方式与 dotenv 工具相同：

- 空行和以 `#` 开头的行会被跳过，名称前的 `export` 会被去掉；
- 单引号中的值按原样取用；
- 双引号中的值会展开 `$NAME` 和 `${NAME}`，并把 `\n`、`\t`、
  `\"` 和 `\\` 视为转义；
- 不带引号的值在 ` #` 注释处结束，会去除首尾空白，并展开 `$NAME` 和
  `${NAME}`。

名称会展开为文件或字段中更早设置的变量，否则为程序原本就会获得的环境。文件中的变量在该条目所在的
位置设置，因此后面的 `NAME=value` 会覆盖其中的变量，并可以用
`$NAME` 引用它：`@.env DEBUG=1` 保留文件中的值，但打开 `DEBUG`。文件无法读取时，“运行”和“调试”
会在启动前停止，状态栏会指出配置和文件，例如*运行配置“API”：无法读取环境文件 /home/me/api/.env*。

相对的**工作目录**相对于项目根目录，留空表示项目根目录，但 Python 脚本例外：它在脚本自己的文件夹中
运行，与其边栏 ▶ 相同。相对的脚本路径同样相对于项目根目录，无论工作目录是什么。
“运行”会指出不存在的工作目录或脚本，并打开该配置，定位到需要修正的字段。

**运行位置**选择配置在哪里运行：**本机**，或项目的某个
[部署](/docs/deployments)，即运行前项目会被复制到的 SSH 主机上的一个文件夹。旁边的 **部署…**
会打开该列表。

### 配置可以启动什么

在项目的**运行配置**窗口中选择一个**类型**：

| 类型 | 启动内容 |
| --- | --- |
| Java 主类 | 项目中的 `main`，通过语言服务器或构建工具启动 |
| Spring Boot 应用 | Spring Boot 应用程序的 `main`，像 Java 主类那样运行，带有其活动配置文件并开启实时数据（见[Spring Boot](/docs/spring-boot#running-a-spring-boot-app)） |
| Python 脚本 | 用项目的 Python 运行的 `.py` 文件（见[Python 脚本](/docs/python#running)） |
| Python 模块 | 按名称运行的模块，与 `python -m app.main` 相同，从项目根目录运行 |
| Shell 脚本 | 用其 shebang 指定的解释器（或 `bash`）运行的脚本，除非设置了**解释器** |
| Node.js 脚本 | 在 Node.js 下运行的 `.js` 或 `.ts` 文件 |
| Groovy 脚本 | 用 `groovy` 在配置的 JDK 上运行的 `.groovy` 文件；其 VM 参数进入 `JAVA_OPTS` |
| Kotlin 文件 | 用 `kotlinc -script` 运行的 `.kts` 脚本，或编译后用 `java -jar` 运行的 `.kt` 程序，均在配置的 JDK 上 |
| Clojure 脚本 | 用[“运行文件”所选的工具](/docs/clojure#running)在配置的 JDK 上运行的 Clojure 文件；其 VM 参数传给程序的 JVM（Clojure CLI 用 `-J` 参数，Leiningen 用 `JVM_OPTS`） |
| Scala (Scala CLI) | 用 Scala CLI 在配置的 JDK 上运行的 `.scala` 或 `.sc` 文件；其 VM 参数以 `--java-opt` 传递 |
| C 程序 / C++ 程序 | 按“调试”的方式构建的 C 或 C++ 文件：通过其 CMake 或 Make 项目，或用 `cc` 或 `c++` 单独构建该文件 |
| Go 程序 | Go 文件所在的包（在模块之外则为单个文件）；测试文件会运行其所有测试 |
| Rust 程序 (Cargo) | Rust 文件所在的 Cargo 包；测试文件会运行其所有测试 |
| Dart 程序 (dart 或 flutter) | 用 `dart run` 运行的 Dart 文件，在 Flutter 应用中用 `flutter run`，与[运行文件](/docs/dart#running)的运行方式相同 |
| Make 目标 | makefile 中的一个目标 |
| npm 脚本 | `package.json` 中的一个命名脚本，用项目的包管理器运行 |

C、C++、Go、Rust 或 Dart 配置指定一个源文件，并像“调试”那样构建它，然后“运行”在“运行”控制台
（或终端标签页）中启动程序，“调试”则在 CodeLLDB（当 C 和 C++ 调试器为 GDB 时则为 GDB）、Delve 或
Dart SDK 的调试器下启动它。两者都使用配置的参数、环境变量、工作目录和启动前步骤；留空的工作目录就是
“调试”为该文件使用的文件夹。这些配置只在本机上构建和运行，不能在远程主机、容器中或部署上运行；对非
`main` 包的 Go 文件执行“运行”时，会说明该文件没有可运行的程序。

表单**只显示所选类型使用的字段**。Java 主类没有“脚本 / 目标”字段；Python、Node.js、Shell、Make
或 npm 配置没有“主类”“模块”“VM 参数”或“JDK”，而 Groovy、Clojure 或 Scala 配置在这些字段中只保留
“VM 参数”和“JDK”。隐藏的字段会保留其值，因此切换类型再切换回来不会丢失任何内容。Python、
Node.js、Shell、Groovy、Clojure 或 Scala 文件可以通过“脚本 / 目标”旁的 **浏览…** 选择；
项目内的脚本会以相对于项目根目录的路径保存。没有工作目录的 Clojure 配置会在其项目的文件夹中运行。
对于 npm 配置，**浏览…** 会改为列出 `package.json` 中的脚本。

Java 主类配置在**主类**旁有 **浏览…**：选择一个
`.java` 文件，就会填入其完全限定类名，因此
`src/main/java/test/App.java` 会得到 test.App。该名称来自文件声明的 `main`
方法，否则来自文件的包名和文件名。仍命名为“新建配置”或以之前启动的类命名的配置，会以新类重新
命名；你输入的名称会保留。

**Node.js 脚本**配置有**脚本**、**Node.js 选项**（例如
`--max-old-space-size=4096`）、**Node.js**、程序参数和环境变量。**Node.js** 留空时，会按“运行”的
方式选取（见[Node.js 脚本](/docs/javascript-typescript#running)），留空的工作目录是包文件夹，
即最近的带有 `package.json` 的文件夹。不存在的 **Node.js** 路径会以一条指出该路径的消息停止运行，
并打开该配置以便你修正。**启动前**可以先运行一条命令，例如 `npm run build`。

**npm 脚本**配置运行 `<manager> run <name>`，其参数放在
`--` 之后。包管理器就是项目所用的那个（npm、pnpm、yarn 或 bun），与
[包脚本](/docs/build-tools#npm-and-other-package-managers)窗口中相同，因此 pnpm 工作区成员也运行
pnpm。“设置 → 构建工具”中设置的 npm 命令仅在它指定的正是同一个包管理器，或是包装脚本时才适用。
包脚本还会运行其 `pre` 和 `post` 脚本，因此对 npm 配置执行“运行”和“调试”时，会先请你
[信任该文件夹](/docs/trusted-folders)，与“包脚本”窗口一样；拒绝则什么都不运行。

Shell 配置还有**解释器**和**解释器选项**。留空时由脚本的 shebang 决定（见
[Shell 脚本](/docs/shell#running)）；设置后它们会替换 shebang，例如 `/opt/homebrew/bin/bash` 配合
`-eu`。只设置选项时会保留 shebang 的解释器，并替换其选项。

Python 脚本或模块配置也有这两个字段。**解释器**为此配置指定 Python（可以使用相对于项目根目录的
路径，例如 `.venv-311/bin/python`）；留空时由项目的 Python 运行，其选择方式见
[Python 脚本](/docs/python#running)。**解释器选项**放在解释器和脚本之间，例如
`-X dev -W error`。Python 模块配置在“脚本 / 目标”中填写模块名，即
`python -m` 之后的部分（例如 app.main）。

脚本和 make 配置**不需要语言服务器**。
除 Shell 脚本和 Make 目标之外的每种类型都可以调试：Java、Python 脚本和模块、Node.js 脚本、
npm 脚本、Groovy、Kotlin、Clojure、Scala、C、C++、Go、Rust 和 Dart。Node.js 或 npm 配置会按
“运行”启动它的方式调试，使用相同的 Node.js、包管理器、文件夹和环境（见
[调试 JavaScript 和 TypeScript](/docs/javascript-typescript#debugging)）。
暂不支持调试远程项目的 Node.js 或 npm 配置。对其他任何类型执行“调试”都会说明这一点。对于 Shell
配置，它会提示打开其 Bash 脚本并[在那里调试](/docs/shell#debugging)，或使用
[带跟踪运行](#run-with-trace)。

### 工具栏选择器

工具栏上有一个配置下拉框，旁边是**运行**、**调试**和**停止**；你的选择会在重启后保留。下拉框的
最后一项是 **编辑配置…**，它会打开单独的“运行配置”窗口，并已选中你之前选择的配置。同一窗口也可以
通过 **运行: 编辑运行配置…**（`run.editConfigs`）打开。

没有选择配置时，下拉框会改为显示上一次运行，例如在边栏中点击 ▶ 之后显示*HelloApp（上次运行）*，
其**运行**按钮会再次启动它，与 **运行: 重新运行上一次**（`run.rerun`）相同。用
**运行: 保存运行配置…** 保存它即可保留。

启动文件或配置时，总会打开**运行**工具窗口并使其获得焦点。如果该进程已在运行，“运行”会重新显示
其现有的控制台，而不是用一条忙碌消息遮住有用的输出。

该组只在你可以启动某些东西的项目窗口中出现：项目*内部*有 Maven、Gradle、npm、Cargo 或 Go 构建
文件，或项目根目录中有 makefile。只要你已保存过任何配置，该组就会始终可见，因为配置只需要一个
`main` 方法，而普通的 Java 文件夹就可以包含一个。无论哪种情况，命令面板中的命令在任何项目中都
可用。“无项目”窗口从不显示该组，其中的运行配置命令会提示你打开一个项目。

每个配置还会**成为一条真正的命令**，因此它会按名称出现在命令面板中，并可以在“设置 → 键位映射”
中指定自己的快捷键，与已保存的[键盘宏](/docs/macros)和
[外部工具](/docs/external-tools)相同。

### 启动前的步骤

配置可以指定一条先运行的命令，例如构建或代码生成步骤。
**非零退出码会中止启动**，因此绝不会意外运行过时的二进制文件。该步骤在配置的工作目录中运行；
对于工作目录留空的 Python 脚本，它在项目根目录中运行。Java 配置的步骤始终在其项目根目录中运行，
无论工作目录是什么，因为它通常是一次构建。

该步骤可以指定构建工具而不是程序：`maven:compile` 或
`gradle:compileJava` 会通过项目自己的 Maven 或 Gradle（信任后为其包装器，否则为命令覆盖，再否则为
`PATH` 中的工具）运行该目标或任务，并在运行时解析，因此当你的 Maven 位置变化时，已保存的配置不会
固定一条过时的命令。由[新建 Maven 项目](/docs/maven#new-maven-project)生成的项目会存储 `maven:compile`，
并将工作目录留空，即项目根目录。已保存的 Java 配置会在其项目名（pom 的
`artifactId`）或其主类源文件所属的模块中构建和运行，无论运行时哪个文件处于活动状态。
自带步骤的 Java 配置在启动前会运行该步骤，而不是自动构建。

### 在终端标签页中运行

配置的**控制台**选项 **在终端标签页中运行** 会在
[终端](/docs/terminal#run-and-debug-programs-in-a-terminal)工具窗口中运行其程序，而不是在“运行”
控制台中。适用于在屏幕上绘制界面、读取单个按键或询问密码的程序，这些程序需要真正的终端。
它适用于每种类型，可在本机、项目的主机以及其容器或 WSL 发行版中使用。

- **启动前的步骤**仍会先在“运行”控制台中运行。
- **标签页**以配置命名。程序结束后，标签页会保留，角落中显示程序的退出码，状态栏也会给出退出码。
  程序运行时关闭标签页会先询问。
- **“运行”控制台自己的工具不适用。** 堆栈跟踪链接、运行时标签、“结束输入”和“停止”都属于控制台。
  “重新运行”会重复上一次使用控制台的运行，因此在终端运行之后，它在下一次控制台运行之前不可用。

### 与团队共享

| 操作 | 命令 |
| --- | --- |
| 将它们写入项目 | `run.exportConfigs` |
| 将项目中的配置合并回来 | `run.importConfigs` |

**将配置导出到项目**会把它们写入项目中的
`.editora/run-configurations.json`，在那里可以与项目的[已提交设置](/docs/workspace)一起提交。
**导入**会**按名称**将它们合并回来，因此导入两次不会产生重复，同事的编辑会更新配置，而不是使其
加倍。

#### 文件包含的内容

“导出”会写入窗口中的每个配置以及项目的[部署](/docs/deployments#sharing-them)，并替换该文件。
它是普通的 JSON，每个配置一个对象：

```json
{
  "configurations": [
    {
      "name": "App",
      "type": "java",
      "mainClass": "com.example.App",
      "args": "--port 8080",
      "vmArgs": "-Xmx512m",
      "env": "LOG_LEVEL=debug",
      "beforeLaunch": "maven:compile"
    },
    {
      "name": "serve.py",
      "type": "python",
      "target": "scripts/serve.py",
      "workingDir": ""
    }
  ]
}
```

`type` 可以是 `java`、`python`、`python-module`、`shell`、`make`、`npm`、`node`、
`groovy`、`kotlin`、`scala`、`clojure`、`c`、`cpp`、`go`、`rust` 或 `dart`。省略的字段为空，
空字段表示上文所述的默认值。`target` 和
`workingDir` 中的相对路径相对于项目根目录。

提交之前：

- **机器路径也会随之传播。** JDK（`jdkHome`）、解释器或 Node.js
  路径（`interpreter`），或部署的密钥文件，会按你设置的原样写入，因此只存在于你电脑上的路径在
  同事那里会失败。将这些留空即可使用每台机器的默认值。Python 解释器也可以是相对于项目根目录的
  路径，例如 `.venv/bin/python`。
- **环境变量的值按输入原样写入。** 不要在共享的配置中放入机密信息。
- **无法读取的文件视为空。** 手动编辑导致 JSON 损坏时，“导入”会说没有共享的配置，而不会指出错误。
  未知的键会被忽略。

### 创建和编辑

**运行配置**窗口（`run.editConfigs`，或工具栏下拉框中的 **编辑配置…**）是用于该列表的主从式
编辑器，
**运行: 保存运行配置…** 可以从命令面板创建一个配置；
**运行: 运行配置…** 运行一个配置，**运行: 删除运行配置…** 删除一个配置。

![“运行配置”窗口，列表中有一个 hello.py 条目及其表单：名称、类型（Python 脚本）、脚本、解释器、解释器选项、程序参数、工作目录、环境变量、启动前、控制台和运行位置](/screenshots/docs/run-configurations.png "“添加”从打开的文件开始：这里是一个根据 hello.py 预先填写的 Python 脚本配置。")

**添加**（`run.addConfig`）从你正在查看的文件开始，而不是从空白条目开始。对于当前的 Python、Node.js
或 Shell 脚本，它会为该脚本添加一个该类型的配置，以文件命名；C、C++、Go 或 Rust 文件也会获得其类型
的配置。当 makefile 在前面时，“添加”会创建一个 **Make 目标** 配置，当 `package.json` 在前面时则
创建一个 **npm 脚本** 配置，每个都设为在该文件的文件夹中运行。尚未保存的 Python、Shell、Node.js、
Groovy、Kotlin、Scala 或 Clojure 文件也会获得其类型的配置，而没有任何类型可以启动的文件（笔记、
C# 文件）会获得一个 Java 配置。**类型**框会为每种类型显示其文件在标签页和项目树中所带的图标。
对于 Java 文件，它会根据当前 Java 文件（或你的 Gradle 构建以
`mainClass`、`mainClass.set(…)` 或旧式 `mainClassName` 声明的类）预填主类，以该类命名配置，
并把光标放在仍需你填写的字段中。从同一个文件添加两次会得到“App”和“App (2)”，而不是两个同名条目。

**运行: 保存运行配置…** 会保存当前 Java 文件的主类，或当前的 Python、Node.js 或 Shell 脚本，以及
该文件的程序参数。对于脚本，“添加”和“保存”会把其边栏 ▶ 运行它时所用的文件夹写入**工作目录**，
这样配置的运行方式与 ▶ 完全相同。当该文件夹是项目根目录时，以及对于从其包文件夹运行的 Node.js
脚本，该字段留空。

运行**不完整**的配置会在需要填写的字段处打开其表单，而不是只指出问题、让你自己去找。VM 参数和
环境变量同时适用于“运行”和“调试”。在脚本配置运行之前，如果该脚本在任何标签页中有未保存的编辑，
Editora 会先保存它。

已保存的配置不依赖于哪个标签页在前面：项目中任何打开的 Java 文件都可以，只有在没有这样的文件时
才会报错。
