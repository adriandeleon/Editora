package com.editora.ui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.layout.StackPane;

import com.editora.dap.StepFilter;
import com.editora.dap.TypeRenderer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Settings → Debugging's Type renderers and Step filters lists, as drawn: each row's switch, what it is for and
 * its muted detail; the switch saves at once.
 */
@Tag("fx")
class DebugSettingsListCellsFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    /** Lays {@code node} out in a scene of its own and returns its list's filled cells, top to bottom. */
    private static <T> List<ListCell<T>> cells(Node node, ListView<T> list) {
        StackPane root = new StackPane(node);
        new Scene(root, 640, 400);
        root.applyCss();
        root.layout();
        List<ListCell<T>> out = new ArrayList<>();
        for (Node n : list.lookupAll(".list-cell")) {
            @SuppressWarnings("unchecked")
            ListCell<T> cell = (ListCell<T>) n;
            if (!cell.isEmpty() && cell.getItem() != null) {
                out.add(cell);
            }
        }
        out.sort(Comparator.comparingInt(ListCell::getIndex));
        return out;
    }

    /** A row's label texts, left to right. */
    private static List<String> labels(ListCell<?> cell) {
        List<String> out = new ArrayList<>();
        for (Node n : ((Parent) cell.getGraphic()).getChildrenUnmodifiable()) {
            if (n instanceof Label l) {
                out.add(l.getText());
            }
        }
        return out;
    }

    private static CheckBox switchOf(ListCell<?> cell) {
        return (CheckBox) ((Parent) cell.getGraphic()).getChildrenUnmodifiable().getFirst();
    }

    @Test
    void aTypeRenderersRowShowsItsTypeLanguageWhatItShowsAndItsChildren() throws Exception {
        FxTestSupport.runOnFx(() -> {
            List<TypeRenderer> stored = new ArrayList<>(List.of(
                    new TypeRenderer(true, "java", "Money", "this.amount", ""),
                    new TypeRenderer(false, "", "Point", "", "x = this.x\ny = this.y"),
                    new TypeRenderer(true, "python", "Pair", "str(self)", "first = self.a")));
            List<List<TypeRenderer>> saves = new ArrayList<>();
            TypeRenderersEditor editor = new TypeRenderersEditor(new TypeRenderersEditor.Hooks(
                    () -> stored, saves::add, (owner, initial, isNew) -> Optional.empty(), () -> null));

            List<ListCell<TypeRenderer>> cells = cells(editor.node(), editor.list());
            assertEquals(3, cells.size());
            assertEquals(List.of("Money (java)", "this.amount"), labels(cells.get(0)));
            assertEquals(List.of("Point", tr("typerenderer.childCount", 2)), labels(cells.get(1)));
            assertEquals(
                    List.of("Pair (python)", "str(self) · " + tr("typerenderer.childCount", 1)), labels(cells.get(2)));
            assertTrue(switchOf(cells.get(0)).isSelected());
            assertFalse(switchOf(cells.get(1)).isSelected(), "a renderer that is off shows its switch off");

            switchOf(cells.get(1)).setSelected(true);
            assertEquals(1, saves.size(), "the switch saves at once");
            assertTrue(saves.getFirst().get(1).isEnabled());
        });
    }

    @Test
    void aStepFiltersRowShowsItsPatternAndLanguage() throws Exception {
        FxTestSupport.runOnFx(() -> {
            List<StepFilter> stored = new ArrayList<>(
                    List.of(new StepFilter(true, "java", "java.*"), new StepFilter(false, "", "*Proxy*")));
            List<List<StepFilter>> saves = new ArrayList<>();
            StepFiltersEditor editor = new StepFiltersEditor(new StepFiltersEditor.Hooks(
                    () -> stored, saves::add, (owner, initial, isNew) -> Optional.empty(), () -> null));

            List<ListCell<StepFilter>> cells = cells(editor.node(), editor.list());
            assertEquals(2, cells.size());
            assertEquals(List.of("java.*", StepFilterDialog.languageName("java")), labels(cells.get(0)));
            assertEquals(List.of("*Proxy*", tr("stepfilter.anyLanguage")), labels(cells.get(1)));
            assertFalse(switchOf(cells.get(1)).isSelected());

            switchOf(cells.get(0)).setSelected(false);
            assertEquals(1, saves.size(), "the switch saves at once");
            assertFalse(saves.getFirst().getFirst().isEnabled());
        });
    }
}
