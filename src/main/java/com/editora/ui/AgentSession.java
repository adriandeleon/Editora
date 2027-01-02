package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javafx.application.Platform;

import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.AcpClient;
import com.editora.agent.AcpEdits;
import com.editora.agent.AcpJson;
import com.editora.agent.LmStudioAgent;
import com.editora.ai.AiProvider;
import com.editora.config.AgentSessionHistory;
import com.editora.editops.LineEndings;
import com.editora.editor.EditorBuffer;
import com.editora.io.AtomicFileWrite;
import com.editora.io.DocumentWriteSequencer;
import com.editora.io.PathKeys;
import com.editora.io.StagedExport;
import com.editora.perf.OffFx;
import com.editora.process.PacedDrain;
import com.editora.project.AgentFileWrites;
import com.editora.project.ProjectFileWriter;
import com.editora.project.ServedText;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.text.EncryptedNames;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;
import static com.editora.ui.AgentCoordinator.ENCRYPTED;
import static com.editora.ui.AgentCoordinator.FX_TIMEOUT_MILLIS;
import static com.editora.ui.AgentCoordinator.isPrivateFolder;
import static com.editora.ui.AgentCoordinator.locateClaude;
import static com.editora.ui.AgentCoordinator.makePrivateFolder;
import static com.editora.ui.AgentCoordinator.modeDisplayName;
import static com.editora.ui.AgentCoordinator.modelDisplayName;
import static com.editora.ui.AgentCoordinator.rootCause;
import static com.editora.ui.AgentCoordinator.sessionPath;
import static com.editora.ui.AgentCoordinator.slice;
import static com.editora.ui.AgentCoordinator.usageText;

/**
 * One agent chat: its {@link AcpClient} and ACP session, the {@link TranscriptModel} every view of the chat draws
 * from, the inbox that applies what the agent sends at most once a frame, the rules for the files the agent reads
 * and writes (open-buffer text wins; a write to an open buffer is one undoable edit, refused when the text changed
 * since the agent read it; a closed file is copied to Local History first), and its permission requests.
 *
 * <p>A session knows no panel. What it needs from where it runs comes through {@link Place}: the IDE window's
 * {@link AgentCoordinator} keeps one for its AI Agent panel, and any number can run side by side in one process
 * (the ADE window keeps many; see {@code docs/ade-plan.md}, milestone M1b).
 */
final class AgentSession implements AcpClient.Host {

    /** What a session needs from where it runs: today an IDE window; later the project services of its folder. */
    interface Place {
        /** The window services every coordinator has. */
        CoordinatorHost host();

        /** The agent services of the window. */
        AgentCoordinator.Ops ops();

        /**
         * The ADE session this chat is, put on its agent process's label for the session's Activity (T6 of
         * docs/ade-ide-tools.md); null for an IDE window's agent.
         */
        default @Nullable String chatId() {
            return null;
        }

        /** Where agent processes are started, off the FX thread (one thread per window). */
        ExecutorService lifecycle();

        /** Where agent writes are always refused (the editor's configuration directory), or null. Any thread. */
        @Nullable
        Path writeProtectedDir();

        /** Reads the files and other things a prompt attaches, off the FX thread. */
        CompletableFuture<List<AcpJson.Attachment>> attachments(
                List<AgentMention> mentions, @Nullable Path folder, boolean images, Consumer<String> skipped);

        /**
         * Whether anything shows {@code session}: a session nobody shows does not build a view to say a turn ended or
         * its agent stopped. FX thread.
         */
        boolean shown(AgentSession session);

        /**
         * {@code session} is about to show a turn running, or to ask a question ({@code ask}); the place builds the
         * view that shows it, and for a question makes sure it is seen, without taking the focus. FX thread.
         */
        default void show(AgentSession session, boolean ask) {}

        /** A turn of {@code session} started or ended. FX thread. */
        default void busyChanged(AgentSession session) {}

        /**
         * What {@code session}'s agent runs with no prompt's turn ({@link AgentSession#background}) changed from {@code
         * was}: a background command started or ended, or a turn of the agent's own. FX thread.
         */
        default void backgroundChanged(AgentSession session, AcpJson.Background was) {}

        /** {@code session} started, or its models or modes changed (the chat list marks it). FX thread. */
        default void started(AgentSession session) {}

        /** What {@code session}'s agent is doing, for the status bar (null hides it); it waits for you. FX thread. */
        default void activity(AgentSession session, @Nullable String text, boolean needsYou) {}

        /** {@code session}'s agent ended (Stop, archive, a new agent): what the place held for it can go. FX thread. */
        default void ended(AgentSession session) {}

        /**
         * {@code session}'s own agent (not a subagent) opened or updated a tool call during a turn, live (not a
         * replay): the ADE's loop watch reads it (H7, {@link AdeLooksStuck}). Once per tool call update, never per
         * streamed chunk. FX thread.
         */
        default void toolCall(AgentSession session, AcpJson.Update update) {}

        /**
         * {@code session}'s mode or model changed: a pick, the agent's own switch (a plan approved, the Claude Code
         * CLI falling back), or the start choices put in place ({@link #startWith}). Not the agent's defaults as a
         * session opens. FX thread.
         */
        default void choicesChanged(AgentSession session) {}

        /**
         * {@code session}'s agent refused to switch to mode {@code modeId} (a pick, or the start choice): a place that
         * remembers it as the next session's mode forgets it (ADE re-check 2026-12-11). FX thread.
         */
        default void modeRefused(AgentSession session, String modeId) {}

        /**
         * The status line while a permission question waits: where to answer it. An IDE window's is its AI Agent
         * panel; a place without one says where its own question shows.
         */
        default String permissionWaiting() {
            return tr("status.agent.permissionWaiting");
        }

        /**
         * The outward gate of the chat's next agent session (H5 of docs/ade-harness-wants.md; {@link AgentOutwardCards}):
         * the ADE's chats have one, with their worktree's branch as their own; null (the IDE's panel) for none. FX
         * thread.
         */
        default com.editora.agent.AgentOutward.@Nullable Gate outwardGate() {
            return null;
        }
    }

    private final Place place;
    private final CoordinatorHost host;
    private final AgentCoordinator.Ops ops;
    private final AtomicFileWrite.FileOperations documentFiles;

    /** What this chat has shown; every view of it draws from this. */
    private final TranscriptModel transcript = new TranscriptModel();

    /** The answers to permission requests kept for this agent session ("Allow for this session"). FX thread. */
    private final AgentPermissionGrants grants = new AgentPermissionGrants();

    /** The outward gate's cards and flags for this chat (H5); off unless its place gives a gate. */
    private final AgentOutwardCards outward = new AgentOutwardCards();

    /** What this chat's agent changed, turn by turn; null only for a panel's chat in a host with none. */
    private final @Nullable AgentChangeSets changes;

    private volatile @Nullable AcpClient client;
    private volatile @Nullable String sessionId;

    /** No turn's prompt is on its way ({@link #dispatch}). */
    private static final int DISPATCH_NONE = 0;

    /** A turn's prompt waits to go: the agent or its session is starting, or the attachments are being read. */
    private static final int DISPATCH_WAITING = 1;

    /** Stop came while the prompt waited: it never goes, and the turn ends cancelled. */
    private static final int DISPATCH_CANCELLED = 2;

    /** The prompt went to the agent: Stop is the agent's {@code session/cancel}. */
    private static final int DISPATCH_SENT = 3;

    /** Held while a turn's prompt goes from waiting to written, and while Stop acts: one sees the other's whole. */
    private final Object dispatchLock = new Object();

    /** Runs between a prompt's dispatch and its write, under {@link #dispatchLock} (tests: a Stop in between). */
    static volatile java.util.function.Consumer<AgentSession> beforePromptWrite = s -> {};

    /**
     * Stop came while the session was resuming (review of #2288): what was to be sent once it is back is not
     * ({@link #takeStopWhileResuming}). FX thread.
     */
    private boolean stoppedWhileResuming;

    /**
     * Where the turn's prompt is: Stop on a chat whose agent was still starting did nothing (no session id to cancel)
     * while the turn showed as working (ADE Linux re-check 2026-12-11, observation 9). One atomic state, so a Stop and
     * the prompt's sending cannot both win.
     */
    private final java.util.concurrent.atomic.AtomicInteger dispatch =
            new java.util.concurrent.atomic.AtomicInteger(DISPATCH_NONE);

    /**
     * What the agent runs with no prompt's turn of ours ({@link AcpJson#BACKGROUND_UPDATE}): background commands, and a
     * turn of its own. None until the agent says, and again once it is let go. FX thread.
     */
    private AcpJson.Background background = AcpJson.Background.NONE;

    /** Whether the transcript shows a turn running for the agent's own turn ({@link #background}). FX thread. */
    private boolean busyForOwnTurn;

    private volatile List<AcpJson.ModelInfo> models = List.of();
    private volatile List<AcpJson.ModeInfo> modes = List.of();
    private volatile @Nullable String currentModelId;
    private volatile @Nullable String currentModeId;
    /** The effort or reasoning levels the agent offers (its {@code thought_level} option), and the one in force. */
    private volatile List<AcpJson.ModeInfo> efforts = List.of();

    private volatile @Nullable String currentEffortId;
    /**
     * The model and mode the agent is put in each time it starts, right after its session opens and before the first
     * prompt goes (null: the agent's own default). The ADE sets them from the New session dialog and from a chat's
     * record; the IDE's panel never does, so its chats start as the agent says.
     */
    private volatile @Nullable String startModelId;

    private volatile @Nullable String startModeId;
    /**
     * The agent this chat talks to (distinct from the persisted default in Settings.agentClient): changed only by an
     * explicit pick or a cross-agent resume, not by a session teardown ({@link #dispose}). Read from Settings on
     * first use ({@link #agent()}).
     */
    private volatile AcpAgentRegistry.@Nullable AgentDef agent;

    /** The folder the live session runs in, or null without one. */
    private volatile @Nullable Path sessionFolder;

    /** The project its window had when the live session was asked for (null: none). */
    private volatile @Nullable Path sessionProject;

    /** Whether the next prompt goes with the editor's state (read by the Editora Agent as the prompt reaches it). */
    private volatile boolean contextForNextPrompt = true;

    /** The slash commands the agent offers. FX thread. */
    private List<AcpJson.AvailableCommand> agentCommands = List.of();

    /** The agent session a resume under way reopens; null when none is. FX thread. */
    private @Nullable String resuming;

    /** Whether a reopened chat's transcript is being replayed: its prompts are shown then. FX thread. */
    private boolean replaying;

    /**
     * The title of a chat resumed with its transcript kept ({@code keepShown}) whose agent did not say it replays
     * ({@code loadSession}), until the first replayed entry arrives: an agent that replays a {@code session/resume}
     * all the same then replaces what was kept, as a load does, instead of showing the chat twice (ADE review
     * 2026-12-10, L2). Null otherwise. FX thread.
     */
    private @Nullable String keptUntilReplay;

    /**
     * The prompts a replay replaced ({@link #replaceKeptTranscript}) that knew when they were sent, oldest first: a
     * replayed prompt with the same text takes its time back, so the hover row still says when it was sent. An agent's
     * replay carries no times (docs/agent-message-hover.md). FX thread.
     */
    private final java.util.ArrayDeque<TranscriptEvent.UserPrompt> keptPromptTimes = new java.util.ArrayDeque<>();

    /**
     * A chat with change sets of its own: what its agent changed, turn by turn, its Keep/Undo state and its turn
     * summaries are this chat's alone (docs/subsystems/ai.md, "Change sets per chat").
     */
    AgentSession(Place place, AtomicFileWrite.FileOperations documentFiles) {
        this(place, documentFiles, new AgentChangeSets(System::currentTimeMillis));
    }

    /**
     * A chat recording its turns in {@code changes}: the IDE window's AI Agent panel passes the window's change sets,
     * which its MCP edits, terminal turns and gutter review share; null for a panel whose host keeps none (a test's).
     */
    AgentSession(Place place, AtomicFileWrite.FileOperations documentFiles, @Nullable AgentChangeSets changes) {
        this.place = place;
        this.host = place.host();
        this.ops = place.ops();
        this.changes = changes;
        this.documentFiles = Objects.requireNonNull(documentFiles, "documentFiles");
        this.closedFiles = writer(served);
    }

    /** A writer of files no buffer holds that judges staleness by {@code seen}: the agent's, or a put-back's own. */
    private ProjectFileWriter writer(ServedText seen) {
        return new ProjectFileWriter(
                seen,
                this::recordBeforeWrite,
                file -> {
                    DocumentWriteSequencer.Ticket shared = ops.beginDocumentWrite(file);
                    return shared != null ? shared : localWrites.begin(file);
                },
                this.documentFiles,
                file -> {
                    EditorBuffer open = openBuffer(file);
                    return open == null
                            ? ProjectFileWriter.Held.NONE
                            : open.isDirty() ? ProjectFileWriter.Held.DIRTY : ProjectFileWriter.Held.CLEAN;
                },
                Platform::runLater);
    }

    // --- what the chat is ---------------------------------------------------------------------------

    /** What this chat has shown, for every view of it. */
    TranscriptModel transcript() {
        return transcript;
    }

    /** The agent's session id, or null before it starts (and after it ended). */
    @Nullable
    String sessionId() {
        return sessionId;
    }

    /** Whether an agent process is attached (it may still be starting a session). */
    boolean hasClient() {
        return client != null;
    }

    /** Whether the agent runs and its session is open: a prompt goes straight to it. */
    boolean isLive() {
        AcpClient c = client;
        return c != null && c.isAlive() && sessionId != null;
    }

    /**
     * The MCP servers the live agent reports for this session (G17, {@link AcpJson#MCP_STATUS}); fails when no agent
     * runs, or it reports none.
     */
    CompletableFuture<com.fasterxml.jackson.databind.JsonNode> mcpStatus() {
        AcpClient c = client;
        String sid = sessionId;
        return c == null || !c.isAlive() || sid == null
                ? CompletableFuture.failedFuture(new IllegalStateException("No agent runs."))
                : c.mcpStatus(sid);
    }

    /** Turns the live agent's MCP server {@code name} off or on (G17, {@link AcpJson#MCP_TOGGLE}). */
    CompletableFuture<com.fasterxml.jackson.databind.JsonNode> mcpToggle(String name, boolean on) {
        AcpClient c = client;
        String sid = sessionId;
        return c == null || !c.isAlive() || sid == null
                ? CompletableFuture.failedFuture(new IllegalStateException("No agent runs."))
                : c.mcpToggle(sid, name, on);
    }

    /**
     * Whether this session runs agent session {@code acpSessionId} live, or is starting it: a resume of it is under
     * way, spawning, initializing or loading, when {@link #isLive} is still false. Another window must not resume it
     * meanwhile: two agents on one session (ADE review 2026-12 round 2, A2). FX thread.
     */
    boolean runsOrStarts(String acpSessionId) {
        return acpSessionId.equals(resuming) || acpSessionId.equals(sessionId) && isLive();
    }

    /** The folder the live session runs in, or null without one. */
    @Nullable
    Path folder() {
        return sessionFolder;
    }

    /** The folder the live session runs in while its agent is attached, else null. */
    @Nullable
    Path liveFolder() {
        Path live = sessionFolder;
        return live != null && client != null ? live : null;
    }

    /** The project the live session was asked for in (null: none). */
    @Nullable
    Path project() {
        return sessionProject;
    }

    List<AcpJson.ModelInfo> models() {
        return models;
    }

