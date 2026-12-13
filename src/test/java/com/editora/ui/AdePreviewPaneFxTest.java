package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

import javafx.event.Event;
import javafx.geometry.Point2D;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.input.InputMethodEvent;
import javafx.scene.input.InputMethodHighlight;
import javafx.scene.input.InputMethodTextRun;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.stage.Stage;

import com.editora.base.Os;
import com.editora.browser.BrowserException;
import com.editora.browser.BrowserTab;
import com.editora.browser.ChatBrowsers;
import com.editora.browser.FakeBrowserEngine;
import com.editora.command.CommandRegistry;
import com.editora.process.ListeningProcess;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Preview pane (docs/ade-browser.md, "The Preview pane"; B2) on a fake browser: no browser until an address is
 * opened, the chat's running apps offered, frames drawn and acknowledged, the mouse, wheel, keys and input-method text
 * sent to the page, no frames while hidden, sizes, Back / Forward / Reload, and the no-browser and exited states.
 */
@Tag("fx")
class AdePreviewPaneFxTest {

    private static final int APP_PORT = 5173;

    @TempDir
    Path dir;

    private FakeBrowserEngine engine;
    private Stage stage;
    private AdePreviewPane pane;
    private Path folder;
    private final List<String> opened = new CopyOnWriteArrayList<>();
    private volatile List<ListeningProcess> listening = List.of();

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @BeforeEach
    void setUp() throws Exception {
        engine = FakeBrowserEngine.install();
        folder = Files.createDirectories(dir.resolve("app"));
        FxTestSupport.runOnFx(() -> {
            pane = new AdePreviewPane(host());
            stage = new Stage();
            stage.setScene(new Scene(pane.view(), 640, 480));
            stage.show();
        });
    }

    @AfterEach
    void tearDown() throws Exception {
        Os.override(null);
        FxTestSupport.runOnFx(() -> {
            if (pane != null) {
                pane.dispose();
            }
            if (stage != null) {
                stage.close();
            }
        });
        FakeBrowserEngine.uninstall();
    }

    private AdePaneHost host() {
        return host(opened, () -> listening);
    }

    /**
     * A host with the app's browsers ({@link ChatBrowsers#ifMade}), {@code listening} as what listens, and links only
     * added to {@code opened}.
     */
    static AdePaneHost host(List<String> opened, Supplier<List<ListeningProcess>> listening) {
        AdePaneHost none = AdePaneHost.NONE;
        return new AdePaneHost() {
            @Override
            public ProjectServicesRegistry.@Nullable Lease lease(Path f) {
                return null;
            }

            @Override
            public void openInIde(Path f, Path file, int line) {}

            @Override
            public void showInIde(Path f, String toolWindow) {}

            @Override
            public boolean ideWindowOn(Path f) {
                return false;
            }

            @Override
            public void openUrl(String url) {
                opened.add(url);
                Await.changed();
            }

            @Override
            public TerminalPanel.Shells shells() {
                return none.shells();
            }

            @Override
            public TerminalPanel.Config terminalConfig() {
                return none.terminalConfig();
            }

            @Override
            public TerminalPalette terminalPalette() {
                return none.terminalPalette();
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
                return f -> listening.get();
            }

            @Override
            public List<AdeRunningApps.Parent> parents(long pid) {
                return List.of();
            }

            @Override
            public @Nullable ChatBrowsers browsers() {
                return ChatBrowsers.ifMade();
            }
        };
    }

    private static AdePane.Context chat(Path folder) {
        SessionRecord record = SessionRecord.create("claude", folder.toString(), "Chat", 1_000L);
        return new AdePane.Context(new TranscriptModel(), folder, null, record);
    }

    private FakeBrowserEngine.Tab openAndShow(AdePane.Context chat, String url) throws Exception {
        FxTestSupport.runOnFx(() -> {
            pane.followChat(chat);
            pane.open(url);
        });
        Await.until(() -> engine.opened.size() == 1, "the chat's tab made");
        FakeBrowserEngine.Tab tab = engine.opened.getFirst();
        Await.until(() -> tab.calls.contains("navigate " + AdePreviewPane.normalize(url)), "the page opened");
        Await.until(tab::casting, "frames asked for");
        frame(tab, 1);
        settled();
        return tab;
    }

    /**
     * Waits until the page's load has ended and the pane was laid out after it. The frame shows before the load's end
     * reaches the FX thread; until it does, the "Loading" line above the page takes room, and once it goes the page
     * area grows and the frame with it. A point worked out before then is another page point after: on a loaded
     * machine, the move, the click or the wheel of {@link #theMouseWheelKeysAndInputMethodGoToThePageWhereTheyHappened}
     * never reached the page point it waited for (a flake; {@link #aPointWorkedOutWhileThePageLoadsMovesOnceItLoaded}).
     */
    private void settled() throws InterruptedException {
        FxTestSupport.awaitFxCondition(
                () -> !pane.busy().get() && !pane.view().isNeedsLayout(), "the load ended and the pane laid out");
    }

    private void frame(FakeBrowserEngine.Tab tab, int ack) throws Exception {
        long before = FxTestSupport.callOnFx(() -> pane.frames().drawn());
        assertTrue(tab.send(new BrowserTab.Frame(AdePreviewFramesFxTest.jpeg(400, 300), ack, 800, 600)));
        FxTestSupport.awaitFxCondition(() -> pane.frames().drawn() > before, "frame " + ack + " drawn");
        Await.until(() -> tab.acks.contains(ack), "frame " + ack + " acknowledged");
    }

    /** The scene point of the page point ({@code x}, {@code y}) as the frame shows it. */
    private Point2D at(double x, double y) throws Exception {
        return FxTestSupport.callOnFx(() -> sceneAt(x, y));
    }

    /** As {@link #at}, on the FX thread: the point as the frame shows it in this turn. */
    private Point2D sceneAt(double x, double y) {
        double w = pane.image().getLayoutBounds().getWidth();
        double h = pane.image().getLayoutBounds().getHeight();
        return pane.page().localToScene(x / 800 * w, y / 600 * h);
    }

