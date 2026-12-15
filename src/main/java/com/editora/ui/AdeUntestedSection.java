package com.editora.ui;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The Run pane's <b>Untested changes</b> (T2 of docs/ade-ide-tools.md), between the run configurations and the test
 * run: the lines the session's change added that the folder's coverage report has no hits for, grouped by file, with
 * how old the report is ({@link AdeUntestedChanges}). A file the report is older than is marked stale, not hidden. Each
 * line is a button that shows its hunk in the Diff pane; <b>Ask the Agent</b> drafts "add tests for these lines" in
 * the composer. With no report in the folder it says where one would come from (D2: reports are read, never made).
 * With no change that adds a line, the section hides. It draws what the panes' {@link AdeUntestedWatch} read, and
 * listens only while the pane shows. FX thread.
 */
final class AdeUntestedSection {

    /** The most line buttons drawn; more are counted in one line under them. */
    static final int MAX_LINES = 60;

    final VBox view;
    private final Label heading = new Label();
    private final Button ask = new Button();
    private final Label summary = new Label();
    private final VBox rows = new VBox();
    private final Label more = new Label();

    private @Nullable AdeUntestedWatch watch;
    private @Nullable Runnable unlisten;
    private AdeUntestedChanges.@Nullable Result shown;

    /** Where a line shows: the Diff pane at its hunk. */
    private BiConsumer<Path, Integer> review = (file, line) -> {};

    /** Where Ask the Agent drafts its prompt. */
    private Consumer<String> draft = AdeAskAgent.NOWHERE;

    /** The time now, in epoch seconds: how old the report is (tests set their own). */
    private LongSupplier now = () -> Instant.now().getEpochSecond();

    AdeUntestedSection() {
        heading.setText(tr("ade.untested.heading"));
        heading.getStyleClass().add("ade-running-heading");
        heading.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(heading, Priority.ALWAYS);
        ask.setText(tr("ade.ask.button"));
        ask.getStyleClass().addAll("flat", "small");
        ask.setMinWidth(Region.USE_PREF_SIZE);
        ControlNames.tip(ask, tr("ade.untested.askTip"));
        ask.setOnAction(e -> askAgent());
        HBox head = UiZoom.spacing(new HBox(heading, ask), 8);
        head.setAlignment(Pos.CENTER_LEFT);
        summary.getStyleClass().add("ade-placeholder");
        summary.setWrapText(true);
        summary.setFocusTraversable(true); // reachable, so a screen reader reads it
        summary.setAccessibleRole(AccessibleRole.TEXT);
        rows.getStyleClass().add("ade-running-rows");
        rows.setAccessibleRole(AccessibleRole.PARENT);
        rows.setAccessibleText(tr("ade.untested.list"));
        more.getStyleClass().add("ade-placeholder");
        view = UiZoom.spacing(new VBox(head, summary, rows, more), 4);
        view.getStyleClass().add("ade-untested");
        draw(null);
    }

    /** Sets where a line shows (the Diff pane at its hunk) and where Ask the Agent drafts. */
    void setActions(BiConsumer<Path, Integer> review, Consumer<String> draft) {
        this.review = review;
        this.draft = draft;
    }

    /** Sets the watch it draws from; null draws nothing. Before {@link #start}. */
    void setWatch(@Nullable AdeUntestedWatch watch) {
        stop();
        this.watch = watch;
    }

    /** Sets the clock that ages the report (tests). */
    void setClock(LongSupplier epochSeconds) {
        this.now = epochSeconds;
    }

    /** Listens to the watch: the pane shows. */
    void start() {
        AdeUntestedWatch w = watch;
        if (w != null && unlisten == null) {
            unlisten = w.listen(this::draw);
        }
    }

    /** Stops listening: the pane hides, or follows no folder. */
    void stop() {
        Runnable stop = unlisten;
        unlisten = null;
        if (stop != null) {
            stop.run();
        }
        draw(null);
    }

    /** Draws {@code result}; null or a change that adds no line hides the section. */
    void draw(AdeUntestedChanges.@Nullable Result result) {
        if (result != null && result.equals(shown)) {
            return;
        }
        shown = result;
        rows.getChildren().clear();
        AdeFolderPane.shown(more, false);
        if (result == null || !result.changed()) {
            AdeFolderPane.shown(view, false);
            AdeFolderPane.shown(ask, false);
            summary.setText("");
            return;
        }
        AdeFolderPane.shown(view, true);
        AdeFolderPane.shown(ask, result.untested() > 0);
        summary.setText(summaryText(result, now.getAsLong()));
        summary.setAccessibleText(summary.getText());
        int drawn = 0;
        int left = 0;
        for (AdeUntestedChanges.FileLines f : result.files()) {
            rows.getChildren().add(fileRow(f, result.folder()));
            for (AdeUntestedChanges.Miss m : f.misses()) {
                if (drawn >= MAX_LINES) {
                    left++;
                    continue;
                }
                rows.getChildren().add(lineRow(f.file(), m));
                drawn++;
            }
        }
        if (left > 0) {
            more.setText(tr("ade.untested.more", left));
            AdeFolderPane.shown(more, true);
        }
    }

