package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

import javafx.scene.control.MenuItem;

import com.editora.config.RunConfiguration;
import com.editora.project.ProjectServicesRegistry;
import com.editora.session.TranscriptModel;
import com.editora.terminal.TerminalPalette;
import com.editora.test.TestCounts;
import com.editora.test.TestStatus;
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
 * Debug from the Run pane (docs/ade-debugger.md §2f, phase 4): a failed test with a source has Debug, which asks the
 * host to debug it at its line and shows the Debug pane; one with no source has none; a refusal is said where Run
 * Tests says its own. Each configuration a debugger runs has Debug (a Python or Node.js program on the folder's own
 * debugger, the rest in an IDE window), its row menu too; a shell script has none.
 */
@Tag("fx")
class AdeRunPaneDebugFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static final Path FOLDER = Path.of("/w/app");

    private static RunConfiguration config(String name, String type, String target) {
        return new RunConfiguration(name, type, target, "", "", "", "", "", "", "", "", "", "", false, "");
    }

    private static AdeRunTestPane.Snapshot failedRun() {
        return new AdeRunTestPane.Snapshot(
                "test",
                false,
                1,
                new TestCounts(3, 1, 2, 0, 0, 0),
                List.of(
                        new AdeRunTestPane.Row(
                                "ShelfTest.total",
                                TestStatus.FAILED,
                                4,
                                "expected 3",
                                "at ShelfTest.java:12",
                                "src/test/java/ShelfTest.java",
                                12),
                        new AdeRunTestPane.Row("Plain.run", TestStatus.FAILED, 2, "boom", null, null, 0),
                        new AdeRunTestPane.Row("ShelfTest.empty", TestStatus.PASSED, 1, null, null, null, 0)),
                3);
    }

    @Test
    void aFailedTestWithASourceDebugsAtItsLineAndShowsTheDebugPane() throws Exception {
        Host host = new Host();
        int[] shown = {0};
        AdeRunTestPane pane = FxTestSupport.callOnFx(() -> {
            AdeRunTestPane p = new AdeRunTestPane(host);
            p.setShowDebug(() -> shown[0]++);
            p.follow(new TranscriptModel(), FOLDER);
            p.drawForTest(failedRun());
            return p;
        });
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> {
            assertFalse(pane.debugButton().isVisible(), "no row selected: no Debug under a detail");
            pane.list().getSelectionModel().select(0);
            assertTrue(pane.debugButton().isVisible(), "a failure with a source has Debug");
            pane.debugButton().fire();
        });
        assertEquals(List.of("ShelfTest.java:12 in app"), host.debugged, "the test at its line, in the chat's folder");
        assertEquals(1, shown[0], "the Debug pane shows the session");

        FxTestSupport.runOnFx(() -> {
            pane.list().getSelectionModel().select(1);
            assertFalse(pane.debugButton().isVisible(), "no source: nothing to debug at");
            assertFalse(pane.debugSelected());
            assertEquals(tr("ade.runTestPane.debugNoSource"), pane.runNoteText());
            pane.list().getSelectionModel().select(2);
            assertFalse(pane.debugButton().isVisible(), "a test that passed has no Debug");
        });

        com.editora.command.CommandRegistry registry = new com.editora.command.CommandRegistry();
        AdeRunTestPane.register(registry, () -> pane);
        FxTestSupport.runOnFx(() -> {
            pane.list().getSelectionModel().select(0);
            assertTrue(registry.run(AdeRunTestPane.DEBUG_TEST), "Run: Debug Test");
        });
        assertEquals(2, host.debugged.size(), "the selected test, from the palette");
        assertEquals(2, shown[0], "which shows the Debug pane too");
        host.debugged.remove(1);
        shown[0] = 1;

        host.refusal = "Debugging is off in Settings (Debugging).";
        FxTestSupport.runOnFx(() -> {
            pane.list().getSelectionModel().clearSelection();
            assertTrue(pane.debugSelected(), "none selected: the first that failed");
        });
        assertEquals(2, host.debugged.size());
        assertEquals(host.refusal, FxTestSupport.callOnFx(pane::runNoteText), "why it did not start");
        assertEquals(1, shown[0], "nothing started: the Debug pane stays as it was");
    }

    @Test
    void eachConfigurationADebuggerRunsHasDebugTheRestNone() throws Exception {
        Host host = new Host();
        host.configs = List.of(
                config("Py", "python", "app.py"), config("App", "java", ""), config("Serve", "shell", "serve.sh"));
        int[] shown = {0};
        AdeRunTestPane pane = FxTestSupport.callOnFx(() -> {
            AdeRunTestPane p = new AdeRunTestPane(host);
            p.setShowDebug(() -> shown[0]++);
            p.follow(new TranscriptModel(), FOLDER);
            return p;
        });
        FxTestSupport.drainFx();
        AdeConfigSection section = pane.configs();
        FxTestSupport.runOnFx(() -> {
            assertTrue(Objects.requireNonNull(section.debugButton("Py")).isVisible(), "Python debugs here");
            assertTrue(Objects.requireNonNull(section.debugButton("App")).isVisible(), "Java debugs in an IDE window");
            assertFalse(Objects.requireNonNull(section.debugButton("Serve")).isVisible(), "no debugger runs a shell");
            assertEquals(
                    List.of(menuTitle("command.ade.run.startConfig"), menuTitle("command.ade.run.debugConfig")),
                    titles(Objects.requireNonNull(section.menuOf("Py")).getItems()));
            assertFalse(
                    titles(Objects.requireNonNull(section.menuOf("Serve")).getItems())
                            .contains(menuTitle("command.ade.run.debugConfig")),
                    "the shell script's menu has no Debug");
            Objects.requireNonNull(section.debugButton("Py")).fire();
        });
        assertEquals(List.of("Py in app"), host.debuggedConfigs);
        assertEquals(tr("ade.configs.debugStarted", "Py"), FxTestSupport.callOnFx(section::noteText));
        assertEquals(1, shown[0], "the Debug pane shows the session");

        FxTestSupport.runOnFx(
                () -> Objects.requireNonNull(section.debugButton("App")).fire());
        assertEquals(List.of("Py in app", "App in app"), host.debuggedConfigs);
        assertEquals(tr("ade.configs.debugInIde", "App"), FxTestSupport.callOnFx(section::noteText));

        host.refusal = "Python debugging needs debugpy.";
        FxTestSupport.runOnFx(
                () -> Objects.requireNonNull(section.debugButton("Py")).fire());
        assertEquals(host.refusal, FxTestSupport.callOnFx(section::noteText), "why it did not start");
        assertEquals(2, shown[0], "a refusal shows no Debug pane");

        FxTestSupport.runOnFx(() -> assertEquals(
                "Py", Objects.requireNonNull(section.firstDebuggable()).name(), "Debug App: the one debugged here"));

        host.refusal = null;
        com.editora.command.CommandRegistry registry = new com.editora.command.CommandRegistry();
        AdeRunTestPane.register(registry, () -> pane);
        FxTestSupport.runOnFx(() -> assertTrue(registry.run(AdeConfigSection.DEBUG), "Run: Debug Configuration"));
        assertEquals("Py in app", host.debuggedConfigs.getLast(), "none chosen: the first debugged here");
        FxTestSupport.runOnFx(() -> {
            assertFalse(section.debugConfig(null));
            assertFalse(section.debugConfig(config("Serve", "shell", "serve.sh")), "no debugger runs it");
            assertFalse(section.debugConfig(config("Half", "python", "")), "nothing to run yet");
            assertEquals(tr("ade.configs.ideOnly.incomplete"), section.noteText());
        });
    }

    /** A command's title as a row menu shows it: without its "Prefix: " (RowMenus). */
    private static String menuTitle(String key) {
        String title = tr(key);
        int colon = title.indexOf(": ");
        return colon < 0 ? title : title.substring(colon + 2);
    }

    private static List<String> titles(List<MenuItem> items) {
        List<String> out = new ArrayList<>();
        for (MenuItem i : items) {
            out.add(i.getText());
        }
        return out;
    }

    /** A host that records what it was asked to debug and answers with {@link #refusal}. */
    private static final class Host implements AdePaneHost {
        List<RunConfiguration> configs = List.of();
        final List<String> debugged = new ArrayList<>();
        final List<String> debuggedConfigs = new ArrayList<>();

        @Nullable
        String refusal;

        @Override
        public void debugTest(Path folder, Path file, int line, Consumer<@Nullable String> done) {
            assertNotNull(file.getParent());
            assertTrue(file.startsWith(folder), "the source resolved against the folder: " + file);
            debugged.add(file.getFileName() + ":" + line + " in " + folder.getFileName());
            done.accept(refusal);
        }

        @Override
        public void debugConfiguration(
                RunConfiguration config, Path project, Path folder, Consumer<@Nullable String> done) {
            debuggedConfigs.add(config.name() + " in " + folder.getFileName());
            done.accept(refusal);
        }

        @Override
        public List<RunConfiguration> runConfigurations(Path project) {
            return configs;
        }

        @Override
        public ProjectServicesRegistry.@Nullable Lease lease(Path folder) {
            return null;
        }

        @Override
        public void openInIde(Path folder, Path file, int line) {}

        @Override
        public void showInIde(Path folder, String toolWindow) {}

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
}
