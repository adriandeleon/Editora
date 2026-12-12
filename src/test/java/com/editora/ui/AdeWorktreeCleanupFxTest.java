package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

import javafx.application.Platform;
import javafx.stage.Window;

import com.editora.config.SharedConfig;
import com.editora.process.ProcessRunner;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Clean Up Worktrees… itself (G15 of docs/ade-ccd-gaps-2026-12-11.md), against real worktrees: the rows fill in off
 * the FX thread, the ones with nothing to lose and no session in use are ticked, a pinned or running session's cannot
 * be, the footer adds up the sizes; Remove asks first for work, takes the ticked ones one by one through the snapshot,
 * and Cancel stops after the one under way.
 */
@Tag("fx")
class AdeWorktreeCleanupFxTest {

    @TempDir
    Path dir;

    private final List<String> said = new CopyOnWriteArrayList<>();
    private final List<SessionRecord> changed = new CopyOnWriteArrayList<>();
    private final List<Boolean> gitOnFx = new CopyOnWriteArrayList<>();

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() {
        Confirm.answerWith(null);
    }

    private Path repo() throws Exception {
        Path repo = Files.createDirectories(dir.resolve("repo"));
        git(repo, "init", "-q", "-b", "main");
        git(repo, "config", "core.autocrlf", "false");
        git(repo, "config", "user.email", "editora-test@example.invalid");
        git(repo, "config", "user.name", "Editora Test");
        git(repo, "config", "commit.gpgsign", "false");
        Files.writeString(repo.resolve("a.txt"), "a\n", StandardCharsets.UTF_8);
        git(repo, "add", "a.txt");
        git(repo, "commit", "-q", "-m", "first");
        return repo;
    }

