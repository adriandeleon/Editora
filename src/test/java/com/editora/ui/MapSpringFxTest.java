package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;

import javafx.scene.Scene;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import com.editora.lsp.SpringBootBeans;
import com.editora.lsp.SpringBootBeans.Stereotype;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Project Map's Spring layer (Spring Boot plan, M6): the Map asking for its folder's bean index, the rows and
 * folders marked, the tooltip, the Spring chip (shown only with beans), and an answer for another folder dropped.
 */
@Tag("fx")
class MapSpringFxTest {

    @TempDir
    Path temp;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static SpringBootBeans.Bean bean(String name, Stereotype stereotype, Path file, String... paths) {
        return new SpringBootBeans.Bean(
                name,
                "com.shop." + Character.toUpperCase(name.charAt(0)) + name.substring(1),
                stereotype,
                file,
                2,
                0,
                List.of(),
                false,
                List.of(),
                java.util.Arrays.stream(paths)
                        .map(p -> new SpringBootBeans.Endpoint(List.of("GET"), p, "", 4))
                        .toList());
    }

    @Test
    void theMapAsksForItsFoldersBeansMarksTheRowsAndFiltersByThem() throws Exception {
        Path project = Files.createDirectories(temp.resolve("shop")).toRealPath();
        Path web = Files.createDirectories(project.resolve("src/web"));
        Path controller = Files.writeString(web.resolve("OrderController.java"), "class OrderController {}\n");
        Path service = Files.writeString(project.resolve("src/OrderService.java"), "class OrderService {}\n");
        Files.writeString(Files.createDirectories(project.resolve("docs")).resolve("notes.md"), "# notes\n");
        List<Path> asked = new CopyOnWriteArrayList<>();
        Stage[] stage = new Stage[1];
        ProjectMapView view = FxTestSupport.callOnFx(() -> {
            ProjectMapView made = new ProjectMapView(path -> {}, path -> false, path -> false);
            made.setOnWantSpring(asked::add);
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
            // A moment after its folder was set, the Map asks for that folder's beans.
            waitFor(() -> !asked.isEmpty());
            assertEquals(List.of(project), asked);
            FxTestSupport.runOnFx(() -> {
                ToggleButton chip = FxTestSupport.field(view, "springFilter");
                assertFalse(chip.isVisible(), "no chip before the project has beans");

                view.setSpring(
                        project,
                        List.of(
                                bean("orderController", Stereotype.CONTROLLER, controller, "/orders"),
                                bean("orderService", Stereotype.SERVICE, service)));
                assertTrue(chip.isVisible());
                assertEquals(2, view.spring().of(project.resolve("src")));
                assertEquals(1, view.spring().of(web));

                ProjectMapModel.Entry row = new ProjectMapModel.Entry(controller, web, 3, false);
                String tip = (String)
                        FxTestSupport.call(surface, "tooltipText", new Class<?>[] {ProjectMapModel.Entry.class}, row);
                assertTrue(
                        tip.contains(tr("project.map.tooltip.spring", "@Controller OrderController (GET /orders)")),
                        tip);
                ProjectMapModel.Entry src = new ProjectMapModel.Entry(project.resolve("src"), project, 1, true);
                String folderTip = (String)
                        FxTestSupport.call(surface, "tooltipText", new Class<?>[] {ProjectMapModel.Entry.class}, src);
                assertTrue(folderTip.contains(tr("project.map.tooltip.springBeans", 2)), folderTip);

                // The Spring chip lights the files that declare beans and the folders holding them.
                chip.fire();
                @SuppressWarnings("unchecked")
                Set<Path> lit = (Set<Path>) FxTestSupport.field(surface, "emphasized");
                assertTrue(lit.contains(project.resolve("src")), lit.toString());
                assertTrue(lit.contains(controller), "a file in a collapsed folder still lights it");
                assertFalse(lit.contains(project.resolve("docs")));

                // An answer for another folder is dropped; an empty one hides the chip and turns it off.
                view.setSpring(project.resolve("docs"), List.of());
                assertTrue(chip.isVisible());
                view.setSpring(project, List.of());
                assertFalse(chip.isVisible());
                assertFalse(chip.isSelected());
                assertFalse(view.spring().has(controller));

                view.setRoot(project.resolve("docs"));
            });
            waitFor(() -> asked.size() > 1);
            assertEquals(project.resolve("docs"), asked.getLast(), "a new folder asks again");

            // The server's index changed: the Map asks again when it shows that project (or a folder of it) only,
            // at once (the coordinator gathered the burst of updates already).
            int before = asked.size();
            FxTestSupport.runOnFx(() -> {
                view.springIndexUpdated(temp.resolve("another"));
                assertEquals(before, asked.size(), "not the Map's project");
                view.springIndexUpdated(project);
                assertEquals(before + 1, asked.size(), "its project, asked now");
            });
            assertEquals(project.resolve("docs"), asked.getLast());
        } finally {
            FxTestSupport.runOnFx(() -> {
                view.dispose();
                stage[0].close();
            });
        }
    }

    /**
     * U12 (Spring Boot review 2026-12-07): while the server running for the project has not read it yet, the chip is
     * there, dimmed, and says it is waiting, rather than missing with no sign; pressed (or its command run) it filters
     * by nothing and says why. With the chip hidden the command is refused rather than toggling a filter nobody sees.
     */
    @Test
    void theChipSaysItIsWaitingForTheServersIndex() throws Exception {
        Path project = Files.createDirectories(temp.resolve("shop")).toRealPath();
        Path service = Files.writeString(project.resolve("OrderService.java"), "class OrderService {}\n");
        List<String> said = new CopyOnWriteArrayList<>();
        Stage[] stage = new Stage[1];
        ProjectMapView view = FxTestSupport.callOnFx(() -> {
            ProjectMapView made = new ProjectMapView(path -> {}, path -> false, path -> false);
            made.setOnWantSpring(folder -> {});
            made.setOnStatus(said::add);
            stage[0] = new Stage();
            stage[0].setScene(new Scene(new StackPane(made), 1200, 800));
            stage[0].show();
            made.setRoot(project);
            return made;
        });
        try {
            FxTestSupport.runOnFx(() -> {
                ToggleButton chip = FxTestSupport.field(view, "springFilter");
                assertFalse(chip.isVisible());
                assertTrue(MapMenuCommands.runOffered(view, "projectMap.filterSpring", said::add));
                assertFalse(chip.isSelected(), "a hidden filter is not turned on");
                assertEquals(
                        List.of(tr("status.projectMap.rowUnavailable", CommandTips.title("projectMap.filterSpring"))),
                        said,
                        "the command says it is not available");
                said.clear();

                view.setSpring(project, List.of(), true);
                assertTrue(chip.isVisible(), "the chip shows it is coming");
                assertTrue(chip.getPseudoClassStates().contains(javafx.css.PseudoClass.getPseudoClass("waiting")));
                assertEquals(tr("project.map.filter.spring.waiting"), chip.getAccessibleHelp());
                assertEquals(tr("project.map.filter.spring.waiting"), com.editora.editor.ControlNames.tipText(chip));
                assertTrue(MapMenuCommands.runOffered(view, "projectMap.filterSpring", said::add));
                assertFalse(chip.isSelected(), "nothing to filter by yet");
                assertTrue(said.contains(tr("project.map.filter.spring.waiting")), said.toString());

                view.setSpring(project, List.of(bean("orderService", Stereotype.SERVICE, service)), false);
                assertTrue(chip.isVisible());
                assertFalse(chip.getPseudoClassStates().contains(javafx.css.PseudoClass.getPseudoClass("waiting")));
                assertEquals(tr("project.map.filter.spring.help"), chip.getAccessibleHelp());
                assertTrue(MapMenuCommands.runOffered(view, "projectMap.filterSpring", said::add));
                assertTrue(chip.isSelected(), "the command filters by the beans now");

                view.setSpring(project, List.of(), false); // no server: no chip
                assertFalse(chip.isVisible());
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
