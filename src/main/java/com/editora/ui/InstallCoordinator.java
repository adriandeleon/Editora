package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;

import com.editora.base.Os;
import com.editora.config.Settings;
import com.editora.dap.DapManager;
import com.editora.dap.DebugAdapterLocator;
import com.editora.install.InstallCatalog;
import com.editora.install.InstallCatalog.Lang;
import com.editora.install.InstallCatalog.Prereq;
import com.editora.install.InstallCatalog.Step;
import com.editora.install.InstallService;
import com.editora.install.MavenServerInstall;
import com.editora.install.PinnedVersions;
import com.editora.install.ServerDefaults;
import com.editora.install.TypeScriptServerInstall;
import com.editora.install.VersionFloor;
import com.editora.install.WebServerInstall;
import com.editora.install.XmlServerInstall;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspServerRegistry;
import com.editora.lsp.TypeScriptServer;
import com.editora.perf.OffFx;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Owns the in-app, cross-platform install of language support — the LSP server + DAP adapter for Java,
 * Python, and Node/JS, plus the Mermaid render CLI — extracted from {@code MainController} as a feature
 * coordinator (the {@link MermaidCoordinator} pattern). It runs {@link InstallCatalog} recipes through
 * {@link InstallService} off the FX thread, checks prerequisites (Node/Python/tar) first, then re-detects so
 * the now-installed tools light up (LSP servers, debug adapters, the {@code .mmd} preview) without a restart.
 *
 * <p>It reaches the window through the shared {@link CoordinatorHost} plus a small {@link Ops} extension for
 * the install dir + the cross-feature availability reads + the post-install re-detection.
 */
final class InstallCoordinator {

    /** Window reach beyond {@link CoordinatorHost}: install dir, availability reads, re-detect. */
    interface Ops {
        /** The active config dir — the install destination root (its {@code plugins/…} subtree). */
        Path configDir();

        /** Whether the given LSP {@code serverId} (java/python/typescript) is currently detected. */
        boolean lspAvailable(String serverId);

        /** Whether a debug adapter for {@code language} (java/python/javascript) is currently detected. */
        boolean dapAvailable(String language);

        /** The java-debug path the debugger was configured with (what "is java-debug there" asks about). */
        default String javaDebugPluginPath() {
            return "";
        }

        /** Whether the Mermaid {@code mmdc} CLI is currently detected. */
        boolean mmdcAvailable();

        /** Whether the {@code typst} render CLI is currently detected (cached). */
        boolean typstCliAvailable();

        /** Invalidates the cached tool detection and re-applies LSP/Debug/Mermaid support (+ persists). */
        void reapplyToolSupport();

        /** Whether the command bash-language-server would run for {@code toolId} (shellcheck/shfmt) is there. */
        default boolean toolAvailable(String toolId) {
            return false;
        }

        /**
         * Stops a running server whose install is about to be replaced (an update); the {@link
         * #reapplyToolSupport} that follows the install starts it again on whichever copy is then in place.
         */
        default void stopServer(String serverId) {}
    }

    private final CoordinatorHost host;
    private final Ops ops;
    private final InstallService service;
    /** Languages with an install currently running (so a second trigger no-ops). */
    private final Set<Lang> installing = EnumSet.noneOf(Lang.class);
    /** LSP-only server ids (json/bash/go/…) with an install currently running. */
    private final Set<String> installingServers = new HashSet<>();

    InstallCoordinator(CoordinatorHost host, Ops ops) {
        this(host, ops, new InstallService());
    }

    /** As above with the service supplied — the seam that lets a test answer the downloads itself. */
    InstallCoordinator(CoordinatorHost host, Ops ops, InstallService service) {
        this.host = host;
        this.ops = ops;
        this.service = service;
        // The Build Tools JDK satisfies the Java prerequisite and runs the JVM servers' post-install smoke (C4).
        service.setJdkHomeSupplier(
                () -> host.settings() == null ? "" : host.settings().getMavenJdkHome());
        // The Debugging Node.js: npm is found beside it and runs with it.
        service.setNodeSettingSupplier(
                () -> host.settings() == null ? "" : host.settings().getNodePath());
        // How much of the download under way has arrived: "Installing Kotlin support…" sat unchanged for minutes (M18).
        service.setOnProgress((done, total) -> javafx.application.Platform.runLater(() -> {
            if (anyInstalling()) {
                host.setStatus(
                        total > 0
                                ? tr("status.install.progress", megabytes(done), megabytes(total))
                                : tr("status.install.progressUnknown", megabytes(done)));
            }
        }));
    }

    /** {@code bytes} as megabytes with one decimal ("12.3"). */
    static String megabytes(long bytes) {
        return String.format(java.util.Locale.ROOT, "%.1f", bytes / (1024.0 * 1024.0));
    }

    /** Whether an install runs now. */
    boolean anyInstalling() {
        return !installing.isEmpty() || !installingServers.isEmpty();
    }

    /**
     * {@code install.cancel}: stops the install under way (its download ends at once; no later step runs). A stalled
     * download held every later install behind "An install is already running" until Editora restarted (M18).
     */
    void cancelInstall() {
        if (!anyInstalling()) {
            host.setStatus(tr("status.install.nothingToCancel"));
            return;
        }
        service.cancel();
        host.setStatus(tr("status.install.cancelling"));
    }

