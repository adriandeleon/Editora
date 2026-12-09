package com.editora.run;

import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import com.editora.process.ExecTargets;
import com.editora.process.ProcessRunner;
import org.jspecify.annotations.Nullable;

/**
 * The environment a program started on a run host gets: what {@code env} prints there, read the way a run there
 * starts (so a remote host's own variables, not this machine's). Read once a minute at most per host.
 */
public final class HostEnvironment {

    /** How long reading it may take: a slow host means no variables, not a stuck request. */
    static final Duration TIMEOUT = Duration.ofSeconds(10);

    /** How long a host's environment is reused before it is read again. */
    static final Duration FRESH = Duration.ofMinutes(1);

    private static final Pattern VARIABLE = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*=.*");

    private record Read(Map<String, String> env, long at) {}

    private static final Map<String, Read> CACHE = new ConcurrentHashMap<>();

    private HostEnvironment() {}

    /**
     * The environment of the host {@code path} is on, read there with {@code env} (empty when it cannot be read).
     * Runs a command on that host: off the FX thread.
     */
    public static Map<String, String> read(Path path) {
        String host = ExecTargets.forPath(path).id();
        long now = System.nanoTime();
        Read cached = CACHE.get(host);
        if (cached != null && now - cached.at() < FRESH.toNanos()) {
            return cached.env();
        }
        ProcessRunner.Result r;
        try {
            r = ProcessRunner.runInUserLocale(path, TIMEOUT, List.of("env")); // the locale the app runs in
        } catch (RuntimeException e) {
            return Map.of(); // the host went away: no variables
        }
        Map<String, String> env = r.ok() ? parse(r.out()) : Map.of();
        if (r.ok()) {
            CACHE.put(host, new Read(env, now));
        }
        return env;
    }

    /**
     * {@code env}'s output as name → value. A line that does not start a variable continues the one before it (a
     * value with a newline in it). Pure.
     */
    static Map<String, String> parse(@Nullable String out) {
        Map<String, String> env = new LinkedHashMap<>();
        if (out == null) {
            return env;
        }
        String last = null;
        for (String line : out.split("\\R", -1)) {
            if (VARIABLE.matcher(line).matches()) {
                int eq = line.indexOf('=');
                last = line.substring(0, eq);
                env.put(last, line.substring(eq + 1));
            } else if (last != null && !line.isEmpty()) {
                env.put(last, env.get(last) + "\n" + line);
            }
        }
        return Map.copyOf(env);
    }

    /** Forgets every host's environment (for a test). */
    static void forget() {
        CACHE.clear();
    }
}
