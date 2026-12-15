# ADE M2: project services per folder (design, 2026-12-08)

Status: being built on `feat/ade` (see [What was built](#what-was-built) at the end). Integration branch `feat/ade`;
every PR below goes against it. M1 (the session
service in `com.editora.session`) is built in parallel; this doc names the places where M2 needs something from it
(§4, §6 step 6) and does not edit `AgentCoordinator`, `AgentPanel` or `com.editora.session` before M1 merges.

**Goal (from the ADE plan).** LSP, Git and run/test move from "one per IDE window" to "one set per project folder",
ref-counted. An agent session in the ADE works on a folder (often a git worktree) that no IDE window has open. Its
tools read and write the disk, with a Local History copy first. When an IDE window shows the file, the window wins
and the edit goes into the buffer, as today. `MainController` stays one per window.

**Exit (M2).** The Editora Agent completes a turn on a folder with no IDE window: it reads, edits, runs the tests
and gets diagnostics. LSP starts only when a tool asks. IDE startup is unchanged in the A/B.

Paths below are relative to `src/main/java/com/editora/`.

## Summary of the findings

1. **Git is already folder-agnostic.** `GitService` takes the root with each call. Only its command log is a
   window's. LSP is the hard part: about 25 setters wire window UI into `LspManager`. But Java servers are already
   shared across windows (`SHARED_SERVERS`). That gives a cheaper cut than a shared `LspManager`: **share the
   servers, not the manager.**
2. **The harness does not read or write files through `McpBridge`.** `read_file`, `edit_file` and `write_file` go
   over ACP `fs/*` to `AgentCoordinator`, a per-window class. The windowless bridge alone is therefore not enough.
   The M1 session service has to give the agent an `AcpClient.Host`, and its writes need a non-UI writer extracted
   from `AgentCoordinator.writeClosedFile` (§5).
3. **Most LSP lookups require an open tab today.** `WindowMcpBridge.readable` and `openForLanguageServer` open a
   background tab. `LspManager.lendDocument` already lends a file to a running server with no editor, and the
   session counts who has it open. That is the windowless primitive.
4. **Run/test is a per-window coordinator around UI-free parts.** `RunService`, `BuildService` and the whole `test`
   package are UI-free. `TestRunCoordinator` mixes the run tracking with the panel. The tracking part gets
   extracted.
5. **DAP stays per window.** Breakpoints come from open buffers, and every callback is UI. The debug tools are
   hidden when there is no window. Reopened by [ade-debugger.md](ade-debugger.md), which designs a per-folder
   debugger for the ADE.

## 1. Services today: construction and window state

| Service | Built at | Keyed by | Window/UI state it captures | M2 verdict |
| --- | --- | --- | --- | --- |
| `LspManager` | `ui/MainController.java:384`, a field: `new LspManager(this::onLspDiagnostics, this::onLspServerStatus)` | one session per (server, root) (`lsp/LspManager.java:2884`, `:3020`). One manager serves many roots. | Constructor sinks forward to `LspCoordinator` (`ui/MainController.java:2007-2015`). Setters at `ui/LspCoordinator.java:837-894`: `setWindowFocused`, which reads `host.window().isFocused()`, `setApplyEditHandler` (buffers), `setClientUi` (dialogs), status, crash, watched-files and install-hold. Per-window settings arrive through `configure` (`ui/LspCoordinator.java:2186`), `setJdtlsWorkspaceBase` (`:2176`) and `setLooseRoot` (`:2792`). About 50 `Platform.runLater` calls inside. Closed per window at `ui/WindowLifecycle.java:108`. | **Share the servers, keep the managers.** Each holder keeps its own manager. Sessions are shared through the existing `SHARED_SERVERS` join (§1a). |
| `DapManager` | `ui/MainController.java:424`, `new DapManager(lspManager)`. Extra sessions come from `newSession()` (`dap/DapManager.java:418`). | per launch | `Listener` is the "UI sink" (`dap/DapManager.java:114-135`). Also `setCallbackWrapper` (FX), `setProgramTerminal` (`ui/MainController.java:1374`), and breakpoints from open buffers (`ui/DebugCoordinator.java:641`, `:2413-2433`). | **Per window, keep.** Windowless debugging is out of M2 (decision 4). |
| `GitService` | `ui/GitCoordinator.java:239`, `new GitService()`. The coordinator is at `ui/MainController.java:1699`. | the root is passed with each call (`git/GitService.java:654`). Caches are keyed by path (`:531`, `:798`). | Results come back through `Platform.runLater`. `setCommandLog` writes to the window's Output panel (`ui/WindowBuildTools.java:157-167`). The coordinator, not the service, holds `repoRoot`, `lastStatus` and `branchName` (`ui/GitCoordinator.java:256-282`), plus the auto-fetch `Timeline` (`ui/GitAutoFetch.java:38`). The metadata watcher is already app-wide (`ui/GitMetadataWatcher.java:78`). | **Shareable as-is**, after one cut: the command log becomes a multicast. The coordinator stays per window. |
| `GitHubService` (GitLab is the same class with `Forge.GITLAB`) | `ui/GitHubCoordinator.java:286`. Two per window: `ui/MainController.java:1709-1714` | the call takes `dir`, but the service holds a mutable `location` (`github/GitHubService.java:386-397`) | Latest-only cancel slots `prListCall` etc. (`:206-211`, so two holders would cancel each other), `activeCalls` as an FX property (`:193`), and the command log. | **Not in M2.** Per window. The ADE PR pane (M6) needs it: pass the location with each call and give each caller its own slots. |
| `RunService` | `ui/RunCoordinator.java:348`, `ui/DebugCoordinator.java:374`, `dap/Debuggee.java:35` | one process per instance (`run/RunService.java:72`) | A `Listener` per run (`:53`). `RunCoordinator` holds the console, `lastRunDir` and `RunPanel` (`ui/RunCoordinator.java:346-400`). | The service is reused per run. The coordinator stays per window. |
| Test runs | `TestRunCoordinator` (`ui/MainController.java:1854`). Runs go through `ops.runTest` → `BuildCoordinator.runTaskAt` (`ui/TestRunOpsHost.java:52-55`), with `new BuildService()` at `ui/BuildCoordinator.java:113`. | one `currentRun` per window (`ui/TestRunCoordinator.java:187-192`) | Its `Ops` is all window-facing (`:74-120`). Run tracking (`onTestRunStart` `:358`, output `:443`, report sweep `:554`/`:776`, merge, complete) is mixed with the panel. The `test` package (parsers, `TestRun`, `TestTreeBuilder`) is UI-free. | **Extract** a `TestRunTracker` (the non-UI half) and keep one last run per folder. The coordinator becomes a view over it. |
| `HistoryService` | `config/SharedConfig.java:261-262`, app-wide | global | none. `HistoryCoordinator` (per window, `ui/MainController.java:1333`) adds the window's enabled flag and project bucket (`config/ConfigManager.java:366-368`). | **Already global.** It needs a small non-UI recorder (§5). |
| `SymbolIndex` | `ui/IndexCoordinator.java:139`, one root (`:687`) | one window's root | — | Not in M2 (the harness does not use it). |
| Reviews, breakpoints (stores) | `SharedConfig` `reviewStore` (`config/SharedConfig.java:148`, per repo key `:1673`), `breakpointStore` (`:152`, per project `:1752`) | app-wide | — | Usable windowless as they are. |

Every service posts its results with `Platform.runLater`. That is fine, because the ADE runs in the same JavaFX
process (M3), so the toolkit is always up.

### 1a. LSP: share the servers, not the manager

Moving the one `LspManager` into a shared set would mean turning about 25 single-listener setters into multicasts,
and choosing an owner for `setWindowFocused`, `setClientUi` and `setApplyEditHandler`. That is a large change on a
hot path. The code already has a better seam:

- `LanguageServerSession` keeps a list of `Client`s, one per window (`lsp/LanguageServerSession.java:788`,
  `attach` `:823`, `detach` `:835`). Diagnostics and status go to each client.
- `LspManager.SHARED_SERVERS` (`lsp/LspManager.java:333`) lets a second window **join** a running server instead of
  starting another one. Today the rule is Java-only: `shareable = JAVA_SERVER_ID && runsHere(root)`
  (`lsp/LspManager.java:3051`).
- The session counts who has a document open (`openedMoreThanOnce`, `lsp/LspManager.java:2114`), and
  `lendDocument` (`:2371`) lends a file with no editor, with `didClose` sent only when the last holder lets go.
- Idle eviction already exists. A session with no open document is disposed after `IDLE_EVICTION_GRACE`, which is
  3 minutes (`lsp/LspManager.java:2211`, `maybeScheduleEviction` `:2543`). A debug lease pins it (`:2232`).

So M2 does this:

- `ProjectServices` holds a **headless `LspManager`** for its folder. Its sinks feed a `ProjectDiagnostics` store.
  `windowFocused` is always false, its `ClientUi` refuses prompts, and its apply-edit handler goes through the
  windowless writer (§5).
- The `shareable` rule widens from Java to every local server. A window's manager on the same root then **joins**
  the session the headless manager started, and the reverse works too. There is one server process per (server,
  root), whatever the number of holders.
- Each manager keeps its own UI wiring, unchanged. Nothing about typing changes: a window's `didChange` goes to the
  same session object as before.

## 2. `McpBridge`, method by method

The implementations that matter are:

- `WindowMcpBridge`: one per window (`ui/MainController.java:1622`). The Editora Agent reaches it directly through
  `AgentOpsHost.editorBridge()` (`ui/AgentOpsHost.java:37` → `ui/AgentCoordinator.java:1054`), not through the
  router.
- `McpWindowRouter`: one per app (`ui/WindowMcpSupport.java:106`). External MCP clients and ACP agents reach this
  one.

Classes in the "Needs" column:

- **W**: needs a window (buffers, caret, tabs, panels).
- **D**: disk plus the folder's services.
- **W→D**: needs a window today, but only because it goes through an open buffer.

| Method (`mcp/McpBridge.java` line) | `WindowMcpBridge` today | Needs | `WindowlessMcpBridge` |
| --- | --- | --- | --- |
| `listOpenFiles` 476, `listTabs` 582, `bufferStamps` 465 | tab strip (`:276`, `:1666`, `:307`) | W | Empty. "Nothing open" is a true answer, not an error. |
| `getSelection` 571 | caret | W | null |
| `readBuffer` 481 | open buffer only (`openBufferForPath` `:1856`) | W→D | Reads the disk, LF-normalized as `onDisk` does (`:705`), with `dirty=false`. Records it in the folder's `ServedText`. A null path (the active buffer) is refused: "No window; name a file." |
| `editBuffer` 537/543, `replaceBuffer` 554/557 | open buffer. An unopened file is refused (`take` `:1441`). | W→D | The windowless writer (§5). |
| `saveBuffer` 567 | starts a buffer save (`:1504`) | W | Returns success: windowless edits are already on disk. |
| `proposeEdit` 140, `reviewProposal` 156/165, `closeProposals` 171 | diff pane (`propose` `:730`, `Host.openProposal`) | W | M2 refuses: "No window to review in." M3 shows proposals in the ADE transcript. As built 2026-12-13: an ADE chat's proposal is a card in its transcript (ade-sessions.md, "Editora's tools"). `editsNeedApproval` (176) only reads a setting. |
| `getDiagnostics` 484, `diagnosticsVersion` 626 | `LspCoordinator.problems()` (`:348`) | D | `ProjectDiagnostics`, fed by the headless manager. |
| `openForLanguageServer` 615, `releaseLanguageServerFiles` 620 | opens a background **tab** (`:1758`, `:1827`) | W→D | If no server is running: `openDocument(file, root, lang, diskText)` (`lsp/LspManager.java:1754`), which starts it. Otherwise: `lendDocument(file, diskText)` (`:2371`). Keep the handles per caller, and release them by `closeDocument` or by running the loan handle. |
| `navigate` 199, `hover` 204 | need an open buffer (`readable` `:911`, `syncText`) | W→D | After the open/lend above, the same `LspManager` calls. |
| `renameSymbol` 635 | `previewRename`, then `applyWorkspaceEditsAsync` into buffers (`:1792`) | W→D | Same preview. The `WorkspaceEditMapper.Mapped` edits are applied through the windowless writer, one Local History copy per file. A file a window shows goes to that window instead (§5). |
| `workspaceSymbols` 209 | the active file's server (`:995`) | W→D | Any server running on the folder. If none is running, refuse: "Read a file first." Decision 5. |
| `documentSymbols` 575 | `LspManager.documentSymbols` (`:1595`) | D | Same, after open/lend. `closedFileSymbols` (`lsp/LspManager.java:4386`) already serves a closed file. |
| `findInFiles` 487/640, `todoScan` 586/649 | `SearchService.searchDetached` (`search/SearchService.java:166`) and `TodoCoordinator.scanForMcp`, with open buffers overlaid | D | Same services, scoped to the folder, with no overlay. `TodoService.scanProject` is at `todo/TodoService.java:90`. |
| `gitStatus` 578/598 | `GitService.status(context)` (`:1634`) | D | The folder's `GitService`. |
| `localHistory` 273, `localHistoryText` 278 | requires an **open buffer** (`revisions` `:1104` → `readable`) | W→D | `HistoryService` with the folder's bucket. The open-buffer gate is an accident of `readable`. |
| `testResults` 310, `lastTestRunStart` 318 | `host.lastTestRun()` (`:1159`, `ui/WindowMcpHost.java:176`) | D | The folder's `TestRunTracker`. |
| `debugState` 334, `debugStops` 342, `debugStarts` 347, `evaluate` 371 | `DebugPanel` snapshot (`:1223`) | W | `INACTIVE` / -1 / refused |
| `setBreakpoint` 355, `removeBreakpoint` 360, `hasBreakpoint` 363 | `Host.toggleBreakpoint` (`:1260`) | W | M2 refuses, because there is no session to stop in. Writing to `breakpointStore` is possible later. |
| `listCommands` 498, `executeCommand` 501, `commandDenial` 508, `commandRefusal` 516 | the window's `CommandRegistry` | W | Empty, false, or "Commands need an IDE window." |
| `openFile` 528 | selects a tab (`:514`) | W | Refused, with "No IDE window has this folder." It never opens a window (§2a). |
| `openProject` 493 | opens a window (`:441`) | W | As today. The new window adopts the folder's services (§3). |
| `showOnMap` 385 | Project Map | W | Refused |
| `listReviews` 429/606, `replyReview` 451, `resolveReview` 456 | `ReviewCoordinator` over `SharedConfig` threads (`:1986`-`:2099`) | D | Served from the store (per repo, `config/SharedConfig.java:1673`). |
| `addReview` 438 | as above. The router first opens a window (`ui/McpWindowRouter.java:227`). | D | Writes the thread and opens nothing. The ADE shows it in M3. |
| `springBeans` 254, `springMappings` 259 | `SpringBootCoordinator.index(activePath)` (`:1042`). A null path is accepted. | D | Needs the Spring index without the coordinator. M2 refuses; decision 6. `springLive` 268 is W (the app the window runs). |
| `agentHookEvent` 394 | window `AgentChangeSets` (`:1363`) | D | Forwarded to the session's change set (owned by M1). |

New, additive: `default boolean hasWindow() { return true; }` on `McpBridge`. `WindowlessMcpBridge` returns false.
The harness reads it to hide tools (§4). Defaults keep every other implementation compiling, following the "API
changes additive" rule.

### 2a. How the router falls back

There are two callers with different needs.

**The ADE session's own bridge (in-process harness).** M1's session service builds the agent's `AgentConfig` with a
`McpWindowRouter` whose `Windows` are:

- `home()`: the session folder's `WindowlessMcpBridge`, not a window.
- `routes(file)`: the live windows, as today (`ui/McpWindowRouter.java:579`).
- `openProject(repo)`: returns `null`, never opening a window, so calls about other repositories are refused.

`pick` (`:87`) is unchanged: a window that **shows** the file wins, so the edit goes into the buffer. Otherwise the
**deepest** project folder wins. The windowless folder takes part in that depth contest as a `Route` with
`projectRoot = session folder`.

This matters for worktrees under the main checkout (`~/src/x/.claude/worktrees/w`). An IDE window on `~/src/x`
would otherwise take the worktree's files and answer from the main checkout's language server.

**The app-wide MCP server (external clients).** `forRoot` and `openOnDemand` today open a window when none holds
the folder (`ui/McpWindowRouter.java:155`, `:181`). Before that step, the router asks the registry whether
`ProjectServices` are live for the folder, which means an ADE session works there. If they are, it answers from that
folder's `WindowlessMcpBridge` instead of opening a window. With no live set, behaviour is as today. The registry
becomes one more input to `LiveWindows.routes` (`:579`).

## 3. Ref-counting and lifecycle

There is one new `@NullMarked` package, `com.editora.project`, with no `ui` imports. Its two classes are sketched
below.

```java
public final class ProjectServices {                // one per canonical folder
    Path root();                                    // toRealPath key
    LspManager lsp();                               // headless manager (§1a), servers start on first request
    GitService git();
    TestRunTracker tests();                         // last run + running state for this folder
    ProjectDiagnostics diagnostics();
    ServedText served();                            // moved from ui, keyed by path (§5)
    ProjectFileWriter writer();                     // §5
}
public final class ProjectServicesRegistry {        // one per app, FX-thread confined like WindowManager
    Lease acquire(Path folder, String holder);      // creates or reuses; Lease.close() releases
    @Nullable ProjectServices live(Path folder);    // what the router asks (§2a), no acquire
}
```

**Key.** The key is the canonical folder (`toRealPath`). A worktree is its own folder with its own set. Take an IDE
window on `~/src/editora` and three ADE sessions on three worktrees: that is four leases on four sets, while their
Java servers each run on their own root. Two sessions on the same worktree share one set.

**Who acquires and releases.**

- **An IDE window with a project.** `MainController` acquires when it opens the project and releases in
  `WindowLifecycle` (`ui/WindowLifecycle.java:107`). In M2 it borrows `git()` (step 1) and `tests()` (step 3). Its
  `LspManager` stays its own and joins the shared sessions (§1a). A window on loose files acquires nothing.
- **An ADE session (M1).** It acquires on the first tool call that needs the folder, not when the session is
  created. It releases on archive or delete, or by M5's idle release.
- **The router's windowless answer for an external client.** This uses `live()`, never `acquire`. A set is never
  created only because an outside client asked.

**Idle shutdown.** It works at two levels.

- **Language servers.** These use the existing eviction. The windowless bridge releases its open/lend handles at
  the end of each turn (`releaseLanguageServerFiles`, already called at `harness/EditoraAgent.java:744`). A server
  with no document open is then disposed after 3 minutes, whether or not leases are held. The next request starts
  it again, and jdtls's persisted `-data` makes that start cheap. This is what "LSP starts only when a tool asks"
  means.
- **The set.** When the last lease goes, the registry closes the set after 10 minutes, unless it is acquired again.
  `close()` runs the headless manager's `close()` (`lsp/LspManager.java:5176`) and the tracker's stop. `GitService`
  is stateless apart from caches, so closing it stops nothing.

**An IDE window opens on a folder with ADE-held services: adopt, never duplicate.**

1. The window acquires the existing set, so it gets the same `GitService` and the same last `TestRun`.
2. The window's own `LspManager` asks for a session on the root, and `sessionForRoot` joins the running one through
   `SHARED_SERVERS` (`lsp/LspManager.java:3051` widened). jdtls does not import a second time.
3. Documents the session lent stay lent. When the window opens the same file in a tab, the session counts two
   holders, and `openedMoreThanOnce` already makes the buffer resend its text (H1 fix).
4. The window subscribes its UI to the set: the Output panel joins the Git command-log multicast, and the Tests
   panel views the tracker.

**The window closes while a session holds a lease.**

- `mc.lspManager.close()` (`ui/WindowLifecycle.java:108`) detaches the window's client. The session keeps running
  for the headless manager, which is already how a second Java window behaves (`shutdownAll` doc,
  `lsp/LspManager.java:5205`).
- `mc.git.shutdown()` (`:111`) must no longer shut down a shared `GitService`. Only the set's `close()` does that.

**Trust.** The headless manager reads the same project trust (`setFolderTrust`, `ui/LspCoordinator.java:860`). In
an untrusted folder, read, edit, Git and tests work, and the LSP tools refuse with today's message.

## 4. Harness tools with no window

Two separate seams are involved:

- File I/O goes **over ACP** to an `AcpClient.Host`: `fs/read_text_file` and `fs/write_text_file`
  (`harness/EditoraAgent.java:980-1032` → `agent/AcpClient.java:434-452` → `ui/AgentCoordinator.java:2938-3108`).
- Everything else goes through `McpBridge` (`ctx.bridge()`, `harness/EditoraAgent.java:975`).

For a windowless session, M1's session service must be the `AcpClient.Host`. M2 provides what that host calls:
`ProjectServices.writer()` and a disk read that records into `served()`.

| Tool | Windowless |
| --- | --- |
| `read_file`, `list_files`, `search`, `git_status` | Work (ACP read; `findInFiles`; `Files.walkFileTree`; `gitStatus`). |
| `outline`, `read_symbol`, `definition`, `references`, `hover`, `diagnostics` | Work through open/lend (§2). `diagnostics` with no path is refused: there is no active buffer. |
| `workspace_symbols` | Works once any server runs on the folder (decision 5). |
| `edit_file`, `write_file` | Work through the windowless writer (§5). The diagnostics wait after the edit (`harness/EditTools.java:297-354`) works through open/lend. |
| `save_file` | A no-op success. "No open buffer" already reads as "already on disk" (`harness/EditTools.java:143-146`). |
| `rename_symbol` | Works through the windowless `renameSymbol` (§2). |
| `run_shell` | Works. It has its own `ProcessBuilder` (`harness/RunTools.java:385-459`). |
| `run_tests`, `test_results` | **Need a new path.** Today `run_tests` places the caret with `openFile`, then runs `executeCommand("test.runAtCaret" / "test.run")` and polls `lastTestRunStart` (`harness/RunTools.java:123-171`). Windowless, it calls `ProjectServices.tests().run(file, line)`. The tracker derives the task the way the commands do, without a caret, and `test_results` reads the tracker. |
| `debug_test`, `debug_state`, `evaluate`, `debug_step`, `debug_stop` | **Hidden.** |
| `show_file`, `list_commands`, `run_command`, `propose_edit`, `show_on_map`, `spring_live` | **Hidden.** |
| `open_project` | Kept. It opens an IDE window, which adopts the set. |
| review tools | Work from the store. `add_review_comment` shows nothing until M3. |
| `spring_beans`, `spring_mappings` | Hidden in M2 (decision 6). |

**Hiding tools.** `ToolRegistry` has no availability predicate. `allTools()` adds every list
(`harness/EditoraAgent.java:92-101`), and `SystemPrompt` names every tool in fixed text
(`harness/SystemPrompt.java:33-69`). The change:

- Add `Tool.needsWindow()` (default false) and mark the tools above.
- `EditoraAgent` filters on `bridge.hasWindow()` when it builds the registry for a session.
- `SystemPrompt` takes the set of tool names and drops the lines about hidden tools.

A hidden tool is better than one that fails: cheap models keep retrying a tool that fails. `EditorState` is
`NONE` when there is no window: the session service passes `EditorState.NONE`, as `AgentCoordinator` does
with no bridge (`ui/AgentCoordinator.java:1062`).

## 5. Write safety

**There is already a model.** The ACP write path has a no-buffer branch, `AgentCoordinator.writeClosedFile`
(`ui/AgentCoordinator.java:3054-3108`). It:

1. checks `ServedText` against the disk text (`:3057`);
2. makes a durable Local History copy and refuses the write without one (`recordBeforeWrite` →
   `HistoryCoordinator.recordDurably`, `:3110`, `ui/HistoryCoordinator.java:1152`);
3. writes with `AtomicFileWrite.replaceIfUnchanged` inside a `DocumentWriteSequencer` ticket, provided the file is
   still closed (`:3072-3090`);
4. records the change in `AgentChangeSets` and opens a background tab (`:3104`).

M2 extracts steps 1–3 into `com.editora.project.ProjectFileWriter`. Charset, BOM and line endings come from
`AgentFileWrites.plan` (`ui/AgentFileWrites.java:48`, which has no FX imports, so it moves too). Step 4 is the
caller's: a window opens a tab, and the ADE records the change in the session.

**What moves out of `ui`.**

- `ServedText` (`ui/ServedText.java:21`, package-private) moves to `com.editora.project`, unchanged, and becomes
  public. `WindowMcpBridge` (keyed by buffer) and `AgentCoordinator` (keyed by path) keep their own instances. The
  windowless one is per folder, keyed by path.
- A `HistoryRecorder` over `SharedConfig.historyService()`, `historyBucket(key)` and `documentWrites()`
  (`config/SharedConfig.java:385`, `:1781`, `:390`). It applies the same skips as `recordFor`
  (`ui/HistoryCoordinator.java:1258-1267`): non-local, encrypted, or feature off. It reads the folder's bookmark
  key instead of a window's.

**A disk write and a buffer, in each order.**

- **A window shows the file before the write.** The router sends the edit to that window (§2a), so it goes into
  the buffer as today. The windowless writer never sees it.
- **A window opens the file between the routing decision and the write.** Inside the sequencer ticket, the writer
  asks on the FX thread whether any window has the path open, using the `bufferInAnotherWindow` lookup that
  `AgentOpsHost.reloadUnmodified` uses (`ui/AgentOpsHost.java:92-101`).
  - Dirty: the write is refused with today's `agent.claudeCli.unsavedBuffer` reason (the model is
    `beforeClaudeWrite`, `ui/AgentCoordinator.java:1137`).
  - Clean: the write goes ahead, then `reloadUnmodified` reloads the buffer.
- **A window opens the file after the write.** `prepareLoad` reads the disk at open time
  (`ui/FileWorkflowCoordinator.java:1247-1342`). No text cache keyed by path exists, so there is nothing stale.
- **Crash-recovered unsaved text.** It carries the base file's mtime, size and fingerprint
  (`recovery/RecoveryRecord.java:28-43`), so a restore over a windowless write is detected as a conflict. Add a test.
- **External changes to an open tab.** Editora has no watcher for open buffers. `checkExternalChanges` checks the
  active tab on focus and on tab switch (`ui/FileWorkflowCoordinator.java:1798`, `ui/WindowLifecycle.java:38`), and
  asks before reloading a dirty one (`:1965-1995`). The `reloadUnmodified` call above covers the clean case. The
  prompt covers the dirty case, which the routing makes rare.
- **Two sessions in the same folder.** They share the folder's `ServedText` and sequencer. A write after the other
  session changed the file comes back `CHANGED_SINCE_READ`, and the agent reads again.

## 6. PR plan

Every PR targets `feat/ade`. Each fix PR adds a regression test that fails before the change. Each PR gets
`mvn spotless:apply`, the narrow tests, and `mvn test -Dgroups=guard` before pushing.

1. **Registry + shared Git.**
   - Code: `com.editora.project` with `ProjectServicesRegistry`, `Lease` and idle close (injectable clock).
     `GitCoordinator` borrows `git()`, the command log becomes a multicast, and the window's close stops calling
     `GitService.shutdown`.
   - Tests:
     - `ProjectServicesRegistryTest`: acquire, release and reacquire; a symlinked path gives the same set; idle close
       fires once; acquiring during the grace period cancels it.
     - An FX test: two windows on one folder share one `GitService`, and closing one leaves the other's status
       working.
     - `PackageDependencyTest`: add `project` to the packages that must not reference `ui`.
   - Perf: `scripts/measure-startup.sh -n 7` on both builds (`MainController` construction changes), plus
     `PERF_MODES="idle"`.
2. **Shared language servers + headless manager.**
   - Code: widen `shareable` (`lsp/LspManager.java:3051`) to every local server. Add the headless `LspManager` in
     `ProjectServices`, and `ProjectDiagnostics`.
   - Tests (with `setSessionStarterForTest`):
     - two managers on one root make one server start;
     - diagnostics reach both clients;
     - closing one manager leaves the server for the other;
     - a document lent by the headless manager and opened in a window counts two holders, and `didClose` happens
       only after both let go;
     - idle eviction runs after the last holder of either kind.
   - Also: a test that two **windows** on one non-Java root now share a server. That is a behaviour change; see
     decision 1.
   - Perf: `PERF_MODES="typing:2000 bare:2000 idle"`, plus startup.
3. **Test-run tracker.**
   - Code: extract `TestRunTracker` from `TestRunCoordinator`, covering start, output lines, report sweep, merge and
     complete (`ui/TestRunCoordinator.java:358-600`). The coordinator becomes a view. Add
     `tracker.run(file, line)`, which derives the task as `test.runAtCaret`/`test.runClassAtCaret`/`test.run` do.
   - Tests:
     - The tracker runs a fake `BuildService` and parses a JUnit XML fixture.
     - The existing `TestRunCoordinator` FX tests pass unchanged.
     - `McpTestDebugStateFxTest` reads the run from the tracker.
   - Perf: no hot path touched (say so).
4. **Windowless writer.**
   - Code: move `ServedText` and `AgentFileWrites`. Add `ProjectFileWriter` and `HistoryRecorder`.
     `AgentCoordinator.writeClosedFile` calls the writer. **This step edits `AgentCoordinator`, so it waits for M1
     to merge into `feat/ade`.**
   - Tests, in a `ProjectFileWriterTest`:
     - a stale read is refused;
     - a new file is allowed;
     - a Local History copy exists before the bytes change;
     - the write is refused when history cannot be recorded;
     - charset, BOM and CRLF are kept;
     - a file open and dirty in a window is refused;
     - a file open and clean in a window is reloaded;
     - recovered text over a windowless write conflicts.
   - Perf: `PERF_MODES="save"`.
5. **`WindowlessMcpBridge` + router fallback.**
   - Code: the bridge, per §2, plus `hasWindow()`. `McpWindowRouter` gets the `live()` fallback and accepts a
     windowless `home`.
   - Tests:
     - `WindowlessMcpBridgeTest`: one assertion per row of the §2 table, against a temp folder and fake LSP.
     - `McpWindowRouterTest`: a file under no window goes to the windowless bridge; a file a window shows goes to
       the window; a worktree under a window's project goes windowless; an external `root` call with a live set
       opens no window, and without one opens a window as today.
   - Perf: no hot path touched. Startup is unchanged because nothing is built until a lease is taken.
6. **Harness windowless.**
   - Code: `Tool.needsWindow()`, registry filtering, `SystemPrompt` gating, and the windowless `run_tests` and
     `test_results`. M1's session service supplies the `AcpClient.Host` over `ProjectServices`; this step pairs with
     M1's code.
   - Tests:
     - `ToolRegistryTest`: the hidden set when `hasWindow()` is false, and a system prompt without their names.
     - The **M2 exit test**: `EditoraAgent` with `FakeModelServer` on a temp folder with no window. It reads a file,
       edits it (Local History copy present), gets diagnostics from a fake server, runs tests through a fake build,
       and checks that no server started before the first LSP tool.
7. **M2 A/B, before `feat/ade` merges to master.**
   - `scripts/perf-ab.sh origin/master 3` with the full default modes, and `scripts/measure-startup.sh -n 7` on
     both builds.
   - Add a session-memory line: RSS with one windowless set, with and without jdtls.
   - Any ▲ is fixed or justified in the PR.

Steps 1–3 are independent and can run in parallel sessions. They touch different files: Git, LSP, tests. Step 4
waits for M1. Step 5 needs steps 1–4. Step 6 needs step 5 and M1.

## Decisions (adl, 2026-12-08)

adl accepted every recommendation below on 2026-12-08.

1. **Sharing non-Java servers across IDE windows (step 2): yes.** Two windows on the same root share one pyright or
   gopls process, the way Java already works. Settings are app-wide, so `configure()` gives the same answer to both.
2. **A session folder inside a window's project gets its own set.** This is the worktree case,
   `.claude/worktrees/...`, which is another checkout. The deepest folder wins routing (§2a).
3. **Proposals with no window are refused until M3.** External MCP `propose_edit` is refused when no window is
   open, until the ADE's transcript review exists. The in-process agent's approvals go through ACP permission
   requests, which M1 owns.
4. **Windowless debugging is deferred until after M3.** The debug tools are hidden when no window is open. Reopened
   after M3 by [ade-debugger.md](ade-debugger.md) (T1 of the IDE tools plan).
5. **`workspace_symbols` with no server running is refused** ("read a file first"). This keeps "LSP starts only when
   a tool asks" literal.
6. **Spring tools are hidden with no window in M2.** `spring_beans` and `spring_mappings` get a windowless index in
   M4.
7. **Idle close of a set is a constant**, not a setting: 10 minutes after the last lease. Servers still evict on
   their own after 3.

## What was built

### Steps 1–2: folder registry, shared Git, shared language servers

- **`com.editora.project`** (no `ui` imports; `PackageDependencyTest` guards it).
  - `ProjectServicesRegistry`: `acquire(folder, holder)` returns a `Lease`, `live(folder)` never builds,
    `liveSets()` lists the held sets for routing. The key is `toRealPath()` (the absolute normalized path when the
    folder cannot be resolved). The last lease's close schedules `IDLE_CLOSE` (10 minutes) on an injectable
    `Scheduler`; an `acquire` in the grace period cancels it. `closeAll()` runs at app quit and in `App.stop()`.
  - `ProjectServices`: `git()`, `lsp()`, `diagnostics()`, each built on first use. `git()` is a `GitService` whose
    command log is a `CommandLogMulticast`; holders subscribe with `subscribeGitLog` and never call
    `setCommandLog` or `shutdown` on it.
  - `ProjectDiagnostics`: the headless manager's latest diagnostics per file, with a version counter for the
    "wait for diagnostics after an edit" loop.
  - `HeadlessLsp`: how a set builds and stops its manager. The app's implementation is `ui/HeadlessLspSetup`.
- **Windows.** `WindowManager` owns the registry. `MainController.setWindowContext` takes a lease for a local
  project and calls `GitCoordinator.adoptProjectServices`: the window's Git runs through the folder's service, its
  Output console joins the multicast, and its blame options carry over. The window's own `GitService` stays (Settings
  probes the git version on it) and is the service of a window with no project or a remote one. Closing the window
  drops its own refreshes and history read on the shared service and releases the lease.
