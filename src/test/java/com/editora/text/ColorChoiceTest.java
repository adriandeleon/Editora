package com.editora.text;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Without a server form, a hex literal is rewritten in its own form. */
class ColorChoiceTest {

    private static ColorSwatch picked(int r, int g, int b, int a) {
        return new ColorSwatch(2, 9, r / 255.0, g / 255.0, b / 255.0, a / 255.0, 2, 16);
    }

    private static String written(String literal, ColorSwatch picked) {
        ColorChoice c = ColorChoice.sameHexForm(literal, picked);
        return c == null ? null : c.label();
    }

    @Test
    void theLiteralsOwnLengthAndCaseAreKept() {
        assertEquals("#00ff00", written("#ff0000", picked(0, 255, 0, 255)));
        assertEquals("#0f0", written("#f00", picked(0, 255, 0, 255)), "short stays short when it fits");
        assertEquals("#123456", written("#f00", picked(0x12, 0x34, 0x56, 255)), "short grows when it does not");
        assertEquals("#00FF00", written("#FF0000", picked(0, 255, 0, 255)), "upper case stays");
        assertEquals("#00ff0080", written("#ff0000", picked(0, 255, 0, 128)), "an alpha added when not opaque");
        assertEquals("#00ff00ff", written("#ff0000ff", picked(0, 255, 0, 255)), "an alpha the literal had stays");
        assertEquals("#0f08", written("#f00f", picked(0, 255, 0, 0x88)));
    }

    @Test
    void theEditReplacesTheWholeLiteral() {
        ColorChoice c = ColorChoice.sameHexForm("#ff0000", picked(0, 0, 255, 255));
        assertEquals(List.of(new LspTextEdit(2, 9, 2, 16, "#0000ff")), c.edits());
    }

    @Test
    void anythingButHexHasNoOwnForm() {
        assertNull(written("red", picked(0, 0, 255, 255)));
        assertNull(written("rgb(255, 0, 0)", picked(0, 0, 255, 255)));
        assertEquals("#00ff", written("#ff00", picked(0, 0, 255, 255)), "four digits is #rgba");
        assertNull(written("#ff000", picked(0, 0, 255, 255)), "five digits is none");
        assertNull(written("Color.RED", picked(0, 0, 255, 255)));
    }
}
