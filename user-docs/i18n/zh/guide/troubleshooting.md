---
title: 故障排除
description: "首次启动被阻止、查找外部工具、诊断、失败的插件、应用日志、崩溃后的恢复、性能以及重置配置。"
source: d44e5e5c7c4e
---

## 首次运行时启动器被阻止

Windows 安装程序没有签名，因此 Windows 会阻止它，直到你允许为止。这只需要做一次。

- **Windows**：运行下载的 `.msi` 时，SmartScreen 会显示 *Windows 已保护你的电脑*。单击**更多信息**，然后单击**仍要运行**。安装程序会为这台计算机的所有用户安装 Editora，因此 Windows 随后会请求管理员权限，其提示会把发布者显示为*未知*。
  安装完成后，Editora 启动时不会再出现这些提示。
- **macOS**：应用已由 Apple 签名和公证。第一次打开时，macOS 会询问一次是否打开从互联网下载的应用；单击**打开**。

要检查下载的文件是否就是发布工作流构建的那一个，请参阅
[检查下载文件](/docs/getting-started#checking-a-download)。

## 找不到外部工具

语言服务器、调试适配器、`git`、`mmdc` 和文件运行器都是 Editora 启动的外部程序。从图形界面启动的应用继承的是一个被精简过的
`PATH`，其中经常缺少 Homebrew、npm 和版本管理器的目录，因此在终端中能用的工具，在应用中可能显示为“找不到”。

Editora 在启动任何程序之前，会根据你的登录 shell 加上常见的安装位置重建 `PATH`，这能恢复大多数环境（包括 nvm/fnm/asdf 按版本区分的 bin 目录）。在启动 Editora 之前激活的 Python 环境（`$VIRTUAL_ENV`、`$CONDA_PREFIX`）会保持在该 `PATH` 的最前面。
[诊断](#doctor)会显示每个功能找到的命令，或者什么也没找到。
如果仍然找不到某个工具：

- 在相应的设置页面（LSP、调试、Mermaid）中设置它的绝对路径。
- 确认它能在一个普通的登录 shell 中运行，因为 Editora 读取的就是那个 `PATH`。
- Windows 上没有登录 shell 的惯例，因此最好设置绝对路径。

## 诊断

**视图: 诊断**（`view.doctor`，位于“工具”菜单中）会打开一个占满整个标签页的健康报告，列出 Editora 各项功能所依赖的每一个外部命令：每个工具是否已安装、是哪个版本，以及 Editora 用的是不是正确的副本，并在需要修复的行上提供**安装…**、**开启**或**设置…**。
当本应正常工作的东西出了问题时，就从这里开始，并使用**复制报告**把整份报告粘贴到错误报告中。每一行和每个按钮都在
[诊断](/docs/doctor)中有说明。

### 服务器比 Editora 测试的版本旧时使用“更新…”

对于 Editora 以其测试过的版本安装的服务器或工具，当你的副本较旧时，它在“诊断”中会获得一个**更新…** 按钮。请参阅
[服务器比 Editora 测试的版本旧时使用“更新…”](/docs/doctor#update-for-servers-older-than-editoras)。

## 语言服务器启动了但什么也不做

状态栏会显示一个 **LSP: \<server\>** 段，说明服务器正在做什么（**· 启动中**、**· 工作中**、**· 索引中**、**· 无响应**、**· 已停止**），并在初始化时显示一个加载条。在“清理 Java 工作区”之后或首次打开时，**· 索引中**是正常的：大型 Java 项目可能需要几分钟才能建立索引，搜索和引用会等待它完成。*LSP: 显示服务器日志…*（`lsp.showServerLog`）
会显示它输出的内容，其中通常会指出问题所在。如果它一直无法稳定下来，请用 *LSP: 重启服务器…*（`lsp.restartServer`）重新启动它，或者用 *LSP: 重启语言服务器*（`lsp.restartServers`）重新启动所有服务器。具体到 Java，上一次运行遗留的 `jdtls` 进程可能会持有其工作区锁；加载条消失就表示握手已经完成。启动后请求却失败的服务器会在状态栏中提示（`lemminx-maven: internal error on hover — see the
log`），在连续失败三次后被停止，并在“诊断”中显示为警告，对于 Editora 安装的服务器，还会提供**安装…**；
文件夹中缺少 jar 的 Maven `pom.xml` 服务器会在“设置 → LSP”和“诊断”中报告为*不完整*，它的**安装…** 会修复它。

请求连续两次超时的服务器会被报告一次，并注明其名称：*无响应：它的请求已超时。请运行“重启服务器…”重新启动它。* 当它再次响应时，状态栏会显示*已恢复响应*。
服务器忙碌时超时不计入：例如 jdtls 仍在导入项目时，或者服务器报告有工作正在进行时。在服务器完成启动之前发送的请求也不计入。

**格式化文档**会说明它为什么什么都没改。*已是格式化状态*表示服务器回复时没有给出编辑，或者给出的编辑合起来没有任何改变（例如，一个 HTML 页面的结尾已经符合其 EditorConfig
`insert_final_newline` 的要求）；不会留下撤销步骤。否则它会显示*格式化失败：语言服务器未及时响应*、*格式化失败：语言服务器在响应前已停止*，或者*格式化失败*：加上服务器自身的错误。

## Java 在每个 import 上都显示错误，或者服务器始终不启动

在你尚未[信任](/docs/trusted-folders)的文件夹中，需要运行项目构建来加载项目的语言服务器会被暂缓。Java 的 jdtls 会在没有 Maven 或 Gradle 构建的情况下启动，因此项目的依赖和其他模块无法解析；Kotlin、Scala、Rust、Ruby、C# 和 Clojure 服务器则根本不会启动。文件中会给出提示，并带有**信任文件夹**。信任该文件夹会让服务器带着构建重新启动。请参阅
[加载项目构建的服务器](/docs/lsp#servers-that-load-a-projects-build)。

## HTML 页面中的 JavaScript 没有任何补全

如果在 `<script>` 中 `document.` 之后的补全什么也不提供，也没有参数提示，说明 HTML 服务器找不到 TypeScript 的库（它的日志中会显示 *Unable to load library*）。单独用 npm 安装的 vscode-langservers-extracted 副本（例如通过
`npm install -g` 安装）就会出现这种情况。窗口打开的第一个 HTML 页面会在横幅上提示这一点，“诊断”的 HTML 一行也会提示：单击其中任一处的**更新**，或者单击“设置 → LSP”中 HTML 卡片上的**安装…**，即可安装 Editora 自带的副本，并让 HTML 命令保持留空，以便使用该副本。请参阅
[安装](/docs/html-language-server#installing-it)。

## 语言服务器运行了错误的 Node.js

在**设置 → 构建工具**下的 **Node.js** 卡片中选择的 Node.js，会运行每一个用 npm 安装的语言服务器，而不只是 TypeScript 的服务器：HTML、CSS、JSON、YAML 和 Bash 服务器、Pyright 以及其他服务器。留空时，它们在 `PATH` 中的 `node` 上运行。项目的 `.nvmrc` 或 `.node-version` 不会改变它们，因此为项目固定的旧版 Node.js 不会破坏它们；只有 TypeScript 服务器会遵循项目的版本文件（来自 nvm），这与[运行](/docs/javascript-typescript#running)相同。当该设置指定了一个存在的 Node.js 时，原本会因缺少 Node.js 而发出警告的服务器行就不会再警告。

安装时，如果该 Node.js 旁边有 npm，就会使用它，因此即使 `PATH` 中什么也没有，通过 npm 安装的服务器也能安装。用
`npm install -g` 安装到该 Node.js 中的服务器（Bash、YAML、Pyright 和其他 npm 服务器）即使其文件夹不在
`PATH` 中也能被找到：设置、“诊断”和横幅的安装检查都会在 `PATH` 之后查找那里。如果 npm 被设置为把全局包放到别处，安装会失败并说明它们去了哪里：*npm 已经安装了它，但 Editora 找不到 yaml-language-server——npm 把它放在了 …/bin 中。请把该文件夹加入 PATH，或者在“设置 → 构建工具 → Node.js”中选择那里的 Node.js，然后重试*。

“诊断”的**安装程序的前提条件**一行同样会计入该 Node.js 及其旁边的 npm，因此 `PATH` 中没有 `node` 或 `npm` 的机器不会被报告为缺少它们；它们会被列为 *npm, node（来自“设置 → 构建工具 → Node.js”）*。

## TypeScript 功能已关闭或显示误报的错误

JavaScript 和 TypeScript 需要一个带有 `tsserver` 的 TypeScript，Editora 会安装它自己的：**设置 → LSP** 中 TypeScript / JavaScript 卡片上的**安装…** 会把 typescript-language-server 5.3.0 和 TypeScript 5.9.3 放到 Editora 的配置文件夹中，而不是你的全局 npm 文件夹中。不要为了修复服务器而全局安装更新版本的 TypeScript：

- **TypeScript 6** 会忽略 `@types/node` 和其他已安装的 `@types`
  包，除非 tsconfig 列出了它们。这样 Node.js 代码就会显示误报的错误，例如 *Cannot find name 'process'*，JavaScript 悬停时会把 Node 的 API 显示为
  `any`。“诊断”的 TypeScript / JavaScript 一行和该卡片的 **TypeScript** 一行会发出警告：*TypeScript 6.0.3：忽略 @types 包*。
- **TypeScript 7** 没有 `tsserver`，因此服务器无法启动。状态栏会显示 *JavaScript 和 TypeScript 功能已关闭：TypeScript 7.0.2 没有 tsserver*，“诊断”中的对应行也会发出警告。

无论哪种情况，请单击“诊断”中该行的**更新…**，或卡片上的**安装…**。
之后，即使是你自己安装的服务器也会使用 Editora 自带的 TypeScript，除非是在一个有自己 TypeScript 的受信任文件夹中。运行哪一个 TypeScript 以及查找顺序，请参阅 [TypeScript 和 JavaScript](/docs/javascript-typescript#language-server)。

当状态栏显示*这里唯一的 TypeScript 是此文件夹自带的，而该文件夹未被信任*时，要么用 *项目: 信任此项目的设置*（`lsp.trustProjectSettings`）信任该文件夹，要么安装 Editora 自带的 TypeScript。

## 大型 JavaScript 项目中打开的文件过多

在大型 JavaScript 或 TypeScript 项目中，TypeScript 服务器可能会耗尽文件监视器：它会监视它读取的每一个 `node_modules` 文件夹。在 Linux 上，这会表现为 *too many open files*，或者达到文件监视器上限，磁盘上的更改可能不再传达到服务器。Editora 无法向
`tsserver` 传递监视选项，因此请在项目中设置它们。把下面的内容加入 `tsconfig.json`（或
`jsconfig.json`）：

```json
"watchOptions": {
  "excludeDirectories": ["**/node_modules"]
}
```

或者提高系统的上限，例如使用
`sudo sysctl fs.inotify.max_user_watches=524288`，并把
`fs.inotify.max_user_watches=524288` 写入 `/etc/sysctl.d/` 下的一个文件中以永久保留。然后运行 **LSP: 重启语言服务器**。

## Python 的 import 显示为错误

对一个你已经安装的包显示 `Import "requests" could not be resolved`，意味着 Pyright 查看的是另一个 Python，而不是安装了该包的那个。

- 查看状态栏中的解释器项，例如
  `Python 3.13.5 (PATH)`。`(PATH)` 表示没有找到项目环境。
- 单击它，或运行 **Python: 选择解释器**（`python.selectInterpreter`），然后选择项目的环境，或者用**浏览…** 找到该环境的
  `python`。服务器会立即采用这一更改。状态栏会显示 Pyright 用于分析的解释器。
- 在项目打开之后创建的 `.venv`，以及用 `pip install` 添加的包，会在几秒钟内传达到 Pyright。无需重新启动服务器。
- 拥有自己的 `pyproject.toml`、`setup.py`、`setup.cfg` 或
  `pyrightconfig.json` 的文件夹会获得自己的 Pyright，它使用该文件夹的 `.venv`。
  uv 工作区的成员使用其工作区的 `.venv`，无论是否打开了项目。
- 名称不是 `.venv`、`venv`、`env` 或 `.env` 的环境，或者位于项目之外的环境，不会被自动找到：选择一次，项目就会记住它。
- 设置了 `venv` 的 `pyrightconfig.json` 或 `[tool.pyright]` 部分，在 Pyright 内部优先于你的选择。
- “诊断”的 **Python 解释器**一行显示同一个解释器、它的版本以及选中它的原因。它的**设置…** 会打开**设置 → LSP** 中的 Python 卡片，后备解释器就在那里设置。

请参阅 [Python 解释器](/docs/python#the-python-interpreter)。

## Python 的格式化文档什么都没改

对 Python 文件执行“格式化文档”会运行 Ruff 或 Black，先从项目的环境中查找，再从你的 `PATH` 中查找。当它没有改动文本时，状态栏会说明原因：

- **未找到 Python 格式化程序**：请在项目的环境或你的 `PATH` 中安装 `ruff` 或 `black`。
- **没有输出任何内容，因此文本保持原样**：格式化程序跳过了该文件，通常是因为它匹配了 Black 或 Ruff 的 `force-exclude` 设置。
- **结果超过 10 MB**：输出被截断了，因此不会应用。
- **请先扩大缓冲区范围再格式化**：缓冲区处于缩小范围（narrow）状态。
- **Ruff 和 Black 暂时无法格式化另一台机器上的文件**：该文件位于远程主机、WSL 或容器中。能够格式化的 Python 语言服务器仍然会格式化它。

只读文件也不会被格式化，状态栏会说明这一点。

## 项目的工具没有在其容器中运行

只有在以下条件全部满足时，项目的工具才会[在容器中运行](/docs/remote#tools-in-a-container)：

- “设置 → 远程”中的**在远程主机上运行命令**已开启。
- 容器正在运行，并且它的某个绑定挂载覆盖了项目文件夹。只有当项目文件夹本身包含
  `.devcontainer` 文件夹或 `.devcontainer.json` 文件时，才会找到 dev container。
- 你已经允许了该容器。**暂不**会一直有效，直到你重新启动 Editora；用 *容器: 在本机运行此项目的工具* 切换回来也是如此。用 *容器: 在容器中运行此项目的工具…* 选择该容器会立即允许它。

Editora 会在项目打开时以及其窗口重新回到前台时查找 dev container，最多每 30 秒一次，因此在此期间启动的容器会在你切换回该窗口时被发现。如果选择器显示没有正在运行的容器，请检查“设置 → 远程”中的**容器引擎**是否指定了你使用的引擎（`docker` 或 `podman`），以及它在终端中是否能列出你的容器。

无法连接到容器或 WSL 发行版中端口的调试会话，需要其中有 `nc`、`bash` 或 `python3`；请参阅
[端口与调试器](/docs/remote#ports-and-debuggers)。

## WSL 项目漏掉了外部更改

Windows 无法监视 `\\wsl.localhost` 共享上的文件夹。Editora 会从发行版内部监视 WSL 项目，但只有在项目的[工具在那里运行](/docs/remote#tools-in-wsl-windows)时才会这样做。在被询问时允许该发行版，并在其中安装 `inotify-tools`，这样更改就会立即显示，而不是在几秒钟之内显示。请参阅
[WSL 中的外部更改](/docs/remote#outside-changes-in-wsl)。

## Shell 脚本不显示问题或无法格式化

Bash 语言服务器需要两个辅助程序：用于诊断的 **ShellCheck** 和用于“格式化文档”的 **shfmt**。没有它们时，脚本看起来没有问题，“格式化文档”也什么都不改。脚本上方的横幅会提示这一点，并带有**安装**按钮，**设置 → LSP** 中的 **Bash / Shell** 卡片和“诊断”会显示每个程序是否找到。可以用那里的“安装…”按钮安装它们，也可以在命令面板中使用**安装: ShellCheck 和 shfmt**（`install.shellTools`）。如果你在 Bash / Shell 卡片上关闭了**使用 ShellCheck 检查**或**使用 shfmt 格式化**，请重新打开它。请参阅 [ShellCheck 和 shfmt](/docs/shell#shellcheck-and-shfmt)。

如果 ShellCheck 在运行但忽略了 `.shellcheckrc`，该文件可能位于项目的某个子文件夹中；ShellCheck 只从项目文件夹或其上级读取它。请参阅 [ShellCheck 在哪里查找 .shellcheckrc](/docs/shell#where-shellcheck-finds-shellcheckrc)。

如果某个脚本的 ShellCheck 问题似乎不见了，而其他脚本都显示了各自的问题，那么它可能是一个 zsh 脚本：ShellCheck 无法检查 zsh，问题计数器会显示**未检查**。`PKGBUILD` 按设计不显示 SC2034 或 SC2154。

服务器自身的警告（例如找不到某个辅助程序）在应用日志中（见下文）。

## Java 调试无法启动或无法应用更改

当“调试”窗口的状态行显示*未启动：导入失败*时，说明 Java 语言服务器无法导入 Maven 或 Gradle 项目，因此什么都没有构建或启动。调试控制台会列出导入的错误。修正构建文件后再次调试。当错误中提到 Java 版本时，请在**设置 → 构建工具**中选择另一个**默认 JDK**。

*未启动：构建失败*表示项目有编译错误；调试控制台会列出这些错误，并附有指向每一行的链接。

当会话期间的保存提示*代码更改未应用：程序运行在 Java N 上，但代码是为 Java M 构建的*时，说明程序运行在一个与语言服务器构建所针对的 JDK 不同的 JDK 上。请把程序的 JDK 选为**默认 JDK**，或者重新启动调试会话。程序在哪个 JDK 上运行，请参阅
[构建工具](/docs/build-tools)。

## 插件不起作用或导致 Editora 无法启动

插件在**设置 → 插件**中的行会说明它为什么没有加载或启动，而
[`--disable-plugins`](/docs/cli#flags) 会在不加载任何插件的情况下启动 Editora。请参阅
[插件：故障排除](/docs/plugins#troubleshooting)。

## 在打包构建中查看错误

打包后的应用没有可见的控制台。Editora 会把它的日志和未捕获的异常记录到**应用日志**中。这是 Editora 自己的日志，而不是你调试的程序的输出，后者在调试控制台中。

- 通过**设置 → 高级 → 显示应用日志…** 或
  **视图: 应用日志**（`view.debugLog`）打开它。
- 它还会同步写入配置文件夹中的 `editora-session.log`，因此即使崩溃也能保留下来，供错误报告使用。上一次会话的文件会保留为
  `editora-session.prev.log`，因此崩溃后重新打开 Editora 不会抹掉记录了崩溃的日志。这两个文件都不会包含在配置导出中。

**消息日志**（单击状态栏消息，或使用 `view.messageLog`）会保留本次会话中状态栏短暂消息的历史记录。消息的右键菜单中有**复制**（*消息日志: 复制*，`messageLog.copySelected`）；Ctrl+C（⌘C）或你的键位映射中的复制组合键（Emacs 中为 `M-w`）也可以复制。Esc 或你的键位映射中的取消组合键（Emacs 中为 `C-g`）会关闭它。*消息日志: 清空*会清空它。

## 报告问题

**帮助 → 报告问题…**（`help.reportProblem`，在“应用日志”窗口中也有一个对应按钮）会根据本次会话和上一次会话的应用日志准备一份错误报告。它还会列出 Editora 的版本、它运行所用的 Java、你的操作系统和你的插件，并以一行 *Settings:* 结束这一部分，说明 Editora 的设置情况：主题、语言、键位映射、界面缩放、字体大小、显示了哪些栏，以及开启了哪些功能（语言服务器、调试、Git、插件、AI 等）。这一行不包含任何路径、地址或密钥。在你看到报告之前，Editora 会替换看起来属于隐私的内容：
你主文件夹中的路径、你的用户名、电子邮件地址、URL 中的凭据、身份验证标头以及形似令牌的值。窗口会说明替换了多少处。

在任何内容离开你的计算机之前，报告会先显示出来，你也可以编辑它。
Editora 自己不会发送任何东西：

- **打开 GitHub Issue** 会复制报告，并在浏览器中打开一个已填入报告的新 issue。如果报告太长、无法放入链接，它会改为留在你的剪贴板中，供你粘贴到 issue 的*问题报告*框中。描述发生了什么，然后由你自己提交该 issue。
- **复制**和**保存…** 用于任何其他发送方式。

issue 是公开的，所以请先阅读报告，并删除任何你不想分享的内容。

当 Editora 无法启动时，请改为运行 `editora --report`（请参阅
[命令行参数](/docs/cli#flags)）。它会把同样的报告写入当前文件夹，输出报告的路径和一个新 issue 的链接，并打开这两者。它的
*Settings:* 一行来自设置文件，当该文件无法读取时也会注明。

## 崩溃或保存中断之后

- **未保存的编辑。** 如果 Editora 没有正常关闭（崩溃、被强制结束、注销、断电），下次启动时会打开**恢复未保存的编辑**，其中包含每个有未保存更改的标签页的文本。请参阅
  [崩溃恢复](/docs/undo-history#crash-recovery)。随时可以用 `file.recoverUnsavedEdits` 重新打开该列表。
- **没有完成的保存。** 有些文件是就地覆盖的，而不是被替换。在此过程中，它们之前的内容会保存在配置文件夹的
  `save-backups/` 中。如果 Editora 在中途停止，下次启动时会显示一个**未完成的保存**对话框，指出备份的名称，并提供**恢复之前的内容**、**保留当前文件**或**稍后决定**。
  “保留当前文件”会删除备份。当文件本身已不存在时，备份就是剩下的唯一副本，该按钮会变为**删除备份**。
- **以管理员身份保存。** 文件在被覆盖之前会在其旁边备份
  （`<name>.editora-backup`），如果写入失败则会恢复回去。如果也无法恢复，状态栏会指出备份的名称，并且在你恢复或删除该备份之前，对该文件的下一次管理员保存会被拒绝。
- **移动或删除文件的重构。** 如果 Editora 在重构过程中被中断，再次打开项目时会显示一个**中断的重构**对话框，列出被移到一旁的文件，并提供将它们放回原处的选项。
- **损坏的配置文件。** 启动时为空或无法读取的配置文件会被复制为 `<name>.corrupt.bak`，并在状态栏中报告，而不是被悄悄重置。请参阅
  [配置](/docs/configuration#safety-copies)。

## 两个编辑器显示不同的设置

同一配置文件夹上的两个 Editora 进程（第二个用
`--new-instance` 启动）不会覆盖对方的数据，但每一个都只有在启动时才会读取对方的更改。请重新启动看起来过时的那一个。请参阅
[配置](/docs/configuration#two-editors-on-one-config-folder)。

## 设置同步显示“同步 ⚠”

这个状态栏段表示上一次自动同步失败了；单击它会打开**设置 → 同步**，其中的“状态”行会给出原因。自动同步从不提示输入凭据，因此需要密码或 SSH 密码短语的仓库会一直失败，直到凭据助手或 SSH 代理能够提供它们。运行
**设置同步: 立即同步**（`sync.now`）即可借助你的凭据助手进行尝试。请参阅
[设置同步](/docs/settings-sync#credentials-and-failures)。

## 文件显示了错误的字符

除非有字节顺序标记或 `.editorconfig` 的
`charset` 规则另有说明，否则 Editora 会以 UTF-8 读取文件。采用其他编码的文件仍然可以打开，不会丢失任何字节，但其中的重音字符或非拉丁文字可能显示为乱码，状态栏中的编码会以警告颜色显示。单击它并选择**使用编码重新打开…**，选择文件的真实编码（Shift_JIS、windows-1251、GBK 等）。Editora 会为该文件记住这一选择。请参阅[文件编码](/docs/workspace#file-encodings)。

## 性能

Editora 力求在大文件上保持响应。当文件超过以下大小时，它会放弃开销较大的功能，并说明这一点：

| 文件具有 | 打开方式 |
| --- | --- |
| 50,000 行或更多 | 除语言服务器外一切照常，除非该语言会在更长的文件中保留它（请参阅[语言服务器](/docs/lsp)）；**设置 → 编辑器 → 性能**可设置这一行数 |
| 200,000 行或更多，或者 16 MB 或更大 | 以大文件模式和[查看模式](/docs/editing#read-only-and-view-mode)打开，没有高亮、折叠、结构、拼写检查、缩略图、撤销和语言服务器；状态行会列出关闭了哪些功能，“结构”窗口会说明它为什么是空的 |
| 有一行达到一百万个字符或更多，或者是压缩过的代码 | 以[查看模式](/docs/editing#read-only-and-view-mode)打开，并说明原因 |
| 大约 50 MB 或更大 | 只读，并限制加载量 |
| 超过剩余内存（通常是第二个或第三个非常大的文件） | 只读，作为其开头部分的一个片段打开；关闭其他大文件标签页后重新打开它即可编辑 |

因上述原因处于查看模式的文件，可以用**启用编辑**进行编辑；之后在撤销关闭期间，状态栏会显示**可编辑，无撤销**。

在一个文件内部：

| 情况 | 效果 |
| --- | --- |
| 超过 20,000 个字符的行 | 不进行语法高亮；文件的其余部分照常高亮 |
| 2,000 个字符或更长且包含超过 400 个标记的行，或者着色耗时过长的行 | 以纯文本显示 |
| 10,000 个字符的行，或者很长一段没有空格的内容（压缩过的代码、嵌入的图片） | 即使开启了[自动换行](/docs/editing#word-wrap)，文件打开时也不换行；*视图: 切换自动换行*仍可让它换行 |
| 在非常大的文件中查找 | 在后台搜索，并在当前匹配项周围最多保留 100,000 个匹配项，因此计数可能显示为“N / 100,000+”；“下一个”“上一个”“替换”和“全部替换”仍能到达每一个匹配项 |

如果编辑或滚动感觉很吃力：

- 检查是否有语言服务器正忙（LSP 加载条）。
- 试试**简易界面模式**（`view.toggleSimpleMode`），它会去掉行号槽、缩略图以及较重的功能。
- 原生构建设置了保守的堆和 GC 选项，并内置了 AOT 类缓存以加快启动；缺少缓存时只会退回到普通启动。

### 整个窗口都很卡（菜单、滚动、打字）

[活动](/docs/activity)会显示时间花在了哪里：**UI 线程延迟**、Editora 自身的 CPU，以及正在忙碌的是语言服务器、构建还是插件。

如果一切都感觉很慢，而不只是某一个文件，那么 Editora 可能是在用 CPU 绘制。它会首先向 JavaFX 请求使用 GPU；当 GPU 无法启动时，JavaFX 会退回到软件渲染。此时 Editora 会在状态栏中提示一次，[诊断](#doctor)的**图形渲染**一行会显示**软件（CPU）**，菜单打开时也不再带阴影，因为在 CPU 上重绘阴影开销很大。

在 Linux 上，常见的原因是显卡驱动更新后没有重启：驱动的库与仍在加载的内核模块不再匹配，OpenGL 无法启动。此时 `nvidia-smi` 会报告 `Driver/library version mismatch`。
请重新启动计算机。远程 X 显示（`ssh -X`）、没有 3D 加速的虚拟机或缺少驱动也会导致这种情况。要查看 JavaFX 自己给出的原因，请从终端启动 Editora，并在其 Java 选项中加入 `-Dprism.verbose=true`。

## 重置或隔离你的配置

- **设置 → 高级**中的**恢复默认值**会重置所有偏好设置，包括键位映射的选择，它会恢复为 Emacs。文本缩放会被保留，你的按键重新绑定会继续保存在你创建它们时所用的键位映射中，因此当你切换回该键位映射时它们会再次生效。
  之前的偏好设置会先保存为配置文件夹中的
  `settings.json.before-reset-<date>.bak`，状态栏会指出该文件的名称；要撤销重置，请在 Editora 关闭时把它复制回去覆盖 `settings.json`。
- **导出配置…** 会把当前使用的配置文件夹打包为 zip，用于备份或错误报告。
- 使用 `--dev` 或 `--config-dir <path>` 运行，即可使用一个独立的配置，而不影响你日常使用的配置。请参阅[配置](/docs/configuration)和
  [命令行参考](/docs/cli)。
