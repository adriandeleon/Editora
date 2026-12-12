package com.editora.ui;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TreeCell;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.stage.Stage;

import com.editora.lsp.LspTestHooks;
import com.editora.lsp.SpringBootLive;
import com.editora.lsp.SpringBootStructure;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Spring Boot tool window as shown on screen: a request mapping's row draws its methods as badges before its
 * path, every other row an icon for its kind; a refreshed tree keeps its scroll; a live mapping opens with Enter or a
 * double click.
 */
@Tag("fx")
class SpringBootPanelFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private Stage stage;
    private SpringBootPanel panel;
    private SpringBootLivePane live;
    private final List<SpringBootLive.Mapping> opened = new CopyOnWriteArrayList<>();

    @BeforeEach
    void show() throws Exception {
        FxTestSupport.runOnFx(() -> {
            live = new SpringBootLivePane(e -> {}, () -> {}, m -> {}, opened::add, () -> {}, () -> {});
            panel = new SpringBootPanel(() -> {}, n -> {}, n -> {}, () -> {}, () -> {}, live);
            stage = new Stage();
            stage.setScene(new Scene(panel, 420, 160));
            stage.show();
        });
    }

    @AfterEach
    void close() throws Exception {
        FxTestSupport.runOnFx(() -> stage.close());
    }

    private static List<SpringBootStructure.Node> structure() throws Exception {
        try (InputStream in = LspTestHooks.class.getResourceAsStream("spring-boot-structure.json")) {
            return SpringBootStructure.parse(
                    JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)));
        }
    }

    private List<TreeCell<?>> cells() {
        panel.applyCss();
        panel.layout();
        List<TreeCell<?>> out = new ArrayList<>();
        for (Node n : panel.lookupAll(".tree-cell")) {
            if (n instanceof TreeCell<?> c && c.getItem() != null) {
                out.add(c);
            }
        }
        return out;
    }

    @Test
    void aMappingRowShowsItsMethodsAsBadgesAndOtherRowsAnIcon() throws Exception {
        List<SpringBootStructure.Node> nodes = structure();
        FxTestSupport.runOnFx(() -> {
            // Every row in view, and the window inside the headless screen (1000 x 1000): one taller than the space
            // under where it was centred reaches past the screen's last row, and HeadlessWindow.blit throws
            // IndexOutOfBoundsException on the FX thread for each frame it copies (as MapFrameChainFxTest notes).
            stage.setY(0);
            stage.setHeight(900);
            panel.show(nodes);
            panel.expandAllForTest();
        });
        // The tree's cells take their rows over layout passes, not in one turn: wait for the mapping's.
        com.editora.testkit.Await.until(() -> badges().contains("GET /greeting"), "the mapping's badge drawn");
        assertTrue(
                FxTestSupport.callOnFx(() ->
                        cells().stream().anyMatch(c -> c.getGraphic() != null && !(c.getGraphic() instanceof HBox))),
                "the project, package and group rows have icons");
    }

    /** Each drawn mapping row's badges, as "METHOD path". */
    private List<String> badges() {
        try {
            return FxTestSupport.callOnFx(() -> {
                List<String> out = new ArrayList<>();
                for (TreeCell<?> c : cells()) {
                    if (c.getGraphic() instanceof HBox box) {
                        for (Node b : box.getChildren()) {
                            out.add(((Label) b).getText() + " " + c.getText());
                        }
                    }
                }
                return out;
            });
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void everyIconTheServerNamesHasAGlyph() throws Exception {
        for (String name : List.of(
                "project",
                "globe",
                "gear",
                "library",
                "symbol-class",
                "symbol-method",
                "symbol-interface",
                "symbol-field",
                "symbol-property",
                "spring-component")) {
            assertNotNull(FxTestSupport.callOnFx(() -> SpringBootPanel.icon(name)), name);
        }
    }

    @Test
    void aRefreshedTreeKeepsItsScroll() throws Exception {
        List<SpringBootStructure.Node> nodes = structure();
        FxTestSupport.runOnFx(() -> {
            panel.show(nodes);
            panel.expandAllForTest();
        });
        int top = FxTestSupport.callOnFx(() -> {
            cells();
            panel.scrollForTest(3);
            cells();
            return panel.firstVisibleRowForTest();
        });
        assertTrue(top > 0, "scrolled: " + top);
        FxTestSupport.runOnFx(() -> panel.show(nodes));
        assertEquals(top, FxTestSupport.callOnFx(() -> {
            cells();
            return panel.firstVisibleRowForTest();
        }));
        assertNull(FxTestSupport.callOnFx(() -> panel.mappingNode(List.of("/nowhere"), List.of())));
    }

    @Test
    void aLiveMappingOpensWithEnterOrADoubleClick() throws Exception {
        SpringBootLive.Mapping m = new SpringBootLive.Mapping(List.of("GET"), List.of("/greeting"), "greet()");
        FxTestSupport.runOnFx(() -> {
            live.showRows("connected", List.of("GET /greeting"), List.of(m));
            panel.selectTabForTest(true);
            live.selectForTest(SpringBootLive.Endpoint.MAPPINGS, 0);
        });
        javafx.scene.control.ListView<?> list = FxTestSupport.callOnFx(() -> live.listForTest());
        FxTestSupport.runOnFx(() -> Event.fireEvent(
                list, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false)));
        assertEquals(List.of(m), opened);
        FxTestSupport.runOnFx(() -> Event.fireEvent(
                list,
                new MouseEvent(
                        MouseEvent.MOUSE_CLICKED,
                        5,
                        5,
                        5,
                        5,
                        MouseButton.PRIMARY,
                        2,
                        false,
                        false,
                        false,
                        false,
                        true,
                        false,
                        false,
                        true,
                        false,
                        false,
                        null)));
        assertEquals(List.of(m, m), opened);
    }

    @Test
    void aLiveMappingRowDrawsItsMethodsAsBadgesBeforeItsPathAndHandler() throws Exception {
        SpringBootLive.Mapping get = new SpringBootLive.Mapping(List.of("GET"), List.of("/greeting"), "greet()");
        SpringBootLive.Mapping any = new SpringBootLive.Mapping(List.of(), List.of("/error"), "error()");
        FxTestSupport.runOnFx(() -> {
            live.showRows("connected", List.of(get.label(), any.label(), "a bean"), List.of(get, any));
            panel.selectTabForTest(true);
            stage.setHeight(480); // room for the list under the tab's status line and view picker
        });
        com.editora.testkit.Await.until(() -> liveBadges().size() == 2, "the two mapping rows drawn");
        assertEquals(List.of("GET /greeting  →  greet()", "ANY /error  →  error()"), liveBadges());
        assertEquals(
                get.label(),
                FxTestSupport.callOnFx(() -> liveCells().get(0).getAccessibleText()),
                "the whole row is spoken");
        assertTrue(
                FxTestSupport.callOnFx(() ->
                        liveCells().stream().anyMatch(c -> "a bean".equals(c.getText()) && c.getGraphic() == null)),
                "a bean's row is plain text");
    }

    private List<javafx.scene.control.ListCell<?>> liveCells() {
        List<javafx.scene.control.ListCell<?>> out = new ArrayList<>();
        for (Node n : live.listForTest().lookupAll(".list-cell")) {
            if (n instanceof javafx.scene.control.ListCell<?> c && !c.isEmpty()) {
                out.add(c);
            }
        }
        out.sort(java.util.Comparator.comparingInt(javafx.scene.control.ListCell::getIndex));
        return out;
    }

    /** Each drawn live row's badges, as "METHOD text". */
    private List<String> liveBadges() {
        try {
            return FxTestSupport.callOnFx(() -> {
                List<String> out = new ArrayList<>();
                for (javafx.scene.control.ListCell<?> c : liveCells()) {
                    if (c.getGraphic() instanceof HBox box) {
                        for (Node b : box.getChildren()) {
                            out.add(((Label) b).getText() + " " + c.getText());
                        }
                    }
                }
                return out;
            });
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
