package com.editora.ui;

import java.util.function.BooleanSupplier;

import com.editora.config.Settings;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * When the MCP server runs for the ADE's chats (docs/ade-harness-wants.md, H1): with Give the agent Editora's tools on,
 * whatever the MCP setting; open to the chats alone while that setting is off; kept as MCP goes off while chats are
 * connected. Pure, no JavaFX.
 */
class WindowMcpSupportAdeTest {

    @Test
    void theAdesChatsGetTheServerWithTheMcpSettingOff() {
        Settings s = new Settings();
        assertFalse(s.isMcpSupport(), "the MCP setting is off by default");
        assertTrue(s.isAgentEditoraTools(), "and the chats' tools on");
        assertTrue(WindowMcpSupport.forAde(s), "so the chats get the server");
        s.setAgentEditoraTools(false);
        assertFalse(WindowMcpSupport.forAde(s), "opted out, and MCP off: none");
        s.setMcpSupport(true);
        assertTrue(WindowMcpSupport.forAde(s), "MCP on: as before");
    }

    @Test
    void theServerIsOpenToTheChatsAloneWhileTheSettingIsOff() {
        Settings s = new Settings();
        BooleanSupplier only = WindowMcpSupport.chatsOnly(() -> s);
        assertTrue(only.getAsBoolean());
        s.setMcpSupport(true);
        assertFalse(only.getAsBoolean(), "read live: turning MCP on opens it with no restart");
    }

    @Test
    void aWindowsServerIsKeptForConnectedChatsAsMcpGoesOff() {
        Settings s = new Settings();
        assertTrue(WindowMcpSupport.keepForAde(s, true));
        assertFalse(WindowMcpSupport.keepForAde(s, false), "no chat connected: it stops");
        s.setAgentEditoraTools(false);
        assertFalse(WindowMcpSupport.keepForAde(s, true), "the chats opted out: it stops");
    }
}
