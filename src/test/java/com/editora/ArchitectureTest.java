package com.editora;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Architecture rules checked with <a href="https://www.archunit.org/">ArchUnit</a> against the compiled classes in
 * {@code target/classes}. Reading bytecode rather than source sees the dependencies no import line names: a nested
 * type, a fully qualified name, the return type of a method chain. (A compile-time constant is the exception: javac
 * inlines it and leaves no trace.)
 *
 * <p>The text-scanning guards ({@link PackageDependencyTest}, {@link StackedJavadocTest}, …) stay text scans: they
 * check comments, string literals and test code, which bytecode does not keep.
 */
@Tag("guard")
class ArchitectureTest {

    private static final Path CLASSES = Path.of("target/classes");

    /** Every edge between two top-level packages that today lies on a dependency cycle; see {@link #cycleEdges}. */
    private static final String CYCLE_EDGES = "package-cycle-edges.txt";

    /** Classes directly in {@code com.editora} ({@code App}, {@code Launcher}, …) form one node of their own. */
    static final String ROOT = "(root)";

    private static JavaClasses classes;

    private static synchronized JavaClasses classes() {
        if (classes == null) {
            assertTrue(
                    Files.isDirectory(CLASSES.resolve("com/editora")), "Run from the Maven project root after compile");
            classes = new ClassFileImporter().importPath(CLASSES);
        }
        return classes;
    }

    /** One dependency between two top-level {@code com.editora} packages. */
    record Edge(String from, String to) implements Comparable<Edge> {

        static Edge parse(String line) {
            String[] parts = line.split("->");
            assertEquals(2, parts.length, () -> "expected 'from -> to', got: " + line);
            return new Edge(parts[0].strip(), parts[1].strip());
        }

        @Override
        public int compareTo(Edge other) {
            int c = from.compareTo(other.from);
            return c != 0 ? c : to.compareTo(other.to);
        }

        @Override
        public String toString() {
            return from + " -> " + to;
        }
    }

    /**
     * The top-level package under {@code com.editora} that {@code packageName} belongs to: {@code editor} for
     * {@code com.editora.editor.render}, {@link #ROOT} for {@code com.editora} itself, {@code ""} for anything else.
     */
    static String topLevel(String packageName) {
        if (packageName.equals("com.editora")) {
            return ROOT;
        }
        if (!packageName.startsWith("com.editora.")) {
            return "";
        }
        String rest = packageName.substring("com.editora.".length());
        int dot = rest.indexOf('.');
        return dot < 0 ? rest : rest.substring(0, dot);
    }

    /** Each edge between two different top-level packages, with one class-level dependency behind it as an example. */
    static Map<Edge, Dependency> packageEdges(JavaClasses imported) {
        Map<Edge, Dependency> edges = new TreeMap<>();
        for (JavaClass origin : imported) {
            String from = topLevel(origin.getPackageName());
            if (from.isEmpty()) {
                continue;
            }
            for (Dependency dependency : origin.getDirectDependenciesFromSelf()) {
                String to = topLevel(
                        dependency.getTargetClass().getBaseComponentType().getPackageName());
                if (!to.isEmpty() && !to.equals(from)) {
                    edges.putIfAbsent(new Edge(from, to), dependency);
                }
            }
        }
        return edges;
    }

    /**
     * The edges whose two ends depend on each other, directly or through other packages: both lie in the same
     * strongly connected component (Tarjan's algorithm).
     *
     * <p>This, not ArchUnit's {@code slices().should().beFreeOfCycles()} frozen with {@code FreezingArchRule}, is the
     * ratchet because Editora's packages are one large tangle today: that rule enumerates individual cycles and stops
     * at 100, so which cycles it reports — and so the frozen baseline — shifts with unrelated changes. A set of edges
     * is stable: an edge is either on a cycle or not.
     */
    static Set<Edge> cycleEdges(Set<Edge> edges) {
        Map<String, List<String>> graph = new TreeMap<>();
        for (Edge e : edges) {
            graph.computeIfAbsent(e.from(), k -> new ArrayList<>()).add(e.to());
            graph.computeIfAbsent(e.to(), k -> new ArrayList<>());
        }
        Map<String, Integer> component = new StrongComponents(graph).run();
        Set<Edge> onCycle = new TreeSet<>();
        for (Edge e : edges) {
            if (Objects.equals(component.get(e.from()), component.get(e.to()))) {
                onCycle.add(e);
            }
        }
        return onCycle;
    }

    /** Iterative Tarjan, so a deep graph cannot overflow the stack. */
    private static final class StrongComponents {
        private final Map<String, List<String>> graph;
        private final Map<String, Integer> index = new HashMap<>();
        private final Map<String, Integer> low = new HashMap<>();
        private final Map<String, Integer> component = new HashMap<>();
        private final Deque<String> stack = new ArrayDeque<>();
        private final Set<String> onStack = new TreeSet<>();
        private int next;
        private int components;

        StrongComponents(Map<String, List<String>> graph) {
            this.graph = graph;
        }

        Map<String, Integer> run() {
            for (String node : graph.keySet()) {
                if (!index.containsKey(node)) {
                    visit(node);
                }
            }
            return component;
        }

