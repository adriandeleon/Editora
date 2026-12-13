# ADE window: Pauta audit, December 2026

The ADE window (`com.editora.ade.AdeController` and the `com.editora.ui.Ade*` classes) at `feat/ade` ee9be81e6,
audited against [Pauta 6.2.0](https://pauta-project.dev/6.2.0/) on 2026-12-08. Rules from
`https://pauta-project.dev/6.2.0/rules.json`, read with the edition's own `pauta-audit` method.

**Scope.** The rules that judge one window: keyboard and commands (KBD), accessibility (ACC), the window shell
(WIN: menu bar, echo area, zoom, window state, quit), colour (ICON, as far as the window's own styles go), toolbars
and tooltips (TBAR), panels (TABS-10/13/15/19), menus (MENU), dialogs (CONF, WIN-11), the Command Palette (PAL) and
the Message Log (DIAG-01, MLOG). App-wide rules this window inherits unchanged (keymap files, themes, contrast tests,
fonts, NOTICE) are listed once as `pass (app)`: the whole-app audit in `docs/pauta-audit.md` judges them. Alpha
labelling is an Editora convention, not a Pauta rule; it is checked at the end. This is not the whole-app report,
which stays in `docs/pauta-audit.json` and `.md`.

**Status.** "Base" is the status at ee9be81e6. "Now" is the status after the pull request that carries this
document. A `fail` at base that this pull request fixes says how and names its test.

| Now    | pass | fail | manual | pending | limited |
|--------|-----:|-----:|-------:|--------:|--------:|
| MUST   |   46 |    3 |      2 |       1 |       8 |
| SHOULD |   24 |    8 |      3 |       1 |      19 |

At base, 16 MUSTs failed; this pull request fixes 13 of them whole and 2 in part. The three still failing are the
side panes' TABS-13, which waits for M4, and the transcript's part of KBD-01 (Retry) and of MENU-05 (no
right-click menu), listed under [Follow-ups](#follow-ups). At base 19 SHOULDs failed: the 11 of the Command Palette
and Message Log templates failed with PAL-01 and DIAG-01 and pass now; the 8 below are left. Limited rows are grouped
below by the part the window does not have yet (a toolbar, a tool window stripe, tabs).

**Since the audit.** M4 (#2177) merged into `feat/ade` after this audit was taken. It adds the side-pane host, the
stripe, the `tool.adeDiff` … `tool.adePr` commands (in Window ▸ Side Panes, now on the shared menu bar) and
`window.other` / `window.otherReverse` over the sidebar, transcript and pane. That work bears on TABS-13, ACC-06 and
the stripe's TBAR rows, which were not judged again here. The pane commands have no chord in any keymap yet, so
TABS-13's "bound as the design's table says" is still open.

**Jump To… (P10, 2026-12-13).** The palette also opens to jump (`ade.jump`, Ctrl+K): the same `CommandPalette` card,
with the sessions, projects and transcript places listed beside the commands. The rows below stay true: `palette.show`
still opens it on the commands alone, the whole registry with an empty query and the "Run command…" prompt (PAL-01,
PAL-02, PAL-04, PAL-10); the jump keeps the palette's 620 px card, 36 px rows and keys, and every command is still in
its list (`AdeJumpFxTest`, `CommandPaletteJumpFxTest.aPaletteWithNoSourceIsTheIdePaletteItWas`). Its ranking and the
transcripts' search run off the FX thread (PERF-01). Its chord is the CUA keymaps' free Ctrl+K and every keymap's
Search Everywhere key, shown on its menu row and palette line from the keymap (MENU-02, KBD-13).

## Failed MUSTs

| ID | Base | Now | Evidence at base | Fix in this pull request |
|----|------|-----|------------------|--------------------------|
| WIN-03 | fail | pass | The menu bar sat in a `VBox` under a decorated title bar on every OS (`AdeController.java:274`); the stage was never `EXTENDED` (`AdeWindows.java:46`) and the bar never `useSystemMenuBar` on macOS (`AdeController.java:369`). | `AdeWindows.open` makes the stage `EXTENDED` when `ExtendedWindow.enabled` says so (the IDE's rule and setting); the header is a `HeaderBar` with the menu bar on its left (`AdeChrome.titleBar`); since P9 it carries the menu, the ADE mark, the waiting count and Show IDE window, and no session title (`AdeController.header`, `AdeSessionHeaderFxTest.theTitleBarDoesNotRepeatTheSession`). The bar is a `MainMenuBar`, so macOS gets the system menu bar. `AdeExtendedWindowFxTest`. |
| MENU-02 | fail | pass | Menu-bar rows were plain `MenuItem`s tagged by `MenuChords.tag`, which sets a display-only accelerator (`AdeController.java:378`, `MenuChords.java:151`): an accelerator on a menu-bar row, and no `CustomMenuItem` row. | The bar is built by `MainMenuBar` from an ADE table (`MainMenuBar(…, table)`, `AdeChrome.menus`): `CustomMenuItem` rows of icon, title, spacer and chord in-window, title plus chord on the macOS bar, no accelerators. `AdePautaChromeFxTest.everyMenuBarRowIsACommandRowWithItsChord`. |
| MENU-15 | fail | pass | With MENU-02: the bar's chords were accelerator text, not a chord label of the row's own. | `menu-item-chord` labels from `MainMenuBar`, refreshed on a keymap switch (`AdeController.settingsApplied`, reached from `WindowManager.broadcastSettingsApplied`). Show IDE Window shows the chord that runs it (`window.openAde`). Same test. |
| PAL-01 | fail | pass | The window had no Command Palette and no `palette.show` (`AdeController.java:383-389`). | A `CommandPalette` over the window's registry in an `OverlayHost` on a `StackPane` scene root; `palette.show` registered and in View. `AdePautaChromeFxTest.theCommandPaletteOpensOnItsChordAndListsQuit`. |
| PAL-02 | fail | pass | Fails with PAL-01. | The palette lists the window's registry. |
| KBD-05 | fail | pass | Fails with PAL-01: the CUA, Emacs and IntelliJ palette chords did nothing in this window. | The shared keymap's `palette.show` chord now reaches a registered command. Same test (Ctrl+Shift+P, Cmd+Shift+P on macOS). |
| WIN-14 | fail | pass | `app.quit` was registered and File ▸ Quit ran it (`AdeController.java:358`, `:388`), but no palette listed it. | Fixed with PAL-01. |
| WIN-16 | fail | pass | The echo area was a plain `Label` (`AdeController.java:136`, `:262`): no error or warning style, no click to the Message Log. Errors such as `ade.catalog.failed` were said as plain text (`AdeSessions.java:188`). | `AdeChrome.EchoArea`: the IDE's `StatusSegment` with `status-echo-error` / `status-echo-warn` and `StatusSeverity`, opening the log on a click, Enter or Space. `Echo.error` / `Echo.warn` for the content: the catalog failure and agent failure in red, "waiting on you" in amber. `AdePautaChromeFxTest.theEchoAreaOpensTheMessageLogAndKeepsEveryMessage`, `anErrorIsRedAndAWarningAmberInTheEchoArea`. |
| DIAG-01 | fail | pass | Fails with WIN-16: the window had no Message Log. | The IDE's `MessageLog` and `MessageLogPopup` (bounded, `HH:mm:ss`, newest first, Esc, Clear), a card in the window's overlay host; `view.messageLog` registered and in View. |
| WIN-01 | fail | pass | The status bar could not be hidden (`AdeController.java:267-271`). | `view.toggleStatusBar` (in View), kept as `statusBarVisible` in `ade-state.json` (an additive field: a file without it shows the bar). `AdePautaChromeFxTest.theStatusBarCanBeHiddenAndStaysHidden`. |
| WIN-12 | fail | pass | The UI zoom reached the window (its sheets go through `UiZoom.sheet`, its sizes through `UiZoom.padding` and friends), but its three commands were not in the window's registry (`AdeController.java:383-389`). | `view.uiZoomIn`, `view.uiZoomOut`, `view.uiZoomReset` in the registry and View, through `Host.uiZoom` → `WindowManager.uiZoomFromAde` (saves the setting, restyles every window, syncs open Settings windows), sharing `WindowViewModes.nextUiZoom`. `AdePautaChromeFxTest.theUiZoomHasItsThreeCommandsInTheAdeAndIsSaved`. |
| MENU-05 | fail | part | The session list's right-click menu never opened: it was an empty `ContextMenu` filled on `onShowing` (`AdeSessionList.java:156-158`), and `ContextMenu.show` returns at once for a menu with no items. The existing tests called `onShowing` by hand. The transcript has no right-click menu either. | The rows are made as the menu is asked for (a `CONTEXT_MENU_REQUESTED` filter). `AdeSidebarKeysFxTest.theMenuKeyOpensTheSelectedRowsMenuAtThatRow`. The transcript's menu is a [follow-up](#follow-ups). |
| MENU-09 | fail | pass | The list showed its one menu with JavaFX's keyboard default, in the middle of the list (`AdeSessionList.java:158`), not at the selected row; and with MENU-05 it never opened. | `RowContextMenu.anchor(list, menu)`. Same test. |
| KBD-01 | fail | part | Three actions ran no command: the composer's Send (`AdeComposer.java:47`), the Show archived box (`AdeSessionList.java:85`, `:161`) and a failed turn's Retry (`AdeTranscriptEntry.java:330`). | `agent.send` (the IDE agent panel's id) and a new `ade.showArchived` (Session menu, all eight catalogs) are registered. `AdePautaChromeFxTest.theComposersSendAndTheShowArchivedBoxAreCommands`. Retry is a [follow-up](#follow-ups): the IDE's agent panel builds the same button (`AgentCoordinator.java:820`). |
| ACC-01 | fail | pass | No test walked the ADE window: `NamedControlsSweepFxTest` opens IDE windows only. | `AdePautaChromeFxTest.everyControlOfTheAdeWindowHasAName` walks the window, every menu-bar row, the open palette and the open Message Log with `AccessibleNames`. It found nothing unnamed. |
| TABS-13 | fail | fail | The side pane is a placeholder (`AdeController.java:247`): no `tool.ade*` command shows or hides it, though `paneVisible` and `pane` are kept in `ade-state.json`. | Not here: the side-pane host belongs to M4. See [Follow-ups](#follow-ups). |

## Other failures (SHOULD)

None of these is fixed in this pull request.

| ID | Evidence | What would meet it |
|----|----------|--------------------|
| KBD-04 | No ADE command is grayed with a reason. `agent.stop`, the permission answers and the Session commands echo "nothing to do" after running (`AdeSessions.java:346`, `:737`, `:757`). | Give the window a gate (`Chrome.disabledReason` equivalent) the palette and the bar read. |
| ACC-02 | A session row's accessible text has its title, status and detail but not "unread", which only the bold title shows (`AdeSessionList.java:439`). | Add the unread state to `ade.session.accessible`. |
| ACC-06 | `window.other` / `window.otherReverse` are not registered in the ADE: no command moves focus between the sidebar, the transcript and the composer. The design asks for it (`docs/ade-ui-design.md`, "Existing chords"). | Register both over the window's regions. |
| WIN-08 | Size, place, maximized and column widths are restored; the session that was open is not (`AdeController.currentState`). | Keep the shown session's id in `ade-state.json` and reopen it. |
| CONF-06 | Closing the window with sessions working asks "Close and stop" (`AdeSessions.mayClose`); a quit from the ADE alone (`WindowManager.quitFromAde`) or from an IDE window stops the same agents without asking. | Ask the same question from the quit method. |
| MLOG-04 | The ADE's Message Log does not copy its selection on Ctrl+C: `MessageLogPopup.copySelection` is only reached from the IDE's status bar. | Route the copy chord to it while the log is open. |
| MENU-12 | Delete… and Archive in the session menu are not styled `danger` (`AdeSessionList.java:369-377`). | Add the style class, as `RowMenus` rows do. |
| TABS-15 | Pane state (which pane, shown, width) is kept but nothing can change it yet. | M4. |

## Manual checks

| ID | Level | What to look at in the running window |
|----|-------|---------------------------------------|
| KBD-15 | MUST | Tab through the window. Show IDE window is out of the Tab order on purpose: `ade.showIde`, its menu row and the palette reach it (`AdeController.java:614-617`). Since P9 the session header's title is a Tab stop (F2, Enter or Space renames in place) and its breadcrumb, Review and ⋯ are buttons in the Tab order (`AdeSessionHeader`). The composer is a `TextArea`, so Tab inserts a tab there and Ctrl+Tab leaves it: check that Send is reachable. Not recorded. |
| MENU-08 | MUST | Open a session row's menu, press Esc, type: the keys reach the list. Not recorded. |
| ACC-05 | SHOULD | Each session state has its own glyph and shape (working spinner, `!` in a circle, ✓, ⊗: `AdeSessionList.glyph`, `app.css` `.ade-status-*`); the echo area's red and amber always carry words. Not recorded. |
| ACC-04 | SHOULD | Under reduced motion (the system's, or Settings' **Reduce motion in the ADE**) the transcript's ticker shows a still ring for its spinner, and the P11 pulse, flashes and fades are off (`AdeMotion`, `AdeLivenessFxTest`); the rail's busy badge still turns. Not recorded. |
| MENU-17 | SHOULD | F10 opens the ADE's first menu in each keymap. Not recorded. |

## Exceptions

| ID | Level | Status | Reason (from `pauta.json`) |
|----|-------|--------|----------------------------|
| TBAR-03 | MUST | pending | Some buttons keep words of their own (issue #1564). In the ADE: Show IDE window ("Show IDE window (Ctrl+Alt+A)"), New session, Send and Stop. The chords in those tooltips are read from the keymap, or are the field's own fixed keys (Enter, Esc). |
| ACC-07 | SHOULD | pending | No release has had the screen-reader pass yet (issue #1561). The ADE window joins that pass. |

## Passed and limited

| ID | Level | Status | Evidence |
|----|-------|--------|----------|
| KBD-02 | SHOULD | pass | `ade.*`, `agent.*`, `view.*`, `window.*` ids. |
| KBD-03 | MUST | pass | Every ADE command's title is `command.<id>` with a `.desc` (`messages.properties:14219-14263`); `Command.of` reads them. |
| KBD-07 | MUST | pass | No `javafx.stage.Popup` in the ADE; the palette and the Message Log are cards in the window's `OverlayHost`. |
| KBD-09, KBD-10, KBD-11, KBD-21 | MUST/SHOULD | pass (app) | The ADE uses the app's `KeymapManager` and its keymap files. |
| KBD-13 | SHOULD | pass | Chords on labels come from the keymap (`AdeSessions.showEmpty`, `ade.empty.chord`); the composer's hint names fixed keys only. |
| KBD-16 | MUST | pass | The `:focus-visible` block (`app.css:7441`) covers the ADE's buttons, check box, link, combo boxes and fields; no ADE rule after it sets a border or background on them (`app.css:7826-7883`). |
| KBD-18 | SHOULD | pass | No setting switch in the window yet; the New session dialog's worktree switch is a [follow-up](#follow-ups). |
| ACC-08 | SHOULD | pass | The palette is the IDE's (`PickerKeys.announce`). |
| WIN-11 | MUST | pass | Every ADE dialog goes through `Dialogs.styled` (`Dialogs.java:337`, one order with Cancel first): New session (`AdeNewSessionDialog.java:46`), Rename (`AdeSessions.java:915`), Delete (`Confirm.ask`). |
| WIN-13 | MUST | pass | File ▸ Quit and `app.quit` run `Host.quit` → `WindowManager.quitFromAde`: an IDE window's own `app.quit` when one is open, else the ADE's state saved and the app ended; macOS's Quit goes through `runFromApplicationMenu`. The ADE has nothing unsaved to ask about (CONF-06 above is about agents). |
| WIN-04 | SHOULD | pass | `Dialogs.styled` is the one helper. |
| WIN-09 | SHOULD | limited | The window has no content zoom of its own yet (the transcript follows the UI zoom). |
| TBAR-14 | SHOULD | pass | Tooltips go through `ControlNames.tip`, the app's one helper. |
| TABS-10 | SHOULD | pass | "{chat} — Editora ADE", or the project, or "Editora ADE" (`AdeController.showProject`). |
| TABS-19 | SHOULD | limited | No tool panel can be closed yet (M4). |
| ICON-01 | MUST | pass | `App.installUiFont` adds `ui-font.css` to every window's scene through a `Window.getWindows()` listener (`App.java:496`). |
| ICON-02, ICON-09, ICON-10, ICON-11, ICON-12, ICON-24 | MUST | pass (app) | App-wide; the ADE's rules use `-color-fg-default`, `-color-fg-muted` and the state tokens only. |
| ICON-07, ICON-08 | MUST | pass | ADE rules use tokens only, no fixed colour (`app.css:6262-6312`, `:7826-7883`). |
| ICON-15, ICON-16, ICON-17 | MUST | pass (app) | The theme is the user-agent sheet, switched app-wide. The scene's fill now follows a switch too (`AdeController.settingsApplied`). |
| ICON-18 | SHOULD | pass | Done is grey, waiting amber, failed red, working accent (`app.css:7862-7873`); nothing green. |
| ICON-19, ICON-20 | MUST | pass | No icon of the ADE's own; menu-bar icons are the IDE's `MenuBarIcons` per command. |
| TBAR-01 | MUST | pass | No icon-only button in the ADE's own code; Show IDE window sets its tooltip and accessible text from one string (`AdeController.java:616-617`); the session header's ⋯ (P9) says "More session actions" in both (`AdeSessionHeader`, `AdeSessionHeaderFxTest.everyControlOfTheHeaderHasAName`). |
| TBAR-02, TBAR-04 … TBAR-19, TBAR-12, TBAR-13 | MUST/SHOULD | limited | No toolbar and no tool window stripe yet: the header holds one labelled button. The pane stripe comes with M4. |
| TABS-01 … TABS-09, TABS-12 | MUST/SHOULD | limited | The window holds no tabs the user opens and closes. |
| MENU-01 | MUST | pass | Every row runs its id through the registry and is titled from the command (`AdeController.java:375-381` at base; `MainMenuBar` now). |
| MENU-03 | SHOULD | pass | `MainMenuBar` re-reads enablement on each open and titles and chords on a settings apply. |
| MENU-06, MENU-07 | MUST | pass | `ContextMenuDismissal.install` (`App.java:291`) covers every window. |
| MENU-16 | MUST | pass | `app.css` sizes `.context-menu` and its rows from the zoomed root; the ADE scene takes `app.css` through `UiZoom.sheet`. |
| CONF-01 | MUST | pass | Delete asks (`AdeSessions.java:824`); Archive can be taken back (Undo in the echo area). |
| CONF-02, CONF-03, CONF-04, CONF-13 | MUST | pass | `Confirm.ask` names the session, words the red button Delete, answers Cancel on Esc and close, and opens on Cancel. |
| CONF-14 | MUST | pass | New session's buttons are Start and `Dialogs.cancel()`; Rename's stock buttons are worded by `Dialogs.styled`. |
| MLOG-02, MLOG-03, MLOG-05, MLOG-08 | SHOULD | pass | Now: `view.messageLog`, the overlay card's cancel and outside click, `StatusSeverity`, the IDE's card. Fail at base with DIAG-01. |
| PAL-04 … PAL-10 | SHOULD | pass | The IDE's `CommandPalette`; it re-renders its chips on a keymap switch (`settingsApplied`). Fail at base with PAL-01. Opened to jump (P10) it keeps the card's size, rows and keys; `palette.show` keeps the empty query and the "Run command…" prompt. |

**Alpha labelling (Editora convention).** The header carries the Alpha pill with an accessible name
(`AdeController.java:334-336`, `ade.alpha.accessible`), the IDE's `window.openAde` description says "(alpha)"
(`command.window.openAde.desc`), and the CHANGELOG entry is headed "ADE window (alpha)". Met.

## Follow-ups

Not fixed in this pull request. The first group is in areas other sessions are changing now.

**Side panes (M4, the side-pane host):**

1. **TABS-13 (MUST).** Each pane needs its `tool.adeDiff` … `tool.adePr` command, bound as the design's table says,
   that shows and hides it as a whole; a hidden pane gives its room to the transcript.
2. **TBAR-02, TBAR-08, TBAR-12, TABS-22 (once the stripe exists).** Stripe buttons out of the Tab order, named
   from their pane with the chord of its `tool.*` command, a spinner badge while a pane has work under way
   (TABS-22), and every stripe action also in the menus and the palette (TBAR-08).
3. **TABS-15, TABS-19.** Restore which pane was open and its width (the fields exist); closing the focused pane puts
   focus back in the transcript.
4. **ACC-01.** Extend `AdePautaChromeFxTest.everyControlOfTheAdeWindowHasAName` to each pane once it is built.
5. **ACC-06.** The pane is a region: `window.other` should reach it.

**New session dialog's worktree switch (M5):**

1. **KBD-18 (SHOULD).** A real switch: focusable, Space toggles it, accessible role `TOGGLE_BUTTON`, its label
   pointing at it (`labelFor`) for ACC-01.
2. **KBD-15 (MUST).** The base-branch and branch-name fields it reveals must stay in the Tab order, and hiding them
   must not leave focus on a hidden control.
3. **CONF-01/02/03/13 (MUST).** Deleting a worktree with unmerged commits asks, names the branch, and uses a red
   "Delete worktree" that is not the default, as the design says; a test should hold the question's words
   (CONF-12).
4. **WIN-11, CONF-14.** Keep the dialog on `Dialogs.styled` with catalog-worded buttons when it grows.

**Elsewhere in the window:**

1. **KBD-01 (MUST), Retry.** A failed turn's Retry button runs no command, in the ADE (`AdeTranscriptEntry.java:330`)
   as in the IDE's agent panel. A command that retries the shown chat's last failed turn would meet it in both.
2. **MENU-05 (MUST), the transcript.** The transcript has no right-click menu; at least Copy on a reply, a tool
   card and a prompt, each row a command. The IDE's agent panel has a Copy menu to start from.
3. The SHOULDs above: KBD-04, ACC-02, ACC-06, WIN-08, CONF-06, MLOG-04, MENU-12.
