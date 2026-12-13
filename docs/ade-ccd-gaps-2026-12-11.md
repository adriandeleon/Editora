# ADE vs Claude Code Desktop: what is missing, 2026-12-11

Compared `origin/feat/ade` at **`5146f5833`** (Merge PR #2344, UI/UX fix batch F6) with Claude Code Desktop, the Code
tab, as of 2026-12-11. Only Claude Code Desktop (CCD) is compared here. The five-product matrix is section 2 of
[ade-uiux-review-2026-12-11.md](ade-uiux-review-2026-12-11.md). This file adds what that matrix does not cover:
features CCD gives its agent and its user that have no row there, and how far each one is from the ADE today.

**Method.** The ADE side comes from the user guide (`user-docs/guide/ade.md`), `docs/ade-plan.md`, its companion docs,
and searches of the code at `5146f5833`. The ADE was not run for this pass. The CCD side comes from using CCD itself
and from the tools CCD offers its agent (task list, wrap-up box, panes, sessions, sidebar, browser, terminal, PR
watch, settings). Paths are under `src/main/java/com/editora/`.

**Ids.** G1–G20 are gaps, ranked by what a CCD user would miss first. **Size** is a rough guess: S up to two days,
M up to a week, L longer. A gap with the note **→ review** is already in the UI/UX review's ranked list and is here
only to keep the ranking whole.

## 1. Summary

The ADE matches CCD on most of what CCD users see every day: the sessions sidebar with status marks and Needs you,
worktree per session and the ways back, side sessions that report to their parent, split view, mode/model chips,
plan usage, the prompt queue, rewinding files, subagent cards, the PR pane, the Preview browser, notifications and
keep-awake. In several places it goes further than CCD: Keep and Undo per hunk with Local History behind them, the
Problems and Run panes, any ACP agent, and file links that open a real IDE.

What is missing falls into four groups:

1. **The end of the loop.** Auto-fix watches but does not act (G1). The recap box can only reply or show a pane, and
   the ADE has no plain Commit (G3).
2. **Ways for the agent to talk back.** It cannot ask a multiple-choice question (G2), its images never show (G5), and
   it has almost no tools for the window itself (G7).
3. **Turn control.** No steering a running turn (G4), and no rewinding or forking the conversation itself (G6).
4. **Reach.** No chats on remote machines (G8), and several smaller gaps in the transcript, sidebar, terminal,
   browser, settings and worktrees (G9–G20).

Suggested order: G1 (planned already), then G2 and G3 together (small, daily friction), then G5 (the browser tools
already take screenshots nobody sees). G4 and G6 are possible for Claude Code sessions: the CLI takes a message mid-
turn and can resume at a message or fork.

## 2. Gaps

### G1. Auto-fix only watches · M · → review

- **CCD:** with Auto-fix on, the session is woken on a failed check, a merge conflict or a review comment, fixes it,
  commits and pushes. Auto-merge can be turned on for the PR.
- **ADE:** AF1 (`autofix/AutofixPoll`, `AutofixEvents`) and AF2 (`ui/AdeAutofix`, `AdeAutofixSwitch`, #2337) are
  merged. The guide says Auto-fix "only reads". No auto-merge switch at all.
- **To do:** AF3 (the wake, safety, caps) and AF4 (UI) of [ade-autofix.md](ade-autofix.md); an auto-merge switch on
  the PR pane, off by default, using `gh pr merge --auto`.

### G2. The agent cannot ask a multiple-choice question · S–M

- **CCD:** `AskUserQuestion` shows one to four questions, each with two to four options (one marked recommended),
  multi-select, an "Other" field, and optional previews per option. The answers go back as the tool's result.
- **ADE:** `claudecli/ClaudeCli.java:237` launches Claude Code with `--disallowed-tools AskUserQuestion`: "the panel
  has no way to answer it" (line 211). The agent falls back to asking in prose, and the user types the answer.
- **To do:** a question card in the transcript, built on the permission card's layout (↑ ↓ Enter Esc already work
  there), answered through the same `--permission-prompt-tool stdio` path that already carries permission requests;
  then drop the flag. The IDE agent panel gets the same card.

### G3. The recap's buttons cannot act, and there is no Commit · M

- **CCD:** the next-step box under a turn offers app actions as buttons: Commit, Create PR, Merge, Fix CI, Address
  comments, Resolve conflicts, Verify, Archive, New session. The agent picks the buttons; each runs the app's own
  flow, which still asks where it should.
- **ADE:** `ui/AdeRecapAsker.java:45` allows a recap button to send a reply or show a side pane, nothing else. The ADE
  commits only inside Merge into Base, Cherry-pick and Push (`ui/AdeWaysBack*`); there is no Commit on its own with a
  drafted message.
- **To do:** a **Commit…** in the Branch menu and the palette (message drafted from the turn's recap, editable, never
  silent); let a recap button name a small allow-list of ADE commands that open a flow that asks first (Commit, Open
  PR, Merge into Base, Fix Checks, Archive, New Side Session). The guide's `editora:ask` section lists them.

### G4. No steering a running turn · M–L · → review

- **CCD:** a message sent while Claude works reaches it at its next step; the turn goes on with the correction.
- **ADE:** Send queues the prompt; **Send now** stops the turn and sends it first. Work in flight is lost.
- **Checked 2026-12-11 (CLI 2.1.332):** yes. In stream-json input mode the CLI folds a user message that arrives
  during a turn into it at the next step ("The user sent a new message while you were working: …"), and echoes it
  with `--replay-user-messages`. The ADE already runs Claude Code with `--input-format stream-json`
  (`claudecli/ClaudeCli.java:226`), so nothing stops it but `ClaudeCodeAgent` holding prompts until the turn ends.
- **To do:** for Claude Code sessions, **Send now** (and a plain Enter, when chosen in settings) writes the prompt to
  the running turn instead of stopping it; the transcript marks it *sent during the turn*. Other agents keep
  stop-and-send.

### G5. No images in the transcript · M

- **CCD:** screenshots the agent takes, pictures the user pastes and files the agent sends show inline, as images or
  file cards; rich widgets render in the transcript, and an Artifacts pane holds published pages.
- **ADE:** `session/TranscriptEvent` has no image event. Replies render Markdown images only from data URIs
  (`ui/AdeTranscript.java:1677`, `ImagePolicy.DATA_ONLY`). The agent's `browser_screenshot` result never reaches the
  user, and a prompt with a picture shows only that something was attached.
- **To do:** an image event (tool results with image content, attached pictures), shown as a thumbnail that opens
  full size; logged by reference to a file under the chat's log folder, not inline, so logs stay small.

### G6. Rewind and fork do not reach the conversation · L · → review

- **CCD:** rewind restores the files and the conversation to that prompt; a side session can start as a fork that
  inherits the whole conversation.
- **ADE:** Rewind restores files only; the agent is told what was put back. `ui/AdeSessionTools.java:79` refuses
  `context: "fork"` ("not offered yet").
- **Checked 2026-12-11 (CLI 2.1.332):** the CLI has hidden `--resume-session-at <message uuid>` (needs `--resume`),
  `--resume-drops-turn`, `--rewind-files <user message uuid>` (a standalone run with `--resume`) and the documented
  `--fork-session` (a new session id when resuming).
- **To do:** for Claude Code sessions, Rewind restarts the CLI with `--resume <id> --resume-session-at <uuid of the
  message before the rewound prompt>` so the agent forgets the rewound turns, after Editora's own file rewind (Local
  History stays the file side; `--rewind-files` is not needed). Side sessions accept `context: "fork"` by starting the
  child with `--resume <parent id> --fork-session`. Both need the stream's message uuids kept in the log.

