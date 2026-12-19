package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;

import com.editora.command.CommandRegistry;
import com.editora.config.SharedConfig;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The session header's commands on the chat the focused side shows: Review, Open in IDE, Commit, the ways back (merge,
 * cherry-pick, push) and Hand off, with why each cannot act now (docs/ade-worktrees.md). The flows run off the FX
 * thread in {@link AdeWaysBackFlow}; moving a chat to its new folder, the catalog and the echo area go through the
 * {@link Host}. FX thread.
 */
final class AdeHeaderActions {

    /** What the header's commands ask of the window. */
    interface Host {
        AdeWindow.Echo echo();

        /** The window's commands, for Review's Diff pane; null before they are registered. */
        @Nullable
        CommandRegistry registry();

        Optional<SessionRecord> record(String id);

        /** The catalog's records, as the window last read them. */
        List<SessionRecord> records();

        void update(String id, UnaryOperator<SessionRecord> change);

        void archive(SessionRecord record, boolean archived);

        /** The header of the side that shows chat {@code id}, or null when no side does. */
        @Nullable
        AdeSessionHeader headerOf(String id);

        /** Moves {@code chat} to {@code folder} and goes on there; {@code line} is added to its transcript. */
        void moveChat(AdeChat chat, Path folder, UnaryOperator<SessionRecord> change, String line);
    }

    private final Map<String, AdeChat> chats;
    private final AdeSides sides;
    private final AdePanes panes;
    private final WindowManager windows;
    private final SharedConfig shared;
    private final AdeChatOwner owner;
    private final AdeWaysBackFlow waysBack;
    private final AdeWorktreeFlow worktrees;
    private final Host host;
    /** The chat a hand off is moving, by record id: it takes no prompt until it has moved. */
    private @Nullable String handingOff;
    /** The chat a way back runs for, by record id: it takes no prompt until the way back ends (W1). */
    private @Nullable String goingBack;

    AdeHeaderActions(
            Map<String, AdeChat> chats,
            AdeSides sides,
            AdePanes panes,
            WindowManager windows,
            SharedConfig shared,
            AdeChatOwner owner,
            AdeWaysBackFlow waysBack,
            AdeWorktreeFlow worktrees,
            Host host) {
        this.chats = chats;
        this.sides = sides;
        this.panes = panes;
        this.windows = windows;
        this.shared = shared;
        this.owner = owner;
        this.waysBack = waysBack;
        this.worktrees = worktrees;
        this.host = host;
    }

    /**
     * Why chat {@code id} takes no prompt now: a hand off is moving it, or a way back runs for it (a turn started then
     * would write files the way back is committing, landing or pushing; W1). Null when it takes one. FX thread.
     */
    @Nullable
    String holdsPrompts(String id) {
        if (id.equals(handingOff)) {
            return tr("ade.handoff.underWay");
        }
        return id.equals(goingBack) ? tr("ade.back.wayBackUnderWay") : null;
    }

    /** The chat shown, or null with the echo area saying none is open. */
    private @Nullable AdeChat chatToActOn() {
        String id = sides.focused.shownId;
        AdeChat chat = id == null ? null : chats.get(id);
        if (chat == null || sides.focused.view == null) {
            host.echo().say(tr("ade.session.noneOpen"));
            return null;
        }
        return chat;
    }

    /** Review: the Diff pane, on the chat's branch when it has a worktree (what the header counts). */
    void reviewSession() {
        if (chatToActOn() == null) {
            return;
        }
        CommandRegistry commands = host.registry();
        if (!"diff".equals(panes.shown()) && commands != null) {
            commands.run(AdeWindow.paneCommand("diff"));
        }
        panes.focus();
    }

    /** The header's branch: the folder the shown chat works in, as a project in an IDE window. */
    void openSessionInIde() {
        AdeChat chat = chatToActOn();
        if (chat == null) {
            return;
        }
        SessionRecord r = host.record(chat.id).orElse(null);
        Path folder = r == null ? null : chat.context(r).folder();
        if (r == null || folder == null) {
            host.echo().say(tr("ade.header.noFolder"));
            return;
        }
        // A worktree opens as a temporary project, never listed (WindowManager.projectForIde, K5).
        windows.inIdeOn(folder, c -> {});
    }

