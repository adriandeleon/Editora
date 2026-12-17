package com.editora.harness;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.stream.Stream;

import com.editora.agent.AcpClient;
import com.editora.agent.AcpJson;
import com.editora.agent.InProcessAcpTransport;
import com.editora.base.Os;
import com.editora.claudecli.ClaudeCli;
import com.editora.mcp.McpServer;
import com.editora.process.ProcessRunner;
import com.editora.ui.JdtlsBenchFolder;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * What Editora's refactoring and structure tools save an agent ({@code docs/mcp-refactor-tools.md}, R8): a fixed set of
 * tasks on {@code samples/refactor-bench}, each run by an agent with the tools and without them, measuring tokens in
 * and out, wall time, tool calls, and whether the project still builds and its tests pass ({@code mvn -o test}) and the
 * task's own check holds. Opt-in and paid, never in CI (an expected skip):
 *
 * <pre>
 * # Claude Code, signed in (the user's plan):
 * ./mvnw test -Dtest=RefactorBenchProbeFxTest#claudeCode -Dgroups=probe -Deditora.refactor.bench=true \
 *     [-Deditora.refactor.bench.model=sonnet] [-Deditora.refactor.bench.tasks=rename,import] \
 *     [-Deditora.refactor.bench.arms=own,before,all] [-Deditora.refactor.bench.runs=1] \
 *     [-Deditora.refactor.bench.eager=true]
 * # The Editora Agent, with a provider's key:
 * EDITORA_AGENT_API_KEY=sk-… ./mvnw test -Dtest=RefactorBenchProbeFxTest#editoraAgent -Dgroups=probe \
 *     -Deditora.refactor.bench=true [-Deditora.harness.provider=deepseek] [-Deditora.harness.model=…]
 * </pre>
 *
 * <p>The arms: <b>all</b> offers every Editora tool and the prompt that names them; <b>before</b> offers Editora's
 * tools as they were before R1–R7 (no rename, code actions, formatting, implementations or hierarchies over MCP; the
 * Editora Agent keeps the rename it already had) with the prompt of then; <b>own</b> (Claude Code only) offers no
 * Editora tool at all. Every run gets a fresh copy of the sample and, for the Editora arms, a jdtls that has finished
 * importing it before the clock starts, as in an IDE that is already open. Claude Code runs as {@code claude -p} in a
 * clean environment with no user settings ({@code --setting-sources ""}), so hooks, plugins and memory are not part of
 * what is measured; its safe mode is not used, because it drops {@code --mcp-config}'s servers.
 *
 * <p>Each run prints a {@code BENCH} line; the table goes to {@code target/refactor-bench/results.md} and every run to
 * {@code results.jsonl} beside it.
 */
@Tag("probe")
@Tag("fx")
@EnabledIfSystemProperty(named = "editora.refactor.bench", matches = "true")
class RefactorBenchProbeFxTest {

    static final Path SAMPLE = Path.of("samples/refactor-bench");
    static final Path RESULTS = Path.of("target/refactor-bench");

    /** What one Editora Agent run may spend. */
    static final double CAP_USD = 0.50;

    /** How long one run may take before it is stopped and counted as failed. */
    static final Duration RUN_LIMIT = Duration.ofMinutes(15);

    /** How long jdtls may take to import the sample before a run. */
    static final Duration JDTLS_READY = Duration.ofMinutes(4);

    private static final ObjectMapper JSON = new ObjectMapper();

    @TempDir
    Path tmp;

    // --- the tasks ---------------------------------------------------------------------------------------------

    /** Why a task's result is wrong, or null when it is right. */
    @FunctionalInterface
    interface Check {
        @Nullable
        String check(Path project, String answer) throws IOException;
    }

    /** One task: its id, what the agent is asked, what is done to the copy first, and how the result is judged. */
    record Task(String id, String prompt, Setup setup, Check check) {}

    @FunctionalInterface
    interface Setup {
        void apply(Path project) throws IOException;
    }

    static final String MONEY = "src/main/java/com/example/orders/money/Money.java";
    static final String PARCEL = "src/main/java/com/example/orders/ship/Parcel.java";
    static final String SHIPPING = "src/main/java/com/example/orders/ship/Shipping.java";
    static final String INVOICE = "src/main/java/com/example/orders/billing/Invoice.java";
    static final String MONEY_IMPORT = "import com.example.orders.money.Money;\n";

