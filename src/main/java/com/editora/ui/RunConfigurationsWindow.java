package com.editora.ui;

import java.io.File;
import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Dimension2D;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.StringConverter;

import com.editora.build.NpmActionsProvider;
import com.editora.build.NpmProject;
import com.editora.build.SpringBoot;
import com.editora.build.SpringBootRun;
import com.editora.config.ConfigManager;
import com.editora.config.Deployment;
import com.editora.config.RunConfiguration;
import com.editora.editor.ControlNames;
import com.editora.editor.RowReasons;
import com.editora.editor.UiZoom;
import com.editora.perf.OffFx;
import com.editora.run.RunConfigDefaults;
import com.editora.run.RunConfigFields;
import com.editora.run.RunConfigPrompts;
import com.editora.run.ScriptRunCommand;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/** Modeless editor for the run configurations owned by this window's project/session. */
public final class RunConfigurationsWindow {

    /** The smallest size the window opens at; it grows from here to fit the form (see fitToContent). */
    private static final double WIDTH = 820;

    private static final double HEIGHT = 720;
    private static final double MIN_WIDTH = 640;
    private static final double MIN_HEIGHT = 420;

    /** At most this much of the screen: a form taller than that scrolls. */
    private static final double SCREEN_FRACTION = 0.9;

    /** The size the window opened at, once it has been shown: where to centre it on a later show. */
    private @Nullable Dimension2D openedSize;

    private final ConfigManager config;
    private final Stage stage = new Stage();
    private final ObservableList<RunConfiguration> items = FXCollections.observableArrayList();
    private final ListView<RunConfiguration> list = new ListView<>(items);
    private final Supplier<String> suggestion;
    /** A Python or shell configuration for the active script, or null — what Add proposes first. */
    private final @Nullable Supplier<RunConfiguration> scriptSuggestion;
    /** A blank configuration of the active file's type (a makefile's make, a package.json's npm), or null. */
    private final @Nullable Supplier<RunConfiguration> typeSuggestion;
    /** The window's project root (or null): where Browse starts, and what a chosen script is relative to. */
    private final @Nullable Supplier<Path> projectRoot;

    /**
     * The application class of the window's project when it is a Spring Boot project, else null: Add makes a Spring
     * Boot app configuration for it. Looked for off the FX thread each time the window is shown.
     */
    private @Nullable String springApp;

    private final Runnable onChanged;
    private boolean built;
    private boolean loading;

    /** Set while a commit swaps a row's value, so the selection listener leaves the form alone. */
    private boolean replacingRow;

    /** Set while the rows are re-read from the workspace state. */
    private boolean reloading;

    /** The Run on choices: "" (this machine), then the project's deployments. */
    private final ObservableList<String> runOnChoices = FXCollections.observableArrayList("");

    /** Opens the Deployments editor on a deployment (null: the first). */
    private Consumer<String> editDeployments = name -> {};

    /** Sets what the Run on row's Deployments… button opens. */
    public void setEditDeployments(java.util.function.@Nullable Consumer<String> editDeployments) {
        this.editDeployments = editDeployments == null ? name -> {} : editDeployments;
    }

    /** Re-reads the project's deployments into the Run on choices (they were edited elsewhere). */
    public void refreshDeployments() {
        List<String> names = new ArrayList<>();
        names.add("");
        for (Deployment d : config.getWorkspaceState().getDeployments()) {
            if (!d.name().isBlank() && !names.contains(d.name())) {
                names.add(d.name());
            }
        }
        // A configuration naming a deployment that is gone keeps showing it, so the form does not rewrite it.
        for (RunConfiguration c : items) {
            if (!c.deployment().isBlank() && !names.contains(c.deployment())) {
                names.add(c.deployment());
            }
        }
        if (!names.equals(runOnChoices)) {
            boolean was = loading;
            loading = true; // a reset of the choices is not an edit
            try {
                runOnChoices.setAll(names);
            } finally {
                loading = was;
            }
        }
    }

    public RunConfigurationsWindow(ConfigManager config, Supplier<String> suggestion, Runnable onChanged) {
        this(config, suggestion, null, null, onChanged);
    }

    /**
     * @param suggestion the active Java main class, or null
     * @param scriptSuggestion a configuration for the active Python or shell script, or null
     * @param projectRoot the window's project root, or null
     */
    public RunConfigurationsWindow(
            ConfigManager config,
            Supplier<String> suggestion,
            @Nullable Supplier<RunConfiguration> scriptSuggestion,
            @Nullable Supplier<Path> projectRoot,
            Runnable onChanged) {
        this(config, suggestion, scriptSuggestion, null, projectRoot, onChanged);
    }

