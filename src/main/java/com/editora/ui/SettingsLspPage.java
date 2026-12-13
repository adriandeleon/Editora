package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import com.editora.config.ConfigManager;
import com.editora.config.Settings;
import com.editora.doctor.DoctorProbes;
import com.editora.editor.UiZoom;
import com.editora.install.InstallCatalog;
import com.editora.install.MavenServerInstall;
import com.editora.install.PinnedVersions;
import com.editora.install.XmlServerInstall;
import com.editora.lsp.BashIdeConfig;
import com.editora.lsp.CustomServers;
import com.editora.lsp.HtmlServerSettings;
import com.editora.lsp.LemminxMavenGuard;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspServerRegistry;
import com.editora.lsp.SpringBootServer;
import com.editora.lsp.TypeScriptServer;
import com.editora.lsp.XmlServerSettings;
import com.editora.perf.OffFx;
import com.editora.text.UserLanguages;
import com.editora.ui.SettingsWindow.Card;
import com.editora.ui.SettingsWindow.Category;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Settings → Language Servers: the master switch, the Python card, and one card per server (data-driven over {@link
 * #lspServerUis()}) with its enable switch, command, detection status, Install button and project-override line,
 * plus the per-server rows of {@link SettingsBashRows}, {@link SettingsXmlRows}, {@link SettingsHtmlRows} and {@link
 * SettingsJsToolRows}. The page's controls, its load and the status refresh live here.
 */
final class SettingsLspPage {

    private final SettingsWindow w;
    private final ConfigManager config;
    private final LspManager lspManager;

    SettingsLspPage(SettingsWindow w, ConfigManager config, LspManager lspManager) {
        this.w = w;
        this.config = config;
        this.lspManager = lspManager;
    }

    @Initializer
    void buildControls() {
        lspCheck = new CheckBox(tr("settings.enableLsp"));
        lspCheck.selectedProperty().addListener((obs, was, now) -> {
            config.getSettings().setLspSupport(now);
            w.apply();
            w.refreshToolWindowRows(); // reflect on the Tool Windows page's Problems row
            refreshLspStatus();
        });
        for (LspServerUi srv : lspServerUis()) {
            CheckBox enable = new CheckBox(tr(srv.enableLabelKey()));
            enable.selectedProperty().addListener((obs, was, now) -> {
                if (!w.scopeUi.write("lspEnabled." + srv.id(), now)) {
                    srv.setEnabled().accept(now);
                    w.apply();
                }
            });
            TextField field = new TextField();
            // A server with no default command (Maven's pom.xml server) has only what Install… puts here.
            field.setPromptText(
                    srv.defaultCommand().isBlank() ? tr("settings.lsp.installedPrompt") : srv.defaultCommand());
            w.commitOnEnterOrBlur(
                    field,
                    () -> w.scopeUi.shown(
                            "lspCommands." + srv.id(), srv.getCommand().get()),
                    now -> {
                        if (!w.scopeUi.write("lspCommands." + srv.id(), now)) {
                            srv.setCommand().accept(now);
                        }
                        w.apply();
                        refreshLspStatus();
                    });
            lspEnableChecks.put(srv.id(), enable);
            lspCommandFields.put(srv.id(), field);
        }
    }

    CheckBox lspCheck;
    /** Per-server LSP controls, keyed by server id (data-driven so adding a server is one descriptor). */
    final Map<String, CheckBox> lspEnableChecks = new LinkedHashMap<>();

    final Map<String, TextField> lspCommandFields = new LinkedHashMap<>();
    private final Map<String, ToolStatusRow> lspStatusLabels = new LinkedHashMap<>();

    /** Injected by MainController: runs {@code InstallCoordinator.installServer} for the given LSP server id. */
    private java.util.function.@Nullable Consumer<String> onInstallServer;

    /** Installs a pinned command-line tool (shellcheck/shfmt) from the Bash card's Install buttons. */
    private java.util.function.@Nullable Consumer<String> onInstallTool;

    public void setInstallToolActions(Consumer<String> onInstallTool) {
        this.onInstallTool = onInstallTool;
    }

    /** Wires the per-LSP-server Install buttons (json/bash/yaml/…) to {@code InstallCoordinator.installServer}. */
    public void setInstallServerActions(Consumer<String> onInstallServer) {
        this.onInstallServer = onInstallServer;
    }

    /** The install-language key for an installable LSP server row, or {@code null} (no installer). */
    private static @Nullable String installLangForServer(String serverId) {
        return switch (serverId) {
            case "java" -> "java";
            case "python" -> "python";
            case "typescript" -> "javascript";
            default -> null;
        };
    }

    /**
     * The key a language server's Install button is tracked under. Not the bare server id: the Typst page's
     * button for the {@code typst} CLI is tracked as {@code typst} too, and sharing the key left one of the two
     * buttons out of the map — it never showed "Installed", and the other showed whichever probe came last.
     */
    private static String serverInstallKey(String serverId) {
        return "server:" + serverId;
    }

    /**
     * A row for one of the user's files ({@code language-servers.json}, {@code languages.json}): what it holds now, read
     * again whenever the page is shown, and Edit…, which opens it in the editor (with an example the first time).
     */
    private void userFileRow(Card card, String key, String command, Supplier<String> holds, String words) {
        Label now = new Label();
        now.setWrapText(true);
        Button edit = new Button(tr("settings.lsp.editFile"));
        edit.setOnAction(e -> {
            if (w.runCommand != null) {
                w.stage.hide(); // the file opens in the editor window, behind this one
                w.runCommand.accept(command);
            }
        });
        HBox control = UiZoom.spacing(new HBox(now, edit), 8);
        control.setAlignment(Pos.CENTER_LEFT);
        w.controlRow(card, Category.LSP, tr(key), tr(key + ".desc"), control, words);
        w.settingSyncs.add(s -> now.setText(holds.get()));
    }

    /** The user's servers, as the row shows them: {@code ZLS (zig)}, or that there are none. */
    static String customServersText() {
        List<String> shown = new ArrayList<>();
        for (String id : CustomServers.ids()) {
            CustomServers.Server s = CustomServers.byId(id);
            if (s != null) {
                String languages =
                        String.join(", ", s.languages().stream().sorted().toList());
                shown.add(
                        s.plugin() == null
                                ? s.name() + " (" + languages + ")"
                                : tr("settings.lsp.pluginServer", s.name(), languages, s.plugin()));
            }
        }
        return shown.isEmpty() ? tr("settings.lsp.none") : String.join(", ", shown);
    }

    /** The user's languages that bring a grammar, by name, or that there are none. */
    static String userLanguagesText() {
        List<String> names = UserLanguages.withGrammars().stream()
                .map(l -> l.plugin() == null ? l.name() : tr("settings.lsp.pluginLanguage", l.name(), l.plugin()))
                .sorted()
                .toList();
        return names.isEmpty() ? tr("settings.lsp.none") : String.join(", ", names);
    }

    /** The page's "Language" picker: which server's card shows (made by {@link #build}). */
    @Nullable
    SettingsLanguagePicker languages;

    VBox build() {
        VBox p = w.page(tr("settings.cat.lsp"), tr("settings.lsp.subtitle"));
        Card master = w.card(p, null);
        w.checkRow(
                master,
                Category.LSP,
                lspCheck,
                tr("settings.lsp.hint"),
                "lsp language server protocol enable java typescript python xml json bash diagnostics"
                        + " install jdtls pyright lemminx");
        w.checkRow(
                master,
                Category.LSP,
                w.lspInstallPromptsCheck,
                null,
                "lsp install banner prompt offer language support");
        w.switchRow(
                master,
                Category.LSP,
                "lsp.formatOnSave",
                true,
                Settings::isLspFormatOnSave,
                Settings::setLspFormatOnSave,
                "lsp format formatter formatting on save actions gofmt rustfmt clang-format shfmt");
        userFileRow(
                master,
                "settings.lsp.customServers",
                "lsp.editCustomServers",
                SettingsLspPage::customServersText,
                "lsp language server own custom zls marksman language-servers.json");
        userFileRow(
                master,
                "settings.lsp.userLanguages",
                "languages.editUserLanguages",
                SettingsLspPage::userLanguagesText,
                "language grammar textmate tmlanguage own custom languages.json syntax highlighting");
        // One card per server (UI Kit v1). Twenty-one servers × four controls was a ~84-row flat wall in
        // which it took real effort to see which status line belonged to which enable box. The card is
        // deliberately untitled: the server's own enable checkbox already names it in every locale, and a
        // derived title ("Enable Java (jdtls)" minus "Enable ") would not survive translation.
        // The per-feature LSP switches (inlay hints, code lens, …) live with completion; say where.
        Hyperlink features = new Hyperlink(tr("settings.lsp.featuresLink", Category.COMPLETION.display));
        features.setWrapText(true);
        features.setOnAction(e -> w.sidebar.getSelectionModel().select(Category.COMPLETION));
        w.row(
                p,
                Category.LSP,
                null,
                features,
                "lsp inlay hints code lens semantic highlighting format on type imports");
        w.dependsOn(p, lspCheck);
        // One language at a time: 27 server cards on one page were a wall to scroll through.
        languages = new SettingsLanguagePicker(w, p, tr("settings.lsp.languagePicker.desc"));
        for (LspServerUi srv : lspServerUis()) {
            VBox holder = languages.holder(p, srv.id(), tr("settings.lsp.lang." + srv.id()));
            Card c = w.card(holder, null);
            SettingsDependents.bind(lspCheck.selectedProperty(), c.box());
            CheckBox enable = lspEnableChecks.get(srv.id());
            if (enable != null) { // build() makes one per server
                w.cardRow(
                        c,
                        Category.LSP,
                        SettingsWindow.settingRow(tr(srv.enableLabelKey()), null, SettingsWindow.switchFor(enable)),
                        srv.keywords());
            }
            // The configured command names the row until the refresh has looked at Editora's own copies (off FX).
            ToolStatusRow status = new ToolStatusRow(lspToolName(
                    srv.id(),
                    LspServerRegistry.commandFor(
                            srv.id(), LspServerCommands.commandsForAllServers(config.getSettings()))));
            String langKey = installLangForServer(srv.id());
            if (langKey != null) {
                w.installButtons.put(
                        langKey, status.install(() -> w.installSupport(langKey)).installButton());
            } else if (InstallCatalog.installableServerIds().contains(srv.id())) {
                w.installButtons.put(
                        serverInstallKey(srv.id()),
                        status.install(() -> {
                                    if (onInstallServer != null) {
                                        onInstallServer.accept(srv.id());
                                    }
                                })
                                .installButton());
            }
            lspStatusLabels.put(srv.id(), status);
            String title = tr(srv.commandLabelKey());
            w.toolRows(c, Category.LSP, title, null, lspCommandFields.get(srv.id()), null, status, srv.keywords());
            Label project = SettingsWindow.note("");
            project.setVisible(false);
            project.setWrapText(true);
            project.managedProperty().bind(project.visibleProperty());
            lspProjectLabels.put(srv.id(), project);
            c.body().getChildren().add(project);
            if (LspServerRegistry.JAVA_SERVER_ID.equals(srv.id())) {
                w.checkRow( // every dependency's sources at import; a library tab offers them one at a time anyway
                        c,
                        Category.LSP,
                        w.javaDownloadSourcesCheck,
                        tr("settings.lsp.javaDownloadSources.hint"),
                        "lsp java jdtls library sources download maven gradle dependencies decompiled network");
            }
            if (MAVEN_POM.equals(srv.id())) {
                // What the server adds, what a pom gets without it, and which java runs it; and the
                // Central-index choice that decides whether completion sees more than ~/.m2.
                Label hint = SettingsWindow.note(tr("settings.lsp.mavenPom.hint"));
                hint.setWrapText(true);
                w.cardRow(c, Category.LSP, hint, srv.keywords() + " hint jdk fallback xml artifact");
                w.checkRow(
                        c,
                        Category.LSP,
                        w.mavenCentralIndexCheck,
                        tr("settings.lsp.mavenCentralIndex.hint"),
                        "lsp maven central search pom.xml completion coordinates artifacts remote network");
            }
            if (SpringBootServer.SERVER_ID.equals(srv.id())) {
                // What the server is for and the Java it needs: its card said neither.
                Label hint = SettingsWindow.note(tr("settings.lsp.springBoot.hint"));
                hint.setWrapText(true);
                w.cardRow(c, Category.LSP, hint, srv.keywords() + " hint java 21 jdk tool window");
            }
            if ("bash".equals(srv.id())) {
                SettingsBashRows.add(w, this, c);
            } else if (XmlServerSettings.SERVER_ID.equals(srv.id())) {
                SettingsXmlRows.add(w, c);
            } else if (HtmlServerSettings.SERVER_ID.equals(srv.id())) {
                SettingsHtmlRows.add(w, c); // the server's html.* settings
            } else if (TypeScriptServer.SERVER_ID.equals(srv.id())) {
                typeScriptServerRows(c);
            } else if ("python".equals(srv.id())) {
                // Its own card under the server's, not bound to the LSP switch: Run and Debug use the interpreter too.
                pythonCard(holder);
            }
        }
        return p;
    }

    /**
     * The Python card: the fallback interpreter, a way to the project's own pick and format on
     * save. It sat on the Debugging page's Python card, greyed out while debugging was off — the default — though Run
     * and Pyright use it too.
     */
    private void pythonCard(VBox p) {
        String words = "python interpreter venv virtual environment pyright run debug tests ";
        Card c = w.card(p, tr("settings.lsp.python.title"));
        TextField field = w.debugPage.debugCommandFields.get("python");
        if (field != null) { // build() makes one per adapter
            String title = tr("settings.debug.pythonCommand");
            UiZoom.prefWidth(field, SettingsWindow.PATH_FIELD_WIDTH);
            SettingsWindow.fullValueTip(field, title);
            HBox path = UiZoom.spacing(new HBox(field, w.browseButton(title, field)), 6);
            w.controlRow(
                    c, Category.LSP, title, tr("settings.lsp.pythonInterpreter.desc"), path, words + "path python3");
        }
        Button pick = new Button(tr("settings.lsp.pythonPick"));
        pick.setOnAction(e -> {
            if (w.runCommand != null) {
                w.stage.hide(); // the picker opens in the editor window, behind this one
                w.runCommand.accept("python.selectInterpreter");
            }
        });
        String pickTitle = tr("command.python.selectInterpreter");
        w.controlRow(
                c, Category.LSP, pickTitle, tr("settings.lsp.pythonPick.desc"), pick, words + "select pick project");
        w.switchRow(
                c,
                Category.LSP,
                "lsp.pythonFormatOnSave",
                true,
                Settings::isPythonFormatOnSave,
                Settings::setPythonFormatOnSave,
                words + "format formatter ruff black on save actions");
    }

    /** The TypeScript card's "TypeScript" line (the SDK its server runs). */
    private @Nullable ToolStatusRow typeScriptSdkStatus;

    /** The TypeScript card's own rows: the TypeScript its server runs, and automatic type acquisition. */
    private void typeScriptServerRows(Card c) {
        String words = "lsp typescript javascript node tsserver sdk ";
        typeScriptSdkStatus = new ToolStatusRow("TypeScript").install(() -> w.installSupport("javascript"));
        w.controlRow(
                c,
                Category.LSP,
                tr("settings.lsp.typescriptSdk"),
                tr("settings.lsp.typescriptSdk.desc"),
                typeScriptSdkStatus.node(),
                words + "version found not found install");
        w.switchRow(
                c,
                Category.LSP,
                "lsp.typescriptTypeAcquisition",
                true,
                Settings::isTypescriptTypeAcquisition,
                Settings::setTypescriptTypeAcquisition,
                words + "types npm automatic type acquisition download @types");
        w.intRow(
                c,
                Category.LSP,
                "lsp.typescriptMaxMemory",
                Settings.TYPESCRIPT_MAX_MEMORY,
                1024,
                Settings::getTypescriptMaxMemory,
                Settings::setTypescriptMaxMemory,
                words + "memory heap maxTsServerMemory max-old-space-size out of memory crash large project");
        SettingsJsToolRows.add(w, c); // ESLint, Prettier/Biome and the actions on save
    }

    /** The ShellCheck / shfmt status lines on the Bash card, by tool id. */
    private final Map<String, ToolStatusRow> bashToolStatusLabels = new LinkedHashMap<>();

    private static String toolInstallKey(String toolId) {
        return "tool:" + toolId;
    }

    /**
     * Shows whether the ShellCheck and shfmt the Bash server will run are there (the configured path, else
     * Editora's installed copy, else the name on PATH) — a lookup, no process — and enables their Install buttons.
     */
    private void refreshBashToolStatus() {
        if (bashToolStatusLabels.isEmpty()) {
            return;
        }
        // The window's own: a trusted project's tool paths are the ones that run. Editora's copies
        // and the paths are looked at off the FX thread (PERF-01, Pauta 6.2.0); a later refresh wins.
        // Editora's installed copies are answered from memory here (InstallCatalog.installedToolIfPresent).
        BashIdeConfig tools = w.projectLsp != null
                ? w.projectLsp.bashIdeConfig()
                : LspCoordinator.userBashIde(config.getSettings(), config.getConfigDir());
        List<String> ids = List.copyOf(bashToolStatusLabels.keySet());
        long gen = ++bashToolGen;
        OffFx.then(
                "lsp-status-look",
                () -> {
                    Map<String, String> found = new HashMap<>();
                    for (String id : ids) {
                        found.put(id, DoctorProbes.lookAt(List.of(tools.toolCommand(id))));
                    }
                    return found;
                },
                answer -> {
                    if (gen != bashToolGen) {
                        return;
                    }
                    Map<String, String> found = answer.or(Map.of());
                    bashToolStatusLabels.forEach((toolId, status) -> {
                        String path = found.getOrDefault(toolId, "");
                        status.show(!path.isEmpty(), path, lspCheck.isSelected());
                    });
                });
    }

    /** Which {@link #refreshBashToolStatus} is the latest: an older one's answer is dropped. */
    private long bashToolGen;

    /** Which {@link #refreshLspStatus} is the latest: an older one's answers are dropped. */
    private long lspStatusGen;

    /** What a found server's status line says from the disk, read off the FX thread (PERF-01, Pauta 6.2.0). */
    record StatusLook(
            boolean mavenIncomplete,
            @Nullable String outdated,
            @Nullable String unknown,
            boolean loadsLemminxMaven,
            String where,
            @Nullable String fallback) {

        static StatusLook read(String serverId, List<String> argv, @Nullable Path configDir, boolean found) {
            boolean incomplete = !found && MAVEN_POM.equals(serverId) && mavenInstallIncomplete(argv);
            String outdated = found ? outdatedPin(serverId, argv, configDir) : null;
            String unknown = found ? unknownPin(serverId, argv, configDir) : null;
            boolean lemminxMaven = found && "xml".equals(serverId) && LemminxMavenGuard.loadsLemminxMaven(argv, true);
            String where = found && !MAVEN_POM.equals(serverId) ? DoctorProbes.lookAt(argv) : "";
            where = PinnedVersions.withVersion(serverId, argv, configDir, where);
            String fallback =
                    found && "xml".equals(serverId) ? XmlServerInstall.javaFallbackVersion(argv, configDir) : null;
            return new StatusLook(incomplete, outdated, unknown, lemminxMaven, where, fallback);
        }
    }

    /** A path-with-Browse row for one of the Bash server's tools; blank = Editora's installed copy, else PATH. */
    void bashPathRow(Card c, String key, Function<Settings, String> get, BiConsumer<Settings, String> set) {
        TextField field = new TextField();
        field.setPromptText(tr("settings.lsp.bash." + key + ".prompt"));
        w.settingControls.put("lsp.bash." + key, field);
        w.commitOnEnterOrBlur(field, () -> get.apply(config.getSettings()), now -> {
            set.accept(config.getSettings(), now);
            w.apply();
            refreshLspStatus();
        });
        // Its status row (ShellCheck / shfmt: found, Install…) follows, like every other tool's.
        String toolId = key.replace("Path", "");
        ToolStatusRow status = new ToolStatusRow(InstallCoordinator.toolName(toolId)).install(() -> {
            if (onInstallTool != null) {
                onInstallTool.accept(toolId);
            }
        });
        bashToolStatusLabels.put(toolId, status);
        w.installButtons.put(toolInstallKey(toolId), status.installButton());
        w.toolRows(c, Category.LSP, tr("settings.lsp.bash." + key), null, field, null, status, SettingsBashRows.WORDS);
        w.settingSyncs.add(st -> field.setText(get.apply(st)));
    }

    /** A configurable LSP server's Settings row (data-driven so adding a server is one descriptor). */
    private record LspServerUi(
            String id,
            String defaultCommand,
            String enableLabelKey,
            String commandLabelKey,
            String keywords,
            Consumer<Boolean> setEnabled,
            BooleanSupplier getEnabled,
            Consumer<String> setCommand,
            Supplier<String> getCommand) {}

    /** The six configurable LSP servers, in display order. Lambdas read/write the live {@code Settings}. */
    private List<LspServerUi> lspServerUis() {
        return List.of(
                new LspServerUi(
                        "java",
                        LspServerRegistry.DEFAULT_JAVA_COMMAND,
                        "settings.lsp.enableJava",
                        "settings.lsp.javaCommand",
                        "lsp java jdtls language server found installed not found command path executable",
                        v -> config.getSettings().setJavaLspEnabled(v),
                        () -> config.getSettings().isJavaLspEnabled(),
                        v -> config.getSettings().setJavaLspCommand(v),
                        () -> config.getSettings().getJavaLspCommand()),
                new LspServerUi(
                        "typescript",
                        LspServerRegistry.DEFAULT_TYPESCRIPT_COMMAND,
                        "settings.lsp.enableTypescript",
                        "settings.lsp.typescriptCommand",
                        "lsp typescript javascript language server found installed not found command path",
                        v -> config.getSettings().setTypescriptLspEnabled(v),
                        () -> config.getSettings().isTypescriptLspEnabled(),
                        v -> config.getSettings().setTypescriptLspCommand(v),
                        () -> config.getSettings().getTypescriptLspCommand()),
                new LspServerUi(
                        "python",
                        LspServerRegistry.DEFAULT_PYTHON_COMMAND,
                        "settings.lsp.enablePython",
                        "settings.lsp.pythonCommand",
                        "lsp python pyright language server found installed not found command path executable",
                        v -> config.getSettings().setPythonLspEnabled(v),
                        () -> config.getSettings().isPythonLspEnabled(),
                        v -> config.getSettings().setPythonLspCommand(v),
                        () -> config.getSettings().getPythonLspCommand()),
                new LspServerUi(
                        "xml",
                        LspServerRegistry.DEFAULT_XML_COMMAND,
                        "settings.lsp.enableXml",
                        "settings.lsp.xmlCommand",
                        "lsp xml lemminx language server found installed not found command path executable",
                        v -> config.getSettings().setXmlLspEnabled(v),
                        () -> config.getSettings().isXmlLspEnabled(),
                        v -> config.getSettings().setXmlLspCommand(v),
                        () -> config.getSettings().getXmlLspCommand()),
                // Right after XML: the pom.xml server replaces it for poms.
                new LspServerUi(
                        LspServerRegistry.MAVEN_POM_SERVER_ID,
                        LspServerRegistry.DEFAULT_MAVEN_POM_COMMAND,
                        "settings.lsp.enableMavenPom",
                        "settings.lsp.mavenPomCommand",
                        "lsp maven pom.xml lemminx dependency completion language server found command path",
                        v -> config.getSettings().setMavenPomLspEnabled(v),
                        () -> config.getSettings().isMavenPomLspEnabled(),
                        v -> config.getSettings().setMavenPomLspCommand(v),
                        () -> config.getSettings().getMavenPomLspCommand()),
                new LspServerUi(
                        "json",
                        LspServerRegistry.DEFAULT_JSON_COMMAND,
                        "settings.lsp.enableJson",
                        "settings.lsp.jsonCommand",
                        "lsp json language server found installed not found command path executable",
                        v -> config.getSettings().setJsonLspEnabled(v),
                        () -> config.getSettings().isJsonLspEnabled(),
                        v -> config.getSettings().setJsonLspCommand(v),
                        () -> config.getSettings().getJsonLspCommand()),
                new LspServerUi(
                        "bash",
                        LspServerRegistry.DEFAULT_BASH_COMMAND,
                        "settings.lsp.enableBash",
                        "settings.lsp.bashCommand",
                        "lsp bash shell shellcheck language server found installed not found command path",
                        v -> config.getSettings().setBashLspEnabled(v),
                        () -> config.getSettings().isBashLspEnabled(),
                        v -> config.getSettings().setBashLspCommand(v),
                        () -> config.getSettings().getBashLspCommand()),
                new LspServerUi(
                        "yaml",
                        LspServerRegistry.DEFAULT_YAML_COMMAND,
                        "settings.lsp.enableYaml",
                        "settings.lsp.yamlCommand",
                        "lsp yaml yml language server found installed not found command path executable",
                        v -> config.getSettings().setYamlLspEnabled(v),
                        () -> config.getSettings().isYamlLspEnabled(),
                        v -> config.getSettings().setYamlLspCommand(v),
                        () -> config.getSettings().getYamlLspCommand()),
                new LspServerUi(
                        "go",
                        LspServerRegistry.DEFAULT_GO_COMMAND,
                        "settings.lsp.enableGo",
                        "settings.lsp.goCommand",
                        "lsp go golang gopls language server found installed not found command path",
                        v -> config.getSettings().setGoLspEnabled(v),
                        () -> config.getSettings().isGoLspEnabled(),
                        v -> config.getSettings().setGoLspCommand(v),
                        () -> config.getSettings().getGoLspCommand()),
                new LspServerUi(
                        "rust",
                        LspServerRegistry.DEFAULT_RUST_COMMAND,
                        "settings.lsp.enableRust",
                        "settings.lsp.rustCommand",
                        "lsp rust rust-analyzer cargo language server found installed not found command path",
                        v -> config.getSettings().setRustLspEnabled(v),
                        () -> config.getSettings().isRustLspEnabled(),
                        v -> config.getSettings().setRustLspCommand(v),
                        () -> config.getSettings().getRustLspCommand()),
                new LspServerUi(
                        "php",
                        LspServerRegistry.DEFAULT_PHP_COMMAND,
                        "settings.lsp.enablePhp",
                        "settings.lsp.phpCommand",
                        "lsp php phpactor intelephense language server found installed not found command path",
                        v -> config.getSettings().setPhpLspEnabled(v),
                        () -> config.getSettings().isPhpLspEnabled(),
                        v -> config.getSettings().setPhpLspCommand(v),
                        () -> config.getSettings().getPhpLspCommand()),
                new LspServerUi(
                        "ruby",
                        LspServerRegistry.DEFAULT_RUBY_COMMAND,
                        "settings.lsp.enableRuby",
                        "settings.lsp.rubyCommand",
                        "lsp ruby ruby-lsp solargraph language server found installed not found command path",
                        v -> config.getSettings().setRubyLspEnabled(v),
                        () -> config.getSettings().isRubyLspEnabled(),
                        v -> config.getSettings().setRubyLspCommand(v),
                        () -> config.getSettings().getRubyLspCommand()),
                new LspServerUi(
                        "clangd",
                        LspServerRegistry.DEFAULT_CLANGD_COMMAND,
                        "settings.lsp.enableClangd",
                        "settings.lsp.clangdCommand",
                        "lsp c cpp c++ clangd language server found installed not found command path",
                        v -> config.getSettings().setClangdLspEnabled(v),
                        () -> config.getSettings().isClangdLspEnabled(),
                        v -> config.getSettings().setClangdLspCommand(v),
                        () -> config.getSettings().getClangdLspCommand()),
                new LspServerUi(
                        "html",
                        LspServerRegistry.DEFAULT_HTML_COMMAND,
                        "settings.lsp.enableHtml",
                        "settings.lsp.htmlCommand",
                        "lsp html language server found installed not found command path executable",
                        v -> config.getSettings().setHtmlLspEnabled(v),
                        () -> config.getSettings().isHtmlLspEnabled(),
                        v -> config.getSettings().setHtmlLspCommand(v),
                        () -> config.getSettings().getHtmlLspCommand()),
                new LspServerUi(
                        "css",
                        LspServerRegistry.DEFAULT_CSS_COMMAND,
                        "settings.lsp.enableCss",
                        "settings.lsp.cssCommand",
                        "lsp css scss less language server found installed not found command path",
                        v -> config.getSettings().setCssLspEnabled(v),
                        () -> config.getSettings().isCssLspEnabled(),
                        v -> config.getSettings().setCssLspCommand(v),
                        () -> config.getSettings().getCssLspCommand()),
                new LspServerUi(
                        "kotlin",
                        LspServerRegistry.DEFAULT_KOTLIN_COMMAND,
                        "settings.lsp.enableKotlin",
                        "settings.lsp.kotlinCommand",
                        "lsp kotlin language server jetbrains kotlin-lsp intellij-server gradle found installed not found"
                                + " command path executable",
                        v -> config.getSettings().setKotlinLspEnabled(v),
                        () -> config.getSettings().isKotlinLspEnabled(),
                        v -> config.getSettings().setKotlinLspCommand(v),
                        () -> config.getSettings().getKotlinLspCommand()),
                new LspServerUi(
                        "groovy",
                        LspServerRegistry.DEFAULT_GROOVY_COMMAND,
                        "settings.lsp.enableGroovy",
                        "settings.lsp.groovyCommand",
                        "lsp groovy gvy gls gradle jenkinsfile language server found installed not found command path"
                                + " java jar",
                        v -> config.getSettings().setGroovyLspEnabled(v),
                        () -> config.getSettings().isGroovyLspEnabled(),
                        v -> config.getSettings().setGroovyLspCommand(v),
                        () -> config.getSettings().getGroovyLspCommand()),
                new LspServerUi(
                        "spring-boot",
                        LspServerRegistry.DEFAULT_SPRING_BOOT_COMMAND,
                        "settings.lsp.enableSpringBoot",
                        "settings.lsp.springBootCommand",
                        "lsp spring boot spring-tools application properties yml yaml configuration language server found"
                                + " installed not found command path java jar",
                        v -> config.getSettings().setSpringBootLspEnabled(v),
                        () -> config.getSettings().isSpringBootLspEnabled(),
                        v -> config.getSettings().setSpringBootLspCommand(v),
                        () -> config.getSettings().getSpringBootLspCommand()),
                new LspServerUi(
                        "scala",
                        LspServerRegistry.DEFAULT_SCALA_COMMAND,
                        "settings.lsp.enableScala",
                        "settings.lsp.scalaCommand",
                        "lsp scala metals sbt mill scala-cli bloop bsp language server found installed not found"
                                + " command path java coursier",
                        v -> config.getSettings().setScalaLspEnabled(v),
                        () -> config.getSettings().isScalaLspEnabled(),
                        v -> config.getSettings().setScalaLspCommand(v),
                        () -> config.getSettings().getScalaLspCommand()),
                new LspServerUi(
                        "clojure",
                        LspServerRegistry.DEFAULT_CLOJURE_COMMAND,
                        "settings.lsp.enableClojure",
                        "settings.lsp.clojureCommand",
                        "lsp clojure clojure-lsp clojurescript edn deps lein babashka language server found installed"
                                + " not found command path executable",
                        v -> config.getSettings().setClojureLspEnabled(v),
                        () -> config.getSettings().isClojureLspEnabled(),
                        v -> config.getSettings().setClojureLspCommand(v),
                        () -> config.getSettings().getClojureLspCommand()),
                new LspServerUi(
                        "lua",
                        LspServerRegistry.DEFAULT_LUA_COMMAND,
                        "settings.lsp.enableLua",
                        "settings.lsp.luaCommand",
                        "lsp lua language server found installed not found command path executable",
                        v -> config.getSettings().setLuaLspEnabled(v),
                        () -> config.getSettings().isLuaLspEnabled(),
                        v -> config.getSettings().setLuaLspCommand(v),
                        () -> config.getSettings().getLuaLspCommand()),
                new LspServerUi(
                        "dart",
                        LspServerRegistry.DEFAULT_DART_COMMAND,
                        "settings.lsp.enableDart",
                        "settings.lsp.dartCommand",
                        "lsp dart flutter analysis server language server sdk found installed not found command path"
                                + " executable",
                        v -> config.getSettings().setDartLspEnabled(v),
                        () -> config.getSettings().isDartLspEnabled(),
                        v -> config.getSettings().setDartLspCommand(v),
                        () -> config.getSettings().getDartLspCommand()),
                new LspServerUi(
                        "elixir",
                        LspServerRegistry.DEFAULT_ELIXIR_COMMAND,
                        "settings.lsp.enableElixir",
                        "settings.lsp.elixirCommand",
                        "lsp elixir elixirls elixir-ls mix phoenix erlang language server found installed not found"
                                + " command path executable",
                        v -> config.getSettings().setElixirLspEnabled(v),
                        () -> config.getSettings().isElixirLspEnabled(),
                        v -> config.getSettings().setElixirLspCommand(v),
                        () -> config.getSettings().getElixirLspCommand()),
                new LspServerUi(
                        "powershell",
                        LspServerRegistry.DEFAULT_POWERSHELL_COMMAND,
                        "settings.lsp.enablePowershell",
                        "settings.lsp.powershellCommand",
                        "lsp powershell pwsh ps1 pses editor services psscriptanalyzer language server found installed"
                                + " not found command path executable",
                        v -> config.getSettings().setPowershellLspEnabled(v),
                        () -> config.getSettings().isPowershellLspEnabled(),
                        v -> config.getSettings().setPowershellLspCommand(v),
                        () -> config.getSettings().getPowershellLspCommand()),
                new LspServerUi(
                        "dockerfile",
                        LspServerRegistry.DEFAULT_DOCKERFILE_COMMAND,
                        "settings.lsp.enableDockerfile",
                        "settings.lsp.dockerfileCommand",
                        "lsp dockerfile docker language server found installed not found command path",
                        v -> config.getSettings().setDockerfileLspEnabled(v),
                        () -> config.getSettings().isDockerfileLspEnabled(),
                        v -> config.getSettings().setDockerfileLspCommand(v),
                        () -> config.getSettings().getDockerfileLspCommand()),
                new LspServerUi(
                        "sql",
                        LspServerRegistry.DEFAULT_SQL_COMMAND,
                        "settings.lsp.enableSql",
                        "settings.lsp.sqlCommand",
                        "lsp sql language server found installed not found command path executable",
                        v -> config.getSettings().setSqlLspEnabled(v),
                        () -> config.getSettings().isSqlLspEnabled(),
                        v -> config.getSettings().setSqlLspCommand(v),
                        () -> config.getSettings().getSqlLspCommand()),
                new LspServerUi(
                        "terraform",
                        LspServerRegistry.DEFAULT_TERRAFORM_COMMAND,
                        "settings.lsp.enableTerraform",
                        "settings.lsp.terraformCommand",
                        "lsp terraform hcl terraform-ls language server found installed not found command path",
                        v -> config.getSettings().setTerraformLspEnabled(v),
                        () -> config.getSettings().isTerraformLspEnabled(),
                        v -> config.getSettings().setTerraformLspCommand(v),
                        () -> config.getSettings().getTerraformLspCommand()),
                new LspServerUi(
                        "toml",
                        LspServerRegistry.DEFAULT_TOML_COMMAND,
                        "settings.lsp.enableToml",
                        "settings.lsp.tomlCommand",
                        "lsp toml taplo language server found installed not found command path executable",
                        v -> config.getSettings().setTomlLspEnabled(v),
                        () -> config.getSettings().isTomlLspEnabled(),
                        v -> config.getSettings().setTomlLspCommand(v),
                        () -> config.getSettings().getTomlLspCommand()),
                new LspServerUi(
                        "csharp",
                        LspServerRegistry.DEFAULT_CSHARP_COMMAND,
                        "settings.lsp.enableCsharp",
                        "settings.lsp.csharpCommand",
                        "lsp c# csharp csharp-ls dotnet language server found installed not found command path",
                        v -> config.getSettings().setCsharpLspEnabled(v),
                        () -> config.getSettings().isCsharpLspEnabled(),
                        v -> config.getSettings().setCsharpLspCommand(v),
                        () -> config.getSettings().getCsharpLspCommand()),
                new LspServerUi(
                        "typst",
                        LspServerRegistry.DEFAULT_TYPST_COMMAND,
                        "settings.lsp.enableTypst",
                        "settings.lsp.typstCommand",
                        "lsp typst tinymist language server found installed not found command path executable",
                        v -> config.getSettings().setTypstLspEnabled(v),
                        () -> config.getSettings().isTypstLspEnabled(),
                        v -> config.getSettings().setTypstLspCommand(v),
                        () -> config.getSettings().getTypstLspCommand()),
                new LspServerUi(
                        "astro",
                        LspServerRegistry.DEFAULT_ASTRO_COMMAND,
                        "settings.lsp.enableAstro",
                        "settings.lsp.astroCommand",
                        "lsp astro astro-ls web components language server found installed command path",
                        v -> config.getSettings().setAstroLspEnabled(v),
                        () -> config.getSettings().isAstroLspEnabled(),
                        v -> config.getSettings().setAstroLspCommand(v),
                        () -> config.getSettings().getAstroLspCommand()));
    }

    /** Per LSP server card: what this window's project file overrides (hidden when it overrides nothing). */
    private final Map<String, Label> lspProjectLabels = new HashMap<>();

    private Function<String, @Nullable String> lspProjectNotes = id -> null;

    /** Injected by MainController: the project-override line for a server id, or null. */
    void setLspProjectNotes(Function<String, @Nullable String> notes) {
        this.lspProjectNotes = notes;
    }

    void refreshLspStatus() {
        refreshBashToolStatus();
        lspProjectLabels.forEach((id, label) -> {
            String text = lspProjectNotes.apply(id);
            label.setText(text == null ? "" : text);
            label.setVisible(text != null);
        });
        if (lspManager == null || lspStatusLabels.isEmpty()) {
            return;
        }
        // Probe the commands this page shows, without configuring the manager. This window must not
        // (re)configure it: doing so with the global commands replaced a trusted project's override and
        // shut its running server down every time Settings was merely opened. Which of them is Editora's own
        // copy is looked at off the FX thread (PERF-01, Pauta 6.2.0); the rows say "checking" until it lands.
        long gen = ++lspStatusGen;
        lspStatusLabels.values().forEach(ToolStatusRow::checking);
        OffFx.then(
                "lsp-own-copies",
                () -> LspServerCommands.launchCommandsForAllServers(config.getSettings(), config.getConfigDir()),
                looked -> {
                    if (gen == lspStatusGen) {
                        refreshLspStatus(looked.or(Map.of()), gen);
                    }
                });
    }

    /** {@link #refreshLspStatus()} once every server's launch command is known ({@code shown}). */
    private void refreshLspStatus(Map<String, String> shown, long gen) {
        TypeScriptSdkStatus.refresh(
                typeScriptSdkStatus,
                lspArgv(TypeScriptServer.SERVER_ID, shown),
                config.getConfigDir(),
                lspCheck.isSelected());
        for (LspServerUi srv : lspServerUis()) {
            ToolStatusRow status = lspStatusLabels.get(srv.id());
            if (status == null) {
                continue;
            }
            List<String> argv = lspArgv(srv.id(), shown);
            status.tool(lspToolName(srv.id(), argv));
            status.checking();
            lspManager.detectCommand(
                    srv.id(),
                    shown.getOrDefault(srv.id(), ""),
                    found -> { // blank = default
                        // Receipts, fingerprints and paths off the FX thread (PERF-01, Pauta 6.2.0); a later refresh
                        // wins.
                        Path configDir = config.getConfigDir();
                        OffFx.then(
                                "lsp-status-look", () -> StatusLook.read(srv.id(), argv, configDir, found), answer -> {
                                    StatusLook look = answer.value();
                                    if (gen == lspStatusGen && look != null) {
                                        showServerStatus(srv.id(), argv, status, found, look);
                                    }
                                });
                    });
        }
    }

    /** Shows server {@code serverId}'s status line from what {@link StatusLook} read. */
    private void showServerStatus(
            String serverId, List<String> argv, ToolStatusRow status, boolean found, StatusLook look) {
        if (look.mavenIncomplete()) {
            // The folder is there but lacks jars (the upstream bundle without the ones it leaves out, or a wiped
            // install): not "not found" — "incomplete", with Install… to repair.
            status.showProblem(tr("settings.lsp.mavenIncomplete", lspToolName(serverId, argv)), lspCheck.isSelected());
            return;
        }
        String outdated = look.outdated();
        if (outdated != null) { // "Installed" over what Doctor offers to update
            status.showProblem(
                    tr("settings.lsp.pinOutdated", lspToolName(serverId, argv), outdated), lspCheck.isSelected());
            return;
        }
        String unknown = look.unknown();
        if (unknown != null) { // an install from before the pin: Doctor says Update too (A7)
            String name = lspToolName(serverId, argv); // a warning there too, so amber here (A26)
            status.showWarning(
                    tr("settings.lsp.pinUnknownShort", name, unknown), tr("settings.lsp.pinUnknown", name, unknown));
            return;
        }
        if (found && xmlRefused(serverId, look.loadsLemminxMaven())) { // not started at all
            status.showProblem(tr("settings.lsp.xmlLoadsMaven", lspToolName(serverId, argv)), lspCheck.isSelected());
            return;
        }
        String crash = found && w.projectLsp != null ? w.projectLsp.serverCrash(serverId) : null;
        if (crash != null) { // found, but it exits before it is ready: not "Installed" (XML A4)
            String name = lspToolName(serverId, argv);
            status.showProblem(tr("settings.lsp.crashing", name, crash), lspCheck.isSelected());
            return;
        }
        String where = look.where();
        String fallback = look.fallback();
        if (fallback != null) { // the pom bundle's Java lemminx, not the pinned native build (A32)
            where = tr("lsp.xml.javaFallback", fallback) + " — " + where;
        }
        status.show(found, where, lspCheck.isSelected());
    }

    /**
     * The pinned release, as shown, when {@code argv} runs Editora's own copy of {@code serverId}'s server and that
     * copy is older than it; else null. A copy from elsewhere is not one Install… replaces. File lookups only.
     */
    static @Nullable String outdatedPin(String serverId, List<String> argv, @Nullable Path configDir) {
        return pinIs(serverId, argv, configDir, PinnedVersions.Freshness.OUTDATED);
    }

    /**
     * The pinned release, as shown, when {@code argv} runs Editora's own copy of {@code serverId}'s server and that
     * copy was installed before Editora recorded versions, so which release it is cannot be told — what Doctor offers
     * to Update; else null.
     */
    static @Nullable String unknownPin(String serverId, List<String> argv, @Nullable Path configDir) {
        return pinIs(serverId, argv, configDir, PinnedVersions.Freshness.UNKNOWN);
    }

    private static @Nullable String pinIs(
            String serverId, List<String> argv, @Nullable Path configDir, PinnedVersions.Freshness freshness) {
        var pin = PinnedVersions.forServer(serverId).orElse(null);
        if (pin == null || configDir == null || argv.isEmpty()) {
            return null;
        }
        List<String> tokens = new ArrayList<>(argv); // a classpath token names the Maven server's folder
        tokens.add(DoctorProbes.resolvedPath(argv));
        boolean editoras = PinnedVersions.anyInside(tokens, configDir.resolve(pin.destSubpath()));
        return editoras && PinnedVersions.installedFreshness(pin, configDir) == freshness ? pin.label() : null;
    }

    /**
     * Whether Editora will not start the XML command {@code argv} — it loads lemminx-maven — or this window's project
     * command was refused for that. File lookups only.
     */
    private boolean xmlRefused(String serverId, boolean loadsLemminxMaven) {
        if (!"xml".equals(serverId)) {
            return false;
        }
        LspCoordinator.ServerTrouble trouble = w.projectLsp == null ? null : w.projectLsp.serverTrouble(serverId);
        return (trouble != null && trouble.refused()) || loadsLemminxMaven;
    }

    /** Whether the Maven server's {@code java -cp "<dir>/*"} folder exists but lacks required jars. Pure (file lookups). */
    static boolean mavenInstallIncomplete(List<String> argv) {
        return MavenServerInstall.classpathDir(argv)
                .filter(Files::isDirectory)
                .map(dir -> !MavenServerInstall.complete(dir))
                .orElse(false);
    }

    private static final String MAVEN_POM = LspServerRegistry.MAVEN_POM_SERVER_ID;

    /** The argv the LSP page shows for {@code serverId}: its global command, blank ⇒ the default. */
    private static List<String> lspArgv(String serverId, Map<String, String> shown) {
        return LspServerRegistry.commandFor(serverId, shown);
    }

    /** The program a server runs, as its pill names it: the display-name table first (the pom.xml server runs
     *  through java; the native XML download is platform-suffixed — Maven review C14), else the command's name. */
    private static String lspToolName(String serverId, List<String> argv) {
        String named = LspServerRegistry.displayNameFor(serverId, argv); // `node …` names HTML (A15)
        return named != null ? named : ToolStatusRow.toolName(argv, serverId);
    }

    void load(Settings settings) {
        lspCheck.setSelected(settings.isLspSupport());
        for (LspServerUi srv : lspServerUis()) {
            CheckBox enable = lspEnableChecks.get(srv.id());
            if (enable != null) {
                enable.setSelected(srv.getEnabled().getAsBoolean());
            }
            TextField field = lspCommandFields.get(srv.id());
            if (field != null) {
                field.setText(srv.getCommand().get());
            }
        }
        refreshLspStatus();
    }

    void syncLspCheck() {
        boolean prev = w.loading;
        w.loading = true;
        try {
            lspCheck.setSelected(config.getSettings().isLspSupport());
        } finally {
            w.loading = prev;
        }
        w.refreshToolWindowRows(); // refresh the Problems and Debug row gates
        refreshLspStatus();
    }
}
