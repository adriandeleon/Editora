package com.editora.lsp;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Where jdtls gets {@code -Djava.lsp.joinOnCompletion=true} from: its command line when Editora knows the
 * launcher, the {@code JDK_JAVA_OPTIONS} environment variable only for a command it cannot extend. The
 * environment reaches every JVM jdtls starts — a debugged program printed "NOTE: Picked up
 * JDK_JAVA_OPTIONS" and ran with the property — so it is the fallback, not the rule.
 */
class JavaServerEnvironmentTest {
    private static final String OPTION = "-Djava.lsp.joinOnCompletion=true";

    /** Every option jdtls gets by default, except those whose prefix is in {@code chosen}. */
    private static List<String> options(String... chosen) {
        boolean ownCollector = Arrays.stream(chosen).anyMatch(c -> c.startsWith(JavaServerEnvironment.GC_CHOICE));
        return JavaServerEnvironment.OPTIONS.stream()
                .filter(o -> !(o.gcTuning() && ownCollector))
                .filter(o -> Arrays.stream(chosen).noneMatch(c -> c.contains(o.prefix())))
                .map(JavaServerEnvironment.Option::value)
                .toList();
    }

    private static List<String> launcherArgs(String... chosen) {
        return options(chosen).stream().map(o -> "--jvm-arg=" + o).toList();
    }

    private static List<String> concat(List<String> head, List<String> middle, List<String> tail) {
        var out = new ArrayList<String>(head);
        out.addAll(middle);
        out.addAll(tail);
        return out;
    }

    @TempDir
    Path dir;

    /** A jdtls installation's {@code bin/}: the launcher with the {@code jdtls.py} it runs beside it. */
    private Path launcher() throws Exception {
        Path bin = Files.createDirectories(dir.resolve("jdtls/bin"));
        Files.writeString(bin.resolve("jdtls.py"), "# parses --jvm-arg\n");
        return Files.writeString(bin.resolve("jdtls"), "#!/usr/bin/env python3\n");
    }

    @Test
    void theJdtlsLauncherGetsTheOptionAsAJvmArgumentAndTheEnvironmentIsLeftAlone() throws Exception {
        String jdtls = launcher().toString();
        var env = new HashMap<String, String>();
        env.put("JDK_JAVA_OPTIONS", "-Xmx2g"); // the user's own: neither replaced nor added to

        List<String> command = JavaServerEnvironment.configure("java", List.of(jdtls, "-data", "/ws"), env);

        assertEquals(concat(List.of(jdtls), launcherArgs("-Xmx2g"), List.of("-data", "/ws")), command);
        assertEquals("-Xmx2g", env.get("JDK_JAVA_OPTIONS"));
        assertEquals(command, JavaServerEnvironment.configure("java", command, env), "not added twice");
    }

    @Test
    void theWindowsLauncherAndASymlinkToTheLauncherAreRecognized() throws Exception {
        Path jdtls = launcher();
        Path bat = Files.writeString(jdtls.resolveSibling("jdtls.bat"), "python \"%~dp0/jdtls\" %*\r\n");
        var env = new HashMap<String, String>();
        assertEquals(
                concat(List.of(bat.toString()), launcherArgs(), List.of()),
                JavaServerEnvironment.configure("java", List.of(bat.toString()), env));

        Path onPath = Files.createDirectories(dir.resolve("usr/bin")).resolve("jdtls");
        try {
            Files.createSymbolicLink(onPath, jdtls);
        } catch (UnsupportedOperationException | IOException e) {
            return; // no symlinks here (Windows without the privilege)
        }
        assertEquals(
                concat(List.of(onPath.toString()), launcherArgs(), List.of()),
                JavaServerEnvironment.configure("java", List.of(onPath.toString()), env));
        assertTrue(env.isEmpty());
    }

    @Test
    void aDirectJavaCommandGetsTheOptionBeforeItsOtherArguments() {
        var env = new HashMap<String, String>();
        for (String java : List.of("java", "/opt/jdk-25/bin/java", "C:\\jdk\\bin\\java.exe")) {
            assertEquals(
                    concat(
                            List.of(java),
                            options("-Xmx1g"),
                            List.of("-Xmx1g", "-jar", "org.eclipse.equinox.launcher_1.7.0.jar", "-data", "/ws")),
                    JavaServerEnvironment.configure(
                            "java",
                            List.of(java, "-Xmx1g", "-jar", "org.eclipse.equinox.launcher_1.7.0.jar", "-data", "/ws"),
                            env));
        }
        assertTrue(env.isEmpty(), "nothing a debugged program could inherit");
    }

