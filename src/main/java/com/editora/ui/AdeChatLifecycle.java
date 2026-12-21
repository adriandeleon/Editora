package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.logging.Logger;

import javafx.application.Platform;
import javafx.stage.Window;

import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.AcpJson;
import com.editora.config.AgentSessionHistory;
import com.editora.config.Settings;
import com.editora.config.SharedConfig;
import com.editora.editor.EditorBuffer;
import com.editora.io.AtomicFileWrite;
import com.editora.session.AttentionStats;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionCatalogs;
import com.editora.session.SessionExtras;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The life of the chats one ADE window holds (docs/ade-sessions.md): a chat opened, resumed or started here, a prompt
 * sent to it, a chat moved to another folder, archived, deleted, let go when its record vanished or its IDE window
 * closed, and every chat's agent stopped as the window closes. It owns the window's one {@code disposed} guard, which
 * every other part of the window reads ({@link #disposed}).
 *
 * <p>It holds the window's {@code chats} map with the window, changes the catalog through {@link AdeSessionRecords},
 * and asks {@link Host}, the window, to show what it changed. FX thread.
 */
final class AdeChatLifecycle {

    private static final Logger LOG = Logger.getLogger(AdeChatLifecycle.class.getName());

    /** What the life of a chat asks of the window: the middle column's sides show, and forget, what it changed. */
    interface Host {
        /** Shows {@code chat} as {@code record} on the focused side. */
        void showChat(AdeChat chat, SessionRecord record);

        /** Shows {@code record} on the focused side: its transcript when it runs, else what it is. */
        void show(SessionRecord record);

        /** The focused side shows no chat. */
        void showEmpty();

        /** Chat {@code id} left the window: the side showing it shows the empty state. */
        void unshow(String id);

        /** The focused side lets go of the chat it shows. */
        void detachView();

        /** Runs {@code task} on the other side of the split view, as though it were focused. */
        void onParked(Runnable task);

        /** The composer of the side showing chat {@code id}, or null when none does. */
        @Nullable
        AdeComposer composerOf(String id);

        /** The session header of the side showing chat {@code id}, or null when none does. */
        @Nullable
        AdeSessionHeader headerOf(String id);

        /** Chat {@code id} is gone for good: its kept draft and any plan comment waiting for it go too. */
        void forgetDrafts(String id);

        /** A chat made before the catalog listed it: selected once the list shows it. */
        void selectWhenListed(String id);

        /** Where chat {@code chat} will run changed, or its first prompt went: its composer's chip follows (G18). */
        default void placeChanged(AdeChat chat) {}
    }

    private final WindowManager windows;
    private final SharedConfig shared;
    private final AdeChatOwner owner;
    private final AdeSessionRecords records;
    private final Map<String, AdeChat> chats;
    private final AdeSessionList list;
    private final AdeSides sides;
    private final AdePanes panes;
    private final AdeIdleRelease idle;
    private final AdeChatLogs logs;
    private final AdeWorktreeFlow worktrees;
    private final AdeFirstRun firstRun;
    private final AdeAttention attention;
    private final AdeHeaderActions headerActions;
    private final Supplier<AdeWindow.Echo> echo;
    private final Supplier<@Nullable Window> window;
    private final Host host;

    /** {@code chats} is the window's own map, by record id, which the window's other parts read. */
    AdeChatLifecycle(
            WindowManager windows,
            SharedConfig shared,
            AdeChatOwner owner,
            AdeSessionRecords records,
            Map<String, AdeChat> chats,
            AdeSessionList list,
            AdeSides sides,
            AdePanes panes,
            AdeIdleRelease idle,
            AdeChatLogs logs,
            AdeWorktreeFlow worktrees,
            AdeFirstRun firstRun,
            AdeAttention attention,
            AdeHeaderActions headerActions,
            Supplier<AdeWindow.Echo> echo,
            Supplier<@Nullable Window> window,
            Host host) {
        this.windows = windows;
        this.shared = shared;
        this.owner = owner;
        this.records = records;
        this.chats = chats;
        this.list = list;
        this.sides = sides;
        this.panes = panes;
        this.idle = idle;
        this.logs = logs;
        this.worktrees = worktrees;
        this.firstRun = firstRun;
        this.attention = attention;
        this.headerActions = headerActions;
        this.echo = echo;
        this.window = window;
        this.host = host;
    }

    /** Whether the window has gone: set once, first thing as it closes. */
    private boolean disposed;

    /** Side sessions' notes, their start and the questions about families; set once the window has built it. */
    private @Nullable AdeSideSessions side;

    /** Gives the lifecycle the window's side sessions (docs/ade-side-sessions.md). */
    void sideSessions(AdeSideSessions sideSessions) {
        this.side = sideSessions;
    }

    /** Each chat's Decisions (H9): the note a prompt carries after a compaction; null until the window sets it. */
    private @Nullable AdeDecisions decisions;

    /** Gives the lifecycle the app's Decisions (docs/ade-sessions.md, "Decisions"). */
    void decisions(AdeDecisions kept) {
        this.decisions = kept;
    }

    /**
     * The Decisions note chat {@code id}'s next prompt carries after a compaction (H9), taken so it goes once; null when
     * none is due.
     */
    private @Nullable String decisionsNoteFor(String id) {
        AdeDecisions kept = decisions;
        return kept == null ? null : kept.takeNote(id);
    }

    /** What a chat's life asks of the window's objectives (docs/design/ade/gap-analysis.md §8, §9 O2). */
    interface ObjectiveHooks {
        /** Chat {@code id} sends a prompt: its objective's brief to go with it, taken so it goes once; null for none. */
        @Nullable
        String prompting(String id);

        /** Chat {@code id}, in project {@code projectFolder}, starts for {@code draft}: before its first prompt. */
        void started(String id, String projectFolder, AdeObjectives.Draft draft);

        /**
         * Side session {@code id} of chat {@code parentId} starts, before its agent does: a role of an objective claims
         * it, a reviewer held in Plan mode from its start by {@link #planOnly} (O10).
         */
        default void roleStarting(String id, String parentId) {}

        /** Why chat {@code id}'s prompts wait in the composer, its objective's budget spent (O10); null when they go. */
        default @Nullable String holds(String id) {
            return null;
        }

        /** Stop was pressed on chat {@code id} while its turn ran (C2: its objective is pausing). FX thread. */
        default void stopping(String id) {}

        /** Whether chat {@code id}'s objective is plan only. Any thread. */
        boolean planOnly(String id);

        /**
         * Why chat {@code id}'s objective does not let it use a tool of class {@code tool} now, on {@code file}, as it
         * works in {@code folder} (null: not known), in its agent's words (C9); null when it does. Any thread.
         */
        default @Nullable String limited(
                String id, com.editora.agent.AgentLimits.Tool tool, @Nullable Path folder, @Nullable Path file) {
            return null;
        }

        /**
         * Why chat {@code id}'s objective does not let it read {@code file}, as it works in {@code folder}, in its
         * agent's words (C11); null when it does. Any thread.
         */
        default @Nullable String leftOut(String id, @Nullable Path folder, @Nullable Path file) {
            return null;
        }

        /**
         * Chat {@code id}'s turn began; {@code start} completes with its start checkpoint's tree (the files before the
         * agent acts), or null where none is taken (O5: an objective's base). FX thread.
         */
        default void turnBegan(String id, java.util.concurrent.@Nullable CompletableFuture<@Nullable String> start) {}

        /**
         * Chat {@code id}'s turn ended: {@code trees} its checkpoints, {@code changed} the files its agent wrote through
         * Editora, each null when there are none (O8: what review groups are made of). FX thread.
         */
        default void turnFinished(
                String id, AgentSession.@Nullable TurnTrees trees, AgentChangeSets.@Nullable Turn changed) {}

        /** Chat {@code id}'s turn {@code turn} was done, {@code text} its last reply (C8: a role's report). FX thread. */
        default void replied(String id, int turn, String text) {}
    }

    /** The window's objectives; null while they are switched off. */
    private volatile @Nullable ObjectiveHooks objectiveHooks;

    /** Gives the lifecycle the window's objectives. */
    void objectiveHooks(ObjectiveHooks hooks) {
        this.objectiveHooks = hooks;
    }

    /** The objective brief chat {@code id}'s next prompt carries, taken so it goes once; null when none is due. */
    private @Nullable String objectiveBriefFor(String id) {
        ObjectiveHooks hooks = objectiveHooks;
        return hooks == null ? null : hooks.prompting(id);
    }

    /** What the agents are told of the run configurations the Run pane started; null until the window sets it. */
    private @Nullable AdeRunNotes runNotes;

    /** Gives the lifecycle the window's Run pane notes (docs/ade-side-panes.md, "Run"). */
    void runNotes(AdeRunNotes notes) {
        this.runNotes = notes;
    }

    /**
     * The Run pane's note for chat {@code chat}'s next prompt (what it started in the chat's folder, and how each run
     * is now), marked told; null when there is nothing new.
     */
    private @Nullable String runNoteFor(AdeChat chat, @Nullable SessionRecord known) {
        AdeRunNotes notes = runNotes;
        if (notes == null) {
            return null;
        }
        Path folder = chat.place != null ? chat.place.folder() : known == null ? null : AdeChat.folderOf(known);
        return notes.noteFor(chat.id, folder);
    }

    /** {@code first}, then {@code second}, a blank line between; either may be null. Pure. */
    static @Nullable String joined(@Nullable String first, @Nullable String second) {
        return first == null ? second : second == null ? first : first + "\n\n" + second;
    }

    /** Sessions opened in their project folder after their worktree could not be made again (this window). */
    private final Set<String> openedWithoutWorktree = new HashSet<>();

    /**
     * Whether the window has gone: nothing is opened, started, sent, archived, deleted, let go or shown after it has
     * (ADE full review 2026-12-10, L11). {@link #stop} and {@link #showLive} need no check: the close empties
     * {@code chats}, and nothing puts a chat back once it has.
     */
    boolean disposed() {
        return disposed;
    }

    /** Marks the window gone, as the first step of its close; false when it already was. */
    boolean markDisposed() {
        if (disposed) {
            return false;
        }
        disposed = true;
        return true;
    }

    /**
     * Stops every chat's agent as the window closes, each a step of {@code steps}: forgotten first, so a session's
     * dispose, which reports its activity, does not find the chat and mark it working again (ADE review 2026-12, M1).
     * A chat whose turn ran is recorded idle; the catalog keeps every chat.
     */
    void stopChats(CloseSteps steps) {
        List<AdeChat> given = List.copyOf(chats.values());
        chats.clear();
        for (AdeChat c : given) {
            AgentSession s = c.session;
            if (s != null) {
                steps.run(() -> {
                    try {
                        KeepAwake.set(s, false); // its turn ends with it
                        if (s.transcript().busy()) {
                            records.update(c.id, r -> r.withStatus(SessionRecord.Status.IDLE));
                        }
                    } finally {
                        s.dispose(); // its agent stops; the catalog keeps the chat
                    }
                });
            }
        }
    }

    /**
     * Asks before chat {@code id} goes (archive, delete) when the Terminal pane's terminal of a folder no other chat
     * works in runs something, which its going ends; true goes ahead. Nothing is asked when nothing runs, or when
     * Settings does not ask before ending a busy terminal (ADE review 2026-12 round 2, K1).
     */
    boolean mayEndTerminalsOf(String id, String header, String action) {
        Set<Path> keep = liveFolders(id);
        Path shownFolder = panes.folder(); // the pane keeps the folder it shows; not when that chat is the one going
        if (shownFolder != null && !id.equals(sides.focused.shownId)) {
            keep.add(shownFolder);
        }
        List<String> busy = panes.busyTerminals(keep);
        return busy.isEmpty()
                || Confirm.ask(
                        window.get(),
                        new Confirm.Question(
                                tr("terminal.close.title"), header, "• " + String.join("\n• ", busy), action));
    }

    /** How many of the chats run here have a turn running. */
    int working() {
        int n = 0;
        for (AdeChat c : chats.values()) {
            if (c.session != null && c.session.transcript().busy()) {
                n++;
            }
        }
        return n;
    }

    /**
     * The chat {@code record} is run as now: the one made here, or the IDE window's that runs it live. A chat shown
     * from an IDE window is dropped once that window no longer runs it (a New Session or a resume there replaced it,
     * or the window closed), so it is never sent another chat's prompts (ADE review 2026-12, H1).
     */
    @Nullable
    AdeChat current(SessionRecord record) {
        if (disposed) {
            return null; // a closed window takes no IDE window's chat on, which would keep that window reachable (L11)
        }
        AdeChat chat = chats.get(record.id());
        if (chat != null && chat.ide != null && !AdeChat.runsInIde(chat.ide, record.acpSessionId())) {
            chats.remove(record.id());
            panes.chatsChanged(); // round 2, K6
            chat = null;
        }
        String acp = record.acpSessionId();
        AgentSession own = chat == null ? null : chat.session;
        if (own != null
                && acp != null
                && !own.runsOrStarts(acp)
                && !own.transcript().busy()) {
            // Its agent here is gone (a failed or declined resume, an agent that ended, an idle release) and an IDE
            // window runs the chat now, or is starting it: shown from there, never resumed a second time here, which
            // would put two agents on one session (ADE review 2026-12 round 2, A2).
            AgentCoordinator live = windows.liveIdeChat(acp);
            if (live != null) {
                own.dispose();
                chats.remove(record.id());
                idle.forget(record.id());
                AdeChat fromIde = ideChat(record);
                // As ideWindowClosed does: the panes let go of what only the dropped session held, and a parked side
                // that showed its dead transcript shows the IDE window's (ADE full review 2026-12-10, L10).
                panes.chatsChanged();
                if (fromIde != null && sides.otherShows(record.id()) && !sides.inParked()) {
                    host.onParked(() -> host.showChat(fromIde, record));
                }
                return fromIde;
            }
        }
        return chat != null ? chat : ideChat(record);
    }

    /** The chat an IDE window runs live as {@code record}'s agent session, shown from that window; or null. */
    private @Nullable AdeChat ideChat(SessionRecord record) {
        String acp = record.acpSessionId();
        AgentCoordinator live = acp == null ? null : windows.liveIdeChat(acp);
        if (live == null) {
            return null;
        }
        AdeChat chat = new AdeChat(record.id(), live);
        chats.put(record.id(), chat);
        return chat;
    }

    /**
     * Opens {@code record}: shown when it runs; else its agent session resumes here (a new one if it never ran). A
     * session whose worktree was removed gets it made again first: from its snapshot, or, with none, from its branch
     * after asking. It is never resumed in the project folder unless you choose that (docs/ade-worktrees.md, W3).
     */
    void open(SessionRecord record) {
        open(record, null);
    }

    /** Opens {@code record} as {@link #open(SessionRecord)} does, then sends {@code prompt} to it (O3: an answer). */
    void openThenSend(SessionRecord record, AgentPanel.Outgoing prompt) {
        open(record, prompt);
    }

    /** As {@link #open(SessionRecord)}, then sends {@code thenSend} to it when given (a prompt to a closed chat). */
    private void open(SessionRecord record, AgentPanel.@Nullable Outgoing thenSend) {
        if (disposed) {
            return; // a restore that ended after the window closed (ADE full review 2026-12-10, L4)
        }
        if (worktrees.working(record.id())) {
            echo.get().say(tr("ade.worktree.busy")); // its worktree is being removed or made again (W7)
            return;
        }
        if (current(record) == null && worktreeRemoved(record) && !openedWithoutWorktree.contains(record.id())) {
            Consumer<SessionRecord> restored = back -> {
                records.update(
                        record.id(),
                        r -> r.withWorktree(back.worktreeFolder(), back.branch(), back.baseBranch())
                                .withWorktreeSnapshot(null));
                records.put(back);
                open(back, thenSend);
            };
            Runnable without = () -> {
                openedWithoutWorktree.add(record.id());
                open(record, thenSend);
            };
            if (record.worktreeSnapshot() != null) {
                worktrees.restore(record, restored, without);
            } else {
                worktrees.remake(record, restored, without);
            }
            return;
        }
        AdeChat chat = current(record);
        if (chat != null && !chat.needsResume(record)) {
            host.showChat(chat, record);
            list.select(record.id());
            sides.focused.composer.focusInput();
            if (thenSend != null) {
                sendTo(chat, thenSend);
            }
            return;
        }
        AdeChat made = chat != null
                ? chat
                : chat(
                        record.id(),
                        AdeChat.folderOf(record),
                        AcpAgentRegistry.from(record.agentId()),
                        record.model(),
                        record.mode());
        if (chat == null && AdeWorktreeChoice.neverPrompted(record)) {
            Path project = AdeProjects.pathOf(record.projectFolder());
            if (project != null && AdeWorktrees.inGitRepo(project)) {
                // A session made with no first prompt and left (G18): where it runs is still the composer's choice,
                // set as the project's sessions chose.
                made.runsIn = AdePlaceChip.Choice.of(AdeWorktreeChoice.remembered(records.all(), project));
            }
        }
        host.showChat(made, record);
        list.select(record.id());
        if (record.acpSessionId() == null) {
            sides.focused.composer.focusInput(); // it never ran: the next prompt starts it
            if (thenSend != null) {
                sendTo(made, thenSend);
            }
            return;
        }
        if (resume(made, record, thenSend)) {
            sides.focused.composer.focusInput();
        } else if (thenSend != null) {
            giveBack(made, thenSend);
        }
    }

    /**
     * Resumes {@code made}'s agent session, {@code record}'s, with {@link AgentSession#resume}; then sends {@code
     * thenSend} when given. A chat whose agent was released while idle keeps its transcript on screen and says it is
     * resuming (docs/ade-sessions.md, "Idle release"). False, having said why, when it cannot resume now (the agent
     * is off, or its folder is not trusted). FX thread.
     */
    private boolean resume(AdeChat made, SessionRecord record, AgentPanel.@Nullable Outgoing thenSend) {
        String acp = java.util.Objects.requireNonNull(record.acpSessionId());
        AgentSession session = java.util.Objects.requireNonNull(made.session);
        Settings settings = shared.getSettings();
        if (!settings.isAiEnabled() || !settings.isAgentSupport()) {
            aiOff(); // as send says: no agent process while the agent is off
            return false;
        }
        Path folder = made.place == null ? null : made.place.folder();
        if (folder != null && !trustFor(record.id(), folder)) {
            session.transcript().add(new TranscriptEvent.Line(tr("status.agent.untrusted", folder.toString())));
            return false;
        }
        AgentSessionHistory.Entry entry = new AgentSessionHistory.Entry(
                acp,
                folder == null ? record.projectFolder() : folder.toString(),
                record.title(),
                record.updatedAt() / 1000,
                record.agentId());
        boolean wasReleased = idle.unmarkReleased(record.id());
        SessionRecord.Status before = record.status();
        if (wasReleased) {
            resuming(made, true);
            echo.get()
                    .say(tr(
                            thenSend == null ? "ade.session.resuming" : "ade.session.resumingSend",
                            AdeSessionList.titleOf(record)));
        }
        // A chat shown closed starts with what its log shows; the resume keeps it, or the agent's replay replaces it.
        boolean filled =
                !wasReleased && session.transcript().entries().isEmpty() && logs.fill(record, session.transcript());
        session.resume(entry, wasReleased || filled, failure -> {
            resuming(made, false);
            // A resume is no turn: what the replay reported as working goes back to what the chat was.
            SessionRecord.Status back = before == SessionRecord.Status.WORKING ? SessionRecord.Status.IDLE : before;
            records.update(record.id(), r -> r.status() == SessionRecord.Status.WORKING ? r.withStatus(back) : r);
            if (failure != null) {
                String message =
                        String.valueOf(AgentCoordinator.rootCause(failure).getMessage());
                session.transcript().add(new TranscriptEvent.Line(tr("ade.session.resumeFailed", message)));
                records.update(record.id(), r -> r.withStatus(SessionRecord.Status.FAILED));
                if (wasReleased) {
                    idle.markReleased(record.id()); // tried again, it still keeps what it shows
                }
                if (thenSend != null) {
                    giveBack(made, thenSend);
                }
            } else {
                if (wasReleased) {
                    echo.get()
                            .say(tr(
                                    "ade.session.resumed",
                                    AdeSessionList.titleOf(record))); // not "resuming" for good (M6 S16)
                }
                if (thenSend != null && session.takeStopWhileResuming()) {
                    giveBack(made, thenSend); // stopped while it resumed: the prompt goes back to the composer
                } else if (thenSend != null && chats.get(made.id) == made) {
                    sendTo(made, thenSend);
                }
            }
        });
        return true;
    }

    /** Shows on the side showing {@code chat}, if one does, that its agent is resuming ({@code on}) or back. */
    private void resuming(AdeChat chat, boolean on) {
        AdeComposer side = host.composerOf(chat.id);
        AgentSession session = chat.session;
        if (side != null && session != null) {
            String name = session.agent().displayName();
            side.setAgent(on ? tr("ade.session.resumingAgent", name) : name);
        }
    }

    /** Whether {@code r} worked in a worktree that is gone now: a snapshot, branch or base kept, and no folder. */
    private static boolean worktreeRemoved(SessionRecord r) {
        return !AdeWorktreeCap.hasWorktree(r)
                && (r.worktreeSnapshot() != null
                        || (r.branch() != null && !r.branch().isBlank())
                        || (r.baseBranch() != null && !r.baseBranch().isBlank()));
    }

    /** What this window knows about a session's worktree that git does not (W2, W4). FX thread. */
    AdeWorktreeFlow.Uses worktreeUses() {
        return new AdeWorktreeFlow.Uses() {
            @Override
            public boolean back(SessionRecord record, Path folder) {
                Path tree = folder.toAbsolutePath().normalize();
                AdeChat chat = chats.get(record.id());
                Path at = chat == null || chat.place == null ? null : chat.place.folder();
                if (chat != null
                        && (at == null || at.toAbsolutePath().normalize().startsWith(tree))) {
                    // Opened again since it was archived, and works there: a chat handed off to its project folder
                    // is live, but not in this worktree (merge rehearsal 2026-12-09, clash 16).
                    return true;
                }
                for (Path live : liveFolders()) {
                    if (live.startsWith(tree) || tree.startsWith(live)) {
                        return true; // another chat works there
                    }
                }
                return false;
            }

            @Override
            public boolean shared(SessionRecord record, Path folder) {
                return AdeWorktreeCap.shared(record, records.all());
            }

            @Override
            public List<Path> unsaved(Path folder) {
                List<Path> out = new ArrayList<>();
                for (EditorBuffer b : windows.buffersAtOrUnder(folder)) {
                    Path path = b.getPath();
                    if (path != null && !b.isDisposed() && b.isDirty()) {
                        out.add(path);
                    }
                }
                return out;
            }

            @Override
            public boolean ideWindowOn(Path folder) {
                return windows.ideWindowIn(folder); // a window on a module inside the worktree too (W13)
            }
        };
    }

    /**
     * A chat run here as {@code id}, in {@code folder}, talking to {@code agent}, which is put in {@code model} and
     * {@code mode} each time it starts (null: its own default; docs/ade-sessions.md, "Mode and model").
     */
    private AdeChat chat(
            String id,
            @Nullable Path folder,
            AcpAgentRegistry.AgentDef agent,
            @Nullable String model,
            @Nullable String mode) {
        AdeChatPlace place = new AdeChatPlace(owner, folder, id);
        AgentSession session = place.bind(new AgentSession(place, AtomicFileWrite.systemFileOperations()));
        session.setAgent(agent);
        session.startWith(model, mode);
        session.planLock(() -> {
            ObjectiveHooks hooks = objectiveHooks;
            return hooks != null && hooks.planOnly(id);
        });
        session.limits(new com.editora.agent.AgentLimits.Rule() {
            @Override
            public @Nullable String refusal(com.editora.agent.AgentLimits.Tool tool, @Nullable Path file) {
                ObjectiveHooks hooks = objectiveHooks;
                return hooks == null ? null : hooks.limited(id, tool, session.folder(), file);
            }

            @Override
            public @Nullable String readRefusal(Path file) {
                ObjectiveHooks hooks = objectiveHooks;
                return hooks == null ? null : hooks.leftOut(id, session.folder(), file);
            }
        });
        AdeChat chat = new AdeChat(id, session, place);
        chats.put(id, chat);
        logs.track(id, session.transcript()); // what it shows is written to sessions/<id>.jsonl (U17)
        // A file the agent wrote: the header reads its counts again once the writes are quiet, never per write, and
        // so does the Diff pane when it follows the chat (M6 Windows smoke W3).
        AgentChangeSets changes = session.changes();
        if (changes != null) {
            changes.setOnChanged(() -> Platform.runLater(() -> {
                if (chats.get(chat.id) != chat) {
                    return;
                }
                AdeSessionHeader at = host.headerOf(chat.id); // either side of the split view
                if (at != null) {
                    at.changedSoon();
                }
                list.filesChanged(chat.id); // its row's +/− while it works (P6), read once the writes are quiet
                panes.filesChanged(session);
            }));
        }
        return chat;
    }

    /** The folders the chats this window holds work in, normalized: a side pane's terminal is kept for them. */
    Set<Path> liveFolders() {
        return liveFolders(null);
    }

    /** As {@link #liveFolders()}, leaving chat {@code without} out (null: none). */
    private Set<Path> liveFolders(@Nullable String without) {
        Set<Path> out = new HashSet<>();
        for (AdeChat c : chats.values()) {
            if (c.id.equals(without)) {
                continue;
            }
            AdeChatPlace place = c.place;
            Path f = place != null
                    ? place.folder()
                    : records.record(c.id).map(AdeChat::folderOf).orElse(null);
            if (f != null) {
                out.add(f.toAbsolutePath().normalize());
            }
        }
        return out;
    }

    /**
     * Starts the chat {@code request} asks for: in a worktree of its own when it asks for one (made first; when it
     * cannot be, nothing starts and the echo area offers to start without one), recorded in the catalog, shown, and
     * sent its first prompt if any.
     */
    void start(AdeNewSessionDialog.Request request) {
        start(request, null);
    }

    /**
     * {@link #start(AdeNewSessionDialog.Request)} as a side session of chat {@code parentId} (null: a top chat). A side
     * session's mode and model are its parent's, so they are not kept as the agent's start choices.
     */
    void start(AdeNewSessionDialog.Request request, @Nullable String parentId) {
        start(request, parentId, null);
    }

    /**
     * {@link #start(AdeNewSessionDialog.Request, String)}, titled {@code title} (null: from its first prompt): a
     * proposal the user started (docs/ade-side-sessions.md, "Proposals") keeps the title its agent gave it.
     */
    void start(AdeNewSessionDialog.Request request, @Nullable String parentId, @Nullable String asked) {
        start(request, parentId, asked, null);
    }

    /**
     * Told that the worktree a new session asked for cannot be made: {@code why}, and {@code without}, which starts
     * it in the project folder instead (once, however many places offer it).
     */
    @FunctionalInterface
    interface WorktreeRefused {
        void refused(String why, Runnable without);
    }

    /**
     * {@link #start(AdeNewSessionDialog.Request, String, String)}, with {@code refused} told when the worktree cannot be
     * made (the start screen puts the prompt back and says why under it), besides the echo area's red line and its
     * "Start without a worktree".
     */
    void start(
            AdeNewSessionDialog.Request request,
            @Nullable String parentId,
            @Nullable String asked,
            @Nullable WorktreeRefused refused) {
        // A session started from an issue is titled after it (round-2 idea 10): its pull request's title too.
        AgentMention issue = AdeIssues.issueOf(request.attachments());
        String title = asked != null ? asked : issue != null ? AdeIssues.titleOf(issue) : null;
        if (disposed) {
            return; // a New session dialog answered after the window closed: nothing is started or remembered (L11)
        }
        firstRun.refresh();
        if (!firstRun.isOn()) {
            aiOff(); // no chat that cannot run (U1): the dialog's Start waits for AI too
            return;
        }
        if (parentId == null) {
            rememberStartChoices(request);
        }
        Path folder = request.folder();
        if (!request.hasFirstPrompt()
                && (!request.worktree() || request.branchName().isBlank())
                && folder != null
                && AdeWorktrees.inGitRepo(folder)) {
            // No first prompt: where it runs stays a choice in the composer until one is sent, and a worktree is made
            // then, named from it (G18). The dialog's choice is the chip's to start with. A worktree the dialog named
            // has nothing to wait for: it is made at Start, as before.
            SessionRecord started = startIn(request, null, parentId, null, SessionRecord.StartedBy.USER, false);
            AdeChat chat = started == null ? null : chats.get(started.id());
            if (chat != null && chat.session != null) {
                chat.runsIn = new AdePlaceChip.Choice(request.worktree(), request.branchName(), request.baseBranch());
                host.placeChanged(chat);
            }
            return;
        }
        if (request.worktree() && folder != null) {
            java.util.concurrent.atomic.AtomicBoolean took = new java.util.concurrent.atomic.AtomicBoolean();
            Runnable without = () -> {
                if (took.compareAndSet(false, true)) { // offered by the echo area and the start screen both
                    startIn(request, null, parentId, title, SessionRecord.StartedBy.USER, false);
                }
            };
            Runnable create = () -> {
                if (!disposed) { // the cap's question may outlive the window (L4)
                    worktrees.create(
                            folder,
                            AdeIssues.branchTask(request.prompt(), request.attachments()),
                            request.branchName(),
                            request.baseBranch(),
                            made -> startIn(request, made, parentId, title, SessionRecord.StartedBy.USER, false),
                            why -> {
                                worktrees.refused(why, without);
                                if (refused != null) {
                                    refused.refused(why, without);
                                }
                            });
                }
            };
            AdeWorktreeCap.Over over = AdeWorktreeCap.over(records.all(), folder, liveIds(), AdeWorktreeCap.CAP);
            if (over == null) {
                create.run();
            } else {
                worktrees.makeRoom(over, this::worktreeChanged, create);
            }
            return;
        }
        startIn(request, null, parentId, title, SessionRecord.StartedBy.USER, false);
    }

    /**
     * Whether Fork from here is offered on prompt turn {@code turn} of {@code chat} (H10): a turn of an ADE session that
     * has ended, or one before the latest.
     */
    boolean canForkAt(AdeChat chat, int turn) {
        AgentSession session = chat.session;
        if (session == null || chat.ide != null || disposed) {
            return false;
        }
        TranscriptModel t = session.transcript();
        return turn >= 1 && turn <= t.turn() && !(turn == t.turn() && t.busy());
    }

    /** Starts a fork in the worktree made for it (null: in the parent's folder); its chat, or null when none started. */
    @FunctionalInterface
    private interface ForkStart {
        @Nullable
        AdeChat in(AdeWorktrees.@Nullable Made made);
    }

    /** Where Fork from here's git work runs (tests replace it). */
    static final String FORK_SITE = "AdeChatLifecycle.fork";

    /**
     * Fork from here (H10, docs/ade-transcript.md): a new session as {@code parent} was at the end of prompt turn
     * {@code turn}. It works in a worktree of its own, cut from where the parent's is (its branch, or the checked-out
     * one), whose files are then made what the parent's turn checkpoint holds (H4), and its agent starts with the
     * parent's conversation up to that turn: copied, for an agent that copies one (the Claude Code CLI), else sent as a
     * note with the first prompt. It waits for that prompt, as a new session does. FX thread.
     */
    void forkAt(AdeChat parent, int turn) {
        SessionRecord known = records.record(parent.id).orElse(null);
        if (known == null || !canForkAt(parent, turn)) {
            echo.get().say(tr("ade.fork.why.notYet"));
            return;
        }
        String parentTitle = AdeSessionList.titleOf(known);
        fork(
                parent,
                new Fork(
                        turn,
                        null,
                        tr("ade.fork.title", parentTitle, turn),
                        tr("ade.fork.line", parentTitle, turn),
                        null));
    }

    /**
     * A fork to start.
     *
     * @param turn the prompt turn its agent has the parent's conversation up to; 0 for none of it
     * @param tree the files it starts with, a Git tree of the parent's repository; null for what turn {@code turn} left
     * @param title its title
     * @param line what its transcript says first
     * @param started hears of its session, not prompted yet, and says whether it plans before it edits; null for a
     *     session that does as its mode says
     * @param with the agent and model it starts with (C13); null for the parent's
     * @param prompt its first prompt, sent once its files are there (C13); null for none, the user writes it
     */
    record Fork(
            int turn,
            @Nullable String tree,
            String title,
            String line,
            java.util.function.@Nullable Predicate<SessionRecord> started,
            @Nullable With with,
            @Nullable String prompt) {

        /** With the parent's agent and model, and no prompt yet. */
        Fork(
                int turn,
                @Nullable String tree,
                String title,
                String line,
                java.util.function.@Nullable Predicate<SessionRecord> started) {
            this(turn, tree, title, line, started, null, null);
        }
    }

    /** An agent and one of its models; null for the one it starts with (C13). */
    record With(AcpAgentRegistry.AgentDef agent, @Nullable String model) {}

    /** Starts {@code fork} of {@code parent}: {@link #forkAt}, or from a point of an objective's timeline (C10). */
    void fork(AdeChat parent, Fork fork) {
        int turn = fork.turn();
        AgentSession session = parent.session;
        SessionRecord known = records.record(parent.id).orElse(null);
        if (session == null || known == null || disposed || (turn > 0 && !canForkAt(parent, turn))) {
            echo.get().say(tr("ade.fork.why.notYet"));
            return;
        }
        firstRun.refresh();
        if (!firstRun.isOn()) {
            aiOff();
            return;
        }
        AdeSideSessions.Offer offer = AdeSideSessions.Offer.of(known);
        String parentTitle = AdeSessionList.titleOf(known);
        // A copy needs the message it ends at: without one it would copy the turns after this one too.
        String point = turn == 0 ? null : session.transcript().endPoint(turn);
        boolean copies = session.forksConversation() && known.acpSessionId() != null && point != null;
        String sid = copies ? known.acpSessionId() : null;
        String at = copies ? point : null;
        String note =
                copies || turn == 0 ? "" : AdeForkAt.note(session.transcript().entries(), turn, parentTitle);
        AdeTurnCheckpoints checkpoints = parent.place == null ? null : parent.place.turnCheckpoints();
        Path folder = offer.folder();
        With with = fork.with();
        boolean same = with == null || with.agent() == offer.agent(); // another agent has modes of its own
        AdeNewSessionDialog.Request request = new AdeNewSessionDialog.Request(
                folder,
                with == null ? offer.agent() : with.agent(),
                "",
                folder != null && AdeWorktrees.inGitRepo(folder),
                "",
                offer.base(),
                with != null ? with.model() : session.modelId() != null ? session.modelId() : known.model(),
                !same ? null : session.modeId() != null ? session.modeId() : known.mode(),
                (String) null);
        String title = fork.title();
        ForkStart start = made -> {
            SessionRecord record = startIn(request, made, null, title, SessionRecord.StartedBy.USER, false);
            AdeChat chat = record == null ? null : chats.get(record.id());
            if (chat == null || chat.session == null) {
                return null;
            }
            chat.session.forkFrom(sid, at);
            TranscriptModel t = chat.session.transcript();
            t.add(new TranscriptEvent.Line(fork.line()));
            if (turn == 0) {
                t.add(new TranscriptEvent.Line(tr("ade.timeline.fork.noTalk")));
            } else if (copies) {
                t.add(new TranscriptEvent.Line(tr("ade.fork.copied")));
            } else if (!note.isEmpty()) {
                chat.forkNote = note; // sent with the first prompt, as a rewind's note is
                t.add(new TranscriptEvent.Line(tr("ade.fork.noteLine")));
            }
            if (made == null) {
                t.add(new TranscriptEvent.Line(tr("ade.fork.noWorktree")));
            }
            if (fork.started() != null && fork.started().test(record)) {
                chat.session.startInPlan(); // C10: its objective is gated, as one composed is
                chat.session.afterPlan(request.mode());
            }
            String prompt = fork.prompt();
            if (prompt != null) {
                sendTo(chat, new AgentPanel.Outgoing(prompt, List.of(), false)); // C13
            }
            return chat;
        };
        if (!request.worktree() || folder == null) {
            start.in(null); // no Git repository: it works in the same folder, its files as they are
            return;
        }
        Runnable create = () -> {
            if (disposed) {
                return;
            }
            worktrees.create(
                    folder,
                    title,
                    null,
                    offer.base(),
                    made -> restoreCheckpoint(made, checkpoints, fork, start),
                    () -> start.in(null));
        };
        AdeWorktreeCap.Over over = AdeWorktreeCap.over(records.all(), folder, liveIds(), AdeWorktreeCap.CAP);
        if (over == null) {
            create.run();
        } else {
            worktrees.makeRoom(over, this::worktreeChanged, create);
        }
    }

    /**
     * Makes the files of fork worktree {@code made} those {@code fork} names, else what its turn left (its checkpoint,
     * else the next turn's start), then starts the fork with {@code start}. With no checkpoint, or when git refuses,
     * the worktree keeps its commit's files and the fork's transcript says so.
     */
    private void restoreCheckpoint(
            AdeWorktrees.Made made, @Nullable AdeTurnCheckpoints checkpoints, Fork fork, ForkStart start) {
        AdeWorktrees.Git git = worktrees.git;
        com.editora.perf.OffFx.then(
                FORK_SITE,
                () -> {
                    String tree = fork.tree();
                    if (tree == null && checkpoints != null) {
                        tree = checkpoints.tree(fork.turn(), true);
                        if (tree == null) {
                            tree = checkpoints.tree(fork.turn() + 1, false);
                        }
                    }
                    if (tree == null) {
                        return tr("ade.fork.noCheckpoint");
                    }
                    String failed = AdeTurnCheckpoints.restoreInto(git, made.folder(), tree);
                    return failed == null
                            ? tr(fork.tree() == null ? "ade.fork.files" : "ade.timeline.fork.files")
                            : tr("ade.fork.restoreFailed", failed);
                },
                answer -> {
                    AdeChat chat = start.in(made);
                    String said = answer.value();
                    if (said == null) {
                        said = tr("ade.fork.restoreFailed", String.valueOf(answer.failure()));
                    }
                    if (!said.isEmpty() && chat != null && chat.session != null) {
                        chat.session.transcript().add(new TranscriptEvent.Line(said));
                    }
                });
    }

    /**
     * Starts the side session chat {@code parentId}'s agent asked for with {@code start_session}, once the user said
     * Start (docs/ade-side-sessions.md, S3): titled {@code title}, started by the agent, in a new worktree when
     * {@code request} asks for one, sent its brief, and not shown (the user stays on what they look at; the sidebar
     * lists it under its parent). {@code done} gets its record, or why it did not start: unlike New session, a
     * worktree that cannot be made starts nothing, and nothing is offered instead.
     */
    void startForAgent(
            AdeNewSessionDialog.Request request,
            String parentId,
            String title,
            Consumer<AdeSessionTools.Outcome> done) {
        if (disposed) {
            done.accept(new AdeSessionTools.Outcome(null, "the ADE window closed"));
            return;
        }
        firstRun.refresh();
        if (!firstRun.isOn()) {
            done.accept(new AdeSessionTools.Outcome(null, "AI is turned off in Editora"));
            return;
        }
        Path folder = request.folder();
        if (request.worktree() && folder != null) {
            worktrees.create(
                    folder,
                    title,
                    request.branchName(),
                    request.baseBranch(),
                    made -> done.accept(
                            started(startIn(request, made, parentId, title, SessionRecord.StartedBy.AGENT, true))),
                    why -> done.accept(new AdeSessionTools.Outcome(null, why)));
            return;
        }
        done.accept(started(startIn(request, null, parentId, title, SessionRecord.StartedBy.AGENT, true)));
    }

    /**
     * Starts a role of an objective (O10): side session {@code request} of chat {@code parentId}, titled {@code
     * title}, started by the user and not shown, in {@code tree} when one was made for it (C8), else in the folder the
     * request names. Its record, or null when it did not start.
     */
    @Nullable
    SessionRecord startRole(
            AdeNewSessionDialog.Request request, AdeWorktrees.@Nullable Made tree, String parentId, String title) {
        if (disposed) {
            return null;
        }
        firstRun.refresh();
        if (!firstRun.isOn()) {
            aiOff();
            return null;
        }
        return startIn(request, tree, parentId, title, SessionRecord.StartedBy.USER, true);
    }

    /**
     * Starts the session an objective is handed to (C13): {@code request}, with no prompt yet, shown, in {@code tree},
     * the worktree its earlier lead works in, else in the folder the request names. {@code plans}: it starts in its
     * agent's plan mode. Its record, or null when it did not start.
     */
    @Nullable
    SessionRecord startHandedOff(
            AdeNewSessionDialog.Request request, AdeWorktrees.@Nullable Made tree, String title, boolean plans) {
        if (disposed) {
            return null;
        }
        firstRun.refresh();
        if (!firstRun.isOn()) {
            aiOff();
            return null;
        }
        SessionRecord made = startIn(request, tree, null, title, SessionRecord.StartedBy.USER, false);
        AdeChat chat = made == null ? null : chats.get(made.id());
        if (plans && chat != null && chat.session != null) {
            chat.session.startInPlan();
            chat.session.afterPlan(request.mode());
        }
        return made;
    }

    /** Makes the worktree a role works in (C8), as {@link AdeObjectives.Host#roleWorktree} says. */
    void roleWorktree(
            Path project, String title, String base, Consumer<AdeWorktrees.Made> made, Consumer<String> failed) {
        worktrees.create(project, title, null, base, made, failed);
    }

    private static AdeSessionTools.Outcome started(@Nullable SessionRecord record) {
        return record == null
                ? new AdeSessionTools.Outcome(null, "the ADE window closed, or its chats are not read")
                : new AdeSessionTools.Outcome(record, null);
    }

    /**
     * AI or the AI Agent is off, so no agent runs: says so, with Turn on AI beside it. The ADE has no Settings to send
     * the user to (ADE review 2026-12-10, U1).
     */
    private void aiOff() {
        echo.get().sayWithAction(tr("ade.ai.off.echo"), tr("ade.ai.turnOn"), () -> {
            firstRun.turnOn();
            echo.get().say(tr("ade.ai.turnedOn"));
        });
    }

    /**
     * Whether a new worktree in {@code project} would pass its cap, every worktree a live chat holds counted (a side
     * session an agent asked for is refused then, never asked about). FX thread.
     */
    boolean worktreeCapReached(Path project) {
        return AdeWorktreeCap.over(records.all(), project, liveIds(), AdeWorktreeCap.CAP) != null;
    }

    /** The ids of the chats whose agent runs in a window (here, or an IDE window's): never offered by the cap. */
    Set<String> liveIds() {
        Set<String> out = new HashSet<>();
        chats.forEach((id, c) -> {
            if (c.ide != null
                    || (c.session != null
                            && (c.session.isLive() || c.session.transcript().busy()))) {
                out.add(id);
            }
        });
        return out;
    }

    /** Records a session's worktree as {@code changed} has it (removed into a snapshot, or gone). */
    void worktreeChanged(SessionRecord changed) {
        records.update(
                changed.id(),
                r -> r.withWorktree(changed.worktreeFolder(), changed.branch(), changed.baseBranch())
                        .withWorktreeSnapshot(changed.worktreeSnapshot()));
    }

    /**
     * {@link #start}, in {@code tree} when it was made for the chat (null: in the request's folder itself), as a side
     * session of {@code parentId} when set, started {@code by} the user or the parent's agent. {@code title} names it
     * (null: its first prompt does). A {@code quiet} start is not shown: its first prompt goes to it where it is.
     * Returns its record, or null when nothing started.
     */
    private @Nullable SessionRecord startIn(
            AdeNewSessionDialog.Request request,
            AdeWorktrees.@Nullable Made tree,
            @Nullable String parentId,
            @Nullable String title,
            SessionRecord.StartedBy by,
            boolean quiet) {
        if (disposed) {
            // The window closed while the worktree was made: no chat starts, as its agent would run with no window
            // and its record stay Working (ADE full review 2026-12-10, L4). The worktree is left, named in the log.
            if (tree != null) {
                LOG.info(() -> "The ADE window closed while a worktree was made; left at " + tree.folder()
                        + " on branch " + tree.branch());
            }
            return null;
        }
        Path folder = tree != null ? tree.folder() : request.folder();
        String prompt = request.prompt();
        SessionRecord created = SessionRecord.create(
                request.agent().id(),
                request.folder() == null ? "" : request.folder().toString(),
                // Blank, not the current language's "Untitled": shown as untitled in any language, and retitled by
                // the first prompt whatever the language then (ADE review 2026-12, L4).
                title != null ? title : prompt.isBlank() ? "" : AgentCoordinator.sessionLabel(prompt),
                System.currentTimeMillis());
        SessionRecord made = (tree == null
                        ? created
                        : created.withWorktree(tree.folder().toString(), tree.branch(), tree.base())
                                .withBaseTyped(!request.baseBranch().isBlank()))
                .withModelAndMode(request.model(), request.mode())
                .withExtraFolders(
                        request.extraFolders().stream().map(Path::toString).toList())
                .withParent(parentId, by);
        SessionExtras.IssueLink issue = AdeIssues.link(request.attachments());
        // Started from an issue: its pull request closes it (Open PR).
        SessionRecord record =
                issue == null ? made : made.withExtras(made.extras().withIssue(issue));
        if (!records.isOpen()) {
            return null;
        }
        SessionCatalogs.of(shared).run(c -> {
            try {
                c.add(record);
            } catch (SessionCatalog.FamilyRefused e) {
                // The parent went (archived or deleted) while the worktree was made: the chat starts on its own.
                c.add(record.withParent(null, by));
                Platform.runLater(() -> echo.get().say(tr("ade.newSideSession.startedAlone")));
            }
        });
        records.added(record); // kept until the catalog lists it
        AdeSideSessions family = side;
        if (parentId != null && family != null) {
            family.started(record); // its parent's transcript shows it, and its state as it goes
        }
        if (!quiet) {
            host.selectWhenListed(record.id());
        }
        AdeChat chat = chat(record.id(), folder, request.agent(), request.model(), request.mode());
        AdeObjectives.Draft objective = request.objective();
        ObjectiveHooks hooks = objectiveHooks;
        if (parentId != null && hooks != null) {
            hooks.roleStarting(record.id(), parentId); // an objective's role (O10); a reviewer starts plan-locked
        }
        if (objective != null && hooks != null && chat.session != null) {
            // Composed as an objective (O2): made before the first prompt, which carries its brief. Gated, the chat
            // starts in the agent's plan mode, and an approved plan is implemented in the mode picked.
            hooks.started(record.id(), record.projectFolder(), objective);
            if (objective.gated()) {
                chat.session.startInPlan();
                chat.session.afterPlan(request.mode());
            }
        }
        String fork = request.forkFrom();
        if (fork != null && chat.session != null) {
            // Its agent starts as a copy of the parent's conversation, in its own folder (G6).
            chat.session.forkFrom(fork);
            String parentTitle = parentId == null
                    ? ""
                    : records.record(parentId).map(AdeSessionList::titleOf).orElse("");
            chat.session.transcript().add(new TranscriptEvent.Line(tr("ade.newSideSession.forked", parentTitle)));
        }
        if (tree != null && tree.baseChanges() > 0 && chat.session != null) {
            // Not a failure: the worktree starts from the base's last commit, without the project's uncommitted work.
            chat.session
                    .transcript()
                    .add(new TranscriptEvent.Line(
                            tr("ade.worktree.baseChanges", tree.baseChanges(), tree.base(), tree.branch())));
        }
        if (tree != null) {
            followSetup(chat, tree.folder()); // the worktree's setup, as a step; its first prompt waits for it
        }
        // The first prompt carries what the start screen attached (a pasted screenshot), as a composer's prompt does.
        AgentPanel.Outgoing first = new AgentPanel.Outgoing(prompt, request.attachments(), false);
        if (quiet) {
            list.setRecords(records.all()); // listed under its parent; what the user looks at stays
            if (request.hasFirstPrompt()) {
                sendTo(chat, first);
            }
            return record;
        }
        host.showChat(chat, record);
        list.setRecords(records.all());
        list.selectNew(record.id()); // a filter that would hide it is cleared (ADE UI/UX review 2026-12-11, V4)
        if (request.hasFirstPrompt()) {
            send(first);
        }
        // The keyboard goes to the composer of the side that shows it, after a first prompt too: it stayed on the
        // sidebar's New session button, so the next space opened the dialog again (ADE UI/UX review 2026-12-11, V1).
        // A start in a worktree comes here later, from the worktree's callback: the same.
        sides.focused.composer.focusInput();
        return record;
    }

    /**
     * The New session dialog's mode and model become what a new session of that agent starts in next time
     * ({@link Settings#getAdeStartModes}); the agent's default forgets the choice.
     */
    private void rememberStartChoices(AdeNewSessionDialog.Request request) {
        Settings settings = shared.getSettings();
        String agent = request.agent().id();
        boolean changed = keep(settings.getAdeStartModes(), agent, request.mode());
        if (keep(settings.getAdeStartModels(), agent, request.model()) || changed) {
            shared.saveSettings();
        }
    }

    /**
     * {@code agent} refused mode {@code modeId}: when it is what the New session dialog would start that agent in next,
     * the dialog forgets it (ADE re-check 2026-12-11, observation 2).
     */
    void forgetStartMode(String agent, String modeId) {
        if (shared.getSettings().getAdeStartModes().remove(agent, modeId)) {
            shared.saveSettings();
        }
    }

    /** Puts {@code value} under {@code key} (null removes it); true when that changed {@code map}. */
    private static boolean keep(Map<String, String> map, String key, @Nullable String value) {
        return value == null ? map.remove(key) != null : !value.equals(map.put(key, value));
    }

    /** Sends {@code text} to the chat shown. FX thread. */
    void send(String text) {
        send(new AgentPanel.Outgoing(text, List.of(), false));
    }

    /** Sends {@code prompt}, with what it attached, to the chat shown. FX thread. */
    void send(AgentPanel.Outgoing prompt) {
        if (disposed) {
            return; // a Retry after the window closed: its composer is not cleared, nothing is resumed (L11)
        }
        String id = sides.focused.shownId;
        AdeChat chat = id == null ? null : chats.get(id);
        SessionRecord closed = chat == null && id != null ? records.record(id).orElse(null) : null;
        if (closed != null) {
            sides.focused.composer.setText("");
            open(closed, prompt); // a closed chat shown from its log: the prompt resumes it (U17)
            return;
        }
        if (chat == null) {
            echo.get().say(tr("ade.session.noneOpen"));
            sides.focused.composer.giveBack(prompt);
            return;
        }
        if (chat.transcript().busy()) {
            // A Retry on an old failure, past the composer's busy guard: never a second prompt on one agent session
            // while a turn runs (ADE review 2026-12, L1).
            echo.get().say(tr("ade.session.turnRunning"));
            return;
        }
        sendTo(chat, prompt);
    }

    /**
     * The first prompt of {@code chat}, which chose where it runs in the composer (G18): in the project folder it goes
     * on as any prompt (false). In a new worktree (true), the worktree is made first, named from the prompt and cut
     * from the base chosen, after the cap's question when the project is at its cap; the chat then moves there and
     * the prompt goes. When the worktree cannot be made, the prompt comes back to the composer, the chip shows again,
     * and the echo area says why with Start without a worktree. While it is made, another prompt waits in the
     * composer. FX thread.
     */
    private boolean firstPromptPlaced(AdeChat chat, AgentPanel.Outgoing prompt) {
        if (chat.placing) {
            echo.get().say(tr("ade.place.making"));
            giveBack(chat, prompt);
            return true;
        }
        AdePlaceChip.Choice where = chat.runsIn;
        Settings settings = shared.getSettings();
        if (where == null || !settings.isAiEnabled() || !settings.isAgentSupport()) {
            return false; // AI off: the prompt's own path says so and gives it back; the choice stays
        }
        chat.runsIn = null;
        host.placeChanged(chat);
        SessionRecord known = records.record(chat.id).orElse(null);
        Path project = known == null || known.projectFolder().isBlank() ? null : Path.of(known.projectFolder());
        if (!where.worktree() || project == null || chat.session == null) {
            return false;
        }
        chat.placing = true;
        Runnable create = () -> {
            if (disposed || chats.get(chat.id) != chat) {
                return; // the window closed, or the chat went, during the cap's question
            }
            worktrees.create(
                    project,
                    AdeIssues.branchTask(prompt.text(), prompt.mentions()),
                    where.name(),
                    where.base(),
                    made -> placed(chat, where, made, prompt),
                    why -> notPlaced(chat, where, prompt, why));
        };
        AdeWorktreeCap.Over over = AdeWorktreeCap.over(records.all(), project, liveIds(), AdeWorktreeCap.CAP);
        if (over == null) {
            create.run();
        } else {
            worktrees.makeRoom(over, this::worktreeChanged, create);
        }
        return true;
    }

    /** The worktree {@code chat}'s first prompt asked for was made: the chat moves there and the prompt goes. */
    private void placed(AdeChat chat, AdePlaceChip.Choice where, AdeWorktrees.Made made, AgentPanel.Outgoing prompt) {
        chat.placing = false;
        if (disposed || chats.get(chat.id) != chat) {
            LOG.info(() -> "A session's first worktree was made after it left the window; left at " + made.folder());
            return;
        }
        String line = made.baseChanges() > 0
                ? tr("ade.worktree.baseChanges", made.baseChanges(), made.base(), made.branch())
                : tr("ade.place.moved", made.branch(), made.base());
        moveChat(
                chat,
                made.folder(),
                r -> r.withWorktree(made.folder().toString(), made.branch(), made.base())
                        .withBaseTyped(!where.base().isBlank()),
                line);
        AdeChat moved = chats.get(chat.id);
        if (moved != null) {
            followSetup(moved, made.folder());
            sendTo(moved, prompt);
        }
    }

    /**
     * {@code chat}'s transcript shows the setup of its fresh worktree at {@code folder} as a step (docs/ade-worktrees.md,
     * "Worktree setup"): what it did so far, then each line as it comes. FX thread.
     */
    private void followSetup(AdeChat chat, Path folder) {
        AdeWorktreeSetupFlow setup = worktrees.setup;
        AgentSession session = chat.session;
        if (setup != null && session != null) {
            setup.follow(folder, session.transcript()::add);
        }
    }

    /**
     * Whether {@code prompt} to {@code chat} waits for its worktree's setup, which runs now: the first waits and goes
     * when the setup ends (failed or not), a later one goes back to the composer, a note waits for the next prompt.
     * FX thread.
     */
    private boolean heldForSetup(AdeChat chat, AgentPanel.Outgoing prompt, boolean woken) {
        AdeWorktreeSetupFlow setup = worktrees.setup;
        Path folder = chat.place == null ? null : chat.place.folder();
        if (setup == null || !setup.running(folder)) {
            return false;
        }
        if (woken) {
            return true; // a side session's note or Auto-fix: the next prompt carries it
        }
        String id = chat.id;
        if (setup.hold(folder, () -> {
            AdeChat now = chats.get(id);
            if (!disposed && now != null) {
                sendTo(now, prompt);
            }
        })) {
            echo.get().say(tr("ade.setup.promptWaits"));
            return true;
        }
        echo.get().say(tr("ade.setup.promptBack"));
        giveBack(chat, prompt);
        return true;
    }

    /**
     * The worktree {@code chat}'s first prompt asked for could not be made ({@code why}): the prompt is back in the
     * composer, the chip too, and Start without a worktree sends it in the project folder.
     */
    private void notPlaced(AdeChat chat, AdePlaceChip.Choice where, AgentPanel.Outgoing prompt, String why) {
        chat.placing = false;
        if (disposed || chats.get(chat.id) != chat) {
            return;
        }
        chat.runsIn = where;
        host.placeChanged(chat);
        giveBack(chat, prompt);
        echo.get().error(why);
        echo.get().sayWithAction(why, tr("ade.worktree.startWithout"), () -> {
            if (disposed || chats.get(chat.id) != chat || chat.runsIn == null) {
                return;
            }
            chat.runsIn = null;
            host.placeChanged(chat);
            AdeComposer side = host.composerOf(chat.id);
            if (side != null && side.text().equals(prompt.text())) {
                side.setText(""); // it goes now, as it was written
            }
            sendTo(chat, prompt);
        });
    }

    /** Puts {@code text} back in the composer, when {@code chat} is the one it writes to. */
    void giveBack(AdeChat chat, String text) {
        giveBack(chat, new AgentPanel.Outgoing(text, List.of(), false));
    }

    /** Puts {@code prompt} back in the composer with what it attached, when {@code chat} is the one it writes to. */
    private void giveBack(AdeChat chat, AgentPanel.Outgoing prompt) {
        if (prompt == chat.autofix) {
            // Auto-fix's prompt is never the user's to edit: it could not start (a resume failed or was stopped), which
            // counts as a failed Auto-fix turn and has Auto-fix read the pull request again.
            chat.autofix = null;
            autofixEnded.accept(chat.id, SessionRecord.Status.FAILED);
            return;
        }
        AdeComposer side = host.composerOf(chat.id); // either side of the split view
        if (side != null) {
            side.giveBack(prompt);
        }
    }

    /**
     * Sends {@code prompt} into {@code chat}'s running turn (G4): its agent takes it in at its next step, and the turn
     * goes on with it. The transcript shows it at once, marked "sent during the turn"; what it attached goes as a
     * prompt's does. False, and nothing sent, when the chat cannot take it now: no turn runs, its agent takes no
     * message during one (any agent but the Claude Code CLI), an IDE window runs it, or a hand off holds its prompts.
     * A turn that ended before the agent got it hands {@code prompt} to {@code notTaken} (the queue takes it). FX thread.
     */
    boolean steer(AdeChat chat, AgentPanel.Outgoing prompt, Consumer<AgentPanel.Outgoing> notTaken) {
        AgentSession session = chat.session;
        if (disposed
                || session == null
                || chat.ide != null
                || headerActions.holdsPrompts(chat.id) != null
                || !session.canSteer()) {
            return false;
        }
        String messageId = java.util.UUID.randomUUID().toString();
        String attached = AgentCoordinator.attachedLine(prompt.mentions()).strip();
        TranscriptModel transcript = session.transcript();
        transcript.add(new TranscriptEvent.UserPrompt(prompt.text(), attached.isEmpty() ? null : attached, false)
                .sentAs(messageId, true));
        if (side != null) {
            side.userPrompted(chat.id); // the user is back: notes may start turns again
        }
        session.steer(prompt.text(), prompt.mentions(), messageId)
                .whenComplete((v, error) -> Platform.runLater(() -> {
                    if (error == null) {
                        echo.get().say(tr("ade.steer.sent"));
                        return;
                    }
                    // The turn ended first: the prompt waits in the queue, to go as a turn of its own.
                    transcript.add(new TranscriptEvent.Line(tr("ade.steer.notTaken")));
                    notTaken.accept(prompt);
                }));
        return true;
    }

    /** Sends {@code text} to {@code chat}, shown or not (a plan comment sent as its turn ends). FX thread. */
    void sendTo(AdeChat chat, String text) {
        sendTo(chat, new AgentPanel.Outgoing(text, List.of(), false));
    }

    /**
     * Sends {@code prompt} to {@code chat} with what it attached (read by its place, {@link AdeChatPlace#attachments}),
     * shown or not. FX thread.
     */
    void sendTo(AdeChat chat, AgentPanel.Outgoing prompt) {
        if (disposed) {
            // A plan card's action, a recap reply or a queued prompt after the window closed: it reaches no agent, an
            // IDE window's included, from a window that no longer shows its turn (ADE full review 2026-12-10, L11).
            return;
        }
        String text = prompt.text();
        boolean byAutofix = prompt == chat.autofix; // Auto-fix started it: not the user's prompt either
        boolean woken = prompt == chat.wake || byAutofix; // a side session's note started it (D7): not the user's
        if (byAutofix) {
            chat.autofix = null;
        } else if (woken) {
            chat.wake = null;
        } else if (side != null) {
            side.userPrompted(chat.id); // the user is back: notes may start turns again
        }
        String held = headerActions.holdsPrompts(chat.id);
        ObjectiveHooks budgets = objectiveHooks;
        if (held == null && budgets != null) {
            held = budgets.holds(chat.id); // its objective's budget is spent (O10)
        }
        if (byAutofix && held == null && chat.ide != null) {
            // An IDE window's agent runs it: the turn runs there, through the same path as the composer's.
            SessionRecord running = records.record(chat.id).orElse(null);
            if (running != null && AdeChat.runsInIde(chat.ide, running.acpSessionId())) {
                chat.ide.sendPrompt(text, prompt.mentions());
            }
            return;
        }
        if (woken && (held != null || chat.ide != null)) {
            return; // the notes wait for the next prompt; nothing goes back to the composer
        }
        if (held == null && !woken && firstPromptPlaced(chat, prompt)) {
            return; // its worktree is made first, then the prompt goes (G18)
        }
        if (held == null && heldForSetup(chat, prompt, woken)) {
            return; // the worktree's setup runs: its agent's first turn comes after it
        }
        if (held != null) {
            // Every prompt comes here, a recap reply and a plan card action too: none reaches the agent a hand off
            // is about to end (merge rehearsal 2026-12-09), nor one whose worktree a way back is committing (W1);
            // the text waits in the composer.
            echo.get().say(held);
            giveBack(chat, prompt);
            return;
        }
        SessionRecord known = records.record(chat.id).orElse(null);
        AgentCoordinator ide = chat.ide;
        if (ide != null) {
            if (known == null || !AdeChat.runsInIde(ide, known.acpSessionId())) {
                // The window no longer runs this chat: the prompt is kept, and the chat shown as it now is (H1).
                giveBack(chat, prompt);
                chats.remove(chat.id);
                if (known != null && chat.id.equals(sides.focused.shownId)) {
                    host.show(known);
                }
                return;
            }
            String note = joined(
                    joined(
                            joined(notedForIde(chat.id, chat.rewindNote), runNoteFor(chat, known)),
                            decisionsNoteFor(chat.id)),
                    objectiveBriefFor(chat.id));
            chat.rewindNote = null;
            // The IDE window's agent runs it; both windows show the turn. A rewind's note goes first, as written.
            ide.sendPrompt(note == null ? text : note + "\n\n" + text, prompt.mentions());
            return;
        }
        if (known != null && chat.needsResume(known) && idle.isReleased(chat.id)) {
            // Its agent was released while idle: it resumes from the agent's log, then the prompt goes.
            if (byAutofix) {
                chat.autofix = prompt; // still Auto-fix's turn once resumed
            } else if (woken) {
                chat.wake = prompt; // still the notes' turn once resumed
            }
            if (!resume(chat, known, prompt) && !woken) { // what it attached goes too
                giveBack(chat, prompt);
            }
            return;
        }
        if (woken && known != null && chat.needsResume(known)) {
            return; // shown closed, not released: the notes wait for the user's prompt
        }
        if (known != null && chat.needsResume(known)) {
            // Its agent session is resumed rather than replaced by a new one; the prompt waits in the composer (H2).
            giveBack(chat, prompt);
            if (chat.id.equals(sides.focused.shownId)) {
                open(known);
            }
            return;
        }
        AgentSession session = java.util.Objects.requireNonNull(chat.session);
        Settings settings = shared.getSettings();
        if (!settings.isAiEnabled() || !settings.isAgentSupport()) {
            if (!woken) {
                aiOff();
                giveBack(chat, prompt);
            }
            return;
        }
        Path folder = chat.place == null ? null : chat.place.folder();
        if (woken
                && !session.isLive()
                && folder != null
                && !shared.getTrustStore().isTrusted(folder)) {
            return; // a note never asks the trust question: the user's next prompt does
        }
        if (!session.isLive() && folder != null && !trustFor(chat.id, folder)) {
            echo.get().say(tr("status.agent.untrusted", folder.toString()));
            giveBack(chat, prompt);
            return;
        }
        TranscriptModel transcript = session.transcript();
        AdeSideSessions.Notes notes = side == null ? null : side.notesFor(chat.id);
        if (woken && !byAutofix && notes == null) {
            return; // heard meanwhile: nothing to start a turn for
        }
        // What a rewind put back, then what the Run pane started: shown under the prompt, sent before it.
        String rewound = joined(chat.rewindNote, runNoteFor(chat, known));
        chat.rewindNote = null;
        String forked = chat.forkNote; // Fork from here, for an agent that copies no conversation: sent, not shown
        chat.forkNote = null;
        // After a compaction, the session's Decisions go once, before the prompt; only a line says so under it (H9).
        String decided = decisionsNoteFor(chat.id);
        // An objective's brief (O1): once when made or revised, and again after a compaction; a line says so.
        String briefed = objectiveBriefFor(chat.id);
        String note = joined(joined(joined(forked, withSideNotes(rewound, notes)), decided), briefed);
        String attachedNote = AgentCoordinator.attachedLine(prompt.mentions()).strip(); // "Attached: Foo.java"
        if (decided != null) {
            String sent = tr("ade.decisions.sent");
            attachedNote = attachedNote.isEmpty() ? sent : attachedNote + "\n" + sent;
        }
        if (briefed != null) {
            String sent = tr(
                    com.editora.objective.ObjectiveBrief.onlyPlanChanged(briefed)
                            ? "ade.objective.planSent"
                            : com.editora.objective.ObjectiveBrief.onlyContextChanged(briefed)
                                    ? "ade.objective.contextSent"
                                    : "ade.objective.briefSent");
            attachedNote = attachedNote.isEmpty() ? sent : attachedNote + "\n" + sent;
        }
        if (notes != null) { // the reports are the note cards above: under the prompt, only how many went with it
            String sent = tr("ade.sideNotes.sent", notes.count());
            attachedNote = attachedNote.isEmpty() ? sent : attachedNote + "\n" + sent;
        }
        String shownNote =
                attachedNote.isEmpty() ? rewound : rewound == null ? attachedNote : rewound + "\n" + attachedNote;
        // The prompt's uuid: an agent that keeps its messages under one of Editora's (the Claude Code CLI) gets it,
        // and Rewind to here names the prompt by it (G6). Sent only to such an agent (AcpClient.prompt).
        String messageId = java.util.UUID.randomUUID().toString();
        String label = woken && known != null && !known.title().isBlank()
                ? known.title() // the chat keeps its name: the notes' turn has none
                : AgentCoordinator.sessionLabel(text);
        if (byAutofix) {
            // Not the user's prompt: Auto-fix's, drawn as its card (docs/ade-autofix.md, "The transcript card"), its
            // whole text folded under what it was about. Rewind to here works on it as on any prompt.
            transcript.add(new TranscriptEvent.UserPrompt(text, null, false).byAutofix(chat.autofixAbout));
            records.update(
                    chat.id, r -> r.withStatus(SessionRecord.Status.WORKING).withUpdatedAt(System.currentTimeMillis()));
        } else if (woken) {
            // No prompt of the user's: the turn is the notes' (D7), said as a line where a prompt would be.
            transcript.add(new TranscriptEvent.Line(tr("ade.sideNotes.woke", notes == null ? 0 : notes.count())));
            records.update(
                    chat.id, r -> r.withStatus(SessionRecord.Status.WORKING).withUpdatedAt(System.currentTimeMillis()));
        } else {
            transcript.add(new TranscriptEvent.UserPrompt(text, shownNote, false)
                    .withImages(AgentCoordinator.attachedImages(prompt.mentions()))
                    .sentAs(messageId, false));
            if (transcript.title().isEmpty()) {
                transcript.add(new TranscriptEvent.Title(label));
            }
            records.update(chat.id, r -> {
                SessionRecord next =
                        r.withStatus(SessionRecord.Status.WORKING).withUpdatedAt(System.currentTimeMillis());
                return r.title().isBlank() ? next.withTitle(label) : next;
            });
        }
        session.beginTurn(); // what the agent writes from here on is this turn's, in this chat's own change sets
        ObjectiveHooks objectives = objectiveHooks;
        if (objectives != null) {
            objectives.turnBegan(chat.id, session.startCheckpoint()); // the files before it: an objective's base (O5)
        }
        session.busy(true);
        chat.autofixTurn = byAutofix;
        if (notes != null && side != null) {
            side.heard(chat.id, notes.upTo()); // sent with this prompt: not again
        }
        session.send(label, note == null ? text : note + "\n\n" + text, prompt.mentions(), messageId)
                .whenComplete((stopReason, error) -> Platform.runLater(() -> {
                    session.drainInbox(); // what the agent wrote before the turn ended is shown before its end
                    session.busy(false);
                    AgentChangeSets.Turn changed = session.endTurn(); // the turn's summary, when it changed files
                    ObjectiveHooks hooks = objectiveHooks;
                    if (hooks != null) {
                        hooks.turnFinished(chat.id, session.lastTurn(), changed); // review's record of it (O8)
                    }
                    boolean givenUp = chats.get(chat.id) != chat
                            || (error != null
                                    && AgentCoordinator.rootCause(error) instanceof AgentCoordinator.Abandoned);
                    if (givenUp) {
                        // Given up on purpose (the window closed, the chat was archived or deleted): its agent was
                        // stopped, which fails the prompt. That is no failure to report (ADE review 2026-12, M1).
                        records.update(chat.id, r -> r.withStatus(SessionRecord.Status.IDLE));
                        return;
                    }
                    SessionRecord.Status ended;
                    if (error != null) {
                        String message =
                                String.valueOf(AgentCoordinator.rootCause(error).getMessage());
                        transcript.add(new TranscriptEvent.Failure(message, () -> send(prompt)));
                        echo.get().error(tr("status.agent.failed", message));
                        ended = SessionRecord.Status.FAILED;
                    } else if ("cancelled".equals(stopReason)) {
                        transcript.add(new TranscriptEvent.Line(tr("agent.turnCancelled")));
                        ended = SessionRecord.Status.IDLE;
                    } else {
                        ended = SessionRecord.Status.DONE;
                    }
                    countEvidence(transcript);
                    boolean seen = sides.showing(chat.id);
                    // A background command still running keeps the row working; its end says Done
                    // (backgroundChanged). The turn's reply is unread all the same.
                    SessionRecord.Status shown = rowStatus(ended, session.background());
                    records.update(
                            chat.id,
                            r -> r.withStatus(shown).withUnread(!seen).withUpdatedAt(System.currentTimeMillis()));
                    chat.waiting = false;
                    boolean autofixTurn = chat.autofixTurn;
                    chat.autofixTurn = false;
                    autofixEnded.accept(chat.id, autofixTurn ? ended : null);
                    AgentSession.TurnTrees finished = session.lastTurn();
                    if (hooks != null && ended == SessionRecord.Status.DONE) {
                        String reply = transcript.lastReply();
                        hooks.replied(
                                chat.id, finished == null ? 0 : finished.turn(), reply == null ? "" : reply); // C8
                    }
                    AdeSideSessions sides = side;
                    if (sides != null) {
                        // Its parent's note, if it has one; an Auto-fix turn's waits for the user there (D13).
                        sides.turnEnded(chat.id, ended, transcript.lastReply(), !autofixTurn);
                        // Notes that came while it worked start a turn of their own (D7), once the end's own work
                        // (a queued prompt) is done.
                        Platform.runLater(() -> sides.mayWake(chat.id));
                    }
                    // An Auto-fix turn's Done is said by Auto-fix itself once it read the pull request (pushed, or no
                    // change), so nothing is posted twice; a failure is said as for any turn.
                    if (ended != SessionRecord.Status.IDLE && !(autofixTurn && ended != SessionRecord.Status.FAILED)) {
                        attention.notice(
                                chat,
                                ended == SessionRecord.Status.FAILED
                                        ? AgentAttention.Notice.FAILED
                                        : AgentAttention.Notice.DONE);
                    }
                }));
    }

    /**
     * The status a chat's row shows once a prompt's turn ended {@code ended}: Done stays Working while the agent still
     * runs something in the background ({@code background}). Pure.
     */
    static SessionRecord.Status rowStatus(SessionRecord.Status ended, AcpJson.Background background) {
        return ended == SessionRecord.Status.DONE && background.active() ? SessionRecord.Status.WORKING : ended;
    }

    /**
     * What chat {@code chat}'s agent runs with no prompt's turn changed from {@code was} (OpenCode 2.6.0's "sessions with
     * running background scripts shown as active, not idle"). While a background command or a turn of the agent's own
     * runs, the row says Working; once nothing does and no prompt's turn runs, a row still Working says Done, unread
     * when the chat is not shown, and the end of the agent's own turn is noticed as a prompt's turn is. FX thread.
     */
    void backgroundChanged(AdeChat chat, AgentSession session, AcpJson.Background was) {
        AcpJson.Background now = session.background();
        long at = System.currentTimeMillis();
        if (now.active()) {
            records.update(
                    chat.id,
                    r -> r.status() == SessionRecord.Status.WORKING || r.status() == SessionRecord.Status.NEEDS_YOU
                            ? r
                            : r.withStatus(SessionRecord.Status.WORKING).withUpdatedAt(at));
            return;
        }
        if (!was.active() || session.transcript().busy()) {
            return; // a prompt's turn runs: its end says how it ended
        }
        boolean seen = sides.showing(chat.id);
        records.update(
                chat.id,
                r -> r.status() != SessionRecord.Status.WORKING
                        ? r
                        : r.withStatus(SessionRecord.Status.DONE)
                                .withUnread(!seen)
                                .withUpdatedAt(at));
        if (was.ownTurn()) {
            attention.notice(chat, AgentAttention.Notice.DONE);
        }
    }

    /**
     * Told when a turn sent from this window ends: the chat's id, and how an Auto-fix turn ended (null for any other
     * turn). Set by the window; FX thread.
     */
    private java.util.function.BiConsumer<String, SessionRecord.@Nullable Status> autofixEnded = (id, s) -> {};

    /** Sets what {@link #autofixEnded} tells. */
    void onTurnEnded(java.util.function.BiConsumer<String, SessionRecord.@Nullable Status> told) {
        autofixEnded = told;
    }

    /**
     * Starts an Auto-fix turn on chat {@code id} with {@code text} (docs/ade-autofix.md, "Waking the chat"), shown or
     * not: a chat not run here yet, or whose agent was released while idle, is resumed for it, and a live Claude Code
     * CLI agent started before the switch went on is released and resumed first, so it starts with the deny rules
     * (D5). False when it cannot start now (a turn runs, it waits on the user, a hand off holds its prompts, its folder
     * is not trusted or its worktree was removed): Auto-fix tries again later. FX thread.
     */
    boolean autofix(String id, String text, String about) {
        SessionRecord known = records.record(id).orElse(null);
        if (disposed || known == null || known.archived() || worktrees.working(id)) {
            return false;
        }
        if (headerActions.holdsPrompts(id) != null) {
            return false;
        }
        AdeChat chat = current(known);
        if (chat == null) {
            if (known.acpSessionId() == null || worktreeRemoved(known)) {
                return false; // never ran, or its worktree must be made again: the user opens it
            }
            Path folder = AdeChat.folderOf(known);
            if (folder != null && !shared.getTrustStore().isTrusted(folder)) {
                return false; // Auto-fix never asks the trust question
            }
            chat = chat(id, folder, AcpAgentRegistry.from(known.agentId()), known.model(), known.mode());
            idle.markReleased(id); // not run here yet: resumed for the turn, as a released chat is
        }
        AgentSession session = chat.session;
        if (session == null) {
            return false;
        }
        TranscriptModel t = session.transcript();
        if (t.busy() || t.pendingPermissions() > 0 || chat.waiting || chat.autofix != null) {
            return false;
        }
        Path folder = chat.place == null ? null : chat.place.folder();
        if (chat.ide == null && folder != null && !shared.getTrustStore().isTrusted(folder)) {
            return false;
        }
        Settings settings = shared.getSettings();
        if (!settings.isAiEnabled() || !settings.isAgentSupport()) {
            return false; // no agent process while the agent is off
        }
        if (chat.ide == null && chat.needsResume(known) && !idle.isReleased(id)) {
            idle.markReleased(id); // shown from its log, never resumed: resumed for the turn, as a released chat is
        }
        String acp = known.acpSessionId();
        if (chat.ide == null
                && session.isLive()
                && session.agent().claudeCli()
                && com.editora.agent.AgentGuards.guarded(acp)
                && !com.editora.agent.AgentGuards.startedGuarded(acp)) {
            // Its deny rules are set when the CLI starts (D5): released, it resumes from its session file with them.
            session.dispose();
            idle.markReleased(id);
        }
        AgentPanel.Outgoing out = new AgentPanel.Outgoing(text, List.of(), false);
        chat.autofix = out;
        chat.autofixAbout = about;
        sendTo(chat, out);
        return true;
    }

    /** What a turn started by side sessions' notes alone says after them (D7): no message from the user. */
    static final String WAKE_TEXT = "(No message from the user: this turn was started because side sessions this chat"
            + " started reported, above. Carry on with your task in their light, or end the turn if nothing is left"
            + " to do.)";

    /**
     * Starts a turn on chat {@code parentId} with its side sessions' notes alone (docs/ade-side-sessions.md, D7): when
     * this window runs it, its turn has ended, nothing waits on you, and it has notes its agent has not heard. A chat
     * whose agent was released while idle is resumed for it. True when the turn was started. FX thread.
     */
    boolean wake(String parentId) {
        AdeChat chat = chats.get(parentId);
        AgentSession session = chat == null ? null : chat.session;
        if (disposed || side == null || chat == null || session == null || chat.ide != null) {
            return false;
        }
        TranscriptModel t = session.transcript();
        if (t.busy()
                || t.pendingPermissions() > 0
                || chat.waiting
                || headerActions.holdsPrompts(parentId) != null
                || side.notesFor(parentId) == null) {
            return false;
        }
        SessionRecord known = records.record(parentId).orElse(null);
        if (known == null || known.archived() || (chat.needsResume(known) && !idle.isReleased(parentId))) {
            return false; // shown from its log, not resumed: the notes wait for the user's prompt
        }
        AgentPanel.Outgoing wake = new AgentPanel.Outgoing(WAKE_TEXT, List.of(), false);
        chat.wake = wake;
        sendTo(chat, wake);
        return true;
    }

    /**
     * Chat {@code id}'s side sessions' notes in front of {@code rewound} (a rewind's note), for a prompt going to an
     * IDE window's agent; they count as heard once it is sent.
     */
    private @Nullable String notedForIde(String id, @Nullable String rewound) {
        AdeSideSessions.Notes notes = side == null ? null : side.notesFor(id);
        if (notes != null && side != null) {
            side.heard(id, notes.upTo());
        }
        return withSideNotes(rewound, notes);
    }

    /** {@code notes}' block, then {@code rewound}: what goes in front of the prompt the user typed. Pure. */
    static @Nullable String withSideNotes(@Nullable String rewound, AdeSideSessions.@Nullable Notes notes) {
        if (notes == null) {
            return rewound;
        }
        return rewound == null ? notes.text() : notes.text() + "\n\n" + rewound;
    }

    /**
     * {@link AdeChatOwner#trust} for chat {@code id}: while the question is open the sidebar lists the chat as waiting
     * on you, not under Done (M6 check S9). The dialog is modal, so the mark lives in the list, never in the catalog.
     */
    private boolean trustFor(String id, Path folder) {
        if (shared.getTrustStore().isTrusted(folder)) {
            return true;
        }
        list.setAsking(Set.of(id));
        try {
            // A worktree of an untrusted project asks about the project, once (U6).
            return worktrees.trust(records.record(id).orElse(null), folder, owner::trust);
        } finally {
            list.setAsking(Set.of());
        }
    }

    /** Stops the turn of the chat shown. */
    void stop() {
        String id = sides.focused.shownId;
        AdeChat chat = id == null ? null : chats.get(id);
        if (chat != null) {
            stop(chat);
        }
    }

    /** Stops the turn of {@code chat}, shown or not (a Looks stuck card's Stop, H7). */
    void stop(AdeChat chat) {
        if (chat.transcript().busy()) {
            attentionStats().add(AttentionStats.Kind.STOPPED); // an interruption (H12)
        }
        ObjectiveHooks objectives = objectiveHooks;
        if (objectives != null && chat.transcript().busy()) {
            objectives.stopping(chat.id); // C2: its objective pauses once the turn ends
        }
        if (chat.ide != null) {
            chat.ide.stopTurn();
        } else if (chat.session != null && chat.session.cancel()) {
            // A Stop held until the agent is up says so, and Stop shows it waits, until the turn ends (stopEnded).
            boolean held = chat.session.stopWaitsForStart();
            String line = tr(held ? "ade.session.stoppingOnceStarted" : "ade.session.stopping");
            if (chat.place != null) {
                owner.status(chat.place, line); // the chat's line: it goes when the chat does
            } else {
                echo.get().say(line);
            }
            AdeComposer side = held ? host.composerOf(chat.id) : null;
            if (side != null) {
                side.setStopping(true);
            }
        }
    }

    /** The Attention counts of this window's config folder (H12). */
    AttentionStats attentionStats() {
        return AttentionStats.in(shared.getConfigDir());
    }

    /** A turn ended: one that changed code with no check after it ("Not verified", H6) is counted (H12). */
    private void countEvidence(TranscriptModel transcript) {
        com.editora.session.TurnEvidence.Verdict v =
                AdeTurnEvidence.latest(transcript.entries(), transcript.lastReply());
        if (v != null && v.chip() == com.editora.session.TurnEvidence.Chip.NOT_VERIFIED) {
            attentionStats().add(AttentionStats.Kind.NOT_VERIFIED);
        }
    }

    /**
     * The turn of {@code chat} ended: the line of a Stop that waited for the agent to start goes, unless another line
     * was said since. FX thread.
     */
    void stopEnded(AdeChat chat) {
        String line = tr("ade.session.stoppingOnceStarted");
        if (chat.place != null) {
            owner.unsay(chat.place, line);
        } else {
            echo.get().unsay(line);
        }
    }

    /**
     * Moves {@code chat} to {@code folder} and goes on there: the record changes as {@code change} says (through the
     * catalog's ordered write chain), the old agent ends and releases its folder's services, and a new place in
     * {@code folder} resumes the same agent session, so the chat continues with what it said. {@code line} is added
     * to the transcript once it has. FX thread.
     */
    void moveChat(AdeChat chat, Path folder, UnaryOperator<SessionRecord> change, String line) {
        if (disposed || chats.get(chat.id) != chat || chat.session == null) {
            return;
        }
        SessionRecord before = records.record(chat.id).orElse(null);
        if (before == null) {
            return;
        }
        SessionRecord after = change.apply(before);
        records.update(chat.id, change);
        records.put(after);
        AgentSession old = chat.session;
        AcpAgentRegistry.AgentDef agent = old.agent();
        chats.remove(chat.id);
        boolean shown = chat.id.equals(sides.focused.shownId);
        // The focus may have moved to the other side of the split view while the hand off ran.
        boolean shownThere = !shown && sides.otherShows(chat.id);
        if (shown) {
            host.detachView();
        } else if (shownThere) {
            host.onParked(host::detachView);
        }
        old.dispose(); // its agent ends, and its folder's services are released (Place.ended)
        AdeChat moved = chat(chat.id, folder, agent, old.startModelId(), old.startModeId());
        AgentSession session = java.util.Objects.requireNonNull(moved.session);
        if (shown) {
            host.showChat(moved, after);
        } else if (shownThere) {
            host.onParked(() -> host.showChat(moved, after));
        }
        panes.chatsChanged();
        String acp = after.acpSessionId();
        if (acp == null) {
            session.transcript().add(new TranscriptEvent.Line(line));
            return;
        }
        AgentSessionHistory.Entry entry = new AgentSessionHistory.Entry(
                acp, folder.toString(), after.title(), after.updatedAt() / 1000, after.agentId());
        session.resume(entry, failure -> {
            if (failure != null) {
                String message =
                        String.valueOf(AgentCoordinator.rootCause(failure).getMessage());
                session.transcript().add(new TranscriptEvent.Line(tr("ade.session.resumeFailed", message)));
                records.update(chat.id, x -> x.withStatus(SessionRecord.Status.FAILED));
                return;
            }
            session.transcript().add(new TranscriptEvent.Line(line));
        });
    }

    /**
     * Archives {@code record} (its agent stops), with Undo in the echo area; or brings it back. A chat with side
     * sessions asks first whether they go with it, or come back with it (docs/ade-side-sessions.md, "Archive and
     * delete"); those still working are named in the question and stopped.
     */
    void archive(SessionRecord record, boolean archived) {
        if (disposed || !records.isOpen()) { // the catalog stays open after the window closes (L11)
            return;
        }
        List<SessionRecord> with = List.of();
        AdeSideSessions family = side;
        if (family != null) {
            List<SessionRecord> under = family.descendants(record, !archived);
            if (!under.isEmpty()) {
                AdeSideSessions.ArchiveAnswer answer = family.askArchive(record, under, archived);
                if (answer == AdeSideSessions.ArchiveAnswer.CANCEL) {
                    return;
                }
                with = answer == AdeSideSessions.ArchiveAnswer.ALL ? under : List.of();
            }
        }
        if (archived && refusedForIde(record)) {
            return;
        }
        if (archived && with.isEmpty() && !mayStopTurnOf(record)) {
            return; // with its side sessions, the family's question named the ones working
        }
        if (archived
                && !mayEndTerminalsOf(
                        record.id(), tr("ade.terminals.archiveHeader"), tr("ade.terminals.archiveAction"))) {
            return;
        }
        List<SessionRecord> going = new ArrayList<>();
        going.add(record);
        for (SessionRecord child : with) {
            if (!archived
                    || (!refusedForIde(child)
                            && mayEndTerminalsOf(
                                    child.id(),
                                    tr("ade.terminals.archiveHeader"),
                                    tr("ade.terminals.archiveAction")))) {
                going.add(child);
            }
        }
        for (SessionRecord r : going) {
            if (archived) {
                letGo(r);
            } else {
                worktrees.archiveUndone(r.id()); // a removal still to ask is dropped (round 2 W2)
            }
            SessionCatalogs.of(shared).run(c -> c.archive(r.id(), archived));
        }
        if (archived) {
            Runnable undo = () -> {
                for (SessionRecord r : going) {
                    worktrees.archiveUndone(r.id());
                    SessionCatalogs.of(shared).run(c -> c.archive(r.id(), false));
                }
            };
            String said = going.size() == 1
                    ? tr("ade.session.archived", AdeSessionList.titleOf(record))
                    : tr("ade.archiveFamily.archived", AdeSessionList.titleOf(record), going.size() - 1);
            echo.get().sayWithAction(said, tr("ade.undo"), undo);
            for (SessionRecord r : going) {
                worktrees.offerRemoval(
                        r,
                        this::worktreeChanged,
                        kept -> echo.get() // the Undo stays offered, and says it is the archive's (V7)
                                .sayWithAction(
                                        tr("ade.session.archivedKept", AdeSessionList.titleOf(r)),
                                        tr("ade.undo"),
                                        undo));
            }
        } else {
            echo.get().say(tr("ade.session.unarchived", AdeSessionList.titleOf(record)));
        }
    }

    /**
     * Asks before archiving {@code record} while its turn runs here: archiving stops its agent mid-turn, as closing the
     * window does, which asks too (ADE full review 2026-12-10, L6). True goes ahead; nothing is asked when no turn
     * runs.
     */
    private boolean mayStopTurnOf(SessionRecord record) {
        AdeChat chat = chats.get(record.id());
        AgentSession s = chat == null ? null : chat.session;
        return s == null
                || !s.transcript().busy()
                || Confirm.ask(
                        window.get(),
                        tr("ade.session.archiveWorking.title"),
                        tr("ade.session.archiveWorking.message", AdeSessionList.titleOf(record)),
                        tr("ade.session.archiveWorking.action"));
    }

    /**
     * Lets go of the chats whose record was listed in {@code before} and is gone now: deleted elsewhere (an IDE
     * window's Chats list), so nothing would show their agent while it ran on (ADE full review 2026-12-10, L1). A chat
     * whose record was never listed is left alone, as it may be starting: {@link AdeSessionRecords#added} keeps it in
     * the records, even when a listing written before its add is heard after it started.
     */
    void letGoVanished(List<SessionRecord> before) {
        if (chats.isEmpty() || before.isEmpty()) {
            return;
        }
        Set<String> now = new HashSet<>();
        for (SessionRecord r : records.all()) {
            now.add(r.id());
        }
        for (SessionRecord r : before) {
            if (!now.contains(r.id()) && chats.containsKey(r.id())) {
                host.forgetDrafts(r.id());
                letGo(r);
            }
        }
    }

    /**
     * Deletes chat {@code record}'s turn checkpoints (H4), off the FX thread: through its live place's when it has one,
     * else through its folder. Best effort: a folder already gone keeps them until the repository is cleaned.
     */
    static void dropCheckpoints(SessionRecord record, @Nullable AdeChat chat) {
        AdeTurnCheckpoints live = chat == null || chat.place == null ? null : chat.place.turnCheckpoints();
        Path folder = AdeChat.folderOf(record);
        AdeTurnCheckpoints going = live != null
                ? live
                : folder == null ? null : new AdeTurnCheckpoints(AdeWorktrees.SYSTEM, folder, record.id());
        if (going != null) {
            Thread.ofVirtual().name("ade-turn-checkpoints-drop").start(going::removeAll);
        }
    }

    /** The chat is archived: its agent stops, and it leaves the middle column. */
    void letGo(SessionRecord record) {
        if (disposed) {
            return; // a hand off or a way back that ended after the window closed: its sides show nothing new (L11)
        }
        AdeChat chat = chats.remove(record.id());
        if (chat != null && chat.session != null) {
            chat.session.dispose();
        }
        dropCheckpoints(record, chat); // what Rewind could go back to goes with the chat (H4)
        com.editora.browser.ChatBrowsers.chatEnded(record.id()); // its browser tab closes (docs/ade-browser.md)
        host.unshow(record.id()); // whichever side shows it
        panes.chatsChanged();
    }

    /**
     * Deletes a chat for good, after asking; a live one's agent ends first. A chat with side sessions asks with a box
     * to delete them too, off by default; those kept become top chats (D9).
     */
    void delete(SessionRecord record) {
        if (disposed || !records.isOpen() || refusedForIde(record)) { // asks nothing of a closed window (L11)
            return;
        }
        AdeSideSessions family = side;
        List<SessionRecord> under = new ArrayList<>();
        if (family != null) {
            under.addAll(family.descendants(record, false));
            under.addAll(family.descendants(record, true));
        }
        boolean withThem;
        if (family != null && !under.isEmpty()) {
            Optional<Boolean> answer = family.askDelete(record, under);
            if (answer.isEmpty()) {
                return;
            }
            withThem = answer.get();
        } else {
            withThem = false;
            if (!Confirm.ask(
                    window.get(),
                    tr("ade.session.delete.title"),
                    tr("ade.session.delete.message", AdeSessionList.titleOf(record)),
                    tr("ade.session.delete.action"))) {
                return;
            }
        }
        if (!mayEndTerminalsOf(record.id(), tr("ade.terminals.deleteHeader"), tr("ade.session.delete.action"))) {
            return;
        }
        List<SessionRecord> going = new ArrayList<>();
        going.add(record);
        if (withThem) {
            for (SessionRecord child : under) {
                if (!refusedForIde(child)
                        && mayEndTerminalsOf(
                                child.id(), tr("ade.terminals.deleteHeader"), tr("ade.session.delete.action"))) {
                    going.add(child);
                }
            }
        }
        List<String> ids = new ArrayList<>();
        for (SessionRecord r : going) {
            ids.add(r.id());
            host.forgetDrafts(r.id());
            records.forget(r.id());
            if (family != null) {
                family.forget(r.id());
            }
            AdeChat chat = chats.remove(r.id());
            if (chat != null && chat.session != null) {
                chat.session.dispose(); // a live chat's agent ends with it
            }
            dropCheckpoints(r, chat); // and its turn checkpoints (H4)
            com.editora.browser.ChatBrowsers.chatEnded(r.id()); // and its browser tab
            host.unshow(r.id());
        }
        panes.chatsChanged();
        // One write: the side sessions kept are top chats in it (SessionCatalog#deleteAll).
        SessionCatalogs.of(shared).run(c -> c.deleteAll(ids));
        // And from the mirror an older build reads after a downgrade (docs/ade-sessions.md).
        for (SessionRecord r : going) {
            String acpId = r.acpSessionId();
            if (acpId != null) {
                shared.agentSessions(h -> h.remove(acpId));
            }
        }
        // The chat is gone: only its worktree is left to decide. Its snapshot stays in the repository, named in the
        // echo area, for work you want back by hand.
        for (SessionRecord r : going) {
            worktrees.offerRemoval(
                    r,
                    changed -> {
                        String ref = changed.worktreeSnapshot();
                        if (ref != null) {
                            echo.get().say(tr("ade.worktree.snapshotKept", ref));
                        }
                    },
                    kept -> echo.get().say(kept));
        }
    }

    /**
     * Whether {@code record} is refused an archive or a delete here because an IDE window's AI Agent panel runs it:
     * the ADE does not own that agent, so the chat would run on with no record (ADE review 2026-12, L3). Says so.
     */
    private boolean refusedForIde(SessionRecord record) {
        AdeChat chat = current(record);
        if (chat == null || chat.ide == null) {
            return false;
        }
        echo.get().say(tr("ade.session.runsInIde", AdeSessionList.titleOf(record)));
        return true;
    }

    /**
     * An IDE window closed: the chats shown from its AI Agent panel are let go now, not at the next show, so the
     * ADE keeps no closed window reachable (ADE review 2026-12, L13). The chat shown is shown again as it now is.
     * FX thread.
     */
    void ideWindowClosed(AgentCoordinator ide) {
        if (disposed) {
            return;
        }
        boolean shownGone = false;
        boolean parkedGone = false;
        boolean dropped = false;
        for (var it = chats.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<String, AdeChat> e = it.next();
            if (e.getValue().ide == ide) {
                it.remove();
                dropped = true;
                shownGone |= e.getKey().equals(sides.focused.shownId);
                parkedGone |= e.getKey().equals(sides.parked.shownId);
            }
        }
        String shown = sides.focused.shownId;
        if (shownGone && shown != null) {
            Optional<SessionRecord> r = records.record(shown);
            if (r.isPresent()) {
                host.show(r.get());
            } else {
                host.showEmpty();
            }
        }
        String other = sides.parked.shownId;
        if (parkedGone && other != null) {
            Optional<SessionRecord> r = records.record(other);
            host.onParked(() -> r.ifPresentOrElse(host::show, host::showEmpty)); // the other side's, as it now is
        }
        if (dropped) {
            panes.chatsChanged(); // a folder only those chats worked in lets its terminal go now (round 2, K6)
        }
    }

    /**
     * Shows the chat this window runs live as agent session {@code acpSessionId} and returns true; false when none
     * does (a chat shown from an IDE window's session is that window's, not this one's). An IDE window asks before it
     * resumes a chat, so one chat is never run by two agents (ADE review 2026-12, O1). FX thread.
     */
    boolean showLive(String acpSessionId) {
        for (AdeChat c : chats.values()) {
            AgentSession own = c.session;
            if (own != null && own.runsOrStarts(acpSessionId)) { // starting counts too (A2)
                Optional<SessionRecord> r = records.record(c.id);
                if (r.isPresent()) {
                    host.showChat(c, r.get());
                    list.select(c.id);
                }
                return true;
            }
        }
        return false;
    }

    @Nullable
    AdeChat chatOf(AgentSession session) {
        for (AdeChat c : chats.values()) {
            if (c.session == session) {
                return c;
            }
        }
        return null;
    }
}