    static final List<Task> TASKS = List.of(
            new Task(
                    "rename",
                    "Rename the method cents() of com.example.orders.money.Money to amountInCents(), everywhere it"
                            + " is used, tests included. Change nothing else. When the project compiles, reply DONE.",
                    project -> {},
                    (project, answer) -> {
                        if (!read(project, MONEY).contains("public long amountInCents()")) {
                            return "Money has no amountInCents()";
                        }
                        if (!read(project, PARCEL).contains("public int cents()")
                                || !read(project, SHIPPING).contains("p.cents()")) {
                            return "Parcel.cents(), another class's method, was renamed too";
                        }
                        return null;
                    }),
            new Task(
                    "import",
                    "src/main/java/com/example/orders/billing/Invoice.java no longer compiles: an import is missing."
                            + " Fix it with the smallest change. When the project compiles, reply DONE.",
                    project -> {
                        String text = read(project, INVOICE);
                        if (!text.contains(MONEY_IMPORT)) {
                            throw new IOException("The sample's Invoice.java has changed: " + MONEY_IMPORT);
                        }
                        Files.writeString(project.resolve(INVOICE), text.replace(MONEY_IMPORT, ""));
                    },
                    (project, answer) -> {
                        String original = Files.readString(SAMPLE.resolve(INVOICE));
                        String now = read(project, INVOICE);
                        if (now.contains("com.example.orders.legacy.Money")) {
                            return "imported the legacy Money";
                        }
                        return now.replaceAll("\\s+", "").equals(original.replaceAll("\\s+", ""))
                                ? null
                                : "Invoice.java differs from the sample by more than the import";
                    }),
            new Task(
                    "callers",
                    "Which methods call com.example.orders.tax.TaxTable.rateFor(Region)? Answer with one"
                            + " Class.method per line (simple class names), nothing else. Do not change any file.",
                    project -> {},
                    names(
                            List.of("Order.tax", "Invoice.taxLine", "Quote.estimate", "TaxReport.summary"),
                            List.of("Shipping.parcels", "Shipping.cost", "Receipt.print"))),
            new Task(
                    "implementations",
                    "Which classes implement the interface com.example.orders.discount.Discount, directly or through"
                            + " a superclass? Answer with one simple class name per line, nothing else. Do not change"
                            + " any file.",
                    project -> {},
                    names(
                            List.of("PercentOff", "FixedOff", "NoDiscount", "TieredDiscount", "LoyaltyDiscount"),
                            List.of("BannerDiscount"))));

    /** A check that the answer names each of {@code expected} and none of {@code wrong} (the decoys). */
    static Check names(List<String> expected, List<String> wrong) {
        return (project, answer) -> {
            Set<String> words = new LinkedHashSet<>(Arrays.asList(answer.split("[^A-Za-z0-9_.]+")));
            List<String> missing =
                    expected.stream().filter(e -> !words.contains(e)).toList();
            List<String> extra = wrong.stream().filter(words::contains).toList();
            if (missing.isEmpty() && extra.isEmpty()) {
                return null;
            }
            return "missing " + missing + ", wrongly named " + extra;
        };
    }

    static String read(Path project, String file) throws IOException {
        return Files.readString(project.resolve(file));
    }

    // --- the arms ----------------------------------------------------------------------------------------------

    enum Arm {
        /** The agent's own tools only (Claude Code). */
        OWN("own"),
        /** Editora's tools as before R1–R7. */
        BEFORE("before"),
        /** Every Editora tool. */
        ALL("all");

        final String id;

        Arm(String id) {
            this.id = id;
        }
    }

    /** The MCP tools R1–R7 added: left out of the {@link Arm#BEFORE} arm. */
    static final List<String> NEW_MCP_TOOLS = List.of(
            "rename_symbol",
            "code_actions",
            "apply_code_action",
            "format_buffer",
            "lsp_implementations",
            "lsp_type_definition",
            "call_hierarchy",
            "type_hierarchy");

