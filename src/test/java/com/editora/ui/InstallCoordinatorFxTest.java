package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;

import javafx.scene.control.Alert;

import com.editora.config.Settings;
import com.editora.install.InstallCatalog;
import com.editora.install.InstallCatalog.Lang;
import com.editora.install.InstallReceipt;
import com.editora.install.InstallService;
import com.editora.install.InstallTestAccess;
import com.editora.install.WebServerInstall;
import com.editora.io.LoopbackDownloads;
import com.editora.io.TestArchives;
import com.editora.lsp.LspServerRegistry;
import com.editora.process.ProcessRunner;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * {@link InstallCoordinator}'s flows from trigger to settled outcome: prerequisite check, the install on
 * the service's worker, and what the window is told afterwards — the command saved to Settings, the
 * re-detection, the status line, the error dialog. Downloads are answered by a loopback server and land in a
 * temp config dir; the error dialog is replaced through the coordinator's alert seam.
 *
 * <p>Only download-and-extract installs are driven. The npm/pip/toolchain installs run a real package
 * manager and are deliberately not triggered from a test.
 */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@org.junit.jupiter.api.extension.ExtendWith(OffFxInPlace.class)
class InstallCoordinatorFxTest {

    @TempDir
    Path sandbox;

    @BeforeAll
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static final class Host extends CoordinatorHostStub {
        final Settings settings = new Settings();
        final List<String> statuses = new ArrayList<>();

        @Override
        public Settings settings() {
            return settings;
        }

        @Override
        public void setStatus(String message) {
            statuses.add(message);
        }
    }

    private static final class Window implements InstallCoordinator.Ops {
        final Path configDir;
        final Set<String> lsp = new HashSet<>();
        final Set<String> dap = new HashSet<>();
        boolean typstCli;
        final Set<String> tools = new HashSet<>();
        int redetected;
        final List<String> stopped = new ArrayList<>();

        Window(Path configDir) {
            this.configDir = configDir;
        }

        @Override
        public Path configDir() {
            return configDir;
        }

        @Override
        public boolean lspAvailable(String serverId) {
            return lsp.contains(serverId);
        }

        @Override
        public boolean dapAvailable(String language) {
            return dap.contains(language);
        }

        @Override
        public boolean mmdcAvailable() {
            return false;
        }

        @Override
        public boolean typstCliAvailable() {
            return typstCli;
        }

        @Override
        public void reapplyToolSupport() {
            redetected++;
        }

        @Override
        public void stopServer(String serverId) {
            stopped.add(serverId);
        }

        @Override
        public boolean toolAvailable(String toolId) {
            return tools.contains(toolId);
        }
    }

    /** One coordinator with everything it talks to, torn down with the scope. */
    private final class Rig {
        final Host host = new Host();
        final Window window;
        final LoopbackDownloads web;
        final InstallService service;
        final InstallCoordinator coordinator;
        final List<String> alerts = new ArrayList<>();
        final List<Boolean> outcomes = new ArrayList<>();
        private final AsyncTestScope scope;

        Rig(AsyncTestScope scope, String name) throws Exception {
            this.scope = scope;
            window = new Window(Files.createDirectories(sandbox.resolve(name)));
            web = scope.own(new LoopbackDownloads());
            service = InstallTestAccess.service(web.client(), 1024 * 1024);
            InstallTestAccess.bareJvmLspZip(service); // the fake Maven bundle is two text files in a zip
            InstallTestAccess.anyJdtlsTarball(service); // the fake jdtls is a few files in a tarball
            coordinator = new InstallCoordinator(host, window, service);
            coordinator.setAlertForTest((type, message) -> alerts.add(type + ": " + message));
            scope.onClose(coordinator::shutdown);
        }

        /** Waits for the task the service's worker is on, then for what it posted to the FX thread. */
        void step() throws Exception {
            scope.awaitWorker(FxTestSupport.<ExecutorService>field(service, "exec"));
            scope.awaitFx();
        }

