package com.editora.ui;

import java.util.Collection;
import java.util.List;

import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;
import javafx.stage.Stage;

import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.model.StyleSpans;
import org.fxmisc.richtext.model.StyleSpansBuilder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The hover card closes when the editor scrolls, not when the editor restyles its text. A restyle swings the virtual
 * flow's scroll estimate a line away and back (inside the update, and again in the next layout pass) with nothing on
 * screen moving, and the card closed on the first value it saw: Show Problem at Caret just after a file opened lost
 * its card to the first highlighting pass.
 */
@Tag("fx")
class HoverCardFxTest {

    private static final String FIVE_LINES = "class A {\n    int a = x;\n    int b = y;\n    int c = 1;\n}\n";

    private Stage stage;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void close() throws Exception {
        if (stage != null) {
            FxTestSupport.runOnFx(stage::close);
        }
    }

    /** {@code text} in an editor in a shown window, laid out. */
    private CodeArea showArea(String text) throws Exception {
        CodeArea area = FxTestSupport.callOnFx(() -> {
            CodeArea a = new CodeArea(text);
            a.getStyleClass().add("editor-area");
            Scene scene = new Scene(new StackPane(a), 800, 600);
            scene.getStylesheets()
                    .add(getClass().getResource("/com/editora/styles/app.css").toExternalForm());
            stage = new Stage();
            stage.setScene(scene);
            stage.show();
            return a;
        });
        layout(area);
        return area;
    }

    /** A layout pass now, as the next pulse would run it, then the turn after it. */
    private static void layout(CodeArea area) throws Exception {
        FxTestSupport.runOnFx(() -> {
            area.getScene().getRoot().applyCss();
            area.getScene().getRoot().layout();
        });
        FxTestSupport.drainFx();
    }

    private static Popup cardAtCaret(CodeArea area, int line, int column) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            area.moveTo(line, column);
            return HoverCard.show(area, new Label("The `to` element"), "The `to` element", () -> {});
        });
    }

    @Test
    void aRestyleThatMovesNothingKeepsTheCard() throws Exception {
        CodeArea area = showArea(FIVE_LINES);
        Popup card = cardAtCaret(area, 1, 12);
        double[] swing = {0, 0};
        FxTestSupport.runOnFx(() -> area.estimatedScrollYProperty().addListener((o, was, now) -> {
            swing[0] = Math.min(swing[0], now);
            swing[1] = Math.max(swing[1], now);
        }));

        FxTestSupport.runOnFx(
                () -> { // what a highlighting pass does
                    StyleSpansBuilder<Collection<String>> spans = new StyleSpansBuilder<>();
                    spans.add(List.of("keyword"), "class".length());
                    spans.add(List.of(), FIVE_LINES.length() - "class".length());
                    StyleSpans<Collection<String>> built = spans.create();
                    area.setStyleSpans(0, built);
                });
        layout(area);

        assertTrue(swing[1] - swing[0] > 1, "the estimate swung on the way (else this tests nothing)");
        assertTrue(FxTestSupport.callOnFx(card::isShowing), "the card outlives a restyle that scrolled nothing");
        FxTestSupport.runOnFx(card::hide);
    }

    /**
     * The card asked for before the pulse that sizes the editor (the Files viewer, a file just revealed at a line): the
     * view had no height yet, so its scroll was the one for an empty view, and the pulse's correction closed the card.
     */
    @Test
    void aCardShownBeforeTheEditorsFirstLayoutStaysAndIsAtTheCaret() throws Exception {
        showArea("");
        CodeArea[] late = new CodeArea[1];
        Popup card = FxTestSupport.callOnFx(() -> {
            CodeArea area = new CodeArea(FIVE_LINES);
            late[0] = area;
            area.getStyleClass().add("editor-area");
            ((StackPane) stage.getScene().getRoot()).getChildren().setAll(area);
            area.moveTo(3, 4);
            area.requestFollowCaret();
            area.layout(); // settles the scroll for the height it has now
            assertEquals(0, area.getHeight(), "no pulse has sized it (else this tests nothing)");
            Popup shown = HoverCard.show(area, new Label("int"), "int", () -> {});
            assertEquals(
                    area.getCaretBounds().orElseThrow().getMinX(), shown.getAnchorX(), 1, "the card is at the caret");
            return shown;
        });
        layout(late[0]);

        assertTrue(FxTestSupport.callOnFx(card::isShowing), "the first layout is no scroll");
        FxTestSupport.runOnFx(card::hide);
    }

    /**
     * A card asked for while the panes around the editor had yet to settle took the old view's scroll position, and
     * closed once they did, as if the view had scrolled: one in four in the ADE's Files viewer just after a reveal.
     */
    @Test
    void aViewStillToBeLaidOutKeepsTheCardAndHasItAtTheTextsPlace() throws Exception {
        CodeArea area = showArea(FIVE_LINES);
        Region above = FxTestSupport.callOnFx(() -> {
            StackPane root = (StackPane) stage.getScene().getRoot();
            Region r = new Region();
            r.setMinHeight(580); // room for about a line under it
            root.getChildren().clear();
            VBox.setVgrow(area, Priority.ALWAYS);
            root.getChildren().add(new VBox(r, area));
            return r;
        });
        layout(area);
        FxTestSupport.runOnFx(() -> area.showParagraphAtTop(2));
        layout(area);
        double[] y = {0, 0, 0};
        Popup card = FxTestSupport.callOnFx(() -> {
            y[0] = area.getEstimatedScrollY();
            above.setMinHeight(0); // all five lines fit from the next layout on
            area.moveTo(2, 3);
            Popup p = HoverCard.show(area, new Label("The `to` element"), "The `to` element", () -> {});
            y[1] = p.getY();
            return p;
        });
        layout(area);
        FxTestSupport.drainFx();
        assertTrue(y[0] > 1, "scrolled before (else this tests nothing): " + y[0]);
        assertTrue(FxTestSupport.callOnFx(card::isShowing), "nothing was scrolled");
        y[2] = FxTestSupport.callOnFx(() -> area.getCaretBounds().orElseThrow().getMaxY());
        assertTrue(Math.abs(y[1] - y[2]) < 60, "by the caret as it ends up: " + y[1] + " for " + y[2]);
        FxTestSupport.runOnFx(card::hide);
    }

    @Test
    void aScrollStillClosesTheCard() throws Exception {
        CodeArea area = showArea("line\n".repeat(400));
        Popup card = cardAtCaret(area, 2, 0);

        FxTestSupport.runOnFx(() -> area.showParagraphAtTop(100));
        layout(area);

        assertFalse(FxTestSupport.callOnFx(card::isShowing), "the card belongs to the place it was shown at");
    }
}
