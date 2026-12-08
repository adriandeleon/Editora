package com.editora.build;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
     * A Gradle version catalog's accessor for Spring Boot: {@code libs.plugins.spring.boot} (the plugin under the
     * alias {@code spring-boot}, {@code springboot} or {@code springBoot}), {@code libs.spring.boot.starter.web} (a
     * starter). The coordinates are in {@code gradle/libs.versions.toml}; the build script names only these.
     */
    private static final java.util.regex.Pattern CATALOG_ACCESSOR =
            java.util.regex.Pattern.compile("\\b\\w+\\.(?:plugins\\.)?spring(?:\\.boot|boot|Boot)\\b");

    /**
     * Whether a Maven or Gradle build file's text uses Spring Boot: a {@code spring-boot-starter-parent} parent,
     * a Spring Boot BOM or starter dependency, or the Spring Boot Gradle plugin. Every one of those names the
     * {@code org.springframework.boot} group or a {@code spring-boot-} artifact, or (a Gradle build with a version
     * catalog) a {@linkplain #CATALOG_ACCESSOR catalog accessor} for one. Pure.
     */
    public static boolean usesSpringBoot(@Nullable String buildFileText) {
        if (buildFileText == null || buildFileText.isEmpty()) {
            return false;
        }
        return buildFileText.contains("org.springframework.boot")
                || buildFileText.contains("spring-boot-starter")
                || buildFileText.contains("spring-boot-dependencies")
                || buildFileText.contains("spring-boot-gradle-plugin")
                || CATALOG_ACCESSOR.matcher(buildFileText).find();
    }

    /** How deep below a project's root {@link #modulesUseSpringBoot} looks for a module's build file. */
    private static final int MODULE_DEPTH = 2;

    /** How many folders {@link #modulesUseSpringBoot} looks in at most: a big tree is not walked whole. */
    private static final int MAX_MODULE_FOLDERS = 400;

    /**
     * Whether a module of the project at {@code root} uses Spring Boot: a build file in a folder at most
     * {@value #MODULE_DEPTH} below it does. An aggregator {@code pom.xml} (only {@code <modules>}) or a Gradle root
     * build with Spring Boot in its subprojects alone says nothing of it itself. Hidden folders and build output are
     * skipped. Reads files: call it off the FX thread.
     */
    public static boolean modulesUseSpringBoot(@Nullable Path root) {
        if (root == null || !Files.isDirectory(root)) {
            return false;
        }
        java.util.ArrayDeque<Path> folders = new java.util.ArrayDeque<>(List.of(root));
        java.util.ArrayDeque<Integer> depths = new java.util.ArrayDeque<>(List.of(0));
        int looked = 0;
        while (!folders.isEmpty() && looked < MAX_MODULE_FOLDERS) {
            Path dir = folders.removeFirst();
            int depth = depths.removeFirst();
            looked++;
            if (depth > 0) {
                for (String name : BUILD_FILES) {
                    Path f = dir.resolve(name);
                    if (Files.isRegularFile(f) && usesSpringBoot(readQuietly(f))) {
                        return true;
                    }
                }
            }
            if (depth == MODULE_DEPTH) {
                continue;
            }
            try (java.util.stream.Stream<Path> children = Files.list(dir)) {
                for (Path child : children.sorted().toList()) {
                    String name = child.getFileName() == null
                            ? ""
                            : child.getFileName().toString();
                    if (Files.isDirectory(child, java.nio.file.LinkOption.NOFOLLOW_LINKS)
                            && !name.startsWith(".")
                            && !SKIPPED_FOLDERS.contains(name)) {
                        folders.addLast(child);
                        depths.addLast(depth + 1);
                    }
                }
            } catch (IOException | RuntimeException e) {
                // unreadable: not evidence either way
            }
        }
        return false;
    }

    /** Folders that hold no module: build output, dependencies, sources. */
    private static final java.util.Set<String> SKIPPED_FOLDERS =
            java.util.Set.of("target", "build", "out", "bin", "node_modules", "src", "gradle");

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
     * The line a Spring Boot app logs when its web server is up, and the port it took: {@code Tomcat started on port
     * 8080 (http) with context path '/'} (Boot 3), {@code Tomcat started on port(s): 8080 (http)} (Boot 2), and the same
     * for Jetty, Netty and Undertow. The first number is the app's own port.
     */
    private static final Pattern STARTED_ON_PORT =
            Pattern.compile("\\b(?:Tomcat|Jetty|Netty|Undertow) started on port(?:\\(s\\))?:?\\s*(\\d{1,5})\\b");

    /**
     * The port the running app's web server says it took, from one line of its console ({@link #STARTED_ON_PORT}),
     * else null: the live port, which {@code --server.port}, a profile's file or port 0 can make differ from
     * {@link #serverPort}. Pure.
     */
    public static @Nullable Integer startedPort(String line) {
        if (!line.contains(" started on port")) { // cheap: every console line of a Spring Boot run comes here
            return null;
        }
        Matcher m = STARTED_ON_PORT.matcher(line);
        if (!m.find()) {
            return null;
        }
        int port = Integer.parseInt(m.group(1));
        return port > 0 && port <= 65_535 ? port : null;
    }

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
                || buildFileText.contains("spring-boot-gradle-plugin")
                || CATALOG_PLUGIN.matcher(buildFileText).find();
    }

    /** A version catalog's accessor for the Spring Boot Gradle plugin: {@code libs.plugins.spring.boot}. */
    private static final java.util.regex.Pattern CATALOG_PLUGIN =
            java.util.regex.Pattern.compile("\\b\\w+\\.plugins\\.spring(?:\\.boot|boot|Boot)\\b");
}
