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
 *
 * <p>A report read from a project ({@link #anchored}) ties its relative paths to the folder it was written for: an
 * LCOV path is that folder's file exactly, and another format's relative path (a source root's, a Go module's) only
 * matches files under it. Two packages' {@code src/index.ts} are then two files, not one.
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

    /** A file's coverage, and the folder (normalized, absolute) its relative path is under; null: anywhere. */
    private record Entry(FileCoverage file, @Nullable String under) {}

    private final List<Entry> entries;
    private final List<FileCoverage> files;
    /** The files by the last segment of their path, lower-cased (a case-insensitive file system may differ). */
    private final Map<String, List<Entry>> byName = new HashMap<>();

    public CoverageReport(List<FileCoverage> files) {
        this(merged(files.stream().map(f -> new Entry(f, null)).toList()));
    }

    private CoverageReport(Map<String, Entry> merged) {
        this.entries = List.copyOf(merged.values());
        this.files = this.entries.stream().map(Entry::file).toList();
        for (Entry e : this.entries) {
            byName.computeIfAbsent(lastSegment(normalize(e.file().path())), k -> new ArrayList<>(1))
                    .add(e);
        }
    }

    /** {@code entries} with those of one file under one folder merged, by that folder and path. */
    private static Map<String, Entry> merged(List<Entry> entries) {
        Map<String, Entry> merged = new LinkedHashMap<>();
        for (Entry e : entries) {
            String key = (e.under() == null ? "" : e.under()) + "\0"
                    + normalize(e.file().path());
            merged.merge(key, e, (a, b) -> new Entry(a.file().merge(b.file()), a.under()));
        }
        return merged;
    }

    /**
     * This report as read from {@code folder}, the project or module folder it was written in ({@code frontend} for
     * {@code frontend/coverage/lcov.info}): an LCOV relative path becomes that folder's file (LCOV writes paths from
     * where the tests ran), and another format's relative path matches only a file under the folder (a JaCoCo path
     * is a source root's, a Cobertura one may be its {@code <source>}'s). Absolute paths stay as they are.
     */
    public CoverageReport anchored(Path folder, Format format) {
        String under = normalize(folder.toAbsolutePath().normalize().toString());
        List<Entry> anchored = new ArrayList<>(entries.size());
        for (Entry e : entries) {
            String p = normalize(e.file().path());
            if (isAbsolute(p)) {
                anchored.add(e);
            } else if (format == Format.LCOV) {
                String abs =
                        normalize(folder.resolve(p).toAbsolutePath().normalize().toString());
                anchored.add(new Entry(new FileCoverage(abs, e.file().lines()), null));
            } else {
                anchored.add(new Entry(e.file(), under));
            }
        }
        return new CoverageReport(merged(anchored));
    }

    /** Every file the report speaks of. */
    public List<FileCoverage> files() {
        return files;
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    /** This report and {@code other} together: a file in both has a line covered when either covered it. */
    public CoverageReport plus(CoverageReport other) {
        if (other.isEmpty()) {
            return this;
        }
        if (isEmpty()) {
            return other;
        }
        List<Entry> all = new ArrayList<>(entries);
        all.addAll(other.entries);
        return new CoverageReport(merged(all));
    }

    /** The coverage of the file at {@code file}, or {@code null} when no report speaks of it. */
    public @Nullable FileCoverage forFile(Path file) {
        String abs = normalize(file.toAbsolutePath().normalize().toString());
        List<Entry> named = byName.get(lastSegment(abs));
        if (named == null) {
            return null;
        }
        FileCoverage best = null;
        int bestLength = -1;
        for (Entry e : named) {
            String p = normalize(e.file().path());
            boolean matches = isAbsolute(p)
                    ? equalsPath(abs, p)
                    : endsWithPath(abs, p) && (e.under() == null || isUnder(abs, e.under()));
            int length = p.length() + (e.under() == null ? 0 : e.under().length());
            if (matches && length > bestLength) {
                best = e.file();
                bestLength = length;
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

    private static boolean isUnder(String abs, String folder) {
        return startsWithPath(abs, folder.endsWith("/") ? folder : folder + "/");
    }

    private static boolean startsWithPath(String abs, String prefix) {
        return abs.startsWith(prefix)
                || caseInsensitiveFileSystem()
                        && abs.toLowerCase(Locale.ROOT).startsWith(prefix.toLowerCase(Locale.ROOT));
    }

    private static boolean caseInsensitiveFileSystem() {
        return com.editora.base.Os.isWindows() || com.editora.base.Os.isMac();
    }

    private static String lastSegment(String p) {
        return p.substring(p.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
    }
}
