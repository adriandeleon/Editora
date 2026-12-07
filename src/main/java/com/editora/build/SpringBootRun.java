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

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException | RuntimeException e) {
            return "";
        }
    }
}
