// Build-time AOT-cache step for the `dist` profile (run by exec-maven-plugin with the build JDK).
//
// jpackage has already produced a jlink'd APP_IMAGE (phase 1). This helper:
//   1. trains a full-GUI AOT cache against the image's own runtime (so classes match the shipped
//      runtime exactly, path-independently) and drops it at $APPDIR/editora.aot — the launcher .cfg
//      already references it via -XX:AOTCache=$APPDIR/editora.aot;
//   2. strips the runtime's bin/ (the footprint we deferred from jLinkOptions so bin/java stayed
//      available for training — the jpackage native launcher uses libjli, never bin/java);
//   3. for an installer build, wraps the prepared image into the DMG/MSI/DEB via `jpackage
//      --app-image`; for an APP_IMAGE build, just copies the image to the destination.
//
// FAILURE-TOLERANT: training/inject/strip are best-effort — if the runner has no usable display and
// training fails, the build continues and the app simply ships without the cache (a missing
// -XX:AOTCache file degrades gracefully to a normal, uncached start). Only the installer wrap, the
// actual deliverable, fails the build on error.
//
// Args: <imageDir> <appName> <appVersion> <publicVersion> <installerType> <iconPath|-> <destDir> <moduleMain>
//   Run via:  java scripts/aot_build.java target/aot-image Editora 1.0.0 1.0.0 DMG branding/editora.icns target/dist com.editora/com.editora.Launcher
//
// <appVersion> is what's handed to jpackage's own --app-version flag on BOTH jpackage invocations (the
// app-image build, already done by the time this runs, and this file's own DMG/MSI/DEB wrap below) —
// jpackage rejects a version whose first number is zero/negative, so on a pre-1.0 <publicVersion> (e.g.
// 0.9.0) the caller (pom.xml's os-mac profile) passes a bumped placeholder here (e.g. 1.9.0) instead.
// <publicVersion> is the TRUE release version; on macOS it's rewritten back into the app's Info.plist
// (see fixMacBundleMetadata) before the DMG wrap, so the placeholder never reaches the delivered app.

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

public class aot_build {

    /** Installer types whose jpackage wrap is handed {@code --license-file} (see {@code wrapInstaller}). */
    private static final Set<String> INSTALLERS_WITH_LICENSE_FILE = Set.of("DEB", "RPM", "MSI", "EXE");

    public static void main(String[] rawArgs) throws Exception {
        if (rawArgs.length < 8) {
            System.err.println(
                    "[aot] usage: imageDir appName appVersion publicVersion installerType iconPath destDir moduleMain");
            System.exit(2);
        }
        Path imageDir   = Path.of(rawArgs[0]);
        String appName  = rawArgs[1];
        String appVer   = rawArgs[2];
        String publicVer = rawArgs[3];
        String type     = rawArgs[4];
        String icon     = rawArgs[5];
        Path destDir    = Path.of(rawArgs[6]);
        String module   = rawArgs[7];

        if (!Files.isDirectory(imageDir)) {
            System.err.println("[aot] image dir not found: " + imageDir + " — skipping AOT step");
            return; // nothing to do; let the build proceed
        }

        // --- locate the image's java + its $APPDIR (the dir holding <appName>.cfg) ---
        boolean win = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
        Path imageJava = find(imageDir, win ? "java.exe" : "java", p -> p.getParent() != null
                && p.getParent().getFileName().toString().equals("bin"));
        Path cfg = find(imageDir, appName + ".cfg", p -> true);

        // --- 0) JNA's native library beside the app, where the launcher's jna.boot.library.path finds it ---
        if (imageJava != null && cfg != null) {
            stageJnaDispatchFromImage(imageJava.getParent().getParent(), cfg.getParent());
        }

        // --- 1) train the AOT cache (best-effort) ---
        if (imageJava != null && cfg != null) {
            Path appDir = cfg.getParent();
            Path aot = appDir.resolve("editora.aot");
            trainBestEffort(imageJava, aot, module);
            if (Files.isRegularFile(aot)) {
                long mb = Files.size(aot) / (1024 * 1024);
                System.out.println("[aot] cache present: " + aot + " (" + mb + " MB)");
                summarize("✅ AOT cache trained (" + mb + " MB)");
            } else {
                reportNoCache("training produced no cache file");
            }
        } else {
            System.out.println("[aot] could not locate image java/cfg (java=" + imageJava + ", cfg=" + cfg
                    + ") — skipping training; app will start uncached");
            reportNoCache("could not locate the image's java/cfg, so training was skipped");
        }

        // --- 2) strip the runtime bin/ (reclaim the footprint we deferred from jLinkOptions so bin/java
        //        survived for training) — NON-WINDOWS ONLY ---
        // On macOS/Linux the JVM shared library lives in runtime/lib/server/ (libjvm.dylib/.so), so
        // runtime/bin/ holds only launcher executables (java, keytool, ...) and the whole dir can go — the
        // jpackage native launcher bootstraps via libjli, never bin/java. On WINDOWS the JDK layout is
        // different: the JVM and its bootstrap DLLs live *inside* bin/ (bin\server\jvm.dll, plus
        // jli.dll/java.dll/jvm.cfg/verify.dll/...), and Editora.exe loads jvm.dll from there. Deleting bin/
        // there removes the JVM, so the launcher dies with "Failed to find JVM in ...\runtime directory".
        // So the strip is guarded to non-Windows; the Windows bin/ (launcher exes are a negligible
        // footprint) is kept intact.
        if (!win && imageJava != null) {
            deleteRecursive(imageJava.getParent());
            System.out.println("[aot] stripped runtime bin/: " + imageJava.getParent());
        } else if (win) {
            System.out.println("[aot] keeping runtime bin/ on Windows (holds jvm.dll + bootstrap DLLs the launcher needs)");
        }

        // --- 3) deliver: copy (APP_IMAGE) or wrap into one or more installers ---
        // `type` may be a comma list (e.g. "DEB,RPM" on Linux) — train once, wrap each. Per-type
        // failures are non-fatal so a flaky RPM can't sink the DEB; only an all-failed result (or a
        // single-type platform's failure) fails the build.
        Files.createDirectories(destDir);
        Path imageRoot = imageRoot(imageDir, appName, win); // Editora.app (mac) or Editora dir

        // macOS "Open With" + bundle version (see fixMacBundleMetadata): declares the SYSTEM UTIs
        // public.text / public.source-code so Finder offers Editora for any text/source file, and
        // rewrites the Info.plist version back to the true publicVer (jpackage's --app-version rejects a
        // pre-1.0 version, so appVer may be a bumped placeholder baked into the plist by the app-image
        // build above).
        boolean mac = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac");
        if (mac) {
            fixMacBundleMetadata(imageRoot, publicVer);
        }

        // Developer ID signing (see signMacApp) replaces the ad-hoc seal above. It has to come after every
        // change to the bundle (the AOT cache, the bin/ strip, the Info.plist edits) and before the DMG wrap
        // copies the app into the disk image. Unset outside a signing release leg, so local builds stay ad hoc.
        String signIdentity = mac ? System.getenv("EDITORA_MAC_SIGN_IDENTITY") : null;
        if (signIdentity != null && !signIdentity.isBlank()) {
            if (!signMacApp(imageRoot, appName, signIdentity, System.getenv("EDITORA_MAC_KEYCHAIN"))) {
                System.out.println("::error title=macOS signing failed::Developer ID signing of " + imageRoot
                        + " failed — see the codesign output above");
                System.exit(1);
            }
        } else {
            signIdentity = null;
        }

        // Ensure the Linux app image carries OUR icon. The jpackage app-image phase can leave the
        // default JavaApp.png at lib/<name>.png (the panteleyev plugin's <icon> didn't take). This
        // overwrite fixes every delivery built FROM the app image (APP_IMAGE copy, .tar.gz, .AppImage)
        // — but NOT the .deb/.rpm payload: the installer wrap below REGENERATES lib/<name>.png from
        // jpackage's own resources (ignoring both --icon and the image's already-fixed file — verified
        // empirically: a wrapped .deb shipped a byte-identical copy of jpackage's bundled 32x32
        // JavaApp.png despite this overwrite). The DEB payload icon is instead supplied as a
        // resource-dir override (<appName>.png) staged in wrapInstaller.
        boolean linux = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("linux");
        if (linux && icon != null && !icon.isBlank() && !"-".equals(icon) && icon.endsWith(".png")) {
            Path iconSrc = Path.of(icon);
            Path iconDst = imageRoot.resolve("lib").resolve(appName + ".png");
            if (Files.isRegularFile(iconSrc) && Files.isDirectory(iconDst.getParent())) {
                Files.copy(iconSrc, iconDst, StandardCopyOption.REPLACE_EXISTING);
                System.out.println("[aot] set Linux app icon -> " + iconDst);
            }
        }

        // Stage the AppStream metadata + themed icons INTO the image, so they travel in the .deb payload
        // (jpackage's resource dir only substitutes template files it knows about — it cannot add arbitrary
        // payload). The postinst then installs them to /usr/share/metainfo and /usr/share/icons/hicolor.
        if (linux) {
            stageLinuxAppStream(imageRoot, publicVer);
            stageLinuxLauncher(imageRoot);
        }

        if ("APP_IMAGE".equalsIgnoreCase(type.trim())) {
            Path out = destDir.resolve(imageRoot.getFileName());
            deleteRecursive(out);
            copyRecursive(imageRoot, out);
            System.out.println("[aot] app image -> " + out);
        } else {
            int ok = 0, attempted = 0;
            for (String one : type.split(",")) {
                one = one.trim();
                if (one.isEmpty()) continue;
                attempted++;
                if (wrapInstaller(imageRoot, appName, appVer, one, icon, destDir)) ok++;
            }
            if (attempted > 0 && ok == 0) {
                System.err.println("[aot] every installer wrap failed — failing the build");
                System.exit(1);
            }
            if (ok < attempted) {
                System.out.println("[aot] " + ok + "/" + attempted
                        + " installers built; the rest failed (see log above)");
            }
            // The disk image gets its own signature so Gatekeeper can check it before mounting; the
            // workflow then notarizes and staples it.
            if (signIdentity != null && !signDmgs(destDir, signIdentity, System.getenv("EDITORA_MAC_KEYCHAIN"))) {
                System.out.println("::error title=macOS signing failed::Developer ID signing of the DMG failed");
                System.exit(1);
            }
        }
    }

