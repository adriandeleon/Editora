package com.editora.ui;

import java.nio.file.Path;

import javafx.scene.layout.Region;

import com.editora.session.SessionRecord;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;

/**
 * One side pane of the ADE window (docs/ade-side-panes.md). {@link AdePanes} has it follow the shown chat's
 * {@link TranscriptModel} only while it is on screen, so a pane that is not shown is attached to no model and does no
 * work per transcript event.
 */
interface AdePane {

    /**
     * What a pane may know of the chat shown beyond its transcript: the folder it works in (its worktree when it has
     * one, else its project; null for none), the session that runs it (here, or the IDE window's), and its catalog
     * record.
     */
    record Context(
            TranscriptModel transcript,
            @Nullable Path folder,
            @Nullable AgentSession session,
            @Nullable SessionRecord record) {

        /** A chat known only by its transcript. */
        static Context of(TranscriptModel transcript) {
            return new Context(transcript, null, null, null);
        }
    }

    /** What the pane shows; built once, kept while the window lives. */
    Region view();

    /**
     * Follows {@code model}: the pane stops listening to the one it followed (no event of it reaches the pane after
     * this), and shows {@code model}, or its no-session state for {@code null}.
     */
    void follow(@Nullable TranscriptModel model);

    /**
     * Follows {@code chat} (null: none), with the same rule as {@link #follow(TranscriptModel)}. A pane that needs
     * more than the transcript (the Diff pane: the session's worktree and change sets) overrides this one.
     */
    default void followChat(@Nullable Context chat) {
        follow(chat == null ? null : chat.transcript());
    }

    /** Moves the keyboard focus into the pane. */
    void focus();
}
