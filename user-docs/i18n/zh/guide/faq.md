---
title: 常见问题
description: "许可、遥测、平台、签名、哪些功能默认开启、外部工具、启动速度以及自定义。"
source: c922200a798d
---

## Editora 是免费开源的吗？

是的，它是免费的，并以 MIT 许可证发布。源代码在
[GitHub](https://github.com/adriandeleon/Editora) 上。

## 它会向外发送数据或收集遥测吗？

没有账户、没有遥测、没有分析，也不会上传崩溃信息（问题报告是一个由你选择是否附加的文件）。不会收集任何关于你或你的代码的信息。以下就是 Editora 自身通过网络发送的全部内容：

- **更新检查。** 首次启动时，欢迎页面会询问是否检查新版本，在你回答之前不会发送任何东西。如果你同意，Editora 会在启动几秒后、每天最多一次，向 GitHub 的 API 询问是否有更新的版本。它不携带任何关于你或你的文件的信息；与任何请求一样，GitHub 会看到你的 IP 地址，以及 User-Agent 中的 Editora 版本。它是**设置 → 高级 → 更新**中的一个复选框，也可以用
  `-Deditora.updateCheck=off` 启动。**关于 Editora** 会在版本号下方显示结果、上次检查得到回应的时间，以及一个**立即检查**链接。
- **通过你自己的 `gh` 访问 GitHub。** 当 [GitHub CLI](/docs/github) 已安装并登录时，打开 GitHub 仓库会列出它的拉取请求、issue 和工作流运行，以及你所在分支的检查，使用的是你的
  `gh` 凭据，并且只发送到 GitHub。在设置中关闭 **GitHub** 即可停止。
- **你信任的文件夹所请求的内容。** 一旦你[信任某个文件夹](/docs/trusted-folders)，它的 Maven 或 Gradle 构建以及加载它的语言服务器就会下载项目的依赖，XML 服务器会获取文件中指定的模式（设置 → LSP → XML：*下载模式*）。
- **你单击的东西。** 安装语言服务器或调试器、“诊断”的**检查新版本**、Maven 的**更新版本**、Markdown 预览中的远程图片（会先询问）、插件注册表，以及你运行的任何东西。
- **AI 功能**，默认关闭。如果你开启它们，你操作的文本会被发送到你配置的端点（本地模型，或者你为其提供密钥的提供商）。这就是该功能的工作方式，而且这是 Editora 中唯一会传输你代码的部分，所以它始终需要你主动选择开启。

Editora 为你启动的工具（运行、构建、终端、语言服务器）都是你自己的程序。.NET SDK 和 PowerShell 会被告知退出它们的遥测（`DOTNET_CLI_TELEMETRY_OPTOUT=1`、`POWERSHELL_TELEMETRY_OPTOUT=1`），除非你自己设置了这些变量；其他任何工具都保留其自身的设置。

[设置同步](/docs/settings-sync)同样默认关闭，它会把你的代码片段、缩写、模板、词典以及你更改过的快捷键发送到一个由你指定并拥有的 Git 仓库，不会发送到其他任何地方。

你安装的插件拥有完全访问权限，可以做它们自己的事情（见下文）。

## 支持哪些平台？

macOS（Intel 和 Apple Silicon）、Windows（x64）以及 Linux（x64 和 arm64）。
Windows on ARM 通过仿真运行 x64 安装程序。

## 我需要安装 Java 吗？

使用常规的平台安装程序时不需要；它们自带 Java 运行时。便携式 fat jar 确实需要 JDK 25（`java -jar`）。

运行你自己的 Java 代码需要 JDK，但不一定是 JDK 25。`main` 为 `public` 的单文件程序可以在 JDK 11 或更新版本上运行；紧凑源文件（顶层的 `void main`）或者不是 `public` 的 `main` 需要 JDK 25。项目可以指定自己的 JDK（在 `.jkit.toml`、`.sdkmanrc` 等文件中）；否则 Editora 使用**设置 → 构建工具**中的“默认 JDK”，再否则使用 `PATH` 中的 `java`。请参阅
[运行程序](/docs/run-debug#running-files)和
[项目的 JDK](/docs/build-tools#the-projects-jdk-maven-gradle-sbt-and-graalvm)。

## 安装程序提示它来自身份不明的开发者。

那是 Windows 安装程序，它没有签名。SmartScreen 会阻止 `.msi`，直到你允许它；随后出现的管理员提示（它为所有用户安装）会把发布者显示为*未知*。具体步骤在
[故障排除](/docs/troubleshooting#a-launcher-is-blocked-on-first-run)中。

macOS 应用已由 Apple 签名和公证：macOS 会询问一次是否打开从互联网下载的应用，仅此而已。Linux 下载文件附带 OpenPGP 签名，并且每个发布文件都有构建来源证明：[检查下载文件](/docs/getting-started#checking-a-download)。

## 哪些功能默认关闭？

比你想象的要少：只有少数会运行代码或访问网络的功能，例如插件和 AI 功能。其他一切都是开启的。驱动外部工具（例如 Git 或语言服务器）的功能会一直隐藏，直到 Editora 找到该工具，因此全新安装时界面很整洁，之后安装了工具，相应的功能就会自动出现。

[开启较大的功能](/docs/getting-started#turning-on-the-bigger-features)
列出了这两组功能，以及每个功能所需的条件。项目从一开始也是开启的；可以在**设置 → 工作区**中关闭。

## 如果 Editora 崩溃，未保存的更改会怎样？

当某个标签页有未保存的更改时，Editora 会在配置文件夹中保存其文本的恢复副本，无标题缓冲区也包括在内。如果编辑器没有正常关闭（崩溃、被强制结束、注销、断电），下次启动时会列出这些副本，并提供将它们恢复为未保存标签页的选项。恢复永远不会写入你的文件。请参阅[崩溃恢复](/docs/undo-history#crash-recovery)。

已保存的版本是另一回事：每一次更改了文件的保存都会记录在[本地历史](/docs/local-history)中。

## 我可以在多台计算机上使用同样的代码片段和模板吗？

可以，使用[设置同步](/docs/settings-sync)（Beta，默认关闭）。它通过一个你拥有的私有 Git 仓库，让代码片段、缩写、模板、个人词典以及你更改过的快捷键（在每一种键位映射中）在每台计算机上保持一致。你使用哪种键位映射不会同步，你的其他偏好设置、宏和主题也不会同步；要迁移这些内容，请复制
[配置文件夹](/docs/configuration)或使用**导出配置…**。

## 如何添加语言、代码片段或词典中的单词？

语言：把 TextMate 语法（`.tmLanguage.json`）放到配置文件夹的
`grammars` 文件夹中，相应的文件就会以该语言打开；`languages.json` 可以为它指定更多扩展名、注释标记和缩进方式
（[你自己的语言](/docs/languages#languages-of-your-own)）。为它准备的自定义语言服务器放在 `language-servers.json` 中
（[你自己的语言服务器](/docs/lsp#language-servers-of-your-own)）。对于单个文件，单击状态栏中的语言，或运行**缓冲区: 设置语言…**（`buffer.setLanguage`）。如果希望某种语言随 Editora 一起提供，请
[提交 issue](https://github.com/adriandeleon/Editora/issues)。

代码片段：在你的配置文件夹中放入一个 `snippets/<language>.json`（它们会覆盖内置的代码片段）。拼写检查：“添加到词典”会保存到 `dictionary.txt`，你可以用“拼写检查: 设置语言…”为每个文件选择语言。请参阅
[配置](/docs/configuration)和
[高亮、补全与拼写](/docs/languages)。

## 我还需要安装其他东西吗？

对于编辑、预览以及所有基于纯文本的功能，不需要。对于驱动外部工具的功能，需要，而且这是有意为之：Editora 调用你机器上已有的
`git`、`ripgrep`、语言服务器和图表工具，而不是捆绑它们自己的副本，因此你用到的是你自己的版本和你自己的配置。

缺少某个工具时，不会有任何东西出错。相应的功能会一直隐藏，直到工具出现。运行**诊断**（`view.doctor`）即可查看找到了什么、哪些只配置了一半、缺少什么，对于 Editora 能为你获取的工具，还提供安装按钮。请参阅[诊断](/docs/doctor)。

## 这是 Emacs 的克隆吗？我需要懂 Emacs 吗？

不是，也不需要。Emacs 是默认键位映射，因为编辑模型继承自 Emacs：kill ring、mark ring、`C-x r` 矩形操作、缩小范围（narrowing）、查询替换、`C-u` 前缀参数。如果这已是你的肌肉记忆，其中大部分都已经在这里了，[Emacs 传承](/features/emacs-heritage)列出了哪些被继承下来、哪些是有意没有继承的。

如果不是，请在**设置 → 键位映射**中选择 CUA、Sublime Text、VS Code 或 IntelliJ IDEA，你将永远不会遇到 `C-x` 组合键。这里没有 Elisp，每个命令都可以在命令面板中按名称找到，而不需要你事先知道。如果需要模态编辑，请开启 [Vim 模式](/docs/vim)。

## 它与 VS Code 或 IntelliJ 相比如何？

有一个专门的页面：[Editora 与其他编辑器的比较](/compare)。它包括在同一台机器上用同一种方法测得的启动数据、每个编辑器各自的强项，以及一节说明在什么情况下 Editora 可能不适合你。

## 我可以重新绑定按键或使用其他键位映射吗？

可以。在**设置 → 键位映射**中，你可以在 Emacs（默认）、CUA、Sublime Text、VS Code 和 IntelliJ IDEA 之间切换，并用内置编辑器重新绑定任何命令。更改会实时生效，并保存在 `settings.json` 中。请参阅
[键位映射与键绑定](/docs/keymaps)。

## 插件安全吗？

插件默认关闭，并且拥有完全访问权限（没有沙箱），就像 VS Code 或 IntelliJ 的扩展一样。插件注册表增加了一些防护措施（启用插件前披露其能力、对下载内容进行 sha-256 校验，以及使用 Ed25519 签名的索引），但你仍然应该只安装你信任的插件。请参阅
[插件](/docs/plugins)。

## 我的设置在哪里？如何重置？

在一个配置文件夹中（默认为 `~/.editora/`）。它的实际路径显示在**关于 Editora** 中。你可以在**设置 → 高级**中导出它或重置为默认值，也可以用 `--dev` 或 `--config-dir` 运行一个临时配置。重置前会先把之前的偏好设置保存为该文件夹中的 `settings.json.before-reset-<date>.bak`。请参阅[配置](/docs/configuration)。

## 它启动慢吗？毕竟是 Java 应用。

这是常见的假设，所以这里给出测量数据，测于 2026 年 10 月的 Editora 0.22.0。在一台搭载 Apple M5 的 14 英寸 MacBook Pro 上打开单个文件时，Editora 大约 0.52 秒显示出窗口，而 VS Code 为 0.59 秒，IntelliJ IDEA 为 2.2 秒。打开一个真实的项目文件夹时，Editora 大约需要 0.58 秒，VS Code 为 0.66 秒，IntelliJ 为 3.2 秒。领先 VS Code 不到十分之一秒是真实的，但你感觉不到；而且这些都是热重启，计时到窗口出现为止，不是冷启动，也不包括建立索引。机器、方法、注意事项以及每次运行之间的波动，都在 [Editora 与其他编辑器的比较](/compare)中。

原生构建内置了 AOT 类缓存，仅这一项就能节省大约三分之一的启动时间。如果启动或编辑感觉很慢，请参阅
[故障排除](/docs/troubleshooting#performance)。

## 为什么选择 JavaFX？

Editora 是 macOS、Windows 和 Linux 共用的一套代码库，每个平台作为一个自带 Java 运行时的应用发布，内部没有浏览器引擎。正是 JavaFX 让这一套代码库成为可能：

- **它在三个平台上都使用 GPU 绘制并用 CSS 设置样式**，主题、自定义标题栏和编辑器自身的界面都是这样实现的。
- **JVM 已经具备编辑器的大部分组件：** LSP4J 与语言服务器通信，Apache MINA SSHD 负责远程开发，JediTerm 和 pty4j 构成终端，Jackson 读取每一个配置文件。大多数值得使用的语言服务器（jdtls、Kotlin 和 Groovy 服务器、Metals、lemminx）也都是 JVM 程序。
- **Java 的工具链能管住庞大的代码库：** 空值检查不通过就是构建错误（NullAway），架构规则是会让构建失败的测试。

坦白地说，它的代价是：

- **内存。** 打开欢迎页面时约 600 MB，大型项目上会更多。像 jdtls 这样的语言服务器是第二个 JVM，有自己的堆。用本机代码编写的编辑器占用更少。
- **启动。** JVM 的启动比本机代码慢。打包构建使用裁剪过的运行时（jlink）和 AOT 类缓存，大约一秒就能显示出窗口；请参阅[它启动慢吗？](#is-it-slow-to-start-its-a-java-app)。
- **文本界面需要下功夫。** Editora 使用 RichTextFX 进行编辑，并自带它的分支（用于内联提示），以及其下层虚拟列表 Flowless 的分支（用于提升长文件的布局速度）。

没有找到答案？
[提交 issue](https://github.com/adriandeleon/Editora/issues)。
