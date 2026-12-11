# ADE smoke test on Windows, 11 December 2026

A Windows check of the ADE work that landed on `feat/ade` on 2026-12-10: the Run pane's Running section (#2270,
whose Windows scanner had only fixture tests), the projects sidebar, the mode and model pickers, New session, a
worktree session, split view, the PR pane's empty state, the ADE launch and quit, and the ADE tests. It ran against
`feat/ade` at `5e06e3aae` (#2269 and #2270 merged). The format follows [ade-smoke-2026-12.md](ade-smoke-2026-12.md).

**Result:**

- Every GUI check passes on Windows. The Running section finds a server the agent started, one started outside the
  ADE and one started in the ADE's Terminal pane. Each has the right label, port and provenance. Stop asks first and
  ends the whole process tree.
- The ADE tests failed on Windows: 34 of 896 in the run of every `Ade*Test` and `com.editora.process` test. All of
  the failures were in the tests, not the product: line endings, POSIX paths, a gitdir link written with `/`, and a
  long message compared with the status line, which cuts it.
  Fixed here. Five ADE FX classes are now tagged `windows-fx`, so CI keeps checking them on Windows.
- Two fixes in the product: an Other folders heading in the sidebar hid the folder's own name (S1), and the
  composer bar cut the agent's name and Attach files short with a side pane open or in a split view (L3, fixed as S2).
- **F6 (white window) came back** and has a cleaner reproduction now. It is not fixed; see [F6](#f6-the-white-window-came-back).
- Four Low findings: L3 is fixed here, L1 in #2285, and L2 and L4 are listed at the end.

## Platform

| Machine | Display | Notes |
| --- | --- | --- |
| Windows 11 VM, 2 vCPUs, Temurin 25.0.5.1, Git 2.56.1.windows.2 | 5988 × 3066 at **200 %** (192 dpi) | Driven by one-shot, visible, non-elevated desktop tasks |

The VM has no Maven, so the build was made on Linux (`test-compile`). Its classes, test classes and dependencies
went to the VM, with the JavaFX jars swapped for the `win` ones. The tests ran with the JUnit console launcher, with
surefire's system properties. The app ran from the same class path (`com.editora.Launcher`) with a scratch
`EDITORA_CONFIG_DIR`, keymap `cua`, and the test suite's `FakeAcpAgent` (`ok`) as Claude Code. The agent command was
a `.cmd` file that starts a small Java `ServerSocket` server (`Serve.java`, in the project) as the agent's own child,
then the fake agent. That way the Running section had an app the agent started.

**Two things slowed the run.**

- **A Windows Update restart.** At 23:49:58 `MoUsoCoreWorker.exe` restarted the VM ("Operating System: Service pack
  (Planned)"). It signed the user out, so the GUI checks waited until adl signed in again.
- **Defender.** After the restart, Microsoft Defender's real-time scan used about 25 CPU-minutes on the 2 vCPUs. It
  scanned every file the tests' Git repositories wrote. While it ran, a test JVM's class loading and `git` slowed
  down by several times.

## Results

✅ pass, ❌ fail (fixed here unless it says otherwise), ⚠️ pass with a finding.

| # | Check | Windows 200 % |
| --- | --- | --- |
| 1 | Running section: a server the agent started | ✅ `java Serve.java` · `:18765 · started by the agent · pid 7292`, with Open and Stop. It was found by ancestry: its parent is the agent's process. |
| 1 | Running section: servers started outside the ADE | ✅ A server on 18775 that starts a child on 18776, both from the desktop: two rows, `outside the ADE`. A server run in the ADE's Terminal pane (full path) is `:18795 · outside the ADE`. |
| 1 | Open | ✅ Opens `http://localhost:18765` in the default browser; the server answered. |
| 1 | Stop | ✅ Stop on the 18775 row asks "Stop java (pid 6508) on :18775? It wasn't started by Editora.", with Cancel as the default. Stop then ends 6508 **and its child 5272**, and both rows leave. Stop on the agent's row asks too and ends only that server; the agent keeps running. ⚠️ L1 |
| 1 | Log | Not run in the GUI: the fake agent runs no shell command that names a log file. `AdeRunningAppsTest` and `AdeRunningSectionFxTest` cover it, and they pass on Windows. |
| 1 | `ListeningParsersTest`, `ListeningScanTest`, `AdeRunningAppsTest`, `AdeRunningSectionFxTest` | ❌ → ✅ The netstat scan's real test (`thisOsScanFindsARealServerInTheFolderAndStopEndsIt`) passes. So does `aRealServerAChildJvmRunsInTheFolderIsFoundAsTheAgents`. Two fixture tests used POSIX paths (T3). The `/proc` test skips, as it should. |
| 2 | Projects sidebar | ❌ → ✅ The chats are listed under Other folders. Its heading was cut to `~\ade-s…`, which hid `proj` (S1). |
| 2 | Mode and model pickers | ✅ The composer's pickers list the agent's catalog ("Model One — fast", "Model Two — careful", "Ask — asks first", "Code — edits"…). A pick sticks, and the split view keeps each chat's own picks. ⚠️ L4; L3 fixed (S2) |
| 2 | New session | ✅ Ctrl+Shift+N, the button, and the trust question for a new folder. W2 is fixed: the labels have their padding. |
| 2 | Worktree session | ✅ `#write notes.txt` with Own worktree makes `agent/write-notes-txt` from `main`. The header reads `proj main → agent/write-notes-txt +1 −0`, the turn card says `notes.txt (new)`, and the Run pane follows the worktree's folder. |
| 2 | Split view | ✅ From the palette: "Left side" and "Right side (focused)"; a sidebar pick fills the focused side. W5 is fixed: the status line drops the "pick a session" hint. Toggling again closes the split: "Split view closed." |
| 2 | PR pane, empty state | ✅ "The repository has no remote." once, with Open PR… disabled. With no session open: "No session is open. Open one to see its folder here." W4 and S10 did not show. |
| 3 | `--ade` launch | ⚠️ The ADE opens on the project. **F6:** the first launch stayed white until a click in it. |
| 3 | Start with ADE | ✅ With `startWith: ade` and no arguments, only the ADE opens, with the last chat as a read-only preview. |
| 3 | Quit when the last window closes | ✅ Closing the ADE with a server running in its Terminal pane asks "Closing this window ends what these terminals are running." (L2). Close Window then ends the app, the terminal's server, both agents and the agent's server. Ctrl+Q with nothing running quits at once. |
| 4 | `AdeClassesNotLoadedTest`, `ArchitectureTest` | ✅ (`ArchitectureTest`'s Gson rule takes 179 s on the VM) |
| 4 | `windows-fx` ADE tests | None of the ADE classes was tagged. The five ADE FX classes that failed on Windows are tagged now (T4). |
| — | Every `Ade*Test` and `com.editora.process` test | ❌ → ✅ 34 failures in 896 tests, all in the tests (T1–T3; the other four came from this run's own class path). After the fixes, every one of them passes on Windows. A re-run found one more test bug (T5). The window-build timeouts during the Defender scan are covered under [Load](#load-not-a-finding). |

| Three rows, and where each came from | After Stop on :18775 (its child went too) |
| --- | --- |
| ![Running: three rows](images/ade-smoke-windows-2026-12-11/running-three-rows.png) | ![Running after Stop](images/ade-smoke-windows-2026-12-11/running-after-stop.png) |

![Stop asks first](images/ade-smoke-windows-2026-12-11/running-stop-asks.png)

| Worktree session | Split view |
| --- | --- |
| ![Worktree session](images/ade-smoke-windows-2026-12-11/worktree-session.png) | ![Split view](images/ade-smoke-windows-2026-12-11/split-view.png) |

![PR pane, no remote](images/ade-smoke-windows-2026-12-11/pr-pane-no-remote.png)

## Fixed in this pull request

Each fix has a test that fails before it and passes after it, on Windows (T1–T3, T5) or everywhere (S1, S2).

**(T1) Line endings: Git for Windows sets `core.autocrlf=true`.** The system `gitconfig` that Git for Windows
installs says `core.autocrlf true`, and so do GitHub's Windows runners. A checkout, `stash apply`, `read-tree -u`
or a snapshot restore then writes CRLF where the test wrote LF, and the tests compared the text. This hit 27 tests in
`AdeHandOffTest`, `AdeWaysBackTest`, `AdeWaysBackGitFailureTest`, `AdeWorktreesTest`, `AdeWorktreeSnapshotsTest`,
`AdeWorktreeSessionsFxTest`, `AdeSessionHeaderFxTest` and `AdeWaysBackFlowFxTest`. Their repositories now set
`core.autocrlf false`, as `GitTestRepo`, `PatchWriterTest` and the other Git tests do.

The product is right as it is. Git follows the user's own setting, so a file handed off to a worktree comes back
with the line endings that user's checkouts have, and nothing is lost. The product's `git` runner keeps stdout
and stderr apart (`ProcessRunner.Result`), so Git's "LF will be replaced by CRLF" warnings do not reach the output
it parses.

**(T2) `AdeWaysBackGitFailureTest.copy` left every copy linked to its template.** The test copies a repository and
its worktree once per failing `git` call. It rewrote the worktree's two links (`tree/.git`,
`.git/worktrees/tree/gitdir`) by replacing `C:\…\template`. Git for Windows writes them as `C:/…/template`, so
nothing was replaced and each copy worked on the template's repository. The result was "it works with no failure"
failing, and `IndexOutOfBoundsException`s when the number of calls changed between runs. The copy now replaces both
spellings.

**(T3) POSIX paths in fixtures.** `/p`, `/r` and `/tmp/a.log` are not absolute on Windows, where they are relative
to the current drive, and a relativized path prints with `\`.

- `AdeRewindFxTest` now builds its folder as `Path.of("/p").toAbsolutePath()`.
- `AdeWaysBackFlowFxTest` says the folder as the OS prints it.
- `AdeFolderPanesFxTest`'s fake IDE records paths with `/`.
- `AdeRunningAppsTest` uses an absolute path of this OS for the log.
- `ListeningScanTest`'s `lsof` fixture test is the macOS scan on POSIX paths, so it skips on Windows.

The product code was right: a chat's folder is always absolute.

**(T5) A long refusal was compared with the status line.** `AdeSessionHeaderFxTest.handOffMoves…` waited for
the status line to read the whole "The project folder … has an uncommitted change (mine.txt): commit or stash it
first, …" message. The status line cuts a message at 200 characters and adds ` …`, and the whole message stays in
the Message Log. With Linux's `/tmp/junit-…` the message fits. With Windows' `C:\Users\…\AppData\Local\Temp\junit-…`
it is 216 characters, so the wait never matched. The test now waits for the whole message in the Message Log, and
checks that the status line shows `StatusBar.echoLine` of it, as `NoUndoGuardFxTest` does.

**(T4) The ADE FX classes that behave differently on Windows are tagged `windows-fx`.** The five are
`AdeWorktreeSessionsFxTest`, `AdeSessionHeaderFxTest`, `AdeWaysBackFlowFxTest`, `AdeFolderPanesFxTest` and
`AdeRewindFxTest`. They touch Git, paths and sessions, which is what the slice is for ([testing](testing.md)).

- On the 2-vCPU VM they take about five minutes together. Most of that is `AdeWorktreeSessionsFxTest` (165 s),
  `AdeSessionHeaderFxTest` (69 s) and `AdeWaysBackFlowFxTest` (67 s).
- The `windows-fx` job took 8½ minutes on 2026-12-10, so it stays well under its 25-minute budget.
- The pure ones (`AdeHandOffTest`, `AdeWaysBack*Test`, `AdeWorktree*Test`, `AdeRunningAppsTest`,
  `ListeningScanTest`) already run on Windows in `full-tests.yml`'s pure suite, with the `full-ci` label.

**(S1) An Other folders heading hid the folder's own name.** A folder that is no project is listed by its path,
with the home folder as `~`. Beside "Add as project" in the 260 px sidebar, `~\ade-smoke\w11\proj` was cut at the
end to `~\ade-s…`. Two scratch folders under the same parent would read the same. A folder heading is now cut at the
front (`…\w11\proj`), and a project heading, which is a name, is still cut at the end. Linux cuts the path the same
way; Windows just showed it. Test: `AdeSidebarProjectsFxTest.aLongOtherFolderHeadingKeepsTheFoldersOwnName`.

![The heading before the fix](images/ade-smoke-windows-2026-12-11/sidebar-heading-before.png)

**(S2) The composer bar cut the agent's name and Attach files short (L3).** The composer bar's agent name and
Attach files gave way when the bar was short (U3). At 200 % with a side pane open they read "Claude C…" and
"Attach f…", and in a split view "Claude Co…" and "Attach fil…". The bar now gives way in steps, as the M6 smoke's
S4 did for the sidebar header and the Diff pane:

1. Attach files shows its clip alone. Its tooltip and accessible text still name it.
2. The agent's name is hidden. The chat's row in the sidebar names the agent too.

Nothing on the bar is cut short. The chips and Send stay whole, as before, and each step comes back once there is
room. Test: `AdeComposerFxTest.aShortBarShowsTheClipAloneThenDropsTheAgentsNameCuttingNothingShort`, which lays the
composer out at its whole width, then 20 px short, then shorter. It fails before the fix: at 20 px short the words
stay and are cut.

Checked on Linux under Xvfb (1×) and on the VM (200 %):

- Linux, window at its default width with the Diff pane open: the bar shows Attach files whole with Model One and
  Ask, and the clip alone with Model Two and Code. In the split view each side takes the step its own picks need.
  At 1,100 px both sides hide the agent's name. Wider again, both words come back.
- Windows, 1,200 × 750 at 200 %: with the PR pane open, the bar takes both steps; Model Two, Code and Send are
  whole. In the split view the left side keeps "Claude Code" with the clip alone, and the right side's read-only
  preview shows both whole.

| Windows, PR pane open | Windows, split view |
| --- | --- |
| ![Composer bar with the PR pane open](images/ade-smoke-windows-2026-12-11/composer-pane-open-after.png) | ![Composer bars in the split view](images/ade-smoke-windows-2026-12-11/composer-split-after.png) |

The new window showed F6 once more: white, with an idle app, until a click in its content.

## F6: the white window came back

[ade-smoke-2026-12.md](ade-smoke-2026-12.md) F6: on 2026-12-08 the ADE once stayed white until the first click, and
it did not happen again in four tries. It happened again here, under load, with nothing covering the window.

1. **Conditions.** It was the first `--ade --project` launch after the Windows Update restart, with Defender's scan
   and a test JVM using both vCPUs. The JVM got its first CPU about 6½ minutes after it was started, at 0.25 CPU
   seconds in 3 minutes.
2. **The window stayed white.** It stayed 2560 × 1600 at (1714, 457), 192 dpi, focused. Nothing covered it and it
   was not moved. Every one of the 7,370 pixels sampled was white, 250 s after the toolkit started.
3. **Thread dump, taken before any click.** Every thread was idle:
   - the JavaFX Application Thread was in `WinApplication._runLoop`;
   - `QuantumRenderer-0` was parked, waiting for work;
   - the JavaFX-Launcher was parked in `launchApplication1`, so `start()` had returned;
   - `main` was in `Application.launch`.
4. **A hover did not paint it, and neither did a click on the title-bar row.** The ADE's stage is
   `StageStyle.EXTENDED`, so for Windows that row is a caption: JavaFX gets no event from it.
5. **One click in the content painted the whole window at once:** the sessions, the empty state, the Diff pane and
   "ADE ready.". Nothing else had changed.
6. **It did not come back.** The relaunch at lower load (Start with ADE) painted normally.

| Before the first click | After one click in the content |
| --- | --- |
| ![White window](images/ade-smoke-windows-2026-12-11/f6-white-before-click.png) | ![Painted after a click](images/ade-smoke-windows-2026-12-11/f6-after-content-click.png) |

What this shows:

- The scene was built and nothing was blocked. The frame JavaFX drew while the machine was starved never reached
  the screen, and nothing dirty asked for another one until a JavaFX input event did.
- The IDE window uses `StageStyle.EXTENDED` too (`WindowManager.buildWindow`, behind the setting), so this may not
  be the ADE's alone.

No fix was guessed. The next step is a reproduction on demand: a CPU burner on every core while `--ade` starts, with
the IDE window started the same way for comparison. If it reproduces, compare `StageStyle.DECORATED`. If only
`EXTENDED` shows it, a repaint requested once the window is first shown and laid out would be the fix to try.

## Load, not a finding

In the re-run during Defender's scan, three `AdeSessionHeaderFxTest` tests timed out:

- `aPromptSentDuringAWayBackWaitsInTheComposer` and `theSessionMenuGraysWaysBackThatCannotActWithTheReason`: the FX
  thread was still building the test's window (`ExportCoordinator.<init>`, `MarkdownSettingCommands.<clinit>`)
  after the harness's 20 s, in `FileInputStream.open`, because each class file was being scanned.
- `handOffMovesTheChatToAWorktreeAndBackWithItsChanges`: it waited 30 s for a `git` refusal.

All three passed in the first run, and `handOffMoves…` got past that wait there.

**Re-run at lower load:** two separate causes.

- `handOffMoves…` was not load. It failed again with a 216-character refusal that the status line had cut, and
  it is fixed in this pull request (T5).
- `aPromptSent…` timed out once more in a second run started right after fresh class files were unpacked. The FX
  thread was in `StyleManager.processStylesheets` for the JVM's first window, and a two-assertion tag test in the
  same run took 33 s. With the fix in, the next run passed all 25 tests (`AdeSessionHeaderFxTest`,
  `AdeSidebarProjectsFxTest`, `FxTestTagsTest`). `aPromptSent…` was again the class's first test and took 26 s,
  most of it for that first window.

The first window a cold JVM builds on the 2-vCPU VM during a scan can pass the harness's 20 s. In the
`windows-fx` job that cost comes once per JVM, and the job's 51 classes already pay it.

## Open findings

1. **L1: the Stop question for an app the agent started says "It wasn't started by Editora."** The row says
   "started by the agent". It is true, since Editora started the agent but not the app, but the two read as if they
   disagree. Wording for the agent's rows: "The agent started it, not Editora." **Fixed in #2285 (F3).**
2. **L2: the Close Terminal question lists `java.exe (java.exe)`.** The program's name and the command are the
   same, so the row repeats itself. This is the shared terminal's question, not an ADE one.
3. **L3: the composer bar squeezes its labels.** With a side pane open, "Model Two" squeezes "Claude Code" and
   "Attach files" to "Claude C…" and "Attach f…", and the split view to "Claude Co…" and "Attach fil…". This is the
   S4 pattern. **Fixed here (S2).**
4. **L4: New session's Model and Mode list only "Agent default" until that agent has run once.** After one session,
   the dialog lists the agent's catalog. Expected, since the catalog comes from the agent, but on a first session
   the pickers look empty. A hint ("The agent's models show once it has started") would explain it.
5. **F6:** above.

## Not findings

- **A process in another logon session is not listed.** A server started from the SSH session (session 0) was not
  listed, while the same server started from the desktop was. A JVM in the desktop session cannot open a process
  of another logon session (`ProcessHandle.of` is empty), so the scan cannot read its owner. A user's own servers
  run in their session, so this only matters for test setups like this one.
- **The known limit holds:** a process started with a relative path (`java Serve.java`) cannot be placed in the
  folder from its command line on Windows ([ade-side-panes.md](ade-side-panes.md)). A Terminal pane run was checked
  with a full path.

## How it was run

- **Build.** `mvn -o test-compile` on Linux. The VM got `target/classes`, `target/test-classes`, the test-scope
  dependencies (`dependency:build-classpath`) with `javafx-*-win.jar` for the Linux ones, `pom.xml` and `src/`
  (`ChildLocalePolicyTest` and `AdeWindowOpenerTest` read the sources), and `junit-platform-console-standalone`.
- **Tests.** `java -cp <test-classes;classes;lib\*;console-standalone> org.junit.platform.console.ConsoleLauncher
  execute --select-class=…`, with surefire's `glass.platform=Headless`, `prism.order=sw` and the `editora.*`
  properties. Leave the JUnit jars out of `lib`, since the console jar has them. Run with `-cp`, not `-jar`:
  `AdeClassesNotLoadedTest` starts a child JVM on `java.class.path`.
- **Detaching.** A long run was started with `Win32_Process.Create`, so a dropped SSH connection could not end it.
  It still died with the Windows Update restart. PowerShell 5's `*>` writes UTF-16, so `findstr` cannot search the
  log; use `Select-String`.
- **GUI.** The same driver as the M6 Windows smoke (`do.ps1`). Each step is a one-shot scheduled task in the
  desktop session: `CopyFromScreen`, `mouse_event`, `SendKeys`, and `WM_CLOSE`. The `fg` verb only finds Java
  windows, so focus a browser some other way.
