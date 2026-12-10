package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;

import com.editora.ai.AiProvider;
import com.editora.base.AppInfo;
import com.editora.build.BuildTool;
import com.editora.config.ApiKeyVault;
import com.editora.install.InstallCatalog;
import com.editora.lsp.LspServerRegistry;
import com.editora.lsp.SpringBootServer;
import com.editora.perf.OffFx;
import com.editora.secrets.FakeSecretStore;
import com.editora.web.Browsers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Languages &amp; Tools and AI pages of Settings, as the user sees them. */
@Tag("fx")
class SettingsLangsPagesFxTest {

    private SettingsRig rig;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @BeforeEach
    void setUp() throws Exception {
        rig = SettingsRig.create();
    }

    @AfterEach
    void tearDown() throws Exception {
        OffFx.runnerForTest(null); // a test that ran the OffFx work in place leaves it in place for no one else
        rig.close();
    }

    /** True when some note on {@code page} says to turn on {@code switchTitle} and is showing. */
    private static boolean showsDependsNote(Region page, String switchTitle) {
        String text = tr("settings.dependsOn", switchTitle);
        return SettingsRig.all(page, Label.class).stream().anyMatch(l -> text.equals(l.getText()) && l.isVisible());
    }

    /**
     * Everything under an off master switch greys out, and the page says which switch turns it back on — it
     * used to be only the top enable box (AI), or nothing at all (LSP commands and Install buttons, Mermaid).
     */
    @Test
    void settingsUnderAnOffMasterSwitchAreGreyedWithANote() throws Exception {
        FxTestSupport.runOnFx(() -> {
            rig.settings.setAiEnabled(false);
            rig.settings.setLspSupport(false);
            rig.settings.setMermaidSupport(false);
            rig.settings.setHttpClientSupport(false);
            rig.show();
            CheckBox ai = rig.control("aiMasterCheck");
            Map<String, TextField> agentCommands = rig.control("agentCommandFields");
            ComboBox<String> provider = rig.control("aiProviderCombo");
            TextField endpoint = rig.control("aiEndpointField");
            Region agentPage = rig.page("AGENT");
            assertTrue(agentCommands.get("claude").isDisabled(), "agent command");
            assertTrue(provider.isDisabled() && endpoint.isDisabled(), "AI Actions rows");
            assertTrue(showsDependsNote(agentPage, ai.getText()));

            CheckBox lsp = rig.control("lspCheck");
            Map<String, TextField> lspCommands = rig.control("lspCommandFields");
            Map<String, Button> installs = rig.control("installButtons");
            Region lspPage = rig.page("LSP");
            assertTrue(lspCommands.get("rust").isDisabled(), "server command");
            assertTrue(installs.get("server:rust").isDisabled(), "Install button");
            assertTrue(showsDependsNote(lspPage, lsp.getText()));

            TextField mmdc = rig.control("mmdcPathField");
            assertTrue(mmdc.isDisabled(), "mmdc path");
            CheckBox scripts = rig.control("httpScriptsCheck");
            assertTrue(scripts.isDisabled(), "HTTP scripts follow the HTTP client");

            ai.setSelected(true);
            lsp.setSelected(true);
            ((CheckBox) rig.control("mermaidCheck")).setSelected(true);
            assertFalse(agentCommands.get("claude").isDisabled());
            assertFalse(provider.isDisabled() || endpoint.isDisabled());
            assertFalse(lspCommands.get("rust").isDisabled());
            assertFalse(mmdc.isDisabled());
            assertFalse(showsDependsNote(agentPage, ai.getText()), "the note goes once the switch is on");
        });
    }

