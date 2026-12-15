package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

import javafx.application.Platform;

import com.editora.build.BuildTool;
import com.editora.build.SpringBoot;
import com.editora.config.RunConfiguration;
import com.editora.dap.DapManager;
import com.editora.editor.EditorBuffer;
import com.editora.maven.MavenClasspath;
import com.editora.maven.MavenClasspathResolver;
import com.editora.perf.Looked;
import com.editora.run.JavaLaunchInfo;
import com.editora.run.JavaMainClass;
import com.editora.run.StackTraceLinks;
import com.editora.terminal.ProgramRun;
import com.editora.toolchain.JdkToolchain;
import org.jspecify.annotations.Nullable;

/**
 * What {@link RunCoordinator} needs from a window, resolved from {@link MainController} when called. It
 * lived inside {@code MainController} as an anonymous class; it is a file of its own only because of that
 * file's size (see {@link WindowCommandHost}).
 */
final class RunOpsHost implements RunCoordinator.Ops {

    private final MainController mc;

    RunOpsHost(MainController mc) {
        this.mc = mc;
    }

    @Override
    public void openToolWindow() {
        mc.toolWindows.open(mc.runToolWindow);
    }

    @Override
    public void deployThen(
            String name, DeploymentCoordinator.Console console, Consumer<DeploymentCoordinator.Deployed> then) {
        mc.deployments.deployThen(name, console, then);
    }

    @Override
    public void cancelDeploy() {
        mc.deployments.cancel();
    }

    @Override
    public void attachJavaDebugger(@Nullable Path anchor, int port, Runnable stopOwner) {
        if (anchor != null) mc.debugCoordinator.attach.attachToPort(anchor, "localhost", port, stopOwner);
    }

    @Override
    public ProgramRun runInTerminal(
            @Nullable String title,
            @Nullable Path dir,
            List<String> command,
            Map<String, String> env,
            IntConsumer onExit)
            throws IOException {
        return mc.terminalCoordinator.runProgram(title != null ? title : "", dir, command, env, onExit);
    }

    @Override
    public void springBootStarted(java.nio.file.Path project, long pid) {
        mc.springBoot.appStarted(project, pid);
    }

    @Override
    public void springBootPort(long pid, int port) {
        mc.springBoot.appPort(pid, port);
    }

    @Override
    public void springBootStopped(long pid) {
        mc.springBoot.appStopped(pid);
    }

    @Override
    public void onRunStateChanged() {
        mc.runConfigurations.updateRunConfigButtons();
        mc.updateRunButton();
    }

    @Override
    public void editConfiguration(String name) {
        mc.runConfigurations.runConfigEditor.accept(name);
    }

    @Override
    public void saveThen(EditorBuffer buffer, Consumer<Boolean> then) {
        mc.fileWorkflows.saveThen(buffer, then); // the write off the FX thread, no nested wait (PERF-01)
    }

    @Override
    public String programArgs(java.nio.file.@Nullable Path path) {
        return mc.programArgsFor(path);
    }

    @Override
    public void setProgramArgs(Path path, String args) {
        mc.config.getWorkspaceState().getProgramArgs().put(path.toString(), args);
        mc.config.save();
    }

    @Override
    public void openLink(StackTraceLinks.Link link) {
        mc.testNavigation.openRunLink(link);
    }

    @Override
    public void openUrl(String url) {
        mc.openExternalUrl(url);
    }

    @Override
    public java.nio.file.@Nullable Path javaProjectRoot(Path file) {
        return JavaProjectRoot.find(file);
    }

    @Override
    public String pythonInterpreterChoice() {
        return mc.config.getWorkspaceState().getPythonInterpreter();
    }

    @Override
    public boolean runPythonTestFile(Path file, String text) {
        return mc.testNavigation.runPythonTestFile(file, text);
    }

    @Override
    public boolean runNodeTestFile(Path file, List<String> nodeFlags) {
        return mc.testNavigation.runNodeTestFile(file, nodeFlags);
    }

    @Override
    public boolean runToolTests(ToolTestRunner.Spec spec) {
        return mc.testNavigation.runToolTests(spec);
    }

    @Override
    public boolean runNodeTestFile(Path file) {
        return mc.testNavigation.runNodeTestFile(file);
    }

    @Override
    public java.nio.file.@Nullable Path projectRoot() {
        return mc.windowProjectRoot();
    }

    @Override
    public boolean javaLaunchAvailable() {
        // Resolving a project main class + classpath rides jdtls's java-debug bundle (the same gate as
        // Java debugging). PR4 adds a build-tool fallback so Run works without it.
        return mc.debugCoordinator.debugEffectiveFor("java");
    }

    @Override
    public List<RunConfiguration> runConfigurations() {
        return mc.runConfigurations.savedConfigs(); // none in the No Project window: the gutter ▶ runs plain
    }

    @Override
    public String selectedRunConfigName() {
        return mc.config.getWorkspaceState().getSelectedRunConfig();
    }

    @Override
    public void resolveJavaMainClasses(Path routingFile, Consumer<List<JavaMainClass>> cb) {
        // The routing file may be a background tab whose server start was deferred, or one whose server root is
        // still being looked for; open it first or jdtls has never seen it and answers "no language server for file".
        mc.lspCoordinator.whenManaged(
                routingFile,
                () -> mc.dapManager.resolveMainClasses(
                        routingFile,
                        opts -> cb.accept(opts.stream()
                                .map(o -> new JavaMainClass(
                                        Objects.requireNonNullElse(o.mainClass(), ""), o.projectName(), o.filePath()))
                                .toList())));
    }

