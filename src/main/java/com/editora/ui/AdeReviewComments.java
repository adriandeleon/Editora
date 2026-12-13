package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.editora.config.ReviewThread;
import com.editora.review.ReviewAnchors;
import com.editora.review.ReviewKeys;
import org.jspecify.annotations.Nullable;

/**
 * Send all review comments from the ADE's Diff pane (docs/ade-side-panes.md, "Send all review comments"): every open
 * review thread on the files of the chat's folder that was not sent as it is now, in one prompt grouped by file and
 * ordered by line. A sent thread is marked sent with the {@code updatedAt} it had (not resolved): it is sent again only
 * after it changes, as the IDE's Send Review Comments to Agent does. Pure.
 */
final class AdeReviewComments {

    /** One thread to send: its file, the file's path as the prompt names it, its first line now, its fix prompt. */
    record Item(ReviewThread thread, Path file, String path, int line, String prompt) {}

    private AdeReviewComments() {}

    /** Whether {@code t} is to be sent: open, with a comment, and not sent as it is now. */
    static boolean waiting(ReviewThread t, Map<String, Long> sent) {
        return t.open()
                && !t.comments().isEmpty()
                && !Long.valueOf(t.updatedAt()).equals(sent.get(t.id()));
    }

    /**
     * The threads of the repository at {@code root} to send for a chat in {@code folder}: waiting ({@link #waiting})
     * and on a file inside the folder (the whole repository when null). By path, then by line.
     */
    static List<ReviewThread> waitingIn(
            Path root, @Nullable Path folder, List<ReviewThread> all, Map<String, Long> sent) {
        Path inside = folder == null ? null : folder.toAbsolutePath().normalize();
        List<ReviewThread> out = new ArrayList<>();
        for (ReviewThread t : all) {
            Path file = ReviewKeys.resolve(root, t.path());
            if (file == null || !waiting(t, sent)) {
                continue;
            }
            if (inside != null && !file.toAbsolutePath().normalize().startsWith(inside)) {
                continue;
            }
            out.add(t);
        }
        out.sort(Comparator.comparing(ReviewThread::path)
                .thenComparingInt(t -> t.anchor().line()));
        return out;
    }

    /** {@code t}'s item against {@code text}, its file's text now; {@code path} names the file in the prompt. */
    static Item item(Path file, String path, ReviewThread t, String text) {
        ReviewAnchors.Located at = ReviewAnchors.locate(t, text);
        return new Item(t, file, path, at.startLine() + 1, ReviewCoordinator.fixPrompt(file, t, text));
    }

    /**
     * The one prompt for {@code items}: one alone as its own fix prompt; several under a heading per file, in file
     * order and by line in each file, numbered across the whole prompt. English: read by a model.
     */
    static String prompt(List<Item> items) {
        if (items.size() == 1) {
            return items.get(0).prompt();
        }
        Map<String, List<Item>> byFile = new LinkedHashMap<>();
        items.stream()
                .sorted(Comparator.comparing(Item::path).thenComparingInt(Item::line))
                .forEach(i ->
                        byFile.computeIfAbsent(i.path(), k -> new ArrayList<>()).add(i));
        StringBuilder p = new StringBuilder("Address these ")
                .append(items.size())
                .append(" code review comments on ")
                .append(byFile.size())
                .append(byFile.size() == 1 ? " file" : " files")
                .append(", one at a time, in the order given. They are grouped by file and ordered by line.\n");
        int n = 0;
        for (Map.Entry<String, List<Item>> file : byFile.entrySet()) {
            p.append("\n# ").append(file.getKey()).append('\n');
            for (Item i : file.getValue()) {
                n++;
                p.append("\n## Line ")
                        .append(i.line())
                        .append(" (comment ")
                        .append(n)
                        .append(" of ")
                        .append(items.size())
                        .append(")\n\n")
                        .append(i.prompt().strip())
                        .append('\n');
            }
        }
        return p.toString();
    }
}