    /**
     * A missing cache is a <b>silent</b> ~28% cold-start regression: the app runs fine uncached, so nothing
     * downstream notices. macOS arm64 shipped that way from v0.9.1 to v0.9.8 with the only trace a stdout
     * line in a 10k-line build log. So say it on stderr, raise a GitHub annotation (which surfaces on the
     * run summary page with no workflow change), and write a row into the job summary.
     *
     * <p>Non-fatal by default so a local or dry-run build is never blocked by a perf-only artifact. Set
     * {@code EDITORA_REQUIRE_AOT=1} to make it fail the build instead — intended for release tags, once a
     * green tag has confirmed every target trains.
     */
    private static void reportNoCache(String reason) {
        String target = System.getenv("EDITORA_TARGET");
        String where = target == null || target.isBlank()
                ? System.getProperty("os.name", "?") + "/" + System.getProperty("os.arch", "?")
                : target;
        String message = "AOT cache missing on " + where + " — " + reason
                + "; the app will start uncached (~28% slower cold start)";
        System.err.println("[aot] " + message);
        // A GitHub annotation: shows on the run summary page without touching the workflow.
        System.out.println("::error title=AOT cache missing (" + where + ")::" + message);
        summarize("❌ AOT cache MISSING — " + reason);
        if ("1".equals(System.getenv("EDITORA_REQUIRE_AOT"))) {
            System.err.println("[aot] EDITORA_REQUIRE_AOT=1 — failing the build");
            System.exit(3);
        }
    }

    /** Appends a per-target line to the GitHub job summary, when running under Actions. Best-effort. */
    private static void summarize(String line) {
        String file = System.getenv("GITHUB_STEP_SUMMARY");
        if (file == null || file.isBlank()) {
            return;
        }
        String target = System.getenv("EDITORA_TARGET");
        String where = target == null || target.isBlank() ? System.getProperty("os.name", "?") : target;
        try {
            Files.writeString(
                    Path.of(file),
                    "- **" + where + "**: " + line + System.lineSeparator(),
                    StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND);
        } catch (Exception ignore) {
            // a summary write must never affect the build
        }
    }

    /**
     * The settings file the training launch reads. An empty object is enough: what matters is that the file
     * EXISTS, so the settings are actually parsed and bound by Jackson instead of short-circuiting to the
     * defaults — that binding is most of the config-load cost a real launch pays. No {@code schemaVersion}
     * on purpose: a literal one would go stale with every schema bump, and a file claiming a NEWER schema
     * than the app is refused. AotTrainerOptionsTest loads this through the real config code and fails if it
     * ever stops loading cleanly.
     */
    static final String TRAINING_SETTINGS = "{}";

    /**
     * The session the training launch restores: three small files of different languages, the first active.
     * {@code %1$s}/{@code %2$s}/{@code %3$s} are their absolute paths (forward slashes, so no JSON escaping).
     */
    static final String TRAINING_SESSION = "{\"openFiles\":[{\"path\":\"%1$s\"},{\"path\":\"%2$s\"},"
            + "{\"path\":\"%3$s\"}],\"activeFile\":\"%1$s\"}";

