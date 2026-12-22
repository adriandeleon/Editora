package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.stream.Stream;

import com.editora.build.BuildService;
import com.editora.config.Settings;
import com.editora.objective.Evidence;
import com.editora.objective.FailBefore;
import com.editora.objective.WorkspaceRevision;
import com.editora.project.TestRunTracker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A test run on an objective's base (O5), with real Git and a build that only looks: the scratch worktree holds the
 * base's code and the test's file as it is now, the folder is never touched, and the scratch goes whatever happens.
 */
class AdeFailBeforeTest {

    @TempDir
    Path dir;

    private Path repo;
    private Path scratch;
    private WorkspaceRevision base;
    private final List<Path> ranIn = new ArrayList<>();
    private final List<List<String>> argvs = new ArrayList<>();

    private static final String PARSER_BEFORE = "class Parser { int parse() { return 1; } }\n";
    private static final String PARSER_AFTER = "class Parser { int parse() { return 2; } }\n";
    private static final String TEST_BEFORE = "class ParserTest { /* v1 */ }\n";
    private static final String TEST_AFTER = "class ParserTest { /* v2: asserts 2 */ }\n";
    private static final String OTHER_BEFORE = "class OtherTest { /* v1 */ }\n";
    private static final String OTHER_AFTER = "class OtherTest { Parser p = new Parser(\"needs the change\"); }\n";

    @BeforeEach
    void repo() throws Exception {
        repo = Files.createDirectories(dir.resolve("repo"));
        scratch = dir.resolve("scratch");
        git(repo, "init", "-q");
        git(repo, "config", "core.autocrlf", "false"); // Git for Windows' default would check out CRLF
        git(repo, "config", "user.email", "t@example.com");
        git(repo, "config", "user.name", "T");
        git(repo, "config", "commit.gpgsign", "false");
        write(repo, ".gitignore", "target/\n");
        write(repo, "pom.xml", "<project/>\n");
        write(repo, "src/main/java/demo/Parser.java", PARSER_BEFORE);
        write(repo, "src/test/java/demo/ParserTest.java", TEST_BEFORE);
        write(repo, "src/test/java/demo/OtherTest.java", OTHER_BEFORE);
        git(repo, "add", "-A");
        git(repo, "commit", "-q", "-m", "init");
        base = new WorkspaceRevision(
                git(repo, "rev-parse", "HEAD").strip(), git(repo, "write-tree").strip());
        // The change: the fix, its test, and another test that needs the fix to compile.
        write(repo, "src/main/java/demo/Parser.java", PARSER_AFTER);
        write(repo, "src/test/java/demo/ParserTest.java", TEST_AFTER);
        write(repo, "src/test/java/demo/OtherTest.java", OTHER_AFTER);
    }

    private static void write(Path root, String rel, String text) throws Exception {
        Path f = root.resolve(rel);
        Files.createDirectories(f.getParent());
        Files.writeString(f, text);
    }

    /** A build that checks the scratch tree, then does {@code then} in it and ends with {@code exit}. */
    private AdeFailBefore runner(String project, Consumer<Path> then, List<String> output, int exit) {
        TestRunTracker.Builds builds = new TestRunTracker.Builds() {
            @Override
            public void run(Path in, List<String> argv, BuildService.Listener l) {
                ranIn.add(in);
                argvs.add(argv);
                then.accept(in);
                output.forEach(line -> l.onOutput(line, false));
                l.onExit(exit);
            }

            @Override
            public void stop() {}

            @Override
            public void shutdown() {}
        };
        return new AdeFailBefore(AdeWorktrees.SYSTEM, () -> builds, Settings::new, scratch);
    }

