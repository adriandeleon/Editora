package com.editora.editops;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Enter inside a JSDoc/Javadoc block comment continues it (Node.js review finding A6). */
class CommentContinuationTest {

    /** The text after pressing Enter at the {@code |} in {@code marked}, with {@code |} where the caret lands. */
    private static String enter(String marked, String language) {
        int caret = marked.indexOf('|');
        String text = marked.replace("|", "");
        Indenter.EnterEdit e = Indenter.enterEdit(text, caret, language, "  ");
        String inserted =
                e.insert().substring(0, e.caretOffset()) + "|" + e.insert().substring(e.caretOffset());
        return text.substring(0, caret) + inserted + text.substring(caret);
    }

    @Test
    void enterAfterAnUnclosedDocOpenerAddsTheBodyLineAndTheCloser() {
        assertEquals("/**\n * |\n */\nfunction f() {}\n", enter("/**|\nfunction f() {}\n", "javascript"));
        assertEquals("  /**\n   * |\n   */\n", enter("  /**|\n", "typescript"));
    }

    /** Whether a {@code *} typed at {@code |} in {@code marked} closes the Javadoc it opens. */
    private static boolean closes(String marked) {
        int caret = marked.indexOf('|');
        String text = marked.replace("|", "");
        int lineStart = text.lastIndexOf('\n', caret - 1) + 1;
        int lineEnd = text.indexOf('\n', caret);
        lineEnd = lineEnd < 0 ? text.length() : lineEnd;
        return CommentContinuation.closesDocOpening(
                text, caret, text.substring(lineStart, caret), text.substring(caret, lineEnd));
    }

    @Test
    void theStarThatOpensAJavadocClosesItWhenNothingElseDoes() {
        Assertions.assertTrue(closes("    /*|\n    void m(int a) {}\n"));
        Assertions.assertTrue(closes("/*|  "));
        Assertions.assertFalse(closes("    /*|\n     * Kept.\n     */\n"), "closed below");
        Assertions.assertFalse(closes("x = 1; /*|"), "code before it");
        Assertions.assertFalse(closes("/*|x"), "text after the caret");
        Assertions.assertFalse(closes("/|"), "not a comment yet");
    }

    @Test
    void enterBetweenTheOpenerAndTheCloserSplitsThem() {
        assertEquals("/**\n * |\n */\n", enter("/**|*/\n", "javascript"));
        // `/**` auto-closed as `/** */`: the closer lines up with the body's `*`
        assertEquals("    /**\n     * |\n     */\n", enter("    /**| */\n", "java"));
    }

    @Test
    void anOpenerAlreadyClosedBelowOnlyContinues() {
        assertEquals("/**\n * |\n * Loads it.\n */\n", enter("/**|\n * Loads it.\n */\n", "javascript"));
        // The next comment's closer does not count when another comment opens first.
        assertEquals("/**\n * |\n */\nx();\n/* a */\n", enter("/**|\nx();\n/* a */\n", "javascript"));
    }

    @Test
    void aBodyLineContinuesAndTheCloserLineGoesBackToTheCommentIndent() {
        assertEquals("/**\n * Loads.\n * |\n */", enter("/**\n * Loads.|\n */", "javascript"));
        assertEquals("  /**\n   * @param a\n   * |", enter("  /**\n   * @param a|", "java"));
        assertEquals("  /**\n   */\n  |", enter("  /**\n   */|", "javascript"));
    }

    /**
     * A {@code * operand} line in code (Google Java Style breaks before the operator) is not a comment body: Enter
     * after it started a {@code * } line (core editor review 2026-11-29, finding 8).
     */
    @Test
    void aMultiplicationContinuationIsNotACommentBody() {
        String typed = enter("int a = w\n        * h|", "java");
        assertEquals(false, typed.contains("h\n        * "), typed);
        typed = enter("/* one */\n        * h|", "java");
        assertEquals(false, typed.contains("h\n        * "), "the comment above is closed: " + typed);
        // still a comment body when the lines above open one
        assertEquals("/*\n * a\n * b\n * |", enter("/*\n * a\n * b|", "java"));
        assertEquals("x();\n  /*\n   * a\n   * |", enter("x();\n  /*\n   * a|", "java"));
    }

    @Test
    void codeAndOtherLanguagesAreLeftAlone() {
        assertEquals("const a = 1;\n|", enter("const a = 1;|", "javascript"));
        assertEquals("// x\n|", enter("// x|", "javascript"));
        assertEquals("x = 1\n|", enter("x = 1|", "python"));
        // A one-line /** … */ comment is closed: plain Enter after it.
        assertEquals("/** done */\n|", enter("/** done */|", "javascript"));
    }
}