- **Git sharing caveat.** `GitService`'s "latest call wins" methods (`refresh`, `refreshDiff`, the log and blame
  reads, auto-fetch) supersede each other per service. That is fine because `WindowManager` keeps one window per
  project, and the windowless bridge uses only per-caller calls (`status`, `diff`, …). A second window on the same
  folder would need per-holder generations first.
- **Language servers.** `LspManager.shareable(root)` is now `ExecTargets.runsHere(root)` for every server, not only
  jdtls (decision 1); `hasSession` and `isRunning` see another manager's shared session for any server. A remote,
  container or WSL root's server stays its window's.
- **Headless manager.** `HeadlessLspSetup` configures it from what a window's `LspCoordinator` applies: the launch
  commands (a trusted folder's `.editora/settings.json` overrides laid over them, Editora's own copies filled in),
  jdtls's workspace base, Lombok, the java-debug bundle (so a window that joins a jdtls the agent started can still
  debug), the Java, XML, Bash and TypeScript settings, folder trust, and open-documents-only diagnostics. It is built
  off the FX thread on first `lsp()` and used on the FX thread. It has no `ClientUi`, so a server's question is
  refused, and `windowFocused` stays false. Settings changed while a set lives reach it when the set is built again.
- **Tests.** `ProjectServicesRegistryTest` (leases, symlinks, worktree, idle close once, grace cancel, multicast),
  `ProjectServicesGitFxTest` (a window shares the folder's `GitService`; closing it leaves the service working for an
  agent's lease; a window opened on a folder a session holds adopts its set), `LspSharedLocalServerFxTest` (gopls
  between a window's and a headless manager: one process, diagnostics to both, leave, lent + open counts two holders,
  eviction after the last holder; fails before the `shareable` change), `ProjectServicesLspFxTest`,
  `HeadlessLspSetupTest`.