    /** Whether every tool that makes up {@code lang}'s support is already installed/detected. */
    boolean isSupportInstalled(Lang lang) {
        List<Step> steps = InstallCatalog.steps(lang);
        StepDisk disk = stepLook(steps).read();
        return steps.stream().allMatch(s -> stepInstalled(s, disk));
    }

    /**
     * Installs whatever of {@code lang}'s support is missing. Detects prerequisites first; if a required
     * runtime (Node/Python/tar) is absent it reports that instead (we never install runtimes). On success it
     * persists the jdtls path (Java) and re-detects so the tools activate without a restart.
     */
    void installSupport(Lang lang) {
        installSupport(lang, ok -> {});
    }

    /**
     * As {@link #installSupport(Lang)} but reports the settled outcome to {@code onResult} on the FX thread
     * ({@code true} = nothing-to-do or installed OK; {@code false} = a prereq was missing, an install was
     * already running, or it failed). Used by the editor banner to clear its spinner + hide on success.
     */
    void installSupport(Lang lang, Consumer<Boolean> onResult) {
        installSupport(lang, null, onResult);
    }

    /**
     * As {@link #installSupport(Lang, java.util.function.Consumer)}; {@code updateStep} (Doctor's Update) is a step
     * to install again although it is there — an outdated pinned server, or one a newer release exists for — so it
     * ends up with the pinned or the latest version.
     */
    void installSupport(Lang lang, @Nullable String updateStep, Consumer<Boolean> onResult) {
        installSupport(lang, updateStep, null, onResult);
    }

    /**
     * A Settings "Install…" button: {@code typst} (the typst CLI), a language ({@code python}, {@code javascript},
     * {@code mermaid}, else Java), or {@code js-debug} — the Debugging card's JavaScript row, which installs the
     * debugger alone, not the TypeScript language server with it.
     */
    void installSettingsKey(String key) {
        switch (key) {
            case "typst" -> installTypstCli(); // the typst CLI (renderer), not an LSP server
            case "js-debug" -> installSupport(Lang.JAVASCRIPT, null, "js-debug", ok -> {});
            case "dlv",
                    InstallCatalog.CODELLDB_STEP,
                    InstallCatalog.NETCOREDBG_STEP,
                    InstallCatalog.RDBG_STEP,
                    InstallCatalog.PHP_DEBUG_STEP,
                    InstallCatalog.BASH_DEBUG_STEP,
                    InstallCatalog.LUA_DEBUG_STEP,
                    InstallCatalog.FIREFOX_DEBUG_STEP,
                    InstallCatalog.ELIXIR_LS_STEP -> installDebugger(key);
            case "python" -> installSupport(Lang.PYTHON);
            case "javascript" -> installSupport(Lang.JAVASCRIPT);
            case "mermaid" -> installSupport(Lang.MERMAID);
            default -> installSupport(Lang.JAVA);
        }
    }

    /**
     * Installs a debugger of Settings → Debugging: {@code dlv} (Delve, by {@code go install}, when Go is on the PATH)
     * or {@code codelldb} (CodeLLDB's pinned release, checked and unpacked into the config folder). A missing
     * prerequisite is said instead. Then every adapter is looked for again.
     */
    private void installDebugger(String key) {
        List<Step> steps = InstallCatalog.debuggerInstall(key).orElse(List.of());
        if (steps.isEmpty()) {
            return;
        }
        if (installingServers.contains(key)) {
            host.setStatus(tr("status.install.inProgress"));
            return;
        }
        service.detectPrereqs(present -> {
            Set<Prereq> needed = steps.stream()
                    .flatMap(s -> s.prereqs().stream())
                    .collect(Collectors.toCollection(() -> EnumSet.noneOf(Prereq.class)));
            needed.removeAll(present);
            if (!needed.isEmpty()) {
                String names = needed.stream().map(this::prereqName).collect(Collectors.joining(", "));
                host.setStatus(tr("status.install.needPrereq", names));
                alert(Alert.AlertType.WARNING, tr("status.install.needPrereq", names));
                return;
            }
            installingServers.add(key);
            String name = debuggerName(key);
            host.setStatus(tr("status.install.installing", name));
            service.install(
                    steps, ops.configDir(), id -> host.setStatus(tr("status.install.installingTool", id)), result -> {
                        installingServers.remove(key);
                        if (result.ok()) {
                            ops.reapplyToolSupport();
                            host.setStatus(tr("status.install.done", name));
                        } else {
                            host.setStatus(tr("status.install.failed", name));
                            alert(Alert.AlertType.ERROR, result.message());
                        }
                    });
        });
    }

    /** The name of the debugger Settings key {@code key} installs, as the status bar says it. */
    static String debuggerName(String key) {
        return switch (key) {
            case "dlv" -> "Delve";
            case InstallCatalog.NETCOREDBG_STEP -> "netcoredbg";
            case InstallCatalog.RDBG_STEP -> "rdbg";
            case InstallCatalog.PHP_DEBUG_STEP -> "PHP Debug (Xdebug)";
            case InstallCatalog.BASH_DEBUG_STEP -> "Bash Debug";
            case InstallCatalog.LUA_DEBUG_STEP -> "Lua Debug";
            case InstallCatalog.FIREFOX_DEBUG_STEP -> "Firefox Debug";
            case InstallCatalog.ELIXIR_LS_STEP -> "ElixirLS";
            default -> "CodeLLDB";
        };
    }

