package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Consumer;

import com.editora.config.ConfigManager;
import com.editora.config.ProjectSettings;
import com.editora.config.Settings;
import com.editora.editor.EditorBuffer;
import com.editora.lsp.FakeLanguageServer;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspTestHooks;
import com.editora.lsp.XmlBundledSchemas;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The project's committed {@code .editora/settings.json} and what it is allowed to launch.
 *
 * <p>Two defects met here. The override was resolved for the status label and Doctor but never handed to
 * {@code LspManager.configure}, so the project's command was displayed and the global one ran. And once it
 * <em>is</em> handed over, a file anyone can commit chooses a program to run with the user's privileges — so
 * it is honoured only for a folder the user has trusted.
 */
@Tag("fx")
@org.junit.jupiter.api.extension.ExtendWith(OffFxInPlace.class)
// A buffer's server root is looked for off the FX thread (PERF-01, Pauta 6.2.0); here in place, so a sync has
// opened the document when it returns, as the assertions read it.
@org.junit.jupiter.api.extension.ExtendWith(OffFxInPlace.class)
class LspProjectOverridesFxTest {

    private static final String PROJECT_JDTLS = "/opt/project/bin/jdtls";

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @TempDir
    Path root;

    private Path project;
    private ConfigManager config;
    private LspManager manager;
    private LspCoordinator coordinator;
    private FakeHost host;
    private FakeOps ops;

    private static final class FakeHost extends CoordinatorHostStub {
        final Settings settings = new Settings();
        final List<EditorBuffer> buffers = new ArrayList<>();
        final List<String> statuses = new ArrayList<>();
        EditorBuffer active;

        @Override
        public Settings settings() {
            return settings;
        }

        @Override
        public void forEachBuffer(Consumer<EditorBuffer> action) {
            new ArrayList<>(buffers).forEach(action);
        }

        @Override
        public EditorBuffer activeBuffer() {
            return active;
        }

        @Override
        public void setStatus(String message) {
            statuses.add(message);
        }
    }

    private final class FakeOps extends LspOpsStub {
        Path projectRoot;

        @Override
        public ConfigManager config() {
            return config;
        }

        @Override
        public Path lspProjectRoot() {
            return projectRoot;
        }
    }

    @BeforeEach
    void setUp() throws Exception {
        project = Files.createDirectories(root.resolve("project"));
        config = new ConfigManager(Files.createDirectories(root.resolve("config")));
        manager = new LspManager((f, d) -> {}, (t, m) -> {});
        LspTestHooks.useFakeSessions(manager);
        host = new FakeHost();
        host.settings.setRustLspEnabled(false); // the user switched rust-analyzer off
        ops = new FakeOps();
        ops.projectRoot = project;
        FxTestSupport.runOnFx(() -> {
            coordinator = new LspCoordinator(host, manager, ops);
            coordinator.projectScope().reads = Runnable::run; // the project file read in place: values at once
        });
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTestSupport.runOnFx(() -> host.buffers.forEach(EditorBuffer::dispose));
        manager.close();
        // Trusting a folder writes the trusted-folders file on the config writer's thread (saveTrust on the FX
        // thread does not wait for it): the temporary folder can only be deleted once that write is done.
        config.shared().awaitWrites();
        // The XML schema cache is written into the config folder on a thread of its own; the temporary folder
        // can only be deleted once that write is done.
        FxTestSupport.awaitValue(
                () -> !XmlBundledSchemas.ensuringInBackground(config.getConfigDir()) ? Boolean.TRUE : null,
                "the XML schema cache written",
                Duration.ofSeconds(30));
    }

    private void projectFile(String json) throws Exception {
        Path file = ProjectSettings.fileFor(project);
        Files.createDirectories(file.getParent());
        Files.writeString(file, json);
    }

    private void overrideJavaAndEnableRust() throws Exception {
        projectFile("{\"lspCommands\": {\"java\": \"" + PROJECT_JDTLS + "\"}, \"lspEnabled\": {\"rust\": true}}");
    }

    private void applySupport() throws Exception {
        FxTestSupport.runOnFx(coordinator::applySupport);
    }

    private String configuredJava() {
        return LspTestHooks.configuredCommand(manager, "java");
    }

