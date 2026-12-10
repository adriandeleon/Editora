package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.stage.Stage;
import javafx.util.Duration;
import javafx.util.StringConverter;

import com.editora.build.BuildDebug;
import com.editora.build.BuildTool;
import com.editora.build.GradleApplication;
import com.editora.build.GradleDebugInit;
import com.editora.build.SpringBoot;
import com.editora.build.SpringBootRun;
import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import com.editora.config.ConfigManager;
import com.editora.config.Deployment;
import com.editora.config.RunConfiguration;
import com.editora.config.SharedRunConfigs;
import com.editora.config.Snapshots;
import com.editora.editor.EditorBuffer;
import com.editora.editor.UiZoom;
import com.editora.maven.PomBuildConfig;
import com.editora.perf.OffFx;
import com.editora.process.BlockingTasks;
import com.editora.process.ExecTargets;
import com.editora.run.MainMethodScanner;
import com.editora.run.RunConfigDefaults;
import com.editora.run.RunConfigToolbar;
import com.editora.run.ScriptRunCommand;
import com.editora.test.TestDebug;
import com.editora.test.TestSourceLocator;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/** Owns run-configuration selection, toolbar state and launch actions. */
final class RunConfigurationCoordinator {
    interface Host {
        WindowChromeCoordinator chrome();

        Button runConfigStopButton();

        Button runConfigDebugButton();

        Button runConfigRunButton();

        ComboBox<RunConfiguration> runConfigCombo();

        Stage stage();

        ConfigManager config();

        CommandRegistry registry();

        SettingsWindow settingsWindow();

        OverlayHost overlayHost();

        DebugCoordinator debugCoordinator();

        String homeCollapsed(String full);

        List<BuildCoordinator> buildCoordinators();

        RunCoordinator runCoordinator();

        String readGradleBuildFile(Path root);

        void setStatus(String message);

        void setError(String message);

        @Nullable
        EditorBuffer activeBuffer();

        /** A test stand-in's save, answered at once; the app saves through {@link #saveThen}. */
        default boolean save(EditorBuffer buffer) {
            return false;
        }

        /** Saves {@code buffer} off the FX thread, then tells {@code then} on it whether it went through (PERF-01). */
        default void saveThen(EditorBuffer buffer, Consumer<Boolean> then) {
            then.accept(save(buffer));
        }

        void requestSave();

        String programArgsFor(@Nullable Path path);

        @Nullable
        String suggestedMainClass();

        /**
         * Hands {@code then} (FX thread) the main class a run configuration of Java {@code file} with text
         * {@code text} starts from, looked for off the FX thread ({@link #suggestedMainClass(Path, String)}).
         */
        default void suggestMainClass(Path file, String text, Consumer<@Nullable String> then) {
            OffFx.then(
                    "run-config-main",
                    () -> RunConfigurationCoordinator.suggestedMainClass(file, text),
                    a -> then.accept(a.value()));
        }

        /** A configuration for the active Python or shell script, or null. */
        default com.editora.config.@Nullable RunConfiguration suggestedScriptConfiguration() {
            return null;
        }

        @Nullable
        Path windowProjectRoot();

        void promptText(String title, String label, String initial, Consumer<String> onAccept);
    }

    private final Host host;

    RunConfigurationCoordinator(Host host) {
        this.host = host;
    }

    /**
     * Whether this window can have run configurations at all: only a project window can.
     *
     * <p>A run configuration is a project's launch — its build, its working folder, its shared
     * {@code .editora/run-configurations.json}. The No Project window has none of that, so there a launch is
     * the gutter ▶ on a script or a compact Java file and nothing more: no toolbar group, no saved list, no
     * per-configuration commands. Configurations the global session saved before this rule stay in its state
     * untouched; they are only not offered.
     */
    boolean available() {
        return host.windowProjectRoot() != null;
    }

    /** This window's saved run configurations — none outside a project (see {@link #available()}). */
    List<RunConfiguration> savedConfigs() {
        return available() ? List.copyOf(host.config().getWorkspaceState().getRunConfigurations()) : List.of();
    }

    /** True, after saying why, when this window has no project to hold run configurations. */
    private boolean refuseWithoutProject() {
        if (available()) {
            return false;
        }
        host.setStatus(tr("status.run.configsNeedProjectWindow"));
        return true;
    }

    /**
     * The dropdown's trailing "Edit Configurations…" row.
     *
     * <p>A sentinel item rather than a fifth toolbar button: the dropdown is where you already are when you
     * want to change the thing you just picked, and it is where every IDE puts this. Compared by
     * <b>identity</b>, never by name — a real configuration a user happens to name "Edit Configurations…"
     * must still behave like a configuration.
     *
     * <p>It is not a selectable value. Choosing it reverts the selection (on the next pulse) and opens the
     * Run Configurations window; until that revert runs the combo holds it, so {@link #selectedRunConfig}
     * reads it as no selection.
     */
    static final RunConfiguration EDIT_CONFIGS_ROW = new RunConfiguration("", "", "", "", "", "");

    /** True while the value listener is reverting a click on {@link #EDIT_CONFIGS_ROW}, so it ignores itself. */
    boolean revertingRunConfigRow;

    /**
     * Opens the Run Configurations page on a named configuration (null ⇒ whatever was selected there).
     *
     * <p>The single indirection for all three routes to that page — the dropdown's
     * {@link #EDIT_CONFIGS_ROW}, and the Run and Debug guards that take you to a configuration too
     * incomplete to launch. Always {@link #openRunConfigEditor} in production.
     *
     * <p>A seam (the {@code *ForTest} shape used by {@code LanguageServerSession.attachForTest} and
     * {@code DoctorCoordinator.probeOverrideForTest}) because opening the real Settings window builds every
     * page: tests that drove it passed alone and timed out under the full suite. Measured, not assumed —
     * both times.
     */
    Consumer<String> runConfigEditor = this::openRunConfigEditor;

