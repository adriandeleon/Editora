package com.editora.ui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.editor.logviewer.LogView;
import com.editora.logviewer.LogLevel;
import com.editora.logviewer.LogTail;
import com.editora.logviewer.LogTailService;
import com.editora.run.StackTraceLinks;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * An agent-started app's output in the Run pane, under the app's row (docs/ade-ide-tools.md, T9; decision D9): the
 * tail of the file its command wrote, followed as it grows, each line coloured by its level ({@link AdeRunLogLines}),
 * filtered to Errors, Warnings or All. A stack trace's frames open their source in the Files pane at the line (double
 * click or Enter), and <b>Ask the Agent</b> drafts the trace, with the 20 lines before it, in the session's composer;
 * nothing is sent. Open in IDE opens the file in the IDE window, as Show Log did before.
 *
 * <p>The file is read off the FX thread and followed ({@link LogTailService}) only while the panel is open: {@link
 * #close} stops the follow and its thread. The list keeps at most the log viewer's follow cap ({@link
 * LogView#FOLLOW_CAP} characters), dropping the oldest lines. A rotated or truncated file starts the list again from
 * its first line; a file gone for a moment is waited for. FX thread.
 */
final class AdeRunLog {

    /** Most characters the list keeps: the log viewer's own limit. */
    static final int CAP = LogView.FOLLOW_CAP;

    /** How many lines ahead of a trace Ask the Agent takes with it. */
    static final int BEFORE = 20;

    /** Most characters a row shows of a line; Copy and Ask the Agent take all of it. */
    static final int SHOWN = 1_000;

    /** The rows the list is high. */
    static final int ROWS = 14;

    /** Which lines the list shows. */
    enum Filter {
        ERRORS(LogLevel.ERROR),
        WARNINGS(LogLevel.WARN),
        ALL(null);

        final @Nullable LogLevel least;

        Filter(@Nullable LogLevel least) {
            this.least = least;
        }
    }

    /** What the panel asks of the Run pane. */
    interface Host {
        /** Where the file is read: never the FX thread in the app. */
        Executor io();

        /** Shows {@code file} at {@code line} (1-based): the Files pane for a file of the folder, else the IDE. */
        void view(Path file, int line);

        /** Opens {@code file} at {@code line} (1-based; 0 for none) in the IDE window on the folder. */
        void openInIde(Path file, int line);

        /** Puts {@code prompt} in the shown session's composer, unsent. */
        void ask(String prompt);

        /** The panel's Close: the section lets go of it. */
        void close();
    }

    private final Path folder;
    private final Path file;
    private final String app;
    private final long pid;
    private final Host host;

    final VBox view;
    private final Label title = new Label();
    private final Label note = new Label();
    private final ToggleGroup filters = new ToggleGroup();
    private final ToggleButton errors = new ToggleButton(tr("ade.runLog.errors"));
    private final ToggleButton warnings = new ToggleButton(tr("ade.runLog.warnings"));
    private final ToggleButton all = new ToggleButton(tr("ade.runLog.all"));
    private final Button askButton = new Button(tr("ade.ask.button"));
    private final Button openInIde = new Button(tr("ade.folderPane.openInIde"));
    private final Button closeButton = new Button();
    private final ObservableList<AdeRunLogLines.Line> lines = FXCollections.observableArrayList();
    private final FilteredList<AdeRunLogLines.Line> filtered = new FilteredList<>(lines, l -> true);
    private final ListView<AdeRunLogLines.Line> list = new ListView<>(filtered);

    private AdeRunLogLines reader = new AdeRunLogLines();
    /** The file's last line while its line break is not written yet; shown last, read again with what follows. */
    private String partial = "";

    private boolean pendingShown;
    private long chars;
    private boolean anyTrace;
    private boolean ended;
    private Filter filter = Filter.ALL;

    private @Nullable LogTailService tails;
    private LogTailService.@Nullable Handle follow;
    /** Bumped by {@link #close}: a read under way when it closed is dropped. */
    private int generation;

    private boolean reading;
    private int rotations;

    AdeRunLog(Path folder, Path file, String app, long pid, Host host) {
        this.folder = folder;
        this.file = file;
        this.app = app;
        this.pid = pid;
        this.host = host;
        title.getStyleClass().add("ade-run-log-title");
        title.setMinWidth(0);
        title.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(title, Priority.ALWAYS);
        for (ToggleButton b : List.of(errors, warnings, all)) {
            b.setToggleGroup(filters);
            b.getStyleClass().addAll("small", "ade-run-log-filter");
            b.setMinWidth(Region.USE_PREF_SIZE);
        }
        errors.setUserData(Filter.ERRORS);
        warnings.setUserData(Filter.WARNINGS);
        all.setUserData(Filter.ALL);
        ControlNames.tip(errors, tr("ade.runLog.errors.tip"));
        ControlNames.tip(warnings, tr("ade.runLog.warnings.tip"));
        ControlNames.tip(all, tr("ade.runLog.all.tip"));
        all.setSelected(true);
        filters.selectedToggleProperty().addListener((o, was, now) -> {
            if (now == null) {
                filters.selectToggle(was); // one is always on
            } else if (now.getUserData() instanceof Filter f) {
                setFilter(f);
            }
        });
        for (Button b : List.of(askButton, openInIde, closeButton)) {
            b.getStyleClass().addAll("flat", "small");
            b.setMinWidth(Region.USE_PREF_SIZE);
        }
        ControlNames.tip(askButton, tr("ade.runLog.ask.tip"));
        askButton.setOnAction(e -> askAgent());
        AdeFolderPane.shown(askButton, false);
        ControlNames.tip(openInIde, tr("ade.runLog.openInIde.tip", app));
        openInIde.setOnAction(e -> host.openInIde(file, 0));
        closeButton.setGraphic(Icons.closeSmall());
        ControlNames.tip(closeButton, tr("ade.runLog.close.tip"));
        closeButton.setOnAction(e -> host.close());
        HBox head = UiZoom.spacing(new HBox(title, errors, warnings, all, askButton, openInIde, closeButton), 4);
        head.setAlignment(Pos.CENTER_LEFT);
        note.getStyleClass().add("ade-placeholder");
        note.setWrapText(true);
        note.setFocusTraversable(true); // reachable, so a screen reader reads why the list is empty
        note.setAccessibleRole(AccessibleRole.TEXT);
        AdeFolderPane.shown(note, false);
        Label placeholder = new Label(tr("ade.runLog.empty"));
        placeholder.getStyleClass().add("ade-placeholder");
        placeholder.setWrapText(true);
        list.setPlaceholder(placeholder);
        list.getStyleClass().addAll("ade-run-list", "ade-run-log-list");
        list.setAccessibleText(tr("ade.runLog.list", app));
        list.setCellFactory(v -> new Cell());
        UiZoom.prefHeight(list, ROWS * 22.0);
        list.setMinHeight(Region.USE_PREF_SIZE);
        list.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER && openSelected()) {
                e.consume();
            }
        });
        list.getSelectionModel().selectedItemProperty().addListener((o, was, now) -> showAsk());
        RowMenus.install(
                list,
                () -> list.getSelectionModel().getSelectedItem() != null,
                RowMenus.row(AdePanes.OPEN_SELECTED, Icons.open(), this::openSelected),
                RowMenus.row(AdePanes.COPY_SELECTED, "edit.copy", Icons.copy(), this::copySelected),
                RowMenus.row(AdePanes.ASK_AGENT, Icons.agent(), this::askAgent));
        RowMenus.onCopyKey(list, this::copySelected);
        view = UiZoom.spacing(new VBox(head, note, list), 2);
        view.getStyleClass().add("ade-run-log");
        drawTitle();
    }

    /** Reads the file's tail off the FX thread, then follows it. */
    void start() {
        int gen = generation;
        reading = true;
        AdeRunLogLines fresh = new AdeRunLogLines();
        try {
            host.io().execute(() -> {
                Chunk read;
                long offset;
                String problem = null;
                try {
                    LogTail.Tail tail = LogTail.readTail(file, CAP);
                    read = split(fresh, "", tail.text());
                    offset = tail.offset();
                } catch (NoSuchFileException gone) {
                    read = new Chunk(List.of(), "", false);
                    offset = 0; // followed from its first byte once it is there
                    problem = tr("ade.runLog.missing", String.valueOf(file.getFileName()));
                } catch (IOException | RuntimeException e) {
                    read = new Chunk(List.of(), "", false);
                    offset = -1;
                    problem = tr("ade.runLog.error", String.valueOf(e.getMessage()));
                }
                Chunk result = read;
                long from = offset;
                String said = problem;
                Platform.runLater(() -> started(gen, fresh, result, from, said));
            });
        } catch (RejectedExecutionException e) {
            reading = false; // the window is closing
        }
    }

    private void started(int gen, AdeRunLogLines read, Chunk chunk, long offset, @Nullable String problem) {
        if (gen != generation) {
            return;
        }
        reading = false;
        reader = read;
        say(problem);
        add(chunk);
        if (offset < 0) {
            return; // unreadable: nothing to follow
        }
        LogTailService service = new LogTailService();
        tails = service;
        follow = service.follow(file, offset, StandardCharsets.UTF_8, new LogTailService.Listener() {
            @Override
            public void appended(String text, LogTailService.FileState state) {
                say(null);
                append(text);
            }

            @Override
            public void rotated(String text, LogTailService.FileState state) {
                rotations++;
                clear();
                say(tr("ade.runLog.rotated"));
                append(text);
            }

            @Override
            public void missing() {
                say(tr("ade.runLog.missing", String.valueOf(file.getFileName())));
            }

            @Override
            public void error(String message) {
                say(tr("ade.runLog.error", message));
            }
        });
    }

    /** Stops following the file and ends its thread; the panel shows nothing new after this. */
    void close() {
        generation++;
        reading = false;
        LogTailService.Handle h = follow;
        follow = null;
        if (h != null) {
            h.stop();
        }
        LogTailService s = tails;
        tails = null;
        if (s != null) {
            s.shutdown();
        }
    }

    /** The app's process is gone: the title says so, and the file stays followed while the panel is open. */
    void setEnded(boolean ended) {
        if (this.ended != ended) {
            this.ended = ended;
            drawTitle();
        }
    }

    private void drawTitle() {
        title.setText(ended ? tr("ade.runLog.titleEnded", app) : tr("ade.runLog.title", app));
        title.setAccessibleText(title.getText());
    }

    private void say(@Nullable String text) {
        note.setText(text == null ? "" : text);
        AdeFolderPane.shown(note, text != null && !text.isEmpty());
    }

    // --- the lines ---------------------------------------------------------------------------------------------------

    /** Lines read from a piece of the file: the complete ones, then the last one if its line break is still to come. */
    record Chunk(List<AdeRunLogLines.Line> lines, String partial, boolean pending) {}

    /** {@code chunk}, after {@code partial} (the last line's start), as lines read by {@code reader}. */
    static Chunk split(AdeRunLogLines reader, String partial, String chunk) {
        String text = partial + chunk;
        List<AdeRunLogLines.Line> out = new ArrayList<>();
        int from = 0;
        int nl;
        while ((nl = text.indexOf('\n', from)) >= 0) {
            int end = nl > from && text.charAt(nl - 1) == '\r' ? nl - 1 : nl;
            out.add(reader.next(text.substring(from, end)));
            from = nl + 1;
        }
        String rest = text.substring(from);
        boolean pending = !rest.isEmpty();
        if (pending) {
            out.add(reader.peek(rest));
        }
        return new Chunk(out, rest, pending);
    }

    private void append(String text) {
        if (pendingShown) {
            AdeRunLogLines.Line last = lines.removeLast();
            chars -= last.text().length() + 1;
            pendingShown = false;
        }
        add(split(reader, partial, text));
    }

    private void add(Chunk chunk) {
        partial = chunk.partial();
        pendingShown = chunk.pending();
        for (AdeRunLogLines.Line l : chunk.lines()) {
            chars += l.text().length() + 1;
            anyTrace |= l.trace() != 0;
        }
        lines.addAll(chunk.lines());
        trim();
        showAsk();
        if (list.getSelectionModel().isEmpty() && !filtered.isEmpty()) {
            list.scrollTo(filtered.size() - 1); // the newest line, unless the user picked one to read
        }
    }

    /** Drops the oldest lines past {@link #CAP}. */
    private void trim() {
        if (chars <= CAP) {
            return;
        }
        int drop = 0;
        while (drop < lines.size() - 1 && chars > CAP) {
            chars -= lines.get(drop).text().length() + 1;
            drop++;
        }
        lines.remove(0, drop);
        anyTrace = lines.stream().anyMatch(l -> l.trace() != 0);
    }

    private void clear() {
        lines.clear();
        chars = 0;
        partial = "";
        pendingShown = false;
        anyTrace = false;
        reader.reset();
        showAsk();
    }

    private void setFilter(Filter next) {
        filter = next;
        filtered.setPredicate(l -> l.atLeast(next.least));
        if (!filtered.isEmpty() && list.getSelectionModel().isEmpty()) {
            list.scrollTo(filtered.size() - 1);
        }
    }

    // --- actions -----------------------------------------------------------------------------------------------------

    /** Opens the source the selected line names; false when it names none. */
    boolean openSelected() {
        AdeRunLogLines.Line line = list.getSelectionModel().getSelectedItem();
        StackTraceLinks.Link link = line == null ? null : line.link();
        if (link == null) {
            return false;
        }
        open(link);
        return true;
    }

    /** Finds the file {@code link} names off the FX thread, then shows it at its line; says so when it is none. */
    void open(StackTraceLinks.Link link) {
        int gen = generation;
        try {
            host.io().execute(() -> {
                Path found = AdeRunLogLines.resolve(folder, link);
                Platform.runLater(() -> {
                    if (gen != generation) {
                        return;
                    }
                    if (found == null) {
                        say(tr("ade.runLog.notFound", link.file()));
                    } else {
                        host.view(found, link.line());
                    }
                });
            });
        } catch (RejectedExecutionException e) {
            // the window is closing
        }
    }

    /** Copies the selected line; false when none is selected. */
    boolean copySelected() {
        AdeRunLogLines.Line line = list.getSelectionModel().getSelectedItem();
        return line != null && RowMenus.copy(line.text());
    }

    /** The trace Ask the Agent takes: the selected line's, else the last one in the list; 0 for none. */
    int askedTrace() {
        AdeRunLogLines.Line selected = list.getSelectionModel().getSelectedItem();
        if (selected != null && selected.trace() != 0) {
            return selected.trace();
        }
        for (int i = lines.size() - 1; i >= 0; i--) {
            if (lines.get(i).trace() != 0) {
                return lines.get(i).trace();
            }
        }
        return 0;
    }

    /**
     * Ask the Agent: the selected line's exception, else the last one, with its trace and the {@link #BEFORE} lines
     * ahead of it, drafted in the session's composer. False when the output holds no exception.
     */
    boolean askAgent() {
        int trace = askedTrace();
        if (trace == 0) {
            return false;
        }
        String excerpt = AdeRunLogLines.excerpt(lines, trace, BEFORE);
        String exception = AdeRunLogLines.exceptionLine(lines, trace);
        host.ask(AdeAskAgent.exception(app, relative(file), exception, excerpt));
        return true;
    }

    private void showAsk() {
        AdeFolderPane.shown(askButton, anyTrace);
    }

    private String relative(Path f) {
        return f.startsWith(folder) ? folder.relativize(f).toString().replace('\\', '/') : f.toString();
    }

    /** Moves the keyboard to the list. */
    void focus() {
        list.requestFocus();
    }

    /** Whether the keyboard is in the panel. */
    boolean focused() {
        return view.isFocusWithin();
    }

    /** The style class of a line of {@code level}; null for a line with none. */
    static @Nullable String styleOf(AdeRunLogLines.@Nullable Line line) {
        if (line == null || line.level() == null) {
            return null;
        }
        return switch (line.level()) {
            case FATAL, ERROR -> "ade-log-error";
            case WARN -> "ade-log-warn";
            case INFO -> "ade-log-info";
            case DEBUG, TRACE -> "ade-log-debug";
        };
    }

    private static final List<String> STYLES =
            List.of("ade-log-error", "ade-log-warn", "ade-log-info", "ade-log-debug", "ade-log-link");

    /** One line: its text (at most {@link #SHOWN} characters), coloured by its level; a frame as a link. */
    private final class Cell extends ListCell<AdeRunLogLines.Line> {
        Cell() {
            setOnMouseClicked(e -> {
                AdeRunLogLines.Line line = getItem();
                if (e.getButton() == MouseButton.PRIMARY
                        && e.getClickCount() == 2
                        && line != null
                        && line.link() != null) {
                    open(line.link());
                    e.consume();
                }
            });
        }

        @Override
        protected void updateItem(AdeRunLogLines.@Nullable Line line, boolean empty) {
            super.updateItem(line, empty);
            getStyleClass().removeAll(STYLES);
            if (empty || line == null) {
                setText(null);
                setAccessibleText(null);
                return;
            }
            String text = line.text();
            setText(text.length() > SHOWN ? text.substring(0, SHOWN) + "…" : text);
            String style = styleOf(line);
            if (style != null) {
                getStyleClass().add(style);
            }
            StackTraceLinks.Link link = line.link();
            if (link != null) {
                getStyleClass().add("ade-log-link");
                setAccessibleText(tr("ade.runLog.linkRow", getText(), link.file() + ":" + link.line()));
            } else {
                setAccessibleText(null);
            }
        }
    }

    // --- for tests ---------------------------------------------------------------------------------------------------

    /** The app's process id: the row it shows under. */
    long pid() {
        return pid;
    }

    Path file() {
        return file;
    }

    /** The app's name, as its row says it. */
    String app() {
        return app;
    }

    /** Every line kept, filtered or not. */
    List<AdeRunLogLines.Line> lines() {
        return List.copyOf(lines);
    }

    /** The lines the filter shows. */
    List<AdeRunLogLines.Line> shownLines() {
        return List.copyOf(filtered);
    }

    ListView<AdeRunLogLines.Line> list() {
        return list;
    }

    Filter filter() {
        return filter;
    }

    /** Picks filter {@code f}, as its button does. */
    void pick(Filter f) {
        for (Toggle t : filters.getToggles()) {
            if (t.getUserData() == f) {
                filters.selectToggle(t);
            }
        }
    }

    String titleText() {
        return title.getText();
    }

    String noteText() {
        return note.isVisible() ? note.getText() : "";
    }

    Button askButton() {
        return askButton;
    }

    Button openInIdeButton() {
        return openInIde;
    }

    Button closeButton() {
        return closeButton;
    }

    /** Whether the file is followed. */
    boolean following() {
        LogTailService.Handle h = follow;
        return h != null && !h.isStopped();
    }

    /** Whether the first read is under way. */
    boolean reading() {
        return reading;
    }

    /** How many times the file was rotated or truncated while followed. */
    int rotations() {
        return rotations;
    }

    long chars() {
        return chars;
    }
}
