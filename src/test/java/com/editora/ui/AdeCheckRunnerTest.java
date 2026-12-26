package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import com.editora.build.BuildService;
import com.editora.build.BuildTool;
import com.editora.config.Settings;
import com.editora.mcp.McpBridge;
import com.editora.objective.Criterion;
import com.editora.objective.Evidence;
import com.editora.objective.WorkspaceRevision;
import com.editora.project.TestRunTracker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Run Check (C4), with real Git, a build that only answers and language servers that only report what they are told. */
class AdeCheckRunnerTest {

    @TempDir
    Path dir;

    private Path repo;
    private WorkspaceRevision base;
    private final AdeWorkspaceRevisions revisions = new AdeWorkspaceRevisions(AdeWorktrees.SYSTEM);
    private final List<List<String>> argvs = new ArrayList<>();
    private int exit;
    private Runnable whileBuilding = () -> {};
    private boolean notStarted;

    /** What the servers say per file name; a file with no entry has no server. */
    private final Map<String, List<McpBridge.Diagnostic>> reports = new HashMap<>();

    private final AtomicBoolean answered = new AtomicBoolean(true);
    private final AtomicBoolean closed = new AtomicBoolean();

    @BeforeEach
    void repo() throws Exception {
        repo = Files.createDirectories(dir.resolve("repo"));
        git("init", "-q");
        git("config", "user.email", "t@example.com");
        git("config", "user.name", "T");
        git("config", "commit.gpgsign", "false");
        write(".gitignore", "target/\n");
        write("pom.xml", "<project/>\n");
        write("src/Parser.java", "class Parser {\n  int a;\n  int b;\n}\n");
        write("src/Old.java", "class Old {}\n");
        git("add", "-A");
        git("commit", "-q", "-m", "init");
        base = revisions.read(repo);
    }

    private void write(String rel, String text) throws Exception {
        Path f = repo.resolve(rel);
        Files.createDirectories(f.getParent());
        Files.writeString(f, text);
    }

