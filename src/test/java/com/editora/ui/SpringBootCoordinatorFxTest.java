package com.editora.ui;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import com.editora.lsp.FakeLanguageServer;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspTestHooks;
import com.editora.lsp.SpringBootServer;
import com.editora.lsp.SpringBootStructure;
import com.editora.testkit.Await;
import com.google.gson.JsonParser;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Spring Boot tool window with its coordinator, the Spring Boot server a fake behind a real {@link LspManager}:
 * why there is nothing to show (no Spring Boot project, the server off, missing with Install, an untrusted folder),
 * the project's structure as the server gives it, a row opening its source, and a request mapping becoming an HTTP
 * Client request on the project's own port.
 */
@Tag("fx")
class SpringBootCoordinatorFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @TempDir
    Path work;

    private LspManager manager;
    private List<FakeLanguageServer> fakes;
    private Path project;
    private final FakeOps ops = new FakeOps();
    private final CoordinatorHostStub host = new CoordinatorHostStub() {
        @Override
        public void setStatus(@Nullable String message) {
            statuses.add(message);
        }
    };
    private final List<String> statuses = new CopyOnWriteArrayList<>();
    private SpringBootCoordinator coordinator;
    private SpringBootPanel panel;

    private final class FakeOps implements SpringBootCoordinator.Ops {
        boolean enabled = true;
        boolean missing;
        boolean trusted = true;

        @Nullable
        Path root;

        final List<String> opened = new CopyOnWriteArrayList<>();
        final List<String> requests = new CopyOnWriteArrayList<>();

        @Override
        public LspManager lspManager() {
            return manager;
        }

        @Override
        public boolean serverEnabled() {
            return enabled;
        }

        @Override
        public boolean serverMissing() {
            return missing;
        }

        @Override
        public void installServer() {}

        @Override
        public @Nullable Path projectRoot() {
            return root;
        }

        @Override
        public boolean trusted(Path folder) {
            return trusted;
        }

        @Override
        public void openAt(Path file, int line, int column) {
            opened.add(file + ":" + line + ":" + column);
        }

        @Override
        public boolean addHttpRequest(String request) {
            requests.add(request);
            return false;
        }

        @Override
        public void setToolWindowAvailable(boolean available) {}

        @Override
        public boolean isToolWindowOpen() {
            return true;
        }

        @Override
        public void toggleToolWindow() {}
    }

    private static Object structure() throws Exception {
        try (InputStream in = LspTestHooks.class.getResourceAsStream("spring-boot-structure.json")) {
            return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    @BeforeEach
    void setUp() throws Exception {
        project = Files.createDirectories(work.resolve("greeting"));
        Files.writeString(project.resolve("pom.xml"), "<artifactId>spring-boot-starter-parent</artifactId>");
        Path resources = Files.createDirectories(project.resolve("src/main/resources"));
        Files.writeString(resources.resolve("application.properties"), "server.port=9000\n");
        ops.root = project;
        Object answer = structure();
        manager = new LspManager((f, d) -> {}, (t, m) -> {});
        fakes = LspTestHooks.useFakeSessions(
                manager, new org.eclipse.lsp4j.ServerCapabilities(), fake -> fake.executeCommandHandler = p -> answer);
        manager.configure(true, Map.of(SpringBootServer.SERVER_ID, "java -jar spring.jar"));
        FxTestSupport.runOnFx(() -> {
            coordinator = new SpringBootCoordinator(host, ops, Runnable::run);
        });
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTestSupport.runOnFx(manager::close);
    }

    private static <T> T fx(java.util.concurrent.Callable<T> task) {
        try {
            return FxTestSupport.callOnFx(task);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Shows the tool window (which asks for the structure) and waits for what it settles on. */
    private void show() throws Exception {
        FxTestSupport.runOnFx(() -> panel = (SpringBootPanel) coordinator.panel());
        Await.until(
                () -> {
                    String m = fx(() -> panel.messageForTest());
                    return m == null || !m.equals(tr("springBoot.loading"));
                },
                "the tool window settled");
    }

    @Test
    void theProjectsStructureIsShownAndARowOpensItsSource() throws Exception {
        show();
        Await.until(() -> !fx(() -> panel.rowsForTest()).isEmpty(), "the tree shown");
        List<String> rows = FxTestSupport.callOnFx(() -> panel.rowsForTest());
        assertTrue(rows.contains("@/greeting -- GET") && rows.contains("c.e.g.GreetingService"), rows.toString());
        assertEquals(
                SpringBootStructure.COMMAND,
                fakes.get(0).executedCommands.get(0).getCommand());

        SpringBootStructure.Node mapping = SpringBootStructure.parse(structure())
                .get(0)
                .children()
                .get(0)
                .children()
                .get(0)
                .children()
                .get(0);
        FxTestSupport.runOnFx(() -> coordinator.open(mapping));
        assertEquals(
                List.of(mapping.file() + ":" + (mapping.line() + 1) + ":" + (mapping.character() + 1)), ops.opened);

        FxTestSupport.runOnFx(() -> coordinator.createHttpRequest(mapping));
        Await.until(() -> !ops.requests.isEmpty(), "the request added");
        assertEquals(List.of("GET http://localhost:9000/greeting"), ops.requests, "the project's own server.port");
    }

    private String settledMessage() throws Exception {
        show();
        return FxTestSupport.callOnFx(() -> panel.messageForTest());
    }

    @Test
    void withoutASpringBootProjectItSaysSo() throws Exception {
        Files.writeString(project.resolve("pom.xml"), "<artifactId>quarkus-bom</artifactId>");
        assertEquals(tr("springBoot.noProject"), settledMessage());
    }

    @Test
    void switchedOffItSaysWhereToTurnItOn() throws Exception {
        ops.enabled = false;
        assertEquals(tr("springBoot.disabled"), settledMessage());
        assertTrue(fakes.isEmpty(), "no server started");
    }

    @Test
    void missingItOffersInstall() throws Exception {
        ops.missing = true;
        assertEquals(tr("springBoot.missing"), settledMessage());
        assertTrue(FxTestSupport.callOnFx(() -> panel.installOfferedForTest()));
    }

    @Test
    void inAnUntrustedFolderNoServerStarts() throws Exception {
        ops.trusted = false;
        assertEquals(tr("springBoot.untrusted"), settledMessage());
        assertTrue(fakes.isEmpty(), "the server would read the project's build");
    }

    @Test
    void convertingNeedsASpringBootConfigurationFile() throws Exception {
        FxTestSupport.runOnFx(() -> coordinator.convert(true));
        assertEquals(tr("status.springBoot.notProperties"), statuses.get(statuses.size() - 1));
        assertEquals("application-dev.yml", SpringBootCoordinator.convertedName("application-dev.properties", true));
        assertEquals("application.properties", SpringBootCoordinator.convertedName("application.yaml", false));
        List<String> none = new ArrayList<>();
        assertEquals(none, ops.requests);
    }
}
