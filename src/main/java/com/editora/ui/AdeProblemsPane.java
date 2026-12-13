package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.project.ProjectDiagnostics;
import com.editora.project.ProjectServices;
import com.editora.project.ProjectServicesRegistry;
import com.editora.text.LspDiagnostic;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE's Problems pane (docs/ade-side-panes.md): what the language servers say about the files the shown chat's
 * agent touched ({@link AdeTouchedFiles}), from the folder's windowless diagnostics ({@link ProjectDiagnostics}, ADE
 * M2). Errors first; each row says its severity as a glyph of its own shape and a word, the file and line, and the
 * message. Enter opens the file at the line in the IDE window on the folder; Open in IDE shows that window's Problems.
 *
 * <p>The summary names the language servers that checked the files, or says that none checks them here, so "no
 * problems" is never read as a clean bill when nothing looked (ADE UI/UX review 2026-12-11, W25). Ask the Agent drafts
 * a prompt about the selected problem, with its file and line, in the session's composer (W24). With no problem the
 * pane is its summary alone, no empty list (V9).
 *
 * <p>While on screen it watches the chat's transcript (a newly touched file) and the folder's diagnostics, and redraws
 * once per pulse. Hidden, it holds no listener, no watcher and no lease. FX thread.
 */
final class AdeProblemsPane extends AdeFolderPane {

    /** Most rows the list shows. */
    static final int MAX_ROWS = 1000;

    /** One diagnostic of a touched file. */
    record Row(Path file, LspDiagnostic diagnostic) {}

    private final Label summary = new Label();
    private final ListView<Row> list = new ListView<>();
    private final Label placeholder = new Label();
    private final AdeTouchedFiles touched = new AdeTouchedFiles(file -> refreshSoon());

    /** Ask the Agent about the selected problem (W24), under the list. */
    private final Button askButton = new Button();

    /**
     * The language servers of the folder's services that run now, by name (W25): a summary per pulse reads them, once.
     * Tests set their own.
     */
    private Function<ProjectServices, List<String>> servers = AdeProblemsPane::serversOf;

    private ProjectServicesRegistry.@Nullable Lease lease;
    private @Nullable Runnable unwatch;

    /**
     * Each touched file's diagnostics key (its real path), worked out once per folder followed: a refresh, every pulse
     * while reports come, read the real path of every touched file on the FX thread (ADE review round 2, L4). A file
     * that does not exist yet is not kept, so its key is worked out again once it does.
     */
    private final Map<Path, Path> keys = new HashMap<>();

    /** How many keys were worked out from the disk (tests). */
    private int keyReads;

