# ADE launch and window

The launch half of milestone M3 in [ade-plan.md](ade-plan.md). This part adds a second window kind, the **ADE**
(agent sessions window, alpha). The ADE opens beside the IDE or alone. It shows the three-column skeleton from
[ade-ui-design.md](ade-ui-design.md):

- a sessions sidebar;
- the transcript area;
- one side pane;
- the Alpha pill in the header.

The sessions half of M3 fills the sidebar and the transcript area: see [ade-sessions.md](ade-sessions.md). The side
pane column and its stripe are M4: see [ade-side-panes.md](ade-side-panes.md).

## Command line

| Launch | Windows |
| --- | --- |
| `editora` | Whatever **Start with** says (default: the IDE) |
| `editora --ade` | The ADE only |
| `editora --ade --project DIR` | The ADE on `DIR` (made absolute) |
| `editora --ade FILE…` | The ADE, and the IDE for the files |
| `editora --ade --new-file X`, `--diff-ui …`, `--single-window …`, `--agent …` | The ADE, and the IDE for what only it shows |
| `editora --diff-ui …`, `editora --single-window …` (no `--ade`) | The IDE only, whatever Start with says |

The rule lives in `App.launchWindows(args, startWith)`, which is pure and tested in `AppAdeArgsTest`:

- With `--ade`, the ADE opens whatever the setting says.
- With `--ade`, the IDE opens only for an *explicit IDE request* (`App.explicitIdeRequest`). An explicit IDE
  request is any of these: files, `--new-file`, `--diff-ui`, `--single-window`, or an agent request.
- Without `--ade`, Start with decides. An explicit IDE request adds the IDE to an ADE-only start.

### A second launch

A running instance takes a second `editora --ade [--project DIR]` (`SingleInstance`, CLI-07). The ADE window opens,
or is brought forward if it is already open. Files named on that command line still open in the IDE.

Start with is not read on a hand-off: it applies only to a start.

The forwarded arguments carry `--ade`, and `--project` made absolute (`App.forwardArgs`).

A running build advertises that it opens the ADE: its endpoint file says `windows=ade`. An `--ade` launch asks for
`SingleInstance.Needs.ADE` and is forwarded only to such a build. An older running build would acknowledge the
launch and open nothing, so the launch starts its own instance instead. `SingleInstanceTest` covers this.

## Start with

**Settings ▸ Workspace ▸ Startup ▸ Start with** is new in schema 209. Its values:

| Value | Opens |
| --- | --- |
| `ide` (default) | The IDE, as before |
| `ade` | The ADE only |
| `both` | The IDE, then the ADE beside it |

Details:

- The value is stored as `startWith` in `settings.json`.
- An unknown or empty value reads as `ide` (`Settings.startWithOf`).
- The 208→209 migration is the identity: a file without the key reads as `ide`.
- The command palette has the setting as **Window: Start With…** (`window.setStartWith`, SET-06).
- `StartWithSettingTest` covers the round trip, the migration and unknown values.

## Opening one from the other

| From | Command | Chord |
| --- | --- | --- |
| IDE | Window ▸ Open ADE (`window.openAde`) | Ctrl+Alt+A; ⌘⌥A on macOS; `C-x 5 a` in Emacs |
| ADE | Window ▸ Show IDE Window (`ade.showIde`), and the header's Show IDE button | Same chord |

In Emacs, `C-M-a` is `nav.beginningOfDefun`, so that keymap uses `C-x 5 a`, beside `C-x 5 2` (New Window).

A keymap maps one chord to one command. The chord is therefore bound to `window.openAde`, and the ADE registers
`window.openAde` as an alias that shows the IDE. The same keys go back and forth between the two windows.

Show IDE opens or focuses the window that fits:

1. the IDE window of the ADE's project, when Projects are on;
2. otherwise, the last focused IDE window;
3. otherwise, a new one.

The ADE's File menu has Close Window and Quit. Quit runs the IDE's `app.quit` when an IDE window is open, so its
unsaved-changes prompt still applies.

The ADE's menu bar (File, Session, View, Window) is built by `AdeChrome.menus` on the IDE's `MainMenuBar`, so it
sits in the title bar when the window is extended (Linux and Windows) and on the system menu bar on macOS. View has
the Command Palette, Status Bar, Message Log and UI zoom. The echo line is an `AdeChrome.EchoArea`: every message
also lands in the Message Log. `docs/ade-pauta-audit-2026-12.md` records the window's Pauta audit.

## `ade-state.json`