    /** As {@link #mouse}, at page point ({@code x}, {@code y}) as the frame shows it in the turn the event fires. */
    private void mouseAt(javafx.event.EventType<MouseEvent> type, double x, double y, int clicks) throws Exception {
        FxTestSupport.runOnFx(() -> fire(type, sceneAt(x, y), clicks));
    }

    private void mouse(javafx.event.EventType<MouseEvent> type, Point2D p, int clicks) throws Exception {
        FxTestSupport.runOnFx(() -> fire(type, p, clicks));
    }

    private void fire(javafx.event.EventType<MouseEvent> type, Point2D p, int clicks) {
        Event.fireEvent(
                pane.page(),
                new MouseEvent(
                        type,
                        p.getX(),
                        p.getY(),
                        0,
                        0,
                        MouseButton.PRIMARY,
                        clicks,
                        false,
                        false,
                        false,
                        false,
                        type == MouseEvent.MOUSE_PRESSED,
                        false,
                        false,
                        false,
                        false,
                        false,
                        null));
    }

    private void key(javafx.event.EventType<KeyEvent> type, String character, KeyCode code, boolean shift, boolean ctrl)
            throws Exception {
        FxTestSupport.runOnFx(
                () -> Event.fireEvent(pane.page(), new KeyEvent(type, character, "", code, shift, ctrl, false, false)));
    }

    /** Presses {@code code} with the platform's shortcut key held: Command on macOS, Control elsewhere. */
    private void shortcutKey(KeyCode code) throws Exception {
        boolean mac = Os.isMac();
        FxTestSupport.runOnFx(() -> Event.fireEvent(
                pane.page(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, !mac, false, mac)));
    }

    @Test
    void followingAChatStartsNoBrowserAndOffersItsRunningApps() throws Exception {
        listening = List.of(new ListeningProcess(
                ProcessHandle.current().pid(), List.of(APP_PORT), List.of("node", "vite"), folder));
        FxTestSupport.runOnFx(() -> pane.followChat(chat(folder)));

        FxTestSupport.awaitFxCondition(() -> pane.emptyButtons().size() == 1, "the running app offered");
        FxTestSupport.runOnFx(() -> {
            assertEquals(AdePreviewPane.Empty.NO_PAGE, pane.emptyState());
            assertEquals(tr("ade.previewPane.noPage"), pane.emptyText());
            assertTrue(pane.emptyButtons().getFirst().getText().contains("localhost:" + APP_PORT));
            assertTrue(pane.backButton().isDisabled(), "nothing to go back to");
        });
        assertEquals(0, engine.starts.get(), "a chat shown starts no browser");
        assertTrue(engine.opened.isEmpty());

        FxTestSupport.runOnFx(() -> pane.emptyButtons().getFirst().fire());
        Await.until(() -> engine.opened.size() == 1, "the app's address opened the chat's tab");
        FakeBrowserEngine.Tab tab = engine.opened.getFirst();
        Await.until(() -> tab.calls.contains("navigate http://localhost:" + APP_PORT), "the app opened");
        Await.until(tab::casting, "frames asked for");
        frame(tab, 1);
        FxTestSupport.runOnFx(() -> {
            assertEquals(AdePreviewPane.Empty.NONE, pane.emptyState(), "the page shows");
            assertEquals("http://localhost:" + APP_PORT, pane.address().getText());
            assertFalse(pane.backButton().isDisabled());
            assertNotNull(pane.image().getImage());
        });
        FxTestSupport.awaitFxCondition(() -> !pane.busy().get(), "the load ended");
        assertTrue(tab.calls.stream().anyMatch(c -> c.startsWith("viewport ")), "Fit lays the page out at the pane");
    }

    @Test
    void theMouseWheelKeysAndInputMethodGoToThePageWhereTheyHappened() throws Exception {
        FakeBrowserEngine.Tab tab = openAndShow(chat(folder), "5173");

        mouse(MouseEvent.MOUSE_MOVED, at(100, 100), 0);
        Await.until(() -> tab.calls.contains("mouse MOVED 100,100 NONE 0 0"), "the move");
        // The point is worked out in the turn the event is fired in: worked out a turn before, a layout between (the
        // address row's buttons, a frame's size) moved it off 400,300 and the exact call never came (a flake).
        mouseAt(MouseEvent.MOUSE_PRESSED, 400, 300, 1);
        mouseAt(MouseEvent.MOUSE_RELEASED, 400, 300, 1);
        Await.until(() -> tab.calls.stream().anyMatch(c -> c.startsWith("mouse RELEASED")), "the click");
        assertTrue(tab.calls.contains("mouse RELEASED 400,300 LEFT 1 0"), tab.calls.toString());
        assertTrue(tab.calls.contains("mouse PRESSED 400,300 LEFT 1 0"), tab.calls.toString());
        assertTrue(FxTestSupport.callOnFx(() -> pane.page().isFocused()), "a click gives the page the keys");

        key(KeyEvent.KEY_TYPED, "h", KeyCode.UNDEFINED, false, false);
        Await.until(() -> tab.calls.contains("key up h KeyH 72 [] 0"), "h typed");
        assertTrue(tab.calls.contains("key down h KeyH 72 [h] 0"));
        key(KeyEvent.KEY_PRESSED, "", KeyCode.ENTER, false, false);
        key(KeyEvent.KEY_RELEASED, "", KeyCode.ENTER, false, false);
        Await.until(() -> tab.calls.contains("key up Enter Enter 13 [] 0"), "Enter");
        assertTrue(tab.calls.contains("key down Enter Enter 13 [\r] 0"));
        key(KeyEvent.KEY_PRESSED, "", KeyCode.A, false, true);
        Await.until(() -> tab.calls.contains("key down a KeyA 65 [] 2"), "Ctrl+A, the page's select all");
        key(KeyEvent.KEY_PRESSED, "", KeyCode.A, false, false);
        key(KeyEvent.KEY_TYPED, "\u0001", KeyCode.UNDEFINED, false, true); // Ctrl+A's control character
        key(KeyEvent.KEY_PRESSED, "", KeyCode.TAB, false, false);
        Await.until(() -> tab.calls.contains("key down Tab Tab 9 [] 0"), "Tab is the page's");
        assertTrue(FxTestSupport.callOnFx(() -> pane.page().isFocused()), "Tab did not move the focus");

        FxTestSupport.runOnFx(() -> Event.fireEvent(
                pane.page(),
                new ScrollEvent(
                        ScrollEvent.SCROLL,
                        sceneAt(400, 300).getX(),
                        sceneAt(400, 300).getY(),
                        0,
                        0,
                        false,
                        false,
                        false,
                        false,
                        false,
                        false,
                        0,
                        -40,
                        0,
                        -40,
                        ScrollEvent.HorizontalTextScrollUnits.NONE,
                        0,
                        ScrollEvent.VerticalTextScrollUnits.NONE,
                        0,
                        0,
                        null)));
        Await.until(() -> tab.calls.contains("wheel 400,300 0,40"), "the wheel, down positive");

        FxTestSupport.runOnFx(() -> {
            Event.fireEvent(
                    pane.page(),
                    new InputMethodEvent(
                            InputMethodEvent.INPUT_METHOD_TEXT_CHANGED,
                            List.of(new InputMethodTextRun("か", InputMethodHighlight.UNSELECTED_RAW)),
                            "",
                            1));
            Event.fireEvent(
                    pane.page(), new InputMethodEvent(InputMethodEvent.INPUT_METHOD_TEXT_CHANGED, List.of(), "日本", 0));
        });
        // The commit and the end of the composition go in one call to the page, the insert first: wait for the last.
        Await.until(() -> tab.calls.contains("compose  0-0"), "the composition ended");
        assertTrue(tab.calls.contains("insert 日本"), "the committed text");
        assertTrue(tab.calls.contains("compose か 1-1"), tab.calls.toString());
        assertEquals(
                1,
                tab.calls.stream().filter(c -> c.startsWith("key down a ")).count(),
                "a printable key goes once, as its character; a shortcut's character goes nowhere");

        key(KeyEvent.KEY_PRESSED, "", KeyCode.ESCAPE, true, false);
        assertTrue(FxTestSupport.callOnFx(() -> pane.address().isFocused()), "Shift+Esc leaves the page");
        assertFalse(tab.calls.stream().anyMatch(c -> c.contains("Escape")), "and is not sent");
    }

