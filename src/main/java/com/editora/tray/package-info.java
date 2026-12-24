/**
 * The ADE's tray icon (docs/ade-tray.md): an icon in the system tray or menu bar that says whether agent sessions
 * work or wait on you, with a menu of the sessions that wait, and, on Windows, the notifications. Three backends over
 * the JDK's foreign-function API, as {@code com.editora.badge} reaches the dock: a StatusNotifierItem with a
 * {@code com.canonical.dbusmenu} menu on the session bus through libsystemd's sd-bus on Linux
 * ({@link com.editora.tray.LinuxStatusNotifier}), {@code Shell_NotifyIconW} on a hidden window of its own on Windows
 * ({@link com.editora.tray.WindowsNotifyIcon}), and an {@code NSStatusItem} on macOS
 * ({@link com.editora.tray.MacStatusItem}). AWT's {@code SystemTray} is not used: AWT runs headless (see
 * {@code App.main}). The package knows nothing of JavaFX; {@code ui.AdeTray} drives it.
 */
@NullMarked
package com.editora.tray;

import org.jspecify.annotations.NullMarked;
