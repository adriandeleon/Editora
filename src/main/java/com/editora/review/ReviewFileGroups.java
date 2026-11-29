package com.editora.review;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * The order a review shows its files in: source first, then tests, configuration, docs, and generated files (lock
 * files, minified and built output) last, each group in the order it came. Read from the path alone. Pure.
 */
public final class ReviewFileGroups {

    private ReviewFileGroups() {}

    /** A kind of file, in review order; {@link #key} names it in the message catalogs. */
    public enum Group {
        SOURCE("review.group.source"),
        TESTS("review.group.tests"),
        CONFIG("review.group.config"),
        DOCS("review.group.docs"),
        GENERATED("review.group.generated");

        private final String key;

        Group(String key) {
            this.key = key;
        }

        public String key() {
            return key;
        }
    }

    private static final List<String> LOCK_FILES = List.of(
            "package-lock.json",
            "npm-shrinkwrap.json",
            "yarn.lock",
            "pnpm-lock.yaml",
            "bun.lockb",
            "cargo.lock",
            "poetry.lock",
            "pipfile.lock",
            "uv.lock",
            "gemfile.lock",
            "composer.lock",
            "go.sum",
            "flake.lock",
            "pubspec.lock",
            "mix.lock",
            "gradle.lockfile");

    private static final List<String> CONFIG_NAMES = List.of(
            "pom.xml",
            "build.gradle",
            "build.gradle.kts",
            "settings.gradle",
            "settings.gradle.kts",
            "package.json",
            "tsconfig.json",
            "cargo.toml",
            "pyproject.toml",
            "setup.cfg",
            "go.mod",
            "gemfile",
            "makefile",
            "dockerfile",
            "cmakelists.txt",
            ".editorconfig",
            ".gitignore",
            ".gitattributes");

    private static final List<String> CONFIG_EXTENSIONS =
            List.of(".yml", ".yaml", ".toml", ".ini", ".cfg", ".conf", ".properties", ".env");

    /** The group of {@code path} (a repository-relative or absolute path, either separator). */
    public static Group classify(String path) {
        String p = path == null ? "" : path.replace('\\', '/').toLowerCase(Locale.ROOT);
        String name = p.substring(p.lastIndexOf('/') + 1);
        String slashed = path == null ? "" : path.replace('\\', '/');
        String original = slashed.substring(slashed.lastIndexOf('/') + 1); // FooTest, not Contest
        String dirs = "/" + p.substring(0, p.lastIndexOf('/') + 1);
        if (LOCK_FILES.contains(name)
                || name.endsWith(".min.js")
                || name.endsWith(".min.css")
                || name.endsWith(".map")
                || name.endsWith(".snap")
                || dirs.contains("/generated/")
                || dirs.contains("/dist/")
                || dirs.contains("/node_modules/")
                || dirs.contains("/vendor/")) {
            return Group.GENERATED;
        }
        if (dirs.contains("/test/")
                || dirs.contains("/tests/")
                || dirs.contains("/__tests__/")
                || dirs.contains("/spec/")
                || original.matches(".+(Test|Tests|Spec|IT)\\.[A-Za-z0-9]+")
                || name.matches(".*[._-](test|spec)\\.[a-z0-9]+")
                || name.matches("test_.*\\.py")
                || name.matches(".*_test\\.(go|py|rb|exs?|dart)")) {
            return Group.TESTS;
        }
        if (name.endsWith(".md")
                || name.endsWith(".rst")
                || name.endsWith(".adoc")
                || name.equals("license")
                || name.startsWith("changelog")
                || dirs.contains("/docs/")
                || dirs.contains("/user-docs/")) {
            return Group.DOCS;
        }
        if (CONFIG_NAMES.contains(name)
                || dirs.startsWith("/.github/")
                || dirs.contains("/.github/")
                || CONFIG_EXTENSIONS.stream().anyMatch(name::endsWith)) {
            return Group.CONFIG;
        }
        return Group.SOURCE;
    }

    /** Reviews larger than this keep the plain order: the dependency order reads every file's text. */
    static final int DEPENDENCY_MAX_FILES = 200;

    static final long DEPENDENCY_MAX_CHARS = 4L * 1024 * 1024;

