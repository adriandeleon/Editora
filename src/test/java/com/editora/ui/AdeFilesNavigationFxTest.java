package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.function.Predicate;

import javafx.event.Event;
import javafx.geometry.Point2D;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;

import com.editora.command.KeyDispatcher;
import com.editora.command.KeymapManager;
import com.editora.git.GitService;
import com.editora.lsp.FakeLanguageServer;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspTestHooks;
import com.editora.project.HeadlessLsp;
import com.editora.project.ProjectDiagnostics;
import com.editora.project.ProjectServices;
import com.editora.project.ProjectServicesRegistry;
import com.editora.session.TranscriptModel;
import com.editora.terminal.TerminalPalette;
import com.editora.terminal.TerminalPalettes;
import com.editora.testkit.Await;
import org.eclipse.lsp4j.DocumentSymbol;
import org.eclipse.lsp4j.Hover;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.MarkupContent;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.SymbolInformation;
import org.eclipse.lsp4j.SymbolKind;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * T4 of docs/ade-ide-tools.md: the ADE Files viewer's outline, hover, definition with Back, references and Quote in
 * Composer, against a fake language server on the folder's headless manager (as the agent's windowless tools and the
 * Problems pane's services use it), and what shows without one. The lease is taken while a served file shows and let
 * go, its document closed, when the pane hides.
 */
@Tag("fx")
class AdeFilesNavigationFxTest {

    @TempDir
    Path tmp;

    private Path folder;
    private Path main;
    private Path util;
    private final List<LspManager> built = new CopyOnWriteArrayList<>();
    /** The fakes the folder's manager started: the hooks' own list, which grows as sessions start. */
    private volatile List<FakeLanguageServer> servers = List.of();

    private final List<Stage> stages = new ArrayList<>();
    private final List<String> asked = new CopyOnWriteArrayList<>();

    private static final String MAIN = "package main\n\nfunc main() {\n\thelper()\n}\n";
    private static final String UTIL = "package main\n\n// helper helps.\nfunc helper() {\n}\n";

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @BeforeEach
    void setUp() throws IOException {
        tmp = tmp.toRealPath();
        folder = Files.createDirectories(tmp.resolve("work"));
        main = Files.writeString(folder.resolve("main.go"), MAIN);
        util = Files.writeString(folder.resolve("util.go"), UTIL);
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTestSupport.runOnFx(() -> stages.forEach(Stage::close));
        FxTestSupport.runOnFx(() -> built.forEach(LspManager::close));
    }

    private static ServerCapabilities caps() {
        ServerCapabilities caps = LspTestHooks.caps();
        caps.setDefinitionProvider(true);
        caps.setReferencesProvider(true);
        caps.setHoverProvider(true);
        return caps;
    }

    private static Range range(int line, int from, int to) {
        return new Range(new Position(line, from), new Position(line, to));
    }

    /** A language-server manager on the fake, answering for main.go and util.go. */
    private HeadlessLsp fakeLsp() {
        return new HeadlessLsp() {
            @Override
            public LspManager build(Path root, ProjectDiagnostics diagnostics) {
                LspManager m = new LspManager(diagnostics::accept, (t, msg) -> {});
                servers = LspTestHooks.useFakeSessions(m, caps(), s -> {
                    DocumentSymbol fn = new DocumentSymbol(
                            "main",
                            SymbolKind.Function,
                            new Range(new Position(2, 0), new Position(4, 1)),
                            range(2, 5, 9));
                    s.documentSymbolResponse = List.of(Either.<SymbolInformation, DocumentSymbol>forRight(fn));
                    s.hoverFuture = java.util.concurrent.CompletableFuture.completedFuture(
                            new Hover(new MarkupContent("markdown", "func helper()")));
                    s.definitionResponse = List.of(new Location(LspTestHooks.uri(util), range(3, 5, 11)));
                    s.referenceResponse = List.of(
                            new Location(LspTestHooks.uri(main), range(3, 1, 7)),
                            new Location(LspTestHooks.uri(util), range(3, 5, 11)));
                });
                m.configure(true, Map.of("go", "gopls"));
                built.add(m);
                return m;
            }

            @Override
            public void close(LspManager manager) {
                FxTestSupport.runOnFxUnchecked(manager::close);
            }
        };
    }