    @Override
    public void resolveJavaLaunch(Path routingFile, JavaMainClass main, Consumer<JavaLaunchInfo> cb) {
        mc.lspCoordinator.whenManaged( // see resolveJavaMainClasses
                routingFile,
                () -> mc.dapManager.resolveLaunch(
                        routingFile,
                        new DapManager.MainClassOption(main.fqn(), main.projectName(), main.filePath()),
                        r -> cb.accept(new JavaLaunchInfo(
                                r.javaExec(), r.modulePaths(), r.classPaths(), r.error(), r.enablePreview()))));
    }

    @Override
    public boolean mavenProjectAt(Path root) {
        return root != null && buildFiles(root)[0];
    }

    @Override
    public boolean gradleProjectAt(Path root) {
        return root != null && buildFiles(root)[1];
    }

    /**
     * Whether a folder holds a pom ({@code [0]}) and Gradle build files ({@code [1]}), as last looked. A launch's
     * plan looks off the FX thread; an FX command that needs a folder no look has filled waits for one first
     * ({@code Looked.allKnown}), so the FX thread answers from memory (PERF-01, Pauta 6.2.0).
     */
    private static final Looked<Path, boolean[]> BUILD_FILES =
            new Looked<>("RunOpsHost.buildFiles", RunOpsHost::buildFilesNow);

    /** Whether {@code root} holds a pom, as last looked ({@link #buildFiles}). */
    static boolean isMavenProject(Path root) {
        return buildFiles(root)[0];
    }

    static boolean[] buildFiles(Path root) {
        boolean[] known = BUILD_FILES.get(root);
        return known != null ? known : new boolean[2];
    }

    private static boolean[] buildFilesNow(Path root) {
        boolean gradle = false;
        for (String m : List.of("build.gradle", "build.gradle.kts", "settings.gradle", "settings.gradle.kts")) {
            if (Files.isRegularFile(root.resolve(m))) {
                gradle = true;
                break;
            }
        }
        return new boolean[] {Files.isRegularFile(root.resolve("pom.xml")), gradle};
    }

    @Override
    public void resolveMavenClasspath(Path root, Consumer<List<String>> cb) {
        resolveMavenClasspath(root, "", List.of("mvn"), MavenClasspath.Scope.RUNTIME, cb);
    }

    @Override
    public void resolveMavenClasspath(
            Path root, String jdkHome, List<String> executable, MavenClasspath.Scope scope, Consumer<List<String>> cb) {
        Thread.ofVirtual().name("editora-maven-cp").start(() -> {
            List<String> result = MavenClasspathResolver.resolve(root, jdkHome, executable, scope);
            // what the launch asks next on the FX thread, looked at here (PERF-01, Pauta 6.2.0)
            JdkToolchain.isGone(jdkHome);
            JdkToolchain.inheritedJavaExecutable(System.getenv());
            Platform.runLater(() -> cb.accept(result));
        });
    }

    @Override
    public void warmBuildExecutable(BuildTool tool, Path root) {
        for (BuildCoordinator c : mc.buildCoordinators) {
            if (c.tool() == tool) {
                c.warmTrustedExecutable(root, mc.projectRoot());
            }
        }
    }

    @Override
    public void buildExecutableFacts(BuildTool tool, Path root) {
        buildExecutableFacts(mc, tool, root);
    }

    /** {@link BuildCoordinator#trustFacts} of {@code tool}'s coordinator: what its trusted executable asks. */
    static void buildExecutableFacts(MainController mc, BuildTool tool, Path root) {
        for (BuildCoordinator c : mc.buildCoordinators) {
            if (c.tool() == tool) {
                c.trustFacts(root);
            }
        }
    }

    @Override
    public @Nullable List<String> buildExecutable(BuildTool tool, java.nio.file.@Nullable Path root) {
        return mc.buildExecutableFor(tool, root);
    }

    @Override
    public boolean trustBuild(Path root, List<String> items) {
        return DebugOpsHost.trustBuild(mc, root, items);
    }

    @Override
    public List<String> mavenToggleArgs() {
        return mc.buildCoordinators.stream()
                .filter(c -> c.tool() == BuildTool.MAVEN)
                .findFirst()
                .map(BuildCoordinator::activeToggleArgs)
                .orElse(List.of());
    }

    @Override
    public void runGradleRunTask(Path root) {
        // The build script is read off the FX thread (PERF-01, Pauta 6.2.0): bootRun for Spring Boot.
        DebugPlanning.offFx(
                "gradle-run-task", () -> SpringBoot.gradleRunTask(SpringBoot.readGradleBuildFile(root)), a -> {
                    String task = a.value();
                    for (BuildCoordinator c : mc.buildCoordinators) {
                        if (task != null && c.tool() == BuildTool.GRADLE && c.isEnabled() && c.isDetected()) {
                            c.runTask(List.of(task), List.of());
                            return;
                        }
                    }
                });
    }

    @Override
    public boolean runHttpFile(EditorBuffer buffer) {
        mc.httpClient.runFile(); // the active buffer — the one "Run File" was asked for
        return true;
    }

    @Override
    public boolean runBuildTask(BuildTool tool, java.nio.file.@Nullable Path root, List<String> taskArgs) {
        for (BuildCoordinator c : mc.buildCoordinators) {
            if (c.tool() == tool && c.isEnabled()) {
                c.runTaskAt(root, taskArgs, List.of());
                return true;
            }
        }
        return false;
    }
}
