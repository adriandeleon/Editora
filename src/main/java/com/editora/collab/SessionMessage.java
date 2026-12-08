package com.editora.collab;

import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * The messages about a shared project rather than one document, as {@link CollabCodec} writes them: the files in
 * it, opening, closing and saving them, whether the host's copy has unsaved changes, and who is looking at which
 * file. They travel on the same connection as the {@link CollabMessage}s; {@link LinkMux} tells them apart.
 *
 * <p>A document's id is its path under the shared root, with {@code /} between names ({@code src/Main.java}); a
 * folder's is the same, and the root is {@code ""}.
 */
public sealed interface SessionMessage {

    /** The most entries one listing may hold. */
    int MAX_ENTRIES = 20_000;

    /** The most participants one list may hold. */
    int MAX_PARTICIPANTS = 256;

    /** Why a request was refused: the file is not shared, or no longer there, or cannot be shared. */
    String REFUSED_NOT_SHARED = "notShared";

    String REFUSED_MISSING = "missing";
    String REFUSED_CANNOT = "cannot";
    String REFUSED_CLOSED = "closed";
    String REFUSED_VIEWER = "viewer";
    String REFUSED_SAVE = "save";
    /** A guest's save of a file that runs code on the host when saved (a build script, Editora's settings). */
    String REFUSED_RUNS = "runs";
    /** A guest with too many documents open, or too many requests waiting on the host. */
    String REFUSED_LIMIT = "limit";

    /** Either way: the sender stopped this document's channel (closed its tab, or the host stopped sharing it). */
    record Part(String doc) implements SessionMessage {}

    /** Guest → host: what is in folder {@code dir}? */
    record ListDir(String dir) implements SessionMessage {}

    /** One entry of a folder: a file or a folder, by name. */
    record Entry(String name, boolean folder) {}

    /** Host → guest: what is in {@code dir} that is shared; {@code refused} says why there is nothing, if so. */
    record Listing(
            String dir, List<Entry> entries, @Nullable String refused) implements SessionMessage {}

    /** Host → guests: something came, went or was renamed in folder {@code dir}; list it again if it is shown. */
    record Changed(String dir) implements SessionMessage {}

    /** Guest → host: open {@code doc}. The answer is its snapshot on its channel, or {@link Refused}. */
    record Open(String doc) implements SessionMessage {}

    /** Host → guest: a request about {@code doc} was refused, for {@code reason} (a {@code REFUSED_*} code). */
    record Refused(String doc, String reason) implements SessionMessage {}

    /** Guest → host: save {@code doc} (the host saves it with its own settings). */
    record Save(String doc) implements SessionMessage {}

    /** Host → guests: whether the host's copy of {@code doc} has unsaved changes. */
    record State(String doc, boolean dirty) implements SessionMessage {}

    /** Guest → host: the shared file this guest is looking at now, or none. */
    record Focus(@Nullable String doc) implements SessionMessage {}

    /**
     * One participant as the others see them: their name, whether they only watch, the file they are in; for an AI
     * agent working through someone's Editora, whose agent it is ({@code agentOf}, its owner's name).
     */
    record Who(
            String name,
            boolean host,
            boolean viewer,
            @Nullable String doc,
            @Nullable String agentOf) {

        /** A person, not an agent. */
        public Who(String name, boolean host, boolean viewer, @Nullable String doc) {
            this(name, host, viewer, doc, null);
        }
    }

    /** Host → guests: everyone in the session now, the host first. */
    record Participants(List<Who> people) implements SessionMessage {}

    /** Host → guests: the host stopped sharing; the session is over. */
    record Bye() implements SessionMessage {}
}
