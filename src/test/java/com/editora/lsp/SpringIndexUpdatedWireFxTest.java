package com.editora.lsp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;

import javafx.application.Platform;

import com.editora.testkit.Await;
import com.google.gson.JsonParser;
import org.eclipse.lsp4j.ServerCapabilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The Spring Boot server's {@code spring/index/updated}, sent over the wire as the real server (2.4.0) sends it once
 * its index of a project changed, reaches the window on the FX thread with the projects' names.
 */
@Tag("fx")
class SpringIndexUpdatedWireFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @TempDir
    Path root;

    private LspManager manager;

    @AfterEach
    void tearDown() {
        if (manager != null) {
            manager.shutdownAll();
        }
    }

    @Test
    void theProjectsWhoseIndexChangedReachTheWindow() throws Exception {
        manager = new LspManager((f, d) -> {}, (t, m) -> {});
        List<FakeLanguageServer> fakes = LspTestHooks.useWiredFakeSessions(manager, new ServerCapabilities());
        manager.configure(true, Map.of(SpringBootServer.SERVER_ID, "java -jar spring.jar"));
        var received = new CopyOnWriteArrayList<String>();
        manager.setOnSpringIndexUpdated(projects -> received.add(Platform.isFxApplicationThread() + " "
                + projects.stream().sorted().toList()));
        Path file = root.resolve("application.properties");
        Files.writeString(file, "server.port=8080\n");
        CompletableFuture<Void> opened = new CompletableFuture<>();
        Platform.runLater(() -> {
            manager.openDocument(file, root, SpringBootServer.PROPERTIES_LANGUAGE_ID, "server.port=8080\n");
            opened.complete(null);
        });
        opened.get();
        Await.until(() -> !fakes.isEmpty() && manager.isReady(file), "a ready session");

        var server = manager.sessionForTest(file).wiredServerEndpointForTest;
        server.notify(SpringBootBeans.UPDATED, JsonParser.parseString("{\"affectedProjects\":[]}"));
        server.notify(
                SpringBootBeans.UPDATED, JsonParser.parseString("{\"affectedProjects\":[\"greeting\",\"shop\"]}"));

        Await.until(() -> !received.isEmpty(), "the projects reached the window");
        assertEquals(List.of("true [greeting, shop]"), received, "one naming no project is not passed on");
    }
}
