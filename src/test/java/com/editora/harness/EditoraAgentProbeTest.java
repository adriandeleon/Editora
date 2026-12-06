package com.editora.harness;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import com.editora.agent.AcpClient;
import com.editora.agent.AcpJson;
import com.editora.agent.InProcessAcpTransport;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Editora Agent against a real model (milestone 8's measuring stick), opt-in and paid:
 *
 * <pre>
 * EDITORA_AGENT_API_KEY=sk-… ./mvnw test -Dtest=EditoraAgentProbeTest -Deditora.harness.probe=true \
 *     [-Deditora.harness.provider=deepseek|openrouter|lmstudio|custom] [-Deditora.harness.model=…] \
 *     [-Deditora.harness.endpoint=…]
 * </pre>
 *
 * Each task runs in a fresh folder with a hard cost cap ({@link #CAP_USD}) and prints a line: task, success, model
 * requests, tool calls, tokens, cost. The tasks need no window (no language server): they measure the loop itself
 * (finding its way, editing, running a command, staying out of loops) the same way on any model, for comparing models
 * and agents. Run it before and after a change to the loop.
 */
@Tag("probe")
@EnabledIfSystemProperty(named = "editora.harness.probe", matches = "true")
class EditoraAgentProbeTest {

    /** What one task may spend. */
    static final double CAP_USD = 0.10;

    @TempDir
    Path dir;

    private static String key() {
        String key = System.getenv("EDITORA_AGENT_API_KEY");
        return key == null ? "" : key.strip();
    }

    private record Run(boolean ok, int requests, int toolCalls, long tokens, double usd, String answer) {}

    private Run run(String task, String prompt, java.util.function.Predicate<EditoraAgentTest.Host> ok)
            throws Exception {
        AgentConfig config = AgentConfig.of(
                System.getProperty("editora.harness.provider", "deepseek"),
                System.getProperty("editora.harness.endpoint", ""),
                System.getProperty("editora.harness.model", ""),
                key(),
                CAP_USD,
                () -> EditorState.NONE,
                null);
        EditoraAgentTest.Host host = new EditoraAgentTest.Host();
        host.answer = "allow_once"; // a command the task needs is allowed, as a user would
        AcpClient client = new AcpClient(
                new InProcessAcpTransport(
                        "editora",
                        (in, out, cwd) ->
                                new EditoraAgent(config, new ModelClient(), EditoraAgent::osName).serve(in, out, cwd)),
                dir,
                host);
        assertTrue(client.start());
        try {
            client.initialize().get(30, TimeUnit.SECONDS);
            String sid = client.newSession(dir).get(30, TimeUnit.SECONDS).sessionId();
            client.prompt(sid, prompt).get(10, TimeUnit.MINUTES);
        } finally {
            client.dispose();
        }
        int calls = (int) host.updates.stream()
                .filter(u -> u.kind() == AcpJson.UpdateKind.TOOL_CALL)
                .count();
        AcpJson.Usage last = host.usages.isEmpty() ? null : host.usages.get(host.usages.size() - 1);
        long tokens = host.usages.stream().mapToLong(AcpJson.Usage::used).sum();
        double usd = last == null || last.costAmount() == null ? -1 : last.costAmount();
        Run r = new Run(
                ok.test(host), host.usages.size(), calls, tokens, usd, host.text(AcpJson.UpdateKind.AGENT_MESSAGE));
        System.out.printf(
                Locale.ROOT,
                "PROBE %-10s %-4s requests=%-3d tools=%-3d tokens=%-7d cost=%s%n",
                task,
                r.ok() ? "ok" : "FAIL",
                r.requests(),
                r.toolCalls(),
                r.tokens(),
                r.usd() < 0 ? "?" : String.format(Locale.ROOT, "$%.4f", r.usd()));
        return r;
    }

    @Test
    void findsItsWayAndAnswers() throws Exception {
        assertFalse(key().isEmpty(), "set EDITORA_AGENT_API_KEY");
        Files.createDirectories(dir.resolve("src/shop"));
        Files.writeString(dir.resolve("src/shop/Prices.java"), """
                package shop;

                final class Prices {
                    static final int VAT_PERCENT = 16;

                    static long withVat(long cents) {
                        return cents + cents * VAT_PERCENT / 100;
                    }
                }
                """);
        Files.writeString(dir.resolve("README.md"), "A small shop.\n");
        Run r = run(
                "explain",
                "What VAT rate does this project apply, and where is it set? Answer in one sentence.",
                h -> h.text(AcpJson.UpdateKind.AGENT_MESSAGE).contains("16"));
        assertTrue(r.ok(), r.answer());
    }

    @Test
    void fixesABugWithAnEdit() throws Exception {
        assertFalse(key().isEmpty(), "set EDITORA_AGENT_API_KEY");
        Files.writeString(dir.resolve("Calc.java"), """
                final class Calc {
                    static int add(int a, int b) {
                        return a - b;
                    }

                    static int twice(int a) {
                        return add(a, a);
                    }
                }
                """);
        Run r = run(
                "fix",
                "Calc.add returns the wrong result. Fix it.",
                h -> h.writes.values().stream().anyMatch(t -> t.contains("a + b") && t.contains("twice")));
        assertTrue(r.ok(), r.answer());
    }

    @Test
    void runsACommandAndReadsItsOutput() throws Exception {
        assertFalse(key().isEmpty(), "set EDITORA_AGENT_API_KEY");
        Files.writeString(dir.resolve("data.txt"), String.join("\n", List.of("pear", "apple", "fig", "kiwi")) + "\n");
        Run r = run(
                "command",
                "How many lines does data.txt have? Count them with a shell command, not by reading the file.",
                h -> h.text(AcpJson.UpdateKind.AGENT_MESSAGE).contains("4")
                        && h.updates.stream()
                                .anyMatch(u -> u.kind() == AcpJson.UpdateKind.TOOL_CALL
                                        && u.toolCall() != null
                                        && String.valueOf(u.toolCall().title()).startsWith("Run:")));
        assertTrue(r.ok(), r.answer());
    }
}