        /** Prerequisite probe, then the install it starts: both hops settled. */
        void settle() throws Exception {
            step();
            step();
        }

        void installServer(String id) throws Exception {
            FxTestSupport.runOnFx(() -> coordinator.installServer(id, outcomes::add));
        }

        Path dir(String sub) {
            return window.configDir.resolve(sub);
        }
    }

    private static boolean onPath(String tool) {
        return !ProcessRunner.resolveExecutable(List.of(tool)).get(0).equals(tool);
    }

    private static byte[] mavenBundle(String version) {
        return TestArchives.zip("lemminx.jar", version, "lemminx-maven.jar", version);
    }

    @Test
    void installingAServerSavesItsCommandRedetectsAndReportsSuccess() throws Exception {
        assumeTrue(onPath("java"), "the Maven pom.xml server needs java on PATH");
        try (AsyncTestScope scope = new AsyncTestScope()) {
            Rig rig = new Rig(scope, "ok");
            rig.web.serve(InstallCatalog.LEMMINX_MAVEN_ZIP_URL, mavenBundle("1"));

            rig.installServer("maven-pom");
            rig.settle();

            assertEquals(List.of(true), rig.outcomes);
            assertEquals(List.of(), rig.alerts);
            Path dest = rig.dir("plugins/lsp/maven");
            assertEquals("1", Files.readString(dest.resolve("lemminx.jar")));
            assertEquals(
                    "",
                    rig.host.settings.getMavenPomLspCommand(),
                    "Editora's own bundle needs no setting: a blank command runs it, so Reset keeps it (review 2, A3)");
            assertEquals(1, rig.window.redetected);
            String name = tr("install.lang.maven-pom");
            assertEquals(
                    List.of(
                            tr("status.install.installing", name),
                            tr("status.install.installingTool", "lemminx-maven"),
                            tr("status.install.done", name)),
                    rig.host.statuses);
        }
    }

    @Test
    void theKotlinServerSaysItsDownloadSizeFirstAndADeclineFetchesNothing() throws Exception {
        try (AsyncTestScope scope = new AsyncTestScope()) {
            Rig rig = new Rig(scope, "kotlin-declined");
            List<String> asked = new ArrayList<>();
            rig.coordinator.setConfirmForTest(message -> {
                asked.add(message);
                return false;
            });

            rig.installServer("kotlin");
            scope.awaitFx();

            assertEquals(List.of(false), rig.outcomes);
            assertEquals(List.of(tr("dialog.install.largeDownload", tr("install.lang.kotlin"), 370, 1200)), asked);
            assertEquals(List.of(), rig.web.requests(), "nothing fetched");
            assertFalse(Files.exists(rig.dir("plugins/lsp/kotlin")));
        }
    }

    @Test
    void aFailedInstallShowsTheReasonChangesNothingAndCanBeRetried() throws Exception {
        assumeTrue(onPath("java"), "the Maven pom.xml server needs java on PATH");
        try (AsyncTestScope scope = new AsyncTestScope()) {
            Rig rig = new Rig(scope, "failed");
            rig.web.status(InstallCatalog.LEMMINX_MAVEN_ZIP_URL, 404);

            rig.installServer("maven-pom");
            rig.settle();

            assertEquals(List.of(false), rig.outcomes);
            assertEquals(
                    List.of(Alert.AlertType.ERROR + ": "
                            + tr(
                                    "install.error.http",
                                    404,
                                    com.editora.install.InstallService.hostOf(InstallCatalog.LEMMINX_MAVEN_ZIP_URL))),
                    rig.alerts);
            assertEquals("", rig.host.settings.getMavenPomLspCommand(), "no command for a server that is not there");
            assertEquals(0, rig.window.redetected);
            assertEquals(
                    tr("status.install.failed", tr("install.lang.maven-pom")),
                    rig.host.statuses.get(rig.host.statuses.size() - 1));
            assertFalse(Files.exists(rig.dir("plugins")));

            // The failed run is over: a retry is a fresh install, not "already running".
            rig.web.serve(InstallCatalog.LEMMINX_MAVEN_ZIP_URL, mavenBundle("1"));
            rig.installServer("maven-pom");
            rig.settle();

            assertEquals(List.of(false, true), rig.outcomes);
            assertTrue(Files.isDirectory(rig.dir("plugins/lsp/maven")), "installed where a blank command finds it");
        }
    }

