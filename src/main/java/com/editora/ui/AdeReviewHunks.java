package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.editora.objective.Objective;
import com.editora.objective.ReviewGroup;
import com.editora.objective.TurnRecord;
import com.editora.process.ProcessRunner;
import org.jspecify.annotations.Nullable;

/**
 * An objective's changes hunk by hunk, for its review (C7, docs/design/ade/objectives.md): each changed file's hunks
 * since the objective's base, the turns that made each ({@link AdeHunkOrigins}) and the new names it shares with others.
 * A group ({@link ReviewGroup}) shows the hunks its turns made, whole; one other groups' turns had a part in, or that
 * shares a new name with a hunk of theirs, says so: the two are to be reviewed together. Reading blocks, off the FX
 * thread; the rest is pure.
 */
final class AdeReviewHunks {

    /** Most files read; the rest are named without their hunks. */
    static final int MAX_FILES = 60;

    /** Longest text compared, in characters. */
    static final int MAX_TEXT = 1_000_000;

    /** A new name more hunks than this have says nothing of which belong together. */
    static final int MAX_SHARING = 8;

    /** What is known of a file's change. */
    enum State {
        /** Its hunks, none when the change was taken back. */
        READ,
        /** Not text. */
        BINARY,
        /** Too long, or past {@link #MAX_FILES}. */
        SKIPPED,
        /** Git could not say how it was. */
        UNKNOWN
    }

    /**
     * One hunk.
     *
     * @param id its file, place and text: the same hunk again has the same
     * @param made the hunk and its turns
     * @param names the new names it shares with other hunks, sorted
     */
    record Item(String file, String id, AdeHunkOrigins.Made made, Set<String> names) {
        Item {
            names = java.util.Collections.unmodifiableSet(new TreeSet<>(names));
        }

        /** The first line it changed, in the file now. */
        int line() {
            return made.hunk().firstLine();
        }
    }

    /** One file. {@code gone}: there is no such file now. */
    record FileChange(String file, State state, boolean gone, List<Item> items) {
        FileChange {
            items = List.copyOf(items);
        }
    }

    /** Every file read, by name. */
    record Changes(Map<String, FileChange> files) {
        static final Changes NONE = new Changes(Map.of());

        Changes {
            files = java.util.Collections.unmodifiableMap(new TreeMap<>(files));
        }

        /** The hunks of {@code file} group {@code g}'s turns made, or that no turn is known to have made. */
        List<Item> of(ReviewGroup g, String file) {
            FileChange change = files.get(file);
            return change == null || !g.files().contains(file)
                    ? List.of()
                    : change.items().stream().filter(i -> in(g, i)).toList();
        }

        /** All the hunks group {@code g} has. */
        List<Item> of(ReviewGroup g) {
            return g.files().stream().flatMap(f -> of(g, f).stream()).toList();
        }

        private static boolean in(ReviewGroup g, Item item) {
            Set<String> turns = item.made().turns();
            return turns.isEmpty() || turns.stream().anyMatch(g.made()::contains);
        }

        /** The groups of {@code all}, {@code g} aside, whose turns had a part in {@code item} too. */
        static List<ReviewGroup> alsoIn(ReviewGroup g, Item item, List<ReviewGroup> all) {
            return all.stream()
                    .filter(o -> !o.key().equals(g.key()) && o.files().contains(item.file()))
                    .filter(o -> item.made().turns().stream().anyMatch(o.made()::contains))
                    .toList();
        }

        /** The other hunks, of any file, that share a new name with {@code item}, each with the names. */
        Map<Item, Set<String>> linked(Item item) {
            Map<Item, Set<String>> out = new LinkedHashMap<>();
            if (item.names().isEmpty()) {
                return out;
            }
            for (FileChange f : files.values()) {
                for (Item other : f.items()) {
                    Set<String> both = new TreeSet<>(other.names());
                    both.retainAll(item.names());
                    if (!both.isEmpty() && !other.id().equals(item.id())) {
                        out.put(other, both);
                    }
                }
            }
            return out;
        }

        /**
         * The groups of {@code all} to be reviewed together with {@code g}: their turns had a part in one of its hunks,
         * or one of theirs, not in {@code g}, shares a new name with one of its.
         */
        List<ReviewGroup> together(ReviewGroup g, List<ReviewGroup> all) {
            Set<String> keys = new LinkedHashSet<>();
            for (Item item : of(g)) {
                alsoIn(g, item, all).forEach(o -> keys.add(o.key()));
                for (Item other : linked(item).keySet()) {
                    if (!(in(g, other) && g.files().contains(other.file()))) {
                        all.stream()
                                .filter(o ->
                                        !o.key().equals(g.key()) && o.files().contains(other.file()))
                                .filter(o -> !other.made().turns().isEmpty() && in(o, other))
                                .forEach(o -> keys.add(o.key()));
                    }
                }
            }
            return all.stream().filter(o -> keys.contains(o.key())).toList();
        }
    }