    /** The files of {@link #TRAINING_SESSION}, in order: name, then content. */
    static final String[][] TRAINING_FILES = {
        {
            "Sample.java",
            "package sample;\n\nimport java.util.List;\n\n/** A small class for the training run. */\n"
                    + "public final class Sample {\n    private final List<String> names = List.of(\"a\", \"b\");\n\n"
                    + "    public int count() {\n        int n = 0;\n        for (String name : names) {\n"
                    + "            if (!name.isEmpty()) {\n                n++; // counted\n            }\n"
                    + "        }\n        return n;\n    }\n}\n"
        },
        {
            "notes.md",
            "# Notes\n\nSome *emphasis*, a [link](https://example.com) and `code`.\n\n"
                    + "- one\n- two\n\n```java\nint x = 1;\n```\n"
        },
        {"data.json", "{\n  \"name\": \"sample\",\n  \"values\": [1, 2, 3],\n  \"nested\": {\"ok\": true}\n}\n"},
    };

    /**
     * Makes the training launch exercise the startup path a real launch takes, and returns the file to pass
     * as its {@code FILE} argument.
     *
     * <p>The cache archives what the training run loads and links. Launched against an EMPTY config dir with
     * {@code --new-file}, that run skipped most of a real startup: with no config files the versioned reader
     * returns defaults before any Jackson read; a blank buffer has no grammar, so the TextMate engine and its
     * regex library never load; no file is read and no session is restored. Every one of those then loaded
     * cold on the user's machine instead. So: a settings file to bind, a session naming three small files of
     * different languages to restore, and one of them as the command-line file so load, highlight and first
     * paint all happen before the trainer exits.
     *
     * <p>Generated here rather than copied from {@code samples/}: the script must not depend on what the
     * working directory holds, and the content only has to make each grammar tokenize something.
     */
    private static Path seedTrainingConfig(Path cfg) throws IOException {
        Path dir = Files.createDirectories(cfg.resolve("training-files"));
        String[] stored = new String[TRAINING_FILES.length];
        Path first = null;
        for (int i = 0; i < TRAINING_FILES.length; i++) {
            Path file = dir.resolve(TRAINING_FILES[i][0]);
            Files.writeString(file, TRAINING_FILES[i][1]);
            stored[i] = file.toAbsolutePath().toString().replace('\\', '/');
            if (first == null) {
                first = file;
            }
        }
        Files.writeString(cfg.resolve("settings.json"), TRAINING_SETTINGS);
        Files.writeString(cfg.resolve("workspace-state.json"), String.format(TRAINING_SESSION, (Object[]) stored));
        return first;
    }

    /** Run the GUI app against the image runtime with -XX:AOTCacheOutput; render one frame then exit. */
    /** The folder under $APPDIR that holds JNA's native library; the launcher's jna.boot.library.path names it. */
    static final String JNA_NATIVE_DIR = "native";

    /**
     * Copies JNA's native library ({@code jnidispatch}) for this build's platform out of the image's own runtime
     * into {@code $APPDIR/native}, where the launcher's {@code -Djna.boot.library.path=$APPDIR/native} finds it.
     *
     * <p>Without it JNA unpacks the library from its module into a temp folder at every launch and loads that new
     * file. On macOS a library written a moment ago is checked before it may load, and the keychain client (JNA) is
     * built while JavaFX starts: measured on an M5 Mac, about 70 ms before {@code start()} and 45 ms of first paint
     * (Editora 0.30.1, interleaved). Best-effort: a library not staged leaves JNA unpacking it, as before. Run before
     * training and signing, so the cache and the signature cover it (signMacApp signs every Mach-O file).
     */
    private static void stageJnaDispatchFromImage(Path runtimeHome, Path appDir) {
        try (FileSystem jrt = FileSystems.newFileSystem(
                java.net.URI.create("jrt:/"), Map.of("java.home", runtimeHome.toString()))) {
            Path staged = stageJnaDispatch(
                    jrt.getPath("/modules"),
                    appDir,
                    System.getProperty("os.name", ""),
                    System.getProperty("os.arch", ""));
            System.out.println(staged != null
                    ? "[jna] native library staged: " + staged
                    : "[jna] no native library for this platform in the image; JNA will unpack it at launch");
        } catch (IOException | RuntimeException e) {
            System.out.println("[jna] could not stage the native library (" + e + "); JNA will unpack it at launch");
        }
    }

    /**
     * {@link #stageJnaDispatchFromImage}'s copy, from {@code modules} (a runtime's {@code /modules} tree, or a
     * folder laid out like one): returns the staged file, or null when the image has none for this platform.
     */
    static Path stageJnaDispatch(Path modules, Path appDir, String osName, String osArch) throws IOException {
        String resource = jnaDispatchResource(osName, osArch);
        if (resource == null) {
            return null;
        }
        Path source = modules.resolve("com.sun.jna");
        for (String part : resource.split("/")) {
            source = source.resolve(part);
        }
        if (!Files.isRegularFile(source)) {
            return null;
        }
        Path dir = appDir.resolve(JNA_NATIVE_DIR);
        Files.createDirectories(dir);
        Path target = dir.resolve(source.getFileName().toString());
        Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
        return target;
    }

    /**
     * Where JNA keeps {@code jnidispatch} for a platform, inside its module ({@code com/sun/jna/<prefix>/<file>}, as
     * JNA's own {@code Platform.RESOURCE_PREFIX} names it), or null for a platform Editora does not ship.
     */
    static String jnaDispatchResource(String osName, String osArch) {
        String os = osName.toLowerCase(Locale.ROOT);
        String arch = switch (osArch.toLowerCase(Locale.ROOT)) {
            case "aarch64", "arm64" -> "aarch64";
            case "amd64", "x86_64", "x86-64" -> "x86-64";
            default -> null;
        };
        if (arch == null) {
            return null;
        }
        if (os.contains("mac") || os.contains("darwin")) {
            return "com/sun/jna/darwin-" + arch + "/libjnidispatch.jnilib";
        }
        if (os.contains("win")) {
            return "com/sun/jna/win32-" + arch + "/jnidispatch.dll";
        }
        if (os.contains("linux")) {
            return "com/sun/jna/linux-" + arch + "/libjnidispatch.so";
        }
        return null;
    }

