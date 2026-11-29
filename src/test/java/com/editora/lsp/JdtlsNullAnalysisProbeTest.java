package com.editora.lsp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import com.editora.testkit.Await;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Opt-in (run with {@code -Dgroups=probe -Dlsp.probe=true}, {@code -Dlsp.probe.jdtls=PATH} for another server):
 * in a JSpecify {@code @NullMarked} project, jdtls's null analysis reports a real null contract violation but
 * not the "unchecked conversion" of every unannotated JDK value ({@code Path.of}, {@code System.out}), nor an
 * override of an unannotated library method. Those flooded a NullAway project with warnings IntelliJ and the
 * build never show (the r/java review, 2026-11-28).
 */
@Tag("probe")
class JdtlsNullAnalysisProbeTest {

    private static final String PACKAGE_INFO = """
            @NullMarked
            package demo;

            import org.jspecify.annotations.NullMarked;
            """;

    private static final String APP = """
            package demo;

            import java.io.PrintStream;
            import java.nio.file.Path;

            import org.jspecify.annotations.Nullable;

            public class App extends Base {
                Path home() {
                    return Path.of("x");
                }

                PrintStream out() {
                    return System.out;
                }

                @Override
                public void start(String stage) {}

                @Nullable String maybe() {
                    return null;
                }

                int length() {
                    return maybe().length();
                }

                String nothing() {
                    return null;
                }
            }
            """;

    /** An unannotated superclass, as JavaFX's {@code Application.start(Stage)} is. */
    private static final String BASE = """
            package lib;

            public class Base {
                public void start(String stage) {}
            }
            """;

    @Test
    void jspecifyProjectsGetRealNullWarningsWithoutTheJdkNoise() throws Exception {
        Assumptions.assumeTrue(Boolean.getBoolean("lsp.probe"), "opt-in: -Dlsp.probe=true");
        String jdtls = System.getProperty("lsp.probe.jdtls", "");
        Assumptions.assumeFalse(jdtls.isBlank(), "needs -Dlsp.probe.jdtls=PATH");
        Path root = Files.createTempDirectory("editora-jdtls-null-").toRealPath();
        Path project = Files.createDirectories(root.resolve("project"));
        Path demo = Files.createDirectories(project.resolve("src/main/java/demo"));
        Path lib = Files.createDirectories(project.resolve("src/main/java/lib"));
        Files.writeString(demo.resolve("package-info.java"), PACKAGE_INFO);
        Files.writeString(demo.resolve("App.java"), APP.replace("extends Base", "extends lib.Base"));
        Files.writeString(lib.resolve("Base.java"), BASE);
        Files.writeString(
                project.resolve("pom.xml"), """
                <project xmlns="http://maven.apache.org/POM/4.0.0"><modelVersion>4.0.0</modelVersion>
                <groupId>demo</groupId><artifactId>null-probe</artifactId><version>1</version>
                <properties><maven.compiler.release>%d</maven.compiler.release></properties>
                <dependencies><dependency><groupId>org.jspecify</groupId><artifactId>jspecify</artifactId>
                <version>1.0.0</version></dependency></dependencies></project>
                """.formatted(Runtime.version().feature()));
        String app = demo.resolve("App.java").toUri().toString();
        var diagnostics = new CopyOnWriteArrayList<PublishDiagnosticsParams>();
        var imported = new CountDownLatch(1);
        var s = new LanguageServerSession(
                new LspServerRegistry.ServerSpec(
                        "java", List.of(jdtls, "-data", root.resolve("data").toString()), List.of("pom.xml")),
                project,
                diagnostics::add,
                (type, message) -> {
                    if ("ProjectStatus".equals(type)) {
                        imported.countDown();
                    }
                },
                ServerInitOptions.javaInitOptions(List.of()));
        try {
            assertTrue(s.start());
            s.didOpen(app, "java", Files.readString(demo.resolve("App.java")));
            assertTrue(imported.await(120, TimeUnit.SECONDS), "the project imported");
            // The real violation is the signal that null analysis ran at all.
            assertTrue(
                    Await.holdsWithin(
                            () -> messages(diagnostics, app).stream()
                                    .anyMatch(m -> m.contains("Potential null pointer access")),
                            Duration.ofSeconds(60)),
                    "null analysis reports maybe().length(): " + messages(diagnostics, app));
            assertTrue(
                    messages(diagnostics, app).stream().anyMatch(m -> m.contains("Null type mismatch")),
                    "returning null from a @NonNull method is still reported: " + messages(diagnostics, app));
            List<String> noise = messages(diagnostics, app).stream()
                    .filter(m -> m.contains("unchecked conversion") || m.contains("Illegal redefinition"))
                    .toList();
            assertTrue(noise.isEmpty(), "no JDK/library null noise: " + noise);
        } finally {
            s.dispose();
        }
    }

    /** The latest diagnostics jdtls published for {@code uri}. */
    private static List<String> messages(List<PublishDiagnosticsParams> all, String uri) {
        PublishDiagnosticsParams latest = null;
        for (var p : List.copyOf(all)) {
            if (p.getUri().equals(uri)) {
                latest = p;
            }
        }
        if (latest == null) {
            return List.of();
        }
        return latest.getDiagnostics().stream()
                .map(d -> d.getMessage().isLeft()
                        ? d.getMessage().getLeft()
                        : d.getMessage().getRight().getValue())
                .toList();
    }
}
