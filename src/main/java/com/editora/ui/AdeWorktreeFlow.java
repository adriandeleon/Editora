package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javafx.stage.Window;

import com.editora.ade.AdeController;
import com.editora.config.SharedConfig;
import com.editora.perf.OffFx;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE window's side of a session's worktree (docs/ade-worktrees.md): makes one as a chat starts, and offers to
 * remove it as the chat is archived or deleted, asking first whenever it holds work. Every removal first keeps the
 * worktree's whole state in a snapshot ref ({@link AdeWorktreeSnapshots}), and reopening the session makes the
 * worktree again from it ({@link #restore}). When a new session would take its project over the cap ({@link
 * AdeWorktreeCap}), it offers to remove the oldest sessions' worktrees first ({@link #makeRoom}). The git runs off the
 * FX thread ({@link AdeWorktrees}); the questions and the echo area on it. FX thread.
 */
final class AdeWorktreeFlow {

    /** Where the git runs, off the FX thread. */
    static final String SITE = "AdeWorktreeFlow.git";

    private final SharedConfig shared;
    private final Supplier<AdeController.Echo> echo;
    private final Supplier<@Nullable Window> window;
    private final Consumer<Path> trusted;

    /** Test seam: the git commands, the system's git by default. */
    AdeWorktrees.Git git = AdeWorktrees.SYSTEM;

    /**
     * What runs just before a worktree is removed, once you said yes and its snapshot is saved: off the FX thread, with
     * the worktree still there. A throw stops the removal, and the echo area says why. A test seam.
     */
    @FunctionalInterface
    interface BeforeRemoval {
        void run(SessionRecord record, AdeWorktrees.State state) throws Exception;
    }

    /** The hook {@link #offerRemoval} runs before {@code git worktree remove}. */
    BeforeRemoval beforeRemoval = (record, state) -> {};

    /** What the window knows about a worktree that git does not (round-2 review W2, W4). FX thread. */
    interface Uses {
        /** None: nothing came back, nothing unsaved, no IDE window. */
        Uses NONE = new Uses() {};

        /** Whether {@code record}'s chat came back while its worktree at {@code folder} was to go: it runs there now. */
        default boolean back(SessionRecord record, Path folder) {
            return false;
        }

        /** The files under {@code folder} that an IDE window holds with unsaved edits. */
        default List<Path> unsaved(Path folder) {
            return List.of();
        }

        /** Whether an IDE window is open on {@code folder} (or a folder in it). */
        default boolean ideWindowOn(Path folder) {
            return false;
        }
    }

    /** The window's {@link Uses}, set by {@link AdeSessions}. */
    Uses uses = Uses.NONE;

    /**
     * @param trusted hears a worktree made from a trusted project: the window trusts it with the project, so the
     *     chat's agent is not asked about it a second time
     */
    AdeWorktreeFlow(
            SharedConfig shared,
            Supplier<AdeController.Echo> echo,
            Supplier<@Nullable Window> window,
            Consumer<Path> trusted) {
        this.shared = shared;
        this.echo = echo;
        this.window = window;
        this.trusted = trusted;
    }

    /**
     * Makes the worktree a new chat in {@code folder} works in, cut from {@code base} (blank: the branch checked out):
     * {@code made} gets it. When it cannot be made, the echo
     * area says why, in red, with "Start without a worktree" ({@code without}), and nothing is recorded.
     */
    void create(
            Path folder,
            String task,
            @Nullable String name,
            @Nullable String base,
            Consumer<AdeWorktrees.Made> made,
            Runnable without) {
        echo.get().say(tr("ade.worktree.making"));
        AdeWorktrees.Git commands = git;
        OffFx.then(SITE, () -> AdeWorktrees.create(commands, folder, task, name, base), answer -> {
            AdeWorktrees.Outcome outcome = answer.value();
            AdeWorktrees.Made done = outcome == null ? null : outcome.made();
            if (done == null) {
                String why = outcome != null
                        ? outcome.detail()
                        : tr("ade.worktree.failed", String.valueOf(answer.failure()));
                echo.get().error(why);
                echo.get().sayWithAction(why, tr("ade.worktree.startWithout"), without);
                return;
            }
            // A checkout of a trusted project's own repository is trusted with it, as the IDE's worktree chats are.
            if (shared.getTrustStore().isTrusted(folder)) {
                shared.getTrustStore().trust(done.folder());
                shared.saveTrust();
                trusted.accept(done.folder());
            }
            echo.get().say(tr("ade.worktree.made", done.branch(), done.base()));
            made.accept(done);
        });
    }

