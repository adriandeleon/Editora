package com.editora.install;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;

import javafx.application.Platform;

import com.editora.base.Os;
import com.editora.dap.DebugAdapterLocator;
import com.editora.i18n.Messages;
import com.editora.install.InstallCatalog.Prereq;
import com.editora.install.InstallCatalog.Step;
import com.editora.io.LazyHttpClient;
import com.editora.plugin.PluginRegistry;
import com.editora.plugin.Unzip;
import com.editora.process.ProcessRunner;
import com.editora.process.ProgramArgs;
import com.editora.run.JdkToolchain;
import com.editora.run.NodeRuntimes;
import org.jspecify.annotations.Nullable;

/**
 * Runs {@link InstallCatalog} steps off the FX thread (the {@code GitService}/{@code MermaidService} idiom:
 * one daemon executor + {@link Platform#runLater} results), reusing the shared subprocess + download/unzip
 * infrastructure: {@link ProcessRunner} (npm/pip/tar, with the augmented-PATH executable resolution that
 * lets a GUI-launched app find them), {@link PluginRegistry#readCapped} for bounded HTTPS downloads, and the
 * hardened {@link Unzip} for the {@code .vsix} (ZIP) extracts. Tarballs go through the system {@code tar}.
 */
public final class InstallService {

    /**
     * Outcome of an install run: {@code ok} + a (possibly empty) error/detail {@code message}, plus the
     * resolved command for a per-OS binary install ({@code installedCommand}, the extracted binary path +
     * any suffix — the coordinator persists it into the server's Settings command; {@code null} otherwise).
     */
    public record Result(
            boolean ok, @Nullable String message, @Nullable String installedCommand, List<String> completed) {
        /** {@code completed}: the steps that did install, by id, before one failed (all of them when ok). */
        public Result {
            completed = List.copyOf(completed);
        }

        public Result(boolean ok, @Nullable String message, @Nullable String installedCommand) {
            this(ok, message, installedCommand, List.of());
        }

        public Result(boolean ok, @Nullable String message) {
            this(ok, message, null, List.of());
        }
    }

    /** Generous extraction caps for installer archives — native LS binaries (e.g. clangd) dwarf plugin caps. */
    private static final long MAX_ARCHIVE_ENTRY_BYTES = 512L * 1024 * 1024;

    private static final long MAX_ARCHIVE_TOTAL_BYTES = 1024L * 1024 * 1024;
    private static final int MAX_ARCHIVE_ENTRIES = 100_000;

    /** A bounded cap on any single download (vsix/tarball/JSON) so a hostile/oversized response can't OOM. */
    private static final long MAX_DOWNLOAD_BYTES = 200L * 1024 * 1024;

    private static final Logger LOG = Logger.getLogger(InstallService.class.getName());

    private static final Duration NET_TIMEOUT = Duration.ofMinutes(3);
    /** npm/pip can take minutes (compiling/native deps); generous but bounded. */
    private static final Duration CMD_TIMEOUT = Duration.ofMinutes(10);

