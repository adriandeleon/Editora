package com.editora.ai;

import java.util.List;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link AiRequests}: request shape, prompt content, fence stripping, and input truncation. */
class AiRequestsTest {

    private final ObjectMapper m = new ObjectMapper();

    @Test
    void lmStudioUsesOpenAiRequestsIncludingPingAndCompletion() {
        assertEquals(AiProvider.LMSTUDIO, AiProvider.from(" LMSTUDIO "));
        assertTrue(!AiProvider.LMSTUDIO.requiresApiKey());
        ObjectNode request =
                AiRequests.requestFor(m, AiProvider.LMSTUDIO, "local/model", "system", "user", 128, List.of("\n"));
        assertEquals("local/model", request.path("model").asText());
        assertEquals("system", request.path("messages").get(0).path("role").asText());
        assertTrue(!request.has("system"));
        assertEquals("\n", request.path("stop").get(0).asText());
        ObjectNode ping = AiRequests.pingRequest(m, AiProvider.LMSTUDIO, "");
        assertTrue(!ping.has("model"));
        assertTrue(!ping.path("stream").asBoolean());
    }

    @Test
    void streamingRequestShape() {
        ObjectNode r = AiRequests.streamingRequest(m, "claude-opus-4-8", "sys", "user text");
        assertEquals("claude-opus-4-8", r.get("model").asText());
        assertTrue(r.get("stream").asBoolean());
        assertEquals(AiRequests.MAX_TOKENS, r.get("max_tokens").asInt());
        assertEquals("sys", r.get("system").asText());
        assertEquals("user", r.get("messages").get(0).get("role").asText());
        assertEquals("user text", r.get("messages").get(0).get("content").asText());
    }

    @Test
    void commitPromptCarriesDiff() {
        String user = AiRequests.commitMessageUser("diff --git a/x b/x\n+added");
        assertTrue(user.contains("+added"));
        assertTrue(AiRequests.commitMessageSystem().contains("commit message"));
    }

    @Test
    void explainPromptFencesCodeWithSanitizedLanguage() {
        String user = AiRequests.explainUser("java$%", "int x = 1;");
        assertTrue(user.contains("```java\n"));
        assertTrue(user.contains("int x = 1;"));
    }

    @Test
    void rewritePromptCarriesInstructionAndCode() {
        String user = AiRequests.rewriteUser("java", "use streams", "for (;;) {}");
        assertTrue(user.contains("Instruction: use streams"));
        assertTrue(user.contains("for (;;) {}"));
    }

    @Test
    void stripCodeFenceRemovesOneFence() {
        assertEquals("int x;", AiRequests.stripCodeFence("```java\nint x;\n```"));
        assertEquals("int x;", AiRequests.stripCodeFence("int x;"));
        // no closing fence → left as-is
        assertEquals("```java\nint x;", AiRequests.stripCodeFence("```java\nint x;"));
    }

    @Test
    void stripCodeFenceKeepsTheFirstLinesIndentation() {
        // A rewrite of whole indented lines: trimming the answer moved its first line to the left margin.
        assertEquals("    int y = 0;\n    int z;", AiRequests.stripCodeFence("\n  \n    int y = 0;\n    int z;\n\n"));
        assertEquals("    int y = 0;", AiRequests.stripCodeFence("  ```java\n    int y = 0;\n```\n"));
    }

    @Test
    void completionRequestCarriesStopSequencesAndCap() {
        ObjectNode r = AiRequests.streamingRequest(
                m, "claude-haiku-4-5", "sys", "u", AiRequests.COMPLETION_MAX_TOKENS, List.of("\n"));
        assertEquals(AiRequests.COMPLETION_MAX_TOKENS, r.get("max_tokens").asInt());
        assertEquals("\n", r.get("stop_sequences").get(0).asText());
        // the 4-arg form omits stop_sequences entirely
        assertTrue(AiRequests.streamingRequest(m, "x", "s", "u").get("stop_sequences") == null);
    }

    @Test
    void completionPromptMarksCursorBetweenPrefixAndSuffix() {
        String user = AiRequests.completionUser("java", "int x = ", ";");
        assertTrue(user.contains("int x = <CURSOR>;"));
        assertTrue(user.startsWith("Language: java"));
        assertTrue(AiRequests.completionUser("", "a", "b").startsWith("Language: plain text"));
        assertTrue(AiRequests.completionSystem().contains("ONLY the text to insert"));
    }

    @Test
    void truncateCapsHugeInput() {
        String huge = "x".repeat(AiRequests.MAX_INPUT_CHARS + 100);
        String out = AiRequests.truncate(huge);
        assertTrue(out.length() < huge.length());
        assertTrue(out.endsWith("…(truncated)"));
        assertEquals("small", AiRequests.truncate("small"));
    }

