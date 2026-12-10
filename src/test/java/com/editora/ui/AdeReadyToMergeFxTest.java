package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import com.editora.perf.OffFx;
import com.editora.process.ProcessRunner;
import com.editora.session.SessionRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * "Ready to merge" (decision 8, docs/ade-plan.md): a done chat on a worktree branch with commits its base does not
 * have. Git is asked off the FX thread (run in place here), once per state of a chat, and again only when the record
 * changes or the window comes back after {@link AdeReadyToMerge#REFRESH_MILLIS}.
 */
@Tag("fx") // the answer lands on the FX thread
class AdeReadyToMergeFxTest {

    @TempDir
    Path dir;

    private final AtomicInteger asked = new AtomicInteger();
    private volatile String count = "2";

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @BeforeEach
    void inPlace() {
        OffFx.runnerForTest((name, task) -> task.run());
    }

    @AfterEach
    void restore() {
        OffFx.runnerForTest(null);
    }

    private AdeWorktrees.Git git() {
        return (at, slow, env, args) -> {
            asked.incrementAndGet();
            assertEquals(List.of("rev-list", "--count", "agent/a", "--not", "main"), List.of(args));
            return new ProcessRunner.Result(0, count + "\n", "", false, false);
        };
    }

    private SessionRecord done() throws Exception {
        Path tree = Files.createDirectories(dir.resolve("tree"));
        return SessionRecord.create("claude", "/src/alpha", "t", 1_000)
                .withStatus(SessionRecord.Status.DONE)
                .withWorktree(tree.toString(), "agent/a", "main");
    }

    @Test
    void aDoneChatWithUnmergedCommitsIsReadyAndAskedOncePerState() throws Exception {
        SessionRecord chat = done();
        List<Set<String>> heard = new ArrayList<>();
        AtomicLong now = new AtomicLong(1_000_000);
        FxTestSupport.runOnFx(() -> {
            AdeReadyToMerge ready = new AdeReadyToMerge(heard::add);
            ready.git = git();
            ready.clock = now::get;
            ready.update(List.of(chat));
            assertEquals(Set.of(chat.id()), ready.ready());
            ready.update(List.of(chat)); // the same state: git is not asked again
            assertEquals(1, asked.get());

            // A new turn ends (the record changes) after a merge emptied the branch: asked again, no longer ready.
            count = "0";
            ready.update(List.of(chat.withUpdatedAt(2_000)));
            assertEquals(2, asked.get());
            assertEquals(Set.of(), ready.ready());

            // Working again: not a candidate, nothing asked.
            ready.update(List.of(chat.withStatus(SessionRecord.Status.WORKING)));
            assertEquals(2, asked.get());

            // Back in front: asked again, but not twice within the refresh time.
            count = "3";
            ready.update(List.of(chat.withUpdatedAt(3_000)));
            assertEquals(3, asked.get());
            now.addAndGet(AdeReadyToMerge.REFRESH_MILLIS + 1);
            ready.refresh();
            assertEquals(4, asked.get());
            ready.refresh();
            assertEquals(4, asked.get(), "too soon");
            assertEquals(List.of(Set.of(chat.id()), Set.of(), Set.of(chat.id())), heard);
            ready.dispose();
        });
    }

    /**
     * Merge rehearsal 2026-12-09 (#2204 × #2206), lost in the master merge and found again in the Linux re-check
     * 2026-12-10 (N1): a branch squashed or cherry-picked into its base from the session header still has commits the
     * base lacks as such, so it stayed "Ready to merge". The commit that went back is left out of the count; a commit
     * after it makes the chat ready again.
     */
    @Test
    void aBranchThatWentBackIsReadyOnlyWithCommitsAfterIt() throws Exception {
        SessionRecord chat = done().withMerged(SessionRecord.WayBack.SQUASH, "0123abcd");
        List<List<String>> argvs = new ArrayList<>();
        AtomicInteger after = new AtomicInteger();
        FxTestSupport.runOnFx(() -> {
            AdeReadyToMerge ready = new AdeReadyToMerge(ids -> {});
            ready.git = (at, slow, env, args) -> {
                argvs.add(List.of(args));
                // git would say 2 for the base alone (the squashed commits); past the squashed head, only later ones.
                return new ProcessRunner.Result(
                        0, List.of(args).contains("0123abcd") ? after.get() + "\n" : "2\n", "", false, false);
            };
            ready.update(List.of(chat));
            assertEquals(Set.of(), ready.ready(), "squashed into its base: not ready to merge");
            assertEquals(List.of(List.of("rev-list", "--count", "agent/a", "--not", "main", "0123abcd")), argvs);

            // The agent commits again after the squash: ready again.
            after.set(1);
            ready.update(List.of(chat.withUpdatedAt(2_000)));
            assertEquals(Set.of(chat.id()), ready.ready(), "a commit after the squashed head");
            ready.dispose();
        });
    }

    @Test
    void onlyADoneWorktreeChatWithABaseCanBeReady() throws Exception {
        SessionRecord chat = done();
        assertTrue(AdeReadyToMerge.keyOf(chat) != null);
        assertNull(AdeReadyToMerge.keyOf(chat.withStatus(SessionRecord.Status.IDLE)));
        assertNull(AdeReadyToMerge.keyOf(chat.withArchived(true)));
        assertNull(AdeReadyToMerge.keyOf(chat.withWorktree(null, null, null)));
        assertNull(AdeReadyToMerge.keyOf(chat.withWorktree(chat.worktreeFolder(), "agent/a", null)));
    }

    @Test
    void gitThatCannotSayIsNotReady() throws Exception {
        SessionRecord chat = done();
        FxTestSupport.runOnFx(() -> {
            AdeReadyToMerge ready = new AdeReadyToMerge(ids -> {});
            ready.git = (at, slow, env, args) -> new ProcessRunner.Result(128, "", "bad revision", false, false);
            ready.update(List.of(chat));
            assertEquals(Set.of(), ready.ready());
        });
    }
}
