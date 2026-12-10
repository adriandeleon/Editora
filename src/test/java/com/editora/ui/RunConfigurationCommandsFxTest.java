package com.editora.ui;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import com.editora.config.Breakpoint;
import com.editora.config.ConfigManager;
import com.editora.config.RunConfiguration;
import com.editora.config.Settings;
import com.editora.config.SharedRunConfigs;
import com.editora.dap.DapManager;
import com.editora.editor.EditorBuffer;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspTestHooks;
import com.editora.run.JavaLaunchInfo;
import com.editora.run.JavaMainClass;
import com.editora.run.StackTraceLinks;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The run-configuration commands — Run/Debug Configuration…, Save, Delete, Export, Import, Debug via Build —
 * with their pickers answered in a real in-scene overlay. The configurations used cannot launch anything (a
 * script with no target, a type that does not debug), so what each command dispatched is read from what the
 * Run and Debug coordinators said about it.
 */
@Tag("fx")
@Tag("windows-fx")
class RunConfigurationCommandsFxTest {

    /** How the shared file of {@code dir/proj} is named in messages: from the home folder, with this system's separator. */
    private static final String SHARED_FILE_SHOWN =
            String.join(File.separator, "~", "proj", SharedRunConfigs.DIR, SharedRunConfigs.FILE);

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @TempDir
    Path dir;

    private final List<String> statuses = new ArrayList<>();
    private final List<String> errors = new ArrayList<>();
    private final List<String> runStatuses = new ArrayList<>();
    private final List<String> opened = new ArrayList<>();
    private final List<String> savedBuffers = new ArrayList<>();
    private final List<String> prompts = new ArrayList<>();

    private EditorBuffer active;
    private String suggested;
    private String promptAnswer;
    private Path projectRoot;
    private boolean saveOk = true;

    private ConfigManager config;
    private CommandRegistry registry;
    private OverlayHost overlay;
    private StackPane sceneRoot;
    private LspManager lspManager;
    private DapManager dap;
    private DebugCoordinator debug;
    private RunCoordinator run;
    private RunConfigurationCoordinator coordinator;

    /** The window's side of the Run and Debug coordinators: an active tab and a status bar. */
    private final class CoordinatorHostFake extends CoordinatorHostStub {
        final Settings settings = new Settings();

        @Override
        public Settings settings() {
            return settings;
        }

        @Override
        public EditorBuffer activeBuffer() {
            return active;
        }

        @Override
        public void forEachBuffer(Consumer<EditorBuffer> action) {
            if (active != null) {
                action.accept(active);
            }
        }

        @Override
        public void setStatus(String message) {
            runStatuses.add(message);
        }
    }

    private final class Host implements RunConfigurationCoordinator.Host {
        @Override
        public WindowChromeCoordinator chrome() {
            return null;
        }

        @Override
        public Button runConfigStopButton() {
            return null;
        }

        @Override
        public Button runConfigDebugButton() {
            return null;
        }

        @Override
        public Button runConfigRunButton() {
            return null;
        }

        @Override
        public ComboBox<RunConfiguration> runConfigCombo() {
            return null; // the commands work in a window whose toolbar has not been built
        }

        @Override
        public Stage stage() {
            return null;
        }

        @Override
        public ConfigManager config() {
            return config;
        }

        @Override
        public CommandRegistry registry() {
            return registry;
        }

        @Override
        public SettingsWindow settingsWindow() {
            return null;
        }

        @Override
        public OverlayHost overlayHost() {
            return overlay;
        }

        @Override
        public DebugCoordinator debugCoordinator() {
            return debug;
        }

        @Override
        public String homeCollapsed(String full) {
            return "~" + full.substring(dir.toString().length());
        }

        @Override
        public List<BuildCoordinator> buildCoordinators() {
            return List.of();
        }

        @Override
        public RunCoordinator runCoordinator() {
            return run;
        }

        @Override
        public String readGradleBuildFile(Path root) {
            return "";
        }

        @Override
        public void setStatus(String message) {
            statuses.add(message);
        }

        @Override
        public void setError(String message) {
            errors.add(message);
        }

        @Override
        public EditorBuffer activeBuffer() {
            return active;
        }

        @Override
        public boolean save(EditorBuffer buffer) {
            savedBuffers.add(buffer.getPath().getFileName().toString());
            return saveOk;
        }

        @Override
        public void requestSave() {}

        @Override
        public String programArgsFor(Path path) {
            return "--from " + path.getFileName();
        }

        @Override
        public String suggestedMainClass() {
            return suggested;
        }

        @Override
        public void suggestMainClass(Path file, String text, Consumer<String> then) {
            then.accept(suggested); // the fake answers at once, in place of the off-FX look
        }

        @Override
        public Path windowProjectRoot() {
            return projectRoot;
        }

        @Override
        public void promptText(String title, String label, String initial, Consumer<String> onAccept) {
            prompts.add(title + "|" + initial);
            onAccept.accept(promptAnswer);
        }
    }