    /** As above; {@code onlyStep}, when given, is the one step of the language to install. */
    void installSupport(Lang lang, @Nullable String updateStep, @Nullable String onlyStep, Consumer<Boolean> onResult) {
        if (installing.contains(lang)) {
            host.setStatus(tr("status.install.inProgress"));
            onResult.accept(false);
            return;
        }
        List<Step> all = InstallCatalog.steps(lang).stream()
                .filter(s -> onlyStep == null || s.id().equals(onlyStep))
                .toList();
        // What is installed is read off the FX thread (receipts, launchers, TypeScript's version: PERF-01, Pauta
        // 6.2.0); the language counts as installing meanwhile, so a second press says so and starts nothing.
        installing.add(lang);
        StepLook look = stepLook(all);
        OffFx.then("install-look", look::read, read -> {
            installing.remove(lang);
            StepDisk disk = read.or(StepDisk.NONE);
            List<Step> missing = all.stream()
                    .filter(s -> !stepInstalled(s, disk) || s.id().equals(updateStep))
                    .toList();
            if (missing.isEmpty()) {
                host.setStatus(tr("status.install.already", langName(lang)));
                onResult.accept(true);
                return;
            }
            installMissing(lang, missing, onResult);
        });
    }

    private void installMissing(Lang lang, List<Step> missing, Consumer<Boolean> onResult) {
        if (installing.contains(lang)) {
            host.setStatus(tr("status.install.inProgress"));
            onResult.accept(false);
            return;
        }
        service.detectPrereqs(present -> {
            InstallCatalog.Plan plan = InstallCatalog.plan(missing, present);
            if (plan.runnable().isEmpty()) {
                String names = plan.need().stream().map(this::prereqName).collect(Collectors.joining(", "));
                host.setStatus(tr("status.install.needPrereq", names));
                alert(Alert.AlertType.WARNING, tr("status.install.needPrereq", names));
                onResult.accept(false);
                return;
            }
            installing.add(lang);
            List<String> replaced = runningServersOf(plan.runnable(), Set.of());
            stopWhileReplaced(replaced);
            host.setStatus(tr("status.install.installing", langName(lang)));
            service.install(
                    plan.runnable(),
                    ops.configDir(),
                    id -> host.setStatus(tr("status.install.installingTool", id)),
                    result -> {
                        installing.remove(lang);
                        replaced.forEach(LspManager::releaseAfterInstall);
                        if (result.ok()) {
                            postInstall(lang);
                            host.setStatus(doneMessage(lang, plan));
                        } else if (!result.completed().isEmpty()) {
                            // Part of the bundle installed (Pyright, then debugpy failed): what did is put to use
                            // and said, not left looking missing behind a banner offering it all again (M19).
                            postInstall(lang);
                            host.setStatus(
                                    tr("status.install.partly", langName(lang), String.join(", ", result.completed())));
                            alert(Alert.AlertType.ERROR, result.message());
                        } else {
                            if (!replaced.isEmpty()) {
                                ops.reapplyToolSupport(); // a failed install leaves the old copy: run it again
                            }
                            host.setStatus(tr("status.install.failed", langName(lang)));
                            alert(Alert.AlertType.ERROR, result.message());
                        }
                        onResult.accept(result.ok());
                    });
        });
    }

    /**
     * What a finished language install says: done, or which tool still waits for a missing runtime — and, when
     * it brought a debugger while debugging is off, where to turn it on (installing one did not).
     */
    String doneMessage(Lang lang, InstallCatalog.Plan plan) {
        String done = plan.blocked().isEmpty()
                ? tr("status.install.done", langName(lang))
                : tr(
                        "status.install.partial",
                        langName(lang),
                        plan.blocked().stream().map(Step::id).collect(Collectors.joining(", ")),
                        plan.need().stream().map(this::prereqName).collect(Collectors.joining(", ")));
        boolean debugger = plan.runnable().stream()
                .anyMatch(s -> s.destSubpath() != null && s.destSubpath().startsWith("plugins/dap/"));
        return debugger && !host.settings().isDebugSupport() ? done + " " + tr("status.install.enableDebugging") : done;
    }

    /** Installs an LSP-only server ({@code json}/{@code bash}/{@code go}/…) by its registry server id. */
    void installServer(String serverId) {
        installServer(serverId, ok -> {});
    }

    /** As {@link #installServer(String)} but reports the settled outcome (banner spinner/hide). */
    void installServer(String serverId, Consumer<Boolean> onResult) {
        installServer(serverId, false, onResult);
    }

