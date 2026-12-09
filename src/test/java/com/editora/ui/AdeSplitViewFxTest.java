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
            sessions.split().setDivider(0.3);
            ade().close();
        });
        assertTrue(fx.shared.flushWrites());
        AdeWindowState saved = fx.shared.readAdeState();
        assertTrue(saved.split);
        assertEquals(List.of(second, first), saved.splitChats);
        assertEquals(1, saved.splitFocus);
        assertEquals(0.3, saved.splitDivider, 0.02);

        AdeSessions again = openAde();
        Await.until(() -> onFx(again::splitOpen), "the split view restored");
        FxTestSupport.runOnFx(() -> {
            assertFalse(again.split().leftFocused(), "the right side focused, as it was");
            assertEquals(first, again.shownId());
            assertEquals(second, again.otherShownId());
            assertNull(again.chat(first), "restoring shows the chats; it starts no agent");
            assertEquals(0.3, again.split().divider(), 0.02);
            assertEquals(first, again.list().selected().id());

            ade().registry().run(AdeSessions.TOGGLE_SPLIT);
            ade().close();
        });
        assertTrue(fx.shared.flushWrites());
        assertFalse(fx.shared.readAdeState().split, "closed, it stays closed");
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
