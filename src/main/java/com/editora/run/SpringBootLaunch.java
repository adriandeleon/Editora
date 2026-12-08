package com.editora.run;

import java.util.List;
import java.util.Map;

import com.editora.build.SpringBootRun;
import com.editora.config.RunConfiguration;
import org.jspecify.annotations.Nullable;

/**
 * What a Spring Boot run configuration says about the app's port before it runs: the profiles it activates and
 * includes, and the port it sets, each as Spring Boot ranks its sources: a program argument ({@code
 * --spring.profiles.active=}, {@code --spring.profiles.include=}, {@code --server.port=}) beats a system property
 * ({@code -D…}), which beats an environment variable ({@code SPRING_PROFILES_ACTIVE}, {@code SPRING_PROFILES_INCLUDE},
 * {@code SERVER_PORT}); the configuration's Profiles field is a program argument the user's own arguments come after.
 * Pure.
 *
 * @param profiles the profiles it activates, empty when it names none (the project's files decide then)
 * @param include the profiles it includes, empty when it names none (the project's files decide then)
 * @param port the port it sets, else null (the project's files decide then)
 */
public record SpringBootLaunch(
        List<String> profiles,
        List<String> include,
        @Nullable Integer port) {

    /** No configuration: nothing named. */
    public static final SpringBootLaunch NONE = new SpringBootLaunch(List.of(), List.of(), null);

    /** What {@code cfg} names; {@link #NONE} for no configuration, or one that is not a Spring Boot one. */
    public static SpringBootLaunch of(@Nullable RunConfiguration cfg) {
        if (cfg == null || !cfg.isSpringBoot()) {
            return NONE;
        }
        List<String> args = parse(cfg.args());
        List<String> vm = parse(cfg.vmArgs());
        Map<String, String> env;
        try {
            env = EnvVars.parse(cfg.env());
        } catch (RuntimeException e) {
            env = Map.of(); // an unclosed quote: the launch itself says so
        }
        String profiles = first(
                last(args, "--spring.profiles.active="),
                SpringBootRun.profileNames(cfg.target()).isEmpty() ? null : cfg.target(),
                last(vm, "-Dspring.profiles.active="),
                env.get("SPRING_PROFILES_ACTIVE"));
        String include = first(
                last(args, "--spring.profiles.include="),
                last(vm, "-Dspring.profiles.include="),
                env.get("SPRING_PROFILES_INCLUDE"));
        String port = first(last(args, "--server.port="), last(vm, "-Dserver.port="), env.get("SERVER_PORT"));
        return new SpringBootLaunch(
                SpringBootRun.profileNames(profiles), SpringBootRun.profileNames(include), port(port));
    }

    private static List<String> parse(String text) {
        try {
            return ProgramArgs.tokenize(text == null ? "" : text);
        } catch (RuntimeException e) {
            return List.of(); // an unclosed quote: the launch itself says so
        }
    }

    /** The value of the last of {@code list}'s items that start with {@code prefix}, else null. */
    private static @Nullable String last(List<String> list, String prefix) {
        String out = null;
        for (String a : list) {
            if (a.startsWith(prefix)) {
                out = a.substring(prefix.length());
            }
        }
        return out;
    }

    private static @Nullable String first(@Nullable String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v;
            }
        }
        return null;
    }

    private static @Nullable Integer port(@Nullable String value) {
        String v = value == null ? "" : value.strip();
        if (v.isEmpty() || v.length() > 5 || !v.chars().allMatch(Character::isDigit)) {
            return null;
        }
        int port = Integer.parseInt(v);
        return port > 0 && port <= 65_535 ? port : null;
    }
}
