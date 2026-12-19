package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.UnaryOperator;

import javafx.stage.Window;

import com.editora.agent.AcpJson;
import com.editora.build.BuildService;
import com.editora.command.KeymapManager;
import com.editora.config.Settings;
import com.editora.config.SharedConfig;
import com.editora.git.GitService;
import com.editora.objective.Criterion;
import com.editora.objective.Evidence;
import com.editora.objective.Objective;
import com.editora.objective.ObjectiveSpec;
import com.editora.objective.ObjectiveStores;
import com.editora.project.ProjectServices;
import com.editora.project.ProjectServicesRegistry;
import com.editora.project.TestRunTracker;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Evidence end to end (O4, docs/design/ade/objectives.md): a test run in an objective's folder, through the folder's
 * real test runs ({@link TestRunTracker}, its build faked, its report read as written), the real Git of a real
 * repository and the real store, links to the criterion and the files it ran at; an edit after it makes it stale; a
 * check the agent ran in its own shell is kept as reported and meets nothing.
 */
@Tag("fx")
class AdeObjectiveEvidenceFxTest {

    @TempDir
    Path dir;

    private Path repo;
    private SessionRecord record;
    private ObjectiveStores stores;
    private AdeObjectives objectives;
    private final Settings settings = new Settings();
    private volatile BuildService.@Nullable Listener build;
    private final AtomicInteger builds = new AtomicInteger();

    /** The build Run Check started, waiting for its end (C4). */
    private volatile BuildService.@Nullable Listener checking;

    /** The IDE windows' runs (C4). */
    private final com.editora.project.ObservedRuns ideRuns = new com.editora.project.ObservedRuns();

    /** A second session in the same folder, for the tests that have one. */
    private volatile @Nullable SessionRecord other;

    private final List<String> said = new CopyOnWriteArrayList<>();
    private AdeObjectives.Host host;

    private final ProjectServicesRegistry registry = new ProjectServicesRegistry(
            root -> new ProjectServices(
                    root,
                    GitService::new,
                    null,
                    null,
                    r -> new TestRunTracker(
                            r,
                            new TestRunTracker.Builds() {
                                @Override
                                public void run(Path d, List<String> argv, BuildService.Listener l) {
                                    build = l;
                                    builds.incrementAndGet();
                                    l.onStart(String.join(" ", argv));
                                }

                                @Override
                                public void stop() {}

                                @Override
                                public void shutdown() {}
                            },
                            () -> settings)),
            (delay, task) -> () -> {});

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @BeforeEach
    void setUp() throws Exception {
        repo = Files.createDirectories(dir.resolve("repo"));
        git(repo, "init", "-q");
        git(repo, "config", "user.email", "t@example.com");
        git(repo, "config", "user.name", "T");
        git(repo, "config", "commit.gpgsign", "false");
        Files.writeString(repo.resolve(".gitignore"), "target/\n");
        Files.writeString(repo.resolve("pom.xml"), "<project><modelVersion>4.0.0</modelVersion></project>\n");
        Files.createDirectories(repo.resolve("src"));
        Files.writeString(repo.resolve("src/Parser.java"), "class Parser {}\n");
        git(repo, "add", "-A");
        git(repo, "commit", "-q", "-m", "init");
        record = SessionRecord.create("claude", repo.toString(), "Speed up the parser", 1);
        stores = ObjectiveStores.of(new SharedConfig(dir.resolve("config"), false));
        host = new AdeObjectives.Host() {
            @Override
            public Optional<SessionRecord> record(String id) {
                SessionRecord second = other;
                return id.equals(record.id())
                        ? Optional.of(record)
                        : second != null && id.equals(second.id()) ? Optional.of(second) : Optional.empty();
            }

            @Override
            public @Nullable String shownId() {
                return record.id();
            }

            @Override
            public AdeWindow.Echo echo() {
                return new AdeWindow.Echo() {
                    @Override
                    public void say(@Nullable String text) {
                        if (text != null) {
                            said.add(text);
                        }
                    }

                    @Override
                    public void sayWithAction(String text, String action, Runnable run) {
                        said.add(text);
                    }
                };
            }

            @Override
            public @Nullable Window window() {
                return null;
            }

            @Override
            public void changed() {}

            @Override
            public UnaryOperator<String> redact() {
                return UnaryOperator.identity();
            }

            @Override
            public @Nullable KeymapManager keymap() {
                return null;
            }

            @Override
            public ProjectServicesRegistry.Lease lease(Path folder) {
                return registry.acquire(folder, "test");
            }

            @Override
            public com.editora.project.ObservedRuns runs() {
                return ideRuns;
            }

            @Override
            public AdeCheckRunner checks() {
                return new AdeCheckRunner(
                        AdeWorktrees.SYSTEM,
                        () -> new TestRunTracker.Builds() {
                            @Override
                            public void run(Path d, List<String> argv, BuildService.Listener l) {
                                checking = l;
                            }

                            @Override
                            public void stop() {}

                            @Override
                            public void shutdown() {}
                        },
                        () -> settings,
                        folder -> null,
                        new AdeDiagnosticsCheck());
            }
        };
        objectives = FxTestSupport.callOnFx(() -> AdeObjectives.of(stores, host));
        FxTestSupport.runOnFx(() -> {
            objectives.open();
            objectives.listed();
        });
        stores.run(s -> s.create(
                        null,
                        repo.toString(),
                        ObjectiveSpec.of("Speed up the parser", List.of("Tests pass", "Docs updated")),
                        record.id(),
                        10))
                .get(10, TimeUnit.SECONDS);
        Await.until(() -> onFx(() -> objectives.openFor(record.id()) != null), "the window lists the objective");
        String key = AdeEvidenceRecorder.key(repo);
        Await.until(() -> onFx(() -> objectives.followedFolders().contains(key)), "its folder's runs are heard");
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTestSupport.runOnFx(() -> objectives.dispose());
        registry.closeAll();
    }

