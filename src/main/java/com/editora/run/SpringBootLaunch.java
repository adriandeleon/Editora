package com.editora.run;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.editora.build.SpringBoot;
import com.editora.build.SpringBootRun;
import com.editora.config.RunConfiguration;
import com.editora.process.ProgramArgs;
import org.jspecify.annotations.Nullable;

/**
 * What a Spring Boot run configuration says about the app's port before it runs: the profiles it activates and
 * includes, the port it sets, and the properties a {@code ${NAME:default}} placeholder in the app's configuration
 * files can name. Each property is looked up as Spring Boot ranks its sources: a program argument ({@code
 * --server.port=}) beats a system property ({@code -Dserver.port=}), which beats the environment ({@code SERVER_PORT}:
 * the configuration's variables over the ones the run inherits); the configuration's Profiles field is a program
 * argument the user's own arguments come after. Pure.
 *
 * @param profiles the profiles it activates, empty when it names none (the project's files decide then)
 * @param include the profiles it includes, empty when it names none (the project's files decide then)
 * @param port the port it sets, else null (the project's files decide then)
 * @param properties its {@code --name=value} arguments and {@code -Dname=value} options, the arguments' winning
 * @param env the environment the app runs with: the inherited one, with the configuration's variables over it
 */
public record SpringBootLaunch(
        List<String> profiles,
        List<String> include,
        @Nullable Integer port,
        Map<String, String> properties,
        Map<String, String> env) {

    /** No configuration: nothing named. */
    public static final SpringBootLaunch NONE = new SpringBootLaunch(List.of(), List.of(), null, Map.of(), Map.of());

    /** {@link #of(RunConfiguration, Map)} with nothing inherited. */
    public static SpringBootLaunch of(@Nullable RunConfiguration cfg) {
        return of(cfg, Map.of());
    }

    /**
     * What {@code cfg} names, run with the environment {@code inherited} (where it runs); no configuration is one that
     * names nothing (Run Spring Boot App makes one such), run with {@code inherited}. {@link #NONE} for one that is
     * not a Spring Boot one.
     */
    public static SpringBootLaunch of(@Nullable RunConfiguration cfg, Map<String, String> inherited) {
        if (cfg != null && !cfg.isSpringBoot()) {
            return NONE;
        }
        Map<String, String> properties = new HashMap<>();
        for (String option : parse(cfg == null ? "" : cfg.vmArgs())) {
            put(properties, option, "-D");
        }
        Map<String, String> args = new HashMap<>();
        for (String arg : parse(cfg == null ? "" : cfg.args())) {
            put(args, arg, "--");
        }
        properties.putAll(args); // over the -D ones
        Map<String, String> env = new HashMap<>(inherited);
        try {
            env.putAll(EnvVars.parse(cfg == null ? "" : cfg.env()));
        } catch (RuntimeException e) {
            // an unclosed quote: the launch itself says so
        }
        SpringBootLaunch named =
                new SpringBootLaunch(List.of(), List.of(), null, Map.copyOf(properties), Map.copyOf(env));
        String userActive = args.get("spring.profiles.active"); // after the field's argument, so it wins
        String field = cfg == null || SpringBootRun.profileNames(cfg.target()).isEmpty() ? null : cfg.target();
        String active =
                userActive != null ? userActive : field != null ? field : named.lookup("spring.profiles.active");
        return new SpringBootLaunch(
                SpringBootRun.profileNames(SpringBoot.resolve(active, named::lookup, 0)),
                SpringBootRun.profileNames(
                        SpringBoot.resolve(named.lookup("spring.profiles.include"), named::lookup, 0)),
                port(SpringBoot.resolve(named.lookup("server.port"), named::lookup, 0)),
                named.properties,
                named.env);
    }

    /**
     * The value of the property {@code name}: an argument's, else a {@code -D} option's, else the environment's, by
     * its own name or Spring Boot's environment form of it ({@code server.port} → {@code SERVER_PORT}); else null.
     */
    public @Nullable String lookup(String name) {
        String v = properties.get(name);
        if (v == null) {
            v = env.get(name);
        }
        if (v == null) {
            v = env.get(name.replace('.', '_')
                    .replace('-', '_')
                    .replace("[", "_")
                    .replace("]", "")
                    .toUpperCase(Locale.ROOT));
        }
        return v;
    }

    /** Adds {@code token}'s {@code name=value} when it starts with {@code prefix}. */
    private static void put(Map<String, String> into, String token, String prefix) {
        int eq = token.indexOf('=');
        if (token.startsWith(prefix) && eq > prefix.length()) {
            into.put(token.substring(prefix.length(), eq), token.substring(eq + 1));
        }
    }

    private static List<String> parse(String text) {
        try {
            return ProgramArgs.tokenize(text == null ? "" : text);
        } catch (RuntimeException e) {
            return List.of(); // an unclosed quote: the launch itself says so
        }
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