    List<AcpJson.ModeInfo> modes() {
        return modes;
    }

    /** The effort or reasoning levels the agent offers for this session; empty when it offers none. */
    List<AcpJson.ModeInfo> efforts() {
        return efforts;
    }

    /** The effort level in force, or null when the agent named none. */
    @Nullable
    String effortId() {
        return currentEffortId;
    }

    /** Switches the running session's effort level; the agent's answer updates {@link #efforts} and the chips. */
    void setEffort(AcpJson.ModeInfo effort) {
        AcpClient c = client;
        String sid = sessionId;
        if (c == null || sid == null) {
            return;
        }
        c.setEffort(sid, effort.id())
                .whenComplete((v, err) -> Platform.runLater(() -> {
                    if (err == null) {
                        currentEffortId = effort.id();
                        place.choicesChanged(this);
                    } else {
                        host.setStatus(tr(
                                "status.agent.failed",
                                String.valueOf(rootCause(err).getMessage())));
                    }
                }));
    }

    /** The mode the session is in, or null when the agent named none. */
    @Nullable
    String modeId() {
        return currentModeId;
    }

    /** The model the session uses, or null when the agent named none. */
    @Nullable
    String modelId() {
        return currentModelId;
    }

    /**
     * Puts the agent in {@code modelId} and {@code modeId} each time it starts from now on (null: its own default),
     * before the first prompt is sent. A live session is not switched: {@link #setMode} and {@link #setModel} do that.
     */
    void startWith(@Nullable String modelId, @Nullable String modeId) {
        startModelId = modelId;
        startModeId = modeId;
    }

    /** The model the agent is put in as it starts, or null for its own. */
    @Nullable
    String startModelId() {
        return startModelId;
    }

    /** The mode the agent is put in as it starts, or null for its own. */
    @Nullable
    String startModeId() {
        return startModeId;
    }

    /**
     * Whether this chat is held in a plan mode: its objective is plan only (docs/design/ade/gap-analysis.md §9, O2).
     * Asked each time, as the objective may change; false for a chat with none. Any thread.
     */
    private volatile java.util.function.BooleanSupplier planLock = () -> false;

    /** How many plans a plan lock answered "keep planning" for, to name each one's card. */
    private int plansKept;

    /**
     * The mode Implement switches to once a plan is approved, when the developer picked one apart from the plan mode the
     * chat started in (a collaborative objective, O2); null for {@link AdePlanApproval#implementMode}'s choice.
     */
    private @Nullable String afterPlanModeId;

    /** Whether the agent's next start puts it in its plan mode, whatever start mode was kept (O2); then cleared. */
    private volatile boolean startInPlan;

    /** The agent's next start puts it in its plan mode, when it offers one: a gated objective's first turn plans. */
    void startInPlan() {
        startInPlan = true;
    }

    /** Implement takes {@code modeId} from now on, when the agent offers it and it is no plan mode (null: its own). */
    void afterPlan(@Nullable String modeId) {
        afterPlanModeId = modeId;
    }

    /** The mode an approved plan is implemented in: the one picked ({@link #afterPlan}), else the usual choice. */
    private AcpJson.@Nullable ModeInfo implementMode() {
        String picked = afterPlanModeId;
        for (AcpJson.ModeInfo m : modes) {
            if (m.id().equals(picked) && !AdePlanApproval.isPlanMode(m)) {
                return m;
            }
        }
        return AdePlanApproval.implementMode(modes);
    }

    /** Holds this chat in a plan mode while {@code locked} says so ({@link #holdPlan}). */
    void planLock(java.util.function.BooleanSupplier locked) {
        planLock = locked;
    }

    /** What this chat's agent may not use now (C9): asked before each of its tools. None for a chat with no objective. */
    private volatile com.editora.agent.AgentLimits.Rule limits = (tool, file) -> null;

    /** Holds this chat's agent to {@code rule}, whenever it runs (C9). */
    void limits(com.editora.agent.AgentLimits.Rule rule) {
        limits = rule;
    }

    /** Agent session {@code ended} (null: none had started) is gone: so is what it was held to. */
    private void gatesEnded(@Nullable String ended) {
        outward.end(ended);
        if (ended != null) {
            com.editora.agent.AgentLimits.hold(ended, null);
        }
    }

    /** Why this chat's limits refuse what {@code request} asks for (C9); null when they do not. */
    private @Nullable String limited(AcpJson.PermissionRequest request) {
        AcpJson.ToolCall call = request.toolCall();
        com.editora.agent.AgentLimits.Tool tool =
                call == null ? null : com.editora.agent.AgentLimits.Tool.ofKind(call.kind());
        if (call == null || tool == null) {
            return null;
        }
        String why = limits.refusal(tool, null);
        for (AcpJson.Location at : call.locations()) {
            if (why != null || tool != com.editora.agent.AgentLimits.Tool.EDIT) {
                break;
            }
            try {
                why = limits.refusal(tool, Path.of(at.path()));
            } catch (java.nio.file.InvalidPathException e) {
                // not a file: nothing protects it
            }
        }
        return why;
    }

    /** Whether this chat is held in a plan mode now. Any thread. */
    boolean planLocked() {
        return planLock.getAsBoolean();
    }

    /**
     * While {@link #planLocked}, puts a live agent that left its plan mode back in it, and says so: the agent switched
     * by itself, or the objective became plan only. Nothing to do when it is in one, or not live. FX thread.
     */
    void holdPlan() {
        if (!planLocked() || client == null || sessionId == null) {
            return;
        }
        if (AdePlanApproval.planMode(modes, currentModeId) != null) {
            return;
        }
        AcpJson.ModeInfo plan =
                modes.stream().filter(AdePlanApproval::isPlanMode).findFirst().orElse(null);
        if (plan == null) {
            host.setStatus(tr("ade.objective.noPlanMode", agent().displayName()));
            return;
        }
        setMode(plan, () -> transcript.add(new TranscriptEvent.Line(tr("ade.objective.backToPlan"))));
    }

    /** The slash commands the agent offers. FX thread. */
    List<AcpJson.AvailableCommand> agentCommands() {
        return agentCommands;
    }

    /** The agent this chat talks to, read from Settings on first use. */
    AcpAgentRegistry.AgentDef agent() {
        AcpAgentRegistry.AgentDef a = agent;
        if (a == null) {
            a = AcpAgentRegistry.from(host.settings().getAgentClient());
            agent = a;
        }
        return a;
    }

    /** The agent picked for this chat, or null while none was (Settings then decides at the first prompt). */
    AcpAgentRegistry.@Nullable AgentDef agentIfChosen() {
        return agent;
    }

    /** Talks to {@code def} from the next session on (the caller ends the live one). */
    void setAgent(AcpAgentRegistry.AgentDef def) {
        agent = def;
    }

    /** Whether the next prompt goes with the editor's state ("Include editor context in prompts"). */
    void contextForNextPrompt(boolean withContext) {
        contextForNextPrompt = withContext;
    }

    /** Shows a turn running or ended, and tells the place. FX thread. */
    void busy(boolean busy) {
        place.show(this, false);
        transcript.add(new TranscriptEvent.Busy(busy));
        if (!busy) {
            planWaitAfterTurn();
            // Nothing of the turn waits for an answer once it is over; a background subagent still running keeps its
            // request. After Busy(false): an answer's callback reads the transcript busy to report "working", which a
            // turn that ended is not (ADE review 2026-12, L11).
            transcript.cancelTurnPermissions();
        }
        place.busyChanged(this);
    }

    /** What the agent runs with no prompt's turn of ours: background commands, a turn of its own. FX thread. */
    AcpJson.Background background() {
        return background;
    }

    /**
     * The agent says what it runs with no prompt's turn of ours. A turn of its own shows as a turn running, as a
     * prompt's does (Stop asks the agent to stop it), unless one already shows; its end ends what shows, unless a
     * prompt sent meanwhile is on its way (that prompt's turn ends it). FX thread.
     */
    private void background(AcpJson.Background now) {
        AcpJson.Background was = background;
        if (now.equals(was)) {
            return;
        }
        background = now;
        if (now.ownTurn() && !was.ownTurn() && !transcript.busy()) {
            busyForOwnTurn = true;
            busy(true);
        } else if (!now.ownTurn() && busyForOwnTurn) {
            busyForOwnTurn = false;
            if (dispatch.get() == DISPATCH_NONE) {
                busy(false);
            }
        }
        place.backgroundChanged(this, was);
    }

    /** Pushes the agent, model and mode labels to every view (after a session starts or its lists change). */
    private void refreshHeader() {
        place.started(this);
        transcript.add(new TranscriptEvent.AgentLabel(agent().displayName()));
        transcript.add(new TranscriptEvent.ModelLabel(modelDisplayName(models, currentModelId)));
        transcript.add(new TranscriptEvent.ModeLabel(modeDisplayName(modes, currentModeId)));
    }

    // --- turns --------------------------------------------------------------------------------------

    /** What this chat's agent changed, turn by turn, and what of it you kept; null only in a host with none. */
    @Nullable
    AgentChangeSets changes() {
        return changes;
    }

    /** Which change-set turn each prompt started, for Rewind to here (docs/ade-transcript.md). */
    private final AgentRewindBook rewinds = new AgentRewindBook(System::currentTimeMillis);

    /** The chat's turn checkpoints (H4), or null when its place keeps none. FX thread. */
    @Nullable
    AdeTurnCheckpoints turnCheckpoints() {
        return ops.turnCheckpoints();
    }

    /** Which change-set turn each of this chat's prompts started, and what it left (Rewind to here). */
    AgentRewindBook rewinds() {
        return rewinds;
    }

    /** The most a prompt waits for its turn's checkpoint before it goes anyway (H4). */
    static final long CHECKPOINT_WAIT_MILLIS = 3_000;

    /** The prompt turn whose checkpoint was taken last as it began; 0 for none (H4). */
    private int checkpointTurn;

    /** The prompt turn under way, by the transcript's count; 0 before the first (O8). */
    private int promptTurn;

    /**
     * A finished turn's trees (O8): its number in the transcript, and its start and end checkpoints when the chat's
     * folder is in Git ({@code checkpoints} null otherwise). The end completes after the start, on the same thread.
     */
    record TurnTrees(
            int turn,
            @Nullable AdeTurnCheckpoints checkpoints,
            @Nullable CompletableFuture<@Nullable String> start,
            @Nullable CompletableFuture<@Nullable String> end) {}

    /** The last finished turn's trees; null before one ended (O8). */
    private @Nullable TurnTrees lastTurn;

    /** The last finished turn's trees: what review records of it (O8). FX thread. */
    @Nullable
    TurnTrees lastTurn() {
        return lastTurn;
    }

    /** The running turn's start checkpoint, still being written or done; null when none was asked (H4). */
    private volatile @Nullable CompletableFuture<@Nullable String> turnCheckpoint;

    /**
     * A turn begins (a prompt is about to be sent, and is already in the transcript): the agent's writes from now on
     * are this turn's. The chat's repository is snapshotted first, off the FX thread; the prompt waits for it, at most
     * {@link #CHECKPOINT_WAIT_MILLIS} (H4). FX thread.
     */
    void beginTurn() {
        AgentChangeSets c = changes;
        synchronized (announced) {
            announced.clear(); // a call the last turn never finished is not this turn's
        }
        ownWorktree = ops.ownWorktree();
        promptTurn = transcript.turn();
        if (c != null) {
            rewinds.begin(transcript.turn(), c.beginTurn(agent().displayName()));
        }
        AdeTurnCheckpoints checkpoints = ops.turnCheckpoints();
        if (checkpoints != null) {
            checkpointTurn = transcript.turn();
            turnCheckpoint = checkpoints.snapshotLater(checkpointTurn, false);
        } else {
            checkpointTurn = 0;
            turnCheckpoint = null;
        }
    }

    /**
     * The running turn's start checkpoint: completes with its tree (null when git failed); null when none was asked.
     * The prompt waits for it ({@link #checkpointTaken}), so it holds the files before the agent acts.
     */
    @Nullable
    CompletableFuture<@Nullable String> startCheckpoint() {
        return turnCheckpoint;
    }

    /** Completes once the running turn's start checkpoint is written, or after {@link #CHECKPOINT_WAIT_MILLIS}. */
    private CompletableFuture<@Nullable Void> checkpointTaken() {
        CompletableFuture<@Nullable String> taken = turnCheckpoint;
        if (taken == null) {
            return CompletableFuture.completedFuture(null);
        }
        return taken.copy()
                .completeOnTimeout(null, CHECKPOINT_WAIT_MILLIS, java.util.concurrent.TimeUnit.MILLISECONDS)
                .handle((tree, error) -> null);
    }

    /**
     * The turn ended: when its agent changed files, the transcript gets the turn's summary (Keep, Review, Undo, Save)
     * and the turn is returned; null when it changed none. FX thread.
     */
    AgentChangeSets.@Nullable Turn endTurn() {
        AdeTurnCheckpoints checkpoints = ops.turnCheckpoints();
        CompletableFuture<@Nullable String> started = turnCheckpoint;
        CompletableFuture<@Nullable String> ended = null;
        if (checkpoints != null && checkpointTurn > 0) {
            ended = checkpoints.snapshotLater(checkpointTurn, true); // the turn's end, for the Diff pane's turn scope
        }
        lastTurn = new TurnTrees(promptTurn, ended == null ? null : checkpoints, started, ended);
        turnCheckpoint = null;
        AgentChangeSets c = changes;
        if (c == null) {
            return null;
        }
        keepAnnouncedLeftovers(c);
        AgentChangeSets.Turn changed = c.endTurn();
        AgentRewindBook.Mark mark = rewinds.end(changed == null ? Map.of() : changed.before());
        if (changed != null) {
            showTurnSummary(c, changed, mark);
        }
        return changed;
    }

    /**
     * Ends the turn with its summary bar: Review and Undo at once, each file's line counts once worked out. An open
     * file is counted as its buffer is now (unsaved edits included); a closed one as it is on disk.
     */
    private void showTurnSummary(
            AgentChangeSets changes, AgentChangeSets.Turn turn, AgentRewindBook.@Nullable Mark mark) {
        Runnable gone = () -> host.setStatus(tr("status.agent.turnGone"));
        long summary = transcript.turnSummary(
                turn.fileCount(),
                new TranscriptEvent.TurnActions(
                        AgentCoordinator.turnAction(changes, turn, ops::keepTurn, gone),
                        AgentCoordinator.turnAction(changes, turn, ops::reviewTurn, gone),
                        AgentCoordinator.turnAction(changes, turn, ops::revertTurn, gone),
                        AgentCoordinator.turnAction(changes, turn, ops::saveTurn, gone)));
        Map<Path, String> open = new java.util.HashMap<>();
        for (Path file : turn.before().keySet()) {
            EditorBuffer b = openBuffer(file);
            if (b != null) {
                open.put(file, b.getContent());
            }
        }
        OffFx.then(
                AgentCoordinator.SUMMARY_SITE,
                () -> {
                    // One read of each file as the agent left it: the summary's line counts, and Rewind to here's
                    // hashes (a file whose hash differs later was edited since).
                    Map<Path, String> left = textsLeft(turn.before().keySet(), open);
                    if (mark != null) {
                        Map<Path, Long> hashes = new java.util.HashMap<>();
                        left.forEach((file, text) -> hashes.put(file, AgentRewindBook.hash(text)));
                        mark.after.complete(hashes);
                    }
                    return AgentCoordinator.fileChanges(turn.before(), left);
                },
                answer -> {
                    if (mark != null) {
                        mark.after.complete(Map.of()); // unread: a rewind takes each file as unknown, not as edited
                    }
                    List<AgentTurnSummary.FileChange> files = answer.value();
                    if (files != null) {
                        transcript.turnFiles(
                                summary,
                                files.stream()
                                        .map(f -> new TranscriptEvent.FileChange(
                                                f.file(), f.created(), f.added(), f.removed()))
                                        .toList());
                    }
                });
    }

