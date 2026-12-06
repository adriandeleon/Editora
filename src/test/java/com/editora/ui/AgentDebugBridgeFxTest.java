package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;

import com.editora.config.ConfigManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The window's debugger as the Editora Agent's debug tools reach it: breakpoints, evaluation, stop stamps. */
@Tag("fx")
class AgentDebugBridgeFxTest {

    @TempDir
    Path dir;

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @Test
    void breakpointsAreSetOnceAndRemovedAndEvaluateNeedsAPausedProgram() throws Exception {
        try (AsyncTestScope async = new AsyncTestScope()) {
            FxWindowFixture fx = async.own(FxWindowFixture.create());
            FxTestSupport.runOnFx(() -> {
                ConfigManager config = FxTestSupport.field(fx.controller, "config");
                config.getSettings().setDebugSupport(true);
            });
            Path file = Files.writeString(
                    dir.resolve("Foo.java"), "class Foo {\n    int f() {\n        return 1;\n    }\n}\n");
            String path = file.toString();
            MainController bridge = fx.controller; // the window's McpBridge, called off the FX thread like a tool

            assertNull(bridge.setBreakpoint(path, 3));
            com.editora.testkit.Await.until(() -> bridge.hasBreakpoint(path, 3), "the breakpoint at line 3");
            assertNull(bridge.setBreakpoint(path, 3), "set again: still one, not toggled off");
            assertTrue(bridge.hasBreakpoint(path, 3));
            bridge.removeBreakpoint(path, 3);
            com.editora.testkit.Await.until(() -> !bridge.hasBreakpoint(path, 3), "the breakpoint removed");

            assertTrue(bridge.setBreakpoint(path, 99).contains("outside"));
            assertTrue(
                    bridge.setBreakpoint(dir.resolve("none.java").toString(), 1).startsWith("No such file"));
            Path text = Files.writeString(dir.resolve("notes.txt"), "x\n");
            assertTrue(bridge.setBreakpoint(text.toString(), 1).startsWith("Breakpoints cannot be set"));

            IllegalStateException e = assertThrows(IllegalStateException.class, () -> bridge.evaluate("1 + 1"));
            assertTrue(e.getMessage().contains("not paused"), e.getMessage());
            assertEquals("INACTIVE", bridge.debugState().state());
            assertEquals(0L, bridge.debugStops());
            assertEquals(0L, bridge.debugStarts());
            assertFalse(bridge.hasBreakpoint(path, 1));

            // show_on_map needs a project: a window without one says so.
            String noProject = bridge.showOnMap(
                    "Tour", java.util.List.of(new com.editora.mcp.McpBridge.MapStop(path, 1, 2, "", "")));
            assertTrue(noProject.startsWith("No project is open"), noProject);
        }
    }
}