    private AdeReviewHunks() {}

    /**
     * Reads the changes of {@code files} of {@code o} since its base: {@code folder} is where its runs work, {@code
     * textOf} a file's text now (null: none). Blocking.
     */
    static Changes read(AdeWorktrees.Git git, Path folder, Objective o, List<String> files, Texts textOf) {
        String base = o.base().tree();
        if (base.isEmpty()) {
            return Changes.NONE;
        }
        List<String> read = files.subList(0, Math.min(MAX_FILES, files.size()));
        Set<String> trees = new LinkedHashSet<>(List.of(base));
        for (TurnRecord t : o.landed().turns()) {
            if (t.hasTrees() && t.files().stream().anyMatch(read::contains)) {
                trees.add(t.startTree());
                trees.add(t.endTree());
            }
        }
        Blobs blobs = new Blobs(git, folder);
        Map<String, @Nullable Map<String, String>> listed = new HashMap<>();
        for (String tree : trees) {
            listed.put(tree, blobs.list(tree, read));
        }
        Map<String, FileChange> out = new HashMap<>();
        Map<String, String> before = new HashMap<>();
        for (String file : files) {
            out.put(file, new FileChange(file, State.SKIPPED, false, List.of()));
        }
        for (String file : read) {
            out.put(file, change(o, file, base, listed, blobs, textOf.read(folder, file), before));
        }
        return new Changes(named(out, before.values()));
    }

    /** {@code file}'s text now, under {@code folder} or absolute; null when there is none. */
    @FunctionalInterface
    interface Texts {
        @Nullable
        String read(Path folder, String file);
    }

    private static FileChange change(
            Objective o,
            String file,
            String baseTree,
            Map<String, @Nullable Map<String, String>> listed,
            Blobs blobs,
            @Nullable String now,
            Map<String, String> before) {
        Map<String, String> inBase = listed.get(baseTree);
        if (inBase == null || outside(file)) { // outside the folder: in no tree of its
            return new FileChange(file, State.UNKNOWN, now == null, List.of());
        }
        String blob = inBase.get(file);
        String base = blob == null ? null : blobs.text(blob);
        if (blob != null && base == null) {
            return new FileChange(file, State.UNKNOWN, now == null, List.of());
        }
        String text = now == null ? "" : now;
        if (text.indexOf('\0') >= 0 || (base != null && base.indexOf('\0') >= 0)) {
            return new FileChange(file, State.BINARY, now == null, List.of());
        }
        if (text.length() > MAX_TEXT || (base != null && base.length() > MAX_TEXT)) {
            return new FileChange(file, State.SKIPPED, now == null, List.of());
        }
        if (base != null) {
            before.put(file, base);
        }
        List<AdeHunkOrigins.Snapshot> snapshots = snapshots(o, file, listed, blobs);
        List<AdeHunkOrigins.Made> made =
                snapshots == null ? AdeHunkOrigins.unknown(base, text) : AdeHunkOrigins.of(base, snapshots, text);
        List<Item> items = new ArrayList<>();
        for (AdeHunkOrigins.Made m : made) {
            AdeHunks.Hunk h = m.hunk();
            String id = file + ":" + h.newStart() + ":"
                    + AdeReviewed.fingerprint(String.join("", h.oldLines()) + "\0" + String.join("", h.newLines()));
            items.add(new Item(file, id, m, Set.of()));
        }
        return new FileChange(file, State.READ, now == null, items);
    }

    /** {@code file} as each turn that changed it found and left it; null when one of them cannot be told. */
    private static @Nullable List<AdeHunkOrigins.Snapshot> snapshots(
            Objective o, String file, Map<String, @Nullable Map<String, String>> listed, Blobs blobs) {
        List<AdeHunkOrigins.Snapshot> out = new ArrayList<>();
        for (TurnRecord t : o.landed().turns()) {
            if (!t.files().contains(file)) {
                continue;
            }
            Map<String, String> start = t.hasTrees() ? listed.get(t.startTree()) : null;
            Map<String, String> end = t.hasTrees() ? listed.get(t.endTree()) : null;
            if (start == null || end == null) {
                return null;
            }
            String found = start.containsKey(file) ? blobs.text(start.getOrDefault(file, "")) : "";
            String left = end.containsKey(file) ? blobs.text(end.getOrDefault(file, "")) : "";
            if (found == null || left == null || found.length() > MAX_TEXT || left.length() > MAX_TEXT) {
                return null;
            }
            out.add(new AdeHunkOrigins.Snapshot(t.startedAt(), true, t.key(), found));
            out.add(new AdeHunkOrigins.Snapshot(t.endedAt(), false, t.key(), left));
        }
        return out;
    }

