package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import java.util.zip.CRC32;

import org.jspecify.annotations.Nullable;

/**
 * Where an AI Agent chat in a worktree of its own lives: a branch {@code agent/<name>} and a folder beside the
 * repository, {@code <repo>-agent-<name>}, the name made from the task's first words, or typed. Pure; unit-tested.
 */
final class AgentWorktrees {

    private AgentWorktrees() {}

    /**
     * The prefix of the IDE's worktree chats' branches, what tells one of them from the user's own branches, and the
     * default prefix of an ADE session's ({@link #prefixOf}). The ADE finds its sessions' worktrees by the branch their
     * record names, never by this prefix (docs/ade-worktrees.md, "The branch prefix").
     */
    static final String BRANCH_PREFIX = com.editora.config.Settings.ADE_BRANCH_PREFIX_DEFAULT;

    /** Most characters of a name typed, or of an agent branch's name read back: what a branch name keeps. */
    static final int NAME_CHARS = 40;

    /**
     * Most characters of a name made from the task: cut at a word's end, so a name never stops mid-word (ADE UI/UX
     * review 2026-12-11, V11).
     */
    static final int AUTO_CHARS = 32;

    /**
     * Words a name made from the task does not end on ({@code trim-the-spaces-in-the} → {@code trim-the-spaces}): the
     * short words of the Latin-script languages the UI speaks. Only the end is trimmed; such a word inside stays.
     */
    private static final Set<String> STOP_WORDS = Set.of(
            // English
            "a",
            "an",
            "the",
            "to",
            "in",
            "on",
            "of",
            "for",
            "and",
            "or",
            "with",
            "from",
            "at",
            "by",
            "into",
            "is",
            "be",
            "it",
            "its",
            "this",
            "that",
            "as",
            "my",
            "our",
            "your",
            "please",
            "pls",
            // Spanish, Portuguese, Italian
            "el",
            "la",
            "los",
            "las",
            "lo",
            "de",
            "del",
            "en",
            "y",
            "e",
            "o",
            "u",
            "con",
            "para",
            "por",
            "un",
            "una",
            "al",
            "que",
            "os",
            "do",
            "da",
            "dos",
            "das",
            "em",
            "no",
            "na",
            "um",
            "uma",
            "il",
            "di",
            "le",
            "per",
            "che",
            "gli",
            "dei",
            "della",
            // French
            "les",
            "des",
            "du",
            "et",
            "ou",
            "au",
            "aux",
            "avec",
            "dans",
            "sur",
            "une",
            // German, Dutch
            "der",
            "die",
            "den",
            "dem",
            "und",
            "oder",
            "mit",
            "von",
            "zu",
            "im",
            "ein",
            "eine",
            "auf",
            "het",
            "een",
            "van",
            "voor",
            "met",
            "op",
            "te",
            // Polish
            "i",
            "w",
            "z",
            "dla",
            "od");

    /** A worktree for {@code task}: its name, branch and folder. */
    record Place(String name, String branch, Path folder) {}

    /** {@link #name(String, LocalDate)} today. */
    static String name(@Nullable String task) {
        return name(task, LocalDate.now());
    }

    /**
     * The name a task gives a branch: its first words, lowercase, ASCII letters and digits joined by dashes
     * ({@code "Fix the parser's NPE!"} → {@code fix-the-parser-s-npe}), cut at a word's end within {@link #AUTO_CHARS},
     * without the words it would end on ({@link #STOP_WORDS}) and without the prompt's own {@code #word} markers. A
     * task with no ASCII letter or digit (Russian, Chinese, Hindi…) is named by {@code today} and a short id of its
     * text ({@code 2026-12-11-a3f0}), so two such sessions do not both get {@code chat} (ADE UI/UX review 2026-12-11,
     * W11); a blank task is {@code chat}. Pure.
     */
    static String name(@Nullable String task, LocalDate today) {
        String text = task == null ? "" : task.strip();
        StringBuilder kept = new StringBuilder();
        for (String word : text.split("\\s+")) {
            if (!word.startsWith("#")) { // the prompt's markers, as #planask, are no part of what it is about
                kept.append(word).append(' ');
            }
        }
        if (kept.toString().isBlank()) {
            return "chat";
        }
        List<String> words = words(kept.toString());
        if (words.isEmpty()) {
            return today + "-" + shortId(text);
        }
        List<String> out = new ArrayList<>();
        int length = 0;
        for (String w : words) {
            int more = (out.isEmpty() ? 0 : 1) + w.length();
            if (length + more > AUTO_CHARS) {
                if (out.isEmpty()) {
                    out.add(w.substring(0, AUTO_CHARS)); // one long word: cut, never nothing
                }
                break;
            }
            out.add(w);
            length += more;
        }
        int end = out.size();
        while (end > 1 && STOP_WORDS.contains(out.get(end - 1))) {
            end--;
        }
        return String.join("-", out.subList(0, end));
    }

