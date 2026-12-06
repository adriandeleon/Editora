package com.editora.lsp;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import com.editora.install.InstallCatalog;
import com.editora.testkit.Await;
import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.Hover;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Spring Boot server as Editora starts it ({@link InstallCatalog#SPRING_BOOT_LS_JAR}'s options, the project
 * folder from {@link SpringBootServer#withProjectDir}, Editora's own {@code workspace/configuration} answers) on
 * {@code samples/spring-boot}: key completion, hover and checks in {@code application.properties}, and checks in a
 * profile's {@code .yml} under its route id.
 *
 * <p>Opt-in, against a real server jar: {@code -Dgroups=probe -Dlsp.probe=true}, with the jar given by
 * {@code -Dlsp.probe.springBoot=PATH} or Editora's own install under {@code ~/.editora}. The sample's dependencies
 * must be in {@code ~/.m2} ({@code mvn -f samples/spring-boot/pom.xml compile}): the server reads their metadata.
 */
@Tag("probe")
class SpringBootServerProbeTest {

    private static final Path SAMPLE = Path.of("samples/spring-boot").toAbsolutePath();

    private static String serverJar() throws IOException {
        String chosen = System.getProperty("lsp.probe.springBoot", "");
        if (!chosen.isBlank()) {
            return chosen;
        }
        String home = System.getProperty("user.home");
        for (String config : List.of(".editora", ".editora-dev")) {
            Path dir = Path.of(home, config, "plugins/lsp/spring-boot");
            if (Files.isDirectory(dir)) {
                try (Stream<Path> files = Files.list(dir)) {
                    var jar = files.filter(f -> f.toString().endsWith(".jar")).findFirst();
                    if (jar.isPresent()) {
                        return jar.get().toString();
                    }
                }
            }
        }
        return "";
    }

    @Test
    void completesHoversAndChecksTheSamplesConfigurationFiles() throws Exception {
        Assumptions.assumeTrue(Boolean.getBoolean("lsp.probe"), "opt-in: -Dlsp.probe=true");
        String jar = serverJar();
        Assumptions.assumeFalse(jar.isBlank(), "needs the Spring Boot server's jar");
        Assumptions.assumeTrue(Files.isDirectory(SAMPLE), "runs from the repository root");

        List<String> argv =
                new ArrayList<>(List.of(ProcessHandle.current().info().command().orElse("java")));
        argv.addAll(InstallCatalog.SPRING_BOOT_LS_JAR.jvmOptions());
        argv.add("-jar");
        argv.add(jar);
        List<String> command = SpringBootServer.withProjectDir(argv, SAMPLE);
        var diagnostics = new CopyOnWriteArrayList<PublishDiagnosticsParams>();
        var s = new LanguageServerSession(
                new LspServerRegistry.ServerSpec(
                        SpringBootServer.SERVER_ID, command, LspServerRegistry.SPRING_BOOT_ROOT_MARKERS),
                SAMPLE,
                diagnostics::add,
                (type, message) -> {},
                null);
        try {
            assertTrue(s.start());
            Await.until(s::isInitialized, "the handshake", Duration.ofSeconds(120));

            Path resources = SAMPLE.resolve("src/main/resources");
            String props = resources.resolve("application.properties").toUri().toString();
            String yml = resources.resolve("application-dev.yml").toUri().toString();
            String propsText = Files.readString(resources.resolve("application.properties"));
            s.didOpen(props, SpringBootServer.PROPERTIES_LANGUAGE_ID, propsText);
            s.didOpen(
                    yml, SpringBootServer.YAML_LANGUAGE_ID, Files.readString(resources.resolve("application-dev.yml")));

            // The checks: an unknown key and a value of the wrong type in .properties, an unknown key in .yml.
            Await.until(
                    () -> messages(diagnostics, props).stream().anyMatch(m -> m.contains("server.greeting-banner"))
                            && messages(diagnostics, props).stream().anyMatch(m -> m.contains("'int'"))
                            && messages(diagnostics, yml).stream()
                                    .anyMatch(m -> m.contains("spring.application.title")),
                    "the sample's three mistakes reported",
                    Duration.ofSeconds(180));

            // Completion of a key being typed, on a line of its own after the file's text.
            String typed = propsText + "server.po";
            s.didChange(props, typed);
            int line = (int) typed.lines().count() - 1;
            var completion = s.completion(props, new Position(line, "server.po".length()))
                    .get(60, TimeUnit.SECONDS);
            List<CompletionItem> items = completion.isLeft()
                    ? completion.getLeft()
                    : completion.getRight().getItems();
            assertTrue(
                    items.stream().anyMatch(i -> "server.port".equals(i.getLabel())),
                    "server.port is offered: "
                            + items.stream()
                                    .map(CompletionItem::getLabel)
                                    .limit(10)
                                    .toList());

            // A Java file, opened as it is beside jdtls: Spring's request-mapping symbols, and completion of a
            // property key inside @Value("${…}").
            Path javaFile = SAMPLE.resolve("src/main/java/com/example/greeting/GreetingApplication.java");
            String javaUri = javaFile.toUri().toString();
            String javaText = Files.readString(javaFile).replace("${greeting.template:Hello, %s!}", "${server.po}");
            s.didOpen(javaUri, LspServerRegistry.protocolLanguageId(SpringBootServer.JAVA_LANGUAGE_ID), javaText);
            Await.until(
                    () -> {
                        try {
                            return String.valueOf(s.workspaceSymbol("@/").get(30, TimeUnit.SECONDS))
                                    .contains("@/greeting");
                        } catch (Exception e) {
                            return false;
                        }
                    },
                    "the /greeting mapping among the workspace symbols",
                    Duration.ofSeconds(120));
            List<String> javaLines = javaText.lines().toList();
            int valueLine = -1;
            for (int i = 0; i < javaLines.size(); i++) {
                if (javaLines.get(i).contains("${server.po}")) {
                    valueLine = i;
                }
            }
            int column = javaLines.get(valueLine).indexOf("server.po") + "server.po".length();
            var inValue = s.completion(javaUri, new Position(valueLine, column)).get(60, TimeUnit.SECONDS);
            List<CompletionItem> valueItems =
                    inValue.isLeft() ? inValue.getLeft() : inValue.getRight().getItems();
            assertTrue(
                    valueItems.stream().anyMatch(i -> "server.port".equals(i.getLabel())),
                    "@Value completes property keys: "
                            + valueItems.stream()
                                    .map(CompletionItem::getLabel)
                                    .limit(10)
                                    .toList());

            // Hover of a key: its type and description.
            int portLine = typed.lines().toList().indexOf("server.port=8080");
            Hover hover = s.hover(props, new Position(portLine, 3)).get(60, TimeUnit.SECONDS);
            String shown = hover == null ? "" : String.valueOf(hover.getContents());
            assertTrue(shown.contains("server.port") && shown.contains("Integer"), "the hover: " + shown);
        } finally {
            s.dispose();
        }
    }

    private static List<String> messages(List<PublishDiagnosticsParams> all, String uri) {
        List<String> out = new ArrayList<>();
        PublishDiagnosticsParams latest = null;
        for (var p : all) {
            if (p.getUri().equals(uri)) {
                latest = p;
            }
        }
        if (latest != null) {
            for (Diagnostic d : latest.getDiagnostics()) {
                out.add(d.getMessage().getLeft() == null ? "" : d.getMessage().getLeft());
            }
        }
        return out;
    }
}
