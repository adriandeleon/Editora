package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.stage.Popup;
import javafx.stage.Window;

import com.editora.agent.AcpJson;
import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The composer's context popover (docs/ade-sessions.md, "Context and usage"): how full the shown chat's context window
 * is and what fills it, as Claude Code's {@code /context} lists it: the system prompt, the tools, memory files,
 * skills, the messages, the buffer kept for compaction and the free space. A stacked bar draws the parts across the
 * window; under it each part's row says its tokens and its share. Opened by a click on the composer's context ring or
 * by {@code ade.contextUsage}. An agent that reports only the totals (any ACP agent but the Claude Code CLI) gets the
 * totals and a line that says so. Escape or a click elsewhere closes it. FX thread.
 */
final class AdeContextPopover {

    /** One part as a row shows it: its words, its tokens, its share of the window (0–1) and its colour's class. */
    record Row(String id, String name, long tokens, double share, String tone) {}

    /** The share under which a row says "&lt;1%" rather than 0 %. */
    static final double SMALL_SHARE = 0.01;

    private final Supplier<Popup> popups;
    final VBox box = new VBox();
    private final Label heading = new Label(tr("ade.context.heading"));
    private final Label summary = new Label();
    private final HBox bar = new HBox();
    private final VBox rows = new VBox();
    private final Label note = new Label();
    private @Nullable Popup popup;
    private List<Row> shownRows = List.of();
    /** When it last closed ({@link System#nanoTime}), to tell a click on the ring that closed it by auto-hide. */
    private long hiddenAt = Long.MIN_VALUE;

    /** How soon after it closed a click on the ring is the press that closed it, not one to open it again. */
    static final long REOPEN_GUARD_NANOS = 300_000_000L;

    AdeContextPopover() {
        this(Popup::new);
    }

    AdeContextPopover(Supplier<Popup> popups) {
        this.popups = popups;
        heading.getStyleClass().add("ade-running-heading");
        heading.setAccessibleRole(AccessibleRole.TEXT);
        for (Label l : List.of(summary, note)) {
            l.setWrapText(true);
            l.setFocusTraversable(true); // a screen reader reaches each line
            l.setAccessibleRole(AccessibleRole.TEXT);
        }
        note.getStyleClass().add("ade-placeholder");
        bar.getStyleClass().add("ade-context-bar");
        bar.setMinHeight(Region.USE_PREF_SIZE);
        UiZoom.prefHeight(bar, 8);
        bar.setFillHeight(true);
        bar.setMinWidth(0);
        bar.setPrefWidth(0); // the column's width, not its segments' (which follow that width)
        bar.setMaxWidth(Double.MAX_VALUE);
        Rectangle round = new Rectangle(); // the segments take the bar's rounded ends
        round.widthProperty().bind(bar.widthProperty());
        round.heightProperty().bind(bar.heightProperty());
        round.arcWidthProperty().bind(bar.heightProperty());
        round.arcHeightProperty().bind(bar.heightProperty());
        bar.setClip(round);
        rows.setAccessibleRole(AccessibleRole.PARENT);
        rows.setAccessibleText(tr("ade.context.heading"));
        UiZoom.spacing(rows, 2);
        UiZoom.spacing(box, 8);
        UiZoom.padding(box, 12, 12, 12, 12);
        UiZoom.prefWidth(box, 320);
        box.getChildren().addAll(heading, summary, bar, rows, note);
        box.getStyleClass().addAll("ade-context-popover", "hover-card");
        box.setAccessibleRole(AccessibleRole.PARENT);
        box.setAccessibleText(tr("ade.context.heading"));
    }

    // --- the figures (pure) ----------------------------------------------------------------------------------------

    /**
     * The rows for a window of {@code size} tokens made of {@code parts}, in the agent's order: a deferred part takes
     * no room and is left out. Pure.
     */
    static List<Row> rows(long size, List<AcpJson.ContextPart> parts) {
        List<Row> out = new ArrayList<>();
        if (size <= 0) {
            return out;
        }
        for (AcpJson.ContextPart p : parts) {
            if (AcpJson.ContextPart.DEFERRED.equals(p.kind()) || p.tokens() <= 0) {
                continue;
            }
            out.add(new Row(p.id(), name(p), p.tokens(), Math.min(1, (double) p.tokens() / size), tone(p)));
        }
        return out;
    }

