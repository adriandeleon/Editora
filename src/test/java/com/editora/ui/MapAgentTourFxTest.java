package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.function.BooleanSupplier;

import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import com.editora.config.MapTrails;
import com.editora.ui.ProjectMapView.FlowDirection;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Editora Agent's show_on_map: an unsaved, read-only trail played on the Map. */
@Tag("fx")
class MapAgentTourFxTest {

    @TempDir
    Path temp;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @Test
    void anAgentsTourPlaysWithoutAFileAndCannotBeEdited() throws Exception {
        Path project = temp.toRealPath();
        Path a = Files.createDirectory(project.resolve("a"));
        Files.writeString(a.resolve("one.txt"), "first\nsecond\nthird\n");
        Files.writeString(a.resolve("two.txt"), "x\ny\n");
        Object[] made = new Object[3];
        FxTestSupport.runOnFx(() -> {
            ProjectMapView view = new ProjectMapView(path -> {}, path -> false, path -> false);
            Stage stage = new Stage();
            stage.setScene(new Scene(new StackPane(view), 1000, 700));
            stage.show();
            Region surface = FxTestSupport.field(view, "surface");
            FxTestSupport.call(
                    surface, "setFlowDirection", new Class<?>[] {FlowDirection.class}, FlowDirection.LEFT_TO_RIGHT);
            view.setRoot(project);
            view.trails.io = Runnable::run;
            made[0] = view;
            made[1] = stage;
            made[2] = surface;
        });
        ProjectMapView view = (ProjectMapView) made[0];
        Stage stage = (Stage) made[1];
        try {
            waitForFx(() -> (boolean) FxTestSupport.call(made[2], "contains", new Class<?>[] {Path.class}, a));
            FxTestSupport.runOnFx(() -> assertTrue(view.trails.playUnsaved(new MapTrails.Trail(
                    MapTrails.VERSION,
                    "How it flows",
                    List.of(
                            new MapTrails.Stop("a/one.txt", "", 2, 3, "Starts here", "the value is made"),
                            new MapTrails.Stop("a/two.txt", "", 0, 0, "", "then read here"))))));
            waitForFx(() -> view.cards.codeCard(a.resolve("one.txt")) != null);
            FxTestSupport.runOnFx(() -> {
                assertEquals(ProjectMapTrails.UNSAVED, view.trails.playingName());
                assertEquals(0, view.trails.stopShown());
                Button edit = FxTestSupport.field(view.trails, "editButton");
                assertTrue(edit.isDisable(), "an agent's tour is not a trail of the project to edit");
                view.trails.step(1);
                assertEquals(1, view.trails.stopShown());
            });
            assertFalse(Files.exists(MapTrails.folderFor(project)), "nothing is written into the project");
        } finally {
            FxTestSupport.runOnFx(() -> {
                view.dispose();
                stage.hide();
            });
        }
    }

    private static void waitForFx(BooleanSupplier condition) throws Exception {
        PulseChecks.untilOnFx(condition, "timed out waiting for the map", Duration.ofSeconds(15));
    }
}