    /**
     * The indices of {@code paths} in review order with each group in dependency order: a file another file of the
     * same group mentions by name (its file name without the extension, as a whole word, of 3 or more characters)
     * comes before the file that mentions it, so what is used is read before what uses it. Ties and cycles keep the
     * order the files came in. {@code texts} are the files' texts (as they are after the change). Pure.
     */
    public static List<Integer> order(List<String> paths, List<String> texts) {
        List<Integer> grouped = order(paths);
        long chars = texts.stream().mapToLong(String::length).sum();
        if (paths.size() > DEPENDENCY_MAX_FILES || chars > DEPENDENCY_MAX_CHARS || texts.size() != paths.size()) {
            return grouped;
        }
        List<Integer> out = new ArrayList<>();
        int start = 0;
        while (start < grouped.size()) {
            Group g = classify(paths.get(grouped.get(start)));
            int end = start;
            while (end < grouped.size() && classify(paths.get(grouped.get(end))) == g) {
                end++;
            }
            List<Integer> run = grouped.subList(start, end);
            out.addAll(g == Group.SOURCE || g == Group.TESTS ? dependencyOrder(run, paths, texts) : run);
            start = end;
        }
        return out;
    }

    /** Text files whose names are plain words: a file that only mentions them in prose does not use them. */
    private static final java.util.Set<String> PROSE = java.util.Set.of("", "txt", "text", "log", "csv", "tsv");

    /**
     * {@code run} (indices) with what is used first: depth first, so each file's dependencies come right before it;
     * files outside any dependency, and the files of a cycle, keep the order they came in as far as they can.
     */
    static List<Integer> dependencyOrder(List<Integer> run, List<String> paths, List<String> texts) {
        int n = run.size();
        String[] names = new String[n];
        boolean[] code = new boolean[n];
        for (int i = 0; i < n; i++) {
            String p = paths.get(run.get(i)).replace('\\', '/');
            String file = p.substring(p.lastIndexOf('/') + 1);
            int dot = file.indexOf('.');
            names[i] = dot > 0 ? file.substring(0, dot) : file;
            int last = file.lastIndexOf('.');
            code[i] = last > 0 && !PROSE.contains(file.substring(last + 1).toLowerCase(java.util.Locale.ROOT));
        }
        List<List<Integer>> uses = new ArrayList<>();
        for (int user = 0; user < n; user++) {
            List<Integer> used = new ArrayList<>();
            for (int u = 0; u < n; u++) {
                if (u != user
                        && code[u]
                        && code[user]
                        && names[u].length() >= 3
                        && mentions(texts.get(run.get(user)), names[u])) {
                    used.add(u);
                }
            }
            uses.add(used);
        }
        List<Integer> result = new ArrayList<>();
        byte[] state = new byte[n]; // 0 not yet, 1 being placed (a cycle back to it is skipped), 2 placed
        for (int i = 0; i < n; i++) {
            place(i, uses, state, run, result);
        }
        return result;
    }

    private static void place(int i, List<List<Integer>> uses, byte[] state, List<Integer> run, List<Integer> out) {
        if (state[i] != 0) {
            return;
        }
        state[i] = 1;
        for (int used : uses.get(i)) {
            place(used, uses, state, run, out);
        }
        state[i] = 2;
        out.add(run.get(i));
    }

    /** Whether {@code text} has {@code word} as a whole word (letters, digits and _ around it are not). Pure. */
    static boolean mentions(String text, String word) {
        int from = 0;
        while (true) {
            int at = text.indexOf(word, from);
            if (at < 0) {
                return false;
            }
            int after = at + word.length();
            boolean startOk = at == 0 || !isWordChar(text.charAt(at - 1));
            boolean endOk = after >= text.length() || !isWordChar(text.charAt(after));
            if (startOk && endOk) {
                return true;
            }
            from = at + 1;
        }
    }

    private static boolean isWordChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }

    /** The indices of {@code paths} in review order: by group, then as they came. */
    public static List<Integer> order(List<String> paths) {
        List<Integer> idx = new ArrayList<>();
        for (int i = 0; i < paths.size(); i++) {
            idx.add(i);
        }
        idx.sort(Comparator.comparingInt(i -> classify(paths.get(i)).ordinal())); // List.sort is stable
        return idx;
    }

    /**
     * What an agent is asked for a walkthrough of a change set: a summary, the risky spots, and an order to review
     * it in, then {@code patches} (one unified diff per file, in review order). English: read by a model.
     */
    public static String walkthroughPrompt(List<String> patches, int omitted) {
        StringBuilder p = new StringBuilder();
        p.append("Walk me through this change set before I review it. In short sections: what it does as a whole,")
                .append(" the spots most likely to be wrong (with file and line), and the order to read the files in")
                .append(" and why. Do not change any file.\n");
        for (String patch : patches) {
            p.append("\n```diff\n").append(patch.stripTrailing()).append("\n```\n");
        }
        if (omitted > 0) {
            p.append("\n(").append(omitted).append(" more file(s) left out for length.)\n");
        }
        return p.toString();
    }
}
