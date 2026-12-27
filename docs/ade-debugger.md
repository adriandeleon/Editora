# ADE: debugging from the ADE window (design, 2026-12-13)

Status: design only, nothing built. adl took all twelve decisions as recommended on 2026-12-13
([Decisions](#decisions)); phase 1 can start. This is T1 of [ade-ide-tools.md](ade-ide-tools.md) (the plan's PR #2398),
where adl took D1 as recommended: **the ADE debugs on its own**, through a per-folder debugger leased like LSP and its
own Debug pane, and an IDE window open on the folder owns the debug session. That reopens M2's decision 4 and
finding 5 ("DAP stays per window", [ade-m2-project-services.md](ade-m2-project-services.md)), so no code was
written before adl read this doc and answered the [decisions](#decisions).

**Goal.** A session in the ADE can debug its folder (its worktree, else its project) with no IDE window: the user
from a Debug pane, a failed test or a run configuration, and the agent with the same debug tools it has in an IDE
window. The debugger is the one the IDE has. It is not a second, smaller one. That keeps adl's goal of a debugger on
par with the big IDEs: the ADE gets the IDE's adapters, launches and breakpoints, and shows them in fewer, simpler
views.

**Exit (T1).** From an ADE chat with no IDE window, on `samples/debug/java`, `samples/debug/python` and
`samples/debug/node`: the user debugs a failed test from the Run pane, stops at a breakpoint the IDE window set
earlier, steps and reads the variables; the Editora Agent and a Claude Code chat each run `debug_test`, read the frame
and stop. No adapter, debug thread or lease exists before the first debug action. IDE startup and typing are
unchanged in the A/B.

Paths below are relative to `src/main/java/com/editora/`. Line numbers are master at `9f2f8aff6`.

## Summary of the findings

1. **`DapManager` is less tied to a window than its callers.** It is built on one `LspManager`
   (`ui/MainController.java:426`) and reaches the UI through four setters: the `Listener` sink
   (`dap/DapManager.java:115`, set at `:476`), an FX callback wrapper (`:434`), a breakpoints supplier (`:481`) and the
   program terminal (`:672`). Every one of them is set by `DebugCoordinator`. The adapters, launches, stepping,
   evaluation and hot code replace live below that line, in `dap/`, and have no window state.
2. **The model of a stopped program is the panel.** What an agent reads (`debugState`, the stop and start stamps) is
   `DebugPanel.snapshot()` (`ui/DebugPanel.java:559`, read at `ui/WindowMcpBridge.java:1226-1260`). With no panel
   there is no state to read. The ADE needs a model below the panel, and that is the main piece of new code.
3. **Breakpoints are half in buffers.** A session gets "open buffers' live breakpoints merged with the session's
   closed-file ones" (`ui/DebugCoordinator.java:2413`). The closed-file half already comes from `BreakpointStore`,
   re-anchored to the file's text off the FX thread (`ui/ClosedFileBreakpoints.java:53`, `:65`, called at
   `ui/DebugCoordinator.java:2455`). With no window every file is closed, so a folder's debugger can use that half
   alone. `ClosedFileBreakpoints` has no FX imports and can move out of `ui`.
4. **The agent's debug tools drive the window's commands.** `debug_test` opens the file at the line and runs
   `test.debugAtCaret` (`harness/DebugTools.java:115`, `:119`). `debug_step` and `debug_stop` run `debug.*` commands
   (`:183-195`, `:216`). None of that exists without a window, so `Tool.NEEDS_WINDOW` hides all five tools
   (`harness/Tool.java:42-52`). External agents (Claude Code, Codex) get only `debug_state` from the MCP catalog
   (`mcp/McpToolCatalog.java:340`), which answers `INACTIVE` with no window.
5. **Starting a test under the debugger is per language and caret-based.** Java reruns the test through the build tool
   with the JVM suspended, then attaches (`ui/TestRunCoordinator.java:875`, `test/TestDebug.java:57`, attach through
   `Ops.attachDebugger` at `ui/TestRunCoordinator.java:108`). Python calls `startPythonTest`
   (`ui/PythonDebugLaunch.java:287`). Node finds the test at the caret (`ui/DebugFileLaunch.java:355`, `:365`). The
   pure parts (`TestDebug.debugTaskArgs`, `JsLaunch.testArgsAt`, `JavaTestScanner.targetAt`) take text and a line and
   are reusable. `TestRunTracker.run(file, line, wholeClass)` already does the same derivation for a windowless run.
6. **The M2 seams fit.** `ProjectServices` builds each service on first use (`project/ProjectServices.java:105-233`).
   Its headless `LspManager` already loads the java-debug bundle "so a window that joins a jdtls the agent started can
   still debug" (`ui/HeadlessLspSetup.java:53`). A Java session pins its jdtls with `LspManager.retain`
   (`lsp/LspManager.java:2273`, taken at `dap/JavaLaunches.java:845`), which works for a headless manager as it does
   for a window's.

## 1. Today, from the code

### 1a. How a debug session lives in an IDE window

| Piece | Where | Window or UI state it captures |
| --- | --- | --- |
| `DapManager` | Built once per window as a field, `new DapManager(lspManager)` (`ui/MainController.java:426`). A second session of the same window comes from `newSession()` (`dap/DapManager.java:418-420`), which shares the window's `DapSettings`: adapter locations, exception choices and the breakpoints supplier (`dap/DapSettings.java:14`, `:70`). One manager debugs one session. | **UI sink:** `Listener` (`:115-230`), "implemented by the controller / Debug panel; all calls arrive on the FX thread". **FX:** results go back through `fx()` → `Platform.runLater` (`:471-474`) and `callbackWrapper` (`:431-436`). **Chooser:** `MainClassPicker` (`:109-112`) shows QuickOpen when several main classes match. **Terminal:** `setProgramTerminal` (`:672`), wired to the window's terminal (`ui/MainController.java:1412`). |
| Sessions of a window | `DebugSessions` (`ui/DebugSessions.java`), at most `MAX_SESSIONS = 8` (`:18`). `DebugCoordinator` makes one with `sessions.focused().dap.newSession()` (`ui/DebugCoordinator.java:973`). | `setUp` (`ui/DebugCoordinator.java:635-642`) gives each session's manager the coordinator's listener behind an `inSessionProxy` (`:637`), an FX callback wrapper that runs each reply "as that session's" (`:638`), the code-replace notices (`:639`), and `collectBreakpoints` (`:641`). |
| `DebugCoordinator` | `ui/DebugCoordinator.java:92`, 5,023 lines. Built with the window's `CoordinatorHost`, `DapManager`, `LspManager`, `LspCoordinator` and `Ops` (`:678`). | Everything else is the window's: the `DebugPanel`, the gutter gate per buffer (`:1635`), the execution line and inline values in a buffer (`execHighlightBuffer`, `ServerInlineValues`, `:394-397`, `:684`), hover, before-launch steps on their own `RunService` (`:370-382`), and `Ops` (`:95-343`: tool window, keymap chords, run configurations, build-tool trust). |
| `DebugPanel` | `ui/DebugPanel.java:107`, 4,811 lines, a `ToolWindowContent`. | Threads, stack, variables, watches, console and breakpoints views. It is also the only model of a stopped program: `snapshot(maxRows)` (`:556-559`) is what `WindowMcpBridge.debugState`, `debugStops` and `debugStarts` read (`ui/WindowMcpBridge.java:1226-1260`). |
| The debugged program | `dap/Debuggee.java:35` runs it on its own `RunService` when Editora starts it (`runInTerminal`). | None: output and exit code go back through the manager. `RunService` is one process per instance (`run/RunService.java:74`) and UI-free. |
| Java under jdtls | `DapManager.executeCommand` sends `vscode.java.*` through the manager's `LspManager` (`dap/DapManager.java:439-445`). A Java session takes `lsp.retain(file)` so jdtls is not evicted under it (`dap/JavaLaunches.java:845`, `dap/JvmSessions.java:486`; released at `dap/DapManager.java:2572`, `:2626`). | `retain` pins the server session itself, "so a window sharing it sees it too" (`lsp/LspManager.java:2279`). `heldByDebug` and `afterDebugSessions` (`:2294`, `:2310`) put off a jdtls restart until no debug session runs in it. |
| Hot code replace | `dap/HotCodeReplace.java`, `DapManager.applyCodeChanges` (`dap/DapManager.java:3005`), modes `AUTO`, `MANUAL`, `OFF` (`:2929`). | Triggered by a buffer save: `JavaCodeChanges.sourceSaved(EditorBuffer)` (`ui/JavaCodeChanges.java:52-66`). |

### 1b. Where breakpoints come from

- **The store.** `SharedConfig` holds one `BreakpointStore` for the app (`config/SharedConfig.java:154`), saved to
  `breakpoints.json` (`:2519`). It is bucketed by project id: line breakpoints per file (`bucket`,
  `config/BreakpointStore.java:95`), method and field breakpoints (`members`, `:90`), exception breakpoints
  (`exceptions`, `:72`) and pinned values (`pinsBucket`, `:85`). A window reads its project's bucket
  (`config/ConfigManager.java:335-350`), keyed by the project file's name (`currentBookmarkKey`, `:492-506`). File
  keys are absolute paths (`DebugCoordinator.key`, `ui/DebugCoordinator.java:2120`).
- **The buffer.** A buffer's `BreakpointManager` holds its live breakpoints, shifted as you type.
  `restoreBreakpoints` loads them from the store when a file opens (`ui/DebugCoordinator.java:2191`).
  `persistBreakpoints` merges them back with `MarkMerge`, so another window's breakpoints in the same file survive
  (`:2124-2150`).
- **Across windows.** After a write, `breakpointsStored` (`ui/DebugOpsHost.java:384`) → `MainController.marksStored`
  (`ui/MainController.java:2008`) → `WindowManager.broadcastMarksChanged` (`ui/WindowManager.java:3116`) reaches every
  other window, whose `breakpointsChangedElsewhere` re-reads the file's set and tells its live sessions
  (`ui/DebugCoordinator.java:2163-2189`). Only windows hear this broadcast.
- **To the adapter.** On the `initialized` event the manager asks its supplier (`dap/DapManager.java:480-483`).
  `collectBreakpoints` walks the open buffers, then adds the closed files' breakpoints
  (`ui/DebugCoordinator.java:2413`).
  `withClosedBreakpoints` reads those before each start, off the FX thread (`:2441-2470`).

### 1c. How ADE chats are cut off from debugging

- **The bridge.** `McpBridge.hasWindow()` (`mcp/McpBridge.java:492`) is false for `WindowlessMcpBridge`
  (`ui/WindowlessMcpBridge.java:118`). Its `debugState` answers `INACTIVE` (`:357`) and `setBreakpoint` refuses with
  "Breakpoints need an IDE window" (`:362`). The stamps and `evaluate` keep the interface's defaults: -1 and "The
  debugger is not available" (`mcp/McpBridge.java:355-386`). `McpBridge` has no step, stop or start method: those are
  window commands.
- **The Editora Agent.** `EditoraAgent.tools(hasWindow)` leaves out `Tool.NEEDS_WINDOW` (`harness/EditoraAgent.java:98`,
  `:188`), which lists `debug_test`, `debug_state`, `evaluate`, `debug_step` and `debug_stop`
  (`harness/Tool.java:48-52`). The windowless system prompt names none of them.
- **External agents.** A Claude Code or Codex chat reaches Editora through the `editora mcp --root` relay. Its router is
  `McpWindowRouter.scopedTo(root)` (`ui/McpWindowRouter.java:362`): the calls that name no file go to the IDE window
  whose project holds the folder, else to the folder's windowless bridge. So `debug_state` already answers from the IDE
  window when one is open on the folder, and `INACTIVE` otherwise. The catalog has no other debug tool, and
  `execute_command` (which could run `debug.*`) is refused with no window.
- **An ADE chat's own router.** `SessionWindows` (`ui/McpWindowRouter.java:659`) has the windowless bridge as `home`, so
  the Editora Agent in an ADE chat sees no debugger even when an IDE window is open on the same folder.

### 1d. The M2 project services a folder debugger plugs into

- `ProjectServicesRegistry.acquire(folder, holder)` returns a `Lease`. The last lease's close schedules `IDLE_CLOSE`
  (10 minutes, `project/ProjectServicesRegistry.java:37`, `:136`, `:202-214`). `live(folder)` never builds (`:160`).
- `ProjectServices` builds `git()`, `lsp()`, `writer()` and `tests()` on first use (`project/ProjectServices.java:105`,
  `:127`, `:166`, `:188`), each from a factory the app supplies, so `project` keeps no `ui` imports
  (`PackageDependencyTest.java:130`).
- `AdePaneHost.lease(folder)` gives a pane a lease it closes when it stops showing the folder
  (`ui/AdePaneHost.java:33`). `liveServices(folder)` reads a live set without taking a lease, for badges (`:39`).
  `ideWindowOn(folder)` says whether an IDE window has the folder open (`:50`).
- `AdeIdleRelease` releases an idle chat's agent after `IDLE_DELAY_NANOS` (10 minutes) and over `LIVE_EXTERNAL_CAP`
  (6) live external agents (`ui/AdeIdleAgents.java:30`, `:36`). A chat is releasable when it is live and not busy,
  pending or viewed (`:39-43`). `release()` disposes the session (`ui/AdeIdleRelease.java:128-143`), and
  `Place.ended` then closes the chat's lease (M2 step 6).
- `AdeConfigRuns` starts a configuration with no window when its kind does not need the IDE's services (shell, Make,
  npm scripts, Node.js and Python), and says why otherwise (`ui/AdeConfigRuns.java`, class comment).

### 1e. Every UI coupling, and what the ADE does with it

| Coupling | Today | In the folder debugger |
| --- | --- | --- |
| `DapManager.Listener` (`dap/DapManager.java:115`) | `DebugCoordinator.dapListener()` (`ui/DebugCoordinator.java:2493`) behind `inSessionProxy` | `DebugModel` (new, §2b) implements it. The Debug pane and the bridge read the model. |
| `setCallbackWrapper` (`:434`) | runs each reply as its session's (`ui/DebugCoordinator.java:638`) | Not needed: one manager per session, and the model is per session. |
| `setBreakpointsSupplier` (`:481`) | `collectBreakpoints`: open buffers, then closed files (`ui/DebugCoordinator.java:2413`) | The store only, through `ClosedFileBreakpoints` moved to `dap` (§2c). |
| `setProgramTerminal` (`:672`) | the window's Terminal (`ui/MainController.java:1412`) | None. Output goes to the session's console tail (§2d). |
| `MainClassPicker` (`:109`) | QuickOpen | A configuration names its class. A bare Java file with several mains is refused with "Debug in IDE". |
| `setCodeReplaceNotices` (`:2985`) | status bar | A line in the pane's console, and the next tool result (§2h). |
| `DebugPanel.snapshot` (`ui/DebugPanel.java:559`) | the MCP state | `DebugModel.snapshot`. The window's bridge keeps reading its panel. |
| Gutter, execution line, inline values, hover | buffers (`ui/DebugCoordinator.java:1635`, `:394-397`) | Not in T1. The Files viewer shows breakpoints and the execution line once T4 has a gutter (§2c). |
| Debug a test at the caret (`ui/TestRunCoordinator.java:875`, `ui/PythonDebugLaunch.java:287`, `ui/DebugFileLaunch.java:355`) | buffer and caret | By file and line (§2f). |

## 2. Design

### 2a. The folder debugger, leased like LSP

`ProjectServices` gets one more service, built on first use as `tests()` is:

```java
public final class FolderDebugger {               // com.editora.project; one per ProjectServices
    List<DebugModel> sessions();                  // this folder's live sessions, oldest first
    @Nullable DebugModel focused();               // what the pane and the bridge act on
    DebugModel start(Launch launch, Starter who); // who: the user, or a chat id (§2g)
    void stopAll();                               // set close, app quit
    Runnable watch(Runnable onChange);            // the pane, the badge, the bridge's waits
}
```

- **The manager.** Each session is a `new DapManager(services.lsp())`: the folder's headless manager. A Java session
  then debugs inside the jdtls that the agent's tools already use, and the java-debug bundle is loaded there
  (`ui/HeadlessLspSetup.java:53`). Sessions of one folder share settings through `newSession()`
  (`dap/DapManager.java:418`).
- **The settings.** The app factory (`ui/`, as `HeadlessLspSetup` and `WindowlessWriters` are) configures the first
  manager from `Settings` as `DebugCoordinator`'s settings apply does: adapter paths, exception filters, step filters,
  Java debug settings, evaluation time limit, Python and Node paths. Settings changed while a debugger lives reach
  it when it is built again, as for the headless LSP manager (M2, "What was built").
- **The lease.** While at least one session is live, the debugger holds its own lease on the set (holder
  `"debug"`). The set's 10-minute idle close then never closes a set with a live session, and the lease goes when
  the last session ends. The jdtls pin is the existing `retain` (`dap/JavaLaunches.java:845`).
- **Threads.** `DapManager` delivers on the FX thread (`dap/DapManager.java:471-474`). That is fine: the ADE runs in
  the same JavaFX process (M2 §1). `FolderDebugger` is FX-confined like `ProjectServicesRegistry`.
- **No `ui` imports.** `FolderDebugger` and `DebugModel` live in `com.editora.project` (decision 1) and use `dap`,
  `config` and `lsp`. `PackageDependencyTest` keeps guarding it.

### 2b. A model below the panel: `DebugModel`

`DebugModel` is the UI-free state of one session, which `DebugPanel` keeps today:

- the manager's `State` (`dap/DapManager.java:64`), a start stamp and a stop stamp;
- the stopped threads and the stack of the shown one (`onStopped` hands it over already fetched, `:118`);
- the selected frame, its scopes and the variables fetched so far (`scopes`, `variables`, `:2274-2283`), never more
  than the pane or a tool asked for;
- the exception of an exception stop (`onExceptionInfo`, `:146`);
- watches (expressions, evaluated per stop);
- a console tail of the program's and the adapter's output, bounded like `BoundedLines`;
- the breakpoint statuses the adapter reported (`onBreakpointStatus`, `:143`);
- who started it (§2g).

`snapshot(maxRows)` returns what `McpBridge.DebugState` needs (`mcp/McpBridge.java:345`), so the windowless bridge
and the window's bridge answer the same shape. The IDE keeps its panel. Making `DebugPanel` a view over `DebugModel`
would remove the duplicate, but it is a refactor of a 4,800-line class. As with the Tests window and
`TestRunTracker` (M2 step 3), it is left for later and is not needed here.

### 2c. Breakpoints: one store, shared with the IDE

- **Reading.** The folder debugger's supplier reads the store's bucket for the folder (a worktree's is its chat's
  project's, decision 4) and re-anchors each file's breakpoints with `ClosedFileBreakpoints.of`, moved from `ui` to
  `dap`. It also reads the bucket's exception breakpoints and method or field breakpoints. Muted breakpoints and groups
  follow the same rules as in a window.
- **Live changes.** The store gets a change listener. `WindowManager.broadcastMarksChanged`
  (`ui/WindowManager.java:3116`) also tells the live folder debuggers, which send the file's new set to their live
  sessions, as `breakpointsChangedElsewhere` does (`ui/DebugCoordinator.java:2163-2189`). So a breakpoint set in the
  IDE window reaches an ADE session at once.
- **Writing.** The ADE writes through the same merge (`MarkMerge.withForeign`, as `persistBreakpoints` does) and then
  broadcasts to the windows with no origin window. That needs one overload,
  `broadcastMarksChanged(@Nullable MainController origin, …)`. An IDE window with the file open shows the new
  breakpoint in its gutter, and its next write keeps it.
- **Where the user sets them.**
  - In T1: the Debug pane's **Breakpoints** list (every breakpoint of the folder, with enable, remove and "Open in
    IDE"); the agent's breakpoint tools (§2g); and the IDE window.
  - With T4: the Files viewer's gutter (click to toggle; the execution line drawn there). T4 is Phase 2 of
    [ade-ide-tools.md](ade-ide-tools.md) and not built yet, so T1 does not wait for it. The gutter is the last phase
    of this plan (§5, phase 5).
  - Conditions, hit counts and logpoints set in the IDE are honoured. Editing them stays in the IDE in v1.

### 2d. Who owns a session when an IDE window has the folder open

The rule from D1: **an IDE window open on the folder owns debugging there.**

1. **Starting.** Before any start, the ADE asks `ideWindowOn(folder)` (`ui/AdePaneHost.java:50`). When it is true,
   the start goes to that window: the Run pane's Debug runs the window's own command (`test.debugAtCaret` after
   opening the file at the line, as `debug_test` does now), and the window shows its Debug tool window. The agent's
   tools go there too (§2g).
2. **Showing it in the ADE.** The Debug pane then shows **Debugging in the IDE window**, with the window's state read
   through its bridge (`WindowMcpBridge.debugState`, `ui/WindowMcpBridge.java:1226`): the state, the top frame and
   Show in IDE. Continue, Step and Stop are forwarded to the window's commands (decision 3).
3. **A window opens during an ADE session.** The ADE's live session stays with the ADE until it ends. Moving a live
   DAP session between listeners is not worth the risk. The IDE window's Debug window shows **Debugging in the ADE**
   with Show in ADE, and its debug actions on that folder refuse with that reason while the ADE's session lives. The
   next start belongs to the window.
4. **The window closes during an IDE-owned session.** The window's sessions end with it, as today. Nothing moves to
   the ADE.
5. **Breakpoints never have an owner.** Both sides read and write the one store (§2c), so both see the same set.

A worktree is its own folder, so an IDE window on the main checkout does not own a session in
`.claude/worktrees/<name>` (M2 decision 2, the deepest folder wins).

### 2e. The Debug side pane

A new side pane, **Debug** (the ninth, or the tenth once the Git pane of #2403 merges). It follows the shown chat's
folder like the other folder panes (`AdePane.follow(model, folder)`), and is free when hidden (rule 4 of
[ade-ide-tools.md](ade-ide-tools.md)).

- **Empty state** (no session on the folder): "Not debugging", with **Debug Tests** (the folder's tests under the
  debugger, as Run Tests runs them) and **Debug App** when the project has a configuration the ADE can debug
  (§2f), the empty Run pane's next actions (P7).
- **Header:** the session's name and who started it ("started by the agent", §2g), the state, and the controls:
  Continue, Step Over, Step Into, Step Out, Stop. With several sessions on the folder, a chip row picks one.
- **Threads and stack:** the stopped thread's frames (the first 15, "more" fetches the next page, as
  `moreFrames`, `dap/DapManager.java:2269`); other threads folded under a "Threads" row. A frame click selects it and
  opens the file in the Files viewer at the line.
- **Variables:** the selected frame's scopes, expandable, read-only (setting a value stays in the IDE in v1). Values
  load lazily as `LazyValues` does.
- **Watches:** expressions added by the user, evaluated at each stop. They are stored per folder in the session
  catalog, not in the IDE's watch list.
- **Console:** the program's output tail and an evaluate field ("Evaluate in the paused frame"). Program input is
  left out of v1 (§2i).
- **Breakpoints:** the folder's breakpoints (§2c), with the adapter's verified or unverified state.
- **Ask the Agent on a frame:** a frame's context menu drafts "Look at this stop" with the stack (up to 15 frames,
  paths relative to the folder), the selected frame's variables (as `DebugTools.describe` writes them,
  `harness/DebugTools.java:318`) and the exception, into the composer. It drafts and never sends (W24,
  `AdeAskAgent`).