### G7. Few agent tools for the window · M

- **CCD:** the agent keeps the task list under its message (with a one-line intro), fills the next-step box, shows a
  pane or a file at a line, renames the session, marks chapters, hands its current task to a new session, and
  proposes follow-up tasks as cards that wait up to a week for the user.
- **ADE:** the agent has `start_session`, `send_to_session` and `list_sessions`. The task list comes from the agent's
  plan updates and the recap from the `editora:ask` comment; neither is a tool.
- **To do:** `show_pane` (side pane, or a file at a line in the Files pane), `set_title`, and `propose_session` (a
  card that starts nothing until the user presses it, kept in the record until dismissed). Each is a small MCP tool
  in the session tools.

### G8. No chats on remote machines · L

- **CCD:** sessions can run over SSH on another machine, in a saved environment, or in the cloud.
- **ADE:** `ui/AdeProjects.java:231` leaves remote projects out of the sidebar; the guide says the ADE runs its chats
  on this computer. Editora already has SSH, WSL and container remotes in the IDE.
- **To do:** a plan first: the agent process on the remote side, its worktrees there, and which panes work remotely
  (the Terminal pane already does).

### G9. Transcript navigation and export · S each

- **CCD:** chapters with a floating table of contents; a view switch for how much of each step shows; export of the
  transcript; a title the app writes from the conversation, which the agent can change.
