package com.editora.dap;

import java.util.List;

import org.eclipse.lsp4j.debug.Breakpoint;
import org.eclipse.lsp4j.debug.DataBreakpoint;
import org.eclipse.lsp4j.debug.DataBreakpointAccessType;
import org.eclipse.lsp4j.debug.DataBreakpointInfoResponse;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The mapping behind data breakpoints on addresses (DAP 1.66 {@code dataBreakpointInfo} with {@code asAddress} and
 * {@code bytes}): they go after the field watchpoints in the one {@code setDataBreakpoints}, and the answer for each is
 * read at its own index.
 */
class DapClientNativePolishTest {

    private static final DapModels.AddressWatch AT_2010 =
            new DapModels.AddressWatch("0x2010", 8, "write", "mem:0x2010:8", "8 bytes at 0x2010");
    private static final DapModels.AddressWatch AT_4000 =
            new DapModels.AddressWatch("0x4000", 4, "readWrite", "mem:0x4000:4", "");

    @Test
    void addressWatchesGoAfterTheFieldWatchpointsWithTheirAccess() {
        List<DataBreakpoint> wire = DapClient.dataBreakpoints(
                List.of(
                        new DapModels.MemberBreakpoint(false, "demo.A#run", "", null, null),
                        new DapModels.MemberBreakpoint(true, "demo.A#count", "read", "count > 2", null)),
                List.of(AT_2010, AT_4000));
        assertEquals(
                List.of("demo.A#count", "mem:0x2010:8", "mem:0x4000:4"),
                wire.stream().map(DataBreakpoint::getDataId).toList(),
                "a method breakpoint is a function breakpoint, not here");
        assertEquals(DataBreakpointAccessType.READ, wire.get(0).getAccessType());
        assertEquals("count > 2", wire.get(0).getCondition());
        assertEquals(DataBreakpointAccessType.WRITE, wire.get(1).getAccessType());
        assertEquals(DataBreakpointAccessType.READ_WRITE, wire.get(2).getAccessType());
    }

    @Test
    void eachWatchIsReadAtItsIndexAfterTheFields() {
        Breakpoint field = new Breakpoint();
        field.setVerified(false);
        Breakpoint set = new Breakpoint();
        set.setVerified(true);
        Breakpoint unset = new Breakpoint();
        unset.setVerified(false);
        unset.setMessage("no hardware watchpoint left");
        List<DapModels.AddressWatchStatus> out =
                DapClient.addressResults(List.of(AT_2010, AT_4000), 1, new Breakpoint[] {field, set, unset});
        assertTrue(out.get(0).verified());
        assertFalse(out.get(1).verified());
        assertEquals("no hardware watchpoint left", out.get(1).message());
        assertEquals(AT_4000, out.get(1).watch());

        List<DapModels.AddressWatchStatus> none = DapClient.addressResults(List.of(AT_2010), 0, null);
        assertTrue(none.getFirst().verified(), "an answer without breakpoints set them all");
    }

    @Test
    void aDataBreakpointInfoAnswerWithoutAnIdSaysWhy() {
        DataBreakpointInfoResponse r = new DataBreakpointInfoResponse();
        r.setDescription("Cannot watch an unmapped address");
        DapModels.DataBreakpointTarget t = DapClient.dataTarget(r);
        assertEquals("", t.dataId());
        assertEquals("Cannot watch an unmapped address", t.description());

        r.setDataId("mem:0x10:4");
        r.setAccessTypes(
                new DataBreakpointAccessType[] {DataBreakpointAccessType.READ, DataBreakpointAccessType.WRITE});
        t = DapClient.dataTarget(r);
        assertEquals("mem:0x10:4", t.dataId());
        assertEquals(List.of("read", "write"), t.accessTypes());
        assertEquals("", DapClient.dataTarget(null).dataId());
    }
}