### Step 3: a folder's test runs

- **`project/TestRunTracker`** runs a folder's tests with no window and keeps its last run. `ProjectServices.tests()`
  builds it on first use (`TestsFactory`); the app's factory gives it a `BuildService`.
  - **`run(file, line, wholeClass)`** derives the task as `test.runAtCaret`, `test.runClassAtCaret` and `test.run`
    do, without a caret:
    - The file is scanned with `JavaTestScanner`, and `JavaTestScanner.targetAt` picks the test at the line.
    - `TestRunRecognizer.singleTestTask` (or `defaultTestTask` with no file) builds the task.
    - The tool comes from the folder: Maven, Gradle, Go or Cargo, the first that is on in Settings and has its file.
  - **Results.** Maven and Gradle read the JUnit XML reports this run wrote; reports that were already there are
    skipped by mtime. The sweep runs off the FX thread. Go and Cargo results are parsed from the output.
  - **Refusals:** a run still going, the test runner off, a folder on another machine, no build, no JUnit test at the
    line, and a line in a Go or Cargo file (those tools run every test).
- **The report sweep is shared.** `TestRunTracker.reportFiles` is the Tests window's sweep moved here;
  `TestRunCoordinator.reportFiles` delegates to it.
- **Not done: the coordinator as a view over the tracker.** The window's `TestRunCoordinator` still keeps its own run.
  Its run state is mixed with the panel, the debugger attach, Gradle's up-to-date tasks, live polling and pre-seeding.
  Moving that is a refactor of its own, and nothing in M2 needs it. The windowless run therefore has:
  - no results while it runs (they arrive at exit);
  - no pre-seeded list;
  - no Gradle up-to-date fallback.
