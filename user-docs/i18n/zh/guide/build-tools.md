---
title: 构建工具
description: "Maven、npm、Cargo、Go、Gradle、sbt、Mill、Scala CLI、Clojure CLI、Leiningen 和 Babashka 各有一个 IntelliJ 风格的任务工具窗口，输出流式显示到共享的“输出”控制台。"
source: 3e07b8f857c6
---

每个检测到的构建工具都有自己的**任务工具窗口**（当存在该工具的标记文件时会出现其工具窗口栏按钮，
默认停靠在右侧）：一棵可浏览的树，列出该工具的目标（goal）、脚本或构建目标（target），并带有一个
迷你工具栏（运行 / 重新加载 / 停止 / 自定义运行…）。
双击或按 Enter 运行任务，输出会流式显示到共享的**输出**窗口，该窗口**每个工具一个标签页**
（首次运行时创建，运行时选中），因此同时运行的两个构建会保留在不同的标签页中，而不会交错在一起。
命令面板中也提供一个可搜索的操作弹出框
（`<tool>.showActions`，例如 *Maven: 显示操作*）。`tool.<tool>` 打开
任务窗口；`tool.buildOutput` 打开“输出”控制台。此功能**默认开启**，每个工具在找到其标记文件
之前都不会起作用。

该控制台承载的不仅是构建输出。除了每个构建工具一个标签页之外，它还有一个用于
[失败的 GitHub Actions 日志](/docs/github)的 **CI** 标签页，以及 **Git** 和 **GitHub** 标签页，
记录 Editora 代你运行的 `git` / `gh` 命令，每条都附有其输出、退出码和耗时。

构建运行期间，其状态旁和其标签页标题中会有一个旋转图标在转动，因此即使构建在你没有查看的标签页中，
也能看出它正在运行；克隆流式进行时，**Git** 标签页也会旋转。在**测试结果**中，旋转图标还涵盖第一个
测试报告结果之前的编译步骤。

| 工具 | 标记文件 | 操作 |
| --- | --- | --- |
| Maven | `pom.xml` | 生命周期阶段、配置文件（三态：关闭、`-P`、`-P!id`，并附带激活每个配置文件的条件）、每个插件绑定的目标及其完整目标列表、模块中的 *Reactor* 开关、构建文件位于根目录之下时的*项目*部分，以及*自定义运行…* |
| npm（**包脚本**窗口） | `package.json` | 每个 `scripts` 名称一个条目，外加 `install` / `ci` |
| Cargo | `Cargo.toml` | 标准子命令、`[[bin]]` / `[[example]]` 目标，以及 `--release` 开关 |
| Go | `go.mod` / `go.work` | 作用于整个模块的标准子命令 |
| Gradle | `build.gradle[.kts]` | 常用任务，外加*加载所有任务…* |
| sbt | `build.sbt` | 常用任务（`compile`、`test`、`run`、`clean`、`package`、…），外加*加载所有任务…*：每个子项目的 `compile`、`test` 和 `run` |
| Mill | `build.mill`（或 Mill 0.x 的 `build.sc`） | `__.compile`、`__.test`、`clean` 和 `resolve _`，外加*加载所有任务…*：每个模块的 `compile` 和 `run`，以及每个测试模块 |
| Scala CLI | `project.scala` | 作用于项目文件夹的 `compile`、`run`、`test`、`package`、`fmt` 和 `clean` |
| Clojure CLI | `deps.edn` | 会运行某些内容的别名（`-M:test`、`-X:build`、`-T:build`），外加准备（`-P`）、`deps tree`、`deps list` 和类路径 |
| Leiningen | `project.clj` | `run`、`test`、`check`、`compile`、`jar`、`uberjar`、`install`、`deps`、`clean` |
| Babashka | `bb.edn` | `:tasks` 中的每个任务（`bb run <task>`），外加 `bb tasks` |