    AdeProblemsPane(AdePaneHost host) {
        super(host, tr("ade.problemsPane.openTip"));
        summary.getStyleClass().add("ade-problems-summary");
        summary.setWrapText(true);
        summary.setFocusTraversable(true);
        summary.setAccessibleRole(AccessibleRole.TEXT);
        placeholder.getStyleClass().add("ade-placeholder");
        placeholder.setWrapText(true);
        list.setPlaceholder(placeholder);
        list.getStyleClass().add("ade-problems-list");
        list.setAccessibleText(tr("ade.problemsPane.list"));
        list.setCellFactory(v -> new Cell(this));
        list.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER && list.getSelectionModel().getSelectedItem() != null) {
                openSelected();
                e.consume();
            }
        });
        list.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                openSelected();
            }
        });
        RowMenus.install(
                list,
                () -> list.getSelectionModel().getSelectedItem() != null,
                RowMenus.row(AdePanes.OPEN_SELECTED, Icons.problems(), this::openSelected),
                RowMenus.row(AdePanes.COPY_SELECTED, "edit.copy", Icons.copy(), this::copySelected),
                RowMenus.row(AdePanes.ASK_AGENT, Icons.agent(), this::askAgent));
        RowMenus.onCopyKey(list, this::copySelected);
        VBox.setVgrow(list, Priority.ALWAYS);
        askButton.setText(tr("ade.ask.button"));
        askButton.getStyleClass().add("small");
        askButton.setMinWidth(Region.USE_PREF_SIZE);
        ControlNames.tip(askButton, tr("ade.ask.problem.tip"));
        askButton.setOnAction(e -> askAgent());
        root.getChildren().addAll(summary, list, askButton);
        enter();
    }

    @Override
    void leave() {
        keys.clear();
        touched.follow(null, null);
        Runnable stop = unwatch;
        unwatch = null;
        if (stop != null) {
            stop.run();
        }
        ProjectServicesRegistry.Lease held = lease;
        lease = null;
        if (held != null) {
            held.close();
        }
    }

    @Override
    void enter() {
        Path f = folder;
        if (f != null) {
            ProjectServicesRegistry.Lease taken = host.lease(f);
            lease = taken;
            if (taken != null) {
                unwatch = taken.services().diagnostics().watch(this::refreshSoon);
            }
            touched.follow(model, f);
            showNote(host.ideWindowOn(f) ? tr("ade.problemsPane.ideNote") : "");
        } else {
            showNote("");
        }
        refresh();
    }

    @Override
    void refresh() {
        ProjectServicesRegistry.Lease held = lease;
        ProjectDiagnostics diagnostics = held == null ? null : held.services().diagnostics();
        List<Row> rows = new ArrayList<>();
        int errors = 0;
        int warnings = 0;
        int others = 0;
        if (diagnostics != null) {
            for (Path file : touched.files()) {
                Path key = keys.get(file);
                if (key == null) {
                    keyReads++;
                    key = ProjectDiagnostics.keyOf(file);
                    if (key != null) {
                        keys.put(file, key);
                    }
                }
                for (LspDiagnostic d : key == null ? diagnostics.of(file) : diagnostics.ofKey(key)) {
                    rows.add(new Row(file, d));
                    switch (d.severity()) {
                        case ERROR -> errors++;
                        case WARNING -> warnings++;
                        default -> others++;
                    }
                }
            }
        }
        rows.sort(Comparator.comparingInt((Row r) -> r.diagnostic().severity().ordinal())
                .thenComparing(r -> r.file().toString())
                .thenComparingInt(r -> r.diagnostic().startLine()));
        int files = touched.files().size();
        String text;
        if (folder == null) {
            text = emptyText();
        } else if (files == 0) {
            text = tr("ade.problemsPane.noFiles");
        } else {
            String by =
                    checkedBy(diagnostics == null || held == null ? List.of() : servers.apply(held.services()), rows);
            if (rows.isEmpty()) {
                text = by.isEmpty()
                        ? tr("ade.problemsPane.unchecked", files)
                        : tr("ade.problemsPane.cleanBy", files, by);
            } else {
                text = by.isEmpty()
                        ? tr("ade.problemsPane.summary", errors, warnings, others, files)
                        : tr("ade.problemsPane.summaryBy", errors, warnings, others, files, by);
            }
        }
        summary.setText(text);
        summary.setAccessibleText(text);
        Row selected = list.getSelectionModel().getSelectedItem();
        list.getItems().setAll(ListCap.head(rows, MAX_ROWS));
        if (selected != null) {
            int at = list.getItems().indexOf(selected);
            if (at >= 0) {
                list.getSelectionModel().select(at);
            }
        }
        // The summary says it all ("No problems in the files this chat changed"); the list under it said "No
        // problems." again (ADE review 2026-12-10, U14), and an empty list drew a large empty box under it (V9).
        placeholder.setText("");
        shown(list, !rows.isEmpty());
        shown(askButton, !rows.isEmpty());
    }

    /**
     * Who checked the files, for the summary (W25): the language servers that run for the folder, else the sources the
     * problems name; "" when neither says (no server checks these files here). Pure.
     */
    static String checkedBy(List<String> running, List<Row> rows) {
        java.util.LinkedHashSet<String> names = new java.util.LinkedHashSet<>(running);
        if (names.isEmpty()) {
            for (Row r : rows) {
                String source = r.diagnostic().source();
                if (source != null && !source.isBlank()) {
                    names.add(source.strip());
                }
            }
        }
        return String.join(", ", names);
    }

    /** The language servers {@code services} runs now, by their names; none when it started none. */
    static List<String> serversOf(ProjectServices services) {
        com.editora.lsp.LspManager lsp = services.lspIfBuilt();
        if (lsp == null) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (String id : lsp.runningServerIds()) {
            String name = com.editora.lsp.LspServerRegistry.displayNameFor(id);
            out.add(name == null ? id : name);
        }
        return out;
    }

    /** Has the summary read the running servers from {@code next} (tests). */
    void servers(Function<ProjectServices, List<String>> next) {
        servers = next;
    }

    /**
     * Ask the Agent (W24): the selected problem, else the first, with its file, line and source, drafted in the
     * session's composer. False with no problem.
     */
    @Override
    public boolean askAgent() {
        Row row = list.getSelectionModel().getSelectedItem();
        if (row == null && !list.getItems().isEmpty()) {
            row = list.getItems().getFirst();
        }
        if (row == null) {
            return false;
        }
        LspDiagnostic d = row.diagnostic();
        ask.accept(AdeAskAgent.problem(
                severityWord(d.severity()), relative(row.file()), d.startLine() + 1, d.message(), d.source()));
        return true;
    }

    @Override
    public void focus() {
        if (list.getItems().isEmpty()) {
            summary.requestFocus();
        } else {
            list.requestFocus();
            if (list.getSelectionModel().isEmpty()) {
                list.getSelectionModel().selectFirst();
            }
        }
    }

    @Override
    void openInIde() {
        Path f = folder;
        if (f != null) {
            host.showInIde(f, AdePaneHost.PROBLEMS);
        }
    }

    /** The selected problem's file, at its line, in the IDE window on the folder. */
    @Override
    void openSelected() {
        Path f = folder;
        Row row = list.getSelectionModel().getSelectedItem();
        if (f != null && row != null) {
            host.openInIde(f, row.file(), row.diagnostic().startLine() + 1);
        }
    }

    @Override
    boolean copySelected() {
        Row row = list.getSelectionModel().getSelectedItem();
        return row != null && RowMenus.copy(spoken(row));
    }

    /** "Error: src/A.java, line 3: message", the row in words. */
    String spoken(Row row) {
        LspDiagnostic d = row.diagnostic();
        return tr(
                "ade.problemsPane.row",
                severityWord(d.severity()),
                relative(row.file()),
                d.startLine() + 1,
                message(d));
    }

    private static String message(LspDiagnostic d) {
        String first = d.message().strip();
        int nl = first.indexOf('\n');
        return nl < 0 ? first : first.substring(0, nl);
    }

    static String glyph(LspDiagnostic.Severity severity) {
        return switch (severity) {
            case ERROR -> "✖";
            case WARNING -> "⚠";
            case INFO -> "ℹ";
            case HINT -> "•";
        };
    }

    static String severityWord(LspDiagnostic.Severity severity) {
        return tr("ade.problemsPane.severity." + severity.name().toLowerCase(Locale.ROOT));
    }

    // --- for tests ---------------------------------------------------------------------------------------------------

    String summaryText() {
        return summary.getText();
    }

    List<Row> rows() {
        return List.copyOf(list.getItems());
    }

    ListView<Row> list() {
        return list;
    }

    Button askButton() {
        return askButton;
    }

    AdeTouchedFiles touched() {
        return touched;
    }

    /** How many touched files' keys were read from the disk (tests). */
    int keyReads() {
        return keyReads;
    }

    private static final class Cell extends ListCell<Row> {
        private final AdeProblemsPane pane;
        private final Label glyph = new Label();
        private final Label where = new Label();
        private final Label message = new Label();
        private final VBox box;

        Cell(AdeProblemsPane pane) {
            this.pane = pane;
            glyph.getStyleClass().add("ade-problem-glyph");
            glyph.setMinWidth(Label.USE_PREF_SIZE);
            where.getStyleClass().add("ade-problem-where");
            HBox head = UiZoom.spacing(new HBox(glyph, where), 6);
            head.setAlignment(Pos.CENTER_LEFT);
            message.setWrapText(true);
            message.setMinWidth(0);
            box = UiZoom.spacing(new VBox(head, message), 2);
            box.setMinWidth(0);
            box.setPrefWidth(0); // wraps to the column's width instead of scrolling sideways
            box.setMaxWidth(Double.MAX_VALUE);
        }

        @Override
        protected void updateItem(@Nullable Row row, boolean empty) {
            super.updateItem(row, empty);
            getStyleClass().removeIf(s -> s.startsWith("ade-problem-") && !s.equals("ade-problem-glyph"));
            if (empty || row == null) {
                setGraphic(null);
                setText(null);
                setAccessibleText(null);
                return;
            }
            LspDiagnostic d = row.diagnostic();
            glyph.setText(glyph(d.severity()));
            where.setText(tr("ade.problemsPane.where", pane.relative(row.file()), d.startLine() + 1));
            message.setText(message(d));
            getStyleClass().add("ade-problem-" + d.severity().name().toLowerCase(Locale.ROOT));
            setText(null);
            setGraphic(box);
            setAccessibleText(pane.spoken(row));
        }
    }
}