- **Bridge.**
  - `McpBridge.startTests` and `stopTests` are new. A window refuses them, since it runs tests through its commands.
  - `WindowlessMcpBridge` answers `startTests`, `testResults` and `lastTestRunStart` from the tracker.
  - `WindowMcpBridge.summary(TestRun, includePassed)` is the one place a run becomes a `TestSummary`.
  - `run_tests` calls `startTests` when the bridge has no window, and `stopTests` on timeout or Stop.
- **Tests:** `TestRunTrackerTest` (6 tests).
  - Maven at a line: the method filter, and only this run's report.
  - The whole class, and every test.
  - A line outside every test.
  - Go from `-json` output.
  - The refusals.
  - A build that never starts.

### Step 4: the windowless writer

- **Moved to `project`:** `ServedText` and `AgentFileWrites`.
- **`project/ProjectFileWriter`** writes a closed file for an agent with no window:
  1. It checks the served text (a stale read is refused).
  2. It keeps a durable Local History copy (`HistoryRecorder`, with a timeout).
  3. It writes inside a `DocumentWriteSequencer` ticket with `AtomicFileWrite`.
  4. On the FX thread it tells the buffers: `RELOAD_CLEAN` reloads a clean window buffer and refuses a dirty one;
     `REFUSE` refuses any open buffer.
