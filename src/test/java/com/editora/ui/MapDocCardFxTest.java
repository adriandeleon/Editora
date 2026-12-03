package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.control.MenuItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Quick Documentation kept on the Project Map as a card (Map gaps round 4, item 3). */
@Tag("fx")
class MapDocCardFxTest {

    @TempDir
    Path temp;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    /** A source that documents every name: the answer the test sets, or none. */
    private static final class Documented implements MapCardLinks.Source {
        final List<MapCardLinks.Request> asked = new CopyOnWriteArrayList<>();
        volatile MapCardLinks.Hover answer = new MapCardLinks.Hover("**go** runs it", null, "go");

        @Override
        public void find(Path root, MapCardLinks.Request request, Consumer<MapCardLinks.Answer> answer) {}

        @Override
        public void hover(Path root, MapCardLinks.Request request, Consumer<MapCardLinks.Hover> reply) {
            asked.add(request);
            reply.accept(answer);
        }
    }

    @Test
    void thePopupsKeepAndTheMenuRowKeepTheDocumentationAsACard() throws Exception {
        Path project = Files.createDirectories(temp.resolve("project")).toRealPath();
        Path app = Files.writeString(
                Files.createDirectories(project.resolve("src")).resolve("App.java"),
                "class App {\n    void go() {\n        stop();\n    }\n\n    void stop() {}\n}\n");
        Documented source = new Documented();
        Stage[] stage = new Stage[1];
        ProjectMapView view = FxTestSupport.callOnFx(() -> {
            ProjectMapView made = new ProjectMapView(path -> {}, path -> false, path -> false);
            stage[0] = new Stage();
            stage[0].setScene(new Scene(new StackPane(made), 1300, 860));
            stage[0].show();
            made.setRoot(project);
            made.setLinkSource(source);
            return made;
        });
        try {
            Region surface = FxTestSupport.callOnFx(() -> FxTestSupport.field(view, "surface"));
            waitFor(() -> (boolean)
                    FxTestSupport.call(surface, "contains", new Class<?>[] {Path.class}, project.resolve("src")));
            ProjectMapPreview card = FxTestSupport.callOnFx(() -> view.cards.openFileCard(app));
            waitFor(() -> card.editor().getLength() > 0 && card.getWidth() > 0);

            // Quick Documentation's popup has Keep as Card: the popup goes, the card opens beside the code.
            FxTestSupport.runOnFx(() -> {
                FxTestSupport.call(card, "moveCaretTo", new Class<?>[] {int.class, int.class}, 1, 10);
                view.cards.showHover(card, 1, 10);
                assertTrue(card.hoverShown());
                assertNull(view.cards.docCard());
                assertTrue(card.pressKeepForTest());
                assertFalse(card.hoverShown(), "the popup closes as the card opens");
                ProjectMapDocCard doc = view.cards.docCard();
                assertNotNull(doc);
                assertTrue(doc.isVisible());
                assertEquals(tr("project.map.doc.title", "go"), doc.title());
                assertEquals("**go** runs it", doc.markdown());
                assertEquals(app, doc.file());
                assertEquals(1, doc.line());
                assertEquals(1, source.asked.size(), "kept as shown: not asked again");
                assertTrue(view.cards.openCards().stream().anyMatch(open -> open.node() == doc));
                assertNotNull(ProjectMapView.switcherIcon(new MapCards.OpenCard(app, doc, doc.title(), false)));
            });

            // The card's menu row asks, and fills the same card; an unnamed answer is plain Documentation.
            FxTestSupport.runOnFx(() -> {
                ProjectMapDocCard doc = view.cards.docCard();
                source.answer = new MapCardLinks.Hover("stops it", null, null);
                @SuppressWarnings("unchecked")
                List<MenuItem> items = (List<MenuItem>) FxTestSupport.call(card, "linkMenuItems", new Class<?>[0]);
                MenuItem keep = ProjectMapPreview.flatten(items).stream()
                        .filter(item -> tr("project.map.doc.menu").equals(item.getText()))
                        .findFirst()
                        .orElseThrow();
                assertFalse(keep.isDisable());
                keep.fire();
                assertEquals(2, source.asked.size());
                assertSame(doc, view.cards.docCard(), "one Documentation card: kept again, filled again");
                assertEquals(tr("project.map.doc.titleUnnamed"), doc.title());
                assertEquals("stops it", doc.markdown());

                // No documentation: the card is left as it was.
                source.answer = new MapCardLinks.Hover(null, null, "nothing");
                keep.fire();
                assertEquals("stops it", doc.markdown());

                Event.fireEvent(
                        doc, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
                assertNull(view.cards.docCard(), "Escape closes it");

                source.answer = new MapCardLinks.Hover("again", null, "go");
                view.cards.keepDocumentation(card, 1, 10, null, null);
                assertNotNull(view.cards.docCard());
                view.cards.closeAll();
                assertNull(view.cards.docCard(), "closing every card closes it too");
            });
        } finally {
            FxTestSupport.runOnFx(() -> {
                view.dispose();
                stage[0].close();
            });
        }
    }

    private static void waitFor(BooleanSupplier condition) throws Exception {
        OnFx.until(condition::getAsBoolean, "the condition", Duration.ofSeconds(15));
    }
}