    /** A host with the folder's services (with {@code lsp}, or none) and nothing else. */
    private static final class Host implements AdePaneHost {
        final ProjectServicesRegistry registry;
        final List<Path> leased = new CopyOnWriteArrayList<>();

        Host(@Nullable HeadlessLsp lsp) {
            registry = new ProjectServicesRegistry(
                    root -> new ProjectServices(root, GitService::new, lsp), (d, t) -> () -> {});
        }

        @Override
        public ProjectServicesRegistry.Lease lease(Path folder) {
            leased.add(folder);
            return registry.acquire(folder, "test");
        }

        @Override
        public void openInIde(Path folder, Path file, int line) {}

        @Override
        public void showInIde(Path folder, String toolWindow) {}

        @Override
        public boolean ideWindowOn(Path folder) {
            return false;
        }

        @Override
        public void openUrl(String url) {}

        @Override
        public TerminalPanel.Shells shells() {
            return AdePaneHost.NONE.shells();
        }

        @Override
        public TerminalPanel.Config terminalConfig() {
            return TerminalPanel.Config.defaults();
        }

        @Override
        public TerminalPalette terminalPalette() {
            return TerminalPalettes.EDITORA_DARK;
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
    }

    private AdeFilesPane pane(Host host) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            AdeFilesPane p = new AdeFilesPane(host);
            p.setAsk(asked::add);
            Stage stage = new Stage();
            stage.setScene(new Scene(p.view(), 600, 800));
            stage.show();
            stages.add(stage);
            p.follow(new TranscriptModel(), folder);
            return p;
        });
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    @Test
    void aServedFileGetsTheServersOutlineHoverDefinitionWithBackAndReferences() throws Exception {
        Host host = new Host(fakeLsp());
        AdeFilesPane pane = pane(host);
        AdeFilesNavigation nav = pane.navigation();
        FxTestSupport.runOnFx(() -> pane.reveal(main, 4));
        Await.until(() -> onFx(() -> nav.server() == AdeFilesNavigation.Server.READY), "the server is ready");
        Await.until(() -> !servers.isEmpty() && servers.get(0).opened.size() == 1, "main.go opened on the server");
        assertEquals(List.of(folder), host.leased, "one lease, on the folder");
        Await.until(() -> onFx(nav::outlineFromServer), "the server's outline");
        FxTestSupport.runOnFx(() -> {
            assertEquals(main, nav.opened());
            assertEquals("main", nav.outline().getFirst().label());
            assertEquals("main", nav.outlineButton().getText(), "the caret (line 4) is in main()");
            assertEquals("", nav.status().getText(), "nothing greyed");
            assertEquals(1, nav.gutter().columns(), "the line numbers; the debugger adds its column later");
            Object commands = pane.viewer().getProperties().get(KeyDispatcher.HANDLED_COMMANDS);
            assertTrue(commands instanceof Predicate<?>, "the keymap's Go to Definition and others reach the viewer");
        });

        // Hover at the caret: the server's answer in the hover card.
        FxTestSupport.runOnFx(() -> {
            pane.viewer().moveTo(3, 2);
            nav.hoverAtCaret();
        });
        Await.until(
                () -> onFx(() -> nav.hoverPopup() != null && nav.hoverPopup().isShowing()), "the hover card");
        assertEquals(1, servers.get(0).hovers.size());
        assertEquals(new Position(3, 2), servers.get(0).hovers.get(0).getPosition());

        // Ctrl+click (⌘ on a Mac) on helper: util.go in the same viewer, at its definition.
        FxTestSupport.runOnFx(() -> {
            int offset = pane.viewerText().indexOf("helper()");
            var bounds =
                    pane.viewer().getCharacterBoundsOnScreen(offset, offset + 1).orElseThrow();
            Point2D scene =
                    pane.viewer().getScene().getRoot().screenToLocal(bounds.getMinX() + 1, bounds.getMinY() + 2);
            boolean mac = KeymapManager.isMac();
            Event.fireEvent(
                    pane.viewer(),
                    new MouseEvent(
                            MouseEvent.MOUSE_PRESSED,
                            scene.getX(),
                            scene.getY(),
                            bounds.getMinX() + 1,
                            bounds.getMinY() + 2,
                            MouseButton.PRIMARY,
                            1,
                            false,
                            !mac,
                            false,
                            mac,
                            true,
                            false,
                            false,
                            true,
                            false,
                            false,
                            null));
        });
        Await.until(
                () -> onFx(
                        () -> util.equals(pane.viewing()) && pane.viewerText().equals(UTIL)),
                "util.go shown");
        assertEquals(new Position(3, 1), servers.get(0).definitions.get(0).getPosition(), "asked at helper");
        Await.until(() -> onFx(() -> pane.viewer().getCurrentParagraph() == 3), "the caret on the definition");
        FxTestSupport.runOnFx(() -> {
            assertEquals(5, pane.viewer().getCaretColumn(), "on the name");
            assertFalse(nav.backButton().isDisable(), "Back is there");
        });
        Await.until(() -> servers.get(0).closed.size() == 1, "main.go closed on the server as util.go opened");

        // Back: main.go again, where the caret was.
        FxTestSupport.runOnFx(nav::back);
        Await.until(
                () -> onFx(
                        () -> main.equals(pane.viewing()) && pane.viewerText().equals(MAIN)),
                "back to main.go");
        Await.until(() -> onFx(() -> pane.viewer().getCurrentParagraph() == 3), "at the line it left");
        FxTestSupport.runOnFx(() -> assertTrue(nav.backButton().isDisable(), "nowhere further back"));

        // References at the caret: listed under the viewer with their lines; Enter opens one.
        Await.until(() -> onFx(() -> nav.server() == AdeFilesNavigation.Server.READY), "ready on main.go again");
        FxTestSupport.runOnFx(() -> {
            pane.viewer().moveTo(3, 2);
            nav.referencesAtCaret();
        });
        Await.until(() -> onFx(() -> nav.refList().getItems().size() == 2), "two references listed");
        FxTestSupport.runOnFx(() -> {
            assertTrue(nav.references().isVisible());
            assertEquals(tr("ade.filesNav.refs.title", "helper", "2"), nav.refsTitle());
            AdeFilesNavigation.Ref second = nav.refList().getItems().get(1);
            assertEquals(util, second.file());
            assertEquals("func helper() {", second.text(), "the line's text, read from the file");
            nav.refList().getSelectionModel().select(1);
            Event.fireEvent(
                    nav.refList(),
                    new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
        });
        Await.until(() -> onFx(() -> util.equals(pane.viewing())), "Enter opens the reference");

        // Hidden: the lease is let go and the document closed.
        FxTestSupport.runOnFx(() -> pane.follow(null));
        FxTestSupport.runOnFx(() -> {
            assertFalse(nav.leased(), "no lease while hidden");
            assertEquals(0, host.registry.leaseCount(folder));
        });
        // Closed as each other file showed (main, util, main), then util.go as the pane hid.
        Await.until(() -> servers.get(0).closed.size() == 4, "util.go closed on the server");
        assertEquals(
                LspTestHooks.uri(util),
                servers.get(0).closed.getLast().getTextDocument().getUri());
    }

    @Test
    void quoteInComposerPutsTheSelectionWithItsPathAndLinesInTheComposer() throws Exception {
        AdeFilesPane pane = pane(new Host(fakeLsp()));
        FxTestSupport.runOnFx(() -> pane.reveal(main, 1));
        Await.until(() -> onFx(() -> pane.viewerText().equals(MAIN)), "main.go shown");
        FxTestSupport.runOnFx(() -> {
            pane.viewer().selectRange(2, 0, 4, 1); // func main() { … }
            boolean mac = KeymapManager.isMac();
            Event.fireEvent(
                    pane.viewer(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.L, false, !mac, false, mac));
        });
        assertEquals(
                List.of("main.go, lines 3–5:\n\n```go\nfunc main() {\n\thelper()\n}\n```"),
                asked,
                "Ctrl+L: a fenced block with its path and lines, in the composer, unsent");
        FxTestSupport.runOnFx(() -> {
            Object claimed = pane.viewer().getProperties().get(KeyDispatcher.CLAIMED_KEYS);
            assertEquals(
                    Set.of(KeyDispatcher.chord(AdeFilesNavigation.QUOTE_KEY, KeymapManager.isMac())),
                    claimed,
                    "the viewer keeps its key whatever the keymap binds it to");
        });
    }

    @Test
    void withNoServerTheOutlineComesFromTheStructureAndTheRestIsGreyedWithAReason() throws Exception {
        Host host = new Host(null); // services with no language servers
        AdeFilesPane pane = pane(host);
        AdeFilesNavigation nav = pane.navigation();
        Path java = Files.writeString(folder.resolve("A.java"), "class A {\n  void run() {\n  }\n}\n");
        FxTestSupport.runOnFx(() -> pane.reveal(java, 2));
        Await.until(() -> onFx(() -> nav.server() == AdeFilesNavigation.Server.UNAVAILABLE), "no server here");
        Await.until(() -> onFx(() -> !nav.outline().isEmpty()), "the structure's outline");
        FxTestSupport.runOnFx(() -> {
            assertFalse(nav.outlineFromServer());
            assertEquals(tr("ade.filesNav.lsp.unavailable"), nav.status().getText(), "greyed, with the reason");
            nav.menu().getOnShowing().handle(null);
            assertTrue(nav.menu().getItems().get(0).isDisable(), "Go to Definition greyed");
            assertTrue(nav.menu().getItems().get(1).isDisable(), "Find References greyed");
            nav.definitionAtCaret();
            assertEquals(tr("ade.filesNav.lsp.unavailable"), nav.status().getText(), "asked anyway: the reason again");
        });

        // A file no server serves: no lease taken for it at all.
        Path notes = Files.writeString(folder.resolve("notes.txt"), "plain\n");
        host.leased.clear();
        FxTestSupport.runOnFx(() -> pane.reveal(notes, 1));
        Await.until(() -> onFx(() -> nav.server() == AdeFilesNavigation.Server.UNSERVED), "no server for .txt");
        FxTestSupport.runOnFx(() -> {
            assertFalse(nav.leased(), "the lease let go");
            assertEquals(tr("ade.filesNav.lsp.unserved"), nav.status().getText());
        });
        assertEquals(List.of(), host.leased, "and none taken");
        assertEquals(0, host.registry.leaseCount(folder));
    }

    @Test
    void anAgentEditOfTheShownFileReachesTheServer() throws Exception {
        AdeFilesPane pane = pane(new Host(fakeLsp()));
        AdeFilesNavigation nav = pane.navigation();
        FxTestSupport.runOnFx(() -> pane.reveal(main, 1));
        Await.until(() -> onFx(() -> nav.server() == AdeFilesNavigation.Server.READY), "ready");
        Files.writeString(main, MAIN + "\nfunc more() {}\n");
        FxTestSupport.runOnFx(pane::refresh); // what a touched file or Refresh does
        Await.until(() -> !servers.get(0).changed.isEmpty(), "the server heard the new text", Duration.ofSeconds(10));
        assertTrue(servers.get(0)
                .changed
                .getLast()
                .getContentChanges()
                .getLast()
                .getText()
                .contains("func more()"));
        assertNotNull(nav.opened());
    }
}
