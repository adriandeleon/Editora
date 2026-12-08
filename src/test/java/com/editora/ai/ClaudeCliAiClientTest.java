package com.editora.ai;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.editora.claudecli.ClaudeCodeAgent;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * {@link ClaudeCliAiClient}: an AI action through the Claude Code CLI. The program is a fake {@link Process} that
 * replays stream-json lines the real CLI writes, so what is checked is what Editora sends (argv, system prompt file,
 * prompt on stdin), what it streams back, and how a failed or signed-out turn reads.
 */
class ClaudeCliAiClientTest {

    private static final Path CLAUDE = Path.of("claude");

    private static final String INIT =
            "{\"type\":\"system\",\"subtype\":\"init\",\"session_id\":\"s\",\"model\":\"claude-haiku-5-5\","
                    + "\"permissionMode\":\"plan\",\"tools\":[],\"mcp_servers\":[]}";

    private static String delta(String text) {
        return "{\"type\":\"stream_event\",\"event\":{\"type\":\"content_block_delta\",\"index\":0,"
                + "\"delta\":{\"type\":\"text_delta\",\"text\":\"" + text + "\"}},\"parent_tool_use_id\":null}";
    }

    private static final String ASSISTANT = "{\"type\":\"assistant\",\"message\":{\"id\":\"m\",\"content\":"
            + "[{\"type\":\"text\",\"text\":\"Hello world\"}]},\"parent_tool_use_id\":null}";

    private static final String OK =
            "{\"type\":\"result\",\"subtype\":\"success\",\"is_error\":false,\"result\":\"Hello world\"}";

    /** A process whose stdout is {@code out}, whose stdin is kept, and that exits once read. */
    static final class FakeProcess extends Process {
        final ByteArrayOutputStream stdin = new ByteArrayOutputStream();
        private final InputStream stdout;
        private final InputStream stderr;
        volatile boolean destroyed;

        FakeProcess(String out, String err) {
            stdout = new ByteArrayInputStream(out.getBytes(StandardCharsets.UTF_8));
            stderr = new ByteArrayInputStream(err.getBytes(StandardCharsets.UTF_8));
        }

        @Override
        public OutputStream getOutputStream() {
            return stdin;
        }

        @Override
        public InputStream getInputStream() {
            return stdout;
        }

        @Override
        public InputStream getErrorStream() {
            return stderr;
        }

        @Override
        public int waitFor() {
            return 0;
        }

        @Override
        public int exitValue() {
            return 0;
        }

        @Override
        public void destroy() {
            destroyed = true;
        }
    }

    /** Records each start: its argv, folder, and the system prompt file as it was while the process ran. */
    static final class Starts implements ClaudeCodeAgent.Starter {
        final List<List<String>> argvs = new ArrayList<>();
        final List<Path> folders = new ArrayList<>();
        final List<String> systemPrompts = new ArrayList<>();
        final List<FakeProcess> processes = new ArrayList<>();
        private final List<FakeProcess> queued;

        Starts(FakeProcess... queued) {
            this.queued = new ArrayList<>(List.of(queued));
        }

        @Override
        public Process start(List<String> argv, Path folder) throws IOException {
            argvs.add(argv);
            folders.add(folder);
            Path sys = folder.resolve(ClaudeCliAiClient.SYSTEM_FILE);
            systemPrompts.add(Files.exists(sys) ? Files.readString(sys, StandardCharsets.UTF_8) : "");
            FakeProcess p = queued.remove(0);
            processes.add(p);
            return p;
        }
    }

    static final class Heard implements AiClient.Listener {
        final StringBuilder text = new StringBuilder();
        final List<String> models = new ArrayList<>();

        @Nullable
        String done;

        @Nullable
        String error;

        @Override
        public void onModel(String model) {
            models.add(model);
        }

        @Override
        public void onText(String delta) {
            text.append(delta);
        }

        @Override
        public void onDone(String reason) {
            done = reason;
        }

        @Override
        public void onError(String message) {
            error = message;
        }
    }

    private static String lines(String... l) {
        return String.join("\n", l) + "\n";
    }