    void openRunConfigEditor(String name) {
        host.suggestedMainClass(); // looked for off the FX thread now, so the window's Add finds it known
        host.settingsWindow().showRunConfigs(name, host.stage());
    }

    /** Project root the makefile probe last ran for, so it runs once per root rather than per refresh. */
    @Nullable
    Path makefileProbedRoot;

    /** Whether {@link #makefileProbedRoot} holds a makefile — the cached answer for that root. */
    boolean makefileAtProjectRoot;

    /**
     * True while {@link #refreshRunConfigs()} is repopulating the selector, so its value listener can tell a
     * programmatic reset from a user's choice.
     *
     * <p>Without this the listener persisted on every repopulation — including the one during {@code init},
     * which runs <em>before</em> {@code setWindowContext} points the config at this window's session file. It
     * therefore wrote the default, empty workspace state over the saved one and wiped the open-file list.
     * Caught by {@code NoSessionStartupFxTest}, which exists for exactly that class of clobber.
     */
    boolean populatingRunConfigs;

    /** Width of the toolbar's run-configuration selector — see {@code setupRunConfigCombo}. */
    static final double RUN_CONFIG_COMBO_WIDTH = 150;

    /**
     * A configuration's detail line in the pickers: what it actually launches.
     *
     * <p>This slot used to hold the {@code run}/{@code debug} tag. With that gone the useful thing to show is
     * the target itself — which also disambiguates two configurations that differ only in their arguments.
     * No i18n: a class name and a script path are technical identifiers, not prose.
     */
    static String runConfigDetail(RunConfiguration cfg) {
        String what = cfg.isJava() ? cfg.mainClass() : cfg.target();
        return cfg.isDeployed() ? tr("run.config.detailDeployed", what, cfg.deployment()) : what;
    }

    /** {@code run.config}: pick a saved configuration and run it. */
    void runSavedConfig() {
        if (refuseWithoutProject()) {
            return;
        }
        if (host.config().getWorkspaceState().getRunConfigurations().isEmpty()) {
            host.setStatus(tr("status.run.noConfigs"));
            return;
        }
        QuickOpen<RunConfiguration> picker = new QuickOpen<>(
                tr("run.config.title"),
                tr("run.config.prompt"),
                () -> List.copyOf(host.config().getWorkspaceState().getRunConfigurations()),
                RunConfiguration::name,
                RunConfigurationCoordinator::runConfigDetail,
                cfg -> {
                    if (cfg != null) {
                        host.runCoordinator().runConfig(cfg);
                    }
                });
        picker.setOverlayHost(host.overlayHost());
        picker.show(host.stage());
    }

    /** {@code debug.config}: pick a saved configuration and debug it — the same entries, the other verb. */
    void debugSavedConfig() {
        if (refuseWithoutProject()) {
            return;
        }
        if (host.config().getWorkspaceState().getRunConfigurations().isEmpty()) {
            host.setStatus(tr("status.run.noConfigs"));
            return;
        }
        QuickOpen<RunConfiguration> picker = new QuickOpen<>(
                tr("run.config.debugPickerTitle"),
                tr("run.config.prompt"),
                () -> List.copyOf(host.config().getWorkspaceState().getRunConfigurations()),
                RunConfiguration::name,
                RunConfigurationCoordinator::runConfigDetail,
                cfg -> {
                    if (cfg != null) {
                        host.debugCoordinator().debugConfig(cfg);
                    }
                });
        picker.setOverlayHost(host.overlayHost());
        picker.show(host.stage());
    }

    /** Renders the selector's rows by name and remembers the choice across restarts. */
    void setupRunConfigCombo() {
        host.runConfigCombo().getStyleClass().add("run-config-combo");
        host.runConfigCombo().setPromptText(tr("toolbar.runConfig.none"));
        // Bounded, because the toolbar is saturated: JavaFX pushes what does not fit into the ">>" overflow
        // popup, and an unbounded ComboBox sized to its widest configuration name would evict several
        // buttons — or itself. A fixed, modest width keeps the whole run group on the bar at normal window
        // sizes; long names still show in full in the dropdown.
        UiZoom.prefWidth(host.runConfigCombo(), RUN_CONFIG_COMBO_WIDTH);
        UiZoom.minWidth(host.runConfigCombo(), RUN_CONFIG_COMBO_WIDTH);
        UiZoom.maxWidth(host.runConfigCombo(), RUN_CONFIG_COMBO_WIDTH);
        host.runConfigCombo().setConverter(new StringConverter<>() {
            @Override
            public String toString(RunConfiguration cfg) {
                if (cfg == null) {
                    return "";
                }
                if (cfg == EDIT_CONFIGS_ROW) {
                    return tr("toolbar.runConfig.edit");
                }
                // Just the name: the row no longer carries a run/debug tag, because the two buttons beside
                // this combo are what choose between them.
                return cfg.name();
            }

            @Override
            public com.editora.config.@Nullable RunConfiguration fromString(String s) {
                return null; // not editable
            }
        });
        host.runConfigCombo().valueProperty().addListener((o, was, now) -> {
            if (revertingRunConfigRow) {
                return; // our own revert below, not a choice
            }
            if (populatingRunConfigs) {
                updateRunConfigButtons(); // a rebuild, not a choice: reflect it but persist nothing
                return;
            }
            if (now == EDIT_CONFIGS_ROW) {
                // Put the real selection back, so nothing downstream — the Run buttons, the persisted
                // selectedRunConfig, a launch — ever sees the sentinel as the chosen configuration. Later, not
                // here: this runs inside the popup list's own selection change, and reverting to null (no
                // configurations yet) emptied that selection under the click. JavaFX's ListViewBehavior then
                // threw IndexOutOfBoundsException and the list stayed on this row, so picking it again was no
                // change and the editor never reopened (RunConfigToolbarFxTest).
                Platform.runLater(() -> {
                    if (host.runConfigCombo().getValue() != EDIT_CONFIGS_ROW) {
                        return; // a refresh already replaced it
                    }
                    revertingRunConfigRow = true;
                    try {
                        host.runConfigCombo().setValue(was == EDIT_CONFIGS_ROW ? null : was);
                    } finally {
                        revertingRunConfigRow = false;
                    }
                    editRunConfigs();
                });
                return;
            }
            host.config().getWorkspaceState().setSelectedRunConfig(now == null ? "" : now.name());
            host.requestSave();
            updateRunConfigButtons();
        });
    }