    /**
     * Offers to remove {@code record}'s worktree, which the chat no longer needs (it was archived or deleted). A clean
     * one (no uncommitted file, no commit only its branch has) is removed after one plain question. One that holds
     * work is never removed without a question that names the branch and what goes, its red button not the default
     * (CONF-02/03/13/14). {@code changed} gets the record as it now is (no worktree folder once it is gone);
     * {@code kept} gets what to say when you keep it (so an archive can keep its Undo in the echo area).
     */
    void offerRemoval(SessionRecord record, Consumer<SessionRecord> changed, Consumer<String> kept) {
        String folderText = record.worktreeFolder();
        String branch = record.branch() == null ? "" : record.branch();
        if (folderText == null || folderText.isBlank() || branch.isBlank()) {
            return;
        }
        Path folder = Path.of(folderText);
        AdeWorktrees.Git commands = git;
        OffFx.then(SITE, () -> AdeWorktrees.state(commands, folder, branch, record.baseBranch()), answer -> {
            AdeWorktrees.State state = answer.value() == null ? AdeWorktrees.State.UNKNOWN : answer.value();
            if (state.gone()) {
                changed.accept(record.withWorktree(null, branch, record.baseBranch()));
                return;
            }
            // The chat may have come back while git counted (archive, Undo, open): its agent works there now (W2).
            if (uses.back(record, folder)) {
                echo.get().say(tr("ade.worktree.back", branch));
                return;
            }
            Held held = new Held(uses.unsaved(folder), uses.ideWindowOn(folder));
            if (!Confirm.ask(window.get(), removalQuestion(folder.toString(), branch, state, held))) {
                kept.accept(tr("ade.worktree.kept", branch));
                return;
            }
            if (uses.back(record, folder)) { // again: the question was open a while
                echo.get().say(tr("ade.worktree.back", branch));
                return;
            }
            // From here the archive's Undo is no longer offered: the worktree is going (W2).
            echo.get().say(tr("ade.worktree.removing", branch));
            BeforeRemoval before = beforeRemoval;
            OffFx.then(SITE, () -> removeNow(commands, record, folder, branch, state, before), removed -> {
                Gone r = removed.value();
                if (r == null || r.error() != null) {
                    echo.get().error(tr("ade.worktree.removeFailed", branch, failure(r, removed.failure())));
                    return;
                }
                echo.get().say(r.said());
                changed.accept(r.record());
            });
        });
    }

    /** What one removal did: the record as it now is and what to say, or why it was not removed. */
    record Gone(SessionRecord record, String said, @Nullable String error) {}

