package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;
import javafx.stage.Window;

import com.editora.activity.ActivityText;
import com.editora.editor.ControlNames;
import com.editora.editor.PressableBox;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * A session's Activity (T6 of docs/ade-ide-tools.md, D5): the popover from the session header's ⋯ menu that lists the
 * processes the session holds (its agent CLI and MCP relay, the language servers on its folder, its browser, running
 * apps and terminals), each with its CPU and memory, a total, and <b>Release</b>, which frees what the session holds
 * while idle. In the window's mode ({@link #showAll}) it lists every session by memory, heaviest first, then the
 * processes they share, each once; a session's row shows it. The figures come from {@link AdeSessionCosts}, which samples
 * only while this shows. Escape or a click elsewhere closes it. FX thread.
 */
final class AdeActivityPopover {

    private final AdeSessionCosts costs;
    private final Supplier<Popup> popups;
    final VBox box = new VBox();
    private final Label heading = new Label();
    private final Label summary = new Label();
    private final VBox rows = new VBox();
    private final Label note = new Label();
    private final Button release = new Button(tr("ade.activity.release"));
    private final HBox actions = new HBox(release);
    private @Nullable Popup popup;
    /** The session shown, or null for the window's list. */
    private @Nullable String sessionId;

    /** What Release said, kept over the next samples until the popover closes; null before it is pressed. */
    private @Nullable String releaseSaid;

    private final Consumer<AdeSessionActivity.Result> onResult = this::show;
    /** The rows as last drawn, in words (tests and a screen reader). */
    private final List<String> rowWords = new ArrayList<>();

    AdeActivityPopover(AdeSessionCosts costs) {
        this(costs, Popup::new);
    }

    AdeActivityPopover(AdeSessionCosts costs, Supplier<Popup> popups) {
        this.costs = costs;
        this.popups = popups;
        heading.getStyleClass().add("ade-running-heading");
        heading.setAccessibleRole(AccessibleRole.TEXT);
        heading.setMnemonicParsing(false);
        for (Label l : List.of(summary, note)) {
            l.setWrapText(true);
            l.setFocusTraversable(true); // a screen reader reaches each line
            l.setAccessibleRole(AccessibleRole.TEXT);
        }
        note.getStyleClass().add("ade-placeholder");
        rows.setAccessibleRole(AccessibleRole.PARENT);
        UiZoom.spacing(rows, 2);
        release.getStyleClass().add("ade-activity-release");
        ControlNames.tip(release, tr("ade.activity.release.tip"));
        release.setOnAction(e -> release());
        actions.setAlignment(Pos.CENTER_RIGHT);
        UiZoom.spacing(box, 8);
        UiZoom.padding(box, 12, 12, 12, 12);
        UiZoom.prefWidth(box, 380);
        box.getChildren().addAll(heading, summary, rows, note, actions);
        box.getStyleClass().addAll("ade-activity-popover", "hover-card");
        box.setAccessibleRole(AccessibleRole.PARENT);
    }

    // --- opening ---------------------------------------------------------------------------------------------------

    /** Opens session {@code id}'s Activity under {@code anchor} (the header's ⋯), its right edge on the anchor's. */
    void showSession(String id, Node anchor) {
        sessionId = id;
        heading.setText(tr("ade.activity.heading", costs.host().titleOf(id)));
        AdeFolderPane.shown(actions, true);
        open(anchor, false);
    }

    /** Opens the window's list of every session by memory, near the top of {@code anchor}'s window. */
    void showAll(Node anchor) {
        sessionId = null;
        heading.setText(tr("ade.activity.all.heading"));
        AdeFolderPane.shown(actions, false);
        open(anchor, true);
    }

