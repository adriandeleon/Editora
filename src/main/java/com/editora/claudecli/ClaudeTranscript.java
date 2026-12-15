package com.editora.claudecli;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * What the panel was shown of each Claude Code CLI chat, kept so that reopening the chat shows it again: the CLI keeps
 * the conversation, but it offers no way to read it back. One owner-only file of {@code session/update}s per chat in
 * the configuration directory's {@link #FOLDER}, appended as the chat goes; a message's streamed pieces are written as
 * one update. The newest {@link #MAX_CHATS} are kept, each up to {@link #MAX_BYTES}.
 *
 * <p>A subagent's updates (its child session's, docs/ade-side-sessions.md part A) are kept in its chat's file, each
 * marked with the child's id ({@link #SESSION_FIELD}), and its announcements ({@code subagent_update}) as the chat's:
 * a reopened chat shows its subagents again, with their steps.
 */
public final class ClaudeTranscript {

    /** The configuration directory's folder of these files. */
    public static final String FOLDER = "claude-cli-chats";

    static final int MAX_CHATS = 40;

    /** A chat's file stops growing here: what comes after is not shown again. */
    static final long MAX_BYTES = 8L * 1024 * 1024;

    /**
     * Not an ACP update: the effort level the chat was put in ({@code effort}, or {@code default}), kept so that a
     * reopened chat starts in it again. Never shown; the last one read wins ({@link #effortOf}).
     */
    static final String EFFORT_UPDATE = "_editora_effort";

    /**
     * An Editora update the client is sent and shown nothing for: {@code messageId}, the uuid of a message of the CLI's
     * session (an assistant message, a tool's result), in the order they came. The ADE keeps them with its transcript,
     * and Rewind to here names the last one before a prompt as where the conversation resumes
     * ({@code --resume-session-at}; docs/ade-sessions.md, "Rewinding the conversation").
     */
    public static final String MESSAGE_UPDATE = "_editora_message";

    /**
     * Not an ACP update: the conversation was rewound. {@code prompt}: the uuid of the first prompt it left out (what
     * was shown from that prompt on is not shown again); {@code resumeAt}: the message the CLI resumes at, until a
     * prompt is sent; {@code cliSession}: a new CLI session the chat runs in from here (a rewind to before its first
     * prompt), started as a copy of {@code forkFrom} when set. Never shown.
     */
    static final String REWIND_UPDATE = "_editora_rewind";

    /**
     * Not an ACP update: the chat started as a copy of CLI session {@code from} (its parent's conversation, at
     * {@code resumeAt} when set), which the CLI makes as the chat's first prompt is sent. Never shown.
     */
    static final String FORK_UPDATE = "_editora_fork";

    /** The field of a kept or sent update with Editora's own facts about it ({@code messageId}, {@code duringTurn}). */
    public static final String META = "_meta";

    /** The key of Editora's facts under {@link #META}. */
    public static final String EDITORA = "editora";

    /**
     * The updates that are the transcript, the chat's {@link #EFFORT_UPDATE}s, and the conversation's own marks
     * ({@link #MESSAGE_UPDATE}, {@link #REWIND_UPDATE}, {@link #FORK_UPDATE}, and where it was compacted); the rest (usage, modes, commands) is
     * the chat's state now.
     */
    static final Set<String> KEPT = Set.of(
            "user_message_chunk",
            "agent_message_chunk",
            "agent_thought_chunk",
            "tool_call",
            "tool_call_update",
            "plan",
            "subagent_update",
            EFFORT_UPDATE,
            MESSAGE_UPDATE,
            REWIND_UPDATE,
            FORK_UPDATE,
            com.editora.agent.AcpJson.COMPACTED_UPDATE);

    /** The kept updates that are the chat's own facts, never shown. */
    private static final Set<String> NOT_SHOWN = Set.of(EFFORT_UPDATE, REWIND_UPDATE, FORK_UPDATE);

    /** Where a chat's CLI conversation was copied from: CLI session {@code from}, at message {@code at} (null: all). */
    record Fork(String from, @Nullable String at) {}

    /**
     * How a reopened chat's CLI starts again, read from what was kept: the CLI session it runs in ({@code cliSession},
     * its own id unless a rewind started a new one), whether the CLI keeps that session already ({@code kept}: a
     * prompt was sent in it), the message to resume at while a rewind waits for its next prompt ({@code resumeAt}),
     * the session to copy while a fork waits for its first prompt ({@code forkFrom}), and the fork it started as
     * ({@code origin}, null when it did not).
     */
    record Resume(
            String cliSession,
            boolean kept,
            @Nullable String resumeAt,
            @Nullable String forkFrom,
            @Nullable Fork origin) {}

