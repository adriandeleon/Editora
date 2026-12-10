---
title: Kotlin
description: "JetBrains 的 Kotlin 语言服务器、运行 Kotlin 文件和脚本、Kotlin 测试，以及调试 Kotlin。"
source: 7e017d9531c0
---

Kotlin 的代码智能来自 JetBrains 的 Kotlin LSP；它可以从边栏运行 `.kt` 文件和 `.kts` 脚本，并在 Java 调试器上进行调试。

![编辑器中的 ShelfTest.kt，边栏中测试类和每个测试方法旁都有运行标记，“结构”工具窗口按反引号名称列出各个测试](/screenshots/docs/lang-kotlin.png "Kotlin 中的 JUnit 5 测试类：每个测试都有自己的运行标记。")

## 语言服务器

Kotlin 服务器是 JetBrains 的 Kotlin LSP。可以从它在 设置 → LSP 中的卡片、`.kt` 文件上的横幅，
或者**安装: 语言服务器…** 来安装它；Editora 会告诉你下载有多大，并等待你的答复。安装程序会把
服务器的命令设置为下载的启动器。留空时，命令为
`kotlin-lsp --stdio`，即 Homebrew 的 `kotlin-lsp` 所给的名称。你自己设置的命令会被保留，因此
fwcd 的 `kotlin-language-server` 在那里仍然可用。

服务器会导入项目的 Gradle 或 Maven 构建，因此它的根目录是包含
`settings.gradle.kts`（或 `settings.gradle`）的文件夹，否则是最近的
`build.gradle.kts`、`build.gradle` 或 `pom.xml` 所在的文件夹：多模块构建的所有模块共享一个
服务器。在你尚未信任的文件夹中，服务器会等到你信任它，因为导入会运行构建（请参阅
[会加载项目构建的服务器](/docs/lsp#servers-that-load-a-projects-build)）。
导入结束后（小项目需要几秒钟，Gradle 第一次获取其插件时会更久），它会报告编译器错误和警告，并
提供补全、悬停、转到定义、引用、重命名、大纲、格式化和代码操作。

该服务器处于 alpha 阶段。它检查构建的源码文件夹中的 `.kt` 文件；`.kts` 脚本、`build.gradle.kts`
以及构建之外的 `.kt` 文件不会从它那里得到诊断或悬停。没有构建文件的文件夹根本不会被导入。

## 运行

<a id="running-kotlin-files"></a>Kotlin 使用 Kotlin 编译器 `kotlinc` 运行，运行在设置中为构建和运行所选的 JDK 上
（即 Maven、Gradle 和 Java 使用的那个）。Editora 查找 `kotlinc` 的顺序是 `KOTLIN_HOME`、你的 `PATH`、SDKMAN（`sdk install kotlin`）。如果都找不到，“运行”会说明 Kotlin 未安装，而不会启动任何东西。只使用
`kotlinc`：JetBrains 较新的 Kotlin 工具链命令也叫 `kotlin`，但它不是编译器。

- **脚本**（`.kts`、`.main.kts`）使用 `kotlinc -script` 从头开始运行。
- **程序**（带有顶层 `fun main` 的 `.kt` 文件）会先与 Kotlin 标准库一起编译成一个 jar，Editora
  把它保存在自己的配置文件夹中，然后用 `java -jar` 运行。编译过程显示在“运行”窗口中，“停止”会
  结束它。未修改文件就再次运行时会跳过编译；编辑后，文件会重新编译，旧的 jar 会被删除。文件是
  单独编译的，因此使用了 Gradle 项目中其他文件的 `.kt` 文件应改为通过构建工具运行。

Gradle 构建脚本（`build.gradle.kts`、`settings.gradle.kts`）没有 ▶。
[远程文件夹](/docs/remote)中的 Kotlin 程序不会在这里编译；那里的 Kotlin 脚本会在其主机上运行。

## 测试

在 Maven 或 Gradle 项目中，Kotlin 测试文件的每个测试及其类旁的边栏中都有一个 ▶，
**运行光标处的测试**（`test.runAtCaret`）会运行光标所在的测试；光标位于测试之间时，则运行整个类：

- **JUnit** 测试：标有 `@Test`（或 `@ParameterizedTest`、
  `@RepeatedTest`、`@TestFactory`、`@TestTemplate`）的函数，包括使用反引号名称的函数，例如
  ``fun `adds a book`()``。
- **Kotest** 规范：继承 `StringSpec`、`FunSpec`、
  `DescribeSpec`、`ShouldSpec`、`BehaviorSpec`、`WordSpec`、`FreeSpec`、
  `FeatureSpec`、`ExpectSpec` 或 `AnnotationSpec` 的类。Kotest 规范作为一个整体运行：它的测试是
  字符串而不是函数，因此不能单独运行其中一个（`AnnotationSpec` 的 `@Test` 函数可以）。

“运行光标处的测试”和“调试光标处的测试”需要 Maven 或 Gradle 项目，边栏中的 ▶ 图标也一样。测试
通过构建的测试任务运行（Maven 的
`-Dtest=`、Gradle 的 `--tests`），其结果会填入
[测试结果](/docs/test-runner)。**调试光标处的测试**
（`test.debugAtCaret`）会以挂起状态启动测试 JVM 并把调试器附加到它上面，与
[Java 测试](/docs/test-runner)相同。

## 调试

Kotlin 由 Editora 内置的调试器调试，因此除了 Kotlin 编译器之外无需安装任何东西。在 Kotlin 文件上
执行“调试”会[像“运行”那样](#running)运行它（程序会先编译），在 Kotlin 运行配置上执行“调试”则
使用该配置的文件、参数、文件夹、环境、
JDK 和 VM 参数。

- **断点**在程序、脚本和 lambda 中都有效，无论文件是否位于以其包命名的文件夹中。
- **栈帧**按 Kotlin 的方式命名：`Hello.kt` 中的顶层函数为 `Hello.main`，
  其中的 lambda 为 `Hello.main { lambda }`。
- **单步执行**会在你的代码中逐行前进，并跳过 Kotlin 标准库和协程机制。
- **变量**显示栈帧的局部变量、`this`，以及任何对象的字段或数组的元素。**悬停和监视**读取变量或
  字段路径；它们从不调用方法。
- **异常**：离开你的代码而未被捕获的异常会在抛出处停止，默认开启；**在已捕获的异常处中断**还会在
  你的代码捕获的异常处停止。

对于 Gradle 项目，请打开一个 Kotlin 文件并使用
[通过构建工具调试](/docs/java#debug-via-the-build-tool)：Gradle 在挂起的 JVM 下启动应用，
Editora 的 Kotlin 调试器附加到它上面，因此
`.kt` 文件中的断点会绑定。在 Kotlin 文件中执行 **调试: 附加到运行中的程序…**（`debug.attach`）会以
同样的方式附加到任何正在监听调试器的 JVM。

尚不支持：断点上的条件、命中次数和日志消息（这样的断点显示为空心，并会说明原因）、对表达式或
方法调用求值、热代码替换，以及在远程主机或容器中调试。