    private static void trainBestEffort(Path imageJava, Path aot, String module) {
        Path tmpCfg = null;
        try {
            tmpCfg = Files.createTempDirectory("editora-aot-train");
            // The launch must look like a real one: settings and a session to read, files to load and
            // highlight. See seedTrainingConfig.
            Path trainingFile = seedTrainingConfig(tmpCfg);
            List<String> cmd = new ArrayList<>();
            // On a headless Linux runner, a virtual X server is needed for JavaFX; wrap with xvfb-run.
            String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            boolean noDisplay = System.getenv("DISPLAY") == null || System.getenv("DISPLAY").isBlank();
            if (os.contains("linux") && noDisplay && which("xvfb-run") != null) {
                cmd.add("xvfb-run");
                cmd.add("-a");
            }
            cmd.add(imageJava.toString());
            if (os.contains("mac")) {
                // Mirrors the macOS launcher's ${glass.mac.option} (pom.xml os-mac profile): ui/MacAppMenu
                // reaches the application menu through Glass's mac package, which only macOS's JavaFX has, so
                // the other launchers do not export it (the JVM would warn about a package it cannot find).
                cmd.add("--add-exports=javafx.graphics/com.sun.glass.ui.mac=com.editora");
            }
            cmd.addAll(List.of(
                    // Heap and GC MIRROR the shipped launcher (pom.xml dist <javaOptions>). This read
                    // -XX:+UseSerialGC for one release after the launcher moved to G1; AotTrainerOptionsTest
                    // now fails if the two lists drift again.
                    //
                    // Measured, JDK 25, before assuming the worst: a GC mismatch does NOT invalidate the
                    // cache. Every train/run combination of Serial and G1 maps all four regions with no
                    // error, and whether the archived HEAP data maps is decided by the RUNTIME GC, not the
                    // training one (G1 maps it, Serial does not) — so the mismatched builds still got their
                    // heap objects. Building this app image both ways produced caches of the SAME size
                    // (75,350,016 bytes), and 8 interleaved startup runs of each found no difference beyond
                    // the noise (medians 1120 ms G1-trained vs 1078 ms Serial-trained, spreads overlapping,
                    // and the nominal edge to the WRONG side). So this fix buys no measurable speed.
                    //
                    // Mirroring is still correct: the cache should archive the collector the app actually
                    // runs, and a flag that can diverge silently here is the class of bug worth a guard,
                    // whatever this particular one turned out to cost. Do not cite it as a perf win.
                    // -Xms mirrors the launcher too. It is not merely cosmetic here: ergonomics would
                    // otherwise start the TRAINING run with a 1/64-of-RAM initial heap (2 GB on a big
                    // builder, 256 MB on a small one), so the trainer's heap layout would depend on which
                    // machine built the release. AotTrainerOptionsTest fails the build if this drifts.
                    "-Xmx2g", "-Xms64m", "-XX:+UseG1GC", "-XX:G1PeriodicGCInterval=30000",
                    "--enable-native-access=javafx.graphics,com.sun.jna,com.editora",
                    // Mirrors the launcher's: JNA loads the library staged beside the app (stageJnaDispatch).
                    "-Djna.boot.library.path=" + aot.getParent().resolve(JNA_NATIVE_DIR),
                    // Mirror the packaged launcher's javaOptions (see pom.xml dist profile): lets the macOS
                    // "Open With" handler reach the internal com.sun.glass.ui API. Harmless on other OSes.
                    // (com.editora.MacOpenFiles degrades gracefully without it, but include it so the cache
                    // matches the shipped app and covers the handler's classes.)
                    "--add-exports=javafx.graphics/com.sun.glass.ui=com.editora",
                    // jsvg 2.1.0's jsvg-javafx reads a package the jsvg module does not export to it, so
                    // without this the SVG preview draws nothing on the module path (see the pom).
                    "--add-exports=com.github.weisj.jsvg/com.github.weisj.jsvg.logging.impl=com.github.weisj.jsvg.javafx",
                    // Training must not depend on the host having a REAL GPU. CI runners present
                    // virtualized ones, and JavaFX 27 makes Metal the default macOS pipeline (pom.xml's
                    // os-mac ${prism.pipeline} = mtl,es2,sw) — on the macOS ARM runner's paravirtual GPU
                    // that aborts the process outright:
                    //   -[AppleParavirtDevice newArgumentEncoderWithLayout:]: unrecognized selector
                    // an Obj-C NSException, so it is an abort() and NOT something Prism's own mtl→es2→sw
                    // fallback chain can catch. That is why macOS arm64 has shipped WITHOUT a cache since
                    // v0.9.1 while x64 (a different virtual GPU) always trained fine — and why it never
                    // reproduced on real Apple silicon, which has a proper Metal device. Pinning a
                    // software-capable chain here keeps training host-independent on every runner.
                    //
                    // Deliberate divergence from the shipped launcher (the one option that is NOT
                    // mirrored): the cache then archives the es2 pipeline's classes rather than Metal's.
                    // The bulk of the win — scene graph, controls, CSS, the editor, highlighting — is
                    // pipeline-independent and still lands; a class the runtime does not use is dead
                    // weight in the cache, not a correctness problem, and any class not archived simply
                    // loads normally.
                    "-Dprism.order=es2,sw",
                    "-Dprism.maxvram=2G", "-Dprism.maxTextureSize=16384",
                    "-Deditora.aotTrainExit=true",
                    // Mirror the launcher's adapter-caching opt-out (pom.xml dist javaOptions, where the
                    // full reasoning lives). Training with it means the cache never CONTAINS adapter code
                    // compiled for this builder's CPU, so a machine lacking the builder's instruction-set
                    // extensions -- an AVX-512-less desktop against an AVX-512 CI runner -- has nothing to
                    // trip over. The launcher flag covers users still holding a cache built before this.
                    "-XX:+UnlockDiagnosticVMOptions", "-XX:-AOTAdapterCaching",
                    "-XX:AOTCacheOutput=" + aot,
                    "-m", module,
                    "--config-dir", tmpCfg.toString(), trainingFile.toString()));
            System.out.println("[aot] training: " + String.join(" ", cmd));
            Process p = new ProcessBuilder(cmd).redirectErrorStream(true).inheritIO().start();
            if (!p.waitFor(180, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                System.out.println("[aot] training timed out — continuing without cache");
                return;
            }
            // Report the exit code: it was previously discarded, so a crashing trainer was
            // indistinguishable from a clean run and the only symptom was the absent file.
            int exit = p.exitValue();
            if (exit != 0) {
                System.out.println("[aot] training exited " + exit + " (see its output above)");
            }
        } catch (Exception e) {
            System.out.println("[aot] training failed (" + e + ") — continuing without cache");
        } finally {
            if (tmpCfg != null) deleteRecursive(tmpCfg);
        }
    }

    /**
     * Copies the AppStream metainfo (version/date substituted) and the themed icon set into the app image,
     * where the .deb payload will carry them for the postinst to install.
     *
     * <p><b>Why this exists:</b> a software centre describes an installed application from AppStream, not
     * from the .desktop entry. With none shipped, GNOME Software falls back to the dpkg control fields —
     * which jpackage fills with defaults — and the page reads "editora / Editora", "Unknown License" and
     * "No details for this release" beside a generic icon.
     *
     * <p>The version and date are substituted rather than hand-written: a {@code <releases>} block that has
     * to be edited on every release is one that eventually is not, and the failure mode is precisely the
     * "No details for this release" being fixed here.
     *
     * <p>Best-effort throughout. Missing metadata makes for a poorly-described package, which is a far
     * better outcome than a failed build — and it can never affect the application itself.
     */
    /**
     * Copies packaging/linux/editora-launcher.sh into the image as bin/editora: the command the menu entries, the
     * `editora` command and the AppImage start, which sets MALLOC_ARENA_MAX before the JVM starts (jpackage's
     * launcher cannot set an environment variable) and runs bin/Editora.
     */
    private static void stageLinuxLauncher(Path imageRoot) {
        Path bin = imageRoot.resolve("bin");
        Path src = Path.of(System.getProperty("user.dir"), "packaging", "linux", "editora-launcher.sh");
        if (!Files.isDirectory(bin) || !Files.isRegularFile(src)) {
            return;
        }
        try {
            Path dst = bin.resolve("editora");
            Files.copy(src, dst, StandardCopyOption.REPLACE_EXISTING);
            Files.setPosixFilePermissions(dst, java.nio.file.attribute.PosixFilePermissions.fromString("rwxr-xr-x"));
            System.out.println("[aot] staged Linux launcher -> " + dst);
        } catch (IOException e) {
            System.out.println("[aot] could not stage the Linux launcher: " + e.getMessage());
        }
    }

    private static void stageLinuxAppStream(Path imageRoot, String version) {
        Path lib = imageRoot.resolve("lib");
        if (!Files.isDirectory(lib)) {
            return;
        }
        Path pkg = Path.of(System.getProperty("user.dir"), "packaging", "linux");
        try {
            Path metaSrc = pkg.resolve("io.github.adriandeleon.Editora.metainfo.xml");
            if (Files.isRegularFile(metaSrc)) {
                String xml = Files.readString(metaSrc)
                        .replace("@VERSION@", version)
                        .replace("@DATE@", java.time.LocalDate.now(java.time.ZoneOffset.UTC).toString())
                        .replace("@YEAR@", String.valueOf(java.time.Year.now(java.time.ZoneOffset.UTC).getValue()));
                Files.writeString(lib.resolve("io.github.adriandeleon.Editora.metainfo.xml"), xml);
                System.out.println("[aot] staged AppStream metainfo (version " + version + ")");
            }
            // The themed icon set. The .desktop entry deliberately keeps its absolute Icon= line — that is
            // what the application menu already resolves correctly — so these are purely additive, for the
            // software centre, which resolves a stock icon name through the theme instead.
            Path iconsSrc = Path.of(System.getProperty("user.dir"),
                    "src", "main", "resources", "com", "editora", "icons");
            if (Files.isDirectory(iconsSrc)) {
                Path iconsDst = lib.resolve("icons");
                Files.createDirectories(iconsDst);
                int staged = 0;
                for (String size : new String[] {"16", "32", "48", "128", "256", "512"}) {
                    Path src = iconsSrc.resolve("icon-" + size + ".png");
                    if (Files.isRegularFile(src)) {
                        Files.copy(src, iconsDst.resolve("editora-" + size + ".png"),
                                StandardCopyOption.REPLACE_EXISTING);
                        staged++;
                    }
                }
                System.out.println("[aot] staged " + staged + " themed icons");
            }
        } catch (IOException e) {
            System.err.println("[aot] could not stage AppStream metadata (" + e + ") — package will be "
                    + "described from the dpkg control fields only");
        }
    }

    /** jpackage --app-image <image> --type <installer> ... (build JDK's jpackage). Returns true on
     *  success; the caller decides whether a failure is fatal (it is for a single-type platform). */
    private static boolean wrapInstaller(Path imageRoot, String appName, String appVer, String type,
                                      String icon, Path destDir) throws Exception {
        boolean win = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
        Path jpackage = Path.of(System.getProperty("java.home"), "bin", win ? "jpackage.exe" : "jpackage");
        List<String> cmd = new ArrayList<>(List.of(
                jpackage.toString(),
                "--type", type,
                "--name", appName,
                "--app-version", appVer,
                "--vendor", "Editora",
                "--app-image", imageRoot.toString(),
                "--dest", destDir.toString()));
        String t0 = type.toUpperCase(Locale.ROOT);
        if (icon != null && !icon.isBlank() && !"-".equals(icon) && Files.exists(Path.of(icon))) {
            cmd.add("--icon");
            cmd.add(icon);
        }
        // Without these, jpackage defaults the package's own description to the application NAME, so a
        // software centre (and `apt show`) reads "Description: Editora" — the app describing itself as
        // itself — with no homepage and a maintainer of "Editora <Unknown>". They cost nothing and are
        // the only source for those dpkg control fields.
        cmd.addAll(List.of(
                "--description", "A keyboard-driven, cross-platform programmer's text editor",
                "--about-url", "https://editora-project.dev"));
        if (t0.equals("DEB")) {
            cmd.addAll(List.of("--linux-deb-maintainer", "editora@editora-project.dev"));
        }
        // Ship the licence WITH the installer. Without --license-file no installer carried the MIT text at
        // all — the .deb's copyright file and the .rpm's License tag fell back to jpackage's defaults and
        // the MSI never showed it. With it the .deb installs the text as /opt/editora/share/doc/copyright
        // (checked on a locally wrapped .deb). LICENSE and NOTICE also ride inside the application jar —
        // see the pom's <resources> — so the image itself always has them.
        //
        // Deliberately NOT passed for DMG: there jpackage turns the text into a click-through agreement on
        // the disk image, a path that cannot be exercised off a Mac and is not worth risking on the legs
        // whose packaging is already the most fragile. The macOS app still carries both files inside its
        // runtime image.
        Path license = Path.of(System.getProperty("user.dir"), "LICENSE");
        if (INSTALLERS_WITH_LICENSE_FILE.contains(t0)) {
            if (Files.isRegularFile(license)) {
                cmd.add("--license-file");
                cmd.add(license.toString());
            } else {
                System.err.println("[aot] no " + license + " — the " + type + " will not carry the licence text");
            }
        }
        if (t0.equals("RPM")) {
            // The spec's License: tag (jpackage's default is "Unknown"), SPDX id of the LICENSE file above.
            cmd.addAll(List.of("--linux-rpm-license-type", "MIT"));
        }
        // Without these, a Windows MSI installs to Program Files but creates NO Start Menu entry,
        // NO desktop shortcut, and NO install wizard — so it looks like "nothing installed". Add a
        // real wizard (dir chooser) + a Start Menu group + a desktop shortcut. Linux .deb/.rpm
        // likewise need --linux-shortcut for an application-menu entry. macOS DMG needs nothing
        // (drag-to-Applications).
        String t = t0;
        if (t.equals("MSI") || t.equals("EXE")) {
            cmd.addAll(List.of("--win-menu", "--win-menu-group", appName,
                    "--win-shortcut", "--win-dir-chooser"));
            // Register Editora under Explorer's "Open with" for the text/source types it edits. Windows
            // (like Linux) hands a file manager's chosen file to the app as argv, and nothing maps an
            // extension to us unless the installer says so — without this the MSI installs an editor that
            // no file manager can hand a file to. The Linux .deb gets the equivalent from its postinst
            // (a richer job: it also sets Editora as the system default); this is the Windows half.
            //
            // Deliberately NOT applied to DEB/RPM, for a reason worth recording because the obvious guess
            // is wrong: jpackage does NOT install a shared-mime-info XML on Linux (checked by building a
            // .deb with this very file). What it does is emit one MimeType entry per extension, so a single
            // text/plain umbrella comes out as "text/plain;" repeated 120 times. For the .deb that is moot
            // anyway — our resource-dir template replaces jpackage's .desktop wholesale — and the postinst
            // does the job properly, registering the real per-language MIME types and the default handler.
            // The RPM, which does use jpackage's generated .desktop, is therefore still without an
            // association: a known gap, since it also ignores the maintainer-script overrides.
            Path assoc = Path.of(System.getProperty("user.dir"), "packaging", "windows",
                    "file-associations.properties");
            if (Files.isRegularFile(assoc)) {
                cmd.add("--file-associations");
                cmd.add(assoc.toString());
            } else {
                // Not fatal: an installer without "Open with" is worse than one with it, but far better
                // than no installer at all.
                System.err.println("[aot] no " + assoc + " — MSI will have no file associations");
            }
            // Put the install folder on the system PATH, so the console launcher (editora-cli.exe, see
            // packaging/windows/editora-cli.properties) runs from any terminal: jpackage has no option for
            // it, so the resource dir replaces its os-condition.wxf with one that also carries the PATH entry
            // (why that file, in its own comment). Only that file is in the folder, so no other resource of
            // jpackage's is overridden by accident.
            Path msiResources = Path.of(System.getProperty("user.dir"), "packaging", "windows", "msi");
            if (Files.isRegularFile(msiResources.resolve("os-condition.wxf"))) {
                cmd.add("--resource-dir");
                cmd.add(msiResources.toString());
            } else {
                System.err.println("[aot] no " + msiResources + " — the MSI will not put Editora on the PATH");
            }
        } else if (t.equals("DEB") || t.equals("RPM")) {
            cmd.add("--linux-shortcut");
            // DEB: a resource dir overriding jpackage's generated files (the RPM bundler uses a .spec
            // and ignores maintainer-script overrides, so this is DEB-only). Three overrides ride it:
            //   - postinst/postrm (packaging/linux): an `editora` command on PATH + system-wide menu
            //     registration (jpackage installs only /opt/<pkg>/bin/Editora, which isn't on PATH);
            //   - Editora.desktop (packaging/linux): the menu-entry TEMPLATE — Exec %F + MimeType +
            //     StartupWMClass + real Categories, so GNOME passes opened files and offers Editora
            //     as a text editor (jpackage's own template has none of these);
            //   - <appName>.png: the branding icon. The wrap REGENERATES lib/<name>.png in the DEB
            //     payload from its resources — ignoring --icon and clobbering the app image's
            //     already-fixed icon — so the icon must be supplied HERE or the .deb ships jpackage's
            //     generic 32x32 JavaApp.png. Staged (not read from packaging/linux directly) so the
            //     binary isn't duplicated in the repo.
            if (t.equals("DEB")) {
                Path resSrc = Path.of(System.getProperty("user.dir"), "packaging", "linux");
                if (Files.isDirectory(resSrc)) {
                    Path resDir = destDir.resolve("jpackage-deb-resources");
                    deleteRecursive(resDir);
                    Files.createDirectories(resDir);
                    try (Stream<Path> s = Files.list(resSrc)) {
                        for (Path p : (Iterable<Path>) s::iterator) {
                            if (Files.isRegularFile(p)) {
                                Files.copy(p, resDir.resolve(p.getFileName().toString()),
                                        StandardCopyOption.REPLACE_EXISTING);
                            }
                        }
                    }
                    if (icon != null && !icon.isBlank() && !"-".equals(icon) && icon.endsWith(".png")
                            && Files.isRegularFile(Path.of(icon))) {
                        Files.copy(Path.of(icon), resDir.resolve(appName + ".png"),
                                StandardCopyOption.REPLACE_EXISTING);
                    }
                    cmd.add("--resource-dir");
                    cmd.add(resDir.toString());
                }
            }
        }
        System.out.println("[aot] wrapping installer: " + String.join(" ", cmd));
        Process p = new ProcessBuilder(cmd).inheritIO().start();
        int code = p.waitFor();
        if (code != 0) {
            System.err.println("[aot] jpackage " + type + " wrap failed with exit " + code);
            return false;
        }
        System.out.println("[aot] installer -> " + destDir + " (" + type + ")");
        return true;
    }

    // ---- helpers ----

    /**
     * Rewrites the macOS app image's Info.plist for two things, sharing one re-codesign:
     *
     * <p><b>1. "Open With".</b> Declares CFBundleDocumentTypes so Editora appears in Finder's "Open With"
     * menu for text/source files. jpackage's --file-associations would declare per-extension CUSTOM UTIs
     * (com.editora.txt, …) conforming to public.data — but Launch Services never offers an app for a file
     * already typed as a system UTI (a .txt is public.plain-text, which does not conform to com.editora.txt),
     * so it wouldn't show up. Instead we declare a single entry using the SYSTEM UTIs public.text +
     * public.source-code: every text/source file conforms to one of those, so the app becomes an eligible
     * (Alternate-rank, so non-default) editor for all of them.
     *
     * <p><b>2. The true bundle version.</b> jpackage's own --app-version flag rejects a version whose first
     * number is zero/negative ("The first number in an app-version cannot be zero or negative"), on BOTH
     * the app-image build (already done by the time this runs) and this file's own DMG/MSI/DEB wrap below
     * — so on a pre-1.0 publicVersion (e.g. 0.9.0) the app is necessarily built with a bumped placeholder
     * (e.g. 1.9.0, computed by pom.xml's os-mac profile) baked into CFBundleVersion/
     * CFBundleShortVersionString. This rewrites both back to the true publicVersion, so Finder "Get Info" /
     * mdls / System Settings show the real release number, not the jpackage-safe placeholder. Verified
     * empirically that jpackage's DMG-wrap (`--app-image <path> --app-version <placeholder>`) does NOT
     * re-touch an already-correct Info.plist — it only uses --app-version for its own CLI validation and
     * for naming the raw .dmg file (which the release workflow renames anyway) — so setting the true
     * version here, before wrapInstaller runs below, survives untouched into the delivered installer's
     * embedded .app.
     *
     * <p>Each half is best-effort — a PlistBuddy failure logs and continues (the app still runs, just
     * without that fix). <b>Must re-codesign afterward</b> if either half succeeded: jpackage ad-hoc-signs
     * the .app during the app-image build (before this runs); editing Info.plist invalidates that seal (its
     * hash is part of the signature), and macOS then rejects the app as tampered ("could not verify … free
     * of malware", spctl: "invalid Info.plist") and won't launch it. So we re-run
     * `codesign --force --deep --sign -` to re-seal the bundle with the modified plist. (arm64 apps must be
     * signed to run at all; ad-hoc is fine for a locally-built, un-notarized app.)
     */
    private static void fixMacBundleMetadata(Path imageRoot, String publicVersion) {
        Path plist = imageRoot.resolve("Contents").resolve("Info.plist");
        if (!Files.isRegularFile(plist)) {
            System.out.println("[aot] no Info.plist at " + plist + " — skipping Open-With association + version fix");
            return;
        }
        String pb = "/usr/libexec/PlistBuddy";
        // Drop anything jpackage may have written (harmless no-ops if absent); tolerate failure.
        runQuiet(pb, "-c", "Delete :UTExportedTypeDeclarations", plist.toString());
        runQuiet(pb, "-c", "Delete :UTImportedTypeDeclarations", plist.toString());
        runQuiet(pb, "-c", "Delete :CFBundleDocumentTypes", plist.toString());
        boolean docTypesOk = runQuiet(
                pb,
                "-c", "Add :CFBundleDocumentTypes array",
                "-c", "Add :CFBundleDocumentTypes:0 dict",
                "-c", "Add :CFBundleDocumentTypes:0:CFBundleTypeName string Text or source file",
                "-c", "Add :CFBundleDocumentTypes:0:CFBundleTypeRole string Editor",
                "-c", "Add :CFBundleDocumentTypes:0:LSHandlerRank string Alternate",
                "-c", "Add :CFBundleDocumentTypes:0:LSItemContentTypes array",
                "-c", "Add :CFBundleDocumentTypes:0:LSItemContentTypes:0 string public.text",
                "-c", "Add :CFBundleDocumentTypes:0:LSItemContentTypes:1 string public.source-code",
                plist.toString());
        System.out.println(docTypesOk
                ? "[aot] Open-With: declared CFBundleDocumentTypes (public.text, public.source-code)"
                : "[aot] Open-With: PlistBuddy edit failed — app ships without the file association");
        boolean versionOk = runQuiet(
                pb,
                "-c", "Set :CFBundleShortVersionString " + publicVersion,
                "-c", "Set :CFBundleVersion " + publicVersion,
                plist.toString());
        System.out.println(versionOk
                ? "[aot] bundle version -> " + publicVersion
                : "[aot] bundle version rewrite FAILED — the app may show the internal jpackage placeholder version");
        if (!docTypesOk && !versionOk) {
            return; // nothing changed — the pre-existing signature is still valid
        }
        // Re-seal the bundle: either plist edit broke jpackage's ad-hoc signature, which macOS would reject.
        boolean signed = runQuiet("codesign", "--force", "--deep", "--sign", "-", imageRoot.toString());
        System.out.println(signed
                ? "[aot] re-codesigned the app image (ad-hoc)"
                : "[aot] codesign re-seal FAILED — the app may be rejected by Gatekeeper");
    }

    /**
     * Signs the finished app with a Developer ID Application identity, hardened runtime and a secure
     * timestamp: what notarization asks for. The release workflow's macOS legs import the certificate into a
     * throw-away keychain and pass its identity in {@code EDITORA_MAC_SIGN_IDENTITY} and the keychain in
     * {@code EDITORA_MAC_KEYCHAIN}.
     *
     * <p>Inside-out, as codesign requires: every loose Mach-O file first (the runtime's dylibs, JavaFX's
     * natives, jspawnhelper), then the nested runtime bundle, then the app with the entitlements in
     * packaging/macos/Editora.entitlements, which the JVM needs under the hardened runtime. {@code --deep} is
     * not used for signing: it would give every nested binary the app's entitlements. Ends with a strict
     * verify, so a seal broken by a later step fails here rather than at notarization.
     */
    private static boolean signMacApp(Path app, String appName, String identity, String keychain) throws IOException {
        Path entitlements = Path.of(System.getProperty("user.dir"), "packaging", "macos", "Editora.entitlements");
        if (!Files.isRegularFile(entitlements)) {
            System.err.println("[sign] no " + entitlements + " — cannot sign without the hardened-runtime entitlements");
            return false;
        }
        System.out.println("[sign] Developer ID signing " + app + " as \"" + identity + "\"");
        if (!markImageSigned(app)) {
            return false;
        }
        // Finder metadata or resource forks anywhere in the bundle make codesign refuse to seal it.
        runLogged(List.of("xattr", "-cr", app.toString()));

        Path mainExecutable = app.resolve("Contents").resolve("MacOS").resolve(appName);
        List<Path> libraries = new ArrayList<>();
        List<Path> executables = new ArrayList<>();
        try (Stream<Path> s = Files.walk(app)) {
            for (Path p : (Iterable<Path>) s::iterator) {
                if (!Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS) || p.equals(mainExecutable) || !isMachO(p)) {
                    continue;
                }
                (Files.isExecutable(p) && !p.getFileName().toString().endsWith(".dylib") ? executables : libraries)
                        .add(p);
            }
        }
        System.out.println("[sign] " + libraries.size() + " libraries, " + executables.size() + " helper executables");

        List<String> base = new ArrayList<>(List.of("codesign", "--force", "--timestamp", "--options", "runtime"));
        if (keychain != null && !keychain.isBlank()) {
            base.addAll(List.of("--keychain", keychain));
        }
        base.addAll(List.of("--sign", identity));

        if (!libraries.isEmpty() && !runLogged(concat(base, paths(libraries)))) return false;
        if (!executables.isEmpty()) {
            List<String> cmd = concat(base, List.of("--entitlements", entitlements.toString()));
            if (!runLogged(concat(cmd, paths(executables)))) return false;
        }
        Path runtime = app.resolve("Contents").resolve("runtime");
        if (Files.isDirectory(runtime) && !runLogged(concat(base, List.of(runtime.toString())))) return false;
        if (!runLogged(concat(base, List.of("--entitlements", entitlements.toString(), app.toString())))) return false;
        boolean ok = runLogged(List.of("codesign", "--verify", "--deep", "--strict", "--verbose=2", app.toString()));
        System.out.println(ok ? "[sign] app signed and verified" : "[sign] the signed app does not verify");
        return ok;
    }

