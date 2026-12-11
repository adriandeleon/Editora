# ADE: the agent sessions window

The ADE (Agentic Development Environment) is Editora's second window profile. It is a session-first window: a
sessions sidebar, the open chat's transcript and composer, and one side pane. It runs in the same process as the IDE
windows and over the same services. The IDE's AI Agent panel stays as it is: the ADE is a second UI for the same
chats. Why it exists, and what was decided before it was built: [ADR 0023](../decisions/0023-ade-window-profile.md).

Status: alpha, built on the `feat/ade` integration branch, not yet merged into `master`. The milestones and their
state are in [ade-plan.md](../ade-plan.md). This page describes what is built and the rules it keeps. The design and
build notes for each part are in the milestone docs it links to.

| Doc | What it holds |
| --- | --- |
| [ade-plan.md](../ade-plan.md) | Goals, milestones M1–M6, decisions, risks, the companion doc index |
| [ade-ui-design.md](../ade-ui-design.md) | The visual design, keys and the Pauta rules the window must meet |
| [ade-launch.md](../ade-launch.md) | `--ade`, Start with, opening one window from the other, `ade-state.json`, the quit rule |
| [ade-sessions.md](../ade-sessions.md) | The sidebar, the composer, New session, chats with no IDE window, one chat in both windows |
| [ade-transcript.md](../ade-transcript.md) | `AdeTranscript`, the second view of a chat's transcript |
| [ade-side-panes.md](../ade-side-panes.md) | The pane host, the stripe, the `tool.ade*` commands, the panes |
| [ade-worktrees.md](../ade-worktrees.md) | A worktree per session (making, failure paths, removal) and each chat's own change sets |
| [ade-m2-project-services.md](../ade-m2-project-services.md) | Per-folder project services: design, decisions, what was built |
| [ade-lsp-memory-2026-12.md](../ade-lsp-memory-2026-12.md) | What language servers cost per worktree, and the caps built from it (`LspSlots`) |
| [ade-browser.md](../ade-browser.md) | A Preview pane and browser tools for the agent (CDP, later WebDriver BiDi for Firefox): the plan, and as built: the engine and process (B1), the Preview pane (B2), the agent's tools (B3) |
| [ade-autofix.md](../ade-autofix.md) | Plan: Auto-fix, watching a chat's pull request for failed checks, conflicts and review comments, and waking the chat to fix them |
| [ade-side-sessions.md](../ade-side-sessions.md) | Plan: an agent's subagents as folded cards (ACP child sessions), and side sessions started from a chat, nested under it, reporting back. As built: A1 (subagents' model and plumbing), S1 (catalog), S2 (`AdeSideSessions`, `AdeSideNoteCard`, the sidebar's families), S3 (`AdeSessionTools`, `McpChats` and the chat token, the start card, waking the parent) |
| [ai.md](ai.md) | The transcript model, `AgentSession` and the session catalog, from the IDE's side |
| [ade-review-2026-12.md](../ade-review-2026-12.md), [ade-smoke-2026-12.md](../ade-smoke-2026-12.md), [ade-pauta-audit-2026-12.md](../ade-pauta-audit-2026-12.md) | The correctness review, the first platform smoke test, the Pauta audit |

## The pieces

```
IDE windows (MainController, one per project)       ADE window (AdeController, one per app)
  AgentCoordinator ─ AgentPanelView                   AdeSessions ─ AdeSessionList, AdeTranscript, AdeComposer
        │  each runs AgentSession(s)                        │  runs AgentSession(s) in AdeChatPlace
        └──────────────┬────────────────────────────────────┘
                       │
   com.editora.session: TranscriptModel (n views), SessionCatalog (sessions/index.json)
   com.editora.project: ProjectServicesRegistry ─ ProjectServices per folder (Git, headless LSP, tests, diagnostics)
   app-wide: SharedConfig, settings, keymap, MCP server + McpWindowRouter, the agent registry
```

| Package | What lives there |
| --- | --- |
| `com.editora.ade` | `AdeController`, the window itself, and `AdeOpener`, the `ui.AdeWindowOpener` service that opens one. Nothing else. It depends on `ui`; `ui` never names it. |
| `com.editora.ui` | `AdeWindow` (the window as `ui` holds it, with the `Host`, `Content`, `Panes` and `Echo` interfaces between the window and what fills it), `AdeWindowOpener` (the service `ade` provides), `AdeWindows` (the window manager's side), `AdeSessions` (and the classes it is split into, listed in [ade-sessions.md](../ade-sessions.md)), `AdeSessionList`, `AdeComposer`, `AdeNewSessionDialog`, `AdeChatPlace`, `AdeHistoryRecorder`, `AdeTranscript`, `AdePanes`, `AdePane`, `AdePlanPane`, `AdeTasksPane`, `AdeChrome`; on the shared side `AgentSession`, `WindowlessMcpBridge`, `WindowlessWriters`, `HeadlessLspSetup` |
| `com.editora.session` | `TranscriptModel`, `TranscriptView`, `TranscriptEvent`, `SessionCatalog`, `SessionRecord`, `LegacySessionImport`, `CatalogChats`; `SessionCatalogs`, the per-process catalog kept with `SharedConfig` (no JavaFX controls; the Chats rows are a `javafx.base` `ObservableList`) |
| `com.editora.project` | `ProjectServicesRegistry`, `ProjectServices`, `ProjectDiagnostics`, `TestRunTracker`, `ProjectFileWriter`, `ServedText` (no `ui` imports) |
| `com.editora.config` | `AdeWindowState` (`ade-state.json`), `Settings.startWithOf`; `SharedConfig.kept` and `awaitAtQuit`, where the session catalog is kept and waited for (config does not name `session`) |
| `com.editora.browser` | The ADE's browser ([ade-browser.md](../ade-browser.md#as-built-b1)): `BrowserEngine`, the CDP engine over the JDK's WebSocket, the Chromium process, and `ChatBrowsers`, one tab per chat; a tab's screencast, input and history (B2); `BrowserTools`, the agent's seven `browser_*` tools on its chat's tab, with the loopback-and-folder rule and the tab's navigation guard (B3, [as built](../ade-browser.md#as-built-b3)), which `mcp.McpBrowsers` reaches on the first browser call. No `ui` or `mcp` imports; the window calls in, through static hooks that make nothing before a first use |
| `ui.AdePreviewPane` (+ `AdePreviewFrames`, `AdePreviewKeys`) | The Preview side pane ([ade-browser.md](../ade-browser.md#as-built-b2)): the shown chat's browser tab drawn from its screencast, with an address row, sizes, empty states, and the user's mouse, wheel, keys and input-method text sent back; "The agent is using this page" with Stop while a browser tool call runs (B3). `AdePaneHost.browsers()` gives it the app's `ChatBrowsers` |

The session pieces live in `com.editora.ui` because `AgentSession` and `AgentCoordinator` are package-private there.

### No package cycles

`ArchitectureTest` fails when a dependency closes a cycle between top-level packages. The ADE adds none:

- **`ade` → `ui` only.** `AdeController` uses `ui`'s chrome (`AdeChrome`, `CommandPalette`, `MessageLog`,
  `OverlayHost`, `Themes`), so `ui` must not name `ade`. `ui` holds the window as a `ui.AdeWindow`, which
  `AdeController` implements; the `ui.Ade*` classes use `AdeWindow.Content`, `.Panes`, `.Echo`, `.Place` and
  `AdeWindow.paneCommand`. `AdeWindows` gets a window from the `ui.AdeWindowOpener` service, which `ade.AdeOpener`
  provides: `module-info.java` registers it (`uses`/`provides`) for the module path and the jlinked app, and
  `META-INF/services/com.editora.ui.AdeWindowOpener` for the class path (the fat jar, the tests).
  `AdeWindowOpenerTest` checks that the two agree. `AdeWindows` looks the service up when the first ADE window is
  asked for, so an IDE-only launch loads nothing more than before.
- **`session` → `config`, not back.** The catalog's code depends on `agent` (transcript events carry `AcpJson`
  records) and `io` (`AtomicFileWrite`), which reach `config`. So `SharedConfig` does not own the catalog:
  `session.SessionCatalogs.of(shared)` keeps one per `SharedConfig` through `SharedConfig.kept`, and registers its
  wait for queued writes with `SharedConfig.awaitAtQuit`. `SharedConfig.shutdown` runs that wait where it always
  waited for the catalog: after the HTTP Client's saves, before the history's last ones and the writer's
  (`SessionCatalogsTest`).

## Launch and Start with

`App.launchWindows(args, startWith)` decides which windows a launch opens. It is pure.

- With `--ade`, the ADE opens. The IDE opens too only for an explicit IDE request (`App.explicitIdeRequest`): files,
  `--new-file`, `--diff-ui`, `--single-window` or an agent request.
- Without `--ade`, the **Start with** setting decides: `ide` (the default), `ade` or `both`. It is stored as
  `startWith` in `settings.json` (schema 209). An unknown value reads as `ide` (`Settings.startWithOf`).
- A second `editora --ade` is forwarded to the running instance through `SingleInstance`. The running build must
  advertise `windows=ade` (`SingleInstance.Needs.ADE`). An older build would acknowledge the launch and open nothing,
  so the launch starts its own instance instead.
- Window ▸ Open ADE (`window.openAde`) in the IDE and Show IDE Window (`ade.showIde`) in the ADE use the same chord.
  The ADE registers `window.openAde` as an alias that shows the IDE.

Details and the full argument table: [ade-launch.md](../ade-launch.md).

## The window: `AdeController`, `AdeWindow`, `AdeWindows`

**`AdeController`** is one ADE window. It builds the header (menu, title, Alpha pill, Show IDE), the three-column
split, the stripe, and the status bar with its echo area. It has its own `CommandRegistry` and key dispatcher over
the app's one keymap, so the IDE's chords mean the same here. It also keeps the window's size, place and column
widths (`fit`, `place`, `dividers`), and runs the `tool.ade*` pane commands. It knows nothing about agents. It
implements `ui.AdeWindow`, which is all `ui` knows of it. What it shows comes through two interfaces nested there:

- **`AdeWindow.Content`**: the sidebar, the centre column, the title and `place()` of the chat shown (its folder
  and project: the title bar, the header and Show IDE window follow them, not the launch project), the commands
  (`register`), the Session menu rows, the panes, `mayClose()` and `dispose()`. `AdeSessions` implements it.
- **`AdeWindow.Panes`**: the pane column, the stripe and which pane is on screen. `AdePanes` implements it.

What the window asks of the app (show the IDE, UI zoom, quit, "I closed") goes through `AdeWindow.Host`.

**`AdeWindows`** is `WindowManager`'s side of the ADE. It is the only class an IDE launch could load that names
`AdeWindow` types in a way that makes the verifier load them (see [Invariants](#invariants-and-the-tests-that-guard-them)).
`WindowManager` creates it the first time an ADE window is asked for (`WindowManager.openAde`). It opens the window
through the `AdeWindowOpener` service (found with `ServiceLoader` on first use) and holds the one ADE window per
app. Its `Host` builds the `AdeSessions` (`content()`) and forwards `closed` to `WindowManager.adeClosed`.
`AdeWindows.showLiveChat` brings the ADE forward on a chat it runs. `WindowManager.ade()` returns the open window, as
an `AdeWindow`, or `null` (tests cast it to `AdeController` through `FxWindowFixture.ade()`).

The window's chrome (menus in the title bar or the system menu bar, the echo area, the Message Log, the Command
Palette, UI zoom) is the IDE's, through `AdeChrome`. Its Pauta audit: [ade-pauta-audit-2026-12.md](../ade-pauta-audit-2026-12.md).

## Sessions and where they run

A chat is an **`AgentSession`**. It owns the ACP client and session, the `TranscriptModel`, the inbox drain, the
file read and write rules, and its permission requests. It knows no panel. What it needs from where it runs comes
through **`AgentSession.Place`**:

- the host and `Ops`;
- a lifecycle executor, where the agent process is started off the FX thread;
- the write-protected config folder and attachment reading;
- `show` and `shown`;
- the `busyChanged`, `started`, `activity` and `ended` hooks.

The full contract: [ai.md, "The agent session"](ai.md#the-agent-session).

There are two kinds of place:

| Place | Where | What it gives the session |
| --- | --- | --- |
| `AgentCoordinator`'s own place | An IDE window | The window's buffers, panel, menu and status bar. `AgentCoordinator.session()` is the panel's chat and records into the window's change sets; `startSession()` starts more chats in the same window, with no panel, each with change sets of its own. |
| `AdeChatPlace` | The ADE, with no IDE window | Settings, echo area, dialogs and the trust prompt from the ADE window. The chat's folder is its root. A file an IDE window shows goes to that window's buffer (`WindowManager.bufferAnywhere`); a closed file is read and written on disk, with a Local History copy first (`AdeHistoryRecorder`). |

`AdeSessions` holds the ADE's chats; `AdeChatLifecycle` opens, resumes, sends to, moves and lets go of them, behind
the window's one `disposed` guard. Its `AdeChatOwner` (`AdeChatPlace.Owner`, one per window, shared by every chat)
owns the window's lifecycle executor (`ade-agent-lifecycle`) and sends what a chat reports back to `AdeSessions`
(`AdeChatOwner.Events`).

**One chat, one agent.** A chat that an IDE window runs live is shown in the ADE from that window's own session
(`WindowManager.liveIdeChat`, matched by ACP session id). Both windows show the same `TranscriptModel`, and a prompt
typed in the ADE goes through `AgentCoordinator.sendPrompt`. The other way round, `AgentCoordinator.resumeSession`
first asks `WindowManager.showLiveChatElsewhere`: the IDE window or the ADE that runs the chat comes forward, and no
second agent starts.

**Permissions.** A request belongs to the `TranscriptModel`. Every view shows it, the first answer wins
(`settlePermission`), and the other views show it answered.

## The catalog

`SessionCatalog` (`<config dir>/sessions/index.json`) is the one list of chats. The ADE's sidebar and the IDE
panel's Chats list both read it (decision 7):

- `AdeSessions` observes the catalog (`AdeSessionRecords`), so a change from any window shows in every ADE window.
- `SessionCatalogs.chats` gives every IDE window one list, mapped to `AgentSessionHistory.Entry` rows by
  `CatalogChats`.
- The IDE adds and touches its chats with `AgentOpsHost.rememberSession`, and renames and deletes them with
  `renameInCatalog` and `forgetInCatalog`.
- `agent-sessions.json` is still written as a mirror for a downgrade. Nothing reads it for a list.

The record's fields, the legacy import and the corrupt-file handling: [ai.md, "The session catalog"](ai.md#the-session-catalog).
The ADE's use of it: [ade-sessions.md](../ade-sessions.md#the-catalog-is-the-list).

## Project services (M2)

`ProjectServicesRegistry`, owned by `WindowManager` (`projectServices()`), hands out **leases** on one
`ProjectServices` set per canonical folder (`toRealPath`). A git worktree is a folder of its own, with its own set.

- `ProjectServices` builds its parts on first use: `git()` (a `GitService` whose command log is a multicast),
  `lsp()` (a headless `LspManager` set up by `HeadlessLspSetup`), `diagnostics()` and `tests()` (`TestRunTracker`).
- **Who holds a lease:**
  - An IDE window with a local project, from `MainController.setWindowContext`. `GitCoordinator.adoptProjectServices`
    then runs the window's Git through the folder's service.
  - An ADE chat while its Editora Agent runs. `AdeChatPlace`'s `editorBridge()` takes the lease through
    `AdeChatOwner.folderBridge`, and `Place.ended` releases it.
- `live(folder)` answers without creating a set. The MCP router uses it, so an outside client never creates one.
- With no IDE window, the agent's tools reach the folder through `WindowlessMcpBridge`. `WindowManager.sessionBridge`
  wraps it in a router that sends a file an IDE window shows to that window. The deepest folder wins. Writes go through
  `ProjectFileWriter` (built by `WindowlessWriters`): a stale-read check, a Local History copy, then an atomic write.
- The tools that need a window (`Tool.NEEDS_WINDOW`: debugging, Spring, `propose_edit`, `show_file`, …) are not
  offered with no window. `SystemPrompt` has a windowless variant.
- Every other agent gets Editora's MCP server (`editora mcp --root <folder>`), and the server keeps running with only
  the ADE open, owned by no window: [ade-sessions.md, Editora's tools](../ade-sessions.md#editoras-tools).

Design, decisions and the step-by-step build: [ade-m2-project-services.md](../ade-m2-project-services.md). Still open
there: the startup A/B on an app image, one Local History recorder instead of two, and the Tests window as a view over
`TestRunTracker`.

## Side panes (M4)

The right-hand column shows one pane at a time, chosen from a stripe of eight buttons
(`AdeWindowState.PANES`: Diff, Plan, Tasks, Terminal, Files, Run / Test, Problems, PR). Each pane has a
`tool.ade<Pane>` command.

- **The window decides which pane shows.** It runs the `tool.ade*` commands and keeps the choice in `ade-state.json`.
- **`AdeSessions` decides which chat the panes follow** (`AdePanes.followChat`, with the chat's transcript,
  folder, session and record).
- **Only the pane on screen listens to the chat.** A pane is built the first time it shows.
- **The folder panes follow the chat's folder** (its worktree, else its project): Terminal, Files, Run / Test and
  Problems (`AdeFolderPane`). They reach the app only through `AdePaneHost` (`AdePaneServices`): folder-service
  leases, Open in IDE on the IDE window for that folder, shells. A hidden pane holds no listener, watcher or lease.

All eight are built. The Diff pane came with M5's worktrees ([ade-worktrees.md](../ade-worktrees.md)) and the PR pane
with M6. Current state: [ade-side-panes.md](../ade-side-panes.md).

## State and the quit rule

- **`ade-state.json`** (`AdeWindowState`, store `ConfigSchema.ADE_STATE`) keeps the window's place, size, column
  widths and visibility, and the pane shown. It is separate from the IDE's `session.json`.
  - It is read off the FX thread when the ADE first opens (`SharedConfig.readAdeStateAsync`).
  - It is clamped by `AdeWindowState.sanitize`.
  - It is written atomically when the window closes and when the app quits with it open (`saveAdeForQuit`;
    `Platform.exit` sends no close request).
- **The quit rule.** The app quits when the last window of either kind closes. The IDE side still uses JavaFX's
  implicit exit. The ADE side calls `WindowManager.adeClosed`, which quits when `WindowManager.quitsWhenWindowCloses`
  says so (no IDE window and no restore pending).
- **Closing the ADE** asks first when turns are running (`Content.mayClose`). **Quit** ends every chat's agent without
  asking, as the IDE does. The ADE's Quit runs the IDE's `app.quit` when an IDE window is open, so the unsaved-changes
  prompt still applies.

## Threading and lifecycle

- **FX thread** for the window, `AdeSessions`, `AgentSession` and `TranscriptModel`. The transcript model is confined
  to one thread, like the views it feeds.
- **Agent processes start off the FX thread**, on the place's lifecycle executor: one per IDE window, and
  `ade-agent-lifecycle` for the ADE. What an agent sends is applied on the FX thread at most once a frame (the
  session's `PacedDrain`).
- **The catalog's ordered write chain.** Every catalog change, the IDE's and the ADE's, is a task given to
  `SessionCatalogs.of(shared).run(Consumer<SessionCatalog>)`.
  - Tasks run one at a time, in order, off the FX thread. A find-then-add never races another, and a status change
    never lands before the add it refers to.
  - A failed task is logged, and the next one runs.
  - `SharedConfig.shutdown()` waits up to two seconds for the tasks still queued.
  - `SessionCatalog` itself is thread-safe. Its observers are called on the writing thread, and a UI hands the list
    to the FX thread with `Platform.runLater`.
- **Leases.** `ProjectServicesRegistry` is thread-safe: a window acquires on the FX thread, a session from its worker.
  - Every `acquire` is paired with one `Lease.close()`: the window's close, or the chat's `Place.ended` (Stop,
    archive, a new agent).
  - When the last lease closes, the set waits `IDLE_CLOSE` (10 minutes) before it closes; an `acquire` in that time
    cancels the close.
  - Language servers stop on their own 3 minutes after their last document closes, while leases are still held.
  - Heavy language servers (jdtls, Kotlin, Metals, and pyright on 2,000 or more Python files) share one cap for the
    whole process, every window's and every folder's managers alike (`LspSlots`): 1–6 run at once and 1–3 index from
    scratch at once, by RAM and cores. One over the cap waits in line with a status line, and an idle one is stopped
    at once to make room ([lsp-and-dap.md](lsp-and-dap.md#heavy-server-slots-ade)).
  - `closeAll()` runs at quit.
- **`ade-state.json`** is read off the FX thread before the window is built and written atomically (`ConfigWriter`).
- **The browser** (`ChatBrowsers`) is one process per app, made on the first `tab(chatId)`, never at launch. `tab`
  blocks while the browser starts, so it is called off the FX thread. `chatEnded` (archive, delete, idle release)
  and `endAll` (the ADE window's close) do not block. Its idle timer, 10 minutes, runs on its own daemon thread, and
  `ProcessRegistry` ends its tree at quit.

## Invariants and the tests that guard them

| Invariant | Guarded by |
| --- | --- |
| An IDE-only launch loads no `com.editora.ade` class, no `ui.AdeWindow`, `AdeWindowOpener` or `AdeWindows`, no `SessionCatalogs` and no `com.editora.browser` class, and does not read or write `ade-state.json`. Only `AdeWindows` names ADE types in a way the HotSpot verifier must load: a method that hands an `AdeWindows.Host` to `AdeWindowOpener.open` loads both types when it is verified, even if it never runs. | `AdeClassesNotLoadedTest` (child JVM, `-Xlog:class+load`) |
| No ADE package closes a package cycle: `ade` → `ui` and `session` → `config` only. | `ArchitectureTest` (guard) |
| The `AdeWindowOpener` provider is registered in `module-info.java` and in `META-INF/services`, and the two agree. | `AdeWindowOpenerTest` |
| `com.editora.project` does not depend on `com.editora.ui`. | `PackageDependencyTest` (guard) |
| Which windows a launch opens, for every argument and Start with value. | `AppAdeArgsTest`, `StartWithSettingTest` |
| `--ade` is forwarded only to a running build that opens the ADE. | `SingleInstanceTest` |
| The quit rule, for every close order. | `AdeWindowFxTest` |
| `ade-state.json`'s shape is pinned to its schema version; its values are clamped, and the window fits its screen. | `StoreShapeGuardTest` (guard), `AdeWindowStateTest`, `AdeControllerLayoutTest` |
| One chat in two views stays in step; the first answer to a permission wins. | `AgentTwoViewsFxTest`, `AdeTranscriptFxTest` |
| N sessions per window, each with its own agent. | `AgentTwoSessionsFxTest` |
| A chat runs with no IDE window, with a Local History copy before a closed file changes. | `AdeSessionsFxTest`, `AdeHistoryRecorderFxTest` |
| A live chat never gets a second agent. | `AdeChatResumedFromIdeFxTest` |
| Catalog writes are ordered, one record per chat, and drained at quit. | `SessionCatalogWritesTest`, `SessionCatalogTest`, `SessionCatalogMigrationTest` |
| The IDE's Chats list and the ADE's sidebar show the same catalog. | `AgentChatsCatalogFxTest`, `CatalogChatsTest`, `AgentLatestChatTest` |
| A folder has one set of services. A window adopts the set a session holds, and joins its language servers. | `ProjectServicesRegistryTest`, `ProjectServicesGitFxTest`, `LspSharedLocalServerFxTest`, `ProjectServicesLspFxTest` |
| A chat's lease is taken once and released when its agent ends. | `AdeSessionsFxTest` |
| At most the cap of heavy language servers run, and of cold indexes, across all managers; a shared server holds one slot; a waiter starts when a slot frees. | `LspSlotsTest`, `LspSlotsFxTest` |
| An agent completes a turn on a folder no window has: read, edit, diagnostics, tests. The window-only tools are not offered. | `WindowlessAgentTurnFxTest`, `WindowlessToolsTest`, `WindowlessMcpBridgeFxTest`, `McpWindowlessRoutingFxTest`, `ProjectFileWriterTest`, `TestRunTrackerTest` |
| The browser starts on first use only; a chat's tab closes when the chat is archived, deleted or released; the window's close, 10 idle minutes and the quit end the process tree; a crash is reported and the next use restarts it. | `AdeBrowserHooksFxTest`, `ChatBrowsersTest`, `ChatBrowsersChromeTest` (real headless Chromium, skipped without one) |
| An ADE chat's agent is offered Editora's MCP server, with its folder, at `session/new` and resume (none when off, none for the Editora Agent); with only the ADE open the server runs, its calls reach the folder's windowless bridge, and idle release ends the relay. | `AdeEditoraToolsFxTest`, `McpWindowRouterTest`, `McpStdioTest`, `McpConnectCommandTest` |
| Only an ADE chat's relay (`--chat`) is offered the browser tools, on the chat's own tab; they open only loopback pages, files in the chat's folder and sites the user opened, and the tab's guard stops a redirect, link or window to anything else; a page's text comes back as data in the tool result, never in the server's instructions; a password field is refused; the user's Stop ends a call. | `BrowserToolsTest`, `McpBrowserToolsTest`, `AdePreviewPaneFxTest`, `BrowserToolsChromeTest` and `AdeBrowserToolsFxTest` (real headless Chromium, skipped without one) |
| Only the pane on screen follows the chat; the pane choice is kept. | `AdePanesFxTest`, `AdeSidePanesFxTest` |
| The folder panes follow the chat's folder, open in the IDE window on it, and a hidden one holds no listener, watcher or lease. | `AdeFolderPanesFxTest`, `AdeSidePanesFxTest` |
| Every keymap chord names a command an IDE window registers. So the ADE-only commands (`ade.*`, `tool.ade*`) have no default chords yet. | `CommandSweepFxTest` |

## In flight

M1–M5 and the M3 follow-ups from the UX comparison are on `feat/ade`; so are M6's PR pane, user guide and
translations. What is left is in the fix plan of the [full review of 2026-12-10](../ade-full-review-2026-12-10.md)
(section 5):

- **The transcript log** (B16): `sessions/<id>.jsonl`, a read-only view of a closed chat, find and search.
- **M6's gate:** a clean Pauta audit, a green smoke test on Linux, macOS and Windows, and the dogfood check.

The first run with AI off (`AdeFirstRun`: the Turn on AI card, Start waiting for AI, the agents found here) came with
the review's B6; composer parity, the prompt queue and the context meter (B7–B9) came with its composer pass.

## Where to start reading

1. [ADR 0023](../decisions/0023-ade-window-profile.md) for why, then [ade-plan.md](../ade-plan.md) for the shape and
   the milestones.
2. `ui/AdeWindow`, `ui/AdeWindows` and `ade/AdeController`: how the window opens and what it asks for (`Host`,
   `Content`, `Panes`).
3. `ui/AdeSessions`: the window's content and what each side shows; `ui/AdeChatLifecycle`: opening, resuming,
   sending and letting go of chats; `ui/AdeSessionRecords`: the catalog. Their parts (`AdeChat`, `AdeSides`,
   `AdeChatOwner`, `AdeAttention`, `AdeChatActions`, `AdeSessionPr`, `AdeHeaderActions`, …) are listed in
   [ade-sessions.md](../ade-sessions.md).
4. `ui/AgentSession` (the `Place` interface) and `ui/AdeChatPlace`: how a chat runs with no IDE window.
5. `session/TranscriptModel` and `session/SessionCatalog`: the shared, pure state.
6. `project/ProjectServicesRegistry` and `ui/WindowlessMcpBridge`: what an agent uses on a folder no window has.
7. `AdeSessionsFxTest` and `WindowlessAgentTurnFxTest`: the two end-to-end tests that show the whole path.