- **`AgentSession.writeClosedFile`** goes through its own `ProjectFileWriter` with `REFUSE`, because a window routes
  open files to their buffer first.
- **`ui/WindowlessWriters`** builds a folder's writer from the app's parts:
  - `SharedConfig`'s Local History bucket for the folder's project, its retention policy and save;
  - the app-wide write order;
  - every window's buffers;
  - the folder's headless language server, told about the new text.
- **Tests:** `ProjectFileWriterTest` (10 tests).

### Step 5: the windowless bridge and the router

- **`ui/WindowlessMcpBridge`** follows §2 row by row:
  - **Files and Local History:**
    - reads come from disk with LF line ends;
    - edits and replaces go through the folder's writer;
    - Local History reads come from the shared store;
    - review threads go through `ReviewStorage`.
  - **Search, TODOs and Git:** search and TODOs use the bridge's own services, scoped to the folder; `gitStatus` uses
    the folder's `GitService`.
  - **Language tools** open the file on the folder's headless manager first. `workspace_symbols` refuses until a file
    is open (decision 5). `diagnosticsVersion` is 0 until a server reports, as a window answers, so an `edit_file`
    before the first server started still waits for that server's report.
  - **Window-only calls:**
    - tabs, commands, the selection and `open_file` answer empty or refuse;
    - `propose_edit` is refused (decision 3);
    - the debug and Spring tools are refused or report inactive (decisions 4 and 6).
  - `hasWindow()` is false.