    /**
     * Records in the image's {@code Contents/app/.jpackage.xml} that it is signed. jpackage's DMG wrap reads that
     * flag: for an image it believes unsigned, it copies the app without {@code .jpackage.xml}, adds a
     * {@code .package} file and re-signs the copy ad hoc, which threw our Developer ID signature away (Apple's
     * notary then rejected every binary as unsigned). For a signed image it copies the app untouched. Must run
     * before codesign, since the file is sealed with the rest of the bundle. (jpackage 25:
     * MacPackagingPipeline disables COPY_SIGN and COPY_PACKAGE_FILE when predefinedAppImageSigned.)
     */
    private static boolean markImageSigned(Path app) throws IOException {
        Path state = app.resolve("Contents").resolve("app").resolve(".jpackage.xml");
        if (!Files.isRegularFile(state)) {
            System.err.println("[sign] no " + state + " — jpackage would re-sign the app ad hoc in the DMG");
            return false;
        }
        String xml = Files.readString(state);
        String marked = xml.contains("<signed>")
                ? xml.replaceAll("<signed>\\s*false\\s*</signed>", "<signed>true</signed>")
                : xml.replace("</jpackage-state>", "  <signed>true</signed>\n</jpackage-state>");
        if (!marked.contains("<signed>true</signed>")) {
            System.err.println("[sign] could not mark " + state + " as signed");
            return false;
        }
        Files.writeString(state, marked);
        System.out.println("[sign] marked the image signed in " + state);
        return true;
    }

