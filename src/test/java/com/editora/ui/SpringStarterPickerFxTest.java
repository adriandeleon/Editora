package com.editora.ui;

import java.util.List;

import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import com.editora.build.SpringInitializr;
import com.editora.command.KeymapManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * New Spring Boot Project's starters by keyboard, in a window: Down from the search goes to the first starter, Up from
 * it back to the search, a category's header is stepped over, Space or Enter picks, a chord is left to the form, and
 * removing a chip keeps the keyboard on the chips, then the search.
 */
@Tag("fx")
class SpringStarterPickerFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private Stage stage;
    private SpringStarterPicker picker;

    @BeforeEach
    void show() throws Exception {
        List<SpringInitializr.Starter> starters = List.of(
                new SpringInitializr.Starter("web", "Spring Web", "Build web apps", "Web", ""),
                new SpringInitializr.Starter("webflux", "Spring Reactive Web", "Reactive web apps", "Web", ""),
                new SpringInitializr.Starter("jpa", "Spring Data JPA", "Persist data", "SQL", ""));
        FxTestSupport.runOnFx(() -> {
            picker = new SpringStarterPicker(new KeymapManager(), starters);
            picker.bootChanged("4.0.0", "4.0.0");
            stage = new Stage();
            stage.setScene(new Scene(new VBox(picker.view()), 500, 400));
            stage.show();
            picker.search.requestFocus();
        });
    }

    @AfterEach
    void close() throws Exception {
        FxTestSupport.runOnFx(() -> stage.close());
    }

    private static KeyEvent key(KeyCode code, boolean shortcut) {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, shortcut, false, shortcut);
    }

    private void press(Node on, KeyCode code) throws Exception {
        FxTestSupport.runOnFx(() -> Event.fireEvent(on, key(code, false)));
    }

    private Node focused() throws Exception {
        return FxTestSupport.callOnFx(() -> stage.getScene().getFocusOwner());
    }

    @Test
    void downAndUpMoveBetweenTheSearchAndTheListOverTheHeaders() throws Exception {
        press(picker.search, KeyCode.DOWN);
        assertEquals(picker.list, focused());
        SpringStarterPicker.Row row =
                FxTestSupport.callOnFx(() -> picker.list.getSelectionModel().getSelectedItem());
        assertFalse(row.header(), "a starter, not the Web header");

        // A header picked (a click, a Home key) gives way to the starter next to it.
        FxTestSupport.runOnFx(() -> picker.list.getSelectionModel().select(0));
        FxTestSupport.runOnFx(() -> {}); // the step over it runs a turn later
        assertFalse(FxTestSupport.callOnFx(
                () -> picker.list.getSelectionModel().getSelectedItem().header()));
        int sql = FxTestSupport.callOnFx(() -> {
            for (int i = 0; i < picker.list.getItems().size(); i++) {
                if (picker.list.getItems().get(i).header()
                        && picker.list.getItems().get(i).group().equals("SQL")) {
                    return i;
                }
            }
            return -1;
        });
        FxTestSupport.runOnFx(() -> picker.list.getSelectionModel().select(sql + 1));
        FxTestSupport.runOnFx(() -> picker.list.getSelectionModel().select(sql)); // moving up onto it
        FxTestSupport.runOnFx(() -> {});
        assertEquals(
                "webflux",
                FxTestSupport.callOnFx(() -> picker.list
                        .getSelectionModel()
                        .getSelectedItem()
                        .starter()
                        .id()),
                "stepped up over the header");

        FxTestSupport.runOnFx(() -> picker.list.getSelectionModel().select(1));
        press(picker.list, KeyCode.SPACE);
        press(picker.list, KeyCode.ENTER);
        assertTrue(FxTestSupport.callOnFx(() -> picker.chosen.isEmpty()), "picked, then unpicked");
        press(picker.list, KeyCode.UP);
        assertEquals(picker.search, focused(), "Up from the first starter");
    }

    @Test
    void theBestMatchLeadsWithItsCategorySoEnterTakesIt() throws Exception {
        // start.spring.io's order: Security before SQL. "h2" is inside OAuth2, but H2 Database is named for it.
        List<String> rows = FxTestSupport.callOnFx(() -> {
            SpringStarterPicker p = new SpringStarterPicker(
                    new KeymapManager(),
                    List.of(
                            new SpringInitializr.Starter("oauth2-client", "OAuth2 Client", "OAuth2", "Security", ""),
                            new SpringInitializr.Starter("okta", "Okta", "Okta OAuth2", "Security", ""),
                            new SpringInitializr.Starter("h2", "H2 Database", "In-memory", "SQL", ""),
                            new SpringInitializr.Starter("jpa", "Spring Data JPA", "Persist data", "SQL", "")));
            p.bootChanged("4.0.0", "4.0.0");
            p.search.setText("h2");
            p.filter();
            List<String> out = new java.util.ArrayList<>();
            for (SpringStarterPicker.Row r : p.list.getItems()) {
                out.add(r.header() ? "[" + r.group() + "]" : r.starter().id());
            }
            out.add("selected "
                    + p.list.getSelectionModel().getSelectedItem().starter().id());
            return out;
        });
        assertEquals(List.of("[SQL]", "h2", "[Security]", "oauth2-client", "okta", "selected h2"), rows);
    }

    @Test
    void aChordInTheSearchIsLeftToTheForm() throws Exception {
        FxTestSupport.runOnFx(() -> picker.search.setText("web"));
        KeyEvent chord = key(KeyCode.ENTER, true);
        FxTestSupport.runOnFx(() -> Event.fireEvent(picker.search, chord));
        assertTrue(FxTestSupport.callOnFx(() -> picker.chosen.isEmpty()), "Ctrl+Enter picks nothing: it creates");
    }

    @Test
    void removingAChipKeepsTheKeyboardOnTheChipsThenTheSearch() throws Exception {
        FxTestSupport.runOnFx(() -> {
            picker.toggle("web");
            picker.toggle("jpa");
        });
        Button first =
                FxTestSupport.callOnFx(() -> (Button) picker.chips.getChildren().get(0));
        FxTestSupport.runOnFx(() -> {
            first.requestFocus();
            first.fire();
        });
        assertEquals(List.of("jpa"), FxTestSupport.callOnFx(() -> List.copyOf(picker.chosen)));
        Button last =
                FxTestSupport.callOnFx(() -> (Button) picker.chips.getChildren().get(0));
        assertEquals(last, focused(), "the next chip");
        FxTestSupport.runOnFx(last::fire);
        assertTrue(FxTestSupport.callOnFx(() -> picker.chosen.isEmpty()));
        assertEquals(picker.search, focused(), "none left: back to the search");
    }
}