    /** How chat {@code id}'s CLI starts again after {@code kept} (oldest first). Pure. */
    static Resume resumeOf(String id, List<ObjectNode> kept) {
        String cli = id;
        boolean prompted = true; // a chat with nothing kept (pruned, or from before this file) is the CLI's already
        String resumeAt = null;
        String forkFrom = null;
        Fork origin = null;
        for (ObjectNode u : kept) {
            switch (u.path("sessionUpdate").asText()) {
                case FORK_UPDATE -> {
                    String from = textOrNull(u, "from");
                    if (from != null) {
                        origin = new Fork(from, textOrNull(u, "resumeAt"));
                        forkFrom = from;
                        resumeAt = origin.at();
                        prompted = false;
                    }
                }
                case REWIND_UPDATE -> {
                    String session = textOrNull(u, "cliSession");
                    if (session != null) {
                        cli = session;
                        prompted = false;
                        forkFrom = textOrNull(u, "forkFrom");
                    }
                    resumeAt = textOrNull(u, "resumeAt");
                }
                case "user_message_chunk" -> {
                    if (!u.has(SESSION_FIELD)) {
                        prompted = true; // sent in the CLI session: kept there, past any resume point or copy
                        resumeAt = null;
                        forkFrom = null;
                    }
                }
                default -> {}
            }
        }
        return new Resume(cli, prompted, resumeAt, forkFrom, origin);
    }

    /**
     * What a reopened chat shows again of {@code kept} (oldest first): each update the client is sent, less the chat's
     * own facts, and less what a rewind of the conversation left out (from the rewound prompt to the rewind). Pure.
     */
    static List<ObjectNode> shown(List<ObjectNode> kept) {
        List<ObjectNode> out = new ArrayList<>();
        for (ObjectNode u : kept) {
            String kind = u.path("sessionUpdate").asText();
            if (kind.equals(REWIND_UPDATE)) {
                String prompt = textOrNull(u, "prompt");
                for (int i = out.size() - 1; prompt != null && i >= 0; i--) {
                    if (prompt.equals(messageIdOf(out.get(i)))) {
                        out.subList(i, out.size()).clear();
                        break;
                    }
                }
            } else if (!NOT_SHOWN.contains(kind)) {
                out.add(u);
            }
        }
        return out;
    }

    /** The uuid Editora gave the prompt a kept {@code user_message_chunk} shows, or null. */
    static @Nullable String messageIdOf(ObjectNode update) {
        if (!"user_message_chunk".equals(update.path("sessionUpdate").asText())) {
            return null;
        }
        return textOrNull(update.path(META).path(EDITORA), "messageId");
    }

    private static @Nullable String textOrNull(JsonNode n, String field) {
        JsonNode v = n.get(field);
        return v == null || !v.isTextual() || v.asText().isBlank() ? null : v.asText();
    }

    /**
     * The effort level the last {@link #EFFORT_UPDATE} of {@code kept} put the chat in: a level, or null for the CLI's
     * own default, or when none was kept.
     */
    static @Nullable String effortOf(List<ObjectNode> kept) {
        String effort = null;
        for (ObjectNode u : kept) {
            if (EFFORT_UPDATE.equals(u.path("sessionUpdate").asText())) {
                String level = u.path("effort").asText("");
                effort = ClaudeCli.EFFORTS.contains(level) ? level : null;
            }
        }
        return effort;
    }

    /**
     * {@code update} without the pictures of its tool result (a screenshot's base64): this file keeps what is shown
     * again in words, within {@link #MAX_BYTES}; an ADE session's log keeps the pictures by reference
     * (docs/ade-transcript.md, "Images"). {@code update} itself when it has none. Pure.
     */
    static ObjectNode withoutImages(ObjectNode update) {
        JsonNode content = update.path("content");
        if (!content.isArray()) {
            return update;
        }
        boolean any = false;
        for (JsonNode block : content) {
            any |= "image".equals(block.path("content").path("type").asText());
        }
        if (!any) {
            return update;
        }
        ObjectNode copy = update.deepCopy();
        com.fasterxml.jackson.databind.node.ArrayNode kept = copy.putArray("content");
        for (JsonNode block : content) {
            if (!"image".equals(block.path("content").path("type").asText())) {
                kept.add(block);
            }
        }
        return copy;
    }

    /** The field that marks a kept update as a subagent's: its child session's id. Not part of ACP's update. */
    public static final String SESSION_FIELD = "_editoraSession";

    /** The child session a kept update is for, or null for the chat's own; takes the mark off {@code kept}. */
    public static @Nullable String sessionOf(ObjectNode kept) {
        JsonNode v = kept.remove(SESSION_FIELD);
        return v == null || !v.isTextual() || v.asText().isBlank() ? null : v.asText();
    }

    private static final Set<String> CHUNKS =
            Set.of("user_message_chunk", "agent_message_chunk", "agent_thought_chunk");

    private static final Pattern ID = Pattern.compile("[A-Za-z0-9-]{1,64}");

    private final Path dir;
    private final ObjectMapper m;

    public ClaudeTranscript(Path dir, ObjectMapper m) {
        this.dir = dir;
        this.m = m;
    }

    static boolean validId(String id) {
        return ID.matcher(id).matches();
    }

