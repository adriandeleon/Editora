package com.editora.dap;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The source folders a JVM-language session looks frames up under: an
 * attach, or a program in a multi-file build, sent only the build root, under which JDI's package path
 * ({@code com/acme/Util.kt}) is never found, so every file but the launched one showed no source.
 */
class JvmSessionsSourceSetsTest {

    private static Path dir(Path root, String relative) throws Exception {
        return Files.createDirectories(root.resolve(relative));
    }

    @Test
    void eachModulesSourceSetsAreRootsAndBuildOutputIsNot(@TempDir Path root) throws Exception {
        Files.writeString(root.resolve("settings.gradle.kts"), "");
        Path mainKotlin = dir(root, "src/main/kotlin");
        Path testKotlin = dir(root, "src/test/kotlin");
        Path moduleGroovy = dir(root, "lib/src/main/groovy");
        dir(root, "src/main/kotlin/com/acme"); // packages below a root are not roots
        dir(root, "build/src/main/kotlin"); // generated, under build output
        dir(root, "node_modules/x/src/main/java");
        dir(root, "docs/notes"); // no source set

        List<String> roots = JvmSessions.sourceSetRoots(root);
        assertTrue(roots.contains(mainKotlin.toString()), roots::toString);
        assertTrue(roots.contains(testKotlin.toString()), roots::toString);
        assertTrue(roots.contains(moduleGroovy.toString()), roots::toString);
        assertTrue(roots.contains(root.resolve("src").toString()), "a bare src (Clojure) is one too");
        assertFalse(roots.stream().anyMatch(r -> r.contains("build") || r.contains("node_modules")), roots::toString);
        assertFalse(roots.contains(mainKotlin.resolve("com/acme").toString()), roots::toString);
        assertEquals(List.of(), JvmSessions.sourceSetRoots(null));
    }

    @Test
    void theBuildRootIsTheNearestFolderWithABuildFileAndALooseFileHasNone(@TempDir Path root) throws Exception {
        Files.writeString(root.resolve("pom.xml"), "<project/>");
        Path file = dir(root, "src/main/java/p").resolve("Main.java");
        Files.writeString(file, "package p;");
        assertEquals(root.toAbsolutePath(), JvmSessions.buildRoot(file));

        Path loose = dir(root.resolve("..").normalize(), "loose-" + root.getFileName())
                .resolve("Script.groovy");
        Files.writeString(loose, "println 1");
        assertNull(JvmSessions.buildRoot(loose), "no walk of a loose script's folder");
    }

    @Test
    void theSourceSetsAreAddedAfterTheRootsALaunchAlreadyHas(@TempDir Path root) throws Exception {
        Files.writeString(root.resolve("build.gradle"), "");
        Path main = dir(root, "src/main/groovy");
        Path file = main.resolve("App.groovy");
        Files.writeString(file, "println 1");
        Map<String, Object> launch = new LinkedHashMap<>();
        launch.put("sourceRoots", List.of("/given"));
        JvmSessions.addSourceSets(launch, file);
        @SuppressWarnings("unchecked")
        List<String> roots = (List<String>) launch.get("sourceRoots");
        assertEquals("/given", roots.getFirst());
        assertTrue(roots.contains(main.toString()), roots::toString);

        Map<String, Object> none = new LinkedHashMap<>();
        JvmSessions.addSourceSets(none, root.resolve("..").normalize().resolve("elsewhere/X.kt"));
        assertFalse(none.containsKey("sourceRoots"), "nothing added without a build");
    }
}
