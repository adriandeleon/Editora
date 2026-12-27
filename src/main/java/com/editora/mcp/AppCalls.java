package com.editora.mcp;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.jspecify.annotations.Nullable;

/**
 * The {@code apply_changes} tool's call on a bridge, shared by the Editora Agent and the MCP catalog so both say the
 * same (docs/ade-apply-changes.md): it makes what runs from the folder run the agent's edits. A Java program under the
 * debugger loads them; an app that is behind its source is restarted, and the call waits until it is up again or has
 * ended. Asking the user before a restart is the caller's part ({@link Permission}).
 */
public final class AppCalls {

    private AppCalls() {}

    public static final String DESCRIPTION =
            "Make what runs from this folder run your edits, and learn when it does. Call it after a set of edits,"
                    + " before you test the running app. A Java program under the debugger loads them. An app started"
                    + " from Editora whose source files changed since it started is restarted the same way, and the"
                    + " answer comes once it listens on its ports again, or with the end of its output when it did"
                    + " not come up. An app that reloads by itself is left alone. Use it instead of killing the"
                    + " process or starting a second copy. Save your edits first.";

    public static final String APP =
            "Optional: the app's name or process id, when several apps run. Without it, the one that is behind.";

    public static final String FORCE =
            "Restart although no source file changed since the app started, for a changed .env"
                    + " or dependency (default false).";

    /** How long a restarted app may take to come up when the model names no timeout, and the most it may name. */
    public static final int DEFAULT_TIMEOUT_SECONDS = 60;

    public static final int MAX_TIMEOUT_SECONDS = 600;

    public static final String TIMEOUT = "Optional: seconds to wait until the app is up again (default "
            + DEFAULT_TIMEOUT_SECONDS + ", at most " + MAX_TIMEOUT_SECONDS + ").";

    /** An app that listened on no port counts as started once it has run this long. */
    static final long NO_PORT_MILLIS = 2_000;

    /** An app that listens on other ports than before counts as up once it has for this long. */
    static final long OTHER_PORTS_MILLIS = 3_000;

    private static final long POLL_MILLIS = 300;

    /** Asks the user whether an app may be restarted; throws the caller's own exception when it may not. */
    @FunctionalInterface
    public interface Permission<E extends Exception> {
        void ask(McpBridge.RunningApp app) throws E;
    }

    /**
     * Applies the edits and says what came of it.
     *
     * @param app the app's name or process id, null or blank for the one that is behind
     * @param force restarts although no source changed
     * @param timeoutSeconds how long to wait, 0 or less for {@link #DEFAULT_TIMEOUT_SECONDS}
     */
    public static <E extends Exception> String apply(
            McpBridge b,
            @Nullable String app,
            boolean force,
            int timeoutSeconds,
            DebugCalls.Caller caller,
            Permission<E> permission)
            throws DebugCalls.Refused, E {
        int timeout = timeoutSeconds <= 0 ? DEFAULT_TIMEOUT_SECONDS : Math.min(timeoutSeconds, MAX_TIMEOUT_SECONDS);
        String named = app == null ? "" : app.strip();
        String debugged = named.isEmpty() ? b.applyToDebugged(timeout, caller::stopped) : null;
        if (caller.stopped()) {
            throw new DebugCalls.Refused("Stopped by the user.");
        }
        List<McpBridge.RunningApp> apps = b.runningApps();
        McpBridge.RunningApp target;
        try {
            target = named.isEmpty() ? behind(apps, force) : named(apps, named, force);
        } catch (DebugCalls.Refused e) {
            throw debugged == null ? e : new DebugCalls.Refused(debugged + "\n" + e.why());
        }
        if (target == null) {
            if (debugged == null) {
                return state(apps);
            }
            return apps.isEmpty() ? debugged : debugged + "\n" + state(apps);
        }
        permission.ask(target);
        String restarted = restart(b, target, timeout, caller);
        return debugged == null ? restarted : debugged + "\n" + restarted;
    }

    /** The one app to restart when none is named; null when there is none. Refuses when several are. Pure. */
    static McpBridge.@Nullable RunningApp behind(List<McpBridge.RunningApp> apps, boolean force)
            throws DebugCalls.Refused {
        List<McpBridge.RunningApp> found = apps.stream()
                .filter(a -> a.restartable() && (force || (a.changed() > 0 && !a.reloads())))
                .toList();
        if (found.size() > 1) {
            throw new DebugCalls.Refused(
                    "Several apps could be restarted; name one with app, by name or process id:\n" + state(found));
        }
        return found.isEmpty() ? null : found.getFirst();
    }

    /** The app {@code named}, when it is to be restarted; null when it needs nothing. Refuses with why not. Pure. */
    static McpBridge.@Nullable RunningApp named(List<McpBridge.RunningApp> apps, String named, boolean force)
            throws DebugCalls.Refused {
        List<McpBridge.RunningApp> found =
                apps.stream().filter(a -> Long.toString(a.pid()).equals(named)).toList();
        if (found.isEmpty()) {
            found = apps.stream().filter(a -> a.name().equalsIgnoreCase(named)).toList();
        }
        if (found.isEmpty()) {
            throw new DebugCalls.Refused("No app \"" + named + "\" runs from this folder. " + state(apps));
        }
        if (found.size() > 1) {
            throw new DebugCalls.Refused(
                    "Several apps are called \"" + named + "\"; name one by its process id:\n" + state(found));
        }
        McpBridge.RunningApp app = found.getFirst();
        boolean needed = force || (app.changed() > 0 && !app.reloads());
        if (needed && !app.restartable()) {
            throw new DebugCalls.Refused(line(app));
        }
        return needed ? app : null;
    }