    /**
     * Rebuilds the toolbar selector from the saved configurations and re-registers <b>two</b> synthetic
     * commands per configuration — {@code run.config.<slug>} and {@code debug.config.<slug>} — so each is
     * palette-visible and can be given a keybinding, the same shape macros ({@code macro.run.*}) and
     * external tools already use.
     *
     * <p>Two rather than one because a command id is what a keybinding binds to. A configuration used to
     * declare a {@code kind}, and the single command honoured it; that was the only way to bind a key that
     * debugged a named configuration, and it came at the cost of making such an entry impossible to plain-run
     * from the toolbar. A command each gives both without the trade.
     *
     * <p>Called after any change to the list: the save/delete commands, and every settings apply (the
     * Settings page edits the same list).
     */
    void refreshRunConfigs() {
        List<RunConfiguration> configs = savedConfigs(); // none in the No Project window

        // Drop stale synthetic commands before re-registering, or a renamed configuration would leave its old
        // id behind in the palette pointing at something that no longer exists. Both prefixes: missing one
        // here would strand every debug twin the moment a configuration was renamed.
        List<String> stale = new ArrayList<>();
        for (Command c : host.registry().all()) {
            if (c.id().startsWith(RunConfiguration.COMMAND_PREFIX)
                    || c.id().startsWith(RunConfiguration.DEBUG_COMMAND_PREFIX)) {
                stale.add(c.id());
            }
        }
        stale.forEach(host.registry()::remove);
        for (RunConfiguration cfg : configs) {
            host.registry()
                    .register(Command.of(
                            RunConfiguration.commandIdFor(cfg.name()),
                            tr("run.config.runCommandTitle", cfg.name()),
                            () -> host.runCoordinator().runConfig(cfg)));
            host.registry()
                    .register(Command.of(
                            RunConfiguration.debugCommandIdFor(cfg.name()),
                            tr("run.config.debugCommandTitle", cfg.name()),
                            () -> host.debugCoordinator().debugConfig(cfg)));
        }

        if (host.runConfigCombo() == null) {
            return;
        }
        RunConfiguration previous = host.runConfigCombo().getValue();
        populatingRunConfigs = true;
        try {
            repopulate(configs, previous);
        } finally {
            populatingRunConfigs = false;
        }
        updateRunConfigButtons();
        refreshRunConfigToolbar(); // saved configurations keep the group visible even in a plain folder
    }

    /** Replaces the selector's items, re-selecting the previous choice by name. */
    void repopulate(List<RunConfiguration> configs, RunConfiguration previous) {
        // One setAll, not setAll-then-add. The sentinel is always offered — including with no configurations
        // at all, where it is how you make the first — and building the row list first means the combo's items
        // never pass through a state that is missing it. Two mutations fire two change events, and the popup's
        // own ListView is a listener on them: a combo whose items shrink under a selection in flight is the
        // shape that makes JavaFX's ListViewBehavior read a stale added-range and throw
        // IndexOutOfBoundsException out to the uncaught handler (reproduced against JavaFX 26 in
        // ComboItemsMutationFxTest). The crash seen in the wild turned out to be the Edit row's revert emptying
        // the selection mid-click (see setupRunConfigCombo); this still closes the other place with the shape.
        List<RunConfiguration> rows = new ArrayList<>(configs);
        rows.add(EDIT_CONFIGS_ROW);
        host.runConfigCombo().getItems().setAll(rows);
        // Re-select by name: the list is rebuilt from the store on every refresh, so the old instance is not
        // the same object even when the configuration is unchanged. Searches `configs`, not the combo's items,
        // so the sentinel can never be re-selected — it has a blank name and would otherwise match an unnamed
        // configuration.
        RunConfiguration reselect = null;
        String wanted = previous != null && previous != EDIT_CONFIGS_ROW
                ? previous.name()
                : host.config().getWorkspaceState().getSelectedRunConfig();
        for (RunConfiguration cfg : configs) {
            if (cfg.name().equals(wanted)) {
                reselect = cfg;
                break;
            }
        }
        host.runConfigCombo().setValue(reselect != null ? reselect : (configs.isEmpty() ? null : configs.get(0)));
    }

    /**
     * Shows or hides the toolbar's whole run-configuration group per {@link com.editora.run.RunConfigToolbar#visible}.
     *
     * <p>Re-run whenever any of its inputs can have moved: a build tool detected or lost (the
     * {@code BuildCoordinator.Ops} hook), the configuration list edited, the project switched, and every
     * chrome pass (which is also every toolbar rebuild, which re-adds the group to the tail).
     */
    void refreshRunConfigToolbar() {
        if (host.runConfigCombo() == null) {
            return; // called before the FXML is injected
        }
        boolean show = RunConfigToolbar.visible(
                host.chrome().simpleModeActive(),
                isLaunchableContext(),
                savedConfigs().size());
        for (Node n : new Node[] {
            host.runConfigCombo(), host.runConfigRunButton(), host.runConfigDebugButton(), host.runConfigStopButton()
        }) {
            if (n != null) {
                n.setVisible(show);
                n.setManaged(show);
            }
        }
        // The group lives in the tail, which has no separators to orphan — but this runs on the same passes
        // that hide other icons, and the walk is cheap and self-correcting.
        host.chrome().collapseToolbarSeparators();
    }

