package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import javafx.scene.Scene;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import com.editora.todo.TodoMatch;
import com.editora.todo.TodoService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * TODOs on the Project Map (Map gaps round 3, item 5): the TODO window's project scan on the rows and added up on
 * folders, the TODOs chip, the tooltip, Next and Previous TODO across the Map, and the Map asking for a scan.
 */
@Tag("fx")
class MapTodosFxTest {

    @TempDir
    Path temp;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static TodoService.FileTodos todos(Path file, int... lines) {
        return new TodoService.FileTodos(
                file,
                java.util.Arrays.stream(lines)
                        .mapToObj(line -> new TodoMatch(0, 4, line, 3, "  // TODO at " + line, "TODO", "#ffcc00"))
                        .toList());
    }

    @Test
    void theRowsTheChipTheTooltipNextTodoAndTheScanTheMapAsksFor() throws Exception {
        Path project = Files.createDirectories(temp.resolve("project")).toRealPath();
        Path a = Files.writeString(
                Files.createDirectories(project.resolve("src")).resolve("A.java"),
                "class A {\n  // TODO at 2\n  int y; // TODO at 3\n}\n");
        Path b = Files.writeString(project.resolve("src/B.java"), "// TODO at 1\nclass B {}\n");
        Files.writeString(Files.createDirectories(project.resolve("docs")).resolve("notes.md"), "# notes\n");
        List<String> said = new CopyOnWriteArrayList<>();
        AtomicInteger asked = new AtomicInteger();
        List<Optional<Set<Path>>> asks = new CopyOnWriteArrayList<>();
        Stage[] stage = new Stage[1];
        ProjectMapView view = FxTestSupport.callOnFx(() -> {
            ProjectMapView made = new ProjectMapView(path -> {}, path -> false, path -> false);
            made.setOnStatus(said::add);
            made.setOnWantTodos(changed -> {
                asks.add(Optional.ofNullable(changed));
                asked.incrementAndGet();
            });
            stage[0] = new Stage();
            stage[0].setScene(new Scene(new StackPane(made), 1200, 800));
            stage[0].show();
            made.setRoot(project);
            return made;
        });
        try {
            Region surface = FxTestSupport.callOnFx(() -> FxTestSupport.field(view, "surface"));
            waitFor(() -> (boolean)
                    FxTestSupport.call(surface, "contains", new Class<?>[] {Path.class}, project.resolve("src")));
            // A moment after its folder was set, the Map asks for the project's TODOs, once.
            waitFor(() -> asked.get() > 0);
            assertEquals(1, asked.get());
            assertEquals(Optional.empty(), asks.getFirst(), "the first ask is a whole scan");

            // MAP-2: a save asks only for the folders it touched, collected over the quiet moment.
            FxTestSupport.runOnFx(() -> {
                view.listingsChanged(List.of(project.resolve("src")));
                view.refresh(List.of(project.resolve("docs")));
            });
            waitFor(() -> asked.get() > 1);
            assertEquals(Optional.of(Set.of(project.resolve("src"), project.resolve("docs"))), asks.get(1));
            FxTestSupport.runOnFx(() -> {
                view.stepTodo(true);
                assertEquals(tr("project.map.todos.none"), said.getLast(), "nothing yet");

                view.setTodos(new TodoService.Outcome(List.of(todos(a, 3, 2), todos(b, 1)), 3, 2, false));
                assertEquals(3, view.todos().of(project.resolve("src")));
                assertEquals(2, view.todos().of(a));

                // The tooltip says how many.
                ProjectMapModel.Entry src = new ProjectMapModel.Entry(project.resolve("src"), project, 1, true);
                String tip = (String)
                        FxTestSupport.call(surface, "tooltipText", new Class<?>[] {ProjectMapModel.Entry.class}, src);
                assertTrue(tip.contains(tr("project.map.tooltip.todos", 3)), tip);

                // The TODOs chip lights the folders and files with TODOs, not the others.
                ToggleButton chip = FxTestSupport.field(view, "todosFilter");
                chip.fire();
                @SuppressWarnings("unchecked")
                Set<Path> lit = (Set<Path>) FxTestSupport.field(surface, "emphasized");
                assertTrue(lit.contains(project.resolve("src")), lit.toString());
                assertTrue(lit.contains(a), "a file in a collapsed folder still lights it");
                assertFalse(lit.contains(project.resolve("docs")));

                // A new scan while the chip is on: the map follows.
                view.setTodos(new TodoService.Outcome(List.of(todos(b, 1)), 1, 1, false));
                @SuppressWarnings("unchecked")
                Set<Path> now = (Set<Path>) FxTestSupport.field(surface, "emphasized");
                assertFalse(now.contains(a));
                chip.fire();

                // Next TODO from nowhere: the first, its card opened.
                view.setTodos(new TodoService.Outcome(List.of(todos(a, 2), todos(b, 1)), 2, 2, false));
                view.stepTodo(true);
                assertEquals(tr("project.map.todos.step", 1, 2, "// TODO at 2"), said.getLast());
            });
            waitFor(() -> view.cards.previews.keySet().stream().anyMatch(key -> key.startsWith(a)));
            FxTestSupport.runOnFx(() -> {
                view.stepTodo(false); // from the selection or the card: round to the other one
                assertTrue(said.getLast().startsWith("TODO "), said.getLast());
                // A new root counts afresh, and asks again.
                view.setRoot(project.resolve("docs"));
                assertFalse(view.todos().has(a), "outside the new root");
            });
            waitFor(() -> asked.get() > 2);
            assertEquals(Optional.empty(), asks.getLast(), "a new root: a whole scan");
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
