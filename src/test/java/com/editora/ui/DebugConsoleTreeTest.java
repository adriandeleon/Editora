package com.editora.ui;

import java.util.List;

import com.editora.dap.DapModels;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** How the Debug console reads js-debug's answer for a logged value (the rest is in DebugConsoleTreeFxTest). */
class DebugConsoleTreeTest {

    @Test
    void jsDebugsArgumentWrappersAreSeenThrough() {
        var wrapper = new DapModels.VariableInfo("", "object {a: 1}", "", 11);
        var arg = new DapModels.VariableInfo("arg1", "{a: 1}", "", 12);
        assertEquals(wrapper, DebugConsoleTree.wrapper(List.of(wrapper)));
        assertEquals(arg, DebugConsoleTree.wrapper(List.of(arg)));
        assertNull(DebugConsoleTree.wrapper(List.of(arg, wrapper)), "two arguments are both shown");
        assertNull(
                DebugConsoleTree.wrapper(List.of(new DapModels.VariableInfo("a", "{b: 1}", "", 3))),
                "an object's one field is a field");
        assertNull(DebugConsoleTree.wrapper(List.of(new DapModels.VariableInfo("", "1", "", 0))));
    }
}