    private static boolean onFx(java.util.concurrent.Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private Objective objective() throws Exception {
        return stores.run(s -> {})
                .thenCompose(v -> stores.open())
                .get(10, TimeUnit.SECONDS)
                .openFor(record.id())
                .orElseThrow();
    }

    private Criterion.Status status(String id) throws Exception {
        return objective().criterion(id).orElseThrow().status();
    }

    private void checkByTests(String criterion, String testClass) throws Exception {
        Objective o = objective();
        FxTestSupport.runOnFx(() -> objectives.setCheck(o, criterion, Criterion.Kind.TEST, testClass));
        Await.until(
                () -> call(() -> objective().criterion(criterion).orElseThrow().byEvidence()),
                criterion + " is checked by tests");
    }

    private static boolean call(java.util.concurrent.Callable<Boolean> check) {
        try {
            return check.call();
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    /** Runs every test of the folder through its real runs: the build writes a report and ends with {@code exit}. */
    private void runTests(int passed, int failed, int exit) throws Exception {
        int before = builds.get();
        ProjectServices services = registry.live(repo);
        assertTrue(services != null, "the recorder holds the folder's services");
        assertNull(services.tests().run(null, 0, false), "the run starts");
        Await.until(() -> builds.get() > before, "the build starts");
        Path reports = Files.createDirectories(repo.resolve("target/surefire-reports"));
        StringBuilder xml = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<testsuite name=\""
                + "com.example.ParserTest\" time=\"0.1\" tests=\"" + (passed + failed) + "\" errors=\"0\" skipped=\"0\""
                + " failures=\"" + failed + "\">\n");
        for (int i = 0; i < passed; i++) {
            xml.append("<testcase name=\"passes")
                    .append(i)
                    .append("\" classname=\"com.example.ParserTest\"")
                    .append(" time=\"0.01\"/>\n");
        }
        for (int i = 0; i < failed; i++) {
            xml.append("<testcase name=\"fails")
                    .append(i)
                    .append("\" classname=\"com.example.ParserTest\"")
                    .append(" time=\"0.01\"><failure message=\"boom\" type=\"java.lang.AssertionError\">boom")
                    .append("</failure></testcase>\n");
        }
        xml.append("</testsuite>\n");
        Path report = reports.resolve("TEST-com.example.ParserTest.xml");
        Files.writeString(report, xml);
        // A report written in the same second as the last one would look unchanged to the run's sweep.
        Files.setLastModifiedTime(
                report, java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis() + 2_000));
        BuildService.Listener l = build;
        assertTrue(l != null);
        l.onExit(exit);
    }

    private int evidenceCount() throws Exception {
        return objective().evidence().size();
    }

    @Test
    void anObservedRunMeetsATestCriterionAndAnEditAfterItMakesItStale() throws Exception {
        checkByTests("c1", "");
        assertEquals(Criterion.Status.UNVERIFIED, status("c1"));

        runTests(3, 0, 0);
        Await.until(() -> call(() -> status("c1") == Criterion.Status.MET), "the passing run meets it");
        Evidence e = objective().evidence().getFirst();
        assertEquals(Evidence.Source.OBSERVED, e.source());
        assertTrue(e.whole(), "every test of the folder ran");
        assertEquals(3, e.passed());
        assertEquals(List.of(new Evidence.ClassResult("com.example.ParserTest", 3, 0)), e.classes());
        assertEquals(AdeEvidenceRecorder.key(repo), e.folder());
        String tree = new AdeWorkspaceRevisions(AdeWorktrees.SYSTEM).read(repo).tree();
        assertEquals(tree, e.revision().tree(), "the files it ran at");
        assertEquals(git(repo, "rev-parse", "HEAD").strip(), e.revision().head());
        assertFalse(e.moved());
        assertEquals(1, objective().metCount(), "c2 is the developer's, still unticked");

        Files.writeString(repo.resolve("src/Parser.java"), "class Parser { int faster; }\n");
        String id = objective().id();
        FxTestSupport.runOnFx(() -> objectives.setExpanded(id, true)); // opening the card reads the files
        Await.until(() -> call(() -> status("c1") == Criterion.Status.STALE), "the edit makes the run stale");
        assertTrue(objective().evidence().getFirst().stale());

        runTests(2, 1, 1);
        Await.until(() -> call(() -> status("c1") == Criterion.Status.NOT_MET), "a failing run at the new files");
        assertEquals(2, evidenceCount());
    }

    @Test
    void acceptReadsTheFilesFirstSoAStaleRunAsksForTheOverride() throws Exception {
        checkByTests("c1", "ParserTest");
        Objective ticked = objective();
        FxTestSupport.runOnFx(() -> objectives.setCriterion(ticked, "c2", true));
        runTests(3, 0, 0);
        Await.until(() -> call(() -> objective().allMet()), "both met");

        List<Objective> asked = new CopyOnWriteArrayList<>();
        FxTestSupport.runOnFx(() -> objectives.confirmUnmet = o -> {
            asked.add(o);
            return false;
        });
        Files.writeString(repo.resolve("src/Parser.java"), "class Parser { int edited; }\n");
        Objective before = objective();
        FxTestSupport.runOnFx(() -> objectives.accept(before));
        Await.until(() -> !asked.isEmpty(), "Accept saw the run go stale, and asks");
        assertEquals(
                Criterion.Status.STALE,
                asked.getFirst().criterion("c1").orElseThrow().status());
        assertFalse(objective().state().terminal(), "declined: not accepted");
    }

    @Test
    void aRunThatStartedBeforeTheObjectiveFollowedItsFolderIsNoEvidence() throws Exception {
        FxTestSupport.runOnFx(() -> objectives.dispose());
        // Another window's objectives, made while this run goes: its start was not seen.
        ProjectServicesRegistry.Lease lease = registry.acquire(repo, "early");
        assertNull(lease.services().tests().run(null, 0, false));
        Await.until(() -> build != null, "the early run starts");
        setUpObjectivesAgain();
        checkByTests("c1", "");
        Files.createDirectories(repo.resolve("target/surefire-reports"));
        BuildService.Listener l = build;
        l.onExit(0);
        TestRunTracker early = lease.services().tests();
        Await.until(() -> !early.last().isRunning(), "the early run ends");
        lease.close();
        runTests(1, 0, 0);
        Await.until(() -> call(() -> status("c1") == Criterion.Status.MET), "the next run is evidence");
        // The folder's runs are looked at in order: the early run's end was looked at before this one's.
        assertEquals(1, evidenceCount(), "the early run is not, its start not seen");
        assertEquals(
                early.last().startedAtMillis(),
                objective().evidence().getFirst().startedAt());
    }

    private void setUpObjectivesAgain() throws Exception {
        objectives = FxTestSupport.callOnFx(() -> AdeObjectives.of(stores, host));
        FxTestSupport.runOnFx(() -> {
            objectives.open();
            objectives.listed();
        });
        String key = AdeEvidenceRecorder.key(repo);
        Await.until(() -> onFx(() -> objectives.followedFolders().contains(key)), "its folder's runs are heard");
    }

    @Test
    void aCheckTheAgentRanInItsShellIsReportedAndMeetsNothing() throws Exception {
        checkByTests("c1", "");
        String chat = record.id();
        AcpJson.ToolCall mvn = new AcpJson.ToolCall(
                "t1",
                "Run mvn test",
                "execute",
                "completed",
                List.of(),
                "Tests run: 12, Failures: 0, Errors: 0, Skipped: 0",
                "mvn test",
                List.of(),
                null,
                List.of());
        int[] held = {-1};
        FxTestSupport.runOnFx(() -> {
            objectives.turnBegan(chat, null); // as the lifecycle says it
            AcpJson.ToolCall running = new AcpJson.ToolCall(
                    "t2", "Run ls", "execute", "in_progress", List.of(), "", "ls", List.of(), null, List.of());
            objectives.heard(chat, new TranscriptEvent.ToolCall(running));
            objectives.heard(chat, new TranscriptEvent.ToolCall(mvn));
            held[0] = objectives.callsHeld(chat);
            objectives.heard(chat, new TranscriptEvent.AgentText("All tests pass.", 5));
            objectives.turnFinished(chat, null, null);
        });
        Await.until(() -> call(() -> evidenceCount() == 1), "the report is kept");
        assertEquals(1, held[0], "a finished call is read and let go; only the one in flight is held");
        Evidence e = objective().evidence().getFirst();
        assertEquals(Evidence.Source.REPORTED, e.source());
        assertEquals("mvn test", e.command());
        assertEquals(0, e.exitCode());
        assertEquals(chat, e.runId());
        assertEquals(Criterion.Status.UNVERIFIED, status("c1"), "a claim alone never meets a criterion");
        assertTrue(
                AdeObjectiveSection.evidenceText(e)
                        .contains(com.editora.i18n.Messages.tr("ade.objective.evidence.reported.passed", "mvn test")),
                "the Tests view says who saw it");
    }

    @Test
    void everyCriterionsMenuSitsAtTheRightEdgeOnItsFirstLine() throws Exception {
        checkByTests("c1", "");
        Objective o = objective();
        FxTestSupport.runOnFx(() -> objectives.setExpanded(o.id(), true));
        List<javafx.scene.control.MenuButton> menus = new ArrayList<>();
        List<javafx.scene.Node> marks = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            AdeObjectiveSection card = new AdeObjectiveSection(AdeObjectiveWorkspace.View.TESTS, objectives);
            javafx.scene.Scene scene = new javafx.scene.Scene(card, 700, 400);
            card.show(o); // in a scene: its pane is on screen, so it fills
            card.applyCss();
            card.layout();
            for (javafx.scene.Node n : card.lookupAll(".ade-objective-check")) {
                menus.add((javafx.scene.control.MenuButton) n);
            }
            for (javafx.scene.control.MenuButton m : menus) {
                marks.add(
                        ((javafx.scene.layout.HBox) m.getParent()).getChildren().getFirst());
            }
            assertTrue(scene.getRoot() == card);
        });
        assertEquals(2, menus.size(), "one menu per criterion");
        FxTestSupport.runOnFx(() -> {
            double right0 =
                    menus.get(0).localToScene(menus.get(0).getLayoutBounds()).getMaxX();
            double right1 =
                    menus.get(1).localToScene(menus.get(1).getLayoutBounds()).getMaxX();
            assertEquals(right0, right1, 0.5, "the menus of a test row and a ticked row line up at the right");
            for (int i = 0; i < 2; i++) {
                javafx.scene.Node mark = marks.get(i);
                javafx.scene.control.MenuButton menu = menus.get(i);
                assertEquals(
                        mark.getLayoutY() + mark.getBaselineOffset(),
                        menu.getLayoutY() + menu.getBaselineOffset(),
                        0.5,
                        "the menu's words sit on the criterion's first line");
            }
        });
    }

    private void checkBy(String criterion, Criterion.Kind kind, String check) throws Exception {
        Objective o = objective();
        FxTestSupport.runOnFx(() -> objectives.setCheck(o, criterion, kind, check));
        Await.until(
                () -> call(() -> objective().criterion(criterion).orElseThrow().kind() == kind), "its check is set");
    }

    /** C4: one method of a class is enough, and the run's end is kept to read, its colours taken out. */
    @Test
    void oneTestMethodMeetsItsCriterionAndTheRunsOutputIsKept() throws Exception {
        checkByTests("c1", "ParserTest#passes1");
        checkByTests("c2", "ParserTest#fails0");
        runTests(2, 1, 1);
        Await.until(() -> call(() -> evidenceCount() == 1), "the run is evidence");
        assertEquals(Criterion.Status.MET, status("c1"));
        assertEquals(Criterion.Status.NOT_MET, status("c2"));
        assertFalse(objective().evidence().getFirst().output(), "it printed nothing");
        assertEquals("a red b", AdeObjectives.shown("a \u001b[31mred\u001b[0m b\r", t -> t));
    }

    /** C4: a build the developer runs in an IDE window on the folder is evidence; one of a module is not. */
    @Test
    void aBuildInAnIdeWindowIsEvidence() throws Exception {
        checkBy("c1", Criterion.Kind.BUILD, "");
        com.editora.project.ObservedRuns.Tap module =
                ideRuns.begin(repo.resolve("src"), com.editora.build.BuildTool.MAVEN, List.of("package"));
        module.ended(0);
        com.editora.project.ObservedRuns.Tap tap =
                ideRuns.begin(repo, com.editora.build.BuildTool.MAVEN, List.of("package"));
        tap.line("[ERROR] Parser.java broke");
        tap.ended(1);
        Await.until(() -> call(() -> status("c1") == Criterion.Status.NOT_MET), "the failed build is seen");
        assertEquals(1, evidenceCount(), "a module's build says nothing of the folder");
        Evidence e = objective().evidence().getFirst();
        assertEquals("Maven package", e.command());
        assertEquals(
                new AdeWorkspaceRevisions(AdeWorktrees.SYSTEM).read(repo).tree(),
                e.revision().tree());
        List<String> read = new CopyOnWriteArrayList<>();
        Objective o = objective();
        FxTestSupport.runOnFx(() -> objectives.output(o, e, read::add));
        Await.until(() -> !read.isEmpty(), "its output is read");
        assertEquals("[ERROR] Parser.java broke", read.getFirst());

        com.editora.project.ObservedRuns.Tap stopped =
                ideRuns.begin(repo, com.editora.build.BuildTool.MAVEN, List.of("package"));
        stopped.dropped();
        ideRuns.begin(repo, com.editora.build.BuildTool.MAVEN, List.of("package"))
                .ended(0);
        Await.until(() -> call(() -> status("c1") == Criterion.Status.MET), "the next build meets it");
        assertEquals(2, evidenceCount(), "a stopped one is none");
    }

    /**
     * C4: a file's age and which problems are new are measured from the objective that asked, so they say nothing of
     * another one in the same folder; a build there is evidence for both.
     */
    @Test
    void aFilesEvidenceStaysWithTheObjectiveThatAskedWhileABuildIsForAllInTheFolder() throws Exception {
        SessionRecord second = SessionRecord.create("claude", repo.toString(), "Package it", 1);
        other = second;
        stores.run(s -> s.create(
                        null,
                        repo.toString(),
                        ObjectiveSpec.of("Package it", List.of("The jar is there")),
                        second.id(),
                        System.currentTimeMillis() + 600_000))
                .get(10, TimeUnit.SECONDS);
        Await.until(() -> onFx(() -> objectives.openFor(second.id()) != null), "the second objective is listed");
        checkBy("c1", Criterion.Kind.ARTIFACT, "target/app.jar");
        Files.createDirectories(repo.resolve("target"));
        Files.writeString(repo.resolve("target/app.jar"), "jar");
        Objective asking = objective();
        FxTestSupport.runOnFx(() -> objectives.runCheck(asking, "c1"));
        Await.until(() -> call(() -> status("c1") == Criterion.Status.MET), "the file meets it");
        Await.until(() -> onFx(() -> !objectives.checkRunning(asking, "c1")), "it is over");
        assertEquals(List.of(), evidenceOf(second), "nothing of it for the other");

        ideRuns.begin(repo, com.editora.build.BuildTool.MAVEN, List.of("package"))
                .ended(0);
        Await.until(() -> call(() -> evidenceCount() == 2), "the build is evidence here");
        Await.until(() -> call(() -> evidenceOf(second).size() == 1), "and for the other");
    }

    private List<Evidence> evidenceOf(SessionRecord session) throws Exception {
        return stores.run(s -> {})
                .thenCompose(v -> stores.open())
                .get(10, TimeUnit.SECONDS)
                .openFor(session.id())
                .orElseThrow()
                .evidence();
    }

    /** C4: Run Check in the Tests view: its button becomes Stop while it runs, and its result fills the row. */
    @Test
    void runCheckRunsTheCriterionsBuildAndShowsItsOutput() throws Exception {
        checkBy("c1", Criterion.Kind.BUILD, "package");
        AdeObjectiveSection[] card = new AdeObjectiveSection[1];
        Objective o = objective();
        FxTestSupport.runOnFx(() -> {
            card[0] = new AdeObjectiveSection(AdeObjectiveWorkspace.View.TESTS, objectives);
            new javafx.scene.Scene(card[0], 700, 500);
            card[0].show(o);
            button(card[0], ".ade-objective-check-run").fire();
        });
        Await.until(() -> checking != null, "the build starts");
        String run = com.editora.i18n.Messages.tr("ade.objective.check.run");
        FxTestSupport.runOnFx(() -> {
            card[0].show(o);
            assertTrue(objectives.checkRunning(o, "c1"));
            assertEquals(
                    com.editora.i18n.Messages.tr("ade.objective.check.stop"),
                    button(card[0], ".ade-objective-check-run").getText());
        });
        BuildService.Listener l = checking;
        for (int i = 0; i < 60; i++) {
            l.onOutput("[INFO] line " + i, false);
        }
        l.onOutput("BUILD FAILURE: Parser.java", false);
        l.onExit(1);
        Await.until(() -> call(() -> status("c1") == Criterion.Status.NOT_MET), "the failed build is evidence");
        Await.until(() -> onFx(() -> !objectives.checkRunning(o, "c1")), "it is over");
        Objective after = objective();
        FxTestSupport.runOnFx(() -> {
            card[0].show(after);
            assertEquals(run, button(card[0], ".ade-objective-check-run").getText());
            button(card[0], ".ade-objective-output-toggle").fire();
        });
        Await.until(
                () -> onFx(() -> ((javafx.scene.control.TextArea) card[0].lookup(".ade-objective-output"))
                        .getText()
                        .endsWith("BUILD FAILURE: Parser.java")),
                "its output unfolds");
        FxTestSupport.runOnFx(() -> {
            card[0].applyCss();
            card[0].layout();
            javafx.scene.control.ScrollPane pane = (javafx.scene.control.ScrollPane)
                    card[0].lookup(".ade-objective-output").lookup(".scroll-pane");
            assertTrue(
                    pane.getVvalue() > 0.95 * pane.getVmax(),
                    "at its end, where a failed build says why: " + pane.getVvalue());
        });
    }

    /** C4: a long path in the menu took the room of the criterion's own words; its tooltip says it whole. */
    @Test
    void aLongNameIsShortOnTheCriterionsMenu() throws Exception {
        checkBy("c1", Criterion.Kind.ARTIFACT, "target/classes/com/example/Parser.class");
        checkBy("c2", Criterion.Kind.TEST, "com.example.payments.RetryPolicyTest#shouldLimitRetries");
        Objective o = objective();
        FxTestSupport.runOnFx(() -> {
            AdeObjectiveSection section = new AdeObjectiveSection(AdeObjectiveWorkspace.View.TESTS, objectives);
            new javafx.scene.Scene(section, 480, 500);
            section.show(o);
            section.applyCss();
            section.layout();
            List<javafx.scene.control.MenuButton> menus = section.lookupAll(".ade-objective-check").stream()
                    .map(javafx.scene.control.MenuButton.class::cast)
                    .toList();
            assertEquals(
                    com.editora.i18n.Messages.tr("ade.objective.check.byFile", "Parser.class"),
                    menus.get(0).getText());
            assertTrue(
                    com.editora.editor.ControlNames.tipText(menus.get(0))
                            .contains("target/classes/com/example/Parser.class"),
                    com.editora.editor.ControlNames.tipText(menus.get(0)));
            assertTrue(
                    menus.get(1).getText().endsWith("shouldLimitRetries"),
                    menus.get(1).getText());
            assertTrue(menus.get(1).getText().length() < 40, menus.get(1).getText());
        });
    }

    private static javafx.scene.control.Button button(javafx.scene.Parent in, String style) {
        in.applyCss();
        in.layout();
        javafx.scene.Node found = in.lookup(style);
        assertTrue(found != null, style + " is shown");
        return (javafx.scene.control.Button) found;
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