    /**
     * Each of {@code files} as it is now: {@code open}'s text for an open file, else the disk's, decoded as
     * {@link #textNow} decodes it; "" for a file gone or unreadable. Off the FX thread.
     */
    private Map<Path, String> textsLeft(java.util.Set<Path> files, Map<Path, String> open) {
        Map<Path, String> out = new java.util.LinkedHashMap<>();
        for (Path file : files) {
            String text = open.get(file);
            if (text == null) {
                try {
                    text = diskText(file);
                } catch (IOException | RuntimeException e) {
                    text = null;
                }
            }
            out.put(file, text == null ? "" : text);
        }
        return out;
    }

    /**
     * Sends {@code composed} (the prompt as the agent gets it; the caller showed what the user typed): starts the agent
     * and a session on first use, records the chat in the history under {@code label} as soon as the session exists,
     * sends {@code attached} read by the place, and completes with the stop reason. A {@link #cancel} before the prompt
     * went (the agent still starting) keeps it from going: the turn ends {@code cancelled} once the session is up. FX
     * thread.
     */
    CompletableFuture<String> send(String label, String composed, List<AgentMention> attached) {
        return send(label, composed, attached, null);
    }

    /**
     * As {@link #send(String, String, List)}, the prompt sent under uuid {@code messageId} to an agent that keeps its
     * messages under one (the Claude Code CLI: {@link AcpClient#steers}; others are sent none), null for none.
     */
    CompletableFuture<String> send(
            String label, String composed, List<AgentMention> attached, @Nullable String messageId) {
        long now = Instant.now().getEpochSecond();
        dispatch.set(DISPATCH_WAITING);
        CompletableFuture<@Nullable Void> checkpoint = checkpointTaken(); // H4: the files as the turn found them
        CompletableFuture<String> turn = ensureSession()
                .thenCompose(sid -> checkpoint
                        .thenCompose(v -> startBaseline())
                        .thenCompose(ignored -> sendIn(sid, now, label, composed, attached, messageId)));
        // The files changed with nothing announced join the turn before the caller hears it ended.
        return turn.handle((stopReason, error) -> null)
                .thenCompose(ignored -> catchUpWithBaseline())
                .thenCompose(ignored -> turn)
                // Before the caller hears the turn's end, so its next send starts from nothing on its way.
                .whenComplete((stopReason, error) -> dispatch.set(DISPATCH_NONE));
    }

    // --- the turn baseline of a worktree session (docs/ade-acp-v2.md §2, layer 4) ---------------------------------

    /** Where the baselines' git runs: never the FX thread, never the agent's reader. */
    private static final java.util.concurrent.Executor BASELINE_EXEC =
            java.util.concurrent.Executors.newThreadPerTaskExecutor(
                    Thread.ofVirtual().name("turn-baseline").factory());

    /** Whether the turn under way runs in its session's own worktree ({@link AgentCoordinator.Ops#ownWorktree}). */
    private volatile boolean ownWorktree;

    /** Guards the baseline fields below. */
    private final Object baselineLock = new Object();

    /** The session folder's worktree baseline, once looked for; null until then, or in no linked worktree. */
    private @Nullable AgentTurnBaseline baseline;

    /** The folder {@link #baseline} was looked for in; null before the first look. */
    private @Nullable Path baselineFolder;

    /** The tree the turn under way started from, while it is worked out or kept; null with none. */
    private @Nullable CompletableFuture<@Nullable String> turnTree;

    /** Longest a prompt waits for its turn's baseline: past it, the turn has none and the prompt goes. */
    static final java.time.Duration BASELINE_WAIT = java.time.Duration.ofSeconds(2);

    /**
     * A prompt is about to go: in a session's own Git worktree, the working tree as it is now is kept as the turn's
     * baseline (decision D4), and the prompt goes once it is (the agent must not change a file before it is in the
     * tree), or after {@link #BASELINE_WAIT} with no baseline. A send while one is kept (a message sent during the
     * turn) keeps the first. Any thread; the answer completes off the caller's thread.
     */
    private CompletableFuture<?> startBaseline() {
        Path folder = sessionFolder;
        if (changes == null || folder == null || !ownWorktree) {
            return CompletableFuture.completedFuture(null);
        }
        synchronized (baselineLock) {
            if (turnTree != null) {
                return CompletableFuture.completedFuture(null);
            }
            boolean look = !folder.equals(baselineFolder);
            if (look) {
                AgentTurnBaseline old = baseline;
                baseline = null;
                baselineFolder = folder;
                if (old != null) {
                    BASELINE_EXEC.execute(old::close);
                }
            } else if (baseline == null) {
                return CompletableFuture.completedFuture(null); // looked: no linked worktree here
            }
            CompletableFuture<@Nullable String> tree = CompletableFuture.<@Nullable String>supplyAsync(
                            () -> {
                                AgentTurnBaseline b = look ? madeBaseline(folder) : currentBaseline();
                                return b == null ? null : b.tree();
                            },
                            BASELINE_EXEC)
                    .exceptionally(failure -> null)
                    .completeOnTimeout(null, BASELINE_WAIT.toMillis(), java.util.concurrent.TimeUnit.MILLISECONDS);
            turnTree = tree;
            return tree;
        }
    }

    private @Nullable AgentTurnBaseline madeBaseline(Path folder) {
        AgentTurnBaseline made = AgentTurnBaseline.of(AdeWorktrees.SYSTEM, folder);
        synchronized (baselineLock) {
            if (!folder.equals(baselineFolder)) {
                if (made != null) {
                    made.close(); // the session moved on meanwhile
                }
                return null;
            }
            baseline = made;
            return made;
        }
    }

    private @Nullable AgentTurnBaseline currentBaseline() {
        synchronized (baselineLock) {
            return baseline;
        }
    }

    /**
     * The turn's answer came: each file of the worktree that differs from the turn's baseline and is not in the turn
     * yet joins it, with its text from the baseline (a shell command's edits, and any no tool call announced). Never
     * fails.
     */
    private CompletableFuture<Void> catchUpWithBaseline() {
        CompletableFuture<@Nullable String> started;
        synchronized (baselineLock) {
            started = turnTree;
            turnTree = null;
        }
        AgentChangeSets c = changes;
        if (started == null || c == null) {
            return CompletableFuture.completedFuture(null);
        }
        return started.thenAcceptAsync(
                        tree -> {
                            AgentTurnBaseline b = currentBaseline();
                            if (tree == null || b == null || !c.inTurn()) {
                                return;
                            }
                            b.changedSince(tree).forEach((file, before) -> {
                                if (!c.recorded(file)
                                        && EncryptedNames.extensionOf(String.valueOf(file.getFileName())) == null) {
                                    keepBefore(c, file, before);
                                }
                            });
                        },
                        BASELINE_EXEC)
                .exceptionally(failure -> {
                    java.util.logging.Logger.getLogger(AgentSession.class.getName())
                            .log(java.util.logging.Level.FINE, "Turn baseline catch-up failed", failure);
                    return null;
                });
    }

    /** {@link #send} once session {@code sid} is up. */
    private CompletableFuture<String> sendIn(
            String sid,
            long now,
            String label,
            String composed,
            List<AgentMention> attached,
            @Nullable String messageId) {
        // Persist for resume as soon as the session exists — before the turn completes, so a crash mid-turn
        // still leaves the session resumable. Title (from the first prompt) is set once by the store; later
        // prompts only bump ordering/timestamp. rememberSession mutates an ObservableList, so it must run on the
        // FX thread regardless of which thread this stage completes on. The folder is the one the session runs
        // in, set as it was adopted (a private one is made only as the agent starts); null once it was disposed.
        Path folder = sessionFolder;
        if (folder != null) {
            Platform.runLater(() -> ops.rememberSession(sid, folder.toString(), label, now, agent().id()));
        }
        AcpClient c = client; // null when the client was disposed meanwhile
        if (c == null) {
            return CompletableFuture.<String>failedFuture(new IOException(tr("status.agent.noSession")));
        }
        String text = withInstructions(instructionsBeforePrompt, composed);
        instructionsBeforePrompt = null; // sent once, with the session's first prompt
        if (attached.isEmpty()) {
            return prompted(() -> c.prompt(sid, text, List.of(), messageId));
        }
        // Problems, a diff and the like are read from the window and git off the FX thread.
        return attachments(c, attached, folder)
                .thenCompose(blocks -> prompted(() -> c.prompt(sid, text, blocks, messageId)));
    }

    /**
     * {@code composed} with standing instructions before it ({@code instructions}, null for none), for an agent that
     * takes none with its session (H2). Pure.
     */
    static String withInstructions(@Nullable String instructions, String composed) {
        return instructions == null || instructions.isBlank()
                ? composed
                : "<standing_instructions>\n" + instructions.strip() + "\n</standing_instructions>\n\n" + composed;
    }

    /** What {@code attached} sends to {@code c}'s agent, read by the place off the FX thread; a skip says why. */
    private CompletableFuture<List<AcpJson.Attachment>> attachments(
            AcpClient c, List<AgentMention> attached, @Nullable Path folder) {
        return place.attachments(
                attached,
                folder,
                c.acceptsImages(),
                note -> Platform.runLater(() -> {
                    transcript.add(new TranscriptEvent.Line(note));
                    host.setStatus(note);
                }));
    }

    /**
     * Whether this session's agent takes a prompt during a turn at all (the Claude Code CLI; known from the agent once
     * it runs): its queued prompts offer Send during turn while one runs. {@link #canSteer} says whether one can go now.
     */
    boolean takesPromptsDuringTurn() {
        AcpClient c = client;
        return c != null && sessionId != null ? c.steers() : agent().claudeCli();
    }

    /**
     * Whether a prompt can go into the turn that runs now ({@link #steer}): a turn runs, and its agent takes a message
     * during one (the Claude Code CLI; ACP has no such message, so others take a prompt only between turns). FX thread.
     */
    boolean canSteer() {
        AcpClient c = client;
        return c != null && c.steers() && sessionId != null && transcript.busy() && resuming == null;
    }

    /**
     * Writes {@code composed} (and what it attaches) into the turn that runs, under uuid {@code messageId}: the agent
     * takes it in at its next step, and the turn ends once it is answered too (G4). Completes once written; fails when
     * the turn ended first or the agent takes no message during a turn, and the caller sends it as a prompt then.
     */
    CompletableFuture<Void> steer(String composed, List<AgentMention> attached, String messageId) {
        AcpClient c = client;
        String sid = sessionId;
        if (c == null || sid == null) {
            return CompletableFuture.failedFuture(new IOException(tr("status.agent.noSession")));
        }
        if (attached.isEmpty()) {
            return c.steer(sid, composed, List.of(), messageId);
        }
        return attachments(c, attached, sessionFolder).thenCompose(blocks -> c.steer(sid, composed, blocks, messageId));
    }

    /**
     * Whether Rewind to here can take this session's agent back too (G6): its agent rewinds its conversation (the
     * Claude Code CLI). A released session's is known by its agent, and done as it resumes.
     */
    boolean rewindsConversation() {
        AcpClient c = client;
        return c != null && sessionId != null && c.isAlive()
                ? c.rewindsConversation()
                : agentRewinds || agent().claudeCli();
    }

    /**
     * Whether a new session can start as a copy of this one's conversation (Fork from here, H10): its agent copies
     * conversations (the Claude Code CLI). A released session's is known by its agent.
     */
    boolean forksConversation() {
        AcpClient c = client;
        return c != null && sessionId != null && c.isAlive() ? c.forks() : agent().claudeCli();
    }

    /** Whether the agent this session last ran said it rewinds its conversation; kept once it is let go. */
    private volatile boolean agentRewinds;

    /** A rewind of the conversation that waits for the session to resume ({@link #rewindConversation}); or null. */
    private AcpClient.@Nullable ConversationRewind pendingRewind;

    /**
     * Rewinds the agent's conversation to before prompt turn {@code turn}: the agent resumes it at the last message
     * before that prompt ({@link TranscriptModel#resumePoint}), so it no longer has the turns from there. A session
     * whose agent was let go does it as it resumes. Completes with true once done, false once it waits for the resume;
     * fails when the point is not known or the agent refused. FX thread.
     */
    CompletableFuture<Boolean> rewindConversation(int turn) {
        String point = transcript.resumePoint(turn);
        if (point == null) {
            return CompletableFuture.failedFuture(new IOException(tr("ade.rewind.conversation.unknown")));
        }
        AcpClient.ConversationRewind rewind = new AcpClient.ConversationRewind(
                point.equals(TranscriptModel.CONVERSATION_START) ? null : point, transcript.promptMessageId(turn));
        AcpClient c = client;
        String sid = sessionId;
        if (c == null || sid == null || !c.isAlive()) {
            pendingRewind = rewind; // done as the session resumes, before its next prompt goes
            return CompletableFuture.completedFuture(false);
        }
        return c.rewindConversation(sid, rewind).thenApply(v -> true);
    }

    /** Whether a rewind of the conversation waits for this session to resume (tests). */
    boolean rewindWaits() {
        return pendingRewind != null;
    }

    /** The chat whose conversation a new session starts as a copy of (its agent session id), or null. */
    private @Nullable String forkFrom;

    /**
     * Standing instructions still to go before the next prompt, for an agent that takes none with its session
     * ({@link AcpClient#takesInstructions}): set as a new session opens, taken by the first prompt (H2). Any thread.
     */
    private volatile @Nullable String instructionsBeforePrompt;

    /**
     * Starts this session, when its agent first starts, as a copy of agent session {@code parentSessionId}'s
     * conversation (a side session that forks its parent, G6; the Claude Code CLI only). FX thread.
     */
    void forkFrom(@Nullable String parentSessionId) {
        forkFrom(parentSessionId, null);
    }

    /**
     * {@link #forkFrom(String)}, the copy ending at message {@code at} of the parent's conversation (Fork from here,
     * H10; null: where the parent's conversation is now). FX thread.
     */
    void forkFrom(@Nullable String parentSessionId, @Nullable String at) {
        forkFrom = parentSessionId;
        forkAt = parentSessionId == null ? null : at;
    }

    /** The message of {@link #forkFrom}'s conversation the copy ends at, or null for all of it. */
    private @Nullable String forkAt;

    /** Sends the turn's prompt with {@code prompt}, unless Stop came first: then the turn ends {@code cancelled}. */
    private CompletableFuture<String> prompted(java.util.function.Supplier<CompletableFuture<String>> prompt) {
        // The prompt is written under the lock Stop takes: a Stop that sees it sent sends session/cancel after it,
        // never before (a cancel the agent read first left the turn running: review of #2288).
        synchronized (dispatchLock) {
            if (!dispatch.compareAndSet(DISPATCH_WAITING, DISPATCH_SENT)) {
                return CompletableFuture.completedFuture("cancelled");
            }
            beforePromptWrite.accept(this);
            return prompt.get();
        }
    }