    @Test
    void aHiddenPaneAsksNoFramesAndAsksAgainWhenShown() throws Exception {
        AdePane.Context chat = chat(folder);
        FakeBrowserEngine.Tab tab = openAndShow(chat, "localhost:3000");

        assertTrue(FxTestSupport.callOnFx(pane::keepingAlive), "a page watched is not ended as idle");
        FxTestSupport.runOnFx(() -> pane.follow(null)); // AdePanes hides it
        Await.until(() -> !tab.casting(), "the screencast stopped");
        assertFalse(FxTestSupport.callOnFx(pane::keepingAlive), "hidden, the idle end applies again");
        assertTrue(tab.calls.contains("stopScreencast"));
        assertFalse(tab.send(new BrowserTab.Frame(AdePreviewFramesFxTest.jpeg(4, 4), 9, 4, 4)), "no frames come");
        assertFalse(tab.closed(), "the tab runs on, hidden");

        FxTestSupport.runOnFx(() -> pane.followChat(chat)); // shown again
        Await.until(tab::casting, "frames asked for again");
        frame(tab, 2);

        FxTestSupport.runOnFx(() -> stage.setIconified(true));
        if (FxTestSupport.callOnFx(stage::isIconified)) { // where the platform minimises at all
            Await.until(() -> !tab.casting(), "a minimised window asks no frames");
            FxTestSupport.runOnFx(() -> stage.setIconified(false));
            Await.until(tab::casting, "and asks again when restored");
        }
    }

    @Test
    void sizesAndBackForwardAndReloadActOnTheTab() throws Exception {
        FakeBrowserEngine.Tab tab = openAndShow(chat(folder), "http://localhost:8080/");
        FxTestSupport.runOnFx(() -> pane.choosePreset(AdePreviewPane.Preset.MOBILE));
        Await.until(() -> tab.calls.contains("viewport 375x812 mobile"), "a phone's size");
        FxTestSupport.runOnFx(() -> pane.choosePreset(AdePreviewPane.Preset.DESKTOP));
        Await.until(() -> tab.calls.contains("viewport 1280x800"), "a desktop's");
        assertEquals(
                tr("ade.previewPane.size.desktop"),
                FxTestSupport.callOnFx(() -> pane.sizeList().getText()));
        assertTrue(
                FxTestSupport.callOnFx(() -> pane.sizeList().getItems().stream()
                        .anyMatch(i -> i instanceof javafx.scene.control.RadioMenuItem r
                                && r.isSelected()
                                && r.getText().equals(tr("ade.previewPane.size.desktop")))),
                "the list's row for the size is checked");

        CommandRegistry registry = new CommandRegistry();
        AdePreviewPane.register(registry, () -> pane);
        FxTestSupport.runOnFx(() -> {
            registry.run(AdePreviewPane.BACK);
            registry.run(AdePreviewPane.FORWARD);
            registry.run(AdePreviewPane.RELOAD);
            registry.run(AdePreviewPane.ADDRESS);
        });
        Await.until(() -> tab.calls.contains("reload"), "Reload");
        assertTrue(tab.calls.contains("go -1") && tab.calls.contains("go 1"), tab.calls.toString());
        assertTrue(FxTestSupport.callOnFx(() -> pane.address().isFocused()), "Go to Address");

        tab.moveTo("http://localhost:8080/next"); // a link in the page
        FxTestSupport.runOnFx(() -> pane.page().requestFocus());
        tab.moveTo("http://localhost:8080/after");
        FxTestSupport.awaitFxCondition(
                () -> pane.address().getText().equals("http://localhost:8080/after"), "the address follows the page");
        FxTestSupport.runOnFx(() -> {
            pane.address().requestFocus();
            pane.address().setText("localhost:9"); // the user is typing another
        });
        tab.moveTo("http://localhost:8080/later");
        FxTestSupport.drainFx();
        assertEquals(
                "localhost:9", FxTestSupport.callOnFx(() -> pane.address().getText()), "what the user typed stays");

        CommandRegistry none = new CommandRegistry();
        AdePreviewPane.register(none, () -> null);
        FxTestSupport.runOnFx(() -> none.run(AdePreviewPane.RELOAD)); // the pane is not shown: nothing
    }