    /** HTML review 2 A106: the default text in a command field is not the user's own command (Doctor's Update). */
    @Test
    void aCommandThatIsTheDefaultTextIsNotTheUsersOwn() throws Exception {
        host.settings.setHtmlLspCommand("  vscode-html-language-server   --stdio ");
        assertFalse(FxTestSupport.callOnFx(() -> coordinator.serverCommandSet("html")), "the default, spelled out");
        host.settings.setHtmlLspCommand("/opt/web/bin/vscode-html-language-server --stdio");
        assertTrue(FxTestSupport.callOnFx(() -> coordinator.serverCommandSet("html")), "a program of the user's own");
        host.settings.setHtmlLspCommand("");
        assertFalse(FxTestSupport.callOnFx(() -> coordinator.serverCommandSet("html")));
    }

    @Test
    void anUntrustedProjectCannotChooseWhatRuns() throws Exception {
        overrideJavaAndEnableRust();

        applySupport();

        assertEquals("jdtls", configuredJava(), "the user's own command must be the one configured to launch");
        assertEquals(List.of("jdtls"), FxTestSupport.callOnFx(() -> coordinator.serverArgv("java")), "Doctor shows it");
        assertFalse(FxTestSupport.callOnFx(() -> coordinator.serverEnabled("rust")), "rust stays off");
        assertTrue(
                host.statuses.contains(
                        tr("status.lsp.projectSettingsUntrusted", tr("command.lsp.trustProjectSettings"))),
                "the user is told the project's settings are being ignored, and how to allow them");
    }

    /** The original defect: with trust in place, the override must reach the launch, not just the label. */
    @Test
    void aTrustedProjectsCommandIsTheOneConfiguredAndLaunched() throws Exception {
        overrideJavaAndEnableRust();
        config.getTrustStore().trust(project);

        applySupport();

        assertEquals(PROJECT_JDTLS, configuredJava());
        assertTrue(FxTestSupport.callOnFx(() -> coordinator.serverEnabled("rust")));
        Path file = project.resolve("A.java");
        Files.writeString(file, "class A {}\n");
        FxTestSupport.runOnFx(() -> manager.openDocument(file, project, "java", "class A {}\n"));
        assertEquals(PROJECT_JDTLS, LspTestHooks.launchCommand(manager, file).get(0));
    }

    @Test
    void thePalettePickersSayWhenTheProjectOverridesThem() throws Exception {
        projectFile("{\"lspEnabled\": {\"java\": false}, \"lspCommands\": {\"java\": \"" + PROJECT_JDTLS + "\"}}");
        config.getTrustStore().trust(project);
        applySupport();
        boolean before = host.settings.isJavaLspEnabled();
        assertFalse(FxTestSupport.callOnFx(() -> coordinator.serverEnabled("java")));

        FxTestSupport.runOnFx(() -> coordinator.toggleServer("java"));
        assertEquals(before, host.settings.isJavaLspEnabled(), "the global setting is not written to no effect");
        assertEquals(tr("status.lsp.projectOverrides", coordinator.serverLabel("java")), host.statuses.getLast());

        FxTestSupport.runOnFx(() -> coordinator.setServerCommandFromPalette("java", "  /opt/mine/jdtls "));
        assertEquals(
                tr("status.lsp.projectOverrides", coordinator.serverLabel("java")),
                host.statuses.getLast(),
                "the project's command keeps running here: not \"changed\" (M17)");

        FxTestSupport.runOnFx(() -> coordinator.toggleServer("rust")); // nothing of the project's: as before
        assertEquals(
                tr("status.settingToggled", coordinator.serverLabel("rust"), tr("common.on")), host.statuses.getLast());
    }

    @Test
    void aProjectMayAlwaysSwitchAServerOff() throws Exception {
        projectFile("{\"lspEnabled\": {\"java\": false}}");

        applySupport();

        assertFalse(FxTestSupport.callOnFx(() -> coordinator.serverEnabled("java")), "less is always allowed");
        assertFalse(
                host.statuses.contains(
                        tr("status.lsp.projectSettingsUntrusted", tr("command.lsp.trustProjectSettings"))),
                "nothing is being withheld, so there is nothing to announce");
    }

