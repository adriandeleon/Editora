# 0024. The ADE's tray icon: each OS's own tray through FFM, AWT kept headless

**Status:** Accepted (2026-12-20)

## Context

The ADE wanted a tray icon for its notifications and to keep running with its window closed
([ade-tray.md](../ade-tray.md)). Pauta's TRAY-01 asks for a StatusNotifierItem on Linux and AWT's `SystemTray` on
Windows and macOS, and TRAY-14 for AWT made headful there; Torrenta does that (dbus-java on Linux, AWT elsewhere).
Editora forces `java.awt.headless=true` before anything else ([0006](0006-headless-awt-guard.md)), because AWT and Glass
on macOS deadlock and a headful AWT starts its own toolkit thread and event queue beside JavaFX's.

## Decision

Bind each OS's own tray with the JDK's FFM API and keep AWT headless everywhere:

- Linux: StatusNotifierItem and dbusmenu over libsystemd's sd-bus, no D-Bus library added.
- Windows: `Shell_NotifyIconW` with a hidden window and its message loop on a thread of its own.
- macOS: `NSStatusItem` through the Objective-C runtime on the FX thread (AppKit's main thread).

## Consequences

- No new dependency, no AWT toolkit on any OS, and the tray can be turned on and off without a restart (TRAY-14's
  "restart to show the tray icon" never comes up).
- Editora deviates from TRAY-01's AWT clause on Windows and macOS and its "never on the FX thread" on macOS, and from
  TRAY-14. The FX-thread calls on macOS are a handful of Objective-C messages per change.
- Three backends of native code to keep: each has pure, tested wire or struct code (`SniWireTest`,
  `WindowsNotifyIconTest`), Linux is tested end to end against a private bus, and Windows has a smoke test on its CI
  lane. macOS is tested by hand only.
