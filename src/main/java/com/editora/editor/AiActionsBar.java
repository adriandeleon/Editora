package com.editora.editor;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.MenuButton;
import javafx.scene.layout.HBox;

import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The floating bar shown above a non-empty selection offering the AI actions that apply to it: Explain and
 * Rewrite as buttons, and the rest ({@link AiMenuActions}: Fix, Simplify, Add Docs, Generate Tests…) under a More
 * menu button built when it opens, so a read-only buffer and the caret's problems are read then. Modeled
 * exactly on {@code MarkdownFormatBar}: a non-focus-traversable, free-positioned {@link HBox} of flat
 * icon buttons. Kept in the {@code editor} package (no dependency on {@code ui}) — the actual API calls
 * live in {@code ui.AiCoordinator} and reach here only via the {@link EditorBuffer} handlers it injects.
 * {@link EditorBuffer} owns the show/hide/position lifecycle.
 */
final class AiActionsBar {

    private final HBox node = new HBox();
    private final Button rewriteButton;

    AiActionsBar(EditorBuffer buffer) {
        this(buffer, false);
    }

    /**
     * An {@code embedded} bar is only its buttons, laid out in a row that goes inside another bar (the Markdown
     * format bar, so a Markdown selection gets one bar, not two); otherwise it is a floating bar of its own.
     */
    AiActionsBar(EditorBuffer buffer, boolean embedded) {
        node.setFocusTraversable(false);
        UiZoom.spacing(node, 2);
        node.setAlignment(Pos.CENTER_LEFT);
        if (!embedded) {
            node.getStyleClass().add("ai-actions-bar");
            node.setManaged(false); // free-positioned by EditorBuffer via resizeRelocate
            UiZoom.padding(node, 3);
        }

        Button explainButton = button(
                MenuIcons.explain(),
                "tooltip.ai.explainSelection",
                "ai.explainSelection",
                buffer::requestExplainSelection);
        rewriteButton = button(
                MenuIcons.rewrite(),
                "tooltip.ai.rewriteSelection",
                "ai.rewriteSelection",
                buffer::requestRewriteSelection);
        more = new MenuButton();
        more.setGraphic(MenuIcons.ai());
        more.getStyleClass().addAll("flat", "ai-actions-btn");
        more.setFocusTraversable(false);
        ControlNames.name(more, tr("tooltip.ai.moreActions"));
        more.setOnShowing(
                e -> more.getItems().setAll(AiMenuActions.items(buffer, true, AiMenuActions.caretProblem(buffer))));
        node.getChildren().addAll(explainButton, rewriteButton, more);
    }

    private final MenuButton more;

    /** The More menu button (tests open it). */
    MenuButton moreButton() {
        return more;
    }

    Node node() {
        return node;
    }

    /**
     * Whether placing {@code bar} (which may not exist yet) can change anything: it could come up — the
     * feature is on and {@code view} has a selection — or it is up and may have to move or go away. The
     * buffer asks before queueing an update, because the triggers are every scroll event and caret move.
     */
    static boolean updateNeeded(
            @Nullable AiActionsBar bar, boolean enabled, org.fxmisc.richtext.@Nullable CodeArea view) {
        return view == null
                || (enabled && view.getSelection().getLength() > 0)
                || (bar != null && bar.node.isVisible());
    }

    /** Hides the Rewrite button in a read-only buffer (Explain still applies to a selection). */
    void setEditable(boolean editable) {
        rewriteButton.setVisible(editable);
        rewriteButton.setManaged(editable);
    }

    private static Button button(Node icon, String tooltipKey, String commandId, Runnable action) {
        Button b = new Button();
        b.setGraphic(icon);
        b.getStyleClass().addAll("flat", "ai-actions-btn");
        b.setFocusTraversable(false);
        // Icon-only: one string is its tooltip and its name for a screen reader, with its command's chord.
        ControlNames.name(b, ControlNames.withChord(tr(tooltipKey), commandId));
        b.setOnAction(e -> action.run());
        return b;
    }
}
