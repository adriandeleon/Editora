package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.BooleanSupplier;

import com.editora.perf.BlockingSites;
import com.editora.search.FileResult;
import com.editora.search.FuzzyMatch;
import com.editora.search.GitignoreFilter;
import com.editora.search.LineMatch;
import com.editora.search.ProjectWalk;
import com.editora.search.SearchService;

/**
 * The shown session's folder in the ADE's Jump To… (T5 of docs/ade-ide-tools.md): its files whose names match the
 * query, found by the pruned walk the Files pane's filter uses ({@link ProjectWalk}, ignored folders left out), and
 * the lines of its code that hold the words, from a {@link SearchService} outcome. The walk runs off the FX thread and
 * stops when its thread is interrupted (the next character); the rest is pure.
 */
final class AdeJumpFolder {

    private AdeJumpFolder() {}

    /** The name the walk of the folder is heard by, off the FX thread (PERF-01, Pauta 6.2.0). */
    static final String FILES_SITE = "AdeJump.files";

    /** The name the search of the folder's code is heard by, off the FX thread. */
    static final String CODE_SITE = "AdeJump.code";

    /**
     * Most matching files the walk takes before the best are picked. It is more than the Files pane filter's 500
     * ({@link AdeFilesPane#MAX_MATCHES}): that pane lists every file it takes, but Jump lists only the best
     * {@link #MAX_FILES}, so a short query must not stop the walk before the best names are reached.
     */
    static final int MAX_WALKED = 2000;

    /** Most files listed: the best of those walked. */
    static final int MAX_FILES = 50;

    /** Most lines listed from one file. */
    static final int PER_FILE = 3;

    /** Most lines of code listed in all. */
    static final int MAX_LINES = 60;

    /** Deepest folder the walk enters, as the Files pane's filter. */
    static final int MAX_DEPTH = 64;

    /** Characters of a line of code shown before the words found, and after them. */
    static final int BEFORE = 40;

    static final int AFTER = 90;

    /** A file whose name matches: where it is, its path in the folder ('/'-separated) and its score. */
    record FileHit(Path file, String rel, int score) {

        /** The file's name: the last part of {@link #rel}. */
        String name() {
            int cut = rel.lastIndexOf('/');
            return cut < 0 ? rel : rel.substring(cut + 1);
        }

        /** The folder it is in, relative to the session's folder, or "" at its top. */
        String folder() {
            int cut = rel.lastIndexOf('/');
            return cut < 0 ? "" : rel.substring(0, cut);
        }
    }

    /**
     * A line of code that holds the words: the file and its path in the folder, the 1-based line and column of the
     * words and their length, and the line as one row shows it, the words at {@code [markFrom, markTo)}.
     */
    record CodeHit(Path file, String rel, int line, int column, int length, String snippet, int markFrom, int markTo) {

        /** What the row's title says: the file's name and the line, "AdeJump.java:42". */
        String title() {
            int cut = rel.lastIndexOf('/');
            return (cut < 0 ? rel : rel.substring(cut + 1)) + ":" + line;
        }

        /** The folder it is in, relative to the session's folder, or "" at its top. */
        String folder() {
            int cut = rel.lastIndexOf('/');
            return cut < 0 ? "" : rel.substring(0, cut);
        }
    }

    /**
     * The files of {@code folder} whose names match {@code query}, best first, at most {@link #MAX_FILES}: the walk
     * takes up to {@link #MAX_WALKED} that match, gitignored folders and dot-folders left out, and stops early when
     * {@code cancelled} says so. Off the FX thread.
     */
    static List<FileHit> files(Path folder, String query, BooleanSupplier cancelled) {
        BlockingSites.enter(FILES_SITE);
        String q = query.strip();
        if (q.isEmpty()) {
            return List.of();
        }
        List<FileHit> found = new ArrayList<>();
        ProjectWalk.walk(
                folder,
                new ProjectWalk.Options(MAX_DEPTH, MAX_WALKED, GitignoreFilter.load(folder), cancelled),
                (file, rel, attrs) -> {
                    int score = fileScore(rel, q);
                    if (score == FuzzyMatch.NO_SCORE) {
                        return ProjectWalk.Verdict.SKIP;
                    }
                    found.add(new FileHit(file, rel, score));
                    return ProjectWalk.Verdict.ACCEPT;
                });
        if (cancelled.getAsBoolean()) {
            return List.of();
        }
        return best(found, MAX_FILES);
    }