    /**
     * Whether this window's project root holds a makefile, cached per root.
     *
     * <p>The probe is a stat, but the visibility refresh runs on the tab-switch/focus/save cadence and the
     * root changes far more rarely than that. A remote root's stats are network round trips, so there it is
     * asked once off the FX thread — no makefile until the answer comes, then the toolbar is refreshed.
     */
    boolean projectHasMakefile() {
        Path root = host.windowProjectRoot();
        if (root == null) {
            makefileProbedRoot = null;
            return false;
        }
        if (!root.equals(makefileProbedRoot)) {
            makefileProbedRoot = root;
            makefileAtProjectRoot = false;
            // Looked for off the FX thread, here as on a remote host (PERF-01, Pauta 6.2.0); the toolbar is
            // refreshed when it lands.
            OffFx.then("makefile-probe", () -> RunConfigToolbar.hasMakefile(root), a -> {
                if (Boolean.TRUE.equals(a.value()) && root.equals(makefileProbedRoot)) {
                    makefileAtProjectRoot = true;
                    refreshRunConfigToolbar();
                }
            });
        }
        return makefileAtProjectRoot;
    }

    /**
     * Whether this window is pointed at something launchable — see
     * {@link com.editora.run.RunConfigToolbar#launchable}.
     *
     * <p>Each build tool is asked separately rather than folding them through {@link #anyBuildDetected()},
     * because with a project open <em>where</em> the marker was found decides the answer, not merely that one
     * was.
     */
    boolean isLaunchableContext() {
        Path project = host.windowProjectRoot();
        boolean makefile = projectHasMakefile();
        for (BuildCoordinator c : host.buildCoordinators()) {
            Path marker = c.isEnabled() ? c.markerRoot() : null;
            if (RunConfigToolbar.launchable(project, marker, makefile)) {
                return true;
            }
        }
        // No tool detected anything; a makefile at the project root still makes it launchable.
        return RunConfigToolbar.launchable(project, null, makefile);
    }

    /** Enables the toolbar Run/Debug buttons only when a configuration is selected; Stop only while running. */
    void updateRunConfigButtons() {
        boolean hasSelection =
                host.runConfigCombo() != null && host.runConfigCombo().getValue() != null;
        String rerun = rerunPrompt(hasSelection, host.runCoordinator().rerunnableLabel());
        if (host.runConfigCombo() != null) {
            // With nothing saved or selected, the last run stands in (IntelliJ keeps a temporary configuration): a ▶
            // in the gutter left "No configurations" and a disabled ▶ here.
            host.runConfigCombo()
                    .setPromptText(
                            rerun != null ? tr("toolbar.runConfig.lastRun", rerun) : tr("toolbar.runConfig.none"));
        }
        if (host.runConfigRunButton() != null) {
            host.runConfigRunButton().setDisable(!hasSelection && rerun == null);
            host.runConfigDebugButton().setDisable(!hasSelection);
            host.runConfigStopButton().setDisable(!host.runCoordinator().isRunning());
        }
    }

    /** The last run the toolbar's ▶ reruns: {@code lastRun} while nothing is selected, else null. Pure. */
    static @Nullable String rerunPrompt(boolean hasSelection, @Nullable String lastRun) {
        return hasSelection ? null : lastRun;
    }

    /**
     * Opens the Run Configurations window on the configuration the dropdown currently has selected.
     *
     * <p>Reached from the dropdown's "Edit Configurations…" row and the {@code run.editConfigs} command. With
     * nothing selected it opens the page, which is also how you create the first configuration.
     */
    void editRunConfigs() {
        if (refuseWithoutProject()) {
            return;
        }
        RunConfiguration selected =
                host.runConfigCombo() == null ? null : host.runConfigCombo().getValue();
        String name = selected == null || selected == EDIT_CONFIGS_ROW ? null : selected.name();
        runConfigEditor.accept(name);
    }

    /** The configuration the toolbar's Run/Debug buttons act on, or null with nothing selected. */
    com.editora.config.@Nullable RunConfiguration selectedRunConfig() {
        RunConfiguration value =
                host.runConfigCombo() == null ? null : host.runConfigCombo().getValue();
        return value == EDIT_CONFIGS_ROW ? null : value; // the Edit row, until its revert runs
    }

    /** Runs the selected configuration. The button chooses the verb; the configuration never does. */
    void onRunSelectedConfig() {
        runSelectedConfig();
    }

    /** Debugs the selected configuration — the same entry, the other verb. */
    void onDebugSelectedConfig() {
        debugSelectedConfig();
    }

    /** Run: Run Selected Configuration. With none selected (or none saved) it says so. */
    void runSelectedConfig() {
        RunConfiguration cfg = selectedRunConfig();
        if (cfg == null && host.runCoordinator().rerunnableLabel() != null) {
            host.runCoordinator().rerunLast(); // the last run, which the dropdown names while nothing is selected
        } else if (cfg == null) {
            host.setStatus(tr("status.run.noSelectedConfig"));
        } else {
            host.runCoordinator().runConfig(cfg);
        }
    }

    /** Debug: Debug Selected Configuration. With none selected (or none saved) it says so. */
    void debugSelectedConfig() {
        RunConfiguration cfg = selectedRunConfig();
        if (cfg == null) {
            host.setStatus(tr("status.run.noSelectedConfig"));
        } else {
            host.debugCoordinator().debugConfig(cfg);
        }
    }

    void onStopRun() {
        host.runCoordinator().stopRun();
        updateRunConfigButtons();
    }

