package com.editora.ui;

import java.lang.ref.WeakReference;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.BiPredicate;
import java.util.function.Consumer;

import javafx.stage.Stage;

import com.editora.config.ConfigManager;
import com.editora.doctor.DoctorProbes;
import com.editora.editor.EditorBuffer;
import com.editora.install.InstallCatalog;
import com.editora.install.TypeScriptServerInstall;
import com.editora.install.VersionFloor;
import com.editora.install.WebServerInstall;
import com.editora.lsp.CustomServers;
import com.editora.lsp.LspServerRegistry;
import com.editora.lsp.SpringBootServer;
import com.editora.lsp.StartRefusal;
import com.editora.perf.OffFx;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/** Offers language-support installation and remembers dismissed buffer prompts. */
final class InstallPromptCoordinator {
    interface Host {
        Stage stage();

        ConfigManager config();

        OverlayHost overlayHost();

        InstallCoordinator installCoordinator();

        WindowChromeCoordinator chrome();

        MermaidCoordinator mermaid();

        LspCoordinator lspCoordinator();

        boolean isLocalBuffer(EditorBuffer b);

        boolean lspEnabled();

        /** Turns the language-server feature on (the Python banner's "Turn on"). */
        default void turnOnLsp() {}

        /** Opens Settings on the language-server page (a configured server command was not found, B8). */
        default void openLspSettings() {}

        /**
         * Opens where {@code serverId}'s command is set: its card in Settings, or {@code language-servers.json} for a
         * server of the user's own.
         */
        default void openServerSettings(String serverId) {
            openLspSettings();
        }
    }

    /**
     * The languages whose first file in this window already asked to turn language servers on: Python (review
     * B15), XML and shell — asked once each, answered or not.
     */
    private final Set<String> turnOnOffered = new HashSet<>();

    /** The buffer showing that offer until it is answered (weakly: a closed tab lets it go). */
    private WeakReference<EditorBuffer> turnOnOfferBuffer = new WeakReference<>(null);

    private final Set<EditorBuffer> installDismissed = Collections.newSetFromMap(new WeakHashMap<>());

    /**
     * What "Not now" was said to in this window, by server id (or language bundle): every file of that kind stops
     * asking until the window closes. Per tab, the XML banner came back on every XML and SVG file (XML review
     * A17/C12).
     */
    private final Set<String> dismissedKinds = new HashSet<>();

    private final Host host;

    InstallPromptCoordinator(Host host) {
        this.host = host;
    }

