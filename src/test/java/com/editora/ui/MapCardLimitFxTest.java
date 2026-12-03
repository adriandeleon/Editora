package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Project Map's ⋯ → Most Open Cards (Map gaps round 4, item 4). */
@Tag("fx")
class MapCardLimitFxTest {

    @TempDir
    Path temp;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @Test
    void theBoundsOfferedAndTheAnswersUnderThem() {
        assertEquals(List.of(6, 8, 12, 16, 24), MapCards.CARD_LIMITS);
        assertEquals(MapCards.MAX_OPEN_PREVIEWS, MapCards.cardLimit(8));
        assertEquals(6, MapCards.cardLimit(0), "below the least: the least");
        assertEquals(8, MapCards.cardLimit(11), "between two: the one below");
        assertEquals(24, MapCards.cardLimit(1000), "past the most: the most");
        assertEquals(MapCardLinks.MAX_CARDS, MapCards.answerCards(MapCards.MAX_OPEN_PREVIEWS), "the default is kept");
        assertEquals(4, MapCards.answerCards(6));
        assertEquals(22, MapCards.answerCards(24));
        assertEquals(1, MapCards.answerCards(2));
    }

    @Test
    void aHigherBoundKeepsMoreCardsAndALowerOneClosesTheOldestUnpinned() throws Exception {
        Path project = Files.createDirectories(temp.resolve("project")).toRealPath();
        List<Path> files = new ArrayList<>();
        for (int i = 0; i < 14; i++) {
            files.add(Files.writeString(project.resolve("f" + i + ".txt"), "file " + i + "\n"));
        }
        List<String> statuses = new ArrayList<>();
        List<Integer> stored = new ArrayList<>();
        Stage[] stage = new Stage[1];
        ProjectMapView view = FxTestSupport.callOnFx(() -> {
            ProjectMapView made = new ProjectMapView(path -> {}, path -> false, path -> false);
            stage[0] = new Stage();
            stage[0].setScene(new Scene(new StackPane(made), 1400, 900));
            stage[0].show();
            made.setRoot(project);
            made.setOnStatus(statuses::add);
            made.setOnCardLimitChanged(stored::add);
            return made;
        });
        try {
            Region surface = FxTestSupport.callOnFx(() -> FxTestSupport.field(view, "surface"));
            waitFor(() -> (boolean) FxTestSupport.call(surface, "contains", new Class<?>[] {Path.class}, files.get(0)));
            FxTestSupport.runOnFx(() -> {
                assertEquals(MapCards.MAX_OPEN_PREVIEWS, view.cardLimit());
                assertTrue(view.cardLimitItem(8).isSelected());
                assertNull(view.cardLimitItem(10), "only the bounds offered have a row");

                // Picked from ⋯ → Most Open Cards: twelve cards stay open, and the workspace is told.
                view.cardLimitItem(12).fire();
                assertEquals(12, view.cardLimit());
                assertEquals(List.of(12), stored);
                assertEquals(tr("project.map.cardLimit.status", 12), statuses.getLast());
                for (int i = 0; i < 12; i++) {
                    view.cards.openFileCard(files.get(i));
                }
                assertEquals(12, codeCards(view).size());
                ProjectMapPreview oldest = view.cards.openFileCard(files.get(0));
                assertNotNull(oldest);
                oldest.setPinned(true); // the oldest is touched again, then pinned: it never goes
                view.cards.openFileCard(files.get(12)); // a thirteenth: the least recently used one goes
                assertEquals(12, codeCards(view).size());
                assertFalse(codeCards(view).contains(files.get(1)));

                // Fewer Open Cards: down to eight, the least recently used unpinned four close, the pinned one stays.
                MapButtonCommands.Found fewer = MapButtonCommands.find(view, "projectMap.fewerCards");
                assertNotNull(fewer);
                assertNotNull(fewer.action());
                fewer.action().getAsBoolean();
                assertEquals(8, view.cardLimit());
                assertTrue(view.cardLimitItem(8).isSelected());
                assertEquals(8, codeCards(view).size());
                assertTrue(codeCards(view).contains(files.get(0)), "pinned: it stays");
                for (int i = 2; i <= 5; i++) {
                    assertFalse(codeCards(view).contains(files.get(i)), "f" + i + " was among the oldest");
                }
                assertEquals(tr("project.map.cardLimit.statusClosed", 8, 4), statuses.getLast());
                assertEquals(List.of(12, 8), stored);

                // Stepping stops at the ends and says so; restoring a bound tells nobody.
                fewer.action().getAsBoolean();
                assertEquals(6, view.cardLimit());
                fewer.action().getAsBoolean();
                assertEquals(6, view.cardLimit());
                assertEquals(tr("project.map.cardLimit.least", 6), statuses.getLast());
                view.setCardLimit(24);
                assertEquals(24, view.cardLimit());
                assertEquals(List.of(12, 8, 6), stored, "a restored bound is not stored again");
                MapButtonCommands.Found more = MapButtonCommands.find(view, "projectMap.moreCards");
                assertNotNull(more);
                assertNotNull(more.action());
                more.action().getAsBoolean();
                assertEquals(tr("project.map.cardLimit.most", 24), statuses.getLast());
            });
        } finally {
            FxTestSupport.runOnFx(() -> {
                view.dispose();
                stage[0].close();
            });
        }
    }

    /** The files whose code cards are open. */
    private static List<Path> codeCards(ProjectMapView view) {
        return view.cards.openCards().stream()
                .filter(card -> card.node() instanceof ProjectMapPreview)
                .map(MapCards.OpenCard::key)
                .toList();
    }

    private static void waitFor(BooleanSupplier condition) throws Exception {
        OnFx.until(condition::getAsBoolean, "the condition", Duration.ofSeconds(15));
    }
}