- **ADE:** none of these. "Show Every Step" from the plan was not built. The title comes from the first prompt. No
  Export (UI/UX review row 28).
- **To do:** Export (Markdown, from the existing redacted log); a verbosity switch; chapters only with G7's tools.

### G10. Effort for Claude Code · S · → review

- **CCD:** an effort level per session.
- **ADE:** the effort chip shows only for an agent that offers a reasoning level; `claudecli/ClaudeCodeAgent` offers
  none, so Claude Code chats never show it.

### G11. Sidebar arrangement · S–M

- **CCD:** sections and groups of the user's own, mark completed, drag a session into a split side, open a session
  in a split from the agent.
- **ADE:** grouping is fixed (Needs you, projects, Other folders); pin and archive only. Split opens from a command.
- **To do:** drag a row onto a split side; "mark done" that dims a row without archiving. User sections only if
  pinning proves too coarse.

### G12. The agent and the user's terminal · M

- **CCD:** the agent reads what is in the user's terminal tabs (the command they ran, its error) and can run a
  command in a new visible tab; the user can attach a terminal selection to a prompt.
- **ADE:** the Terminal pane is the user's alone; no tool reads it, and there is no "attach selection".
- **To do:** **Attach Selection to Prompt** in the Terminal pane's menu first (no agent access needed); a read-only
  `terminal_read` tool behind the same trust as the other tools.

### G13. Browser reach · M

- **CCD:** several tabs per session; dev servers started by name from a launch file, with their logs; mobile and
  light/dark emulation; a choice of the user's signed-in Chrome.
- **ADE:** one tab per chat; Run's Running section finds apps already running but starts none; sizes, but no
  colour-scheme or touch emulation; a headless own profile on purpose ([ade-browser.md](ade-browser.md)). DevTools and
  source maps are B5's open items.
- **To do:** **Start** in the Run pane for the folder's run configurations (the IDE has them); a colour-scheme toggle in
  the size list. The user's own browser stays out by design.

### G14. Settings CCD has · S

- **CCD:** branch prefix, auto-archive, keep-awake, notifications, output style, fast mode.
- **ADE:** the prefix is fixed (`ui/AgentWorktrees.java:25`, `"agent/"`); archive on merge always happens; no output
  style or fast mode. Keep-awake and the ADE's own settings arrive with F2 (#2348, open).
- **To do:** a branch-prefix setting and an archive-on-merge switch, next to F2's ADE settings.

### G15. Worktree housekeeping · S

- **CCD:** a cleanup of worktrees no session needs, and the disk space they take.
- **ADE:** a cap per project and a question on archive or delete; no bulk **Clean Up Worktrees…** and no size shown.

