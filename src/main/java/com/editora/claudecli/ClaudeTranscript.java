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
 */
public final class ClaudeTranscript {

    /** The configuration directory's folder of these files. */
    public static final String FOLDER = "claude-cli-chats";

    static final int MAX_CHATS = 40;

    /** A chat's file stops growing here: what comes after is not shown again. */
    static final long MAX_BYTES = 8L * 1024 * 1024;

    /** The updates that are the transcript; the rest (usage, modes, commands) is the chat's state now. */
    static final Set<String> KEPT = Set.of(
            "user_message_chunk",
            "agent_message_chunk",
            "agent_thought_chunk",
            "tool_call",
            "tool_call_update",
            "plan");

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
        private final StringBuilder pending = new StringBuilder();
        private boolean failed;
        private boolean pruned;

        private Recorder(String id) {
            this.id = id;
            failed = !validId(id);
        }

        /** Records {@code update} if it is part of the transcript; streamed text waits for the rest of its message. */
        public synchronized void record(ObjectNode update) {
            String kind = update.path("sessionUpdate").asText();
            if (!KEPT.contains(kind) || failed) {
                return;
            }
            if (CHUNKS.contains(kind)
                    && update.path("content").path("type").asText().equals("text")) {
                if (!kind.equals(pendingKind)) {
                    flush();
                    pendingKind = kind;
                }
                pending.append(update.path("content").path("text").asText());
                return;
            }
            flush();
            append(update);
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
            append(u);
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
