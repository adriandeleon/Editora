package com.editora.coverage;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.jspecify.annotations.Nullable;

/**
 * The coverage of one or more reports: each file the reports speak of, found again for an open file by its path.
 * A report writes a file's path absolute, relative to the project, or relative to a source root ({@code com/x/A.java}),
 * so an open file matches the entry whose path its own path ends with, the longest when several do.
 */
public final class CoverageReport {

    /** The formats a report can be in. */
    public enum Format {
        LCOV,
        COBERTURA,
        JACOCO,
        GO
    }

    public static final CoverageReport EMPTY = new CoverageReport(List.of());

    private final List<FileCoverage> files;
    /** The files by the last segment of their path, lower-cased (a case-insensitive file system may differ). */
    private final Map<String, List<FileCoverage>> byName = new HashMap<>();

    public CoverageReport(List<FileCoverage> files) {
        Map<String, FileCoverage> merged = new LinkedHashMap<>();
        for (FileCoverage f : files) {
            merged.merge(normalize(f.path()), f, FileCoverage::merge);
        }
        this.files = List.copyOf(merged.values());
        for (FileCoverage f : this.files) {
            byName.computeIfAbsent(lastSegment(normalize(f.path())), k -> new ArrayList<>(1))
                    .add(f);
        }
    }

    /** Every file the report speaks of. */
    public List<FileCoverage> files() {
        return files;
    }

    public boolean isEmpty() {
        return files.isEmpty();
    }

    /** This report and {@code other} together: a file in both has a line covered when either covered it. */
    public CoverageReport plus(CoverageReport other) {
        if (other.isEmpty()) {
            return this;
        }
        if (isEmpty()) {
            return other;
        }
        List<FileCoverage> all = new ArrayList<>(files);
        all.addAll(other.files);
        return new CoverageReport(all);
    }

    /** The coverage of the file at {@code file}, or {@code null} when no report speaks of it. */
    public @Nullable FileCoverage forFile(Path file) {
        String abs = normalize(file.toAbsolutePath().normalize().toString());
        List<FileCoverage> named = byName.get(lastSegment(abs));
        if (named == null) {
            return null;
        }
        FileCoverage best = null;
        int bestLength = -1;
        for (FileCoverage f : named) {
            String p = normalize(f.path());
            boolean matches = isAbsolute(p) ? equalsPath(abs, p) : endsWithPath(abs, p);
            if (matches && p.length() > bestLength) {
                best = f;
                bestLength = p.length();
            }
        }
        return best;
    }

    /** The lines of all files together: those that ran, and those counted. */
    public int[] coveredAndTotal() {
        int covered = 0;
        int total = 0;
        for (FileCoverage f : files) {
            covered += f.covered();
            total += f.total();
        }
        return new int[] {covered, total};
    }

    /** Two reports' hits of one line together: it ran if either ran it. */
    static LineHit union(LineHit a, LineHit b) {
        if (a == LineHit.COVERED || b == LineHit.COVERED) {
            return LineHit.COVERED;
        }
        if (a == LineHit.PARTIAL || b == LineHit.PARTIAL) {
            return LineHit.PARTIAL;
        }
        return LineHit.MISSED;
    }

    static String normalize(String path) {
        String p = path.replace('\\', '/');
        while (p.startsWith("./")) {
            p = p.substring(2);
        }
        return p;
    }

    private static boolean isAbsolute(String p) {
        return p.startsWith("/") || (p.length() > 2 && p.charAt(1) == ':' && p.charAt(2) == '/');
    }

    private static boolean equalsPath(String a, String b) {
        return a.equals(b) || a.equalsIgnoreCase(b) && caseInsensitiveFileSystem();
    }

    private static boolean endsWithPath(String abs, String rel) {
        if (abs.endsWith("/" + rel)) {
            return true;
        }
        return caseInsensitiveFileSystem() && abs.toLowerCase(Locale.ROOT).endsWith("/" + rel.toLowerCase(Locale.ROOT));
    }

    private static boolean caseInsensitiveFileSystem() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        return os.contains("win") || os.contains("mac");
    }

    private static String lastSegment(String p) {
        return p.substring(p.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
    }
}