    /**
     * Shows the in-editor "install language support?" banner on {@code buffer} when the file's language has an
     * installer (Java/Python/JS/Mermaid), the relevant feature is enabled but that language server (or the
     * Mermaid CLI) isn't installed, the user hasn't dismissed it for this buffer, and the master nudge toggle
     * is on. Otherwise it hides the banner. Driven on tab switch / addBuffer / after an install.
     */
    void maybeOfferInstall(@Nullable EditorBuffer buffer) {
        if (buffer == null) {
            return;
        }
        if (!installPromptsEligible(buffer)) {
            buffer.showInstallBar(false);
            return;
        }
        // Language servers are off (the default): the first Python, XML or shell file this window opens asks once
        // whether to turn them on, since nothing else says their code intelligence exists (review B15, XML review
        // C13, Bash review C8).
        if (!host.lspEnabled() && buffer == turnOnOfferBuffer.get()) {
            return; // still unanswered: the offer stays on its tab
        }
        String turnOnKind = host.lspEnabled() || host.chrome().simpleModeActive() ? null : turnOnKind(buffer);
        if (turnOnKind != null && turnOnOffered.add(turnOnKind)) {
            turnOnOfferBuffer = new WeakReference<>(buffer);
            buffer.setInstallPrompt(
                    tr(turnOnMessageKey(turnOnKind)),
                    tr("install.banner.turnOn"),
                    () -> {
                        turnOnOfferBuffer.clear();
                        buffer.showInstallBar(false);
                        host.turnOnLsp();
                    },
                    () -> {
                        turnOnOfferBuffer.clear();
                        buffer.showInstallBar(false);
                    });
            buffer.showInstallBar(true);
            return;
        }
        // A pom.xml prefers the Maven-aware server (JVM lemminx + lemminx-maven). When that one is missing, the pom
        // is served by the plain XML server, so the "already served" check below would hide the offer for good —
        // it is asked first.
        if (offerPomServer(buffer)) {
            return;
        }
        // A Spring Boot project's application.properties or .yml: its own server, asked first for the same reason (a
        // .yml is otherwise served by the YAML server, which knows nothing of Spring Boot's keys).
        if (offerSpringBootServer(buffer)) {
            return;
        }
        // A shell script whose server is there but whose ShellCheck or shfmt is not: no problems, no formatting, and
        // nothing on screen said why. Asked whether or not the server already serves it.
        if (offerShellTools(buffer)) {
            return;
        }
        // A copy of the HTML server from an earlier `npm install -g`: its <script> has no DOM library (HTML 2 A108).
        if (offerOwnWebCopy(buffer)) {
            return;
        }
        // The TypeScript server is there but was not started: no TypeScript it may run (only a TypeScript 7, which has
        // no tsserver, or none beside it). Install brings Editora's own.
        if (offerOwnTypeScript(buffer)) {
            return;
        }
        // A live LSP session already serving this file ⇒ its server is present; never nag.
        if (host.lspCoordinator().isManaged(buffer.getPath())) {
            buffer.showInstallBar(false);
            return;
        }
        // The rich bundles (Java/Python/JS LSP+DAP, Mermaid CLI) first…
        Optional<InstallCatalog.Lang> lang = InstallCatalog.forBufferLanguage(buffer.getLanguage());
        String custom = lang.isPresent() && langSupportMissing(lang.get())
                ? host.lspCoordinator().customServerCommand(bundleServerId(lang.get()))
                : null;
        if (custom != null) {
            // The user chose another server (pylsp, basedpyright, a path) and it is missing: installing the
            // bundle would install Pyright and leave that setting pointing at nothing.
            offerSettings(buffer, "lang:" + lang.get().name(), custom);
            return;
        }
        if (lang.isPresent() && langSupportMissing(lang.get())) {
            InstallCatalog.Lang l = lang.get();
            offerInstall(
                    buffer,
                    "lang:" + l.name(),
                    tr("install.banner.message", tr("install.lang." + l.name().toLowerCase(Locale.ROOT))),
                    cb -> host.installCoordinator().installSupport(l, cb));
            return;
        }
        // …then the LSP-only servers (json/bash/yaml/dockerfile/toml/typst/…). This offers the *language
        // server* (code intelligence) — distinct from a language's render/run tool that may already work
        // (e.g. the typst preview renders via the typst CLI even when tinymist isn't installed), so the
        // banner says "language server", not "language support".
        // Only for a server that is switched on: one the user turned off is not asked about, and installing it
        // would still run nothing.
        String serverId = LspServerRegistry.serverIdFor(buffer.getLanguage());
        if (serverId != null
                && host.lspEnabled()
                && host.lspCoordinator().serverEnabled(serverId)
                && host.lspCoordinator().isServerMissing(serverId)
                && InstallCatalog.installableServerIds().contains(serverId)) {
            String id = serverId;
            String customCommand = host.lspCoordinator().customServerCommand(id);
            if (customCommand != null) {
                // The user's own command for it is missing: Install would replace that setting with Editora's
                // download, so lead to Settings instead, as for the language bundles.
                offerSettings(buffer, id, customCommand);
                return;
            }
            offerInstall(
                    buffer,
                    id,
                    serverInstallMessage(id),
                    cb -> host.installCoordinator().installServer(id, cb));
            if (WebServerInstall.serves(id)) {
                // Its Install runs npm: without it, say what to install first rather than after a click (HTML A9).
                host.installCoordinator().whenPrereqsMissing(id, names -> {
                    if (buffer.isInstallBarShown() && !dismissedKinds.contains(id)) {
                        offerInstall(
                                buffer,
                                id,
                                tr(
                                        "install.banner.webServerNoNpm",
                                        host.installCoordinator().serverName(id),
                                        names),
                                cb -> host.installCoordinator().installServer(id, cb));
                    }
                });
            }
            return;
        }
        if (serverId != null
                && host.lspEnabled()
                && host.lspCoordinator().serverEnabled(serverId)
                && host.lspCoordinator().isServerMissing(serverId)) {
            // One Editora cannot install (Dart, PowerShell, a server of the user's own): said all the same, with the
            // command it looked for and where that is set. Nothing was shown (LSP/DAP review 2026-12-06, U15).
            offerNotFound(buffer, serverId);
            return;
        }
        buffer.showInstallBar(false);
    }

