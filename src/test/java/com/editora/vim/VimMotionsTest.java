package com.editora.vim;

import org.junit.jupiter.api.Test;

import static com.editora.vim.VimEngineTest.vim;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Word, sentence, paragraph, bracket and character motions with counts and at the buffer's ends, and the word,
 * sentence, paragraph and bracket objects at their edges, as Vim 9 moves and selects ({@code -u NONE}).
 */
class VimMotionsTest {

    @Test
    void wordMotionsCountEmptyLinesAsWordsAndStopAtTheEnds() {
        assertEquals("a b\n\n|c d", vim("|a b\n\nc d", "3w"), "an empty line is a word");
        assertEquals("a b\n\nc |d", vim("|a b\n\nc d", "5w"), "past the last word: the end");
        assertEquals("a |b\n\nc d", vim("a b\n\nc |d", "3b"));
        assertEquals("|a b\n\nc d", vim("a b\n\nc |d", "9b"));
        assertEquals("ab c|d", vim("|ab cd", "9e"));
        assertEquals("a|b cd\n\nef", vim("ab cd\n\n|ef", "3ge"), "ge stops on an empty line");
        assertEquals("|ab", vim("|ab", "9ge"));
    }

    @Test
    void sentencesAndParagraphs() {
        assertEquals("One. |Two! Three? Four.", vim("|One. Two! Three? Four.", ")"));
        assertEquals("One. Two! Three? |Four.", vim("|One. Two! Three? Four.", "3)"));
        assertEquals("One. |Two! Three? Four.", vim("One. Two! |Three? Four.", "("));
        assertEquals("One. |Two! Three? Four.", vim("One. Two! Three? |Four.", "2("));
        assertEquals("a\nb\n|\nc\nd\n\ne", vim("|a\nb\n\nc\nd\n\ne", "}"));
        assertEquals("a\nb\n\nc\nd\n|\ne", vim("|a\nb\n\nc\nd\n\ne", "2}"));
        assertEquals("a\nb\n\nc\nd\n|\ne", vim("a\nb\n\nc\nd\n\n|e", "{"));
        assertEquals("a\nb\n|\nc\nd\n\ne", vim("a\nb\n\nc\nd\n\n|e", "2{"));
    }

    @Test
    void percentFindsTheNextBracketOnTheLine() {
        assertEquals("x (a [b] c|)", vim("|x (a [b] c)", "%"));
        assertEquals("x |(a [b] c)", vim("x (a [b] |c)", "%"));
        assertEquals("|no brackets", vim("|no brackets", "%"));
    }

    @Test
    void characterSearchesRepeatAndSkipAnAdjacentTarget() {
        assertEquals("a,b,c|,d", vim("|a,b,c,d", "f,;;"));
        assertEquals("a|,b,c,d", vim("|a,b,c,d", "f,;,"));
        assertEquals("a|,,b", vim("|a,,b", "t,;"), "; after t skips the comma it stands before");
        assertEquals("a,b,|c,d", vim("a,b,c,|d", "T,;"));
        assertEquals("|abc", vim("|abc", "fz"));
    }

    @Test
    void wordSentenceParagraphAndBracketObjectsAtTheirEdges() {
        assertEquals("|d e", vim("|a b c d e", "d3aw"));
        assertEquals("a |c", vim("a |b c", "daw"));
        assertEquals("a |b", vim("a b |c", "daw"), "the last word takes the space before it");
        assertEquals("|Two. Three.", vim("|One. Two. Three.", "das"));
        assertEquals("One. | Three.", vim("One. |Two. Three.", "dis"));
        assertEquals("|a", vim("a\n\n|b\nc", "dap"), "no blank after: the blank before goes");
        assertEquals("a\n|", vim("a\n\n|b\nc\n\n", "dap"));
        assertEquals("f(\n|)", vim("f(\n  |a\n)", "di("), "inner lines of a block on lines of its own");
        assertEquals("|f", vim("f(\n  |a\n)", "da("));
    }

    @Test
    void registersOfTheLastInsertCommandAndSearch() {
        assertEquals("x|xabc", vim("|abc", "ix<Esc>\".p"));
        assertEquals("as/b/B|/Bc", vim("|abc", ":s/b/B/<CR>\":p"));
        assertEquals("a|bbc", vim("|abc", "/b<CR>\"/P"));
        assertEquals("a|abc", vim("|abc", "yy\"Ayl\"ap"), "\"A on an empty register sets it");
    }
}
