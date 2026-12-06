package com.editora.build;

import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Startup (0.23.0 on): JNA unpacked its native library into a temp folder at every launch, and the macOS keychain
 * client loads it while JavaFX starts; a freshly written library is checked before it may load, which cost about 70
 * ms before {@code start()} on an M5 Mac. The packaged app ships the library beside it and the launcher points JNA at
 * it. These pin both halves: the launcher option, and {@code scripts/aot_build.java}'s copy.
 */
class JnaDispatchStagingTest {

    private static final Path REPO = Path.of(System.getProperty("user.dir"));

    private static Class<?> aotBuild;

    @BeforeAll
    static void compileTheBuildScript() throws Exception {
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
        aotBuild = new URLClassLoader(new URL[] {classes.toUri().toURL()}, null).loadClass("aot_build");
    }

    @Test
    void thePackagedLauncherLoadsJnaFromTheStagedCopy() throws Exception {
        String pom = Files.readString(REPO.resolve("pom.xml"), StandardCharsets.UTF_8);
        String dir = (String) field("JNA_NATIVE_DIR");
        assertTrue(
                pom.contains("<javaOption>-Djna.boot.library.path=$APPDIR/" + dir + "</javaOption>"),
                "the jpackage launcher must point JNA at $APPDIR/" + dir
                        + ", where aot_build.java stages its library; without it JNA unpacks one at every launch");
    }

    @Test
    void theStagingCopiesThisPlatformsLibraryOutOfTheModule(@TempDir Path tmp) throws Exception {
        Path modules = tmp.resolve("modules");
        byte[] mac = {1, 2, 3};
        byte[] linux = {4, 5};
        write(modules.resolve("com.sun.jna/com/sun/jna/darwin-aarch64/libjnidispatch.jnilib"), mac);
        write(modules.resolve("com.sun.jna/com/sun/jna/linux-x86-64/libjnidispatch.so"), linux);
        Path appDir = tmp.resolve("app");

        Path staged = stage(modules, appDir, "Mac OS X", "aarch64");
        assertEquals(appDir.resolve("native").resolve("libjnidispatch.jnilib"), staged);
        assertArrayEquals(mac, Files.readAllBytes(staged));

        staged = stage(modules, appDir, "Linux", "amd64");
        assertEquals(appDir.resolve("native").resolve("libjnidispatch.so"), staged);
        assertArrayEquals(linux, Files.readAllBytes(staged));

        assertNull(stage(modules, appDir, "Windows 11", "amd64"), "none in this image: nothing staged");
        assertNull(stage(modules, appDir, "Linux", "riscv64"), "a platform Editora does not ship");
    }

    /** Every name the staging asks for is where the JNA this build ships keeps it. */
    @Test
    void everyShippedPlatformsResourceIsInTheJnaJar() throws Exception {
        for (List<String> platform : List.of(
                List.of("Mac OS X", "aarch64"),
                List.of("Mac OS X", "x86_64"),
                List.of("Linux", "amd64"),
                List.of("Linux", "aarch64"),
                List.of("Windows 11", "amd64"),
                List.of("Windows 11", "aarch64"))) {
            String resource = (String) method("jnaDispatchResource", String.class, String.class)
                    .invoke(null, platform.get(0), platform.get(1));
            assertNotNull(resource, platform.toString());
            assertNotNull(
                    com.sun.jna.Native.class.getResource("/" + resource),
                    "JNA keeps no " + resource + " (" + platform + ")");
        }
    }

    private static Path stage(Path modules, Path appDir, String os, String arch) throws Exception {
        return (Path) method("stageJnaDispatch", Path.class, Path.class, String.class, String.class)
                .invoke(null, modules, appDir, os, arch);
    }

    private static void write(Path file, byte[] bytes) throws Exception {
        Files.createDirectories(file.getParent());
        Files.write(file, bytes);
    }

    private static Method method(String name, Class<?>... types) throws Exception {
        Method m = aotBuild.getDeclaredMethod(name, types);
        m.setAccessible(true);
        return m;
    }

    private static Object field(String name) throws Exception {
        var f = aotBuild.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(null);
    }
}