    /** The Editora Agent's panel titles of the refactoring and structure tools, its rename included. */
    static final List<String> AGENT_STRUCTURE_TITLES = List.of(
            "Implementations of ",
            "Call hierarchy of ",
            "Type hierarchy of ",
            "Code actions on ",
            "Apply ",
            "Format ",
            "Rename ");

    /** {@link ClaudeCli#EDITORA_TOOLS_PROMPT} as it was before R1–R7 named the new tools. */
    static String promptBefore() {
        String now = ClaudeCli.EDITORA_TOOLS_PROMPT;
        String navigate = "lsp_hover, workspace_symbols, lsp_implementations and call_hierarchy to navigate";
        String change = "- rename_symbol, code_actions and format_buffer to change code by its structure;\n";
        if (!now.contains(navigate) || !now.contains(change)) {
            throw new IllegalStateException("EDITORA_TOOLS_PROMPT changed: update promptBefore()\n" + now);
        }
        return now.replace(navigate, "lsp_hover and workspace_symbols to navigate")
                .replace(change, "");
    }

    static List<String> listProperty(String name, String fallback) {
        return Arrays.stream(System.getProperty(name, fallback).split(","))
                .map(String::strip)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    static List<Task> tasks() {
        List<String> ids = listProperty("editora.refactor.bench.tasks", "");
        return ids.isEmpty()
                ? TASKS
                : TASKS.stream().filter(t -> ids.contains(t.id())).toList();
    }

    static List<Arm> arms(String fallback) {
        return listProperty("editora.refactor.bench.arms", fallback).stream()
                .map(id -> Arm.valueOf(id.toUpperCase(Locale.ROOT)))
                .toList();
    }

    /**
     * Whether Claude Code is given every MCP tool up front ({@code -Deditora.refactor.bench.eager=true}) instead of
     * finding them with its ToolSearch, as it does by default; its rows are then the agent {@code claude-eager}.
     */
    static boolean eager() {
        return Boolean.getBoolean("editora.refactor.bench.eager");
    }

    static int runs() {
        return Integer.getInteger("editora.refactor.bench.runs", 1);
    }

    // --- one run's result --------------------------------------------------------------------------------------

    /**
     * One run. {@code inTokens} counts every input token the model read (cached or not), {@code cachedTokens} the part
     * served from the prompt cache; {@code structureCalls} the calls of the refactoring and structure tools, and
     * {@code editoraCalls} every call of an Editora tool.
     */
    record Row(
            String agent,
            String model,
            String task,
            Arm arm,
            int run,
            boolean built,
            @Nullable String wrong,
            long inTokens,
            long cachedTokens,
            long outTokens,
            double usd,
            double seconds,
            int toolCalls,
            int editoraCalls,
            int structureCalls,
            String answer,
            List<String> tools) {

        boolean ok() {
            return built && wrong == null;
        }

        String line() {
            return String.format(
                    Locale.ROOT,
                    "BENCH %-8s %-16s %-6s #%d %-4s in=%-8d cached=%-8d out=%-6d $%.4f %5.1fs tools=%-3d editora=%-3d"
                            + " structure=%-3d %s",
                    agent,
                    task,
                    arm.id,
                    run,
                    ok() ? "ok" : "FAIL",
                    inTokens,
                    cachedTokens,
                    outTokens,
                    usd,
                    seconds,
                    toolCalls,
                    editoraCalls,
                    structureCalls,
                    built ? (wrong == null ? "" : wrong) : "build or tests fail" + (wrong == null ? "" : "; " + wrong));
        }

        ObjectNode json() {
            ObjectNode n = JSON.createObjectNode()
                    .put("at", Instant.now().toString())
                    .put("agent", agent)
                    .put("model", model)
                    .put("task", task)
                    .put("arm", arm.id)
                    .put("run", run)
                    .put("built", built)
                    .put("inTokens", inTokens)
                    .put("cachedTokens", cachedTokens)
                    .put("outTokens", outTokens)
                    .put("usd", usd)
                    .put("seconds", seconds)
                    .put("toolCalls", toolCalls)
                    .put("editoraCalls", editoraCalls)
                    .put("structureCalls", structureCalls)
                    .put("answer", answer);
            n.put("wrong", wrong);
            tools.forEach(n.putArray("tools")::add);
            return n;
        }
    }

    /** What an agent run measured, before the project is built and checked. */
    record Measured(
            long inTokens,
            long cachedTokens,
            long outTokens,
            double usd,
            double seconds,
            int toolCalls,
            int editoraCalls,
            int structureCalls,
            String answer,
            List<String> tools) {}

    @FunctionalInterface
    interface Runner {
        Measured run(Task task, Arm arm, Path project, @Nullable JdtlsBenchFolder folder) throws Exception;
    }

    /** Runs every task in every arm {@link #runs()} times with {@code runner}, and writes the results. */
    private List<Row> bench(String agent, String model, List<Arm> arms, Runner runner) throws Exception {
        List<Row> rows = new ArrayList<>();
        for (int run = 1; run <= runs(); run++) {
            for (Task task : tasks()) {
                for (Arm arm : arms) {
                    Path project = copySample(tmp.resolve(agent + "-" + task.id() + "-" + arm.id + "-" + run));
                    task.setup().apply(project);
                    JdtlsBenchFolder folder = null;
                    try {
                        if (arm != Arm.OWN) {
                            folder = JdtlsBenchFolder.open(project, tmp.resolve("config-" + project.getFileName()));
                            folder.awaitReady(project.resolve(MONEY), "TaxTable", JDTLS_READY);
                        }
                        Measured m = runner.run(task, arm, project, folder);
                        boolean built = builds(project);
                        String wrong = task.check().check(project, m.answer());
                        Row row = new Row(
                                agent,
                                model,
                                task.id(),
                                arm,
                                run,
                                built,
                                wrong,
                                m.inTokens(),
                                m.cachedTokens(),
                                m.outTokens(),
                                m.usd(),
                                m.seconds(),
                                m.toolCalls(),
                                m.editoraCalls(),
                                m.structureCalls(),
                                m.answer(),
                                m.tools());
                        System.out.println(row.line());
                        System.out.println("      tools: " + String.join(", ", row.tools()));
                        rows.add(row);
                        record(row);
                    } finally {
                        if (folder != null) {
                            folder.close();
                        }
                    }
                }
            }
        }
        writeTable(agent, rows);
        return rows;
    }

    static Path copySample(Path to) throws IOException {
        try (Stream<Path> files = Files.walk(SAMPLE)) {
            for (Path from : files.toList()) {
                Path rel = SAMPLE.relativize(from);
                if (rel.toString().startsWith("target")) {
                    continue;
                }
                Path dest = to.resolve(rel.toString());
                if (Files.isDirectory(from)) {
                    Files.createDirectories(dest);
                } else {
                    Files.copy(from, dest);
                }
            }
        }
        return to.toRealPath();
    }

    /** Whether {@code mvn -o -q test} passes in {@code project}, at low priority (the machine is shared). */
    static boolean builds(Path project) throws Exception {
        List<String> argv = new ArrayList<>();
        if (!Os.isWindows()) {
            argv.addAll(List.of("nice", "-n", "10"));
        }
        argv.addAll(List.of(Os.isWindows() ? "mvn.cmd" : "mvn", "-o", "-q", "test"));
        ProcessBuilder pb = new ProcessBuilder(argv).directory(project.toFile()).redirectErrorStream(true);
        ProcessRunner.applyUserEnv(pb);
        String jdk = System.getProperty("editora.refactor.bench.jdk", "");
        pb.environment().put("JAVA_HOME", jdk.isBlank() ? System.getProperty("java.home") : jdk);
        pb.redirectOutput(project.resolve("target-bench.log").toFile());
        Process p = pb.start();
        if (!p.waitFor(5, TimeUnit.MINUTES)) {
            p.destroyForcibly();
            return false;
        }
        return p.exitValue() == 0;
    }

    private static synchronized void record(Row row) throws IOException {
        Files.createDirectories(RESULTS);
        Files.writeString(
                RESULTS.resolve("results.jsonl"),
                row.json().toString() + "\n",
                StandardCharsets.UTF_8,
                java.nio.file.StandardOpenOption.CREATE,
                java.nio.file.StandardOpenOption.APPEND);
    }

    /** The Markdown table of {@code rows}, one line per task and arm, averaged over the runs. */
    static String table(List<Row> rows) {
        StringBuilder sb = new StringBuilder();
        sb.append(
                "| Task | Arm | OK | Input tokens | Output tokens | Cost | Time | Tool calls (Editora, structure) |\n");
        sb.append("|---|---|---|---:|---:|---:|---:|---|\n");
        Map<String, List<Row>> groups = new java.util.LinkedHashMap<>();
        for (Row r : rows) {
            groups.computeIfAbsent(r.task() + "\u0000" + r.arm().id, k -> new ArrayList<>())
                    .add(r);
        }
        for (List<Row> g : groups.values()) {
            Row first = g.get(0);
            long ok = g.stream().filter(Row::ok).count();
            sb.append(String.format(
                    Locale.ROOT,
                    "| %s | %s | %d/%d | %,d | %,d | $%.3f | %.0f s | %.1f (%.1f, %.1f) |%n",
                    first.task(),
                    first.arm().id,
                    ok,
                    g.size(),
                    Math.round(g.stream().mapToLong(Row::inTokens).average().orElse(0)),
                    Math.round(g.stream().mapToLong(Row::outTokens).average().orElse(0)),
                    g.stream().mapToDouble(Row::usd).average().orElse(0),
                    g.stream().mapToDouble(Row::seconds).average().orElse(0),
                    g.stream().mapToInt(Row::toolCalls).average().orElse(0),
                    g.stream().mapToInt(Row::editoraCalls).average().orElse(0),
                    g.stream().mapToInt(Row::structureCalls).average().orElse(0)));
        }
        return sb.toString();
    }

    private static void writeTable(String agent, List<Row> rows) throws IOException {
        Files.createDirectories(RESULTS);
        String model = rows.isEmpty() ? "" : rows.get(0).model();
        Files.writeString(
                RESULTS.resolve("results-" + agent + ".md"),
                "## " + agent + " (" + model + ")\n\n" + table(rows),
                StandardCharsets.UTF_8);
        System.out.println(table(rows));
    }

    // --- Claude Code -------------------------------------------------------------------------------------------

    @Test
    void claudeCode() throws Exception {
        Assumptions.assumeFalse(JdtlsBenchFolder.jdtls().isBlank(), "needs a local jdtls");
        String home = System.getProperty("user.home");
        Path binary = ClaudeCli.locate(
                List.of(),
                ProcessRunner.augmentedPath(),
                System.getenv(),
                home == null ? null : Path.of(home),
                Os.isWindows(),
                Files::isRegularFile);
        assertNotNull(binary, "claude is installed");
        String model = System.getProperty("editora.refactor.bench.model", "sonnet");
        List<Row> rows = bench(
                eager() ? "claude-eager" : "claude",
                model,
                arms("own,before,all"),
                (task, arm, project, folder) -> claudeRun(binary, model, task, arm, project, folder));
        assertFalse(rows.isEmpty());
    }

    private Measured claudeRun(
            Path binary, String model, Task task, Arm arm, Path project, @Nullable JdtlsBenchFolder folder)
            throws Exception {
        McpServer server = null;
        try {
            List<String> argv = new ArrayList<>(List.of(
                    binary.toString(),
                    "-p",
                    "--output-format",
                    "stream-json",
                    "--verbose",
                    "--model",
                    model,
                    "--permission-mode",
                    "bypassPermissions",
                    "--no-session-persistence",
                    "--setting-sources",
                    "",
                    "--strict-mcp-config"));
            if (arm != Arm.OWN) {
                assertNotNull(folder);
                server = new McpServer(
                        folder.bridge(), Files.createDirectories(tmp.resolve("mcp-" + project.getFileName())));
                server.start();
                ObjectNode config = JSON.createObjectNode();
                config.putObject("mcpServers")
                        .putObject(com.editora.claudecli.ClaudeCodeAgent.EDITORA_SERVER)
                        .put("type", "http")
                        .put("url", server.url())
                        .putObject("headers")
                        .put("Authorization", "Bearer " + server.token());
                Path configFile =
                        Files.writeString(tmp.resolve("mcp-" + project.getFileName() + ".json"), config.toString());
                Path promptFile = Files.writeString(
                        tmp.resolve("prompt-" + project.getFileName() + ".md"),
                        arm == Arm.ALL ? ClaudeCli.EDITORA_TOOLS_PROMPT : promptBefore());
                argv.addAll(List.of("--mcp-config", configFile.toString()));
                argv.addAll(List.of("--append-system-prompt-file", promptFile.toString()));
                if (arm == Arm.BEFORE) {
                    argv.add("--disallowed-tools");
                    NEW_MCP_TOOLS.forEach(t -> argv.add("mcp__editora__" + t));
                }
            }
            ProcessBuilder pb = new ProcessBuilder(argv).directory(project.toFile());
            cleanEnvironment(pb.environment());
            long start = System.nanoTime();
            Process p = pb.start();
            try (OutputStream in = p.getOutputStream()) {
                in.write(task.prompt().getBytes(StandardCharsets.UTF_8)); // stdin: --disallowed-tools takes many words
            }
            CompletableFuture<String> stderr = CompletableFuture.supplyAsync(() -> {
                try {
                    return new String(p.getErrorStream().readAllBytes(), StandardCharsets.UTF_8);
                } catch (IOException e) {
                    return e.toString();
                }
            });
            ClaudeTally tally = new ClaudeTally();
            CompletableFuture<Void> reading = CompletableFuture.runAsync(() -> {
                try (BufferedReader r =
                        new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                    for (String line; (line = r.readLine()) != null; ) {
                        tally.accept(line);
                    }
                } catch (IOException e) {
                    tally.error = e.toString();
                }
            });
            if (!p.waitFor(RUN_LIMIT.toMinutes(), TimeUnit.MINUTES)) {
                p.destroyForcibly();
            }
            reading.get(30, TimeUnit.SECONDS);
            double seconds = (System.nanoTime() - start) / 1e9;
            if (tally.result == null) {
                throw new IllegalStateException("claude gave no result: " + stderr.get(10, TimeUnit.SECONDS));
            }
            checkOffered(arm, tally);
            return tally.measured(seconds);
        } finally {
            if (server != null) {
                server.stop();
            }
        }
    }

    /**
     * Fails a run whose CLI did not get what its arm offers: Editora's server connected and exactly the arm's tools of
     * it, so that a server that failed to start never passes for the "own tools" arm.
     */
    static void checkOffered(Arm arm, ClaudeTally tally) {
        String status = tally.mcpServers.get(com.editora.claudecli.ClaudeCodeAgent.EDITORA_SERVER);
        if (arm == Arm.OWN) {
            if (status != null) {
                throw new IllegalStateException("the own-tools arm has Editora's server: " + tally.mcpServers);
            }
            return;
        }
        if (!"connected".equals(status)) {
            throw new IllegalStateException("Editora's MCP server did not connect: " + tally.mcpServers);
        }
        for (String tool : NEW_MCP_TOOLS) {
            boolean has = tally.offered.contains("mcp__editora__" + tool);
            if (has != (arm == Arm.ALL)) {
                throw new IllegalStateException(arm.id + " arm " + (has ? "offers " : "lacks ") + tool);
            }
        }
        if (!tally.offered.contains("mcp__editora__lsp_references")) {
            throw new IllegalStateException("Editora's lookups are not offered: " + tally.offered);
        }
    }

    /**
     * The environment {@code claude -p} runs in: the user's {@code PATH}, home and locale and nothing else, so neither
     * the caller's own Claude Code session (its {@code CLAUDE_CODE_*} variables offer more tools) nor an API key decides
     * what is measured. The CLI signs in from its own credentials.
     */
    static void cleanEnvironment(Map<String, String> env) {
        Map<String, String> keep = new HashMap<>();
        for (String name : List.of(
                "HOME",
                "USER",
                "LOGNAME",
                "PATH",
                "LANG",
                "TMPDIR",
                "SHELL",
                "USERPROFILE",
                "APPDATA",
                "LOCALAPPDATA",
                "SYSTEMROOT",
                "TEMP",
                "TMP")) {
            String value = env.get(name);
            if (value != null) {
                keep.put(name, value);
            }
        }
        keep.put("PATH", ProcessRunner.augmentedPath());
        String jdk = System.getProperty("editora.refactor.bench.jdk", "");
        keep.put("JAVA_HOME", jdk.isBlank() ? System.getProperty("java.home") : jdk);
        if (eager()) {
            keep.put("ENABLE_TOOL_SEARCH", "false"); // every MCP tool in the first request, none behind ToolSearch
        }
        env.clear();
        env.putAll(keep);
    }

    /** Reads {@code claude -p}'s stream-json: the tool calls as they come, then the result's usage. */
    static final class ClaudeTally implements Consumer<String> {
        final Set<String> toolIds = new LinkedHashSet<>();
        final List<String> toolNames = new CopyOnWriteArrayList<>();

        @Nullable
        JsonNode result;

        @Nullable
        String error;

        /** The MCP servers the CLI started with and their status ({@code connected}, {@code failed}). */
        final Map<String, String> mcpServers = new java.util.concurrent.ConcurrentHashMap<>();

        /** The tools the CLI offered the model. */
        final Set<String> offered = java.util.concurrent.ConcurrentHashMap.newKeySet();

        @Override
        public void accept(String line) {
            JsonNode n;
            try {
                n = JSON.readTree(line);
            } catch (IOException e) {
                return; // not JSON: a warning the CLI printed
            }
            if (n == null) {
                return;
            }
            switch (n.path("type").asText()) {
                case "assistant" -> {
                    for (JsonNode block : n.path("message").path("content")) {
                        if ("tool_use".equals(block.path("type").asText())
                                && toolIds.add(block.path("id").asText())) {
                            toolNames.add(block.path("name").asText());
                        }
                    }
                }
                case "system" -> {
                    if ("init".equals(n.path("subtype").asText())) {
                        for (JsonNode server : n.path("mcp_servers")) {
                            mcpServers.put(
                                    server.path("name").asText(),
                                    server.path("status").asText());
                        }
                        n.path("tools").forEach(t -> offered.add(t.asText()));
                    }
                }
                case "result" -> result = n;
                default -> {}
            }
        }

        Measured measured(double seconds) {
            JsonNode r = java.util.Objects.requireNonNull(result);
            long in = 0;
            long cached = 0;
            long out = 0;
            // modelUsage counts every model the run used (a subagent's too); usage only the main loop's last model
            for (JsonNode m : (Iterable<JsonNode>) () -> r.path("modelUsage").elements()) {
                long read = m.path("cacheReadInputTokens").asLong();
                in += m.path("inputTokens").asLong()
                        + read
                        + m.path("cacheCreationInputTokens").asLong();
                cached += read;
                out += m.path("outputTokens").asLong();
            }
            int editora = (int) toolNames.stream()
                    .filter(t -> t.startsWith("mcp__editora__"))
                    .count();
            int structure = (int) toolNames.stream()
                    .filter(t -> NEW_MCP_TOOLS.stream().anyMatch(s -> t.equals("mcp__editora__" + s)))
                    .count();
            return new Measured(
                    in,
                    cached,
                    out,
                    r.path("total_cost_usd").asDouble(),
                    seconds,
                    toolNames.size(),
                    editora,
                    structure,
                    r.path("result").asText(""),
                    List.copyOf(toolNames));
        }
    }

    // --- the Editora Agent -------------------------------------------------------------------------------------

    private static String key() {
        String key = System.getenv("EDITORA_AGENT_API_KEY");
        return key == null ? "" : key.strip();
    }

    @Test
    void editoraAgent() throws Exception {
        Assumptions.assumeFalse(JdtlsBenchFolder.jdtls().isBlank(), "needs a local jdtls");
        Assumptions.assumeFalse(key().isEmpty(), "set EDITORA_AGENT_API_KEY");
        String provider = System.getProperty("editora.harness.provider", "deepseek");
        String endpoint = System.getProperty("editora.harness.endpoint", "");
        String modelId = com.editora.ai.AgentProviders.modelId(
                com.editora.ai.AgentProviders.from(provider), System.getProperty("editora.harness.model", ""));
        List<Row> rows = bench(
                "editora",
                provider + "/" + modelId,
                arms("before,all"),
                (task, arm, project, folder) -> agentRun(provider, endpoint, modelId, task, arm, project, folder));
        assertFalse(rows.isEmpty());
    }

    private Measured agentRun(
            String provider,
            String endpoint,
            String model,
            Task task,
            Arm arm,
            Path project,
            @Nullable JdtlsBenchFolder folder)
            throws Exception {
        if (arm == Arm.OWN) {
            throw new IllegalArgumentException("The Editora Agent always has its IDE tools: run it in before or all");
        }
        assertNotNull(folder);
        AgentConfig config =
                AgentConfig.of(provider, endpoint, model, key(), CAP_USD, () -> EditorState.NONE, folder.bridge());
        EditoraAgent agent = new EditoraAgent(config, new ModelClient(), EditoraAgent::osName, arm == Arm.ALL);
        AtomicLong in = new AtomicLong();
        AtomicLong cached = new AtomicLong();
        AtomicLong out = new AtomicLong();
        agent.usageTap = u -> {
            in.addAndGet(u.promptTokens());
            cached.addAndGet(u.cachedTokens());
            out.addAndGet(u.completionTokens());
        };
        DiskHost host = new DiskHost();
        AcpClient client = new AcpClient(
                new InProcessAcpTransport("editora", (i, o, cwd) -> agent.serve(i, o, cwd)), project, host);
        long start = System.nanoTime();
        try {
            if (!client.start()) {
                throw new IllegalStateException("The Editora Agent did not start");
            }
            client.initialize().get(30, TimeUnit.SECONDS);
            String sid = client.newSession(project).get(30, TimeUnit.SECONDS).sessionId();
            client.prompt(sid, task.prompt()).get(RUN_LIMIT.toMinutes(), TimeUnit.MINUTES);
        } finally {
            client.dispose();
        }
        double seconds = (System.nanoTime() - start) / 1e9;
        Map<String, String> titles = new java.util.LinkedHashMap<>();
        for (AcpJson.Update u : host.updates) {
            if (u.kind() == AcpJson.UpdateKind.TOOL_CALL && u.toolCall() != null) {
                titles.putIfAbsent(
                        u.toolCall().id(), String.valueOf(u.toolCall().title()));
            }
        }
        int structure = (int) titles.values().stream()
                .filter(t -> AGENT_STRUCTURE_TITLES.stream().anyMatch(t::startsWith))
                .count();
        AcpJson.Usage last = host.usages.isEmpty() ? null : host.usages.get(host.usages.size() - 1);
        double usd = last == null || last.costAmount() == null ? -1 : last.costAmount();
        StringBuilder answer = new StringBuilder();
        host.updates.stream()
                .filter(u -> u.kind() == AcpJson.UpdateKind.AGENT_MESSAGE)
                .forEach(u -> answer.append(u.text()));
        int calls = titles.size(); // every tool the Editora Agent has is Editora's
        return new Measured(
                in.get(),
                cached.get(),
                out.get(),
                usd,
                seconds,
                calls,
                calls,
                structure,
                answer.toString(),
                List.copyOf(titles.values()));
    }

    /** The panel side of an Editora Agent chat: it allows what the agent asks, and writes files to the disk. */
    static final class DiskHost implements AcpClient.Host {
        final List<AcpJson.Update> updates = new CopyOnWriteArrayList<>();
        final List<AcpJson.Usage> usages = new CopyOnWriteArrayList<>();

        @Override
        public void onUpdate(AcpJson.Update update) {
            updates.add(update);
        }

        @Override
        public void onUsage(String sessionId, AcpJson.Usage usage) {
            usages.add(usage);
        }

        @Override
        public void onExit(int code) {}

        @Override
        public String readTextFile(String path, @Nullable Integer line, @Nullable Integer limit) throws IOException {
            List<String> lines = Files.readAllLines(Path.of(path));
            int from = line == null ? 0 : Math.max(0, Math.min(lines.size(), line - 1));
            int to = limit == null ? lines.size() : Math.min(lines.size(), from + limit);
            return String.join("\n", lines.subList(from, to)) + (to == lines.size() ? "\n" : "");
        }

        @Override
        public void writeTextFile(String path, @Nullable String content) throws IOException {
            Files.writeString(Path.of(path), content == null ? "" : content);
        }

        @Override
        public CompletableFuture<String> requestPermission(String title, List<AcpJson.PermissionOption> options) {
            return CompletableFuture.completedFuture("allow_once");
        }
    }
}
