package com.editora.completion;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** What a language server's ghost-text suggestion shows after the caret, and what accept-word takes of it. */
class InlineSuggestionTest {

    @Test
    void theGhostIsWhatIsNotTypedYet() {
        assertEquals(
                new InlineSuggestion.Ghost("ln(\"hi\");", 0),
                InlineSuggestion.plan("println(\"hi\");", null, "print", "", ""));
        assertEquals(
                new InlineSuggestion.Ghost("return 1;", 0), InlineSuggestion.plan("return 1;", null, "", "", "  "));
    }

    @Test
    void textTypedThatDisagreesDropsIt() {
        assertNull(InlineSuggestion.plan("println()", null, "printf", "", ""));
        assertNull(InlineSuggestion.plan("println()", null, "println()", "", ""), "typed through: nothing left");
    }

    @Test
    void theFilterTextDecidesWhetherItApplies() {
        assertNull(InlineSuggestion.plan("foo()", "bar", "fo", "", ""), "the filter text does not start so");
        assertEquals(new InlineSuggestion.Ghost("o()", 0), InlineSuggestion.plan("foo()", "foo", "fo", "", ""));
    }

    @Test
    void textLeftAfterTheRangeMustBeBlankAndReplacedTextIsCovered() {
        assertNull(InlineSuggestion.plan("a, b)", null, "", "", ")"), "a ) that stays cannot be pushed along");
        assertEquals(new InlineSuggestion.Ghost("a, b)", 1), InlineSuggestion.plan("a, b)", null, "", ")", ""));
        assertNull(InlineSuggestion.plan("x", null, "", "foo", ""), "a rewrite of the rest of the line is not drawn");
        assertNull(InlineSuggestion.plan("x\ny", null, "", "a\nb", ""), "a replaced line break is not drawn");
    }

    @Test
    void severalLinesKeepTheirBreaks() {
        assertEquals(
                new InlineSuggestion.Ghost(" {\n    return 1;\n}", 0),
                InlineSuggestion.plan("int one() {\n    return 1;\n}", null, "int one()", "", ""));
    }

    @Test
    void aSnippetReadsAsItsDefaults() {
        assertEquals(
                "for (int i = 0; i < n; i++) {\n\t\n}",
                new InlineSuggestion("for (int ${1:i} = 0; $1 < ${2:n}; $1++) {\n\t$0\n}", true, null, null, null)
                        .displayText());
        assertEquals("a $1 b", new InlineSuggestion("a $1 b", false, null, null, null).displayText());
    }

    @Test
    void acceptWordTakesOneWordAtATime() {
        assertEquals("println", InlineSuggestion.nextWord("println(\"hi\");"));
        assertEquals("(\"", InlineSuggestion.nextWord("(\"hi\");"));
        assertEquals(" world", InlineSuggestion.nextWord(" world again"));
        assertEquals("\n    ", InlineSuggestion.nextWord("\n    return 1;"));
        assertEquals("", InlineSuggestion.nextWord(""));
    }
}
