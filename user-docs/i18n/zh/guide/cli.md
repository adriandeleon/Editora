---
title: 命令行
description: "用于打开文件、项目、配置文件夹和专注模式的命令行参数，以及从命令行运行 .http 文件。"
source: 073a67f7f622
---

Editora 接受少量命令行参数。使用原生安装包时，由启动器二进制文件接收这些参数；从源代码运行时，先构建 jar，再把参数传给它：
`java -jar target/Editora-*.jar <flags>`。

## 启动器在哪里？

本页的示例把启动器写作 `editora`。这个命令是否存在，取决于你的安装方式：

| 安装包 | 启动器 |
| --- | --- |
| **Linux `.deb`** | 位于 `PATH` 中的 `editora`（一个指向 `/opt/editora/bin/editora` 的 `/usr/bin/editora` 链接） |
| **Linux `.tar.gz`** | 运行 `./install.sh` 后位于 `PATH` 中的 `editora`（`~/.local/bin/editora`，使用 `sudo` 时为 `/usr/local/bin/editora`）；或者就地运行 `./Editora/bin/Editora` |
| **Linux `.rpm`** | `/opt/editora/bin/editora`；不会添加 `editora` 命令，如果需要，请自己添加符号链接 |
| **Linux `.AppImage`** | `.AppImage` 文件本身；不会向 `PATH` 添加任何东西 |
| **macOS `.dmg`** | 已安装应用程序自身的启动器；不会向 `PATH` 添加 `editora` 命令 |
| **macOS Homebrew cask** | 与 `.dmg` 相同：应用进入“应用程序”文件夹，不会向 `PATH` 添加 `editora` 命令 |
| **Windows `.msi`** | 位于 `PATH` 中的 `editora`：安装程序会把 Editora 的文件夹加入其中（卸载时会将其移除）。对于需要在终端中输出内容的命令，请使用 `editora-cli`（见下文） |
| **Fat jar** | `java -jar Editora-<version>-<platform>.jar`（需要 JDK 25） |

在 Linux 上，`bin/editora` 是一个小脚本，它以
`MALLOC_ARENA_MAX=2` 启动应用（`bin/Editora`），这样 C 库就不会为每个线程预留内存，从而降低 Editora 的内存占用；你自己设置的值会被保留。`.deb` 和 tarball 的菜单项、`editora` 命令以及 AppImage 都通过它启动；`.rpm` 的菜单项则直接启动 `bin/Editora`。

在没有 `editora` 命令的情况下，请把示例中的命令替换为你的启动器。

在 Windows 上，`Editora.exe` 是一个窗口程序：它可以从任何终端打开文件，但它输出的任何内容都会丢失，终端也不会等待它结束。在它旁边有一个控制台启动器 **`editora-cli.exe`**，用于需要输出内容的命令：`editora-cli --version`、`editora-cli --help` 和
`editora-cli http api.http` 会向终端输出内容并返回其退出状态。

## 参数