    void saveRunConfig() {
        if (refuseWithoutProject()) {
            return;
        }
        EditorBuffer b = host.activeBuffer();
        // A Python or shell script saves as a script configuration (it used to say "Open a Java file").
        RunConfiguration script = host.suggestedScriptConfiguration();
        if (script != null && b != null) { // a suggestion is only made for the active buffer's file
            // A web app's server (manage.py runserver, flask, uvicorn) has its arguments, the file's among them; a
            // Python module runs in the folder its app module is named from.
            String args = script.args().isBlank() ? host.programArgsFor(b.getPath()) : script.args();
            String workingDir = ScriptRunCommand.PYTHON_MODULE.equals(script.type()) ? script.workingDir() : "";
            host.promptText(tr("run.config.saveTitle"), tr("run.config.saveName"), script.name(), name -> {
                if (name == null || name.isBlank()) {
                    return;
                }
                List<RunConfiguration> list =
                        new ArrayList<>(host.config().getWorkspaceState().getRunConfigurations());
                list.add(new RunConfiguration(
                        name.strip(), script.type(), script.target(), "", "", args, "", workingDir, "", "", ""));
                host.config().getWorkspaceState().setRunConfigurations(list);
                host.config().save();
                refreshRunConfigs();
                host.setStatus(tr("status.run.configSaved", name.strip()));
            });
            return;
        }
        if (b == null || b.getPath() == null || !"java".equals(b.getLanguage())) {
            host.setStatus(tr("status.run.needJavaFile"));
            return;
        }
        // The main class is looked for off the FX thread (PERF-01, Pauta 6.2.0): the build script's, read from the
        // disk, else the first main in the file's text, scanned there too.
        Path file = Objects.requireNonNull(b.getPath());
        String text = b.getContent();
        host.suggestMainClass(file, text, fqn -> {
            if (fqn == null) {
                host.setStatus(tr("status.run.noMainInFile"));
                return;
            }
            saveJavaRunConfig(b, fqn);
        });
    }

    /**
     * The main class a run configuration of Java {@code file} (with text {@code text}) starts from: what the Gradle
     * {@code application} block of its project declares, else the first {@code main} in the text. Off the FX thread.
     */
    static @Nullable String suggestedMainClass(Path file, String text) {
        String declared = GradleApplication.mainClass(SpringBoot.readGradleBuildFile(JavaProjectRoot.find(file)));
        if (declared != null) {
            return declared;
        }
        List<MainMethodScanner.MainMethod> mains = MainMethodScanner.scan(text);
        return mains.isEmpty() ? null : mains.get(0).fqn();
    }

    /** Whether a Java file's text is a Spring Boot application's: annotated {@code @SpringBootApplication}. Pure. */
    static boolean springBootMain(@Nullable String text) {
        return SpringBootRun.isApplication(text);
    }

    private void saveJavaRunConfig(EditorBuffer b, String fqn) {
        String simple = TestSourceLocator.simpleName(fqn);
        String args = host.programArgsFor(b.getPath());
        host.promptText(tr("run.config.saveTitle"), tr("run.config.saveName"), simple, name -> {
            if (name == null || name.isBlank()) {
                return;
            }
            List<RunConfiguration> list =
                    new ArrayList<>(host.config().getWorkspaceState().getRunConfigurations());
            // A Spring Boot application's main class gets a Spring Boot configuration: profiles, and live data.
            list.add(
                    springBootMain(b.getContent())
                            ? new RunConfiguration(
                                    name.strip(),
                                    ScriptRunCommand.SPRING_BOOT,
                                    "",
                                    fqn,
                                    "",
                                    args,
                                    "",
                                    "",
                                    "",
                                    "",
                                    "",
                                    "",
                                    "",
                                    false,
                                    "")
                            : new RunConfiguration(name.strip(), fqn, "", args, "", ""));
            host.config().getWorkspaceState().setRunConfigurations(list);
            host.config().save();
            refreshRunConfigs();
            host.setStatus(tr("status.run.configSaved", name.strip()));
        });
    }

    /**
     * A Spring Boot project that opens with no run configurations at all is given one for its application class, as
     * IntelliJ gives one, so the run toolbar has something to run. Made once per project ({@code
     * springBootRunConfigMade}): one the user removed is not made again. Not for a project that shares configurations
     * of its own ({@code .editora/run-configurations.json}): an import brings those. Its build files and sources are
     * read off the FX thread.
     */
    void makeSpringBootConfigIfNone() {
        Path root = host.windowProjectRoot();
        if (root == null
                || host.config().getWorkspaceState().isSpringBootRunConfigMade()
                || !host.config().getWorkspaceState().getRunConfigurations().isEmpty()) {
            return;
        }
        findSpringBootApp(root, true, app -> {
            if (app != null
                    && host.config().getWorkspaceState().getRunConfigurations().isEmpty()) {
                addSpringBootConfig(app);
                host.setStatus(tr("status.run.springBootConfigMade", app.name()));
            }
        });
    }

    /**
     * Adds a Spring Boot app configuration for this project's application class, selected, and hands it to {@code
     * then} (FX thread); null, after saying why, when the project has no application class. The class is looked for
     * off the FX thread. For a caller that offers to make one (the Running app tab's Create &amp; Run).
     */
    void createSpringBootConfig(Consumer<@Nullable RunConfiguration> then) {
        Path root = host.windowProjectRoot();
        if (root == null) {
            host.setStatus(tr("status.run.configsNeedProjectWindow"));
            then.accept(null);
            return;
        }
        findSpringBootApp(root, false, app -> {
            if (app == null) {
                host.setStatus(tr("status.run.springBootNoApplication"));
            }
            then.accept(app == null ? null : addSpringBootConfig(app));
        });
    }

    /**
     * Runs this project's Spring Boot app with {@code run}: its first Spring Boot configuration, else one made for its
     * application class (none, after saying why, when it has no application class). The Running app tab's Run Spring
     * Boot App: it never adds a second configuration for an app that has one.
     */
    void runSpringBootApp(Consumer<RunConfiguration> run) {
        for (RunConfiguration c : savedConfigs()) {
            if (com.editora.run.ScriptRunCommand.SPRING_BOOT.equals(c.type())) {
                run.accept(c);
                return;
            }
        }
        createSpringBootConfig(cfg -> {
            if (cfg != null) {
                run.accept(cfg);
            }
        });
    }