    /**
     * As {@link #installServer(String, java.util.function.Consumer)}; {@code update} (Doctor's Update) installs
     * the pinned version even though a server is found, and points the server's command at it.
     */
    void installServer(String serverId, boolean update, Consumer<Boolean> onResult) {
        List<Step> steps = InstallCatalog.serverInstall(serverId).orElse(List.of());
        if (steps.isEmpty()) {
            onResult.accept(false);
            return;
        }
        if (installingServers.contains(serverId)) {
            host.setStatus(tr("status.install.inProgress"));
            onResult.accept(false);
            return;
        }
        Path config = ops.configDir();
        String xmlCommand = host.settings() == null ? "" : host.settings().getXmlLspCommand();
        // Receipts, launchers and the XML server's bundle are looked at off the FX thread (PERF-01, Pauta 6.2.0);
        // the server counts as installing meanwhile, so a second press says so.
        installingServers.add(serverId);
        OffFx.then("install-look", () -> ServerDisk.read(serverId, steps, config, xmlCommand), read -> {
            installingServers.remove(serverId);
            ServerDisk disk = read.or(new ServerDisk(false, Set.of()));
            installServerLooked(serverId, steps, update, disk, onResult);
        });
    }

    /** What {@link #installServer} reads off the FX thread: whether the copy is outdated, what an install replaces. */
    record ServerDisk(boolean outdated, Set<String> replaced) {
        static ServerDisk read(String serverId, List<Step> steps, Path config, @Nullable String xmlCommand) {
            boolean outdated = PinnedVersions.forServer(serverId)
                            .map(pin -> copyOutdated(pin.stepId(), config))
                            .orElse(false)
                    // a global vscode-langservers-extracted has no TypeScript libraries for <script>: Install
                    // brings Editora's own copy, which the default command prefers
                    || WebServerInstall.serves(serverId) && WebServerInstall.ownLauncher(config, serverId) == null;
            return new ServerDisk(outdated, replacedBy(steps, xmlCommand, config));
        }
    }

    /** The servers {@code steps} replace, by {@link #serversReplacedBy}: file lookups, off the FX thread. */
    static Set<String> replacedBy(List<Step> steps, @Nullable String xmlCommand, Path config) {
        Set<String> servers = new LinkedHashSet<>();
        for (Step s : steps) {
            servers.addAll(serversReplacedBy(s.id(), xmlCommand, config));
        }
        return servers;
    }

    private void installServerLooked(
            String serverId, List<Step> steps, boolean update, ServerDisk disk, Consumer<Boolean> onResult) {
        if (installingServers.contains(serverId)) {
            host.setStatus(tr("status.install.inProgress"));
            onResult.accept(false);
            return;
        }
        boolean outdated = disk.outdated();
        if (ops.lspAvailable(serverId) && !update && !outdated) {
            host.setStatus(tr("status.install.already", serverName(serverId)));
            onResult.accept(true);
            return;
        }
        int[] large = InstallCatalog.largeDownload(serverId);
        if (large != null
                && !confirm.test(tr("dialog.install.largeDownload", serverName(serverId), large[0], large[1]))) {
            onResult.accept(false); // said before anything is fetched: hundreds of MB is the user's call
            return;
        }
        service.detectPrereqs(present -> {
            Set<Prereq> needed = steps.stream()
                    .flatMap(s -> s.prereqs().stream())
                    .collect(Collectors.toCollection(() -> EnumSet.noneOf(Prereq.class)));
            needed.removeAll(present);
            if (!needed.isEmpty()) {
                String names = needed.stream().map(this::prereqName).collect(Collectors.joining(", "));
                host.setStatus(tr("status.install.needPrereq", names));
                alert(Alert.AlertType.WARNING, tr("status.install.needPrereq", names));
                onResult.accept(false);
                return;
            }
            VersionFloor node = steps.stream()
                    .map(s -> InstallCatalog.nodeFloor(s.id()))
                    .filter(Objects::nonNull)
                    .findFirst()
                    .orElse(null);
            if (node == null) {
                runServerInstall(serverId, steps, disk.replaced(), onResult);
                return;
            }
            // npm only warns about a Node.js older than the package's engines, and the server then fails at start
            // with nothing but "keeps crashing": refuse before anything is installed.
            service.detectNodeVersion(version -> {
                if (!node.metBy(version)) {
                    String said = tr("status.install.nodeTooOld", serverName(serverId), node.minimum(), version);
                    host.setStatus(said);
                    alert(Alert.AlertType.WARNING, said);
                    onResult.accept(false);
                    return;
                }
                runServerInstall(serverId, steps, disk.replaced(), onResult);
            });
        });
    }

    /**
     * Calls {@code onMissing} (on the FX thread) with the names of the prerequisites {@code serverId}'s install lacks
     * on this machine ("Node.js (npm)"), if any; nothing when they are all there. The banner says so before Install
     * is clicked.
     */
    void whenPrereqsMissing(String serverId, Consumer<String> onMissing) {
        List<Step> steps = InstallCatalog.serverInstall(serverId).orElse(List.of());
        if (steps.isEmpty()) {
            return;
        }
        service.detectPrereqs(present -> {
            String names = steps.stream()
                    .flatMap(s -> s.prereqs().stream())
                    .filter(p -> !present.contains(p))
                    .distinct()
                    .map(this::prereqName)
                    .collect(Collectors.joining(", "));
            if (!names.isEmpty()) {
                onMissing.accept(names);
            }
        });
    }

