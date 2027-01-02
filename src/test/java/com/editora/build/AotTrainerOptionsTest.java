package com.editora.build;

import java.io.IOException;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;

import com.editora.config.ConfigManager;
import com.editora.config.WorkspaceState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the AOT trainer's JVM options against the shipped launcher's.
 *
 * <p>{@code scripts/aot_build.java} launches the freshly jlinked image's own {@code bin/java} with a
 * hand-built option list, and that list has to mirror the {@code <javaOption>}s the jpackage launcher
 * ships — otherwise the cache is trained under a configuration the app never runs under. There is no
 * compiler linking the two: the trainer is a compact source file outside {@code src/main} and the
 * launcher's options are XML, so nothing but a test can notice them drifting apart.
 *
 * <p>It has drifted once already. The switch to G1 updated both pom option lists and missed the
 * trainer, which kept training under {@code -XX:+UseSerialGC} for a release. That one turned out to
 * cost little (measured: a GC mismatch does not invalidate the cache, and the archived heap data
 * follows the runtime GC rather than the training one), but it was invisible — the cache is present
 * and the right size either way, so nothing downstream reports it.
 */
class AotTrainerOptionsTest {

    private static final Path REPO = Path.of(System.getProperty("user.dir"));

    /**
     * Options that are deliberately NOT mirrored, each mapped to why. Anything else appearing on one
     * side and not the other fails the test, so a new divergence has to be argued for here rather
     * than just happening.
     */
    private static final Map<String, String> EXPECTED_DIVERGENCE = Map.of(
            "-Dprism.order",
                    "the trainer pins a software-capable pipeline (es2,sw) because CI runners have "
                            + "virtualized GPUs; the macOS ARM runner's paravirtual Metal device aborts the "
                            + "process outright, which no Prism fallback can catch (see #399)",
            "-XX:AOTCache", "the launcher CONSUMES the cache; the trainer PRODUCES it via -XX:AOTCacheOutput",
            "-XX:AOTCacheOutput", "the trainer's counterpart to the launcher's -XX:AOTCache",
            "-Deditora.aotTrainExit", "trainer-only: renders one frame and exits, rather than waiting for a user");

    @Test
    void theTrainerAndTheShippedLauncherAgreeOnEveryOptionButTheDocumentedExceptions() throws IOException {
        Set<String> launcher = optionKeys(shippedJavaOptions());
        Set<String> trainer = optionKeys(trainerOptions());

        Set<String> exceptions = EXPECTED_DIVERGENCE.keySet();
        Set<String> launcherOnly = new LinkedHashSet<>(launcher);
        launcherOnly.removeAll(trainer);
        launcherOnly.removeAll(exceptions);
        Set<String> trainerOnly = new LinkedHashSet<>(trainer);
        trainerOnly.removeAll(launcher);
        trainerOnly.removeAll(exceptions);

        assertEquals(
                Set.of(),
                launcherOnly,
                "the packaged launcher passes these but the AOT trainer does not, so the cache is trained "
                        + "under a configuration the app never runs under. Add them to the cmd.addAll(...) list "
                        + "in scripts/aot_build.java, or record the divergence in EXPECTED_DIVERGENCE with a "
                        + "reason. Launcher=" + launcher + " trainer=" + trainer);
        assertEquals(
                Set.of(),
                trainerOnly,
                "the AOT trainer passes these but the packaged launcher does not. Trainer=" + trainer);
    }

    /**
     * Adapter caching must stay off on BOTH sides, and the diagnostic unlock must precede it.
     *
     * <p>The AOT cache archives generated machine code, and the i2c/c2i adapters in it are compiled for
     * the CPU that trained the cache. v0.13.0 shipped adapters carrying EVEX (AVX-512) register spills
     * from an AVX-512-capable CI runner; on a machine without AVX-512 the first thread to execute one
     * died with SIGILL. The JVM maps such an archive without complaint, CI is green because the code is
     * legal where it was generated, and the adapters buy no measurable startup — so nothing but this
     * test would notice the flags being tidied away, and the symptom would be a crash on other people's
     * hardware.
     */
    @Test
    void neitherTheLauncherNorTheTrainerCachesAotAdapters() throws IOException {
        for (Map.Entry<String, Set<String>> side : Map.of(
                        "the packaged launcher (pom.xml dist javaOptions)",
                        shippedJavaOptions(),
                        "the AOT trainer (scripts/aot_build.java)",
                        trainerOptions())
                .entrySet()) {
            assertTrue(
                    side.getValue().contains("-XX:-AOTAdapterCaching"),
                    side.getKey() + " must pass -XX:-AOTAdapterCaching: archived adapters are compiled for "
                            + "the BUILDER's CPU and crash with SIGILL on a machine lacking its instruction-set "
                            + "extensions (v0.13.0, AVX-512 runner vs a Raptor Lake desktop). Got "
                            + side.getValue());
            assertTrue(
                    side.getValue().contains("-XX:+UnlockDiagnosticVMOptions"),
                    side.getKey() + " must also pass -XX:+UnlockDiagnosticVMOptions — AOTAdapterCaching is a "
                            + "diagnostic flag and the VM refuses to start without the unlock preceding it");
        }
    }

