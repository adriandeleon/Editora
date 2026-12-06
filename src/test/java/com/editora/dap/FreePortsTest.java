package com.editora.dap;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Debug ports handed out are not handed out again while their programs bind them (LSP/DAP review 2026-12-06, D10). */
class FreePortsTest {

    @Test
    void aPortHandedOutIsNotHandedOutAgain() throws Exception {
        Set<Integer> picked = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            int port = FreePorts.pick();
            assertTrue(port > 0);
            assertTrue(picked.add(port), "port " + port + " was handed out twice");
            assertTrue(FreePorts.heldForTest(port), "held back while its program binds it");
        }
    }
}