    @Test
    void aSecondTriggerWhileAnInstallRunsIsTurnedAway() throws Exception {
        assumeTrue(onPath("java"), "the Maven pom.xml server needs java on PATH");
        try (AsyncTestScope scope = new AsyncTestScope()) {
            Rig rig = new Rig(scope, "busy");
            CountDownLatch downloading = new CountDownLatch(1);
            CountDownLatch release = new CountDownLatch(1);
            scope.onClose(release::countDown);
            rig.web.serveWhenReleased(InstallCatalog.LEMMINX_MAVEN_ZIP_URL, mavenBundle("1"), downloading, release);

            rig.installServer("maven-pom");
            // Not rig.step(): the worker is about to be held by the download, and a barrier task queued
            // behind it would wait just as long.
            scope.await(downloading, "the install to reach its download");
            scope.awaitFx();

            rig.installServer("maven-pom");
            assertEquals(List.of(false), rig.outcomes, "the second request is answered at once");
            assertEquals(tr("status.install.inProgress"), rig.host.statuses.get(rig.host.statuses.size() - 1));

            release.countDown();
            rig.step();

            assertEquals(List.of(false, true), rig.outcomes);
            assertEquals(List.of(InstallCatalog.LEMMINX_MAVEN_ZIP_URL), rig.web.requests(), "downloaded once");
            assertEquals(1, rig.window.redetected);
        }
    }

    /**
     * Install: ShellCheck and shfmt (C2) downloads the pinned shfmt, checks its hash, re-applies the tool
     * support, and from then on the Bash server is told to run that copy (a blank path setting = Editora's own).
     */
    @Test
    void installingShfmtPointsTheBashServerAtTheInstalledCopy() throws Exception {
        try (AsyncTestScope scope = new AsyncTestScope()) {
            Rig rig = new Rig(scope, "shfmt");
            byte[] program = "#!/bin/sh\necho v3.14.1\n".getBytes();
            var real = InstallCatalog.pinnedTool("shfmt").orElseThrow();
            var here = InstallCatalog.currentPlatform();
            var asset = real.assetFor(here);
            rig.web.serve(asset.url(), program);
            InstallTestAccess.pinnedTools(
                    rig.service,
                    id -> Optional.of(new InstallCatalog.PinnedTool(
                            id,
                            real.version(),
                            Map.of(
                                    here,
                                    new InstallCatalog.PinnedAsset(
                                            asset.url(), InstallCatalog.sha256Hex(program), asset.packing())),
                            real.binaryName())));
            assertEquals(
                    "shfmt",
                    LspCoordinator.userBashIde(rig.host.settings, rig.window.configDir)
                            .effectiveShfmt());

            FxTestSupport.runOnFx(() -> rig.coordinator.installTools(List.of("shfmt"), rig.outcomes::add));
            rig.settle();

            assertEquals(List.of(true), rig.outcomes, String.valueOf(rig.alerts));
            assertEquals(1, rig.window.redetected);
            assertEquals(
                    InstallCatalog.installedToolPath(rig.window.configDir, "shfmt")
                            .toString(),
                    LspCoordinator.userBashIde(rig.host.settings, rig.window.configDir)
                            .effectiveShfmt(),
                    "the Bash server is pointed at the installed copy");
        }
    }

    /** Settles the service's worker hops until the trigger has reported its outcome (or a bounded number of hops). */
    private static void settleUntilReported(Rig rig) throws Exception {
        for (int i = 0; i < 12 && rig.outcomes.isEmpty(); i++) {
            rig.step();
        }
    }

