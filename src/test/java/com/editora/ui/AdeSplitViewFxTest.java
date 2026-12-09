package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;

import javafx.scene.Node;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.config.AdeWindowState;
import com.editora.editor.UiZoom;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE's split view (docs/ade-sessions.md, "Split view"): two chats side by side, each with its own transcript and
 * composer; the sidebar fills the focused side, the side panes follow it, the region cycle visits both sides, a chat
 * shows on one side only, and the split comes back from {@code ade-state.json}.
 */
@Tag("fx")
class AdeSplitViewFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;
    private Path other;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        if (fx != null) {
            FxTestSupport.runOnFx(() -> {
                AdeController ade = fx.windowManager.ade();
                if (ade != null) {
                    ade.saveForQuit();
                    ade.stage().close();
                }
            });
            fx.dispose();
        }
    }

    private void start() throws Exception {
        project = Files.createDirectories(dir.resolve("project"));
        other = Files.createDirectories(dir.resolve("other"));
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            shared.getTrustStore().trust(project);
            shared.getTrustStore().trust(other);
        });
    }

    private AdeController ade() {
        return fx.windowManager.ade();
    }

    private AdeSessions openAde() throws Exception {
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> ade() != null
                        && ade().isBuilt()
                        && ade().content() instanceof AdeSessions s
                        && s.catalog() != null),
                "the ADE window built and its session list read");
        return FxTestSupport.callOnFx(() -> (AdeSessions) ade().content());
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    /** Starts a chat in {@code folder} with {@code prompt}; it shows on the focused side. Returns its record id. */
    private String startChat(AdeSessions sessions, Path folder, String prompt) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(folder, AcpAgentRegistry.AgentDef.CLAUDE, prompt));
            ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id);
        Await.until(
                () -> {
                    SessionRecord r = recordOf(sessions, id);
                    return r.status() == SessionRecord.Status.DONE && r.acpSessionId() != null;
                },
                "the chat's first turn done");
        return id;
    }

    private static SessionRecord recordOf(AdeSessions sessions, String id) {
        SessionCatalog catalog = sessions.catalog();
        assertNotNull(catalog);
        return catalog.find(id).orElseThrow();
    }

    private @Nullable Node focusOwner() {
        return ade().stage().getScene().getFocusOwner();
    }

    private static boolean inside(Region region, @Nullable Node node) {
        for (Node n = node; n != null; n = n.getParent()) {
            if (n == region) {
                return true;
            }
        }
        return false;
    }

    private static BorderPane right(AdeSessions sessions) {
        return sessions.split().right();
    }

    @Test
    void theSplitOpensBesideTheChatTheSidebarFillsTheFocusedSideAndItCloses() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String first = startChat(sessions, project, "first #echo");
        String second = startChat(sessions, other, "second #echo");

        FxTestSupport.runOnFx(() -> {
            AdeComposer leftComposer = sessions.composer();
            ade().registry().run(AdeSessions.TOGGLE_SPLIT);
            assertTrue(sessions.splitOpen());
            assertFalse(sessions.split().leftFocused(), "the new side, on the right, is focused");
            assertNull(sessions.shownId(), "and empty");
            assertEquals(second, sessions.otherShownId(), "the chat stays on the left");
            assertEquals(tr("ade.split.opened"), ade().echoText());
            assertTrue(sessions.split().markText(right(sessions)).startsWith("● "), "a filled dot on the focused side");
            assertTrue(
                    sessions.split().markText(sessions.split().left()).startsWith("○ "),
                    "a hollow one on the other: not colour alone");
            assertNull(sessions.list().selected(), "the sidebar selects the focused side's chat: none");

            assertTrue(sessions.list().select(first));
            assertEquals(first, sessions.shownId(), "the sidebar fills the focused side");
            assertEquals(second, sessions.otherShownId());
            assertNotSame(leftComposer, sessions.composer(), "each side has its own composer");
            assertNotNull(sessions.view());
            assertEquals(project, sessions.sidePanes().folder(), "the side panes follow the focused side's chat");

            // A click on the left side moves the focus there; the panes and the sidebar follow.
            sessions.focusSide(sessions.split().left());
            assertTrue(sessions.split().leftFocused());
            assertEquals(second, sessions.shownId());
            assertEquals(first, sessions.otherShownId());
            assertEquals(other, sessions.sidePanes().folder());
            assertEquals(second, sessions.list().selected().id());
            assertEquals("second #echo", ade().content().title().get());
            assertEquals(leftComposer, sessions.composer());

            ade().registry().run(AdeSessions.TOGGLE_SPLIT);
            assertFalse(sessions.splitOpen());
            assertEquals(second, sessions.shownId(), "the focused side stays");
            assertNull(sessions.otherShownId());
            assertEquals(1, sessions.split().getChildren().size(), "one side, no split");
            assertEquals(tr("ade.split.closed"), ade().echoText());
        });
    }

    /** The PR banner and its watch follow the focused side's chat, as the side panes do; one banner, never two. */
    @Test
    void thePrBannerAndItsWatchFollowTheFocusedSide() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String first = startChat(sessions, project, "first #echo");
        String second = startChat(sessions, other, "second #echo");
        FxTestSupport.runOnFx(() -> {
            javafx.scene.Node banner = sessions.prBanner();
            assertSame(banner, sessions.split().left().getTop(), "over the one chat shown");
            assertEquals(second, sessions.prWatch.now().record().id());

            ade().registry().run(AdeSessions.TOGGLE_SPLIT);
            assertNull(sessions.split().left().getTop(), "the focused side is empty: no banner on either");
            assertNull(right(sessions).getTop());
            assertNull(sessions.prWatch.now().record(), "and nothing watched");

            assertTrue(sessions.list().select(first));
            assertSame(banner, right(sessions).getTop(), "over the focused side's chat");
            assertNull(sessions.split().left().getTop());
            assertEquals(first, sessions.prWatch.now().record().id());

            sessions.focusSide(sessions.split().left());
            assertSame(banner, sessions.split().left().getTop(), "it moves with the focus");
            assertNull(right(sessions).getTop());
            assertEquals(second, sessions.prWatch.now().record().id());
        });
    }

    @Test
    void aChatIsNeverShownOnBothSides() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String first = startChat(sessions, project, "first #echo");
        String second = startChat(sessions, project, "second #echo");
        FxTestSupport.runOnFx(() -> {
            ade().registry().run(AdeSessions.TOGGLE_SPLIT);
            assertTrue(sessions.list().select(first)); // right: first; left: second
            assertFalse(sessions.split().leftFocused());

            // The sidebar asked for the left side's chat on the right: the focus goes to it instead.
            assertTrue(sessions.list().select(second));
            assertTrue(sessions.split().leftFocused(), "the focus moved to the side that shows it");
            assertEquals(second, sessions.shownId());
            assertEquals(first, sessions.otherShownId(), "the right side still shows the other chat");
            assertEquals(tr("ade.split.otherSide"), ade().echoText());

            // Open (Enter) on it is refused the same way.
            sessions.focusSide(right(sessions));
            sessions.open(recordOf(sessions, second));
            assertTrue(sessions.split().leftFocused());
            assertEquals(second, sessions.shownId());
            assertEquals(first, sessions.otherShownId());
        });
    }

    @Test
    void theRegionCycleVisitsBothSidesAndMovesTheFocus() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String first = startChat(sessions, project, "first #echo");
        startChat(sessions, project, "second #echo");
        FxTestSupport.runOnFx(() -> {
            ade().registry().run(AdeSessions.TOGGLE_SPLIT);
            sessions.list().select(first);
        });
        // The split's skin puts the sides in the scene at its next layout: only then can they take the focus.
        FxTestSupport.awaitFxCondition(
                () -> sessions.split().left().getScene() != null
                        && sessions.split().right().getScene() != null,
                "both sides in the scene");
        FxTestSupport.runOnFx(() -> {
            Region sidebar = sessions.sidebar();
            Region left = sessions.split().sideOf(sessions.split().left());
            Region right = sessions.split().sideOf(right(sessions));
            sessions.list().focusList();
            assertTrue(inside(sidebar, focusOwner()), "from the sidebar: " + focusOwner());

            ade().registry().run(AdeController.NEXT_REGION);
            assertTrue(inside(left, focusOwner()), "the sidebar, then the left side: " + focusOwner());
            assertTrue(sessions.split().leftFocused(), "the keyboard in a side focuses it");
            // The end box of a side with a finished turn is a region of its own: step past it if it shows.
            ade().registry().run(AdeController.NEXT_REGION);
            if (!inside(right, focusOwner())) {
                ade().registry().run(AdeController.NEXT_REGION);
            }
            assertTrue(inside(right, focusOwner()), "then the right side");
            assertFalse(sessions.split().leftFocused());
            assertEquals(first, sessions.shownId());

            ade().registry().run(AdeController.PREVIOUS_REGION);
            if (!inside(left, focusOwner())) {
                ade().registry().run(AdeController.PREVIOUS_REGION);
            }
            assertTrue(inside(left, focusOwner()), "and back");
            assertTrue(sessions.split().leftFocused());
            assertFalse(inside(sidebar, focusOwner()));
        });
    }

    @Test
    void theSplitItsChatsAndItsDividerComeBackFromTheStateFile() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String first = startChat(sessions, project, "first #echo");
        String second = startChat(sessions, project, "second #echo");
        FxTestSupport.runOnFx(() -> {
            ade().registry().run(AdeSessions.TOGGLE_SPLIT);
            sessions.list().select(first); // left: second, right: first (focused)
            sessions.split().setDivider(0.45); // each side keeps its minimum width
            ade().close();
        });
        assertTrue(fx.shared.flushWrites());
        AdeWindowState saved = fx.shared.readAdeState();
        assertTrue(saved.split);
        assertEquals(List.of(second, first), saved.splitChats);
        assertEquals(1, saved.splitFocus);
        assertEquals(0.45, saved.splitDivider, 0.02);

        AdeSessions again = openAde();
        Await.until(() -> onFx(again::splitOpen), "the split view restored");
        FxTestSupport.runOnFx(() -> {
            assertFalse(again.split().leftFocused(), "the right side focused, as it was");
            assertEquals(first, again.shownId());
            assertEquals(second, again.otherShownId());
            assertNull(again.chat(first), "restoring shows the chats; it starts no agent");
            assertEquals(0.45, again.split().divider(), 0.02);
            assertEquals(first, again.list().selected().id());

            ade().registry().run(AdeSessions.TOGGLE_SPLIT);
            ade().close();
        });
        assertTrue(fx.shared.flushWrites());
        assertFalse(fx.shared.readAdeState().split, "closed, it stays closed");
    }

    @Test
    void theSplitsPickASessionHintGoesOnceTheSideGetsAChat() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String first = startChat(sessions, project, "first #echo");
        startChat(sessions, project, "second #echo");
        FxTestSupport.runOnFx(() -> {
            ade().registry().run(AdeSessions.TOGGLE_SPLIT);
            assertEquals(tr("ade.split.opened"), ade().echoText());
            sessions.list().select(first);
            assertEquals(first, sessions.shownId());
            assertNotEquals(tr("ade.split.opened"), ade().echoText(), "the hint goes once it is done (M6 W5)");
        });
    }

    /**
     * ACC-01 (M6 P3): the window's name sweep, with the split open, once with its new side empty and once with a chat
     * on each side, so it meets the second side's transcript, cards and composer and both side marks.
     */
    @Test
    void everyControlOfTheSplitViewHasAName() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String first = startChat(sessions, project, "first #echo");
        startChat(sessions, other, "second #echo");
        AccessibleNames names = new AccessibleNames();
        FxTestSupport.runOnFx(() -> {
            ade().registry().run(AdeSessions.TOGGLE_SPLIT);
            names.scene(ade().stage().getScene(), "the split view, its new side empty");
            sessions.list().select(first);
            names.scene(ade().stage().getScene(), "the split view, a chat on each side");
            sessions.focusSide(sessions.split().left());
            names.scene(ade().stage().getScene(), "the split view, the focus on the left");
        });
        assertTrue(names.controls > 10, "the walk found the split view's controls: " + names.controls);
        assertEquals(java.util.Map.of(), names.unnamed(), "every control has an accessible name (ACC-01)");
    }

    /** M6 S8: Ctrl+Alt+\ (⌘⌥\ on macOS) pressed in the window opens and closes the split. */
    @Test
    void theSplitChordOpensAndClosesTheSplit() throws Exception {
        start();
        AdeSessions sessions = openAde();
        startChat(sessions, project, "first #echo");
        boolean mac = com.editora.command.KeymapManager.isMac();
        Runnable press = () -> javafx.event.Event.fireEvent(
                ade().stage().getScene().getRoot(),
                new javafx.scene.input.KeyEvent(
                        javafx.scene.input.KeyEvent.KEY_PRESSED,
                        "\\",
                        "\\",
                        javafx.scene.input.KeyCode.BACK_SLASH,
                        false,
                        !mac,
                        true,
                        mac));
        FxTestSupport.runOnFx(() -> {
            press.run();
            assertTrue(sessions.splitOpen(), "the chord opens the split");
            press.run();
            assertFalse(sessions.splitOpen(), "and closes it");
        });
    }

    @Test
    void movingTheFocusToTheOtherSideTellsTheMenuToReadTheCardCommandsAgain() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String first = startChat(sessions, project, "first #echo");
        java.util.concurrent.atomic.AtomicInteger told = new java.util.concurrent.atomic.AtomicInteger();
        FxTestSupport.runOnFx(() -> {
            ade().registry().run(AdeSessions.TOGGLE_SPLIT); // left: first, right: empty and focused
            sessions.setOnAvailabilityChanged(told::incrementAndGet);
            sessions.focusSide(sessions.split().left());
            assertEquals(first, sessions.shownId());
            assertTrue(told.get() > 0, "the cards the commands act on are the other side's now");
        });
    }

    @Test
    void bothSidesFitTheirComposerAtTheDefaultSizeWithASidePaneOpen() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String first = startChat(sessions, project, "first #echo");
        startChat(sessions, project, "second #echo");
        FxTestSupport.runOnFx(() -> ade().stage().setWidth(AdeWindowState.DEFAULT_WIDTH)); // the screen may be narrower
        Await.until(
                () -> onFx(() ->
                        ade().stage().getScene().getRoot().getLayoutBounds().getWidth()
                                >= AdeWindowState.DEFAULT_WIDTH - 1),
                "the window laid out at its default width");
        FxTestSupport.runOnFx(() -> {
            assertNotNull(ade().paneShown(), "a side pane is open, as by default");
            ade().registry().run(AdeSessions.TOGGLE_SPLIT);
            sessions.list().select(first);
        });
        Await.until(
                () -> onFx(() -> fits(sessions, sessions.split().left())
                        && fits(sessions, sessions.split().right())),
                "each side fits its composer's Send button (M6 S2)");
        FxTestSupport.runOnFx(() -> {
            assertNotNull(ade().paneShown(), "the side pane stays, narrower");
            ade().registry().run(AdeSessions.TOGGLE_SPLIT);
        });
        Await.until(
                () -> onFx(() -> ade().paneWidthNow() >= AdeWindowState.DEFAULT_PANE_WIDTH - 2),
                "closing the split gives the side pane its width back");
    }

    @Test
    void aWindowTooNarrowForBothSidesAndThePaneHidesThePaneSayingSo() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String first = startChat(sessions, project, "first #echo");
        startChat(sessions, project, "second #echo");
        FxTestSupport.runOnFx(() -> ade().stage().setWidth(1000));
        Await.until(
                () -> onFx(() -> Math.abs(ade().stage()
                                        .getScene()
                                        .getRoot()
                                        .getLayoutBounds()
                                        .getWidth()
                                - 1000)
                        < 1),
                "the window laid out 1000 px wide");
        FxTestSupport.runOnFx(() -> {
            assertNotNull(ade().paneShown());
            ade().registry().run(AdeSessions.TOGGLE_SPLIT);
            sessions.list().select(first);
            assertNull(ade().paneShown(), "no room for both sides beside the pane (M6 S2)");
            assertTrue(
                    ade().messages().stream().anyMatch(m -> m.text().equals(tr("ade.split.paneHidden"))),
                    "and says so");
        });
        Await.until(
                () -> onFx(() -> fits(sessions, sessions.split().left())
                        && fits(sessions, sessions.split().right())),
                "each side fits its composer");
    }

    /** Whether {@code pane}'s side is as wide as its content needs and the split view's minimum, Send inside it. */
    private static boolean fits(AdeSessions sessions, javafx.scene.layout.BorderPane pane) {
        javafx.scene.layout.Region side = sessions.split().sideOf(pane);
        side.applyCss();
        side.layout();
        javafx.scene.Node send = pane.lookup(".ade-composer-send");
        if (send == null || side.getWidth() <= 0) {
            return false;
        }
        javafx.geometry.Bounds outer = side.localToScene(side.getLayoutBounds());
        javafx.geometry.Bounds button = send.localToScene(send.getLayoutBounds());
        return side.getWidth() >= UiZoom.px(AdeWindowState.MIN_SPLIT_SIDE_WIDTH) - 0.5
                && button.getMaxX() <= outer.getMaxX() + 0.5
                && pane.minWidth(-1) <= side.getWidth() + 0.5;
    }

    @Test
    void theChatShownWithTheSplitClosedComesBackFromTheStateFile() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String first = startChat(sessions, project, "first #echo");
        startChat(sessions, project, "second #echo");
        FxTestSupport.runOnFx(() -> {
            assertTrue(sessions.list().select(first));
            ade().close();
        });
        assertTrue(fx.shared.flushWrites());
        AdeWindowState saved = fx.shared.readAdeState();
        assertFalse(saved.split);
        assertEquals(List.of(first, ""), saved.splitChats, "the chat shown is kept (Pauta WIN-08, M6 P7)");

        AdeSessions again = openAde();
        Await.until(() -> onFx(() -> first.equals(again.shownId())), "the chat shown comes back");
        FxTestSupport.runOnFx(() -> {
            assertFalse(again.splitOpen(), "one chat, as it was");
            assertNull(again.chat(first), "restoring shows the chat; it starts no agent");
            assertEquals(first, again.list().selected().id());
        });
    }

    @Test
    void aSplitWhoseChatsAreGoneComesBackEmpty() throws Exception {
        start();
        AdeWindowState state = new AdeWindowState();
        state.split = true;
        state.splitChats = List.of("gone", "gone");
        fx.shared.saveAdeState(state);
        assertTrue(fx.shared.flushWrites());
        assertEquals(List.of("gone", ""), fx.shared.readAdeState().splitChats, "one chat on one side only");

        AdeSessions sessions = openAde();
        Await.until(() -> onFx(sessions::splitOpen), "the split view restored");
        FxTestSupport.runOnFx(() -> {
            assertNull(sessions.shownId());
            assertNull(sessions.otherShownId());
        });
    }
}
