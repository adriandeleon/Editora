package com.editora.coverage;

import java.util.Collections;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

import org.jspecify.annotations.Nullable;

/**
 * One source file's coverage: its path as the report wrote it ({@code /abs/a.py}, {@code src/a.ts}, {@code
 * com/x/A.java}) and the hit of each line the report speaks of, by 1-based line number. Lines it does not mention
 * (comments, blank lines, declarations) have no hit.
 */
public record FileCoverage(String path, NavigableMap<Integer, LineHit> lines) {

    public FileCoverage {
        lines = Collections.unmodifiableNavigableMap(new TreeMap<>(lines));
    }

    /** The hit of 1-based {@code line}, or {@code null} when the report does not mention it. */
    public @Nullable LineHit hit(int line) {
        return lines.get(line);
    }

    /** Lines that ran, fully or in part. */
    public int covered() {
        int n = 0;
        for (LineHit h : lines.values()) {
            if (h != LineHit.MISSED) {
                n++;
            }
        }
        return n;
    }

    /** Lines that ran only in part. */
    public int partial() {
        int n = 0;
        for (LineHit h : lines.values()) {
            if (h == LineHit.PARTIAL) {
                n++;
            }
        }
        return n;
    }

    /** Lines the report counts: covered, partial and missed. */
    public int total() {
        return lines.size();
    }

    /** The share of counted lines that ran, 0–100, rounded down; 100 for a file with no counted lines. */
    public int percent() {
        return total() == 0 ? 100 : (int) (covered() * 100L / total());
    }

    /** The first line after {@code line} (1-based) that is missed or partly covered, wrapping round; -1 when none. */
    public int nextUncovered(int line) {
        Map.Entry<Integer, LineHit> e = lines.higherEntry(line);
        while (e != null) {
            if (e.getValue() != LineHit.COVERED) {
                return e.getKey();
            }
            e = lines.higherEntry(e.getKey());
        }
        for (Map.Entry<Integer, LineHit> w : lines.headMap(line, true).entrySet()) {
            if (w.getValue() != LineHit.COVERED) {
                return w.getKey();
            }
        }
        return -1;
    }

    /** This file's lines and {@code other}'s together, a line both speak of put together with {@link LineHit#and}. */
    FileCoverage merge(FileCoverage other) {
        TreeMap<Integer, LineHit> all = new TreeMap<>(lines);
        other.lines.forEach((line, hit) -> all.merge(line, hit, CoverageReport::union));
        return new FileCoverage(path, all);
    }
}