    /** A part's words: the catalog's for a part Claude Code names, else the agent's own. Pure. */
    static String name(AcpJson.ContextPart p) {
        return switch (p.id()) {
            case "system_prompt",
                    "system_tools",
                    "mcp_tools",
                    "custom_agents",
                    "memory_files",
                    "skills",
                    "messages",
                    "autocompact_buffer",
                    "free_space" -> tr("ade.context.part." + p.id());
            default -> p.name().isBlank() ? p.id() : p.name();
        };
    }

    /**
     * A part's colour class: the agent's setup (system prompt and tools) grey, what the user brought (MCP tools,
     * agents, memory, skills) violet, the conversation the accent, the buffer a stronger track, free space the track.
     * The words always say which part it is (ACC-05). Pure.
     */
    static String tone(AcpJson.ContextPart p) {
        if (AcpJson.ContextPart.FREE.equals(p.kind())) {
            return "ade-context-free";
        }
        if (AcpJson.ContextPart.BUFFER.equals(p.kind())) {
            return "ade-context-buffer";
        }
        return switch (p.id()) {
            case "system_prompt", "system_tools" -> "ade-context-system";
            case "messages" -> "ade-context-messages";
            default -> "ade-context-added";
        };
    }

    /** A share as a row says it: "&lt;1%" under {@link #SMALL_SHARE}, else whole percent. Pure. */
    static String percent(double share) {
        return share > 0 && share < SMALL_SHARE
                ? tr("ade.context.share.small")
                : tr("ade.context.percent", Math.round(100 * share));
    }

    // --- the view --------------------------------------------------------------------------------------------------

    /**
     * Fills the popover: {@code used} of {@code size} tokens in use, made of {@code parts}, which add up to
     * {@code partsUsed} (they were reported at the end of a turn; the totals move during the next one). No size: the
     * agent has not said, and the popover says so.
     */
    void set(long used, long size, List<AcpJson.ContextPart> parts, long partsUsed) {
        if (size <= 0) {
            summary.setText(tr("ade.context.none"));
            shownRows = List.of();
            bar.getChildren().clear();
            rows.getChildren().clear();
            showBar(false);
            showNote("");
            return;
        }
        double fill = Math.min(1, (double) used / size);
        String line = tr(
                "agent.contextMeter",
                AgentCoordinator.compactCount(used),
                AgentCoordinator.compactCount(size),
                Math.round(100 * fill));
        summary.setText(fill >= AdeComposer.CONTEXT_WARN ? line + " " + tr("ade.context.warn") : line);
        shownRows = rows(size, parts);
        if (shownRows.isEmpty()) {
            drawBar(List.of(new Row("used", "", used, fill, "ade-context-messages")));
            rows.getChildren().clear();
            showNote(tr("ade.context.noParts"));
            return;
        }
        drawBar(shownRows);
        List<Node> out = new ArrayList<>();
        for (Row r : shownRows) {
            out.add(row(r));
        }
        rows.getChildren().setAll(out);
        boolean moved = Math.abs(used - partsUsed) > size / 100;
        showNote(moved ? tr("ade.context.stale") : "");
    }

    private void drawBar(List<Row> parts) {
        List<Node> out = new ArrayList<>();
        double total = 0;
        for (Row r : parts) {
            if (r.tone().equals("ade-context-free")) {
                continue; // the bar's own track is the free space
            }
            Region seg = new Region();
            seg.getStyleClass().addAll("ade-context-segment", r.tone());
            // A share of the bar's width: a bound width follows the popover's zoom and size without a layout pass.
            seg.prefWidthProperty().bind(bar.widthProperty().multiply(r.share()));
            seg.setMinWidth(0);
            seg.setMaxHeight(Double.MAX_VALUE);
            out.add(seg);
            total += r.share();
            if (total >= 1) {
                break;
            }
        }
        bar.getChildren().setAll(out);
        showBar(true);
    }

