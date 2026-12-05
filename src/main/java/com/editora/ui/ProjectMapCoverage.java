package com.editora.ui;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;

import com.editora.coverage.CoverageReport;
import com.editora.coverage.FileCoverage;
import com.editora.search.GitignoreFilter;
import com.editora.search.ProjectWalk;
import org.jspecify.annotations.Nullable;

/**
 * The test coverage the Project Map shows (Map gaps round 3, item 8): the editor's coverage report, its files resolved
 * to the project's own paths, and each file's lines that ran, of them that ran in part, and that count, added up into every folder
 * above it below the Map's folder. Immutable once built; {@link #resolve} walks the project and belongs off the FX
 * thread.
 */
final class ProjectMapCoverage {

    /** Lines of a file or folder: that ran (in whole or in part), of them that ran only in part, and that count. */
    record Lines(int covered, int partial, int total) {
        static final Lines ZERO = new Lines(0, 0, 0);

        boolean any() {
            return total > 0;
        }

        Lines plus(Lines other) {
            return new Lines(covered + other.covered, partial + other.partial, total + other.total);
        }

        /** The share of lines that ran, in part or whole, rounded down: 0–100, as the editor's status bar says it. */
        int percent() {
            return total == 0 ? 0 : (int) (covered * 100L / total);
        }
    }

    static final ProjectMapCoverage NONE = new ProjectMapCoverage(Map.of(), null);

    /** The most files of a project looked at to find what a report names. */
    static final int MAX_FILES = 50_000;

    private final Map<Path, Lines> lines = new HashMap<>();

    /** From each project file's coverage ({@code files}, keyed by its path); only files below {@code root} count. */
    ProjectMapCoverage(Map<Path, FileCoverage> files, @Nullable Path root) {
        Path base = ProjectMapModel.normalize(root);
        for (Map.Entry<Path, FileCoverage> entry : files.entrySet()) {
            Path file = ProjectMapModel.normalize(entry.getKey());
            FileCoverage coverage = entry.getValue();
            if (file == null || base != null && !file.startsWith(base) || coverage.total() == 0) {
                continue;
            }
            Lines mine = new Lines(coverage.covered(), coverage.partial(), coverage.total());
            lines.merge(file, mine, Lines::plus);
            for (Path folder = file.getParent();
                    folder != null && (base == null ? folder.getParent() != null : folder.startsWith(base));
                    folder = folder.getParent()) {
                lines.merge(folder, mine, Lines::plus);
            }
        }
    }

    /** The lines of the file or folder at {@code path}; {@link Lines#ZERO} when the report names none in it. */
    Lines of(@Nullable Path path) {
        Path key = ProjectMapModel.normalize(path);
        return key == null ? Lines.ZERO : lines.getOrDefault(key, Lines.ZERO);
    }

    /** Whether no file of the Map is in the report. */
    boolean isEmpty() {
        return lines.isEmpty();
    }

    /**
     * The project files below {@code root} that {@code report} speaks of, each with its coverage. A report names its
     * files absolutely, or relative to a source folder (JaCoCo's {@code com/acme/Foo.java}) or the project; each
     * project file whose name the report holds is asked of it ({@link CoverageReport#forFile}), as the editor asks for
     * an open file. The walk leaves out what {@code .gitignore} does (build output, dependencies) and stops at {@link
     * #MAX_FILES} files or when {@code cancelled}. Reads the disk: off the FX thread.
     */
    static Map<Path, FileCoverage> resolve(CoverageReport report, Path root, BooleanSupplier cancelled) {
        if (report.isEmpty()) {
            return Map.of();
        }
        Set<String> names = new HashSet<>();
        for (FileCoverage file : report.files()) {
            names.add(lastSegment(file.path()));
        }
        Map<Path, FileCoverage> found = new HashMap<>();
        ProjectWalk.Options options = new ProjectWalk.Options(25, MAX_FILES, GitignoreFilter.load(root), cancelled);
        ProjectWalk.walk(root, options, (file, rel, attrs) -> {
            if (!attrs.isRegularFile()) {
                return ProjectWalk.Verdict.SKIP;
            }
            Path name = file.getFileName();
            if (name != null && names.contains(name.toString())) {
                FileCoverage coverage = report.forFile(file);
                if (coverage != null) {
                    found.put(file.toAbsolutePath().normalize(), coverage);
                }
            }
            return ProjectWalk.Verdict.ACCEPT;
        });
        return found;
    }

    private static String lastSegment(String path) {
        int slash = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        return slash < 0 ? path : path.substring(slash + 1);
    }
}