    @Test
    void trustingTheProjectAppliesItsSettingsAndIsRemembered() throws Exception {
        overrideJavaAndEnableRust();
        applySupport();
        List<List<String>> asked = new ArrayList<>();

        FxTestSupport.runOnFx(() -> {
            coordinator.trustConfirmer = (folder, requests) -> {
                asked.add(requests);
                return false;
            };
            coordinator.trustProjectSettings();
        });
        assertEquals(List.of(List.of("java: " + PROJECT_JDTLS, "rust")), asked, "the prompt shows what would run");
        assertEquals("jdtls", configuredJava(), "declining changes nothing");
        assertFalse(config.getTrustStore().isTrusted(project));

        FxTestSupport.runOnFx(() -> {
            coordinator.trustConfirmer = (folder, requests) -> true;
            coordinator.trustProjectSettings();
        });
        assertEquals(PROJECT_JDTLS, configuredJava());
        assertTrue(config.getTrustStore().isTrusted(project));
        config.shared().awaitWrites(); // written on the config writer's thread
        assertTrue(
                Files.readString(config.shared().getTrustFile())
                        .contains(project.toRealPath().getFileName().toString()),
                "the decision is written to the trusted-folders file, where Settings lists it");
    }

    /**
     * Regression: trusting the project here lets its own {@code .venv} be used too, as
     * Workspace: Trust This Folder does; it was held back until the next settings reload.
     */
    @Test
    void trustingTheProjectAlsoUsesItsOwnPythonEnvironment() throws Exception {
        overrideJavaAndEnableRust();
        Path venv = Files.createDirectories(project.resolve(".venv"));
        Files.writeString(venv.resolve("pyvenv.cfg"), "home = /usr/bin\n");
        Files.writeString(Files.createDirectories(venv.resolve("bin")).resolve("python"), "");
        Files.writeString(Files.createDirectories(venv.resolve("Scripts")).resolve("python.exe"), "");
        Path app = Files.writeString(project.resolve("app.py"), "print(1)\n");
        PythonInterpreterCoordinator python = coordinator.pythonInterpreters;
        FxTestSupport.runOnFx(python::captureSnapshot);
        assertEquals(venv, python.resolution(app).withheldVenv(), "held back while the folder is not trusted");

        FxTestSupport.runOnFx(() -> {
            coordinator.trustConfirmer = (folder, requests) -> true;
            coordinator.trustProjectSettings();
        });

        assertEquals(null, python.resolution(app).withheldVenv(), "trusted: nothing held back");
        assertEquals(venv, python.resolve(app).venv());
    }

    /**
     * astro-ls loads and runs the TypeScript SDK it is pointed at, so a folder's own SDK is something trust
     * hands over even when the folder has no {@code .editora/settings.json}: the prompt must list it.
     */
    @Test
    void theTrustPromptListsTheFoldersOwnTypeScriptSdkForAstro() throws Exception {
        Path sdk = Files.createDirectories(project.resolve("node_modules/typescript/lib"));
        Files.createFile(sdk.resolve("typescript.js"));
        Files.writeString(project.resolve("astro.config.mjs"), "export default {};\n");
        applySupport();
        List<List<String>> asked = new ArrayList<>();

        FxTestSupport.runOnFx(() -> {
            coordinator.trustConfirmer = (folder, requests) -> {
                asked.add(requests);
                return true;
            };
            coordinator.trustProjectSettings();
        });

        assertEquals(List.of(List.of("astro: " + sdk.toAbsolutePath().normalize())), asked);
        assertTrue(config.getTrustStore().isTrusted(project));
    }

    /** A folder without Astro is not asked about Astro: the prompt listed its TypeScript for it. */
    @Test
    void aFolderWithoutAstroIsNotAskedAboutAstro() throws Exception {
        Path sdk = Files.createDirectories(project.resolve("node_modules/typescript/lib"));
        Files.createFile(sdk.resolve("typescript.js"));
        applySupport();
        List<List<String>> asked = new ArrayList<>();

        FxTestSupport.runOnFx(() -> {
            coordinator.trustConfirmer = (folder, requests) -> {
                asked.add(requests);
                return true;
            };
            coordinator.trustProjectSettings();
        });

        assertTrue(asked.stream().flatMap(List::stream).noneMatch(r -> r.startsWith("astro: ")), asked.toString());
    }

