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

    /** Whether {@code buildFileText} applies the Spring Boot Gradle plugin. */
    public static boolean isSpringBootGradle(String buildFileText) {
        if (buildFileText == null) {
            return false;
        }
        return buildFileText.contains("org.springframework.boot")
                || buildFileText.contains("spring-boot-gradle-plugin");
    }
}