- **Keys.** `AdePanes` already has the ADE window's `CommandRegistry` and `KeymapManager` (`ui/AdePanes.java:91`,
  `:96`). The pane registers the IDE's ids (`debug.continue`, `debug.stepOver`, `debug.stepInto`, `debug.stepOut`,
  `debug.stop`), so the active keymap's chords work: F8 and F9 in the IntelliJ keymap, F10 in CUA and VS Code
  (`keymaps/intellij.json:53-54`, `keymaps/cua.json:58`). They act only while the shown chat's folder has a paused
  session, so they never take a key from the composer otherwise.
- **The Paused card.** When a session on the shown chat's folder stops, the chat's transcript gets a **Paused** card:
  the reason (breakpoint, step, exception), the top frame as `file:line` and the method. Clicking it opens the Debug
  pane on that stop. It is a new `TranscriptEvent` that is not kept in the transcript log: the log keeps a plain line
  (decision 12). A chat whose agent started the session gets the card even when it is not shown.
- **The rail badge.** `AdePaneBadges` gets a Debug badge (`ui/AdePaneBadges.java`): an amber pause dot while a session
  on the folder is paused, green while it runs. It reads `ProjectServices.debuggerIfBuilt()`, so counting takes no
  lease and builds nothing (rule 4).
- **The sidebar.** A chat row whose folder has a paused session shows a small pause mark, as rows already show a
  waiting permission, so a stop in a chat you are not looking at is seen.

