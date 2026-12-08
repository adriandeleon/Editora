package com.editora.coverage;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import com.editora.coverage.CoverageReport.Format;
import org.jspecify.annotations.Nullable;

/**
 * Reads a coverage report: LCOV ({@code lcov.info}, from Jest, Vitest, c8, nyc, cargo-llvm-cov, Dart), Cobertura XML
 * ({@code coverage.xml}, from coverage.py, and many others), JaCoCo XML ({@code jacoco.xml}, from Maven, Gradle and
 * Kover) and Go's cover profile ({@code go test -coverprofile}). The format is told from the text itself. Pure.
 */
public final class CoverageParsers {

    private CoverageParsers() {}

    /** The format of {@code text}, or {@code null} when it is none of the four. */
    public static @Nullable Format detect(String text) {
        String head = text.length() > 4096 ? text.substring(0, 4096) : text;
        String trimmed = head.stripLeading();
        if (trimmed.startsWith("mode:")) {
            return Format.GO;
        }
        if (trimmed.startsWith("<")) {
            if (head.contains("<report")) {
                return Format.JACOCO;
            }
            if (head.contains("<coverage")) {
                return Format.COBERTURA;
            }
            return null;
        }
        if (head.startsWith("SF:") || head.contains("\nSF:") || head.startsWith("TN:")) {
            return Format.LCOV;
        }
        return null;
    }

    /**
     * {@code text} read as the format it is in. {@code goModule} is the module path of the project's {@code go.mod}
     * ({@code null} when it has none): a Go profile names files by import path, which becomes a path under that module.
     *
     * @throws IllegalArgumentException when the text is in none of the formats, or is broken beyond reading
     */
    public static CoverageReport parse(String text, @Nullable String goModule) {
        Format format = detect(text);
        if (format == null) {
            throw new IllegalArgumentException("not a coverage report");
        }
        return switch (format) {
            case LCOV -> lcov(text);
            case COBERTURA -> cobertura(text);
            case JACOCO -> jacoco(text);
            case GO -> go(text, goModule);
        };
    }

    // --- LCOV ---------------------------------------------------------------------------------------------------

    /** {@code SF:} opens a file, {@code DA:line,hits} counts a line, {@code BRDA:line,block,branch,taken} a branch. */
    static CoverageReport lcov(String text) {
        List<FileCoverage> files = new ArrayList<>();
        String path = null;
        TreeMap<Integer, Long> hits = new TreeMap<>();
        Map<Integer, Boolean> branchMissed = new HashMap<>();
        for (String raw : (Iterable<String>) text.lines()::iterator) {
            String line = raw.strip();
            if (line.startsWith("SF:")) {
                path = line.substring(3).strip();
                hits.clear();
                branchMissed.clear();
            } else if (line.startsWith("DA:") && path != null) {
                String[] f = line.substring(3).split(",");
                if (f.length >= 2) {
                    int n = parseInt(f[0]);
                    long h = parseLong(f[1]);
                    if (n > 0 && h >= 0) {
                        hits.merge(n, h, Long::sum);
                    }
                }
            } else if (line.startsWith("BRDA:") && path != null) {
                String[] f = line.substring(5).split(",");
                if (f.length >= 4) {
                    int n = parseInt(f[0]);
                    boolean taken = !f[3].equals("-") && parseLong(f[3]) > 0;
                    if (n > 0) {
                        branchMissed.merge(n, !taken, Boolean::logicalOr);
                    }
                }
            } else if (line.equals("end_of_record") && path != null) {
                TreeMap<Integer, LineHit> lines = new TreeMap<>();
                hits.forEach((n, h) -> {
                    LineHit hit = h == 0
                            ? LineHit.MISSED
                            : Boolean.TRUE.equals(branchMissed.get(n)) ? LineHit.PARTIAL : LineHit.COVERED;
                    lines.put(n, hit);
                });
                files.add(new FileCoverage(path, lines));
                path = null;
            }
        }
        return new CoverageReport(files);
    }

    // --- Cobertura ----------------------------------------------------------------------------------------------