    /**
     * Why {@code command}, one of the session header's (Review, Open in IDE, a way back, Hand off), cannot act on the
     * chat shown now, as a sentence; null when it can, or for any other command. The commands say it in the echo area
     * when run, and the menus and palette gray their rows with it ({@link AdeSessions#unavailable}, KBD-04). Cheap: FX
     * state only, no git. FX thread.
     */
    @Nullable
    String reason(String command) {
        return COMMANDS.contains(command) ? whyNot(command) : null;
    }

    /** The header's commands, whose reasons {@link #reason} gives. */
    static final java.util.Set<String> COMMANDS = java.util.Set.of(
            AdeSessions.SESSION_REVIEW,
            AdeSessions.SESSION_OPEN_IN_IDE,
            AdeSessions.COMMIT,
            AdeSessions.MERGE,
            AdeSessions.CHERRY_PICK,
            AdeSessions.PUSH,
            AdeSessions.HAND_OFF_TO_WORKTREE,
            AdeSessions.HAND_OFF_TO_PROJECT);

    /**
     * {@link #reason} for chat {@code id} whether or not the focused side shows it: a recap button's chat, which may be
     * the other side's in the split view. FX thread.
     */
    @Nullable
    String reasonFor(String command, String id) {
        if (!COMMANDS.contains(command)) {
            return null;
        }
        AdeChat chat = chats.get(id);
        SessionRecord r = chat == null ? null : host.record(id).orElse(null);
        if (chat == null || r == null) {
            return tr("ade.session.noneOpen");
        }
        return whyNot(command, chat, r);
    }

    private @Nullable String whyNot(String command) {
        String id = sides.focused.shownId;
        AdeChat chat = id == null ? null : chats.get(id);
        SessionRecord r = chat == null || sides.focused.view == null
                ? null
                : host.record(chat.id).orElse(null);
        if (chat == null || r == null) {
            return tr("ade.session.noneOpen");
        }
        return whyNot(command, chat, r);
    }

    private @Nullable String whyNot(String command, AdeChat chat, SessionRecord r) {
        if (command.equals(AdeSessions.SESSION_REVIEW) || command.equals(AdeSessions.SESSION_OPEN_IN_IDE)) {
            return null;
        }
        if (command.equals(AdeSessions.COMMIT)) {
            // A worktree session or one in its project folder alike; never while its turn still writes files.
            if (chat.transcript().busy()) {
                return tr("ade.back.turnRunning");
            }
            return waysBack.busy() ? tr("ade.back.underWay") : null;
        }
        boolean inTree = AdeSessionHeader.inWorktree(r);
        boolean handOff =
                command.equals(AdeSessions.HAND_OFF_TO_WORKTREE) || command.equals(AdeSessions.HAND_OFF_TO_PROJECT);
        if (!handOff) {
            // Push acts on a session in its project folder too: on the branch that folder has checked out.
            boolean push = command.equals(AdeSessions.PUSH);
            if (inTree ? r.branch() == null : !push) {
                return tr("ade.back.noWorktree");
            }
            // Push too: it commits the worktree's uncommitted files first, which a running turn is still writing (W1).
            if (chat.transcript().busy()) {
                return tr("ade.back.turnRunning");
            }
            return waysBack.busy() ? tr("ade.back.underWay") : null;
        }
        if (chat.ide != null) {
            return tr("ade.handoff.runsInIde", AdeSessionList.titleOf(r));
        }
        AgentSession session = chat.session;
        if (session == null) {
            return tr("ade.session.noneOpen");
        }
        boolean toWorktree = command.equals(AdeSessions.HAND_OFF_TO_WORKTREE);
        if (toWorktree && inTree) {
            return tr("status.agent.moveAlready", r.branch() == null ? "" : r.branch());
        }
        if (!toWorktree && !inTree) {
            return tr("ade.handoff.notInWorktree");
        }
        if (r.projectFolder().isBlank()) {
            return tr("ade.handoff.noProject");
        }
        if (r.acpSessionId() != null && !session.agent().inProcess()) {
            return tr("status.agent.moveOnlyEditora", session.agent().displayName());
        }
        if (chat.transcript().busy()) {
            return tr("status.agent.moveBusy");
        }
        return waysBack.busy() ? tr("ade.back.underWay") : null;
    }

