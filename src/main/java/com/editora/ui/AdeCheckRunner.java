package com.editora.ui;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import java.util.function.Supplier;

import com.editora.base.Os;
import com.editora.build.BuildService;
import com.editora.build.BuildTaskKind;
import com.editora.build.BuildTool;
import com.editora.build.NpmProject;
import com.editora.build.OutputTail;
import com.editora.config.Settings;
import com.editora.objective.Criterion;
import com.editora.objective.Evidence;
import com.editora.objective.WorkspaceRevision;
import com.editora.process.ExecTargets;
import com.editora.project.TestRunTracker;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Runs the check of a criterion that is not checked by tests (C4, docs/design/ade/objectives.md): the project's build or
 * static analysis with the folder's build tool, the language servers' word on the changed files ({@link
 * AdeDiagnosticsCheck}), or a look at a file. It reads the folder's files before and after, as an observed test run
 * does, so its evidence says at which files it ran. The developer starts it; no agent does. A build runs with the trust
 * Run Tests has: the folder's own.
 *
 * <p>{@link #run} blocks: call it off the FX thread.
 */
final class AdeCheckRunner {

    /** The longest a build or an analysis may take before it is stopped. */
    static final long TIMEOUT_MINUTES = 30;

    /** Larger files get no hash. */
    private static final long MAX_HASHED = 512L * 1024 * 1024;

    /**
     * What to check.
     *
     * @param folder the folder the objective's run works in
     * @param base the objective's base, for diagnostics
     * @param since when the objective began (epoch ms), for a file
     */
    record Request(Path folder, Criterion criterion, WorkspaceRevision base, long since) {}

    /** What it gave: evidence and the output's end as printed, or why none (an {@code ade.objective.check.refused.*} key). */
    record Outcome(
            @Nullable Evidence evidence,
            String output,
            @Nullable String refused) {
        static Outcome refused(String key) {
            return new Outcome(null, "", key);
        }
    }

    /** A check that runs: {@link #stop} ends it, and it then gives no evidence. */
    static final class Going {
        private volatile boolean stopped;
        private volatile Runnable onStop = () -> {};

        void stop() {
            stopped = true;
            onStop.run();
        }

        private void onStop(Runnable action) {
            onStop = action;
            if (stopped) {
                action.run();
            }
        }
    }

    private final AdeWorktrees.Git git;
    private final Supplier<TestRunTracker.Builds> builds;
    private final Supplier<Settings> settings;
    private final Function<Path, AdeDiagnosticsCheck.@Nullable Files> languageFiles;
    private final AdeDiagnosticsCheck diagnostics;

    /** {@code languageFiles} gives a folder's files on its language servers, null when there are none to ask. */
    AdeCheckRunner(
            AdeWorktrees.Git git,
            Supplier<TestRunTracker.Builds> builds,
            Supplier<Settings> settings,
            Function<Path, AdeDiagnosticsCheck.@Nullable Files> languageFiles,
            AdeDiagnosticsCheck diagnostics) {
        this.git = git;
        this.builds = builds;
        this.settings = settings;
        this.languageFiles = languageFiles;
        this.diagnostics = diagnostics;
    }

    /** Runs {@code request}'s check; {@code files} reads the folder's files. Blocking. */
    Outcome run(Request request, Function<Path, WorkspaceRevision> files, Going going) {
        Path folder = request.folder().toAbsolutePath().normalize();
        Outcome outcome = switch (request.criterion().kind()) {
            case BUILD -> build(request, folder, Evidence.Kind.BUILD, files, going);
            case ANALYSIS -> build(request, folder, Evidence.Kind.ANALYSIS, files, going);
            case DIAGNOSTICS -> diagnostics(request, folder, files, going);
            case ARTIFACT -> artifact(request, folder, files);
            case MANUAL, TEST, COVERAGE, REVIEW -> Outcome.refused("notRunnable");
        };
        return going.stopped ? Outcome.refused("stopped") : outcome;
    }

    // --- a build or an analysis ----------------------------------------------------------------------------------

    private Outcome build(
            Request request, Path folder, Evidence.Kind kind, Function<Path, WorkspaceRevision> files, Going going) {
        if (!ExecTargets.runsHere(folder)) {
            return Outcome.refused("elsewhere");
        }
        String check = request.criterion().check();
        BuildTool tool = toolFor(folder, settings.get(), check);
        if (tool == null) {
            return Outcome.refused("noTool");
        }
        List<String> args = check.isEmpty() ? BuildTaskKind.defaultBuild(tool) : BuildTaskKind.args(tool, check);
        if (BuildTaskKind.noVerdict(tool, args)) {
            return Outcome.refused("noVerdict");
        }
        List<String> argv =
                new ArrayList<>(tool.executable(folder, folder, Os.isWindows(), tool.commandIn(settings.get())));
        argv.addAll(args);
        long startedAt = System.currentTimeMillis();
        WorkspaceRevision at = files.apply(folder);
        OutputTail tail = new OutputTail();
        CompletableFuture<Integer> exit = new CompletableFuture<>();
        TestRunTracker.Builds build = builds.get();
        try {
            build.run(folder, List.copyOf(argv), new BuildService.Listener() {
                @Override
                public void onStart(String commandLine) {}

                @Override
                public void onOutput(String line, boolean stderr) {
                    tail.add(line);
                }

                @Override
                public void onExit(int code) {
                    exit.complete(code);
                }

                @Override
                public void onError(String message) {
                    exit.completeExceptionally(new IOException(message)); // nothing ran: no failed build
                }
            });
            going.onStop(() -> {
                build.stop();
                exit.complete(-1);
            });
            int code;
            try {
                code = exit.get(TIMEOUT_MINUTES, TimeUnit.MINUTES);
            } catch (TimeoutException e) {
                build.stop();
                return Outcome.refused("timedOut");
            } catch (InterruptedException e) {
                build.stop();
                Thread.currentThread().interrupt();
                return Outcome.refused("stopped");
            } catch (ExecutionException e) {
                return Outcome.refused("noTool");
            }
            String command = tool.displayName() + " " + String.join(" ", args);
            return done(kind, command, folder, code, 0, 0, Evidence.Issues.NONE, at, files, startedAt, tail.text());
        } finally {
            build.shutdown();
        }
    }

    /**
     * The folder's build tool for {@code tasks}: npm when its scripts have the first of them, else the first other tool
     * that is on and whose file is there, else npm.
     */
    static @Nullable BuildTool toolFor(Path folder, Settings settings, String tasks) {
        List<BuildTool> here = new ArrayList<>();
        for (BuildTool tool : BuildTool.values()) {
            if (tool.enabledIn(settings)
                    && tool.markers().stream().anyMatch(m -> Files.isRegularFile(folder.resolve(m)))) {
                here.add(tool);
            }
        }
        if (here.contains(BuildTool.NPM)) {
            List<String> args = tasks.isEmpty() ? List.of() : BuildTaskKind.args(BuildTool.NPM, tasks);
            if (here.size() == 1 || (args.size() > 1 && scripts(folder).contains(args.get(1)))) {
                return BuildTool.NPM;
            }
            here.remove(BuildTool.NPM);
        }
        return here.isEmpty() ? null : here.getFirst();
    }

    private static List<String> scripts(Path folder) {
        try {
            return NpmProject.parse(Files.readString(folder.resolve("package.json")))
                    .scripts();
        } catch (Exception unreadable) {
            return List.of();
        }
    }

    // --- the language servers ------------------------------------------------------------------------------------

    private Outcome diagnostics(Request request, Path folder, Function<Path, WorkspaceRevision> files, Going going) {
        if (!request.base().known()) {
            return Outcome.refused("noBase");
        }
        long startedAt = System.currentTimeMillis();
        WorkspaceRevision at = files.apply(folder);
        if (!at.known()) {
            return Outcome.refused("noRepo");
        }
        Map<String, AdeDiagnosticsCheck.Lines> changed =
                AdeDiagnosticsCheck.changed(git, folder, request.base().tree(), at.tree());
        if (changed == null) {
            return Outcome.refused("noRepo");
        }
        if (changed.isEmpty()) {
            return Outcome.refused("noChange");
        }
        AdeDiagnosticsCheck.Files served = languageFiles.apply(folder);
        if (served == null) {
            return Outcome.refused("noServer");
        }
        AdeDiagnosticsCheck.Found found;
        try (served) {
            found = diagnostics.run(folder, changed, served, () -> going.stopped);
        }
        if (found == null) {
            return Outcome.refused("stopped");
        }
        if (found.checked() == 0 && found.complete()) {
            return Outcome.refused("noServer"); // no server checks any of them: nothing is known
        }
        return done(
                Evidence.Kind.DIAGNOSTICS,
                "",
                folder,
                found.complete() ? 0 : 1,
                found.checked(),
                found.left(),
                found.issues(),
                at,
                files,
                startedAt,
                found.output());
    }

    // --- a file --------------------------------------------------------------------------------------------------

    private static final DateTimeFormatter WHEN =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT).withZone(ZoneId.systemDefault());

    private static Outcome artifact(Request request, Path folder, Function<Path, WorkspaceRevision> files) {
        String name = request.criterion().check();
        long startedAt = System.currentTimeMillis();
        Path file;
        try {
            file = folder.resolve(name).normalize();
        } catch (InvalidPathException e) {
            return Outcome.refused("outside");
        }
        if (!file.startsWith(folder) || file.equals(folder)) {
            return Outcome.refused("outside");
        }
        WorkspaceRevision at = files.apply(folder);
        int code = Evidence.MISSING;
        String output = "";
        try {
            if (Files.isRegularFile(file)) {
                if (!file.toRealPath().startsWith(folder.toRealPath())) {
                    return Outcome.refused("outside"); // a link out of the folder
                }
                Instant written = Files.getLastModifiedTime(file).toInstant();
                // Some file systems keep whole seconds: one written in the second the objective began is its own.
                boolean own =
                        !written.isBefore(Instant.ofEpochMilli(request.since()).truncatedTo(ChronoUnit.SECONDS));
                code = own ? 0 : Evidence.OLDER;
                output = tr(
                        "ade.objective.artifact.details",
                        String.valueOf(Files.size(file)),
                        WHEN.format(written),
                        hash(file));
            }
        } catch (IOException e) {
            return Outcome.refused("unreadable");
        }
        return done(
                Evidence.Kind.ARTIFACT, name, folder, code, 0, 0, Evidence.Issues.NONE, at, files, startedAt, output);
    }

    private static String hash(Path file) throws IOException {
        if (Files.size(file) > MAX_HASHED) {
            return "–";
        }
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            try (InputStream in = new DigestInputStream(Files.newInputStream(file), sha)) {
                in.transferTo(java.io.OutputStream.nullOutputStream());
            }
            return HexFormat.of().formatHex(sha.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e); // every JDK has it
        }
    }

    /** The evidence of a check that ended now, the folder's files read again: whether they moved while it ran. */
    private static Outcome done(
            Evidence.Kind kind,
            String command,
            Path folder,
            int code,
            int checked,
            int left,
            Evidence.Issues issues,
            WorkspaceRevision at,
            Function<Path, WorkspaceRevision> files,
            long startedAt,
            String output) {
        WorkspaceRevision after = files.apply(folder);
        boolean moved = at.known() && after.known() && !at.sameFiles(after);
        Evidence evidence = Evidence.check(
                kind,
                command,
                AdeEvidenceRecorder.key(folder),
                code,
                checked,
                left,
                issues,
                at,
                moved,
                startedAt,
                System.currentTimeMillis());
        return new Outcome(evidence, output, null);
    }
}
