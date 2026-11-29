package com.editora.editor.search;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import com.editora.editor.search.QueryReplace.Match;
import com.editora.editor.search.QueryReplace.Spec;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Unit tests for the pure query-replace kernel (no toolkit). */
class QueryReplaceTest {

    private static Spec literal(String q, String r) {
        return new Spec(q, r, false, false, false, false);
    }

    private static Spec regex(String q, String r) {
        return new Spec(q, r, false, true, false, false);
    }

    private static Match found(Optional<Match> m) {
        assertTrue(m.isPresent(), "expected a match");
        return m.get();
    }

    // --- literal ---------------------------------------------------------------------------------

    @Test
    void findsTheFirstMatchAtOrAfterTheOffset() {
        Match m = found(QueryReplace.next("foo bar foo", 0, literal("foo", "X")));
        assertEquals(0, m.start());
        assertEquals(3, m.end());
        assertEquals("X", m.replacement());
    }

    @Test
    void searchesForwardFromTheGivenOffsetNotTheStart() {
        Match m = found(QueryReplace.next("foo bar foo", 3, literal("foo", "X")));
        assertEquals(8, m.start(), "the first foo is behind the search point");
    }

    @Test
    void returnsEmptyWhenNothingRemains() {
        assertTrue(QueryReplace.next("foo", 3, literal("foo", "X")).isEmpty());
        assertTrue(QueryReplace.next("abc", 0, literal("z", "X")).isEmpty());
    }

    @Test
    void literalIsCaseInsensitiveByDefault() {
        Match m = found(QueryReplace.next("FOO", 0, literal("foo", "bar")));
        assertEquals("bar", m.replacement(), "the replacement is inserted verbatim without preserve-case");
    }

    @Test
    void emptyOrNullQueryFindsNothing() {
        assertTrue(QueryReplace.next("abc", 0, literal("", "X")).isEmpty());
        assertTrue(QueryReplace.next("abc", 0, new Spec(null, "X", false, false, false, false))
                .isEmpty());
        assertTrue(QueryReplace.next(null, 0, literal("a", "X")).isEmpty());
    }

    // --- preserve case ---------------------------------------------------------------------------

    @Test
    void preserveCaseRecasesTheReplacementToTheMatch() {
        Spec s = new Spec("foo", "bar", false, false, false, true);
        assertEquals("BAR", found(QueryReplace.next("FOO", 0, s)).replacement());
        assertEquals("Bar", found(QueryReplace.next("Foo", 0, s)).replacement());
        assertEquals("bar", found(QueryReplace.next("foo", 0, s)).replacement());
    }

    // --- regex -----------------------------------------------------------------------------------

    @Test
    void regexExpandsGroupReferences() {
        Match m = found(QueryReplace.next("2026-07-23", 0, regex("(\\d+)-(\\d+)", "$2/$1")));
        assertEquals("07/2026", m.replacement());
    }

    @Test
    void regexHonoursSurroundingContextViaLookbehind() {
        // The lookbehind can only match against the full text, not the matched substring in isolation.
        Match m = found(QueryReplace.next("$5 and 5", 0, regex("(?<=\\$)\\d", "N")));
        assertEquals(1, m.start(), "only the digit after the dollar sign matches");
        assertEquals("N", m.replacement());
    }

    @Test
    void aBadGroupReferenceThrowsRatherThanCorruptingTheEdit() {
        assertThrows(RuntimeException.class, () -> QueryReplace.next("abc", 0, regex("(a)", "$9")));
    }

    @Test
    void regexPreserveCaseRecasesTheExpandedText() {
        Spec s = new Spec("(name)", "$1_field", false, true, false, true);
        assertEquals("NAME_FIELD", found(QueryReplace.next("NAME", 0, s)).replacement());
    }

    // --- planRemaining ---------------------------------------------------------------------------

    @Test
    void planRemainingResolvesEveryMatchAgainstTheOriginalText() {
        List<Match> plan = QueryReplace.planRemaining("a a a", 0, literal("a", "bb"));
        assertEquals(3, plan.size());
        assertEquals(List.of(0, 2, 4), plan.stream().map(Match::start).toList(), "offsets are original, not shifted");
        assertTrue(plan.stream().allMatch(m -> m.replacement().equals("bb")));
    }

    @Test
    void regexLineAnchorsApplyToEveryLine() {
        List<Match> plan = QueryReplace.planRemaining("import a;\nimport b;\n", 0, regex("^import", "use"));
        assertEquals(2, plan.size(), "^ anchors at each line, not only at the document start");
        assertEquals(10, plan.get(1).start());
    }

    @Test
    void planRemainingStartsFromTheOffset() {
        assertEquals(
                1, QueryReplace.planRemaining("a a a", 1, literal("a", "b")).size() - 1);
    }

    @Test
    void planRemainingDoesNotLoopOnAZeroWidthMatch() {
        // "x*" matches empty between characters; without a step this would never terminate.
        List<Match> plan = QueryReplace.planRemaining("abc", 0, regex("x*", "-"));
        assertEquals(4, plan.size(), "one empty match at each of the 4 positions in a 3-char string");
    }

    @Test
    void planRemainingIsLinearInTheNumberOfMatches() {
        // 40,000 matches: one pass takes milliseconds; a rescan per match took over a minute.
        String text = "x = foo(1);\n".repeat(40_000);
        for (Spec spec : List.of(literal("foo", "bar"), regex("fo+", "bar"))) {
            List<Match> plan = Assertions.assertTimeoutPreemptively(
                    Duration.ofSeconds(10), () -> QueryReplace.planRemaining(text, 0, spec));
            assertEquals(40_000, plan.size());
            assertEquals(new Match(12 * 39_999 + 4, 12 * 39_999 + 7, "bar"), plan.get(39_999));
        }
    }