    /**
     * Cancels the turn running (the session survives); false when there is no turn or session to cancel. A turn whose
     * prompt has not gone yet (its agent still starting) is cancelled by keeping the prompt back: it ends as soon as
     * the session is up. During a resume, the prompt meant to follow it is kept back ({@link
     * #takeStopWhileResuming}).
     */
    boolean cancel() {
        synchronized (dispatchLock) {
            if (dispatch.compareAndSet(DISPATCH_WAITING, DISPATCH_CANCELLED) || dispatch.get() == DISPATCH_CANCELLED) {
                return true;
            }
            if (resuming != null) {
                stoppedWhileResuming = true; // the prompt meant to follow the resume does not go
                return true;
            }
            AcpClient c = client;
            String sid = sessionId;
            if (c == null || sid == null) {
                return false;
            }
            c.cancel(sid);
            return true;
        }
    }

    /**
     * Whether a Stop waits for the agent to start: the turn's prompt, or the one meant to follow a resume, is kept back,
     * and the turn ends once the agent is up. The ADE says so while the turn still shows as running.
     */
    boolean stopWaitsForStart() {
        return dispatch.get() == DISPATCH_CANCELLED || stoppedWhileResuming;
    }

    /** Whether Stop came during the last resume; asking clears it. FX thread. */
    boolean takeStopWhileResuming() {
        boolean stopped = stoppedWhileResuming;
        stoppedWhileResuming = false;
        return stopped;
    }

    /** Switches the running session's model. */
    void setModel(AcpJson.ModelInfo model) {
        AcpClient c = client;
        String sid = sessionId;
        if (c == null || sid == null) {
            return;
        }
        c.setModel(sid, model.modelId())
                .whenComplete((v, err) -> Platform.runLater(() -> {
                    if (err == null) {
                        currentModelId = model.modelId();
                        transcript.add(new TranscriptEvent.ModelLabel(model.name()));
                        place.choicesChanged(this);
                    } else {
                        host.setStatus(tr(
                                "status.agent.failed",
                                String.valueOf(rootCause(err).getMessage())));
                    }
                }));
    }

    /** The id of the task list shown, when a {@code plan_update} sent it: a {@code plan_removed} of it empties it. */
    private @Nullable String taskPlanId;

    /** Most characters of the agent's last reply a waiting plan keeps as its text. */
    static final int PLAN_TEXT_MAX = 20_000;

    /**
     * A turn that ends with the agent still in a plan mode leaves its plan waiting for the user, in the transcript
     * ({@link TranscriptModel#planWait}): the ADE's plan card offers its actions from there, even once this agent is
     * gone (ADE review 2026-12-10, L3). The agent's last reply is the plan.
     */
    private void planWaitAfterTurn() {
        AcpJson.ModeInfo plan = AdePlanApproval.planMode(modes, currentModeId);
        if (plan == null || planLocked()) {
            return; // a plan-only objective's plan is its result, not one to implement (O2): its reply shows it
        }
        String text = transcript.lastReply();
        text = text == null ? "" : text.strip();
        if (text.length() > PLAN_TEXT_MAX) {
            text = text.substring(0, PLAN_TEXT_MAX);
        }
        transcript.planWait(plan, implementMode(), text);
    }

    /** The agent is in {@link #currentModeId} now: a plan that waits for plan mode to be left no longer waits. */
    private void modeMoved() {
        if (transcript.planWaits() && AdePlanApproval.planMode(modes, currentModeId) == null) {
            transcript.answerPlan(transcript.waitingPlan(), TranscriptEvent.PlanOutcome.LEFT);
        }
    }

    /** Switches the running session's mode. */
    void setMode(AcpJson.ModeInfo mode) {
        setMode(mode, () -> {});
    }

    /** Switches the running session's mode, then runs {@code then} on the FX thread once the agent took it. */
    void setMode(AcpJson.ModeInfo mode, Runnable then) {
        if (planLocked() && !AdePlanApproval.isPlanMode(mode)) {
            // A plan-only objective never leaves its plan mode: not by the mode picker, not by Implement (O2).
            host.setStatus(tr("ade.objective.planOnlyMode", mode.name()));
            return;
        }
        AcpClient c = client;
        String sid = sessionId;
        if (c == null || sid == null) {
            // The agent ended (or never started): nothing switches and nothing is sent, so say so rather than
            // leave an Implement or a mode pick doing nothing (review round 2, A3).
            host.setStatus(tr("agent.mode.noSession"));
            return;
        }
        c.setMode(sid, mode.id())
                .whenComplete((v, err) -> Platform.runLater(() -> {
                    if (err == null) {
                        currentModeId = mode.id();
                        transcript.add(new TranscriptEvent.ModeLabel(mode.name()));
                        place.choicesChanged(this);
                        then.run();
                        modeMoved();
                    } else {
                        modeRefused(mode.id(), err);
                    }
                }));
    }

    /**
     * Reopens chat {@code entry} in a fresh agent: ends the live session, spawns the entry's agent and drives
     * {@code session/load} or {@code session/resume} ({@link com.editora.agent.AcpClient#resumeSession}). An agent
     * that replays the chat as updates (a load does; the Editora Agent and the Claude CLI wrapper do either way)
     * refills the transcript, prompts included. {@code done} runs on the FX thread after the replayed updates, with
     * the failure or null; it does not run for a resume given up for a later choice. FX thread.
     */
    void resume(AgentSessionHistory.Entry entry, Consumer<@Nullable Throwable> done) {
        resume(entry, false, done);
    }

    /**
     * As {@link #resume(AgentSessionHistory.Entry, Consumer)}; with {@code keepShown}, what the transcript shows stays
     * unless the agent replays the chat ({@code session/load}): an ADE chat whose agent was released while idle keeps
     * its turns on screen, even with an agent that only reopens a session (docs/ade-sessions.md, "Idle release").
     */
    void resume(AgentSessionHistory.Entry entry, boolean keepShown, Consumer<@Nullable Throwable> done) {
        // A chat with no folder is stored with a blank one (a private folder is not kept). Path.of("") would be the
        // app's own working directory, often the home folder, with no trust asked: it resumes in a new private
        // folder instead (ADE review 2026-12, R1).
        Path cwd = entry.cwd().isBlank() ? null : Path.of(entry.cwd());
        dispose();
        resuming = entry.sessionId();
        stoppedWhileResuming = false;
        if (!keepShown) {
            transcript.clear();
            transcript.add(new TranscriptEvent.Title(entry.label()));
        }
        busy(true);
        replaying = true;
        keptUntilReplay = keepShown ? entry.label() : null;
        List<AcpJson.McpServer> tools = ops.editoraTools();
        List<String> extra = ops.extraFolders();
        java.util.function.Function<Path, @Nullable String> standing = ops.standingInstructions();
        // A session that ran in a private folder resumes in a new one: that folder went with it. The catalog keeps
        // such a chat with no folder (""), which is not the current directory.
        boolean privateFolder = cwd == null || isPrivateFolder(cwd);
        openSession(privateFolder ? null : cwd, (fresh, folder) -> {
                    if (keepShown && fresh.loadsSessions()) {
                        // The replay that follows is the chat: it replaces what was kept, in inbox order. Its prompts
                        // take the turn numbers they had, which this session's rewind book knows them by.
                        post((Runnable) () -> replaceKeptTranscript(entry.label()));
                    }
                    AcpClient.ConversationRewind rewind = fresh.rewindsConversation() ? pendingRewind : null;
                    // An agent that keeps them in its system prompt gets them again; another has them in its
                    // conversation already, sent before its first prompt.
                    fresh.instructions(standing.apply(folder));
                    return fresh.resumeSession(entry.sessionId(), folder, tools, extra, rewind)
                            .thenApply(info -> {
                                if (rewind != null) {
                                    Platform.runLater(() -> {
                                        if (pendingRewind == rewind) {
                                            pendingRewind = null; // the agent resumed rewound
                                        }
                                    });
                                }
                                return info;
                            });
                })
                .whenComplete((sid, error) -> post((Runnable) () -> {
                    replaying = false; // after the replayed updates, which the inbox applies first
                    keptUntilReplay = null; // nothing was replayed: what was kept is the chat
                    keptPromptTimes.clear();
                    boolean abandoned = error != null && rootCause(error) instanceof AgentCoordinator.Abandoned;
                    if (!abandoned) {
                        resuming = null; // live now, or failed (an abandoned one's dispose already cleared it)
                    }
                    busy(false);
                    if (abandoned) {
                        return; // a later choice replaced it: the session that is current now stays
                    }
                    if (error != null) {
                        dispose();
                    }
                    done.accept(error);
                }));
    }

    /**
     * Clears a kept transcript for the replay that follows, which is the chat: its prompts take the turn numbers they
     * had, which this session's rewind book knows them by. FX thread (in inbox order, before the replayed updates).
     */
    private void replaceKeptTranscript(String title) {
        keptUntilReplay = null;
        keptPromptTimes.clear();
        for (TranscriptEvent e : transcript.entries()) {
            if (e instanceof TranscriptEvent.UserPrompt p && p.at() > 0) {
                keptPromptTimes.add(p);
            }
        }
        transcript.clear();
        transcript.restartTurns();
        transcript.add(new TranscriptEvent.Title(title));
    }

    /**
     * When the replayed prompt {@code text} was sent: the time of the first kept prompt with that text, which is
     * used up with the ones before it; {@link TranscriptEvent#UNKNOWN_TIME} when none matches.
     */
    static long replayedPromptTime(java.util.Deque<TranscriptEvent.UserPrompt> kept, String text) {
        TranscriptEvent.UserPrompt p = replayedPrompt(kept, text);
        return p == null ? TranscriptEvent.UNKNOWN_TIME : p.at();
    }

    /**
     * The kept prompt the replayed prompt {@code text} is: the first with that text, which is used up with the ones
     * before it; null when none matches. It says when it was sent and whether Auto-fix sent it.
     */
    static TranscriptEvent.@Nullable UserPrompt replayedPrompt(
            java.util.Deque<TranscriptEvent.UserPrompt> kept, String text) {
        String wanted = text.strip();
        for (TranscriptEvent.UserPrompt p : kept) {
            if (p.text().strip().equals(wanted)) {
                while (kept.pollFirst() != p) {
                    // the ones before it were not replayed: their times are not this prompt's
                }
                return p;
            }
        }
        return null;
    }

    /** A reply's chunk as this session adds it: of unknown time while a replay shows the chat again. */
    private TranscriptEvent.AgentText replyChunk(String text) {
        return replaying
                ? new TranscriptEvent.AgentText(text, TranscriptEvent.UNKNOWN_TIME)
                : new TranscriptEvent.AgentText(text);
    }

    // --- the agent's lifecycle ----------------------------------------------------------------------

    /** The running client's session, starting the agent + a session on first use (off the FX thread). */
    private CompletableFuture<String> ensureSession() {
        AcpClient c = client;
        String sid = sessionId;
        if (c != null && c.isAlive() && sid != null) {
            return CompletableFuture.completedFuture(sid);
        }
        Path cwd = startFolder(); // null: a private folder, made as the agent starts
        List<AcpJson.McpServer> tools = ops.editoraTools(); // on the FX thread: it reads settings
        List<String> extra = ops.extraFolders();
        java.util.function.Function<Path, @Nullable String> standing = ops.standingInstructions();
        String fork = forkFrom;
        String at = forkAt;
        return openSession(cwd, (fresh, folder) -> {
            if (fork != null && !fresh.forks()) {
                return CompletableFuture.failedFuture(new IOException(tr("ade.sideStart.forkUnsupported")));
            }
            String rules = standing.apply(folder); // off the FX thread: it reads the instruction files
            fresh.instructions(rules);
            // A fork has them in the conversation it copies; an agent that takes them has them in its system prompt.
            instructionsBeforePrompt = fork == null && !fresh.takesInstructions() ? rules : null;
            return fresh.newSession(folder, tools, extra, fork, at).thenApply(info -> {
                if (fork != null) {
                    Platform.runLater(() -> {
                        if (forkFrom == fork) {
                            forkFrom = null; // copied: the session is its own from here
                            forkAt = null;
                        }
                    });
                }
                return info;
            });
        });
    }

    /**
     * Spawns an agent in {@code cwd} (null: a private folder of its own), initializes it and opens a session on it
     * with {@code open} (given that folder), then adopts it. An agent whose initialize or session request fails is
     * stopped: it used to be dropped still running (a refused {@code session/new} or {@code session/resume} left its
     * process for good, even past {@link AgentCoordinator#shutdown}, and on Windows its working folder could not be deleted).
     */
    private CompletableFuture<String> openSession(
            @Nullable Path cwd, BiFunction<AcpClient, Path, CompletableFuture<AcpJson.SessionInfo>> open) {
        long asked = generation.get(); // FX thread: a session that is still starting when this changes is not adopted
        Path project = ops.projectRoot(); // what the session is for: another project later ends it (finding 26)
        com.editora.agent.AgentOutward.Gate gate = place.outwardGate(); // read here, on the FX thread
        return spawnClient(cwd).thenCompose(spawned -> {
            AcpClient fresh = spawned.client();
            return fresh.initialize(true) // subagents: a child's updates are routed to its run (applyUpdate)
                    .thenCompose(init -> open.apply(fresh, spawned.folder()))
                    .thenApply(info -> adoptSession(fresh, info, asked, spawned.folder(), project, gate))
                    .thenCompose(sid -> applyStartChoices(fresh, sid))
                    .whenComplete((sid, error) -> {
                        if (error != null && client != fresh) {
                            release(fresh);
                        }
                    });
        });
    }

    /**
     * Puts the session just adopted in the {@link #startWith} model, then mode, unless it is in them already; completes
     * with {@code sid} once the agent took them, so the first prompt goes after (an Auto session's first turn does not
     * stop to ask). One the agent does not offer is left as the agent's default, and the status line says so; the start
     * choice then follows the agent. A switch that fails says why and does not stop the session. Any thread.
     */
    private CompletableFuture<String> applyStartChoices(AcpClient c, String sid) {
        CompletableFuture<Void> chain = CompletableFuture.completedFuture(null);
        String model = startModelId;
        if (model != null && !model.equals(currentModelId)) {
            AcpJson.ModelInfo offered = models.stream()
                    .filter(m -> m.modelId().equals(model))
                    .findFirst()
                    .orElse(null);
            if (offered == null) {
                startModelId = null;
                notOffered("ade.choice.modelNotOffered", model);
            } else {
                chain = chain.thenCompose(v -> took(
                        c.setModel(sid, model),
                        () -> {
                            currentModelId = model;
                            return new TranscriptEvent.ModelLabel(offered.name());
                        },
                        null));
            }
        }
        String mode = startMode(startModeId);
        if (mode != null && !mode.equals(currentModeId)) {
            AcpJson.ModeInfo offered =
                    modes.stream().filter(m -> m.id().equals(mode)).findFirst().orElse(null);
            if (offered == null) {
                startModeId = null;
                notOffered("ade.choice.modeNotOffered", mode);
            } else {
                chain = chain.thenCompose(v -> took(
                        c.setMode(sid, mode),
                        () -> {
                            currentModeId = mode;
                            return new TranscriptEvent.ModeLabel(offered.name());
                        },
                        err -> modeRefused(mode, err)));
            }
        }
        return chain.thenApply(v -> sid);
    }

    /**
     * The mode the agent starts in: {@code kept}, but a plan mode while the chat is plan only, or once after {@link
     * #startInPlan} (O2), whatever start mode was kept. Any thread: the lock reads a snapshot.
     */
    private @Nullable String startMode(@Nullable String kept) {
        boolean once = startInPlan;
        startInPlan = false;
        if (!once && !planLock.getAsBoolean()) {
            return kept;
        }
        for (AcpJson.ModeInfo m : modes) {
            if (m.id().equals(kept) && AdePlanApproval.isPlanMode(m)) {
                return kept;
            }
        }
        return modes.stream()
                .filter(AdePlanApproval::isPlanMode)
                .map(AcpJson.ModeInfo::id)
                .findFirst()
                .orElse(kept);
    }

