/**
 * The Claude Code CLI as an AI Agent backend: Editora drives the official {@code claude} program in print mode over
 * stream-json and offers it to the AI Agent panel as an ACP agent that runs in the editor. The CLI signs in, runs its
 * own tool loop and bills the user's own Claude plan; Editora never reads its credentials.
 */
@NullMarked
package com.editora.claudecli;

import org.jspecify.annotations.NullMarked;