    /**
     * Each Debugging card has an Install button keyed on its adapter: the LSP page's button says "Installed"
     * as soon as the server is found, so a missing java-debug or debugpy had no button anywhere in Settings.
     */
    @Test
    void eachDebugAdapterCardOffersItsInstall() throws Exception {
        FxTestSupport.runOnFx(() -> {
            rig.settings.setDebugSupport(true);
            List<String> asked = new ArrayList<>();
            rig.window.setInstallActions(asked::add);
            rig.show();
            Map<String, Button> installs = rig.control("installButtons");
            installs.get("debug:python").fire();
            installs.get("debug:javascript").fire();
            // The JavaScript card installs vscode-js-debug alone, not the TypeScript server too.
            Assertions.assertEquals(List.of("python", "js-debug"), asked);
            assertFalse(tr("settings.debug.note").contains("scripts/"), "no repository folder in the hint");
        });
    }

    /**
     * The AI Agent page leads with what the agent is, marks the card of the client in use, and keeps each
     * client's setup note on that client's card; the LSP page names every server it has a card for.
     */
    @Test
    void theAgentPageMarksTheClientInUseAndTheLspHintNamesEveryServer() throws Exception {
        FxTestSupport.runOnFx(() -> {
            rig.settings.setAiEnabled(true);
            rig.settings.setAgentClient("codex");
            rig.show();
            Region page = rig.page("AGENT");
            List<Label> inUse = SettingsRig.all(page, Label.class).stream()
                    .filter(l -> tr("settings.agent.active").equals(l.getText()) && l.isVisible())
                    .toList();
            Assertions.assertEquals(1, inUse.size(), "one card says In use");
            Map<String, TextField> commands = rig.control("agentCommandFields");
            assertTrue(isUnder(inUse.get(0), cardOf(commands.get("codex"))), "the Codex card");
            assertTrue(
                    SettingsRig.all(cardOf(commands.get("codex")), Label.class).stream()
                            .anyMatch(l -> tr("settings.agent.codexHint").equals(l.getText())),
                    "Codex's setup note is on its card");

            Map<String, TextField> lsp = rig.control("lspCommandFields");
            Assertions.assertEquals(
                    tr("settings.lsp.installedPrompt"), lsp.get("maven-pom").getPromptText());
            for (String name : List.of("Typst", "Astro", "pom.xml", "Spring Boot")) {
                assertTrue(tr("settings.lsp.hint").contains(name), name);
            }
            // The Spring Boot card says what its server is for and that it needs Java 21: it said neither.
            assertTrue(
                    SettingsRig.all(cardOf(lsp.get(SpringBootServer.SERVER_ID)), Label.class).stream()
                            .anyMatch(l -> tr("settings.lsp.springBoot.hint").equals(l.getText())),
                    "the Spring Boot card describes its server");
        });
    }

    /**
     * The Markdown page keeps the pasted-image rows together, has no scroller inside its own scroller, and
     * leaves no blank gap where the project-config note would go.
     */
    @Test
    void theMarkdownPageReadsInOneScrollWithTheImageRowsTogether() throws Exception {
        FxTestSupport.runOnFx(() -> {
            rig.show();
            Region page = rig.page("MARKDOWN");
            assertTrue(SettingsRig.all(page, ScrollPane.class).isEmpty(), "no nested scroller");
            List<String> titles = SettingsRig.all(page, Label.class).stream()
                    .filter(l -> l.getStyleClass().contains("settings-row-title"))
                    .map(Label::getText)
                    .toList();
            int folder = titles.indexOf(tr("settings.markdownAssetsFolder"));
            int name = titles.indexOf(tr("settings.markdownImageName"));
            int alt = titles.indexOf(tr("settings.markdownImageAltPrompt"));
            int toc = titles.indexOf(tr("settings.markdownTocLevels"));
            assertTrue(folder < name && name < alt && alt < toc, "image rows together, then the TOC: " + titles);
            Label note = rig.control("markdownLintConfigNoteLabel");
            assertFalse(note.isManaged(), "no blank row while there is no project config");
            assertTrue(note.getParent().getStyleClass().contains("settings-card-body"), "no row around it");
        });
    }

