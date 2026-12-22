package com.editora.ui;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.editora.base.Os;
import com.editora.build.BuildService;
import com.editora.build.BuildTool;
import com.editora.config.Settings;
import com.editora.maven.PomBuildConfig;
import com.editora.objective.Evidence;
import com.editora.objective.FailBefore;
import com.editora.objective.WorkspaceRevision;
import com.editora.process.ProcessRunner;
import com.editora.project.TestRunTracker;
import com.editora.test.JvmReportDirs;
import com.editora.test.ParsedSuite;
import com.editora.test.ParsedTest;
import com.editora.test.TestResultParser;
import com.editora.test.TestResultParsers;
import com.editora.test.TestRunRecognizer;
import com.editora.test.TestStatus;
import org.jspecify.annotations.Nullable;

/**
 * Runs a test class, or one method of it ({@code ParserTest#parses}, C4), on an objective's base (O5, docs/design/ade/objectives.md): does it fail on the code before the
 * change, and why. In a scratch worktree of the folder's repository whose files are the base's (the files before the
 * objective's first turn, kept as a Git tree), with only the test's own file as it is now, Maven or Gradle runs that
 * class; its reports and output say what it showed ({@link FailBefore#classify}).
 *
 * <p>The folder's own files, index and branch are never touched: the scratch worktree is detached and removed after,
 * whatever happened. Other test files stay as the base had them, so a test the change edited elsewhere cannot stop
 * the compile (the CI check, {@code scripts/ci/fail-before.sh}, has to leave such files out by rounds).
 *
 * <p>{@link #run} blocks on git and the build: call it off the FX thread.
 */
final class AdeFailBefore {

    private static final Logger LOG = Logger.getLogger(AdeFailBefore.class.getName());

    /** The longest a run on the base may take before it is stopped. */
    static final long TIMEOUT_MINUTES = 15;

    /** The output lines kept to tell a compile error from a test failure: the last ones. */
    static final int OUTPUT_LINES = 400;

    /** What it ran on and for, all known before it starts; {@code testClass} may name one method ({@code A#b}). */
    record Request(Path folder, String testClass, WorkspaceRevision base) {}

    /** What a run gave: its evidence, or why it did not run (an {@code ade.objective.failBefore.refused.*} key). */
    record Outcome(@Nullable Evidence evidence, @Nullable String refused) {
        static Outcome refused(String key) {
            return new Outcome(null, key);
        }
    }

    private final AdeWorktrees.Git git;
    private final Supplier<TestRunTracker.Builds> builds;
    private final Supplier<Settings> settings;
    private final AdeWorkspaceRevisions revisions;
    private final Path scratchRoot;

    AdeFailBefore(
            AdeWorktrees.Git git,
            Supplier<TestRunTracker.Builds> builds,
            Supplier<Settings> settings,
            Path scratchRoot) {
        this.git = git;
        this.builds = builds;
        this.settings = settings;
        this.revisions = new AdeWorkspaceRevisions(git);
        this.scratchRoot = scratchRoot;
    }

