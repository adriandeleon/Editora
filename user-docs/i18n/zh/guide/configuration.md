---
title: 配置
description: "配置文件夹、settings.json、会话状态，以及如何导出或重置它们。"
source: 865b15f87257
---

Editora 把偏好设置和会话状态保存在一个配置文件夹中。大多数设置在设置窗口中都有界面；而在这些界面
之下，一切都是你可以手动编辑的纯文本。

## 设置窗口

用**视图: 设置**打开它（`view.settings`：在 CUA、Sublime 和 VS Code 键位映射中为 `Ctrl+,`，在
IntelliJ 中为 `Ctrl+Alt+S`，在 macOS 上这四者都为 `⌘,`）。侧边栏对页面进行分组，每个页面名称前都有
一个图标（在 Editora 其他地方也有图标的页面，如 Git 或终端，使用同一个图标）；功能仍处于测试阶段的
页面（AI、AI 智能体、AI 操作、远程、同步、MCP 服务器、插件）会在侧边栏中和标题旁带有一个**测试版**
标记，而更早期的 GitLab 则带有**早期版**标记。每个页面标题都有一个 **?** 链接，用于打开该页面针对
你正在运行的 Editora 版本的文档。在每种语言下，窗口都能适应其 900 px 的最小宽度。

![处于外观页面的设置窗口：用户和项目范围按钮、一个搜索框、带有图标的页面侧边栏，以及该页面在实时预览上方的语言、字体、主题和编辑器主题设置](/screenshots/docs/settings.png "设置窗口：侧边栏中的页面，每个都带有自己的图标。")