    /** The install {@link #installServer} starts once its prerequisites are there. */
    private void runServerInstall(
            String serverId, List<Step> steps, Set<String> replacedOnDisk, Consumer<Boolean> onResult) {
        installingServers.add(serverId);
        List<String> replaced = runningServersOf(steps, replacedOnDisk);
        stopWhileReplaced(replaced);
        host.setStatus(tr("status.install.installing", serverName(serverId)));
        service.install(
                steps, ops.configDir(), id -> host.setStatus(tr("status.install.installingTool", id)), result -> {
                    installingServers.remove(serverId);
                    replaced.forEach(LspManager::releaseAfterInstall);
                    if (result.ok()) {
                        if (result.installedCommand() != null) {
                            applyServerCommand(host.settings(), serverId, result.installedCommand());
                        }
                        ops.reapplyToolSupport();
                        String fellBack = result.message();
                        host.setStatus(
                                fellBack == null || fellBack.isBlank()
                                        ? tr("status.install.done", serverName(serverId))
                                        : tr("status.install.javaFallback", serverName(serverId), fellBack));
                        if ("bash".equals(serverId)) {
                            // the server alone lints and formats nothing: ShellCheck and shfmt come with it (C8);
                            // which of them are here is looked at off the FX thread (PERF-01, Pauta 6.2.0)
                            Settings settings = host.settings();
                            Path config = ops.configDir();
                            OffFx.then("install-look", () -> LspCoordinator.userBashIde(settings, config), bash -> {
                                List<String> tools = toolsAfterServer(serverId, bash.value());
                                if (tools.isEmpty()) {
                                    onResult.accept(true);
                                } else {
                                    installTools(tools, false, toolsOk -> onResult.accept(true));
                                }
                            });
                            return;
                        }
                    } else {
                        if (!replaced.isEmpty()) {
                            ops.reapplyToolSupport(); // a failed install leaves the old copy: run it again
                        }
                        host.setStatus(tr("status.install.failed", serverName(serverId)));
                        alert(Alert.AlertType.ERROR, result.message());
                    }
                    onResult.accept(result.ok());
                });
    }

    /**
     * The pinned tools an installed {@code serverId} needs and this machine lacks: ShellCheck and shfmt for the Bash
     * server, which without them shows no problems and formats nothing. A tool whose command is
     * blank is switched off and not wanted.
     */
    List<String> toolsAfterServer(String serverId) {
        return toolsAfterServer(
                serverId,
                "bash".equals(serverId) ? LspCoordinator.userBashIde(host.settings(), ops.configDir()) : null);
    }

    /** As above with the Bash server's configuration read already ({@code null} when it could not be). */
    List<String> toolsAfterServer(String serverId, com.editora.lsp.@Nullable BashIdeConfig bash) {
        if (!"bash".equals(serverId) || bash == null) {
            return List.of();
        }
        return InstallCatalog.PINNED_TOOL_IDS.stream()
                .filter(id -> !("shfmt".equals(id) ? bash.effectiveShfmt() : bash.effectiveShellcheck()).isBlank())
                .filter(id -> !ops.toolAvailable(id))
                .toList();
    }

    /**
     * Installs the {@code typst} render CLI — a per-OS binary archive from typst's GitHub releases — and
     * points {@code Settings.typstPath} at the extracted binary, then re-detects. This is the Typst
     * <em>preview</em> tool (distinct from the tinymist LSP server, which has its own installer).
     */
    void installTypstCli() {
        installTypstCli(ok -> {});
    }

    void installTypstCli(Consumer<Boolean> onResult) {
        final String key = "typst-cli";
        List<Step> steps = InstallCatalog.typstCliSteps();
        if (steps.isEmpty()) {
            onResult.accept(false);
            return;
        }
        if (installingServers.contains(key)) {
            host.setStatus(tr("status.install.inProgress"));
            onResult.accept(false);
            return;
        }
        if (ops.typstCliAvailable()) {
            host.setStatus(tr("status.install.already", tr("install.lang.typst")));
            onResult.accept(true);
            return;
        }
        service.detectPrereqs(present -> {
            Set<Prereq> needed = steps.stream()
                    .flatMap(s -> s.prereqs().stream())
                    .collect(Collectors.toCollection(() -> EnumSet.noneOf(Prereq.class)));
            needed.removeAll(present);
            if (!needed.isEmpty()) {
                String names = needed.stream().map(this::prereqName).collect(Collectors.joining(", "));
                host.setStatus(tr("status.install.needPrereq", names));
                alert(Alert.AlertType.WARNING, tr("status.install.needPrereq", names));
                onResult.accept(false);
                return;
            }
            installingServers.add(key);
            host.setStatus(tr("status.install.installing", tr("install.lang.typst")));
            service.install(
                    steps, ops.configDir(), id -> host.setStatus(tr("status.install.installingTool", id)), result -> {
                        installingServers.remove(key);
                        if (result.ok()) {
                            if (result.installedCommand() != null) {
                                host.settings().setTypstPath(result.installedCommand());
                            }
                            ops.reapplyToolSupport(); // re-applies Typst support (+ persists) → preview lights up
                            host.setStatus(tr("status.install.done", tr("install.lang.typst")));
                        } else {
                            host.setStatus(tr("status.install.failed", tr("install.lang.typst")));
                            alert(Alert.AlertType.ERROR, result.message());
                        }
                        onResult.accept(result.ok());
                    });
        });
    }