### 2f. Starting a session from the ADE

| Start | How, with no IDE window | Reused code |
| --- | --- | --- |
| **Debug** on a failed test row in the Run pane, or on a file's test | Java (Maven, Gradle): the build tool runs the test with the JVM suspended, then the debugger attaches. Python: `startPythonTest` with the test's ids. Node (`node:test`): the test's arguments for js-debug. Go, Rust and C# follow later (§2i). | `TestRunTracker.run`'s task derivation; `TestDebug.debugTaskArgs` (`test/TestDebug.java:57`); `JavaTestScanner.targetAt`; `PythonDebugLaunch` (`ui/PythonDebugLaunch.java:287`, its pure parts moved); `JsLaunch.testArgsAt` (`ui/DebugFileLaunch.java:365`). The attach loop of `TestRunCoordinator` (`:394-425`, `:869-899`) moves into `FolderDebugger` with the tracker. |
| **Debug** on a configuration in the Run pane | The kinds `AdeConfigRuns` starts (Node.js, Python, npm scripts, shell), plus Java application configurations, whose main class and classpath jdtls resolves (`resolveLaunch`, `dap/DapManager.java:1188`). The configuration's arguments, environment and working folder, in the chat's folder. | `startConfigured` (`dap/DapManager.java:1334`), `startLaunchMainClass` (`:1203`), `startPythonScript` (`:1537`), `setJsProgram` (`:1621`). |
| **Debug Tests** / **Debug App** in the empty pane | As the two rows above, for the whole folder or the first configuration. | — |
| Anything else | Before-launch steps, compound configurations, deployments and remote hosts, attach to a process, core dumps, browsers, the JVM languages and native adapters: the row says why and offers **Debug in IDE**, as the Run pane's IDE-only rows do now. | `AdeConfigRuns.ideOnly`. |

