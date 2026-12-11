package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.function.BiFunction;

import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.control.ListView;
import javafx.scene.control.TreeItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;
import javafx.stage.Window;

import com.editora.browser.ChatBrowsers;
import com.editora.browser.FakeBrowserEngine;
import com.editora.command.CommandRegistry;
import com.editora.command.KeymapManager;
import com.editora.process.ListeningScan;
import com.editora.project.ProjectServicesRegistry;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptModel;
import com.editora.terminal.TerminalPalette;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * B5's links to the Preview pane (docs/ade-browser.md, "Links to the rest of Editora"), through the side panes as the
 * ADE builds them: Running's Open, an HTML file of the Files pane, an address of this computer, a console error's file
 * in the IDE; and Pop out. Over the fake browser engine; {@code AdeSiteRuleChromeFxTest} has a real one.
 */
@Tag("fx")
class AdePreviewLinksFxTest {

    @TempDir
    Path dir;

    private FakeBrowserEngine engine;
    private Path folder;
    private Stage stage;
    private AdePanes panes;
    private final Host host = new Host();

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @BeforeEach
    void setUp() throws Exception {
        engine = FakeBrowserEngine.install();
        folder = Files.createDirectories(dir.toRealPath().resolve("app"));
        FxTestSupport.runOnFx(() -> {
            panes = new AdePanes(new KeymapManager(), host);
            stage = new Stage();
            stage.setScene(new Scene(panes.view(), 720, 640));
            stage.show();
            SessionRecord record = SessionRecord.create("claude", folder.toString(), "Chat", 1_000L);
            panes.followChat(new AdePane.Context(new TranscriptModel(), folder, null, record));
        });
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTestSupport.runOnFx(() -> {
            if (panes != null) {
                panes.dispose();
            }
            if (stage != null) {
                stage.close();
            }
        });
        FakeBrowserEngine.uninstall();
    }

    private AdePreviewPane preview() throws Exception {
        return FxTestSupport.callOnFx(() -> (AdePreviewPane) Objects.requireNonNull(panes.pane("preview")));
    }

    /** The chat's tab once the Preview pane has opened {@code url} in it. */
    private FakeBrowserEngine.Tab opened(String url) throws Exception {
        Await.until(() -> engine.opened.size() == 1, "the chat's tab made");
        FakeBrowserEngine.Tab tab = engine.opened.getFirst();
        Await.until(() -> tab.calls.contains("navigate " + url), url + " opened");
        return tab;
    }

    @Test
    void runningsOpenShowsTheAppInThePreviewPaneAndShiftOrTheMenuInTheSystemBrowser() throws Exception {
        FxTestSupport.runOnFx(() -> panes.show("runTest"));
        AdeRunningSection section =
                FxTestSupport.callOnFx(() -> ((AdeRunTestPane) Objects.requireNonNull(panes.pane("runTest"))).apps());
        AdeRunningApps.App app =
                new AdeRunningApps.App(7, "node a.js", "node", List.of(5173), AdeRunningApps.Source.AGENT, null, null);
        FxTestSupport.runOnFx(() -> {
            assertTrue(section.openInBrowser(app));
            assertEquals(List.of("http://localhost:5173"), host.urls, "the system browser's Open");
            assertEquals("runTest", panes.shown(), "the Run pane stays");
            assertTrue(section.open(app));
            assertEquals("preview", panes.shown(), "Open shows the Preview pane");
            assertEquals(1, host.urls.size(), "and not the system browser");
        });
        opened("http://localhost:5173");
        assertEquals(
                "http://localhost:5173",
                FxTestSupport.callOnFx(() -> preview().address().getText()));
    }

    @Test
    void anAddressOfThisComputerOpensInThePreviewPaneAsTheUserOpenedIt() throws Exception {
        FxTestSupport.runOnFx(() -> panes.preview("http://127.0.0.1:4000/docs"));
        opened("http://127.0.0.1:4000/docs");
        assertEquals("preview", FxTestSupport.callOnFx(panes::shown));
        assertTrue(com.editora.browser.BrowserTools.thisComputer("http://localhost:3000/x"));
        assertTrue(com.editora.browser.BrowserTools.thisComputer("https://[::1]:8443/"));
        assertFalse(com.editora.browser.BrowserTools.thisComputer("https://example.com/"));
        assertFalse(com.editora.browser.BrowserTools.thisComputer("file:///tmp/a.html"));
        assertFalse(com.editora.browser.BrowserTools.thisComputer("mailto:someone@example.com"));
    }

