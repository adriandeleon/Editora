package com.editora.ui;

import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.editora.build.BuildTool;
import com.editora.build.BuildTrust;
import com.editora.config.ConfigManager;
import com.editora.config.Settings;
import com.editora.editor.EditorBuffer;
import com.editora.test.CoverageRuns;
import com.editora.testkit.Await;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Run Tests with Coverage as the command runs it: the detected build tool is started with the task {@link
 * CoverageRuns} gives it (Gradle's init script written first, in Editora's config folder), and the status line says
 * why nothing ran when coverage marks are off, no build tool was found, or the tool has no way to measure coverage
 * without project changes. The build tool is a script that writes down what it was given.
 */
@Tag("fx")
@DisabledOnOs(OS.WINDOWS) // the stand-in build tool is a POSIX sh script
class RunTestsWithCoverageFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @TempDir
    Path dir;

    private ConfigManager config;
    private final List<String> statuses = new CopyOnWriteArrayList<>();
    private final List<BuildCoordinator> coordinators = new ArrayList<>();
    private EditorBuffer active;

    /** The build coordinators' host: the same settings the command reads. */
    private final class BuildHost extends CoordinatorHostStub {
        @Override
        public Settings settings() {
            return config.getSettings();
        }

        @Override
        public void setStatus(String message) {
            statuses.add(message);
        }
    }

    private static final class BuildOps implements BuildCoordinator.Ops {
        private final Path root;

        BuildOps(Path root) {
            this.root = root;
        }

        @Override
        public Path projectRoot() {
            return root;
        }

        @Override
        public void openTasks() {}

        @Override
        public void openConsole() {}

        @Override
        public void setToolWindowsAvailable(boolean available) {}

        @Override
        public boolean isTrusted(Path root) {
            return true;
        }

        @Override
        public boolean confirmTrust(Path root, BuildTrust.Summary summary) {
            return true;
        }

        @Override
        public void trust(Path root) {}
    }

    /** The command's host: only what Run Tests with Coverage asks of the window. */
    private TestNavigationCoordinator coordinator() {
        TestNavigationCoordinator.Host host = (TestNavigationCoordinator.Host) Proxy.newProxyInstance(
                TestNavigationCoordinator.Host.class.getClassLoader(),
                new Class<?>[] {TestNavigationCoordinator.Host.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "config" -> config;
                    case "buildCoordinators" -> List.copyOf(coordinators);
                    case "activeBuffer" -> active;
                    case "setStatus" -> {
                        statuses.add((String) args[0]);
                        yield null;
                    }
                    case "toString" -> "coverage-test host";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        return new TestNavigationCoordinator(host);
    }

    /** A detected {@code tool} in {@code project} whose command records its arguments, one per line. */
    private Path recordingTool(BuildTool tool, Path project, String marker) throws Exception {
        Files.createDirectories(project);
        Files.writeString(project.resolve(marker), "");
        Path record = project.resolve("args.txt");
        Path script = project.resolve("fake-" + tool.name().toLowerCase(java.util.Locale.ROOT) + ".sh");
        Files.writeString(
                script,
                "#!/bin/sh\nfor a in \"$@\"; do echo \"$a\"; done > '" + record + ".part' && mv '" + record + ".part' '"
                        + record + "'\n");
        Files.setPosixFilePermissions(script, PosixFilePermissions.fromString("rwxr-xr-x"));
        Settings s = config.getSettings();
        switch (tool) {
            case MAVEN -> {
                s.setMavenSupport(true);
                s.setMavenCommand(script.toString());
            }
            case GRADLE -> {
                s.setGradleSupport(true);
                s.setGradleCommand(script.toString());
            }
            case CARGO -> {
                s.setCargoSupport(true);
                s.setCargoCommand(script.toString());
            }
            default -> throw new IllegalArgumentException(tool.name());
        }
        BuildCoordinator c = new BuildCoordinator(tool, new BuildHost(), new BuildOps(project), new BuildOutput());
        FxTestSupport.runOnFx(c::refresh);
        Await.until(c::isDetected, tool.displayName() + " detected");
        coordinators.add(c);
        return record;
    }

    private void setUp(boolean coverage) throws Exception {
        config = new ConfigManager(dir.resolve("config"));
        config.getSettings().setCoverage(coverage);
    }

    private List<String> awaitArgs(Path record) throws Exception {
        Await.until(() -> Files.isRegularFile(record), "the build tool to run"); // moved in whole, once written
        return Files.readAllLines(record);
    }

    @Test
    void mavenRunsItsTestsUnderJaCoCoNamedInFull() throws Exception {
        setUp(true);
        Path record = recordingTool(BuildTool.MAVEN, dir.resolve("app"), "pom.xml");
        TestNavigationCoordinator nav = coordinator();

        FxTestSupport.runOnFx(nav::runTestsWithCoverage);

        assertEquals(CoverageRuns.taskArgs(BuildTool.MAVEN, null), awaitArgs(record));
        assertTrue(statuses.contains(tr("status.coverage.running")), statuses.toString());
    }

    /**
     * Release review RUN-10: coverage looked for the new report only when Test Results took the run, so with it off
     * (or in Simple UI, or busy) Run Tests with Coverage showed the old report, or none.
     */
    @Test
    void theEndOfARunTestResultsDidNotTakeIsToldToo() throws Exception {
        setUp(true);
        Path record = recordingTool(BuildTool.MAVEN, dir.resolve("app"), "pom.xml");
        java.util.concurrent.atomic.AtomicInteger ended = new java.util.concurrent.atomic.AtomicInteger();
        BuildCoordinator maven = coordinators.get(0);
        FxTestSupport.runOnFx(() -> maven.setUnclaimedTestRunEnd(ended::incrementAndGet));
        TestNavigationCoordinator nav = coordinator();

        FxTestSupport.runOnFx(nav::runTestsWithCoverage); // no Test Results hook here: nobody takes the run
        awaitArgs(record);
        Await.until(() -> ended.get() == 1, "the run's end told, so coverage reads the new report");
    }

    @Test
    void gradleGetsTheInitScriptWrittenFirst() throws Exception {
        setUp(true);
        Path record = recordingTool(BuildTool.GRADLE, dir.resolve("lib"), "build.gradle");
        TestNavigationCoordinator nav = coordinator();

        FxTestSupport.runOnFx(nav::runTestsWithCoverage);

        Path script = config.getConfigDir().resolve("coverage").resolve(CoverageRuns.GRADLE_INIT_NAME);
        assertEquals(List.of("--init-script", script.toString(), "test"), awaitArgs(record));
        assertEquals(CoverageRuns.GRADLE_INIT_SCRIPT, Files.readString(script));
    }

    @Test
    void theStatusSaysWhyNothingRan() throws Exception {
        setUp(false);
        TestNavigationCoordinator nav = coordinator();
        FxTestSupport.runOnFx(nav::runTestsWithCoverage);
        assertEquals(tr("status.coverage.offForRun"), statuses.getLast());

        config.getSettings().setCoverage(true);
        FxTestSupport.runOnFx(nav::runTestsWithCoverage);
        assertEquals(tr("status.testrunner.noBuildTool"), statuses.getLast(), "no build tool at all");

        active = FxTestSupport.callOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setPath(dir.resolve("test_app.py"));
            return b;
        });
        FxTestSupport.runOnFx(nav::runTestsWithCoverage);
        assertEquals(tr("status.coverage.python"), statuses.getLast(), "a Python file is pointed at coverage.py");

        Path record = recordingTool(BuildTool.CARGO, dir.resolve("crate"), "Cargo.toml");
        FxTestSupport.runOnFx(nav::runTestsWithCoverage);
        assertEquals(tr("status.coverage.unsupportedTool", BuildTool.CARGO.displayName()), statuses.getLast());
        assertFalse(Files.exists(record), "Cargo was not started");
        FxTestSupport.runOnFx(active::dispose);
    }
}