    /**
     * Whether review name {@code file} is a file outside the folder: an absolute path, kept as it is. A rooted one with
     * no drive ({@code /else/Where.java}) is one on Windows too, where {@link Path#isAbsolute} says no.
     */
    static boolean outside(String file) {
        return file.startsWith("/") || file.startsWith("\\") || Path.of(file).isAbsolute();
    }

    /** Git's objects, each read once. */
    private static final class Blobs {
        private final AdeWorktrees.Git git;
        private final Path folder;
        private final Map<String, @Nullable String> texts = new HashMap<>();

        Blobs(AdeWorktrees.Git git, Path folder) {
            this.git = git;
            this.folder = folder;
        }

        /** The blobs of {@code files} (relative to the folder) in {@code tree}; null when Git has no such tree. */
        @Nullable
        Map<String, String> list(String tree, List<String> files) {
            List<String> args = new ArrayList<>(List.of("ls-tree", "-z", tree, "--"));
            files.stream().filter(f -> !outside(f)).forEach(args::add); // one Git refuses fails them all
            Map<String, String> out = new HashMap<>();
            if (args.size() == 4) {
                return out;
            }
            ProcessRunner.Result r = git.run(folder, false, args.toArray(String[]::new));
            if (!r.ok()) {
                return null;
            }
            for (String entry : r.out().split("\0")) { // <mode> <type> <id>TAB<path>
                int tab = entry.indexOf('\t');
                String[] head =
                        tab < 0 ? new String[0] : entry.substring(0, tab).split(" ");
                if (head.length == 3 && head[1].equals("blob")) {
                    out.put(entry.substring(tab + 1), head[2]);
                }
            }
            return out;
        }

        @Nullable
        String text(String blob) {
            if (!texts.containsKey(blob)) {
                ProcessRunner.Result r = git.run(folder, false, "cat-file", "blob", blob);
                texts.put(blob, r.ok() && !r.outTruncated() ? r.out() : null);
            }
            return texts.get(blob);
        }
    }

    // ---- new names ----

    private static final Pattern NAME = Pattern.compile("[\\p{L}_$][\\p{L}\\p{N}_$]{3,}");

    /** The names in {@code text}. */
    private static void names(String text, Collection<String> into) {
        Matcher m = NAME.matcher(text);
        while (m.find()) {
            into.add(m.group());
        }
    }

    /**
     * {@code files} with each hunk's new names that others share: a name the changed files did not have in the base,
     * that reads as code ({@link #codeName}) somewhere, in two to {@link #MAX_SHARING} hunks' added lines.
     */
    private static Map<String, FileChange> named(Map<String, FileChange> files, Collection<String> before) {
        Set<String> old = new HashSet<>();
        before.forEach(text -> names(text, old));
        Map<String, Set<String>> hunksOf = new HashMap<>();
        Set<String> code = new HashSet<>();
        Map<String, Set<String>> namesOf = new HashMap<>();
        for (FileChange f : files.values()) {
            for (Item item : f.items()) {
                String added = added(item.made().hunk());
                Set<String> mine = new HashSet<>();
                names(added, mine);
                mine.removeAll(old);
                namesOf.put(item.id(), mine);
                mine.forEach(
                        n -> hunksOf.computeIfAbsent(n, k -> new HashSet<>()).add(item.id()));
                mine.stream().filter(n -> codeName(n, added)).forEach(code::add);
            }
        }
        Function<Item, Set<String>> shared = item -> {
            Set<String> mine = new TreeSet<>();
            for (String n : namesOf.getOrDefault(item.id(), Set.of())) {
                int in = hunksOf.getOrDefault(n, Set.of()).size();
                if (in >= 2 && in <= MAX_SHARING && code.contains(n)) {
                    mine.add(n);
                }
            }
            return mine;
        };
        Map<String, FileChange> out = new HashMap<>();
        files.forEach((name, f) -> out.put(
                name,
                new FileChange(
                        f.file(),
                        f.state(),
                        f.gone(),
                        f.items().stream()
                                .map(i -> new Item(i.file(), i.id(), i.made(), shared.apply(i)))
                                .toList())));
        return out;
    }

    /** Whether {@code name} reads as code in {@code text}, not as a word: {@code aB}, {@code a_b}, or called. */
    private static boolean codeName(String name, String text) {
        for (int i = 1; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c == '_' || c == '$' || (Character.isUpperCase(c) && Character.isLowerCase(name.charAt(i - 1)))) {
                return true;
            }
        }
        return text.contains(name + "(");
    }

    private static String added(AdeHunks.Hunk h) {
        AdeHunkOrigins.Core core = AdeHunkOrigins.Core.of(h);
        return String.join("", h.newLines().subList(core.head(), h.newLines().size() - core.tail()));
    }
}
