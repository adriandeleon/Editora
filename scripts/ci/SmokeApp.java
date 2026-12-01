package ci;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lib.Json;
import lib.Repo;
import nativeimage.AppProbe;

/**
 * Starts a packaged app image the way a user would and walks it through one ordinary session: it opens a project
 * with a file, types into the editor, finds a word, saves, opens a terminal, runs a command in it, closes it, and
 * quits. It fails on a non-zero exit, on a step that does not finish in time, and on any {@code SEVERE} record,
 * uncaught exception or stack trace in the app's output or session log.
 *
 * <p>The unit and FX suites run on the test classpath; this runs what ships: the jlinked runtime, the native
 * launcher and its {@code .cfg}, the AOT cache. A module missing from jlink, a class missing from the image (the
 * enum-switch classes an incremental build loses fail on the first keypress) or a broken pty native shows here.
 *
 * <p>It drives the app through what the app already has: the loopback MCP server (enabled in a fresh config, the
 * one {@link AppProbe} gives the native-image probe) runs commands and reads the buffer back, and {@code xdotool}
 * sends the real key presses that MCP cannot (typing into the editor, the Find bar and the terminal, and answering
 * the Quit question). Linux only, on an X display:
 *
 * <pre>
 *   xvfb-run -a java scripts/ci/SmokeApp.java target/dist/Editora [--work DIR]
 * </pre>
 *
 * Everything the app writes goes to a throwaway directory ({@code --work}, else a new temp directory): its config
 * ({@code --config-dir}), {@code HOME} and {@code user.home}. The app's output is {@code <work>/app.log}, its
 * session log {@code <work>/config/editora-session.log}.
 */
public final class SmokeApp {

    /** The whole session, start to exit. A step that hangs fails the run instead of holding the job. */
    static final Duration DEADLINE = Duration.ofSeconds(240);

    /** The file the session edits, and what it holds before. */
    static final String FILE = "notes.txt";

    static final String INITIAL = "hello from the packaged-app smoke test\n";

    /** Typed at the start of the file: letters, digits, punctuation, a space, Return and a BackSpace. */
    static final String TYPED = "Typed 42, ok;";

    static final String EXPECTED = TYPED + "\n" + INITIAL;

    /** The word the Find bar looks for: in the file once. */
    static final String NEEDLE = "packaged";

    static final String TERMINAL_MARK = "smoke-terminal-ok";

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private SmokeApp() {}

    /** A step that did not do what it should. */
    static final class Failed extends RuntimeException {
        Failed(String message) {
            super(message);
        }
    }

    // ---------------------------------------------------------------------------------------------- pure parts

    /** {@code Settings.SCHEMA_VERSION}, so the fresh config is not migrated (a migration may change it). */
    static int schemaVersion(String settingsSource) {
        Matcher m = Pattern.compile("SCHEMA_VERSION = (\\d+)").matcher(settingsSource);
        if (!m.find()) {
            throw new IllegalStateException("Settings.SCHEMA_VERSION not found");
        }
        return Integer.parseInt(m.group(1));
    }

    /** The launcher inside an app image directory, or {@code image} itself when it is the launcher. */
    static Path launcher(Path image) {
        if (Files.isRegularFile(image)) {
            return image;
        }
        Path bin = image.resolve("bin").resolve("Editora");
        if (Files.isRegularFile(bin)) {
            return bin;
        }
        throw new IllegalArgumentException(
                "no bin/Editora in " + image + " (pass the app image, e.g. target/dist/Editora)");
    }

    /**
     * The first line of a record: the session log's {@code 12:00:00.000  LEVEL  Logger: …} or the console's
     * {@code LEVEL: …}.
     */
    private static final Pattern RECORD =
            Pattern.compile("^(?:\\d\\d:\\d\\d:\\d\\d\\.\\d{3}\\s+([A-Z]+)\\s|([A-Z]+): )");

    /**
     * The lines of the app's output or session log that fail the run: a {@code SEVERE} record, an uncaught exception
     * ({@code Exception in thread …} on the console), and a stack trace in any other record, a {@code WARNING} or
     * a plain {@code printStackTrace} (named by its exception and first frame). A record already reported is not
     * reported again for its stack trace.
     */
    static List<String> problems(String log) {
        var found = new ArrayList<String>();
        boolean reported = false; // the current record is already in found
        String previous = "";
        for (String line : log.split("\\R")) {
            Matcher record = RECORD.matcher(line);
            boolean header = record.find();
            boolean uncaught = line.startsWith("Exception in thread ") || line.contains("Uncaught exception");
            if (header || uncaught) {
                String level = !header ? "" : record.group(1) != null ? record.group(1) : record.group(2);
                reported = uncaught || "SEVERE".equals(level);
                if (reported) {
                    found.add(line.strip());
                }
            } else if (!reported && (line.startsWith("\tat ") || line.startsWith("    at "))) {
                found.add("stack trace: " + previous.strip() + " " + line.strip());
                reported = true;
            }
            previous = line;
        }
        return found;
    }

