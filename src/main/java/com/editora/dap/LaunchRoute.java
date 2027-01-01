package com.editora.dap;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.editora.config.RunConfiguration;
import org.jspecify.annotations.Nullable;

/**
 * Which debugger runs a launch.json configuration, and what it is sent: the configuration as VS Code would send it,
 * with the {@code type} it is known by in VS Code mapped to Editora's adapter for it, and the fields only VS Code itself
 * reads (its tasks, presentation, console) left out. Microsoft's C/C++ {@code cppdbg} is told in GDB's or CodeLLDB's
 * own fields. Pure.
 */
public final class LaunchRoute {

    private LaunchRoute() {}

    /** The debugger a configuration goes to. */
    public enum Kind {
        /** CodeLLDB ({@code lldb}; {@code cppdbg} with {@code MIMode: lldb}). */
        CODELLDB,
        /** GDB's DAP mode ({@code gdb}; {@code cppdbg}). */
        GDB,
        /** Delve ({@code go}). */
        DELVE,
        /** A program under Delve's headless server ({@code go} with {@code mode: remote}): the client connects to it. */
        DELVE_REMOTE,
        /** debugpy ({@code debugpy}, {@code python}). */
        DEBUGPY,
        /** vscode-js-debug ({@code node}, {@code pwa-node}). */
        JS_DEBUG,
        /** vscode-js-debug driving a browser ({@code chrome}, {@code pwa-chrome}, {@code msedge}, {@code pwa-msedge}). */
        BROWSER,
        /** netcoredbg ({@code coreclr}). */
        NETCOREDBG,
        /** rdbg ({@code rdbg}): a launch runs the script under it; an attach connects to its {@code debugPort}. */
        RDBG,
        /** vscode-php-debug ({@code php}). */
        PHP_DEBUG,
        BASH_DEBUG,
        /** local-lua-debugger ({@code lua-local}). */
        LUA_DEBUG,
        /** ElixirLS ({@code mix_task}): a Mix task under its debugger. */
        ELIXIR_LS,
        /** vscode-firefox-debug ({@code firefox}): a launch opens a page in Firefox; an attach joins a Firefox. */
        FIREFOX,
        /** PowerShell Editor Services ({@code PowerShell}): a script, run so its output reaches the Debug console. */
        POWERSHELL,
        /** java-debug, through a run configuration ({@code java}). */
        JAVA,
        /** An adapter of the user's ({@link CustomAdapters}). */
        CUSTOM,
        /** None: {@link Route#reason} says why. */
        UNSUPPORTED
    }

    /**
     * Where a configuration goes and what it is sent: {@code profile} (null for Java and unsupported), the request
     * ({@code launch} or {@code attach}) with its arguments, and for an unsupported one why.
     */
    public record Route(
            Kind kind, @Nullable DebugLanguage profile, Map<String, Object> request, boolean attach, String reason) {}

    /** Fields VS Code reads itself and adapters need not see. */
    static final Set<String> VS_CODE_ONLY = Set.of(
            "name",
            "preLaunchTask",
            "postDebugTask",
            "presentation",
            "internalConsoleOptions",
            "console",
            "serverReadyAction",
            "debugServer",
            "osx",
            "linux",
            "windows");

