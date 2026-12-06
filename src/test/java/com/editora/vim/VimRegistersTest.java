package com.editora.vim;

import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Where yanks and deletes go, as Vim's registers: named, append, numbered, small delete, clipboard, black hole. */
class VimRegistersTest {

    private final AtomicReference<String> clipboard = new AtomicReference<>("");

    private VimRegisters registers() {
        VimRegisters r = new VimRegisters();
        r.setClipboard(clipboard::get, clipboard::set);
        return r;
    }

    @Test
    void namesThatAreRegistersAndOnesThatCanBeWritten() {
        assertTrue(VimRegisters.valid('a'));
        assertTrue(VimRegisters.valid('.'));
        assertTrue(VimRegisters.valid(':'));
        assertFalse(VimRegisters.valid('!'));
        assertFalse(VimRegisters.valid('é'));
        assertTrue(VimRegisters.writable('A'));
        assertTrue(VimRegisters.writable('5'));
        assertTrue(VimRegisters.writable('_'));
        assertFalse(VimRegisters.writable('.'), "read-only: what was last inserted");
        assertFalse(VimRegisters.writable(':'));
    }

    @Test
    void theClipboardRegistersReadAndWriteTheSystemClipboard() {
        VimRegisters r = registers();
        r.yank('+', "a\n", VimRange.Kind.LINE);
        assertEquals("a\n", clipboard.get());
        assertTrue(r.get('+').linewise(), "the kind of the last yank to it is kept");
        assertEquals("a\n", r.get('0').text(), "a yank to + is also in 0");
        clipboard.set("from elsewhere");
        assertEquals("from elsewhere", r.get('*').text());
        assertFalse(r.get('*').linewise());
        clipboard.set("two\n");
        assertTrue(r.get('+').linewise(), "text ending in a line break reads as lines");
        clipboard.set("");
        assertNull(r.get('+'), "an empty clipboard is an empty register");
        r.delete('*', "x", VimRange.Kind.CHAR);
        assertEquals("x", clipboard.get());
    }

    @Test
    void unnamedplusSendsTheUnnamedRegisterToTheClipboard() {
        VimRegisters r = registers();
        r.setUnnamedPlus(true);
        assertTrue(r.unnamedPlus());
        r.yank('"', "y", VimRange.Kind.CHAR);
        assertEquals("y", clipboard.get());
        clipboard.set("outside");
        assertEquals("outside", r.get('"').text());
    }

    @Test
    void appendJoinsAsLinesWhenEitherSideIsLines() {
        VimRegisters r = registers();
        r.yank('A', "new", VimRange.Kind.CHAR);
        assertEquals("new", r.get('a').text(), "appending to an empty register sets it");
        r.yank('A', "er", VimRange.Kind.CHAR);
        assertEquals("newer", r.get('a').text());
        r.yank('A', "line\n", VimRange.Kind.LINE);
        assertEquals("newer\nline\n", r.get('a').text());
        assertTrue(r.get('a').linewise());
    }

    @Test
    void deletesShiftTheNumberedRegistersOrGoToTheSmallDeleteOne() {
        VimRegisters r = registers();
        r.delete('"', "one\n", VimRange.Kind.LINE);
        r.delete('"', "two\n", VimRange.Kind.LINE);
        r.delete('"', "a\nb", VimRange.Kind.CHAR);
        assertEquals("a\nb", r.get('1').text(), "a delete across lines is numbered too");
        assertEquals("two\n", r.get('2').text());
        assertEquals("one\n", r.get('3').text());
        r.delete('"', "w", VimRange.Kind.CHAR);
        assertEquals("w", r.get('-').text());
        assertEquals("a\nb", r.get('1').text(), "a small delete leaves the numbered ones");
        r.delete('_', "gone", VimRange.Kind.CHAR);
        assertEquals("w", r.get('"').text(), "the black hole keeps nothing, the unnamed register stays");
        r.delete('b', "named", VimRange.Kind.CHAR);
        assertEquals("named", r.get('b').text());
        assertEquals("named", r.get('"').text());
    }

    @Test
    void macrosAndSpecialRegisters() {
        VimRegisters r = registers();
        r.setMacro('q', "dd");
        assertEquals("dd", r.get('q').text());
        r.setMacro('Q', "j");
        assertEquals("ddj", r.get('q').text(), "an upper-case macro register appends");
        r.setSpecial('.', "typed");
        assertEquals("typed", r.get('.').text());
        assertFalse(r.list().isEmpty());
    }
}
