package ci;

import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Per-package floors on PIT's test strength, the share of covered mutants a test catches
 * ({@code scripts/ci/mutation-floors.txt}; docs/testing.md, "Mutation testing").
 *
 * <pre>
 *   java scripts/ci/MutationFloors.java check target/pit-reports/mutations.xml scripts/ci/mutation-floors.txt
 *   java scripts/ci/MutationFloors.java measure target/pit-reports/mutations.xml   floors three points below today
 * </pre>
 *
 * <p>Coverage counts lines a test ran; test strength counts the changes to them a test noticed, so a test with no
 * real assertion raises the first and not the second. {@code check} prints every package's numbers and exits 1 when
 * one is below its floor. A package with no floor is reported and does not fail. Like the coverage floors, they are
 * a ratchet: raise a package's floor when its tests get stronger, never lower one without saying why.
 */
public final class MutationFloors {

    /** PIT's statuses that count as caught. */
    private static final Set<String> DETECTED = Set.of("KILLED", "TIMED_OUT", "MEMORY_ERROR", "RUN_ERROR");

    /** One package's mutants: all of them, the ones a test ran over, and the ones a test caught. */
    record Score(int total, int covered, int detected) {
        double strength() {
            return covered == 0 ? 1.0 : (double) detected / covered;
        }
    }

    private MutationFloors() {}

    static Map<String, Score> scores(Path report) {
        var counts = new TreeMap<String, int[]>();
        try {
            var factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            NodeList mutations = factory.newDocumentBuilder().parse(report.toFile()).getElementsByTagName("mutation");
            for (int i = 0; i < mutations.getLength(); i++) {
                var mutation = (Element) mutations.item(i);
                String type = mutation.getElementsByTagName("mutatedClass").item(0).getTextContent().strip();
                int dot = type.lastIndexOf('.');
                String pkg = dot < 0 ? "" : type.substring(0, dot);
                String status = mutation.getAttribute("status");
                int[] c = counts.computeIfAbsent(pkg, k -> new int[3]);
                c[0]++;
                if (!status.equals("NO_COVERAGE")) {
                    c[1]++;
                }
                if (DETECTED.contains(status)) {
                    c[2]++;
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (Exception e) {
            throw new IllegalStateException("cannot read " + report + ": " + e.getMessage(), e);
        }
        var scores = new TreeMap<String, Score>();
        counts.forEach((pkg, c) -> scores.put(pkg, new Score(c[0], c[1], c[2])));
        return scores;
    }

    static Map<String, Double> floors(List<String> lines) {
        var floors = new TreeMap<String, Double>();
        for (String raw : lines) {
            String line = raw.strip();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            String[] parts = line.split("\\s+");
            if (parts.length != 2) {
                throw new IllegalArgumentException("expected `<package> <floor>`: " + line);
            }
            floors.put(parts[0], Double.parseDouble(parts[1]));
        }
        return floors;
    }

    /** The table, then the packages below their floor; the exit code: 1 when there is one. */
    static int check(Map<String, Score> scores, Map<String, Double> floors, PrintStream out) {
        out.printf(Locale.ROOT, "%-32s %8s %8s %8s %9s %6s%n", "package", "mutants", "covered", "caught", "strength", "floor");
        int failed = 0;
        for (var e : scores.entrySet()) {
            Score s = e.getValue();
            Double floor = floors.get(e.getKey());
            out.printf(Locale.ROOT, "%-32s %8d %8d %8d %8.1f%% %6s%n", e.getKey(), s.total(), s.covered(), s.detected(),
                    100 * s.strength(), floor == null ? "-" : String.format(Locale.ROOT, "%.0f%%", 100 * floor));
        }
        for (var e : floors.entrySet()) {
            Score s = scores.get(e.getKey());
            if (s == null) {
                out.println("::warning title=No mutants::" + e.getKey() + " has a floor but no mutants in this report");
            } else if (s.strength() + 1e-9 < e.getValue()) {
                failed++;
                out.printf(Locale.ROOT, "::error title=Mutation floor::%s test strength %.1f%% is below its floor %.0f%%:"
                        + " a change there is no longer caught by a test that was. The HTML report names each"
                        + " surviving mutant.%n", e.getKey(), 100 * s.strength(), 100 * e.getValue());
            }
        }
        return failed == 0 ? 0 : 1;
    }

    /** Floors three points below each package's strength today, rounded down to a whole percent. */
    static Map<String, Double> measure(Map<String, Score> scores) {
        var floors = new TreeMap<String, Double>();
        scores.forEach((pkg, s) -> floors.put(pkg, Math.max(0, Math.floor(100 * s.strength() - 3)) / 100));
        return floors;
    }

    public static void main(String[] args) throws IOException {
        if (args.length == 3 && args[0].equals("check")) {
            System.exit(check(scores(Path.of(args[1])), floors(Files.readAllLines(Path.of(args[2]))), System.out));
        } else if (args.length == 2 && args[0].equals("measure")) {
            measure(scores(Path.of(args[1])))
                    .forEach((pkg, f) -> System.out.printf(Locale.ROOT, "%s %.2f%n", pkg, f));
        } else {
            System.err.println("usage: MutationFloors check <mutations.xml> <floors.txt> | measure <mutations.xml>");
            System.exit(2);
        }
    }
}
