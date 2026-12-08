package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.editora.config.ConfigManager;
import com.editora.config.Settings;
import com.editora.editor.EditorBuffer;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspTestHooks;
import com.editora.lsp.SpringBootServer;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A Spring Boot project's {@code application.properties} and {@code application.yml} go to the Spring Boot server,
 * and only those: not the same names in another framework's project, not in a folder that is not trusted, and not
 * while the server is missing (a {@code .yml} then stays on the YAML server). Whether the project is a Spring Boot
 * one is looked for off the FX thread; until both answers are in, the file is opened on neither server.
 */
@Tag("fx")
class LspCoordinatorSpringBootFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @TempDir
    Path root;

    private LspManager manager;
    private LspCoordinator coordinator;
    private FakeHost host;
    private FakeOps ops;

    private static final class FakeHost extends CoordinatorHostStub {
        final Settings settings = new Settings();
        final List<EditorBuffer> buffers = new ArrayList<>();

        @Override
        public Settings settings() {
            return settings;
        }

        @Override
        public void forEachBuffer(Consumer<EditorBuffer> action) {
            new ArrayList<>(buffers).forEach(action);
        }

        @Nullable
        EditorBuffer active;

        final List<String> opened = new ArrayList<>();

        @Override
        public @Nullable EditorBuffer activeBuffer() {
            return active;
        }

        @Override
        public void openExternalUrl(String url) {
            opened.add(url);
        }
    }

    private static final class FakeOps extends LspOpsStub {
        @Nullable
        ConfigManager config;

        @Override
        public @Nullable ConfigManager config() {
            return config;
        }

        final List<@Nullable String> statusBarLabels = new ArrayList<>();

        @Override
        public void setStatusBarLsp(@Nullable String label) {
            statusBarLabels.add(label);
        }
    }

    @BeforeEach
    void setUp() throws Exception {
        manager = new LspManager((f, d) -> {}, (t, m) -> {});
        LspTestHooks.useFakeSessions(manager);
        manager.configure(true, Map.of("java", "jdtls", SpringBootServer.SERVER_ID, "java -jar spring.jar"));
        host = new FakeHost();
        ops = new FakeOps();
        ops.config = new ConfigManager(root.resolve("config"));
        FxTestSupport.runOnFx(() -> {
            coordinator = new LspCoordinator(host, manager, ops);
            coordinator.setServerAvailableForTest("yaml", true);
            coordinator.setServerAvailableForTest("java", true);
        });
    }

    @AfterEach
    void closeManager() throws Exception {
        FxTestSupport.runOnFx(manager::close);
    }

    /** A project at {@code root/<name>} whose pom is {@code pom}, with {@code file} under its resources. */
    private EditorBuffer configFile(String name, String pom, String file) throws Exception {
        Path project = Files.createDirectories(root.resolve(name));
        Files.writeString(project.resolve("pom.xml"), pom);
        Path f = Files.createDirectories(project.resolve("src/main/resources")).resolve(file);
        Files.writeString(f, "server.port=8080\n");
        return FxTestSupport.callOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setPath(f);
            b.setContent("server.port=8080\n");
            host.buffers.add(b);
            return b;
        });
    }

    private @Nullable String server(EditorBuffer b) throws Exception {
        return FxTestSupport.callOnFx(() -> coordinator.serverIdForBuffer(b));
    }

    /** The server {@code b} settles on once the project's build files have been read. */
    private @Nullable String settled(EditorBuffer b) throws Exception {
        server(b); // starts the look at the project, when it is the question left
        Await.until(() -> fx(() -> coordinator.springBootProjectKnownForTest(b)) != null, "the project looked at");
        return server(b);
    }

    private static <T> T fx(java.util.concurrent.Callable<T> task) {
        try {
            return FxTestSupport.callOnFx(task);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static final String BOOT_POM = "<parent><artifactId>spring-boot-starter-parent</artifactId></parent>";

    @Test
    void aSpringBootProjectsConfigurationFilesGoToTheSpringBootServer() throws Exception {
        EditorBuffer props = configFile("shop", BOOT_POM, "application.properties");
        EditorBuffer yml = configFile("shop", BOOT_POM, "application-dev.yml");
        ops.config.getTrustStore().trust(root);

        assertNull(server(yml), "the server's availability is not known yet: opened on neither");
        FxTestSupport.runOnFx(() -> coordinator.setServerAvailableForTest(SpringBootServer.SERVER_ID, true));
        assertNull(server(yml), "the project is being looked at: still neither");

        assertEquals(SpringBootServer.SERVER_ID, settled(props));
        assertEquals(SpringBootServer.SERVER_ID, settled(yml));
        assertTrue(FxTestSupport.callOnFx(() -> coordinator.isSpringBootConfig(props)));
    }

    /**
     * The status bar names the Spring Boot server for what it serves: over an {@code application.properties} it read
     * "LSP: spring-boot-language-server", its jar's name, where every other server shows a short name.
     */
    @Test
    void theStatusBarNamesTheSpringBootServerSpringBoot() throws Exception {
        EditorBuffer props = configFile("shop", BOOT_POM, "application.properties");
        ops.config.getTrustStore().trust(root);
        FxTestSupport.runOnFx(() -> coordinator.setServerAvailableForTest(SpringBootServer.SERVER_ID, true));
        assertEquals(SpringBootServer.SERVER_ID, settled(props));

        FxTestSupport.runOnFx(() -> {
            host.active = props;
            coordinator.syncBuffer(props);
        });
        Await.until(() -> fx(() -> manager.isManaged(props.getPath())), "opened on the Spring Boot server");
        FxTestSupport.runOnFx(coordinator::updateStatusBar);

        assertEquals(
                "Spring Boot", ops.statusBarLabels.get(ops.statusBarLabels.size() - 1), ops.statusBarLabels.toString());
    }

    @Test
    void theSameNamesInAnotherFrameworksProjectStayWhereTheyWere() throws Exception {
        EditorBuffer props = configFile("quarkus", "<artifactId>quarkus-bom</artifactId>", "application.properties");
        EditorBuffer yml = configFile("quarkus", "<artifactId>quarkus-bom</artifactId>", "application.yml");
        ops.config.getTrustStore().trust(root);
        FxTestSupport.runOnFx(() -> coordinator.setServerAvailableForTest(SpringBootServer.SERVER_ID, true));

        assertNull(settled(props), "a plain .properties file has no server");
        assertEquals("yaml", settled(yml));
        assertFalse(FxTestSupport.callOnFx(() -> coordinator.isSpringBootConfig(yml)));
    }

    @Test
    void aFolderThatIsNotTrustedKeepsItsYamlOnTheYamlServer() throws Exception {
        EditorBuffer yml = configFile("shop", BOOT_POM, "application.yml");
        FxTestSupport.runOnFx(() -> coordinator.setServerAvailableForTest(SpringBootServer.SERVER_ID, true));

        assertEquals("yaml", settled(yml), "the server would build the project's model: trust comes first");
    }

    @Test
    void withTheServerMissingAYamlStaysOnTheYamlServer() throws Exception {
        EditorBuffer yml = configFile("shop", BOOT_POM, "application.yml");
        ops.config.getTrustStore().trust(root);
        FxTestSupport.runOnFx(() -> coordinator.setServerAvailableForTest(SpringBootServer.SERVER_ID, false));

        assertEquals("yaml", server(yml));
        // …while the install offer still knows it for a Spring Boot file
        Await.until(
                () -> Boolean.TRUE.equals(fx(() -> coordinator.isSpringBootConfig(yml))),
                "known as a Spring Boot configuration file");
    }

    @Test
    void switchedOffItIsNeverAsked() throws Exception {
        EditorBuffer yml = configFile("shop", BOOT_POM, "application.yml");
        ops.config.getTrustStore().trust(root);
        host.settings.setSpringBootLspEnabled(false);
        FxTestSupport.runOnFx(() -> coordinator.setServerAvailableForTest(SpringBootServer.SERVER_ID, true));

        assertEquals("yaml", server(yml));
    }

    /** A Java file under {@code root/<name>}, whose pom is {@code pom}. */
    private EditorBuffer javaFile(String name, String pom) throws Exception {
        Path project = Files.createDirectories(root.resolve(name));
        Files.writeString(project.resolve("pom.xml"), pom);
        Path f = Files.createDirectories(project.resolve("src/main/java/shop")).resolve("Shop.java");
        Files.writeString(f, "package shop;\nclass Shop {}\n");
        return FxTestSupport.callOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setPath(f);
            b.setContent("package shop;\nclass Shop {}\n");
            host.buffers.add(b);
            return b;
        });
    }

    /** Syncs {@code b} until the project has been looked at and the root found, then once more. */
    private boolean companionAfterSync(EditorBuffer b) throws Exception {
        Await.until(
                () -> {
                    fx(() -> {
                        coordinator.syncBuffer(b);
                        return null;
                    });
                    return fx(() -> coordinator.springBootProjectKnownForTest(b)) != null
                            && fx(() -> manager.isManaged(b.getPath()));
                },
                "the file opened on jdtls and its project looked at");
        fx(() -> {
            coordinator.syncBuffer(b);
            return null;
        });
        return fx(() -> manager.hasCompanion(b.getPath()));
    }

    @Test
    void aSpringBootProjectsJavaFileGetsTheSpringBootServerBesideJdtls() throws Exception {
        EditorBuffer java = javaFile("shop", BOOT_POM);
        ops.config.getTrustStore().trust(root);
        FxTestSupport.runOnFx(() -> coordinator.setServerAvailableForTest(SpringBootServer.SERVER_ID, true));

        assertTrue(companionAfterSync(java));
        assertEquals("java", server(java), "jdtls stays its server");

        // switched off: the companion goes, jdtls stays
        host.settings.setSpringBootLspEnabled(false);
        FxTestSupport.runOnFx(() -> coordinator.syncBuffer(java));
        assertFalse(fx(() -> manager.hasCompanion(java.getPath())));
        assertTrue(fx(() -> manager.isManaged(java.getPath())));
    }

    @Test
    void aCrashedSpringBootServerReopensBesideJdtlsUntilItsCrashesAreGivenUp() throws Exception {
        EditorBuffer java = javaFile("shop", BOOT_POM);
        ops.config.getTrustStore().trust(root);
        FxTestSupport.runOnFx(() -> coordinator.setServerAvailableForTest(SpringBootServer.SERVER_ID, true));
        assertTrue(companionAfterSync(java));

        // A crash the editor restarts: the Java file is back on a fresh Spring Boot server, with no tab sync.
        FxTestSupport.runOnFx(() -> LspTestHooks.simulateCompanionDeath(manager, java.getPath()));
        Await.until(() -> fx(() -> manager.hasCompanion(java.getPath())), "the companion reopened after its crash");

        // Crashing again and again: given up, and no tab sync forks it again.
        for (int i = 0; i < 12 && fx(() -> manager.hasCompanion(java.getPath())); i++) {
            FxTestSupport.runOnFx(() -> LspTestHooks.simulateCompanionDeath(manager, java.getPath()));
            FxTestSupport.runOnFx(() -> {}); // the crash report, marshaled to the FX thread
            FxTestSupport.runOnFx(() -> {});
        }
        assertFalse(fx(() -> manager.hasCompanion(java.getPath())), "given up after the allowed restarts");
        FxTestSupport.runOnFx(() -> coordinator.syncBuffer(java));
        assertFalse(fx(() -> manager.hasCompanion(java.getPath())), "a tab sync does not fork it again");
        assertTrue(fx(() -> manager.isManaged(java.getPath())), "the file stays on jdtls");
    }

    @Test
    void aModulesConfigurationAndJavaFilesShareOneSpringBootServerOnTheBuildsRoot() throws Exception {
        Path reactor = Files.createDirectories(root.resolve("shop"));
        Files.writeString(
                reactor.resolve("pom.xml"),
                BOOT_POM + "<packaging>pom</packaging><modules><module>app</module></modules>");
        Path app = Files.createDirectories(reactor.resolve("app"));
        Files.writeString(app.resolve("pom.xml"), "<parent><artifactId>shop</artifactId></parent>");
        Path yml = Files.createDirectories(app.resolve("src/main/resources")).resolve("application.yml");
        Files.writeString(yml, "server:\n  port: 8080\n");
        Path java = Files.createDirectories(app.resolve("src/main/java/shop")).resolve("Shop.java");
        Files.writeString(java, "package shop;\nclass Shop {}\n");
        EditorBuffer ymlBuffer = FxTestSupport.callOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setPath(yml);
            return b;
        });
        EditorBuffer javaBuffer = FxTestSupport.callOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setPath(java);
            return b;
        });

        Path expected = reactor.toAbsolutePath().normalize();
        // The root is looked for off the FX thread; asked again once it is known.
        Await.until(
                () -> fx(() -> coordinator.lspRootFor(ymlBuffer, SpringBootServer.SERVER_ID)) != null
                        && fx(() -> coordinator.lspRootFor(javaBuffer, "java")) != null,
                "both roots known");
        assertEquals(expected, fx(() -> coordinator.lspRootFor(ymlBuffer, SpringBootServer.SERVER_ID)));
        assertEquals(
                expected,
                fx(() -> coordinator.lspRootFor(javaBuffer, "java")),
                "the Java file's companion, rooted as jdtls is: the same Spring Boot server");
        assertEquals(expected, SpringBootCoordinator.serverRoot(app, null), "the tool window, Map and live data too");
    }

    @Test
    void anotherProjectsOrAnUntrustedFoldersJavaFileGetsNone() throws Exception {
        EditorBuffer quarkus = javaFile("quarkus", "<artifactId>quarkus-bom</artifactId>");
        EditorBuffer untrusted = javaFile("shop", BOOT_POM);
        ops.config.getTrustStore().trust(root.resolve("quarkus"));
        FxTestSupport.runOnFx(() -> coordinator.setServerAvailableForTest(SpringBootServer.SERVER_ID, true));

        assertFalse(companionAfterSync(quarkus), "not a Spring Boot project");
        assertFalse(companionAfterSync(untrusted), "the server would build the project's model: trust first");
    }

    @Test
    void withTheServerMissingAJavaFileIsNotEvenLookedAt() throws Exception {
        EditorBuffer java = javaFile("shop", BOOT_POM);
        ops.config.getTrustStore().trust(root);
        FxTestSupport.runOnFx(() -> coordinator.setServerAvailableForTest(SpringBootServer.SERVER_ID, false));
        Await.until(
                () -> {
                    fx(() -> {
                        coordinator.syncBuffer(java);
                        return null;
                    });
                    return fx(() -> manager.isManaged(java.getPath()));
                },
                "the file opened on jdtls");

        assertFalse(fx(() -> manager.hasCompanion(java.getPath())));
        assertNull(
                fx(() -> coordinator.springBootProjectKnownForTest(java)),
                "no build file read for a Java file while the server is not installed");
    }

    @Test
    void theSpringBootServersLiveNotesAreDrawnAndAUrlOneOpensTheRunningApp() throws Exception {
        EditorBuffer java = javaFile("shop", BOOT_POM);
        FxTestSupport.runOnFx(() -> host.active = java);
        Path file = java.getPath();
        var url = new com.editora.lsp.SpringBootLenses.Lens(
                1,
                0,
                "http://127.0.0.1:8080/orders",
                com.editora.lsp.SpringBootLenses.Action.OPEN_URL,
                "http://127.0.0.1:8080/orders");
        var wiring = new com.editora.lsp.SpringBootLenses.Lens(
                0, 0, "→ OrderController", com.editora.lsp.SpringBootLenses.Action.HOVER, null);

        FxTestSupport.runOnFx(() -> coordinator.showSpringBootLenses(file, List.of(wiring, url)));
        assertEquals(
                List.of("→ OrderController"),
                fx(() -> java.codeLensesOn(0).stream()
                        .map(EditorBuffer.CodeLens::label)
                        .toList()),
                "drawn with code lenses off: they say what the running app says");
        FxTestSupport.runOnFx(() -> java.activateCodeLens(1));
        assertEquals(List.of("http://127.0.0.1:8080/orders"), host.opened);

        FxTestSupport.runOnFx(() -> coordinator.showSpringBootLenses(file, List.of()));
        assertTrue(
                fx(() -> java.codeLensesOn(0).isEmpty() && java.codeLensesOn(1).isEmpty()), "the app stopped");
    }
}