    /**
     * G13: the size list's Light / Dark / System rows tell the chat's tab its {@code prefers-color-scheme} through CDP
     * {@code Emulation.setEmulatedMedia}; the tab keeps it while it lives, so the list shows it again when the chat
     * comes back, and a chat with no page has none to set.
     */
    @Test
    void theColourSchemeIsSetOnTheTabAndKeptWhileItLives() throws Exception {
        AdePane.Context first = chat(folder);
        FakeBrowserEngine.Tab tab = openAndShow(first, "http://localhost:8080/");
        assertEquals(AdePreviewPane.Scheme.SYSTEM, FxTestSupport.callOnFx(pane::scheme));

        CommandRegistry registry = new CommandRegistry();
        AdePreviewPane.register(registry, () -> pane);
        FxTestSupport.runOnFx(() -> registry.run(AdePreviewPane.SCHEME_DARK));
        Await.until(() -> tab.calls.contains("colorScheme dark"), "the tab told dark");
        assertEquals("dark", tab.colorScheme());
        assertEquals(
                tr("ade.previewPane.sizeAndScheme", tr("ade.previewPane.size.fit"), tr("ade.previewPane.scheme.dark")),
                FxTestSupport.callOnFx(() -> pane.sizeList().getText()),
                "the list names the scheme beside the size");

        AdePane.Context other = chat(folder);
        FxTestSupport.runOnFx(() -> pane.followChat(other)); // another chat, with no page
        assertEquals(AdePreviewPane.Scheme.SYSTEM, FxTestSupport.callOnFx(pane::scheme));
        assertFalse(
                FxTestSupport.callOnFx(() -> pane.chooseScheme(AdePreviewPane.Scheme.LIGHT)),
                "no page: nothing to tell");
        assertEquals(AdePreviewPane.Scheme.SYSTEM, FxTestSupport.callOnFx(pane::scheme));

        FxTestSupport.runOnFx(() -> pane.followChat(first)); // back: its tab still has dark
        FxTestSupport.awaitFxCondition(() -> pane.scheme() == AdePreviewPane.Scheme.DARK, "the tab's scheme shown");

        FxTestSupport.runOnFx(() -> registry.run(AdePreviewPane.SCHEME_SYSTEM));
        Await.until(() -> tab.calls.contains("colorScheme system"), "the system's again");
        assertNull(tab.colorScheme());
    }

    @Test
    void withNoBrowserThePageCanOpenInTheUsersOwn() throws Exception {
        engine.failStart = new BrowserException(BrowserException.Reason.NOT_FOUND, "searched the usual places");
        FxTestSupport.runOnFx(() -> {
            pane.followChat(chat(folder));
            pane.open("localhost:4000");
        });
        FxTestSupport.awaitFxCondition(
                () -> pane.emptyState() == AdePreviewPane.Empty.NO_BROWSER, "the no-browser state");
        FxTestSupport.runOnFx(() -> {
            assertEquals(tr("ade.previewPane.noBrowser"), pane.emptyText());
            assertFalse(pane.busy().get());
            Button system = pane.emptyButtons().getFirst();
            assertEquals(tr("ade.previewPane.openInBrowser"), system.getText());
            system.fire();
        });
        assertEquals(List.of("http://localhost:4000"), opened);
    }

    /**
     * ADE UI/UX review 2026-12-11, W28: "Open in Your Browser" is in the address row, for the page shown, not only
     * once the browser is gone; off until a page was opened.
     */
    @Test
    void theAddressRowOpensThePageInTheUsersOwnBrowser() throws Exception {
        FxTestSupport.runOnFx(() -> {
            pane.followChat(chat(folder));
            assertTrue(pane.externalButton().isDisabled(), "no page yet");
            assertFalse(pane.openExternally());
        });
        openAndShow(chat(folder), "localhost:5050");
        FxTestSupport.runOnFx(() -> {
            Button external = pane.externalButton();
            assertFalse(external.isDisabled());
            assertTrue(external.isVisible() && external.isManaged(), "in the row with the page");
            assertTrue(external.getTooltip() != null || external.getAccessibleText() != null);
            external.fire();
        });
        assertEquals(List.of("http://localhost:5050"), opened, "the page shown, in the system browser");
        com.editora.command.CommandRegistry registry = new com.editora.command.CommandRegistry();
        AdePreviewPane.register(registry, () -> pane);
        FxTestSupport.runOnFx(() -> registry.run(AdePreviewPane.OPEN_EXTERNAL));
        assertEquals(2, opened.size(), "its command does the same");
    }

    @Test
    void aBrowserThatExitsLeavesAStateThatOpensThePageAgain() throws Exception {
        FakeBrowserEngine.Tab tab = openAndShow(chat(folder), "localhost:4000");
        engine.crash();
        FxTestSupport.awaitFxCondition(() -> pane.emptyState() == AdePreviewPane.Empty.EXITED, "the exited state");
        FxTestSupport.runOnFx(() -> {
            assertNull(pane.tab());
            assertFalse(pane.casting());
            assertFalse(pane.reloadButton().isDisabled(), "Reload opens it again");
            assertEquals(
                    tr("ade.previewPane.openAgain"),
                    pane.emptyButtons().getFirst().getText());
            pane.emptyButtons().getFirst().fire();
        });
        Await.until(() -> engine.opened.size() == 2, "a new tab in a new browser");
        assertTrue(tab.calls.contains("navigate http://localhost:4000"));
        Await.until(() -> engine.opened.get(1).calls.contains("navigate http://localhost:4000"), "opened again");
    }

    @Test
    void aPageThatFailsSaysWhyAndABadAddressIsRefused() throws Exception {
        FakeBrowserEngine.Tab tab = openAndShow(chat(folder), "localhost:4000");
        tab.failNavigate = new BrowserException(BrowserException.Reason.PAGE_FAILED, "net::ERR_CONNECTION_REFUSED");
        FxTestSupport.runOnFx(() -> pane.open("localhost:4001"));
        FxTestSupport.awaitFxCondition(
                () -> pane.statusText().contains("ERR_CONNECTION_REFUSED"), "the browser's reason shown");
        FxTestSupport.runOnFx(() -> {
            assertFalse(pane.busy().get());
            pane.open("chrome://settings");
            assertEquals(tr("ade.previewPane.badAddress", "chrome://settings"), pane.statusText());
            pane.open("   ");
            assertEquals("", pane.statusText());
        });
    }