    /**
     * Bash review A6: bash-language-server 5.8 needs Node.js 20, and npm only warns about an older one; the install is
     * refused before npm runs, saying which Node.js it found.
     */
    @Test
    void theBashServerIsNotInstalledOnTooOldANodeJs() throws Exception {
        try (AsyncTestScope scope = new AsyncTestScope()) {
            Rig rig = new Rig(scope, "bash-old-node");
            List<List<String>> ran = new CopyOnWriteArrayList<>();
            InstallTestAccess.packageManagers(
                    rig.service, Set.of(InstallCatalog.Prereq.NPM), () -> "v18.19.0", argv -> {
                        ran.add(argv);
                        return new ProcessRunner.Result(0, "", "");
                    });

            rig.installServer("bash");
            settleUntilReported(rig);

            assertEquals(List.of(false), rig.outcomes);
            assertEquals(List.of(), ran, "npm never ran");
            String said = tr("status.install.nodeTooOld", tr("install.lang.bash"), "20", "v18.19.0");
            assertTrue(rig.host.statuses.contains(said), String.valueOf(rig.host.statuses));
            assertEquals(List.of("WARNING: " + said), rig.alerts);
        }
    }

    /**
     * Bash review A6/C8: the Bash server installs at its pinned version, and the ShellCheck or shfmt it lacks follows
     * it — without them the server shows no problems and formats nothing.
     */
    @Test
    void theBashServerInstallsPinnedAndBringsTheMissingTool() throws Exception {
        try (AsyncTestScope scope = new AsyncTestScope()) {
            Rig rig = new Rig(scope, "bash-tools");
            List<List<String>> ran = new CopyOnWriteArrayList<>();
            InstallTestAccess.packageManagers(
                    rig.service, Set.of(InstallCatalog.Prereq.NPM), () -> "v24.18.1", argv -> {
                        ran.add(argv);
                        return new ProcessRunner.Result(0, "", "");
                    });
            byte[] program = "#!/bin/sh\necho v3.14.1\n".getBytes();
            var real = InstallCatalog.pinnedTool("shfmt").orElseThrow();
            var here = InstallCatalog.currentPlatform();
            var asset = real.assetFor(here);
            rig.web.serve(asset.url(), program);
            InstallTestAccess.pinnedTools(
                    rig.service,
                    id -> Optional.of(new InstallCatalog.PinnedTool(
                            id,
                            real.version(),
                            Map.of(
                                    here,
                                    new InstallCatalog.PinnedAsset(
                                            asset.url(), InstallCatalog.sha256Hex(program), asset.packing())),
                            real.binaryName())));
            rig.window.tools.add("shellcheck"); // only shfmt is missing

            rig.installServer("bash");
            settleUntilReported(rig);

            assertEquals(List.of(true), rig.outcomes, String.valueOf(rig.alerts));
            assertEquals(
                    List.of(List.of("npm", "install", "-g", "bash-language-server@" + InstallCatalog.BASH_LS_VERSION)),
                    ran);
            assertTrue(
                    Files.exists(InstallCatalog.installedToolPath(rig.window.configDir, "shfmt")),
                    "shfmt came with the server");
            assertEquals(List.of(asset.url()), rig.web.requests(), "ShellCheck, already there, was not fetched");
            assertEquals(2, rig.window.redetected, "after the server, and after the tool");
        }
    }