    /** Signs every disk image in {@code dir} (only this leg's DMG lands there). */
    private static boolean signDmgs(Path dir, String identity, String keychain) throws IOException {
        List<Path> dmgs;
        try (Stream<Path> s = Files.list(dir)) {
            dmgs = s.filter(p -> p.getFileName().toString().endsWith(".dmg")).toList();
        }
        if (dmgs.isEmpty()) {
            System.err.println("[sign] no .dmg in " + dir + " to sign");
            return false;
        }
        for (Path dmg : dmgs) {
            List<String> cmd = new ArrayList<>(List.of("codesign", "--force", "--timestamp"));
            if (keychain != null && !keychain.isBlank()) {
                cmd.addAll(List.of("--keychain", keychain));
            }
            cmd.addAll(List.of("--sign", identity, dmg.toString()));
            if (!runLogged(cmd) || !runLogged(List.of("codesign", "--verify", "--verbose=2", dmg.toString()))) {
                return false;
            }
            System.out.println("[sign] signed " + dmg);
        }
        return true;
    }

    /**
     * Whether a file is Mach-O code (thin 32/64-bit in either byte order, or universal). The universal magic
     * is also a class file's, but the image holds no loose class files; jars and the jimage have their own.
     */
    private static boolean isMachO(Path p) {
        String name = p.getFileName().toString();
        if (name.endsWith(".class") || name.endsWith(".jar")) return false;
        byte[] head = new byte[4];
        try (var in = Files.newInputStream(p)) {
            if (in.readNBytes(head, 0, 4) < 4) return false;
        } catch (IOException e) {
            return false;
        }
        int magic = ((head[0] & 0xff) << 24) | ((head[1] & 0xff) << 16) | ((head[2] & 0xff) << 8) | (head[3] & 0xff);
        return magic == 0xFEEDFACF || magic == 0xCFFAEDFE || magic == 0xFEEDFACE || magic == 0xCEFAEDFE
                || magic == 0xCAFEBABE || magic == 0xBEBAFECA;
    }