    /**
     * Installs ShellCheck and shfmt — whichever of the two is missing — from their pinned, hash-checked
     * releases into the config dir's {@code plugins/tools}. bash-language-server is then pointed at them (a
     * blank path setting means "Editora's copy if installed") by the re-applied LSP support.
     */
    void installShellTools() {
        installTools(InstallCatalog.PINNED_TOOL_IDS, ok -> {});
    }

    /** Installs the pinned tools {@code toolIds} that are missing and reports the settled outcome. */
    void installTools(List<String> toolIds, Consumer<Boolean> onResult) {
        installTools(toolIds, false, onResult);
    }

    /**
     * As {@link #installTools(List, java.util.function.Consumer)}; {@code update} (Doctor's Update) installs the
     * pinned version of each even where one is found.
     */
    void installTools(List<String> toolIds, boolean update, Consumer<Boolean> onResult) {
        final String key = "tools:" + String.join(",", toolIds);
        if (installingServers.contains(key)) {
            host.setStatus(tr("status.install.inProgress"));
            onResult.accept(false);
            return;
        }
        // Each tool's receipt is read off the FX thread (PERF-01, Pauta 6.2.0); busy meanwhile.
        installingServers.add(key);
        Path config = ops.configDir();
        OffFx.then(
                "install-look",
                () -> {
                    Set<String> outdated = new HashSet<>();
                    for (String id : toolIds) {
                        if (copyOutdated(id, config)) {
                            outdated.add(id);
                        }
                    }
                    return outdated;
                },
                read -> {
                    installingServers.remove(key);
                    Set<String> outdated = read.or(Set.of());
                    installToolsLooked(toolIds, update, outdated, onResult);
                });
    }

    private void installToolsLooked(
            List<String> toolIds, boolean update, Set<String> outdated, Consumer<Boolean> onResult) {
        final String key = "tools:" + String.join(",", toolIds);
        List<String> missing = toolIds.stream()
                .filter(id -> InstallCatalog.pinnedTool(id).isPresent())
                .filter(id -> update || !ops.toolAvailable(id) || outdated.contains(id))
                .toList();
        String names = String.join(
                ", ", toolIds.stream().map(InstallCoordinator::toolName).toList());
        if (missing.isEmpty()) {
            host.setStatus(tr("status.install.already", names));
            onResult.accept(true);
            return;
        }
        if (installingServers.contains(key)) {
            host.setStatus(tr("status.install.inProgress"));
            onResult.accept(false);
            return;
        }
        List<Step> steps = missing.stream()
                .flatMap(id -> InstallCatalog.toolInstall(id).orElse(List.of()).stream())
                .toList();
        String missingNames = String.join(
                ", ", missing.stream().map(InstallCoordinator::toolName).toList());
        service.detectPrereqs(present -> {
            Set<Prereq> needed = steps.stream()
                    .flatMap(s -> s.prereqs().stream())
                    .collect(Collectors.toCollection(() -> EnumSet.noneOf(Prereq.class)));
            needed.removeAll(present);
            if (!needed.isEmpty()) {
                String prereqs = needed.stream().map(this::prereqName).collect(Collectors.joining(", "));
                host.setStatus(tr("status.install.needPrereq", prereqs));
                alert(Alert.AlertType.WARNING, tr("status.install.needPrereq", prereqs));
                onResult.accept(false);
                return;
            }
            installingServers.add(key);
            host.setStatus(tr("status.install.installing", missingNames));
            service.install(
                    steps, ops.configDir(), id -> host.setStatus(tr("status.install.installingTool", id)), result -> {
                        installingServers.remove(key);
                        if (result.ok()) {
                            ops.reapplyToolSupport(); // the Bash server is pointed at the installed copies
                            host.setStatus(tr("status.install.done", missingNames));
                        } else {
                            host.setStatus(tr("status.install.failed", missingNames));
                            alert(Alert.AlertType.ERROR, result.message());
                        }
                        onResult.accept(result.ok());
                    });
        });
    }

    /** A pinned tool's display name. */
    static String toolName(String toolId) {
        return "shellcheck".equals(toolId) ? "ShellCheck" : toolId;
    }

    /** Friendly display name for an LSP server id (e.g. {@code json} → "JSON"). */
    String serverName(String serverId) {
        return tr("install.lang." + serverId);
    }