    /**
     * The Spring Boot configuration this window runs its app with: the selected configuration when it is a Spring
     * Boot one, else the first saved Spring Boot one (the one Run Spring Boot App runs), else null.
     */
    @Nullable
    RunConfiguration springBootConfig() {
        String selected = host.config().getWorkspaceState().getSelectedRunConfig();
        RunConfiguration first = null;
        for (RunConfiguration c : savedConfigs()) {
            if (c.isSpringBoot()) {
                if (c.name().equals(selected)) {
                    return c;
                }
                first = first == null ? c : first;
            }
        }
        return first;
    }

    /** Where a project's application class is looked for: a thread of its own (a seam: a test may look in place). */
    Executor springBootLooks = BlockingTasks.named("spring-boot-run-config");

    /**
     * Looks for {@code root}'s Spring Boot application class off the FX thread, and hands {@code then} on it a
     * configuration for it (not yet added), or null when there is none or the window moved to another project
     * meanwhile. {@code unshared}: none either when the project has a shared configurations file.
     */
    private void findSpringBootApp(Path root, boolean unshared, Consumer<@Nullable RunConfiguration> then) {
        if (!ExecTargets.runsHere(root) || root.getFileSystem() != java.nio.file.FileSystems.getDefault()) {
            then.accept(null); // a remote project's files are not walked for this
            return;
        }
        springBootLooks.execute(() -> {
            SpringBootRun.Application app = null;
            try {
                boolean boot = SpringBoot.inSpringBootProject(root.resolve("pom.xml"))
                        || SpringBoot.modulesUseSpringBoot(root);
                boolean shared = unshared && Files.exists(SharedRunConfigs.fileFor(root));
                app = boot && !shared ? SpringBootRun.application(root) : null;
            } catch (RuntimeException e) {
                // unreadable: no configuration
            }
            String fqn = app == null ? null : app.fqn();
            Platform.runLater(() -> then.accept(
                    fqn == null || !root.equals(host.windowProjectRoot())
                            ? null
                            : RunConfigDefaults.springBootApp(
                                    fqn,
                                    host.config().getWorkspaceState().getRunConfigurations().stream()
                                            .map(RunConfiguration::name)
                                            .toList())));
        });
    }

    /** Adds {@code made} to this window's configurations, selected, and saves. */
    private RunConfiguration addSpringBootConfig(RunConfiguration made) {
        List<RunConfiguration> list =
                new ArrayList<>(host.config().getWorkspaceState().getRunConfigurations());
        list.add(made);
        host.config().getWorkspaceState().setRunConfigurations(list);
        host.config().getWorkspaceState().setSelectedRunConfig(made.name());
        host.config().getWorkspaceState().setSpringBootRunConfigMade(true);
        host.config().save();
        refreshRunConfigs();
        if (host.runConfigCombo() != null) { // the new one selected, not the one shown before
            for (RunConfiguration c : host.runConfigCombo().getItems()) {
                if (c != EDIT_CONFIGS_ROW && c.name().equals(made.name())) {
                    host.runConfigCombo().setValue(c);
                    break;
                }
            }
        }
        return made;
    }

    /**
     * {@code run.exportConfigs}: writes this window's run configurations into the project, so they can be
     * committed and shared. Needs a project — there is nowhere else they would belong.
     */
    void exportRunConfigs() {
        Path root = host.windowProjectRoot(); // this window's project, which these configurations belong to
        if (root == null) {
            host.setStatus(tr("status.run.configsNeedProject"));
            return;
        }
        List<RunConfiguration> configs = host.config().getWorkspaceState().getRunConfigurations();
        if (configs.isEmpty()) {
            host.setStatus(tr("status.run.noConfigs"));
            return;
        }
        ObjectMapper mapper = new ObjectMapper();
        // Copies: compared, serialized and written off the FX thread (PERF-01, Pauta 6.2.0) while the window goes on.
        List<RunConfiguration> exported = Snapshots.copy(configs);
        List<Deployment> deployments =
                Snapshots.copy(host.config().getWorkspaceState().getDeployments());
        // The file is the project's, shared through its repository: one that says something else is asked about.
        sharedFileWork(
                () -> SharedRunConfigs.wouldReplace(mapper, root, exported, deployments), (replaces, ignored) -> {
                    if (Boolean.TRUE.equals(replaces)
                            && !Confirm.ask(
                                    host.stage(),
                                    exportReplaceQuestion(host.homeCollapsed(
                                            SharedRunConfigs.fileFor(root).toString())))) {
                        return;
                    }
                    sharedFileWork(
                            () -> {
                                SharedRunConfigs.save(mapper, root, exported, deployments);
                                return Boolean.TRUE;
                            },
                            (saved, failure) -> {
                                if (failure != null) {
                                    host.setError(tr("status.run.configsExportFailed", failure.getMessage()));
                                    return;
                                }
                                host.setStatus(tr(
                                        "status.run.configsExported",
                                        exported.size(),
                                        host.homeCollapsed(
                                                SharedRunConfigs.fileFor(root).toString())));
                            });
                });
    }

    /** Where the shared file is read and written: a thread of its own (a seam: a test may do it in place). */
    Executor sharedFiles = BlockingTasks.named("shared-run-configs");

    /** File work on the project's shared run configurations, which may fail. */
    @FunctionalInterface
    interface SharedFileWork<T> {
        T run() throws IOException;
    }

    /**
     * Runs {@code work} on a thread of its own and hands its result, or its failure, to {@code then} on the FX
     * thread: the shared file is in the project, which may be on a slow mount.
     */
    private <T> void sharedFileWork(
            SharedFileWork<T> work, BiConsumer<@Nullable T, java.io.@Nullable IOException> then) {
        sharedFiles.execute(() -> {
            T result = null;
            IOException failure = null;
            try {
                result = work.run();
            } catch (IOException e) {
                failure = e;
            } catch (RuntimeException e) {
                failure = new IOException(e.getMessage(), e);
            }
            T value = result;
            IOException failed = failure;
            if (Platform.isFxApplicationThread()) {
                then.accept(value, failed); // done in place (a test's seam)
            } else {
                Platform.runLater(() -> then.accept(value, failed));
            }
        });
    }