    /**
     * @param suggestion the active Java main class, or null
     * @param scriptSuggestion a configuration for the active Python or shell script, or null
     * @param typeSuggestion a blank configuration of the type that launches the active file, or null
     * @param projectRoot the window's project root, or null
     */
    public RunConfigurationsWindow(
            ConfigManager config,
            Supplier<String> suggestion,
            @Nullable Supplier<RunConfiguration> scriptSuggestion,
            @Nullable Supplier<RunConfiguration> typeSuggestion,
            @Nullable Supplier<Path> projectRoot,
            Runnable onChanged) {
        this.config = config;
        this.suggestion = suggestion;
        this.scriptSuggestion = scriptSuggestion;
        this.typeSuggestion = typeSuggestion;
        this.projectRoot = projectRoot;
        this.onChanged = onChanged == null ? () -> {} : onChanged;
    }

    /** Opens the editor and selects {@code selectName} when that configuration exists. */
    public void show(String selectName, Window owner) {
        if (!built) {
            build(owner);
            built = true;
        }
        reload(selectName);
        lookForSpringApp();
        if (stage.isShowing()) {
            stage.toFront();
        } else {
            if (openedSize == null) {
                openedSize = fitToContent(owner);
            } else if (!Double.isNaN(stage.getWidth())) {
                openedSize = new Dimension2D(stage.getWidth(), stage.getHeight()); // kept as the user left it
            }
            WindowPlacement.centerOnOwner(stage, owner, openedSize.getWidth(), openedSize.getHeight());
            stage.show();
        }
    }

