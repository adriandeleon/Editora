package com.editora.claudecli;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import com.editora.agent.AcpClient;
import com.editora.agent.AcpJson;
import com.editora.agent.InProcessAcpTransport;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Claude Code CLI's background commands, as the ADE drives them: {@link FakeClaudeCli} replays {@code
 * background-shell.jsonl} (CLI 2.1.346's events for a {@code Bash} run in the background, as recorded on
 * 2026-12-17: {@code background_tasks_changed} with a {@code local_bash} task, the prompt's result, the command's
 * {@code task_notification}, an empty {@code background_tasks_changed}, and the turn the CLI then runs itself).
 * Before, the agent told the client nothing of either, and the ADE showed the chat idle while the command ran, and
 * let its agent (and the command) go.
 */
class ClaudeCodeAgentBackgroundTest {

    @TempDir
    Path dir;

    /** The {@code _editora_background} updates the client heard, as {@code shells:ownTurn}, in order. */
    private final List<String> background = new CopyOnWriteArrayList<>();

    /** Every text chunk the client heard, in order. */
    private final List<String> texts = new CopyOnWriteArrayList<>();

    private final AcpClient.Host host = new AcpClient.Host() {
        @Override
        public void onUpdate(AcpJson.Update update) {
            // By the kind's name, so this test compiles on the code before the fix (scripts/ci/fail-before.sh).
            if (update.kind().name().equals("BACKGROUND")) {
                background.add(update.text());
            } else if (update.kind() == AcpJson.UpdateKind.AGENT_MESSAGE) {
                texts.add(update.text());
            }
            Await.changed();
        }

        @Override
        public void onExit(int code) {}

        @Override
        public String readTextFile(String path, @Nullable Integer line, @Nullable Integer limit) throws IOException {
            return Files.readString(Path.of(path));
        }

        @Override
        public void writeTextFile(String path, @Nullable String content) {
            throw new UnsupportedOperationException("the CLI writes files itself");
        }

        @Override
        public CompletableFuture<String> requestPermission(String title, List<AcpJson.PermissionOption> options) {
            return CompletableFuture.completedFuture("allow_once");
        }
    };

    private AcpClient start() throws Exception {
        Path fixture = FakeClaudeCli.fixturePath("background-shell.jsonl");
        ClaudeCodeAgent.Starter starter = (argv, folder) -> {
            List<String> rest = argv.contains("auth") ? List.of("auth", "true") : argv.subList(1, argv.size());
            List<String> command = new ArrayList<>(FakeClaudeCli.command("background-shell.jsonl"));
            command.set(command.size() - 1, fixture.toString());
            command.addAll(rest);
            return new ProcessBuilder(command).directory(folder.toFile()).start();
        };
        ClaudeCodeAgent.Config config = new ClaudeCodeAgent.Config(
                () -> Path.of("claude"), List.of(), "", file -> null, file -> {}, starter, false, null, false);
        AcpClient client =
                new AcpClient(new InProcessAcpTransport("claude-cli", ClaudeCodeAgent.server(config)), dir, host);
        assertTrue(client.start());
        client.initialize(true).get(30, TimeUnit.SECONDS);
        return client;
    }

    @Test
    void theClientHearsTheBackgroundCommandAndTheTurnTheCliRunsItself() throws Exception {
        AcpClient client = start();
        try {
            String sid = client.newSession(dir).get(60, TimeUnit.SECONDS).sessionId();
            client.prompt(sid, "Run sleep 20 in the background").get(60, TimeUnit.SECONDS);
            Await.until(() -> background.size() >= 4, "the command's start and end, and the CLI's own turn");
            assertEquals(
                    List.of("1:false", "0:false", "0:true", "0:false"),
                    background,
                    "a command runs past the turn; once it ended, the CLI ran a turn of its own, then nothing");
            Await.until(() -> String.join("", texts).contains("The command finished."), "the own turn's reply");
        } finally {
            client.dispose();
        }
    }
}
