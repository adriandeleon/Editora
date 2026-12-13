# ADE smoke test, December 2026

The first platform smoke test of the ADE window ([ade-plan.md](ade-plan.md)). Milestone M6 needs Linux, macOS and
Windows smoke tests green. This round ran on 2026-12-08 against `feat/ade` at `3e8252e5c`, which includes M2, M3
and the first part of M4. Linux was the baseline.

**Result:**

- Linux and Windows pass after the fixes in this pull request.
- The fixes are three ADE layout bugs, one of them Windows-only, plus a keymap bug that affects every platform.
- macOS is **pending: machine unreachable**. The MacBook could not be reached; the steps are in [macOS](#macos).
- Seven findings were left open; #2192 fixed F1–F5; F6 did not come back. They are listed at the end.

## Platforms

| Platform | Machine | Display | Notes |
| --- | --- | --- | --- |
| Linux | Debian 13 x64, JDK 25 (jkit) | Xvfb 1600 × 1000, no window manager; a 3200 × 2000 one for 2× | Prism `sw`; windows closed with `WM_DELETE_WINDOW` |
| Windows | Windows 11 VM, Temurin 25.0.5.1 | 5988 × 3066 at **200 %** (192 dpi) | Driven by one-shot desktop tasks |
| macOS | MacBook Pro (arm64) | — | **Pending: machine unreachable** |

Every run used a scratch config directory (`EDITORA_CONFIG_DIR`), so no real settings were touched. The app ran
from the build's classes and its dependencies on the class path (`com.editora.Launcher`), as the fat jar does. On
Windows the JavaFX jars were the `win` classifier ones.

The agent was the test suite's `FakeAcpAgent` (`ok` scenario), set as the Claude Code command (`agentCommand`):

- `#echo` replies with the prompt;
- `#hang` works until it is stopped.

## Results

✅ pass, ❌ fail (fixed here unless it says otherwise), ⚠️ pass with a finding.

| # | Check | Linux | Windows 200 % | macOS |
| --- | --- | --- | --- | --- |
| 1 | `--ade` first launch | ✅ The title is "Editora ADE" ("proj — Editora ADE" with `--project`). The window has its own File / Session / Window menu bar and shows the empty state. | ❌ → ✅ Same, but at 200 % the sidebar opened at 45 % of the window and the transcript was about 70 px wide (A) | Pending: machine unreachable |
| 2 | Start with ADE, then restart | ✅ (`startWith: ade` in `settings.json`; no arguments → ADE only) | ✅ | Pending: machine unreachable |
| 3 | Show IDE window, and back | ✅ The header button and `C-x 5 a` work both ways. The IDE opens on the ADE's project. | ✅ | Pending: machine unreachable |
| 4 | Close order and Quit | ✅ Every row of the quit rule. `C-x C-c` in the ADE with a modified IDE buffer asks "Quit Editora?", then "Save changes…?" | ✅ Same | Pending: machine unreachable |
| 5 | `ade-state.json` restore | ❌ → ✅ Size, position and the pane come back. But each open lost 2 px from each side column (B), and a hidden sidebar left an empty column (C). | ❌ → ✅ Size and position come back. The bad layout from (A) was saved as a 520 px sidebar. | Pending: machine unreachable |
| 6 | New session, prompt, Stop, resume | ⚠️ Trust prompt → echo reply → `#hang` + Esc ends as "(cancelled)" → quit → restart → Enter on the chat resumes it and a new prompt is answered (F3) | ⚠️ Same | Pending: machine unreachable |
| 7 | Keyboard only | ⚠️ Enter, Shift+Enter and Esc work in the composer. Tab reaches the list, and Down then Enter opens a chat, but the focused list shows no focus ring (F1). ❌ → ✅ The Toggle Chats List chord never fired (D). | ⚠️ Same; the chord is fixed and checked on Windows too | Pending: machine unreachable |
| 8 | HiDPI and zoom | ✅ 2× (`glass.gtk.uiScale=2`) renders sharp at the right size. ❌ → ✅ At 150 % UI zoom the window opened 1650 × 1050 on a 1600 × 1000 screen (E). | ❌ → ✅ 200 % is (A). 150 % UI zoom on top of 200 % is ✅ | Pending: machine unreachable |

## Fixed in this pull request

Each fix has a test that fails before it and passes after it.

**(A) Windows 200 %: a squeezed transcript.** `AdeController` set the divider positions once, as fractions of the
split's width at `show()`. On Windows at 200 % the split is laid out narrower than the window at that moment. Then
the window grows, and the sidebar keeps 45 % of it. The dividers are now set from the saved pixel widths whenever
the split's width changes, until the user drags a divider, after the skin's own resize pass (set before it, from a
width listener, the side columns kept their narrow widths once the split had been laid out narrow; the test widened
the window before that layout, so it passed most of the time). Test:
`AdeWindowFxTest.theSideColumnsKeepTheirWidthsWhenTheSplitIsFirstLaidOutNarrower`.
`AdeWindowFxTest.theSideColumnsKeepTheirWidthsWhenTheWindowWasNarrowerThanTheirMinimums` covers a window narrower
than the columns' minimums, where the skin sets every column from its minimum (before: sidebar 160, pane 280 once
wide). A "pane 402" failure of the first test on 2026-12-09 ran on a branch cut before this fix (`7acb39b22`), where
the transcript had no minimum width: laid out at 700 the pane was 402, and it stayed 402 at 1280.

