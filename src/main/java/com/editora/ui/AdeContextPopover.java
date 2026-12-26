package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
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
    private final AdeContextParts parts = new AdeContextParts();
    private @Nullable Popup popup;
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
        UiZoom.spacing(box, 8);
        UiZoom.padding(box, 12, 12, 12, 12);
        UiZoom.prefWidth(box, 320);
        box.getChildren().addAll(heading, parts);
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

    /** A row in words, as a screen reader says it and the tests read it. */
    static String text(Row r) {
        return tr("ade.context.row", r.name(), AgentCoordinator.compactCount(r.tokens()), percent(r.share()));
    }

    // --- the view --------------------------------------------------------------------------------------------------

    /** {@link AdeContextParts#set}. */
    void set(long used, long size, List<AcpJson.ContextPart> parts, long partsUsed) {
        this.parts.set(used, size, parts, partsUsed);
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
        Platform.runLater(parts::focusFirst);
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
        return parts.summaryText();
    }

    /** The rows as shown, in words ({@link #text}). */
    List<String> rowsText() {
        return parts.rowsText();
    }

    /** The note under the rows, or "" when none shows. */
    String noteText() {
        return parts.noteText();
    }

    /** The bar's segments' style tones, in order (the free space is the track, not a segment). */
    List<String> barTones() {
        return parts.barTones();
    }
}
