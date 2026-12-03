package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import javafx.application.Platform;

import com.editora.lsp.LspManager;
import com.editora.lsp.LspServerRegistry;
import com.editora.testkit.Await;
import com.editora.text.LanguageRegistry;
import com.editora.text.LspDiagnostic;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Opt-in probe of a diff's revision document ({@link RevisionDocument}) against the real language servers, the way
 * {@link DiffCodeIntel} uses it: the file is open as an editor has it, a revision of it is lent under its revision name
 * with other text, Show Hover and Go to Definition are asked on lines only the revision has (in the revision itself and
 * in another file of the project), and once the loan ends the file's own diagnostics carry nothing the revision caused.
 * Each server is skipped when it is not on the PATH.
 *
 * <p>Locally: {@code ./mvnw test -Dtest=RevisionDocumentServersProbeFxTest -Dgroups=probe -Dlsp.probe=true}.
 */
@Tag("probe")
@Tag("fx")
class RevisionDocumentServersProbeFxTest {

    private static final Duration READY = Duration.ofSeconds(120);

    @TempDir
    Path dir;

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @Test
    void java() throws Exception {
        probe(new Case(
                "java",
                Map.of("pom.xml", """
                        <project><modelVersion>4.0.0</modelVersion><groupId>demo</groupId><artifactId>rev</artifactId>
                        <version>1</version><properties><maven.compiler.release>21</maven.compiler.release></properties>
                        </project>
                        """, "src/main/java/demo/Util.java", """
                        package demo;

                        public class Util {
                            public static String greet(String who) {
                                return "hi " + who;
                            }
                        }
                        """),
                "src/main/java/demo/App.java",
                """
                package demo;

                public class App {
                    int now() {
                        return Util.greet("y").length();
                    }
                }
                """,
                """
                package demo;

                public class App {
                    int earlier() {
                        return helper() + Util.greet("x").length();
                    }

                    int helper() {
                        return 2;
                    }
                }
                """,
                "helper",
                "greet",
                "src/main/java/demo/Util.java"));
    }

    @Test
    void python() throws Exception {
        probe(new Case(
                "python",
                Map.of("pyproject.toml", "[project]\nname = \"rev\"\nversion = \"1\"\n", "util.py", """
                        def greet(who: str) -> str:
                            return "hi " + who
                        """),
                "app.py",
                """
                from util import greet


                def now() -> int:
                    return len(greet("y"))
                """,
                """
                from util import greet


                def earlier() -> int:
                    return helper() + len(greet("x"))


                def helper() -> int:
                    return 2
                """,
                "helper",
                "greet",
                "util.py"));
    }

    @Test
    void typescript() throws Exception {
        probe(new Case(
                "typescript",
                Map.of(
                        "package.json",
                        "{\"name\":\"rev\",\"version\":\"1.0.0\",\"type\":\"module\"}\n",
                        "tsconfig.json",
                        "{\"compilerOptions\":{\"strict\":true,\"module\":\"nodenext\"}}\n",
                        "util.ts",
                        """
                        export function greet(who: string): string {
                          return "hi " + who;
                        }
                        """),
                "app.ts",
                """
                import { greet } from "./util.js";

                export function now(): number {
                  return greet("y").length;
                }
                """,
                """
                import { greet } from "./util.js";

                export function earlier(): number {
                  return helper() + greet("x").length;
                }

                function helper(): number {
                  return 2;
                }
                """,
                "helper",
                "greet",
                "util.ts"));
    }

    @Test
    void go() throws Exception {
        probe(new Case(
                "go",
                Map.of("go.mod", "module demo\n\ngo 1.22\n", "util.go", """
                        package main

                        func greet(who string) string {
                        	return "hi " + who
                        }
                        """),
                "app.go",
                """
                package main

                func now() int {
                	return len(greet("y"))
                }

                func main() {
                	_ = now()
                }
                """,
                """
                package main

                func earlier() int {
                	return helper() + len(greet("x"))
                }

                func helper() int {
                	return 2
                }

                func main() {
                	_ = earlier()
                }
                """,
                "helper",
                "greet",
                "util.go"));
    }

    @Test
    void rust() throws Exception {
        probe(new Case(
                "rust",
                Map.of(
                        "Cargo.toml",
                        "[package]\nname = \"rev\"\nversion = \"0.1.0\"\nedition = \"2021\"\n",
                        "src/util.rs",
                        """
                        pub fn greet(who: &str) -> String {
                            format!("hi {who}")
                        }
                        """),
                "src/main.rs",
                """
                mod util;

                fn now() -> usize {
                    util::greet("y").len()
                }

                fn main() {
                    let _ = now();
                }
                """,
                """
                mod util;

                fn earlier() -> usize {
                    helper() + util::greet("x").len()
                }

                fn helper() -> usize {
                    2
                }

                fn main() {
                    let _ = earlier();
                }
                """,
                "helper",
                "greet",
                "src/util.rs"));
    }

