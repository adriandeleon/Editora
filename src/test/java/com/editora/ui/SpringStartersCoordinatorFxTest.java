package com.editora.ui;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import com.editora.build.SpringInitializr;
import com.editora.command.KeymapManager;
import com.editora.config.Settings;
import com.editora.editor.EditorBuffer;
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
 * Spring Boot: Add Starters… against a fake Initializr: from a file of the project it finds the build above it, asks
 * for the starters of the build's Spring Boot version, lists them with those already there ticked, and shows the
 * change as a diff that goes into the build's buffer when accepted, and not when rejected or when the buffer changed
 * meanwhile. Initializr's error for a version it does not know is shown.
 */
@Tag("fx")
class SpringStartersCoordinatorFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @TempDir
    Path work;

    private final List<String> statuses = new CopyOnWriteArrayList<>();
    private final List<URI> asked = new CopyOnWriteArrayList<>();
    private final Settings settings = new Settings();
    private final List<EditorBuffer> buffers = new ArrayList<>();
    private @Nullable EditorBuffer active;
    private SpringStartersCoordinator.@Nullable Picker picker;

    private final CoordinatorHostStub host = new CoordinatorHostStub() {
        @Override
        public Settings settings() {
            return settings;
        }

        @Override
        public EditorBuffer activeBuffer() {
            return active;
        }

        @Override
        public void forEachBuffer(Consumer<EditorBuffer> action) {
            List.copyOf(buffers).forEach(action);
        }

        @Override
        public void setStatus(@Nullable String message) {
            statuses.add(String.valueOf(message));
        }

        @Override
        public void setError(@Nullable String message) {
            statuses.add(String.valueOf(message));
        }

        @Override
        public void promptText(String title, String label, String initial, Consumer<String> onAccept) {
            prompts.add(label);
            if (typedVersion != null) {
                onAccept.accept(typedVersion);
            }
        }
    };

    private final List<String> prompts = new CopyOnWriteArrayList<>();
    private @Nullable String typedVersion;

    private record Review(
            Path file, String before, String after, String why, CompletableFuture<ProposalPane.Decision> decided) {}

    private final List<Review> reviews = new CopyOnWriteArrayList<>();
    private final List<Path> opened = new CopyOnWriteArrayList<>();

    private final SpringStartersCoordinator.Ops ops = new SpringStartersCoordinator.Ops() {
        @Override
        public KeymapManager keymap() {
            return new KeymapManager();
        }

        @Override
        public void openPath(Path file) {
            opened.add(file);
            if (buffers.stream().noneMatch(b -> file.equals(b.getPath()))) {
                EditorBuffer b = new EditorBuffer();
                b.setPath(file);
                try {
                    b.replaceWholeDocument(Files.readString(file));
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
                buffers.add(b);
            }
        }

        @Override
        public void whenLoaded(Path file, Runnable action) {
            action.run();
        }

        @Override
        public void reviewEdit(
                Path file, String before, String after, String why, CompletableFuture<ProposalPane.Decision> decided) {
            reviews.add(new Review(file, before, after, why, decided));
        }
    };

    private SpringStartersCoordinator coordinator;
    private SpringInitializrCoordinator.@Nullable Response dependenciesAnswer;

    @BeforeEach
    void setUp() throws Exception {
        SpringInitializrCoordinator.forgetMetadataForTest();
        String metadata = resource("spring-initializr-metadata.json");
        String dependencies = resource("spring-initializr-dependencies.json");
        FxTestSupport.runOnFx(() -> {
            SpringInitializrCoordinator initializr = new SpringInitializrCoordinator(
                    host,
                    new SpringInitializrCoordinator.Ops() {
                        @Override
                        public @Nullable Path projectRoot() {
                            return work;
                        }

                        @Override
                        public KeymapManager keymap() {
                            return new KeymapManager();
                        }

                        @Override
                        public void openProject(
                                Path root,
                                String name,
                                com.editora.maven.GeneratedProject.@Nullable MainClass main,
                                com.editora.build.BuildTool tool) {}

                        @Override
                        public boolean projectsEnabled() {
                            return true;
                        }

                        @Override
                        public void openPath(Path file) {}

                        @Override
                        public void refreshProjectTree() {}
                    },
                    Runnable::run);
            initializr.setFetcherForTest((uri, accept, max) -> {
                asked.add(uri);
                if (uri.getPath().endsWith("/metadata/client")) {
                    return new SpringInitializrCoordinator.Response(200, metadata.getBytes(StandardCharsets.UTF_8));
                }
                assertEquals("/dependencies", uri.getPath());
                return dependenciesAnswer != null
                        ? dependenciesAnswer
                        : new SpringInitializrCoordinator.Response(200, dependencies.getBytes(StandardCharsets.UTF_8));
            });
            coordinator = new SpringStartersCoordinator(host, ops, initializr, Runnable::run);
        });
    }

    @AfterEach
    void tearDown() {
        SpringInitializrCoordinator.forgetMetadataForTest();
    }

    private static String resource(String name) throws IOException {
        try (InputStream in = SpringInitializr.class.getResourceAsStream("/com/editora/build/" + name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static <T> T fx(java.util.concurrent.Callable<T> task) {
        try {
            return FxTestSupport.callOnFx(task);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** A Spring Boot project from start.spring.io with Spring Web; the active file is its application class. */
    private Path shop() throws Exception {
        Path root = work.resolve("shop");
        Path pom = root.resolve("pom.xml");
        Files.createDirectories(root.resolve("src/main/java/com/example/shop"));
        Files.writeString(pom, resource("spring-starters-pom.xml.txt"));
        Path app = root.resolve("src/main/java/com/example/shop/ShopApplication.java");
        Files.writeString(app, "package com.example.shop;\n");
        FxTestSupport.runOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setPath(app);
            buffers.add(b);
            active = b;
        });
        return pom;
    }

    private SpringStartersCoordinator.Picker openPicker() throws Exception {
        FxTestSupport.runOnFx(coordinator::addStarters);
        Await.until(() -> coordinator.picker != null, "the picker built: " + statuses);
        picker = coordinator.picker;
        return picker;
    }

    private static List<String> listed(SpringStartersCoordinator.Picker p) throws Exception {
        return FxTestSupport.callOnFx(
                () -> p.view.listed().stream().map(SpringInitializr.Starter::id).toList());
    }

    private EditorBuffer bufferOf(Path file) {
        return buffers.stream()
                .filter(b -> file.equals(b.getPath()))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void theStartersChosenGoIntoTheBuildAfterTheDiffIsAccepted() throws Exception {
        Path pom = shop();
        SpringStartersCoordinator.Picker p = openPicker();
        assertEquals(List.of(pom), opened, "the build above the active file, opened");
        assertEquals(
                URI.create("https://start.spring.io/dependencies?bootVersion=4.2.0"),
                asked.get(asked.size() - 1),
                "the build's own Spring Boot version");
        assertTrue(
                listed(p).containsAll(List.of("web", "lombok", "actuator", "data-jpa")),
                listed(p).toString());
        assertFalse(listed(p).contains("devtools"), "not in Initializr's answer for 4.2.0: not offered");
        assertEquals(List.of("web"), List.copyOf(p.present), "Spring Web is in the build already");
        assertFalse(fx(() -> p.valid.get()), "nothing chosen yet");

        FxTestSupport.runOnFx(() -> p.search.setText("actuator"));
        assertEquals(List.of("actuator"), listed(p));
        FxTestSupport.runOnFx(() -> {
            p.chosen.add("actuator");
            p.chosen.add("lombok");
            p.search.setText("");
        });
        FxTestSupport.runOnFx(() -> p.accept.run());

        assertEquals(1, reviews.size(), "a diff to look at first");
        Review r = reviews.get(0);
        assertEquals(pom, r.file());
        assertTrue(r.after().contains("<artifactId>spring-boot-starter-actuator</artifactId>"), r.after());
        assertTrue(r.after().contains("<artifactId>lombok</artifactId>\n\t\t\t<optional>true</optional>"), r.after());
        assertEquals(bufferOf(pom).text(), r.before(), "nothing in the build yet");
        assertTrue(r.why().contains("4.2.0"), r.why());
        assertTrue(
                r.after().contains("<artifactId>maven-compiler-plugin</artifactId>"),
                "Lombok in the compiler's processor paths: " + r.after());
        assertTrue(r.why().endsWith(tr("springBoot.starters.processorPaths")), "and the diff says why: " + r.why());

        r.decided().complete(new ProposalPane.Decision(true, false, ""));
        Await.until(() -> fx(() -> bufferOf(pom).text()).equals(r.after()), "the change in the build's buffer");
        assertTrue(statuses.contains(tr("springBoot.starters.added", "pom.xml")), statuses.toString());
        assertEquals(resource("spring-starters-pom.xml.txt"), Files.readString(pom), "on disk once saved, not before");
    }

    private static void press(javafx.scene.Node on, javafx.scene.input.KeyCode code) {
        on.fireEvent(new javafx.scene.input.KeyEvent(
                javafx.scene.input.KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }

    /**
     * Release review RUN-8: Add Starters kept the old flat list. Enter in the search went to the form (with nothing
     * ticked it did nothing), Down did not reach the list, and there were no categories or chips.
     */
    @Test
    void theStartersPickerIsNewProjectsWithTheBuildsStartersTicked() throws Exception {
        shop();
        SpringStartersCoordinator.Picker p = openPicker();
        assertTrue(
                fx(() -> p.view.list.getItems().stream().anyMatch(SpringStarterPicker.Row::header)),
                "grouped under their categories");
        FxTestSupport.runOnFx(() -> {
            p.search.setText("actuator");
            press(p.search, javafx.scene.input.KeyCode.ENTER);
        });
        assertEquals(List.of("actuator"), List.copyOf(p.chosen), "Enter in the search picks the match");
        assertTrue(fx(() -> p.valid.get()), "Review Changes is on");
        assertTrue(fx(() -> p.view.chips.isVisible()), "the pick shown as a chip");

        FxTestSupport.runOnFx(() -> {
            p.view.toggle("web");
            p.search.setText("");
        });
        assertFalse(p.chosen.contains("web"), "in the build already: not picked again");
        assertEquals(List.of("web"), List.copyOf(p.present));
    }

    @Test
    void aRejectedOrStaleChangeLeavesTheBuildAlone() throws Exception {
        Path pom = shop();
        SpringStartersCoordinator.Picker p = openPicker();
        FxTestSupport.runOnFx(() -> {
            p.chosen.add("actuator");
            p.accept.run();
        });
        String before = fx(() -> bufferOf(pom).text());
        reviews.get(0).decided().complete(new ProposalPane.Decision(false, false, ""));
        FxTestSupport.runOnFx(() -> {});
        assertEquals(before, fx(() -> bufferOf(pom).text()), "rejected: as it was");

        FxTestSupport.runOnFx(() -> p.accept.run());
        FxTestSupport.runOnFx(() -> bufferOf(pom).replaceWholeDocument(before.replace("shop", "store")));
        reviews.get(1).decided().complete(new ProposalPane.Decision(true, false, ""));
        Await.until(
                () -> statuses.contains(tr("springBoot.starters.changed", "pom.xml")),
                "the change refused: " + statuses);
        assertFalse(fx(() -> bufferOf(pom).text()).contains("actuator"), "the user's edit stays, and nothing more");
    }

    /**
     * Release review RUN-2: start.spring.io serves Spring Boot 4 only, so a Boot 3 build (the bundled sample's) gets
     * a card that says what it serves and what to do, not Initializr's raw words cut off in the status line.
     */
    @Test
    void aBootVersionInitializrDoesNotServeGetsACardThatSaysWhatItServes() throws Exception {
        shop();
        dependenciesAnswer = new SpringInitializrCoordinator.Response(
                400,
                ("{\"status\":400,\"message\":\"Invalid Spring Boot version '4.2.0', Spring Boot compatibility range"
                                + " is >=5.0.0\"}")
                        .getBytes(StandardCharsets.UTF_8));
        FxTestSupport.runOnFx(coordinator::addStarters);
        Await.until(() -> coordinator.notice != null, "the card: " + statuses);
        assertEquals(
                tr(
                        "dialog.springStarters.unsupported",
                        "start.spring.io",
                        "4.2.0",
                        tr("springBoot.starters.orLater", "5.0.0")),
                coordinator.notice);
        assertTrue(statuses.stream().noneMatch(s -> s.contains("compatibility range")), statuses.toString());
        assertNull(coordinator.picker);
    }

    @Test
    void initializrsRangeIsReadFromItsMessage() {
        assertEquals(
                ">=4.0.0",
                SpringStartersCoordinator.unsupportedRange(
                        "Invalid Spring Boot version '3.5.3', Spring Boot compatibility range is >=4.0.0"));
        assertEquals(
                "[3.0.0,4.0.0)",
                SpringStartersCoordinator.unsupportedRange(
                        "Invalid Spring Boot version '4.1.0', Spring Boot compatibility range is [3.0.0,4.0.0)"));
        assertNull(SpringStartersCoordinator.unsupportedRange("Unknown dependency 'x'"));
        assertNull(SpringStartersCoordinator.unsupportedRange(null));
    }

    /**
     * Release review RUN-1: a reactor module whose pom does not name the Boot version asks Initializr for the
     * reactor parent's version, not Initializr's default (4.2.0), whose starters a Boot 3 BOM does not manage.
     */
    @Test
    void aReactorModuleAsksForItsParentsBootVersion() throws Exception {
        Path root = work.resolve("reactor");
        Path module = root.resolve("app");
        Files.createDirectories(module.resolve("src/main/java"));
        Files.createDirectories(root.resolve(".git"));
        Files.writeString(
                root.resolve("pom.xml"),
                resource("spring-starters-pom.xml.txt")
                        .replace("<version>4.2.0</version>", "<version>4.1.3</version>")
                        .replace("<artifactId>shop</artifactId>", "<artifactId>reactor</artifactId>"));
        Files.writeString(
                module.resolve("pom.xml"),
                "<project><parent><artifactId>reactor</artifactId></parent><artifactId>app</artifactId>"
                        + "<dependencies><dependency><groupId>org.springframework.boot</groupId>"
                        + "<artifactId>spring-boot-starter</artifactId></dependency></dependencies></project>");
        Path app = module.resolve("src/main/java/App.java");
        Files.writeString(app, "class App {}\n");
        FxTestSupport.runOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setPath(app);
            buffers.add(b);
            active = b;
        });
        SpringStartersCoordinator.Picker p = openPicker();
        assertEquals(List.of(module.resolve("pom.xml")), opened);
        assertEquals(
                URI.create("https://start.spring.io/dependencies?bootVersion=4.1.3"),
                asked.get(asked.size() - 1),
                "the reactor parent's version");
        assertTrue(prompts.isEmpty(), "found, not asked");
        assertNotNull(p);
    }

    /** Release review RUN-1: when nothing names the version, the user is asked; Initializr's default is never used. */
    @Test
    void whenNothingNamesTheVersionTheUserIsAsked() throws Exception {
        Path root = work.resolve("loose");
        Files.createDirectories(root.resolve(".git"));
        Files.writeString(
                root.resolve("pom.xml"),
                "<project><parent><artifactId>company-parent</artifactId><relativePath/></parent>"
                        + "<artifactId>loose</artifactId><dependencies><dependency>"
                        + "<groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter</artifactId>"
                        + "</dependency></dependencies></project>");
        FxTestSupport.runOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setPath(root.resolve("App.java"));
            active = b;
        });
        FxTestSupport.runOnFx(coordinator::addStarters);
        Await.until(() -> !prompts.isEmpty(), "asked: " + statuses);
        FxTestSupport.runOnFx(() -> {});
        assertTrue(asked.stream().noneMatch(u -> u.getPath().equals("/dependencies")), "nothing guessed: " + asked);
        assertNull(coordinator.picker);

        typedVersion = "not a version";
        FxTestSupport.runOnFx(coordinator::addStarters);
        Await.until(
                () -> statuses.contains(tr("springBoot.starters.badVersion", "not a version")), "refused: " + statuses);
        assertTrue(asked.stream().noneMatch(u -> u.getPath().equals("/dependencies")), asked.toString());

        typedVersion = "4.2.0";
        openPicker();
        assertEquals(URI.create("https://start.spring.io/dependencies?bootVersion=4.2.0"), asked.get(asked.size() - 1));
    }

    @Test
    void outsideASpringBootProjectItSaysSo() throws Exception {
        Path plain = work.resolve("plain");
        Files.createDirectories(plain);
        Files.writeString(plain.resolve("pom.xml"), "<project><artifactId>plain</artifactId></project>");
        Files.createDirectories(plain.resolve(".git"));
        FxTestSupport.runOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setPath(plain.resolve("Main.java"));
            active = b;
        });
        FxTestSupport.runOnFx(coordinator::addStarters);
        Await.until(() -> statuses.contains(tr("springBoot.starters.noBuild")), "said: " + statuses);
        assertTrue(opened.isEmpty());
    }

    @Test
    void aModuleOfASpringBootReactorGetsItsOwnPom() throws Exception {
        Path root = work.resolve("reactor");
        Path module = root.resolve("api");
        Files.createDirectories(module.resolve("src"));
        Files.writeString(root.resolve("pom.xml"), resource("spring-starters-pom.xml.txt"));
        Files.writeString(module.resolve("pom.xml"), "<project><artifactId>api</artifactId></project>");
        Files.createDirectories(root.resolve(".git"));
        assertEquals(module.resolve("pom.xml"), SpringStartersCoordinator.buildOf(module.resolve("src/A.java")));
        assertNotNull(SpringStartersCoordinator.buildOf(root));
        assertNull(SpringStartersCoordinator.buildOf(work), "nothing at or above it");
    }
}
