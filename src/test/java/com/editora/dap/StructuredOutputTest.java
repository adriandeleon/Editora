package com.editora.dap;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What an output event says besides its text, and how js-debug's way of saying it is read. */
class StructuredOutputTest {

    private static final Path FILE = Path.of("/work/m.js");

    @Test
    void anEventWithNothingButTextHasNoDetail() {
        assertNull(DapModels.OutputDetail.of(null, null, null, null, null));
        assertNull(DapModels.OutputDetail.of(0, null, FILE, 0, null), "a source with no line says nowhere");
        DapModels.OutputDetail at = DapModels.OutputDetail.of(null, null, FILE, 3, null);
        assertTrue(at.located());
        DapModels.OutputDetail value = DapModels.OutputDetail.of(5, null, null, 2, null);
        assertEquals(5, value.variablesReference());
        assertFalse(value.located(), "a line in no file is no link");
        assertEquals(
                DapModels.OutputGroup.END,
                DapModels.OutputDetail.of(null, DapModels.OutputGroup.END, null, null, null)
                        .group());
    }

    @Test
    void nodesRepeatOfAGroupsLabelIsRecognised() {
        DapModels.OutputDetail opened = new DapModels.OutputDetail(0, DapModels.OutputGroup.START, FILE, 4, null);
        DapModels.OutputDetail again = new DapModels.OutputDetail(0, null, FILE, 4, null);
        assertTrue(SessionEvents.repeatsGroupLabel(opened, "Group A\n", again, "Group A\n"));
        assertFalse(SessionEvents.repeatsGroupLabel(opened, "Group A\n", again, "inside A\n"));
        assertFalse(
                SessionEvents.repeatsGroupLabel(
                        opened, "Group A\n", new DapModels.OutputDetail(0, null, FILE, 5, null), "Group A\n"),
                "the same text printed by the next line is the program's own");
        assertFalse(SessionEvents.repeatsGroupLabel(null, null, again, "Group A\n"));
        assertFalse(SessionEvents.repeatsGroupLabel(opened, "Group A\n", null, "Group A\n"));
    }
}