### G16. One folder per chat · M

- **CCD:** a session can be given more folders to work in.
- **ADE:** a chat has one folder (its worktree, or its project). Claude Code's `--add-dir` would carry a second one.

### G17. Per-chat MCP servers · S

- **CCD:** shows which connectors (MCP servers) a session has, their state, and turns them on and off per session.
- **ADE:** one switch for Editora's MCP server; the agent's other servers are not listed.

### G18. Composer folder choice and first-run screen · → guide's "Not there yet"

Already listed in the guide: choosing project folder or new worktree in the composer with a branch list, and the
first-run screen with recent projects.

### G19. Skills and plugins · → review

The agent's skills show only as `/` commands; CCD suggests and installs plugins and skills (review row 15).

### G20. Hooks and UI mods · n/a for now

CCD runs hooks around tool calls and lets the user add UI mods (themes, panels, a status line). Editora's plugin API
is the place for this; "plugin-contributed ADE panes" is already under Later in [ade-plan.md](ade-plan.md).

## 3. Left out on purpose

Per the plan's non-goals: cloud sessions, Remote Control and phone notifications, scheduled tasks and loops, and an
editable Files pane. G8 is the one non-goal this file argues to revisit, since Editora already has remotes.

## 4. Decisions

adl asked on 2026-12-11 for every gap to be fixed while away from the keyboard, so these were taken as recommended,
**for adl to confirm**:

1. **Order:** batches by file ownership, at most four building at once. Wave 1: G2 + G10 (Claude Code CLI: the
   question card, effort), G3 (Commit and recap actions), G7 + G9 (agent window tools, export, verbosity, chapters,
   titles), G5 (images). Wave 2: G4 + G6 (CLI check, then steering, conversation rewind, fork), G11 + G15 (sidebar,
   worktree housekeeping), G12 + G13 + G16 + G17 (terminal, browser, folders, MCP servers), G14 (settings, after
   #2348), G18 (composer folder choice, first-run screen), G8 (a plan only). G1 goes on with its own Auto-fix session
   (AF3, AF4). G19 and G20 wait.
2. **G3:** yes. A recap button may open Commit, Open PR, Merge into Base, Fix Checks, Archive and New Side Session;
   each opens the same flow as its menu entry, which asks first. Nothing runs without that question.
3. **G4 / G6:** checked: the CLI supports both (section 2); build them for Claude Code sessions.
4. **G8:** a plan now ([ade-remote.md](ade-remote.md), docs only); no code before adl reads it.
5. **G14:** a branch-prefix setting only if nothing finds agent worktrees by the prefix; otherwise the prefix stays
   fixed and the reason goes in this file.

## 5. Progress

Every batch PR goes against `feat/ade`; each lists its own decisions under "Decisions (recommended, adl to
confirm)" and flags the 10 machine-translated catalogs for native review.

| Gap | Batch | PR | State |
| --- | --- | --- | --- |
| G1 | Auto-fix AF3, AF4 | #2353, #2359 | AF3 merged; AF4 open |
| — | Base test fix (AF3 race in `AdeAutofixScenarioFxTest`) | #2364 | open, merge first |
| G2, G10 | Claude Code CLI | #2362 | open |
| G3 | Commit and recap actions | #2366 | open |
| G4, G6 | Steering, rewind, fork | #2370 | open, carries #2362 |
| G5 | Images | #2363 | open; perf A/B to re-run on a quiet machine |
| G7, G9 | Agent window tools, transcript | #2369 | open |
| G11, G15 | Sidebar, worktrees | #2365 | open |
| G12, G13, G16, G17 | Reach | #2361 | open |
| G14, G18 | Settings, composer folder, first run | #2368 | open |
| G8 | Remote chats (plan) | #2352 | [ade-remote.md](ade-remote.md), decisions for adl |
| G19, G20 | Skills and plugins, hooks and UI mods | — | waiting, as decided |
