package com.editora.editor.lsp;

import java.util.List;

import javafx.scene.paint.Color;

import com.editora.text.ColorChoice;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** The colour picker's pure parts: the hex field, and which server form is preselected. */
class ColorPickerPopupTest {

    private static ColorChoice form(String label) {
        return new ColorChoice(label, List.of());
    }

    @Test
    void theHexFieldTakesEveryCssHexForm() {
        assertEquals(Color.rgb(255, 0, 0), ColorPickerPopup.parseHex("#f00"));
        assertEquals(Color.rgb(255, 0, 0), ColorPickerPopup.parseHex("ff0000"));
        assertEquals(Color.rgb(0x12, 0x34, 0x56, 0x78 / 255.0), ColorPickerPopup.parseHex(" #12345678 "));
        assertEquals(Color.rgb(0, 0, 255, 0x88 / 255.0), ColorPickerPopup.parseHex("#00f8"));
        assertNull(ColorPickerPopup.parseHex("#ff00f"), "five digits");
        assertNull(ColorPickerPopup.parseHex("red"));
        assertNull(ColorPickerPopup.parseHex(""));
    }

    @Test
    void theHexFieldShowsAnAlphaOnlyWhenNotOpaque() {
        assertEquals("#ff0000", ColorPickerPopup.toHex(Color.RED));
        assertEquals("#0000ff80", ColorPickerPopup.toHex(Color.rgb(0, 0, 255, 0.5)));
    }

    @Test
    void theFormTheLiteralIsWrittenInIsPreselected() {
        List<ColorChoice> css = List.of(form("rgb(255, 0, 0)"), form("#ff0000"), form("hsl(0, 100%, 50%)"));
        assertEquals(1, ColorPickerPopup.preferred(css, "#f00"));
        assertEquals(0, ColorPickerPopup.preferred(css, "rgba(255, 0, 0, 0.5)"), "rgba() is rgb()'s form");
        assertEquals(2, ColorPickerPopup.preferred(css, "HSL(0 100% 50%)"));
        assertEquals(0, ColorPickerPopup.preferred(css, "red"), "no form matches a name: the server's first");
        assertEquals(0, ColorPickerPopup.preferred(css, "lab(50% 40 59)"));
    }
}