    @Test
    void anotherChatHasItsOwnTabAndComingBackFindsTheFirstAsItWas() throws Exception {
        AdePane.Context first = chat(folder);
        FakeBrowserEngine.Tab tab = openAndShow(first, "localhost:4000");
        AdePane.Context second = chat(folder);
        FxTestSupport.runOnFx(() -> pane.followChat(second));
        Await.until(() -> !tab.casting(), "the first chat's frames stop");
        FxTestSupport.runOnFx(() -> {
            assertEquals(AdePreviewPane.Empty.NO_PAGE, pane.emptyState(), "the second chat has no page");
            assertNull(pane.tab());
            assertEquals("", pane.address().getText());
        });
        assertEquals(1, engine.opened.size(), "showing a chat makes no tab");

        FxTestSupport.runOnFx(() -> {
            pane.address().requestFocus(); // where the focus goes by itself once the page area hides
            pane.followChat(first);
        });
        Await.until(tab::casting, "the first chat's tab shows again");
        FxTestSupport.awaitFxCondition(() -> pane.tab() == tab, "adopted");
        FxTestSupport.awaitFxCondition(
                () -> pane.address().getText().equals("http://localhost:4000"), "with its address");
        frame(tab, 3);

        FxTestSupport.runOnFx(() -> pane.followChat(new AdePane.Context(new TranscriptModel(), null, null, null)));
        FxTestSupport.runOnFx(() -> {
            assertEquals(AdePreviewPane.Empty.NO_CHAT, pane.emptyState());
            assertTrue(pane.address().isDisabled());
        });
        FxTestSupport.runOnFx(() -> pane.open("localhost:1")); // no chat: nothing opens
        assertEquals(1, engine.opened.size());
        assertSame(tab, engine.opened.getFirst());
    }

    /**
     * The clipboard keys are the platform's: Command-C/X/V on macOS, Control elsewhere. Run as each OS (through
     * {@link Os#override}), so a test that pressed Control-C everywhere cannot pass on Linux and time out on a Mac.
     */
    @ParameterizedTest
    @EnumSource(Os.Kind.class)
    void theClipboardKeysOtherButtonsAndTheInputMethodWork(Os.Kind os) throws Exception {
        Os.override(os);
        FakeBrowserEngine.Tab tab = openAndShow(chat(folder), "localhost:4000");
        tab.selected = "picked";
        shortcutKey(KeyCode.C);
        FxTestSupport.awaitFxCondition(
                () -> "picked"
                        .equals(javafx.scene.input.Clipboard.getSystemClipboard()
                                .getString()),
                "the shortcut key and C copied the page's selection");
        shortcutKey(KeyCode.X);
        Await.until(() -> tab.calls.contains("key up Backspace Backspace 8 [] 0"), "the shortcut key and X deleted it");
        FxTestSupport.runOnFx(() -> {
            javafx.scene.input.ClipboardContent content = new javafx.scene.input.ClipboardContent();
            content.putString("pasted");
            javafx.scene.input.Clipboard.getSystemClipboard().setContent(content);
        });
        shortcutKey(KeyCode.V);
        Await.until(() -> tab.calls.contains("insert pasted"), "the shortcut key and V");
        assertFalse(tab.calls.stream().anyMatch(c -> c.startsWith("key down c ")), "the copy is not also sent");

        for (MouseButton b : List.of(MouseButton.SECONDARY, MouseButton.MIDDLE)) {
            // The point is found in the turn that presses it: a layout between the two would move the frame under it.
            FxTestSupport.runOnFx(() -> {
                Point2D p = sceneAt(10, 20);
                Event.fireEvent(
                        pane.page(),
                        new MouseEvent(
                                MouseEvent.MOUSE_PRESSED,
                                p.getX(),
                                p.getY(),
                                0,
                                0,
                                b,
                                1,
                                false,
                                false,
                                false,
                                false,
                                false,
                                b == MouseButton.MIDDLE,
                                b == MouseButton.SECONDARY,
                                false,
                                false,
                                false,
                                null));
            });
        }
        // Waited for with the calls in the message: a press that went missing or landed elsewhere says which.
        assertTrue(
                Await.holdsWithin(() -> tab.calls.contains("mouse PRESSED 10,20 MIDDLE 1 0"), Await.DEFAULT_TIMEOUT),
                () -> "the middle button: " + tab.calls);
        assertTrue(tab.calls.contains("mouse PRESSED 10,20 RIGHT 1 0"), tab.calls.toString());

        FxTestSupport.runOnFx(() -> {
            var ime = pane.page().getInputMethodRequests();
            assertNotNull(ime.getTextLocation(0), "where the candidates show");
            assertEquals(0, ime.getLocationOffset(1, 1));
            assertEquals("", ime.getSelectedText());
            ime.cancelLatestCommittedText();
        });
    }

    @Test
    void focusGoesWhereThePaneCanBeUsedAndHidingWithNoChatStopsTheFrames() throws Exception {
        FxTestSupport.runOnFx(() -> {
            pane.focus();
            assertFalse(pane.address().isFocused(), "no chat: the empty state's text, not a disabled address");
            pane.followChat(chat(folder));
            pane.focus();
            assertTrue(pane.address().isFocused(), "no page yet: the address");
        });
        FakeBrowserEngine.Tab tab = openAndShow(chat(folder), "localhost:4000");
        FxTestSupport.runOnFx(() -> {
            pane.address().requestFocus();
            pane.focus();
            assertTrue(pane.page().isFocused(), "a page: the page");
            pane.followChat(null); // the window lost its chats
        });
        Await.until(() -> !tab.casting(), "hidden");
        FxTestSupport.runOnFx(() -> pane.follow(new TranscriptModel())); // a model shown changes nothing
        assertFalse(tab.casting());
    }

