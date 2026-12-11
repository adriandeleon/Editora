# ADE re-check on Linux, 2026-12-11

This re-check tested `origin/feat/ade` at **360ef2a11** (Merge PR #2281). It covers everything merged on 2026-12-10
and 2026-12-11, from #2252 on.

**Setup:**

- JDK 25 (`~/.jkit/global/jdk`), `--ade`.
- A fresh `EDITORA_CONFIG_DIR` and `HOME` in a scratch folder, with a clean environment (`env -i`).
- Xvfb `:417` at 1600 × 1000, Prism `sw`, no window manager, xdotool.
- Agents:
  - `FakeAcpAgent ok` as the Claude agent;
  - `FakeAcpAgent replay` with a fixture as Gemini;
  - the real `claude` CLI behind a wrapper that logs its arguments and fakes `auth status`, never signed in.
- Project: a scratch Git repo `proj`, with worktrees `agent/rc1` and `agent/rc2`.

The method is the one of the M6 re-check of 2026-12-10.

**Counts:**

- 19 checks pass and none fails outright.
- 5 Low findings are fixed in this PR (F1–F3, F5, F6), each with a regression test.
- Windows smoke L4 (#2284) is fixed here too, because it is the same dialog as F6.
- Observations 1, 2 and 5 are fixed in the second pass, after the first report.
- F4 and observation 3 were questions for adl. Both are decided (yes): F4 is fixed in `fix/ade-terminal-chat-chords`,
  observation 3 in #2305.

## Checks

| # | Area (PR) | Result | Evidence |
|---|---|---|---|
| 1 | First-run card turns AI on (#2259) | Pass | "AI is off" card in the empty state; **Turn on AI** sets `aiEnabled` and `agentSupport`; the status line says "AI and the AI Agent are on." ([01](images/ade-recheck-1211/01-first-run-card.png), [02](images/ade-recheck-1211/02-ai-turned-on.png)) |
| 2 | New session dialog (#2252, #2255) | Pass | Worktree and trust choices; the dialog resizes when the worktree is toggled (old N2 is fixed); Model and Mode list the agent's models and modes ([03](images/ade-recheck-1211/03-new-session-model-mode.png)) |
| 3 | Projects sidebar (#2255, #2258) | Pass | **Other folders** heading with **Add as project**, written to `projects.json`; the heading menu (New Session Here, Open in IDE, Collapse); Left and Right fold; **+** opens the dialog on that project ([04](images/ade-recheck-1211/04-other-folders-add-project.png), [05](images/ade-recheck-1211/05-heading-menu.png)). See F6 for where the focus starts |
| 4 | Mode and model pickers (#2252) | Pass | Picking a model or mode in the composer switches it. A refused mode ("Locked") leaves the chip on Ask, and the status says "Agent failed: mode is locked" |
| 5 | Queue while busy, Send now (#2260) | Pass | A prompt sent during a turn waits in a row with **Send now**, **Edit** and **Remove**. Send now stops the turn and sends it ([06](images/ade-recheck-1211/06-queued-while-busy.png)). See F1 |
| 6 | Archive while working (#2261) | Pass | "Archive and stop" is asked first ([08](images/ade-recheck-1211/08-archive-while-working.png)) |
| 7 | Quit counts ADE turns (#2261) | Pass | From the ADE and from the IDE, the question names the working agent ([10](images/ade-recheck-1211/10-quit-counts-turns.png)). See F2 |
| 8 | Push refused while a turn runs (#2261) | Pass | Push, Merge and the rest are greyed, with the tooltip "The session is still working: let its turn end, or stop it, first." ([09](images/ade-recheck-1211/09-push-greyed-while-working.png)) |
| 9 | One plan card, the Plan pane (#2262) | Pass | One card; **Implement** gives "Plan approved"; the Plan pane keeps "Approved plan, turn 5" ([11](images/ade-recheck-1211/11-plan-card.png), [12](images/ade-recheck-1211/12-plan-pane-approved.png)) |
| 10 | Terminal chords (#2263) | Pass, as decided | Typing reaches the shell. `Ctrl+Alt+5` (`tool.ade*`) and `Ctrl+Alt+\` (`ade.toggleSplit`) pass through to the window. See F4 |
| 11 | Split view (#2264) | Pass | A new session fills the focused side; close and restore; after a relaunch both sides come back as previews from the logs ([14](images/ade-recheck-1211/14-split-view.png)) |
| 12 | `AdeSessions` split (#2268) | Pass | No behaviour change seen in any of the above |
| 13 | Running section (#2270) | Pass | An app the agent started is labelled "started by the agent", with **Log**; an app from outside is labelled "outside the ADE". **Log** opens `server.log` in an IDE window; **Open** opens `http://localhost:PORT`; **Stop** asks first, then stops. The empty state reads "Nothing from this folder is running." ([17](images/ade-recheck-1211/17-running-section.png)). See F3 |
| 14 | Syntax colours, light (#2273, #2279) | Pass | Replies' fenced Java and Python, a Write card, and the Diff pane. A tool card's fenced output stays plain by design (`CodeSnippets.guess`) ([15](images/ade-recheck-1211/15-syntax-light.png)) |
| 15 | Syntax colours, dark (#2273) | Pass | Same content in Editora Dark ([16](images/ade-recheck-1211/16-syntax-dark.png)) |
| 16 | Editora MCP tools with only the ADE open (#2275) | Pass | With `mcpSupport` on: `#mcp` lists the `editora` server with `--root` set to the chat's folder; `#mcpcall git_status {}` answers for `proj` and, in a worktree chat, for `agent/rc1` ([20](images/ade-recheck-1211/20-mcp-git-status-ade-only.png)) |
| 17 | Prefer Editora's tools (#2275) | Pass | The `claude` session process is started with `--mcp-config` and `--append-system-prompt-file`, and the appended file holds the Editora tools prompt. The temporary files go at quit |
| 18 | Open in IDE from a worktree chat (#2280) | Pass | **Show IDE window** and **Open Worktree in IDE** leave `projects.json` alone |
| 19 | Mode-switch refusal order (#2281) | Not reproducible live | A CLI that is not signed in accepted Auto, so the refusal path never ran. It rests on `ClaudeCodeAgentTest` |

## Findings

### F1 (Low, fixed): the composer's Stop shrinks to "…" while a turn runs

![Stop as "…"](images/ade-recheck-1211/07-f1-stop-ellipsis.png)

**Seen:** at the default window size with a side pane open, Send and the chips stay whole (U3), but **Stop** beside
them reads "…".

**Cause:** Send and the chips have a minimum width of their own size, and Stop has none.

**Fix:** Stop gets the same minimum.

**Test:** `AdeComposerFxTest.stopStaysWholeBesideSendWhenTheBarIsShort`.

### F2 (Low; Medium where the IDE window is minimized): Quit from the ADE asks from the IDE window

![Quit owned by the IDE window](images/ade-recheck-1211/19-f2-quit-owned-by-ide.png)

**Seen:** with an IDE window open, **File → Quit** in the ADE showed "Quit Editora?" centred on the IDE window, which
was elsewhere on the screen. It was reproduced twice. With the IDE window minimized (on Windows, say), the question
would sit with it.

**Cause:** `WindowManager.quitFromAde` ran the IDE window's `app.quit`, and `CloseCoordinator.confirmQuit` owns its
alert by its own stage.

**Fix:** the quit runs with the ADE window as the question's owner. Each window's unsaved files are still asked about
in that window.

**Test:** `AdeLifecycleFxTest.aQuitFromTheAdeAsksFromTheAde`.

### F3 (Low, fixed): Stop's question says an agent's app "wasn't started by Editora"

![Stop question for an agent's app](images/ade-recheck-1211/18-f3-stop-agent-question.png)

**Seen:** the row says "started by the agent", but Stop asked "Stop python3 (pid …) on :8765? It wasn't started by
Editora."

**Fix:** an app the chat's agent started gets "… The chat's agent started it.". There are two new keys, in all
eleven catalogs. An app from outside keeps its wording.

**Test:** `AdeRunningSectionFxTest.stopsQuestionForAnAppTheAgentStartedSaysTheAgentStartedIt`.

### F4 (Low to Medium for keyboard-only use, decided: yes, fixed): the session chords stay with the shell

![Ctrl+Shift+N in the Terminal pane](images/ade-recheck-1211/13-terminal-ctrl-shift-n.png)

**Seen:** with the focus in the Terminal pane, `Ctrl+Shift+N` did nothing, though the ADE's empty state shows it as
the way to make a session. The same goes for **Focus Chat** (`Ctrl+Shift+J`), **Toggle Chats** (`Ctrl+Shift+.`),
**Previous** and **Next Chat** (`Ctrl+Shift+[` and `Ctrl+Shift+]`) and **Select Mode** (`Ctrl+Alt+.`).

**Cause:** these are `agent.*` commands, and `AdeTerminalPane.PASS_THROUGH` lets through `tool.ade*`, `ade.*` and
the three permission answers. That is the set decided for U8. Its Javadoc says it covers "sessions", but
`AdeFolderPanesFxTest` pins `agent.newSession` as "not in the decided set".

**Question for adl:** add `agent.newSession`, `agent.focusChat`, `agent.toggleChats`, `agent.previousChat`,
`agent.nextChat` and `agent.selectMode` to the ADE's pass-through? These chords take a few keys from the shell
(`Ctrl+Shift+N` and `Ctrl+Shift+J` are free in most shells). A `-agent.newSession` entry would still keep one.

**Proposed batch:** S, a one-line list change plus the test's assertion and the `docs/ade-side-panes.md` line.

**Decided and fixed:** adl said yes. The six commands are in `PASS_THROUGH` (`fix/ade-terminal-chat-chords`).
Tests: `AdeSidePanesFxTest.ctrlShiftNInTheTerminalPaneOpensNewSession` (failed before the fix),
`AdeSidePanesFxTest.aMinusEntryKeepsCtrlShiftNWithTheShell`, and `AdeFolderPanesFxTest`'s decided-set check.

### F5 (Low, cosmetic, fixed): the Run pane's "no test run" text is bold like a heading

**Seen:** "No test run in this folder yet. The agent's runs show here as they go." keeps the `ade-run-summary` bold
style meant for a run's result line ([17](images/ade-recheck-1211/17-running-section.png)). It reads as a third
heading under Running and Last test run.

**Fix:** an `ade-run-none` class with normal weight and the muted colour.

**Test:** `AdeFolderPanesFxTest.theRunTestPanesNoRunTextIsNotBoldLikeARunsResult`. Before the fix the font was Inter
Bold.

### F6 (Low, confirmed and fixed): New Session Here did not put the keyboard in First prompt

**Seen:** the heading's **+** opened the New session dialog with no focus owner: typed keys went nowhere, and Tab
went to the Project box. Because this harness has no window manager, it first looked like the harness's doing.

**Cause:** the FX test shows the bug is real. `AdeNewSessionDialog` asked for the focus in `setOnShown`, and JavaFX's
`Dialog.showAndWait` fires that before the window is on screen. The show then gave the keyboard to **Start** (the
default button), whether the dialog came from a heading or not.

**Fix:** it asks once the window is shown (`Platform.runLater` from `setOnShown`).

**Test:** `AdeNewSessionDialogLayoutFxTest.fromAProjectsHeadingTheShownDialogHasTheKeyboardInFirstPrompt`. It opens the
real dialog both ways; before the fix the focus owner was the Start button.

### Windows smoke L4 (Low, fixed): Model and Mode say nothing before an agent has run

**Seen:** found in #2284's Windows smoke, on the same dialog as F6. Until the agent has run once in the ADE, Model and
Mode hold only "Agent default", with nothing saying more will come.

**Fix:** a line under the two rows, "The agent's models and modes show here once it has started a session.", in all
eleven catalogs. It shows while the agent has offered neither models nor modes.

**Test:** `AdeNewSessionDialogLayoutFxTest.anAgentNotRunYetSaysItsModelsComeOnceItHasStarted`.

## Observations

1. **Stale status line (fixed).** "Stopping the turn…", "Agent failed: mode is locked" and "Claude Code does not offer
   the mode "default"" stayed after switching chats. This was already noted in earlier reviews.
   - **Fix:** a chat's line now goes once neither side shows that chat, unless another line was said since. The chat
     places say their lines through `AdeChatOwner.status(from, text)`, which remembers whose line it is; the clear
     uses `AdeWindow.Echo.unsay`.
   - **Test:** `AdeLifecycleFxTest.aChatsLineInTheEchoAreaGoesWhenAnotherChatIsShown`.
2. **A refused mode is remembered (fixed).** After the agent refused "Locked", the New session dialog still offered
   it as the mode last used.
   - **Fix:** a refusal now reaches the ADE through a new additive `AgentSession.Place.modeRefused`, and the dialog
     forgets the refused mode. The chat's record follows the mode in force.
   - **Test:** `AdeModePickerFxTest.aStartModeTheAgentRefusesSaysWhichModeItKeptAndIsNotRemembered`, which also covers
     5.
3. **MCP is off out of the box.** ADE chats get Editora's tools only when `mcpSupport` is on, and it is off by
   default. With only the ADE open there is no way to turn it on: the ADE has no Settings, and its palette has
   neither the MCP toggle nor **Prefer Editora's tools**. The ADE palette has no theme commands either.
   **Question for adl:** should the ADE offer these switches (in its palette, or on the first-run card)?
   - **Decided and built:** adl said yes. `feat/ade-switches` puts `view.toggleMcp`, `agent.togglePreferEditoraTools`
     and the `theme.*` commands in the ADE's palette, and a line offering Editora's tools on the first-run card
     (`AdeSwitchesFxTest`).
4. **No heading for a non-project folder.** `--ade --project X`, where X is not an IDE project, shows no heading in
   the sidebar until a chat exists in X.
5. **A refused mode reads as a failure (fixed).** It showed as "Agent failed: …".
   - **Fix:** it now reads "Claude Code kept the mode “Ask”: mode is locked" (`status.agent.modeKept`), in the ADE and
     in the IDE's AI Agent panel alike.
   - **Not changed:** the Claude Code CLI's own refusal (#2281) moves the mode back with an update, not an error, so it
     still changes the chips without a word. Saying it there would mean telling a refusal apart from a later switch,
     and that belongs in `ClaudeCodeAgent` (A1's area).
6. **A plan approval in a log preview.** A read-only preview shows a plan approval as "Asked for permission: Ready
   to code?" rather than as the plan card.
7. **"Not signed in" looks like a reply.** The real CLI's "Not signed in" came back as a normal reply followed by
   Done, not as a failure card with a way to sign in.
8. **Spacing.** The Plan pane's empty-state text has no padding.
9. **Stop while the agent starts (new).** While a chat's agent is still starting, the turn already shows as working
   but **Stop** does nothing and says nothing (`AgentSession.cancel` has no session id yet). The test for observation
   1 had to wait for the session.
   - **Fixed:** #2288 holds a Stop that comes before the prompt went, and the turn ends cancelled once the session is
     up. The IDE's agent panel still asked for a session id before it called `cancel()`, so its Stop did nothing in
     that window; `fix/agent-panel-stop-while-starting` fixes that
     (`AgentCoordinatorSessionFxTest.stoppingWhileTheAgentStartsDropsThePromptAndKeepsTheSession`). A status line
     that says the agent is still starting is A1's `fix/ade-stop-while-starting-says-so`.

## Harness notes

- **Keyboard focus.** Without a window manager, X keyboard focus stays on the last `xdotool windowfocus` window, and
  clicks do not move it. Keys once went to an IDE window off-screen. Always `windowfocus` the ADE before typing.
- **Port clash.** Port 8765 was taken by another user's process, so the agent's server was bound to `127.0.0.2:8765`
  with the same argument words. The Running section matched it to the chat's tool call.
- **Open reaches the real session.** `HostServices.showDocument` went through the desktop session (GTK/portal), not
  the fake `xdg-open` and browser names on `PATH`. It opened the user's default URL handler on the Xvfb display,
  which was then stopped. Next time, also set `DBUS_SESSION_BUS_ADDRESS=disabled:` and an empty
  `XDG_RUNTIME_DIR`.
- **Clean environment.** `env -i` keeps a host Claude session's variables (`ANTHROPIC_BASE_URL`, `CLAUDE_CODE_*`)
  away from a child `claude`. The wrapper confirmed that none reached it.
- **ComboBox clicks.** Clicks in a ComboBox popup sometimes missed under Xvfb. Reopen and click at coordinates from a
  fresh screenshot.
