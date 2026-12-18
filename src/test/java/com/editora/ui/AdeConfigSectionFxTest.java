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
 * window saying it starts in one (and why) and starting there, its menu also offering Show in IDE, one that names
 * nothing to run offering only Show in IDE, Start asking the host and the Running section looking again, the agent's
 * hearing of it said, a failure said, and a folder with none hiding the section.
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
        AdeConfigRuns.@Nullable Found projectRun;
        final List<String> started = new ArrayList<>();
        final List<String> shown = new ArrayList<>();
        boolean ide;

        @Nullable
        String failure;

        @Override
        public List<RunConfiguration> runConfigurations(Path project) {
            return configs;
        }

        @Override
        public AdeConfigRuns.@Nullable Found projectRun(Path folder) {
            return projectRun;
        }

        final List<String> debugged = new ArrayList<>();

        @Override
        public void debugConfiguration(
                RunConfiguration config, Path project, Path folder, Consumer<@Nullable String> done) {
            debugged.add(config.name() + " in " + folder.getFileName());
            done.accept(null);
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
            return ide;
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
        host.configs =
                List.of(config("Serve", "shell", "serve.sh"), config("App", "java", ""), config("Half", "npm", ""));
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
                "App | " + tr("ade.configs.opensIde", "Java", tr("ade.configs.ideOnly.java")) + " | "
                        + tr("ade.configs.start"),
                rows.get(1),
                "no IDE window on the folder: Start opens one");
        assertEquals(
                "Half | " + tr("ade.configs.needsIde", "npm", tr("ade.configs.ideOnly.incomplete")) + " | "
                        + tr("ade.folderPane.openInIde"),
                rows.get(2),
                "nothing to run yet: completed in an IDE window");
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
        assertEquals(
                tr("ade.configs.started", "Serve") + " " + tr("ade.configs.agentHears"),
                FxTestSupport.callOnFx(section::noteText),
                "and the agent hears of it");

        // A Java configuration starts in the IDE window on the folder, as its own Run does.
        FxTestSupport.runOnFx(
                () -> java.util.Objects.requireNonNull(section.button("App")).fire());
        assertEquals(List.of("Serve in app-tree", "App in app-tree"), host.started, "the host starts it there");
        assertEquals(2, looked[0], "the Running section looks again");
        assertEquals(
                tr("ade.configs.startedInIde", "App") + " " + tr("ade.configs.agentHears"),
                FxTestSupport.callOnFx(section::noteText));
        FxTestSupport.runOnFx(() -> {
            var items = java.util.Objects.requireNonNull(section.menuOf("App")).getItems();
            assertEquals(3, items.size(), "Start, Debug (in the IDE window, as Java debugs), and Show in IDE");
            items.get(2).fire();
        });
        assertEquals(List.of(AdePaneHost.RUN), host.shown, "the IDE window's Run");

        assertFalse(FxTestSupport.callOnFx(() -> section.startConfig(config("Half", "npm", ""))));
        assertEquals(tr("ade.configs.ideOnly.incomplete"), FxTestSupport.callOnFx(section::noteText));
        FxTestSupport.runOnFx(() -> {
            var items = java.util.Objects.requireNonNull(section.menuOf("Half")).getItems();
            assertEquals(1, items.size(), "nothing to start: Show in IDE alone");
        });
        assertEquals(2, host.started.size(), "nothing to run: nothing started");

        host.failure = "no make";
        FxTestSupport.runOnFx(() -> section.startConfig(config("Build", "make", "")));
        assertEquals("no make", FxTestSupport.callOnFx(section::noteText));
        assertEquals(2, looked[0], "nothing started, nothing to look for");

        FxTestSupport.runOnFx(() -> java.util.Objects.requireNonNull(section.menuOf("Serve"))
                .getItems()
                .getFirst()
                .fire());
        assertEquals(4, host.started.size(), "the row menu's Start, after Serve, App and the failed Build");

        // With an IDE window on the folder, the row says it starts there.
        host.ide = true;
        FxTestSupport.runOnFx(section::read);
        FxTestSupport.drainFx();
        assertEquals(
                "App | " + tr("ade.configs.inIde", "Java", tr("ade.configs.ideOnly.java")) + " | "
                        + tr("ade.configs.start"),
                FxTestSupport.callOnFx(section::rowsText).get(1));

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
        FxTestSupport.runOnFx(() -> assertFalse(
                pane.nextActions().get(1).isVisible(), "only an IDE kind and no IDE window: Run App opens none"));

        host.ide = true; // an IDE window on the folder: Run App starts the Java configuration there
        FxTestSupport.runOnFx(() -> pane.follow(new com.editora.session.TranscriptModel(), Path.of("/w/third")));
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> {
            Button runApp = pane.nextActions().get(1);
            assertTrue(runApp.isVisible(), "the IDE window starts it");
            runApp.fire();
        });
        assertEquals(List.of("Serve in app", "App in third"), host.started);
    }

    /**
     * A JavaFX project gets no saved run configuration (a plain main-class launch of it fails), so the Run pane had
     * nothing to start: no row and no Run App, though the agent ran it with {@code mvn javafx:run}. The run its pom
     * names is offered then, and Start and Run App start it in the chat's folder.
     */
    @Test
    void aProjectWithNoConfigurationOffersTheRunItsBuildFileNames() throws Exception {
        Host host = new Host();
        host.projectRun =
                new AdeConfigRuns.Found(config("mvn javafx:run", AdeConfigRuns.MAVEN, "javafx:run"), "pom.xml");
        Path folder = Path.of("/w/brisa");
        AdeRunTestPane pane = FxTestSupport.callOnFx(() -> {
            AdeRunTestPane p = new AdeRunTestPane(host);
            p.follow(new com.editora.session.TranscriptModel(), folder);
            return p;
        });
        FxTestSupport.drainFx();
        AdeConfigSection section = pane.configs();
        assertEquals(
                List.of("mvn javafx:run | " + tr("ade.configs.found", "Maven", "pom.xml") + " | "
                        + tr("ade.configs.start")),
                FxTestSupport.callOnFx(section::rowsText));
        assertTrue(FxTestSupport.callOnFx(() -> section.view.isVisible()), "the section shows");
        FxTestSupport.runOnFx(() -> {
            Button runApp = pane.nextActions().get(1);
            assertTrue(runApp.isVisible(), "Run App starts it");
            runApp.fire();
        });
        assertEquals(List.of("mvn javafx:run in brisa"), host.started);
        FxTestSupport.runOnFx(() -> java.util.Objects.requireNonNull(section.button("mvn javafx:run"))
                .fire());
        assertEquals(List.of("mvn javafx:run in brisa", "mvn javafx:run in brisa"), host.started, "and its Start");
        FxTestSupport.runOnFx(() -> {
            Button debug = java.util.Objects.requireNonNull(section.debugButton("mvn javafx:run"));
            assertTrue(debug.isVisible(), "javafx:run starts with its app's JVM waiting for the debugger");
            debug.fire();
        });
        assertEquals(List.of("mvn javafx:run in brisa"), host.debugged);
        assertEquals(
                tr("ade.configs.debugStarted", "mvn javafx:run"),
                FxTestSupport.callOnFx(section::noteText),
                "debugged in the folder, IDE window or not");
        host.debugged.clear();

        // A Maven goal the ADE cannot make wait for the debugger has none.
        host.projectRun = new AdeConfigRuns.Found(config("mvn exec:java", AdeConfigRuns.MAVEN, "exec:java"), "pom.xml");
        FxTestSupport.runOnFx(section::read);
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> {
            assertFalse(java.util.Objects.requireNonNull(section.debugButton("mvn exec:java"))
                    .isVisible());
            assertFalse(section.debugConfig(section.target()));
        });
        assertEquals(List.of(), host.debugged);

        // An npm script read off package.json debugs on the folder's own debugger too (js-debug, as the IDE runs it).
        host.projectRun = new AdeConfigRuns.Found(config("npm run dev", "npm", "dev"), "package.json");
        FxTestSupport.runOnFx(section::read);
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> {
            assertTrue(java.util.Objects.requireNonNull(section.debugButton("npm run dev"))
                    .isVisible());
            assertEquals(
                    2,
                    java.util.Objects.requireNonNull(section.menuOf("npm run dev"))
                            .getItems()
                            .size(),
                    "Start and Debug");
            assertTrue(section.debugConfig(section.target()), "and from the keyboard");
            assertEquals(
                    "npm run dev",
                    java.util.Objects.requireNonNull(section.firstDebuggable()).name());
        });
        assertEquals(List.of("npm run dev in brisa"), host.debugged);
        host.debugged.clear();

        // A Python app read off its files debugs on the folder's own debugger, as a saved Python configuration does.
        host.projectRun = new AdeConfigRuns.Found(
                new RunConfiguration(
                        "python manage.py runserver",
                        "python",
                        "manage.py",
                        "",
                        "",
                        "runserver",
                        "",
                        "",
                        "",
                        "",
                        "",
                        "",
                        "",
                        false,
                        ""),
                "manage.py");
        FxTestSupport.runOnFx(section::read);
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> {
            Button debug = java.util.Objects.requireNonNull(section.debugButton("python manage.py runserver"));
            assertTrue(debug.isVisible(), "Debug beside Start");
            assertEquals(
                    2,
                    java.util.Objects.requireNonNull(section.menuOf("python manage.py runserver"))
                            .getItems()
                            .size(),
                    "Start and Debug");
            assertEquals(
                    "python manage.py runserver",
                    java.util.Objects.requireNonNull(section.firstDebuggable()).name());
            debug.fire();
        });
        assertEquals(List.of("python manage.py runserver in brisa"), host.debugged);
        assertTrue(FxTestSupport.callOnFx(() -> section.debugConfig(section.target())), "and from the keyboard");
        assertEquals(2, host.debugged.size());

        // A saved configuration is the project's own choice: the build file's run is not added beside it.
        host.configs = List.of(config("Serve", "shell", "serve.sh"));
        FxTestSupport.runOnFx(section::read);
        FxTestSupport.drainFx();
        assertEquals(1, FxTestSupport.callOnFx(section::rowsText).size());
    }
}
