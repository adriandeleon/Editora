package com.editora.coverage;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.jspecify.annotations.Nullable;

/**
 * Where a project's tools write their coverage reports, and reading them. A project root is looked in, and so is each
 * folder right under it (a Maven module, a Gradle subproject, a package of a monorepo). Never on the FX thread.
 */
public final class CoverageFiles {

    private CoverageFiles() {}

    /** The reports' places under a project (or module) folder, as the common tools write them by default. */
    public static final List<String> CONVENTIONAL = List.of(
            // LCOV: Jest, Vitest, c8, nyc, Karma, Dart and Flutter, cargo-llvm-cov --lcov
            "coverage/lcov.info",
            "lcov.info",
            "coverage/lcov/lcov.info",
            // Cobertura: coverage.py (coverage xml, pytest --cov-report=xml), Jest's cobertura reporter, others
            "coverage.xml",
            "coverage/cobertura-coverage.xml",
            "cobertura.xml",
            "target/site/cobertura/coverage.xml",
            // JaCoCo: Maven, Gradle, Kover
            "target/site/jacoco/jacoco.xml",
            "target/site/jacoco-aggregate/jacoco.xml",
            "build/reports/jacoco/test/jacocoTestReport.xml",
            "build/reports/kover/report.xml",
            // Go: go test -coverprofile=…
            "coverage.out",
            "cover.out",
            "coverage.txt",
            "c.out");

    /** Folders right under a root that are never a module. */
    private static final Set<String> SKIPPED =
            Set.of("node_modules", "target", "build", "dist", "out", "vendor", "coverage", "venv", "__pycache__");

    /** The most folders under a root looked in. */
    static final int MAX_MODULES = 64;

    /** The largest report read. */
    public static final long MAX_BYTES = 128L * 1024 * 1024;

    /** A report found: its file and when it was last written. */
    public record Found(Path file, FileTime modified) {}

    /** The reports under {@code root}: at its conventional places and at those of each folder right under it. */
    public static List<Found> find(Path root) {
        List<Found> found = new ArrayList<>();
        lookIn(root, found);
        try (DirectoryStream<Path> dirs = Files.newDirectoryStream(root, Files::isDirectory)) {
            int n = 0;
            for (Path dir : dirs) {
                String name = String.valueOf(dir.getFileName());
                if (name.startsWith(".") || SKIPPED.contains(name)) {
                    continue;
                }
                if (++n > MAX_MODULES) {
                    break;
                }
                lookIn(dir, found);
            }
        } catch (IOException | RuntimeException e) {
            // the root alone, then
        }
        return found;
    }

    private static void lookIn(Path dir, List<Found> found) {
        for (String rel : CONVENTIONAL) {
            Path p = dir.resolve(rel);
            try {
                if (Files.isRegularFile(p) && Files.size(p) <= MAX_BYTES) {
                    found.add(new Found(p, Files.getLastModifiedTime(p)));
                }
            } catch (IOException | RuntimeException e) {
                // unreadable: not a report
            }
        }
    }

    /**
     * {@code reports} read and put together, a file that is no report (a {@code coverage.txt} of notes) left out.
     * {@code root} is the project's folder: its {@code go.mod} names the module a Go profile's paths are under.
     */
    public static CoverageReport read(Path root, List<Found> reports) {
        String goModule = goModule(root);
        CoverageReport all = CoverageReport.EMPTY;
        for (Found f : reports) {
            try {
                if (Files.size(f.file()) > MAX_BYTES) {
                    continue;
                }
                String text = Files.readString(f.file(), StandardCharsets.UTF_8);
                CoverageReport.Format format = CoverageParsers.detect(text);
                if (format == null) {
                    continue;
                }
                String module = goModule;
                Path parent = f.file().getParent();
                if (module == null && parent != null) {
                    module = goModule(parent);
                }
                all = all.plus(CoverageParsers.parse(text, module).anchored(folderOf(f.file()), format));
            } catch (IOException | IllegalArgumentException | java.io.UncheckedIOException e) {
                // a report being rewritten, or broken: the others still count
            }
        }
        return all;
    }

    /**
     * The project or module folder a report at one of the {@linkplain #CONVENTIONAL conventional places} was written
     * for ({@code frontend} for {@code frontend/coverage/lcov.info}); the report's own folder for another place.
     */
    static Path folderOf(Path report) {
        Path best = null;
        for (String rel : CONVENTIONAL) {
            Path r = Path.of(rel);
            if (report.endsWith(r)) {
                Path folder = report;
                for (int i = 0; i < r.getNameCount() && folder != null; i++) {
                    folder = folder.getParent();
                }
                if (folder != null && (best == null || folder.getNameCount() < best.getNameCount())) {
                    best = folder; // the longest conventional place: coverage/lcov.info over lcov.info
                }
            }
        }
        if (best != null) {
            return best;
        }
        Path parent = report.getParent();
        return parent != null ? parent : report;
    }

    private static @Nullable String goModule(Path dir) {
        Path mod = dir.resolve("go.mod");
        try {
            return Files.isRegularFile(mod) ? CoverageParsers.goModule(Files.readString(mod)) : null;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }
}