    // ------------------------------------------------------------------------------------------------ the run

    /** One launch of the app and what the steps need of it. */
    private static final class Session {
        final Path work;
        final Path config;
        final Path project;
        final Path file;
        final Path appLog;
        final long deadline = System.nanoTime() + DEADLINE.toNanos();
        Process process;
        String url;
        String token;
        int requestId;
        String window;

        Session(Path work) {
            this.work = work;
            this.config = work.resolve("config");
            this.project = work.resolve("project");
            this.file = project.resolve(FILE);
            this.appLog = work.resolve("app.log");
        }

        void alive() {
            if (!process.isAlive()) {
                throw new Failed("the app exited " + process.exitValue() + " in the middle of the session");
            }
            if (System.nanoTime() > deadline) {
                throw new Failed("the session ran past " + DEADLINE.toSeconds() + " s");
            }
        }

        /** Polls {@code done} until it answers non-null; fails with {@code what} after {@code seconds}. */
        <T> T await(String what, int seconds, Supplier<T> done) {
            long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
            while (true) {
                alive();
                T value = done.get();
                if (value != null) {
                    return value;
                }
                if (System.nanoTime() > until) {
                    throw new Failed("timed out after " + seconds + " s waiting for " + what);
                }
                sleep(50);
            }
        }

        Object rpc(String method, Map<String, Object> params) {
            alive();
            var body = new LinkedHashMap<String, Object>();
            body.put("jsonrpc", "2.0");
            body.put("id", ++requestId);
            body.put("method", method);
            body.put("params", params);
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(20))
                    .header("Authorization", "Bearer " + token)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(Json.write(body), StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response;
            try {
                response = HTTP.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            } catch (IOException e) {
                throw new Failed("MCP " + method + ": " + e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new Failed("interrupted");
            }
            if (response.statusCode() / 100 != 2) {
                throw new Failed("MCP " + method + ": HTTP " + response.statusCode() + " " + response.body().strip());
            }
            Map<String, Object> result = Json.object(Json.parse(response.body()));
            if (result.containsKey("error")) {
                throw new Failed("MCP " + method + ": " + Json.write(result.get("error")));
            }
            return result.get("result");
        }

        /** Calls MCP tool {@code name} with {@code args} (name, value, …); returns its JSON answer. */
        Map<String, Object> tool(String name, Object... args) {
            var arguments = new LinkedHashMap<String, Object>();
            for (int i = 0; i < args.length; i += 2) {
                arguments.put((String) args[i], args[i + 1]);
            }
            Map<String, Object> result = Json.object(rpc("tools/call", Map.of("name", name, "arguments", arguments)));
            String text = (String) Json.object(Json.array(result.get("content")).getFirst()).get("text");
            if (Boolean.TRUE.equals(result.get("isError"))) {
                throw new Failed("MCP tool " + name + " failed: " + text);
            }
            Object parsed = Json.parse(text);
            return parsed instanceof Map<?, ?> ? Json.object(parsed) : Map.of("value", parsed);
        }

        void command(String id) {
            tool("execute_command", "id", id);
        }

        String bufferText() {
            return (String) tool("read_buffer", "path", file.toString()).get("text");
        }

        /** Runs {@code xdotool args}; returns its output. */
        String xdotool(String... args) {
            var command = new ArrayList<String>();
            command.add("xdotool");
            command.addAll(List.of(args));
            try {
                Process p = new ProcessBuilder(command).redirectErrorStream(true).start();
                p.getOutputStream().close();
                if (!p.waitFor(20, TimeUnit.SECONDS)) {
                    p.destroyForcibly();
                    throw new Failed("xdotool " + String.join(" ", args) + " did not finish");
                }
                String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
                if (p.exitValue() != 0 && !args[0].equals("search")) { // search exits 1 when nothing matches
                    throw new Failed("xdotool " + String.join(" ", args) + " exited " + p.exitValue() + ": " + out);
                }
                return out;
            } catch (IOException e) {
                throw new Failed("xdotool: " + e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new Failed("interrupted");
            }
        }

        /**
         * The app's visible windows titled by {@code titleRegex}. {@code --all}: without it xdotool matches a window
         * that meets any one condition, so {@code --pid} alone would return every window of the app.
         */
        List<String> windows(String titleRegex) {
            String out = xdotool(
                    "search", "--all", "--onlyvisible", "--pid", String.valueOf(process.pid()), "--name", titleRegex);
            return out.lines().map(String::strip).filter(s -> s.matches("\\d+")).toList();
        }

        void type(String text) {
            xdotool("type", "--delay", "40", text);
        }

        void key(String... keys) {
            var args = new ArrayList<>(List.of("key", "--delay", "60"));
            args.addAll(List.of(keys));
            xdotool(args.toArray(String[]::new));
        }

        void step(String name, Runnable body) {
            long start = System.nanoTime();
            body.run();
            long ms = (System.nanoTime() - start) / 1_000_000;
            System.out.printf("ok    %-44s %6d ms%n", name, ms);
            System.out.flush();
        }
    }

    static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Failed("interrupted");
        }
    }