    /** Persists the extracted-binary command into the right per-server Settings field (binary-archive servers).
     *  Static + package-visible so {@code InstallCoordinatorTest} guards that every archive-installable server
     *  has a persist case (a missing one leaves the command on PATH-only, so detection never finds the just-
     *  installed binary and the install banner never clears — the tinymist/typst bug). */
    static void applyServerCommand(Settings s, String serverId, String command) {
        switch (serverId) {
            case "clangd" -> s.setClangdLspCommand(command);
            case "kotlin" -> s.setKotlinLspCommand(command);
            case "groovy" -> s.setGroovyLspCommand(command); // java -jar over the downloaded gls jar
            case "spring-boot" -> s.setSpringBootLspCommand(command); // java … -jar over Spring Tools' jar
            case "scala" -> s.setScalaLspCommand(command); // java -cp over the jars coursier resolved for Metals
            // clojure-lsp: a pinned native binary; the installer returns its bare path
            case "clojure" -> s.setClojureLspCommand(InstallCatalog.quoteCommandPath(command));
            case "lua" -> s.setLuaLspCommand(command);
            // lemminx: Editora's own copy needs no setting (a blank command finds it); nor does the Java
            // lemminx it falls back to where the native build cannot run (a blank one keeps it): stored,
            // its jar list would outlive a bundle update
            case "xml" ->
                s.setXmlLspCommand(
                        XmlServerInstall.isNativeInstall(command) || XmlServerInstall.isOwnJavaLemminx(command, null)
                                ? ""
                                : command);
            case "terraform" -> s.setTerraformLspCommand(command);
            case "typst" -> s.setTypstLspCommand(command); // tinymist: a binary archive, path must be persisted
            // the pom server: Editora's own bundle needs no setting either (a blank command finds it)
            case "maven-pom" -> s.setMavenPomLspCommand(MavenServerInstall.isOwnInstall(command) ? "" : command);
            default -> {
                /* npm/toolchain servers resolve on PATH; no command to persist */
            }
        }
    }

    /** After a successful install: point jdtls at its bundled launcher (Java), then re-detect everything. */
    private void postInstall(Lang lang) {
        if (lang == Lang.JAVA) {
            Path bin = ops.configDir().resolve("plugins/lsp/java/bin");
            Path launcher = isWindows() ? bin.resolve("jdtls.bat") : bin.resolve("jdtls");
            // looked at off the FX thread (PERF-01, Pauta 6.2.0)
            OffFx.then("install-look", () -> Files.exists(launcher), there -> {
                if (there.or(false)) {
                    host.settings().setJavaLspCommand(InstallCatalog.quoteCommandPath(launcher.toString()));
                }
                ops.reapplyToolSupport();
            });
            return;
        }
        ops.reapplyToolSupport();
    }

    /**
     * What {@link #stepInstalled} reads from the disk, read off the FX thread (PERF-01, Pauta 6.2.0): which pinned
     * copies are older than this Editora's, whether debugpy is where the installer puts it, whether Editora's own
     * TypeScript server is there, and whether the TypeScript the configured server runs is suitable.
     */
    record StepDisk(Set<String> outdated, boolean debugpy, boolean ownTypeScript, boolean typeScriptSuitable) {
        static final StepDisk NONE = new StepDisk(Set.of(), false, false, false);
    }

    /** The inputs of a {@link StepDisk} read, taken on the FX thread. */
    record StepLook(List<Step> steps, Path config, String typeScriptCommand, String javaDebugPath) {
        StepDisk read() {
            // what "is java-debug there" asks on the FX thread next, looked at here (PERF-01, Pauta 6.2.0): every
            // path kept, and the one configured now
            DebugAdapterLocator.relocateKept();
            DapManager.prepareLocate(javaDebugPath);
            Set<String> outdated = new HashSet<>();
            boolean debugpy = false;
            boolean ownTs = false;
            boolean suitable = false;
            for (Step step : steps) {
                switch (step.id()) {
                    case "jdtls", "js-debug" -> {
                        if (copyOutdated(step.id(), config)) {
                            outdated.add(step.id());
                        }
                    }
                    case "debugpy" ->
                        debugpy = DebugAdapterLocator.locateDebugpy(
                                        "", Path.of(System.getProperty("user.home", "")), config)
                                .isPresent();
                    case "typescript-language-server" -> {
                        ownTs = TypeScriptServerInstall.ownLauncher(config) != null;
                        suitable = !ownTs && typeScriptSuitable(typeScriptCommand, config);
                    }
                    default -> {
                        /* answered by the detectors */
                    }
                }
            }
            return new StepDisk(Set.copyOf(outdated), debugpy, ownTs, suitable);
        }
    }

    private StepLook stepLook(List<Step> steps) {
        String command = host.settings() == null ? "" : host.settings().getTypescriptLspCommand();
        return new StepLook(steps, ops.configDir(), command == null ? "" : command, ops.javaDebugPluginPath());
    }

    /** Maps a catalog step to its current detected-availability via the existing per-feature detectors. */
    private boolean stepInstalled(Step step, StepDisk disk) {
        return switch (step.id()) {
            // Editora's own jdtls older than the pinned one counts as missing, so Install replaces it (D8).
            case "jdtls" -> ops.lspAvailable("java") && !disk.outdated().contains(step.id());
            case "java-debug" -> ops.dapAvailable("java");
            case "pyright" -> ops.lspAvailable("python");
            // Found where the installer puts it, whether or not debugging is switched on (detection only runs
            // then, so an installed debugpy was downloaded again by every install while it was off).
            case "debugpy" -> ops.dapAvailable("python") || disk.debugpy();
            // Editora's own copy, or a server whose TypeScript is one it may stay on: a global server beside
            // TypeScript 6 or 7 still wants Editora's TypeScript 5.9
            case "typescript-language-server" ->
                disk.ownTypeScript() || ops.lspAvailable("typescript") && disk.typeScriptSuitable();
            case "js-debug" ->
                ops.dapAvailable("javascript") && !disk.outdated().contains(step.id());
            case "mmdc" -> ops.mmdcAvailable();
            default -> false;
        };
    }

