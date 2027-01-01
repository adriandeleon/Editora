---
title: MCP server
description: Let an LLM agent observe editor state and run commands through an embedded Model Context Protocol server.
category: Integrations
order: 3
beta: true
---

Editora can run a small [Model Context Protocol](https://modelcontextprotocol.io)
server inside the editor, so an LLM agent (Claude Code, for example) can see what
you're working on and act through Editora's own commands. It's **off by default**
and guarded by a security-notice dialog; enable it in **Settings → MCP Server**.

Sessions in the [ADE](/docs/ade) get Editora's tools without that setting. With
it off, the server still runs for them, but only they can call it: each session's
agent holds a key of its own, and its calls stay in its own folder. MCP clients
you connect yourself are refused until you turn the setting on. **Settings → AI
Agent → Give the agent Editora's tools** turns the sessions' tools off.

## What it exposes

A **loopback-only** HTTP/JSON-RPC server with **bearer-token auth** exposes
these tools, in four groups:

| Group | Tools |
| --- | --- |
| **Reads** | `list_open_files`, `list_tabs`, `read_buffer`, `get_selection`, `get_diagnostics`, `document_symbols`, `lsp_definition`, `lsp_references`, `lsp_hover`, `workspace_symbols`, `lsp_implementations`, `lsp_type_definition`, `call_hierarchy`, `type_hierarchy`, `code_actions`, `local_history`, `test_results`, `debug_state`, `spring_beans`, `spring_mappings`, `spring_live`, `git_status`, `todo_scan`, `find_in_files`, `list_commands` |
| **Writes** | `edit_buffer` (undoable str-replace edits), `propose_edit` (the same edit, shown to you to accept or reject first), `save_buffer`, [`rename_symbol`, `apply_code_action`, `format_buffer`](#changes-by-structure) |
| **Actions** | `open_file`, `execute_command`, [`debug_test`, `debug_step`, `evaluate`, `debug_stop`, `breakpoints`](#debugging), [`apply_changes`](#running-apps) |
| **Review** | `list_review_comments`, `add_review_comment`, `reply_to_review_comment`, `resolve_review_comment` |

A chat the ADE runs also gets `start_session`, `send_to_session` and
`list_sessions`, to start and reach its [side sessions](/docs/ade#side-sessions),
and `terminal_read`, which reads the [Terminal pane](/docs/ade#terminal) of
its folder: the tab names and the last lines (at most 400) of the active tab
or a named one, with secrets hidden. It only reads; no tool types into your
terminal. They are tied to that chat by a token in its MCP relay's environment,
so MCP clients you connect yourself never see them.

So an agent can observe live state, make **undoable edits**, and drive the editor
through the same command registry the palette uses. It runs on the JDK's built-in
HTTP server, so there's no new dependency.

Each tool says whether it only reads (`readOnlyHint`), and the ones that change
something say whether the change can be lost (`destructiveHint`): `save_buffer`
writes a file and `execute_command` can run anything, while `edit_buffer` is
undoable and stays in the buffer. An agent can use this to decide what to ask
you before calling a tool.

### Resources

Besides tools, the server offers **resources**, which an agent can list, read
and watch:

| Resource | What it reads |
| --- | --- |
| `file:///…` | The live text of each file open in the window, unsaved changes included |
| `editora://diagnostics` | The language-server diagnostics of every open file, by path (JSON) |
| `editora://reviews` | The open [review threads](/docs/code-review) of the window's repository (JSON) |
| `editora://git/status` | The window's Git status: branch, upstream, ahead/behind, changed files (JSON) |

Only open files are resources: a file that isn't open in Editora can't be read
this way. An agent that watches resources is told when you open or close a file
and when a watched file, the diagnostics or the Git status change. Editora looks
once a second, and only while an agent is listening.

### Protocol versions

The server speaks the current MCP revision, **2026-07-28**, and the earlier
ones from **2024-11-05** to **2025-11-25**. An agent on an older revision starts
with `initialize` and gets the revision it asked for; one on the current
revision asks with `server/discover`. Claude Code finds the right one by itself.

### Editing and saving

`edit_buffer` replaces `old_text` with `new_text` in an open buffer, through the
editor's undo history. Nothing is written to disk until `save_buffer`.

- `old_text` must be the exact text to replace and must occur once in the
  buffer, unless `replace_all` is `true`.
- To replace the buffer's entire text, the agent passes
  `replace_whole_buffer: true` and no `old_text`. An edit with a missing or empty
  `old_text` is rejected, never widened to the whole buffer. A whole-buffer
  replacement is also refused when the buffer changed since the agent last read
  it with `read_buffer`; it reads the buffer again and retries.

### Changes by structure

Three tools change code the way the editor's own commands do, through the
file's language server, instead of an agent editing each place by hand:

- `rename_symbol` renames the symbol at a 1-based `line` and `column` to
  `new_name`, in every file that uses it, as **Rename Symbol** does. A rename
  that moves a file (a Java class, say) moves it too.
- `code_actions` lists the quick fixes and refactorings the server offers at a
  place or for a range, each with an id, its kind and whether it is the
  server's preferred fix; `kinds` narrows them (`quickfix`, `refactor`,
  `source.organizeImports`, …). `apply_code_action` applies one by its id. An
  id lasts 5 minutes; after a change to the file the agent lists them again.
  Actions that open a dialog of their own (jdtls's Generate toString() and its
  kin, the XML binding wizard) are not listed.
- `format_buffer` formats a file, or the lines from `start_line` to
  `end_line`, with the server's formatter and the file's indentation, as
  **Format Document** does. In a window it changes the buffer and saves
  nothing.

Each first works the change out and then makes it, and each takes
`dry_run: true` to only describe it: the files, the edits in each, any file
moved or deleted, and any command the server would also run. While **Ask
before applying an agent's edits** is on, you see the change before it lands.
In a window that is the **Preview Refactoring** list, a row per file with its
edits: untick a file to leave it out, or press Esc to reject the whole change.
A code action that also runs a command on the server has a row for that
command; untick it and the change is rejected, since what the command does
can't be shown. In an ADE chat it is a card in the transcript with each file's
diff, **Accept** and **Reject**; in **Auto** mode a text change is applied
without the card, but a change that moves files still asks. Undo Last
Refactoring (or Undo, for formatting) takes a change back.

In an ADE session's folder, with no IDE window, the change is written to the
files, with a Local History copy of each. A change that moves files, and a code
action that runs a command on the server, need an IDE window there and are
refused with that reason.

### Proposed edits

`propose_edit` takes `edit_buffer`'s arguments and an optional `reason`, and
shows you the edit before it lands: a **Proposed** tab with a diff of the
buffer now and after, the agent's reason, **Reject** and **Accept**. The agent
waits for your answer, up to 4 minutes.

- **Accept** applies the edit as one undoable step. Nothing is saved.
- **Edit** shows the proposed text in an editor instead of the diff, so you can
  change it first (**Show Diff** goes back; the diff keeps showing the agent's
  proposal, and a note says your text is the one Accept applies). The agent is
  told `accepted_with_changes`, with the text as you accepted it.
- **Reject** sends the agent what you typed in the field next to it, if
  anything, so it can try something else. Closing the tab also rejects.
- With no answer in 4 minutes the tab closes and nothing changes; the agent is
  told it timed out. A proposal from Claude Code's IDE connection waits up to
  30 minutes, since Claude Code waits on its side for as long as its prompt is
  up; Edit works there too, and Claude Code writes the text you accepted.
- An agent whose MCP client supports **tasks** (MCP 2025-11-25, or the
  2026-07-28 tasks extension) gets an answer at once, a task, and asks for
  your decision later; such a proposal waits up to 30 minutes, since no
  request is held open meanwhile. If the agent cancels the task, the tab
  closes and nothing changes. A client without tasks waits as above, and
  cancelling its call (`notifications/cancelled`) closes the tab the same way.
- Once you have clicked Accept, the edit is applied and the agent is told so:
  a cancel that arrives after that is refused.
- Closing the window rejects its open proposals, and the agent is told the
  window was closed.
- If you type in the file while the proposal is open, Accept applies nothing
  and the agent is told to read the file again: your typing is never
  overwritten.

Every agent edit is proposed this way unless you turn off **Settings → MCP
Server → Ask before applying an agent's edits** (or run **MCP: Ask Before
Applying Agent Edits** from the palette): `edit_buffer` waits for your answer
too, and a rejection comes back to the agent as an error with your reason. It
is on by default, and the update that made it so turned it on for an existing
install too; turned off, `edit_buffer` applies at once.

![A Proposed: Shelf.java tab: Claude Code proposes this change to Shelf.java because each subtotal should round to cents, a Why not field for a reason sent back with Reject, Edit, Reject and Accept buttons, and a side-by-side diff of the one changed line](/screenshots/docs/mcp-proposed-edit.png "An agent's proposed edit, waiting for Accept or Reject.")

### Commands an agent runs

Before `execute_command` runs a command, Editora asks: *Run "Git: Push" for
Claude Code?*, with the command's id. A command can run programs, change files
and push, so **Don't Run** is the default button.

- **Run** runs it this once; the agent's next command is asked about again.
- **Always Allow** runs it and remembers that command: an agent runs it
  without asking from then on. **MCP: Forget Always-Allowed Agent Commands**
  asks about all of them again.
- **Don't Run**, closing the question, or no answer in 4 minutes runs nothing,
  and the agent gets an error that says so.

To run agent commands without asking, turn off **Settings → MCP Server → Ask
before running an agent's commands** (or run **MCP: Ask Before Running Agent
Commands**).

`save_buffer` waits for the write. Its result is `saved` only when the file is
on disk, and an error when the save was refused, failed, or is still pending.
`execute_command` reports only that a command ran, so an agent that needs to
know a save reached the disk uses `save_buffer` rather than running `file.save`.

`save_buffer` is never asked about, also with **Ask before applying an agent's
edits** on. That setting guards changes to a buffer's text; a save changes no
text, it writes what the buffer already holds: your typing and the edits
already applied. So an agent can save any open buffer that has a file,
including text you have typed and not saved yet. It cannot save an untitled
buffer (that takes Save As in the editor) or a file it may not write (see
[Which files an agent can reach](#which-files-an-agent-can-reach)). It is the
editor's usual save, and [Local History](/docs/local-history),
when on, records it as it records yours.

### Code intelligence and Local History

These read tools answer as the editor would, for a file open in the window:

- `lsp_definition`, `lsp_references` and `lsp_hover` take a 1-based `line` and
  `column` in an open file (the active one when `path` is left out) and ask
  its language server. A place in a library has a URI such as `jdt://` for its
  path.
- `workspace_symbols` finds the project's symbols by part of their name,
  through the active file's language server.
- `lsp_implementations` lists what implements or overrides the symbol at a
  place, and `lsp_type_definition` where its type is declared.
- `call_hierarchy` lists who calls a method (`direction: incoming`, the
  default) or what it calls (`outgoing`), and `type_hierarchy` a type's
  supertypes or subtypes, as the Hierarchy window does. `depth` goes further
  than one level (up to 5); a long answer stops at 50 entries, and an entry
  says how many of its own were left out.
- `spring_beans`, `spring_mappings` and `spring_live` answer from the
  [Spring Boot](/docs/spring-boot#for-agents-spring_beans-spring_mappings-spring_live)
  language server: the project's beans and how they are wired, its request
  mappings, and the running app's live data.
- `local_history` lists an open file's Local History revisions, newest first
  (time, reason, label, size), or returns one revision's text with
  `revision` (0 is the newest).

A file no language server serves, a file that is not open and an encrypted
file are refused with the reason.

Two more read what a window shows, without running anything:

- `test_results` gives the last test run in the Test Results window: whether
  it still runs, its exit code and counts, and each test that did not pass,
  with its message, stack trace (up to 4,000 characters) and file and line.
  `include_passed` lists the passing tests too.
- `debug_state` gives the focused debug session: its state (`SUSPENDED` while
  paused), the call stack, the selected frame, and the variables as far as you
  have expanded them in the Debug window. To let an agent see inside a
  variable, expand it there.

### Debugging

An agent can also run a test under the debugger itself, with the same tools
and answers as the [Editora Agent](/docs/ai):

- `debug_test` runs the test at `line` of the file at `path` (or its whole
  class, with `whole_class`) with the `breakpoints` it names (absolute
  `path:line` pairs, separated by commas), and answers where it stopped: the
  call stack and the paused frame's variables. It waits up to `timeout`
  seconds (180 by default) for a stop or the end.
- `debug_step` moves the paused program on (`continue`, `over`, `into`, `out`)
  and answers where it stops next; `evaluate` evaluates an expression in the
  paused frame; `debug_stop` ends the session.
- `breakpoints` lists (`action: list`), sets or removes (`set`, `remove`,
  with `at` as an absolute `path:line`) line breakpoints. They are your own
  breakpoints: the editor shows them.

In a folder an IDE window has open, the run is that window's: it shows in its
Debug window. In a folder only an [ADE](/docs/ade#the-agent-debugs-a-test)
session works in, the folder's own debugger runs it, for Java (Maven, Gradle),
Python and Node tests. `debug_test`, `debug_step`, `evaluate` and `debug_stop`
are marked as tools that run code, so your agent asks you before them, as it
does before any such tool.

### Running apps

`apply_changes` makes what runs from the project run the agent's edits, so it
does not test old code, kill a process or start a second copy:

- A Java program under the [ADE](/docs/ade)'s debugger loads the Java files
  that changed, as your **Hot code replace** setting says.
- An app started from the ADE's Run pane or by an IDE window's Run, whose
  source files changed since it started, is restarted the same way. The answer
  comes once it listens on its ports again, or, when it ends instead, with its
  exit code and the end of its output. A server that reloads itself is left
  alone, and so is an app Editora did not start: the answer names it.

When several apps are behind, the agent names one with `app` (its name or
process id). `force` restarts an app although no source changed, for a changed
`.env` or dependency. `timeout` is how many seconds it waits (60 by default, at
most 600). It is marked as a tool that runs code, so your agent asks you before
it.

### Review comments

An agent can take part in [code review](/docs/code-review) on any file of a Git
repository, with nothing for you to open first (see
[Which files an agent can reach](#which-files-an-agent-can-reach)):

- `list_review_comments` lists the threads (of one file, with `path`; of the
  repository at `root`, see below), each
  with its lines where they are now, its state, and its comments.
- `add_review_comment` starts a thread on lines of a file, with an optional
  `suggestion`, and for a finding a `severity` (`blocker`, `important`,
  `minor`, `nit`) and a `category`. It shows after those lines in the editor,
  like any review comment, marked as the agent's.
- `reply_to_review_comment` answers a thread.
- `resolve_review_comment` resolves an open thread, with a note saying what
  was done; the note is kept, naming the agent.

A finding you dismissed on some lines is not added there again:
`add_review_comment` refuses it and gives the agent your reason.

These tools change no file: they write only the review threads. A comment goes
only on a file the agent may open (see below), and the file is open in a window
before the comment is written, so you see it. None reaches GitHub.

### Prompts

The server also offers **prompts**, which Claude Code shows as slash commands
(`/mcp__editora__<name>`). Each is written from what the window has at that
moment:

| Prompt | What it asks the agent |
| --- | --- |
| `review_changes` | Review the repository's uncommitted changes (the changed files are listed; the agent reads the diff with `git`) and record each finding with `add_review_comment`. Optional `focus`, e.g. `security`, and `root`: the repository to review. |
| `fix_open_comments` | Do what each open review comment asks and resolve it with a note, or reply when it disagrees. Optional `path`: one file's comments; `root`: the repository's. |
| `explain_selection` | Explain the code selected in the editor, or the caret's line. |

### Which files an agent can reach

A tool that names a file acts in the window it is about: the window that shows
the file, else the window whose project folder holds it. So an agent reaches
every window's files, whichever window started the server or has the focus, and
`list_open_files` lists the open files of every window. A tool that names no
file acts on the window the MCP server belongs to (the first one that turned it
on): `find_in_files` and `todo_scan` search that window's project, together
with the unsaved text of its open buffers, and `todo_scan` gives each marker's
file, line and column. An ADE session's agent can pass `added_by_session` to
`todo_scan` for only the TODO, FIXME, XXX, HACK and NOTE comments and skipped
tests its own changes added, as the session's **Left behind** step lists them.
It can also call `coverage_of_changes` for the lines its change added that the
folder's coverage report says no test ran, as the Run pane's
[Untested changes](/docs/ade#untested-changes) lists them, with the report's age
and each file changed since marked stale; with no report, it says which command
would write one. `get_selection` is the exception: it reads the window you
were in last, where you selected the text.

An agent working in another checkout or worktree names it with **`root`**, the
absolute path of the repository (or a folder in it): `git_status`,
`find_in_files`, `todo_scan`, `list_review_comments` and the `review_changes` and
`fix_open_comments` prompts then answer for that repository, from the window
whose project holds it, whichever window started the server. When no window has
it, its repository opens as a project in a window of its own, as for
`open_file` below. A `root` that cannot be reached (in no Git repository, say) is
refused, never answered with another repository's status. Without `root`, these
answer for the server's window, as before; the `git-status` and `reviews`
resources always do.

Editora does not guess the repository from what the agent opened last: one
server serves every connected client, so a CLI session reviewing one worktree
and a desktop session in another would steer each other's answers. Nothing of an [encrypted file](/docs/encrypted-files)
reaches an agent: `read_buffer` refuses it, `find_in_files` and `todo_scan`
leave it out, and `get_selection` gives no selected text in it.

`open_file` selects a file where it is already open, or opens it in the window
whose **project folder** holds it. When no window has it, a file of a **Git
repository** opens all the same, with no step of yours: the repository becomes a
project in a window of its own, as **Open Folder** would make it, and the window
comes forward so you see what the agent opened. `add_review_comment` does the
same for a file no window has, before it writes the comment. Reviewing a branch
checked out in another worktree just works. With Projects turned off, the file
opens in the server's window instead.

A **linked Git worktree**, or a repository in the system's temporary folder, is
opened without being added to your Projects list, since agents make and remove
those as they work. Its window does not come back at the next launch. Open it
yourself with **Open Folder** to keep it in the list.

Opening a repository this way trusts nothing: its language servers, build and
run configurations wait for your trust as for any folder you open. `open_file`
refuses a file in **no Git repository and no open project** (such as a file
in your home folder), a file of a repository that holds your home folder (a
dotfiles repository), version-control metadata such as `.git/`, and Editora's
[config folder](/docs/configuration). A link counts where it leads. A refused
request tells the agent that you have to open the file yourself.

Files you open yourself, wherever they are, can be read and edited by the
agent like any other open buffer, with one exception: `edit_buffer` and
`save_buffer` refuse a buffer whose file is in Editora's
[config folder](/docs/configuration), in version-control metadata such as
`.git/`, or in a project's own `.editora/` folder. Settings, keymaps, plugins
and Git hooks can make the editor or Git run commands, and a project's
`.editora/` holds its language-server commands, shared run configurations and
reviews, which Editora runs at your next Restart or Run; so none of them is
written on an agent's behalf, a link to them included. An agent can still read
them, and `propose_edit` refuses them too. The
[AI Agent](/docs/ai#ai-agent) has the same limit.

### Plugins and trust

Turning plugins on and installing them are your decisions, never an agent's,
and so is trusting a folder. `execute_command` refuses every command whose id
mentions trust (such as `workspace.trustFolder` and
`lsp.trustProjectSettings`) and leaves them out of `list_commands`.
`execute_command` refuses **View: Toggle Plugins** (`view.togglePlugins`) and
every **Plugins:** command: browsing and installing (`plugins.browse`,
`plugins.installFromDisk`), the signed-registry requirement
(`plugins.toggleRequireSignature`) and the registry address
(`plugins.setRegistryUrl`). They are left out of `list_commands`, and a refused
request tells the agent to ask you to run it. Removing a plugin is done only from
Settings → Plugins, and `edit_buffer` and `save_buffer` refuse files in the
plugins folder and `plugins.json`, which are in the config folder.

`execute_command` also refuses the commands that decide what an agent may do
without asking: the MCP approval switches (`mcp.toggleEditApproval`,
`mcp.toggleCommandApproval`), turning MCP or the Claude Code connection on or
off, giving the AI Agent Editora's tools, and the safety nets an edit relies
on: read-only mode, Local History, crash recovery, admin save, remote
execution and remote images. They are left out of `list_commands` too.

An agent can still run the commands an enabled plugin adds.

### Argument checks

Every tool validates its arguments before doing anything:

- An argument the tool doesn't define is rejected, with the accepted names in the
  error, so a misspelled argument can't be silently ignored.
- A `path` must be absolute. An empty or relative path is rejected. Tools that
  take an optional `path` use the active buffer when it is left out.

## Enabling and connecting

1. Turn it on in **Settings → MCP Server** (or run **View: Toggle MCP Server**,
   `view.toggleMcp`), and accept the security notice.
2. Click **Copy Connect Command** on the Settings page, click the status-bar
   **MCP** indicator, or run **MCP: Copy Connect Command** (`mcp.copyEndpoint`).
   It copies a line like this one, with your install's launcher:

   ```bash
   claude mcp add --scope user editora -- editora mcp
   ```

   Paste it in a terminal once. Claude Code then starts
   [`editora mcp`](/docs/cli#connecting-an-agent-over-mcp), which relays to the
   running editor and finds it again after a restart or a new token, so there
   is nothing to set up again. With `--scope user` it works in every folder you
   run Claude Code in.
3. The page's **Server** row shows **Running at** the endpoint URL, or **Off**.
   The endpoint is also written to `mcp-endpoint.json` in your
   [config folder](/docs/configuration) for discovery.

If Claude Code starts before Editora, or the server is off, it still sees the
tools, and each call answers that Editora has to be started with its MCP server
on.

### The Claude Code plugin

Instead of `claude mcp add`, you can install Editora's Claude Code plugin. It sets
up `editora mcp` for you and adds two skills: one for reviewing a change and leaving
the findings as [review comments](/docs/code-review), one for editing the files you
have open without losing unsaved changes. From the root of an Editora checkout:

```bash
claude plugin marketplace add ./integrations/claude-code
claude plugin install editora@editora
```

If `editora` is not on your `PATH`, add `--config editora_bin=` and the launcher
**Copy Connect Command** shows. The skills pre-approve only Editora's read-only
tools: Claude Code still asks before one that changes something.

The plugin reaches the Editora that uses the usual config folder. To reach one
started with `--dev`, start Claude Code with `EDITORA_DEV=1` set; for one started
with another config folder, set `EDITORA_CONFIG_DIR` to that folder (as you may
already do for Editora). The plugin's server and hooks both pass them on.

The plugin's hooks tell Editora when Claude Code is about to change a file and
when its turn ends, so **Agent: Review Changes** shows each turn. A turn you
interrupt ends when you send the next prompt; a subagent finishing does not end
the turn.

### Connecting over HTTP

For an agent that connects to a URL instead of starting a program, **Copy HTTP
Command** (**MCP: Copy HTTP Command**, `mcp.copyHttpEndpoint`) copies a
`claude mcp add --transport http` command with the endpoint URL and token. That
command is valid only until the server stops or gets a new token: copy it again
after a restart.

![Settings on the MCP Server page: the Enable MCP server switch on, and the Server row reading Running at an http://127.0.0.1 endpoint with Copy Endpoint Command and New Token buttons](/screenshots/docs/settings-mcp.png "Settings → MCP Server while the server runs, with the button that copies the connect command.")

## Claude Desktop

Claude Desktop can use the same tools through the **Editora** extension in
[`integrations/claude-desktop`](https://github.com/adriandeleon/Editora/tree/master/integrations/claude-desktop).
Open its `editora.mcpb` with Claude Desktop, and when it asks for the
**Editora command**, keep `editora` or give the full path **Copy Connect
Command** shows. Editora must be running, with the MCP server switched on. For
an Editora started with `--dev`, turn on the extension's **Development
instance** setting; for one started with another config folder, give that
folder as its **Config folder**.

## Claude Code's IDE connection (experimental)

Claude Code can also connect to an editor the way its VS Code and JetBrains
plugins do. **Settings → MCP Server → Let Claude Code connect as to an IDE**
(or **Claude Code: Toggle IDE Connection**) turns this on for each window,
together with the MCP server switch:

- The window writes a lock file in `~/.claude/ide` (`$CLAUDE_CONFIG_DIR/ide`
  when that is set). The file names the window's project folder and holds a
  random token, and only you can read it. Closing the window or turning the
  setting off removes the file.
- In Claude Code, run `/ide` and pick Editora. A `claude` started in one of
  Editora's terminals connects to that terminal's window by itself.
- When Claude Code asks your permission for an edit, the change opens in
  Editora as a **Proposed** diff tab. **Accept** lets Claude Code write the
  change, and your open file shows it; **Reject** turns it down. A file Claude
  Code is creating shows as new. If you answer in Claude Code instead, the tab
  closes. In auto mode Claude Code does not ask, so no diff opens.
- What you select is sent to Claude Code as you select it, so it knows what
  "this" means. **Claude Code: Send Selection** sends the selected lines as an
  @-mention. Claude Code can also ask for the open files, the diagnostics (with
  their ranges) and the dirty state, and it can open and save files.

Anthropic does not document this connection. Editora follows the plugins'
behavior as others have described it, so a Claude Code update can break it.
The MCP server and `editora mcp` remain the supported route.

## Security

The server binds to loopback only (never the network), requires the bearer
token, stays off until you enable it, and shows a security notice first.
`open_file` opens only files of open projects and Git repositories, never one
of your home folder's own files, and the write tools refuse the config folder
and version-control metadata (see
[Which files an agent can reach](#which-files-an-agent-can-reach)). Even so,
`execute_command` can run almost any command (not the plugin or trust ones;
see [Plugins and trust](#plugins-and-trust)), so each one is asked about first
unless you turn that off (see [Commands an agent runs](#commands-an-agent-runs)),
and agent edits are shown to you first. Only connect agents you trust.
No MCP tool can read the text of an open
[encrypted file](/docs/encrypted-files#what-editora-keeps-out-of-an-encrypted-file). Simple
UI mode turns it off.

`mcp-endpoint.json` holds the endpoint URL **and the bearer token**. Where the
filesystem supports POSIX permissions (so not on Windows), Editora restricts the
file to your user account. It deletes the file when the server stops and leaves
it out of Export Configuration. The token is the only thing that stops another
program on your computer from driving the editor, so any program that can read
that file can connect. The port and token are new each time the server starts.
`editora mcp` reads them from the file for every message, so an agent set up
with the connect command keeps working; one set up with the HTTP command needs
it again. The connect command itself holds no token.

**New Token** on Settings → MCP Server replaces the token while the server keeps
running on the same port, and rewrites `mcp-endpoint.json`. Every agent set up
with the HTTP command is refused from then on, and its open notification streams
are closed; give it the new command. Agents connected through `editora mcp` pick
up the new token by themselves: the old token keeps working until the file holds
the new one.

`editora mcp` sends the token only to a plain `http://` address on this
computer's loopback interface; it ignores an endpoint file that names any other.

A request sent by a web page (one whose `Origin` is not this computer) is
refused, even with the token, so a site open in your browser can't reach the
editor.

Commands: `view.toggleMcp`, `mcp.copyEndpoint`, `mcp.copyHttpEndpoint`.
