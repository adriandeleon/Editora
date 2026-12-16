package com.editora.review;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.editora.config.ReviewThread;
import com.editora.config.TextAnchor;
import com.editora.git.GitChanges;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;

/**
 * AI review before the pull request (docs/ade-side-panes.md, "AI review"; round-2 UX comparison item 9): the prompt a
 * reviewing agent is given over a session's changes, the findings block its answer ends with, and where each finding
 * lands as a review thread. Pure: the ADE runs the agent ({@code AdeAiReview}) and stores the threads.
 *
 * <p>The reviewer answers in prose and ends with one fenced block, {@code ```editora-review}, holding a JSON array of
 * findings ({@link #parse}): its path (relative to the folder reviewed), its first and last line in the file as it is
 * now, a severity, a category, a Markdown body and an optional replacement for the lines. {@link #place} anchors each
 * on its lines and leaves out what a review thread already says there: an agent's finding still open, or one the user
 * dismissed (dismissed stays dismissed, as {@code add_review_comment} refuses it).
 */
public final class AiReview {

    /** The info string of the answer's findings block. */
    public static final String FENCE = "editora-review";

    /** The most findings one review stores; the prompt asks for no more. */
    public static final int MAX_FINDINGS = 30;

    /** The most characters of diff the prompt carries; the files after are named, to be read. */
    public static final int MAX_DIFF_CHARS = 150_000;

    /** The most characters of a known finding's body the prompt repeats. */
    static final int KNOWN_BODY_CHARS = 160;

    private static final ObjectMapper JSON = new ObjectMapper();

    /** A fenced findings block: its fence (three or more backticks) and its text, up to the same fence. */
    private static final Pattern BLOCK =
            Pattern.compile("(`{3,})[ \\t]*" + FENCE + "[ \\t]*\\r?\\n(.*?)\\r?\\n?\\1", Pattern.DOTALL);

    /** A plain {@code ```json} block: read when the answer has no findings block of its own. */
    private static final Pattern JSON_BLOCK =
            Pattern.compile("(`{3,})[ \\t]*json[ \\t]*\\r?\\n(.*?)\\r?\\n?\\1", Pattern.DOTALL);

    private AiReview() {}

    /**
     * One finding as the reviewer wrote it: {@code path} relative to the folder reviewed (forward slashes), its lines
     * (1-based, {@code endLine} at least {@code startLine}), how much it matters, what kind it is (null: unsaid), its
     * Markdown body, and the replacement text for its lines (null: none).
     */
    public record Finding(
            String path,
            int startLine,
            int endLine,
            ReviewThread.Severity severity,
            @Nullable String category,
            String body,
            @Nullable String suggestion) {}

    /**
     * What an answer held: its findings (at most {@link #MAX_FINDINGS}), whether it had a findings block at all
     * ({@code found}: an answer without one is a failed review, not a clean one), and how many entries were left out
     * as unreadable (no path, no line, no body).
     */
    public record Parsed(List<Finding> findings, boolean found, int skipped) {
        public Parsed {
            findings = List.copyOf(findings);
        }
    }

    /** A finding placed on its lines: the path the store keys it by (relative to the repository) and its anchor. */
    public record Placed(Finding finding, String repoPath, TextAnchor anchor) {}

    /**
     * Where an answer's findings go: the ones to store, how many repeat a finding the store has ({@code duplicates})
     * and how many name no file that could be read in the folder ({@code unplaced}).
     */
    public record Plan(List<Placed> add, int duplicates, int unplaced) {
        public Plan {
            add = List.copyOf(add);
        }
    }

    // --- the prompt --------------------------------------------------------------------------------------------

