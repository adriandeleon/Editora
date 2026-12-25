package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;

import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.SplitPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.AcpJson;
import com.editora.agent.FakeAcpAgent;
import com.editora.config.AdeWindowState;
import com.editora.project.ProjectServices;
import com.editora.project.ProjectServicesRegistry;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.testkit.Await;
import com.editora.text.LspDiagnostic;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * P7 of docs/ade-redesign-proposals-2026-12-12.md, "A side pane that earns its space", in the real ADE window: the pane
 * starts closed for a new window and a new session, the rail's badges say what the closed panes have, a file change
 * never opens the pane (D3), each session keeps its pane open or closed at its width, a narrow window lays the pane over
 * the transcript, and the empty Run pane offers Run Tests and Run App.
 */
@Tag("fx")
class AdeSidePaneRailFxTest {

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

    private AdeSessions openAde() throws Exception {
        project = Files.createDirectories(dir.resolve("project"));
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            shared.getTrustStore().trust(project);
        });
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> fx.ade() != null
                        && fx.ade().isBuilt()
                        && fx.ade().content() instanceof AdeSessions s
                        && s.catalog() != null),
                "the ADE window built and its session list read");
        return FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private AdeController ade() {
        return fx.ade();
    }

    /** Starts a chat in the project through the New session command and waits for its first turn to end. */
    private String startChat(AdeSessions sessions, String prompt) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, prompt));
            ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id);
        Await.until(
                () -> onFx(() -> sessions.chat(id) != null
                        && sessions.chat(id).session != null
                        && !sessions.chat(id).transcript().busy()),
                "the chat runs and its first turn ended");
        return id;
    }

    private static SessionRecord record(AdeSessions sessions, String id) {
        return sessions.catalog().find(id).orElseThrow();
    }

    /** The rail badge of pane {@code pane}, when it shows; null when hidden. FX thread. */
    private static @Nullable Label badge(AdeSessions sessions, String pane) {
        Label l = sessions.sidePanes().railBadge(pane);
        assertNotNull(l, pane + " has a rail badge slot");
        return l.isVisible() ? l : null;
    }

    @Test
    void aNewWindowAndEachNewSessionStartWithThePaneClosed() throws Exception {
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(
                () -> assertNull(ade().paneShown(), "a new window: closed, the transcript has the width"));
        startChat(sessions, "first");
        // Before P7 the window's first session opened the Diff pane by itself (ADE UI/UX review 2026-12-11, V5).
        FxTestSupport.runOnFx(() -> {
            assertNull(ade().paneShown(), "the first session does not open the pane");
            ade().registry().run("tool.adeFiles");
            assertEquals("files", ade().paneShown());
        });
        startChat(sessions, "second");
        FxTestSupport.runOnFx(() -> assertNull(ade().paneShown(), "a new session starts closed"));
    }

    @Test
    void aFileChangeShowsABadgeAndNeverOpensThePane() throws Exception {
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "change a file");
        Path file = Files.writeString(project.resolve("A.txt"), "new\n");
        AgentSession session = FxTestSupport.callOnFx(() -> sessions.chat(id).session);
        AgentChangeSets changes = session.changes();
        assertNotNull(changes);
        changes.beforeAgentWrite(file, "old\n", false); // the agent's write, as from its own thread
        FxTestSupport.runOnFx(() -> sessions.sidePanes().filesChanged(session)); // what the window hears after it
        FxTestSupport.awaitFxCondition(() -> badge(sessions, "diff") != null, "the Diff badge shows");
        FxTestSupport.runOnFx(() -> {
            assertNull(ade().paneShown(), "a file change never opens the pane (D3)");
            Label diff = badge(sessions, "diff");
            assertEquals("1", diff.getText());
            assertTrue(
                    diff.getStyleClass().contains("ade-rail-accent"),
                    diff.getStyleClass().toString());
            Button button = sessions.sidePanes().button("diff");
            assertTrue(
                    button.getAccessibleText().contains(tr("ade.rail.diff", 1)),
                    "said in words too: " + button.getAccessibleText());
            assertNull(sessions.sidePanes().pane("diff"), "no pane was built to count");
        });
        changes.keep(file, "new\n");
        FxTestSupport.awaitFxCondition(() -> badge(sessions, "diff") == null, "kept: nothing left to review");
        changes.beforeAgentWrite(file, "new\n", false);
        FxTestSupport.awaitFxCondition(() -> badge(sessions, "diff") != null, "written again since the keep");
    }

    @Test
    void theBadgesSayWhatEachClosedPaneHas() throws Exception {
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "work");
        Path folder = project.toAbsolutePath().normalize();
        Path file = Files.writeString(project.resolve("B.java"), "class B {}\n");
        ProjectServicesRegistry.Lease lease =
                FxTestSupport.callOnFx(() -> sessions.sidePanes().host().lease(folder));
        assertNotNull(lease, "the folder's services live, as an agent's tools keep them");
        try {
            TranscriptModel model =
                    FxTestSupport.callOnFx(() -> sessions.chat(id).transcript());
            AdePaneBadges rail =
                    FxTestSupport.callOnFx(() -> sessions.sidePanes().rail());
            assertNotNull(rail);
            int before = FxTestSupport.callOnFx(rail::counts);
            FxTestSupport.runOnFx(() -> {
                model.add(new TranscriptEvent.Busy(true));
                model.add(new TranscriptEvent.Plan(List.of(
                        new AcpJson.PlanEntry("read", "completed"), new AcpJson.PlanEntry("write", "in_progress"))));
                model.add(new TranscriptEvent.ToolCall(new AcpJson.ToolCall(
                        "run-1", "mvn test", "execute", "in_progress", List.of(), "", "mvn test")));
                model.add(new TranscriptEvent.ToolCall(new AcpJson.ToolCall(
                        "edit-1",
                        "Edit B.java",
                        "edit",
                        "completed",
                        List.of(new AcpJson.Location(file.toString(), 1)),
                        "",
                        null)));
            });
            FxTestSupport.awaitFxCondition(() -> badge(sessions, "plan") != null, "the Plan badge shows");
            FxTestSupport.runOnFx(() -> {
                assertEquals(1, rail.counts() - before, "four events, one count in the pulse");
                assertEquals("1/2", badge(sessions, "plan").getText(), "done/total");
                Label run = badge(sessions, "runTest");
                assertNotNull(run, "a dot while the agent runs a command");
                assertTrue(run.getStyleClass().contains("ade-rail-dot"));
                assertTrue(run.getStyleClass().contains("ade-rail-pass"));
                assertTrue(sessions.sidePanes()
                        .button("runTest")
                        .getAccessibleText()
                        .contains(tr("ade.rail.running")));
            });
            // The turn ends: the command is done, and the folder's live services are watched from now on.
            FxTestSupport.runOnFx(() -> model.add(new TranscriptEvent.Busy(false)));
            FxTestSupport.awaitFxCondition(() -> badge(sessions, "runTest") == null, "no dot once nothing runs");
            ProjectServices services = lease.services();
            services.diagnostics()
                    .accept(
                            file,
                            List.of(
                                    diagnostic(LspDiagnostic.Severity.WARNING),
                                    diagnostic(LspDiagnostic.Severity.WARNING)));
            FxTestSupport.awaitFxCondition(
                    () -> badge(sessions, "problems") != null
                            && "2".equals(badge(sessions, "problems").getText()),
                    "two problems in the file the session changed");
            FxTestSupport.runOnFx(() -> assertTrue(
                    badge(sessions, "problems").getStyleClass().contains("ade-rail-warn"), "warnings: amber"));
            services.diagnostics()
                    .accept(
                            file,
                            List.of(
                                    diagnostic(LspDiagnostic.Severity.ERROR),
                                    diagnostic(LspDiagnostic.Severity.WARNING)));
            FxTestSupport.awaitFxCondition(
                    () -> badge(sessions, "problems") != null
                            && badge(sessions, "problems").getStyleClass().contains("ade-rail-error"),
                    "an error: red");
            FxTestSupport.runOnFx(() -> {
                assertNull(ade().paneShown(), "nothing opened the pane");
                assertNull(sessions.sidePanes().pane("problems"), "no pane was built to count");
                assertNull(sessions.sidePanes().pane("plan"));
            });
        } finally {
            lease.close();
        }
    }

    /**
     * 0.32.0 guide pictures, 2026-12-25: the Plan button's "2/4" covered most of its icon and stuck out over the pane's
     * edge. A pill wider than one digit's goes under the icon, inside the rail; one digit keeps the icon's corner.
     */
    @Test
    void aWideBadgeLeavesTheIconInViewAndStaysOnTheRail() throws Exception {
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "plan it");
        TranscriptModel model = FxTestSupport.callOnFx(() -> sessions.chat(id).transcript());
        for (int total : List.of(4, 12)) {
            String text = (total - 2) + "/" + total;
            List<AcpJson.PlanEntry> plan = new java.util.ArrayList<>();
            for (int i = 0; i < total; i++) {
                plan.add(new AcpJson.PlanEntry("task " + i, i < total - 2 ? "completed" : "pending"));
            }
            FxTestSupport.runOnFx(() -> model.add(new TranscriptEvent.Plan(plan)));
            FxTestSupport.awaitFxCondition(
                    () -> badge(sessions, "plan") != null
                            && text.equals(badge(sessions, "plan").getText()),
                    "the Plan badge says " + text);
            FxTestSupport.runOnFx(() -> {
                Button button = sessions.sidePanes().button("plan");
                Label pill = badge(sessions, "plan");
                button.getScene().getRoot().applyCss();
                button.getScene().getRoot().layout();
                Bounds at = pill.localToScene(pill.getLayoutBounds());
                Node glyph = button.lookup(".toolbar-icon");
                Bounds icon = glyph.localToScene(glyph.getLayoutBounds());
                Region rail = (Region) button.getParent();
                Bounds edge = rail.localToScene(rail.getLayoutBounds());
                String where = text + " at " + at + ", icon at " + icon + ", rail at " + edge;
                assertTrue(at.getMinX() >= edge.getMinX() && at.getMaxX() <= edge.getMaxX(), "on the rail: " + where);
                assertTrue(at.getMinY() >= icon.getMaxY(), "under the icon: " + where);
                Bounds own = button.localToScene(button.getLayoutBounds());
                assertTrue(
                        at.getMaxY() <= own.getMaxY() && icon.getMinY() >= own.getMinY(),
                        "in its own button, " + own + ": " + where);
            });
        }
    }

    private static LspDiagnostic diagnostic(LspDiagnostic.Severity severity) {
        return new LspDiagnostic(0, 0, 0, 1, severity, "bad", "", "test");
    }

    /** Runs git in {@code dir}, failing the test on a non-zero exit. */
    private static void git(Path dir, String... args) throws Exception {
        List<String> command = new java.util.ArrayList<>(List.of("git", "-c", "commit.gpgsign=false"));
        command.addAll(List.of(args));
        Process p = new ProcessBuilder(command)
                .directory(dir.toFile())
                .redirectErrorStream(true)
                .start();
        p.getOutputStream().close();
        String out = new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        assertEquals(0, p.waitFor(), "git " + String.join(" ", args) + ": " + out);
    }

    @Test
    void theGitBadgeSaysWhatTheBranchWaitsForAndOpensNoPane() throws Exception {
        AdeSessions sessions = openAde();
        Path origin = Files.createDirectories(dir.resolve("origin.git"));
        git(origin, "init", "-q", "--bare", "-b", "main");
        git(project, "init", "-q", "-b", "main");
        git(project, "config", "user.email", "editora-test@example.invalid");
        git(project, "config", "user.name", "Editora Test");
        Files.writeString(project.resolve("a.txt"), "one\n");
        git(project, "add", "-A");
        git(project, "commit", "-q", "-m", "first");
        git(project, "remote", "add", "origin", origin.toString());
        git(project, "push", "-q", "-u", "origin", "main");
        String id = startChat(sessions, "work");
        // No IDE window and no MCP server holds the folder's services: the badge reads through its own lease.
        AdePaneBadges rail = FxTestSupport.callOnFx(() -> sessions.sidePanes().rail());
        assertNotNull(rail);
        FxTestSupport.runOnFx(() -> assertTrue(rail.gitLeased(), "the shown session's folder is leased"));
        {
            TranscriptModel model =
                    FxTestSupport.callOnFx(() -> sessions.chat(id).transcript());
            // The agent commits from its shell: the command's end reads the status again.
            Files.writeString(project.resolve("a.txt"), "two\n");
            git(project, "commit", "-q", "-am", "second");
            FxTestSupport.runOnFx(() -> model.add(new TranscriptEvent.ToolCall(new AcpJson.ToolCall(
                    "git-1", "git commit", "execute", "completed", List.of(), "", "git commit -am second"))));
            FxTestSupport.awaitFxCondition(
                    () -> badge(sessions, "git") != null
                            && "↑1".equals(badge(sessions, "git").getText()),
                    "one commit to push");
            FxTestSupport.runOnFx(() -> {
                Label git = badge(sessions, "git");
                assertTrue(git.getStyleClass().contains("ade-rail-accent"));
                // A pill wider than one digit stays on the rail: the window's edge cut "3/3" and "↑2" before.
                git.getScene().getRoot().applyCss();
                git.getScene().getRoot().layout(); // the pill takes its text's width in the next layout
                double right = git.localToScene(git.getBoundsInLocal()).getMaxX();
                assertTrue(
                        right <= git.getScene().getWidth() - 2,
                        "the badge ends at " + right + ", short of the window edge at "
                                + git.getScene().getWidth());
                assertTrue(
                        sessions.sidePanes()
                                .button("git")
                                .getAccessibleText()
                                .contains("1 commit to push to origin/main"),
                        sessions.sidePanes().button("git").getAccessibleText());
                assertNull(ade().paneShown(), "nothing opened the pane");
                assertNull(sessions.sidePanes().pane("git"), "no pane was built to count");
            });
            // Pushed, and the turn ends: nothing waits on the branch, so no badge.
            git(project, "push", "-q");
            FxTestSupport.runOnFx(() -> model.add(new TranscriptEvent.Busy(false)));
            FxTestSupport.awaitFxCondition(() -> badge(sessions, "git") == null, "up to date: no badge");
        }
        // Following no session (the window closing) lets go of the lease.
        FxTestSupport.runOnFx(() -> {
            rail.follow(null);
            assertFalse(rail.gitLeased(), "no session shown, no lease");
        });
    }

    @Test
    void thePullRequestDotIsColouredByItsChecks() throws Exception {
        FxTestSupport.runOnFx(() -> {
            assertNull(AdePaneBadges.pr(null), "no pull request: no dot");
            AdePaneBadges.Badge failing = AdePaneBadges.pr(
                    new AdeRowMarks.Pr(AdeRowMarks.PrState.OPEN, 12, null, AdeRowMarks.Checks.FAILING));
            assertNotNull(failing);
            assertTrue(failing.dot());
            assertEquals(AdePaneBadges.Tone.RED, failing.tone());
            assertTrue(failing.said().contains("12"), failing.said());
            assertEquals(
                    AdePaneBadges.Tone.GREEN,
                    AdePaneBadges.pr(new AdeRowMarks.Pr(AdeRowMarks.PrState.OPEN, 1, null, AdeRowMarks.Checks.PASSING))
                            .tone());
            assertEquals(
                    AdePaneBadges.Tone.AMBER,
                    AdePaneBadges.pr(new AdeRowMarks.Pr(AdeRowMarks.PrState.DRAFT, 1, null, AdeRowMarks.Checks.PENDING))
                            .tone());
            assertEquals(
                    AdePaneBadges.Tone.ACCENT,
                    AdePaneBadges.pr(new AdeRowMarks.Pr(AdeRowMarks.PrState.OPEN, 1, null, AdeRowMarks.Checks.NONE))
                            .tone());
            assertNull(
                    AdePaneBadges.pr(new AdeRowMarks.Pr(AdeRowMarks.PrState.MERGED, 1, null, AdeRowMarks.Checks.NONE)),
                    "merged: nothing to watch");
        });
    }

    /** The side pane's split, and its pane column's width as set by the divider at {@code position}. FX thread. */
    private double dragPaneTo(double position) {
        SplitPane split = (SplitPane) ade().stage().getScene().lookup(".ade-columns");
        assertNotNull(split);
        split.getDividers().getLast().setPosition(position);
        ade().stage().getScene().getRoot().applyCss();
        ade().stage().getScene().getRoot().layout();
        return ade().paneWidthNow();
    }

    @Test
    void eachSessionKeepsItsPaneOpenOrClosedAtItsWidth() throws Exception {
        AdeSessions sessions = openAde();
        FxTestSupport.runOnFx(() -> ade().stage().setWidth(1400));
        String a = startChat(sessions, "a");
        FxTestSupport.runOnFx(() -> ade().registry().run("tool.adeFiles"));
        double widthA = FxTestSupport.callOnFx(() -> dragPaneTo(0.62));
        String b = startChat(sessions, "b");
        FxTestSupport.runOnFx(() -> {
            assertNull(ade().paneShown(), "b is new: closed");
            ade().registry().run("tool.adePlan");
        });
        double widthB = FxTestSupport.callOnFx(() -> dragPaneTo(0.78));
        assertTrue(Math.abs(widthA - widthB) > 40, widthA + " vs " + widthB);
        String c = startChat(sessions, "c");
        FxTestSupport.runOnFx(() -> assertNull(ade().paneShown(), "c is new: closed"));

        FxTestSupport.runOnFx(() -> sessions.show(record(sessions, a)));
        FxTestSupport.awaitFxCondition(
                () -> "files".equals(ade().paneShown()) && Math.abs(ade().paneWidthNow() - widthA) < 2,
                "a: Files, at a's width");
        FxTestSupport.runOnFx(() -> sessions.show(record(sessions, b)));
        FxTestSupport.awaitFxCondition(
                () -> "plan".equals(ade().paneShown()) && Math.abs(ade().paneWidthNow() - widthB) < 2,
                "b: Plan, at b's width");
        FxTestSupport.runOnFx(() -> sessions.show(record(sessions, c)));
        FxTestSupport.runOnFx(() -> assertNull(ade().paneShown(), "c: still closed"));
        FxTestSupport.runOnFx(() -> {
            sessions.show(record(sessions, a));
            ade().close();
        });
        assertTrue(fx.shared.flushWrites());
        AdeWindowState saved = fx.shared.readAdeState();
        assertNotNull(saved.paneOf(a));
        assertNotNull(saved.paneOf(b));
        assertNotNull(saved.paneOf(c));
        assertEquals("files", saved.paneOf(a).pane);
        assertTrue(saved.paneOf(a).open);
        assertEquals(widthA, saved.paneOf(a).width, 2);
        assertEquals("plan", saved.paneOf(b).pane);
        assertEquals(widthB, saved.paneOf(b).width, 2);
        assertFalse(saved.paneOf(c).open);
    }

    @Test
    void belowElevenHundredPixelsThePaneLiesOverTheTranscriptAndEscClosesIt() throws Exception {
        AdeSessions sessions = openAde();
        startChat(sessions, "narrow");
        FxTestSupport.runOnFx(() -> ade().stage().setWidth(1000));
        FxTestSupport.awaitFxCondition(
                () -> ade().stage().getScene().getWidth() < 1100
                        && sessions.center().getWidth() > 0,
                "a window 1,000 px wide");
        double transcript = FxTestSupport.callOnFx(() -> sessions.center().getWidth());
        FxTestSupport.runOnFx(() -> {
            ade().registry().run("tool.adeFiles");
            ade().stage().getScene().getRoot().layout();
            assertEquals("files", ade().paneShown());
            assertTrue(ade().paneOverlaid(), "laid over the transcript");
            SplitPane split = (SplitPane) ade().stage().getScene().lookup(".ade-columns");
            assertFalse(split.getItems().contains(sessions.sidePanes().view()), "not in the split");
            assertTrue(sessions.sidePanes().view().getStyleClass().contains("ade-pane-overlay"));
            assertEquals(transcript, sessions.center().getWidth(), 1, "the transcript is not squeezed");
            Node focus = ade().stage().getScene().getFocusOwner();
            assertNotNull(focus);
            Event.fireEvent(
                    focus, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
            assertNull(ade().paneShown(), "Esc closes the pane laid over");
            assertFalse(ade().paneOverlaid());
            assertTrue(
                    ade().stage().getScene().getFocusOwner() != null
                            && inside(
                                    sessions.center(), ade().stage().getScene().getFocusOwner()),
                    "the focus goes back to the transcript");

            ade().registry().run("tool.adeFiles");
            assertTrue(ade().paneOverlaid());
            Region center = sessions.center();
            Event.fireEvent(
                    center,
                    new MouseEvent(
                            MouseEvent.MOUSE_PRESSED,
                            10,
                            10,
                            10,
                            10,
                            MouseButton.PRIMARY,
                            1,
                            false,
                            false,
                            false,
                            false,
                            true,
                            false,
                            false,
                            false,
                            false,
                            false,
                            null));
            assertNull(ade().paneShown(), "a click outside closes it");

            ade().registry().run("tool.adeFiles");
        });
        FxTestSupport.runOnFx(() -> ade().stage().setWidth(1300));
        FxTestSupport.awaitFxCondition(
                () -> !ade().paneOverlaid() && "files".equals(ade().paneShown()), "wide again: docked in the split");
        FxTestSupport.runOnFx(() -> {
            SplitPane split = (SplitPane) ade().stage().getScene().lookup(".ade-columns");
            assertTrue(split.getItems().contains(sessions.sidePanes().view()), "in the split");
            assertFalse(sessions.sidePanes().view().getStyleClass().contains("ade-pane-overlay"));
            KeyEvent esc = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false);
            Event.fireEvent(sessions.sidePanes().view(), esc);
            assertEquals("files", ade().paneShown(), "a docked pane keeps Esc for what is in it");
        });
        FxTestSupport.runOnFx(() -> ade().stage().setWidth(1000));
        FxTestSupport.awaitFxCondition(
                () -> ade().paneOverlaid() && "files".equals(ade().paneShown()), "narrow again: laid over, still open");
    }

    private static boolean inside(Region region, @Nullable Node node) {
        for (Node n = node; n != null; n = n.getParent()) {
            if (n == region) {
                return true;
            }
        }
        return false;
    }

    @Test
    void everyPaneCommandStillOpensItsPane() throws Exception {
        AdeSessions sessions = openAde();
        startChat(sessions, "panes");
        FxTestSupport.runOnFx(() -> {
            for (String pane : AdeWindowState.PANES) {
                ade().registry().run(AdeWindow.paneCommand(pane));
                assertEquals(pane, ade().paneShown(), AdeWindow.paneCommand(pane));
                assertEquals(pane, sessions.sidePanes().shown());
                Button button = sessions.sidePanes().button(pane);
                assertNotNull(button);
                assertTrue(
                        button.getAccessibleText().startsWith(tr("ade.pane." + pane)),
                        "the rail names its pane on hover: " + button.getAccessibleText());
            }
            ade().registry().run(AdeWindow.paneCommand(AdeWindowState.OLD_TASKS_PANE));
            assertEquals("plan", ade().paneShown(), "tool.adeTasks shows Plan");
        });
    }

    @Test
    void theEmptyPanesOfferTheirNextAction() throws Exception {
        AdeSessions sessions = openAde();
        startChat(sessions, "empty");
        FxTestSupport.runOnFx(() -> ade().registry().run("tool.adeDiff"));
        AdeDiffPane diff =
                FxTestSupport.callOnFx(() -> (AdeDiffPane) sessions.sidePanes().pane("diff"));
        FxTestSupport.awaitFxCondition(
                () -> diff.placeholderText().equals(tr("ade.diff.noChanges")), "the Diff pane has nothing yet");
        assertEquals("No changes yet.", FxTestSupport.callOnFx(diff::placeholderText));

        FxTestSupport.runOnFx(() -> ade().registry().run("tool.adeRunTest"));
        AdeRunTestPane run = FxTestSupport.callOnFx(
                () -> (AdeRunTestPane) sessions.sidePanes().pane("runTest"));
        FxTestSupport.awaitFxCondition(() -> !run.nextActions().isEmpty(), "the empty Run pane offers its actions");
        FxTestSupport.runOnFx(() -> {
            Button runTests = run.nextActions().getFirst();
            assertEquals(tr("ade.runTestPane.runTests"), runTests.getText());
            assertTrue(runTests.isVisible());
            assertFalse(run.nextActions().get(1).isVisible(), "no run configuration: no Run App");
            runTests.fire();
        });
        // An empty folder has no build to run its tests: Run Tests ran, and says why nothing started.
        FxTestSupport.awaitFxCondition(() -> !run.runNoteText().isEmpty(), "Run Tests ran its command");
    }
}
