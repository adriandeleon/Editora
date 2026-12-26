package com.editora.objective;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a test's run on the code before the change showed, and why (O5). */
class FailBeforeTest {

    private static FailBefore.Test assertion(String type) {
        return new FailBefore.Test(true, false, false, type);
    }

    private static FailBefore.Test error(String type) {
        return new FailBefore.Test(false, true, false, type);
    }

    private static final FailBefore.Test PASS = new FailBefore.Test(false, false, false, "");
    private static final FailBefore.Test SKIP = new FailBefore.Test(false, false, true, "");

    private static FailBefore classify(int exit, List<FailBefore.Test> tests, String... output) {
        return FailBefore.classify(exit, tests, List.of(output), "ParserTest.java", "ParserTest", "278566e");
    }

    @Test
    void anAssertionThatFailsShowsTheChangeWhateverElseBroke() {
        FailBefore fb = classify(
                1,
                List.of(
                        PASS,
                        error("java.lang.NullPointerException"),
                        assertion("org.opentest4j.AssertionFailedError")));
        assertEquals(FailBefore.Result.FAILS_ASSERTION, fb.result());
        assertEquals("AssertionFailedError", fb.reason(), "the simple type, never the message");
        assertEquals("278566e", fb.base());
        assertEquals("ParserTest", fb.test());
        assertTrue(fb.result().failed());
    }

    @Test
    void anAssertionStillWinsWhenAnErrorComesAfterIt() {
        FailBefore fb = classify(
                1, List.of(assertion("java.lang.AssertionError"), error("java.lang.IllegalStateException"), PASS));
        assertEquals(FailBefore.Result.FAILS_ASSERTION, fb.result());
        assertEquals("AssertionError", fb.reason());
    }

    @Test
    void aTestThatOnlyThrowsFailsButNotOnAnAssertion() {
        FailBefore fb = classify(1, List.of(PASS, error("java.lang.NullPointerException")));
        assertEquals(FailBefore.Result.FAILS_ERROR, fb.result());
        assertEquals("NullPointerException", fb.reason());
        assertTrue(fb.result().failed());
    }

    @Test
    void aTestThatDoesNotCompileAgainstTheOldCodeIsToldApartFromAnAssertion() {
        FailBefore maven = classify(
                1,
                List.of(),
                "[INFO] --- compiler:3.16.0:testCompile (default-testCompile) @ parser ---",
                "[ERROR] COMPILATION ERROR : ",
                "[ERROR] /tmp/x/src/test/java/demo/ParserTest.java:[12,26] cannot find symbol",
                "[ERROR] Failed to execute goal ... Compilation failure");
        assertEquals(FailBefore.Result.DOES_NOT_COMPILE, maven.result());
        assertEquals("ParserTest.java", maven.reason());
        assertFalse(maven.result().failed(), "it cannot tell: not a failure that shows the bug");

        FailBefore gradle = classify(
                1,
                List.of(),
                "> Task :compileTestJava FAILED",
                "/tmp/x/src/test/java/demo/ParserTest.java:12: error: cannot find symbol",
                "Compilation failed; see the compiler error output for details.");
        assertEquals(FailBefore.Result.DOES_NOT_COMPILE, gradle.result());

        FailBefore kotlin = classify(
                1,
                List.of(),
                "e: file:///tmp/x/src/test/kotlin/demo/ParserTest.kt:12:5 Unresolved reference: signed",
                "Compilation error. See log for more details");
        assertEquals(
                FailBefore.Result.NOT_RUN,
                kotlin.result(),
                "ParserTest.kt is not the file asked for (ParserTest.java): not said to be the test's");
    }

    @Test
    void theOldCodeThatDoesNotCompileIsNothingKnownNotTheTestsFault() {
        FailBefore fb = classify(
                1,
                List.of(),
                "[ERROR] COMPILATION ERROR : ",
                "[ERROR] /tmp/x/src/main/java/demo/Parser.java:[3,1] class, interface, enum, or record expected");
        assertEquals(FailBefore.Result.NOT_RUN, fb.result());
        assertEquals("Parser.java", fb.reason(), "the file that did not compile");
    }

    @Test
    void aBuildThatFailedWithNoCompilerWordsAndNoTestIsNothingKnown() {
        assertEquals(
                FailBefore.Result.NOT_RUN,
                classify(1, List.of(), "[ERROR] Could not resolve dependencies").result());
        assertEquals(
                FailBefore.Result.NOT_RUN,
                classify(1, List.of(), "[ERROR] COMPILATION ERROR : ").result(),
                "the compiler stopped, but on no file it names: not said to be the test's");
        assertEquals(FailBefore.Result.NOT_RUN, classify(0, List.of(SKIP, SKIP)).result(), "every test skipped");
    }

    @Test
    void passingOnTheOldCodeMeansItDoesNotShowTheChangeOnlyWhenTheBuildSucceeded() {
        assertEquals(
                FailBefore.Result.PASSES, classify(0, List.of(PASS, PASS, SKIP)).result());
        assertEquals(
                FailBefore.Result.NOT_RUN,
                classify(1, List.of(PASS)).result(),
                "its tests passed but the build failed after: not known to pass");
    }

    @Test
    void theReasonIsBoundedAndOnOneLine() {
        FailBefore fb = new FailBefore(FailBefore.Result.FAILS_ERROR, "a\nb " + "x".repeat(500), "b", "T");
        assertEquals(FailBefore.MAX_REASON, fb.reason().length());
        assertFalse(fb.reason().contains("\n"));
    }

    @Test
    void aResultANewerBuildWroteReadsAsNothingKnown() {
        assertEquals(FailBefore.Result.NOT_RUN, FailBefore.result("FAILS_SOMEHOW_NEW"));
        assertEquals(FailBefore.Result.NOT_RUN, FailBefore.result(null));
        assertEquals(FailBefore.Result.PASSES, FailBefore.result("passes"));
    }

    @Test
    void itRanTheClassASimpleOrQualifiedNameNames() {
        FailBefore simple = new FailBefore(FailBefore.Result.PASSES, "", "b", "ParserTest");
        FailBefore qualified = new FailBefore(FailBefore.Result.PASSES, "", "b", "demo.ParserTest");
        assertTrue(simple.ran("ParserTest"));
        assertTrue(simple.ran("demo.ParserTest"));
        assertTrue(qualified.ran("ParserTest"));
        assertFalse(simple.ran("LexerTest"));
        assertFalse(simple.ran("MyParserTest"), "a name that only ends the same is another class");
    }
}