    /** An edit to the file takes effect on the running configuration, not only on the labels. */
    @Test
    void reloadingAnEditedProjectFileReconfiguresTheManager() throws Exception {
        config.getTrustStore().trust(project);
        projectFile("{}");
        applySupport();
        assertEquals("jdtls", configuredJava());

        overrideJavaAndEnableRust();
        FxTestSupport.runOnFx(coordinator::reloadProjectSettings);

        assertEquals(PROJECT_JDTLS, configuredJava());
    }

    /**
     * A window is configured in {@code init}, before it knows its project. The first buffer to sync must
     * pick the project's settings up rather than launch the command resolved without them.
     */
    @Test
    void aWindowThatLearnsItsProjectLateReconfiguresBeforeLaunching() throws Exception {
        overrideJavaAndEnableRust();
        config.getTrustStore().trust(project);
        ops.projectRoot = null;
        applySupport();
        assertEquals("jdtls", configuredJava());

        ops.projectRoot = project;
        Path file = project.resolve("A.java");
        Files.writeString(file, "class A {}\n");
        FxTestSupport.runOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setPath(file);
            b.setContent("class A {}\n");
            host.buffers.add(b);
            host.active = b;
            coordinator.syncBuffer(b);
        });

        assertEquals(PROJECT_JDTLS, configuredJava());
    }

    /**
     * The project file is read off the FX thread. A first buffer synced before that read landed compared the
     * stand-in's (empty) overrides with those applied, found no change and launched the global command; the
     * read's landing then re-ran nothing, so the project's command and enables waited for some Settings change.
     * Here the read is held until the buffer has synced.
     */
    @Test
    void aProjectsOverridesApplyWhenItsFileIsReadAfterTheFirstBufferSynced() throws Exception {
        overrideJavaAndEnableRust();
        config.getTrustStore().trust(project);
        ops.projectRoot = null;
        applySupport();
        assertEquals("jdtls", configuredJava());
        ConcurrentLinkedQueue<Runnable> held = new ConcurrentLinkedQueue<>();
        FxTestSupport.runOnFx(() -> coordinator.projectScope().reads = held::add);

        ops.projectRoot = project;
        Path file = project.resolve("A.java");
        Files.writeString(file, "class A {}\n");
        FxTestSupport.runOnFx(() -> {
            coordinator.projectScope().reload(); // the window's new root told at once, its file not read yet
            EditorBuffer b = new EditorBuffer();
            b.setPath(file);
            b.setContent("class A {}\n");
            host.buffers.add(b);
            host.active = b;
            coordinator.syncBuffer(b);
        });
        assertEquals("jdtls", configuredJava(), "nothing of the project's is known before its read");

        FxTestSupport.runOnFx(() -> {
            for (Runnable read; (read = held.poll()) != null; ) {
                read.run(); // lands in place on the FX thread
            }
        });

        assertEquals(PROJECT_JDTLS, configuredJava(), "the project's command once its file is read");
        assertTrue(FxTestSupport.callOnFx(() -> coordinator.serverEnabled("rust")), "and its enable");
    }

    @Test
    void theOnTypeFormattingSettingReachesJdtlsInitialization() throws Exception {
        host.settings.setLspOnTypeFormatting(true);
        applySupport();
        Path file = project.resolve("A.java");
        Files.writeString(file, "class A {}\n");
        List<FakeLanguageServer> fakes = LspTestHooks.useFakeSessions(manager);

        FxTestSupport.runOnFx(() -> manager.openDocument(file, project, "java", "class A {}\n"));
        int pushed = fakes.get(0).configurations.size();
        host.settings.setLspOnTypeFormatting(false);
        FxTestSupport.runOnFx(coordinator::applyOnTypeFormatting);
        // jdtls's push reads the project's style on a thread of its own (PERF-01, Pauta 6.2.0): wait for it
        Await.until(() -> fakes.get(0).configurations.size() >= pushed + 1, "jdtls told of the flip");

        assertEquals(pushed + 1, fakes.get(0).configurations.size(), "a running jdtls is told when it flips");
        @SuppressWarnings("unchecked")
        Map<String, Object> settings = (Map<String, Object>)
                FakeLanguageServer.last(fakes.get(0).configurations).getSettings();
        // beside the project's profile: none here, so the empty one, jdtls's defaults
        assertEquals(
                Map.of("enabled", false), ((Map<?, ?>) ((Map<?, ?>) settings.get("java")).get("format")).get("onType"));
    }
}
