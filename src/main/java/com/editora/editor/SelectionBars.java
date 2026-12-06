package com.editora.editor;

import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.layout.AnchorPane;

import com.editora.editor.markdown.MarkdownFormatBar;
import org.fxmisc.richtext.CodeArea;
import org.jspecify.annotations.Nullable;

/**
 * The floating bars over a buffer's selection: the Markdown/Typst format bar and the AI actions bar (Explain,
 * Rewrite), each shown or moved at most once per pulse as the selection, the scroll or the focus changes. They
 * never float together: where the format bar applies (a Markdown or Typst buffer) the AI actions are part of it,
 * at its end, and the AI bar of its own stays away.
 */
final class SelectionBars {

    private final EditorBuffer b;

    SelectionBars(EditorBuffer b) {
        this.b = b;
    }

    /** Floating Markdown format bar (lazily created), shown on a non-empty selection in a Markdown buffer. */
    private @Nullable MarkdownFormatBar formatBar;

    private boolean formatBarEnabled = true;
    private boolean formatBarUpdatePending;
    /** Floating AI selection-actions bar (Explain/Rewrite), lazily created; shown on any non-empty
     *  selection while AI Actions is enabled + a cached connectivity probe says the endpoint is reachable
     *  (see {@code AiCoordinator.applySupport} — never re-probed per selection). */
    private @Nullable AiActionsBar aiActionsBar;
    /** The AI actions inside the format bar, lazily created. */
    private @Nullable AiActionsBar embeddedAiActions;

    boolean aiActionsEnabled;
    private boolean aiActionsBarUpdatePending;
    private Runnable aiExplainHandler = () -> {};
    private Runnable aiRewriteHandler = () -> {};
    /** Enables/disables the floating Markdown format bar (driven from Settings). */
    void setFormatBarEnabled(boolean enabled) {
        this.formatBarEnabled = enabled;
        if (!enabled) {
            hideFormatBar();
        } else {
            scheduleFormatBar();
        }
        scheduleAiActionsBar(); // without the format bar the AI actions float on their own
    }

    void scheduleFormatBar() {
        if (formatBarUpdatePending || !MarkdownFormatBar.updateNeeded(formatBar, formatBarEnabled, b.focusedArea)) {
            return;
        }
        formatBarUpdatePending = true;
        Platform.runLater(this::updateFormatBar);
    }

    void hideFormatBar() {
        if (formatBar != null) {
            formatBar.node().setVisible(false);
        }
    }

    private void updateFormatBar() {
        formatBarUpdatePending = false;
        CodeArea a = b.focusedArea != null ? b.focusedArea : b.area;
        if (!formatBarApplies() || !MarkdownFormatBar.wanted(a)) {
            hideFormatBar();
            return;
        }
        if (formatBar == null) {
            formatBar = new MarkdownFormatBar(b);
        }
        if (aiActionsEnabled) {
            if (embeddedAiActions == null) {
                embeddedAiActions = new AiActionsBar(b, true);
            }
            embeddedAiActions.setEditable(b.isEditable());
            formatBar.setTrailing(embeddedAiActions.node());
        } else {
            formatBar.setTrailing(null);
        }
        formatBar.showFor(a, (a == b.area2 && b.root2 != null) ? b.root2 : b.root);
    }

    /** Whether this buffer's selections get the format bar, which then carries the AI actions too. */
    private boolean formatBarApplies() {
        return formatBarEnabled
                && (b.isMarkdown() || b.isTypst())
                && b.isEditable()
                && !b.hugeFile
                && b.markdownViewMode != EditorBuffer.MarkdownViewMode.PREVIEW;
    }

    /** Injects the Explain/Rewrite callbacks (wired once from the controller, like {@link EditorBuffer#setOpenUrlHandler}) —
     *  each is a no-arg action reading the current selection off {@link EditorBuffer#getFocusedArea()} itself. */
    void setAiActionHandlers(Runnable onExplainSelection, Runnable onRewriteSelection) {
        this.aiExplainHandler = onExplainSelection == null ? () -> {} : onExplainSelection;
        this.aiRewriteHandler = onRewriteSelection == null ? () -> {} : onRewriteSelection;
    }

    /** {@link AiActionsBar}'s Explain button. */
    void requestExplainSelection() {
        aiExplainHandler.run();
    }

    /** {@link AiActionsBar}'s Rewrite button. */
    void requestRewriteSelection() {
        aiRewriteHandler.run();
    }

    /** Enables/disables the floating AI selection-actions bar — the effective gate (setting + a cached
     *  connectivity probe), pushed from the controller; never toggled per-selection/keystroke. */
    void setAiActionsEnabled(boolean enabled) {
        this.aiActionsEnabled = enabled;
        if (!enabled) {
            hideAiActionsBar();
        } else {
            scheduleAiActionsBar();
        }
        scheduleFormatBar(); // it gains or loses the AI actions
    }

    void scheduleAiActionsBar() {
        if (aiActionsBarUpdatePending || !AiActionsBar.updateNeeded(aiActionsBar, aiActionsEnabled, b.focusedArea)) {
            return;
        }
        aiActionsBarUpdatePending = true;
        Platform.runLater(this::updateAiActionsBar);
    }

    void hideAiActionsBar() {
        if (aiActionsBar != null) {
            aiActionsBar.node().setVisible(false);
        }
    }

    private void updateAiActionsBar() {
        aiActionsBarUpdatePending = false;
        CodeArea a = b.focusedArea != null ? b.focusedArea : b.area;
        boolean show = aiActionsEnabled
                && !b.hugeFile
                && b.markdownViewMode != EditorBuffer.MarkdownViewMode.PREVIEW
                && a.getSelection().getLength() > 0
                && !formatBarApplies(); // the format bar carries the AI actions there
        if (!show) {
            hideAiActionsBar();
            return;
        }
        int selStart = a.getSelection().getStart();
        Bounds screen = a.getCharacterBoundsOnScreen(selStart, Math.min(a.getLength(), selStart + 1))
                .orElse(null);
        if (screen == null) {
            hideAiActionsBar();
            return;
        }
        AnchorPane targetPane = (a == b.area2 && b.root2 != null) ? b.root2 : b.root;
        Bounds local = targetPane.screenToLocal(screen);
        if (local == null) {
            hideAiActionsBar();
            return;
        }
        if (aiActionsBar == null) {
            aiActionsBar = new AiActionsBar(b);
        }
        aiActionsBar.setEditable(b.isEditable());
        Node bar = aiActionsBar.node();
        // Styled here only when it has just been put in this pane or shown again: while it stays up and follows
        // the selection or a scroll, the pulse keeps its styles and its size does not change (PERF-10).
        boolean placedNow = bar.getParent() != targetPane || !bar.isVisible();
        if (bar.getParent() != targetPane) {
            if (bar.getParent() instanceof AnchorPane ap) {
                ap.getChildren().remove(bar);
            }
            targetPane.getChildren().add(bar);
        }
        bar.setVisible(true);
        if (placedNow) {
            bar.applyCss();
        }
        double w = bar.prefWidth(-1);
        double h = bar.prefHeight(-1);
        double x = Math.max(0, Math.min(local.getMinX(), Math.max(0, targetPane.getWidth() - w)));
        double y = local.getMinY() - h - 4;
        if (y < 0) {
            y = local.getMaxY() + 4;
        }
        bar.resizeRelocate(x, y, w, h);
        bar.toFront();
    }
}
