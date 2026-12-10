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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Review L8: two windows on one Spring Boot project share one Spring Boot server, as they share jdtls. The second
 * joins the first's server; its live notes ({@code sts/highlight}) reach each window that has the file open, and only
 * those; a window that closes leaves the server to the other.
 */
@Tag("fx")
class SpringBootSharedServerFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @TempDir
    Path root;

    private LspManager a;
    private LspManager b;
    private List<FakeLanguageServer> startedByA;
    private List<FakeLanguageServer> startedByB;
    private final List<String> notesA = new CopyOnWriteArrayList<>();
    private final List<String> notesB = new CopyOnWriteArrayList<>();

    private LspManager window(List<String> notes) {
        LspManager m = new LspManager((f, d) -> {}, (t, msg) -> {});
        m.setClientUi(new LspClientUi() {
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
                notes.add(file.getFileName().toString());
            }
        });
        return m;
    }

    @BeforeEach
    void setUp() {
        a = window(notesA);
        b = window(notesB);
        startedByA = LspTestHooks.useWiredFakeSessions(a, new ServerCapabilities());
        startedByB = LspTestHooks.useWiredFakeSessions(b, new ServerCapabilities());
        a.shareServersForTest(b); // two windows of one process
        a.configure(true, Map.of(SpringBootServer.SERVER_ID, "java -jar spring.jar"));
        b.configure(true, Map.of(SpringBootServer.SERVER_ID, "java -jar spring.jar"));
    }

    @AfterEach
    void tearDown() {
        a.shutdownAll();
        b.shutdownAll();
    }

    private Path open(LspManager m, String name) throws Exception {
        Path file = root.resolve(name);
        if (!Files.exists(file)) {
            Files.writeString(file, "server.port=8080\n");
        }
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            m.openDocument(file, root, SpringBootServer.PROPERTIES_LANGUAGE_ID, "server.port=8080\n");
            done.complete(null);
        });
        done.get();
        Await.until(() -> m.isReady(file), "a ready session for " + name);
        return file;
    }

    /** The server sends live notes for {@code file}, for the text it has now. */
    private static void notesFor(LanguageServerSession session, Path file) {
        String uri = LspTestHooks.uri(file);
        String push = SpringBootLensesTest.PUSH
                .replace("file:///work/demo/src/main/java/com/example/demo/DemoApplication.java", uri)
                .replace("\"version\": 2", "\"version\": " + session.documentVersion(uri));
        session.wiredServerEndpointForTest.notify(
                SpringBootLenses.NOTIFICATION, JsonParser.parseString(push).getAsJsonObject());
    }

    @Test
    void theSecondWindowJoinsTheFirstWindowsSpringBootServer() throws Exception {
        Path one = open(a, "application.properties");
        assertTrue(b.isRunning(SpringBootServer.SERVER_ID, root), "running for window B before it opens anything");
        Path two = open(b, "application-dev.properties");

        assertEquals(1, startedByA.size() + startedByB.size(), "one Spring Boot server for the project, not two");
        assertSame(a.sessionForTest(one), b.sessionForTest(two));
        // over the wire: the server hears each open a moment later
        Await.until(() -> startedByA.get(0).opened.size() == 2, "both windows' documents open on it");
    }

    @Test
    void liveNotesReachEveryWindowWithTheFileOpenAndNoOther() throws Exception {
        Path shared = open(a, "application.properties");
        open(b, "application.properties");
        Path onlyA = open(a, "application-dev.properties");
        LanguageServerSession session = a.sessionForTest(shared);

        notesFor(session, shared);
        Await.until(() -> notesA.size() == 1 && notesB.size() == 1, "the shared file's notes in both windows");
        notesFor(session, onlyA);
        Await.until(() -> notesA.size() == 2, "window A's own file's notes");
        CompletableFuture<Void> drained = new CompletableFuture<>();
        Platform.runLater(() -> drained.complete(null)); // a note wrongly sent to B was queued before this
        drained.get();
        assertEquals(List.of("application.properties", "application-dev.properties"), notesA);
        assertEquals(List.of("application.properties"), notesB, "not for a file window B does not have open");
    }

    @Test
    void aWindowThatClosesLeavesTheServerToTheOther() throws Exception {
        Path one = open(a, "application.properties");
        Path two = open(b, "application-dev.properties");
        LanguageServerSession session = b.sessionForTest(two);

        a.shutdownAll();
        assertFalse(session.isDisposed(), "window B still uses it");
        assertTrue(b.isReady(two));
        assertFalse(a.isManaged(one));

        b.shutdownAll();
        Await.until(session::isDisposed, "the last window stops it");
    }
}
