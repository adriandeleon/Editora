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
 * the IDE saved for the chat's project, each with <b>Start</b>, which starts it in the chat's folder with no IDE window
 * ({@link AdeConfigRuns}); it then shows under Running, started from the ADE, with its Log and Stop. A configuration of
 * a kind that needs an IDE window says so on its row and offers <b>Open in IDE</b> instead. A folder that is no IDE
 * project has no configurations (they belong to projects), and the section hides. The list is read off the FX thread
 * each time the pane shows the folder and after each Start. FX thread.
 */
final class AdeConfigSection {

    /** The section's commands; titles are {@code command.<id>}. */
    static final String START = "ade.run.startConfig";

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
                List<RunConfiguration> result = found;
                Platform.runLater(() -> {
                    if (gen == generation) {
                        draw(result);
                    }
                });
            });
        } catch (RejectedExecutionException e) {
            // the window is closing
        }
    }

    private void draw(List<RunConfiguration> configs) {
        shown.clear();
        List<Node> boxes = new ArrayList<>();
        for (RunConfiguration c : configs) {
            Row row = new Row(c);
            shown.add(row);
            boxes.add(row.box);
        }
        rows.getChildren().setAll(boxes);
        AdeFolderPane.shown(view, !configs.isEmpty());
        startable.set(configs.stream().anyMatch(c -> AdeConfigRuns.ideOnly(c) == null));
    }

    /** Run App (P7): starts the first configuration the ADE starts; false when there is none. */
    boolean startFirst() {
        for (Row row : shown) {
            if (AdeConfigRuns.ideOnly(row.config) == null) {
                return startConfig(row.config);
            }
        }
        return false;
    }

    private void showNote(String text) {
        note.setText(text);
        AdeFolderPane.shown(note, !text.isEmpty());
    }

    /**
     * Starts {@code config} in the folder: a configuration of a kind the ADE starts, else nothing (its row says why).
     * False when nothing was started.
     */
    boolean startConfig(@Nullable RunConfiguration config) {
        Path p = project;
        Path f = folder;
        if (config == null || p == null || f == null) {
            return false;
        }
        String why = AdeConfigRuns.ideOnly(config);
        if (why != null) {
            showNote(why);
            return false;
        }
        long gen = generation;
        showNote(tr("ade.configs.starting", config.name()));
        host.startConfiguration(config, p, f, failed -> {
            if (gen != generation) {
                return;
            }
            showNote(failed == null ? tr("ade.configs.started", config.name()) : failed);
            if (failed == null) {
                started.run();
            }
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
        for (Row row : shown) {
            if (AdeConfigRuns.ideOnly(row.config) == null) {
                return row.config;
            }
        }
        return null;
    }

    /** One configuration: its name and kind (or why it needs an IDE window), then Start or Open in IDE. */
    private final class Row {
        final RunConfiguration config;
        final HBox box;
        final Label name = new Label();
        final Label detail = new Label();
        final Button action = new Button();

        Row(RunConfiguration config) {
            this.config = config;
            String why = AdeConfigRuns.ideOnly(config);
            String kind = AdeConfigRuns.kindName(config.type());
            name.setText(config.name().isBlank() ? kind : config.name());
            name.getStyleClass().add("ade-running-name");
            name.setFocusTraversable(true); // the row's stop for the keyboard: Enter starts, the Menu key lists
            name.setAccessibleRole(AccessibleRole.TEXT);
            name.setMinWidth(0);
            detail.setText(why == null ? kind : tr("ade.configs.needsIde", kind, why));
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
            box = UiZoom.spacing(new HBox(text, action), 6);
            box.setAlignment(Pos.CENTER_LEFT);
            box.getStyleClass().add("ade-running-row");
            box.setOnContextMenuRequested(e -> {
                menu().show(box, e.getScreenX(), e.getScreenY());
                e.consume();
            });
        }

        ContextMenu menu() {
            MenuItem item = AdeConfigRuns.ideOnly(config) == null
                    ? RowMenus.row(START, Icons.run(), () -> startConfig(config))
                    : RowMenus.row(AdePanes.OPEN_IN_IDE, Icons.open(), AdeConfigSection.this::openInIde);
            return new ContextMenu(item);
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
