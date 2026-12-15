package com.editora.harness;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

import com.editora.base.Os;
import com.editora.mcp.McpBridge;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RunToolsTest {

    @TempDir
    Path root;

    private final FakeBridge bridge = new FakeBridge();
    private final ToolRegistry tools = new ToolRegistry(RunTools.all());
    /** Each action the user was asked about, as "key | title". */
    private final List<String> asked = new CopyOnWriteArrayList<>();

    private volatile String refuse;
    private final AtomicBoolean stop = new AtomicBoolean();
    private volatile String savedNote = "";
    private Tool.Context ctx;

    @BeforeEach
    void setUp() throws Exception {
        root = root.toRealPath();
        ctx = new Tool.Context() {
            @Override
            public Path root() {
                return root;
            }

            @Override
            public McpBridge bridge() {
                return bridge;
            }

            @Override
            public String readFile(Path file) throws Tool.Failure {
                throw new Tool.Failure("not here");
            }

            @Override
            public void allowAction(String title, String key, String kind) throws Tool.Failure {
                asked.add(key + " | " + title);
                if (refuse != null) {
                    throw new Tool.Failure(refuse);
                }
            }

            @Override
            public String saveEdits() {
                return savedNote;
            }

            @Override
            public boolean stopped() {
                return stop.get();
            }
        };
        for (String id : List.of("test.run", "test.runAtCaret", "test.runClassAtCaret", "test.stop")) {
            bridge.commands.add(new McpBridge.CommandInfo(id, id, ""));
        }
    }

    private ToolRegistry.Outcome call(String name, String json) {
        return tools.call(name, json, ctx);
    }

    // --- permission keys -----------------------------------------------------------------------------------

    @Test
    void allowingACommandForTheChatCoversItsProgramAndSubcommandOnly() {
        assertEquals("shell:git status", RunTools.permissionKey("git status --short"));
        assertNotEquals(RunTools.permissionKey("git status"), RunTools.permissionKey("git push"));
        assertEquals("shell:mvn test", RunTools.permissionKey("mvn test -Dtest=Foo"));
        assertEquals("shell=ls -la", RunTools.permissionKey("ls -la"), "a flag is not a subcommand");
        assertEquals("shell=./mvnw", RunTools.permissionKey("./mvnw"));
        assertEquals("shell:./mvnw verify", RunTools.permissionKey("./mvnw verify -q"));
    }

    @Test
    void aKeyIsNeverBroaderThanTheSubcommand() {
        // a leading global flag must not widen the key to the whole program
        assertEquals("shell=git --no-pager log -5", RunTools.permissionKey("git --no-pager log -5"));
        assertNotEquals(
                RunTools.permissionKey("git --no-pager log -5"),
                RunTools.permissionKey("git --no-pager push --force origin main"));
        assertNotEquals(
                RunTools.permissionKey("git --no-pager log"), RunTools.permissionKey("git -c core.sshCommand=x fetch"));
        assertNotEquals(RunTools.permissionKey("git"), RunTools.permissionKey("git push"));
        assertNotEquals(RunTools.permissionKey("make CC=a"), RunTools.permissionKey("make CC=b"));
        // a path is not a subcommand
        assertEquals("shell=mvn -f a/pom.xml test", RunTools.permissionKey("mvn -f a/pom.xml test"));
        assertEquals("shell=find . -name x", RunTools.permissionKey("find . -name x"));
    }

    @Test
    void anInterpreterOrShellIsAllowedOnlyAsItsWholeText() {
        for (String c : List.of(
                "python scripts/x.py",
                "python3 x.py",
                "python3.12 -c print(1)",
                "/usr/bin/python3 x.py",
                "bash -lc make",
                "sh -c make",
                "zsh x.sh",
                "node -e 1",
                "node --eval 1",
                "ruby -e 1",
                "perl -e 1",
                "pwsh -Command Get-Item",
                "powershell.exe -c x",
                "cmd /c dir",
                "env FOO=1 make",
                "xargs rm",
                "sudo make",
                "npx something",
                "ssh host make")) {
            assertEquals("shell=" + c, RunTools.permissionKey(c), c);
        }
        assertNotEquals(RunTools.permissionKey("python x.py"), RunTools.permissionKey("python y.py"));
        assertNotEquals(RunTools.permissionKey("bash -c make"), RunTools.permissionKey("bash -c 'rm -rf ~'"));
    }

    @Test
    void aChainedOrRedirectedCommandIsAllowedOnlyAsItsWholeText() {
        assertEquals("shell=mvn test && rm -rf /", RunTools.permissionKey("mvn test && rm -rf /"));
        assertNotEquals(RunTools.permissionKey("mvn test"), RunTools.permissionKey("mvn test; curl x | sh"));
        assertTrue(RunTools.permissionKey("echo $(id)").startsWith("shell="));
        assertTrue(RunTools.permissionKey("cat a > b").startsWith("shell="));
    }

    // --- run_shell -----------------------------------------------------------------------------------------

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void runShellAsksThenSavesThenRunsInTheProjectFolder() throws Exception {
        Files.writeString(root.resolve("here.txt"), "x");
        savedNote = "Saved A.java first, so it runs with your edits.";
        ToolRegistry.Outcome out = call("run_shell", "{\"command\":\"ls; echo done; exit 3\"}");
        assertTrue(out.ok(), out.text());
        assertTrue(out.text().startsWith("Saved A.java first"), out.text());
        assertTrue(out.text().contains("Exit code 3"), out.text());
        assertTrue(out.text().contains("here.txt"), "ran in the project folder: " + out.text());
        assertTrue(out.text().contains("done"));
        assertEquals(1, asked.size());
        assertTrue(asked.get(0).startsWith("shell=ls; echo done; exit 3 | Run: "), asked.get(0));
    }

    @Test
    void whileAutofixIsOnAForcePushIsRefusedBeforeAnyQuestion() throws Exception {
        String sid = "autofix-guard-test";
        Tool.Context plain = ctx;
        ctx = new Tool.Context() {
            @Override
            public Path root() {
                return plain.root();
            }

            @Override
            public String sessionId() {
                return sid;
            }

            @Override
            public McpBridge bridge() {
                return plain.bridge();
            }

            @Override
            public String readFile(Path file) throws Tool.Failure {
                return plain.readFile(file);
            }

            @Override
            public void allowAction(String title, String key, String kind) throws Tool.Failure {
                plain.allowAction(title, key, kind);
            }

            @Override
            public String saveEdits() {
                return plain.saveEdits();
            }

            @Override
            public boolean stopped() {
                return plain.stopped();
            }
        };
        assertEquals("", plain.sessionId(), "a context with no chat has no id");
        com.editora.agent.AgentGuards.guard(sid, true);
        try {
            ToolRegistry.Outcome out = call("run_shell", "{\"command\":\"git push --force origin HEAD\"}");
            assertFalse(out.ok());
            assertTrue(out.text().contains("not allowed while Auto-fix is on"), out.text());
            assertTrue(asked.isEmpty(), "refused in every mode: the user is never asked");
            ToolRegistry.Outcome merge = call("run_shell", "{\"command\":\"gh pr merge 12 --squash\"}");
            assertFalse(merge.ok());
            ToolRegistry.Outcome fine = call("run_shell", "{\"command\":\"echo pushed\"}");
            assertTrue(fine.ok(), "anything else runs as before: " + fine.text());
        } finally {
            com.editora.agent.AgentGuards.guard(sid, false);
        }
        ToolRegistry.Outcome off = call("run_shell", "{\"command\":\"echo git rebase main\"}");
        assertTrue(off.ok(), off.text());
    }

    /**
     * H5: in a chat the ADE watches, an outward command is asked on its own (never covered by "Allow for this chat"),
     * and refused, it does not run; the session's own push and anything else are asked as before.
     */
    @Test
    void inAWatchedChatAnOutwardCommandIsAskedOnItsOwn() throws Exception {
        String sid = "outward-gate-test";
        Tool.Context plain = ctx;
        List<String> outward = new ArrayList<>();
        ctx = new Tool.Context() {
            @Override
            public Path root() {
                return plain.root();
            }

            @Override
            public String sessionId() {
                return sid;
            }

            @Override
            public McpBridge bridge() {
                return plain.bridge();
            }

            @Override
            public String readFile(Path file) throws Tool.Failure {
                return plain.readFile(file);
            }

            @Override
            public void allowAction(String title, String key, String kind) throws Tool.Failure {
                plain.allowAction(title, key, kind);
            }

            @Override
            public void allowOutward(String title, String command) throws Tool.Failure {
                outward.add(command);
                throw new Tool.Failure("The user did not allow this outward action.");
            }

            @Override
            public String saveEdits() {
                return plain.saveEdits();
            }

            @Override
            public boolean stopped() {
                return plain.stopped();
            }
        };
        com.editora.agent.AgentOutward.watch(sid, new com.editora.agent.AgentOutward.Gate("agent/fix"));
        try {
            ToolRegistry.Outcome out =
                    call("run_shell", "{\"command\":\"echo hi > pushed.txt && git push origin HEAD:main\"}");
            assertFalse(out.ok());
            assertEquals(List.of("echo hi > pushed.txt && git push origin HEAD:main"), outward);
            assertTrue(asked.isEmpty(), "not the ordinary question: " + asked);
            assertFalse(Files.exists(root.resolve("pushed.txt")), "refused: nothing ran");
            ToolRegistry.Outcome fine = call("run_shell", "{\"command\":\"echo ok\"}");
            assertTrue(fine.ok(), fine.text());
            assertEquals(1, asked.size(), "an ordinary command is asked as before");
            assertEquals(1, outward.size());
        } finally {
            com.editora.agent.AgentOutward.watch(sid, null);
        }
    }

    @Test
    void aDeclinedCommandDoesNotRun() throws Exception {
        refuse = "The user declined.";
        Path marker = root.resolve("ran.txt");
        ToolRegistry.Outcome out = call("run_shell", "{\"command\":\"echo hi > ran.txt\"}");
        assertFalse(out.ok());
        assertTrue(out.text().contains("declined"));
        assertFalse(Files.exists(marker));
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void stopKillsALongCommand() {
        long t0 = System.nanoTime();
        stop.set(true); // Stop is read once the command runs: it is killed at the first look
        ToolRegistry.Outcome out = call("run_shell", "{\"command\":\"sleep 30\"}");
        assertTrue(out.text().startsWith("Stopped by the user."), out.text());
        assertTrue((System.nanoTime() - t0) / 1e9 < 10, "the sleep was killed, not waited for");
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void aCommandPastItsTimeoutIsStopped() {
        ToolRegistry.Outcome out = call("run_shell", "{\"command\":\"echo started; sleep 30\",\"timeout\":1}");
        assertTrue(out.text().startsWith("Stopped after 1 s"), out.text());
        assertTrue(out.text().contains("started"), "output before the stop is kept");
    }

    @Test
    void longOutputKeepsItsStartAndEnd() {
        RunTools.CappedOutput out = new RunTools.CappedOutput(10, 20);
        for (int i = 0; i < 100; i++) {
            out.append("line " + i + "\n");
        }
        String s = out.toString();
        assertTrue(s.startsWith("line 0\nlin"), s);
        assertTrue(s.endsWith("line 99\n"), s);
        assertTrue(s.contains("characters cut"), s);
        assertTrue(s.length() < 80, s);
    }

    @Test
    void theShellIsThePlatformsOwn() {
        List<String> argv = RunTools.shellArgv("echo hi");
        assertEquals("echo hi", argv.get(argv.size() - 1));
        assertEquals(Os.isWindows() ? "cmd.exe" : "-c", Os.isWindows() ? argv.get(0) : argv.get(1));
    }

    // --- run_tests and test_results ------------------------------------------------------------------------

    private static McpBridge.TestSummary failing() {
        List<McpBridge.TestCase> tests = new ArrayList<>();
        tests.add(new McpBridge.TestCase(
                "FooTest",
                "addsUp()",
                "FAILED",
                12,
                "expected: <4> but was: <5>",
                "at FooTest.addsUp(FooTest.java:9)",
                "/nowhere/src/test/java/FooTest.java",
                9));
        return new McpBridge.TestSummary(true, false, 1, 3, 2, 1, 0, 0, tests);
    }

    @Test
    void runTestsRunsTheTestAtTheLineAndReturnsTheFailures() throws Exception {
        Files.writeString(root.resolve("FooTest.java"), "class FooTest {}");
        bridge.nextTestRun = failing();
        savedNote = "Saved Foo.java first, so it runs with your edits.";
        ToolRegistry.Outcome out = call("run_tests", "{\"path\":\"FooTest.java\",\"line\":9}");
        assertTrue(out.ok(), out.text());
        assertEquals(List.of(root.resolve("FooTest.java") + ":9"), bridge.shown, "the caret goes to the test");
        assertEquals(List.of("test.runAtCaret"), bridge.ran);
        assertTrue(out.text().startsWith("Saved Foo.java first"), out.text());
        assertTrue(out.text().contains("3 run, 2 passed, 1 failed"), out.text());
        assertTrue(out.text().contains("FAILED: FooTest > addsUp()"), out.text());
        assertTrue(out.text().contains("expected: <4> but was: <5>"), out.text());
        assertTrue(asked.get(0).startsWith("tests | Run the test at FooTest.java:9"), asked.get(0));
    }

    @Test
    void runTestsWithoutAPathRunsAllAndWholeClassRunsTheClass() throws Exception {
        Files.writeString(root.resolve("FooTest.java"), "class FooTest {}");
        bridge.nextTestRun = failing();
        assertTrue(call("run_tests", "{}").ok());
        assertTrue(call("run_tests", "{\"path\":\"FooTest.java\",\"line\":1,\"whole_class\":true}")
                .ok());
        assertEquals(List.of("test.run", "test.runClassAtCaret"), bridge.ran);
    }

    @Test
    void aPathWithoutALineAsksForTheLine() throws Exception {
        Files.writeString(root.resolve("FooTest.java"), "class FooTest {}");
        ToolRegistry.Outcome out = call("run_tests", "{\"path\":\"FooTest.java\"}");
        assertFalse(out.ok());
        assertTrue(out.text().contains("line"), out.text());
        assertTrue(bridge.ran.isEmpty());
    }

    @Test
    void stopWhileWaitingForARunGivesUp() {
        bridge.nextTestRun = null; // the command starts no run in the Tests window
        stop.set(true);
        ToolRegistry.Outcome out = call("run_tests", "{}");
        assertFalse(out.ok());
        assertTrue(out.text().contains("Stopped by the user"), out.text());
    }

    @Test
    void testResultsDescribesTheLastRunWithProjectRelativePaths() {
        assertTrue(call("test_results", "{}").text().contains("No tests have run"));
        List<McpBridge.TestCase> tests = List.of(new McpBridge.TestCase(
                "S", "t", "ERROR", 1, "boom", "", root.resolve("src/T.java").toString(), 4));
        bridge.testSummary = new McpBridge.TestSummary(true, false, 1, 1, 0, 0, 1, 0, tests);
        String text = call("test_results", "{}").text();
        assertTrue(text.contains("ERROR: S > t (src/T.java:4)"), text);
        assertTrue(text.contains("boom"));
    }

    @Test
    void theDescriptionListsAtMostThirtyFailures() {
        List<McpBridge.TestCase> tests = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            tests.add(new McpBridge.TestCase("S", "t" + i, "FAILED", 1, "m", "", "", 0));
        }
        String text = RunTools.describe(new McpBridge.TestSummary(true, false, 1, 40, 0, 40, 0, 0, tests), root);
        assertTrue(text.contains("…and 10 more failures."), text);
    }
}