    /**
     * The question before an export replaces the project's shared file {@code file}, which holds something other
     * than this window's configurations. Pure.
     */
    static Confirm.Question exportReplaceQuestion(String file) {
        return new Confirm.Question(
                tr("run.config.exportReplace.title"),
                null,
                tr("run.config.exportReplace.confirm", file),
                tr("confirm.action.replace"));
    }

    /**
     * {@code run.importConfigs}: merges the project's shared configurations into this window's, matching by
     * name so importing twice does not duplicate and a colleague's edit updates rather than doubles.
     */
    void importRunConfigs() {
        Path root = host.windowProjectRoot(); // this window's project, which these configurations belong to
        if (root == null) {
            host.setStatus(tr("status.run.configsNeedProject"));
            return;
        }
        // Read off the FX thread (PERF-01, Pauta 6.2.0); merged into this window's when it lands.
        ObjectMapper mapper = new ObjectMapper();
        sharedFileWork(
                () -> new SharedRead(
                        SharedRunConfigs.load(mapper, root), SharedRunConfigs.loadDeployments(mapper, root)),
                (read, failure) -> {
                    if (read != null) {
                        importRunConfigs(root, read.configs(), read.deployments());
                    }
                });
    }

    /** What the project's shared file holds: its run configurations and deployments. */
    private record SharedRead(List<RunConfiguration> configs, List<Deployment> deployments) {}

    private void importRunConfigs(Path root, List<RunConfiguration> incoming, List<Deployment> incomingDeployments) {
        if (incoming.isEmpty()) {
            host.setStatus(tr(
                    "status.run.noSharedConfigs",
                    host.homeCollapsed(SharedRunConfigs.fileFor(root).toString())));
            return;
        }
        // An import that only adds asks nothing; one that would change what this window has says how much.
        int replacedConfigs = SharedRunConfigs.replaced(
                        host.config().getWorkspaceState().getRunConfigurations(), incoming)
                .size();
        int replacedDeployments = SharedRunConfigs.replacedDeployments(
                        host.config().getWorkspaceState().getDeployments(), incomingDeployments)
                .size();
        if (replacedConfigs + replacedDeployments > 0
                && !Confirm.ask(host.stage(), importReplaceQuestion(replacedConfigs, replacedDeployments))) {
            return;
        }
        List<RunConfiguration> merged =
                SharedRunConfigs.merge(host.config().getWorkspaceState().getRunConfigurations(), incoming);
        host.config().getWorkspaceState().setRunConfigurations(merged);
        host.config()
                .getWorkspaceState()
                .setDeployments(SharedRunConfigs.mergeDeployments(
                        host.config().getWorkspaceState().getDeployments(), incomingDeployments));
        host.config().save();
        refreshRunConfigs();
        host.setStatus(tr("status.run.configsImported", incoming.size()));
    }

    /**
     * The question before an import replaces what this window has: how many run configurations and how many
     * deployments of the same name would be overwritten with the project's. Pure.
     */
    static Confirm.Question importReplaceQuestion(int configs, int deployments) {
        String message = deployments <= 0
                ? tr("run.config.importReplace.configs", configs)
                : configs <= 0
                        ? tr("run.config.importReplace.deployments", deployments)
                        : tr("run.config.importReplace.both", configs, deployments);
        return new Confirm.Question(tr("run.config.importReplace.title"), null, message, tr("confirm.action.replace"));
    }

    /** The question before the saved run configuration {@code name} is deleted. Pure. */
    static Confirm.Question deleteConfigQuestion(String name) {
        return new Confirm.Question(
                tr("run.config.deleteTitle"), null, tr("run.config.deleteConfirm", name), tr("confirm.action.delete"));
    }

    /** {@code run.deleteConfig}: pick a saved run configuration and remove it. */
    void deleteRunConfig() {
        if (refuseWithoutProject()) {
            return;
        }
        if (host.config().getWorkspaceState().getRunConfigurations().isEmpty()) {
            host.setStatus(tr("status.run.noConfigs"));
            return;
        }
        QuickOpen<RunConfiguration> picker = new QuickOpen<>(
                tr("run.config.deleteTitle"),
                tr("run.config.prompt"),
                () -> List.copyOf(host.config().getWorkspaceState().getRunConfigurations()),
                RunConfiguration::name,
                RunConfigurationCoordinator::runConfigDetail,
                cfg -> {
                    if (cfg == null || !Confirm.ask(host.stage(), deleteConfigQuestion(cfg.name()))) {
                        return;
                    }
                    List<RunConfiguration> list =
                            new ArrayList<>(host.config().getWorkspaceState().getRunConfigurations());
                    list.removeIf(
                            c -> c.name().equals(cfg.name()) && c.mainClass().equals(cfg.mainClass()));
                    host.config().getWorkspaceState().setRunConfigurations(list);
                    host.config().save();
                    refreshRunConfigs();
                    host.setStatus(tr("status.run.configDeleted", cfg.name()));
                });
        picker.setOverlayHost(host.overlayHost());
        picker.show(host.stage());
    }