    private static void report(Path in, String type) {
        try {
            Path reports = Files.createDirectories(in.resolve("target/surefire-reports"));
            String body = type == null
                    ? "<testcase name=\"parses\" classname=\"demo.ParserTest\" time=\"0.01\"/>"
                    : "<testcase name=\"parses\" classname=\"demo.ParserTest\" time=\"0.01\"><"
                            + (type.endsWith("Error") && !type.contains("Assertion") ? "error" : "failure")
                            + " message=\"boom\" type=\"" + type + "\">boom</"
                            + (type.endsWith("Error") && !type.contains("Assertion") ? "error" : "failure")
                            + "></testcase>";
            Files.writeString(
                    reports.resolve("TEST-demo.ParserTest.xml"),
                    "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<testsuite name=\"demo.ParserTest\" tests=\"1\">"
                            + body + "</testsuite>\n");
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private String folderState() throws Exception {
        return git(repo, "status", "--porcelain") + "|" + git(repo, "worktree", "list", "--porcelain") + "|"
                + git(repo, "stash", "list");
    }

    private void assertCleanedUp(String before) throws Exception {
        assertEquals(before, folderState(), "the folder, its index, worktrees and stash as they were");
        try (Stream<Path> left = Files.exists(scratch) ? Files.list(scratch) : Stream.empty()) {
            assertEquals(List.of(), left.toList(), "no scratch worktree is left");
        }
    }

    /**
     * Before: Git names its top folder by the real path, so a folder reached through a link (any temporary folder on
     * macOS) was made relative to it by climbing out of the scratch: the test ran in the folder itself, on the changed
     * code. Now it runs in the scratch, on the base's.
     */
    @Test
    void aFolderReachedThroughALinkRunsOnTheBasesCodeInTheScratch() throws Exception {
        Path link = dir.resolve("link");
        try {
            Files.createSymbolicLink(link, repo);
        } catch (java.io.IOException | UnsupportedOperationException e) {
            org.junit.jupiter.api.Assumptions.assumeTrue(false, "no symbolic links here: " + e);
        }
        String before = folderState();
        AtomicReference<String> seen = new AtomicReference<>();
        AdeFailBefore runner = runner(
                "",
                in -> {
                    try {
                        seen.set(Files.readString(in.resolve("src/main/java/demo/Parser.java")));
                    } catch (Exception e) {
                        throw new AssertionError(e);
                    }
                    report(in, "org.opentest4j.AssertionFailedError");
                },
                List.of("[INFO] Tests run: 1, Failures: 1"),
                1);
        AdeFailBefore.Outcome out = runner.run(new AdeFailBefore.Request(link, "ParserTest", base));
        assertNull(out.refused());
        assertEquals(PARSER_BEFORE, seen.get(), "the base's code");
        assertEquals(PARSER_AFTER, Files.readString(repo.resolve("src/main/java/demo/Parser.java")), "untouched");
        assertFalse(ranIn.getFirst().toAbsolutePath().normalize().startsWith(link), "not in the folder: " + ranIn);
        assertCleanedUp(before);
    }

    @Test
    void theTestRunsOnTheBasesCodeWithItsOwnFileAsItIsNowAndAnAssertionFailureShowsTheChange() throws Exception {
        String before = folderState();
        AtomicReference<String> seen = new AtomicReference<>();
        AdeFailBefore runner = runner(
                "",
                in -> {
                    try {
                        seen.set(Files.readString(in.resolve("src/main/java/demo/Parser.java"))
                                + Files.readString(in.resolve("src/test/java/demo/ParserTest.java"))
                                + Files.readString(in.resolve("src/test/java/demo/OtherTest.java")));
                    } catch (Exception e) {
                        throw new AssertionError(e);
                    }
                    report(in, "org.opentest4j.AssertionFailedError");
                },
                List.of("[INFO] Tests run: 1, Failures: 1"),
                1);
        AdeFailBefore.Outcome out = runner.run(new AdeFailBefore.Request(repo, "ParserTest", base));
        assertNull(out.refused());
        assertEquals(
                PARSER_BEFORE + TEST_AFTER + OTHER_BEFORE,
                seen.get(),
                "the old code, the test as it is now, the other tests as the base had them");
        assertTrue(argvs.getFirst().contains("-Dtest=ParserTest"), argvs.toString());
        Evidence e = nn(out.evidence());
        FailBefore fb = nn(e.failBefore());
        assertEquals(FailBefore.Result.FAILS_ASSERTION, fb.result());
        assertEquals("AssertionFailedError", fb.reason());
        assertEquals(base.shortTree(), fb.base());
        assertEquals("ParserTest", fb.test());
        assertEquals(Evidence.Source.OBSERVED, e.source());
        assertFalse(e.testRun());
        assertEquals(List.of(new Evidence.ClassResult("demo.ParserTest", 0, 1)), e.classes());
        assertEquals(
                new AdeWorkspaceRevisions(AdeWorktrees.SYSTEM).read(repo).tree(),
                e.revision().tree());
        assertFalse(ranIn.getFirst().startsWith(repo), "it ran elsewhere: " + ranIn);
        assertCleanedUp(before);
    }

    @Test
    void theBaseRunsNotTheCommitCheckedOutWhenTheFixIsCommittedSince() throws Exception {
        git(repo, "add", "-A");
        git(repo, "commit", "-q", "-m", "the fix");
        String before = folderState();
        AtomicReference<String> seen = new AtomicReference<>();
        AdeFailBefore.Outcome out = runner(
                        "",
                        in -> {
                            try {
                                seen.set(Files.readString(in.resolve("src/main/java/demo/Parser.java")));
                            } catch (Exception e) {
                                throw new AssertionError(e);
                            }
                            report(in, "java.lang.AssertionError");
                        },
                        List.of(),
                        1)
                .run(new AdeFailBefore.Request(repo, "ParserTest", base));
        assertEquals(PARSER_BEFORE, seen.get(), "the base's code, though HEAD has the fix");
        assertEquals(
                FailBefore.Result.FAILS_ASSERTION,
                nn(nn(out.evidence()).failBefore()).result());
        assertCleanedUp(before);
    }

    @Test
    void aTestThatDoesNotCompileAgainstTheOldCodeIsToldApartFromAFailure() throws Exception {
        String before = folderState();
        AdeFailBefore.Outcome out = runner(
                        "",
                        in -> {},
                        List.of(
                                "[ERROR] COMPILATION ERROR : ",
                                "[ERROR] " + dir + "/x/src/test/java/demo/ParserTest.java:[1,30] cannot find symbol"),
                        1)
                .run(new AdeFailBefore.Request(repo, "demo.ParserTest", base));
        FailBefore fb = nn(nn(out.evidence()).failBefore());
        assertEquals(FailBefore.Result.DOES_NOT_COMPILE, fb.result());
        assertCleanedUp(before);
    }

    @Test
    void aProjectBelowTheRepositorysTopRunsInItsOwnFolderOfTheScratch() throws Exception {
        Path app = repo.resolve("app");
        write(app, "pom.xml", "<project/>\n");
        write(app, "src/main/java/demo/Lexer.java", "class Lexer { /* v1 */ }\n");
        write(app, "src/test/java/demo/LexerTest.java", "class LexerTest { /* v1 */ }\n");
        git(repo, "add", "-A");
        git(repo, "commit", "-q", "-m", "app");
        WorkspaceRevision appBase =
                new WorkspaceRevision("", git(repo, "write-tree").strip());
        write(app, "src/main/java/demo/Lexer.java", "class Lexer { /* fixed */ }\n");
        AtomicReference<String> seen = new AtomicReference<>();
        AdeFailBefore.Outcome out = runner(
                        "app",
                        in -> {
                            try {
                                seen.set(in.getFileName() + ":"
                                        + Files.readString(in.resolve("src/main/java/demo/Lexer.java")));
                            } catch (Exception e) {
                                throw new AssertionError(e);
                            }
                            report(in, null);
                        },
                        List.of(),
                        0)
                .run(new AdeFailBefore.Request(app, "LexerTest", appBase));
        assertEquals("app:class Lexer { /* v1 */ }\n", seen.get(), "the app's folder of the scratch, old code");
        assertEquals(
                FailBefore.Result.PASSES, nn(nn(out.evidence()).failBefore()).result());
    }

    @Test
    void whatCannotRunIsRefusedWithItsReasonAndNothingIsMade() throws Exception {
        String before = folderState();
        AdeFailBefore runner = runner("", in -> {}, List.of(), 0);
        assertEquals(
                "noBase",
                runner.run(new AdeFailBefore.Request(repo, "ParserTest", WorkspaceRevision.UNKNOWN))
                        .refused());
        assertEquals(
                "testNotFound",
                runner.run(new AdeFailBefore.Request(repo, "LexerTest", base)).refused());
        assertEquals(
                "testNotFound",
                runner.run(new AdeFailBefore.Request(repo, "other.ParserTest", base))
                        .refused(),
                "a qualified name in another package");
        assertEquals(
                "baseGone",
                runner.run(new AdeFailBefore.Request(repo, "ParserTest", new WorkspaceRevision("", "1".repeat(40))))
                        .refused());
        write(repo, "src/test/java/other/ParserTest.java", "class ParserTest {}\n");
        assertEquals(
                "testAmbiguous",
                runner.run(new AdeFailBefore.Request(repo, "ParserTest", base)).refused());
        assertNull(
                runner.run(new AdeFailBefore.Request(repo, "demo.ParserTest", base))
                        .refused(),
                "its package tells them apart");
        Files.delete(repo.resolve("src/test/java/other/ParserTest.java"));
        Path plain = Files.createDirectories(dir.resolve("plain"));
        assertEquals(
                "noTool",
                runner.run(new AdeFailBefore.Request(plain, "ParserTest", base)).refused());
        assertCleanedUp(before);
    }

    @Test
    void aBuildThatThrowsStillLeavesNoScratchBehind() throws Exception {
        String before = folderState();
        AdeFailBefore runner = runner(
                "",
                in -> {
                    throw new IllegalStateException("the build could not start");
                },
                List.of(),
                0);
        assertThrows(
                IllegalStateException.class, () -> runner.run(new AdeFailBefore.Request(repo, "ParserTest", base)));
        assertCleanedUp(before);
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

    private static <T> T nn(@org.jspecify.annotations.Nullable T value) {
        if (value == null) {
            throw new AssertionError("expected a value");
        }
        return value;
    }

    /** C4: a criterion checked by one method runs that method on the base, and says so. */
    @Test
    void oneMethodRunsOnTheBase() throws Exception {
        AdeFailBefore runner = runner("", in -> report(in, "org.opentest4j.AssertionFailedError"), List.of(), 1);
        AdeFailBefore.Outcome out = runner.run(new AdeFailBefore.Request(repo, "ParserTest#parses", base));
        assertNull(out.refused());
        assertTrue(argvs.getFirst().contains("-Dtest=ParserTest#parses"), argvs.toString());
        FailBefore fb = nn(nn(out.evidence()).failBefore());
        assertEquals("ParserTest#parses", fb.test());
        assertTrue(fb.ran("ParserTest#parses") && !fb.ran("ParserTest#other"));
    }
}
