package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import javafx.application.Platform;

import com.editora.agent.AcpJson;
import com.editora.agent.DiffPreview;
import com.editora.mcp.McpBridge;
import com.editora.mcp.McpChats;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Side sessions started by an agent (docs/ade-side-sessions.md, milestone S3): what {@code start_session},
 * {@code send_to_session} and {@code list_sessions} do for a chat of this window, through {@link McpChats}. Each call
 * checks its caller first (the window open, the chat live here and not archived), then acts only within the caller's
 * family. A start is the user's to allow, on a card in the caller's transcript (D2), and is refused, with a reason the
 * agent reads, past the family's {@link #LIVE_CHILDREN}, past the depth (D6), above the caller's mode (D5) or past the
 * project's worktree cap.
 *
 * <p>Calls come on the MCP server's worker threads and wait there; everything they read or change is done on the FX
 * thread.
 */
final class AdeSessionTools {

    /** At most this many of a family's side sessions work or wait on you at once (D4). */
    static final int LIVE_CHILDREN = 4;

    /** How long a start card waits for the user, as an MCP task's proposal does; the relay waits longer. */
    static final long CARD_WAIT_MILLIS = McpBridge.TASK_PROPOSAL_WAIT_MILLIS;

    /** How long a call that asks nothing waits for the FX thread. */
    static final long FX_WAIT_MILLIS = 30_000;

    /** How much of a chat's last message {@code list_sessions} gives, as the note card quotes it. */
    static final int LIST_QUOTE = 400;

    /** The start card's options (docs/ade-side-sessions.md, "Starting a side session"). */
    static final String START_OPTION = "editora.sideSession.start";

    static final String NOT_NOW_OPTION = "editora.sideSession.notNow";

    /**
     * The modes an agent's side session may start in, least permissive first, by agent id: the Claude Code CLI's and
     * the Editora Agent's (Plan &lt; Ask &lt; Edit &lt; Auto) and Claude Code's ACP adapter's. An agent not listed
     * has no known order: its side sessions start in its parent's mode exactly (D5).
     */
    static final Map<String, List<String>> MODE_ORDER = Map.of(
            "claude-cli", List.of("plan", "ask", "edit", "auto"),
            "editora", List.of("plan", "ask", "edit"),
            "claude", List.of("plan", "default", "acceptEdits", "bypassPermissions"));

    /** Why a call is refused: the words the agent reads, and the user's (null: the user sees it elsewhere). */
    enum Why {
        CLOSED(
                "The ADE window that ran this chat is closed: side sessions cannot be started or reached from it.",
                null),
        ARCHIVED("This chat is archived: it starts and reaches no side sessions.", null),
        NOT_LIVE("This chat does not run in the ADE window any more.", null),
        UNKNOWN("No such session in this chat's family. Use list_sessions for the ids.", null),
        FORK(
                "context \"fork\" is offered only in a Claude Code session (agent claude-cli), whose conversation can be"
                        + " copied: start the side session \"fresh\", with a brief that stands on its own.",
                "ade.sideStart.refused.fork"),
        TOO_DEEP(
                "A side session of a side session cannot start its own (at most two levels).",
                "ade.sideStart.refused.tooDeep"),
        LIMIT(
                "This chat's family already has " + LIVE_CHILDREN
                        + " side sessions working or waiting on the user: wait" + " for one to end its turn.",
                "ade.sideStart.refused.limit"),
        MODE("", "ade.sideStart.refused.mode"),
        WORKTREE_CAP(
                "The project has as many session worktrees as it may keep: ask the user to archive some, or start"
                        + " the side session with worktree false.",
                "ade.sideStart.refused.worktreeCap"),
        DECLINED(
                "The user said Not now: the side session was not started. Do not ask again unless the user wants it.",
                null),
        NO_ANSWER("The user did not answer the start card in time: the side session was not started.", null),
        FAILED("", "ade.sideStart.refused.failed"),
        ARCHIVED_CHILD("That side session is archived: only the user can bring it back.", null);

        final String agentWords;
        final @Nullable String userKey;

        Why(String agentWords, @Nullable String userKey) {
            this.agentWords = agentWords;
            this.userKey = userKey;
        }
    }

    /** What the window does for these tools. FX thread. */
    interface Host {
        /** Whether the window has closed. */
        boolean closed();

        /** The catalog, or null while it is not read. */
        @Nullable
        SessionCatalog catalog();

        /** Chat {@code id} as the window has it (it may be newer than the catalog's). */
        Optional<SessionRecord> record(String id);

        /** Chat {@code id}'s agent session when this window runs it, else null. */
        @Nullable
        AgentSession live(String id);

        /** Whether a new worktree in {@code project} would pass the project's cap (docs/ade-worktrees.md). */
        boolean worktreeCapReached(Path project);

        /**
         * Starts the side session {@code request} asks for under {@code parentId}, titled {@code title}, started by its
         * agent and not shown; {@code done} gets its record, or why it did not start.
         */
        void start(AdeNewSessionDialog.Request request, String parentId, String title, Consumer<Outcome> done);

        /**
         * Sends {@code text} to chat {@code childId} as a prompt (resumed first when released), or queues it while
         * a turn runs: what was done ({@code prompted}, {@code queued}), or null when it could not be sent.
         */
        @Nullable
        String prompt(String childId, String text);

        /** Side session {@code childId}'s message to its parent: a note, never a prompt. */
        void noteToParent(String childId, String message);

        // --- the window tools (docs/ade-ccd-gaps-2026-12-11.md, G7) ---------------------------------------------

        /** Whether the side panes follow chat {@code id}: it is the one on screen (the focused side's). */
        boolean panesFollow(String id);

        /**
         * Shows side pane {@code pane} (an {@code AdeWindowState.PANES} id), opening the column when it is hidden. The
         * keyboard stays where it is: an agent never takes it from the user, least of all from a composer they type in.
         */
        void showPane(String pane);

        /** Shows {@code file} at {@code line} (1-based; 0: its top) in the Files pane, shown already. */
        void revealFile(Path file, int line);

        /** Retitles chat {@code id} as its agent asked: the catalog, the sidebar and the header follow. */
        void retitle(String id, String title);

        /** The proposals of this window's chats. */
        AdeProposals proposals();

        /** The folder chat {@code id} works in (its worktree, else its project folder), or null. FX thread. */
        default @Nullable Path folderOf(String id) {
            return null;
        }

        /** {@code folder}'s Git changes against {@code base} ({@code AdeChatOwner.folderChanges}); FX thread. */
        default void changes(
                Path folder,
                com.editora.git.GitService.ChangesBase base,
                Consumer<com.editora.git.GitChanges.Result> done) {
            done.accept(com.editora.git.GitChanges.Result.UNAVAILABLE);
        }
    }

