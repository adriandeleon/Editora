package com.editora.ui;

import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import com.editora.config.PathKeys;
import com.editora.coverage.CoverageFiles;
import com.editora.coverage.CoverageReport;
import com.editora.coverage.FileCoverage;
import com.editora.coverage.LineHit;
import com.editora.editor.EditorBuffer;
import com.editora.perf.OffFx;
import com.editora.vfs.Vfs;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Code coverage in a window: the reports the project's tools wrote ({@link CoverageFiles#CONVENTIONAL}, at the
 * project's root and in each folder right under it) are found and read off the FX thread, and each open file a report
 * speaks of gets its covered, partly covered and missed lines marked in the gutter and its percentage in the status
 * bar. They are looked for again when a test run ends, when the window comes back to the front, on a tab switch (at
 * most every few seconds) and on Coverage: Reload; a report that has not changed is not read again. A project on
 * another computer is looked in once, then only when a run ends and on Reload.
 */
final class CoverageCoordinator {

    /** The least time between two looks a tab switch starts. */
    static final long LOOK_EVERY_MILLIS = 3_000;

    private final CoordinatorHost host;
    private final BiConsumer<@Nullable String, @Nullable String> statusSegment;

    /** The report shown, and what it was read from. */
    private CoverageReport report = CoverageReport.EMPTY;

    private List<CoverageFiles.Found> sources = List.of();
    private @Nullable Path readFor;
    /** The newest report's time: a file written after it has faded marks. */
    private @Nullable FileTime newest;
    /** File → its last-modified time as the look that read the report saw it (for the faded marks). */
    private Map<Path, Long> fileTimes = Map.of();

    private boolean looking;
    /** The project root the last look finished in. */
    private @Nullable Path lookedIn;

    private boolean lookAgain;
    private boolean echoNext;
    private long lastLook;

    CoverageCoordinator(CoordinatorHost host, BiConsumer<@Nullable String, @Nullable String> statusSegment) {
        this.host = host;
        this.statusSegment = statusSegment;
    }

    private boolean enabled() {
        return host.settings().isCoverage();
    }

    /** The report shown (tests). */
    CoverageReport report() {
        return report;
    }

    /** A tab became active: its marks from the report in hand, then a look for a newer report, at most every few s. */
    void activeChanged(@Nullable EditorBuffer buffer) {
        if (buffer != null) {
            apply(buffer);
        }
        updateStatus(buffer);
        if (System.currentTimeMillis() - lastLook >= LOOK_EVERY_MILLIS) {
            regained();
        }
    }

    /** A test run ended: look for the reports again. */
    void refresh() {
        look(false);
    }

    /**
     * The window came back to the front, or a tab switch: look again, unless the project is on another computer and
     * was looked in already. There a look is about a thousand round trips and reads every report again (RUN-11), so
     * it waits for the end of a run or Coverage: Reload.
     */
    void regained() {
        Path root = host.projectRoot();
        if (root != null && !passiveLookWanted(Vfs.isRemote(root), root, lookedIn)) {
            return;
        }
        look(false);
    }

    /** Whether a tab switch or a refocus looks in {@code root}: always on this computer, once on another. Pure. */
    static boolean passiveLookWanted(boolean remote, Path root, @Nullable Path lookedIn) {
        return !remote || lookedIn == null || !PathKeys.sameNormalized(root, lookedIn);
    }

    /** Coverage: Reload — looks again and reads every report, saying what it found. */
    void reload() {
        if (!enabled()) {
            host.setStatus(tr("status.coverage.off"));
            return;
        }
        sources = List.of(); // read again even when nothing changed
        echoNext = true;
        look(true);
    }

    /** The setting changed: show or clear. */
    void settingsChanged() {
        if (!enabled()) {
            clear();
        } else {
            sources = List.of();
            look(true);
        }
    }

    /** Told each report shown, or {@link CoverageReport#EMPTY} when none is: the Project Map (round 3, item 8). */
    private Consumer<CoverageReport> onReport = shown -> {};

    /** Where each report shown goes besides the open tabs: the Project Map's rows and cards. */
    void setOnReport(@Nullable Consumer<CoverageReport> sink) {
        onReport = sink == null ? shown -> {} : sink;
        sink(report);
    }

    private void sink(CoverageReport shown) {
        onReport.accept(enabled() ? shown : CoverageReport.EMPTY);
    }

    private void clear() {
        report = CoverageReport.EMPTY;
        sources = List.of();
        readFor = null;
        newest = null;
        host.forEachBuffer(b -> b.setCoverage(null, Map.of(), false));
        updateStatus(host.activeBuffer());
        sink(report);
    }

