package com.editora.ui;

import javafx.scene.layout.BorderPane;
import javafx.scene.layout.VBox;

import org.jspecify.annotations.Nullable;

/**
 * One side of an ADE window's middle column (docs/ade-sessions.md, "Split view"), with the chat it shows.
 * {@link AdeSessions} holds two: the focused side, which every command reads, and the parked one beside it while
 * the split view is open. Moving the focus swaps the two references, so never keep a side in a local across a
 * focus change. FX thread.
 */
final class AdeChatSide {
    /** The side's own region in the split view: the header over the transcript over the composer. */
    final BorderPane center;

    final AdeComposer composer;

    @Nullable
    AdeTranscript view;

    /** The chat the side shows, by record id; null for none. */
    @Nullable
    String shownId;

    /**
     * The chat the side showed before {@link #shownId}, by record id; null for none. Where the side goes back to when
     * its chat is dragged or opened onto the other side (G11).
     */
    @Nullable
    String previousId;

    /** The side shows chat {@code id} now (null: none); the one it showed before is kept in {@link #previousId}. */
    void shows(@Nullable String id) {
        String was = shownId;
        if (was != null && !was.equals(id)) {
            previousId = was;
        }
        shownId = id;
    }

    /**
     * The chat object the transcript is shown from, while one is: a chat shown from an IDE window and then made here
     * keeps its id, so "already shown" is this object, not the id (ADE review 2026-12 round 2, A1).
     */
    @Nullable
    AdeChat shownChat;

    /** Stops the composer following the shown chat's turns from its transcript, while it does. */
    @Nullable
    Runnable busyUnfollow;

    /** The side's line over the transcript: project, base → branch, +N −M, Review, the ways back. */
    final AdeSessionHeader header;

    /** What sits over the side's transcript: its session header, and the pull request's banner while focused. */
    final VBox top;

    /** The objective card in {@link #top} once one was shown (O1); in it only while the chat has an objective. */
    @Nullable
    AdeObjectiveCard objective;

    /** The Since you left line in {@link #top} (H12), while it shows one. */
    javafx.scene.@Nullable Node since;

    AdeChatSide(BorderPane center, AdeComposer composer, AdeSessionHeader header, VBox top) {
        this.center = center;
        this.composer = composer;
        this.header = header;
        this.top = top;
    }
}