    /** Every adapter with settings of its own has a card: Bash's too, with its switch and its path. */
    @Test
    void everyAdapterWithSettingsHasACardBashsToo() throws Exception {
        FxTestSupport.runOnFx(() -> {
            rig.show();
            Map<String, ToolStatusRow> pills = rig.control("debugStatusLabels");
            Map<String, CheckBox> switches = rig.control("debugEnableChecks");
            Map<String, TextField> paths = rig.control("debugCommandFields");
            for (DebugAdapterSettings.Binding b : DebugAdapterSettings.all()) {
                if (b.id().equals("cpp")) {
                    continue; // C and C++ share Rust's CodeLLDB card
                }
                assertTrue(pills.containsKey(b.id()), b.id() + " has a card");
                // Java's is on whenever debugging is: its card has no switch of its own.
                assertTrue(b.id().equals("java") || switches.containsKey(b.id()), b.id() + " has a switch");
            }
            Assertions.assertEquals(
                    tr("settings.debug.enable.bash"), switches.get("bash").getText());
            assertFalse(switches.get("bash").getText().startsWith("settings."), "a real label");
            Assertions.assertEquals("bashDebug.js", paths.get("bash").getPromptText());
        });
    }

    /** A tool missing for a feature that is off gets the neutral pill; red is for a feature that is on. */
    @Test
    void aMissingToolIsRedOnlyWhileItsFeatureIsOn() throws Exception {
        Assertions.assertEquals("settings-git-found", SettingsWindow.pillClass(true, false));
        Assertions.assertEquals("settings-git-neutral", SettingsWindow.pillClass(false, false));
        Assertions.assertEquals("settings-git-missing", SettingsWindow.pillClass(false, true));
        FxTestSupport.runOnFx(() -> {
            rig.settings.setDebugSupport(false);
            rig.show();
            Map<String, ToolStatusRow> pills = rig.control("debugStatusLabels");
            Label python = pills.get("python").pill(); // no adapter manager in the rig: not found
            assertTrue(
                    python.getStyleClass().contains("settings-git-neutral"),
                    python.getStyleClass().toString());
            ((CheckBox) rig.control("debugCheck")).setSelected(true);
            assertTrue(
                    python.getStyleClass().contains("settings-git-missing"),
                    python.getStyleClass().toString());
        });
    }

    /** The Maven pill: a folder that exists but lacks required jars is "incomplete", not "not found". */
    @Test
    void theMavenServerPillTellsAnIncompleteFolderFromAMissingOne(@org.junit.jupiter.api.io.TempDir Path dir)
            throws Exception {
        Path maven = Files.createDirectories(dir.resolve("maven"));
        List<String> argv = LspServerRegistry.tokenize(
                InstallCatalog.jvmClasspathCommand(maven, InstallCatalog.LEMMINX_MAIN_CLASS));
        assertTrue(SettingsLspPage.mavenInstallIncomplete(argv), "an empty folder is incomplete");
        for (String name : List.of(
                "org.eclipse.lemminx-0.30.1.jar",
                "lemminx-maven-0.12.0.jar",
                "guava-33.7.2-jre.jar",
                "commons-lang3-3.21.0.jar",
                "jsoup-1.14.3.jar")) {
            Files.writeString(maven.resolve(name), "");
        }
        assertFalse(SettingsLspPage.mavenInstallIncomplete(argv), "complete");
        List<String> gone = LspServerRegistry.tokenize(
                InstallCatalog.jvmClasspathCommand(dir.resolve("never-installed"), InstallCatalog.LEMMINX_MAIN_CLASS));
        assertFalse(
                SettingsLspPage.mavenInstallIncomplete(gone), "no folder at all is \"not found\", not \"incomplete\"");
        assertFalse(
                SettingsLspPage.mavenInstallIncomplete(List.of("/home/me/lemminx-maven.sh")),
                "a launcher script has no folder");
    }

