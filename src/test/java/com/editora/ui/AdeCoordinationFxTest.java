package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.layout.VBox;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.objective.ArtifactIndex;
import com.editora.objective.Objective;
import com.editora.objective.ObjectiveAttention;
import com.editora.objective.ObjectiveState;
import com.editora.objective.ObjectiveStore;
import com.editora.objective.ObjectiveStores;
import com.editora.objective.PlanStep;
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
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * C13 in a real window, with the fake agent: an objective handed to another session goes on in the same folder with
 * what was done; another attempt starts by itself in a worktree, is compared, and one is kept; two objectives in one
 * folder learn of the file both changed; the artifacts are listed; the lead is asked to explain a change.
 */
@Tag("fx")
class AdeCoordinationFxTest {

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
        FxTestSupport.runOnFx(() -> Confirm.answerWith(null));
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

    /** Makes an objective of chat {@code id}, with two criteria; returns its id. */
    private String makeObjective(AdeSessions sessions, String id) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.objectives().ask = (draft, making) ->
                    Optional.of(new AdeObjectives.Draft("Retry payments", List.of("retries work", "docs updated")));
            fx.ade().registry().run(AdeObjectives.MAKE);
        });
        Await.until(() -> onFx(() -> sessions.objectiveCard() != null), "the card shows");
        return FxTestSupport.callOnFx(() -> sessions.objectives().openFor(id).id());
    }

    private static String heard(AdeSessions sessions, String id) {
        return fxGet(() -> String.valueOf(sessions.chat(id).transcript().lastReply()));
    }

    private static List<String> radar(AdeSessions sessions) {
        return fxGet(() -> sessions.objectiveCard().radarRows().stream()
                .map(r -> ((Label) r.getChildren().getFirst()).getText())
                .toList());
    }

    private static MenuItem choice(List<MenuItem> rows, String text) {
        return rows.stream()
                .filter(m -> text.equals(m.getText()))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        text + " among " + rows.stream().map(MenuItem::getText).toList()));
    }

    /** The rows the More menu's submenu {@code at} has once it opens. */
    private static Menu submenu(AdeSessions sessions, int at) {
        return fxGet(() -> {
            MenuButton more = sessions.objectiveCard().moreMenu();
            more.getOnShowing().handle(new Event(MenuButton.ON_SHOWING));
            return (Menu) more.getItems().get(at);
        });
    }

    @Test
    void aHandOffGoesOnInTheSameFolderKnowingWhatWasDone() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String first = startChat(sessions, "look around #echo");
        awaitTurn(sessions, first, "look around #echo");
        String oid = makeObjective(sessions, first);
        Files.writeString(project.resolve("#echo.txt"), "its name has the fake agent say what it was told\n");
        turn(
                sessions,
                first,
                "one #steps[Add a retry=completed|Write the docs=pending] #disk[src/Retry.java=v1|#echo.md=x]");
        Await.until(() -> find(oid).review().turns().size() == 1, "the turn kept");

        // the same agent again: the model may differ, the folder does not
        Menu to = submenu(sessions, 0);
        assertFalse(to.isDisable());
        String name = AcpAgentRegistry.AgentDef.CLAUDE.displayName();
        FxTestSupport.runOnFx(
                () -> choice(to.getItems(), tr("ade.handOff.same", name)).fire());
        Await.until(() -> find(oid).runIds().size() == 2, "another run leads it");
        String second = ObjectiveAttention.leadRun(find(oid));
        assertNotEquals(first, second);
        assertEquals(second, fxGet(sessions::shownId), "it is shown");
        Await.until(() -> heard(sessions, second).contains("handed this objective to you"), "it was told");
        String told = heard(sessions, second);
        assertTrue(told.contains("Retry payments"), "with the brief: " + told);
        assertTrue(told.contains("src/Retry.java"), "what changed so far: " + told);
        assertTrue(told.contains("Write the docs"), "the plan as it stands: " + told);
        SessionRecord now = fxGet(() -> sessions.catalog().find(second).orElseThrow());
        assertEquals(
                fxGet(() -> AdeChat.folderOf(sessions.catalog().find(first).orElseThrow())), AdeChat.folderOf(now));
        turn(sessions, second, "two #steps[Add a retry=completed|Write the docs=completed] #disk[docs.md=d]");
        Await.until(() -> find(oid).review().turns().size() == 2, "its turn is the objective's");
        assertEquals(
                List.of("#echo.md", "docs.md", "src/Retry.java"),
                find(oid).landed().files().stream().sorted().toList());
        assertTrue(find(oid).plan().live().stream().allMatch(s -> s.status() == PlanStep.Status.DONE), "and its plan");
        assertEquals(ObjectiveState.REVIEW_READY, find(oid).state());

        // the earlier lead is told it leads no more, and its plan is not the objective's
        FxTestSupport.runOnFx(() -> assertTrue(sessions.list().select(first)));
        long plan = find(oid).plan().revision();
        turn(sessions, first, "what now #echo");
        assertTrue(heard(sessions, first).contains("Another session leads this objective now"), heard(sessions, first));
        turn(sessions, first, "more #steps[Something else=pending]");
        assertEquals(plan, find(oid).plan().revision(), "the plan stays the lead's");
        assertTrue(fxGet(() -> sessions.chat(first).transcript().entries().toString())
                .contains(tr("ade.handOff.to", name)));
        assertNotNull(fxGet(() -> sessions.objectiveCard()), "its card still shows the objective");
    }

    @Test
    void anotherAttemptIsComparedAndOneIsKept() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "look around #echo");
        awaitTurn(sessions, id, "look around #echo");
        String oid = makeObjective(sessions, id);
        turn(sessions, id, "one #steps[Add a retry=completed] #disk[src/Retry.java=v1|docs.md=d]");
        Await.until(() -> find(oid).review().turns().size() == 1, "the turn kept");
        assertEquals("", fxGet(() -> sessions.objectiveCard().attemptText()));

        Menu with = submenu(sessions, 1);
        assertFalse(with.isDisable());
        FxTestSupport.runOnFx(() -> choice(
                        with.getItems(), tr("ade.handOff.same", AcpAgentRegistry.AgentDef.CLAUDE.displayName()))
                .fire());
        Await.until(
                () -> onFx(() ->
                        !id.equals(sessions.shownId()) && sessions.objectives().openFor(sessions.shownId()) != null),
                "the other attempt shows");
        String chat = fxGet(sessions::shownId);
        String other = fxGet(() -> sessions.objectives().openFor(chat).id());
        Await.until(
                () -> store().find(other)
                        .filter(o -> o.state() == ObjectiveState.REVIEW_READY)
                        .isPresent(),
                "it went to work by itself, and is done");
        Path tree = fxGet(() -> AdeChat.folderOf(sessions.catalog().find(chat).orElseThrow()));
        assertNotEquals(project, tree);
        assertEquals("v0\n", Files.readString(tree.resolve("src/Retry.java")), "from before the first turn");
        assertEquals(1, find(other).budget().turns(), "its turn counts for its own budget");
        assertEquals(List.of(), radar(sessions), "attempts do not alarm each other");
        assertEquals(
                tr("ade.attempt.count", tr("ade.attempt.name", 2), 2),
                fxGet(() -> sessions.objectiveCard().attemptText()));

        // beside each other in the Diff pane, with what differs
        FxTestSupport.runOnFx(() -> sessions.objectiveCard()
                .workspace()
                .button(AdeObjectiveWorkspace.View.CHANGES)
                .fire());
        AdeAttempts attempts = fxGet(
                () -> sessions.objectiveView(AdeObjectiveWorkspace.View.CHANGES).attempts());
        Await.until(() -> onFx(() -> attempts.titles().size() == 2), "both are listed");
        assertTrue(fxGet(attempts::titles).get(1).startsWith(tr("ade.attempt.this", tr("ade.attempt.name", 2))));
        assertNull(fxGet(() -> attempts.button("compare", other)), "not with itself");
        FxTestSupport.runOnFx(() -> attempts.button("compare", oid).fire());
        Await.until(
                () -> onFx(() -> sessions.sidePanes().pane("diff") instanceof AdeDiffPane diff
                        && diff.scope().kind() == AdeDiffPane.Kind.COMPARE
                        && diff.rows().stream()
                                .filter(AdeDiffPane.FileRow.class::isInstance)
                                .map(r -> ((AdeDiffPane.FileRow) r)
                                        .file()
                                        .getFileName()
                                        .toString())
                                .sorted()
                                .toList()
                                .equals(List.of("Retry.java", "docs.md"))),
                "what differs between them");

        // a narrow pane keeps the review's title readable beside its buttons, Explain among them
        FxTestSupport.runOnFx(() -> {
            AdeObjectiveReview narrow = new AdeObjectiveReview(sessions.objectives());
            Scene scene = new Scene(new VBox(narrow), 420, 600);
            scene.getStylesheets().addAll(fx.ade().stage().getScene().getStylesheets());
            narrow.getStyleClass().add("ade-objective");
            narrow.show(find(oid));
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            Label title = (Label) narrow.lookup(".review-title");
            assertTrue(title.getWidth() >= 60, "the title has " + title.getWidth() + " px");
        });

        // keep the first: asked, then the other is cancelled and its worktree stays
        List<Confirm.Question> asked = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            Confirm.answerWith(q -> {
                asked.add(q);
                return true;
            });
            attempts.button("keep", oid).fire();
        });
        assertTrue(asked.getFirst().message().contains(tr("ade.attempt.name", 2)));
        awaitState(other, ObjectiveState.CANCELLED);
        assertEquals(Objective.Reasons.OTHER_KEPT, find(other).stateReason());
        assertEquals(ObjectiveState.REVIEW_READY, find(oid).state());
        assertTrue(Files.isDirectory(tree), "nothing is removed");
    }

    @Test
    void twoObjectivesInOneFolderLearnOfTheFilesBothChanged() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String a = startChat(sessions, "look around #echo");
        awaitTurn(sessions, a, "look around #echo");
        String first = makeObjective(sessions, a);
        turn(sessions, a, "one #steps[Add a retry=completed] #disk[src/Retry.java=v1|docs/notes.md=n]");
        Await.until(() -> find(first).review().turns().size() == 1, "the first one's turn kept");
        assertEquals(List.of(), radar(sessions));

        String b = startChat(sessions, "look too #echo");
        awaitTurn(sessions, b, "look too #echo");
        Await.until(() -> onFx(() -> sessions.objectiveCard() == null), "it has no objective yet");
        String second = makeObjective(sessions, b);
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeObjectives.ARTIFACTS));
        assertEquals(tr("ade.artifacts.none"), fxGet(() -> fx.ade().echoText()), "none yet: it says so");
        turn(sessions, b, "two #steps[Change it=completed] #disk[src/Retry.java=v2]");
        Await.until(() -> find(second).review().turns().size() == 1, "the second one's turn kept");
        Await.until(
                () -> radar(sessions).equals(List.of(tr("ade.radar.sameFolder", "Retry payments", "src/Retry.java"))),
                "the card names the file");
        turn(sessions, b, "and now #echo");
        assertTrue(heard(sessions, b).contains("in this same folder: src/Retry.java"), heard(sessions, b));
        turn(sessions, b, "and then #echo");
        assertFalse(heard(sessions, b).contains("in this same folder"), "told once");

        // Show goes to the other one, whose card says it too; and its artifacts and Explain
        FxTestSupport.runOnFx(() -> ((Button) sessions.objectiveCard()
                        .radarRows()
                        .getFirst()
                        .getChildren()
                        .getLast())
                .fire());
        Await.until(() -> onFx(() -> a.equals(sessions.shownId())), "the other one shows");
        assertEquals(1, radar(sessions).size());
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(AdeObjectives.ARTIFACTS));
        AdeArtifactExplorer artifacts = fxGet(() ->
                sessions.objectiveView(AdeObjectiveWorkspace.View.ACTIVITY).artifacts());
        Await.until(
                () -> onFx(() -> artifacts.lines().size() == 2), "its plan and the document, not the code: " + first);
        assertNotNull(fxGet(() -> artifacts.row(ArtifactIndex.Kind.PLAN)));
        FxTestSupport.runOnFx(
                () -> artifacts.filterButton(ArtifactIndex.Kind.DOCUMENT).fire());
        assertEquals(1, fxGet(() -> artifacts.lines().size()));
        FxTestSupport.runOnFx(() -> ((Hyperlink) artifacts.row(ArtifactIndex.Kind.DOCUMENT)).fire());
        Await.until(() -> onFx(() -> "files".equals(sessions.sidePanes().shown())), "the document opens");

        Files.writeString(project.resolve("#echo.txt"), "its name has the fake agent say what it was told\n");
        FxTestSupport.runOnFx(() -> sessions.objectives().explain(find(first), "src/Retry.java #echo", 1));
        Await.until(
                () -> heard(sessions, a).contains("asks you to explain it")
                        && heard(sessions, a).contains("Change no file"),
                "the lead is asked");

        FxTestSupport.runOnFx(() -> sessions.showMissionControl());
        String row = fxGet(() -> sessions.missionControl().detailOf(find(second)));
        assertTrue(row.contains(tr("ade.radar.count", 1)), "Mission Control says how many: " + row);
    }

    private void awaitState(String oid, ObjectiveState state) throws InterruptedException {
        Await.until(
                () -> find(oid).state() == state, state + ", not " + find(oid).state());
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
