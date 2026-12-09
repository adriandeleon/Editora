# Activity view — design (2026-12-08)

Question from adl: should Editora have its own task manager — not for the OS, but for Editora's insides?

**Answer: yes.** Build it as a small, mostly read-only view called **Activity**. It sits on top of
registries Editora already has, costs nothing while closed, and answers one question the app cannot answer
today: *what is running right now, and what is it costing me?*

## Why

Editora runs a lot of work the user never sees:

- language servers (jdtls, lemminx, Spring Boot, gopls, rust-analyzer, …) and debug adapters;
- terminal shells, run configurations, builds and test runs;
- the ACP agents and the built-in Editora Agent, the MCP server, live-collab links;
- indexing, file watchers, remote SSH sessions and port forwards;
- plugins, which run inside Editora's own process.

When the fans spin up or typing lags, the user cannot tell which of these is to blame. Recent bugs
looked exactly like that:

- **jdtls "stuck working"** (2026-12-06). It was a full re-index after a Gradle sample failure wiped the
  workspace. The user saw a busy indicator and nothing else.
- **Idle CPU** (release review 2026-12-07, fixed in #2152). Editora used CPU while doing nothing, and
  finding the cause took a profiler.
- **Orphaned servers.** `ProcessRegistry` exists because servers outlived the app. Nothing shows the user
  which servers are alive *now*.
- **Plugins are beta** (PR #2107). Users will want to know whether a plugin slows Editora down. That is
  the reason Chrome built its task manager.

The other big IDEs have something like this: VS Code's Process Explorer, IntelliJ's Activity Monitor
(under Help › Diagnostic Tools), and Chrome's Task Manager.

### How it fits with what exists

| Surface | Answers |
|---|---|
| Doctor | Is everything installed and set up? |
| Status-bar busy indicator | Is something running? |
| **Activity** | What exactly is running, and what does it cost? |

## What Editora already has

Most of the data is already collected. The view is mainly a new way to show it.

- **[ProcessRegistry](../src/main/java/com/editora/process/ProcessRegistry.java)** is the live set of long-lived
  child processes, with PIDs, a ledger and `killTree`. `track(Process)` is called from 11 places: LSP
  (`LanguageServerSession`), DAP (`DapClient`), terminals (`PtyChannel`, `TerminalCoordinator`), runs
  (`RunService`), builds (`BuildService`), ACP agents (`ProcessAcpTransport`), `RemoteWatcher` and
  `JvmLspSmoke`. It does **not** record a label or which window owns the process.
- **[BackgroundTasks](../src/main/java/com/editora/ui/BackgroundTasks.java)** is a per-window list of
  running work, with a label and optional cancel (#770). There is one per `MainController`. Today only
  the status bar reads it.
- **[OffFx](../src/main/java/com/editora/perf/OffFx.java)** runs disk work on *named* virtual threads.
  [`BlockingSites`](../src/main/java/com/editora/perf/BlockingSites.java) shows the pattern to copy:
  nobody listens in normal use, so each call costs one volatile read.
- **Plugin calls** already go through one wrapper:
  [`PluginCoordinator.register` → `guarded(name, loader, …)` and `withLoader`](../src/main/java/com/editora/ui/PluginCoordinator.java).
  That is the obvious place to time each plugin call.
- **`jdk.management`** is already in `module-info.java`. It gives `com.sun.management.OperatingSystemMXBean`
  (process CPU load), `ThreadMXBean` (CPU time and bytes allocated per thread), `HotSpotDiagnosticMXBean`
  (heap dumps), plus the standard memory, GC and buffer-pool beans.

## The view

### Where it lives

An **editor tab**, one per window like Doctor's (`ActivityPane`, a `TabContent`, owned by
`ActivityCoordinator`). Every window's tab shows the same app-wide data; a tab has room for a table and
needs no new docking code. It follows the editor text zoom, as Welcome and Doctor do.

Entry points (built):

- `view.activity` in the command palette and in the Tools menu, under Doctor;
- clicking the status-bar busy indicator, which is now a segment that runs `view.activity`;
- the Doctor and Troubleshooting pages of the user guide link to it. An in-app link from Doctor's rows is
  left for later.

### Sections

Each section is a collapsible group in one tree table. Rows refresh while the tab is visible.

**1. Editora**

| Row | Source |
|---|---|
| Heap used / committed / max | `MemoryMXBean` |
| GC time, last minute | `GarbageCollectorMXBean` deltas |
| Process CPU % | `OperatingSystemMXBean.getProcessCpuLoad()` |
| Direct + mapped buffers | `BufferPoolMXBean` (Lucene index mmaps show up here) |
| Platform threads | `ThreadMXBean` count |
| UI thread responsiveness | heartbeat lag (see below) |

**UI thread responsiveness.** While the tab is open, a timer posts a `Platform.runLater` every 100 ms and
records how late it ran. The view shows the current lag, the worst lag in the last 10 s, and the longest
stall since the tab opened. JavaFX's internal pulse logger is not a public API, so this is the honest
measure.

**2. Background work** (all windows)

One row per `BackgroundTasks.Task`: label, window or project, running time, and **Cancel** when the task
has a cancel action. This is the status-bar indicator, expanded and covering every window.

**3. Child processes**

The OS is the source of truth: `ProcessHandle.current().descendants()`. Each row gets its label from the
registry when the process is known.

| Column | Source |
|---|---|
| Name | registry label, e.g. "jdtls — editora", "Terminal 2", "Run: SpringApp" |
| Kind | LSP, DAP, terminal, run, build, agent, remote, other |
| Window / project | registry owner |
| PID | `ProcessHandle` |
| CPU % | `ProcessHandle.Info.totalCpuDuration()` deltas between samples |
| Memory (RSS) | per-OS reader, see below |
| Uptime | `ProcessHandle.Info.startInstant()` |

A process's children are summed into its row and can be expanded (jdtls is a wrapper script, then
Python, then Java).

Descendants the registry does not know are listed under **Other child processes**, with their command
line. Short-lived `ProcessRunner` commands show up there for a moment, which is fine. A *long-lived*
process there is a bug: something spawned a server without tracking it. The view doubles as a check for
that.

`RemoteProcess` rows show the host and no CPU or memory in v1; their PID belongs to another machine.

**4. Plugins**

One row per enabled plugin: number of calls, total time on the UI thread, slowest call, and errors
caught by `guarded`. Timing starts when the tab opens (see "Cost"). Per-plugin *memory* is not possible,
because every plugin shares Editora's heap. The view says so instead of showing a made-up number.

### Actions

| Action | Rows | Notes |
|---|---|---|
| Cancel | background work | only when the task has a cancel action |
| Restart | LSP, DAP | reuses the existing restart commands |
| Stop | any tracked process | `ProcessRegistry.killTree`; asks first for terminals and runs, because they hold the user's work |
| Copy command line | any process row | the full command line the OS reports |
| Copy report | whole view | plain text for bug reports, in the style of Doctor's report |
| Open log (later) | LSP, DAP, run, build | jumps to the existing log or console |
| Reveal (later) | terminal, run | focuses its tab or panel |
| Heap dump… | Editora (v2) | `HotSpotDiagnosticMXBean.dumpHeap` to a chosen file |

Deliberately left out: **Force GC** (it hides the real number rather than helping), and killing
untracked processes (we don't know what they are).

## Measuring memory per child process

`ProcessHandle.Info` gives CPU time but no memory, so each OS needs its own reader behind one interface.
No new dependency: OSHI would pull in JNA, which the r/java review wants gone.

| OS | Reader | Cost |
|---|---|---|
| Linux | `/proc/<pid>/statm` (resident pages × page size) | one small file read per PID |
| macOS | `proc_pidinfo(PROC_PIDTASKINFO)` through FFM (`MacMemory`); one `ps -o pid=,rss= -p <pids>` if it cannot bind | no program started per sample |
| Windows | FFM call to `K32GetProcessMemoryInfo`; fall back to `tasklist /fo csv` | one native call per PID |

Readers run off the FX thread. If a reader fails, the cell shows "—"; it never shows an error dialog.

## Cost

The rule is "no change may make Editora slower" ([performance.md](performance.md#per-change-check)).

- **Closed: zero.** No sampler thread, no timer, no listener. Plugin timing and named-work timing sit
  behind a volatile flag, like `BlockingSites`: one volatile read per call while nobody watches.
- **Open: sample every 2 s** on one virtual thread named `activity-sample`, then post a single model
  update to the FX thread. The table updates rows in place instead of rebuilding.
- **Hidden tab** (another tab in front, or the window minimised): sampling pauses.
- Budget, checked by test: the FX-thread part of one update stays under 2 ms with 50 rows. A closed tab
  starts no thread.

## Changes needed in existing code

All additive. No existing signature changes.

1. **`ProcessRegistry.track(Process, ProcessLabel)`**, where `ProcessLabel(kind, displayName,
   ownerWindowId)`. The existing `track(Process)` stays and maps to kind "other". The 11 call sites
   switch over one by one.
2. **`BackgroundTasks`**: a static app-wide view across windows (via `WindowManager`), plus a start time
   on each `Task` for the running-time column.
3. **Plugin timing** in `PluginCoordinator.guarded` and `withLoader`. Every plugin entry point must go
   through one of them; part of v1 is checking that tool-window content, menu items, status segments and
   level-2 decorators all do. The plugin API (`PluginContext`) does not change. Rule: plugins survive
   releases.
4. **Named-work stats (v2)**: `OffFx` and other named threads add their running time to a bounded map
   while the view is open. This makes virtual-thread work visible by name. `ThreadMXBean` cannot list
   virtual threads, so without this, `OffFx` work only shows up as anonymous carrier-thread CPU.

## Phases

**v1: the view (built 2026-12-08, branch `feat/activity-view`).** All four sections (plus "On other
machines" for remote processes); Cancel, Restart, Stop, Copy Command Line, Copy Report as buttons, row
menu and `activity.*` commands; Linux, macOS and Windows memory readers (the Windows one through FFM, with
`com.editora` added to `--enable-native-access` in the launchers, and `tasklist` behind it); registry labels
at all 11 call sites; plugin call timing in `PluginCoordinator.guarded`, plugin start and
`PluginDecorations.withLoader`; strings in all eight catalogs; `user-docs/guide/activity.md`.

**v2: depth.** Open log and Reveal; a link from Doctor's server rows; named-work stats; heap dump; a "what
changed" sparkline per row (last 2 minutes, kept only while open).

**v3: only if v1 shows a need.** A low-rate always-on stall recorder, so a hang from *before* the tab
opened can still be explained. Possibly via JFR (`jdk.jfr`, not in the module graph today; check the
jlink size first). Possibly a plugin-API read of the plugin's own timings, for plugin authors.

## Tests

- Unit: the `/proc/statm` and `ps` parsers; descendant-tree grouping and summing; registry labels;
  `BackgroundTasks` across windows; plugin timing with a fake clock.
- Regression for the "untracked" grouping: a process spawned without `track` lands under
  **Other child processes**.
- FX layout test in the style of `DoctorPaneLayoutFxTest`.
- Perf guard: with the tab closed, no `activity-sample` thread exists and the plugin-timing flag is off;
  with it open, one update stays within budget.

## Decisions (adl, 2026-12-08)

adl took the recommended answer on all five.

1. **Name: Activity.** Not *Process Explorer* or *Task Manager*; "Tasks" is already used by run tasks
   and the ADE Plan/Tasks.
2. **Placement: an editor tab**, like Doctor. Not a tool window or a separate window.
3. **Stopping terminals and runs: confirm every time.**
4. **Always-on stall recorder: not in v1.** It stays a v3 idea, built only if v1 shows a need.
5. **Windows memory: FFM call to `K32GetProcessMemoryInfo`**, with `tasklist` as the fallback.
