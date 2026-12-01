package com.editora.editor.debug;

import java.util.List;

import com.editora.editor.debug.InlineValuesOverlay.Piece;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** A language server's inline values on a line are written as the guessed ones are: same limits, same shape. */
class InlineValuesServerAnnotationTest {

    @Test
    void namedValuesAndTextAreJoinedLikeTheGuesses() {
        assertEquals(
                "count: 2  total = 4",
                InlineValuesOverlay.serverAnnotation(List.of(new Piece("count", "2"), new Piece(null, "total = 4"))));
    }

    @Test
    void atMostThreePerLineAndEachValueCapped() {
        String text = InlineValuesOverlay.serverAnnotation(List.of(
                new Piece("a", "x".repeat(100)), new Piece("b", "1\n2"), new Piece("c", "3"), new Piece("d", "4")));
        assertEquals("a: " + "x".repeat(60) + "…  b: 1 2  c: 3  …", text);
    }
}