    /**
     * The banner of a server that is switched on but not found, which Editora cannot install: it names the server
     * and the program looked for, and its button opens where that command is set (the server's Settings card, or
     * {@code language-servers.json} for the user's own). "Not now" holds for every file of that server until the
     * window closes, as for an Install offer.
     */
    private void offerNotFound(EditorBuffer buffer, String serverId) {
        if (dismissedKinds.contains(serverId)) {
            buffer.showInstallBar(false);
            return;
        }
        LspCoordinator lsp = host.lspCoordinator();
        List<String> argv = lsp.serverArgv(serverId);
        String program = argv.isEmpty() ? serverId : argv.get(0);
        boolean own = CustomServers.byId(serverId) != null;
        buffer.setInstallPrompt(
                tr("install.banner.serverNotFound", lsp.serverLabel(serverId), program),
                own ? tr("install.banner.openFile", CustomServers.FILE_NAME) : tr("install.banner.openSettings"),
                () -> host.openServerSettings(serverId),
                () -> {
                    dismissedKinds.add(serverId);
                    installDismissed.add(buffer);
                    buffer.showInstallBar(false);
                });
        buffer.showInstallBar(true);
    }

    /**
     * The pom.xml server's own offer, made whether or not the plain XML server already serves the pom: Install
     * (with what it adds and downloads) when the Maven server is switched on and not installed, or Settings… when
     * the user's own command for it is missing (Install would overwrite it). For a pom kept on the plain XML server
     * because its folder is not trusted the offer says that too — once installed, the server runs only in folders
     * you trust — and no trust notice asks for a feature that is not installed. True when
     * this decided the banner.
     */
    private boolean offerPomServer(EditorBuffer buffer) {
        String pomServer = LspServerRegistry.MAVEN_POM_SERVER_ID;
        Path path = buffer.getPath();
        boolean isPom = path != null
                && path.getFileName() != null
                && LspServerRegistry.isPomFile(path.getFileName().toString());
        LspCoordinator lsp = host.lspCoordinator();
        if (!isPom
                || !host.lspEnabled()
                || !lsp.serverEnabled(pomServer)
                || !lsp.isServerMissing(pomServer)
                || !InstallCatalog.installableServerIds().contains(pomServer)) {
            return false;
        }
        String custom = lsp.customServerCommand(pomServer);
        if (custom == null && lsp.pomTrustUnknown(buffer)) {
            // Which offer it is depends on the folder's trust, asked by the pom's root: looked for off the FX
            // thread (PERF-01, Pauta 6.2.0). Decided when it lands.
            lsp.afterRootLearned(buffer, () -> maybeOfferInstall(buffer));
            return true;
        }
        if (custom != null) {
            offerSettings(buffer, pomServer, custom);
        } else {
            offerInstall(
                    buffer,
                    pomServer,
                    tr(
                            lsp.pomWithheldUntrusted(buffer)
                                    ? "install.banner.mavenPomServerUntrusted"
                                    : "install.banner.mavenPomServer",
                            InstallCatalog.LEMMINX_MAVEN_VERSION,
                            InstallCatalog.LEMMINX_MAVEN_DOWNLOAD_MB),
                    cb -> host.installCoordinator().installServer(pomServer, cb));
        }
        return true;
    }

    /**
     * The Spring Boot server's offer, for a configuration file of a Spring Boot project when that server is switched
     * on and not installed: Install (what it adds, its size, where from), or Settings… when the user's own command
     * for it is missing. While the project is still being looked at, no offer yet: it is made when that lands.
     */
    private boolean offerSpringBootServer(EditorBuffer buffer) {
        String server = SpringBootServer.SERVER_ID;
        LspCoordinator lsp = host.lspCoordinator();
        if (!host.lspEnabled()
                || !lsp.serverEnabled(server)
                || !lsp.isServerMissing(server)
                || !lsp.isSpringBootConfig(buffer)) {
            return false;
        }
        String custom = lsp.customServerCommand(server);
        if (custom != null) {
            offerSettings(buffer, server, custom);
        } else {
            offerInstall(
                    buffer,
                    server,
                    tr(
                            "install.banner.springBootServer",
                            InstallCatalog.SPRING_BOOT_LS_VERSION,
                            InstallCatalog.SPRING_BOOT_LS_DOWNLOAD_MB),
                    cb -> host.installCoordinator().installServer(server, cb));
        }
        return true;
    }

