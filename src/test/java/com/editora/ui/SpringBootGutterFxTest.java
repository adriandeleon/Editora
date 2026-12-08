package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;

import com.editora.editor.EditorBuffer;
import com.editora.editor.PluginMarkup;
import com.editora.lsp.FakeLanguageServer;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspTestHooks;
import com.editora.lsp.SpringBootBeans;
import com.editora.lsp.SpringBootServer;
import com.editora.testkit.Await;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Spring beans and request mappings marked in a Java file's gutter from the Spring Boot server's bean index (U15),
 * the server a fake behind a real {@link LspManager}: a leaf on the bean, a globe on each mapping; the globe's click
 * adds a request to the HTTP Client, the leaf's lists where the bean is wired and opens the pick; the marks follow
 * the server's index updates; and nothing is asked while the server does not serve the file.
 */
@Tag("fx")
class SpringBootGutterFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @TempDir
    Path work;

    private LspManager manager;
    private List<FakeLanguageServer> fakes;
    private Path project;
    private Path controllerFile;
    private Path serviceFile;
    private final AtomicReference<JsonElement> beans = new AtomicReference<>();
    private final List<String> httpRequests = new CopyOnWriteArrayList<>();
    private final List<String> opened = new CopyOnWriteArrayList<>();
    private final List<String> picked = new CopyOnWriteArrayList<>();
    private boolean served = true;
    private EditorBuffer buffer;
    private SpringBootCoordinator coordinator;
    private SpringBootGutter gutter;

    private static final String CONTROLLER = """
            package demo;

            import org.springframework.web.bind.annotation.*;

            @RestController
            @RequestMapping("/orders")
            public class OrderController {

                private final OrderService service;

                OrderController(OrderService service) { this.service = service; }

                @GetMapping
                public String list() { return service.all(); }
            }
            """;

    private final class Ops implements SpringBootCoordinator.Ops {
        @Override
        public LspManager lspManager() {
            return manager;
        }

        @Override
        public boolean serverEnabled() {
            return true;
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
            return true;
        }

        @Override
        public void openAt(Path file, int line, int column) {}

        @Override
        public boolean addHttpRequest(String request) {
            httpRequests.add(request);
            return true;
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

    private final class Host extends CoordinatorHostStub {
        @Override
        public EditorBuffer activeBuffer() {
            return buffer;
        }

        @Override
        public void forEachBuffer(Consumer<EditorBuffer> action) {
            if (buffer != null) {
                action.accept(buffer);
            }
        }
    }

    /** The index: the controller (line 6) with its GET mapping (line 13), injecting the service (line 4). */
    private JsonElement index(boolean withController) {
        String c = LspManager.documentUri(controllerFile);
        String s = LspManager.documentUri(serviceFile);
        String controller = """
                {"name": "orderController", "type": "demo.OrderController",
                 "location": {"uri": "%s", "range": {"start": {"line": 6, "character": 13}}},
                 "annotations": [{"annotationName": "RestController"}],
                 "injectionPoints": [{"name": "service", "type": "demo.OrderService",
                   "location": {"uri": "%s", "range": {"start": {"line": 8, "character": 25}}}}],
                 "children": [{"path": "/orders", "httpMethods": ["GET"],
                   "methodSignature": "demo.OrderController.list() : String",
                   "range": {"start": {"line": 13, "character": 4}}}]}""".formatted(c, c);
        String service = """
                {"name": "orderService", "type": "demo.OrderService",
                 "location": {"uri": "%s", "range": {"start": {"line": 4, "character": 13}}},
                 "annotations": [{"annotationName": "Service"}]}""".formatted(s);
        return JsonParser.parseString("[" + (withController ? controller + "," : "") + service + "]");
    }

    @BeforeEach
    void setUp() throws Exception {
        project = Files.createDirectories(work.resolve("demo"));
        Files.writeString(project.resolve("pom.xml"), "<artifactId>spring-boot-starter-parent</artifactId>");
        Path src = Files.createDirectories(project.resolve("src/main/java/demo"));
        controllerFile = Files.writeString(src.resolve("OrderController.java"), CONTROLLER);
        serviceFile = Files.writeString(src.resolve("OrderService.java"), "package demo;\n");
        beans.set(index(true));
        manager = new LspManager((f, d) -> {}, (t, m) -> {});
        fakes = LspTestHooks.useFakeSessionsWithRawRequests(
                manager, new org.eclipse.lsp4j.ServerCapabilities(), fake -> {
                    fake.executeCommandHandler = p -> SpringBootBeans.PROJECT_INFO.equals(p.getCommand())
                            ? JsonParser.parseString("{\"name\":\"demo\"}")
                            : null;
                    fake.rawHandler = raw -> SpringBootBeans.REQUEST.equals(raw.method()) ? beans.get() : null;
                });
        manager.configure(true, Map.of(SpringBootServer.SERVER_ID, "java -jar spring.jar"));
        FxTestSupport.runOnFx(() -> {
            Host host = new Host();
            coordinator =
                    new SpringBootCoordinator(host, new Ops(), Runnable::run, (delay, task) -> Platform.runLater(task));
            gutter = new SpringBootGutter(host, coordinator, new SpringBootGutter.Ops() {
                @Override
                public boolean springServed(Path file) {
                    return served;
                }

                @Override
                public void openAt(Path file, int line, int column) {
                    opened.add(file.getFileName() + ":" + line);
                }

                @Override
                public void pick(
                        String title,
                        List<SpringBootGutterMarks.Link> links,
                        Consumer<SpringBootGutterMarks.Link> chosen) {
                    picked.add(title);
                    links.forEach(l -> picked.add(SpringBootGutter.label(l) + " — " + SpringBootGutter.detail(l)));
                    chosen.accept(links.get(0));
                }
            });
            buffer = new EditorBuffer();
            buffer.setPath(controllerFile);
            buffer.setContent(CONTROLLER);
        });
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTestSupport.runOnFx(() -> {
            buffer.dispose();
            manager.close();
        });
    }

    /** Starts the fake Spring Boot server for the project, as opening a Java file of it does. */
    private void startServer() throws Exception {
        CompletableFuture<SpringBootCoordinator.Index> f = new CompletableFuture<>();
        FxTestSupport.runOnFx(() -> coordinator.index(project, true, f::complete));
        assertNull(f.get(10, TimeUnit.SECONDS).problem());
    }

    private Map<Integer, PluginMarkup.Mark> marks() {
        try {
            return FxTestSupport.callOnFx(() -> Map.copyOf(buffer.frameworkMarks()));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Clicks the gutter mark drawn on {@code line}, as the user does. */
    private void clickMark(int line) throws Exception {
        FxTestSupport.runOnFx(() -> {
            Node row = buffer.getFoldManager().gutterFactory(true).apply(line);
            Node mark = row.lookup(".plugin-gutter-mark");
            assertNotNull(mark, "a mark drawn on line " + line);
            Node slot = mark.getParent();
            slot.fireEvent(new MouseEvent(
                    MouseEvent.MOUSE_CLICKED,
                    0,
                    0,
                    0,
                    0,
                    MouseButton.PRIMARY,
                    1,
                    false,
                    false,
                    false,
                    false,
                    true,
                    false,
                    false,
                    true,
                    false,
                    true,
                    null));
        });
    }

    @Test
    void theBeanAndItsMappingAreMarkedAndTheirClicksDoWhatTheySay() throws Exception {
        startServer();
        FxTestSupport.runOnFx(() -> gutter.shown(buffer));
        Await.until(() -> marks().size() == 2, "the bean and its mapping marked");
        Map<Integer, PluginMarkup.Mark> marks = marks();
        assertEquals("bean", marks.get(6).icon());
        assertTrue(
                marks.get(6).tooltip().contains("orderController"), marks.get(6).tooltip());
        assertEquals("globe", marks.get(13).icon());
        assertTrue(
                marks.get(13).tooltip().startsWith("GET /orders"), marks.get(13).tooltip());

        clickMark(13);
        Await.until(() -> !httpRequests.isEmpty(), "a request added to the HTTP Client");
        assertEquals("GET http://localhost:8080/orders", httpRequests.get(0));

        clickMark(6);
        Await.until(() -> !opened.isEmpty(), "the pick opened");
        assertEquals(2, picked.size(), picked.toString());
        assertTrue(picked.get(0).contains("orderController"), picked.toString());
        assertTrue(
                picked.get(1).contains("OrderService") && picked.get(1).endsWith("OrderService.java:5"),
                picked.toString());
        assertEquals(List.of("OrderService.java:5"), opened, "the injected service's declaration");
    }

    @Test
    void theMarksFollowTheServersIndexUpdates() throws Exception {
        startServer();
        FxTestSupport.runOnFx(() -> gutter.shown(buffer));
        Await.until(() -> marks().size() == 2, "marked");

        beans.set(index(false)); // the controller is no longer a bean
        FxTestSupport.runOnFx(() -> coordinator.indexUpdated(Set.of("demo")));
        Await.until(() -> marks().isEmpty(), "the marks went with the bean");

        beans.set(index(true));
        FxTestSupport.runOnFx(() -> coordinator.indexUpdated(Set.of("demo")));
        Await.until(() -> marks().size() == 2, "and came back with it");
    }

    @Test
    void nothingIsAskedWhileTheServerDoesNotServeTheFile() throws Exception {
        served = false;
        FxTestSupport.runOnFx(() -> gutter.shown(buffer));
        FxTestSupport.runOnFx(() -> {}); // after anything the show queued
        assertTrue(fakes.isEmpty(), "no server started for the gutter");
        assertTrue(marks().isEmpty());

        served = true; // served, but no server runs: the index is not asked of one, and none starts
        FxTestSupport.runOnFx(() -> gutter.shown(buffer));
        FxTestSupport.runOnFx(() -> {});
        FxTestSupport.runOnFx(() -> {});
        assertTrue(fakes.isEmpty(), "still none");
        assertTrue(marks().isEmpty());
        assertEquals(List.of(), httpRequests);
    }
}