    /**
     * {@code <class filename="…">} holds {@code <line number hits branch condition-coverage>}: a line with a branch
     * whose condition coverage is under 100% is partial. A file split into several classes has its lines merged.
     */
    static CoverageReport cobertura(String text) {
        Map<String, TreeMap<Integer, LineHit>> byFile = new LinkedHashMap<>();
        try {
            XMLStreamReader r = factory().createXMLStreamReader(new StringReader(text));
            String file = null;
            int methods = 0; // <line> inside <methods> repeats the class's own lines
            while (r.hasNext()) {
                int event = r.next();
                if (event == XMLStreamConstants.START_ELEMENT) {
                    switch (r.getLocalName()) {
                        case "class" -> file = attr(r, "filename");
                        case "methods" -> methods++;
                        case "line" -> {
                            if (file != null && methods == 0) {
                                int n = parseInt(attr(r, "number"));
                                long hits = parseLong(attr(r, "hits"));
                                if (n > 0 && hits >= 0) {
                                    LineHit hit = hits == 0
                                            ? LineHit.MISSED
                                            : "true".equals(attr(r, "branch"))
                                                            && !fullConditions(attr(r, "condition-coverage"))
                                                    ? LineHit.PARTIAL
                                                    : LineHit.COVERED;
                                    byFile.computeIfAbsent(file, k -> new TreeMap<>())
                                            .merge(n, hit, CoverageReport::union);
                                }
                            }
                        }
                        default -> {}
                    }
                } else if (event == XMLStreamConstants.END_ELEMENT) {
                    switch (r.getLocalName()) {
                        case "class" -> file = null;
                        case "methods" -> methods--;
                        default -> {}
                    }
                }
            }
        } catch (XMLStreamException e) {
            throw new IllegalArgumentException(e.getMessage(), e);
        }
        List<FileCoverage> files = new ArrayList<>();
        byFile.forEach((path, lines) -> files.add(new FileCoverage(path, lines)));
        return new CoverageReport(files);
    }

    /** {@code "50% (1/2)"}: whether every condition was taken. No figure counts as all taken. */
    private static boolean fullConditions(@Nullable String conditionCoverage) {
        if (conditionCoverage == null) {
            return true;
        }
        Matcher m = Pattern.compile("\\((\\d+)/(\\d+)\\)").matcher(conditionCoverage);
        if (m.find()) {
            return m.group(1).equals(m.group(2));
        }
        return conditionCoverage.strip().startsWith("100");
    }

    // --- JaCoCo -------------------------------------------------------------------------------------------------

    /**
     * {@code <package name="com/x">} holds {@code <sourcefile name="A.java">}, which holds {@code <line nr mi ci mb
     * cb>}: instructions missed and covered, branches missed and covered. The file's path is the package's path and
     * its name, relative to a source root.
     */
    static CoverageReport jacoco(String text) {
        List<FileCoverage> files = new ArrayList<>();
        try {
            XMLStreamReader r = factory().createXMLStreamReader(new StringReader(text));
            String pkg = "";
            String file = null;
            TreeMap<Integer, LineHit> lines = new TreeMap<>();
            while (r.hasNext()) {
                int event = r.next();
                if (event == XMLStreamConstants.START_ELEMENT) {
                    switch (r.getLocalName()) {
                        case "package" -> pkg = String.valueOf(attr(r, "name"));
                        case "sourcefile" -> {
                            String name = String.valueOf(attr(r, "name"));
                            file = pkg.isEmpty() ? name : pkg + "/" + name;
                            lines = new TreeMap<>();
                        }
                        case "line" -> {
                            if (file != null) {
                                int n = parseInt(attr(r, "nr"));
                                long ci = parseLong(attr(r, "ci"));
                                long mi = parseLong(attr(r, "mi"));
                                long mb = parseLong(attr(r, "mb"));
                                if (n > 0 && ci + mi > 0) {
                                    lines.put(
                                            n,
                                            ci == 0
                                                    ? LineHit.MISSED
                                                    : mi > 0 || mb > 0 ? LineHit.PARTIAL : LineHit.COVERED);
                                }
                            }
                        }
                        default -> {}
                    }
                } else if (event == XMLStreamConstants.END_ELEMENT) {
                    if (r.getLocalName().equals("sourcefile") && file != null) {
                        files.add(new FileCoverage(file, lines));
                        file = null;
                    } else if (r.getLocalName().equals("package")) {
                        pkg = "";
                    }
                }
            }
        } catch (XMLStreamException e) {
            throw new IllegalArgumentException(e.getMessage(), e);
        }
        return new CoverageReport(files);
    }