    /** A closed pane no longer hears the app's browser, which outlives it: before, each closed pane stayed reachable. */
    @Test
    void aDisposedPaneLeavesNoListenerOnTheBrowser() throws Exception {
        ChatBrowsers browsers = ChatBrowsers.ifMade();
        assertNotNull(browsers);
        int before = FakeBrowserEngine.exitListeners(browsers);
        openAndShow(chat(folder), "localhost:4000");
        assertEquals(before + 1, FakeBrowserEngine.exitListeners(browsers));
        FxTestSupport.runOnFx(pane::dispose);
        assertEquals(before, FakeBrowserEngine.exitListeners(browsers));
        pane = null;
    }

    @Test
    void reloadAfterTheBrowserExitedOpensThePageAgain() throws Exception {
        openAndShow(chat(folder), "localhost:4000");
        engine.crash();
        FxTestSupport.awaitFxCondition(() -> pane.emptyState() == AdePreviewPane.Empty.EXITED, "exited");
        FxTestSupport.runOnFx(() -> pane.reloadButton().fire());
        Await.until(() -> engine.opened.size() == 2, "a new tab");
        Await.until(() -> engine.opened.get(1).calls.contains("navigate http://localhost:4000"), "opened again");
    }

    // --- the agent driving (B3) -----------------------------------------------------------------------------------

    @Test
    void whileTheAgentDrivesThePaneSaysSoDropsTheUsersInputAndStopTakesOver() throws Exception {
        AdePane.Context chat = chat(folder);
        String id = chat.record().id();
        FakeBrowserEngine.Tab tab = openAndShow(chat, "localhost:4000");
        ChatBrowsers browsers = ChatBrowsers.ifMade();
        assertNotNull(browsers);
        assertFalse(FxTestSupport.callOnFx(pane::drivingShown));
        java.util.concurrent.atomic.AtomicBoolean stopped = new java.util.concurrent.atomic.AtomicBoolean();
        Runnable end = browsers.drive(id, () -> stopped.set(true));
        FxTestSupport.awaitFxCondition(pane::drivingShown, "the agent is using this page");
        assertEquals(
                tr("ade.previewPane.driving"),
                FxTestSupport.callOnFx(() -> ((javafx.scene.control.Label) ((javafx.scene.layout.HBox)
                                        pane.takeOverButton().getParent())
                                .getChildren()
                                .get(0))
                        .getText()));
        assertEquals(
                tr("ade.previewPane.stopAgent.tip"),
                FxTestSupport.callOnFx(() -> pane.takeOverButton().getAccessibleText()));

        tab.calls.clear();
        mouse(MouseEvent.MOUSE_MOVED, at(90, 90), 0);
        mouse(MouseEvent.MOUSE_PRESSED, at(100, 100), 1);
        key(KeyEvent.KEY_PRESSED, "", KeyCode.TAB, false, false);
        FxTestSupport.runOnFx(() -> pane.takeOverButton().fire());
        assertTrue(stopped.get(), "Stop cancels the agent's call");
        end.run(); // the call ends
        FxTestSupport.awaitFxCondition(() -> !pane.drivingShown(), "the page is the user's again");
        mouse(MouseEvent.MOUSE_RELEASED, at(100, 100), 1);
        Await.until(() -> tab.calls.stream().anyMatch(c -> c.startsWith("mouse RELEASED")), "the user's input");
        assertTrue(
                tab.calls.stream()
                        .noneMatch(c ->
                                c.startsWith("mouse PRESSED") || c.startsWith("mouse MOVED") || c.startsWith("key")),
                "what the user did while the agent drove was dropped: " + tab.calls);

        // Another chat's agent driving is not this pane's.
        Runnable other = browsers.drive("another-chat", () -> {});
        FxTestSupport.runOnFx(() -> {});
        assertFalse(FxTestSupport.callOnFx(pane::drivingShown));
        other.run();

        int listeners = FakeBrowserEngine.drivingListeners(browsers);
        FxTestSupport.runOnFx(pane::dispose);
        assertEquals(listeners - 1, FakeBrowserEngine.drivingListeners(browsers), "a closed pane stops hearing");
        pane = null;
    }

    /**
     * The pane takes the agent's tab while the agent's first call is still loading its page. The page loads after
     * the pane read where the tab was (about:blank) but before the pane hears the tab's navigations: the address still
     * shows the page. It kept about:blank when the pane read the address before it listened (a 30 s flake in
     * aTabTheAgentOpenedShowsInThePane… on a loaded machine).
     */
    @Test
    void aPageThatLoadsWhileThePaneTakesTheAgentsTabStillFillsTheAddress() throws Exception {
        AdePane.Context chat = chat(folder);
        String id = chat.record().id();
        FxTestSupport.runOnFx(() -> pane.followChat(chat));
        ChatBrowsers browsers = ChatBrowsers.ifMade();
        assertNotNull(browsers);
        browsers.tab(id); // the agent's first call made the chat's tab, still on about:blank
        FakeBrowserEngine.Tab tab = engine.opened.getFirst();
        CountDownLatch slowConnection = new CountDownLatch(1);
        tab.holdOnNavigated = slowConnection;

        Runnable end = browsers.drive(id, () -> {}); // the pane hears the agent drive and takes the tab
        Await.until(() -> tab.navigatedAsked, "the pane asks to hear the tab's navigations");
        tab.moveTo("http://localhost:5173/"); // the page loads before the pane's listener is in
        slowConnection.countDown();
        end.run();

        FxTestSupport.awaitFxCondition(
                () -> pane.address().getText().equals("http://localhost:5173/"), "the address shows the page");
    }

