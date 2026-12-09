package com.editora.ui;

import java.nio.file.Path;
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
 * remove it as the chat is archived or deleted, asking first whenever it holds work. The git runs off the FX thread
 * ({@link AdeWorktrees}); the questions and the echo area on it. FX thread.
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
     * What runs just before a worktree is removed, once you said yes: off the FX thread, with the worktree still
     * there. A throw stops the removal, and the echo area says why. Nothing yet; the snapshot ref of M5 item 11
     * ({@code worktreeSnapshot} in docs/ade-plan.md) goes here.
     */
    @FunctionalInterface
    interface BeforeRemoval {
        void run(SessionRecord record, AdeWorktrees.State state) throws Exception;
    }

    /** The hook {@link #offerRemoval} runs before {@code git worktree remove}. */
    BeforeRemoval beforeRemoval = (record, state) -> {};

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
            if (!Confirm.ask(window.get(), removalQuestion(folder.toString(), branch, state))) {
                kept.accept(tr("ade.worktree.kept", branch));
                return;
            }
            boolean force = !state.known() || state.uncommitted() > 0;
            BeforeRemoval before = beforeRemoval;
            OffFx.then(
                    SITE,
                    () -> {
                        before.run(record, state);
                        return AdeWorktrees.remove(commands, folder, branch, force, state);
                    },
                    removed -> {
                        AdeWorktrees.Removed r = removed.value();
                        if (r == null || !r.ok()) {
                            Throwable error = removed.failure();
                            String why = r != null
                                    ? r.detail()
                                    : error != null && error.getMessage() != null
                                            ? error.getMessage()
                                            : String.valueOf(error);
                            echo.get().error(tr("ade.worktree.removeFailed", branch, why));
                            return;
                        }
                        echo.get()
                                .say(tr(
                                        r.branchDeleted() ? "ade.worktree.removed" : "ade.worktree.removedKeptBranch",
                                        branch));
                        changed.accept(
                                record.withWorktree(null, r.branchDeleted() ? null : branch, record.baseBranch()));
                    });
        });
    }

    /**
     * The words of the question before a session's worktree at {@code folder}, on {@code branch}, is removed: plain
     * for a clean one; for one holding work, what goes (its uncommitted files) and what stays (its branch with the
     * commits only it has). Pure.
     */
    static Confirm.Question removalQuestion(String folder, String branch, AdeWorktrees.State state) {
        if (state.clean()) {
            return new Confirm.Question(
                    tr("ade.worktree.remove.title"),
                    null,
                    tr("ade.worktree.remove.clean", folder, branch),
                    tr("ade.worktree.remove.action"));
        }
        String message;
        if (!state.known()) {
            message = tr("ade.worktree.remove.unknown", folder, branch);
        } else if (state.uncommitted() > 0 && state.unpushed() > 0) {
            message = tr("ade.worktree.remove.both", folder, branch, state.uncommitted(), state.unpushed());
        } else if (state.uncommitted() > 0) {
            message = tr("ade.worktree.remove.uncommitted", folder, branch, state.uncommitted());
        } else {
            message = tr("ade.worktree.remove.unpushed", folder, branch, state.unpushed());
        }
        return new Confirm.Question(tr("ade.worktree.remove.title"), null, message, tr("ade.worktree.remove.delete"));
    }
}
