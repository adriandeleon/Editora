package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

import javafx.stage.Window;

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
    private final Supplier<AdeWindow.Echo> echo;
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

    /**
     * The hook {@link #offerRemoval} runs before {@code git worktree remove}: the project's teardown, when it has an
     * approved one ({@link AdeWorktreeSetupFlow#tearDown}, which never throws).
     */
    BeforeRemoval beforeRemoval = (record, state) -> {
        AdeWorktreeSetupFlow s = this.setup;
        if (s != null) {
            s.tearDown(record);
        }
    };

    /**
     * The projects' worktree setup ({@code .editora/worktree.json}): run as a worktree is made, torn down before one is
     * removed. Null: none (tests).
     */
    @Nullable
    AdeWorktreeSetupFlow setup;

    /** What the window knows about a worktree that git does not (round-2 review W2, W4). FX thread. */
    interface Uses {
        /** None: nothing came back, nothing unsaved, no IDE window. */
        Uses NONE = new Uses() {};

        /** Whether {@code record}'s chat came back while its worktree at {@code folder} was to go: it runs there now. */
        default boolean back(SessionRecord record, Path folder) {
            return false;
        }

        /** Whether another session that is not archived works in {@code record}'s worktree at {@code folder} (C13). */
        default boolean shared(SessionRecord record, Path folder) {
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

    /** The sessions whose worktree is being removed or made again now, by record id: a second go waits (W7). */
    private final Set<String> working = new HashSet<>();

    /** The sessions whose archive was undone since their worktree's removal was offered, by record id (round 2 W2). */
    private final Set<String> undone = new HashSet<>();

    /**
     * @param trusted hears a worktree made from a trusted project: the window trusts it with the project, so the
     *     chat's agent is not asked about it a second time
     */
    AdeWorktreeFlow(
            SharedConfig shared,
            Supplier<AdeWindow.Echo> echo,
            Supplier<@Nullable Window> window,
            Consumer<Path> trusted) {
        this.shared = shared;
        this.echo = echo;
        this.window = window;
        this.trusted = trusted;
    }

    /**
     * Whether session {@code id}'s worktree is being removed or made again now: it is not opened meanwhile, which
     * would start its agent in a folder that is going, or make it twice (W7). FX thread.
     */
    boolean working(String id) {
        return working.contains(id);
    }

    /**
     * Session {@code id}'s archive was undone (or it was brought back): a removal of its worktree offered on that
     * archive and not yet asked or answered is dropped, as it would take the worktree of a chat in use (round 2 W2).
     */
    void archiveUndone(String id) {
        undone.add(id);
    }

    /**
     * Trusts {@code folder} for {@code record}'s agent, asking first when it is not trusted (U6). A worktree of an
     * untrusted project asks once about the project ("Trust “calc” and its agent worktrees?"): yes trusts the
     * project and this worktree, and every worktree made from it later is trusted with it, as one made from a trusted
     * project always was. Any other folder is asked about by {@code askFolder}, as before. FX thread.
     */
    boolean trust(@Nullable SessionRecord record, Path folder, Predicate<Path> askFolder) {
        if (shared.getTrustStore().isTrusted(folder)) {
            return true;
        }
        Path project = projectOfWorktree(record, folder);
        if (project == null) {
            return askFolder.test(folder);
        }
        return trustProject(project, folder);
    }

    /**
     * Asks once whether to trust {@code project} and its agent worktrees (U6); yes trusts it and its worktree {@code
     * folder}. True when it is trusted now. FX thread.
     */
    boolean trustProject(Path project, Path folder) {
        TrustPrompts.Prompt prompt = TrustPrompts.agentProject(window.get(), project);
        if (Dialogs.showAndWait(prompt.alert()).orElse(javafx.scene.control.ButtonType.CANCEL) != prompt.trust()) {
            return false;
        }
        shared.getTrustStore().trust(project);
        shared.getTrustStore().trust(folder);
        shared.saveTrust();
        trusted.accept(folder);
        return true;
    }

    /** The project folder {@code record} has a worktree of, when {@code folder} is that worktree's; else null. */
    private static @Nullable Path projectOfWorktree(@Nullable SessionRecord record, Path folder) {
        if (record == null
                || !AdeSessionHeader.inWorktree(record)
                || record.projectFolder().isBlank()) {
            return null;
        }
        Path project = Path.of(record.projectFolder()).toAbsolutePath().normalize();
        Path at = folder.toAbsolutePath().normalize();
        return at.equals(project) || at.startsWith(project) ? null : project;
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
        create(folder, task, name, base, made, why -> refused(why, without));
    }

    /** Says why a new chat's worktree cannot be made, in red, with "Start without a worktree" ({@code without}). */
    void refused(String why, Runnable without) {
        echo.get().error(why);
        echo.get().sayWithAction(why, tr("ade.worktree.startWithout"), without);
    }

    /**
     * {@link #create(Path, String, String, String, Consumer, Runnable)}, with {@code failed} told why when the worktree
     * cannot be made (a side session an agent asked for: its call is answered with the reason, and nothing is offered).
     */
    void create(
            Path folder,
            String task,
            @Nullable String name,
            @Nullable String base,
            Consumer<AdeWorktrees.Made> made,
            Consumer<String> failed) {
        echo.get().say(tr("ade.worktree.making"));
        AdeWorktrees.Git commands = git;
        String prefix = prefix();
        OffFx.then(SITE, () -> AdeWorktrees.create(commands, folder, task, name, base, prefix), answer -> {
            AdeWorktrees.Outcome outcome = answer.value();
            AdeWorktrees.Made done = outcome == null ? null : outcome.made();
            if (done == null) {
                String why = outcome != null
                        ? outcome.detail()
                        : tr("ade.worktree.failed", String.valueOf(answer.failure()));
                failed.accept(why);
                return;
            }
            // A checkout of a trusted project's own repository is trusted with it, as the IDE's worktree chats are.
            if (shared.getTrustStore().isTrusted(folder)) {
                shared.getTrustStore().trust(done.folder());
                shared.saveTrust();
                trusted.accept(done.folder());
            }
            // The session header's breadcrumb says where the session works (its tooltip is this line): the status bar
            // does not repeat it, the Message Log keeps it (P9).
            echo.get().unsay(tr("ade.worktree.making"));
            echo.get().note(tr("ade.worktree.made", done.branch(), done.base()));
            AdeWorktreeSetupFlow s = setup;
            if (s == null) {
                made.accept(done);
            } else {
                // The project's worktree setup first: files copied, a port, then the session starts and setup runs.
                s.prepare(folder, done, () -> made.accept(done));
            }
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
            if (record.worktreeSnapshot() != null) {
                // Removed before (an archived chat deleted now): its snapshot is left, and named (W5).
                changed.accept(record);
            }
            return;
        }
        if (working.contains(record.id())) {
            return; // its removal (or restore) is under way already (W7)
        }
        undone.remove(record.id()); // a fresh offer: an earlier Undo was for an earlier archive
        Path folder = Path.of(folderText);
        if (uses.shared(record, folder)) {
            kept.accept(tr("ade.worktree.shared", branch)); // C13: the session it was handed to goes on there
            return;
        }
        AdeWorktrees.Git commands = git;
        OffFx.then(SITE, () -> AdeWorktrees.state(commands, folder, branch, record.baseBranch()), answer -> {
            AdeWorktrees.State state = answer.value() == null ? AdeWorktrees.State.UNKNOWN : answer.value();
            if (state.gone()) {
                changed.accept(record.withWorktree(null, branch, record.baseBranch()));
                return;
            }
            // The chat may have come back while git counted (archive, Undo, open): its agent works there now (W2).
            if (uses.back(record, folder) || undone.remove(record.id())) {
                echo.get().say(tr("ade.worktree.back", branch));
                return;
            }
            Held held = new Held(uses.unsaved(folder), uses.ideWindowOn(folder));
            if (!Confirm.ask(window.get(), removalQuestion(folder.toString(), branch, state, held))) {
                kept.accept(tr("ade.worktree.kept", branch));
                return;
            }
            if (uses.back(record, folder) || undone.remove(record.id())) { // again: the question was open a while
                echo.get().say(tr("ade.worktree.back", branch));
                return;
            }
            if (!working.add(record.id())) {
                return; // another removal or restore of it started meanwhile (W7)
            }
            // From here the archive's Undo is no longer offered: the worktree is going (W2).
            echo.get().say(tr("ade.worktree.removing", branch));
            BeforeRemoval before = beforeRemoval;
            OffFx.then(SITE, () -> removeNow(commands, record, folder, branch, state, before), removed -> {
                working.remove(record.id());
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
     * the sessions it names (oldest first), each kept in a snapshot, saying which hold uncommitted files or commits
     * only they have. {@code changed} gets each record as it now is; {@code then} runs once it is done, whatever you
     * answered (the cap asks, it does not refuse a session). With no session to offer (all pinned or running) it asks
     * nothing, says so, and goes on. As {@link #offerRemoval}, a session whose chat came back, whose worktree an IDE
     * window holds (unsaved edits, or a window open on it or in it), or whose worktree is busy is not offered, and
     * that is checked again after the question (W4).
     */
    void makeRoom(AdeWorktreeCap.Over offered, Consumer<SessionRecord> changed, Runnable then) {
        List<SessionRecord> free = new ArrayList<>();
        for (SessionRecord r : offered.remove()) {
            if (free(r)) {
                free.add(r);
            }
        }
        if (free.isEmpty()) {
            echo.get().say(tr("ade.worktree.cap.none", offered.count(), AdeWorktreeCap.CAP));
            then.run();
            return;
        }
        AdeWorktrees.Git commands = git;
        // What each holds, read first, so the question names the ones with work at stake (W4).
        OffFx.then(SITE, () -> states(commands, free), read -> {
            Map<String, AdeWorktrees.State> states = read.value() == null ? Map.of() : read.value();
            AdeWorktreeCap.Over over = new AdeWorktreeCap.Over(offered.count(), free);
            if (!Confirm.ask(window.get(), capQuestion(over, states))) {
                echo.get().say(tr("ade.worktree.cap.kept", over.count(), AdeWorktreeCap.CAP));
                then.run();
                return;
            }
            List<SessionRecord> victims = new ArrayList<>();
            for (SessionRecord r : free) {
                if (free(r) && working.add(r.id())) { // again: the question was open a while
                    victims.add(r);
                }
            }
            BeforeRemoval before = beforeRemoval;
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
                        victims.forEach(r -> working.remove(r.id()));
                        List<Gone> done = answer.value() == null ? List.of() : answer.value();
                        int count = 0;
                        for (int i = 0; i < done.size(); i++) {
                            Gone g = done.get(i);
                            if (g.error() != null) {
                                echo.get().error(g.error());
                            } else {
                                count++;
                                changed.accept(g.record());
                            }
                        }
                        if (answer.failure() != null) {
                            echo.get().error(tr("ade.worktree.failed", String.valueOf(answer.failure())));
                        }
                        echo.get().say(tr("ade.worktree.cap.removed", count));
                        then.run();
                    });
        });
    }

    /**
     * Whether the cap may offer {@code r}'s worktree: its chat did not come back, no IDE window holds unsaved edits
     * there or is open on it (or a folder in it), and no removal or restore of it runs. FX thread.
     */
    private boolean free(SessionRecord r) {
        if (working.contains(r.id())) {
            return false;
        }
        String f = r.worktreeFolder();
        Path folder = f == null || f.isBlank() ? null : Path.of(f);
        return folder == null
                || (!uses.back(r, folder)
                        && !uses.shared(r, folder)
                        && uses.unsaved(folder).isEmpty()
                        && !uses.ideWindowOn(folder));
    }

    /** The ids of the sessions whose worktree is being removed or made again now (Clean Up Worktrees…). */
    Set<String> busy() {
        return Set.copyOf(working);
    }

    /** One worktree Clean Up Worktrees… removed or could not: the record as it now is, or why not. */
    record Cleaned(
            AdeWorktreeCleanup.Found found,
            SessionRecord record,
            @Nullable String error,
            String said) {}

    /** What {@link #removeEach} tells as it goes. FX thread. */
    interface Progress {
        /** Worktree {@code index} of {@code count}, {@code found}, is about to go. */
        void removing(int index, int count, AdeWorktreeCleanup.Found found);

        /** It went, or could not ({@link Cleaned#error}). */
        void removed(Cleaned cleaned);

        /** The last one is done, or {@code stop} said to stop after the one before: {@code gone} went. */
        void finished(int gone, boolean stopped);
    }

    /**
     * Clean Up Worktrees… (G15): removes the worktrees {@code picked}, one at a time, each the way archiving removes one
     * after its question: what it holds read again, its snapshot ref first, {@code git worktree remove} (with {@code
     * --force} only for uncommitted files, which the snapshot keeps), its branch kept when it has commits of its own.
     * Before each it checks again that it may go ({@link AdeWorktreeCleanup#blocked}: its session came back or runs, an
     * IDE window, unsaved edits, a removal under way), and skips it if not. {@code stop} is asked before each, so Cancel
     * stops after the one under way. {@code live}: the chats whose agent runs in a window. FX thread; the git off it.
     */
    void removeEach(
            List<AdeWorktreeCleanup.Found> picked,
            Supplier<Set<String>> live,
            java.util.function.BooleanSupplier stop,
            Progress progress) {
        removeNext(picked, 0, 0, live, stop, progress);
    }

    private void removeNext(
            List<AdeWorktreeCleanup.Found> picked,
            int index,
            int gone,
            Supplier<Set<String>> live,
            java.util.function.BooleanSupplier stop,
            Progress progress) {
        if (index >= picked.size() || stop.getAsBoolean()) {
            progress.finished(gone, index < picked.size());
            return;
        }
        AdeWorktreeCleanup.Found f = picked.get(index);
        SessionRecord r = AdeWorktreeCleanup.recordFor(f, System.currentTimeMillis());
        AdeWorktreeCleanup.Blocked blocked = AdeWorktreeCleanup.blocked(f, live.get(), uses, working);
        if (blocked != null || !working.add(r.id())) {
            String why = blocked == null ? AdeWorktreeCleanup.Blocked.BUSY.reason() : blocked.reason();
            progress.removed(new Cleaned(f, r, why, ""));
            removeNext(picked, index + 1, gone, live, stop, progress);
            return;
        }
        progress.removing(index, picked.size(), f);
        AdeWorktrees.Git commands = git;
        BeforeRemoval before = beforeRemoval;
        OffFx.then(SITE, () -> cleanOne(commands, f, r, before), answer -> {
            working.remove(r.id());
            Cleaned c =
                    answer.value() != null ? answer.value() : new Cleaned(f, r, String.valueOf(answer.failure()), "");
            progress.removed(c);
            removeNext(picked, index + 1, c.error() == null ? gone + 1 : gone, live, stop, progress);
        });
    }

    /** One of {@link #removeEach}'s removals: never throws. Blocking. */
    private static Cleaned cleanOne(
            AdeWorktrees.Git git, AdeWorktreeCleanup.Found f, SessionRecord r, BeforeRemoval before) {
        String branch = f.branch() == null ? "HEAD" : f.branch();
        try {
            AdeWorktrees.State state = AdeWorktrees.state(git, f.folder(), branch, f.base());
            if (state.gone()) {
                return new Cleaned(f, r.withWorktree(null, r.branch(), r.baseBranch()), null, "");
            }
            Gone g = removeNow(git, r, f.folder(), branch, state, before);
            if (g.error() != null) {
                return new Cleaned(f, r, tr("ade.worktree.removeFailed", branch, g.error()), "");
            }
            SessionRecord now = g.record();
            String said = g.said();
            if (f.record() == null && now.worktreeSnapshot() != null) {
                said = said + " " + tr("ade.worktree.snapshotKept", now.worktreeSnapshot()); // no session reopens it
            }
            return new Cleaned(f, now, null, said);
        } catch (Exception e) {
            return new Cleaned(f, r, tr("ade.worktree.removeFailed", branch, String.valueOf(e.getMessage())), "");
        }
    }

    /** What each of {@code records}' worktrees holds, by record id. Blocking. */
    private static Map<String, AdeWorktrees.State> states(AdeWorktrees.Git git, List<SessionRecord> records) {
        Map<String, AdeWorktrees.State> out = new LinkedHashMap<>();
        for (SessionRecord r : records) {
            String f = r.worktreeFolder();
            String branch = r.branch() == null ? "" : r.branch();
            if (f != null && !f.isBlank() && !branch.isBlank()) {
                out.put(r.id(), AdeWorktrees.state(git, Path.of(f), branch, r.baseBranch()));
            }
        }
        return out;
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
        return capQuestion(over, Map.of());
    }

    /**
     * {@link #capQuestion(AdeWorktreeCap.Over)}, saying after each session what its worktree holds by {@code states}
     * (uncommitted files, commits only it has, a HEAD off its branch), all kept in its snapshot (W4). Pure.
     */
    static Confirm.Question capQuestion(AdeWorktreeCap.Over over, Map<String, AdeWorktrees.State> states) {
        StringBuilder names = new StringBuilder();
        for (SessionRecord r : over.remove()) {
            names.append("\n• ")
                    .append(r.title().isBlank() ? tr("ade.session.untitled") : r.title())
                    .append(" (")
                    .append(r.branch() == null ? "" : r.branch())
                    .append(')');
            AdeWorktrees.State st = states.get(r.id());
            if (st != null && !st.gone()) {
                String holds = holds(st);
                if (!holds.isEmpty()) {
                    names.append(" — ").append(holds);
                }
            }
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

    /** What a worktree in {@code state} holds that its snapshot keeps, in a few words; "" for nothing. Pure. */
    static String holds(AdeWorktrees.State state) {
        if (!state.known()) {
            return tr("ade.worktree.cap.holdsUnknown");
        }
        List<String> parts = new ArrayList<>();
        if (state.uncommitted() > 0) {
            parts.add(tr("ade.worktree.cap.holdsUncommitted", state.uncommitted()));
        }
        if (state.unpushed() > 0) {
            parts.add(tr("ade.worktree.cap.holdsUnpushed", state.unpushed()));
        }
        if (state.offBranch() || state.loose() > 0) {
            parts.add(tr("ade.worktree.cap.holdsOffBranch"));
        }
        return String.join(", ", parts);
    }

    /**
     * Makes {@code record}'s worktree again from its snapshot (the session was reopened): {@code restored} gets the
     * record with its worktree and no snapshot. When it cannot, the echo area says why, in red, and offers {@code
     * without} (open the session in its project folder).
     */
    void restore(SessionRecord record, Consumer<SessionRecord> restored, Runnable without) {
        if (!working.add(record.id())) {
            echo.get().say(tr("ade.worktree.busy")); // opened twice while it is made again (W7)
            return;
        }
        echo.get().say(tr("ade.worktree.restoring"));
        AdeWorktrees.Git commands = git;
        String prefix = prefix();
        OffFx.then(SITE, () -> AdeWorktreeSnapshots.restore(commands, record, prefix), answer -> {
            working.remove(record.id());
            landed(record, answer.value(), answer.failure(), restored, without);
        });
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
        if (working.contains(record.id())) {
            echo.get().say(tr("ade.worktree.busy"));
            return;
        }
        if (!Confirm.ask(window.get(), remakeQuestion(branch))) {
            echo.get().sayWithAction(tr("ade.worktree.remake.declined"), tr("ade.worktree.openWithout"), without);
            return;
        }
        if (!working.add(record.id())) {
            echo.get().say(tr("ade.worktree.busy"));
            return;
        }
        echo.get().say(tr("ade.worktree.restoring"));
        AdeWorktrees.Git commands = git;
        String prefix = prefix();
        OffFx.then(SITE, () -> AdeWorktreeSnapshots.remake(commands, record, prefix), answer -> {
            working.remove(record.id());
            landed(record, answer.value(), answer.failure(), restored, without);
        });
    }

    /** The branch prefix a new worktree gets: the ADE's setting, checked as a Git ref prefix (G14). FX thread. */
    String prefix() {
        return AgentWorktrees.prefixOf(shared.getSettings());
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
        if (r.detached()) {
            // The branch moved on while the worktree was away (or its HEAD had left it): it came back detached where
            // it was, and every way back would refuse. Said, with the branch one click away (W10).
            String branch = r.branch();
            Path top = folder;
            echo.get()
                    .sayWithAction(
                            tr("ade.worktree.restoredDetached", branch), tr("ade.worktree.checkOut", branch), () -> {
                                AdeWorktrees.Git commands = git;
                                OffFx.then(
                                        SITE,
                                        () -> commands.run(
                                                top,
                                                true,
                                                com.editora.git.GitService.guarded(List.of("switch"), branch)),
                                        done -> {
                                            var result = done.value();
                                            if (result != null && result.ok()) {
                                                echo.get().say(tr("ade.worktree.checkedOut", branch));
                                            } else {
                                                echo.get()
                                                        .error(tr(
                                                                "ade.worktree.checkOutFailed",
                                                                branch,
                                                                result == null
                                                                        ? String.valueOf(done.failure())
                                                                        : AdeWaysBack.why(result)));
                                            }
                                        });
                            });
        } else {
            echo.get().say(tr("ade.worktree.restored", r.branch()));
        }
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
        // Ignored files (.env, local data) go with the folder and no snapshot keeps them: named, so a "clean" worktree
        // does not read as one with nothing at stake (W6).
        String ignored = state.ignored().isEmpty()
                ? ""
                : " " + tr("ade.worktree.remove.ignored", state.ignored().size(), AdeWaysBack.named(state.ignored()));
        if (state.clean() && held.unsaved().isEmpty() && !held.ideWindow()) {
            return new Confirm.Question(
                    tr("ade.worktree.remove.title"),
                    null,
                    tr("ade.worktree.remove.clean", folder, branch) + ignored,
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
                tr("ade.worktree.remove.title"),
                null,
                String.join(" ", parts) + ignored,
                tr("ade.worktree.remove.delete"));
    }
}