    /**
     * HTML review A2/A12: Install for HTML runs npm into Editora's own prefix at the pinned version (never
     * {@code npm -g}), even where a global copy is found, and links TypeScript's libraries where the package's HTML
     * server looks for them; the receipt names the pin. npm is faked: it lays out what it would have installed.
     */
    @Test
    void theHtmlServerInstallsPinnedIntoItsOwnPrefixWithTheTypeScriptLink() throws Exception {
        try (AsyncTestScope scope = new AsyncTestScope()) {
            Rig rig = new Rig(scope, "html-prefix");
            rig.window.lsp.add("html"); // a global vscode-langservers-extracted is on PATH, without the libraries
            List<List<String>> ran = new CopyOnWriteArrayList<>();
            InstallTestAccess.packageManagers(
                    rig.service, Set.of(InstallCatalog.Prereq.NPM), () -> "v24.18.1", argv -> {
                        ran.add(argv);
                        try {
                            InstallTestAccess.webServersLayout(Path.of(argv.get(3)), true);
                        } catch (Exception e) {
                            return new ProcessRunner.Result(1, "", e.toString());
                        }
                        return new ProcessRunner.Result(0, "", "");
                    });

            rig.installServer("html");
            settleUntilReported(rig);

            assertEquals(List.of(true), rig.outcomes, String.valueOf(rig.alerts));
            Path prefix = rig.dir(WebServerInstall.DEST);
            assertEquals(
                    List.of(InstallCatalog.npmInstallPrefixArgv(
                            prefix, List.of("vscode-langservers-extracted@" + InstallCatalog.WEB_LS_VERSION))),
                    ran,
                    "no -g: the user's global npm folder is not touched");
            Path launcher = WebServerInstall.ownLauncher(rig.window.configDir, "html");
            assertTrue(launcher != null, "the launcher a blank command now runs");
            assertFalse(WebServerInstall.typeScriptLibsMissing(
                    prefix.resolve("node_modules/vscode-langservers-extracted/bin/vscode-html-language-server")));
            var receipt = InstallReceipt.read(prefix);
            assertEquals(InstallCatalog.WEB_LS_VERSION, receipt == null ? null : receipt.version());
        }
    }

    /** npm installed the package without TypeScript: the install fails and says why, not "installed". */
    @Test
    void anHtmlInstallWithoutTypeScriptFailsAndSaysWhy() throws Exception {
        try (AsyncTestScope scope = new AsyncTestScope()) {
            Rig rig = new Rig(scope, "html-no-ts");
            rig.window.lsp.add("html");
            InstallTestAccess.packageManagers(
                    rig.service, Set.of(InstallCatalog.Prereq.NPM), () -> "v24.18.1", argv -> {
                        try {
                            Path prefix = Path.of(argv.get(3));
                            InstallTestAccess.webServersLayout(prefix, true);
                            try (var files = Files.walk(prefix.resolve("node_modules/typescript"))) {
                                for (Path f :
                                        files.sorted(Comparator.reverseOrder()).toList()) {
                                    Files.delete(f);
                                }
                            }
                        } catch (Exception e) {
                            return new ProcessRunner.Result(1, "", e.toString());
                        }
                        return new ProcessRunner.Result(0, "", "");
                    });

            rig.installServer("html");
            settleUntilReported(rig);

            assertEquals(List.of(false), rig.outcomes, String.valueOf(rig.alerts));
            assertTrue(
                    String.valueOf(rig.alerts).contains("TypeScript"),
                    "the failure names the missing libraries: " + rig.alerts);
        }
    }

    @Test
    void aServerThatIsAlreadyThereIsNotDownloadedAgain() throws Exception {
        try (AsyncTestScope scope = new AsyncTestScope()) {
            Rig rig = new Rig(scope, "present");
            rig.window.lsp.add("maven-pom");

            rig.installServer("maven-pom");
            rig.settle();

            assertEquals(List.of(true), rig.outcomes);
            assertEquals(List.of(tr("status.install.already", tr("install.lang.maven-pom"))), rig.host.statuses);
            assertEquals(List.of(), rig.web.requests());
            assertEquals(0, rig.window.redetected);
        }
    }

    /** Editora's own Maven server, as an earlier Editora left it: the jars plus the receipt of {@code version}. */
    private static void installedMavenServer(Rig rig, String version) throws Exception {
        Path dest = Files.createDirectories(rig.dir("plugins/lsp/maven"));
        Files.writeString(dest.resolve("lemminx.jar"), "old");
        new InstallReceipt("lemminx-maven", version, null).write(dest);
        rig.window.lsp.add("maven-pom");
    }

