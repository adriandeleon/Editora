package com.editora.build;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;

/**
 * What running a Spring Boot app adds to running a Java main class: the active profiles, and the JVM options that
 * let the Spring Boot language server read the running app's beans, mappings and environment (live data, over
 * JMX). Also what a Spring Boot project offers to choose from: its profiles, named by its {@code
 * application-<profile>.properties} and {@code .yml} files, and whether it has the actuator, without which there is
 * no live data to read. Pure, apart from {@link #profiles} and {@link #hasActuator}, which read files (off the FX
 * thread).
 */
public final class SpringBootRun {

    /** The run configuration type of a Spring Boot app. */
    public static final String TYPE = "spring-boot";

    /** The system property the Spring Boot language server names a running app's project by. */
    static final String PROJECT_NAME_PROPERTY = "-Dspring.boot.project.name=";

    private static final Pattern PROFILE_FILE =
            Pattern.compile("application-([A-Za-z0-9_.\\-]+)\\.(?:properties|ya?ml)", Pattern.CASE_INSENSITIVE);

    private static final Pattern PROFILE_NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_.\\-]*");

    private SpringBootRun() {}

    /**
     * The JVM options live data needs, for the project named {@code projectName}: JMX on, every actuator endpoint
     * readable over JMX (not over HTTP), the admin MBean, and the project's name, by which the Spring Boot server
     * matches the app to its project. The options {@code vmArgs} already sets are not added again, so a user's own
     * value wins.
     */
    public static List<String> liveDataOptions(String projectName, List<String> vmArgs) {
        List<String> wanted = List.of(
                "-Dspring.jmx.enabled=true",
                "-Dmanagement.endpoints.jmx.exposure.include=*",
                "-Dspring.application.admin.enabled=true",
                PROJECT_NAME_PROPERTY + projectName);
        List<String> out = new ArrayList<>();
        for (String option : wanted) {
            String key = option.substring(0, option.indexOf('=') + 1);
            if (vmArgs.stream().noneMatch(a -> a.startsWith(key))) {
                out.add(option);
            }
        }
        return out;
    }

    /**
     * The program argument that activates {@code profiles} (comma- or space-separated, as typed), or null when it
     * names none. Names that are not profile names are left out.
     */
    public static @Nullable String profilesArgument(@Nullable String profiles) {
        List<String> names = profileNames(profiles);
        return names.isEmpty() ? null : "--spring.profiles.active=" + String.join(",", names);
    }

    /** The profile names in {@code profiles}, in order, each once. */
    public static List<String> profileNames(@Nullable String profiles) {
        List<String> out = new ArrayList<>();
        if (profiles == null) {
            return out;
        }
        for (String name : profiles.split("[,\\s]+")) {
            if (PROFILE_NAME.matcher(name).matches() && !out.contains(name)) {
                out.add(name);
            }
        }
        return out;
    }

    /** The profile a configuration file name stands for ({@code application-dev.yml} → {@code dev}), or null. */
    public static @Nullable String profileOf(@Nullable String fileName) {
        Matcher m = fileName == null ? null : PROFILE_FILE.matcher(fileName);
        return m != null && m.matches() ? m.group(1) : null;
    }

    /**
     * The profiles {@code project} has a configuration file for, in {@code src/main/resources} and its {@code
     * config/} folder, sorted. Reads the folder: off the FX thread.
     */
    public static List<String> profiles(@Nullable Path project) {
        TreeSet<String> out = new TreeSet<>();
        if (project == null) {
            return List.of();
        }
        for (Path dir : List.of(project.resolve("src/main/resources"), project.resolve("src/main/resources/config"))) {
            if (!Files.isDirectory(dir)) {
                continue;
            }
            try (Stream<Path> files = Files.list(dir)) {
                files.forEach(f -> {
                    Path name = f.getFileName();
                    String profile = name == null ? null : profileOf(name.toString());
                    if (profile != null) {
                        out.add(profile);
                    }
                });
            } catch (IOException | RuntimeException e) {
                // unreadable: no profiles from it
            }
        }
        return List.copyOf(out);
    }

    /**
     * Whether {@code project}'s build has the actuator ({@code spring-boot-starter-actuator}, or the bare {@code
     * spring-boot-actuator}), without which a running app has no live data to read. Reads its build file (or the
     * build above it, for a module): off the FX thread.
     */
    public static boolean hasActuator(@Nullable Path project) {
        Path dir = project == null ? null : project.toAbsolutePath().normalize();
        for (int level = 0; dir != null && level < 4; level++, dir = dir.getParent()) {
            for (String name : List.of("pom.xml", "build.gradle", "build.gradle.kts")) {
                Path build = dir.resolve(name);
                if (Files.isRegularFile(build) && mentionsActuator(read(build))) {
                    return true;
                }
            }
            if (Files.exists(dir.resolve(".git"))) {
                break;
            }
        }
        return false;
    }

    /** Whether a build file's text depends on the actuator. Pure. */
    static boolean mentionsActuator(String buildText) {
        return buildText.toLowerCase(Locale.ROOT).contains("spring-boot-actuator")
                || buildText.contains("spring-boot-starter-actuator")
                || CATALOG_ACTUATOR.matcher(buildText).find();
    }

    /**
     * A Gradle version catalog's accessor for the actuator: {@code libs.spring.boot.starter.actuator}, or the
     * {@code springBootStarterActuator} spelling of a camel-case alias.
     */
    private static final java.util.regex.Pattern CATALOG_ACTUATOR = java.util.regex.Pattern.compile(
            "\\b\\w+\\.(?:[\\w.]*\\.)?(?:starter\\.actuator|starterActuator|actuator)\\b");

    /** The actuator starter, as a build names it. */
    public static final String ACTUATOR = "org.springframework.boot:spring-boot-starter-actuator";

    /**
     * The build file of {@code project} itself (a module's own, not its parent's) that the actuator is added to:
     * {@code pom.xml}, else {@code build.gradle.kts}, else {@code build.gradle}; null when it has none. Reads the
     * folder: off the FX thread.
     */
    public static @Nullable Path buildFile(Path project) {
        for (String name : List.of("pom.xml", "build.gradle.kts", "build.gradle")) {
            Path build = project.resolve(name);
            if (Files.isRegularFile(build)) {
                return build;
            }
        }
        return null;
    }

    /** The line that adds the actuator to the build file named {@code fileName}, as its dependencies list it. Pure. */
    public static String actuatorLine(String fileName) {
        if (fileName.equals("pom.xml")) {
            return "<dependency><groupId>org.springframework.boot</groupId>"
                    + "<artifactId>spring-boot-starter-actuator</artifactId></dependency>";
        }
        return fileName.endsWith(".kts") ? "implementation(\"" + ACTUATOR + "\")" : "implementation '" + ACTUATOR + "'";
    }

    /** A Gradle build's top-level {@code dependencies {} block's first line, at column 0. */
    private static final Pattern GRADLE_DEPENDENCIES = Pattern.compile("(?m)^dependencies\\s*\\{[ \\t]*\\R");

    /**
     * The build file's text (named {@code fileName}) with the actuator starter added to its dependencies, or null when
     * it has it already or there is no place to add it (a Gradle build with no top-level {@code dependencies} block).
     * Pure.
     */
    public static @Nullable String withActuator(String fileName, String text) {
        if (mentionsActuator(text)) {
            return null;
        }
        if (fileName.equals("pom.xml")) {
            String out = com.editora.maven.PomEdits.addDependency(
                    text, "org.springframework.boot", "spring-boot-starter-actuator");
            return out.equals(text) ? null : out;
        }
        Matcher m = GRADLE_DEPENDENCIES.matcher(text);
        if (!m.find()) {
            return null;
        }
        Matcher next = Pattern.compile("[ \\t]+").matcher(text);
        String indent = next.region(m.end(), text.length()).lookingAt() ? next.group() : "    ";
        return text.substring(0, m.end()) + indent + actuatorLine(fileName) + "\n" + text.substring(m.end());
    }

    /** A Spring Boot project's application class: its fully qualified name, and the file that declares it. */
    public record Application(String fqn, Path file) {}

    /** How many source files {@link #application} reads at most: a big tree is not read whole. */
    static final int MAX_SOURCES = 2000;

    /** A source file larger than this is not read: an application class is a small file. */
    static final long MAX_SOURCE_BYTES = 256 * 1024;

    /**
     * Whether a Java file's text is a Spring Boot application's: annotated {@code @SpringBootApplication}, by its
     * simple or its full name. Pure.
     */
    public static boolean isApplication(@Nullable String javaText) {
        return javaText != null && APPLICATION.matcher(javaText).find();
    }

    private static final Pattern APPLICATION =
            Pattern.compile("@(?:org\\.springframework\\.boot\\.autoconfigure\\.)?SpringBootApplication\\b");

    /**
     * The application class of the Spring Boot project at {@code project}: the class with a {@code main} that is
     * annotated {@code @SpringBootApplication}, in its {@code src/main/java} or a module's (one or two folders down),
     * the shallowest file first. Null when there is none. Reads files: off the FX thread.
     */
    public static @Nullable Application application(@Nullable Path project) {
        if (project == null || !Files.isDirectory(project)) {
            return null;
        }
        List<Path> sources = new ArrayList<>();
        for (Path dir : sourceFolders(project)) {
            try (Stream<Path> walk = Files.walk(dir)) {
                walk.filter(f -> f.toString().endsWith(".java") && Files.isRegularFile(f))
                        .limit(MAX_SOURCES)
                        .forEach(sources::add);
            } catch (IOException | RuntimeException e) {
                // unreadable: nothing from it
            }
        }
        sources.sort(java.util.Comparator.<Path>comparingInt(Path::getNameCount).thenComparing(Path::toString));
        for (Path file : sources.subList(0, Math.min(sources.size(), MAX_SOURCES))) {
            String text = readSmall(file);
            if (isApplication(text)) {
                List<com.editora.run.MainMethodScanner.MainMethod> mains = com.editora.run.MainMethodScanner.scan(text);
                if (!mains.isEmpty()) {
                    return new Application(mains.get(0).fqn(), file);
                }
            }
        }
        return null;
    }

    /** {@code src/main/java} of {@code project} and of the modules one and two folders below it. */
    private static List<Path> sourceFolders(Path project) {
        List<Path> out = new ArrayList<>();
        List<Path> level = List.of(project);
        for (int depth = 0; depth < 3 && !level.isEmpty(); depth++) {
            List<Path> next = new ArrayList<>();
            for (Path dir : level) {
                Path src = dir.resolve("src/main/java");
                if (Files.isDirectory(src)) {
                    out.add(src);
                }
                if (depth < 2) {
                    next.addAll(children(dir));
                }
            }
            level = next;
        }
        return out;
    }

    /** The folders in {@code dir} a module can be in: not hidden, not build output or sources. */
    private static List<Path> children(Path dir) {
        try (Stream<Path> list = Files.list(dir)) {
            return list.filter(Files::isDirectory)
                    .filter(d -> {
                        Path name = d.getFileName();
                        String n = name == null ? "" : name.toString();
                        return !n.startsWith(".") && !NOT_MODULES.contains(n);
                    })
                    .sorted()
                    .limit(200)
                    .toList();
        } catch (IOException | RuntimeException e) {
            return List.of();
        }
    }

    private static final java.util.Set<String> NOT_MODULES =
            java.util.Set.of("src", "target", "build", "out", "bin", "node_modules", "gradle");

    private static String readSmall(Path file) {
        try {
            return Files.size(file) > MAX_SOURCE_BYTES ? "" : Files.readString(file);
        } catch (IOException | RuntimeException e) {
            return "";
        }
    }

    /**
     * {@code typed} (profiles, comma- or space-separated, as in a configuration's Profiles field) with {@code profile}
     * added at its end, or taken out when it is there already: what picking a suggested profile does. Pure.
     */
    public static String toggleProfile(@Nullable String typed, String profile) {
        List<String> names = profileNames(typed);
        if (!names.remove(profile)) {
            names.add(profile);
        }
        return String.join(",", names);
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException | RuntimeException e) {
            return "";
        }
    }
}