    @Test
    void aWrapperEditoraCannotExtendFallsBackToTheEnvironmentWithoutReplacingExistingJvmOptions() throws Exception {
        // A bare name that is not on PATH, a wrapper script of the user's, and a file merely named "jdtls"
        // (a distribution's shell wrapper, with no jdtls.py beside it): none is known to forward --jvm-arg.
        Path lookAlike =
                Files.writeString(Files.createDirectories(dir.resolve("wrap")).resolve("jdtls"), "#!/bin/sh\n");
        // a launch PATH without jdtls, whatever this machine has on its own
        com.editora.process.ProcessRunner.useAugmentedPathForTest(
                Files.createDirectories(dir.resolve("empty")).toString());
        try {
            configureLeavesWrappersAlone(lookAlike);
        } finally {
            com.editora.process.ProcessRunner.useAugmentedPathForTest(null);
        }
    }

    private static void configureLeavesWrappersAlone(Path lookAlike) {
        for (List<String> wrapper : List.of(
                List.of("jdtls"), List.of("/home/me/bin/start-jdtls.sh", "--fast"), List.of(lookAlike.toString()))) {
            var env = new HashMap<String, String>();
            env.put("JDK_JAVA_OPTIONS", "-Xmx2g");
            assertEquals(wrapper, JavaServerEnvironment.configure("java", wrapper, env), "the command is untouched");
            assertEquals("-Xmx2g " + OPTION, env.get("JDK_JAVA_OPTIONS"));
            JavaServerEnvironment.configure("java", wrapper, env);
            assertEquals("-Xmx2g " + OPTION, env.get("JDK_JAVA_OPTIONS"), "not added twice");
        }
        var empty = new HashMap<String, String>();
        JavaServerEnvironment.configure("java", List.of("my-jdtls"), empty);
        assertEquals(OPTION, empty.get("JDK_JAVA_OPTIONS"));
    }

    @Test
    void respectsCommandAndEnvironmentOverridesAndOtherServers() throws Exception {
        var env = new HashMap<String, String>();
        String jdtls = launcher().toString();
        List<String> explicit = List.of(jdtls, "--jvm-arg=-Djava.lsp.joinOnCompletion=false");
        assertEquals(
                concat(List.of(jdtls), launcherArgs("-Djava.lsp.joinOnCompletion"), explicit.subList(1, 2)),
                JavaServerEnvironment.configure("java", explicit, env),
                "an explicit false is kept; the other options still come");
        assertTrue(env.isEmpty());
        assertEquals(List.of("pylsp"), JavaServerEnvironment.configure("python", List.of("pylsp"), env));
        assertEquals(
                List.of("java", "Server"), JavaServerEnvironment.configure("python", List.of("java", "Server"), env));
        assertTrue(env.isEmpty());
        for (String key : List.of("JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS", "JDK_JAVA_OPTIONS")) {
            env.clear();
            env.put(key, "-Djava.lsp.joinOnCompletion=false");
            var before = new HashMap<>(env);
            List<String> command = List.of("java", "-jar", "server.jar");
            assertEquals(
                    concat(List.of("java"), options("-Djava.lsp.joinOnCompletion"), command.subList(1, 3)),
                    JavaServerEnvironment.configure("java", command, env));
            assertEquals(before, env);
        }
    }

    /**
     * Eclipse's project files stay in jdtls's workspace, and the heap is capped (C11); a user's
     * own {@code -Xmx} or GC choice wins.
     */
    @Test
    void metadataStaysOutOfTheProjectAndTheHeapIsCappedUnlessChosen() throws Exception {
        String jdtls = launcher().toString();
        var env = new HashMap<String, String>();
        List<String> command = JavaServerEnvironment.configure("java", List.of(jdtls), env);
        assertTrue(command.contains("--jvm-arg=-Djava.import.generatesMetadataFilesAtProjectRoot=false"));
        assertTrue(command.contains("--jvm-arg=-Xmx2G"));
        assertTrue(command.contains("--jvm-arg=-XX:+UseG1GC"));

        List<String> own = JavaServerEnvironment.configure(
                "java", List.of(jdtls, "--jvm-arg=-Xmx6G", "--jvm-arg=-XX:+UseZGC"), env);
        assertFalse(own.contains("--jvm-arg=-Xmx2G"));
        assertFalse(own.contains("--jvm-arg=-XX:+UseG1GC"));
        assertTrue(own.contains("--jvm-arg=-Xmx6G"));
    }