    /**
     * How well a file at {@code rel} matches {@code query}: the IDE's Go to File score ({@link FuzzyMatch#scoreOfPath})
     * when its name matches the query fuzzily or its path holds the query as typed; else {@link FuzzyMatch#NO_SCORE}.
     * A fuzzy match through the folders alone is left out, so a short query does not fill the walk's cap with every
     * file under a folder whose name has its letters. Pure.
     */
    static int fileScore(String rel, String query) {
        int cut = rel.lastIndexOf('/');
        String name = cut < 0 ? rel : rel.substring(cut + 1);
        boolean byName = FuzzyMatch.scoreOf(name, query) != FuzzyMatch.NO_SCORE;
        if (!byName && PaletteJump.indexOfIgnoreCase(rel, query) < 0) {
            return FuzzyMatch.NO_SCORE;
        }
        int score = FuzzyMatch.scoreOfPath(rel, query);
        return score == FuzzyMatch.NO_SCORE ? 0 : score; // a path that holds the query whole, past the fuzzy terms
    }

    /**
     * {@code hits} best first, at most {@code most}: by score, then the shorter name (the tighter match: "shelf" puts
     * {@code shelf.txt} before {@code shelfish.txt}, which scores the same), then the shorter path, then the path. Pure.
     */
    static List<FileHit> best(List<FileHit> hits, int most) {
        List<FileHit> sorted = new ArrayList<>(hits);
        sorted.sort(Comparator.comparingInt(FileHit::score)
                .reversed()
                .thenComparingInt(h -> h.name().length())
                .thenComparingInt(h -> h.rel().length())
                .thenComparing(FileHit::rel));
        return sorted.size() > most ? List.copyOf(sorted.subList(0, most)) : sorted;
    }

    /**
     * The lines of {@code outcome} as rows show them, in the order found: at most {@link #PER_FILE} from one file and
     * {@link #MAX_LINES} in all, each file's path given relative to {@code folder}. Pure.
     */
    static List<CodeHit> lines(Path folder, SearchService.Outcome outcome) {
        List<CodeHit> out = new ArrayList<>();
        for (FileResult fr : outcome.files()) {
            String rel = relative(folder, fr.file());
            int taken = 0;
            for (LineMatch m : fr.matches()) {
                if (out.size() >= MAX_LINES) {
                    return out;
                }
                if (taken++ >= PER_FILE) {
                    break;
                }
                out.add(hit(fr.file(), rel, m));
            }
        }
        return out;
    }

    /** One match as a row shows it: the line on one line, cut around the words, its leading space dropped. Pure. */
    static CodeHit hit(Path file, String rel, LineMatch m) {
        String text = m.lineText();
        int at = Math.max(0, Math.min(m.col() - 1, text.length()));
        int length = Math.max(0, Math.min(m.length(), text.length() - at));
        int from = Math.max(0, at - BEFORE);
        int to = Math.min(text.length(), at + length + AFTER);
        String before = AdeTranscriptSearch.oneLine(text.substring(from, at)).stripLeading();
        if (from > 0) {
            before = "…" + before;
        }
        String words = AdeTranscriptSearch.oneLine(text.substring(at, at + length));
        String after =
                AdeTranscriptSearch.oneLine(text.substring(at + length, to)).stripTrailing()
                        + (to < text.length() ? "…" : "");
        return new CodeHit(
                file,
                rel,
                m.line(),
                at + 1,
                length,
                before + words + after,
                before.length(),
                before.length() + words.length());
    }

    /** {@code file}'s path in {@code folder}, '/'-separated; its whole path when it is not under it. Pure. */
    static String relative(Path folder, Path file) {
        try {
            Path rel = folder.relativize(file);
            if (!rel.toString().startsWith("..")) {
                return rel.toString().replace('\\', '/');
            }
        } catch (IllegalArgumentException e) {
            // another root or filesystem: the whole path
        }
        return file.toString();
    }
}