    private void git(String... args) throws Exception {
        List<String> command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(args));
        Process p = new ProcessBuilder(command)
                .directory(repo.toFile())
                .redirectErrorStream(true)
                .start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(0, p.waitFor(), out);
    }

    private AdeCheckRunner runner(long patience) {
        TestRunTracker.Builds builds = new TestRunTracker.Builds() {
            @Override
            public void run(Path in, List<String> argv, BuildService.Listener l) {
                argvs.add(argv);
                whileBuilding.run();
                if (notStarted) {
                    l.onError("Cannot run program \"mvn\"");
                    return;
                }
                l.onOutput("Parser.java:3: broken", true);
                l.onExit(exit);
            }

            @Override
            public void stop() {}

            @Override
            public void shutdown() {}
        };
        AdeDiagnosticsCheck.Files files = new AdeDiagnosticsCheck.Files() {
            @Override
            public AdeDiagnosticsCheck.Asked ask(Path file) {
                return reports.containsKey(String.valueOf(file.getFileName()))
                        ? new AdeDiagnosticsCheck.Asked(answered::get, () -> true)
                        : null;
            }

            @Override
            public List<McpBridge.Diagnostic> problems(Path file) {
                return reports.getOrDefault(String.valueOf(file.getFileName()), List.of());
            }

            @Override
            public void close() {
                closed.set(true);
            }
        };
        return new AdeCheckRunner(
                AdeWorktrees.SYSTEM,
                () -> builds,
                Settings::new,
                folder -> files,
                new AdeDiagnosticsCheck(patience, 20));
    }

    private AdeCheckRunner.Outcome run(Criterion.Kind kind, String check, long since) {
        Criterion c = new Criterion("c1", "holds", kind, check, Criterion.Status.UNVERIFIED, 0);
        return runner(60_000)
                .run(new AdeCheckRunner.Request(repo, c, base, since), revisions::read, new AdeCheckRunner.Going());
    }

    private static McpBridge.Diagnostic problem(int line, String severity) {
        return new McpBridge.Diagnostic(line, 5, severity, "it is wrong", "javac");
    }

    @Test
    void aBuildRunsTheFoldersToolAndKeepsItsExitCodeFilesAndOutput() {
        exit = 1;
        AdeCheckRunner.Outcome out = run(Criterion.Kind.BUILD, "", 0);
        assertNull(out.refused());
        assertEquals("test-compile", argvs.getFirst().getLast(), "the usual build");
        Evidence e = out.evidence();
        assertNotNull(e);
        assertEquals(Evidence.Kind.BUILD, e.kind());
        assertEquals("Maven test-compile", e.command());
        assertEquals(1, e.exitCode());
        assertEquals(base.tree(), e.revision().tree());
        assertFalse(e.moved());
        assertEquals("Parser.java:3: broken", out.output());
    }

    @Test
    void filesChangedWhileItRanAreSaid() {
        whileBuilding = () -> {
            try {
                write("src/Parser.java", "class Parser {}\n");
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        };
        assertTrue(run(Criterion.Kind.ANALYSIS, "spotbugs:check", 0).evidence().moved());
    }

    @Test
    void whatCannotTellIsRefused() throws Exception {
        assertEquals("noVerdict", run(Criterion.Kind.BUILD, "package -fn", 0).refused());
        assertEquals(List.of(), argvs, "nothing ran");
        assertEquals("noChange", run(Criterion.Kind.DIAGNOSTICS, "new", 0).refused());
        write("notes.xyz", "words\n");
        assertEquals("noServer", run(Criterion.Kind.DIAGNOSTICS, "new", 0).refused(), "nobody checked anything");
        assertEquals("outside", run(Criterion.Kind.ARTIFACT, "../secret", 0).refused());
        Files.delete(repo.resolve("pom.xml"));
        assertEquals("noTool", run(Criterion.Kind.BUILD, "", 0).refused());
    }

    /** Nothing ran, so nothing is known: not a build that failed. */
    @Test
    void aToolThatDoesNotStartIsNoFailedBuild() {
        notStarted = true;
        AdeCheckRunner.Outcome out = run(Criterion.Kind.BUILD, "", 0);
        assertEquals("noTool", out.refused());
        assertNull(out.evidence());
    }

    @Test
    void aStoppedCheckGivesNoEvidence() {
        AdeCheckRunner.Going going = new AdeCheckRunner.Going();
        whileBuilding = going::stop;
        Criterion c = new Criterion("c1", "holds", Criterion.Kind.BUILD, "", Criterion.Status.UNVERIFIED, 0);
        AdeCheckRunner.Outcome out =
                runner(60_000).run(new AdeCheckRunner.Request(repo, c, base, 0), revisions::read, going);
        assertEquals("stopped", out.refused());
        assertNull(out.evidence());
    }

    /** Only the change's own warnings are new; an error in a file it touched is, wherever it is. */
    @Test
    void newProblemsAreTheChangesOwn() throws Exception {
        write("src/Parser.java", "class Parser {\n  int a;\n  int changed;\n}\n");
        write("src/New.java", "class New {}\n");
        reports.put("Parser.java", List.of(problem(2, "WARNING"), problem(3, "WARNING"), problem(1, "HINT")));
        reports.put("New.java", List.of(problem(1, "WARNING")));
        reports.put("Old.java", List.of(problem(1, "ERROR")));
        AdeCheckRunner.Outcome out = run(Criterion.Kind.DIAGNOSTICS, Criterion.NEW_ISSUES, 0);
        Evidence e = out.evidence();
        assertNotNull(e, out.refused());
        assertEquals(new Evidence.Issues(0, 3, 2), e.issues(), "line 2 was there before; Old.java is not touched");
        assertEquals(2, e.passed(), "files checked");
        assertTrue(out.output().contains("src/Parser.java:3:5 warning: it is wrong"), out.output());
        assertTrue(closed.get(), "the servers are let go");

        reports.put("Parser.java", List.of(problem(1, "ERROR")));
        assertEquals(
                new Evidence.Issues(1, 1, 2),
                run(Criterion.Kind.DIAGNOSTICS, "", 0).evidence().issues());
    }

    @Test
    void aServerThatDoesNotAnswerInTimeMakesTheCheckFail() throws Exception {
        write("src/Parser.java", "class Parser {}\n");
        reports.put("Parser.java", List.of());
        answered.set(false);
        Criterion c = new Criterion("c1", "q", Criterion.Kind.DIAGNOSTICS, "new", Criterion.Status.UNVERIFIED, 0);
        AdeCheckRunner.Outcome out = runner(50)
                .run(new AdeCheckRunner.Request(repo, c, base, 0), revisions::read, new AdeCheckRunner.Going());
        assertEquals(1, out.evidence().exitCode());
        assertEquals(0, out.evidence().passed());
        assertTrue(out.output().contains("src/Parser.java"), out.output());
    }

    @Test
    void changedLinesAreReadPerFileWhateverTheirText() throws Exception {
        write("src/Parser.java", "class Parser {\n  int a;\n  int b;\n}\ndiff --git a/x b/x\n@@ -1 +1 @@\n");
        write("a name.java", "one\ntwo\n");
        Files.delete(repo.resolve("src/Old.java"));
        Map<String, AdeDiagnosticsCheck.Lines> changed = AdeDiagnosticsCheck.changed(
                AdeWorktrees.SYSTEM, repo, base.tree(), revisions.read(repo).tree());
        assertEquals(List.of("a name.java", "src/Parser.java"), List.copyOf(changed.keySet()), "not the deleted one");
        assertTrue(changed.get("a name.java").touches(2, 2));
        AdeDiagnosticsCheck.Lines parser = changed.get("src/Parser.java");
        assertTrue(parser.touches(5, 5) && parser.touches(6, 6) && parser.touches(1, 5));
        assertFalse(parser.touches(1, 4));
    }

    @Test
    void aFolderBelowTheRepositorysTopIsComparedWithItsOwnPartOfTheBase() throws Exception {
        write("src/Parser.java", "class Parser {}\n");
        Path src = repo.resolve("src");
        Map<String, AdeDiagnosticsCheck.Lines> changed = AdeDiagnosticsCheck.changed(
                AdeWorktrees.SYSTEM, src, base.tree(), revisions.read(src).tree());
        assertEquals(List.of("Parser.java"), List.copyOf(changed.keySet()));
    }

    @Test
    void aFileMustBeThereAndOfTheObjectivesOwnTime() throws Exception {
        long began = System.currentTimeMillis();
        assertEquals(
                Evidence.MISSING,
                run(Criterion.Kind.ARTIFACT, "target/a.jar", began).evidence().exitCode());
        write("target/a.jar", "abc");
        Files.setLastModifiedTime(repo.resolve("target/a.jar"), FileTime.fromMillis(began - 60_000));
        assertEquals(
                Evidence.OLDER,
                run(Criterion.Kind.ARTIFACT, "target/a.jar", began).evidence().exitCode());
        Files.setLastModifiedTime(repo.resolve("target/a.jar"), FileTime.fromMillis(began + 1_000));
        AdeCheckRunner.Outcome out = run(Criterion.Kind.ARTIFACT, "target/a.jar", began);
        assertEquals(0, out.evidence().exitCode());
        assertEquals("target/a.jar", out.evidence().command());
        assertTrue(
                out.output().contains("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"),
                out.output());
    }

    @Test
    void npmRunsWhatItsScriptsName() throws Exception {
        write("package.json", "{\"scripts\": {\"lint\": \"eslint .\"}}");
        assertEquals(BuildTool.NPM, AdeCheckRunner.toolFor(repo, new Settings(), "lint"));
        assertEquals(BuildTool.MAVEN, AdeCheckRunner.toolFor(repo, new Settings(), "package"));
        assertEquals(BuildTool.MAVEN, AdeCheckRunner.toolFor(repo, new Settings(), ""));
    }
}
