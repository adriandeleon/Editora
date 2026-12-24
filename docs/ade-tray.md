# The ADE's tray icon

The ADE window has an icon in the desktop's tray (the notification area on Windows, the menu bar on macOS, a
StatusNotifier host's panel on Linux) for as long as the window is open. It says whether the ADE's chats are idle,
working or waiting on you, and how many wait; its menu lists those waiting chats. Notifications stay
`DesktopNotifier`'s on every OS (Pauta TRAY-09: one notifier, the PowerShell toast on Windows, never the tray's
balloon); a click on one shows a window hidden in the tray. With **Closing the ADE window keeps it in
the tray** on, closing the window hides it behind the icon, and the agents go on working. The decision to
bind each platform's own tray through FFM rather than AWT is [decision 0025](decisions/0025-native-tray-icon.md).

## The pieces

| What | Where |
|---|---|
| What the icon shows | `tray/TrayView`: a state (idle, working, waiting), the waiting count, a tooltip and the menu's items. Built on the FX thread by `AdeTray.menu`, pure. |
| One tray | `tray/Tray`: `show(view)`, `dispose()`, and `Tray.Events` back (`activated`, `chosen(id)`, `availability(available, reason)`), called on the backend's thread. |
| Which tray | `tray/Trays.create`: `LinuxStatusNotifier`, `WindowsNotifyIcon` or `MacStatusItem` by `Os.current()`; `-Deditora.tray=off` (set for every test in `pom.xml`) makes none. A backend that cannot bind reports `availability(false, reason)`. |
| The pictures | `tray/TrayImages`: the app icon at the asked size, drawn with Java2D on a `BufferedImage` (which works with AWT headless); working adds a blue dot, waiting an amber badge with the count (9+ past nine, a plain dot under 20 px). macOS gets a black template image. |
| The FX side | `ui/AdeTray`, one per app: made when the ADE window shows (`AdeWindows` → `attach`), gone when it closes or the app quits (`detach`). `AdeAttention.listed` hands it the chats (`trayRows`) on each relisting. |
| Close to tray | `AdeWindow.Host.hideToTray`, asked by `AdeController`'s close request and its Close command. |
| Settings | `adeTrayIcon` (on), `adeCloseToTray` (off) and `adeStartInTray` (on), Settings ▸ AI Agent ▸ ADE sessions and `ade.changeSetting`. Schema 223. Start at login is no setting: the switch shows the OS's entry. |
| Start at login | `tray/Autostart` and the pure `tray/AutostartSpec`; the switch in `SettingsAiPages.startAtLoginRow`. |
| A start behind the icon | `--minimized` (`App.minimizedFlag`), `AdeWindows.open(…, minimized)`, `AdeTray.startBehindIcon`. |

## Linux: StatusNotifierItem over sd-bus

