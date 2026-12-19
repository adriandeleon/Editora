package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.objective.GroupReview;
import com.editora.objective.Objective;
import com.editora.objective.ObjectiveStore;
import com.editora.objective.ObjectiveStores;
import com.editora.objective.ReviewGroup;
import com.editora.objective.TurnRecord;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Semantic review end to end (O8, docs/design/ade/objectives.md), with the fake agent writing files on disk as its own
 * shell would, in a real Git repository: each turn kept with the files its checkpoints say it changed and the plan steps
 * it worked on; the card's groups by step; Accept is review metadata only, no file, index or status touched; a file
 * changed by hand after makes the group to be reviewed again; Request Revision records the note and sends it to the
 * agent, whose revision makes the group revised; a file opens the Diff pane; by criterion, the rest.
 */
@Tag("fx")
class AdeObjectiveReviewFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @BeforeEach
    void switchOn() {
        System.setProperty(ObjectiveStores.SWITCH, "true");
    }

    @AfterEach
    void tearDown() throws Exception {
        System.clearProperty(ObjectiveStores.SWITCH);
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
        git(project, "init", "-q");
        git(project, "config", "user.email", "t@example.com");
        git(project, "config", "user.name", "T");
        git(project, "config", "commit.gpgsign", "false");
        Files.createDirectories(project.resolve("src"));
        Files.writeString(project.resolve("src/Retry.java"), "v0\n");
        Files.writeString(project.resolve("README.md"), "readme\n");
        git(project, "add", "-A");
        git(project, "commit", "-q", "-m", "init");
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            shared.getTrustStore().trust(project);
        });
    }

    private AdeSessions openAde() throws Exception {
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

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private static <T> T fxGet(Callable<T> get) {
        try {
            return FxTestSupport.callOnFx(get);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private String startChat(AdeSessions sessions, String prompt) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, prompt));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id);
        return id;
    }

    private static void awaitTurn(AdeSessions sessions, String id, String prompt) throws InterruptedException {
        Await.until(
                () -> onFx(() -> {
                    SessionCatalog catalog = sessions.catalog();
                    SessionRecord r = catalog == null ? null : catalog.find(id).orElse(null);
                    AdeChat chat = sessions.chat(id);
                    String reply = chat == null ? null : chat.transcript().lastReply();
                    return r != null
                            && r.status() == SessionRecord.Status.DONE
                            && !chat.transcript().busy()
                            && reply != null
                            && reply.endsWith(prompt + "]]");
                }),
                "the turn of '" + prompt + "' is done");
    }

    private static void turn(AdeSessions sessions, String id, String prompt) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.composer().setText(prompt);
            sessions.composer().submit();
        });
        awaitTurn(sessions, id, prompt);
    }

    private ObjectiveStore store() {
        try {
            return ObjectiveStores.of(fx.shared).open().get(10, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private Objective find(String objectiveId) {
        return store().find(objectiveId).orElseThrow();
    }

    private static AdeObjectiveReview review(AdeSessions sessions) {
        return java.util.Objects.requireNonNull(
                sessions.objectiveView(AdeObjectiveWorkspace.View.CHANGES).review());
    }

    private static List<String> turns(Objective o) {
        List<String> out = new ArrayList<>();
        for (TurnRecord t : o.review().turns()) {
            out.add(t.turn() + " " + t.files() + " " + t.steps());
        }
        return out;
    }

    @Test
    void groupsByStepAcceptAppliesNothingAChangeAsksAgainAndARevisionGoesToTheAgent() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "look around #echo");
        awaitTurn(sessions, id, "look around #echo");
        FxTestSupport.runOnFx(() -> {
            sessions.objectives().ask = (draft, making) ->
                    Optional.of(new AdeObjectives.Draft("Retry payments", List.of("retries work", "docs updated")));
            fx.ade().registry().run(AdeObjectives.MAKE);
        });
        Await.until(() -> onFx(() -> sessions.objectiveCard() != null), "the card shows");
        String oid =
                FxTestSupport.callOnFx(() -> sessions.objectives().openFor(id).id());
        FxTestSupport.runOnFx(() -> sessions.objectives().setExpanded(oid, true));
        assertTrue(!fxGet(() -> review(sessions).isVisible()), "nothing changed yet: no review");

        String first =
                "go #steps[Add a retry=in_progress|Write the docs] #disk[src/Retry.java=v1|src/RetryTest.java=t1]";
        turn(sessions, id, first);
        Await.until(() -> find(oid).review().turns().size() == 1, "the turn kept for review");
        int n1 = find(oid).review().turns().getFirst().turn();
        assertEquals(
                List.of(n1 + " [src/Retry.java, src/RetryTest.java] [s1]"),
                turns(find(oid)),
                "the files its checkpoints saw, though written past Editora; the step in progress");

        String second = "on #steps[Add a retry=completed|Write the docs=in_progress] #disk[README.md=docs]";
        turn(sessions, id, second);
        Await.until(() -> find(oid).review().turns().size() == 2, "the second turn kept");
        assertEquals(n1 + 1 + " [README.md] [s1, s2]", turns(find(oid)).get(1), "s1 finished in it, s2 worked on");
        Await.until(
                () -> onFx(() -> review(sessions).keys().equals(List.of("step:s1", "step:s2"))),
                "the card's groups by step");
        assertEquals(
                List.of("README.md", "src/Retry.java", "src/RetryTest.java"),
                fxGet(() -> review(sessions).fileLinks("step:s1").stream()
                        .map(l -> l.getText())
                        .toList()),
                "every file of every turn on s1");
        assertEquals(
                tr("ade.objective.review.status.TO_REVIEW"),
                fxGet(() -> review(sessions).statusText("step:s2")));
        assertEquals(
                tr("ade.objective.review.summary", 2, 0, 0),
                fxGet(() -> review(sessions).summaryText()));
        double sceneHeight = fxGet(() -> fx.ade().stage().getScene().getHeight());
        AdeObjectiveSection changes = fxGet(() -> sessions.objectiveView(AdeObjectiveWorkspace.View.CHANGES));
        Await.until(() -> onFx(() -> changes.bodyHeight() > 0), "the Changes view laid out");
        assertTrue(
                fxGet(changes::bodyHeight) <= sceneHeight * AdeObjectiveSection.BODY_SHARE + 1,
                "the Changes view scrolls past its share of the window: it never pushes it past the screen");
        assertEquals(sceneHeight, fxGet(() -> fx.ade().stage().getScene().getHeight()), "the window kept its height");

        // Accept: review metadata, nothing applied.
        String status = git(project, "status", "--porcelain");
        byte[] index = Files.readAllBytes(project.resolve(".git/index"));
        String readme = Files.readString(project.resolve("README.md"));
        FxTestSupport.runOnFx(() -> {
            review(sessions).acceptButton("step:s2").requestFocus();
            review(sessions).acceptButton("step:s2").fire();
        });
        Await.until(
                () -> onFx(() -> tr("ade.objective.review.status.ACCEPTED")
                        .equals(review(sessions).statusText("step:s2"))),
                "s2 accepted");
        GroupReview accepted = find(oid).review().mark("step:s2").orElseThrow();
        assertEquals(GroupReview.Status.ACCEPTED, accepted.status());
        assertEquals(
                List.of("README.md"),
                List.copyOf(accepted.fingerprints().keySet()),
                "the group's files fingerprinted: s2 is the second turn's alone");
        assertArrayEquals(index, Files.readAllBytes(project.resolve(".git/index")), "the index untouched");
        assertEquals(status, git(project, "status", "--porcelain"), "the status untouched");
        assertEquals(readme, Files.readString(project.resolve("README.md")), "the file untouched");
        assertTrue(fxGet(() -> review(sessions).acceptButton("step:s2").isDisabled()), "accepted: Accept grayed");
        assertSame(
                fxGet(() -> review(sessions).reviseButton("step:s2")),
                fxGet(() -> fx.ade().stage().getScene().getFocusOwner()),
                "rebuilt: the keyboard stays on the group, on Request Revision");

        // Changed by hand: to review again, seen when the Changes view comes on screen again (C1).
        Files.writeString(project.resolve("README.md"), "docs, edited by hand\n", StandardCharsets.UTF_8);
        FxTestSupport.runOnFx(() -> {
            Objective o = sessions.objectiveCard().shown();
            sessions.objectives().showView(o, AdeObjectiveWorkspace.View.OVERVIEW); // the side pane closed
            sessions.objectives().showView(o, AdeObjectiveWorkspace.View.CHANGES);
        });
        Await.until(
                () -> onFx(() -> tr("ade.objective.review.status.CHANGED")
                        .equals(review(sessions).statusText("step:s2"))),
                "s2 changed since accepted");

        // Request Revision: recorded, then sent to the agent as its next prompt; its revision makes s1 revised.
        FxTestSupport.runOnFx(() -> review(sessions).reviseButton("step:s1").fire());
        TextField note = fxGet(() -> review(sessions).noteField());
        assertNotNull(note, "the note's field opens");
        Await.until(() -> onFx(() -> note.isFocused()), "the keyboard in the note");
        String said = "Use a backoff #steps[Add a retry=completed|Write the docs=in_progress] #disk[src/Retry.java=v2]";
        Objective before = find(oid);
        ReviewGroup s1 = ReviewGroup.of(before, ReviewGroup.By.STEP).getFirst();
        FxTestSupport.runOnFx(() -> {
            note.setText(said);
            note.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
        });
        awaitTurn(sessions, id, AdeObjectives.revisionPrompt(before, s1, said));
        GroupReview asked = find(oid).review().mark("step:s1").orElseThrow();
        assertEquals(GroupReview.Status.REVISION, asked.status());
        assertEquals(said, asked.note());
        Await.until(() -> find(oid).review().turns().size() == 3, "the revision's turn kept");
        assertEquals(
                n1 + 2 + " [src/Retry.java] [s2]",
                turns(find(oid)).get(2),
                "s1 done before it and after: the turn worked on s2, in progress through it");
        Await.until(
                () -> onFx(() -> tr("ade.objective.review.status.REVISED")
                        .equals(review(sessions).statusText("step:s1"))),
                "s1 revised: to review again");

        // A file opens its change in the Diff pane.
        FxTestSupport.runOnFx(
                () -> review(sessions).fileLinks("step:s1").getFirst().fire());
        Await.until(() -> onFx(() -> "diff".equals(sessions.sidePanes().shown())), "the Diff pane on the file");

        // By criterion: the agent's list names no criterion, so all is in the rest.
        FxTestSupport.runOnFx(
                () -> review(sessions).byButton(ReviewGroup.By.CRITERION).fire());
        assertEquals(List.of("criterion:-"), fxGet(() -> review(sessions).keys()));
        assertSame(
                Boolean.TRUE,
                fxGet(() -> review(sessions).byButton(ReviewGroup.By.CRITERION).isSelected()));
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
