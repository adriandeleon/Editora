package com.editora;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every Python package {@code full-tests.yml} installs into a probe's environment is pinned in
 * {@code .github/python/probe-constraints.txt}. The installs used to take whatever PyPI had that minute: on 2026-12-04
 * opentelemetry-api 1.46.0, which FastAPI requires, was out for four hours, FastAPI answered every request with a 500,
 * and both FastAPI probes of {@code PythonWebProbeFxTest} timed out in a run that changed nothing of theirs.
 */
@Tag("guard")
class ProbeEnvironmentPinsTest {

    private static final Path WORKFLOW = Path.of(".github/workflows/full-tests.yml");
    private static final String CONSTRAINTS_PATH = ".github/python/probe-constraints.txt";
    private static final Path CONSTRAINTS = Path.of(CONSTRAINTS_PATH);
    /** A venv's own pip installing packages: {@code "$HOME/.cache/editora/x-venv/bin/pip" install …}. */
    private static final Pattern VENV_INSTALL = Pattern.compile("/bin/pip\"?\\s+install\\s+(.*)$");

    private static final Pattern PIN = Pattern.compile("([A-Za-z0-9][A-Za-z0-9._-]*)==([A-Za-z0-9.+!-]+)");

    /** PEP 503's normal form of a distribution name: {@code Jinja2}, {@code jinja2} and {@code JINJA2} are one. */
    private static String normal(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("[-_.]+", "-");
    }

    private static Map<String, String> pins() throws Exception {
        assertTrue(Files.isRegularFile(CONSTRAINTS), "Run from the Maven project root; missing " + CONSTRAINTS);
        Map<String, String> pins = new HashMap<>();
        List<String> bad = new ArrayList<>();
        List<String> lines = Files.readAllLines(CONSTRAINTS);
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i).strip();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            Matcher m = PIN.matcher(line);
            if (m.matches()) {
                pins.put(normal(m.group(1)), m.group(2));
            } else {
                bad.add((i + 1) + ": " + line);
            }
        }
        assertTrue(bad.isEmpty(), () -> "Pin each package as name==version:\n" + String.join("\n", bad));
        return pins;
    }

    @Test
    void everyPackageAProbeEnvironmentInstallsIsPinned() throws Exception {
        Map<String, String> pins = pins();
        List<String> installs = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        List<String> lines = Files.readAllLines(WORKFLOW);
        for (int i = 0; i < lines.size(); i++) {
            Matcher m = VENV_INSTALL.matcher(lines.get(i).strip());
            if (!m.find()) {
                continue;
            }
            installs.add(lines.get(i).strip());
            String[] words = m.group(1).strip().split("\\s+");
            boolean constrained = false;
            for (int w = 0; w < words.length; w++) {
                String word = words[w];
                if (word.equals("-c") || word.equals("--constraint")) {
                    constrained |= w + 1 < words.length && words[w + 1].equals(CONSTRAINTS_PATH);
                    w++;
                } else if (!word.startsWith("-")) {
                    String name = word.replaceAll("[\\[<>=!~;].*", "");
                    if (!pins.containsKey(normal(name))) {
                        problems.add((i + 1) + ": " + name + " is not pinned in " + CONSTRAINTS_PATH);
                    }
                }
            }
            if (!constrained) {
                problems.add((i + 1) + ": installs without -c " + CONSTRAINTS_PATH + ": "
                        + lines.get(i).strip());
            }
        }
        assertFalse(installs.isEmpty(), "found no probe environment's pip install in " + WORKFLOW);
        assertTrue(problems.isEmpty(), () -> String.join("\n", problems));
    }
}
