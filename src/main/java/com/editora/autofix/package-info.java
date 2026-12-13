/**
 * Auto-fix's pure decisions for the ADE (docs/ade-autofix.md): when a watched pull request is polled
 * ({@link com.editora.autofix.AutofixPoll}) and what in a poll's answer wakes the chat
 * ({@link com.editora.autofix.AutofixEvents}). No JavaFX, no I/O: the ADE's {@code AdeAutofix} drives them. Nothing here
 * loads on an IDE-only start ({@code AdeClassesNotLoadedTest}).
 */
@NullMarked
package com.editora.autofix;

import org.jspecify.annotations.NullMarked;