    private static String read(Path path) {
        try {
            return Files.readString(path, StandardCharsets.UTF_8);
        } catch (NoSuchFileException e) {
            return null;
        } catch (IOException e) {
            throw new Failed("reading " + path + ": " + e);
        }
    }

    /** The app's descendants that are shells: what a terminal tab starts. */
    private static List<ProcessHandle> shells(Process app) {
        return app.descendants()
                .filter(p -> p.info().command().map(c -> Set.of("bash", "sh", "zsh", "dash", "fish")
                                .contains(Path.of(c).getFileName().toString()))
                        .orElse(false))
                .toList();
    }

    static void run(Path image, Path work) throws IOException {
        Path launcher = launcher(image);
        var s = new Session(work);
        Path home = work.resolve("home");
        Files.createDirectories(s.config);
        Files.createDirectories(s.project);
        Files.createDirectories(home);
        int schema = schemaVersion(
                Files.readString(Repo.root().resolve("src/main/java/com/editora/config/Settings.java")));
        Files.writeString(s.config.resolve("settings.json"), Json.pretty(AppProbe.settings(schema)) + "\n");
        Files.writeString(s.file, INITIAL, StandardCharsets.UTF_8);
        Path marker = work.resolve("terminal-marker.txt");

        var command = List.of(launcher.toString(), "--config-dir", s.config.toString(), "--new-instance",
                "--no-session", "--project", s.project.toString(), s.file.toString());
        var builder = new ProcessBuilder(command)
                .directory(work.toFile())
                .redirectErrorStream(true)
                .redirectOutput(s.appLog.toFile())
                .redirectInput(ProcessBuilder.Redirect.from(Path.of("/dev/null").toFile()));
        Map<String, String> env = builder.environment();
        env.put("HOME", home.toString());
        env.put("XDG_CONFIG_HOME", home.resolve(".config").toString());
        env.put("XDG_CACHE_HOME", home.resolve(".cache").toString());
        env.put("XDG_DATA_HOME", home.resolve(".local/share").toString());
        env.put("XDG_STATE_HOME", home.resolve(".local/state").toString());
        env.put("EDITORA_CONFIG_DIR", s.config.toString());
        // Java takes user.home from the password database, not $HOME: without this the app would still find
        // the real ~/.editora, ~/.m2 and ~/.ssh.
        env.put("JAVA_TOOL_OPTIONS", "-Duser.home=" + home);
        env.put("EDITORA_PERF", "1"); // prints the first-paint mark the run waits for
        env.put("SHELL", "/bin/bash");
        env.remove("JDK_JAVA_OPTIONS");

        System.out.println("app   " + String.join(" ", command));
        System.out.println("work  " + work);
        long started = System.nanoTime();
        s.process = builder.start();
        boolean passed = false;
        try {
            s.step("start: MCP endpoint published", () -> {
                Map<String, Object> endpoint = s.await("mcp-endpoint.json", 60, () -> {
                    String text = read(s.config.resolve("mcp-endpoint.json"));
                    try {
                        return text == null ? null : Json.object(Json.parse(text));
                    } catch (Json.ParseException partial) {
                        return null;
                    }
                });
                s.url = (String) endpoint.get("url");
                s.token = (String) endpoint.get("token");
                s.rpc("initialize", Map.of(
                        "protocolVersion", "2024-11-05",
                        "capabilities", Map.of(),
                        "clientInfo", Map.of("name", "editora-smoke", "version", "1")));
            });
            s.step("start: the file is painted", () -> {
                s.await("the first-paint mark", 60, () -> {
                    String out = read(s.appLog);
                    return out != null && out.contains("[perf] first-paint") ? true : null;
                });
                s.window = s.await("the editor window", 20, () -> {
                    List<String> found = s.windows(" Editora$");
                    return found.isEmpty() ? null : found.getLast();
                });
                if (!INITIAL.equals(s.bufferText())) {
                    throw new Failed("the open buffer does not hold the file's text");
                }
            });
            s.step("type into the editor (real key presses)", () -> {
                s.xdotool("windowfocus", "--sync", s.window);
                s.type(TYPED + "x");
                s.key("BackSpace", "Return");
                s.await("the typed text in the buffer", 15, () -> EXPECTED.equals(s.bufferText()) ? true : null);
            });
            s.step("find a word (Find bar, real key presses)", () -> {
                s.command("find.show");
                sleep(300);
                s.type(NEEDLE);
                s.key("Return");
                s.await("Find to select \"" + NEEDLE + "\"", 15,
                        () -> NEEDLE.equals(s.tool("get_selection").get("selectedText")) ? true : null);
                s.key("Escape");
            });
            s.step("save and check the bytes on disk", () -> {
                s.command("file.save");
                s.await("the saved file", 15, () -> EXPECTED.equals(read(s.file)) ? true : null);
                s.await("the tab to be clean", 10, () -> Json.array(s.tool("list_open_files").get("value")).stream()
                                .map(Json::object)
                                .anyMatch(f -> s.file.toString().equals(f.get("path"))
                                        && Boolean.FALSE.equals(f.get("dirty")))
                        ? true
                        : null);
            });
            s.step("search the project (find_in_files)", () -> {
                Object hits = s.tool("find_in_files", "query", "Typed 42").get("value");
                boolean found = hits instanceof List<?> list && list.stream()
                        .anyMatch(h -> s.file.toString().equals(Json.object(h).get("file")));
                if (!found) {
                    throw new Failed("find_in_files did not find the saved text: " + Json.write(hits));
                }
            });
            s.step("terminal: open, run a command, close", () -> {
                s.command("terminal.new");
                s.await("a shell under the app", 30, () -> shells(s.process).isEmpty() ? null : true);
                s.type("echo " + TERMINAL_MARK + " > " + marker);
                s.key("Return");
                s.await("the command's output file", 20, () -> {
                    String text = read(marker);
                    return text != null && text.strip().equals(TERMINAL_MARK) ? true : null;
                });
                s.command("terminal.close");
                s.await("the shell to end", 20, () -> shells(s.process).isEmpty() ? true : null);
            });
            s.step("quit (Quit question answered by keys)", () -> {
                // app.quit asks "Quit Editora?" and its MCP call answers only once that is settled, so it is sent
                // without waiting. Cancel is the default button; Tab moves to Quit and Space presses it.
                var body = Json.write(Map.of("jsonrpc", "2.0", "id", ++s.requestId, "method", "tools/call",
                        "params", Map.of("name", "execute_command", "arguments", Map.of("id", "app.quit"))));
                HTTP.sendAsync(HttpRequest.newBuilder(URI.create(s.url))
                                .timeout(Duration.ofSeconds(30))
                                .header("Authorization", "Bearer " + s.token)
                                .header("Content-Type", "application/json")
                                .POST(HttpRequest.BodyPublishers.ofString(body))
                                .build(),
                        HttpResponse.BodyHandlers.discarding());
                String dialog = s.await("the Quit question", 20, () -> {
                    List<String> found = s.windows("^Quit Editora$");
                    return found.isEmpty() ? null : found.getLast();
                });
                // A shown window takes the focus by itself. Setting it while JavaFX is still showing the window
                // leaves no control focused, and the keys go nowhere: let it settle, and set it only if it is
                // somewhere else.
                sleep(1000);
                if (!s.xdotool("getwindowfocus").strip().equals(dialog)) {
                    s.xdotool("windowfocus", "--sync", dialog);
                    sleep(500);
                }
                s.key("Tab", "space");
                try {
                    if (!s.process.waitFor(30, TimeUnit.SECONDS)) {
                        throw new Failed("the app did not exit within 30 s of Quit");
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new Failed("interrupted");
                }
                if (s.process.exitValue() != 0) {
                    throw new Failed("the app exited " + s.process.exitValue());
                }
            });
            passed = true;
        } catch (RuntimeException e) {
            System.out.println("FAIL  " + (e instanceof Failed ? e.getMessage() : e.toString()));
            screenshot(work);
            diagnose(s);
        } finally {
            if (s.process.isAlive()) {
                s.process.descendants().forEach(ProcessHandle::destroyForcibly);
                s.process.destroyForcibly();
            }
        }
        var problems = new ArrayList<String>();
        for (Path log : List.of(s.appLog, s.config.resolve("editora-session.log"))) {
            String text = read(log);
            if (text != null) {
                problems(text).forEach(p -> problems.add(log.getFileName() + ": " + p));
            }
        }
        long total = (System.nanoTime() - started) / 1_000_000;
        System.out.printf("%ntotal %d ms (start to exit)%n", total);
        if (!problems.isEmpty()) {
            System.out.println("FAIL  the app logged errors:");
            problems.forEach(p -> System.out.println("  " + p));
        }
        if (!passed || !problems.isEmpty()) {
            System.out.println("\n===== " + s.appLog + " (last 80 lines) =====");
            String out = read(s.appLog);
            if (out != null) {
                List<String> lines = out.lines().toList();
                lines.subList(Math.max(0, lines.size() - 80), lines.size()).forEach(System.out::println);
            }
            System.exit(1);
        }
        System.out.println("PASS");
    }

    /**
     * A picture of the display for the failure artifact, taken with AWT's {@link java.awt.Robot}: it needs nothing
     * but the X display the run already has (ImageMagick's {@code import}, used before, left no picture on CI).
     * Read from X itself: run from a Wayland desktop, the Robot would otherwise ask the desktop portal, which waits
     * on a permission prompt nobody sees. On a thread of its own, bounded, so a stuck capture cannot hold the job.
     */
    private static void screenshot(Path work) {
        Path png = work.resolve("failure.png");
        System.setProperty("awt.robot.screenshotMethod", "x11");
        Thread capture = Thread.ofPlatform().daemon().start(() -> {
            try {
                var robot = new java.awt.Robot();
                var screen = java.awt.Toolkit.getDefaultToolkit().getScreenSize();
                var image = robot.createScreenCapture(new java.awt.Rectangle(screen));
                javax.imageio.ImageIO.write(image, "png", png.toFile());
                System.out.println("saved " + png);
            } catch (Exception | LinkageError e) {
                System.out.println("no screenshot: " + e);
            }
        });
        try {
            if (!capture.join(Duration.ofSeconds(20))) {
                System.out.println("no screenshot: the capture did not finish in 20 s");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * After a failure: where the keyboard was and what the app had open, so a failed step that typed says where its
     * keys went. Each part is best effort; the app may be gone.
     */
    private static void diagnose(Session s) {
        System.out.println("\n===== state at the failure =====");
        report("focused window", () -> {
            String id = s.xdotool("getwindowfocus").strip();
            return id + " \"" + s.xdotool("getwindowname", id).strip() + "\" (editor window " + s.window + ")";
        });
        report("tabs", () -> Json.write(s.tool("list_tabs").get("value")));
        report("open files", () -> Json.write(s.tool("list_open_files").get("value")));
        report(FILE, () -> {
            Map<String, Object> b = s.tool("read_buffer", "path", s.file.toString());
            return "dirty=" + b.get("dirty") + " text=" + Json.write(b.get("text"));
        });
        report("selection", () -> Json.write(s.tool("get_selection")));
        report("shells", () -> shells(s.process).stream()
                .map(p -> p.pid() + " " + read(Path.of("/proc/" + p.pid() + "/stat")).strip() + " wchan="
                        + read(Path.of("/proc/" + p.pid() + "/wchan")))
                .toList()
                .toString());
    }

    private static void report(String what, Supplier<String> value) {
        String text;
        try {
            text = value.get();
        } catch (RuntimeException e) {
            text = "(" + e.getMessage() + ")";
        }
        System.out.println(what + ": " + text);
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 1 && !(args.length == 3 && args[1].equals("--work"))) {
            System.err.println("usage: xvfb-run -a java scripts/ci/SmokeApp.java <app image> [--work DIR]");
            System.exit(2);
        }
        if (System.getenv("DISPLAY") == null || System.getenv("DISPLAY").isBlank()) {
            System.err.println("SmokeApp needs an X display: run it under xvfb-run -a");
            System.exit(2);
        }
        Path work = args.length == 3
                ? Files.createDirectories(Path.of(args[2]).toAbsolutePath())
                : Files.createTempDirectory("editora-smoke");
        try (var entries = Files.list(work)) {
            if (entries.findAny().isPresent()) {
                System.err.println("--work must be a new or empty directory: " + work);
                System.exit(2);
            }
        }
        run(Path.of(args[0]).toAbsolutePath(), work.toRealPath());
    }
}