        private void visit(String root) {
            Deque<Map.Entry<String, Integer>> work = new ArrayDeque<>();
            enter(root);
            work.push(Map.entry(root, 0));
            while (!work.isEmpty()) {
                var frame = work.pop();
                String node = frame.getKey();
                List<String> successors = graph.get(node);
                int i = frame.getValue();
                if (i < successors.size()) {
                    work.push(Map.entry(node, i + 1));
                    String next = successors.get(i);
                    if (!index.containsKey(next)) {
                        enter(next);
                        work.push(Map.entry(next, 0));
                    } else if (onStack.contains(next)) {
                        low.put(node, Math.min(low.get(node), index.get(next)));
                    }
                    continue;
                }
                if (low.get(node).equals(index.get(node))) {
                    String member;
                    do {
                        member = stack.pop();
                        onStack.remove(member);
                        component.put(member, components);
                    } while (!member.equals(node));
                    components++;
                }
                if (!work.isEmpty()) {
                    String parent = work.peek().getKey();
                    low.put(parent, Math.min(low.get(parent), low.get(node)));
                }
            }
        }

        private void enter(String node) {
            index.put(node, next);
            low.put(node, next);
            next++;
            stack.push(node);
            onStack.add(node);
        }
    }

    private static List<String> allowedCycleEdgeLines() throws IOException {
        try (InputStream in = ArchitectureTest.class.getResourceAsStream(CYCLE_EDGES)) {
            assertNotNull(in, CYCLE_EDGES + " is missing from src/test/resources/com/editora");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8)
                    .lines()
                    .map(String::strip)
                    .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                    .toList();
        }
    }

    /**
     * No new dependency may close a cycle between top-level packages. The packages that already depend on each other
     * are listed in {@code package-cycle-edges.txt}, a <b>ratchet, not a design</b>, like {@link PackageDependencyTest}:
     * it records today's tangle so that it can only shrink. When a change removes an edge, delete its line so it stays
     * removed (a stale line is not an error — parallel changes must be able to drop an edge without touching the file —
     * but it no longer protects anything).
     */
    @Test
    void noNewDependencyClosesAPackageCycle() throws IOException {
        Set<Edge> allowed = new TreeSet<>();
        for (String line : allowedCycleEdgeLines()) {
            allowed.add(Edge.parse(line));
        }
        Map<Edge, Dependency> edges = packageEdges(classes());
        List<String> added = new ArrayList<>();
        for (Edge edge : cycleEdges(edges.keySet())) {
            if (!allowed.contains(edge)) {
                added.add(edge + "    e.g. " + edges.get(edge).getDescription());
            }
        }
        assertTrue(
                added.isEmpty(),
                () -> "These package dependencies are part of a dependency cycle:\n  " + String.join("\n  ", added)
                        + "\nBreak the cycle (inject a Supplier/Consumer/small interface, or move the shared type"
                        + " down into the package both use). If the edge is genuinely right, add its line to"
                        + " src/test/resources/com/editora/" + CYCLE_EDGES
                        + " in the same change and say why in the review.");
    }

    @Test
    void theCycleEdgeListIsSortedWithoutDuplicates() throws IOException {
        List<String> lines = allowedCycleEdgeLines();
        List<String> canonical = lines.stream()
                .map(Edge::parse)
                .distinct()
                .sorted()
                .map(Edge::toString)
                .toList();
        assertEquals(canonical, lines, CYCLE_EDGES + " must be sorted, one 'from -> to' per line, no duplicates");
    }

    @Test
    void cycleEdgesAreTheEdgesInsideAStronglyConnectedComponent() {
        Set<Edge> edges = Set.of(
                new Edge("a", "b"),
                new Edge("b", "c"),
                new Edge("c", "a"), // a cycle of three
                new Edge("c", "d"), // leaves the cycle
                new Edge("d", "e"),
                new Edge("e", "d")); // a second, separate cycle
        assertEquals(
                Set.of(
                        new Edge("a", "b"),
                        new Edge("b", "c"),
                        new Edge("c", "a"),
                        new Edge("d", "e"),
                        new Edge("e", "d")),
                cycleEdges(edges));
        assertEquals("editor", topLevel("com.editora.editor.render"));
        assertEquals(ROOT, topLevel("com.editora"));
        assertEquals("", topLevel("com.editorax"));
    }

    /** Classes outside lsp and dap that read jdtls's and lemminx's replies, or relay LSP4J items to collab guests. */
    private static final Set<String> GSON_ALLOWED_CLASSES = Set.of(
            "com.editora.install.JvmLspSmoke",
            "com.editora.ui.LspRefactorings",
            "com.editora.ui.CollabLanguage",
            "com.editora.ui.XmlLspActions");

    /**
     * Editora reads its own JSON with Jackson. Gson is on the module path because LSP4J speaks it, so it belongs only
     * where LSP and DAP payloads arrive as Gson trees; anywhere else it is a second JSON library doing the same job
     * (the r/java review, 2026-11-28, found {@code docker inspect} parsed with Gson).
     */
    @Test
    void gsonIsUsedOnlyForLanguageServerAndDebugAdapterPayloads() {
        DescribedPredicate<JavaClass> allowedOutsideLspAndDap = DescribedPredicate.describe(
                "are not one of " + GSON_ALLOWED_CLASSES,
                c -> !GSON_ALLOWED_CLASSES.contains(c.getName().split("\\$", 2)[0]));
        noClasses()
                .that()
                .resideOutsideOfPackages("com.editora.lsp..", "com.editora.dap..")
                .and(allowedOutsideLspAndDap)
                .should()
                .dependOnClassesThat()
                .resideInAPackage("com.google.gson..")
                .because("Editora reads its own JSON with Jackson; Gson is only for LSP4J's payloads")
                .check(classes());
    }
}
