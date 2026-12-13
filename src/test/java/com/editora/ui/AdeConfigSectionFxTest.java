package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

import javafx.scene.control.Button;

import com.editora.config.RunConfiguration;
import com.editora.project.ProjectServicesRegistry;
import com.editora.terminal.TerminalPalette;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Run pane's run configurations (G13): the project's configurations listed with Start, a kind that needs an IDE
 * window saying why with Open in IDE, Start asking the host and the Running section looking again, a failure said,
 * and a folder with none hiding the section.
 */
@Tag("fx")
class AdeConfigSectionFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static RunConfiguration config(String name, String type, String target) {
        return new RunConfiguration(name, type, target, "", "", "", "", "", "", "", "", "", "", false, "");
    }

    private static final class Host implements AdePaneHost {
        List<RunConfiguration> configs = List.of();
        final List<String> started = new ArrayList<>();
        final List<String> shown = new ArrayList<>();

        @Nullable
        String failure;

        @Override
        public List<RunConfiguration> runConfigurations(Path project) {
            return configs;
        }

        @Override
        public void startConfiguration(
                RunConfiguration config, Path project, Path folder, Consumer<@Nullable String> done) {
            started.add(config.name() + " in " + folder.getFileName());
            done.accept(failure);
        }

        @Override
        public ProjectServicesRegistry.@Nullable Lease lease(Path folder) {
            return null;
        }

        @Override
        public void openInIde(Path folder, Path file, int line) {}

        @Override
        public void showInIde(Path folder, String toolWindow) {
            shown.add(toolWindow);
        }

        @Override
        public boolean ideWindowOn(Path folder) {
            return false;
        }

        @Override
        public void openUrl(String url) {}

        @Override
        public TerminalPanel.Shells shells() {
            return AdePaneHost.NONE.shells();
        }

        @Override
        public TerminalPanel.Config terminalConfig() {
            return AdePaneHost.NONE.terminalConfig();
        }

        @Override
        public TerminalPalette terminalPalette() {
            return AdePaneHost.NONE.terminalPalette();
        }

        @Override
        public boolean confirmClose(String title, List<String> programs) {
            return true;
        }

        @Override
        public Set<Path> liveFolders() {
            return Set.of();
        }

        @Override
        public Executor io() {
            return Runnable::run;
        }
    }

    @Test
    void configurationsAreListedStartedOrSentToTheIde() throws Exception {
        Host host = new Host();
        host.configs = List.of(config("Serve", "shell", "serve.sh"), config("App", "java", ""));
        AdeConfigSection section = FxTestSupport.callOnFx(() -> new AdeConfigSection(host));
        int[] looked = {0};
        Path project = Path.of("/w/app");
        Path tree = Path.of("/w/app-tree");
        FxTestSupport.runOnFx(() -> {
            section.setOnStarted(() -> looked[0]++);
            section.start(project, tree);
        });
        FxTestSupport.drainFx();
        List<String> rows = FxTestSupport.callOnFx(section::rowsText);
        assertEquals("Serve | Shell | " + tr("ade.configs.start"), rows.get(0));
        assertEquals(
                "App | " + tr("ade.configs.needsIde", "Java", tr("ade.configs.ideOnly.java")) + " | "
                        + tr("ade.folderPane.openInIde"),
                rows.get(1));
        assertTrue(FxTestSupport.callOnFx(() -> section.view.isVisible()));

        FxTestSupport.runOnFx(() -> {
            assertEquals(
                    "Serve", java.util.Objects.requireNonNull(section.target()).name(), "the first it can start");
            Button serve = section.button("Serve");
            assertNotNull(serve);
            serve.fire();
        });
        assertEquals(List.of("Serve in app-tree"), host.started, "started in the chat's folder");
        assertEquals(1, looked[0], "the Running section looks again");
        assertEquals(tr("ade.configs.started", "Serve"), FxTestSupport.callOnFx(section::noteText));

        FxTestSupport.runOnFx(
                () -> java.util.Objects.requireNonNull(section.button("App")).fire());
        assertEquals(List.of(AdePaneHost.RUN), host.shown, "the IDE window's Run");
        assertFalse(FxTestSupport.callOnFx(() -> section.startConfig(config("App", "java", ""))));
        assertEquals(tr("ade.configs.ideOnly.java"), FxTestSupport.callOnFx(section::noteText));

        host.failure = "no make";
        FxTestSupport.runOnFx(() -> section.startConfig(config("Build", "make", "")));
        assertEquals("no make", FxTestSupport.callOnFx(section::noteText));
        assertEquals(1, looked[0], "nothing started, nothing to look for");

        FxTestSupport.runOnFx(() -> java.util.Objects.requireNonNull(section.menuOf("Serve"))
                .getItems()
                .getFirst()
                .fire());
        assertEquals(3, host.started.size(), "the row menu's Start, after Serve and the failed Build");

        host.configs = List.of();
        FxTestSupport.runOnFx(() -> section.start(project, project));
        FxTestSupport.drainFx();
        assertFalse(FxTestSupport.callOnFx(() -> section.view.isVisible()), "no configurations: hidden");
        FxTestSupport.runOnFx(section::stop);
        assertFalse(FxTestSupport.callOnFx(() -> section.startConfig(config("Serve", "shell", "x"))));
    }

    /**
     * P7 of docs/ade-redesign-proposals-2026-12-12.md: the empty Run pane offers Run App when the project has a
     * configuration the ADE starts, and Run App starts the first such one in the chat's folder.
     */
    @Test
    void theEmptyRunPanesRunAppStartsTheFirstConfigurationItCan() throws Exception {
        Host host = new Host();
        host.configs = List.of(config("App", "java", ""), config("Serve", "shell", "serve.sh"));
        Path folder = Path.of("/w/app");
        AdeRunTestPane pane = FxTestSupport.callOnFx(() -> {
            AdeRunTestPane p = new AdeRunTestPane(host);
            p.follow(new com.editora.session.TranscriptModel(), folder);
            return p;
        });
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> {
            List<Button> actions = pane.nextActions();
            assertEquals(2, actions.size(), "no test run yet: Run Tests and Run App");
            Button runApp = actions.get(1);
            assertEquals(tr("ade.runTestPane.runApp"), runApp.getText());
            assertTrue(runApp.isVisible(), "a configuration the ADE starts: Run App shows");
            runApp.fire();
        });
        assertEquals(List.of("Serve in app"), host.started, "the first one it can start, in the chat's folder");
        host.configs = List.of(config("App", "java", ""));
        FxTestSupport.runOnFx(() -> pane.follow(new com.editora.session.TranscriptModel(), Path.of("/w/other")));
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> assertFalse(pane.nextActions().get(1).isVisible(), "none it starts: no Run App"));
    }
}
