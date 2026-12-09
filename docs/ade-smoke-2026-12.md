# ADE smoke test, December 2026

The first platform smoke test of the ADE window ([ade-plan.md](ade-plan.md)). Milestone M6 needs Linux, macOS and
Windows smoke tests green. This round ran on 2026-12-08 against `feat/ade` at `3e8252e5c`, which includes M2, M3
and the first part of M4. Linux was the baseline.

**Result:**

- Linux and Windows pass after the fixes in this pull request.
- The fixes are three ADE layout bugs, one of them Windows-only, plus a keymap bug that affects every platform.
- macOS is **pending: machine unreachable**. The MacBook could not be reached; the steps are in [macOS](#macos).
- Seven findings are left open; they are listed at the end.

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
the split's width changes, until the user drags a divider. Test:
`AdeWindowFxTest.theSideColumnsKeepTheirWidthsWhenTheSplitIsFirstLaidOutNarrower`.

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

None of these blocks M6, but each needs a decision or work outside this pull request.

1. **F1: the session list shows no focus.** Tab from the filter moves the focus into the list, but nothing shows
   it: no ring, and no row is selected until Down. This is the same on Linux and Windows. It conflicts with Pauta's
   visible-focus rules.
2. **F2: "1 minutes ago".** The `agent.time.*Ago` strings have no plural form. They are shared with the IDE's Chats
   list; all six catalogs need a `{0,choice,…}` form.
3. **F3: a resumed chat starts empty.** After a restart, Open resumes the agent and new prompts work. With the fake
   agent the earlier turns are not shown, because it does not replay `session/load`. Check this with a real agent
   (Claude Code), whose history should come back.
4. **F4: a first ADE-only launch never offers a keymap.** A fresh config is Emacs on Linux and Windows. Only the
   IDE's Welcome tab asks "Which keys do your fingers know?". A user who starts with the ADE sees "New session:
   C-S-u" and quits with `C-x C-c`. The ADE needs its own first-run keymap question, or a CUA default when
   **Start with** is ADE.
5. **F5: naming.** The Window menu says "Toggle Chats List" (the IDE command's title), but the sidebar is headed
   "Sessions".
6. **F6: Windows, white window (seen once).** Another app's window covered the ADE while it started. The ADE then
   stayed white until the first click. The FX and render threads were both idle in a thread dump. This did not
   happen again.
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
