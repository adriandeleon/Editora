package com.editora.ui;

import java.nio.file.Path;
import java.util.List;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * AGENTUI-2: the turn summary in a docked panel (320 px) shows every button and the counts whole, the buttons on a
 * row of their own; in a wide panel they stay beside the counts.
 */
@Tag("fx")
class AgentTurnSummaryLayoutFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static AgentTurnSummary laidOut(double width) throws Exception {
        AgentTurnSummary[] out = new AgentTurnSummary[1];
        FxTestSupport.runOnFx(() -> {
            AgentTurnSummary s = new AgentTurnSummary(1, () -> {}, () -> {}, () -> {}, l -> {}).withSaveAll(() -> {});
            s.setFiles(List.of(new AgentTurnSummary.FileChange(Path.of("/p/src/Pricing.java"), false, 12, 3)));
            StackPane root = new StackPane(s);
            Scene scene = new Scene(root, width, 300);
            root.applyCss();
            root.layout();
            root.layout(); // the buttons moved to their own row: laid out again
            out[0] = s;
        });
        return out[0];
    }

    @Test
    void inADockEveryButtonAndTheCountsShowWhole() throws Exception {
        AgentTurnSummary s = laidOut(320);
        FxTestSupport.runOnFx(() -> {
            for (Node n : s.lookupAll(".label")) {
                if (n instanceof Label l && l.isVisible() && !(l.getParent() instanceof Button)) {
                    assertFalse(l.getWidth() + 0.5 < l.prefWidth(-1), "not ellipsized: " + l.getText());
                }
            }
            int buttons = 0;
            for (Node n : s.lookupAll(".button")) {
                Button b = (Button) n;
                buttons++;
                assertFalse(b.getWidth() + 0.5 < b.prefWidth(-1), "not ellipsized: " + b.getText());
                double right = b.localToScene(b.getBoundsInLocal()).getMaxX();
                assertTrue(right <= 320.5, b.getText() + " inside the panel, ends at " + right);
            }
            org.junit.jupiter.api.Assertions.assertEquals(4, buttons, "Keep All, Save All, Review, Undo");
        });
    }

    @Test
    void inAWidePanelTheButtonsStayBesideTheCounts() throws Exception {
        AgentTurnSummary s = laidOut(900);
        FxTestSupport.runOnFx(() -> {
            Label counts = (Label) s.lookup(".agent-turn-summary-title");
            double countsY = counts.localToScene(counts.getBoundsInLocal()).getCenterY();
            for (Node n : s.lookupAll(".button")) {
                double y = n.localToScene(n.getBoundsInLocal()).getCenterY();
                assertTrue(
                        Math.abs(y - countsY) < 4,
                        ((Button) n).getText() + " on the counts' row: " + y + " vs " + countsY + " in "
                                + n.getParent().getParent());
            }
        });
    }
}