    @Test
    void anHtmlFileOfTheFilesPaneOpensServedInThePreviewPaneAndAFolderRefusedSaysSo() throws Exception {
        Path page = Files.writeString(folder.resolve("index.html"), "<h1>hi</h1>");
        Files.writeString(folder.resolve("notes.txt"), "text");
        host.serve = (f, file) -> "http://127.0.0.1:41234/" + f.relativize(file);
        FxTestSupport.runOnFx(() -> panes.show("files"));
        AdeFilesPane files = FxTestSupport.callOnFx(() -> (AdeFilesPane) Objects.requireNonNull(panes.pane("files")));
        Await.until(
                () -> onFx(() -> files.tree().getRoot() != null
                        && files.tree().getRoot().getChildren().size() == 2),
                "the folder listed");
        CommandRegistry registry = new CommandRegistry();
        FxTestSupport.runOnFx(() -> {
            panes.register(registry);
            select(files, "notes.txt");
            assertEquals(null, files.selectedHtml(), "a text file is no page");
            registry.run(AdePanes.OPEN_IN_PREVIEW);
            assertEquals("files", panes.shown(), "nothing opened");
            select(files, "index.html");
            assertEquals(page, files.selectedHtml());
            registry.run(AdePanes.OPEN_IN_PREVIEW);
        });
        opened("http://127.0.0.1:41234/index.html");
        assertEquals(List.of(folder + " " + page), host.served);

        // Refused (a home folder): the pane says so, and opens nothing.
        host.serve = (f, file) -> null;
        FxTestSupport.runOnFx(() -> panes.previewHtml(folder, page));
        FxTestSupport.awaitFxCondition(
                () -> {
                    try {
                        return preview().statusText().equals(tr("ade.previewPane.htmlRefused", "index.html"));
                    } catch (Exception e) {
                        return false;
                    }
                },
                "the pane says why");
    }