    /**
     * Doctor's Update: a server that is found is installed again at the pinned version, stopped while its folder is
     * replaced and re-detected after (which starts it on the new copy), and the new copy's receipt names the pin.
     */
    @Test
    void updateReplacesAServerThatIsThereAndRestartsIt() throws Exception {
        assumeTrue(onPath("java"), "the Maven pom.xml server needs java on PATH");
        try (AsyncTestScope scope = new AsyncTestScope()) {
            Rig rig = new Rig(scope, "update");
            installedMavenServer(rig, InstallCatalog.LEMMINX_MAVEN_VERSION);
            rig.web.serve(InstallCatalog.LEMMINX_MAVEN_ZIP_URL, mavenBundle("2"));

            FxTestSupport.runOnFx(() -> rig.coordinator.installServer("maven-pom", true, rig.outcomes::add));
            rig.settle();

            assertEquals(List.of(true), rig.outcomes, String.valueOf(rig.alerts));
            Path dest = rig.dir("plugins/lsp/maven");
            assertEquals("2", Files.readString(dest.resolve("lemminx.jar")));
            assertEquals(
                    InstallCatalog.LEMMINX_MAVEN_VERSION,
                    InstallReceipt.read(dest).version());
            assertEquals(List.of("maven-pom"), rig.window.stopped);
            assertEquals(1, rig.window.redetected, "the re-applied support starts it again on the new copy");
        }
    }

    /** A plain Install replaces Editora's copy that is older than the pin, instead of calling it installed (D8). */
    @Test
    void installReplacesAnOutdatedCopyOfEditoras() throws Exception {
        assumeTrue(onPath("java"), "the Maven pom.xml server needs java on PATH");
        try (AsyncTestScope scope = new AsyncTestScope()) {
            Rig rig = new Rig(scope, "outdated");
            installedMavenServer(rig, "0.1.0");
            rig.web.serve(InstallCatalog.LEMMINX_MAVEN_ZIP_URL, mavenBundle("2"));

            rig.installServer("maven-pom");
            rig.settle();

            assertEquals(List.of(true), rig.outcomes, String.valueOf(rig.alerts));
            assertEquals("2", Files.readString(rig.dir("plugins/lsp/maven/lemminx.jar")));
        }
    }

    /** A current copy is still "already installed" to a plain Install: only Update fetches it again. */
    @Test
    void aCurrentCopyIsNotFetchedAgainByInstall() throws Exception {
        try (AsyncTestScope scope = new AsyncTestScope()) {
            Rig rig = new Rig(scope, "current");
            installedMavenServer(rig, InstallCatalog.LEMMINX_MAVEN_VERSION);

            rig.installServer("maven-pom");
            rig.settle();

            assertEquals(List.of(true), rig.outcomes);
            assertEquals(List.of(), rig.web.requests());
            assertEquals(List.of(), rig.window.stopped);
        }
    }

    @Test
    void aServerWithNoInstallerIsReportedAsNotInstalled() throws Exception {
        try (AsyncTestScope scope = new AsyncTestScope()) {
            Rig rig = new Rig(scope, "unknown");

            rig.installServer("cobol");
            rig.installServer(null);
            rig.settle();

            assertEquals(List.of(false, false), rig.outcomes);
            assertEquals(List.of(), rig.web.requests());
            assertEquals(List.of(), rig.alerts);
        }
    }

