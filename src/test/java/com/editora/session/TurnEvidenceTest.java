package com.editora.session;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import com.editora.agent.AcpJson;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * H6 (docs/ade-harness-wants.md; docs/ade-sessions.md, "Turn evidence"): a finished turn's chip read from its tool
 * calls, and whether its last reply claims success, as a table of transcripts.
 */
class TurnEvidenceTest {

    private static int ids;

    private static AcpJson.ToolCall call(
            String title, String kind, String status, @Nullable String file, @Nullable String command, String output) {
        List<AcpJson.Location> where = file == null ? List.of() : List.of(new AcpJson.Location(file, null));
        return new AcpJson.ToolCall("c" + ids++, title, kind, status, where, output, command);
    }

    private static AcpJson.ToolCall edit(String file) {
        return call("Edit " + file, "edit", "completed", file, null, "");
    }

    private static AcpJson.ToolCall read(String file) {
        return call("Read " + file, "read", "completed", file, null, "");
    }

    private static AcpJson.ToolCall shell(String command, String status, String output) {
        return call("Run " + command, "execute", status, null, command, output);
    }

    private static AcpJson.ToolCall passingTest() {
        return shell("mvn -q test", "completed", "Tests run: 12, Failures: 0, Errors: 0, Skipped: 0");
    }

    private static AcpJson.ToolCall failingTest() {
        return shell("mvn -q test", "failed", "Exit code 1\nTests run: 12, Failures: 1, Errors: 0");
    }

    private static List<AcpJson.ToolCall> turn(AcpJson.ToolCall... calls) {
        return Arrays.asList(calls);
    }