    /**
     * A way back from the shown chat's worktree, or Push from a chat in its project folder too (its checked-out branch):
     * refused when it cannot act; asked, then run off the FX thread.
     */
    void wayBack(AdeWaysBack.Kind kind) {
        String why = whyNot(
                switch (kind) {
                    case MERGE -> AdeSessions.MERGE;
                    case CHERRY_PICK -> AdeSessions.CHERRY_PICK;
                    case PUSH -> AdeSessions.PUSH;
                });
        if (why != null) {
            host.echo().say(why);
            return;
        }
        AdeChat chat = java.util.Objects.requireNonNull(chats.get(sides.focused.shownId));
        SessionRecord r = host.record(chat.id).orElseThrow();
        // A worktree session's worktree; a session in its project folder (Push only) that folder.
        String tree = AdeSessionHeader.inWorktree(r)
                ? java.util.Objects.requireNonNull(r.worktreeFolder())
                : r.projectFolder();
        Path folder = chat.context(r).folder();
        if (folder == null && tree.isBlank()) {
            host.echo().say(tr("ade.header.noFolder"));
            return;
        }
        goingBack = chat.id;
        waysBack.wayBack(
                r,
                kind,
                folder == null ? Path.of(tree) : folder,
                AdeWaysBackFlow.remembered(host.records(), r.projectFolder()),
                // Asked again once the question is answered: a turn may have started while it was open (W1).
                () -> chat.transcript().busy() ? tr("ade.back.turnRunning") : null,
                went -> wentBack(r, went),
                () -> {
                    if (chat.id.equals(goingBack)) {
                        goingBack = null;
                    }
                });
    }

    /**
     * Commit…: what is uncommitted in the folder the shown session works in (its worktree, or its project folder),
     * committed on its branch after asking, with the files ticked and a message drafted from its title and its last
     * turn. Refused while its turn runs; never pushes. Afterwards the header's counts and the Diff pane read again.
     */
    void commit() {
        commit(null);
    }

    /**
     * Commit… with {@code message} as the dialog's message (review mode's, P8), or the draft from the session's title
     * and the agent's last answer (null). The same refusals and the same dialog as the header's Commit.
     */
    void commit(@Nullable String message) {
        commit(message, made -> {});
    }

    /**
     * As {@link #commit(String)}; {@code outcome} hears on the FX thread whether a commit was made: false when it was
     * refused, cancelled or failed (C2: an objective integrating by a commit).
     */
    void commit(@Nullable String message, java.util.function.Consumer<Boolean> outcome) {
        String why = whyNot(AdeSessions.COMMIT);
        if (why != null) {
            host.echo().say(why);
            outcome.accept(false);
            return;
        }
        AdeChat chat = java.util.Objects.requireNonNull(chats.get(sides.focused.shownId));
        SessionRecord r = host.record(chat.id).orElseThrow();
        Path folder = chat.context(r).folder();
        if (folder == null) {
            host.echo().say(tr("ade.header.noFolder"));
            outcome.accept(false);
            return;
        }
        String reply = chat.transcript().lastReply();
        // The flow says it is finished before it hands on the commit: the outcome waits for both, said once.
        boolean[] made = {false};
        boolean[] said = {false};
        Runnable say = () -> {
            if (!said[0]) {
                said[0] = true;
                outcome.accept(made[0]);
            }
        };
        goingBack = chat.id; // a prompt sent meanwhile waits, as during a way back (W1)
        com.editora.git.GitService.ChangesBase from = AdeLeftBehind.baseOf(r); // Left behind's count (T8): from Git
        waysBack.commit(
                folder,
                message != null
                        ? message
                        : AdeCommit.draft(
                                AdeSessionList.titleOf(r), reply != null && !reply.isBlank() ? reply : r.lastRecap()),
                owner.unsavedUnder(folder),
                () -> {
                    try { // off the FX thread, with the commit's plan
                        return AdeLeftBehind.await(owner::folderChanges, folder, from)
                                .size();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return 0;
                    }
                },
                () -> chat.transcript().busy() ? tr("ade.back.turnRunning") : null,
                done -> {
                    made[0] = true;
                    say.run();
                    // The commit's line in the transcript: the PR pane links the commit to this session by its hash
                    // (T10 of docs/ade-ide-tools.md).
                    for (String hash : AdePrCommits.committed(done.output())) {
                        chat.transcript()
                                .add(new com.editora.session.TranscriptEvent.Line(tr(
                                        "ade.commit.line",
                                        hash,
                                        done.plan().branch(),
                                        AdeCommit.subject(done.answer().message()))));
                    }
                    AdeSessionHeader at = host.headerOf(r.id()); // either side of the split view
                    if (at != null) {
                        at.refresh();
                    }
                    panes.branchChanged(r.id());
                },
                () -> {
                    if (chat.id.equals(goingBack)) {
                        goingBack = null;
                    }
                    javafx.application.Platform.runLater(say); // after a commit handed on in the same call
                });
    }