    private static final class RunOps implements RunCoordinator.Ops {
        final List<String> edited;

        RunOps(List<String> edited) {
            this.edited = edited;
        }

        @Override
        public void openToolWindow() {}

        @Override
        public void onRunStateChanged() {}

        @Override
        public void editConfiguration(String name) {
            edited.add(name);
        }

        @Override
        public boolean saveBuffer(EditorBuffer buffer) {
            return true;
        }

        @Override
        public String programArgs(Path path) {
            return "";
        }

        @Override
        public void setProgramArgs(Path path, String args) {}

        @Override
        public void openLink(StackTraceLinks.Link link) {}

        @Override
        public Path javaProjectRoot(Path file) {
            return null;
        }

        @Override
        public Path projectRoot() {
            return null;
        }

        @Override
        public boolean javaLaunchAvailable() {
            return false;
        }

        @Override
        public List<RunConfiguration> runConfigurations() {
            return List.of();
        }

        @Override
        public String selectedRunConfigName() {
            return "";
        }

        @Override
        public void resolveJavaMainClasses(Path routingFile, Consumer<List<JavaMainClass>> cb) {}

        @Override
        public void resolveJavaLaunch(Path routingFile, JavaMainClass mainClass, Consumer<JavaLaunchInfo> cb) {}

        @Override
        public boolean mavenProjectAt(Path root) {
            return false;
        }

        @Override
        public boolean gradleProjectAt(Path root) {
            return false;
        }

        @Override
        public void resolveMavenClasspath(Path root, Consumer<List<String>> cb) {}

        @Override
        public void runGradleRunTask(Path root) {}
    }

    private static final class DebugOps implements DebugCoordinator.Ops {
        @Override
        public void openToolWindow() {}

        @Override
        public void editConfiguration(String name) {}

        @Override
        public void toggleToolWindow() {}

        @Override
        public void setToolWindowAvailable(boolean available) {}

        @Override
        public void setStatusDebug(String text) {}

        @Override
        public void setStatusDebugLoading(boolean loading) {}

        @Override
        public boolean saveBuffer(EditorBuffer buffer) {
            return true;
        }

        @Override
        public String programArgs(Path path) {
            return "";
        }

        @Override
        public void openLink(StackTraceLinks.Link link) {}

        @Override
        public void openPath(Path file) {}

        @Override
        public EditorBuffer bufferForPath(Path file) {
            return null;
        }

        @Override
        public List<String> debugWatches() {
            return List.of();
        }

        @Override
        public void persistDebugWatches(List<String> watches) {}

        @Override
        public Map<String, List<Breakpoint>> breakpointMap() {
            return Map.of();
        }

        @Override
        public void saveBreakpoints() {}
    }

    private CoordinatorHostFake windowHost;

    @BeforeEach
    void setUp() throws Exception {
        // Debug's and Run's plans read in place: these tests read what a command said as soon as it returns.
        // ProcessesOffFxThreadFxTest and DebugProgramConsoleFxTest drive the real planner threads.
        DebugPlanning.planner = (name, task) -> task.run();
        config = new ConfigManager(Files.createDirectories(dir.resolve("config")));
        registry = new CommandRegistry();
        lspManager = new LspManager((f, d) -> {}, (t, m) -> {});
        LspTestHooks.useFakeSessions(lspManager);
        lspManager.configure(true, Map.of("java", "jdtls"));
        dap = new DapManager(lspManager);
        FxTestSupport.runOnFx(() -> {
            sceneRoot = new StackPane();
            new Scene(sceneRoot, 900, 600);
            overlay = new OverlayHost();
            overlay.install(sceneRoot);
            windowHost = new CoordinatorHostFake();
            windowHost.settings.setDebugSupport(true);
            windowHost.settings.setLspSupport(true);
            LspCoordinator lsp = new LspCoordinator(windowHost, lspManager, new LspOpsStub());
            lsp.setServerAvailableForTest("java", true);
            dap.configure(true, dir.resolve("no-plugin-here").toString());
            debug = new DebugCoordinator(windowHost, dap, lspManager, lsp, new DebugOps());
            run = new RunCoordinator(windowHost, new RunOps(opened));
            run.planner = (name, task) -> task.run();
            coordinator = new RunConfigurationCoordinator(new Host());
            coordinator.sharedFiles = Runnable::run; // the shared file read and written in place: results at once
            coordinator.runConfigEditor = name -> opened.add("editor:" + name);
        });
        projectRoot = Files.createDirectories(dir.resolve("proj")); // run configurations are a project's
    }

    @AfterEach
    void tearDown() throws Exception {
        DebugPlanning.planner = (name, task) -> Thread.ofVirtual().name(name).start(task);
        FxTestSupport.runOnFx(() -> {
            run.shutdown();
            debug.shutdown();
            dap.shutdown();
        });
        lspManager.close(); // close, not shutdownAll: it also stops the folder watchers (inotify instances)
        // Saves reach the disk on the config writer (PERF-01): let the queued ones land before the temp folder goes.
        config.shared().awaitWrites();
    }