    private void open(Node anchor, boolean centred) {
        Bounds b = anchor.localToScreen(anchor.getBoundsInLocal());
        Window window = anchor.getScene() == null ? null : anchor.getScene().getWindow();
        if (b == null || window == null) {
            return;
        }
        box.setAccessibleText(heading.getText());
        rows.setAccessibleText(heading.getText());
        releaseSaid = null;
        AdeSessionActivity.Result known = costs.last();
        if (known == null) {
            summary.setText(tr("ade.activity.tip.measuring"));
            rows.getChildren().clear();
            rowWords.clear();
            showNote("");
        }
        Popup p = popup;
        if (p == null) {
            p = popups.get();
            p.setAutoHide(true);
            p.setHideOnEscape(true);
            p.getContent().add(box);
            p.setOnHidden(e -> costs.unwatch(this, onResult)); // nothing shows the figures: the sampler stops
            popup = p;
        }
        costs.watch(this, onResult); // shows the last result now, if any, and samples while open
        p.show(window, b.getMinX(), b.getMaxY());
        Popup shown = p;
        Runnable place = () -> place(shown, b, window, centred);
        place.run();
        Platform.runLater(place); // laid out now: its real size
        Platform.runLater(summary::requestFocus);
    }

    private void place(Popup p, Bounds anchor, Window window, boolean centred) {
        double gap = UiZoom.px(4);
        if (centred) {
            p.setX(window.getX() + Math.max(0, (window.getWidth() - p.getWidth()) / 2));
            p.setY(window.getY() + UiZoom.px(64));
        } else {
            p.setX(Math.max(0, anchor.getMaxX() - p.getWidth()));
            p.setY(anchor.getMaxY() + gap);
        }
    }

    void hide() {
        Popup p = popup;
        if (p != null) {
            p.hide();
        }
    }

    boolean isShowing() {
        Popup p = popup;
        return p != null && p.isShowing();
    }

    // --- drawing ---------------------------------------------------------------------------------------------------

    /** Draws {@code result}: the session's rows, or the window's list. */
    void show(AdeSessionActivity.Result result) {
        rowWords.clear();
        List<Node> out = new ArrayList<>();
        String id = sessionId;
        if (id != null) {
            AdeSessionActivity.Usage u = result.of(id);
            summary.setText(summaryOf(u));
            for (AdeSessionActivity.Row r : u.rows()) {
                out.add(processRow(r, 0, null));
                for (AdeSessionActivity.Row part : r.parts()) {
                    out.add(processRow(part, 1, null));
                }
            }
            String said = releaseSaid;
            showNote(said != null ? said : u.holds() ? "" : tr("ade.activity.empty"));
            String why = costs.host().whyNotRelease(id);
            release.setDisable(why != null);
            ControlNames.tip(release, why != null ? why : tr("ade.activity.release.tip"));
        } else {
            summary.setText(
                    result.sessions().isEmpty()
                            ? tr("ade.activity.all.empty")
                            : tr(
                                    "ade.activity.all.summary",
                                    result.sessions().size(),
                                    ActivityText.bytes(result.totalBytes()),
                                    ActivityText.percent(result.totalCpu())));
            for (AdeSessionActivity.Usage u : result.sessions()) {
                out.add(sessionRow(u));
            }
            if (!result.shared().isEmpty()) {
                Label sharedHeading = new Label(tr("ade.activity.all.shared"));
                sharedHeading.getStyleClass().add("ade-running-heading");
                out.add(sharedHeading);
                for (AdeSessionActivity.Row r : result.shared()) {
                    out.add(processRow(
                            r, 0, tr("ade.activity.usedBy", r.sessions().size())));
                }
            }
            showNote("");
        }
        rows.getChildren().setAll(out);
    }

    /** "Uses 640 MB and 3 % CPU, and shares 300 MB with other sessions." */
    static String summaryOf(AdeSessionActivity.Usage u) {
        return u.holds() ? AdeSessionCosts.tipWords(u) : tr("ade.activity.tip.none");
    }

    /** What a row is called: its role and its name. */
    static String nameOf(AdeSessionActivity.Row r) {
        return switch (r.role()) {
            case AGENT -> tr("ade.activity.role.agent", r.name());
            case RELAY -> tr("ade.activity.role.relay");
            case LANGUAGE_SERVER -> tr("ade.activity.role.languageServer", r.name());
            case BROWSER -> tr("ade.activity.role.browser");
            case APP -> tr("ade.activity.role.app", r.name());
            case TERMINAL -> tr("ade.activity.role.terminal", r.name());
            case OTHER -> r.name();
        };
    }

