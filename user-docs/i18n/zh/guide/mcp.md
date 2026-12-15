---
title: MCP 服务器
description: "通过内嵌的 Model Context Protocol 服务器，让 LLM 智能体观察编辑器状态并运行命令。"
source: e6aa0442acfb
---

Editora 可以在编辑器内部运行一个小型 [Model Context Protocol](https://modelcontextprotocol.io)
服务器，让 LLM 智能体（例如 Claude Code）看到你正在处理的内容，并通过 Editora 自己的命令进行操作。它**默认关闭**，并由一个安全提示对话框把关；在**设置 → MCP 服务器**中启用它。

[ADE](/docs/ade) 中的会话无需这项设置即可获得 Editora 的工具。设置关闭时，服务器仍会为它们运行，但只有它们能调用它：每个会话的智能体都持有一个自己的密钥，它的调用只限于它自己的文件夹。在你打开这项设置之前，你自己连接的 MCP 客户端会被拒绝。**设置 → AI 智能体 → 向智能体提供 Editora 的工具** 可关闭会话的这些工具。

## 它公开的内容

一个**仅限环回**、使用**不记名令牌认证**的 HTTP/JSON-RPC 服务器公开以下工具，分为四组：

| 组 | 工具 |
| --- | --- |
| **读取** | `list_open_files`、`list_tabs`、`read_buffer`、`get_selection`、`get_diagnostics`、`document_symbols`、`lsp_definition`、`lsp_references`、`lsp_hover`、`workspace_symbols`、`local_history`、`test_results`、`debug_state`、`spring_beans`、`spring_mappings`、`spring_live`、`git_status`、`todo_scan`、`find_in_files`、`list_commands` |
| **写入** | `edit_buffer`（可撤销的字符串替换编辑）、`propose_edit`（同样的编辑，先展示给你接受或拒绝）、`save_buffer` |
| **操作** | `open_file`、`execute_command`、[`debug_test`、`debug_step`、`evaluate`、`debug_stop`、`breakpoints`](#debugging) |
| **审查** | `list_review_comments`、`add_review_comment`、`reply_to_review_comment`、`resolve_review_comment` |

ADE 运行的对话还会获得 `start_session`、`send_to_session` 和 `list_sessions`，用来启动并联系它的[旁支会话](/docs/ade#side-sessions)；以及 `terminal_read`，它读取其文件夹的[终端窗格](/docs/ade#terminal)：标签页名称，以及活动标签页或指定标签页的最后几行（最多 400 行），并隐藏其中的机密。它只读取；没有任何工具会向你的终端输入内容。它们通过该对话的 MCP 中继环境中的一个令牌与该对话绑定，因此你自己连接的 MCP 客户端永远看不到它们。

因此，智能体可以观察实时状态、进行**可撤销的编辑**，并通过命令面板所用的同一个命令注册表来驱动编辑器。它运行在 JDK 内置的
HTTP 服务器上，因此没有新的依赖。

每个工具都会说明它是否只读取（`readOnlyHint`），会更改内容的工具还会说明更改是否可能丢失（`destructiveHint`）：`save_buffer`
写入文件，`execute_command` 可以运行任何东西，而 `edit_buffer` 可以撤销并留在缓冲区中。智能体可以据此决定在调用工具之前要询问你什么。

### 资源

除了工具，服务器还提供**资源**，智能体可以列出、读取和监视它们：

| 资源 | 读取的内容 |
| --- | --- |
| `file:///…` | 窗口中每个打开文件的实时文本，包括未保存的更改 |
| `editora://diagnostics` | 每个打开文件的语言服务器诊断，按路径列出（JSON） |
| `editora://reviews` | 窗口所在仓库中未关闭的[审查讨论串](/docs/code-review)（JSON） |
| `editora://git/status` | 窗口的 Git 状态：分支、上游、领先/落后、更改的文件（JSON） |

只有打开的文件才是资源：未在 Editora 中打开的文件无法通过这种方式读取。监视资源的智能体会在你打开或关闭文件时，以及被监视的文件、诊断或 Git 状态发生变化时得到通知。Editora 每秒检查一次，并且只在有智能体监听时才检查。

### 协议版本

服务器使用当前的 MCP 修订版 **2026-07-28**，以及从
**2024-11-05** 到 **2025-11-25** 的较早修订版。使用较旧修订版的智能体以
`initialize` 开始，并获得它所请求的修订版；使用当前修订版的智能体通过 `server/discover` 询问。Claude Code 会自己找到合适的版本。

### 编辑和保存

`edit_buffer` 在一个打开的缓冲区中把 `old_text` 替换为 `new_text`，通过编辑器的撤销历史进行。在 `save_buffer` 之前，不会向磁盘写入任何内容。

- `old_text` 必须是要替换的精确文本，并且必须在缓冲区中只出现一次，除非 `replace_all` 为 `true`。
- 要替换缓冲区的全部文本，智能体传入
  `replace_whole_buffer: true` 且不传 `old_text`。`old_text` 缺失或为空的编辑会被拒绝，永远不会扩大到整个缓冲区。如果缓冲区在智能体上次用 `read_buffer` 读取之后发生了变化，整个缓冲区的替换也会被拒绝；它会重新读取缓冲区并重试。

### 提议的编辑

`propose_edit` 接受 `edit_buffer` 的参数以及一个可选的 `reason`，并在编辑生效之前向你展示它：一个**提议**标签页，包含缓冲区现在与之后的差异、智能体给出的理由、**拒绝**和**接受**。智能体会等待你的回答，最多 4 分钟。

- **接受**把编辑作为一个可撤销的步骤应用。不会保存任何内容。
- **编辑**在编辑器中显示提议的文本而不是差异，这样你可以先修改它（**显示差异**返回；差异仍然显示智能体的提议，一条说明会告诉你“接受”应用的是你的文本）。智能体会被告知 `accepted_with_changes`，以及你接受时的文本。
- **拒绝**会把你在它旁边的字段中输入的内容（如果有）发送给智能体，让它可以尝试别的办法。关闭标签页也算拒绝。
- 如果 4 分钟内没有回答，标签页会关闭，什么都不会改变；智能体会被告知已超时。来自 Claude Code 的 IDE 连接的提议最多等待
  30 分钟，因为只要 Claude Code 的提示还在，它就会在自己那一侧等待；“编辑”在那里同样可用，并由 Claude Code 写入你接受的文本。
- MCP 客户端支持**任务**（MCP 2025-11-25，或
  2026-07-28 的任务扩展）的智能体会立即得到一个答复，即一个任务，并在之后询问你的决定；这样的提议最多等待 30 分钟，因为在此期间不会保持任何请求处于打开状态。如果智能体取消该任务，标签页会关闭，什么都不会改变。不支持任务的客户端按上述方式等待，取消它的调用（`notifications/cancelled`）也会以同样的方式关闭标签页。
- 一旦你单击了“接受”，编辑就会被应用，智能体也会被告知：在那之后到达的取消会被拒绝。
- 关闭窗口会拒绝其中所有未决的提议，智能体会被告知窗口已关闭。
- 如果你在提议打开期间在文件中输入，“接受”不会应用任何内容，智能体会被告知重新读取文件：你输入的内容永远不会被覆盖。

每个智能体编辑都会以这种方式提议，除非你关闭**设置 → MCP
服务器 → 应用智能体的编辑前先询问**（或从命令面板运行 **MCP: 应用智能体编辑前先询问**）：
`edit_buffer` 也会等待你的回答，拒绝会作为附带你的理由的错误返回给智能体。它默认是打开的，引入这一默认值的更新也为已有的安装打开了它；关闭后，`edit_buffer` 会立即应用。

![“提议：Shelf.java”标签页：Claude Code 提议对 Shelf.java 进行此更改，因为每个小计都应四舍五入到分；一个“为什么不接受？”字段，用于填写随“拒绝”发送回去的理由；“编辑”“拒绝”和“接受”按钮；以及唯一一行更改的并排差异](/screenshots/docs/mcp-proposed-edit.png "智能体提议的编辑，等待接受或拒绝。")

### 智能体运行的命令

在 `execute_command` 运行命令之前，Editora 会询问：*为 Claude Code 运行“Git: 推送”？*，并附上命令的 id。命令可以运行程序、更改文件并推送，因此**不运行**是默认按钮。

- **运行**只运行这一次；智能体的下一个命令还会再次询问。
- **始终允许**运行它并记住该命令：从此以后智能体运行它都不再询问。**MCP: 忘记始终允许的智能体命令**
  会让它们全部重新询问。
- **不运行**、关闭询问，或 4 分钟内没有回答，都不会运行任何东西，智能体会得到一个说明这一点的错误。

要不经询问就运行智能体命令，请关闭**设置 → MCP 服务器 → 运行智能体的命令前先询问**
（或运行 **MCP: 运行智能体命令前先询问**）。

`save_buffer` 会等待写入完成。只有当文件已在磁盘上时，它的结果才是 `saved`；如果保存被拒绝、失败或仍在进行中，结果就是一个错误。
`execute_command` 只报告命令运行了，因此需要知道保存是否已写入磁盘的智能体会使用 `save_buffer`，而不是运行 `file.save`。

`save_buffer` 从不询问，即使**应用智能体的编辑前先询问**
已打开也是如此。该设置保护的是对缓冲区文本的更改；保存不更改文本，它写入的是缓冲区已有的内容：你输入的内容以及已经应用的编辑。因此，智能体可以保存任何对应某个文件的已打开缓冲区，包括你已输入但尚未保存的文本。它不能保存无标题的缓冲区（那需要在编辑器中使用“另存为”），也不能保存它不允许写入的文件（参见
[智能体能访问哪些文件](#which-files-an-agent-can-reach)）。这是编辑器的常规保存，[本地历史](/docs/local-history)在打开时会像记录你的保存一样记录它。

### 代码智能与本地历史

对于在窗口中打开的文件，这些读取工具会像编辑器那样回答：

- `lsp_definition`、`lsp_references` 和 `lsp_hover` 接受打开文件中从 1 开始的 `line` 和
  `column`（省略 `path` 时为活动文件），并询问它的语言服务器。库中的位置以 `jdt://` 之类的 URI 作为路径。
- `workspace_symbols` 通过活动文件的语言服务器，按名称的一部分查找项目的符号。
- `spring_beans`、`spring_mappings` 和 `spring_live` 由
  [Spring Boot](/docs/spring-boot#for-agents-spring_beans-spring_mappings-spring_live)
  语言服务器回答：项目的 bean 及其装配方式、它的请求映射，以及正在运行的应用的实时数据。
- `local_history` 列出一个打开文件的本地历史修订，最新的在前（时间、原因、标签、大小），或者用 `revision` 返回某个修订的文本（0 为最新）。

没有语言服务器服务的文件、未打开的文件以及加密文件都会被拒绝，并附上原因。

另有两个工具读取窗口所显示的内容，而不运行任何东西：

- `test_results` 给出测试结果窗口中的上一次测试运行：它是否仍在运行、它的退出码和计数，以及每个未通过的测试，附带其消息、堆栈跟踪（最多 4,000 个字符）以及文件和行。
  `include_passed` 也会列出通过的测试。
- `debug_state` 给出获得焦点的调试会话：它的状态（暂停时为 `SUSPENDED`）、调用栈、所选的帧，以及你在调试窗口中已展开到的变量。要让智能体看到某个变量的内部，请在那里展开它。

### 调试

智能体也可以自己在调试器下运行测试，使用与 [Editora 智能体](/docs/ai)相同的工具，得到相同的回答：

- `debug_test` 运行 `path` 所指文件中第 `line` 行的测试（或用 `whole_class` 运行整个类），使用它指定的 `breakpoints`（绝对路径的 `path:line` 对，以逗号分隔），并回答它停在了哪里：调用栈和暂停帧的变量。它最多等待 `timeout` 秒（默认 180 秒），直到停下或结束。
- `debug_step` 让暂停的程序继续前进（`continue`、`over`、`into`、`out`），并回答它下一次停在哪里；`evaluate` 在暂停的帧中对表达式求值；`debug_stop` 结束会话。
- `breakpoints` 列出（`action: list`）、设置或移除（`set`、`remove`，用 `at` 给出绝对路径的 `path:line`）行断点。它们就是你自己的断点：编辑器会显示它们。

在 IDE 窗口打开的文件夹中，运行属于该窗口：它显示在该窗口的调试窗口中。在只有 [ADE](/docs/ade#the-agent-debugs-a-test) 会话工作的文件夹中，由该文件夹自己的调试器运行它，支持 Java（Maven、Gradle）、Python 和 Node 测试。`debug_test`、`debug_step`、`evaluate` 和 `debug_stop` 被标记为会运行代码的工具，因此你的智能体会在调用它们之前询问你，就像对任何此类工具一样。

### 审查评论

智能体可以参与 Git
仓库中任何文件的[代码审查](/docs/code-review)，你无需先打开任何东西（参见
[智能体能访问哪些文件](#which-files-an-agent-can-reach)）：

- `list_review_comments` 列出讨论串（用 `path` 列出某个文件的；用 `root` 列出仓库的，见下文），每个讨论串附带其行现在的位置、它的状态和它的评论。
- `add_review_comment` 在文件的某些行上开始一个讨论串，可附带一个可选的
  `suggestion`；对于发现，还可附带 `severity`（`blocker`、`important`、
  `minor`、`nit`）和 `category`。它会像任何审查评论一样显示在编辑器中那些行之后，并标记为智能体的评论。
- `reply_to_review_comment` 回复一个讨论串。
- `resolve_review_comment` 解决一个未关闭的讨论串，并附上说明做了什么的备注；备注会被保留，并注明是哪个智能体。

你在某些行上忽略过的发现不会再被添加到那里：
`add_review_comment` 会拒绝它，并把你的理由告诉智能体。

这些工具不会更改任何文件：它们只写入审查讨论串。评论只会写在智能体可以打开的文件上（见下文），并且在写入评论之前，该文件会在某个窗口中打开，让你能看到它。这些内容都不会到达 GitHub。

### 提示词

服务器还提供**提示词**，Claude Code 会把它们显示为斜杠命令（`/mcp__editora__<name>`）。每条提示词都根据窗口在那一刻所包含的内容写成：

| 提示词 | 它要求智能体做什么 |
| --- | --- |
| `review_changes` | 审查仓库中未提交的更改（列出更改的文件；智能体用 `git` 读取差异），并用 `add_review_comment` 记录每个发现。可选 `focus`（例如 `security`）和 `root`：要审查的仓库。 |
| `fix_open_comments` | 按照每条未关闭的审查评论的要求去做，并附上备注解决它，或在不同意时回复。可选 `path`：某个文件的评论；`root`：该仓库的评论。 |
| `explain_selection` | 解释编辑器中选中的代码，或光标所在的行。 |

### 智能体能访问哪些文件

指明文件的工具作用于与该文件相关的窗口：显示该文件的窗口，否则是项目文件夹包含该文件的窗口。因此智能体可以访问每个窗口的文件，无论是哪个窗口启动了服务器或拥有焦点，
`list_open_files` 也会列出每个窗口中打开的文件。没有指明文件的工具作用于 MCP 服务器所属的窗口（第一个打开它的窗口）：`find_in_files` 和 `todo_scan` 搜索该窗口的项目，连同其已打开缓冲区中未保存的文本，`todo_scan` 会给出每个标记的文件、行和列。ADE 会话的智能体可以向 `todo_scan` 传入 `added_by_session`，只获取它自己的更改新增的 TODO、FIXME、XXX、HACK 和 NOTE 注释以及被跳过的测试，与会话的**遗留**步骤所列的相同。它还可以调用 `coverage_of_changes`，获取它的更改新增的、文件夹的覆盖率报告显示没有任何测试运行过的行，与运行窗格的[未测试的更改](/docs/ade#untested-changes)所列的相同，并附上报告的时间，以及自报告写出后更改过的每个文件（标为过时）；没有报告时，它会说明哪条命令可以生成一份报告。`get_selection` 是例外：它读取你上次所在的窗口，也就是你选择文本的地方。

在另一个检出或工作树中工作的智能体用 **`root`** 指明它，即仓库（或其中某个文件夹）的绝对路径：之后 `git_status`、
`find_in_files`、`todo_scan`、`list_review_comments` 以及 `review_changes` 和
`fix_open_comments` 提示词都会针对该仓库回答，由项目包含该仓库的窗口回答，无论是哪个窗口启动了服务器。如果没有窗口包含它，它的仓库会作为项目在单独的窗口中打开，就像下面的
`open_file` 一样。无法访问的 `root`（例如不在任何 Git 仓库中）会被拒绝，永远不会用另一个仓库的状态来回答。没有 `root` 时，这些工具像以前一样针对服务器的窗口回答；`git-status` 和 `reviews`
资源始终如此。

Editora 不会根据智能体上次打开的内容来猜测仓库：一个服务器为所有已连接的客户端服务，因此在一个工作树中审查的 CLI 会话和在另一个工作树中的桌面会话会互相干扰对方的答案。[加密文件](/docs/encrypted-files)的任何内容都不会到达智能体：`read_buffer` 会拒绝它，`find_in_files` 和 `todo_scan`
会跳过它，`get_selection` 也不会给出其中选中的文本。

`open_file` 会在文件已经打开的地方选中它，或者在**项目文件夹**
包含它的窗口中打开它。如果没有窗口包含它，**Git
仓库**中的文件照样会打开，无需你做任何操作：该仓库会像**打开文件夹…**
那样成为单独窗口中的一个项目，并且该窗口会来到前台，让你看到智能体打开了什么。`add_review_comment` 对没有窗口包含的文件也会这样做，然后再写入评论。审查在另一个工作树中检出的分支可以直接进行。如果关闭了“项目”功能，文件会改为在服务器的窗口中打开。

以这种方式打开仓库不会信任任何东西：它的语言服务器、构建和运行配置会像你打开的任何文件夹一样等待你的信任。`open_file`
会拒绝**不在任何 Git 仓库和打开的项目中**的文件（例如你主文件夹中的文件）、包含你主文件夹的仓库中的文件（
dotfiles 仓库）、版本控制元数据（如 `.git/`），以及 Editora 的
[配置文件夹](/docs/configuration)。链接以它指向的位置为准。被拒绝的请求会告诉智能体，你必须自己打开该文件。

你自己打开的文件，无论在哪里，智能体都可以像读取和编辑任何其他打开的缓冲区一样读取和编辑，只有一个例外：`edit_buffer` 和
`save_buffer` 会拒绝文件位于 Editora 的
[配置文件夹](/docs/configuration)、版本控制元数据（如
`.git/`）或项目自己的 `.editora/` 文件夹中的缓冲区。设置、键位映射、插件和 Git 钩子可以让编辑器或 Git 运行命令，而项目的
`.editora/` 中存放着它的语言服务器命令、共享的运行配置和审查，Editora 会在你下次重启或运行时执行它们；因此它们都不会代表智能体写入，包括指向它们的链接。智能体仍然可以读取它们，`propose_edit` 也会拒绝它们。
[AI 智能体](/docs/ai#ai-agent)也有同样的限制。

### 插件与信任

打开插件和安装插件由你决定，永远不由智能体决定，信任文件夹也是如此。`execute_command` 会拒绝每一个 id
提到信任的命令（如 `workspace.trustFolder` 和
`lsp.trustProjectSettings`），并在 `list_commands` 中省略它们。
`execute_command` 会拒绝**视图: 切换插件**（`view.togglePlugins`）和每一个 **插件:** 命令：浏览和安装（`plugins.browse`、
`plugins.installFromDisk`）、签名注册表要求（`plugins.toggleRequireSignature`）以及注册表地址（`plugins.setRegistryUrl`）。它们在 `list_commands` 中被省略，被拒绝的请求会告诉智能体请你来运行它。移除插件只能在“设置 → 插件”中进行，`edit_buffer` 和 `save_buffer` 会拒绝插件文件夹中的文件以及 `plugins.json`，它们都位于配置文件夹中。

`execute_command` 还会拒绝那些决定智能体可以不经询问做什么的命令：MCP 审批开关（`mcp.toggleEditApproval`、
`mcp.toggleCommandApproval`）、打开或关闭 MCP 或 Claude Code 连接、向 AI 智能体提供 Editora 的工具，以及编辑所依赖的安全网：只读模式、本地历史、崩溃恢复、管理员保存、远程执行和远程图片。它们同样在 `list_commands` 中被省略。

智能体仍然可以运行已启用的插件所添加的命令。

### 参数检查

每个工具在做任何事之前都会验证其参数：

- 工具未定义的参数会被拒绝，错误中会列出可接受的名称，因此拼错的参数不会被悄悄忽略。
- `path` 必须是绝对路径。空路径或相对路径会被拒绝。接受可选 `path` 的工具在省略它时使用活动缓冲区。

## 启用和连接

1. 在**设置 → MCP 服务器**中打开它（或运行**视图: 切换 MCP 服务器**，
   `view.toggleMcp`），并接受安全提示。
2. 单击设置页面上的**复制连接命令**，单击状态栏中的
   **MCP** 指示器，或运行 **MCP: 复制连接命令**（`mcp.copyEndpoint`）。它会复制类似下面这样的一行，其中带有你所安装版本的启动器：

   ```bash
   claude mcp add --scope user editora -- editora mcp
   ```

   在终端中粘贴运行一次即可。之后 Claude Code 会启动
   [`editora mcp`](/docs/cli#connecting-an-agent-over-mcp)，它把请求转发给正在运行的编辑器，并在重启或换了新令牌后重新找到它，因此无需再做任何设置。使用 `--scope user` 时，它在你运行 Claude Code 的每个文件夹中都能工作。
3. 页面上的**服务器**一行显示**运行于**端点 URL，或显示**关闭**。端点也会写入你的[配置文件夹](/docs/configuration)中的
   `mcp-endpoint.json`，供发现使用。

如果 Claude Code 在 Editora 之前启动，或者服务器已关闭，它仍然能看到这些工具，而每次调用都会回答：必须启动 Editora 并打开其 MCP 服务器。

### Claude Code 插件

除了 `claude mcp add`，你也可以安装 Editora 的 Claude Code 插件。它会为你设置好 `editora mcp`，并添加两个技能：一个用于审查更改并把发现留作[审查评论](/docs/code-review)，另一个用于编辑你已打开的文件而不丢失未保存的更改。在 Editora 检出的根目录中运行：

```bash
claude plugin marketplace add ./integrations/claude-code
claude plugin install editora@editora
```

如果 `editora` 不在你的 `PATH` 上，请添加 `--config editora_bin=`，后接
**复制连接命令**所显示的启动器。这些技能只预先批准 Editora 的只读工具：在使用会更改内容的工具之前，Claude Code 仍会询问。

该插件连接的是使用常规配置文件夹的 Editora。要连接用 `--dev` 启动的 Editora，请在设置了 `EDITORA_DEV=1` 的情况下启动 Claude Code；对于用其他配置文件夹启动的 Editora，请把 `EDITORA_CONFIG_DIR` 设为该文件夹（你可能已经为 Editora 这样做了）。插件的服务器和钩子都会把它们传递下去。

插件的钩子会在 Claude Code 即将更改文件时以及它的一轮结束时通知 Editora，因此**智能体: 审查更改**会显示每一轮。你中断的一轮会在你发送下一条提示词时结束；子智能体完成并不会结束这一轮。

### 通过 HTTP 连接

对于连接到 URL 而不是启动程序的智能体，**复制 HTTP
命令**（**MCP: 复制 HTTP 命令**，`mcp.copyHttpEndpoint`）会复制一条带有端点 URL 和令牌的 `claude mcp add --transport http` 命令。该命令只在服务器停止或获得新令牌之前有效：重启之后请重新复制。

![设置中的 MCP 服务器页面：“启用 MCP 服务器”开关已打开，“服务器”一行显示“运行于”一个 http://127.0.0.1 端点，并带有“复制连接命令”和“新令牌”按钮](/screenshots/docs/settings-mcp.png "服务器运行时的“设置 → MCP 服务器”，带有复制连接命令的按钮。")

## Claude Desktop

Claude Desktop 可以通过
[`integrations/claude-desktop`](https://github.com/adriandeleon/Editora/tree/master/integrations/claude-desktop) 中的 **Editora** 扩展使用同样的工具。用 Claude Desktop 打开其中的 `editora.mcpb`，当它询问
**Editora command** 时，保留 `editora`，或填写**复制连接命令**
所显示的完整路径。Editora 必须正在运行，并且打开了 MCP 服务器。对于用 `--dev` 启动的 Editora，请打开该扩展的 **Development
instance** 设置；对于用其他配置文件夹启动的 Editora，请把该文件夹填为它的 **Config folder**。

## Claude Code 的 IDE 连接（实验性）

Claude Code 还可以像它的 VS Code 和 JetBrains
插件那样连接到编辑器。**设置 → MCP 服务器 → 允许 Claude Code 以 IDE 的方式连接（实验性）**
（或 **Claude Code: 切换 IDE 连接（实验性）**）为每个窗口打开此功能，与 MCP 服务器开关一起：

- 窗口会在 `~/.claude/ide` 中写入一个锁文件（设置了 `$CLAUDE_CONFIG_DIR/ide`
  时则写在那里）。该文件指明窗口的项目文件夹并包含一个随机令牌，只有你能读取它。关闭窗口或关闭该设置会删除这个文件。
- 在 Claude Code 中运行 `/ide` 并选择 Editora。在
  Editora 的某个终端中启动的 `claude` 会自动连接到该终端所在的窗口。
- 当 Claude Code 请求你允许一次编辑时，该更改会在
  Editora 中以**提议**差异标签页的形式打开。**接受**让 Claude Code 写入该更改，你打开的文件会显示它；**拒绝**会驳回它。Claude
  Code 正在创建的文件显示为新文件。如果你改为在 Claude Code 中回答，该标签页会关闭。在 auto 模式下 Claude Code 不会询问，因此不会打开差异。
- 你选择的内容会在你选择时发送给 Claude Code，这样它就知道“这个”指的是什么。**Claude Code: 发送选区**会把所选的行作为
  @-提及发送。Claude Code 还可以请求打开的文件、诊断（附带其范围）和修改状态，并且可以打开和保存文件。

Anthropic 没有为这种连接提供文档。Editora 按照其他人描述的插件行为来实现，因此 Claude Code 的更新可能会破坏它。
MCP 服务器和 `editora mcp` 仍然是受支持的途径。

## 安全

服务器只绑定到环回接口（从不绑定到网络），要求不记名令牌，在你启用之前保持关闭，并且会先显示安全提示。
`open_file` 只打开已打开项目和 Git 仓库中的文件，从不打开你主文件夹自身的文件，写入工具会拒绝配置文件夹和版本控制元数据（参见
[智能体能访问哪些文件](#which-files-an-agent-can-reach)）。即便如此，
`execute_command` 几乎可以运行任何命令（插件和信任相关的命令除外；参见[插件与信任](#plugins-and-trust)），因此每个命令都会先询问，除非你关闭了这一点（参见[智能体运行的命令](#commands-an-agent-runs)），并且智能体的编辑会先展示给你。只连接你信任的智能体。没有任何 MCP 工具可以读取已打开的
[加密文件](/docs/encrypted-files#what-editora-keeps-out-of-an-encrypted-file)的文本。简易界面模式会关闭它。

`mcp-endpoint.json` 包含端点 URL **以及不记名令牌**。在文件系统支持 POSIX 权限的地方（因此不包括 Windows），Editora 会把该文件限制为只有你的用户帐户可以访问。服务器停止时它会删除该文件，并在导出配置中省略它。令牌是唯一能阻止你计算机上的其他程序驱动编辑器的东西，因此任何能读取该文件的程序都可以连接。每次服务器启动时，端口和令牌都是新的。
`editora mcp` 在每条消息时都会从文件中读取它们，因此用连接命令设置的智能体会继续工作；用 HTTP 命令设置的智能体则需要重新设置。连接命令本身不包含令牌。

“设置 → MCP 服务器”上的**新令牌**会在服务器继续在同一端口上运行的同时替换令牌，并重写 `mcp-endpoint.json`。此后，所有用 HTTP 命令设置的智能体都会被拒绝，它们已打开的通知流也会被关闭；请给它们新的命令。通过 `editora mcp` 连接的智能体会自己获取新令牌：在文件包含新令牌之前，旧令牌仍然有效。

`editora mcp` 只会把令牌发送到本机环回接口上的普通 `http://` 地址；它会忽略指向任何其他地址的端点文件。

由网页发送的请求（其 `Origin` 不是这台计算机）会被拒绝，即使带有令牌也是如此，因此浏览器中打开的网站无法访问编辑器。

命令：`view.toggleMcp`、`mcp.copyEndpoint`、`mcp.copyHttpEndpoint`。