    /**
     * The GC specifically, since that is the one that drifted and the one whose name is a whole option
     * rather than a key=value pair (so a set comparison of KEYS alone would not catch -XX:+UseSerialGC
     * against -XX:+UseG1GC).
     */
    @Test
    void theTrainerUsesTheSameGarbageCollectorAsTheShippedLauncher() throws IOException {
        Set<String> launcherGc = gcOptions(shippedJavaOptions());
        Set<String> trainerGc = gcOptions(trainerOptions());

        assertFalse(launcherGc.isEmpty(), "expected the dist profile to name a collector explicitly");
        assertEquals(
                launcherGc,
                trainerGc,
                "scripts/aot_build.java must train under the collector the packaged app runs under "
                        + "(pom.xml dist <javaOptions>)");
    }

    /** The pom's own two lists — jpackage's and javafx:run's — must not disagree either. */
    @Test
    void theDevRunAndThePackagedLauncherAgreeOnHeapAndGc() throws IOException {
        String pom = stripXmlComments(Files.readString(REPO.resolve("pom.xml"), StandardCharsets.UTF_8));
        Set<String> jpackage = heapAndGc(values(pom, "javaOption"));
        Set<String> devRun = heapAndGc(values(pom, "option"));

        assertFalse(jpackage.isEmpty(), "expected heap/GC options in the dist profile");
        assertEquals(
                jpackage,
                devRun,
                "mvn javafx:run and the packaged app should behave alike; CLAUDE.md pins dev == prod for "
                        + "heap and GC");
    }

    /**
     * The jsvg JPMS workaround must be on every modular launch path.
     *
     * <p>jsvg 2.1.0 ships a broken module boundary: {@code jsvg-javafx}'s {@code FXPaintBridge} reads
     * {@code com.github.weisj.jsvg.logging.impl.LogFactory}, which the {@code jsvg} module does not export
     * to it. On the CLASSPATH there is no boundary at all, so the fat jar runs fine and <em>every test in
     * this repo passes</em> — surefire sets {@code useModulePath=false}. On the module path the first paint
     * throws {@code IllegalAccessError} on the FX thread, and because the skin has already drawn its
     * transparency pattern by then, the SVG preview shows a correctly-sized checkerboard with no artwork.
     * Nothing else reports it.
     *
     * <p>That is unfixable from our side without the flag (2.1.0 is the only release), and it has to be on
     * three lists that no compiler connects: {@code javafx:run}, the packaged launcher, and the AOT trainer.
     * Dropping it from any one of them breaks SVG previews in that configuration only.
     */
    @Test
    void everyModularLaunchPathExportsJsvgLoggingToTheJavaFxBridge() throws IOException {
        String expected = "com.github.weisj.jsvg/com.github.weisj.jsvg.logging.impl=com.github.weisj.jsvg.javafx";
        String pom = stripXmlComments(Files.readString(REPO.resolve("pom.xml"), StandardCharsets.UTF_8));

        // Read the raw element bodies, not values(): that filters to options starting with "-", and
        // javafx:run splits a flag across two <option> elements, so the value half never starts with one.
        assertTrue(
                allValues(pom, "javaOption").stream().anyMatch(o -> o.contains(expected)),
                "the packaged launcher (dist <javaOptions>) must --add-exports " + expected
                        + ", or the installed app's SVG preview draws only its checkerboard");
        assertTrue(
                allValues(pom, "option").stream().anyMatch(o -> o.contains(expected)),
                "mvn javafx:run must --add-exports " + expected + ", or the dev loop cannot render an SVG");

        String trainer =
                stripJavaComments(Files.readString(REPO.resolve("scripts/aot_build.java"), StandardCharsets.UTF_8));
        assertTrue(
                trainer.contains(expected),
                "scripts/aot_build.java must --add-exports " + expected + ": the trainer renders a real "
                        + "window, so without it the training run logs an FX-thread error and trains the "
                        + "cache under a configuration the app does not run under");
    }

