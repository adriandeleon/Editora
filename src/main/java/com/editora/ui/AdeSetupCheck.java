package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

import com.editora.agent.AcpAgentRegistry;
import com.editora.config.Settings;
import com.editora.doctor.DoctorCheck;
import com.editora.doctor.DoctorNeeds;
import com.editora.doctor.DoctorProbes;
import com.editora.doctor.DoctorRules;
import com.editora.doctor.DoctorService;
import com.editora.doctor.DoctorStatus;
import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.git.GitService;
import com.editora.github.Forge;
import com.editora.github.GitHubRemote;
import com.editora.github.GitHubService;
import com.editora.install.NpmServerBins;
import com.editora.install.VersionFloor;
import com.editora.lsp.LspServerRegistry;
import com.editora.perf.OffFx;
import com.editora.process.ConfiguredCommand;
import com.editora.process.ProcessRunner;
import com.editora.run.RunService;
import com.editora.toolchain.JdkToolchain;
import com.editora.web.Browsers;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The setup check before an ADE session starts (T7 of docs/ade-ide-tools.md; docs/ade-sessions.md, "New session"): the
 * Doctor rows a session in the chosen folder needs, run as Doctor runs them ({@link DoctorService}, {@link
 * DoctorProbes}, {@link DoctorNeeds}). The agent's program found, and its version; {@code gh} (or {@code glab}, for a
 * GitLab remote) signed in with a token that works, because the PR pane, Open PR and Auto-fix ask it; a Chromium for
 * Preview in a web project; the language servers the folder's build files call for, and a JDK for a Java build.
 *
 * <p>A failure is one {@link Line} under the folder, with its fix and Open Doctor; it never stops a start (decision D8).
 * All well, or still checking: no line. The probes run when the New session dialog opens or its folder (or agent)
 * changes, and when the start screen shows a folder, off the FX thread; each folder's answer is kept for the app's
 * life, until Doctor runs again ({@link DoctorService#refreshes}). One check runs at a time, so a second screen asking
 * for another folder waits for the first rather than dropping it. FX thread, but for the probes.
 */
final class AdeSetupCheck {

    /** The agent's row. */
    static final String AGENT = "agent";
    /** The GitHub CLI's row, for a GitHub remote. */
    static final String GITHUB = "github";
    /** The GitLab CLI's row, for a GitLab remote. */
    static final String GITLAB = "gitlab";
    /** The browser Preview starts, in a web project. */
    static final String BROWSER = "browser";
    /** A language server's row: this, then its id ({@code lsp.java}). */
    static final String LSP = "lsp.";
    /** The JDK a Java build runs on (Doctor's {@code run.java}). */
    static final String JDK = "run.java";

    /** As Doctor's gh probe: an npx-free CLI that does not answer in this long is "could not check". */
    private static final Duration FORGE_TIMEOUT = Duration.ofSeconds(20);

    /** How long reading the folder's remotes may take. */
    private static final Duration GIT_TIMEOUT = Duration.ofSeconds(5);

    /** Root files that make a folder a web project, beside what {@link DoctorNeeds} reads as TypeScript or Astro. */
    private static final Set<String> WEB_FILES = Set.of("index.html", "angular.json", "deno.json", "deno.jsonc");

    /** Launchers whose {@code --version} is their own, not the agent's: no version asked of them. */
    private static final Set<String> LAUNCHERS = Set.of(
            "npx", "bunx", "pnpx", "pnpm", "yarn", "uvx", "pipx", "node", "bun", "deno", "python", "python3", "py",
            "uv", "cmd", "sh", "bash");

    /** Warnings that are no failure: the tool could not say (it answered, but not whether it is signed in). */
    private static final Set<String> QUIET_TIPS = Set.of("doctor.tip.claudeCliUnverified");

    private AdeSetupCheck() {}

    // --- which rows a folder needs (pure) ---------------------------------------------------------------------------

    /**
     * The settings that decide which rows are asked: AI and the AI Agent on ({@code ai}) with an agent that runs as a
     * program ({@code programAgent}), GitHub and GitLab support, language servers on, and the servers switched off.
     */
    record Switches(
            boolean ai, boolean programAgent, boolean github, boolean gitlab, boolean lsp, Set<String> serversOff) {

        Switches {
            serversOff = Set.copyOf(serversOff);
        }

        /** As {@code s} has them, for {@code agent}. */
        static Switches of(Settings s, AcpAgentRegistry.AgentDef agent) {
            Set<String> off = new java.util.HashSet<>();
            for (String id : LspServerCommands.serverIds()) {
                if (!LspServerCommands.globalEnabled(s, id)) {
                    off.add(id);
                }
            }
            return new Switches(
                    AdeFirstRun.on(s),
                    !agent.inProcess(),
                    s.isGitSupport() && s.isGithubSupport(),
                    s.isGitSupport() && s.isGitlabSupport(),
                    s.isLspSupport(),
                    off);
        }
    }

    /**
     * The rows a session in a folder needs, in the order the line picks its failure from: the agent (with AI on and an
     * agent that is a program), the forge's CLI for a remote on GitHub or GitLab (with its support on), a browser for
     * a web project, the language servers the root's build files call for (LSP on, the server not switched off), and a
     * JDK for a Java build. {@code rootFiles} are the names in the folder's root, {@code remoteUrls} its remotes' URLs
     * (none for a folder outside Git or no folder). Pure.
     */
    static List<String> rows(Switches on, Collection<String> rootFiles, Collection<String> remoteUrls) {
        List<String> rows = new ArrayList<>();
        if (on.ai() && on.programAgent()) {
            rows.add(AGENT);
        }
        if (on.github() && GitHubRemote.anyOn(Forge.GITHUB, remoteUrls, List.of())) {
            rows.add(GITHUB);
        } else if (on.gitlab() && GitHubRemote.anyOn(Forge.GITLAB, remoteUrls, List.of())) {
            rows.add(GITLAB);
        }
        Set<String> servers = DoctorNeeds.serversForRootFiles(rootFiles);
        boolean web = servers.contains("typescript")
                || servers.contains("astro")
                || rootFiles.stream().anyMatch(f -> f != null && WEB_FILES.contains(f.toLowerCase(Locale.ROOT)));
        if (web) {
            rows.add(BROWSER);
        }
        if (on.lsp()) {
            for (String id : servers) {
                if (!on.serversOff().contains(id)) {
                    rows.add(LSP + id);
                }
            }
        }
        if (servers.contains(LspServerRegistry.JAVA_SERVER_ID)) {
            rows.add(JDK);
        }
        return rows;
    }

    // --- which answer the line says (pure) --------------------------------------------------------------------------

    /** Whether {@code c} is a failure the line says: a missing tool, or a warning that is not "could not say". Pure. */
    static boolean failed(DoctorCheck c) {
        return c.status() == DoctorStatus.MISSING
                || (c.status() == DoctorStatus.WARN && !QUIET_TIPS.contains(c.tipKey()));
    }

    /** The failures among {@code checks}, in their order. Pure. */
    static List<DoctorCheck> failures(List<DoctorCheck> checks) {
        return checks.stream().filter(AdeSetupCheck::failed).toList();
    }

    /**
     * What the line says for {@code failures} (the first named, with its fix; Doctor named for the others), or
     * {@code ""} when there are none.
     */
    static String text(List<DoctorCheck> failures) {
        if (failures.isEmpty()) {
            return "";
        }
        DoctorCheck c = failures.getFirst();
        String line = tr("ade.setup.line", c.label(), fix(c));
        return failures.size() > 1 ? line + " " + tr("ade.setup.more") : line;
    }

    /**
     * The fix Doctor's tip gives for {@code c}; for a forge CLI whose {@code auth status} failed without saying why,
     * that its token may have expired (Doctor says "could not be reached", which a session's PR pane cannot get past).
     */
    static String fix(DoctorCheck c) {
        return switch (c.tipKey()) {
            case "doctor.tip.ghUnverified" -> tr("ade.setup.tip.authFailed", "gh");
            case "doctor.tip.glabUnverified" -> tr("ade.setup.tip.authFailed", "glab");
            case "" -> "";
            default -> tr(c.tipKey(), c.tipArgs().toArray());
        };
    }

    // --- the probes ---------------------------------------------------------------------------------------------

    /**
     * What a check reads from the settings on the FX thread, so its probes read nothing there: the agent and its
     * command, the forge CLIs' commands, the browser setting, the language servers' commands as set, the Node.js and
     * the JDK setting, Git's command, and Editora's config folder (where its own server copies are).
     */
    record Inputs(
            Switches on,
            AcpAgentRegistry.AgentDef agent,
            List<String> agentCommand,
            List<String> gh,
            List<String> glab,
            String browser,
            Map<String, String> serverCommands,
            String node,
            String jdkHome,
            List<String> git,
            @Nullable Path configDir) {

        static Inputs of(Settings s, AcpAgentRegistry.AgentDef agent, @Nullable Path configDir) {
            Map<String, String> commands = new HashMap<>();
            for (String id : LspServerCommands.serverIds()) {
                commands.put(id, LspServerCommands.serverCommand(s, id));
            }
            return new Inputs(
                    Switches.of(s, agent),
                    agent,
                    AcpAgentRegistry.commandFor(agent.id(), AgentCoordinator.commandOverrides(s)),
                    GitHubService.commandTokens(s.getGhPath()),
                    ConfiguredCommand.tokens(s.getGlabPath(), "glab"),
                    s.getAdeBrowserProgram(),
                    commands,
                    s.getNodePath(),
                    s.getMavenJdkHome(),
                    GitService.commandTokens(s.getGitPath()),
                    configDir);
        }
    }

    /** What the folder's look found, off the FX thread: its root's file names and its remotes' URLs. */
    record Found(List<String> rootFiles, List<String> remoteUrls) {
        static final Found NOTHING = new Found(List.of(), List.of());
    }

    /** Looks at {@code folder}: its root's names and, in a Git repository, its remotes. Blocking. */
    static Found look(@Nullable Path folder, List<String> git) {
        if (folder == null) {
            return Found.NOTHING;
        }
        List<String> files = DoctorCoordinator.rootFileNames(folder);
        List<String> urls = new ArrayList<>();
        if (AdeWorktrees.inGitRepo(folder)) {
            List<String> argv = new ArrayList<>(git);
            argv.addAll(List.of("config", "--get-regexp", "^remote\\..*\\.url$"));
            try {
                ProcessRunner.Result r = ProcessRunner.run(folder, GIT_TIMEOUT, argv);
                if (r.ok()) {
                    for (String line : r.out().lines().toList()) {
                        int sp = line.indexOf(' ');
                        if (sp > 0) {
                            urls.add(line.substring(sp + 1).strip());
                        }
                    }
                }
            } catch (RuntimeException notRun) {
                // no Git to ask: no forge row
            }
        }
        return new Found(files, urls);
    }

    /** The Doctor spec for row {@code id}: its "checking" row and the probe that answers it, on Doctor's pool. */
    static DoctorService.CheckSpec spec(String id, Inputs in, @Nullable Path folder) {
        return switch (id) {
            case AGENT -> agentSpec(in);
            case GITHUB -> forgeSpec(Forge.GITHUB, "GitHub CLI", in.gh(), folder);
            case GITLAB -> forgeSpec(Forge.GITLAB, "GitLab CLI", in.glab(), folder);
            case BROWSER -> browserSpec(in.browser());
            case JDK -> jdkSpec(in.jdkHome());
            default -> serverSpec(id.substring(LSP.length()), in);
        };
    }

    private static DoctorService.CheckSpec agentSpec(Inputs in) {
        List<String> command = in.agentCommand();
        String exe = command.isEmpty() ? in.agent().id() : command.getFirst();
        DoctorCheck base = DoctorCheck.checking(AGENT, "ai", in.agent().displayName(), String.join(" ", command));
        return new DoctorService.CheckSpec(base, () -> {
            if (in.agent().claudeCli()) {
                DoctorCheck row = DoctorCoordinator.claudeCliRow(base, command);
                return row.status() == DoctorStatus.MISSING ? row : row.withDetail(withVersion(row.detail()));
            }
            String path = DoctorProbes.resolvedPath(command);
            if (path.isEmpty()) {
                return base.missing("doctor.tip.missing", exe);
            }
            return base.ok(LAUNCHERS.contains(programName(path)) ? path : withVersion(path));
        });
    }

    /** {@code path} with the program's version first, when it prints one ({@code --version}). Blocking. */
    private static String withVersion(String path) {
        if (path.isBlank()) {
            return path;
        }
        DoctorProbes.Presence p = DoctorProbes.version(List.of(path));
        return p.version().isBlank() ? path : p.version() + " — " + path;
    }

    /** A program's name without its folder or a Windows extension, lower-cased. Pure. */
    static String programName(String path) {
        String name = path.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        return dot > 0 && List.of(".exe", ".cmd", ".bat").contains(name.substring(dot)) ? name.substring(0, dot) : name;
    }

    private static DoctorService.CheckSpec forgeSpec(
            Forge forge, String label, List<String> command, @Nullable Path dir) {
        String exe = command.isEmpty() ? (forge == Forge.GITHUB ? "gh" : "glab") : command.getFirst();
        DoctorCheck base =
                DoctorCheck.checking(forge == Forge.GITHUB ? GITHUB : GITLAB, "vcs", label, String.join(" ", command));
        return new DoctorService.CheckSpec(base, () -> {
            GitHubService.Availability a = GitHubService.probe(forge, command, dir, FORGE_TIMEOUT);
            return forge == Forge.GITHUB
                    ? DoctorCoordinator.ghCheck(base, exe, a)
                    : DoctorCoordinator.glabCheck(base, exe, a);
        });
    }

    private static DoctorService.CheckSpec browserSpec(String setting) {
        DoctorCheck base = DoctorCheck.checking(BROWSER, "ade", tr("ade.setup.browser"), setting.strip());
        return new DoctorService.CheckSpec(base, () -> {
            String named = setting.strip();
            if (!named.isEmpty()) {
                boolean there;
                try {
                    there = Files.isExecutable(Path.of(named));
                } catch (RuntimeException bad) {
                    there = false;
                }
                return there ? base.ok(named) : base.missing("ade.setup.tip.browserSetting", named);
            }
            List<Browsers.Program> found = Browsers.chromiumPrograms();
            return found.isEmpty()
                    ? base.missing("ade.setup.tip.noBrowser")
                    : base.ok(found.getFirst().displayName() + " — "
                            + found.getFirst().path());
        });
    }

    private static DoctorService.CheckSpec jdkSpec(String jdkHome) {
        String selected = JdkToolchain.javaExecutable(jdkHome);
        String java = selected.isBlank() ? "java" : selected;
        DoctorCheck base = DoctorCheck.checking(JDK, "run", tr("doctor.label.jdk"), java);
        return new DoctorService.CheckSpec(base, () -> {
            String out = DoctorProbes.output(List.of(java, "-version"));
            int major = RunService.javaMajorOf(out);
            return switch (DoctorRules.javaRunStatus(major)) {
                case OK -> base.ok(DoctorRules.firstLine(out, ""));
                case WARN ->
                    base.warn(
                            DoctorRules.firstLine(out, ""),
                            "doctor.tip.javaOld",
                            String.valueOf(major),
                            VersionFloor.JAVA_RUN.minimum());
                default -> base.missing("doctor.tip.missing", java);
            };
        });
    }

    private static DoctorService.CheckSpec serverSpec(String serverId, Inputs in) {
        DoctorCheck base = DoctorCheck.checking(LSP + serverId, "lsp", DoctorCoordinator.serverLabel(serverId), "");
        return new DoctorService.CheckSpec(base, () -> {
            String command = LspServerCommands.withOwnCopy(
                    serverId, in.serverCommands().getOrDefault(serverId, ""), in.configDir(), in.jdkHome());
            List<String> argv = LspServerRegistry.commandFor(serverId, Map.of(serverId, command));
            DoctorCheck row = base.withCommand(String.join(" ", argv));
            if (argv.isEmpty()) {
                return row.missing("doctor.tip.notConfigured");
            }
            String path = DoctorProbes.resolvedPath(NpmServerBins.resolve(serverId, argv, in.node()));
            if (path.isEmpty()) {
                return row.missing(
                        DoctorCoordinator.installKindFor(serverId) == DoctorCheck.Install.NONE
                                ? "doctor.tip.missing"
                                : "doctor.tip.missingInstallable",
                        argv.getFirst());
            }
            return row.ok(path);
        });
    }

    // --- the runs and the cache (FX thread) --------------------------------------------------------------------------

    /**
     * One check: a folder ({@code ""} for none) for one agent, under the settings that decide its rows (turning AI or
     * GitHub support on asks again).
     */
    record Key(String folder, String agent, Switches on) {
        static Key of(@Nullable Path folder, AcpAgentRegistry.AgentDef agent, Settings s) {
            return new Key(folder == null ? "" : AdeProjects.key(folder), agent.id(), Switches.of(s, agent));
        }
    }

    /** A check asked for: its key, the folder, and what its probes read. */
    private record Job(Key key, @Nullable Path folder, Inputs inputs) {}

    /** The answers kept, by check, made at Doctor's {@link #cachedAt} run count. FX thread. */
    private static final Map<Key, List<DoctorCheck>> CACHE = new HashMap<>();

    private static long cachedAt = DoctorService.refreshes();

    /** Who waits for each check queued or running, in the order asked. FX thread. */
    private static final Map<Key, List<Consumer<List<DoctorCheck>>>> WAITING = new LinkedHashMap<>();

    private static final ArrayDeque<Job> QUEUE = new ArrayDeque<>();

    private static boolean running;

    /** The probes' pool, made on the first check: an app that never checks makes none. */
    private static @Nullable DoctorService service;

    /** Test seam: when set, each spec is answered through it on the FX thread, and no probe runs. */
    static volatile java.util.function.@Nullable Function<DoctorService.CheckSpec, DoctorCheck> probeForTest;

    /**
     * The answer for {@code folder} with {@code agent}, as {@code settings} have it: at once when kept, else once its
     * probes ran (after any check before it). {@code done} gets the rows in {@link #rows} order, on the FX thread.
     */
    static void ask(
            @Nullable Path folder,
            AcpAgentRegistry.AgentDef agent,
            Settings settings,
            @Nullable Path configDir,
            Consumer<List<DoctorCheck>> done) {
        if (cachedAt != DoctorService.refreshes()) {
            CACHE.clear(); // Doctor ran since: ask again (its Refresh is how a fixed tool is seen)
            cachedAt = DoctorService.refreshes();
        }
        Key key = Key.of(folder, agent, settings);
        List<DoctorCheck> kept = CACHE.get(key);
        if (kept != null) {
            done.accept(kept);
            return;
        }
        List<Consumer<List<DoctorCheck>>> waiters = WAITING.get(key);
        if (waiters != null) {
            waiters.add(done);
            return;
        }
        waiters = new ArrayList<>();
        waiters.add(done);
        WAITING.put(key, waiters);
        QUEUE.add(new Job(key, folder, Inputs.of(settings, agent, configDir)));
        next();
    }

    private static void next() {
        if (running) {
            return;
        }
        Job job = QUEUE.poll();
        if (job == null) {
            return;
        }
        running = true;
        long epoch = DoctorService.refreshes();
        List<String> git = job.inputs().git();
        OffFx.then("ade-setup-look", () -> look(job.folder(), git), answer -> {
            Found found = answer.value() == null ? Found.NOTHING : answer.value();
            List<String> ids = rows(job.inputs().on(), found.rootFiles(), found.remoteUrls());
            List<DoctorService.CheckSpec> specs =
                    ids.stream().map(id -> spec(id, job.inputs(), job.folder())).toList();
            Map<String, DoctorCheck> answers = new HashMap<>();
            Runnable finish = () -> {
                List<DoctorCheck> ordered = new ArrayList<>();
                for (DoctorService.CheckSpec s : specs) {
                    ordered.add(answers.getOrDefault(s.placeholder().id(), s.placeholder()));
                }
                finished(job.key(), List.copyOf(ordered), epoch);
            };
            var seam = probeForTest;
            if (seam != null) {
                for (DoctorService.CheckSpec s : specs) {
                    answers.put(s.placeholder().id(), seam.apply(s));
                }
                finish.run();
                return;
            }
            DoctorService pool = service;
            if (pool == null) {
                pool = new DoctorService();
                service = pool;
            }
            pool.run(specs, c -> answers.put(c.id(), c), finish);
        });
    }

    private static void finished(Key key, List<DoctorCheck> rows, long epoch) {
        if (epoch == DoctorService.refreshes() && epoch == cachedAt) {
            CACHE.put(key, rows); // not kept when Doctor ran meanwhile: its probes may predate a fix
        }
        List<Consumer<List<DoctorCheck>>> waiters = WAITING.remove(key);
        running = false;
        if (waiters != null) {
            for (Consumer<List<DoctorCheck>> w : waiters) {
                w.accept(rows);
            }
        }
        next();
    }

    /** Forgets every answer and waiting check (tests). FX thread. */
    static void forgetForTest() {
        CACHE.clear();
        WAITING.clear();
        QUEUE.clear();
        running = false;
    }

    /** Whether {@code folder} with {@code agent} has an answer kept (tests). FX thread. */
    static boolean kept(@Nullable Path folder, AcpAgentRegistry.AgentDef agent, Settings s) {
        return cachedAt == DoctorService.refreshes() && CACHE.containsKey(Key.of(folder, agent, s));
    }

    // --- the line --------------------------------------------------------------------------------------------------

    /**
     * The line under the folder: the first failure, with its fix, and Open Doctor; hidden while all is well or still
     * being checked. {@link #check} asks for a folder; a late answer for a folder no longer shown is dropped.
     */
    static final class Line extends HBox {
        final Label text = new Label();
        final Hyperlink openDoctor = new Hyperlink(tr("ade.setup.openDoctor"));

        private final Supplier<Settings> settings;
        private final Supplier<@Nullable Path> configDir;
        private @Nullable Key shown;
        private @Nullable Path folder;
        private List<DoctorCheck> failures = List.of();

        /**
         * A line reading {@code settings}; {@code open} opens Doctor for a folder (null: no link), after
         * {@code beforeOpen} (the dialog closes first: it is modal over every window).
         */
        Line(
                Supplier<Settings> settings,
                Supplier<@Nullable Path> configDir,
                @Nullable Consumer<@Nullable Path> open,
                Runnable beforeOpen,
                String openTip) {
            this.settings = settings;
            this.configDir = configDir;
            getStyleClass().add("ade-setup-line");
            text.getStyleClass().add("ade-setup-warn");
            text.setWrapText(true);
            text.setMinWidth(0);
            text.setMaxWidth(Double.MAX_VALUE);
            text.setFocusTraversable(true); // read by a screen reader, as the other lines under the fields
            text.setAccessibleRole(AccessibleRole.TEXT);
            HBox.setHgrow(text, Priority.ALWAYS);
            openDoctor.getStyleClass().add("ade-setup-doctor");
            openDoctor.setMinWidth(Region.USE_PREF_SIZE);
            ControlNames.tip(openDoctor, openTip);
            openDoctor.setAccessibleHelp(openTip);
            openDoctor.setVisible(open != null);
            openDoctor.managedProperty().bind(openDoctor.visibleProperty());
            openDoctor.setOnAction(e -> {
                if (open != null) {
                    Path f = folder;
                    beforeOpen.run();
                    open.accept(f);
                }
            });
            setAlignment(Pos.BASELINE_LEFT);
            UiZoom.spacing(this, 6);
            getChildren().addAll(text, openDoctor);
            setVisible(false);
            managedProperty().bind(visibleProperty());
        }

        /** Checks {@code folder} (null: no project) for {@code agent}; nothing new when it shows that already. */
        void check(@Nullable Path folder, AcpAgentRegistry.AgentDef agent) {
            Settings s = settings.get();
            Key key = Key.of(folder, agent, s);
            if (key.equals(shown) && cachedAt == DoctorService.refreshes()) {
                return;
            }
            shown = key;
            this.folder = folder;
            show(List.of()); // nothing said while it is checked
            ask(folder, agent, s, configDir.get(), rows -> {
                if (key.equals(shown)) {
                    show(AdeSetupCheck.failures(rows));
                }
            });
        }

        private void show(List<DoctorCheck> found) {
            failures = found;
            String said = text(found);
            text.setText(said);
            text.setAccessibleText(said);
            ControlNames.tip(text, said.isEmpty() ? null : said);
            setVisible(!said.isEmpty());
        }

        /** The failures shown (tests). */
        List<DoctorCheck> shownFailures() {
            return failures;
        }
    }
}
