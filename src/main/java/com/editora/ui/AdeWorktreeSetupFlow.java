package com.editora.ui;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javafx.application.Platform;
import javafx.stage.Window;

import com.editora.config.SharedConfig;
import com.editora.config.TrustStore;
import com.editora.perf.OffFx;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE window's side of a project's worktree setup ({@link AdeWorktreeSetup}; docs/ade-worktrees.md, "Worktree
 * setup"). When a session gets a fresh worktree, {@link #prepare} reads the project's {@value AdeWorktreeSetup#FILE};
 * in a trusted folder, a file not yet approved (or changed since) is shown and asked about once. An approved file's
 * ignored files are copied in and the session gets its port; then the session starts, and its setup runs as a run of
 * the Run pane (Running lists it, with its Log and Stop) while the chat shows it as a step and its first prompt waits.
 * A setup that fails still lets the session start, with the failure shown. {@link #tearDown} runs the teardown before
 * the worktree is removed. The file reads, copies and processes run off the FX thread; the rest on it.
 */
final class AdeWorktreeSetupFlow {

    /** Where the reads and copies run, off the FX thread. */
    static final String SITE = "AdeWorktreeSetupFlow";

    /** The Run pane's run names. */
    static String setupName() {
        return tr("ade.setup.runName");
    }

    /** Starts a command as a run of the Run pane (the window's {@link AdeConfigRuns#startCommand}). Blocking. */
    @FunctionalInterface
    interface Starter {
        AdeConfigRuns.Run start(String name, List<String> argv, Path folder, Map<String, String> env)
                throws IOException;
    }

    static {
        // Every agent started in a worktree gets its session's port (ACP agents, the Claude Code CLI, the Editora
        // Agent).
        com.editora.agent.AgentProcessEnv.install(AdeWorktreeSetup::agentEnv);
    }

    private final SharedConfig shared;
    private final Supplier<AdeWindow.Echo> echo;
    private final Supplier<@Nullable Window> window;
    private final Starter starter;
    private final Consumer<AdeRunNotes.Entry> notes;
    /** Asks to trust {@code project} with its worktree {@code folder}; true when it is trusted now. FX thread. */
    private final BiPredicate<Path, Path> trustProject;

    /** Test seam: whether a port is free. */
    java.util.function.IntPredicate portFree = AdeWorktreeSetup::portFree;

    /** Test seam: whether this is Windows. */
    boolean windows = com.editora.base.Os.isWindows();

    /** What one fresh worktree's setup has shown, who follows it, and what waits for its end. FX thread. */
    private static final class Step {
        final List<TranscriptEvent> shown = new ArrayList<>();
        final List<Consumer<TranscriptEvent>> followers = new ArrayList<>();
        boolean running;

        @Nullable
        Runnable waiting;
    }

    /** The worktrees whose setup is being shown or runs, by folder. FX thread. */
    private final Map<Path, Step> steps = new HashMap<>();

    AdeWorktreeSetupFlow(
            SharedConfig shared,
            Supplier<AdeWindow.Echo> echo,
            Supplier<@Nullable Window> window,
            Starter starter,
            Consumer<AdeRunNotes.Entry> notes,
            BiPredicate<Path, Path> trustProject) {
        this.shared = shared;
        this.echo = echo;
        this.window = window;
        this.starter = starter;
        this.notes = notes;
        this.trustProject = trustProject;
    }

    /**
     * A fresh worktree {@code made} of {@code project} was made for a session: its setup is read, asked about when it
     * must be, its files copied and its port leased, then {@code then} starts the session (which {@link #follow}s the
     * step), then the setup commands run. {@code then} runs whatever happens: no file, a file that does not read, a
     * folder not trusted, a No. FX thread.
     */
    void prepare(Path project, AdeWorktrees.Made made, Runnable then) {
        OffFx.then(SITE, () -> AdeWorktreeSetup.load(project), read -> {
            AdeWorktreeSetup.Loaded loaded = read.or(AdeWorktreeSetup.Loaded.NONE);
            if (!loaded.present()) {
                then.run();
                return;
            }
            Path folder = key(made.folder());
            Step step = new Step();
            steps.put(folder, step);
            AdeWorktreeSetup.Config config = loaded.config();
            if (config == null) {
                show(folder, new TranscriptEvent.Failure(tr("ade.setup.unreadable", loaded.error()), null));
                startThen(folder, then);
                return;
            }
            if (!config.ignored().isEmpty()) {
                show(
                        folder,
                        new TranscriptEvent.Line(tr("ade.setup.ignoredKeys", String.join(", ", config.ignored()))));
            }
            if (config.empty() || !allowed(project, made.folder(), config, loaded.fingerprint())) {
                startThen(folder, then);
                return;
            }
            AdeWorktreeSetup.Range range = config.ports();
            java.util.function.IntPredicate free = portFree;
            OffFx.then(
                    SITE,
                    () -> new Prepared(
                            AdeWorktreeSetup.copy(project, made.folder(), config.copy()),
                            range == null ? null : AdeWorktreeSetup.PORTS.lease(made.folder(), range, free)),
                    done -> {
                        Prepared p = done.or(new Prepared(AdeWorktreeSetup.Copied.NONE, null));
                        showPrepared(folder, config, p);
                        List<String> commands = config.setup(windows);
                        if (commands.isEmpty()) {
                            startThen(folder, then);
                            return;
                        }
                        step.running = true;
                        show(folder, new TranscriptEvent.Line(tr("ade.setup.running", String.join("; ", commands))));
                        then.run(); // the session starts, follows the step, and its first prompt waits for the end
                        run(folder, made.folder(), commands, AdeWorktreeSetup.env(p.port()));
                    });
        });
    }

    /** What the copy and the lease did. */
    private record Prepared(
            AdeWorktreeSetup.Copied copied, @Nullable Integer port) {}

    /**
     * Whether {@code project}'s file of {@code fingerprint} may be used for worktree {@code folder}: trusted (asked
     * first, as the session's agent would be), and approved (shown and asked first when it is new or changed). Says
     * in the step why not. FX thread.
     */
    private boolean allowed(Path project, Path folder, AdeWorktreeSetup.Config config, String fingerprint) {
        TrustStore trust = shared.getTrustStore();
        Path key = key(folder);
        boolean trusted = trust.isTrusted(project) || trustProject.test(project, folder);
        String approved = trust.approvedWorktreeSetup(project);
        switch (AdeWorktreeSetup.gate(trusted, approved, fingerprint)) {
            case UNTRUSTED -> {
                show(key, new TranscriptEvent.Line(tr("ade.setup.untrusted", AdeWorktreeSetup.FILE)));
                return false;
            }
            case ASK -> {
                Path name = project.getFileName();
                Confirm.Question q = AdeWorktreeSetup.question(
                        config, name == null ? project.toString() : name.toString(), approved != null, windows);
                if (!Confirm.ask(window.get(), q, 560)) {
                    show(key, new TranscriptEvent.Line(tr("ade.setup.declined", AdeWorktreeSetup.FILE)));
                    return false;
                }
                trust.approveWorktreeSetup(project, fingerprint);
                shared.saveTrust();
                return true;
            }
            default -> {
                return true;
            }
        }
    }

    /** Shows what the copy and the lease did. FX thread. */
    private void showPrepared(Path folder, AdeWorktreeSetup.Config config, Prepared p) {
        AdeWorktreeSetup.Copied c = p.copied();
        if (c.files() > 0) {
            String names = String.join(", ", c.named()) + (c.files() > c.named().size() ? ", …" : "");
            show(folder, new TranscriptEvent.Line(tr("ade.setup.copied", c.files(), names)));
        }
        if (c.leftOut() > 0) {
            show(
                    folder,
                    new TranscriptEvent.Line(tr("ade.setup.copyCapped", c.leftOut(), AdeWorktreeSetup.MAX_COPIED)));
        }
        if (!c.failed().isEmpty()) {
            show(
                    folder,
                    new TranscriptEvent.Failure(
                            tr(
                                    "ade.setup.copyFailed",
                                    c.failed().size(),
                                    c.failed().getFirst()),
                            null));
        }
        AdeWorktreeSetup.Range range = config.ports();
        if (range != null) {
            Integer port = p.port();
            show(
                    folder,
                    port == null
                            ? new TranscriptEvent.Failure(tr("ade.setup.noPort", range.toString()), null)
                            : new TranscriptEvent.Line(tr("ade.setup.port", AdeWorktreeSetup.PORT_VARIABLE, port)));
        }
    }

    /** Starts the session and, with no setup to wait for, lets the step go once it has been followed. FX thread. */
    private void startThen(Path folder, Runnable then) {
        then.run();
        Step step = steps.get(folder);
        if (step != null && !step.running) {
            steps.remove(folder);
        }
    }

    /** Runs the setup {@code commands} in worktree {@code dir} as a run of the Run pane, then ends the step. FX thread. */
    private void run(Path folder, Path dir, List<String> commands, Map<String, String> env) {
        String name = setupName();
        List<String> argv = AdeWorktreeSetup.shellHere(commands);
        OffFx.then(SITE, () -> starter.start(name, argv, dir, env), started -> {
            AdeConfigRuns.Run run = started.value();
            if (run == null) {
                Throwable why = started.failure();
                finish(folder, null, why == null ? "" : String.valueOf(why.getMessage()), null);
                return;
            }
            notes.accept(new AdeRunNotes.Entry(
                    name,
                    tr("ade.setup.kind"),
                    run.folder(),
                    tr(
                            "ade.runNotes.whereAde",
                            run.folder().toString(),
                            run.log().toString()),
                    AdeRunNotes.ofProcess(run.process())));
            Process process = run.process();
            long began = System.nanoTime();
            process.onExit()
                    .completeOnTimeout(process, AdeWorktreeSetup.SETUP_LIMIT.toMillis(), TimeUnit.MILLISECONDS)
                    .whenComplete((p, failure) -> {
                        boolean timedOut = process.isAlive();
                        if (timedOut) {
                            AdeConfigRuns.stop(run);
                        }
                        Integer exit = timedOut ? null : exitOf(process);
                        Duration took = Duration.ofNanos(System.nanoTime() - began);
                        Platform.runLater(() -> finish(folder, exit, timedOut ? "timeout" : "", run.log(), took));
                    });
        });
    }

    private void finish(Path folder, @Nullable Integer exit, String why, @Nullable Path log) {
        finish(folder, exit, why, log, Duration.ZERO);
    }

    /**
     * The setup of {@code folder} ended with {@code exit} (null: it did not start, {@code why}, or ran past its limit):
     * shown, and what waited for it goes on. FX thread.
     */
    private void finish(Path folder, @Nullable Integer exit, String why, @Nullable Path log, Duration took) {
        Step step = steps.remove(folder);
        if (step == null) {
            return;
        }
        step.running = false;
        String where = log == null ? "" : log.toString();
        TranscriptEvent said;
        if (exit != null && exit == 0) {
            said = new TranscriptEvent.Line(tr("ade.setup.done", Math.max(1, took.toSeconds())));
        } else if (exit != null) {
            said = new TranscriptEvent.Failure(tr("ade.setup.failed", exit, where), null);
        } else if (why.equals("timeout")) {
            said = new TranscriptEvent.Failure(
                    tr("ade.setup.timedOut", AdeWorktreeSetup.SETUP_LIMIT.toMinutes(), where), null);
        } else {
            said = new TranscriptEvent.Failure(tr("ade.setup.notStarted", why), null);
        }
        step.shown.add(said);
        for (Consumer<TranscriptEvent> f : List.copyOf(step.followers)) {
            f.accept(said);
        }
        if (exit == null || exit != 0) {
            echo.get().error(said instanceof TranscriptEvent.Failure f ? f.message() : tr("ade.setup.runName"));
        }
        Runnable waiting = step.waiting;
        if (waiting != null) {
            waiting.run(); // the first prompt goes now, setup failed or not
        }
    }

    private static @Nullable Integer exitOf(Process p) {
        try {
            return p.exitValue();
        } catch (IllegalThreadStateException e) {
            return null;
        }
    }

    /** Shows {@code event} in the step of {@code folder}: kept for a follower to come, and given to those that follow. */
    private void show(Path folder, TranscriptEvent event) {
        Step step = steps.get(folder);
        if (step == null) {
            return;
        }
        step.shown.add(event);
        for (Consumer<TranscriptEvent> f : List.copyOf(step.followers)) {
            f.accept(event);
        }
    }

    /**
     * {@code sink} (a chat's transcript) shows the setup step of the worktree at {@code folder}: what it showed so far,
     * then each line as it comes. Nothing when the worktree has no step. FX thread.
     */
    void follow(Path folder, Consumer<TranscriptEvent> sink) {
        Step step = steps.get(key(folder));
        if (step == null) {
            return;
        }
        step.shown.forEach(sink);
        step.followers.add(sink);
    }

    /** Whether the setup of the worktree at {@code folder} runs now: its session's prompts wait. FX thread. */
    boolean running(@Nullable Path folder) {
        if (folder == null) {
            return false;
        }
        Step step = steps.get(key(folder));
        return step != null && step.running;
    }

    /**
     * {@code after} (a session's first prompt) runs once the setup of the worktree at {@code folder} ends. True when it
     * will; false when the setup does not run, or another prompt waits already (this one goes back to the composer).
     * FX thread.
     */
    boolean hold(@Nullable Path folder, Runnable after) {
        if (folder == null) {
            return false;
        }
        Step step = steps.get(key(folder));
        if (step == null || !step.running || step.waiting != null) {
            return false;
        }
        step.waiting = after;
        return true;
    }

    /**
     * Runs {@code record}'s teardown in its worktree, which is about to be removed (approved file only; see {@link
     * AdeWorktreeSetup#tearDown}), and says in the echo area how it went when it ran or was held back. Its port goes
     * back. Never throws. Blocking: off the FX thread.
     */
    void tearDown(SessionRecord record) {
        String f = record.worktreeFolder();
        if (f == null || f.isBlank() || record.projectFolder().isBlank()) {
            return;
        }
        Path folder = Path.of(f);
        Path project = Path.of(record.projectFolder());
        String name = tr("ade.setup.teardownName");
        Path[] log = new Path[1];
        AdeWorktreeSetup.Teardown t = AdeWorktreeSetup.tearDown(
                project,
                folder,
                TrustStore.trustedNow(project),
                TrustStore.approvedWorktreeSetupNow(project),
                windows,
                AdeWorktreeSetup.PORTS,
                (argv, dir, env, limit) -> {
                    AdeConfigRuns.Run run = starter.start(name, argv, dir, env);
                    log[0] = run.log();
                    try {
                        if (!run.process().waitFor(limit.toMillis(), TimeUnit.MILLISECONDS)) {
                            AdeConfigRuns.stop(run);
                            return -1;
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        AdeConfigRuns.stop(run);
                        return -1;
                    }
                    return run.process().exitValue();
                });
        String where = log[0] == null ? "" : log[0].toString();
        @Nullable
        String said = switch (t.result()) {
            case NONE, NOT_ALLOWED -> null;
            case CHANGED -> tr("ade.setup.teardownChanged", AdeWorktreeSetup.FILE);
            case DONE -> tr("ade.setup.teardownDone");
            case FAILED ->
                t.detail().isEmpty()
                        ? tr("ade.setup.teardownFailed", t.exit(), where)
                        : tr("ade.setup.teardownNotStarted", t.detail());
        };
        String told = said;
        if (told != null) {
            boolean failed = t.result() == AdeWorktreeSetup.TeardownResult.FAILED;
            Platform.runLater(() -> {
                if (failed) {
                    echo.get().error(told);
                } else {
                    echo.get().note(told);
                }
            });
        }
    }

    private static Path key(Path folder) {
        return folder.toAbsolutePath().normalize();
    }
}
