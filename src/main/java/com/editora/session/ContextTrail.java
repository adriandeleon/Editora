package com.editora.session;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.function.Function;

import com.editora.agent.AcpJson;
import org.jspecify.annotations.Nullable;

/**
 * What a session's transcript says of its agent's context (C11, docs/design/ade/objectives.md): the files its tools read
 * or changed, with the turns they did, the times it compacted, and how much was said since the last. What a subagent read
 * is in the subagent's context, not here. Pure.
 *
 * @param files the files, the one last touched first
 * @param compactions the times the agent compacted its context, oldest first
 * @param promptChars the characters of the prompts since the last compaction
 * @param replyChars those of the agent's replies since then
 */
public record ContextTrail(
        List<FileUse> files, List<TranscriptEvent.Compacted> compactions, long promptChars, long replyChars) {

    /** Nothing. */
    public static final ContextTrail NONE = new ContextTrail(List.of(), List.of(), 0, 0);

    /** Roughly how many characters make a token, in English and code: for estimates, said as such. */
    public static final int CHARS_PER_TOKEN = 4;

    /**
     * A file its agent's tools named.
     *
     * @param path under the session's folder, with {@code /}; as the agent gave it when it is elsewhere
     * @param inside whether it is under the session's folder
     * @param read the turns that read it
     * @param symbols the turns that asked a language server about it, through Editora
     * @param changed the turns that changed it, but for those rewound
     * @param current whether a call since the last compaction named it: else only a summary may hold it
     */
    public record FileUse(
            String path,
            boolean inside,
            SortedSet<Integer> read,
            SortedSet<Integer> symbols,
            SortedSet<Integer> changed,
            boolean current) {
        public FileUse {
            read = Collections.unmodifiableSortedSet(new TreeSet<>(read));
            symbols = Collections.unmodifiableSortedSet(new TreeSet<>(symbols));
            changed = Collections.unmodifiableSortedSet(new TreeSet<>(changed));
        }
    }

    public ContextTrail {
        files = List.copyOf(files);
        compactions = List.copyOf(compactions);
    }

    /** About how many tokens {@code chars} characters are. */
    public static long tokens(long chars) {
        return (chars + CHARS_PER_TOKEN - 1) / CHARS_PER_TOKEN;
    }

    /** What {@code entries}, a transcript's, say of a session that works in {@code folder} (null: not known). */
    public static ContextTrail of(List<TranscriptEvent> entries, @Nullable Path folder) {
        return of(entries, folder, null);
    }

    /**
     * {@link #of(List, Path)}, with {@code real} the folder's real path (null: not known or the same). An agent names
     * files from its working folder, which its system gives by the real path: under a linked folder (macOS:
     * {@code /var} is {@code /private/var}) a file it read there is still under the session's folder.
     */
    public static ContextTrail of(List<TranscriptEvent> entries, @Nullable Path folder, @Nullable Path real) {
        Path given = folder == null ? null : folder.toAbsolutePath().normalize();
        Path other =
                real == null || given == null ? null : real.toAbsolutePath().normalize();
        Roots root = given == null ? null : new Roots(given, given.equals(other) ? null : other);
        Map<String, Seen> seen = new LinkedHashMap<>();
        List<TranscriptEvent.Compacted> compactions = new ArrayList<>();
        long prompts = 0;
        long replies = 0;
        int turn = 0;
        int at = 0;
        int compactedAt = -1;
        for (TranscriptEvent event : entries) {
            at++;
            switch (event) {
                case TranscriptEvent.UserPrompt p -> {
                    turn = p.turn();
                    prompts += p.text().length();
                }
                case TranscriptEvent.AgentText t -> replies += t.text().length();
                case TranscriptEvent.Compacted c -> {
                    compactions.add(c);
                    compactedAt = at;
                    prompts = 0;
                    replies = 0;
                }
                case TranscriptEvent.Rewound r ->
                    seen.values().forEach(s -> s.changed.removeIf(t -> t >= r.fromTurn() && t <= r.toTurn()));
                case TranscriptEvent.ToolCall c -> call(c.call(), turn, at, root, seen);
                default -> {}
            }
        }
        int last = compactedAt;
        List<FileUse> files = seen.values().stream()
                .filter(s -> !s.read.isEmpty() || !s.symbols.isEmpty() || !s.changed.isEmpty())
                .sorted(Comparator.comparingInt((Seen s) -> s.at).reversed())
                .map(s -> new FileUse(s.path, s.inside, s.read, s.symbols, s.changed, s.at > last))
                .toList();
        return new ContextTrail(files, compactions, prompts, replies);
    }

    private static final class Seen {
        final String path;
        final boolean inside;
        final TreeSet<Integer> read = new TreeSet<>();
        final TreeSet<Integer> symbols = new TreeSet<>();
        final TreeSet<Integer> changed = new TreeSet<>();
        int at;

        Seen(String path, boolean inside) {
            this.path = path;
            this.inside = inside;
        }
    }

    /** The session's folder as given, and its real path when that is spelled otherwise. */
    private record Roots(Path given, @Nullable Path real) {}

    private static void call(AcpJson.ToolCall c, int turn, int at, @Nullable Roots root, Map<String, Seen> seen) {
        if ("failed".equals(c.status())) {
            return; // it gave or changed nothing
        }
        String title = c.title() == null ? "" : c.title();
        Function<Seen, TreeSet<Integer>> how = switch (c.kind() == null ? "" : c.kind()) {
            case "read" -> s -> s.read;
            case "edit", "delete", "move" -> s -> s.changed;
            default ->
                title.contains("read_buffer")
                        ? s -> s.read
                        : title.contains("document_symbols") || title.contains("lsp_") ? s -> s.symbols : null;
        };
        if (how == null) {
            return; // a search, a command: which files it showed is not said
        }
        for (AcpJson.Location location : c.locations()) {
            Seen named = named(location.path(), root, seen);
            if (named != null) {
                how.apply(named).add(turn);
                named.at = at;
            }
        }
        for (com.editora.agent.DiffPreview diff : c.diffs()) {
            Seen named = named(diff.path(), root, seen);
            if (named != null) {
                named.changed.add(turn);
                named.at = at;
            }
        }
    }

    private static @Nullable Seen named(@Nullable String given, @Nullable Roots roots, Map<String, Seen> seen) {
        if (given == null || given.isBlank()) {
            return null;
        }
        String path = given;
        boolean inside = false;
        try {
            if (roots != null) {
                Path root = roots.given();
                Path file = root.resolve(given).normalize();
                Path real = roots.real();
                if (real != null && !file.startsWith(root) && file.startsWith(real)) {
                    root = real; // named by the folder's real path
                }
                if (file.equals(root)) {
                    return null; // the folder itself
                }
                inside = file.startsWith(root);
                path = (inside ? root.relativize(file) : file).toString();
            }
        } catch (InvalidPathException e) {
            return null;
        }
        String name = path.replace('\\', '/');
        boolean in = inside;
        return seen.computeIfAbsent(name, n -> new Seen(n, in));
    }
}
