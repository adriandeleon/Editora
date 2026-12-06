package com.editora.vim;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Vim's key notation: what {@code <…>} names, how modifiers are written, and back again. */
class VimKeysTest {

    @Test
    void namedKeysAndControlLetters() {
        assertEquals(VimKeys.ESC, VimKeys.named("Esc"));
        assertEquals(VimKeys.ESC, VimKeys.ctrl('['), "<C-[> is <Esc>");
        assertEquals("<C-a>", VimKeys.named("C-a"));
        assertEquals("<C-a>", VimKeys.named("Ctrl-A"), "Ctrl- and upper case read as Vim's <C-a>");
        assertEquals("<F5>", VimKeys.named("f5"));
        assertEquals("<F37>", VimKeys.named("F37"));
        assertNull(VimKeys.named("F38"), "Vim knows F1 to F37");
        assertEquals("<Plug>", VimKeys.named("plug"));
        assertEquals("<SID>", VimKeys.named("sid"));
        assertEquals("<Nop>", VimKeys.named("NOP"));
        assertEquals("<PageUp>", VimKeys.named("pageup"));
        assertEquals("<PageDown>", VimKeys.named("PageDown"));
        assertEquals("<kEnter>", VimKeys.named("kEnter"));
        assertNull(VimKeys.named("nonsense"));
    }

    @Test
    void modifiersAreUpperCaseOnceEachAndAltIsMeta() {
        assertEquals("<M-j>", VimKeys.named("M-j"));
        assertEquals("<M-j>", VimKeys.named("A-j"), "<A-…> is <M-…>");
        assertEquals("<S-Tab>", VimKeys.named("s-tab"));
        assertEquals("<C-S-x>", VimKeys.named("c-s-x"));
        assertEquals("<C-x>", VimKeys.named("c-c-x"), "a modifier is written once");
        assertEquals("<S-F5>", VimKeys.named("s-f5"));
        assertEquals("<D-s>", VimKeys.named("d-s"));
        assertNull(VimKeys.named("c-nonsense"), "a modifier on a name Vim does not know");
    }

    @Test
    void parseReadsNotationAndUnknownNamesAsCharacters() {
        assertEquals(List.of("a", VimKeys.CR, "b"), VimKeys.parse("a<CR>b"));
        assertEquals(List.of("<", "x", ">"), VimKeys.parse("<x>"), "an unknown name: its characters");
        assertEquals(List.of("<"), VimKeys.parse("<lt>"));
        assertEquals(List.of("<", "a"), VimKeys.parse("<a"), "no closing >: characters");
        assertEquals(List.of("<M-j>", "<C-S-x>"), VimKeys.parse("<A-j><c-s-x>"));
        assertEquals(List.of("😀"), VimKeys.parse("😀"), "a code point beyond 16 bits is one key");
    }

    @Test
    void renderWritesKeysBackSoParseReadsThemAgain() {
        List<String> keys = List.of("<", "a", VimKeys.ESC, "<M-j>");
        assertEquals("<lt>a<Esc><M-j>", VimKeys.render(keys));
        assertEquals(keys, VimKeys.parse(VimKeys.render(keys)));
    }

    @Test
    void printableKeysAndTheirCharacters() {
        assertTrue(VimKeys.printable("a"));
        assertTrue(VimKeys.printable("😀"));
        assertFalse(VimKeys.printable(VimKeys.ESC));
        assertEquals('a', VimKeys.charOf("a"));
        assertEquals(-1, VimKeys.charOf(VimKeys.CR));
    }
}