| 参数 | 作用 |
| --- | --- |
| `--version`、`-V`、`-v` | 输出版本并退出（不启动图形界面） |
| `--help`、`-h` | 输出用法并退出（不启动图形界面） |
| `--config-dir <path>`、`--config-dir=<path>` | 使用此配置文件夹（或设置 `EDITORA_CONFIG_DIR`） |
| `--dev` | 使用隔离的 `~/.editora-dev/` 配置 |
| `--project <dir>`、`--project=<dir>` | 将此文件夹作为项目打开（如果启用了项目）。单独给出一个文件夹（如 `editora .`）效果相同 |
| `--new-file[=name]` | 打开一个新的无标题缓冲区（可选指定名称） |
| `--zen` | 以禅模式启动（仅限本次会话） |
| `--expert` | 以专家模式（一种较轻量的专注模式）启动（仅限本次会话） |
| `--simple` | 以简易界面模式启动（仅限本次会话） |
| `--agent` | 以[智能体布局](/docs/ai#agent-layout)打开 AI 智能体：聊天占据整个窗口，它展示的文件在旁边打开。带上文件夹时（如 `editora --agent .`），就是该项目的窗口 |
| `--prompt <text>`、`--prompt=<text>` | 窗口打开后把 `<text>` 发送给 AI 智能体，例如 `editora --agent . --prompt "Fix the failing tests"`（隐含 `--agent`） |
| `--resume` | 重新打开该项目上一次的 AI 智能体聊天（隐含 `--agent`）；与 `--prompt` 一起使用时，提示会发送到该聊天 |
| `--ade` | 打开 ADE（智能体会话窗口，alpha），而不是 IDE；与 `--project <dir>` 一起使用时，打开该文件夹。与之一起指定的文件仍在 IDE 中打开。设置 → 工作区 → **启动时打开**选择普通启动时打开哪个窗口 |
| `--minimized` | 在 ADE 的[托盘图标](/docs/ade#the-tray-icon)后启动 ADE；图标已关闭或没有出现时，则以最小化方式启动（隐含 `--ade`）。[登录时启动](/docs/ade#starting-at-login)运行的就是它 |
| `--disable-plugins` | 不加载任何插件启动（仅限本次会话） |
| `--single-window[=project]` | 只打开一个窗口，而不是整组已保存的窗口（仅限本次会话） |
| `--no-session` | 只打开这里给出的文件；不恢复已保存的会话 |
| `--new-instance` | 启动一个独立的编辑器进程，而不是把本次启动交给已在同一配置文件夹上运行的编辑器 |
| `--diff-ui LEFT RIGHT` | 在隔离的比较工作区中打开文件或文件夹 |
| `--wait`, `-w` | 仅在指定的文件都关闭后才返回（请参阅[将 Editora 用作 Git 的编辑器](#editora-as-gits-editor)） |
| `-` | 将标准输入读入新标签页（请参阅[将命令输出传给 Editora](#piping-into-editora)） |
| `--report` | 在当前文件夹中写入一份已脱敏的问题报告（系统详细信息和最近两次会话的日志），并为其创建一个 GitHub issue，不启动编辑器（请参阅[报告问题](/docs/troubleshooting#reporting-a-problem)） |
| `--` | 它之后的每个参数都是文件（请参阅[打开文件](#opening-files)） |

Editora 未定义的选项会中止启动：`editora --config-dri /tmp/x`
会输出 `Editora: unknown option: --config-dri` 以及获取帮助的方法，并在打开任何窗口之前以状态 2 退出，而不是用你的真实设置启动。单短横线的选项也是如此。启动器可能留在参数中的 JVM 选项（`--add-exports`、`--add-opens`、`-p`）会连同其值一起被跳过。

`--single-window` 只打开一个窗口，而不是恢复上次退出时打开的所有窗口：不带参数时，它打开无项目窗口；带上名称时（`--single-window=MyProject`），打开该项目的窗口（如果没有匹配的项目，则退回到无项目窗口）。它仅限本次会话，因此你保存的多窗口布局不受影响，下一次正常启动会恢复一切。

`--no-session` 完全跳过已保存会话中的文件，只打开你在命令行上指定的内容。它适用于从文件管理器或脚本启动的场景，在这些场景中恢复上一次会话只会浪费时间：每一个恢复的文件都是一个需要加载的缓冲区，一旦显示出来，还需要高亮这个文件并运行语言服务器，而这些文件你并没有要求查看。它同样仅限本次会话，因此你保存的标签页保持原样，不会被你打开的文件所取代。

`--disable-plugins` 在本次会话中不加载任何插件，无论“设置 → 插件”中如何设置，并且不保存任何东西：当某个插件在启动时挂起或破坏 Editora 时，这就是出路。“设置 → 插件”和“诊断”会提示它处于开启状态。在那里关闭或移除该插件；**立即重启**会不带该参数重新启动 Editora。请参阅[插件](/docs/plugins#if-a-plugin-breaks-startup)。

## 将 Editora 用作 Git 的编辑器

使用 `--wait`（或 `-w`）时，命令仅在它打开的文件都关闭后才返回，这正是 Git 和其他工具对编辑器的要求：

```bash
git config --global core.editor "editora --wait"
export EDITOR="editora --wait"
```

之后 `git commit` 会在 Editora 中打开提交消息：写好、保存，然后关闭标签页即可继续。文件的打开位置与任何启动相同，即在正在运行的编辑器中。如果没有正在运行的编辑器，则会启动一个，并在之后保持打开。有多个文件时，命令会等待所有文件。退出 Editora 也会结束等待。

与 `--diff-ui` 一起使用时，它会等到差异窗口关闭，适用于 `git difftool`：

```bash
git config --global diff.tool editora
git config --global difftool.editora.cmd 'editora --wait --diff-ui "$LOCAL" "$REMOTE"'
```

全部关闭后，退出状态为 0；编辑器无法启动，或未关闭文件就已结束（例如崩溃）时为 1；用法错误时为 2，例如使用了 `--wait` 却没有可等待的内容。Ctrl+C 会结束等待，并让标签页保持打开。`--wait` 不能与 `--new-instance` 或 `--disable-plugins` 一起使用。在 Windows 上，请用 `editora-cli` 代替 `editora`。

## 将命令输出传给 Editora

`-` 读取标准输入：

```bash
git diff | editora -
kubectl logs -f deploy/api | editora -
```

- 命令在一秒内结束时，其输出会在名为 *stdin* 的新标签页中打开，可以像任何未保存的文本一样编辑和保存。
- 命令仍在运行，或输出超过 16 MB 时，标签页为只读，并像[日志](/docs/log-viewer)一样跟随它：级别会着色，筛选和“跟随”均可使用。与任何日志流一样，很长的流只保留末尾部分。关闭标签页会结束该命令。

输入按 UTF-8 读取。加上 `--wait` 可让命令仅在标签页关闭后才返回。名称确实为 `-` 的文件可用 `editora ./-` 打开。

## 运行 .http 文件

`editora http` 无需打开窗口即可运行一个或多个 `.http` 文件中的请求，适用于 CI 和脚本，方式与 JetBrains 的 `ijhttp` 相同：

```bash
editora http api.http
```

每个文件的运行方式与在编辑器中**全部运行**相同：按顺序运行其中的请求，使用同一个 cookie 存储，后面的请求可以读取前面的响应，每个请求的
`# @assert` 检查和 JavaScript 处理程序在其响应之后运行（请参阅
[HTTP 客户端](/docs/http-client-scripts)）。它会输出每个响应和每个测试结果。环境文件的查找方式与编辑器相同。

| 选项 | 作用 |
| --- | --- |
| `-e`、`--env <name>` | 使用环境文件中的 `<name>` 环境 |
| `--env-file <file>` | 公共环境文件（默认：`http-client.env.json`，查找方式与编辑器相同） |
| `--private-env-file <file>` | 私有环境文件（默认：`http-client.private.env.json`） |
| `-V`、`--env-variables <name=value>` | 设置一个覆盖环境文件的变量；重复使用可设置多个 |
| `-P`、`--private-env-variables <name=value>` | 同上，但在输出中隐藏该值 |
| `-L`、`--log-level <level>` | `BASIC`（默认）、`HEADERS` 或 `VERBOSE`（包括正文） |
| `-r`、`--report[=<dir>]` | 将 JUnit XML 报告写入 `<dir>/report.xml`（默认为 `reports`） |
| `--no-scripts` | 不运行 JavaScript 处理程序或请求前脚本，它们需要 Node.js |
| `--node <path>` | 运行它们所用的 Node.js（默认：`node`） |
| `-h`、`--help` | 输出选项并退出 |

机密信息（`$processEnv`、`$env`、`$dotenv`）会被直接读取，脚本也会直接运行，不会询问：运行该命令本身就是编辑器原本会征求的同意。当每个请求都得到了响应且每个测试都通过时，退出状态为 0；当某个请求失败或未发送、某个测试失败或某个处理程序因错误而停止时，退出状态为 1；出现用法错误时（例如未知选项、无法读取的文件，或者没有任何环境文件定义的环境），退出状态为 2。仅仅是 404 这样的状态码并不算失败；由 `# @assert` 说明期望的结果。在 Windows 上，请以
`editora-cli http …` 的形式运行。

## 通过 MCP 连接智能体

`editora mcp` 通过标准输入和输出提供 Editora 的 [MCP 工具](/docs/mcp)，适用于以程序方式启动 MCP 服务器的智能体。它会自行找到正在运行的编辑器，因此只需设置一次：

```bash
claude mcp add --scope user editora -- editora mcp
```

“设置 → MCP 服务器”中的**复制连接命令**会复制这一行，并用你所安装版本的启动器替换 `editora`。该命令不会打开窗口；要让这些工具工作，Editora 必须在运行并且开启了 MCP 服务器。传入
`--config-dir <path>` 或 `--dev` 可以连接到以这些参数启动的 Editora；不传入时，`EDITORA_DEV=1` 的作用与 `--dev` 相同，`EDITORA_CONFIG_DIR` 指定配置文件夹，与 Editora 本身一样。`--root <folder>`（一个绝对路径）让不指定文件的工具调用（例如搜索或 Git 状态）针对该文件夹，而不是获得焦点的窗口的文件夹；Editora 自己的智能体会传入它。在 Windows 上，请使用 `editora-cli mcp`。

## 打开文件

传入一个或多个文件目标，每个目标都可以带上行号和列号：

```
editora path/to/file.txt
editora src/Main.java:42
editora notes.md:10:5
```

每个目标都在自己的标签页中打开并获得焦点，然后跳转到指定位置。文件目标、`--project` 和 `--new-file` 可以组合使用，因此你可以用一条命令打开项目并跳转到某个文件中。

`--` 之后的每个参数都是文件，因此 `editora -- -notes.txt` 会打开一个名称以短横线开头的文件。在那里，单独的 `-` 也是文件名。

## 一个编辑器，而不是两个

如果 Editora 已经在同一个配置文件夹上运行，第二次启动会**转交给正在运行的编辑器并退出**。正在运行的进程会被复用，连同其语言服务器和内存，不会启动第二个编辑器。正在运行的编辑器做什么，取决于这次启动请求了什么：

| 启动 | 结果 |
| --- | --- |
| 文件（`editora notes.md`） | 文件在新窗口中打开，或者在它们所属的已打开项目的窗口中打开 |
| `--project <dir>` | 打开该项目的窗口，如果已经打开则将其提到前面；与之一起指定的文件在该窗口中以标签页打开 |
| `--new-file` | 新缓冲区在新窗口中打开 |
| `--diff-ui LEFT RIGHT` | 比较在其自己的窗口中打开 |
| `--ade` | 打开 ADE 窗口，如果已经打开则将其提到前面（包括从其托盘图标后） |
| `--minimized` | ADE 窗口在其托盘图标后打开；已经打开的窗口保持原样 |
| 没有要打开的东西（`editora` 或应用程序图标） | 将编辑器当前的窗口提到最前面 |

文件在一个提到最前面的**新窗口**中打开，并应用你请求的专注模式（例如 `--expert`），因此像“Editora Expert Mode”这样的桌面项仍会以专家模式打开。你正在使用的窗口不受影响：文件不会作为标签页出现在其中，其界面外观也不会改变。

例外是**已经打开**的文件。此时会把包含它的窗口提到前面，而不是再打开一次，因为针对同一个文件的两个独立缓冲区会丢失编辑：保存其中一个会让另一个变得过时。

位于**已在某个窗口中打开**的项目文件夹内的文件会进入那个窗口，就像 `code FILE` 或 `idea FILE` 一样：在你项目的终端中运行 `editora src/App.java`，会在该项目的其他文件旁边打开它，并带有项目的构建、运行配置和信任设置，而不是在一个没有项目的窗口中打开。

这些窗口不会保存到你的布局中，因此从文件管理器打开的文件不会在下次启动时变成一个空窗口。

之所以有这种转交，是因为在 Linux 和 Windows 上，文件管理器会把路径作为命令行参数传入，从而启动一个新进程。如果没有转交，单击一个文件就要付出完整冷启动的代价，并留下第二个常驻的编辑器。macOS 没有这个问题，因为 Finder 会向正在运行的应用发送一个事件，而转交会进入同一条代码路径。

有两类启动总是会启动自己的进程：

- 任何传入 **`--new-instance`** 的启动
- `--disable-plugins`，因为正在运行的编辑器已经加载了它的插件

实例的范围限定在其**配置目录**。`--dev` 和 `--config-dir` 并不会退出转交；它们选择的是一次启动属于哪个文件夹，从而属于哪个正在运行的编辑器。`--dev` 启动会转交给已在 `~/.editora-dev/` 上运行的编辑器，绝不会转交给你日常使用的那个，两个 `--config-dir` 会话也保持相互独立。如果转交因任何原因失败，这次启动会启动它自己的编辑器。

`--new-instance` 会在同一个配置文件夹上产生两个进程。两者都不会覆盖对方的设置或数据，但各自只有在重启后才能看到对方的更改；请参阅
[配置](/docs/configuration#two-editors-on-one-config-folder)。

## 从文件管理器打开文件

Editora 会向桌面环境注册为文本编辑器，因此它会出现在文件管理器让你选择应用程序的地方。安装程序能够声明的内容因平台而异：

| 安装包 | 注册 |
| --- | --- |
| **Windows `.msi`** | 对于它能编辑的文本和源代码类型，Editora 会出现在资源管理器的*打开方式*下 |
| **Linux `.deb`** | 一个*打开方式*项以及位于 `PATH` 中的 `editora` 命令；它还会把 *Editora Expert Mode* 设为系统默认文本编辑器，但你自己的按用户设置仍然优先 |
| **macOS `.dmg`** | 通过应用程序包声明的文档类型，出现在 Finder 的*打开方式*中 |
| **Linux `.rpm`** | 没有关联——运行 `/opt/editora/bin/Editora`，或者在 Editora 内部打开文件 |
| **Linux `.tar.gz`** | `install.sh` 会添加一个应用程序菜单项和 `editora` 命令 |
| **Linux `.AppImage`** | 不注册任何东西——文件就地运行 |

Windows 会把在文件管理器中选择的文件作为命令行参数交给应用程序，并且除非安装程序声明，否则不会有任何东西把扩展名映射到 Editora。MSI 为这些类型注册了 Editora，文件管理器正是因此才能把文件交给它。

**它不会接管你现有的默认设置。** 在 Windows 8 及更高版本上，shell 的按用户选择优先于安装程序写入的任何内容，因此你已经用其他程序打开的类型仍会用那个程序打开，Editora 只是作为备选提供。没有其他程序声明的扩展名会用 Editora 打开，这正是 `.tfvars` 这类类型所期望的结果。

该列表包含 Editora 能解析为某种语言的所有扩展名，但不包括
`.html`、`.htm`、`.xhtml` 和 `.svg`，它们留给浏览器和图像查看器。Linux 安装包也做了同样的选择，因此两个安装程序声明的类型相同。

## 示例

```bash
# A throwaway instance that won't touch your real config
editora --dev

# Open a folder as a project and jump to a line
editora --project ~/code/app src/main/java/App.java:88

# Start a quick scratch buffer in Zen mode
editora --new-file=scratch.md --zen

# Open a file in a second editor rather than the running one
editora --new-instance notes.md

# Bring the running editor to the front
editora

# What a desktop "Open With" entry passes: just these files, no saved session
editora --expert --single-window --no-session README.md
```

`--zen`、`--expert` 和 `--simple` 只影响当前会话；它们不会更改你保存的偏好设置。配置文件夹相关的参数在
[配置](/docs/configuration)中有说明。
