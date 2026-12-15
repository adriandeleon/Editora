package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Edit and rerun and Fork from here (H10, docs/ade-transcript.md) in an ADE window, with the fake ACP agent (it copies
 * no conversation, so both carry the earlier turns as a note): a fork works in a worktree of its own holding the files
 * its turn left, and its first prompt carries the parent's conversation; an edited prompt is rerun in one step.
 */
@Tag("fx")
class AdeForkAtFxTest {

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

    /** A trusted Git project with one commit, and the ADE open on it. */
    private AdeSessions openAde() throws Exception {
        project = Files.createDirectories(dir.resolve("project"));
        git(project, "init", "-q", "-b", "main");
        git(project, "config", "core.autocrlf", "false");
        git(project, "config", "user.email", "editora-test@example.invalid");
        git(project, "config", "user.name", "Editora Test");
        git(project, "config", "commit.gpgsign", "false");
        Files.writeString(project.resolve("a.txt"), "a\n", StandardCharsets.UTF_8);
        git(project, "add", "a.txt");
        git(project, "commit", "-q", "-m", "first");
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
                () -> onFx(() -> fx.ade() != null
                        && fx.ade().isBuilt()
                        && fx.ade().content() instanceof AdeSessions s
                        && s.catalog() != null),
                "the ADE window built");
        return FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean holds(Path file, String text) {
        try {
            return Files.readString(file, StandardCharsets.UTF_8).equals(text);
        } catch (Exception e) {
            return false;
        }
    }

    private static void awaitDone(AdeSessions sessions, String id, int turns) throws InterruptedException {
        Await.until(
                () -> onFx(() -> {
                    SessionCatalog catalog = sessions.catalog();
                    AdeChat chat = sessions.chat(id);
                    return catalog != null
                            && chat != null
                            && catalog.find(id).orElseThrow().status() == SessionRecord.Status.DONE
                            && chat.transcript().turn() == turns
                            && !chat.transcript().busy();
                }),
                "turn " + turns + " done");
    }

    /** A chat in the project folder whose first turn wrote {@code file}; its id once that turn ended. */
    private String chatThatWrote(AdeSessions sessions, Path file) throws Exception {
        String first = "#write " + file;
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders -> Optional.of(
                    new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, first, false, ""));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        Await.until(() -> holds(file, "written by the agent\n"), "turn 1 wrote the file");
        String id = FxTestSupport.callOnFx(sessions::shownId);
        awaitDone(sessions, id, 1);
        // The turn's end checkpoint is a git snapshot on the chat's own thread, queued as the turn ends: written only
        // now, a file edited "after the turn" was in it on a slow runner (CI, shard 3, three runs out of three), and
        // the fork restored the edit instead of what the turn wrote.
        AdeTurnCheckpoints checkpoints = FxTestSupport.callOnFx(() -> {
            AdeChat chat = sessions.chat(id);
            return chat == null || chat.place == null ? null : chat.place.turnCheckpoints();
        });
        assertNotNull(checkpoints, "the chat keeps turn checkpoints");
        checkpoints.settled().get(30, TimeUnit.SECONDS);
        return id;
    }

    private static List<String> lines(AdeChat chat) {
        return chat.transcript().entries().stream()
                .filter(e -> e instanceof TranscriptEvent.Line)
                .map(e -> ((TranscriptEvent.Line) e).text())
                .toList();
    }

    private static String replies(AdeChat chat) {
        StringBuilder out = new StringBuilder();
        for (TranscriptEvent e : chat.transcript().entries()) {
            if (e instanceof TranscriptEvent.AgentText t) {
                out.append(t.text());
            }
        }
        return out.toString();
    }

    @Test
    void aForkWorksInItsOwnWorktreeWithTheTurnsFilesAndItsFirstPromptCarriesTheConversation() throws Exception {
        AdeSessions sessions = openAde();
        Path b = project.resolve("b.txt");
        String parentId = chatThatWrote(sessions, b);
        Files.writeString(b, "edited after the turn\n", StandardCharsets.UTF_8); // not the fork's

        FxTestSupport.runOnFx(() -> {
            AdeTranscript.Steering steering = sessions.shownTranscript().steering();
            assertNotNull(steering);
            assertTrue(steering.canFork(1));
            steering.fork(1);
        });
        Await.until(
                () -> onFx(() -> {
                    String shown = sessions.shownId();
                    return shown != null && !shown.equals(parentId);
                }),
                "the fork started and is shown");
        String forkId = FxTestSupport.callOnFx(sessions::shownId);
        SessionRecord fork =
                FxTestSupport.callOnFx(() -> sessions.catalog().find(forkId).orElseThrow());
        assertNotNull(fork.worktreeFolder(), "a worktree of its own");
        Path tree = Path.of(fork.worktreeFolder());
        Await.until(
                () -> onFx(() -> lines(sessions.chat(forkId)).contains(tr("ade.fork.files"))),
                "the turn's files are in the worktree");
        assertEquals("written by the agent\n", Files.readString(tree.resolve("b.txt"), StandardCharsets.UTF_8));
        assertEquals("edited after the turn\n", Files.readString(b, StandardCharsets.UTF_8), "the parent's are left");
        FxTestSupport.runOnFx(() -> {
            List<String> said = lines(sessions.chat(forkId));
            assertTrue(said.contains(tr("ade.fork.noteLine")), "the fake agent copies none: a note: " + said);
        });

        FxTestSupport.runOnFx(() -> sessions.send("carry on #echo"));
        awaitDone(sessions, forkId, 1);
        String echoed = FxTestSupport.callOnFx(() -> replies(sessions.chat(forkId)));
        assertTrue(echoed.contains("&lt;user&gt;#write " + b) || echoed.contains("<user>#write " + b), echoed);
        assertTrue(echoed.contains("carry on #echo"), echoed);
    }

    @Test
    void editAndRerunPutsTheFilesBackAndSendsTheEditedPromptInOneStep() throws Exception {
        AdeSessions sessions = openAde();
        Path b = project.resolve("b.txt");
        Files.writeString(b, "b before\n", StandardCharsets.UTF_8);
        String id = chatThatWrote(sessions, b);
        List<Confirm.Question> asked = new ArrayList<>();
        Confirm.answerWith(q -> {
            asked.add(q);
            return true;
        });

        FxTestSupport.runOnFx(() -> {
            AdeTranscript.Steering steering = sessions.shownTranscript().steering();
            assertNotNull(steering);
            assertEquals(tr("ade.rerun.hint.note"), steering.rerunHint(), "an ACP agent keeps its conversation");
            steering.rerun(1, "instead #echo");
        });
        awaitDone(sessions, id, 2);
        assertEquals("b before\n", Files.readString(b, StandardCharsets.UTF_8), "turn 1's write is put back");
        assertEquals(1, asked.size(), "the files were listed once; no scope question");
        assertEquals(tr("ade.rerun.action"), asked.getFirst().action());
        String echoed = FxTestSupport.callOnFx(() -> replies(sessions.chat(id)));
        assertTrue(echoed.contains("instead #echo"), echoed);
        assertTrue(echoed.contains(tr("ade.rewind.agent.turn", 1)), "the agent is told what was put back: " + echoed);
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
