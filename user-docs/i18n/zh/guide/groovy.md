---
title: Groovy
description: "Groovy 语言服务器、运行 Groovy 脚本、Groovy 和 Spock 测试，以及调试 Groovy。"
source: 82061bb00516
---

Groovy 的代码智能来自 `gls`；它可以从边栏运行脚本和类，并在 Java 调试器上进行调试。

![编辑器中的 shelf.groovy，第 1 行有运行标记，下面是商品列表；“结构”工具窗口列出了 checkout 和 parseQuantity 方法及其返回类型](/screenshots/docs/lang-groovy.png "Groovy 脚本及其在“结构”工具窗口中的大纲。")

## 语言服务器

Groovy 服务器是来自 gvy 项目的 `gls`。可以从它在 设置 → LSP 中的卡片、`.groovy` 文件上的横幅，
或者**安装: 语言服务器…** 来安装它。安装之前它没有命令。安装程序会把它的命令设置为使用所下载
jar 的 `java -jar`，Editora 用为 Maven、Gradle 和运行所选的 JDK 来运行它，而不是 `PATH` 中的
第一个 `java`。

它会报告 Groovy 编译器错误，并提供补全、悬停、转到定义、引用、重命名、大纲和格式化。CodeNarc
的风格规则是关闭的：它们几乎会标记普通 Groovy 代码的每一行。

服务器启动时会解析 Gradle 或 Maven 构建的依赖项，这会运行构建。在你尚未信任的文件夹中，那里的
构建会让它等到你信任该文件夹（请参阅
[会加载项目构建的服务器](/docs/lsp#servers-that-load-a-projects-build)）；
旁边没有构建的零散脚本或 `Jenkinsfile` 则照常启动。

项目根目录中的 `Jenkinsfile` 会让[诊断](/docs/doctor)
期望 Groovy 服务器存在，打开的 `.groovy` 文件也是如此。单独的 `build.gradle`
则不会，因为大多数使用 Groovy 构建脚本的 Gradle 项目都是 Java 项目。

## 运行

<a id="running-groovy-scripts"></a>Groovy 文件使用 `groovy` 运行，运行在设置中为构建和运行所选的 JDK 上（即 Maven、Gradle 和 Java 使用的那个），
Editora 会把它作为 `JAVA_HOME` 传入。Editora 依次通过 `GROOVY_HOME`、你的 `PATH`、
SDKMAN 查找 `groovy`。如果都找不到，“运行”会说明 Groovy 未安装，而不会启动任何东西。Gradle
构建脚本（`build.gradle`）和
`Jenkinsfile` 也是 Groovy，但它们没有 ▶：没有人会把它们当作程序来运行。

## 测试

在 Maven 或 Gradle 项目中，Groovy 测试文件的每个测试及其类旁的边栏中都有一个 ▶，
**运行光标处的测试**（`test.runAtCaret`）会运行光标所在的测试；光标位于测试之间时，则运行整个类：

- **JUnit** 测试：标有 `@Test`（或
  `@ParameterizedTest`、`@RepeatedTest`、`@TestFactory`、`@TestTemplate`）的 `void` 或 `def` 方法。
- **Spock** 规范：继承 `Specification` 的类。每个特性方法（例如 `def "adds a book"()`）都是一个
  测试，无需注解。

“运行光标处的测试”和“调试光标处的测试”需要 Maven 或 Gradle 项目，边栏中的 ▶ 图标也一样。测试
通过构建的测试任务运行（Maven 的
`-Dtest=`、Gradle 的 `--tests`），其结果会填入
[测试结果](/docs/test-runner)。**调试光标处的测试**
（`test.debugAtCaret`）会以挂起状态启动测试 JVM 并把调试器附加到它上面，与
[Java 测试](/docs/test-runner)相同。

## 调试

Groovy 由 Editora 内置的调试器调试，因此无需安装任何东西。在 Groovy 文件上执行“调试”会
[像“运行”那样](#running)运行它，在 Groovy 脚本运行配置上执行“调试”则使用该配置的脚本、
参数、文件夹、环境、JDK 和 VM 参数。

- **断点**在脚本、类和闭包中都有效。
- **单步执行**会在你的代码中逐行前进，并跳过 Groovy 自己的运行时，脚本中几乎每两次调用之间都有
  它的身影。
- **变量**显示栈帧的局部变量、`this`，以及任何对象的字段或数组的元素。闭包的栈帧以其所在的方法
  命名，例如 `Report.run { closure }`。
- **悬停和监视**读取变量或字段路径，例如 `order.total`。
  它们从不调用方法，因此查看不会改变程序。
- **异常**：离开你的代码而未被捕获的异常会在抛出处停止。对于 Groovy，这默认开启；
  **在已捕获的异常处中断**还会在你自己的代码捕获的异常处停止。Groovy 在其运行时内部抛出并捕获的
  异常永远不会停止。

尚不支持：断点上的条件、命中次数和日志消息（这样的断点显示为空心，并会说明原因）、对表达式或
方法调用求值、热代码替换，以及在远程主机或容器中调试。