    @Test
    void aTabTheAgentOpenedShowsInThePaneAndTheUsersSitesAreTheChats() throws Exception {
        AdePane.Context chat = chat(folder);
        String id = chat.record().id();
        FxTestSupport.runOnFx(() -> pane.followChat(chat));
        ChatBrowsers browsers = ChatBrowsers.ifMade();
        assertNotNull(browsers);
        assertEquals(AdePreviewPane.Empty.NO_PAGE, FxTestSupport.callOnFx(pane::emptyState));

        // The agent's first call makes the chat's tab and opens its app: the pane shows it.
        Runnable end = browsers.drive(id, () -> {});
        BrowserTab tab = browsers.tab(id);
        tab.navigate("http://localhost:5173/", java.time.Duration.ofSeconds(1));
        end.run();
        FxTestSupport.awaitFxCondition(() -> pane.emptyState() == AdePreviewPane.Empty.NONE, "the agent's page shows");
        FxTestSupport.awaitFxCondition(() -> pane.address().getText().equals("http://localhost:5173/"), "its address");

        // An address the user types is a site the chat's agent may open too.
        assertFalse(browsers.userOpened(id, "https://example.com/other"));
        FxTestSupport.runOnFx(() -> pane.open("https://example.com/start"));
        assertTrue(browsers.userOpened(id, "https://example.com/other"));
        assertFalse(browsers.userOpened("another-chat", "https://example.com/other"));
    }

    // --- console and network (B4) ---------------------------------------------------------------------------------

    @Test
    void aShownTabRecordsItsConsoleAndTheStripListsTheCurrentPagesErrorsAndFailedRequests() throws Exception {
        FakeBrowserEngine.Tab tab = openAndShow(chat(folder), "localhost:3000");
        Await.until(() -> tab.calls.contains("log"), "showing the tab asks for its console and network");
        FxTestSupport.awaitFxCondition(() -> pane.console().view().isVisible(), "the strip shows with a tab");
        assertFalse(FxTestSupport.callOnFx(() -> pane.console().unfolded()), "folded by default");
        assertEquals(0, FxTestSupport.callOnFx(() -> pane.count().get()));

        tab.console("log", "hello");
        tab.console("warning", "careful");
        tab.request("GET", "http://localhost:3000/ok", 200);
        tab.console("error", "Uncaught Error: boom");
        tab.request("GET", "http://localhost:3000/api/items", 404);
        tab.failedRequest("http://localhost:9/down", "net::ERR_CONNECTION_REFUSED");
        FxTestSupport.awaitFxCondition(() -> pane.count().get() == 3, "an error and two failed requests counted");
        FxTestSupport.runOnFx(() -> {
            assertEquals(
                    tr("ade.previewPane.console.summary", 1, 2), pane.console().summaryText());
            assertTrue(pane.console().rows().isEmpty(), "folded, it lists nothing");
        });

        FxTestSupport.runOnFx(() -> pane.console().toggleButton().fire());
        List<AdePreviewConsole.Line> rows =
                FxTestSupport.callOnFx(() -> pane.console().rows());
        assertEquals(3, rows.size(), "" + rows);
        assertTrue(rows.get(0).text().startsWith("Uncaught Error: boom"), "by time: " + rows);
        assertEquals("GET 404 http://localhost:3000/api/items", rows.get(1).text());
        assertTrue(rows.get(2).text().contains("net::ERR_CONNECTION_REFUSED"));
        assertEquals(
                tr("ade.previewPane.console.request", rows.get(1).text()),
                rows.get(1).spoken());
        assertEquals(
                tr("ade.previewPane.console.error", rows.get(0).text()),
                rows.get(0).spoken());

        // Copy, from the row menu or the command, puts the selected rows on the clipboard, one per line.
        CommandRegistry copying = new CommandRegistry();
        FxTestSupport.runOnFx(() -> {
            javafx.scene.control.ListView<AdePreviewConsole.Line> list =
                    pane.console().listView();
            assertNotNull(list.getContextMenu(), "a row menu");
            assertFalse(pane.console().copySelected(), "nothing selected, nothing copied");
            list.getSelectionModel().selectIndices(0, 1);
            AdePreviewPane.register(copying, () -> pane);
            copying.run(AdePreviewConsole.COPY);
            assertEquals(
                    rows.get(0).text() + "\n" + rows.get(1).text(),
                    javafx.scene.input.Clipboard.getSystemClipboard().getString());
        });

        // Clear empties the strip and the count; the agent's readings keep it all.
        FxTestSupport.runOnFx(() -> pane.console().clearButton().fire());
        FxTestSupport.runOnFx(() -> {
            assertEquals(0, pane.count().get());
            assertTrue(pane.console().rows().isEmpty());
            assertTrue(pane.console().clearButton().isDisabled(), "nothing to clear");
        });
        assertEquals(3, tab.pageLog.messages().size(), "the log keeps them for the agent");

        // A new page starts the strip again: the old page's problems do not count.
        tab.console("error", "old page's late error");
        FxTestSupport.awaitFxCondition(() -> pane.count().get() == 1, "counted");
        tab.newPage("http://localhost:3000/next");
        FxTestSupport.awaitFxCondition(() -> pane.count().get() == 0, "a new page");
        tab.request("GET", "http://localhost:3000/next/api", 500);
        FxTestSupport.awaitFxCondition(() -> pane.count().get() == 1, "the new page's failed request");

        // The command folds and unfolds it.
        CommandRegistry registry = new CommandRegistry();
        FxTestSupport.runOnFx(() -> {
            AdePreviewPane.register(registry, () -> pane);
            registry.run(AdePreviewPane.CONSOLE);
            assertFalse(pane.console().unfolded());
            registry.run(AdePreviewPane.CONSOLE);
            assertTrue(pane.console().unfolded());
        });
    }

    @Test
    void aTabThePaneNeverShowedRecordsNothingAndAHiddenPaneTurnsNothingOn() throws Exception {
        AdePane.Context chat = chat(folder);
        String id = chat.record().id();
        FxTestSupport.runOnFx(() -> pane.followChat(chat));
        FxTestSupport.runOnFx(() -> pane.follow(null)); // hidden
        ChatBrowsers browsers = ChatBrowsers.ifMade();
        assertNotNull(browsers);

        // The agent opens and uses the chat's tab while the pane is hidden: nothing asks for the console.
        Runnable end = browsers.drive(id, () -> {});
        BrowserTab tab = browsers.tab(id);
        tab.navigate("http://localhost:5173/", java.time.Duration.ofSeconds(1));
        end.run();
        FakeBrowserEngine.Tab fake = engine.opened.getFirst();
        FxTestSupport.awaitFxCondition(() -> pane.tab() == tab, "the pane adopts the agent's tab, hidden");
        FxTestSupport.runOnFx(() -> {});
        assertNull(fake.loggedSoFar(), "hidden, the pane turns on no console");
        assertFalse(fake.calls.contains("log"));

        // The agent's browser_console turns it on: the hidden pane counts it.
        Runnable again = browsers.drive(id, () -> {});
        fake.log();
        again.run();
        fake.console("error", "Uncaught TypeError: x");
        FxTestSupport.awaitFxCondition(() -> pane.count().get() == 1, "counted while hidden");
    }