    /**
     * One language's project: its other files, the file and its text now, a revision's text, and the two names asked
     * about on the revision's calling line: one the revision declares, one {@code otherFile} declares.
     */
    private record Case(
            String language,
            Map<String, String> files,
            String file,
            String now,
            String revision,
            String own,
            String other,
            String otherFile) {}

    private void probe(Case c) throws Exception {
        assumeTrue(Boolean.getBoolean("lsp.probe"), "opt-in: -Dlsp.probe=true");
        String serverId = LspServerRegistry.serverIdFor(c.language());
        assumeTrue(serverId != null, "no server for " + c.language());
        Path root = Files.createDirectories(dir.resolve("project"));
        for (var e : new LinkedHashMap<>(c.files()).entrySet()) {
            Path p = root.resolve(e.getKey());
            Files.createDirectories(p.getParent());
            Files.writeString(p, e.getValue());
        }
        Path file = root.resolve(c.file());
        Files.createDirectories(file.getParent());
        Files.writeString(file, c.now());
        Path document = RevisionDocument.documentFor(file, c.revision());
        assertTrue(document != null, "a revision document for " + file);

        StringBuffer log = new StringBuffer();
        Map<Path, List<LspDiagnostic>> published = new java.util.concurrent.ConcurrentHashMap<>();
        LspManager manager = new LspManager(
                (f, d) -> {
                    published.put(f, d == null ? List.of() : d);
                    log.append("diagnostics ")
                            .append(f.getFileName())
                            .append(": ")
                            .append(d)
                            .append('\n');
                },
                (type, message) -> log.append(type).append(": ").append(message).append('\n'));
        CompletableFuture<String> failed = new CompletableFuture<>();
        manager.setOnStartFailed((id, r) -> failed.complete("start failed: " + id));
        manager.setOnSessionCrashed((id, r) -> failed.complete("crashed: " + id));
        try {
            manager.setFolderTrust(folder -> folder.startsWith(dir)); // its build is imported, as in a trusted folder
            manager.setJdtlsWorkspaceBase(Files.createDirectories(dir.resolve("jdtls-workspaces")));
            manager.configure(true, Map.of());
            String routeLanguage =
                    LanguageRegistry.forFileName(file.getFileName().toString());
            fx(() -> {
                manager.openDocument(file, root, routeLanguage, c.now());
                return null;
            });
            // Ready: from the file itself, Go to Definition reaches the other file (a project imported, a package
            // loaded), so what the revision gets is not a server still starting.
            Path otherFile = root.resolve(c.otherFile());
            int nowLine = lineOf(c.now(), c.other() + "(");
            int nowCol = c.now().lines().toList().get(nowLine).indexOf(c.other() + "(");
            boolean ready = Await.holdsWithin(
                    () -> {
                        assumeTrue(!failed.isDone(), () -> failed.getNow("") + "\n" + log);
                        try {
                            return definition(manager, file, nowLine, nowCol).stream()
                                    .anyMatch(t ->
                                            t.file() != null && real(t.file()).equals(real(otherFile)));
                        } catch (Exception e) {
                            return false;
                        }
                    },
                    READY);
            assumeTrue(ready, () -> c.language() + " server never answered for the file itself:\n" + log);

            List<String> rev = c.revision().lines().toList();
            int call = lineOf(c.revision(), c.own() + "()");
            int ownCol = rev.get(call).indexOf(c.own());
            int otherCol = rev.get(call).indexOf(c.other());
            int declared = lastLineOf(c.revision(), c.own());

            // As DiffCodeIntel lends it, shows its hover, and goes to a definition its server finds no place for.
            Runnable loan = fx(() -> manager.lendDocument(document, RevisionDocument.lentText(file, c.revision())));
            assertTrue(loan != null, "the running server takes the loan");
            String hover;
            List<LspManager.Target> toOwn;
            List<LspManager.Target> toOther;
            try {
                String answer = hover(manager, document, call, ownCol, Duration.ofSeconds(30));
                hover = answer == null ? null : RevisionDocument.shownHover(file, answer);
                toOwn = revisionDefinition(manager, document, c.revision(), call, ownCol);
                toOther = revisionDefinition(manager, document, c.revision(), call, otherCol);
            } finally {
                fx(() -> {
                    loan.run();
                    return null;
                });
            }
            System.out.println("[" + c.language() + "] hover on " + c.own() + ": " + hover);
            System.out.println("[" + c.language() + "] definition of " + c.own() + ": " + toOwn);
            System.out.println("[" + c.language() + "] definition of " + c.other() + ": " + toOther);
            System.out.println("[" + c.language() + "] revision document: " + document);

            assertTrue(
                    hover != null && hover.contains(c.own()),
                    c.language() + ": the hover of the revision's own " + c.own() + ": " + hover + "\n" + log);
            assertTrue(
                    toOwn.stream()
                            .anyMatch(t -> t.file() != null
                                    && DiffCodeIntel.sameDocument(t.file(), document)
                                    && t.line() == declared),
                    c.language() + ": " + c.own() + " is declared on the revision's line " + declared + ": " + toOwn
                            + "\n" + log);
            assertTrue(
                    toOther.stream()
                            .anyMatch(t -> t.file() != null && real(t.file()).equals(real(otherFile))),
                    c.language() + ": " + c.other() + " is declared in " + c.otherFile() + ": " + toOther + "\n" + log);

            // After the loan the file's own problems are its own: nothing the revision declared twice stays on it.
            boolean clean = Await.holdsWithin(
                    () -> fxNow(() -> manager.diagnosticsOf(file)).stream()
                            .noneMatch(RevisionDocumentServersProbeFxTest::error),
                    Duration.ofSeconds(20));
            System.out.println(
                    "[" + c.language() + "] file diagnostics after the loan: " + fx(() -> manager.diagnosticsOf(file)));
            assertTrue(
                    clean,
                    c.language() + ": the file's diagnostics after the loan: " + fx(() -> manager.diagnosticsOf(file))
                            + "\n" + log);
            assertTrue(
                    fx(() -> manager.diagnosticsOf(document)).isEmpty(),
                    "the revision's diagnostics are forgotten with its loan");
        } finally {
            manager.close();
        }
    }