    /**
     * The reviewer's prompt over {@code changes}, read in {@code folder} (an absolute path as the agent's tools name
     * it); {@code scope} says what is reviewed, in English ("branch feature/x against main"). {@code known} are the
     * repository's review threads and {@code folderPrefix} the folder's path inside the repository ("" at its root):
     * the agents' findings in the folder that are open or dismissed are listed, not to be raised again. English: read
     * by a model.
     */
    public static String prompt(
            String scope, String folder, GitChanges.Result changes, List<ReviewThread> known, String folderPrefix) {
        StringBuilder p = new StringBuilder();
        p.append("Review the changes below before they go into a pull request, as a careful senior reviewer.\n\n")
                .append("This is a read-only review: do not change, create or delete any file, and run no command")
                .append(" that writes. Read any file in ")
                .append(folder)
                .append(" that you need for context.\n\n")
                .append("What is reviewed: ")
                .append(scope)
                .append(". Paths are relative to ")
                .append(folder)
                .append(". In the diff, each line that is in the file as it is now starts with its line number")
                .append(" there.\n\n")
                .append("Report only what is worth a reviewer's comment: bugs, missed edge cases, security")
                .append(" problems, data loss, races, leaks, broken error handling, performance regressions, risky")
                .append(" logic without a test, and code that contradicts its own documentation. Leave out style and")
                .append(" formatting unless it hides a bug. At most ")
                .append(MAX_FINDINGS)
                .append(" findings, the most severe first. One finding per place: two problems on the same lines")
                .append(" go in one finding.\n");
        List<String> open = new ArrayList<>();
        List<String> dismissed = new ArrayList<>();
        for (ReviewThread t : known) {
            String path = folderPath(t.path(), folderPrefix);
            if (t.severity() == null || t.comments().isEmpty() || path == null) {
                continue;
            }
            String line = "- " + path + ":" + (t.anchor().line() + 1) + " (" + word(t.severity()) + ") "
                    + oneLine(t.comments().get(0).body(), KNOWN_BODY_CHARS);
            if (t.state() == ReviewThread.State.OPEN) {
                open.add(line);
            } else if (t.state() == ReviewThread.State.DISMISSED) {
                String why = t.stateNote() == null || t.stateNote().isBlank()
                        ? ""
                        : " Dismissed: " + oneLine(t.stateNote(), KNOWN_BODY_CHARS);
                dismissed.add(line + why);
            }
        }
        if (!open.isEmpty()) {
            p.append("\nThese findings are already raised and still open: do not raise them again.\n");
            open.forEach(l -> p.append(l).append('\n'));
        }
        if (!dismissed.isEmpty()) {
            p.append("\nThe user dismissed these findings: do not raise them again.\n");
            dismissed.forEach(l -> p.append(l).append('\n'));
        }
        p.append("\nEnd your answer with exactly one block in this form, and nothing after it:\n\n")
                .append("```")
                .append(FENCE)
                .append('\n')
                .append(
                        "[{\"path\": \"src/Example.java\", \"line\": 42, \"end_line\": 44, \"severity\": \"important\",")
                .append(" \"category\": \"correctness\", \"body\": \"What is wrong and why, in Markdown.\",")
                .append(" \"suggestion\": \"the replacement text for lines 42 to 44\"}]\n")
                .append("```\n\n")
                .append("line and end_line are 1-based lines of the file as it is now; leave end_line out for one")
                .append(" line. severity is blocker, important, minor or nit. Give a suggestion only when you can")
                .append(" write the exact replacement lines. Write [] when nothing is worth raising.\n\n");
        p.append(diff(changes));
        return p.toString();
    }

    /**
     * {@code changes} as the prompt shows them: a heading per file with its status, then its lines, each kept or
     * added line led by its number in the file now. Past {@link #MAX_DIFF_CHARS} a file is named only, to be read.
     */
    static String diff(GitChanges.Result changes) {
        StringBuilder all = new StringBuilder();
        List<String> left = new ArrayList<>();
        for (GitChanges.FileDiff f : changes.files()) {
            StringBuilder one = new StringBuilder();
            one.append("### ").append(f.path()).append(" (").append(status(f)).append(")\n");
            if (!f.binary()) {
                StringBuilder lines = new StringBuilder();
                for (GitChanges.Line l : f.lines()) {
                    switch (l.kind()) {
                        case HUNK -> lines.append(l.text()).append('\n');
                        case CONTEXT ->
                            lines.append(number(l.newLine()))
                                    .append("   ")
                                    .append(l.text())
                                    .append('\n');
                        case ADDED ->
                            lines.append(number(l.newLine()))
                                    .append(" + ")
                                    .append(l.text())
                                    .append('\n');
                        case REMOVED ->
                            lines.append(number(0))
                                    .append(" - ")
                                    .append(l.text())
                                    .append('\n');
                        case NOTE -> lines.append("\\ ").append(l.text()).append('\n');
                    }
                }
                if (f.truncated()) {
                    lines.append("(the rest of this file's diff is left out: read the file)\n");
                }
                one.append(AgentPromptBlocks.fence("diff", lines.toString()));
            }
            if (all.length() + one.length() > MAX_DIFF_CHARS) {
                left.add(f.path());
            } else {
                all.append(one).append('\n');
            }
        }
        StringBuilder p = new StringBuilder("The changes (")
                .append(changes.files().size())
                .append(changes.files().size() == 1 ? " file" : " files")
                .append("):\n\n")
                .append(all);
        if (!left.isEmpty()) {
            p.append("The diff was too long to show whole. These changed files are not shown: read them.\n");
            left.forEach(path -> p.append("- ").append(path).append('\n'));
        }
        if (changes.truncated()) {
            p.append("Git listed more changed files than are shown here.\n");
        }
        return p.toString();
    }

