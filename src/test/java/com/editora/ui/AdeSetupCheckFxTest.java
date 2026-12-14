package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import com.editora.agent.AcpAgentRegistry;
import com.editora.config.Settings;
import com.editora.doctor.DoctorService;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The setup check under New session's folder (T7 of docs/ade-ide-tools.md): a missing agent CLI and a forge CLI whose
 * {@code auth status} fails each show one line with the fix and Open Doctor; all well shows none; Start is never held;
 * a folder's answer is kept until Doctor runs again. The CLIs are small shell scripts (POSIX only), so real probes run
 * against them, through Doctor's pool.
 */
@Tag("fx")
@DisabledOnOs(OS.WINDOWS)
class AdeSetupCheckFxTest {

    @TempDir
    Path dir;

    private final Settings settings = new Settings();
    private Path project;
    private Path ghLog;
    private final List<@Nullable Path> doctorOpened = new ArrayList<>();
    private boolean closed;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @BeforeEach
    void setUp() throws Exception {
        FxTestSupport.runOnFx(AdeSetupCheck::forgetForTest);
        project = Files.createDirectories(dir.resolve("calc"));
        ghLog = dir.resolve("gh.log");
        settings.setAiSupport(true);
        settings.setAiEnabled(true);
        settings.setAgentSupport(true);
        settings.setGitSupport(true);
        settings.setGithubSupport(true);
        settings.setGeminiAgentCommand(script("gemini", "echo 'gemini 0.9.1'").toString());
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTestSupport.runOnFx(AdeSetupCheck::forgetForTest);
    }

    /** An executable shell script {@code name} in the test folder running {@code body}. */
    private Path script(String name, String body) throws Exception {
        Path bin = Files.createDirectories(dir.resolve("bin"));
        Path p = bin.resolve(name);
        Files.writeString(p, "#!/bin/sh\n" + body + "\n");
        Files.setPosixFilePermissions(p, PosixFilePermissions.fromString("rwxr-xr-x"));
        return p;
    }

    /** A fake {@code gh}: it logs each call, prints its version, and answers {@code auth status} as told. */
    private Path fakeGh(String auth) throws Exception {
        return script(
                "gh",
                "echo \"$@\" >> '" + ghLog + "'\n"
                        + "case \"$1\" in\n"
                        + "  --version) echo 'gh version 2.96.0 (2026-11-01)'; exit 0;;\n"
                        + "  auth) " + auth + ";;\n"
                        + "esac\n"
                        + "exit 1");
    }

    /** {@code project} as a Git repository whose origin is on GitHub. */
    private void onGitHub() throws Exception {
        git("init", "-q");
        git("remote", "add", "origin", "https://github.com/adl/calc.git");
    }

    private void git(String... args) throws Exception {
        List<String> argv = new ArrayList<>(List.of("git", "-C", project.toString()));
        argv.addAll(List.of(args));
        Process p = new ProcessBuilder(argv).redirectErrorStream(true).start();
        assertTrue(p.waitFor(30, TimeUnit.SECONDS) && p.exitValue() == 0, "git " + String.join(" ", args));
    }