    /** The updates kept for chat {@code id}, oldest first; none when there is no file or it cannot be read. */
    public List<ObjectNode> read(String id) {
        List<ObjectNode> out = new ArrayList<>();
        if (!validId(id)) {
            return out;
        }
        Path file = dir.resolve(id + ".jsonl");
        if (!Files.isRegularFile(file)) {
            return out;
        }
        try (BufferedReader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;
            while ((line = r.readLine()) != null) {
                try {
                    JsonNode n = m.readTree(line);
                    if (n instanceof ObjectNode o
                            && KEPT.contains(o.path("sessionUpdate").asText())) {
                        out.add(o);
                    }
                } catch (IOException e) {
                    // a line cut short when Editora stopped: the rest still reads
                }
            }
        } catch (IOException | RuntimeException e) {
            return out;
        }
        return out;
    }

    /** Deletes chat {@code id}'s file, if there is one. */
    public void delete(String id) throws IOException {
        if (validId(id)) {
            Files.deleteIfExists(dir.resolve(id + ".jsonl"));
        }
    }

    /** A recorder for chat {@code id}: what it is given goes to the chat's file. */
    public Recorder recorder(String id) {
        return new Recorder(id);
    }

    /**
     * Records one chat's updates. Thread-safe: the CLI's reader, the permission threads and a turn's end all record.
     * A failure to write stops the recording; the chat goes on.
     */
    public final class Recorder {
        private final String id;
        private @Nullable String pendingKind;
        /** The session of the text in {@link #pending}: null for the chat's own. */
        private @Nullable String pendingSession;

        private final StringBuilder pending = new StringBuilder();
        private boolean failed;
        private boolean pruned;

        private Recorder(String id) {
            this.id = id;
            failed = !validId(id);
        }

        /** Records {@code update} if it is part of the transcript; streamed text waits for the rest of its message. */
        public synchronized void record(ObjectNode update) {
            record(update, null);
        }

        /** As {@link #record(ObjectNode)}, for session {@code session}: a subagent's child session, or null. */
        public synchronized void record(ObjectNode update, @Nullable String session) {
            String kind = update.path("sessionUpdate").asText();
            if (!KEPT.contains(kind) || failed) {
                return;
            }
            if (CHUNKS.contains(kind)
                    && !update.has(META) // a prompt with its uuid: kept whole, its facts with it
                    && update.path("content").path("type").asText().equals("text")) {
                if (!kind.equals(pendingKind) || !java.util.Objects.equals(session, pendingSession)) {
                    flush();
                    pendingKind = kind;
                    pendingSession = session;
                }
                pending.append(update.path("content").path("text").asText());
                return;
            }
            flush();
            append(marked(withoutImages(update), session));
        }

        private ObjectNode marked(ObjectNode update, @Nullable String session) {
            if (session == null) {
                return update;
            }
            ObjectNode copy = update.deepCopy();
            copy.put(SESSION_FIELD, session);
            return copy;
        }

        /** Writes the message in progress: a turn ended, or something else comes next. */
        public synchronized void flush() {
            String kind = pendingKind;
            if (kind == null) {
                return;
            }
            pendingKind = null;
            ObjectNode u = m.createObjectNode().put("sessionUpdate", kind);
            u.putObject("content").put("type", "text").put("text", pending.toString());
            pending.setLength(0);
            String session = pendingSession;
            pendingSession = null;
            append(marked(u, session));
        }

        private void append(ObjectNode update) {
            if (failed) {
                return;
            }
            try {
                Files.createDirectories(dir);
                Path file = dir.resolve(id + ".jsonl");
                if (!Files.exists(file)) {
                    createOwnerOnly(file);
                } else if (Files.size(file) >= MAX_BYTES) {
                    return;
                }
                try (Writer w = Files.newBufferedWriter(
                        file, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
                    w.write(m.writeValueAsString(update));
                    w.write('\n');
                }
                if (!pruned) {
                    pruned = true;
                    prune();
                }
            } catch (IOException | RuntimeException e) {
                failed = true;
            }
        }
    }

    private void prune() throws IOException {
        List<Path> files;
        try (Stream<Path> list = Files.list(dir)) {
            files = list.filter(p -> p.getFileName().toString().endsWith(".jsonl"))
                    .sorted(Comparator.comparingLong(ClaudeTranscript::modified).reversed())
                    .toList();
        }
        for (Path old : files.subList(Math.min(MAX_CHATS, files.size()), files.size())) {
            Files.deleteIfExists(old);
        }
    }

    private static long modified(Path p) {
        try {
            return Files.getLastModifiedTime(p).toMillis();
        } catch (IOException e) {
            return 0;
        }
    }

    /** Creates {@code file} readable by its owner only (where the file system has POSIX permissions). */
    private static void createOwnerOnly(Path file) throws IOException {
        if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            Files.createFile(file, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        } else {
            Files.createFile(file);
        }
    }
}