The program runs in the chat's folder (its worktree). Its process is labelled with that root (`ProcessLabel`), so
the Activity view and T6 count it against the session.

### 2g. Agent tools for ADE chats

**The Editora Agent.** The five debug tools leave `Tool.NEEDS_WINDOW` (`harness/Tool.java:48-52`) and work through the
bridge. `McpBridge` gets additive methods with refusing defaults, following "API changes additive":

```java
default @Nullable String startDebugTest(Path file, int line, boolean wholeClass) { return "…"; }
default @Nullable String debugControl(String action) { return "…"; } // continue, over, into, out, stop
default List<BreakpointInfo> breakpoints(@Nullable Path file) { return List.of(); }
```

- `WindowlessMcpBridge` answers them, and `debugState`, `debugStops`, `debugStarts`, `evaluate` and the breakpoint
  methods, from the folder's `FolderDebugger`, building it on first use.
- When an IDE window is open on the folder, the windowless bridge hands these calls to that window's bridge (§2d), so
  the ADE chat's agent debugs in the window that owns the folder. That fixes the gap in §1c, where the ADE chat's
  Editora Agent saw no debugger even with the window open.
- `DebugTools` calls `startDebugTest` and `debugControl` when `hasWindow()` is false. A window's path stays as now, so
  an IDE chat's behaviour is byte-identical.
