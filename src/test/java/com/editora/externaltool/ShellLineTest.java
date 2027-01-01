package com.editora.externaltool;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShellLineTest {

    @Test
    void theShellGetsTheWholeLineAsOneArgument() {
        assertEquals(List.of("sh", "-c", "sort | uniq -c"), ShellLine.argv("sort | uniq -c", false, true));
        assertEquals(List.of("cmd.exe", "/d", "/s", "/c", "sort"), ShellLine.argv("sort", true, true));
        List<String> local = ShellLine.argv("sort | uniq -c", true, false);
        assertTrue(local.get(0).startsWith("/bin/"));
        assertEquals(List.of("-c", "sort | uniq -c"), local.subList(1, 3));
    }

    @Test
    void theOutputEndsInALineBreakOnlyWhereTheInputDid() {
        assertEquals("WORD", ShellLine.replacement("word", "WORD\n"));
        assertEquals("a\nb\n", ShellLine.replacement("b\na\n", "a\nb\n"));
        assertEquals("a\nb", ShellLine.replacement("b\r\na", "a\r\nb\r\n"));
        assertEquals("x\n", ShellLine.replacement("x", "x\n\n"), "only the command's own line break goes");
    }
}
