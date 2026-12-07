package com.editora.ui;

import java.nio.file.Path;

import com.editora.doctor.DoctorCheck;
import com.editora.doctor.DoctorStatus;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
}