- **Breakpoint tools.** `debug_test` keeps its `breakpoints` parameter. A new `breakpoints` tool lists, sets and
  removes line breakpoints (`action`: list, set, remove; `path:line`), so the agent can leave a breakpoint for the
  user, or clear its own after a run.
- The windowless system prompt names the debug tools again, with one line: "A debug session shows in the Debug pane;
  the user can take it over."

**External agents (Claude Code, Codex).** The MCP catalog gets `debug_test`, `debug_step`, `evaluate`, `debug_stop` and
`breakpoints` beside `debug_state`, with the same arguments and text as the harness's. Their annotations
(`mcp/McpToolCatalog.java:555-619`) say `COMMAND` for `debug_test`, `evaluate`, `debug_step` and `debug_stop`, and
`VIEW` for `breakpoints`. They are offered to every MCP client, not only to ADE chats (decision 6).

**Permissions.**

| Tool | Editora Agent | External agent |
| --- | --- | --- |
| `debug_test` | Asks first (`ctx.allowAction("Debug …", "debug", "execute")`, `harness/DebugTools.java:86`). "Allow for this chat" covers later runs. | The client's own permission request, shown as a Permission card in the transcript, as for every MCP tool. |
| `evaluate` | Asks for each expression (`evaluateKey`, `:157`): allowing one does not allow the next. | As above. |
| `debug_step`, `debug_stop`, `debug_state`, `breakpoints` | No question: they act only on a session the user can see and stop. | As above (read-only and view tools are usually allowed). |
| Plan mode | Leaves the debug tools out, as now. | The client's rules. |

