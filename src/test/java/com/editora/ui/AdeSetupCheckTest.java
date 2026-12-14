package com.editora.ui;

import java.util.List;
import java.util.Set;

import com.editora.doctor.DoctorCheck;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Which Doctor rows a session in a folder needs (T7 of docs/ade-ide-tools.md), and which answers the setup line says.
 * Pure.
 */
class AdeSetupCheckTest {

    /** AI and a program agent on, GitHub and GitLab support on, LSP on, no server switched off. */
    private static final AdeSetupCheck.Switches ALL_ON =
            new AdeSetupCheck.Switches(true, true, true, true, true, Set.of());

    @Test
    void noFolderNeedsTheAgentAlone() {
        assertEquals(List.of(AdeSetupCheck.AGENT), AdeSetupCheck.rows(ALL_ON, List.of(), List.of()));
    }

    @Test
    void noAgentRowWithAiOffOrEditorasOwnAgent() {
        AdeSetupCheck.Switches aiOff = new AdeSetupCheck.Switches(false, true, true, true, true, Set.of());
        AdeSetupCheck.Switches inProcess = new AdeSetupCheck.Switches(true, false, true, true, true, Set.of());
        assertEquals(List.of(), AdeSetupCheck.rows(aiOff, List.of(), List.of()), "the AI card says it already");
        assertEquals(List.of(), AdeSetupCheck.rows(inProcess, List.of(), List.of()), "Editora's agent is no program");
    }

    @Test
    void aMavenProjectNeedsItsServersAndAJdk() {
        assertEquals(
                List.of(AdeSetupCheck.AGENT, "lsp.java", "lsp.maven-pom", "lsp.xml", AdeSetupCheck.JDK),
                AdeSetupCheck.rows(ALL_ON, List.of("pom.xml", "README.md"), List.of()));
    }

    @Test
    void withLspOffAJavaBuildStillNeedsItsJdk() {
        AdeSetupCheck.Switches lspOff = new AdeSetupCheck.Switches(true, true, true, true, false, Set.of());
        assertEquals(
                List.of(AdeSetupCheck.AGENT, AdeSetupCheck.JDK),
                AdeSetupCheck.rows(lspOff, List.of("build.gradle"), List.of()));
    }

    @Test
    void aServerSwitchedOffIsNotAsked() {
        AdeSetupCheck.Switches noXml = new AdeSetupCheck.Switches(true, true, true, true, true, Set.of("xml"));
        assertFalse(AdeSetupCheck.rows(noXml, List.of("pom.xml"), List.of()).contains("lsp.xml"));
    }

    @Test
    void aWebProjectNeedsABrowserForPreview() {
        assertEquals(
                List.of(AdeSetupCheck.AGENT, AdeSetupCheck.BROWSER, "lsp.typescript", "lsp.json"),
                AdeSetupCheck.rows(ALL_ON, List.of("package.json"), List.of()));
        assertTrue(AdeSetupCheck.rows(ALL_ON, List.of("index.html"), List.of()).contains(AdeSetupCheck.BROWSER));
        assertFalse(
                AdeSetupCheck.rows(ALL_ON, List.of("Cargo.toml"), List.of()).contains(AdeSetupCheck.BROWSER),
                "a Rust crate has no pages to preview");
    }

    @Test
    void theForgesCliFollowsTheRemote() {
        assertEquals(
                List.of(AdeSetupCheck.AGENT, AdeSetupCheck.GITHUB),
                AdeSetupCheck.rows(ALL_ON, List.of(), List.of("git@github.com:adl/calc.git")));
        assertEquals(
                List.of(AdeSetupCheck.AGENT, AdeSetupCheck.GITLAB),
                AdeSetupCheck.rows(ALL_ON, List.of(), List.of("https://gitlab.com/adl/calc.git")));
        assertEquals(
                List.of(AdeSetupCheck.AGENT),
                AdeSetupCheck.rows(ALL_ON, List.of(), List.of("https://example.org/calc.git")),
                "a remote on no forge Editora speaks to asks no CLI");
        AdeSetupCheck.Switches noForges = new AdeSetupCheck.Switches(true, true, false, false, true, Set.of());
        assertEquals(
                List.of(AdeSetupCheck.AGENT),
                AdeSetupCheck.rows(noForges, List.of(), List.of("git@github.com:adl/calc.git")),
                "with GitHub support off, its CLI is not asked");
    }

    @Test
    void missingToolsAndRealWarningsFailButCouldNotSayDoesNot() {
        DoctorCheck base = DoctorCheck.checking("agent", "ai", "Claude Code", "claude");
        assertTrue(AdeSetupCheck.failed(base.missing("doctor.tip.missing", "claude")));
        assertTrue(AdeSetupCheck.failed(base.warn("/bin/claude", "doctor.tip.claudeCliAuth")));
        assertFalse(AdeSetupCheck.failed(base.warn("/bin/claude", "doctor.tip.claudeCliUnverified")));
        assertFalse(AdeSetupCheck.failed(base.ok("/bin/claude")));
        assertFalse(AdeSetupCheck.failed(base.optional("doctor.tip.serverOptional")));
        assertFalse(AdeSetupCheck.failed(base), "still checking says nothing");
    }

    @Test
    void theLineNamesTheFirstFailureWithItsFixAndPointsAtDoctorForMore() {
        DoctorCheck agent =
                DoctorCheck.checking("agent", "ai", "Gemini CLI", "gemini").missing("doctor.tip.missing", "gemini");
        DoctorCheck gh =
                DoctorCheck.checking("github", "vcs", "GitHub CLI", "gh").warn("2.90", "doctor.tip.ghUnverified");
        assertEquals("", AdeSetupCheck.text(List.of()));
        assertEquals(
                tr("ade.setup.line", "Gemini CLI", tr("doctor.tip.missing", "gemini")),
                AdeSetupCheck.text(List.of(agent)));
        assertEquals(
                tr("ade.setup.line", "Gemini CLI", tr("doctor.tip.missing", "gemini")) + " " + tr("ade.setup.more"),
                AdeSetupCheck.text(List.of(agent, gh)));
        assertEquals(
                tr("ade.setup.tip.authFailed", "gh"),
                AdeSetupCheck.fix(gh),
                "a failed auth status may be an expired token: not only \"could not be reached\"");
    }

    @Test
    void aProgramIsNamedWithoutItsFolderOrWindowsExtension() {
        assertEquals("npx", AdeSetupCheck.programName("/usr/bin/npx"));
        assertEquals("npx", AdeSetupCheck.programName("C:\\Program Files\\nodejs\\npx.CMD"));
        assertEquals("gemini", AdeSetupCheck.programName("gemini"));
        assertEquals("claude.app", AdeSetupCheck.programName("/opt/claude.app"));
    }
}
