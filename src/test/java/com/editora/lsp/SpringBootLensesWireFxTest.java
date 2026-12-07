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
import org.eclipse.lsp4j.MessageType;
import org.eclipse.lsp4j.ServerCapabilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The Spring Boot server's {@code sts/highlight} notification, sent over the wire as the real server sends it, reaches
 * the window's {@link LspClientUi#springBootLenses} on the FX thread, for the file it names, when it is for the text
 * the file has.
 */
@Tag("fx")
class SpringBootLensesWireFxTest {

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
    void theServersLiveNotesReachTheWindowForTheirFile() throws Exception {
        manager = new LspManager((f, d) -> {}, (t, m) -> {});
        List<FakeLanguageServer> fakes = LspTestHooks.useWiredFakeSessions(manager, new ServerCapabilities());
        manager.configure(true, Map.of(SpringBootServer.SERVER_ID, "java -jar spring.jar"));
        var received = new CopyOnWriteArrayList<String>();
        manager.setClientUi(new LspClientUi() {
            @Override
            public CompletableFuture<String> chooseAction(
                    String serverId, MessageType type, String message, List<String> actions) {
                return CompletableFuture.completedFuture(null);
            }

            @Override
            public CompletableFuture<String> inputBox(String serverId, String prompt, String value, String hint) {
                return CompletableFuture.completedFuture(null);
            }

            @Override
            public CompletableFuture<String> quickPick(String serverId, String hint, List<PickItem> items) {
                return CompletableFuture.completedFuture(null);
            }

            @Override
            public void openLocation(String serverId, Path file, int line, int column) {}

            @Override
            public void springBootLenses(Path file, List<SpringBootLenses.Lens> lenses) {
                received.add(Platform.isFxApplicationThread() + " " + file.getFileName() + " "
                        + lenses.stream().map(SpringBootLenses.Lens::title).toList());
            }
        });
        Path file = root.resolve("application.properties");
        Files.writeString(file, "server.port=8080\n");
        CompletableFuture<Void> opened = new CompletableFuture<>();
        Platform.runLater(() -> {
            manager.openDocument(file, root, SpringBootServer.PROPERTIES_LANGUAGE_ID, "server.port=8080\n");
            opened.complete(null);
        });
        opened.get();
        Await.until(() -> !fakes.isEmpty() && manager.isReady(file), "a ready session");

        var session = manager.sessionForTest(file);
        int version = session.documentVersion(LspTestHooks.uri(file));
        String push = SpringBootLensesTest.PUSH.replace(
                "file:///work/demo/src/main/java/com/example/demo/DemoApplication.java", LspTestHooks.uri(file));
        // Notes for an older text, and for a file not open here, are not drawn: their lines may have moved.
        session.wiredServerEndpointForTest.notify(
                SpringBootLenses.NOTIFICATION,
                JsonParser.parseString(push.replace("\"version\": 2", "\"version\": " + (version - 1)))
                        .getAsJsonObject());
        session.wiredServerEndpointForTest.notify(
                SpringBootLenses.NOTIFICATION,
                JsonParser.parseString(SpringBootLensesTest.PUSH).getAsJsonObject());
        session.wiredServerEndpointForTest.notify(
                SpringBootLenses.NOTIFICATION,
                JsonParser.parseString(push.replace("\"version\": 2", "\"version\": " + version))
                        .getAsJsonObject());

        Await.until(() -> !received.isEmpty(), "the notes reached the window");
        assertEquals(
                List.of(
                        "true application.properties [→ HelloController, ← GreetingService, http://127.0.0.1:18091/hello]"),
                received);
    }
}
