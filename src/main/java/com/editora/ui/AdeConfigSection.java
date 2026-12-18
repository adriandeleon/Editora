package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.RejectedExecutionException;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.config.RunConfiguration;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The Run pane's run configurations (docs/ade-side-panes.md, "Run"; gap G13), between Running and the tests: the ones
 * the IDE saved for the chat's project, each with <b>Start</b>. A kind the ADE starts itself runs in the chat's folder
 * with no IDE window ({@link AdeConfigRuns}) and shows under Running, started from the ADE, with its Log and Stop. A
 * kind that needs an IDE window (Java, Spring Boot, a before-launch step, …) starts in the Run console of the IDE window
 * on the folder, which opens when none has it, and shows under Running from the IDE once its program runs; its row says
 * so, and its menu also offers <b>Show in IDE</b>. Either way the chats in the folder tell their agents with their next
 * prompt ({@link AdeRunNotes}). A configuration that names nothing to run yet offers only Show in IDE. A project that
 * saved none, or a folder that is no IDE project (configurations belong to projects), gets the app run its project files
 * name, when they name one ({@link AdeConfigRuns#detect}: {@code mvn javafx:run}, {@code gradle run}, {@code npm run
 * dev}, {@code python manage.py runserver}, …), which the ADE starts as it starts a script; of these all but a Maven
 * goal other than {@code javafx:run} / {@code spring-boot:run} have Debug ({@link #foundDebugs}). Else the section hides. The list is read off the FX
 * thread each time the pane shows the folder and after each Start. FX thread.
 */
final class AdeConfigSection {

    /** The section's commands; titles are {@code command.<id>}. */
    static final String START = "ade.run.startConfig";

    /** Debug on a configuration (docs/ade-debugger.md §2f). */
    static final String DEBUG = "ade.run.debugConfig";

    private final AdePaneHost host;
    final VBox view;
    private final Label heading = new Label();
    private final VBox rows = new VBox();
    private final Label note = new Label();
    private final List<Row> shown = new ArrayList<>();

    private @Nullable Path project;
    private @Nullable Path folder;
    /** Bumped by every start and stop: a read of an older folder is dropped. */
    private long generation;

    /** Whether an IDE window had the folder open when the list was last drawn: where an IDE-only kind starts. */
    private boolean ideOpen;

    /** What runs once a configuration started: the Running section looks again. */
    private Runnable started = () -> {};

    /**
     * Whether a configuration the ADE starts is listed: the Run pane's empty state offers Run App then (P7 of
     * docs/ade-redesign-proposals-2026-12-12.md).
     */
    final javafx.beans.property.ReadOnlyBooleanWrapper startable = new javafx.beans.property.ReadOnlyBooleanWrapper();

    AdeConfigSection(AdePaneHost host) {
        this.host = host;
        heading.setText(tr("ade.configs.heading"));
        heading.getStyleClass().add("ade-running-heading");
        rows.getStyleClass().add("ade-running-rows");
        rows.setAccessibleRole(AccessibleRole.PARENT);
        rows.setAccessibleText(tr("ade.configs.list"));
        note.getStyleClass().add("ade-placeholder");
        note.setWrapText(true);
        note.setFocusTraversable(true);
        note.setAccessibleRole(AccessibleRole.TEXT);
        view = UiZoom.spacing(new VBox(heading, rows, note), 4);
        view.getStyleClass().add("ade-configs");
        showNote("");
        AdeFolderPane.shown(view, false);
    }

    /** What shows the Debug pane once a configuration's debug session is starting. */
    private Runnable debugging = () -> {};

    /** Sets what shows the Debug pane once a configuration's debug session is starting. */
    void setOnDebugging(Runnable debugging) {
        this.debugging = debugging;
    }

    /**
     * Debug on {@code config} (§2f): on the folder's own debugger for a kind it launches, else in the IDE window on the
     * folder ({@link AdePaneHost#debugConfiguration}). False when nothing was asked.
     */
    boolean debugConfig(@Nullable RunConfiguration config) {
        Path p = project;
        Path f = folder;
        if (config == null || p == null || f == null || !AdeConfigRuns.debuggable(config) || undebuggable(config)) {
            return false;
        }
        if (!hasStart(config)) {
            showNote(tr("ade.configs.ideOnly.incomplete"));
            return false;
        }
        long gen = generation;
        showNote(tr("ade.configs.debugging", config.name()));
        host.debugConfiguration(config, p, f, failed -> {
            if (gen != generation) {
                return;
            }
            if (failed != null) {
                showNote(failed);
                return;
            }
            showNote(tr(
                    AdeConfigRuns.debugsHere(config) && (!ideOpen || AdeConfigRuns.debugsBuildRun(config))
                            ? "ade.configs.debugStarted"
                            : "ade.configs.debugInIde",
                    config.name()));
            debugging.run();
        });
        return true;
    }

    /**
     * Debug App (§2e): the first configuration the folder's debugger launches, else the first the IDE window on the
     * folder debugs; null when none can be debugged.
     */
    @Nullable
    RunConfiguration firstDebuggable() {
        return firstDebuggable(shown.stream()
                .filter(r -> !r.found || foundDebugs(r.config))
                .map(r -> r.config)
                .toList());
    }

    /**
     * Whether {@code found}, a run read off the project's files ({@link AdeConfigRuns#detect}), has Debug: the folder's
     * own debugger launches it, as it launches a saved one (a Python script with its arguments, a {@code -m} module such
     * as {@code flask} or {@code uvicorn}, the package manager's {@code run <script>} under js-debug), or, a Maven or
     * Gradle run, starts it with its app's JVM waiting for the debugger ({@link AdeConfigRuns#debugsBuildRun}). Pure.
     */
    static boolean foundDebugs(RunConfiguration found) {
        return AdeConfigRuns.debugsHere(found);
    }

    /** Whether {@code config} is a run read off the project's files that has no Debug ({@link #foundDebugs}). */
    private boolean undebuggable(RunConfiguration config) {
        for (Row row : shown) {
            if (row.found && !foundDebugs(row.config) && row.config.equals(config)) {
                return true;
            }
        }
        return false;
    }

    /** The first of {@code configs} the folder's debugger launches, else the first an IDE window debugs. Pure. */
    static @Nullable RunConfiguration firstDebuggable(List<RunConfiguration> configs) {
        for (RunConfiguration c : configs) {
            if (AdeConfigRuns.debugsHere(c) && hasStart(c)) {
                return c;
            }
        }
        for (RunConfiguration c : configs) {
            if (AdeConfigRuns.debuggable(c) && hasStart(c)) {
                return c;
            }
        }
        return null;
    }

    /** Sets what runs once a configuration started (the Running section's next scan). */
    void setOnStarted(Runnable started) {
        this.started = started;
    }

    /** Lists the configurations of the project at {@code projectRoot} for {@code where}, its folder or a worktree. */
    void start(Path projectRoot, Path where) {
        stop();
        project = projectRoot;
        folder = where;
        read();
    }

    /** Forgets the folder: the rows go. */
    void stop() {
        generation++;
        project = null;
        folder = null;
        shown.clear();
        rows.getChildren().clear();
        showNote("");
        AdeFolderPane.shown(view, false);
        startable.set(false);
    }

    /** Reads the project's configurations again, off the FX thread. */
    void read() {
        Path p = project;
        Path f = folder;
        if (p == null) {
            return;
        }
        long gen = generation;
        try {
            host.io().execute(() -> {
                List<RunConfiguration> found;
                try {
                    found = host.runConfigurations(p);
                } catch (RuntimeException e) {
                    found = List.of();
                }
                AdeConfigRuns.Found run = null;
                if (found.isEmpty() && f != null) {
                    try {
                        run = host.projectRun(f);
                    } catch (RuntimeException e) {
                        run = null;
                    }
                }
                List<RunConfiguration> result = found;
                AdeConfigRuns.Found detected = run;
                Platform.runLater(() -> {
                    if (gen == generation) {
                        draw(result, detected);
                    }
                });
            });
        } catch (RejectedExecutionException e) {
            // the window is closing
        }
    }

    private void draw(List<RunConfiguration> configs, AdeConfigRuns.@Nullable Found detected) {
        Path f = folder;
        ideOpen = f != null && host.ideWindowOn(f);
        shown.clear();
        List<Node> boxes = new ArrayList<>();
        for (RunConfiguration c : configs) {
            Row row = new Row(c, null);
            shown.add(row);
            boxes.add(row.box);
        }
        if (detected != null) {
            Row row = new Row(detected.config(), detected.file());
            shown.add(row);
            boxes.add(row.box);
        }
        rows.getChildren().setAll(boxes);
        AdeFolderPane.shown(view, !boxes.isEmpty());
        startable.set(first() != null);
    }

    /**
     * Run App (P7): starts the first configuration the ADE starts, else the first one the IDE window open on the folder
     * starts; false when there is none.
     */
    boolean startFirst() {
        return startConfig(first());
    }

    /**
     * Whether {@code cfg} has a Start: it names something to run, and the ADE starts its kind or an IDE window does.
     * Pure.
     */
    static boolean hasStart(RunConfiguration cfg) {
        return !(com.editora.run.ScriptRunCommand.needsTarget(cfg.type())
                && cfg.target().isBlank());
    }

    /**
     * The configuration Run App and the keyboard's Start take with none chosen: the first the ADE starts itself, else,
     * with an IDE window open on the folder, the first it starts there; null when there is none. Opening an IDE window
     * is left to a row's own Start.
     */
    private @Nullable RunConfiguration first() {
        for (Row row : shown) {
            if (AdeConfigRuns.ideOnly(row.config) == null) {
                return row.config;
            }
        }
        if (ideOpen) {
            for (Row row : shown) {
                if (hasStart(row.config)) {
                    return row.config;
                }
            }
        }
        return null;
    }

    private void showNote(String text) {
        note.setText(text);
        AdeFolderPane.shown(note, !text.isEmpty());
    }

    /**
     * Starts {@code config} in the folder: with no IDE window for a kind the ADE starts, else in the IDE window on the
     * folder ({@link AdePaneHost#startConfiguration}). A configuration that names nothing to run yet is not started
     * (its row says why). False when nothing was started.
     */
    boolean startConfig(@Nullable RunConfiguration config) {
        Path p = project;
        Path f = folder;
        if (config == null || p == null || f == null) {
            return false;
        }
        if (!hasStart(config)) {
            showNote(tr("ade.configs.ideOnly.incomplete"));
            return false;
        }
        boolean inIde = AdeConfigRuns.ideOnly(config) != null;
        long gen = generation;
        showNote(tr("ade.configs.starting", config.name()));
        host.startConfiguration(config, p, f, failed -> {
            if (gen != generation) {
                return;
            }
            if (failed != null) {
                showNote(failed);
                return;
            }
            String said =
                    inIde ? tr("ade.configs.startedInIde", config.name()) : tr("ade.configs.started", config.name());
            showNote(said + " " + tr("ade.configs.agentHears"));
            if (inIde) {
                ideOpen = true; // it is now: the rows say "the IDE window" from the next read on
            }
            started.run();
        });
        return true;
    }

    /** Shows the IDE window's Run on the folder: where a configuration the ADE does not start runs. */
    void openInIde() {
        Path f = folder;
        if (f != null) {
            host.showInIde(f, AdePaneHost.RUN);
        }
    }

    /** The configuration the keyboard is in, else the first one the ADE starts; null when there is none. */
    @Nullable
    RunConfiguration target() {
        Scene scene = view.getScene();
        Node owner = scene == null ? null : scene.getFocusOwner();
        for (Row row : shown) {
            for (Node n = owner; n != null; n = n.getParent()) {
                if (n == row.box) {
                    return row.config;
                }
            }
        }
        return first();
    }

    /**
     * One configuration: its name and kind (and, for a kind that needs an IDE window, that it starts in one, and why),
     * then Start, or Show in IDE for one that names nothing to run yet.
     */
    private final class Row {
        final RunConfiguration config;
        /** Whether it was read off the project's files ({@link AdeConfigRuns#detect}), not saved. */
        final boolean found;

        final HBox box;
        final Label name = new Label();
        final Label detail = new Label();
        final Button action = new Button();
        /** Debug, for a configuration a debugger runs ({@link AdeConfigRuns#debuggable}). */
        final Button debug = new Button();

        /** {@code foundIn}: the build file a run the project saved no configuration for was read from, else null. */
        Row(RunConfiguration config, @Nullable String foundIn) {
            this.config = config;
            this.found = foundIn != null;
            String why = AdeConfigRuns.ideOnly(config);
            boolean start = hasStart(config);
            String kind = AdeConfigRuns.kindName(config.type());
            name.setText(config.name().isBlank() ? kind : config.name());
            name.getStyleClass().add("ade-running-name");
            name.setFocusTraversable(true); // the row's stop for the keyboard: Enter starts, the Menu key lists
            name.setAccessibleRole(AccessibleRole.TEXT);
            name.setMinWidth(0);
            detail.setText(
                    foundIn != null
                            ? tr("ade.configs.found", kind, foundIn)
                            : why == null
                                    ? kind
                                    : !start
                                            ? tr("ade.configs.needsIde", kind, tr("ade.configs.ideOnly.incomplete"))
                                            : tr(ideOpen ? "ade.configs.inIde" : "ade.configs.opensIde", kind, why));
            detail.getStyleClass().add("ade-placeholder");
            detail.setWrapText(true);
            detail.setMinWidth(0);
            name.setAccessibleText(tr("ade.running.row", name.getText(), detail.getText()));
            VBox text = new VBox(name, detail);
            text.setMinWidth(0);
            text.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(text, Priority.ALWAYS);
            action.getStyleClass().addAll("flat", "small");
            action.setMinWidth(Region.USE_PREF_SIZE);
            if (why == null) {
                action.setText(tr("ade.configs.start"));
                CommandTips.name(action, START, () -> tr("ade.configs.startTip", name.getText()));
                action.setOnAction(e -> startConfig(config));
            } else if (start) {
                action.setText(tr("ade.configs.start"));
                CommandTips.name(action, START, () -> tr("ade.configs.startInIdeTip", name.getText()));
                action.setOnAction(e -> startConfig(config));
            } else {
                action.setText(tr("ade.folderPane.openInIde"));
                CommandTips.name(action, AdePanes.OPEN_IN_IDE, () -> tr("ade.configs.openTip", name.getText()));
                action.setOnAction(e -> openInIde());
            }
            name.setOnKeyPressed(e -> {
                if (e.getCode() == KeyCode.ENTER) {
                    action.fire();
                    e.consume();
                }
            });
            debug.setText(tr("ade.configs.debug"));
            debug.getStyleClass().addAll("flat", "small");
            debug.setMinWidth(Region.USE_PREF_SIZE);
            CommandTips.name(debug, DEBUG, () -> tr("ade.configs.debugTip", name.getText()));
            debug.setOnAction(e -> debugConfig(config));
            // A run read off the project's files has Debug only when it is Python (foundDebugs).
            AdeFolderPane.shown(
                    debug, start && (foundIn == null || foundDebugs(config)) && AdeConfigRuns.debuggable(config));
            box = UiZoom.spacing(new HBox(text, debug, action), 6);
            box.setAlignment(Pos.CENTER_LEFT);
            box.getStyleClass().add("ade-running-row");
            box.setOnContextMenuRequested(e -> {
                menu().show(box, e.getScreenX(), e.getScreenY());
                e.consume();
            });
        }

        ContextMenu menu() {
            List<MenuItem> items = new ArrayList<>();
            if (hasStart(config)) {
                items.add(RowMenus.row(START, Icons.run(), () -> startConfig(config)));
                if ((!found || foundDebugs(config)) && AdeConfigRuns.debuggable(config)) {
                    items.add(RowMenus.row(DEBUG, Icons.debug(), () -> debugConfig(config)));
                }
            }
            if (AdeConfigRuns.ideOnly(config) != null) {
                items.add(RowMenus.row(AdePanes.OPEN_IN_IDE, Icons.open(), AdeConfigSection.this::openInIde));
            }
            return new ContextMenu(items.toArray(MenuItem[]::new));
        }
    }

    // --- for tests ---------------------------------------------------------------------------------------------------

    /** The rows' names, details and button words, one line each: "name | detail | button". */
    List<String> rowsText() {
        List<String> out = new ArrayList<>();
        for (Row row : shown) {
            out.add(row.name.getText() + " | " + row.detail.getText() + " | " + row.action.getText());
        }
        return out;
    }

    /** The Debug button of configuration {@code name}, null when it has no row. */
    @Nullable
    Button debugButton(String name) {
        for (Row row : shown) {
            if (row.config.name().equals(name)) {
                return row.debug;
            }
        }
        return null;
    }

    /** The row button of configuration {@code name}, null when it has no row. */
    @Nullable
    Button button(String name) {
        for (Row row : shown) {
            if (row.config.name().equals(name)) {
                return row.action;
            }
        }
        return null;
    }

    /** The row menu of configuration {@code name}, null when it has no row. */
    @Nullable
    ContextMenu menuOf(String name) {
        for (Row row : shown) {
            if (row.config.name().equals(name)) {
                return row.menu();
            }
        }
        return null;
    }

    String noteText() {
        return note.getText();
    }
}