    /** The route of {@code body} (a substituted configuration), with {@code custom} adapters known by their type. */
    public static Route of(Map<String, Object> body, Map<String, DebugLanguage> custom) {
        String type = text(body.get("type"));
        boolean attach = "attach".equals(text(body.get("request")));
        Map<String, Object> request = without(body);
        switch (type) {
            case "lldb", "codelldb" -> {
                boolean rust = body.containsKey("cargo") || containsString(body.get("sourceLanguages"), "rust");
                request.put("type", "lldb");
                if (request.get("processCreateCommands") instanceof List<?> commands) {
                    request.put("processCreateCommands", RemoteNativeAttach.waitingForStop(commands));
                }
                return new Route(Kind.CODELLDB, rust ? DebugLanguages.RUST : DebugLanguages.CPP, request, attach, "");
            }
            case "gdb" -> {
                return new Route(Kind.GDB, DebugLanguages.GDB, gdbRequest(body, attach), attach, "");
            }
            case "cppdbg" -> {
                String server = text(body.get("miDebuggerServerAddress"));
                if (!server.isBlank()) { // a program under gdbserver elsewhere: VS Code's remote cppdbg
                    String program = text(body.get("program"));
                    Map<String, String> map =
                            RemoteNativeAttach.sourceFileMap(body.get(RemoteNativeAttach.SOURCE_FILE_MAP));
                    return "lldb".equals(text(body.get("MIMode")))
                            ? new Route(
                                    Kind.CODELLDB,
                                    DebugLanguages.CPP,
                                    RemoteNativeAttach.codelldb(program, server, false, map),
                                    true,
                                    "")
                            : new Route(
                                    Kind.GDB,
                                    DebugLanguages.GDB,
                                    RemoteNativeAttach.gdb(program, server, map),
                                    true,
                                    "");
                }
                if ("lldb".equals(text(body.get("MIMode")))) {
                    return new Route(Kind.CODELLDB, DebugLanguages.CPP, codelldbFromCppdbg(body, attach), attach, "");
                }
                return new Route(Kind.GDB, DebugLanguages.GDB, gdbRequest(body, attach), attach, "");
            }
            case "go" -> {
                request.put("type", "go");
                if (GoLaunch.isRemote(body)) {
                    if (GoLaunch.remotePort(body) < 0) {
                        return unsupported(body, "a remote Delve attach without a port");
                    }
                    request.put("request", "attach");
                    return new Route(Kind.DELVE_REMOTE, DebugLanguages.GO, request, true, "");
                }
                return new Route(Kind.DELVE, DebugLanguages.GO, request, attach, "");
            }
            case "debugpy", "python" -> {
                request.put("type", "python");
                request.putIfAbsent("showReturnValue", true); // VS Code's Python extension's default
                return new Route(Kind.DEBUGPY, DebugLanguages.PYTHON, request, attach, "");
            }
            case "node", "pwa-node" -> {
                request.put("type", "pwa-node");
                return new Route(Kind.JS_DEBUG, DebugLanguages.JAVASCRIPT, request, attach, "");
            }
            case "chrome", "pwa-chrome", "msedge", "pwa-msedge" -> {
                if (!attach
                        && text(body.get("url")).isBlank()
                        && text(body.get("file")).isBlank()) {
                    return unsupported(body, "a browser launch without a url or file");
                }
                request.put("type", BrowserLaunch.adapterType(type));
                return new Route(Kind.BROWSER, DebugLanguages.JAVASCRIPT, request, attach, "");
            }
            case "coreclr" -> {
                request.put("type", "coreclr");
                return new Route(Kind.NETCOREDBG, DebugLanguages.CSHARP, request, attach, "");
            }
            case "rdbg" -> {
                if (attach && rdbgPort(body) < 0) {
                    return unsupported(body, "an rdbg attach without a TCP debugPort");
                }
                if (!attach && text(body.get("script")).isBlank()) {
                    return unsupported(body, "an rdbg launch without a script");
                }
                request.put("localfs", true);
                return new Route(Kind.RDBG, DebugLanguages.RUBY, request, attach, "");
            }
            case "php" -> {
                if (attach) {
                    return unsupported(body, "a PHP attach (Xdebug connects to a launch: \"Listen for Xdebug\")");
                }
                return new Route(Kind.PHP_DEBUG, DebugLanguages.PHP, request, false, "");
            }
            case "bashdb" -> {
                if (attach) {
                    return unsupported(body, "a bashdb attach (vscode-bash-debug only launches)");
                }
                return new Route(Kind.BASH_DEBUG, DebugLanguages.BASH, request, false, "");
            }
            case FirefoxLaunch.TYPE -> {
                return new Route(Kind.FIREFOX, DebugLanguages.FIREFOX, request, attach, "");
            }
            case ElixirLaunch.TYPE -> {
                if (attach) {
                    return unsupported(body, "a mix_task attach (ElixirLS only launches)");
                }
                return new Route(Kind.ELIXIR_LS, DebugLanguages.ELIXIR, request, false, "");
            }
            case PowerShellLaunch.TYPE -> {
                if (attach) {
                    return unsupported(body, "a PowerShell attach (use a launch of the script)");
                }
                return new Route(
                        Kind.POWERSHELL,
                        DebugLanguages.POWERSHELL,
                        PowerShellLaunch.fromLaunchJson(request),
                        false,
                        "");
            }
            case "lua-local" -> {
                if (attach) {
                    return unsupported(body, "a lua-local attach (local-lua-debugger only launches)");
                }
                return new Route(Kind.LUA_DEBUG, DebugLanguages.LUA, request, false, "");
            }
            case "dotnet" -> {
                return unsupported(body, "C# Dev Kit's \"dotnet\" (use \"coreclr\" with the built program)");
            }
            case "java" -> {
                if (attach) {
                    return unsupported(body, "a Java attach from launch.json (use Debug: Attach)");
                }
                return new Route(Kind.JAVA, DebugLanguages.JAVA, request, false, "");
            }
            default -> {
                DebugLanguage own = custom.get(type);
                if (own != null) {
                    return new Route(Kind.CUSTOM, own, request, attach, "");
                }
                return unsupported(body, type.isEmpty() ? "a configuration without a type" : "type \"" + type + "\"");
            }
        }
    }