    private static Heard run(Starts starts, String model, @Nullable String prompt) {
        Heard heard = new Heard();
        new ClaudeCliAiClient(() -> CLAUDE, List.of("--extra"), starts, false)
                .run(model, "You are terse.", prompt, ClaudeCliAiClient.REQUEST_TIMEOUT, () -> false, heard);
        return heard;
    }

    @Test
    void anActionStreamsTheAnswerWithEveryToolOff() {
        Starts starts = new Starts(new FakeProcess(lines(INIT, delta("Hello"), delta(" world"), ASSISTANT, OK), ""));

        Heard heard = run(starts, "haiku", "Explain this code");

        assertEquals("Hello world", heard.text.toString(), "the deltas, once: the full message is not repeated");
        assertEquals(List.of("claude-haiku-5-5"), heard.models);
        assertEquals("end_turn", heard.done);
        assertEquals(null, heard.error);
        assertEquals("Explain this code", starts.processes.get(0).stdin.toString(StandardCharsets.UTF_8));
        assertEquals("You are terse.", starts.systemPrompts.get(0));
        List<String> argv = starts.argvs.get(0);
        assertEquals(List.of("claude", "--extra", "-p"), argv.subList(0, 3));
        assertTrue(argv.contains("--tools="), "no built-in tool");
        assertEquals(
                ClaudeCliAiClient.SYSTEM_FILE,
                argv.get(argv.indexOf("--system-prompt-file") + 1),
                "relative to the private folder: no spaced temp path on the Windows command line (AI-2)");
        assertTrue(argv.contains("--strict-mcp-config"), "no MCP server");
        assertTrue(argv.contains("--no-session-persistence"));
        assertEquals("haiku", argv.get(argv.indexOf("--model") + 1));
        assertTrue(starts.processes.get(0).destroyed);
        assertFalse(Files.exists(starts.folders.get(0)), "the request's private folder is removed");
    }

    @Test
    void aBlankModelIsTheCliDefault() {
        Starts starts = new Starts(new FakeProcess(lines(INIT, delta("x"), OK), ""));

        run(starts, "  ", "p");

        assertFalse(starts.argvs.get(0).contains("--model"));
    }

    @Test
    void aFailedTurnSaysWhy() {
        String failed = "{\"type\":\"result\",\"subtype\":\"error_during_execution\",\"is_error\":true,"
                + "\"result\":\"Overloaded\"}";
        Heard heard = run(new Starts(new FakeProcess(lines(INIT, failed), "")), "", "p");

        assertEquals("Overloaded", heard.error);
        assertEquals(null, heard.done);
    }

    @Test
    void aSignedOutCliSaysHowToSignIn() {
        String out = "{\"type\":\"result\",\"subtype\":\"success\",\"is_error\":true,"
                + "\"result\":\"Not logged in · Please run /login\"}";
        Heard heard = run(new Starts(new FakeProcess(lines(INIT, out), "")), "", "p");

        assertEquals(tr("ai.claudeCli.signedOut"), heard.error);
    }

    @Test
    void anOutputWithoutAResultReportsTheCliError() {
        Heard heard = run(new Starts(new FakeProcess("", "error: unknown option '--bogus'")), "", "p");

        assertEquals(tr("agent.claudeCli.startFailed", "error: unknown option '--bogus'"), heard.error);
    }

    @Test
    void anOutputWithNothingOnStderrSaysSoInTheUsersLanguage() {
        // AI-12: the "no answer" filler was English in every locale
        Heard heard = run(new Starts(new FakeProcess("", "")), "", "p");

        assertEquals(tr("agent.claudeCli.startFailed", tr("ai.claudeCli.noAnswer")), heard.error);
    }

    private static String messageDelta(String stopReason) {
        return "{\"type\":\"stream_event\",\"event\":{\"type\":\"message_delta\",\"delta\":{\"stop_reason\":\""
                + stopReason + "\",\"stop_sequence\":null},\"usage\":{\"input_tokens\":2,\"output_tokens\":4096}},"
                + "\"parent_tool_use_id\":null}";
    }

