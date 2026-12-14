package com.editora.ui;

import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The prompts the side panes' Ask the Agent drafts (ADE UI/UX review 2026-12-11, W24). */
class AdeAskAgentTest {

    @Test
    void aFailedTestsPromptHasItsNameWhereItIsItsMessageAndStack() {
        String prompt = AdeAskAgent.test("AppTest.greets", "src/AppTest.java:12", "expected HI", "at AppTest:12");
        assertEquals(
                tr("ade.ask.testAtPrompt", "AppTest.greets", "src/AppTest.java:12")
                        + "\n\n```\nexpected HI\n\nat AppTest:12\n```",
                prompt);
        assertEquals(tr("ade.ask.testPrompt", "T"), AdeAskAgent.test("T", " ", null, ""), "nothing more: no fence");
        assertEquals(
                tr("ade.ask.testPrompt", "T") + "\n\n```\nonly the stack\n```",
                AdeAskAgent.test("T", null, null, "only the stack"));
    }

    @Test
    void aProblemsPromptHasItsSeverityFileLineAndSource() {
        String prompt = AdeAskAgent.problem("Error", "src/A.java", 7, "cannot find x ", "javac");
        assertEquals(
                tr("ade.ask.problemPrompt", "Error", "src/A.java:7") + "\n\n```\ncannot find x\n(javac)\n```", prompt);
        assertTrue(AdeAskAgent.problem("Error", "A", 1, "m", null).endsWith("```\nm\n```"));
    }

    @Test
    void anExceptionPromptNamesTheAppItsOutputAndWhatThrew() {
        String prompt =
                AdeAskAgent.exception("node server.js", "server.log", "ValueError: bad ", "a\nValueError: bad\n");
        assertEquals(
                tr("ade.ask.exceptionNamedPrompt", "node server.js", "server.log", "ValueError: bad")
                        + "\n\n```\na\nValueError: bad\n```",
                prompt);
        assertEquals(
                tr("ade.ask.exceptionPrompt", "app", "out.log") + "\n\n```\nx\n```",
                AdeAskAgent.exception("app", "out.log", " ", "x"),
                "nothing named: the plain sentence");
    }

    @Test
    void aFenceIsLongerThanAnyTheTextHolds() {
        StringBuilder out = new StringBuilder("head");
        AdeAskAgent.fenced(out, "a ``` b ```` c");
        assertEquals("head\n\n`````\na ``` b ```` c\n`````", out.toString());
        StringBuilder none = new StringBuilder("head");
        AdeAskAgent.fenced(none, "  ");
        assertEquals("head", none.toString());
        AdeAskAgent.NOWHERE.accept("goes nowhere");
    }
}
