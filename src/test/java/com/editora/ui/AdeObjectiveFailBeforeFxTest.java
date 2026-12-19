package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.build.BuildService;
import com.editora.config.Settings;
import com.editora.objective.Criterion;
import com.editora.objective.Evidence;
import com.editora.objective.FailBefore;
import com.editora.objective.Objective;
import com.editora.objective.ObjectiveEvent;
import com.editora.objective.ObjectiveStore;
import com.editora.objective.ObjectiveStores;
import com.editora.project.TestRunTracker;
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
 * Fail-before end to end (O5, docs/design/ade/objectives.md), with the fake agent in a real Git repository: the turn
 * that carries an objective's first brief keeps the files before it as its base (uncommitted edits too), a later turn
 * never moves it, and Check it fails before on the card runs the criterion's test class on that base and shows why it
 * failed there.
 */
@Tag("fx")
class AdeObjectiveFailBeforeFxTest {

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
        write("pom.xml", "<project/>\n");
        write("src/main/java/demo/Parser.java", "class Parser { /* committed */ }\n");
        write("src/test/java/demo/ParserTest.java", "class ParserTest { /* v1 */ }\n");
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

    private void write(String rel, String text) throws Exception {
        Path f = project.resolve(rel);
        Files.createDirectories(f.getParent());
        Files.writeString(f, text);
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

    private static void submit(AdeSessions sessions, String text) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.composer().setText(text);
            sessions.composer().submit();
        });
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

    private String make(AdeSessions sessions, String id) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions.objectives().ask = (draft, making) ->
                    Optional.of(new AdeObjectives.Draft("Make the parser accept signs", List.of("ParserTest passes")));
            fx.ade().registry().run(AdeObjectives.MAKE);
        });
        Await.until(() -> onFx(() -> sessions.objectiveCard() != null), "the card shows");
        return FxTestSupport.callOnFx(() -> sessions.objectives().openFor(id).id());
    }

    /** The tree of the project's files as they are now, through an index of the test's own. */
    private String filesNow() throws Exception {
        Path index = dir.resolve("probe.index");
        Files.copy(project.resolve(".git/index"), index, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        ProcessBuilder add = new ProcessBuilder("git", "add", "-A").directory(project.toFile());
        add.environment().put("GIT_INDEX_FILE", index.toString());
        assertEquals(0, add.start().waitFor());
        ProcessBuilder tree = new ProcessBuilder("git", "write-tree").directory(project.toFile());
        tree.environment().put("GIT_INDEX_FILE", index.toString());
        Process p = tree.start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
        assertEquals(0, p.waitFor());
        return out;
    }

    @Test
    void theFirstBriefsTurnKeepsTheBaseAndATestRunOnItShowsWhyItFailedThere() throws Exception {
        start();
        AdeSessions sessions = openAde();
        String id = startChat(sessions, "look around #echo");
        awaitTurn(sessions, id, "look around #echo");
        String oid = make(sessions, id);
        assertFalse(find(oid).base().known(), "no turn of it yet");

        // An edit not committed is part of "before": the base is the files as the agent finds them.
        write("src/main/java/demo/Parser.java", "class Parser { /* before the objective */ }\n");
        String expected = filesNow();
        submit(sessions, "go on #echo");
        awaitTurn(sessions, id, "go on #echo");
        Await.until(() -> find(oid).base().known(), "its first turn kept the base");
        assertEquals(expected, find(oid).base().tree(), "the files before the turn that carried the brief");
        assertEquals(
                expected,
                git(project, "rev-parse", AdeWorkspaceRevisions.baseRef(oid)).strip(),
                "kept under a ref of its own, so Git never collects it");
        assertTrue(store().events(oid).stream().anyMatch(e -> e.kind() == ObjectiveEvent.Kind.BASE));

        // The fix and its test; a later turn never moves the base.
        write("src/main/java/demo/Parser.java", "class Parser { /* fixed */ }\n");
        write("src/test/java/demo/ParserTest.java", "class ParserTest { /* v2: checks signs */ }\n");
        submit(sessions, "and more #echo");
        awaitTurn(sessions, id, "and more #echo");
        assertEquals(expected, find(oid).base().tree());

        AtomicReference<String> scratchSaw = new AtomicReference<>();
        TestRunTracker.Builds builds = new TestRunTracker.Builds() {
            @Override
            public void run(Path in, List<String> argv, BuildService.Listener l) {
                try {
                    scratchSaw.set(Files.readString(in.resolve("src/main/java/demo/Parser.java"))
                            + Files.readString(in.resolve("src/test/java/demo/ParserTest.java")));
                    Path reports = Files.createDirectories(in.resolve("target/surefire-reports"));
                    Files.writeString(
                            reports.resolve("TEST-demo.ParserTest.xml"),
                            "<testsuite name=\"demo.ParserTest\" tests=\"1\"><testcase name=\"signs\""
                                    + " classname=\"demo.ParserTest\"><failure type=\"org.opentest4j"
                                    + ".AssertionFailedError\" message=\"x\">x</failure></testcase></testsuite>");
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
                l.onExit(1);
            }

            @Override
            public void stop() {}

            @Override
            public void shutdown() {}
        };
        Objective o = find(oid);
        FxTestSupport.runOnFx(() -> {
            AdeObjectives objectives = sessions.objectives();
            objectives.failBeforeRunner =
                    new AdeFailBefore(AdeWorktrees.SYSTEM, () -> builds, Settings::new, dir.resolve("scratch"));
            objectives.setCheck(o, "c1", Criterion.Kind.TEST, "ParserTest");
            objectives.setExpanded(oid, true);
        });
        Await.until(
                () -> onFx(() -> runItem(sessions) != null && !runItem(sessions).isDisable()),
                "the card offers to check it fails before");
        FxTestSupport.runOnFx(() -> runItem(sessions).fire());
        Await.until(
                () -> find(oid).evidence().stream().anyMatch(e -> e.failBefore() != null),
                "the run on the base is recorded");
        assertEquals(
                "class Parser { /* before the objective */ }\nclass ParserTest { /* v2: checks signs */ }\n",
                scratchSaw.get(),
                "the code before the objective, with the test as it is now");
        Evidence e = find(oid).evidence().getLast();
        FailBefore fb = e.failBefore();
        assertNotNull(fb);
        assertEquals(FailBefore.Result.FAILS_ASSERTION, fb.result());
        assertEquals(
                Criterion.Status.UNVERIFIED,
                find(oid).criterion("c1").orElseThrow().status(),
                "it ran old code");
        String shown = AdeObjectiveSection.failBeforeText(fb);
        Await.until(
                () -> onFx(() -> tests(sessions).lookupAll(".ade-objective-fail-before").stream()
                        .anyMatch(n -> n instanceof javafx.scene.control.Label l
                                && l.getText().equals(shown))),
                "the Tests view shows why it failed before");
        String real = project.toRealPath().toString();
        assertEquals(
                "",
                git(project, "worktree", "list", "--porcelain")
                        .lines()
                        .filter(l -> l.startsWith("worktree ") && !l.endsWith(real))
                        .findFirst()
                        .orElse(""),
                "no scratch worktree is left");
    }

    /** The Run pane's objective part, the pane shown (C1: the criteria are the Tests view's). */
    private static AdeObjectiveSection tests(AdeSessions sessions) {
        return sessions.objectiveView(AdeObjectiveWorkspace.View.TESTS);
    }

    private static MenuItem runItem(AdeSessions sessions) {
        AdeObjectiveSection card = tests(sessions);
        if (card.getScene() == null) {
            return null;
        }
        for (javafx.scene.Node n : card.lookupAll(".ade-objective-check")) {
            for (MenuItem item : ((MenuButton) n).getItems()) {
                if (tr("ade.objective.failBefore.run").equals(item.getText())) {
                    return item;
                }
            }
        }
        return null;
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
