---
title: 诊断
description: "“诊断”健康报告：它检查什么、如何阅读某一行并据此操作、语言服务器行，以及如何更新固定版本的服务器和工具。"
source: 19641fb79bc9
---

**`View: Doctor`**（“视图: 诊断”，位于“工具”菜单和命令面板中，也可从欢迎页面和消息日志的**打开诊断**按钮进入）会打开一个占满整个标签页的健康报告，列出 Editora 各项功能所依赖的每一个外部命令，思路与 `flutter doctor` 相同。它涵盖 Git 和 GitHub CLI（包括 `gh` 是否已登录）、ripgrep、GnuPG 及其用于加密文件的密码短语提示、预览和图表工具（`mmdc`、`maid`、Graphviz、PlantUML、Typst CLI）、每一个已启用的语言服务器、Python 格式化程序、ShellCheck 和 shfmt、JavaScript 项目的 ESLint、Prettier 和 Biome、Editora 支持的每一个调试适配器、运行所用的解释器（包括对 Java 的 JDK 25 检查，以及运行、调试和语言服务器共用的 Python 解释器和 Node.js）、HTTP 脚本使用的 Node.js、构建工具、AI 提供商和智能体、容器引擎（在 Windows 上还有 WSL）、提权保存、浏览器、应用内安装程序的前提条件、窗口是否在 GPU 上绘制（[图形渲染](/docs/troubleshooting#the-whole-window-lags-menus-scrolling-typing)），以及加载或启动失败的插件。

当本应正常工作的东西出了问题时，就从这里开始：它一次就能回答“工具装好了吗，版本是我以为的那个吗，Editora 用的是不是正确的那一个”。要查看这些工具此刻正在做什么以及消耗多少，请打开
[活动](/docs/activity)。**复制报告**会把整份报告放到剪贴板上，可直接粘贴到错误报告中。

![滚动到“构建工具”的“诊断”标签页：Maven、npm、Cargo、Go 工具链、Clojure CLI、Leiningen 和 jkit 0.4.0 正常，另有五个未安装；“AI 与智能体”已关闭，带有“开启”按钮；其他部分各自折叠为一行“正常”](/screenshots/docs/doctor.png "“诊断”把需要关注的内容放在最前面，并折叠所有项目都正常的部分。")

## 阅读报告

只有当窗口需要某个工具时，缺少它才算问题：打开了该语言的文件、项目中有该工具的标记文件，或者你设置了它的命令。其他情况都显示为**未安装**，并且不计入问题。**Python 格式化程序**一行（Ruff 或 Black）同样是可选的：只有在**保存时格式化 (Ruff/Black)** 开启时，它才是警告。问题和警告汇集在顶部的**需要关注**下；所有项目都正常的部分折叠为一行。

每一行显示解析出的命令及其版本或路径。出现异常时，这一行会附带一条通俗易懂的提示和修复方法：**安装…**（应用内安装程序）、用于已关闭功能的**开启**、**安装方法**，以及直达相应页面的**设置…**。下载安装时，状态行会显示已经下载了多少；**安装: 取消**（`install.cancel`）会停止下载，一分钟内没有收到任何数据的下载会被放弃。在代理之后，下载会通过 `HTTPS_PROXY` 指定的代理进行。所有探测都在 UI 线程之外运行，并且只在你打开或刷新该界面时运行。

一行中的按钮同样也是命令，作用于键盘焦点所在的那一行：
**诊断: 安装或更新检查项的工具**（`doctor.installRow`）、**打开检查项的安装说明**（`doctor.howToInstallRow`）、**打开检查项的设置**（`doctor.openRowSettings`）和**清除检查项的缓存**
（`doctor.clearRow`）；**复制检查项**（`doctor.copyRow`）、**复制检查项的路径**
（`doctor.copyRowPath`）和**在文件管理器中显示检查项的路径**
（`doctor.revealRowPath`）位于它的右键菜单中。

## 语言服务器行

在 XML 语言服务器下，**XML 模式缓存**一行显示服务器已经下载了多少内容（XML 文件所指定的模式和 DTD）以及保存的位置，即 Editora 配置文件夹中的 `cache/lemminx`，并带有一个**清除**按钮。当 XML 服务器关闭时，这一行改为位于 Maven `pom.xml` 服务器之下，无论哪种情况，它都会跟随其服务器进入**需要关注**。在 Maven 服务器下，**lemminx-maven 构件存储**一行显示 lemminx-maven 保存其解析结果的 `.lemminx-maven` 文件夹的大小（位于你的本地 Maven 仓库旁边：`~/.m2/.lemminx-maven`，或者位于 `~/.m2/settings.xml` 中 `<localRepository>` 所指定的文件夹旁边，其中的 `${env.…}` 会被展开），带有**清除**按钮，右键菜单中还有**在文件管理器中显示**。当 XML 在 Java 后备版本上运行时，XML 服务器的行会注明该后备版本（*Java 版 lemminx 0.30.1（后备）*）；当 XML 命令会加载 lemminx-maven 时，这一行显示为错误，因为 Editora 拒绝启动它。不断崩溃或请求失败的语言服务器显示为警告，带有一个重新安装它的**安装…** 按钮和一个**重启服务器**按钮，后者只重新启动该服务器；对于本窗口因其不断崩溃而停止重启的服务器，以及找不到 `node` 时的 Node.js 服务器（bash-language-server、Pyright、JSON、YAML 和其他 npm 服务器），也是如此。通过 npm 安装的服务器，其行中显示已安装的包版本。启动后立即退出的语言服务器会显示它输出的内容，而不是*正常*；关于在 glibc 早于 2.34 的 Linux 上运行 lemminx，请参阅
[安装 lemminx](/docs/xml#installing-lemminx)。如果服务器在运行你在设置中指定的命令时不断失败，则不会提供**安装…**，因为安装不会改变那个命令：它的提示会告诉你修正该命令或将其清空以使用默认命令，然后单击**重启服务器**。

当正在使用的 vscode-langservers-extracted 副本无法加载 TypeScript 的库时，**HTML** 一行会发出警告，单独用 npm 安装的任何副本都是这种情况：此时 `<script>` 中的 JavaScript 没有 DOM 或标准库，`document.` 之后没有任何补全，也没有参数提示。**更新**会安装 Editora 自带的副本，其中包含这些库，HTML 命令留空时就会使用它。只是默认文本的命令
（`vscode-html-language-server --stdio`）也算作留空，因此同样会为它提供“更新”。当 HTML 命令是你自己的命令时，提示会告诉你在设置中清空它的命令，然后单击“更新”。Editora 自带的副本在这一行中按其程序显示，即 *vscode-html-language-server --stdio（Editora 自带副本）*，而不是显示它在配置文件夹中的长路径。请参阅
[安装](/docs/html-language-server#installing-it)。

**Node.js** 一行会把已打开的通过 npm 安装的服务器（HTML、CSS、JSON、YAML、Bash、Pyright……）都算作需要 Node.js，而不只是 JavaScript 和 TypeScript。当它缺失而其中某个服务器需要它时，提示会指出那个服务器的名称；当有多个服务器需要它时，提示会列出它们并说明它们是 Node.js 脚本，并告诉你安装 Node.js，或者在**设置 → 构建工具**下的 **Node.js** 卡片中选择一个。没有 Node.js 就无法启动的服务器，其自身的行也会这样说：安装 Node.js（或者在 `PATH` 中有它的环境下启动 Editora），或者在“设置 → 构建工具 → Node.js”中选择一个，然后单击**重启服务器**。

**TypeScript / JavaScript** 一行显示服务器运行的 TypeScript 及其位置。当该 TypeScript 为 6 或更高版本时，它会发出警告：TypeScript 6 会忽略 `@types/node` 和其他已安装的 `@types` 包，除非 tsconfig 列出了它们，而 TypeScript 7 没有 `tsserver`，因此服务器无法在它上面启动。**更新…** 会安装 Editora 自带的 TypeScript 5.9，服务器随后就会使用它。当服务器的命令是你自己的命令时，提示会告诉你改为使用“设置 → LSP”中 TypeScript 卡片上的**安装…**；之后你的命令就会使用 Editora 的 TypeScript。请参阅
[TypeScript 功能已关闭或显示误报的错误](/docs/troubleshooting#typescript-features-are-off-or-show-false-errors)。


## ESLint、Prettier 和 Biome

对于根目录下有 `package.json` 的项目，**格式化与代码检查**中有 **ESLint**、**Prettier** 和 **Biome** 三行。每一行都从项目自己的 `node_modules` 中读取工具，并从工具的
`package.json` 中读取其版本；不会运行任何东西。

- **正常**：工具已安装，并且文件夹受信任。这一行显示其版本和路径。
- **未安装**（不计入问题）：项目没有 ESLint 配置，或者不使用 Prettier 或 Biome。
- **警告**：项目有配置（或者其依赖中有 Prettier，或者该工具被选为**格式化程序**），但工具没有安装；请在项目中运行 `npm install`。或者工具已安装但文件夹不受信任，而这些工具只在受信任的文件夹中运行。
- **已关闭**：设置中的**使用 ESLint 检查**处于关闭状态（仅限 ESLint 一行）。

它们的**设置…** 按钮会打开“设置 → LSP”；请参阅
[ESLint](/docs/javascript-typescript#eslint) 和
[格式化 JavaScript 和 TypeScript](/docs/javascript-typescript#formatting-javascript-and-typescript)。

## 服务器比 Editora 测试的版本旧时使用“更新…”

Editora 以其测试过的确切版本安装某些服务器和工具：
jdtls（Java）、JavaScript 调试器（js-debug）、lemminx（XML）、Maven
`pom.xml` 服务器（lemminx-maven）、gls（Groovy）、Metals（Scala）、Kotlin 服务器、clojure-lsp、bash-language-server、vscode-langservers-extracted（HTML、CSS 和 JSON 服务器）、ShellCheck 和 shfmt。更新的 Editora 可能会改用其中某一个的更新版本。当你拥有的副本比当前 Editora 测试过的版本更旧时，它在“诊断”中的行会显示为警告并列出两个版本，它的**安装…** 按钮会变为**更新…**。

**更新…** 会下载 Editora 测试过的版本，替换旧副本，并在新版本上重新启动服务器。如果下载失败，服务器会在旧副本上再次启动。设置中的“安装…”在已知 Editora 自带的副本较旧时，也会替换它。

警告的内容取决于这是谁的副本：

- **Editora 安装的。** 例如 *Editora 安装的是 0.10.0；此版本的 Editora 使用 0.11.0 进行测试。* “更新”会替换它。
- **由较早的 Editora 安装的。** Editora 会记录它安装的每个副本的版本。对于没有记录的副本，“诊断”会尽可能从其文件或程序输出中读取版本。在无法判断的情况下（例如由较早的 Editora 安装的 Kotlin 服务器），这一行会说明该副本可能较旧，并提供“更新”，它会安装测试过的版本。
- **你自己的副本较旧。** 你自己安装的语言服务器，或者在 `PATH` 中找到的 ShellCheck 或 shfmt：“更新”会安装 Editora 自带的副本并改用它，你的副本仍留在原处。只有在能判断你自己副本的版本时，“诊断”才会对其发出警告；否则这一行保持正常。
- **在设置中指定了 ShellCheck 或 shfmt 路径。** 你会收到警告，但不会提供“更新”，因为设置是有意指定那个副本的。请自己更新那个副本，或者在**设置 → LSP** 中清空该路径以使用 Editora 自带的副本。

bash-language-server 是一个全局 npm 包，而不是 Editora 文件夹中的副本。当它早于 5.7（与 Editora 配合良好的最早版本）时，它的行会发出警告，“更新”会安装测试过的 5.8.1。

vscode-langservers-extracted 通过 npm 安装到 Editora 配置文件夹中的 `plugins/lsp/web`，版本为 4.10.0。对于你自己的副本，“诊断”会从它的 `package.json` 中读取版本。

## 检查新版本

Editora 以最新版本安装许多其他服务器和工具，因此没有可供比较的测试版本。“诊断”标题栏中的**检查新版本**会向每一个工具的发布位置（npm、Go 模块代理、GitHub 和 HashiCorp）查询其最新版本。它涵盖 Pyright、YAML、Dockerfile、TOML 和 Astro 服务器、gopls、clangd、lua-language-server、tinymist、terraform-ls 和 Mermaid CLI（`mmdc`），并且只检查那些已安装且工作正常的工具。
typescript-language-server 不会被查询：Editora 以 5.3.0 版本安装它，并搭配 TypeScript 5.9.3（请参阅 [TypeScript 和 JavaScript](/docs/javascript-typescript#language-server)），当 Editora 自带的副本比这更旧时，**安装…** 会替换它。

在你单击该按钮之前不会查询任何东西：打开“诊断”或单击**刷新**都不会查询新版本。随后状态栏会说明检查的结果：你的某些语言服务器和工具有更新的版本，它们全都是最新版本，或者有些无法检查（例如在你离线时）。

有更新版本的行会移到**需要关注**下方的**有可用更新**中，摘要中也会链接到它。这一行保持正常，说明已安装的版本和最新版本，并带有一个安装最新版本的**更新…** 按钮。Editora 会保留检查的结果，直到你关闭窗口，因此“刷新”后仍会显示该组。

[上面](#update-for-servers-older-than-editoras)提到的固定版本的服务器和工具永远不会被查询：新的 Editora 版本会带来它们的更新版本，它们行中的**更新…** 会安装这些版本。由工具链保持更新的服务器（例如通过 rustup 更新的 rust-analyzer）也不会被查询。