    @Test
    void aPageThatThrowsWithoutEndAsksTheFxThreadForOneRefreshAtATime() throws Exception {
        List<Runnable> queued = new CopyOnWriteArrayList<>();
        AdePreviewConsole strip = FxTestSupport.callOnFx(() -> new AdePreviewConsole(queued::add));
        com.editora.browser.PageLog log = new com.editora.browser.PageLog();
        FxTestSupport.runOnFx(() -> strip.follow(log));
        for (int i = 0; i < 10_000; i++) {
            FakeBrowserEngine.error(log, "Uncaught Error: " + i);
        }
        assertEquals(1, queued.size(), "ten thousand errors, one refresh asked");
        FxTestSupport.runOnFx(() -> queued.removeFirst().run());
        assertEquals(
                com.editora.browser.PageLog.CONSOLE_MAX,
                FxTestSupport.callOnFx(() -> strip.count().get()));
        FakeBrowserEngine.error(log, "one more");
        assertEquals(1, queued.size(), "the next error asks again");

        // A refresh queued for a log the strip no longer follows does nothing; the log forgets the strip.
        FxTestSupport.runOnFx(() -> strip.follow(null));
        FxTestSupport.runOnFx(() -> queued.removeFirst().run());
        assertEquals(0, FxTestSupport.callOnFx(() -> strip.count().get()));
        FakeBrowserEngine.error(log, "after");
        assertTrue(queued.isEmpty(), "not heard any more");
    }

    @Test
    void theStripeButtonCountsTheShownChatsProblemsWhileThePaneIsHidden() throws Exception {
        AdePanes panes = FxTestSupport.callOnFx(() -> {
            AdePanes p = new AdePanes(new com.editora.command.KeymapManager(), host());
            p.stripe(id -> {});
            return p;
        });
        try {
            AdePane.Context first = chat(folder);
            AdePane.Context second = chat(Files.createDirectories(dir.resolve("other")));
            FxTestSupport.runOnFx(() -> {
                panes.followChat(first);
                assertNull(panes.countBadge("preview"), "no badge before the pane is built");
                panes.show("preview");
            });
            AdePreviewPane preview = (AdePreviewPane) panes.pane("preview");
            assertNotNull(preview);
            FxTestSupport.runOnFx(() -> preview.open("localhost:3000"));
            Await.until(
                    () -> engine.opened.size() == 1
                            && engine.opened.getFirst().calls.contains("log"),
                    "on");
            FakeBrowserEngine.Tab tab = engine.opened.getFirst();
            javafx.scene.control.Label badge = FxTestSupport.callOnFx(() -> panes.countBadge("preview"));
            assertNotNull(badge);
            assertFalse(FxTestSupport.callOnFx(badge::isVisible), "nothing to count");

            FxTestSupport.runOnFx(() -> panes.show(null)); // hidden
            tab.console("error", "Uncaught Error: boom");
            tab.request("GET", "http://localhost:3000/api", 404);
            FxTestSupport.awaitFxCondition(
                    () -> badge.isVisible() && badge.getText().equals("2"), "counted");
            String name = FxTestSupport.callOnFx(() -> panes.button("preview").getAccessibleText());
            assertTrue(name.contains("2"), "a screen reader hears the count: " + name);

            // Another chat shown while the pane is hidden: its count, which is none.
            FxTestSupport.runOnFx(() -> panes.followChat(second));
            FxTestSupport.awaitFxCondition(() -> !badge.isVisible(), "the other chat has no problems");
            assertEquals(1, engine.opened.size(), "following it off screen opened no tab");
            FxTestSupport.runOnFx(() -> panes.followChat(first));
            FxTestSupport.awaitFxCondition(
                    () -> badge.isVisible() && badge.getText().equals("2"), "back");
        } finally {
            FxTestSupport.runOnFx(panes::dispose);
        }
    }

    /**
     * Why {@link #openAndShow} waits for the load's end ({@link #settled}): the first frame shows while the "Loading"
     * line is still above the page, as on a loaded machine whose load thread runs late; when the line goes, the page
     * area grows, so a scene point worked out before is another page point. Held here, so it happens every time.
     */
    @Test
    void aPointWorkedOutWhileThePageLoadsMovesOnceItLoaded() throws Exception {
        CountDownLatch loadEnd = new CountDownLatch(1);
        engine.holdLoadEnds = loadEnd;
        try {
            FxTestSupport.runOnFx(() -> {
                pane.followChat(chat(folder));
                pane.open("5173");
            });
            Await.until(() -> engine.opened.size() == 1, "the chat's tab made");
            FakeBrowserEngine.Tab tab = engine.opened.getFirst();
            Await.until(tab::casting, "frames asked for");
            frame(tab, 1);
            FxTestSupport.awaitFxCondition(() -> !pane.view().isNeedsLayout(), "the frame laid out");
            FxTestSupport.runOnFx(() -> {
                assertTrue(pane.busy().get(), "the page shows before its load has ended");
                assertFalse(pane.statusText().isEmpty(), "the Loading line shows");
            });
            Point2D early = at(100, 100);

            loadEnd.countDown();
            settled();
            mouse(MouseEvent.MOUSE_MOVED, early, 0);
            Await.until(() -> tab.calls.stream().anyMatch(c -> c.startsWith("mouse MOVED")), "the early move");
            assertFalse(tab.calls.contains("mouse MOVED 100,100 NONE 0 0"), "the page grew: " + tab.calls);

            mouse(MouseEvent.MOUSE_MOVED, at(100, 100), 0);
            Await.until(() -> tab.calls.contains("mouse MOVED 100,100 NONE 0 0"), "a point worked out once settled");
        } finally {
            loadEnd.countDown();
        }
    }
}
