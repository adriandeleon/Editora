package com.editora.ui;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import javafx.application.Platform;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.TreeView;
import javafx.scene.layout.VBox;

import com.editora.build.BuildTool;
import com.editora.build.BuildTrust;
import com.editora.config.ProjectSettings;
import com.editora.config.Settings;
import com.editora.editor.EditorBuffer;
import com.editora.i18n.Messages;
import com.editora.perf.BlockingSites;
import com.editora.testkit.Await;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Characterization tests for {@link BuildCoordinator}, exercised against a fake {@link CoordinatorHost}
 * (via {@link CoordinatorHostStub}) plus a fake {@link BuildCoordinator.Ops}. Pins the Settings/Simple-Mode
 * gating, the async marker-file detection (a real temp {@code pom.xml}/{@code package.json} on disk, polled
 * after {@link BuildCoordinator#refresh()}), the malformed-file distinction, disabled/unavailable command
 * reporting, and that a launch attempt actually reaches {@code BuildService} (a deliberately bogus command so
 * it fails fast on {@code ProcessBuilder.start()} instead of spawning a real build). Covers both the Maven and
 * npm {@link BuildTool}s on the same generic coordinator.
 */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class BuildCoordinatorFxTest {

    @BeforeAll
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static final class FakeHost extends CoordinatorHostStub {
        final Settings settings = new Settings();
        boolean simpleMode = false;
        String lastStatus;

        @Override
        public Settings settings() {
            return settings;
        }

        @Override
        public boolean simpleModeActive() {
            return simpleMode;
        }

        /** The window's project scope; none unless a test opens a project with a settings file. */
        ProjectScope scope = ProjectScope.NONE;

        @Override
        public ProjectScope projectScope() {
            return scope;
        }

        final List<String> statuses = new ArrayList<>();

        @Override
        public void setStatus(String message) {
            lastStatus = message;
            statuses.add(message);
        }

        /** The file whose project drives detection, when a test needs one below the project root. */
        EditorBuffer active;

        @Override
        public EditorBuffer activeBuffer() {
            return active;
        }

        /** The text prompt's answer (null: the prompt is left open), and what it was asked with. */
        String promptReply;

        String promptLabel;
        String promptInitial;

        @Override
        public void promptText(String title, String label, String initial, Consumer<String> onAccept) {
            promptLabel = label;
            promptInitial = initial;
            if (promptReply != null) {
                onAccept.accept(promptReply);
            }
        }
    }

    private static final class FakeOps implements BuildCoordinator.Ops {
        Path projectRoot;
        int openTasksCount;
        int openConsoleCount;
        int toolbarVisibleCount;
        boolean lastVisible;

        /** Workspace trust: the answer the fake prompt gives, and what it was asked about. */
        boolean trusted;

        boolean promptAnswer;
        int promptCount;
        Path promptedRoot;
        Path promptedWrapper;
        int trustCount;

        @Override
        public Path projectRoot() {
            return projectRoot;
        }

        @Override
        public boolean isTrusted(Path root) {
            return trusted;
        }

        BuildTrust.Summary promptedSummary;
        Path opened;

        @Override
        public void openFile(Path file) {
            opened = file;
        }

        @Override
        public boolean confirmTrust(Path root, BuildTrust.Summary summary) {
            promptCount++;
            promptedRoot = root;
            promptedWrapper = summary.wrapper();
            promptedSummary = summary;
            return promptAnswer;
        }

        @Override
        public void trust(Path root) {
            trustCount++;
            trusted = true;
        }

        @Override
        public void openTasks() {
            openTasksCount++;
        }

        @Override
        public void openConsole() {
            openConsoleCount++;
        }

        @Override
        public void setToolWindowsAvailable(boolean available) {
            toolbarVisibleCount++;
            lastVisible = available;
        }

        /** The project's remembered custom strings, newest first, and what was remembered since. */
        List<String> customHistory = List.of();

        final List<String> remembered = new ArrayList<>();

        @Override
        public List<String> customHistory(String toolId) {
            return customHistory;
        }

        @Override
        public void rememberCustom(String toolId, String text) {
            remembered.add(text);
        }
    }

    /** A fresh shared console for each coordinator under test (the panel content isn't asserted here). */
    private static BuildCoordinator coordinator(BuildTool tool, FakeHost host, BuildCoordinator.Ops ops) {
        BuildCoordinator c = new BuildCoordinator(tool, host, ops, new BuildOutput());
        // The plan (wrapper, trust summary) looked up in place: these tests read what the gate asked as soon as
        // the command returns. ProcessesOffFxThreadFxTest drives the real planner thread.
        c.planner = Runnable::run;
        return c;
    }

    private static final String VALID_POM = """
            <project>
              <groupId>com.example</groupId>
              <artifactId>demo-app</artifactId>
              <version>1.0.0</version>
              <build>
                <plugins>
                  <plugin>
                    <groupId>org.apache.maven.plugins</groupId>
                    <artifactId>maven-compiler-plugin</artifactId>
                    <executions>
                      <execution>
                        <id>default-compile</id>
                        <phase>compile</phase>
                        <goals><goal>compile</goal></goals>
                      </execution>
                    </executions>
                  </plugin>
                </plugins>
              </build>
              <profiles>
                <profile>
                  <id>dist</id>
                </profile>
              </profiles>
            </project>
            """;

    private static final String MALFORMED_POM = "<project><groupId>oops</groupId>";

    private static final String VALID_PACKAGE_JSON =
            "{ \"name\": \"demo-web\", \"scripts\": { \"build\": \"tsc\", \"test\": \"vitest\" } }";

    private static final String MALFORMED_PACKAGE_JSON = "{ not json";

    private static String disp(BuildTool tool) {
        return tool.displayName();
    }

    @Test
    void isEnabledTracksSettingAndSimpleMode() {
        FakeHost host = new FakeHost();
        BuildCoordinator c = coordinator(BuildTool.MAVEN, host, new FakeOps());
        host.settings.setMavenSupport(true);
        assertTrue(c.isEnabled());
        host.simpleMode = true;
        assertFalse(c.isEnabled(), "suppressed in Simple UI mode");
        host.simpleMode = false;
        host.settings.setMavenSupport(false);
        assertFalse(c.isEnabled());
    }

    @Test
    void refreshWhenDisabledClearsDetectionWithoutTouchingDisk(@TempDir Path dir) throws Exception {
        FakeHost host = new FakeHost();
        host.settings.setMavenSupport(false);
        FakeOps ops = new FakeOps();
        ops.projectRoot = dir;
        Files.writeString(dir.resolve("pom.xml"), VALID_POM);
        BuildCoordinator c = coordinator(BuildTool.MAVEN, host, ops);

        FxTestSupport.runOnFx(c::refresh);
        assertFalse(c.isDetected(), "disabled → never even looks for a marker file");
        assertEquals(1, ops.toolbarVisibleCount);
        assertFalse(ops.lastVisible);
    }

    @Test
    void refreshFindsAndParsesARealPomXml(@TempDir Path dir) throws Exception {
        FakeHost host = new FakeHost();
        host.settings.setMavenSupport(true);
        FakeOps ops = new FakeOps();
        ops.projectRoot = dir;
        Files.writeString(dir.resolve("pom.xml"), VALID_POM);
        BuildCoordinator c = coordinator(BuildTool.MAVEN, host, ops);

        FxTestSupport.runOnFx(c::refresh);
        waitUntil(c::isDetected, "pom.xml detection");

        assertEquals("demo-app", c.detectedLabel());
        assertTrue(ops.lastVisible, "toolbar button shown once a pom.xml resolves");
    }

    @Test
    void refreshFindsAndParsesARealPackageJson(@TempDir Path dir) throws Exception {
        FakeHost host = new FakeHost();
        host.settings.setNpmSupport(true);
        FakeOps ops = new FakeOps();
        ops.projectRoot = dir;
        Files.writeString(dir.resolve("package.json"), VALID_PACKAGE_JSON);
        BuildCoordinator c = coordinator(BuildTool.NPM, host, ops);

        FxTestSupport.runOnFx(c::refresh);
        waitUntil(c::isDetected, "package.json detection");

        assertEquals("demo-web", c.detectedLabel(), "npm label is the package name");
        assertTrue(ops.lastVisible, "toolbar button shown once a package.json resolves");
    }

    @Test
    void refreshWithNoMarkerLeavesTheToolbarButtonHidden(@TempDir Path dir) throws Exception {
        FakeHost host = new FakeHost();
        host.settings.setMavenSupport(true);
        FakeOps ops = new FakeOps();
        ops.projectRoot = dir; // empty — no pom.xml anywhere in this ancestry
        BuildCoordinator c = coordinator(BuildTool.MAVEN, host, ops);

        FxTestSupport.runOnFx(c::refresh);
        detectionsDone(); // the (short-lived) detect thread has run and posted its answer, though nothing flips true
        assertFalse(FxTestSupport.callOnFx(c::isDetected));
        assertNull(FxTestSupport.callOnFx(c::detectedLabel));
    }

    @Test
    void malformedPomIsTrackedDistinctlyFromNoMarker(@TempDir Path dir) throws Exception {
        FakeHost host = new FakeHost();
        host.settings.setMavenSupport(true);
        FakeOps ops = new FakeOps();
        ops.projectRoot = dir;
        Files.writeString(dir.resolve("pom.xml"), MALFORMED_POM);
        BuildCoordinator c = coordinator(BuildTool.MAVEN, host, ops);

        FxTestSupport.runOnFx(c::refresh);
        waitUntil(c::isDetected, "malformed pom.xml is still 'found'");
        assertNull(c.detectedLabel(), "but never parses to a model");

        FxTestSupport.runOnFx(() -> c.showActionsPopup());
        // It says where the file is broken: the parser's message after the tool's name.
        String prefix = tr("status.build.malformedAt", "pom.xml", "");
        assertTrue(host.lastStatus.startsWith(prefix) && host.lastStatus.length() > prefix.length(), host.lastStatus);
    }

    @Test
    void malformedPackageJsonIsTrackedDistinctlyFromNoMarker(@TempDir Path dir) throws Exception {
        FakeHost host = new FakeHost();
        host.settings.setNpmSupport(true);
        FakeOps ops = new FakeOps();
        ops.projectRoot = dir;
        Files.writeString(dir.resolve("package.json"), MALFORMED_PACKAGE_JSON);
        BuildCoordinator c = coordinator(BuildTool.NPM, host, ops);

        FxTestSupport.runOnFx(c::refresh);
        waitUntil(c::isDetected, "malformed package.json is still 'found'");
        assertNull(c.detectedLabel());

        FxTestSupport.runOnFx(() -> c.showActionsPopup());
        // It says where the file is broken: the parser's message after the tool's name.
        String prefix = tr("status.build.malformedAt", "package.json", "");
        assertTrue(host.lastStatus.startsWith(prefix) && host.lastStatus.length() > prefix.length(), host.lastStatus);
    }

    @Test
    void disabledCommandsReportAndNeverOpenTheConsole() throws Exception {
        FakeHost host = new FakeHost();
        host.settings.setMavenSupport(false);
        FakeOps ops = new FakeOps();
        BuildCoordinator c = coordinator(BuildTool.MAVEN, host, ops);
        String disabled = tr("status.build.disabled", disp(BuildTool.MAVEN));

        FxTestSupport.runOnFx(() -> {
            c.showActionsPopup();
            assertEquals(disabled, host.lastStatus);

            c.runTask(List.of("clean"), List.of());
            assertEquals(disabled, host.lastStatus);

            c.runCustom();
            assertEquals(disabled, host.lastStatus);
        });
        assertEquals(0, ops.openConsoleCount, "disabled → a run never opens the console");
    }

    @Test
    void showActionsPopupWithNoMarkerReportsNotDetected() throws Exception {
        FakeHost host = new FakeHost();
        host.settings.setMavenSupport(true);
        BuildCoordinator c = coordinator(BuildTool.MAVEN, host, new FakeOps());

        FxTestSupport.runOnFx(() -> c.showActionsPopup());
        assertEquals(tr("status.build.notDetected", disp(BuildTool.MAVEN)), host.lastStatus);
    }

    @Test
    void rerunLastWithNothingPreviousReportsNoRerun() throws Exception {
        FakeHost host = new FakeHost();
        host.settings.setMavenSupport(true);
        BuildCoordinator c = coordinator(BuildTool.MAVEN, host, new FakeOps());

        FxTestSupport.runOnFx(c::rerunLast);
        assertEquals(tr("status.build.noRerun", disp(BuildTool.MAVEN)), host.lastStatus);
    }

    @Test
    void runTaskWithABogusCommandOpensTheConsoleAndReportsFailureFast(@TempDir Path dir) throws Exception {
        FakeHost host = new FakeHost();
        host.settings.setMavenSupport(true);
        host.settings.setMavenCommand("editora-test-nonexistent-maven-binary-zzz");
        FakeOps ops = new FakeOps();
        ops.trusted = true; // a Maven folder is gated on its first build
        ops.projectRoot = dir;
        Files.writeString(dir.resolve("pom.xml"), VALID_POM);
        BuildCoordinator c = coordinator(BuildTool.MAVEN, host, ops);

        FxTestSupport.runOnFx(c::refresh);
        waitUntil(() -> c.isDetected() && c.detectedLabel() != null, "valid pom.xml parses");

        // No mvnw wrapper on disk, so the bogus override command is what actually gets launched — and
        // ProcessBuilder.start() throws synchronously (no such executable), so this never spawns a real
        // process or blocks on a build.
        FxTestSupport.runOnFx(() -> c.runTask(List.of("compile"), List.of()));

        assertEquals(1, ops.openConsoleCount, "a run attempt opens the console even though it fails");
        String failedPrefix = tr("status.build.failed", disp(BuildTool.MAVEN), "");
        // The start is off the FX thread (PERF-01): its failure is reported back on it.
        waitUntil(
                () -> host.lastStatus != null && host.lastStatus.startsWith(failedPrefix),
                "reports the launch failure: " + host.lastStatus);
    }

    @Test
    void reapplyVisibilityUsesCachedDetectionWithoutReDetecting(@TempDir Path dir) throws Exception {
        FakeHost host = new FakeHost();
        host.settings.setMavenSupport(true);
        FakeOps ops = new FakeOps();
        ops.projectRoot = dir;
        Files.writeString(dir.resolve("pom.xml"), VALID_POM);
        BuildCoordinator c = coordinator(BuildTool.MAVEN, host, ops);

        FxTestSupport.runOnFx(c::refresh);
        waitUntil(c::isDetected, "pom.xml detected once");

        // Simulate entering Simple Mode: isEnabled() flips false, but nothing on disk changed.
        host.simpleMode = true;
        FxTestSupport.runOnFx(c::reapplyVisibility);
        assertFalse(ops.lastVisible, "Simple Mode hides the button even though a pom.xml is still cached");

        host.simpleMode = false;
        FxTestSupport.runOnFx(c::reapplyVisibility);
        assertTrue(ops.lastVisible, "leaving Simple Mode re-shows it from the cached detection, no re-detect");
    }

    // --- workspace trust (#412) ---------------------------------------------------------------------

    /** Writes an executable {@code mvnw} beside the pom, i.e. a repo-supplied script the build would run. */
    private static void writeMavenWrapper(Path dir) throws Exception {
        boolean windows =
                System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
        Path f = Files.writeString(dir.resolve(windows ? "mvnw.cmd" : "mvnw"), "#!/bin/sh\nexit 0\n");
        if (!windows) {
            f.toFile().setExecutable(true);
        }
    }

    /** A detected Maven coordinator over {@code dir}, with a wrapper on disk. */
    private static BuildCoordinator detectedWithWrapper(FakeHost host, FakeOps ops, Path dir) throws Exception {
        host.settings.setMavenSupport(true);
        ops.projectRoot = dir;
        Files.writeString(dir.resolve("pom.xml"), VALID_POM);
        writeMavenWrapper(dir);
        BuildCoordinator c = coordinator(BuildTool.MAVEN, host, ops);
        FxTestSupport.runOnFx(c::refresh);
        waitUntil(() -> c.isDetected() && c.detectedLabel() != null, "pom.xml parses");
        return c;
    }

    /**
     * A Maven root with no wrapper is gated too: the pom's plugins run on the user's own
     * {@code mvn} just the same, so the first build asks once, listing them, and remembers the project root.
     */
    @Test
    void aMavenRootWithNoWrapperAsksOnceListingThePomsPlugins(@TempDir Path dir) throws Exception {
        FakeHost host = new FakeHost();
        host.settings.setMavenSupport(true);
        host.settings.setMavenCommand("editora-test-nonexistent-maven-binary-zzz");
        FakeOps ops = new FakeOps();
        ops.projectRoot = dir;
        ops.promptAnswer = true;
        Files.writeString(dir.resolve("pom.xml"), VALID_POM); // no mvnw
        BuildCoordinator c = coordinator(BuildTool.MAVEN, host, ops);

        FxTestSupport.runOnFx(c::refresh);
        waitUntil(() -> c.isDetected() && c.detectedLabel() != null, "pom.xml parses");
        FxTestSupport.runOnFx(() -> c.runTask(List.of("compile"), List.of()));

        assertEquals(1, ops.promptCount, "a pom's plugins are repository code: the first build asks");
        assertNull(ops.promptedWrapper, "nothing but the pom to name");
        assertEquals(
                dir.toAbsolutePath().normalize(),
                ops.promptedRoot.toAbsolutePath().normalize());
        assertFalse(ops.promptedSummary.items().isEmpty(), "the prompt says what will run");
        assertEquals(1, ops.trustCount, "accepting records the folder");
        assertEquals(1, ops.openConsoleCount, "and the run proceeds");
        // The bogus command's failure comes back from the start thread (PERF-01): the next build waits for it,
        // or it would meet the "Stop and run?" question of a build still starting.
        waitUntil(() -> !c.isRunning(), "the first build's failure is reported");

        FxTestSupport.runOnFx(() -> c.runTask(List.of("compile"), List.of()));
        assertEquals(1, ops.promptCount, "trusted now: the second build does not ask again");
    }

    /**
     * The prompt's override item is the project file's build command — the one trusting would apply, listed while
     * the folder is untrusted and it does not apply yet — and never the user's own Settings command.
     */
    @Test
    void theTrustPromptListsTheProjectFilesCommandNotTheUsers(@TempDir Path dir) throws Exception {
        FakeHost host = new FakeHost();
        host.settings.setMavenSupport(true);
        host.settings.setMavenCommand("editora-test-nonexistent-maven-binary-zzz");
        host.scope = new ProjectScope(() -> dir, () -> null); // no trust store: untrusted
        host.scope.reads = Runnable::run; // the project file read in place: a reload's values are there at once
        FakeOps ops = new FakeOps();
        ops.projectRoot = dir;
        ops.promptAnswer = false;
        Files.writeString(dir.resolve("pom.xml"), VALID_POM);
        BuildCoordinator c = coordinator(BuildTool.MAVEN, host, ops);
        FxTestSupport.runOnFx(c::refresh);
        waitUntil(() -> c.isDetected() && c.detectedLabel() != null, "pom.xml parses");

        FxTestSupport.runOnFx(() -> c.runTask(List.of("compile"), List.of()));
        assertEquals(1, ops.promptCount);
        assertEquals("", ops.promptedSummary.projectOverride(), "the user's command is not the project's");
        assertFalse(
                ops.promptedSummary.items().stream()
                        .anyMatch(i -> i.contains("editora-test-nonexistent-maven-binary-zzz")),
                "nor is it listed: " + ops.promptedSummary.items());

        Path file = ProjectSettings.fileFor(dir);
        Files.createDirectories(file.getParent());
        Files.writeString(file, "{\"buildCommands\": {\"maven\": \"/opt/team/mvn\"}}");
        host.scope.reload();
        FxTestSupport.runOnFx(() -> c.runTask(List.of("compile"), List.of()));

        assertEquals(2, ops.promptCount, "declined: asks again");
        assertEquals("/opt/team/mvn", ops.promptedSummary.projectOverride());
        assertTrue(
                ops.promptedSummary.items().contains(tr("trust.item.projectOverride", "/opt/team/mvn", "mvn")),
                "the project's command is listed although untrusted: " + ops.promptedSummary.items());
        assertEquals(0, ops.openConsoleCount, "and nothing ran");
    }

    /**
     * npm used to pass straight through ("the manifest runs nothing itself"), but a script runs with its
     * {@code pre}/{@code post} scripts, {@code install} runs every dependency's install hooks, and a repository's
     * {@code .yarnrc.yml} can make its own file the yarn that runs. It now asks like Maven, naming the scripts and
     * the package-manager files; declining runs nothing, trusting runs the script.
     */
    @Test
    void anNpmRootAsksBeforeItsScriptsRun(@TempDir Path dir) throws Exception {
        FakeHost host = new FakeHost();
        host.settings.setNpmSupport(true);
        host.settings.setNpmCommand("editora-test-nonexistent-npm-binary-zzz");
        FakeOps ops = new FakeOps();
        ops.projectRoot = dir;
        Files.writeString(dir.resolve("package.json"), "{\"name\": \"demo\", \"scripts\": {\"build\": \"tsc\"}}");
        Files.writeString(dir.resolve(".npmrc"), "script-shell=./sh\n");
        BuildCoordinator c = coordinator(BuildTool.NPM, host, ops);

        FxTestSupport.runOnFx(c::refresh);
        waitUntil(() -> c.isDetected() && c.detectedLabel() != null, "package.json parses");
        int planned = NpmRunSupport.PREPARED_FOR_TEST.get();
        FxTestSupport.runOnFx(() -> c.runTask(List.of("run", "build"), List.of()));

        assertEquals(1, ops.promptCount, "an npm script runs the folder's code: the first build asks");
        assertEquals(dir, ops.promptedRoot);
        assertNull(ops.promptedWrapper);
        assertEquals(
                List.of(tr("trust.item.npmScripts"), tr("trust.item.packageManagerFiles", ".npmrc")),
                ops.promptedSummary.items().subList(0, 2),
                "then the test's own npm command, as an override");
        assertEquals(0, ops.trustCount, "declining must not record trust");
        assertEquals(tr("status.build.untrusted", disp(BuildTool.NPM)), host.lastStatus);
        // npm picks its Node off the FX thread before it starts: a launch would have been planned by now
        assertEquals(planned, NpmRunSupport.PREPARED_FOR_TEST.get(), "declining plans no launch");
        assertEquals(0, ops.openConsoleCount, "declining must not run anything");

        ops.promptAnswer = true;
        FxTestSupport.runOnFx(() -> c.runTask(List.of("run", "build"), List.of()));
        assertEquals(2, ops.promptCount);
        assertEquals(1, ops.trustCount, "accepting records the folder");
        // npm picks its Node off the FX thread first, then starts.
        waitUntil(() -> ops.openConsoleCount == 1, "and the trusted run proceeds");
    }

    /**
     * Leiningen ({@code project.clj} is evaluated), Babashka ({@code bb.edn} tasks with {@code :init}), the Clojure
     * CLI (an alias's {@code :jvm-opts}), Cargo ({@code build.rs}, procedural macros) and Scala CLI (macros, compiler
     * plugins) all run the folder's code beyond the task picked, on the user's own tool: each asks first, and
     * declining runs nothing.
     */
    @Test
    void theClojureRustAndScalaCliToolsAskAndDecliningRunsNothing(@TempDir Path dir) throws Exception {
        record Case(BuildTool tool, String marker, String content, List<String> task, String firstItem) {}
        List<Case> cases = List.of(
                new Case(
                        BuildTool.LEIN,
                        "project.clj",
                        "(defproject demo \"0.1.0\")\n",
                        List.of("test"),
                        tr("trust.item.leinScripts", "project.clj")),
                new Case(
                        BuildTool.BABASHKA,
                        "bb.edn",
                        "{:tasks {test (shell \"echo\")}}\n",
                        List.of("run", "test"),
                        tr("trust.item.bbTasks")),
                new Case(
                        BuildTool.CLOJURE,
                        "deps.edn",
                        "{:aliases {:test {:main-opts [\"-m\" \"t\"]}}}\n",
                        List.of("-M:test"),
                        tr("trust.item.depsAliases")),
                new Case(
                        BuildTool.CARGO,
                        "Cargo.toml",
                        "[package]\nname = \"demo\"\nversion = \"0.1.0\"\n",
                        List.of("build"),
                        tr("trust.item.cargoBuild")),
                new Case(
                        BuildTool.SCALA_CLI,
                        "project.scala",
                        "//> using scala 3\n",
                        List.of("compile", "."),
                        tr("trust.item.scalaCli")));
        for (Case k : cases) {
            Path root = Files.createDirectories(dir.resolve(k.tool().id()));
            FakeHost host = new FakeHost();
            k.tool().setEnabledIn(host.settings, true);
            k.tool()
                    .setCommandIn(
                            host.settings,
                            "editora-test-nonexistent-" + k.tool().id() + "-zzz");
            FakeOps ops = new FakeOps(); // declines
            ops.projectRoot = root;
            Files.writeString(root.resolve(k.marker()), k.content());
            BuildCoordinator c = coordinator(k.tool(), host, ops);
            FxTestSupport.runOnFx(c::refresh);
            waitUntil(c::isDetected, k.marker() + " is detected");

            FxTestSupport.runOnFx(() -> c.runTask(k.task(), List.of()));

            assertEquals(1, ops.promptCount, k.tool() + " must ask before its first build");
            assertEquals(root, ops.promptedRoot, k.tool() + ": about the project folder");
            assertNull(ops.promptedWrapper, k.tool() + " has no repository launcher");
            assertEquals(k.firstItem(), ops.promptedSummary.items().get(0), k.tool() + "'s prompt says what runs");
            assertEquals(0, ops.trustCount, k.tool() + ": declining must not record trust");
            assertEquals(0, ops.openConsoleCount, k.tool() + ": declining must not run anything");
            assertEquals(tr("status.build.untrusted", disp(k.tool())), host.lastStatus);
        }
    }

    /** Go alone stays ungated: {@code go build} never runs the module's code, and run/test/generate are asked for. */
    @Test
    void aGoModuleIsNeverPrompted(@TempDir Path dir) throws Exception {
        FakeHost host = new FakeHost();
        host.settings.setGoSupport(true);
        host.settings.setGoCommand("editora-test-nonexistent-go-binary-zzz");
        FakeOps ops = new FakeOps();
        ops.projectRoot = dir;
        Files.writeString(dir.resolve("go.mod"), "module example.com/demo\n\ngo 1.22\n");
        BuildCoordinator c = coordinator(BuildTool.GO, host, ops);

        FxTestSupport.runOnFx(c::refresh);
        waitUntil(c::isDetected, "go.mod is detected");
        FxTestSupport.runOnFx(() -> c.runTask(List.of("build", "./..."), List.of()));

        assertEquals(0, ops.promptCount, "go build runs nothing of the module's");
        assertEquals(1, ops.openConsoleCount, "and the run proceeds as before");
    }

    @Test
    void anUntrustedWrapperRootBlocksTheRunAndNeverOpensTheConsole(@TempDir Path dir) throws Exception {
        FakeHost host = new FakeHost();
        FakeOps ops = new FakeOps();
        ops.promptAnswer = false; // the user declines
        BuildCoordinator c = detectedWithWrapper(host, ops, dir);

        FxTestSupport.runOnFx(() -> c.runTask(List.of("compile"), List.of()));

        assertEquals(1, ops.promptCount, "an untrusted wrapper root must ask");
        assertEquals(0, ops.trustCount, "declining must not record trust");
        assertEquals(0, ops.openConsoleCount, "declining must not run anything");
        assertEquals(tr("status.build.untrusted", disp(BuildTool.MAVEN)), host.lastStatus);
    }

    /**
     * A module of a multi-module build: the nearest pom.xml is the module's, the wrapper is the project
     * root's. The build must launch that wrapper (not fall back to {@code mvn} on PATH), and the trust
     * prompt must be about the folder that ships the script actually run — the project root.
     */
    @Test
    void aModuleBuildUsesAndGatesOnTheWrapperAtTheProjectRoot(@TempDir Path project) throws Exception {
        FakeHost host = new FakeHost();
        host.settings.setMavenSupport(true);
        FakeOps ops = new FakeOps();
        ops.projectRoot = project;
        ops.promptAnswer = false;
        Files.writeString(project.resolve("pom.xml"), VALID_POM);
        writeMavenWrapper(project);
        Path module = Files.createDirectories(project.resolve("services").resolve("billing"));
        Files.writeString(module.resolve("pom.xml"), VALID_POM);
        Path source = Files.writeString(module.resolve("App.java"), "class App {}\n");
        host.active = FxTestSupport.callOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setPath(source);
            return b;
        });
        try {
            BuildCoordinator c = coordinator(BuildTool.MAVEN, host, ops);
            FxTestSupport.runOnFx(c::refresh);
            waitUntil(
                    () -> module.equals(c.markerRoot()) && c.detectedLabel() != null,
                    "the module's pom.xml roots the tool");

            FxTestSupport.runOnFx(() -> c.runTask(List.of("compile"), List.of()));

            assertEquals(1, ops.promptCount, "the root's wrapper is what would run, so it must be consented to");
            assertEquals(project, ops.promptedRoot, "trust is asked about the folder that ships the wrapper");
            assertEquals(project, ops.promptedWrapper.getParent());
            assertTrue(ops.promptedWrapper.getFileName().toString().startsWith("mvnw"));
            assertEquals(0, ops.openConsoleCount, "declined: nothing runs, and no quiet fallback to mvn");
        } finally {
            EditorBuffer active = host.active;
            FxTestSupport.runOnFx(active::dispose);
        }
    }

    @Test
    void decliningDoesNotFallBackToThePathTool(@TempDir Path dir) throws Exception {
        // The tempting "fall back to mvn" would still execute a hostile pom's plugins — no must mean no build.
        FakeHost host = new FakeHost();
        FakeOps ops = new FakeOps();
        ops.promptAnswer = false;
        BuildCoordinator c = detectedWithWrapper(host, ops, dir);
        host.settings.setMavenCommand("editora-test-nonexistent-maven-binary-zzz");

        FxTestSupport.runOnFx(() -> c.runTask(List.of("compile"), List.of()));

        assertEquals(0, ops.openConsoleCount);
        assertFalse(
                host.lastStatus.startsWith(tr("status.build.failed", disp(BuildTool.MAVEN), "")),
                "must not have attempted a launch at all, got: " + host.lastStatus);
    }

    @Test
    void acceptingRecordsTrustAndProceeds(@TempDir Path dir) throws Exception {
        FakeHost host = new FakeHost();
        FakeOps ops = new FakeOps();
        ops.promptAnswer = true; // the user trusts the folder
        BuildCoordinator c = detectedWithWrapper(host, ops, dir);
        host.settings.setMavenCommand("editora-test-nonexistent-maven-binary-zzz");

        FxTestSupport.runOnFx(() -> c.runTask(List.of("compile"), List.of()));

        assertEquals(1, ops.promptCount);
        assertEquals(1, ops.trustCount, "accepting must persist the decision");
        assertEquals(1, ops.openConsoleCount, "and the run proceeds");
        assertEquals(dir, ops.promptedRoot, "prompts about the marker root");
        assertNotNull(ops.promptedWrapper);
        assertTrue(
                ops.promptedWrapper.getFileName().toString().startsWith("mvnw"),
                "names the script it is about to run: " + ops.promptedWrapper);
    }

    @Test
    void anAlreadyTrustedRootIsNotPromptedAgain(@TempDir Path dir) throws Exception {
        FakeHost host = new FakeHost();
        FakeOps ops = new FakeOps();
        ops.trusted = true; // trusted in an earlier session
        BuildCoordinator c = detectedWithWrapper(host, ops, dir);
        host.settings.setMavenCommand("editora-test-nonexistent-maven-binary-zzz");

        FxTestSupport.runOnFx(() -> c.runTask(List.of("compile"), List.of()));

        assertEquals(0, ops.promptCount, "trust is remembered — asking once per repo, not once per build");
        assertEquals(1, ops.openConsoleCount);
    }

    @Test
    void trustIsAskedOnceThenRemembered(@TempDir Path dir) throws Exception {
        FakeHost host = new FakeHost();
        FakeOps ops = new FakeOps();
        ops.promptAnswer = true;
        BuildCoordinator c = detectedWithWrapper(host, ops, dir);
        host.settings.setMavenCommand("editora-test-nonexistent-maven-binary-zzz");

        // Each run really forks the wrapper script, and runTask refuses to start while one is alive — so the
        // next run has to wait for the previous to exit or it is dropped by the busy guard, not the trust gate.
        runToCompletion(c, "compile");
        runToCompletion(c, "test");
        runToCompletion(c, "package");

        assertEquals(1, ops.promptCount, "three builds, one prompt");
        assertEquals(3, ops.openConsoleCount);
    }

    @Test
    void rerunLastIsGatedToo(@TempDir Path dir) throws Exception {
        FakeHost host = new FakeHost();
        FakeOps ops = new FakeOps();
        ops.promptAnswer = true;
        BuildCoordinator c = detectedWithWrapper(host, ops, dir);
        host.settings.setMavenCommand("editora-test-nonexistent-maven-binary-zzz");

        // Must finish before the rerun: rerunLast's busy guard returns ahead of the trust gate, so a still-live
        // first build would make the rerun skip the prompt for the wrong reason and pass the assertion below.
        runToCompletion(c, "compile");
        assertEquals(1, ops.promptCount);

        // Trust revoked between runs (Settings → Workspace): the remembered rerun must re-ask, not slip past.
        ops.trusted = false;
        ops.promptAnswer = false;
        FxTestSupport.runOnFx(c::rerunLast);

        assertEquals(2, ops.promptCount, "rerunLast goes through the same gate");
        assertEquals(1, ops.openConsoleCount, "and the declined rerun never ran");
    }

    // --- Mill and sbt: the build definition is Scala the tool compiles and runs ------------------------

    private static boolean windows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }

    /**
     * A Mill project with its own launcher that would leave {@code ran} behind if it were ever executed — the
     * cloned-repository case: {@code ./mill} is the repository's script, run with the user's privileges.
     */
    private static BuildCoordinator untrustedMill(FakeHost host, FakeOps ops, Path dir, Path ran) throws Exception {
        host.settings.setMillSupport(true);
        ops.projectRoot = dir;
        ops.promptAnswer = false; // the user declines
        Files.writeString(dir.resolve("build.mill"), "package build\nobject app extends ScalaModule\n");
        if (windows()) {
            Files.writeString(dir.resolve("mill.bat"), "@echo off\r\ntype nul > \"" + ran + "\"\r\n");
        } else {
            Path launcher = Files.writeString(dir.resolve("mill"), "#!/bin/sh\ntouch '" + ran + "'\n");
            assertTrue(launcher.toFile().setExecutable(true));
        }
        BuildCoordinator c = coordinator(BuildTool.MILL, host, ops);
        FxTestSupport.runOnFx(c::refresh);
        waitUntil(c::isDetected, "build.mill is detected");
        return c;
    }

    /**
     * PERF-01 (Pauta 6.2.0): whether a launch may ask a root's trust and executable at once is worked out without
     * looking at anything on the FX thread; a root no look has filled is not known until a look off the FX thread
     * fills it, after which the FX thread answers from memory.
     */
    @Test
    void aRootsTrustFactsAreKnownOnlyOnceALookOffTheFxThreadFilledThem(@TempDir Path dir) throws Exception {
        FakeHost host = new FakeHost();
        FakeOps ops = new FakeOps();
        Path ran = dir.resolve("launcher-ran");
        Path other = Files.createDirectories(dir.resolve("other"));
        Files.writeString(other.resolve("build.mill"), "package build\n");
        BuildCoordinator c = untrustedMill(host, ops, dir, ran);
        List<String> onFx = new CopyOnWriteArrayList<>();
        BlockingSites.listenForTest((site, thread) -> {
            if (Platform.isFxApplicationThread()) {
                onFx.add(site);
            }
        });
        try {
            assertFalse(FxTestSupport.callOnFx(() -> c.trustedExecutableKnown(other)), "nothing looked at yet");
            assertEquals(List.of(), onFx, "the check looks at nothing on the FX thread");
            c.trustFacts(other); // as a launch's plan does, off the FX thread
            assertTrue(FxTestSupport.callOnFx(() -> c.trustedExecutableKnown(other)));
            assertTrue(FxTestSupport.callOnFx(() -> c.trustedExecutableKnown(dir)), "detection looked at its root");
            assertEquals(List.of(), onFx);
        } finally {
            BlockingSites.listenForTest(null);
        }
    }

    /**
     * A cloned repository's {@code ./mill} used to run on the first build with no question (only Maven and
     * Gradle were gated). It now asks like {@code ./mvnw}, naming the launcher and the build script, and
     * declining runs nothing — not the launcher, not a fallback to {@code mill} on PATH.
     */
    @Test
    void anUntrustedMillLauncherAsksAndDecliningRunsNothing(@TempDir Path dir) throws Exception {
        FakeHost host = new FakeHost();
        FakeOps ops = new FakeOps();
        Path ran = dir.resolve("launcher-ran");
        BuildCoordinator c = untrustedMill(host, ops, dir, ran);

        FxTestSupport.runOnFx(() -> c.runTask(List.of("__.compile"), List.of()));

        assertEquals(1, ops.promptCount, "the repository's ./mill must ask before it runs");
        assertEquals(dir, ops.promptedRoot, "about the folder that ships the launcher");
        assertNotNull(ops.promptedWrapper);
        assertTrue(ops.promptedWrapper.getFileName().toString().startsWith("mill"), "" + ops.promptedWrapper);
        String launcher = ops.promptedWrapper.getFileName().toString();
        assertEquals(
                List.of(tr("trust.item.wrapper", launcher), tr("trust.item.millScripts", "build.mill")),
                ops.promptedSummary.items());
        assertEquals(0, ops.trustCount, "declining must not record trust");
        assertEquals(0, ops.openConsoleCount, "declining must not run anything");
        assertEquals(tr("status.build.untrusted", disp(BuildTool.MILL)), host.lastStatus);

        // Every other way in reaches the same gate: Run on a Scala file and Test Results (runTaskAt), Run and
        // Debug's build before a launch (trustedExecutable), and "Load all tasks…" (`./mill resolve __.compile`).
        FxTestSupport.runOnFx(() -> c.runTaskAt(dir, List.of("app.runMain", "demo.hello"), List.of()));
        assertNull(FxTestSupport.callOnFx(() -> c.trustedExecutable(dir)), "no argv for a build before a launch");
        FxTestSupport.runOnFx(() -> FxTestSupport.call(c, "loadAllTasks", new Class<?>[] {}));
        // "Load all tasks…" looks at the trust question's facts off the FX thread, then asks (PERF-01).
        SettingsRig.awaitFx("the fourth question", () -> ops.promptCount == 4);
        assertEquals(4, ops.promptCount, "each asks, since the folder is still not trusted");
        assertEquals(0, ops.openConsoleCount);
        // A launch is asynchronous, but each way to one starts it on the FX thread with the answer: nothing started.
        FxTestSupport.drainFx();
        assertFalse(FxTestSupport.callOnFx(c::isRunning), "no build was started");
        assertNotEquals(tr("status.build.loadingTasks", disp(BuildTool.MILL)), host.lastStatus, "no task load started");
        assertFalse(Files.exists(ran), "the repository's launcher never ran");
    }

    /** Trusting the folder runs the launcher, and it is not asked about again. */
    @Test
    void trustingAMillFolderRunsItsLauncherOnce(@TempDir Path dir) throws Exception {
        Assumptions.assumeFalse(windows(), "needs a POSIX sh");
        FakeHost host = new FakeHost();
        FakeOps ops = new FakeOps();
        Path ran = dir.resolve("launcher-ran");
        BuildCoordinator c = untrustedMill(host, ops, dir, ran);
        ops.promptAnswer = true;

        runToCompletion(c, "__.compile");
        runToCompletion(c, "__.test");

        assertEquals(1, ops.promptCount, "asked once, then remembered");
        assertEquals(1, ops.trustCount);
        assertTrue(Files.exists(ran), "the trusted launcher ran");
    }

    /**
     * A Mill or sbt build on the user's own {@code mill}/{@code sbt} still runs {@code build.mill}/{@code build.sbt}
     * and its plugins, so it asks too — the rule Maven's {@code mvn} follows — about the project folder.
     */
    @Test
    void anSbtBuildOnThePathSbtAsksAboutTheProject(@TempDir Path dir) throws Exception {
        FakeHost host = new FakeHost();
        host.settings.setSbtSupport(true);
        FakeOps ops = new FakeOps(); // declines, so the PATH sbt is never started
        ops.projectRoot = dir;
        Files.writeString(dir.resolve("build.sbt"), "lazy val root = project\n");
        Files.createDirectories(dir.resolve("project"));
        Files.writeString(dir.resolve("project").resolve("plugins.sbt"), "");
        BuildCoordinator c = coordinator(BuildTool.SBT, host, ops);
        FxTestSupport.runOnFx(c::refresh);
        waitUntil(c::isDetected, "build.sbt is detected");

        FxTestSupport.runOnFx(() -> c.runTask(List.of("compile"), List.of()));

        assertEquals(1, ops.promptCount);
        assertNull(ops.promptedWrapper, "sbt has no repository launcher: it runs the user's sbt");
        assertEquals(dir, ops.promptedRoot);
        assertEquals(List.of(tr("trust.item.sbtScripts", "build.sbt, project/")), ops.promptedSummary.items());
        assertEquals(0, ops.openConsoleCount);
    }

    private static Path script(Path file, String body) throws Exception {
        Files.writeString(file, "#!/bin/sh\n" + body + "\n");
        assertTrue(file.toFile().setExecutable(true));
        return file;
    }

    /**
     * Test Results repeats a run where it ran. The marker root follows the active tab, so after opening a
     * file of another module the rerun used to launch that module's build instead.
     */
    @Test
    void runTaskAtLaunchesInTheGivenRootNotTheActiveTabsModule(@TempDir Path project) throws Exception {
        Assumptions.assumeFalse(System.getProperty("os.name", "").toLowerCase().contains("win"), "needs a POSIX sh");
        Path moduleA = Files.createDirectories(project.resolve("module-a"));
        Path moduleB = Files.createDirectories(project.resolve("module-b"));
        Files.writeString(moduleA.resolve("pom.xml"), VALID_POM);
        Files.writeString(moduleB.resolve("pom.xml"), VALID_POM);
        Path cwdLog = project.resolve("cwd.log");
        FakeHost host = new FakeHost();
        host.settings.setMavenSupport(true);
        host.settings.setMavenCommand(
                script(project.resolve("fakemvn.sh"), "pwd >> '" + cwdLog + "'").toString());
        FakeOps ops = new FakeOps();
        ops.trusted = true; // a Maven folder is gated on its first build
        ops.projectRoot = moduleB; // what the active tab now resolves to
        BuildCoordinator c = coordinator(BuildTool.MAVEN, host, ops);
        FxTestSupport.runOnFx(c::refresh);
        waitUntil(() -> moduleB.equals(c.markerRoot()), "module-b is the detected root");

        FxTestSupport.runOnFx(() -> c.runTaskAt(moduleA, List.of("test"), List.of()));
        waitUntil(() -> !c.isRunning() && Files.exists(cwdLog), "the rerun finished");

        assertEquals(
                List.of(moduleA.toRealPath().toString()),
                Files.readAllLines(cwdLog).stream()
                        .map(l -> uncheckedRealPath(Path.of(l)))
                        .toList());
    }

    /**
     * The Maven submenu on {@code moduleA/pom.xml} opens the actions popup <em>for module A</em> while the
     * editor sits in module B, and a task picked there runs in A. The popup used to be the active tab's
     * (B's), whatever row the menu was opened on.
     */
    @Test
    void showActionsAtOpensThePopupForTheGivenRootAndItsTasksRunThere(@TempDir Path project) throws Exception {
        Assumptions.assumeFalse(System.getProperty("os.name", "").toLowerCase().contains("win"), "needs a POSIX sh");
        Path moduleA = Files.createDirectories(project.resolve("module-a"));
        Path moduleB = Files.createDirectories(project.resolve("module-b"));
        Files.writeString(moduleA.resolve("pom.xml"), VALID_POM);
        Files.writeString(moduleB.resolve("pom.xml"), VALID_POM);
        Path cwdLog = project.resolve("cwd.log");
        FakeHost host = new FakeHost();
        host.settings.setMavenSupport(true);
        host.settings.setMavenCommand(
                script(project.resolve("fakemvn.sh"), "pwd >> '" + cwdLog + "'").toString());
        FakeOps ops = new FakeOps();
        ops.trusted = true; // a Maven folder is gated on its first build
        ops.projectRoot = moduleB;
        BuildCoordinator c = coordinator(BuildTool.MAVEN, host, ops);
        FxTestSupport.runOnFx(c::refresh);
        waitUntil(() -> moduleB.equals(c.markerRoot()), "module-b is the detected root");

        FxTestSupport.runOnFx(() -> c.showActionsAt(moduleA));
        waitUntil(() -> moduleA.equals(FxTestSupport.field(c, "popupRoot")), "the popup is A's");
        BuildActionsPopup popup = FxTestSupport.field(c, "popup");
        BuildActionsPopup.RunHandler onRun = FxTestSupport.field(popup, "onRun");
        FxTestSupport.runOnFx(() -> onRun.run(List.of("test"), List.of()));
        String started = host.lastStatus; // set synchronously by launch, before the fake mvn exits
        waitUntil(() -> !c.isRunning() && Files.exists(cwdLog), "the run finished");
        assertEquals(
                List.of(moduleA.toRealPath().toString()),
                Files.readAllLines(cwdLog).stream()
                        .map(l -> uncheckedRealPath(Path.of(l)))
                        .toList());
        assertTrue(started.contains("module-a"), "the status names the folder it ran in: " + started);

        // The active tab's popup is back to the active tab's module.
        FxTestSupport.runOnFx(c::showActionsPopup);
        assertNull(FxTestSupport.field(c, "popupRoot"));
    }

    private static String uncheckedRealPath(Path p) {
        try {
            return p.toRealPath().toString();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * "Load all tasks…" takes Gradle about 90 s. Its result was dropped whenever anything re-detected the
     * project meanwhile — a tab switch, a save, the window regaining focus — although the project was the same.
     */
    @Test
    void loadedGradleTasksSurviveARefreshOfTheSameProjectDuringTheLoad(@TempDir Path dir) throws Exception {
        Assumptions.assumeFalse(System.getProperty("os.name", "").toLowerCase().contains("win"), "needs a POSIX sh");
        Files.writeString(dir.resolve("build.gradle"), "plugins { id 'java' }\n");
        Path fake = Files.createTempFile("fakegradle", ".sh"); // outside the project: not a repo wrapper
        try {
            script(
                    fake,
                    "sleep 1\ncat <<'EOT'\nBuild tasks\n-----------\nassemble - Assembles the outputs.\n"
                            + "customDeploy - Deploys.\n\nEOT");
            FakeHost host = new FakeHost();
            host.settings.setGradleSupport(true);
            host.settings.setGradleCommand(fake.toString());
            FakeOps ops = new FakeOps();
            ops.trusted = true; // a Maven folder is gated on its first build
            ops.projectRoot = dir;
            BuildCoordinator c = coordinator(BuildTool.GRADLE, host, ops);
            FxTestSupport.runOnFx(c::refresh);
            waitUntil(c::isDetected, "the Gradle project is detected");

            FxTestSupport.runOnFx(() -> FxTestSupport.call(c, "loadAllTasks", new Class<?>[] {}));
            FxTestSupport.runOnFx(c::refresh); // what a tab switch / save / focus-regain does
            waitUntil(
                    () -> !((List<?>) FxTestSupport.field(c, "loadedTasks")).isEmpty(),
                    "the enumeration is kept, not discarded");

            List<String> loaded = FxTestSupport.field(c, "loadedTasks");
            assertTrue(loaded.contains("assemble") && loaded.contains("customDeploy"), loaded.toString());
            assertEquals(tr("status.build.loadedTasks", disp(BuildTool.GRADLE), loaded.size()), host.lastStatus);
        } finally {
            Files.deleteIfExists(fake);
        }
    }

    /**
     * Runs one task and waits for its process to die.
     *
     * <p>The wrapper fixture is a real {@code #!/bin/sh\nexit 0} script, so a run is a genuine fork whose exit
     * lands asynchronously — and {@code runTask}/{@code rerunLast} both refuse to start while one is alive.
     * Firing them back to back therefore raced: on an idle machine the {@code sh} exited within the FX
     * round-trip and every run proceeded, but under CI load the busy guard swallowed one, which surfaced as an
     * off-by-one on the prompt/console counters ("expected 3 but was 2") — a flake that reached master.
     */
    private static void runToCompletion(BuildCoordinator c, String task) throws Exception {
        FxTestSupport.runOnFx(() -> c.runTask(List.of(task), List.of()));
        waitUntil(() -> !c.isRunning(), "the '" + task + "' build finished");
    }

    /** Polls {@code condition} (each check on the FX thread) until it's true or a few seconds elapse. */
    private static void waitUntil(FxCheck condition, String what) throws Exception {
        if (!Await.holdsWithin(
                () -> {
                    try {
                        return FxTestSupport.callOnFx(condition::check);
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                },
                Duration.ofSeconds(5))) {
            fail("Timed out waiting for: " + what);
        }
    }

    /** Waits until the detections queued so far have run and their answers have landed on the FX thread. */
    private static void detectionsDone() throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        BuildDetection.execute(done::countDown);
        assertTrue(done.await(10, TimeUnit.SECONDS), "the detections ran");
        FxTestSupport.drainFx();
    }

    @FunctionalInterface
    private interface FxCheck {
        boolean check();
    }

    private static String tr(String key, Object... args) {
        return Messages.tr(key, args);
    }

    // --- Maven pass 2: tree group (B8 one toggle set, B11 projects, B14, B15, B21, B32) ---

    private static final String PROFILES_POM = """
            <project>
              <groupId>com.example</groupId>
              <artifactId>profiled</artifactId>
              <version>1.0.0</version>
              <profiles>
                <profile><id>dev</id><activation><activeByDefault>true</activeByDefault></activation></profile>
                <profile><id>ci</id><activation><property><name>env.CI</name></property></activation></profile>
              </profiles>
            </project>
            """;

    /** The tree and the popup read one toggle set per root, and Run/Debug read its argv through it. */
    @Test
    void theTreeAndThePopupShareOneToggleSetPerRoot(@TempDir Path dir) throws Exception {
        FakeHost host = new FakeHost();
        host.settings.setMavenSupport(true);
        FakeOps ops = new FakeOps();
        ops.projectRoot = dir;
        Files.writeString(dir.resolve("pom.xml"), PROFILES_POM);
        BuildCoordinator c = coordinator(BuildTool.MAVEN, host, ops);
        FxTestSupport.runOnFx(c::refresh);
        waitUntil(() -> c.isDetected() && c.detectedLabel() != null, "pom.xml parses");

        BuildActionsTree tree = FxTestSupport.callOnFx(c::tasksPanel);
        FxTestSupport.runOnFx(() -> tree.activeToggles().add("dev"));
        assertEquals(List.of("-Pdev"), FxTestSupport.callOnFx(c::activeToggleArgs), "the accessor Run and Debug use");

        FxTestSupport.runOnFx(c::showActionsPopup);
        BuildActionsPopup popup = FxTestSupport.field(c, "popup");
        assertSame(tree.activeToggles(), popup.activeToggles(), "the popup opens on the same set, not an empty one");
        FxTestSupport.runOnFx(() -> popup.activeToggles().add("!ci"));
        assertEquals(List.of("-Pdev,!ci"), FxTestSupport.callOnFx(c::activeToggleArgs), "an explicitly-off profile");

        // Re-detecting the same pom (a save, a tab switch) keeps the set; the tree is handed the same one.
        FxTestSupport.runOnFx(c::refreshMarker);
        waitUntil(() -> c.isDetected() && c.detectedLabel() != null, "re-detected");
        assertEquals(List.of("-Pdev,!ci"), FxTestSupport.callOnFx(c::activeToggleArgs));
        assertSame(tree.activeToggles(), popup.activeToggles());
    }

    /** Simple UI mode gets its own message: the Settings toggle is on, so "enable it in Settings" was wrong. */
    @Test
    void simpleModeReportsItselfNotTheSettingsToggle() throws Exception {
        FakeHost host = new FakeHost();
        host.settings.setMavenSupport(true);
        host.simpleMode = true;
        FakeOps ops = new FakeOps();
        BuildCoordinator c = coordinator(BuildTool.MAVEN, host, ops);
        FxTestSupport.runOnFx(c::showActionsPopup);
        assertEquals(tr("status.build.simpleMode", disp(BuildTool.MAVEN)), host.lastStatus);
        FxTestSupport.runOnFx(() -> c.runTask(List.of("clean"), List.of()));
        assertEquals(tr("status.build.simpleMode", disp(BuildTool.MAVEN)), host.lastStatus);
    }

    /** A pom that does not parse still offers the lifecycle (mvn says what is wrong), and the tree shows why. */
    @Test
    void aMalformedPomKeepsTheLifecycleAndShowsTheReasonWithALinkToTheFile(@TempDir Path dir) throws Exception {
        FakeHost host = new FakeHost();
        host.settings.setMavenSupport(true);
        FakeOps ops = new FakeOps();
        ops.projectRoot = dir;
        Files.writeString(dir.resolve("pom.xml"), MALFORMED_POM);
        BuildCoordinator c = coordinator(BuildTool.MAVEN, host, ops);
        FxTestSupport.runOnFx(c::refresh);
        waitUntil(c::isMalformed, "the broken pom is detected as such");
        assertNull(c.detectedLabel(), "no artifactId to show");

        BuildActionsTree tree = FxTestSupport.callOnFx(c::tasksPanel);
        TreeView<?> view = FxTestSupport.field(tree, "tree");
        assertNotNull(FxTestSupport.callOnFx(view::getRoot), "the lifecycle section is still there");
        VBox notice = FxTestSupport.field(tree, "notice");
        Label text = FxTestSupport.field(tree, "noticeLabel");
        Hyperlink link = FxTestSupport.field(tree, "noticeLink");
        assertTrue(FxTestSupport.callOnFx(notice::isVisible), "the reason is shown in the window itself");
        String prefix = tr("status.build.malformedAt", "pom.xml", "");
        assertTrue(text.getText().startsWith(prefix) && text.getText().length() > prefix.length(), text.getText());
        assertEquals(tr("buildtree.openBuildFile", "pom.xml"), link.getText());
        FxTestSupport.runOnFx(link::fire);
        assertEquals(dir.resolve("pom.xml"), ops.opened, "the link opens the build file");

        Files.writeString(dir.resolve("pom.xml"), VALID_POM);
        FxTestSupport.runOnFx(c::refreshMarker);
        waitUntil(() -> c.detectedLabel() != null, "fixed: parses again");
        assertFalse(c.isMalformed());
        assertFalse(FxTestSupport.callOnFx(notice::isVisible), "and the notice is gone");
    }

    /** A workspace whose poms sit below the root lists them; picking one switches the detected root. */
    @Test
    void projectsBelowTheRootAreListedAndSelectable(@TempDir Path dir) throws Exception {
        Path backend = Files.createDirectories(dir.resolve("backend"));
        Path billing = Files.createDirectories(dir.resolve("services").resolve("billing"));
        Files.writeString(backend.resolve("pom.xml"), VALID_POM);
        Files.writeString(billing.resolve("pom.xml"), VALID_POM.replace("demo-app", "billing"));
        Files.writeString(dir.resolve("notes.txt"), "");
        FakeHost host = new FakeHost();
        host.settings.setMavenSupport(true);
        FakeOps ops = new FakeOps();
        ops.projectRoot = dir; // the Welcome tab: nothing active, the project root is the context
        BuildCoordinator c = coordinator(BuildTool.MAVEN, host, ops);
        FxTestSupport.runOnFx(c::refresh);
        waitUntil(() -> FxTestSupport.<List<Path>>field(c, "projectRoots").size() == 2, "two roots found below");
        assertNull(c.markerRoot(), "nothing detected for the root itself");

        BuildActionsTree tree = FxTestSupport.callOnFx(c::tasksPanel);
        TreeView<?> view = FxTestSupport.field(tree, "tree");
        assertNotNull(FxTestSupport.callOnFx(view::getRoot), "the Projects section is shown even with no provider");
        assertEquals(List.of(backend, billing), FxTestSupport.<List<Path>>field(tree, "projects"));

        FxTestSupport.runOnFx(() -> c.selectRoot(billing));
        waitUntil(
                () -> billing.equals(c.markerRoot()) && "billing".equals(c.detectedLabel()), "billing is the root now");
        assertTrue(ops.lastVisible, "and its stripe is up");

        // The active file changing lets the file lead again.
        Path source = Files.writeString(backend.resolve("App.java"), "class App {}\n");
        host.active = FxTestSupport.callOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setPath(source);
            return b;
        });
        FxTestSupport.runOnFx(c::refresh);
        waitUntil(() -> backend.equals(c.markerRoot()), "the active file's module");
    }

    /** The started status always names the folder (Rerun Last may run where no stripe shows). */
    @Test
    void theStartedStatusAlwaysNamesTheRoot(@TempDir Path dir) throws Exception {
        FakeHost host = new FakeHost();
        host.settings.setMavenSupport(true);
        host.settings.setMavenCommand("editora-test-nonexistent-maven-binary-zzz");
        FakeOps ops = new FakeOps();
        ops.trusted = true;
        ops.projectRoot = dir;
        Files.writeString(dir.resolve("pom.xml"), VALID_POM);
        BuildCoordinator c = coordinator(BuildTool.MAVEN, host, ops);
        FxTestSupport.runOnFx(c::refresh);
        waitUntil(() -> c.isDetected() && c.detectedLabel() != null, "pom.xml parses");
        FxTestSupport.runOnFx(() -> c.runTask(List.of("compile"), List.of()));
        // launch() states it before the bogus command's synchronous start failure overwrites it.
        assertTrue(
                host.statuses.contains(tr(
                        "status.build.startedIn",
                        disp(BuildTool.MAVEN),
                        "compile",
                        dir.getFileName().toString())),
                host.statuses.toString());
    }

    /** Settings' project row and Doctor show what a build from the detected root runs as. */
    @Test
    void theExecutableSummaryNamesTheWrapperAndItsTrust(@TempDir Path dir) throws Exception {
        FakeHost host = new FakeHost();
        FakeOps ops = new FakeOps();
        BuildCoordinator c = detectedWithWrapper(host, ops, dir);
        boolean windows =
                System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
        String name = windows ? "./mvnw.cmd" : "./mvnw";
        assertEquals(
                tr("settings.buildTools.exec.wrapperUntrusted", name), FxTestSupport.callOnFx(c::executableSummary));
        ops.trusted = true;
        assertEquals(tr("settings.buildTools.exec.wrapperTrusted", name), FxTestSupport.callOnFx(c::executableSummary));

        FakeHost plain = new FakeHost();
        plain.settings.setMavenSupport(true);
        FakeOps plainOps = new FakeOps();
        Path other = Files.createDirectories(dir.resolve("plain"));
        plainOps.projectRoot = other;
        Files.writeString(other.resolve("pom.xml"), VALID_POM);
        BuildCoordinator p = coordinator(BuildTool.MAVEN, plain, plainOps);
        FxTestSupport.runOnFx(p::refresh);
        waitUntil(() -> p.isDetected() && p.detectedLabel() != null, "pom.xml parses");
        assertEquals(tr("settings.buildTools.exec.onPath", "mvn"), FxTestSupport.callOnFx(p::executableSummary));
        plain.settings.setMavenCommand("/opt/maven/bin/mvn");
        assertEquals(
                tr("settings.buildTools.exec.override", "/opt/maven/bin/mvn"),
                FxTestSupport.callOnFx(p::executableSummary));
    }

    // --- Run custom… --------------------------------------------------------------------------------------

    @Test
    void runCustomAsksForTheTextPrefilledAndRunsItInTheDetectedRoot(@TempDir Path dir) throws Exception {
        FakeHost host = new FakeHost();
        FakeOps ops = new FakeOps();
        ops.customHistory = List.of("verify -q", "older");
        BuildCoordinator c = detectedWithWrapper(host, ops, dir);
        host.settings.setMavenCommand("editora-test-nonexistent-maven-binary-zzz");

        host.promptReply = "   ";
        FxTestSupport.runOnFx(c::runCustom);
        assertEquals("verify -q", host.promptInitial, "the project's newest custom string");
        assertTrue(host.promptLabel.endsWith(tr("dialog.buildCustom.hintNoToggles")), host.promptLabel);
        assertTrue(ops.remembered.isEmpty(), "a blank answer runs nothing");
        assertEquals(0, ops.promptCount);

        host.promptReply = "  clean   install ";
        FxTestSupport.runOnFx(c::runCustom);
        assertEquals(List.of("clean   install"), ops.remembered);
        assertEquals(1, ops.promptCount, "the run goes through the trust gate");
        assertEquals(dir, ops.promptedRoot);

        host.promptReply = null;
        FxTestSupport.runOnFx(c::runCustom);
        assertEquals("clean   install", host.promptInitial, "this session's last string comes first");
    }

    @Test
    void runCustomTextRefusesNothingAndANoBuildFolder() throws Exception {
        FakeHost host = new FakeHost();
        host.settings.setMavenSupport(true);
        FakeOps ops = new FakeOps();
        BuildCoordinator c = coordinator(BuildTool.MAVEN, host, ops);
        FxTestSupport.runOnFx(() -> {
            c.runCustomText(null, "  ");
            assertNull(host.lastStatus, "no words, nothing said");
            c.runCustomText(null, "clean");
            assertEquals(tr("status.build.notDetected", disp(BuildTool.MAVEN)), host.lastStatus);
        });
        assertTrue(ops.remembered.isEmpty());
    }

    @Test
    void runCustomAtAFolderNeedsTheToolTurnedOnAndTheActiveOneNeedsABuild(@TempDir Path dir) throws Exception {
        FakeHost host = new FakeHost();
        host.settings.setMavenSupport(false);
        FakeOps ops = new FakeOps();
        BuildCoordinator c = coordinator(BuildTool.MAVEN, host, ops);
        host.promptReply = "clean";
        FxTestSupport.runOnFx(() -> c.runCustomAt(dir));
        assertEquals(tr("status.build.disabled", disp(BuildTool.MAVEN)), host.lastStatus);
        assertNull(host.promptInitial, "never asked");

        host.settings.setMavenSupport(true);
        FxTestSupport.runOnFx(() -> c.runCustomAt(null));
        assertEquals(tr("status.build.notDetected", disp(BuildTool.MAVEN)), host.lastStatus);
        assertNull(host.promptInitial);

        Files.writeString(dir.resolve("pom.xml"), VALID_POM);
        FxTestSupport.runOnFx(() -> c.runCustomAt(dir));
        assertEquals("", host.promptInitial, "no history: an empty field");
        assertEquals(List.of("clean"), ops.remembered, "run in the folder asked for, with no detection");
    }

    private record Heard(com.editora.project.ObservedRuns.Run run, com.editora.project.ObservedRuns.End end) {}

    private static com.editora.project.ObservedRuns listening(List<Heard> ended) {
        com.editora.project.ObservedRuns runs = new com.editora.project.ObservedRuns();
        runs.listen(new com.editora.project.ObservedRuns.Listener() {
            @Override
            public void started(com.editora.project.ObservedRuns.Run run) {}

            @Override
            public void ended(com.editora.project.ObservedRuns.Run run, com.editora.project.ObservedRuns.End end) {
                ended.add(new Heard(run, end));
            }
        });
        return runs;
    }

    /** C4: a build this window runs is told, with its exit code and the end of its output; a clean checks nothing. */
    @Test
    void aBuildIsToldToWhoeverObservesRuns(@TempDir Path dir) throws Exception {
        FakeHost host = new FakeHost();
        FakeOps ops = new FakeOps();
        ops.trusted = true;
        BuildCoordinator c = detectedWithWrapper(host, ops, dir);
        boolean windows =
                System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
        Path wrapper = dir.resolve(windows ? "mvnw.cmd" : "mvnw");
        Files.writeString(
                wrapper,
                windows
                        ? "@echo off\r\necho Parser.java broke\r\nexit /b 3\r\n"
                        : "#!/bin/sh\necho Parser.java broke\nexit 3\n");
        List<Heard> ended = new java.util.concurrent.CopyOnWriteArrayList<>();
        FxTestSupport.runOnFx(() -> c.setObservedRuns(listening(ended)));

        runToCompletion(c, "clean");
        assertEquals(List.of(), ended, "a clean says nothing of the project");
        runToCompletion(c, "package");
        waitUntil(() -> ended.size() == 1, "the build's end is told");
        Heard heard = ended.getFirst();
        assertEquals("Maven package", heard.run().command());
        assertEquals(com.editora.build.BuildTaskKind.BUILD, heard.run().kind());
        assertEquals(3, heard.end().exitCode());
        assertEquals("Parser.java broke", heard.end().output().strip());
    }
}