    private static boolean error(LspDiagnostic d) {
        return d.severity() == LspDiagnostic.Severity.ERROR;
    }

    /**
     * The server's hover, asked again until it says something or {@code wait} passes: right after the loan's didOpen,
     * jdtls may still be building and answer an empty hover, as an editor's hover would show nothing until the next.
     */
    private static String hover(LspManager m, Path file, int line, int col, Duration wait) throws InterruptedException {
        long deadline = System.nanoTime() + wait.toNanos();
        String[] last = {null};
        boolean answered = Await.holdsWithin(
                () -> {
                    long left = deadline - System.nanoTime();
                    if (left <= 0) {
                        return false;
                    }
                    last[0] = hoverOnce(m, file, line, col, Duration.ofNanos(left));
                    return last[0] != null && !last[0].isBlank();
                },
                wait);
        if (!answered) { // the caller asserts on the hover, with the server's log
            System.out.println("no hover within " + wait + "; the last answer: " + last[0]);
        }
        return last[0];
    }

    private static String hoverOnce(LspManager m, Path file, int line, int col, Duration wait) {
        CompletableFuture<String> got = new CompletableFuture<>();
        Platform.runLater(() -> m.hoverAt(file, null, line, col, got::complete, why -> got.complete(null)));
        try {
            return got.get(wait.toMillis(), TimeUnit.MILLISECONDS);
        } catch (Exception e) {
            return null;
        }
    }

    /** As {@code DiffCodeIntel.definition} on a revision line: the server's answer, else the revision's outline. */
    private static List<LspManager.Target> revisionDefinition(
            LspManager m, Path document, String text, int line, int col) throws Exception {
        List<LspManager.Target> targets = definition(m, document, line, col);
        String name = RevisionDocument.identifierAt(text, line, col);
        if (!targets.isEmpty() || name == null) {
            return targets;
        }
        CompletableFuture<List<com.editora.lsp.SymbolNode>> symbols = new CompletableFuture<>();
        Platform.runLater(() -> m.documentSymbols(document, symbols::complete));
        int[] at = RevisionDocument.declaredIn(symbols.get(30, TimeUnit.SECONDS), name, text);
        System.out.println("  (from the revision's outline: " + name + " at " + java.util.Arrays.toString(at) + ")");
        return at == null ? List.of() : List.of(new LspManager.Target(document, at[0], at[1]));
    }

    private static List<LspManager.Target> definition(LspManager m, Path file, int line, int col) throws Exception {
        CompletableFuture<List<LspManager.Target>> got = new CompletableFuture<>();
        Platform.runLater(() -> m.definition(file, line, col, got::complete, why -> got.complete(List.of())));
        return got.get(30, TimeUnit.SECONDS);
    }

    private static int lineOf(String text, String needle) {
        List<String> lines = text.lines().toList();
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).contains(needle)) {
                return i;
            }
        }
        throw new AssertionError(needle);
    }

    private static int lastLineOf(String text, String name) {
        List<String> lines = text.lines().toList();
        for (int i = lines.size() - 1; i >= 0; i--) {
            if (lines.get(i).contains(name)) {
                return i;
            }
        }
        throw new AssertionError(name);
    }

    private static Path real(Path p) {
        try {
            return p.toRealPath();
        } catch (java.io.IOException e) {
            return p.toAbsolutePath().normalize();
        }
    }

    private static <T> T fxNow(Supplier<T> on) {
        try {
            return fx(on);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static <T> T fx(Supplier<T> on) throws Exception {
        if (Platform.isFxApplicationThread()) {
            return on.get();
        }
        CompletableFuture<T> got = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                got.complete(on.get());
            } catch (Throwable t) {
                got.completeExceptionally(t);
            }
        });
        return got.get(30, TimeUnit.SECONDS);
    }
}