    /**
     * Removes {@code record}'s worktree at {@code folder} in that {@code state}: the snapshot first (a failure stops
     * everything), then {@code before}, then {@code git worktree remove} (with {@code --force} only when it held
     * uncommitted files or its state is unknown, which the snapshot now keeps). Blocking.
     */
    static Gone removeNow(
            AdeWorktrees.Git git,
            SessionRecord record,
            Path folder,
            String branch,
            AdeWorktrees.State state,
            BeforeRemoval before)
            throws Exception {
        String snapshot = AdeWorktreeSnapshots.save(git, folder, record);
        try {
            before.run(record, state);
        } catch (Exception e) {
            AdeWorktreeSnapshots.drop(git, folder, snapshot); // nothing removed: no snapshot to keep
            throw e;
        }
        boolean force = !state.known() || state.uncommitted() > 0;
        AdeWorktrees.Removed r = AdeWorktrees.remove(git, folder, branch, force, state);
        if (!r.ok()) {
            AdeWorktreeSnapshots.drop(git, folder, snapshot); // the worktree stays: its snapshot is not needed
            return new Gone(record, "", r.detail().isEmpty() ? "git" : r.detail());
        }
        SessionRecord now = record.withWorktree(null, r.branchDeleted() ? null : branch, record.baseBranch())
                .withWorktreeSnapshot(snapshot);
        return new Gone(
                now, tr(r.branchDeleted() ? "ade.worktree.removed" : "ade.worktree.removedKeptBranch", branch), null);
    }

    private static String failure(@Nullable Gone r, @Nullable Throwable error) {
        if (r != null && r.error() != null) {
            return r.error();
        }
        return error != null && error.getMessage() != null ? error.getMessage() : String.valueOf(error);
    }

    /**
     * A new session would take its project over the cap ({@code over}): asks once whether to remove the worktrees of
     * the sessions it names (oldest first), each kept in a snapshot. {@code changed} gets each record as it now is;
     * {@code then} runs once it is done, whatever you answered (the cap asks, it does not refuse a session). With no
     * session to offer (all pinned or running) it asks nothing, says so, and goes on.
     */
    void makeRoom(AdeWorktreeCap.Over offered, Consumer<SessionRecord> changed, Runnable then) {
        // A worktree an IDE window holds unsaved edits in, or whose chat runs again, is not offered (W2, W4).
        List<SessionRecord> free = new ArrayList<>();
        for (SessionRecord r : offered.remove()) {
            String f = r.worktreeFolder();
            Path folder = f == null || f.isBlank() ? null : Path.of(f);
            if (folder == null || (!uses.back(r, folder) && uses.unsaved(folder).isEmpty())) {
                free.add(r);
            }
        }
        AdeWorktreeCap.Over over = new AdeWorktreeCap.Over(offered.count(), free);
        if (over.remove().isEmpty()) {
            echo.get().say(tr("ade.worktree.cap.none", over.count(), AdeWorktreeCap.CAP));
            then.run();
            return;
        }
        if (!Confirm.ask(window.get(), capQuestion(over))) {
            echo.get().say(tr("ade.worktree.cap.kept", over.count(), AdeWorktreeCap.CAP));
            then.run();
            return;
        }
        AdeWorktrees.Git commands = git;
        BeforeRemoval before = beforeRemoval;
        List<SessionRecord> victims = List.copyOf(over.remove());
        OffFx.then(
                SITE,
                () -> {
                    List<Gone> done = new ArrayList<>();
                    for (SessionRecord r : victims) {
                        done.add(removeQuietly(commands, r, before));
                    }
                    return done;
                },
                answer -> {
                    List<Gone> done = answer.value() == null ? List.of() : answer.value();
                    int removed = 0;
                    for (Gone g : done) {
                        if (g.error() != null) {
                            echo.get().error(g.error());
                        } else {
                            removed++;
                            changed.accept(g.record());
                        }
                    }
                    if (answer.failure() != null) {
                        echo.get().error(tr("ade.worktree.failed", String.valueOf(answer.failure())));
                    }
                    echo.get().say(tr("ade.worktree.cap.removed", removed));
                    then.run();
                });
    }