| Before | After |
| --- | --- |
| ![Windows 200 % before: 45 % sidebar](images/ade-smoke-2026-12/windows-200-before.png) | ![Windows 200 % after](images/ade-smoke-2026-12/windows-200-after.png) |
| ![A chat in the squeezed column](images/ade-smoke-2026-12/windows-200-transcript-before.png) | |

**(B) The side columns shrank 2 px on every open.** A SplitPane position is where the divider's *centre* goes. So
each column came out half a divider narrower than saved, and that width was saved. From `ade-state.json`:

```text
open 1: "sidebarWidth": 258.0, "paneWidth": 478.0
open 2: "sidebarWidth": 256.0, "paneWidth": 476.0
open 3: "sidebarWidth": 254.0, "paneWidth": 474.0
```

`AdeController.dividers` now allows for the divider's width. A divider the skin has just made gets its CSS first,
so its width is known. Tests: `AdeWindowFxTest.theColumnsKeepTheirSavedWidthsAcrossReopens`,
`AdeControllerLayoutTest`.

**(C) A hidden sidebar or side pane left an empty column.** Toggle Chats List set the sidebar unmanaged. M4's
`togglePane` did the same for the pane. An unmanaged SplitPane item still keeps its slot and its divider. A hidden
column now leaves the split and comes back at its width. `paneShown()` and the region cycle read the split, not the
visible flag. Tests: `AdeWindowFxTest.aHiddenSidebarGivesItsRoomToTheTranscript` and
`aHiddenSidePaneGivesItsRoomToTheTranscript`.

| Before (sidebar hidden, after a restart) | After |
| --- | --- |
| ![Hidden sidebar leaves an empty column](images/ade-smoke-2026-12/linux-hidden-sidebar-before.png) | ![Hidden sidebar, transcript takes the room](images/ade-smoke-2026-12/linux-hidden-sidebar-after.png) |

**(D) Toggle Chats List's chord never fired, in any keymap, IDE or ADE.** Every bundled keymap bound
`agent.toggleChats` to `C-S-period` (`Cmd-S-period` on macOS). `KeyDispatcher` names that key `.`, so the chord
never matched. A key probe on Windows confirmed that JavaFX delivers `PERIOD` with Ctrl+Shift.

- The keymaps now say `C-S-.` and `Cmd-S-.`.
- `KeymapsTest.everyChordKeyPartIsProducibleByTheDispatcher` now checks every key name against
  `KeyDispatcher.keyName`. It used to check only one-character names.
- Test: `AdeWindowFxTest.theToggleChatsChordHidesTheSidebar`.

**(E) A zoomed window larger than its screen.** The saved size is in unzoomed pixels. At 150 % a 1100 × 700 window
became 1650 × 1050 and its right and bottom edges were off a 1600 × 1000 screen: the Show IDE button and the status
bar could not be seen. `AdeController.fit` now limits the window to the screen's visible area and moves it back
onto it. Test: `AdeControllerLayoutTest`.

| Before | After |
| --- | --- |
| ![150 % zoom, window off screen](images/ade-smoke-2026-12/linux-zoom150-before.png) | ![150 % zoom, window fits](images/ade-smoke-2026-12/linux-zoom150-after.png) |

**Also:** with no project, the header showed "· Fix the build" with a stray separator. It now shows the chat title
alone (`AdeController.headerChat`).

## Open findings

None of these blocked M6. #2192 fixed F1–F5; F6 did not come back; F7 waits for the MacBook.

1. **F1: the session list shows no focus. Fixed in #2192.** Tab from the filter moved the focus into the list,
   but nothing showed it: no ring, and no row was selected until Down. This was the same on Linux and Windows, and
   it conflicts with Pauta's visible-focus rules. Now Tab puts the keyboard on the first chat (not a project
   heading) without selecting it, and from the keyboard the focused row is outlined in the focus-ring colour, as
   the other lists are. Test: `AdeSessionListFxTest.tabIntoTheListOutlinesTheFirstChatNotAHeading`.
2. **F2: "1 minutes ago". Fixed in #2192.** The `agent.time.*Ago` strings had no plural form. They are shared
   with the IDE's Chats list. All eight catalogs now use `{0,choice,…}`; Polish uses its four-limb form
   (`1#…|2#…|5#…`), so 22 minutes is "22 minuty temu" and 12 is "12 minut temu". Polish's abbreviations ("min",
   "godz.") became words. Tests: `AgentDisplayNameTest.relativeTimesSayOneInTheSingular` and
   `everyCatalogHasThePluralFormsOfTheRelativeTimes`.
