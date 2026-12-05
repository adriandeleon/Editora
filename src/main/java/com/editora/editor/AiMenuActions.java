package com.editora.editor;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import javafx.scene.Node;
import javafx.scene.control.MenuItem;

import static com.editora.i18n.Messages.tr;

/**
 * The AI actions beyond Explain and Rewrite, as the floating selection bar's More menu and the context menu's AI
 * Actions submenu list them. Each runs its command through {@link EditorBuffer#requestAiCommand}, so the menus,
 * the palette and a key binding all reach the same {@code ai.*} command.
 */
final class AiMenuActions {

    /** When an action can run: on a selection, or (with {@code caretProblem}) on the problem under the caret too. */
    enum Needs {
        SELECTION,
        SELECTION_OR_PROBLEM,
        SYMBOL
    }

    /** One action: its command, icon, what it needs, and whether it edits the buffer (hidden when read-only). */
    record Action(String commandId, Supplier<Node> icon, Needs needs, boolean edits) {}

    /** In menu order: the rewrites first, then what opens something new. */
    static final List<Action> ACTIONS = List.of(
            new Action("ai.fixSelection", MenuIcons::codeAction, Needs.SELECTION_OR_PROBLEM, true),
            new Action("ai.simplifySelection", MenuIcons::textFormat, Needs.SELECTION, true),
            new Action("ai.addTypes", MenuIcons::code, Needs.SELECTION, true),
            new Action("ai.convertSelection", MenuIcons::rewrite, Needs.SELECTION, true),
            new Action("ai.addDocs", MenuIcons::comment, Needs.SELECTION, true),
            new Action("ai.generateTests", MenuIcons::check, Needs.SELECTION, false),
            new Action("ai.reviewSelection", MenuIcons::review, Needs.SELECTION, false),
            new Action("ai.explainError", MenuIcons::note, Needs.SELECTION_OR_PROBLEM, false),
            new Action("ai.suggestName", MenuIcons::rename, Needs.SYMBOL, false));

    private AiMenuActions() {}

    /**
     * The menu items for {@code b}: an editing action is left out of a read-only buffer, and an item whose need is
     * not met is greyed with its reason. {@code hasSelection} and {@code caretProblem} describe the buffer now.
     */
    static List<MenuItem> items(EditorBuffer b, boolean hasSelection, boolean caretProblem) {
        List<MenuItem> items = new ArrayList<>();
        for (Action action : ACTIONS) {
            if (action.edits() && !b.isEditable()) {
                continue;
            }
            MenuItem item = MenuChords.tag(
                    new MenuItem(
                            tr("command." + action.commandId()), action.icon().get()),
                    action.commandId());
            boolean ready = switch (action.needs()) {
                case SELECTION -> hasSelection;
                case SELECTION_OR_PROBLEM -> hasSelection || caretProblem;
                case SYMBOL -> true;
            };
            RowReasons.when(item, ready, "palette.disabled.needsSelection");
            item.setOnAction(e -> b.requestAiCommand(action.commandId()));
            items.add(item);
        }
        return items;
    }

    /** Whether a problem (other than a faded unused/deprecated hint) is reported on the caret's line of {@code b}. */
    static boolean caretProblem(EditorBuffer b) {
        int line = b.getFocusedArea().getCurrentParagraph();
        return b.lspDiagnostics().stream()
                .anyMatch(d -> !d.tagOnlyHint() && d.startLine() <= line && line <= d.endLine());
    }
}
