package com.editora.ui;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import javafx.application.Platform;

import com.editora.lsp.FakeLanguageServer;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspTestHooks;
import com.editora.lsp.SpringBootBeans;
import com.editora.lsp.SpringBootLive;
import com.editora.lsp.SpringBootServer;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Spring Boot server's bean index as the coordinator asks it (the Map's Spring layer, the {@code spring_*}
 * tools), the server a fake behind a real {@link LspManager}: the project's name from the server, then its beans;
 * why there are none; a question that may not start the server (the Map's); and the running app's live data.
 */
@Tag("fx")
class SpringBootIndexFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @TempDir
    Path work;

    private LspManager manager;
    private List<FakeLanguageServer> fakes;
    private Path project;
    private final Ops ops = new Ops();
    private SpringBootCoordinator coordinator;

    private final class Ops implements SpringBootCoordinator.Ops {
        boolean enabled = true;
        boolean trusted = true;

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
            return false;
        }

        @Override
        public void installServer() {}

        @Override
        public @Nullable Path projectRoot() {
            return project;
        }

        @Override
        public boolean trusted(Path folder) {
            return trusted;
        }

        @Override
        public void openAt(Path file, int line, int column) {}

        @Override
        public boolean addHttpRequest(String request) {
            return false;
        }

        @Override
        public void setToolWindowAvailable(boolean available) {}

        @Override
        public boolean isToolWindowOpen() {
            return false;
        }

        @Override
        public void toggleToolWindow() {}

        @Override
        public void editInEditor(
                Path file,
                java.util.function.Function<String, @Nullable String> edit,
                java.util.function.Consumer<Boolean> done) {
            done.accept(false);
        }
    }

    private static Object fixture(String name) throws Exception {
        try (InputStream in = LspTestHooks.class.getResourceAsStream(name)) {
            return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    @BeforeEach
    void setUp() throws Exception {
        project = Files.createDirectories(work.resolve("greeting"));
        Files.writeString(project.resolve("pom.xml"), "<artifactId>spring-boot-starter-parent</artifactId>");
        Object beans = fixture("spring-boot-beans.json");
        JsonObject live = ((JsonObject) fixture("spring-boot-live.json"));
        manager = new LspManager((f, d) -> {}, (t, m) -> {});
        fakes = LspTestHooks.useFakeSessionsWithRawRequests(
                manager, new org.eclipse.lsp4j.ServerCapabilities(), fake -> {
                    fake.executeCommandHandler = p -> switch (p.getCommand()) {
                        case SpringBootBeans.PROJECT_INFO -> JsonParser.parseString("{\"name\":\"greeting\"}");
                        case SpringBootLive.LIST -> JsonParser.parseString("[{\"processKey\":\"4242\"}]");
                        case SpringBootLive.GET ->
                            live.get(((JsonObject) p.getArguments().get(0))
                                    .get("endpoint")
                                    .getAsString());
                        default -> null;
                    };
                    fake.rawHandler = raw -> SpringBootBeans.REQUEST.equals(raw.method()) ? beans : null;
                });
        manager.configure(true, Map.of(SpringBootServer.SERVER_ID, "java -jar spring.jar"));
        FxTestSupport.runOnFx(() -> {
            coordinator = new SpringBootCoordinator(
                    new CoordinatorHostStub(), ops, Runnable::run, (delay, task) -> Platform.runLater(task));
        });
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTestSupport.runOnFx(manager::close);
    }

    private SpringBootCoordinator.Index index(@Nullable Path from, boolean start) throws Exception {
        CompletableFuture<SpringBootCoordinator.Index> f = new CompletableFuture<>();
        FxTestSupport.runOnFx(() -> coordinator.index(from, start, f::complete));
        return f.get(10, TimeUnit.SECONDS);
    }

    @Test
    void theServerNamesTheProjectAndItsBeansAreAskedByThatName() throws Exception {
        Path file = Files.createDirectories(project.resolve("src/main/java")).resolve("A.java");
        Files.writeString(file, "class A {}");
        SpringBootCoordinator.Index index = index(file, true);
        assertNull(index.problem(), index.problem());
        assertEquals(project.toAbsolutePath().normalize(), index.project());
        assertEquals(
                List.of("greetingApplication", "greetingService", "greetingController"),
                index.beans().stream().map(SpringBootBeans.Bean::name).toList());

        FakeLanguageServer fake = fakes.get(0);
        assertEquals(SpringBootBeans.PROJECT_INFO, fake.executedCommands.get(0).getCommand());
        assertEquals(
                List.of(LspManager.documentUri(project.toAbsolutePath().normalize())),
                fake.executedCommands.get(0).getArguments().stream()
                        .map(a -> a instanceof com.google.gson.JsonPrimitive p ? p.getAsString() : String.valueOf(a))
                        .toList());
        assertEquals(SpringBootBeans.REQUEST, fake.rawRequests.get(0).method());
        assertEquals(
                "{\"projectName\":\"greeting\"}",
                String.valueOf(fake.rawRequests.get(0).params()));

        // a server running for the project now: the Map's question, which starts none, is answered too
        assertTrue(FxTestSupport.callOnFx(
                () -> manager.projectServerRunning(project, SpringBootServer.PROPERTIES_LANGUAGE_ID)));
        assertEquals(3, index(project, false).beans().size());
        assertEquals(1, fakes.size(), "the one server");
    }

    /** A server that has not read the project yet names none: the answer is "waiting", which the Map's chip shows. */
    @Test
    void aServerThatDoesNotKnowTheProjectYetIsWaitedFor() throws Exception {
        assertFalse(index(project, true).waiting(), "the server knew it");
        fakes.get(0).executeCommandHandler = p -> null; // still reading the build
        SpringBootCoordinator.Index waiting = index(project, false);
        assertTrue(waiting.waiting());
        assertTrue(waiting.beans().isEmpty());
        assertEquals("The Spring Boot language server does not know this project yet.", waiting.problem());
    }

    @Test
    void theMapsQuestionStartsNoServer() throws Exception {
        SpringBootCoordinator.Index index = index(project, false);
        assertEquals("The Spring Boot language server is not running for this project.", index.problem());
        assertFalse(index.waiting(), "no server running: nothing to wait for");
        assertTrue(fakes.isEmpty());
    }

    @Test
    void withoutASpringBootProjectOrAServerItSaysWhy() throws Exception {
        ops.trusted = false;
        assertEquals(
                "The project folder is not trusted, so no language server runs for it.",
                index(project, true).problem());
        ops.trusted = true;
        ops.enabled = false;
        assertEquals(
                "The Spring Boot language server is switched off in Settings.",
                index(project, true).problem());
        assertTrue(fakes.isEmpty(), "no server started");

        ops.enabled = true;
        Files.writeString(project.resolve("pom.xml"), "<artifactId>quarkus-bom</artifactId>");
        SpringBootCoordinator.Index none = index(project, true);
        assertNull(none.project());
        assertTrue(none.problem().startsWith("Not a Spring Boot project"), none.problem());
    }

    /** The running app's mappings as read now, or null while it cannot be read. */
    private SpringBootCoordinator.@Nullable LiveRows liveOnce() {
        CompletableFuture<SpringBootCoordinator.LiveRows> once = new CompletableFuture<>();
        try {
            FxTestSupport.runOnFx(() -> coordinator.liveData(
                    SpringBootLive.Endpoint.MAPPINGS, once::complete, failed -> once.complete(null)));
            return once.get(5, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void theRunningAppsLiveDataIsReadOnceConnected() throws Exception {
        CompletableFuture<String> why = new CompletableFuture<>();
        FxTestSupport.runOnFx(() -> coordinator.liveData(SpringBootLive.Endpoint.BEANS, rows -> {}, why::complete));
        assertTrue(why.get(5, TimeUnit.SECONDS).startsWith("No Spring Boot app is running"));

        FxTestSupport.runOnFx(() -> coordinator.appStarted(project, 4242));
        com.editora.testkit.Await.until(() -> liveOnce() != null, "the app connected and read");
        SpringBootCoordinator.LiveRows got = liveOnce();
        assertEquals(4242, got.pid());
        assertFalse(got.rows().isEmpty());
        assertTrue(got.rows().get(0).contains("→"), got.rows().toString());
    }

    @Test
    void theServersIndexUpdateTellsTheMapOfTheProjectByItsName() throws Exception {
        java.util.List<Path> told = new java.util.concurrent.CopyOnWriteArrayList<>();
        FxTestSupport.runOnFx(() -> coordinator.setOnIndexUpdated(told::add));
        Path elsewhere = Files.createDirectories(work.resolve("elsewhere"));

        // Before any project was asked about by name: the window's project is told (the server has just started).
        project = elsewhere;
        FxTestSupport.runOnFx(() -> coordinator.indexUpdated(java.util.Set.of("greeting")));
        com.editora.testkit.Await.until(() -> !told.isEmpty(), "the window's project told");
        assertEquals(List.of(elsewhere), told);

        project = work.resolve("greeting");
        index(project, true); // the server names it "greeting"
        told.clear();
        FxTestSupport.runOnFx(() -> coordinator.indexUpdated(java.util.Set.of("greeting", "other")));
        com.editora.testkit.Await.until(() -> !told.isEmpty(), "the project told");
        assertEquals(List.of(project.toAbsolutePath().normalize()), told);
    }

    @Test
    void anUpdateOfAProjectTheWindowNeverAskedAboutTellsNoOne() throws Exception {
        java.util.List<Path> told = new java.util.concurrent.CopyOnWriteArrayList<>();
        FxTestSupport.runOnFx(() -> coordinator.setOnIndexUpdated(told::add));
        project = work.resolve("greeting");
        index(project, true); // the window's project, named "greeting" by the server

        FxTestSupport.runOnFx(() -> coordinator.indexUpdated(java.util.Set.of("other")));
        FxTestSupport.runOnFx(() -> {}); // after the gathered updates are passed on
        FxTestSupport.runOnFx(() -> {}); // after the gathered updates are passed on
        assertEquals(List.of(), told, "another project's index is not the window's");

        // A burst of updates of the window's project tells the Map once.
        FxTestSupport.runOnFx(() -> {
            coordinator.indexUpdated(java.util.Set.of("greeting"));
            coordinator.indexUpdated(java.util.Set.of("greeting"));
        });
        com.editora.testkit.Await.until(() -> !told.isEmpty(), "the project told");
        FxTestSupport.runOnFx(() -> {}); // after the gathered updates are passed on
        assertEquals(List.of(project.toAbsolutePath().normalize()), told);
    }
}