    /**
     * A branch name typed in the New session dialog (or an agent branch's name read back), as a branch name: lowercase
     * ASCII letters and digits joined by dashes, cut at a word's end within {@link #NAME_CHARS}. Nothing is dropped
     * but what a branch name cannot hold: the name is the user's. A name with no ASCII letter or digit is named as
     * {@link #name(String, LocalDate)} names such a task. Pure; a name it made comes back unchanged.
     */
    static String typed(@Nullable String typed, LocalDate today) {
        String text = typed == null ? "" : typed.strip();
        List<String> words = words(text);
        if (words.isEmpty()) {
            return text.isEmpty() ? "chat" : today + "-" + shortId(text);
        }
        StringBuilder out = new StringBuilder();
        for (String w : words) {
            if (out.length() > 0 && out.length() + 1 + w.length() > NAME_CHARS) {
                break;
            }
            if (out.length() > 0) {
                out.append('-');
            }
            out.append(w.length() > NAME_CHARS ? w.substring(0, NAME_CHARS) : w);
        }
        return out.toString();
    }

    /** {@link #typed(String, LocalDate)} today. */
    static String typed(@Nullable String typed) {
        return typed(typed, LocalDate.now());
    }

    /** {@code text}'s words as a branch name has them: accents dropped, lowercase, ASCII letters and digits. */
    private static List<String> words(String text) {
        String plain = Normalizer.normalize(text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String w : plain.split("[^a-z0-9]+")) {
            if (!w.isEmpty()) {
                out.add(w);
            }
        }
        return out;
    }

    /** Four hex digits of {@code text}'s checksum: the same text, the same id, so the dialog can show it first. */
    private static String shortId(String text) {
        CRC32 crc = new CRC32();
        crc.update(text.getBytes(StandardCharsets.UTF_8));
        return String.format(Locale.ROOT, "%04x", crc.getValue() & 0xffff);
    }

    /**
     * The place for {@code task} beside the repository at {@code root}: the first of {@code name}, {@code name-2},
     * … ({@link #name(String)}) whose folder {@code taken} does not claim (a folder there, or a branch of that name).
     * Pure.
     */
    static Place place(Path root, String task, Predicate<Place> taken) {
        return placeNamed(root, name(task), taken);
    }

    /** {@link #place(Path, String, Predicate)} on a branch that starts with {@code prefix} (may be empty). Pure. */
    static Place place(Path root, String task, String prefix, Predicate<Place> taken) {
        return placeNamed(root, name(task), prefix, taken);
    }

    /**
     * The place for a branch named {@code name} (made already: {@link #name}, {@link #typed}) beside the repository at
     * {@code root}: the first of {@code name}, {@code name-2}, … that {@code taken} does not claim. Pure.
     */
    static Place placeNamed(Path root, String name, Predicate<Place> taken) {
        return placeNamed(root, name, BRANCH_PREFIX, taken);
    }

    /**
     * {@link #placeNamed(Path, String, Predicate)} on a branch {@code prefix + name}; the folder is named for
     * {@code name} alone, whatever the prefix ({@code <repo>-agent-<name>}). Pure.
     */
    static Place placeNamed(Path root, String name, String prefix, Predicate<Place> taken) {
        Path repo = root.toAbsolutePath().normalize();
        Path parent = repo.getParent() == null ? repo : repo.getParent();
        String repoName =
                repo.getFileName() == null ? "repo" : repo.getFileName().toString();
        for (int i = 1; ; i++) {
            String n = i == 1 ? name : name + "-" + i;
            Place p = new Place(n, prefix + n, parent.resolve(repoName + "-agent-" + n));
            if (!taken.test(p)) {
                return p;
            }
        }
    }

    /**
     * The prefix a new ADE session's branch gets: the setting ({@code adeBranchPrefix}) when it is a valid Git ref
     * prefix, an empty one included; else {@link #BRANCH_PREFIX}, so a hand-edited settings file never reaches git.
     */
    static String prefixOf(com.editora.config.Settings settings) {
        String prefix = settings.getAdeBranchPrefix();
        return com.editora.git.GitRefNames.prefixProblem(prefix) == null ? prefix : BRANCH_PREFIX;
    }

    /**
     * The name part of a session's {@code branch}, what its worktree's folder is named for: after {@code prefix} (the
     * one in force) when the branch starts with it, else after {@link #BRANCH_PREFIX} (one made before the prefix was
     * changed), else after its last {@code /}, else the whole branch. Pure.
     */
    static String nameOf(String branch, String prefix) {
        if (!prefix.isEmpty() && branch.startsWith(prefix) && branch.length() > prefix.length()) {
            return branch.substring(prefix.length());
        }
        if (isAgentBranch(branch)) {
            return branch.substring(BRANCH_PREFIX.length());
        }
        int slash = branch.lastIndexOf('/');
        return slash >= 0 && slash < branch.length() - 1 ? branch.substring(slash + 1) : branch;
    }

    /** Whether {@code branch} is an agent chat's ({@code agent/…}). Pure. */
    static boolean isAgentBranch(@Nullable String branch) {
        return branch != null && branch.startsWith(BRANCH_PREFIX) && branch.length() > BRANCH_PREFIX.length();
    }
}
