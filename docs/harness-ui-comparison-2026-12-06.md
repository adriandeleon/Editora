# Agent UI compared: Editora vs Codex, Claude Code desktop and OpenCode Desktop (2026-12-06)

Editora's agent layout as of PR #2088 (the harness view redesign, see
[harness-view-review-2026-12-06.md](harness-view-review-2026-12-06.md)), compared with three agent-first desktop
apps. The goal is to find what is worth taking, not to copy any of them.

**Sources and limits.**

- **Codex:** the official docs at learn.chatgpt.com: app, features, code review, integrated terminal, Git
  worktrees and automations. The Codex app is now part of the ChatGPT desktop app (since 2026-07).
- **Claude Code desktop:** the official page code.claude.com/docs/en/desktop. The page is long and was not
  read to the end. This review was also written from inside the Code tab, which fills in some details.
- **OpenCode Desktop:** opencode.ai/desktop, opencode.ai/docs and the changelog (v2.3–v2.4). The app is
  labelled beta.

None of the three apps was installed and driven for this review. Points the docs don't mention are marked
"not described", not "missing".

## At a glance

| | Editora (agent layout) | Codex (ChatGPT app) | Claude Code desktop | OpenCode Desktop |
|---|---|---|---|---|
| **Shell** | The IDE window becomes chat-first: no toolbar and no stripes, one reading column. Files and tool windows open beside the chat. | Sidebar (Pinned, Projects, Recents), then the chat. Review pane and terminal on demand. | Sidebar of sessions. Panes for chat, Changes, Browser, Terminal, Files, Plan and Tasks, each draggable, resizable and poppable. Split view of sessions. | Sessions as tabs (vertical tabs sidebar), plus a side panel with a browser. |
| **Editor** | A real editor with LSP, debugger, Map and Local History, in the same window. | Opens files in your editor. | File pane (view and edit), and "Open in VS Code / Cursor / Zed". | File viewer. |
| **Tool steps** | Quiet steps (reads, searches) fold into one line. Edit, command and permission cards stay. A failed step opens. | Not described. | Three views: Normal (summaries), Thinking and Verbose, cycled with Ctrl+O. | Steps grouped into one collapsible activity row. Verbosity can be medium or high. |
| **Edits in chat** | The edit card is open, with an inline diff of up to 12 lines, "N more", and "Open diff beside the chat". | In the review pane. | In the Changes pane. File paths in chat open the file. | Timeline with sticky file headers. |
| **Review scopes** | Since the last review, a whole turn (Revert Turn), working tree and staged changes, in the full diff viewer. | Unstaged, Staged, Commit, Branch and Last turn. | Per session, file by file, and /code-review findings. | Session changes (every touched file), unified or split. |
| **Hunk actions** | Keep or Undo per change and per file, Peek Change, Next/Previous Change. | Stage or revert per file and per hunk. | Not described. | Not described. |
| **Line comments → agent** | Review threads on any line. "Add Review Thread to Agent Prompt" works one thread at a time. | "+" on a diff line, then sent through the chat. | "+" on a line, then Cmd+Enter sends all comments at once. | "Add comment" on a selection, then Mod+Enter sends it. |
| **Composer** | One card holding Mode (Edit/Ask/Plan), model, add context, attach, usage, context meter and send. @ and / work. | "Add" menu (files, Chrome, Goal, Plan mode). Local/Worktree/Cloud and branch selectors under it. Model and effort. Voice. | "+" (files, skills, connectors, plugins). Environment, folder, permission mode, and model with effort. @-mentions and drag-and-drop. | Model picker with usage badges. Esc on an empty composer restores the last message. |
| **Approvals** | Permission card with Allow, Allow Always and Reject. The mode decides what asks. | Not described (the docs cover it elsewhere). | Manual, Accept edits, Plan, Auto and Bypass. Cmd+Shift+M switches. | Not described. |
| **Parallel chats** | A worktree per window (New Chat in Worktree…). The main window's Chats column shows working / needs-you, with Merge into <branch> and Remove Worktree. | A worktree per chat, and Handoff moves a chat between Local and Worktree. 15 managed worktrees are kept, with snapshots on delete. Cloud. | A worktree per session, and local, cloud, SSH or WSL. Cmd+Shift+[ / ] switch sessions. | Tabs. Background sessions keep running after quit. |
| **Attention** | The Chats column marks a chat that needs you. | Unread marks on scheduled runs. | Sidebar state and notifications. | The Windows taskbar shows progress and flashes when input is needed. |
| **Terminal** | Terminal tool window beside the chat (a Workspace link) for each window, so each worktree has its own. | A terminal per chat, scoped to its worktree (Ctrl+`). | Terminal pane (Ctrl+`). | Integrated terminal. |
| **Browser** | None the agent drives. Markdown and HTML preview exist. | Chrome attachment and computer use. | Browser pane the agent drives (dev servers, screenshots, clicks). | Built-in browser the agent reads and drives. |
| **Automations** | None. | Scheduled tasks, in the chat or standalone, on background worktrees. | Scheduled tasks. | Timer, cron or MCP-event triggers. |
| **Workspace status** | Links with counts (changed files, tests ✓/✗, problems) and an agent status line. | Not described. | Session details rail: Environment, Changes (with PR status) and Context. | Not described. |
| **Keys** | Ctrl+Shift+H layout, J chat, U new, . chats. Full command palette. | Cmd+K palette, Ctrl+` terminal. | Cmd+N, Cmd+Shift+D/B/M/I, Ctrl+O view, Cmd+; side chat, Cmd+/ key list. | Command palette, and Cmd+Alt+G to jump to a message. |
| **Agents** | Editora Agent (in process) plus any ACP agent (Claude Code, Codex, OpenCode, Gemini…). | Codex. | Claude. | Many models, one harness. |
| **Platforms** | Linux, macOS, Windows. | macOS, with Windows and Linux pages. | macOS, Windows, Linux (beta). | macOS, Windows, Linux. |

## Where Editora is ahead

- **The editor is the product, not a viewer.** Agent tools are backed by LSP: navigation, diagnostics after an
  edit, rename, and the debugger (`debug_test`, `evaluate`). The others hand files to an external editor or a
  plain viewer. Nobody else can say "the agent saw 0 problems after its edit" with the language server's
  authority.
- **Hunk-level control of agent changes.** Keep or Undo per change and per file, Revert Turn, Review Changes
  Since Last Review, and Local History underneath it all. Codex's per-hunk stage and revert comes closest.
  Claude Code and OpenCode describe nothing at this grain.
- **Any agent.** Claude Code, Codex and OpenCode each ship their own agent. Editora hosts any ACP agent in the
  same panel, so a user can try Claude Code and Codex inside Editora's UI.
- **Continuity.** Leaving the agent layout keeps buffers, the running turn and the language servers. The
  others switch to a different app for the deep work.
- **A quiet transcript by default.** Folded quiet steps and open edit cards give what Claude Code's Normal view
  gives, without a mode switch.
- **Linux is first-class.** Claude Code desktop on Linux is beta, and Codex's Linux story is thin.

## Where Editora is behind

Ranked by what a user of the other three would miss first. Cost: S under a day, M one to three days, L more.

1. **Send all review comments to the agent in one go (S–M).** All three treat "comment on diff lines, then
   one key sends them" as the core review loop. Editora has the threads and a per-thread "Add to Agent
   Prompt", but no "Send all open comments" (Ctrl+Enter in the diff viewer). Proposal: a Diff/Review command
   that collects the open, unsent threads of the reviewed changes into one prompt, file:line by file:line,
   sends it, and marks those threads sent. The agent's fix then shows up as the next turn's diff.
2. **Attention when a chat in another window finishes or needs you (S).** OpenCode flashes the taskbar, and
   Claude Code notifies. Editora's `AgentActivity` already knows WORKING and NEEDS_YOU for every window. Proposal:
   an OS notification (or `Stage.requestFocus`/taskbar attention, where the platform has one) when a window's
   state turns NEEDS_YOU, or a turn ends while that window is not focused. Settings: off, needs you only, or
   always.
3. **Switch chats from the keyboard (S).** Claude Code has Cmd+Shift+[ and ]. Editora has no key to walk the
   Chats list (gap G11 in the review, left open). Proposal: Agent: Next Chat / Previous Chat. Within a window
   they walk the Chats column. Across worktree windows they walk the windows that have a chat.
4. **A transcript verbosity toggle (S).** Claude Code cycles Normal, Thinking and Verbose with Ctrl+O. Editora
   folds quiet steps but has no "show me everything" switch for debugging an agent. Proposal: Agent: Toggle
   Step Detail, which expands every step group and thought block in the chat and remembers the choice per
   window.
5. **Review scopes in the agent layout (M).** Codex puts Unstaged, Staged, Commit, Branch and Last turn on one
   switch in the review pane. Editora has every one of those diffs, but they are spread over commands (Review
   Changes, Review Since Last Review, Diff: Review Working/Staged Changes, branch compare). Proposal: a scope
   switch at the top of the diff that opens beside the chat (Last turn, Since review, Working tree, Branch vs
   base), backed by the existing diff coordinator.
6. **Move a running chat into a worktree (M).** Codex's Handoff moves a chat between Local and Worktree.
   Editora can only start a new chat in a worktree. Proposal: Agent: Move Chat to Worktree…, which makes the
   worktree from the current changes (stash-and-apply, or commit to the new branch), opens it in its own
   window, and resumes the same session there.
7. **Restore the last prompt after Stop (S).** OpenCode's Esc on an empty composer brings back the stopped
   message. Editora's prompt has no history: Up and Down only move through the @ and / suggestions.
   Proposal: Up in an empty prompt recalls earlier prompts of this chat, newest first, and right after Agent:
   Stop the stopped prompt comes back by itself.
8. **A session details card (S–M).** Claude Code's rail shows Environment, Changes (with PR state) and
   Context. Editora spreads these over the Workspace links, the status line and the composer meter. Proposal:
   none for now. Revisit when the Chats column gains PR state for worktree chats (Merge into <branch> already
   lives there).

Larger, and not recommended now:

- **An agent-driven browser (L).** Claude Code and OpenCode both have one, and Codex attaches Chrome. It is a
  big surface: a WebView pane plus an MCP or ACP tool set for navigate, read, click and screenshot. It is only
  worth it if web projects become a focus. Editora's HTTP Client and preview cover some of the need.
- **Automations and scheduled chats (L).** All three have them. They need a scheduler, unattended permission
  rules and run history. They fit better after the Editora Agent's endurance work (M8) has had real use.
- **A side chat (M).** Claude Code's Cmd+; asks a question without derailing the session. Editora's AI actions
  (Explain, Ask about selection) already cover part of this.
- **Cloud execution.** Out of scope for a desktop editor. Remote via SSH or WSL exists for editing, and `run_shell` for
  remote projects is already on the harness plan.

## Parity, no action

- **Panes and layout.** Editora's tool windows dock, float, split and detach, which matches Claude Code's
  draggable panes and goes further than Codex and OpenCode.
- **Terminal scoped to the chat's worktree.** Each worktree chat has its own window, so its Terminal is
  already scoped to it.
- **Composer contents.** Mode, model, context, attachments and @ and / are in one card. Effort (thinking
  level) is the only control others show that Editora's Editora Agent picker does not. Add it only when a
  supported model takes it.
- **Command palette and key help.** Editora has the palette with keys shown and Help → Keyboard Shortcuts.

## Decisions for adl

1. Take items 1–4 (all small, about three days together) as one PR, "agent review loop and attention".
   Recommended.
2. Item 5 (review scope switch) and item 6 (move chat to worktree): separate PRs, or into the same one?
   Recommended: separate. Each one touches the diff or worktree code on its own.
3. The browser and automations: confirm they stay out until web projects or unattended runs are a goal.

## Built (2026-12-06)

adl took decision 1: items 1–4 are one PR, "agent review loop and attention". What changed from the plan while
building:

1. **Send Review Comments to Agent** (`review.sendWaitingToAgent`) is in the AI menu and is the Review Comments
   window's **Send to Agent** button, which counts the threads waiting. It has no default key: `Ctrl+Enter` is
   taken in the editor (Insert Line Below, or Generate in the IntelliJ keymap). A thread "waits" while it is open and the last word in it is
   yours, so an agent's own finding is not sent back to it until you reply. Each thread is sent once, until it
   changes. Nothing new is stored on disk: "sent" is kept in memory.
2. **Notifications** use `DesktopNotifier`, the same one the terminal uses (notify-send or gdbus, osascript, a
   PowerShell toast), so there is no taskbar flash. They post when a window's agent first waits for you, or
   finishes a turn, while neither that window nor its detached chat has the focus. The setting is **Settings →
   AI → Notify me when a chat in another window needs me** (`agentNotify`, on; settings schema 205).
3. **Agent: Next Chat / Previous Chat:** `Ctrl+Shift+]` / `[` (`Cmd` on a Mac). In the Sublime keymap on Linux
   and Windows they are `Ctrl+Alt+Shift+]` / `[`, because the shorter keys fold there. The walk goes from the
   list's selected row, so stepping through worktree chats moves on even though this window's open chat stays the
   same.
4. **Agent: Show Every Step** (`agent.toggleStepDetail`) has no default key: `Ctrl+O` is taken in
   every keymap (Open File, Override Methods, or Emacs's open-line). It opens every
   step group, tool card and thought, including ones still to come. Each item's own open or closed state is kept,
   so turning it off puts the transcript back as it was. The choice lasts while the window is open and is not saved.

Item 5, the review scope switch, is its own PR (decision 2). What changed from the plan while building:

5. **The switch** (`ReviewScopeBar`, `ReviewScope`) sits at the top of every review of agent changes and of the
   two new reviews: **Last turn**, **Since review**, **Uncommitted** and **Branch**. Picking a scope opens its review
   in place of the one the switch was on (`DiffCoordinator.openScope`). "Working tree" became **Uncommitted**: HEAD
   against the working tree, staged and new files included, which is what Codex's Unstaged and Staged add up to.
   **Branch** compares the working tree with the fork point (`GitService.forkPoint`: `git merge-base HEAD` and the
   default branch, as the Map's Changes card finds it). On the default branch the status says there is nothing to
   compare with. A review of an older turn shows the switch with no scope selected. Two palette commands open the
   new scopes: **Agent: Review Uncommitted Changes** and **Agent: Review Branch Changes**. They have no keys and
   need a repository but no agent turn.

Item 6, built afterwards: **Agent: Move Chat to Worktree…** (`agent.moveChatToWorktree`, AI menu). The worktree is
named for the chat's title and made from the checked-out commit. The uncommitted changes go there with a stash
(untracked files too) that is dropped once applied, so they leave the main checkout. The chat's history entry
points at the worktree, and its window reopens the same chat. Editora Agent chats only: an external agent keeps
its sessions per folder. It runs between turns, with every file saved.

Item 7, built afterwards: Up already walked the prompts sent (the composer had history since it was built), so
the gap was smaller than written. What changed: a stopped turn's prompt comes back to an empty composer with its
attachments (whether stopped by Esc, the Stop button or `agent.stop`), and history is the chat's own. It is
cleared with the transcript and rebuilt from a reopened chat's replayed prompts.

