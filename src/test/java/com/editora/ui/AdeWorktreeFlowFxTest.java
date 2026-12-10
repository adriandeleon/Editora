package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import javafx.stage.Window;

import com.editora.ade.AdeController;
import com.editora.config.SharedConfig;
import com.editora.session.SessionRecord;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link AdeWorktreeFlow#makeRoom} on its own, against real worktrees (ADE full review 2026-12-10, W4): a worktree an
 * IDE window is open on is not offered, the question names the worktrees that hold work, and a session whose chat came
 * back while the question was up keeps its worktree.
 */
@Tag("fx")
class AdeWorktreeFlowFxTest {

    @TempDir
    Path dir;

    private final List<String> said = new CopyOnWriteArrayList<>();
    private final List<Confirm.Question> asked = new CopyOnWriteArrayList<>();

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() {
        Confirm.answerWith(null);
    }

    private AdeWorktreeFlow flow() {
        AdeController.Echo echo = new AdeController.Echo() {
            @Override
            public void say(@Nullable String text) {
                said.add("say:" + text);
            }

            @Override
            public void sayWithAction(String text, String action, Runnable run) {
                said.add("say:" + text);
            }

            @Override
            public void error(String text) {
                said.add("error:" + text);
            }
        };
        SharedConfig shared = new SharedConfig(dir.resolve("config"), false);
        return new AdeWorktreeFlow(shared, () -> echo, () -> (Window) null, folder -> {});
    }

    /** A repository with one commit, and a session worktree of it named {@code name}. */
    private SessionRecord session(Path repo, String name, long updated) {
        AdeWorktrees.Made made =
                AdeWorktrees.create(AdeWorktrees.SYSTEM, repo, name, name, null).made();
        assertTrue(made != null, name);
        return SessionRecord.create("claude", repo.toString(), name, updated)
                .withWorktree(made.folder().toString(), made.branch(), made.base());
    }

    private Path repo() throws Exception {
        Path repo = Files.createDirectories(dir.resolve("repo"));
        git(repo, "init", "-q", "-b", "main");
        git(repo, "config", "user.email", "editora-test@example.invalid");
        git(repo, "config", "user.name", "Editora Test");
        git(repo, "config", "commit.gpgsign", "false");
        Files.writeString(repo.resolve("a.txt"), "a\n", StandardCharsets.UTF_8);
        git(repo, "add", "a.txt");
        git(repo, "commit", "-q", "-m", "first");
        return repo;
    }

    @Test
    void theCapSkipsAnIdeWindowsWorktreeNamesWorkAndChecksAgainAfterTheQuestion() throws Exception {
        Path repo = repo();
        SessionRecord inIde = session(repo, "in-ide", 1);
        SessionRecord working = session(repo, "working", 2);
        SessionRecord comesBack = session(repo, "comes-back", 3);
        Files.writeString(Path.of(working.worktreeFolder()).resolve("a.txt"), "edited\n");
        Set<String> back = java.util.concurrent.ConcurrentHashMap.newKeySet();
        AdeWorktreeFlow flow = flow();
        flow.uses = new AdeWorktreeFlow.Uses() {
            @Override
            public boolean back(SessionRecord record, Path folder) {
                return back.contains(record.id());
            }

            @Override
            public boolean ideWindowOn(Path folder) {
                return folder.equals(Path.of(inIde.worktreeFolder()));
            }
        };
        Confirm.answerWith(q -> {
            asked.add(q);
            back.add(comesBack.id()); // opened again while the question was up
            return true;
        });
        List<SessionRecord> changed = new CopyOnWriteArrayList<>();
        List<String> then = new CopyOnWriteArrayList<>();
        AdeWorktreeCap.Over over = new AdeWorktreeCap.Over(18, List.of(inIde, working, comesBack));
        FxTestSupport.runOnFx(() -> flow.makeRoom(over, changed::add, () -> then.add("then")));
        Await.until(() -> !then.isEmpty(), "the cap went on");

        assertEquals(1, asked.size());
        String message = asked.get(0).message();
        assertFalse(message.contains("agent/in-ide"), "an IDE window is open on it: not offered: " + message);
        assertTrue(
                message.contains("agent/working) — " + tr("ade.worktree.cap.holdsUncommitted", 1)),
                "names the work it holds: " + message);
        assertEquals(
                List.of(working.id()), changed.stream().map(SessionRecord::id).toList(), "only that one");
        assertTrue(Files.isDirectory(Path.of(comesBack.worktreeFolder())), "came back: kept");
        assertTrue(Files.isDirectory(Path.of(inIde.worktreeFolder())), "an IDE window's: kept");
        assertFalse(Files.exists(Path.of(working.worktreeFolder())), "removed, into its snapshot");
        assertTrue(said.contains("say:" + tr("ade.worktree.cap.removed", 1)), said.toString());
        FxTestSupport.runOnFx(() -> assertFalse(flow.working(working.id()), "free again"));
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