    /**
     * jdtls runs on G1 that gives free heap back, not ParallelGC: a cold index of this repository peaked at 1.2–1.6 GB
     * instead of 1.9 GB per server (docs/ade-lsp-memory-2026-12.md, 2026-12-09). G1's tuning is left out when the
     * user chose a collector of their own, on the command or in the environment, and the ratio when they chose
     * either heap-free ratio: their {@code MinHeapFreeRatio=60} beside our maximum of 50 would stop the JVM.
     */
    @Test
    void jdtlsRunsOnG1ThatGivesMemoryBackUnlessTheUserChoseACollector() throws Exception {
        String jdtls = launcher().toString();
        var env = new HashMap<String, String>();
        List<String> g1 = List.of(
                "--jvm-arg=-XX:+UseG1GC",
                "--jvm-arg=-XX:G1PeriodicGCInterval=30000",
                "--jvm-arg=-XX:MaxHeapFreeRatio=50");

        List<String> command = JavaServerEnvironment.configure("java", List.of(jdtls, "-data", "/ws"), env);
        int at = command.indexOf(g1.get(0));
        assertTrue(at > 0, "G1 is chosen: " + command);
        assertEquals(g1, command.subList(at, at + g1.size()));
        assertTrue(command.stream().noneMatch(a -> a.contains("ParallelGC") || a.contains("GCTimeRatio")));

        List<String> zgc =
                JavaServerEnvironment.configure("java", List.of(jdtls, "--jvm-arg=-XX:+UseZGC", "-data", "/ws"), env);
        assertTrue(zgc.stream().noneMatch(g1::contains), "the user's collector gets none of G1's tuning: " + zgc);
        assertTrue(zgc.contains("--jvm-arg=-Xmx2G"), "the heap cap still comes");

        env.put("JDK_JAVA_OPTIONS", "-XX:+UseParallelGC");
        List<String> inherited = JavaServerEnvironment.configure("java", List.of(jdtls, "-data", "/ws"), env);
        assertTrue(inherited.stream().noneMatch(g1::contains), "a collector in the environment wins too: " + inherited);

        env.clear();
        List<String> ownMin = JavaServerEnvironment.configure(
                "java", List.of(jdtls, "--jvm-arg=-XX:MinHeapFreeRatio=60", "-data", "/ws"), env);
        assertTrue(ownMin.contains("--jvm-arg=-XX:+UseG1GC"));
        assertFalse(ownMin.contains("--jvm-arg=-XX:MaxHeapFreeRatio=50"), "a minimum above 50 would stop the JVM");
        env.put("JAVA_TOOL_OPTIONS", "-XX:MaxHeapFreeRatio=80");
        List<String> ownMax = JavaServerEnvironment.configure("java", List.of(jdtls, "-data", "/ws"), env);
        assertFalse(ownMax.contains("--jvm-arg=-XX:MaxHeapFreeRatio=50"), "the user's own maximum wins");
        assertTrue(ownMax.contains("--jvm-arg=-XX:G1PeriodicGCInterval=30000"));
    }

    /** A wrapper only gets the option jdtls needs through the environment: heap flags would reach debuggees. */
    @Test
    void onlyTheJoinOptionGoesThroughTheEnvironment() {
        var env = new HashMap<String, String>();
        JavaServerEnvironment.configure("java", List.of("my-jdtls"), env);
        assertEquals(OPTION, env.get("JDK_JAVA_OPTIONS"));
    }

    /** jdtls's launcher refuses a Java older than 21; Editora can name one it found. */
    @Test
    void theLauncherCanBeToldWhichJavaToRunOn() throws Exception {
        String jdtls = launcher().toString();
        assertEquals(
                List.of(jdtls, "--java-executable=/jdk21/bin/java", "-data", "/ws"),
                JavaServerEnvironment.withJavaExecutable(
                        List.of(jdtls, "-data", "/ws"), "/jdk21/bin/java", JavaServerEnvironment::isJdtlsLauncher));
        List<String> named = List.of(jdtls, "--java-executable=/mine/java");
        assertEquals(named, JavaServerEnvironment.withJavaExecutable(named, "/jdk21/bin/java", e -> true));
        assertEquals(List.of(jdtls), JavaServerEnvironment.withJavaExecutable(List.of(jdtls), null, e -> true));
        assertEquals(
                List.of("java", "-jar", "x.jar"),
                JavaServerEnvironment.withJavaExecutable(
                        List.of("java", "-jar", "x.jar"), "/jdk21/bin/java", e -> true));
    }

