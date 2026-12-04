package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.function.BooleanSupplier;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Folding in a Project Map card (Map gaps round 4, item 6). */
@Tag("fx")
class MapCardFoldsFxTest {

    /** A class 8..26 with area() 10..12, width() 14..19 (an if 15..17) and Inner 21..25 (go() 22..24). */
    static final String SHAPE = """
            package p;

            import java.util.List;
            import java.util.Map;

            /**
             * A shape.
             */
            class Shape {
                /** Its area. */
                double area() {
                    return 1;
                }

                double width() {
                    if (true) {
                        return 2;
                    }
                    return 3;
                }

                static class Inner {
                    void go() {
                        run();
                    }
                }
            }
            """;

    @TempDir
    Path temp;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @Test
    void theEditorsFoldCommandsAndTheGuttersChevronsFoldACardsText() throws Exception {
        Path project = Files.createDirectories(temp.resolve("project")).toRealPath();
        Path file = Files.writeString(project.resolve("Shape.java"), SHAPE);
        Stage[] stage = new Stage[1];
        ProjectMapView view = FxTestSupport.callOnFx(() -> {
            ProjectMapView made = new ProjectMapView(path -> {}, path -> false, path -> false);
            stage[0] = new Stage();
            stage[0].setScene(new Scene(new StackPane(made), 1300, 900));
            stage[0].show();
            made.setRoot(project);
            return made;
        });
        try {
            Region surface = FxTestSupport.callOnFx(() -> FxTestSupport.field(view, "surface"));
            waitFor(() -> (boolean) FxTestSupport.call(surface, "contains", new Class<?>[] {Path.class}, file));
            ProjectMapPreview card = FxTestSupport.callOnFx(() -> view.cards.openFileCard(file));
            waitFor(() -> card.editor().getLength() > 0 && card.getWidth() > 0);
            FxTestSupport.runOnFx(() -> {
                CodeArea editor = card.editor();
                MapCardFolds folds = card.folds();
                assertEquals("▾", chevron(editor, 10), "a fold's first line has the editor's chevron");
                assertEquals(null, chevron(editor, 11), "a line inside it has none");
                assertTrue(menuRow(card, "project.map.fold.unfoldAll").isDisable(), "nothing folded yet");

                // Fold All (the editor's command, typed in the card): the bodies fold, the class stays open.
                editor.moveTo(9, 0);
                assertTrue(card.runMarkerCommand(MapCardFolds.FOLD_ALL), "the card takes it, not the editor tab");
                assertEquals(List.of(10, 14, 21), folds.foldedHeaders());
                assertTrue(editor.isFolded(11) && editor.isFolded(19) && editor.isFolded(25));
                assertFalse(editor.isFolded(10) || editor.isFolded(26), "first lines and the class's end show");
                assertEquals(9, editor.getCurrentParagraph(), "the caret stays where it was");
                assertEquals("▸", chevron(editor, 10));
                assertFalse(menuRow(card, "project.map.fold.unfoldAll").isDisable());

                // A chevron click unfolds its block; Unfold All opens the rest.
                folds.toggleHeader(14);
                assertEquals(List.of(10, 21), folds.foldedHeaders());
                assertFalse(editor.isFolded(16));
                assertTrue(card.runMarkerCommand(MapCardFolds.UNFOLD_ALL));
                assertEquals(List.of(), folds.foldedHeaders());

                // Toggle Fold inside a block folds the innermost one around the caret; the caret goes to its first
                // line.
                editor.moveTo(16, 4);
                assertTrue(card.runMarkerCommand(MapCardFolds.TOGGLE));
                assertEquals(List.of(15), folds.foldedHeaders());
                assertEquals(15, editor.getCurrentParagraph());
                assertTrue(card.runMarkerCommand(MapCardFolds.TOGGLE));
                assertEquals(List.of(), folds.foldedHeaders());

                // The debugger stopping inside a folded body opens that fold, and only that one.
                menuRow(card, "project.map.fold.bodies").fire();
                assertEquals(List.of(10, 14, 21), folds.foldedHeaders());
                card.setExecutionLine(16, false);
                assertEquals(List.of(10, 21), folds.foldedHeaders());
                assertFalse(editor.isFolded(16));
                assertTrue(editor.getParagraph(16).getParagraphStyle().contains("exec-line"));
                card.clearExecutionLine();
                assertTrue(editor.isFolded(11), "clearing the line kept the other folds");
            });
        } finally {
            FxTestSupport.runOnFx(() -> {
                view.dispose();
                stage[0].close();
            });
        }
    }

    @Test
    void foldsWhoseFirstLinesStillStartABlockFoldAgainWhenTheTextChanges() throws Exception {
        String[] text = {SHAPE};
        FxTestSupport.runOnFx(() -> {
            CodeArea editor = new CodeArea(SHAPE);
            Stage stage = new Stage();
            stage.setScene(new Scene(new StackPane(editor), 600, 800));
            stage.show();
            try {
                int[] changed = {0};
                MapCardFolds folds = new MapCardFolds(editor, new MapCardFolds.Card() {
                    @Override
                    public String text() {
                        return text[0];
                    }

                    @Override
                    public String language() {
                        return "java";
                    }

                    @Override
                    public boolean textShown() {
                        return true;
                    }

                    @Override
                    public void foldsChanged() {
                        changed[0]++;
                    }
                });
                folds.foldBodies();
                assertEquals(List.of(10, 14, 21), folds.foldedHeaders());
                assertTrue(changed[0] > 0);
                // An edit inside a body: every fold still starts a block, so all fold again.
                text[0] = SHAPE.replace("return 1;", "return 10;");
                editor.replaceText(text[0]);
                folds.textChanged();
                assertEquals(List.of(10, 14, 21), folds.foldedHeaders());
                assertTrue(editor.isFolded(11) && editor.isFolded(15) && editor.isFolded(22));
                // Inner on one line: its line no longer starts a block, so that fold is forgotten.
                text[0] = text[0].replace(
                        "    static class Inner {\n        void go() {\n            run();\n        }\n    }\n",
                        "    static class Inner {}\n");
                editor.replaceText(text[0]);
                folds.textChanged();
                assertEquals(List.of(10, 14), folds.foldedHeaders());
                assertFalse(editor.isFolded(22), "the class's end shows");
            } finally {
                stage.close();
            }
        });
    }

    /** The chevron the card's gutter draws on {@code paragraph}, or null. */
    private static String chevron(CodeArea editor, int paragraph) {
        Node row = editor.getParagraphGraphicFactory().apply(paragraph);
        Label label = find(row);
        return label == null ? null : label.getText();
    }

    private static Label find(Node node) {
        if (node instanceof Label label && label.getStyleClass().contains("fold-chevron")) {
            return label;
        }
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                Label found = find(child);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static MenuItem menuRow(ProjectMapPreview card, String key) {
        @SuppressWarnings("unchecked")
        List<MenuItem> items = (List<MenuItem>) FxTestSupport.call(card, "menuAtCaret", new Class<?>[0]);
        MenuItem row = ProjectMapPreview.flatten(items).stream()
                .filter(item -> tr(key).equals(item.getText()))
                .findFirst()
                .orElse(null);
        assertNotNull(row, key);
        return row;
    }

    private static void waitFor(BooleanSupplier condition) throws Exception {
        OnFx.until(condition::getAsBoolean, "the condition", Duration.ofSeconds(15));
    }
}