    /**
     * Completes once {@code switched} did, never exceptionally: taken, {@code adopt} sets the field at once (so a
     * header refresh still queued shows it) and its label goes to the transcript in the inbox's order; refused,
     * {@code refused} has the error on the FX thread, or (null) the status line says why.
     */
    private CompletableFuture<Void> took(
            CompletableFuture<Void> switched, Supplier<TranscriptEvent> adopt, @Nullable Consumer<Throwable> refused) {
        return switched.handle((v, err) -> {
            if (err == null) {
                TranscriptEvent label = adopt.get();
                post((Runnable) () -> {
                    transcript.add(label);
                    place.choicesChanged(this);
                });
            } else if (refused != null) {
                Platform.runLater(() -> refused.accept(err));
            } else {
                String why = String.valueOf(rootCause(err).getMessage());
                Platform.runLater(() -> host.setStatus(tr("status.agent.failed", why)));
            }
            return null;
        });
    }

    /**
     * The agent refused mode {@code asked}: the status line says which mode it kept and why (not "Agent failed": the
     * session goes on), a start choice of that mode follows the mode in force, and the place forgets it (ADE re-check
     * 2026-12-11, observations 2 and 5). FX thread.
     */
    private void modeRefused(String asked, Throwable err) {
        String why = String.valueOf(rootCause(err).getMessage());
        String kept = modes.stream()
                .filter(m -> m.id().equals(currentModeId))
                .map(AcpJson.ModeInfo::name)
                .findFirst()
                .orElse(currentModeId);
        String agentName = agent().displayName();
        host.setStatus(
                kept != null
                        ? tr("status.agent.modeKept", agentName, kept, why)
                        : tr("status.agent.modeRefused", agentName, asked, why));
        if (asked.equals(startModeId)) {
            startModeId = currentModeId;
            place.choicesChanged(this);
        }
        place.modeRefused(this, asked);
    }

    /** The status line says the agent does not offer {@code id}, and the chat follows the agent's default. */
    private void notOffered(String key, String id) {
        String agentName = agent().displayName();
        post((Runnable) () -> {
            host.setStatus(tr(key, agentName, id));
            place.choicesChanged(this);
        });
    }

    /** A started agent and the folder it runs in. */
    private record Spawned(AcpClient client, Path folder) {}

    /** Each started agent's private folder ({@link AgentCoordinator#makePrivateFolder}), deleted when it is {@link #release}d. */
    private final Map<AcpClient, Path> privateFolders = new ConcurrentHashMap<>();

    /** Stops {@code agent}, then, once its process has ended, deletes its private folder if it has one. Any thread. */
    private void release(AcpClient agent) {
        agent.dispose();
        Path folder = privateFolders.remove(agent);
        if (folder != null) {
            agent.ended()
                    .orTimeout(FX_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)
                    .whenComplete((done, late) -> StagedExport.deleteTree(folder)); // never follows a link
        }
    }

    /**
     * What a chat says when {@code agent}'s {@code command} does not start. Codex's adapter, and Claude Code's on its
     * default command, are npm packages, so the message says which one to install: for Claude Code also when only the
     * deprecated {@code claude-code-acp} is there, which Editora no longer runs. A command of your own is named. Pure.
     */
    static String startFailure(AcpAgentRegistry.AgentDef agent, List<String> command) {
        return switch (agent) {
            case CODEX -> tr("status.ai.codexSetup");
            case CLAUDE ->
                command.equals(AcpAgentRegistry.commandFor(agent.id(), Map.of()))
                        ? tr("status.ai.claudeSetup")
                        : tr("status.agent.startFailed", command.get(0));
            default -> tr("status.agent.startFailed", command.isEmpty() ? agent.id() : command.get(0));
        };
    }

    /** Spawns + starts a fresh ACP process in {@code cwd}, else in a private folder (off the FX thread, on
     *  {@link Place#lifecycle}); completes exceptionally with {@link #startFailure} if the process won't
     *  start. Shared by the fresh-session ({@link #ensureSession}) and resume ({@link #resume}) paths. */
    private CompletableFuture<Spawned> spawnClient(@Nullable Path cwd) {
        return spawnClient(cwd, this, false);
    }

    /**
     * A second agent of this chat's kind in {@code folder}, started and talking to {@code reviewer}, for an AI review
     * of the chat's changes (docs/ade-side-panes.md, "AI review"): not adopted, so nothing of it reaches this chat,
     * and the caller {@link AcpClient#dispose disposes} it. The Claude Code CLI's edit tools are refused before they
     * write and its chat is not kept among the past chats. Called on the FX thread (Settings are read here); started
     * off it.
     */
    CompletableFuture<AcpClient> spawnReviewer(Path folder, AcpClient.Host reviewer) {
        return spawnClient(folder, reviewer, true).thenApply(Spawned::client);
    }

    /**
     * As {@link #spawnClient(Path)}, the agent talking to {@code clientHost}; {@code reviewing}: an AI review's agent,
     * which writes nothing ({@link #spawnReviewer}).
     */
    private CompletableFuture<Spawned> spawnClient(@Nullable Path cwd, AcpClient.Host clientHost, boolean reviewing) {
        List<String> command = commandTokens();
        Map<String, String> environment;
        // The Editora Agent runs in-process: its settings are read here, on the FX thread, like the commands are.
        com.editora.agent.@Nullable AcpTransport inProcess = agent().inProcess()
                ? editoraAgentTransport(cwd, reviewing)
                : agent().claudeCli() ? claudeCliTransport(command, reviewing) : null;
        try {
            var settings = host.settings();
            environment = agent() == AcpAgentRegistry.AgentDef.LMSTUDIO
                    ? LmStudioAgent.environment(
                            settings.getAiLmStudioEndpoint(),
                            settings.getAiLmStudioModel(),
                            settings.getApiKeyFor(AiProvider.LMSTUDIO))
                    : Map.of();
        } catch (IllegalArgumentException e) {
            return CompletableFuture.failedFuture(e);
        }
        return CompletableFuture.supplyAsync(
                () -> {
                    Path folder = cwd;
                    Path made = null;
                    if (folder == null) {
                        try {
                            made = makePrivateFolder();
                        } catch (IOException e) {
                            throw new CompletionException(
                                    new IOException(tr("status.agent.privateFolderFailed", e.getMessage()), e));
                        }
                        folder = made;
                    }
                    AcpClient fresh = inProcess != null
                            ? new AcpClient(inProcess, folder, clientHost)
                            : new AcpClient(
                                    command, folder, clientHost, withFolderEnv(environment, folder), place.chatId());
                    if (made != null) {
                        privateFolders.put(fresh, made);
                    }
                    if (!fresh.start()) {
                        release(fresh);
                        throw new CompletionException(new IOException(startFailure(agent(), command)));
                    }
                    return new Spawned(fresh, folder);
                },
                place.lifecycle());
    }

    /**
     * {@code environment} with what an agent in {@code folder} gets on top ({@link com.editora.agent.AgentProcessEnv}:
     * an ADE worktree's {@code EDITORA_PORT}); {@code environment} wins where both set a variable.
     */
    static Map<String, String> withFolderEnv(Map<String, String> environment, Path folder) {
        Map<String, String> extra = com.editora.agent.AgentProcessEnv.forFolder(folder);
        if (extra.isEmpty()) {
            return environment;
        }
        Map<String, String> out = new java.util.LinkedHashMap<>(extra);
        out.putAll(environment);
        return out;
    }

    /**
     * The Editora Agent for a new chat, configured from Settings now; its editor state is this window's.
     * {@code reviewing}: an AI review's agent, which keeps no chat and starts no side session.
     */
    private com.editora.agent.AcpTransport editoraAgentTransport(@Nullable Path cwd, boolean reviewing) {
        var settings = host.settings();
        com.editora.mcp.@Nullable McpBridge bridge = ops.editorBridge();
        com.editora.harness.AgentConfig config = com.editora.harness.AgentConfig.of(
                settings.getAgentProvider(),
                settings.getAgentEndpoint(),
                settings.getAgentModel(),
                settings.getAgentApiKey(),
                settings.getAgentCostCapUsd(),
                // Read at each prompt: "Include editor context in prompts" governs this agent too.
                // A folder no window has has no editor state (ADE M2 §4).
                () -> bridge == null
                                || !bridge.hasWindow()
                                || !settings.isAgentIncludeContext()
                                || !contextForNextPrompt
                        ? com.editora.harness.EditorState.NONE
                        : com.editora.harness.EditorState.capture(bridge, cwd),
                bridge);
        Path configDir = host.configDir();
        if (configDir != null && !reviewing) { // an AI review's chat is not kept among the past chats
            config = config.withChats(configDir.resolve(com.editora.harness.EditoraAgent.CHATS_FOLDER));
        }
        // The editor's other API keys are hidden from this agent's model like any secret it might read.
        java.util.Set<String> keys = new java.util.HashSet<>();
        List<String> known = new ArrayList<>(List.of(
                settings.getAiApiKey(),
                settings.getAiApiKeyOpenai(),
                settings.getApiKeyFor(com.editora.ai.AiProvider.LMSTUDIO)));
        for (var p : com.editora.ai.AgentProviders.all()) {
            known.add(settings.getAgentApiKey(p.id())); // the agent's keys for its other providers too
        }
        for (String key : known) {
            if (key != null && !key.isBlank()) {
                keys.add(key);
            }
        }
        config = config.withSecrets(keys);
        // An ADE chat's side sessions (docs/ade-side-sessions.md, S4): the same tools the other agents get over MCP.
        // An AI review's agent starts no session of its own.
        config = config.withSideSessions(reviewing ? null : ops.sideSessions());
        return new com.editora.agent.InProcessAcpTransport("editora", com.editora.harness.EditoraAgent.server(config));
    }

    /** Why an AI review's Claude Code CLI may not change a file: the review is read-only. */
    static final String REVIEW_WRITES_NOTHING = "Refused: this is a read-only review, which changes no file.";

    /**
     * The Claude Code CLI agent for a new chat: the {@code claude} program from the command setting ({@code command},
     * its first word, found by {@link com.editora.claudecli.ClaudeCli#locate} at each start, off the FX thread), the
     * model the CLI picks, and {@link #beforeClaudeWrite} before each file it changes. While the
     * {@code agentPreferEditoraTools} setting is on, a chat offered Editora's tools is asked to prefer them.
     * {@code reviewing}: an AI review's agent, whose every change is refused and whose chat is not kept. FX thread.
     */
    private com.editora.agent.AcpTransport claudeCliTransport(List<String> command, boolean reviewing) {
        List<String> extra = command.size() > 1 ? List.copyOf(command.subList(1, command.size())) : List.of();
        com.editora.claudecli.ClaudeCodeAgent.Config config = new com.editora.claudecli.ClaudeCodeAgent.Config(
                () -> locateClaude(command),
                extra,
                "",
                reviewing ? file -> REVIEW_WRITES_NOTHING : this::beforeClaudeWrite,
                reviewing ? file -> {} : this::afterClaudeWrite,
                com.editora.claudecli.ClaudeCodeAgent::startScrubbed,
                com.editora.base.Os.isWindows(),
                reviewing ? null : claudeTranscripts(),
                host.settings().isAgentPreferEditoraTools(),
                place.chatId(),
                reviewing ? (tool, input) -> false : this::editoraAsks); // an AI review is refused whatever it asks for
        return new com.editora.agent.InProcessAcpTransport(
                "claude-cli", com.editora.claudecli.ClaudeCodeAgent.server(config));
    }

    /**
     * Whether Editora shows its own card for this chat's agent calling Editora's tool {@code tool} with {@code input} ({@link
     * com.editora.mcp.McpChats#asksItself}), so the Claude Code CLI's permission card for it is skipped. Reads the
     * setting and the chat's mode as they are now. A wait thread.
     */
    private boolean editoraAsks(String tool, com.fasterxml.jackson.databind.JsonNode input) {
        return com.editora.mcp.McpChats.asksItself(
                tool,
                input.path("dry_run").asBoolean(false),
                host.settings().isMcpEditsNeedApproval(),
                place.chatId() != null,
                currentModeId);
    }

    /** Where the Claude Code CLI's chats are kept to be shown again ({@code claude-cli-chats}); null with no config. */
    com.editora.claudecli.@Nullable ClaudeTranscript claudeTranscripts() {
        Path configDir = host.configDir();
        return configDir == null
                ? null
                : new com.editora.claudecli.ClaudeTranscript(
                        configDir.resolve(com.editora.claudecli.ClaudeTranscript.FOLDER),
                        new com.fasterxml.jackson.databind.ObjectMapper());
    }

    /**
     * Before the Claude Code CLI changes {@code file} with one of its own tools (they write the disk, not a buffer):
     * the change is refused for an encrypted file, the editor's configuration, version-control metadata, a project's
     * {@code .editora} folder, and a file whose buffer holds unsaved text; otherwise the file's text goes to Local
     * History first (refused if that fails) and joins the turn's change set, so Review and Revert see it. Returns why
     * it is refused, or null. The CLI's reader side, never the FX thread.
     */
    private @Nullable String beforeClaudeWrite(Path file) {
        if (EncryptedNames.extensionOf(String.valueOf(file.getFileName())) != null) {
            return ENCRYPTED;
        }
        Path protectedDir = place.writeProtectedDir();
        if (protectedDir != null && com.editora.io.PathContainment.isWithin(protectedDir, file)) {
            return "Refused: " + file + " is inside the editor's configuration directory.";
        }
        if (com.editora.agent.AcpFsGuard.isVcsMetadata(file) || com.editora.agent.AcpFsGuard.isProjectConfig(file)) {
            return "Refused: " + file + " is version-control metadata or a project's .editora folder, which the editor"
                    + " does not let an agent change.";
        }
        try {
            Boolean dirty = fxCall(() -> {
                EditorBuffer open = openBuffer(file);
                return open != null && open.isDirty();
            });
            if (Boolean.TRUE.equals(dirty)) {
                return tr("agent.claudeCli.unsavedBuffer", file.toString());
            }
            String previous = null;
            if (Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                AgentFileWrites.Plan plan = AgentFileWrites.plan(file, "", ops.editorConfigCharset(file));
                previous = plan.existing() != null ? plan.previousText() : null;
                recordBeforeWrite(file, previous);
            }
            AgentChangeSets changes = this.changes;
            if (changes != null) {
                changes.beforeAgentWrite(file, previous, false);
            }
            return null;
        } catch (IOException e) {
            return e.getMessage() != null ? e.getMessage() : tr("agent.claudeCli.noHistoryCopy", file.toString());
        } catch (Exception e) {
            java.util.logging.Logger.getLogger(AgentSession.class.getName())
                    .log(java.util.logging.Level.WARNING, "Claude Code CLI: the copy before a write failed", e);
            return tr("agent.claudeCli.noHistoryCopy", file.toString());
        }
    }

    /**
     * After the Claude Code CLI changed {@code file} with one of its edit tools: its open buffer, if unmodified, is
     * reloaded now. The CLI's reader side, never the FX thread.
     */
    private void afterClaudeWrite(Path file) {
        Platform.runLater(() -> ops.reloadUnmodified(file));
    }

    // --- disk writes an agent announces (docs/ade-acp-v2.md §2) ---------------------------------------------------

