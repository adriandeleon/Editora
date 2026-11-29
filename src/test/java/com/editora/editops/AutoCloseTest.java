package com.editora.editops;

import com.editora.editops.AutoClose.Action;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Unit tests for the pure auto-close decision logic. */
class AutoCloseTest {

    private static Action act(char typed, char prev, char next, boolean sel) {
        return AutoClose.decide(typed, prev, next, sel).action();
    }

    @Test
    void closerForMapping() {
        assertEquals(')', AutoClose.closerFor('('));
        assertEquals(']', AutoClose.closerFor('['));
        assertEquals('}', AutoClose.closerFor('{'));
        assertEquals('"', AutoClose.closerFor('"'));
        assertEquals('`', AutoClose.closerFor('`'));
        assertEquals(0, AutoClose.closerFor('a'));
    }

    @Test
    void openerInsertsPair() {
        AutoClose.Decision d = AutoClose.decide('(', ' ', ' ', false);
        assertEquals(Action.INSERT_PAIR, d.action());
        assertEquals(')', d.closer());
        assertEquals(Action.INSERT_PAIR, act('{', (char) 0, (char) 0, false));
    }

    @Test
    void openerOrQuoteWrapsSelection() {
        assertEquals(Action.WRAP_SELECTION, act('(', 'x', 'y', true));
        assertEquals(Action.WRAP_SELECTION, act('"', 'x', 'y', true));
    }

    @Test
    void typeOverExistingCloserOrQuote() {
        assertEquals(Action.SKIP_OVER, act(')', 'x', ')', false));
        assertEquals(Action.SKIP_OVER, act('"', 'x', '"', false));
        assertEquals(Action.NONE, act(')', 'x', 'y', false)); // plain closer, normal insert
    }

    @Test
    void closerDoesNotSkipOverWithSelection() {
        // With a selection, a typed closer must NOT skip-over (that silently dropped the selection);
        // it falls through to NONE so RichTextFX replaces the selection normally.
        assertEquals(Action.NONE, act('}', 'b', '}', true));
        assertEquals(Action.NONE, act(')', 'x', ')', true));
        // A quote with a selection still wraps it (the wrap branch runs before skip-over).
        assertEquals(Action.WRAP_SELECTION, act('"', 'b', '"', true));
    }

    @Test
    void quotePairingHeuristics() {
        assertEquals(Action.INSERT_PAIR, act('"', ' ', ' ', false)); // open space → pair
        assertEquals(Action.INSERT_PAIR, act('"', '(', (char) 0, false));
        assertEquals(Action.NONE, act('\'', 'n', ' ', false)); // don't  → no pair
        assertEquals(Action.NONE, act('"', 'x', ' ', false)); // after a word char
        assertEquals(Action.NONE, act('"', ' ', 'x', false)); // before a word char
        assertEquals(Action.NONE, act('"', '"', ' ', false)); // after another quote
    }

    @Test
    void emptyPairDetection() {
        assertTrue(AutoClose.isEmptyPair('(', ')'));
        assertTrue(AutoClose.isEmptyPair('"', '"'));
        assertFalse(AutoClose.isEmptyPair('(', ']'));
        assertFalse(AutoClose.isEmptyPair('a', 'b'));
    }

    @Test
    void aQuoteInsideALiteralIsNotPairedButBracketsAndTypeOverStillWork() {
        assertEquals(
                Action.NONE,
                AutoClose.decide('"', "const r = /['", '\'', false, "javascript", true)
                        .action());
        assertEquals(
                Action.NONE,
                AutoClose.decide('\'', "// it is ", (char) 0, false, "javascript", true)
                        .action());
        assertEquals(
                Action.INSERT_PAIR,
                AutoClose.decide('(', "'a ", '\'', false, "javascript", true).action());
        assertEquals(
                Action.SKIP_OVER,
                AutoClose.decide('\'', "'abc", '\'', false, "javascript", true).action());
        assertEquals(
                Action.WRAP_SELECTION,
                AutoClose.decide('"', "'", 'x', true, "javascript", true).action());
        assertEquals(
                Action.INSERT_PAIR,
                AutoClose.decide('"', "x = ", (char) 0, false, "javascript", false)
                        .action());
    }

    /** Clojure's ' and backtick are the quote reader macros: they never pair, nor wrap a selection. */
    @Test
    void clojureQuotesDoNotPair() {
        assertEquals(
                Action.NONE,
                AutoClose.decide('\'', "(map ", '[', false, "clojure").action());
        assertEquals(
                Action.NONE,
                AutoClose.decide('`', "(defmacro m [] ", ')', false, "clojure").action());
        assertEquals(
                Action.NONE, AutoClose.decide('\'', "", 'x', true, "clojure").action());
        assertEquals(
                Action.INSERT_PAIR,
                AutoClose.decide('"', "(str ", ')', false, "clojure").action());
        assertEquals(
                Action.INSERT_PAIR,
                AutoClose.decide('(', "", (char) 0, false, "clojure").action());
        assertEquals(
                Action.INSERT_PAIR,
                AutoClose.decide('\'', "val c = ", (char) 0, false, "scala").action());
    }