    /** The servers whose first file asks to turn language servers on (besides Python's, asked by its buffer). */
    static final Set<String> TURN_ON_SERVERS = Set.of("xml", "bash", "html", "css");

    /**
     * Which language's first file asks to turn language servers on: {@code python}, or {@code xml}, {@code bash} (a
     * shell script, Bash review C8), {@code html} or {@code css} unless that server is switched off
     * (Python's too: "Turn on" started nothing for a switched-off Pyright); else null.
     */
    private @Nullable String turnOnKind(EditorBuffer buffer) {
        if (buffer.isPython()) {
            return host.lspCoordinator().serverEnabled("python") ? "python" : null;
        }
        String server = LspServerRegistry.serverIdFor(buffer.getLanguage());
        if (server == null || !TURN_ON_SERVERS.contains(server)) {
            return null;
        }
        return host.lspCoordinator().serverEnabled(server) ? server : null;
    }

    /** The words of the "turn on code intelligence?" offer for {@link #turnOnKind}. */
    static String turnOnMessageKey(String kind) {
        return switch (kind) {
            case "python" -> "install.banner.enablePython";
            case "bash" -> "install.banner.enableShell";
            case "html" -> "install.banner.enableHtml";
            case "css" -> "install.banner.enableCss";
            default -> "install.banner.enableXml";
        };
    }

    /**
     * The banner of a shell script whose Bash server is installed but whose ShellCheck or shfmt is not: Install
     * fetches Editora's pinned copies of what is missing. The once-per-window echo line it
     * replaces was overwritten by the server's start-up status a second later (A4). A tool whose command is blank is
     * switched off and not asked about. True when this decided the banner.
     */
    private boolean offerShellTools(EditorBuffer buffer) {
        LspCoordinator lsp = host.lspCoordinator();
        if (!host.lspEnabled()
                || !"bash".equals(LspServerRegistry.serverIdFor(buffer.getLanguage()))
                || !lsp.serverEnabled("bash")
                || !lsp.isServerAvailable("bash")) {
            return false;
        }
        List<List<String>> unknown = InstallCatalog.PINNED_TOOL_IDS.stream()
                .map(lsp::bashToolCommand)
                .filter(cmd -> !cmd.isBlank())
                .map(List::of)
                .filter(cmd -> !DoctorProbes.known(cmd))
                .toList();
        if (!unknown.isEmpty()) {
            // Whether each tool is there is looked at off the FX thread first (PERF-01, Pauta 6.2.0); the banner
            // is decided when the look lands, if the script is still the one shown.
            OffFx.then(
                    "shell-tools-look",
                    () -> {
                        unknown.forEach(DoctorProbes::lookAt);
                        return Boolean.TRUE;
                    },
                    looked -> {
                        if (unknown.stream().allMatch(DoctorProbes::known)) {
                            maybeOfferInstall(buffer);
                        }
                    });
            return false;
        }
        List<String> missing = InstallCatalog.PINNED_TOOL_IDS.stream()
                .filter(id -> !lsp.bashToolCommand(id).isBlank() && !lsp.bashToolFound(id))
                .toList();
        if (missing.isEmpty()) {
            return false;
        }
        String key = missing.size() > 1
                ? "install.banner.shellTools"
                : "shellcheck".equals(missing.get(0))
                        ? "install.banner.shellcheckMissing"
                        : "install.banner.shfmtMissing";
        offerInstall(
                buffer, "bash-tools", tr(key), cb -> host.installCoordinator().installTools(missing, cb));
        return true;
    }

    /**
     * The install banner's words for an LSP-only server: for XML, what the server adds and what Install downloads
     * from where; for Bash and the HTML/CSS/JSON package, what Install brings and needs; for the
     * others, that it is not installed.
     */
    private String serverInstallMessage(String serverId) {
        if ("xml".equals(serverId)) {
            return tr(
                    "install.banner.xmlServer",
                    InstallCatalog.LEMMINX_SERVER_VERSION,
                    InstallCatalog.LEMMINX_DOWNLOAD_MB);
        }
        if ("bash".equals(serverId)) {
            // what Install brings and needs: a pinned server that wants Node.js 20, and the two tools (C8/A6)
            return tr("install.banner.bashServer", InstallCatalog.BASH_LS_VERSION, VersionFloor.NODE_BASH_LS.minimum());
        }
        if (WebServerInstall.serves(serverId)) {
            // what it adds, what Install runs and needs, and what else the one package brings
            return tr(
                    "install.banner.webServer",
                    host.installCoordinator().serverName(serverId),
                    InstallCatalog.WEB_LS_VERSION);
        }
        return tr("install.banner.serverMessage", host.installCoordinator().serverName(serverId));
    }