`LinuxStatusNotifier` speaks the [StatusNotifierItem](https://www.freedesktop.org/wiki/Specifications/StatusNotifierItem/)
and `com.canonical.dbusmenu` protocols through libsystemd's sd-bus, bound with FFM (`SdBus`), so there is no D-Bus
library to ship. Everything runs on one daemon thread, `editora-tray`:

- It owns `org.kde.StatusNotifierItem-<pid>-<n>`, exports `/StatusNotifierItem` and `/MenuBar` (one `sd_bus_add_object`
  handler each, upcalls that catch every `Throwable`, since one that escapes kills the JVM), and registers with
  `org.kde.StatusNotifierWatcher`. With no watcher (stock GNOME without the AppIndicator extension) it reports
  `availability(false, …)` and waits: a `NameOwnerChanged` match registers it when a watcher comes, and reports it gone
  when the watcher goes.
- The thread `poll`s the bus's fd and an `eventfd` that `show` and `dispose` write, so an idle icon costs no timer and
  no wake-up. A view equal to the last one is dropped before it reaches the thread.
- `SniWire` writes the properties, the icon pixmaps (16, 22, 24, 32 and 48 px, network-order ARGB) and the menu's
  `GetLayout` through `BusOut`, so the encoding is tested without a bus (`SniWireTest`). A change emits `NewIcon`,
  `NewAttentionIcon`, `NewToolTip`, `NewStatus` (waiting is `NeedsAttention`) and, for the menu, `LayoutUpdated`.

`LinuxStatusNotifierTest` runs it against a private `dbus-daemon` with a fake watcher, and reads it back with `gdbus`.
It was also checked against GNOME Shell's AppIndicator extension: the shell read the item and its menu and a click on
**Show ADE** came back as `chosen`.

## Windows: Shell_NotifyIconW

`WindowsNotifyIcon` makes a hidden window on its own thread, `editora-tray`, whose window procedure is an FFM upcall,
and runs that thread's message loop. The icon is added with `NOTIFYICON_VERSION_4`; a click or Enter is `activated`,
the context menu is a `TrackPopupMenuEx` at the point Windows gives, and `TaskbarCreated` (Explorer restarting) adds the
icon again. Its pictures are `CreateIconIndirect` from a 32-bit DIB at `SM_CXSMICON`. The tooltip is cut to its
field's length without splitting a surrogate pair. The icon shows no balloon: a balloon is what TRAY-09 forbids. `show` and `dispose` post a message to the window, so the
FX thread never waits on the shell.

## macOS: NSStatusItem

`MacStatusItem` calls AppKit through the Objective-C runtime (`objc_msgSend` with each call's own signature) on the FX
thread, which is AppKit's main thread. The item has a template image (so the menu bar tints it), the waiting count as
its title, and an `NSMenu` whose items target a small class made at run time, `EditoraTrayTarget`, whose
`editoraChoose:` is an upcall. Notifications stay `DesktopNotifier`'s (`osascript`). It has not run on a Mac yet; CI
runs JavaFX headless there, where the FX thread is not AppKit's.

## The menu

The chats' state first (a disabled line: *2 waiting on you · 1 working*), then up to nine chats that wait on you,
oldest first, each opening its chat (*… and 3 more* past nine), then **Show ADE** and **Quit Editora**. A click on the
icon itself shows the window. Every item does what the window can already do (Pauta TRAY-02). **Quit Editora** is the
ADE's Quit (`WindowManager.quitFromAde`), which ends the app whether the window shows or not (TRAY-04).

## Close to tray

Read at close time (TRAY-03): the close button and the Close command hide the window only when the setting is on, an
icon exists and its host said it is on screen. Hiding sets `Platform.setImplicitExit(false)`, and showing the window
again gives back the value it had (TestFX runs with it off). The window comes back by the icon, its menu, a
notification's click, a second `editora --ade`, or by the icon going away: turning the icon off, or a tray host that
quits, shows a hidden window again. With no icon and the setting on, the ADE's status line says why there is none and
that closing the window closes it (TRAY-02). The agents, their terminals and the ADE's services go on while hidden:
nothing in the window is torn down.

## Testing the icon

Settings ▸ AI Agent ▸ ADE sessions ▸ **Test the tray icon** has a **Test** button (`TrayProbe`). It makes a tray icon
of its own the way the ADE's is made (`AdeTray.factory`), so it gets the answer the ADE would, whether or not the ADE
window is open: a waiting icon with a badge of one, and a menu with its title and **Remove the test icon**. The row
says what the desktop answered: the test icon is in the tray; no tray icon, and why (no StatusNotifierWatcher, the
`editora.tray=off` property, a library that would not bind); or no answer in ten seconds. The icon goes after ten
seconds or at **Remove**, and the button waits until then. `TrayProbeFxTest` drives it with a fake tray.

## `--minimized`

`editora --minimized` starts the ADE with no window in front (Pauta TRAY-05); it implies `--ade`, since the icon is
the ADE's, and it is what the start-at-login entry runs. The window is built minimized (`Stage.setIconified` before it
shows, so it lays out and is on the taskbar or in the Dock meanwhile) and `AdeTray.startBehindIcon` waits for the
tray's first answer:

- the icon came: the window hides behind it, as a close to the tray does (implicit exit off until it shows again);
- no icon came, or none can be made: the window is shown after all, and its status line says why (TRAY-02);
- the icon is turned off: nothing is waited for, and the window stays minimized.

A second `--minimized` while Editora runs (a login start with Editora already open) leaves an open ADE where it is; a
second plain `editora --ade` brings a hidden one forward (TRAY-13).

## Start at login

Settings ▸ AI Agent ▸ ADE sessions ▸ **Start the ADE when you log in** writes the OS's own entry, and nothing else
(TRAY-06): `~/.config/autostart/editora-ade.desktop` on Linux (a quoted `Exec`, `StartupWMClass=com.editora.App`, the
installed icon, `X-KDE-autostart-after=panel` so Plasma's tray host is up first), a LaunchAgent
`~/Library/LaunchAgents/com.editora.ade.autostart.plist` on macOS (`RunAtLoad`, not kept alive; no `launchctl load`,
which would start a second Editora now), and the `HKCU\…\Run` value `Editora` on Windows (imported from a UTF-16
`.reg` file, so quoting survives). Each runs the launcher with `--ade`, and `--minimized` while **Start it behind the
tray icon** (`adeStartInTray`) is on.

- The entry is the one truth: the switch reads it off the FX thread each time Settings is shown, so an entry turned off
  in GNOME Tweaks (`X-GNOME-Autostart-enabled=false`), KDE's Autostart page (`Hidden=true`) or Task Manager (an odd
  first byte of its `StartupApproved\Run` value) shows off. Turning it on here clears Task Manager's "disabled".
- Only an installed Editora writes it (TRAY-07): the launcher is `jpackage.app-path`, or `$APPIMAGE` for an AppImage
  (whose mount goes with the process). A run from source shows the switch grayed, saying only an installed Editora can
  start at login. The installers never write it.
- An entry that runs but names another launcher (Editora moved, a new version elsewhere) is written again when the ADE
  opens, off the FX thread; one turned off stays off. Changing **Start it behind the tray icon** rewrites an entry
  that is on.

Torrenta's `Autostart` and `AutostartSpec`, with Editora's names; `AutostartSpecTest` holds each OS's entry byte for
byte and `AutostartTest` runs it on a home folder of its own (and a stand-in `reg.exe`).

## Pauta

Editora's tray is native on every OS, where TRAY-01 asks for AWT's `SystemTray` on Windows and macOS and TRAY-14 for
AWT made headful there. Decision 0025 has the reasons. TRAY-01 is a `pending` entry in `pauta.json` (a MUST cannot
be a deviation), tracked in [#2511](https://github.com/adriandeleon/Editora/issues/2511); TRAY-14 is a `deviation`.
TRAY-05 (`--minimized`), TRAY-06 and TRAY-07 (start at login) are met as above.

## Performance

No hot path changes. The tray's work runs on its own thread (Linux, Windows); the FX thread builds one small
`TrayView` per relisting of the sessions, which happens per state change, never per streamed chunk, and a view equal to
the last one goes no further. The pictures are drawn on the tray's thread, from icons read once. The start-at-login
entry is read and written on a virtual thread (`BlockingTasks`), never on the FX thread; a run from source does not
even start one at the ADE's opening.
