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
                AdeController ade = fx.ade();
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
        return fx.ade();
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
        return ListedChats.recordOf(sessions, id);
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

    /**
     * ADE UI/UX review 2026-12-11, V2: open the split, then close it at once (a peek, or the chord by mistake), and the
     * empty side that had the focus stayed: "No session open", the session worked in gone from view. The side with a
     * session stays; with a session on each side, the focused one stays as before.
     */
    @Test
    void closingTheSplitKeepsTheSideThatShowsASession() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String first = startChat(sessions, project, "first #echo");
        FxTestSupport.runOnFx(() -> {
            ade().registry().run(AdeSessions.TOGGLE_SPLIT);
            assertNull(sessions.shownId(), "the new side is focused and empty");
            ade().registry().run(AdeSessions.TOGGLE_SPLIT);
            assertFalse(sessions.splitOpen());
            assertEquals(first, sessions.shownId(), "the session worked in stays in view");
            assertEquals(first, sessions.list().selected().id(), "and selected in the sidebar");
            assertEquals(project, sessions.sidePanes().folder(), "the side panes follow it");
            assertEquals("first #echo", ade().content().title().get());
        });
        startChat(sessions, other, "second #echo"); // on the left, where the first was
        FxTestSupport.runOnFx(() -> {
            ade().registry().run(AdeSessions.TOGGLE_SPLIT);
            assertTrue(sessions.list().select(first), "a session on each side, the right one focused");
            ade().registry().run(AdeSessions.TOGGLE_SPLIT);
            assertEquals(first, sessions.shownId(), "two sessions: the focused side stays, as before");
            assertNull(sessions.otherShownId());
        });
    }

    /**
     * ADE UI/UX review 2026-12-11, W8: each strip said "Left side (focused)" or "Right side", not which session it
     * shows. It names the session (or says none is open), and a screen reader hears the side, then the session.
     */
    @Test
    void eachSidesStripNamesTheSessionItShows() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String first = startChat(sessions, project, "first #echo");
        FxTestSupport.runOnFx(() -> {
            ade().registry().run(AdeSessions.TOGGLE_SPLIT);
            BorderPane left = sessions.split().left();
            assertEquals("○ first #echo", sessions.split().markText(left), "the other side names its session");
            assertEquals("● " + tr("ade.empty.title"), sessions.split().markText(right(sessions)));
            assertEquals(
                    tr("ade.split.sideShows", tr("ade.split.focused", tr("ade.split.right")), tr("ade.empty.title")),
                    sessions.split().sideOf(right(sessions)).getAccessibleText());
            assertEquals(
                    tr("ade.split.sideShows", tr("ade.split.left"), "first #echo"),
                    sessions.split().sideOf(left).getAccessibleText(),
                    "which side, then its session");
            sessions.focusSide(left);
            assertEquals("● first #echo", sessions.split().markText(left), "it follows the focus");
            assertEquals("○ " + tr("ade.empty.title"), sessions.split().markText(right(sessions)));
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
            BorderPane left = sessions.split().left();
            assertTrue(bannerOn(sessions, left), "over the one chat shown, under its header");
            assertEquals(second, sessions.prWatch.now().record().id());

            ade().registry().run(AdeSessions.TOGGLE_SPLIT);
            assertFalse(bannerOn(sessions, left), "the focused side is empty: no banner on either");
            assertFalse(bannerOn(sessions, right(sessions)));
            assertNull(sessions.prWatch.now().record(), "and nothing watched");

            assertTrue(sessions.list().select(first));
            assertTrue(bannerOn(sessions, right(sessions)), "over the focused side's chat");
            assertFalse(bannerOn(sessions, left));
            assertEquals(first, sessions.prWatch.now().record().id());

            sessions.focusSide(left);
            assertTrue(bannerOn(sessions, left), "it moves with the focus");
            assertFalse(bannerOn(sessions, right(sessions)));
            assertEquals(second, sessions.prWatch.now().record().id());
        });
    }

    /** Whether the one PR banner shows over {@code side}'s transcript: in the box over it, under its header. */
    private static boolean bannerOn(AdeSessions sessions, BorderPane side) {
        return side.getTop() != null && sessions.prBanner().getParent() == side.getTop();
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
            assertTrue(inside(sessions.view(), focusOwner()), "its transcript, past its session header (#2204)");
            // The end box of a side with a finished turn is a region of its own: step past it if it shows.
            ade().registry().run(AdeController.NEXT_REGION);
            if (!inside(right, focusOwner())) {
                ade().registry().run(AdeController.NEXT_REGION);
            }
            assertTrue(inside(right, focusOwner()), "then the right side");
            assertFalse(sessions.split().leftFocused());
            assertEquals(first, sessions.shownId());
            assertTrue(inside(sessions.view(), focusOwner()), "its transcript too, not its header");

            ade().registry().run(AdeController.PREVIOUS_REGION);
            if (!inside(left, focusOwner())) {
                ade().registry().run(AdeController.PREVIOUS_REGION);
            }
            assertTrue(inside(left, focusOwner()), "and back");
            assertTrue(sessions.split().leftFocused());
            assertFalse(inside(sidebar, focusOwner()));
        });
    }

    /**
     * #2204 × #2207 (merge rehearsal 2026-12-09, items 6 and 8): each side has its own session header naming its own
     * chat's project, and the one PR banner sits under the focused side's header.
     */
    @Test
    void eachSideHasItsOwnSessionHeader() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String first = startChat(sessions, project, "first #echo");
        startChat(sessions, other, "second #echo");
        FxTestSupport.runOnFx(() -> {
            ade().registry().run(AdeSessions.TOGGLE_SPLIT); // second on the left, the right focused
            sessions.list().select(first);
            AdeSessionHeader rightHeader = sessions.header();
            assertEquals("project", rightHeader.projectText(), "the focused side's header names its chat's project");
            assertSame(rightHeader, topOf(right(sessions)).getChildren().getFirst(), "over that side's transcript");
            assertSame(topOf(right(sessions)), sessions.prBanner().getParent(), "the banner under the focused one");

            sessions.focusSide(sessions.split().left());
            AdeSessionHeader leftHeader = sessions.header();
            assertNotSame(rightHeader, leftHeader, "each side has its own");
            assertEquals("other", leftHeader.projectText());
            assertEquals("project", rightHeader.projectText(), "the other side's still names its own chat");
            assertSame(leftHeader, topOf(sessions.split().left()).getChildren().getFirst());
            assertSame(
                    topOf(sessions.split().left()), sessions.prBanner().getParent(), "the banner moved with the focus");
        });
    }

    private static javafx.scene.layout.VBox topOf(BorderPane side) {
        return (javafx.scene.layout.VBox) side.getTop();
    }

    @Test
    void theSplitItsChatsAndItsDividerComeBackFromTheStateFile() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String first = startChat(sessions, project, "first #echo");
        String second = startChat(sessions, project, "second #echo");
        FxTestSupport.runOnFx(() -> {
            // Room for a divider off the middle on a small test screen: each side keeps its minimum width (U3).
            String pane = ade().paneShown();
            if (pane != null) {
                ade().registry().run(AdeWindow.paneCommand(pane));
            }
            ade().registry().run(AdeController.TOGGLE_SIDEBAR);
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

    /**
     * ADE review 2026-12-10, U3: at the default size each side was about 320 px with a side pane open; the chips read
     * "Mod…" and Send "…". Now each side keeps its composer's row whole, and the side pane makes room, saying so.
     */
    @Test
    void bothSidesShowTheirComposerWholeAtTheDefaultSizeTheSidePaneMakingRoom() throws Exception {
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
            ade().registry().run("tool.adeDiff"); // P7: closed by default, opened here
            assertNotNull(ade().paneShown(), "a side pane is open");
            assertFalse(ade().paneOverlaid(), "docked at the default width");
            ade().registry().run(AdeSessions.TOGGLE_SPLIT);
            sessions.list().select(first);
        });
        Await.until(
                () -> onFx(() -> fits(sessions, sessions.split().left())
                        && fits(sessions, sessions.split().right())),
                "each side fits its composer's Send button (M6 S2)");
        Await.until(
                () -> onFx(() ->
                        whole(sessions.split().left()) && whole(sessions.split().right())),
                "Send and the chips show whole on both sides (U3)");
        FxTestSupport.runOnFx(() -> {
            assertNull(ade().paneShown(), "the side pane made room for the two composers");
            assertTrue(
                    ade().messages().stream().anyMatch(m -> m.text().equals(tr("ade.split.paneHidden"))),
                    "and said so");
            ade().registry().run(AdeSessions.TOGGLE_SPLIT);
        });
    }

    /**
     * Below 1,100 px the side pane lies over the transcript (P7 of docs/ade-redesign-proposals-2026-12-12.md) and takes
     * no room from it, so opening the split keeps it laid over, with nothing to say; both sides fit.
     */
    @Test
    void aWindowTooNarrowForBothSidesKeepsThePaneLaidOver() throws Exception {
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
            ade().registry().run("tool.adeDiff");
            assertEquals("diff", ade().paneShown());
            assertTrue(ade().paneOverlaid(), "laid over the transcript below 1,100 px");
            ade().registry().run(AdeSessions.TOGGLE_SPLIT);
            assertEquals("diff", ade().paneShown(), "it takes no room from the two sides: it stays");
            assertTrue(ade().paneOverlaid());
            sessions.list().select(first);
            assertNull(ade().paneShown(), "the first session's pane, which it left closed");
            ade().registry().run("tool.adeDiff");
            assertEquals("diff", ade().paneShown(), "opened beside the two sides, laid over");
            assertTrue(ade().paneOverlaid());
            assertFalse(
                    ade().messages().stream().anyMatch(m -> m.text().equals(tr("ade.split.paneHidden"))),
                    "nothing hidden, nothing said");
        });
        Await.until(
                () -> onFx(() -> fits(sessions, sessions.split().left())
                        && fits(sessions, sessions.split().right())),
                "each side fits its composer");
    }

    /** Whether {@code pane}'s composer shows Send and its chips with their whole text, none cut to "…" (U3). */
    private static boolean whole(javafx.scene.layout.BorderPane pane) {
        pane.applyCss();
        pane.layout();
        javafx.scene.Node send = pane.lookup(".ade-composer-send");
        if (!(send instanceof javafx.scene.control.Labeled button) || button.isTextTruncated()) {
            return false;
        }
        for (javafx.scene.Node chip : pane.lookupAll(".ade-composer-chip")) {
            if (chip.isVisible()
                    && chip.getParent() != null
                    && chip.getParent().isVisible()
                    && chip instanceof javafx.scene.control.Labeled l
                    && l.isTextTruncated()) {
                return false;
            }
        }
        return true;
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
