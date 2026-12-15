package com.editora.ui;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

import javafx.application.Platform;

import com.editora.agent.AcpAgentRegistry;
import com.editora.ai.AiProvider;
import com.editora.base.AppInfo;
import com.editora.base.Os;
import com.editora.build.BuildTool;
import com.editora.config.Settings;
import com.editora.container.ContainerEngine;
import com.editora.crypto.Gpg;
import com.editora.crypto.Pinentry;
import com.editora.dap.DapManager;
import com.editora.dap.DapServerRegistry;
import com.editora.dap.DebugAdapterLocator;
import com.editora.dap.DebugLanguages;
import com.editora.dap.JsAdapterNode;
import com.editora.diagram.DiagramKind;
import com.editora.diagram.DiagramService;
import com.editora.doctor.DoctorCheck;
import com.editora.doctor.DoctorNeeds;
import com.editora.doctor.DoctorProbes;
import com.editora.doctor.DoctorRules;
import com.editora.doctor.DoctorService;
import com.editora.doctor.DoctorStatus;
import com.editora.doctor.NodeRuntimeRow;
import com.editora.editor.EditorBuffer;
import com.editora.format.PythonFormatter;
import com.editora.git.GitService;
import com.editora.github.Forge;
import com.editora.github.GhVersion;
import com.editora.github.GitHubService;
import com.editora.http.HttpNodeChoice;
import com.editora.http.HttpScripts;
import com.editora.http.NodeResponseScripts;
import com.editora.install.InstallCatalog;
import com.editora.install.LatestVersions;
import com.editora.install.MavenServerInstall;
import com.editora.install.NpmServerBins;
import com.editora.install.PinnedVersions;
import com.editora.install.TypeScriptServerInstall;
import com.editora.install.VersionFloor;
import com.editora.install.Versions;
import com.editora.install.WebServerInstall;
import com.editora.install.XmlServerInstall;
import com.editora.io.WatchServices;
import com.editora.lsp.CustomServers;
import com.editora.lsp.JavaRuntimes;
import com.editora.lsp.LemminxMavenGuard;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspServerRegistry;
import com.editora.lsp.SpringBootServer;
import com.editora.lsp.TypeScriptServer;
import com.editora.lsp.XmlSchemaCache;
import com.editora.lsp.XmlServerSettings;
import com.editora.maven.MavenPluginGoals;
import com.editora.mermaid.MaidLocator;
import com.editora.mermaid.MermaidService;
import com.editora.perf.OffFx;
import com.editora.plugin.PluginDescriptor;
import com.editora.plugin.PluginManager;
import com.editora.process.ConfiguredCommand;
import com.editora.process.ElevatedSave;
import com.editora.process.ExecTarget;
import com.editora.process.ExecTargets;
import com.editora.process.ProcessRunner;
import com.editora.run.ClojureLauncher;
import com.editora.run.PythonInterpreters;
import com.editora.run.PythonLaunch;
import com.editora.run.RunService;
import com.editora.search.Ripgrep;
import com.editora.toolchain.JdkToolchain;
import com.editora.toolchain.JkitCli;
import com.editora.toolchain.NodeRuntimes;
import com.editora.typst.TypstService;
import com.editora.vfs.Vfs;
import com.editora.web.Browsers;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The Doctor feature coordinator (the {@code CoordinatorHost} pattern): owns the {@link DoctorPane} + the
 * {@link DoctorService} probe engine and builds the check catalog from live state — feature toggles +
 * configured commands are read on the FX thread at {@link #buildSpecs()} time, and each probe lambda closes
 * over the resolved immutable argv, so the off-thread probes never touch {@code Settings}. A disabled
 * feature contributes a gray terminal row and spawns no subprocess.
 *
 * <p>Probes are <b>fresh</b> per run (unlike the per-feature services' cached detects — a doctor must
 * reflect the machine now), reusing the same command-resolution helpers those features use
 * ({@code Ripgrep.command}, {@code MermaidService.mmdcCommand}, {@code LspServerRegistry.commandFor} via
 * {@link Ops#lspServerArgv}, {@code DapServerRegistry.interpreterArgv}, …). Fix actions route back into the
 * existing flows: {@code InstallCoordinator} installs, {@code SettingsWindow} pages.
 */
final class DoctorCoordinator {

    /** Window reach beyond {@link CoordinatorHost}: per-feature services, LSP registry reads, fixes. */
    interface Ops {
        MermaidService mermaidService();

        DiagramService diagramService();

        TypstService typstService();

        /** The effective Git feature state ({@code gitEnabled()}: setting + Simple-mode folded). */
        boolean gitFeatureEnabled();

        /** The effective LSP feature state ({@code lspEnabled()}). */
        boolean lspFeatureEnabled();

        /** The effective Debug feature state ({@code debugSupportEnabled()}). */
        boolean debugFeatureEnabled();

        /** Whether the running jdtls provides java-debug itself (a distribution that ships it: no jar to find). */
        default boolean javaDebugFromServer() {
            return false;
        }

        /** Known LSP server ids, in Settings-page order. */
        List<String> lspServerIds();

        /** Whether a server's own per-server toggle is on. */
        boolean lspServerEnabled(String serverId);

        /** The server's tokenized launch argv (configured command, blank ⇒ default; empty = unconfigured). */
        List<String> lspServerArgv(String serverId);

        /**
         * Why the server was given up on — it failed its requests, or it exits before it is ready
         * at every start — or null while it is not.
         */
        default LspCoordinator.@Nullable ServerTrouble lspServerFailure(String serverId) {
            return null;
        }

        /** Whether {@code buffer} is a Spring Boot project's configuration file, as far as it is known now. */
        default boolean springBootConfig(EditorBuffer buffer) {
            return false;
        }

        /** Installs {@code serverId}; {@code update} (Doctor's Update) also replaces a copy older than its pin. */
        void installServer(String serverId, boolean update, Consumer<Boolean> onDone);

        /** Installs what {@code lang}'s support lacks; {@code updateStep} is a step to install again although it is there. */
        void installLang(InstallCatalog.Lang lang, @Nullable String updateStep, Consumer<Boolean> onDone);

        void installTypstCli(Consumer<Boolean> onDone);

        /**
         * Installs a pinned command-line tool ({@code shellcheck}/{@code shfmt}); {@code update} also replaces a
         * copy older than its pin.
         */
        default void installTool(String toolId, boolean update, Consumer<Boolean> onDone) {
            onDone.accept(false);
        }

        /**
         * The command bash-language-server is told to run for {@code toolId} ({@code shellcheck}/{@code shfmt}):
         * the configured path, else Editora's installed copy, else the bare name.
         */
        default String bashTool(String toolId) {
            return toolId;
        }

        /** Opens Settings focused on the page for a Doctor settings key ({@code git}/{@code lsp}/…). */
        void openSettingsFor(String settingsKey);

        /** The shared plugin manager (the Plugins section), or null when there is none. */
        default com.editora.plugin.@Nullable PluginManager plugins() {
            return null;
        }

        /** Which plugins the user enabled and what they agreed to, or null when there is none. */
        default com.editora.config.@Nullable PluginStore pluginStore() {
            return null;
        }

        /** This window's project root (where Python's venv is looked for), or null. */
        default java.nio.file.@Nullable Path projectRoot() {
            return null;
        }

        /** Where {@code tool}'s build file was detected for the active module, or null. */
        default java.nio.file.@Nullable Path buildRoot(BuildTool tool) {
            return null;
        }

        /** What a build from the detected root runs as ("./mvnw (trusted)", "mvn on PATH"), or null. */
        default @Nullable String buildExecutableSummary(BuildTool tool) {
            return null;
        }

        /** The Python interpreter picked for this window's project ("" = detect it). */
        default String pythonInterpreterChoice() {
            return "";
        }

        /**
         * Resolves the window's Python interpreter — what Pyright is told and the formatter is looked for beside
         * — or null when the window cannot say. Called on the FX thread; the returned supplier runs off it.
         */
        default java.util.function.@Nullable Supplier<PythonInterpreters.PythonInterpreter> pythonInterpreter() {
            return null;
        }

        /** Whether that interpreter runs on another machine (a remote host, WSL, a container): not run here. */
        default boolean pythonInterpreterElsewhere() {
            return false;
        }

        /** Whether the user set this server's command (a non-default one): then it is needed even with nothing open. */
        default boolean lspServerCommandSet(String serverId) {
            return false;
        }

        /** Runs a registered command (a feature's {@code view.toggle…} for a row's "Turn on"). */
        default void runCommand(String commandId) {}

        /** Restarts one language server ({@code LspCoordinator.restartServer}). */
        default void restartServer(String serverId) {
            runCommand("lsp.restartServers");
        }

        /** Shows {@code path} in the system file manager (a row's "Reveal"). */
        default void reveal(Path path) {}
    }

    private final CoordinatorHost host;
    private final Ops ops;
    private final DoctorService service = new DoctorService();
    /** Built by {@link #pane()} the first time Doctor is opened: a window that never opens it never builds it. */
    private @Nullable DoctorPane pane;

    /** Test seam: when set, probes resolve synchronously through this — no subprocess ever spawns. */
    @Nullable
    Function<DoctorService.CheckSpec, DoctorCheck> probeOverrideForTest;

    DoctorCoordinator(CoordinatorHost host, Ops ops) {
        this.host = host;
        this.ops = ops;
    }

    /** The Doctor pane, built now if this is its first use. */
    DoctorPane pane() {
        DoctorPane built = pane;
        if (built == null) {
            built = newPane();
            pane = built;
        }
        return built;
    }

    private DoctorPane newPane() {
        return new DoctorPane(new DoctorPane.Actions() {
            @Override
            public void refresh() {
                runChecks();
            }

            @Override
            public void install(DoctorCheck check) {
                DoctorCoordinator.this.install(check);
            }

            @Override
            public void openSettings(String settingsKey) {
                ops.openSettingsFor(settingsKey);
            }

            @Override
            public void enable(DoctorCheck check) {
                enableFeature(check.enableKey());
            }

            @Override
            public void openUrl(String url) {
                host.openExternalUrl(url);
            }

            @Override
            public void reveal(Path path) {
                ops.reveal(path);
            }

            @Override
            public void reportCopied() {
                host.setStatus(tr("doctor.reportCopied"));
            }

            @Override
            public void checkNewer() {
                DoctorCoordinator.this.checkNewer();
            }

            @Override
            public void clear(DoctorCheck check) {
                clearCache(check);
            }

            @Override
            public void restartServers() {
                ops.runCommand("lsp.restartServers"); // a given-up server gets a fresh start
                runChecks();
            }

            @Override
            public void restartServer(DoctorCheck check) {
                String id = check.id();
                if (id.startsWith("lsp.")) {
                    ops.restartServer(id.substring("lsp.".length())); // that server alone (U1)
                } else {
                    ops.runCommand("lsp.restartServers");
                }
                runChecks();
            }
        });
    }

    /**
     * Builds the catalog for the current state and (re)runs every probe. Rows keep their last result, marked as
     * being checked again, until the new one lands, and the pane learns when the run is done.
     */
    void runChecks() {
        DoctorService.refreshed(); // what the ADE's setup check cached is asked again (T7)
        // What the catalog asks of the disk (whether a server's program is Editora's copy, the project's
        // package.json) is looked at off the FX thread first, so building it answers from memory (PERF-01, Pauta
        // 6.2.0). A later run replaces one still looking.
        List<List<String>> argvs = new ArrayList<>();
        for (String id : LspServerCommands.allServerIds()) {
            argvs.add(ops.lspServerArgv(id));
        }
        Path config = host.configDir();
        Path project = ops.projectRoot();
        long gen = ++lookGen;
        OffFx.then(
                "doctor-look",
                () -> {
                    for (List<String> argv : argvs) {
                        if (config != null && !argv.isEmpty()) {
                            PinnedVersions.anyInside(argv, config);
                        }
                    }
                    JsToolDoctorRows.lookAt(project);
                    return Boolean.TRUE;
                },
                looked -> {
                    if (gen == lookGen) {
                        runChecksNow();
                    }
                });
    }

    /** Which {@link #runChecks} is the latest. */
    private long lookGen;

    private void runChecksNow() {
        List<DoctorService.CheckSpec> specs =
                buildSpecs().stream().map(DoctorCoordinator::lookingAtItsPath).toList();
        pane().setMachine(remoteTarget());
        pane().setFontScale(host.settings().getFontZoom());
        pane().beginRun(specs.stream().map(DoctorService.CheckSpec::placeholder).toList());
        if (probeOverrideForTest != null) {
            for (DoctorService.CheckSpec spec : specs) {
                if (spec.probe() != null) {
                    pane().updateCheck(probeOverrideForTest.apply(spec));
                }
            }
            runDone();
            return;
        }
        service.run(specs, pane()::updateCheck, this::runDone);
    }

    /**
     * {@code spec} with its probe also looking at the path its result names, off the FX thread, so the pane's
     * Reveal and Clear answer from memory when they show it (PERF-01, Pauta 6.2.0).
     */
    private static DoctorService.CheckSpec lookingAtItsPath(DoctorService.CheckSpec spec) {
        Supplier<DoctorCheck> probe = spec.probe();
        if (probe == null) {
            return spec;
        }
        return new DoctorService.CheckSpec(spec.placeholder(), () -> {
            DoctorCheck done = probe.get();
            DoctorPane.pathIn(done.detail());
            return done;
        });
    }

    private void runDone() {
        pane().endRun();
        if (newerReport != null) {
            int failed = newerReport;
            newerReport = null;
            long found = pane().currentChecks().stream()
                    .filter(c -> c.status() == DoctorStatus.OK && c.update())
                    .count();
            host.setStatus(
                    found > 0
                            ? tr("status.doctor.newerFound", found)
                            : failed > 0 ? tr("status.doctor.newerUnchecked", failed) : tr("status.doctor.newerNone"));
        }
    }

    // --- Check for Newer Versions --------------------------------------------------------------------

    /**
     * The latest release of each published package, by {@link LatestVersions.Source#key()}, as the last Check for
     * Newer Versions found it. Kept for the window's life, so a Refresh still shows what is newer without asking
     * the network again.
     */
    private final Map<String, String> latestKnown = new ConcurrentHashMap<>();

    /** Set while a check's re-run is going: how many sources could not be asked, for the status line after it. */
    private @Nullable Integer newerReport;

    /** Test seam: the lookup Check for Newer Versions makes (the network, unless a test answers). */
    Function<List<LatestVersions.Source>, LatestVersions.Found> latestLookupForTest =
            sources -> LatestVersions.fetch(sources, "Editora/" + AppInfo.VERSION);

    /**
     * Check for Newer Versions: asks where each working server or tool that Editora installs at its latest release is
     * published (npm, PyPI, the Go proxy, GitHub, HashiCorp) for its newest release, off the FX thread, then checks
     * again: a row whose installed version is older moves to "Updates available" with Update.
     */
    void checkNewer() {
        List<LatestVersions.Source> sources = new ArrayList<>();
        for (DoctorCheck c : pane().currentChecks()) {
            LatestVersions.Source source = latestSourceFor(c.id());
            if (source != null && c.status() == DoctorStatus.OK) {
                sources.add(source);
            }
        }
        if (sources.isEmpty()) {
            host.setStatus(tr("status.doctor.newerNothing"));
            return;
        }
        pane().checkingNewer(true);
        host.setStatus(tr("status.doctor.newerChecking"));
        Thread.ofVirtual().name("doctor-newer-versions").start(() -> {
            LatestVersions.Found found = latestLookupForTest.apply(sources);
            Platform.runLater(() -> {
                latestKnown.putAll(found.latest());
                pane().checkingNewer(false);
                newerReport = found.failed();
                runChecks();
            });
        });
    }

    /** Where the tool of row {@code rowId} is published, for a tool Editora installs at its latest release. */
    static LatestVersions.@Nullable Source latestSourceFor(String rowId) {
        if ("mmdc".equals(rowId)) {
            return LatestVersions.MERMAID_CLI;
        }
        return rowId.startsWith("lsp.")
                ? LatestVersions.forServer(rowId.substring(4)).orElse(null)
                : null;
    }

    /** The latest release last found for row {@code rowId}'s tool, or null. Read on the FX thread. */
    private @Nullable String latestFor(String rowId) {
        LatestVersions.Source source = latestSourceFor(rowId);
        return source == null ? null : latestKnown.get(source.key());
    }

    /**
     * The machine this window's project runs its tools on, when that is not this one (an SSH host, WSL, a
     * container) — the header then says the rows describe this computer — else null.
     */
    private @Nullable String remoteTarget() {
        Path root = ops.projectRoot();
        if (root == null) {
            return null;
        }
        try {
            ExecTarget target = ExecTargets.forPath(root);
            return target.isLocal() ? null : target.id();
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * A row's "Turn on": runs the feature's own toggle command when the feature is off (never turning it off),
     * then checks again. The command keys are the catalog's {@code enableKey}s.
     */
    void enableFeature(String key) {
        Settings s = host.settings();
        switch (key) {
            case "git" -> toggleIfOff(s.isGitSupport(), "view.toggleGit");
            case "github" -> toggleIfOff(s.isGithubSupport(), "view.toggleGithub");
            case "gitlab" -> toggleIfOff(s.isGitlabSupport(), "view.toggleGitlab");
            case "search" -> toggleIfOff(s.isRipgrepSearch(), "view.toggleRipgrep");
            case "mermaid" -> toggleIfOff(s.isMermaidSupport(), "view.toggleMermaid");
            case "diagrams" -> toggleIfOff(s.isDiagramSupport(), "view.toggleDiagramSupport");
            case "typst" -> toggleIfOff(s.isTypstSupport(), "view.toggleTypstSupport");
            case "lsp" -> toggleIfOff(s.isLspSupport(), "view.toggleLsp");
            case "debug" -> toggleIfOff(s.isDebugSupport(), "view.toggleDebug");
            case "ai" -> {
                toggleIfOff(s.isAiSupport(), "view.toggleAi");
                toggleIfOff(s.isAiEnabled(), "view.toggleAiEnabled");
            }
            case "httpScripts" -> {
                // Read live by the HTTP Client, so the setting alone turns it on; there is no toggle command.
                if (!s.isHttpScriptsEnabled()) {
                    s.setHttpScriptsEnabled(true);
                    host.requestSave();
                    host.syncSettingsWindow();
                }
            }
            default -> {
                return;
            }
        }
        runChecks();
    }

    private void toggleIfOff(boolean on, String commandId) {
        if (!on) {
            ops.runCommand(commandId);
        }
    }

    private void install(DoctorCheck check) {
        pane().installStarted(check.id()); // the row's button reads "Installing…" until the installer reports back
        Consumer<Boolean> done = ok -> {
            pane().installFinished(check.id());
            runChecks(); // re-probe either way so the row reflects the outcome; the page keeps its results meanwhile
        };
        boolean update = check.update(); // Update: replace an install older than its pin, not only a missing one
        switch (check.install()) {
            case SERVER -> ops.installServer(check.installArg(), update, done);
            case LANG ->
                ops.installLang(
                        InstallCatalog.Lang.valueOf(check.installArg()),
                        update ? updateStepFor(check.id()) : null,
                        done);
            case TYPST_CLI -> ops.installTypstCli(done);
            case TOOL -> ops.installTool(check.installArg(), update, done);
            case NONE -> {
                /* no action */
            }
        }
    }

    /**
     * The install step a language bundle's row updates: the bundle installs a server and a debugger (and Mermaid a
     * browser), and Update on one row reinstalls that row's tool only. Null for any other row.
     */
    static @Nullable String updateStepFor(String rowId) {
        return switch (rowId) {
            case "lsp.java" -> "jdtls";
            case "debug.java" -> "java-debug";
            case "lsp.python" -> "pyright";
            case "debug.python" -> "debugpy";
            case "lsp.typescript" -> "typescript-language-server";
            case "debug.javascript" -> "js-debug";
            case "mmdc" -> "mmdc";
            default -> null;
        };
    }

    // --- the check catalog -------------------------------------------------------------------------

    /** Where the Python formatter row sends a user who has neither formatter (Editora has no installer for it). */
    static final String RUFF_INSTALL_URL = "https://docs.astral.sh/ruff/installation/";

    /**
     * What this window needs, read on the FX thread when the catalog is built: the language servers its open
     * files use, whether a shell file is open, and — lazily, on the probe pool — the file names in the
     * project root (a local root only; a remote one is not listed). A tool nothing here needs is neutral when
     * absent rather than red.
     */
    record Needs(Set<String> openServers, boolean shellOpen, Supplier<List<String>> rootFiles) {

        Set<String> rootServers() {
            return DoctorNeeds.serversForRootFiles(rootFiles.get());
        }

        boolean rootHasAny(List<String> markers) {
            List<String> files = rootFiles.get();
            return markers.stream().anyMatch(files::contains);
        }
    }

    private Needs needs() {
        Set<String> servers = new HashSet<>();
        boolean[] shell = new boolean[1];
        host.forEachBuffer(b -> {
            String id = LspServerRegistry.serverIdFor(b.getLanguage());
            if (id != null) {
                servers.add(id);
            }
            Path p = b.getPath();
            if (p != null
                    && p.getFileName() != null
                    && LspServerRegistry.isPomFile(p.getFileName().toString())) {
                servers.add(LspServerRegistry.MAVEN_POM_SERVER_ID);
            }
            if (ops.springBootConfig(b)) { // known by now: the tab asked when it opened
                servers.add(SpringBootServer.SERVER_ID);
            }
            shell[0] |= b.isShell();
        });
        Path root = ops.projectRoot();
        boolean localRoot = root != null && root.getFileSystem() == FileSystems.getDefault();
        Supplier<List<String>> files = memoize(() -> localRoot ? rootFileNames(root) : List.of());
        return new Needs(Set.copyOf(servers), shell[0], files);
    }

    /** The names of the files directly in {@code root} (its markers); empty when it cannot be listed. Blocking. */
    static List<String> rootFileNames(@Nullable Path root) {
        try (var stream = Files.list(root)) {
            return stream.limit(2_000).map(p -> p.getFileName().toString()).toList();
        } catch (IOException | RuntimeException e) {
            return List.of();
        }
    }

    private static <T> Supplier<T> memoize(Supplier<T> source) {
        return new Supplier<>() {
            private @Nullable T value;

            @Override
            public synchronized T get() {
                T v = value;
                if (v == null) {
                    v = source.get();
                    value = v;
                }
                return v;
            }
        };
    }

    /** The full check list for the current settings/OS. FX thread; probe lambdas run on the doctor pool. */
    List<DoctorService.CheckSpec> buildSpecs() {
        Settings s = host.settings();
        boolean simple = host.simpleModeActive();
        Needs needs = needs();
        List<DoctorService.CheckSpec> specs = new ArrayList<>();

        // Version control -------------------------------------------------------------------------
        boolean gitOn = ops.gitFeatureEnabled();
        List<String> gitCmd = GitService.commandTokens(s.getGitPath());
        DoctorCheck git = DoctorCheck.checking("git", "vcs", "Git", String.join(" ", gitCmd))
                .withSettings("git");
        if (gitOn) {
            specs.add(probe(git, base -> {
                DoctorProbes.Presence p = DoctorProbes.version(gitCmd);
                return p.present() ? base.ok(p.version()) : base.missing("doctor.tip.missing", gitCmd.get(0));
            }));
        } else {
            specs.add(terminal(offRow(git, simple ? "" : "git")));
        }
        boolean ghOn = gitOn && s.isGithubSupport();
        List<String> ghCmd = GitHubService.commandTokens(s.getGhPath());
        DoctorCheck gh = DoctorCheck.checking("github", "vcs", "GitHub CLI", String.join(" ", ghCmd))
                .withSettings("github");
        if (ghOn) {
            specs.add(probe(gh, base -> ghCheck(base, ghCmd.get(0), GitHubService.probe(ghCmd, GH_PROBE_TIMEOUT))));
        } else {
            // With Git off, GitHub cannot be turned on alone: the Git row's Turn on comes first.
            specs.add(terminal(offRow(gh, gitOn && !simple ? "github" : "")));
        }
        // GitLab (an alpha, off by default): its glab, probed only while it is on.
        boolean glabOn = gitOn && s.isGitlabSupport();
        List<String> glabCmd = com.editora.process.ConfiguredCommand.tokens(s.getGlabPath(), "glab");
        DoctorCheck glab = DoctorCheck.checking("gitlab", "vcs", "GitLab CLI", String.join(" ", glabCmd))
                .withSettings("gitlab");
        if (glabOn) {
            specs.add(probe(
                    glab,
                    base -> glabCheck(
                            base, glabCmd.get(0), GitHubService.probe(Forge.GITLAB, glabCmd, null, GH_PROBE_TIMEOUT))));
        } else {
            specs.add(terminal(offRow(glab, gitOn && !simple ? "gitlab" : "")));
        }

        // Search ----------------------------------------------------------------------------------
        List<String> rgCmd = Ripgrep.command(s.getRipgrepCommand());
        DoctorCheck rg = DoctorCheck.checking("ripgrep", "search", "ripgrep", String.join(" ", rgCmd))
                .withSettings("search");
        if (s.isRipgrepSearch()) {
            // An accelerator: Find in Files works without it, so its absence is a fact, not a fault.
            specs.add(probe(rg, base -> {
                DoctorProbes.Presence p = DoctorProbes.version(rgCmd);
                return p.present() ? base.ok(p.version()) : base.optional("doctor.tip.ripgrepOptional");
            }));
        } else {
            specs.add(terminal(offRow(rg, "search")));
        }

        // Encryption ------------------------------------------------------------------------------
        // Optional: only encrypted files need gpg, so its absence is a fact, not a fault. Resolved in the probe
        // (the lookup can read the login shell's PATH), not here on the FX thread.
        String gpgConfigured = s.getEncryptionGpgPath();
        String gpgLabel = gpgConfigured.isBlank() ? "gpg" : gpgConfigured;
        DoctorCheck gpg =
                DoctorCheck.checking("gpg", "security", "GnuPG", gpgLabel).withSettings("encryption");
        specs.add(probe(gpg, base -> {
            String exe = Gpg.resolve(gpgConfigured);
            String version = new Gpg(exe, Map.of()).version();
            return version != null ? base.ok(version) : base.optional("doctor.tip.gpgOptional");
        }));
        boolean editoraAsks = Settings.PASSPHRASE_PROMPT_EDITORA.equals(s.getEncryptionPassphrasePrompt());
        DoctorCheck pinentry = DoctorCheck.checking("pinentry", "security", tr("doctor.label.pinentry"), "gpgconf")
                .withSettings("encryption");
        specs.add(probe(pinentry, base -> {
            if (editoraAsks) {
                return base.ok(tr("doctor.detail.pinentryEditora"));
            }
            String exe = Gpg.resolve(gpgConfigured);
            if (new Gpg(exe, Map.of()).version() == null) {
                return base.optional("doctor.tip.gpgOptional");
            }
            Pinentry.Verdict v = Pinentry.check(exe, Map.of());
            if (!v.found()) {
                return base.warn(tr("doctor.detail.pinentryMissing"), "doctor.tip.pinentryMissing");
            }
            return v.graphical()
                    ? base.ok(v.program())
                    : base.warn(v.program(), "doctor.tip.pinentryTerminal", v.program());
        }));

        // Preview & diagrams ----------------------------------------------------------------------
        List<String> mmdcCmd = ops.mermaidService().mmdcCommand();
        List<String> maidCmd = ops.mermaidService().maidCommand();
        DoctorCheck mmdc = DoctorCheck.checking("mmdc", "preview", "Mermaid CLI", String.join(" ", mmdcCmd))
                .withSettings("mermaid")
                .withInstall(DoctorCheck.Install.LANG, InstallCatalog.Lang.MERMAID.name());
        DoctorCheck maid = DoctorCheck.checking(
                        "maid", "preview", tr("doctor.label.mermaidLinter"), String.join(" ", maidCmd))
                .withSettings("mermaid");
        if (s.isMermaidSupport()) {
            specs.add(versionedTool(mmdc, mmdcCmd, "mmdc", "--version", latestFor(mmdc.id())));
            // The linter is optional: without it diagrams still render, only live linting is off.
            MermaidService mermaidService = ops.mermaidService();
            specs.add(probe(maid, base -> {
                if (MaidLocator.isDefault(maidCmd)) {
                    // Never run the default `npx -y @probelabs/maid` to ask: npx would look it up on the npm
                    // registry, and download it when it is missing, on every Doctor refresh. Its files decide.
                    return mermaidService
                            .locateDefaultMaid()
                            .map(found -> base.ok(found.detail()))
                            .orElseGet(() -> base.optional("doctor.tip.maidInstall"));
                }
                DoctorProbes.Presence p = DoctorProbes.version(maidCmd);
                return p.present()
                        ? base.ok(p.version().isBlank() ? DoctorProbes.resolvedPath(maidCmd) : p.version())
                        : base.optional("doctor.tip.maidOptional");
            }));
        } else {
            // One row for the feature, named for it and listing its tools.
            specs.add(terminal(offRow(
                    DoctorCheck.checking("mermaid", "preview", tr("doctor.label.mermaidOff"), "")
                            .withSettings("mermaid"),
                    "mermaid")));
        }
        List<String> dotCmd = ops.diagramService().command(DiagramKind.DOT);
        List<String> pumlCmd = ops.diagramService().command(DiagramKind.PLANTUML);
        DoctorCheck dot = DoctorCheck.checking("dot", "preview", "Graphviz", String.join(" ", dotCmd))
                .withSettings("diagrams");
        DoctorCheck puml = DoctorCheck.checking("plantuml", "preview", "PlantUML", String.join(" ", pumlCmd))
                .withSettings("diagrams");
        if (s.isDiagramSupport()) {
            // Both reject --version: dot prints its version only for -V, PlantUML for -version.
            specs.add(versionedTool(dot, dotCmd, "dot", "-V", null));
            specs.add(versionedTool(puml, pumlCmd, "plantuml", "-version", null));
        } else {
            specs.add(terminal(offRow(
                    DoctorCheck.checking("diagrams", "preview", tr("doctor.label.diagramsOff"), "")
                            .withSettings("diagrams"),
                    "diagrams")));
        }
        List<String> typstCmd = ops.typstService().command();
        DoctorCheck typst = DoctorCheck.checking(
                        "typst", "preview", tr("doctor.label.typstCli"), String.join(" ", typstCmd))
                .withSettings("typst")
                .withInstall(DoctorCheck.Install.TYPST_CLI, "");
        if (s.isTypstSupport()) {
            specs.add(versionedTool(typst, typstCmd, "typst", "--version", null));
        } else {
            specs.add(terminal(offRow(typst.withoutInstall(), "typst")));
        }

        // Language servers ------------------------------------------------------------------------
        boolean lspOn = ops.lspFeatureEnabled();
        if (lspOn) {
            for (String serverId : ops.lspServerIds()) {
                if (!ops.lspServerEnabled(serverId)) {
                    continue;
                }
                specs.add(serverRow(serverId, needs));
                Path configDir = host.configDir();
                // The schema cache under the lemminx that uses it: XML's, else the pom server's (A9); the pom
                // server's own artifact store under it (D14). Each follows its server's row wherever it is shown.
                boolean pomServer = LspServerRegistry.MAVEN_POM_SERVER_ID.equals(serverId);
                if (configDir != null
                        && (XmlServerSettings.SERVER_ID.equals(serverId)
                                || (pomServer && !ops.lspServerEnabled(XmlServerSettings.SERVER_ID)))) {
                    specs.add(xmlCacheRow(XmlServerSettings.cacheDir(configDir)));
                }
                if (pomServer) {
                    specs.add(mavenStoreRow(DoctorCoordinator::mavenStoreDir));
                }
                if ("bash".equals(serverId)) {
                    // What bash-language-server lints and formats with. Without them a shell script silently
                    // gets no diagnostics and Format Document changes nothing.
                    for (String toolId : InstallCatalog.PINNED_TOOL_IDS) {
                        specs.add(bashToolRow(toolId, needs));
                    }
                }
            }
        } else {
            specs.add(terminal(offRow(
                    DoctorCheck.checking("lsp", "lsp", tr("doctor.label.sectionOff"), "")
                            .withSettings("lsp"),
                    "lsp")));
        }
        specs.add(pythonFormatterRow(s.isPythonFormatOnSave())); // Format Document on .py works with LSP off too
        specs.addAll(JsToolDoctorRows.rows( // the project's own ESLint, Prettier and Biome (they need no server)
                ops.projectRoot(), host.projectScope().trustSnapshot(), s.isEslintEnabled(), s.getJsFormatter()));

        // Debugging -------------------------------------------------------------------------------
        if (ops.debugFeatureEnabled()) {
            Path home = Path.of(System.getProperty("user.home", ""));
            ProjectScope scope = host.projectScope(); // a trusted project's debugger paths, else the user's
            String javaPluginPath = scope.debugTool("java", s.getJavaDebugPluginPath());
            DoctorCheck javaDebug = DoctorCheck.checking("debug.java", "debug", tr("doctor.label.javaDebug"), "")
                    .withSettings("debug:java")
                    .withInstall(DoctorCheck.Install.LANG, InstallCatalog.Lang.JAVA.name());
            boolean fromServer = ops.javaDebugFromServer();
            if (!lspOn) {
                // Java debugging runs through the Java language server: the fix is turning LSP on, not
                // installing anything, and with LSP off nothing else here matters.
                specs.add(terminal(javaDebug
                        .missing("doctor.tip.needsLsp")
                        .withoutInstall()
                        .withEnable("lsp")
                        .withSettings("lsp:java")));
            } else {
                // A jdtls that ships java-debug has no jar to find.
                specs.add(probe(
                        javaDebug,
                        base -> DebugAdapterLocator.locate(javaPluginPath, home)
                                .map(p -> base.ok(p.toString()))
                                .orElseGet(() -> fromServer
                                        ? base.ok("jdtls")
                                        : base.missing("doctor.tip.missingInstallable", "java-debug"))));
            }
            if (s.isPythonDebugEnabled()) {
                List<String> py = DapServerRegistry.interpreterArgv(
                        "python", scope.debugTool("python", s.getPythonDebugCommand()));
                DoctorCheck debugpy = DoctorCheck.checking(
                                "debug.python", "debug", tr("doctor.label.debugpy"), String.join(" ", py))
                        .withSettings("debug:python")
                        .withInstall(DoctorCheck.Install.LANG, InstallCatalog.Lang.PYTHON.name());
                specs.add(probe(debugpy, base -> {
                    if (py.isEmpty()) {
                        return base.missing("doctor.tip.missing", "python3");
                    }
                    // The same test AdapterDetection.probeDebugpy runs: the configured interpreter must import
                    // debugpy, with any located bundle on PYTHONPATH (finding the bundle alone isn't enough).
                    Path dir = DebugAdapterLocator.locateDebugpy("", home).orElse(null);
                    boolean importable = DoctorProbes.succeeds(
                            withArgs(py, "-c", "import debugpy"),
                            dir == null ? Map.of() : DoctorProbes.pythonPathWith(dir));
                    boolean interpreterRuns =
                            importable || DoctorProbes.version(py).present();
                    String blocker = DoctorRules.debugpyBlocker(importable, interpreterRuns, py.get(0));
                    if (blocker.isEmpty()) {
                        return base.ok(dir != null ? dir.toString() : "import debugpy");
                    }
                    // debugpy is a module the interpreter imports, not a program on PATH.
                    return "debugpy".equals(blocker)
                            ? base.missing("doctor.tip.debugpy", String.join(" ", py))
                            : base.missing("doctor.tip.missing", blocker);
                }));
            }
            if (s.isJsDebugEnabled()) {
                String jsPath = scope.debugTool("javascript", s.getJsDebugPath());
                String nodeSetting = s.getNodePath();
                DoctorCheck jsDebug = DoctorCheck.checking("debug.javascript", "debug", tr("doctor.label.jsDebug"), "")
                        .withSettings("debug:javascript")
                        .withInstall(DoctorCheck.Install.LANG, InstallCatalog.Lang.JAVASCRIPT.name());
                PinnedVersions.Pin jsPin = PinnedVersions.forStep("js-debug").orElse(null);
                Path config = host.configDir();
                specs.add(probe(jsDebug, base -> {
                    var server = DebugAdapterLocator.locateJsDebugServer(jsPath, home);
                    if (server.isEmpty()) {
                        return base.missing("doctor.tip.missingInstallable", "js-debug");
                    }
                    // The Node.js that runs js-debug: the Node.js setting's, else node on PATH (as a launch does);
                    // one too old is replaced by the newest nvm Node.js or PATH's, as a launch does.
                    String node = NodeRuntimes.resolveLocal(null, null, "", nodeSetting)
                            .executable();
                    DoctorProbes.Presence nodeP = DoctorProbes.version(List.of(node));
                    if (!nodeP.present()) {
                        return base.missing("doctor.tip.missing", node);
                    }
                    String runner = JsAdapterNode.choose(node, nodeP.version(), JsAdapterNode.localFallbacks(), c -> {
                        DoctorProbes.Presence p = DoctorProbes.version(List.of(c));
                        return p.present() ? p.version() : null;
                    });
                    String runnerVersion = node.equals(runner)
                            ? nodeP.version()
                            : runner == null
                                    ? ""
                                    : DoctorProbes.version(List.of(runner)).version();
                    String jsDebugVersion = PinnedVersions.jsDebugServerVersion(server.get());
                    String detail = (jsDebugVersion == null ? "" : "js-debug " + jsDebugVersion + " · ")
                            + server.get()
                            + " · Node.js "
                            + runnerVersion
                            + (runner != null && !node.equals(runner) ? " (" + runner + ")" : "");
                    if (runner != null && jsPin != null) {
                        // Update is offered for Editora's copy only: a configured js-debug path keeps winning.
                        return pinnedRow(
                                base, jsPin, config, List.of(server.get().toString()), null, null, detail, false);
                    }
                    return runner != null
                            ? base.ok(detail)
                            : base.warn(
                                    server.get().toString(),
                                    "doctor.tip.jsDebugOldNode",
                                    nodeP.version(),
                                    VersionFloor.NODE_JS_DEBUG.minimum());
                }));
            }
            if (s.isGoDebugEnabled()) {
                String dlvPath = scope.debugTool("go", s.getGoDebugPath());
                // Its Install is on Settings → Debugging → Go (go install), where Settings… leads.
                DoctorCheck delve = DoctorCheck.checking("debug.go", "debug", tr("doctor.label.delve"), "")
                        .withSettings("debug:go");
                specs.add(probe(delve, base -> {
                    String dlv = DapManager.locateExternal(DebugLanguages.GO, dlvPath);
                    return dlv != null ? base.ok(dlv) : base.missing("doctor.tip.missing", "dlv");
                }));
            }
            if (s.isRustDebugEnabled() || s.isCppDebugEnabled()) {
                String codelldbPath = scope.debugTool("rust", s.getRustDebugPath());
                // Its Install is on Settings → Debugging → Rust, where Settings… leads.
                DoctorCheck codelldb = DoctorCheck.checking("debug.rust", "debug", tr("doctor.label.codelldb"), "")
                        .withSettings("debug:rust");
                specs.add(probe(codelldb, base -> {
                    String found = DapManager.locateExternal(DebugLanguages.RUST, codelldbPath);
                    return found != null ? base.ok(found) : base.missing("doctor.tip.missing", "codelldb");
                }));
            }
            if (s.isCsharpDebugEnabled()) {
                String configured = scope.debugTool("csharp", s.getCsharpDebugPath());
                // Its Install is on Settings → Debugging → C#, where Settings… leads.
                DoctorCheck check = DoctorCheck.checking("debug.csharp", "debug", tr("doctor.label.netcoredbg"), "")
                        .withSettings("debug:csharp");
                specs.add(probe(check, base -> {
                    String found = DapManager.locateExternal(DebugLanguages.CSHARP, configured);
                    return found != null ? base.ok(found) : base.missing("doctor.tip.missing", "netcoredbg");
                }));
            }
            if (s.isRubyDebugEnabled()) {
                String configured = scope.debugTool("ruby", s.getRubyDebugPath());
                DoctorCheck check = DoctorCheck.checking("debug.ruby", "debug", tr("doctor.label.rdbg"), "")
                        .withSettings("debug:ruby");
                specs.add(probe(check, base -> {
                    String found = DapManager.locateExternal(DebugLanguages.RUBY, configured);
                    return found != null ? base.ok(found) : base.missing("doctor.tip.missing", "rdbg");
                }));
            }
            if (s.isDartDebugEnabled()) {
                String dart = scope.debugTool("dart", s.getDartDebugPath());
                DoctorCheck check = DoctorCheck.checking("debug.dart", "debug", tr("doctor.label.dartDebug"), "")
                        .withSettings("debug:dart");
                specs.add(probe(check, base -> {
                    String found = DapManager.locateExternal(DebugLanguages.DART, dart);
                    return found != null ? base.ok(found) : base.missing("doctor.tip.missing", "dart");
                }));
                // Flutter's adapter is wanted only for a Flutter app: without it, Dart debugs on.
                String flutter = scope.debugTool("flutter", s.getFlutterDebugPath());
                DoctorCheck flutterCheck = DoctorCheck.checking(
                                "debug.flutter", "debug", tr("doctor.label.flutterDebug"), "")
                        .withSettings("debug:dart");
                specs.add(probe(flutterCheck, base -> {
                    String found = DapManager.locateExternal(DebugLanguages.FLUTTER, flutter);
                    return found != null ? base.ok(found) : base.optional("doctor.tip.flutterOptional");
                }));
            }
            if (s.isBashDebugEnabled()) {
                String configured = scope.debugTool("bash", s.getBashDebugPath());
                DoctorCheck check = DoctorCheck.checking("debug.bash", "debug", tr("doctor.label.bashDebug"), "")
                        .withSettings("debug:bash");
                specs.add(probe(check, base -> {
                    String found = DapManager.locateExternal(DebugLanguages.BASH, configured);
                    return found != null ? base.ok(found) : base.missing("doctor.tip.missing", "bash-debug");
                }));
            }
            if (s.isLuaDebugEnabled()) {
                String configured = scope.debugTool("lua", s.getLuaDebugPath());
                DoctorCheck check = DoctorCheck.checking("debug.lua", "debug", tr("doctor.label.luaDebug"), "")
                        .withSettings("debug:lua");
                specs.add(probe(check, base -> {
                    String found = DapManager.locateExternal(DebugLanguages.LUA, configured);
                    return found != null ? base.ok(found) : base.missing("doctor.tip.missing", "lua-debug");
                }));
            }
            if (s.isFirefoxDebugEnabled()) {
                String configured = scope.debugTool("firefox", s.getFirefoxDebugPath());
                DoctorCheck check = DoctorCheck.checking("debug.firefox", "debug", tr("doctor.label.firefoxDebug"), "")
                        .withSettings("debug:firefox");
                specs.add(probe(check, base -> {
                    String found = DapManager.locateExternal(DebugLanguages.FIREFOX, configured);
                    return found != null ? base.ok(found) : base.missing("doctor.tip.missing", "firefox-debug");
                }));
            }
            if (s.isElixirDebugEnabled()) {
                String configured = scope.debugTool("elixir", s.getElixirDebugPath());
                DoctorCheck check = DoctorCheck.checking("debug.elixir", "debug", tr("doctor.label.elixirDebug"), "")
                        .withSettings("debug:elixir");
                specs.add(probe(check, base -> {
                    String found = DapManager.locateExternal(DebugLanguages.ELIXIR, configured);
                    return found != null ? base.ok(found) : base.missing("doctor.tip.missing", "ElixirLS");
                }));
            }
            if (s.isPowershellDebugEnabled()) {
                String configured = scope.debugTool("powershell", s.getPowershellDebugPath());
                DoctorCheck check = DoctorCheck.checking(
                                "debug.powershell", "debug", tr("doctor.label.powershellDebug"), "")
                        .withSettings("debug:powershell");
                specs.add(probe(check, base -> {
                    String found = DapManager.locateExternal(DebugLanguages.POWERSHELL, configured);
                    return found != null
                            ? base.ok(found)
                            : base.missing("doctor.tip.missing", "PowerShell Editor Services");
                }));
            }
            if (s.isPhpDebugEnabled()) {
                String configured = scope.debugTool("php", s.getPhpDebugPath());
                DoctorCheck check = DoctorCheck.checking("debug.php", "debug", tr("doctor.label.phpDebug"), "")
                        .withSettings("debug:php");
                specs.add(probe(check, base -> {
                    String found = DapManager.locateExternal(DebugLanguages.PHP, configured);
                    return found != null ? base.ok(found) : base.missing("doctor.tip.missing", "php-debug");
                }));
            }
        } else {
            specs.add(terminal(offRow(
                    DoctorCheck.checking("debug", "debug", tr("doctor.label.sectionOff"), "")
                            .withSettings("debug"),
                    simple ? "" : "debug")));
        }

        // Run ------------------------------------------------------------------------------------
        // Standalone Java/Python/Make runs work without LSP; Bash Run no longer depends on it either.
        String selectedJava = JdkToolchain.javaExecutable(host.projectScope().jdkHome(s));
        String javaExecutable = selectedJava.isBlank() ? "java" : selectedJava;
        // The JDK is the Build Tools page's Maven JDK, so that is where "Settings…" leads.
        DoctorCheck java = DoctorCheck.checking("run.java", "run", tr("doctor.label.jdk"), javaExecutable)
                .withSettings("buildTools");
        specs.add(probe(java, base -> {
            String out = DoctorProbes.output(List.of(javaExecutable, "-version"));
            int major = RunService.javaMajorOf(out);
            return switch (DoctorRules.javaRunStatus(major)) {
                case OK -> base.ok(DoctorRules.firstLine(out, ""));
                case WARN ->
                    base.warn(
                            DoctorRules.firstLine(out, ""),
                            "doctor.tip.javaOld",
                            String.valueOf(major),
                            VersionFloor.JAVA_RUN.minimum());
                default -> base.missing("doctor.tip.missing", javaExecutable);
            };
        }));
        specs.add(pythonRun(s));
        specs.add(nodeRun(s, needs));
        specs.add(optionalRunTool("run.make", "Make", List.of("make"), null, "Makefile"));
        specs.add(optionalRunTool("run.shell", "Bash", List.of("bash"), null, "shell"));

        // HTTP Client: its JavaScript response handlers run on the user's Node.js ------------------
        if (s.isHttpClientSupport() && !simple) {
            // A blank HTTP field runs the shared Node.js, as the run itself does.
            String httpNode = s.getHttpNodePath();
            String sharedNode = s.getNodePath();
            Path httpRoot = ops.projectRoot();
            String nodeSetting = HttpNodeChoice.displayed(httpNode, sharedNode);
            DoctorCheck handlers = DoctorCheck.checking(
                            "http.scripts", "http", tr("doctor.label.httpScripts"), nodeSetting)
                    .withSettings("web");
            if (s.isHttpScriptsEnabled()) {
                specs.add(probe(handlers, base -> {
                    String command = Vfs.isRemote(httpRoot)
                            ? nodeSetting
                            : HttpNodeChoice.resolveLocal(httpNode, sharedNode, null, httpRoot);
                    String exe =
                            ProcessRunner.resolveExecutable(List.of(command)).get(0);
                    int[] v = NodeResponseScripts.version(exe);
                    if (v == null) {
                        return base.missing("doctor.tip.httpNode", nodeSetting);
                    }
                    String version = "v" + v[0] + "." + v[1] + "." + v[2];
                    return HttpScripts.guardFor(v) == HttpScripts.Guard.NONE
                            ? base.warn(
                                    version,
                                    "doctor.tip.httpNodeOld",
                                    version,
                                    VersionFloor.NODE_HTTP_SCRIPTS.minimum())
                            : base.ok(tr("doctor.detail.httpScripts", version));
                }));
            } else {
                specs.add(terminal(offRow(handlers, "httpScripts")));
            }
        }

        // Build tools (the tool windows self-gate on project markers) ------------------------------
        if (!simple) {
            for (BuildTool tool : BuildTool.values()) {
                specs.add(buildTool(tool, s, needs));
            }
            JkitCli.useProgram(s.getJkitPath());
            specs.add(jkitRow(ops.projectRoot()));
        }

        // AI & agents -----------------------------------------------------------------------------
        boolean aiOn = s.isAiSupport() && s.isAiEnabled() && !simple;
        if (!aiOn) {
            specs.add(terminal(offRow(
                    DoctorCheck.checking("ai", "ai", tr("doctor.label.sectionOff"), "")
                            .withSettings("ai"),
                    simple ? "" : "ai")));
        } else {
            specs.add(aiProviderRow(s));
            if (s.isAgentSupport()) {
                String agentId = s.getAgentClient().isBlank() ? "claude" : s.getAgentClient();
                List<String> agentCmd = AcpAgentRegistry.commandFor(agentId, agentOverrides(s));
                String agentName = AcpAgentRegistry.displayNameFor(agentId);
                DoctorCheck agent = DoctorCheck.checking(
                                "agent", "ai", agentName.isBlank() ? agentId : agentName, String.join(" ", agentCmd))
                        .withSettings("ai");
                if (AcpAgentRegistry.from(agentId).claudeCli()) {
                    specs.add(probe(agent, base -> claudeCliRow(base, agentCmd)));
                } else {
                    Map<String, String> overrides = agentOverrides(s);
                    specs.add(probe(agent, base -> {
                        if (AcpAgentRegistry.legacyOnly(agentId, overrides, AgentCoordinator::agentAvailable)) {
                            // Claude Code's adapter under its old name: it runs, but it gets no updates.
                            List<String> old = AcpAgentRegistry.launchCommand(
                                    agentId, overrides, AgentCoordinator::agentAvailable);
                            return base.warn(
                                    DoctorProbes.resolvedPath(old),
                                    "doctor.tip.legacyAdapter",
                                    old.get(0),
                                    agentCmd.get(0),
                                    AcpAgentRegistry.CLAUDE_PACKAGE);
                        }
                        String path = DoctorProbes.resolvedPath(agentCmd);
                        return path.isEmpty()
                                ? base.missing(
                                        "doctor.tip.missing", agentCmd.isEmpty() ? base.label() : agentCmd.get(0))
                                : base.ok(path);
                    }));
                }
            }
        }

        // Remote & containers: the engines that open a project somewhere else ----------
        if (!simple) {
            List<String> engine = ContainerEngine.of(s.getContainerEngine()).command();
            DoctorCheck containers = DoctorCheck.checking(
                            "containers", "remote", tr("doctor.label.containerEngine"), String.join(" ", engine))
                    .withSettings("remote");
            specs.add(probe(containers, base -> {
                DoctorProbes.Presence p = DoctorProbes.version(engine);
                return p.present() ? base.ok(p.version()) : base.optional("doctor.tip.containerOptional");
            }));
            if (isWindows()) {
                DoctorCheck wsl = DoctorCheck.checking("wsl", "remote", "WSL", "wsl.exe");
                specs.add(probe(wsl, base -> {
                    String path = DoctorProbes.resolvedPath(List.of("wsl.exe"));
                    return path.isEmpty() ? base.optional("doctor.tip.wslOptional") : base.ok(path);
                }));
            }
        }

        // System ----------------------------------------------------------------------------------
        DoctorCheck prereqs = DoctorCheck.checking("prereqs", "system", tr("doctor.label.prereqs"), "");
        String installNode = s.getNodePath();
        specs.add(probe(prereqs, base -> {
            List<String> found = new ArrayList<>();
            List<String> missing = new ArrayList<>();
            List<String> fromSettings = new ArrayList<>(); // the Settings Node.js and npm beside it: Install uses them
            boolean npmThere = NpmServerBins.settingsNpm(installNode) != null;
            settingsPrereq(found, missing, fromSettings, "npm", npmThere);
            prereq(found, missing, "python", List.of("python3"), List.of("python"));
            prereq(found, missing, "tar", List.of("tar"), null);
            settingsPrereq(found, missing, fromSettings, "node", nodeChosen(installNode));
            if (!fromSettings.isEmpty()) { // named as such
                found.add(tr("doctor.prereqs.fromSettingsNode", String.join(", ", fromSettings)));
            }
            String detail = String.join(", ", found);
            return missing.isEmpty()
                    ? base.ok(detail)
                    : base.warn(detail, "doctor.tip.prereqs", String.join(", ", missing));
        }));
        // The project tree and language servers follow the disk through the system's file watcher; without one
        // (Linux: the user's inotify instances used up) folders are polled, which the user should hear about.
        DoctorCheck watch = DoctorCheck.checking("fileWatch", "system", tr("doctor.label.fileWatch"), "");
        specs.add(probe(watch, base -> {
            String why = WatchServices.probe();
            why = why != null ? why : WatchServices.fallbackReason();
            return why == null ? base.ok(tr("doctor.fileWatch.native")) : base.warn(why, "doctor.tip.fileWatchPolling");
        }));
        // JavaFX drawing on the CPU because its GPU pipeline could not start: the whole window lags, and says nothing.
        DoctorCheck rendering = DoctorCheck.checking("rendering", "system", tr("doctor.label.rendering"), "");
        specs.add(terminal(
                RenderPipeline.softwareFallback()
                        ? rendering.warn(tr("doctor.rendering.software"), "doctor.tip.renderingSoftware")
                        : rendering.ok(tr("doctor.rendering.hardware"))));
        Os.Kind os = Os.current();
        if (s.isAdminSave() && ElevatedSave.supportedOnOs(os)) {
            DoctorCheck admin = DoctorCheck.checking(
                            "adminSave",
                            "system",
                            tr("doctor.label.adminSave"),
                            os == Os.Kind.MAC ? ElevatedSave.OSASCRIPT : ElevatedSave.PKEXEC)
                    .withSettings("editor");
            if (os == Os.Kind.MAC) {
                specs.add(terminal(admin.ok(""))); // osascript ships with macOS
            } else {
                specs.add(probe(admin, base -> {
                    DoctorProbes.Presence p = DoctorProbes.version(List.of(ElevatedSave.PKEXEC));
                    return p.present() ? base.ok(p.version()) : base.missing("doctor.tip.missing", ElevatedSave.PKEXEC);
                }));
            }
        }
        if (s.isHtmlPreviewSupport()) {
            DoctorCheck browsers = DoctorCheck.checking("browsers", "system", tr("doctor.label.browsers"), "")
                    .withSettings("web");
            specs.add(probe(
                    browsers,
                    base -> base.ok(Browsers.detect().stream()
                            .map(HtmlPreviewCoordinator::label) // "System Default" in the UI's language
                            .reduce((a, b) -> a + " · " + b)
                            .orElse(""))));
        }

        // Plugins ---------------------------------------------------------------------------------
        specs.addAll(pluginRows(s, ops.plugins(), ops.pluginStore()));

        return specs;
    }

    // --- rows --------------------------------------------------------------------------------------

    /**
     * The Plugins section: what this session runs, then one row per plugin that failed to load or to start,
     * started slowly, or changed since it was enabled — what used to show nowhere but the log. No "Turn on":
     * enabling plugins is a security decision made on the Settings page. Pure over the manager's state.
     */
    static List<DoctorService.CheckSpec> pluginRows(Settings s, com.editora.plugin.@Nullable PluginManager plugins) {
        return pluginRows(s, plugins, null);
    }

    /** {@link #pluginRows(Settings, PluginManager)}, with a row for each enabled plugin changed since consent. */
    static List<DoctorService.CheckSpec> pluginRows(
            Settings s,
            com.editora.plugin.@Nullable PluginManager plugins,
            com.editora.config.@Nullable PluginStore store) {
        List<DoctorService.CheckSpec> rows = new ArrayList<>();
        if (plugins == null) {
            return rows;
        }
        DoctorCheck summary = DoctorCheck.checking("plugins", "plugins", tr("doctor.label.plugins"), "")
                .withSettings("plugins");
        if (PluginManager.disabledForSession()) {
            rows.add(terminal(summary.warn(tr("doctor.plugins.disabledForSession"), "")));
            return rows;
        }
        if (!s.isPluginSupport()) {
            rows.add(terminal(summary.disabled()));
            return rows;
        }
        long running = plugins.launchSet().stream()
                .filter(d -> d.enabled() && d.loadError() == null && !plugins.startFailed(d.id()))
                .count();
        rows.add(terminal(summary.ok(
                tr("doctor.plugins.summary", running, plugins.descriptors().size()))));
        for (PluginDescriptor d : plugins.descriptors()) {
            PluginDescriptor.LoadProblem runtime = plugins.runtimeProblem(d.id());
            String problem = d.loadError() != null
                    ? PluginLoadProblems.text(d)
                    : runtime != null ? PluginLoadProblems.text(runtime) : null;
            if (problem == null
                    && store != null
                    && store.isEnabled(d.id())
                    && store.changedSinceConsent(d.id(), d.digest())) {
                // Enabled, but not run: it is not what the user agreed to. The Settings row's pill says the same.
                problem = tr("settings.plugins.changedPill");
            }
            boolean languagesOnly = false;
            List<String> languageProblems = UserLanguageFiles.pluginProblems(d.id());
            if (problem == null && !languageProblems.isEmpty()) {
                // It runs, but some of its languages or servers could not be used: a warning, as on its Settings row.
                problem = tr("settings.plugins.languageProblems", String.join("; ", languageProblems));
                languagesOnly = true;
            }
            if (problem == null) {
                continue;
            }
            DoctorCheck row = DoctorCheck.checking("plugin:" + d.id(), "plugins", d.displayName(), d.id())
                    .withSettings("plugins");
            boolean slow = languagesOnly
                    || (d.loadError() == null
                            && runtime != null
                            && runtime.kind() == PluginDescriptor.LoadProblem.Kind.SLOW_START);
            rows.add(terminal(slow ? row.warn(problem, "") : row.missing("doctor.tip.pluginProblem", problem)));
        }
        return rows;
    }

    /** A feature-off row: gray, never probed, with a "Turn on" for {@code enableKey} ("" = none offered). */
    private static DoctorCheck offRow(DoctorCheck placeholder, String enableKey) {
        // A whole section that is off says so in its label; a tip repeating it would be noise.
        boolean section = placeholder.label().equals(tr("doctor.label.sectionOff"));
        DoctorCheck off = section ? placeholder.disabled("") : placeholder.disabled();
        return enableKey.isEmpty() ? off : off.withEnable(enableKey);
    }

    /**
     * The TypeScript / JavaScript server's row once its command is found: OK with the TypeScript it runs, or a
     * warning when there is no TypeScript with a tsserver beside it (TypeScript 7 has none), in which case the
     * server does not start outside a trusted folder that has its own; or when that TypeScript
     * is 6 or newer, which leaves out an installed {@code @types/node}. Update installs Editora's own
     * TypeScript 5.9, which the server then prefers; a row that offers no Update ({@code ownCommand}) says to use
     * Install on the Settings card instead (B113).
     */
    static DoctorCheck typeScriptServerRow(
            DoctorCheck base, List<String> argv, String path, @Nullable Path config, boolean ownCommand) {
        Path exe = LspManager.typeScriptServerExecutable(argv);
        TypeScriptServer.Sdk sdk = TypeScriptServer.sdk(exe, TypeScriptServerInstall.ownTsserver(config));
        Path tsserver = sdk.tsserver();
        String suffix = ownCommand ? "Own" : "";
        if (tsserver == null) {
            String version = sdk.besideVersion();
            return version.isEmpty()
                    ? typeScriptTrouble(base, ownCommand, path, "doctor.tip.typescriptSdkMissing" + suffix)
                    : typeScriptTrouble(
                            base, ownCommand, path, "doctor.tip.typescriptSdkWithoutTsserver" + suffix, version);
        }
        String detail = sdk.version().isEmpty() ? path : tr("doctor.detail.typescriptSdk", sdk.version(), tsserver);
        if (!sdk.suitable()) {
            return typeScriptTrouble(
                    base, ownCommand, detail, "doctor.tip.typescriptSdkTooNew" + suffix, sdk.version());
        }
        return base.ok(detail);
    }

    private static DoctorCheck typeScriptTrouble(
            DoctorCheck base, boolean ownCommand, String detail, String tip, String... args) {
        return ownCommand ? base.warn(detail, tip, args) : base.outdated(detail, tip, args);
    }

    /**
     * {@code row} for jdtls, with the Java its launcher runs on (fourth review C5: with {@code JAVA_HOME} on 17 it
     * ran on another JDK and nothing said which), and a warning when the launcher's {@code python3} is missing
     * on Linux or macOS. Probes off the FX thread.
     */
    static DoctorCheck jdtlsRuntime(
            DoctorCheck row,
            @Nullable String defaultJdk,
            @Nullable String launcherPath,
            java.nio.file.@Nullable Path projectRoot) {
        if (row.status() != DoctorStatus.OK && row.status() != DoctorStatus.WARN) {
            return row; // an outdated (WARN) install runs on a Java too, and says which
        }
        boolean windows = Os.isWindows();
        if (!windows && DoctorProbes.resolvedPath(List.of("python3")).isEmpty()) {
            return row.warn(row.detail(), "doctor.tip.jdtlsNeedsPython");
        }
        int min = JavaRuntimes.serverMinMajor(launcherPath);
        Path launcherJava = JavaRuntimes.launcherJava();
        int launcher = launcherJava == null ? 0 : JavaRuntimes.javaMajor(launcherJava);
        var java = JavaRuntimes.serverJava(
                launcher, JavaRuntimes.discover(), JavaRuntimes.preferredHomeHere(defaultJdk), min);
        if (java.missing()) {
            // the floor the installed jdtls states, not a fixed 21: 1.63 needs 25
            return row.warn(row.detail(), "doctor.tip.jdtlsNoJava", String.valueOf(min));
        }
        // the java that runs, links resolved, and its version in every case
        Path runs = java.executable() != null ? Path.of(java.executable()) : launcherJava;
        if (runs == null) {
            return row;
        }
        try {
            runs = runs.toRealPath();
        } catch (IOException | RuntimeException e) {
            // shown as named
        }
        int major = JavaRuntimes.javaMajor(runs);
        String shown = major > 0 ? runs + " (Java " + major + ")" : runs.toString();
        DoctorCheck named = row.withDetail(row.detail() + " · " + tr("doctor.detail.jdtlsRunsOn", shown));
        // the project's JDK with no sources: parameters read arg0, and how to fix it is said here
        // only the JDKs this window's project gets, each named
        var bare = JavaRuntimes.withoutSourcesFor(
                JavaRuntimes.discover(), JavaRuntimes.preferredHomeHere(defaultJdk), projectRoot);
        if (bare.isEmpty() || named.status() != DoctorStatus.OK) {
            return named;
        }
        String majors = String.join(
                ", ", bare.stream().map(j -> String.valueOf(j.major())).toList());
        String paths =
                String.join(", ", bare.stream().map(JavaRuntimes.Jdk::path).toList());
        return named.warn(named.detail(), "doctor.tip.jdkNoSources", majors, paths);
    }

    static DoctorCheck jdtlsRuntime(DoctorCheck row, @Nullable String defaultJdk, @Nullable String launcherPath) {
        return jdtlsRuntime(row, defaultJdk, launcherPath, null);
    }

    /**
     * One language server: its resolved path (and Pyright's npm version) when found. Missing, it is a problem
     * only when something in this window needs it; otherwise it is "not installed", Install… kept.
     */
    private DoctorService.CheckSpec serverRow(String serverId, Needs needs) {
        List<String> argv = ops.lspServerArgv(serverId);
        Path config = host.configDir();
        CustomServers.Server customServer = CustomServers.byId(serverId);
        boolean custom = customServer != null;
        DoctorCheck row = DoctorCheck.checking(
                        "lsp." + serverId, "lsp", serverLabel(serverId), shownCommand(argv, config))
                // the page's Language picker on this server's card; a server of the user's: its file; a plugin's:
                // the Plugins page, where it is switched off
                .withSettings(
                        customServer == null
                                ? "lsp:" + serverId
                                : customServer.plugin() != null ? "plugins" : CUSTOM_SERVERS_SETTINGS);
        DoctorCheck.Install install = installKindFor(serverId);
        // a command other than the default (the default text is not the user's own)
        boolean configured = ops.lspServerCommandSet(serverId);
        // The user's own command (not one Editora's install wrote, inside the config dir): Install changes nothing it
        // runs, so the row offers Settings… only.
        boolean ownCommand = configured && !PinnedVersions.anyInside(argv, config);
        if (install != DoctorCheck.Install.NONE && !ownCommand) {
            row = row.withInstall(install, installArgFor(serverId));
        }
        String npmPackage = InstallCatalog.npmPackage(serverId);
        LspCoordinator.ServerTrouble failing = ops.lspServerFailure(serverId);
        PinnedVersions.Pin pin = PinnedVersions.forServer(serverId).orElse(null);
        String latest = latestFor(row.id());
        String nodeSetting = host.settings().getNodePath();
        String mavenJdk = host.settings().getMavenJdkHome();
        Path projectRoot = ops.projectRoot();
        return probe(row, base -> {
            if (argv.isEmpty()) {
                // No command at all (an uninstalled maven-pom): say that, not "not found on PATH".
                boolean needed =
                        DoctorNeeds.serverNeeded(serverId, needs.openServers(), needs.rootServers(), configured);
                return needed ? base.missing("doctor.tip.notConfigured") : base.optional("doctor.tip.notConfigured");
            }
            // an npm -g server may be in the Settings Node.js's own folder, off PATH
            String path = DoctorProbes.resolvedPath(NpmServerBins.resolve(serverId, argv, nodeSetting));
            if (path.isEmpty()) {
                boolean needed =
                        DoctorNeeds.serverNeeded(serverId, needs.openServers(), needs.rootServers(), configured);
                if (!needed) {
                    return base.optional("doctor.tip.serverOptional");
                }
                return base.missing(
                        base.install() == DoctorCheck.Install.NONE
                                ? "doctor.tip.missing"
                                : "doctor.tip.missingInstallable",
                        argv.get(0));
            }
            String node = DoctorRules.launcherNode(Path.of(path));
            if (node != null && DoctorProbes.resolvedPath(List.of(node)).isEmpty() && !nodeChosen(nodeSetting)) {
                // an npm launcher (#!/usr/bin/env node) with no Node.js: it can only die at start
                return base.warn(path, "doctor.tip.serverNeedsNode");
            }
            if (TypeScriptServer.SERVER_ID.equals(serverId)) {
                // found is not enough: it needs a tsserver (E4)
                return withNewer(
                        typeScriptServerRow(base, argv, path, config, ownCommand), serverId, argv, path, latest);
            }
            if (LspServerRegistry.MAVEN_POM_SERVER_ID.equals(serverId)) {
                // `java` found is not enough either: the command loads a folder of jars, and an emptied folder or
                // the upstream bundle without the jars it leaves out looked installed.
                List<String> missingJars = MavenServerInstall.missingJars(argv);
                if (!missingJars.isEmpty()) {
                    return base.missing("doctor.tip.mavenIncomplete", String.join(", ", missingJars));
                }
            }
            if ("xml".equals(serverId)
                    && ((failing != null && failing.refused()) || LemminxMavenGuard.loadsLemminxMaven(argv, true))) {
                // Editora does not start an XML command that loads lemminx-maven: not "OK"
                return base.missing("doctor.tip.xmlLoadsMaven").withDetail(path);
            }
            if (failing != null && failing.crashed() && failing.detail().isEmpty()) {
                // given up after crashing, with nothing on stderr: not OK while this window runs none (Bash A7)
                return base.warn(path, "doctor.tip.serverCrashLoop");
            }
            if (failing != null) {
                // it starts, then fails every request (C2); or it exits before it is ready, saying why (XML A4)
                return base.warn(failing.detail(), troubleTip(serverId, failing.crashed(), base.install()));
            }
            String javaFallback = "xml".equals(serverId) ? XmlServerInstall.javaFallbackVersion(argv, config) : null;
            if (javaFallback != null) {
                // the pom bundle's lemminx, not the pinned native build: named as such
                return base.ok(tr("lsp.xml.javaFallback", javaFallback) + " — " + path);
            }
            if (pin != null) {
                // Which release, and whether it is older than the one Editora installs and is tested with (D8).
                List<String> locations = new ArrayList<>(argv);
                locations.add(path);
                Path own = LspServerRegistry.JAVA_SERVER_ID.equals(serverId) ? Path.of(path) : null;
                Supplier<String> printed = InstallCatalog.CLOJURE_LSP_ID.equals(pin.stepId())
                        ? () -> DoctorProbes.output(withArgs(argv, "--version"))
                        : npmPackage != null ? () -> DoctorRules.npmPackageVersion(Path.of(path)) : null;
                DoctorCheck pinned = pinnedRow(base, pin, config, locations, own, printed, path, true);
                if ("html".equals(serverId) && WebServerInstall.typeScriptLibsMissing(Path.of(path))) {
                    // its <script> has no DOM or standard library: the server logs "Unable to load library" (A2)
                    return ownCommand
                            ? base.warn(pinned.detail(), "doctor.tip.htmlNoTsLibsOwn")
                            : base.outdated(pinned.detail(), "doctor.tip.htmlNoTsLibs");
                }
                return own != null ? jdtlsRuntime(pinned, mavenJdk, path, projectRoot) : pinned;
            }
            // An npm launcher prints no version (Pyright) or none Doctor asks for; its package.json says (review B16,
            // Bash review A12: every npm-installed server, not only Pyright).
            String version = npmPackage != null ? DoctorRules.npmPackageVersion(Path.of(path)) : "";
            String detail = version.isEmpty() ? path : version + " — " + path;
            String tested = "bash".equals(serverId) ? DoctorRules.versionOf(version, npmPackage) : null;
            if (tested != null && !VersionFloor.BASH_LANGUAGE_SERVER.metBy(tested)) {
                // older than the release Editora's shell support is checked against: Update installs the pin (D4)
                return base.outdated(detail, "doctor.tip.bashServerOld", tested, InstallCatalog.BASH_LS_VERSION);
            }
            return withNewer(base.ok(detail), serverId, argv, path, latest);
        });
    }

    /**
     * A server row's command line as its subtitle: a program inside Editora's config folder is named by its file name,
     * "(Editora's copy)", since the subtitle is elided from the left and the long private path left only "...stdio"
     *; the row's detail keeps the full path. Other commands are shown whole. Pure.
     */
    static String shownCommand(List<String> argv, @Nullable Path config) {
        String whole = String.join(" ", argv);
        if (argv.isEmpty() || config == null || !PinnedVersions.anyInside(argv.subList(0, 1), config)) {
            return whole;
        }
        String program;
        try {
            Path name = Path.of(argv.get(0)).getFileName();
            program = name == null ? argv.get(0) : name.toString();
        } catch (RuntimeException e) {
            return whole;
        }
        List<String> shown = new ArrayList<>(argv);
        shown.set(0, program);
        return tr("doctor.command.editorasCopy", String.join(" ", shown));
    }

    /**
     * The tip of a server given up on: it crashes at start or fails its requests. Install… is offered when it can help;
     * for the user's own command ({@code install} NONE) the tip says to fix it there instead, and only the XML tip
     * mentions lemminx's Java fallback. Pure.
     */
    static String troubleTip(String serverId, boolean crashed, DoctorCheck.Install install) {
        if (install == DoctorCheck.Install.NONE) {
            return "doctor.tip.serverTroubleOwn";
        }
        if (!crashed) {
            return "doctor.tip.serverFailing";
        }
        return "xml".equals(serverId) ? "doctor.tip.serverCrashingXml" : "doctor.tip.serverCrashing";
    }

    /**
     * Whether the Node.js chosen in Settings ({@code setting}, blank = none) is a program that exists: the language
     * servers that are Node.js scripts get its folder on their PATH, so a missing {@code node} on PATH does not stop
     * them. File reads only.
     */
    static boolean nodeChosen(@Nullable String setting) {
        if (setting == null || setting.isBlank()) {
            return false;
        }
        var bin = NodeRuntimes.resolveLocal(null, null, "", setting).binDir();
        return bin.isPresent() && Files.isDirectory(bin.get());
    }

    /**
     * {@code ok} — a working server's row — as a "newer release available" row when Check for Newer Versions found
     * a {@code latest} release newer than the one installed. The installed version is the npm package's beside the
     * launcher, or what the server prints ({@code gopls version}, {@code --version} for the archives). Runs on the
     * probe pool.
     */
    private static DoctorCheck withNewer(
            DoctorCheck ok, String serverId, List<String> argv, String path, @Nullable String latest) {
        LatestVersions.Source source = LatestVersions.forServer(serverId).orElse(null);
        if (latest == null || source == null || ok.status() != DoctorStatus.OK) {
            return ok;
        }
        String installed = switch (source.registry()) {
            case NPM -> {
                String named = DoctorRules.npmPackageVersion(Path.of(path)); // "name version"
                yield named.startsWith(source.name() + " ")
                        ? named.substring(source.name().length() + 1)
                        : null;
            }
            case GO -> Versions.firstNumber(DoctorProbes.output(withArgs(List.of(argv.get(0)), "version")));
            default -> Versions.firstNumber(DoctorProbes.output(withArgs(List.of(argv.get(0)), "--version")));
        };
        return installed != null && LatestVersions.isNewer(latest, installed)
                ? ok.newer(ok.detail(), installed, latest)
                : ok;
    }

    /**
     * The row of a found server or tool whose version Editora pins ({@link PinnedVersions}): OK with the version
     * it is, or a warning with Update when it is older than the pin. Editora's own copy (one of {@code locations}
     * lies in the pin's folder under {@code config}) is read from its install receipt, else from its files; the
     * user's own from {@code own} (a jdtls launcher) or what it {@code printed} for {@code --version}. Editora's
     * copy whose version cannot be told also offers Update — it predates receipts, so it may be from an older pin.
     * The user's older copy gets Update only when {@code updateOwn} (Update then switches to Editora's copy);
     * otherwise just the warning. Runs on the probe pool.
     */
    private static DoctorCheck pinnedRow(
            DoctorCheck base,
            PinnedVersions.Pin pin,
            @Nullable Path config,
            List<String> locations,
            @Nullable Path own,
            @Nullable Supplier<String> printed,
            String where,
            boolean updateOwn) {
        Path dir = config == null ? null : config.resolve(pin.destSubpath());
        boolean editoras = PinnedVersions.anyInside(locations, dir);
        String installed = editoras && dir != null ? PinnedVersions.installedVersion(pin, dir) : null;
        if (installed == null && own != null) {
            installed = PinnedVersions.fingerprint(pin.stepId(), own);
        }
        if (installed == null && printed != null) {
            installed = PinnedVersions.fromVersionOutput(pin.stepId(), printed.get());
        }
        String version = installed == null ? "" : PinnedVersions.label(pin.stepId(), installed);
        String detail = version.isEmpty() ? where : version + " — " + where;
        return switch (PinnedVersions.freshness(pin, installed)) {
            case CURRENT -> base.ok(detail);
            case OUTDATED ->
                editoras
                        ? base.outdated(detail, "doctor.tip.pinOutdated", version, pin.label())
                        : updateOwn
                                ? base.outdated(detail, "doctor.tip.ownOutdated", version, pin.label())
                                : base.warn(detail, "doctor.tip.ownOutdatedConfigured", version, pin.label());
            case UNKNOWN -> editoras ? base.outdated(detail, "doctor.tip.pinUnknown", pin.label()) : base.ok(detail);
        };
    }

    /** A row for one of bash-language-server's tools: its version when it runs, else Install…. */
    private DoctorService.CheckSpec bashToolRow(String toolId, Needs needs) {
        String command = ops.bashTool(toolId);
        String label = InstallCoordinator.toolName(toolId);
        DoctorCheck row = DoctorCheck.checking("lsp.bash." + toolId, "format", label, command)
                .withSettings("lsp:bash") // bash-language-server's card holds its tools' paths
                .withInstall(DoctorCheck.Install.TOOL, toolId);
        List<String> argv = List.of(command);
        boolean needed = needs.shellOpen();
        PinnedVersions.Pin pin = PinnedVersions.forStep(toolId).orElse(null);
        Path config = host.configDir();
        // A bare name is the copy on PATH, which Editora's own replaces once installed; a path is the user's choice.
        boolean fromPath = command.indexOf('/') < 0 && command.indexOf('\\') < 0;
        return probe(row, base -> {
            DoctorProbes.Presence p = DoctorProbes.version(argv);
            if (p.present()) {
                if (pin == null) {
                    return base.ok(p.version());
                }
                String path = DoctorProbes.resolvedPath(argv);
                return pinnedRow(
                        base,
                        pin,
                        config,
                        List.of(command, path),
                        null,
                        () -> DoctorProbes.output(withArgs(argv, "--version")),
                        path.isEmpty() ? command : path,
                        fromPath
                                || PinnedVersions.anyInside(
                                        List.of(command), config == null ? null : config.resolve(pin.destSubpath())));
            }
            // ShellCheck's absence costs the problems, shfmt's the formatting: one tip each
            String tip = "shellcheck".equals(toolId) ? "doctor.tip.shellcheckMissing" : "doctor.tip.shfmtMissing";
            return needed ? base.missing(tip, command) : base.optional(tip, command);
        });
    }

    /** Ruff or Black for Format Document on Python files (adl's decision 4). */
    private DoctorService.CheckSpec pythonFormatterRow(boolean formatOnSave) {
        var resolver = ops.pythonInterpreter();
        DoctorCheck row = DoctorCheck.checking(
                        "python.formatter", "format", tr("doctor.label.pythonFormatter"), "ruff / black")
                .withHelp(RUFF_INSTALL_URL);
        return probe(row, base -> {
            Path venv = resolver == null ? null : resolver.get().venv();
            if (venv != null && venv.getFileSystem() != FileSystems.getDefault()) {
                venv = null; // Ruff/Black run on this machine: a remote environment's tools cannot
            }
            var found = PythonFormatter.findLocal(venv);
            if (found.isEmpty()) {
                return formatterAbsent(base, formatOnSave);
            }
            DoctorProbes.Presence p = DoctorProbes.version(List.of(found.get().executable()));
            String version = p.present() && !p.version().isBlank()
                    ? p.version()
                    : found.get().name();
            return base.ok(version + " — " + found.get().executable());
        });
    }

    /**
     * Pure: the Python formatter row when neither Ruff nor Black is found. Formatting is optional, so that is a note
     * ("not installed"), not a warning beside real problems — unless Format on save asks for one (Python review 2,
     * C111).
     */
    static DoctorCheck formatterAbsent(DoctorCheck base, boolean formatOnSave) {
        return formatOnSave
                ? base.warn("", "doctor.tip.pythonFormatterOnSave")
                : base.optional("doctor.tip.pythonFormatter");
    }

    /**
     * The AI provider the actions and chat use: a key is set where the provider needs one, or Codex's command or
     * the {@code claude} program is installed. No network call — whether the endpoint answers is the AI page's Test button's job.
     */
    private DoctorService.CheckSpec aiProviderRow(Settings s) {
        AiProvider provider = AiProvider.from(s.getAiProvider());
        String name = tr("settings.ai.provider." + provider.id());
        DoctorCheck row = DoctorCheck.checking("ai.provider", "ai", tr("doctor.label.aiProvider"), name)
                .withSettings("ai");
        if (provider == AiProvider.CODEX) {
            List<String> codex = AcpAgentRegistry.commandFor("codex", agentOverrides(s));
            return probe(row, base -> {
                String path = DoctorProbes.resolvedPath(codex);
                return path.isEmpty()
                        ? base.missing("doctor.tip.missing", codex.isEmpty() ? "codex" : codex.get(0))
                        : base.ok(path);
            });
        }
        if (provider == AiProvider.CLAUDE_CLI) {
            List<String> claude = AcpAgentRegistry.commandFor("claude-cli", agentOverrides(s));
            return probe(row, base -> {
                Path found = AgentCoordinator.locateClaude(claude);
                return found == null ? base.missing("doctor.tip.missing", "claude") : base.ok(found.toString());
            });
        }
        boolean keyMissing =
                provider.requiresApiKey() && s.getApiKeyFor(provider).isBlank();
        String endpoint = s.getAiEndpointFor(provider);
        return terminal(
                keyMissing
                        ? row.missing("doctor.tip.aiKey", name)
                        : row.ok(endpoint == null || endpoint.isBlank() ? provider.defaultEndpoint() : endpoint));
    }

    /**
     * jkit (jkit-project.dev), which installs and picks the project's JDK, Maven, Gradle, sbt and GraalVM: its
     * version, and the worst of its own {@code jkit doctor} checks. Optional: without it Editora reads
     * {@code .sdkmanrc} itself and uses the JDKs it finds.
     */
    private DoctorService.CheckSpec jkitRow(@Nullable Path projectRoot) {
        DoctorCheck row = DoctorCheck.checking("build.jkit", "build", "jkit", "jkit doctor")
                .withSettings("buildTools");
        return probe(row, base -> {
            String jkit = JkitCli.locate();
            if (jkit == null) {
                return base.optional("doctor.tip.jkitOptional");
            }
            String version = JkitCli.version(jkit);
            String detail = (version == null ? "" : version + " — ") + jkit;
            Path dir = projectRoot != null && ExecTargets.runsHere(projectRoot) ? projectRoot : null;
            List<JkitCli.DoctorCheck> checks =
                    JkitCli.parseDoctor(JkitCli.doctor(jkit, dir, false).doc());
            String failed = jkitFailure(checks);
            return failed == null ? base.ok(detail) : base.warn(detail, "doctor.tip.jkitProblem", failed);
        });
    }

    /** The first failed {@code jkit doctor} check, with its fix, or null when none failed. Pure. */
    static @Nullable String jkitFailure(List<JkitCli.DoctorCheck> checks) {
        for (JkitCli.DoctorCheck c : checks) {
            if ("fail".equals(c.level())) {
                return c.fix() == null ? c.message() : c.message() + " — " + c.fix();
            }
        }
        return null;
    }

    /**
     * A build tool: the command its tool window runs — the setting, the project's wrapper, else the bare name
     *. Missing, it is amber when the project has its marker file, else "not installed".
     */
    private DoctorService.CheckSpec buildTool(BuildTool tool, Settings s, Needs needs) {
        String override = host.projectScope().buildCommand(tool, s); // a trusted project's command, else the user's
        List<String> configured = ConfiguredCommand.tokens(override, tool.commandExample());
        String label = "go".equals(tool.id()) ? tr("doctor.label.goToolchain") : tool.displayName();
        DoctorCheck row = DoctorCheck.checking("build." + tool.id(), "build", label, String.join(" ", configured))
                .withSettings("buildTools");
        Path projectRoot = ops.projectRoot();
        // The build file the active module runs with — a module's wrapper sits at the project root above it —
        // rather than the project root's: Doctor said "mvn on PATH" while every build ran ./mvnw.
        Path detected = ops.buildRoot(tool);
        Path root = detected != null ? detected : projectRoot;
        String summary = ops.buildExecutableSummary(tool);
        boolean windows = isWindows();
        boolean wrapperKind = hasWrapper(tool);
        return probe(row, base -> {
            boolean project = detected != null || (root != null && needs.rootHasAny(tool.markers()));
            List<String> argv = configured;
            if (project && root != null) { // project implies root: detected, or checked above
                try {
                    argv = tool.executable(root, projectRoot != null ? projectRoot : root, windows, override);
                } catch (RuntimeException e) {
                    argv = configured;
                }
            }
            String path = DoctorProbes.resolvedPath(argv);
            if (!path.isEmpty()) {
                String command = String.join(" ", argv);
                DoctorCheck found = base.withCommand(summary == null ? command : command + " — " + summary);
                if (tool == BuildTool.CLOJURE && ClojureLauncher.inspect(path) != null) {
                    // Debian's `clojure` package: a clojure.main launcher with no -M, deps.edn or aliases.
                    return found.warn(path, "doctor.tip.clojurePlainLauncher", path);
                }
                return found.ok(path);
            }
            if (project) {
                return base.warn(
                        "",
                        "doctor.tip.buildNeeded",
                        argv.isEmpty() ? label : argv.get(0),
                        tool.markers().get(0));
            }
            return wrapperKind
                    ? base.optional("doctor.tip.buildOptional", tool.displayName())
                    : base.optional("doctor.tip.buildOptionalNoWrapper", tool.displayName());
        });
    }

    /** Whether a build tool has a project wrapper (Maven's mvnw, Gradle's gradlew) that makes it optional. */
    private static boolean hasWrapper(BuildTool tool) {
        return tool == BuildTool.MAVEN || tool == BuildTool.GRADLE;
    }

    private static boolean isWindows() {
        return Os.isWindows();
    }

    // --- helpers -----------------------------------------------------------------------------------

    /**
     * A standard "present + version, else missing" tool row, asking for the version with {@code versionArg};
     * {@code latest} is its newest release as Check for Newer Versions found it, or null.
     */
    private static DoctorService.CheckSpec versionedTool(
            DoctorCheck placeholder, List<String> cmd, String toolName, String versionArg, @Nullable String latest) {
        return probe(placeholder, base -> {
            DoctorProbes.Presence p = DoctorProbes.version(cmd, versionArg);
            if (!p.present()) {
                return base.missing(
                        base.install() == DoctorCheck.Install.NONE
                                ? "doctor.tip.missing"
                                : "doctor.tip.missingInstallable",
                        toolName);
            }
            // A found tool that printed no version still says where it is, so no green row has an empty column.
            DoctorCheck ok = base.ok(p.version().isBlank() ? DoctorProbes.resolvedPath(cmd) : p.version());
            String installed = Versions.firstNumber(p.version());
            return latest != null && installed != null && LatestVersions.isNewer(latest, installed)
                    ? ok.newer(ok.detail(), installed, latest)
                    : ok;
        });
    }

    /**
     * The Python that Run, Debug and the tests use for this window's project — the same resolver they use (its
     * venv, the picked or global interpreter, else {@code python3}/{@code python}, {@code py -3} on Windows) —
     * and its version, rather than whether a {@code python3} happens to be on PATH.
     */
    private DoctorService.CheckSpec pythonRun(Settings s) {
        Path root = ops.projectRoot();
        String choice = ops.pythonInterpreterChoice();
        String setting = host.projectScope().debugTool("python", s.getPythonDebugCommand());
        // The window's resolver when it has one: the active Python file's interpreter (its venv, the picked one,
        // a remote host's) — what the status bar shows and Pyright is told, so Doctor has one Python row.
        var resolver = ops.pythonInterpreter();
        boolean elsewhere = resolver != null && ops.pythonInterpreterElsewhere();
        DoctorCheck row = DoctorCheck.checking("run.python", "run", tr("doctor.label.pythonInterpreter"), "python")
                .withSettings("lsp:python"); // the LSP page's Python card, editable with debugging off (Python 2, C101)
        return probe(row, base -> {
            PythonInterpreters.PythonInterpreter py = resolver != null
                    ? resolver.get()
                    : PythonInterpreters.resolveLocal(null, root, "", choice, setting);
            String what = String.join(" ", py.command()) + " (" + PythonInterpreterView.reason(py) + ")";
            if (elsewhere) {
                return base.ok(what); // it runs on that machine, not here: named, not probed
            }
            List<String> argv = new ArrayList<>(PythonLaunch.withoutEnvPrefix(py.command()));
            argv.add("--version");
            String version = DoctorRules.firstLine(DoctorProbes.output(argv).strip(), "");
            if (!version.startsWith("Python")) {
                return base.warn(what, "doctor.tip.pythonInterpreter", String.join(" ", py.command()));
            }
            return base.ok(version + " — " + what);
        });
    }

    /**
     * The one Node.js row: the Node.js {@link com.editora.toolchain.NodeRuntimes} picks for this project —
     * what Run, Debug, npm scripts, the TypeScript server and the HTTP Client share — with its version and why.
     * Red only when the project needs Node (a {@code package.json}, or a JavaScript/TypeScript file open).
     */
    private DoctorService.CheckSpec nodeRun(Settings s, Needs needs) {
        Path root = ops.projectRoot();
        String setting = s.getNodePath();
        DoctorCheck row = DoctorCheck.checking(
                        "run.node", "run", tr("doctor.label.node"), setting.isBlank() ? "node" : setting)
                .withSettings("buildTools"); // the Node.js card on Build Tools
        return probe(row, base -> {
            boolean local = Vfs.isLocal(root);
            NodeRuntimes.NodeRuntime node = NodeRuntimes.resolveLocal(
                    local && root != null ? root.resolve("package.json") : null, local ? root : null, "", setting);
            base = base.withCommand(String.join(" ", node.command()));
            List<String> argv = new ArrayList<>(node.command());
            argv.add("--version");
            String version = DoctorRules.firstLine(DoctorProbes.output(argv).strip(), "");
            boolean forScripts =
                    needs.openServers().contains("typescript") || needs.rootHasAny(List.of("package.json"));
            // an open file's server that is a Node.js script (HTML, CSS, JSON, YAML, Bash…) needs it too (HTML A8)
            String servers = nodeServers(needs.openServers());
            boolean needed = forScripts || !servers.isEmpty();
            return switch (NodeRuntimeRow.status(version, needed)) {
                case OK -> base.ok(NodeRuntimeRow.detail(version, node));
                case MISSING ->
                    forScripts
                            ? base.missing("doctor.tip.nodeMissing", node.executable())
                            : base.missing(nodeServersTip(servers), node.executable(), servers);
                default -> base.optional("doctor.tip.nodeOptional");
            };
        });
    }

    /**
     * The names of {@code openServers} other than TypeScript's that are installed with npm — Node.js scripts — joined
     * for a sentence ("HTML, CSS"); "" for none. Pure.
     */
    static String nodeServers(Set<String> openServers) {
        return openServers.stream()
                .filter(id -> !TypeScriptServer.SERVER_ID.equals(id))
                .filter(id -> InstallCatalog.npmPackage(id) != null)
                .sorted()
                .map(DoctorCoordinator::serverLabel)
                .collect(Collectors.joining(", "));
    }

    /** The Node.js row's tip for {@link #nodeServers}: one server, or several ("…servers need it"). Pure (A109). */
    static String nodeServersTip(String servers) {
        return servers.contains(", ") ? "doctor.tip.nodeMissingServersMany" : "doctor.tip.nodeMissingServers";
    }

    /** A Run-section interpreter row: absent, it is only "not installed" (needed just for that file type). */
    private static DoctorService.CheckSpec optionalRunTool(
            String id, String label, List<String> cmd, @Nullable List<String> fallback, String fileKind) {
        DoctorCheck row = DoctorCheck.checking(id, "run", label, cmd.get(0));
        return probe(row, base -> {
            String path = DoctorProbes.resolvedPath(cmd);
            if (path.isEmpty() && fallback != null) {
                path = DoctorProbes.resolvedPath(fallback);
            }
            return path.isEmpty() ? base.optional("doctor.tip.runOptional", fileKind) : base.ok(path);
        });
    }

    /**
     * As {@link #prereq} for {@code name} on PATH, else from the Node.js chosen in Settings when {@code inSettings}
     * (its own, or npm beside it), which then goes to {@code fromSettings}.
     */
    private static void settingsPrereq(
            List<String> found, List<String> missing, List<String> fromSettings, String name, boolean inSettings) {
        if (DoctorProbes.onPath(List.of(name))) {
            found.add(name);
        } else {
            (inSettings ? fromSettings : missing).add(name);
        }
    }

    private static void prereq(
            List<String> found, List<String> missing, String name, List<String> cmd, @Nullable List<String> fallback) {
        boolean present = DoctorProbes.onPath(cmd) || (fallback != null && DoctorProbes.onPath(fallback));
        (present ? found : missing).add(name);
    }

    /** Display label for an LSP server id (the install catalog's names, e.g. {@code json} → "JSON"). */
    static String serverLabel(String serverId) {
        CustomServers.Server custom = CustomServers.byId(serverId);
        if (custom == null) {
            return tr("install.lang." + serverId);
        }
        String languages =
                String.join(", ", custom.languages().stream().sorted().toList());
        return custom.plugin() != null
                ? tr("doctor.label.pluginServer", custom.name(), languages, custom.plugin())
                : tr("doctor.label.customServer", custom.name(), languages);
    }

    /** The Settings… key of a row for one of the user's own servers: it opens {@code language-servers.json}. */
    static final String CUSTOM_SERVERS_SETTINGS = "lsp:custom-servers";

    static DoctorCheck.Install installKindFor(String serverId) {
        if (InstallCatalog.installableServerIds().contains(serverId)) {
            return DoctorCheck.Install.SERVER;
        }
        return switch (serverId) {
            case "java", "python", "typescript" -> DoctorCheck.Install.LANG;
            default -> DoctorCheck.Install.NONE;
        };
    }

    private static String installArgFor(String serverId) {
        return switch (serverId) {
            case "java" -> InstallCatalog.Lang.JAVA.name();
            case "python" -> InstallCatalog.Lang.PYTHON.name();
            case "typescript" -> InstallCatalog.Lang.JAVASCRIPT.name();
            default -> serverId;
        };
    }

    private static final Duration GH_PROBE_TIMEOUT = Duration.ofSeconds(20);

    /**
     * The gh row for a probe result ({@code null} = gh did not answer in time). The same probe the GitHub
     * integration uses, so the row cannot disagree with it: being offline is "could not check", not "not
     * signed in", and a gh too old for the CI-checks indicator is named as such. Pure.
     */
    static DoctorCheck ghCheck(DoctorCheck base, String executable, GitHubService.@Nullable Availability a) {
        if (a == null || !a.found()) {
            return base.missing("doctor.tip.missing", executable);
        }
        return switch (a.auth()) {
            case SIGNED_OUT, REJECTED -> base.warn(a.version(), "doctor.tip.ghAuth");
            case UNVERIFIED -> base.warn(a.version(), "doctor.tip.ghUnverified");
            case SIGNED_IN ->
                a.supportsChecks()
                        ? base.ok(a.version())
                        : base.warn(a.version(), "doctor.tip.ghOld", GhVersion.MINIMUM);
        };
    }

    /**
     * Probes the Claude Code CLI agent's program, {@code command} (the setting; blank finds {@code claude}): found as
     * the agent finds it, then {@code claude auth status}. Blocks: Doctor's probe thread.
     */
    static DoctorCheck claudeCliRow(DoctorCheck base, List<String> command) {
        Path claude = AgentCoordinator.locateClaude(command);
        if (claude == null) {
            return claudeCliCheck(base, null, null);
        }
        String home = System.getProperty("user.home", "");
        try (var readers = Executors.newVirtualThreadPerTaskExecutor()) {
            return claudeCliCheck(
                    base,
                    claude,
                    com.editora.claudecli.ClaudeCodeAgent.signedIn(
                            com.editora.claudecli.ClaudeCodeAgent::startScrubbed,
                            claude,
                            Path.of(home.isBlank() ? "." : home),
                            isWindows(),
                            readers));
        }
    }

    /**
     * The Claude Code CLI agent's row: {@code claude} found as the agent finds it ({@code null} = not found), and
     * whether {@code claude auth status} says it is signed in ({@code null} = it could not tell). Pure.
     */
    static DoctorCheck claudeCliCheck(DoctorCheck base, @Nullable Path claude, @Nullable Boolean signedIn) {
        if (claude == null) {
            return base.missing("doctor.tip.missing", "claude");
        }
        if (signedIn == null) {
            return base.warn(claude.toString(), "doctor.tip.claudeCliUnverified");
        }
        return signedIn ? base.ok(claude.toString()) : base.warn(claude.toString(), "doctor.tip.claudeCliAuth");
    }

    /** The glab row for a probe result ({@code null} = glab did not answer in time): {@link #ghCheck}'s twin. Pure. */
    static DoctorCheck glabCheck(DoctorCheck base, String executable, GitHubService.@Nullable Availability a) {
        if (a == null || !a.found()) {
            return base.missing("doctor.tip.missing", executable);
        }
        return switch (a.auth()) {
            case SIGNED_OUT, REJECTED -> base.warn(a.version(), "doctor.tip.glabAuth");
            case UNVERIFIED -> base.warn(a.version(), "doctor.tip.glabUnverified");
            case SIGNED_IN -> base.ok(a.version());
        };
    }

    /** The per-agent command overrides map ({@code AcpAgentRegistry.commandFor}'s second argument). */
    private static Map<String, String> agentOverrides(Settings s) {
        return Map.of(
                "claude", s.getAgentCommand(),
                "gemini", s.getGeminiAgentCommand(),
                "copilot", s.getCopilotAgentCommand(),
                "codex", s.getCodexAgentCommand(),
                "qwen", s.getQwenAgentCommand(),
                "opencode", s.getOpencodeAgentCommand(),
                "claude-cli", s.getClaudeCliAgentCommand());
    }

    private static List<String> withArgs(List<String> base, String... args) {
        List<String> cmd = new ArrayList<>(base);
        cmd.addAll(List.of(args));
        return cmd;
    }

    /** The row id of the XML server's schema cache. */
    static final String XML_CACHE_ID = DoctorCheck.CACHE_PREFIX + "xml";

    /**
     * The XML server's schema cache under the config folder: how much it holds and where, with Clear (XML review
     * D4). The grammars lemminx downloaded used to pile up in {@code ~/.lemminx}, out of sight.
     */
    static DoctorService.CheckSpec xmlCacheRow(Path dir) {
        DoctorCheck row = DoctorCheck.checking(XML_CACHE_ID, "lsp", tr("doctor.label.xmlCache"), "")
                .withSettings("lsp:" + XmlServerSettings.SERVER_ID);
        return probe(row, base -> {
            long size = XmlSchemaCache.size(dir);
            return size == 0
                    ? base.ok(tr("doctor.xmlCache.empty"))
                    : base.ok(StatusBar.formatSize(size) + " — " + dir.toAbsolutePath());
        });
    }

    /** The row id of lemminx-maven's artifact store ({@code ~/.m2/.lemminx-maven}). */
    static final String MAVEN_STORE_ID = DoctorCheck.CACHE_PREFIX + "lemminx-maven";

    /**
     * Where lemminx-maven keeps what it resolves: {@code .lemminx-maven} beside the local repository — settings.xml's
     * {@code <localRepository>}, else {@code ~/.m2/repository} — under the home Editora runs with (the server is
     * started with that {@code user.home}). lemminx-maven's {@code LocalRepositoryUtils} puts it in the local
     * repository's parent folder, so a moved repository moves the store too. The server is
     * sent this same absolute repository ({@code xml.maven.repo.local}), so {@code ${env.…}} and relative values
     * cannot make the two disagree. Reads settings.xml: call it off the FX thread.
     */
    static Path mavenStoreDir() {
        return mavenStoreDir(Path.of(System.getProperty("user.home", "")));
    }

    /** {@link #mavenStoreDir()} for the home {@code userHome}. */
    static Path mavenStoreDir(Path userHome) {
        Path repo = MavenPluginGoals.localRepository(userHome).toAbsolutePath().normalize();
        Path parent = repo.getParent();
        return (parent == null ? repo : parent).resolve(".lemminx-maven");
    }

    /**
     * lemminx-maven's artifact store: how much it holds and where, with Clear and Reveal. It piled up in
     * the passwd home's {@code ~/.m2}, which no Editora screen showed. {@code dir} is asked for in the probe, off the
     * FX thread (it reads settings.xml).
     */
    static DoctorService.CheckSpec mavenStoreRow(Supplier<Path> where) {
        DoctorCheck row = DoctorCheck.checking(MAVEN_STORE_ID, "lsp", tr("doctor.label.mavenStore"), "")
                .withSettings("lsp:" + LspServerRegistry.MAVEN_POM_SERVER_ID);
        return probe(row, base -> {
            Path dir = where.get();
            long size = XmlSchemaCache.size(dir);
            return size == 0
                    ? base.ok(tr("doctor.xmlCache.empty"))
                    : base.ok(StatusBar.formatSize(size) + " — " + dir.toAbsolutePath());
        });
    }

    /** Empties the cache a row reports, off the FX thread, then says how much went and checks again. */
    private void clearCache(DoctorCheck check) {
        Path config = host.configDir();
        @Nullable Path dir;
        String said;
        if (XML_CACHE_ID.equals(check.id()) && config != null) {
            dir = XmlServerSettings.cacheDir(config);
            said = "doctor.xmlCache.cleared";
        } else if (MAVEN_STORE_ID.equals(check.id())) {
            dir = null; // read off the FX thread below: it reads settings.xml
            said = "doctor.mavenStore.cleared";
        } else {
            return;
        }
        Thread.ofVirtual().name("doctor-clear-cache").start(() -> {
            long freed = XmlSchemaCache.clear(dir == null ? mavenStoreDir() : dir);
            Platform.runLater(() -> {
                host.setStatus(tr(said, StatusBar.formatSize(freed)));
                runChecks();
            });
        });
    }

    private static DoctorService.CheckSpec probe(DoctorCheck placeholder, UnaryOperator<DoctorCheck> probe) {
        return new DoctorService.CheckSpec(placeholder, () -> probe.apply(placeholder));
    }

    private static DoctorService.CheckSpec terminal(DoctorCheck row) {
        return new DoctorService.CheckSpec(row, null);
    }

    void shutdown() {
        service.shutdown();
    }
}
