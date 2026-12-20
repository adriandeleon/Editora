package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

import javafx.scene.control.Button;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.objective.Objective;
import com.editora.objective.ObjectiveStore;
import com.editora.objective.ObjectiveStores;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * C10 in a real window, with the fake agent: an objective's timeline in the History pane; two points compared in the
 * Diff pane; the files put back to one, with those there before kept and the lead told; another attempt from one.
 */
@Tag("fx")
class AdeObjectiveTimelineFxTest {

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

    private static AdeObjectiveTimeline timeline(AdeSessions sessions) throws Exception {
        FxTestSupport.runOnFx(() -> {
            if (!"activity".equals(sessions.sidePanes().shown())
                    && !AdeObjectiveWorkspace.View.ACTIVITY.pane.equals(
                            sessions.sidePanes().shown())) {
                sessions.objectiveCard()
                        .workspace()
                        .button(AdeObjectiveWorkspace.View.ACTIVITY)
                        .fire();
            }
        });
        return fxGet(() ->
                sessions.objectiveView(AdeObjectiveWorkspace.View.ACTIVITY).timeline());
    }

    private static List<String> points(AdeObjectiveTimeline t) {
        return fxGet(() -> t.pointRows().stream().map(Button::getText).toList());
    }

    /** Opens the point whose row names {@code name}. */
    private static void open(AdeObjectiveTimeline t, String name) throws Exception {
        Await.until(() -> points(t).stream().anyMatch(p -> p.contains(name + " ·")), name + " is listed");
        FxTestSupport.runOnFx(() -> {
            Button row = t.pointRows().stream()
                    .filter(b -> b.getText().contains(name + " ·"))
                    .findFirst()
                    .orElseThrow();
            if (row.getText().startsWith("▸")) {
                row.fire();
            }
        });
        assertNotNull(fxGet(() -> t.control("compare")), name + " is open");
    }

    private static void press(AdeObjectiveTimeline t, String control) throws Exception {
        FxTestSupport.runOnFx(() -> ((Button) t.control(control)).fire());
    }

    private static String why(AdeObjectiveTimeline t, String control) {
        return fxGet(() -> {
            Button b = (Button) t.control(control);
            return b.getStyleClass().contains("unavailable") ? b.getAccessibleText() : "";
        });
    }

    private String read(String name) {
        try {
            return Files.readString(project.resolve(name));
        } catch (java.io.IOException e) {
            return "";
        }
    }

    private static List<String> filesShown(AdeSessions sessions) {
        return fxGet(() -> ((AdeDiffPane) sessions.sidePanes().pane("diff"))
                .rows().stream()
                        .filter(AdeDiffPane.FileRow.class::isInstance)
                        .map(r -> ((AdeDiffPane.FileRow) r).file().getFileName().toString())
                        .sorted()
                        .toList());
    }

