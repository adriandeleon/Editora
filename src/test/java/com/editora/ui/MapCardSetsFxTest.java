package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.MenuItem;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.stage.Stage;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * The card groups on a live pane: a colour remembered for a group none of whose cards came back is neither offered nor
 * kept (MAP-4), and the chips are not raised on every paint (MAP-6).
 */
@Tag("fx")
class MapCardSetsFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    /** A host whose cards are {@code open}, each drawn where {@code boxes} says, in {@code pane}. */
    private static MapCardSets sets(Pane pane, List<ProjectMapPreview> open, Map<ProjectMapPreview, double[]> boxes) {
        return new MapCardSets(new MapCardSets.Host() {
            @Override
            public List<ProjectMapPreview> openCards() {
                return open;
            }

            @Override
            public double[] drawnBounds(ProjectMapPreview card) {
                return boxes.get(card).clone();
            }

            @Override
            public double zoom() {
                return 1;
            }

            @Override
            public Pane canvasHost() {
                return pane;
            }

            @Override
            public void move(List<ProjectMapPreview> cards, double dx, double dy) {}

            @Override
            public List<MenuItem> groupMenu(String group) {
                return List.of();
            }

            @Override
            public void changed() {}
        });
    }

    @Test
    void aRememberedColourWhoseCardsNeverCameBackIsNeitherAGroupNorKept() throws Exception {
        FxTestSupport.runOnFx(() -> {
            Pane pane = new Pane();
            List<ProjectMapPreview> open = new ArrayList<>();
            ProjectMapPreview card = new ProjectMapPreview(ignored -> {});
            try {
                open.add(card);
                MapCardSets sets = sets(pane, open, Map.of(card, new double[] {40, 60, 300, 200}));
                sets.rememberColours(Map.of("Checkout", 2, "Gone", 4, "Waiting", 5));
                sets.join(card, "Checkout");

                assertEquals(List.of("Checkout"), sets.groups(), "Move to Group… offers groups with a card");
                assertEquals(Map.of("Checkout", 2), sets.coloursToKeep(Set.of()), "the workspace keeps no phantom");
                assertEquals(
                        Map.of("Checkout", 2, "Waiting", 5),
                        sets.coloursToKeep(Set.of("Waiting")),
                        "a group whose cards are still coming back keeps its colour");
            } finally {
                card.dispose();
            }
        });
    }

    @Test
    void aGroupsChipIsNotRaisedOnEveryPaint() throws Exception {
        FxTestSupport.runOnFx(() -> {
            Pane pane = new Pane();
            Stage stage = new Stage();
            stage.setScene(new Scene(pane, 1200, 800));
            stage.show();
            ProjectMapPreview a = new ProjectMapPreview(ignored -> {});
            ProjectMapPreview b = new ProjectMapPreview(ignored -> {});
            try {
                for (ProjectMapPreview card : List.of(a, b)) {
                    card.setVisible(true); // as a shown card is
                    card.resize(300, 200);
                }
                pane.getChildren().addAll(a, b);
                List<ProjectMapPreview> open = List.of(a, b);
                MapCardSets sets = sets(
                        pane, open, Map.of(a, new double[] {40, 100, 300, 200}, b, new double[] {500, 100, 300, 200}));
                sets.join(a, "One");
                sets.join(b, "Two");
                Canvas canvas = new Canvas(1200, 800);
                sets.draw(canvas.getGraphicsContext2D());
                assertNotNull(sets.chip("One"));
                assertNotNull(sets.chip("Two"));

                // Something over the cards (the trail's bar, a card dragged over the chip) stays over the chips.
                Region overlay = new Region();
                pane.getChildren().add(overlay);
                List<Node> before = List.copyOf(pane.getChildren());
                sets.draw(canvas.getGraphicsContext2D());
                sets.draw(canvas.getGraphicsContext2D());
                assertEquals(before, List.copyOf(pane.getChildren()), "a paint does not reorder the cards' pane");
                assertSame(overlay, pane.getChildren().getLast());

                // A card joining a group raises its chip, once.
                sets.join(b, "One");
                assertSame(sets.chip("One"), pane.getChildren().getLast());
            } finally {
                a.dispose();
                b.dispose();
                stage.close();
            }
        });
    }
}
