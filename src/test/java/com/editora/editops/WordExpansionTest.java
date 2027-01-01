package com.editora.editops;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WordExpansionTest {

    /** The words offered at the {@code ^} in {@code marked}. */
    private static List<String> at(String marked, boolean dollar, String... others) {
        int caret = marked.indexOf('^');
        String text = marked.replace("^", "");
        int start = WordExpansion.prefixStart(text, caret, dollar);
        return WordExpansion.candidates(text, start, caret, dollar, List.of(others));
    }

    @Test
    void wordsBeforeTheCaretComeFirstTheNearestOfThemFirst() {
        assertEquals(
                List.of("counter", "country", "count2", "counts"),
                at("country counter cou^ count2 country", false, "counter counts account"));
    }

    @Test
    void theWordTheCaretIsInIsNotOffered() {
        assertEquals(List.of(), at("x cou^nt y", false));
        assertEquals(List.of("counted"), at("cou^nt counted", false));
    }

    @Test
    void onlyWholeWordsThatAreLonger() {
        assertEquals(List.of(), at("recount cou cou^", false));
    }

    @Test
    void caseCountsUnlessNothingMatchesSo() {
        assertEquals(List.of("fooBar"), at("FooBaz fooBar foo^", false));
        assertEquals(List.of("FooBaz"), at("FooBaz foo^", false));
    }

    @Test
    void aDollarIsPartOfAWordWhereTheLanguageSaysSo() {
        assertEquals(List.of("$element"), at("$element $el^", true));
        assertEquals(List.of("element"), at("$element $el^", false));
    }

    @Test
    void nothingTypedOffersNothing() {
        assertEquals(List.of(), at("word ^", false));
    }
}