    /**
     * A file as it was when a tool call announced it would change it: its text ({@code \n} line ends, as Local History
     * keeps it; null when it did not exist) and, to tell later whether the call changed it, its size and time.
     */
    private record Copy(@Nullable String text, long size, long modified) {}

    /** The copies taken this turn, per tool call that has not ended: call id, then file. Any thread, under itself. */
    private final Map<String, Map<Path, Copy>> announced = new java.util.HashMap<>();

    /**
     * An agent that writes the disk itself announced tool call {@code hint} (docs/ade-acp-v2.md §2): while the call
     * has not run, each file it names is copied, once a turn; when it ended, each file it changed joins the turn's
     * change set with the copy as its text before, and gets a Local History copy of it. A file changed with no copy
     * taken in time (the agent wrote before saying so) gets its text before worked out backwards from the call's
     * diff ({@link AcpEdits#before}). The Claude Code CLI and the Editora Agent keep their own copies, and an agent's
     * write through {@code fs/write_text_file} is recorded there first; a write outside a turn (a replay) is not
     * one. The agent's reader or request thread.
     */
    @Override
    public void beforeEdits(@Nullable String sid, AcpEdits.Hint hint) {
        AgentChangeSets c = changes;
        AcpAgentRegistry.AgentDef a = agent;
        if (c == null || !c.inTurn() || a == null || a.claudeCli() || a.inProcess()) {
            return;
        }
        if (!hint.done()) {
            for (Path file : hint.files()) {
                if (!c.recorded(file) && !announcedCopy(file)) {
                    Copy copy = copyOf(file);
                    if (copy != null) {
                        synchronized (announced) {
                            announced
                                    .computeIfAbsent(hint.toolCallId(), id -> new java.util.LinkedHashMap<>())
                                    .putIfAbsent(file, copy);
                        }
                    }
                }
            }
            return;
        }
        Map<Path, Copy> taken;
        synchronized (announced) {
            taken = announced.remove(hint.toolCallId());
        }
        if (taken != null) {
            taken.forEach((file, copy) -> keepIfChanged(c, file, copy));
        }
        for (AcpEdits.Edit edit : hint.edits()) {
            if (!c.recorded(edit.file()) && (taken == null || !taken.containsKey(edit.file()))) {
                workedOutBackwards(c, edit);
            }
        }
    }

    /** Whether a call of this turn that has not ended holds a copy of {@code file} already. */
    private boolean announcedCopy(Path file) {
        synchronized (announced) {
            for (Map<Path, Copy> copies : announced.values()) {
                if (copies.containsKey(file)) {
                    return true;
                }
            }
            return false;
        }
    }

    /** {@code file} as it is now, or null when the editor will not keep a copy of it (encrypted, binary, too large). */
    private @Nullable Copy copyOf(Path file) {
        if (EncryptedNames.extensionOf(String.valueOf(file.getFileName())) != null) {
            return null; // ADR 0017: never read
        }
        try {
            if (!Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
                return new Copy(null, -1, -1);
            }
            AgentFileWrites.Plan plan = AgentFileWrites.plan(file, "", ops.editorConfigCharset(file));
            return new Copy(
                    plan.previousText(),
                    Files.size(file),
                    Files.getLastModifiedTime(file).toMillis());
        } catch (IOException | RuntimeException refused) {
            return null;
        }
    }

    /** Whether {@code file} is no longer as {@code copy} found it: its size or time moved, or it came or went. */
    private static boolean movedSince(Path file, Copy copy) {
        try {
            if (!Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
                return copy.text() != null;
            }
            return copy.text() == null
                    || Files.size(file) != copy.size()
                    || Files.getLastModifiedTime(file).toMillis() != copy.modified();
        } catch (IOException e) {
            return false;
        }
    }

    /** A call ended: {@code file} joins the turn with {@code copy} as its text before, when the call changed it. */
    private void keepIfChanged(AgentChangeSets c, Path file, Copy copy) {
        if (c.recorded(file)) {
            return; // written through fs/write_text_file, which kept its own text before
        }
        Copy now = copyOf(file);
        boolean changed = now == null ? movedSince(file, copy) : !Objects.equals(now.text(), copy.text());
        if (changed) {
            keepBefore(c, file, copy.text());
        }
    }

    /** A call ended having changed {@code edit}'s file with no copy taken first: its text before, from the diff. */
    private void workedOutBackwards(AgentChangeSets c, AcpEdits.Edit edit) {
        Copy now = copyOf(edit.file());
        if (now == null || now.text() == null) {
            return;
        }
        if (edit.oldText() == null) {
            if (now.text().equals(edit.newText().replace("\r\n", "\n"))) {
                keepBefore(c, edit.file(), null); // the call created it
            }
            return;
        }
        String before = AcpEdits.before(now.text(), edit.oldText(), edit.newText());
        if (before != null && !before.equals(now.text())) {
            keepBefore(c, edit.file(), before);
        }
    }

    /**
     * {@code file}, changed by the agent, joins the turn's change set with {@code before} as its text then (null: it
     * did not exist), after a Local History copy of that text; an open, unmodified buffer of it is reloaded.
     */
    private void keepBefore(AgentChangeSets c, Path file, @Nullable String before) {
        if (before != null) {
            try {
                recordBeforeWrite(file, before);
            } catch (IOException e) {
                java.util.logging.Logger.getLogger(AgentSession.class.getName())
                        .log(java.util.logging.Level.FINE, "No Local History copy of " + file, e);
            }
        }
        c.beforeAgentWrite(file, before, false);
        Platform.runLater(() -> ops.reloadUnmodified(file));
    }

    /**
     * The turn ends with calls that never said they ended: each file one of them copied joins the turn when it moved
     * since. FX thread; one look at each such file's size and time, and none for a turn whose calls all ended.
     */
    private void keepAnnouncedLeftovers(AgentChangeSets c) {
        Map<String, Map<Path, Copy>> left;
        synchronized (announced) {
            if (announced.isEmpty()) {
                return;
            }
            left = new java.util.HashMap<>(announced);
            announced.clear();
        }
        left.values()
                .forEach(copies -> copies.forEach((file, copy) -> {
                    if (!c.recorded(file) && movedSince(file, copy)) {
                        String text = copy.text();
                        if (text != null) {
                            ops.recordHistory(
                                    file, text, kept -> {}); // on this thread: not waited for, as a write here is
                        }
                        c.beforeAgentWrite(file, text, false);
                        ops.reloadUnmodified(file);
                    }
                }));
    }

    /** Adopts a freshly-initialized session: validates the id, promotes {@code fresh} to the live
     *  {@link #client}, stores the model/mode catalogs, and refreshes the header. Disposes {@code fresh}
     *  and throws {@code status.agent.noSession} if the info carries no session id. Returns the session id.
     *  Shared by {@link #ensureSession} and {@link #resume}. */
    private String adoptSession(
            AcpClient fresh,
            AcpJson.SessionInfo info,
            long asked,
            Path folder,
            @Nullable Path project,
            com.editora.agent.AgentOutward.@Nullable Gate gate) {
        if (asked != generation.get()) {
            // Asked for before the window closed, AI was turned off, or New Session / another agent was picked:
            // its prompt must not run in a session nobody sees (MCP review 2026-11-29, finding 2).
            release(fresh);
            throw new CompletionException(new AgentCoordinator.Abandoned());
        }
        if (info.sessionId() == null) {
            release(fresh);
            throw new CompletionException(new IOException(tr("status.agent.noSession")));
        }
        sessionFolder = folder;
        sessionProject = project;
        client = fresh;
        agentRewinds = fresh.rewindsConversation(); // known still once its agent is let go (G6)
        sessionId = info.sessionId();
        outward.start(info.sessionId(), gate); // before the first prompt: the agent's own gate reads it (H5)
        com.editora.agent.AgentLimits.hold(info.sessionId(), limits); // as is what it may not use (C9)
        models = info.models();
        modes = info.modes();
        currentModelId = info.currentModelId();
        currentModeId = info.currentModeId();
        efforts = info.efforts();
        currentEffortId = info.currentEffortId();
        Platform.runLater(this::refreshHeader);
        return info.sessionId();
    }

    // --- AcpClient.Host (reader/request threads — marshal to FX here) --------------------------------

    /**
     * What the agent has sent that the FX thread has not applied yet, in arrival order: session updates
     * ({@link AcpJson.Update}) and config changes ({@link Runnable}). A reply streams as hundreds of small
     * chunks; each used to be its own task on the FX queue. They are now collected and applied by one task
     * per batch, which also joins neighbouring text chunks into a single append.
     */
    private final Queue<Object> inbox = new ConcurrentLinkedQueue<>();

    /** Applies the inbox a frame apart at most: a reply written fast does not own the FX thread. */
    private final PacedDrain inboxDrain = new PacedDrain(this::drainInbox);

    private void post(Object event) {
        inbox.add(event);
        inboxDrain.request();
    }

    private int inboxDrains;

    /** FX tasks that have applied agent events — lets a test show a burst of chunks shares one. */
    int inboxDrains() {
        return inboxDrains;
    }

    /** FX thread: applies everything received so far, in order. */
    void drainInbox() {
        inboxDrains++;
        // A run of reply chunks, or of thought chunks, is applied as one: a reasoning model's thinking streamed one
        // FX update (and one re-set of the open thought's whole text) per chunk (AGENTUI-12).
        // A subagent's chunks are its run's (applyUpdate): a run of chunks is one session's, never the chat's and a
        // subagent's together.
        StringBuilder text = null;
        AcpJson.UpdateKind textKind = null;
        String textRun = null;
        for (Object event = inbox.poll(); event != null; event = inbox.poll()) {
            if (event instanceof AcpJson.Update update && fromDroppedRun(update)) {
                continue;
            }
            if (event instanceof AcpJson.Update update
                    && (update.kind() == AcpJson.UpdateKind.AGENT_MESSAGE
                            || update.kind() == AcpJson.UpdateKind.AGENT_THOUGHT)) {
                String run = runOf(update);
                if (text != null && (textKind != update.kind() || !Objects.equals(textRun, run))) {
                    flushText(textKind, textRun, text);
                    text = null;
                }
                text = (text == null ? new StringBuilder() : text).append(update.text());
                textKind = update.kind();
                textRun = run;
                continue;
            }
            if (text != null) {
                flushText(textKind, textRun, text);
                text = null;
            }
            if (event instanceof Runnable action) {
                action.run();
            } else {
                applyUpdate((AcpJson.Update) event);
            }
        }
        if (text != null) {
            flushText(textKind, textRun, text);
        }
    }

    private void flushText(AcpJson.@Nullable UpdateKind kind, @Nullable String run, StringBuilder text) {
        TranscriptEvent chunk = kind == AcpJson.UpdateKind.AGENT_THOUGHT
                ? new TranscriptEvent.Thought(text.toString())
                : replyChunk(text.toString());
        if (run == null || !transcript.subagentStep(run, chunk)) {
            transcript.add(chunk);
        }
    }

    /**
     * Whether {@code update} comes from, or announces, a run the transcript's bounds dropped: it is let go, neither
     * the chat's own nor a new run (review of #2288).
     */
    private boolean fromDroppedRun(AcpJson.Update update) {
        String id = update.sessionId();
        if (id != null && !id.equals(sessionId) && transcript.droppedRun(id)) {
            return true;
        }
        AcpJson.SubagentPatch patch = update.subagent();
        return patch != null && transcript.droppedRun(patch.sessionId());
    }

    /**
     * The subagent run {@code update} belongs to: its session id, when that is a child this chat's agent announced
     * ({@code subagent_update}); null for the chat's own updates. An update naming an unknown session is the chat's,
     * as before subagents.
     */
    private @Nullable String runOf(AcpJson.Update update) {
        String id = update.sessionId();
        return id != null && !id.equals(sessionId) && transcript.hasRun(id) ? id : null;
    }

    /**
     * Stops subagent run {@code runId} ({@code session/cancel} on the child), when its agent lets the user stop it
     * ({@code capabilities.cancel}). The agent reports the run idle, cancelled, once it stopped. False when it cannot
     * be stopped (no such run, not running, not cancellable, no agent).
     */
    boolean cancelSubagent(String runId) {
        com.editora.session.SubagentRun run = transcript.run(runId);
        AcpClient c = client;
        if (run == null || !run.active() || !run.cancellable() || c == null || !c.isAlive()) {
            return false;
        }
        c.cancel(runId);
        return true;
    }

    @Override
    public void onUsage(String updatedSessionId, AcpJson.Usage usage) {
        post((Runnable) () -> {
            if (Objects.equals(sessionId, updatedSessionId)) {
                transcript.add(new TranscriptEvent.Usage(usageText(usage), usage.costAmount()));
                transcript.add(new TranscriptEvent.ContextUse(usage.used(), usage.size(), usage.parts()));
            }
        });
    }

    @Override
    public void onAvailableCommands(String updatedSessionId, List<AcpJson.AvailableCommand> commands) {
        post((Runnable) () -> {
            if (Objects.equals(sessionId, updatedSessionId)) {
                agentCommands = List.copyOf(commands);
            }
        });
    }

    @Override
    public void onSessionConfig(String updatedSessionId, AcpJson.SessionInfo info) {
        post((Runnable) () -> {
            if (!Objects.equals(sessionId, updatedSessionId)) {
                return;
            }
            models = info.models();
            modes = info.modes();
            currentModelId = info.currentModelId();
            currentModeId = info.currentModeId();
            efforts = info.efforts();
            currentEffortId = info.currentEffortId();
            refreshHeader();
            place.choicesChanged(this); // a selector the agent moved itself (the Claude Code CLI's fallback)
        });
    }

    @Override
    public void onUpdate(AcpJson.Update update) {
        post(update);
    }