    /**
     * A merge or cherry-pick landed: the chat is marked as gone back (so "Ready to merge" no longer applies), the echo
     * area offers to archive it, which offers its worktree's removal, and its header and the Diff pane read again.
     */
    private void wentBack(SessionRecord r, AdeWaysBackFlow.WentBack went) {
        SessionRecord.WayBack way = went.style();
        String head = went.done().branchHead();
        host.update(r.id(), x -> x.withMerged(way, head));
        AdeWaysBack.Plan plan = went.plan();
        String key = switch (way) {
            case SQUASH -> "ade.back.squashed";
            case CHERRY_PICK -> "ade.back.picked";
            case MERGE -> "ade.back.merged";
        };
        String said = tr(key, plan.branch(), plan.base(), went.done().landed());
        host.echo()
                .sayWithAction(
                        said,
                        tr("ade.back.archiveAndRemove"),
                        () -> host.record(r.id()).ifPresent(x -> host.archive(x, true)));
        AdeSessionHeader at = host.headerOf(r.id()); // either side of the split view
        if (at != null) {
            at.refresh();
        }
        panes.branchChanged(r.id()); // the Diff pane's Branch scope, when it shows this chat (M6 S12)
    }

    /**
     * Hand off: the shown chat, run here, moves to a new worktree ({@code toWorktree}) or back to its project folder,
     * and goes on there: its agent session resumes in the new folder, with that folder's own services (ADE M2,
     * decision 2). Refused while its turn runs, while an IDE window has unsaved files there, and for an agent that
     * cannot reopen a chat in another folder — as Move Chat to Worktree is.
     */
    void handOff(boolean toWorktree) {
        String why = whyNot(toWorktree ? AdeSessions.HAND_OFF_TO_WORKTREE : AdeSessions.HAND_OFF_TO_PROJECT);
        if (why != null) {
            host.echo().say(why);
            return;
        }
        AdeChat chat = java.util.Objects.requireNonNull(chats.get(sides.focused.shownId));
        SessionRecord r = host.record(chat.id).orElseThrow();
        Path project = Path.of(r.projectFolder());
        Path here = chat.context(r).folder();
        int unsaved =
                owner.unsavedUnder(project) + (here == null || here.startsWith(project) ? 0 : owner.unsavedUnder(here));
        if (unsaved > 0) {
            host.echo().say(tr("status.agent.moveUnsaved", String.valueOf(unsaved)));
            return;
        }
        handingOff = chat.id;
        Runnable over = () -> {
            if (chat.id.equals(handingOff)) {
                handingOff = null;
            }
        };
        if (toWorktree) {
            waysBack.handOffToWorktree(
                    project,
                    AdeSessionList.titleOf(r),
                    moved -> {
                        AdeWorktrees.Made made = java.util.Objects.requireNonNull(moved.made());
                        if (shared.getTrustStore().isTrusted(project)) {
                            shared.getTrustStore().trust(made.folder());
                            shared.saveTrust();
                            windows.broadcastTrustChanged();
                        }
                        host.moveChat(
                                chat,
                                made.folder(),
                                x -> x.withWorktree(made.folder().toString(), made.branch(), made.base())
                                        .withMerged(null, null),
                                tr("ade.handoff.movedToWorktree", made.branch(), moved.files()));
                    },
                    over);
            return;
        }
        String branch = java.util.Objects.requireNonNull(r.branch());
        Path tree = here != null ? here : Path.of(java.util.Objects.requireNonNull(r.worktreeFolder()));
        waysBack.handOffToProject(
                tree,
                branch,
                project,
                moved -> {
                    String said = tr("ade.handoff.movedToProject", project.toString(), moved.files());
                    host.moveChat(
                            chat, project, x -> x.withWorktree(null, null, null).withMerged(null, null), said);
                    // The worktree is left as it was: its removal is offered, through the same path as an archive's.
                    host.echo()
                            .sayWithAction(
                                    said,
                                    tr("ade.handoff.removeWorktree"),
                                    () -> worktrees.offerRemoval(
                                            r,
                                            changed -> {
                                                // The chat works in its project now: its record names no snapshot,
                                                // so the echo area does (W5).
                                                String ref = changed.worktreeSnapshot();
                                                if (ref != null) {
                                                    host.echo().say(tr("ade.worktree.snapshotKept", ref));
                                                }
                                            },
                                            kept -> host.echo().say(kept)));
                },
                over);
    }
}