    /** The dialog's fields on {@code project} with {@code agent}, the setup line under the folder. */
    private AdeNewSessionDialog.Form form(AcpAgentRegistry.AgentDef agent) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            AdeNewSessionDialog.Form f = new AdeNewSessionDialog.Form(
                    List.of(project), agent, folder -> AdeWorktreeChoice.Remembered.DEFAULT, () -> null);
            f.setupCheck(
                    new AdeSetupCheck.Line(() -> settings, () -> null, doctorOpened::add, () -> closed = true, "tip"));
            return f;
        });
    }

    private void awaitChecked(AcpAgentRegistry.AgentDef agent, Path folder) throws Exception {
        Await.until(
                () -> {
                    try {
                        return FxTestSupport.callOnFx(() -> AdeSetupCheck.kept(folder, agent, settings));
                    } catch (Exception e) {
                        return false;
                    }
                },
                "the setup check of " + folder + " answered");
    }

    @Test
    void aMissingAgentCliIsOneLineWithItsFixAndOpenDoctor() throws Exception {
        Path gone = dir.resolve("bin").resolve("no-such-gemini");
        settings.setGeminiAgentCommand(gone.toString());
        AdeNewSessionDialog.Form form = form(AcpAgentRegistry.AgentDef.GEMINI);
        awaitChecked(AcpAgentRegistry.AgentDef.GEMINI, project);
        FxTestSupport.runOnFx(() -> {
            AdeSetupCheck.Line line = form.setup;
            assertTrue(line.isVisible(), "the failure is said under the folder");
            assertEquals(
                    tr("ade.setup.line", "Gemini CLI", tr("doctor.tip.missing", gone.toString())), line.text.getText());
            assertTrue(form.underFolder.isManaged());
            assertFalse(form.notAFolder.isVisible(), "the folder is there: Start is not held (D8)");
            assertEquals(project, form.request().folder(), "the session still starts in the folder");

            line.openDoctor.fire();
            assertTrue(closed, "the dialog goes first");
            assertEquals(List.of(project), doctorOpened, "Doctor opens on the folder");
        });
    }

    @Test
    void anExpiredTokenIsSaidWithHowToCheckIt() throws Exception {
        settings.setGhPath(
                fakeGh("echo 'The token in hosts.yml is invalid.' >&2; exit 1").toString());
        onGitHub();
        AdeNewSessionDialog.Form form = form(AcpAgentRegistry.AgentDef.GEMINI);
        awaitChecked(AcpAgentRegistry.AgentDef.GEMINI, project);
        FxTestSupport.runOnFx(() -> {
            AdeSetupCheck.Line line = form.setup;
            assertTrue(line.isVisible());
            assertEquals(
                    List.of("github"),
                    line.shownFailures().stream().map(c -> c.id()).toList());
            assertEquals(tr("ade.setup.line", "GitHub CLI", tr("ade.setup.tip.authFailed", "gh")), line.text.getText());
        });
        assertTrue(Files.readString(ghLog).contains("auth status"), "the token was asked of gh");
    }

    @Test
    void allWellShowsNoLineAndTheAnswerIsKeptUntilDoctorRuns() throws Exception {
        settings.setGhPath(fakeGh("echo '{\"hosts\":{\"github.com\":[{\"state\":\"success\",\"active\":true,"
                        + "\"host\":\"github.com\",\"login\":\"octocat\"}]}}'; exit 0")
                .toString());
        onGitHub();
        Path other = Files.createDirectories(dir.resolve("notes"));
        AdeNewSessionDialog.Form form = form(AcpAgentRegistry.AgentDef.GEMINI);
        awaitChecked(AcpAgentRegistry.AgentDef.GEMINI, project);
        FxTestSupport.runOnFx(() -> {
            assertFalse(form.setup.isVisible(), "all well: no line");
            assertFalse(form.underFolder.isManaged(), "and no gap where it would be");
            assertEquals(List.of(), form.setup.shownFailures());
        });
        long asked = Files.readAllLines(ghLog).size();
        assertTrue(asked > 0, "gh was asked");

        FxTestSupport.runOnFx(() -> form.pick(other));
        awaitChecked(AcpAgentRegistry.AgentDef.GEMINI, other);
        FxTestSupport.runOnFx(() -> form.pick(project));
        FxTestSupport.runOnFx(
                () -> assertTrue(AdeSetupCheck.kept(project, AcpAgentRegistry.AgentDef.GEMINI, settings)));
        assertEquals(asked, Files.readAllLines(ghLog).size(), "back on a folder checked: its answer is kept");

        DoctorService.refreshed(); // Doctor's Refresh
        AdeNewSessionDialog.Form again = form(AcpAgentRegistry.AgentDef.GEMINI);
        awaitChecked(AcpAgentRegistry.AgentDef.GEMINI, project);
        assertTrue(Files.readAllLines(ghLog).size() > asked, "after Doctor ran, the folder is asked again");
        FxTestSupport.runOnFx(() -> assertFalse(again.setup.isVisible()));
    }
}