    // --- harness --------------------------------------------------------------------------------------

    private static RunConfiguration script(String name) {
        return new RunConfiguration(name, "shell", "", "", "", "", "", "", "", "", ""); // no target: runs nothing
    }

    /** A make target: a type that runs but does not debug. */
    private static RunConfiguration make(String name) {
        return new RunConfiguration(name, "make", "all", "", "", "", "", "", "", "", "");
    }

    private static RunConfiguration python(String name, String target) {
        return new RunConfiguration(name, "python", target, "", "", "", "", "", "", "", "");
    }

    private void configurations(RunConfiguration... configs) throws Exception {
        FxTestSupport.runOnFx(() -> config.getWorkspaceState().setRunConfigurations(new ArrayList<>(List.of(configs))));
    }

    private List<String> names() throws Exception {
        return FxTestSupport.callOnFx(() -> config.getWorkspaceState().getRunConfigurations().stream()
                .map(RunConfiguration::name)
                .toList());
    }

    /** The picker on screen, or null. FX thread. */
    private Node picker() {
        return sceneRoot.lookup(".command-palette");
    }

    @SuppressWarnings("unchecked")
    private List<String> pickerRows() throws Exception {
        return FxTestSupport.callOnFx(() -> {
            Node card = picker();
            assertNotNull(card, "a picker is showing");
            ListView<RunConfiguration> list = (ListView<RunConfiguration>) card.lookup(".list-view");
            return list.getItems().stream()
                    .map(c -> c.name() + " → " + RunConfigurationCoordinator.runConfigDetail(c))
                    .toList();
        });
    }

    /** Highlights row {@code index} of the picker and presses {@code key} in its field. */
    @SuppressWarnings("unchecked")
    private void answerPicker(int index, KeyCode key) throws Exception {
        FxTestSupport.runOnFx(() -> {
            Node card = picker();
            assertNotNull(card, "a picker is showing");
            ((ListView<RunConfiguration>) card.lookup(".list-view"))
                    .getSelectionModel()
                    .select(index);
            TextField field = (TextField) card.lookup(".text-field");
            field.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", key, false, false, false, false));
        });
        FxTestSupport.drainFx();
    }

