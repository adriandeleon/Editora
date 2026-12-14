# Editora ADE — UX comparison round 2: Cursor, Antigravity, Zed, Emdash

As of 2026-12-12. Copy of the Claude Doc [Editora ADE — UX comparison round 2](https://claude.ai/artifact/CGBzkD7u9FGcHueq7DprhN). The Claude Doc is the living copy; this file is the snapshot for the `feat/ade` branch. Round 1 is [ade-ux-comparison-2026-12.md](ade-ux-comparison-2026-12.md).

## Summary

The ADE's shape still holds after four more products, and no decision needs reversing. Twelve new ideas are worth adopting. The most urgent finding is about the protocol, not a product: ACP v2 drops the client file and terminal methods that the ADE's windowless edits rely on. This round adds the Cursor Agents Window (Cursor is now **Grok Build**), the Google Antigravity App, Zed's agent panel with ACP, and Emdash as the pick of the agent-agnostic orchestrators. It follows [round 1](ade-ux-comparison-2026-12.md) (2026-12-08), which covered Claude Code Desktop, Codex, VS Code Copilot and JetBrains Air.

- **The shape is split three ways.** Cursor matches the ADE: a second window of the same app, over the same sessions. Antigravity went the other way: in May 2026 its Agent Manager left the IDE as a separate app, linked to it only by an Open IDE button. Zed keeps the agent inside the editor window. The ADE's in-process links to a file, line or hunk remain the one thing no other product has.
- **Biggest gaps:**
  - Worktree setup per project: setup commands, `.env` copied in, a port range per session. Three of the four products have it.
  - ACP catch-up: elicitation (closes G2), config options (G10), and a plan for v2.
  - Comments on plans and screenshots, not only on diffs.
  - Search across every transcript.
  - An OS sandbox for agent commands. Three of the four make it the default.
- **Where the ADE leads:** none of the four has per-hunk Keep and Undo in its agent surface. Cursor and Antigravity send users to their editor for it, and Zed removed checkpoints in November 2026. Only Emdash has a PR pane with checks, and only on demand, and none has auto-fix watching. Only Zed and Emdash run more than one vendor's agent. Needs-you triage with a next-waiting key goes further than any of them.
- **What to skip:** cloud and coordinator agents, mobile apps, bots, a kanban of sessions, and Best-of-N.

The ADE was checked from the `feat/ade` docs and code on 2026-12-12.

## Cursor Agents Window (now Grok Build)

The Agents Window has the same shape as the ADE: a second window of the editor's app, over the same sessions. It leads on parallel work driven by a plan, on PR review and on fewer approval prompts. It launched with [Cursor 3](https://cursor.com/blog/cursor-3) on 2026-04-02. On 2026-11-30 Cursor was renamed **Grok Build**, and the docs now live at [docs.grok.com/build](https://docs.grok.com/build/agents-window/agent/agents-window). The latest release is Desktop 3.34 (2026-12-10) ([changelog](https://grok.com/product/build/changelog)). **Open Agents Window** and **Open IDE** switch between the two windows, and both can stay open.

| Dimension | What it does |
| --- | --- |
| Session model | **Run in** picks This Mac, New worktree or Cloud, and SSH hosts also work ([worktrees](https://docs.grok.com/build/agents-window/configuration/worktrees)). A session moves between cloud and local in both directions. `/multitask` runs queued requests as parallel subagents, and `/best-of-n` exists ([subagents](https://docs.grok.com/build/agents-window/subagents)). In **Projects**, a coordinator agent plans the work and hands it to worker agents ([projects](https://docs.grok.com/build/agents-window/agent/projects)). |
| Layout and panes | A sidebar, the chat, and a right panel with tabs: files, changes, canvases, PRs, browsers and terminals. Full screen swaps the chat for a floating prompt bar ([3.4](https://www.cursor.com/changelog/3-4)). A tiled layout shows several agents at once and is kept between sessions ([3.1](https://cursor.com/changelog/3-1)). |
| Transcript | Three tool-call densities: Compact, Balanced and Detailed. `Enter` queues a message and `Cmd+Enter` force-sends it. `/side` or `/btw` opens a side chat whose result is pulled back with an @-mention ([3.11](https://cursor.com/changelog/side-chat)). **Restore Checkpoint** undoes a whole turn. |
| Permissions | Three run modes ([run modes](https://docs.grok.com/build/agents-window/agent/security/run-modes)). **Auto-review** runs allowlisted calls and runs other commands in an OS sandbox (Seatbelt on macOS, Landlock and seccomp on Linux). What can't be sandboxed goes to an LLM classifier. Plain-English allow and block rules live in `permissions.json`. The other modes are Allowlist and Run Everything. |
| Plan and tasks | Plans open in editable tabs with export ([3.1](https://cursor.com/changelog/3-1)). **Build in Parallel** runs the plan steps that don't depend on each other as subagents and keeps dependent steps in order ([3.3](https://cursor.com/changelog/05-07-26)). Question cards have Skip, which sends the answers picked so far. |
| Diff review | Review is per file only: stage, unstage and revert. Staff send users to the Editor for per-change Keep and Undo ([forum](https://forum.cursor.com/t/when-using-agents-window-should-approve-undo-diffs-be-visible-and-actionable-in-the-files-tab-and-other-questions/160526)). `/agent-review` at Quick or Deep depth leaves AI line comments, each with **Fix** ([agent review](https://docs.grok.com/build/agents-window/agent/agent-review)). The docs show no line comments written by the user. |
| Attention | Sidebar grouping by Status gives a **Needs Attention** section for approvals, questions, plans and unseen results ([forum](https://forum.cursor.com/t/agents-approval-window/170388)). The Dock badge counts unseen activity. An iOS app can reply to local agents ([remote control](https://cursor.com/changelog/remote-control-local-agents)). |
| PR and CI | A **Pull Requests** tab per agent with Description, Reviews (inline and top-level threads), Commits and Changes, plus reviewer status. **Split PRs** takes a snapshot and proposes independent or stacked PRs for approval ([3.3](https://cursor.com/changelog/05-07-26)). **Mark folder as viewed** came in 3.33. `/autopilot` hands a PR to a cloud agent until it is ready to merge. |
| Keyboard | `Cmd+N` new chat, `Cmd+[` and `Cmd+]` previous and next chat, `Shift+Tab` rotates modes ([shortcuts](https://docs.grok.com/build/agents-window/reference/keyboard-shortcuts)). `Cmd+K` searches every transcript and `Cmd+F` the open one. `Cmd+/` switches model by name. |
| Editor link | It is the same app in two windows, and **Open IDE** opens the workspace in the editor. The Agents Window has its own file viewer with LSP. Per-hunk review and extensions stay in the editor ([docs](https://docs.grok.com/build/agents-window/agent/agents-window)). |

**Better than the ADE:**

- **Auto-review run mode.** Commands that are not allowlisted run in an OS sandbox instead of asking, and a classifier judges the rest. This means fewer prompts without broad "Always" rules.
- **Build in Parallel from a plan.** The plan's independent steps fan out to subagents, with no side sessions started by hand.
- **Worktree setup file.** `.cursor/worktrees.json` holds setup commands per OS, so `.env` is copied and `npm ci` runs.
- **AI review before the PR.** `/agent-review` leaves line comments with **Fix** on local changes.
- **Split PRs.** One large session diff becomes several stacked PRs, each small enough to review.
- **Reviewing others' PR comments in the window.** Inline threads, reviewer status and Mark folder as viewed.
- **Transcript search across all sessions** (`Cmd+K`) through a local index.
- **Resume after quit.** Local agents carry on after a restart, and a pending approval shows again.

**Where the ADE leads:** per-hunk Keep and Undo in the agent window itself, the user's own line comments sent as one batch, any ACP agent rather than one harness, and approval scopes per card (Once, This session, Always) with command-prefix rules.

## Google Antigravity App (was Agent Manager)

Antigravity went the opposite way from the ADE: the Agent Manager left the IDE and became its own app. It leads on things the agent produces other than code (plans, walkthroughs, screenshots) and on commenting on them. The Agent Manager [launched](https://antigravity.google/blog/introducing-google-antigravity) on 2025-11-18 as a second window of the IDE. In [Antigravity 2.0](https://antigravity.google/blog/introducing-google-antigravity-2) (2026-05-19) it became the separate **Antigravity App**, and its only link to the IDE is an **Open IDE** button for the whole project. The current version is App v2.40.0 (2026-12-11) ([changelog](https://antigravity.google/docs/changelog/)).

| Dimension | What it does |
| --- | --- |
| Session model | Each conversation belongs to a **Project**, which can span several folders or repos. Local or New worktree is chosen per conversation, and New worktree makes one worktree per checkout ([Projects](https://antigravity.google/docs/projects/)). The environment can be This Computer, an SSH host (since v2.33.0, 2026-11-17) or cloud Remote Agents. Conversations can be [forked](https://antigravity.google/docs/fork/). |
| Layout and panes | A sidebar of projects and conversations, grouped by status with a Pinned section by default since v2.39.0. Each conversation has an **Overview panel** (Cmd+Opt+O) that lists its subagents, background tasks, goals, documents, artifacts, links, modified files and uploads. A tabbed side panel holds artifacts, diffs, terminals, subagent chats and browser tabs, and can split ([side panel](https://antigravity.google/docs/side-panel/)). |
| Transcript | Edits, commands and reads between replies fold into one row with a summary. Parallel subagent launches fold into one row, and each subagent opens as its own tab. Queued messages have Send Now. `/btw` opens a side question. The model can be switched mid-turn ([cheat sheet](https://antigravity.google/docs/cheatsheet/)). |
| Permissions | Three presets: Request Review (the default; commands run in a terminal sandbox without asking), Auto and Turbo. Under the presets are Deny, Ask and Allow rules such as `command(git)`, `read_url(domain)` and `mcp(server/tool)`, and each project can override the preset. On the approval card the user can **edit the target to widen the grant**, for example from a file to its folder ([Permissions](https://antigravity.google/docs/permissions/)). Approval cards dock above the composer, so typing can continue. |
| Plan and tasks | Planning and Fast modes. `/plan` writes an Implementation plan artifact with a **Proceed** button, and a Plan Review Policy setting chooses Always Ask or Always Proceed ([plan](https://antigravity.google/docs/implementation-plan/)). The agent keeps a live Task list and ends with a **Walkthrough** document that can embed screenshots and recordings ([walkthrough](https://antigravity.google/docs/walkthrough/)). **/goal** refuses early stops until each deliverable has evidence ([goal](https://antigravity.google/docs/commands/goal/)). |
| Diff review | Review scopes are Uncommitted, Branch and **Agent Edits**, and any turn's "N files changed" card filters Review to that turn ([review changes](https://antigravity.google/docs/review-changes/)). Actions are per file only. Per-hunk Accept and Reject exist only in the IDE. **+** in the gutter adds a line comment, and comments collect in a chip sent with the next message. Commit can have the agent write the message, with Amend and Push alongside. |
| Attention | Sidebar status icons show Action required, Working and Unread. A conversation also shows as needing attention when one of its subagents waits. There is Mark All as Read, an Only Unread filter, and sound settings. No banner appears for a chat already in view. |
| PR and CI | PR links show as live status pills with hover cards, and the Overview panel lists the conversation's PRs (v2.33.0). No checks view or auto-fix was found. |
| Keyboard | Cmd+K searches conversations. Opt+↑/↓ moves to the previous or next conversation, and Cmd+Opt+[ and ] jump between turns. Opt+Enter accepts a waiting step. `c` comments on selected text and Cmd+L quotes it into the composer. Every key can be remapped. |
| Editor link | **Open IDE** opens the project in the separate Antigravity IDE ([choosing a surface](https://antigravity.google/docs/learn/choosing-a-surface/)). The two share sign-in and `.agents/` settings. No shared sessions are documented. |

**Better than the ADE:**

- **Comments on any artifact, not only diffs.** The user can highlight plan text, draw a box on a screenshot or select text in an HTML artifact. The comments go out with the next message or with Proceed, so the plan can be steered before any code is written ([screenshots](https://antigravity.google/docs/screenshots/)).
- **A plan gate with a stated policy.** Always Ask or Always Proceed tells the user in advance whether the agent will stop after planning.
- **Walkthrough document.** A summary the user can keep and comment on, with screenshots of UI changes. A wrap-up card scrolls away; this document stays.
- **Overview panel.** One index per session of everything it produced, including background tasks with Cancel.
- **Approval card with an editable target**, so a grant can be widened before clicking Allow, plus sandbox-first presets.
- **`/goal`.** No early stop until each deliverable has evidence. Useful for unattended runs.
- **Projects that span several folders**, with a worktree for each checkout and permission presets per project.
- **Review details.** The Agent Edits scope, any earlier turn as a review filter, and an agent-written commit message with Amend and Push.

**Where the ADE leads:** file, line and hunk links into the IDE in the same process (Antigravity opens only the whole project); per-hunk Keep and Undo in the agent window; PR checks and Auto-fix; any ACP agent instead of one harness; the worktree cap with a snapshot before removal.

## Zed agent panel and ACP

Zed keeps the agent inside the editor window: no second window and no PR UI. It leads on sandboxing, permission rules and running agents that have no ACP support. Current stable is [Zed 1.32.0](https://zed.dev/releases/stable) (2026-12-09). [Parallel Agents](https://zed.dev/blog/parallel-agents) (2026-04-22) added a Threads Sidebar with three thread types: Zed's own agent, external ACP agents, and [Terminal Threads](https://zed.dev/blog/terminal-threads) that run any CLI.

| Dimension | What it does |
| --- | --- |
| Session model | Many threads in one window, each with its own agent and history ([parallel agents](https://zed.dev/docs/ai/parallel-agents)). External agents install from the ACP Registry ([external agents](https://zed.dev/docs/ai/external-agents)). A worktree is optional per thread. A `create_worktree` task hook runs setup with `ZED_WORKTREE_ROOT` set. Archiving the last thread on a worktree saves its Git state and deletes it, and restoring the thread brings it back. A thread can span several repos. |
| Layout and panes | An opt-in Agentic layout puts the Threads Sidebar and Agent Panel on the left and moves Project and Git to the right. Threads are grouped by project. Diffs, terminals and files are ordinary editor panes. |
| Transcript | Tool calls appear as cards, and subagent cards open full screen. Any past message can be edited and resubmitted. A queued message can be edited, sent now, or switched to Steer, which interrupts at the next step (Zed's own agent only) ([agent panel](https://zed.dev/docs/ai/agent-panel)). **New From Summary** starts a fresh thread from a summary of the current one. |
| Permissions | Regex rules in this order: `always_deny`, then `always_confirm`, then `always_allow`. Chained commands are split and each part is checked, and `rm -rf` of the root or home is blocked by built-in rules ([tool permissions](https://zed.dev/docs/ai/tool-permissions)). Shell and fetch run in an OS sandbox by default since 1.14 (2026-08-05), and `.git` is never writable. An escalation card grants hosts, write paths or an unsandboxed run, for once, this thread or always ([sandboxing](https://zed.dev/docs/ai/sandboxing)). |
| Plan and tasks | Zed's own agent has no plan tool ([tools](https://zed.dev/docs/ai/tools)). Markdown plans and subagent display for ACP agents came in [1.31.0](https://zed.dev/releases/stable/1.31.0) (2026-12-02). |
| Diff review | `ctrl-shift-r` opens Review Changes, a multibuffer with accept and reject per hunk. The same controls can appear inline in ordinary editors. Checkpoints were removed in 1.27 (2026-11-04), so the advice now is to reject edits or use Git. |
| Attention | OS notification or sound when the thread is out of view, and a waiting dot in the sidebar. Sleep is blocked while an agent works. Terminal Threads raise attention on the terminal bell. There is no Needs-you group and no "next waiting" key. |
| PR and CI | None in the editor ([git](https://zed.dev/docs/git)). Review moved to [Delta](https://zed.dev/blog/delta-public-beta), a separate app in public beta since 2026-09-16. In Delta a review is a subthread with an isolated copy of the worktrees and the original agent's context. |
| Keyboard | `cmd-alt-j` toggles the sidebar, `cmd-f` searches threads, `ctrl-tab` opens a recent-thread switcher, `shift-backspace` archives, `cmd-alt-/` opens the model picker. |
| Editor link | **Follow** makes the editor jump to each file the agent touches. `@` mentions files, symbols, diagnostics, branch diffs and earlier threads. |

**Better than the ADE:**

- **OS sandbox for agent shell and fetch, with scoped escalation.** An approval stops a command before it runs, and a sandbox limits what an approved command can do.
- **Deny-first rules with chained-command parsing.** The ADE is already safe here, because it remembers a compound command only as its exact text. Splitting would mean fewer prompts, and deny rules would add a hard stop.
- **Terminal Threads.** Any CLI agent or long job becomes a sidebar entry, with attention from the terminal bell. This covers agents with no ACP support.
- **Worktree setup hook** that runs before the agent starts.
- **One thread across several repos.** In ACP this is `additionalDirectories`.
- **New From Summary**, a cheap way out of a long context that is neither a fork nor a rewind.
- **Importing an agent's own CLI sessions** into the thread list, through `session/list` and `session/resume`.
- **Follow mode** in the real editor while the agent works.

**Where the ADE leads:** a PR pane with checks and Auto-fix; diff scopes, Mark as reviewed and file rewind backed by Local History (Zed dropped checkpoints); Needs-you triage and a next-waiting key; Run, Problems and Preview panes; side sessions that report back.

### ACP: where the protocol is going and what Editora's client handles

The protocol matters more to Editora than Zed's UI does, because Editora is an ACP client. ACP v1 is stable. v2 has been in [Preview](https://agentclientprotocol.com/protocol/v2/migration) since 2026-11-20 and is opt-in. Editora is not on the [clients list](https://agentclientprotocol.com/overview/clients). The "Editora today" column comes from a `git grep` of `src/main/java` on `feat/ade` for each method name, 2026-12-12.

| ACP feature | Status ([updates](https://agentclientprotocol.com/updates)) | Editora today | Why it matters |
| --- | --- | --- | --- |
| `elicitation/create` (form and URL) | Stable 2026-07-22 | Not handled | Protocol route to gap G2 (multiple-choice questions) for every ACP agent |
| `session/list`, `session_info_update` | Stable 2026-03-09 | Not handled | Import sessions an agent started outside Editora |
| `session/resume` | Stable 2026-04-22 | Handled | Replaces `session/load` in v2 |
| `session/close`, `session/delete`, `session/set_title` | Stable 2026-04 to 2026-12-09 | Not handled | Archive and rename that reach the agent |
| `session/set_config_option` (model, effort, speed) | Stable 2026-06-24 to 2026-11-26 | Not handled; `session/set_mode` is used | Modes become a config option; `set_mode` is removed in v2; effort is gap G10 |
| `plan_update` with `planId` and Markdown plans | Stable 2026-11-20 | Not handled | Feeds the Plan pane from any ACP agent |
| `subagent_update` | Stable 2026-11-20 | Handled | Required of every client in v2 |
| `additionalDirectories` | Stable 2026-06-01 | Not handled | Sessions that span several repos |
| `$/cancel_request` | Stable 2026-06-29 | Not handled | Cancels one slow request without stopping the turn |
| `session/fork`, `session/rewind` | Unstable (2026-12-10) and draft (2026-12-11) | Not handled | Protocol route to gap G6; rewind does not restore files, so Local History still matters |
| v2: client `fs/*` and `terminal/*` removed | Preview | Editora serves `fs/*` only (corrected 2026-12-13; see [ade-acp-v2.md](ade-acp-v2.md)) | The biggest change for Editora: it offers MCP servers instead, so the windowless-edit and Local History paths must move to MCP |
| v2: turn state via `state_update`, prompts queue mid-turn | Preview | n/a | Steering (gap G4) becomes the protocol's job |

## Emdash and the agent-agnostic orchestrators

Emdash is strongest on the dull work that makes a fresh worktree usable: setup scripts, ignored files copied in, a port range per task. [Emdash](https://emdash.com/classic) (now called Emdash Classic) is an Apache-2.0 Electron app for macOS, Windows and Linux. The latest release is [v1.2.19](https://github.com/generalaction/emdash/releases/tag/v1.2.19), from 2026-12-10. It runs any of [35 agent CLIs](https://emdash.com/docs/providers), each task in its own worktree, either locally or over SSH. Since [2026-11-05](https://emdash.com/blog/whats-next-for-emdash), new work goes into a team and cloud "Emdash 2.0" that is only in early access.

| Dimension | What it does |
| --- | --- |
| Session model | A task is one worktree on its own branch. It starts from a branch, an [issue or a PR](https://emdash.com/docs/tasks), or runs with no worktree at all. One task can hold several conversations, and they can use different agents. Best-of-N was dropped in the v1 rewrite ([v1 beta post](https://emdash.com/blog/public-v1-beta)). |
| Layout and panes | A task sidebar whose rows show +/−, PR state and time. The task area has tabs for conversations, terminals, files, diffs and a browser, which can be split. A right sidebar holds Changes, Files and Conversations, and there is a terminal drawer and a Zen Mode ([shortcuts](https://emdash.com/docs/keyboard-shortcuts)). |
| Transcript | Two modes, chosen per agent. TUI runs the raw CLI in a terminal, optionally inside tmux so it survives a restart. Chat is Emdash's own ACP transcript, with a queue, image paste and export. Queued messages can be edited or sent now ([v1.2.18](https://github.com/generalaction/emdash/releases/tag/v1.2.18)). Subagents open as read-only tabs. |
| Permissions | A "permission band" above the composer shows each provider's own options, and Emdash never answers them itself ([ACP runtime](https://github.com/generalaction/emdash/blob/main/agents/architecture/acp-runtime.md)). In TUI mode, an auto-approve flag can be set per provider. |
| Plan and tasks | Tasks can come from 12 trackers, including Linear, Jira, GitHub, GitLab and Notion. The issue appears as an editable context pill in the prompt ([Issues](https://emdash.com/docs/issues)). Cron [Automations](https://emdash.com/docs/automations) run a prompt in a new worktree. There is no kanban board. |
| Diff review | Sections for Changed, Staged and Pull Requests, in unified or split view. Stage, unstage and discard work per file, and the modified side can be edited. Commit, Commit & Push and Commit & Create PR are buttons ([Diff view](https://emdash.com/docs/diff-view)). Line comments are attached to the chat through the @ menu. There is no per-hunk accept or undo. |
| Attention | Hooks report working, waiting and done for about 20 CLIs. Notifications come as OS banners, custom sounds and a tray icon. Clicking a notification opens that conversation. A resource monitor shows CPU and memory per agent, and a Usage page shows Claude and Codex limits. |
| PR and CI | A PR section with Files, Commits and Checks. Draft PRs, merging from the app (with a confirmed bypass of branch protection) and GitLab MRs. Checks refresh only when the tab opens ([CI checks](https://emdash.com/docs/ci-checks)). No auto-fix. |
| Keyboard | ⌘K palette, with every key rebindable. ⌘⌥↑/↓ moves to the next or previous task, ⌘T opens a new conversation, ⌘D puts a conversation in a right split, ⌘J opens the terminal drawer, and ⌘L opens the prompt Library. |
| Editor link | A built-in [file editor](https://emdash.com/docs/file-editor) with LSP: hover, definition, references and diagnostics. ⌘O opens the project in a detected external app. Opening at a given line or hunk is not documented. |

**Better than the ADE:**

- **Project lifecycle file.** `.emdash.json` holds setup, run and teardown scripts and is committed to the repo ([project config](https://emdash.com/docs/project-config)). Without setup, a new worktree has no installed dependencies.
- **Copy ignored files into new worktrees.** `preservePatterns` brings `.env` and similar files into each new worktree. Most apps will not start without them.
- **A port range per task.** Each task gets 10 ports and `EMDASH_TASK_*` variables, so parallel dev servers do not clash.
- **Start from an issue.** Pick a tracker issue and its text becomes an editable pill in the prompt.
- **Raw TUI per agent as a fallback.** Agents with no ACP support still run, and their status comes from hooks.
- **Sessions that survive quitting the app**, through tmux.
- **Resource monitor and worktree disk view.** With many agents running, CPU, memory and disk become the limits.
- **Prompt library (⌘L)** for asks you repeat.

**Where the ADE leads:** links into a full IDE at a file, line or hunk; per-hunk Keep and Undo with Local History behind them; one approval card for every agent; the Plan and Tasks panes, the wrap-up card and side sessions that report back.

**The rest of the field:**

- [Conductor](https://www.conductor.build/docs/) (Mac only, v0.105.0) keeps the flow minimal: diff, PR, merge, archive.
- [Orca](https://github.com/stablyai/orca) (MIT) moves a conversation between [chat and terminal](https://orca.dev/docs/agents/native-chat) in place. It also has an orchestrator agent that starts worker agents, and bots triggered from Slack, Linear and GitHub.
- Superset, now [Paradev](https://github.com/superset-sh/superset), gives agents a CLI, an MCP server and skills so they can drive the app itself.
- [GitKraken Kepler](https://www.gitkraken.com/kepler) has the one view none of the others has: a kanban of tasks by agent state, and a live Agent Graph of turns, tool calls and subagents.

## Ideas for the ADE

Twelve ideas are worth adopting. None is in round 1, the built ADE or the G1–G20 gap list as they stand. Ideas that several products share rank first. Cost: S is under a day, M is one to three days, L is longer. The "Relation" column says where an idea touches known work.

### Adopt

| Rank | Idea | Seen in | Cost | Relation |
| --- | --- | --- | --- | --- |
| 1 | **Worktree setup per project.** A committed file with setup and teardown commands, globs of ignored files to copy (`.env`), and a port range per session passed in as variables. It runs before the agent's first turn. Today the ADE names ignored files only when a worktree is removed. | Cursor, Zed, Emdash | M | New. Without it many projects will not build in a fresh worktree. |
| 2 | **ACP elicitation** (`elicitation/create`, form and URL modes) as the question card. | ACP stable 2026-07-22 | M | Closes G2 for every ACP agent, not only Claude Code. Build G2's card on it. |
| 3 | **ACP config options** (`session/set_config_option`) for mode, model, effort and speed, in place of `session/set_mode`. | ACP stable 2026-06-24 | S–M | Delivers G10 (effort) and is needed for v2, which removes `set_mode`. |
| 4 | **A plan for ACP v2.** Client `fs/*` and `terminal/*` are gone, so the client offers MCP servers instead. Turn state arrives as `state_update`, and `session/load` is replaced by `session/resume`. | ACP v2 Preview 2026-11-20 | Plan S, work L | New. Editora's windowless edits and Local History hang on `fs/write_text_file` today. |
| 5 | **Comments on the plan and on screenshots**, sent with the next message or with Proceed. Also a **plan gate policy** (Always ask or Always proceed) shown in settings. | Antigravity | M | Extends round-1 item 9 (plan card actions) to images and the Browser pane's screenshots. |
| 6 | **Search across every transcript**, not just the open one. | Cursor `Cmd+K`, Zed, Antigravity | M | Extends G9, which covers navigation inside one transcript. |
| 7 | **Any earlier turn as a Diff filter.** Clicking a turn's "N files changed" opens the Diff pane on that turn only. | Antigravity | S | Small extension of the Last turn scope. |
| 8 | **Session overview.** One list per session of everything it produced: subagents, background tasks (with Cancel), PRs, links, files changed, uploads. | Antigravity | M | Covers round 1's "configurable session rail", which was set aside for later. |
| 9 | **AI review before the PR.** A Review action runs a reviewing agent over the session's changes, and its findings land as Diff-pane comments with **Fix**. | Cursor `/agent-review` | M | New. Reuses review comments and the Diff pane. |
| 10 | **Start a session from an issue.** Pick a GitHub or GitLab issue, and its text becomes an editable context chip, with the branch named after the issue. | Emdash, Kepler | M | New. The Forge layer already reads issues. |
| 11 | **Sandbox for agent commands.** Run commands in an OS sandbox (bwrap or Landlock on Linux, Seatbelt on macOS, AppContainer on Windows) and ask only to escalate: a host, a write path, or unsandboxed. | Cursor, Zed, Antigravity | L | New. Three of four products default to it, and it cuts prompts without broad Always rules. ACP agents run their own commands, so it reaches only the Editora Agent and Claude Code's own sandbox setting. |
| 12 | **Resource and disk view.** CPU and memory per running agent, and disk used per worktree with stale ones removable. | Emdash | S–M | Fits the worktree cap and the LSP slot tiers. |

### Adopt later

- **Build in Parallel** from a plan: independent steps go to side sessions and report back (Cursor). It builds on side sessions and Plan operations.
- **Split PRs:** one session's changes as several stacked PRs after a snapshot (Cursor).
- **Terminal sessions** for agents with no ACP support: the raw CLI in a terminal, with status from hooks or the terminal bell (Zed, Emdash).
- **New From Summary:** a fresh session seeded with a summary of the current one (Zed).
- **Import an agent's own sessions** through `session/list` (Zed).
- **Follow mode:** the IDE window jumps to each file the agent touches (Zed).
- **Editable approval target:** widen a file grant to its folder on the card (Antigravity).
- **Walkthrough document** at the end of a task, kept and commentable (Antigravity). It may grow out of the recap.
- **`/goal`** that refuses early stops without evidence (Antigravity; Codex in round 1).
- **A turn running at quit carries on after restart**, with a pending approval shown again (Cursor, Emdash through tmux). Check first what the ADE does today; chats resume, but a running turn may not.
- **Splitting chained commands for rules:** check each part of `a && b` against the rules (Zed). The ADE is already safe: `PermissionScopes.commandPrefix` gives compound commands no prefix, so only that exact text is remembered. This would only mean fewer prompts.

### Skip

- **Cloud agents, coordinator agents, mobile apps, bots, Delta-style PR replacement** (Cursor, Zed, Orca, Antigravity). Same reason as round 1: they need hosted infrastructure.
- **A kanban of sessions by state** (Kepler). The sidebar's status grouping already carries it.
- **A prompt library** (Emdash). Skills (G19) cover it.
- **Best-of-N** (Cursor). As in round 1, several sessions on worktrees give the same result by hand.

## Sources and limits

Each product's pages were opened on 2026-12-12. Most docs pages carry no date, so the dates given are release and blog dates.

- **Cursor / Grok Build:** [Agents Window docs](https://docs.grok.com/build/agents-window/agent/agents-window), [Grok Build changelog](https://grok.com/product/build/changelog) (3.31 to 3.34), [Cursor changelog](https://cursor.com/changelog), [Cursor 3 post](https://cursor.com/blog/cursor-3), [run modes](https://docs.grok.com/build/agents-window/agent/security/run-modes), [worktrees](https://docs.grok.com/build/agents-window/configuration/worktrees), [subagents](https://docs.grok.com/build/agents-window/subagents), [keyboard shortcuts](https://docs.grok.com/build/agents-window/reference/keyboard-shortcuts). Releases 3.6 to 3.30 are folded away on the changelog and were not read. Diff review and Needs Attention details come from replies by Cursor staff on the vendor forum. The rename is shown by the banner on cursor.com and the redirect of its docs. One press report says the window was rewritten; that is unverified.
- **Antigravity:** [changelog](https://antigravity.google/docs/changelog/) (App v2.0.1 to v2.40.0), [Projects](https://antigravity.google/docs/projects/), [Permissions](https://antigravity.google/docs/permissions/), [Review changes](https://antigravity.google/docs/review-changes/), [side panel](https://antigravity.google/docs/side-panel/), [Antigravity 2.0 post](https://antigravity.google/blog/introducing-google-antigravity-2). The launch-era Agent Manager pages now return 404, so they were read as Wayback Machine copies from 2025. Whether the App and the IDE share conversations is not documented.
- **Zed and ACP:** [agent panel](https://zed.dev/docs/ai/agent-panel), [parallel agents](https://zed.dev/docs/ai/parallel-agents), [sandboxing](https://zed.dev/docs/ai/sandboxing), [stable releases](https://zed.dev/releases/stable) (1.27 to 1.32), [ACP updates](https://agentclientprotocol.com/updates), [v2 migration](https://agentclientprotocol.com/protocol/v2/migration), and the RFDs for [fork](https://agentclientprotocol.com/rfds/session-fork), [rewind](https://agentclientprotocol.com/rfds/session-rewind) and [elicitation](https://agentclientprotocol.com/rfds/elicitation). How Zed draws ACP plans was not confirmed, nor whether its diff review comments shipped.
- **Emdash and the others:** [Emdash docs](https://emdash.com/docs), [changelog](https://emdash.com/changelog), [GitHub releases](https://github.com/generalaction/emdash/releases) to v1.2.19, [project config](https://emdash.com/docs/project-config); [Conductor docs](https://www.conductor.build/docs/), the [Orca](https://github.com/stablyai/orca) and [Paradev](https://github.com/superset-sh/superset) READMEs, and the [Kepler](https://www.gitkraken.com/kepler) page.
- **Editora ADE:** the `feat/ade` docs (`ade-plan.md`, `ade-worktrees.md`, `ade-sessions.md`, `ade-ccd-gaps-2026-12-11.md`, `ade-ux-comparison-2026-12.md`) and a `git grep` of `src/main/java` for each ACP method and for `PermissionScopes.commandPrefix`. Nothing was run in the app.

The four products were researched by separate agents working from vendor pages. Every cell links to the page it came from.