    /**
     * The Web page chooses the preview browser (it was only ever remembered from the last preview) and says
     * whether the HTTP scripts' node is there; a build tool override naming no program says so.
     */
    @Test
    void theWebAndBuildToolPagesSayWhatTheyWillRun() throws Exception {
        FxTestSupport.runOnFx(() -> {
            rig.settings.setHttpClientSupport(true);
            rig.settings.setHttpScriptsEnabled(true);
            rig.show();
            rig.page("WEB");
        });
        ComboBox<String> browser = rig.control("htmlBrowserCombo");
        long deadline = System.nanoTime() + 10_000_000_000L;
        while (FxTestSupport.callOnFx(() -> browser.getItems().isEmpty())) { // detected off the FX thread
            if (System.nanoTime() > deadline) {
                throw new AssertionError("no browsers listed");
            }
            FxTestSupport.drainFx();
        }
        FxTestSupport.runOnFx(() -> {
            Assertions.assertEquals(Browsers.SYSTEM_DEFAULT, browser.getValue());
            browser.setValue(Browsers.SYSTEM_DEFAULT + "-other");
            Assertions.assertEquals(Browsers.SYSTEM_DEFAULT + "-other", rig.settings.getHtmlPreviewBrowser());

            // Whether a command is there is looked at off the FX thread (PERF-01); here in place, so it lands now.
            OffFx.runnerForTest((name, task) -> task.run());
            SettingsRig.typeAndEnter(rig.control("httpNodeField"), "/no/such/dir/node");
            Label node = rig.<ToolStatusRow>control("httpNodeStatus").pill();
            Assertions.assertEquals(tr("settings.tool.notFound", "node"), node.getText());
            assertTrue(node.getStyleClass().contains("settings-git-missing"));

            Map<BuildTool, TextField> overrides = rig.control("buildToolCommandFields");
            TextField maven = overrides.get(BuildTool.MAVEN);
            Map<BuildTool, ToolStatusRow> commands = rig.control("buildToolCommandStatus");
            Label mvn = commands.get(BuildTool.MAVEN).pill();
            SettingsRig.typeAndEnter(maven, "/no/such/dir/mvnx");
            Assertions.assertEquals(tr("settings.tool.notFound", "mvnx"), mvn.getText());
            SettingsRig.typeAndEnter(maven, "");
            assertTrue(mvn.getText().startsWith("mvn"), "back to the default command: " + mvn.getText());
        });
    }

