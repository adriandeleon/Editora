package com.editora.ui;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import com.editora.build.BuildTool;
import com.editora.build.SpringInitializr;
import com.editora.command.KeymapManager;
import com.editora.config.Settings;
import com.editora.maven.GeneratedProject;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * New Spring Boot Project against a fake start.spring.io: the form offers what the metadata does (a starter only
 * for the Boot version chosen), the zip is asked for with every choice, unpacked into place with its wrapper
 * executable and opened as a project on its application class; offline, or an error answer, says why.
 */
@Tag("fx")
class SpringInitializrCoordinatorFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @TempDir
    Path work;

    private final List<String> statuses = new CopyOnWriteArrayList<>();
    private final List<URI> asked = new CopyOnWriteArrayList<>();
    private final Settings settings = new Settings();
    private final CoordinatorHostStub host = new CoordinatorHostStub() {
        @Override
        public Settings settings() {
            return settings;
        }

        @Override
        public void setStatus(@Nullable String message) {
            statuses.add(String.valueOf(message));
        }
    };
    private final FakeOps ops = new FakeOps();
    private SpringInitializrCoordinator coordinator;
    private @Nullable IOException offline;
    private SpringInitializrCoordinator.@Nullable Response zipAnswer;

    private final class FakeOps implements SpringInitializrCoordinator.Ops {
        @Nullable
        Path opened;

        GeneratedProject.@Nullable MainClass main;

        @Nullable
        BuildTool tool;

        @Override
        public @Nullable Path projectRoot() {
            return work.resolve("current"); // a new project goes beside it, in work
        }

        @Override
        public KeymapManager keymap() {
            return new KeymapManager();
        }

        @Override
        public void openProject(Path root, String name, GeneratedProject.@Nullable MainClass main, BuildTool tool) {
            this.opened = root;
            this.main = main;
            this.tool = tool;
        }

        @Override
        public boolean projectsEnabled() {
            return true;
        }

        @Override
        public void openPath(Path file) {}

        @Override
        public void refreshProjectTree() {}
    }

    @BeforeEach
    void setUp() throws Exception {
        SpringInitializrCoordinator.forgetMetadataForTest();
        String metadata = metadataJson();
        FxTestSupport.runOnFx(() -> {
            coordinator = new SpringInitializrCoordinator(host, ops, Runnable::run);
            coordinator.setFetcherForTest((uri, accept, max) -> fetch(uri, accept, metadata));
        });
    }

    /** The fake Initializr: its metadata, else the zip ({@link #zipAnswer} when set); offline when set. */
    private SpringInitializrCoordinator.Response fetch(URI uri, String accept, String metadata) throws IOException {
        asked.add(uri);
        if (offline != null) {
            throw offline;
        }
        if (uri.getPath().endsWith("/metadata/client")) {
            assertEquals(SpringInitializr.METADATA_ACCEPT, accept);
            return new SpringInitializrCoordinator.Response(200, metadata.getBytes(StandardCharsets.UTF_8));
        }
        return zipAnswer != null ? zipAnswer : new SpringInitializrCoordinator.Response(200, shopZip());
    }

    /** What Create reported: done, or failed and why. */
    private static final class Outcome implements OverlayInput.Submission {
        volatile boolean done;
        volatile @Nullable String failed;

        @Override
        public void done() {
            done = true;
        }

        @Override
        public void failed(String message) {
            failed = message;
        }
    }

    /** Presses Create (as the form's button does) and returns what it reports. */
    private static Outcome create(SpringInitializrCoordinator.Form f) throws Exception {
        Outcome outcome = new Outcome();
        FxTestSupport.runOnFx(() -> f.submit.accept(outcome));
        return outcome;
    }

    @AfterEach
    void tearDown() {
        SpringInitializrCoordinator.forgetMetadataForTest();
    }

    private static String metadataJson() throws IOException {
        try (InputStream in =
                SpringInitializr.class.getResourceAsStream("/com/editora/build/spring-initializr-metadata.json")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** What start.spring.io sends for {@code shop}: its build, wrapper and application class. */
    private static byte[] shopZip() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (String[] e : new String[][] {
                {"shop/pom.xml", "<project><artifactId>shop</artifactId></project>"},
                {"shop/mvnw", "#!/bin/sh\n"},
                {
                    "shop/src/main/java/com/acme/shop/ShopApplication.java",
                    "package com.acme.shop;\n\npublic class ShopApplication {\n"
                            + "    public static void main(String[] args) {}\n}\n"
                },
            }) {
                zip.putNextEntry(new ZipEntry(e[0]));
                zip.write(e[1].getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    private static <T> T fx(java.util.concurrent.Callable<T> task) {
        try {
            return FxTestSupport.callOnFx(task);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private SpringInitializrCoordinator.Form openForm() throws Exception {
        FxTestSupport.runOnFx(() -> coordinator.newProject(null));
        Await.until(() -> coordinator.form != null, "the form built");
        return coordinator.form;
    }

    private static List<String> listed(SpringInitializrCoordinator.Form f) throws Exception {
        return FxTestSupport.callOnFx(() ->
                f.picker.listed().stream().map(SpringInitializr.Starter::id).toList());
    }

    private static void chooseBoot(SpringInitializrCoordinator.Form f, String id) throws Exception {
        FxTestSupport.runOnFx(() -> f.boot.setValue(f.boot.getItems().stream()
                .filter(o -> o.id().equals(id))
                .findFirst()
                .orElseThrow()));
    }

    @Test
    void theWizardMakesTheProjectStartSpringIoSendsAndOpensItOnItsApplication() throws Exception {
        SpringInitializrCoordinator.Form f = openForm();
        assertEquals("demo", FxTestSupport.callOnFx(() -> f.name.getText()));
        assertEquals("4.2.0", f.id(f.boot));
        assertFalse(listed(f).contains("htmx"), "htmx is for Boot 4.0 only: " + listed(f));
        assertTrue(listed(f).contains("modulith"));

        FxTestSupport.runOnFx(() -> f.search.setText("web"));
        assertEquals(List.of("web"), listed(f), "the search narrows the list");
        FxTestSupport.runOnFx(() -> {
            f.name.setText("shop");
            f.group.setText("com.acme");
            f.type.setValue(f.type.getItems().stream()
                    .filter(o -> o.id().equals("maven-project"))
                    .findFirst()
                    .orElseThrow());
            f.chosen.add("web");
            f.chosen.add("actuator");
        });
        assertEquals("com.acme.shop", FxTestSupport.callOnFx(() -> f.packageName.getText()));
        Await.until(() -> fx(() -> f.valid.get()), "the form valid once the folder is looked at");
        assertEquals(
                tr("dialog.mavenProject.willCreate", work.resolve("shop")),
                FxTestSupport.callOnFx(() -> f.target.getText()));

        Outcome outcome = create(f);
        Await.until(() -> ops.opened != null, "the project opened");
        assertTrue(outcome.done, "the form closes");
        Path shop = work.resolve("shop");
        assertEquals(shop, ops.opened);
        assertEquals(BuildTool.MAVEN, ops.tool);
        assertNotNull(ops.main);
        assertEquals("com.acme.shop.ShopApplication", ops.main.fqn());
        assertTrue(Files.isRegularFile(shop.resolve("pom.xml")));
        if (!System.getProperty("os.name", "")
                .toLowerCase(java.util.Locale.ROOT)
                .contains("win")) {
            assertTrue(Files.isExecutable(shop.resolve("mvnw")), "the wrapper runs");
        }
        String zipQuery = asked.get(asked.size() - 1).getRawQuery();
        assertTrue(zipQuery.contains("type=maven-project"), zipQuery);
        assertTrue(zipQuery.contains("dependencies=web%2Cactuator"), zipQuery);
        assertTrue(zipQuery.contains("baseDir=shop"), zipQuery);
        assertTrue(statuses.contains(tr("status.springInitializr.created", "shop")), statuses.toString());

        int before = asked.size();
        openForm();
        assertEquals(before, asked.size(), "the metadata is read once a run");
    }

    @Test
    void aCompanysOwnInitializrIsReadAndMakesTheProjectAndTheFormSaysSo() throws Exception {
        SpringInitializrCoordinator.Form first = openForm();
        assertEquals("start.spring.io", asked.get(0).getHost());

        // Another Initializr set in Settings: the next wizard reads it, not the start.spring.io answer kept.
        settings.setSpringInitializrUrl("https://start.acme.example:8443/initializr");
        FxTestSupport.runOnFx(() -> coordinator.form = null);
        SpringInitializrCoordinator.Form f = openForm();
        assertTrue(f != first);
        assertEquals(
                URI.create("https://start.acme.example:8443/initializr/metadata/client"), asked.get(asked.size() - 1));
        assertTrue(
                statuses.contains(tr("status.springInitializr.loading", "start.acme.example:8443")),
                statuses.toString());

        // Set back while the form is open: the project still comes from the Initializr the form was read from.
        settings.setSpringInitializrUrl("");
        FxTestSupport.runOnFx(() -> f.name.setText("shop")); // what the fake Initializr's zip holds
        Await.until(() -> fx(() -> f.valid.get()), "the form valid");
        create(f);
        Await.until(() -> ops.opened != null, "the project opened");
        URI zip = asked.get(asked.size() - 1);
        assertEquals("start.acme.example", zip.getHost());
        assertEquals("/initializr/starter.zip", zip.getPath());
        assertTrue(
                statuses.contains(tr("status.springInitializr.creating", "shop", "start.acme.example:8443")),
                statuses.toString());

        int before = asked.size();
        FxTestSupport.runOnFx(() -> coordinator.form = null);
        openForm();
        assertEquals(before + 1, asked.size(), "start.spring.io is read again: the answer kept was another's");
        assertEquals("start.spring.io", asked.get(asked.size() - 1).getHost());
    }

    @Test
    void anInitializrIsNamedByItsHost() {
        assertEquals("start.spring.io", SpringInitializrCoordinator.hostOf("https://start.spring.io"));
        assertEquals("localhost:8080", SpringInitializrCoordinator.hostOf("http://localhost:8080/x"));
        assertEquals("not a url", SpringInitializrCoordinator.hostOf("not a url"));
    }

    @Test
    void aStarterNotForTheBootVersionChosenIsDropped() throws Exception {
        SpringInitializrCoordinator.Form f = openForm();
        chooseBoot(f, "4.0.10");
        assertTrue(listed(f).contains("htmx"));
        FxTestSupport.runOnFx(() -> {
            f.chosen.add("htmx");
            f.chosen.add("web");
        });
        FxTestSupport.runOnFx(() -> f.picker.refreshChosen());
        assertEquals(List.of("htmx  ×", "Spring Web  ×"), chips(f));
        assertFalse(fx(() -> f.picker.dropped.isVisible()));
        chooseBoot(f, "4.2.0");
        assertEquals(List.of("web"), List.copyOf(f.chosen), "htmx would fail the request on 4.2");
        assertEquals(List.of("Spring Web  ×"), chips(f));
        // Said in the form: the pick did not just vanish.
        assertTrue(fx(() -> f.picker.dropped.isVisible()));
        assertEquals(
                tr("dialog.springInitializr.dropped", "htmx", "4.2.0"),
                FxTestSupport.callOnFx(() -> f.picker.dropped.getText()));
    }

    private static List<String> chips(SpringInitializrCoordinator.Form f) throws Exception {
        return FxTestSupport.callOnFx(() -> f.picker.chips.getChildren().stream()
                .map(n -> ((javafx.scene.control.Button) n).getText())
                .toList());
    }

    @Test
    void aFolderThatHoldsSomethingIsRefused() throws Exception {
        Files.createDirectories(work.resolve("demo"));
        Files.writeString(work.resolve("demo/notes.txt"), "mine");
        SpringInitializrCoordinator.Form f = openForm();
        Await.until(
                () -> fx(() -> f.target.getText()).equals(tr("dialog.mavenProject.exists", work.resolve("demo"))),
                "the form says the folder is taken");
        assertFalse(FxTestSupport.callOnFx(() -> f.valid.get()));
        FxTestSupport.runOnFx(() -> f.group.setText("com..acme"));
        assertTrue(FxTestSupport.callOnFx(() -> f.target.getText())
                .equals(tr("status.mavenProject.invalid", tr("dialog.mavenProject.groupId"))));
    }

    @Test
    void offlineTheWizardSaysItNeedsStartSpringIo() throws Exception {
        offline = new IOException("Connection refused");
        FxTestSupport.runOnFx(() -> coordinator.newProject(null));
        Await.until(
                () -> statuses.contains(tr("status.springInitializr.offline", "Connection refused", "start.spring.io")),
                "the error shown: " + statuses);
        assertNull(coordinator.form);
    }

    @Test
    void aFileMadeAtTheTargetAfterTheFormLookedIsNeverDeleted() throws Exception {
        SpringInitializrCoordinator.Form f = openForm();
        FxTestSupport.runOnFx(() -> f.name.setText("shop")); // the name the fixture's zip is made under
        Await.until(() -> fx(() -> f.valid.get()), "the form valid");
        Path target = work.resolve("shop");
        Files.writeString(target, "notes I keep\n"); // made after the form checked the folder
        Outcome outcome = create(f);
        Await.until(
                () -> outcome.failed != null && outcome.failed.contains(target.toString()),
                "it says the place is taken: " + outcome.failed);
        assertEquals("notes I keep\n", Files.readString(target), "the file is still there");
        assertNull(ops.opened);
    }

    @Test
    void aKotlinProjectWithNoJavaMainSaysHowToRunIt() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (String[] e : new String[][] {
                {"shop/pom.xml", "<project><artifactId>shop</artifactId></project>"},
                {"shop/src/main/kotlin/com/acme/shop/ShopApplication.kt", "fun main(args: Array<String>) {}\n"},
            }) {
                zip.putNextEntry(new ZipEntry(e[0]));
                zip.write(e[1].getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        zipAnswer = new SpringInitializrCoordinator.Response(200, bytes.toByteArray());
        SpringInitializrCoordinator.Form f = openForm();
        FxTestSupport.runOnFx(() -> {
            f.name.setText("shop");
            f.type.setValue(f.type.getItems().stream()
                    .filter(o -> o.id().equals("maven-project"))
                    .findFirst()
                    .orElseThrow());
        });
        Await.until(() -> fx(() -> f.valid.get()), "the form valid");
        create(f);
        String says =
                tr("status.springInitializr.createdNoMain", "shop", tr("command.debug.viaBuild"), "spring-boot:run");
        Await.until(() -> statuses.contains(says), "how to run it: " + statuses);
        assertNotNull(ops.opened, "the project opened all the same");
    }

    @Test
    void anErrorAnswerSaysWhyAndLeavesNothingBehind() throws Exception {
        SpringInitializrCoordinator.Form f = openForm();
        zipAnswer = new SpringInitializrCoordinator.Response(
                400, "{\"status\":400,\"message\":\"Unknown dependency 'nope'\"}".getBytes(StandardCharsets.UTF_8));
        Await.until(() -> fx(() -> f.valid.get()), "the form valid");
        Outcome outcome = create(f);
        Await.until(
                () -> tr("status.springInitializr.failed", "Unknown dependency 'nope'")
                        .equals(outcome.failed),
                "the error shown in the form: " + outcome.failed);
        assertFalse(outcome.done);
        assertFalse(Files.exists(work.resolve("demo")));
        assertNull(ops.opened);
    }

    /** The form shown in a real overlay on a stage; closing hides it. */
    private record Shown(
            OverlayHost overlay,
            javafx.scene.layout.StackPane root,
            javafx.stage.Stage stage,
            SpringInitializrCoordinator.Form form)
            implements AutoCloseable {
        @Override
        public void close() throws Exception {
            FxTestSupport.runOnFx(() -> {
                overlay.hide();
                stage.close();
            });
        }
    }

    private Shown showInOverlay() throws Exception {
        OverlayHost overlay = FxTestSupport.callOnFx(OverlayHost::new);
        javafx.scene.layout.StackPane root = FxTestSupport.callOnFx(javafx.scene.layout.StackPane::new);
        javafx.stage.Stage stage = FxTestSupport.callOnFx(() -> {
            overlay.install(root);
            javafx.stage.Stage s = new javafx.stage.Stage();
            s.setScene(new javafx.scene.Scene(root, 1000, 800));
            s.show();
            return s;
        });
        String metadata = metadataJson();
        FxTestSupport.runOnFx(() -> {
            coordinator = new SpringInitializrCoordinator(
                    new CoordinatorHostStub() {
                        @Override
                        public Settings settings() {
                            return settings;
                        }

                        @Override
                        public OverlayHost overlayHost() {
                            return overlay;
                        }

                        @Override
                        public void setStatus(@Nullable String message) {
                            statuses.add(String.valueOf(message));
                        }
                    },
                    ops,
                    Runnable::run);
            coordinator.setFetcherForTest((uri, accept, max) -> fetch(uri, accept, metadata));
        });
        SpringInitializrCoordinator.Form f = openForm();
        FxTestSupport.runOnFx(() -> {
            root.applyCss();
            root.layout();
        });
        return new Shown(overlay, root, stage, f);
    }

    private static String labels(javafx.scene.Parent root) {
        return fx(() -> {
            root.applyCss();
            root.layout();
            StringBuilder all = new StringBuilder();
            for (javafx.scene.Node n : root.lookupAll(".label")) {
                javafx.scene.control.Label l = (javafx.scene.control.Label) n;
                if (l.isVisible()) {
                    all.append(l.getText()).append('\n');
                }
            }
            return all.toString();
        });
    }

    private static void press(javafx.scene.Node target, javafx.scene.input.KeyCode code, boolean shortcut)
            throws Exception {
        FxTestSupport.runOnFx(() -> javafx.event.Event.fireEvent(
                target,
                new javafx.scene.input.KeyEvent(
                        javafx.scene.input.KeyEvent.KEY_PRESSED, "", "", code, false, shortcut, false, false)));
    }

    private static javafx.scene.control.Button button(javafx.scene.Parent root, String text) {
        return fx(() -> root.lookupAll(".button").stream()
                .map(javafx.scene.control.Button.class::cast)
                .filter(b -> text.equals(b.getText()))
                .findFirst()
                .orElseThrow());
    }

    private static boolean zipAsked(List<URI> asked) {
        return asked.stream().anyMatch(u -> u.getPath().endsWith("starter.zip"));
    }

    @Test
    void theFormShowsInTheOverlayWithItsStartersAndSaysWhereTheChoicesGo() throws Exception {
        try (Shown shown = showInOverlay()) {
            SpringInitializrCoordinator.Form f = shown.form();
            assertTrue(fx(shown.overlay()::isShowing));
            String text = labels(shown.root());
            assertTrue(text.contains(tr("dialog.springInitializr.privacy", "start.spring.io")), text);
            assertTrue(text.contains(tr("dialog.springInitializr.title")), text);
            FxTestSupport.runOnFx(() -> {
                f.starters.requestFocus();
                f.starters.getSelectionModel().select(1);
            });
            String first = fx(() ->
                    f.starters.getSelectionModel().getSelectedItem().starter().id());
            press(f.starters, javafx.scene.input.KeyCode.SPACE, false);
            assertTrue(f.chosen.contains(first), "Space picks the starter: " + f.chosen);
            press(f.starters, javafx.scene.input.KeyCode.ENTER, false);
            assertFalse(f.chosen.contains(first), "Enter in the list picks too, and again unpicks: " + f.chosen);
            assertTrue(fx(shown.overlay()::isShowing), "Enter in the list does not create");
            assertFalse(zipAsked(asked));
        }
    }

    @Test
    void enterInTheStarterSearchPicksTheFirstMatchAndDownGoesIntoTheList() throws Exception {
        try (Shown shown = showInOverlay()) {
            SpringInitializrCoordinator.Form f = shown.form();
            FxTestSupport.runOnFx(() -> {
                f.search.requestFocus();
                f.search.setText("web");
            });
            press(f.search, javafx.scene.input.KeyCode.ENTER, false);
            assertTrue(fx(shown.overlay()::isShowing), "Enter in the search used to create the project");
            assertFalse(zipAsked(asked), asked.toString());
            assertEquals(List.of("web"), List.copyOf(f.chosen), "Enter picks the first match");

            // After a search the first match is highlighted, and Down moves into the list on it.
            FxTestSupport.runOnFx(() -> f.search.setText("data"));
            assertEquals(
                    "data-jpa",
                    fx(() -> f.starters
                            .getSelectionModel()
                            .getSelectedItem()
                            .starter()
                            .id()));
            press(f.search, javafx.scene.input.KeyCode.DOWN, false);
            Await.until(() -> fx(() -> f.starters.isFocused()), "the list has the keyboard");
            assertEquals(
                    "data-jpa",
                    fx(() -> f.starters
                            .getSelectionModel()
                            .getSelectedItem()
                            .starter()
                            .id()));

            // Ctrl/Cmd+Enter still creates.
            FxTestSupport.runOnFx(() -> f.name.setText("shop"));
            Await.until(() -> fx(() -> f.valid.get()), "the form valid");
            press(f.search, javafx.scene.input.KeyCode.ENTER, true);
            Await.until(() -> ops.opened != null, "the project made");
        }
    }

    @Test
    void aFailedCreateKeepsTheFormOpenWithTheReasonInIt() throws Exception {
        try (Shown shown = showInOverlay()) {
            SpringInitializrCoordinator.Form f = shown.form();
            zipAnswer = new SpringInitializrCoordinator.Response(
                    400, "{\"status\":400,\"message\":\"Unknown dependency 'nope'\"}".getBytes(StandardCharsets.UTF_8));
            FxTestSupport.runOnFx(() -> {
                f.name.setText("shop");
                f.chosen.add("web");
            });
            Await.until(() -> fx(() -> f.valid.get()), "the form valid");
            FxTestSupport.runOnFx(
                    () -> button(shown.root(), tr("dialog.mavenProject.create")).fire());
            String why = tr("status.springInitializr.failed", "Unknown dependency 'nope'");
            Await.until(() -> labels(shown.root()).contains(why), "the reason shown in the form");
            assertTrue(fx(shown.overlay()::isShowing), "the form stays open");
            assertEquals("shop", fx(() -> f.name.getText()), "with what was typed");
            assertEquals(List.of("web"), List.copyOf(f.chosen));
            assertFalse(fx(() -> f.name.isDisabled()), "editable again");
            assertNull(ops.opened);
        }
    }

    @Test
    void startersAreGroupedByCategoryWithTheirDescriptionAndPicksAreRemovableChips() throws Exception {
        try (Shown shown = showInOverlay()) {
            SpringInitializrCoordinator.Form f = shown.form();
            List<String> rows = fx(() -> f.starters.getItems().stream()
                    .map(r -> r.header() ? "# " + r.group() : r.starter().id())
                    .toList());
            assertEquals(
                    List.of(
                            "# Developer Tools",
                            "devtools",
                            "lombok",
                            "modulith",
                            "# Web",
                            "web",
                            "# SQL",
                            "data-jpa",
                            "# Ops",
                            "actuator"),
                    rows);
            String text = labels(shown.root());
            assertTrue(
                    text.contains("Provides fast application restarts"), "a description shows under its name: " + text);
            assertFalse(
                    fx(() -> f.starters.getSelectionModel().getSelectedItem().header()), "never a header");

            // A pick is a chip; the chip (reachable by Tab) removes it.
            FxTestSupport.runOnFx(() -> f.picker.toggle("web"));
            javafx.scene.control.Button chip = fx(() ->
                    (javafx.scene.control.Button) f.picker.chips.getChildren().get(0));
            assertTrue(fx(chip::isFocusTraversable));
            assertEquals(tr("dialog.springInitializr.remove", "Spring Web"), fx(chip::getAccessibleText));
            FxTestSupport.runOnFx(chip::fire);
            assertTrue(f.chosen.isEmpty(), f.chosen.toString());
            assertTrue(fx(() -> f.picker.none.isVisible()), "says none are chosen");

            // A row's spoken text says whether it is picked.
            SpringInitializr.Starter web = fx(() -> f.picker.listed().stream()
                    .filter(st -> st.id().equals("web"))
                    .findFirst()
                    .orElseThrow());
            assertTrue(SpringStarterPicker.accessibleText(web, true).contains(tr("dialog.springInitializr.picked")));
            assertTrue(
                    SpringStarterPicker.accessibleText(web, false).contains(tr("dialog.springInitializr.notPicked")));
            assertEquals(tr("dialog.springInitializr.starters"), fx(() -> f.starters.getAccessibleText()));
            assertNotNull(fx(() -> f.search.getAccessibleText()));

            // The labels read alike ("Name", "Build": no colons), and Browse… is reachable by Tab.
            for (String key : List.of("build", "language", "boot", "java", "packaging", "config")) {
                assertFalse(tr("dialog.springInitializr." + key).strip().endsWith(":"), key);
            }
            assertTrue(fx(() -> f.browse.isFocusTraversable()));
        }
    }

    @Test
    void theDefaultLocationIsBesideTheWindowsProjectNotInsideIt() throws Exception {
        Path home = work.resolve("home");
        assertEquals(work, SpringInitializrCoordinator.defaultLocation(work.resolve("app"), home));
        assertEquals(home, SpringInitializrCoordinator.defaultLocation(null, home));
        SpringInitializrCoordinator.Form f = openForm(); // the window's project is work/current
        assertEquals(work.toString(), fx(() -> f.location.getText()));
    }

    @Test
    void aFolderInsideAProjectIsWarnedAboutButAllowed() throws Exception {
        Path repo = work.resolve("repo");
        Files.createDirectories(repo.resolve("src/main/resources"));
        Files.writeString(repo.resolve("pom.xml"), "<project/>");
        assertEquals(repo, SpringInitializrCoordinator.enclosingProject(repo.resolve("src/main/resources"), null));
        assertNull(SpringInitializrCoordinator.enclosingProject(repo.resolve("src"), repo), "home is not a project");
        assertNull(SpringInitializrCoordinator.enclosingProject(work, null));

        SpringInitializrCoordinator.Form f = openForm();
        assertFalse(fx(() -> f.nested.isVisible()));
        FxTestSupport.runOnFx(
                () -> f.location.setText(repo.resolve("src/main/resources").toString()));
        Await.until(() -> fx(() -> f.nested.isVisible()), "the warning shown");
        assertEquals(tr("dialog.springInitializr.insideProject", repo), fx(() -> f.nested.getText()));
        Await.until(() -> fx(() -> f.valid.get()), "the project can still be made there");
        FxTestSupport.runOnFx(() -> f.location.setText(work.toString()));
        Await.until(() -> !fx(() -> f.nested.isVisible()), "the warning gone");
    }

    @Test
    void aGradleKotlinProjectsBuildFileIsItsKts() throws Exception {
        Files.writeString(work.resolve("build.gradle.kts"), "");
        assertEquals(work.resolve("build.gradle.kts"), SpringInitializrCoordinator.buildGradle(work));
        Files.delete(work.resolve("build.gradle.kts"));
        assertEquals(work.resolve("build.gradle"), SpringInitializrCoordinator.buildGradle(work));
    }

    /** Release review RUN-13: a second caller while the metadata was being read was dropped without a word. */
    @Test
    void aSecondCallerWhileTheMetadataIsReadIsToldToo() throws Exception {
        List<String> told = new CopyOnWriteArrayList<>();
        String url = settings.getSpringInitializrUrl();
        FxTestSupport.runOnFx(() -> {
            // The fake reads at once, but its answer lands on a later pulse: both calls come while it is read.
            coordinator.withMetadata(url, m -> told.add("first"));
            coordinator.withMetadata(url, m -> told.add("second"));
        });
        Await.until(() -> told.size() == 2, "both callers told: " + told);
        assertEquals(List.of("first", "second"), told);
        assertEquals(1, asked.size(), "one read for both");
    }

    /** Spring Boot review finding 12: the metadata was kept for the life of the process. */
    @Test
    void theMetadataIsReadAgainAfterAnHour() throws Exception {
        long[] now = {1_000_000L};
        SpringInitializrCoordinator.clock = () -> now[0];
        String url = settings.getSpringInitializrUrl();
        List<String> told = new CopyOnWriteArrayList<>();
        FxTestSupport.runOnFx(() -> coordinator.withMetadata(url, m -> told.add("read")));
        Await.until(() -> told.size() == 1, "read");
        FxTestSupport.runOnFx(() -> coordinator.withMetadata(url, m -> told.add("cached")));
        assertEquals(1, asked.size(), "within the hour: the read in hand");
        now[0] += SpringInitializrCoordinator.METADATA_FRESH_MILLIS;
        FxTestSupport.runOnFx(() -> coordinator.withMetadata(url, m -> told.add("again")));
        Await.until(() -> told.size() == 3, "read again: " + told);
        assertEquals(2, asked.size(), "an hour on: read again");
    }

    /** Release review RUN-17: a file-system failure said only its path ("Could not create the project: /home/ada"). */
    @Test
    void aFileSystemFailureSaysWhatKindItIs() {
        assertEquals(
                "AccessDeniedException: /home/ada",
                SpringInitializrCoordinator.reason(new java.nio.file.AccessDeniedException("/home/ada")));
        assertEquals(
                "FileSystemException: /home/ada/x: Read-only file system",
                SpringInitializrCoordinator.reason(
                        new java.nio.file.FileSystemException("/home/ada/x", null, "Read-only file system")));
        assertEquals("ConnectException", SpringInitializrCoordinator.reason(new java.net.ConnectException()));
        assertEquals("refused", SpringInitializrCoordinator.reason(new IOException("refused")));
    }
}