    /** Runs {@code request}'s test class on its base. Blocking. */
    Outcome run(Request request) {
        if (!request.base().known()) {
            return Outcome.refused("noBase");
        }
        Path folder = request.folder().toAbsolutePath().normalize();
        BuildTool tool = toolIn(folder, settings.get());
        if (tool == null) {
            return Outcome.refused("noTool");
        }
        ProcessRunner.Result topRead = git.run(folder, false, "rev-parse", "--show-toplevel");
        if (!topRead.ok() || topRead.out().isBlank()) {
            return Outcome.refused("noRepo");
        }
        // In the folder's spelling, or the scratch's folders, made relative to it, would climb out of the scratch.
        Path top = AdeWorktrees.topAsFolderSpells(folder, Path.of(topRead.out().strip()));
        List<Path> sources = testSources(folder, className(request.testClass()));
        if (sources.isEmpty()) {
            return Outcome.refused("testNotFound");
        }
        if (sources.size() > 1) {
            return Outcome.refused("testAmbiguous");
        }
        Path source = sources.getFirst();
        if (!git.run(top, false, "cat-file", "-e", request.base().tree() + "^{tree}")
                .ok()) {
            return Outcome.refused("baseGone");
        }
        if (!git.run(top, false, "rev-parse", "--verify", "--quiet", "HEAD").ok()) {
            return Outcome.refused("noRepo"); // no commit to make a scratch worktree from
        }
        long startedAt = System.currentTimeMillis();
        WorkspaceRevision at = revisions.read(folder);
        Path scratch;
        try {
            Files.createDirectories(scratchRoot);
            scratch = Files.createTempDirectory(scratchRoot, "editora-fail-before-");
        } catch (IOException e) {
            return Outcome.refused("scratch");
        }
        try {
            ProcessRunner.Result added =
                    git.run(top, true, "worktree", "add", "--detach", "--quiet", scratch.toString(), "HEAD");
            if (!added.ok()) {
                LOG.fine(() -> "fail-before worktree: " + added.err());
                return Outcome.refused("scratch");
            }
            if (AdeTurnCheckpoints.restoreInto(git, scratch, request.base().tree()) != null) {
                return Outcome.refused("scratch");
            }
            Path copy = scratch.resolve(top.relativize(source).toString());
            Files.createDirectories(copy.getParent());
            Files.copy(source, copy, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            Path runIn = scratch.resolve(top.relativize(folder).toString());
            return ran(request, tool, runIn, String.valueOf(source.getFileName()), folder, at, startedAt);
        } catch (IOException e) {
            LOG.log(Level.FINE, "fail-before copy", e);
            return Outcome.refused("scratch");
        } finally {
            git.run(top, true, "worktree", "remove", "--force", scratch.toString());
            deleteQuietly(scratch);
            git.run(top, false, "worktree", "prune");
        }
    }

    /** The class {@code test} names: {@code ParserTest} of {@code ParserTest#parses}. */
    private static String className(String test) {
        int hash = test.indexOf('#');
        return hash < 0 ? test : test.substring(0, hash);
    }

    /** Runs the class in {@code runIn} and reads what it showed. */
    private Outcome ran(
            Request request,
            BuildTool tool,
            Path runIn,
            String testFile,
            Path folder,
            WorkspaceRevision at,
            long startedAt) {
        int hash = request.testClass().indexOf('#');
        String method = hash < 0 ? null : request.testClass().substring(hash + 1);
        List<String> task = TestRunRecognizer.singleTestTask(tool, className(request.testClass()), method);
        List<String> argv = new ArrayList<>(tool.executable(runIn, Os.isWindows(), tool.commandIn(settings.get())));
        argv.addAll(task);
        argv = TestRunRecognizer.augmentArgv(tool, argv);
        Deque<String> output = new ArrayDeque<>();
        CompletableFuture<Integer> exit = new CompletableFuture<>();
        TestRunTracker.Builds build = builds.get();
        try {
            build.run(runIn, List.copyOf(argv), new BuildService.Listener() {
                @Override
                public void onStart(String commandLine) {}

                @Override
                public void onOutput(String line, boolean stderr) {
                    synchronized (output) {
                        output.addLast(line);
                        if (output.size() > OUTPUT_LINES) {
                            output.removeFirst();
                        }
                    }
                }

                @Override
                public void onExit(int code) {
                    exit.complete(code);
                }

                @Override
                public void onError(String message) {
                    onOutput(message, true);
                    exit.complete(-1);
                }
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
                return Outcome.refused("timedOut");
            } catch (java.util.concurrent.ExecutionException e) {
                return Outcome.refused("scratch");
            }
            List<ParsedTest> tests = reportTests(tool, runIn);
            List<String> lines;
            synchronized (output) {
                lines = List.copyOf(output);
            }
            List<FailBefore.Test> seen = new ArrayList<>();
            Map<String, int[]> byClass = new LinkedHashMap<>();
            int passed = 0;
            int failed = 0;
            int skipped = 0;
            for (ParsedTest t : tests) {
                boolean fail = t.status() == TestStatus.FAILED;
                boolean error = t.status() == TestStatus.ERROR;
                boolean skip = t.status() == TestStatus.SKIPPED;
                seen.add(new FailBefore.Test(fail, error, skip, t.failureType() == null ? "" : t.failureType()));
                int[] counts = byClass.computeIfAbsent(t.className() == null ? "" : t.className(), k -> new int[2]);
                if (fail || error) {
                    failed++;
                    counts[1]++;
                } else if (skip) {
                    skipped++;
                } else {
                    passed++;
                    counts[0]++;
                }
            }
            FailBefore result = FailBefore.classify(
                    code,
                    seen,
                    lines,
                    testFile,
                    request.testClass(),
                    request.base().shortTree());
            List<Evidence.ClassResult> classes = new ArrayList<>();
            byClass.forEach((name, c) -> {
                if (!name.isEmpty()) {
                    classes.add(new Evidence.ClassResult(name, c[0], c[1]));
                }
            });
            WorkspaceRevision after = revisions.read(folder);
            boolean moved = at.known() && after.known() && !at.sameFiles(after);
            return new Outcome(
                    new Evidence(
                            "",
                            Evidence.Source.OBSERVED,
                            "",
                            tool.displayName() + " " + String.join(" ", task),
                            AdeEvidenceRecorder.key(folder),
                            false,
                            code,
                            passed,
                            failed,
                            skipped,
                            classes,
                            at,
                            moved,
                            startedAt,
                            System.currentTimeMillis(),
                            false,
                            0,
                            result),
                    null);
        } finally {
            build.shutdown();
        }
    }

    /** The tests the reports in {@code runIn} name: the scratch worktree is new, so every report is this run's. */
    private static List<ParsedTest> reportTests(BuildTool tool, Path runIn) {
        List<Path> dirs = tool == BuildTool.MAVEN
                ? JvmReportDirs.reportDirs(tool, runIn, PomBuildConfig.read(runIn))
                : JvmReportDirs.reportDirs(tool, runIn);
        TestResultParser parser = TestResultParsers.forTool(tool);
        List<ParsedTest> out = new ArrayList<>();
        for (Path report : TestRunTracker.reportFiles(tool, runIn, dirs)) {
            ParsedSuite suite = parser.parseReportFile(report);
            if (suite != null) {
                out.addAll(suite.tests());
            }
        }
        return out;
    }

    /** The folder's build tool when it runs one test class here: Maven or Gradle, as Settings allow. */
    static @Nullable BuildTool toolIn(Path folder, Settings s) {
        for (BuildTool tool : List.of(BuildTool.MAVEN, BuildTool.GRADLE)) {
            if (!tool.enabledIn(s)) {
                continue;
            }
            for (String marker : tool.markers()) {
                if (Files.isRegularFile(folder.resolve(marker))) {
                    return tool;
                }
            }
        }
        return null;
    }

    /** Folders a test's source is never in. */
    private static final Set<String> SKIPPED =
            Set.of(".git", "target", "build", "out", "node_modules", ".gradle", ".idea", ".mvn");

    /** How deep the walk for a test's source looks. */
    private static final int DEPTH = 14;

    /**
     * The source files of test class {@code testClass} under {@code folder}, in a test source folder (a path with a
     * {@code test} folder in it): {@code ParserTest.java} (or {@code .kt}, {@code .groovy}, {@code .scala}) for a
     * simple name, {@code com/x/ParserTest.java} at its package's path for a qualified one. One, normally.
     */
    static List<Path> testSources(Path folder, String testClass) {
        String name = testClass.strip();
        int dot = name.lastIndexOf('.');
        String simple = dot < 0 ? name : name.substring(dot + 1);
        String packagePath = dot < 0 ? "" : name.substring(0, dot).replace('.', '/') + "/";
        List<Path> found = new ArrayList<>();
        if (simple.isEmpty()) {
            return found;
        }
        // A folder that is itself a link is walked where it leads (a walk does not go into a link it starts at), its
        // files still named under the folder.
        Path start;
        try {
            start = Files.isSymbolicLink(folder) ? folder.toRealPath() : folder;
        } catch (IOException e) {
            return found;
        }
        Path walkedFrom = start;
        try {
            Files.walkFileTree(start, Set.of(), DEPTH, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                    Path fileName = dir.getFileName();
                    return !dir.equals(walkedFrom) && fileName != null && SKIPPED.contains(fileName.toString())
                            ? FileVisitResult.SKIP_SUBTREE
                            : FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path walked, BasicFileAttributes attrs) {
                    Path file = folder.resolve(walkedFrom.relativize(walked).toString());
                    String fileName = String.valueOf(file.getFileName());
                    int ext = fileName.lastIndexOf('.');
                    if (ext > 0
                            && fileName.substring(0, ext).equals(simple)
                            && Set.of(".java", ".kt", ".groovy", ".scala").contains(fileName.substring(ext))) {
                        String rel = folder.relativize(file).toString().replace('\\', '/');
                        boolean inTests = ("/" + rel).contains("/test/") || ("/" + rel).contains("/tests/");
                        if (inTests && rel.endsWith(packagePath + fileName)) {
                            found.add(file);
                        }
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException e) {
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            LOG.log(Level.FINE, "fail-before walk", e);
        }
        return found;
    }

    private static void deleteQuietly(Path dir) {
        if (!Files.exists(dir)) {
            return;
        }
        try {
            Files.walkFileTree(dir, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    Files.deleteIfExists(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path d, @Nullable IOException e) throws IOException {
                    Files.deleteIfExists(d);
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            LOG.log(Level.FINE, "fail-before cleanup", e);
        }
    }
}