    private static String status(GitChanges.FileDiff f) {
        if (f.binary()) {
            return "binary";
        }
        return switch (f.status()) {
            case 'A' -> "added";
            case 'D' -> "deleted";
            case 'U' -> "new, untracked";
            case 'R' -> "renamed";
            default -> "modified";
        };
    }

    /** A line number in a gutter five wide; blank for 0 (a removed line). */
    private static String number(int line) {
        String n = line > 0 ? Integer.toString(line) : "";
        return " ".repeat(Math.max(0, 5 - n.length())) + n;
    }

    private static String word(ReviewThread.Severity s) {
        return s.name().toLowerCase(Locale.ROOT);
    }

    /** {@code text} on one line, cut to {@code max} characters with an ellipsis. */
    private static String oneLine(String text, int max) {
        String flat = text.strip().replaceAll("\\s+", " ");
        return flat.length() <= max ? flat : flat.substring(0, max - 1) + "…";
    }

    // --- the answer --------------------------------------------------------------------------------------------

    /**
     * The findings of {@code reply}: its last {@code ```editora-review} block (an echo of the prompt's example comes
     * before the answer's own), else its last {@code ```json} block. The block is a JSON array of findings, or an
     * object with a {@code findings} array. Lenient about names ({@code file} for {@code path}, {@code start_line}
     * for {@code line}, {@code message} for {@code body}) and severities ({@code high} is important).
     */
    public static Parsed parse(String reply) {
        String block = lastBlock(BLOCK, reply);
        if (block == null) {
            block = lastBlock(JSON_BLOCK, reply);
        }
        if (block == null) {
            return new Parsed(List.of(), false, 0);
        }
        JsonNode root;
        try {
            root = JSON.readTree(block.strip().isEmpty() ? "[]" : block);
        } catch (JsonProcessingException e) {
            return new Parsed(List.of(), false, 0);
        }
        JsonNode items = root != null && root.isObject() ? root.path("findings") : root;
        if (items == null || !items.isArray()) {
            return new Parsed(List.of(), false, 0);
        }
        List<Finding> out = new ArrayList<>();
        int skipped = 0;
        for (JsonNode item : items) {
            Finding f = finding(item);
            if (f == null) {
                skipped++;
            } else if (out.size() < MAX_FINDINGS) {
                out.add(f);
            }
        }
        return new Parsed(out, true, skipped);
    }

    private static @Nullable String lastBlock(Pattern pattern, String text) {
        Matcher m = pattern.matcher(text);
        String last = null;
        while (m.find()) {
            last = m.group(2);
        }
        return last;
    }

    private static @Nullable Finding finding(JsonNode item) {
        if (!item.isObject()) {
            return null;
        }
        String path = text(item, "path", "file", "filename");
        String body = text(item, "body", "message", "comment", "description");
        int start = number(item, "line", "start_line", "startLine", "start");
        if (path == null || path.isBlank() || body == null || body.isBlank() || start < 1) {
            return null;
        }
        int end = number(item, "end_line", "endLine", "end");
        String suggestion = text(item, "suggestion", "replacement");
        String category = text(item, "category", "kind", "type");
        return new Finding(
                path.strip().replace('\\', '/'),
                start,
                Math.max(start, end),
                severity(text(item, "severity", "level", "priority")),
                category == null || category.isBlank() ? null : oneLine(category, 40),
                body.strip(),
                suggestion == null || suggestion.isEmpty() ? null : stripFinalNewline(suggestion));
    }

    private static @Nullable String text(JsonNode item, String... names) {
        for (String name : names) {
            JsonNode v = item.get(name);
            if (v != null && v.isValueNode() && !v.isNull()) {
                return v.asText();
            }
        }
        return null;
    }

