/**
 * The ADE window: Editora's session-first window beside the IDE (docs/ade-plan.md, docs/ade-launch.md). Nothing in
 * this package is loaded by a launch that opens only the IDE. It depends on {@code ui}, never the other way round:
 * {@code ui} holds the window as a {@code ui.AdeWindow} and opens one through the {@code ui.AdeWindowOpener} service
 * this package provides ({@link com.editora.ade.AdeOpener}), looked up only when an ADE window is asked for.
 */
@NullMarked
package com.editora.ade;

import org.jspecify.annotations.NullMarked;