3. **F3: a resumed chat starts empty. Real, not only the fake agent. Fixed in #2192.** Editora reopened every
   chat with `session/resume`, which reopens a session without replaying it. A real agent was checked: Codex's
   adapter (`codex-acp` 1.12.0) advertises both `loadSession` and `sessionCapabilities.resume`. Asked to reopen one
   saved chat, it sent two bookkeeping updates to `session/resume` and the whole chat (4 prompt chunks, 215 reply
   chunks) to `session/load`. No prompt was sent, so no model was called. The Claude Code ACP adapter was not
   installed here. `AcpClient.resumeSession` now sends `session/load` when the agent said `loadSession` at
   `initialize`, else `session/resume`. The Editora Agent answers both the same way, and the Claude CLI wrapper
   (no `loadSession`) replays its own file to a resume, so neither changes. The fake agent stays as it is: it
   offers no `loadSession`, so a smoke run with it still shows an empty chat. Test:
   `AcpClientConfigTest.aResumeLoadsTheSessionWhenTheAgentCanSoItsChatIsReplayed`.
4. **F4: a first ADE-only launch never offers a keymap. Fixed in #2192.** A fresh config is Emacs on Linux and
   Windows, and only the IDE's Welcome tab asked "Which keys do your fingers know?". Now, until a keymap is
   chosen, the ADE's empty state asks the same question: a button per keymap and a link that keeps the active one.
   The answer is every window's keymap, as the Welcome page's is, and it is not asked again. A CUA default for
   **Start with: ADE** was the other option; asking keeps one default for everyone and lets an Emacs user keep it.
   Test: `AdeSessionsFxTest.anAdeOnlyFirstLaunchAsksWhichKeysAndTheAnswerIsTheAppsKeymap`.
5. **F5: naming. Fixed in #2192.** The Window menu said "Toggle Chats List" (the IDE command's title) over a
   sidebar headed "Sessions". The ADE now titles the command "Window: Toggle Sessions List" (the menu row reads
   "Toggle Sessions List"). The command id stays `agent.toggleChats`, so every keymap's chord and any user binding
   still work in both windows. Test: `AdePautaChromeFxTest.theSidebarToggleIsNamedAsTheSidebarIsAndKeepsItsCommandId`.
6. **F6: Windows, white window (seen once).** Another app's window covered the ADE while it started. The ADE then stayed
   white until the first click. The FX and render threads were both idle in a thread dump. This did not happen again.
   **Not reproduced; left open (#2192).** On 2026-12-08 the Windows 11 VM ran the smoke build four more times with
   `--ade`. Each time a maximized window covered the ADE while it started. The cover was then minimized (after 4 s and
   after 22 s) or closed (after 22 s), with no click and no key. Every time the ADE painted in full: sessions, empty
   state, side pane, status line "ADE ready.". Nothing in `AdeController.build` waits for input to paint, so no fix was
   guessed. If it comes back, take a thread dump and a screenshot before the first click, and note the scale and whether
   the window was moved.
7. **F7: macOS not run.** See below.

## macOS

The MacBook did not answer: `Adrians-MacBook-Pro.local` did not resolve over mDNS, and nothing on the LAN answered
on port 22. Nothing was run there. When it is back:

1. Build an app image there. The recipe is in the startup-bench notes: JDK 25,
   `./mvnw -B -q clean -Pdist -DskipTests -Ddocs.render=skip -Djpackage.type=APP_IMAGE package` in Terminal.
   JavaFX needs a GUI session, so over SSH run it through `open -a Terminal`.
2. Run rows 1–8 with `EDITORA_CONFIG_DIR` set to a scratch folder.
3. Check what only macOS has:
   - the system menu bar while the ADE is the only window;
   - ⌘Q through the application menu, which saves `ade-state.json` (`saveAdeForQuit`);
   - ⌘⌥A both ways;
   - ⌘⇧. for Toggle Chats List;
   - Retina scaling.

## How it was run

- **Linux.**
  - Start `Xvfb :N -screen 0 1600x1000x24` and use a display number nobody else uses. Another session's app
    attached to `:97` during this run.
  - Run `java --enable-native-access=ALL-UNNAMED -cp target/classes:target/test-classes:<test class path>
    com.editora.Launcher --ade`.
  - Drive it with `xdotool`. With no window manager, `xdotool windowclose` destroys a window; a closer that sends
    `WM_DELETE_WINDOW` is needed to test the close request.
- **Windows.**
  - Copy the classes and `dependency:copy-dependencies` (plus the `win` JavaFX jars) to the VM.
  - The VM had no JDK, so a Temurin 25 zip went into the scratch folder `C:\Users\adria\ade-smoke`.
  - Every desktop step ran as a one-shot, visible, non-elevated scheduled task. Screenshots used `CopyFromScreen`,
    clicks `mouse_event`, keys `SendKeys` or `keybd_event`, and windows were closed with `WM_CLOSE`.
  - Gotcha: a focus helper that taps Alt puts JavaFX into menu mode, which eats the next key.