    @Test
    void planRemainingExpandsGroupsForEveryMatch() {
        List<Match> plan = QueryReplace.planRemaining("k1=v1 k2=v2 k3=v3", 3, regex("(\\w+)=(\\w+)", "$2:$1"));
        assertEquals(List.of(new Match(6, 11, "v2:k2"), new Match(12, 17, "v3:k3")), plan);
    }

    // --- resuming after an action -----------------------------------------------------------------

    /** Answers "y" to every prompt, as the interactive session does, and returns the resulting text. */
    private static String replaceEach(String text, Spec spec) {
        int from = 0;
        for (int guard = 0; guard < 1000; guard++) {
            Optional<Match> next = QueryReplace.next(text, from, spec);
            if (next.isEmpty()) {
                return text;
            }
            Match m = next.get();
            text = text.substring(0, m.start()) + m.replacement() + text.substring(m.end());
            from = QueryReplace.afterReplace(m);
        }
        throw new AssertionError("the session never ran out of matches: " + text);
    }

    @Test
    void resumesRightAfterTheInsertedText() {
        assertEquals(15, QueryReplace.afterReplace(new Match(10, 13, "hello")));
        assertEquals(13, QueryReplace.afterSkip(new Match(10, 13, "hello")));
    }

    @Test
    void anEmptyReplacementDoesNotSkipTheAdjacentMatch() {
        assertEquals(10, QueryReplace.afterReplace(new Match(10, 11, "")), "the next match may start right here");
        assertEquals("ab", replaceEach("a,,,,b", literal(",", "")));
        assertEquals("bold and ", replaceEach("**bold** and ****", literal("*", "")));
    }

    @Test
    void aZeroWidthMatchIsOfferedOncePerPosition() {
        assertEquals(6, QueryReplace.afterSkip(new Match(5, 5, "")), "a skipped zero-width match steps forward");
        assertEquals(7, QueryReplace.afterReplace(new Match(5, 5, ";")), "past the insertion and one further");
        assertEquals("one;\ntwo;\nthree;", replaceEach("one\ntwo\nthree", regex("$", ";")));
        assertEquals("Xfoo Xfoo", replaceEach("foo foo", regex("(?=foo)", "X")));
        // …which is what "replace all the rest" produces for the same request.
        assertEquals(
                3,
                QueryReplace.planRemaining("one\ntwo\nthree", 0, regex("$", ";"))
                        .size());
    }

    @Test
    void nothingIsFoundPastTheEndOfTheText() {
        assertTrue(QueryReplace.next("abc", 4, regex("$", ";")).isEmpty());
        assertTrue(QueryReplace.planRemaining("abc", 4, regex("$", ";")).isEmpty());
    }

    @Test
    void aRegexThatOverflowsTheStackFindsNothingInsteadOfThrowing() {
        String text = "/*" + "x".repeat(400_000) + "*/";
        assertTrue(QueryReplace.next(text, 0, regex("/\\*(.|\\n)*?\\*/", "")).isEmpty());
        assertTrue(QueryReplace.planRemaining(text, 0, regex("/\\*(.|\\n)*?\\*/", ""))
                .isEmpty());
    }

    /**
     * A skip lines the next literal match up as the Find bar does: from the offset, not one character before it.
     * {@code aa} in {@code aaaaa} after skipping {@code [0,2]} offered {@code [3,5]} (core editor review 2026-11-29,
     * finding 10).
     */
    @Test
    void aSkipFindsTheNextMatchFromTheOffsetInPiecesToo() {
        String text = "aaaaa";
        QueryReplace.Source doc = QueryReplace.Source.of(text::length, text::substring);
        Match second = found(QueryReplace.nextIn(doc, 2, literal("aa", "b")));
        assertEquals(List.of(2, 4), List.of(second.start(), second.end()));
        Match whole = found(QueryReplace.next(text, 2, literal("aa", "b")));
        assertEquals(List.of(whole.start(), whole.end()), List.of(second.start(), second.end()));

        String spaces = "      x";
        QueryReplace.Source doc2 = QueryReplace.Source.of(spaces::length, spaces::substring);
        Match pair = found(QueryReplace.nextIn(doc2, 2, literal("  ", " ")));
        assertEquals(List.of(2, 4), List.of(pair.start(), pair.end()));
        // whole word still sees the character before the offset
        String words = "xfoo foo";
        QueryReplace.Source doc3 = QueryReplace.Source.of(words::length, words::substring);
        Match word = found(QueryReplace.nextIn(doc3, 1, new Spec("foo", "b", false, false, true, false)));
        assertEquals(5, word.start());
    }

    /**
     * In regex mode {@code \n} and {@code \t} in the replacement are a newline and a tab, as in VS Code and
     * IntelliJ; they came out as the letters (core editor review 2026-11-29, finding 11).
     */
    @Test
    void aRegexReplacementWritesNewlinesAndTabs() {
        assertEquals(
                ",\n", found(QueryReplace.next("a, b", 0, regex(", ", ",\\n"))).replacement());
        String text = "a, b";
        QueryReplace.Source doc = QueryReplace.Source.of(text::length, text::substring);
        assertEquals(
                "\t-\n",
                found(QueryReplace.nextIn(doc, 0, regex(", ", "\\t-\\n"))).replacement());
        assertEquals(
                "\\n$", found(QueryReplace.next("x", 0, regex("x", "\\\\n\\$"))).replacement());
        assertEquals(
                ",\n",
                QueryReplace.planRemaining("a, b", 0, regex(", ", ",\\n"))
                        .getFirst()
                        .replacement());
        assertEquals(
                ",\\n",
                found(QueryReplace.next("a, b", 0, literal(", ", ",\\n"))).replacement(),
                "literal");
    }
}
