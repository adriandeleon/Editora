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
        public @Nullable Path defaultParentDir() {
            return work;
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
            coordinator.setFetcherForTest((uri, accept, max) -> {
                asked.add(uri);
                if (offline != null) {
                    throw offline;
                }
                if (uri.getPath().endsWith("/metadata/client")) {
                    assertEquals(SpringInitializr.METADATA_ACCEPT, accept);
                    return new SpringInitializrCoordinator.Response(200, metadata.getBytes(StandardCharsets.UTF_8));
                }
                return zipAnswer != null ? zipAnswer : new SpringInitializrCoordinator.Response(200, shopZip());
            });
        });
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
                f.starters.getItems().stream().map(SpringInitializr.Starter::id).toList());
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

        FxTestSupport.runOnFx(() -> f.accept.run());
        Await.until(() -> ops.opened != null, "the project opened");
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
        FxTestSupport.runOnFx(() -> f.accept.run());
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
        chooseBoot(f, "4.2.0");
        assertEquals(List.of("web"), List.copyOf(f.chosen), "htmx would fail the request on 4.2");
        assertEquals(
                tr("dialog.springInitializr.chosen", "Spring Web"),
                FxTestSupport.callOnFx(() -> f.chosenLabel.getText()));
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
        FxTestSupport.runOnFx(() -> f.accept.run());
        Await.until(
                () -> statuses.stream().anyMatch(st -> st.contains(target.toString())),
                "it says the place is taken: " + statuses);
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
        FxTestSupport.runOnFx(() -> f.accept.run());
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
        FxTestSupport.runOnFx(() -> f.accept.run());
        Await.until(
                () -> statuses.contains(tr("status.springInitializr.failed", "Unknown dependency 'nope'")),
                "the error shown: " + statuses);
        assertFalse(Files.exists(work.resolve("demo")));
        assertNull(ops.opened);
    }

    @Test
    void theFormShowsInTheOverlayWithItsStartersAndSaysWhereTheChoicesGo() throws Exception {
        OverlayHost overlay = FxTestSupport.callOnFx(OverlayHost::new);
        javafx.scene.layout.StackPane root = FxTestSupport.callOnFx(javafx.scene.layout.StackPane::new);
        javafx.stage.Stage stage = FxTestSupport.callOnFx(() -> {
            overlay.install(root);
            javafx.stage.Stage s = new javafx.stage.Stage();
            s.setScene(new javafx.scene.Scene(root, 1000, 800));
            s.show();
            return s;
        });
        try {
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
                        },
                        ops,
                        Runnable::run);
                coordinator.setFetcherForTest((uri, accept, max) -> new SpringInitializrCoordinator.Response(
                        200, metadataJson().getBytes(StandardCharsets.UTF_8)));
            });
            SpringInitializrCoordinator.Form f = openForm();
            assertTrue(fx(overlay::isShowing));
            String text = fx(() -> {
                root.applyCss();
                root.layout();
                StringBuilder all = new StringBuilder();
                for (javafx.scene.Node n : root.lookupAll(".label")) {
                    all.append(((javafx.scene.control.Label) n).getText()).append('\n');
                }
                return all.toString();
            });
            assertTrue(text.contains(tr("dialog.springInitializr.privacy", "start.spring.io")), text);
            assertTrue(text.contains(tr("dialog.springInitializr.title")), text);
            FxTestSupport.runOnFx(() -> {
                f.starters.requestFocus();
                f.starters.getSelectionModel().select(0);
            });
            String first =
                    fx(() -> f.starters.getSelectionModel().getSelectedItem().id());
            FxTestSupport.runOnFx(() -> javafx.event.Event.fireEvent(
                    f.starters,
                    new javafx.scene.input.KeyEvent(
                            javafx.scene.input.KeyEvent.KEY_PRESSED,
                            " ",
                            " ",
                            javafx.scene.input.KeyCode.SPACE,
                            false,
                            false,
                            false,
                            false)));
            assertTrue(f.chosen.contains(first), "Space picks the starter: " + f.chosen);
        } finally {
            FxTestSupport.runOnFx(() -> {
                overlay.hide();
                stage.close();
            });
        }
    }

    @Test
    void aGradleKotlinProjectsBuildFileIsItsKts() throws Exception {
        Files.writeString(work.resolve("build.gradle.kts"), "");
        assertEquals(work.resolve("build.gradle.kts"), SpringInitializrCoordinator.buildGradle(work));
        Files.delete(work.resolve("build.gradle.kts"));
        assertEquals(work.resolve("build.gradle"), SpringInitializrCoordinator.buildGradle(work));
    }
}
