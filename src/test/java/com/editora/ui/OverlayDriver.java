package com.editora.ui;

import java.util.Comparator;
import java.util.List;

import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Labeled;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Text;

import static com.editora.i18n.Messages.tr;

/**
 * Answers what a window shows in its in-scene overlay: a picker, or a one-line prompt. To be called on the
 * FX thread, after the command that opened it.
 */
final class OverlayDriver {

    private OverlayDriver() {}

    static boolean showing(MainController controller) {
        return FxTestSupport.<OverlayHost>field(controller, "overlayHost").isShowing();
    }

    /** The card the overlay is showing. */
    static Node card(MainController controller) {
        return card(FxTestSupport.<OverlayHost>field(controller, "overlayHost"));
    }

    /**
     * The card {@code overlay} is showing: for a window with a card host of its own, as Settings has. It is laid
     * out first, as the pulse after the command would lay it out: a picker's rows are drawn by its list's cells,
     * which run the picker's label and detail functions only when the list is laid out. Left to the pulse, whether
     * they ran before a test picked a row was a matter of timing, and with it the coverage of every picker's row
     * text (QuickOpen's label lambdas flipped from one CI run to the next).
     */
    static Node card(OverlayHost overlay) {
        if (!overlay.isShowing()) {
            throw new IllegalStateException("nothing is showing in the overlay");
        }
        StackPane root = FxTestSupport.field(overlay, "overlayRoot");
        Node card = root.getChildren().get(1);
        layOut(card);
        return card;
    }

    /** Lays out the scene {@code node} is in (or {@code node} alone, outside a scene): CSS, then layout. */
    static void layOut(Node node) {
        Parent top = node.getScene() != null ? node.getScene().getRoot() : node instanceof Parent p ? p : null;
        if (top != null) {
            top.applyCss();
            top.layout();
        }
    }

    /** The text of the picker's rows on screen, as its cells draw them (the label, then the detail if any). */
    static List<String> rowTexts(MainController controller) {
        return rowTexts(card(controller));
    }

    /** The text of the rows {@code card}'s list draws, top to bottom. */
    static List<String> rowTexts(Node card) {
        layOut(card);
        return card.lookupAll(".list-cell").stream()
                .filter(node -> node instanceof ListCell<?> cell && !cell.isEmpty() && cell.getItem() != null)
                .map(node -> (ListCell<?>) node)
                .sorted(Comparator.comparingInt(ListCell::getIndex))
                .map(OverlayDriver::cellText)
                .toList();
    }

    private static String cellText(ListCell<?> cell) {
        StringBuilder text = new StringBuilder();
        collectText(cell.getGraphic() != null ? cell.getGraphic() : cell, text);
        if (text.isEmpty() && cell.getText() != null) {
            text.append(cell.getText());
        }
        return text.toString().strip();
    }

    private static void collectText(Node node, StringBuilder into) {
        if (node instanceof Text t) {
            into.append(t.getText());
        } else if (node instanceof Labeled l) {
            if (l.getText() != null) {
                into.append(l.getText()).append(' ');
            }
        } else if (node instanceof Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) {
                collectText(child, into);
            }
        }
    }

    /** The rows the picker on screen offers. */
    @SuppressWarnings("unchecked")
    static <T> List<T> choices(MainController controller) {
        return List.copyOf(((ListView<T>) card(controller).lookup(".list-view")).getItems());
    }

    /** The row the picker opened on. */
    @SuppressWarnings("unchecked")
    static <T> T preselected(MainController controller) {
        return ((ListView<T>) card(controller).lookup(".list-view"))
                .getSelectionModel()
                .getSelectedItem();
    }

    /** Selects {@code item} in the picker on screen and presses Enter. */
    static <T> void pick(MainController controller, T item) {
        pick(card(controller), item);
    }

    /** Selects {@code item} in the picker that is {@code card} and presses Enter. */
    @SuppressWarnings("unchecked")
    static <T> void pick(Node card, T item) {
        ListView<T> list = (ListView<T>) card.lookup(".list-view");
        if (!list.getItems().contains(item)) {
            throw new IllegalStateException(item + " is not offered: " + list.getItems());
        }
        list.getSelectionModel().select(item);
        Event.fireEvent(
                card.lookup(".text-field"),
                new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
    }

    /** The text a prompt on screen opened with. */
    static String promptText(MainController controller) {
        return ((TextField) card(controller).lookup(".text-field")).getText();
    }

    /** Types {@code text} into the prompt on screen and accepts it. */
    static void answer(MainController controller, String text) {
        Node card = card(controller);
        ((TextField) card.lookup(".text-field")).setText(text);
        Button ok = (Button) card.lookupAll(".button").stream()
                .filter(node -> node instanceof Button button && tr("dialog.ok").equals(button.getText()))
                .findFirst()
                .orElseThrow();
        ok.fire();
    }

    static void dismiss(MainController controller) {
        FxTestSupport.<OverlayHost>field(controller, "overlayHost").hide();
    }
}
