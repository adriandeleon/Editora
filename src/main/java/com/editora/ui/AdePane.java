package com.editora.ui;

import java.nio.file.Path;
import java.util.Set;

import javafx.scene.layout.Region;

import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;

/**
 * One side pane of the ADE window (docs/ade-side-panes.md). {@link AdePanes} has it follow the shown chat's
 * {@link TranscriptModel} and folder only while it is on screen, so a pane that is not shown is attached to no model,
 * watches nothing, and does no work per transcript event.
 */
interface AdePane {

    /** What the pane shows; built once, kept while the window lives. */
    Region view();

    /**
     * Follows {@code model}: the pane stops listening to the one it followed (no event of it reaches the pane after
     * this), and shows {@code model}, or its no-session state for {@code null}.
     */
    void follow(@Nullable TranscriptModel model);

    /**
     * Follows {@code model} and the folder its chat works in ({@code folder}: its worktree, else its project; null
     * for none), as {@link #follow(TranscriptModel)} does. A pane that shows the folder (Terminal, Files, Run / Test,
     * Problems) overrides it: it lets go of the old folder's watchers before it watches the new one. The default
     * follows the model alone.
     */
    default void follow(@Nullable TranscriptModel model, @Nullable Path folder) {
        follow(model);
    }

    /**
     * The chats that live now work in {@code folders} (normalized absolute paths): a pane that keeps something per
     * folder after it stops showing it (a terminal) lets the others go. Called whether or not the pane shows.
     */
    default void retain(Set<Path> folders) {}

    /** Moves the keyboard focus into the pane. */
    void focus();

    /** The window closed: the pane follows nothing and ends what it keeps (shells). */
    default void dispose() {
        follow(null, null);
    }
}
