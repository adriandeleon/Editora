package com.editora.editor;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Where AceJump's word mode (Vim easymotion's {@code w}) puts its labels on a line. */
class AceJumpWordStartsTest {

    @Test
    void aWordStartsAfterAnythingThatIsNoWordCharacter() {
        assertEquals(List.of(0, 4, 10, 14), AceJumpOverlay.wordStarts("int x_y = foo(bar);"));
        assertEquals(List.of(2, 6), AceJumpOverlay.wordStarts("  ab  cd  "));
        assertEquals(List.of(), AceJumpOverlay.wordStarts("  -- // "));
        assertEquals(List.of(0, 3), AceJumpOverlay.wordStarts("ñu éx"), "letters of any script");
    }
}