    /**
     * macOS's launchers must OPEN Glass's mac package, not just export it: {@code MacApplication}, whose
     * {@code getAppleMenu} {@code ui/MacAppMenu} calls, is package-private. With {@code --add-exports} the call
     * was refused and the installed app's menu had no About and no Settings.
     */
    @Test
    void theMacLaunchersOpenTheGlassPackageTheApplicationMenuIsIn() throws IOException {
        String expected = "--add-opens=javafx.graphics/com.sun.glass.ui.mac=com.editora";
        String pom = stripXmlComments(Files.readString(REPO.resolve("pom.xml"), StandardCharsets.UTF_8));
        assertTrue(
                allValues(pom, "glass.mac.option").contains(expected),
                "the os-mac profile's glass.mac.option: " + allValues(pom, "glass.mac.option"));
        String trainer =
                stripJavaComments(Files.readString(REPO.resolve("scripts/aot_build.java"), StandardCharsets.UTF_8));
        assertTrue(
                trainer.contains("\"" + expected + "\""),
                "scripts/aot_build.java must train the macOS cache with " + expected);
    }

    /**
     * The training launch must take the startup path a real launch takes: read a settings file, restore a
     * session, load and highlight a file.
     *
     * <p>It used to start against an empty config dir with {@code --new-file}. That is a launch nobody's
     * machine performs: with no config files the versioned reader returns defaults before any Jackson read,
     * a blank buffer has no grammar (so the TextMate engine never loads), no file is read and no session is
     * restored — and none of that is then in the cache. The cache is present and the right size either way,
     * so nothing but this test notices the trainer drifting back.
     */
    @Test
    void theTrainingLaunchOpensAFileAgainstASeededConfig() throws Exception {
        String body =
                stripJavaComments(Files.readString(REPO.resolve("scripts/aot_build.java"), StandardCharsets.UTF_8));
        int from = body.indexOf("cmd.addAll(List.of(");
        int to = body.indexOf("));", from);
        String appArgs = body.substring(body.indexOf("\"-m\"", from), to);
        assertTrue(appArgs.contains("\"--config-dir\""), "the trainer must keep its own config dir: " + appArgs);
        assertFalse(
                appArgs.contains("--new-file"),
                "a blank buffer has no grammar and loads no file; pass the seeded FILE instead: " + appArgs);
        assertTrue(
                appArgs.contains("trainingFile.toString()"),
                "the training launch must name a file to open (the one seedTrainingConfig returns): " + appArgs);

        // Run the script's own seeding and read the result back through the real config code.
        Path classes = Files.createTempDirectory("aot-build-classes");
        JavaCompiler javac = ToolProvider.getSystemJavaCompiler();
        assertEquals(
                0,
                javac.run(
                        null,
                        null,
                        null,
                        "-nowarn",
                        "-d",
                        classes.toString(),
                        REPO.resolve("scripts/aot_build.java").toString()),
                "scripts/aot_build.java should compile");
        Path cfg = Files.createTempDirectory("aot-training-cfg");
        Path file;
        try (URLClassLoader loader =
                new URLClassLoader(new URL[] {classes.toUri().toURL()}, null)) {
            Method seed = loader.loadClass("aot_build").getDeclaredMethod("seedTrainingConfig", Path.class);
            seed.setAccessible(true);
            file = (Path) seed.invoke(null, cfg);
        }
        assertTrue(Files.isRegularFile(file), "the FILE argument must exist: " + file);

        ConfigManager config = new ConfigManager(cfg);
        try {
            config.load();
            assertEquals(
                    List.of(),
                    config.shared().takeLoadProblems(),
                    "the seeded settings and session must load as written (a refused file trains nothing)");
            List<WorkspaceState.OpenFile> open = config.getWorkspaceState().getOpenFiles();
            assertEquals(3, open.size(), "the seeded session restores three files");
            Set<String> extensions = new LinkedHashSet<>();
            for (WorkspaceState.OpenFile f : open) {
                Path p = Path.of(f.getPath());
                assertTrue(Files.isReadable(p), "a session file the restore would skip: " + p);
                String name = p.getFileName().toString();
                extensions.add(name.substring(name.lastIndexOf('.') + 1));
            }
            assertEquals(Set.of("java", "md", "json"), extensions, "three different grammars");
            assertEquals(
                    file.toAbsolutePath().normalize(),
                    Path.of(config.getWorkspaceState().getActiveFile())
                            .toAbsolutePath()
                            .normalize(),
                    "the FILE argument is the session's active file, so it is the tab filled and painted first");
        } finally {
            config.shared().shutdown();
        }
    }