    /**
     * {@code debug.viaBuild}: debug a Maven/Gradle app by launching it under a suspended JDWP agent via the
     * build tool, then attaching when the "Listening for transport…" banner appears. Complements jdtls's
     * launch — the clean path for Gradle ({@code run}/{@code bootRun} {@code --debug-jvm}) and Maven Spring
     * Boot ({@code spring-boot:run} + JDWP {@code jvmArguments}). Still needs the java-debug bundle (that's the
     * attach adapter); plain Maven {@code main} has no uniform build-tool debug mechanism (use Debug Main Class).
     */
    void debugViaBuild() {
        EditorBuffer b = host.activeBuffer();
        if (b == null || b.getPath() == null || !("java".equals(b.getLanguage()) || "kotlin".equals(b.getLanguage()))) {
            host.setStatus(tr("status.debug.needJvmFile"));
            return;
        }
        Path routing = b.getPath();
        // A Kotlin file's program is attached by Editora's JVM adapter (DebugAttach.attachToPort), Java's by
        // java-debug through jdtls.
        String language = b.getLanguage();
        if (!host.debugCoordinator().debugEffectiveFor(language, routing)) { // remote: the host's
            host.setStatus(host.debugCoordinator().unavailableMessage(language, routing));
            host.debugCoordinator().offerAdapterInstall(language, routing); // the Install banner, when one helps (M20)
            return;
        }
        BuildCoordinator gradle = detectedBuildCoordinator(BuildTool.GRADLE);
        BuildCoordinator maven = detectedBuildCoordinator(BuildTool.MAVEN);
        // The project, the Gradle build's run task (and its init script) or the pom's Boot plugin are read off the
        // FX thread (PERF-01, Pauta 6.2.0); the build starts back on it.
        DebugPlanning.offFx(
                "debug-via-build-plan",
                () -> {
                    Path root = JavaProjectRoot.find(routing);
                    if (root == null) {
                        return new ViaBuild(null, "", null, PomBuildConfig.DEFAULTS);
                    }
                    if (gradle != null) {
                        String task = SpringBoot.gradleRunTask(host.readGradleBuildFile(root));
                        // On a port the system picks (an init script), unless the build runs on another machine.
                        Path init = ExecTargets.runsHere(root) ? GradleDebugInit.write(List.of(task)) : null;
                        return new ViaBuild(root, task, init, PomBuildConfig.DEFAULTS);
                    }
                    // The Boot plugin is read from the effective build — plugins, pluginManagement, profiles, the
                    // parents on disk — not sniffed from the text.
                    return new ViaBuild(
                            root,
                            "",
                            null,
                            maven == null ? PomBuildConfig.DEFAULTS : BuildDebug.springBootConfig(root));
                },
                a -> {
                    ViaBuild plan = a.value();
                    if (a.failure() != null || plan == null) {
                        host.setStatus(tr("debug.error.startFailed", a.why()));
                    } else if (plan.root() == null) {
                        host.setStatus(tr("status.debug.noProject"));
                    } else if (!b.isDirty()) {
                        debugViaBuild(routing, gradle, maven, plan);
                    } else {
                        host.saveThen(
                                b,
                                saved -> { // written off the FX thread (PERF-01)
                                    if (saved) {
                                        debugViaBuild(routing, gradle, maven, plan);
                                    }
                                });
                    }
                });
    }

    /** What Debug via Build Tool read off the FX thread. */
    private record ViaBuild(
            java.nio.file.@Nullable Path root,
            String gradleTask,
            java.nio.file.@Nullable Path gradleInit,
            PomBuildConfig pom) {}

    private void debugViaBuild(
            Path routing, @Nullable BuildCoordinator gradle, @Nullable BuildCoordinator maven, ViaBuild plan) {
        if (gradle != null) {
            String task = plan.gradleTask();
            Path init = plan.gradleInit();
            armDebugAttach(gradle, routing);
            host.setStatus(tr("status.debug.viaBuildStarting"));
            gradle.runTask(
                    init == null ? BuildDebug.gradleDebugArgs(task) : BuildDebug.gradleDebugArgs(task, init),
                    List.of());
            return;
        }
        PomBuildConfig pom = plan.pom();
        if (maven != null && pom.springBoot()) {
            armDebugAttach(maven, routing);
            host.setStatus(tr("status.debug.viaBuildStarting"));
            maven.runTask(BuildDebug.mavenSpringBootDebugArgs(), List.of());
            if (pom.springBootJvmArguments() != null) {
                // An explicit <jvmArguments> in the pom beats the -D the launch passes: the app starts
                // without the agent. Said after the launch, whose own status would overwrite it.
                host.setStatus(tr("status.debug.viaBuildJvmArgsConfigured", pom.springBootJvmArguments()));
            }
            return;
        }
        host.setStatus(tr("status.debug.viaBuildUnsupported"));
    }

    /** The enabled+detected build coordinator for {@code tool}, or null. */
    @Nullable
    BuildCoordinator detectedBuildCoordinator(BuildTool tool) {
        for (BuildCoordinator c : host.buildCoordinators()) {
            if (c.tool() == tool && c.isEnabled() && c.isDetected()) {
                return c;
            }
        }
        return null;
    }

    /** Watches {@code c}'s next run's output for JDWP banners and attaches the debugger to each. */
    void armDebugAttach(BuildCoordinator c, Path routing) {
        // Every banner of the run is attached (one at a time — see DebugAttach.attachToPort), and Stop on
        // the session ends the run; the coordinator drops the watcher when the run is over.
        boolean[] seen = {false};
        c.setOutputWatcher((line, stderr) -> {
            int port = TestDebug.jdwpPort(line);
            if (port > 0) {
                seen[0] = true;
                host.debugCoordinator().attach.attachToPort(routing, "localhost", port, c::stop);
            }
        });
        // No banner after a while with the build still running: the app most likely started without the
        // agent (a pom's own <jvmArguments>, a run task that is not the app's). Say so and name the way out.
        PauseTransition wait = new PauseTransition(Duration.seconds(bannerTimeoutSeconds));
        wait.setOnFinished(e -> {
            if (!seen[0] && c.isRunning()) {
                host.setStatus(tr("status.debug.viaBuildNoBanner", bannerTimeoutSeconds));
            }
        });
        wait.play();
    }

    /** How long {@link #armDebugAttach} waits for a banner; a test shortens it. */
    int bannerTimeoutSeconds = BuildDebug.BANNER_TIMEOUT_SECONDS;

    static String readTextOrEmpty(Path f) {
        try {
            return Files.isRegularFile(f) ? Files.readString(f) : "";
        } catch (IOException e) {
            return "";
        }
    }
}