    /** Only what is missing is installed: with the Java server present, just the debug adapter is fetched. */
    @Test
    void languageSupportInstallsOnlyTheMissingTool() throws Exception {
        try (AsyncTestScope scope = new AsyncTestScope()) {
            Rig rig = new Rig(scope, "debug-only");
            rig.window.lsp.add("java");
            String api = InstallCatalog.steps(Lang.JAVA).get(1).apiUrl();
            String vsix = "https://open-vsx.org/api/vscjava/vscode-java-debug/0.58.2/file/java-debug.vsix";
            String jar = "com.microsoft.java.debug.plugin-0.53.1.jar";
            rig.web.serve(api, "{\"files\":{\"download\":\"" + vsix + "\"}}");
            rig.web.serve(vsix, TestArchives.zip("extension/server/" + jar, "adapter"));
            assertFalse(rig.coordinator.isSupportInstalled(Lang.JAVA));

            FxTestSupport.runOnFx(() -> rig.coordinator.installSupport(Lang.JAVA, rig.outcomes::add));
            rig.settle();

            assertEquals(List.of(true), rig.outcomes);
            assertEquals(List.of(api, vsix), rig.web.requests(), "the language server was not downloaded again");
            assertEquals("adapter", Files.readString(rig.dir("plugins/dap/java/" + jar)));
            assertEquals(1, rig.window.redetected);
            assertEquals(List.of(), rig.alerts);

            // Once the window detects both, there is nothing left to do.
            rig.window.dap.add("java");
            assertTrue(rig.coordinator.isSupportInstalled(Lang.JAVA));
            FxTestSupport.runOnFx(() -> rig.coordinator.installSupport(Lang.JAVA, rig.outcomes::add));
            rig.settle();

            assertEquals(List.of(true, true), rig.outcomes);
            assertEquals(2, rig.web.requests().size());
            assertEquals(
                    tr("status.install.already", tr("install.lang.java")),
                    rig.host.statuses.get(rig.host.statuses.size() - 1));
        }
    }

    @Test
    @DisabledOnOs(OS.WINDOWS) // the tarball is extracted by a POSIX tar; the launcher is jdtls.bat there
    void installingJavaSupportPointsTheEditorAtTheExtractedLauncher() throws Exception {
        assumeTrue(onPath("tar"), "tar is not installed");
        try (AsyncTestScope scope = new AsyncTestScope()) {
            Rig rig = new Rig(scope, "java support");
            rig.host.settings.setDebugSupport(false); // on by default since 0.27.1: the hint below is for it off
            String api = InstallCatalog.steps(Lang.JAVA).get(1).apiUrl();
            String vsix = "https://open-vsx.org/api/vscjava/vscode-java-debug/0.58.2/file/java-debug.vsix";
            rig.web.serve(
                    InstallCatalog.JDTLS_TARBALL_URL,
                    TestArchives.tar()
                            .executable("bin/jdtls", "launcher")
                            .file("plugins/launcher.jar", "jar")
                            .gz());
            rig.web.serve(api, "\"" + vsix + "\"");
            rig.web.serve(
                    vsix, TestArchives.zip("extension/server/com.microsoft.java.debug.plugin-0.53.1.jar", "adapter"));

            FxTestSupport.runOnFx(() -> rig.coordinator.installSupport(Lang.JAVA, rig.outcomes::add));
            rig.settle();

            assertEquals(List.of(true), rig.outcomes, String.valueOf(rig.alerts));
            Path launcher = rig.dir("plugins/lsp/java/bin/jdtls");
            assertTrue(Files.isExecutable(launcher));
            assertEquals(
                    List.of(launcher.toString()),
                    LspServerRegistry.commandFor("java", Map.of("java", rig.host.settings.getJavaLspCommand())),
                    "the saved command is the extracted launcher — one argument, though the folder has a space");
            assertEquals(1, rig.window.redetected);
            String java = tr("install.lang.java");
            assertEquals(
                    List.of(
                            tr("status.install.installing", java),
                            tr("status.install.installingTool", "jdtls"),
                            tr("status.install.installingTool", "java-debug"),
                            // it brought a debugger while debugging is off: where to turn it on
                            tr("status.install.done", java) + " " + tr("status.install.enableDebugging")),
                    rig.host.statuses);
        }
    }