    /** The summary line: the count and the report's age, else that every line ran, else where a report comes from. */
    static String summaryText(AdeUntestedChanges.Result result, long nowSeconds) {
        AdeUntestedChanges.Hint hint = result.hint();
        if (!result.hasReport()) {
            return hint == null ? tr("ade.untested.noReport") : AdeUntestedChanges.hintText(hint);
        }
        Instant written = result.written();
        String age = written == null ? "" : AgentCoordinator.relativeTimeLabel(written.getEpochSecond(), nowSeconds);
        int n = result.untested();
        if (n == 0) {
            return tr("ade.untested.allRan", age);
        }
        return tr("ade.untested.summary", n, result.untestedFiles(), age);
    }

    private HBox fileRow(AdeUntestedChanges.FileLines f, Path folder) {
        Label name = new Label(AdeUntestedChanges.where(f.file(), folder));
        name.getStyleClass().add("ade-untested-file");
        name.setMinWidth(0);
        String note = !f.inReport() ? tr("ade.untested.notInReport") : AdeUntestedChanges.ranges(f.lines());
        if (f.stale()) {
            note = tr("ade.untested.withStale", note, tr("ade.untested.stale"));
        }
        Label detail = new Label(note);
        detail.getStyleClass().add("ade-placeholder");
        detail.setMinWidth(0);
        HBox row = UiZoom.spacing(new HBox(name, detail), 6);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("ade-running-row");
        row.setAccessibleRole(AccessibleRole.TEXT);
        row.setAccessibleText(tr("ade.running.row", name.getText(), note));
        return row;
    }

    private Button lineRow(Path file, AdeUntestedChanges.Miss m) {
        Button b = new Button(m.line() + "  " + m.text());
        b.getStyleClass().addAll("flat", "small", "ade-untested-line");
        b.setMaxWidth(Double.MAX_VALUE);
        b.setAlignment(Pos.CENTER_LEFT);
        b.setAccessibleText(tr("ade.untested.lineSaid", m.line(), m.text()));
        b.setOnAction(e -> review.accept(file, m.line()));
        b.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                b.fire();
                e.consume();
            }
        });
        return b;
    }

    /** Ask the Agent: "add tests for these lines", naming them, drafted in the composer. False with none. */
    boolean askAgent() {
        AdeUntestedChanges.Result r = shown;
        if (r == null || r.untested() == 0) {
            return false;
        }
        draft.accept(AdeUntestedChanges.prompt(r));
        return true;
    }

    /** Whether the keyboard is in the section (the pane's Ask the Agent asks here first). */
    boolean focused() {
        javafx.scene.Node owner =
                view.getScene() == null ? null : view.getScene().getFocusOwner();
        for (javafx.scene.Node n = owner; n != null; n = n.getParent()) {
            if (n == view) {
                return true;
            }
        }
        return false;
    }

    // --- for tests ---------------------------------------------------------------------------------------------------

    /** Whether the section shows. */
    boolean showing() {
        return view.isVisible();
    }

    /** The summary line. */
    String summary() {
        return summary.getText();
    }

    /** The rows' texts, a file row as "name | detail", a line as its button's text. */
    List<String> rowsText() {
        List<String> out = new ArrayList<>();
        for (javafx.scene.Node n : rows.getChildren()) {
            if (n instanceof HBox box
                    && box.getChildren().size() == 2
                    && box.getChildren().get(0) instanceof Label a
                    && box.getChildren().get(1) instanceof Label b) {
                out.add(a.getText() + " | " + b.getText());
            } else if (n instanceof Button b) {
                out.add(b.getText());
            }
        }
        return out;
    }

    /** The line buttons. */
    List<Button> lineButtons() {
        List<Button> out = new ArrayList<>();
        for (javafx.scene.Node n : rows.getChildren()) {
            if (n instanceof Button b) {
                out.add(b);
            }
        }
        return out;
    }

    /** Ask the Agent's button, while it shows. */
    @Nullable
    Button askButton() {
        return ask.isVisible() ? ask : null;
    }

    /** The "and N more" line, or "" when it does not show. */
    String moreText() {
        return more.isVisible() ? more.getText() : "";
    }
}