    private EditorBuffer buffer(Path file, String source) throws Exception {
        Files.createDirectories(file.getParent());
        Files.writeString(file, source);
        return FxTestSupport.callOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setPath(file);
            b.setContent(source);
            b.markClean();
            active = b;
            return b;
        });
    }

    // --- the pickers ------------------------------------------------------------------------------------

    @Test
    void withNoConfigurationsEveryPickerCommandSaysSo() throws Exception {
        FxTestSupport.runOnFx(() -> {
            coordinator.runSavedConfig();
            coordinator.debugSavedConfig();
            coordinator.deleteRunConfig();
            assertNull(picker(), "no empty picker is shown");
        });

        String none = tr("status.run.noConfigs");
        assertEquals(List.of(none, none, none), statuses);
    }

    /**
     * The No Project window has no run configurations: every command that would list, save, edit or delete one
     * says so instead — even with a list in the global session's state, which is kept, not shown and not
     * dropped. Launching a file from the gutter is the whole story there.
     */
    @Test
    void withoutAProjectEveryConfigurationCommandSaysItNeedsOne() throws Exception {
        configurations(script("Deploy"));
        projectRoot = null;
        buffer(dir.resolve("src/demo/Server.java"), "package demo;\nclass Server {}\n");
        suggested = "demo.Server";
        promptAnswer = "Server";
        FxTestSupport.runOnFx(() -> {
            coordinator.refreshRunConfigs();
            coordinator.runSavedConfig();
            coordinator.debugSavedConfig();
            coordinator.deleteRunConfig();
            coordinator.saveRunConfig();
            coordinator.editRunConfigs();
            assertNull(picker(), "no picker is shown");
        });

        String needs = tr("status.run.configsNeedProjectWindow");
        assertEquals(List.of(needs, needs, needs, needs, needs), statuses);
        assertEquals(List.of(), prompts, "nothing asked for a name");
        assertEquals(List.of(), opened, "the Run Configurations window stays shut");
        assertEquals(List.of("Deploy"), names(), "the saved list is untouched");
        assertTrue(registry.get(RunConfiguration.commandIdFor("Deploy")).isEmpty(), "and has no commands here");
        assertEquals(List.of(), FxTestSupport.callOnFx(coordinator::savedConfigs));
    }

    @Test
    void theRunPickerListsEachConfigurationWithWhatItLaunchesAndRunsTheChosenOne() throws Exception {
        configurations(
                new RunConfiguration("Server", "demo.Server", "", "", "", ""),
                python("Report", "report.py"),
                script("Deploy"));

        FxTestSupport.runOnFx(coordinator::runSavedConfig);
        assertEquals(List.of("Server → demo.Server", "Report → report.py", "Deploy → "), pickerRows());
        answerPicker(2, KeyCode.ENTER);

        assertNull(FxTestSupport.callOnFx(this::picker), "choosing closes the picker");
        assertEquals(List.of(tr("status.run.configNeedsTarget", "Deploy")), runStatuses, "Deploy was the one run");
        assertEquals(List.of("Deploy"), opened, "and its form is opened to put it right");

        runStatuses.clear();
        FxTestSupport.runOnFx(coordinator::runSavedConfig);
        answerPicker(0, KeyCode.ESCAPE);
        assertNull(FxTestSupport.callOnFx(this::picker));
        assertEquals(List.of(), runStatuses, "a dismissed picker runs nothing");
    }

    @Test
    void theDebugPickerDebugsTheChosenConfiguration() throws Exception {
        configurations(script("Deploy"), make("Report"));

        FxTestSupport.runOnFx(coordinator::debugSavedConfig);
        assertEquals(2, pickerRows().size());
        answerPicker(1, KeyCode.ENTER);

        assertEquals(
                List.of(tr("status.debug.configTypeUnsupported", tr("settings.runConfig.type.make"))), runStatuses);
    }

    @Test
    void deletingAConfigurationRemovesItAndItsCommands() throws Exception {
        configurations(script("Deploy"), python("Report", "report.py"));
        FxTestSupport.runOnFx(coordinator::refreshRunConfigs);
        assertTrue(registry.get(RunConfiguration.commandIdFor("Deploy")).isPresent());
        assertTrue(registry.get(RunConfiguration.debugCommandIdFor("Deploy")).isPresent());

        // The pick is asked about first, by name: Cancel keeps the configuration and says nothing.
        try (ConfirmAnswers questions = ConfirmAnswers.cancelling()) {
            FxTestSupport.runOnFx(coordinator::deleteRunConfig);
            answerPicker(0, KeyCode.ENTER);
            assertEquals(
                    List.of(new Confirm.Question(
                            "Delete Run Configuration",
                            null,
                            "Delete the run configuration “Deploy”? This cannot be undone.",
                            "Delete")),
                    questions.asked());
            assertEquals(List.of("Deploy", "Report"), names(), "Cancel deletes nothing");
            assertEquals(List.of(), statuses);
            assertTrue(registry.get(RunConfiguration.commandIdFor("Deploy")).isPresent());

            questions.answer(true);
            FxTestSupport.runOnFx(coordinator::deleteRunConfig);
            answerPicker(0, KeyCode.ENTER);
            assertEquals(2, questions.asked().size(), "asked once for the deletion");
        }

        assertEquals(List.of("Report"), names());
        assertEquals(List.of(tr("status.run.configDeleted", "Deploy")), statuses);
        assertFalse(registry.get(RunConfiguration.commandIdFor("Deploy")).isPresent(), "its palette entry is gone");
        assertFalse(registry.get(RunConfiguration.debugCommandIdFor("Deploy")).isPresent());
        assertTrue(registry.get(RunConfiguration.commandIdFor("Report")).isPresent());
    }

    @Test
    void eachConfigurationGetsARunAndADebugCommandThatDispatchToIt() throws Exception {
        configurations(script("Deploy"), make("Report"));
        FxTestSupport.runOnFx(coordinator::refreshRunConfigs);

        Command runDeploy =
                registry.get(RunConfiguration.commandIdFor("Deploy")).orElseThrow();
        assertEquals(tr("run.config.runCommandTitle", "Deploy"), runDeploy.title());
        assertEquals(
                tr("run.config.debugCommandTitle", "Report"),
                registry.get(RunConfiguration.debugCommandIdFor("Report"))
                        .orElseThrow()
                        .title());
        FxTestSupport.runOnFx(() -> {
            registry.run(RunConfiguration.commandIdFor("Deploy"));
            registry.run(RunConfiguration.debugCommandIdFor("Report"));
        });
        assertEquals(
                List.of(
                        tr("status.run.configNeedsTarget", "Deploy"),
                        tr("status.debug.configTypeUnsupported", tr("settings.runConfig.type.make"))),
                runStatuses);

        // Renamed in Settings: the old ids must not linger in the palette.
        configurations(script("Ship"));
        FxTestSupport.runOnFx(coordinator::refreshRunConfigs);
        assertFalse(registry.get(RunConfiguration.commandIdFor("Deploy")).isPresent());
        assertFalse(registry.get(RunConfiguration.debugCommandIdFor("Report")).isPresent());
        assertTrue(registry.get(RunConfiguration.commandIdFor("Ship")).isPresent());
    }

    @Test
    void withNoToolbarTheSelectionCommandsDoNothingAndEditOpensThePage() throws Exception {
        FxTestSupport.runOnFx(() -> {
            assertNull(coordinator.selectedRunConfig());
            coordinator.onRunSelectedConfig();
            coordinator.onDebugSelectedConfig();
            coordinator.onStopRun();
            coordinator.updateRunConfigButtons();
            coordinator.refreshRunConfigToolbar();
            coordinator.editRunConfigs();
        });

        assertEquals(List.of(), runStatuses);
        assertEquals(List.of("editor:null"), opened, "with nothing selected the page opens on no configuration");
    }

    // --- Save -------------------------------------------------------------------------------------------

    @Test
    void savingAConfigurationNeedsAJavaFileWithAMainMethod() throws Exception {
        FxTestSupport.runOnFx(coordinator::saveRunConfig);
        buffer(dir.resolve("notes.txt"), "text\n");
        FxTestSupport.runOnFx(coordinator::saveRunConfig);
        buffer(dir.resolve("Lib.java"), "class Lib {}\n");
        FxTestSupport.runOnFx(coordinator::saveRunConfig);

        assertEquals(
                List.of(tr("status.run.needJavaFile"), tr("status.run.needJavaFile"), tr("status.run.noMainInFile")),
                statuses);
        assertEquals(List.of(), prompts);
    }

    @Test
    void aSavedConfigurationTakesTheFilesMainClassAndArgumentsUnderTheNameGiven() throws Exception {
        configurations(script("Deploy"));
        buffer(dir.resolve("src/demo/Server.java"), "package demo;\nclass Server {}\n");
        suggested = "demo.Server";

        promptAnswer = "   ";
        FxTestSupport.runOnFx(coordinator::saveRunConfig);
        promptAnswer = null;
        FxTestSupport.runOnFx(coordinator::saveRunConfig);
        assertEquals(List.of("Deploy"), names(), "a blank or cancelled name saves nothing");
        assertEquals(List.of(), statuses);

        promptAnswer = "  Local server ";
        FxTestSupport.runOnFx(coordinator::saveRunConfig);

        assertEquals(tr("run.config.saveTitle") + "|Server", prompts.get(2), "the class's simple name is offered");
        assertEquals(List.of("Deploy", "Local server"), names());
        RunConfiguration saved = FxTestSupport.callOnFx(
                () -> config.getWorkspaceState().getRunConfigurations().get(1));
        assertEquals("demo.Server", saved.mainClass());
        assertEquals("--from Server.java", saved.args());
        assertTrue(saved.isJava());
        assertEquals(List.of(tr("status.run.configSaved", "Local server")), statuses);
        assertTrue(registry.get(RunConfiguration.commandIdFor("Local server")).isPresent());
    }

    // --- Export / Import --------------------------------------------------------------------------------

    @Test
    void exportAndImportNeedAProjectAndSomethingToMove() throws Exception {
        projectRoot = null;
        FxTestSupport.runOnFx(() -> {
            coordinator.exportRunConfigs();
            coordinator.importRunConfigs();
        });
        projectRoot = Files.createDirectories(dir.resolve("proj"));
        FxTestSupport.runOnFx(() -> {
            coordinator.exportRunConfigs();
            coordinator.importRunConfigs();
        });

        assertEquals(
                List.of(
                        tr("status.run.configsNeedProject"),
                        tr("status.run.configsNeedProject"),
                        tr("status.run.noConfigs"),
                        tr("status.run.noSharedConfigs", SHARED_FILE_SHOWN)),
                statuses);
        assertFalse(Files.exists(SharedRunConfigs.fileFor(projectRoot)));
    }

    @Test
    void exportedConfigurationsAreImportedByNameWithoutDuplicates() throws Exception {
        projectRoot = Files.createDirectories(dir.resolve("proj"));
        configurations(script("Deploy"), python("Report", "report.py"));

        FxTestSupport.runOnFx(coordinator::exportRunConfigs);
        assertTrue(Files.isRegularFile(SharedRunConfigs.fileFor(projectRoot)));
        assertEquals(List.of(tr("status.run.configsExported", 2, SHARED_FILE_SHOWN)), statuses);

        // A colleague's window: one configuration of its own, and an older "Report". The import would overwrite
        // that one, so it asks first and says how many: Cancel imports nothing.
        statuses.clear();
        configurations(script("Mine"), python("Report", "old-report.py"));
        try (ConfirmAnswers questions = ConfirmAnswers.cancelling()) {
            FxTestSupport.runOnFx(coordinator::importRunConfigs);
            assertEquals(
                    List.of(new Confirm.Question(
                            "Import Run Configurations",
                            null,
                            "The project has a different version of 1 run configuration of this window. Importing"
                                    + " replaces it. This cannot be undone.",
                            "Replace")),
                    questions.asked());
            assertEquals(List.of("Mine", "Report"), names(), "Cancel imports nothing");
            assertEquals(
                    "old-report.py",
                    FxTestSupport.callOnFx(() -> config.getWorkspaceState()
                            .getRunConfigurations()
                            .get(1)
                            .target()));
            assertEquals(List.of(), statuses);

            questions.answer(true);
            FxTestSupport.runOnFx(coordinator::importRunConfigs);
            assertEquals(2, questions.asked().size());
        }

        assertEquals(List.of("Mine", "Report", "Deploy"), names());
        assertEquals(
                "report.py",
                FxTestSupport.callOnFx(() ->
                        config.getWorkspaceState().getRunConfigurations().get(1).target()),
                "the shared one replaces the same name");
        assertEquals(List.of(tr("status.run.configsImported", 2)), statuses);
        assertTrue(registry.get(RunConfiguration.commandIdFor("Deploy")).isPresent());
    }

    /** An import that only adds, or brings back what the window already has, replaces nothing and asks nothing. */
    @Test
    void anImportThatReplacesNothingAsksNothing() throws Exception {
        projectRoot = Files.createDirectories(dir.resolve("proj"));
        configurations(script("Deploy"), python("Report", "report.py"));
        FxTestSupport.runOnFx(coordinator::exportRunConfigs);
        statuses.clear();

        try (ConfirmAnswers questions = ConfirmAnswers.cancelling()) {
            FxTestSupport.runOnFx(coordinator::importRunConfigs); // the same two, unchanged
            assertEquals(List.of("Deploy", "Report"), names());

            configurations(script("Mine")); // none of the shared names: the import only adds
            FxTestSupport.runOnFx(coordinator::importRunConfigs);
            assertEquals(List.of("Mine", "Deploy", "Report"), names());

            assertEquals(List.of(), questions.asked());
        }
        assertEquals(List.of(tr("status.run.configsImported", 2), tr("status.run.configsImported", 2)), statuses);
    }

    @Test
    void theImportQuestionCountsWhatWouldBeReplaced() {
        assertEquals(
                "The project has a different version of 3 run configurations of this window. Importing replaces them."
                        + " This cannot be undone.",
                RunConfigurationCoordinator.importReplaceQuestion(3, 0).message());
        assertEquals(
                "The project has a different version of 1 deployment of this window. Importing replaces it. This"
                        + " cannot be undone.",
                RunConfigurationCoordinator.importReplaceQuestion(0, 1).message());
        assertEquals(
                new Confirm.Question(
                        "Import Run Configurations",
                        null,
                        "The project has a different version of 1 run configuration and 2 deployments of this"
                                + " window. Importing replaces them. This cannot be undone.",
                        "Replace"),
                RunConfigurationCoordinator.importReplaceQuestion(1, 2));
    }

    @Test
    void anExportThatCannotBeWrittenIsReportedAsAnError() throws Exception {
        projectRoot = Files.writeString(dir.resolve("not-a-folder"), "a file where the project should be");
        configurations(script("Deploy"));

        FxTestSupport.runOnFx(coordinator::exportRunConfigs);

        assertEquals(1, errors.size(), errors.toString());
        assertTrue(
                errors.get(0)
                        .startsWith(tr("status.run.configsExportFailed", "").trim()),
                errors.get(0));
        assertEquals(List.of(), statuses, "nothing claims the export happened");
        assertEquals("a file where the project should be", Files.readString(projectRoot));
    }

    // --- Debug via Build --------------------------------------------------------------------------------

    @Test
    void debugViaBuildSaysWhatItNeedsAtEachStep() throws Exception {
        FxTestSupport.runOnFx(coordinator::debugViaBuild);
        assertEquals(List.of(tr("status.debug.needJvmFile")), statuses);

        statuses.clear();
        buffer(dir.resolve("loose/Loose.java"), "class Loose {}\n");
        FxTestSupport.runOnFx(coordinator::debugViaBuild); // jdtls has no java-debug: nothing to attach with
        assertEquals(List.of(tr("status.debug.javaDebugMissing")), statuses, "the missing piece (review A7)");

        statuses.clear();
        FxTestSupport.runOnFx(() -> {
            dap.setServerProvidesJavaDebug(true);
            coordinator.debugViaBuild();
        });
        assertEquals(List.of(tr("status.debug.noProject")), statuses);

        statuses.clear();
        Path project = Files.createDirectories(dir.resolve("app"));
        Files.writeString(project.resolve("pom.xml"), "<project/>\n");
        EditorBuffer b = buffer(project.resolve("src/main/java/App.java"), "class App {}\n");
        saveOk = false;
        FxTestSupport.runOnFx(() -> {
            b.getFocusedArea().insertText(0, "// edited\n");
            coordinator.debugViaBuild();
        });
        assertEquals(List.of("App.java"), savedBuffers);
        assertEquals(List.of(), statuses, "a refused save stops here");

        saveOk = true;
        FxTestSupport.runOnFx(coordinator::debugViaBuild);
        assertEquals(List.of(tr("status.debug.viaBuildUnsupported")), statuses, "no build tool is on to run it");
    }

    @Test
    void aBuildFileIsReadAsTextAndAMissingOneAsEmpty() throws Exception {
        Path pom = Files.writeString(dir.resolve("pom.xml"), "<project>spring-boot</project>");

        assertEquals("<project>spring-boot</project>", RunConfigurationCoordinator.readTextOrEmpty(pom));
        assertEquals("", RunConfigurationCoordinator.readTextOrEmpty(dir.resolve("missing.xml")));
        assertEquals("", RunConfigurationCoordinator.readTextOrEmpty(dir), "a folder is not a build file");
    }

    // --- Export over the project's shared file ---------------------------------------------------------------

    /** An export asks only when the project's file is there and says something else; Cancel leaves the file. */
    @Test
    void anExportAsksBeforeItReplacesASharedFileThatSaysSomethingElse() throws Exception {
        projectRoot = Files.createDirectories(dir.resolve("proj"));
        Path shared = SharedRunConfigs.fileFor(projectRoot);
        configurations(script("Deploy"), python("Report", "report.py"));
        try (ConfirmAnswers questions = ConfirmAnswers.cancelling()) {
            FxTestSupport.runOnFx(coordinator::exportRunConfigs); // no file yet
            FxTestSupport.runOnFx(coordinator::exportRunConfigs); // the file says exactly this
            assertEquals(List.of(), questions.asked(), "nothing would be lost: nothing is asked");
            String written = Files.readString(shared);

            configurations(script("Deploy")); // this window has one fewer now
            statuses.clear();
            FxTestSupport.runOnFx(coordinator::exportRunConfigs);
            assertEquals(
                    List.of(new Confirm.Question(
                            "Export Run Configurations",
                            null,
                            "Replace the shared file of the project, " + SHARED_FILE_SHOWN
                                    + "? It holds other run configurations than this window"
                                    + " has, and everyone who works on the project gets it. This cannot be undone.",
                            "Replace")),
                    questions.asked());
            assertEquals(written, Files.readString(shared), "Cancel keeps the project's file");
            assertEquals(List.of(), statuses, "and nothing claims an export");

            questions.answer(true);
            FxTestSupport.runOnFx(coordinator::exportRunConfigs);
            assertEquals(2, questions.asked().size(), "asked once for the export");
        }
        assertEquals(
                List.of("Deploy"),
                SharedRunConfigs.load(new ObjectMapper(), projectRoot).stream()
                        .map(RunConfiguration::name)
                        .toList());
        assertEquals(List.of(tr("status.run.configsExported", 1, SHARED_FILE_SHOWN)), statuses);
    }

    // --- a Spring Boot project's configuration (U9) -----------------------------------------------------------

    /** Makes {@code projectRoot} a Spring Boot project whose application class is {@code shop.ShopApplication}. */
    private void springBootProject() throws Exception {
        Files.writeString(
                projectRoot.resolve("pom.xml"),
                "<project><parent><artifactId>spring-boot-starter-parent</artifactId></parent></project>");
        Path src = Files.createDirectories(projectRoot.resolve("src/main/java/shop"));
        Files.writeString(src.resolve("Helper.java"), "package shop;\nclass Helper {}\n");
        Files.writeString(src.resolve("ShopApplication.java"), """
                package shop;

                import org.springframework.boot.autoconfigure.SpringBootApplication;

                @SpringBootApplication
                public class ShopApplication {
                    public static void main(String[] args) {}
                }
                """);
    }

    /**
     * A Spring Boot project that opens with no run configurations is given one for its application class, selected,
     * as IntelliJ does: the toolbar said "No configurations" and Add made a Java one. Once only: removed, it is not
     * made again.
     */
    @Test
    void aSpringBootProjectWithNoConfigurationsIsGivenOneForItsApplicationClass() throws Exception {
        springBootProject();
        FxTestSupport.runOnFx(() -> {
            coordinator.springBootLooks = Runnable::run;
            coordinator.makeSpringBootConfigIfNone();
        });
        com.editora.testkit.Await.until(
                () -> !config.getWorkspaceState().getRunConfigurations().isEmpty(), "the configuration made");
        RunConfiguration made = FxTestSupport.callOnFx(
                () -> config.getWorkspaceState().getRunConfigurations().get(0));
        assertEquals("ShopApplication", made.name());
        assertEquals("spring-boot", made.type());
        assertEquals("shop.ShopApplication", made.mainClass());
        assertTrue(made.liveData());
        assertEquals(
                "ShopApplication",
                FxTestSupport.callOnFx(() -> config.getWorkspaceState().getSelectedRunConfig()));
        assertTrue(FxTestSupport.callOnFx(() -> config.getWorkspaceState().isSpringBootRunConfigMade()));
        assertTrue(FxTestSupport.callOnFx(() -> registry.get(RunConfiguration.commandIdFor("ShopApplication")))
                .isPresent());
        assertEquals(List.of(tr("status.run.springBootConfigMade", "ShopApplication")), statuses);

        // Removed by the user: the next open does not make it again.
        configurations();
        FxTestSupport.runOnFx(() -> coordinator.makeSpringBootConfigIfNone());
        FxTestSupport.drainFx();
        FxTestSupport.drainFx();
        assertEquals(List.of(), names());
    }

    /** Not for a project that is not a Spring Boot one, nor for one that shares configurations of its own. */
    @Test
    void anotherProjectOrOneWithSharedConfigurationsIsGivenNone() throws Exception {
        Path src = Files.createDirectories(projectRoot.resolve("src/main/java/shop"));
        Files.writeString(projectRoot.resolve("pom.xml"), "<project><artifactId>plain</artifactId></project>");
        Files.writeString(
                src.resolve("App.java"),
                "package shop;\n@SpringBootApplication\npublic class App { public static void main(String[] a) {} }\n");
        FxTestSupport.runOnFx(() -> {
            coordinator.springBootLooks = Runnable::run;
            coordinator.makeSpringBootConfigIfNone();
        });
        FxTestSupport.drainFx();
        FxTestSupport.drainFx();
        assertEquals(List.of(), names(), "not a Spring Boot project");

        springBootProject();
        Files.createDirectories(projectRoot.resolve(SharedRunConfigs.DIR));
        Files.writeString(SharedRunConfigs.fileFor(projectRoot), "{\"configurations\":[]}");
        FxTestSupport.runOnFx(() -> coordinator.makeSpringBootConfigIfNone());
        FxTestSupport.drainFx();
        FxTestSupport.drainFx();
        assertEquals(List.of(), names(), "its shared configurations are imported, not made");
        assertFalse(FxTestSupport.callOnFx(() -> config.getWorkspaceState().isSpringBootRunConfigMade()));
    }

    /** The hook a "Create & Run" offer calls: the configuration is added beside the others and handed back. */
    @Test
    void createSpringBootConfigAddsOneBesideTheOthersAndHandsItBack() throws Exception {
        springBootProject();
        configurations(make("Build"));
        List<RunConfiguration> handed = new java.util.concurrent.CopyOnWriteArrayList<>();
        FxTestSupport.runOnFx(() -> {
            coordinator.springBootLooks = Runnable::run;
            coordinator.createSpringBootConfig(handed::add);
        });
        com.editora.testkit.Await.until(() -> !handed.isEmpty(), "the configuration handed back");
        assertEquals("shop.ShopApplication", handed.get(0).mainClass());
        assertEquals(List.of("Build", "ShopApplication"), names());

        // No application class: says so, and hands back nothing.
        Files.delete(projectRoot.resolve("src/main/java/shop/ShopApplication.java"));
        List<Boolean> none = new java.util.concurrent.CopyOnWriteArrayList<>();
        FxTestSupport.runOnFx(() -> coordinator.createSpringBootConfig(c -> none.add(c == null)));
        com.editora.testkit.Await.until(() -> !none.isEmpty(), "answered");
        assertEquals(List.of(true), none);
        assertTrue(statuses.contains(tr("status.run.springBootNoApplication")));
    }

    /** Run Spring Boot App: an app that has a configuration runs it; one that has none gets one made, then run. */
    @Test
    void runSpringBootAppRunsTheConfigurationItHasOrMakesOne() throws Exception {
        springBootProject();
        configurations(make("Build"));
        List<RunConfiguration> ran = new java.util.concurrent.CopyOnWriteArrayList<>();
        FxTestSupport.runOnFx(() -> {
            coordinator.springBootLooks = Runnable::run;
            coordinator.runSpringBootApp(ran::add);
        });
        com.editora.testkit.Await.until(() -> !ran.isEmpty(), "the app run");
        assertEquals("shop.ShopApplication", ran.get(0).mainClass());
        assertEquals(List.of("Build", "ShopApplication"), names(), "made, beside the others");

        ran.clear();
        FxTestSupport.runOnFx(() -> coordinator.runSpringBootApp(ran::add));
        com.editora.testkit.Await.until(() -> !ran.isEmpty(), "the app run again");
        assertEquals("ShopApplication", ran.get(0).name());
        assertEquals(List.of("Build", "ShopApplication"), names(), "never a second one for the same app");
    }

    /** New HTTP Request's port without a running app: the selected Spring Boot configuration's, else the first one's. */
    @Test
    void theSpringBootConfigurationIsTheSelectedOneElseTheFirst() throws Exception {
        RunConfiguration dev = com.editora.run.RunConfigDefaults.springBootApp("shop.ShopApplication", List.of());
        RunConfiguration prod = dev.withName("Prod");
        configurations(make("Build"), dev, prod);
        FxTestSupport.runOnFx(() -> config.getWorkspaceState().setSelectedRunConfig("Build"));
        assertEquals(
                dev.name(),
                FxTestSupport.callOnFx(() -> coordinator.springBootConfig()).name(),
                "the first");

        FxTestSupport.runOnFx(() -> config.getWorkspaceState().setSelectedRunConfig("Prod"));
        assertEquals(
                "Prod",
                FxTestSupport.callOnFx(() -> coordinator.springBootConfig()).name(),
                "the selected");

        configurations(make("Build"));
        assertEquals(null, FxTestSupport.callOnFx(() -> coordinator.springBootConfig()), "none");
    }
}
