package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.editora.doctor.DoctorCheck;
import com.editora.doctor.DoctorStatus;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/** Doctor's agent row for the Claude Code CLI: found as the agent finds it, and signed in or not. */
@Tag("fx")
class ClaudeCliDoctorRowFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @Test
    void theRowSaysWhetherClaudeIsThereAndSignedIn() {
        DoctorCheck base = DoctorCheck.checking("agent", "ai", "Claude Code CLI", "claude");
        Path claude = Path.of("/home/u/.local/bin/claude");

        DoctorCheck missing = DoctorCoordinator.claudeCliCheck(base, null, null);
        assertEquals(DoctorStatus.MISSING, missing.status());
        assertEquals("doctor.tip.missing", missing.tipKey());

        DoctorCheck in = DoctorCoordinator.claudeCliCheck(base, claude, true);
        assertEquals(DoctorStatus.OK, in.status());
        assertEquals(claude.toString(), in.detail());

        DoctorCheck out = DoctorCoordinator.claudeCliCheck(base, claude, false);
        assertEquals(DoctorStatus.WARN, out.status());
        assertEquals("doctor.tip.claudeCliAuth", out.tipKey());

        DoctorCheck unknown = DoctorCoordinator.claudeCliCheck(base, claude, null);
        assertEquals(DoctorStatus.WARN, unknown.status());
        assertEquals("doctor.tip.claudeCliUnverified", unknown.tipKey());
    }

    @Test
    void theProbeRunsTheProgramTheSettingNames(@TempDir Path dir) throws Exception {
        assumeFalse(com.editora.base.Os.isWindows(), "the stand-in is a shell script");
        DoctorCheck base = DoctorCheck.checking("agent", "ai", "Claude Code CLI", "claude");
        Path claude = dir.resolve("claude");
        Files.writeString(claude, "#!/bin/sh\necho '{\"loggedIn\": false, \"authMethod\": \"none\"}'\n");
        assertTrue(claude.toFile().setExecutable(true));

        DoctorCheck out = DoctorCoordinator.claudeCliRow(base, List.of(claude.toString()));
        assertEquals(DoctorStatus.WARN, out.status());
        assertEquals("doctor.tip.claudeCliAuth", out.tipKey());
        assertEquals(claude.toString(), out.detail());

        DoctorCheck missing =
                DoctorCoordinator.claudeCliRow(base, List.of(dir.resolve("nope").toString()));
        assertEquals(DoctorStatus.MISSING, missing.status());
    }
}