    /**
     * The objective tools' side of the window (O3, docs/design/ade/objectives.md), when it has objectives switched on.
     * FX thread.
     */
    interface ObjectiveTools {
        /** Chat {@code chatId}'s open objective as {@code objective_get} gives it, or why there is none. */
        McpChats.Reply<McpChats.ObjectiveView> objective(String chatId);

        /** Puts {@code ask} on chat {@code chatId}'s open objective: the decision's id once stored, or why not. */
        CompletableFuture<McpChats.Reply<String>> requestDecision(String chatId, McpChats.DecisionAsk ask);

        /** Sets chat {@code chatId}'s open objective's plan (O6): the objective as kept after, or why not. */
        CompletableFuture<McpChats.Reply<McpChats.ObjectiveView>> setPlan(
                String chatId, List<McpChats.PlanStepAsk> steps);

        /** Suggests {@code criteria} for chat {@code chatId}'s objective (C3): how many were new, or why not. */
        CompletableFuture<McpChats.Reply<Integer>> suggestCriteria(String chatId, List<String> criteria);

        /** Gives {@code steps} of chat {@code chatId}'s objective's plan (C8): the objective as kept, or why not. */
        CompletableFuture<McpChats.Reply<McpChats.ObjectiveView>> assign(String chatId, List<McpChats.AssignAsk> steps);

        /** The text of report {@code id} of chat {@code chatId}'s objective (C8), or why there is none. */
        CompletableFuture<McpChats.Reply<String>> report(String chatId, String id);

        /** {@link AdeChatLifecycle.ObjectiveHooks#leftOut}. */
        default @Nullable String leftOut(String chatId, @Nullable Path folder, @Nullable Path file) {
            return null;
        }

        /** {@link AdeChatLifecycle.ObjectiveHooks#limited}. */
        default @Nullable String limited(
                String chatId, com.editora.agent.AgentLimits.Tool tool, @Nullable Path folder, @Nullable Path file) {
            return null;
        }
    }

    /** Set once the window's objectives exist (switched on); null while they do not. */
    private volatile @Nullable ObjectiveTools objectiveTools;

    /** The window's objective tools: offered to its chats' agents from now on. FX thread. */
    void objectiveTools(@Nullable ObjectiveTools tools) {
        objectiveTools = tools;
    }

    /** A start's outcome: the side session's record, or why none started ({@code failure}). */
    record Outcome(
            @Nullable SessionRecord started, @Nullable String failure) {}

    private final Host host;
    private final Executor fx;

    /** A side session's diff against its base ({@code [added, removed]}, null: unknown); blocking, off the FX thread. */
    private final Function<SessionRecord, int @Nullable []> diffStat;

    AdeSessionTools(Host host) {
        this(host, Platform::runLater, child -> AdeSideSessions.diffStat.apply(child));
    }

    AdeSessionTools(Host host, Executor fx, Function<SessionRecord, int @Nullable []> diffStat) {
        this.host = host;
        this.fx = fx;
        this.diffStat = diffStat;
    }

    /** The tools of chat {@code chatId}'s agent, for {@link McpChats#register}. */
    McpChats.Sessions forChat(String chatId) {
        return new McpChats.Sessions() {
            @Override
            public McpChats.Reply<McpChats.Started> start(McpChats.Start request, BooleanSupplier commit)
                    throws InterruptedException {
                return AdeSessionTools.this.start(chatId, request, commit);
            }

            @Override
            public McpChats.Reply<String> send(String session, String message) throws InterruptedException {
                return onFx(() -> AdeSessionTools.this.send(chatId, session, message));
            }

            @Override
            public McpChats.Reply<List<McpChats.Member>> list() throws InterruptedException {
                return AdeSessionTools.this.list(chatId);
            }

            @Override
            public @Nullable String askSite(String host, String url) throws InterruptedException {
                return AdeSessionTools.this.askSite(chatId, host, url);
            }

            @Override
            public McpChats.Reply<String> showPane(String pane, @Nullable String path, int line)
                    throws InterruptedException {
                return onFx(() -> AdeSessionTools.this.showPane(chatId, pane, path, line));
            }

            @Override
            public McpChats.Reply<String> setTitle(String title) throws InterruptedException {
                return onFx(() -> AdeSessionTools.this.setTitle(chatId, title));
            }

            @Override
            public McpChats.Reply<String> propose(McpChats.Proposal proposal) throws InterruptedException {
                return onFx(() -> AdeSessionTools.this.propose(chatId, proposal));
            }

            @Override
            public McpChats.Reply<String> markChapter(String title) throws InterruptedException {
                return onFx(() -> AdeSessionTools.this.markChapter(chatId, title));
            }

            @Override
            public McpChats.Reply<String> reviewEdit(String path, String before, String after, @Nullable String why)
                    throws InterruptedException {
                return AdeSessionTools.this.reviewEdit(chatId, path, before, after, why);
            }

            @Override
            public McpChats.Reply<String> reviewChange(McpBridge.PlannedChange change, @Nullable String why)
                    throws InterruptedException {
                return AdeSessionTools.this.reviewChange(chatId, change, why);
            }

            @Override
            public McpChats.Reply<List<McpBridge.TodoItem>> leftBehind() throws InterruptedException {
                return AdeSessionTools.this.leftBehind(chatId);
            }

            @Override
            public McpChats.Reply<McpChats.Coverage> coverageOfChanges() throws InterruptedException {
                return AdeSessionTools.this.coverageOfChanges(chatId);
            }

            @Override
            public @Nullable String mode() {
                return AdeSessionTools.this.mode(chatId);
            }

            @Override
            public boolean objectives() {
                return objectiveTools != null;
            }

            @Override
            public @Nullable String limited(
                    com.editora.agent.AgentLimits.Tool tool, @Nullable Path folder, @Nullable Path file) {
                ObjectiveTools tools = objectiveTools;
                return tools == null ? null : tools.limited(chatId, tool, folder, file);
            }

            @Override
            public @Nullable String leftOut(@Nullable Path folder, @Nullable Path file) {
                ObjectiveTools tools = objectiveTools;
                return tools == null ? null : tools.leftOut(chatId, folder, file);
            }

            @Override
            public McpChats.Reply<McpChats.ObjectiveView> objective() throws InterruptedException {
                return onFx(() -> {
                    Why refusal = callerRefusal(chatId);
                    ObjectiveTools tools = objectiveTools;
                    if (refusal != null || tools == null) {
                        return refusal != null ? refused(refusal) : McpChats.Reply.refused(NO_OBJECTIVES);
                    }
                    return tools.objective(chatId);
                });
            }

            @Override
            public McpChats.Reply<String> requestDecision(McpChats.DecisionAsk ask) throws InterruptedException {
                return AdeSessionTools.this.requestDecision(chatId, ask);
            }

            @Override
            public McpChats.Reply<McpChats.ObjectiveView> setPlan(List<McpChats.PlanStepAsk> steps)
                    throws InterruptedException {
                return AdeSessionTools.this.setPlan(chatId, steps);
            }

            @Override
            public McpChats.Reply<Integer> suggestCriteria(List<String> criteria) throws InterruptedException {
                return AdeSessionTools.this.suggestCriteria(chatId, criteria);
            }

            @Override
            public McpChats.Reply<McpChats.ObjectiveView> assign(List<McpChats.AssignAsk> steps)
                    throws InterruptedException {
                return stored(chatId, "Editora could not keep the assignments.", t -> t.assign(chatId, steps));
            }

            @Override
            public McpChats.Reply<String> report(String id) throws InterruptedException {
                return stored(chatId, "Editora could not read the report.", t -> t.report(chatId, id));
            }
        };
    }

