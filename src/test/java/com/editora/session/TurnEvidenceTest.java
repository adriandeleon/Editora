package com.editora.session;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import com.editora.agent.AcpJson;
import com.editora.agent.DiffPreview;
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
                "bundle exec rspec",
                "&& npm test",
                "nice -n 10 mvn verify",
                "npm t",
                "yarn test",
                "npm run-script test:e2e",
                "yarn lint",
                "pnpm exec jest",
                "pnpm dlx vitest",
                "bunx jest",
                "python -m unittest",
                "go vet ./...",
                "gmake check",
                "just ci",
                "deno check main.ts",
                "mix compile",
                "swift build",
                "rake spec",
                "ruff check .",
                "cmake --build build",
                "jest --watch=false",
                "tox -e py312"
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
                "rg pytest",
                "npm run",
                "npm lint",
                "pnpm exec",
                "npm exec prettier",
                "npx prettier --check .",
                "python pytest",
                "python -m http.server",
                "cargo fmt",
                "make install",
                "dotnet run",
                "deno run main.ts",
                "mix deps.get",
                "swift run",
                "rake db:migrate",
                "bundle install",
                "bundle exec",
                "bundle exec rails s",
                "ruff format .",
                "cmake -S . -B build",
                ""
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

    private static AcpJson.ToolCall withDiffs(String kind, String... paths) {
        List<DiffPreview> diffs =
                Arrays.stream(paths).map(p -> DiffPreview.of(p, "a\n", "b\n")).toList();
        return new AcpJson.ToolCall("c" + ids++, "Change", kind, "completed", List.of(), "", null, diffs, null);
    }

    @Test
    void deletesMovesAndDiffedFilesAreEditsToo() {
        assertTrue(TurnEvidence.editsCode(call("Delete /p/A.java", "delete", "completed", "/p/A.java", null, "")));
        assertTrue(TurnEvidence.editsCode(call("Move /p/A.java", "move", "completed", "/p/A.java", null, "")));
        assertFalse(TurnEvidence.editsCode(call("Fetch", "fetch", "completed", "/p/A.java", null, "")));
        // A change whose file is named only in its diff.
        assertTrue(TurnEvidence.editsCode(withDiffs("edit", "/p/A.java")));
        assertFalse(TurnEvidence.editsCode(withDiffs("edit", "/p/README.md", "/p/docs/notes.txt")));
        assertTrue(TurnEvidence.editsCode(withDiffs("edit", "/p/README.md", "/p/A.java")));
        // A change to a file not named at all may be code.
        assertTrue(TurnEvidence.editsCode(call("Edit", "edit", "completed", null, null, "")));
    }

    private static TurnEvidence.@Nullable Check check(
            @Nullable String title, String kind, String status, @Nullable String command, String output) {
        return TurnEvidence.check(new AcpJson.ToolCall("c" + ids++, title, kind, status, List.of(), output, command));
    }

    @Test
    void eachKindOfCheckIsReadWithItsResult() {
        // Editora's run_tests and its result titles.
        assertEquals(
                new TurnEvidence.Check("run_tests", true),
                check("editora: run_tests", "other", "completed", null, "{\"exitCode\":0}"));
        assertEquals(
                new TurnEvidence.Check("run_tests", false),
                check("Run tests in A.java", "execute", "failed", null, "Tests: 1 run"));
        assertEquals(
                new TurnEvidence.Check("test_results", true),
                check("Test results (3)", "other", "completed", null, "{\"ran\":true,\"failed\":0}"));
        // A result with no finished run is no check.
        assertNull(check("editora: test_results", "other", "completed", null, "{\"ran\": false}"));
        assertNull(check("Run all tests", "execute", "completed", null, "Tests still running"));
        // Diagnostics by name, by title, with and without errors.
        assertEquals(
                new TurnEvidence.Check("get_diagnostics", true),
                check("Diagnostics", "other", "completed", null, "[]"));
        assertEquals(
                new TurnEvidence.Check("get_diagnostics", false),
                check("Diagnostics: A.java", "other", "completed", null, "3:4 error: cannot find symbol"));
        assertEquals(
                new TurnEvidence.Check("get_diagnostics", false),
                check("mcp__editora__get_diagnostics", "other", "completed", null, "[{\"severity\": \"Error\"}]"));
        assertEquals(
                new TurnEvidence.Check("get_diagnostics", false),
                check("editora: get_diagnostics", "other", "failed", null, ""));
        // A browser check that failed.
        assertEquals(
                new TurnEvidence.Check("browser_read", false),
                check("editora: browser_read", "other", "failed", null, ""));
        // A shell call: from its command, or from a "Run …" title when it has none.
        assertEquals(new TurnEvidence.Check("cargo test", true), check(null, "execute", "completed", "cargo test", ""));
        assertEquals(
                new TurnEvidence.Check("go test ./...", true),
                check("Run go test ./...", "execute", "completed", null, "ok"));
        assertEquals(
                new TurnEvidence.Check("npm test", false),
                check("Run npm test", "execute", "completed", null, "npm ERR! Test failed."));
        assertNull(check("Run go test ./...", "other", "completed", null, ""), "not a shell call");
        assertNull(check("Shell", "execute", "completed", null, ""), "no command and no Run title");
        assertNull(check("Run   ", "execute", "completed", null, ""), "no command after Run");
        assertNull(check(null, "execute", "completed", "  ", ""));
        assertNull(check(null, "execute", "pending", "mvn test", ""), "not finished");
    }

    @Test
    void toolNamesOfEveryTitleShape() {
        assertEquals("test_results", TurnEvidence.toolName("mcp__test_results"));
        assertEquals("", TurnEvidence.toolName("my tool: test_results"), "not a server's name before the colon");
        assertEquals("diagnostics", TurnEvidence.toolName("Diagnostics"));
        assertEquals("", TurnEvidence.toolName("Edit A.java"));
        assertEquals("browser_find", TurnEvidence.toolName("  editora.dev-1: browser_find(x)  "));
    }

    @Test
    void onlyTheEndOfALongReplyIsReadForAClaim() {
        String filler = "Here is the next step of the plan.\n".repeat(TurnEvidence.CLAIM_WINDOW / 20);
        assertFalse(TurnEvidence.claimsSuccess("All tests pass.\n" + filler), "the claim is outside the window");
        assertTrue(TurnEvidence.claimsSuccess(filler + "All tests pass."));
    }

    @Test
    void anEditByEditorasMcpToolCounts() {
        TurnEvidence.Verdict v = TurnEvidence.of(
                turn(call("editora: edit_buffer", "other", "completed", "/p/A.java", null, "ok")), "Done.");
        assertEquals(TurnEvidence.Chip.NOT_VERIFIED, v == null ? null : v.chip());
    }

    @Test
    void theLastCheckATurnRanIsWhatItReports() {
        assertNull(TurnEvidence.lastCheck(turn(edit("src/A.java"), read("src/B.java"))), "no check ran");
        assertEquals(
                new TurnEvidence.Reported("mvn -q test", true),
                TurnEvidence.lastCheck(turn(failingTest(), edit("src/A.java"), passingTest())));
        assertEquals(
                new TurnEvidence.Reported("mvn -q test", false),
                TurnEvidence.lastCheck(turn(passingTest(), failingTest())),
                "the last one counts");
        assertNull(
                TurnEvidence.lastCheck(turn(shell("mvn test", "in_progress", ""))),
                "an unfinished run reports nothing");
    }
}
