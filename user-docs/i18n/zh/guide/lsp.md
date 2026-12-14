---
title: 语言服务器（LSP）
description: "29 种语言服务器：Editora 如何查找和安装它们、工作区根目录、远程主机或容器中的服务器，以及服务器工作期间该做什么。"
source: 0c6455c3e758
---

Editora 支持**语言服务器协议**（Language Server Protocol），因此安装服务器后，你就能获得真正的语言智能。LSP **默认开启**：每个服务器在安装后即会启动，缺少服务器的文件会提议安装它。在你尚未信任的文件夹中，会运行项目构建的服务器会等待（请参阅[加载项目构建的服务器](#servers-that-load-a-projects-build)）。总开关是**设置 → LSP** 中的**启用 LSP（语言服务器）**。

本页介绍如何查找、安装和运行服务器。每个服务器都提供的功能见
[浏览与阅读代码](/docs/lsp-navigation)和
[通过服务器修改代码](/docs/lsp-editing)。某一语言特有的内容（其服务器的设置、额外的重构、项目设置、运行和调试）见该语言的页面：[Java](/docs/java)、
[Python](/docs/python)、[JavaScript & TypeScript](/docs/javascript-typescript)、
[HTML](/docs/html)、[CSS & JSON](/docs/html-css-json)、[XML & pom.xml](/docs/xml)、
[Shell & Bash](/docs/shell)、[Kotlin](/docs/kotlin)、[Groovy](/docs/groovy)、
[Spring Boot](/docs/spring-boot)、[Scala](/docs/scala)、[Clojure](/docs/clojure)、[Go](/docs/go)、
[Rust](/docs/rust)、[C & C++](/docs/c-cpp)、[C#](/docs/csharp)、
[Ruby](/docs/ruby)、[PHP](/docs/php)、[Elixir](/docs/elixir)、
[PowerShell](/docs/powershell)、[Dart](/docs/dart)、[Lua](/docs/lua) 和
[Typst](/docs/typst#language-server)。服务器不需要任何特殊处理的语言（YAML、TOML、Dockerfile、SQL、Terraform 和 Astro）在
[没有独立页面的服务器](#servers-without-a-page-of-their-own)中介绍。

## 服务器工作期间

通过 LSP 进度通道报告长时间运行工作的服务器（jdtls
导入并索引项目、gopls 加载包、rust-analyzer 的首次检查）会驱动状态栏的加载进度条，并在回显区中显示它们正在做什么，包括标题和百分比。每条消息都以其来源服务器的名称开头，例如 `bash-language-server: …`。

启动以一行表示已完成的消息结束，例如
`jdtls: Loaded and ready`。它会在服务器就绪并且有一小段时间没有待处理的工作后出现；对于 jdtls，这是在项目导入之后，而不是在它自己更早的“Ready”时。此后，后台工作（编辑后的诊断、一次搜索）只有在那一刻之后仍在运行时才会显示，已显示过的工作会以另一行就绪消息结束，因此最后一行永远不会看起来像是一项未完成的任务。已就绪的服务器开始但从未报告完成的工作，在服务器沉默 30 秒后即视为结束，因此就绪行以及加载进度条的结束总会到来。与刚显示的那一行重复的行会被跳过。

状态栏的 **LSP** 项会写出当前文件的服务器以及它正在做什么：**LSP: jdtls · 启动中**、导入或索引时的
**· 工作中**、请求超时时的 **· 无响应**，就绪后名称后面不再显示任何内容。当服务器被放弃时（它不断崩溃、请求失败或拒绝启动），该项会保留并标记为 **· 已停止**。单击它会打开一个菜单：重启该服务器、显示其日志、打开“问题”、“诊断”或其设置。加载进度条跟随同一个服务器：另一个文件的服务器完成工作不会让它停下。

*LSP: 显示服务器日志…*（`lsp.showServerLog`）打开某个服务器输出的内容，默认是当前文件的服务器，除非你选择另一个：它写到 stderr 的内容、它发送的每条日志消息（包括“应用日志”不收录的 Info 消息）以及它的通知。崩溃或被停止的服务器会保留其最后的日志，直到同类的另一个服务器结束。

外部文件更改会转发给正在运行的服务器，因此在 `git checkout`、切换分支、命令行构建或在外部编辑器中编辑之后，服务器的项目模型仍保持最新。在没有项目的窗口中，以及对于文件夹位于项目之外的服务器，Editora 会自己监视服务器的文件夹（隐藏文件夹、`node_modules`、`__pycache__` 和虚拟环境除外），因此由 `git` 或终端创建的模块无需重启即可解析。在会话中途终止的服务器（崩溃、被 OOM 杀死、握手失败）会在状态栏中通告，其过时的诊断会被清除，并为受影响的文件重新启动；重启次数有上限，因此不断崩溃的服务器不会被无限地重新启动。

以内部错误*回答*请求的服务器不会被误认为只是没有内容可说。错误会连同服务器自己的详细信息记录到日志中，每种请求的第一次失败会在状态栏中通告，例如
`lemminx-maven: internal error on hover — see the log`。随后悬停会显示 *悬停提示失败：…* 及原因，而不是“光标处没有文档”。连续三次内部错误且其间没有一次正常回答，会只为该项目停止此服务器：另一个项目上的同一服务器会继续运行。状态栏会说明这一点，“诊断”会把该服务器显示为警告并给出原因，*LSP: 重启服务器…*（`lsp.restartServer`）会再试一次。仅表示请求的位置已过时（快速编辑可能导致这种情况）或服务器缺少该功能的回答会被通告，但绝不会停止服务器。

自己发送错误消息的服务器，例如 rust-analyzer 的
*Failed to load workspace*，会把它显示为错误并保留在“消息日志”中，而不是作为一条会被下一条替换的状态行。

Java 调试会话在 Java 语言服务器内部运行。*重启语言服务器*会在结束调试会话前询问，而 Editora 自行发起的重启（安装 Lombok 后、调试器的插件包变化时、你信任该文件夹或更改服务器命令时）会等到调试会话结束。撤销对文件夹的信任会立即停止服务器。

## 服务器自动检测，从不捆绑

Editora 不附带语言服务器。它会在你的 `PATH` 中查找每个服务器（设置中的一个字段可以按服务器覆盖命令），找到就使用。支持二十九种服务器：

- **Java**（`jdtls`）、**TypeScript / JavaScript**（`typescript-language-server`）、
  **Python**（`pyright-langserver`）、**Go**（`gopls`）、**Rust**
  （`rust-analyzer`）、**C / C++**（`clangd`）、**C#**（`csharp-ls`）
- **Ruby**（`ruby-lsp`）、**PHP**（`phpactor`）、**Kotlin**
  （JetBrains 的 Kotlin LSP，`kotlin-lsp`）、**Groovy**（`gls`，来自 gvy）、**Clojure**（`clojure-lsp`）、
  **Scala**（Metals）、**Lua**（`lua-language-server`）、**Elixir**（ElixirLS，`elixir-ls`）、
  **PowerShell**（[PowerShell Editor Services](/docs/powershell#language-server)，运行于 `pwsh`）、
  **Dart**（[Dart 的分析服务器](/docs/dart#language-server)，`dart language-server`）
- **Astro**（`astro-ls`）、**HTML**（`vscode-html-language-server`）、**CSS**
  （`vscode-css-language-server`）、**JSON**（`vscode-json-language-server`）、
  **YAML**（`yaml-language-server`）、**XML**（`lemminx`）、**Bash**
  （`bash-language-server`）、**Dockerfile**（`docker-langserver`）、**SQL**
  （`sqls`）、**Terraform**（`terraform-ls`）、**TOML**（`taplo`）、**Typst**
  （`tinymist`）

HTML、CSS 和 JSON 服务器来自同一个 npm 包
**vscode-langservers-extracted**（从 VS Code 中提取出来的服务器），因此一次安装即可获得全部三个；请参阅 [CSS & JSON](/docs/html-css-json#language-servers)
以及 HTML 页面上的[安装](/docs/html-language-server#installing-it)。

另外还有一个**支持 Maven 的 `pom.xml` 服务器**（JVM lemminx 加上
lemminx-maven 扩展），在设置、“诊断”和状态栏中显示为 **lemminx-maven**，而 XML 服务器显示为 **lemminx**。受信任文件夹中的 `pom.xml` 会从它获得依赖、插件和 GAV 补全，而其他所有 XML
文件仍使用快速的原生 lemminx；请参阅
[pom.xml 与 Maven 服务器](/docs/xml#pomxml-and-the-maven-server)。

### 没有独立页面的服务器

这些服务器只需要本页所述的内容。每个服务器在
**设置 → LSP** 中都有一张卡片，带有其命令和一个 **安装…** 按钮：

| 语言 | 服务器 | 文件 | 安装方式 |
| --- | --- | --- | --- |
| YAML | `yaml-language-server` | `.yaml`、`.yml` | npm |
| TOML | `taplo` | `.toml`，例如 `Cargo.toml` 和 `pyproject.toml` | npm |
| Dockerfile | `docker-langserver` | `Dockerfile` 和 `Containerfile`，也包括带后缀的，例如 `Dockerfile.dev` | npm |
| SQL | `sqls` | `.sql` | `go install`（需要 Go） |
| Terraform | `terraform-ls` | `.tf`、`.tfvars`、`.hcl` | 下载的发布版本 |
| Astro | `astro-ls` | `.astro` | npm，需要 TypeScript SDK（请参阅[一键安装](#one-click-install)） |

它们提供服务器所提供的功能：诊断、补全、悬停、大纲，以及在服务器支持格式化时的“格式化文档”。为这些文件着色的语法列在
[支持的语言](/docs/languages#supported-languages)中。

**设置 → LSP** 一次显示一种语言的服务器：在
**语言**中选择。在设置中搜索会忽略这一选择，显示所有有匹配项的语言。每个服务器在那里都有一张卡片：启用开关、带有 **浏览…** 的命令字段，以及一行 **已检测到** 信息，例如 *jdtls：已找到（/usr/bin/jdtls）* 或 *rust-analyzer：未找到*，缺少服务器时还有一个 **安装…** 按钮。命令留空时使用你 `PATH` 中的程序。当
**启用 LSP（语言服务器）** 关闭时，卡片会变灰，并有一条说明提示你开启它。内嵌提示、Code Lens 和其他服务器功能的开关位于“设置 → 代码补全”的
**语言服务器功能**卡片中；LSP 页面有指向那里的链接。
[诊断](/docs/doctor)会在一个地方报告每个已启用服务器的同样的检测结果。

### 你自己的语言服务器

Editora 没有服务器的语言可以使用你自己的服务器：任何通过标准输入和输出使用语言服务器协议的程序都可以。运行
**LSP: 编辑语言服务器**（`lsp.editCustomServers`）；它会打开
[配置文件夹](/docs/configuration#config-directory)中的 `language-servers.json`，首次打开时会写入一个带注释的示例：

```jsonc
{
  "servers": [
    {
      "id": "zls",
      "name": "ZLS",
      "command": ["zls"],
      "languages": ["zig"],
      "rootMarkers": ["build.zig", ".git"],
      "initializationOptions": {},
      "settings": { "zls": { "enable_snippets": true } }
    }
  ]
}
```

- `command` 是程序及其参数，每个一个字符串。只写名称时会在你的 `PATH` 中查找。
- `languages` 是编辑器的语言 id：Editora 的语言之一（状态栏中的名称），或[你自己的](/docs/languages#languages-of-your-own)语言之一。由 Editora 某个服务器负责的语言仍归它所有；要为它运行另一个程序，请在“设置 → LSP”中更改该服务器的命令。
- `rootMarkers` 是标记项目根目录的文件：文件上方最近的包含其中之一的文件夹就是服务器的工作区。没有它们时，工作区是仓库（`.git`）。
- `initializationOptions` 在服务器启动时发送。`settings` 按节（`zls` 或
  `zls.enable_snippets`）回答服务器的 `workspace/configuration` 请求，并作为 `workspace/didChangeConfiguration` 发送。
- `"enabled": false` 让服务器留在文件中但不启动它。

在 Editora 中保存该文件，会启动它新增的服务器，并停止它移除的服务器。“设置 → LSP”在页面顶部列出你的服务器，带有用于打开该文件的 **编辑…**，[诊断](/docs/doctor)会像检查 Editora 自己的服务器一样检查每一个：能否找到其程序，以及它是否持续失败。它的 **设置…** 会打开 `language-servers.json`。你自己的服务器会获得 Editora 为每个服务器提供的一切：“问题”中的诊断、补全、悬停、转到定义、引用、重命名、代码操作、格式化等等，只要服务器提供这些功能。它也可以在
[远程主机](#language-servers-on-a-remote-host)上或容器中运行，并在那里使用同样的命令。该文件只属于配置文件夹；项目不能添加服务器。

[插件](/docs/plugins#languages-and-language-servers)可以以同样的形式带来服务器，它的运行方式与你的服务器相同：只在 LSP 开启时运行，经过同样的“诊断”检查，并在“设置 → LSP”和“诊断”中带插件名称列出。你自己的服务器优先于插件的服务器：
`id` 相同的服务器会替换它（因此
`{"id": "<its id>", "command": ["x"], "languages": ["x"], "enabled": false}`
可以关闭它而不必关闭插件），你的服务器负责的语言也仍归你的服务器所有。插件的服务器永远不会接管 Editora 某个服务器负责的语言。

### 按项目覆盖

项目可以提交一个 `.editora/settings.json`，指定**某种语言运行哪个服务器以及是否运行它**，这会为打开该项目的任何人覆盖其全局偏好。它还可以设置
[Bash 服务器的选项](/docs/shell#bash-server-options)和
[HTML 服务器的选项](/docs/html-language-server#settings--lsp--html)。这适用于一个仓库需要
JDK 17 服务器而另一个需要 JDK 25 服务器的情况，在它们之间切换时没有人需要记得去改设置。同一个文件还可以设置缩进、标尺、构建命令和调试器程序；请参阅
[项目](/docs/workspace#settings-a-project-can-commit)以及
[配置](/docs/configuration#inside-a-project)中的完整列表。

因为这些命令是在你的机器上运行的程序，所以它们只适用于**受信任的文件夹**。在不受信任的文件夹中，项目的服务器命令（以及任何重新启用你已关闭的服务器的尝试）都会被忽略，直到你运行
*项目: 信任此项目的设置*（`lsp.trustProjectSettings`）。

“设置 → LSP”显示的是你自己的命令。当窗口中的项目覆盖了某个服务器时，该服务器的卡片会说明这一点：项目运行哪个命令、在你信任之前它要求运行哪个命令，或者它开启还是关闭了该服务器。

远程项目的 `.editora/settings.json` 不会被读取；请改为在“设置 → 远程”中为主机设置服务器的命令（请参阅
[远程主机上的语言服务器](#language-servers-on-a-remote-host)）。

### 加载项目构建的服务器

有些服务器仅仅为了加载项目就会运行项目自己的代码：Gradle 构建的脚本、Maven 构建扩展、Rust 构建脚本和过程宏、
`Gemfile` 和 Ruby LSP 插件、MSBuild 项目、Leiningen、项目自己的 npm 包、Terraform 提供程序、Composer 自动加载器。在你尚未[信任](/docs/trusted-folders)的文件夹中，Editora 会阻止这些行为：

| 服务器 | 在不受信任的文件夹中 |
| --- | --- |
| Java (jdtls) | 不加载 Maven 或 Gradle 构建而启动。语法检查、JDK 的类型以及文件内的导航仍然可用。 |
| Kotlin | 当文件夹中有 `pom.xml`、`build.gradle(.kts)` 或 `settings.gradle(.kts)` 时等待。 |
| Groovy | 当文件夹或其下一级文件夹中有 Gradle 或 Maven 构建（或其包装器）或 `.bsp` 文件夹，或者父文件夹中有 `settings.gradle(.kts)` 时等待：服务器启动时会解析构建的依赖。 |
| Spring Boot | 不使用：Spring Boot 的 `application.properties` 或 `.yml` 仍使用其普通语言的服务器。该服务器会构建项目的 Maven 模型或 Gradle 模型，而后者会运行构建脚本。 |
| Scala (Metals) | 当文件夹中有 `build.sbt`、`build.sc`、`build.mill`、`build.mill.yaml` 或 `project.scala`，或者有 `.bsp` 或 `.bloop` 文件夹时等待。 |
| Rust (rust-analyzer) | 当文件夹或其下任一一级文件夹（包括点文件夹和 `build/`）中有 `Cargo.toml` 或 `rust-project.json`，或者父文件夹中有其中之一时等待。 |
| Ruby (Ruby LSP) | 总是等待：服务器会加载文件夹中任何位置的每个 Ruby LSP 插件（`ruby_lsp/**/addon.rb`），并对此处或父文件夹中的 `Gemfile` 运行 Bundler。 |
| C# (csharp-ls) | 当文件夹或其下最多两级的文件夹中有解决方案、项目文件或 `Directory.Build.props`/`.targets`，或者父文件夹中有 `Directory.Build.props`/`.targets` 时等待。 |
| Clojure (clojure-lsp) | 当文件夹中有 `project.clj`、`build.boot`、`shadow-cljs.edn` 或 `.lsp/config.edn`（它可以指定类路径命令）时等待。`deps.edn` 或 `bb.edn` 会作为数据读取，不会阻止它。 |
| Dart（分析服务器） | 当文件夹或父文件夹中有 `analysis_options.yaml` 时等待，该文件可以指定服务器会运行的分析器插件。 |
| Elixir (ElixirLS) | 当文件夹中有 `mix.exs` 时等待：服务器会编译 Mix 项目，而 `mix.exs` 是 Elixir 代码。 |
| Astro (astro-ls) | 当文件夹或父文件夹中有 `node_modules` 时等待：服务器会从中加载项目的框架包和 Prettier。 |
| Terraform (terraform-ls) | 当其下最多三级的某个模块中有 `.terraform` 文件夹时等待：服务器会启动安装在那里的提供程序以获取其架构。 |
| PHP (Phpactor) | 当文件夹中有 `vendor/autoload.php`、`.phpactor.json` 或 `.phpactor.yml` 时等待：服务器会加载 Composer 自动加载器，其配置可以开启 `vendor/bin` 中的工具。 |

太大而无法搜索完的文件夹（超过 400 个文件夹）会被视为有构建，因此服务器会等待，而不是在没有完全查看过的文件夹上启动。

这些语言的文件会说明这一点，并提供 **信任文件夹** 和 **暂不**。该按钮会立即信任该文件夹；消息旁边的 **信任会允许什么？**
会列出信任允许该文件夹运行的所有内容，并在那里询问。
**工作区: 信任此文件夹** 会询问同样的问题。在此之前，状态栏会说明服务器在没有项目构建的情况下运行（仅语法检查）。信任会让服务器带着构建重新启动；在“设置 → 高级 → 受信任的文件夹”中移除信任会再次停止它。旁边没有构建的单独文件会照常启动其服务器。其他服务器（包括 Pyright）不会受到阻止。

## 一键安装

如果某个服务器没有安装，Editora 可以为你获取它。除了两个服务器之外，其余每个服务器都通过下面某一种渠道安装，按服务器选择。这两个例外依赖你自己安装的东西：**Dart** 的分析服务器是 Dart SDK（因而也是 Flutter SDK）的一部分；**PowerShell** 的服务器
PowerShell Editor Services 来自 VS Code 的 PowerShell 扩展或其发布 zip 包（请参阅[安装 PSES](/docs/powershell#installing-pses)）。这些渠道是：

- **npm** 包（Astro、Bash、YAML、Dockerfile、TOML、Python/Pyright），需要 Node。
- 用于 TypeScript / JavaScript 的**固定版本 npm 包**：typescript-language-server
  5.3.0 和 TypeScript 5.9.3，用 npm 安装到 Editora 自己的文件夹中，而不是全局安装（请参阅 [TypeScript 和 JavaScript](/docs/javascript-typescript#language-server)）。它们需要 Node。
- 用于 HTML、CSS 和 JSON 的一个**固定版本 npm 包**：vscode-langservers-extracted
  4.10.0，用 npm 安装到 Editora 自己的文件夹中，而不是全局安装（请参阅[安装](/docs/html-language-server#installing-it)）。它需要 Node。
- 使用语言自身包管理器的**工具链**安装（Go、Ruby、
  C#、Rust、PHP，以及 SQL，其 `sqls` 用 `go install` 安装），只有当该工具链已在你的 `PATH` 中时才会运行。
- 按操作系统和架构下载的**二进制**发布版本（clangd、terraform-ls、
  Lua，以及用于 Typst 的 tinymist），每个都会根据发布者列出的 SHA-256 进行校验（GitHub 的发布摘要，或 HashiCorp 的 `SHA256SUMS`），然后解压到你的配置文件夹中。不匹配的下载不会被安装。
- **ElixirLS**，Elixir 的服务器和调试器合二为一，来自其固定的 0.31.1
  发布 zip 包，并根据其 SHA-256 进行校验（**设置 → 调试** 中 Elixir 卡片上的 **安装…**）。它首次启动时会用你的 Elixir 编译自身，这需要一两分钟。它也会编译你的 Mix 项目，因此会等到你信任该文件夹。
- 用于 XML 服务器 lemminx 的**固定版本原生二进制文件**，来自某个 vscode-xml
  发布版本，zip 包和程序都会根据该发布版本的 SHA-256 进行校验（请参阅[安装 lemminx](/docs/xml#installing-lemminx)）。
- 用于 Java 服务器 Eclipse JDT LS 的**固定发布版本**（版本号见
  [Java 服务器与你的项目](/docs/java#language-server)），根据其固定的 SHA-256 校验后解压到你的配置文件夹中。之前安装的服务器会保留其版本，直到你再次安装。
- 用于 Kotlin 服务器的**固定发行版**，根据其公布的校验和进行校验。下载约 370 MB，安装后约 1.2 GB，因为它自带 Java 运行时，所以 Editora 会在开始前先询问。
- 用于支持 Maven 的 `pom.xml` 服务器的**带依赖的 JVM zip 包**，它需要 JDK，另外还有 zip 包中没有包含的三个来自 Maven Central 的 jar，每个都根据其公布的校验和进行校验。在保留安装之前，会先启动服务器并向它发送一个请求。
- 用于 Groovy 服务器（`gls`，来自 gvy）的**单个 jar**，固定为某个发布版本，并根据其公布的校验和进行校验。它运行在为构建和运行选择的 JDK 上（Java 17 或更高版本）。
- 用于 clojure-lsp 的**固定版本原生二进制文件**，每种操作系统和架构一个，解压前都会根据其 SHA-256 进行校验。它不需要 JVM。
- 用于 Scala 服务器 Metals 的 **Coursier**，Metals 只以 Maven 构件的形式发布：Editora 会下载 coursier 的启动器（固定版本，并根据其公布的校验和进行校验），由它把 Metals 的 jar 获取到你的配置文件夹中。它运行在为构建和运行选择的 JDK 上（Java 17 或更高版本）。

有三个入口：**设置 → LSP** 中每个服务器的 **安装…** 按钮；打开缺少服务器的文件时编辑器内的**横幅**
（用 `view.toggleInstallPrompts` 关闭这一提示；它的 **暂不** 对窗口中该类型的所有文件都有效）；以及 **安装: 语言服务器…**
选择器（`install.languageServer`）。安装后，服务器会被自动检测到，无需重启即可启用。Editora 从不安装底层运行时（Node、Python、Go……）；如果缺少某个运行时，它会告诉你需要先安装哪一个。

Editora 无法安装的服务器（Dart 的、PowerShell 的，或你在
`language-servers.json` 中自己的服务器）在已开启但未找到时也会显示横幅：它会写出 Editora 查找的程序，其按钮会打开设置该命令的地方（“设置 → LSP”中该服务器的卡片，或者对于你自己的服务器是 `language-servers.json`）。**暂不** 的效果与安装横幅相同。

**LSP: 切换服务器…** 和 **LSP: 设置服务器命令…** 按名称列出每个服务器，你自己的排在最后；选择你自己的服务器会打开
`language-servers.json`，它的开关和命令都在那里。你在那里设置的命令即使既不在你的
`PATH` 中、也不是可执行文件，仍然会被保存（它可能是为远程主机准备的），状态栏会警告该服务器可能无法启动。

Bash 服务器使用 ShellCheck 进行检查，使用 shfmt 进行格式化，但它自己不安装这两者。Editora 会单独安装它们；请参阅
[ShellCheck 和 shfmt](/docs/shell#shellcheck-and-shfmt)。

在现有版本之上安装可以安全地重试。下载的服务器会解压到已安装的服务器旁边，只有在它完整且确实是预期的工具时才会替换后者，因此失败或中断的安装会让可用的版本保持原样。

对于 Astro，启动时还会找到 `astro-ls` 所需的 TypeScript SDK，无论它被提升到了工作区中，还是 Editora 自己的 TypeScript 5.9.3，也就是 [TypeScript / JavaScript 服务器](/docs/javascript-typescript#language-server)使用的那一份。项目内的 TypeScript SDK 只会从受信任的文件夹加载；否则 Editora 会使用自己的或服务器旁边的那一份，或者在你信任该文件夹之前不启动服务器。当文件夹中有
`astro.config.*` 或打开了 `.astro` 文件时，信任提示会列出该 SDK。

## 工作区根目录与生命周期

每个工作区根目录运行一个服务器。根目录是当前项目，否则是最近的构建标记（`pom.xml`、`package.json`、`go.mod`、`Cargo.toml` 等）所在位置，再否则就是文件所在的目录。同一项目中相同语言的文件共享一个服务器。Python 会先查找自己的标记，项目中的 Python 子项目会获得自己的服务器；请参阅
[Python 子项目](/docs/python#python-sub-projects)。没有项目、上方也没有 `package.json` 或 `.git`（位于你的主文件夹或其上方的不算）的 HTML 页面，以其站点根目录为根，这与 HTML 实时预览使用的是同一条规则：最近的包含
`index.html` 的文件夹，然后只要上一级文件夹也包含一个就继续向上，但绝不会进入你的主文件夹、下载、桌面、文档或临时文件夹。因此整个静态站点共享一个服务器，它的 `/css/…` 链接能够解析，Ctrl 单击与浏览器的结果一致。上方有 `package.json` 或 `.git` 的页面则以那里为根，而预览仍然提供其站点根目录，因此只有当那个文件夹就是站点根目录时两者才一致（请参阅
[提供哪些内容](/docs/html-live-preview#what-is-served)）。对于项目之外的页面，即使没有运行服务器，对 `/…` 链接执行“转到定义”以及标记检查也会使用服务器的根目录。

直接位于你的主文件夹、临时文件文件夹或驱动器顶层的文件（`~/.bashrc`、`/tmp/x.sh`）以整个该文件夹为根。Editora
会告诉 Bash 服务器不要扫描这样的文件夹寻找其他脚本，因此打开一个单独的文件不会遍历你的整个主文件夹。该文件本身仍然可以获得诊断、补全和导航。

**一个服务器进程可以服务多个根目录。** 能随时接收工作区文件夹增减的服务器（Pyright、gopls、rust-analyzer、yaml-language-server
以及其他在启动时声明支持的服务器），会把同一窗口的第二个根目录作为又一个工作区文件夹接收，而不是启动第二个进程：例如 Python 子项目，或来自另一个仓库的 Go 文件。每个根目录保留自己的设置，例如 Python 子项目自己的 `.venv`，其诊断和“转到定义”照常工作。根目录在其最后一个文件关闭三分钟后离开服务器的工作区，你再次打开其中的文件时它会回来。
Java、XML、Maven、
HTML、Bash、TypeScript 和 Astro 服务器在启动时使用取自其根目录的设置，因此仍然每个根目录运行一个；不接收工作区文件夹的服务器（typescript-language-server），以及远程主机上、容器中或 WSL 中项目的每个服务器也是如此。加载项目构建的服务器（例如 rust-analyzer）只有在两个根目录都是受信任的文件夹时才会添加根目录，撤销已加入根目录的信任会重启它。用
`-Deditora.lsp.multiRoot=false` 启动 Editora，即可恢复为每个根目录一个服务器。

服务器**按标签页在你访问时启动**，而不是在会话恢复时一次全部启动；它们会**在最后一个文件关闭时关闭**，但有三分钟的宽限期，因此重新打开文件时服务器仍保持就绪。智能体在没有打开文件的情况下向项目的服务器提出的问题（它的问题、引用、符号、一个定义或一次悬停）也算作使用：服务器会在其最后一个文件关闭和最后一个问题提出这两者中较晚的那个时间点之后三分钟停止。

**大型服务器轮流运行。** jdtls（Java）、Kotlin 服务器和 Metals（Scala）每个占用一到两 GB 内存，为大型项目建立索引会让好几个核心忙上一分钟。在大型项目（2,000 个或更多 Python 文件）上，pyright（Python）也加入它们：搜索整个项目（转到工作区中的符号、查找引用、智能体的符号搜索）会让它读取每个文件，之后它会占用 1.5–4 GB。无论你打开了多少窗口和智能体工作树，Editora 根据你计算机的内存，同时最多运行其中一到六个（8 GB 时一个，16 GB 时两个，32 GB 时五个，64 GB 或更多时六个），并且同时最多让一到三个从头为项目建立索引（32 GB 和 8 核时更多）。超出限制的服务器会等待，状态栏会说明这一点（“jdtls: Java 正在等待空闲名额”）；另一个服务器停止时它就会启动。一个文件全部关闭、且在最近三分钟内没有智能体向它提问的服务器，会被立即停止以腾出位置，而不是等到宽限期结束。之前打开过的 Java 项目会在几秒内从其保存的索引再次启动，不会等待其他项目的索引。在大型项目（2,000 个或更多 TypeScript 和 JavaScript 文件）上，获得比 Node 默认值更多内存的 TypeScript 服务器（参见 [JavaScript & TypeScript](/docs/javascript-typescript#language-server)）也会计入，按其内存加权。其他服务器（使用默认内存或在较小项目上的 TypeScript、XML……），以及较小项目上的 pyright，从不等待。pyright 和 TypeScript 从不等待其他项目的索引，只等待名额。

**同一个项目上的两个窗口共享它的语言服务器。** 第二个窗口会加入第一个窗口运行的服务器，因此 Java 项目不会被导入两次，第二个窗口也不会占用额外内存（一个 jdtls 大约占用 1.5 GB）。在这台计算机上运行的每个服务器（pyright、gopls、rust-analyzer……）都是如此；远程项目的服务器属于它的窗口。两个窗口都显示它的诊断；在 jdtls 仍在导入项目时打开的窗口，会等它完成后才说项目已就绪。服务器提出的问题，例如要导入哪个类，会发到你正在工作的窗口。关闭一个窗口会把服务器留给另一个窗口，最后一个窗口关闭时它才会停止。在任一窗口中重启它都会为两个窗口重启，另一个窗口会在新服务器上重新打开它的文件。Spring Boot 服务器也以同样的方式在窗口之间共享。

*LSP: 重启服务器…*（`lsp.restartServer`）重启一个服务器，默认是当前文件的服务器，除非你选择另一个，其他所有服务器继续运行。
*LSP: 重启语言服务器*（`lsp.restartServers`）重启窗口中所有项目上的每个服务器。当 Java 调试会话在 Java 服务器内部运行时，两者都会先询问，因为重启服务器会结束该会话。远程主机上、容器中或
WSL 中的项目仍然是每个窗口一个服务器。

jdtls 会为你打开过的每个 Java 文件夹保留一个索引，位于配置文件夹的
`jdtls-workspaces` 下：每个约 40 MB，而且常常远不止于此。
**LSP: 清除 Java 索引缓存**（`lsp.clearJavaIndexCaches`）会删除所有没有正在运行的服务器使用的索引，并报告释放的空间；正在使用的索引会被保留并计数。jdtls 会在项目下次打开时重建其索引。LSP 关闭时它同样可用。

JDK 和你的库的索引为所有项目只保留一份，位于 `jdtls-workspaces` 旁边的 `jdtls-shared-index` 中，因此每个后续的项目或工作树只会增加它自己的源代码。该命令也会清除那个文件夹，但只在没有 Java 服务器运行时（无论在此窗口还是任何其他 Editora 中）；否则它会保留该文件夹，并把它计入正在使用的索引。

没有 `.java` 名称的 Java 文件（不带扩展名的 `java --source 25`
shebang 脚本，或在状态栏中设为 Java 的文件）会以一个临时的 `.java` 副本呈现给 jdtls，因为 jdtls 只处理名为 `.java` 的文件。它可以获得补全、悬停、大纲和语法错误，补全添加的导入会放在 `#!` 行下方。该副本位于任何项目之外，因此不会报告类型错误。远程文件夹中的脚本不会获得副本。

## 远程主机上的语言服务器

一旦主机
[被允许运行命令](/docs/remote#allowing-a-host-to-run-commands)，[远程文件夹](/docs/remote)中的文件就由在该主机上运行的语言服务器提供服务：补全、悬停、诊断、转到定义、重命名等功能都与本地文件一样工作。服务器是主机的 `PATH` 找到的那一个。要使用另一个，请在“设置 →
远程”的**语言服务器**下为该主机添加一行 `server = command`，例如 `python = basedpyright-langserver --stdio`。在“设置 → LSP”中设置的命令，只有当它是单纯的程序名而不是本机上的路径时，才会在主机上使用。

- 项目所在主机上的所有文件共享项目的服务器，包括项目文件夹之外的文件，例如通过“转到定义”到达的库源代码。
- 重命名和其他跨文件编辑会在主机上创建、移动和删除文件。
- **`pom.xml`** 使用主机上的普通 XML 服务器，除非该主机有一行 `maven-pom = command`，或在“设置 → LSP”中设置的单纯程序名，指定了那里的 Maven 服务器。Editora 自己的副本从本机上的文件夹运行，永远不会发送到主机。在容器或 WSL 中也是如此。
- **Python**：主机上的 Pyright 会被告知项目的虚拟环境（使用主机上的名称），它在那里的查找方式与[运行](/docs/run-debug)查找的方式相同，否则使用主机自己的 `python` 工具。状态栏项会写出它的名称，例如
  `python (.venv)`，而无需在本机上运行它。如果连接断开，则使用主机自己的 `python3`。
- **Java** 同样可用：jdtls 在主机上运行，使用主机的 JDK，并把索引保存在那里的 `~/.cache/editora` 中。
  *LSP: 清除 Java 索引缓存*只清除本机上的索引。
- 在主机上更改的文件，例如在终端中执行 `git pull` 后，会在 Editora 窗口回到前台时传给服务器，并且在窗口保持在前台期间每分钟传一次。每次检查最多列出 300 个文件夹和 5,000 个文件，并跳过虚拟环境。
- 失去连接会停止主机上的服务器而不报告崩溃，重新连接会再次启动它们。
- Astro 服务器目前还不能在主机上运行。

## 容器或 WSL 中的语言服务器

工具[在容器中运行](/docs/remote#tools-in-a-container)的项目，或者在 Windows 上工具[在 WSL 发行版中运行](/docs/remote#tools-in-wsl-windows)的项目，其语言服务器也在那里运行，每个都是容器或发行版的
`PATH` 找到的那一个，并且会用文件在其内部的名称告知它们。在“设置 → LSP”中设置的命令，只有当它是单纯的程序名时才会在那里使用。

- 当项目的工具移入或移出容器时，在另一侧启动的服务器会被停止，其文件会在正确的一侧重新打开。
- **Java**：jdtls 在内部运行，使用在那里找到的 JDK，并把索引保存在内部的
  `~/.cache/editora` 中，因此只要容器还在，Editora 重启后索引仍会保留。*LSP: 清除 Java 索引缓存*只清除本机上的索引。
- **Python**：内部的 Pyright 会被告知项目的虚拟环境在内部的名称，与远程主机上相同。
- 在内部更改的文件以与远程主机相同的方式传给服务器：在窗口回到前台时，以及窗口保持在前台期间每分钟一次。
- Astro 服务器目前还不能在容器或发行版中运行。

## 查找服务器的可执行文件

从图形界面启动的应用继承的是一个精简过的 `PATH`，它常常缺少 Homebrew、npm 和版本管理器的目录。Editora 在启动服务器之前，会根据你的登录 shell 以及常见的安装位置重建 `PATH`，从而找回 nvm 各版本的 `node` bin 目录之类的路径。如果仍然找不到某个服务器，请在设置中设置它的绝对路径。详情请参阅[故障排除](/docs/troubleshooting#external-tools-arent-found)。

## 说明与限制

文件加载完成后才会发送给服务器，其全部文本都包含在一条打开消息中。服务器从不会先看到一个空文件，因此 XML 文件在打开时不会短暂地显示“Premature end of file”错误。告知服务器的缩进（快速修复和生成的文件都会遵循它）是从文件中读取的，并在你编辑时保持更新。对于接受增量同步的服务器（大多数都接受），文档同步是**增量的**，并定期进行一次完整的重新同步作为防止分歧的安全网；在支持标记增量的服务器上，语义高亮只传输发生变化的部分。默认会丢弃未打开文件的诊断，以便让“问题”窗口专注于你正在编辑的内容，需要时可以用上文提到的整个项目选择器取消这一限制。
Java 可以[在保存时整理导入并格式化](/docs/java#java-only-assists)，JavaScript 和 TypeScript 有自己的
[保存时操作](/docs/javascript-typescript#actions-on-save)，Python 可以用 Ruff 或 Black
[在保存时格式化](/docs/python#formatting-python)；其他所有服务器支持格式化的语言都可以
[保存时用语言服务器格式化](/docs/lsp-editing#format-on-save)。

协议库是 **LSP 3.18 / DAP 1.70**。它扩展的两个字段会影响 Editora。诊断的消息可以是标记而不是纯文本；
Editora 会使用标记中的文本，因此波浪线总是带有其解释。文档编辑可以是携带 `${1:name}` 占位符的**代码片段**编辑。
Editora 会**拒绝**这种编辑而不是应用它，因为把它作为纯文本插入会把占位符标记写进你的文件。这与已经适用于文件创建和删除的全有或全无规则相同；实际上没有服务器会发送这种编辑，因为 Editora 没有声明这项能力。

## 服务器能做什么

- [浏览与阅读代码](/docs/lsp-navigation)：来自语言服务器的转到定义、引用、符号、调用和类型层次结构、悬停、签名帮助、内嵌提示、Code Lens 和诊断。
- [通过服务器修改代码](/docs/lsp-editing)：代码操作、快速修复、带预览的重命名、Java 重构、格式化，以及服务器提供的折叠范围和选择范围。