    /** The banner for a configured server command that is not there: Settings…, not Install. */
    private void offerSettings(EditorBuffer buffer, String kind, String command) {
        if (dismissedKinds.contains(kind)) {
            buffer.showInstallBar(false);
            return;
        }
        buffer.setInstallPrompt(
                tr("install.banner.commandMissing", command),
                tr("install.banner.openSettings"),
                host::openLspSettings,
                () -> {
                    dismissedKinds.add(kind);
                    installDismissed.add(buffer);
                    buffer.showInstallBar(false);
                });
        buffer.showInstallBar(true);
    }

    /**
     * The banner of a JavaScript or TypeScript file whose server Editora did not start because there is no TypeScript
     * it may run ({@link com.editora.lsp.StartRefusal.Kind#NO_TYPESCRIPT}): only a TypeScript 7, which has no
     * tsserver, or none at all beside the server. Install puts Editora's own typescript-language-server and
     * TypeScript into its own folder (never {@code npm install -g}); that TypeScript is then preferred whatever the
     * server's command, so a command of the user's own is left as it is. Before, only a status line said so, cut off
     * before its action. True when this decided the banner.
     */
    private boolean offerOwnTypeScript(EditorBuffer buffer) {
        if (!host.lspEnabled()) {
            return false;
        }
        StartRefusal refused = host.lspCoordinator().noTypeScriptFor(buffer);
        if (refused == null) {
            return false;
        }
        String step = TypeScriptServerInstall.PROGRAM;
        offerInstall(
                buffer,
                "typescript-sdk",
                refused.detail().isBlank()
                        ? tr(
                                "install.banner.typeScriptNone",
                                InstallCatalog.TYPESCRIPT_VERSION,
                                InstallCatalog.TYPESCRIPT_LS_VERSION)
                        : tr(
                                "install.banner.typeScriptNoTsserver",
                                refused.detail(),
                                InstallCatalog.TYPESCRIPT_VERSION,
                                InstallCatalog.TYPESCRIPT_LS_VERSION),
                // the server step alone, not the debugger of the JavaScript bundle; again even if a copy is there
                cb -> host.installCoordinator().installSupport(InstallCatalog.Lang.JAVASCRIPT, step, step, cb));
        return true;
    }

    /** {@link com.editora.install.WebServerInstall#foreignCopyWithoutLibs}; a test resolves the command itself. */
    BiPredicate<List<String>, Path> foreignWebCopy = WebServerInstall::foreignCopyWithoutLibs;

    /** Whether this window has looked at which HTML server copy runs (once: it reads files). */
    private boolean ownWebCopyChecked;

    /** The buffer showing the "Update to Editora's own copy" offer until it is answered. */
    private WeakReference<EditorBuffer> ownWebCopyBuffer = new WeakReference<>(null);

    /**
     * Once per window, on an HTML file served by a vscode-langservers-extracted that is not Editora's own and has no
     * TypeScript libraries (every earlier {@code npm install -g} of it): JavaScript in {@code <script>} then gets no DOM
     * completion, and only Doctor said so. The banner's Update installs Editora's copy, as Doctor's does, and the
     * running servers move to it. Not for the user's own command, which Update would not change.
     */
    private boolean offerOwnWebCopy(EditorBuffer buffer) {
        String id = "html";
        if (buffer == ownWebCopyBuffer.get()) {
            return true; // still unanswered: the offer stays on its tab
        }
        if (ownWebCopyChecked
                || !id.equals(LspServerRegistry.serverIdFor(buffer.getLanguage()))
                || !host.lspEnabled()
                || !host.lspCoordinator().serverEnabled(id)
                || host.lspCoordinator().isServerMissing(id)
                || host.lspCoordinator().customServerCommand(id) != null) {
            return false;
        }
        ownWebCopyChecked = true;
        // The copy's package.json files are read off the FX thread (PERF-01, Pauta 6.2.0); the offer shows when
        // they answer, if that tab shows no other banner by then.
        List<String> argv = host.lspCoordinator().serverArgv(id);
        Path configDir = host.config().getConfigDir();
        WeakReference<EditorBuffer> asked = new WeakReference<>(buffer);
        boolean[] shown = {false};
        boolean[] returned = {false};
        OffFx.then("html-server-look", () -> foreignWebCopy.test(argv, configDir), foreign -> {
            EditorBuffer still = asked.get();
            // answered at once: shown as before; answered later: only over no other banner
            if (foreign.or(false) && still != null && (!returned[0] || !still.isInstallBarShown())) {
                showOwnWebCopyOffer(still, id);
                shown[0] = true;
            }
        });
        returned[0] = true;
        return shown[0]; // true only when the answer was there at once
    }

