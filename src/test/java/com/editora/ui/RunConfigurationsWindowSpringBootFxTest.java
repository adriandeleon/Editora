package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.shape.SVGPath;
import javafx.stage.Stage;
import javafx.stage.Window;

import com.editora.config.ConfigManager;
import com.editora.config.RunConfiguration;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Spring Boot app configuration in the Run Configurations window: its main class above its profiles, profiles
 * suggested from the project's {@code application-<profile>} files, live data a choice of each configuration, a leaf
 * for its type, and Add making one in a Spring Boot project.
 */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RunConfigurationsWindowSpringBootFxTest {

    @BeforeAll
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterAll
    void tearDown() throws Exception {
        FxTestSupport.runOnFx(() -> List.copyOf(Window.getWindows()).stream()
                .filter(Stage.class::isInstance)
                .map(Stage.class::cast)
                .filter(stage -> tr("run.config.title").equals(stage.getTitle()))
                .forEach(Stage::close));
    }

    private final List<ConfigManager> configs = new ArrayList<>();

    private ConfigManager config(Path dir) {
        ConfigManager config = new ConfigManager(dir.resolve("config"));
        configs.add(config);
        return config;
    }

    @AfterEach
    void writesLand() throws Exception {
        FxTestSupport.runOnFx(() -> List.copyOf(Window.getWindows()).stream()
                .filter(ContextMenu.class::isInstance)
                .forEach(Window::hide));
        for (ConfigManager config : configs) {
            config.shared().flushWrites();
        }
        configs.clear();
    }

    private static RunConfiguration persisted(ConfigManager config, String name) {
        return config.getWorkspaceState().getRunConfigurations().stream()
                .filter(c -> name.equals(c.name()))
                .findFirst()
                .orElseThrow();
    }

    private static RunConfiguration springBoot(String name) {
        return new RunConfiguration(
                name, "spring-boot", "", "shop.ShopApplication", "", "", "", "", "", "", "", "", "", false, "");
    }

    /** The grid row {@code node}'s form row is on: its own, or its row box's. */
    private static int row(Node node) {
        Node n = node;
        while (n != null && !(n.getParent() instanceof GridPane)) {
            n = n.getParent();
        }
        Integer r = n == null ? null : GridPane.getRowIndex(n);
        return r == null ? -1 : r;
    }

    @Test
    void theMainClassComesBeforeTheProfilesAndLiveDataIsKeptPerConfiguration(@TempDir Path dir) throws Exception {
        ConfigManager config = config(dir);
        config.getWorkspaceState()
                .setRunConfigurations(
                        List.of(springBoot("Shop"), new RunConfiguration("Tool", "example.Tool", "", "", "", "")));
        RunConfigurationsWindow window =
                FxTestSupport.callOnFx(() -> new RunConfigurationsWindow(config, () -> null, () -> {}));
        FxTestSupport.runOnFx(() -> window.show("Shop", null));
        Stage stage = FxTestSupport.field(window, "stage");
        @SuppressWarnings("unchecked")
        ListView<RunConfiguration> list = FxTestSupport.field(window, "list");
        Node mainClass = stage.getScene().lookup("#run-config-main-class");
        Node target = stage.getScene().lookup("#run-config-target");
        CheckBox liveData = (CheckBox) stage.getScene().lookup("#run-config-live-data");

        assertTrue(
                FxTestSupport.callOnFx(() -> row(mainClass) < row(target)),
                "a Spring Boot app is its class first, then its profiles");
        assertTrue(FxTestSupport.callOnFx(liveData::isVisible));
        assertTrue(FxTestSupport.callOnFx(liveData::isSelected), "live data on, by default");
        FxTestSupport.runOnFx(() -> liveData.setSelected(false));
        assertFalse(persisted(config, "Shop").liveData());
        assertTrue(persisted(config, "Tool").liveData());

        FxTestSupport.runOnFx(() -> list.getSelectionModel().select(1));
        assertFalse(FxTestSupport.callOnFx(liveData::isVisible), "a Java main class has no live data");
        FxTestSupport.runOnFx(() -> list.getSelectionModel().select(0));
        assertFalse(FxTestSupport.callOnFx(liveData::isSelected), "each configuration has its own");
        assertTrue(FxTestSupport.callOnFx(() -> row(mainClass) < row(target)));
        FxTestSupport.runOnFx(stage::close);
    }

    /** The profiles menu: one row per application-&lt;profile&gt; file, each picked into the Profiles field. */
    @Test
    void theProfilesAreSuggestedFromTheProjectsFiles(@TempDir Path dir) throws Exception {
        Path root = Files.createDirectories(dir.resolve("shop"));
        Path resources = Files.createDirectories(root.resolve("src/main/resources"));
        Files.writeString(resources.resolve("application.properties"), "");
        Files.writeString(resources.resolve("application-dev.yml"), "");
        Files.writeString(resources.resolve("application-local.properties"), "");
        ConfigManager config = config(dir);
        config.getWorkspaceState().setRunConfigurations(List.of(springBoot("Shop")));
        RunConfigurationsWindow window = FxTestSupport.callOnFx(
                () -> new RunConfigurationsWindow(config, () -> null, () -> null, () -> root, () -> {}));
        FxTestSupport.runOnFx(() -> window.show("Shop", null));
        Stage stage = FxTestSupport.field(window, "stage");
        Button browse = (Button) stage.getScene().lookup("#run-config-browse");
        TextField target = (TextField) stage.getScene().lookup("#run-config-target");
        assertTrue(FxTestSupport.callOnFx(browse::isVisible), "the profiles can be chosen");

        FxTestSupport.runOnFx(browse::fire);
        Await.until(() -> profilesMenu() != null, "the profiles menu shown");
        assertEquals(List.of("dev", "local"), FxTestSupport.callOnFx(() -> labels(profilesMenu())));
        FxTestSupport.runOnFx(() -> item(profilesMenu(), "local").fire());
        FxTestSupport.runOnFx(() -> profilesMenu().hide());
        assertEquals("local", FxTestSupport.callOnFx(target::getText));
        assertEquals("local", persisted(config, "Shop").target());

        FxTestSupport.runOnFx(browse::fire);
        Await.until(() -> profilesMenu() != null, "the profiles menu shown again");
        assertTrue(
                FxTestSupport.callOnFx(() -> ((CheckMenuItem) item(profilesMenu(), "local")).isSelected()),
                "an active profile is checked");
        FxTestSupport.runOnFx(() -> item(profilesMenu(), "dev").fire());
        assertEquals("local,dev", FxTestSupport.callOnFx(target::getText));
        FxTestSupport.runOnFx(() -> profilesMenu().hide());
        FxTestSupport.runOnFx(stage::close);
    }

    private static <T> @Nullable T fx(java.util.concurrent.Callable<T> task) {
        try {
            return FxTestSupport.callOnFx(task);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static @Nullable ContextMenu profilesMenu() {
        try {
            return FxTestSupport.callOnFx(() -> Window.getWindows().stream()
                    .filter(w -> w instanceof ContextMenu m && m.isShowing() && "run-config-profiles".equals(m.getId()))
                    .map(ContextMenu.class::cast)
                    .findFirst()
                    .orElse(null));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static List<String> labels(@Nullable ContextMenu menu) {
        return menu == null
                ? List.of()
                : menu.getItems().stream().map(MenuItem::getText).toList();
    }

    private static MenuItem item(@Nullable ContextMenu menu, String text) {
        return menu.getItems().stream()
                .filter(i -> text.equals(i.getText()))
                .findFirst()
                .orElseThrow();
    }

    /** Add in a Spring Boot project makes a Spring Boot app configuration for its application class, not a Java one. */
    @Test
    void addInASpringBootProjectMakesASpringBootAppConfiguration(@TempDir Path dir) throws Exception {
        Path root = Files.createDirectories(dir.resolve("shop"));
        Files.writeString(
                root.resolve("pom.xml"),
                "<project><parent><artifactId>spring-boot-starter-parent</artifactId></parent></project>");
        Path src = Files.createDirectories(root.resolve("src/main/java/shop"));
        Files.writeString(
                src.resolve("ShopApplication.java"),
                "package shop;\n@SpringBootApplication\npublic class ShopApplication {\n"
                        + "  public static void main(String[] args) {}\n}\n");
        ConfigManager config = config(dir);
        RunConfigurationsWindow window = FxTestSupport.callOnFx(
                () -> new RunConfigurationsWindow(config, () -> null, () -> null, () -> root, () -> {}));
        FxTestSupport.runOnFx(() -> window.show(null, null));
        Await.until(() -> fx(window::springAppForTest) != null, "the application class found");
        Stage stage = FxTestSupport.field(window, "stage");
        Button add = FxTestSupport.callOnFx(() -> stage.getScene().getRoot().lookupAll(".button").stream()
                .filter(n ->
                        n instanceof Button b && tr("settings.runConfig.add").equals(b.getText()))
                .map(n -> (Button) n)
                .findFirst()
                .orElseThrow());
        FxTestSupport.runOnFx(add::fire);
        FxTestSupport.drainFx();

        RunConfiguration added = persisted(config, "ShopApplication");
        assertEquals("spring-boot", added.type());
        assertEquals("shop.ShopApplication", added.mainClass());
        assertTrue(added.liveData());
        FxTestSupport.runOnFx(stage::close);
    }

    /** A Spring Boot app is shown with the Spring Boot tool window's leaf, not Java's cup. */
    @Test
    void aSpringBootAppIsShownWithALeaf() throws Exception {
        String leaf = FxTestSupport.callOnFx(() -> glyph(RunConfigurationsWindow.typeIcon("spring-boot")));
        assertEquals(FxTestSupport.callOnFx(() -> glyph(Icons.springBoot())), leaf);
        assertNotEquals(FxTestSupport.callOnFx(() -> glyph(RunConfigurationsWindow.typeIcon("java"))), leaf);
    }

    private static String glyph(Node node) {
        if (node instanceof SVGPath p) {
            return p.getContent();
        }
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                String found = glyph(child);
                if (!found.isEmpty()) {
                    return found;
                }
            }
        }
        return "";
    }
}