    private static Route unsupported(Map<String, Object> body, String what) {
        return new Route(Kind.UNSUPPORTED, null, without(body), false, what);
    }

    /**
     * What follows rdbg's command for an {@code rdbg} launch: {@code --}, its {@code command} ({@code ruby} unless it
     * names another, as {@code bundle exec ruby} or {@code rake}; {@code bundle exec} first with {@code useBundler}),
     * the {@code script} and its {@code args}.
     */
    public static List<String> rdbgTail(Map<String, Object> body) {
        List<String> out = new ArrayList<>(List.of("--"));
        String command = text(body.get("command")).strip();
        List<String> words = command.isEmpty() ? List.of("ruby") : List.of(command.split("\\s+"));
        if (Boolean.TRUE.equals(body.get("useBundler")) && !"bundle".equals(words.getFirst())) {
            out.addAll(List.of("bundle", "exec"));
        }
        out.addAll(words);
        out.add(text(body.get("script")));
        if (body.get("args") instanceof List<?> args) {
            args.forEach(a -> out.add(String.valueOf(a)));
        } else if (body.get("args") instanceof String args && !args.isBlank()) {
            out.addAll(List.of(args.strip().split("\\s+")));
        }
        return out;
    }

    /**
     * The port of an rdbg attach's {@code debugPort} ({@code 12345} or {@code localhost:12345}), on this machine; -1
     * for a socket path, another host, or none.
     */
    public static int rdbgPort(Map<String, Object> body) {
        Object raw = body.get("debugPort");
        String s = raw instanceof Number n
                ? String.valueOf(n.intValue())
                : text(raw).strip();
        int colon = s.lastIndexOf(':');
        String host = colon < 0 ? "" : s.substring(0, colon);
        if (!host.isEmpty()
                && !List.of("localhost", "127.0.0.1", "::1", "[::1]").contains(host)) {
            return -1;
        }
        try {
            int port = Integer.parseInt(colon < 0 ? s : s.substring(colon + 1));
            return port > 0 && port < 65536 ? port : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** {@code body} without what only VS Code reads. */
    static Map<String, Object> without(Map<String, Object> body) {
        Map<String, Object> out = new LinkedHashMap<>(body);
        VS_CODE_ONLY.forEach(out::remove);
        return out;
    }

    /**
     * GDB's DAP request: {@code program}, {@code args}, {@code cwd}, {@code env} (an object; {@code cppdbg}'s
     * {@code environment} list too), and {@code stopAtBeginningOfMainSubprogram} for a stop on entry; an attach by
     * {@code pid} ({@code processId}), or to a debug server by {@code target} ({@code host:port}). A
     * {@code sourceFileMap} is kept ({@link RemoteNativeAttach#SOURCE_FILE_MAP}).
     */
    static Map<String, Object> gdbRequest(Map<String, Object> body, boolean attach) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("type", "gdb");
        out.put("request", attach ? "attach" : "launch");
        Map<String, String> map = RemoteNativeAttach.sourceFileMap(body.get(RemoteNativeAttach.SOURCE_FILE_MAP));
        if (!map.isEmpty()) {
            out.put(RemoteNativeAttach.SOURCE_FILE_MAP, map); // GDB's substitute-path, on its command line
        }
        if (attach) {
            if (body.get("target") instanceof String target && !target.isBlank()) {
                out.put("target", target); // a debug server's host:port (gdbserver), as GDB's own DAP takes it
            } else {
                Object pid = body.containsKey("pid") ? body.get("pid") : body.get("processId");
                out.put("pid", number(pid));
            }
            if (body.get("program") instanceof String program) {
                out.put("program", program);
            }
            return out;
        }
        out.put("program", text(body.get("program")));
        if (body.get("args") instanceof List<?> args) {
            out.put("args", args);
        }
        if (body.get("cwd") instanceof String cwd) {
            out.put("cwd", cwd);
        }
        Map<String, String> env = environment(body);
        if (!env.isEmpty()) {
            out.put("env", env);
        }
        if (Boolean.TRUE.equals(body.get("stopAtEntry"))
                || Boolean.TRUE.equals(body.get("stopOnEntry"))
                || Boolean.TRUE.equals(body.get("stopAtBeginningOfMainSubprogram"))) {
            out.put("stopAtBeginningOfMainSubprogram", true);
        }
        return out;
    }

    /** CodeLLDB's request for a {@code cppdbg} configuration that asks for LLDB; its {@code sourceFileMap} a {@code sourceMap}. */
    static Map<String, Object> codelldbFromCppdbg(Map<String, Object> body, boolean attach) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("type", "lldb");
        out.put("request", attach ? "attach" : "launch");
        Map<String, String> map = RemoteNativeAttach.sourceFileMap(body.get(RemoteNativeAttach.SOURCE_FILE_MAP));
        if (!map.isEmpty()) {
            out.put("sourceMap", map);
        }
        if (attach) {
            out.put("pid", number(body.get("processId")));
            return out;
        }
        out.put("program", text(body.get("program")));
        if (body.get("args") instanceof List<?> args) {
            out.put("args", args);
        }
        if (body.get("cwd") instanceof String cwd) {
            out.put("cwd", cwd);
        }
        Map<String, String> env = environment(body);
        if (!env.isEmpty()) {
            out.put("env", env);
        }
        out.put("stopOnEntry", Boolean.TRUE.equals(body.get("stopAtEntry")));
        out.put("sourceLanguages", List.of("cpp"));
        return out;
    }