    /**
     * Every tool row on these pages is the one kit row (D13): path, then "Detected" with a pill worded
     * "<tool>: found (<path>)" / "<tool>: not found". Diagrams has no installer, so it links to the docs.
     */
    @Test
    void everyToolRowIsWordedAndBuiltTheSameWay() throws Exception {
        Assertions.assertEquals("dot: found (/usr/bin/dot)", ToolStatusRow.text("dot", true, "/usr/bin/dot"));
        Assertions.assertEquals("dot: found", ToolStatusRow.text("dot", true, ""));
        Assertions.assertEquals("dot: not found", ToolStatusRow.text("dot", false, "/x"));
        List<String> opened = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            rig.window.setOpenUrl(opened::add);
            rig.show();
            for (String page : List.of("LSP", "DEBUG", "MERMAID", "DIAGRAMS", "TYPST", "BUILD_TOOLS", "WEB", "AGENT")) {
                assertFalse(
                        SettingsRig.all(rig.page(page), HBox.class).stream()
                                .noneMatch(h -> h.getStyleClass().contains("settings-tool-status")),
                        page + " has the kit's tool row");
            }
            Map<String, ToolStatusRow> debug = rig.control("debugStatusLabels");
            Assertions.assertEquals(
                    tr("settings.tool.notFound", "debugpy"),
                    debug.get("python").pill().getText());
            Region diagrams = rig.page("DIAGRAMS");
            assertTrue(
                    SettingsRig.all(diagrams, Button.class).stream()
                            .noneMatch(b -> tr("settings.install.button").equals(b.getText())),
                    "no installer to offer");
            SettingsRig.button(diagrams, tr("settings.diagram.howToInstall")).fire();
            Assertions.assertEquals(List.of(AppInfo.HOMEPAGE + "/features/diagrams/"), opened);
            ToolStatusRow dot = rig.control("dotStatus");
            dot.show(true, "/usr/bin/dot", true);
            Assertions.assertEquals("dot: found (/usr/bin/dot)", dot.pill().getText());
            assertTrue(
                    SettingsRig.all(dot.node(), Hyperlink.class).stream().noneMatch(Node::isVisible),
                    "the docs link goes once dot is found");
        });
    }

    /**
     * AI Actions says where the API key is kept: the system keychain (a fake one here) once the keys moved there,
     * or settings.json when there is none. The key field shows the keychain's key, and a key typed into it goes
     * to the keychain, not to settings.json.
     */
    @Test
    void theAiPageSaysWhereTheKeyIsKept() throws Exception {
        FakeSecretStore store = new FakeSecretStore();
        FxTestSupport.runOnFx(() -> {
            rig.settings.setApiKeyFor(AiProvider.ANTHROPIC, "sk-ant-FAKE");
            rig.config.shared().useSecretStore(store);
            rig.settings.setAiEnabled(true);
            rig.show();
            Label note = rig.control("aiKeyNote");
            Assertions.assertEquals(tr("settings.ai.apiKeyInKeychain", "Fake Keychain"), note.getText());
            TextField key = rig.control("aiApiKeyField");
            Assertions.assertEquals("sk-ant-FAKE", key.getText());
            SettingsRig.typeAndEnter(key, "sk-ant-TYPED");
            Assertions.assertEquals("", rig.settings.getAiApiKey(), "not in settings.json");
        });
        // The vault writes the keychain on its own thread (never the FX thread): wait for it, then look.
        ApiKeyVault vault = rig.config.shared().apiKeyVault();
        assertTrue(vault != null && vault.awaitWrites(), "the key was written");
        Assertions.assertEquals("sk-ant-TYPED", store.items.get("ai-api-key.anthropic"));
    }

    @Test
    void withoutAKeychainTheAiPageSaysTheKeyIsInTheEncryptedFile() throws Exception {
        FakeSecretStore store = new FakeSecretStore();
        store.available = false;
        FxTestSupport.runOnFx(() -> {
            rig.config.shared().useSecretStore(store);
            rig.show();
            Label note = rig.control("aiKeyNote");
            String file = rig.config.shared().apiKeyVault().filePath().toString();
            Assertions.assertEquals(tr("settings.ai.apiKeyInEncryptedFile", file), note.getText());
            Assertions.assertFalse(note.getText().contains("plain text"));
        });
    }

    /** Codex has its own model: picking it shows Codex's model, and an edit there leaves Anthropic's alone. */
    @Test
    void codexKeepsItsOwnModel() throws Exception {
        FxTestSupport.runOnFx(() -> {
            rig.settings.setAiEnabled(true);
            rig.settings.setAiModelFor(AiProvider.ANTHROPIC, "claude-x");
            rig.settings.setAiModelFor(AiProvider.CODEX, "gpt-x");
            rig.show();
            ComboBox<String> provider = rig.control("aiProviderCombo");
            TextField model = rig.control("aiModelField");
            provider.setValue("codex");
            Assertions.assertEquals("gpt-x", model.getText());
            SettingsRig.typeAndEnter(model, "gpt-y");
            provider.setValue("anthropic");
            Assertions.assertEquals("claude-x", model.getText(), "Anthropic kept its model");
            Assertions.assertEquals("gpt-y", rig.settings.getAiModelCodex());
        });
    }

    private static Node cardOf(Node n) {
        Node c = n;
        while (c != null && !c.getStyleClass().contains("settings-card")) {
            c = c.getParent();
        }
        return c;
    }

    private static boolean isUnder(Node n, Node ancestor) {
        for (Node c = n; c != null; c = c.getParent()) {
            if (c == ancestor) {
                return true;
            }
        }
        return false;
    }
}