    /**
     * Update on a bundle's row (Doctor's {@code updateStep}) installs that step again although the bundle is all
     * there — and only that step: here jdtls, not the debugger beside it. The running server is stopped first.
     */
    @Test
    @DisabledOnOs(OS.WINDOWS) // the tarball is extracted by a POSIX tar; the launcher is jdtls.bat there
    void updatingOneStepOfABundleReinstallsOnlyThatStep() throws Exception {
        assumeTrue(onPath("tar"), "tar is not installed");
        try (AsyncTestScope scope = new AsyncTestScope()) {
            Rig rig = new Rig(scope, "update jdtls");
            rig.window.lsp.add("java");
            rig.window.dap.add("java");
            rig.web.serve(
                    InstallCatalog.JDTLS_TARBALL_URL,
                    TestArchives.tar()
                            .executable("bin/jdtls", "launcher")
                            .file("plugins/launcher.jar", "jar")
                            .gz());

            FxTestSupport.runOnFx(() -> rig.coordinator.installSupport(Lang.JAVA, "jdtls", rig.outcomes::add));
            rig.settle();

            assertEquals(List.of(true), rig.outcomes, String.valueOf(rig.alerts));
            assertTrue(Files.isExecutable(rig.dir("plugins/lsp/java/bin/jdtls")));
            assertEquals(List.of(InstallCatalog.JDTLS_TARBALL_URL), rig.web.requests(), "the debugger is not fetched");
            assertEquals(List.of("java"), rig.window.stopped);
        }
    }

    /** A failure in the first tool stops the run: no later download, nothing saved, nothing re-detected. */
    @Test
    @DisabledOnOs(OS.WINDOWS)
    void aLanguageInstallThatFailsPartWaySavesNothing() throws Exception {
        assumeTrue(onPath("tar"), "tar is not installed");
        try (AsyncTestScope scope = new AsyncTestScope()) {
            Rig rig = new Rig(scope, "half");
            rig.web.serve(
                    InstallCatalog.JDTLS_TARBALL_URL,
                    TestArchives.tar().file("README.md", "not the server").gz());

            FxTestSupport.runOnFx(() -> rig.coordinator.installSupport(Lang.JAVA, rig.outcomes::add));
            rig.settle();

            assertEquals(List.of(false), rig.outcomes);
            assertEquals(
                    List.of(Alert.AlertType.ERROR + ": jdtls: expected files not found after extraction"), rig.alerts);
            assertEquals("", rig.host.settings.getJavaLspCommand());
            assertEquals(0, rig.window.redetected);
            assertEquals(List.of(InstallCatalog.JDTLS_TARBALL_URL), rig.web.requests());
            assertFalse(Files.exists(rig.dir("plugins/lsp/java")));
            assertFalse(Files.exists(rig.dir("plugins/dap")));
        }
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void installingTheTypstCliPointsThePreviewAtTheExtractedBinary() throws Exception {
        assumeTrue(onPath("tar"), "tar is not installed");
        try (AsyncTestScope scope = new AsyncTestScope()) {
            Rig rig = new Rig(scope, "typst");
            var spec = InstallCatalog.archiveSpec("typst-cli").orElseThrow();
            String mine = spec.assetByPlatform().get(InstallCatalog.currentPlatform());
            String asset = "https://github.com/typst/typst/releases/download/v0.14.0/" + mine + ".tar.xz";
            rig.web.serve(spec.apiUrl(), "{\"browser_download_url\":\"" + asset + "\"}");
            rig.web.serve(
                    asset, TestArchives.tar().executable(mine + "/typst", "ELF").gz());

            FxTestSupport.runOnFx(() -> rig.coordinator.installTypstCli(rig.outcomes::add));
            rig.settle();

            assertEquals(List.of(true), rig.outcomes, String.valueOf(rig.alerts));
            assertEquals(rig.dir("plugins/typst/" + mine + "/typst").toString(), rig.host.settings.getTypstPath());
            assertEquals(1, rig.window.redetected);

            rig.window.typstCli = true;
            FxTestSupport.runOnFx(() -> rig.coordinator.installTypstCli(rig.outcomes::add));
            rig.settle();
            assertEquals(List.of(true, true), rig.outcomes);
            assertEquals(2, rig.web.requests().size(), "an installed CLI is not downloaded again");
        }
    }
}
