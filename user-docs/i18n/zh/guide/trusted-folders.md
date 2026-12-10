---
title: 受信任的文件夹
description: "Editora 在运行文件夹自带的代码之前会询问什么：构建、会加载项目构建的语言服务器，以及它要获取的模式。"
source: e7f7f8f6cd7e
---

属于[项目、窗口与文件](/docs/workspace)的一部分。

打开文件夹不会运行随它而来的代码。有几项功能会运行这类代码，因此每一项都要等到你信任该
文件夹之后才会启用。信任是一份列表，由所有这些功能共享：

| 信任文件夹之后… | 在此之前 |
| --- | --- |
| [Maven 或 Gradle 构建](#builds)可以运行（无论是否使用包装器），包括运行和调试之前的构建 | 第一次构建时会询问；拒绝则不运行任何构建 |
| 项目[已提交的设置](/docs/workspace#settings-a-project-can-commit)（`.editora/settings.json`）生效，包括语言服务器命令、构建命令和调试器路径 | 使用你自己的设置 |
| 语言服务器可以[加载项目的构建](/docs/lsp#servers-that-load-a-projects-build)或项目自己的包（Java、Kotlin、Groovy、Scala、Rust、Ruby、C#、Clojure、Dart、Elixir、Astro、Terraform、PHP） | Java 在不加载其 Maven 或 Gradle 构建的情况下启动；其他服务器等待 |
| [Maven `pom.xml` 服务器](/docs/xml#pomxml-and-the-maven-server)可以解析父项目、插件和仓库 | 使用普通 XML 服务器编辑 pom |
| XML 服务器可以下载文件中指明的模式（当*下载模式*设为*仅在受信任的文件夹中*时） | 不获取任何模式 |
| [ESLint](/docs/javascript-typescript#eslint) 可以加载项目的配置和插件，Prettier 或 Biome 可以进行格式化 | ESLint 会提示一次它没有运行；*自动*格式化程序使用 TypeScript 服务器，而明确选择的 Prettier 或 Biome 会提示它需要信任 |
| `.http` 文件的[响应处理程序](/docs/http-client-scripts#response-handlers)可以运行，并可从环境或 `.env` 中读取[机密](/docs/http-client#secrets-and-trusted-folders) | Editora 在第一次运行之前会询问 |
| Git 的[后台自动获取](/docs/git)可以运行（在你自己在那里执行获取、拉取或推送之后也会运行） | 不进行后台获取 |
| Python 可以为 Pyright、状态栏、诊断和格式化使用该文件夹自己的[虚拟环境](/docs/python#the-python-interpreter)（`.venv`、`venv`…）：它的 `python` 是该文件夹自带的任意程序 | 使用你的设置或 `PATH` 中的 Python；状态项的工具提示会说明该文件夹的环境正在等待信任。你自己选择的解释器在两种情况下都会使用 |

有一项特意不在此列：[Go](/docs/go) 构建和 `gopls` 无需信任即可运行，
因为 Go 自己的工具在构建时从不执行模块的代码。由仓库自己的 `.git/config` 定义的 Git
[过滤器驱动程序](/docs/git#what-runs-automatically)（`git clone` 从不复制它们，但解压的归档可能带有）
在你信任该文件夹之前，会在 Editora 的后台 Git 读取中被置空；你自己的过滤器驱动程序（例如
Git LFS）照常运行。

MCP 客户端不能替你信任文件夹：所有信任命令都会
[拒绝智能体](/docs/mcp#plugins-and-trust)。

## 构建

Maven 或 Gradle 构建运行的是存放在仓库中而不是你机器上的代码：仓库自带的包装器
（`./mvnw`、`./gradlew`）、pom 的插件和扩展、`.mvn/` 下的文件，以及每个 Gradle
构建脚本。一个你只是克隆并打开的仓库，可能会在第一次构建时以你的权限执行它自己的代码，
无论它是否自带包装器。

Editora 会先询问。在一个尚未被告知可以信任的文件夹中，**任何类型的第一次构建**都会显示
将要运行的内容并等待：包装器、pom 的插件坐标、`.mvn/` 文件、Gradle 脚本，以及
`.editora/project.json` 中的构建命令覆盖。信任会记录在自带包装器的文件夹上，否则记录在
你打开的项目上，并**由子文件夹继承**，因此多模块仓库只会询问一次，而模块也绝不会悄悄地
覆盖上一级的脚本。默认值始终是不信任，包括无法读取信任文件的情况。同样的询问也出现在
Gradle 的*加载所有任务…*、运行和调试之前的构建，以及 Maven 的类路径回退之前。

![“在文件夹 java 中构建？”对话框：此文件夹中的构建会运行该文件夹自己提供的代码，按坐标列出了它将运行的 pom.xml 插件，警告构建可以读取、修改或删除你的文件，显示文件夹路径，以及“取消”和“信任文件夹并运行”按钮](/screenshots/docs/trust-folder.png "在文件夹中的第一次构建之前，Editora 会列出将要运行的内容并询问。")

拒绝意味着**完全不运行构建**。Editora 不会回退到你 `PATH` 中的
`mvn` 或 `gradle`，因为那样并不会更安全：恶意的 `pom.xml` 或
`build.gradle` 同样会通过它们执行代码，因为构建插件和 Gradle 脚本是在进程内运行的。

只有 Maven 和 Gradle 构建会询问。其他所有构建工具（npm、Cargo、Go）启动的都是你自己的
工具链，而运行和调试总是调用 `PATH` 中的解释器，因此它们都不会弹出询问。上表中其他受限的
功能也不会弹出询问：每一项都会在适用之处提供**信任文件夹**。

## 语言服务器和模式

同样的信任也适用于那些通过运行项目构建来加载项目的语言服务器：在不受信任的文件夹中，
Java 的 jdtls 会在不加载其 Maven 或 Gradle 构建的情况下启动，而 Kotlin、Scala、Rust、
Ruby、C# 和 Clojure 服务器会等待。参见
[加载项目构建的服务器](/docs/lsp#servers-that-load-a-projects-build)。

它还适用于两项 XML 功能。
[Maven `pom.xml` 服务器](/docs/xml#pomxml-and-the-maven-server)会解析 pom 中指明的
父项目、插件和仓库，并可能运行它们的代码，因此在你信任之前，不受信任的文件夹中的
`pom.xml` 会使用普通 XML 服务器编辑。当[下载模式](/docs/xml#xml-settings)保持为*仅在受信任的文件夹中*时，
XML 服务器只在受信任的文件夹中获取文件指明的模式。在上述每种情况下，文件都会提供
**信任文件夹**，而命令面板中的**工作区: 信任此文件夹**会信任当前文件所在的文件夹：
文件在打开的项目中时信任该项目，否则信任 pom 自己的 Maven 项目。它会先询问，默认按钮为
“取消”，并且同时涵盖构建。撤销该文件夹的信任会再次关闭这些功能。

可以在**设置 → 高级 → 受信任的文件夹**中查看或撤销信任，也可以使用 Maven 或 Gradle
窗口标题栏中的**撤销**按钮（标题栏会显示*已信任*或*尚未信任*），或者在命令面板中使用
`workspace.manageTrust` 和 `workspace.revokeTrust`。撤销一个仍被受信任的父文件夹覆盖的
文件夹时，Editora 会告诉你这一点，而不是声称撤销成功、实际上却被父文件夹的信任覆盖。列表的
**全部移除**会先询问，并说明有多少个文件夹将失去信任。

[远程主机](/docs/remote)上的文件夹是单独信任的：信任服务器上的
`/srv/app` 不会信任本地的 `/srv/app`，反之亦然。
