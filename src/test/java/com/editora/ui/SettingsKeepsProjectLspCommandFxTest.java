package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import javafx.scene.control.Label;
import javafx.stage.Stage;

import com.editora.command.CommandRegistry;
import com.editora.config.Project;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspServerRegistry;
import com.editora.lsp.LspTestHooks;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Opening Settings must not change which language-server command is in force.
 *
 * <p>The Settings window used to configure the window's {@code LspManager} with the <em>global</em>
 * commands in order to probe them for its status labels. For a trusted project that overrides a command in
 * {@code .editora/settings.json} that counted as a command change: the project's running server was shut
 * down and the next start used the global command — while the status bar and Doctor still showed the
 * project's.
 */
@Tag("fx")
@org.junit.jupiter.api.extension.ExtendWith(OffFxTracked.class)
class SettingsKeepsProjectLspCommandFxTest {

    @TempDir
    Path work;

    @Test
    void openingSettingsLeavesATrustedProjectOverrideConfigured() throws Exception {
        FxTestSupport.bootToolkit();
        Path proj = Files.createDirectories(work.resolve("projP"));
        Files.createDirectories(proj.resolve(".editora"));
        String override = "/usr/bin/env project-pinned-pyright --stdio";
        Files.writeString(
                proj.resolve(".editora/settings.json"), "{\"lspCommands\":{\"python\":\"" + override + "\"}}\n");

        FxWindowFixture fx = FxWindowFixture.create(Files.createTempDirectory(work, "cfg"), shared -> {});
        try {
            Project p = fx.shared.projects().createOrGet("projP", proj);
            fx.shared.getTrustStore().trust(proj);
            fx.shared.getSettings().setLspSupport(true);
            FxTestSupport.runOnFx(() -> fx.windowManager.openOrFocus(p));
            FxTestSupport.drainFx();
            MainController window = controllerFor(fx, p.id());
            LspManager manager = FxTestSupport.field(window, "lspManager");
            LspCoordinator coordinator = FxTestSupport.field(window, "lspCoordinator");
            FxTestSupport.runOnFx(() -> {
                LspTestHooks.useFakeSessions(manager);
                coordinator.applySupport();
            });
            // A project's command is looked at (Editora's own copy?) off the FX thread first (PERF-01): applied then.
            SettingsRig.awaitFx(
                    "the project's command applied",
                    () -> override.equals(LspTestHooks.configuredCommand(manager, "python")));
            assertEquals(override, LspTestHooks.configuredCommand(manager, "python"), "precondition");

            SettingsWindow settings = FxTestSupport.field(window, "settingsWindow");
            Stage stage = FxTestSupport.field(window, "stage");
            FxTestSupport.runOnFx(() -> settings.show(stage)); // the user opens Settings and changes nothing
            // Whatever opening it started lands: its looks off the FX thread (a command applied again is looked at
            // there first, PERF-01) and their answers back on it.
            OffFxTracked.awaitIdle();

            assertEquals(
                    override,
                    LspTestHooks.configuredCommand(manager, "python"),
                    "the project's command must still be the one the manager launches");
            Stage settingsStage = FxTestSupport.field(settings, "stage");
            FxTestSupport.runOnFx(settingsStage::close);
        } finally {
            fx.dispose();
        }
    }