    // --- Go -----------------------------------------------------------------------------------------------------

    private static final Pattern GO_BLOCK = Pattern.compile("^(.+):(\\d+)\\.(\\d+),(\\d+)\\.(\\d+) (\\d+) (\\d+)$");

    /**
     * {@code mode: set}, then {@code path/file.go:startLine.col,endLine.col statements count} per block. A block
     * listed twice (profiles merged from several packages) ran if either says so; a line in blocks that ran and
     * blocks that did not is partial.
     */
    static CoverageReport go(String text, @Nullable String goModule) {
        Map<String, Long> blocks = new LinkedHashMap<>(); // "path|range" → count
        for (String raw : (Iterable<String>) text.lines()::iterator) {
            String line = raw.strip();
            if (line.isEmpty() || line.startsWith("mode:")) {
                continue;
            }
            Matcher m = GO_BLOCK.matcher(line);
            if (m.matches()) {
                String key = m.group(1) + "|" + m.group(2) + "|" + m.group(4) + "|" + m.group(3) + "|" + m.group(5);
                blocks.merge(key, parseLong(m.group(7)), Math::max);
            }
        }
        Map<String, TreeMap<Integer, LineHit>> byFile = new LinkedHashMap<>();
        blocks.forEach((key, count) -> {
            String[] k = key.split("\\|");
            String path = goPath(k[0], goModule);
            int from = parseInt(k[1]);
            int to = parseInt(k[2]);
            LineHit hit = count > 0 ? LineHit.COVERED : LineHit.MISSED;
            TreeMap<Integer, LineHit> lines = byFile.computeIfAbsent(path, p -> new TreeMap<>());
            for (int n = Math.max(1, from); n <= to && n - from < 100_000; n++) {
                lines.merge(n, hit, LineHit::and);
            }
        });
        List<FileCoverage> files = new ArrayList<>();
        byFile.forEach((path, lines) -> files.add(new FileCoverage(path, lines)));
        return new CoverageReport(files);
    }

    /** An import path made a path under the module ({@code example.com/m/pkg/a.go} → {@code pkg/a.go}). */
    static String goPath(String importPath, @Nullable String goModule) {
        if (goModule != null && !goModule.isEmpty() && importPath.startsWith(goModule + "/")) {
            return importPath.substring(goModule.length() + 1);
        }
        return importPath;
    }

    /** The module path {@code go.mod}'s text declares, or {@code null}. */
    public static @Nullable String goModule(String goMod) {
        for (String raw : goMod.split("\n")) {
            String line = raw.strip();
            if (line.startsWith("module ") || line.startsWith("module\t")) {
                String m = line.substring(7).strip();
                int comment = m.indexOf("//");
                if (comment >= 0) {
                    m = m.substring(0, comment).strip();
                }
                if (m.length() > 1 && m.startsWith("\"") && m.endsWith("\"")) {
                    m = m.substring(1, m.length() - 1);
                }
                return m.isEmpty() ? null : m;
            }
        }
        return null;
    }

    // --- helpers ------------------------------------------------------------------------------------------------

    /** StAX with no DTD and no external entities: a JaCoCo report's DOCTYPE is skipped, never fetched. */
    private static XMLInputFactory factory() {
        XMLInputFactory f = XMLInputFactory.newFactory();
        f.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, Boolean.FALSE);
        f.setProperty(XMLInputFactory.SUPPORT_DTD, Boolean.FALSE);
        f.setProperty(XMLInputFactory.IS_REPLACING_ENTITY_REFERENCES, Boolean.FALSE);
        return f;
    }

    private static @Nullable String attr(XMLStreamReader r, String name) {
        return r.getAttributeValue(null, name);
    }

    private static int parseInt(@Nullable String s) {
        long v = parseLong(s);
        return v > Integer.MAX_VALUE ? -1 : (int) v;
    }

    private static long parseLong(@Nullable String s) {
        if (s == null) {
            return -1;
        }
        try {
            return Long.parseLong(s.strip());
        } catch (NumberFormatException e) {
            try {
                return (long) Double.parseDouble(s.strip()); // some tools write hits as 1.0
            } catch (NumberFormatException e2) {
                return -1;
            }
        }
    }
}
