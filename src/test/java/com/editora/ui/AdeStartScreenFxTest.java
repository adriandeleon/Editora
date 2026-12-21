package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.function.Predicate;

import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.config.Settings;
import com.editora.github.IssueListParser;
import com.editora.github.IssueViewParser;
import com.editora.session.SessionExtras;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The start screen (P5 of docs/ade-redesign-proposals-2026-12-12.md): the middle column with no session is a composer
 * with the project, branch, worktree and agent chips, and Enter starts the session through the New session dialog's
 * start path, the keyboard then in the new session's composer (V1). New Session (Ctrl+Shift+N) shows it over an open
 * session and Esc goes back; its Needs you and Recent sessions cards open their sessions; the first run's cards stay;
 * More options… opens the dialog; Start from an issue attaches the issue picked, names the branch and titles the
 * session after it, and keeps it for Open PR.
 */
@Tag("fx")
class AdeStartScreenFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        AdeSessions.prHostForTest = null;
        AdeIssuePicker.shownForTest = null;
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

    /**
     * The ADE open on a trusted project ({@code git}: a repository on {@code main} with one commit and a branch
     * {@code dev}); AI on unless {@code aiOff}, the keymap chosen unless {@code firstLaunch}.
     */
    private AdeSessions openAde(boolean git, boolean aiOff, boolean firstLaunch) throws Exception {
        return openAde(git, aiOff, firstLaunch, true);
    }

    /** {@link #openAde(boolean, boolean, boolean)}; {@code commit} false: a repository only {@code git init} made. */
    private AdeSessions openAde(boolean git, boolean aiOff, boolean firstLaunch, boolean commit) throws Exception {
        project = Files.createDirectories(dir.resolve("shop"));
        if (git) {
            git(project, "init", "-q", "-b", "main");
            git(project, "config", "core.autocrlf", "false");
            git(project, "config", "user.email", "editora-test@example.invalid");
            git(project, "config", "user.name", "Editora Test");
            git(project, "config", "commit.gpgsign", "false");
        }
        if (git && commit) {
            Files.writeString(project.resolve("a.txt"), "a\n", StandardCharsets.UTF_8);
            git(project, "add", "a.txt");
            git(project, "commit", "-q", "-m", "first");
            git(project, "branch", "dev");
        }
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            Settings s = shared.getSettings();
            s.setKeymap("cua");
            s.setKeymapChosen(!firstLaunch);
            s.setAiEnabled(!aiOff);
            s.setAgentSupport(!aiOff);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            s.setGeminiAgentCommand(FakeAcpAgent.commandLine("ok"));
            shared.getTrustStore().trust(project);
        });
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> {
                    AdeController ade = fx.ade();
                    return ade != null
                            && ade.isBuilt()
                            && ade.content() instanceof AdeSessions s
                            && s.catalog() != null;
                }),
                "the ADE window built and its session list read");
        return FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
    }

    private AdeSessions openAde(boolean git) throws Exception {
        return openAde(git, false, false);
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private @Nullable Node focusOwner() {
        return fx.ade().stage().getScene().getFocusOwner();
    }

    /** Whether {@code node} is shown in the window, under {@code root}. */
    private static boolean shownUnder(Node node, Node root) {
        for (Node n = node; n != null; n = n.getParent()) {
            if (n == root) {
                return node.getScene() != null;
            }
        }
        return false;
    }

    /** Whether the keyboard is in the focused side's composer, in its prompt field. */
    private boolean inComposer(AdeSessions sessions) {
        Node owner = focusOwner();
        return owner instanceof TextArea && shownUnder(owner, sessions.composer());
    }

    private static @Nullable Node find(Node root, String styleClass) {
        if (root.getStyleClass().contains(styleClass) && root.isVisible()) {
            return root;
        }
        if (root instanceof Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) {
                Node hit = find(child, styleClass);
                if (hit != null) {
                    return hit;
                }
            }
        }
        return null;
    }

    private static KeyEvent press(KeyCode code, boolean shift, boolean shortcut) {
        boolean mac = com.editora.command.KeymapManager.isMac();
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, shift, shortcut && !mac, false, shortcut && mac);
    }

    /** Types {@code text} into the start screen's field and presses Enter, as the user starts a session. */
    private static void typeAndEnter(AdeStartScreen screen, String text) {
        screen.input.setText(text);
        Event.fireEvent(screen.input, press(KeyCode.ENTER, false, false));
    }

    /** The row of {@code items} whose text starts with {@code text} (an agent's row may say it is not found here). */
    private static MenuItem item(List<MenuItem> items, String text) {
        return items.stream()
                .filter(i -> i.getText() != null && i.getText().startsWith(text))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no row " + text + " in "
                        + items.stream().map(MenuItem::getText).toList()));
    }

    private static SessionRecord record(AdeSessions sessions, @Nullable String id) {
        return java.util.Objects.requireNonNull(sessions.catalog()).list().stream()
                .filter(r -> r.id().equals(id))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no record " + id));
    }

    /** New Session's chord in the cua keymap: Ctrl+Shift+N (⇧⌘U on a Mac). */
    private static KeyEvent newSessionChord() {
        return com.editora.command.KeymapManager.isMac() ? press(KeyCode.U, true, true) : press(KeyCode.N, true, true);
    }

    @Test
    void withNoSessionTheMiddleColumnIsTheStartScreen() throws Exception {
        AdeSessions sessions = openAde(false);
        FxTestSupport.runOnFx(() -> {
            AdeStartScreen screen = sessions.startScreen();
            assertTrue(shownUnder(screen, sessions.center()), "the start screen shows in the middle column");
            assertNotNull(find(screen, "ade-start-title"));
            assertTrue(screen.card().getStyleClass().contains("ade-composer-card"), "P4's card");
            assertEquals(tr("ade.start.prompt"), screen.input.getPromptText());
            assertEquals("shop", screen.project.getText(), "the window's project is chosen");
            assertNull(find(sessions.center(), "ade-new-session"), "no New session button in the middle any more");
            assertTrue(screen.send.isDisabled(), "nothing typed: nothing to start");
            screen.input.setText("Fix the cart");
            assertFalse(screen.send.isDisabled());
            assertFalse(screen.worktree.isVisible(), "no Git: no worktree to choose");
        });
    }

    /**
     * Before: the start screen's field was text only: a pasted screenshot did nothing, and the new session's first
     * prompt could attach nothing. Now a picture pasted there is a tile over the field (as on a session's composer,
     * and as Claude Code shows it), Send starts with only a picture, and the first prompt carries it.
     */
    @Test
    void aScreenshotPastedOnTheStartScreenIsATileAndGoesWithTheFirstPrompt() throws Exception {
        AdeSessions sessions = openAde(false);
        Path shot = dir.resolve("shot.png");
        Files.write(shot, AgentImagesFxTest.png(400, 300, 8));
        AdeStartScreen screen = FxTestSupport.callOnFx(sessions::startScreen);
        FxTestSupport.runOnFx(() -> {
            screen.assist.setPictureSaver((image, then) -> then.accept(shot));
            javafx.scene.input.ClipboardContent picture = new javafx.scene.input.ClipboardContent();
            picture.putImage(new javafx.scene.image.WritableImage(4, 4));
            javafx.scene.input.Clipboard.getSystemClipboard().setContent(picture);
            Event.fireEvent(screen.input, press(KeyCode.V, false, true));
            assertEquals(List.of(AgentMention.upload(shot)), screen.assist.mentions());
            assertEquals("", screen.input.getText(), "attached, not pasted as text");
            assertTrue(screen.tiles.isVisible());
            assertEquals(1, screen.tiles.getChildren().size());
            assertEquals(
                    "shot.png", screen.tiles.lookup(".agent-image-tile-open").getAccessibleText());
            assertFalse(screen.send.isDisabled(), "a picture alone is something to start with");
            Event.fireEvent(screen.input, press(KeyCode.BACK_SPACE, false, false));
            assertTrue(screen.assist.mentions().isEmpty(), "Backspace in an empty field takes it off");
            assertFalse(screen.tiles.isVisible());
            assertTrue(screen.send.isDisabled());
            screen.assist.addMention(AgentMention.upload(shot));
            typeAndEnter(screen, "Make the README look like this");
            assertTrue(screen.assist.mentions().isEmpty(), "the picture went with the session");
            assertFalse(screen.tiles.isVisible());
        });
        Await.until(() -> onFx(() -> sessions.shownId() != null), "the session shown");
        Await.until(
                () -> onFx(() -> {
                    AdeChat chat = sessions.chat(sessions.shownId());
                    return chat != null
                            && chat.transcript().entries().stream()
                                    .anyMatch(e -> e instanceof TranscriptEvent.UserPrompt);
                }),
                "the first prompt in the transcript");
        FxTestSupport.runOnFx(() -> {
            TranscriptEvent.UserPrompt first = sessions.chat(sessions.shownId()).transcript().entries().stream()
                    .filter(e -> e instanceof TranscriptEvent.UserPrompt)
                    .map(e -> (TranscriptEvent.UserPrompt) e)
                    .findFirst()
                    .orElseThrow();
            assertEquals("Make the README look like this", first.text());
            assertEquals(1, first.images().size(), "the prompt's card shows the picture");
            assertEquals("shot.png", first.images().getFirst().name());
        });
        awaitTurnEnded(sessions);
    }

    @Test
    void enterStartsTheSessionWithTheChosenProjectBranchWorktreeAndAgent() throws Exception {
        AdeSessions sessions = openAde(true);
        AdeStartScreen screen = FxTestSupport.callOnFx(sessions::startScreen);
        Await.until(
                () -> onFx(() -> screen.model().git()
                        && screen.model().branches().local().contains("dev")),
                "the project's check and branches read");
        FxTestSupport.runOnFx(() -> {
            assertTrue(screen.worktree.isVisible() && screen.worktree.isSelected(), "a new worktree by default");
            assertEquals(tr("ade.start.branch.from", "main"), screen.branch.getText(), "from the branch checked out");
            item(screen.branch.getItems(), "dev").fire();
            assertEquals(tr("ade.start.branch.from", "dev"), screen.branch.getText());
            item(screen.agent.getItems(), AcpAgentRegistry.AgentDef.GEMINI.displayName())
                    .fire();
            assertEquals(AcpAgentRegistry.AgentDef.GEMINI.displayName(), screen.agent.getText());
            typeAndEnter(screen, "Trim the spaces #echo");
        });
        Await.until(() -> onFx(() -> sessions.shownId() != null), "the worktree made and the session shown");
        FxTestSupport.runOnFx(() -> {
            SessionRecord r = record(sessions, sessions.shownId());
            assertEquals(project.toString(), r.projectFolder());
            assertEquals("gemini", r.agentId(), "the agent chip's pick");
            assertNotNull(r.worktreeFolder(), "in a worktree of its own");
            assertEquals("dev", r.baseBranch(), "cut from the base picked");
            assertTrue(r.baseTyped(), "a base the user picked, remembered as such");
            assertTrue(inComposer(sessions), "the keyboard is in the new session's composer, not " + focusOwner());
            assertEquals("", screen.input.getText(), "the prompt went with the session");
        });
        awaitTurnEnded(sessions);
    }

    /**
     * Before: in a repository with no commit yet ({@code git init}, nothing committed) the worktree chip said New
     * worktree, from main; Send cleared the prompt, the worktree could not be cut, and the reason went to the echo
     * area only: no session, the prompt gone. Now the chip says the session works in the folder, and it starts there.
     */
    @Test
    void aRepositoryWithNoCommitStartsTheSessionInTheFolder() throws Exception {
        AdeSessions sessions = openAde(true, false, false, false);
        AdeStartScreen screen = FxTestSupport.callOnFx(sessions::startScreen);
        Await.until(() -> onFx(() -> screen.model().noCommit()), "the project's check and branches read");
        FxTestSupport.runOnFx(() -> {
            assertTrue(screen.worktree.isVisible(), "a Git project: the chip says where the session works");
            assertFalse(screen.worktree.isSelected());
            assertTrue(screen.worktree.isDisabled(), "no commit to cut a worktree from");
            assertEquals(tr("ade.start.noCommit"), screen.worktree.getText());
            assertFalse(screen.branch.isVisible(), "no base to pick");
            assertFalse(screen.model().request("x").worktree(), "the request asks for no worktree");
            typeAndEnter(screen, "Add a README");
        });
        Await.until(() -> onFx(() -> sessions.shownId() != null), "the session started");
        FxTestSupport.runOnFx(() -> {
            SessionRecord r = record(sessions, sessions.shownId());
            assertEquals(project.toString(), r.projectFolder());
            assertNull(r.worktreeFolder(), "in the project folder");
            assertEquals("", screen.input.getText(), "the prompt went with the session");
        });
        awaitTurnEnded(sessions);
    }

    /**
     * Before: a worktree that could not be made (here a base that is not there) left the start screen empty: the
     * prompt was cleared at Send and the reason said only in the echo area. Now the prompt is back in the field, the
     * reason is under the card, and its Start without a worktree starts the session in the folder.
     */
    @Test
    void aWorktreeThatCannotBeMadePutsThePromptBackAndSaysWhy() throws Exception {
        AdeSessions sessions = openAde(true);
        AdeStartScreen screen = FxTestSupport.callOnFx(sessions::startScreen);
        Await.until(
                () -> onFx(() -> screen.model().git()
                        && screen.model().branches().local().contains("dev")),
                "the project's check and branches read");
        FxTestSupport.runOnFx(() -> {
            assertTrue(screen.worktree.isSelected() && !screen.worktree.isDisabled());
            screen.model().base("no-such-branch");
            typeAndEnter(screen, "Trim the spaces");
        });
        Await.until(() -> onFx(screen.startWithout::isVisible), "the reason said under the card");
        FxTestSupport.runOnFx(() -> {
            assertNull(sessions.shownId(), "nothing started");
            assertEquals("Trim the spaces", screen.input.getText(), "the prompt is back");
            assertTrue(screen.error.isVisible());
            assertEquals(tr("ade.worktree.noBase", "no-such-branch"), screen.error.getText());
            screen.startWithout.fire();
            assertFalse(screen.startWithout.isVisible());
            assertFalse(screen.error.isVisible());
        });
        Await.until(() -> onFx(() -> sessions.shownId() != null), "the session started without a worktree");
        FxTestSupport.runOnFx(() -> {
            SessionRecord r = record(sessions, sessions.shownId());
            assertNull(r.worktreeFolder(), "in the project folder");
            assertEquals("", screen.input.getText(), "the prompt went with the session");
        });
        awaitTurnEnded(sessions);
    }

    @Test
    void theStartScreenMakesTheRequestTheDialogMakes() throws Exception {
        Path folder = Files.createDirectories(dir.resolve("plain"));
        FxTestSupport.runOnFx(() -> {
            AdeNewSessionDialog.Places places = AdeNewSessionDialog.Places.of(List.of(folder));
            AdeNewSessionDialog.Form form = new AdeNewSessionDialog.Form(
                    places, AcpAgentRegistry.AgentDef.CLAUDE, f -> AdeWorktreeChoice.Remembered.DEFAULT, () -> null);
            form.prompt.setText("  Add a badge  ");
            AdeNewSessionDialog.StartModel model = new AdeNewSessionDialog.StartModel(
                    places,
                    AcpAgentRegistry.AgentDef.CLAUDE,
                    f -> AdeWorktreeChoice.Remembered.DEFAULT,
                    a -> AdeNewSessionDialog.Offer.NONE);
            assertEquals(form.request(), model.request("  Add a badge  "));
            model.choose(AdeNewSessionDialog.Choice.none());
            form.folder.setValue(AdeNewSessionDialog.Choice.none());
            assertEquals(form.request(), model.request("  Add a badge  "), "no project: a private folder, both ways");
        });
    }

    /**
     * Before: More options… carried what was typed into the New session dialog, but not what was attached (the dialog
     * took no attachments). Now the dialog shows them under First prompt, a picture as a tile and a file as a chip, ×
     * takes one off, and its Start sends what is left with the first prompt.
     */
    @Test
    void theDialogShowsWhatTheStartScreenAttachedAndStartSendsIt() throws Exception {
        Path folder = Files.createDirectories(dir.resolve("plain"));
        Path shot = dir.resolve("shot.png");
        Files.write(shot, AgentImagesFxTest.png(300, 200, 9));
        Path notes = Files.writeString(dir.resolve("notes.txt"), "hello");
        FxTestSupport.runOnFx(() -> {
            AdeNewSessionDialog.Form form = new AdeNewSessionDialog.Form(
                    AdeNewSessionDialog.Places.of(List.of(folder)),
                    AcpAgentRegistry.AgentDef.CLAUDE,
                    f -> AdeWorktreeChoice.Remembered.DEFAULT,
                    () -> null);
            assertFalse(form.attached.isVisible(), "nothing attached: no row");
            assertTrue(form.request().attachments().isEmpty());
            form.attach(List.of(AgentMention.upload(shot), AgentMention.upload(notes)));
            assertTrue(form.attached.isVisible());
            assertEquals(1, form.attachedTiles.getChildren().size(), "the picture is a tile");
            assertEquals(1, form.attachedChips.getChildren().size(), "the file is a chip");
            assertEquals(
                    List.of(AgentMention.upload(shot), AgentMention.upload(notes)),
                    form.request().attachments());
            ((Button) form.attachedTiles.lookup(".agent-image-tile-remove")).fire();
            assertEquals(List.of(AgentMention.upload(notes)), form.request().attachments(), "× took the picture off");
            assertFalse(form.attachedTiles.isVisible());
        });
    }

    /**
     * Before: More options… left the start screen's attachments behind. Now they go into the dialog, and the session
     * its Start makes sends them with the first prompt; the start screen is empty after. A cancelled dialog keeps them.
     */
    @Test
    void moreOptionsCarriesTheStartScreensAttachmentsToTheFirstPrompt() throws Exception {
        AdeSessions sessions = openAde(false);
        Path shot = dir.resolve("shot.png");
        Files.write(shot, AgentImagesFxTest.png(400, 300, 10));
        AdeStartScreen screen = FxTestSupport.callOnFx(sessions::startScreen);
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders -> Optional.empty(); // cancelled
            screen.assist.addMention(AgentMention.upload(shot));
            screen.input.setText("Like this");
            screen.moreOptions.fire();
            assertEquals(List.of(AgentMention.upload(shot)), screen.assist.mentions(), "a cancel keeps them");
            assertEquals("Like this", screen.input.getText());
            sessions.askNewSession = folders -> Optional.of(
                    new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, "Like this"));
            screen.moreOptions.fire();
            assertTrue(screen.assist.mentions().isEmpty(), "they went with the session");
            assertEquals("", screen.input.getText());
        });
        Await.until(
                () -> onFx(() -> {
                    String id = sessions.shownId();
                    AdeChat chat = id == null ? null : sessions.chat(id);
                    return chat != null
                            && chat.transcript().entries().stream()
                                    .anyMatch(e -> e instanceof TranscriptEvent.UserPrompt);
                }),
                "the first prompt in the transcript");
        FxTestSupport.runOnFx(() -> {
            TranscriptEvent.UserPrompt first = sessions.chat(sessions.shownId()).transcript().entries().stream()
                    .filter(e -> e instanceof TranscriptEvent.UserPrompt)
                    .map(e -> (TranscriptEvent.UserPrompt) e)
                    .findFirst()
                    .orElseThrow();
            assertEquals(1, first.images().size(), "the picture went with the first prompt");
            assertEquals("shot.png", first.images().getFirst().name());
        });
        awaitTurnEnded(sessions);
    }

    @Test
    void aFolderThatIsGoneIsSaidAndNothingStarts() throws Exception {
        Path gone = dir.resolve("gone");
        AdeNewSessionDialog.StartModel model = FxTestSupport.callOnFx(() -> new AdeNewSessionDialog.StartModel(
                AdeNewSessionDialog.Places.of(List.of(gone)),
                AcpAgentRegistry.AgentDef.CLAUDE,
                f -> AdeWorktreeChoice.Remembered.DEFAULT,
                a -> AdeNewSessionDialog.Offer.NONE));
        Await.until(() -> onFx(model::checked), "the folder checked");
        FxTestSupport.runOnFx(() -> assertEquals(
                tr("ade.newSession.folderGone", com.editora.base.PathDisplay.collapseHome(gone.toString())),
                model.blocked()));
    }

    @Test
    void newSessionShowsTheStartScreenOverAnOpenSessionAndEscGoesBack() throws Exception {
        AdeSessions sessions = openAde(false);
        FxTestSupport.runOnFx(() -> sessions.start(
                new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, "Explain the cart #echo")));
        awaitTurnEnded(sessions);
        FxTestSupport.runOnFx(() -> {
            String shown = sessions.shownId();
            assertNotNull(shown);
            assertTrue(inComposer(sessions), "the session's composer has the keyboard");
            Event.fireEvent(focusOwner(), newSessionChord()); // Ctrl+Shift+N, from the composer
            AdeStartScreen screen = sessions.startScreen();
            assertTrue(shownUnder(screen, sessions.center()), "the start screen covers the session");
            assertNull(sessions.composer().getScene(), "the session's composer is not shown under it");
            assertSame(screen.input, focusOwner(), "the keyboard is in the start screen's field");
            assertTrue(screen.backLink().isVisible());
            assertNull(find(screen, "ade-recent"), "a session exists: no first-run recent projects (G18)");
            assertEquals(shown, sessions.shownId(), "the session stays open behind it");

            Event.fireEvent(screen.input, press(KeyCode.ESCAPE, false, false));
            assertNull(screen.getScene(), "Esc: the start screen goes");
            assertTrue(inComposer(sessions), "back in the session's composer: " + focusOwner());
            assertEquals(shown, sessions.shownId());
        });
    }

    /**
     * A change of the covered session's record (its turn ended, its title), or its row hidden by the filter and back,
     * was taken for the session being chosen again: it put the start screen away with the prompt typed in it.
     */
    @Test
    void aChangeOfTheCoveredSessionLeavesTheStartScreenAndItsPrompt() throws Exception {
        AdeSessions sessions = openAde(false);
        FxTestSupport.runOnFx(() -> sessions.start(
                new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, "Explain the cart #echo")));
        awaitTurnEnded(sessions);
        String id = java.util.Objects.requireNonNull(FxTestSupport.callOnFx(sessions::shownId));
        awaitListed(sessions, id, r -> r.status() == SessionRecord.Status.DONE); // the turn's own change is past
        FxTestSupport.runOnFx(() -> {
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
            sessions.startScreen().input.setText("Trim the totals");
            sessions.update(id, r -> r.withTitle("The cart").withUnread(true));
        });
        awaitListed(sessions, id, r -> "The cart".equals(r.title()));
        FxTestSupport.runOnFx(() -> {
            assertCovers(sessions, "Trim the totals");
            TextField filter = (TextField) java.util.Objects.requireNonNull(
                    find(fx.ade().stage().getScene().getRoot(), "ade-session-filter"));
            filter.setText("no such session");
            assertNull(sessions.list().selected(), "the filter hides its row");
            filter.clear();
            assertNotNull(sessions.list().selected(), "and its row is back");
            assertCovers(sessions, "Trim the totals");

            Event.fireEvent(sessions.startScreen().input, press(KeyCode.ESCAPE, false, false));
            assertNull(sessions.startScreen().getScene(), "Esc: the start screen goes");
            assertEquals(id, sessions.shownId());
            assertTrue(inComposer(sessions), "back in the session's composer: " + focusOwner());
        });
        awaitListed(sessions, id, r -> !r.unread()); // seen now
    }

    /** The same over a session that is not running; its read-only view then says what changed under the screen. */
    @Test
    void goingBackToAClosedSessionShowsItAsItIsNow() throws Exception {
        AdeSessions sessions = openAde(false);
        SessionRecord closed = SessionRecord.create("claude", project.toString(), "Old name", 1_000L);
        String id = closed.id();
        java.util.Objects.requireNonNull(sessions.catalog()).add(closed);
        Await.until(() -> onFx(() -> sessions.list().select(id)), "the closed session listed and selected");
        FxTestSupport.runOnFx(() -> {
            assertEquals("Old name", pastShown(sessions).title());
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
            sessions.startScreen().input.setText("Trim the totals");
            sessions.update(id, r -> r.withTitle("New name"));
        });
        awaitListed(sessions, id, r -> "New name".equals(r.title()));
        FxTestSupport.runOnFx(() -> {
            assertCovers(sessions, "Trim the totals");
            sessions.startScreen().backLink().fire();
            assertNull(sessions.startScreen().getScene(), "Back: the start screen goes");
            assertEquals(id, sessions.shownId());
            assertEquals("New name", pastShown(sessions).title(), "the session as it is now");
            assertTrue(inComposer(sessions), "the keyboard in its composer: " + focusOwner());
        });
    }

    /** The closed session's record the focused side shows. */
    private static SessionRecord pastShown(AdeSessions sessions) {
        for (Node n = sessions.composer(); n != null; n = n.getParent()) {
            if (n instanceof BorderPane side && side.getCenter() instanceof AdePastChat past) {
                return past.record();
            }
        }
        throw new AssertionError("no closed session shown");
    }

    /** The start screen is over the session still, with {@code typed} in its field. */
    private static void assertCovers(AdeSessions sessions, String typed) {
        AdeStartScreen screen = sessions.startScreen();
        assertTrue(screen.covering() && shownUnder(screen, sessions.center()), "the start screen stays");
        assertEquals(typed, screen.input.getText(), "with the prompt typed in it");
    }

    /** Waits until the sidebar's selected row is session {@code id} with a record {@code as} accepts. */
    private static void awaitListed(AdeSessions sessions, String id, Predicate<SessionRecord> as) throws Exception {
        Await.until(
                () -> onFx(() -> {
                    SessionRecord listed = sessions.list().selected();
                    return listed != null && listed.id().equals(id) && as.test(listed);
                }),
                "the sidebar has the changed record");
    }

    @Test
    void needsYouAndRecentCardsOpenTheirSessions() throws Exception {
        AdeSessions sessions = openAde(false);
        FxTestSupport.runOnFx(() -> sessions.start(
                new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, "Explain the cart #echo")));
        awaitTurnEnded(sessions);
        String first = FxTestSupport.callOnFx(sessions::shownId);
        FxTestSupport.runOnFx(() -> sessions.start(
                new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, "Trim the totals #echo")));
        awaitTurnEnded(sessions);
        String second = FxTestSupport.callOnFx(sessions::shownId);
        FxTestSupport.runOnFx(() -> sessions.update(first, r -> r.withStatus(SessionRecord.Status.NEEDS_YOU)));
        Await.until(
                () -> onFx(() -> record(sessions, first).status() == SessionRecord.Status.NEEDS_YOU),
                "the first session listed as waiting on you");
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeSessions.NEW_SESSION));
        Await.until(
                () -> onFx(() -> sessions.startScreen().sessionCards().size() == 2
                        && sessions.startScreen().needsYou.isVisible()),
                "Needs you and Recent sessions listed");
        FxTestSupport.runOnFx(() -> {
            AdeStartScreen screen = sessions.startScreen();
            List<Button> cards = screen.sessionCards();
            assertEquals(first, cards.get(0).getUserData(), "Needs you first");
            assertTrue(shownUnder(cards.get(0), screen.needsYou));
            assertEquals(second, cards.get(1).getUserData(), "then the recent one");
            assertTrue(shownUnder(cards.get(1), screen.recent));
            cards.get(0).fire();
            assertEquals(first, sessions.shownId(), "Needs you's card opens its session");
            assertNull(screen.getScene(), "and the start screen goes");

            fx.ade().registry().run(AdeSessions.NEW_SESSION);
            Button recentCard = screen.sessionCards().stream()
                    .filter(b -> second.equals(b.getUserData()))
                    .findFirst()
                    .orElseThrow();
            recentCard.fire();
            assertEquals(second, sessions.shownId(), "a recent card opens its session");
            assertNull(screen.getScene());
            assertNotNull(sessions.composer().getScene(), "its transcript and composer show");
        });
    }

    @Test
    void theFirstRunCardsStillAppearOnTheStartScreen() throws Exception {
        AdeSessions sessions = openAde(false, true, true);
        FxTestSupport.runOnFx(() -> {
            AdeStartScreen screen = sessions.startScreen();
            assertTrue(shownUnder(screen, sessions.center()));
            Node ai = find(screen, "ade-ai-card");
            assertNotNull(ai, "AI is off: Turn on AI (U1)");
            assertNotNull(find(screen, "ade-keymap-card"), "an ADE-only first launch asks for the keymap");
            assertNotNull(find(screen, "ade-agents-found"), "the agents found on this computer");
            screen.input.setText("Fix the cart");
            assertTrue(screen.send.isDisabled(), "AI off: Send waits, as the dialog's Start does");
            ((Button) java.util.Objects.requireNonNull(find(ai, "ade-ai-turn-on"))).fire();
            assertTrue(sessions.firstRun.isOn());
            assertNull(find(screen, "ade-ai-card"), "the card goes once AI is on");
            assertEquals("Fix the cart", screen.input.getText(), "what was typed stays");
            assertFalse(screen.send.isDisabled(), "and Send can start now");
        });
    }

    @Test
    void moreOptionsOpensTheNewSessionDialog() throws Exception {
        AdeSessions sessions = openAde(false);
        List<List<Path>> asked = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            AdeStartScreen screen = sessions.startScreen();
            // The seam answers the dialog as its Start would.
            sessions.askNewSession = folders -> {
                asked.add(folders);
                return Optional.empty();
            };
            screen.input.setText("Add a badge");
            screen.moreOptions.fire();
            assertEquals(1, asked.size(), "the dialog was asked");
            assertNotNull(sessions.lastPlaces);
            assertTrue(sessions.lastPlaces.chosen().is(project), "on the start screen's project");
            assertTrue(sessions.lastPlaces.toPrompt(), "the keys in First prompt");
            fx.ade().registry().run(AdeSessions.NEW_SESSION_DIALOG);
            assertEquals(2, asked.size(), "its command asks it too");
        });
    }

    @Test
    void startFromAnIssueAttachesItsTextAndNamesTitlesAndClosesFromIt() throws Exception {
        FakePrHost host = new FakePrHost();
        host.issues = List.of(new IssueListParser.Issue(
                12, "Fix the cart total", "ada", "OPEN", List.of("bug"), "", "https://example.invalid/o/r/issues/12"));
        host.details.put(
                12,
                new IssueViewParser.IssueDetail(
                        12,
                        "Fix the cart total",
                        "Two items of 0.10 add up to 0.21.",
                        "ada",
                        "OPEN",
                        List.of("bug"),
                        "https://example.invalid/o/r/issues/12"));
        AdeSessions.prHostForTest = w -> host;
        List<AdeIssuePicker> pickers = new ArrayList<>();
        AdeIssuePicker.shownForTest = pickers::add;
        AdeSessions sessions = openAde(true);
        git(project, "branch", "agent/12-fix-the-cart-total"); // taken: the issue's branch gets -2
        AdeStartScreen screen = FxTestSupport.callOnFx(sessions::startScreen);
        Await.until(() -> onFx(() -> screen.model().git()), "the project's check read");
        FxTestSupport.runOnFx(() -> {
            assertTrue(screen.fromIssue.isVisible(), "a Git project: Start from an issue");
            screen.model().worktree(false);
            screen.fromIssue.fire();
            assertEquals(1, pickers.size(), "the picker opened");
            AdeIssuePicker picker = pickers.getFirst();
            picker.load();
            assertEquals(List.of("where", "issues github"), host.calls);
            assertEquals(1, picker.list.getItems().size());
            picker.enter();
            assertEquals("issue 12", host.calls.getLast(), "the issue picked is read with its text");

            AgentMention chip = AdeIssues.issueOf(screen.assist.mentions());
            assertNotNull(chip, "the issue is attached as a chip");
            assertEquals("#12 Fix the cart total", chip.label());
            assertTrue(chip.text().endsWith("Two items of 0.10 add up to 0.21."), chip.text());
            assertTrue(screen.attached.isVisible());
            assertNotNull(screen.attached.lookup(".agent-chip-edit"), "its chip has Edit");
            assertEquals(tr("ade.issue.prompt", "#12"), screen.input.getText(), "an empty field gets a prompt");
            assertEquals("", screen.model().branchName(), "no name typed: a taken one is never refused");
            assertTrue(screen.model().worktree(), "a branch named after the issue: a worktree");
            assertEquals(tr("ade.start.worktreeNamed", "12-fix-the-cart-total"), screen.worktree.getText());

            screen.assist.removeMention(chip); // × takes it off, and the name with it
            assertEquals(tr("ade.place.worktree"), screen.worktree.getText());
            screen.input.setText("Keep the tests green");
            screen.useIssue(chip);
            assertEquals("Keep the tests green", screen.input.getText(), "what was typed stays");
            Event.fireEvent(screen.input, press(KeyCode.ENTER, false, false));
        });
        Await.until(() -> onFx(() -> sessions.shownId() != null), "the session started");
        Await.until(
                () -> onFx(() -> sessions.chat(sessions.shownId()).transcript().entries().stream()
                        .anyMatch(e -> e instanceof TranscriptEvent.UserPrompt)),
                "the first prompt in the transcript");
        FxTestSupport.runOnFx(() -> {
            SessionRecord r = record(sessions, sessions.shownId());
            assertEquals("agent/12-fix-the-cart-total-2", r.branch(), "taken: the next free name");
            assertEquals("Fix the cart total", r.title(), "titled after the issue");
            assertEquals(
                    new SessionExtras.IssueLink(12, "Fix the cart total", "https://example.invalid/o/r/issues/12"),
                    r.extras().issue(),
                    "kept, so Open PR closes it");
            TranscriptEvent.UserPrompt first = sessions.chat(sessions.shownId()).transcript().entries().stream()
                    .filter(e -> e instanceof TranscriptEvent.UserPrompt)
                    .map(e -> (TranscriptEvent.UserPrompt) e)
                    .findFirst()
                    .orElseThrow();
            assertEquals("Keep the tests green", first.text(), "the issue's text is not the user's prompt");
            assertTrue(
                    first.context() != null && first.context().contains("#12 Fix the cart total"),
                    "the prompt's card names the issue attached: " + first.context());
            assertTrue(screen.assist.mentions().isEmpty(), "the chip went with the session");
        });
        awaitTurnEnded(sessions);
    }

    private void awaitTurnEnded(AdeSessions sessions) throws InterruptedException {
        Await.until(
                () -> onFx(() -> {
                    String id = sessions.shownId();
                    return id == null
                            || sessions.chat(id) == null
                            || !sessions.chat(id).transcript().busy();
                }),
                "the session's turn ended");
    }

    private static String git(Path dir, String... args) throws Exception {
        List<String> command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command)
                .directory(dir.toFile())
                .redirectErrorStream(true)
                .start();
        String out = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (process.waitFor() != 0) {
            throw new AssertionError("git " + String.join(" ", args) + " failed: " + out);
        }
        return out;
    }
}