    /**
     * Revoking trust must reach the manager. It used to edit only the trust store: labels and Doctor showed
     * the user's own command while every later start still ran the project-supplied one.
     */
    @Test
    void revokingTrustStopsTheProjectCommandFromBeingLaunched() throws Exception {
        FxTestSupport.bootToolkit();
        Path proj = Files.createDirectories(work.resolve("projR"));
        Files.createDirectories(proj.resolve(".editora"));
        String override = "/usr/bin/env project-pinned-pyright --stdio";
        Files.writeString(
                proj.resolve(".editora/settings.json"), "{\"lspCommands\":{\"python\":\"" + override + "\"}}\n");

        FxWindowFixture fx = FxWindowFixture.create(Files.createTempDirectory(work, "cfg"), shared -> {});
        try {
            Project p = fx.shared.projects().createOrGet("projR", proj);
            fx.shared.getTrustStore().trust(proj);
            fx.shared.getSettings().setLspSupport(true);
            FxTestSupport.runOnFx(() -> fx.windowManager.openOrFocus(p));
            FxTestSupport.drainFx();
            MainController window = controllerFor(fx, p.id());
            LspManager manager = FxTestSupport.field(window, "lspManager");
            LspCoordinator coordinator = FxTestSupport.field(window, "lspCoordinator");
            CommandRegistry registry = FxTestSupport.field(window, "registry");
            FxTestSupport.runOnFx(() -> {
                LspTestHooks.useFakeSessions(manager);
                coordinator.applySupport();
            });
            // A project's command is looked at (Editora's own copy?) off the FX thread first (PERF-01): applied then.
            SettingsRig.awaitFx(
                    "the project's command applied",
                    () -> override.equals(LspTestHooks.configuredCommand(manager, "python")));
            assertEquals(override, LspTestHooks.configuredCommand(manager, "python"), "precondition");

            FxTestSupport.runOnFx(() -> registry.run("workspace.revokeTrust"));
            FxTestSupport.drainFx();

            assertEquals(
                    LspServerRegistry.defaultCommandFor("python"),
                    LspTestHooks.configuredCommand(manager, "python"),
                    "an untrusted folder no longer chooses what runs");
        } finally {
            fx.dispose();
        }
    }

    /**
     * The LSP page shows the global commands; a card says when this window's project file overrides its
     * server, so an edit there that "does nothing" is explained (the project's command is the one running).
     */
    @Test
    void theLspPageSaysWhatTheProjectOverrides() throws Exception {
        FxTestSupport.bootToolkit();
        Path proj = Files.createDirectories(work.resolve("projN"));
        Files.createDirectories(proj.resolve(".editora"));
        String override = "/usr/bin/env project-pinned-pyright --stdio";
        Files.writeString(
                proj.resolve(".editora/settings.json"),
                "{\"lspCommands\":{\"python\":\"" + override + "\"},\"lspEnabled\":{\"rust\":false}}\n");
        FxWindowFixture fx = FxWindowFixture.create(Files.createTempDirectory(work, "cfg"), shared -> {});
        try {
            Project p = fx.shared.projects().createOrGet("projN", proj);
            fx.shared.getTrustStore().trust(proj);
            fx.shared.getSettings().setLspSupport(true);
            FxTestSupport.runOnFx(() -> fx.windowManager.openOrFocus(p));
            FxTestSupport.drainFx();
            MainController window = controllerFor(fx, p.id());
            LspManager manager = FxTestSupport.field(window, "lspManager");
            FxTestSupport.runOnFx(() -> LspTestHooks.useFakeSessions(manager));
            SettingsWindow settings = FxTestSupport.field(window, "settingsWindow");
            Stage stage = FxTestSupport.field(window, "stage");
            FxTestSupport.runOnFx(() -> settings.show(stage));
            FxTestSupport.drainFx();
            Map<String, Label> notes = SettingsRig.control(settings, "lspProjectLabels");
            FxTestSupport.runOnFx(() -> {
                assertEquals(
                        tr("settings.lsp.project.command", override),
                        notes.get("python").getText());
                assertTrue(notes.get("python").isVisible());
                assertEquals(tr("settings.lsp.project.off"), notes.get("rust").getText());
                assertFalse(notes.get("java").isVisible(), "nothing overridden");
                FxTestSupport.<Stage>field(settings, "stage").close();
            });
        } finally {
            fx.dispose();
        }
    }

    private static MainController controllerFor(FxWindowFixture fx, String key) {
        List<?> holders = FxTestSupport.field(fx.windowManager, "windows");
        for (Object h : holders) {
            if (key.equals(FxTestSupport.call(h, "key", new Class<?>[] {}))) {
                return (MainController) FxTestSupport.call(h, "controller", new Class<?>[] {});
            }
        }
        throw new IllegalStateException("no window for " + key);
    }
}