The ADE keeps its own state, apart from the IDE's `session.json`. The file is `<config dir>/ade-state.json`
(`AdeWindowState`, store `ConfigSchema.ADE_STATE`, version 3; 1 → 2 added `statusBarVisible`, absent reads as shown;
2 → 3 added the split view's fields, absent reads as one chat).

| Field | Default | Kept within |
| --- | --- | --- |
| `x`, `y` | unset (centred) | both or neither, finite |
| `width` × `height` | 1280 × 800 | 640…20000 × 400…20000 |
| `maximized` | `false` | |
| `sidebarWidth`, `sidebarVisible` | 260, `true` | 160…520 |
| `paneWidth`, `paneVisible` | 480, `false` (a first launch; the first session shown opens the pane, UI/UX review 2026-12-11, V5) | 280…900 |
| `statusBarVisible` | `true` | |
| `pane` | `diff` | one of `diff plan tasks terminal files runTest problems pr` |
| `split`, `splitDivider` | `false`, 0.5 | 0.15…0.85 ([ade-sessions.md](ade-sessions.md), "Split view") |
| `splitChats`, `splitFocus` | `["", ""]`, 0 | two record ids, not the same one twice; 0 or 1 |

When the file is read and written:

- **Read.** Off the FX thread, when the ADE first opens (`SharedConfig.readAdeStateAsync`). A missing file or one
  that is not JSON gives the defaults. Loading never creates the file.
- **Clamped.** `AdeWindowState.sanitize` clamps every value. A saved position is used only if it still lands on a
  screen (`place`), so a window saved on a monitor that has since gone opens centred. The window is never larger
  than that screen's visible area, and is moved back onto it when part of it would be off an edge
  (`AdeController.fit`): the saved size is in unzoomed pixels, so the UI zoom makes it larger.
- **Columns.** The sidebar and side pane widths are pixels, not fractions. The split's dividers are set from them
  whenever the split's width changes, until the user drags a divider (`AdeController.dividers`). A SplitPane
  position is the divider's centre, so the divider's own width is allowed for. On Windows at 200 % the split is
  first laid out narrower than the window; fractions taken then left a 45 % sidebar. The dividers are set after the
  skin's own resize pass (`AdeController.Columns`), which keeps the side columns at the widths they had and gives
  the change to the transcript, and the split is laid out again with them. Set from a width listener, before that
  pass, they were overridden: a split laid out narrow kept its narrow side columns once wide again.
- **Hidden columns.** A hidden sidebar or side pane leaves the split (an unmanaged item would keep its slot and its
  divider) and comes back at its width.
- **Written.** Atomically (`ConfigWriter`), when the window closes and when the app quits with it open. On a quit,
  `confirmAndDisposeAllWindows` and the macOS application-menu quit call `saveAdeForQuit`. They have to, because
  `Platform.exit` sends no close request.
- **Pinned.** `StoreShapeGuardTest` pins the shape: a change to it needs a version bump and a migration.

## The quit rule

The app quits when the last window of either kind closes.

| Close | With | Result |
| --- | --- | --- |
| last IDE window | the ADE open | keeps running |
| the ADE | an IDE window open (or a restore pending) | keeps running |
| the ADE | no IDE window | quits |
| last IDE window | no ADE | quits, as before |

How it is built:

- The IDE side still relies on JavaFX implicit exit, so an IDE-only app behaves exactly as before.
- The ADE side calls `WindowManager.adeClosed` when its window closes. `adeClosed` quits when
  `WindowManager.quitsWhenWindowCloses(ideWindows, adeOpen, restorePending)` says so.
- Closing the last IDE window while the ADE is open does not close the plugin loaders or drop pending restores.
- `AdeWindowFxTest` opens and closes both kinds and checks each row.

## Startup cost

An IDE-only launch loads no ADE class and reads no `ade-state.json`.

- No `ui` class names `com.editora.ade`. `ui` holds the window as `ui.AdeWindow`, and `ui/AdeWindows` opens it
  through the `ui.AdeWindowOpener` service, which `ade.AdeOpener` provides (registered in `module-info.java` and
  `META-INF/services`). The service is looked up when the first ADE window is asked for.
- `WindowManager` creates `AdeWindows` the first time an ADE is asked for, and only `AdeWindows` and the
  `ui.Ade*` classes it makes name the `AdeWindow` types.

This matters because of the HotSpot verifier. A method that hands an `AdeWindows.Host` to
`AdeWindowOpener.open` makes the verifier load both types while it checks the caller, even if the method never runs.

`AdeClassesNotLoadedTest` guards this. It starts the editor in a child JVM with `-Xlog:class+load` and fails if a
`com.editora.ade` class, `AdeWindow`, `AdeWindowOpener`, `AdeWindows` or `SessionCatalogs` shows up.

## Not yet

These are later parts of M3 and later milestones:

- sessions in the sidebar;
- the transcript and composer;
- the New session dialog;
- real side panes;
- an agent behind any of them.

The ADE holds no project services yet. `--project` sets the window title and the folder that Show IDE opens.