    private void showOwnWebCopyOffer(EditorBuffer buffer, String id) {
        ownWebCopyBuffer = new WeakReference<>(buffer);
        buffer.setInstallPrompt(
                tr("install.banner.htmlNoTsLibs"),
                tr("install.banner.update"),
                () -> {
                    buffer.setInstallBarBusy(true);
                    host.installCoordinator().installServer(id, true, ok -> {
                        buffer.setInstallBarBusy(false);
                        if (ok) {
                            ownWebCopyBuffer.clear();
                            buffer.showInstallBar(false);
                        }
                    });
                },
                () -> {
                    ownWebCopyBuffer.clear();
                    buffer.showInstallBar(false);
                });
        buffer.showInstallBar(true);
    }

    /** Builds + shows the install banner for {@code buffer} with its message and an install trigger that is
     *  handed a settled-callback (so it can spin the banner + hide on success). "Not now" holds for every file
     *  of the same {@code kind} (a server id, or {@code lang:<bundle>}) until the window closes. */
    void offerInstall(EditorBuffer buffer, String kind, String message, Consumer<Consumer<Boolean>> installer) {
        if (dismissedKinds.contains(kind)) {
            buffer.showInstallBar(false);
            return;
        }
        buffer.setInstallPrompt(
                message,
                tr("install.banner.install"),
                () -> {
                    buffer.setInstallBarBusy(true);
                    installer.accept(ok -> {
                        buffer.setInstallBarBusy(false);
                        if (ok) {
                            buffer.showInstallBar(false);
                        }
                    });
                },
                () -> {
                    dismissedKinds.add(kind);
                    installDismissed.add(buffer);
                    buffer.showInstallBar(false);
                });
        buffer.showInstallBar(true);
    }

    /** The common gates for offering the install banner (toggle on, not Simple, not dismissed, local file). */
    boolean installPromptsEligible(EditorBuffer buffer) {
        return host.config().getSettings().isLspInstallPrompts()
                && !host.chrome().simpleModeActive()
                && !installDismissed.contains(buffer)
                && host.isLocalBuffer(buffer);
    }

    /** The language server a bundle installs ({@code null} for Mermaid, which has none). */
    static @Nullable String bundleServerId(InstallCatalog.Lang lang) {
        return switch (lang) {
            case JAVA -> "java";
            case PYTHON -> "python";
            case JAVASCRIPT -> "typescript";
            case MERMAID -> null;
        };
    }

    /** Whether the rich bundle for {@code lang} is missing its primary tool (feature on but tool absent). */
    boolean langSupportMissing(InstallCatalog.Lang lang) {
        return switch (lang) {
            case JAVA -> host.lspEnabled() && host.lspCoordinator().isServerMissing("java");
            case PYTHON -> host.lspEnabled() && host.lspCoordinator().isServerMissing("python");
            case JAVASCRIPT -> host.lspEnabled() && host.lspCoordinator().isServerMissing("typescript");
            case MERMAID ->
                host.mermaid().isEnabled()
                        && host.mermaid().mmdcDetected()
                        && !host.mermaid().mmdcAvailable();
        };
    }

    /** {@code install.languageServer}: pick an installable LSP server (json/bash/go/…) and install it. */
    void chooseInstallServer() {
        QuickOpen<String> picker = new QuickOpen<>(
                tr("command.install.languageServer"),
                tr("palette.install.prompt"),
                () -> new ArrayList<>(InstallCatalog.installableServerIds()),
                host.installCoordinator()::serverName,
                id -> "",
                id -> {
                    if (id != null) {
                        host.installCoordinator().installServer(id);
                    }
                });
        picker.setOverlayHost(host.overlayHost());
        picker.show(host.stage());
    }
}