    /** Dart: triple quotes open multi-line strings, r'' is a raw string, and a backtick is no string. */
    @Test
    void dartQuotes() {
        assertEquals(
                Action.INSERT_TRIPLE,
                AutoClose.decide('\'', "var s = ''", (char) 0, false, "dart").action());
        assertEquals(
                Action.INSERT_TRIPLE,
                AutoClose.decide('"', "var s = \"\"", (char) 0, false, "dart").action());
        assertEquals(
                Action.INSERT_PAIR,
                AutoClose.decide('\'', "var p = r", (char) 0, false, "dart").action());
        assertEquals(
                Action.NONE,
                AutoClose.decide('\'', "var p = bar", (char) 0, false, "dart").action());
        assertEquals(
                Action.NONE,
                AutoClose.decide('`', "var s = ", (char) 0, false, "dart").action());
        assertEquals(
                Action.INSERT_PAIR,
                AutoClose.decide('\'', "var s = ", (char) 0, false, "dart").action());
    }

    /** Elixir: triple quotes open heredocs, ?" is a character, a sigil's quote pairs, and a backtick is no string. */
    @Test
    void elixirQuotes() {
        assertEquals(
                Action.INSERT_TRIPLE,
                AutoClose.decide('"', "  @doc \"\"", (char) 0, false, "elixir").action());
        assertEquals(
                Action.NONE,
                AutoClose.decide('"', "c = ?", (char) 0, false, "elixir").action());
        assertEquals(
                Action.INSERT_PAIR,
                AutoClose.decide('"', "r = ~r", (char) 0, false, "elixir").action());
        assertEquals(
                Action.NONE,
                AutoClose.decide('"', "x = bar", (char) 0, false, "elixir").action());
        assertEquals(
                Action.NONE,
                AutoClose.decide('`', "x = ", (char) 0, false, "elixir").action());
        assertEquals(
                Action.INSERT_PAIR,
                AutoClose.decide('\'', "x = ", (char) 0, false, "elixir").action());
    }

    @Test
    void aBracketPairsOnlyWhereItsCloserCanSit() {
        assertEquals(Action.NONE, act('(', ' ', 'f', false), "before a word: `(` wraps it, no `()foo`");
        assertEquals(Action.NONE, act('[', '=', '1', false), "before a number");
        assertEquals(Action.INSERT_PAIR, act('(', 'f', (char) 0, false), "at the end");
        assertEquals(Action.INSERT_PAIR, act('(', 'f', '\n', false), "at a line end");
        assertEquals(Action.INSERT_PAIR, act('(', 'f', ' ', false), "before a space");
        assertEquals(Action.INSERT_PAIR, act('(', '(', ')', false), "inside another pair");
        assertEquals(Action.INSERT_PAIR, act('[', 'a', ';', false), "before a separator");
        assertEquals(Action.WRAP_SELECTION, act('(', ' ', 'f', true), "a selection is still wrapped");
    }

    /**
     * Rust's {@code '} is a lifetime far more often than a char literal: it never pairs (VS Code's Rust rules), so
     * {@code fn f<'a>} and {@code &'static} come out as typed (core editor review 2026-11-29, finding 9).
     */
    @Test
    void aRustQuoteIsALifetimeAndDoesNotPair() {
        assertEquals(
                Action.NONE, AutoClose.decide('\'', "fn f<", '>', false, "rust").action());
        assertEquals(
                Action.NONE,
                AutoClose.decide('\'', "let s: &", (char) 0, false, "rust").action());
        assertEquals(
                Action.NONE,
                AutoClose.decide('\'', "let c = ", (char) 0, false, "rust").action());
        assertEquals(
                Action.INSERT_PAIR,
                AutoClose.decide('"', "let s = ", (char) 0, false, "rust").action());
        assertEquals(
                Action.WRAP_SELECTION,
                AutoClose.decide('\'', "x", 'y', true, "rust").action(),
                "a selection is still wrapped");
    }

    /**
     * A quote steps over the next one only when it closes the string being typed: before {@code "bar"} it is typed
     * in (core editor review 2026-11-29, finding 19).
     */
    @Test
    void aQuoteStepsOverOnlyTheQuoteThatClosesItsString() {
        assertEquals(
                Action.NONE, AutoClose.decide('"', "foo(", '"', false, "java").action(), "foo(|\"bar\")");
        assertEquals(
                Action.SKIP_OVER,
                AutoClose.decide('"', "foo(\"bar", '"', false, "java").action());
        assertEquals(
                Action.SKIP_OVER,
                AutoClose.decide('"', "x = \"", '"', false, "java").action(),
                "\"|\" pair");
        assertEquals(
                Action.SKIP_OVER,
                AutoClose.decide('"', "x = \"a\\\"b", '"', false, "java").action(),
                "an escaped quote does not end the string");
        assertEquals(
                Action.NONE, AutoClose.decide('\'', "f(", '\'', false, "python").action());
        assertTrue(AutoClose.insideString("s = 'it", '\''));
        assertFalse(AutoClose.insideString("s = 'it' + ", '\''));
        assertTrue(AutoClose.insideString("s = \"\"\"a\"", '"'), "inside a triple quote, closing it");
        assertFalse(AutoClose.insideString("s = \"\"\"a\"\"\" + ", '"'));
    }
}
