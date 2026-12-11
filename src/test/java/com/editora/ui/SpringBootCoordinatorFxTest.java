package com.editora.ui;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import javafx.application.Platform;

import com.editora.config.RunConfiguration;
import com.editora.lsp.FakeLanguageServer;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspTestHooks;
import com.editora.lsp.SpringBootLive;
import com.editora.lsp.SpringBootServer;
import com.editora.lsp.SpringBootStructure;
import com.editora.testkit.Await;
import com.editora.vfs.EmbeddedSftpFixture;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Spring Boot tool window with its coordinator, the Spring Boot server a fake behind a real {@link LspManager}:
 * why there is nothing to show (no Spring Boot project, the server off, missing with Install, an untrusted folder),
 * the project's structure as the server gives it, a row opening its source, and a request mapping becoming an HTTP
 * Client request on the project's own port.
 */
@Tag("fx")
class SpringBootCoordinatorFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @TempDir
    Path work;

    private LspManager manager;
    private List<FakeLanguageServer> fakes;
    private Path project;
    private final FakeOps ops = new FakeOps();
    private final CoordinatorHostStub host = new CoordinatorHostStub() {
        @Override
        public void setStatus(@Nullable String message) {
            statuses.add(message);
        }
    };
    private final List<String> statuses = new CopyOnWriteArrayList<>();
    private SpringBootCoordinator coordinator;
    private SpringBootPanel panel;

    private final class FakeOps implements SpringBootCoordinator.Ops {
        boolean enabled = true;
        boolean missing;
        boolean trusted = true;

        @Nullable
        Path root;

        final List<String> opened = new CopyOnWriteArrayList<>();
        final List<String> requests = new CopyOnWriteArrayList<>();
        volatile @Nullable RunConfiguration runConfig;
        volatile Map<String, String> environment = Map.of();
        final List<String> environmentReads = new CopyOnWriteArrayList<>();

        @Override
        public @Nullable RunConfiguration springBootRunConfig() {
            return runConfig;
        }

        @Override
        public java.util.function.Supplier<Map<String, String>> springBootEnvironment() {
            return () -> {
                environmentReads.add("read");
                return environment;
            };
        }

        @Override
        public LspManager lspManager() {
            return manager;
        }

        @Override
        public boolean serverEnabled() {
            return enabled;
        }

        @Override
        public boolean serverMissing() {
            return missing;
        }

        @Override
        public void installServer() {}

        @Override
        public @Nullable Path projectRoot() {
            return root;
        }

        @Override
        public boolean trusted(Path folder) {
            return trusted;
        }

        @Override
        public void openAt(Path file, int line, int column) {
            opened.add(file + ":" + line + ":" + column);
        }

        @Override
        public boolean addHttpRequest(String request) {
            requests.add(request);
            return false;
        }

        volatile @Nullable Boolean available;

        @Override
        public void setToolWindowAvailable(boolean available) {
            this.available = available;
        }

        @Override
        public boolean isToolWindowOpen() {
            return true;
        }

        @Override
        public void toggleToolWindow() {}

        final java.util.concurrent.atomic.AtomicInteger runs = new java.util.concurrent.atomic.AtomicInteger();

        @Override
        public void runSpringBootApp() {
            runs.incrementAndGet();
        }

        /** The build files edited "in the editor": written here, as a save would. */
        final List<Path> edited = new CopyOnWriteArrayList<>();

        @Override
        public void editInEditor(
                Path file,
                java.util.function.Function<String, @Nullable String> edit,
                java.util.function.Consumer<Boolean> done) {
            try {
                String out = edit.apply(Files.readString(file));
                if (out != null) {
                    Files.writeString(file, out);
                    edited.add(file);
                }
                done.accept(out != null);
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        }
    }

    private static final String WITH_ACTUATOR = "<project><parent><artifactId>spring-boot-starter-parent</artifactId>"
            + "</parent><dependencies><dependency><artifactId>spring-boot-starter-actuator</artifactId></dependency>"
            + "</dependencies></project>";

    private static final String WITHOUT_ACTUATOR = "<project>\n    <parent>\n"
            + "        <artifactId>spring-boot-starter-parent</artifactId>\n    </parent>\n    <dependencies>\n"
            + "        <dependency>\n            <groupId>org.springframework.boot</groupId>\n"
            + "            <artifactId>spring-boot-starter-web</artifactId>\n        </dependency>\n"
            + "    </dependencies>\n</project>\n";

    /** The pid the fake server lists the app under. */
    private volatile long appPid = 4242;

    private static JsonObject liveFixture() throws Exception {
        try (InputStream in = LspTestHooks.class.getResourceAsStream("spring-boot-live.json")) {
            return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8))
                    .getAsJsonObject();
        }
    }

    private static Object structure() throws Exception {
        try (InputStream in = LspTestHooks.class.getResourceAsStream("spring-boot-structure.json")) {
            return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    @BeforeEach
    void setUp() throws Exception {
        project = Files.createDirectories(work.resolve("greeting"));
        Files.writeString(project.resolve("pom.xml"), WITH_ACTUATOR);
        Path resources = Files.createDirectories(project.resolve("src/main/resources"));
        Files.writeString(resources.resolve("application.properties"), "server.port=9000\n");
        ops.root = project;
        Object answer = structure();
        JsonObject live = liveFixture();
        manager = new LspManager((f, d) -> {}, (t, m) -> {});
        fakes = LspTestHooks.useFakeSessions(
                manager,
                new org.eclipse.lsp4j.ServerCapabilities(),
                fake -> fake.executeCommandHandler = p -> switch (p.getCommand()) {
                    case SpringBootLive.LIST ->
                        JsonParser.parseString("[{\"processKey\":\"" + appPid + "\",\"label\":\"greeting\"}]");
                    case SpringBootLive.CONNECT, SpringBootLive.DISCONNECT -> null;
                    case SpringBootLive.GET ->
                        live.get(((JsonObject) p.getArguments().get(0))
                                .get("endpoint")
                                .getAsString());
                    default -> answer;
                });
        manager.configure(true, Map.of(SpringBootServer.SERVER_ID, "java -jar spring.jar"));
        FxTestSupport.runOnFx(() -> {
            coordinator = new SpringBootCoordinator(host, ops, Runnable::run, (delay, task) -> Platform.runLater(task));
        });
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTestSupport.runOnFx(manager::close);
    }

    /**
     * CI, 2026-12-11 (GitRemoteCloneFxTest): a remote project's window closed while its Spring Boot check ran, and
     * the closed SFTP file system's UncheckedIOException ended the check's thread as an uncaught exception.
     */
    @Test
    void aRemoteProjectWhoseConnectionClosedIsNotOneRatherThanAnUncaughtException() throws Exception {
        Path remote;
        try (EmbeddedSftpFixture sftp = EmbeddedSftpFixture.start(Files.createDirectories(work.resolve("sftp")))) {
            Files.createDirectories(sftp.serverPath("app"));
            remote = sftp.remotePath("app");
        } // closes the connection, and the file system the path is on with it
        ops.root = remote;
        ops.available = null;
        FxTestSupport.runOnFx(() -> coordinator.refreshAvailability()); // the check runs inline here
        Await.until(() -> ops.available != null, "the availability answered");
        assertEquals(Boolean.FALSE, ops.available);
    }

    private static <T> T fx(java.util.concurrent.Callable<T> task) {
        try {
            return FxTestSupport.callOnFx(task);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Shows the tool window (which asks for the structure) and waits for what it settles on. */
    private void show() throws Exception {
        FxTestSupport.runOnFx(() -> panel = (SpringBootPanel) coordinator.panel());
        Await.until(
                () -> {
                    String m = fx(() -> panel.messageForTest());
                    return m == null || !m.equals(tr("springBoot.loading"));
                },
                "the tool window settled");
    }

    @Test
    void theProjectsStructureIsShownAndARowOpensItsSource() throws Exception {
        show();
        Await.until(() -> !fx(() -> panel.rowsForTest()).isEmpty(), "the tree shown");
        List<String> rows = FxTestSupport.callOnFx(() -> panel.rowsForTest());
        assertTrue(rows.contains("@/greeting -- GET") && rows.contains("c.e.g.GreetingService"), rows.toString());
        assertEquals(
                SpringBootStructure.COMMAND,
                fakes.get(0).executedCommands.get(0).getCommand());

        SpringBootStructure.Node mapping = SpringBootStructure.parse(structure())
                .get(0)
                .children()
                .get(0)
                .children()
                .get(0)
                .children()
                .get(0);
        FxTestSupport.runOnFx(() -> coordinator.open(mapping));
        assertEquals(
                List.of(mapping.file() + ":" + (mapping.line() + 1) + ":" + (mapping.character() + 1)), ops.opened);

        FxTestSupport.runOnFx(() -> coordinator.createHttpRequest(mapping));
        Await.until(() -> !ops.requests.isEmpty(), "the request added");
        assertEquals(List.of("GET http://localhost:9000/greeting"), ops.requests, "the project's own server.port");
    }

    private String settledMessage() throws Exception {
        show();
        return FxTestSupport.callOnFx(() -> panel.messageForTest());
    }

    @Test
    void anIndexUpdateKeepsTheTreeItsFoldingAndSelectionUntilTheNewAnswerComes() throws Exception {
        show();
        Await.until(() -> !fx(() -> panel.rowsForTest()).isEmpty(), "the tree shown");
        SpringBootStructure.Node pkg =
                SpringBootStructure.parse(structure()).get(0).children().get(0);
        String unfolded = pkg.children().get(2).text(); // a group: folded until the user unfolds it
        String folded = pkg.children().get(0).text();
        FxTestSupport.runOnFx(() -> panel.selectForTest(unfolded, true));
        List<String> before = fx(() -> panel.rowsForTest());
        FakeLanguageServer fake = fakes.get(0);
        int asked = fake.executedCommands.size();

        java.util.concurrent.CompletableFuture<Object> answer = new java.util.concurrent.CompletableFuture<>();
        fake.executeCommandPending = answer;
        // A save sends a burst of updates: one question follows them.
        FxTestSupport.runOnFx(() -> {
            coordinator.indexUpdated(java.util.Set.of("greeting"));
            coordinator.indexUpdated(java.util.Set.of("greeting"));
            coordinator.indexUpdated(java.util.Set.of("greeting"));
        });
        Await.until(() -> fake.executedCommands.size() > asked, "the structure asked again");
        assertEquals(null, fx(() -> panel.messageForTest()), "the tree stays while the answer is awaited");
        assertEquals(before, fx(() -> panel.rowsForTest()));

        fake.executeCommandPending = null;
        answer.complete(structure());
        FxTestSupport.runOnFx(() -> {}); // after the gathered updates are passed on
        Await.until(() -> fx(() -> panel.rowsForTest()).equals(before), "the same rows, folded as left");
        assertEquals(unfolded, fx(() -> panel.selectedForTest()), "the selection kept");
        assertTrue(fx(() -> panel.rowsForTest()).contains(folded));
        assertEquals(asked + 1, fake.executedCommands.size(), "one question for the burst");
    }

    @Test
    void withoutASpringBootProjectItSaysSo() throws Exception {
        Files.writeString(project.resolve("pom.xml"), "<artifactId>quarkus-bom</artifactId>");
        assertEquals(tr("springBoot.noProject"), settledMessage());
    }

    @Test
    void switchedOffItSaysWhereToTurnItOn() throws Exception {
        ops.enabled = false;
        assertEquals(tr("springBoot.disabled"), settledMessage());
        assertTrue(fakes.isEmpty(), "no server started");
    }

    @Test
    void missingItOffersInstall() throws Exception {
        ops.missing = true;
        assertEquals(tr("springBoot.missing"), settledMessage());
        assertTrue(FxTestSupport.callOnFx(() -> panel.installOfferedForTest()));
    }

    @Test
    void inAnUntrustedFolderNoServerStarts() throws Exception {
        ops.trusted = false;
        assertEquals(tr("springBoot.untrusted"), settledMessage());
        assertTrue(fakes.isEmpty(), "the server would read the project's build");
    }

    @Test
    void convertingNeedsASpringBootConfigurationFile() throws Exception {
        FxTestSupport.runOnFx(() -> coordinator.convert(true));
        assertEquals(tr("status.springBoot.notProperties"), statuses.get(statuses.size() - 1));
        assertEquals("application-dev.yml", SpringBootCoordinator.convertedName("application-dev.properties", true));
        assertEquals("application.properties", SpringBootCoordinator.convertedName("application.yaml", false));
        List<String> none = new ArrayList<>();
        assertEquals(none, ops.requests);
    }

    @Test
    void theRunningAppTabOffersToRunTheAppWhileNoneRuns() throws Exception {
        show();
        assertTrue(fx(() -> panel.live().runOfferedForTest()), "nothing runs yet: Run Spring Boot App");
        FxTestSupport.runOnFx(() -> panel.live().runAppForTest());
        assertEquals(1, ops.runs.get());

        FxTestSupport.runOnFx(() -> coordinator.appStarted(project, 4242));
        Await.until(() -> !fx(() -> panel.live().runOfferedForTest()), "not offered while it runs");
        Await.until(() -> !fx(() -> panel.live().rowsForTest()).isEmpty(), "connected");
        assertTrue(!fx(() -> panel.live().runOfferedForTest()));

        FxTestSupport.runOnFx(() -> coordinator.appStopped(4242));
        assertTrue(fx(() -> panel.live().runOfferedForTest()), "offered again once it ended");
    }

    @Test
    void theAppStartedFromARunConfigurationShowsItsLiveMappingsAndBeansUntilItStops() throws Exception {
        show();
        FxTestSupport.runOnFx(() -> coordinator.appStarted(project, 4242));
        Await.until(
                () -> fx(() -> panel.live().rowsForTest()).stream().anyMatch(r -> r.startsWith("GET /greeting")),
                "the running app's mappings");
        assertEquals(
                tr("springBoot.live.connected", "greeting", "4242"),
                fx(() -> panel.live().statusForTest()));
        List<String> commands = fakes.get(0).executedCommands.stream()
                .map(org.eclipse.lsp4j.ExecuteCommandParams::getCommand)
                .toList();
        assertTrue(
                commands.indexOf(SpringBootLive.LIST) < commands.indexOf(SpringBootLive.CONNECT),
                "found among the JVMs, then connected: " + commands);

        // a mapping becomes a request on the project's port
        FxTestSupport.runOnFx(() -> panel.live().selectForTest(SpringBootLive.Endpoint.MAPPINGS, 0));
        FxTestSupport.runOnFx(() -> panel.live().httpRequestSelected());
        Await.until(() -> !ops.requests.isEmpty(), "the request added");
        assertEquals(List.of("GET http://localhost:9000/greeting"), ops.requests);

        FxTestSupport.runOnFx(() -> panel.live().selectForTest(SpringBootLive.Endpoint.BEANS, -1));
        Await.until(
                () -> fx(() -> panel.live().rowsForTest()).stream().noneMatch(r -> r.startsWith("GET ")), "the beans");

        FxTestSupport.runOnFx(() -> coordinator.appStopped(4242));
        assertEquals(
                tr("springBoot.live.ended", "greeting", "4242"),
                fx(() -> panel.live().statusForTest()));
        Await.until(
                () -> fakes.get(0).executedCommands.stream()
                        .anyMatch(c -> c.getCommand().equals(SpringBootLive.DISCONNECT)),
                "the server lets it go");
    }

    @Test
    void requestsGoToThePortTheRunningAppSaidItTookNotTheConfiguredOne() throws Exception {
        show();
        FxTestSupport.runOnFx(() -> coordinator.appStarted(project, 4242));
        Await.until(
                () -> fx(() -> panel.live().rowsForTest()).stream().anyMatch(r -> r.startsWith("GET /greeting")),
                "the running app's mappings");
        FxTestSupport.runOnFx(() -> coordinator.appPort(1, 7777)); // another process: not this app's port
        FxTestSupport.runOnFx(() -> coordinator.appPort(4242, 9191)); // say, --server.port=9191 or a profile's file
        SpringBootStructure.Mapping greeting = SpringBootStructure.Mapping.parse("@/greeting -- GET");
        assertNotNull(greeting);

        FxTestSupport.runOnFx(() -> panel.live().selectForTest(SpringBootLive.Endpoint.MAPPINGS, 0));
        FxTestSupport.runOnFx(() -> panel.live().httpRequestSelected());
        Await.until(() -> ops.requests.size() == 1, "the live mapping's request");
        FxTestSupport.runOnFx(() -> coordinator.createHttpRequest(greeting, project)); // the gutter's, the tree's
        Await.until(() -> ops.requests.size() == 2, "the structure's request");
        assertEquals(
                List.of("GET http://localhost:9191/greeting", "GET http://localhost:9191/greeting"),
                ops.requests,
                "the app's own port, while it runs");

        FxTestSupport.runOnFx(() -> coordinator.appStopped(4242));
        FxTestSupport.runOnFx(() -> coordinator.createHttpRequest(greeting, project));
        Await.until(() -> ops.requests.size() == 3, "the request once it ended");
        assertEquals("GET http://localhost:9000/greeting", ops.requests.get(2), "the configured port again");
    }

    @Test
    void withNoAppRunningRequestsGoToThePortItsRunConfigurationWouldGiveIt() throws Exception {
        Files.writeString(project.resolve("src/main/resources/application-dev.properties"), "server.port=9100\n");
        show();
        SpringBootStructure.Mapping greeting = SpringBootStructure.Mapping.parse("@/greeting -- GET");
        assertNotNull(greeting);

        ops.runConfig = springBoot("dev", "");
        FxTestSupport.runOnFx(() -> coordinator.createHttpRequest(greeting, project));
        Await.until(() -> ops.requests.size() == 1, "the request with the dev profile");
        assertEquals("GET http://localhost:9100/greeting", ops.requests.get(0), "the dev profile's file");

        ops.runConfig = springBoot("dev", "--server.port=9191");
        FxTestSupport.runOnFx(() -> coordinator.createHttpRequest(greeting, project));
        Await.until(() -> ops.requests.size() == 2, "the request with --server.port");
        assertEquals("GET http://localhost:9191/greeting", ops.requests.get(1), "the configuration's own port");
    }

    private static RunConfiguration springBoot(String profiles, String args) {
        return new RunConfiguration(
                "App",
                com.editora.run.ScriptRunCommand.SPRING_BOOT,
                profiles,
                "greeting.App",
                "",
                args,
                "",
                "",
                "",
                "");
    }

    @Test
    void aProfilesPlaceholderTakesItsValueFromTheEnvironmentWhereTheAppRuns() throws Exception {
        Files.writeString(
                project.resolve("src/main/resources/application-remote.properties"), "server.port=${PORT:9400}\n");
        show();
        SpringBootStructure.Mapping greeting = SpringBootStructure.Mapping.parse("@/greeting -- GET");
        assertNotNull(greeting);
        ops.runConfig = springBoot("", "");
        ops.environment = Map.of("SPRING_PROFILES_ACTIVE", "remote", "PORT", "9300"); // the run host's, say

        FxTestSupport.runOnFx(() -> coordinator.createHttpRequest(greeting, project));
        Await.until(() -> ops.requests.size() == 1, "the request");
        assertEquals(
                "GET http://localhost:9300/greeting",
                ops.requests.get(0),
                "the host's profile, and its PORT for that profile's placeholder");
        assertEquals(List.of("read"), ops.environmentReads, "read once, by the background task: it may run a command");

        ops.environment = Map.of("SPRING_PROFILES_ACTIVE", "remote"); // a host with no PORT
        FxTestSupport.runOnFx(() -> coordinator.createHttpRequest(greeting, project));
        Await.until(() -> ops.requests.size() == 2, "the request");
        assertEquals("GET http://localhost:9400/greeting", ops.requests.get(1), "the placeholder's default");
    }

    @Test
    void anAppTheServerNeverFindsIsSaidSoAndNoOtherProcessIsConnected() throws Exception {
        appPid = 1; // the server lists another JVM only
        show();
        FxTestSupport.runOnFx(() -> coordinator.appStarted(project, 4242));
        Await.until(
                () -> fx(() -> panel.live().statusForTest())
                        .equals(tr("springBoot.live.failed", "4242", tr("springBoot.live.notFound"))),
                "given up after its tries");
        assertTrue(
                fakes.get(0).executedCommands.stream()
                        .noneMatch(c -> c.getCommand().equals(SpringBootLive.CONNECT)),
                "never connects to a process it was not asked for");
    }

    @Test
    void withTheServerOffTheRunningAppTabSaysSo() throws Exception {
        show();
        ops.enabled = false;
        FxTestSupport.runOnFx(() -> coordinator.appStarted(project, 4242));
        assertEquals(tr("springBoot.disabled"), fx(() -> panel.live().statusForTest()));
    }

    @Test
    void aTabFirstShownAfterTheAppStartedSaysWhatBecameOfIt() throws Exception {
        ops.enabled = false; // the connect is never tried
        FxTestSupport.runOnFx(() -> coordinator.appStarted(project, 4242));
        show();
        assertEquals(tr("springBoot.disabled"), fx(() -> panel.live().statusForTest()), "not \"connecting\" forever");
    }

    @Test
    void aTabFirstShownAfterTheConnectGaveUpSaysSo() throws Exception {
        appPid = 1; // the server lists another JVM only
        FxTestSupport.runOnFx(() -> coordinator.appStarted(project, 4242));
        String failed = tr("springBoot.live.failed", "4242", tr("springBoot.live.notFound"));
        Await.until(() -> !fakes.isEmpty() && lists() >= SpringBootCoordinator.LIVE_TRIES, "every try made");
        FxTestSupport.runOnFx(() -> {}); // the last answer, marshaled to the FX thread
        show();
        assertEquals(failed, fx(() -> panel.live().statusForTest()));
    }

    @Test
    void refreshWhileConnectingStartsOverRatherThanBesideTheLookUnderWay() throws Exception {
        appPid = 1; // never found: each look asks again later
        var queued = new java.util.concurrent.CopyOnWriteArrayList<Runnable>();
        FxTestSupport.runOnFx(() ->
                coordinator = new SpringBootCoordinator(host, ops, Runnable::run, (delay, task) -> queued.add(task)));
        show();
        FxTestSupport.runOnFx(() -> coordinator.appStarted(project, 4242));
        Await.until(() -> queued.size() == 1, "the first look asked, and will ask again");
        FxTestSupport.runOnFx(() -> panel.live().refreshForTest());
        Await.until(() -> queued.size() == 2, "Refresh's look asked, and will ask again");

        long before = lists();
        for (Runnable task : List.copyOf(queued)) {
            FxTestSupport.runOnFx(task);
        }
        Await.until(() -> queued.size() == 3, "the current look asked again");
        assertEquals(before + 1, lists(), "the earlier look stopped: one asks, not two");
    }

    private long lists() {
        return fakes.get(0).executedCommands.stream()
                .filter(c -> c.getCommand().equals(SpringBootLive.LIST))
                .count();
    }

    @Test
    void anAggregatorWhoseModuleIsASpringBootAppGetsTheToolWindow() throws Exception {
        Path aggregator = Files.createDirectories(work.resolve("platform"));
        Files.writeString(aggregator.resolve("pom.xml"), "<packaging>pom</packaging><modules><module>api</module>");
        Path api = Files.createDirectories(aggregator.resolve("api"));
        Files.writeString(api.resolve("pom.xml"), "<artifactId>spring-boot-starter-web</artifactId>");
        ops.root = aggregator;
        FxTestSupport.runOnFx(() -> coordinator.refreshAvailability());
        Await.until(() -> ops.available != null, "looked at");
        assertTrue(ops.available, "its module is a Spring Boot app");
    }

    @Test
    void anAppWithoutTheActuatorSaysSoInTheTabAfterAFewTriesAndOffersToAddIt() throws Exception {
        Files.writeString(project.resolve("pom.xml"), WITHOUT_ACTUATOR);
        appPid = 1; // the server never finds it: no actuator, no live data
        show();
        FxTestSupport.runOnFx(() -> coordinator.appStarted(project, 4242));
        String noActuator = tr("springBoot.live.noActuator", "greeting", "4242");
        Await.until(() -> !fakes.isEmpty() && lists() >= SpringBootCoordinator.NO_ACTUATOR_TRIES, "the few tries made");
        FxTestSupport.runOnFx(() -> {}); // the last answer, marshaled to the FX thread
        FxTestSupport.runOnFx(() -> {});
        assertEquals(SpringBootCoordinator.NO_ACTUATOR_TRIES, lists(), "a few tries, not a minute of them");
        assertEquals(noActuator, fx(() -> panel.live().statusForTest()), "said in the tab, not a raw error");
        assertTrue(fx(() -> panel.live().actuatorOfferedForTest()));

        // the app ends: the tab says so, and still offers the actuator the next run needs
        FxTestSupport.runOnFx(() -> coordinator.appStopped(4242));
        assertEquals(
                tr("springBoot.live.ended", "greeting", "4242"),
                fx(() -> panel.live().statusForTest()));
        assertTrue(fx(() -> panel.live().actuatorOfferedForTest()));

        FxTestSupport.runOnFx(() -> panel.live().addActuatorForTest());
        Await.until(() -> !ops.edited.isEmpty(), "the pom edited");
        String pom = Files.readString(project.resolve("pom.xml"));
        assertTrue(
                pom.contains(
                        "            <artifactId>spring-boot-starter-actuator</artifactId>\n        </dependency>\n"
                                + "    </dependencies>"),
                pom);
        Await.until(
                () -> fx(() -> panel.live().statusForTest()).equals(tr("springBoot.live.actuatorAdded", "pom.xml")),
                "said what was added");
        assertTrue(!fx(() -> panel.live().actuatorOfferedForTest()), "offered once");
    }

    @Test
    void addActuatorGivesTheLineToAddWhenTheBuildHasNoPlaceForIt() throws Exception {
        // A Gradle build with no top-level dependencies block: the line to add, nothing edited.
        Files.delete(project.resolve("pom.xml"));
        Files.writeString(
                project.resolve("build.gradle"), "plugins { id 'org.springframework.boot' version '4.0.0' }\n");
        appPid = 1;
        show();
        FxTestSupport.runOnFx(() -> coordinator.appStarted(project, 4242));
        Await.until(() -> fx(() -> panel.live().actuatorOfferedForTest()), "the actuator offered");
        FxTestSupport.runOnFx(() -> panel.live().addActuatorForTest());
        String gradle = tr(
                "springBoot.live.actuatorManual",
                "build.gradle",
                "implementation 'org.springframework.boot:spring-boot-starter-actuator'");
        Await.until(() -> fx(() -> panel.live().statusForTest()).equals(gradle), "the Gradle line given");
        assertTrue(ops.edited.isEmpty());

        // No build file at all: Maven's line.
        Files.delete(project.resolve("build.gradle"));
        FxTestSupport.runOnFx(() -> panel.live().addActuatorForTest());
        String maven = tr(
                "springBoot.live.actuatorManual", "pom.xml", com.editora.build.SpringBootRun.actuatorLine("pom.xml"));
        Await.until(() -> fx(() -> panel.live().statusForTest()).equals(maven), "the pom's line given");
        assertTrue(ops.edited.isEmpty());
    }

    @Test
    void theLastTryOfTheConnectKeepsWhatAddActuatorAnswered() throws Exception {
        // The tries that look for an app without the actuator run out after Add actuator has answered: the answer
        // (the line to add) stays on the tab rather than "no actuator" again. It was overwritten, and the line lost.
        Files.delete(project.resolve("pom.xml"));
        Files.writeString(
                project.resolve("build.gradle"), "plugins { id 'org.springframework.boot' version '4.0.0' }\n");
        appPid = 1; // never found
        var queued = new CopyOnWriteArrayList<Runnable>();
        FxTestSupport.runOnFx(() ->
                coordinator = new SpringBootCoordinator(host, ops, Runnable::run, (delay, task) -> queued.add(task)));
        show();
        FxTestSupport.runOnFx(() -> coordinator.appStarted(project, 4242));
        Await.until(() -> queued.size() == 1, "the first try made, and another asked for");
        assertTrue(fx(() -> panel.live().actuatorOfferedForTest()));

        FxTestSupport.runOnFx(() -> panel.live().addActuatorForTest());
        String gradle = tr(
                "springBoot.live.actuatorManual",
                "build.gradle",
                "implementation 'org.springframework.boot:spring-boot-starter-actuator'");
        Await.until(() -> fx(() -> panel.live().statusForTest()).equals(gradle), "the Gradle line given");

        for (int i = 1; i < SpringBootCoordinator.NO_ACTUATOR_TRIES - 1; i++) {
            FxTestSupport.runOnFx(queued.get(i - 1));
            int asked = i + 1;
            Await.until(() -> queued.size() == asked, "try " + asked + " made");
        }
        // The last try's answer is held, and given back once the try is made: its "not found" lands after the answer.
        var held = new java.util.concurrent.CompletableFuture<Object>();
        fakes.get(0).executeCommandPending = held;
        FxTestSupport.runOnFx(queued.get(queued.size() - 1));
        Await.until(() -> lists() == SpringBootCoordinator.NO_ACTUATOR_TRIES, "the last try made");
        held.complete(JsonParser.parseString("[]"));
        FxTestSupport.runOnFx(() -> {}); // the last answer, marshaled to the FX thread
        assertEquals(SpringBootCoordinator.NO_ACTUATOR_TRIES - 1, queued.size(), "no try after the last");
        assertEquals(gradle, fx(() -> panel.live().statusForTest()), "the line to add stays");
        assertTrue(!fx(() -> panel.live().actuatorOfferedForTest()), "offered once");

        // Refresh starts a new connect: it says again that the app has no actuator, and offers it.
        fakes.get(0).executeCommandPending = null;
        FxTestSupport.runOnFx(() -> panel.live().refreshForTest());
        assertEquals(
                tr("springBoot.live.noActuator", "greeting", "4242"),
                fx(() -> panel.live().statusForTest()));
        assertTrue(fx(() -> panel.live().actuatorOfferedForTest()));
    }

    @Test
    void aReadThatGivesUpAfterTheAppConnectedSaysItHasNoActuator() throws Exception {
        // The build shows no actuator (it comes from elsewhere), yet the app connects and its live data is shown; a
        // later read that gives up says "no actuator" again, over "is running", rather than nothing.
        Files.writeString(project.resolve("pom.xml"), WITHOUT_ACTUATOR);
        var queued = new CopyOnWriteArrayList<Runnable>();
        FxTestSupport.runOnFx(() ->
                coordinator = new SpringBootCoordinator(host, ops, Runnable::run, (delay, task) -> queued.add(task)));
        show();
        FxTestSupport.runOnFx(() -> coordinator.appStarted(project, 4242));
        String running = tr("springBoot.live.connected", "greeting", "4242");
        Await.until(() -> fx(() -> panel.live().statusForTest()).equals(running), "connected, its live data shown");

        fakes.get(0).failEverything = true; // every read fails from now on
        FxTestSupport.runOnFx(() -> panel.live().refreshForTest());
        for (int i = 1; i < SpringBootCoordinator.NO_ACTUATOR_TRIES; i++) {
            int asked = i;
            Await.until(() -> queued.size() == asked, "read " + asked + " failed, another asked for");
            FxTestSupport.runOnFx(queued.get(asked - 1));
        }
        String noActuator = tr("springBoot.live.noActuator", "greeting", "4242");
        Await.until(() -> fx(() -> panel.live().statusForTest()).equals(noActuator), "the last read gave up");
        assertTrue(fx(() -> panel.live().actuatorOfferedForTest()));
    }

    @Test
    void aLiveMappingTheStructureDoesNotHaveSaysSo() throws Exception {
        show();
        var m = new SpringBootLive.Mapping(List.of("GET"), List.of("/nowhere"), "Nowhere#go()");
        FxTestSupport.runOnFx(() -> coordinator.openLive(m));
        assertTrue(statuses.contains(tr("status.springBoot.noSource", "Nowhere#go()")), statuses.toString());
        assertTrue(ops.opened.isEmpty());
    }

    @Test
    void theAppsRetriesStopWhenItEnds() throws Exception {
        appPid = 1; // never found: each look asks again later
        var queued = new java.util.concurrent.CopyOnWriteArrayList<Runnable>();
        FxTestSupport.runOnFx(() ->
                coordinator = new SpringBootCoordinator(host, ops, Runnable::run, (delay, task) -> queued.add(task)));
        show();
        FxTestSupport.runOnFx(() -> coordinator.appStarted(project, 4242));
        Await.until(() -> queued.size() == 1, "the first look asked, and will ask again");
        long before = lists();
        FxTestSupport.runOnFx(() -> coordinator.appStopped(4242));
        for (Runnable task : List.copyOf(queued)) {
            FxTestSupport.runOnFx(task);
        }
        FxTestSupport.runOnFx(() -> {});
        assertEquals(before, lists(), "no look after the app ended");
        assertEquals(1, queued.size());
        assertEquals(
                tr("springBoot.live.ended", "greeting", "4242"),
                fx(() -> panel.live().statusForTest()));
    }

    @Test
    void theToolbarsRefreshRefreshesTheActiveTab() throws Exception {
        appPid = 1;
        var queued = new java.util.concurrent.CopyOnWriteArrayList<Runnable>();
        FxTestSupport.runOnFx(() ->
                coordinator = new SpringBootCoordinator(host, ops, Runnable::run, (delay, task) -> queued.add(task)));
        show();
        Await.until(() -> !fx(() -> panel.rowsForTest()).isEmpty(), "the tree shown");
        FxTestSupport.runOnFx(() -> coordinator.appStarted(project, 4242));
        Await.until(() -> queued.size() == 1, "the first look asked");
        FakeLanguageServer fake = fakes.get(0);
        long structures = structures(fake);

        FxTestSupport.runOnFx(() -> {
            panel.selectTabForTest(true);
            panel.refreshActive();
        });
        Await.until(() -> queued.size() == 2, "the Running app tab looked for the app again");
        assertEquals(structures, structures(fake), "the structure not asked for");

        FxTestSupport.runOnFx(() -> {
            panel.selectTabForTest(false);
            panel.refreshActive();
        });
        Await.until(() -> structures(fake) == structures + 1, "the Structure tab asked again");
        assertEquals(2, queued.size(), "no look for the app");
    }

    private static long structures(FakeLanguageServer fake) {
        return fake.executedCommands.stream()
                .filter(c -> c.getCommand().equals(SpringBootStructure.COMMAND))
                .count();
    }

    @Test
    void theRequestMappingsOpenUnfoldedAndAFilterNarrowsTheRows() throws Exception {
        show();
        Await.until(() -> !fx(() -> panel.rowsForTest()).isEmpty(), "the tree shown");
        List<String> rows = fx(() -> panel.visibleRowsForTest());
        assertTrue(rows.contains("@/greeting -- GET"), "the request mappings unfolded: " + rows);
        assertTrue(!rows.contains("c.e.g.GreetingService"), "the other groups folded: " + rows);

        FxTestSupport.runOnFx(() -> panel.filterForTest("service"));
        assertEquals(
                List.of("greeting", "com.example.greeting", "Services (Spring)", "c.e.g.GreetingService"),
                fx(() -> panel.visibleRowsForTest()));

        FxTestSupport.runOnFx(() -> panel.filterForTest(""));
        assertEquals(rows, fx(() -> panel.visibleRowsForTest()), "the folding as it was");
    }

    @Test
    void newHttpRequestFollowsTheActiveTabAndALiveMappingOpensItsSource() throws Exception {
        show();
        Await.until(() -> !fx(() -> panel.rowsForTest()).isEmpty(), "the tree shown");
        FxTestSupport.runOnFx(() -> coordinator.appStarted(project, 4242));
        Await.until(
                () -> fx(() -> panel.live().rowsForTest()).stream().anyMatch(r -> r.startsWith("GET /greeting")),
                "the running app's mappings");
        FxTestSupport.runOnFx(() -> panel.selectForTest("@/greeting -- GET", false));
        assertTrue(fx(() -> panel.httpRequestEnabledForTest()), "a mapping selected on the Structure tab");

        FxTestSupport.runOnFx(() -> panel.selectTabForTest(true));
        assertTrue(!fx(() -> panel.httpRequestEnabledForTest()), "no row selected on the Running app tab");
        FxTestSupport.runOnFx(() -> panel.live().selectForTest(SpringBootLive.Endpoint.MAPPINGS, 0));
        assertTrue(fx(() -> panel.httpRequestEnabledForTest()), "a live mapping selected");

        assertTrue(fx(() -> panel.openSelected()));
        SpringBootStructure.Node mapping = SpringBootStructure.parse(structure())
                .get(0)
                .children()
                .get(0)
                .children()
                .get(0)
                .children()
                .get(0);
        assertEquals(
                List.of(mapping.file() + ":" + (mapping.line() + 1) + ":" + (mapping.character() + 1)),
                ops.opened,
                "the structure's row for the same path and method");
    }
}