    private final ExecutorService exec = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "install-service");
        t.setDaemon(true);
        return t;
    });

    /** Built by the first download, not with the service (a {@code MainController} field initializer). */
    private final LazyHttpClient client;

    /** The download under way, which {@link #cancel} ends; null between downloads. */
    private volatile @Nullable GuardedDownload current;

    /** Set by {@link #cancel}: the install under way stops at its next download or step. */
    private volatile boolean cancelRequested;

    /** Told (on the install thread) how much of the download under way has arrived, of its size (-1: unknown). */
    private volatile java.util.function.@Nullable BiConsumer<Long, Long> onProgress;

    /** Sets {@link #onProgress}. */
    public void setOnProgress(java.util.function.@Nullable BiConsumer<Long, Long> progress) {
        this.onProgress = progress;
    }

    /**
     * Stops the install under way: its download ends at once, and no later step runs. A stalled download used to
     * leave no way out but restarting Editora (LSP/DAP review 2026-12-06, M18). A command already running (npm,
     * pip, go install) runs to its own end or timeout first.
     */
    public void cancel() {
        cancelRequested = true;
        GuardedDownload d = current;
        if (d != null) {
            d.cancel();
        }
    }

    /** {@code resp}'s body, watched for stalls and cancelling, its progress reported ({@link GuardedDownload}). */
    private GuardedDownload guarded(HttpResponse<InputStream> resp) {
        long size = resp.headers().firstValueAsLong("content-length").orElse(-1);
        GuardedDownload d = new GuardedDownload(resp.body(), size, onProgress);
        current = d;
        if (cancelRequested) {
            d.cancel();
        }
        return d;
    }

    /** {@code e}, from reading {@code d}, as what the user is told: stalled or cancelled, in their language. */
    private static Exception readFailure(GuardedDownload d, @Nullable String url, Exception e) {
        GuardedDownload.Ended why = d.ended();
        if (why == GuardedDownload.Ended.STALLED) {
            return new InstallException(Messages.tr("install.error.stalled", hostOf(url)));
        }
        if (why == GuardedDownload.Ended.CANCELLED) {
            return new InstallException(Messages.tr("install.error.cancelled"));
        }
        return e;
    }

    /** The host part of {@code url}, for a message; the whole of it when it has none. */
    public static String hostOf(@Nullable String url) {
        if (url == null) {
            return "";
        }
        try {
            String host = URI.create(url).getHost();
            return host == null ? url : host;
        } catch (IllegalArgumentException e) {
            return url;
        }
    }

    /**
     * What the user is told for an install that failed with {@code e}: a connection that could not be made is said as
     * one (the connection, or a proxy), in their language, not as a bare {@code java.net.ConnectException} (U11).
     */
    static String failureText(Exception e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof java.net.ConnectException
                    || t instanceof java.net.UnknownHostException
                    || t instanceof java.net.http.HttpConnectTimeoutException
                    || t instanceof java.net.NoRouteToHostException) {
                return Messages.tr("install.error.unreachable", String.valueOf(t.getMessage()));
            }
            if (t instanceof java.net.http.HttpTimeoutException) {
                return Messages.tr("install.error.timeout");
            }
            if (t.getCause() == t) {
                break;
            }
        }
        return e.getMessage() == null ? e.toString() : e.getMessage();
    }

    /** The cap one download is held to ({@link #MAX_DOWNLOAD_BYTES} in production). */
    private final long maxDownloadBytes;

    public InstallService() {
        this(LazyHttpClient.following(Duration.ofSeconds(20)), MAX_DOWNLOAD_BYTES);
    }

    /**
     * Test seam: the client the downloads go through and the size one download may reach, so a test can
     * answer the catalog's URLs from a loopback server and reach the cap with a small body. The URL rules in
     * {@link #download} are not part of the seam — they apply to every instance.
     */
    InstallService(LazyHttpClient client, long maxDownloadBytes) {
        this.client = client;
        this.maxDownloadBytes = maxDownloadBytes;
    }

    /** The JDK home chosen in Settings → Build Tools (blank = none); the JVM servers run and are smoke-tested on it. */
    private volatile Supplier<String> jdkHome = () -> "";

    /** Wires the Settings → Build Tools JDK: it satisfies the {@link Prereq#JAVA} prerequisite and runs the
     *  post-install smoke, so a machine with no {@code java} on PATH can still install the Maven server (C4). */
    public void setJdkHomeSupplier(Supplier<String> jdkHome) {
        this.jdkHome = jdkHome == null ? () -> "" : jdkHome;
    }

    /** The Node.js chosen in Settings → Build Tools → Node.js (blank = none): npm installs run with it (A105). */
    private volatile Supplier<String> nodeSetting = () -> "";

    /**
     * Wires the Settings Node.js: npm is looked for beside it as well as on PATH, an npm install runs with its bin
     * folder first on PATH (npm's own {@code #!/usr/bin/env node} needs that), and a Node.js floor is checked
     * against it — the Node.js the installed servers then run on.
     */
    public void setNodeSettingSupplier(Supplier<String> nodeSetting) {
        this.nodeSetting = nodeSetting == null ? () -> "" : nodeSetting;
    }

    /** The Settings Node.js, or null when none is chosen. */
    private NodeRuntimes.@Nullable NodeRuntime settingsNode() {
        String setting;
        try {
            setting = nodeSetting.get();
        } catch (RuntimeException e) {
            return null;
        }
        return setting == null || setting.isBlank() ? null : NodeRuntimes.resolveLocal(null, null, "", setting);
    }

    /** The bin folder of the Settings Node.js when it names one by its path, else null. */
    @Nullable
    Path settingsNodeBin() {
        NodeRuntimes.NodeRuntime node = settingsNode();
        return node == null ? null : node.binDir().orElse(null);
    }

    /** npm beside the Node.js in {@code nodeBin} ({@code npm.cmd} first on Windows, as on PATH), or null. Pure. */
    static @Nullable Path npmBeside(@Nullable Path nodeBin, boolean windows, Predicate<Path> isFile) {
        if (nodeBin == null) {
            return null;
        }
        for (String name : windows ? List.of("npm.cmd", "npm.exe", "npm.bat") : List.of("npm")) {
            Path npm = nodeBin.resolve(name);
            if (isFile.test(npm)) {
                return npm;
            }
        }
        return null;
    }

    /** Whether npm is on PATH or beside the Settings Node.js. File lookups. */
    boolean npmFound() {
        return onPath("npm") || npmBeside(settingsNodeBin(), windows(), Files::isRegularFile) != null;
    }

    private static boolean windows() {
        return Os.isWindows();
    }

    /**
     * An npm command line as it runs: with a Settings Node.js, npm beside it when there is one, and that Node.js's
     * bin folder first on PATH; otherwise as given (npm from PATH). The PATH entry is empty when nothing is added.
     */
    static Map.Entry<List<String>, String> npmCommand(
            List<String> argv, @Nullable Path nodeBin, boolean windows, Predicate<Path> isFile) {
        if (nodeBin == null || argv.isEmpty() || !"npm".equals(argv.get(0))) {
            return Map.entry(argv, "");
        }
        Path npm = npmBeside(nodeBin, windows, isFile);
        List<String> out = new ArrayList<>(argv);
        if (npm != null) {
            out.set(0, npm.toString());
        }
        return Map.entry(List.copyOf(out), nodeBin.toString());
    }

    /** The configured JDK's {@code java} executable, or {@code ""} when none is set or it has none. */
    private String jdkJava() {
        String home;
        try {
            home = jdkHome.get();
        } catch (RuntimeException e) {
            return "";
        }
        return home == null || home.isBlank() ? "" : JdkToolchain.javaExecutable(home);
    }

    /** Probes which {@link Prereq}s are present on the augmented PATH, off-thread; posts the set on FX. */
    public void detectPrereqs(Consumer<Set<Prereq>> onResult) {
        exec.submit(() -> {
            Set<Prereq> fixed = prereqsForTest;
            if (fixed != null) {
                Platform.runLater(() -> onResult.accept(fixed));
                return;
            }
            Set<Prereq> have = EnumSet.noneOf(Prereq.class);
            if (npmFound()) {
                have.add(Prereq.NPM);
            }
            if (onPath("python3") || onPath("python")) {
                have.add(Prereq.PYTHON);
            }
            if (onPath("tar")) {
                have.add(Prereq.TAR);
            }
            if (onPath("go")) {
                have.add(Prereq.GO);
            }
            if (onPath("gem")) {
                have.add(Prereq.RUBY);
            }
            if (onPath("dotnet")) {
                have.add(Prereq.DOTNET);
            }
            if (onPath("rustup")) {
                have.add(Prereq.RUSTUP);
            }
            if (onPath("composer")) {
                have.add(Prereq.COMPOSER);
            }
            if (onPath("java") || !jdkJava().isBlank()) {
                have.add(Prereq.JAVA); // the Settings → Build Tools JDK counts: the packaged runtime has no java
            }
            Set<Prereq> result = Set.copyOf(have);
            Platform.runLater(() -> onResult.accept(result));
        });
    }

    /** Test seam: the prerequisites {@link #detectPrereqs} reports instead of looking on PATH (null: look). */
    private volatile @Nullable Set<Prereq> prereqsForTest;

    void setPrereqsForTest(@Nullable Set<Prereq> present) {
        this.prereqsForTest = present == null ? null : Set.copyOf(present);
    }

    /** What {@code node --version} prints on the augmented PATH ({@code v24.18.1}), or null; a test answers itself. */
    private volatile Supplier<@Nullable String> nodeVersion = this::probeNodeVersion;

    void setNodeVersionForTest(Supplier<@Nullable String> version) {
        this.nodeVersion = Objects.requireNonNull(version, "version");
    }

    /**
     * Asks the Node.js on the augmented PATH for its version, off-thread, and posts what it printed (null when it
     * does not run) on the FX thread: the {@code npm install} of a server with a {@link InstallCatalog#nodeFloor}
     * waits for it.
     */
    public void detectNodeVersion(Consumer<@Nullable String> onResult) {
        exec.submit(() -> {
            String version;
            try {
                version = nodeVersion.get();
            } catch (RuntimeException e) {
                version = null;
            }
            String found = version;
            Platform.runLater(() -> onResult.accept(found));
        });
    }

    @Nullable
    String probeNodeVersion() {
        NodeRuntimes.NodeRuntime node = settingsNode(); // what the installed server runs on (A105)
        List<String> argv = node == null ? List.of("node", "--version") : node.argv(List.of("--version"));
        ProcessRunner.Result r = ProcessRunner.run(null, Duration.ofSeconds(10), argv);
        return r.ok() && r.out() != null && !r.out().isBlank() ? r.out().strip() : null;
    }

    /**
     * Installs {@code steps} (already filtered to the missing ones) into {@code configDir}, off-thread.
     * {@code onStepStart} is fired (on the FX thread) with each step's id just before it runs, and a final
     * {@link Result} is posted on the FX thread.
     */
    public void install(List<Step> steps, Path configDir, Consumer<String> onStepStart, Consumer<Result> onResult) {
        exec.submit(() -> {
            Result result = installSync(steps, configDir, id -> Platform.runLater(() -> onStepStart.accept(id)));
            Platform.runLater(() -> onResult.accept(result));
        });
    }

    /**
     * Runs {@code steps} on the calling thread and returns the outcome — what {@link #install} does on its
     * worker, without the FX hand-off. {@code onStepStart} is called on this thread. Never throws: a failed
     * step ends the run with a not-ok {@link Result} carrying its message.
     */
    Result installSync(List<Step> steps, Path configDir, Consumer<String> onStepStart) {
        cancelRequested = false;
        List<String> completed = new ArrayList<>();
        try {
            String installedCommand = null;
            String note = "";
            for (Step s : steps) {
                if (cancelRequested) {
                    throw new InstallException(Messages.tr("install.error.cancelled"));
                }
                onStepStart.accept(s.id());
                fellBackTo = null;
                String cmd = runStep(s, configDir);
                if (fellBackTo == null) { // a fallback installed nothing of its own to describe
                    writeReceipt(s, configDir);
                } else {
                    note = fellBackTo;
                }
                if (cmd != null) {
                    installedCommand = cmd;
                }
                completed.add(s.id());
            }
            return new Result(true, note, installedCommand, completed);
        } catch (InstallException e) {
            return new Result(false, e.getMessage(), null, completed);
        } catch (Exception e) {
            return new Result(false, failureText(e), null, completed);
        }
    }

    /**
     * Records which version a pinned step just installed ({@link InstallReceipt}), so a later Editora that moves the
     * pin can tell this copy is older. A receipt that cannot be written does not fail the install: the copy works,
     * and Doctor reads its version from the files where it can.
     */
    private static void writeReceipt(Step s, Path configDir) {
        PinnedVersions.forStep(s.id()).ifPresent(pin -> {
            try {
                new InstallReceipt(pin.stepId(), pin.version(), Instant.now())
                        .write(configDir.resolve(s.destSubpath()));
            } catch (IOException | RuntimeException e) {
                LOG.log(Level.WARNING, "could not record the installed version of " + s.id(), e);
            }
        });
    }

    /** Stops the worker (window dispose). */
    public void shutdown() {
        exec.shutdownNow();
        client.close();
    }

    // --- step execution ------------------------------------------------------------------------

    /** Runs one step; returns the resolved server command for an ARCHIVE step, else {@code null}. */
    private @Nullable String runStep(Step s, Path configDir) throws Exception {
        switch (s.kind()) {
            case NPM_GLOBAL -> {
                runNpm(InstallCatalog.npmInstallGlobalArgv(s.npmPackages()), s.id());
                checkNpmGlobalFound(s);
            }
            case NPM_PREFIX -> installNpmPrefix(s, configDir);
            case PIP_TARGET -> {
                Path dest = configDir.resolve(s.destSubpath());
                Files.createDirectories(dest);
                String python = onPath("python3") ? "python3" : "python";
                // Python is on PATH but pip need not be (Debian/Ubuntu ship it separately): say that, rather than
                // the bare "No module named pip" of the install itself.
                if (!ProcessRunner.runInUserLocale(null, CMD_TIMEOUT, List.of(python, "-m", "pip", "--version"))
                        .ok()) {
                    throw new InstallException(s.id() + ": pip is not available for " + python
                            + " — install pip (on Debian or Ubuntu, the python3-pip package), then try again");
                }
                runCommand(InstallCatalog.pipInstallTargetArgv(python, dest, s.pipPackage()), s.id());
            }
            case VSIX -> installVsix(s, configDir);
            case TARBALL -> installTarball(s, configDir);
            case TOOL_COMMAND -> runCommand(s.npmPackages(), s.id()); // argv carried in npmPackages
            case PUPPETEER_BROWSER -> installPuppeteerChrome(s);
            case ARCHIVE -> {
                return installArchive(s, configDir);
            }
            case JVM_LSP_ZIP -> {
                return installJvmLspZip(s, configDir);
            }
            case PINNED_TOOL -> {
                return installPinnedTool(s, configDir);
            }
            case JVM_LSP_JAR -> {
                return installJvmLspJar(s, configDir);
            }
            case COURSIER_LSP -> {
                return installCoursierLsp(s, configDir);
            }
            case PINNED_SERVER -> {
                return installPinnedServer(s, configDir);
            }
        }
        return null;
    }

    /** Where pinned-tool recipes come from ({@link InstallCatalog#pinnedTool}); a test supplies its own. */
    private Function<String, Optional<InstallCatalog.PinnedTool>> pinnedTools = InstallCatalog::pinnedTool;

    /** Test seam for {@link #pinnedTools}: recipes whose hashes match a test's own small archives. */
    void setPinnedToolsForTest(Function<String, Optional<InstallCatalog.PinnedTool>> recipes) {
        this.pinnedTools = recipes;
    }

    /**
     * Downloads a pinned tool's asset for this platform, refuses it unless its SHA-256 is the one in the recipe,
     * and puts the program at {@code <dest>/<binary>}, executable. Returns the program's path.
     */
    private String installPinnedTool(Step s, Path configDir) throws Exception {
        InstallCatalog.PinnedTool tool = pinnedTools.apply(s.id()).orElse(null);
        if (tool == null) {
            throw new InstallException(s.id() + ": no recipe");
        }
        InstallCatalog.Platform platform = InstallCatalog.currentPlatform();
        InstallCatalog.PinnedAsset asset = tool.assetFor(platform);
        if (asset == null) {
            throw new InstallException(s.id() + ": no prebuilt binary for this OS/architecture");
        }
        byte[] data = download(asset.url());
        String actual = InstallCatalog.sha256Hex(data);
        if (!actual.equalsIgnoreCase(asset.sha256())) {
            throw new InstallException(s.id() + ": the download does not match its published checksum (expected "
                    + asset.sha256() + ", got " + actual + ") — not installed");
        }
        String fileName = InstallCatalog.toolFileName(tool.id(), platform);
        // The program inside an archive: the asset's own name for it (lemminx's zips name it per platform),
        // matched exactly — a prefix took any sibling such as "lemminx.log" for the server.
        String member = asset.member() != null ? withoutExe(asset.member()) : tool.binaryName();
        boolean smoke = InstallCatalog.LEMMINX_STEP.equals(tool.id());
        Path dest = configDir.resolve(s.destSubpath());
        try {
            installPinnedProgram(s, asset, data, member, fileName, dest, smoke);
        } catch (Unrunnable e) {
            String fallback = javaLemminx(configDir);
            if (fallback == null) {
                throw new InstallException(s.id() + ": the downloaded server cannot run on this system (" + e.reason
                        + ") — not installed. The pom.xml (Maven) server runs lemminx on Java: once it is"
                        + " installed, installing XML again uses it instead.");
            }
            LOG.warning(s.id() + " cannot run here (" + e.reason + "); XML uses the Java lemminx instead");
            if (InstallCatalog.LEMMINX_STEP.equals(tool.id())) {
                XmlServerInstall.recordJavaFallback(dest, e.reason); // a blank XML command keeps the Java lemminx (A8)
            }
            fellBackTo = e.reason;
            return fallback;
        }
        return dest.resolve(fileName).toString();
    }

    /** Set by a step that installed nothing of its own but pointed its server at another (the reason why). */
    private @Nullable String fellBackTo;

    /** A program that was unpacked and checked but does not run here (an old glibc, another architecture). */
    private static final class Unrunnable extends Exception {
        private static final long serialVersionUID = 1L;

        final String reason;

        Unrunnable(String reason) {
            super(reason, null, false, false);
            this.reason = reason;
        }
    }

    /**
     * The Java lemminx the pom.xml server's bundle holds, as a launch command, when that bundle is installed and
     * complete under {@code configDir}; else null. It serves plain XML as the native build does (its jars unsigned at
     * install, so RELAX NG completion works: review 4, A31), if at the bundle's lemminx release — what vscode-xml
     * falls back to where its binary cannot run. Its classpath names lemminx's own jars only ({@link
     * XmlServerInstall#javaLemminxCommand}): on the bundle's whole folder lemminx-maven joined in and resolved an
     * untrusted pom, running its plugins.
     */
    static @Nullable String javaLemminx(Path configDir) {
        String sub = InstallCatalog.serverInstall("maven-pom").orElse(List.of()).stream()
                .map(Step::destSubpath)
                .findFirst()
                .orElse(null);
        if (sub == null) {
            return null;
        }
        Path dir = configDir.resolve(sub);
        return Files.isDirectory(dir) && MavenServerInstall.complete(dir)
                ? XmlServerInstall.javaLemminxCommand(dir)
                : null;
    }

    private static String withoutExe(String name) {
        return name.endsWith(".exe") ? name.substring(0, name.length() - 4) : name;
    }

    /**
     * Unpacks a checked download into a staging folder as {@code <dest>/<fileName>}, checks the program's own
     * hash where the recipe has one and, with {@code smoke}, that it answers a request, then swaps it in.
     */
    private void installPinnedProgram(
            Step s,
            InstallCatalog.PinnedAsset asset,
            byte[] data,
            String member,
            String fileName,
            Path dest,
            boolean smoke)
            throws Exception {
        replaceInstall(dest, staged -> {
            Path program = staged.resolve(fileName);
            if (asset.packing() == InstallCatalog.Packing.RAW) {
                Files.write(program, data);
            } else if (asset.packing() == InstallCatalog.Packing.GZ) {
                Files.write(program, gunzip(data));
            } else {
                Path unpacked = Files.createDirectory(staged.resolve(".unpacked"));
                String suffix = asset.packing() == InstallCatalog.Packing.ZIP ? ".zip" : ".tar.gz";
                extractArchive(s, suffix, data, unpacked);
                Path found = findBinary(unpacked, member, false);
                if (found == null) {
                    throw new InstallException(s.id() + ": '" + member + "' not found in the download");
                }
                Files.copy(found, program);
                deleteRecursively(unpacked);
            }
            if (asset.memberSha256() != null) {
                String actual = sha256Of(program);
                if (!actual.equalsIgnoreCase(asset.memberSha256())) {
                    throw new InstallException(s.id() + ": the unpacked program does not match its published checksum"
                            + " (expected " + asset.memberSha256() + ", got " + actual + ") — not installed");
                }
            }
            makeExecutable(program);
            if (smoke) {
                // A native build can be the right file and still not run here — lemminx needs glibc 2.34, so it
                // installed "fine" on older Linux and then crash-looped on every XML file.
                Optional<String> failed = nativeLspSmoke.check(List.of(program.toString()), staged);
                if (failed.isPresent()) {
                    throw new Unrunnable(failed.get());
                }
            }
            return null;
        });
    }

    /** Lower-case hex SHA-256 of a file, read in chunks. */
    private static String sha256Of(Path file) throws IOException {
        MessageDigest sha;
        try {
            sha = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available", e);
        }
        try (InputStream in = Files.newInputStream(file)) {
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) {
                sha.update(buf, 0, n);
            }
        }
        return HexFormat.of().formatHex(sha.digest());
    }

    /** The jars a {@link InstallCatalog.Kind#JVM_LSP_ZIP} step adds beside its bundle, by step id; a test supplies its own. */
    private Function<String, List<InstallCatalog.JvmLspJar>> jvmLspExtraJars = InstallCatalog::jvmLspExtraJars;

    /** The request a freshly extracted JVM server must answer before it counts as installed; a test supplies its own. */
    @FunctionalInterface
    interface JvmLspSmokeCheck {
        /** Why the server launched by {@code argv} (whose jars are in {@code dir}) failed, or empty when it answered. */
        Optional<String> check(List<String> argv, Path dir);
    }

    private JvmLspSmokeCheck jvmLspSmoke = (argv, dir) -> JvmLspSmoke.hoverCheck(argv);

    /** Test seam for {@link #jvmLspExtraJars}: recipes whose hashes match a test's own bytes, or none. */
    void setJvmLspExtraJarsForTest(Function<String, List<InstallCatalog.JvmLspJar>> recipes) {
        this.jvmLspExtraJars = recipes;
    }

    /** The request a freshly unpacked native server must answer (initialize: does it run here?); a test supplies its own. */
    private JvmLspSmokeCheck nativeLspSmoke = (argv, dir) -> JvmLspSmoke.initializeCheck(argv, Duration.ofSeconds(30));

    /** Test seam for {@link #nativeLspSmoke}: a verdict without a process. */
    void setNativeLspSmokeForTest(JvmLspSmokeCheck smoke) {
        this.nativeLspSmoke = smoke;
    }

    /** Test seam for {@link #jvmLspSmoke}: a verdict without a process. */
    void setJvmLspSmokeForTest(JvmLspSmokeCheck smoke) {
        this.jvmLspSmoke = smoke;
    }

    /**
     * Downloads the self-contained JVM LSP bundle ({@code directUrl}), extracts it into the config dir, adds the
     * pinned jars the bundle leaves out ({@link InstallCatalog#jvmLspExtraJars}, each refused unless its SHA-256
     * is the catalog's), proves the server answers a request ({@link JvmLspSmoke}) and returns the
     * {@code java -cp "<dir>/*" <mainClass>} launch command. All of it happens in the staging folder: a bundle
     * that fails any of these leaves the previous install (or nothing) in place.
     */
    private String installJvmLspZip(Step s, Path configDir) throws Exception {
        byte[] data = download(s.directUrl());
        List<InstallCatalog.JvmLspJar> extras = jvmLspExtraJars.apply(s.id());
        List<byte[]> extraData = new ArrayList<>();
        for (InstallCatalog.JvmLspJar jar : extras) {
            byte[] bytes = download(jar.url());
            String actual = InstallCatalog.sha256Hex(bytes);
            if (!actual.equalsIgnoreCase(jar.sha256())) {
                throw new InstallException(s.id() + ": " + jar.fileName()
                        + " does not match its published checksum (expected " + jar.sha256() + ", got " + actual
                        + ") — not installed");
            }
            extraData.add(bytes);
        }
        Path dest = configDir.resolve(s.destSubpath());
        replaceInstall(dest, staged -> {
            Unzip.extract(
                    new ByteArrayInputStream(data),
                    staged,
                    MAX_ARCHIVE_ENTRY_BYTES,
                    MAX_ARCHIVE_TOTAL_BYTES,
                    MAX_ARCHIVE_ENTRIES);
            // The launch command is a "<dir>/*" classpath, so the jars have to be at the top. A body that is
            // not a zip at all (an error page served with 200) reads as an archive with no entries — without
            // this check that was a "successful" install of an empty folder.
            if (!hasTopLevelJar(staged)) {
                throw new InstallException(s.id() + ": no jar found in the downloaded bundle");
            }
            for (int i = 0; i < extras.size(); i++) {
                Files.write(staged.resolve(extras.get(i).fileName()), extraData.get(i));
            }
            // Eclipse's signature on the lemminx jar kept its RELAX NG plugin from loading beside the unsigned Jing
            // : the jars are unsigned here, after their checks and before the smoke test.
            if (InstallCatalog.LEMMINX_MAVEN_STEP.equals(s.id())) {
                JarSignatures.ensureUnsigned(staged);
            }
            // A bundle that starts and says it is ready can still fail every request inside the server (the
            // upstream zip without its `provided` jars did, for a whole release): ask it one before swapping it in.
            List<String> argv = new ArrayList<>(ProgramArgs.commandLine(
                    InstallCatalog.jvmClasspathCommand(staged, InstallCatalog.LEMMINX_MAIN_CLASS)));
            String java = jdkJava();
            if (!java.isBlank() && !argv.isEmpty() && "java".equals(argv.get(0))) {
                argv.set(0, java); // the same JDK the coordinator runs the server on (JvmServerCommand.withJdk)
            }
            Optional<String> failed = jvmLspSmoke.check(List.copyOf(argv), staged);
            if (failed.isPresent()) {
                throw new InstallException(s.id() + ": the server was extracted but could not answer a request ("
                        + failed.get() + ") — not installed");
            }
            return null;
        });
        return InstallCatalog.jvmClasspathCommand(dest, InstallCatalog.LEMMINX_MAIN_CLASS);
    }

    /** Where server-jar recipes come from ({@link InstallCatalog#jvmLspJar}); a test supplies its own. */
    private Function<String, Optional<InstallCatalog.JvmLspJar>> jvmLspJars = InstallCatalog::jvmLspJar;

    /** Test seam for {@link #jvmLspJars}: a recipe whose hash matches a test's own bytes. */
    void setJvmLspJarsForTest(Function<String, Optional<InstallCatalog.JvmLspJar>> recipes) {
        this.jvmLspJars = recipes;
    }

    /**
     * Downloads a pinned server jar to disk as it arrives (the Spring Boot server's is about 98 MB, too much to
     * hold in memory), refuses it unless its SHA-256 is the recipe's, puts it at {@code <dest>/<file>} and returns
     * the {@code java <options> -jar "<file>"} launch command.
     */
    private String installJvmLspJar(Step s, Path configDir) throws Exception {
        InstallCatalog.JvmLspJar jar = jvmLspJars.apply(s.id()).orElse(null);
        if (jar == null) {
            throw new InstallException(s.id() + ": no recipe");
        }
        Path dest = configDir.resolve(s.destSubpath());
        Path parent = Objects.requireNonNull(dest.getParent(), "an install folder has a parent");
        Files.createDirectories(parent);
        Path part = Files.createTempFile(parent, "." + s.id() + "-download", ".part");
        try {
            String actual = downloadTo(jar.url(), part, maxDownloadBytes);
            if (!actual.equalsIgnoreCase(jar.sha256())) {
                throw new InstallException(s.id() + ": the download does not match its published checksum (expected "
                        + jar.sha256() + ", got " + actual + ") — not installed");
            }
            replaceInstall(dest, staged -> {
                Files.move(part, staged.resolve(jar.fileName()), StandardCopyOption.REPLACE_EXISTING);
                return null;
            });
        } finally {
            deleteQuietly(part);
        }
        return InstallCatalog.jvmJarCommand(dest.resolve(jar.fileName()), jar.jvmOptions());
    }

    /** Where coursier-resolved server recipes come from ({@link InstallCatalog#coursierLsp}); a test supplies its own. */
    private Function<String, Optional<InstallCatalog.CoursierLsp>> coursierLsps = InstallCatalog::coursierLsp;

    /** The coursier launcher a {@link InstallCatalog.Kind#COURSIER_LSP} step downloads; a test supplies its own. */
    private InstallCatalog.PinnedTool coursierTool = InstallCatalog.COURSIER_TOOL;

    /** Test seam: a coursier "release" whose hash matches a test's own launcher, and the server it resolves. */
    void setCoursierForTest(
            InstallCatalog.PinnedTool tool, Function<String, Optional<InstallCatalog.CoursierLsp>> recipes) {
        this.coursierTool = tool;
        this.coursierLsps = recipes;
    }

    /**
     * Installs a server published only as Maven artifacts (Metals): downloads coursier's pinned launcher for this
     * platform and refuses it unless its SHA-256 matches, runs {@code cs fetch <artifact>} with coursier's cache
     * inside the staging folder, copies every jar it names into {@code <dest>/lib}, and keeps {@code cs} beside
     * them. Returns the {@code java … -cp "<lib>/*" <mainClass>} launch command. Nothing outside the config dir
     * is written: the cache is the staging folder's, and goes with it.
     */
    private String installCoursierLsp(Step s, Path configDir) throws Exception {
        InstallCatalog.CoursierLsp server = coursierLsps.apply(s.id()).orElse(null);
        if (server == null) {
            throw new InstallException(s.id() + ": no recipe");
        }
        InstallCatalog.Platform platform = InstallCatalog.currentPlatform();
        InstallCatalog.PinnedAsset asset = coursierTool.assetFor(platform);
        if (asset == null) {
            throw new InstallException(s.id() + ": coursier publishes no launcher for this OS/architecture");
        }
        byte[] data = download(asset.url());
        String actual = InstallCatalog.sha256Hex(data);
        if (!actual.equalsIgnoreCase(asset.sha256())) {
            throw new InstallException(s.id() + ": the coursier download does not match its published checksum"
                    + " (expected " + asset.sha256() + ", got " + actual + ") — not installed");
        }
        String csName = platform == InstallCatalog.Platform.WIN_X64
                ? coursierTool.binaryName() + ".exe"
                : coursierTool.binaryName();
        Path dest = configDir.resolve(s.destSubpath());
        replaceInstall(dest, staged -> {
            Path cs = staged.resolve(csName);
            switch (asset.packing()) {
                case GZ -> Files.write(cs, gunzip(data));
                case RAW -> Files.write(cs, data);
                default -> {
                    Path unpacked = Files.createDirectory(staged.resolve(".unpacked"));
                    extractArchive(
                            s, asset.packing() == InstallCatalog.Packing.ZIP ? ".zip" : ".tar.gz", data, unpacked);
                    // Windows' zip holds cs-x86_64-pc-win32.exe: the launcher is named for its platform.
                    Path found = findBinary(unpacked, coursierTool.binaryName(), true);
                    if (found == null) {
                        throw new InstallException(s.id() + ": 'cs' not found in the coursier download");
                    }
                    Files.copy(found, cs);
                    deleteRecursively(unpacked);
                }
            }
            makeExecutable(cs);
            Path cache = Files.createDirectory(staged.resolve(".coursier-cache"));
            ProcessRunner.Result fetched = ProcessRunner.run(
                    staged,
                    CMD_TIMEOUT,
                    InstallCatalog.coursierFetchArgv(cs.toString(), server.artifact()),
                    Map.of("COURSIER_CACHE", cache.toString()));
            if (!fetched.ok()) {
                throw new InstallException(s.id() + ": coursier could not resolve " + server.artifact() + ": "
                        + (fetched.message().isBlank() ? "command failed" : fetched.message()));
            }
            Path lib = Files.createDirectory(staged.resolve("lib"));
            int copied = copyFetchedJars(fetched.out(), lib);
            deleteRecursively(cache);
            if (copied == 0) {
                throw new InstallException(s.id() + ": coursier resolved no jars for " + server.artifact());
            }
            return null;
        });
        return InstallCatalog.coursierLspCommand(dest.resolve("lib"), server);
    }

    /**
     * Copies each jar {@code cs fetch} printed (one path a line) into {@code lib}; a second jar with a name
     * already taken gets a numbered prefix, since the {@code lib/*} classpath needs them all. Returns how many.
     */
    static int copyFetchedJars(String fetchOutput, Path lib) throws IOException {
        int copied = 0;
        Set<String> names = new HashSet<>();
        for (String line : fetchOutput == null ? new String[0] : fetchOutput.split("\\R")) {
            String path = line.strip();
            if (!path.endsWith(".jar")) {
                continue; // coursier's progress lines go to stderr; anything else here is not a jar
            }
            Path jar = Path.of(path);
            if (!Files.isRegularFile(jar)) {
                continue;
            }
            String name = jar.getFileName().toString();
            String target = name;
            for (int i = 2; !names.add(target); i++) {
                target = i + "-" + name;
            }
            Files.copy(jar, lib.resolve(target));
            copied++;
        }
        return copied;
    }

    private static byte[] gunzip(byte[] data) throws IOException {
        try (var in = new GZIPInputStream(new ByteArrayInputStream(data))) {
            return in.readAllBytes();
        }
    }

    /** Where pinned server distributions come from ({@link InstallCatalog#pinnedServer}); a test supplies its own. */
    private Function<String, Optional<InstallCatalog.PinnedServer>> pinnedServers = InstallCatalog::pinnedServer;

    /** Test seam for {@link #pinnedServers}: a recipe whose hash matches a test's own small archive. */
    void setPinnedServersForTest(Function<String, Optional<InstallCatalog.PinnedServer>> recipes) {
        this.pinnedServers = recipes;
    }

    /**
     * Streams a pinned server distribution for this platform to a file beside its install folder (a few hundred
     * MB: not into memory, nor into a {@code /tmp} that may be RAM), refuses it unless its SHA-256 is the
     * recipe's, unpacks it with the system {@code tar} and returns its launcher's command.
     */
    private String installPinnedServer(Step s, Path configDir) throws Exception {
        InstallCatalog.PinnedServer server = pinnedServers.apply(s.id()).orElse(null);
        if (server == null) {
            throw new InstallException(s.id() + ": no recipe");
        }
        InstallCatalog.PinnedAsset asset = server.assetFor(InstallCatalog.currentPlatform());
        if (asset == null) {
            throw new InstallException(s.id() + ": no prebuilt server for this OS/architecture");
        }
        Path dest = configDir.resolve(s.destSubpath());
        Files.createDirectories(dest.getParent());
        Path archive = Files.createTempFile(dest.getParent(), "." + s.id() + "-download", ".part");
        try {
            String actual = downloadTo(asset.url(), archive, server.maxBytes());
            if (!actual.equalsIgnoreCase(asset.sha256())) {
                throw new InstallException(s.id() + ": the download does not match its published checksum (expected "
                        + asset.sha256() + ", got " + actual + ") — not installed");
            }
            boolean unzipHere = asset.packing() == InstallCatalog.Packing.ZIP && unzipsItself();
            Path launcherInInstall = replaceInstall(dest, staged -> {
                if (unzipHere) {
                    unzipWithPrograms(archive, staged, server.maxBytes());
                } else {
                    ProcessRunner.Result r = ProcessRunner.runInUserLocale(
                            null, CMD_TIMEOUT, InstallCatalog.tarExtractArgvAuto(archive, staged));
                    if (!r.ok()) {
                        throw new InstallException(s.id() + ": tar failed — " + r.message());
                    }
                }
                Path launcher = findBinary(staged, server.launcher(), false);
                if (launcher == null) {
                    throw new InstallException(s.id() + ": '" + server.launcher() + "' not found in the download");
                }
                makeExecutable(launcher);
                return staged.relativize(launcher);
            });
            Path launcherPath = Objects.requireNonNull(launcherInInstall, "the unpack step returns the launcher");
            return InstallCatalog.binaryCommand(dest.resolve(launcherPath.toString()), server.arguments());
        } finally {
            deleteQuietly(archive);
        }
    }

    /** Whether a pinned zip is unpacked by Editora rather than the system tar: on Linux, whose GNU tar reads no zip. */
    private static boolean unzipsItself() {
        InstallCatalog.Platform p = InstallCatalog.currentPlatform();
        return p == InstallCatalog.Platform.LINUX_X64 || p == InstallCatalog.Platform.LINUX_ARM;
    }

    /**
     * Unpacks zip {@code archive} into {@code dest} (at most {@code maxBytes} in all, one file at most that), then
     * makes the programs it holds runnable — the files of every {@code bin} and {@code adapter} folder — since a zip
     * read in Java keeps no file modes (CodeLLDB's adapter and its LLDB's {@code lldb-server}).
     */
    static void unzipWithPrograms(Path archive, Path dest, long maxBytes) throws IOException {
        try (InputStream in = Files.newInputStream(archive)) {
            Unzip.extract(in, dest, maxBytes, maxBytes * 4, 50_000);
        }
        try (Stream<Path> all = Files.walk(dest)) {
            for (Path f : (Iterable<Path>) all.filter(Files::isRegularFile)::iterator) {
                Path parent = f.getParent();
                String folder = parent == null || parent.getFileName() == null
                        ? ""
                        : parent.getFileName().toString();
                if (folder.equals("bin") || folder.equals("adapter")) {
                    makeExecutable(f);
                }
            }
        }
    }

    /**
     * Downloads {@code url} into {@code file} (at most {@code maxBytes}) and returns its SHA-256, computed as it
     * arrives. The same URL rules as {@link #download}.
     */
    private String downloadTo(String url, Path file, long maxBytes) throws Exception {
        if (!PluginRegistry.isHttps(url)) {
            throw new InstallException("download url must be https: " + url);
        }
        if (!InstallCatalog.isTrustedDownloadUrl(url)) {
            throw new InstallException("download host is not one the install catalog uses: " + url);
        }
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(NET_TIMEOUT)
                .header("User-Agent", "Editora")
                .GET()
                .build();
        HttpResponse<InputStream> resp = client.get().send(req, HttpResponse.BodyHandlers.ofInputStream());
        if (resp.statusCode() / 100 != 2) {
            resp.body().close();
            throw new InstallException(Messages.tr("install.error.http", resp.statusCode(), hostOf(url)));
        }
        MessageDigest sha;
        try {
            sha = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available", e);
        }
        long total = 0;
        GuardedDownload d = guarded(resp);
        try (InputStream in = d;
                OutputStream out = Files.newOutputStream(file)) {
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > maxBytes) {
                    throw new InstallException("download larger than " + maxBytes + " bytes: " + url);
                }
                sha.update(buf, 0, n);
                out.write(buf, 0, n);
            }
        } catch (IOException e) {
            throw readFailure(d, url, e);
        } finally {
            current = null;
        }
        return HexFormat.of().formatHex(sha.digest());
    }

    private static boolean hasTopLevelJar(Path dir) throws IOException {
        try (Stream<Path> list = Files.list(dir)) {
            return list.anyMatch(
                    p -> Files.isRegularFile(p) && p.getFileName().toString().endsWith(".jar"));
        }
    }

    /** Prefix of the folder an install is unpacked into, beside its destination, until it has passed its checks. */
    static final String STAGING_PREFIX = ".installing-";

    /** Unpacks an install into {@code staged} and checks it; throws to reject it. */
    @FunctionalInterface
    private interface Unpack<T> {
        @Nullable
        T into(Path staged) throws Exception;
    }

    /**
     * Replaces the install at {@code dest} with what {@code unpack} produces — but only once {@code unpack}
     * has returned, i.e. the archive extracted completely and passed its checks.
     *
     * <p>Archives used to be extracted straight into {@code dest} after deleting what was there. An archive
     * that then turned out to be truncated, hostile or simply not the tool left a half-unpacked folder — one
     * holding {@code bin/jdtls} is detected as an installed server from then on — and had already destroyed
     * the working version. Now the work happens in a folder beside {@code dest} (same volume, so the swap is
     * a rename) and a failure leaves {@code dest} exactly as it was.
     */
    private static <T> @Nullable T replaceInstall(Path dest, Unpack<T> unpack) throws Exception {
        Path target = dest.toAbsolutePath();
        Path parent = target.getParent();
        if (parent == null) {
            throw new IOException("cannot install into a filesystem root: " + target);
        }
        Files.createDirectories(parent);
        String prefix = STAGING_PREFIX + target.getFileName() + "-";
        sweepAbandonedStaging(parent, prefix);
        // A short tag: the staging name is part of every extracted path, and Windows paths are finite.
        String tag = prefix + Integer.toHexString(ThreadLocalRandom.current().nextInt());
        Path staged = Files.createDirectory(parent.resolve(tag));
        try {
            T result = unpack.into(staged);
            swapIn(staged, target, parent.resolve(tag + ".old"));
            return result;
        } finally {
            deleteRecursively(staged);
        }
    }

    /** How long a staging folder may sit before it is taken for the remains of an install that was killed. */
    private static final Duration STAGING_ABANDONED_AFTER = Duration.ofDays(1);

    /**
     * Removes staging folders for this destination left by an install the app did not live to finish. Old
     * ones only: another window may be installing the same tool right now.
     */
    private static void sweepAbandonedStaging(Path parent, String prefix) {
        Instant cutoff = Instant.now().minus(STAGING_ABANDONED_AFTER);
        List<Path> abandoned;
        try (Stream<Path> list = Files.list(parent)) {
            abandoned = list.filter(p -> p.getFileName().toString().startsWith(prefix))
                    .filter(p -> {
                        try {
                            return Files.getLastModifiedTime(p, LinkOption.NOFOLLOW_LINKS)
                                    .toInstant()
                                    .isBefore(cutoff);
                        } catch (IOException e) {
                            return false;
                        }
                    })
                    .toList();
        } catch (IOException e) {
            return;
        }
        abandoned.forEach(InstallService::deleteRecursively);
    }

    /** Puts {@code staged} where {@code dest} is; the previous install comes back if that fails. */
    private static void swapIn(Path staged, Path dest, Path aside) throws IOException {
        boolean previous = false;
        if (Files.exists(dest, LinkOption.NOFOLLOW_LINKS)) {
            moveAside(dest, aside);
            previous = true;
        }
        try {
            Files.move(staged, dest);
        } catch (IOException e) {
            if (previous) {
                try {
                    Files.move(aside, dest);
                } catch (IOException ignored) {
                    // left under its staging name rather than deleted
                }
            }
            throw new IOException("could not replace the existing install at " + dest + ": " + e, e);
        }
        if (previous) {
            deleteRecursively(aside);
        }
    }

    /** How long a just-stopped server gets to let go of its files before the old install counts as in use. */
    static final int ASIDE_ATTEMPTS = 10;

    static final long ASIDE_WAIT_MILLIS = 300;

    /**
     * Renames the old install out of the way. On Windows a file another process holds open cannot be renamed:
     * a server stopped a moment ago may still be letting go, so it is tried again for a few seconds. Then the
     * install is refused and the old copy left whole. Deleting it in place instead, as before, could stop part
     * way through and leave neither copy.
     */
    static void moveAside(Path dest, Path aside) throws IOException {
        IOException last = null;
        for (int attempt = 0; attempt < ASIDE_ATTEMPTS; attempt++) {
            try {
                Files.move(dest, aside);
                return;
            } catch (IOException busy) {
                last = busy;
                try {
                    Thread.sleep(ASIDE_WAIT_MILLIS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        throw new IOException(
                "the existing install at " + dest + " is in use by another window or program; close it and try again",
                last);
    }

    /** Downloads + extracts a per-OS binary archive; returns the resolved server command (binary + suffix). */
    private String installArchive(Step s, Path configDir) throws Exception {
        InstallCatalog.ArchiveSpec spec = InstallCatalog.archiveSpec(s.id()).orElse(null);
        if (spec == null) {
            throw new InstallException(s.id() + ": no archive recipe");
        }
        String asset = spec.assetByPlatform().get(InstallCatalog.currentPlatform());
        if (asset == null) {
            throw new InstallException(s.id() + ": no prebuilt binary for this OS/architecture");
        }
        String json = new String(download(spec.apiUrl()), StandardCharsets.UTF_8);
        String url = pickArchiveUrl(json, asset);
        if (url == null) {
            throw new InstallException(s.id() + ": no download asset matched '" + asset + "'");
        }
        byte[] data = download(url);
        verifyPublished(s.id(), json, url, data);
        Path dest = configDir.resolve(s.destSubpath());
        Path binaryInInstall = replaceInstall(dest, staged -> {
            extractArchive(s, url, data, staged);
            Path binary = findBinary(staged, spec.binaryName(), spec.binaryPrefix());
            if (binary == null) {
                throw new InstallException(s.id() + ": '" + spec.binaryName() + "' not found after extraction");
            }
            makeExecutable(binary);
            return staged.relativize(binary);
        });
        Path binaryPath = Objects.requireNonNull(binaryInInstall, "the unpack step returns the binary");
        return InstallCatalog.binaryCommand(dest.resolve(binaryPath.toString()), spec.commandSuffix());
    }

    /** Extracts a downloaded binary archive (by the suffix of the URL it came from) into {@code dest}. */
    private void extractArchive(Step s, String url, byte[] data, Path dest) throws Exception {
        if (url.endsWith(".tar.gz") || url.endsWith(".tgz")) {
            Path tmp = Files.createTempFile("editora-dl", ".tar.gz");
            try {
                Files.write(tmp, data);
                ProcessRunner.Result r =
                        ProcessRunner.runInUserLocale(null, CMD_TIMEOUT, InstallCatalog.tarExtractArgv(tmp, dest));
                if (!r.ok()) {
                    throw new InstallException(s.id() + ": tar failed — " + r.message());
                }
            } finally {
                deleteQuietly(tmp);
            }
        } else if (url.endsWith(".tar.xz") || url.endsWith(".txz")) {
            // xz-compressed tarball (e.g. the typst CLI). System tar with -xf auto-detects xz (bsdtar/liblzma
            // on macOS, GNU tar + xz on Linux); the TAR prereq covers it.
            Path tmp = Files.createTempFile("editora-dl", ".tar.xz");
            try {
                Files.write(tmp, data);
                ProcessRunner.Result r =
                        ProcessRunner.runInUserLocale(null, CMD_TIMEOUT, InstallCatalog.tarExtractArgvAuto(tmp, dest));
                if (!r.ok()) {
                    throw new InstallException(s.id() + ": tar failed — " + r.message());
                }
            } finally {
                deleteQuietly(tmp);
            }
        } else {
            Unzip.extract(
                    new ByteArrayInputStream(data),
                    dest,
                    MAX_ARCHIVE_ENTRY_BYTES,
                    MAX_ARCHIVE_TOTAL_BYTES,
                    MAX_ARCHIVE_ENTRIES);
        }
    }

    /** Every archive suffix {@link #installArchive} can extract. The {@code .tar.xz}/{@code .txz} pair was
     *  missing here although its extraction branch existed, so the Typst CLI — published only as
     *  {@code .tar.xz} for Linux and macOS — never matched and "no download asset" was all an install said. */
    private static final Pattern ARCHIVE_URL =
            Pattern.compile("https://[^\"\\s]+?(?:\\.zip|\\.tar\\.gz|\\.tgz|\\.tar\\.xz|\\.txz)");

    /** The first archive URL (.zip/.tar.gz/.tgz/.tar.xz/.txz) in {@code json} that contains {@code substr} —
     *  skips the sibling {@code .sha256}/{@code .sig} checksum URLs that also contain the per-platform
     *  substring. */
    static @Nullable String pickArchiveUrl(String json, String substr) {
        Matcher m = ARCHIVE_URL.matcher(json == null ? "" : json);
        while (m.find()) {
            if (m.group().contains(substr)) {
                return m.group();
            }
        }
        return null;
    }

    /** Walks {@code dest} for the LS binary (exact or {@code prefix} match; tolerates a Windows extension). */
    static @Nullable Path findBinary(Path dest, String name, boolean prefix) throws IOException {
        try (Stream<Path> s = Files.walk(dest)) {
            return s.filter(Files::isRegularFile)
                    .filter(p -> linkStaysInside(dest, p))
                    .filter(p -> {
                        String f = p.getFileName().toString();
                        String base = f.endsWith(".exe") || f.endsWith(".bat") || f.endsWith(".cmd")
                                ? f.substring(0, f.lastIndexOf('.'))
                                : f;
                        return prefix ? base.startsWith(name) : base.equals(name);
                    })
                    .min(Comparator.comparingInt(p -> p.toString().length()))
                    .orElse(null);
        }
    }

    /**
     * False for a symbolic link that leads out of {@code root}. A tarball may carry links, and
     * {@code Files.isRegularFile} follows them: an entry named like the binary but linked to a file elsewhere
     * was taken for the binary, so that file was marked executable and the link became the server's command.
     * A link to another file of the same install (a stable name for a versioned binary) is fine.
     */
    private static boolean linkStaysInside(Path root, Path p) {
        if (!Files.isSymbolicLink(p)) {
            return true;
        }
        try {
            return p.toRealPath().startsWith(root.toRealPath());
        } catch (IOException e) {
            return false;
        }
    }

    /** Best-effort {@code chmod +x} (zip extraction drops the Unix exec bit); no-op on Windows. */
    static void makeExecutable(Path file) {
        try {
            var perms = new HashSet<>(Files.getPosixFilePermissions(file));
            perms.add(PosixFilePermission.OWNER_EXECUTE);
            perms.add(PosixFilePermission.GROUP_EXECUTE);
            perms.add(PosixFilePermission.OTHERS_EXECUTE);
            Files.setPosixFilePermissions(file, perms);
        } catch (UnsupportedOperationException | IOException ignored) {
            // Windows (no POSIX perms) or a transient FS error — the launcher resolves it regardless
        }
    }

    /**
     * Test seam: runs a package manager's command line ({@code npm install -g …}) with a folder to put first on PATH
     * ({@code ""}: none); a test records it instead.
     */
    private volatile BiFunction<List<String>, String, ProcessRunner.Result> commands =
            (argv, pathFirst) -> pathFirst.isEmpty()
                    ? ProcessRunner.runInUserLocale(null, CMD_TIMEOUT, argv)
                    : ProcessRunner.runInUserLocale(
                            null,
                            CMD_TIMEOUT,
                            argv,
                            Map.of("PATH", pathFirst + File.pathSeparator + ProcessRunner.augmentedPath()));

    /**
     * Fakes the package managers. A faked {@code npm -g} puts no program anywhere, so its servers count as found
     * afterwards ({@link #checkNpmGlobalFound}) unless a test says otherwise with {@link #setNpmProgramFoundForTest}.
     */
    void setCommandsForTest(Function<List<String>, ProcessRunner.Result> commands) {
        Objects.requireNonNull(commands, "commands");
        this.commands = (argv, pathFirst) -> commands.apply(argv);
        this.npmProgramFound = serverId -> true;
    }

    /** As {@link #setCommandsForTest} with the folder put first on PATH ({@code ""}: none). */
    void setCommandsWithPathForTest(BiFunction<List<String>, String, ProcessRunner.Result> commands) {
        this.commands = Objects.requireNonNull(commands, "commands");
        this.npmProgramFound = serverId -> true;
    }

    /** Whether a server's default program is where Editora looks for it: PATH, then the Settings Node.js (A203). */
    private volatile Predicate<String> npmProgramFound = this::defaultProgramFound;

    /** Test seam for {@link #npmProgramFound}, after {@link #setCommandsForTest}; null: the real check. */
    void setNpmProgramFoundForTest(java.util.function.@Nullable Predicate<String> found) {
        this.npmProgramFound = found == null ? this::defaultProgramFound : found;
    }

    private boolean defaultProgramFound(String serverId) {
        return NpmServerBins.defaultProgramFound(serverId, nodeSettingOrBlank());
    }

    private String nodeSettingOrBlank() {
        try {
            String setting = nodeSetting.get();
            return setting == null ? "" : setting;
        } catch (RuntimeException e) {
            return "";
        }
    }

    /**
     * After {@code npm install -g}: each of the step's servers must now be found where Editora looks — PATH, then the
     * Settings Node.js's bin folder. An npm configured with a global folder of its own puts them elsewhere, and Install
     * said "installed" while nothing changed; now it fails, saying where npm put them.
     */
    private void checkNpmGlobalFound(Step s) throws InstallException {
        for (String serverId : InstallCatalog.serversOfStep(s.id())) {
            if (!npmProgramFound.test(serverId)) {
                throw new InstallException(s.id() + ": npm installed it, but Editora does not find "
                        + NpmServerBins.defaultProgram(serverId) + " — npm put it in " + npmGlobalBin()
                        + ". Add that folder to PATH, or choose the Node.js there in Settings → Build Tools → Node.js,"
                        + " then try again");
            }
        }
    }

    /** npm's global bin folder ({@code npm prefix -g}, its {@code bin} outside Windows), as npm says it. */
    private String npmGlobalBin() {
        Map.Entry<List<String>, String> cmd =
                npmCommand(List.of("npm", "prefix", "-g"), settingsNodeBin(), windows(), Files::isRegularFile);
        ProcessRunner.Result r = commands.apply(cmd.getKey(), cmd.getValue());
        String prefix = r.ok() ? r.out().strip() : "";
        if (prefix.isEmpty() || prefix.contains("\n")) {
            return "npm's global folder (npm prefix -g)";
        }
        return windows() ? prefix : prefix + "/bin";
    }

    /** An npm command, run with the Settings Node.js when one is chosen ({@link #npmCommand}). */
    private void runNpm(List<String> argv, String id) throws InstallException {
        Map.Entry<List<String>, String> cmd = npmCommand(argv, settingsNodeBin(), windows(), Files::isRegularFile);
        runCommand(cmd.getKey(), id, cmd.getValue());
    }

    /**
     * Runs one package-manager command (npm/pip/gem/go/dotnet/rustup/composer). In the user's locale, not the
     * parse-stable C one: the output is only ever shown, and several of these (RubyGems, a JVM-based tool)
     * fail on non-ASCII package metadata or install paths when forced to ASCII.
     */
    private void runCommand(@Nullable List<String> argv, String id) throws InstallException {
        runCommand(argv, id, "");
    }

    private void runCommand(@Nullable List<String> argv, String id, String pathFirst) throws InstallException {
        if (argv == null || argv.isEmpty()) {
            throw new InstallException(id + ": no command");
        }
        ProcessRunner.Result r = commands.apply(argv, pathFirst);
        if (!r.ok()) {
            throw new InstallException(id + ": " + (r.message().isBlank() ? "command failed" : r.message()));
        }
    }

    /**
     * {@code npm install --prefix} into the step's own folder under the config dir (npm updates it in place, keeping
     * its lockfile), then, for the HTML/CSS/JSON package, the link its HTML server needs to find TypeScript's
     * libraries ({@link WebServerInstall#linkTypeScriptLibs}).
     */
    private void installNpmPrefix(Step s, Path configDir) throws Exception {
        Path dest = configDir.resolve(s.destSubpath());
        Files.createDirectories(dest);
        runNpm(InstallCatalog.npmInstallPrefixArgv(dest, s.npmPackages()), s.id());
        if (InstallCatalog.WEB_LS_PACKAGE.equals(s.id())) {
            try {
                WebServerInstall.linkTypeScriptLibs(dest);
            } catch (IOException | RuntimeException e) {
                throw new InstallException(s.id() + ": installed, but its HTML server cannot be given TypeScript's"
                        + " libraries (" + e.getMessage() + ")");
            }
        }
    }

    /**
     * Installs the headless Chrome mmdc renders with. Run from mmdc's own global dir (resolved via
     * {@code npm root -g}) so {@code npx puppeteer} picks mmdc's Puppeteer — and therefore the exact Chrome
     * version it expects — instead of a freshly-fetched latest that would leave a version mismatch.
     */
    private void installPuppeteerChrome(Step s) throws InstallException {
        Path cwd = null;
        try {
            ProcessRunner.Result root = ProcessRunner.run(null, CMD_TIMEOUT, List.of("npm", "root", "-g"));
            if (root.ok() && root.out() != null && !root.out().isBlank()) {
                Path mmdcDir =
                        Path.of(root.out().strip()).resolve("@mermaid-js").resolve("mermaid-cli");
                if (Files.isDirectory(mmdcDir)) {
                    cwd = mmdcDir;
                }
            }
        } catch (Exception ignore) {
            // fall back to the default working dir (npx fetches its own puppeteer)
        }
        ProcessRunner.Result r = ProcessRunner.runInUserLocale(cwd, CMD_TIMEOUT, s.npmPackages());
        if (!r.ok()) {
            throw new InstallException(s.id() + ": " + (r.message().isBlank() ? "command failed" : r.message()));
        }
    }

    private void installVsix(Step s, Path configDir) throws Exception {
        Resolved where = resolveDownload(s);
        byte[] vsix = download(where.url());
        verifyPublished(s.id(), where.json(), where.url(), vsix);
        Path tmp = Files.createTempDirectory("editora-vsix");
        try {
            Unzip.extract(new ByteArrayInputStream(vsix), tmp);
            Path dest = configDir.resolve(s.destSubpath());
            Files.createDirectories(dest);
            if (s.extractJarOnly()) {
                Path jar = findJavaDebugJar(tmp);
                if (jar == null) {
                    throw new InstallException(s.id() + ": plugin jar not found in the downloaded extension");
                }
                // Replace any previous copy so the newest version wins on auto-detect.
                try (Stream<Path> existing = Files.list(dest)) {
                    existing.filter(p ->
                                    DebugAdapterLocator.matches(p.getFileName().toString()))
                            .forEach(InstallService::deleteQuietly);
                }
                Files.copy(jar, dest.resolve(jar.getFileName().toString()));
            } else {
                copyTree(tmp, dest);
            }
        } finally {
            deleteRecursively(tmp);
        }
    }

    /** The SHA-256 a js-debug tarball must have ({@link InstallCatalog#JS_DEBUG_SHA256}); a test supplies its own. */
    private @Nullable String jsDebugSha256 = InstallCatalog.JS_DEBUG_SHA256;

    /** Test seam: the checksum a test's own js-debug tarball has. */
    void setJsDebugSha256ForTest(@Nullable String sha256) {
        this.jsDebugSha256 = sha256;
    }

    /** The SHA-256 the jdtls tarball must have ({@link InstallCatalog#JDTLS_SHA256}); a test supplies its own. */
    private @Nullable String jdtlsSha256 = InstallCatalog.JDTLS_SHA256;

    /** Test seam: the checksum a test's own jdtls tarball has. */
    void setJdtlsSha256ForTest(@Nullable String sha256) {
        this.jdtlsSha256 = sha256;
    }

    private void installTarball(Step s, Path configDir) throws Exception {
        Resolved where = resolveDownload(s);
        byte[] tgz = download(where.url());
        String pinned = switch (s.id()) {
            case "js-debug" -> jsDebugSha256;
            case "jdtls" -> jdtlsSha256;
            default -> null;
        };
        String refused = InstallCatalog.checksumProblem(s.id(), tgz, pinned);
        if (refused != null) {
            throw new InstallException(refused);
        }
        verifyPublished(s.id(), where.json(), where.url(), tgz);
        Path tmpFile = Files.createTempFile("editora-dl", ".tar.gz");
        Path dest = configDir.resolve(s.destSubpath());
        try {
            Files.write(tmpFile, tgz);
            // Replaces any previous copy, so a re-install is clean and the newest version wins — once the
            // new one has extracted completely and holds what it should.
            replaceInstall(dest, staged -> {
                ProcessRunner.Result r = ProcessRunner.runInUserLocale(
                        null, CMD_TIMEOUT, InstallCatalog.tarExtractArgv(tmpFile, staged));
                if (!r.ok()) {
                    throw new InstallException(s.id() + ": tar failed — " + r.message());
                }
                if (!verifyTarball(s, staged)) {
                    throw new InstallException(s.id() + ": expected files not found after extraction");
                }
                return null;
            });
        } finally {
            deleteQuietly(tmpFile);
        }
    }

    /** A step's download URL, and the release metadata it was found in (null for a direct URL). */
    private record Resolved(String url, @Nullable String json) {}

    /** Resolves a step's download URL: direct ({@code directUrl}), else the asset matched in the API JSON. */
    private Resolved resolveDownload(Step s) throws Exception {
        if (s.directUrl() != null) {
            return new Resolved(s.directUrl(), null);
        }
        String json = new String(download(s.apiUrl()), StandardCharsets.UTF_8);
        String url = InstallCatalog.firstMatch(json, s.assetPattern());
        if (url == null) {
            throw new InstallException(s.id() + ": no download asset found at " + s.apiUrl());
        }
        return new Resolved(url, json);
    }

    /**
     * Refuses {@code data}, downloaded from {@code url}, unless it has the SHA-256 its publisher lists for it in the
     * release metadata {@code json} ({@link InstallCatalog#publishedSha256}): GitHub, Open VSX and HashiCorp all do.
     * A release that lists none is installed as before, and the log says so.
     */
    private void verifyPublished(String stepId, @Nullable String json, String url, byte[] data) throws Exception {
        InstallCatalog.PublishedSha256 published = InstallCatalog.publishedSha256(json, url);
        String expected = published.sha256();
        String name = url.substring(url.lastIndexOf('/') + 1);
        if (expected == null && published.sumsUrl() != null) {
            String sums = new String(download(published.sumsUrl()), StandardCharsets.UTF_8);
            expected = InstallCatalog.sha256FromSums(sums, name);
            if (expected == null) {
                throw new InstallException(
                        stepId + ": " + name + " is not in the checksums its publisher lists — not installed");
            }
        }
        if (expected == null) {
            LOG.info(() -> stepId + ": the release lists no checksum for " + name + "; installed unverified");
            return;
        }
        String actual = InstallCatalog.sha256Hex(data);
        if (!actual.equalsIgnoreCase(expected)) {
            throw new InstallException(
                    stepId + ": " + name + " does not match the SHA-256 its publisher lists (expected " + expected
                            + ", got " + actual + ") — not installed");
        }
    }

    /**
     * Downloads the pinned Lombok jar ({@link InstallCatalog#LOMBOK}) into {@code dir}, refusing it unless its
     * SHA-256 is the catalog's, and returns where it is. Written beside its final name and moved, so a failed
     * download never leaves a half jar for jdtls to load.
     */
    public Path installLombok(Path dir) throws Exception {
        return installLombok(dir, InstallCatalog.LOMBOK);
    }

    /** As above, for the recipe {@code jar} (a test's own hash). */
    Path installLombok(Path dir, InstallCatalog.JvmLspJar jar) throws Exception {
        byte[] bytes = download(jar.url());
        String actual = InstallCatalog.sha256Hex(bytes);
        if (!actual.equalsIgnoreCase(jar.sha256())) {
            throw new InstallException(jar.fileName() + " does not match its published checksum (expected "
                    + jar.sha256() + ", got " + actual + ") — not installed");
        }
        Files.createDirectories(dir);
        Path target = dir.resolve(jar.fileName());
        Path part = dir.resolve(jar.fileName() + ".part");
        Files.write(part, bytes);
        Files.move(part, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        return target;
    }

    private byte[] download(@Nullable String url) throws Exception {
        if (!PluginRegistry.isHttps(url)) {
            throw new InstallException("download url must be https: " + url);
        }
        if (!InstallCatalog.isTrustedDownloadUrl(url)) {
            throw new InstallException("download host is not one the install catalog uses: " + url);
        }
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(NET_TIMEOUT)
                .header("User-Agent", "Editora")
                .GET()
                .build();
        HttpResponse<InputStream> resp = client.get().send(req, HttpResponse.BodyHandlers.ofInputStream());
        if (resp.statusCode() / 100 != 2) {
            resp.body().close();
            throw new InstallException(Messages.tr("install.error.http", resp.statusCode(), hostOf(url)));
        }
        GuardedDownload d = guarded(resp);
        try (InputStream in = d) {
            return PluginRegistry.readCapped(in, maxDownloadBytes);
        } catch (IOException e) {
            throw readFailure(d, url, e);
        } finally {
            current = null;
        }
    }

    // --- helpers -------------------------------------------------------------------------------

    /** True if {@code exe} resolves to an executable on the augmented PATH (rewritten by resolveExecutable). */
    private static boolean onPath(String exe) {
        return !ProcessRunner.resolveExecutable(List.of(exe)).get(0).equals(exe);
    }

    private static @Nullable Path findJavaDebugJar(Path root) throws IOException {
        try (Stream<Path> s = Files.walk(root)) {
            return s.filter(Files::isRegularFile)
                    .filter(p -> DebugAdapterLocator.matches(p.getFileName().toString()))
                    .max(Comparator.comparing(p -> p.getFileName().toString()))
                    .orElse(null);
        }
    }

    private static boolean verifyTarball(Step s, Path dest) throws IOException {
        String entry = s.verifyEntry();
        if (entry == null) {
            return true;
        }
        if (entry.contains("/")) {
            // A specific relative launcher path, e.g. bin/jdtls (or its Windows .bat variant).
            return Files.exists(dest.resolve(entry)) || Files.exists(dest.resolve(entry + ".bat"));
        }
        // A bare file name to find anywhere beneath dest, e.g. dapDebugServer.js.
        try (Stream<Path> walk = Files.walk(dest)) {
            return walk.anyMatch(p -> p.getFileName().toString().equals(entry));
        }
    }

    private static void copyTree(Path src, Path dest) throws IOException {
        try (Stream<Path> walk = Files.walk(src)) {
            for (Path p : (Iterable<Path>) walk::iterator) {
                Path target = dest.resolve(src.relativize(p).toString());
                if (Files.isDirectory(p)) {
                    Files.createDirectories(target);
                } else {
                    Files.createDirectories(target.getParent());
                    Files.copy(p, target, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    private static void deleteRecursively(Path dir) {
        if (dir == null || !Files.exists(dir)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(InstallService::deleteQuietly);
        } catch (IOException ignored) {
            // best effort — leftovers don't break the install
        }
    }

    private static void deleteQuietly(Path p) {
        try {
            Files.deleteIfExists(p);
        } catch (IOException ignored) {
            // best effort
        }
    }

    /** Internal checked failure carrying a user-facing message. */
    private static final class InstallException extends Exception {
        InstallException(String message) {
            super(message);
        }
    }
}