    /**
     * The default command is the bare name {@code jdtls}: it is jdtls's launcher when the {@code jdtls} on the PATH
     * the server is started with is. Taken as a path it named a file in Editora's working folder, so a jdtls on the
     * PATH never got {@code --java-executable}: on a JDK 21 PATH, jdtls 1.63 exited at every start.
     */
    @Test
    void aBareJdtlsOnTheLaunchPathIsTheLauncher(@TempDir Path dir) throws IOException {
        Path bin = Files.createDirectories(dir.resolve("jdtls/bin"));
        Path launcher = Files.writeString(bin.resolve("jdtls"), "#!/bin/sh\n");
        launcher.toFile().setExecutable(true);
        Files.writeString(bin.resolve("jdtls.py"), "");
        com.editora.process.ProcessRunner.useAugmentedPathForTest(bin.toString());
        try {
            assertTrue(JavaServerEnvironment.isJdtlsLauncher("jdtls"));
            assertEquals(
                    List.of("jdtls", "--java-executable=/jdk25/bin/java", "-data", "/d"),
                    JavaServerEnvironment.withJavaExecutable(
                            List.of("jdtls", "-data", "/d"),
                            "/jdk25/bin/java",
                            JavaServerEnvironment::isJdtlsLauncher));
            assertFalse(JavaServerEnvironment.isJdtlsLauncher("jdtls.bat"), "not on the PATH");
        } finally {
            com.editora.process.ProcessRunner.useAugmentedPathForTest(null);
        }
    }

    @Test
    void theSharedIndexFolderGoesOnTheLauncherAndOnADirectJavaCommand() throws Exception {
        String jdtls = launcher().toString();
        Path shared = dir.resolve("config/jdtls-shared-index");
        var env = new HashMap<String, String>();

        assertEquals(
                List.of(jdtls, "--jvm-arg=-Djdt.core.sharedIndexLocation=" + shared, "-data", "/ws"),
                JavaServerEnvironment.withSharedIndex(
                        List.of(jdtls, "-data", "/ws"), shared, env, JavaServerEnvironment::isJdtlsLauncher));
        assertEquals(
                List.of("/opt/jdk/bin/java", "-Djdt.core.sharedIndexLocation=" + shared, "-jar", "launcher.jar"),
                JavaServerEnvironment.withSharedIndex(
                        List.of("/opt/jdk/bin/java", "-jar", "launcher.jar"), shared, env, exe -> false));
        assertTrue(env.isEmpty(), "never through the environment: every JVM jdtls starts would inherit it");
    }

    @Test
    void theSharedIndexIsLeftOutWhenChosenAlreadyOrWhenTheCommandCannotTakeIt() throws Exception {
        String jdtls = launcher().toString();
        Path shared = dir.resolve("config/jdtls-shared-index");
        var none = new HashMap<String, String>();
        List<String> own = List.of(jdtls, "--jvm-arg=-Djdt.core.sharedIndexLocation=/mine", "-data", "/ws");
        assertEquals(own, JavaServerEnvironment.withSharedIndex(own, shared, none, exe -> true), "the user's wins");

        var inherited = new HashMap<String, String>();
        inherited.put("JDK_JAVA_OPTIONS", "-Djdt.core.sharedIndexLocation=/theirs");
        List<String> plain = List.of(jdtls, "-data", "/ws");
        assertEquals(plain, JavaServerEnvironment.withSharedIndex(plain, shared, inherited, exe -> true));

        List<String> wrapper = List.of("/home/me/bin/start-jdtls.sh");
        assertEquals(wrapper, JavaServerEnvironment.withSharedIndex(wrapper, shared, none, exe -> true));
        assertEquals(plain, JavaServerEnvironment.withSharedIndex(plain, null, none, exe -> true), "no config folder");
        assertEquals(List.of(), JavaServerEnvironment.withSharedIndex(List.of(), shared, none, exe -> true));
    }
}