Maven、Gradle 和 Mill 优先使用项目自己的 `./mvnw` / `./gradlew` /
`./mill` 启动器，否则回退到 `PATH` 中的 `mvn` / `gradle` / `mill`。sbt
从你的 `PATH` 运行 `sbt`，Scala CLI 运行 `scala-cli`；sbt 将每个任务作为一条批处理命令运行
（`sbt compile`），在 sbt 2 中这会在后台启动 sbt 的服务器，并为下一个任务保留它。*加载所有任务…* 会
运行该工具一次以列出构建（`sbt projects`、`mill resolve __.compile`），第一次会花一些时间。
`package.json` 项目使用其自己的包管理器（npm、pnpm、yarn 或 bun）；见
[npm 和其他包管理器](#npm-and-other-package-managers)。

构建运行的是仓库提供的代码，以你的权限运行，范围超出你所选的任务：随仓库附带的
`./mvnw`、`./gradlew` 或 `./mill`，pom 的插件和 `.mvn/` 下的文件，每个 Gradle 构建脚本，sbt 的
`build.sbt` 和 `project/` 以及 Mill 的 `build.mill`（构建会编译并运行的 Scala 代码），
Leiningen 的 `project.clj` 及其插件，Babashka 任务的 `:init` 和
`:depends`，`deps.edn` 别名添加的 JVM 选项（例如 `-javaagent`），
Cargo 的 `build.rs` 脚本和过程宏，Scala CLI 编译时运行的宏和编译器插件，以及 npm 的 `pre` 和
`post` 脚本、安装钩子和仓库通过 `.yarnrc.yml` 的 `yarnPath` 附带的 yarn。因此，在你尚未信任的
文件夹中，**任何类型的第一次构建**都会询问一次，无论它运行的是仓库的启动器，还是你自己的
`mvn`、`sbt`、`mill`、`lein`、`cargo` 或 `npm`。**工作区信任**提示会列出它找到的内容：
启动器脚本、pom 的插件坐标（前八个，然后是“以及另外 *n* 个”）、`.mvn/` 文件、Gradle 构建脚本、
带有 `mill-build/` 元构建的 sbt 和 Mill 构建文件、启动器选项文件
（`.jvmopts`、`.sbtopts`、`.mill-jvm-opts`、`.lein-classpath`）、Cargo 和包管理器设置
（`.cargo/config.toml`、`rust-toolchain.toml`、
`.npmrc`、`.yarnrc.yml`、`.pnpmfile.cjs`），以及替换构建命令的项目
`.editora/settings.json` 及其设置的命令。信任会针对附带包装器的文件夹（否则为打开的项目）及其内部
的文件夹记住；模块绝不会悄悄地覆盖上一级的脚本。任务窗口的标题栏会显示**已信任**或**尚未信任**，
以及一个**撤销**按钮。同样的问题也出现在*加载所有任务…*、测试结果、运行和调试前的构建、对
Leiningen、`deps.edn`、`bb.edn` 或 Scala CLI 项目或者 sbt 或 Mill 构建中的文件执行“运行”和
“调试”、npm [运行配置](/docs/run-debug#what-a-configuration-can-launch)，以及 Maven 的类路径
回退之前。拒绝会取消运行；不会改为运行更安静的替代方式。可在
[受信任的文件夹](/docs/trusted-folders)中查看或撤销信任。只有 Go 构建不会询问：`go build` 从不运行
模块的代码，而 `go run` 和 `go test` 运行它，是因为那正是你选择的任务。

在 **设置 → 构建工具 → 默认 JDK** 下选择 Maven 使用的 JDK。
选择器会在标准平台位置中，并通过 SDKMAN、asdf、mise、Jabba 和 JetBrains 管理的安装来查找已安装的
JDK；**系统默认**会继续使用 `JAVA_HOME` / `PATH`。该选择会把
`JAVA_HOME` 和对应的 `java` 可执行文件同时提供给 Maven 任务、Maven 类路径解析、Java 运行和调试
以及启动前命令，同一 JDK 也会运行 sbt、Mill、Scala CLI 以及 Scala 的运行和调试、
[新建 Maven 项目](/docs/maven#new-maven-project)向导的 Maven，以及
[Maven `pom.xml` 服务器](/docs/xml#pomxml-and-the-maven-server)。
没有构建工具的 Java 文件（零散文件，或没有
`pom.xml` 或 Gradle 构建的项目文件夹）也在它上面运行和调试，它也是
[Java 语言服务器](/docs/java#language-server)的默认 JDK：服务器针对它构建这些文件、从它显示 JDK
源码，并在它上面运行 Gradle 导入。使用**系统默认**时，它们使用 `PATH` 中的 `java`。更改后的
默认 JDK 会立即传给正在运行的语言服务器，无需重启。
已保存的运行配置可以为单个项目或单次启动覆盖它。使用
**系统默认**且没有 `JAVA_HOME` 时，Maven 运行所启动的程序会使用 `PATH` 中的
`java`，它可能不是 Maven 编译所用的版本。
Java 运行配置的启动前命令在项目根目录中运行，无论配置的工作目录是什么，因此 `mvn compile` 或
`gradle classes` 步骤能找到构建文件。

## 项目的 JDK、Maven、Gradle、sbt 和 GraalVM

项目可以指定自己的 JDK、Maven、Gradle、sbt 和 GraalVM，这样每个打开它的人都会用相同的版本构建。
Editora 会读取它们，对每个工具按以下顺序：

1. **Editora 的项目设置**（`.editora/settings.json` 中的 `toolchain`），
   仅在[受信任的文件夹](/docs/trusted-folders)中应用。
2. **项目的文件**，按 [jkit](https://jkit-project.dev/) 读取它们的方式：`jkit.toml`
   （或 `.jkit.toml`），否则是 `.sdkmanrc`、`.tool-versions`（asdf、mise）和 `.java-version`
   合在一起。安装了 jkit 时，Editora 会直接询问 jkit（`jkit status`），这样编辑器、你的 Shell 和 CI
   的结果一致；没有 jkit 时，Editora 读取 `.sdkmanrc`。
3. 你自己在设置中的选择（上面的**默认 JDK**），否则是 `PATH`。

以这种方式找到的 JDK 会运行 Java 的运行和调试、Maven 和 Gradle 构建以及 Java 语言服务器；当项目
没有包装器时，找到的 Maven、Gradle 或 sbt 会运行该项目的构建。版本会在 jkit 和 SDKMAN 安装的内容
以及机器上的其他所有 JDK 中匹配。当项目指定的版本尚未安装时，状态行会提示一次；
**Java 工具链: 安装项目所需的工具**（`toolchain.installProjectTools`）会用 `jkit sync` 安装它。

**Java 工具链: 设置项目 JDK…**（以及 Maven、Gradle、sbt、GraalVM）会选择一个安装，并询问把选择
保存在哪里：`jkit.toml`（由 `jkit pin` 写入，jkit 在任何地方都会读取）、`.sdkmanrc` 或 Editora 的
项目设置。新的
`jkit.toml` 会对 jkit 接管该文件夹的 `.sdkmanrc`、`.tool-versions` 和
`.java-version`，因此它们所做的固定会先复制到其中。
选择 **我自己的（设置中的）** 会从这三处移除项目的选择。

### jkit

[jkit](https://jkit-project.dev/) 可以安装和切换 JDK、Maven、Gradle 和 sbt。Editora 通过其
`--json` 输出来驱动它：每个 jkit 命令都在命令面板的 **Java 工具链** 下，以及
**工具 ▸ Java 工具链** 中。它们在“无项目”窗口以及找到 Maven、Gradle、sbt、Mill、Scala CLI 或
Clojure 构建的项目中可用；在其他项目中显示为灰色。

| 命令 | jkit |
| --- | --- |
| 用 jkit 安装 JDK / GraalVM / Maven / Gradle / sbt… | `jkit search`、`jkit install` |
| 用 jkit 同步项目 | `jkit sync`（先进行一次试运行；jkit 无法验证的构建只有在你同意时才安装） |
| 显示 jkit 状态 | `jkit status`：每个工具的固定版本、它选中的内容以及 jkit 的提示 |
| 升级 jkit 的安装 | `jkit upgrade`（每个已安装版本的最新构建） |
| 显示 jkit 的安装… / 设置 jkit 的默认版本… / 移除 jkit 的一项安装… | `jkit list`、`jkit use --global`、`jkit remove` |
| 移除较旧的 jkit 构建… | `jkit prune` |
| jkit 设置… / 设置 jkit 的默认 JDK 或 GraalVM 供应商… / 切换 jkit 在 cd 时自动切换 | `jkit config` |
| 检查 jkit 设置（和网络） | `jkit doctor` |
| 将 jkit 添加到我的 Shell… | `jkit hook --install` |
| 更新 jkit | `jkit self-update` |

**设置 → 构建工具 → jkit** 设置 jkit 程序（留空则在
`PATH` 中查找 `jkit`），显示是否找到它，并链接到 **jkit 设置…** 和
**检查设置**。jkit 自己的设置（默认供应商、在 `cd` 时切换）位于 jkit 的
`~/.jkit/config.toml` 中；由环境变量设置的值在那里优先，会显示出来但无法更改。[诊断](/docs/doctor)
的“构建工具”部分有一行 jkit，显示 `jkit doctor` 发现的第一个问题。
Editora 的设置和 **更新 jkit** 需要 jkit 0.4.0 或更高版本；较旧的 jkit 会提示这一点。

在[远程项目](/docs/remote#allowing-a-host-to-run-commands)中，Maven、Gradle、npm、Cargo 和 Go 的
构建和测试运行会在主机上启动，通过同一 SSH 连接进行，输出和“停止”与本地构建相同（“输出”控制台
不接受输入：构建不是交互式的）。包装器会在主机上查找，Java 是主机自己的（或在“设置 → 远程”中为该
主机设置的 **JDK 主目录**），绝不是本地的默认 JDK。在那里还可以为每台主机设置 **Maven** 命令，
就在 JDK 主目录旁边，适用于 `PATH` 找到的 `mvn` 不对或根本找不到的主机。

其工具[在容器中运行](/docs/remote#tools-in-a-container)的项目，或在 Windows 上
[在 WSL 发行版中运行](/docs/remote#tools-in-wsl-windows)的项目，也会以同样的方式在那里运行其构建和
测试，使用在内部找到的包装器、Java 和环境。在那里运行的包装器是 POSIX 的 `./mvnw` 或
`./gradlew`，即使 Editora 本身在 Windows 上运行也是如此。

发现过程直接解析标记文件，不调用 Shell，也不引入新的依赖，因此它是即时且离线的。可在
**设置 → 构建工具** 下逐个开启或关闭。

那里每个工具的卡片都有一个带 **浏览…** 的**命令覆盖**字段，以及一行**已检测到**，显示项目没有
包装器时运行所用的程序：覆盖的命令，否则是该工具自己的命令。例如 *mvn：已找到（/usr/bin/mvn）* 或
*gradle：未找到*。拼错的覆盖仍会被保存；该行会显示它未找到。在其下方，**项目**会说明当前文件所在的
项目是否使用该工具，对于 Maven 和 Gradle，还会说明构建它时实际运行的是哪个程序：
*./mvnw（已信任）*、*./mvnw（尚未信任）*、*PATH 中的 mvn*，或覆盖的命令。
[诊断](/docs/doctor)的“构建工具”部分也会给出同样的信息。该工具关闭时，命令行会显示为灰色。

同一页面上有**运行和调试前构建**（开启）：在 Maven 或 Gradle 项目中，“运行”、
**调试: 调试主类…** 以及对运行配置执行“调试”时，会先用构建工具编译（`compile` 或
`compileJava`，`src/test` 下的类则用测试变体），如
[运行项目的主类](/docs/run-debug#running-a-projects-main-class)中所述。
自带启动前步骤的运行配置会改为运行该步骤。
关闭它后，“运行”会启动 `target/classes` 中现有的内容，而“调试”会用 Java 语言服务器构建。

对文件执行“调试”（Java 文件中的 **调试: 开始 / 继续**，或边栏中的“调试” ▶）始终使用 Java 语言
服务器构建，并在出现编译错误时停止。在 Gradle 项目中，语言服务器会把其类写入项目文件夹中的
`bin/`，因此请把 `bin/` 加入你的 `.gitignore`。它为导入而启动的 Gradle 守护进程在空闲 10 分钟后
停止。

## Clojure

`deps.edn` 会获得一个 **Clojure CLI** 任务窗口。带有 `:main-opts` 的别名
列为 `-M:<alias>`，带有 `:exec-fn` 的列为 `-X:<alias>`，只有
`:ns-default` 的则作为工具列为 `-T:<alias>`；只添加依赖或路径的别名本身不运行任何内容，不会列出。
随后是 CLI 自己的命令：下载依赖（`clojure -P`）、打印依赖树和列表，以及打印类路径。

`project.clj` 会获得一个带有常用 `lein` 任务的 **Leiningen** 窗口。
`project.clj` 是 Clojure 代码，因此不会读取其别名及其插件的任务；请用 *自定义运行…* 运行它们。

`bb.edn` 会获得一个 **Babashka** 窗口，按文件顺序为其 `:tasks` 中的每个任务列出一个条目，
以 `bb run <task>` 运行。私有任务（名称以 `-` 开头）会被省略，与 `bb tasks` 的做法相同。

这三个工具从你的 `PATH` 运行 `clojure`、`lein` 和 `bb`，或运行其设置卡片中的命令覆盖。它们的
测试任务会流式输出到“输出”控制台；“测试结果”窗口不读取 Clojure 测试运行器的输出。运行和调试单个
Clojure 文件的内容见[Clojure 文件](/docs/clojure#running)。

## npm 和其他包管理器

`package.json` 的脚本位于**包脚本**工具窗口中
（`tool.npm`）。每一行显示一个脚本的名称；将鼠标悬停在上面可查看它运行的命令。双击或按 Enter
运行一个脚本。脚本以
`<manager> run <name>` 运行，其中包管理器是项目所用的那个：

1. `package.json` 的 `packageManager` 字段（例如 `"pnpm@9.12.0"`）；
2. 否则看锁文件：`pnpm-lock.yaml` → pnpm，`yarn.lock` → yarn，`bun`
   锁文件 → bun；
3. 否则为 npm。

在**工作区**（monorepo）中，成员包没有自己的锁文件，因此 Editora 会向上查找带有 `packageManager`
字段、锁文件或 `pnpm-workspace.yaml` 的工作区根目录，并在项目根目录处停止。因此 pnpm 工作区的成员
运行的是 pnpm 而不是 npm，也绝不会被提供
`npm install`。从成员中执行的 `install` 在成员的文件夹中运行；pnpm、yarn 和 npm 7 或更高版本
会自己找到工作区根目录。npm 类型的运行配置使用同一个包管理器。

其命令有 **包脚本: 显示操作**（`npm.showActions`）、
**包脚本: 运行自定义任务…**（`npm.runCustom`）、**包脚本: 停止**（`npm.stop`）、
**包脚本: 重新运行上一个**（`npm.rerunLast`）和
**包脚本: 刷新 package.json**（`npm.refresh`）。**视图: 切换包脚本**
（`view.toggleNpmSupport`）会开启或关闭该窗口、其操作弹出框及其“输出”标签页。

**设置 → 构建工具** 中的 **Node.js** 卡片位于 npm 卡片正上方，其中有 **Node.js** 字段：用于
“运行”、npm 脚本、“调试”、语言服务器和 HTTP 脚本的 Node.js。留空时，Editora 使用 `PATH` 中的
`node`。当 nvm 中有项目的 `.nvmrc` 或 `.node-version` 所指定的版本时，它们优先于该字段（见
[运行哪个 Node.js](/docs/javascript-typescript#running)）。即使 JavaScript 调试已关闭，也可以编辑
该卡片。

同一页面上的 npm 卡片会指出当前项目所用的包管理器及原因，例如 *pnpm（pnpm-lock.yaml）*。其
**命令覆盖**仅在它指定的正是同一个包管理器，或是你自己的包装脚本时才适用；`npm` 的覆盖不会让
pnpm 或 yarn 项目运行 npm。

该窗口始终显示项目自己的 `package.json`：打开
`node_modules` 中的文件不会把它切换到该依赖项的脚本。

![package.json 打开在“包脚本”工具窗口旁：构建根目录 npm、一个筛选框、包含 start、build、test 和 lint 的“脚本”部分，以及包含 install 和 ci 的“常用”部分](/screenshots/docs/package-scripts.png "“包脚本”列出项目 package.json 的脚本，外加 install 和 ci；双击即可运行其中一个。")

**缺少某些东西时，** “输出”控制台会说明如何修复，而不是显示来自 Java 的错误：

- 缺少 npm 时，会提示安装 Node.js（npm 随附其中）；
- 缺少 pnpm 或 yarn 时，会说明是哪个文件要求使用它，并提示运行
  `corepack enable`（corepack 随 Node.js 附带）或安装它；
- 缺少 bun 时，会提示从 bun.sh 安装它；
- 当包没有 `node_modules` 时脚本失败，会建议先运行
  `<manager> install`；
- 无法读取的 `package.json` 会指出错误所在的位置。

运行会流式输出到“输出”窗口的**包脚本**标签页，该标签页会显示脚本打印的颜色以及它运行所用的
Node.js，例如 **Node.js 24.18.1**。该标签页以及 npm 脚本配置的“运行”控制台都以所运行的命令行
开头，状态栏会指出运行的包管理器，例如 *pnpm 已成功完成*。

脚本使用与[运行](/docs/javascript-typescript#running)相同的 Node.js：该 Node.js 的文件夹会排在
脚本 `PATH` 的最前面，并运行它旁边的 npm。
因此脚本自己的命令所调用的 `node` 也是同一个 Node.js。“停止”会先发送 Ctrl+C（SIGINT），以便脚本
及其子进程进行清理。

## 更多构建内容

- [Maven](/docs/maven)：Maven 工具窗口：树读取的内容、配置文件、模块、每个插件目标、“构建”菜单和“输出”控制台、新建 Maven 项目以及更新版本。
- [测试运行器](/docs/test-runner)：从边栏或“测试结果”窗口运行和调试测试，带有实时结果、重新运行失败的测试，以及 Java、Python、JavaScript、Go、Rust 和其他框架。