    private void applyUpdate(AcpJson.Update update) {
        String kept = keptUntilReplay;
        if (kept != null && replaying && replays(update)) {
            replaceKeptTranscript(kept); // the agent replays a resume it did not promise to: the replay is the chat
        }
        String run = runOf(update);
        if (run != null) {
            applyChildUpdate(run, update);
            return;
        }
        if (update.childSession() != null && update.toolCall() != null) {
            transcript.linkSubagent(update.childSession(), update.toolCall().id());
        }
        switch (update.kind()) {
            case AGENT_MESSAGE -> transcript.add(replyChunk(update.text()));
            case SUBAGENT -> {
                if (update.subagent() != null) {
                    transcript.subagent(update.subagent());
                }
            }
            case TOOL_CALL -> {
                if (update.toolCall() != null) {
                    transcript.add(new TranscriptEvent.ToolCall(update.toolCall()));
                    watchCall(update);
                    observeOutward(update.toolCall());
                    String step = update.toolCall().title();
                    if (step != null && !step.isBlank() && transcript.busy()) {
                        place.activity(
                                this,
                                tr(
                                        "statusbar.agent.step",
                                        step.lines().findFirst().orElse(step)),
                                false);
                    }
                } else {
                    transcript.add(new TranscriptEvent.ToolLine(
                            update.text())); // an agent that names no call id gets a plain line
                }
            }
            case TOOL_CALL_UPDATE -> {
                if (update.toolCall() != null) {
                    transcript.add(new TranscriptEvent.ToolCall(update.toolCall()));
                    watchCall(update);
                    observeOutward(update.toolCall());
                } else if ("failed".equals(update.text())) {
                    transcript.add(new TranscriptEvent.Line("⚙ ✗ " + tr("agent.toolFailed")));
                }
            }
            case AGENT_THOUGHT -> transcript.add(new TranscriptEvent.Thought(update.text()));
            case USER_MESSAGE -> {
                // Only a chat being reopened replays prompts; an agent that echoes the one just sent is not shown
                // twice.
                if (replaying && !update.text().isBlank()) {
                    // Up recalls a reopened chat's prompts too; one Auto-fix sent stays its card.
                    TranscriptEvent.UserPrompt matched = replayedPrompt(keptPromptTimes, update.text());
                    String about = matched == null ? null : matched.autofix();
                    TranscriptEvent.UserPrompt shown = TranscriptEvent.UserPrompt.sentAt(
                            update.text(),
                            null,
                            about == null,
                            matched == null ? TranscriptEvent.UNKNOWN_TIME : matched.at());
                    TranscriptEvent.UserPrompt sent = shown.sentAs(update.messageId(), update.duringTurn());
                    transcript.add(about == null ? sent : sent.byAutofix(about));
                }
            }
            case MESSAGE_MARK -> transcript.add(new TranscriptEvent.MessageMark(update.text()));
            case BACKGROUND -> {
                if (!replaying) {
                    background(AcpJson.Background.of(update.text()));
                }
            }
            case COMPACTED -> {
                // The divider (H9); a reopened chat's replay shows it where it was, with no time.
                AcpJson.Compacted c = AcpJson.Compacted.of(update.text());
                transcript.add(new TranscriptEvent.Compacted(
                        c.trigger(),
                        c.preTokens(),
                        replaying ? TranscriptEvent.UNKNOWN_TIME : System.currentTimeMillis()));
            }
            case PLAN -> {
                taskPlanId = update.planId(); // null: a plain plan update, which no plan_removed takes back
                transcript.add(new TranscriptEvent.Plan(update.planEntries()));
            }
            case PLAN_TEXT -> {
                String planId = update.planId();
                if (planId != null) {
                    transcript.add(new TranscriptEvent.PlanText(planId, update.text()));
                }
            }
            case PLAN_REMOVED -> {
                String planId = update.planId();
                if (planId != null && planId.equals(taskPlanId)) {
                    taskPlanId = null;
                    transcript.add(new TranscriptEvent.Plan(List.of())); // the task list it took back goes
                }
                if (planId != null) {
                    transcript.add(new TranscriptEvent.PlanRemoved(planId));
                }
            }
            case MODE_CHANGED -> {
                currentModeId = update.text();
                transcript.add(new TranscriptEvent.ModeLabel(modeDisplayName(modes, update.text())));
                place.choicesChanged(this);
                modeMoved();
                if (!replaying) {
                    holdPlan(); // the agent left its plan mode by itself: a plan-only objective puts it back
                }
            }
            case OTHER -> {
                // unknown updates are ignored (forward-compatible)
            }
        }
    }

    /** A live tool call update of a running turn goes to the place's loop watch (H7); a replayed one does not. */
    private void watchCall(AcpJson.Update update) {
        if (!replaying && transcript.busy()) {
            place.toolCall(this, update);
        }
    }

    /**
     * An update of subagent run {@code run}: its replies, thoughts and tool calls are the run's steps; a subagent of
     * the subagent is announced as a run of its own. Anything else a child sends (its plan, its mode) is not shown.
     */
    private void applyChildUpdate(String run, AcpJson.Update update) {
        switch (update.kind()) {
            case AGENT_MESSAGE -> transcript.subagentStep(run, new TranscriptEvent.AgentText(update.text()));
            case AGENT_THOUGHT -> transcript.subagentStep(run, new TranscriptEvent.Thought(update.text()));
            case TOOL_CALL, TOOL_CALL_UPDATE -> {
                if (update.toolCall() != null) {
                    transcript.subagentStep(run, new TranscriptEvent.ToolCall(update.toolCall()));
                    observeOutward(update.toolCall());
                }
            }
            case SUBAGENT -> {
                if (update.subagent() != null) {
                    transcript.subagent(update.subagent());
                }
            }
            default -> {
                // a child's plan, mode or replayed prompt: the run's card does not show them
            }
        }
    }

    /** A tool call that ran an outward command nobody was asked about is flagged in the turn (H5). FX thread. */
    private void observeOutward(AcpJson.ToolCall call) {
        outward.observe(call, replaying, host.settings(), sessionProject, transcript::add);
    }

    /**
     * Whether {@code update}, arriving while a chat is resumed, is part of a replay of that chat: a prompt, a reply, a
     * thought, a tool call, a subagent or a plan (or its removal). Selector and command updates come with a plain resume too.
     */
    private static boolean replays(AcpJson.Update update) {
        return switch (update.kind()) {
            case AGENT_MESSAGE,
                    AGENT_THOUGHT,
                    TOOL_CALL,
                    TOOL_CALL_UPDATE,
                    PLAN,
                    PLAN_TEXT,
                    PLAN_REMOVED,
                    SUBAGENT,
                    MESSAGE_MARK,
                    COMPACTED -> true;
            case USER_MESSAGE -> !update.text().isBlank();
            case MODE_CHANGED, BACKGROUND, OTHER -> false;
        };
    }

    @Override
    public void onExit(int code) {
        Platform.runLater(() -> {
            drainInbox(); // the last of what it wrote, before the line that says it stopped
            AcpClient ended = client;
            client = null;
            gatesEnded(sessionId);
            sessionId = null;
            sessionFolder = null;
            sessionProject = null;
            grants.clear(); // "Allow for this session" ends with the session
            // Its models and modes went with it: a plan mode kept here made a failed turn's plan wait for an
            // Implement that could no longer switch (review round 2, A3). The next session reports its own.
            models = List.of();
            modes = List.of();
            currentModelId = null;
            currentModeId = null;
            efforts = List.of();
            currentEffortId = null;
            // The next process has read nothing: what this one read must not let it replace a buffer (MCP review
            // 2026-11-29, finding 30).
            served.clear();
            if (ended != null && !ended.isAlive()) {
                release(ended); // its private folder, if it had one (not a process started since, still running)
            }
            transcript.endRuns(); // its subagents went with it: nothing will report their end (review of #2288)
            if (place.shown(this)) {
                busy(false);
                transcript.add(new TranscriptEvent.Line(tr("agent.exited", code)));
            }
        });
    }

    /** What this session's agent was last shown of each file (by {@link PathKeys#key}); see {@link ServedText}. */
    private final ServedText served = new ServedText();

    /** Orders closed-file writes when the window supplies no app-wide sequencer (tests). */
    private final DocumentWriteSequencer localWrites = new DocumentWriteSequencer();

    /**
     * Writes a file no buffer holds (ADE M2 §5, shared with a windowless folder's writer): the served-text check, a
     * Local History copy first, and a conditional write in the path's ticket. A buffer opened meanwhile refuses.
     */
    private final ProjectFileWriter closedFiles;

    /** FX thread: the buffer holding {@code file} — in this window, else in any other — or null. */
    @Nullable
    EditorBuffer openBuffer(Path file) {
        EditorBuffer here = ops.bufferForPath(file.toString());
        return here != null ? here : ops.bufferInAnotherWindow(file);
    }

    /**
     * The text of {@code file} as the agent would read it now: its open buffer's (in any window), else the disk's,
     * decoded the way the editor opens it; null when it does not exist. Remembers nothing for the agent. Off the FX
     * thread.
     */
    @Nullable
    String textNow(Path file) throws Exception {
        String open = fxCall(() -> {
            EditorBuffer b = openBuffer(file);
            return b == null || b.encryption().isEncrypted() ? null : b.getContent();
        });
        if (open != null) {
            return open;
        }
        return diskText(file);
    }