    private static SessionRecord session(Path repo, String name, long updated) {
        AdeWorktrees.Made made =
                AdeWorktrees.create(AdeWorktrees.SYSTEM, repo, name, name, null).made();
        assertNotNull(made, name);
        return SessionRecord.create("claude", repo.toString(), name, updated)
                .withWorktree(made.folder().toString(), made.branch(), made.base());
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

    private AdeWorktreeFlow flow() {
        SharedConfig shared = new SharedConfig(dir.resolve("config"), false);
        AdeWorktreeFlow flow = new AdeWorktreeFlow(shared, this::echo, () -> (Window) null, folder -> {});
        flow.git = new AdeWorktrees.Git() {
            @Override
            public ProcessRunner.Result run(Path d, boolean slow, Map<String, String> env, String... args) {
                gitOnFx.add(Platform.isFxApplicationThread());
                return AdeWorktrees.SYSTEM.run(d, slow, env, args);
            }
        };
        return flow;
    }

    private AdeWindow.Echo echo() {
        return new AdeWindow.Echo() {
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
    }

    private AdeWorktreeCleanupDialog.Host host(List<SessionRecord> records, Set<String> live) {
        return new AdeWorktreeCleanupDialog.Host() {
            @Override
            public List<SessionRecord> records() {
                return records;
            }

            @Override
            public List<Path> roots() {
                return List.of();
            }

            @Override
            public Set<String> live() {
                return live;
            }

            @Override
            public void changed(SessionRecord now) {
                changed.add(now);
            }

            @Override
            public AdeWindow.Echo echo() {
                return AdeWorktreeCleanupFxTest.this.echo();
            }

            @Override
            public @Nullable Window window() {
                return null;
            }
        };
    }

    private static boolean onFx(java.util.concurrent.Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    /** The row on {@code branch}. FX thread. */
    private static AdeWorktreeCleanupDialog.Row row(AdeWorktreeCleanupDialog list, String branch) {
        return list.rows().stream()
                .filter(r -> branch.equals(r.found.branch()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no row " + branch));
    }

    /** Opens the list over {@code records} and waits until every row is read and measured. */
    private AdeWorktreeCleanupDialog open(AdeWorktreeFlow flow, List<SessionRecord> records, Set<String> live, int rows)
            throws Exception {
        AtomicReference<AdeWorktreeCleanupDialog> made = new AtomicReference<>();
        FxTestSupport.runOnFx(() -> made.set(new AdeWorktreeCleanupDialog(host(records, live), flow)));
        AdeWorktreeCleanupDialog list = made.get();
        Await.until(
                () -> onFx(() -> list.rows().size() == rows
                        && list.rows().stream().allMatch(r -> r.read != null && r.size >= 0)),
                "every row read and measured");
        return list;
    }

    @Test
    void theRowsFillInOffFxTickWhatHasNothingToLoseAndNeverAPinnedOrRunningSessions() throws Exception {
        Path repo = repo();
        SessionRecord archived = session(repo, "archived", 1).withArchived(true);
        SessionRecord dirty = session(repo, "dirty", 2).withArchived(true);
        Files.writeString(Path.of(dirty.worktreeFolder()).resolve("a.txt"), "edited\n");
        SessionRecord pinned = session(repo, "pinned", 3).withPinned(true).withArchived(true);
        SessionRecord running = session(repo, "running", 4).withArchived(true);
        SessionRecord active = session(repo, "active", 5);
        SessionRecord deleted = session(repo, "deleted", 6); // not in the catalog any more
        // An ignored big file: it counts in the size, not as uncommitted work.
        Files.writeString(repo.resolve(".git/info/exclude"), "*.bin\n");
        Files.write(Path.of(archived.worktreeFolder()).resolve("big.bin"), new byte[100_000]);

        AdeWorktreeCleanupDialog list =
                open(flow(), List.of(archived, dirty, pinned, running, active), Set.of(running.id()), 6);
        assertFalse(gitOnFx.isEmpty());
        assertFalse(gitOnFx.contains(true), "no git on the FX thread");
        assertNotNull(deleted);

        FxTestSupport.runOnFx(() -> {
            List<String> ticked =
                    list.ticked().stream().map(r -> r.found.branch()).sorted().toList();
            assertEquals(List.of("agent/archived", "agent/deleted"), ticked, "archived or gone, nothing to lose");
        });
        FxTestSupport.runOnFx(() -> {
            AdeWorktreeCleanupDialog.Row d = row(list, "agent/dirty");
            AdeWorktreeCleanupDialog.Row p = row(list, "agent/pinned");
            AdeWorktreeCleanupDialog.Row run = row(list, "agent/running");
            AdeWorktreeCleanupDialog.Row none = row(list, "agent/deleted");
            assertTrue(d.tickable() && d.holdsWork(), "work is listed, tickable, never ticked for you");
            assertEquals(AdeWorktreeFlow.holds(d.read.state()), d.holdsText(), "and says what would go");
            assertEquals(tr("ade.cleanup.noSession"), none.sessionText());
            assertEquals(tr("ade.cleanup.nothingToLose"), none.holdsText());
            assertEquals(AdeWorktreeCleanup.Blocked.PINNED, p.blocked);
            assertEquals(AdeWorktreeCleanup.Blocked.RUNNING, run.blocked);
            assertEquals(AdeWorktreeCleanup.Session.RUNNING, run.session);
            list.setTicked(p, true);
            assertFalse(p.ticked.get(), "a pinned session's worktree cannot be ticked");
            assertTrue(AdeWorktreeCleanupDialog.said(p).endsWith(AdeWorktreeCleanup.Blocked.PINNED.reason()));
            list.setTicked(d, true);
            assertTrue(AdeWorktreeCleanupDialog.said(d).endsWith(tr("ade.cleanup.ticked")));

            long total = list.rows().stream().mapToLong(r -> r.size).sum();
            assertTrue(total > 100_000, "the big file counts");
            assertTrue(
                    list.footerText().startsWith(tr("ade.cleanup.total", 6, AdeWorktreeCleanup.bytes(total))),
                    list.footerText());
            long ticked = list.ticked().stream().mapToLong(r -> r.size).sum();
            assertTrue(
                    list.footerText().contains(tr("ade.cleanup.tickedTotal", 3, AdeWorktreeCleanup.bytes(ticked))),
                    list.footerText());
            assertFalse(list.footerText().contains(tr("ade.cleanup.measuring")), "every size is in");
        });

        // Ticked work asks first, naming it; No removes nothing.
        List<Confirm.Question> asked = new CopyOnWriteArrayList<>();
        Confirm.answerWith(q -> {
            asked.add(q);
            return false;
        });
        FxTestSupport.runOnFx(() -> assertFalse(list.remove(), "No: nothing starts"));
        assertEquals(1, asked.size());
        assertTrue(asked.get(0).message().contains("agent/dirty"), asked.get(0).message());
        assertTrue(Files.isDirectory(Path.of(dirty.worktreeFolder())));
        assertTrue(Files.isDirectory(Path.of(archived.worktreeFolder())));
    }

    @Test
    void removeTakesTheTickedOnesOneByOneThroughTheirSnapshot() throws Exception {
        Path repo = repo();
        SessionRecord archived = session(repo, "archived", 1).withArchived(true);
        SessionRecord deleted = session(repo, "deleted", 2);
        Path own = Path.of(deleted.worktreeFolder());
        Files.writeString(own.resolve("b.txt"), "b\n");
        git(own, "add", "b.txt");
        git(own, "commit", "-q", "-m", "its own");
        AdeWorktreeFlow flow = flow();
        AdeWorktreeCleanupDialog list = open(flow, List.of(archived), Set.of(), 2);
        List<String> progress = new CopyOnWriteArrayList<>();
        List<Confirm.Question> asked = new CopyOnWriteArrayList<>();
        Confirm.answerWith(q -> {
            asked.add(q);
            return true;
        });
        FxTestSupport.runOnFx(() -> {
            assertEquals(1, list.ticked().size(), "the one with its own commit is not ticked for you");
            list.setTicked(row(list, "agent/deleted"), true);
            assertTrue(list.remove());
            assertTrue(list.removing());
            progress.add(list.progressText());
        });
        assertEquals(1, asked.size(), "its own commit is work: asked first");
        Await.until(() -> onFx(() -> !list.removing()), "the removal finished");
        FxTestSupport.runOnFx(() -> {
            assertEquals(2, list.removedCount());
            assertEquals(tr("ade.cleanup.done", 2, 2), list.progressText());
            assertTrue(list.rows().isEmpty(), "removed rows leave the list");
        });
        assertEquals(List.of(tr("ade.cleanup.removing", 1, 2, "agent/archived")), progress, "one by one, with a line");
        assertFalse(Files.exists(Path.of(archived.worktreeFolder())));
        assertFalse(Files.exists(own));
        assertEquals(1, changed.size(), "the archived session's record drops its worktree");
        assertNull(changed.get(0).worktreeFolder());
        assertNotNull(changed.get(0).worktreeSnapshot(), "kept in a snapshot first");
        assertTrue(
                git(repo, "branch", "--list", "agent/deleted").contains("agent/deleted"),
                "a branch with commits of its own is kept");
        assertTrue(
                said.stream()
                        .anyMatch(s -> s.contains(
                                tr("ade.worktree.snapshotKept", "\u0000").split("\u0000")[0])),
                "a worktree with no session names its snapshot ref: " + said);
    }

    @Test
    void cancelDuringARemovalStopsAfterTheOneUnderWay() throws Exception {
        Path repo = repo();
        List<SessionRecord> records = List.of(
                session(repo, "one", 1).withArchived(true),
                session(repo, "two", 2).withArchived(true),
                session(repo, "three", 3).withArchived(true));
        AdeWorktreeFlow flow = flow();
        AdeWorktreeCleanupDialog list = open(flow, records, Set.of(), 3);
        flow.beforeRemoval = (record, state) -> FxTestSupport.runOnFx(() -> assertFalse(list.cancel(), "stays open"));
        FxTestSupport.runOnFx(() -> {
            assertEquals(3, list.ticked().size());
            assertTrue(list.remove());
        });
        Await.until(() -> onFx(() -> !list.removing()), "the removal stopped");
        FxTestSupport.runOnFx(() -> {
            assertEquals(1, list.removedCount(), "the one under way went, no other");
            assertEquals(tr("ade.cleanup.stopped", 1, 3), list.progressText());
            assertEquals(2, list.rows().size());
        });
        assertTrue(said.contains("say:" + tr("ade.cleanup.stopped", 1, 3)));
        long left = records.stream()
                .filter(r -> Files.isDirectory(Path.of(r.worktreeFolder())))
                .count();
        assertEquals(2, left);
        FxTestSupport.runOnFx(() -> assertTrue(list.cancel(), "not removing: Cancel closes, the reading stops"));
        assertTrue(list.cancelled.get());
    }

    @Test
    void theDialogsButtonsFollowTheTicksAndCancelDuringARemovalStopsAfterTheOneUnderWay() throws Exception {
        Path repo = repo();
        List<SessionRecord> records = List.of(
                session(repo, "one", 1).withArchived(true),
                session(repo, "two", 2).withArchived(true));
        AdeWorktreeFlow flow = flow();
        AdeWorktreeCleanupDialog list = open(flow, records, Set.of(), 2);
        FxTestSupport.runOnFx(() -> {
            // Laid out once in a scene of its own, so the table makes its cells.
            javafx.scene.Scene scene = new javafx.scene.Scene(list.content(), 1000, 500);
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            List<String> said = new ArrayList<>();
            for (javafx.scene.Node n : list.table().lookupAll(".table-row-cell")) {
                if (n instanceof javafx.scene.control.TableRow<?> row && row.getItem() != null) {
                    said.add(String.valueOf(row.getAccessibleText()));
                }
            }
            assertEquals(2, said.size(), "each row speaks its columns");
            assertTrue(said.get(0).endsWith(tr("ade.cleanup.ticked")), said.get(0));
            assertEquals(2, list.table().lookupAll(".check-box").size(), "a tick per row");
            scene.setRoot(new javafx.scene.layout.Pane());

            javafx.scene.control.Dialog<javafx.scene.control.ButtonType> dialog =
                    AdeWorktreeCleanupDialog.dialogFor(list);
            var types = dialog.getDialogPane().getButtonTypes();
            javafx.scene.control.Button act =
                    (javafx.scene.control.Button) dialog.getDialogPane().lookupButton(types.get(0));
            javafx.scene.control.Button cancel =
                    (javafx.scene.control.Button) dialog.getDialogPane().lookupButton(types.get(1));
            assertEquals(tr("ade.cleanup.removeCount", 2), act.getText());
            assertTrue(cancel.isDefaultButton(), "Cancel is the default");
            assertFalse(act.isDefaultButton());

            // Space ticks and unticks the selected row.
            list.table().getSelectionModel().select(0);
            javafx.event.Event.fireEvent(
                    list.table(),
                    new javafx.scene.input.KeyEvent(
                            javafx.scene.input.KeyEvent.KEY_PRESSED,
                            " ",
                            " ",
                            javafx.scene.input.KeyCode.SPACE,
                            false,
                            false,
                            false,
                            false));
            assertEquals(tr("ade.cleanup.removeCount", 1), act.getText());
            list.setTicked(list.rows().get(1), false);
            assertEquals(tr("ade.cleanup.remove"), act.getText());
            assertTrue(act.isDisable(), "nothing ticked: nothing to remove");
            list.setTicked(list.rows().get(0), true);
            list.setTicked(list.rows().get(1), true);

            act.fire();
            assertTrue(list.removing(), "Remove started, the dialog kept open");
            assertTrue(act.isDisable());
            cancel.fire();
            assertEquals(tr("ade.cleanup.stopAsked"), list.progressText(), "Cancel says it stops after this one");
        });
        Await.until(() -> onFx(() -> !list.removing()), "the removal stopped");
        FxTestSupport.runOnFx(() -> assertEquals(1, list.removedCount()));
    }

    @Test
    void showingTheDialogAndClosingItStopsTheReading() throws Exception {
        Path repo = repo();
        SessionRecord one = session(repo, "one", 1).withArchived(true);
        AtomicReference<AdeWorktreeCleanupDialog> shown = new AtomicReference<>();
        Dialogs.answerWith(asked -> null); // closed with no answer
        try {
            FxTestSupport.runOnFx(() -> shown.set(AdeWorktreeCleanupDialog.show(host(List.of(one), Set.of()), flow())));
            Await.until(() -> shown.get().cancelled.get(), "closing the dialog cancels the reading");
        } finally {
            Dialogs.answerWith(null);
        }
    }
}