    /** Restarts {@code app} and waits until it is up or has ended. */
    private static String restart(McpBridge b, McpBridge.RunningApp app, int timeout, DebugCalls.Caller caller)
            throws DebugCalls.Refused {
        long began = System.nanoTime();
        McpBridge.RestartedApp again;
        try {
            again = b.restartApp(app.pid());
        } catch (IllegalStateException e) {
            throw new DebugCalls.Refused(app.name() + " was not restarted: " + e.getMessage());
        }
        long started = System.nanoTime();
        long deadline = started + timeout * 1_000_000_000L;
        long up = 0; // since when it runs, or listens on other ports than before
        while (true) {
            McpBridge.AppRun run = again.look();
            long now = System.nanoTime();
            if (run.ended()) {
                Integer exit = run.exit();
                throw new DebugCalls.Refused(app.name() + " was restarted and ended"
                        + (exit == null ? "" : " with exit code " + exit) + ", so it does not run now." + output(run));
            }
            boolean listens = !run.ports().isEmpty();
            if (!run.starting() && (app.ports().isEmpty() || listens)) {
                String is = "Restarted " + app.name() + " (process " + run.pid() + ", before " + app.pid() + ")";
                String after = " after " + seconds(now - began) + ".";
                if (listens && run.ports().containsAll(app.ports())) {
                    return is + ". It listens on " + ports(run.ports()) + after + where(run);
                }
                up = up == 0 ? now : up;
                long millis = (now - up) / 1_000_000;
                if (listens && millis >= OTHER_PORTS_MILLIS) {
                    return is + ". It listens on " + ports(run.ports()) + after + " Before, it listened on "
                            + ports(app.ports()) + "." + where(run);
                }
                if (app.ports().isEmpty() && millis >= NO_PORT_MILLIS) {
                    return is + ". It still runs" + after + " It listened on no port, so this does not say that it is"
                            + " ready." + where(run);
                }
            } else {
                up = 0;
            }
            if (caller.stopped()) {
                throw new DebugCalls.Refused(
                        "Stopped by the user. " + app.name() + " was restarted already and goes on" + " starting.");
            }
            if (now > deadline) {
                throw new DebugCalls.Refused(app.name() + " was restarted, but after " + timeout + " s it "
                        + (run.starting()
                                ? "is still being built or started"
                                : "does not listen on " + ports(app.ports()) + " yet")
                        + ". It goes on; look again later." + output(run));
            }
            DebugCalls.pause(POLL_MILLIS);
        }
    }

    private static String where(McpBridge.AppRun run) {
        return run.where().isBlank() ? "" : " Its output goes to " + run.where() + ".";
    }

    private static String output(McpBridge.AppRun run) {
        String tail = run.tail().strip();
        return where(run) + (tail.isEmpty() ? "" : "\nThe end of its output:\n" + tail);
    }

    /** {@code apps}, a line each. Pure. */
    static String state(List<McpBridge.RunningApp> apps) {
        if (apps.isEmpty()) {
            return "No app runs from this folder, so there is nothing to apply the edits to.";
        }
        List<String> lines = new ArrayList<>();
        for (McpBridge.RunningApp a : apps) {
            lines.add(line(a));
        }
        return String.join("\n", lines);
    }

    /** What {@code app} is, and whether it runs the edits. Pure. */
    private static String line(McpBridge.RunningApp app) {
        String is = app.name() + " (process " + app.pid() + (app.ports().isEmpty() ? "" : ", " + ports(app.ports()))
                + ", " + app.from() + "): ";
        String changed = changed(app);
        if (app.reloads()) {
            return is + "it reloads changed files by itself.";
        }
        if (app.restartable()) {
            return is + (app.changed() == 0 ? "no source file changed since it started." : changed + ".");
        }
        String cannot = "Editora cannot restart it; restart it the way it was started.";
        return is + (app.changed() == 0 ? "no source change seen since it started. " : changed + ". ") + cannot;
    }

    /** "3 files changed since it started (Shop.java, Cart.java, …)". Pure. */
    public static String changed(McpBridge.RunningApp app) {
        String names = String.join(", ", app.latest());
        return (app.changed() == 1 ? "1 file" : app.changed() + " files") + " changed since it started"
                + (names.isEmpty()
                        ? ""
                        : " (" + names + (app.changed() > app.latest().size() ? ", …" : "") + ")");
    }

    private static String ports(List<Integer> ports) {
        return (ports.size() == 1 ? "port " : "ports ")
                + String.join(", ", ports.stream().map(String::valueOf).toList());
    }

    private static String seconds(long nanos) {
        return String.format(Locale.ROOT, "%.1f s", nanos / 1e9);
    }
}
