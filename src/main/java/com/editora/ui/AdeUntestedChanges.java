package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.ToLongFunction;

import javafx.application.Platform;

import com.editora.coverage.CoverageFiles;
import com.editora.coverage.CoverageReport;
import com.editora.coverage.FileCoverage;
import com.editora.coverage.LineHit;
import com.editora.git.GitChanges;
import com.editora.git.GitService;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Untested changes (T2 of docs/ade-ide-tools.md): the lines a session's change added that the folder's coverage report
 * has no hits for, file by file, so the Run pane, the Diff pane's gutter, the Run rail badge and the agent's {@code
 * coverage_of_changes} can say which of them no test ran. The change is read from Git as Left behind reads it ({@link
 * AdeLeftBehind#baseOf}: a worktree session's branch against where it left its base, else what is uncommitted), so it
 * survives a restart; only the files it touched are looked up in the report. A report older than a file's last change
 * is marked stale for that file, never hidden. Reports are only read, never made (D2): with none, {@link Hint} says
 * where one would come from. Pure, but for {@link #coverage}, {@link #hint(Path)} and {@link #await}, which read the
 * disk and so never run on the FX thread.
 */
final class AdeUntestedChanges {

    private AdeUntestedChanges() {}

    /** The thread a reading runs on. */
    static final String SITE = "AdeUntestedChanges.read";

    /** The most files a reading lists: a change of more has bigger problems than this list. */
    static final int MAX_FILES = 200;

    /** The most characters of a line's text kept. */
    static final int MAX_TEXT = 160;

    /** A changed line no test ran: its 1-based number in the file now, and its text, stripped and cut. */
    record Miss(int line, String text) {}

    /**
     * One changed file: its lines no test ran ({@code misses}, in line order), whether the report is older than the
     * file's last change ({@code stale}), and whether the report speaks of the file at all ({@code inReport}: a source
     * file of the report's languages that it never mentions has no misses listed, only that).
     */
    record FileLines(Path file, List<Miss> misses, boolean stale, boolean inReport) {
        FileLines {
            misses = List.copyOf(misses);
        }

        /** The numbers of its lines no test ran. */
        List<Integer> lines() {
            return misses.stream().map(Miss::line).toList();
        }
    }

    /** The tools a {@link Hint} can name. */
    enum Tool {
        MAVEN,
        GRADLE,
        NODE,
        PYTHON,
        GO,
        OTHER
    }

    /** Where a report would come from, for a folder with none: the tool, the place it writes it, the command. */
    record Hint(Tool tool, String place, String command) {}

    /**
     * A reading of {@code folder}: its changed files with lines no test ran or that the report does not know, in path
     * order; the reports read; when the newest was written; with no report, where one would come from; and whether the
     * change added any line at all ({@code changed}).
     */
    record Result(
            Path folder,
            List<FileLines> files,
            List<Path> reports,
            @Nullable Instant written,
            @Nullable Hint hint,
            boolean changed) {
        Result {
            files = List.copyOf(files);
            reports = List.copyOf(reports);
        }

        /** A folder with no change to speak of. */
        static Result none(Path folder) {
            return new Result(folder, List.of(), List.of(), null, null, false);
        }

        boolean hasReport() {
            return !reports.isEmpty();
        }

        /** How many changed lines no test ran, in every file the report knows. */
        int untested() {
            int n = 0;
            for (FileLines f : files) {
                n += f.misses().size();
            }
            return n;
        }

        /** How many files hold a line no test ran. */
        int untestedFiles() {
            int n = 0;
            for (FileLines f : files) {
                if (!f.misses().isEmpty()) {
                    n++;
                }
            }
            return n;
        }

        /** The lines no test ran, by file (normalized absolute): what the Diff pane's gutter marks. */
        Map<Path, Set<Integer>> byFile() {
            Map<Path, Set<Integer>> out = new LinkedHashMap<>();
            for (FileLines f : files) {
                if (!f.misses().isEmpty()) {
                    out.put(f.file(), Set.copyOf(f.lines()));
                }
            }
            return out;
        }
    }

    /**
     * A folder's coverage as read: the reports found ({@link CoverageFiles#find}), the report they make together, and
     * the file extensions it speaks of (lower case, without the dot).
     */
    record Coverage(List<CoverageFiles.Found> found, CoverageReport report, Set<String> extensions) {
        static final Coverage NONE = new Coverage(List.of(), CoverageReport.EMPTY, Set.of());

        Coverage {
            found = List.copyOf(found);
            extensions = Set.copyOf(extensions);
        }

        /** When the newest report was written; null with none. */
        @Nullable
        FileTime newest() {
            return found.stream()
                    .map(CoverageFiles.Found::modified)
                    .max(FileTime::compareTo)
                    .orElse(null);
        }

        /**
         * When the report that covers {@code file} was written: the newest of those written for a folder that holds it
         * ({@link CoverageFiles#folderOf}), else the newest of all; null with none.
         */
        @Nullable
        FileTime writtenFor(Path file) {
            FileTime best = null;
            for (CoverageFiles.Found f : found) {
                if (file.startsWith(CoverageFiles.folderOf(f.file())
                                .toAbsolutePath()
                                .normalize())
                        && (best == null || f.modified().compareTo(best) > 0)) {
                    best = f.modified();
                }
            }
            return best != null ? best : newest();
        }
    }

    /** The folders' coverage last read, by folder, the most recently used last: at most {@link #CACHED}. */
    private static final Map<Path, Coverage> CACHE = new LinkedHashMap<>(8, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Path, Coverage> eldest) {
            return size() > CACHED;
        }
    };

    /** How many folders' reports are kept read. */
    static final int CACHED = 2;

    /** How many times reports were parsed (tests: a report that did not change is not parsed again). */
    static final AtomicInteger PARSES = new AtomicInteger();

    /**
     * {@code folder}'s coverage: its reports found where the tools write them, read only when one of them is new or
     * changed since the last reading of the folder (the IDE's no-reparse rule, {@code CoverageCoordinator}). Blocking:
     * never on the FX thread.
     */
    static Coverage coverage(Path folder) {
        List<CoverageFiles.Found> found = CoverageFiles.find(folder);
        if (found.isEmpty()) {
            synchronized (CACHE) {
                CACHE.remove(folder);
            }
            return Coverage.NONE;
        }
        synchronized (CACHE) {
            Coverage had = CACHE.get(folder);
            if (had != null && had.found().equals(found)) {
                return had;
            }
        }
        PARSES.incrementAndGet();
        CoverageReport report = CoverageFiles.read(folder, found);
        Set<String> extensions = new HashSet<>();
        for (FileCoverage f : report.files()) {
            String ext = extension(f.path());
            if (!ext.isEmpty()) {
                extensions.add(ext);
            }
        }
        Coverage read = new Coverage(found, report, extensions);
        synchronized (CACHE) {
            CACHE.put(folder, read);
        }
        return read;
    }

    /** Forgets every folder's reports (tests). */
    static void forget() {
        synchronized (CACHE) {
            CACHE.clear();
        }
    }

    /**
     * What no test ran of what {@code diff} added, a reading of {@code folder} (its paths are relative to it), against
     * {@code coverage}: each changed file the report knows with its added lines the report counts as missed (a
     * partly covered line ran), stale when {@code modified} says the file changed after the report that covers it was
     * written; a source file of the report's languages that it does not mention (not a test, which no report lists),
     * as not in the report. Deleted and binary files are left out. With no report, {@code hint} is where one would
     * come from. Pure, but for {@code modified}.
     */
    static Result compute(
            Path folder,
            GitChanges.Result diff,
            Coverage coverage,
            ToLongFunction<Path> modified,
            @Nullable Hint hint) {
        if (!diff.ok()) {
            return Result.none(folder);
        }
        List<GitChanges.FileDiff> touched = new ArrayList<>();
        for (GitChanges.FileDiff file : diff.files()) {
            if (!file.binary() && file.added() > 0 && file.status() != 'D') {
                touched.add(file);
            }
        }
        FileTime newest = coverage.newest();
        Instant written = newest == null ? null : newest.toInstant();
        List<Path> reports =
                coverage.found().stream().map(CoverageFiles.Found::file).toList();
        if (touched.isEmpty()) {
            return new Result(folder, List.of(), reports, written, reports.isEmpty() ? hint : null, false);
        }
        if (coverage.found().isEmpty()) {
            return new Result(folder, List.of(), List.of(), null, hint, true);
        }
        List<FileLines> out = new ArrayList<>();
        for (GitChanges.FileDiff file : touched) {
            Path path = folder.resolve(file.path()).toAbsolutePath().normalize();
            FileTime reportTime = coverage.writtenFor(path);
            boolean stale = reportTime != null && modified.applyAsLong(path) > reportTime.toMillis();
            FileCoverage fc = coverage.report().forFile(path);
            if (fc == null) {
                if (coverage.extensions().contains(extension(file.path())) && !isTest(file.path())) {
                    out.add(new FileLines(path, List.of(), stale, false));
                }
                continue;
            }
            List<Miss> misses = new ArrayList<>();
            for (GitChanges.Line line : file.lines()) {
                if (line.kind() == GitChanges.Kind.ADDED && fc.hit(line.newLine()) == LineHit.MISSED) {
                    misses.add(new Miss(line.newLine(), cut(line.text().strip())));
                }
            }
            if (!misses.isEmpty()) {
                out.add(new FileLines(path, misses, stale, true));
            }
        }
        out.sort(Comparator.comparing(FileLines::file));
        return new Result(
                folder, out.size() > MAX_FILES ? out.subList(0, MAX_FILES) : out, reports, written, null, true);
    }

    /**
     * {@link #compute} for {@code folder} with its reports ({@link #coverage}) and its files' times on disk; the hint
     * read only when there is no report. Blocking: never on the FX thread.
     */
    static Result read(Path folder, GitChanges.Result diff) {
        Coverage coverage = coverage(folder);
        return compute(
                folder,
                diff,
                coverage,
                AdeUntestedChanges::modified,
                coverage.found().isEmpty() ? hint(folder) : null);
    }

    /** {@code file}'s last change on disk, in milliseconds; 0 when it cannot be read (never stale then). */
    static long modified(Path file) {
        try {
            return Files.getLastModifiedTime(file).toMillis();
        } catch (IOException | RuntimeException e) {
            return 0;
        }
    }

    /** How long {@link #await} waits for Git before it answers with no change. */
    static final long WAIT_SECONDS = 30;

    /**
     * Blocking, off the FX thread: {@code folder}'s changes against {@code base} read through {@code reader} (asked on
     * the FX thread), then {@link #read}. No change when Git does not answer within {@link #WAIT_SECONDS} or fails.
     * For {@code coverage_of_changes}.
     */
    static Result await(AdeLeftBehind.Reader reader, Path folder, GitService.ChangesBase base)
            throws InterruptedException {
        if (Platform.isFxApplicationThread()) {
            throw new IllegalStateException("AdeUntestedChanges.await waits for the FX thread: call it off it");
        }
        CompletableFuture<GitChanges.Result> diff = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                reader.changes(folder, base, diff::complete);
            } catch (RuntimeException e) {
                diff.complete(GitChanges.Result.UNAVAILABLE);
            }
        });
        try {
            return read(folder, diff.get(WAIT_SECONDS, TimeUnit.SECONDS));
        } catch (ExecutionException | TimeoutException e) {
            return Result.none(folder);
        }
    }

    /**
     * Where a report would come from in {@code folder}, told by its build files: Maven's JaCoCo, Gradle's jacoco,
     * Node's c8 or Jest, coverage.py, Go's cover profile; else the places Editora looks. Reads the disk.
     */
    static Hint hint(Path folder) {
        if (Files.isRegularFile(folder.resolve("pom.xml"))) {
            return new Hint(Tool.MAVEN, "target/site/jacoco/jacoco.xml", "mvn verify");
        }
        if (Files.isRegularFile(folder.resolve("build.gradle"))
                || Files.isRegularFile(folder.resolve("build.gradle.kts"))) {
            return new Hint(Tool.GRADLE, "build/reports/jacoco/test/jacocoTestReport.xml", "gradle jacocoTestReport");
        }
        if (Files.isRegularFile(folder.resolve("package.json"))) {
            return new Hint(Tool.NODE, "coverage/lcov.info", "npx c8 --reporter=lcov npm test");
        }
        if (Files.isRegularFile(folder.resolve("pyproject.toml"))
                || Files.isRegularFile(folder.resolve("setup.py"))
                || Files.isRegularFile(folder.resolve("setup.cfg"))
                || Files.isRegularFile(folder.resolve("requirements.txt"))) {
            return new Hint(Tool.PYTHON, "coverage.xml", "coverage run -m pytest && coverage xml");
        }
        if (Files.isRegularFile(folder.resolve("go.mod"))) {
            return new Hint(Tool.GO, "coverage.out", "go test -coverprofile=coverage.out ./...");
        }
        return new Hint(Tool.OTHER, "coverage/lcov.info, coverage.xml, target/site/jacoco/jacoco.xml", "");
    }

    /** {@code hint} in the user's words. */
    static String hintText(Hint hint) {
        return switch (hint.tool()) {
            case MAVEN -> tr("ade.untested.hint.maven", hint.place(), hint.command());
            case GRADLE -> tr("ade.untested.hint.gradle", hint.place(), hint.command());
            case NODE -> tr("ade.untested.hint.node", hint.place(), hint.command());
            case PYTHON -> tr("ade.untested.hint.python", hint.place(), hint.command());
            case GO -> tr("ade.untested.hint.go", hint.place(), hint.command());
            case OTHER -> tr("ade.untested.hint.other", hint.place());
        };
    }

    /** {@code hint} in English, for the agent (MCP texts are not translated). */
    static String hintForAgent(Hint hint) {
        return hint.tool() == Tool.OTHER
                ? "No coverage report in this folder. Editora reads LCOV, Cobertura, JaCoCo and Go reports at their"
                        + " usual places, such as " + hint.place() + "."
                : "No coverage report in this folder. `" + hint.command() + "` writes one at " + hint.place()
                        + " (it may need the coverage plugin or tool set up first).";
    }

    /**
     * {@code lines} (ascending) as the rows and the prompt name them: "12, 14–16, 30". Pure.
     */
    static String ranges(List<Integer> lines) {
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < lines.size()) {
            int start = lines.get(i);
            int end = start;
            while (i + 1 < lines.size() && lines.get(i + 1) == end + 1) {
                end = lines.get(++i);
            }
            if (!out.isEmpty()) {
                out.append(", ");
            }
            out.append(start);
            if (end > start) {
                out.append('–').append(end);
            }
            i++;
        }
        return out.toString();
    }

    /** {@code file} as the rows and the prompt name it: relative to {@code root} when under it. */
    static String where(Path file, @Nullable Path root) {
        return root != null && file.startsWith(root) && !file.equals(root)
                ? root.relativize(file).toString().replace('\\', '/')
                : file.toString();
    }

    /**
     * Ask the Agent's prompt (a draft, never sent): add tests for these lines, each file with its line numbers and
     * text; a file the report is older than is said to be so, so the agent runs the tests with coverage first. Pure.
     */
    static String prompt(Result result) {
        StringBuilder out = new StringBuilder(tr("ade.untested.prompt"));
        StringBuilder list = new StringBuilder();
        boolean anyStale = false;
        for (FileLines f : result.files()) {
            if (f.misses().isEmpty()) {
                continue;
            }
            anyStale |= f.stale();
            list.append(where(f.file(), result.folder()))
                    .append(": ")
                    .append(ranges(f.lines()))
                    .append(f.stale() ? " (" + tr("ade.untested.stale") + ")" : "")
                    .append('\n');
            for (Miss m : f.misses()) {
                list.append("  ").append(m.line()).append("  ").append(m.text()).append('\n');
            }
        }
        if (anyStale) {
            out.append(' ').append(tr("ade.untested.promptStale"));
        }
        AdeAskAgent.fenced(out, list.toString());
        return out.toString();
    }

    /**
     * Whether {@code path} (relative, '/' or '\') names a test: under a {@code test}, {@code tests}, {@code __tests__}
     * or {@code spec} folder, or named as JUnit, pytest, Go, Jest and Vitest name tests. No report lists a test as a
     * source, so it is never "not in the report". Pure.
     */
    static boolean isTest(String path) {
        String p = path.replace('\\', '/');
        for (String segment : p.split("/")) {
            if (segment.equals("test")
                    || segment.equals("tests")
                    || segment.equals("__tests__")
                    || segment.equals("spec")
                    || segment.equals("androidTest")) {
                return true;
            }
        }
        String name = p.substring(p.lastIndexOf('/') + 1);
        String lower = name.toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        String stem = dot < 0 ? name : name.substring(0, dot);
        return stem.endsWith("Test")
                || stem.endsWith("Tests")
                || stem.endsWith("IT")
                || lower.startsWith("test_")
                || stem.toLowerCase(Locale.ROOT).endsWith("_test")
                || lower.contains(".test.")
                || lower.contains(".spec.");
    }

    /** {@code path}'s extension, lower case, without the dot; "" for none. */
    static String extension(String path) {
        String p = path.replace('\\', '/');
        String name = p.substring(p.lastIndexOf('/') + 1);
        int dot = name.lastIndexOf('.');
        return dot <= 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static String cut(String text) {
        return text.length() <= MAX_TEXT ? text : text.substring(0, MAX_TEXT - 1) + "…";
    }
}