    /**
     * {@code objective_plan} for chat {@code chatId} (O6): put to its objective on the FX thread, then waited for here
     * until the store has it, so the ids the agent gets are ones a restart keeps.
     */
    McpChats.Reply<McpChats.ObjectiveView> setPlan(String chatId, List<McpChats.PlanStepAsk> steps)
            throws InterruptedException {
        return stored(chatId, "Editora could not keep the plan.", t -> t.setPlan(chatId, steps));
    }

    /**
     * {@code suggest_criteria} for chat {@code chatId} (C3): put to its objective on the FX thread, then waited for here
     * until the store has it.
     */
    McpChats.Reply<Integer> suggestCriteria(String chatId, List<String> criteria) throws InterruptedException {
        return stored(chatId, "Editora could not keep the suggestions.", t -> t.suggestCriteria(chatId, criteria));
    }

    /**
     * What objective tool {@code call} answers chat {@code chatId}: begun on the FX thread, then waited for here, on the
     * server's worker thread, until the store has it; {@code failed} is said when it could not be.
     */
    private <T> McpChats.Reply<T> stored(
            String chatId, String failed, Function<ObjectiveTools, CompletableFuture<McpChats.Reply<T>>> call)
            throws InterruptedException {
        CompletableFuture<McpChats.Reply<T>> stored = new CompletableFuture<>();
        McpChats.Reply<String> asked = onFx(() -> {
            Why refusal = callerRefusal(chatId);
            ObjectiveTools tools = objectiveTools;
            if (refusal != null || tools == null) {
                return refusal != null ? refused(refusal) : McpChats.Reply.refused(NO_OBJECTIVES);
            }
            call.apply(tools)
                    .whenComplete((reply, failure) ->
                            stored.complete(failure != null || reply == null ? McpChats.Reply.refused(failed) : reply));
            return McpChats.Reply.ok("sent");
        });
        if (asked.value() == null) {
            return McpChats.Reply.refused(String.valueOf(asked.refusal()));
        }
        try {
            return stored.get(FX_WAIT_MILLIS, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            return McpChats.Reply.refused("Editora is busy; try again in a moment.");
        } catch (ExecutionException e) {
            return McpChats.Reply.refused(failed);
        }
    }

    /** Why a chat of a window with objectives switched off gets no objective tool's answer. */
    static final String NO_OBJECTIVES = "Objectives are switched off in this Editora window.";

    /**
     * {@code request_decision} for chat {@code chatId} (O3): checked and put to its objective on the FX thread, then
     * waited for here, on the server's worker thread, until the store has it: the id the agent gets is one a restart
     * keeps.
     */
    McpChats.Reply<String> requestDecision(String chatId, McpChats.DecisionAsk ask) throws InterruptedException {
        return stored(chatId, "Editora could not record the decision.", t -> t.requestDecision(chatId, ask));
    }

    /**
     * Chat {@code chatId}'s permission mode now ({@link McpChats.Sessions#mode}): its live agent's, read on the FX thread
     * and waited for here, on the server's worker thread. Null when the chat does not run here, its agent named no
     * mode, or the FX thread did not answer in time: the setting decides then.
     */
    @Nullable
    String mode(String chatId) {
        try {
            return onFx(() -> {
                        AgentSession live = host.live(chatId);
                        String id = live == null ? null : live.modeId();
                        return id == null ? McpChats.Reply.<String>refused("no mode") : McpChats.Reply.ok(id);
                    })
                    .value();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    /**
     * {@code todo_scan} with {@code added_by_session} (T8 of docs/ade-ide-tools.md): what chat {@code chatId}'s
     * change left behind, as its ship track lists it: its folder's Git changes against its base (a worktree session's
     * branch), else what is uncommitted ({@link AdeLeftBehind#baseOf}). Found on the FX thread, waited for here, on the
     * server's worker thread.
     */
    McpChats.Reply<List<McpBridge.TodoItem>> leftBehind(String chatId) throws InterruptedException {
        record Where(Path folder, com.editora.git.GitService.ChangesBase base) {}
        McpChats.Reply<Where> found = onFx(() -> {
            Why refusal = callerRefusal(chatId);
            if (refusal != null) {
                return refused(refusal);
            }
            SessionRecord r = host.record(chatId).orElse(null);
            Path folder = host.folderOf(chatId);
            if (r == null || folder == null) {
                return McpChats.Reply.refused("This session has no folder to read.");
            }
            return McpChats.Reply.ok(new Where(folder, AdeLeftBehind.baseOf(r)));
        });
        Where where = found.value();
        if (where == null) {
            return McpChats.Reply.refused(String.valueOf(found.refusal()));
        }
        List<McpBridge.TodoItem> out = new ArrayList<>();
        for (AdeLeftBehind.Item item : AdeLeftBehind.await(host::changes, where.folder(), where.base())) {
            out.add(new McpBridge.TodoItem(
                    item.file().toString(), item.line(), item.col(), item.marker(), null, null, item.text()));
        }
        return McpChats.Reply.ok(out);
    }

    /**
     * {@code coverage_of_changes} (T2 of docs/ade-ide-tools.md): what chat {@code chatId}'s change added that its
     * folder's coverage report has no hits for, as its Run pane's Untested changes lists it, read against what Left
     * behind reads ({@link AdeLeftBehind#baseOf}). Found on the FX thread; Git and the reports are waited for here, on
     * the server's worker thread.
     */
    McpChats.Reply<McpChats.Coverage> coverageOfChanges(String chatId) throws InterruptedException {
        record Where(Path folder, com.editora.git.GitService.ChangesBase base) {}
        McpChats.Reply<Where> found = onFx(() -> {
            Why refusal = callerRefusal(chatId);
            if (refusal != null) {
                return refused(refusal);
            }
            SessionRecord r = host.record(chatId).orElse(null);
            Path folder = host.folderOf(chatId);
            if (r == null || folder == null) {
                return McpChats.Reply.refused("This session has no folder to read.");
            }
            return McpChats.Reply.ok(new Where(folder, AdeLeftBehind.baseOf(r)));
        });
        Where where = found.value();
        if (where == null) {
            return McpChats.Reply.refused(String.valueOf(found.refusal()));
        }
        return McpChats.Reply.ok(coverage(AdeUntestedChanges.await(host::changes, where.folder(), where.base())));
    }

    /** {@code r} as {@code coverage_of_changes} answers it: paths relative to the session's folder. Pure. */
    static McpChats.Coverage coverage(AdeUntestedChanges.Result r) {
        List<McpChats.CoverageFile> files = new ArrayList<>();
        for (AdeUntestedChanges.FileLines f : r.files()) {
            files.add(new McpChats.CoverageFile(
                    AdeUntestedChanges.where(f.file(), r.folder()), f.lines(), f.stale(), f.inReport()));
        }
        AdeUntestedChanges.Hint hint = r.hint();
        java.time.Instant written = r.written();
        return new McpChats.Coverage(
                r.reports().stream().map(Path::toString).toList(),
                written == null ? 0 : written.toEpochMilli(),
                files,
                hint == null ? null : AdeUntestedChanges.hintForAgent(hint));
    }

    // --- the caller ---------------------------------------------------------------------------------------------

    /** Why chat {@code chatId} may not use the tools now, or null: the window open, the chat live here, not archived. */
    @Nullable
    Why callerRefusal(String chatId) {
        if (host.closed()) {
            return Why.CLOSED;
        }
        SessionRecord caller = host.record(chatId).orElse(null);
        if (caller != null && caller.archived()) {
            return Why.ARCHIVED;
        }
        return caller == null || host.live(chatId) == null ? Why.NOT_LIVE : null;
    }

    private static <T> McpChats.Reply<T> refused(Why why) {
        return McpChats.Reply.refused(why.agentWords);
    }

    // --- start_session ------------------------------------------------------------------------------------------

    /** {@code start_session} for chat {@code callerId}: checks, asks on the card (or not, when allowed), starts. */
    McpChats.Reply<McpChats.Started> start(String callerId, McpChats.Start request, BooleanSupplier commit)
            throws InterruptedException {
        CompletableFuture<McpChats.Reply<McpChats.Started>> answer = new CompletableFuture<>();
        long[] card = {-1};
        fx.execute(() -> {
            try {
                card[0] = askToStart(callerId, request, commit, answer);
            } catch (RuntimeException e) {
                answer.complete(McpChats.Reply.refused(String.valueOf(e.getMessage())));
            }
        });
        try {
            return answer.get(CARD_WAIT_MILLIS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            withdraw(callerId, card); // the client cancelled the call: the card goes, nothing starts
            throw e;
        } catch (TimeoutException e) {
            withdraw(callerId, card);
            return refused(Why.NO_ANSWER);
        } catch (ExecutionException e) {
            return McpChats.Reply.refused(String.valueOf(e.getCause()));
        }
    }

    /** Settles the start card {@code card[0]} unanswered, if it is still up. */
    private void withdraw(String callerId, long[] card) {
        fx.execute(() -> {
            AgentSession live = host.live(callerId);
            if (live != null && card[0] >= 0) {
                live.transcript().settlePermission(card[0], null);
            }
        });
    }

    /**
     * On the FX thread: refuses {@code request} with its reason, or asks the user on a card in the caller's
     * transcript (none when a "Start, and allow for this chat" answer covers it) and starts it on Start; {@code answer}
     * gets the outcome. Returns the card's id, -1 for none.
     */
    long askToStart(
            String callerId,
            McpChats.Start request,
            BooleanSupplier commit,
            CompletableFuture<McpChats.Reply<McpChats.Started>> answer) {
        Plan plan = plan(callerId, request);
        if (plan.refusal() != null) {
            answer.complete(McpChats.Reply.refused(plan.refusal()));
            return -1;
        }
        AgentSession live = java.util.Objects.requireNonNull(host.live(callerId));
        if (live.startsAllowed()) {
            begin(callerId, request, plan, commit, answer);
            return -1;
        }
        return live.askToStart(card(request, plan), chosen -> {
            if (chosen == null) {
                answer.complete(refused(Why.NO_ANSWER));
            } else if (NOT_NOW_OPTION.equals(chosen)) {
                answer.complete(refused(Why.DECLINED));
            } else {
                Plan now = plan(callerId, request); // the family may have changed while the card was up
                if (now.refusal() != null) {
                    answer.complete(McpChats.Reply.refused(now.refusal()));
                } else {
                    begin(callerId, request, now, commit, answer);
                }
            }
        });
    }

    /** Starts the planned side session, unless the client cancelled the call first. FX thread. */
    private void begin(
            String callerId,
            McpChats.Start request,
            Plan plan,
            BooleanSupplier commit,
            CompletableFuture<McpChats.Reply<McpChats.Started>> answer) {
        if (!commit.getAsBoolean()) {
            answer.complete(McpChats.Reply.refused("The call was cancelled; nothing was started."));
            return;
        }
        host.start(plan.startable(), callerId, request.title(), outcome -> {
            SessionRecord made = outcome.started();
            if (made == null) {
                String why = outcome.failure() == null ? "" : outcome.failure();
                say(callerId, Why.FAILED, why);
                answer.complete(McpChats.Reply.refused("The side session could not be started: " + why));
                return;
            }
            answer.complete(McpChats.Reply.ok(new McpChats.Started(
                    made.id(), AdeSessionList.titleOf(made), made.branch(), made.worktreeFolder(), made.mode())));
        });
    }

    /** What a start would be: the request for New session, and its mode; or why it is refused. */
    record Plan(
            AdeNewSessionDialog.@Nullable Request request,
            @Nullable String refusal,
            String where) {
        /** The request of a plan that is not refused. */
        AdeNewSessionDialog.Request startable() {
            return java.util.Objects.requireNonNull(request);
        }
    }

    /** Works out {@code request} for chat {@code callerId}, every rule checked. FX thread. */
    Plan plan(String callerId, McpChats.Start request) {
        Why caller = callerRefusal(callerId);
        if (caller != null) {
            return new Plan(null, caller.agentWords, "");
        }
        SessionRecord parent = host.record(callerId).orElseThrow();
        String forkFrom = forkSource(parent, request.context());
        if (!"fresh".equalsIgnoreCase(request.context()) && forkFrom == null) {
            return refusedPlan(callerId, Why.FORK, Why.FORK.agentWords, "");
        }
        SessionCatalog catalog = host.catalog();
        if (catalog == null) {
            return new Plan(null, "The ADE is still reading its chats; try again in a moment.", "");
        }
        Optional<SessionCatalog.Refusal> link = catalog.refusalForChildOf(callerId);
        if (link.isPresent()) {
            boolean deep = link.get() == SessionCatalog.Refusal.TOO_DEEP || link.get() == SessionCatalog.Refusal.CYCLE;
            return deep
                    ? refusedPlan(callerId, Why.TOO_DEEP, Why.TOO_DEEP.agentWords, "")
                    : new Plan(
                            null,
                            "This chat may not start a side session: "
                                    + link.get().reason() + ".",
                            "");
        }
        if (liveChildren(catalog.family(callerId)) >= LIVE_CHILDREN) {
            return refusedPlan(callerId, Why.LIMIT, Why.LIMIT.agentWords, LIVE_CHILDREN);
        }
        AgentSession live = java.util.Objects.requireNonNull(host.live(callerId));
        String parentMode = live.modeId() != null ? live.modeId() : parent.mode();
        Clamp clamp = clamp(parent.agentId(), parentMode, request.mode());
        if (clamp.refusal() != null) {
            return refusedPlan(callerId, Why.MODE, clamp.refusal(), String.valueOf(request.mode()));
        }
        AdeSideSessions.Offer offer = AdeSideSessions.Offer.of(parent);
        Path folder = offer.folder();
        boolean worktree = request.worktree() && folder != null;
        if (folder != null && worktree && host.worktreeCapReached(folder)) {
            return refusedPlan(callerId, Why.WORKTREE_CAP, Why.WORKTREE_CAP.agentWords, "");
        }
        String base = request.base() != null ? request.base() : offer.base();
        AdeNewSessionDialog.Request made = new AdeNewSessionDialog.Request(
                folder, offer.agent(), request.prompt(), worktree, "", base, parent.model(), clamp.mode(), forkFrom);
        String where = worktree
                ? tr("ade.sideStart.inWorktree", base.isBlank() ? tr("ade.sideStart.checkedOut") : base)
                : tr("ade.sideStart.inFolder");
        String mode = clamp.mode() == null ? "" : " · " + clamp.mode();
        return new Plan(made, null, where + " · " + offer.agent().displayName() + mode);
    }

    /**
     * The agent session a side session of {@code parent} started with {@code context} copies (G6): the parent's own,
     * for {@code "fork"} in a Claude Code session that has one; null for {@code "fresh"}, and for a fork no other agent
     * can make (refused then, with the reason). Pure.
     */
    static @Nullable String forkSource(SessionRecord parent, @Nullable String context) {
        return "fork".equalsIgnoreCase(context) && "claude-cli".equals(parent.agentId()) ? parent.acpSessionId() : null;
    }

    /** A refused plan whose reason the user also reads, in the caller's transcript. */
    private Plan refusedPlan(String callerId, Why why, String agentWords, Object detail) {
        say(callerId, why, detail);
        return new Plan(null, agentWords, "");
    }

    /** Tells the user, in chat {@code callerId}'s transcript, why its agent's side session did not start. FX thread. */
    private void say(String callerId, Why why, Object detail) {
        AgentSession live = host.live(callerId);
        String key = why.userKey;
        if (live != null && key != null) {
            live.transcript().add(new TranscriptEvent.Line(tr("ade.sideStart.refused", tr(key, detail))));
        }
    }

    /** The start card for {@code request}: its title, where and how it runs, the brief, and the three answers. */
    static AcpJson.PermissionRequest card(McpChats.Start request, Plan plan) {
        String brief = request.prompt().strip();
        if (brief.length() > 1_200) {
            brief = brief.substring(0, 1_200).stripTrailing() + "…";
        }
        String title = tr("ade.sideStart.title", request.title());
        AcpJson.ToolCall call = new AcpJson.ToolCall(
                "start_session", title, "other", "pending", List.of(), "", plan.where() + "\n\n" + brief);
        return new AcpJson.PermissionRequest(
                title,
                List.of(
                        new AcpJson.PermissionOption(START_OPTION, tr("ade.sideStart.start"), "allow_once"),
                        new AcpJson.PermissionOption(
                                AgentSession.START_ALLOW_OPTION, tr("ade.sideStart.startAllow"), "allow_always"),
                        new AcpJson.PermissionOption(NOT_NOW_OPTION, tr("ade.sideStart.notNow"), "reject_once")),
                call);
    }

    /** How many of {@code family}'s side sessions work or wait on you (its top chat aside). Pure. */
    static int liveChildren(List<SessionRecord> family) {
        int live = 0;
        for (SessionRecord r : family) {
            if (r.hasParent()
                    && !r.archived()
                    && (r.status() == SessionRecord.Status.WORKING || r.status() == SessionRecord.Status.NEEDS_YOU)) {
                live++;
            }
        }
        return live;
    }

    /** A side session's mode: the one to start it in (null: the agent's own), or why the one asked for is refused. */
    record Clamp(@Nullable String mode, @Nullable String refusal) {}

    /**
     * The mode a side session of a chat of agent {@code agentId} in mode {@code parentMode} starts in, when its agent
     * asks for {@code asked} (null: the parent's): never more permissive than the parent's (D5). Where the agent's
     * modes have no known order, or the parent's mode is not known, only the parent's own mode (or, for a known order,
     * the least permissive) is allowed. Pure.
     */
    static Clamp clamp(String agentId, @Nullable String parentMode, @Nullable String asked) {
        if (asked == null || asked.equals(parentMode)) {
            return new Clamp(parentMode, null);
        }
        List<String> order = MODE_ORDER.get(agentId);
        int want = order == null ? -1 : order.indexOf(asked);
        int have = order == null || parentMode == null ? -1 : order.indexOf(parentMode);
        if (want == 0 || (want > 0 && have >= want)) {
            return new Clamp(asked, null);
        }
        String why = want < 0 && order != null
                ? "Mode \"" + asked + "\" is not one of this agent's (" + String.join(", ", order) + ")."
                : "Mode \"" + asked + "\" is more permissive than this chat's ("
                        + (parentMode == null ? "the agent's default" : parentMode)
                        + "), or not known to be less: a side session never runs in a more permissive mode than its"
                        + " parent. Omit mode to use this chat's.";
        return new Clamp(null, why);
    }

    // --- send_to_session ----------------------------------------------------------------------------------------

    /** {@code send_to_session} for chat {@code callerId}: to one of its side sessions, or to its parent. FX thread. */
    McpChats.Reply<String> send(String callerId, String targetId, String message) {
        Why caller = callerRefusal(callerId);
        if (caller != null) {
            return refused(caller);
        }
        SessionRecord from = host.record(callerId).orElseThrow();
        SessionRecord to = host.record(targetId).orElse(null);
        if (to == null) {
            return refused(Why.UNKNOWN);
        }
        if (callerId.equals(to.parentId())) {
            if (to.archived()) {
                return refused(Why.ARCHIVED_CHILD);
            }
            String done = host.prompt(to.id(), fromParent(from, message));
            return done == null
                    ? McpChats.Reply.refused(
                            "That side session is not open in the ADE window: only the user can open it.")
                    : McpChats.Reply.ok(done);
        }
        if (to.id().equals(from.parentId())) {
            host.noteToParent(callerId, message);
            return McpChats.Reply.ok("noted");
        }
        return refused(Why.UNKNOWN); // outside the family: answered as an unknown id, so nothing is learned
    }

    /** {@code message} as a side session's prompt, marked as from its parent's agent. Pure. */
    static String fromParent(SessionRecord parent, String message) {
        return "<message-from-parent-session title=\""
                + AdeSessionList.titleOf(parent).replace("\"", "'") + "\" id=\""
                + parent.id() + "\">\nWritten by the agent of the chat that started this one, not by the user.\n\n"
                + message.strip() + "\n</message-from-parent-session>";
    }

    // --- list_sessions ------------------------------------------------------------------------------------------

    /** {@code list_sessions} for chat {@code callerId}: its family, diffs read here (off the FX thread). */
    McpChats.Reply<List<McpChats.Member>> list(String callerId) throws InterruptedException {
        McpChats.Reply<List<SessionRecord>> family = onFx(() -> family(callerId));
        List<SessionRecord> members = family.value();
        if (members == null) {
            return McpChats.Reply.refused(String.valueOf(family.refusal()));
        }
        SessionRecord caller = members.stream()
                .filter(r -> r.id().equals(callerId))
                .findFirst()
                .orElseThrow();
        List<McpChats.Member> out = new ArrayList<>();
        for (SessionRecord r : members) {
            int[] lines = r.worktreeFolder() == null ? null : diffStatQuietly(r);
            String recap = r.lastRecap();
            String quote = recap == null ? "" : recap.strip();
            if (quote.length() > LIST_QUOTE) {
                quote = quote.substring(0, LIST_QUOTE).stripTrailing() + "…";
            }
            out.add(new McpChats.Member(
                    r.id(),
                    AdeSessionList.titleOf(r),
                    relation(caller, r),
                    r.archived() ? "archived" : r.status().name().toLowerCase(Locale.ROOT),
                    r.branch(),
                    lines == null ? -1 : lines[0],
                    lines == null ? -1 : lines[1],
                    r.prNumber(),
                    quote));
        }
        return McpChats.Reply.ok(out);
    }

    private int @Nullable [] diffStatQuietly(SessionRecord r) {
        try {
            return diffStat.apply(r);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Chat {@code callerId}'s family as the window has it, the caller checked first. FX thread. */
    McpChats.Reply<List<SessionRecord>> family(String callerId) {
        Why caller = callerRefusal(callerId);
        if (caller != null) {
            return refused(caller);
        }
        SessionCatalog catalog = host.catalog();
        List<SessionRecord> members = new ArrayList<>();
        if (catalog != null) {
            for (SessionRecord r : catalog.family(callerId)) {
                members.add(host.record(r.id()).orElse(r)); // the window's copy may be newer
            }
        }
        if (members.stream().noneMatch(r -> r.id().equals(callerId))) {
            members.addFirst(host.record(callerId).orElseThrow());
        }
        return McpChats.Reply.ok(List.copyOf(members));
    }

    /** What {@code r} is to {@code caller}: {@code self}, {@code parent}, {@code child} or {@code relative}. Pure. */
    static String relation(SessionRecord caller, SessionRecord r) {
        if (r.id().equals(caller.id())) {
            return "self";
        }
        if (r.id().equals(caller.parentId())) {
            return "parent";
        }
        return caller.id().equals(r.parentId()) ? "child" : "relative";
    }

    // --- the window tools (docs/ade-ccd-gaps-2026-12-11.md, G7 and G9) ------------------------------------------

    /** {@code show_pane}'s names for the panes, by the window's own ids where they differ. */
    static String paneId(String name) {
        return "run".equals(name) ? "runTest" : name;
    }

    /**
     * {@code show_pane} for chat {@code callerId}: shows the pane when the caller is the session on screen, never
     * another session, and never moves the keyboard (so never out of a composer the user is typing in). FX thread.
     */
    McpChats.Reply<String> showPane(String callerId, String pane, @Nullable String path, int line) {
        Why caller = callerRefusal(callerId);
        if (caller != null) {
            return refused(caller);
        }
        if (!host.panesFollow(callerId)) {
            return McpChats.Reply.refused("The user is looking at another session, so this session's panes are not"
                    + " on screen; nothing was shown. Mention the pane in your reply instead.");
        }
        SessionRecord r = host.record(callerId).orElseThrow();
        Path file = null;
        if (path != null) {
            file = fileIn(r, path);
            if (file == null) {
                return McpChats.Reply.refused("No such file in this session's folder: " + path);
            }
        }
        host.showPane(paneId(pane));
        if (file != null) {
            host.revealFile(file, line);
        }
        return McpChats.Reply.ok("shown; the user's keyboard stays where it was");
    }

    /**
     * {@code path} as a file of chat {@code r}'s folder (its worktree, else its project): absolute, or relative to the
     * folder; null when it is outside it or not a regular file. Inside by the real path of both (a link in the folder
     * that leads out is out; the folder named through a link, as macOS names /private/var /var, is the folder), and
     * named under the folder as the record spells it. Reads the disk.
     */
    static @Nullable Path fileIn(SessionRecord r, String path) {
        String tree = r.worktreeFolder();
        String root = tree != null && !tree.isBlank() ? tree : r.projectFolder();
        if (root.isBlank()) {
            return null;
        }
        try {
            Path folder = Path.of(root).toAbsolutePath().normalize();
            Path asked = Path.of(path);
            Path file = (asked.isAbsolute() ? asked : folder.resolve(asked))
                    .toAbsolutePath()
                    .normalize();
            if (!java.nio.file.Files.isRegularFile(file)) {
                return null;
            }
            Path realFolder = folder.toRealPath();
            Path realFile = file.toRealPath();
            return realFile.startsWith(realFolder) ? folder.resolve(realFolder.relativize(realFile)) : null;
        } catch (java.nio.file.InvalidPathException | java.io.IOException | SecurityException e) {
            return null;
        }
    }

    /** {@code set_title} for chat {@code callerId}: renames it, unless the user named it by hand. FX thread. */
    McpChats.Reply<String> setTitle(String callerId, String title) {
        Why caller = callerRefusal(callerId);
        if (caller != null) {
            return refused(caller);
        }
        // The catalog's copy: a Rename the window has not listed yet already counts (the window's copy lags a write).
        SessionRecord r = fresh(callerId);
        if (r.titleSetByUser()) {
            return McpChats.Reply.refused(
                    "The user named this session \"" + AdeSessionList.titleOf(r) + "\" by hand, so its title stays.");
        }
        if (title.equals(r.title())) {
            return McpChats.Reply.ok("unchanged");
        }
        host.retitle(callerId, title);
        AgentSession live = java.util.Objects.requireNonNull(host.live(callerId));
        live.transcript().add(new TranscriptEvent.Line(tr("ade.title.renamed", title)));
        return McpChats.Reply.ok("renamed");
    }

    /**
     * {@code propose_session} for chat {@code callerId}: a proposal card in its transcript, kept in its record, that
     * starts nothing until the user presses Start. FX thread.
     */
    McpChats.Reply<String> propose(String callerId, McpChats.Proposal proposal) {
        Why caller = callerRefusal(callerId);
        if (caller != null) {
            return refused(caller);
        }
        SessionRecord r = fresh(callerId); // the proposals just written count towards the cap
        AdeProposals proposals = host.proposals();
        String why = proposals.refusal(r);
        if (why != null) {
            return McpChats.Reply.refused(why);
        }
        TranscriptEvent.Proposal event =
                proposals.propose(callerId, proposal.title(), proposal.brief(), proposal.worktree());
        java.util.Objects.requireNonNull(host.live(callerId)).transcript().add(event);
        return McpChats.Reply.ok(event.id());
    }

    /** Chat {@code id} as the catalog has it now, else as the window does: the caller is checked first. */
    private SessionRecord fresh(String id) {
        SessionCatalog catalog = host.catalog();
        Optional<SessionRecord> written = catalog == null ? Optional.empty() : catalog.find(id);
        return written.orElseGet(() -> host.record(id).orElseThrow());
    }

    /** {@code mark_chapter} for chat {@code callerId}: a chapter divider in its transcript, logged. FX thread. */
    McpChats.Reply<String> markChapter(String callerId, String title) {
        Why caller = callerRefusal(callerId);
        if (caller != null) {
            return refused(caller);
        }
        java.util.Objects.requireNonNull(host.live(callerId))
                .transcript()
                .add(new TranscriptEvent.Chapter(title, System.currentTimeMillis()));
        return McpChats.Reply.ok("marked");
    }

    // --- a site for the chat's browser tab (docs/ade-browser.md, B5) ----------------------------------------

    /** The site card's answers: this page, the host for the chat, not the host. */
    static final String SITE_ONCE_OPTION = "editora.site.once";

    static final String SITE_CHAT_OPTION = "editora.site.chat";
    static final String SITE_DENY_OPTION = "editora.site.deny";

    /**
     * Asks the user, on a card in chat {@code callerId}'s transcript, whether its agent may open {@code url}, on {@code
     * site} (a host), in the chat's browser tab: {@link McpChats#SITE_ONCE}, {@link McpChats#SITE_CHAT} or {@link
     * McpChats#SITE_DENY}, or null when the card ended unanswered, timed out, or the chat is not live here. An
     * interrupt (the user's Stop in the Preview pane, the client's cancel) withdraws the card. Any thread but FX.
     */
    @Nullable
    String askSite(String callerId, String site, String url) throws InterruptedException {
        CompletableFuture<@Nullable String> answer = new CompletableFuture<>();
        long[] card = {-1};
        fx.execute(() -> {
            AgentSession live = callerRefusal(callerId) == null ? host.live(callerId) : null;
            if (live == null) {
                answer.complete(null);
                return;
            }
            card[0] = live.askOnCard(siteCard(site, url), chosen -> answer.complete(siteAnswer(chosen)));
        });
        try {
            return answer.get(CARD_WAIT_MILLIS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            withdraw(callerId, card);
            throw e;
        } catch (TimeoutException e) {
            withdraw(callerId, card);
            return null;
        } catch (ExecutionException e) {
            return null;
        }
    }

    /** The answer the agent's tools get for option {@code chosen} of the site card; null for none. Pure. */
    static @Nullable String siteAnswer(@Nullable String chosen) {
        if (chosen == null) {
            return null;
        }
        return switch (chosen) {
            case SITE_ONCE_OPTION -> McpChats.SITE_ONCE;
            case SITE_CHAT_OPTION -> McpChats.SITE_CHAT;
            case SITE_DENY_OPTION -> McpChats.SITE_DENY;
            default -> null;
        };
    }

    /** The site card: "Let the agent open example.com?", the address, and Allow once, Allow for this chat, Deny. */
    static AcpJson.PermissionRequest siteCard(String host, String url) {
        String title = tr("ade.siteAsk.title", host);
        AcpJson.ToolCall call = new AcpJson.ToolCall(
                "browser_open", title, "fetch", "pending", List.of(), "", tr("ade.siteAsk.detail", url, host));
        return new AcpJson.PermissionRequest(
                title,
                List.of(
                        new AcpJson.PermissionOption(SITE_ONCE_OPTION, tr("ade.siteAsk.once"), "allow_once"),
                        new AcpJson.PermissionOption(SITE_CHAT_OPTION, tr("ade.siteAsk.chat"), "allow_always"),
                        new AcpJson.PermissionOption(SITE_DENY_OPTION, tr("ade.siteAsk.deny"), "reject_always")),
                call);
    }

    // --- a proposed edit (propose_edit, or edit_buffer while every agent edit needs approval) -----------------

    /** The proposal card's answers. */
    static final String EDIT_ACCEPT_OPTION = "editora.proposal.accept";

    static final String EDIT_REJECT_OPTION = "editora.proposal.reject";

    /**
     * Asks the user, on a card in chat {@code callerId}'s transcript (the decision dock), whether its agent may change
     * {@code path} from {@code before} to {@code after}: {@link McpChats#EDIT_ACCEPTED}, {@link McpChats#EDIT_REJECTED},
     * or {@link McpChats#EDIT_UNANSWERED} when the card ended unanswered or timed out; refused when the chat is not live
     * here. Until 2026-12-13 the proposal opened as a tab in an IDE window, out of the user's sight, and timed out. An
     * interrupt (the client's cancel) withdraws the card. Any thread but FX: the diff is worked out on it.
     */
    McpChats.Reply<String> reviewEdit(String callerId, String path, String before, String after, @Nullable String why)
            throws InterruptedException {
        AcpJson.PermissionRequest request = editCard(path, before, after, why);
        CompletableFuture<McpChats.Reply<String>> answer = new CompletableFuture<>();
        long[] card = {-1};
        fx.execute(() -> {
            Why refusal = callerRefusal(callerId);
            AgentSession live = refusal == null ? host.live(callerId) : null;
            if (live == null) {
                answer.complete(refused(refusal == null ? Why.NOT_LIVE : refusal));
                return;
            }
            card[0] = live.askOnCard(request, chosen -> answer.complete(McpChats.Reply.ok(editAnswer(chosen))));
        });
        try {
            return answer.get(CARD_WAIT_MILLIS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            withdraw(callerId, card);
            throw e;
        } catch (TimeoutException e) {
            withdraw(callerId, card);
            return McpChats.Reply.ok(McpChats.EDIT_UNANSWERED);
        } catch (ExecutionException e) {
            return McpChats.Reply.refused(String.valueOf(e.getCause()));
        }
    }

    /**
     * Asks the user, on a card in chat {@code callerId}'s transcript, whether its agent may apply a planned change of
     * several files (docs/mcp-refactor-tools.md, D2): every file's diff on one card, with Accept and Reject. Answers as
     * {@link #reviewEdit}.
     */
    McpChats.Reply<String> reviewChange(String callerId, McpBridge.PlannedChange change, @Nullable String why)
            throws InterruptedException {
        AcpJson.PermissionRequest request = changeCard(change, why);
        CompletableFuture<McpChats.Reply<String>> answer = new CompletableFuture<>();
        long[] card = {-1};
        fx.execute(() -> {
            Why refusal = callerRefusal(callerId);
            AgentSession live = refusal == null ? host.live(callerId) : null;
            if (live == null) {
                answer.complete(refused(refusal == null ? Why.NOT_LIVE : refusal));
                return;
            }
            card[0] = live.askOnCard(request, chosen -> answer.complete(McpChats.Reply.ok(editAnswer(chosen))));
        });
        try {
            return answer.get(CARD_WAIT_MILLIS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            withdraw(callerId, card);
            throw e;
        } catch (TimeoutException e) {
            withdraw(callerId, card);
            return McpChats.Reply.ok(McpChats.EDIT_UNANSWERED);
        } catch (ExecutionException e) {
            return McpChats.Reply.refused(String.valueOf(e.getCause()));
        }
    }

    /**
     * The planned change's card: "Rename to total — 7 changes in 3 files" (with the agent's reason, and the server
     * command it also runs), each changed file's diff, the files as links, and Accept and Reject. Pure.
     */
    static AcpJson.PermissionRequest changeCard(McpBridge.PlannedChange change, @Nullable String why) {
        String what = why == null || why.isBlank() ? change.what() : change.what() + ": " + why.strip();
        String title = tr(
                "lsp.refactor.previewTitle",
                what,
                change.edits(),
                change.files().size());
        if (change.command() != null) {
            title += " · " + tr("mcp.change.runsCommand", change.command());
        }
        List<AcpJson.Location> where = new ArrayList<>();
        List<DiffPreview> diffs = new ArrayList<>();
        for (McpBridge.ChangedFile f : change.files()) {
            DiffPreview diff = DiffPreview.of(f.path(), f.before(), f.after());
            Integer line =
                    diff.lines().isEmpty() ? null : diff.lines().getFirst().number();
            where.add(new AcpJson.Location(f.path(), line));
            if (!f.before().equals(f.after())) {
                diffs.add(diff);
            }
        }
        AcpJson.ToolCall call =
                new AcpJson.ToolCall("propose_change", title, "edit", "pending", where, "", null, diffs, null);
        return new AcpJson.PermissionRequest(
                title,
                List.of(
                        new AcpJson.PermissionOption(EDIT_ACCEPT_OPTION, tr("ade.editProposal.accept"), "allow_once"),
                        new AcpJson.PermissionOption(EDIT_REJECT_OPTION, tr("ade.editProposal.reject"), "reject_once")),
                call);
    }

    /** The answer the agent's tools get for option {@code chosen} of the proposal card. Pure. */
    static String editAnswer(@Nullable String chosen) {
        if (EDIT_ACCEPT_OPTION.equals(chosen)) {
            return McpChats.EDIT_ACCEPTED;
        }
        return EDIT_REJECT_OPTION.equals(chosen) ? McpChats.EDIT_REJECTED : McpChats.EDIT_UNANSWERED;
    }

    /**
     * The proposal card: "Proposed change to User.java" (with the agent's reason when it gave one), the change as a
     * diff, the file as a link, and Accept and Reject. An edit card, so it asks "Allow this change?". Pure.
     */
    static AcpJson.PermissionRequest editCard(String path, String before, String after, @Nullable String why) {
        String name = Path.of(path).getFileName() == null
                ? path
                : String.valueOf(Path.of(path).getFileName());
        String title = why == null || why.isBlank()
                ? tr("ade.editProposal.title", name)
                : tr("ade.editProposal.titleWhy", name, why.strip());
        DiffPreview diff = DiffPreview.of(path, before, after);
        Integer line = diff.lines().isEmpty() ? null : diff.lines().getFirst().number();
        AcpJson.ToolCall call = new AcpJson.ToolCall(
                "propose_edit",
                title,
                "edit",
                "pending",
                List.of(new AcpJson.Location(path, line)),
                "",
                null,
                List.of(diff),
                null);
        return new AcpJson.PermissionRequest(
                title,
                List.of(
                        new AcpJson.PermissionOption(EDIT_ACCEPT_OPTION, tr("ade.editProposal.accept"), "allow_once"),
                        new AcpJson.PermissionOption(EDIT_REJECT_OPTION, tr("ade.editProposal.reject"), "reject_once")),
                call);
    }

    // --- threads ------------------------------------------------------------------------------------------------

    /** Runs {@code task} on the FX thread and waits for it; a wait that ends first is a refusal. */
    private <T> McpChats.Reply<T> onFx(Supplier<McpChats.Reply<T>> task) throws InterruptedException {
        CompletableFuture<McpChats.Reply<T>> done = new CompletableFuture<>();
        fx.execute(() -> {
            try {
                done.complete(task.get());
            } catch (RuntimeException e) {
                done.completeExceptionally(e);
            }
        });
        try {
            return done.get(FX_WAIT_MILLIS, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            return McpChats.Reply.refused("Editora is busy; try again in a moment.");
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            return McpChats.Reply.refused("Editora could not answer: " + (cause == null ? e : cause));
        }
    }
}