**How the user sees an agent-started session.** It is the folder's session like any other:

- the header says "started by the agent" and names the chat;
- the Paused card appears in that chat's transcript, and the rail badge and sidebar mark show the stop;
- the user can step, stop or evaluate at any time. Once the user acts in the pane, the session counts as the
  user's (§3c);
- a tool call that waits for a stop ends when the user stops the session, with "Stopped by the user", as
  `waitForStop` does today (`harness/DebugTools.java:235`).

### 2h. Hot code replace, data and exception breakpoints

- **Hot code replace.** In the ADE nothing saves a buffer. Java files change when the agent writes them, in one of
  two ways: with Editora's MCP tools, through the folder's writer (`ProjectFileWriter`, `WindowlessWriters.written`);
  or on disk without them, as Claude Code, Codex and OpenCode do with their own tools and a shell command does, and
  as `fs/write_text_file` does. The chat hears of those last ones (`AgentSession`: the CLI's hook, the announced tool
  calls, the turn's Git baseline) and its place tells the folder (`AdeChatPlace.Owner.agentWrote`). Both ways end in
  `ProjectServices.javaSourceWritten`, which does nothing unless a Java program runs under the folder's debugger. It
  tells jdtls first (the new text and a save for a file open there, else a watched-file change), waits
  `FreshJavaSources.SETTLE_MS` so the build compiles the new text, then hands the edit to each session, which follows
  the user's setting: `AUTO` applies it, `MANUAL` shows **Apply code changes** in the pane, `OFF` does nothing. An
  edit made while a replace runs is loaded by one more replace after it. The outcome is a console line and goes into
  the next tool result, so the agent knows whether the running program has its edit (decision 10); a refusal it has
  not read yet stays in front of a later edit's outcome.
- **Exception breakpoints.** The folder's stored exception breakpoints and the language's filters apply, as in a
  window. The pane shows which are on. Changing them stays in the IDE in v1.
- **Data breakpoints (field watchpoints), method breakpoints, logpoints, conditions.** Those already in the store
  are sent to the adapter. Creating them stays in the IDE in v1. The variables view has no "break on change" item.

### 2i. Left out of v1

These stay in the IDE, behind "Open in IDE" or "Debug in IDE":

- setting a variable's value, `Set Next Statement` (jump to line), Run to Cursor, restart frame, step into target,
  step back;
- the program's standard input; a program run in a terminal;
- disassembly, memory, registers, loaded sources, modules, Debug History, pinned values, inline values in the
  viewer;
- attach to a process, remote and container hosts, deployments, core dumps, browsers, subprocess sessions
  (debugpy's `startDebugging`, `dap/DapManager.java:227`);
- debugging tests in Go, Rust, C#, Dart and the other languages the IDE debugs. Each is a small follow-up once the
  three v1 languages work, because the launches are already in `dap/`.

### 2j. Worktrees

A session's folder is its worktree when it has one. Its `ProjectServices`, and so its `FolderDebugger`, are the
worktree's own (M2 §3, "Key"). So:

- each worktree has its own debugger, its own jdtls (a worktree is its own root) and its own sessions;
- breakpoint keys are absolute paths, so a worktree's breakpoints never collide with the main checkout's, even in
  the same bucket. `ProjectManager.find` matches only an exact root (`config/ProjectManager.java:522-535`), so a
  worktree has no project of its own today. Decision 4 picks its bucket;
- an IDE window on the main checkout does not own a worktree's session (§2d).

### 2k. Several ADE sessions debugging at once

- Chats in different folders have different debuggers and never interact, apart from ports (`FreePorts` already picks
  free ones) and jdtls memory.
- Chats in the same folder share the folder's debugger. Each session records its starter. The pane shows the shown
  chat's sessions first, then the folder's others ("started in another chat").
- A cap: 4 live sessions per folder and 8 in the app (the window's `MAX_SESSIONS`, `ui/DebugSessions.java:18`). A start
  past the cap is refused with the reason. Unlike the window, which makes room by closing its oldest tab, the ADE
  never ends a session nobody asked to end (decision 9).
- `debug_test` refuses when the folder already has a live session started by the same chat, as now
  (`harness/DebugTools.java:79-82`), but not because another chat debugs the same folder.

## 3. Cost

### 3a. Nothing until a session starts

- `ProjectServices.debugger()` is built on the first debug action: a tool call, Debug in the Run pane, or opening the
  Debug pane on a folder whose `debuggerIfBuilt()` is not null. Opening the pane on a folder with no session shows
  the empty state and builds nothing.
- A `DapManager` makes its `dap-connect` executor in the constructor (`dap/DapManager.java:262-266`), but the thread
  starts only with the first task. Adapter detection runs only on the first start, not when the pane opens.
- The badge and the sidebar mark read `debuggerIfBuilt()` through `liveServices`, and take no lease.
- IDE windows are unchanged: they keep their own `DapManager`. The only new work on a window's path is one more
  listener on the breakpoint broadcast, called after a breakpoint write, never while typing. Startup and typing
  run the A/B anyway (`scripts/perf-ab.sh`, per-change check in [performance.md](performance.md#per-change-check)).

### 3b. Memory per debug session

- **In Editora:** one `DapManager`, its `DapClient`, the model and a bounded console. The first phase measures it
  (live heap after one stop with 15 frames and 80 variables) and adds the figure here, as M2 step 7 did for a set.
- **Out of process:** the adapter and the program.
  - Java: java-debug runs inside jdtls (`lsp/LspManager.java:2267`), so a Java session adds no adapter process.
    It does need jdtls on the folder, which settles at 1.0–1.3 GB and peaks at 1.9 GB while it indexes
    ([ade-lsp-memory-2026-12.md](ade-lsp-memory-2026-12.md)). A worktree that has not run jdtls yet pays that on its
    first Java debug, and the pane says "Starting the Java language server" while it imports.
  - Python: debugpy runs in the program's own interpreter, plus a small adapter process.
  - Node: vscode-js-debug is one Node.js process per session.

  The first phase measures the debugpy and js-debug processes on the samples and records them here.
- **Leaks:** a session that ends drops its model, its manager and its lease. `FolderDebuggerTest` checks that
  nothing is left after Stop, an adapter crash and a set close.

### 3c. Idle release and set close

- **A chat whose agent started a live session is not released** while the session lives: `AdeIdleAgents.ChatState`
  gets a `debugging` flag that makes it unreleasable, as a running subagent does (`ui/AdeIdleRelease.java:112-116`).
  Otherwise the agent that waits for the stop would be killed under it.
- **A session outlives its chat's agent only if the user took it over.** When a chat's agent ends (Stop, archive, a
  new agent, or a release), the sessions that agent started end too, unless the user has acted on them in the pane.
  Then they are the user's and stay until stopped.
- **A forgotten session ends.** A session paused for 30 minutes with no pane showing it and no tool call ends, with a
  line in its chat's transcript (decision 8). The debuggee is a live process holding ports and memory, so it is not
  left running forever.
- **Set close.** The debugger's own lease (§2a) keeps the set open while a session lives. When the set closes
  (10 minutes after the last lease) or the app quits (`closeAll`), `FolderDebugger.stopAll()` ends what is left.

## 4. Tests

Each PR adds tests that fail without its change (the repository's rule). CI uses `FakeDebugAdapter`
(`src/test/java/com/editora/dap/FakeDebugAdapter.java`, already used by 68 test classes). The real adapters run in
opt-in probes, as `MavenDebugTestProbeFxTest` does (`@Tag("probe")`, `-Dlsp.probe=true`).

- **`FolderDebuggerTest`** (no FX window): start against the fake adapter, a stop fills the model, a step and
  continue, evaluate, stop; the lease is held while live and released after; breakpoints from the store, including a
  re-anchored one; a store change reaches a live session; the per-folder cap; Stop, an adapter crash and a set close
  each leave nothing behind.
- **`WindowlessMcpBridgeFxTest`**, new rows: `debugState` from the folder's model; `setBreakpoint` writes the store
  and the IDE window on the same file shows it; `evaluate` refused when not paused; calls handed to the IDE window when
  one is open on the folder.
- **`AdeDebugPaneFxTest`**: the empty state builds no debugger; a stop shows the stack and variables; Continue and the
  step keys from the keymap; the Paused card and its click; the badge; "Debugging in the IDE window"; Ask the Agent
  drafts and does not send.
- **`AdeRunPaneDebugFxTest`**: Debug on a failed test row and on a configuration; an IDE-only configuration offers
  Debug in IDE.
- **The agent round trip, `WindowlessAgentDebugFxTest`**: an Editora Agent with `FakeModelServer` on a folder no window
  has, as `WindowlessAgentTurnFxTest` does. It calls `debug_test` with a breakpoint, reads the stop, `evaluate`s,
  steps and stops. It checks that the tools were offered, the Paused card showed, and no adapter started before the
  first debug tool. A second case runs the MCP catalog's `debug_test` through the `--root` relay's router, as a
  Claude Code chat would.
- **`ToolRegistryTest` and `WindowlessToolsTest`**: the debug tools are in the windowless registry and prompt; an IDE
  chat's prompt is byte-identical.
- **Probes on the samples, driven from the ADE** (opt-in, each one an `Ade…ProbeFxTest`):
  - `samples/debug/java`: Debug on `ShelfTest`'s failing test through Maven, stop at a breakpoint in `Shelf.java` set
    from the IDE window, step into `Pricing`, read a variable, hot code replace of an agent edit.
  - `samples/debug/python`: Debug on `test_shelf.py` with debugpy, stop and evaluate.
  - `samples/debug/node`: Debug on `src/shelf.test.ts` (`node --test`) with js-debug, stop and step.
  - Then, as follow-ups, the other `samples/debug/*` languages that already have IDE probes (Go, Rust, C#).
- **Perf.** Startup and typing with `scripts/perf-ab.sh`; the memory line of §3b; `PERF_MODES="idle"` with an ADE
  window open and no session, which must not move.

## 5. Phases

One PR per phase, against `master`, each with its catalogs (11 languages), user guide section
(`user-docs/guide/ade.md`), CHANGELOG line, tests and the per-change perf check.

1. **The folder debugger, no UI.** `FolderDebugger`, `DebugModel`, `ProjectServices.debugger()`; `ClosedFileBreakpoints`
   moved to `dap`; the store's change listener; the windowless bridge's debug methods; the additive `McpBridge`
   methods; the test-debug launches for Java, Python and Node by file and line. Tests: `FolderDebuggerTest`, the
   bridge rows. Memory measured (§3b). L.
2. **Agent tools.** The debug tools leave `NEEDS_WINDOW`; `DebugTools` uses the new bridge methods with no window; the
   `breakpoints` tool; the MCP catalog's tools (decision 6); hand-off to an owning IDE window. Tests: the agent round
   trip, the registry and prompt. M.
3. **The Debug pane.** The pane, the Paused card, the badge, the sidebar mark, the keys, Ask the Agent on a frame,
   "Debugging in the IDE window" and "Debugging in the ADE" in the IDE's Debug window. Tests: `AdeDebugPaneFxTest`.
   L.
4. **Debug from the Run pane.** Failed test rows, configurations, Debug Tests and Debug App; hot code replace of agent
   writes; the idle-release flag and the forgotten-session rule. Tests: `AdeRunPaneDebugFxTest`, the probes on the
   three samples. M.
5. **Breakpoints in the Files viewer.** After T4: the gutter toggles breakpoints and draws the execution line. Tests:
   a gutter click in the ADE shows in an IDE window's gutter on the same file, and the reverse. S.

Phases 1 and 2 can be reviewed apart, but 2 needs 1. Phase 3 needs 1 and can run beside 2. Phase 4 needs 3. Phase 5
needs T4.

## Decisions

adl took every recommendation on 2026-12-13 ("accept all 12").

| # | Question | Taken (recommended) | Alternatives not taken |
| --- | --- | --- | --- |
| 1 | Where does the folder debugger live? | **`ProjectServices.debugger()`**, a `FolderDebugger` in `com.editora.project` over one `DapManager` per session on the folder's headless `LspManager`, with a UI-free `DebugModel`. | A new `com.editora.debug` package for `FolderDebugger` and `DebugModel` (cleaner name, one more package to guard). Or a headless `DebugCoordinator`: it is 5,000 lines of buffer and panel code, so no. |
| 2 | Who owns a session when an IDE window has the folder open? | **The window owns every new start** (the Run pane's Debug and the agent's tools go there). A session the ADE started before the window opened stays in the ADE until it ends. | Hand a live session over to the window when it opens (risky: listeners and threads move mid-session). Or the ADE always debugs its own sessions, even with a window open (two debuggers on one folder, two Debug views). |
| 3 | What does the ADE show for a session the IDE window owns? | **A compact mirror**: state, top frame, Continue, Step and Stop forwarded to the window's commands, and Show in IDE. | A note and Show in IDE only (simpler, but you leave the ADE to step). |
| 4 | Which breakpoint bucket does a worktree use? | **The chat's project's bucket.** Keys are absolute paths, so the worktree's breakpoints do not mix with the main checkout's, and a project's export or delete covers them. | The no-project bucket `""` that `ProjectManager.find` gives a worktree today (they would show as no project's). Or a bucket per worktree (cleaned up with the worktree, but nothing else reads it). |
| 5 | Which launches does v1 support? | **Tests in Java (Maven, Gradle), Python (pytest, unittest) and Node (`node:test`), and configurations of the kinds `AdeConfigRuns` starts plus Java applications.** Everything else offers Debug in IDE. | Tests only. Or every language the IDE debugs (each needs its launch moved off the caret: weeks more). |
| 6 | Do the new MCP debug tools go to every MCP client, or only to ADE chats? | **Every client.** They are additive and annotated `COMMAND`. An external client on a folder with an IDE window debugs in that window, as `debug_state` already does. | Only ADE chats (the relay's `--root`), keeping the catalog of other clients as it is. |
| 7 | Which tools ask the user first? | **`debug_test` (per chat, "Allow for this chat") and `evaluate` (per expression), as today.** Step, stop, state and breakpoints do not ask. Plan mode leaves them out. | Ask for steps too (safer, but one card per line stepped). Or never ask for `debug_test` in Auto mode. |
| 8 | How long does an agent-started session live? | **Past the turn, until the chat's agent ends, unless the user took it over.** A session paused 30 minutes with nobody looking ends, with a line in its chat. A chat with a live session it started is not idle-released. | End it at the end of the turn (the agent cannot read it next turn). Or never end it by itself (a forgotten debuggee holds ports and memory). |
| 9 | How many sessions at once? | **4 per folder and 8 in the app.** A start past the cap is refused with the reason, and nothing is ended to make room. | The window's rule: make room by ending the oldest (surprising when another chat started it). Or no cap. |
| 10 | Hot code replace of the agent's edits? | **Follow the user's setting** (`AUTO`, `MANUAL`, `OFF`) for writes through the folder's writer, and tell the agent the outcome in its next tool result. | Off in the ADE in v1 (the agent then debugs stale code without knowing). Or always apply, whatever the setting. |
| 11 | The program's input and output? | **Output in the pane's Console, bounded; no standard input in v1.** | A terminal per debuggee in the Terminal pane (input works, more code and a process per session). |
| 12 | Is the Paused card kept in the transcript log? | **No: the log keeps a plain line** ("Paused at Shelf.java:42"). The live card has actions that mean nothing after a restart. | Keep the card, greyed after a reload. |

## Non-goals

Editing variables, memory or code from the ADE beyond what the agent writes; a copy of the IDE's Debug window; the
IDE's debugger becoming a view over `DebugModel` (a later refactor, as with `TestRunTracker`); debugging on remote
folders (see [ade-remote.md](ade-remote.md)).