    private void build(Window owner) {
        stage.setTitle(tr("run.config.title"));
        stage.initOwner(owner);
        stage.initModality(Modality.NONE);

        UiZoom.prefWidth(list, 220);
        list.setAccessibleText(tr("run.config.title"));
        UiZoom.minWidth(list, 180);
        list.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(RunConfiguration value, boolean empty) {
                super.updateItem(value, empty);
                setText(
                        empty || value == null
                                ? null
                                : value.name().isBlank() ? tr("settings.runConfig.unnamed") : value.name());
            }
        });

        TextField name = new TextField();
        ComboBox<String> type = new ComboBox<>(FXCollections.observableArrayList(TYPES));
        type.setConverter(new StringConverter<>() {
            @Override
            public String toString(String value) {
                return value == null ? "" : tr("settings.runConfig.type." + value);
            }

            @Override
            public String fromString(String value) {
                return value;
            }
        });
        // Each type under the glyph its files carry in the tabs and the Project tree.
        type.setCellFactory(lv -> new TypeCell());
        type.setButtonCell(new TypeCell());
        TextField target = field("settings.runConfig.targetPrompt");
        TextField interpreter = field("settings.runConfig.interpreterPrompt");
        TextField interpreterOptions = field("settings.runConfig.interpreterOptionsPrompt");
        TextField mainClass = field("settings.runConfig.mainClassPrompt");
        TextField projectName = field("settings.runConfig.projectNamePrompt");
        TextField args = new TextField();
        TextField vmArgs = new TextField();
        TextField workingDir = field("settings.runConfig.workingDirPrompt");
        TextField env = field("settings.runConfig.envPrompt");
        TextField beforeLaunch = field("settings.runConfig.beforeLaunchPrompt");
        ComboBox<JdkChoice> jdk = new ComboBox<>();
        JdkChoice.configure(jdk, tr("settings.runConfig.jdk.global"));
        jdk.setId("run-config-jdk");
        ComboBox<String> runOn = new ComboBox<>(runOnChoices);
        runOn.setId("run-config-run-on");
        runOn.setConverter(new StringConverter<>() {
            @Override
            public String toString(String value) {
                if (value == null || value.isEmpty()) {
                    return tr("settings.runConfig.runOn.local");
                }
                return config.getWorkspaceState().deployment(value) == null
                        ? tr("settings.runConfig.runOn.missing", value)
                        : value;
            }

            @Override
            public String fromString(String value) {
                return value;
            }
        });
        Button editDeploymentsButton = new Button(tr("settings.runConfig.runOn.edit"));
        editDeploymentsButton.setId("run-config-edit-deployments");
        editDeploymentsButton.setMinWidth(Region.USE_PREF_SIZE);
        editDeploymentsButton.setOnAction(e -> editDeployments.accept(runOn.getValue()));
        HBox runOnRow = UiZoom.spacing(new HBox(runOn, editDeploymentsButton), 6);
        runOnRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(runOn, Priority.ALWAYS);
        runOn.setMaxWidth(Double.MAX_VALUE);
        ControlNames.tip(runOn, tr("settings.runConfig.runOn.hint"));
        CheckBox liveData = new CheckBox(tr("settings.runConfig.liveData.check"));
        liveData.setId("run-config-live-data");
        ControlNames.tip(liveData, tr("settings.runConfig.liveData.hint"));
        CheckBox inTerminal = new CheckBox(tr("settings.runConfig.runInTerminal"));
        inTerminal.setId("run-config-in-terminal");
        ControlNames.tip(inTerminal, tr("settings.runConfig.runInTerminal.hint"));

        GridPane form = new GridPane();
        UiZoom.gaps(form, 8, 8);
        formRow(form, 0, "settings.runConfig.name", name);
        formRow(form, 1, "settings.runConfig.type", type);
        // A script's or source file's path can be picked rather than typed (make and npm name targets).
        Button browse = new Button(tr("settings.runConfig.browse"));
        browse.setId("run-config-browse");
        browse.setMinWidth(Region.USE_PREF_SIZE);
        HBox targetRow = UiZoom.spacing(new HBox(target, browse), 6);
        targetRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(target, Priority.ALWAYS);
        target.setMaxWidth(Double.MAX_VALUE);
        formRow(form, 2, "settings.runConfig.target", targetRow);
        formRow(form, 3, "settings.runConfig.interpreter", interpreter);
        formRow(form, 4, "settings.runConfig.interpreterOptions", interpreterOptions);
        // A main class can be picked as its .java file: its fully qualified name is not something to type.
        Button browseClass = new Button(tr("settings.runConfig.browse"));
        browseClass.setId("run-config-browse-main-class");
        browseClass.setMinWidth(Region.USE_PREF_SIZE);
        HBox mainClassRow = UiZoom.spacing(new HBox(mainClass, browseClass), 6);
        mainClassRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(mainClass, Priority.ALWAYS);
        mainClass.setMaxWidth(Double.MAX_VALUE);
        formRow(form, 5, "settings.runConfig.mainClass", mainClassRow);
        formRow(form, 6, "settings.runConfig.liveData", liveData);
        formRow(form, 7, "settings.runConfig.projectName", projectName);
        formRow(form, 8, "settings.runConfig.args", args);
        formRow(form, 9, "settings.runConfig.vmArgs", vmArgs);
        formRow(form, 10, "settings.runConfig.workingDir", workingDir);
        formRow(form, 11, "settings.runConfig.env", env);
        formRow(form, 12, "settings.runConfig.beforeLaunch", beforeLaunch);
        formRow(form, 13, "settings.runConfig.jdk", jdk);
        formRow(form, 14, "settings.runConfig.console", inTerminal);
        formRow(form, 15, "settings.runConfig.runOn", runOnRow);
        form.setDisable(true);

        name.setId("run-config-name");
        type.setId("run-config-type");
        target.setId("run-config-target");
        interpreter.setId("run-config-interpreter");
        interpreterOptions.setId("run-config-interpreter-options");
        mainClass.setId("run-config-main-class");
        projectName.setId("run-config-module");
        vmArgs.setId("run-config-vm-args");
        args.setId("run-config-args");
        // Only the fields the selected type launches with are editable: a script has no main class, module,
        // VM arguments or JDK, and a Java main class has no script/target. A disabled field keeps its text, so
        // switching the type back and forth loses nothing.
        // The rows a type does not use are hidden as well, so a shell configuration is not a form of greyed-out
        // Java fields.
        Runnable applyType = () -> {
            String value = type.getValue();
            setRowDisabled(form, !RunConfigFields.usesTarget(value), targetRow);
            boolean browses = RunConfigPrompts.browses(value);
            browse.setVisible(browses);
            browse.setManaged(browses);
            setRowDisabled(form, !RunConfigFields.usesInterpreter(value), interpreter, interpreterOptions);
            setRowDisabled(form, !RunConfigFields.usesJavaFields(value), mainClassRow, projectName);
            setRowDisabled(form, !RunConfigFields.usesJvmFields(value), vmArgs, jdk);
            // A Spring Boot app is chosen by its class first, then its profiles; its live data can be turned off.
            boolean springBoot = ScriptRunCommand.SPRING_BOOT.equals(value);
            setRowDisabled(form, !springBoot, liveData);
            if (springBoot) {
                rowAbove(form, mainClassRow, targetRow);
            } else {
                rowAbove(form, targetRow, mainClassRow);
            }
            // The prompts say what a blank field means for this type (a Python script runs in its own folder).
            interpreter.setPromptText(tr(RunConfigPrompts.interpreter(value)));
            interpreterOptions.setPromptText(tr(RunConfigPrompts.interpreterOptions(value)));
            workingDir.setPromptText(tr(RunConfigPrompts.workingDir(value)));
            target.setPromptText(tr(RunConfigPrompts.target(value)));
            beforeLaunch.setPromptText(tr(RunConfigPrompts.beforeLaunch(value)));
            List<String> labels = RunConfigPrompts.labels(value);
            relabel(form, targetRow, tr(labels.get(0)));
            relabel(form, interpreter, tr(labels.get(1)));
            relabel(form, interpreterOptions, tr(labels.get(2)));
        };
        Supplier<RunConfiguration> fromForm = () -> new RunConfiguration(
                name.getText(),
                type.getValue() == null ? "java" : type.getValue(),
                target.getText(),
                mainClass.getText(),
                projectName.getText(),
                args.getText(),
                vmArgs.getText(),
                workingDir.getText(),
                env.getText(),
                beforeLaunch.getText(),
                jdk.getValue() == null ? "" : jdk.getValue().home(),
                interpreter.getText(),
                interpreterOptions.getText(),
                inTerminal.isSelected(),
                runOn.getValue() == null ? "" : runOn.getValue(),
                !liveData.isSelected());
        Runnable commit = () -> {
            int index = list.getSelectionModel().getSelectedIndex();
            if (index < 0 || loading) {
                return;
            }
            replaceRow(index, fromForm.get(), true);
            list.refresh();
            persist();
        };
        type.valueProperty().addListener((o, was, now) -> {
            applyType.run();
            commit.run();
        });
        jdk.valueProperty().addListener((o, was, now) -> {
            if (!JdkChoice.sameHome(was, now)) { // not the version landing (JdkChoice.select)
                commit.run();
            }
        });
        inTerminal.selectedProperty().addListener((o, was, now) -> commit.run());
        liveData.selectedProperty().addListener((o, was, now) -> commit.run());
        runOn.valueProperty().addListener((o, was, now) -> commit.run());
        stage.focusedProperty().addListener((o, was, now) -> {
            if (now) {
                refreshDeployments(); // edited in the Deployments window
            }
        });
        for (TextField value : List.of(
                name,
                target,
                interpreter,
                interpreterOptions,
                mainClass,
                projectName,
                args,
                vmArgs,
                workingDir,
                env,
                beforeLaunch)) {
            value.setOnAction(e -> commit.run());
            value.focusedProperty().addListener((o, was, now) -> {
                if (!now) {
                    commit.run();
                }
            });
        }

        list.getSelectionModel().selectedItemProperty().addListener((o, was, now) -> {
            if (replacingRow) {
                return; // a commit swapping the row's value: the form already shows it
            }
            // A field commits on focus loss, which arrives after a click on another row has already moved the
            // selection — so the pending edit was written over by that row's values and lost. Commit it into
            // the row being left, before the form is reloaded.
            int left = was == null || reloading ? -1 : identityIndexOf(was);
            if (left >= 0) {
                RunConfiguration edited = fromForm.get();
                if (!edited.equals(was)) {
                    replaceRow(left, edited, false);
                    list.refresh();
                    persist();
                }
            }
            loading = true;
            try {
                form.setDisable(now == null);
                name.setText(now == null ? "" : now.name());
                type.setValue(now == null ? "java" : now.type());
                target.setText(now == null ? "" : now.target());
                interpreter.setText(now == null ? "" : now.interpreter());
                interpreterOptions.setText(now == null ? "" : now.interpreterOptions());
                mainClass.setText(now == null ? "" : now.mainClass());
                projectName.setText(now == null ? "" : now.projectName());
                args.setText(now == null ? "" : now.args());
                vmArgs.setText(now == null ? "" : now.vmArgs());
                workingDir.setText(now == null ? "" : now.workingDir());
                env.setText(now == null ? "" : now.env());
                beforeLaunch.setText(now == null ? "" : now.beforeLaunch());
                JdkChoice.select(jdk, now == null ? "" : now.jdkHome());
                inTerminal.setSelected(now != null && now.runInTerminal());
                liveData.setSelected(now == null || now.liveData());
                refreshDeployments();
                runOn.setValue(now == null ? "" : now.deployment());
                applyType.run(); // the type listener is silent when two rows share a type
            } finally {
                loading = false;
            }
        });

        browse.setOnAction(e -> {
            if (ScriptRunCommand.SPRING_BOOT.equals(type.getValue())) {
                // A Spring Boot app's profiles: the ones its application-<profile> files name, read off the FX thread.
                Path root = projectRoot == null ? null : projectRoot.get();
                String dir = workingDir.getText();
                OffFx.then(
                        "run-config-browse",
                        () -> springProfiles(root, dir),
                        profiles -> showProfiles(browse, profiles.or(List.of()), target, commit));
                return;
            }
            if (ScriptRunCommand.NPM.equals(type.getValue())) {
                // An npm configuration names a script: offer the package.json's own, not a file picker.
                Path root = projectRoot == null ? null : projectRoot.get();
                String dir = workingDir.getText();
                // the package.json is read and parsed off the FX thread (PERF-01, Pauta 6.2.0)
                OffFx.then(
                        "run-config-browse",
                        () -> npmScripts(root, dir),
                        scripts -> showNpmScripts(browse, scripts.or(List.of()), target, commit));
                return;
            }
            FileChooser chooser = new FileChooser();
            chooser.setTitle(tr("settings.runConfig.browseTitle"));
            Path root = projectRoot == null ? null : projectRoot.get();
            if (root != null && root.getFileSystem() == FileSystems.getDefault()) {
                chooser.setInitialDirectory(root.toFile());
            }
            File chosen = chooser.showOpenDialog(stage);
            if (chosen != null) {
                target.setText(chosenTarget(type.getValue(), chosen.toPath(), root));
                commit.run();
            }
        });

        browseClass.setOnAction(e -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle(tr("settings.runConfig.browseMainClassTitle"));
            chooser.getExtensionFilters()
                    .add(new FileChooser.ExtensionFilter(tr("settings.runConfig.javaSourceFilter"), "*.java"));
            Path root = projectRoot == null ? null : projectRoot.get();
            if (root != null && root.getFileSystem() == FileSystems.getDefault()) {
                chooser.setInitialDirectory(root.toFile());
            }
            File chosen = chooser.showOpenDialog(stage);
            if (chosen != null) {
                // the source is read off the FX thread (PERF-01, Pauta 6.2.0)
                Path file = chosen.toPath();
                OffFx.then("run-config-browse", () -> readSource(file), source -> {
                    pickMainClass(file, source.or(""), name, mainClass);
                    commit.run();
                });
            }
        });

        Button add = FocusCommands.press(new Button(tr("settings.runConfig.add")), "run.addConfig");
        add.setOnAction(e -> {
            List<String> taken = items.stream().map(RunConfiguration::name).toList();
            // The active Python or shell script first: Add used to make an empty Java configuration whatever
            // was open, and focus Main class for a .sh.
            RunConfiguration script = scriptSuggestion == null ? null : scriptSuggestion.get();
            String suggested = script != null || suggestion == null ? null : suggestion.get();
            // Then the active file's type alone: a makefile is a make configuration whose target is still to
            // be typed, not a Java one.
            RunConfiguration blank =
                    script != null || suggested != null || typeSuggestion == null ? null : typeSuggestion.get();
            // In a Spring Boot project a Java configuration is the app's: a Spring Boot one, for its application
            // class unless another main is open.
            String app = springApp;
            boolean javaLike = blank == null || ScriptRunCommand.JAVA.equals(blank.type());
            RunConfiguration value = script != null
                    ? RunConfigDefaults.uniquelyNamed(script, taken)
                    : app != null && javaLike && (suggested == null || suggested.equals(app))
                            ? RunConfigDefaults.springBootApp(app, taken)
                            : blank != null
                                    ? RunConfigDefaults.uniquelyNamed(
                                            blank.withName(tr("settings.runConfig.newName")), taken)
                                    : RunConfigDefaults.newConfiguration(
                                            suggested, taken, tr("settings.runConfig.newName"));
            items.add(value);
            persist();
            list.getSelectionModel().select(value);
            // The first field still to fill in: nothing of a script's, else what the type launches.
            TextField first = script != null
                    ? args
                    : suggested != null
                            ? name
                            : value.isSpringBoot()
                                    ? target // its class is filled in: its profiles next
                                    : RunConfigFields.usesTarget(value.type()) ? target : mainClass;
            Platform.runLater(first::requestFocus);
        });
        Button remove = new Button(tr("settings.runConfig.remove"));
        remove.disableProperty()
                .bind(list.getSelectionModel().selectedItemProperty().isNull());
        remove.setOnAction(e -> {
            int index = list.getSelectionModel().getSelectedIndex();
            // Removed and saved at once, so it asks first.
            if (index >= 0 && Confirm.ask(stage, removeQuestion(items.get(index).name()))) {
                items.remove(index);
                persist();
            }
        });
        Button save = new Button(tr("settings.save"));
        save.getStyleClass().add("success");
        save.disableProperty().bind(form.disabledProperty());
        save.setOnAction(e -> commit.run());
        // The list's right-click menu: Remove, as the button does, and Copy (MENU-05).
        ListRowCommands.install(
                list,
                ListRowCommands.copyRow(list, () -> ListRowCommands.selectedText(list, RunConfiguration::name)),
                new SeparatorMenuItem(),
                ListRowCommands.danger(ListRowCommands.buttonRow(list, ListRowCommands.REMOVE, remove, null)));
        Button close = new Button(tr("settings.close"));
        close.getStyleClass().add("accent");
        close.setOnAction(e -> stage.close());

        VBox left = UiZoom.spacing(new VBox(list), 8);
        VBox.setVgrow(list, Priority.ALWAYS);
        // The form scrolls and the button row below it does not: a window shorter than the form (a larger UI
        // font, a small screen, the user dragging it smaller) still shows Save and Close.
        ScrollPane formScroll = new ScrollPane(form);
        formScroll.setId("run-config-form-scroll");
        formScroll.setFitToWidth(true);
        formScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        formScroll.getStyleClass().add("edge-to-edge");
        // Room for the vertical scroll bar inside the viewport, so it never covers the Browse… buttons.
        UiZoom.padding(form, 0, 4, 0, 0);
        VBox right = UiZoom.spacing(new VBox(formScroll), 8);
        VBox.setVgrow(formScroll, Priority.ALWAYS);
        HBox.setHgrow(right, Priority.ALWAYS);
        HBox editor = UiZoom.spacing(new HBox(left, right), 12);
        VBox.setVgrow(editor, Priority.ALWAYS);
        HBox buttons = UiZoom.spacing(new HBox(add, remove, spacer(), save, close), 8);
        buttons.setId("run-config-buttons");
        buttons.setAlignment(Pos.CENTER_LEFT);
        buttons.setMinHeight(Region.USE_PREF_SIZE);
        VBox root = UiZoom.spacing(new VBox(editor, buttons), 12);
        UiZoom.padding(root, 16);

        Scene scene = new Scene(root);
        scene.getStylesheets()
                .add(UiZoom.sheet(RunConfigurationsWindow.class
                        .getResource("/com/editora/styles/app.css")
                        .toExternalForm()));
        // App.installUiFont attaches this too, but only once the window shows: fitToContent measures before
        // that, and should measure in the font the form is drawn in. (installUiFont skips a sheet already there.)
        scene.getStylesheets()
                .add(UiZoom.sheet(RunConfigurationsWindow.class
                        .getResource("/com/editora/styles/ui-font.css")
                        .toExternalForm()));
        stage.setScene(scene);
        UiZoom.follow(stage, () -> {
            stage.setMinWidth(UiZoom.px(MIN_WIDTH));
            stage.setMinHeight(UiZoom.px(MIN_HEIGHT));
        });
    }

    /**
     * Sizes the window, before its first show, to fit the whole form at the current UI font (at least
     * {@link #WIDTH}×{@link #HEIGHT}), limited to most of the owner's screen. A fixed size cut the button row off
     * once a larger desktop text scale made the rows taller than the window.
     */
    private Dimension2D fitToContent(Window owner) {
        Parent root = stage.getScene().getRoot();
        root.applyCss();
        double width = Math.max(UiZoom.px(WIDTH), root.prefWidth(-1));
        double height = Math.max(UiZoom.px(HEIGHT), root.prefHeight(width));
        Dimension2D size = WindowPlacement.clampSize(width, height, WindowPlacement.screenOf(owner), SCREEN_FRACTION);
        // The root's size, not the stage's, so the title bar is added on top rather than taken from the form.
        if (root instanceof Region region) {
            region.setPrefSize(size.getWidth(), size.getHeight());
        }
        stage.sizeToScene();
        return size;
    }

    /** The types the Type box offers, in its order. */
    static final List<String> TYPES = List.of(
            "java",
            "spring-boot",
            "python",
            "python-module",
            "node",
            "shell",
            "groovy",
            "kotlin",
            "clojure",
            "scala",
            "c",
            "cpp",
            "go",
            "rust",
            "dart",
            "make",
            "npm");

    /**
     * The {@link FileIcons} glyph a configuration type is shown with: the one its files carry (a makefile's for
     * make, {@code package.json}'s for npm), so a type is recognised before its name is read. An unknown type —
     * one a newer build wrote — gets the plain document.
     */
    static String iconKeyFor(@Nullable String type) {
        return switch (type == null ? "" : type) {
            case "java", "spring-boot" -> "java";
            case "groovy" -> "groovy";
            case "kotlin" -> "kotlin";
            case "clojure" -> "clojure";
            case "scala" -> "scala";
            case "npm" -> "npm";
            case "python", "python-module" -> "python";
            case "node" -> "javascript";
            case "shell" -> "shell";
            case "c" -> "c";
            case "cpp" -> "cpp";
            case "go" -> "go";
            case "dart" -> "dart";
            case "rust" -> "code"; // what a Rust file carries: FileIcons has no glyph of Rust's own
            case "make" -> FileIcons.iconKeyFor("Makefile");
            default -> "generic";
        };
    }

    /**
     * The glyph a configuration type is shown with: its {@link #iconKeyFor} file glyph, but a Spring Boot app's is the
     * leaf the Spring Boot tool window carries, not Java's cup.
     */
    static Node typeIcon(String type) {
        return ScriptRunCommand.SPRING_BOOT.equals(type)
                ? FileIcons.boxed(Icons.springBoot())
                : FileIcons.forIconKey(iconKeyFor(type));
    }

    /** A row of the Type box, and the box's own face: the type's glyph, then its name. */
    private static final class TypeCell extends ListCell<String> {
        private @Nullable String shown;

        @Override
        protected void updateItem(String value, boolean empty) {
            super.updateItem(value, empty);
            String type = empty ? null : value;
            if (Objects.equals(type, shown) && (type == null) == (getGraphic() == null)) {
                return; // the same row again: keep its glyph rather than build another
            }
            shown = type;
            setText(type == null ? null : tr("settings.runConfig.type." + type));
            setGraphic(type == null ? null : typeIcon(type));
        }
    }

    private static TextField field(String promptKey) {
        TextField field = new TextField();
        field.setPromptText(tr(promptKey));
        return field;
    }

    /** The npm scripts menu under {@code browse}: picking one names it in {@code target}. */
    private static void showNpmScripts(Button browse, List<String[]> scripts, TextField target, Runnable commit) {
        ContextMenu menu = new ContextMenu();
        for (String[] script : scripts) {
            MenuItem item = new MenuItem(NpmActionsProvider.label(script[0], script[1]));
            item.setMnemonicParsing(false);
            item.setOnAction(ev -> {
                target.setText(script[0]);
                commit.run();
            });
            menu.getItems().add(item);
        }
        if (menu.getItems().isEmpty()) {
            MenuItem none = RowReasons.placeholder(new MenuItem(tr("settings.runConfig.npmNoScripts")));
            menu.getItems().add(none);
        }
        menu.show(browse, Side.BOTTOM, 0, 0);
    }

    /**
     * The scripts (name, command) of the {@code package.json} an npm configuration runs in: its working directory
     * (relative to the project root), else the project root. Empty for a remote folder or no readable file.
     */
    static List<String[]> npmScripts(java.nio.file.@Nullable Path root, String workingDir) {
        if (root == null || root.getFileSystem() != FileSystems.getDefault()) {
            return List.of();
        }
        Path dir = workingDir == null || workingDir.isBlank() ? root : root.resolve(workingDir.strip());
        try {
            NpmProject p = NpmProject.parse(Files.readString(dir.resolve("package.json")));
            return p.scripts().stream()
                    .map(n -> new String[] {n, p.commandOf(n)})
                    .toList();
        } catch (IOException | RuntimeException ex) {
            return List.of();
        }
    }

    /**
     * The profiles of the Spring Boot project a configuration runs in: its working directory (relative to the
     * project root), else the project root. Empty for a remote folder. Reads the folder: off the FX thread.
     */
    static List<String> springProfiles(java.nio.file.@Nullable Path root, String workingDir) {
        if (root == null || root.getFileSystem() != FileSystems.getDefault()) {
            return List.of();
        }
        Path dir = workingDir == null || workingDir.isBlank() ? root : root.resolve(workingDir.strip());
        return SpringBootRun.profiles(dir);
    }

    /**
     * The profiles menu under {@code browse}: each one checked when {@code target} names it, and picking one adds it
     * to the Profiles field or takes it out.
     */
    private static void showProfiles(Button browse, List<String> profiles, TextField target, Runnable commit) {
        ContextMenu menu = new ContextMenu();
        List<String> active = SpringBootRun.profileNames(target.getText());
        for (String profile : profiles) {
            CheckMenuItem item = new CheckMenuItem(profile);
            item.setMnemonicParsing(false);
            item.setSelected(active.contains(profile));
            item.setOnAction(ev -> {
                target.setText(SpringBootRun.toggleProfile(target.getText(), profile));
                commit.run();
            });
            menu.getItems().add(item);
        }
        if (menu.getItems().isEmpty()) {
            menu.getItems().add(RowReasons.placeholder(new MenuItem(tr("settings.runConfig.springNoProfiles"))));
        }
        menu.setId("run-config-profiles");
        menu.show(browse, Side.BOTTOM, 0, 0);
    }

    /** Looks for the project's Spring Boot application class, off the FX thread (see {@link #springApp}). */
    private void lookForSpringApp() {
        Path root = projectRoot == null ? null : projectRoot.get();
        if (root == null || root.getFileSystem() != FileSystems.getDefault()) {
            springApp = null;
            return;
        }
        OffFx.then("run-config-spring-app", () -> springAppOf(root), found -> springApp = found.value());
    }

    /** The application class of {@code root} when it is a Spring Boot project, else null. Reads files. */
    static @Nullable String springAppOf(Path root) {
        boolean boot = SpringBoot.inSpringBootProject(root.resolve("pom.xml")) || SpringBoot.modulesUseSpringBoot(root);
        SpringBootRun.Application app = boot ? SpringBootRun.application(root) : null;
        return app == null ? null : app.fqn();
    }

    /** TEST SEAM — the application class Add makes a Spring Boot configuration for, once looked for. */
    @Nullable
    String springAppForTest() {
        return springApp;
    }

    /** Puts {@code upper}'s row above {@code lower}'s, swapping the two rows (labels with them) when it is below. */
    private static void rowAbove(GridPane form, Node upper, Node lower) {
        Integer a = GridPane.getRowIndex(upper);
        Integer b = GridPane.getRowIndex(lower);
        if (a == null || b == null || a < b) {
            return;
        }
        for (Node node : List.copyOf(form.getChildren())) {
            Integer row = GridPane.getRowIndex(node);
            if (Objects.equals(row, a)) {
                GridPane.setRowIndex(node, b);
            } else if (Objects.equals(row, b)) {
                GridPane.setRowIndex(node, a);
            }
        }
    }

    /** The Script / target text for a file picked with Browse: relative to the project when inside it. */
    static String chosenTarget(String type, Path chosen, java.nio.file.@Nullable Path root) {
        RunConfiguration c = RunConfigDefaults.forScript(type, chosen, root);
        return c == null ? chosen.toString() : c.target();
    }

    /**
     * Fills Main class from a picked {@code .java} file, and renames the selected configuration after the class
     * while it is still named after nothing in particular ("New Configuration", or the class it launched).
     */
    void pickMainClass(Path file, TextField name, TextField mainClass) {
        pickMainClass(file, readSource(file), name, mainClass);
    }

    /** {@code file}'s text for its package and class: off the FX thread. */
    static String readSource(Path file) {
        try {
            return Files.readString(file);
        } catch (CharacterCodingException e) {
            return readLatin1(file); // a Latin-1 source still declares an ASCII package
        } catch (IOException e) {
            return ""; // unreadable: the file name (in the default package) is all there is
        }
    }

    void pickMainClass(Path file, String source, TextField name, TextField mainClass) {
        String fileName = file.getFileName() == null ? "" : file.getFileName().toString();
        String fqn = RunConfigDefaults.mainClassForSource(source, fileName);
        if (fqn == null) {
            return; // not a .java file
        }
        int index = list.getSelectionModel().getSelectedIndex();
        List<String> others = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            if (i != index) {
                others.add(items.get(i).name());
            }
        }
        name.setText(RunConfigDefaults.renamedForMainClass(
                name.getText(), mainClass.getText(), fqn, tr("settings.runConfig.newName"), others));
        mainClass.setText(fqn);
    }

    private static String readLatin1(Path file) {
        try {
            return Files.readString(file, StandardCharsets.ISO_8859_1);
        } catch (IOException e) {
            return "";
        }
    }

    private static void formRow(GridPane form, int row, String labelKey, Node control) {
        Label label = new Label(tr(labelKey));
        label.setMinWidth(Region.USE_PREF_SIZE); // "Program arguments", not "Program arg…"
        label.setLabelFor(SettingsWindow.labelTarget(control));
        form.add(label, 0, row);
        form.add(control, 1, row);
        GridPane.setHgrow(control, Priority.ALWAYS);
        if (control instanceof Region region) {
            region.setMaxWidth(Double.MAX_VALUE);
        }
    }

    /** Disables and hides (or re-enables and shows) each control together with the label on its row. */
    private static void setRowDisabled(GridPane form, boolean disabled, Node... controls) {
        for (Node control : controls) {
            show(control, !disabled);
            Integer row = GridPane.getRowIndex(control);
            for (Node node : form.getChildren()) {
                if (node instanceof Label && Objects.equals(GridPane.getRowIndex(node), row)) {
                    show(node, !disabled);
                }
            }
        }
    }

    /** Sets the text of the label in {@code control}'s row. */
    private static void relabel(GridPane form, Node control, String text) {
        Integer row = GridPane.getRowIndex(control);
        for (Node node : form.getChildren()) {
            if (node instanceof Label label && Objects.equals(GridPane.getRowIndex(node), row)) {
                label.setText(text);
            }
        }
    }

    private static void show(Node node, boolean used) {
        node.setDisable(!used);
        node.setVisible(used);
        node.setManaged(used);
    }

    private static Region spacer() {
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        return spacer;
    }

    /**
     * Replaces the row at {@code index} without the selection listener reloading (or blanking) the form.
     * {@code ListView} clears the selection when the selected element is replaced — always, when it is the only
     * one — which disabled the form and emptied every field after each committed edit; {@code keepSelected}
     * puts the selection back.
     */
    private void replaceRow(int index, RunConfiguration value, boolean keepSelected) {
        replacingRow = true;
        try {
            items.set(index, value);
            if (keepSelected) {
                list.getSelectionModel().select(index);
            }
        } finally {
            replacingRow = false;
        }
    }

    private int identityIndexOf(RunConfiguration value) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i) == value) {
                return i;
            }
        }
        return -1;
    }

    private void reload(String selectName) {
        String previous = selectName;
        if ((previous == null || previous.isBlank()) && list.getSelectionModel().getSelectedItem() != null) {
            previous = list.getSelectionModel().getSelectedItem().name();
        }
        reloading = true; // the rows are being replaced from disk: nothing in the form is a pending edit
        try {
            items.setAll(config.getWorkspaceState().getRunConfigurations());
        } finally {
            reloading = false;
        }
        refreshDeployments();
        RunConfiguration selected = null;
        if (previous != null) {
            for (RunConfiguration value : items) {
                if (previous.equals(value.name())) {
                    selected = value;
                    break;
                }
            }
        }
        if (selected == null && !items.isEmpty()) {
            selected = items.get(0);
        }
        list.getSelectionModel().select(selected);
        if (selected != null) {
            list.scrollTo(selected);
        }
    }

    /** The question before the run configuration {@code name} is removed. Pure. */
    static Confirm.Question removeQuestion(String name) {
        return new Confirm.Question(
                tr("settings.runConfig.removeTitle"),
                null,
                tr("settings.runConfig.removeConfirm", name),
                tr("confirm.action.remove"));
    }

    private void persist() {
        config.getWorkspaceState().setRunConfigurations(new ArrayList<>(items));
        config.save();
        onChanged.run();
    }
}