    private static int number(JsonNode item, String... names) {
        for (String name : names) {
            JsonNode v = item.get(name);
            if (v != null && v.isNumber()) {
                return v.asInt();
            }
            if (v != null && v.isTextual() && v.asText().strip().matches("\\d{1,9}")) {
                return Integer.parseInt(v.asText().strip());
            }
        }
        return 0;
    }

    /** A severity word as a severity: unknown or unsaid is minor. */
    static ReviewThread.Severity severity(@Nullable String word) {
        String w = word == null ? "" : word.strip().toLowerCase(Locale.ROOT);
        return switch (w) {
            case "blocker", "critical", "blocking" -> ReviewThread.Severity.BLOCKER;
            case "important", "major", "high", "error" -> ReviewThread.Severity.IMPORTANT;
            case "nit", "nitpick", "low", "info", "style", "trivial" -> ReviewThread.Severity.NIT;
            default -> ReviewThread.Severity.MINOR;
        };
    }

    private static String stripFinalNewline(String s) {
        String out = s.replace("\r\n", "\n");
        return out.endsWith("\n") ? out.substring(0, out.length() - 1) : out;
    }

    // --- placing -----------------------------------------------------------------------------------------------

    /**
     * A finding's path as a path relative to the folder reviewed, or null when it leaves the folder: {@code raw} as
     * the reviewer wrote it, relative ({@code ./} allowed) or absolute under {@code folder} (forward slashes).
     */
    public static @Nullable String relative(String raw, String folder) {
        String p = raw.strip().replace('\\', '/');
        String base = folder.replace('\\', '/');
        base = base.endsWith("/") ? base : base + "/";
        if (p.startsWith(base)) {
            p = p.substring(base.length());
        } else if (p.startsWith("/") || p.matches("^[A-Za-z]:/.*")) {
            return null;
        }
        while (p.startsWith("./")) {
            p = p.substring(2);
        }
        if (p.isEmpty()) {
            return null;
        }
        for (String part : p.split("/")) {
            if (part.equals("..")) {
                return null;
            }
        }
        return p;
    }

    /**
     * Where {@code findings} go. {@code texts} holds each finding's file text now, by its path relative to the folder
     * ({@link #relative}; a missing entry: the file could not be read); {@code folderPrefix} is the folder's path in the
     * repository. A finding is anchored on its lines (clamped to the file); it is left out when an agent's finding on
     * the same file and the same lines' text is open or was dismissed in {@code existing}, or is already among those
     * placed before it.
     */
    public static Plan place(
            List<Finding> findings, Map<String, String> texts, String folderPrefix, List<ReviewThread> existing) {
        Map<String, List<String>> taken = new HashMap<>();
        for (ReviewThread t : existing) {
            if (t.severity() != null
                    && (t.state() == ReviewThread.State.OPEN || t.state() == ReviewThread.State.DISMISSED)) {
                taken.computeIfAbsent(t.path(), k -> new ArrayList<>())
                        .add(t.anchor().selectedText());
            }
        }
        List<Placed> add = new ArrayList<>();
        int duplicates = 0;
        int unplaced = 0;
        for (Finding f : findings) {
            String text = texts.get(f.path());
            if (text == null) {
                unplaced++;
                continue;
            }
            String repoPath = folderPrefix.isEmpty() ? f.path() : folderPrefix + "/" + f.path();
            TextAnchor anchor = ReviewAnchors.capture(text, f.startLine() - 1, f.endLine() - 1);
            List<String> there = taken.computeIfAbsent(repoPath, k -> new ArrayList<>());
            if (there.contains(anchor.selectedText())) {
                duplicates++;
                continue;
            }
            there.add(anchor.selectedText());
            add.add(new Placed(f, repoPath, anchor));
        }
        return new Plan(add, duplicates, unplaced);
    }

    /** How many of {@code threads} are an agent's findings still open: what Open PR warns of before it opens. */
    public static int openFindings(List<ReviewThread> threads) {
        int n = 0;
        for (ReviewThread t : threads) {
            if (t.severity() != null && t.state() == ReviewThread.State.OPEN) {
                n++;
            }
        }
        return n;
    }

    /** {@code repoPath} as a path relative to the folder at {@code folderPrefix} in the repository, or null outside. */
    static @Nullable String folderPath(String repoPath, String folderPrefix) {
        if (folderPrefix.isEmpty()) {
            return repoPath;
        }
        String prefix = folderPrefix + "/";
        return repoPath.startsWith(prefix) ? repoPath.substring(prefix.length()) : null;
    }
}
