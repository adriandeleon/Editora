package com.editora.dap;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The attach request Editora's debugger sends to a debugged {@code .http} script. Which lines take a breakpoint and
 * the script's Node flags are the engine's, tested in the editora-http library.
 */
class HttpScriptLinesTest {

    @Test
    void aDebuggedScriptIsAttachedOnALoopbackInspector() {
        Map<String, Object> attach =
                LaunchConfig.nodeAttach("pwa-node", "Response handler of login", 9229, List.of("/c/s.js"));
        assertEquals("attach", attach.get("request"));
        assertEquals("127.0.0.1", attach.get("address"));
        assertEquals(9229, attach.get("port"));
        assertEquals(true, attach.get("continueOnAttach"));
        assertEquals(List.of("/c/s.js"), attach.get("skipFiles"));
        assertEquals("Response handler of login", attach.get("name"));
    }
}