    /** One of {@link #makeRoom}'s removals: never throws; a failure is the {@link Gone#error}. Blocking. */
    private static Gone removeQuietly(AdeWorktrees.Git git, SessionRecord r, BeforeRemoval before) {
        String folderText = r.worktreeFolder();
        String branch = r.branch() == null ? "" : r.branch();
        if (folderText == null || folderText.isBlank() || branch.isBlank()) {
            return new Gone(r, "", tr("ade.worktree.removeFailed", branch, "no worktree"));
        }
        Path folder = Path.of(folderText);
        try {
            AdeWorktrees.State state = AdeWorktrees.state(git, folder, branch, r.baseBranch());
            if (state.gone()) {
                return new Gone(r.withWorktree(null, branch, r.baseBranch()), "", null);
            }
            Gone g = removeNow(git, r, folder, branch, state, before);
            return g.error() == null ? g : new Gone(r, "", tr("ade.worktree.removeFailed", branch, g.error()));
        } catch (Exception e) {
            return new Gone(r, "", tr("ade.worktree.removeFailed", branch, String.valueOf(e.getMessage())));
        }
    }

    /** The question before the cap's removals: how many the project has, and each session that would lose its worktree. */
    static Confirm.Question capQuestion(AdeWorktreeCap.Over over) {
        StringBuilder names = new StringBuilder();
        for (SessionRecord r : over.remove()) {
            names.append("\n• ")
                    .append(r.title().isBlank() ? tr("ade.session.untitled") : r.title())
                    .append(" (")
                    .append(r.branch() == null ? "" : r.branch())
                    .append(')');
        }
        return new Confirm.Question(
                tr("ade.worktree.cap.title"),
                null,
                tr(
                                "ade.worktree.cap.message",
                                over.count(),
                                AdeWorktreeCap.CAP,
                                over.remove().size()) + "\n" + names,
                tr("ade.worktree.cap.action"));
    }

    /**
     * Makes {@code record}'s worktree again from its snapshot (the session was reopened): {@code restored} gets the
     * record with its worktree and no snapshot. When it cannot, the echo area says why, in red, and offers {@code
     * without} (open the session in its project folder).
     */
    void restore(SessionRecord record, Consumer<SessionRecord> restored, Runnable without) {
        echo.get().say(tr("ade.worktree.restoring"));
        AdeWorktrees.Git commands = git;
        OffFx.then(
                SITE,
                () -> AdeWorktreeSnapshots.restore(commands, record),
                answer -> landed(record, answer.value(), answer.failure(), restored, without));
    }

    /**
     * A session whose worktree was removed with no snapshot to make it from (removed outside Editora, or before
     * snapshots) is reopened. Its agent's history is about that worktree, so it is never resumed in the project folder
     * by default (round-2 review W3): this asks to make the worktree again from the session's branch ({@code
     * restored} gets the record with it). On No, or with no branch left, the echo area offers {@code without} (open it
     * in the project folder) as an explicit choice.
     */
    void remake(SessionRecord record, Consumer<SessionRecord> restored, Runnable without) {
        String branch = record.branch() == null ? "" : record.branch();
        if (branch.isBlank()) {
            String why = tr("ade.worktree.remake.noBranch");
            echo.get().error(why);
            echo.get().sayWithAction(why, tr("ade.worktree.openWithout"), without);
            return;
        }
        if (!Confirm.ask(window.get(), remakeQuestion(branch))) {
            echo.get().sayWithAction(tr("ade.worktree.remake.declined"), tr("ade.worktree.openWithout"), without);
            return;
        }
        echo.get().say(tr("ade.worktree.restoring"));
        AdeWorktrees.Git commands = git;
        OffFx.then(
                SITE,
                () -> AdeWorktreeSnapshots.remake(commands, record),
                answer -> landed(record, answer.value(), answer.failure(), restored, without));
    }

    /** The question before a removed worktree is made again from its {@code branch}. Pure. */
    static Confirm.Question remakeQuestion(String branch) {
        return new Confirm.Question(
                tr("ade.worktree.remake.title"),
                null,
                tr("ade.worktree.remake.message", branch),
                tr("ade.worktree.remake.action"));
    }

