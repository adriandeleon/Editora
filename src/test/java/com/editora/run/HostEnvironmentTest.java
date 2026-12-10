package com.editora.run;

import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HostEnvironmentTest {

    @Test
    void envsOutputIsReadAsNamesAndValues() {
        assertEquals(
                Map.of("PORT", "9300", "MOTD", "line one\nline two", "EMPTY", "", "A", "b=c"),
                HostEnvironment.parse("PORT=9300\nMOTD=line one\nline two\nEMPTY=\nA=b=c\n"),
                "a line that starts no variable continues the one before it");
        assertTrue(HostEnvironment.parse("no variable yet\n").isEmpty());
        assertTrue(HostEnvironment.parse(null).isEmpty());
    }
}