    /** The environment a configuration sets: an {@code env} object, or {@code cppdbg}'s list of {@code {name, value}}. */
    static Map<String, String> environment(Map<String, Object> body) {
        Map<String, String> out = new LinkedHashMap<>();
        if (body.get("env") instanceof Map<?, ?> env) {
            env.forEach((k, v) -> out.put(String.valueOf(k), v == null ? "" : String.valueOf(v)));
        }
        if (body.get("environment") instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof Map<?, ?> m && m.get("name") != null) {
                    out.put(
                            String.valueOf(m.get("name")),
                            m.get("value") == null ? "" : String.valueOf(m.get("value")));
                }
            }
        }
        return out;
    }

    private static Object number(@Nullable Object value) {
        if (value instanceof Number n) {
            return n.longValue();
        }
        if (value instanceof String s) {
            try {
                return Long.parseLong(s.strip());
            } catch (NumberFormatException e) {
                return s;
            }
        }
        return value == null ? 0L : value;
    }

    private static boolean containsString(@Nullable Object list, String wanted) {
        return list instanceof List<?> l && l.contains(wanted);
    }

    private static String text(@Nullable Object o) {
        return o instanceof String s ? s : "";
    }

    /**
     * The executable a CodeLLDB {@code cargo} build made: among {@code built}, the test binaries for a
     * {@code cargo test}, else the programs, narrowed by the {@code filter}'s {@code name} and {@code kind}; null
     * unless exactly one is left.
     */
    public static java.nio.file.@Nullable Path cargoExecutable(
            List<RustLaunch.Artifact> built, boolean test, @Nullable String name, @Nullable String kind) {
        List<RustLaunch.Artifact> fit = built.stream()
                .filter(a -> a.test() == test)
                .filter(a -> name == null || name.equals(a.target()))
                .filter(a -> kind == null || a.kinds().contains(kind))
                .toList();
        return fit.size() == 1 ? fit.getFirst().executable() : null;
    }

    /** A {@code java} configuration as a run configuration: its arguments quoted, its environment as pairs. */
    public static RunConfiguration javaRunConfiguration(String name, Map<String, Object> body, Path workspace) {
        return new RunConfiguration(
                "launch.json: " + name,
                "java",
                "",
                text(body.get("mainClass")),
                text(body.get("projectName")),
                words(body.get("args")),
                words(body.get("vmArgs")),
                body.get("cwd") instanceof String cwd && !cwd.isBlank() ? cwd : workspace.toString(),
                pairs(environment(body)),
                "",
                body.get("javaExec") instanceof String exec ? javaHomeOf(exec) : "",
                "",
                "",
                false,
                "");
    }

    /** A string as it is; a list of words quoted for {@link com.editora.process.ProgramArgs#parse}. */
    static String words(@Nullable Object value) {
        if (value instanceof String s) {
            return s;
        }
        if (value instanceof List<?> l) {
            List<String> out = new ArrayList<>();
            l.forEach(w -> out.add(LaunchJson.shellQuote(String.valueOf(w))));
            return String.join(" ", out);
        }
        return "";
    }

    private static String pairs(Map<String, String> env) {
        List<String> out = new ArrayList<>();
        env.forEach((k, v) -> out.add(k + "=" + LaunchJson.shellQuote(v)));
        return String.join(" ", out);
    }

    /** The JDK folder of {@code javaExec} ({@code /jdk/bin/java} → {@code /jdk}). */
    private static String javaHomeOf(String javaExec) {
        Path bin = Path.of(javaExec).getParent();
        Path home = bin == null ? null : bin.getParent();
        return home == null ? "" : home.toString();
    }
}