    /** A restore or remake came back: the record with its worktree to {@code restored}, or why not, with {@code without}. */
    private void landed(
            SessionRecord record,
            AdeWorktreeSnapshots.@Nullable Restored r,
            @Nullable Throwable failure,
            Consumer<SessionRecord> restored,
            Runnable without) {
        Path folder = r == null ? null : r.folder();
        if (r == null || folder == null) {
            String why = r != null ? r.detail() : tr("ade.worktree.failed", String.valueOf(failure));
            echo.get().error(why);
            echo.get().sayWithAction(why, tr("ade.worktree.openWithout"), without);
            return;
        }
        Path project = Path.of(record.projectFolder());
        if (shared.getTrustStore().isTrusted(project)) {
            shared.getTrustStore().trust(folder);
            shared.saveTrust();
            trusted.accept(folder);
        }
        echo.get().say(tr("ade.worktree.restored", r.branch()));
        restored.accept(
                record.withWorktree(folder.toString(), r.branch(), r.base()).withWorktreeSnapshot(null));
    }

    /**
     * The words of the question before a session's worktree at {@code folder}, on {@code branch}, is removed: plain
     * for a clean one; for one holding work, what goes (its uncommitted files) and what stays (its branch with the
     * commits only it has). Pure.
     */
    static Confirm.Question removalQuestion(String folder, String branch, AdeWorktrees.State state) {
        return removalQuestion(folder, branch, state, Held.NONE);
    }

    /**
     * What an IDE window holds in a worktree: {@code unsaved} files with edits not on disk, and whether a window is open
     * on it (W4). Git cannot see either.
     */
    record Held(List<Path> unsaved, boolean ideWindow) {
        static final Held NONE = new Held(List.of(), false);

        Held {
            unsaved = List.copyOf(unsaved);
        }
    }

    /** At most this many unsaved files are named in the question; the rest are counted. */
    static final int NAMED_UNSAVED = 5;

    /** The question before a removal, naming what goes: git's {@code state} and what IDE windows {@code held}. */
    static Confirm.Question removalQuestion(String folder, String branch, AdeWorktrees.State state, Held held) {
        if (state.clean() && held.unsaved().isEmpty() && !held.ideWindow()) {
            return new Confirm.Question(
                    tr("ade.worktree.remove.title"),
                    null,
                    tr("ade.worktree.remove.clean", folder, branch),
                    tr("ade.worktree.remove.action"));
        }
        List<String> parts = new ArrayList<>();
        if (!state.known()) {
            parts.add(tr("ade.worktree.remove.unknown", folder, branch));
        } else if (state.uncommitted() > 0 && state.unpushed() > 0) {
            parts.add(tr("ade.worktree.remove.both", folder, branch, state.uncommitted(), state.unpushed()));
        } else if (state.uncommitted() > 0) {
            parts.add(tr("ade.worktree.remove.uncommitted", folder, branch, state.uncommitted()));
        } else if (state.unpushed() > 0) {
            parts.add(tr("ade.worktree.remove.unpushed", folder, branch, state.unpushed()));
        }
        if (state.known() && (state.offBranch() || state.loose() > 0)) {
            parts.add(tr("ade.worktree.remove.offBranch", folder, branch, state.loose()));
        }
        if (!held.unsaved().isEmpty()) {
            List<Path> files = held.unsaved();
            StringBuilder names = new StringBuilder();
            for (int i = 0; i < Math.min(NAMED_UNSAVED, files.size()); i++) {
                Path name = files.get(i).getFileName();
                names.append(i == 0 ? "" : ", ").append(name == null ? files.get(i) : name);
            }
            if (files.size() > NAMED_UNSAVED) {
                names.append(", …");
            }
            parts.add(tr("ade.worktree.remove.unsaved", files.size(), names.toString()));
        }
        if (held.ideWindow()) {
            parts.add(tr("ade.worktree.remove.ideWindow"));
        }
        if (parts.isEmpty()) { // clean as far as git knows; only the IDE holds it
            parts.add(tr("ade.worktree.remove.held", folder, branch));
        }
        return new Confirm.Question(
                tr("ade.worktree.remove.title"), null, String.join(" ", parts), tr("ade.worktree.remove.delete"));
    }
}
