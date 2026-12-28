---
title: AI assistance
description: One-shot AI actions and an embedded coding agent, using the Anthropic API, a local OpenAI-compatible model, the Editora Agent's provider, Codex or the Claude Code CLI. Off by default.
category: Integrations
order: 1
beta: true
---

Editora has optional AI, **off by default** and yours to configure. It
comes in two parts: quick one-shot actions, and a full embedded agent.
To run several agent chats side by side, each in a worktree of its own, there
is also the [ADE](/docs/ade), a window built around agent sessions (alpha).

## Turning it on

1. Turn on **Enable AI** in **Settings → AI** (or `view.toggleAiEnabled`). This
   master switch gates everything on this page: while it is off, every AI
   feature is disabled whatever its own setting says.
2. Turn on the part you want: **AI Actions** (`view.toggleAi`), the **AI
   Agent** (`view.toggleAgent`), or both.
3. For AI Actions, choose a [provider](#providers), give it a key or an
   endpoint, and press **Test connection** on the AI Actions page (or run
   **AI: Test Connection**, `ai.testConnection`). For the agent, install an ACP
   agent and check its command under Settings → AI Agent.
4. Inline completion has its own switch under AI Actions
   (`view.toggleAiCompletion`) and stays off until you turn it on.

### The AI menu

While the master switch is on, the menu bar has an **AI** menu, between Tools
and Window; turn AI off and the menu goes away. It gathers what is otherwise
spread over the palette and the right-click menus. The rows you use every day
are at the top level; the rest is one level down:

- the **AI Agent**: open it, start a session, go to the chat, add the
  selection to the prompt, ask it to fix the problem at the caret, stop it;
  **Chats** holds resuming a session, the chats list, the next and previous
  chat, chats in a worktree, copying the last answer, showing every step and
  the agent layout;
- the **AI Actions** on the code at the caret (Explain, Review, Fix, Explain
  Error, Suggest Name), with **Edit with AI** for the ones that change it
  (Rewrite, Simplify, Convert, Add Types, Add Docs, Generate Tests) and
  **Generate with AI** for the ones that write something elsewhere: a commit
  message, a pull request description, a regex, a shell command;
- **Review with Agent** (Review Changes, Since Last Review, Uncommitted,
  Branch, and Send Review Comments to Agent), **Agent Changes in File**, and
  **Revert Turn**, for what an agent changed;
- AI's master switch, and three submenus of settings, each with its part's
  switch on top: the agent's, the AI Actions' provider (with inline
  completion), and the **MCP server** and Claude Code connection outside
  agents use.

A row whose part is off is grayed, and its tooltip names the switch that
turns it on.

![Settings on the AI page: the Enable AI master switch turned on, with its description, and the AI Agent and AI Actions pages listed under AI in the sidebar](/screenshots/docs/settings-ai.png "Settings → AI: the master switch for every AI feature.")

## AI actions

These call the model directly (streamed), enabled under **Settings → AI
Actions**:

| Action | Command |
| --- | --- |
| Generate a commit message from the staged diff | `ai.generateCommitMessage` |
| Explain the selection (into a new Markdown buffer) | `ai.explainSelection` |
| Rewrite the selection per an instruction (undoable) | `ai.rewriteSelection` |
| Fix the selection, or the problem under the caret, from the language server's diagnostics (undoable) | `ai.fixSelection` |
| Simplify the selection without changing what it does (undoable) | `ai.simplifySelection` |
| Add type annotations, type hints or null annotations (undoable) | `ai.addTypes` |
| Convert the selection: functional style, plain loops, async/await, JSON, YAML, or a target you type (undoable) | `ai.convertSelection` |
| Write the selection's doc comment and insert it (undoable) | `ai.addDocs` |
| Write unit tests for the selection into a new tab | `ai.generateTests` |
| Review the selection for bugs (into a new Markdown buffer) | `ai.reviewSelection` |
| Explain the problem under the caret, or a selected error or stack trace | `ai.explainError` |
| Suggest names for the symbol under the caret, then rename it | `ai.suggestName` |
| Write a regular expression from a description, into the Find bar | `ai.regexFromDescription` |
| Write a shell command from a description, at the terminal's prompt | `ai.shellCommandFromDescription` |
| Write a pull request's description from the branch's diff | `ai.generatePrDescription` |
| Stop the running generation | `ai.cancel` |
| Test the provider connection | `ai.testConnection` |

**Rewrite Selection** and **Generate Commit Message** put the model's text into
your work, so they apply a reply only when it is **complete**. A reply that was
cut off at the model's output limit, ended because the connection closed, came
back empty, or was declined is discarded, and the status bar says which. A
rewrite is also discarded if the selected text changed while the reply was
being generated. Explain
writes to a buffer of its own, so a partial explanation is kept and marked as
incomplete.

Rewrite refuses a selection longer than 120,000 characters instead of sending
part of it, because the reply replaces the whole selection. Fix, Simplify, Add
Types and Convert are Rewrite with a built-in instruction, so the same rules
apply to them.

The floating bar over a selection has **Explain** and **Rewrite**, and a
**More** menu with the rest. The editor's right-click **AI Actions** submenu
lists them all. Actions that change the text are left out of a read-only
buffer.

- **Fix** with no selection takes the lines of the problem under the caret. It
  tells the model the language server's messages for those lines; without a
  server it asks the model to find the bugs itself. It is also the last row of
  the quick fixes (**Alt+Enter**, or the lightbulb) on a line with a problem,
  and the lightbulb shows on such a line even when the server has no fix of its
  own. Hovering a problem shows **Fix with AI** and **Explain** links under its
  message; the tooltip stays while the pointer moves onto it.
- **Add Docs** writes the doc comment the language uses (Javadoc, JSDoc, KDoc,
  `///` and so on) and inserts it above the selection's first line, at its
  indentation. In Python the docstring goes inside the definition, under its
  first line.
- **Generate Tests** opens a new, unsaved tab named like the test file
  (`FooTest.java`, `test_foo.py`, `foo.test.ts`, `foo_test.go`). Save it where
  your tests live.
- **Suggest Name** offers five names in a picker. The one you pick goes into
  the language server's **Rename** prompt, so every use changes. Where no server
  can rename, the name is copied to the clipboard instead.
- **Regex from Description** (also the AI button at the end of the Find bar's
  options) puts the pattern in the Find bar with regular expressions on. A pattern that does not compile is copied to the clipboard
  instead, and the status bar says so.
- **Shell Command from Description** (also the AI button beside the
  terminal's **+**, and the terminal's right-click menu) types the command at
  the terminal's prompt but does not run it; check it and press **Enter**. If no terminal is
  ready, it opens one and puts the command on the clipboard.
- **Write Pull Request Description** opens **Create Pull Request** with the
  description being written. In that form, **Write with AI** under
  *Description* does the same at any time. It replaces what the description box
  holds.

The top of the **AI Actions** page has a status pill that shows whether the
provider answers: a green *Connected*, or a red *Not working* with the reason.
Opening Settings sends no request. Editora checks only while the AI Actions
page is shown, with one tiny request, and shows a result from the last three
minutes again instead of asking twice. **Test connection** beside the pill
always checks again. While **Enable AI** or **AI Actions** is off, the pill is
grey and names the switch that is off, the page's rows are greyed, and a note
says which switch to turn on.

There's also **inline completion**: after a typing pause, a muted one-line ghost
suggestion appears at the caret, and **Tab** accepts it. It uses its own fast
model (default `claude-haiku-4-5`), separate from the action model (default
`claude-opus-4-8`).

## AI Agent

The **AI Agent** is a chat with an embedded coding agent over the
[Agent Client Protocol](https://agentclientprotocol.com) (ACP). The default is
Claude Code's `claude-agent-acp` adapter, but any ACP agent works
(Settings → AI Agent). The agent is a **user-installed external tool, never
bundled**. Each client has a card with its command and a line saying whether
it is there, for example *claude-agent-acp: found (/usr/local/bin/claude-agent-acp)*
or *gemini: not found*; the card of the client in use is marked **In use**.

Pick a client in the **Active agent client** list. Eight are external tools
with cards of their own, where the command field replaces the default command;
the ninth, the [Editora Agent](#editora-agent), is built in.

| Client | Default command |
| --- | --- |
| Claude Code | `claude-agent-acp` (the ACP adapter: `npm install -g @agentclientprotocol/claude-agent-acp`) |
| Claude Code CLI (your Claude plan) | `claude`, the official program itself: see [Claude Code CLI](#claude-code-cli) |
| Gemini CLI | `gemini --acp` |
| GitHub Copilot CLI | `copilot --acp` |
| Codex CLI | `codex-acp` (the ACP adapter: `npm install -g @agentclientprotocol/codex-acp @openai/codex`, then `codex login`) |
| Qwen Code | `qwen --acp` |
| OpenCode | `opencode acp` |
| LM Studio / Bionic (OpenCode) | `opencode acp`, pointed at the model and local API endpoint set for LM Studio / Bionic on the AI Actions page |
| Editora Agent | none: it runs inside Editora |

Claude Code's adapter was renamed, and Editora runs only the new command,
`claude-agent-acp`. The old one, `claude-code-acp`, gets no updates and no
longer runs in its place: if a chat says it could not start Claude Code's
adapter, install the package above.

- While the [MCP server](/docs/mcp) is on, each new session also gets
  **Editora's own tools**: your open files, edits you can undo or approve,
  diagnostics, search, definitions and references, review comments, test
  results and debug state. The agent starts Editora's `editora mcp` for them,
  and asks you before each action as for its other tools. **Settings → AI
  Agent → Give the agent Editora's tools** turns this off; it applies to the
  next session. [ADE](/docs/ade) chats get them too, with no IDE window open.
- Its file reads see your open buffers' **unsaved** text.
- Its edits to open files apply as **undoable buffer edits** that you review and
  save.
- A write to a file that is **not open** goes to disk. The file's previous text
  is saved to [local file history](/docs/local-history) first
  (a row named *Before agent write*), and the write is refused if that copy
  cannot be made. With Local History off, the write goes ahead without a copy.
  The file keeps its encoding, byte-order mark and line endings.
- It **cannot replace text it has not seen**. A write is refused when the file
  or buffer changed since the agent last read it, including text you typed in
  the meantime; the agent is told to read the file again.
- An action that needs permission is asked in the transcript, as an amber
  card: what the agent wants to do and, for a change to a file, its first lines
  (**Show the whole change** shows the rest). Pick how long the answer lasts:
  **Allow once**, **Allow for this session** (until the agent session ends;
  other chats still ask) or **Always allow in this project**. A line on the
  card says what a remembered answer covers: for a command, the program and its
  subcommand (*commands starting with “git status”*, never `git push`); for a
  change, changes to files in this project. A command that runs a shell or an
  interpreter, or that chains, pipes, redirects or substitutes, is remembered
  for that exact text and only for the session. A change outside the project or
  into Editora's own settings is asked about every time. Reject, or **Esc**,
  denies this once; a deny is never remembered unless you pick the agent's own
  "never" answer.
- Tab reaches the card's answers; **↑** and **↓** move between them, **Enter**
  answers and **Esc** denies. From anywhere, **Agent: Allow**
  (`agent.permission.allow`), **Agent: Allow for This Session**
  (`agent.permission.allowAlways`) and **Agent: Reject**
  (`agent.permission.reject`) answer it; "Always" is only ever picked on the
  card. The card never takes the keyboard focus, so what you are typing in the
  editor stays there, and for a moment after it appears clicks, keys and
  commands do not answer it. A request still open when the turn ends closes
  unanswered. The status bar says when one waits.
- **Settings → AI Agent → Always-allowed requests** lists every "Always allow
  in this project" answer with its project; **Remove** (or the row's right-click menu) takes one
  back, and the agent asks again.
- In a project folder you have not trusted, the first prompt asks you to
  trust the folder first, as language servers and builds do: an agent may load
  the folder's own settings when it starts (Claude Code runs the hooks in its
  `.claude/settings.json`). Nothing starts if you decline.
- It works in the project open in its own window: that folder is where it
  runs, and its file reads and writes are confined to it. Without a project,
  the folder is that of the active file. With neither, the agent gets a new,
  empty folder of its own, which only you can open and which is deleted when
  the session ends; it never starts in your home folder. It can never
  touch Editora's own configuration, or version-control metadata such as
  `.git/`, and it can read but not write the project's own `.editora/` folder
  (its language-server commands, shared run configurations and reviews).
- When the window's project changes (for example, Projects are turned off),
  the session ends and the panel says so. The next prompt starts a new session
  in the new folder, asking first if that folder is not trusted.
- In a [large file that has no undo](/docs/undo-history#files-without-undo), an
  agent edit is preceded by a Local History copy, or refused when none can be
  taken.
- Replies appear as they stream. Remote images in a reply are not loaded; the
  alt text and URL are shown instead.
- Each prompt starts a turn, marked **You**, with the file and line the editor
  sent along with it underneath.
- Each tool call the agent makes is a one-line card: an icon for its kind
  (read, search, edit, run, fetch), its title, and its status, which changes
  as it runs, ending with ✓ or ✗ and how long it took. Click the card, or
  press Enter or Space on it, to open it: it lists the files the call touched,
  each a link to the file at its line, and what the call returned. A call that
  failed opens by itself. A call still running when the turn ends is marked
  stopped.
- What the agent thinks before it answers (models that send their reasoning,
  such as DeepSeek's reasoner) is one closed line, *Thinking…* while it comes
  and *Thought for 4 s* after. Open it to read it.
- The transcript follows the newest text as it comes. Only scrolling up
  yourself (the wheel, the scroll bar or Page Up) stops that: it then stays
  where you are reading, and **Jump to latest**, scrolling back to the end, or
  sending a prompt follows the end again.
- A call that changes files shows the change: its card's head says how many
  lines it added and removed and, for the Editora Agent, the errors and
  warnings the language server then reports in those files (*No problems*,
  *2 errors*). Open the card to see each file's first changed lines.
- A turn that changed files ends with a bar: how many files, the lines added
  and removed, a link to each file, **Review** (the files before the turn
  against now, in one diff tab) and **Undo** (puts them back, after asking).
- Over the prompt, chips show what goes with it. The first names the file and
  line (or the selected lines) the editor sends as context; its × keeps the
  context out of the next prompt only. **@ Add context**, or typing `@`, opens
  a list to attach more: the selection, the problems in the active file or in
  all open files, the Git changes against `HEAD`, and project files and
  symbols from the [project index](/docs/code-navigation#go-to-symbol-in-project). Up and Down move in the list,
  Enter or Tab attaches, Esc closes it. A file or a symbol is sent as a link
  the agent reads; the selection, problems and Git changes are sent as text.
- **📎 Attach files** adds files from anywhere on disk to the prompt; you can
  also drop files on the panel, or paste them (or a screenshot) into the
  prompt. A picture shows as a thumbnail over the prompt (click it to see it
  whole, × takes it off); any other file as a chip. A text file goes with the prompt as its text
  (up to 256 KB); an image (PNG, JPEG, GIF, WebP, up to 5 MB) goes as a picture
  to an agent that reads images, such as Claude Code. A file that is too
  large, not text, or an image for an agent that does not read images (the
  Editora Agent's DeepSeek models do not) is not sent, and the transcript
  says so. A pasted screenshot is saved to a private temporary file, deleted
  when Editora exits.
- Typing `/` at the start of the prompt lists commands: `/new`, `/model`,
  `/mode`, `/agent`, `/history`, `/review`, `/undo`, `/copy`, and the commands
  the agent offers (an agent's own command is typed out for you to send).
- Up at the start of the prompt brings back the prompts you sent in this chat
  (a reopened chat's too); Down at its end goes forward again, back to what you
  were writing.
- Stop a turn (Esc, **Stop** or **Agent: Stop**) and its prompt comes back to
  the composer, with what was attached, so you can change it and send it again.
  It does not replace something you have started writing. A prompt that could
  not be sent (the folder is not trusted, or the agent is off) comes back the
  same way.
- The prompt follows your keymap's editing keys, as other prompts do: with the
  Emacs keymap, C-a, C-e, C-f, C-b, M-f, M-b, C-d, C-k, M-d, C-y and the rest.
  C-n and C-p move in the @ and / list and walk the prompts you sent, as Down
  and Up do; C-g closes the list; C-y pastes files or a picture as Ctrl+V does.
- A prompt sent while a turn runs waits as a **Next:** chip and is sent when
  the turn ends; its × drops it. Send more and each waits with a chip of its
  own: they go one turn at a time, in the order you sent them.
- Backspace in an empty prompt takes the last attached chip off. Tab reaches
  every button of the composer (the chips' ×, **@ Add context**, **📎 Attach
  files**) and, in the transcript, a reply's **Copy** and a code block's
  **Insert** and **New Tab**, which show while the keyboard is on them.
- In a narrow dock the model and what the session used move to a row of their
  own under the buttons.
- The header shows the session's title (its first prompt). Under the prompt
  are the mode, the model, what the session has used and cost, and a bar of
  how full the model's context window is (amber past 70%, red past 90%).
- A code block in a reply has **Insert** (puts the code at the caret of the
  active editor, replacing the selection, as one undoable edit) and **New
  Tab** (opens it in a new unsaved tab, highlighted for its language) beside
  its Copy button.
- While a turn runs, the status bar says what the agent is doing (*Agent:
  Read Foo.java*); it turns amber while the agent waits for your answer.
  Click it to show the panel.
- The agent can be asked from where the problem is: **Fix with AI Agent** on a
  row of the Problems window, **Agent: Fix Problem at Caret**
  (`agent.fixProblemAtCaret`) in the editor, and **Ask AI Agent About This
  Failure** on a failed test in Test Results (it sends the failure and the
  stack trace). The panel opens, and the prompt is sent, or waits for the
  turn that runs. A review comment's **Fix with Agent** waits the same way.
- With nothing in it yet, the panel offers ways to start for the active file
  and the project (explain the file, fix its problems, review your uncommitted
  changes). When the Editora Agent has no API key, it offers **Set Up**
  instead, which opens its Settings page.
- A turn that fails ends with the error and **Retry**, which sends the same
  prompt and attachments again.
- Point at a prompt or a reply (or Tab to it) to show the row under it: when it
  was sent (point at the time for the full date), **Copy**, and **Edit in the
  prompt box** on a prompt (puts its text in the prompt, after what you have
  written, to change and send again) or **Open in a new tab** on a reply (its
  Markdown in a new unsaved tab). A message sent today shows the time only; an
  older one shows the date too, and a chat its agent played again shows no
  times. You can also right-click a reply or a prompt and choose **Copy**. A
  reply is copied as Markdown. **Agent: Copy Last Answer**
  (`agent.copyLastAnswer`) copies the latest reply from the keyboard.
- The transcript is bounded: one entry holds up to 200,000 characters (a longer
  tool result keeps its start and says how much was cut), and the whole
  transcript up to 1,000,000 characters or 2,000 entries, the oldest going
  first.

### Claude Code CLI

**Claude Code CLI (your Claude plan)** drives the official `claude` program
directly, with no adapter to install. Chats use the Claude plan `claude` is
signed in to (Pro, Max or a Team or Enterprise seat), the way Claude Code does
in a terminal.

- Install Claude Code from [claude.com/claude-code](https://claude.com/claude-code)
  and sign in once in a terminal with `claude auth login`. Editora never reads
  Claude Code's credentials; it starts `claude` and lets it sign in by itself.
- So that a chat is billed to your plan, Editora starts `claude` without any
  `ANTHROPIC_` environment variable (an API key, a token or another endpoint
  you may have set for other tools).
- A blank command finds `claude` on the `PATH` and where its installers put it
  (`~/.local/bin`, `~/.claude/local`, Homebrew, npm's global folder, on
  Windows `claude.exe` or npm's `claude.cmd`), so an Editora started from the
  Dock or the Start menu finds it too. Set the card's command to a path to use
  another one; words after the program are passed to it.
- If `claude` is missing or not signed in, the chat says so and what to do.
  [Doctor](/docs/doctor)'s agent row finds `claude` the same way and says
  whether it is signed in.
- Images you attach to a message (PNG, JPEG, GIF or WebP) are sent to Claude
  Code as images; another kind of image is named by its path.
- Claude Code runs its own tools (reading and editing files, running commands,
  searching) and Editora's tools as an MCP server, as above. While it has
  Editora's tools, a few lines added to its system prompt ask it to prefer
  them where they do better than its own: diagnostics after an edit,
  definitions and references rather than searching the text, the last test
  run, local history. It may still use its own. **Settings → AI Agent → Ask
  the agent to prefer Editora's tools** turns this off; other agents are not
  asked. The **Mode** list
  is Claude Code's: **Ask** asks before each change and command, **Edit**
  changes files without asking but asks before commands, **Plan** only looks;
  approving a plan switches to Ask. **Auto** is Claude Code Desktop's Auto
  mode: Claude Code makes the permission decisions itself, checking each
  action for risk. Where your plan or the chosen model has no Auto, Claude
  Code stays in or falls back to another mode and the Mode list shows the one
  it runs in. The **Model** list is the one Claude Code offers your plan.
- Each permission Claude Code asks for is the usual permission card, with the
  diff of an edit and its scope menu; nothing is written into your Claude Code
  settings. Where the card has no scope menu, **Allow for this chat** keeps
  Claude Code's own rule for this chat only, and the button names the rules it
  keeps (for example **Allow for this chat: Bash(git log:\*)**); only rules
  that allow a tool are kept, never an added folder or a change of mode.
- Claude Code writes files itself rather than through Editora's buffers. Before
  it changes a file, in any mode, Editora keeps a copy in
  [local file history](/docs/local-history) and adds the file to the turn's
  changes, so [Review](#reviewing-what-an-agent-changed) and Revert see it. The
  change is refused if that copy cannot be made, if the file's buffer has
  unsaved changes (save or revert them first), or if the file is Editora's
  configuration, version-control metadata or a project's `.editora` folder.
  A command Claude Code runs can still change files without a copy. When
  Claude Code has changed a file that is open with no unsaved changes, its tab
  shows the new text right away.
- **Stop** interrupts Claude Code; one that does not stop within a few seconds is
  ended, and the next message picks the chat up again. Reopening a chat from
  **Chats** resumes Claude Code's own session and shows the chat as it was.
  Editora keeps what each chat showed (your prompts, with attachments named
  but not copied, the answers and the tool cards) in your configuration
  folder, readable only by you; the newest 40 chats are kept, and **Delete…**
  removes a chat's copy.

### Editora Agent

The **Editora Agent** is Editora's own agent. It runs inside the editor, with
nothing to install, and talks to a model provider you choose on its card in
**Settings → AI Agent**, with its own key and model, separate from AI Actions.
Each provider keeps its own key, so switching provider never sends one
provider's key to another:

| Provider | Endpoint | Key |
| --- | --- | --- |
| DeepSeek (the default) | `https://api.deepseek.com/chat/completions` | needed |
| OpenRouter | `https://openrouter.ai/api/v1/chat/completions` | needed |
| LM Studio / Bionic | `http://127.0.0.1:1234/v1/chat/completions` | optional |
| Custom | any OpenAI-compatible chat-completions URL; a server URL or a `/v1` base is completed | optional |

- Each prompt carries a short description of what you are looking at: the
  active file, the caret line and the method or class around it, the
  selection, the open files, and where a paused debugger stopped. So "what does
  this do?" works without pasting code. **Include editor context in prompts**
  turns that off too.
- **It looks around the project the way you would in the editor:** a file's
  **outline**, one symbol's source (**read_symbol**), **definition**,
  **references** and **hover** from the language server, **workspace
  symbols**, and for the rest **read_file**, **search**, **list_files**,
  **diagnostics** and **git status**. Each call is a row in the panel.
- **It changes code** with **edit_file** (exact text, replaced once unless it
  asks for every occurrence), **write_file** (a new file, or a short one
  whole) and **rename_symbol** (the language server's rename, across files;
  **Undo Last Refactoring** reverts it). Its edits follow the rules above for
  every agent: an open file gets an undoable, unsaved edit, a file that is not
  open is written after a Local History copy, and nothing it has not read is
  overwritten. After each edit it gets the file's **errors and warnings from
  the language server**, so it fixes what it broke without a build.
- **It acts on the editor:** **show_file** brings a file to front at a line,
  to show you what it is talking about; **list_commands** and **run_command**
  find and run Editora's own commands (build, run, test, format, a tool
  window), as you would from the palette; **open_project** opens a folder as a
  project in a window of its own, leaving this chat where it is. Running a
  command or opening a project always asks first, in every mode, with **Allow
  for this chat** for that command; Plan mode does not offer them. It never
  runs commands that would end the chat (quit, restart, close or switch the
  project), drive the AI Agent or the AI switches, or change a plugin, trust
  or safety setting.
- **It runs and tests:** **run_tests** runs the test at a line, a whole test
  class, or all of the project's tests with Editora's own test runner, so the
  run shows in the **Tests** window, and gets back each failure with its
  message, stack trace and location; **test_results** reads the last run, yours
  or its own. **run_shell** runs a command line (a build, a script, `git`) in
  the project folder and gets its exit code and output; long output keeps its
  start and end. Both ask first, in every mode, and Plan mode does not offer
  them. **Allow for this session** or **Always allow in this project** on a
  command covers the same program and subcommand only (allowing `git status`
  does not allow `git push`). A command whose second word is not a plain
  subcommand (a flag, as in `git --no-pager log`, or a path), one that runs a
  shell, an interpreter, another command or another machine (`bash`, `sh`,
  `python`, `node`, `env`, `xargs`, `sudo`, `ssh` and the like), one whose
  subcommand runs what follows it (`npm exec`, `uv run`, `docker run`) or sets
  up what later runs (`git config`), and one that chains, pipes or redirects
  are allowed for that exact text, for the session only.
  Before either runs, the files the agent edited are saved, so the run sees its
  changes. **Stop** ends a running command (and what it started) or test run.
  In an SSH, WSL or container project, run_shell runs on that host,
  distribution or container (when running commands there is turned on and
  allowed for it), and Stop ends the command there too.
- **It debugs the failing test:** **debug_test** runs one test (or its class)
  under Editora's debugger with the breakpoints it chooses, and gets back
  where the test stopped: the call stack and the paused frame's variables.
  From there **evaluate** an expression in that frame, **debug_step**
  (continue, over, into, out), **debug_state** and **debug_stop**. The
  session is the Debug window's own, so you can watch it or take it over, and
  the breakpoints it set stay in the gutter. Starting a debug run and
  evaluating (which can run code) ask first; **Allow for this chat** on an
  evaluation covers that same expression only. Plan mode only reads the state.
  **breakpoints** lists, sets and removes your breakpoints, so it can leave one
  for you or clear its own. In an [ADE](/docs/ade#the-agent-debugs-a-test)
  session with no IDE window on its folder, the folder's own debugger runs the
  test instead.
- **It applies its edits to what runs:** **apply_changes** has a Java program
  under the ADE's debugger load them, and restarts an app started from Editora
  that is behind its source, then waits until it is up again. It asks before a
  restart; **Allow for this chat** covers that app only.
- **It knows a Spring Boot project:** **spring_mappings** finds the handler of
  a URL, **spring_beans** shows how the beans are wired (and an injection no
  bean answers), and **spring_live** reads the running app's mappings, beans or
  environment. All three only read; see
  [Spring Boot](/docs/spring-boot#for-agents-spring_beans-spring_mappings-spring_live).
- **It answers in the editor, not only in the chat:** **add_review_comment**
  leaves a comment on lines, in the gutter and the Reviews window, for you to
  answer and resolve like any review comment (it can also list, reply to and
  resolve threads); **propose_edit** shows a change as a diff for you to accept
  or reject, and nothing changes unless you accept; **show_on_map** walks you
  through the places its answer is about on the Project Map, a card per stop
  with its note beside it, stepped with the trail bar (an unsaved, read-only
  trail: nothing is written into the project). None of these changes a file
  by itself, so Plan mode keeps them.
- **Modes**, in the panel's mode list: **Edit** (the default) changes files
  without asking; **Ask** asks before each change, with **Allow for this
  chat** to stop asking; **Plan** only looks and describes changes.
- Language-server lookups open the file in a **background tab**, never your
  active one, and those tabs close when the turn ends (a tab you changed or
  switched to meanwhile stays). Every path stays inside the project folder,
  and file reads see your unsaved text.
- A turn stops after 40 model requests, when the same tool call fails three
  times, or when it makes the very same call five times (from the third it is
  told it already has that answer), and says so; your next message lets it go
  on.
- **Secrets stay on your machine.** Before anything goes to the model, every
  tool result (a file it read, a command's output, search hits), the editor
  context and attached files are scanned, and secrets in them are replaced by
  `[REDACTED:<kind>]`: well-known keys and tokens (cloud, GitHub, GitLab, AI
  providers, Slack, Stripe, Google, JWTs), private keys (whole blocks, and the
  part a line range, a long command's cut output or a search hit shows of one),
  passwords in
  URLs, values assigned to names like `password`, `token` or `api_key` in
  config and `.env` files (not placeholders such as `${API_KEY}` or
  `changeme`), Editora's own API keys, and the values of your environment
  variables whose names say secret. The agent is told values were hidden, and a
  write that would put a placeholder back into a file is refused, so a real
  secret is never overwritten with it. What you type yourself is sent as you
  typed it. Tool rows in the panel show what the model saw.
- **It rides out a bad moment at the provider.** A rate limit, an overloaded
  or failing server or a dropped connection is tried again up to three more
  times, waiting 1, 2 then 4 seconds (or what the provider asks for, at most
  30), shown as a thought; never once part of the reply has been shown. When
  the chat no longer fits the model's context window, it is compacted (see
  below) and the step sent again; when one long turn fills it alone, that
  turn's older tool results are dropped too (the last few kept whole). A turn
  that fails after its tools ran is kept in the chat, with a note of the error,
  so the next prompt knows what it changed. A reply cut off at the model's length limit
  goes on where it stopped (twice at most), and one that only thought and said
  nothing is asked once for its answer.
- The project's `AGENTS.md` and `CLAUDE.md` are given to the model as the
  project's instructions.
- The panel header shows what the chat has used and cost so far, for example
  *$0.0031 · 12k / 128k tokens*. The cost uses the provider's own figure when
  it gives one (OpenRouter), else its list price; a model without a known price
  shows tokens only.
- **Cost cap per chat** (default $0.50; 0 for none): once a chat has spent it,
  the agent stops and says so instead of sending the next prompt. Start a new
  chat, or raise the cap.
- The model list in the panel header switches the model for the rest of the
  chat. A setting changed in Settings applies from the next chat.
- **Chats are kept between runs.** Reopen one from the history list (**AI:
  Resume Session**, or `/history`) and its prompts, answers and tool rows come
  back, and the model has the whole chat again. Nothing is run again: a tool
  call that was cut off (Editora quit or crashed while it ran) shows as failed,
  and the agent is told it may or may not have taken effect. The newest 40
  chats are kept, in the `agent-chats` folder of the
  [config folder](/docs/configuration#config-directory), readable by you alone (on macOS and Linux the
  folder and each file are yours alone from the moment they are made). A chat
  you delete stays deleted, even when its turn was still running.
- **Long chats are compacted.** When a request has used three quarters of the
  model's context window, the bodies of old tool results are dropped (the agent
  reads again what it needs) and, if that is not enough, the agent summarizes
  the oldest turns and goes on from the summary. The last two turns are always
  kept whole. **/compact** does it now.
- The key is kept like the AI Actions keys, under
  [Where API keys are kept](#where-api-keys-are-kept), and is refused over
  plain `http` to anything but this machine.

### Chats

The **Chats** column at the left of the AI Agent panel lists this project's
chats, newest first, with when each was last used and which agent ran it; the
one open is marked. Click one (or select it and press Enter) to reopen it, with
its transcript when the agent replays it (the Editora Agent does). Type in
**Search chats** to filter by words in the titles. Right-click a chat (or press
F2 or Delete) to **Rename** it or **Delete** it; deleting an Editora Agent chat
also deletes its saved copy, so it cannot be reopened. **All chats…**, under an
empty list, opens the picker over every project's chats (**Agent: Resume
Session**).

The column shows by itself when the panel is wide, as in the
[agent layout](#agent-layout); the clock button in the panel's header (or
**Agent: Toggle Chats List**) shows or hides it, and that choice then sticks.
The newest 40 chats are kept. The [ADE](/docs/ade) window's sessions
sidebar is the same list: a chat added, renamed or deleted in either shows in
both.

**Agent: Next Chat** and **Agent: Previous Chat** (`Ctrl+Shift+]` and
`Ctrl+Shift+[`, `Cmd` on a Mac; `Ctrl+Alt+Shift+]` and `[` in the Sublime keymap
on Linux and Windows, where the shorter keys fold) open the chat below or above
in the list, whether the column shows or not. A worktree chat brings its window
forward, and the next step goes on from it.

### Chats in worktrees of their own

**Agent: New Chat in Worktree…** (also **New chat in worktree…** in the Chats
column) starts a chat that works apart from your files: it asks what the agent
should do, makes a Git worktree for it beside the repository
(`<repo>-agent-<task>`, on a new branch `agent/<task>` from the branch you are
on; when a branch of that name is left from an earlier chat, the next free name
is taken, `agent/<task>-2` and so on), opens it in a window of its own in the [agent layout](#agent-layout), and
sends the task there as the first prompt. Start as many as you like; each runs
on its own while you go on working, and none touches the others' files or
yours. A project you trust has its worktrees trusted with it.

**Agent: Hand Off to Worktree…** does the same for a chat already under way,
when it turns out to be bigger than you thought. It makes the worktree from the
branch you are on, named for the chat's title, moves your uncommitted changes
there (new files too; they leave this folder), and the same chat goes on in the
worktree's window, with its whole history. This window starts a new chat. It
works for Editora Agent chats, between turns, with every open file saved.

The main window's Chats column lists these chats too, each with its branch and
whether its agent is **working** or **waiting for you** (a question it asked).
Clicking one brings its window forward (or opens it, reopening the chat). A
worktree chat's menu adds:

- **Merge into \<branch\>**: commits everything the chat changed in its worktree
  (with the chat's title as the message, your commit hooks running) and merges
  its branch into the branch you are on, as **Git: Merge Branch** does, after
  asking you. Not while its agent is still working, and not while files in its
  worktree's window are unsaved (the commit takes what is on disk): save them
  first.
- **Remove Worktree…**: closes its window (asking about unsaved work) and
  removes the worktree, asking first, as **Git: Worktrees** does. The branch
  stays.

When the agent of a window you are not using asks you something or finishes
its turn, Editora posts a desktop notification naming the window's folder, so
you can leave chats running and come back when one needs you. Turn it off with
**Settings → AI → Notify me when a chat in another window needs me**.

### Agent layout

**View: Agent Layout** (under AI → Chats, `Ctrl+Shift+H`, `Cmd+Shift+H` on a Mac)
gives the AI Agent chat the whole window, for when you delegate a task rather
than code it yourself. Nothing restarts: the same window, buffers, language
servers and chat. The toolbar and the tool-window stripes hide; the menu bar,
the tabs and the status bar stay, and the status bar starts with the chat's
own line: its mode, how full its context is, and what it has used.

The chat is one centred column: its title on top, the conversation, and the
prompt with the mode and the model under it. Steps that only look (reading a
file, a search) fold into one quiet line you can open. A change the agent makes
shows open, with its first changed lines and **Open diff beside the chat**; it
closes again when your next prompt starts. **Agent: Show Every Step** opens
every quiet line, tool output and thought of the chat, for when you want to see
exactly what the agent did; run it again to put each back as it was.

Beside the Chats list, **Workspace** links open the Project, Commit, Terminal,
Test Results, Problems and Debug windows next to the chat, each with what it
holds now (the changed files, the last test run, the problems). When the agent
shows you a file, or you open one from a tool row or **Review**, the editor
comes beside the chat; the layout stays on. **Agent: Go to the Chat**
(`Ctrl+Shift+J`), the button at the top of the chat, or a click on the status
bar's chat line closes what is beside the chat and gives it the window again.
Run **View: Agent Layout** again to leave the layout. Each window remembers it
with its project; Zen and Expert mode end it, and it ends them.

`Ctrl+Shift+N` or `Ctrl+Shift+U` (`Ctrl+Alt+J` in the IntelliJ IDEA keymap)
starts a new chat and `Ctrl+Shift+.` shows or hides the Chats
list (`⇧⌘U` and `⇧⌘.` on a Mac). From a terminal, `editora --agent .` opens a project
this way, and `--prompt "…"` and `--resume` send a first prompt or reopen the
project's last chat (see [Command line](/docs/cli#flags)).

### Adding code to the prompt

Three commands put code in the prompt you are writing, without sending it, so
you can add your question under it:

- **Agent: Add Selection to Prompt**: the selected lines, or the caret's line,
  with the file's path and line numbers.
- **Add Review Thread to Agent Prompt**: the [review thread](/docs/code-review)
  at the caret, its comments and its lines as they are now.
- **Diff: Add Change to Agent Prompt**: the change at a diff's cursor (move it
  with the diff's next and previous change), as a unified hunk.

Each one opens the AI Agent panel and adds a block after what you have already
written. To have the agent fix a thread at once instead, use **Fix Review
Thread with Agent**.

### Reviewing what an agent changed

Each AI Agent turn (a prompt and its answer) keeps the files it wrote as they
were before its first write. Edits from an [MCP](/docs/mcp) client are kept the
same way; they have no turns, so they count as one turn until two minutes pass
without an edit. Claude Code in a terminal is followed too when its Editora
plugin is installed: before it writes a file, the plugin's hook tells Editora,
which keeps the file as it was, and each Claude Code turn becomes one turn here. When a turn has changed files, the status bar says how many, and
an AI Agent turn ends with a bar whose **Review** and **Undo** do what the two
commands below do for that turn. Once Editora no longer keeps that turn (it
keeps the last 20, less for very large files), its bar's buttons say so.

- **In the editor**, every line an agent changed that you have not reviewed
  has an amber mark in the gutter, beside the Git bar (a wedge where it
  removed lines), and in the minimap. The marks compare the file with the text
  you last reviewed, so they stay right as you type. Click a mark, or use
  **Agent: Peek Change** (`agent.peekChange`), for a card showing what the
  change replaced, with **Keep** (the mark goes, the text stays) and **Undo**
  (the old lines come back as one edit, which Edit → Undo takes back).
  **Agent: Next Change** and **Agent: Previous Change** move between them;
  **Agent: Keep Change**, **Agent: Undo Change**, **Agent: Keep All Changes in
  File** and **Agent: Undo All Changes in File** work at the caret or on the
  whole file. Your own edits inside an agent change count as part of it until
  you keep it. Pressed just after you typed, before the marks caught up, Keep
  and Undo do nothing and ask you to try again in a moment; in a narrowed
  file, Undo of a change that reaches outside the region asks you to widen it
  first. For a file the agent created, Undo All shows the file in the
  Project tree for its Delete there. The marks last until you keep the
  changes or close Editora, and reach back over the last 20 turns.
- Outside the editor, a file with agent changes to review has an amber dot on
  its tab and an amber marker in the Project tree, open or not, and the status
  bar counts the files (*2 files with agent changes to review*). Click the
  count, or use **Agent: Review Next Change** (`agent.reviewNext`), to go to
  the next change: in the active file, or the first one of the next file. A
  turn's summary bar has **Keep All**, which keeps every change the turn made,
  and **Save All**, which saves the open files the turn left unsaved (a file
  an agent wrote while it was closed is on disk already). You can also ask the
  Editora Agent to save: its **save_file** tool saves the files you name, as
  an edit (Ask mode asks first, Plan mode does not save).
- **Agent: Review Changes** opens the latest turn that changed files as one
  review tab: each file before the turn, against the file now. The right side
  is your file, so you can take back a single change from the left, as in any
  diff of your file.
- **Revert Turn**, above that review (or **Agent: Revert Turn**), puts every
  file the turn changed back as it was before the turn, after asking. Each file
  gets one undoable edit, and nothing is saved. A file the turn created is
  left for you to delete. The status bar counts the files put back, not one
  that is read-only, already as it was, or deleted. Reverting an older turn
  takes back what later turns changed in the same files too; the question
  names those turns.
- **Agent: Review Changes Since Last Review** shows only what agents changed
  after you last opened one of these reviews. Each file is shown as you saw it
  then, against the file now. A file you never reviewed is shown from before
  the agent's first write, and a file with nothing new since is left out. Every
  review of agent changes you open counts as having seen its files.
- **The scope switch** sits at the top of these reviews: **Last turn**, **Since
  review**, **Uncommitted** and **Branch**. Pick one and its review opens in
  place of the one you are on, so the review beside the chat follows what you
  want to see. **Uncommitted** is every change since the last commit, new files
  included. **Branch** is what this branch changes since it left the default
  branch (origin's, else main, master, trunk or develop), uncommitted changes
  included, as its pull request would show. **Agent: Review Uncommitted
  Changes** and **Agent: Review Branch Changes** open those two from the
  command palette.

The last 20 turns are kept while the window is open, holding together at most
about 64 MB of file text; past that the oldest turns go first, and a turn that
is gone can no longer be reviewed or reverted. A write the agent was refused,
or that failed, is not part of its turn. With more than one turn kept, both
commands first ask which turn, the newest at the top.

Before a turn first changes a file that is open, [File History](/docs/local-history)
keeps the file as it was, labelled with the turn (for example *Before Turn 3 ·
Claude Code*), so the turn has a restore point after the window closes too. A
file written while it was not open already gets a *Before agent write* row.

Commands: `tool.agent` (the tool window), `agent.addSelection`, `agent.copyLastAnswer`, `agent.reviewNext`, `agent.peekChange`, `agent.keepChange`, `agent.undoChange`, `agent.nextChange`, `agent.previousChange`, `agent.keepFile`, `agent.undoFile`, `agent.fixProblemAtCaret`, `agent.permission.allow`, `agent.permission.allowAlways`, `agent.permission.reject`, `agent.reviewChanges`, `agent.reviewSinceLastReview`, `agent.reviewUncommitted`, `agent.reviewBranch`, `agent.revertTurn`, `agent.newSession`,
`agent.resumeSession`, `agent.selectClient`, `agent.selectMode`,
`agent.selectModel`, `agent.stop`. AI is gated behind a master **Enable AI**
switch (off by default) in **Settings → AI**.

![The MCP agent: changes (2 files) tab: a Revert Turn button, the two changed files with a checkbox each and 0 of 2 viewed, and a side-by-side diff of the first file, before the agent on the left and the working tree on the right](/screenshots/docs/agent-review-changes.png "Everything an agent changed in one turn, file by file.")

## Providers

Pick a provider in Settings:

- **Anthropic API**: the API key comes from the `ANTHROPIC_API_KEY` environment
  variable or a Settings override; models are configurable.
- **Local (OpenAI-compatible)**: point every AI feature at **LM Studio**,
  **Ollama**, or any OpenAI-compatible server. It has its own endpoint, action
  model and inline model, and an optional key for a server that asks for one.
- **LM Studio / Bionic**: a separate local provider with its own endpoint,
  action model, inline model, and optional token. It can also supply the model
  for the **OpenCode** ACP agent preset without writing OpenCode config files.
  For the preset, install the OpenCode CLI, select **LM Studio / Bionic** on the
  AI Actions page and fill in its model (the preset needs one; AI Actions
  themselves need not be enabled). A changed model, endpoint or token applies
  from the next agent session.
- **Editora Agent**: AI Actions use the [Editora Agent](#editora-agent)'s
  provider, endpoint, model and key, so one DeepSeek or OpenRouter key serves
  both. The fields on the AI Actions page show those values but cannot change
  them; change them on the Editora Agent card. Inline completion uses the same
  model.
- **Codex**: use the user-installed `codex-acp` adapter and an existing Codex
  login for every AI action. Install both with
  `npm install -g @agentclientprotocol/codex-acp @openai/codex`, then sign in
  with `codex login`. Plain `codex` starts a terminal program and cannot be used
  here. These actions use
  separate text-only sessions and leave your Agent chat intact. Codex has its
  own **Model** field (blank uses the Codex default). Inline completion is
  unavailable with this provider, and it takes no API key or endpoint.
- **Claude Code CLI**: every AI action runs through the official `claude`
  program, signed in with `claude auth login`, so it uses your Claude Pro, Max,
  Team or Enterprise plan instead of an API key. It is the same program the
  AI Agent's **Claude Code CLI** client uses: set its path once, under
  **Settings → AI Agent → Claude Code CLI** (blank finds `claude` on your
  `PATH` or in `~/.local/bin`). Each action starts `claude` once, in an empty
  temporary folder, with all of its tools and MCP servers switched off: it
  only answers, and Editora applies the text. It runs in Claude Code's safe
  mode, so your own setup stays out of it: no `CLAUDE.md` file or auto-memory
  goes with the prompt, and your hooks, installed plugins and their skills,
  custom commands, agents and output styles are not loaded. Your sign-in and
  the model work as usual; settings your organization manages (policy settings)
  still apply. A `claude` too old to have safe mode (`claude --help` lists
  `--safe-mode`) loads your setup as it would in a terminal. Cancel or a
  timeout ends `claude` and every program it started. **Model** is optional (`haiku`,
  `sonnet`, `opus` or a full model id; blank uses the CLI's default). **Test
  connection** checks that `claude` is found and signed in without spending
  anything, and that the model is blank, one of the CLI's aliases or a full
  model name: a misspelt alias such as `sonet` shows red instead of a green
  pill whose actions would all fail. With Codex or the Claude Code CLI
  selected, the AI Actions page shows that provider's own note under
  **Provider** and hides the endpoint, API key and inline-model rows, and the
  AI menu's **Set Endpoint**, **Set API Key** and **Set Completion Model** are
  greyed out. Inline completion is unavailable with this provider, and it takes
  no API key or endpoint.

When AI Actions are enabled and connected, the editor right-click menu has an
**AI Actions** submenu with every action that works on the selection or the
caret (Explain, Review, Fix, Explain Error, Suggest Name, Rewrite and the other
edits). Generated `explanation.md`, `review.md` and `error.md` buffers show the
provider and response model when the server reports it. A request that fails,
or ends before any text came, closes the empty result tab it opened (Explain,
Review, Explain Error, the review walkthrough and Generate Tests); the status
bar says why.

Each provider has its **own** stored key, endpoint and models: the Settings
fields show only the selected provider's, so switching provider never sends
one provider's key to another provider's server. The `ANTHROPIC_API_KEY` fallback applies only to the Anthropic
provider. And Editora won't attach a key to a plain-`http://` endpoint on another
machine, refusing before it connects and asking you to use `https` or a loopback
address, so your key never crosses the network in the clear. Plain-http on
`127.0.0.1` (the usual local-inference path) is unaffected.

### Where API keys are kept

A key typed into Settings, for any provider, is kept in the **system
keychain**: the macOS Keychain, the Windows Credential Manager, or the Secret
Service on Linux (GNOME Keyring or KWallet, through libsecret). A key found in
`settings.json` while a keychain is available moves to the keychain at start;
it leaves the file only after the keychain has stored it and given back the
same text. The note under **API key** on the AI Actions page
says where the keys are.

Where no keychain answers (libsecret is not installed, or no Secret Service
runs, as on a headless machine or in an SSH session), keys are saved in an
encrypted file of their own, `keys/secrets.enc` in your
[config folder](/docs/configuration) (`~/.editora/keys/secrets.enc`), never in
`settings.json`. It is encrypted with AES-256-GCM under a random key Editora
generates beside it, `keys/secrets.key`; where the file system has permissions,
the folder and both files are readable by you alone. The note says so. The same
happens when the keychain that holds your keys does not answer at a start (a
key typed in that session goes to the file, and moves into the keychain once it
answers again) and when the keychain refuses a key.

A key an older version of Editora left in `settings.json`, or in a backup of
it, is moved into the keychain or the encrypted file at the next start and
blanked in the file. If `secrets.enc` can't be decrypted, the note says so and
Editora reads it as holding no keys; saving a key then moves the old file aside
rather than writing over it. The file keeps keys from anyone who copies your
settings, not from someone who can read your whole config folder as you. On a
shared machine without a keychain, you can leave the Anthropic field empty and
set `ANTHROPIC_API_KEY` in your environment instead.

AI API keys are never exported, and [Settings sync](/docs/settings-sync) never
carries them, wherever they are kept. **Reset to Defaults** keeps your keys; see
[Export and reset](/docs/configuration#export-and-reset).

## What leaves your machine

AI Actions send the following to the provider you selected: Anthropic's API,
the endpoint you configured for a local or LM Studio provider, or the
`codex-acp` adapter running on your machine for Codex, or the `claude`
program on your machine (and from it, Anthropic) for the Claude Code CLI. The AI Agent's external
clients, the Claude Code CLI among them, send what you and their own tools give
them to their own service.

- **Generate commit message** sends the staged diff (`git diff --cached`).
- **Explain** sends the selected text and the file's language name.
- **Rewrite** sends the selected text, the language name, and your instruction.
- **Fix**, **Simplify**, **Add Types**, **Convert**, **Add Docs**, **Generate
  Tests** and **Review** send the selected text and the language name. Fix also
  sends the language server's messages for those lines, and Generate Tests the
  file's name.
- **Explain Error** sends the problem's message and up to 12 lines on either
  side of it, or the selected text when there is no problem under the caret.
- **Suggest Name** sends the name under the caret and up to 25 lines on either
  side of it.
- **Regex from Description** and **Shell Command from Description** send what
  you typed (and, for the command, your platform's usual shell).
- **Write Pull Request Description** sends the branch's commit subjects and
  its committed diff against the base branch (`git diff base...HEAD`).
- **Explain with AI** on a [Project Map](/docs/project-map-code#explain-with-ai)
  card sends the code the card shows; **Explain Folder with AI** sends the
  folder's listing (up to 200 names, hidden ones left out) and the first 16 KB
  of its text README (`README`, `README.md`, `.txt`, `.rst`, `.adoc`…; a
  binary file named like one is not sent).
- **Review Walkthrough with AI Actions** sends each reviewed file's diff, up to
  80,000 characters in all.
- A staged diff, or a selection sent to Explain, longer than 120,000 characters
  is cut at that length. Rewrite does not send a selection over that length at
  all.
- **Secrets are hidden** from the actions that only read: the commit message,
  pull request description, Explain, Review, Explain Error, the review
  walkthrough and the Map's Explain. Before they are sent, keys, tokens,
  passwords in URLs, values assigned to names like `password` or `api_key`,
  the selected provider's API key and the values of your secret-named
  environment variables become `[REDACTED:<kind>]`, as for the
  [Editora Agent](#editora-agent). The actions that replace your text (Rewrite,
  Fix, Simplify and the others) and Generate Tests send the selection as it is,
  since their answer is written back.
- **Inline completion** sends the language name and the text around the caret,
  up to 4,000 characters before it and 1,000 after, once per typing pause. It
  only asks when the caret is at the end of a line.

The **AI Agent** gets your prompt. With **Include editor context in prompts**
on (the default; `view.toggleAgentContext`), each prompt is also prefixed with
the active file's path, the cursor line, and the first 200 characters of any
selection. Anything else the agent reads, it requests itself, within the limits
listed under [AI Agent](#ai-agent).

The **Editora Agent** sends its conversation to the provider on its card: your
prompts, its answers, the project's `AGENTS.md` and `CLAUDE.md`, with each
prompt the editor description above (paths, the caret line and symbol, up to
4,000 characters of selection, and the paused debugger frame), and the result
of each tool it calls: the parts of the project's files, outlines, search hits,
diagnostics and Git status it asked for, up to 20,000 characters each.

The text of an open [encrypted file](/docs/encrypted-files#what-editora-keeps-out-of-an-encrypted-file)
is never sent: AI actions refuse it, and the agent's editor context leaves its
selection out.

## Related

For a window built around agent sessions rather than files, with a worktree,
a diff and a terminal per chat, see the [ADE](/docs/ade).

For letting an external agent drive Editora (rather than Editora calling a
model), see the [MCP server](/docs/mcp).