- **`McpWindowRouter`:**
  - **Routes.** `LiveWindows.routes` adds the live sets that no window's project matches. An external MCP call about a
    folder that a session holds is answered there instead of opening a window.
  - **`SessionWindows`.** A session's router has the windowless bridge as `home`. A file a window shows goes to that
    window. Otherwise the deepest folder wins (decision 2), and the session takes ties. `openProject` throws.
- **`WindowManager`:**
  - `sessionBridge(home)` gives a session that router.
  - `windowlessBridge(services)` caches one bridge per live set for the app's router.
  - Quit closes the cached bridges.
- **Tests:**
  - `WindowlessMcpBridgeFxTest` (10 tests).
  - `McpWindowlessRoutingFxTest` (2 tests): an external call about a session's folder opens no window, and without
    the lease a window opens; a shown file goes to its window, and a worktree goes to the session.

### Step 6: the harness with no window

- **Tools.** `Tool.NEEDS_WINDOW` lists the tools that need a window:
  - `show_file`, `list_commands`, `run_command`, `propose_edit`, `show_on_map`;
  - the debug tools;
  - the Spring tools.

  `EditoraAgent` leaves them out of the registry when its bridge has no window.
- **Prompt.** `SystemPrompt` has a windowless variant. It has no `<editor_state>` and names none of those tools. It
  says that edits are written to disk at once, each with a Local History copy. A window's prompt is byte-identical to
  before. `AgentSession` sends no editor state when the bridge has no window.
