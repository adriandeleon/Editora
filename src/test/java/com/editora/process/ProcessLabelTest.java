package com.editora.process;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProcessLabelTest {

    @Test
    void aCommandIsNamedByItsProgramAndFirstArgument() {
        assertEquals("mvn compile", ProcessLabel.commandName(List.of("/usr/bin/mvn", "-q", "compile")));
        assertEquals("java", ProcessLabel.commandName(List.of("C:\\jdk\\bin\\java", "-Xmx1g")));
        assertEquals("", ProcessLabel.commandName(List.of()));
        assertEquals("", ProcessLabel.commandName(null));
    }

    @Test
    void aLongArgumentIsShortenedToItsFileName() {
        String jar = "/home/someone/.editora/servers/very/long/path/to/the/server-launcher.jar";
        assertEquals("java server-launcher.jar", ProcessLabel.commandName(List.of("java", jar)));
    }

    @Test
    void kindsThatHoldUserWorkAskBeforeStopping() {
        assertEquals(true, ProcessKind.TERMINAL.holdsUserWork());
        assertEquals(true, ProcessKind.RUN.holdsUserWork());
        assertEquals(false, ProcessKind.LANGUAGE_SERVER.holdsUserWork());
    }
}