    private static List<String> paths(List<Path> files) {
        return files.stream().map(Path::toString).toList();
    }

    private static List<String> concat(List<String> a, List<String> b) {
        List<String> out = new ArrayList<>(a);
        out.addAll(b);
        return out;
    }

    /** Runs a command with its output in the build log; returns true on exit 0 within ten minutes. */
    private static boolean runLogged(List<String> cmd) {
        try {
            Process p = new ProcessBuilder(cmd).inheritIO().start();
            if (!p.waitFor(10, TimeUnit.MINUTES)) {
                p.destroyForcibly();
                System.err.println("[sign] timed out: " + cmd.get(0));
                return false;
            }
            return p.exitValue() == 0;
        } catch (Exception e) {
            System.err.println("[sign] could not run " + cmd.get(0) + ": " + e);
            return false;
        }
    }

    /** Runs a command, discarding output; returns true on exit 0. Never throws. */
    private static boolean runQuiet(String... cmd) {
        try {
            Process p = new ProcessBuilder(cmd)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            return p.waitFor(30, TimeUnit.SECONDS) && p.exitValue() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    private static Path imageRoot(Path imageDir, String appName, boolean win) throws IOException {
        // macOS: <imageDir>/Editora.app ; Linux/Windows: <imageDir>/Editora
        Path mac = imageDir.resolve(appName + ".app");
        if (Files.isDirectory(mac)) return mac;
        Path plain = imageDir.resolve(appName);
        if (Files.isDirectory(plain)) return plain;
        // fall back to the single child dir jpackage created
        try (Stream<Path> s = Files.list(imageDir)) {
            return s.filter(Files::isDirectory).findFirst().orElse(imageDir);
        }
    }

    private static Path find(Path root, String name, java.util.function.Predicate<Path> extra) throws IOException {
        try (Stream<Path> s = Files.walk(root)) {
            return s.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().equals(name))
                    .filter(extra)
                    .findFirst().orElse(null);
        }
    }

    private static String which(String exe) {
        String path = System.getenv("PATH");
        if (path == null) return null;
        for (String dir : path.split(java.io.File.pathSeparator)) {
            Path p = Path.of(dir, exe);
            if (Files.isExecutable(p)) return p.toString();
        }
        return null;
    }

    private static void deleteRecursive(Path path) {
        if (path == null || !Files.exists(path, LinkOption.NOFOLLOW_LINKS)) return;
        try (Stream<Path> s = Files.walk(path)) {
            s.sorted(Comparator.reverseOrder()).forEach(p -> {
                try { Files.deleteIfExists(p); } catch (IOException ignored) { }
            });
        } catch (IOException ignored) { }
    }

    private static void copyRecursive(Path src, Path dst) throws IOException {
        // Files.walk does not descend into symlinks, but must copy them VERBATIM: the jlink runtime dedups
        // its legal/* license files as symlinks, and following them (turning each into a regular file) breaks
        // the app's codesign seal — macOS then rejects the delivered app as tampered. So recreate symlinks as
        // links, not copies. (The DMG path is unaffected: jpackage does its own symlink-preserving copy.)
        try (Stream<Path> s = Files.walk(src)) {
            for (Path p : (Iterable<Path>) s::iterator) {
                Path target = dst.resolve(src.relativize(p).toString());
                if (Files.isSymbolicLink(p)) {
                    Files.createDirectories(target.getParent());
                    Files.deleteIfExists(target);
                    Files.createSymbolicLink(target, Files.readSymbolicLink(p));
                } else if (Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS)) {
                    Files.createDirectories(target);
                } else {
                    Files.createDirectories(target.getParent());
                    Files.copy(p, target, StandardCopyOption.COPY_ATTRIBUTES, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }
}
