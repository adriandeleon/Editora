/**
 * The app icon's badge: how many agent sessions wait on you, on the dock or taskbar icon, as Claude Code Desktop shows
 * it. One {@link com.editora.badge.AppBadge} over the OS's own call (a {@code com.canonical.Unity.LauncherEntry}
 * signal on Linux, the dock tile's badge label on macOS, a taskbar flash on Windows), reached through the JDK's
 * foreign-function API.
 */
@NullMarked
package com.editora.badge;

import org.jspecify.annotations.NullMarked;