- **ADE chats** (`AdeChatPlace`, from M3):
  - `ops().editorBridge()` returns the folder's bridge: a lease on the folder's services, a `WindowlessMcpBridge`, and
    `WindowManager.sessionBridge` around it. The bridge is built when the Editora Agent starts.
  - The new `Place.ended` hook releases the lease when the chat's agent ends (`AgentSession.dispose`: Stop, archive,
    or a new agent).
  - A chat in a private folder has no bridge.
- **Exit test: `WindowlessAgentTurnFxTest`.** An Editora Agent with a `FakeModelServer` works on a folder that no
  window has. Over two turns:
  1. `read_file` starts no language server.
  2. `edit_file` writes to disk with a Local History copy first, and waits for the fake gopls's report.
  3. `run_tests` runs `go test -json ./...` through the folder's tracker and reads one pass and one fail.

  The model is offered none of the window-only tools. With the old `diagnosticsVersion` (-1 before the first server),
  `edit_file` said "no errors or warnings" before the server reported, and the test fails.
- **Also:**
  - `WindowlessToolsTest`: the filtered registry and the windowless prompt.
  - `AdeSessionsFxTest`: a chat's lease is taken once, released when its agent ends, and taken again by a new agent.

### Step 7: the M2 A/B (2026-12-08)

