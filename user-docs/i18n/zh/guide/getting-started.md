---
title: 入门
description: "安装 Editora，打开第一个文件，并学会以键盘为先的基本操作。"
source: a4694eb0183f
---

安装 Editora，打开一个文件夹或文件，并学会让它用起来飞快的
几个按键。

## 安装

每个发行版都有自带 Java 运行时的原生安装包，因此
无需再安装其他任何东西。可以从
[发行版页面](https://github.com/adriandeleon/Editora/releases/latest)（或
[首页](/)上自动识别操作系统的按钮）获取，也可以让包管理器替你下载并
更新 Editora。

| 你的系统 | 最佳选择 | 也可以用 |
| --- | --- | --- |
| 搭载 Apple Silicon 的 Mac | [Homebrew](#package-managers)，或 `Editora-<version>-macos-arm64.dmg` | |
| Intel Mac | `Editora-<version>-macos-x64.dmg` | |
| Windows x64 | `Editora-<version>-windows-x64.msi` | 便携 jar |
| Debian、Ubuntu、Mint（x64） | [apt 仓库](#package-managers) | `.deb`、`.AppImage`、`.tar.gz` |
| Fedora、RHEL、openSUSE（x64） | `Editora-<version>-linux-x64.rpm` | `.AppImage`、`.tar.gz` |
| 其他任何 Linux（x64） | `.AppImage` 或 `.tar.gz` | 便携 jar |
| Linux arm64 | `Editora-<version>-linux-arm64.tar.gz` | 便携 jar |

如果你已经装有 JDK 25，还有适用于 Linux x64、Linux
arm64 和 Windows x64 的便携 jar（`Editora-<version>-linux-x64.jar` 等），用
`java -jar` 运行；参见[命令行参考](/docs/cli)。每个 jar 都是为
各自的平台构建的，所以请选择与你的系统相符的那个。

### macOS

下载适合你的 Mac 的 `.dmg`（Apple Silicon 用 `macos-arm64`，Intel 用 `macos-x64`），
打开它，然后把 Editora 拖到“应用程序”文件夹。

### Windows

运行 `.msi`（x64）。它会为这台电脑的所有用户安装 Editora，因此
Windows 会请求管理员权限。安装程序允许你选择安装文件夹，
并添加一个“开始”菜单分组和一个桌面快捷方式。

### Linux

选择适合你系统的格式。`.deb`、`.rpm` 和 `.AppImage` 仅支持
x64；`.tar.gz` 有 x64 和 arm64 两种。在 Debian 和 Ubuntu 上，
[apt 仓库](#package-managers)安装的是同一个 `.deb`，并会让它保持
最新。

```bash
# Debian / Ubuntu: adds an `editora` command and a menu entry
sudo apt install ./Editora-<version>-linux-x64.deb

# Fedora / RHEL / openSUSE: adds a menu entry; the launcher is /opt/editora/bin/editora
sudo dnf install ./Editora-<version>-linux-x64.rpm

# AppImage: no install step
chmod +x Editora-<version>-linux-x64.AppImage
./Editora-<version>-linux-x64.AppImage

# Tarball (x64 or arm64): adds an `editora` command and a menu entry
tar xzf Editora-<version>-linux-x64.tar.gz && cd editora-x86_64
./install.sh          # per-user  -> ~/.local/editora  (+ ~/.local/bin/editora)
sudo ./install.sh     # system    -> /opt/editora       (+ /usr/local/bin/editora)
./install.sh --uninstall   # remove it again
```

tarball 也可以不安装、原地运行：在解压出的文件夹中运行 `./Editora/bin/Editora`。
对于 arm64，请在文件名中使用 `linux-arm64`，并
`cd editora-aarch64`。

`.deb` 还会添加第二个菜单项 *Editora Expert Mode*，它会在一个
外观极简的窗口中打开文件（参见
[专注模式](/docs/workspace-layout#focus-modes)），并将其设为系统范围内
文本和源代码文件的默认打开方式。你自己的按用户设置仍然优先，
卸载该软件包时会恢复之前的默认设置。各软件包中启动器的位置
请参见[命令行参考](/docs/cli)。

### 包管理器

包管理器会下载 Editora，替你校验下载的文件，并在你更新其他软件时
一并安装新的发行版。Editora 自己的更新检查会告诉你有
新版本，**更新 Editora** 会显示包管理器的
命令；实际的更新由包管理器完成。

**Homebrew（搭载 Apple Silicon 的 Mac）。** Editora 是它自己的 tap 中的一个 cask。Intel
Mac 请使用上面的 `macos-x64` `.dmg`。

```bash
brew install --cask adriandeleon/tap/editora   # install
brew upgrade --cask editora                    # update to the latest release
brew uninstall --cask editora                  # remove it
```

该 cask 会把与 `.dmg` 相同的、已签名并经过公证的应用安装到
“应用程序”文件夹。

**apt（Debian、Ubuntu 及其衍生发行版，x64）。** Editora 收录在
[Vitrina](https://vitrina-project.dev) 中，这是 Editora 及其
姊妹应用的 apt 仓库，使用与下载文件相同的发布密钥签名（参见
[校验下载文件](#checking-a-download)）。只需添加一次该仓库：

```bash
sudo install -d -m 0755 /etc/apt/keyrings
curl -fsSL https://vitrina-project.dev/vitrina.asc | sudo tee /etc/apt/keyrings/vitrina.asc > /dev/null
sudo tee /etc/apt/sources.list.d/vitrina.sources > /dev/null <<'EOF'
Types: deb
URIs: https://vitrina-project.dev/apt
Suites: stable
Components: main
Architectures: amd64 arm64
Signed-By: /etc/apt/keyrings/vitrina.asc
EOF
sudo apt update
```

然后：

```bash
sudo apt install editora      # install
sudo apt update && sudo apt install --only-upgrade editora   # update it
sudo apt remove editora       # remove it
```

它安装的是与下载文件相同的 `.deb`，所以上面关于 `.deb` 的说明
都同样适用。Vitrina 只提供最新的发行版，并在新版本发布后
一天之内收录。添加仓库后，你之前手动安装的 `.deb`
会被 `apt upgrade` 原地升级。

适用于 Windows 的 winget 软件包正在准备中，但尚未提供；在此之前，
请使用 `.msi`。

### 确认它能运行

向已安装的启动器查询版本。它会打印版本号并退出，
不会打开窗口：

| 软件包 | 命令 |
| --- | --- |
| `.deb`、apt、`.tar.gz` | `editora --version` |
| `.rpm` | `/opt/editora/bin/editora --version` |
| `.AppImage` | `./Editora-<version>-linux-x64.AppImage --version` |
| macOS（`.dmg` 或 Homebrew） | `/Applications/Editora.app/Contents/MacOS/Editora --version` |
| Windows `.msi` | `editora-cli --version`（在新的终端中运行，以便更新后的 `PATH` 生效） |
| 便携 jar | `java -jar Editora-<version>-<platform>.jar --version` |

然后从菜单、启动台或“开始”菜单启动 Editora。
**`View: Doctor`**（**视图: 诊断**，在“工具”菜单中）会列出它在你系统上找到的工具；
参见[诊断](/docs/doctor)。

### 首次启动

macOS 应用使用 Developer ID 证书签名，并经过 Apple 公证。
第一次打开时，macOS 会询问一次是否打开从
互联网下载的应用；点击 **打开**。

Windows 安装程序是**未签名**的，因此 SmartScreen 会拦截 `.msi`，直到你
允许它运行，随后出现的管理员提示会把发布者显示为
*未知*。具体步骤见
[故障排除](/docs/troubleshooting#a-launcher-is-blocked-on-first-run)。

### 校验下载文件

每个发行版都在 `checksums_sha256.txt` 中列出每个文件的 SHA-256。
把它下载到与该文件相同的文件夹中，然后：

```bash
# Linux
sha256sum --ignore-missing -c checksums_sha256.txt

# macOS
grep macos-arm64.dmg checksums_sha256.txt | shasum -a 256 -c   # macos-x64.dmg on Intel
```

```powershell
# Windows (PowerShell): prints True when the file matches
$f = "Editora-<version>-windows-x64.msi"
(Get-FileHash $f).Hash -eq ((Select-String $f checksums_sha256.txt).Line -split '\s+')[0]
```

Linux 下载文件（`.deb`、`.rpm`、`.AppImage` 和 `.tar.gz`）旁边都各有
一个 OpenPGP 签名（`.asc`），由作为 `editora-signing-key.asc`
附在发行版中的发布密钥签署（指纹
`8486 A7AF 4FC8 FEE9 3D83 CDB4 EA5F A138 C2C0 9C4A`）：

```bash
gpg --import editora-signing-key.asc
gpg --verify Editora-<version>-linux-x64.deb.asc Editora-<version>-linux-x64.deb
```

`.rpm` 和 `.deb` 内部也有签名，可供 `rpm -K`、dnf 和
`debsig-verify` 校验。

每个发行文件还带有构建来源证明（build provenance attestation）：一份签名记录，
证明该文件是由 Editora 仓库的发布工作流从
打了标签的提交构建出来的。对于 Windows `.msi`，这是它唯一的签名。使用
[GitHub CLI](https://cli.github.com/)，在任何系统上：

```bash
gh attestation verify Editora-<version>-windows-x64.msi \
  --repo adriandeleon/Editora --source-ref refs/tags/v<version>
```

请使用你下载的文件名；对于
`.dmg`、Linux 软件包和 jar，命令都是一样的。

### 更新与卸载

Editora 每天最多检查一次是否有更新的发行版，有的话状态栏会
显示 **更新: X.Y.Z**。点击它，或点击“关于”中的 **有可用更新**，或运行
**帮助 → 更新 Editora**（`help.updateEditora`），即可查看发行说明以及如何
更新这份 Editora。**帮助 → 检查更新** 会立即检查，并在找到更新的发行版时打开
同一个面板。Editora 能识别自己的安装方式（Homebrew、
`.dmg`、`.msi`、apt 仓库、`.deb`、`.rpm`、AppImage、
tarball 或 jar），并显示下表中对应的一行：

- **对于包管理器，** 显示命令，并提供 **复制命令**。
- **对于下载的文件，** 提供一个 **下载** 按钮，下载为你的系统
  和处理器构建的文件。

Editora 不会替你安装任何东西或运行命令，也绝不会
替换包管理器所管理的文件。

| 软件包 | 更新 | 卸载 |
| --- | --- | --- |
| macOS `.dmg` | 把新的 Editora 拖到“应用程序”文件夹并替换旧的 | 把 Editora 从“应用程序”文件夹移到废纸篓 |
| Homebrew cask | `brew upgrade --cask editora` | `brew uninstall --cask editora`（`~/.editora/` 会保留） |
| Windows `.msi` | 运行新的 `.msi`；它会替换已安装的版本 | 在 Windows 设置的 **应用 → 已安装的应用** 中，点击 Editora 的 **卸载** |
| `.deb` | `sudo apt install ./Editora-<version>-linux-x64.deb` | `sudo apt remove editora` |
| apt 仓库 | `sudo apt update && sudo apt install --only-upgrade editora` | `sudo apt remove editora` |
| `.rpm` | `sudo dnf install ./Editora-<version>-linux-x64.rpm` | `sudo dnf remove editora` |
| `.AppImage` | 用新文件替换该文件 | 删除该文件 |
| `.tar.gz` | 解压新的 tarball 并运行其中的 `./install.sh`（系统级安装需加 `sudo`） | `./install.sh --uninstall`（系统级安装需加 `sudo`） |
| 便携 jar | 替换 jar | 删除 jar |

卸载 Editora 后，你的设置仍保留在
[配置文件夹](/docs/configuration)（`~/.editora/`）中；如需
删除设置，把该文件夹也删掉即可。

### 或者从源码运行

需要 JDK 25+。项目自带 Maven wrapper（在 Windows 上使用 `mvnw.cmd`）。

```bash
git clone https://github.com/adriandeleon/Editora.git
cd Editora
./mvnw javafx:run           # run the app
./mvnw -Pfatjar package     # build a self-contained jar
java -jar target/Editora-*.jar
```

## 打开文件夹或文件

全新安装后会打开 **欢迎** 页。页面顶部会问 **你的手指熟悉哪套按键？**：
点击 Emacs、CUA、Sublime Text、VS Code 或 IntelliJ
IDEA，Editora 中的所有快捷键都会随之改变，或者点击 **保留 Emacs**。它只问一次；
之后可以用下面的[选择键位映射](#choose-your-keymap)来更改。它下面的
**检查新版本？** 询问 Editora 是否可以每天向 GitHub 查询一次
是否有更新的发行版（**每天检查** 或 **不检查**）；在你
回答之前不会发送任何内容，之后可以在 **设置 → 高级** 中更改。再往下的按钮
是最快的入口：

- **打开文件夹…** 将一个文件夹作为项目打开，其文件树显示在
  项目工具窗口中。用鼠标点击会打开系统的文件夹对话框；用它的快捷键
  则会打开 Editora 自己的文件夹提示框，在其中输入路径。这是处理代码库的常用方式；每个项目
  都有自己的窗口，并会记住打开的文件。
- **打开文件…** 打开单个文件。
- **新建文件** 新建一个空缓冲区，**克隆 Git 仓库…** 会获取一个
  仓库并打开它。

这些操作也都是命令面板中的命令。随时可以用
**帮助 → 欢迎页** 或命令面板中的 *视图: 欢迎页* 重新打开这个页面。

![欢迎标签页，显示 Editora 徽标、带快捷键的“开始”列表（新建文件、打开文件、将文件夹作为项目打开、克隆 Git 仓库、命令面板），以及最近的项目和最近的文件列表](/screenshots/docs/welcome.png "欢迎页：打开文件夹或文件，也可以在同一页面上更改键位映射或主题。")

该页面还会显示当前使用的键位映射和主题；点击任意一个即可更改。
Editora 默认使用 Emacs 键位映射，所以快捷键写作 `C-x C-f`
（Ctrl+X，然后 Ctrl+F）和 `M-x`（Alt+X）。如果你更喜欢 VS Code、IntelliJ、Sublime
或 CUA 键位映射，可以在那里选择，所有显示的快捷键都会切换为你所用
平台的写法。参见[键位映射](/docs/keymaps)。

在 Editora 运行时再次启动它，不会打开第二个编辑器：这次
启动会转交给已经在运行的那个。如果编辑器在没有正常关闭的情况下
停止运行，下次启动时会把你未保存的编辑找回来；参见
[崩溃恢复](/docs/undo-history#crash-recovery)。

## 选择键位映射

Editora 内置五种键位映射：**Emacs**（默认）、**CUA**、**Sublime Text**、
**VS Code** 和 **IntelliJ IDEA**。首次启动时，欢迎页会问你要用哪一种。
之后要更改：打开设置（工具栏中的齿轮图标，
或在命令面板中输入“设置”），进入 **键位映射**，然后选择一种。更改
立即生效，菜单、工具提示和命令面板中显示的所有快捷键都会随之更新。
参见[键位映射与键绑定](/docs/keymaps)。

### 读懂按键写法

本文档用 Emacs 的方式书写 Emacs 键位映射的组合键：

- `C-` 表示 **Ctrl**，`M-` 表示 **Alt**（在 macOS 上是 **Option**），`S-` 表示
  **Shift**。所以 `M-x` 就是 Alt+X，`C-S-f` 就是 Ctrl+Shift+F。
- 空格分隔按键序列中的各步：`C-x C-f` 表示 Ctrl+X，然后 Ctrl+F。
- `C-g` 取消输入到一半的按键序列。

## 第一步

Editora 以键盘为先。下面这些能让你快速上手：

| 要做的事 | Emacs 键位映射 | VS Code 键位映射 |
| --- | --- | --- |
| 打开命令面板（一切都在这里） | `M-x` | `Ctrl+Shift+P` 或 `F1` |
| 打开文件（按路径；在 VS Code 中按项目内的文件名） | `C-x C-f` | `Ctrl+P` |
| 保存 | `C-x C-s` | `Ctrl+S` |
| 跳转到文件中的符号 | `M-g i` | `Ctrl+Shift+O` |
| 在打开的文件之间切换 | `C-x b` | （命令面板） |
| 在当前文件中查找 | `C-s` | `Ctrl+F` |
| 随处搜索 | `M-S-x` | `Ctrl+Shift+E` |
| 切换书签 | `C-c m` | （命令面板） |
| 打开设置 | （命令面板） | `Ctrl+,` |

在 macOS 上，VS Code 键位映射在表中写 `Ctrl` 的地方使用 `Cmd`。CUA、
Sublime Text 和 IntelliJ IDEA 键位映射有些地方不同；
[键绑定](/keybindings)页面为每一种都提供了一个标签页。

不必死记这些。打开命令面板，输入你想做的事的几个字母，
然后运行它。每一项都会显示它的按键，所以你会边用边学会快捷键。
完整列表见[命令](/commands)和[键绑定](/keybindings)
页面。

![Java 文件上方的命令面板，输入了 fold：视图: 折叠、全部折叠、切换折叠以及折叠级别 1 到 5，每项都带有组合键，下方是高亮行的说明和一行列出按键的提示](/screenshots/docs/command-palette.png "在命令面板中输入几个字母，匹配的命令就会连同按键一起出现。")

如果你还不知道想要的命令、文件或符号在*哪个*选择器里，
可以运行 **随处搜索** 并输入它的名称。参见
[导航与搜索](/docs/navigation#search-everywhere)。

如果你更喜欢浏览而不是记忆，还有一个**菜单栏**（文件 / 编辑 /
查找 / 视图 / 导航 / 代码 / 运行 / Git / 工具 / 窗口 / 帮助），它建立在
同一组命令之上，每一项都显示其当前的键绑定。它的 **帮助**
菜单链接到你正在运行的版本的文档，并提供
**键盘快捷键**（每个命令的按键，可搜索、可更改）和
**欢迎页**。在 Emacs 和 IntelliJ IDEA 键位映射中，F10 打开菜单栏，
在其他键位映射中则是 Ctrl+Shift+F10；参见
[用键盘操作菜单和按钮](/docs/keymaps#menus-and-buttons-from-the-keyboard)。

暂时无法运行的命令会保留在列表中并变暗显示，而不是
消失，无论是因为它的功能被关闭，还是因为没有可以
作用的对象。把鼠标悬停在变暗的行上，它会告诉你是哪种情况，并给出能够
解决问题的命令。菜单栏、右键菜单和
下拉菜单中也是如此：悬停在灰色的行上会显示原因，屏幕阅读器会连同
该行一起读出原因，选择该行则会在状态栏中显示原因。（在 macOS 上，菜单
栏是系统的菜单栏，其中的行只是被禁用。）

## 按你的喜好设置

- **主题与字体**：打开设置并进入外观。Editora Light 和 Dark
  是默认的一对。**系统** 跟随系统的浅色或深色
  设置，High Contrast 这一对的对比度达到 7:1 或更高，选择器中还有更多主题和
  五款内置字体。参见[主题与字体](/docs/themes-fonts)。
- **键位映射**：在 **设置 → 键位映射** 中即时切换键位映射，或重新绑定
  单个命令。参见[键位映射与键绑定](/docs/keymaps)。
- **项目**：默认开启。*项目: 打开文件夹…*（Emacs 键位映射中为 `C-x C-p`）
  将一个文件夹作为工作区打开，每个都在自己的窗口中，**从模板新建
  项目** 则可从零生成一个项目。参见
  [项目、窗口与文件](/docs/workspace)。

## 开启更大的功能

**在你开启之前一直关闭** 的，是那些会运行代码或访问
网络的功能。在设置中开启你需要的那些：

- **[插件](/docs/plugins)**。
- **[AI 辅助](/docs/ai)** 和 **[MCP 服务器](/docs/mcp)**。
- **[设置同步](/docs/settings-sync)**，用于在多台电脑之间共享代码片段、缩写、
  模板、词典以及你修改过的快捷键
  （你使用哪种键位映射不会同步）。

**已开启，但在安装对应工具之前处于休眠状态** 的是更大的一组：
**[Git](/docs/git)**、**[GitHub](/docs/github)**、
**[语言服务器](/docs/lsp)**、**[调试](/docs/debugging)**、
**[Mermaid](/docs/markdown#mermaid-diagrams)**、
**[图表](/docs/diagrams)** 和 **[Typst](/docs/typst)** 默认
启用，一旦 Editora 找到它们所需的命令（`git`、`gh`、语言服务器、调试适配器、`mmdc` 等），
它们的按钮和面板就会出现。如果某个文件的
语言服务器缺失，会显示一个提供安装的横幅。运行
*视图: 诊断* 可以查看找到了哪些工具；参见
[诊断](/docs/doctor)。

在你尚未[信任](/docs/trusted-folders)的文件夹中，需要运行项目构建
才能加载项目的语言服务器会先等待：Java 启动时
不加载其 Maven 或 Gradle 构建，而 Kotlin、Scala、Rust、Ruby、C# 和
Clojure 服务器会在你点击 **信任文件夹** 后启动。

项目、**[HTTP 客户端](/docs/http-client)**、
**[HTML 预览](/docs/html-live-preview)** 和
**[个人笔记](/docs/bookmarks-notes)** 从一开始就是开启的，
不需要任何其他东西。