    // --- sources -------------------------------------------------------------------------------

    /** The active {@code <javaOption>} values from the dist profile, XML comments removed. */
    private static Set<String> shippedJavaOptions() throws IOException {
        String pom = stripXmlComments(Files.readString(REPO.resolve("pom.xml"), StandardCharsets.UTF_8));
        Set<String> opts = values(pom, "javaOption");
        assertTrue(opts.size() >= 5, "expected the dist profile's javaOptions to be found, got " + opts);
        // The opt-in tunings are commented out and must not be read as shipped.
        assertFalse(opts.contains("-XX:+UseCompactObjectHeaders"), "an opt-in tuning leaked past the comment strip");
        return opts;
    }

    /** The option literals the trainer passes, Java comments removed. */
    private static Set<String> trainerOptions() throws IOException {
        String src = Files.readString(REPO.resolve("scripts/aot_build.java"), StandardCharsets.UTF_8);
        String body = stripJavaComments(src);
        int from = body.indexOf("cmd.addAll(List.of(");
        assertTrue(from >= 0, "could not find the trainer's option list in scripts/aot_build.java");
        int to = body.indexOf("));", from);
        assertTrue(to > from, "could not find the end of the trainer's option list");

        // "-m" starts the module and its program arguments (--config-dir, --new-file); everything
        // before it is a JVM option and everything after belongs to the app, not the launcher config.
        String list = body.substring(from, to);
        int module = list.indexOf("\"-m\"");
        if (module >= 0) {
            list = list.substring(0, module);
        }

        Set<String> opts = new LinkedHashSet<>();
        Matcher m = Pattern.compile("\"(-[^\"]*)\"").matcher(list);
        while (m.find()) {
            opts.add(m.group(1));
        }
        assertTrue(opts.size() >= 5, "expected the trainer's options to be found, got " + opts);
        assertFalse(opts.contains("--new-file"), "program arguments leaked into the JVM option list");
        return opts;
    }

    // --- pure helpers --------------------------------------------------------------------------

    /** Every {@code <tag>} body, unfiltered — {@link #values} keeps only the ones that look like flags. */
    private static Set<String> allValues(String xml, String tag) {
        Set<String> out = new LinkedHashSet<>();
        Matcher m = Pattern.compile("<" + tag + ">([^<]*)</" + tag + ">").matcher(xml);
        while (m.find()) {
            out.add(m.group(1).trim());
        }
        return out;
    }

    private static Set<String> values(String xml, String tag) {
        Set<String> out = new LinkedHashSet<>();
        Matcher m = Pattern.compile("<" + tag + ">([^<]*)</" + tag + ">").matcher(xml);
        while (m.find()) {
            String v = m.group(1).trim();
            if (v.startsWith("-")) {
                out.add(v);
            }
        }
        return out;
    }

    /**
     * An option reduced to its identity, so {@code -Dprism.order=es2,sw} and
     * {@code -Dprism.order=${prism.pipeline}} compare equal (the VALUE is allowed to differ; the
     * presence of the flag is not). {@code -XX:+UseG1GC} has no separator and stays whole, which is
     * why the GC gets its own assertion above.
     */
    private static String key(String option) {
        int eq = option.indexOf('=');
        return eq < 0 ? option : option.substring(0, eq);
    }

    private static Set<String> optionKeys(Set<String> options) {
        Set<String> out = new LinkedHashSet<>();
        for (String o : options) {
            out.add(key(o));
        }
        return out;
    }

    private static Set<String> gcOptions(Set<String> options) {
        Set<String> out = new LinkedHashSet<>();
        for (String o : options) {
            if (o.matches("-XX:[+-]Use\\w*GC") || o.startsWith("-XX:G1")) {
                out.add(o);
            }
        }
        return out;
    }

    private static Set<String> heapAndGc(Set<String> options) {
        Set<String> out = new LinkedHashSet<>(gcOptions(options));
        for (String o : options) {
            if (o.startsWith("-Xmx") || o.startsWith("-Xms")) {
                out.add(o);
            }
        }
        return out;
    }

    private static String stripXmlComments(String s) {
        return Pattern.compile("<!--.*?-->", Pattern.DOTALL).matcher(s).replaceAll("");
    }

    private static String stripJavaComments(String s) {
        String noBlock =
                Pattern.compile("/\\*.*?\\*/", Pattern.DOTALL).matcher(s).replaceAll("");
        return noBlock.replaceAll("(?m)//.*$", "");
    }
}
