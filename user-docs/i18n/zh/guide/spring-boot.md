---
title: Spring Boot
description: "为 Spring Boot 项目的 application.properties 和 application.yml，以及 Java 文件中的 Bean 和请求映射提供补全、悬停和检查，均来自 Spring 自己的语言服务器。"
source: f6dbe4fcd349
---

在 Spring Boot 项目中，`application.properties` 和 `application.yml` 认识
Spring Boot 的配置键，Java 文件认识项目的 Bean 和请求映射。你在输入键时会获得补全，悬停时会
看到键的类型、默认值和说明，还会收到一份关于错误键和值的报告。这些帮助来自 Spring Tools 中的
Spring Boot 语言服务器，与 VS Code 和 Eclipse 使用的是同一个服务器。它会读取项目类路径上每个库的
配置元数据，因此也认识这些库的键。

Spring Boot 项目的其余部分是 Java、Maven 和 Gradle：其语言服务器、运行和调试请参阅 [Java](/docs/java)
（*通过构建工具调试*会运行
`spring-boot:run` 或 `bootRun`），构建请参阅 [Maven](/docs/maven) 和
[构建工具](/docs/build-tools)。

## 创建 Spring Boot 项目

**文件 → 新建项目 → 新建 Spring Boot 项目…**（或命令面板中的 **Spring Boot: 新建项目…**，或在
项目树中的文件夹上使用 **新建 → Spring Boot 项目…**）会用
[Spring Initializr](https://start.spring.io) 创建一个新项目，它就是 Spring 自己的项目生成器
背后的服务。表单会询问：

- 项目的名称、所在的文件夹、组和包（在你修改之前，包会根据组和名称自动填写）。文件夹默认位于
  窗口项目的旁边，而不是其内部；放在项目内部的文件夹也是允许的，表单会说明这一点；
- 构建（Maven，或使用 Groovy 或 Kotlin DSL 的 Gradle）、语言、Spring Boot 版本、Java 版本、
  打包方式（jar 或 war）以及配置格式（`.properties` 或 YAML），每一项的初始值都是
  start.spring.io 的建议值；
- Starter，按类别分组，每个都带有说明：输入文字可按名称、id、组或说明搜索。在搜索框中按
  <kbd>Enter</kbd> 会选中第一个匹配项（它会高亮显示），按 <kbd>Down</kbd> 会进入列表，
  在列表中按 <kbd>Space</kbd> 或 <kbd>Enter</kbd> 会选中该行。
  已选的项以标签形式显示在列表上方：点击标签上的 ×，或在标签上按
  <kbd>Enter</kbd>，即可将其移除。与所选 Spring Boot 版本不兼容的 Starter 不会列出；如果你换成
  某个已选 Starter 不支持的版本，它会被去掉，表单会说明去掉了哪些。

**创建**（或 <kbd>Ctrl</kbd>+<kbd>Enter</kbd>，macOS 上为 <kbd>Cmd</kbd>+<kbd>Enter</kbd>）
会从 start.spring.io 下载项目，解压到该文件夹，并在它自己的窗口中打开。下载期间表单保持打开；
如果下载失败，原因会显示在表单中，你所做的选择都还在，可以重试。Java 项目会打开其应用程序类，
并带有一个 **Spring Boot** 运行配置，它会先用项目自己的 Maven 或 Gradle 包装器构建项目。Kotlin 或
Groovy 项目会打开其构建文件，不带运行配置，状态栏会说明如何运行它：
使用**通过构建工具调试**（`spring-boot:run` 或 `bootRun`）。只要文件夹中有内容，**创建**就保持
禁用，并且绝不会替换在此期间出现在那里的文件或文件夹。

你的选择会发送到 start.spring.io，由它生成项目；表单会说明这一点。如果无法连接到
start.spring.io，命令会说明无法访问它，并且不打开任何东西。如果要改用 Maven 原型创建项目，请使用
**文件 → 新建项目 → 新建 Maven 项目…**（请参阅 [Maven](/docs/maven)）。

### 向项目添加 Starter

命令面板中的 **Spring Boot: 添加 Starter…**（或 Spring Boot 工具窗口中的**添加 Starter…**）会向
你所在的项目添加 Starter，类似于 IntelliJ IDEA 的 *Edit Starters*：

1. 它会找到项目的 `pom.xml`、`build.gradle` 或 `build.gradle.kts`（在使用 Spring Boot 的项目中，
   位于活动文件之上最近的那个）并打开它。
2. 它会向 Spring Initializr 请求项目 Spring Boot 版本的 Starter，该版本从构建中读取：pom 中的
   `spring-boot-starter-parent` 或
   `spring-boot-dependencies` 版本，或 Gradle 构建中
   `org.springframework.boot` 插件的版本。如果构建文件没有指明版本，则从构建继承的内容中获取：
   模块的父 pom（及其属性），或 Gradle
   子项目的根构建、`settings.gradle` 的 `pluginManagement`、
   版本目录（`gradle/libs.versions.toml`）或 `gradle.properties`。
   表单会注明版本是从哪个文件读取的。如果哪里都没有指明（例如来自仓库的公司父 pom），Editora 会
   向你询问版本，而不是使用 Initializr 的最新版本，因为最新版本的 Starter 在你构建所用的
   Spring Boot 中可能并不存在。
3. 选择器与“新建 Spring Boot 项目”的相同：Starter 按类别分组并带有说明，在搜索框中按 **Enter**
   会选中高亮的匹配项，按 **Down** 会进入列表，已选的项以标签形式显示。构建中已有的 Starter，
   包括 Gradle 构建通过其版本目录引用的那些（`libs.spring.boot.starter.web`），会被勾选并标记为
   *已在构建中*。选择要添加的 Starter，然后选择**审查更改**。
4. 更改会以差异形式打开：每个 Starter 都按 Initializr 的写法写出（作用域、注解处理器（例如
   Lombok）的 `optional`，以及 Spring Boot 不管理其版本时的版本号），并附带它所需的 BOM（pom
   中的 `dependencyManagement` 导入、Gradle 中的 `mavenBom`，或者在构建未应用 Spring 的
   依赖管理插件时使用的 `platform` 依赖）以及发布它的仓库。注解处理器还会写入 pom 的
   `annotationProcessorPaths`，因为 JDK 23 不会运行仅位于类路径上的处理器：它会被添加到 pom
   已有的路径中；如果 pom 中没有，则按 Initializr 的写法添加到 `maven-compiler-plugin` 中，
   并附上 Initializr 认识且构建中已有的处理器（设置了路径后，Maven 只运行那里列出的处理器；
   差异中会说明这一点）。构建的其余部分保持你原来的写法。
5. 接受后，更改会进入构建文件的标签页，作为一次可以撤销的编辑；保存文件即可保留。如果在你查看
   期间文件发生了变化，则不会添加任何内容。

Initializr 只认识它为新项目提供的 Spring Boot 版本（撰写本文时，start.spring.io 上为 4.0
及更高版本）。对于较旧的项目，例如 Spring Boot 3 项目，会出现一张卡片，说明该 Initializr 提供
哪些版本以及你可以怎么做：手动添加 Starter、把构建迁移到它提供的版本，或者使用仍提供你的版本的
Initializr（**Spring Boot: 设置 Initializr URL…**）。

### 公司自己的 Initializr

如果你的公司运行着自己的 Spring Initializr，带有自己的 Starter 和默认值，请在
**设置 → 构建工具 → Maven → Spring Initializr URL** 中设置其地址（或在命令面板中运行
**Spring Boot: 设置 Initializr URL…**），例如 `https://start.example.com`。之后的“新建 Spring Boot
项目”会改为读取该 Initializr，用它来创建项目，并在表单和状态栏中注明它。清空该字段即可回到
start.spring.io。

地址必须使用 `https`，或者是指向本机的 `http`（`http://localhost:8080`，
用于你自己运行的 Initializr），因为它发来的项目会被打开，其构建包装器也会被运行。其他地址不会被
使用：设置字段会变红并说明原因，命令也会在状态栏中说明。Initializr 提供的内容每隔一小时会重新
读取一次，因此它不再提供的版本无需重启就会停止出现。出于同样的原因，导入设置时会保留你现有的
地址，通过 MCP 连接的 AI 智能体也无法更改它。

## 哪些文件

当以下两个条件都满足时，文件会交给 Spring Boot 服务器：

- 它的名称是 Spring Boot 的：`application.properties`、`application.yml` 或
  `application.yaml`，某个配置文件的 `application-<profile>.properties` 或
  `.yml`，或者同样形式的 `bootstrap` 文件。
- 它属于 Spring Boot 项目：它所在文件夹或其上层文件夹（直到仓库根目录）中的 `pom.xml`、`build.gradle` 或
  `build.gradle.kts` 把 Spring Boot 用作父项目、BOM、Starter 或其
  Gradle 插件。Spring Boot 父项目由上层构建声明的模块也算在内，从版本目录获取 Spring Boot 的
  Gradle 构建也一样（`alias(libs.plugins.spring.boot)` 或
  `libs.spring.boot.starter.web`，来自 `gradle/libs.versions.toml`）。

Quarkus、Micronaut 或普通 Java 项目中同名的文件保持原样：`.properties` 只有高亮，`.yml` 使用
YAML 服务器。Spring Boot 服务器未安装或已关闭时，Spring Boot 文件也是如此。

文件保留它自己的高亮、折叠和结构。只有它的语言服务器会改变：与 VS Code 相同，Spring Boot 的
`.yml` 由 Spring Boot 服务器而不是 YAML 服务器提供服务。

## 安装服务器

该服务器是一个 Java 程序，约 98 MB，从 Spring 的
`cdn.spring.io` 下载，并根据 Editora 预期的哈希值进行校验。可以从你打开的第一个 Spring Boot
配置文件上的横幅、它在 设置 → LSP 中的卡片（**Spring Boot**），或者通过**安装: 语言服务器…** 来
安装它。安装之前它没有命令。安装程序会把它的命令设置为使用所下载 jar 的
`java … -jar`。Editora 用为 Maven、Gradle 和运行所选的 JDK 来运行它，该 JDK 必须是 Java 21 或
更高版本。

服务器在你打开项目的第一个 Spring Boot 配置文件或 Java 文件时才启动，不会更早。启动需要几秒钟，
运行时约占用半 GB 内存。不是 Spring Boot 项目的项目永远不会启动它。
当有 Spring Boot 配置文件打开时，[诊断](/docs/doctor)会期望该服务器存在。

## 它能做什么

- **补全**键（输入 `server.` 可看到它下面的所有键），在 YAML 中还会补全键的下一级。
- 在键上**悬停**：显示它的类型、默认值和说明。
- **检查**，在你输入时报告：
  - 类路径上没有任何库定义的键，如果有相近的真实键会一并给出（*Did you mean `server.port`?*）；
  - 类型错误的值（`server.port=eighty`）；
  - 在同一个文件中设置了两次的同一个键；
  - 形状不符合键值要求的 YAML。

项目的依赖项需要先下载，服务器才能认识它们的键：构建一次项目，或者让服务器在启动时解析它们。
来自你自己的 `@ConfigurationProperties` 类的键，要在项目用 Spring Boot 的配置处理器编译之后
才会被认识。

## 在 Java 文件中

Spring Boot 项目的 `.java` 文件仍以 jdtls 作为语言服务器（请参阅
[Java](/docs/java)），Spring Boot 服务器也在旁边为它们提供服务：

- 在 `@Value("${…}")` 中**补全配置键**：输入
  `@Value("${server.` 可看到 `server.` 下的所有键。
- **“转到工作区中的符号”中的 Bean 和请求映射**：搜索 `@/`
  可列出所有请求映射（`@/orders -- GET`），搜索 `@+` 可列出所有
  Bean，每个都带有其构造型（`@RestController`、`@Service`、…）。选择其中一个会打开它的声明。
- **Spring Boot 自己对 Java 代码的检查**（如果它报告了任何问题）会与
  jdtls 的检查一起显示在编辑器和“问题”中。
- **悬停**：Spring Boot 服务器对某个符号的说明显示在 jdtls 的说明之后，中间隔一条线。
- **边栏标记**：每个 Bean 的声明旁有一片绿色叶子（`@Service`、`@Component`、`@Configuration`… 类，或 `@Bean` 方法），
  每个请求映射旁有一个蓝色地球。将鼠标悬停在上面可查看它是什么。点击叶子可以选择该 Bean 被注入
  的位置或它注入的内容，并跳转过去；
  点击地球可以把该映射的请求添加到
  [HTTP 客户端](/docs/http-client)。这些标记来自 Spring Boot 服务器的索引，因此在服务器为该项目
  运行后才会显示，并在你保存时随之更新。如果同一行有插件的标记，则改为显示插件的标记。
- **Spring 的入口点上不显示“0 references”**：Spring 会自己调用应用程序的 `main`、请求映射、`@Bean`、`@EventListener` 和
  `@Scheduled` 方法及其构造型类，因此 jdtls 显示在它们上方的
  “0 references”会被隐藏。大于零的计数仍会显示。

其他一切（转到定义、引用、重命名、快速修复、格式化、“结构”大纲）仍然只由 jdtls 负责。对于补全，
Spring Boot 服务器的回答最多只等待片刻：缓慢的回答绝不会拖住 jdtls 的补全项。

## 升级到最新补丁版本

在 Maven 项目的 `pom.xml` 中，当项目所用的 Spring Boot 版本有更新的补丁版本发布时（例如
3.5.3 → 3.5.16），Spring Boot 服务器会在父项目的 `<version>` 所在行上提示：
**将 Spring Boot 升级到 3.5.16…**。

点击它，服务器会算出所需的更改：pom 中的每一个
`org.springframework.boot` 版本（父项目的，以及你自己写的任何版本）都改为该发行版（它使用
OpenRewrite，与 VS Code 和 Eclipse 中的 Spring Tools 相同）。更改会在一个标签页中以 pom 的差异
形式打开，并附有发行说明的链接：

- **接受**会把它应用到打开的 `pom.xml`，作为一个可以撤销的步骤。保存 pom 后构建才会使用它。
- **编辑**让你先修改建议的文本；之后**接受**会应用你修改后的版本。
- **拒绝**，或关闭标签页，则什么也不会改变。

这个提议来自 Spring Boot 服务器。安装了 XML 语言服务器（lemminx）时，它会与之一起在 pom 上运行；
没有安装时，Spring Boot 服务器会独自为 pom 提供服务，因此提议仍会显示。

未经这一审查，任何更改都不会被应用。提议会跟随 pom 的文本：一旦 pom 写明了最新的补丁版本，
那一行就不再显示任何内容。只提供补丁版本（新的次版本或主版本需要的不只是更改版本号），并且只针对
Maven 项目；对于其他版本，**Maven: 更新依赖和插件版本…** 会列出有哪些更新。

## 运行 Spring Boot 应用

**Spring Boot 应用**运行配置以与 Java 主类配置相同的方式运行 Spring Boot 应用程序的 `main`：
运行、调试、工具栏的选择器、启动前步骤和部署的用法全都相同。实时数据（见下文）随“运行”和
“重新运行”提供；用“调试”启动的应用会使用相同的选项运行，但不会被连接。它在**主类**下方增加了：

- **配置文件**：要激活的配置文件，例如 `dev, local`。它们会以
  `--spring.profiles.active=dev,local` 的形式传入，位于程序参数之前。你自己在程序参数中写的
  `--spring.profiles.active=…` 会把其中的配置文件添加到这些配置文件中：Spring Boot 会把两者合并。
  留空则运行默认配置文件。**浏览…** 会列出项目中有对应文件的配置文件
  （`application-<profile>.properties`、`.yml` 或 `.yaml`）：选择一个即可添加，再选一次则移除。
- **实时数据**（除非你清除，否则开启）：应用启动时会启用 JMX，并让它的 actuator 端点可通过 JMX
  （而不是 HTTP）读取，以其项目命名。这正是 Spring Boot 服务器能够读取运行中应用的 Bean、
  映射和环境的原因。你自己在 **VM 参数**中设置的这些选项都会按你的设置保留。清除后，应用运行时
  不带其中任何选项，也不会被连接。

当 Spring Boot 项目打开时完全没有运行配置，Editora 会为它的 `@SpringBootApplication` 类（位于
项目中，或位于下面一两层文件夹的模块中）创建一个，并在状态栏中说明。每个项目只会这样做一次：
删除它之后，不会再次创建。在 `.editora/run-configurations.json` 中共享其配置的项目不会得到这样的配置。

在带有 `@SpringBootApplication` 注解的类上执行 **运行: 保存运行配置…**（`run.saveConfig`）会创建
一个 Spring Boot 应用配置。在 Spring Boot 项目的“运行配置”窗口中，**添加**也会创建一个。

实时数据需要项目构建中包含 actuator（`spring-boot-starter-actuator`）。没有它时，应用照常运行，
而“运行中的应用”标签页会立即说明这一点，并提供**添加 Actuator**：它会在编辑器中把该 Starter
添加到项目的 `pom.xml`（或其 Gradle 构建顶层的 `dependencies` 块）中，
作为一次可以撤销的更改。保存文件并再次运行应用即可。没有这种块的 Gradle 构建会改为得到需要
添加的那一行。

### 运行中应用的实时数据

当 Spring Boot 应用运行配置的应用正在运行时，Spring Boot 工具窗口的**运行中的应用**标签页会显示
应用对自身的描述：

- **请求映射**：每个映射，其方法以徽章显示（与“结构”标签页相同），以及处理它的方法；应用自己的
  映射在前，然后是 Spring 的（例如 `/error`），最后是
  actuator 的。按 **Enter** 或双击会打开处理方法的源码（通过“结构”标签页中同一映射的行）。
  映射的行菜单中有**打开**和**新建 HTTP 请求**，与“结构”标签页相同。
- **Bean**：应用创建的每个 Bean，自己的在前。
- **环境**：每个属性及其来源。Spring Boot 会遮盖这些值（`******`），除非应用显示它们。要在工作时
  看到它们，请在你运行的某个配置文件中设置 `management.endpoint.env.show-values=always`，绝不要
  在生产环境中这样做。

应用运行期间，它的 Java 文件会在行后显示**实时注释**，就像 Code Lens 一样，即使 Code Lens 已关闭：

- 在 Bean 上，显示它连接到什么：`→ OrderController`（此 Bean 被注入到那里）或
  `← OrderService`（那个 Bean 被注入到这里）。点击它可查看运行中应用对它的悬停信息，其中有详细信息。
- 在请求映射上，显示它在运行中应用里的 URL，例如
  `http://127.0.0.1:8080/orders`。点击它可在浏览器中打开。

应用停止后，这些注释会消失。

当没有 Editora 启动的应用在运行时，该标签页会提供**运行 Spring Boot 应用**：它会运行项目的
Spring Boot 应用配置；如果项目还没有，则先创建一个。

该标签页在应用启动时连接，在应用结束时断开。启动后，在应用启动的过程中需要几秒钟：标签页会说明
这一点。为了找到应用，Spring Boot 服务器会查看你自己用户的 Java 进程（通过 JDK 的 attach API），
并且只连接 Editora 启动的那个。它会读取从运行控制台启动的应用的实时数据。在终端标签页中或在部署上
运行的应用不会被连接。

## Spring Boot 工具窗口

**工具窗口: Spring Boot**（`tool.springBoot`，也在**窗口**菜单中）
按 Spring Boot 服务器所见的样子显示项目。当窗口的项目是 Spring Boot 项目时（它自己的 `pom.xml` 或
Gradle 构建使用了 Spring Boot，或者对于多模块构建，它的某个模块使用了 Spring Boot），它的按钮位于
右侧边条上，其他情况下则不出现。

- **项目**、它的**包**，以及每个包中服务器找到的分组：
  **Request Mappings**、**Configuration classes**、**Controllers**、
  **Services**、**Repositories** 以及其他 Spring 构造型，每个分组列出其中的类和方法，每种类型都有
  一个图标。Request Mappings 打开时是展开的，每个映射都有一个表示其 HTTP 方法的徽章。
- **筛选**（位于树上方）会把行缩小到文本包含你所输入内容的那些行，以及包含它们的行。清空它即可
  按你原来折叠的样子恢复树。
- **双击**某一行，或在其上按 **Enter**，即可在对应行打开其源码。
- 在请求映射（例如 `@/orders -- GET` 这样的行）上，**新建 HTTP 请求**
  （工具栏的请求按钮，或该行的上下文菜单）会把针对它的请求添加到
  [HTTP 客户端](/docs/http-client)：添加到你已打开的 `.http` 文件，否则添加到一个新的
  `requests.http` 标签页。请求发往 `http://localhost:<port>`。当你从 Spring Boot 运行配置启动的
  应用正在运行时，端口就是其 Web 服务器在运行控制台中声明占用的那个（*Tomcat started on port
  8081*），因此配置文件的文件、`--server.port` 参数和随机端口
  （`server.port=0`）都是正确的。否则，端口是应用从窗口的 Spring Boot 运行配置（所选的那个，否则是
  第一个）中会得到的端口：`--server.port` 参数、`-Dserver.port` 选项或
  `SERVER_PORT` 变量（它自己的，或 Editora 的环境传下去的），否则是项目在其激活的配置文件下的
  `server.port`（其“配置文件”字段、`--spring.profiles.active`
  参数、`-D` 选项或 `SPRING_PROFILES_ACTIVE`；都没有时，使用
  `application.properties` 或 `.yml` 中的 `spring.profiles.active`；完全没有时，使用
  `default`）。包含的配置文件（`spring.profiles.include`，或同样的参数、选项或变量）排在激活的配置
  文件之前，每个配置文件都会紧接着带上其组的成员（`spring.profiles.group.<name>`）。
  与 Spring Boot 相同，配置文件的 `application-<profile>` 文件优先于 `application`，后面的配置文件
  优先于前面的，`config/` 中的文件优先于旁边的文件，
  `.properties` 优先于 YAML，多文档文件中的某个文档只对其
  `spring.config.activate.on-profile` 所指的配置文件有效。像
  `${PORT:8081}` 这样的占位符会按 Spring Boot 的方式解析：先从配置的参数、`-D` 选项和变量（或应用
  在其运行之处继承的环境）中查找，然后从配置文件自身的属性中查找，最后使用其默认值。运行位置决定
  了那个环境：本地项目是本机；远程项目是远程主机；对于在部署上运行的配置，则是该部署的主机，只有
  在与它的连接处于打开状态时才会读取（Editora 绝不会只为此登录，也不会改用本机的变量）。没有任何
  设置指定端口时为 8080。`POST`、`PUT` 或 `PATCH`
  请求会带有一个待填写的 JSON 正文，像 `{id}` 这样的路径变量则留给你替换。
- **刷新**（工具栏上的箭头），或 **Spring Boot: 刷新结构**
  （`springBoot.refresh`），会针对你所在的标签页再次询问服务器。你很少需要它：当你保存 Java 文件时，
  窗口会自动再次询问，并在新结构到来之前保持树的原样（折叠、选择、滚动位置）。

该窗口显示你所打开文件的项目（在多模块构建中为某个模块），否则显示窗口的项目。如果 Spring Boot
服务器尚未为该项目运行，它会启动服务器。在多模块构建中，一个位于构建根目录的服务器为所有模块
提供服务：工具窗口、各模块的配置文件及其 Java 文件都与它通信。同一项目的第二个窗口会加入这个
服务器（就像它加入 jdtls 一样），而不是再启动一个；
运行中应用的实时注释会显示在每个打开了该文件的窗口中。当它无法做到时，会说明原因：项目不是
Spring Boot 项目、服务器已关闭或未安装（带有**安装**），或者文件夹不受信任。

## 在项目地图上

在 Spring Boot 项目中，[项目地图](/docs/project-map-code#spring-beans-on-the-map)
会用一个绿色小圆点标记声明了 Spring Bean 的文件，它的
**Spring** 标签会高亮显示这些文件。打开**显示所选内容的依赖项**后，选择一个文件还会给它的 Bean
所连接的文件，以及其 Bean 注入了它的文件着色。Spring 按类型连接 Bean，因此注入
`OrderService` 接口的控制器会显示为使用了其 `OrderServiceImpl`，尽管两者之间没有导入。

地图从 Spring Boot 服务器对源码的索引中读取这些信息，因此应用无需运行。它只询问已经在为该项目
运行的服务器（打开项目中的 Java 文件后服务器就会运行），并在服务器对项目的索引每次发生变化时
（例如你保存 Java 文件之后）再次询问。这时，打开着的 Spring Boot 工具窗口也会显示新的结构。
当服务器正在运行但尚未为项目建立索引时，**Spring**
标签会变暗，并说明它正在等待索引。

## 供智能体使用：spring_beans、spring_mappings、spring_live

三个只读工具让智能体无需阅读每个文件就能回答有关 Spring 的问题。它们既是 [MCP 工具](/docs/mcp)，也是
[Editora Agent](/docs/ai) 的工具：

- **spring_beans** 从服务器的索引中列出项目的 Bean：每个 Bean 的构造型、类型和文件，它注入了
  什么以及每个注入连接到哪个 Bean，注入它的 Bean，以及它的请求映射。
  没有连接到项目中任何 Bean 的注入，可能是 `@Value`、Spring
  Boot 自己配置的 Bean，或者是缺失的 Bean，这就回答了“为什么这个 Bean 没有被注入？”。
- **spring_mappings** 列出请求映射：方法、路径、处理程序及其位置。它可以回答“哪个端点处理
  `/orders`？”。
- **spring_live** 读取运行中应用的请求映射、Bean 名称或环境，与[运行中的应用标签页](#the-running-apps-live-data)
  相同。其中的属性值会像 actuator 那样被遮盖。

前两个工具作用于活动文件的项目，否则作用于窗口的项目；如果 Spring Boot 服务器没有运行，它们会
启动它。服务器为项目建立索引期间，第一个回答可能需要一分钟。

## 在 .properties 和 YAML 之间转换

打开 `application.properties` 时，**工具 → Spring Boot → 将 .properties 转换为 YAML**，或
**Spring Boot: 将 .properties 转换为 YAML**（`springBoot.propertiesToYaml`）会把它变成
`application.yml`，设置保持不变：文件的文本变为 YAML，文件也会被重命名。**Spring
Boot: 将 YAML 转换为 .properties**（`springBoot.yamlToProperties`）则执行相反的转换。每个命令只在
它所转换的那类文件处于活动状态时才会提供。转换由 Spring Boot 服务器完成，与 VS Code 和 Eclipse
相同，并且是一次编辑：**撤销**即可还原。

- 注释无法在转换中保留。新文件以一条说明这一点的注释开头，并列出转换中不得不更改的其他内容。
  例如：设置了两次的键会变成包含两个值的列表。
- 配置文件的文件保留其名称：`application-dev.properties` 变为
  `application-dev.yml`。
- 当新名称的文件已经存在时，转换会停止，并说明原因。

## 信任

为了了解类路径，服务器会构建项目的 Maven 模型或其 Gradle 模型，而后者会运行 Gradle 构建脚本。
在你尚未[信任](/docs/trusted-folders)的文件夹中，Spring Boot 配置文件会留在其普通语言的服务器上，
Java 文件则只使用 jdtls，直到你信任该文件夹为止（请参阅
[会加载项目构建的服务器](/docs/lsp#servers-that-load-a-projects-build)）。

## 设置

**设置 → LSP → Spring Boot** 用于开启或关闭该服务器，并保存其命令。关闭它会让 Spring Boot 配置
文件回到其普通语言的服务器，Java 文件则只使用 jdtls。