    private void look(boolean now) {
        if (!enabled()) {
            if (!report.isEmpty()) {
                clear();
            }
            return;
        }
        if (looking) {
            lookAgain = true;
            return;
        }
        Path root = host.projectRoot();
        if (root == null) {
            if (!report.isEmpty()) {
                clear();
            }
            if (echoNext) {
                echoNext = false;
                host.setStatus(tr("status.coverage.noProject"));
            }
            return;
        }
        looking = true;
        lastLook = System.currentTimeMillis();
        List<CoverageFiles.Found> had = sources;
        Path hadRoot = readFor;
        List<Path> open = new java.util.ArrayList<>();
        host.forEachBuffer(b -> {
            Path p = b.getPath();
            if (p != null) {
                open.add(p);
            }
        });
        OffFx.then(
                "coverage-look",
                () -> {
                    List<CoverageFiles.Found> found = CoverageFiles.find(root);
                    Map<Path, Long> times = new HashMap<>();
                    for (Path p : open) {
                        try {
                            times.put(
                                    p,
                                    java.nio.file.Files.getLastModifiedTime(p).toMillis());
                        } catch (java.io.IOException | RuntimeException e) {
                            // not on disk (yet): never faded
                        }
                    }
                    boolean same = found.equals(had) && root.equals(hadRoot);
                    CoverageReport read = same ? null : CoverageFiles.read(root, found);
                    return new Look(root, found, read, times);
                },
                answer -> {
                    looking = false;
                    lookedIn = root;
                    Look l = answer.value();
                    if (l != null && enabled()) {
                        landed(l);
                    }
                    if (lookAgain) {
                        lookAgain = false;
                        look(now);
                    }
                });
    }

    /** What a look found: the reports, the report read from them ({@code null}: unchanged), the open files' times. */
    private record Look(
            Path root,
            List<CoverageFiles.Found> found,
            @Nullable CoverageReport read,
            Map<Path, Long> times) {}

    private void landed(Look l) {
        fileTimes = l.times();
        CoverageReport read = l.read();
        if (read != null) {
            report = read;
            sink(read); // a new report: the Map reads it
            sources = l.found();
            readFor = l.root();
            FileTime was = newest;
            newest = l.found().stream()
                    .map(CoverageFiles.Found::modified)
                    .max(FileTime::compareTo)
                    .orElse(null);
            if (!java.util.Objects.equals(was, newest)) {
                // A report written since: the marks a save carried belonged to the old one (RUN-4).
                host.forEachBuffer(EditorBuffer::coverageReportChanged);
            }
        }
        host.forEachBuffer(this::apply);
        updateStatus(host.activeBuffer());
        if (echoNext) {
            echoNext = false;
            if (report.isEmpty()) {
                host.setStatus(tr("status.coverage.none"));
            } else {
                int[] ct = report.coveredAndTotal();
                host.setStatus(tr(
                        "status.coverage.loaded", sources.size(), report.files().size(), percent(ct[0], ct[1])));
            }
        }
    }

    /** {@code fc}'s lines as the gutter marks them: 0-based line → its class; none for null. */
    static Map<Integer, String> lineClasses(@Nullable FileCoverage fc) {
        if (fc == null) {
            return Map.of();
        }
        Map<Integer, String> marks = new HashMap<>();
        fc.lines().forEach((line, hit) -> marks.put(line - 1, cssClass(hit)));
        return marks;
    }

    /** Marks {@code buffer}'s lines from the report in hand, or clears them. */
    void apply(EditorBuffer buffer) {
        Path path = buffer.getPath();
        FileCoverage fc = path == null || !enabled() ? null : report.forFile(path);
        if (fc == null || path == null) {
            buffer.setCoverage(null, Map.of(), false);
            return;
        }
        Map<Integer, String> marks = new HashMap<>();
        fc.lines().forEach((line, hit) -> marks.put(line - 1, cssClass(hit)));
        buffer.setCoverage(marks, TIPS.get(), stale(path));
    }

    /** Whether {@code path} changed after the report shown was written (its marks are drawn faded). */
    boolean stale(Path path) {
        Long modified = fileTimes.get(path);
        return newest != null && modified != null && modified > newest.toMillis();
    }

    static String cssClass(LineHit hit) {
        return switch (hit) {
            case COVERED -> "coverage-covered";
            case PARTIAL -> "coverage-partial";
            case MISSED -> "coverage-missed";
        };
    }

    private static final java.util.function.Supplier<Map<String, String>> TIPS = () -> Map.of(
            "coverage-covered", tr("coverage.tip.covered"),
            "coverage-partial", tr("coverage.tip.partial"),
            "coverage-missed", tr("coverage.tip.missed"));

    /** The status bar's item for the active file. */
    void updateStatus(@Nullable EditorBuffer buffer) {
        Path path = buffer == null ? null : buffer.getPath();
        FileCoverage fc = path == null || !enabled() ? null : report.forFile(path);
        if (fc == null) {
            statusSegment.accept(null, null);
            return;
        }
        String text = tr("statusbar.coverage", fc.percent());
        String tip = tr("statusbar.tip.coverage", fc.covered(), fc.total(), fc.partial(), fc.total() - fc.covered());
        if (path != null && stale(path)) {
            tip = tip + "\n" + tr("statusbar.tip.coverageStale");
        }
        statusSegment.accept(text, tip);
    }

    /** Coverage: Go to Next Uncovered Line — the next missed or partly covered line after the caret, wrapping. */
    void nextUncoveredLine() {
        EditorBuffer b = host.activeBuffer();
        if (b == null || !b.hasCoverage()) {
            host.setStatus(tr("status.coverage.noneForFile"));
            return;
        }
        int line = b.nextUncoveredLine(b.getFocusedArea().getCurrentParagraph());
        if (line < 0) {
            host.setStatus(tr("status.coverage.allCovered"));
            return;
        }
        b.jumpToLine(line);
    }

    private static int percent(int covered, int total) {
        return total == 0 ? 100 : (int) (covered * 100L / total);
    }
}
