package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A project's worktree setup in the ADE window (H11; docs/ade-worktrees.md, "Worktree setup"), with the fake agent:
 * the first new worktree asks once, copies the ignored files in, runs setup before the agent's first turn (shown as a
 * step), and the agent sees its session's {@code EDITORA_PORT}; the next asks nothing; a changed file asks again, and a
 * No runs nothing; a setup that fails still lets the session start, with the failure shown.
 */
@Tag("fx")
class AdeWorktreeSetupFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        Confirm.answerWith(null);
        if (fx != null) {
            FxTestSupport.runOnFx(() -> {
                AdeController ade = fx.ade();
                if (ade != null) {
                    ade.saveForQuit();
                    ade.stage().close();
                }
            });
            fx.dispose();
        }
    }

    /** A trusted Git project with {@code setupFile} committed and an ignored {@code .env}, and the ADE open on it. */
    private AdeSessions openAde(String setupFile) throws Exception {
        project = Files.createDirectories(dir.resolve("project"));
        git(project, "init", "-q", "-b", "main");
        git(project, "config", "core.autocrlf", "false");
        git(project, "config", "user.email", "editora-test@example.invalid");
        git(project, "config", "user.name", "Editora Test");
        git(project, "config", "commit.gpgsign", "false");
        Files.writeString(project.resolve(".gitignore"), ".env\n", StandardCharsets.UTF_8);
        Files.createDirectories(project.resolve(".editora"));
        Files.writeString(project.resolve(AdeWorktreeSetup.FILE), setupFile, StandardCharsets.UTF_8);
        git(project, "add", ".gitignore", AdeWorktreeSetup.FILE);
        git(project, "commit", "-q", "-m", "first");
        Files.writeString(project.resolve(".env"), "SECRET=1\n", StandardCharsets.UTF_8);
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            shared.getTrustStore().trust(project);
        });
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> {
                    AdeController ade = fx.ade();
                    return ade != null
                            && ade.isBuilt()
                            && ade.content() instanceof AdeSessions s
                            && s.catalog() != null;
                }),
                "the ADE window built and its session list read");
        return FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    /** Starts a session in a new worktree named {@code name} with {@code prompt}; its record once its answer came. */
    private SessionRecord start(AdeSessions sessions, String prompt, String name, String answer) throws Exception {
        String before = FxTestSupport.callOnFx(sessions::shownId);
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders -> Optional.of(
                    new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, prompt, true, name));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        Await.until(
                () -> onFx(() -> {
                    String shown = sessions.shownId();
                    return shown != null && !shown.equals(before);
                }),
                "the session started");
        String id = FxTestSupport.callOnFx(sessions::shownId);
        Await.until(() -> onFx(() -> text(sessions, id).contains(answer)), "the agent answered with " + answer);
        return FxTestSupport.callOnFx(() -> sessions.catalog().find(id).orElseThrow());
    }

    /** The session's transcript, one event a line. FX thread. */
    private static String text(AdeSessions sessions, String id) {
        AdeChat chat = sessions.chat(id);
        if (chat == null) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        for (TranscriptEvent e : chat.transcript().entries()) {
            out.append(
                            switch (e) {
                                case TranscriptEvent.Line l -> "LINE " + l.text();
                                case TranscriptEvent.Failure f -> "FAILURE " + f.message();
                                case TranscriptEvent.UserPrompt p -> "PROMPT " + p.text();
                                case TranscriptEvent.AgentText t -> "AGENT " + t.text();
                                default -> e.getClass().getSimpleName();
                            })
                    .append('\n');
        }
        return out.toString();
    }

    @Test
    void setupRunsBeforeTheFirstTurnAndIsAskedAboutOncePerVersionOfTheFile() throws Exception {
        AdeSessions sessions = openAde("""
                {
                  "setup": "echo ran> setup-ran.txt",
                  "copy": ".env",
                  "ports": "47100-47109"
                }
                """);
        List<Confirm.Question> asked = new ArrayList<>();
        Confirm.answerWith(q -> {
            asked.add(q);
            return true;
        });

        SessionRecord first = start(sessions, "Port #env EDITORA_PORT", "one", "ENV[[471");
        Path tree = Path.of(first.worktreeFolder());
        assertEquals(1, asked.size(), "a file never approved is asked about");
        assertTrue(
                asked.getFirst().message().contains("echo ran> setup-ran.txt"),
                asked.getFirst().message());
        assertTrue(Files.isRegularFile(tree.resolve("setup-ran.txt")), "setup ran in the worktree");
        assertEquals("SECRET=1\n", Files.readString(tree.resolve(".env")), "the ignored file was copied in");
        String shown = FxTestSupport.callOnFx(() -> text(sessions, first.id()));
        String doneLine = com.editora.i18n.Messages.tr("ade.setup.done", 1);
        int done = shown.indexOf("LINE " + doneLine.substring(0, doneLine.indexOf('1')));
        int prompt = shown.indexOf("PROMPT Port");
        assertTrue(done >= 0 && prompt > done, "the step ended before the first prompt went:\n" + shown);
        String port = shown.substring(shown.indexOf("ENV[[") + 5, shown.indexOf("]]", shown.indexOf("ENV[[")));
        assertEquals(String.valueOf(AdeWorktreeSetup.PORTS.leased(tree)), port, "the agent sees its session's port");
        assertNotNull(FxTestSupport.callOnFx(() -> fx.shared.getTrustStore().approvedWorktreeSetup(project)));

        SessionRecord second = start(sessions, "Again #env EDITORA_PORT", "two", "ENV[[471");
        assertEquals(1, asked.size(), "the same file is not asked about again");
        String secondPort = FxTestSupport.callOnFx(() -> text(sessions, second.id()));
        assertFalse(secondPort.contains("ENV[[" + port + "]]"), "two live sessions never share a port");
        assertTrue(Files.isRegularFile(Path.of(second.worktreeFolder()).resolve("setup-ran.txt")));

        Files.writeString(
                project.resolve(AdeWorktreeSetup.FILE),
                "{\"setup\": \"echo changed> changed.txt\"}",
                StandardCharsets.UTF_8);
        Confirm.answerWith(q -> {
            asked.add(q);
            return false;
        });
        SessionRecord third = start(sessions, "Third #echo", "three", "PROMPT[[");
        assertEquals(2, asked.size(), "a changed file is asked about again");
        assertTrue(
                asked.getLast().message().contains("echo changed> changed.txt"),
                asked.getLast().message());
        assertFalse(Files.exists(Path.of(third.worktreeFolder()).resolve("changed.txt")), "No runs nothing");
        assertTrue(
                FxTestSupport.callOnFx(() -> text(sessions, third.id()))
                        .contains(com.editora.i18n.Messages.tr("ade.setup.declined", AdeWorktreeSetup.FILE)),
                "the session says why setup did not run");
    }

    @Test
    void aSetupThatFailsStillStartsTheSessionWithTheFailureShown() throws Exception {
        AdeSessions sessions = openAde("{\"setup\": \"exit 3\"}");
        Confirm.answerWith(q -> true);
        SessionRecord r = start(sessions, "Go #echo", "failing", "PROMPT[[");
        String shown = FxTestSupport.callOnFx(() -> text(sessions, r.id()));
        int failure = shown.indexOf("FAILURE");
        assertTrue(failure >= 0, shown);
        assertTrue(shown.substring(failure).lines().findFirst().orElse("").contains("3"), shown);
        assertTrue(shown.indexOf("PROMPT Go") > failure, "the first prompt went after the failure:\n" + shown);
    }

    private static String git(Path dir, String... args) throws Exception {
        List<String> command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command)
                .directory(dir.toFile())
                .redirectErrorStream(true)
                .start();
        String out = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (process.waitFor() != 0) {
            throw new AssertionError("git " + String.join(" ", args) + " failed: " + out);
        }
        return out;
    }
}