    @Test
    void anAnswerCutOffAtTheOutputLimitIsReportedAsTruncated() {
        // AI-5: every non-error result used to read as end_turn, so a Rewrite applied a cut-off answer
        Heard heard = run(
                new Starts(new FakeProcess(lines(INIT, delta("Hello"), messageDelta("max_tokens"), OK), "")), "", "p");

        assertEquals("max_tokens", heard.done);
        assertEquals(AiStop.Outcome.TRUNCATED, AiStop.classify(heard.done));
        assertFalse(AiStop.usable(heard.done, heard.text.toString()), "a Rewrite does not apply it");
    }

    @Test
    void aWholeAnswerStillEndsTheTurn() {
        Heard heard = run(
                new Starts(new FakeProcess(lines(INIT, delta("Hello"), messageDelta("end_turn"), OK), "")), "", "p");

        assertEquals("end_turn", heard.done);
    }

    @Test
    void aMissingProgramIsReportedWithoutStartingAnything() {
        Starts starts = new Starts();
        Heard heard = new Heard();
        new ClaudeCliAiClient(() -> null, List.of(), starts, false)
                .run("", "s", "p", ClaudeCliAiClient.REQUEST_TIMEOUT, () -> false, heard);

        assertEquals(tr("ai.claudeCli.notFound"), heard.error);
        assertTrue(starts.argvs.isEmpty());
    }

    @Test
    void aCancelledActionStartsNothing() {
        Starts starts = new Starts();
        Heard heard = new Heard();
        new ClaudeCliAiClient(() -> CLAUDE, List.of(), starts, false)
                .run("", "s", "p", ClaudeCliAiClient.REQUEST_TIMEOUT, () -> true, heard);

        assertEquals("cancelled", heard.done);
        assertTrue(starts.argvs.isEmpty());
    }

    @Test
    void theHealthCheckAsksAuthStatusAndSpendsNothing() {
        Starts signedIn = new Starts(new FakeProcess("{\"loggedIn\":true}", ""));
        Heard ok = run(signedIn, "", null);
        assertEquals("end_turn", ok.done);
        assertEquals(List.of("claude", "auth", "status"), signedIn.argvs.get(0).subList(0, 3));
        assertFalse(signedIn.argvs.get(0).contains("-p"), "no model request");

        Heard out = run(new Starts(new FakeProcess("{\"loggedIn\":false}", "")), "", null);
        assertEquals(tr("ai.claudeCli.signedOut"), out.error);
    }

    @Test
    void cancelEndsTheProgramsTheCliStarted() throws Exception {
        // AI-3: on Windows the process is cmd.exe and the CLI (node) its child; killing the root alone leaves it
        // generating. A shell standing in for cmd.exe starts a child and never answers.
        assumeFalse(System.getProperty("os.name", "")
                .toLowerCase(java.util.Locale.ROOT)
                .startsWith("windows"));
        Path pidFile = Files.createTempFile("editora-ai-child", ".pid");
        try {
            ClaudeCodeAgent.Starter starter =
                    (argv, folder) -> new ProcessBuilder("sh", "-c", "sleep 300 & echo $! > '" + pidFile + "'; wait")
                            .directory(folder.toFile())
                            .start();
            java.util.concurrent.atomic.AtomicBoolean cancel = new java.util.concurrent.atomic.AtomicBoolean();
            Heard heard = new Heard();
            Thread run = new Thread(() -> new ClaudeCliAiClient(() -> CLAUDE, List.of(), starter, false)
                    .run("", "s", "p", ClaudeCliAiClient.REQUEST_TIMEOUT, cancel::get, heard));
            run.start();
            Await.until(() -> read(pidFile).endsWith("\n"), "the child's pid");
            long childPid = Long.parseLong(read(pidFile).strip());
            ProcessHandle child = ProcessHandle.of(childPid).orElseThrow();
            try {
                cancel.set(true);
                run.join(20_000);
                assertFalse(run.isAlive());
                assertEquals("cancelled", heard.done);
                assertTrue(child.onExit().get(20, java.util.concurrent.TimeUnit.SECONDS) != null);
                assertFalse(child.isAlive(), "the child the CLI started is gone too");
            } finally {
                child.destroyForcibly();
            }
        } finally {
            Files.deleteIfExists(pidFile);
        }
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            return "";
        }
    }
}