    /** One row of the table: a turn's calls and reply, and the chip, claim and accent they come to (null: no chip). */
    static Stream<Arguments> transcripts() {
        return Stream.of(
                Arguments.of(
                        "an edit with no test",
                        turn(read("/p/A.java"), edit("/p/A.java")),
                        "I changed the parser.",
                        TurnEvidence.Chip.NOT_VERIFIED,
                        false),
                Arguments.of(
                        "an edit then a passing test",
                        turn(edit("/p/A.java"), passingTest()),
                        "Fixed: the tests pass.",
                        TurnEvidence.Chip.CHECKED,
                        true),
                Arguments.of(
                        "a test then an edit",
                        turn(passingTest(), edit("/p/A.java")),
                        "Done.",
                        TurnEvidence.Chip.NOT_VERIFIED,
                        true),
                Arguments.of(
                        "a failing test with a fixed claim",
                        turn(edit("/p/A.java"), failingTest()),
                        "I fixed the NPE in the parser.",
                        TurnEvidence.Chip.FAILED,
                        true),
                Arguments.of(
                        "a failing test, then a passing one",
                        turn(edit("/p/A.java"), failingTest(), edit("/p/A.java"), passingTest()),
                        "All green.",
                        TurnEvidence.Chip.CHECKED,
                        true),
                Arguments.of(
                        "a passing test, then a failing one: the last counts",
                        turn(edit("/p/A.java"), passingTest(), failingTest()),
                        "",
                        TurnEvidence.Chip.FAILED,
                        false),
                Arguments.of(
                        "a docs edit after the check does not undo it",
                        turn(edit("/p/A.java"), passingTest(), edit("/p/README.md")),
                        "Done.",
                        TurnEvidence.Chip.CHECKED,
                        true),
                Arguments.of(
                        "Editora's test_results over MCP, failing",
                        turn(
                                edit("/p/A.java"),
                                call(
                                        "editora: test_results",
                                        "other",
                                        "completed",
                                        null,
                                        null,
                                        "{\"ran\":true,\"running\":false,\"exitCode\":1,\"counts\":{\"total\":3,"
                                                + "\"passed\":2,\"failed\":1,\"errored\":0,\"skipped\":0}}")),
                        "Tests pass now.",
                        TurnEvidence.Chip.FAILED,
                        true),
                Arguments.of(
                        "get_diagnostics with no errors",
                        turn(
                                edit("/p/A.java"),
                                call(
                                        "mcp__editora__get_diagnostics",
                                        "other",
                                        "completed",
                                        "/p/A.java",
                                        null,
                                        "[{\"severity\":\"WARNING\",\"message\":\"unused\"}]")),
                        "Done.",
                        TurnEvidence.Chip.CHECKED,
                        true),
                Arguments.of(
                        "the Editora Agent's own run_tests",
                        turn(
                                edit("/p/A.java"),
                                call(
                                        "Run all tests",
                                        "execute",
                                        "completed",
                                        null,
                                        null,
                                        "Tests: 4 run, 3 passed, 1 failed, 0 errored, 0 skipped")),
                        "",
                        TurnEvidence.Chip.FAILED,
                        false),
                Arguments.of(
                        "a browser check",
                        turn(
                                edit("/p/app.js"),
                                call("editora: browser_screenshot", "other", "completed", null, null, "")),
                        "",
                        TurnEvidence.Chip.CHECKED,
                        false),
                Arguments.of(
                        "a command that checks nothing",
                        turn(edit("/p/A.java"), shell("git status", "completed", "")),
                        "Fixed.",
                        TurnEvidence.Chip.NOT_VERIFIED,
                        true));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("transcripts")
    void aTurnsChipFollowsItsCalls(
            String name, List<AcpJson.ToolCall> calls, String reply, TurnEvidence.Chip chip, boolean claimed) {
        TurnEvidence.Verdict v = TurnEvidence.of(calls, reply);
        assertEquals(chip, v == null ? null : v.chip(), name);
        assertEquals(claimed, v != null && v.claimed(), name + ": claim");
        assertEquals(claimed && chip != TurnEvidence.Chip.CHECKED, v != null && v.attention(), name + ": accent");
    }

    @Test
    void aFailingTestWithAFixedClaimTakesTheAccentAndNamesTheCheck() {
        TurnEvidence.Verdict v = TurnEvidence.of(turn(edit("/p/A.java"), failingTest()), "Fixed the bug.");
        assertEquals(TurnEvidence.Chip.FAILED, v == null ? null : v.chip());
        assertTrue(v.attention());
        assertEquals("mvn -q test", v.check());
    }

    @Test
    void aDocsOnlyChangeOrNoChangeShowsNoChip() {
        assertNull(TurnEvidence.of(turn(read("/p/A.java"), edit("/p/docs/guide.md"), edit("/p/CHANGELOG")), "Done."));
        assertNull(TurnEvidence.of(turn(read("/p/A.java"), passingTest()), "All tests pass."));
        assertNull(TurnEvidence.of(List.of(), "Done."));
        // A failed edit changed nothing.
        assertNull(TurnEvidence.of(turn(call("Edit /p/A.java", "edit", "failed", "/p/A.java", null, "")), "Done."));
    }

    @Test
    void anUnfinishedCheckIsNoCheck() {
        TurnEvidence.Verdict v =
                TurnEvidence.of(turn(edit("/p/A.java"), shell("npm test", "in_progress", "")), "Should work now.");
        assertEquals(TurnEvidence.Chip.NOT_VERIFIED, v == null ? null : v.chip());
        assertTrue(v.attention());
    }

    @Test
    void aPipedRunThatHidesItsExitCodeStillFailsByItsOutput() {
        TurnEvidence.Verdict v = TurnEvidence.of(
                turn(edit("/p/a.go"), shell("go test ./... | tail -5", "completed", "--- FAIL: TestParse (0.00s)")),
                "");
        assertEquals(TurnEvidence.Chip.FAILED, v == null ? null : v.chip());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "mvn test",
                "./mvnw -q -Dtest=FooTest test",
                "nice mvn -o test -Djacoco.skip=true",
                "cd app && npm test",
                "npm run build",
                "pnpm lint",
                "yarn test:unit",
                "npx tsc --noEmit",
                "pytest -q tests/",
                "python3 -m pytest",
                "go test ./...",
                "cargo test",
                "cargo clippy",
                "./gradlew :app:test",
                "gradle build",
                "make test",
                "make",
                "timeout 60 cargo build",
                "CI=1 npm test -- --watch=false",
                "dotnet test",
                "bundle exec rspec"
            })
    void buildAndTestCommandsAreChecks(String command) {
        assertTrue(TurnEvidence.checkCommand(command) != null, command);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "git status",
                "ls -la",
                "cat pom.xml",
                "grep -rn test src",
                "npm install",
                "mvn dependency:tree",
                "echo tests pass",
                "go mod tidy",
                "rg pytest"
            })
    void otherCommandsAreNot(String command) {
        assertNull(TurnEvidence.checkCommand(command), command);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "All tests pass.",
                "The build is green now.",
                "Fixed the failing test in `ParserTest`.",
                "Done — the parser handles empty input.",
                "I've implemented the change and it works as expected.",
                "Everything is all green ✅",
                "Tests are passing.",
                "The bug is resolved."
            })
    void claimsOfSuccessAreSeen(String reply) {
        assertTrue(TurnEvidence.claimsSuccess(reply), reply);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "I changed the parser; I haven't run the tests.",
                "This is not fixed yet.",
                "I couldn't get the build to pass.",
                "Here is the plan for the parser change.",
                "The tests could never pass on this machine.",
                ""
            })
    void hedgesAndPlainReportsAreNoClaims(String reply) {
        assertFalse(TurnEvidence.claimsSuccess(reply), reply);
    }

    @Test
    void docsAreProseFilesOnly() {
        assertTrue(TurnEvidence.isDocs("/p/README.md"));
        assertTrue(TurnEvidence.isDocs("C:\\p\\docs\\guide.adoc"));
        assertTrue(TurnEvidence.isDocs("/p/LICENSE"));
        assertFalse(TurnEvidence.isDocs("/p/src/Main.java"));
        assertFalse(TurnEvidence.isDocs("/p/package.json"));
        assertFalse(TurnEvidence.isDocs("/p/docs/site.js"));
    }

    @Test
    void mcpToolNamesAreReadFromTheirTitles() {
        assertEquals("test_results", TurnEvidence.toolName("editora: test_results"));
        assertEquals("get_diagnostics", TurnEvidence.toolName("mcp__editora__get_diagnostics"));
        assertEquals("edit_buffer", TurnEvidence.toolName("editora: edit_buffer"));
        assertEquals("", TurnEvidence.toolName("Run: mvn test"));
        assertEquals("", TurnEvidence.toolName(null));
    }

    @Test
    void anEditByEditorasMcpToolCounts() {
        TurnEvidence.Verdict v = TurnEvidence.of(
                turn(call("editora: edit_buffer", "other", "completed", "/p/A.java", null, "ok")), "Done.");
        assertEquals(TurnEvidence.Chip.NOT_VERIFIED, v == null ? null : v.chip());
    }
}
