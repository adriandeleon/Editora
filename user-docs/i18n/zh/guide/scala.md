---
title: Scala
description: "Metals、运行 Scala 程序和脚本，以及调试 Scala。"
source: 07d72af1515b
---

Scala 的代码智能来自 Metals；它可以从边栏运行程序和 `.sc` 脚本，并通过 Metals 进行调试。

![编辑器中的 Shelf.test.scala，这是一个 munit 测试套件，其中的测试检查货架的结账；“结构”面板列出了 ShelfSuite 以及其测试中对 Shelf、Pricing 和 Restock 的调用](/screenshots/docs/lang-scala.png "Scala 中的 munit 测试套件及其在“结构”面板中的大纲。")

## 语言服务器

Scala 服务器是 [Metals](https://scalameta.org/metals/) 1.6.9。可以从它在 设置 → LSP 中的卡片、
`.scala` 文件上的横幅，或者**安装: 语言服务器…** 来安装它。安装之前它没有命令：安装程序会把它
设置为带有 Metals 的 JVM 选项和所获取 jar 的 `java`，Editora 用为 Maven、Gradle 和运行所选的
JDK 来运行它，而不是 `PATH` 中的第一个 `java`。

Metals 处理它在工作区根目录找到的构建：sbt 构建
（`build.sbt`）、Mill 构建（`build.mill`，或 Mill 0.x 的 `build.sc`）、Scala
CLI 项目（`project.scala`）、已经通过 BSP 导出的构建（`.bsp/`），或者
Gradle 或 Maven 构建。它第一次看到这样的构建时，会询问是否**导入构建**；这个问题以对话框形式
出现，对话框打开期间编辑器仍可使用。任何服务器带按钮的问题都会以同样的对话框出现。导入会运行
构建工具并编译项目，第一次需要一分钟或更久。Metals 会在状态栏中显示进度。
在你尚未信任的文件夹中，Metals 会等到你信任它（请参阅
[会加载项目构建的服务器](/docs/lsp#servers-that-load-a-projects-build)）。

它会报告编译器错误，并提供补全、悬停、转到定义、引用、重命名、大纲和格式化（需要
`.scalafmt.conf`）。当 Metals 需要你提供一个值或从它自己的选项中选择时，会打开文本框或选择器。

项目根目录中的 `build.sbt`、`build.mill`、`build.sc` 或 `project.scala`
会让[诊断](/docs/doctor)期望 Metals 存在。

## 运行

<a id="running-scala-files"></a>Scala 文件如何运行，取决于它所属的构建：

- **sbt** 构建中的文件（其上方有 `build.sbt`）会通过 sbt 在
  [输出窗口](/docs/build-tools)的 sbt 控制台中运行其主类：
  从构建的根目录（包含 `build.sbt` 的最高层文件夹）运行带有你的参数的 `sbt "runMain demo.hello"`。
- **Mill** 构建中的文件以同样的方式通过 Mill 运行：
  `./mill app.runMain demo.hello`，其中 `app` 是其 `src` 文件夹包含该文件的模块。如果项目有自己的
  `./mill` 启动器，则使用它。
- **Gradle** 或 **Maven** 构建中的文件要从该构建的工具窗口运行；“运行”会说明这一点，而不会单独
  运行该文件。
- 其他任何文件以及 `.sc` 脚本都使用 **Scala CLI** 运行：
  `scala-cli run Main.scala -- args`。在 Scala CLI 项目（包含
  `project.scala` 的文件夹）中，会运行整个文件夹，并使用该文件的主类。Scala
  CLI 会读取 `//> using` 指令来获取依赖项和 Scala 版本。

sbt 和 Mill 会编译并运行构建自己的 Scala 代码（`build.sbt` 和
`project/`、`build.mill` 或 `build.sc`），给定项目文件夹的 Scala CLI 会运行其中所有源码的
宏和编译器插件。因此，在你尚未信任的文件夹中第一次运行时，会要求你
[信任该文件夹](/docs/trusted-folders)，与
[构建工具](/docs/build-tools)相同，“调试”也是如此；拒绝则什么也不运行。
Scala CLI 单独运行的文件则无需询问即可运行。

Scala CLI 运行在设置中为构建和运行所选的 JDK 上，Editora 会把它作为 `JAVA_HOME` 传入。Editora
依次查找 `PATH` 中的 `scala-cli`、
`scala`（自 Scala 3.5 起，`scala` 命令就是 Scala CLI），然后是 SDKMAN 的
`scalacli` 和 `scala`。如果都没有，“运行”会说明 Scala CLI 未安装，而不会启动任何东西。某个
Scala 版本的第一次运行会下载其编译器，因此耗时更长。

## 测试

Scala 测试通过构建自己的测试任务从其
[任务窗口](/docs/build-tools)运行：sbt 中为 `test`，Mill 中为 `__.test`，Scala
CLI 中为 `test`。它们的输出留在“输出”控制台中，因为
[测试结果](/docs/test-runner)窗口还不能读取它，而且
Scala 测试文件没有针对每个测试的 ▶。

## 调试

sbt、Mill、Gradle 或 Maven 构建中的文件由已导入该构建的
[Metals](#language-server) 调试：“调试”会请求 Metals 编译该文件的构建目标并启动其调试适配器，由
调试适配器在构建的类路径上运行程序。Metals 需要已安装、正在为该文件运行，并且已完成构建的导入；
否则“调试”会说明原因。第一个会话会等待编译完成。

`.sc` 脚本、不属于任何构建的文件以及 Scala CLI 项目由 Editora 内置的调试器调试，因此无需安装
任何东西：程序像“运行”那样用 Scala CLI 运行，调试器的代理作为
`--java-opt` 传入。断点按文件名绑定，因为 Scala 文件的包不必与其文件夹相符。单步执行会跳过标准库
（`scala.runtime`、集合、`Predef`）。lambda 的栈帧显示为
`Main { lambda }`，顶层定义的显示为 `Main.greet`，对象的方法显示为 `Util.twice`。局部变量、
`this` 和字段的显示不会在程序中运行任何代码。在那里还不支持条件断点和日志点。
