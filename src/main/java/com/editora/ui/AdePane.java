package com.editora.ui;

import javafx.scene.layout.Region;

import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;

/**
 * One side pane of the ADE window (docs/ade-side-panes.md). {@link AdePanes} has it follow the shown chat's
 * {@link TranscriptModel} only while it is on screen, so a pane that is not shown is attached to no model and does no
 * work per transcript event.
 */
interface AdePane {

    /** What the pane shows; built once, kept while the window lives. */
    Region view();

    /**
     * Follows {@code model}: the pane stops listening to the one it followed (no event of it reaches the pane after
     * this), and shows {@code model}, or its no-session state for {@code null}.
     */
    void follow(@Nullable TranscriptModel model);

    /** Moves the keyboard focus into the pane. */
    void focus();
}
