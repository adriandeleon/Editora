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

    /**
     * The project folder of {@code file}: the nearest folder at or above it with a {@code pom.xml},
     * {@code build.gradle} or {@code build.gradle.kts}, or null when there is none. Reads files: off the FX thread.
     */
    public static @Nullable Path projectRoot(@Nullable Path file) {
        Path dir = file == null ? null : file.toAbsolutePath().normalize();
        if (dir != null && !Files.isDirectory(dir)) {
            dir = dir.getParent();
        }
        for (int level = 0; dir != null && level < MAX_LEVELS; level++, dir = dir.getParent()) {
            for (String name : BUILD_FILES) {
                if (Files.isRegularFile(dir.resolve(name))) {
                    return dir;
                }
            }
        }
        return null;
    }

    /** The port a Spring Boot app listens on when its configuration names none. */
    public static final int DEFAULT_PORT = 8080;

    /**
     * The port {@code project}'s app listens on: {@code server.port} in its {@code src/main/resources/
     * application.properties}, else in its {@code application.yml} or {@code .yaml}, else {@link #DEFAULT_PORT}. A
     * literal number only: a {@code ${PORT:8081}} placeholder, or {@code 0} (a random port), counts as none. Reads
     * files: call it off the FX thread.
     */
    public static int serverPort(@Nullable Path project) {
        if (project == null) {
            return DEFAULT_PORT;
        }
        Path resources = project.resolve("src/main/resources");
        Integer port = propertiesPort(readQuietly(resources.resolve("application.properties")));
        for (String yaml : List.of("application.yml", "application.yaml")) {
            if (port == null) {
                port = yamlPort(readQuietly(resources.resolve(yaml)));
            }
        }
        return port == null ? DEFAULT_PORT : port;
    }

    /** {@code server.port=N} (or {@code :} {@code N}) on a line of a {@code .properties} text, else null. Pure. */
    static @Nullable Integer propertiesPort(String text) {
        for (String line : text.split("\\R")) {
            String s = line.strip();
            if (s.startsWith("server.port")) {
                String rest = s.substring("server.port".length()).stripLeading();
                if (!rest.isEmpty() && (rest.charAt(0) == '=' || rest.charAt(0) == ':')) {
                    return port(rest.substring(1));
                }
            }
        }
        return null;
    }

    /**
     * {@code port: N} indented under a {@code server:} at the start of a line of a YAML text, else null. Read line by
     * line, so no text can make it slow. Pure.
     */
    static @Nullable Integer yamlPort(String text) {
        boolean underServer = false;
        for (String line : text.split("\\R")) {
            if (line.isBlank() || line.stripLeading().startsWith("#")) {
                continue;
            }
            boolean indented = line.charAt(0) == ' ' || line.charAt(0) == '\t';
            if (!indented) {
                underServer = line.strip().equals("server:");
            } else if (underServer) {
                String s = line.strip();
                if (s.startsWith("port:")) {
                    return port(s.substring("port:".length()));
                }
            }
        }
        return null;
    }

    /** A literal port number (1–65535), else null: a placeholder or {@code 0} is no port. */
    private static @Nullable Integer port(String value) {
        String v = value.strip();
        if (v.isEmpty() || v.length() > 5 || !v.chars().allMatch(Character::isDigit)) {
            return null;
        }
        int port = Integer.parseInt(v);
        return port > 0 && port <= 65_535 ? port : null;
    }

    private static String readQuietly(Path f) {
        if (!Files.isRegularFile(f)) {
            return "";
        }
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
