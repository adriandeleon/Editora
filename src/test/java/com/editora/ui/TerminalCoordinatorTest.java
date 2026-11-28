package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.util.List;

import com.editora.command.KeymapManager;
import com.editora.config.Settings;
import com.editora.terminal.TerminalKeys;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.OS;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** What a remote terminal's chip calls its host. */
class TerminalCoordinatorTest {

    @Test
    void theChipNamesTheHostWithoutUserOrPort() {
        assertEquals("build.example.com", TerminalCoordinator.hostOf("ana@build.example.com:22"));
        assertEquals("box", TerminalCoordinator.hostOf("box:2222"));
        assertEquals("box", TerminalCoordinator.hostOf("box"));
        assertEquals("::1", TerminalCoordinator.hostOf("ana@[::1]:2222"));
        assertEquals("fe80::1", TerminalCoordinator.hostOf("fe80::1"), "a bare IPv6 address has no port to cut");
    }

    @Test
    void aContainerOrDistributionChipSaysItsName() {
        assertEquals("web", TerminalCoordinator.labelOf("container:web"));
        assertEquals("Ubuntu-24.04", TerminalCoordinator.labelOf("wsl:Ubuntu-24.04"));
        assertEquals("plain", TerminalCoordinator.labelOf("plain"));
    }

    @Test
    void aRemoteShellsChildrenAreReadFromPs() {
        String ps = "    1 init\n  812 bash\n  900 /usr/bin/vim\n  900 sleep\n  901 ps\n 9000 other\n";
        assertEquals(List.of("vim", "sleep"), TerminalCoordinator.childrenOf(ps, 900));
        assertEquals(List.of(), TerminalCoordinator.childrenOf(ps, 42));
    }

    @Test
    @org.junit.jupiter.api.condition.EnabledOnOs(OS.LINUX)
    void withoutPsTheProgramsAreReadFromProc() throws Exception {
        Process child = new ProcessBuilder("sleep", "30").start();
        try {
            ProcessBuilder pb = new ProcessBuilder("/bin/sh", "-c", TerminalCoordinator.PROGRAMS_SCRIPT);
            pb.environment().put("PATH", "/nonexistent"); // no ps
            Process p = pb.start();
            String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            p.waitFor();
            Assertions.assertTrue(
                    TerminalCoordinator.childrenOf(out, ProcessHandle.current().pid())
                            .contains("sleep"),
                    out);
        } finally {
            child.destroyForcibly();
        }
    }

    @Test
    void theTerminalIsInTheMenusAndTheDefaultKeymapHasAKeyForIt() {
        // A default install (Emacs keymap) offered only the stripe and the palette.
        var ids = MenuBarModel.allCommandIds();
        Assertions.assertTrue(
                ids.containsAll(List.of("tool.terminal", "terminal.new", "file.openTerminal")), ids.toString());
        Assertions.assertEquals(
                "tool.terminal", KeymapManager.defaults("emacs", false).get("M-0"));
        Assertions.assertTrue(
                TerminalKeys.reachesEditora("M-0", "tool.terminal", TerminalKeys.DEFAULT_IDE_COMMANDS, false),
                "and it works from inside the terminal, to hide it again");
    }

    @Test
    void terminalsFollowTheTextZoom() {
        Settings s = new Settings();
        s.setFontSize(12);
        s.setFontZoom(1.5);
        Assertions.assertEquals(18.0, TerminalCoordinator.config(s).fontSize(), 0.001);
        s.setTerminalFontSize(10);
        Assertions.assertEquals(15.0, TerminalCoordinator.config(s).fontSize(), 0.001);
    }

    @Test
    void everyKeymapHasAKeyBackToTheEditorThatWorksFromATerminal() {
        for (String name : List.of("emacs", "intellij", "vscode", "cua", "sublime")) {
            for (boolean mac : new boolean[] {false, true}) {
                Assertions.assertEquals(
                        "terminal.focusEditor",
                        KeymapManager.defaults(name, mac).get("S-escape"),
                        name + (mac ? ".mac" : ""));
            }
        }
        Assertions.assertTrue(TerminalKeys.reachesEditora(
                "S-escape", "terminal.focusEditor", TerminalKeys.DEFAULT_IDE_COMMANDS, false));
    }
}