    /** A row in words, as a screen reader says it and the tests read it. */
    static String words(AdeSessionActivity.Row r, @Nullable String extra) {
        String name = nameOf(r);
        if (r.shared() && extra == null) {
            name = tr("ade.activity.sharedName", name);
        } else if (extra != null) {
            name = name + " · " + extra;
        }
        return tr("ade.activity.row", name, ActivityText.percent(r.cpu()), ActivityText.bytes(r.rssBytes()));
    }

    private Node processRow(AdeSessionActivity.Row r, int depth, @Nullable String extra) {
        Label name = new Label(nameOf(r));
        name.setMnemonicParsing(false);
        name.setMinWidth(0);
        name.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(name, Priority.ALWAYS);
        HBox row = UiZoom.spacing(new HBox(name), 8);
        if (r.shared() || extra != null) {
            Label tag = new Label(extra != null ? extra : tr("ade.activity.shared"));
            tag.getStyleClass().add("ade-activity-shared");
            tag.setMinWidth(Region.USE_PREF_SIZE);
            row.getChildren().add(tag);
        }
        row.getChildren()
                .addAll(figure(ActivityText.percent(r.cpu()), 56), figure(ActivityText.bytes(r.rssBytes()), 72));
        String said = words(r, extra);
        rowWords.add(said);
        return decorate(row, said, depth);
    }

    private Node sessionRow(AdeSessionActivity.Usage u) {
        String title = costs.host().titleOf(u.sessionId());
        Label name = new Label(title);
        name.setMnemonicParsing(false);
        name.setMinWidth(0);
        name.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(name, Priority.ALWAYS);
        // A button to the mouse, the keyboard and a screen reader: it shows the session, and the list closes.
        PressableBox row = new PressableBox(() -> {
            hide();
            costs.host().show(u.sessionId());
        });
        row.getChildren().add(name);
        UiZoom.spacing(row, 8);
        if (u.sharedBytes() >= 0) {
            Label tag = new Label(tr("ade.activity.plusShared", ActivityText.bytes(u.sharedBytes())));
            tag.getStyleClass().add("ade-activity-shared");
            tag.setMinWidth(Region.USE_PREF_SIZE);
            row.getChildren().add(tag);
        }
        row.getChildren()
                .addAll(figure(ActivityText.percent(u.ownCpu()), 56), figure(ActivityText.bytes(u.ownBytes()), 72));
        String said = tr("ade.activity.sessionRow", title, AdeSessionCosts.tipWords(u));
        rowWords.add(said);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().addAll("ade-context-row", "ade-activity-session");
        row.setAccessibleText(said);
        return row;
    }

    private static Label figure(String text, double width) {
        Label l = new Label(text);
        l.getStyleClass().add("ade-context-share");
        l.setMinWidth(Region.USE_PREF_SIZE);
        UiZoom.prefWidth(l, width);
        l.setAlignment(Pos.CENTER_RIGHT);
        return l;
    }

    private static Node decorate(HBox row, String said, int depth) {
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("ade-context-row");
        if (depth > 0) {
            row.getStyleClass().add("ade-activity-part");
            UiZoom.padding(row, 2, 0, 2, 16 * depth);
        }
        row.setFocusTraversable(true);
        row.setAccessibleRole(AccessibleRole.TEXT);
        row.setAccessibleText(said);
        return row;
    }

    private void showNote(String text) {
        note.setText(text);
        AdeFolderPane.shown(note, !text.isEmpty());
    }

    /** Release: what the session holds while idle is let go of now; the note says what happened. */
    private void release() {
        String id = sessionId;
        if (id == null) {
            return;
        }
        String why = costs.host().release(id);
        releaseSaid = why == null ? tr("ade.activity.released") : why;
        showNote(releaseSaid);
        release.setDisable(true);
    }

    // --- for tests ---------------------------------------------------------------------------------------------------

    /** The summary line as shown. */
    String summaryText() {
        return summary.getText();
    }

    /** The rows as shown, in words ({@link #words}). */
    List<String> rowsText() {
        return List.copyOf(rowWords);
    }

    /** The note under the rows, or "" when none shows. */
    String noteText() {
        return note.isVisible() ? note.getText() : "";
    }

    /** The Release button. */
    Button releaseButton() {
        return release;
    }

    /** The rows' nodes, in order. */
    List<Node> rowNodes() {
        return List.copyOf(rows.getChildren());
    }
}