    /** Whether the TypeScript the configured server would run is suitable ({@link com.editora.lsp.TypeScriptServer.Sdk#suitable}). */
    static boolean typeScriptSuitable(String command, Path config) {
        List<String> argv = LspServerRegistry.tokenize(TypeScriptServerInstall.effectiveCommand(command, config));
        if (argv.isEmpty()) {
            argv = LspServerRegistry.tokenize(ServerDefaults.DEFAULT_TYPESCRIPT_COMMAND);
        }
        return TypeScriptServer.sdk(
                        LspManager.typeScriptServerExecutable(argv), TypeScriptServerInstall.ownTsserver(config))
                .suitable();
    }

    /**
     * Stops {@code serverIds} while their install folder is swapped: here, and in every other window, which kept
     * running the old copy's deleted jars, or restarted it from the folder mid-swap. No window
     * starts them again until the install is done.
     */
    private void stopWhileReplaced(List<String> serverIds) {
        for (String id : serverIds) {
            LspManager.holdForInstall(id); // every window's sessions stop, and none starts
            ops.stopServer(id); // this window's diagnostics cleared too
        }
    }

    /**
     * The servers that {@code steps} reinstall while they run (an update, or an outdated copy Install replaces) —
     * those of a step whose server is detected ({@link InstallCatalog#serversOfStep}):
     * they are stopped first, so none runs on files being swapped out; the support re-applied afterwards starts
     * them again.
     */
    private List<String> runningServersOf(List<Step> steps, Set<String> replacedOnDisk) {
        LinkedHashSet<String> servers = new LinkedHashSet<>(replacedOnDisk);
        for (Step s : steps) {
            // the servers a step installs need no file lookup; only XML's tie to the pom bundle does, read off FX
            servers.addAll(InstallCatalog.serversOfStep(s.id()));
        }
        return servers.stream().filter(ops::lspAvailable).distinct().toList();
    }

    /**
     * The servers that run out of what install step {@code stepId} replaces: those it installs ({@link
     * InstallCatalog#serversOfStep}), and XML as well for the pom server's bundle when XML runs its Java lemminx
     * (the fallback where the native build cannot run, configured as {@code xmlCommand}), which kept running the old
     * bundle's deleted jars, or started from a half-swapped folder. File lookups only.
     */
    static List<String> serversReplacedBy(String stepId, @Nullable String xmlCommand, @Nullable Path configDir) {
        List<String> servers = new ArrayList<>(InstallCatalog.serversOfStep(stepId));
        if (InstallCatalog.LEMMINX_MAVEN_STEP.equals(stepId)
                && !servers.contains("xml")
                && XmlServerInstall.runsOnMavenBundle(xmlCommand, configDir)) {
            servers.add("xml");
        }
        return List.copyOf(servers);
    }

    /**
     * Whether Editora's own copy of a pinned step is older than the version this Editora installs — its receipt
     * says so, or its files do — so Install replaces it rather than saying it is already there (D8). Reads files
     * only. A copy whose version cannot be told is left alone here; Doctor offers Update for it.
     */
    static boolean copyOutdated(String stepId, Path config) {
        return PinnedVersions.forStep(stepId)
                .map(pin -> PinnedVersions.installedFreshness(pin, config) == PinnedVersions.Freshness.OUTDATED)
                .orElse(false);
    }

    private String langName(Lang lang) {
        return tr("install.lang." + lang.name().toLowerCase(Locale.ROOT));
    }

    private String prereqName(Prereq p) {
        return tr("install.prereq." + p.name().toLowerCase(Locale.ROOT));
    }

    private void alert(Alert.AlertType type, @Nullable String message) {
        alert.accept(type, message);
    }

    /** Shows a prerequisite warning or an install error. Replaceable so a test sees it without a modal dialog. */
    private BiConsumer<Alert.AlertType, String> alert = this::alertDialog;

    /** Test seam for {@link #alert}. */
    void setAlertForTest(BiConsumer<Alert.AlertType, String> alert) {
        this.alert = Objects.requireNonNull(alert, "alert");
    }

    /** Asks before a large download starts; replaceable so a test answers without a modal dialog. */
    private Predicate<String> confirm = this::confirmDialog;

    /** Test seam for {@link #confirm}. */
    void setConfirmForTest(Predicate<String> confirm) {
        this.confirm = Objects.requireNonNull(confirm, "confirm");
    }

    private boolean confirmDialog(String message) {
        Alert a = Dialogs.styled(new Alert(Alert.AlertType.CONFIRMATION, message, ButtonType.OK, ButtonType.CANCEL));
        a.initOwner(host.window());
        a.setTitle(tr("dialog.install.title"));
        a.setHeaderText(null);
        return Dialogs.showAndWait(a).filter(r -> r == ButtonType.OK).isPresent();
    }

    private void alertDialog(Alert.AlertType type, String message) {
        Alert a = Dialogs.styled(new Alert(type));
        a.initOwner(host.window());
        a.setTitle(tr("dialog.install.title"));
        a.setHeaderText(null);
        a.setContentText(message);
        Dialogs.showAndWait(a);
    }

    private static boolean isWindows() {
        return Os.isWindows();
    }

    void shutdown() {
        service.shutdown();
    }
}
