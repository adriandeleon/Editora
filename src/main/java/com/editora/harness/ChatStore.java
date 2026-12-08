package com.editora.harness;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * Where the Editora Agent keeps its chats between runs: one JSON file per chat in a folder of the configuration
 * directory, readable by the user alone. A chat is saved before its tool calls run and again when its turn ends,
 * so a chat cut off by a crash still resumes; a call whose result was never recorded is answered "interrupted" on
 * load ({@link #repair}), never run again. The oldest files past {@link #MAX_CHATS} are deleted.
 */
final class ChatStore {

    /** The folder's name inside the configuration directory. */
    static final String FOLDER = "agent-chats";

    /** How many chats are kept; the panel's history lists fewer. */
    static final int MAX_CHATS = 40;

    static final int VERSION = 1;

    /** What {@link #repair} answers a tool call with when its result was never recorded. */
    static final String INTERRUPTED = "Interrupted: Editora stopped before this call's result was recorded. It may"
            + " or may not have taken effect; check before doing it again.";

    /** A chat id that can name a file: what {@code session/new} makes (a UUID), nothing with a path in it. */
    private static final Pattern ID = Pattern.compile("[A-Za-z0-9-]{1,64}");

    /** One saved chat. {@code title} is its first prompt, cut short. */
    record Saved(
            String id,
            String folder,
            String model,
            String mode,
            String title,
            double spentUsd,
            boolean costKnown,
            List<ChatRequests.Message> history) {}

    /**
     * The chat files deleted while Editora runs. A turn that is stopping when its chat is deleted saves once more
     * as it ends; that save must not bring the deleted chat back. Chat ids are UUIDs, never reused.
     */
    private static final Set<Path> DELETED = ConcurrentHashMap.newKeySet();

    /** Makes a delete and a save of the same chat happen one after the other, across stores. */
    private static final Object LOCK = new Object();

    private final Path dir;
    private final ObjectMapper m = new ObjectMapper();

    ChatStore(Path dir) {
        this.dir = dir;
    }

    static boolean validId(String id) {
        return ID.matcher(id).matches();
    }

    /**
     * Writes {@code chat}, replacing its last save in one step; then trims the folder to {@link #MAX_CHATS}. A chat
     * deleted earlier ({@link #delete}) is not written again.
     */
    void save(Saved chat) throws IOException {
        if (!validId(chat.id())) {
            throw new IOException("Not a chat id: " + chat.id());
        }
        String json = m.writeValueAsString(toJson(chat));
        synchronized (LOCK) {
            Path file = dir.resolve(chat.id() + ".json");
            if (DELETED.contains(key(file))) {
                return;
            }
            ownerOnlyFolder(dir);
            Path tmp = dir.resolve(chat.id() + ".json.tmp");
            writeOwnerOnly(tmp, json);
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
            prune();
        }
    }

    /** Deletes the chat saved as {@code id}, if there is one; a later save of it is ignored. */
    void delete(String id) throws IOException {
        if (validId(id)) {
            synchronized (LOCK) {
                Path file = dir.resolve(id + ".json");
                DELETED.add(key(file));
                Files.deleteIfExists(dir.resolve(id + ".json.tmp"));
                Files.deleteIfExists(file);
            }
        }
    }

    private static Path key(Path file) {
        return file.toAbsolutePath().normalize();
    }

    /** Creates the folder readable by the user alone, or narrows one an older Editora made with default rights. */
    private static void ownerOnlyFolder(Path dir) throws IOException {
        if (!posix()) {
            Files.createDirectories(dir);
            return;
        }
        Path parent = dir.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        var rwx = PosixFilePermissions.fromString("rwx------");
        try {
            Files.createDirectory(dir, PosixFilePermissions.asFileAttribute(rwx));
        } catch (java.nio.file.FileAlreadyExistsException e) {
            try {
                if (!Files.getPosixFilePermissions(dir).equals(rwx)) {
                    Files.setPosixFilePermissions(dir, rwx);
                }
            } catch (IOException | UnsupportedOperationException ignored) {
                // the folder's own permissions stand
            }
        }
    }

    /** Writes {@code text} to a new file that is owner-only from its creation, never readable by others between. */
    private static void writeOwnerOnly(Path tmp, String text) throws IOException {
        Files.deleteIfExists(tmp); // a leftover from a crash keeps its old permissions: start anew
        if (posix()) {
            Files.createFile(tmp, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
            Files.writeString(tmp, text, StandardCharsets.UTF_8, StandardOpenOption.TRUNCATE_EXISTING);
        } else {
            Files.writeString(tmp, text, StandardCharsets.UTF_8);
        }
    }

    private static boolean posix() {
        return FileSystems.getDefault().supportedFileAttributeViews().contains("posix");
    }

    /** The chat saved as {@code id}, its history repaired; null when there is none or it cannot be read. */
    @Nullable
    Saved load(String id) {
        if (!validId(id)) {
            return null;
        }
        Path file = dir.resolve(id + ".json");
        if (!Files.isRegularFile(file)) {
            return null;
        }
        try {
            Saved s = fromJson(m.readTree(Files.readString(file, StandardCharsets.UTF_8)));
            return s == null || !s.id().equals(id) ? null : s;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private void prune() throws IOException {
        List<Path> files;
        try (Stream<Path> list = Files.list(dir)) {
            files = list.filter(p -> p.getFileName().toString().endsWith(".json"))
                    .sorted(Comparator.comparingLong(ChatStore::modified).reversed())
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

    // --- JSON ---------------------------------------------------------------------------------------------

    ObjectNode toJson(Saved s) {
        ObjectNode n = m.createObjectNode()
                .put("version", VERSION)
                .put("id", s.id())
                .put("folder", s.folder())
                .put("model", s.model())
                .put("mode", s.mode())
                .put("title", s.title())
                .put("spentUsd", s.spentUsd())
                .put("costKnown", s.costKnown());
        ArrayNode history = n.putArray("history");
        for (ChatRequests.Message msg : s.history()) {
            ObjectNode o = history.addObject().put("role", msg.role()).put("content", msg.content());
            if (msg.toolCallId() != null) {
                o.put("toolCallId", msg.toolCallId());
            }
            if (!msg.toolCalls().isEmpty()) {
                ArrayNode calls = o.putArray("toolCalls");
                for (ChatRequests.ToolCall c : msg.toolCalls()) {
                    calls.addObject().put("id", c.id()).put("name", c.name()).put("arguments", c.arguments());
                }
            }
        }
        return n;
    }

    static @Nullable Saved fromJson(JsonNode n) {
        if (n == null || !n.isObject() || n.path("version").asInt(0) > VERSION || !n.hasNonNull("id")) {
            return null;
        }
        List<ChatRequests.Message> history = new ArrayList<>();
        for (JsonNode o : n.path("history")) {
            String role = o.path("role").asText("");
            if (!Set.of("user", "assistant", "tool").contains(role)) {
                continue;
            }
            List<ChatRequests.ToolCall> calls = new ArrayList<>();
            for (JsonNode c : o.path("toolCalls")) {
                calls.add(new ChatRequests.ToolCall(
                        c.path("id").asText(""),
                        c.path("name").asText(""),
                        c.path("arguments").asText("{}")));
            }
            history.add(new ChatRequests.Message(
                    role,
                    o.path("content").asText(""),
                    List.copyOf(calls),
                    o.hasNonNull("toolCallId") ? o.get("toolCallId").asText() : null,
                    null));
        }
        return new Saved(
                n.get("id").asText(),
                n.path("folder").asText(""),
                n.path("model").asText(""),
                n.path("mode").asText("edit"),
                n.path("title").asText(""),
                n.path("spentUsd").asDouble(0),
                n.path("costKnown").asBoolean(true),
                repair(history));
    }

    /**
     * {@code history} with every tool call answered: a call with no recorded result gets {@link #INTERRUPTED}
     * right after the results that were recorded, so the provider accepts the history and the model knows. A
     * result for no call is dropped. Pure.
     */
    static List<ChatRequests.Message> repair(List<ChatRequests.Message> history) {
        List<ChatRequests.Message> out = new ArrayList<>();
        int i = 0;
        while (i < history.size()) {
            ChatRequests.Message msg = history.get(i++);
            if (msg.role().equals("tool")) {
                continue; // a result with no call before it
            }
            out.add(msg);
            if (!msg.role().equals("assistant") || msg.toolCalls().isEmpty()) {
                continue;
            }
            Set<String> open = new HashSet<>();
            List<String> order = new ArrayList<>();
            for (ChatRequests.ToolCall c : msg.toolCalls()) {
                if (open.add(c.id())) {
                    order.add(c.id());
                }
            }
            while (i < history.size() && history.get(i).role().equals("tool")) {
                ChatRequests.Message result = history.get(i++);
                if (result.toolCallId() != null && open.remove(result.toolCallId())) {
                    out.add(result);
                }
            }
            for (String id : order) {
                if (open.contains(id)) {
                    out.add(ChatRequests.Message.toolResult(id, INTERRUPTED));
                }
            }
        }
        return out;
    }
}
