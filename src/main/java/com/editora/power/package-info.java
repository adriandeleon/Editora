/**
 * Keeping the machine awake while an agent works: one {@link com.editora.power.SleepInhibitor} over the OS's own
 * call (a logind inhibitor lock on Linux, an IOKit power assertion on macOS, {@code SetThreadExecutionState} on
 * Windows), reached through the JDK's foreign-function API.
 */
@NullMarked
package com.editora.power;

import org.jspecify.annotations.NullMarked;
