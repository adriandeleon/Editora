package com.editora.ui;

import java.util.List;

import com.editora.dap.DapModels;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The pure parts of data breakpoints on addresses and of the {@code memory} event: the size typed, the access chosen,
 * the Breakpoints list's words, and whether a change falls on the Memory view's page.
 */
class AddressWatchesTest {

    @Test
    void theSizeIsABytesCountInRange() {
        assertEquals(4, AddressWatches.bytes("4"));
        assertEquals(16, AddressWatches.bytes(" 0x10 "));
        assertEquals(0, AddressWatches.bytes("0"));
        assertEquals(0, AddressWatches.bytes("-1"));
        assertEquals(0, AddressWatches.bytes("four"));
        assertEquals(0, AddressWatches.bytes(String.valueOf(AddressWatches.MAX_BYTES + 1)));
        assertEquals(AddressWatches.MAX_BYTES, AddressWatches.bytes(String.valueOf(AddressWatches.MAX_BYTES)));
    }

    @Test
    void aWatchStopsOnAWriteWhereTheAdapterOffersOne() {
        assertEquals("write", AddressWatches.access(List.of()));
        assertEquals("write", AddressWatches.access(List.of("read", "write")));
        assertEquals("read", AddressWatches.access(List.of("read")));
        assertEquals("readWrite", AddressWatches.access(List.of("readWrite")));
    }

    @Test
    void theBreakpointsListNamesTheBytesAndSaysTheRunIsItsOnly() {
        DapModels.AddressWatch w = new DapModels.AddressWatch("0x2010", 8, "readWrite", "id", "8 bytes at 0x2010");
        BreakpointsPicker.Entry e = BreakpointsPicker.Entry.ofWatch(w);
        assertEquals(tr("debug.breakpoints.addressWatch", 8, "0x2010"), BreakpointsPicker.label(e));
        assertEquals("◉", BreakpointsPicker.mark(e));
        String detail = BreakpointsPicker.watchDetail(w, true);
        assertTrue(detail.contains(tr("debug.breakpoints.access.read_write")), detail);
        assertTrue(detail.contains("8 bytes at 0x2010"), detail);
        assertTrue(detail.contains(tr("debug.breakpoints.addressWatchNotSet")), detail);
        assertFalse(
                BreakpointsPicker.watchDetail(new DapModels.AddressWatch("0x10", 4, "write", "id", "0x10"), false)
                        .contains("0x10"),
                "a description that only repeats the address is left out");
    }

    @Test
    void aMemoryChangeFallsOnThePageByAddressOrByOffsetFromTheSameReference() {
        int page = DebugMemoryView.PAGE;
        assertTrue(DisassemblyMemoryViews.overlaps("0x2000", 0, page, "0x2000", 0x20, 4));
        assertTrue(DisassemblyMemoryViews.overlaps("0x2000", 0, page, "0x1f00", 0x100, 1), "by address");
        assertTrue(DisassemblyMemoryViews.overlaps("0x2000", 0, page, "0x1ffe", 0, 4), "straddles the start");
        assertFalse(DisassemblyMemoryViews.overlaps("0x2000", 0, page, "0x1ffc", 0, 4), "ends right before");
        assertFalse(DisassemblyMemoryViews.overlaps("0x2000", 0, page, "0x2100", 0, 4), "starts right after");
        assertTrue(DisassemblyMemoryViews.overlaps("0x2000", page, page, "0x2100", 0, 4), "the next page shown");
        assertTrue(DisassemblyMemoryViews.overlaps("0x2000", 0, page, "0x20ff", 0, 0), "no count: one byte");
        assertTrue(DisassemblyMemoryViews.overlaps("buf", 0, page, "buf", 8, 4), "the same reference, by offset");
        assertFalse(DisassemblyMemoryViews.overlaps("buf", 0, page, "buf", page, 4));
        assertFalse(DisassemblyMemoryViews.overlaps("buf", 0, page, "other", 0, 4), "another reference");
        assertTrue(DisassemblyMemoryViews.overlaps("0x2000", 0x10, page, "0x2000", -4, 0x20), "a negative offset");
    }
}