    private Node row(Row r) {
        Region swatch = new Region();
        swatch.getStyleClass().addAll("ade-context-swatch", r.tone());
        UiZoom.prefWidth(swatch, 8);
        UiZoom.prefHeight(swatch, 8);
        swatch.setMinSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        swatch.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        Label name = new Label(r.name());
        name.setMinWidth(0);
        HBox.setHgrow(name, Priority.ALWAYS);
        name.setMaxWidth(Double.MAX_VALUE);
        Label tokens = new Label(AgentCoordinator.compactCount(r.tokens()));
        tokens.getStyleClass().add("ade-placeholder");
        tokens.setMinWidth(Region.USE_PREF_SIZE);
        Label share = new Label(percent(r.share()));
        share.getStyleClass().add("ade-context-share");
        share.setMinWidth(Region.USE_PREF_SIZE);
        UiZoom.prefWidth(share, 40);
        share.setAlignment(Pos.CENTER_RIGHT);
        HBox row = UiZoom.spacing(new HBox(swatch, name, tokens, share), 8);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("ade-context-row");
        row.setFocusTraversable(true);
        row.setAccessibleRole(AccessibleRole.TEXT);
        row.setAccessibleText(text(r));
        return row;
    }

    /** A row in words, as a screen reader says it and the tests read it. */
    static String text(Row r) {
        return tr("ade.context.row", r.name(), AgentCoordinator.compactCount(r.tokens()), percent(r.share()));
    }

    private void showBar(boolean on) {
        AdeFolderPane.shown(bar, on);
    }

    private void showNote(String text) {
        note.setText(text);
        AdeFolderPane.shown(note, !text.isEmpty());
    }

    /**
     * Shows the popover over {@code anchor} (the composer's ring), its right edge on the ring's, and puts the focus
     * on its first line so the keyboard and a screen reader are in it. Nothing when the anchor is not on screen.
     */
    void show(Node anchor) {
        Bounds b = anchor.localToScreen(anchor.getBoundsInLocal());
        Window window = anchor.getScene() == null ? null : anchor.getScene().getWindow();
        if (b == null || window == null) {
            return;
        }
        Popup p = popup;
        if (p == null) {
            p = popups.get();
            p.setAutoHide(true);
            p.setHideOnEscape(true);
            p.getContent().add(box);
            p.setOnHidden(e -> hiddenAt = System.nanoTime());
            popup = p;
        }
        p.show(window, b.getMinX(), b.getMinY());
        place(p, b);
        Popup shown = p;
        Platform.runLater(() -> place(shown, b)); // laid out now: its real size
        Platform.runLater(summary::requestFocus);
    }

    /** Puts the popover above {@code ring}'s bounds, right-aligned with it, inside the screen's left edge. */
    private void place(Popup p, Bounds ring) {
        double gap = UiZoom.px(6);
        p.setX(Math.max(0, ring.getMaxX() - p.getWidth()));
        p.setY(Math.max(0, ring.getMinY() - p.getHeight() - gap));
    }

    void hide() {
        Popup p = popup;
        if (p != null) {
            p.hide();
        }
    }

    /**
     * Whether it closed a moment ago: a press on the ring while it is open closes it by auto-hide before the ring's
     * click, which must not open it again.
     */
    boolean justClosed() {
        return hiddenAt != Long.MIN_VALUE && System.nanoTime() - hiddenAt < REOPEN_GUARD_NANOS;
    }

    boolean isShowing() {
        Popup p = popup;
        return p != null && p.isShowing();
    }

    // --- for tests ---------------------------------------------------------------------------------------------------

    /** The summary line as shown. */
    String summaryText() {
        return summary.getText();
    }

    /** The rows as shown, in words ({@link #text}). */
    List<String> rowsText() {
        return shownRows.stream().map(AdeContextPopover::text).toList();
    }

    /** The note under the rows, or "" when none shows. */
    String noteText() {
        return note.isVisible() ? note.getText() : "";
    }

    /** The bar's segments' style tones, in order (the free space is the track, not a segment). */
    List<String> barTones() {
        return bar.getChildren().stream().map(n -> n.getStyleClass().get(1)).toList();
    }
}