    @Test
    void reviewWalkthroughSystemAsksForTheThreeSectionsInMarkdown() {
        String system = AiRequests.reviewWalkthroughSystem();
        assertTrue(system.contains("what the change does"), system);
        assertTrue(system.contains("most likely to be wrong"), system);
        assertTrue(system.contains("order to read the files"), system);
        assertTrue(system.contains("Markdown"), system);
    }

    @Test
    void reviewWalkthroughUserSendsThePromptWholeUpToTheInputCap() {
        String prompt = "Walk me through this.\n\n```diff\n-a\n+b\n```\n";
        assertEquals(prompt, AiRequests.reviewWalkthroughUser(prompt));
        String huge = "x".repeat(AiRequests.MAX_INPUT_CHARS + 10);
        String out = AiRequests.reviewWalkthroughUser(huge);
        assertTrue(out.endsWith("…(truncated)"), out.substring(out.length() - 20));
        assertTrue(out.length() < huge.length() + 20);
    }

    @Test
    void fixInstructionListsTheReportedProblemsOrAsksForBugsWhenThereAreNone() {
        String withProblems = AiRequests.fixInstruction(List.of("line 2: cannot find symbol x (javac)"));
        assertTrue(withProblems.contains("- line 2: cannot find symbol x (javac)"), withProblems);
        assertTrue(AiRequests.fixInstruction(List.of()).startsWith("Fix the bugs"));
    }

    @Test
    void indentedCommentReindentsTheReplyAsABlockUnderTheGivenIndent() {
        String reply = "```java\n  /**\n   * Adds.\n   */\n```";
        assertEquals("    /**\n     * Adds.\n     */\n", AiRequests.indentedComment(reply, "    "));
        assertEquals("", AiRequests.indentedComment("  \n", "    "));
        assertEquals("# a\n\n# b\n", AiRequests.indentedComment("# a\n\n# b", ""), "blank lines stay blank");
    }

    @Test
    void testFileNameFollowsEachLanguagesConvention() {
        assertEquals("FooTest.java", AiRequests.testFileName("Foo.java", "java"));
        assertEquals("test_foo.py", AiRequests.testFileName("foo.py", "py"));
        assertEquals("foo.test.ts", AiRequests.testFileName("foo.ts", "ts"));
        assertEquals("foo_test.go", AiRequests.testFileName("foo.go", "go"));
        assertEquals("foo_spec.rb", AiRequests.testFileName("foo.rb", "rb"));
        assertEquals("Makefile_test", AiRequests.testFileName("Makefile", null));
        assertEquals("tests.txt", AiRequests.testFileName(null, null));
        assertEquals("tests.rs", AiRequests.testFileName("", "rs"));
    }

    @Test
    void parseNamesKeepsIdentifiersOnlyDropsMarkersAndTheCurrentName() {
        String reply = "1. totalPrice\n- `sumOfItems`\n\"count\"\nnot a name\ncount\ntotalPrice\nx; \n";
        assertEquals(List.of("totalPrice", "sumOfItems", "x"), AiRequests.parseNames(reply, "count"));
        assertEquals(List.of(), AiRequests.parseNames("", "count"));
        String many = "a\nb\nc\nd\ne\nf\ng";
        assertEquals(
                AiRequests.NAME_SUGGESTIONS, AiRequests.parseNames(many, "z").size());
    }

    @Test
    void oneLineTakesTheFirstLineWithoutAFenceOrPromptSign() {
        assertEquals("ls -la | grep foo", AiRequests.oneLine("```bash\n$ ls -la | grep foo\n```"));
        assertEquals("\\d{4}-\\d{2}", AiRequests.oneLine("\n  \\d{4}-\\d{2}  \nexplanation"));
        assertEquals("", AiRequests.oneLine("  \n"));
    }

    @Test
    void prDescriptionUserCarriesTheBaseTheCommitsAndTheDiff() {
        String user = AiRequests.prDescriptionUser("origin/master", "Add x\nFix y", "+added");
        assertTrue(user.contains("into origin/master"), user);
        assertTrue(user.contains("Add x\nFix y"), user);
        assertTrue(user.endsWith("+added"), user);
        assertTrue(!AiRequests.prDescriptionUser("main", "", "+a").contains("commits"));
    }

    @Test
    void explainErrorUserSendsTheErrorAndOnlyTheCodeThereIs() {
        String withCode = AiRequests.explainErrorUser("java", "cannot find symbol", "int y = x;");
        assertTrue(withCode.contains("cannot find symbol"), withCode);
        assertTrue(withCode.contains("```java\nint y = x;"), withCode);
        assertTrue(!AiRequests.explainErrorUser("java", "trace", "").contains("reported on"));
    }
}