- 更改会即时生效。没有“确定”或“保存”按钮，窗口底部也说明了这一点。每项设置也都是一个面板命令；
  参见[从面板更改设置](#settings-from-the-palette)。
- 窗口第一次打开时位于编辑器窗口的中央。此后，在本次会话的剩余时间里，它会停留在你放置的位置。
- 文本字段在你按 Enter、离开该字段以及关闭窗口时生效。
- 数字字段接受其范围内的整数。超出范围的数字或任何其他文本会留在字段中，并标为红色，工具提示会给出
  范围；在你修正文本或使用箭头之前，该设置保持原值。
- 其他无法使用的输入，例如标尺列表、TODO 模式、远程主机或端口、插件注册表 URL 或同步分支，也会让
  其字段变红并给出原因，同时保留你输入的内容。
- 只在某个开关开启时才有意义的行，在该开关关闭时显示为灰色，并带有提示：开启“…”后才能更改这些
  设置。这在每个页面上都适用。关闭的开关在任何主题下都能看清，而被禁用的开关则显示为灰色。
- 列表编辑器（代码片段、模板、缩写、外部工具和远程站点）也会在你每次更改时立即保存；只有宏保留了
  “保存”和“还原”。从列表中删除条目前会先询问（要删除“…”吗？），默认按钮为“取消”。
- 页面上的每个列表（缩写、外部工具、宏及其步骤、模板、代码片段、个人词典、受信任的文件夹、工具栏
  列表、远程站点、类型渲染器等）都有一个右键菜单，包含其按钮对某一行所做的操作：编辑…、重命名…、
  上移和下移、移除、禁用或启用，以及在行有文本时的复制。Menu 键或 Shift+F10 会在选中的行上打开该
  菜单。**列表**命令（*列表: 打开*、*列表: 复制*、*列表: 重命名…*、*列表: 开启或关闭*、
  *列表: 移除*、*列表: 上移*、*列表: 下移*）可以从面板或你自己的按键执行同样的操作，并会先把设置
  窗口置于前台。
- 窗口中执行操作的按钮和链接也都是命令，例如**设置: 全部重置为默认值…**、**设置: 恢复设置备份…**、
  **设置: 打开当前页面的帮助**和**设置: 切换仅显示已修改项**。
- 编辑器页面分为显示、编辑、剪贴板、缩进和保存几组，其后是性能、日志、CSV、文件预览以及导出与打印。
  更新、受信任的文件夹和
  [显示应用日志…](/docs/troubleshooting#seeing-errors-in-a-packaged-build)
  位于高级页面。
- 外观页面上的**语言**设置界面语言：**自动（跟随系统）** 会跟随系统的语言，在不支持时回退到英语；
  也可以选择英语、西班牙语、法语、德语、意大利语、葡萄牙语、荷兰语、波兰语、俄语、简体中文或印地语。
  在每种语言下，所有菜单、对话框和消息都已翻译。印地语使用 Editora 自带的字体；中文则使用你系统中的
  中文字体显示。
- 少数设置只在 Editora 启动时生效：外观页面上的**语言**、把菜单栏合并到标题栏中，以及开启或关闭
  插件。一旦你更改其中之一，它所在的行会说明在重启后生效，窗口底部会显示“重启 Editora 以应用 N 项
  更改。”以及一个**立即重启**按钮。“立即重启”或面板中的**应用程序: 重启**（`app.restart`）会按
  常规方式退出（会询问未保存的文件），然后重新启动 Editora；取消退出也就取消了重启。

### 从面板更改设置

每项设置都无需打开窗口就能更改。大多数页面都有一个命令，按名称列出该页面的设置及其值：选中一项即可
切换它、从其选项中选择，或输入它的值。

| 命令 | 涵盖内容 |
| --- | --- |
| **终端: 更改设置…** | Shell、主题、文本大小、光标、桌面通知以及终端页面的其余设置 |
| **调试: 更改设置…** | 调试页面 |
| **LSP: 更改语言设置…** | ShellCheck 和 shfmt、XML 和 HTML 格式化、ESLint 和格式化程序、保存时的操作 |
| **构建: 更改设置…** | 每个构建工具的命令、Maven 的默认 JDK、Node.js、运行前构建 |
| **加密: 更改设置…** | 加密页面 |
| **设置同步: 更改设置…** | 同步页面 |
| **网页: 更改设置…** | HTTP 客户端的脚本以及它打开的浏览器 |
| **编辑器: 更改 PDF 设置…** | 导出和打印的 PDF 的方向、页边距和代码字体大小 |

独立的设置各有自己的命令，其中包括**视图: 切换文件预览…**、**视图: 切换文本自动换行**、**视图:
切换快速修复灯泡**、**视图: 切换问题计数器**、**GitHub: 设置 gh 命令…**、**远程: 设置容器
引擎…**、**拼写检查: 设置默认语言…**、**AI: 设置 API 密钥…**（在显示为圆点的字段中输入）、
**AI 智能体: 设置客户端命令…** 和**Markdown 检查: 设置规则严重程度…**。

每个命令保存的内容与其设置行保存的内容相同，打开的设置窗口会立即显示更改。在终端中粘贴多行内容前的
询问没有对应的命令：它是用来保护你的，因此只能通过它的设置行关闭。

### 你更改过的设置

值与默认值不同的行，在其前缘有一个标记，屏幕阅读器会将其读作“已修改”。侧边栏在每个页面旁显示该页面
有多少项设置与默认值不同。

已修改的行在其文本下方有一个**恢复默认值**链接，右键菜单中也有同样的项。它会把该行的设置恢复为
默认值，而不影响其他任何行。API 密钥和本地历史的限制永远不会被标记或逐行重置。被误重置的行可以在
编辑器窗口中运行[编辑: 撤销上次移除](/docs/undo-history#undo-last-removal)来恢复。

搜索框旁的**已修改**开关只列出与默认值不同的设置；在搜索中输入 `@modified` 效果相同。你恢复为默认值
的行会离开该列表。

在项目窗口中，窗口顶部的**编辑设置的范围 所有项目 | 此项目：name**开关决定页面编辑的是谁的设置；
参见[项目内部](#inside-a-project)。

![开启了已修改的设置窗口：编辑器页面只显示其四项更改过的设置：显示缩略图和粘性滚动已关闭，代码中的长行自动换行已开启，制表符大小为 2，每项都带有恢复默认值，侧边栏中没有更改的类别显示为灰色](/screenshots/docs/settings-changed.png "按你更改过的值筛选的设置。")

### 搜索

侧边栏顶部的搜索框可以根据设置的标题、描述、所在卡片和页面的名称、列表的选项以及额外的关键词来查找
设置。你输入的每个词都必须出现，顺序不限。没有匹配项的页面在侧边栏中显示为灰色，标题或描述匹配的
行会被着色。

最佳匹配所在的页面会被打开。行标题中的匹配比描述或关键词中的匹配更重要，完整单词比部分单词更重要；
指代某个页面的词（*keymaps*、*build tools*）会打开该页面。有些设置还能通过其他名称找到：*zoom*
能找到字体大小，*line endings* 和 *crlf* 能找到 EditorConfig 行（行尾），*encoding* 能找到它的
字符集，*hotkey* 和 *keybinding* 能找到快捷键，*colour scheme* 能找到主题，*soft wrap* 能找到
自动换行的行，*gutter* 能找到行号。命令名称会找到键位映射页面，并把你输入的词放入其快捷键筛选器中。

- `Ctrl+F`（macOS 上为 `Cmd+F`）可以从窗口中的任何位置跳到搜索框。在侧边栏拥有焦点时输入字母或
  数字会开始搜索，而在搜索框中按 Down 会回到侧边栏。
- Escape 清除搜索；再按一次 Escape 关闭窗口。
- 在搜索框中输入 `@modified` 只显示你更改过的设置；参见
  [你更改过的设置](#settings-you-changed)。
- 在某个页面上打开设置的命令，例如**代码片段: 管理…** 或**设置同步: 设置…**，会先清除搜索。再次打开
  窗口时会保留上一次的搜索，并将其选中，以便输入时替换它。

## 配置目录

该文件夹按以下优先顺序选择：

| 来源 | 位置 |
| --- | --- |
| `--config-dir <path>`（CLI） | 该路径 |
| `--dev` 标志 | `~/.editora-dev/` |
| `EDITORA_CONFIG_DIR`（环境变量） | 该路径 |
| 默认 | `~/.editora/` |

`--dev` 优先于该变量，因此开发启动永远不会使用你日常的文件夹；要让开发实例使用其他文件夹，请用
`--config-dir` 指定它。

`~` 是你的主目录；在 Windows 上它是 `%USERPROFILE%`，因此默认文件夹是 `%USERPROFILE%\.editora`。

使用 `--dev` 运行一个永远不会触及你日常设置或会话的开发实例。实际使用的路径显示在**关于 Editora**
中。所有标志请参见[命令行参考](/docs/cli)。

### 两个编辑器共用一个配置文件夹

第二次启动通常会转到已经在同一配置文件夹上运行的编辑器，因此一个文件夹只有一个进程。用
[`--new-instance`](/docs/cli#one-editor-not-two) 再启动一个，就会有两个进程共用该文件夹。这是
安全的：每个进程只写入它更改过的内容，因此两个进程的设置、会话、项目、笔记、书签、断点、宏、词典和
本地历史都会被保留。

第二个进程会在其状态栏中显示一次性提示。在一个进程中所做的更改，只有在另一个进程重启后才会出现在
其中；当两者更改了同一项设置或条目时，最后保存的那个生效。
[设置同步](/docs/settings-sync)只在第一个进程中运行。

## 文件

| 文件 | 内容 |
| --- | --- |
| `settings.json` | 偏好设置：字体、主题、键位映射、制表符大小、视图选项、自动保存、键绑定覆盖。从不包含 AI API 密钥 |
| `workspace-state.json` | 无项目窗口的会话：打开的文件、折叠、工具窗口布局、窗口位置和大小，以及为零散文件选择的 [Python 解释器](/docs/python#the-python-interpreter) |
| `windows/<id>.json` | 每个额外的无项目窗口的会话 |
| `recent-files.json` | 最近的文件列表 |
| `search-history.json` | 你最近的[在文件中查找](/docs/navigation#find-in-files)查询 |
| `agent-sessions.json` | 你最近的 [AI 智能体](/docs/ai#ai-agent)对话，以便你恢复它们。每个对话的标题取自其第一条提示 |
| `projects.json` + `projects/<id>.json` | 项目索引和每个项目的会话，包括为其选择的 [Python 解释器](/docs/python#the-python-interpreter) |
| `bookmarks.json` | 书签（按项目） |
| `notes.json` | 个人笔记（按项目） |
| `reviews.json` | [代码审查](/docs/code-review)讨论串（按仓库） |
| `breakpoints.json` | 调试器断点（按项目） |
| `debug-adapters.json` | 你自己的[调试适配器](/docs/debugging-adapters#debug-adapters-of-your-own)，用**调试: 编辑调试适配器**打开 |
| `languages.json`、`grammars/*.json` | 你自己的[语言](/docs/languages#languages-of-your-own)及其 TextMate 语法，用**语言: 编辑你的语言**打开 |
| `language-servers.json` | 你自己的[语言服务器](/docs/lsp#language-servers-of-your-own)，用**LSP: 编辑语言服务器**打开 |
| `connections.json` | 保存的 SFTP 连接（不含密钥），包括每个主机是否可以[运行命令](/docs/remote)及其工具命令，以及哪些容器和 WSL 发行版可以运行项目的工具 |
| `plugins.json` + `plugins/<id>/` | 已启用的插件及其文件夹 |
| `dictionary.txt` | 你添加的拼写检查单词 |
| `macros.json` | 保存的键盘宏（格式版本 2；较旧的文件在读取时会被转换，其键绑定会被保留） |
| `abbreviations.json` | 你的缩写 |
| `trusted-folders.json` | 你信任的文件夹：它们的构建、项目设置、JavaScript 工具和 HTTP 脚本可以运行，语言服务器也可以加载它们的构建（[信任允许什么](/docs/trusted-folders)） |
| `snippets/<lang>.json`、`templates/*.json` | 你的代码片段和文件模板 |
| `themes/*.css`、`editor-themes/*.css` | 你[自己的主题](/docs/themes-fonts) |
| `history/` | [本地历史](/docs/local-history) |
| `http-history/` | [HTTP 客户端](/docs/http-client)为每个 `.http` 文件保存的最近响应和所选环境 |
| `keys/secrets.enc` + `keys/secrets.key` | AI API 密钥，使用 AES-256-GCM 加密，仅在没有系统钥匙串响应时使用（参见 [API 密钥保存在哪里](/docs/ai#where-api-keys-are-kept)）。设置导出不包含此文件夹 |
| `cache/` | Editora 下载或构建、并且可以重新构建的数据：XML 架构、Maven 原型目录、编译后的 Kotlin 脚本、HTTP 客户端的脚本运行器。设置导出不包含此文件夹 |

偏好设置、会话和列表文件都是 **JSON**。如果没有 `settings.json`，Editora 会自动转换现有的
`settings.toml`。一旦替代它的 JSON 文件被安全写入，旧文件会被重命名为
`settings.toml.migrated` 并保留下来，因为 JSON 文件不会保留它的注释。

### 安全副本

这些文件夹和文件保存 Editora 在替换某些内容之前所做的副本。它们只在需要时才会创建。

| 路径 | 内容 |
| --- | --- |
| `recovery/` | 有未保存更改的标签页的文本，用于[崩溃恢复](/docs/undo-history#crash-recovery)。在你保存或关闭时删除 |
| `save-backups/` | 正在被原地覆盖的文件的先前内容，直到该次保存完成。中断的保存遗留下来的副本会在下次启动时提供 |
| `line-ending-originals/` | 最近 30 个在保存时被改写了[混合行尾符](/docs/editorconfig#files-with-mixed-line-endings)的文件的原始字节 |
| `sync/` | [设置同步](/docs/settings-sync)的工作副本（`sync/repo/`）以及被同步替换的文件的副本（`sync/backups/`） |
| `settings.json.before-reset-<date>.bak` | 执行**恢复默认值**或**从备份还原…** 之前的偏好设置 |
| `backups/config.before-import-<date>.zip` | 执行**导入配置…** 之前的整个配置，包括 HTTP 历史（从不包含 AI API 密钥），只有你可以读取 |
| `<name>.v<n>.bak` | 由较新的 Editora 写入、被较旧的 Editora 放到一边的文件（参见[架构版本控制](#schema-versioning)） |
| `<name>.corrupt.bak` | 读取时为空、已损坏或不是有效 UTF-8 的配置文件 |

无法读取的配置文件永远不会被默认值悄悄替换：原文件会被复制到 `<name>.corrupt.bak`，并在启动时于
状态栏中报告该问题。

### 项目内部

这些文件位于项目本身而不是你的配置目录中，因此可以提交并共享：

| 文件 | 内容 |
| --- | --- |
| `.editora/settings.json` | 此项目自己的值：其文件的编辑方式、构建命令、调试器程序和语言服务器（列表如下） |
| `.editora/run-configurations.json` | 为团队导出的[运行配置](/docs/run-debug) |
| `.editora/debug-adapters.json` | 项目自己的[调试适配器](/docs/debugging-adapters#debug-adapters-of-your-own)，在文件夹受信任后使用 |

项目的 `.editora/settings.json` 只能设置以下内容：

| 设置 | 在文件中 |
| --- | --- |
| 缩进样式（检测、空格或制表符）和制表符大小（1 到 16） | `editor` → `indentStyle`、`tabSize` |
| 标尺，以及按语言设置标尺（第 1 到 1000 列） | `editor` → `rulers`、`languageRulers` |
| 代码中自动换行，以及 Markdown 和纯文本中自动换行 | `editor` → `wordWrap`、`wordWrapProse` |
| 保存时删除行尾空白，以及保存时在文件末尾添加换行符 | `editor` → `trimTrailingWhitespace`、`insertFinalNewline` |
| 拼写检查语言（`en_US`、`en_GB`、`es`、`es_MX` 或 `fr`） | `editor` → `spellLanguage` |
| 每个构建工具运行的命令（Maven、npm、Cargo、Go、Gradle、sbt、Mill、Scala CLI、Clojure、Leiningen、Babashka） | `buildCommands`，按工具 |
| Java、Python、JavaScript、Go、Rust、C#、Ruby 和 PHP 调试器以及 GDB 的程序 | `debugTools`，按调试器 |
| 某种语言运行哪个语言服务器，以及是否运行它 | `lspCommands`、`lspEnabled`，按服务器 |
| [Bash 服务器的选项](/docs/shell#bash-server-options) | `bashIde` |
| [HTML 服务器的选项](/docs/html-language-server#settings--lsp--html)（VS Code 的 `html.*` 名称） | `html`，或顶层的 VS Code 点分 `html.…` 键 |

```json
{
  "version": 2,
  "editor": { "tabSize": 2, "rulers": [100], "trimTrailingWhitespace": true },
  "buildCommands": { "maven": "./mvnw" },
  "lspEnabled": { "rust": false }
}
```

外观、键位映射和字体仍然是个人的，因为检出一个仓库不应该打乱别人的编辑器。删除行尾空白和末尾换行符
只存在于项目级别：在你自己的设置中，它们交给 `.editorconfig` 处理。超出范围的值会被忽略，而不是被
调整到范围内。

- **信任**。项目的值只有在你信任该文件夹后才会生效（*项目: 信任此项目的设置*，
  `lsp.trustProjectSettings`，或设置中的**信任文件夹…**）。在未受信任时，项目仍然可以关闭语言
  服务器（因为这只会少运行程序），可以设置 Bash 服务器除程序路径和 explainshell 服务器以外的选项，
  也可以设置 HTML 服务器的选项，这些都不会运行任何程序。
- **`.editorconfig` 优先**，只要它对某项有规定：项目的值会取代你的值，而文件的 `.editorconfig`
  规则仍然排在最前。
- **在设置中**。在项目窗口中，设置顶部显示**编辑设置的范围 所有项目 | 此项目：name**。*此项目*
  会写出项目的名称（即窗口标题显示的名称，其工具提示中是文件夹）；*所有项目*的工具提示说明它用于每个
  窗口，除非项目设置了自己的值。选中**此项目**时，该栏会被着色，窗口标题变为*设置 — 项目：name*，
  栏下方的说明会写出项目名称以及更改将写入的 `.editora/settings.json`。在**所有项目**中，每一行
  编辑的都是你自己的设置，而项目设置了的行会显示“已被此项目覆盖”。在**此项目**中，只有上面列出的行
  可以更改；每一行显示项目的值，或以你的值作为起点，更改会写入项目的文件，并保留文件的其余部分。项目
  设置了的行会显示“为此项目设置”，并带有**使用我的设置**，它会移除项目的值。在文件夹未受信任时，该栏
  会说明这一点并带有**信任文件夹…**，而各行会说明在信任该文件夹之前该值不会生效。
- 由较新的 Editora 写入的文件不会通过设置更改；请改为将其作为文件编辑。远程项目的文件不会被读取。

**项目: 编辑项目设置…**（`project.editSettings`）会创建该文件并附带一个示例。现有的项目 TOML 文件
仍然可以读取，并会在你打开**编辑项目设置**时被转换。参见
[项目](/docs/workspace#settings-a-project-can-commit)。

## 偏好设置（settings.json）

在设置窗口中编辑，或直接编辑：

```json
{
  "fontFamily": "JetBrains Mono",
  "fontSize": 14,
  "theme": "Editora Dark",
  "tabSize": 4,
  "autoSave": "afterDelay"
}
```

`autoSave` 接受 `off`、`afterDelay` 或 `onFocusChange`。文本缩放单独保存为 `fontZoom`（用
`C-=` / `C--` / `C-0` 或 Ctrl+滚轮调整）。当它不是 100% 时，外观页面会说明这一点，并带有一个
**重置缩放**链接。

### 手动编辑 settings.json

高级页面上的**路径**链接会在编辑器标签页中打开 `settings.json`。在那里保存它会立即在每个窗口中生效，
包括设置窗口，状态栏会显示“已应用保存的 settings.json。”不是有效 JSON 的文件不会应用任何内容；修正
后再次保存即可。用其他程序所做的更改会在下次启动 Editora 时生效。

在路径下方，高级页面会列出未按原样使用的值：

- 不是设置的键：它会被忽略，并在下次保存时被删除；
- 类型错误的值：使用默认值；
- 被调整到范围内的值，例如字体大小 -5 会按 6 使用。

### 容器

`containerEngine` 是 Editora 为[工具在容器中运行](/docs/remote#tools-in-a-container)的项目
所运行的命令：留空（默认）表示 `docker`；`podman` 也可以，像 `flatpak-spawn --host docker` 这样的
命令行同样可以。它就是 设置 → 远程 中的**容器引擎**字段。`containerBindings` 记录你用*容器: 在
容器中运行此项目的工具…* 为每个项目文件夹选择的容器，从文件夹路径映射到容器名称；*容器: 在本机运行
此项目的工具*会删除该文件夹的条目。容器或 WSL 发行版是否可以运行项目的工具，与主机的答复一起保存在
`connections.json` 中。

### JavaScript 和 TypeScript 工具

`nodePath` 是运行、运行配置、调试、包脚本、语言服务器和 HTTP 脚本所使用的 Node.js。它就是
**设置 → 构建工具** 下、npm 旁边单独卡片上的 **Node.js** 字段。留空（默认）表示自动：如果 nvm 中有
项目的 `.nvmrc` 或 `.node-version` 所指定的版本就用它，否则使用 PATH 上的 `node`。

ESLint 和格式化是 **设置 → LSP** 下 TypeScript 卡片中的**ESLint 与格式化**这几行。ESLint、Prettier
和 Biome 只在受信任的文件夹中运行：

| 键 | 设置行 | 默认值 |
| --- | --- | --- |
| `eslintEnabled` | 使用 ESLint 检查 | `true` |
| `jsFormatter` | 格式化程序：`auto`（自动）、`prettier`、`biome` 或 `server`（TypeScript 服务器） | `auto` |
| `jsOrganizeImportsOnSave` | 保存时整理导入 | `false` |
| `eslintFixOnSave` | 保存时应用 ESLint 修复 | `false` |
| `jsFormatOnSave` | 保存时格式化 | `false` |

**自动**会在项目有自己的 Prettier 或 Biome 时用它来格式化，否则使用 TypeScript 服务器。这三个保存时
的操作按上述顺序在你亲自执行的保存之后运行，从不在自动保存之后运行。当它们更改了文件时，文件会被再次
保存，并且它们的更改作为一步撤销。参见[语言服务器（LSP）](/docs/lsp)。

### Python

Python 设置位于 **设置 → LSP** 下的 **Python** 卡片上。即使关闭了语言服务器和调试，该卡片仍然可以
编辑，因为运行和测试也会使用解释器：

| 键 | 设置行 | 默认值 |
| --- | --- | --- |
| `pythonDebugCommand` | Python 解释器（运行、调试和代码智能的后备选项） | 留空（`PATH` 上的第一个 Python） |
| `pythonFormatOnSave` | 保存时格式化 (Ruff/Black) | `false` |

该解释器是后备选项：当项目没有虚拟环境（`.venv` 或 `venv`）且没有为其选择解释器时使用。路径或像
`python3.12` 这样的纯名称都可以；纯名称会在 `PATH` 上查找，运行、调试和 Pyright 都是如此。卡片上的
**选择…** 按钮会运行**Python: 选择解释器**（`python.selectInterpreter`），为窗口的项目选择解释器；
该选择随项目的会话保存，而不是保存在 `settings.json` 中。参见
[Python 解释器](/docs/python#the-python-interpreter)。

**保存时格式化 (Ruff/Black)** 会在你亲自执行保存之后，用 Ruff 或 Black（优先使用项目自己的）格式化
Python 文件，如果格式化更改了文件，则再次保存。自动保存不会进行格式化。

### Java 调试

Java 调试器的设置位于 **设置 → 调试** 下的 **Java** 卡片上：

| 键 | 设置行 | 默认值 |
| --- | --- | --- |
| `debugHotCodeReplace` | 将代码更改应用到运行中的 Java 程序：`auto`（保存时）、`manual`（仅通过“调试: 应用代码更改”）或 `off`（从不） | `auto` |
| `debugStepFilters` | 单步进入时跳过 JDK 类和合成方法 | `true` |
| `debugShowStatics` | 在变量中显示静态字段 | `true` |
| `debugShowToString` | 显示 toString() 值 | `true` |
| `debugSuspendAllThreads` | 一个线程停止时挂起所有线程 | `false` |
| `debugExceptionTypes` | 异常断点：仅限这些类（以逗号分隔） | 留空（每个异常） |

**显示 toString() 值**会显示每个对象的 `toString()` 返回的内容，这会在每次停止时运行你程序的代码；
关闭时，对象显示为 `Type@id`。它从下一个调试会话起生效。参见
[查看值](/docs/debugging-values#inspecting-values)。

**一个线程停止时挂起所有线程**会让断点、异常或单步停止程序的每个线程，并让“继续”恢复所有线程；关闭时，
只有命中的那个线程会停止。它从下一个调试会话起生效。参见
[Java 程序中的线程](/docs/java#threads-in-a-java-program)。

### Python 调试

**设置 → 调试** 下的 **Python** 卡片包含：

| 键 | 设置行 | 默认值 |
| --- | --- | --- |
| `debugPythonSubprocesses` | 调试 Python 子进程 | `true` |
| `debugPythonTemplates` | 模板断点：`auto`（自动）、`on`（Django 和 Jinja）或 `off`（关闭） | `auto` |

开启时，被调试的 Python 程序启动的进程（`multiprocessing`、Python 子进程）也会在其自己的会话中被
调试；关闭时，它在没有调试器的情况下运行。**模板断点**让 Django 或 Jinja 模板中的断点在其所在行停止；
“自动”会为使用 Django 或 Jinja 的项目开启它。参见
[调试 Python](/docs/python#debugging)。

### Go 调试

**设置 → 调试** 下的 **Go goroutine** 这几行决定线程视图列出哪些 goroutine：

| 键 | 设置行 | 默认值 |
| --- | --- | --- |
| `debugGoHideRuntimeGoroutines` | 隐藏运行时 goroutine | `true` |
| `debugGoPprofLabels` | 名称中的 pprof 标签（`*` 表示每个标签，或像 `job, region` 这样的键） | `*` |
| `debugGoGoroutineFilter` | Goroutine 筛选器，使用 Delve 的语法（`-with label job=*`） | 留空（每个 goroutine） |

参见 [Goroutine](/docs/go#goroutines)。

### 表达式求值

**设置 → 调试** 下的**表达式求值**包含：

| 键 | 设置行 | 默认值 |
| --- | --- | --- |
| `debugEvaluationTimeLimit` | 时间限制，以秒为单位（`0` 表示各调试器自带的限制） | `10` |

GDB 和 Python 的调试器会在超过这个时长后中止表达式的调用，程序则停留在原处暂停。参见
[时间限制](/docs/debugging-values#time-limit)。

### 标尺和缩进参考线

以下是 **设置 → 编辑器 → 显示** 下的行：

| 键 | 设置行 | 默认值 |
| --- | --- | --- |
| `showColumnRuler` | 显示标尺 | `true` |
| `rulers` | 标尺，例如 `80, 120`（留空表示无） | `[80]` |
| `languageRulers` | 按语言设置标尺，例如 `java: 100; python: 79, 88` | 无 |
| `showIndentGuides` | 显示缩进参考线 | `true` |

`languageRulers` 把一种语言映射到它自己的列，这些列会代替 `rulers` 用于该语言的文件；空列表表示该
语言没有标尺。列的范围是 1 到 1000。`.editorconfig` 的 `max_line_length` 会替换第一个标尺（参见
[EditorConfig](/docs/editorconfig#rulers-and-max_line_length)）。在大文件模式下，缩进参考线是关闭
的，无论设置如何。

设置它们的面板命令，以及标尺和缩进参考线的绘制方式，请参见
[空白字符和列标尺](/docs/editing#whitespace-and-the-column-ruler)。

```json
{
  "rulers": [80, 120],
  "languageRulers": { "java": [100], "python": [79, 88], "markdown": [] },
  "showIndentGuides": true
}
```

### 自动换行

**设置 → 编辑器 → 显示** 下有两行，一行用于代码，一行用于文本（参见[自动换行](/docs/editing#word-wrap)）：

| 键 | 设置行 | 默认值 |
| --- | --- | --- |
| `wordWrap` | 代码中的长行自动换行 | `false` |
| `wordWrapProse` | Markdown 和纯文本中的长行自动换行 | `true` |

*视图: 切换自动换行*（`view.toggleWordWrap`）会切换两者中控制当前文件的那一个。

## 架构版本控制

每个结构化的配置文件都带有一个 `schemaVersion`。Editora 在读取时会自动把较旧的文件迁移到新版本。由比
你正在运行的版本**更新**的 Editora 写入的文件，会被备份到 `<name>.v<n>.bak`，并加载默认值，因此较旧
的构建永远不会破坏较新的配置。当你回到较新的构建时，只要留在原处的文件仍然只包含默认值，它就会把那份
副本放回去。

## 导出与重置

- **导出配置…**（设置 → 高级，或 `config.export`）会把当前使用的配置文件夹压缩成一个带时间戳的归档，
  放在你的主目录中。`.bak` 备份和已安装的插件都包含在内。本地历史不包含在内，因为它保存的是你文件的
  文本，而不是配置。当有敏感内容需要排除时，导出前会弹出对话框询问：
  - AI API 密钥永远不会被导出：既不导出系统钥匙串，也不导出在没有钥匙串时保存它们的加密 `keys/`
    文件夹（参见[API 密钥保存在哪里](/docs/ai#where-api-keys-are-kept)）。
  - 除非你勾选**包含 HTTP 响应历史**，否则 HTTP 客户端的响应历史不会包含在内：保存的响应包含响应正文
    和完整的请求 URL，其中可能含有令牌或密钥。

  [设置同步](/docs/settings-sync)仓库 URL 中的密码或令牌总是会从导出中移除。运行时文件永远不会被
  包含：下载的语言服务器和调试适配器、已安装的 ShellCheck 和 shfmt、Typst CLI、`jdtls` 工作区、
  `sync/` 文件夹、锁文件、带有实时令牌的 MCP 端点文件，以及会话日志。
- **恢复默认值**（窗口底部，或 设置 → 高级）会先询问，默认按钮为**取消**。对话框会列出哪些内容会被
  重置、哪些会被保留，并写出即将创建的备份的名称。
  - 重置：外观、编辑器和语言设置，键位映射的选择（恢复为 Emacs），工具和服务器命令，AI 和语言服务器
    选项，外部工具，TODO 模式，工具栏布局，以及插件（关闭）。
  - 保留：AI API 密钥、同步连接、保存的远程站点、文本缩放、你的自定义快捷键（与你创建它们时所在的
    键位映射一起保存；宏、外部工具和运行配置的快捷键会随之转到默认键位映射）、代码片段、模板、缩写、
    宏以及个人词典。高于默认值的本地历史限制也会被保留，因此重置永远不会删除修订版本。

  在重置任何内容之前，当前的偏好设置会作为 `settings.json.before-reset-<date>.bak` 保存在
  `settings.json` 旁边，状态栏会写出该文件的名称。如果无法写入该副本，则不会重置任何内容。
- **导入配置…**（设置 → 高级，或 *配置: 从 Zip 导入*，`config.import`）读取由“导出配置”创建的
  zip。其对话框列出各个部分：偏好设置、键位映射和键绑定、外部工具、代码片段、文件模板、缩写、个人
  词典、宏、你自己的主题、远程站点、书签、笔记和断点，以及插件。每个部分都会说明 zip 中是否包含它，
  以及它会在这里替换、添加和移除什么。取消勾选某个部分即可保留你自己的。书签、笔记和断点（它们用另一台
  计算机的路径来指代文件）以及插件（它们会运行代码）默认不勾选。
  - 你导入的部分会整体替换你的对应部分。zip 中为空的 AI API 密钥会保留你已有的密钥，而 zip 中的副本
    没有 `data/` 的插件会保留它在这里的数据。
  - 安全设置永远不会被导入：插件支持、插件注册表 URL 及其签名检查、MCP 支持、其编辑和命令审批以及你
    允许的命令，还有 Claude Code IDE 连接，都会保持这里的状态，无论 zip 中写的是什么。对话框会在
    偏好设置下方说明这一点。
  - 在 zip 中开启的已导入插件在这里也会开启，但在你再次同意它们所做的事情之前，它们都不会运行：
    设置 → 插件 会把每个插件显示为*自你启用后已更改*，勾选它就会显示它能做什么。在另一台计算机上
    等待重启的更新或删除永远不会被导入。
  - 窗口布局、最近的文件、项目、受信任的文件夹和本地历史属于另一台计算机，永远不会被导入；对话框会
    说明它排除了多少个文件。
  - 在替换任何内容之前，你当前的配置会被复制到配置文件夹中的 `backups/`。
  - 偏好设置、键绑定、外部工具、代码片段、模板、缩写和词典会立即在每个打开的窗口中生效。宏、主题、
    远程站点、书签和插件在重启后生效，最后一个对话框会提供**立即重启**。
  - 不是 zip 的文件、顶层没有 `settings.json` 的 zip、位于配置文件夹之外的条目、比导出文件应有大小
    更大的 zip，或来自较新 Editora 的导出，都会被拒绝，并且不会导入任何内容。
- **从备份还原…**（设置 → 高级，在**恢复默认值**旁边）会在一个选择器中按从新到旧的顺序列出这些备份
  （输入以筛选，按 Enter 选择，按 Esc 取消），并把你选中的那一个放回去。当前生效的设置会先保存为一个
  新的备份，因此还原也可以用同样的方式撤销。

## 更多

- 键位映射和重新绑定：[键位映射与键绑定](/docs/keymaps)。
- 主题、字体和缩放：[主题与字体](/docs/themes-fonts)。
- 代码片段和模板：[代码片段与模板](/docs/snippets-templates)。
- 在每台计算机上使用相同的代码片段、缩写、模板、词典和快捷键：[设置同步](/docs/settings-sync)。

完整的内部细节见
[README](https://github.com/adriandeleon/Editora/blob/master/README.md)。