    @Test
    void aPointIsComparedPutBackAndForked() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "look around #echo");
        awaitTurn(sessions, id, "look around #echo");
        String oid = makeObjective(sessions, id);
        turn(sessions, id, "one #steps[Add a retry=completed|Write the docs=in_progress] #disk[src/Retry.java=v1]");
        Await.until(() -> find(oid).review().turns().size() == 1, "the first turn kept");
        turn(
                sessions,
                id,
                "two #steps[Add a retry=completed|Write the docs=completed] #disk[src/Retry.java=v2|docs.md=d]");
        Await.until(
                () -> find(oid).plan().step("s2").orElseThrow().checkpoint() != null
                        && find(oid).review().turns().size() == 2,
                "the second turn kept, its step's files too");

        AdeObjectiveTimeline t = timeline(sessions);
        String first = tr("ade.timeline.point.turn", 2); // the session's first turn was before the objective
        String second = tr("ade.timeline.point.turn", 3);
        Await.until(() -> points(t).size() == 3, "the start and both turns");
        assertTrue(points(t).get(0).contains(second), "newest first: " + points(t));
        assertTrue(
                points(t).get(2).contains(tr("ade.timeline.point.start")),
                points(t).toString());
        assertTrue(
                fxGet(t::stepLines).stream().anyMatch(s -> s.startsWith("s2 ")),
                "under its step: " + fxGet(t::stepLines));

        // compared with the files now, the developer's own file among them, then with the point after it
        Files.writeString(project.resolve("mine.txt"), "mine\n");
        open(t, first);
        press(t, "compare");
        Await.until(
                () -> filesShown(sessions).equals(List.of("Retry.java", "docs.md", "mine.txt")),
                "what changed since the first turn");
        FxTestSupport.runOnFx(() -> {
            AdeDiffPane diff = (AdeDiffPane) sessions.sidePanes().pane("diff");
            assertEquals(AdeDiffPane.Kind.COMPARE, diff.scope().kind());
            assertEquals(
                    tr("ade.timeline.diff", first, tr("ade.timeline.now")),
                    diff.scope().label());
        });
        AdeObjectiveTimeline again = timeline(sessions);
        open(again, first);
        FxTestSupport.runOnFx(() -> again.choices()
                .setValue(again.choices().getItems().stream()
                        .filter(c -> c.name().equals(second))
                        .findFirst()
                        .orElseThrow()));
        press(again, "compare");
        Await.until(
                () -> filesShown(sessions).equals(List.of("Retry.java", "docs.md")),
                "the second turn's files alone: not the one made by hand since");

        // put back: asked first, the files named
        List<Confirm.Question> asked = new ArrayList<>();
        java.util.concurrent.atomic.AtomicBoolean yes = new java.util.concurrent.atomic.AtomicBoolean();
        FxTestSupport.runOnFx(() -> Confirm.answerWith(q -> {
            asked.add(q);
            return yes.get();
        }));
        AdeObjectiveTimeline back = timeline(sessions);
        open(back, first);
        assertEquals("", why(back, "restore"));
        press(back, "restore");
        Await.until(() -> asked.size() == 1, "asked");
        String said = asked.getFirst().message();
        assertTrue(
                said.contains("docs.md") && said.contains("mine.txt") && said.contains("src/Retry.java"),
                "every file it changes, the developer's too: " + said);
        assertTrue(said.contains(tr("ade.timeline.restore.steps", "s2")), said);
        assertEquals("v2\n", read("src/Retry.java"), "No changes nothing");
        assertEquals(List.of(), find(oid).history().restores());

        yes.set(true);
        press(back, "restore");
        Await.until(() -> find(oid).history().restores().size() == 1, "put back");
        assertEquals("v1\n", read("src/Retry.java"));
        assertFalse(Files.exists(project.resolve("docs.md")));
        assertFalse(Files.exists(project.resolve("mine.txt")), "kept on the timeline, as the question says");
        assertEquals(
                com.editora.objective.PlanStep.Status.PENDING,
                find(oid).plan().step("s2").orElseThrow().status());
        assertEquals("", git(project, "diff", "--cached", "--name-only").strip(), "the index is left");

        // the lead hears of it, once
        turn(sessions, id, "go on #echo");
        String heard = fxGet(() -> sessions.chat(id).transcript().lastReply());
        assertTrue(heard.contains("your turn 2 left them") && heard.contains("s2"), heard);
        turn(sessions, id, "and on #echo");
        assertFalse(fxGet(() -> sessions.chat(id).transcript().lastReply()).contains("left them"), "told once");

        // and back again to what was there before
        String kept = tr("ade.timeline.point.kept", 1);
        AdeObjectiveTimeline forth = timeline(sessions);
        open(forth, kept);
        press(forth, "restore");
        Await.until(() -> find(oid).history().restores().size() == 2, "put back again");
        assertEquals("v2\n", read("src/Retry.java"));
        assertEquals("mine\n", read("mine.txt"));
        assertEquals(
                com.editora.objective.PlanStep.Status.DONE,
                find(oid).plan().step("s2").orElseThrow().status());

        // another attempt, from the first turn
        AdeObjectiveTimeline from = timeline(sessions);
        open(from, first);
        assertEquals("", why(from, "fork"));
        press(from, "fork");
        Await.until(
                () -> onFx(() ->
                        !id.equals(sessions.shownId()) && sessions.objectives().openFor(sessions.shownId()) != null),
                "the fork shows, leading an objective");
        String forkChat = fxGet(sessions::shownId);
        String forkId = fxGet(() -> sessions.objectives().openFor(forkChat).id());
        Await.until(() -> store().find(forkId).isPresent(), "stored");
        Objective fork = find(forkId);
        assertEquals(oid, fork.history().origin().objectiveId());
        assertEquals("Retry payments", fork.outcome());
        assertEquals(find(oid).base(), fork.base());
        assertEquals(
                com.editora.objective.PlanStep.Status.PENDING,
                fork.plan().step("s2").orElseThrow().status());
        Path tree =
                fxGet(() -> AdeChat.folderOf(sessions.catalog().find(forkChat).orElseThrow()));
        assertFalse(tree.equals(project), "in a worktree of its own");
        assertEquals("v1\n", Files.readString(tree.resolve("src/Retry.java")));
        assertFalse(Files.exists(tree.resolve("docs.md")));
        assertEquals("v2\n", read("src/Retry.java"), "the first attempt is left");
        Await.until(
                () -> quiet(() -> git(
                                project, "for-each-ref", "--format=%(refname)", "refs/editora/objectives/" + forkId))
                        .contains("base"),
                "its base is kept under its own name");
        turn(sessions, forkChat, "try it differently #echo");
        String brief = fxGet(() -> sessions.chat(forkChat).transcript().lastReply());
        assertTrue(brief.contains("another attempt"), brief);

        // the first one links to it
        FxTestSupport.runOnFx(() -> assertTrue(sessions.list().select(id)));
        AdeObjectiveTimeline linked = timeline(sessions);
        Await.until(
                () -> onFx(() -> linked.lookupAll(".ade-timeline-link").size() == 1), "the fork's link on the first");
        FxTestSupport.runOnFx(() -> ((javafx.scene.control.Hyperlink) linked.lookup(".ade-timeline-link")).fire());
        Await.until(() -> onFx(() -> forkChat.equals(sessions.shownId())), "opens it");

        // and nothing is put back under a session at work
        FxTestSupport.runOnFx(() -> {
            assertTrue(sessions.list().select(id));
            sessions.composer().setText("stay #hang");
            sessions.composer().submit();
        });
        Await.until(
                () -> onFx(() -> sessions.catalog().find(id).orElseThrow().status() == SessionRecord.Status.WORKING),
                "it works");
        AdeObjectiveTimeline busy = timeline(sessions);
        open(busy, first);
        Await.until(() -> why(busy, "restore").contains(tr("ade.timeline.why.busy")), "and says why not");
        int before = asked.size();
        press(busy, "restore");
        assertEquals(before, asked.size());
    }

    private static String quiet(Callable<String> get) {
        try {
            return get.call();
        } catch (Exception e) {
            return "";
        }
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