    private static boolean onFx(java.util.concurrent.Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private static void select(AdeFilesPane files, String name) {
        for (TreeItem<Path> item : files.tree().getRoot().getChildren()) {
            if (name.equals(String.valueOf(item.getValue().getFileName()))) {
                files.tree().getSelectionModel().select(item);
                return;
            }
        }
        throw new AssertionError("no row " + name);
    }

    @Test
    void whatTheAgentWritesReloadsAServedPageWhileThePaneShows() throws Exception {
        TranscriptModel chat = new TranscriptModel();
        SessionRecord record = SessionRecord.create("claude", folder.toString(), "Chat", 1_000L);
        FxTestSupport.runOnFx(() -> {
            panes.followChat(new AdePane.Context(chat, folder, null, record));
            panes.show("preview");
            chat.add(new com.editora.session.TranscriptEvent.ToolCall(new com.editora.agent.AcpJson.ToolCall(
                    "w1",
                    "Write",
                    "edit",
                    "completed",
                    List.of(new com.editora.agent.AcpJson.Location("index.html", null)),
                    "",
                    null)));
            assertEquals(List.of(folder.resolve("index.html")), host.changed);
            panes.show("files"); // the Preview pane hidden: its follow ends
            chat.add(new com.editora.session.TranscriptEvent.ToolCall(new com.editora.agent.AcpJson.ToolCall(
                    "w2",
                    "Write",
                    "edit",
                    "completed",
                    List.of(new com.editora.agent.AcpJson.Location("other.html", null)),
                    "",
                    null)));
            assertEquals(1, host.changed.size(), "hidden, it tells nothing");
        });
    }

    @Test
    void aConsoleErrorOpensItsFileInTheIdeAtItsLine() throws Exception {
        Path app =
                Files.writeString(Files.createDirectories(folder.resolve("src")).resolve("app.js"), "x");
        FxTestSupport.runOnFx(() -> panes.preview("http://localhost:5173/"));
        FakeBrowserEngine.Tab tab = opened("http://localhost:5173/");
        AdePreviewPane pane = preview();
        Await.until(() -> tab.calls.contains("log"), "the strip follows the tab's console");
        tab.console("error", "Uncaught TypeError: x is not a function", "http://localhost:5173/src/app.js:42:7");
        tab.console("error", "Uncaught Error: elsewhere", "http://localhost:5173/vendor/gone.js:3:1");
        tab.request("GET", "http://localhost:5173/api", 500);
        FxTestSupport.awaitFxCondition(() -> pane.count().get() == 3, "two errors and a failed request");
        CommandRegistry registry = new CommandRegistry();
        FxTestSupport.runOnFx(() -> {
            pane.console().toggleButton().fire();
            AdePreviewPane.register(registry, () -> pane);
            ListView<AdePreviewConsole.Line> list = pane.console().listView();
            assertEquals(
                    "http://localhost:5173/src/app.js:42:7",
                    list.getItems().getFirst().where(),
                    "an error keeps its place in the page's code");
            assertEquals("", list.getItems().get(2).where(), "a failed request has none");
            list.getSelectionModel().clearAndSelect(2);
            assertFalse(pane.console().openSource(), "a failed request opens nothing");
            list.getSelectionModel().clearAndSelect(0);
            registry.run(AdePreviewConsole.OPEN_SOURCE);
        });
        Await.until(() -> host.ide.size() == 1, "opened in the IDE");
        assertEquals(List.of(app + ":42"), host.ide);

        // Enter on a row with no file of the folder: the pane says so, and the IDE opens nothing.
        FxTestSupport.runOnFx(() -> {
            ListView<AdePreviewConsole.Line> list = pane.console().listView();
            list.getSelectionModel().clearAndSelect(1);
            Event.fireEvent(
                    list, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
        });
        FxTestSupport.awaitFxCondition(
                () -> pane.statusText().equals(tr("ade.previewPane.console.noSource", "gone.js:3:1")),
                "the pane says why");
        assertEquals(1, host.ide.size());
    }

    @Test
    void popOutMovesThePageToItsOwnWindowWhichKeepsItsFramesAndClosingItBringsItBack() throws Exception {
        FxTestSupport.runOnFx(() -> panes.preview("http://localhost:3000/"));
        FakeBrowserEngine.Tab tab = opened("http://localhost:3000/");
        Await.until(tab::casting, "frames asked for");
        AdePreviewPane pane = preview();
        Window ade = FxTestSupport.callOnFx(() -> pane.view().getScene().getWindow());
        CommandRegistry registry = new CommandRegistry();
        FxTestSupport.runOnFx(() -> {
            AdePreviewPane.register(registry, () -> pane);
            registry.run(AdePreviewPane.POP_OUT);
            assertTrue(pane.poppedOut());
            Window own = pane.page().getScene().getWindow();
            assertTrue(own != ade && own.isShowing(), "the page is in a window of its own");
            assertSame(ade, ((Stage) own).getOwner(), "owned by the ADE window");
            assertEquals(tr("ade.previewPane.poppedTitle", "http://localhost:3000/"), ((Stage) own).getTitle());
            assertFalse(own.getScene().getStylesheets().isEmpty()
                    && !ade.getScene().getStylesheets().isEmpty());
            pane.popOut(); // again: to the front, no second window
            assertSame(own, pane.page().getScene().getWindow());
            panes.show("files"); // the pane hidden: the page's own window still shows it
        });
        assertTrue(tab.casting(), "a popped-out page keeps its frames with the pane hidden");
        FxTestSupport.runOnFx(() -> {
            panes.show("preview");
            pane.bringBack();
            assertFalse(pane.poppedOut());
            assertSame(ade, pane.page().getScene().getWindow(), "back in the pane");
            pane.popOut();
            ((Stage) pane.page().getScene().getWindow()).close(); // closing the window brings it back too
            assertFalse(pane.poppedOut());
            assertSame(ade, pane.page().getScene().getWindow());
            pane.popOut();
            panes.show("files");
        });
        Await.until(tab::casting, "out again");
        FxTestSupport.runOnFx(() -> {
            Window own = pane.page().getScene().getWindow();
            pane.dispose(); // the ADE window closing: the page's window goes too
            assertFalse(own.isShowing());
        });
    }

    /** A host that records what the panes open and serve. */
    private static final class Host implements AdePaneHost {
        final List<String> urls = new CopyOnWriteArrayList<>();
        final List<String> ide = new CopyOnWriteArrayList<>();
        final List<String> served = new CopyOnWriteArrayList<>();
        final List<Path> changed = new CopyOnWriteArrayList<>();
        volatile BiFunction<Path, Path, @Nullable String> serve = (f, file) -> null;

        @Override
        public @Nullable String serveHtml(Path folder, Path file) {
            served.add(folder + " " + file);
            return serve.apply(folder, file);
        }

        @Override
        public void htmlChanged(Path file) {
            changed.add(file);
        }

        @Override
        public ProjectServicesRegistry.@Nullable Lease lease(Path f) {
            return null;
        }

        @Override
        public void openInIde(Path f, Path file, int line) {
            ide.add(file + ":" + line);
            Await.changed();
        }

        @Override
        public void showInIde(Path f, String toolWindow) {}

        @Override
        public boolean ideWindowOn(Path f) {
            return false;
        }

        @Override
        public void openUrl(String url) {
            urls.add(url);
        }

        @Override
        public TerminalPanel.Shells shells() {
            return AdePaneHost.NONE.shells();
        }

        @Override
        public TerminalPanel.Config terminalConfig() {
            return AdePaneHost.NONE.terminalConfig();
        }

        @Override
        public TerminalPalette terminalPalette() {
            return AdePaneHost.NONE.terminalPalette();
        }

        @Override
        public boolean confirmClose(String title, List<String> programs) {
            return true;
        }

        @Override
        public Set<Path> liveFolders() {
            return Set.of();
        }

        @Override
        public Executor io() {
            return Runnable::run;
        }

        @Override
        public ListeningScan listening() {
            return f -> List.of();
        }

        @Override
        public List<AdeRunningApps.Parent> parents(long pid) {
            return List.of();
        }

        @Override
        public @Nullable ChatBrowsers browsers() {
            return ChatBrowsers.ifMade();
        }
    }
}
