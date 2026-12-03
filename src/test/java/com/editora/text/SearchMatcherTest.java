package com.editora.text;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SearchMatcherTest {

    private static int[] m(int s, int e) {
        return new int[] {s, e};
    }

    private static void assertRanges(List<int[]> actual, int[]... expected) {
        assertEquals(expected.length, actual.size(), "match count");
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i][0], actual.get(i)[0], "start " + i);
            assertEquals(expected[i][1], actual.get(i)[1], "end " + i);
        }
    }

    @Test
    void literalFindsAllNonOverlapping() {
        assertRanges(SearchMatcher.matches("a.b.a.b", "a.b", true, false, false), m(0, 3), m(4, 7));
    }

    @Test
    void literalCaseInsensitiveByDefault() {
        assertRanges(SearchMatcher.matches("Foo FOO foo", "foo", false, false, false), m(0, 3), m(4, 7), m(8, 11));
        // case-sensitive only matches the exact case
        assertRanges(SearchMatcher.matches("Foo FOO foo", "foo", true, false, false), m(8, 11));
    }

    @Test
    void wholeWordLiteralRejectsSubstrings() {
        // "cat" appears in "category" and "cat" — whole-word keeps only the standalone one.
        assertRanges(SearchMatcher.matches("cat category cat", "cat", true, false, true), m(0, 3), m(13, 16));
    }

    @Test
    void regexMatchesAndCaseFlag() {
        assertRanges(SearchMatcher.matches("a1 b2 c3", "[a-z][0-9]", true, true, false), m(0, 2), m(3, 5), m(6, 8));
        assertRanges(SearchMatcher.matches("AB ab", "[a-z]+", true, true, false), m(3, 5));
    }

    @Test
    void caseInsensitiveRegexFoldsNonAscii() {
        // Without UNICODE_CASE, CASE_INSENSITIVE only folds ASCII, so "café" wouldn't match "CAFÉ" in regex
        // mode — while the literal path does. Both must agree.
        assertRanges(SearchMatcher.matches("CAFÉ", "café", false, true, false), m(0, 4));
        assertRanges(SearchMatcher.matches("CAFÉ", "café", false, false, false), m(0, 4)); // literal, for parity
    }

    @Test
    void wholeWordLooksOnlyAtTheCharactersOutsideTheMatch() {
        // ripgrep -w's half boundaries: a query whose own edge is punctuation is a whole word wherever it
        // is not glued to a word character.
        assertRanges(SearchMatcher.matches("    @Override\n", "@Override", true, false, true), m(4, 13));
        assertRanges(SearchMatcher.matches("echo $var;", "$var", true, false, true), m(5, 9));
        assertRanges(SearchMatcher.matches(" run() ", "run()", true, false, true), m(1, 6));
        assertRanges(SearchMatcher.matches("x --flag y", "--flag", true, false, true), m(2, 8));
        assertRanges(SearchMatcher.matches("call(foo)", "(foo)", true, false, true)); // glued to "call"
        assertRanges(SearchMatcher.matches("a+foo", "+foo", true, false, true)); // glued to "a", as rg -w
        assertRanges(SearchMatcher.matches("xcat cat", "cat", true, false, true), m(5, 8));
    }

    @Test
    void wholeWordAgreesBetweenLiteralAndRegexMode() {
        for (String[] c : new String[][] {
            {"    @Override\n", "@Override"},
            {"a+foo +foo", "\\+foo"},
            {"un café noir, cafés", "café"},
            {"café", "caf"},
        }) {
            String literal = c[1].replace("\\", "");
            assertRanges(
                    SearchMatcher.matches(c[0], c[1], true, true, true),
                    SearchMatcher.matches(c[0], literal, true, false, true).toArray(int[][]::new));
        }
        // Non-ASCII letters are word characters in regex mode too (\b is ASCII-only on current JDKs).
        assertRanges(SearchMatcher.matches("un café noir, cafés", "café", true, true, true), m(3, 7));
        assertRanges(SearchMatcher.matches("café", "caf", true, true, true));
    }

    @Test
    void lineOrientedRegexMatchesAnEmptyLine() {
        // One line at a time, as multi-file search hands them in: an empty line is still a line.
        for (String blank : new String[] {"^$", "^", "^\\s*$", "$"}) {
            assertRanges(SearchMatcher.matches("", blank, true, true, false), m(0, 0));
            assertTrue(
                    SearchMatcher.compileRegex(blank, true, false).matcher("").find(), blank);
        }
        // …while the whole-document pattern still anchors at every line.
        assertTrue(SearchMatcher.compileDocumentRegex("^b", true, false)
                .matcher("a\nb")
                .find());
        assertTrue(
                !SearchMatcher.compileRegex("^b", true, false).matcher("a\nb").find());
    }

    @Test
    void regexThatOverflowsTheStackIsAbandonedNotThrown() {
        // java.util.regex recurses once per repetition of an alternation group.
        String text = "/*" + "x".repeat(400_000) + "*/";
        SearchMatcher.Result r = SearchMatcher.search(text, "/\\*(.|\\n)*?\\*/", true, true, false);
        assertTrue(!r.complete(), "the search reports that it was abandoned");
        assertTrue(SearchMatcher.matches(text, "/\\*(.|\\n)*?\\*/", true, true, false)
                .isEmpty());
        assertTrue(SearchMatcher.search("/* x */", "/\\*(.|\\n)*?\\*/", true, true, false)
                .complete());
    }

    @Test
    void regexWholeWordWraps() {
        // \b(?:in)\b must not match "inside"
        assertRanges(SearchMatcher.matches("in inside in", "in", true, true, true), m(0, 2), m(10, 12));
    }

    @Test
    void regexLineAnchorsMatchAtEveryLine() {
        String text = "import a;\nimport b;\n\nclass C {}\n";
        // ^ and $ are per-line anchors in a whole-document search, not just the document's two ends.
        assertRanges(SearchMatcher.matches(text, "^import", true, true, false), m(0, 6), m(10, 16));
        assertRanges(SearchMatcher.matches(text, ";$", true, true, false), m(8, 9), m(18, 19));
        assertRanges(SearchMatcher.matches(text, "^$", true, true, false), m(20, 20)); // the one blank line
        // A single line (what the line-oriented multi-file search hands in) is unaffected by the flag.
        assertRanges(SearchMatcher.matches("import a;", "^import|;$", true, true, false), m(0, 6), m(8, 9));
    }

    @Test
    void zeroWidthRegexDoesNotLoopForever() {
        // a pattern that can match empty must still terminate and advance
        List<int[]> r = SearchMatcher.matches("abc", "x*", true, true, false);
        assertTrue(r.size() <= 4, "terminates: " + r.size());
    }

    @Test
    void emptyOrNullQueryYieldsNothing() {
        assertTrue(SearchMatcher.matches("abc", "", false, false, false).isEmpty());
        assertTrue(SearchMatcher.matches("abc", null, false, false, false).isEmpty());
        assertTrue(SearchMatcher.matches(null, "a", false, false, false).isEmpty());
    }

    @Test
    void badRegexReturnsEmptyAndIsReported() {
        assertTrue(SearchMatcher.matches("abc", "(", false, true, false).isEmpty());
        assertNotNull(SearchMatcher.regexError("("));
        assertNull(SearchMatcher.regexError("[a-z]+"));
    }

    @Test
    void nextIndexWrapsBothWays() {
        List<int[]> ms = List.of(m(2, 4), m(10, 12), m(20, 22));
        assertEquals(1, SearchMatcher.nextIndex(ms, 5, true)); // first start >= 5
        assertEquals(0, SearchMatcher.nextIndex(ms, 30, true)); // wrap forward
        assertEquals(0, SearchMatcher.nextIndex(ms, 10, false)); // last start < 10
        assertEquals(2, SearchMatcher.nextIndex(ms, 0, false)); // wrap backward
        assertEquals(-1, SearchMatcher.nextIndex(List.of(), 0, true));
    }

    @Test
    void indexAtFindsContainingMatch() {
        List<int[]> ms = List.of(m(2, 4), m(10, 12));
        assertEquals(0, SearchMatcher.indexAt(ms, 3));
        assertEquals(1, SearchMatcher.indexAt(ms, 10));
        assertEquals(-1, SearchMatcher.indexAt(ms, 6));
    }

    // A pattern + input that catastrophically backtracks on this JDK: `(.*a){30}` over 30 'a's runs ~9 s
    // unbounded (`{32}` ~38 s), which is a total UI freeze since the find bar matches on the FX thread.
    private static final String EVIL_RE = "(.*a){30}";
    private static final String EVIL_IN = "a".repeat(30);

    @Test
    void aPathologicalRegexIsAbandonedRatherThanHangingForever() {
        // java.util.regex has no timeout and the pattern is VALID, so regexError() doesn't catch it — it used
        // to spin ~9 s (much longer as the input grows) on the FX thread. The default budget must bound it.
        // Told apart by the answer, not by timing it: a search that ran to the end (~9 s) would be complete.
        SearchMatcher.Result out = SearchMatcher.search(EVIL_IN, EVIL_RE, true, true, false);
        assertFalse(out.complete(), "the runaway match is abandoned at the budget, and says so");
        assertNotNull(out.matches()); // returned at all — that's the point
    }

    @Test
    void aTinyBudgetBoundsItAlmostImmediately() {
        // A 1 ms budget aborts the same catastrophic match right away — proves the deadline actually fires,
        // not that the input happened to be tractable.
        SearchMatcher.Result out =
                SearchMatcher.regexSearch(EVIL_IN, EVIL_RE, true, false, 1_000_000L, Integer.MAX_VALUE); // 1 ms
        assertFalse(out.complete(), "abandoned by the tiny budget");
        assertNotNull(out.matches());
    }

    @Test
    void ordinaryRegexSearchStillWorks() {
        // The bounding must not change normal results.
        List<int[]> out = SearchMatcher.matches("foo bar foo", "foo", true, true, false);
        assertEquals(2, out.size());
        assertEquals(0, out.get(0)[0]);
        assertEquals(8, out.get(1)[0]);
    }

    /**
     * A combining mark belongs to its letter's word: whole-word {@code cafe} matched inside a decomposed
     * {@code café}, literally and by regex alike (core editor review 2026-11-29, finding 24). A letter past the BMP
     * is a word character too.
     */
    @Test
    void aCombiningMarkIsPartOfItsWord() {
        String text = "cafe\u0301 and cafe";
        for (boolean regex : new boolean[] {false, true}) {
            List<int[]> m = SearchMatcher.matches(text, "cafe", false, regex, true);
            assertEquals(1, m.size(), "regex " + regex);
            assertEquals(text.lastIndexOf("cafe"), m.get(0)[0]);
        }
        String astral = "x\uD835\uDC00y x";
        assertEquals(1, SearchMatcher.matches(astral, "x", false, false, true).size(), "𝐀 is a letter");
        assertEquals(1, SearchMatcher.matches(astral, "x", false, true, true).size());
    }
}