`feat/ade` after M2 (`1768498a8`, which also has #2172 and #2176) against `feat/ade` just before #2169
(`5cc0335fe`), started once the machine had been quiet for 5 minutes (load average 1.3).

- **`scripts/perf-ab.sh 5cc0335fe 3`, every default mode.**
  - Nothing is ▲ (worse beyond the spread). Typing, scrolling, highlighting, idle, opening a 20 MB file and Find are
    unchanged or better.
  - Two modes were ▲? (worse but within the spread) as the load rose to 6–8 during the run:
    - `save` (FX +38 %, CPU +51 %, against spreads of 74 % and 54 %);
    - `memory`'s tab open (+22 %, against a spread of 26 %).
  - Within save, one slow new run carried the median. Its stalls were JavaFX render and CSS work; the sampled app
    frames (the config writer, Java code changes, the minimap) are not M2 code.
- **Re-run: `PERF_MODES="save memory:30" scripts/perf-ab.sh 5cc0335fe 5`.** It is not a clean run. It started at load
  1.4, but other sessions' Maven builds pushed the load to 4–9 from rep 3 on, so the spreads are wide (save 136–199 %,
  tab open 85 %).
  - Still nothing is ▲. Save came out 20 % *better* (FX) and 7 % better (CPU); the earlier ▲? on save was noise.
  - Tab open is ▲? again (+13 %). The new build was slower in 7 of the 8 tab-open pairs across both runs. The two
    pairs run under load 3 differ by +5 % and +6 %, under the 10 % bar.
  - None of that cost is M2's. The memory mode opens files with no project, so no window takes a services lease
    and M2's services code never runs. The quiet pair's sampled profiles match frame for frame (markdown scroll
    anchor, line highlighter and gutter CSS, render sync), and no `com.editora.project` frame appears in either
    profile.
- **Tab-open re-run, 2026-12-09: `PERF_MODES=memory:30`, 7 interleaved reps, same two builds.** Load average 2.2 at
  the start, 5.1 at the end. Every memory metric is within 1 % (tab open 315 vs 316 ms FX, 311 vs 311 ms wall;
  heap per tab 4.95 vs 4.98 MB). Nothing ▲ or ▲?: the +5–6 % was noise.
- **Startup: `scripts/measure-startup.sh`, 15 interleaved rounds per build.** It ran under `xvfb-run` with source
  launchers (`java -cp target/classes:perf-cp.txt com.editora.Launcher`) and a clean config, opening one file.

  | Phase (median ms from process start) | before M2 | after M2 | Change |
  |---|---:|---:|---:|
  | config-loaded | 651 | 648 | −0.5 % |
  | controller-init | 1805 | 1789 | −0.9 % |
  | window-shown | 2341 | 2289 | −2.2 % |
  | first-paint | 2772 | 2816 | +1.6 % |

  Startup is unchanged. A project window adds one `toRealPath` and a lease, and nothing is built until a tool asks.
  Xvfb renders in software, so absolute times are about 3× a real display's.
- **One windowless set's memory in Editora itself.** This was measured on the Editora repo after the set's classes
  were loaded. The set's language servers are separate processes.

  | What the set has built | Live heap | RSS | Threads |
  |---|---|---|---|
  | A lease, nothing built | +0 MB | +0.6 MB | +0 |
  | `git()` and one status | +0 MB | +4.7 MB in all | +1 |
  | `lsp()`, the headless manager with no server | +0 MB | | |

  The servers set the real cost. Per the LSP memory bench ([ade-lsp-memory-2026-12.md](ade-lsp-memory-2026-12.md)):
  - jdtls settles at 1.0–1.3 GB, peaking at 1.9 GB while it indexes;
  - TypeScript is about 565 MB, pyright about 165 MB.

  Without jdtls, a set is a few MB plus whatever light servers its files start.

### Left after M2

- **Two Local History recorders.** M3's `AdeHistoryRecorder` serves an ADE chat's ACP writes through
  `AgentSession`. Step 4's `HistoryRecorder` with `WindowlessWriters` serves the bridge's writes (a rename,
  `replaceBuffer`). They do the same thing for the same bucket and should become one.
- **The Tests window as a view over `TestRunTracker`** (see step 3).
- **Startup on a real display.** The A/B above ran under Xvfb. A run on the Mac, with hardware rendering and a
  packaged app, would confirm it.
- **Windowless debugging** (decision 4).
