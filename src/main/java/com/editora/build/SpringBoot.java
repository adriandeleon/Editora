package com.editora.build;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * Detects a Spring Boot Gradle project from its build script, so the no-jdtls Gradle Run fallback can run
 * {@code bootRun} (the Spring Boot plugin's task) instead of {@code run} (the {@code application} plugin's,
 * which a Spring Boot project often doesn't apply). Pure and unit-tested — a lightweight text sniff of the
 * Spring Boot plugin id, not a real Gradle parse.
 *
 * <p>Maven needs no equivalent: the Maven fallback launches {@code java -cp <full classpath> <mainClass>},
 * and a Spring Boot {@code @SpringBootApplication} {@code main} runs fine that way.
 *
 * <p>Also tells whether a file belongs to a Spring Boot project at all ({@link #inSpringBootProject}), which
 * decides whether its {@code application.properties} goes to the Spring Boot language server.
 */
public final class SpringBoot {

    private SpringBoot() {}

    /**
     * The Gradle build script at {@code root} ({@code build.gradle}, else {@code build.gradle.kts}) as text, for
     * the Spring Boot sniff and the application-plugin main class; {@code ""} when neither is readable.
     */
    public static String readGradleBuildFile(java.nio.file.@Nullable Path root) {
        if (root == null) {
            return "";
        }
        for (String name : List.of("build.gradle", "build.gradle.kts")) {
            Path f = root.resolve(name);
            if (Files.isRegularFile(f)) {
                try {
                    return Files.readString(f);
                } catch (IOException e) {
                    return "";
                }
            }
        }
        return "";
    }

    /** The Gradle task to run for a project whose build script is {@code buildFileText}: {@code bootRun}
     *  when the Spring Boot plugin is applied, else {@code run}. */
    public static String gradleRunTask(String buildFileText) {
        return isSpringBootGradle(buildFileText) ? "bootRun" : "run";
    }

    /** The build files whose text says whether a folder is a Spring Boot project. */
    private static final List<String> BUILD_FILES = List.of("pom.xml", "build.gradle", "build.gradle.kts");

    /** How many folders above a file {@link #inSpringBootProject} looks through for a build file. */
    private static final int MAX_LEVELS = 12;

    /**
     * Whether a Maven or Gradle build file's text uses Spring Boot: a {@code spring-boot-starter-parent} parent,
     * a Spring Boot BOM or starter dependency, or the Spring Boot Gradle plugin. Every one of those names the
     * {@code org.springframework.boot} group or a {@code spring-boot-} artifact. Pure.
     */
    public static boolean usesSpringBoot(@Nullable String buildFileText) {
        if (buildFileText == null || buildFileText.isEmpty()) {
            return false;
        }
        return buildFileText.contains("org.springframework.boot")
                || buildFileText.contains("spring-boot-starter")
                || buildFileText.contains("spring-boot-dependencies")
                || buildFileText.contains("spring-boot-gradle-plugin");
    }

    /**
     * Whether {@code file} belongs to a Spring Boot project: a {@code pom.xml}, {@code build.gradle} or
     * {@code build.gradle.kts} in its folder or one above it ({@value #MAX_LEVELS} at most, and not above the
     * repository's root) {@linkplain #usesSpringBoot uses Spring Boot}. Looking above the nearest build file
     * finds a module whose Spring Boot parent or plugin is declared by its reactor or root build. Reads files:
     * call it off the FX thread.
     */
    public static boolean inSpringBootProject(@Nullable Path file) {
        Path dir = file == null ? null : file.toAbsolutePath().normalize().getParent();
        for (int level = 0; dir != null && level < MAX_LEVELS; level++, dir = dir.getParent()) {
            for (String name : BUILD_FILES) {
                Path f = dir.resolve(name);
                if (Files.isRegularFile(f) && usesSpringBoot(readQuietly(f))) {
                    return true;
                }
            }
            if (Files.exists(dir.resolve(".git"))) {
                return false; // the repository's root: a build above it is another project's
            }
        }
        return false;
    }

    private static String readQuietly(Path f) {
        try {
            return Files.readString(f);
        } catch (IOException | RuntimeException e) {
            return ""; // unreadable or not UTF-8: not evidence either way
        }
    }

    /** Whether {@code buildFileText} applies the Spring Boot Gradle plugin. */
    public static boolean isSpringBootGradle(String buildFileText) {
        if (buildFileText == null) {
            return false;
        }
        return buildFileText.contains("org.springframework.boot")
                || buildFileText.contains("spring-boot-gradle-plugin");
    }
}
