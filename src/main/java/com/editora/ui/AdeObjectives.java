package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.UnaryOperator;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.application.Platform;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.stage.Window;

import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import com.editora.command.KeymapManager;
import com.editora.command.TextInputKeymap;
import com.editora.config.SharedConfig;
import com.editora.editor.UiZoom;
import com.editora.mcp.McpChats;
import com.editora.objective.AgentProfile;
import com.editora.objective.ArtifactIndex;
import com.editora.objective.Budget;
import com.editora.objective.Criterion;
import com.editora.objective.Decision;
import com.editora.objective.Evidence;
import com.editora.objective.GroupReview;
import com.editora.objective.Objective;
import com.editora.objective.ObjectiveAttention;
import com.editora.objective.ObjectiveBrief;
import com.editora.objective.ObjectiveCommand;
import com.editora.objective.ObjectiveEvent;
import com.editora.objective.ObjectiveLimits;
import com.editora.objective.ObjectivePolicy;
import com.editora.objective.ObjectiveReconciler;
import com.editora.objective.ObjectiveSpec;
import com.editora.objective.ObjectiveState;
import com.editora.objective.ObjectiveStore;
import com.editora.objective.ObjectiveStores;
import com.editora.objective.ObjectiveTransitions;
import com.editora.objective.Plan;
import com.editora.objective.PlanMatcher;
import com.editora.objective.PlanStep;
import com.editora.objective.ReviewGroup;
import com.editora.objective.Role;
import com.editora.objective.RunStatus;
import com.editora.objective.TurnRecord;
import com.editora.objective.WorkspaceRevision;
import com.editora.project.ProjectServicesRegistry;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.session.TurnEvidence;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * An ADE window's side of objectives (docs/design/ade/gap-analysis.md §8, O1): the commands, the reconciling of the
 * store with what the window's chats do, the brief that goes with a chat's next prompt, and what each chat's {@link
 * AdeObjectiveCard} shows. Made only when objectives are switched on ({@link ObjectiveStores#enabled}); with them off,
 * the window has none, and no store is read or written. FX thread, but for the store's tasks.
 *
 * <p>It keeps no state of its own that a restart needs: the store holds the objectives, and the catalog the chats'
 * statuses. What it keeps in memory (which brief is due, which card is open) is rebuilt or harmless to lose.
 */
final class AdeObjectives implements AdeChatLifecycle.ObjectiveHooks, AdeSessionTools.ObjectiveTools {

    static final String MAKE = "ade.makeObjective";
    static final String EDIT = "ade.editObjective";
    static final String ACCEPT = "ade.acceptObjective";
    static final String CANCEL = "ade.cancelObjective";
    static final String GIVE_UP = "ade.giveUpObjective";
    static final String MISSION_CONTROL = "ade.missionControl";
    static final String PAUSE = "ade.pauseObjective";

    /** Takes the files of the shown session's objective over, to edit them by hand (C12). */
    static final String TAKE_OVER = "ade.takeOverObjective";
    /** Another agent or model leads the objective (C13). */
    static final String HAND_OFF = "ade.handOffObjective";
    /** The same objective, tried another way in a worktree of its own (C13). */
    static final String ATTEMPT = "ade.anotherAttempt";
    /** What the objective leaves to read (C13). */
    static final String ARTIFACTS = "ade.showArtifacts";

    /** Shows the IDE window on the objective's folder, with its strip (C12). */
    static final String HYBRID = "ade.showHybrid";

    static final String RESUME = "ade.resumeObjective";
    static final String REVIEW = "ade.reviewObjective";
    static final String ACCEPT_COMMIT = "ade.acceptObjectiveCommit";
    static final String ACCEPT_PR = "ade.acceptObjectivePr";
    /** Pins the Files pane's selected file for the shown session's objective, or unpins it (C11). */
    static final String PIN_FILE = "ade.pinObjectiveFile";
    /** Leaves the Files pane's selected file or folder out of the objective, or takes it back in (C11). */
    static final String LEAVE_OUT_FILE = "ade.leaveOutObjectiveFile";

    /** Where the keyboard goes when an objective is opened (O7): its card, a decision of it, or its Accept. */
    enum Focus {
        OVERVIEW,
        DECISION,
        REVIEW,
        /** Its Hand Off menu, open (C13). */
        HAND_OFF,
        /** Its Another Attempt menu, open (C13). */
        ATTEMPT
    }

    private static final Logger LOG = Logger.getLogger(AdeObjectives.class.getName());

    /** What the window gives. */
    interface Host {
        /** Chat {@code id}'s record. */
        Optional<SessionRecord> record(String id);

        /** The chat the focused side shows, by record id; null for none. */
        @Nullable
        String shownId();

        AdeWindow.Echo echo();

        /** The projects' recipes, policies and agent files (C9); null offers none. */
        default AdeObjectiveComposer.@Nullable Recipes recipes() {
            return null;
        }

        @Nullable
        Window window();

        /** The objectives changed, or what a card shows: the window shows each side's card again. */
        void changed();

        /** The redaction a chat's logged texts go through. */
        UnaryOperator<String> redact();

        /** The keymap the dialog's text fields follow (Emacs keys in Emacs). */
        @Nullable
        KeymapManager keymap();

        /** Chat {@code id}'s objective became plan only: its live agent goes back to its plan mode. */
        default void holdPlan(String id) {}

        /** Whether chat {@code id}'s agent offers a plan mode; null while it is not known (not started). */
        default @Nullable Boolean hasPlanMode(String id) {
            return null;
        }

        /**
         * Sends {@code text} to chat {@code id} as its next prompt (O3: a decision's answer): queued after a running
         * turn, a closed chat resumed first. False when it could not be sent.
         */
        default boolean prompt(String id, String text) {
            return false;
        }

        /** Chat {@code id}'s agent put decision {@code question} to the developer: a line in its transcript says so. */
        default void decisionAsked(String id, String question) {}

        /**
         * A lease on {@code folder}'s services, so that its test runs are heard (O4); null when there are none to take,
         * the default: no run is then observed.
         */
        default ProjectServicesRegistry.@Nullable Lease lease(Path folder) {
            return null;
        }

        /** The Git that reads the folders' files (O4). */
        default AdeWorktrees.Git git() {
            return AdeWorktrees.SYSTEM;
        }

        /** The runs of the app's IDE windows, taken as evidence too (C4); null, the default, for none to hear. */
        default com.editora.project.@Nullable ObservedRuns runs() {
            return null;
        }

        /** What runs a criterion's build, analysis, diagnostics or file check (C4); null, the default, where none can. */
        default @Nullable AdeCheckRunner checks() {
            return null;
        }

        /** What runs a test on an objective's base (O5); null, the default, where none can: then none is offered. */
        default @Nullable AdeFailBefore failBefore() {
            return null;
        }

        /** Shows Mission Control over the focused side (O7). */
        default void missionControl() {}

        /**
         * Shows chat {@code id} in the focused side, as its sidebar row does, Mission Control or the start screen put
         * away (O7). False when the window lists no such chat.
         */
        default boolean showRun(String id) {
            return false;
        }

        /** Puts the keyboard on the focused side's card, where {@code focus} says (O7). */
        default void focusCard(Focus focus, String decisionId) {}

        /** Shows side pane {@code pane}, or closes the side pane for null (O7: an objective's view). */
        default void showPane(@Nullable String pane) {}

        /** Shows {@code file}'s change in the Diff pane, its row selected (O8: a review group's file). */
        default void showChange(Path file) {}

        /** As {@link #showChange(Path)}, the hunk at {@code line} (1-based, 0 for none) selected (C7). */
        default void showChange(Path file, int line) {
            showChange(file);
        }

        /** Opens {@code file} at {@code line} (1-based) in the IDE window on {@code folder} (C7: a hunk under review). */
        default void openInEditor(Path folder, Path file, int line) {}

        /**
         * {@code folder}'s files on its own language servers (C7: a hunk under review asks them); null, the default,
         * where Settings have them off. Off the FX thread.
         */
        default AdeHunkInspector.@Nullable Files languageFiles(Path folder) {
            return null;
        }

        /** Shows {@code file} in the Files pane, chat {@code id} shown first (C6: a decision's record). */
        default void showFile(String id, Path file) {}

        /** Shows what turn {@code turn} of chat {@code id} changed, in the Diff pane, the chat shown first (C5). */
        default void showTurn(String id, int turn) {}

        /**
         * Shows in the Diff pane what differs in {@code folder} between trees {@code from} and {@code to} (empty: the
         * files now), named {@code label}, read-only (C10).
         */
        default void showComparison(Path folder, String from, String to, String label) {}

        /** Whether a session works, or waits for an answer, in {@code folder}, above or below it (C10). */
        default boolean worksIn(Path folder) {
            return false;
        }

        /** Starts {@code fork} of chat {@code id}, shown (C10). */
        default void fork(String id, AdeChatLifecycle.Fork fork) {}

        /** The name of the project or folder {@code folder} is listed under: its sidebar heading's, else its own. */
        default String placeName(String folder) {
            Path p = Path.of(folder).getFileName();
            return p == null ? folder : p.toString();
        }

        /** Whether chat {@code id}'s agent runs in this window: only that window tells of its objective (O7). */
        default boolean runsHere(String id) {
            return false;
        }

        /**
         * A desktop notification for chat {@code id}'s objective, as Settings say for a wait on the developer
         * ({@code needsYou}) or a finished turn, unless the developer looks at the chat; {@code clicked} runs on the
         * FX thread once the window came forward (O7).
         */
        default void notify(String id, boolean needsYou, String title, String body, Runnable clicked) {}

        /**
         * Starts role {@code request} as a side session of chat {@code parentId}, titled {@code title}, not shown
         * (O10), in {@code tree} when it has a worktree of its own (C8): its record, or null when it did not start.
         */
        default @Nullable SessionRecord startRole(
                AdeNewSessionDialog.Request request, AdeWorktrees.@Nullable Made tree, String parentId, String title) {
            return null;
        }

        /**
         * Makes a worktree of {@code project} for a role, cut from {@code base} (blank: the branch checked out), its
         * branch named from {@code title}: {@code made} gets it, {@code failed} why there is none (C8). FX thread.
         */
        default void roleWorktree(
                Path project, String title, String base, Consumer<AdeWorktrees.Made> made, Consumer<String> failed) {
            failed.accept("");
        }

        /** Whether a new worktree in {@code project} would pass its cap (C8). */
        default boolean worktreeCapReached(Path project) {
            return false;
        }

        /**
         * Starts the session an objective is handed to (C13), shown, not prompted yet: {@code request} in {@code tree},
         * the worktree its lead works in, else in the folder it names; {@code plans} starts it in its plan mode. Its
         * record, or null when it did not start.
         */
        default @Nullable SessionRecord handOff(
                AdeNewSessionDialog.Request request, AdeWorktrees.@Nullable Made tree, String title, boolean plans) {
            return null;
        }

        /** Makes sessions {@code ids} the side sessions of chat {@code parentId}: their notes go to it (C13). */
        default void adopt(List<String> ids, String parentId) {}

        /** Adds line {@code text} to chat {@code id}'s transcript, or to its log when it is not open here (C13). */
        default void line(String id, String text) {}

        /** What chat {@code id}'s agent said last, read from its log when it is not open here; empty for nothing (C13). */
        default void lastReply(String id, Consumer<String> then) {
            then.accept("");
        }

        /** The names of the agents found on this computer; null while not looked for yet (C13). */
        default @Nullable List<String> agentsFound() {
            return null;
        }

        /** Shows the IDE window on the folder {@code o}'s lead works in, with {@code o}'s strip over its editor (C12). */
        default void showHybrid(Objective o) {}

        /** Says {@code text} in each IDE window that shows {@code o}'s strip (C12). */
        default void sayInHybrid(Objective o, String text) {}

        /** How many files IDE windows hold unsaved under {@code folder} (C8). */
        default int unsavedUnder(Path folder) {
            return 0;
        }

        /** Stops chat {@code id}'s running turn, as Stop does: its queue waits (O10). */
        default void stopTurn(String id) {}

        /** Whether chat {@code id}'s live agent is in its plan mode: a gated objective plans (C2). */
        default boolean inPlanMode(String id) {
            return false;
        }

        /** Whether chat {@code id}'s plan waits for the developer to implement it: still planning (C2). */
        default boolean planWaits(String id) {
            return false;
        }

        /**
         * Commit… for chat {@code id}, shown first, as the header's Commit (C2: an objective accepted to be committed);
         * {@code done} hears on the FX thread whether a commit was made.
         */
        default void commit(String id, Consumer<Boolean> done) {
            done.accept(false);
        }

        /** Open PR for chat {@code id}, shown first, as the header's Open PR (C2). */
        default void openPr(String id) {}

        /** The start screen, filled with draft {@code o}: its Send starts it (C2). */
        default void startDraft(Objective o) {}

        /** How full chat {@code id}'s context is, 0 to 100; -1 when its agent has not said (C3). */
        default int contextPercent(String id) {
            return -1;
        }

        /** Chat {@code id}'s transcript; null while it is not open in this window (C11). */
        default com.editora.session.@Nullable TranscriptModel transcript(String id) {
            return null;
        }

        /** The file or folder selected in the Files pane; null for none, or while another pane shows (C11). */
        default @Nullable Path selectedInFiles() {
            return null;
        }

        /** The models chat {@code id}'s live agent offers; empty while it is not live in this window (O10). */
        default List<com.editora.agent.AcpJson.ModelInfo> models(String id) {
            return List.of();
        }
    }

    /**
     * What the developer typed in the composer, the Make and the Edit dialogs: the outcome, the criteria one per line,
     * the constraints and the autonomy; and, from the composer, the recipe chosen (O9), null for none, and the
     * project's policies and agent file (C9).
     */
    record Draft(
            String outcome,
            List<String> criteria,
            String constraints,
            ObjectivePolicy.Autonomy autonomy,
            com.editora.objective.Recipe.@Nullable Chosen recipe,
            String draftId,
            Budget limits,
            com.editora.objective.ProjectRules rules) {

        Draft {
            criteria = List.copyOf(criteria);
        }

        /** With no policies and no agent file. */
        Draft(
                String outcome,
                List<String> criteria,
                String constraints,
                ObjectivePolicy.Autonomy autonomy,
                com.editora.objective.Recipe.@Nullable Chosen recipe,
                String draftId,
                Budget limits) {
            this(
                    outcome,
                    criteria,
                    constraints,
                    autonomy,
                    recipe,
                    draftId,
                    limits,
                    com.editora.objective.ProjectRules.NONE);
        }

        /** No budget limits. */
        Draft(
                String outcome,
                List<String> criteria,
                String constraints,
                ObjectivePolicy.Autonomy autonomy,
                com.editora.objective.Recipe.@Nullable Chosen recipe,
                String draftId) {
            this(outcome, criteria, constraints, autonomy, recipe, draftId, Budget.NONE);
        }

        /** Not a saved draft's. */
        Draft(
                String outcome,
                List<String> criteria,
                String constraints,
                ObjectivePolicy.Autonomy autonomy,
                com.editora.objective.Recipe.@Nullable Chosen recipe) {
            this(outcome, criteria, constraints, autonomy, recipe, "");
        }

        /** Starting saved draft {@code id} (C2); empty for a new objective. */
        Draft withDraftId(String id) {
            return new Draft(outcome, criteria, constraints, autonomy, recipe, id, limits, rules);
        }

        /** With no recipe: the Make and Edit dialogs'. */
        Draft(String outcome, List<String> criteria, String constraints, ObjectivePolicy.Autonomy autonomy) {
            this(outcome, criteria, constraints, autonomy, null);
        }

        /** An outcome and criteria, no constraints, collaborative. */
        Draft(String outcome, List<String> criteria) {
            this(outcome, criteria, "", ObjectivePolicy.DEFAULT.autonomy());
        }

        /** As the store takes it. */
        ObjectiveSpec spec() {
            return new ObjectiveSpec(
                    outcome, constraints, criteria, new ObjectivePolicy(autonomy), recipe, limits, rules);
        }

        /** Whether its first turn plans, its plan waiting for the developer: all but autonomous. */
        boolean gated() {
            return autonomy != ObjectivePolicy.Autonomy.AUTONOMOUS;
        }
    }

    /** Asks for an objective's outcome and criteria; empty when cancelled. A test replaces it. */
    BiFunction<Draft, Boolean, Optional<Draft>> ask = this::askDialog;

    /** A folder's files on its language servers, for a hunk under review (C7). A test replaces it. */
    Function<Path, AdeHunkInspector.@Nullable Files> languageFiles = this::hostLanguageFiles;

    /** Asks whether to accept with criteria unmet; a test replaces it. */
    Function<Objective, Boolean> confirmUnmet = this::confirmUnmetDialog;

    /** The clock (epoch ms); a test replaces it. */
    LongSupplier clock = System::currentTimeMillis;

    private final ObjectiveStores stores;
    private final Host host;

    private @Nullable ObjectiveStore store;
    private @Nullable Runnable unobserve;

    /** Every objective, as the store last said, newest first. */
    private List<Objective> all = List.of();

    /**
     * Objectives composed with a chat's start, by id, until the store lists them: the chat's first prompt goes before
     * the store has written them, and carries their brief.
     */
    private final Map<String, Objective> composed = new HashMap<>();

    /** The chats whose open objective is plan only, as of the last change: read from any thread. */
    private volatile Set<String> planOnlyRuns = Set.of();

    /** An open objective that holds a run to something (C9), and the agent file the run works by. */
    private record Held(Objective objective, AgentProfile.Use profile) {}

    /** The runs of the objectives whose files the developer has, as of the last change (C12): read from any thread. */
    private volatile Set<String> takenRuns = Set.of();

    /** What its agent is told when it tries to write or run while the developer has its files (C12). */
    static final String TAKEN =
            "the developer has taken over this objective's files to edit them. Change nothing and end"
                    + " your turn: you are asked to go on, and told what changed, once they give them back";

    /** What each run is held to, by run id, as of the last change (C9): read from any thread. */
    private volatile Map<String, Held> held = Map.of();

    /** The stage each open objective was last seen in, by objective id (C9). */
    private final Map<String, Integer> stageSeen = new HashMap<>();

    /** The sign-off last said to be waited for (C9), taken back once it is given. */
    private @Nullable SignOffSaid signOffSaid;

    private record SignOffSaid(String objectiveId, String criterionId, String text) {}

    /** The runs that hear with their next prompt which stage their objective is in now (C9). */
    private final Set<String> stageDue = new HashSet<>();

    /** What each run was held to as its turn began (C9). */
    private final Map<String, Held> turnHeld = new HashMap<>();

    /** Whether the catalog has listed its chats: the runs' statuses are known. */
    private boolean recordsListed;

    /** Whether the first look after the store and the catalog were both read has run (restart reconciliation). */
    private boolean firstLookDone;

    /**
     * The objectives whose brief goes with their lead's next prompt, by objective id, and the runs whose brief goes with
     * their own next prompt (a compaction, a role's first prompt), by run id (O10).
     */
    private final Set<String> briefDue = new HashSet<>();

    /** A role being started: the lead it starts under, claimed by its chat before its first prompt (O10). */
    private record PendingRole(
            String objectiveId, String leadId, Role.Kind kind, boolean apart, AgentProfile.Use profile) {}

    /** The roles' worktrees, and the steps the coordinator gives them (C8). */
    private final AdeObjectiveRoles roles;

    /** What is done with the points of a timeline (C10). */
    private final AdeTimelineActions timeline;

    /** Take Over and Resume (C12). */
    private final AdeTakeOver takeOver;

    private final AdeCoordination coordination;

    /** Hybrid, for the shown session's objective; says so when it has none (C12). */
    void hybridOfShown() {
        withShown(this::showHybrid);
    }

    /** The IDE window on {@code o}'s folder, with its strip (C12). */
    void showHybrid(Objective o) {
        host.showHybrid(o);
    }

    /** Take Over and Resume (C12). */
    AdeTakeOver takeOver() {
        return takeOver;
    }

    AdeTimelineActions timeline() {
        return timeline;
    }

    /** What its roles do (C8). */
    AdeObjectiveRoles roles() {
        return roles;
    }

    /** The role started now, claimed by its chat as it starts ({@link #roleStarting}); null otherwise. */
    private @Nullable PendingRole nextRole;

    /** Roles started, by run, until the store lists them: their first prompt goes before it does (O10). */
    private final Map<String, PendingRole> pendingRoles = new HashMap<>();

    /** The runs of the roles that only read, a reviewer and the coordinator, held in Plan mode; read from any thread (O10). */
    private volatile Set<String> reviewerRuns = Set.of();

    /** The objectives whose spent budget stopped their runs: once, until it is raised (O10). */
    private final Set<String> budgetStopped = new HashSet<>();

    /** Fires when the running turns of an objective with a minute limit would spend it; null while none runs (O10). */
    private javafx.animation.@Nullable PauseTransition budgetTimer;

    /** Asks for a budget's limits, {@code [turns, minutes, cost]}; empty when cancelled. A test replaces it (O10). */
    Function<Budget, Optional<double[]>> askBudget = this::budgetDialog;

    /**
     * A chat that sent a prompt, with its record as it was then: until the catalog writes it anew, that record is the
     * previous turn's, and the run counts as working. Else the last turn's Done, read as the prompt goes, would send
     * the objective back to Ready for review before this turn began.
     */
    private final Map<String, SessionRecord> promptedFrom = new HashMap<>();

    /** Whether the first look after the launch has run (tests). */
    boolean firstLookDone() {
        return firstLookDone;
    }

    /** The objectives whose card shows its details, by id. */
    private final Set<String> expanded = new HashSet<>();

    /** Hears the test runs in the folders the open objectives work in (O4). */
    private final AdeEvidenceRecorder recorder;

    /**
     * Per chat whose objective is open, the tool calls of its turn not finished yet, by call id: a finished one is read
     * for a check at once and let go, so a long turn holds only its calls in flight (O4).
     */
    private final Map<String, Map<String, com.editora.agent.AcpJson.ToolCall>> turnCalls = new HashMap<>();

    /** Per such chat, the last check its turn ran, as reported; absent while none ran. */
    private final Map<String, TurnEvidence.Reported> turnCheck = new HashMap<>();

    /** When each such chat's turn started (epoch ms). */
    private final Map<String, Long> turnStarted = new HashMap<>();

    /** When each chat's running turn began, for its record (C7); the budget's {@link #turnStarted} moves on as it counts. */
    private final Map<String, Long> turnBeganAt = new HashMap<>();

    /**
     * Per chat, its objective's plan as its running turn began ({@link #turnBegan}): the steps it works on are read
     * against it (O8).
     */
    private final Map<String, Plan> turnPlan = new HashMap<>();

    private boolean disposed;

    /**
     * Per chat, the objective whose base its next turn's start checkpoint is (O5): set as the objective's first brief
     * goes, taken as that turn begins.
     */
    private final Map<String, String> baseDue = new HashMap<>();

    /** What runs a test on the base: the window's, asked for once; tests set their own (O5). */
    @Nullable
    AdeFailBefore failBeforeRunner;

    private boolean failBeforeAsked;

    /** The criteria a test runs on the base for now, as {@code <objective id>/<criterion id>} (O5). */
    private final Set<String> failBeforeRunning = new HashSet<>();

    private AdeObjectives(ObjectiveStores stores, Host host) {
        this.stores = stores;
        this.host = host;
        this.roles = new AdeObjectiveRoles(this, host);
        this.timeline = new AdeTimelineActions(this, host);
        this.takeOver = new AdeTakeOver(this, host);
        this.coordination = new AdeCoordination(this, host);
        this.recorder = new AdeEvidenceRecorder(
                new AdeEvidenceRecorder.Host() {
                    @Override
                    public ProjectServicesRegistry.@Nullable Lease lease(Path folder) {
                        return host.lease(folder);
                    }

                    @Override
                    public void observed(Evidence evidence, String output) {
                        AdeObjectives.this.observed(evidence, output, null);
                    }

                    @Override
                    public com.editora.project.@Nullable ObservedRuns runs() {
                        return host.runs();
                    }

                    @Override
                    public void testsChanged() {
                        reconcile(); // C2: a run that starts or ends moves a done objective in or out of verifying
                    }

                    @Override
                    public void filesRead(String folder, WorkspaceRevision revision) {
                        AdeObjectives.this.filesRead(folder, revision);
                    }
                },
                host.git());
    }

    /** The window's objectives when they are switched on, else null: the window then has none. */
    static @Nullable AdeObjectives ifEnabled(SharedConfig shared, Host host) {
        if (!ObjectiveStores.enabled()) {
            return null;
        }
        com.editora.agent.AgentLimits.holdReads(); // C11: a file left out is not read
        return new AdeObjectives(ObjectiveStores.of(shared), host);
    }

    /** For tests: objectives on {@code stores}, switched on or not. */
    static AdeObjectives of(ObjectiveStores stores, Host host) {
        return new AdeObjectives(stores, host);
    }

    /** Opens the store off the FX thread, then follows it. */
    void open() {
        stores.open()
                .whenComplete((opened, failure) -> Platform.runLater(() -> {
                    if (disposed) {
                        return;
                    }
                    if (failure != null) {
                        LOG.log(Level.WARNING, "The objective store could not be opened", failure);
                        return;
                    }
                    adopt(opened);
                }));
    }

    private void adopt(ObjectiveStore opened) {
        store = opened;
        unobserve = opened.observe(list -> Platform.runLater(() -> heard(list)));
        // C1: the cards open at the quit open again, Mission Control as it was left; read off the FX thread.
        stores.run(s -> {
            com.editora.objective.ObjectiveViewState.View kept = stores.view().get();
            Platform.runLater(() -> {
                if (disposed) {
                    return;
                }
                boolean more = expanded.addAll(kept.open());
                view = kept.withOpen(Set.copyOf(expanded)); // a card opened before this was read stays open
                if (more) {
                    host.changed();
                }
            });
        });
        // A brief not sent yet (made or revised, then the app quit) is due: read from the logs, off the FX thread.
        stores.run(s -> {
            List<String> due = new ArrayList<>();
            for (Objective o : s.list()) {
                if (!o.state().terminal() && briefPending(s, o)) {
                    due.add(o.id());
                }
            }
            Platform.runLater(() -> briefDue.addAll(due));
        });
        heard(opened.list());
    }

    /** Whether {@code o}'s log has a creation or revision after its last brief. Off the FX thread. */
    private static boolean briefPending(ObjectiveStore s, Objective o) {
        try {
            long lastChange = 0;
            long lastBrief = 0;
            for (ObjectiveEvent e : s.events(o.id())) {
                switch (e.kind()) {
                    case CREATED, REVISED -> lastChange = e.seq();
                    case BRIEF_SENT -> lastBrief = e.seq();
                    default -> {}
                }
            }
            return lastChange > lastBrief;
        } catch (java.io.IOException e) {
            return false;
        }
    }

    /** The notifications told, by {@link ObjectiveAttention.Notice#key}: each once (O7). */
    private final Set<String> told = new HashSet<>();

    /**
     * Posts {@code notice} when its run's agent runs in this window (one window tells it, not each that lists it): a
     * click opens the objective at the decision, or at Accept (O7).
     */
    private void tell(ObjectiveAttention.Notice notice) {
        Objective o = find(notice.objectiveId());
        if (o == null || !host.runsHere(notice.runId())) {
            return;
        }
        String title = tr("ade.objective.notify.title", o.outcome());
        if (notice.kind() == ObjectiveAttention.NoticeKind.DECISION) {
            String question =
                    o.decision(notice.decisionId()).map(Decision::question).orElse("");
            host.notify(
                    notice.runId(),
                    true,
                    title,
                    tr("ade.objective.notify.decision", question),
                    () -> open(notice.objectiveId(), Focus.DECISION, notice.decisionId()));
        } else {
            host.notify(
                    notice.runId(),
                    false,
                    title,
                    tr("ade.objective.notify.review"),
                    () -> open(notice.objectiveId(), Focus.REVIEW, ""));
        }
    }

    /** Objective {@code id} as the store last said, or null. */
    @Nullable
    Objective find(String id) {
        for (Objective o : all) {
            if (o.id().equals(id)) {
                return o;
            }
        }
        return null;
    }

    /** Every objective, as the store last said (O7: Mission Control lists them). */
    List<Objective> every() {
        return all;
    }

    /**
     * Opens objective {@code id} (O7: Mission Control, the jump palette, a notification): the session of the run that
     * asked {@code decisionId}, else its lead's, with its card open and the keyboard where {@code focus} says.
     */
    void open(String id, Focus focus, String decisionId) {
        Objective o = find(id);
        if (o == null) {
            return;
        }
        if (o.state() == ObjectiveState.DRAFT) {
            host.startDraft(o); // C2: a draft has no run to show until it is started
            return;
        }
        String run = focus == Focus.DECISION
                ? o.decision(decisionId).map(d -> asker(o, d)).orElse(ObjectiveAttention.leadRun(o))
                : ObjectiveAttention.leadRun(o);
        if (run.isEmpty() || !host.showRun(run)) {
            host.echo().say(tr("ade.mission.noRun", o.outcome()));
            return;
        }
        setExpanded(o.id(), true);
        if (focus == Focus.REVIEW) {
            host.showPane(AdeObjectiveWorkspace.View.CHANGES.pane); // C1: its review is the Diff pane's objective part
        }
        host.focusCard(focus, decisionId);
    }

    /** Shows view {@code v} of objective {@code o}'s workspace: its pane, or the card alone for Overview (O7). */
    void showView(Objective o, AdeObjectiveWorkspace.View v) {
        if (v == AdeObjectiveWorkspace.View.OVERVIEW) {
            setExpanded(o.id(), true);
        }
        host.showPane(v.pane);
    }

    /**
     * The open objectives as the jump palette lists them (Ctrl+K, O7): what needs the developer first, each naming its
     * state and project; choosing one opens it.
     */
    List<PaletteJump.Row> jumpRows() {
        List<PaletteJump.Row> out = new ArrayList<>();
        for (Objective o : ObjectiveAttention.sorted(all)) {
            if (o.state().terminal()) {
                continue;
            }
            String detail = tr("ade.mission.jump", AdeObjectiveCard.stateText(o), host.placeName(o.projectFolder()));
            out.add(PaletteJump.Row.of(
                    PaletteJump.Kind.SESSION,
                    "jump.objective." + o.id(),
                    o.outcome(),
                    detail,
                    false,
                    () -> open(o.id(), Focus.OVERVIEW, "")));
        }
        return out;
    }

    /** The store's objectives changed. FX thread. */
    private void heard(List<Objective> list) {
        if (disposed) {
            return;
        }
        List<ObjectiveAttention.Notice> notices = ObjectiveAttention.notices(all, list, told);
        all = list;
        for (Objective o : list) {
            // A draft being started stays composed until the store has its start (C2).
            composed.computeIfPresent(
                    o.id(),
                    (k, c) -> o.state() == ObjectiveState.DRAFT && c.state() != ObjectiveState.DRAFT
                                    || !o.runIds().containsAll(c.runIds()) // C13: handed on, not listed yet
                            ? c
                            : null);
        }
        notices.forEach(this::tell);
        for (Objective o : list) {
            pendingRoles.keySet().removeIf(id -> o.runIds().contains(id)); // listed: the store has it now (O10)
        }
        planOnlyChanged();
        budgetChanged();
        rescheduleDecisions();
        reconcile();
        followFolders();
        host.changed();
    }

    /** Recounts the chats held in plan mode, and puts back in it the live ones that just became so. FX thread. */
    private void planOnlyChanged() {
        Set<String> runs = new HashSet<>();
        for (Objective o : openObjectives()) {
            if (o.policy().autonomy() == ObjectivePolicy.Autonomy.PLAN_ONLY) {
                runs.addAll(o.runIds());
            }
        }
        Set<String> reviewers = new HashSet<>();
        for (Objective o : openObjectives()) {
            o.roles().stream().filter(r -> r.kind().reads()).forEach(r -> reviewers.add(r.runId()));
        }
        pendingRoles.forEach((id, p) -> {
            if (p.kind().reads()) {
                reviewers.add(id);
            }
        });
        Set<String> wasReviewer = reviewerRuns;
        reviewerRuns = Set.copyOf(reviewers);
        for (String id : reviewers) {
            if (!wasReviewer.contains(id) && !runs.contains(id)) {
                host.holdPlan(id); // O10: a reviewer reads; so does the coordinator (C8)
            }
        }
        Set<String> before = planOnlyRuns;
        planOnlyRuns = Set.copyOf(runs);
        for (String id : runs) {
            if (!before.contains(id)) {
                host.holdPlan(id);
            }
        }
        limitsChanged();
    }

    /**
     * Recounts what the runs are held to (C9), and has the runs of an objective that went to another stage hear of it
     * with their next prompt. FX thread.
     */
    private void limitsChanged() {
        Map<String, Held> now = new HashMap<>();
        for (Objective o : openObjectives()) {
            for (String run : o.runIds()) {
                if (o.recipe().holds() || profileOf(o, run).tools().set()) {
                    now.put(run, new Held(o, profileOf(o, run)));
                }
            }
            if (o.recipe().ordered()) {
                Integer was = stageSeen.put(o.id(), o.recipe().at());
                if (was != null && was != o.recipe().at()) {
                    stageDue.addAll(o.runIds());
                }
            }
        }
        pendingRoles.forEach((id, p) -> {
            Objective o = find(p.objectiveId());
            if (o != null && (o.recipe().holds() || p.profile().tools().set())) {
                now.put(id, new Held(o, p.profile()));
            }
        });
        held = Map.copyOf(now);
        Map<String, com.editora.objective.ObjectiveContext> left = new HashMap<>();
        for (Objective o : openObjectives()) { // C11
            if (!o.context().leftOut().isEmpty()) {
                o.runIds().forEach(run -> left.put(run, o.context()));
            }
        }
        pendingRoles.forEach((id, p) -> {
            Objective o = find(p.objectiveId());
            if (o != null && !o.context().leftOut().isEmpty()) {
                left.put(id, o.context());
            }
        });
        leftOut = Map.copyOf(left);
        Set<String> taken = new HashSet<>();
        openObjectives().stream().filter(o -> o.handover().on()).forEach(o -> taken.addAll(o.runIds()));
        takenRuns = Set.copyOf(taken); // C12
        signOffSettled();
    }

    /** The agent file run {@code runId} of {@code o} works by, stored or being started. */
    private AgentProfile.Use profileOf(Objective o, String runId) {
        PendingRole pending = o.role(runId).isPresent() ? null : pendingRoles.get(runId);
        return pending != null && pending.objectiveId().equals(o.id())
                ? pending.profile()
                : ObjectiveLimits.profile(o, runId);
    }

    @Override
    public @Nullable String limited(
            String id, com.editora.agent.AgentLimits.Tool tool, @Nullable Path folder, @Nullable Path file) {
        if (tool != com.editora.agent.AgentLimits.Tool.WEB && takenRuns.contains(id)) {
            return TAKEN;
        }
        Held h = held.get(id);
        if (h == null) {
            return null;
        }
        String why = ObjectiveLimits.refusal(h.objective(), h.profile(), tool, folder, file);
        return why != null || folder == null || file == null
                ? why // and by where a link leads, so a protected file is one under any name
                : ObjectiveLimits.refusal(
                        h.objective(),
                        h.profile(),
                        tool,
                        AgentPermissionGrants.real(folder),
                        AgentPermissionGrants.real(folder.resolve(file)));
    }

    /** The files left out per run (C11). Read on any thread. */
    private volatile Map<String, com.editora.objective.ObjectiveContext> leftOut = Map.of();

    @Override
    public @Nullable String leftOut(String id, @Nullable Path folder, @Nullable Path file) {
        com.editora.objective.ObjectiveContext context = leftOut.get(id);
        if (context == null) {
            return null;
        }
        String why = ObjectiveLimits.readRefusal(context, folder, file);
        return why != null || folder == null || file == null
                ? why // and by where a link leads
                : ObjectiveLimits.readRefusal(
                        context, AgentPermissionGrants.real(folder), AgentPermissionGrants.real(folder.resolve(file)));
    }

    /** The developer marks {@code path}, under the project's folder, for {@code o}'s runs (C11). */
    void markContext(Objective o, String path, com.editora.objective.ObjectiveContext.Mark mark) {
        long now = clock.getAsLong();
        call(s -> s.apply(o.id(), new ObjectiveCommand.MarkContext(path, mark), now), result -> {
            said(result);
            if (result instanceof ObjectiveTransitions.Changed) {
                host.echo()
                        .say(tr(
                                switch (mark) {
                                    case PINNED -> "ade.objective.event.pinned";
                                    case LEFT_OUT -> "ade.objective.event.leftOut";
                                    case NONE -> "ade.objective.event.unmarked";
                                },
                                path));
            }
        });
    }

    /** Marks the Files pane's selected file {@code mark}, or takes that mark away when it has it (C11). */
    private void markSelected(com.editora.objective.ObjectiveContext.Mark mark) {
        withShown(o -> {
            Path file = host.selectedInFiles();
            String run = host.shownId();
            SessionRecord r = run == null ? null : record(run);
            Path folder = r == null ? null : AdeChat.folderOf(r);
            if (file == null || folder == null) {
                host.echo().say(tr("ade.objective.context.noFile"));
                return;
            }
            Path root = folder.toAbsolutePath().normalize();
            Path at = file.toAbsolutePath().normalize();
            if (!at.startsWith(root) || at.equals(root)) {
                say(tr("ade.objective.refused.contextPath"));
                return;
            }
            // the tree's rows are there: a folder is told from a file without asking the disk for more than that
            String path = root.relativize(at).toString().replace('\\', '/')
                    + (java.nio.file.Files.isDirectory(at) ? "/" : "");
            com.editora.objective.ObjectiveContext context = o.context();
            boolean has = mark == com.editora.objective.ObjectiveContext.Mark.PINNED
                    ? context.pinned().contains(path)
                    : context.leftOut().contains(path);
            markContext(o, path, has ? com.editora.objective.ObjectiveContext.Mark.NONE : mark);
        });
    }

    /** {@code o}'s run whose session is shown, else its lead's (C11). */
    String runShown(Objective o) {
        String id = host.shownId();
        return id != null && o.runIds().contains(id) ? id : ObjectiveAttention.leadRun(o);
    }

    com.editora.session.@Nullable TranscriptModel transcript(String run) {
        return run.isEmpty() ? null : host.transcript(run);
    }

    @Nullable
    SessionRecord record(String run) {
        return run.isEmpty() ? null : host.record(run).orElse(null);
    }

    int contextPercent(String run) {
        return host.contextPercent(run);
    }

    UnaryOperator<String> redaction() {
        return host.redact();
    }

    void say(String text) {
        host.echo().say(text);
    }

    /** The brief run {@code run} of {@code o} is told, as it would be now. */
    String briefText(Objective o, String run) {
        return ObjectiveBrief.of(o, roleOf(o, run), apart(o, run), host.redact())
                + ObjectiveBrief.profile(profileOf(o, run), host.redact());
    }

    /** The developer puts {@code o} in its recipe's stage at {@code place}, from 0 (C9). */
    void setStage(Objective o, int place) {
        send(o, new ObjectiveCommand.SetStage(place));
    }

    /**
     * The developer approved chat {@code chatId}'s plan while its stage waits for their sign-off (C9): said, since the
     * agent stays held to that stage until they mark it. Not marked for them: what they sign off is the recipe's to word.
     */
    private void signOffWaits(String chatId) {
        Objective o = openFor(chatId);
        if (o == null || roleOf(o, chatId) != null) {
            return;
        }
        o.recipe()
                .current()
                .flatMap(stage -> o.criterion(stage.signOff()))
                .filter(c -> !c.met())
                .ifPresent(c -> {
                    String text =
                            tr("ade.objective.limits.signOffWaits", o.recipe().at() + 1, c.text());
                    signOffSaid = new SignOffSaid(o.id(), c.id(), text);
                    host.echo().sayWithAction(text, tr("ade.objective.limits.showCriteria"), () -> {
                        open(o.id(), Focus.OVERVIEW, "");
                        host.showPane(AdeObjectiveWorkspace.View.TESTS.pane); // where the criteria are marked (C1)
                    });
                });
    }

    /** Takes back the notice of a sign-off waited for, once it is given or its objective ended. FX thread. */
    private void signOffSettled() {
        SignOffSaid said = signOffSaid;
        if (said == null) {
            return;
        }
        Objective o = find(said.objectiveId());
        if (o != null
                && !o.state().terminal()
                && o.criterion(said.criterionId()).filter(c -> !c.met()).isPresent()) {
            return;
        }
        signOffSaid = null;
        host.echo().unsay(said.text());
    }

    /** The stage {@code o} is in asks for files (C9): each not there yet is looked for, as a turn ended. FX thread. */
    private void checkArtifacts(String chatId) {
        Objective o = openFor(chatId);
        if (o == null || apart(o, chatId)) {
            return;
        }
        o.recipe()
                .current()
                .ifPresent(stage -> stage.artifacts().stream()
                        .filter(id -> o.criterion(id)
                                .filter(c -> c.runnable() && !c.met())
                                .isPresent())
                        .filter(id -> checkUnavailable(o, id) == null)
                        .forEach(id -> runCheck(o, id)));
    }

    /**
     * Chat {@code chatId}'s turn {@code turn} changed {@code files}: those it was held not to, as it began and still, are
     * logged and said (C9): its agent did not ask Editora first. A run that only reads shares the lead's folder, so what
     * changed there meanwhile is not its own.
     */
    private void noteBreach(String chatId, int turn, @Nullable Held began, Objective now, List<String> files) {
        Role.Kind role = roleOf(now, chatId);
        if (began == null || role != null && role.reads()) {
            return;
        }
        List<String> still = ObjectiveLimits.breached(now, profileOf(now, chatId), files);
        List<String> over = ObjectiveLimits.breached(began.objective(), began.profile(), files).stream()
                .filter(still::contains)
                .toList();
        if (!over.isEmpty()) {
            send(now, new ObjectiveCommand.NoteBreach(chatId, turn, over));
            host.echo().error(tr("ade.objective.limits.breach", over.size(), AdeWaysBack.named(over)));
        }
    }

    /** The objectives that have not ended: the store's, then those composed that it does not list yet. */
    List<Objective> openObjectives() {
        List<Objective> out = new ArrayList<>();
        for (Objective o : all) {
            if (!o.state().terminal() && !composed.containsKey(o.id())) {
                out.add(o);
            }
        }
        out.addAll(composed.values());
        return out;
    }

    @Override
    public boolean planOnly(String id) {
        return planOnlyRuns.contains(id) || reviewerRuns.contains(id);
    }

    /**
     * Chat {@code chatId} starts for {@code draft} (the composer, O2): the objective is made now, under an id named
     * here, so that the chat's first prompt, sent right after, carries its brief while the store writes it.
     */
    @Override
    public void started(String chatId, String projectFolder, Draft draft) {
        if (draft.outcome().isBlank() || openFor(chatId) != null) {
            return;
        }
        Objective saved = draft.draftId().isEmpty() ? null : find(draft.draftId());
        if (saved != null && saved.state() == ObjectiveState.DRAFT) {
            startDraft(chatId, saved, draft);
            return;
        }
        long now = clock.getAsLong();
        String id = Objective.newId(now);
        ObjectiveSpec spec = draft.spec();
        Objective made = ObjectiveTransitions.create(id, projectFolder, spec, chatId, now)
                .objective();
        composed.put(id, made);
        briefDue.add(id);
        openCard(id);
        planOnlyChanged();
        call(s -> s.create(id, projectFolder, spec, chatId, now), stored -> host.changed(), () -> {
            composed.remove(id); // never written: the chat goes on without it
            briefDue.remove(id);
            planOnlyChanged();
            host.changed();
        });
        host.changed();
    }

    /**
     * Chat {@code chatId} was started as a fork of {@code source} at {@code point} (C10): it leads an objective of its
     * own from now, held as composed until the store lists it, so that its first prompt carries the brief. Whether it
     * plans before it edits.
     */
    boolean forked(Objective source, com.editora.objective.Timeline.Point point, SessionRecord chat) {
        long now = clock.getAsLong();
        String id = Objective.newId(now);
        Objective made =
                ObjectiveTransitions.fork(source, id, chat.id(), point, now).objective();
        composed.put(id, made);
        briefDue.add(id);
        openCard(id);
        planOnlyChanged(); // and what it is held to
        Path folder = AdeChat.folderOf(chat);
        call(
                s -> s.fork(id, source.id(), chat.id(), point, now),
                stored -> {
                    if (folder != null && made.base().known()) {
                        recorder.keepBase(folder, id, made.base().tree(), kept -> {}); // the other's may go with it
                    }
                    host.changed();
                },
                () -> {
                    composed.remove(id); // never written: the chat goes on without it
                    briefDue.remove(id);
                    planOnlyChanged();
                    host.changed();
                });
        host.changed();
        return made.policy().autonomy() != ObjectivePolicy.Autonomy.AUTONOMOUS;
    }

    /**
     * Chat {@code chatId} starts saved draft {@code saved} as {@code draft} now has it (C2): revised when the start
     * screen changed it, then started with that chat its lead. Held as composed meanwhile, so the chat's first prompt
     * carries its brief.
     */
    private void startDraft(String chatId, Objective saved, Draft draft) {
        long now = clock.getAsLong();
        String id = saved.id();
        ObjectiveSpec spec = draft.spec();
        ObjectiveCommand revise = new ObjectiveCommand.Revise(spec);
        Budget limits = draft.limits();
        ObjectiveCommand budget =
                new ObjectiveCommand.SetBudget(limits.maxTurns(), limits.maxMinutes(), limits.maxCost());
        ObjectiveCommand start = new ObjectiveCommand.Start(chatId);
        Objective local = saved;
        if (ObjectiveTransitions.apply(local, revise, now) instanceof ObjectiveTransitions.Changed c) {
            local = c.objective();
        }
        if (ObjectiveTransitions.apply(local, budget, now) instanceof ObjectiveTransitions.Changed c) {
            local = c.objective(); // C3: the Budget chip as the start screen left it
        }
        if (!(ObjectiveTransitions.apply(local, start, now) instanceof ObjectiveTransitions.Changed began)) {
            return;
        }
        composed.put(id, began.objective());
        briefDue.add(id);
        openCard(id);
        planOnlyChanged();
        call(
                s -> {
                    s.apply(id, revise, now);
                    s.apply(id, budget, now);
                    return s.apply(id, start, now);
                },
                result -> {
                    if (!(result instanceof ObjectiveTransitions.Changed)) {
                        composed.remove(id);
                        briefDue.remove(id);
                        said(result);
                    }
                    host.changed();
                },
                () -> {
                    composed.remove(id); // never written: the chat goes on without it
                    briefDue.remove(id);
                    planOnlyChanged();
                    host.changed();
                });
        host.changed();
    }

    /**
     * Saves {@code draft} as a draft of project {@code projectFolder} (C2, the composer's Save as Draft): it has no run
     * until it is started from Mission Control.
     */
    void saveDraft(String projectFolder, Draft draft) {
        if (draft.outcome().isBlank()) {
            return;
        }
        if (store == null) {
            host.echo().say(tr("ade.objective.notReady"));
            return;
        }
        long now = clock.getAsLong();
        ObjectiveSpec spec = draft.spec();
        call(s -> s.createDraft(null, projectFolder, spec, now), made -> {
            host.echo().say(tr("ade.objective.draft.saved"));
            host.changed();
        });
    }

    /** The catalog listed its chats anew. FX thread. */
    void listed() {
        recordsListed = true;
        reconcile();
        followFolders();
        host.changed();
    }

    /** The folders the open objectives' runs work in, by the key evidence carries (O4). */
    private Map<String, Path> openFolders() {
        Map<String, Path> out = new HashMap<>();
        for (Objective o : all) {
            if (o.state().terminal()) {
                continue;
            }
            for (String id : o.runIds()) {
                Path folder = host.record(id).map(AdeChat::folderOf).orElse(null);
                if (folder != null) {
                    out.putIfAbsent(AdeEvidenceRecorder.key(folder), folder);
                }
            }
        }
        return out;
    }

    /** Has the recorder follow the open objectives' folders, and no others. */
    private void followFolders() {
        if (!disposed && store != null) {
            recorder.follow(Set.copyOf(openFolders().values()));
        }
    }

    /** Whether objective {@code o} has a run working in the folder keyed {@code folder}. */
    private boolean worksIn(Objective o, String folder) {
        for (String id : o.runIds()) {
            Path f = host.record(id).map(AdeChat::folderOf).orElse(null);
            if (f != null && AdeEvidenceRecorder.key(f).equals(folder)) {
                return true;
            }
        }
        return false;
    }

    /**
     * A run was observed in {@code evidence}'s folder: evidence for each open objective working there, or for the one
     * of id {@code only} alone, with the end of what it printed, its colours and secrets taken out. FX thread.
     */
    private void observed(Evidence evidence, String printed, @Nullable String only) {
        long now = clock.getAsLong();
        UnaryOperator<String> redact = host.redact();
        for (Objective o : all) {
            if (!o.state().terminal() && (only == null || only.equals(o.id())) && worksIn(o, evidence.folder())) {
                stores.run(s ->
                        s.apply(o.id(), new ObjectiveCommand.RecordEvidence(evidence, shown(printed, redact)), now));
            }
        }
    }

    /** A run's printed text as it is kept (C4): without terminal colours, {@code redact}ed. Off the FX thread. */
    static String shown(String printed, UnaryOperator<String> redact) {
        return redact.apply(ANSI.matcher(printed).replaceAll(""));
    }

    /** A terminal's colour, title and cursor sequences, and the bare controls that would draw as boxes. */
    private static final java.util.regex.Pattern ANSI = java.util.regex.Pattern.compile(
            "\u001b\\[[0-9;?]*[ -/]*[@-~]|\u001b\\][^\u0007\u001b]*(\u0007|\u001b\\\\)|[\\x00-\\x08\\x0b-\\x1f]");

    /** What a check an agent reported checks, from its name: a build, an analysis, diagnostics, else tests (C4). */
    static Evidence.Kind reportedKind(String label) {
        if (label.equals("get_diagnostics")) {
            return Evidence.Kind.DIAGNOSTICS;
        }
        if (label.startsWith("browser_")) {
            return Evidence.Kind.OTHER;
        }
        if (label.matches("(?i).*\\btests?\\b.*")) {
            return Evidence.Kind.TEST;
        }
        com.editora.build.BuildTaskKind kind = com.editora.build.BuildTaskKind.ofCommand(label);
        return kind == null
                ? Evidence.Kind.TEST
                : kind == com.editora.build.BuildTaskKind.BUILD ? Evidence.Kind.BUILD : Evidence.Kind.ANALYSIS;
    }

    // --- Run Check (C4) ---------------------------------------------------------------------------------------

    /** What runs the checks: the window's, asked for once; tests set their own. */
    @Nullable
    AdeCheckRunner checkRunner;

    private boolean checksAsked;

    /** The checks that run now, as {@code <objective id>/<criterion id>}. */
    private final Map<String, AdeCheckRunner.Going> checksGoing = new HashMap<>();

    private @Nullable AdeCheckRunner checks() {
        if (checkRunner == null && !checksAsked) {
            checksAsked = true;
            checkRunner = host.checks();
        }
        return checkRunner;
    }

    /** Whether the check of criterion {@code criterionId} of {@code o} runs now. */
    boolean checkRunning(Objective o, String criterionId) {
        return checksGoing.containsKey(o.id() + "/" + criterionId);
    }

    /** Why Run Check cannot run on {@code criterionId} now, as a message key; null when it can. */
    @Nullable
    String checkUnavailable(Objective o, String criterionId) {
        Criterion c = o.criterion(criterionId).orElse(null);
        if (c == null || !c.runnable() || checks() == null) {
            return "ade.objective.check.unavailable.kind";
        }
        if (o.state().terminal()) {
            return "ade.objective.failBefore.unavailable.ended";
        }
        if (c.kind() == Criterion.Kind.DIAGNOSTICS && !o.base().known()) {
            return "ade.objective.failBefore.unavailable.noBase";
        }
        Path folder = openFolderOf(o);
        if (folder != null
                && (c.kind() == Criterion.Kind.BUILD || c.kind() == Criterion.Kind.ANALYSIS)
                && recorder.testing(AdeEvidenceRecorder.key(folder))) {
            return "ade.objective.check.unavailable.busy"; // two builds would write the same files
        }
        return null;
    }

    /**
     * Runs the check of criterion {@code criterionId} of {@code o} in the folder its newest lead run works in, off the
     * FX thread. A build or an analysis is evidence for each objective working there, as any observed run is; new
     * problems and a file's age are measured from this objective's own start, so those are evidence for it alone.
     */
    void runCheck(Objective o, String criterionId) {
        AdeCheckRunner runner = checks();
        Criterion c = o.criterion(criterionId).orElse(null);
        if (runner == null || c == null || checkRunning(o, criterionId)) {
            return;
        }
        String unavailable = checkUnavailable(o, criterionId);
        if (unavailable != null) {
            host.echo().error(tr(unavailable));
            return;
        }
        Path folder = openFolderOf(o);
        if (folder == null) {
            host.echo().error(tr("ade.objective.check.refused.noFolder"));
            return;
        }
        String key = o.id() + "/" + criterionId;
        AdeCheckRunner.Going going = new AdeCheckRunner.Going();
        checksGoing.put(key, going);
        String running = tr("ade.objective.check.running", c.id());
        host.echo().say(running);
        String folderKey = AdeEvidenceRecorder.key(folder);
        recorder.going(folderKey, going, true); // the objective is verified meanwhile
        host.changed();
        AdeCheckRunner.Request request = new AdeCheckRunner.Request(folder, c, o.base(), o.createdAt());
        Thread.ofVirtual().name("ade-check").start(() -> {
            AdeCheckRunner.Outcome outcome;
            try {
                outcome = runner.run(request, recorder::filesOf, going);
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "A criterion's check failed to run", e);
                outcome = AdeCheckRunner.Outcome.refused("failed");
            }
            AdeCheckRunner.Outcome done = outcome;
            Platform.runLater(() -> {
                checksGoing.remove(key);
                if (disposed) {
                    return;
                }
                host.echo().unsay(running);
                Evidence evidence = done.evidence();
                if (evidence != null) {
                    boolean shared = c.kind() == Criterion.Kind.BUILD || c.kind() == Criterion.Kind.ANALYSIS;
                    observed(
                            evidence,
                            done.output(),
                            shared ? null : o.id()); // before the folder is quiet: never ready on the old evidence
                }
                recorder.going(folderKey, going, false);
                host.changed();
                if (evidence == null) {
                    String why = tr("ade.objective.check.refused." + done.refused());
                    if ("stopped".equals(done.refused())) {
                        host.echo().say(why);
                    } else {
                        host.echo().error(why);
                    }
                }
            });
        });
    }

    /** Stops the check of criterion {@code criterionId} of {@code o}, which then gives no evidence. */
    void stopCheck(Objective o, String criterionId) {
        AdeCheckRunner.Going going = checksGoing.get(o.id() + "/" + criterionId);
        if (going != null) {
            Thread.ofVirtual().name("ade-check-stop").start(going::stop); // it may wait for the process
        }
    }

    /** The end of what {@code e} of {@code o} printed, read off the FX thread; {@code then} hears it on it (C4). */
    void output(Objective o, Evidence e, Consumer<String> then) {
        call(
                s -> {
                    try {
                        return s.output(o.id(), e.id());
                    } catch (java.io.IOException unreadable) {
                        return "";
                    }
                },
                then);
    }

    /** {@code folder}'s files were read afresh: evidence there at other files goes stale. FX thread. */
    private void filesRead(String folder, WorkspaceRevision revision) {
        long now = clock.getAsLong();
        for (Objective o : all) {
            if (!o.state().terminal() && worksIn(o, folder)) {
                stores.run(s -> s.apply(o.id(), new ObjectiveCommand.FilesRead(folder, revision), now));
            }
        }
    }

    /**
     * Reads afresh the files of each folder where {@code o} has live evidence, so that what changed since makes it
     * stale; then {@code then} runs on the FX thread, after the store took what was read.
     */
    void readFiles(Objective o, Runnable then) {
        List<String> folders = o.evidence().stream()
                .filter(e -> e.source() == Evidence.Source.OBSERVED
                        && !e.stale()
                        && e.revision().known())
                .map(Evidence::folder)
                .distinct()
                .toList();
        if (folders.isEmpty()) {
            then.run();
            return;
        }
        recorder.readFiles(folders, () -> call(s -> s.list(), list -> then.run()));
    }

    /** How many tool calls of chat {@code chatId}'s turn are held, unfinished (tests). */
    int callsHeld(String chatId) {
        Map<String, com.editora.agent.AcpJson.ToolCall> calls = turnCalls.get(chatId);
        return calls == null ? 0 : calls.size();
    }

    /** The folders followed, by key (tests). */
    Set<String> followedFolders() {
        return recorder.followedKeys();
    }

    /**
     * Asks the store, for each objective that has not ended, what its runs now ask of it ({@link
     * ObjectiveReconciler}). The command goes to the store as is: the store applies it to its own copy, which may be
     * newer than this window's, and one that changes nothing writes nothing. The first look, once both the store and
     * the catalog are read, is the one after the launch: what the quit cut off is paused with its reason.
     */
    private void reconcile() {
        if (store == null || !recordsListed) {
            return;
        }
        boolean first = !firstLookDone;
        firstLookDone = true;
        long now = clock.getAsLong();
        for (Objective o : all) {
            if (o.state().terminal()) {
                continue;
            }
            List<RunStatus> runs = new ArrayList<>();
            for (String id : o.runIds()) {
                host.record(id)
                        .map(r -> runStatus(id, r))
                        // C13: how an earlier lead's last turn ended says nothing of the objective any more
                        .filter(s -> s == RunStatus.WORKING || s == RunStatus.NEEDS_YOU || !o.ledBefore(id))
                        .ifPresent(runs::add);
            }
            String lead = ObjectiveAttention.leadRun(o);
            boolean planning = !lead.isEmpty() && host.inPlanMode(lead); // C2
            boolean planWaits = !lead.isEmpty() && host.planWaits(lead);
            ObjectiveReconciler.commandFor(o, runs, first, planning, planWaits, testsRunning(o))
                    .ifPresent(command -> stores.run(s -> s.apply(o.id(), command, now)));
            if (o.state() == ObjectiveState.INTEGRATING
                    && Objective.Reasons.PR.equals(o.stateReason())
                    && host.record(lead).map(r -> r.prNumber() > 0).orElse(false)) {
                // C2: the pull request it was accepted to open exists
                stores.run(s -> s.apply(o.id(), new ObjectiveCommand.Integrated(), now));
            }
        }
        takeOver.settle(all); // C12
    }

    /** Whether a test run is going in a folder one of {@code o}'s runs works in (C2: it is verified first). */
    private boolean testsRunning(Objective o) {
        for (String id : o.runIds()) {
            Path folder = host.record(id).map(AdeChat::folderOf).orElse(null);
            if (folder != null && recorder.testing(AdeEvidenceRecorder.key(folder))) {
                return true;
            }
        }
        return false;
    }

    /** A chat's agent changed its mode (C2): a plan approved takes a gated objective out of planning. FX thread. */
    void modeChanged() {
        reconcile();
    }

    /** Run {@code id}'s status as {@code record} says, but working while the record is the one from before its prompt. */
    private RunStatus runStatus(String id, SessionRecord record) {
        SessionRecord before = promptedFrom.get(id);
        if (before != null) {
            if (before.status() == record.status() && before.updatedAt() == record.updatedAt()) {
                return RunStatus.WORKING;
            }
            promptedFrom.remove(id); // written since: the catalog is up to date with the turn
        }
        return runStatus(record.status());
    }

    static RunStatus runStatus(SessionRecord.Status status) {
        return switch (status) {
            case IDLE -> RunStatus.IDLE;
            case WORKING -> RunStatus.WORKING;
            case NEEDS_YOU -> RunStatus.NEEDS_YOU;
            case DONE -> RunStatus.DONE;
            case FAILED -> RunStatus.FAILED;
        };
    }

    /** The objective chat {@code chatId} works on and that has not ended, if any. */
    @Nullable
    Objective openFor(String chatId) {
        for (Objective o : openObjectives()) {
            if (o.runIds().contains(chatId)) {
                return o;
            }
        }
        PendingRole pending = pendingRoles.get(chatId); // a role whose start the store has not listed yet (O10)
        Objective o = pending == null ? null : find(pending.objectiveId());
        return o == null || o.state().terminal() ? null : o;
    }

    /** What chat {@code chatId}'s card shows: its open objective, else its latest ended one; null for none. */
    @Nullable
    Objective shownFor(String chatId) {
        Objective open = openFor(chatId);
        if (open != null) {
            return open;
        }
        for (Objective o : all) { // newest first
            if (o.runIds().contains(chatId)) {
                return o;
            }
        }
        return null;
    }

    /** What a chat showed, as it happens: a compaction means the agent may have lost the brief, so it goes again. */
    void heard(String chatId, TranscriptEvent event) {
        if (event instanceof TranscriptEvent.Plan plan) {
            planListed(chatId, plan.entries());
        }
        if (event instanceof TranscriptEvent.PlanAnswered answered
                && (answered.outcome() == TranscriptEvent.PlanOutcome.IMPLEMENT
                        || answered.outcome() == TranscriptEvent.PlanOutcome.APPROVE)) {
            Objective o = openFor(chatId);
            if (o != null && roleOf(o, chatId) == null) {
                send(o, new ObjectiveCommand.PlanApproved()); // C10: on the timeline
            }
            signOffWaits(chatId);
        }
        if (event instanceof TranscriptEvent.Compacted) {
            if (openFor(chatId) != null) {
                briefDue.add(chatId); // this run's agent may have lost the brief; another's has not (O10)
            }
        }
        if (event instanceof TranscriptEvent.Usage usage && usage.cost() != null) {
            Objective o = openFor(chatId);
            Double cost = usage.cost();
            if (o != null && all.contains(o)) {
                long now = clock.getAsLong();
                stores.run(s -> s.apply(o.id(), new ObjectiveCommand.Spend(chatId, 0, 0, cost), now));
            }
        }
        // A turn's start and end come from the lifecycle (turnBegan, turnFinished): the chats' logs never pass a Busy
        // on.
        if (event instanceof TranscriptEvent.ToolCall call) {
            Map<String, com.editora.agent.AcpJson.ToolCall> calls = turnCalls.get(chatId);
            if (calls != null) {
                com.editora.agent.AcpJson.ToolCall merged =
                        calls.merge(call.call().id(), call.call(), TranscriptEvent.ToolCall::merged);
                String status = merged.status();
                if ("completed".equals(status) || "failed".equals(status)) {
                    calls.remove(merged.id());
                    TurnEvidence.Reported check = TurnEvidence.lastCheck(List.of(merged));
                    if (check != null) {
                        turnCheck.put(chatId, check);
                    }
                }
            }
        }
    }

    /**
     * Chat {@code chatId}'s turn ended: the check it last ran in its own shell, if any, is evidence reported, not
     * observed; and the files of its objective's evidence are read again, since the turn may have changed them.
     */
    private void turnEnded(String chatId) {
        turnCalls.remove(chatId);
        TurnEvidence.Reported reported = turnCheck.remove(chatId);
        long started = turnStarted.getOrDefault(chatId, 0L);
        turnStarted.remove(chatId);
        Objective o = openFor(chatId);
        rescheduleBudget();
        if (o == null) {
            return;
        }
        long ended = clock.getAsLong();
        long worked = started == 0 ? 0 : Math.max(0, ended - started);
        // O10: by id, after its creation on the store's chain, though the store may not have listed it yet.
        String objectiveId = o.id();
        stores.run(s -> s.apply(objectiveId, new ObjectiveCommand.Spend(chatId, 1, worked, null), ended));
        if (!all.contains(o)) {
            return;
        }
        // run_tests and test_results read the folder's runs, which are observed: only a shell's check is reported.
        if (reported != null
                && !reported.label().equals("run_tests")
                && !reported.label().equals("test_results")) {
            Path folder = host.record(chatId).map(AdeChat::folderOf).orElse(null);
            long now = clock.getAsLong();
            Evidence e = new Evidence(
                    "",
                    Evidence.Source.REPORTED,
                    chatId,
                    reported.label(),
                    folder == null ? "" : AdeEvidenceRecorder.key(folder),
                    false,
                    reported.passed() ? 0 : 1,
                    0,
                    0,
                    0,
                    List.of(),
                    WorkspaceRevision.UNKNOWN,
                    false,
                    started,
                    now,
                    false,
                    0,
                    null,
                    reportedKind(reported.label()),
                    Evidence.Issues.NONE,
                    List.of(),
                    false);
            stores.run(s -> s.apply(o.id(), new ObjectiveCommand.RecordEvidence(e), now));
        }
        readFiles(o, () -> {});
    }

    /**
     * Chat {@code chatId} sends a prompt: what goes with it. Its objective's brief when one is due, taken so it goes
     * once and recorded as sent; null when none is. Its objective works from here, said now, since a turn quicker
     * than the catalog's listing would never show it working.
     */
    @Override
    public @Nullable String prompting(String chatId) {
        Objective o = openFor(chatId);
        if (o == null) {
            return null;
        }
        long now = clock.getAsLong();
        host.record(chatId).ifPresent(r -> promptedFrom.put(chatId, r));
        if (!o.base().known()) {
            baseDue.put(chatId, o.id()); // the turn this prompt begins: its start checkpoint is the base (O5)
        }
        Role.Kind role = roleOf(o, chatId);
        boolean before = o.ledBefore(chatId); // C13: it leads no more, and is told so
        // C2: a gated objective's lead in its plan mode plans
        boolean planning = ObjectiveAttention.leadRun(o).equals(chatId) && host.inPlanMode(chatId);
        boolean ownDue = briefDue.remove(chatId);
        boolean due =
                (role == null && !before && briefDue.remove(o.id())) || ownDue; // a role is told its own brief (O10)
        // C5: the lead hears of the developer's changes to the plan with its next prompt
        String changed = role == null && !before ? ObjectiveBrief.planChanged(o, host.redact()) : null;
        int heard = o.plan().revision();
        String restored = ObjectiveBrief.restored(o, chatId); // C10: its folder's files were put back
        String files = due ? null : ObjectiveBrief.contextChanged(o, chatId, host.redact()); // C11: a brief says them
        boolean filesTold = o.context().untold().contains(chatId);
        String givenBack = ObjectiveBrief.givenBack(o, chatId, host.redact()); // C12: what the developer changed
        stores.run(s -> {
            if (due) {
                s.apply(o.id(), new ObjectiveCommand.BriefSent(chatId), now);
            }
            if (filesTold) {
                s.apply(o.id(), new ObjectiveCommand.ContextTold(chatId), now);
            }
            if (changed != null) {
                s.apply(o.id(), new ObjectiveCommand.PlanTold(heard), now);
            }
            if (restored != null) {
                s.apply(o.id(), new ObjectiveCommand.RestoreTold(chatId), now);
            }
            if (givenBack != null) {
                s.apply(o.id(), new ObjectiveCommand.GiveBackTold(chatId), now);
            }
            s.apply(o.id(), new ObjectiveCommand.RunWorking(planning), now);
        });
        String said = AdeChatLifecycle.joined(
                restored, AdeChatLifecycle.joined(changed, roles.noteFor(chatId))); // C8: files merged, or allowed
        said = AdeChatLifecycle.joined(AdeChatLifecycle.joined(givenBack, said), files);
        if (stageDue.remove(chatId) && !due) { // C9: the brief says it too
            said = AdeChatLifecycle.joined(host.redact().apply(ObjectiveBrief.stage(o)), said);
        }
        said = AdeChatLifecycle.joined(said, before ? ObjectiveBrief.LED_BEFORE : coordination.noteFor(o, chatId));
        return AdeChatLifecycle.joined(due ? briefText(o, chatId) : null, said);
    }

    /**
     * Chat {@code chatId}'s turn began, {@code start} its start checkpoint: the files before it. The first such turn of
     * an objective gives its base, kept in the repository under a ref of its own, then stored (O5). Its objective's plan
     * now is what the turn's steps are read against when it ends (O8). FX thread.
     */
    @Override
    public void turnBegan(String chatId, java.util.concurrent.@Nullable CompletableFuture<@Nullable String> start) {
        reconcile(); // C2: its agent is up, its mode known: a gated objective's lead in its plan mode plans
        Objective open = openFor(chatId);
        if (open != null) {
            // Its tool calls are read for a check (O4), its time counted against the budget (O10).
            turnCalls.put(chatId, new java.util.LinkedHashMap<>());
            turnCheck.remove(chatId);
            turnStarted.put(chatId, clock.getAsLong());
            turnBeganAt.put(chatId, clock.getAsLong());
            rescheduleBudget();
            // The plan as the turn begins (O8): what the turn's steps are read against when it ends.
            turnPlan.put(chatId, open.plan());
            turnHeld.remove(chatId);
            Held h = held.get(chatId);
            if (h != null) {
                turnHeld.put(chatId, h); // C9
            }
        }
        String id = baseDue.remove(chatId);
        if (id == null || start == null) {
            return;
        }
        start.thenAccept(tree -> Platform.runLater(() -> {
            if (tree == null || disposed) {
                return;
            }
            SessionRecord record = host.record(chatId).orElse(null);
            Path folder = record == null ? null : AdeChat.folderOf(record);
            if (folder == null) {
                return;
            }
            recorder.keepBase(folder, id, tree, kept -> {
                if (!kept.known()) {
                    return;
                }
                all.stream()
                        .filter(o -> o.id().equals(id))
                        .findFirst()
                        .ifPresent(o -> send(o, new ObjectiveCommand.SetBase(kept)));
            });
        }));
    }

    /**
     * Chat {@code chatId}'s turn ended (O8): the files it changed, read off the FX thread from its checkpoints and from
     * what its agent wrote through Editora, and the plan steps it worked on are kept for review. A turn of no open
     * objective, or one that changed nothing, is not.
     */
    @Override
    public void turnFinished(
            String chatId, AgentSession.@Nullable TurnTrees trees, AgentChangeSets.@Nullable Turn changed) {
        turnEnded(chatId); // the check it ran (O4), the turn and its time spent (O10)
        Platform.runLater(() -> {
            if (!disposed) {
                reconcile(); // C2: a plan the turn left waiting keeps a gated objective planning
                checkArtifacts(chatId); // C9: the files its stage asks for
            }
        });
        Plan before = turnPlan.remove(chatId);
        Long began = turnBeganAt.remove(chatId);
        Held wasHeld = turnHeld.remove(chatId);
        Objective o = openFor(chatId);
        SessionRecord record = host.record(chatId).orElse(null);
        Path folder = record == null ? null : AdeChat.folderOf(record);
        if (o == null || folder == null || trees == null || trees.turn() <= 0) {
            return;
        }
        String id = o.id();
        long ended = clock.getAsLong();
        java.util.Set<Path> written = changed == null
                ? java.util.Set.of()
                : java.util.Set.copyOf(changed.before().keySet());
        Thread.ofVirtual().name("ade-objective-turn").start(() -> {
            String tree = tree(trees.end()); // kept for the steps it completes (C5)
            String startTree = tree(trees.start()); // with it, the lines the turn changed (C7)
            java.util.Set<String> files = new java.util.TreeSet<>();
            written.forEach(f -> files.add(AdeReviewed.key(folder, f)));
            files.addAll(checkpointFiles(trees, folder));
            Platform.runLater(() -> {
                Objective now = disposed ? null : find(id);
                if (now == null || now.state().terminal()) {
                    return;
                }
                Plan then = before == null ? Plan.NONE : before;
                List<String> steps = ReviewGroup.stepsWorked(then, now.plan(), chatId, roleOf(now, chatId) != null);
                List<String> completed = Plan.completed(then, now.plan());
                if (tree != null && !completed.isEmpty()) {
                    send(
                            now,
                            new ObjectiveCommand.KeepCheckpoint(
                                    new PlanStep.Checkpoint(chatId, trees.turn(), tree), completed));
                }
                send(
                        now,
                        new ObjectiveCommand.RecordTurn(new TurnRecord(
                                chatId,
                                trees.turn(),
                                ended,
                                List.copyOf(files),
                                steps,
                                began == null ? 0 : began,
                                startTree == null ? "" : startTree,
                                tree == null ? "" : tree)));
                noteBreach(chatId, trees.turn(), wasHeld, now, List.copyOf(files));
            });
        });
    }

    /** The files as a turn found or left them, as a tree; null where none was kept. Off the FX thread. */
    private static @Nullable String tree(java.util.concurrent.@Nullable CompletableFuture<@Nullable String> kept) {
        try {
            return kept == null ? null : kept.get(60, java.util.concurrent.TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException | RuntimeException e) {
            LOG.log(Level.FINE, "A turn's checkpoint could not be read", e);
            return null;
        }
    }

    /** What the turn's checkpoints say it changed, as keys under {@code folder}; none where they cannot say. */
    private static List<String> checkpointFiles(AgentSession.TurnTrees trees, Path folder) {
        AdeTurnCheckpoints checkpoints = trees.checkpoints();
        if (checkpoints == null || trees.start() == null || trees.end() == null) {
            return List.of();
        }
        try {
            String start = trees.start().get(60, java.util.concurrent.TimeUnit.SECONDS);
            String end = trees.end().get(60, java.util.concurrent.TimeUnit.SECONDS);
            if (start == null || end == null) {
                return List.of();
            }
            return checkpoints.changes(start, end).stream()
                    .map(c -> AdeReviewed.key(folder, c.file()))
                    .toList();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return List.of();
        } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException | RuntimeException e) {
            LOG.log(Level.FINE, "A turn's checkpoints could not be read", e);
            return List.of();
        }
    }

    /** The folder {@code o}'s review files are named under: its lead's, else its project's (O8). */
    Path reviewFolder(Objective o) {
        return host.record(ObjectiveAttention.leadRun(o))
                .map(AdeChat::folderOf)
                .orElseGet(() -> Path.of(o.projectFolder()));
    }

    /** {@code file}, as review names it, as a path: under {@code folder} unless it is absolute. */
    static Path reviewPath(Path folder, String file) {
        Path p = Path.of(file);
        return p.isAbsolute() ? p : folder.resolve(file).normalize();
    }

    /**
     * Reads the fingerprints of {@code files} of {@code o} as they are now, off the FX thread, and gives them to
     * {@code then} on it (O8: whether a group changed since it was reviewed). A file not there is {@link
     * AdeReviewed#GONE}.
     */
    void fingerprints(Objective o, List<String> files, Consumer<Map<String, String>> then) {
        Path folder = reviewFolder(o);
        List<String> wanted = List.copyOf(files);
        Thread.ofVirtual().name("ade-objective-fingerprints").start(() -> {
            Map<String, String> out = new HashMap<>();
            for (String f : wanted) {
                out.put(f, AdeReviewed.fingerprint(readText(reviewPath(folder, f))));
            }
            Platform.runLater(() -> {
                if (!disposed) {
                    then.accept(Map.copyOf(out));
                }
            });
        });
    }

    /**
     * The lines added and deleted in each of {@code files} of {@code o} since its base (C1: the Changes view), read off
     * the FX thread and given to {@code then} on it: {@code git diff --numstat} against the base's tree, and a new
     * file Git does not track yet counted as all added. Empty when the objective has no base, or Git cannot tell.
     */
    void lineCounts(Objective o, List<String> files, Consumer<Map<String, com.editora.git.GitNumstat.Counts>> then) {
        String tree = o.base().tree();
        if (tree.isEmpty() || files.isEmpty()) {
            then.accept(Map.of());
            return;
        }
        Path folder = reviewFolder(o);
        List<String> wanted = List.copyOf(files);
        AdeWorktrees.Git git = host.git();
        Thread.ofVirtual().name("ade-objective-line-counts").start(() -> {
            Map<String, com.editora.git.GitNumstat.Counts> out = countLines(git, folder, tree, wanted);
            Platform.runLater(() -> {
                if (!disposed) {
                    then.accept(out);
                }
            });
        });
    }

    /** {@link #lineCounts}'s reading, on the calling thread. */
    static Map<String, com.editora.git.GitNumstat.Counts> countLines(
            AdeWorktrees.Git git, Path folder, String tree, List<String> files) {
        com.editora.process.ProcessRunner.Result diff =
                git.run(folder, false, "diff", "--numstat", "-z", "--relative", tree, "--");
        if (!diff.ok()) {
            return Map.of();
        }
        Map<String, com.editora.git.GitNumstat.Counts> all = com.editora.git.GitNumstat.parse(diff.out());
        Map<String, com.editora.git.GitNumstat.Counts> out = new HashMap<>();
        List<String> missing = new ArrayList<>();
        for (String f : files) {
            com.editora.git.GitNumstat.Counts c = all.get(f);
            if (c != null) {
                out.put(f, c);
            } else {
                missing.add(f);
            }
        }
        if (!missing.isEmpty()) {
            List<String> args = new ArrayList<>(List.of("ls-files", "--others", "--exclude-standard", "-z", "--"));
            args.addAll(missing);
            com.editora.process.ProcessRunner.Result others = git.run(folder, false, args.toArray(String[]::new));
            if (others.ok()) {
                for (String f : others.out().split("\0")) {
                    if (!f.isEmpty() && missing.contains(f)) {
                        String text = readText(reviewPath(folder, f));
                        if (text != null) {
                            out.put(
                                    f,
                                    new com.editora.git.GitNumstat.Counts(
                                            (int) text.lines().count(), 0, false));
                        }
                    }
                }
            }
        }
        return Map.copyOf(out);
    }

    /** {@code file}'s text, bytes that are not UTF-8 read one char each; null when it is not there. */
    private static @Nullable String readText(Path file) {
        try {
            byte[] bytes = java.nio.file.Files.readAllBytes(file);
            try {
                return java.nio.charset.StandardCharsets.UTF_8
                        .newDecoder()
                        .decode(java.nio.ByteBuffer.wrap(bytes))
                        .toString();
            } catch (java.nio.charset.CharacterCodingException binary) {
                return new String(bytes, java.nio.charset.StandardCharsets.ISO_8859_1);
            }
        } catch (java.io.IOException gone) {
            return null;
        }
    }

    /**
     * The developer accepts group {@code g} of {@code o} (O8): its files' fingerprints now are recorded with it. Review
     * metadata only: no file, hunk or index is touched. {@code together} names the groups whose changes hang together
     * with its own and are not accepted yet (C7): said, never accepted for the developer.
     */
    void acceptGroup(Objective o, ReviewGroup g, List<String> together) {
        fingerprints(o, g.files(), prints -> {
            long now = clock.getAsLong();
            call(
                    s -> s.apply(
                            o.id(),
                            new ObjectiveCommand.MarkGroup(g.key(), GroupReview.Status.ACCEPTED, "", prints),
                            now),
                    result -> {
                        said(result);
                        if (result instanceof ObjectiveTransitions.Changed) {
                            host.echo()
                                    .say(
                                            together.isEmpty()
                                                    ? tr("ade.objective.review.accepted")
                                                    : tr(
                                                            "ade.objective.review.accepted.together",
                                                            String.join(", ", together)));
                        }
                    });
        });
    }

    /**
     * The developer asks for group {@code g} of {@code o} to be revised, saying {@code note} (O8): recorded first, with
     * its files' fingerprints now, then sent to the objective's lead as its next prompt: never a role's run (O10). The
     * prompt names the lines of {@code changes}, as read, and the groups {@code together} with it (C7).
     */
    void askRevision(
            Objective o, ReviewGroup g, String note, AdeReviewHunks.Changes changes, List<ReviewGroup> together) {
        String said = note.strip();
        fingerprints(o, g.files(), prints -> {
            long now = clock.getAsLong();
            call(
                    s -> s.apply(
                            o.id(),
                            new ObjectiveCommand.MarkGroup(g.key(), GroupReview.Status.REVISION, said, prints),
                            now),
                    result -> {
                        said(result);
                        if (result instanceof ObjectiveTransitions.Changed) {
                            String run = ObjectiveAttention.leadRun(o);
                            if (!run.isEmpty() && host.prompt(run, revisionPrompt(o, g, said, changes, together))) {
                                host.echo().say(tr("ade.objective.review.sent"));
                            } else {
                                host.echo().error(tr("ade.objective.review.notSent"));
                            }
                        }
                    });
        });
    }

    /** Shows {@code file} of {@code o}'s review in the Diff pane (O8). */
    void showReviewFile(Objective o, String file) {
        host.showChange(reviewPath(reviewFolder(o), file));
    }

    /** Shows the change at {@code line} of {@code file} of {@code o}'s review in the Diff pane (C7). */
    void showReviewFile(Objective o, String file, int line) {
        host.showChange(reviewPath(reviewFolder(o), file), line);
    }

    private AdeHunkInspector.@Nullable Files hostLanguageFiles(Path folder) {
        return host.languageFiles(folder);
    }

    /** Opens {@code file} of {@code o}'s review, or of a reference in it, at {@code line} in the IDE (C7). */
    void openReviewFile(Objective o, String file, int line) {
        Path folder = reviewFolder(o);
        host.openInEditor(folder, reviewPath(folder, file), line);
    }

    /** Reads the changes of {@code files} of {@code o} hunk by hunk, off the FX thread, for {@code then} on it (C7). */
    void changes(Objective o, List<String> files, Consumer<AdeReviewHunks.Changes> then) {
        Path folder = reviewFolder(o);
        AdeWorktrees.Git git = host.git();
        Thread.ofVirtual().name("ade-objective-hunks").start(() -> {
            AdeReviewHunks.Changes read =
                    AdeReviewHunks.read(git, folder, o, files, (in, file) -> readText(reviewPath(in, file)));
            Platform.runLater(() -> {
                if (!disposed) {
                    then.accept(read);
                }
            });
        });
    }

    /**
     * Asks {@code file}'s language server about lines {@code from} to {@code to} (C7), off the FX thread; {@code then}
     * hears on it what it found, null when Settings have language servers off, and nothing once {@code stopped}.
     */
    void inspect(
            Objective o,
            String file,
            int from,
            int to,
            java.util.function.BooleanSupplier stopped,
            Consumer<AdeHunkInspector.@Nullable Found> then) {
        Path folder = reviewFolder(o);
        Path path = reviewPath(folder, file);
        Thread.ofVirtual().name("ade-objective-inspect").start(() -> {
            AdeHunkInspector.Found found = null;
            boolean off = false;
            try (AdeHunkInspector.Files files = languageFiles.apply(folder)) {
                String text = readText(path);
                off = files == null;
                if (files != null) {
                    found = inspector.run(files, path, text == null ? "" : text, from, to, stopped);
                }
            } catch (RuntimeException e) {
                LOG.log(Level.FINE, "A hunk could not be inspected", e);
                found = new AdeHunkInspector.Found(false, true, List.of(), "", List.of(), 0);
            }
            AdeHunkInspector.Found told = found;
            boolean nothing = off;
            Platform.runLater(() -> {
                if (!disposed && !stopped.getAsBoolean() && (told != null || nothing)) {
                    then.accept(told);
                }
            });
        });
    }

    private final AdeHunkInspector inspector = new AdeHunkInspector();

    /** Asks {@code o}'s lead to explain group {@code g} (C13), naming the lines of {@code changes} as read. */
    void explain(Objective o, ReviewGroup g, AdeReviewHunks.Changes changes) {
        coordination.explain(o, groupWords(o, g), fileWords(g, changes));
    }

    /** Asks {@code o}'s lead to explain the change at {@code line} of {@code file} (C13). */
    void explain(Objective o, String file, int line) {
        coordination.explain(o, "one change", List.of(file + " (the change at line " + line + ")"));
    }

    /** Shows {@code o}'s artifacts, in the History pane (C13). */
    void showArtifacts(Objective o) {
        host.showPane(AdeObjectiveWorkspace.View.ACTIVITY.pane);
        if (ArtifactIndex.of(o).isEmpty()) {
            host.echo().say(tr("ade.artifacts.none"));
        }
    }

    /** {@link #revisionPrompt(Objective, ReviewGroup, String, AdeReviewHunks.Changes, List)}, its lines not read. */
    static String revisionPrompt(Objective o, ReviewGroup g, String note) {
        return revisionPrompt(o, g, note, AdeReviewHunks.Changes.NONE, List.of());
    }

    /** What the run is told of a revision asked of group {@code g}: its next prompt. English, as the brief. */
    static String revisionPrompt(
            Objective o, ReviewGroup g, String note, AdeReviewHunks.Changes changes, List<ReviewGroup> together) {
        List<String> files = fileWords(g, changes);
        return "Review of " + groupWords(o, g) + ": the developer asks for a revision of "
                + String.join(", ", files) + "."
                + (note.isEmpty() ? "" : " Their note: " + note)
                + (together.isEmpty()
                        ? ""
                        : " These changes hang together with "
                                + String.join(
                                        ", ",
                                        together.stream()
                                                .map(t -> groupWords(o, t))
                                                .toList())
                                + ": keep those working too.")
                + " Revise these files accordingly, then end your turn.";
    }

    /** The files of group {@code g}, each with the lines of its {@code changes}, as its agent is told of them. */
    private static List<String> fileWords(ReviewGroup g, AdeReviewHunks.Changes changes) {
        List<String> files = new ArrayList<>();
        for (String f : g.files()) {
            List<String> lines = changes.of(g, f).stream()
                    .limit(12)
                    .map(i -> String.valueOf(i.line()))
                    .toList();
            files.add(lines.isEmpty() ? f : f + " (changes at lines " + String.join(", ", lines) + ")");
        }
        return files;
    }

    /** What group {@code g} is, as its agent is told of it. */
    private static String groupWords(Objective o, ReviewGroup g) {
        return switch (g.kind()) {
            case STEP ->
                "plan step " + g.ref()
                        + o.plan()
                                .step(g.ref())
                                .map(s -> " (\"" + s.text() + "\")")
                                .orElse("");
            case CRITERION ->
                "criterion " + g.ref()
                        + o.criterion(g.ref())
                                .map(c -> " (\"" + c.text() + "\")")
                                .orElse("");
            case INTENT -> "the changes for \"" + g.ref() + "\"";
            case AGENT -> "the changes the " + o.ownerName(g.ref()) + " made";
            case OTHER ->
                g.key().startsWith("intent:") ? "the changes of no stated intent" : "the changes in no plan step";
        };
    }

    /**
     * Whether criterion {@code criterionId} of {@code o} can be run on its base now: checked by a test class, a base
     * kept, a runner, the objective open and no run of it going (O5).
     */
    boolean canFailBefore(Objective o, String criterionId) {
        return failBeforeUnavailable(o, criterionId) == null;
    }

    /** Why Check it fails before cannot run on {@code criterionId} now, as a message key; null when it can (O5). */
    @Nullable
    String failBeforeUnavailable(Objective o, String criterionId) {
        Criterion c = o.criterion(criterionId).orElse(null);
        if (c == null || c.kind() != Criterion.Kind.TEST || c.check().isEmpty()) {
            return "ade.objective.failBefore.unavailable.noClass";
        }
        if (o.state().terminal()) {
            return "ade.objective.failBefore.unavailable.ended";
        }
        if (!o.base().known() || runner() == null) {
            return "ade.objective.failBefore.unavailable.noBase";
        }
        if (failBeforeRunning.contains(o.id() + "/" + criterionId)) {
            return "ade.objective.failBefore.unavailable.running";
        }
        return null;
    }

    /**
     * What the card's runs on the base depend on beyond the objective itself, as a string to compare: whether a runner
     * exists and which of its criteria run now (O5).
     */
    String failBeforeState(Objective o) {
        StringBuilder out = new StringBuilder(runner() == null ? "-" : "+");
        Path folder = openFolderOf(o);
        out.append(folder != null && recorder.testing(AdeEvidenceRecorder.key(folder)) ? "b" : ""); // Run Check waits
        for (Criterion c : o.criteria()) {
            if (checkRunning(o, c.id())) {
                out.append('!').append(c.id()).append(',');
            }
            if (failBeforeRunning(o, c.id())) {
                out.append(c.id()).append(',');
            }
        }
        return out.toString();
    }

    /** Whether a run of criterion {@code criterionId}'s test on {@code o}'s base is going (O5). */
    boolean failBeforeRunning(Objective o, String criterionId) {
        return failBeforeRunning.contains(o.id() + "/" + criterionId);
    }

    /**
     * Runs the test class criterion {@code criterionId} names on {@code o}'s base, in a scratch worktree off the FX
     * thread, and records what it showed as evidence (O5). Its folder is the one its latest run works in.
     */
    void failBefore(Objective o, String criterionId) {
        AdeFailBefore runner = runner();
        Criterion c = o.criterion(criterionId).orElse(null);
        Path folder = openFolderOf(o);
        if (runner == null || c == null || !canFailBefore(o, criterionId)) {
            return;
        }
        if (folder == null) {
            host.echo().error(tr("ade.objective.failBefore.refused.noRepo"));
            return;
        }
        String key = o.id() + "/" + criterionId;
        failBeforeRunning.add(key);
        host.changed();
        host.echo().say(tr("ade.objective.failBefore.running", c.check()));
        AdeFailBefore.Request request = new AdeFailBefore.Request(folder, c.check(), o.base());
        Thread.ofVirtual().name("ade-fail-before").start(() -> {
            AdeFailBefore.Outcome outcome;
            try {
                outcome = runner.run(request);
            } catch (RuntimeException e) {
                outcome = AdeFailBefore.Outcome.refused("scratch");
            }
            AdeFailBefore.Outcome done = outcome;
            Platform.runLater(() -> {
                failBeforeRunning.remove(key);
                if (disposed) {
                    return;
                }
                host.changed();
                Evidence evidence = done.evidence();
                if (evidence == null) {
                    host.echo().error(tr("ade.objective.failBefore.refused." + done.refused()));
                    return;
                }
                host.echo().unsay(tr("ade.objective.failBefore.running", c.check()));
                long now = clock.getAsLong();
                call(s -> s.apply(o.id(), new ObjectiveCommand.RecordEvidence(evidence), now), this::said);
            });
        });
    }

    private @Nullable AdeFailBefore runner() {
        if (failBeforeRunner == null && !failBeforeAsked) {
            failBeforeAsked = true;
            failBeforeRunner = host.failBefore();
        }
        return failBeforeRunner;
    }

    /** The folder {@code o}'s newest lead run works in, as the catalog has it; null when none of them is known. */
    private @Nullable Path openFolderOf(Objective o) {
        List<String> runs = o.runIds();
        for (int i = runs.size() - 1; i >= 0; i--) {
            SessionRecord r = o.role(runs.get(i)).isPresent()
                    ? null
                    : host.record(runs.get(i)).orElse(null);
            if (r != null) {
                return AdeChat.folderOf(r);
            }
        }
        return null;
    }

    /** Whether objective {@code id}'s card shows its details. */
    boolean expanded(String id) {
        return expanded.contains(id);
    }

    /** Opens objective {@code id}'s card, kept across restarts (C1); its window shows it at the next change. */
    private void openCard(String id) {
        if (expanded.add(id)) {
            keepView(view.withOpen(openKept(view.open(), id, true)));
        }
    }

    /** Shows or hides objective {@code id}'s details on its card; kept across restarts (C1). */
    void setExpanded(String id, boolean value) {
        if (value ? expanded.add(id) : expanded.remove(id)) {
            keepView(view.withOpen(openKept(view.open(), id, value)));
            host.changed();
            if (value) {
                all.stream().filter(o -> o.id().equals(id)).findFirst().ifPresent(o -> readFiles(o, () -> {}));
            }
        }
    }

    /**
     * The cards kept open: {@code was} with {@code id} added or taken out, and the ids of objectives the store no
     * longer lists let go (another window's open card stays: its objective is listed).
     */
    private Set<String> openKept(Set<String> was, String id, boolean open) {
        Set<String> listed = new HashSet<>();
        all.forEach(o -> listed.add(o.id()));
        Set<String> next = new java.util.TreeSet<>();
        for (String w : was) {
            if (listed.isEmpty() || listed.contains(w)) {
                next.add(w);
            }
        }
        if (open) {
            next.add(id);
        } else {
            next.remove(id);
        }
        return next;
    }

    /** How the developer left the views, as last read or kept (C1). */
    private com.editora.objective.ObjectiveViewState.View view = com.editora.objective.ObjectiveViewState.View.DEFAULT;

    /** Keeps {@code next}, off the FX thread. */
    private void keepView(com.editora.objective.ObjectiveViewState.View next) {
        view = next;
        if (!disposed) {
            stores.view().set(next);
        }
    }

    /** Mission Control's filter as it was left, by name (C1). */
    String missionFilter() {
        return view.filter();
    }

    /** Whether Mission Control's list was left dense (C1). */
    boolean missionDense() {
        return view.dense();
    }

    /** Mission Control's filter or dense list changed: kept across restarts (C1). */
    void keepMission(String filter, boolean dense) {
        keepView(view.withMission(filter, dense));
    }

    /** Objective {@code id}'s events, oldest first, given to {@code then} on the FX thread. */
    void events(String id, Consumer<List<ObjectiveEvent>> then) {
        stores.run(s -> {
            List<ObjectiveEvent> events;
            try {
                events = s.events(id);
            } catch (java.io.IOException e) {
                events = List.of();
            }
            List<ObjectiveEvent> read = events;
            Platform.runLater(() -> then.accept(read));
        });
    }

    /**
     * Every objective's metrics by id (C14), each from its own log and budget, given to {@code then} on the FX thread.
     * Reads every log: only when Metrics shows, off the FX thread. A log it cannot read measures nothing for that one.
     */
    void metrics(Consumer<java.util.Map<String, com.editora.objective.ObjectiveMetrics>> then) {
        List<Objective> every = every();
        stores.run(s -> {
            java.util.Map<String, com.editora.objective.ObjectiveMetrics> out = new java.util.HashMap<>();
            long now = System.currentTimeMillis();
            for (Objective o : every) {
                try {
                    out.put(o.id(), com.editora.objective.ObjectiveMetrics.of(o, s.events(o.id()), now));
                } catch (java.io.IOException e) {
                    // unreadable: left out, the row says it is being read no longer than the others
                    out.put(o.id(), com.editora.objective.ObjectiveMetrics.of(o, List.of(), now));
                }
            }
            Platform.runLater(() -> then.accept(out));
        });
    }

    // --- decisions (O3) ---------------------------------------------------------------------------------------

    /** Why an agent's objective tool finds no objective for its chat. */
    static final String NO_OBJECTIVE = "This session has no open objective: the developer makes one with Session ▸ Make"
            + " Objective, or starts the session with one.";

    @Override
    public McpChats.Reply<McpChats.ObjectiveView> objective(String chatId) {
        Objective o = openFor(chatId);
        if (o == null) {
            return McpChats.Reply.refused(NO_OBJECTIVE);
        }
        return McpChats.Reply.ok(view(o));
    }

    /** What checks {@code c}, as {@code objective_get} says it. */
    static String checkedBy(Criterion c, UnaryOperator<String> redact) {
        String check = redact.apply(c.check());
        return switch (c.kind()) {
            case TEST -> check.isEmpty() ? "tests" : "tests: " + check;
            case BUILD -> check.isEmpty() ? "build" : "build: " + check;
            case ANALYSIS -> "static analysis: " + check;
            case DIAGNOSTICS ->
                c.check().isEmpty()
                        ? "diagnostics: no errors in the changed files"
                        : "diagnostics: no new problems in the changed files";
            case ARTIFACT -> "file: " + check;
            case MANUAL, COVERAGE, REVIEW -> "developer";
        };
    }

    /** {@code o} as {@code objective_get} gives it, its texts through the window's redaction. FX thread. */
    private McpChats.ObjectiveView view(Objective o) {
        UnaryOperator<String> redact = host.redact();
        List<McpChats.CriterionView> criteria = new ArrayList<>();
        for (Criterion c : o.criteria()) {
            criteria.add(new McpChats.CriterionView(
                    c.id(), redact.apply(c.text()), c.status().name(), checkedBy(c, redact)));
        }
        List<McpChats.DecisionView> decisions = new ArrayList<>();
        for (Decision d : o.decisions()) {
            decisions.add(new McpChats.DecisionView(
                    d.id(), d.question(), d.status().name(), redact.apply(d.answer()), d.blocks()));
        }
        List<McpChats.PlanStepView> plan = new ArrayList<>();
        for (PlanStep step : o.plan().live()) {
            plan.add(new McpChats.PlanStepView(
                    step.id(),
                    redact.apply(step.text()),
                    step.status().name(),
                    switch (Plan.state(step, o)) {
                        case DONE -> "yes";
                        case CLAIMED -> "claimed";
                        case EXPECTED_FAILURE -> "fails_as_expected"; // C5
                        case BLOCKED -> "blocked"; // C6
                        case PENDING, IN_PROGRESS -> "no";
                    },
                    step.dependsOn(),
                    step.criterion(),
                    o.ownerName(step.owner()),
                    redact.apply(step.intent()),
                    redact.apply(step.why()),
                    step.files(),
                    step.stage()));
        }
        List<McpChats.StageView> stages = new ArrayList<>();
        if (o.recipe().ordered()) { // C9
            for (com.editora.objective.RecipeUse.Stage stage : o.recipe().stages()) {
                int place = stages.size();
                stages.add(new McpChats.StageView(
                        place + 1,
                        redact.apply(stage.title()),
                        place < o.recipe().at() ? "passed" : place == o.recipe().at() ? "now" : "later",
                        stage.criteria(),
                        stage.tools().set() ? stage.tools().keys() : null));
            }
        }
        return new McpChats.ObjectiveView(
                o.id(),
                redact.apply(o.outcome()),
                redact.apply(o.constraints()),
                o.policy().autonomy().name(),
                o.state().name(),
                o.stateReason(),
                o.revision(),
                criteria,
                decisions,
                o.plan().revision(),
                o.plan().source().name(),
                plan,
                o.roles().stream()
                        .map(r -> new McpChats.RoleView(
                                o.ownerName(r.runId()), r.kind().key(), r.apart()))
                        .toList(),
                o.artifacts().stream()
                        .map(a -> new McpChats.ReportView(a.id(), o.ownerName(a.runId()), a.title()))
                        .toList(),
                stages,
                redact.apply(ObjectiveBrief.stage(o)));
    }

    // --- plan (O6) --------------------------------------------------------------------------------------------

    /**
     * Chat {@code chatId}'s agent sent its plan list (O6): matched to its objective's steps, so a reworded step keeps
     * its id; nothing when its agent set the plan with {@code objective_plan}. A role's list is its own, shown in its
     * transcript: the plan is the lead's.
     */
    private void planListed(String chatId, List<com.editora.agent.AcpJson.PlanEntry> entries) {
        Objective o = openFor(chatId);
        if (o == null
                || entries.isEmpty()
                || o.plan().source() == Plan.Source.TOOL
                || roleOf(o, chatId) != null
                || o.ledBefore(chatId)) {
            return;
        }
        List<PlanMatcher.Input> steps = new ArrayList<>();
        for (com.editora.agent.AcpJson.PlanEntry e : entries) {
            steps.add(PlanMatcher.Input.listed(e.content(), e.status(), e.priority()));
        }
        long now = clock.getAsLong();
        String id = o.id();
        call(s -> s.apply(id, new ObjectiveCommand.UpdatePlan(Plan.Source.AGENT_LIST, steps), now), this::planChanged);
    }

    /** A plan revision that changed the scope is said, and the card opened on it. FX thread. */
    private void planChanged(ObjectiveTransitions.Result result) {
        if (result instanceof ObjectiveTransitions.Changed changed
                && changed.events().stream()
                        .anyMatch(e -> e.kind() == ObjectiveEvent.Kind.PLAN
                                && e.detail().endsWith(" scope"))) {
            openCard(changed.objective().id());
            host.echo()
                    .say(tr(
                            "ade.objective.plan.scopeSaid",
                            changed.objective().plan().revision()));
            host.changed();
        }
    }

    @Override
    public CompletableFuture<McpChats.Reply<McpChats.ObjectiveView>> setPlan(
            String chatId, List<McpChats.PlanStepAsk> asked) {
        CompletableFuture<McpChats.Reply<McpChats.ObjectiveView>> reply = new CompletableFuture<>();
        Objective o = openFor(chatId);
        if (o == null) {
            reply.complete(McpChats.Reply.refused(NO_OBJECTIVE));
            return reply;
        }
        if (roleOf(o, chatId) != null || o.ledBefore(chatId)) {
            reply.complete(McpChats.Reply.refused(
                    "Only the objective's lead session keeps its plan; say what should change in it to the lead."));
            return reply;
        }
        List<PlanMatcher.Input> steps = new ArrayList<>();
        for (McpChats.PlanStepAsk a : asked) {
            String owner = null; // not given: as it was (C5)
            if (!a.owner().isEmpty()) {
                owner = o.ownerNamed(a.owner()).orElse(null);
                if (owner == null) {
                    reply.complete(McpChats.Reply.refused("objective_plan: there is no \"" + a.owner()
                            + "\" here; a step's 'owner' is one of: " + String.join(", ", ownerNames(o)) + "."));
                    return reply;
                }
            }
            steps.add(new PlanMatcher.Input(
                    a.id(),
                    a.text(),
                    PlanStep.Status.parse(a.status()),
                    a.priority(),
                    a.dependsOn(),
                    a.criterion(),
                    owner,
                    a.intent().isEmpty() ? null : a.intent(), // not given: as it was (C7)
                    a.why().isEmpty() ? null : a.why(),
                    a.files(), // not given: as they were (C8)
                    a.stage())); // the same (C9)
        }
        long now = clock.getAsLong();
        String id = o.id();
        stores.run(s -> {
                    ObjectiveTransitions.Result result =
                            s.apply(id, new ObjectiveCommand.UpdatePlan(Plan.Source.TOOL, steps), now);
                    Objective after = s.find(id).orElse(null);
                    if (result instanceof ObjectiveTransitions.Refused refused
                            && "planChanged".equals(refused.reason())
                            && after != null) {
                        // C5: the lead hears of the developer's changes here, in place of its next prompt
                        String changed = ObjectiveBrief.planChanged(after, host.redact());
                        s.apply(id, new ObjectiveCommand.PlanTold(after.plan().revision()), now);
                        reply.complete(McpChats.Reply.refused("Not kept: the plan was changed since you last"
                                + " read it. Send it again with those changes in it.\n\n" + changed));
                    } else if (result instanceof ObjectiveTransitions.Refused refused) {
                        String stage = after != null && "laterStage".equals(refused.reason())
                                ? " " + host.redact().apply(ObjectiveBrief.stage(after)) // C9
                                : "";
                        reply.complete(McpChats.Reply.refused(planRefusal(refused.reason()) + stage));
                    } else if (after == null) {
                        reply.complete(McpChats.Reply.refused("Editora could not keep the plan."));
                    } else {
                        Platform.runLater(() -> {
                            reply.complete(McpChats.Reply.ok(view(after)));
                            if (!disposed) {
                                planChanged(result);
                                host.changed();
                            }
                        });
                    }
                })
                .exceptionally(failure -> {
                    reply.complete(McpChats.Reply.refused("Editora could not keep the plan."));
                    return null;
                });
        return reply;
    }

    /** Who a step of {@code o}'s plan can be given to, as its agent names them: the lead, then each role. */
    private static List<String> ownerNames(Objective o) {
        List<String> names = new ArrayList<>(List.of("lead"));
        o.roles().forEach(r -> names.add(o.ownerName(r.runId())));
        return names;
    }

    /** The developer changes {@code o}'s plan (C5): kept at once, its lead told with its next prompt. */
    void editPlan(Objective o, com.editora.objective.PlanEdit.Kind kind, String stepId, String value) {
        long now = clock.getAsLong();
        call(s -> s.apply(o.id(), new ObjectiveCommand.EditPlan(kind, stepId, value), now), result -> {
            said(result);
            if (result instanceof ObjectiveTransitions.Changed
                    && kind == com.editora.objective.PlanEdit.Kind.REASSIGN
                    && !value.isEmpty()) {
                briefDue.add(value); // the role reads which steps are its own with its next prompt
            }
        });
    }

    /** Has {@code o}'s lead hear of the developer's changes to the plan now, and go on by it (C5): its next prompt. */
    void tellPlan(Objective o) {
        String run = ObjectiveAttention.leadRun(o);
        if (!run.isEmpty() && host.prompt(run, ObjectiveBrief.PLAN_GO_ON)) {
            host.echo().say(tr("ade.objective.plan.told"));
        } else {
            host.echo().error(tr("ade.objective.plan.notTold"));
        }
    }

    /** Shows what turn {@code turn} of run {@code runId} changed (C5: the turn that completed a step). */
    void showTurn(String runId, int turn) {
        host.showTurn(runId, turn);
    }

    /** A refused plan's reason, in the words its agent reads. */
    static String planRefusal(String reason) {
        return switch (reason) {
            case "emptyPlan" -> "objective_plan requires at least one step.";
            case "tooManySteps" -> "objective_plan takes at most " + Plan.MAX_LIVE + " steps; group the smaller ones.";
            case "blankStep" -> "objective_plan: each step needs a 'text'.";
            case "cancelledStep" ->
                "objective_plan: the developer cancelled one of these steps; leave it out, or ask them.";
            case "badDependency" ->
                "objective_plan: 'dependsOn' names the 1-based places of other steps in 'steps', never the step"
                        + " itself.";
            case "planCycle" -> "objective_plan: the steps' dependencies go round in a circle; no step can start.";
            case "unknownCriterion" ->
                "objective_plan: a step's 'criterion' must be one of the objective's criteria (objective_get lists"
                        + " their ids).";
            case "unknownStage" ->
                "objective_plan: a step's 'stage' is the number of one of the recipe's stages, from 1; objective_get"
                        + " lists them, and an objective with no recipe has none.";
            case "noStage" ->
                "objective_plan: this objective's recipe is worked in order, so each step needs its 'stage', the number"
                        + " of the recipe's stage it belongs to (objective_get lists them).";
            case "laterStage" ->
                "objective_plan: not kept, as a step of a later stage is begun or done there. Send it again with those"
                        + " steps pending.";
            case "ended" -> "The objective has ended: its plan is kept as it was.";
            default -> "Refused (" + reason + ").";
        };
    }

    @Override
    public CompletableFuture<McpChats.Reply<String>> requestDecision(String chatId, McpChats.DecisionAsk ask) {
        CompletableFuture<McpChats.Reply<String>> reply = new CompletableFuture<>();
        Objective o = openFor(chatId);
        if (o == null) {
            reply.complete(McpChats.Reply.refused(NO_OBJECTIVE));
            return reply;
        }
        List<Decision.Option> options = new ArrayList<>();
        for (McpChats.DecisionOption option : ask.options()) {
            options.add(new Decision.Option(option.label(), option.tradeoffs()));
        }
        Decision.Ask asked = new Decision.Ask(
                chatId,
                ask.question(),
                ask.context(),
                options,
                ask.recommended(),
                ask.risk(),
                ask.affects(),
                ask.blocks(),
                ask.limitMinutes() * 60_000L);
        long now = clock.getAsLong();
        String id = o.id();
        stores.run(s -> {
                    ObjectiveTransitions.Result result = s.apply(id, new ObjectiveCommand.RequestDecision(asked), now);
                    Objective after = s.find(id).orElse(null);
                    Decision d = after == null
                            ? null
                            : ObjectiveTransitions.sameDecision(after, asked).orElse(null);
                    if (result instanceof ObjectiveTransitions.Refused refused) {
                        reply.complete(McpChats.Reply.refused(decisionRefusal(refused.reason())));
                    } else if (d == null) {
                        reply.complete(McpChats.Reply.refused("Editora could not record the decision."));
                    } else {
                        boolean fresh = result instanceof ObjectiveTransitions.Changed;
                        reply.complete(McpChats.Reply.ok(d.id()));
                        Platform.runLater(() -> {
                            if (!disposed && fresh) {
                                openCard(id);
                                host.decisionAsked(chatId, d.question());
                                host.changed();
                            }
                        });
                    }
                })
                .exceptionally(failure -> {
                    reply.complete(McpChats.Reply.refused("Editora could not record the decision."));
                    return null;
                });
        return reply;
    }

    @Override
    public CompletableFuture<McpChats.Reply<Integer>> suggestCriteria(String chatId, List<String> criteria) {
        CompletableFuture<McpChats.Reply<Integer>> reply = new CompletableFuture<>();
        Objective o = openFor(chatId);
        if (o == null) {
            reply.complete(McpChats.Reply.refused(NO_OBJECTIVE));
            return reply;
        }
        if (!ObjectiveAttention.leadRun(o).equals(chatId)) {
            reply.complete(McpChats.Reply.refused(
                    "Only the objective's lead session suggests its criteria; say yours to the lead instead."));
            return reply;
        }
        long now = clock.getAsLong();
        String id = o.id();
        int before = o.suggested().size();
        stores.run(s -> {
                    ObjectiveTransitions.Result result = s.apply(id, new ObjectiveCommand.Suggest(criteria), now);
                    if (result instanceof ObjectiveTransitions.Refused refused) {
                        reply.complete(McpChats.Reply.refused(suggestRefusal(refused.reason())));
                    } else if (result instanceof ObjectiveTransitions.Changed changed) {
                        reply.complete(McpChats.Reply.ok(
                                changed.objective().suggested().size() - before));
                        Platform.runLater(() -> {
                            if (!disposed) {
                                openCard(id);
                                host.changed();
                            }
                        });
                    } else {
                        reply.complete(McpChats.Reply.ok(0));
                    }
                })
                .exceptionally(failure -> {
                    reply.complete(McpChats.Reply.refused("Editora could not keep the suggestions."));
                    return null;
                });
        return reply;
    }

    /** A refused suggestion's reason, in the words its agent reads (C3). */
    static String suggestRefusal(String reason) {
        return switch (reason) {
            case "tooManySuggestions" ->
                Objective.MAX_SUGGESTED
                        + " suggested criteria already wait on the developer: go on with the work, and suggest more"
                        + " once they have added or dropped some.";
            case "ended" -> "The objective has ended: its criteria are kept as they were.";
            default -> "Refused (" + reason + ").";
        };
    }

    /**
     * Adds suggested criterion {@code text} to {@code o} (C3): a revision, as an edit is, so its agent's next prompt
     * carries the brief again.
     */
    void addSuggestion(Objective o, String text) {
        long now = clock.getAsLong();
        call(s -> s.apply(o.id(), new ObjectiveCommand.AddSuggestion(text), now), result -> {
            if (result instanceof ObjectiveTransitions.Changed) {
                briefDue.add(o.id());
            }
            said(result);
        });
    }

    /** Drops suggested criterion {@code text} of {@code o} (C3). */
    void dropSuggestion(Objective o, String text) {
        send(o, new ObjectiveCommand.DropSuggestion(text));
    }

    /** The branch {@code o}'s lead works on, or empty: never a role's (O10). */
    String branchOf(Objective o) {
        String run = ObjectiveAttention.leadRun(o);
        String branch = run.isEmpty()
                ? null
                : host.record(run).map(SessionRecord::branch).orElse(null);
        return branch == null ? "" : branch;
    }

    /**
     * What a glance at {@code o}'s card tells beside its status line (C3, the workspace mockup's right column): its
     * lead's branch, the files its turns changed, and how full its lead's context is, each only when known.
     */
    String glance(Objective o) {
        List<String> parts = new ArrayList<>();
        String branch = branchOf(o);
        if (!branch.isEmpty()) {
            parts.add(branch);
        }
        int files = o.landed().files().size();
        if (files > 0) {
            parts.add(tr("ade.objective.changes.files", files));
        }
        String lead = ObjectiveAttention.leadRun(o);
        int context = lead.isEmpty() || o.state().terminal() ? -1 : host.contextPercent(lead);
        if (context >= 0) {
            parts.add(tr("ade.objective.glance.context", context));
        }
        return String.join(" · ", parts);
    }

    /**
     * How {@code o} ended past its state's words (C3, Mission Control): its lead's branch merged back into its base
     * from the ADE, else the pull request it opened; empty when there is nothing more to say.
     */
    String ending(Objective o) {
        if (o.state() != ObjectiveState.COMPLETED) {
            return "";
        }
        String run = ObjectiveAttention.leadRun(o);
        SessionRecord r = run.isEmpty() ? null : host.record(run).orElse(null);
        if (r == null) {
            return "";
        }
        SessionRecord.WayBack way = r.wayBack();
        String base = r.baseBranch();
        if (way != null && base != null && !base.isBlank()) {
            return tr("ade.header.merged." + way.name().toLowerCase(java.util.Locale.ROOT), base);
        }
        boolean opened = Objective.Reasons.PR_OPENED.equals(o.stateReason())
                || Objective.Reasons.PR_OPENED_UNMET.equals(o.stateReason());
        return opened && r.prNumber() > 0 ? tr("ade.mission.pr", r.prNumber()) : "";
    }

    /** A refused decision's reason, in the words its agent reads. */
    static String decisionRefusal(String reason) {
        return switch (reason) {
            case "tooManyDecisions" ->
                ObjectiveTransitions.MAX_PENDING_DECISIONS
                        + " decisions already wait on the developer: end your turn and wait for their answers.";
            case "blankQuestion" -> "request_decision requires a 'question'.";
            case "unknownBlocked" ->
                "request_decision: 'blocks' must name steps of the objective's plan by their ids (objective_get lists"
                        + " them); leave it out when the whole objective waits.";
            case "ended" -> "The objective has ended: there is no one to decide for it.";
            default -> "Refused (" + reason + ").";
        };
    }

    /**
     * The developer answers decision {@code d} of {@code o}: {@code status} and {@code text} (the option's label, their
     * own words, or a reason). Recorded first, then sent to the run that asked, and to no other, as its next prompt.
     * One kept blocked (C6) is only recorded: its run waits already, and a prompt would have it work.
     */
    void answer(Objective o, Decision d, Decision.Status status, String text) {
        if (o.handover().on() && status != Decision.Status.HELD) {
            host.echo().error(tr("ade.takeOver.first")); // C12: the answer goes to its agent, which waits
            return;
        }
        long now = clock.getAsLong();
        String said = text.strip();
        call(s -> s.apply(o.id(), new ObjectiveCommand.AnswerDecision(d.id(), status, said), now), result -> {
            said(result);
            if (result instanceof ObjectiveTransitions.Changed) {
                if (status == Decision.Status.HELD) {
                    host.echo().say(tr("ade.objective.decision.heldSaid"));
                } else if (host.prompt(asker(o, d), answerPrompt(d, status, said))) {
                    host.echo().say(tr("ade.objective.decision.sent"));
                } else {
                    host.echo().error(tr("ade.objective.decision.notSent"));
                }
            }
        });
    }

    /** What the run that asked decision {@code d} is told of its answer: its next prompt. English, as the brief. */
    static String answerPrompt(Decision d, Decision.Status status, String text) {
        String head = "Decision " + d.id() + " (\"" + d.question() + "\"): ";
        String steps = String.join(", ", d.blocks()); // C6: an answer lets go of what it blocked, and of nothing else
        String freed = steps.isEmpty() ? "" : " Only the steps it blocked may start now: " + steps + ".";
        return switch (status) {
            case CHOSEN -> head + "the developer chose \"" + text + "\". Go on with the objective accordingly." + freed;
            case REJECTED ->
                head + "the developer rejected every option"
                        + (text.isEmpty() ? "." : ". Their reason: " + text)
                        + " Take none of them: propose another way, or ask again.";
            case ANSWERED -> head + "the developer answered: " + text + (steps.isEmpty() ? "" : "\n\n" + freed.strip());
            case DEFERRED ->
                head + "the developer deferred it. Do not act on anything that depends on it"
                        + (steps.isEmpty() ? "" : " (steps " + steps + ")") + ": go on with other work, or end your"
                        + " turn.";
            case PENDING, HELD, EXPIRED -> head + "still waiting.";
        };
    }

    /** When the time limit the timer waits for passes (epoch ms); 0 while none is waited for (C6). */
    private long decisionsDue;

    /** The longest the timer sleeps at once: a computer that slept meanwhile is at most this late (C6). */
    private static final long DECISION_NAP_MS = 5 * 60_000L;

    /**
     * Waits for the soonest time limit of a pending decision (C6). Not a JavaFX timer: one that runs for hours keeps
     * the window's pulse going for all of them.
     */
    private void rescheduleDecisions() {
        long soonest = 0;
        for (Objective o : openObjectives()) {
            for (Decision d : o.pendingDecisions()) {
                if (d.expiresAt() > 0 && (soonest == 0 || d.expiresAt() < soonest)) {
                    soonest = d.expiresAt();
                }
            }
        }
        if (soonest == decisionsDue) {
            return;
        }
        decisionsDue = soonest;
        nap(soonest);
    }

    private void nap(long due) {
        if (due == 0 || disposed) {
            return;
        }
        long left = Math.clamp(due - clock.getAsLong(), 0, DECISION_NAP_MS);
        CompletableFuture.delayedExecutor(left + 50, java.util.concurrent.TimeUnit.MILLISECONDS)
                .execute(() -> Platform.runLater(() -> {
                    if (!disposed && decisionsDue == due) { // else another limit is waited for now
                        decisionTick();
                    }
                }));
    }

    /** The time limits passed by now expire their decisions, none of them approved (C6). FX thread; tests call it. */
    void decisionTick() {
        long now = clock.getAsLong();
        boolean due = false;
        for (Objective o : openObjectives()) {
            if (o.pendingDecisions().stream().anyMatch(d -> d.overdue(now))) {
                due = true;
                call(s -> s.apply(o.id(), new ObjectiveCommand.ExpireDecisions(), now), this::expired);
            }
        }
        if (!due) {
            nap(decisionsDue); // a nap's end, not the limit's
        }
    }

    /**
     * Says which decisions {@code result} expired, here and as a notification. Of the windows that wait for a limit
     * the store changes for one only, so it is said once, also when no window has the agent live (a closed session).
     */
    private void expired(ObjectiveTransitions.Result result) {
        if (!(result instanceof ObjectiveTransitions.Changed changed)) {
            return;
        }
        Objective o = changed.objective();
        for (ObjectiveEvent e : changed.events()) {
            Decision d = e.kind() == ObjectiveEvent.Kind.DECISION_EXPIRED
                    ? o.decision(e.detail()).orElse(null)
                    : null;
            if (d != null) {
                String text = tr("ade.objective.notify.expired", d.question());
                host.echo().say(text);
                host.notify(
                        d.runId(),
                        true,
                        tr("ade.objective.notify.title", o.outcome()),
                        text,
                        () -> open(o.id(), Focus.DECISION, d.id()));
            }
        }
    }

    /** The limit the timer waits for; 0 for none (tests). */
    long decisionsDue() {
        return decisionsDue;
    }

    /**
     * Writes decision {@code decisionId} of {@code o}, one the developer made, as an architecture decision record in
     * the folder its run works in (C6; {@link com.editora.objective.DecisionRecord}), and says where.
     */
    void saveAdr(Objective o, String decisionId) {
        Path folder = adrFolder(o, decisionId);
        if (folder == null) {
            host.echo().error(tr("ade.objective.decision.adrNoFolder"));
            return;
        }
        UnaryOperator<String> redact = host.redact();
        long now = clock.getAsLong();
        call(
                s -> {
                    Objective current = s.find(o.id()).orElseThrow();
                    Decision d = current.decision(decisionId).orElseThrow();
                    if (!d.adr().isEmpty()) {
                        return d.adr(); // written meanwhile, in another window
                    }
                    try {
                        Path file = com.editora.objective.DecisionRecord.write(folder, current, d, redact);
                        String name = folder.relativize(file).toString().replace('\\', '/');
                        s.apply(o.id(), new ObjectiveCommand.RecordAdr(decisionId, name), now);
                        return name;
                    } catch (java.io.IOException e) {
                        throw new java.io.UncheckedIOException(e);
                    }
                },
                name -> host.echo().say(tr("ade.objective.decision.adrSaved", name)),
                () -> host.echo().error(tr("ade.objective.decision.adrFailed")));
    }

    /** Shows the record decision {@code decisionId} of {@code o} was written to (C6). */
    void openAdr(Objective o, String decisionId) {
        Decision d = o.decision(decisionId).orElse(null);
        Path folder = adrFolder(o, decisionId);
        if (d != null && !d.adr().isEmpty() && folder != null) {
            Path file = folder.resolve(d.adr());
            if (java.nio.file.Files.isRegularFile(file)) {
                host.showFile(d.runId(), file);
                return;
            }
        }
        host.echo().error(tr("ade.objective.decision.adrGone"));
    }

    /** Shows {@code file}, a document {@code o}'s runs changed, in the Files pane (C13). */
    void openDocument(Objective o, String file) {
        Path at = reviewPath(reviewFolder(o), file);
        if (java.nio.file.Files.isRegularFile(at)) {
            host.showFile(ObjectiveAttention.leadRun(o), at);
        } else {
            host.echo().error(tr("ade.artifacts.gone", file));
        }
    }

    /** The folder the run that asked works in, else its lead's; null when neither is there. */
    private @Nullable Path adrFolder(Objective o, String decisionId) {
        String asked = o.decision(decisionId).map(Decision::runId).orElse("");
        for (String run : List.of(asked, ObjectiveAttention.leadRun(o))) {
            Path folder = run.isEmpty()
                    ? null
                    : host.record(run).map(AdeChat::folderOf).orElse(null);
            if (folder != null && java.nio.file.Files.isDirectory(folder)) {
                return folder;
            }
        }
        return null;
    }

    // --- roles and budgets (O10) ------------------------------------------------------------------------------

    /** Run {@code runId}'s role in {@code o}, stored or being started; null for a lead. */
    private Role.@Nullable Kind roleOf(Objective o, String runId) {
        Role stored = o.role(runId).orElse(null);
        if (stored != null) {
            return stored.kind();
        }
        PendingRole pending = pendingRoles.get(runId);
        return pending != null && pending.objectiveId().equals(o.id()) ? pending.kind() : null;
    }

    /** Whether run {@code runId} of {@code o} works in a worktree of its own (C8). */
    private boolean apart(Objective o, String runId) {
        PendingRole pending = pendingRoles.get(runId);
        return o.role(runId).map(Role::apart).orElse(pending != null && pending.apart());
    }

    @Override
    public void roleStarting(String id, String parentId) {
        PendingRole role = nextRole;
        if (role == null || !role.leadId().equals(parentId)) {
            return;
        }
        nextRole = null;
        pendingRoles.put(id, role);
        briefDue.add(id); // its first prompt carries the brief, its role last
        limitsChanged(); // C9: held before its agent starts
        if (role.kind().reads()) {
            Set<String> reviewers = new HashSet<>(reviewerRuns);
            reviewers.add(id);
            reviewerRuns = Set.copyOf(reviewers); // locked before its agent starts: it starts in its plan mode
        }
    }

    @Override
    public @Nullable String holds(String id) {
        Objective o = openFor(id);
        if (o != null && o.handover().on()) {
            return tr("ade.takeOver.held"); // C12
        }
        String over = o == null ? null : o.budget().overrun();
        return over == null ? null : tr("ade.objective.budget.held", limitName(over));
    }

    /** Limit {@code key} ({@link Budget#TURNS}, …) in words. */
    static String limitName(String key) {
        return tr("ade.objective.budget.limit." + AdeObjectiveCard.budgetKey(key));
    }

    /** Why a role cannot be added to {@code o} now, as a message key; null when it can. */
    @Nullable
    String roleRefusal(Objective o) {
        if (o.state().terminal()) {
            return "ade.objective.role.ended";
        }
        long starting = pendingRoles.values().stream()
                .filter(p -> p.objectiveId().equals(o.id()))
                .count();
        if (o.roles().size() + starting + roles.starting(o.id()) >= Role.MAX) {
            return "ade.objective.role.tooMany";
        }
        if (lead(o) == null) {
            return "ade.objective.role.noLead";
        }
        if (o.handover().on()) {
            return "ade.takeOver.first"; // C12: it would work in files the developer has
        }
        if (o.budget().overrun() != null) {
            return "ade.objective.role.spent";
        }
        return null;
    }

    /** The record of the run that leads {@code o}: its newest run that is no role and that the window knows. */
    private @Nullable SessionRecord lead(Objective o) {
        for (String id : o.runIds().reversed()) { // the newest: it may have been handed on (C13)
            if (roleOf(o, id) == null) {
                SessionRecord r = host.record(id).orElse(null);
                if (r != null) {
                    return r;
                }
            }
        }
        return null;
    }

    /** The run that hears {@code d}'s answer: the one that asked, or the lead once it handed the objective on (C13). */
    private static String asker(Objective o, Decision d) {
        return o.ledBefore(d.runId()) ? ObjectiveAttention.leadRun(o) : d.runId();
    }

    /** {@code o} handed on, shared files, attempts and explanations (C13). */
    AdeCoordination coordination() {
        return coordination;
    }

    /**
     * {@code o} is led by {@code next} from now (C13), its agent not prompted yet: held so until the store lists it, so
     * that its first prompt carries the brief. {@code then} runs once it is stored.
     */
    void handedTo(Objective o, SessionRecord next, Runnable then) {
        long now = clock.getAsLong();
        ObjectiveCommand command = new ObjectiveCommand.HandOff(next.id(), next.agentId());
        if (!(ObjectiveTransitions.apply(o, command, now) instanceof ObjectiveTransitions.Changed local)) {
            return; // asked for while it could be: the store says why not below in no other case
        }
        composed.put(o.id(), local.objective());
        briefDue.add(next.id());
        planOnlyChanged();
        Runnable undo = () -> {
            composed.remove(o.id());
            briefDue.remove(next.id());
            planOnlyChanged();
            host.changed();
        };
        change(
                o,
                command,
                result -> {
                    if (result instanceof ObjectiveTransitions.Changed) {
                        then.run();
                    } else {
                        said(result);
                        undo.run();
                    }
                },
                undo);
        host.changed();
    }

    /** The models the lead of {@code o} offers, for Add Role; empty while its agent is not live here. */
    List<com.editora.agent.AcpJson.ModelInfo> roleModels(Objective o) {
        SessionRecord lead = lead(o);
        return lead == null ? List.of() : host.models(lead.id());
    }

    /** The model {@code o}'s lead was started with; empty for its agent's own. */
    String leadModel(Objective o) {
        SessionRecord lead = lead(o);
        String model = lead == null ? null : lead.model();
        return model == null ? "" : model;
    }

    /** Whether {@code o} has a coordinator, or one is starting (C8: at most one). */
    boolean coordinated(Objective o) {
        return o.roles().stream().anyMatch(r -> r.kind() == Role.Kind.COORDINATOR)
                || pendingRoles.values().stream()
                        .anyMatch(p -> p.kind() == Role.Kind.COORDINATOR
                                && p.objectiveId().equals(o.id()));
    }

    /** Whether a role of {@code kind} of {@code o} can work in a worktree of its own (C8): it writes, in Git. */
    boolean canWorkApart(Objective o, Role.Kind kind) {
        SessionRecord lead = lead(o);
        return !kind.reads() && lead != null && AdeWorktrees.inGitRepo(AdeChat.folderOf(lead));
    }

    /** {@link #addRole(Objective, Role.Kind, String, boolean)}, in a worktree of its own where it can work in one. */
    void addRole(Objective o, Role.Kind kind, @Nullable String model) {
        addRole(o, kind, model, true);
    }

    /**
     * Adds a role of {@code kind} to {@code o}: a side session of its lead, with the lead's agent and mode and {@code
     * model} (null: the lead's), its first prompt carrying the objective's brief and its role. It works in the lead's
     * folder, or, when {@code apart} and it can ({@link #canWorkApart}), in a worktree of its own started from the
     * lead's files (C8). One that only reads starts held in Plan mode. Its turns end as notes to the lead, as a side
     * session's do. FX thread.
     */
    void addRole(Objective o, Role.Kind kind, @Nullable String model, boolean apart) {
        addRole(o, kind, model, apart, AgentProfile.Use.NONE);
    }

    /**
     * {@link #addRole(Objective, Role.Kind, String, boolean)}, working by the project's agent file {@code profile},
     * approved (C9).
     */
    void addRole(Objective o, Role.Kind kind, @Nullable String model, boolean apart, AgentProfile.Use profile) {
        String why = roleRefusal(o);
        if (why == null && kind == Role.Kind.COORDINATOR && coordinated(o)) {
            why = "ade.objective.refused.oneCoordinator";
        }
        if (why != null) {
            host.echo().error(tr(why));
            return;
        }
        SessionRecord lead = java.util.Objects.requireNonNull(lead(o));
        String chosen = model != null && !model.isBlank() ? model : lead.model();
        String title = tr("ade.objective.role.title." + kind.key(), o.outcome());
        if (!apart || !canWorkApart(o, kind)) {
            startRole(o, lead, kind, chosen, title, null, profile);
            return;
        }
        roles.place(o, lead, title, kind.key() + "-" + clock.getAsLong(), place -> {
            Objective now = find(o.id());
            if (disposed || now == null || roleRefusal(now) != null) { // ended, or its budget spent, meanwhile
                host.echo()
                        .error(tr(
                                "ade.objective.role.filesFailed",
                                tr(
                                        now == null
                                                ? "ade.objective.role.ended"
                                                : refusalOr(now, "ade.objective.role.ended")),
                                place.made().folder()));
                return;
            }
            startRole(now, lead, kind, chosen, title, place, profile);
        });
    }

    /** A project's recipes, policies and agent files as last read for Add Role, by its folder (C9). */
    private final Map<String, AdeObjectiveComposer.Listing> agentFiles = new HashMap<>();

    /** Reads the agent files of {@code o}'s project off the FX thread, then runs {@code then} when they changed (C9). */
    void readAgentFiles(Objective o, Runnable then) {
        AdeObjectiveComposer.Recipes from = host.recipes();
        if (from == null || o.projectFolder().isBlank()) {
            return;
        }
        from.list(Path.of(o.projectFolder()), listing -> {
            AdeObjectiveComposer.Listing was = agentFiles.put(o.projectFolder(), listing);
            if (!disposed
                    && (was == null
                            ? !listing.agents().isEmpty()
                            : was.trusted() != listing.trusted()
                                    || !was.agents().equals(listing.agents()))) {
                then.run();
            }
        });
    }

    /** The agent files of {@code o}'s project for a role of {@code kind}, as last read (C9). */
    List<com.editora.objective.RecipeLoader.Found<AgentProfile>> agentFiles(Objective o, Role.Kind kind) {
        AdeObjectiveComposer.Listing listing = agentFiles.get(o.projectFolder());
        return listing == null
                ? List.of()
                : listing.agents().stream()
                        .filter(a -> {
                            AgentProfile profile = a.value();
                            return profile != null && profile.role() == kind;
                        })
                        .toList();
    }

    /** Whether {@code o}'s project was trusted when its agent files were read (C9). */
    boolean agentFilesTrusted(Objective o) {
        AdeObjectiveComposer.Listing listing = agentFiles.get(o.projectFolder());
        return listing != null && listing.trusted();
    }

    /**
     * Adds a role of {@code kind} that works by agent file {@code file}, with the lead's model, once the developer allows
     * the file as it is (C9).
     */
    void addRoleBy(
            Objective o, Role.Kind kind, com.editora.objective.RecipeLoader.Found<AgentProfile> file, boolean apart) {
        AdeObjectiveComposer.Recipes from = host.recipes();
        AgentProfile profile = file.value();
        if (from == null || profile == null || !from.allowAgent(Path.of(o.projectFolder()), file)) {
            return;
        }
        addRole(
                o,
                kind,
                null,
                apart,
                AgentProfile.Use.of(new AgentProfile.Chosen(file.file(), file.fingerprint(), profile)));
    }

    private String refusalOr(Objective o, String other) {
        String why = roleRefusal(o);
        return why == null ? other : why;
    }

    /** Starts the role {@link #addRole} adds, in {@code place}, or in the lead's folder for null. */
    private void startRole(
            Objective o,
            SessionRecord lead,
            Role.Kind kind,
            @Nullable String model,
            String title,
            AdeObjectiveRoles.@Nullable Place place,
            AgentProfile.Use profile) {
        String prompt = switch (kind) { // English: the agent's words, as the brief
            case COORDINATOR -> "Coordinate the work on this objective, as the brief above says.";
            case TESTER -> "Work on this objective as its tester, as the brief above says.";
            case REVIEWER -> "Review the lead's work on this objective, as the brief above says.";
        };
        Path folder = AdeChat.folderOf(lead);
        if (place != null && !lead.projectFolder().isBlank()) {
            folder = Path.of(lead.projectFolder()); // listed under its project; it works in its worktree
        }
        AdeNewSessionDialog.Request request = new AdeNewSessionDialog.Request(
                folder,
                com.editora.agent.AcpAgentRegistry.from(lead.agentId()),
                prompt,
                false,
                "",
                "",
                model,
                lead.mode(), // never a mode the lead is not in: a side session's rule (a reader is then held in Plan)
                List.of(),
                null);
        PendingRole pending = new PendingRole(o.id(), lead.id(), kind, place != null, profile);
        nextRole = pending;
        SessionRecord started;
        try {
            started = host.startRole(request, place == null ? null : place.made(), lead.id(), title);
        } finally {
            nextRole = null;
        }
        if (started == null) {
            pendingRoles.values().removeIf(p -> p.objectiveId().equals(o.id()) && p.kind() == kind);
            host.echo().error(tr("ade.objective.role.notStarted"));
            return;
        }
        pendingRoles.putIfAbsent(started.id(), pending); // started, yet not as a side session of the lead
        planOnlyChanged();
        send(
                o,
                new ObjectiveCommand.AddRole(new Role(
                        started.id(),
                        kind,
                        model == null ? "" : model,
                        clock.getAsLong(),
                        place == null
                                ? ""
                                : AdeEvidenceRecorder.key(place.made().folder()),
                        place == null ? "" : place.base(),
                        0,
                        List.of(),
                        profile)));
        if (place != null) {
            roles.startedIn(o, started.id(), place);
        }
        host.echo().say(tr("ade.objective.role.started." + kind.key() + (place == null ? "" : ".worktree")));
    }

    /** Reads the folders keyed {@code folders} afresh: the evidence at other files goes stale, or lands (C8). */
    void readAfresh(List<String> folders) {
        recorder.readFiles(folders, () -> {});
    }

    /** Role {@code chatId}'s turn {@code turn} ended, saying {@code text}: kept as its report (C8). */
    @Override
    public void replied(String chatId, int turn, String text) {
        Objective o = openFor(chatId);
        if (o != null && roleOf(o, chatId) != null && !text.isBlank()) {
            send(o, new ObjectiveCommand.KeepReport(chatId, turn, host.redact().apply(text)));
        }
    }

    /** The text of report {@code id} of {@code o} (C8), empty when it is gone; {@code then} on the FX thread. */
    void reportText(Objective o, String id, Consumer<String> then) {
        call(s -> artifactText(s, o.id(), id), then);
    }

    private static String artifactText(ObjectiveStore s, String objective, String id) {
        try {
            return s.artifact(objective, id);
        } catch (java.io.IOException unreadable) {
            return "";
        }
    }

    @Override
    public CompletableFuture<McpChats.Reply<String>> report(String chatId, String id) {
        Objective o = openFor(chatId);
        if (o == null) {
            return CompletableFuture.completedFuture(McpChats.Reply.refused(NO_OBJECTIVE));
        }
        CompletableFuture<McpChats.Reply<String>> reply = new CompletableFuture<>();
        McpChats.Reply<String> none =
                McpChats.Reply.refused("There is no report \"" + id + "\"; objective_get lists them.");
        if (o.artifact(id).isEmpty()) {
            reply.complete(none);
            return reply;
        }
        call(
                s -> artifactText(s, o.id(), id),
                text -> reply.complete(text.isBlank() ? none : McpChats.Reply.ok(text)),
                () -> reply.complete(none));
        return reply;
    }

    @Override
    public CompletableFuture<McpChats.Reply<McpChats.ObjectiveView>> assign(
            String chatId, List<McpChats.AssignAsk> asked) {
        CompletableFuture<McpChats.Reply<McpChats.ObjectiveView>> reply = new CompletableFuture<>();
        Objective o = openFor(chatId);
        if (o == null) {
            reply.complete(McpChats.Reply.refused(NO_OBJECTIVE));
            return reply;
        }
        if (roleOf(o, chatId) != Role.Kind.COORDINATOR) {
            reply.complete(McpChats.Reply.refused(assignRefusal("notCoordinator")));
            return reply;
        }
        List<ObjectiveCommand.AssignSteps.Assignment> steps = new ArrayList<>();
        for (McpChats.AssignAsk a : asked) {
            String owner = o.ownerNamed(a.owner()).orElse(null);
            if (owner == null || owner.equals(chatId)) {
                reply.complete(McpChats.Reply.refused("objective_assign: a step cannot be given to \"" + a.owner()
                        + "\"; an 'owner' is one of: "
                        + String.join(
                                ", ",
                                ownerNames(o).stream()
                                        .filter(n -> !n.equals(o.ownerName(chatId)))
                                        .toList())
                        + "."));
                return reply;
            }
            steps.add(new ObjectiveCommand.AssignSteps.Assignment(a.step(), owner, a.files()));
        }
        long now = clock.getAsLong();
        call(
                s -> s.apply(o.id(), new ObjectiveCommand.AssignSteps(chatId, steps), now),
                result -> {
                    if (result instanceof ObjectiveTransitions.Refused refused) {
                        reply.complete(McpChats.Reply.refused(assignRefusal(refused.reason())));
                    } else if (result instanceof ObjectiveTransitions.Changed changed) {
                        reply.complete(McpChats.Reply.ok(view(changed.objective())));
                        changed.events().stream()
                                .filter(e -> e.kind() == ObjectiveEvent.Kind.ASSIGNED)
                                .map(e -> changed.objective()
                                        .plan()
                                        .step(e.detail().split("=", 2)[0]))
                                .forEach(step ->
                                        step.filter(x -> !x.owner().isEmpty()).ifPresent(x -> briefDue.add(x.owner())));
                        roles.assigned(changed.objective(), changed.events());
                    } else {
                        reply.complete(McpChats.Reply.ok(view(o)));
                    }
                },
                () -> reply.complete(McpChats.Reply.refused("Editora could not keep the assignments.")));
        return reply;
    }

    /** A refused assignment's reason, in the words its agent reads (C8). */
    static String assignRefusal(String reason) {
        return switch (reason) {
            case "notCoordinator" ->
                "Only the objective's coordinator gives its steps out; say who should do what to the lead.";
            case "noSteps" -> "objective_assign requires at least one step.";
            case "unknownStep" ->
                "objective_assign: the plan has no such step, or the developer cancelled it; objective_get lists the"
                        + " steps. Nothing was kept.";
            case "unknownRole" -> "objective_assign: one of the roles is gone; objective_get lists them.";
            case "stepDone" -> "objective_assign: one of the steps is done; leave it out. Nothing was kept.";
            case "ended" -> "The objective has ended: its plan is kept as it was.";
            default -> "Refused (" + reason + ").";
        };
    }

    /** Shows role run {@code id}: its chat, opened when it is closed. */
    void showRun(String id) {
        host.showRun(id);
    }

    /** Shows what role run {@code id} changed (C8): its chat, the Diff pane beside it. */
    void showRoleChanges(String id) {
        if (host.showRun(id)) {
            host.showPane(AdeObjectiveWorkspace.View.CHANGES.pane);
        }
    }

    /** Asks for {@code o}'s budget and sets it. FX thread. */
    void editBudget(Objective o) {
        askBudget
                .apply(o.budget())
                .ifPresent(v ->
                        send(o, new ObjectiveCommand.SetBudget((int) Math.round(v[0]), (int) Math.round(v[1]), v[2])));
    }

    /** The developer's limits for {@code now}'s budget: turns, minutes and cost, blank or 0 for none. */
    private Optional<double[]> budgetDialog(Budget now) {
        return budgetDialog(host.window(), now);
    }

    /** As {@link #budgetDialog(Budget)}, over {@code owner} (C3: the composer's Budget chip too). */
    static Optional<double[]> budgetDialog(javafx.stage.@Nullable Window owner, Budget now) {
        Dialog<ButtonType> dialog = Dialogs.styled(new Dialog<>());
        dialog.setTitle(tr("ade.objective.budget.title"));
        dialog.setHeaderText(tr("ade.objective.budget.header"));
        if (owner != null) {
            dialog.initOwner(owner);
        }
        TextField turns = new TextField(now.maxTurns() == 0 ? "" : Integer.toString(now.maxTurns()));
        TextField minutes = new TextField(now.maxMinutes() == 0 ? "" : Integer.toString(now.maxMinutes()));
        TextField cost =
                new TextField(now.maxCost() == 0 ? "" : String.format(java.util.Locale.ROOT, "%.2f", now.maxCost()));
        GridPane grid = new GridPane();
        grid.setHgap(UiZoom.px(10));
        grid.setVgap(UiZoom.px(8));
        int row = 0;
        for (var pair : List.of(
                Map.entry(tr("ade.objective.budget.turns"), turns),
                Map.entry(tr("ade.objective.budget.minutes"), minutes),
                Map.entry(tr("ade.objective.budget.cost"), cost))) {
            Label label = new Label(pair.getKey());
            label.setLabelFor(pair.getValue());
            pair.getValue().setPromptText(tr("ade.objective.budget.none"));
            pair.getValue().setAccessibleText(pair.getKey());
            grid.addRow(row++, label, pair.getValue());
        }
        Label note = new Label(tr("ade.objective.budget.note"));
        note.setWrapText(true);
        note.setMaxWidth(UiZoom.px(380));
        grid.add(note, 0, row, 2, 1);
        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        javafx.scene.Node ok = dialog.getDialogPane().lookupButton(ButtonType.OK);
        Runnable check = () -> ok.setDisable(limit(turns.getText(), Budget.MOST_TURNS) == null
                || limit(minutes.getText(), Budget.MOST_MINUTES) == null
                || limit(cost.getText(), Budget.MOST_COST) == null);
        for (TextField f : List.of(turns, minutes, cost)) {
            f.textProperty().addListener((obs, was, text) -> check.run());
        }
        check.run();
        Platform.runLater(turns::requestFocus);
        return Dialogs.showAndWait(dialog).filter(b -> b == ButtonType.OK).map(b -> new double[] {
            java.util.Objects.requireNonNull(limit(turns.getText(), Budget.MOST_TURNS)),
            java.util.Objects.requireNonNull(limit(minutes.getText(), Budget.MOST_MINUTES)),
            java.util.Objects.requireNonNull(limit(cost.getText(), Budget.MOST_COST))
        });
    }

    /** {@code text} as a limit, blank for 0; null when it is no number from 0 to {@code most}. */
    static @Nullable Double limit(String text, double most) {
        String t = text.strip().replace(',', '.');
        if (t.startsWith("$")) {
            t = t.substring(1).strip();
        }
        if (t.isEmpty()) {
            return 0.0;
        }
        try {
            double v = Double.parseDouble(t);
            return Double.isFinite(v) && v >= 0 && v <= most ? v : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Stops the running turns of each open objective whose budget was just spent, once until it is raised, and times
     * the next minute limit. FX thread.
     */
    private void budgetChanged() {
        for (Objective o : openObjectives()) {
            String over = o.budget().overrun();
            if (over == null) {
                budgetStopped.remove(o.id());
                continue;
            }
            if (budgetStopped.add(o.id())) {
                List<String> running = runningTurns(o);
                running.forEach(host::stopTurn);
                if (!running.isEmpty()) {
                    host.echo().say(tr("ade.objective.budget.stopped", limitName(over)));
                }
            }
        }
        rescheduleBudget();
    }

    /** {@code o}'s runs whose turn runs now, as their transcripts said. */
    List<String> runningTurns(Objective o) {
        List<String> out = new ArrayList<>();
        for (String id : o.runIds()) {
            if (turnStarted.containsKey(id)) {
                out.add(id);
            }
        }
        pendingRoles.forEach((id, p) -> {
            if (p.objectiveId().equals(o.id()) && turnStarted.containsKey(id) && !out.contains(id)) {
                out.add(id);
            }
        });
        return out;
    }

    /** Times the next minute limit a running turn could spend; none while no turn of such an objective runs. */
    private void rescheduleBudget() {
        javafx.animation.PauseTransition was = budgetTimer;
        if (was != null) {
            was.stop();
            budgetTimer = null;
        }
        if (disposed) {
            return;
        }
        long now = clock.getAsLong();
        long soonest = Long.MAX_VALUE;
        for (Objective o : openObjectives()) {
            Budget b = o.budget();
            List<String> running = runningTurns(o);
            if (b.maxMinutes() == 0 || b.overrun() != null || running.isEmpty()) {
                continue;
            }
            long left = b.maxMinutes() * 60_000L - liveWorked(b, running, now);
            soonest = Math.min(soonest, Math.max(0, left / running.size()));
        }
        if (soonest == Long.MAX_VALUE) {
            return;
        }
        javafx.animation.PauseTransition timer = new javafx.animation.PauseTransition(
                javafx.util.Duration.millis((double) (Math.min(soonest, 3_600_000L) + 50)));
        timer.setOnFinished(e -> budgetTick());
        budgetTimer = timer;
        timer.play();
    }

    /** What {@code b}'s runs worked, with the turns {@code running} have run so far. */
    private long liveWorked(Budget b, List<String> running, long now) {
        long live = b.workedMs();
        for (String id : running) {
            live += Math.max(0, now - turnStarted.getOrDefault(id, now));
        }
        return live;
    }

    /** Whether the minute timer is set (tests). */
    boolean budgetTimed() {
        return budgetTimer != null;
    }

    /**
     * The minute timer fired: each objective whose running turns have spent its minutes is told what they worked so
     * far, which spends it, and its runs are then stopped ({@link #budgetChanged}). FX thread; tests call it.
     */
    void budgetTick() {
        budgetTimer = null;
        long now = clock.getAsLong();
        for (Objective o : openObjectives()) {
            Budget b = o.budget();
            List<String> running = runningTurns(o);
            if (b.maxMinutes() == 0 || b.overrun() != null || running.isEmpty() || !all.contains(o)) {
                continue;
            }
            if (b.overrun(liveWorked(b, running, now)) == null) {
                continue;
            }
            String id = o.id();
            for (String run : running) {
                long ms = Math.max(0, now - turnStarted.getOrDefault(run, now));
                turnStarted.put(run, now); // its turn's end counts only what is after this
                stores.run(s -> s.apply(id, new ObjectiveCommand.Spend(run, 0, ms, null), now));
            }
        }
        rescheduleBudget();
    }

    /** Registers the objective commands; they act on the chat the focused side shows. */
    void register(CommandRegistry registry) {
        registry.register(Command.of(MAKE, this::make));
        registry.register(Command.of(EDIT, () -> withShown(this::edit)));
        registry.register(Command.of(ACCEPT, () -> withShown(this::accept)));
        registry.register(Command.of(CANCEL, () -> withShown(o -> send(o, new ObjectiveCommand.Cancel()))));
        registry.register(Command.of(GIVE_UP, () -> withShown(o -> send(o, new ObjectiveCommand.GiveUp()))));
        registry.register(Command.of(MISSION_CONTROL, host::missionControl));
        registry.register(Command.of(PAUSE, () -> withShown(this::pause)));
        registry.register(Command.of(RESUME, () -> withShown(this::resume)));
        registry.register(Command.of(TAKE_OVER, () -> withShown(takeOver::take)));
        registry.register(Command.of(HYBRID, this::hybridOfShown));
        registry.register(Command.of(HAND_OFF, () -> withShown(o -> open(o.id(), Focus.HAND_OFF, ""))));
        registry.register(Command.of(ATTEMPT, () -> withShown(o -> open(o.id(), Focus.ATTEMPT, ""))));
        registry.register(Command.of(ARTIFACTS, () -> withShown(this::showArtifacts)));
        registry.register(Command.of(REVIEW, () -> withShown(o -> open(o.id(), Focus.REVIEW, ""))));
        registry.register(Command.of(
                ACCEPT_COMMIT, () -> withShown(o -> integrate(o, ObjectiveCommand.Integration.COMMIT))));
        registry.register(Command.of(PIN_FILE, () -> markSelected(com.editora.objective.ObjectiveContext.Mark.PINNED)));
        registry.register(
                Command.of(LEAVE_OUT_FILE, () -> markSelected(com.editora.objective.ObjectiveContext.Mark.LEFT_OUT)));
        registry.register(Command.of(ACCEPT_PR, () -> withShown(o -> integrate(o, ObjectiveCommand.Integration.PR))));
        for (AdeObjectiveWorkspace.View v : AdeObjectiveWorkspace.View.values()) {
            registry.register(Command.of(v.command(), () -> withShown(o -> showView(o, v))));
        }
    }

    /** The commands, for the Session menu. */
    static List<String> menuRows() {
        return List.of(
                MISSION_CONTROL,
                MAKE,
                EDIT,
                PAUSE,
                RESUME,
                TAKE_OVER,
                HYBRID,
                HAND_OFF,
                ATTEMPT,
                ARTIFACTS,
                REVIEW,
                ACCEPT,
                ACCEPT_COMMIT,
                ACCEPT_PR,
                CANCEL,
                GIVE_UP);
    }

    private void withShown(Consumer<Objective> action) {
        String shown = host.shownId();
        Objective o = shown == null ? null : openFor(shown);
        if (o == null) {
            host.echo().say(tr("ade.objective.none"));
            return;
        }
        action.accept(o);
    }

    /** Make Objective: the shown chat becomes an objective's first run. */
    void make() {
        String shown = host.shownId();
        SessionRecord record = shown == null ? null : host.record(shown).orElse(null);
        if (shown == null || record == null) {
            host.echo().say(tr("ade.objective.noSession"));
            return;
        }
        if (store == null) {
            host.echo().say(tr("ade.objective.notReady"));
            return;
        }
        if (openFor(shown) != null) {
            host.echo().say(tr("ade.objective.already"));
            return;
        }
        Draft draft = ask.apply(new Draft(record.title(), List.of()), true).orElse(null);
        if (draft == null || draft.outcome().isBlank() || noPlanMode(shown, draft)) {
            return;
        }
        long now = clock.getAsLong();
        call(s -> s.create(null, record.projectFolder(), draft.spec(), shown, now), made -> {
            briefDue.add(made.id());
            openCard(made.id());
            host.echo().say(tr("ade.objective.made"));
            host.changed();
        });
    }

    /** Edit Objective: revises the outcome and criteria; the agent gets the new brief with the next prompt. */
    void edit(Objective o) {
        List<String> texts = o.criteria().stream().map(Criterion::text).toList();
        Draft draft = ask.apply(
                        new Draft(
                                o.outcome(), texts, o.constraints(), o.policy().autonomy()),
                        false)
                .orElse(null);
        if (draft == null || o.runIds().stream().anyMatch(id -> noPlanMode(id, draft))) {
            return;
        }
        long now = clock.getAsLong();
        call(s -> s.apply(o.id(), new ObjectiveCommand.Revise(draft.spec()), now), result -> {
            if (result instanceof ObjectiveTransitions.Changed) {
                briefDue.add(o.id());
            }
            said(result);
        });
    }

    /**
     * Whether {@code draft} is plan only for chat {@code id}, whose agent has no plan mode to hold it in: said, and
     * refused, since nothing would keep that agent from editing.
     */
    private boolean noPlanMode(String id, Draft draft) {
        if (draft.autonomy() == ObjectivePolicy.Autonomy.PLAN_ONLY && Boolean.FALSE.equals(host.hasPlanMode(id))) {
            host.echo().error(tr("ade.objective.refused.noPlanMode"));
            return true;
        }
        return false;
    }

    /**
     * Pause (C2): {@code o} is pausing, and its running turns are stopped; it is paused once they end. Refused when no
     * run works or asks.
     */
    void pause(Objective o) {
        if (o.state() == ObjectiveState.PAUSING || o.state() == ObjectiveState.PAUSED) {
            return;
        }
        if (!ObjectiveTransitions.busy(o)) {
            host.echo().say(tr("ade.objective.refused.notNow"));
            return;
        }
        List<String> running = runningTurns(o);
        send(o, new ObjectiveCommand.Pause(!running.isEmpty()));
        running.forEach(host::stopTurn);
    }

    /**
     * Stop was pressed on chat {@code chatId} (C2): the objective it leads is pausing until its turn ends. Its roles'
     * runs stop alone.
     */
    @Override
    public void stopping(String chatId) {
        Objective o = openFor(chatId);
        if (o != null
                && ObjectiveTransitions.busy(o)
                && o.state() != ObjectiveState.PAUSING
                && ObjectiveAttention.leadRun(o).equals(chatId)) {
            send(o, new ObjectiveCommand.Pause());
        }
    }

    /**
     * Sends {@code text} to {@code o}'s lead, after its running turn when one runs (C12: the Hybrid strip). False when
     * it did not go, which is said.
     */
    boolean steer(Objective o, String text) {
        String lead = ObjectiveAttention.leadRun(o);
        String why = lead.isEmpty() ? tr("ade.mission.noRun", o.outcome()) : holds(lead);
        if (why == null && !host.prompt(lead, text)) {
            why = tr("ade.mission.noRun", o.outcome());
        }
        takeOver.say(o, why == null ? tr("ade.hybrid.sent") : why, why != null);
        return why == null;
    }

    /** Resume (C2): a paused objective's lead is asked to go on; one taken over is given back first (C12). */
    void resume(Objective o) {
        if (o.handover().on()) {
            takeOver.giveBack(o);
            return;
        }
        if (o.state() != ObjectiveState.PAUSED) {
            takeOver.say(o, tr("ade.objective.resume.notPaused"), false);
            return;
        }
        if (o.budget().overrun() != null) {
            takeOver.say(o, tr("ade.objective.resume.budget"), false);
            return;
        }
        if (Objective.Reasons.DECISION_EXPIRED.equals(o.stateReason())) { // C6: an answer resumes it, nothing else
            host.echo().say(tr("ade.objective.resume.decision"));
            host.focusCard(Focus.DECISION, o.holdingDecisions().getFirst().id());
            return;
        }
        String lead = ObjectiveAttention.leadRun(o);
        if (lead.isEmpty() || !host.prompt(lead, tr("ade.objective.resume.prompt"))) {
            host.echo().say(tr("ade.mission.noRun", o.outcome()));
        }
    }

    /**
     * Accept and Commit or Accept and Open PR (C2): {@code o} is accepted as {@link #accept} does, then integrating
     * while the commit or the pull request is made; completed once it exists, back to review when the commit is not
     * made.
     */
    void integrate(Objective o, ObjectiveCommand.Integration how) {
        if (ObjectiveTransitions.busy(o)) {
            host.echo().error(tr("ade.objective.refused.busy"));
            return;
        }
        readFiles(o, () -> {
            Objective now =
                    all.stream().filter(x -> x.id().equals(o.id())).findFirst().orElse(o);
            if (now.state().terminal() || !withoutUnmerged(now)) {
                return;
            }
            boolean override = false;
            if (!now.allMet()) {
                if (!Boolean.TRUE.equals(confirmUnmet.apply(now))) {
                    return;
                }
                override = true;
            }
            long at = clock.getAsLong();
            ObjectiveCommand integrate = new ObjectiveCommand.Integrate(how, override);
            call(s -> s.apply(now.id(), integrate, at), result -> {
                if (!(result instanceof ObjectiveTransitions.Changed)) {
                    said(result);
                    return;
                }
                String lead = ObjectiveAttention.leadRun(now);
                if (how == ObjectiveCommand.Integration.PR) {
                    host.openPr(lead); // the catalog's PR number completes it (reconcile)
                } else {
                    host.commit(
                            lead,
                            made -> send(
                                    now,
                                    made ? new ObjectiveCommand.Integrated() : new ObjectiveCommand.StopIntegrating()));
                }
            });
        });
    }

    /**
     * Accept: with every criterion met at once; else only after the developer says so, recorded as such. The files of
     * its evidence are read first: a test criterion met at files that changed since is stale, not met.
     */
    void accept(Objective o) {
        if (ObjectiveTransitions.busy(o)) {
            host.echo().error(tr("ade.objective.refused.busy"));
            return;
        }
        readFiles(o, () -> {
            Objective now =
                    all.stream().filter(x -> x.id().equals(o.id())).findFirst().orElse(o);
            acceptAsIs(now);
        });
    }

    /**
     * Whether {@code o} may be accepted although a role changed files that are not merged (C8): they would not be part
     * of what is accepted. True when there are none.
     */
    private boolean withoutUnmerged(Objective o) {
        java.util.TreeSet<String> files = new java.util.TreeSet<>();
        o.roles().forEach(r -> files.addAll(o.unmerged(r.runId())));
        return files.isEmpty()
                || Confirm.ask(
                        host.window(),
                        tr("ade.objective.acceptUnmerged.title"),
                        tr("ade.objective.acceptUnmerged.message", files.size(), AdeWaysBack.named(List.copyOf(files))),
                        tr("ade.objective.acceptUnmerged.action"));
    }

    /** Accept {@code o} as it stands. */
    private void acceptAsIs(Objective o) {
        if (o.state().terminal() || !withoutUnmerged(o)) {
            return;
        }
        boolean override = false;
        if (!o.allMet()) {
            if (!Boolean.TRUE.equals(confirmUnmet.apply(o))) {
                return;
            }
            override = true;
        }
        send(o, new ObjectiveCommand.Accept(override));
    }

    /** Sets how criterion {@code criterionId} of objective {@code o} is checked: by hand, or by evidence (O4, C4). */
    void setCheck(Objective o, String criterionId, Criterion.Kind kind, String check) {
        send(o, new ObjectiveCommand.SetCheck(criterionId, kind, check));
    }

    /** Marks criterion {@code criterionId} of objective {@code o} met or not checked. */
    void setCriterion(Objective o, String criterionId, boolean met) {
        send(
                o,
                new ObjectiveCommand.SetCriterion(
                        criterionId, met ? Criterion.Status.MET : Criterion.Status.UNVERIFIED));
    }

    /** Sends the developer's {@code command}; a refusal is said in the echo area. */
    void send(Objective o, ObjectiveCommand command) {
        long now = clock.getAsLong();
        call(s -> s.apply(o.id(), command, now), this::said);
    }

    /** Applies {@code command} to {@code o}; {@code then} has the result, {@code failed} runs when it was not (C12). */
    void change(Objective o, ObjectiveCommand command, Consumer<ObjectiveTransitions.Result> then, Runnable failed) {
        long now = clock.getAsLong();
        call(s -> s.apply(o.id(), command, now), then, failed);
    }

    void said(ObjectiveTransitions.Result result) {
        if (result instanceof ObjectiveTransitions.Refused refused) {
            host.echo().error(tr("ade.objective.refused." + refused.reason()));
        }
    }

    /** Runs {@code task} on the store's chain and gives its result to {@code then} on the FX thread. */
    private <T> void call(Function<ObjectiveStore, T> task, Consumer<T> then) {
        call(task, then, () -> {});
    }

    /** As {@link #call(Function, Consumer)}; {@code failed} runs on the FX thread when the task failed. */
    private <T> void call(Function<ObjectiveStore, T> task, Consumer<T> then, Runnable failed) {
        CompletableFuture<T> result = new CompletableFuture<>();
        stores.run(s -> {
                    try {
                        result.complete(task.apply(s));
                    } catch (RuntimeException e) {
                        result.completeExceptionally(e);
                        throw e;
                    }
                })
                .exceptionally(failure -> null);
        result.whenComplete((value, failure) -> Platform.runLater(() -> {
            if (disposed) {
                return;
            }
            if (failure != null) {
                LOG.log(Level.WARNING, "An objective change failed", failure);
                host.echo().error(tr("ade.objective.failed"));
                failed.run();
                return;
            }
            then.accept(value);
        }));
    }

    void dispose() {
        disposed = true;
        for (AdeCheckRunner.Going going : checksGoing.values()) {
            Thread.ofVirtual().name("ade-check-stop").start(going::stop);
        }
        recorder.dispose();
        Runnable stop = unobserve;
        unobserve = null;
        if (stop != null) {
            stop.run();
        }
    }

    private Optional<Draft> askDialog(Draft draft, boolean making) {
        Dialog<Draft> dialog = Dialogs.styled(new Dialog<>());
        Window w = host.window();
        if (w != null) {
            dialog.initOwner(w);
        }
        dialog.setTitle(tr(making ? "ade.objective.dialog.makeTitle" : "ade.objective.dialog.editTitle"));
        dialog.setHeaderText(null);
        TextField outcome = new TextField(draft.outcome());
        outcome.setPrefColumnCount(48);
        outcome.setAccessibleText(tr("ade.objective.dialog.outcome"));
        TextArea criteria = new TextArea(String.join("\n", draft.criteria()));
        criteria.setPrefRowCount(6);
        criteria.setWrapText(true);
        criteria.setAccessibleText(tr("ade.objective.dialog.criteria"));
        TextField constraints = new TextField(draft.constraints());
        constraints.setAccessibleText(tr("ade.objective.dialog.constraints"));
        ComboBox<ObjectivePolicy.Autonomy> autonomy = autonomyBox(draft.autonomy());
        TextInputKeymap.install(outcome, host.keymap());
        TextInputKeymap.install(criteria, host.keymap());
        TextInputKeymap.install(constraints, host.keymap());
        GridPane grid = UiZoom.gaps(Dialogs.labelColumn(new GridPane()), 8, 8);
        grid.add(new Label(tr("ade.objective.dialog.outcome")), 0, 0);
        grid.add(outcome, 1, 0);
        grid.add(new Label(tr("ade.objective.dialog.criteria")), 0, 1);
        grid.add(criteria, 1, 1);
        grid.add(new Label(tr("ade.objective.dialog.constraints")), 0, 2);
        grid.add(constraints, 1, 2);
        grid.add(new Label(tr("ade.objective.dialog.autonomy")), 0, 3);
        grid.add(autonomy, 1, 3);
        GridPane.setHgrow(outcome, Priority.ALWAYS);
        GridPane.setHgrow(criteria, Priority.ALWAYS);
        GridPane.setHgrow(constraints, Priority.ALWAYS);
        dialog.getDialogPane().setContent(grid);
        ButtonType go = Dialogs.action(tr(making ? "ade.objective.dialog.make" : "ade.objective.dialog.save"));
        dialog.getDialogPane().getButtonTypes().setAll(go, Dialogs.cancel());
        dialog.getDialogPane()
                .lookupButton(go)
                .disableProperty()
                .bind(outcome.textProperty().isEmpty());
        dialog.setResultConverter(b -> b == go
                ? new Draft(
                        outcome.getText().strip(),
                        List.of(criteria.getText().split("\\R")),
                        constraints.getText().strip(),
                        autonomy.getValue())
                : null);
        dialog.setOnShown(e -> outcome.requestFocus());
        return Dialogs.showAndWait(dialog);
    }

    /** A box of the three autonomies by name, {@code value} chosen. */
    static ComboBox<ObjectivePolicy.Autonomy> autonomyBox(ObjectivePolicy.Autonomy value) {
        ComboBox<ObjectivePolicy.Autonomy> box =
                new ComboBox<>(javafx.collections.FXCollections.observableArrayList(ObjectivePolicy.Autonomy.values()));
        box.setValue(value);
        box.setMaxWidth(Double.MAX_VALUE);
        box.setAccessibleText(tr("ade.objective.dialog.autonomy"));
        box.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(ObjectivePolicy.@Nullable Autonomy a) {
                return a == null ? "" : autonomyName(a);
            }

            @Override
            public ObjectivePolicy.Autonomy fromString(String text) {
                return value;
            }
        });
        return box;
    }

    /** {@code autonomy}'s name, as the composer, the dialogs and the card say it. */
    static String autonomyName(ObjectivePolicy.Autonomy autonomy) {
        return tr(autonomyKey(autonomy));
    }

    /** The catalog key of {@code autonomy}'s name. */
    static String autonomyKey(ObjectivePolicy.Autonomy autonomy) {
        return switch (autonomy) {
            case PLAN_ONLY -> "ade.objective.autonomy.planOnly";
            case COLLABORATIVE -> "ade.objective.autonomy.collaborative";
            case AUTONOMOUS -> "ade.objective.autonomy.autonomous";
        };
    }

    /** What {@code autonomy} does, for a tooltip. */
    static String autonomyHint(ObjectivePolicy.Autonomy autonomy) {
        return tr(autonomyKey(autonomy) + ".hint");
    }

    private Boolean confirmUnmetDialog(Objective o) {
        int unmet = o.criteria().size() - o.metCount();
        return Confirm.ask(
                host.window(),
                tr("ade.objective.acceptUnmet.title"),
                tr("ade.objective.acceptUnmet.message", unmet, o.criteria().size()),
                tr("ade.objective.acceptUnmet.action"));
    }
}
