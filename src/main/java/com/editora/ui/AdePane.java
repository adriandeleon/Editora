package com.editora.ui;

import java.nio.file.Path;
import java.util.Set;

import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.value.ObservableBooleanValue;
import javafx.beans.value.ObservableIntegerValue;
import javafx.scene.layout.Region;

import com.editora.session.SessionRecord;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;

/**
 * One side pane of the ADE window (docs/ade-side-panes.md). {@link AdePanes} has it follow the shown chat's
 * {@link TranscriptModel} and folder only while it is on screen, so a pane that is not shown is attached to no model,
 * watches nothing, and does no work per transcript event.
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

        /**
         * Whether this is the preview of a chat not open: a record, a folder, no session and an empty transcript. The
         * folder panes show its folder; a pane about the chat's run (Plan, Tasks, Terminal) says no session is open.
         */
        boolean preview() {
            return session == null && record != null;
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

    /**
     * The chat it follows had files changed that no transcript event tells of: an agent's write that lands after its
     * turn's last event, an MCP edit, a terminal agent's write, a kept change. A pane that reads those files reads them
     * again; the default does nothing. FX thread.
     */
    default void filesChanged() {}

    /**
     * Follows {@code chat} (null: none), with the same rule as {@link #follow(TranscriptModel)}. The default follows
     * its transcript and folder ({@link #follow(TranscriptModel, Path)}); a pane that needs more than that (the Diff
     * pane: the session's worktree and change sets) overrides this one.
     */
    default void followChat(@Nullable Context chat) {
        follow(chat == null ? null : chat.transcript(), chat == null ? null : chat.folder());
    }

    /**
     * Settings were applied in some window (a theme, font or terminal setting): a pane that draws with them (the
     * Terminal pane's terminals) reads them again. Called on every built pane, shown or not. The default does
     * nothing. FX thread.
     */
    default void settingsApplied() {}

    /** Moves the keyboard focus into the pane. */
    void focus();

    /**
     * Ask the Agent (ADE UI/UX review 2026-12-11, W24): drafts a prompt about the row selected (a failing test, a
     * problem, a failed check) in the shown session's composer, never sending it. False when the pane has nothing to
     * ask about, the default.
     */
    default boolean askAgent() {
        return false;
    }

    /**
     * Whether the pane has something under way (a reading, a test run): its stripe button badges a spinner while it
     * holds (TABS-22). A pane off screen follows nothing, so it has nothing under way. Never by default.
     */
    default ObservableBooleanValue busy() {
        return NEVER_BUSY;
    }

    /**
     * A number its stripe button shows while it is above zero (the Preview pane's errors and failed requests), or
     * null for none, the default. It holds while the pane is off screen ({@link #offScreenChat}).
     */
    default @Nullable ObservableIntegerValue count() {
        return null;
    }

    /**
     * The chat shown changed while this pane, already built, is off screen. A pane whose {@link #count} is about the
     * chat shown follows it for that alone; the default does nothing (a pane off screen follows nothing).
     */
    default void offScreenChat(@Nullable Context chat) {}

    /** {@link #busy} of a pane that never has anything under way. */
    ObservableBooleanValue NEVER_BUSY = new ReadOnlyBooleanWrapper(false).getReadOnlyProperty();

    /** The window closed: the pane follows nothing and ends what it keeps (shells). */
    default void dispose() {
        followChat(null);
    }
}
