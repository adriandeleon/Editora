package com.editora.browser;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The layouts the Windows start hands {@code CreateProcessW}, checked on every system: the C runtime's inherited-handle
 * block that gives the browser its fds 3 and 4, a command line the runtime reads back argument for argument, and the
 * environment block. The start itself runs on Windows ({@code CdpPipeChromeTest}).
 */
class WindowsPipeLaunchTest {

    @Test
    void theInheritedHandleBlockGivesTheBrowserFdsOneToFour() {
        byte[] block = WindowsPipeLaunch.crtHandles(0x1111, 0x2222, 0x3333);
        assertEquals(4 + 5 + 5 * 8, block.length);
        ByteBuffer b = ByteBuffer.wrap(block).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(5, b.getInt(), "fds 0 to 4");
        assertEquals(0, b.get(), "fd 0 is not passed");
        for (int fd = 1; fd <= 4; fd++) {
            assertEquals(WindowsPipeLaunch.FOPEN | WindowsPipeLaunch.FPIPE, b.get(), "fd " + fd + ": an open pipe");
        }
        assertEquals(-1L, b.getLong(), "fd 0: INVALID_HANDLE_VALUE");
        assertEquals(0x1111L, b.getLong(), "fd 1: the output");
        assertEquals(0x1111L, b.getLong(), "fd 2: the same output");
        assertEquals(0x2222L, b.getLong(), "fd 3: what the browser reads");
        assertEquals(0x3333L, b.getLong(), "fd 4: what the browser writes");
    }

    @Test
    void eachArgumentIsQuotedTheWayTheRuntimeReadsItBack() {
        assertEquals("--headless=new", WindowsPipeLaunch.quote("--headless=new"));
        assertEquals("\"\"", WindowsPipeLaunch.quote(""));
        assertEquals(
                "\"--user-data-dir=C:\\Users\\Ana María\\.editora\\ade-browser\\profile\"",
                WindowsPipeLaunch.quote("--user-data-dir=C:\\Users\\Ana María\\.editora\\ade-browser\\profile"));
        assertEquals("\"a\\\"b\"", WindowsPipeLaunch.quote("a\"b"), "a quote is escaped");
        assertEquals("\"a\\\\\\\"b\"", WindowsPipeLaunch.quote("a\\\"b"), "a backslash before a quote is doubled");
        assertEquals(
                "\"C:\\dir with space\\\\\"", WindowsPipeLaunch.quote("C:\\dir with space\\"), "a trailing one too");
        assertEquals(
                "C:\\no\\space\\", WindowsPipeLaunch.quote("C:\\no\\space\\"), "backslashes alone stay as they are");
        assertEquals(
                "\"C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe\" --remote-debugging-pipe about:blank",
                WindowsPipeLaunch.commandLine(List.of(
                        "C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe",
                        "--remote-debugging-pipe",
                        "about:blank")));
    }

    @Test
    void theEnvironmentBlockIsSortedWithoutCaseAndEndsWithTwoNuls() {
        Map<String, String> env = new LinkedHashMap<>();
        env.put("windir", "C:\\Windows");
        env.put("Path", "C:\\bin");
        env.put("APPDATA", "C:\\Users\\a\\AppData\\Roaming");
        assertEquals(
                "APPDATA=C:\\Users\\a\\AppData\\Roaming\0Path=C:\\bin\0windir=C:\\Windows\0\0",
                WindowsPipeLaunch.environmentBlock(env));
        assertEquals("\0\0", WindowsPipeLaunch.environmentBlock(Map.of()));
    }
}