    /**
     * {@code file}'s text on disk, decoded the way the editor opens it; null when it does not exist. The ADE's Diff
     * pane reads a file no window has open through it, with no FX round trip (ADE review 2026-12-10, W12). Off the FX
     * thread.
     */
    @Nullable
    String diskText(Path file) throws IOException {
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            return null;
        }
        return AgentFileWrites.decode(Files.readAllBytes(file), ops.editorConfigCharset(file));
    }

    /**
     * Removes {@code file}, made since a turn checkpoint (Rewind, H4), while it still holds {@code expected}: null when
     * done, else why not. A file open in a window is not removed. FX thread.
     */
    CompletableFuture<@Nullable String> remove(Path file, String expected) {
        CompletableFuture<@Nullable String> done = new CompletableFuture<>();
        String name = String.valueOf(file.getFileName());
        if (openBuffer(file) != null) {
            done.complete(tr("ade.rewind.removeOpen", name));
            return done;
        }
        served.forget(PathKeys.key(file));
        place.lifecycle().execute(() -> {
            String failure = null;
            try {
                String now = java.nio.file.Files.readString(file, java.nio.charset.StandardCharsets.UTF_8);
                if (!LineEndings.toLf(now).equals(LineEndings.toLf(expected))) {
                    failure = tr("ade.diff.changedSince", name);
                } else {
                    java.nio.file.Files.deleteIfExists(file);
                }
            } catch (IOException | RuntimeException e) {
                failure = tr("ade.rewind.removeFailed", name);
            }
            String reason = failure;
            Platform.runLater(() -> {
                AgentChangeSets sets = changes;
                if (reason == null && sets != null) {
                    sets.filesPutBack();
                }
                done.complete(reason);
            });
        });
        return done;
    }

    /**
     * Puts {@code file} back to {@code text} at your asking (Undo of a hunk or of a turn, docs/ade-worktrees.md): in
     * its open buffer as one undoable edit, else on disk with a Local History copy first, in the file's own encoding
     * and line endings, and only while it still holds {@code expected} (what you were shown). The agent must read the
     * file again before it writes it. Completes on the FX thread with null when done, else the reason it was not.
     * FX thread.
     */
    CompletableFuture<@Nullable String> putBack(Path file, String expected, String text) {
        CompletableFuture<@Nullable String> done = new CompletableFuture<>();
        // A file put back changes what the chat's header and Diff pane count: they read again (ADE review 2026-12-10,
        // U7: the header kept its +N -M after a hunk Undo or a rewind until a later refresh).
        done.thenAccept(failure -> {
            AgentChangeSets sets = changes;
            if (failure == null && sets != null) {
                sets.filesPutBack();
            }
        });
        String key = PathKeys.key(file);
        served.forget(key); // what the agent read is no longer what is there
        EditorBuffer open = openBuffer(file);
        if (open != null) {
            if (!LineEndings.toLf(open.getContent()).equals(LineEndings.toLf(expected))) {
                done.complete(tr("ade.diff.changedSince", String.valueOf(file.getFileName())));
            } else if (!DiffCoordinator.restore(open, text)) {
                done.complete(tr("ade.diff.notWritable", String.valueOf(file.getFileName())));
            } else {
                done.complete(null);
            }
            return done;
        }
        place.lifecycle().execute(() -> {
            String failure = null;
            try {
                ServedText shown = new ServedText();
                shown.served(key, expected);
                writer(shown)
                        .write(file, key, text, ops.editorConfigCharset(file), ProjectFileWriter.OpenBuffers.REFUSE);
            } catch (IOException | RuntimeException e) {
                failure = e.getMessage() == null ? e.toString() : e.getMessage();
            }
            String reason = failure;
            Platform.runLater(() -> {
                ops.reloadUnmodified(file);
                done.complete(reason);
            });
        });
        return done;
    }

    @Override
    public String readTextFile(String path, @Nullable Integer line, @Nullable Integer limit) throws Exception {
        Path file = sessionPath(path);
        String key = PathKeys.key(file);
        if (EncryptedNames.extensionOf(String.valueOf(file.getFileName())) != null) {
            throw new IOException(ENCRYPTED); // ADR 0017: neither the decrypted text nor the ciphertext
        }
        String left = limits.readRefusal(file); // C11
        if (left != null) {
            throw new IOException(left);
        }
        String text = fxCall(() -> {
            EditorBuffer open = openBuffer(file);
            if (open == null) {
                return null;
            }
            if (open.encryption().isEncrypted()) {
                throw new IllegalStateException(ENCRYPTED);
            }
            String live = open.getContent();
            served.served(key, live); // in the same FX turn as the read: nothing can be typed in between
            return live;
        });
        if (text == null) {
            // Decoded the way the editor opens the file, so a write can put the same encoding back.
            text = AgentFileWrites.decode(Files.readAllBytes(file), ops.editorConfigCharset(file));
            served.served(key, text);
        }
        return slice(text, line, limit);
    }

    @Override
    public void writeTextFile(String path, @Nullable String content) throws Exception {
        Path file = sessionPath(path);
        if (EncryptedNames.extensionOf(String.valueOf(file.getFileName())) != null) {
            throw new IOException(ENCRYPTED); // an agent's text would land in an encrypted file's name, unencrypted
        }
        String limited = limits.refusal(com.editora.agent.AgentLimits.Tool.EDIT, file); // C9
        if (limited != null) {
            throw new IOException(limited);
        }
        String key = PathKeys.key(file);
        String body = content == null ? "" : content;
        // null = no buffer holds the file; "" = applied to its buffer; anything else = why it was refused. The span
        // that differs is worked out here, on the agent's thread, against the buffer's text at a version, and
        // applied on the FX thread only to that version (PERF-01, Pauta 6.2.0); worked out again when typed into.
        String refusal = null;
        String bodyLf = LineEndings.toLf(body); // what the buffer holds once it is applied
        EditorBuffer.PreparedEdit.Base base = fxCall(() -> baseOf(openBuffer(file)));
        for (int tries = 3; base != null; tries--) {
            EditorBuffer.PreparedEdit prepared = base.to(bodyLf);
            long version = base.version();
            OpenWrite attempt = fxCall(() -> {
                EditorBuffer open = openBuffer(file);
                if (open == null) {
                    return new OpenWrite(null, null);
                }
                if (open.docVersion() != version) {
                    return new OpenWrite(null, baseOf(open));
                }
                return new OpenWrite(applyToOpenBuffer(open, key, bodyLf, path, prepared), null);
            });
            refusal = attempt.refusal();
            base = attempt.again();
            if (base != null && tries <= 1) {
                refusal = "The buffer for " + path + " kept changing while the edit was applied; read it and retry.";
                break;
            }
        }
        if (refusal == null) {
            writeClosedFile(file, key, body);
        } else if (!refusal.isEmpty()) {
            throw new IOException(refusal);
        }
    }

    /**
     * FX thread: replaces the whole document of {@code open} with the agent's text — in whichever window the
     * buffer lives. Undoable and review-first: the buffer goes dirty and the user saves (one undo reverts the
     * edit); nothing is written to disk. Returns {@code ""} when applied, else the reason it was refused.
     *
     * <p>This is the one place an ACP write replaces a buffer's text.
     */
    private @Nullable String applyToOpenBuffer(
            EditorBuffer open, String key, String body, String path, EditorBuffer.PreparedEdit prepared) {
        if (!open.isEditable()) {
            return "Cannot apply an agent edit to read-only buffer " + path;
        }
        // The agent sends the whole file as it believes it to be. Text typed since it last read the buffer —
        // or unsaved text it never read at all — would be replaced without notice.
        String stale = served.check(key, open.getContent(), open.isDirty()).refusal(path, "fs/read_text_file");
        if (stale != null) {
            return stale;
        }
        // A buffer without undo (large-file mode) keeps a Local History copy first, or refuses.
        NoUndoGuard.Verdict verdict = NoUndoGuard.check(open, tr("noUndo.op.agent"));
        if (!verdict.allowed()) {
            return verdict.message();
        }
        String was = open.getContent();
        // The agent read getContent() (the whole file), so widen a narrowed buffer rather than nest the file in it.
        // The version was checked by the caller. In a Live Collab session the write is the agent's: a participant of
        // its own, named after the agent picked here.
        if (com.editora.editor.collab.BufferCollab.of(open) == null) {
            open.applyPreparedWholeText(prepared, body);
        } else {
            com.editora.editor.collab.BufferCollab.byAgent(
                    open, agent().displayName(), () -> open.applyPreparedWholeText(prepared, body));
        }
        AgentChangeSets changes = this.changes;
        if (changes != null && open.getPath() != null) {
            changes.beforeAgentWrite(open.getPath(), was, true); // the turn's change set: what it was, once applied
        }
        served.served(key, body); // its own write (LF, as the buffer holds it) is text it knows
        host.setStatus(tr("status.agent.editedBuffer", open.getTitle()));
        return "";
    }

    /**
     * Agent request thread: replaces (or creates) a file no window has open. There is no undo and no review
     * step on this path, so the previous text goes to Local File History before anything is written, the
     * bytes keep the file's own encoding, byte-order mark and line endings, and the replacement is
     * conditional on the file still being what was snapshotted and on no buffer having opened it meanwhile.
     */
    private void writeClosedFile(Path file, String key, String body) throws Exception {
        ProjectFileWriter.Written written =
                closedFiles.write(file, key, body, ops.editorConfigCharset(file), ProjectFileWriter.OpenBuffers.REFUSE);
        AgentFileWrites.Plan plan = written.plan();
        // Kept in the turn once written: a refused or failed write changed nothing, and a new file it refused was
        // reported by Revert as created (MCP review 2026-11-29, finding 29).
        AgentChangeSets changes = this.changes;
        if (changes != null) {
            changes.beforeAgentWrite(file, plan.existing() != null ? plan.previousText() : null, false);
        }
        // No buffer held this path (a brand-new file, or one with no tab) — open it as a background tab so
        // the user actually sees what the agent wrote, instead of it only landing on disk with no visible tab.
        Platform.runLater(() -> {
            ops.reloadUnmodified(file); // no buffer to reload: a program running from the folder hears of the edit
            ops.refreshProjectTree();
            ops.openBackgroundBuffer(file);
        });
    }

    /** Agent request thread: the previous text is in Local File History, durably, or the write does not happen. */
    private void recordBeforeWrite(Path file, @Nullable String previousText) throws IOException {
        CompletableFuture<Boolean> durable = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                ops.recordHistory(file, previousText, durable::complete);
            } catch (RuntimeException failure) {
                durable.complete(false);
            }
        });
        boolean kept;
        try {
            kept = Boolean.TRUE.equals(durable.get(FX_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            kept = false;
        } catch (ExecutionException | TimeoutException e) {
            kept = false;
        }
        if (!kept) {
            throw new IOException("Refused: could not keep a Local History copy of " + file
                    + " before replacing it, so it was left untouched.");
        }
    }

    /** The agent may edit the project, never the editor's own settings/keymaps/plugins (which can run code). */
    @Override
    public @Nullable Path writeProtectedDirectory() {
        return place.writeProtectedDir();
    }

    @Override
    public CompletableFuture<String> requestPermission(String title, List<AcpJson.PermissionOption> options) {
        return requestPermission(new AcpJson.PermissionRequest(title == null ? "" : title, options, null));
    }

    /**
     * Asks in the transcript, not in a dialog: the window stays usable while the request waits, and the keys the user
     * is typing go on to where they were typing. The panel opens, without taking the focus, so the request is seen,
     * and the status line says one waits. The card offers how long the answer lasts (once, this session, always in
     * the project); a request a kept answer covers is allowed unasked ({@link AgentPermissionGrants}).
     */
    @Override
    public CompletableFuture<String> requestPermission(AcpJson.PermissionRequest request) {
        CompletableFuture<String> f = new CompletableFuture<>();
        long[] card = {-1}; // the card's id once shown; FX thread
        // The agent withdrew the request ($/cancel_request, docs/ade-acp-v2.md §4): its card closes unanswered.
        f.whenComplete((answer, error) -> {
            if (f.isCancelled()) {
                Platform.runLater(() -> {
                    if (card[0] >= 0) {
                        transcript.settlePermission(card[0], null);
                    }
                });
            }
        });
        Platform.runLater(() -> {
            if (f.isDone()) {
                return; // withdrawn before it was shown
            }
            drainInbox(); // the request is asked after the text that led up to it
            if (request.isQuestion()) {
                // The agent's questions (docs/ade-transcript.md, "Questions"): only the user answers them, whatever
                // rule or mode is kept, so no grant applies. The chat waits on you meanwhile, as for a permission.
                card[0] = askOnCard(request, f::complete);
                return;
            }
            if (planLocked() && AdePlanApproval.isPlanRequest(request)) {
                AcpJson.PermissionOption keep = AdePlanApproval.rejectOption(request.options());
                if (keep != null) {
                    // Plan only (O2): the plan shows as written, and the agent is told to keep planning, before any
                    // kept rule could allow leaving plan mode.
                    transcript.add(new TranscriptEvent.PlanText(
                            "plan-only-" + (++plansKept), AdePlanApproval.planText(request)));
                    transcript.add(new TranscriptEvent.Line(tr("ade.objective.keptPlanning")));
                    f.complete(keep.optionId());
                    return;
                }
            }
            if (limited(request) != null) {
                // C9: the stage, a policy or its agent file does not permit it, whatever rule was kept. The agent gets
                // the reason from its brief: a refused request carries none.
                AcpJson.PermissionOption no = AdePlanApproval.rejectOption(request.options());
                transcript.add(new TranscriptEvent.Line(tr("ade.objective.limits.refused", request.title())));
                f.complete(no == null ? null : no.optionId());
                return;
            }
            Path folder = sessionFolder;
            Path project = sessionProject;
            AgentOutwardCards.Outcome gated = outward.check(request, host.settings(), project);
            if (gated != null) {
                askOutward(gated, f);
                return;
            }
            AgentPermissionGrants.Asked asked = AgentPermissionGrants.ask(
                    request, folder == null ? project : folder, project, place.writeProtectedDir());
            String kept = grants.allowedByRule(asked, host.settings());
            if (kept != null) {
                f.complete(kept);
                return;
            }
            AcpJson.PermissionRequest shown = namedForRun(asked).shown();
            place.show(this, true); // asked where the chat shows, built if it was not yet, and seen
            if (AdePlanApproval.isPlanRequest(shown)) {
                transcript.planAsked(AdePlanApproval.planText(shown)); // its written plan is this card's
            }
            card[0] = transcript.askPermission(shown, chosen -> {
                String answer = grants.answered(asked, chosen, host.settings(), host::save);
                f.complete(answer);
                if (transcript.busy()) {
                    place.activity(this, tr("statusbar.agent.working"), false);
                }
                if (transcript.pendingPermissions() == 0) {
                    host.setStatus(null); // "answer in …" is answered (AGENTUI-11)
                }
            });
            host.setStatus(place.permissionWaiting());
            place.activity(this, tr("statusbar.agent.waiting"), true);
        });
        return f;
    }

    /**
     * An outward command's request (H5): answered unasked when the project allows its class, else asked on its outward
     * card, which no kept rule answers. FX thread.
     */
    private void askOutward(AgentOutwardCards.Outcome gated, CompletableFuture<String> f) {
        AcpJson.PermissionRequest card = gated.card();
        if (card == null) {
            f.complete(gated.allowWith());
            return;
        }
        askOnCard(card, chosen -> f.complete(AgentOutwardCards.answered(gated, chosen, host.settings(), host::save)));
    }

    /**
     * The rule "Start, and allow for this chat" keeps on a side session's start card (docs/ade-side-sessions.md, D2): a
     * session rule, never kept Always. No agent request can produce it, as {@link com.editora.agent.PermissionScopes#ruleFor} keys a
     * request's rule by its kind and title.
     */
    static final String START_RULE = "ask:start_session";

    /** The start card's "Start, and allow for this chat" option id ({@link #askToStart}). */
    static final String START_ALLOW_OPTION = "editora.sideSession.startAllow";

    /** Whether this chat's agent may start side sessions unasked: the user answered a start card so. FX thread. */
    boolean startsAllowed() {
        return grants.keeps(START_RULE);
    }

    /**
     * Asks the user, on {@code card} in this chat's transcript, whether its agent may start a side session
     * (docs/ade-side-sessions.md, "Starting a side session"); {@code answered} gets the option chosen, or null when
     * the card ended unanswered. {@link #START_ALLOW_OPTION} is kept for the session. Returns the card's id, to
     * withdraw it. The chat waits on you meanwhile, as for any permission request. FX thread.
     */
    long askToStart(AcpJson.PermissionRequest card, Consumer<@Nullable String> answered) {
        return askOnCard(card, chosen -> {
            if (START_ALLOW_OPTION.equals(chosen)) {
                grants.keep(START_RULE);
            }
            answered.accept(chosen);
        });
    }

    /**
     * Asks the user a question of Editora's own (not the agent's), on {@code card} in this chat's transcript: a side
     * session's start, or a site for the chat's browser tab (docs/ade-browser.md, "Which sites the agent may open").
     * No permission rule answers it unasked, whatever the chat's mode. {@code answered} gets the option chosen, or null
     * when the card ended unanswered. The chat waits on you meanwhile, as for any permission request. Returns the
     * card's id, to withdraw it. FX thread.
     */
    long askOnCard(AcpJson.PermissionRequest card, Consumer<@Nullable String> answered) {
        place.show(this, true); // the chat waits on you: said where it is not shown
        long id = transcript.askPermission(card, chosen -> {
            answered.accept(chosen);
            if (transcript.busy()) {
                place.activity(this, tr("statusbar.agent.working"), false);
            }
            if (transcript.pendingPermissions() == 0) {
                host.setStatus(null);
            }
        });
        host.setStatus(place.permissionWaiting());
        place.activity(this, tr("statusbar.agent.waiting"), true);
        return id;
    }

    /**
     * {@code asked} as its card shows it: a request from a subagent's child session names the subagent ("Alpha check:
     * Run touch alpha.txt"), so the user knows which one asks (docs/ade-side-sessions.md, part A). The rule an answer
     * keeps is the request's own, whoever asks.
     */
    private AgentPermissionGrants.Asked namedForRun(AgentPermissionGrants.Asked asked) {
        String child = asked.original().sessionId();
        com.editora.session.SubagentRun run = child == null || child.equals(sessionId) ? null : transcript.run(child);
        if (run == null || run.title().isBlank()) {
            return asked;
        }
        String what = asked.shown().title().isBlank()
                ? tr("agent.subagent.permission.untitled")
                : asked.shown().title();
        return new AgentPermissionGrants.Asked(
                asked.original(),
                asked.shown().titled(tr("agent.subagent.permission", run.title(), what)),
                asked.rule(),
                asked.project());
    }

    /** FX thread: what a whole-document write to {@code open} is worked out against; null without a buffer. */
    private static EditorBuffer.PreparedEdit.@Nullable Base baseOf(@Nullable EditorBuffer open) {
        return open == null ? null : new EditorBuffer.PreparedEdit.Base(open.docVersion(), open.getContent());
    }

    /** One try at writing to an open buffer: the refusal ({@code ""} applied, null no buffer), or a newer base. */
    private record OpenWrite(@Nullable String refusal, EditorBuffer.PreparedEdit.@Nullable Base again) {}

    /**
     * Runs {@code task} on the FX thread and blocks (with a timeout) for its result — for the fs bridge, which
     * the agent calls on its own request threads. A task the FX thread has not started when the wait ends is
     * cancelled, so a request answered with a timeout is not applied afterwards (see {@link FxCall}).
     */
    private static <T> T fxCall(Supplier<T> task) throws Exception {
        return FxCall.call(task, FX_TIMEOUT_MILLIS);
    }

    /**
     * Counts the sessions given up ({@link #dispose}): a session that was still starting when it moved on is
     * stopped instead of adopted ({@link #adoptSession}). Written on the FX thread; read where a session starts.
     */
    private final java.util.concurrent.atomic.AtomicLong generation = new java.util.concurrent.atomic.AtomicLong();

    /**
     * Ends the live session: stops its agent (its process tree and its private folder go with it), forgets what it was
     * shown, and gives up a session still starting. The transcript stays. FX thread.
     */
    void dispose() {
        synchronized (baselineLock) {
            AgentTurnBaseline old = baseline;
            baseline = null;
            baselineFolder = null;
            turnTree = null;
            if (old != null) {
                BASELINE_EXEC.execute(old::close);
            }
        }
        agentCommands = List.of();
        resuming = null;
        place.activity(this, null, false);
        if (background.active()) {
            // The agent goes, and its background commands with it: nothing will say they ended.
            AcpJson.Background was = background;
            background = AcpJson.Background.NONE;
            if (busyForOwnTurn) {
                busyForOwnTurn = false;
                busy(false);
            }
            place.backgroundChanged(this, was);
        }
        generation.incrementAndGet();
        // What the old agent wrote and no drain has applied yet goes with it: a drain already scheduled would add the
        // old reply's tail after a New Session cleared the transcript (ADE review 2026-12, L10). The queued
        // Runnables stay: each checks the session id, and a start's completion must still run.
        inbox.removeIf(e -> e instanceof AcpJson.Update);
        AcpClient c = client;
        client = null;
        gatesEnded(sessionId);
        sessionId = null;
        sessionFolder = null;
        sessionProject = null;
        grants.clear(); // "Allow for this session" ends with the session
        served.clear(); // the next agent process has read nothing yet
        models = List.of();
        modes = List.of();
        currentModelId = null;
        currentModeId = null;
        efforts = List.of();
        currentEffortId = null;
        // agent intentionally NOT reset here — it's a longer-lived runtime selection that outlives a
        // session teardown; only switchAgentClient / a cross-agent resume changes it.
        if (c != null) {
            release(c); // its private folder goes with it
        }
        transcript.endRuns(); // the subagents of the session let go: nothing will report their end
        place.ended(this);
        if (place.shown(this)) {
            busy(false);
            transcript.add(new TranscriptEvent.ModelLabel(null));
            transcript.add(new TranscriptEvent.ModeLabel(null));
            transcript.add(new TranscriptEvent.Usage(null));
            // Keep showing which agent is selected.
            transcript.add(new TranscriptEvent.AgentLabel(agent().displayName()));
            transcript.add(new TranscriptEvent.Plan(List.of()));
        }
    }

    /**
     * The folder a new session starts in: the project root, else the active file's folder; null with neither (it
     * then gets a private, empty folder of its own, never the home folder: finding 27). FX thread.
     */
    @Nullable
    Path startFolder() {
        Path root = ops.projectRoot();
        if (root != null) {
            return root;
        }
        EditorBuffer b = host.activeBuffer();
        Path path = b == null ? null : b.getPath();
        return b != null && path != null && host.isLocalBuffer(b) && path.getParent() != null
                ? path.toAbsolutePath().getParent()
                : null;
    }

    /**
     * The agent's command tokens: its per-client Settings override if set, else its registry default (a fully blank
     * one falls back to {@link AgentCoordinator#DEFAULT_COMMAND}).
     */
    private List<String> commandTokens() {
        List<String> tokens =
                AcpAgentRegistry.commandFor(agent().id(), AgentCoordinator.commandOverrides(host.settings()));
        return tokens.isEmpty() ? List.of(AgentCoordinator.DEFAULT_COMMAND) : tokens;
    }
}
