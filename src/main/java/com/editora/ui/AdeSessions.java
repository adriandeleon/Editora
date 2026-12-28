package com.editora.ui;

import java.nio.file.Path;
import java.time.Instant;
import java.time.InstantSource;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.logging.Logger;

import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.AcpJson;
import com.editora.claudecli.ClaudePlanUsage;
import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import com.editora.command.KeymapManager;
import com.editora.config.Settings;
import com.editora.config.SharedConfig;
import com.editora.session.AttentionStats;
import com.editora.session.ChatHistory;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionCatalogs;
import com.editora.session.SessionExtras;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.session.TranscriptView;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The agent chats of one ADE window (docs/ade-sessions.md): the sessions sidebar over the {@link SessionCatalog},
 * and the middle column — the open chat's {@link AdeTranscript} over its {@link AdeComposer}, or the empty state.
 *
 * <p>A chat the ADE starts or resumes runs here, as an {@link AgentSession} in an {@link AdeChatPlace}: no IDE window
 * is needed. A chat an IDE window's AI Agent panel runs live is shown from that window's own session instead, so the
 * two windows show one chat and one agent runs it; a prompt sent from either goes to that agent. Every chat's state —
 * working, waiting on you, done, failed, unread — is kept in the catalog, which the sidebar lists.
 *
 * <p>The catalog is opened, and every change to it written, off the FX thread. FX thread otherwise.
 */
final class AdeSessions implements AdeWindow.Content, AdeChatOwner.Events {

    private static final Logger LOG = Logger.getLogger(AdeSessions.class.getName());

    /** Command ids of the window's session commands; titles are {@code command.<id>}. */
    static final String NEW_SESSION = "agent.newSession";
    /**
     * The New session dialog, the full keyboard form (P5): New Session itself shows the start screen. No default chord;
     * the Session menu, the palette and the start screen's More options….
     */
    static final String NEW_SESSION_DIALOG = "ade.newSessionDialog";
    /** New Side Session on the chat shown (docs/ade-side-sessions.md, "Starting a side session"); no default chord. */
    static final String NEW_SIDE_SESSION = "ade.newSideSession";

    static final String FOCUS_CHAT = "agent.focusChat";
    static final String PREVIOUS_CHAT = "agent.previousChat";
    static final String NEXT_CHAT = "agent.nextChat";
    static final String STOP = "agent.stop";
    static final String OPEN_SESSION = "ade.openSession";
    static final String RENAME_SESSION = "ade.renameSession";
    static final String ARCHIVE_SESSION = "ade.archiveSession";
    static final String TOGGLE_PIN = "ade.togglePin";
    static final String TOGGLE_UNREAD = "ade.toggleUnread";
    /** Marks the selected session done, or not done again (G11 of docs/ade-ccd-gaps-2026-12-11.md); no default chord. */
    static final String TOGGLE_DONE = "ade.toggleDone";
    /** The sidebar's Hide done switch (G11); in the palette, no default chord. */
    static final String TOGGLE_HIDE_DONE = "ade.toggleHideDone";
    /** Shows the selected session on the split view's other side, opening the split (G11); no default chord. */
    static final String OPEN_BESIDE = "ade.openBeside";
    /** Clean Up Worktrees…: the agent worktrees Editora made, to remove (G15); no default chord. */
    static final String CLEANUP_WORKTREES = "ade.cleanupWorktrees";

    static final String DELETE_SESSION = "ade.deleteSession";
    static final String SHOW_ARCHIVED = "ade.showArchived";
    /** Goes to the next session waiting on you (UX item 2). */
    static final String NEXT_WAITING = "ade.nextWaiting";
    /** {@code ade.goToSession1} … {@code 9}: the Nth session in the list (UX item 16). */
    static final String GO_TO_SESSION = "ade.goToSession";
    /** How many {@link #GO_TO_SESSION} commands there are. */
    static final int GO_TO_COUNT = 9;
    /** New session in the project or folder of the sidebar's row (docs/ade-projects.md); no default chord. */
    static final String NEW_SESSION_HERE = "ade.newSessionHere";
    /** Opens the project or folder of the sidebar's row in an IDE window. */
    static final String OPEN_GROUP_IN_IDE = "ade.openGroupInIde";
    /** Folds or unfolds the sidebar's selected heading. */
    static final String TOGGLE_GROUP = "ade.toggleGroup";
    /** Adds the selected Other folders heading's folder to the IDE's projects (decision 2 of docs/ade-projects.md). */
    static final String ADD_AS_PROJECT = "ade.addAsProject";
    /** New Project…: a project made from the ADE, a session then started in it ({@link AdeNewProject}). */
    static final String NEW_PROJECT = "ade.newProject";
    /** Opens or closes the split view: two chats side by side (docs/ade-sessions.md); Ctrl+Alt+\ by default. */
    static final String TOGGLE_SPLIT = "ade.toggleSplit";

    /** Opens the focused side's context popover: how full the context is and what fills it ({@link AdeContextPopover}). */
    static final String CONTEXT_USAGE = "ade.contextUsage";
    /** Rewind to here, for the prompt picked (docs/ade-transcript.md); no default chord. */
    static final String REWIND = "ade.rewind";

    /** Send during turn on the shown session's first queued prompt (G4): the palette's way to the row's button. */
    static final String SEND_DURING_TURN = "ade.sendDuringTurn";

    /** Search Sessions: words found in every chat's transcript log (ADE review 2026-12-10, U16). */
    static final String SEARCH_SESSIONS = "ade.searchSessions";

    /** Find in the shown transcript, the IDE's find bar (ADE review 2026-12-10, U16). */
    static final String FIND_IN_TRANSCRIPT = "ade.transcript.find";

    /**
     * Previous Prompt and Next Prompt (docs/ade-history.md, "Going to a prompt"): the transcript shown, a closed
     * session's included, scrolls to the prompt card before or after where it is, as Ctrl+Shift+↑ and ↓ do in it.
     */
    static final String PREVIOUS_PROMPT = "ade.transcript.previousPrompt";

    static final String NEXT_PROMPT = "ade.transcript.nextPrompt";
    /**
     * The shown transcript's next view, Normal → Every step → Summary (docs/ade-transcript.md, "How much shows"), for
     * the palette; the Session menu's View rows pick one.
     */
    static final String TRANSCRIPT_VIEW = "ade.transcript.view";
    /** The View rows: the shown transcript as always, every tool call open, or tool runs folded to "N steps". */
    static final String VIEW_NORMAL = "ade.transcript.viewNormal";

    static final String VIEW_EVERY_STEP = "ade.transcript.viewEveryStep";
    static final String VIEW_SUMMARY = "ade.transcript.viewSummary";
    /** Export Transcript…: the shown session as Markdown, saved where the user picks (docs/ade-transcript.md). */
    static final String EXPORT_TRANSCRIPT = "ade.exportTranscript";
    /** Copy as Markdown: the shown session's transcript as Markdown, on the clipboard. */
    static final String COPY_TRANSCRIPT_MARKDOWN = "ade.copyTranscriptMarkdown";

    /**
     * Opens the newest picture of the session shown (a tool's screenshot, a prompt's attachment) in the image viewer
     * (docs/ade-transcript.md, "Images"): the keyboard's way to a picture, besides Tab to its thumbnail. Palette only.
     */
    static final String OPEN_LATEST_IMAGE = "ade.transcript.openLatestImage";
    /** Open PR for the shown chat (docs/ade-side-panes.md, "Open PR"). */
    static final String OPEN_PR = "ade.openPr";
    /** Fix checks: drafts a prompt about the shown chat's failing checks in the composer, never sending it. */
    static final String FIX_CHECKS = "ade.pr.fixChecks";
    /** Reads the shown chat's branch and pull request again. */
    static final String REFRESH_PR = "ade.pr.refresh";
    /** Auto-fix for the shown chat's pull request, on or off (docs/ade-autofix.md). No default chord. */
    static final String AUTOFIX_TOGGLE = "ade.autofix.toggle";
    /** Fix anyway (D7): the shown chat's uncommitted changes do not hold Auto-fix's next turn. No default chord. */
    static final String AUTOFIX_FIX_ANYWAY = "ade.autofix.fixAnyway";
    /** Turn off Auto-fix for every chat ("stop everything"). No default chord. */
    static final String AUTOFIX_TURN_OFF_ALL = "ade.autofix.turnOffAll";

    // The task list's and the wrap-up card's buttons, as commands (KBD-01; docs/ade-transcript.md, "Keyboard and
    // access"). No default chords. Each acts only while its card shows, and its menu row and palette line say why not.
    /** Implement, on the plan that waits. */
    static final String IMPLEMENT_PLAN = "ade.plan.implement";
    /** Approve only, on the plan that waits. */
    static final String APPROVE_PLAN = "ade.plan.approveOnly";
    /** Reject, on the plan that waits: the comment field shows, focused. */
    static final String REJECT_PLAN = "ade.plan.reject";
    /** Open plan, on the plan that waits. */
    static final String OPEN_PLAN = "ade.plan.open";
    /** The wrap-up card's Review: the Diff pane on the last turn. */
    static final String REVIEW_TURN = "ade.turn.review";
    /** The wrap-up card's Undo: the last turn's files put back, after asking. */
    static final String UNDO_TURN = "ade.turn.undo";
    /** A failed turn's Retry. */
    static final String RETRY_TURN = "ade.turn.retry";
    /** The wrap-up card's first button, whatever it offers (the agent's own, AdeRecapAsker). */
    static final String RECAP_FIRST = "ade.recap.first";
    /** The wrap-up card's second button. */
    static final String RECAP_SECOND = "ade.recap.second";
    /** The recap's Ask the Agent to verify (H6): drafts a message asking the agent to run its checks, unsent. */
    static final String ASK_TO_VERIFY = "ade.turn.askToVerify";

    /** Test seam: builds the window's {@link AdePrHost} instead of the app's (a fake forge). */
    static @Nullable Function<WindowManager, AdePrHost> prHostForTest;
    /** The composer's Send, a command as the IDE's agent panel's is (KBD-01). */
    static final String SEND = "agent.send";

    /** The session header's Review: the Diff pane on the shown chat (docs/ade-sessions.md, "The session header"). */
    static final String SESSION_REVIEW = "ade.session.review";
    /** The header's branch: the shown chat's folder (its worktree, else its project) in an IDE window. */
    static final String SESSION_OPEN_IN_IDE = "ade.session.openInIde";

    /** The session header's Copy Branch Name: the shown session's branch on the clipboard (P9; was the branch link). */
    static final String COPY_BRANCH = "ade.session.copyBranch";
    /**
     * Commit… on the shown session: its uncommitted files, in its worktree or its project folder, committed on its
     * branch after asking (docs/ade-worktrees.md, "Commit"; gap G3 of docs/ade-ccd-gaps-2026-12-11.md).
     */
    static final String COMMIT = "ade.commit";
    /** The ways back from the shown chat's worktree (docs/ade-worktrees.md, "Ways back"). */
    static final String MERGE = "ade.session.merge";

    static final String CHERRY_PICK = "ade.session.cherryPick";
    static final String PUSH = "ade.session.push";
    /**
     * Where the shown session runs, before its first prompt: opens its composer's chip (G18; docs/ade-worktrees.md,
     * "Where a new session runs, in the composer").
     */
    static final String CHOOSE_PLACE = "ade.session.choosePlace";
    /** Hand off the shown chat between its project folder and a worktree (docs/ade-worktrees.md, "Hand off"). */
    static final String HAND_OFF_TO_WORKTREE = "ade.session.handOffToWorktree";

    static final String HAND_OFF_TO_PROJECT = "ade.session.handOffToProject";

    static final String ALLOW = "agent.permission.allow";
    static final String ALLOW_ALWAYS = "agent.permission.allowAlways";
    static final String REJECT = "agent.permission.reject";
    /** The focused chat's mode and model (docs/ade-sessions.md, "Mode and model"): the IDE's commands, run here. */
    static final String SELECT_MODE = "agent.selectMode";

    static final String SELECT_MODEL = "agent.selectModel";
    /** The focused chat's next mode, as Shift+Tab does in Claude Code (Shift+Tab itself moves the focus here). */
    static final String CYCLE_MODE = "ade.cycleMode";

    private final WindowManager windows;
    private final SharedConfig shared;
    private final KeymapManager keymap;
    /** What every chat asks of the window, and the window's services the flows share (AdeChatOwner). */
    private final AdeChatOwner owner;
    /** The life of the chats: open, resume, start, send, move, archive, delete, let go; the window's disposed guard. */
    private final AdeChatLifecycle lifecycle;

    /** Side sessions: New Side Session, their notes to the parent, and the questions about families. */
    final AdeSideSessions sideSessions;

    /** What the chats' agents do with side sessions through Editora's MCP tools (S3). */
    final AdeSessionTools sessionTools;

    /** The side sessions agents proposed: their cards' Start and Dismiss, kept in the records (G7). */
    final AdeProposals proposals;

    /** Export Transcript… and Copy as Markdown (G9); its {@code chooser} and {@code clipboard} are test seams. */
    final AdeTranscriptExport export;

    /** The shown session's extra folders (G16) and its Tools popover (G17). */
    final AdeSessionFolders folders;

    final AdeMcpServers mcpServers;

    /** Sessions whose agent starts again after its turn, to take a change of folders (G16). */
    private final java.util.Set<String> restartAfterTurn = new java.util.HashSet<>();

    /** Test seam: answers New Side Session instead of showing it, given what it would be filled with. */
    @Nullable
    Function<AdeSideSessions.Offer, Optional<AdeNewSessionDialog.Request>> askSideSession;

    /** The session catalog as this window hears it: the records as last listed, and every write to them. */
    private final AdeSessionRecords records;
    /** Stops listening to the IDE's project list; set while the window is open. */
    private @Nullable Runnable unlistenProjects;

    /** Removes this window's answer to {@code terminal_read} (G12). */
    private final Runnable uninstallTerminalReads;

    private final Map<String, AdeChat> chats = new LinkedHashMap<>();
    /**
     * Plan comments that waited for a turn their chat could no longer take, by record id: put in its composer when it
     * is shown (round 2, A4).
     */
    private final Map<String, String> unsent = new HashMap<>();
    /** A chat made before the catalog listed it: selected once the list shows it. */
    private @Nullable String selectWhenListed;

    private final AdeSessionList list;

    /** The Paused cards and the sidebar's pause marks (docs/ade-debugger.md §2e); null until {@link #register}. */
    private @Nullable AdeDebugStops debugStops;
    /** The middle column and its two sides, the focused one and the parked one (docs/ade-sessions.md, "Split view"). */
    private final AdeSides sides;
    /** The split view {@code ade-state.json} kept, shown once the catalog lists its chats. */
    private com.editora.config.@Nullable AdeWindowState restoreSplit;

    /** Which chats let go of their agent while idle, and over the cap (docs/ade-sessions.md, "Idle release"). */
    private final AdeIdleRelease idle;

    /** What each session costs (T6 of docs/ade-ide-tools.md): the sampler, run only while its popover shows. */
    final AdeSessionCosts costs;

    /** The Activity popover (a session's, or the window's list); made the first time it opens. */
    private @Nullable AdeActivityPopover activity;
    /** The plan usage limits at the sidebar's foot, and the composers' warning (docs/ade-plan-usage.md). */
    private final AdePlanUsage planUsage;
    /** The side panes: the one on screen follows the chat shown. */
    private final AdePanes panes;
    /** Sessions' worktrees: made as a chat starts, offered for removal as it is archived or deleted. */
    final AdeWorktreeFlow worktrees;

    private final AdePaneServices paneServices;
    /** The ways back and Hand off: asked, then run off the FX thread. */
    final AdeWaysBackFlow waysBack;

    /** The shown chat's pull request: the watch, the banner, Open PR, Fix checks, archive on merge. */
    private final AdeSessionPr pr;
    /** The shown chat's branch and pull request: the PR pane's and the banner's ({@code pr.watch}). */
    final AdePrWatch prWatch;

    /** Open PR ({@code pr.open}). */
    final AdeOpenPr openPr;

    private final ReadOnlyStringWrapper title = new ReadOnlyStringWrapper("");
    /** Where the focused side's chat works, for the window's title and Show IDE window (U12); null for no chat. */
    private final javafx.beans.property.ReadOnlyObjectWrapper<AdeWindow.@Nullable Place> place =
            new javafx.beans.property.ReadOnlyObjectWrapper<>();

    private AdeWindow.Echo echo = new AdeWindow.Echo() {
        @Override
        public void say(@Nullable String text) {}

        @Override
        public void sayWithAction(String text, String action, Runnable run) {}
    };
    private @Nullable Window window;
    private @Nullable OverlayHost overlay;
    /** The window's commands, for Open plan; set as the window registers them. */
    private @Nullable CommandRegistry registry;

    /** Which chats are ready to merge: worked out off the FX thread, from the catalog's chats. */
    private final AdeReadyToMerge readyToMerge;

    /**
     * The window's one motion clock (P11, docs/ade-ui-design.md "Motion"): the sidebar's working rows and the headers'
     * state pills pulse on it, and the rows of background chats flash on it; it runs only while the window can be seen.
     */
    private final AdeMotion.Clock motion = new AdeMotion.Clock();

    /** The chats' transcript logs: written, shown read-only for a closed chat, searched (docs/ade-sessions.md). */
    final AdeChatLogs logs;

    /** Next waiting, auto-advance, Ctrl+1…9 and the notifications; its {@code windowFocused} is a test seam. */
    final AdeAttention attention;

    /** Rewind, the recap's buttons and the plan actions; its {@code chooseRewind} is a test seam. */
    final AdeChatActions chatActions;

    /** Looks stuck (H7): a loop watch per running chat, its row and its dock's card. */
    final AdeLooksStuck looksStuck = new AdeLooksStuck(looksStuckHost());

    /** The session header's commands: Review, Open in IDE, the ways back and Hand off. */
    private final AdeHeaderActions headerActions;

    /** The chats' modes and models: the composer's chips, their commands and the start choices. */
    final AdeAgentChoices choices;

    /** Where a chat runs before its first prompt: the composers' place chips (G18). */
    final AdePlaceChoices places;

    /** Whether AI is on, Turn on AI and the agents found here (ADE review 2026-12-10, U1 and U11). */
    final AdeFirstRun firstRun;

    /** The IDE switches the ADE's palette offers: Editora's tools, Prefer Editora's tools, the themes. */
    final AdeSwitches switches;

    /** Test seam: answers the New session dialog instead of showing it. */
    @Nullable
    Function<List<Path>, Optional<AdeNewSessionDialog.Request>> askNewSession;

    /** What the New session dialog was last offered, its Project combo's entries and choice (tests). */
    AdeNewSessionDialog.@Nullable Places lastPlaces;

    /** The ADE window's project, from {@code --project} or the IDE window that opened it; null for none. */
    private final Supplier<@Nullable Path> windowProject;

    /** Git and the Forge layer, as the PR pane has them: the start screen lists a project's open issues with it. */
    private final AdePrHost forge;

    /** Each chat's Decisions, kept queue and prompt recall, the app's (H9). */
    private final AdeDecisions decisions;

    /**
     * The window's objectives (docs/design/ade/gap-analysis.md §8, O1); null unless switched on with
     * {@code -Deditora.adeObjectives=true}: off, the window reads and writes nothing of them.
     */
    private final @Nullable AdeObjectives objectives;

    /** The projects' workflow recipes for the objective composer (O9); null while objectives are switched off. */
    private final @Nullable AdeRecipes recipes;

    AdeSessions(WindowManager windows, SharedConfig shared, KeymapManager keymap, Supplier<@Nullable Path> project) {
        this.windowProject = project;
        this.windows = windows;
        this.shared = shared;
        this.keymap = keymap;
        this.owner = new AdeChatOwner(windows, shared, project, () -> window, () -> echo, this);
        this.records = new AdeSessionRecords(
                shared, SessionCatalogs.of(shared)::open, () -> echo, this::disposed, this::listed);
        this.firstRun =
                new AdeFirstRun(shared::getSettings, windows::turnOnAiFromAde, windows::setAgentEditoraToolsFromAde);
        this.firstRun.setOpenUrl(windows::openUrlFromAde); // the install hint's guide link (ADE UI/UX review, C30)
        // The setup line's Open Doctor: Doctor in an IDE window on the folder (T7 of docs/ade-ide-tools.md).
        this.firstRun.setDoctor(folder -> windows.inIdeOn(folder, MainController::showDoctor), shared.getConfigDir());
        this.switches = new AdeSwitches(windows, () -> window, () -> overlay, text -> echo.say(text));
        this.list = new AdeSessionList(listActions(), keymap.displayChord(NEW_SESSION));
        list.chordOf = keymap::displayChord; // the row actions' tooltips say their chords (P6)
        list.setDigitChord(keymap.chordFor(GO_TO_SESSION + 1)); // Ctrl held shows the rows' digits (W13)
        list.drag.setZone(dropZone()); // a row dragged onto a side of the split view shows there (G11)
        AdeMotion.setReduceMotion(shared.getSettings().isAdeReduceMotion()); // P11: Settings' Reduce motion
        list.setMotion(motion);
        this.readyToMerge = new AdeReadyToMerge(list::setReadyToMerge);
        AdeComposer composer = new AdeComposer(this::send, this::stop);
        this.paneServices = new AdePaneServices(windows, shared, this::liveFolders, () -> window);
        this.reviews = new AdeReviewThreads(shared);
        this.panes = new AdePanes(keymap, paneServices, diffHost());
        this.worktrees = new AdeWorktreeFlow(shared, () -> echo, () -> window, tree -> windows.broadcastTrustChanged());
        worktrees.setup = new AdeWorktreeSetupFlow( // .editora/worktree.json (docs/ade-worktrees.md, "Worktree setup")
                shared,
                () -> echo,
                () -> window,
                paneServices.configRuns()::startCommand,
                paneServices.runNotes::started,
                worktrees::trustProject);
        this.waysBack = new AdeWaysBackFlow(owner.waysBackHost());
        AdeComposer otherComposer = new AdeComposer(this::send, this::stop);
        // Before the headers: each header's usage ring is one of its rings (P9).
        this.planUsage = new AdePlanUsage(ClaudePlanUsage.global(), InstantSource.system(), (text, refused) -> {
            composer.setLimitWarning(text, refused);
            otherComposer.setLimitWarning(text, refused);
        });
        AdeSessionHeader header = new AdeSessionHeader(headerHost());
        VBox top = new VBox(header);
        top.getStyleClass().add("ade-center-top");
        AdeChatSide focused = new AdeChatSide(new BorderPane(), composer, header, top);
        // The split view's other side has its own header; the one PR banner sits under the focused side's.
        AdeSessionHeader otherHeader = new AdeSessionHeader(headerHost());
        VBox otherTop = new VBox(otherHeader);
        otherTop.getStyleClass().add("ade-center-top");
        AdeChatSide parked = new AdeChatSide(new BorderPane(), otherComposer, otherHeader, otherTop);
        this.sides = new AdeSides(focused, parked, new AdeSplitView(focused.center, parked.center, this::focusSide));
        header.setMotion(motion); // the state pills pulse on the window's clock (P11)
        otherHeader.setMotion(motion);
        // A chat either side shows does not flash its row: what changed is in front of the user already (P11).
        list.shownNow = id -> id.equals(sides.focused.shownId) || id.equals(sides.parked.shownId);
        // The middle column: the transcripts, and review mode over them while it shows (P8). Its least width is
        // theirs, which the window's columns follow (the split view opening asks for more).
        this.column = new StackPane(sides.middle);
        column.minWidthProperty().bind(sides.middle.minWidthProperty());
        reviews.setProblems(text -> echo.error(text));
        this.choices = new AdeAgentChoices(choicesHost());
        this.places = new AdePlaceChoices(this::record);
        for (AdeChatSide side : List.of(focused, parked)) {
            side.composer.setOnPlace(picked -> places.picked(side.composer, side.shownChat, picked));
            // The side object stays the side; which one is focused swaps (AdeSides).
            side.composer.setOnPick((kind, id) -> {
                AdeChat shown = side.shownChat;
                if (shown != null) {
                    choices.pick(shown, kind, id);
                } else {
                    pickForPreview(side, kind, id);
                }
            });
        }
        this.idle = new AdeIdleRelease(chats, sides, this::disposed);
        this.costs = new AdeSessionCosts(costsHost());
        idle.setDebugging(this::debugsItself); // a chat whose agent's debug session lives is not released
        list.setFooter(planUsage.view());
        this.logs = new AdeChatLogs(logsHost(), shared.getSettings());
        this.attention = new AdeAttention(
                list,
                chats,
                sides,
                shared::getSettings,
                () -> echo,
                this::record,
                () -> window,
                this::disposed,
                windows::settingChangedFromAde);
        this.chatActions =
                new AdeChatActions(chats, sides, panes, owner::localHistory, drafts, unsent, chatActionsHost());
        panes.railBadges(); // the rail says what each pane has while it is closed (P7)
        panes.setPlanComments(chatActions::commentOnPlan);
        panes.setAskAgent(this::draftFromPane); // the panes' Ask the Agent (ADE UI/UX review 2026-12-11, W24)
        panes.setAttachToPrompt(this::attachFromPane); // the Terminal pane's Attach Selection to Prompt (G12)
        panes.setCommitActions(prCommitActions()); // the PR pane's commits: their turns, their diffs (T10)
        panes.setHistoryHost(historyHost()); // the History pane's prompts and artifacts (docs/ade-history.md)
        this.uninstallTerminalReads = com.editora.mcp.McpTerminals.install(new AdeTerminalReads(
                id -> record(id).map(AdeSessions::workFolder).orElse(null), panes::terminalTabs, System.getenv()));
        this.headerActions = new AdeHeaderActions(
                chats, sides, panes, windows, shared, owner, waysBack, worktrees, headerActionsHost());
        this.lifecycle = new AdeChatLifecycle(
                windows,
                shared,
                owner,
                records,
                chats,
                list,
                sides,
                panes,
                idle,
                logs,
                worktrees,
                firstRun,
                attention,
                headerActions,
                () -> echo,
                () -> window,
                lifecycleHost());
        this.sideSessions = new AdeSideSessions(sideSessionsHost());
        lifecycle.sideSessions(sideSessions);
        lifecycle.runNotes(paneServices.runNotes); // the Run pane's starts reach the agents (docs/ade-side-panes.md)
        // H9: each chat's Decisions, kept queue and recall. Heard from what the chats show as it happens; the note
        // after
        // a compaction goes with the next prompt; the Plan pane lists them.
        this.decisions = AdeDecisions.of(shared);
        this.objectives = AdeObjectives.ifEnabled(shared, objectivesHost());
        AdeObjectives led = objectives;
        this.hybrid = led == null ? null : new AdeHybrid(windows, led);
        this.recipes = objectives == null
                ? null
                : new AdeRecipes(
                        com.editora.objective.RecipeApprovals.of(shared),
                        () -> {
                            javafx.scene.Scene scene = list.getScene();
                            return scene == null ? null : scene.getWindow();
                        },
                        // on the project's window, as a side pane's "open in the IDE": the file alone found no window
                        (folder, file) -> windows.openInIdeOn(folder, file, 0),
                        text -> echo.say(text));
        AdeObjectives briefed = objectives;
        if (briefed == null) {
            logs.setOnLive(decisions::heard);
        } else {
            logs.setOnLive((id, event) -> {
                decisions.heard(id, event);
                briefed.heard(id, event); // a compaction: the objective's brief goes again
            });
            lifecycle.objectiveHooks(briefed);
            attention.objectiveTells = id -> briefed.openFor(id) != null; // its objective tells of its turn's end (O7)
            // C1: the objective's views are the Plan, Diff, Run and History panes' objective parts
            for (AdeObjectiveWorkspace.View v : AdeObjectiveWorkspace.View.values()) {
                if (v.pane != null) {
                    objectiveSections.put(v.pane, new AdeObjectiveSection(v, briefed));
                }
            }
            panes.setObjectiveParts(objectiveSections::get);
        }
        lifecycle.decisions(decisions);
        chatActions.continuity(decisions);
        panes.setDecisions(decisions);
        this.proposals = new AdeProposals(proposalsHost());
        this.sessionTools = new AdeSessionTools(sessionToolsHost());
        if (objectives != null) {
            sessionTools.objectiveTools(objectives); // O3: objective_get and request_decision for the chats' agents
        }
        this.export = new AdeTranscriptExport(exportHost());
        this.folders = new AdeSessionFolders(new AdeSessionFoldersHost(this));
        this.mcpServers = new AdeMcpServers(new AdeSessionFoldersHost.Tools(this));
        // The IDE's projects are the sidebar's tree: read now, and again whenever the list changes (an add, a remove or
        // a rename, here or in an IDE window). Once per change, never per row (docs/ade-projects.md, section 4).
        projectsChanged();
        this.unlistenProjects = shared.projects().addListener(() -> {
            if (Platform.isFxApplicationThread()) {
                projectsChanged();
            } else {
                Platform.runLater(this::projectsChanged);
            }
        });
        Function<WindowManager, AdePrHost> fake = prHostForTest;
        AdePrHost prHost = fake != null ? fake.apply(windows) : new AdePrServices(windows, shared::getSettings);
        this.forge = prHost; // the start screen's Start from an issue asks it too (P5)
        this.pr = new AdeSessionPr(
                prHost, shared, keymap, chats, sides, panes, () -> attention.windowFocused.getAsBoolean(), prHost());
        // Every chat's turn end, shown or not: Auto-fix reads its pull request; an Auto-fix turn's row stops ringing.
        lifecycle.onTurnEnded((id, autofixEnded) -> {
            if (autofixEnded != null) {
                list.setAutofixFixing(id, false);
            }
            pr.anyTurnEnded(id, autofixEnded);
            if (restartAfterTurn.remove(id)) {
                restartNow(id); // its folders changed during the turn (G16)
            }
        });
        this.prWatch = pr.watch;
        pr.autofix.listen(list::autofixSwitched); // the row's wrench and menu tick: the switch, before the catalog
        prWatch.listen(list::prSeen); // the sidebar row's pull request icon: what the watch read, no read of its own
        prWatch.listen(
                seen -> { // after the row: the headers' ship tracks read the row's pull request (P8)
                    sides.focused.header.prChanged();
                    sides.parked.header.prChanged();
                    reviewActionsChanged();
                });
        this.openPr = pr.open;
        focused.top.getChildren().add(pr.banner); // under the header: the pull request and its checks
        this.worktrees.uses = lifecycle.worktreeUses();
        for (BorderPane side : List.of(focused.center, parked.center)) {
            side.getStyleClass().add("ade-center");
            side.setAccessibleRole(AccessibleRole.PARENT);
            side.setAccessibleText(tr("ade.transcript.title"));
        }
        showEmpty();
        AdeObjectives watched = objectives;
        if (watched != null) {
            watched.open();
        }
        records.open();
    }

    /** Whether the window has gone ({@link AdeChatLifecycle#disposed}, the window's one guard). */
    private boolean disposed() {
        return lifecycle.disposed();
    }

    /** Settings' "Reading width" as the transcript's column, in logical pixels at 100 % zoom (P12). */
    private double readingWidth() {
        return Settings.adeReadingColumn(shared.getSettings().getAdeReadingWidth());
    }

    /** The folders the chats this window holds work in ({@link AdeChatLifecycle#liveFolders()}). */
    private Set<Path> liveFolders() {
        return lifecycle.liveFolders();
    }

    /** What the life of a chat asks of the window: its sides show what changed. */
    private AdeChatLifecycle.Host lifecycleHost() {
        return new AdeChatLifecycle.Host() {
            @Override
            public void showChat(AdeChat chat, SessionRecord record) {
                AdeSessions.this.showChat(chat, record);
            }

            @Override
            public void show(SessionRecord record) {
                AdeSessions.this.show(record);
            }

            @Override
            public void showEmpty() {
                AdeSessions.this.showEmpty();
            }

            @Override
            public void unshow(String id) {
                AdeSessions.this.unshow(id);
            }

            @Override
            public void detachView() {
                AdeSessions.this.detachView();
            }

            @Override
            public void onParked(Runnable task) {
                AdeSessions.this.onParked(task);
            }

            @Override
            public @Nullable AdeComposer composerOf(String id) {
                return AdeSessions.this.composerOf(id);
            }

            @Override
            public void placeChanged(AdeChat chat) {
                AdeComposer side = AdeSessions.this.composerOf(chat.id);
                if (side != null) {
                    places.show(side, chat);
                }
            }

            @Override
            public @Nullable AdeSessionHeader headerOf(String id) {
                return AdeSessions.this.headerOf(id);
            }

            @Override
            public void forgetDrafts(String id) {
                unsent.remove(id);
                drafts.remove(id);
            }

            @Override
            public void selectWhenListed(String id) {
                selectWhenListed = id;
            }
        };
    }

    /** The window the dialogs go over; set as the window is built. */
    void setWindow(@Nullable Window owner) {
        this.window = owner;
        motion.follow(owner); // the clock runs only while this window can be seen (P11)
        if (owner != null) {
            owner.focusedProperty().addListener((o, was, now) -> {
                prWatch.focusChanged();
                if (now && !disposed()) {
                    projectsChanged(); // an IDE window opened or closed on a project meanwhile: the order may differ
                }
                // Back in front: a branch merged or committed to elsewhere may have changed what is ready to merge.
                if (now && !disposed()) {
                    readyToMerge.refresh();
                }
            });
        }
    }

    /** What works out which chats are ready to merge (tests). */
    AdeReadyToMerge readyToMerge() {
        return readyToMerge;
    }

    /** The window's overlay layer, for a picker (Remove Folder's, G16); null before the window is built. */
    @Nullable
    OverlayHost overlayHost() {
        return overlay;
    }

    /** The window's overlay layer: the Rewind command's picker is a card in it. */
    void setOverlay(@Nullable OverlayHost host) {
        this.overlay = host;
    }

    /**
     * The catalog's chats changed (here, in an IDE window, or as it opened): {@code before} is what they were. Not
     * after the window has gone. FX thread.
     */
    private void listed(List<SessionRecord> before) {
        listedOnce = true;
        lifecycle.letGoVanished(before);
        list.setRecords(records.all());
        if (!disposed()) {
            fillRecent(); // the first run's recent projects come, or go with the first session (G18)
        }
        attention.listed(records.all()); // the header's waiting count and the title bar's (W5)
        startScreensListed(); // its Needs you and Recent sessions (P5)
        readyToMerge.update(records.all());
        sideSessions.listed(); // a side session's turn end now shows: its parent may be woken (D7)
        proposals.listed(records.all()); // a proposal past its seven days goes (G7)
        for (AdeChatSide side : List.of(sides.focused, sides.parked)) { // its started cards show the state now
            AdeTranscript view = side.view;
            if (view != null) {
                view.sideSessionsChanged();
            }
        }
        pr.listed(records.all()); // Auto-fix: a switch kept on resumes; archived or deleted chats stop
        AdeObjectives watched = objectives;
        if (watched != null) {
            watched.listed(); // the runs' statuses move their objectives; the cards follow
        }
        String pending = selectWhenListed;
        if (pending != null && list.selectNew(pending)) { // a filter that hides it is cleared (V4)
            selectWhenListed = null;
        }
        String shown = sides.focused.shownId;
        if (shown != null) {
            record(shown).ifPresent(r -> {
                showInTitle(r);
                AdeChat chat = chats.get(shown);
                if (chat != null && sides.focused.view != null) {
                    // The same chat: its names, and nothing read.
                    sides.focused.header.show(r, chat.context(r).folder());
                }
                prWatch.recordChanged(r);
            });
        }
        String other = sides.otherShownId();
        if (other != null) { // the other side's header shows its chat's names too
            record(other).ifPresent(r -> {
                AdeChat chat = chats.get(other);
                if (chat != null && sides.parked.view != null) {
                    sides.parked.header.show(r, chat.context(r).folder());
                }
            });
        }
        splitTitles(); // a side's session renamed: its strip follows (W8)
        restoreSplitWhenListed();
        Path onProject = openOnProjectWhenListed;
        if (onProject != null) {
            openOnProjectWhenListed = null;
            openOnProject(onProject);
        }
    }

    /** Whether the catalog has been listed once: the sidebar has its chats. */
    private boolean listedOnce;

    /** The project an Open ADE asked to show before the catalog was listed. */
    private @Nullable Path openOnProjectWhenListed;

    /**
     * Shows {@code project} in the sidebar (docs/ade-projects.md, section 5): its heading unfolded, and the chat shown
     * if it is one of the project's, else the project's newest chat, else its heading, with the keys. Waits for the
     * catalog's first listing.
     */
    @Override
    public void openOnProject(Path project) {
        if (disposed()) {
            return;
        }
        if (!listedOnce) {
            openOnProjectWhenListed = project;
            return;
        }
        projectsChanged(); // the IDE window that asked is open on it
        AdeSessionList.Group heading = list.headingAt(project);
        if (!list.reveal(heading.key())) {
            return;
        }
        String shown = sides.focused.shownId;
        SessionRecord current = shown == null ? null : record(shown).orElse(null);
        if (current != null
                && !current.archived()
                && list.groupOf(current).key().equals(heading.key())) {
            list.select(current.id());
            return;
        }
        SessionRecord newest = list.newestIn(heading.key());
        if (newest != null) {
            list.select(newest.id()); // shows it, as a click does: no agent starts
        } else {
            list.selectGroup(heading.key());
            list.focusList();
        }
    }

    // --- Content -------------------------------------------------------------------------------------------------

    @Override
    public Region sidebar() {
        return list;
    }

    @Override
    public Region center() {
        return column;
    }

    @Override
    public ReadOnlyStringProperty title() {
        return title.getReadOnlyProperty();
    }

    @Override
    public javafx.beans.property.ReadOnlyObjectProperty<AdeWindow.@Nullable Place> place() {
        return place.getReadOnlyProperty();
    }

    /**
     * The window's title, its header and Show IDE window follow {@code r}, the focused side's chat (null: none): its
     * title, its folder and its project, not the project the window was opened on (ADE review 2026-12-10, U12).
     */
    private void showInTitle(@Nullable SessionRecord r) {
        place.set(r == null ? null : new AdeWindow.Place(AdeChat.folderOf(r), projectOf(r)));
        title.set(r == null ? "" : titleOf(r));
    }

    /** {@code r}'s project folder (not its worktree), or null for a chat with none. Pure. */
    static @Nullable Path projectOf(SessionRecord r) {
        if (r.projectFolder().isBlank()) {
            return null;
        }
        try {
            return Path.of(r.projectFolder());
        } catch (RuntimeException e) {
            return null; // a remote project's URI is no local path (#2255 review, P1)
        }
    }

    @Override
    public void register(CommandRegistry registry, AdeWindow.Echo echoArea) {
        // Anything said here replaces the split view's hint, so it is no longer there to clear (M6 W5).
        this.echo = new AdeWindow.Echo() {
            @Override
            public void say(@Nullable String text) {
                splitHint = false;
                echoArea.say(text);
            }

            @Override
            public void sayWithAction(String text, String action, Runnable run) {
                splitHint = false;
                echoArea.sayWithAction(text, action, run);
            }

            @Override
            public void error(String text) {
                splitHint = false;
                echoArea.error(text);
            }

            @Override
            public void warn(String text) {
                splitHint = false;
                echoArea.warn(text);
            }

            @Override
            public void unsay(String text) {
                echoArea.unsay(text);
            }

            @Override
            public void note(String text) {
                echoArea.note(text);
            }
        };
        this.registry = registry;
        switches.register(registry);
        AdeObjectives watched = objectives;
        if (watched != null) {
            watched.register(registry);
        }
        registry.register(Command.of(NEW_SESSION, this::newSession));
        registry.register(Command.of(NEW_SESSION_DIALOG, this::newSessionDialog));
        registry.register(Command.of(NEW_SIDE_SESSION, () -> sideSessions.newSideSession(shownOrSelected())));
        registry.register(Command.of(FOCUS_CHAT, attention::focusChat));
        registry.register(Command.of(PREVIOUS_CHAT, () -> step(-1)));
        registry.register(Command.of(NEXT_CHAT, () -> step(1)));
        registry.register(Command.of(STOP, this::stop));
        panes.register(registry);
        AdeDebugStops stops = new AdeDebugStops(this::debugChats, list::setDebugPaused);
        stops.setOnEnded(idle::changed); // a chat kept for its debug session may be released now
        debugStops = stops;
        registry.register(Command.of(AdePanes.TERMINAL_OUT, attention::focusChat)); // a terminal pane's way out
        registry.register(Command.of(OPEN_SESSION, () -> onSelected(SessionCatalogActions.OPEN)));
        registry.register(Command.of(RENAME_SESSION, () -> onSelected(SessionCatalogActions.RENAME)));
        registry.register(Command.of(ARCHIVE_SESSION, () -> onSelected(SessionCatalogActions.ARCHIVE)));
        registry.register(Command.of(TOGGLE_PIN, () -> onSelected(SessionCatalogActions.PIN)));
        registry.register(Command.of(TOGGLE_UNREAD, () -> onSelected(SessionCatalogActions.UNREAD)));
        registry.register(Command.of(TOGGLE_DONE, () -> onSelected(SessionCatalogActions.DONE)));
        registry.register(Command.of(TOGGLE_HIDE_DONE, () -> list.setHideDone(!list.hidesDone())));
        registry.register(Command.of(OPEN_BESIDE, () -> onSelected(SessionCatalogActions.OPEN_BESIDE)));
        registry.register(Command.of(CLEANUP_WORKTREES, this::cleanUpWorktrees));
        registry.register(Command.of(DELETE_SESSION, () -> onSelected(SessionCatalogActions.DELETE)));
        registry.register(Command.of(SHOW_ARCHIVED, list::toggleArchived));
        registry.register(Command.of(SEARCH_SESSIONS, logs::searchSessions));
        registry.register(Command.of(FIND_IN_TRANSCRIPT, this::findInShown));
        registry.register(Command.of(PREVIOUS_PROMPT, () -> stepPrompt(false)));
        registry.register(Command.of(NEXT_PROMPT, () -> stepPrompt(true)));
        registry.register(Command.of(TRANSCRIPT_VIEW, this::nextTranscriptView));
        registry.register(Command.toggle(
                VIEW_NORMAL, () -> shownView().equals(SessionExtras.NORMAL), () -> setShownView(SessionExtras.NORMAL)));
        registry.register(Command.toggle(
                VIEW_EVERY_STEP,
                () -> shownView().equals(SessionExtras.EVERY_STEP),
                () -> setShownView(SessionExtras.EVERY_STEP)));
        registry.register(Command.toggle(
                VIEW_SUMMARY,
                () -> shownView().equals(SessionExtras.SUMMARY),
                () -> setShownView(SessionExtras.SUMMARY)));
        registry.register(Command.of(EXPORT_TRANSCRIPT, () -> export.export(shownRecord())));
        registry.register(Command.of(COPY_TRANSCRIPT_MARKDOWN, () -> export.copy(shownRecord())));
        registry.register(Command.of(NEW_SESSION_HERE, () -> onGroup(this::newSessionIn)));
        registry.register(Command.of(OPEN_GROUP_IN_IDE, () -> onGroup(this::openGroupInIde)));
        registry.register(Command.of(TOGGLE_GROUP, () -> {
            AdeSessionList.Group g = list.selectedGroup();
            if (g == null || !g.kind().folds) {
                echo.say(tr("ade.sessions.noHeading"));
            } else {
                list.toggle(g);
            }
        }));
        registry.register(Command.of(ADD_AS_PROJECT, () -> onGroup(this::addAsProject)));
        registry.register(Command.of(NEW_PROJECT, this::newProject));
        registry.register(Command.of(NEXT_WAITING, attention::nextWaiting));
        for (int n = 1; n <= GO_TO_COUNT; n++) {
            int nth = n;
            registry.register(Command.of(GO_TO_SESSION + n, () -> attention.goToSession(nth)));
        }
        registry.register(Command.of(REWIND, chatActions::rewindShown));
        registry.register(Command.of(SEND_DURING_TURN, chatActions::sendDuringTurnShown));
        registry.register(Command.of(SEND, () -> sides.focused.composer.submit())); // the focused side's composer
        registry.register(Command.of(TOGGLE_SPLIT, this::toggleSplit));
        registry.register(Command.of(CONTEXT_USAGE, () -> {
            if (!sides.focused.composer.toggleContext()) {
                echo.say(tr("ade.context.none"));
            }
        }));
        registry.register(Command.of(ALLOW, () -> answer("allow_once")));
        registry.register(Command.of(ALLOW_ALWAYS, () -> answer("allow_always")));
        registry.register(Command.of(REJECT, () -> answer("reject_once")));
        registry.register(Command.of(SESSION_REVIEW, this::toggleReview)); // review mode (P8, D4)
        registry.register(Command.of(SESSION_OPEN_IN_IDE, headerActions::openSessionInIde));
        registry.register(Command.of(COPY_BRANCH, () -> sides.focused.header.copyBranch()));
        registry.register(Command.of(COMMIT, headerActions::commit));
        registry.register(Command.of(MERGE, () -> headerActions.wayBack(AdeWaysBack.Kind.MERGE)));
        registry.register(Command.of(CHERRY_PICK, () -> headerActions.wayBack(AdeWaysBack.Kind.CHERRY_PICK)));
        registry.register(Command.of(PUSH, () -> headerActions.wayBack(AdeWaysBack.Kind.PUSH)));
        registry.register(Command.of(HAND_OFF_TO_WORKTREE, () -> headerActions.handOff(true)));
        registry.register(Command.of(HAND_OFF_TO_PROJECT, () -> headerActions.handOff(false)));
        registry.register(Command.of(OPEN_PR, pr::openShown));
        registry.register(Command.of(FIX_CHECKS, pr::fixChecks));
        registry.register(Command.of(REFRESH_PR, prWatch::refresh));
        registry.register(Command.of(AUTOFIX_TOGGLE, pr::toggleAutofix));
        registry.register(Command.of(AUTOFIX_FIX_ANYWAY, pr::fixAnyway));
        registry.register(Command.of(AUTOFIX_TURN_OFF_ALL, pr::turnOffAllAutofix));
        registry.register(Command.of(
                SELECT_MODE, () -> onFocusedChat(c -> choices.choose(c, AdeAgentChoices.Kind.MODE))));
        registry.register(Command.of(
                SELECT_MODEL, () -> onFocusedChat(c -> choices.choose(c, AdeAgentChoices.Kind.MODEL))));
        registry.register(Command.of(CYCLE_MODE, () -> onFocusedChat(choices::cycle)));
        registry.register(Command.of(CHOOSE_PLACE, () -> onFocusedChat(this::choosePlace)));
        registry.register(Command.of(AdeSessionFolders.ADD, folders::add));
        registry.register(Command.of(AdeSessionFolders.REMOVE, folders::remove));
        registry.register(Command.of(AdeMcpServers.COMMAND, mcpServers::open));
        registry.register(Command.of(AdeSessionCosts.SESSION, this::toggleActivity));
        registry.register(Command.of(AdeSessionCosts.ALL, this::toggleAllActivity));
        cardCommand(registry, IMPLEMENT_PLAN, t -> t.turnCards().implement());
        cardCommand(registry, APPROVE_PLAN, t -> t.turnCards().approveOnly());
        cardCommand(registry, REJECT_PLAN, t -> t.turnCards().rejectFromCommand());
        cardCommand(registry, OPEN_PLAN, t -> {
            t.turnCards().openPlan();
            return true;
        });
        cardCommand(registry, REVIEW_TURN, t -> runTurnAction(t, TranscriptEvent.TurnActions::review));
        cardCommand(registry, UNDO_TURN, t -> runTurnAction(t, TranscriptEvent.TurnActions::undo));
        cardCommand(registry, RETRY_TURN, AdeTranscript::retry);
        cardCommand(registry, RECAP_FIRST, t -> t.turnCards().pressRecapButton(0));
        cardCommand(registry, RECAP_SECOND, t -> t.turnCards().pressRecapButton(1));
        cardCommand(registry, ASK_TO_VERIFY, t -> t.turnCards().askToVerify());
        cardCommand(registry, OPEN_LATEST_IMAGE, AdeSessions::openLatestImage);
    }

    /** Opens the newest picture {@code shown}'s transcript holds in the image viewer; false when it holds none. */
    static boolean openLatestImage(AdeTranscript shown) {
        TranscriptModel.Picture p = shown.model().lastImage();
        if (p == null) {
            return false;
        }
        Window owner = shown.getScene() == null ? null : shown.getScene().getWindow();
        AgentImageViewer.show(
                owner, p.image(), AgentImages.accessibleName(p.image(), p.toolTitle(), p.index(), p.count()));
        return true;
    }

    /**
     * {@code ade.session.choosePlace}: opens the composer's place chip of {@code chat}, which has had no first prompt;
     * after one, says that Hand off moves it now (G18).
     */
    private void choosePlace(AdeChat chat) {
        AdePlaceChip chip = sides.focused.composer.placeChip();
        if (chat.runsIn == null || !chip.isVisible()) {
            echo.say(tr("ade.place.onlyFirst"));
            return;
        }
        chip.requestFocus();
        chip.show();
    }

    /** Runs {@code action} on the chat the focused side shows, or says none is open. */
    private void onFocusedChat(Consumer<AdeChat> action) {
        AdeChat shown = sides.focused.shownChat;
        if (shown == null || sides.focused.view == null) {
            echo.say(tr("ade.session.noneOpen"));
            return;
        }
        action.accept(shown);
    }

    /**
     * Registers a card command: {@code run} on the shown chat's transcript while {@link #unavailable} has no reason
     * against it, the reason in the echo area otherwise. {@code run} returns false when it did nothing (a plan that
     * has shown too briefly, or one with no mode to carry it out in).
     */
    private void cardCommand(CommandRegistry registry, String id, Predicate<AdeTranscript> run) {
        registry.register(Command.of(id, () -> {
            AdeTranscript shown = sides.focused.view;
            String why = unavailable(id);
            if (shown == null || why != null) {
                echo.say(why != null ? why : tr("ade.session.noneOpen"));
            } else if (!run.test(shown)) {
                echo.say(tr("ade.cards.notNow"));
            }
        }));
    }

    /** Runs one of the wrap-up card's {@code TurnActions}; false when it shows none. */
    private static boolean runTurnAction(AdeTranscript shown, Function<TranscriptEvent.TurnActions, Runnable> action) {
        TranscriptEvent.TurnActions actions = shown.turnCards().turnActions();
        if (actions == null) {
            return false;
        }
        action.apply(actions).run();
        return true;
    }

    /** The jump palette's sessions, projects and transcript text (P10); made the first time it is asked for. */
    private @Nullable AdeJump jump;

    @Override
    public PaletteJump.Source jumpSource() {
        AdeJump made = jump;
        if (made == null) {
            made = new AdeJump(jumpHost());
            jump = made;
        }
        return made;
    }

    /** What the jump palette needs from this window's sessions (P10). */
    private AdeJump.Host jumpHost() {
        return new AdeJump.Host() {
            @Override
            public List<SessionRecord> records() {
                return records.all();
            }

            @Override
            public List<PaletteJump.Row> objectives() {
                AdeObjectives watched = objectives;
                return watched == null ? List.of() : watched.jumpRows();
            }

            @Override
            public String titleOf(SessionRecord record) {
                return AdeSessions.titleOf(record);
            }

            @Override
            public @Nullable String placeOf(SessionRecord record) {
                return list.groupOf(record).name();
            }

            @Override
            public List<AdeSessionList.Group> headings() {
                return list.headings();
            }

            @Override
            public @Nullable Path logOf(String id) {
                return logs.fileOf(id);
            }

            @Override
            public void show(SessionRecord record) {
                AdeSessions.this.show(record);
                list.select(record.id());
            }

            @Override
            public void showAt(SessionRecord record, String phrase) {
                // As Search Sessions shows a place: the session, its row, and the find bar on the words there.
                AdeSessions.this.show(record);
                list.select(record.id());
                findIn(sides.focused.center.getCenter(), phrase);
            }

            @Override
            public void newSessionIn(AdeSessionList.Group group) {
                AdeSessions.this.newSessionIn(group);
            }

            @Override
            public @Nullable Path folder() {
                SessionRecord r = shownRecord();
                return r == null ? null : AdeChat.folderOf(r);
            }

            @Override
            public void openFile(Path file, int line, int column, int length) {
                // The Files pane, through the window's own command as the agent's show_pane does, then the file.
                CommandRegistry commands = registry;
                if (commands != null && !"files".equals(panes.shown())) {
                    commands.run(AdeWindow.paneCommand("files"));
                }
                panes.revealFile(file, line, column, length);
            }

            @Override
            public void mention(AgentMention mention) {
                if (sides.focused.shownId == null) {
                    echo.say(tr("ade.session.noneOpen"));
                    return;
                }
                sides.focused.composer.addMention(mention);
                sides.focused.composer.focusInput();
            }

            @Override
            public List<String> ripgrep() {
                Settings s = shared.getSettings();
                return s.isRipgrepSearch() ? com.editora.search.Ripgrep.command(s.getRipgrepCommand()) : List.of();
            }
        };
    }

    /** The card commands' reasons (a card that does not show), then the header's ({@link AdeHeaderActions#reason}). */
    @Override
    public @Nullable String unavailable(String id) {
        AdeTranscript shown = sides.focused.view;
        AdeTurnCards cards = shown == null ? null : shown.turnCards();
        String key = switch (id) {
            case IMPLEMENT_PLAN, APPROVE_PLAN, REJECT_PLAN, OPEN_PLAN ->
                cards != null && cards.planWaits() ? null : "ade.cards.why.noPlan";
            case REVIEW_TURN, UNDO_TURN ->
                cards != null && cards.turnActions() != null ? null : "ade.cards.why.noFiles";
            case RECAP_FIRST -> cards != null && cards.recapButtons() >= 1 ? null : "ade.cards.why.noButton";
            case RECAP_SECOND -> cards != null && cards.recapButtons() >= 2 ? null : "ade.cards.why.noButton";
            case RETRY_TURN -> shown != null && shown.canRetry() ? null : "ade.cards.why.noRetry";
            case ASK_TO_VERIFY -> cards != null && cards.verifyOffered() ? null : "ade.cards.why.noVerify";
            case OPEN_LATEST_IMAGE -> shown != null && shown.model().lastImage() != null ? null : "ade.image.why.none";
            case AdeSessionCosts.SESSION -> sides.focused.shownId != null ? null : "ade.session.noneOpen";
            default -> null;
        };
        if (key != null) {
            return tr(key);
        }
        if (cards != null && (id.equals(RECAP_FIRST) || id.equals(RECAP_SECOND))) {
            return cards.recapButtonBlocked(id.equals(RECAP_FIRST) ? 0 : 1); // a grayed action button's reason
        }
        String chat = sides.focused.shownId;
        String pr = chat == null || sides.focused.view == null ? null : prReason(id, chat);
        if (pr != null) {
            return pr;
        }
        String header = headerActions.reason(id);
        return header != null ? header : folders.reason(id);
    }

    /**
     * Why command {@code id} cannot act on chat {@code chatId} now, or null: a recap button's chat, which in the split
     * view may be the other side's (docs/ade-transcript.md, "Recap buttons"). The header's reasons
     * ({@link AdeHeaderActions#reasonFor}), the pull request's ({@link #prReason}), and New Side Session's. Cheap: FX
     * state and the catalog as last read, no git. FX thread.
     */
    @Nullable
    String unavailableFor(String id, String chatId) {
        if (id.equals(NEW_SIDE_SESSION)) {
            SessionCatalog catalog = records.catalog();
            SessionRecord parent = record(chatId).orElse(null);
            if (catalog == null || parent == null) {
                return catalog == null ? tr("ade.catalog.opening") : tr("ade.session.noneOpen");
            }
            return catalog.refusalForChildOf(chatId)
                    .map(why -> AdeSideSessions.refusal(parent, why))
                    .orElse(null);
        }
        String pr = prReason(id, chatId);
        return pr != null ? pr : headerActions.reasonFor(id, chatId);
    }

    /**
     * Why Open PR or Fix Checks cannot act on chat {@code chatId} now, or null: it has a pull request already (Open
     * PR), it has none, or none of its checks failed (Fix Checks; known only while the watch follows it). FX thread.
     */
    private @Nullable String prReason(String id, String chatId) {
        if (!id.equals(OPEN_PR) && !id.equals(FIX_CHECKS)) {
            return null;
        }
        SessionRecord r = record(chatId).orElse(null);
        if (r == null) {
            return tr("ade.session.noneOpen");
        }
        if (id.equals(OPEN_PR)) {
            if (r.prNumber() <= 0) {
                return null;
            }
            com.editora.github.Forge forge = null;
            for (com.editora.github.Forge f : com.editora.github.Forge.values()) {
                if (f.id().equals(r.forge())) {
                    forge = f;
                }
            }
            return tr("ade.pr.open.exists", AdePr.mark(forge, r.prNumber()));
        }
        AdePrWatch.Snapshot now = prWatch.now();
        SessionRecord followed = now.record();
        boolean watched = followed != null && followed.id().equals(chatId);
        if (r.prNumber() <= 0 && (!watched || now.status().pr() == null)) {
            return tr("ade.pr.fix.noPr");
        }
        return watched && now.status().pr() != null && now.status().failing().isEmpty()
                ? tr("ade.pr.fix.noneFailing")
                : null;
    }

    /** Told when what the card commands can act on may have changed: the window's menu bar reads it again. */
    private Runnable availabilityChanged = this::reviewActionsChanged;

    @Override
    public void setOnAvailabilityChanged(Runnable changed) {
        this.availabilityChanged = () -> {
            changed.run();
            reviewActionsChanged(); // review mode's Commit, Push and Open PR gray as the menus do (P8)
        };
    }

    /**
     * A link clicked in a transcript (docs/ade-browser.md, "Links to the rest of Editora"): a page of this computer
     * opens in the Preview pane, on the chat shown; any other address in the system browser, as before.
     */
    void openLink(String url) {
        if (com.editora.browser.BrowserTools.thisComputer(url)) {
            panes.preview(url);
        } else {
            windows.openUrlFromAde(url);
        }
    }

    @Override
    public AdeWindow.Panes panes() {
        return panes;
    }

    /** What the transcript logs need from this window. */
    private AdeChatLogs.Host logsHost() {
        return new AdeChatLogs.Host() {
            @Override
            public void onCatalog(Consumer<SessionCatalog> task) {
                SessionCatalogs.of(shared).run(task);
            }

            @Override
            public @Nullable SessionCatalog catalog() {
                return records.catalog();
            }

            @Override
            public List<SessionRecord> records() {
                return records.all();
            }

            @Override
            public String titleOf(SessionRecord record) {
                return AdeSessions.titleOf(record);
            }

            @Override
            public void say(@Nullable String text) {
                echo.say(text);
            }

            @Override
            public void promptText(String title, String label, String initial, Consumer<String> onAccept) {
                owner.promptText(title, label, initial, onAccept);
            }

            @Override
            public @Nullable Window window() {
                return window;
            }

            @Override
            public @Nullable OverlayHost overlay() {
                return overlay;
            }

            @Override
            public void showFound(SessionRecord record, String query) {
                show(record);
                list.select(record.id());
                findIn(sides.focused.center.getCenter(), query);
            }

            @Override
            public void openLocation(com.editora.agent.AcpJson.Location location) {
                windows.openInIde(Path.of(location.path()), location.line() == null ? 0 : location.line());
            }
        };
    }

    /** {@code ade.transcript.find}: the find bar over the transcript shown, a closed chat's included. */
    private void findInShown() {
        Node shown = sides.focused.center.getCenter();
        AdeTranscript view = shown instanceof AdePastChat past ? past.transcript() : sides.focused.view;
        if (view == null) {
            echo.say(tr("ade.session.noneOpen"));
            return;
        }
        view.openFind();
    }

    /** {@code ade.transcript.previousPrompt} and {@code …nextPrompt}: the prompt card before or after. */
    private void stepPrompt(boolean down) {
        AdeTranscript view = shownTranscript();
        if (view == null) {
            echo.say(tr("ade.session.noneOpen"));
        } else if (!view.stepPrompt(down)) {
            echo.say(tr(down ? "ade.history.noNextPrompt" : "ade.history.noPreviousPrompt"));
        }
    }

    /**
     * Shows {@code record} with its transcript at {@code prompt}'s card (the History pane, docs/ade-history.md): a
     * session already shown on either side only scrolls there; another is shown first, its log read when it is closed.
     * A prompt the transcript no longer shows (a long chat's start) is found by its words instead.
     */
    void showPrompt(SessionRecord record, ChatHistory.Prompt prompt, int fromEnd) {
        AdeChatSide side = record.id().equals(sides.parked.shownId) ? sides.parked : sides.focused;
        if (!record.id().equals(side.shownId)) {
            if (record(record.id()).isEmpty()) {
                echo.say(tr("ade.history.gone"));
                return; // deleted since it was read
            }
            show(record);
            list.select(record.id());
            side = sides.focused;
        }
        Consumer<AdeTranscript> go = view -> {
            if (!view.jumpToPrompt(prompt.text(), prompt.at(), fromEnd)) {
                view.find(AdeHistoryPane.findPhrase(prompt.text()));
            }
        };
        Node shown = side.center.getCenter();
        if (shown instanceof AdePastChat past) {
            past.whenShown(go);
        } else if (side.view != null && shown == side.view) {
            go.accept(side.view);
        }
    }

    /** What the History pane reads and does (docs/ade-history.md). */
    private AdeHistoryPane.Host historyHost() {
        return new AdeHistoryPane.Host() {
            @Override
            public List<SessionRecord> records() {
                return records.all();
            }

            @Override
            public String titleOf(SessionRecord record) {
                return AdeSessions.titleOf(record);
            }

            @Override
            public @Nullable Path logOf(String id) {
                return logs.fileOf(id);
            }

            @Override
            public void flushThen(Runnable then) {
                logs.flushAll();
                afterWrites(() -> Platform.runLater(then));
            }

            @Override
            public void showPrompt(SessionRecord record, ChatHistory.Prompt prompt, int fromEnd) {
                AdeSessions.this.showPrompt(record, prompt, fromEnd);
            }

            @Override
            public void draft(String text) {
                draftFromPane(text);
            }

            @Override
            public void openFile(Path file) {
                windows.openInIde(file, 0);
            }

            @Override
            public void openUrl(String url) {
                openLink(url);
            }

            @Override
            public @Nullable Window window() {
                return window;
            }
        };
    }

    /** Finds {@code query} in {@code shown}: a chat's transcript, or a closed chat's once its log is read. */
    private void findIn(@Nullable Node shown, String query) {
        if (shown instanceof AdePastChat past) {
            past.find(query);
        } else if (shown instanceof AdeTranscript view) {
            view.find(query);
        }
    }

    /** The side panes (tests). */
    AdePanes sidePanes() {
        return panes;
    }

    @Override
    public List<@Nullable String> menuRows() {
        List<@Nullable String> rows = new ArrayList<>();
        rows.add(NEW_SESSION);
        rows.add(NEW_SIDE_SESSION);
        rows.add(OPEN_SESSION);
        rows.add(null);
        rows.add(RENAME_SESSION);
        rows.add(TOGGLE_PIN);
        rows.add(TOGGLE_UNREAD);
        rows.add(TOGGLE_DONE);
        rows.add(ARCHIVE_SESSION);
        rows.add(DELETE_SESSION);
        rows.add(SHOW_ARCHIVED);
        rows.add(SEARCH_SESSIONS);
        rows.add(null);
        if (objectives != null) {
            rows.addAll(AdeObjectives.menuRows());
            rows.add(null);
        }
        rows.add(AdeChrome.submenu(BRANCH_MENU));
        rows.add(AdeChrome.submenu(PR_MENU));
        rows.add(AdeChrome.submenu(CARDS_MENU));
        rows.add(AdeChrome.submenu(AGENT_MENU));
        rows.add(AdeChrome.submenu(WORKTREES_MENU));
        rows.add(null);
        rows.add(AdeChrome.submenu(GO_TO_MENU));
        rows.add(TOGGLE_SPLIT);
        rows.add(OPEN_BESIDE);
        rows.add(STOP);
        return rows;
    }

    /** The Session menu's Branch submenu: the shown session's review and its ways back (smoke S13 of the M6 checks). */
    static final String BRANCH_MENU = "ade.menu.branch";

    /** The Session menu's Pull Request submenu. */
    static final String PR_MENU = "ade.menu.pr";

    /** The Session menu's Plan and Turn submenu: the transcript cards' commands (KBD-01). */
    static final String CARDS_MENU = "ade.menu.cards";

    /** The Session menu's Mode and Model submenu: the focused chat's mode and model (docs/ade-sessions.md). */
    static final String AGENT_MENU = "ade.menu.agent";

    /** The Session menu's Worktrees submenu: Clean Up Worktrees… (G15). */
    static final String WORKTREES_MENU = "ade.menu.worktrees";

    /**
     * The Session menu's Go To submenu: the previous, next and next waiting session, the composer, and the previous and
     * next prompt in the transcript. Made so the menu keeps 20 rows with Mark Done, Open Beside and Worktrees (G11,
     * G15).
     */
    static final String GO_TO_MENU = "ade.menu.goTo";

    @Override
    public List<AdeChrome.MenuDef> menuSubmenus() {
        List<@Nullable String> branch =
                new ArrayList<>(List.of(SESSION_REVIEW, COPY_BRANCH, COMMIT, MERGE, CHERRY_PICK, PUSH));
        branch.add(null);
        branch.addAll(List.of(CHOOSE_PLACE, HAND_OFF_TO_WORKTREE, HAND_OFF_TO_PROJECT));
        branch.add(null);
        branch.add(SESSION_OPEN_IN_IDE);
        List<@Nullable String> cards = new ArrayList<>(List.of(IMPLEMENT_PLAN, APPROVE_PLAN, REJECT_PLAN, OPEN_PLAN));
        cards.add(null);
        cards.addAll(List.of(REVIEW_TURN, UNDO_TURN, RETRY_TURN, REWIND)); // Rewind here keeps the menu at 20 rows
        cards.add(null);
        cards.add(FIND_IN_TRANSCRIPT);
        cards.add(null); // the transcript's view, its export and copy (G9), here so the Session menu keeps 20 rows
        cards.addAll(List.of(VIEW_NORMAL, VIEW_EVERY_STEP, VIEW_SUMMARY));
        cards.add(null);
        cards.addAll(List.of(EXPORT_TRANSCRIPT, COPY_TRANSCRIPT_MARKDOWN));
        List<@Nullable String> goTo = new ArrayList<>(List.of(PREVIOUS_CHAT, NEXT_CHAT, NEXT_WAITING, FOCUS_CHAT));
        goTo.add(null); // Previous and Next Prompt walk the shown transcript (docs/ade-history.md); here, not in Plan
        goTo.addAll(List.of(PREVIOUS_PROMPT, NEXT_PROMPT)); // and Turn, so that submenu keeps 14 rows
        return List.of(
                new AdeChrome.MenuDef(BRANCH_MENU, branch),
                new AdeChrome.MenuDef(
                        PR_MENU,
                        new ArrayList<>(List.of(
                                OPEN_PR,
                                FIX_CHECKS,
                                REFRESH_PR,
                                AUTOFIX_TOGGLE,
                                AUTOFIX_FIX_ANYWAY,
                                AUTOFIX_TURN_OFF_ALL))),
                new AdeChrome.MenuDef(CARDS_MENU, cards),
                new AdeChrome.MenuDef(AGENT_MENU, agentRows()),
                new AdeChrome.MenuDef(WORKTREES_MENU, new ArrayList<>(List.of(CLEANUP_WORKTREES))),
                new AdeChrome.MenuDef(GO_TO_MENU, goTo));
    }

    private static List<@Nullable String> agentRows() {
        List<@Nullable String> rows = new ArrayList<>(List.of(SELECT_MODE, CYCLE_MODE));
        rows.add(null);
        rows.add(SELECT_MODEL);
        rows.add(CONTEXT_USAGE);
        rows.add(AdeSessionCosts.SESSION); // what the session's processes use (T6)
        rows.add(AdeSessionCosts.ALL);
        rows.add(null);
        rows.addAll(List.of(AdeMcpServers.COMMAND, AdeSessionFolders.ADD, AdeSessionFolders.REMOVE)); // G17, G16
        return rows;
    }

    /** Every command row of the Session menu and its submenus, separators and submenu rows left out (tests). */
    List<String> allMenuCommands() {
        List<String> out = new ArrayList<>();
        java.util.function.Consumer<List<@Nullable String>> add = rows -> {
            for (String row : rows) {
                if (row != null
                        && !row.equals(AdeChrome.submenu(BRANCH_MENU))
                        && !row.equals(AdeChrome.submenu(PR_MENU))
                        && !row.equals(AdeChrome.submenu(CARDS_MENU))
                        && !row.equals(AdeChrome.submenu(AGENT_MENU))
                        && !row.equals(AdeChrome.submenu(WORKTREES_MENU))
                        && !row.equals(AdeChrome.submenu(GO_TO_MENU))) {
                    out.add(row);
                }
            }
        };
        add.accept(menuRows());
        for (AdeChrome.MenuDef sub : menuSubmenus()) {
            add.accept(sub.rows());
        }
        return out;
    }

    @Override
    public boolean mayClose() {
        int working = working();
        if (working > 0
                && !Confirm.ask(
                        window,
                        tr("ade.close.working.title"),
                        tr(working == 1 ? "ade.close.working.message.one" : "ade.close.working.message.many", working),
                        tr("ade.close.working.action"))) {
            return false;
        }
        // The side panes' terminals end with the window, as an IDE window's do: asked first (round 2, K1).
        List<String> busy = panes.busyTerminals(null);
        return busy.isEmpty()
                || Confirm.ask(
                        window, TerminalCoordinator.endTerminalsQuestion(busy, tr("terminal.closeWindow.confirm")));
    }

    /** What the side panes' terminals are running, "title (program)" each: for the IDE's quit question (K1). */
    List<String> busyTerminals() {
        return disposed() ? List.of() : panes.busyTerminals(null);
    }

    /** Says {@code text} in the window's status line: the tray icon's word that none came (docs/ade-tray.md). */
    void say(String text) {
        echo.say(text);
    }

    /** The tray icon's menu chose session {@code id}: the window comes forward on it (docs/ade-tray.md). */
    void openFromTray(String id) {
        if (!disposed()) {
            attention.openFromNotification(id);
        }
    }

    /** How many of the chats run here have a turn running. */
    int working() {
        return lifecycle.working();
    }

    @Override
    public void dispose() {
        if (!lifecycle.markDisposed()) {
            return;
        }
        // Every step runs even when one throws: else agents and terminals would outlive the window (round 2, K4).
        CloseSteps steps = new CloseSteps();
        steps.run(logs::flushAll); // what the chats showed since the last write reaches their logs
        AdeTranscript shown = sides.focused.view;
        if (shown != null) {
            steps.run(shown::detach);
        }
        steps.run(sides::clearParked);
        steps.run(idle::stop);
        steps.run(costs::dispose); // the Activity sampler, if a popover was open (T6)
        AdeProjectWizards madeWizards = wizards;
        if (madeWizards != null) {
            steps.run(madeWizards::shutdown); // a Maven generation still running stops with the window
        }
        AdeActivityPopover shownActivity = activity;
        if (shownActivity != null) {
            steps.run(shownActivity::hide);
        }
        steps.run(panes::dispose);
        AdeObjectives watched = objectives;
        AdeHybrid strips = hybrid;
        if (strips != null) {
            steps.run(strips::dispose); // C12: no window keeps the strip of agents that are gone
        }
        if (watched != null) {
            steps.run(watched::dispose);
        }
        steps.run(diffMemory.aiReviews::stopAll); // a review's agent does not outlive its window
        AdeJump jumped = jump;
        if (jumped != null) {
            steps.run(jumped::dispose); // the jump's search of the folder's code (T5)
        }
        AdeDebugStops stops = debugStops;
        debugStops = null;
        if (stops != null) {
            steps.run(stops::dispose);
        }
        steps.run(paneServices::dispose);
        steps.run(readyToMerge::dispose);
        steps.run(planUsage::dispose);
        steps.run(sides.focused.header::dispose); // the state pills' clocks (P9)
        steps.run(sides.parked.header::dispose);
        steps.run(motion::dispose); // the window's motion clock (P11)
        steps.run(pr::dispose);
        steps.run(this::unfollowBusy);
        steps.run(chatActions::disposeQueues); // a queued prompt never goes to an agent the window stops
        lifecycle.stopChats(steps); // forgotten, then their agents stop (ADE review 2026-12, M1)
        records.stop(steps);
        Runnable unlisten = unlistenProjects;
        if (unlisten != null) {
            unlistenProjects = null;
            steps.run(unlisten);
        }
        steps.run(uninstallTerminalReads);
        steps.run(owner::shutdown);
        steps.rethrow();
    }

    /**
     * Gives the sidebar the IDE's project list and the projects an IDE window shows now; the list places the chats again
     * only when either changed. FX thread.
     */
    void projectsChanged() {
        if (disposed()) {
            return;
        }
        hybridChanged(); // C12: a window opened or closed
        Set<String> open = new HashSet<>();
        for (MainController mc : windows.liveControllers()) {
            if (mc.windowProject != null) {
                open.add(mc.windowProject.id());
            }
        }
        list.setProjects(shared.projects().list(), open);
    }

    // --- the list's actions --------------------------------------------------------------------------------------

    private enum SessionCatalogActions {
        OPEN,
        RENAME,
        ARCHIVE,
        PIN,
        UNREAD,
        DONE,
        OPEN_BESIDE,
        DELETE
    }

    private void onSelected(SessionCatalogActions action) {
        SessionRecord r = list.selected();
        if (r == null) {
            echo.say(tr("ade.session.noneSelected"));
            return;
        }
        switch (action) {
            case OPEN -> open(r);
            case RENAME -> rename(r);
            case ARCHIVE -> archive(r, !r.archived());
            case PIN -> update(r.id(), x -> x.withPinned(!x.pinned()));
            case UNREAD -> update(r.id(), x -> x.withUnread(!x.unread()));
            case DONE -> toggleDone(r);
            case OPEN_BESIDE -> openBeside(r);
            case DELETE -> delete(r);
        }
    }

    private AdeSessionList.Actions listActions() {
        return new AdeSessionList.Actions() {
            @Override
            public void selected(@Nullable SessionRecord record) {
                if (record == null) {
                    showEmpty();
                } else {
                    show(record);
                }
            }

            @Override
            public void changed(SessionRecord record) {
                if (!(covered(sides.focused.center) && record.id().equals(sides.focused.shownId))) {
                    // else the start screen or Mission Control stays, with what is typed in it: uncovered shows it
                    show(record);
                }
            }

            @Override
            public void open(SessionRecord record) {
                AdeSessions.this.open(record);
            }

            @Override
            public void rename(SessionRecord record) {
                AdeSessions.this.rename(record);
            }

            @Override
            public void archive(SessionRecord record, boolean archived) {
                AdeSessions.this.archive(record, archived);
            }

            @Override
            public void delete(SessionRecord record) {
                AdeSessions.this.delete(record);
            }

            @Override
            public void togglePin(SessionRecord record) {
                update(record.id(), x -> x.withPinned(!x.pinned()));
            }

            @Override
            public void toggleUnread(SessionRecord record) {
                update(record.id(), x -> x.withUnread(!x.unread()));
            }

            @Override
            public void toggleDone(SessionRecord record) {
                AdeSessions.this.toggleDone(record);
            }

            @Override
            public void openBeside(SessionRecord record) {
                AdeSessions.this.openBeside(record);
            }

            @Override
            public void toggleAutofix(SessionRecord record) {
                if (record.id().equals(shownId())) {
                    pr.toggleAutofix();
                }
            }

            @Override
            public boolean autofixOn(SessionRecord record) {
                return pr.autofix.on(record.id());
            }

            @Override
            public void costTip(SessionRecord record, Consumer<String> show) {
                costs.rowTip(record.id(), show); // never starts the sampler: one sample at most (T6, D5)
            }

            @Override
            public void newSession() {
                AdeSessions.this.newSession();
            }

            @Override
            public void newSessionIn(AdeSessionList.Group group) {
                AdeSessions.this.newSessionIn(group);
            }

            @Override
            public void newSideSession(SessionRecord record) {
                sideSessions.newSideSession(record);
            }

            @Override
            public void openInIde(AdeSessionList.Group group) {
                openGroupInIde(group);
            }

            @Override
            public void addAsProject(AdeSessionList.Group group) {
                AdeSessions.this.addAsProject(group);
            }

            @Override
            public void showProposal(SessionRecord parent, String proposalId) {
                show(parent);
                AdeTranscript view = shownTranscript();
                if (view != null) {
                    view.jumpToProposal(proposalId);
                }
            }

            @Override
            public void startProposal(SessionRecord parent, String proposalId) {
                proposals.start(parent.id(), proposalId);
            }

            @Override
            public void dismissProposal(SessionRecord parent, String proposalId) {
                proposals.dismiss(parent.id(), proposalId);
            }

            @Override
            public void showPr(SessionRecord record) {
                // The row was selected, so the chat is shown and the watch follows it: the PR pane shows its pull
                // request.
                CommandRegistry r = registry;
                if (r != null && !"pr".equals(panes.shown())) {
                    r.run(AdeWindow.paneCommand("pr"));
                }
            }
        };
    }

    /** Runs {@code action} on the project or folder of the sidebar's row; says so when there is none. */
    private void onGroup(Consumer<AdeSessionList.Group> action) {
        AdeSessionList.Group g = list.focusedGroup();
        if (g == null) {
            echo.say(tr("ade.sessions.noHeading"));
            return;
        }
        action.accept(g);
    }

    /**
     * New session in {@code group}'s project or folder, the focus in First prompt: its +, its menu's New Session Here,
     * the command.
     */
    void newSessionIn(AdeSessionList.Group group) {
        newSession(places(group, true));
    }

    /**
     * What the New session dialog's Project combo offers (docs/ade-projects.md, section 3): the IDE's projects and the
     * other folders in the sidebar's order, then the folders an IDE window has open that are neither, then no project.
     * Chosen: {@code from}'s, else the focused sidebar row's, else the shown chat's project or folder, else the window's
     * project, the IDE's active project, the project used last, else the first project.
     */
    AdeNewSessionDialog.Places places(AdeSessionList.@Nullable Group from, boolean toPrompt) {
        List<AdeNewSessionDialog.Choice> choices = new ArrayList<>();
        for (AdeSessionList.Group g : list.headings()) {
            Path f = AdeProjects.pathOf(g.folder());
            if (f != null) {
                choices.add(new AdeNewSessionDialog.Choice(g.name(), f, g.kind() == AdeSessionList.Kind.PROJECT));
            }
        }
        List<Path> suggested = suggestedFolders();
        for (Path f : suggested) {
            if (choices.stream().noneMatch(c -> c.is(f))) {
                choices.add(AdeNewSessionDialog.Choice.folder(f));
            }
        }
        AdeNewSessionDialog.Choice none = AdeNewSessionDialog.Choice.none();
        choices.add(none);
        AdeNewSessionDialog.Choice chosen = choiceFor(choices, from);
        if (chosen == null) {
            chosen = choiceFor(choices, list.focusedGroup());
        }
        String shown = sides.focused.shownId;
        if (chosen == null && shown != null) {
            chosen = record(shown).map(r -> choiceFor(choices, list.groupOf(r))).orElse(null);
        }
        if (chosen == null) { // the window's project, the IDE's active one, the one used last (UI/UX review V6)
            com.editora.config.Project active = shared.projects().active();
            chosen = AdeNewSessionDialog.Places.fallback(
                    choices,
                    java.util.Arrays.asList(
                            windowProject.get(),
                            active == null ? null : active.rootPath(),
                            AdeNewSessionDialog.recentFolder(records.all())));
        }
        return new AdeNewSessionDialog.Places(choices, chosen, toPrompt);
    }

    /** The combo's entry for {@code group}'s project or folder; null for none, or a heading that is neither. */
    private static AdeNewSessionDialog.@Nullable Choice choiceFor(
            List<AdeNewSessionDialog.Choice> choices, AdeSessionList.@Nullable Group group) {
        if (group == null) {
            return null;
        }
        return switch (group.kind()) {
            case NO_PROJECT ->
                choices.stream().filter(c -> c.folder() == null).findFirst().orElse(null);
            case PROJECT, FOLDER -> {
                Path f = AdeProjects.pathOf(group.folder());
                yield f == null
                        ? null
                        : choices.stream().filter(c -> c.is(f)).findFirst().orElse(null);
            }
            default -> null;
        };
    }

    /**
     * Adds {@code group}'s folder, an Other folders heading, to the IDE's projects, as the IDE's Open Folder would:
     * named for the folder, saved, and seen at once by every IDE window and this list, where its chats then list under
     * it (decision 2 of docs/ade-projects.md: the ADE never adds one unasked). The new project's heading is selected.
     */
    void addAsProject(AdeSessionList.Group group) {
        if (group.kind() != AdeSessionList.Kind.FOLDER) {
            echo.say(tr("ade.sessions.notAFolderHeading"));
            return;
        }
        Path root = AdeNewSessionDialog.folderOf(group.folder());
        if (root == null) {
            echo.say(tr("ade.sessions.folderGone", group.folder()));
            return;
        }
        String name = root.getFileName() == null
                ? root.toString()
                : root.getFileName().toString();
        com.editora.config.Project p = shared.projects().createOrGet(name, root);
        shared.saveProjectsQueued(); // the listener has refilled the list by now, as it does every IDE window's menus
        list.selectGroup(AdeSessionList.projectKey(p));
        echo.say(tr("ade.sessions.addedAsProject", p.name()));
    }

    /** Opens {@code group}'s project or folder in an IDE window (the window on it, opened when none is). */
    private void openGroupInIde(AdeSessionList.Group group) {
        if (group.folder().isBlank()) {
            echo.say(tr("ade.sessions.noFolder"));
            return;
        }
        com.editora.config.Project p = group.projectId() == null
                ? null
                : list.projects().stream()
                        .filter(x -> x.id().equals(group.projectId()))
                        .findFirst()
                        .orElse(null);
        Path root = p != null ? p.rootPath() : AdeNewSessionDialog.folderOf(group.folder());
        if (root == null) {
            echo.say(tr("ade.sessions.folderGone", group.folder()));
            return;
        }
        windows.showIde(root);
    }

    // --- showing a chat --------------------------------------------------------------------------------------------

    /**
     * Shows {@code record} in the middle column: its transcript when the chat runs (here or in an IDE window), else
     * what it is with an Open button — selecting a chat never starts an agent.
     */
    void show(SessionRecord record) {
        if (splitHint) {
            echo.say(null); // the split's "pick a session" hint is done (M6 smoke W5)
        }
        AdeChat chat = lifecycle.current(record);
        if (chat == null) {
            showClosed(record);
            return;
        }
        showChat(chat, record);
    }

    private void showChat(AdeChat chat, SessionRecord record) {
        if (shownOnOtherSide(chat.id)) {
            return;
        }
        AdeTranscript old = sides.focused.view;
        if (old != null && sides.focused.shownChat == chat && sides.focused.center.getCenter() == old) {
            return; // already shown (not while the start screen covers it: P5)
        }
        leave(sides.focused, chat);
        if (old != null) {
            old.detach();
        }
        keepDraft();
        followBusy(chat);
        AdeTranscript transcript = new AdeTranscript(chat.transcript(), loc -> {
            Path file = Path.of(loc.path());
            windows.openInIde(file, loc.line() == null ? 0 : loc.line());
        });
        // A file link shows its change in the Diff pane; Shift+click opens it in the IDE (ADE UI/UX review, C4).
        transcript.setOnShowChange(loc -> showChange(chat, loc));
        transcript.setOnOpenLink(this::openLink);
        transcript.setPlanHost(chatActions.planHost(chat));
        transcript.setSideNoteActions(sideNoteActions());
        transcript.setOnOpenDebug(this::showDebugPane); // a Paused card: the Debug pane on the stop (§2e)
        transcript.setProposalActions(proposals.actionsFor(chat.id)); // Start and Dismiss on a proposal (G7)
        transcript.setView(record.extras().transcriptView()); // as the session was last shown (G9)
        transcript.setAlwaysExpandWork(shared.getSettings().isAdeAlwaysExpandWork()); // before attach: no refilter
        transcript.setReadingWidth(readingWidth()); // P12
        transcript.setOnSelectChange(
                file -> { // a footer's file chip, after its Review (P2)
                    if (chat.id.equals(sides.focused.shownId)) {
                        panes.selectFile(file);
                    }
                });
        transcript.setOnRewind(turn -> chatActions.rewind(chat, turn));
        transcript.setRewindable(
                turn -> { // ↶ only for turns the rewind book knows (ADE UI/UX review, C7)
                    AgentRewindBook.Mark m = chat.agentSession().rewinds().mark(turn);
                    return m != null && !m.rewound();
                });
        AdeComposer composer = sides.focused.composer; // the side this transcript shows in
        transcript.setOnEditPrompt(
                text -> { // Edit on a prompt's hover row (docs/agent-message-hover.md)
                    composer.draft(text);
                    composer.focusInput();
                });
        transcript.setOnPinPrompt(text -> pin(chat, text)); // Pin to Decisions on a prompt's hover row (H9)
        transcript.setSteering(
                new AdeTranscript.Steering() { // Edit and rerun, Fork from here (H10)
                    @Override
                    public void rerun(int turn, String text) {
                        chatActions.rerun(chat, turn, text);
                    }

                    @Override
                    public String rerunHint() {
                        return AdeChatActions.rerunHint(chat);
                    }

                    @Override
                    public boolean canFork(int turn) {
                        return lifecycle.canForkAt(chat, turn);
                    }

                    @Override
                    public void fork(int turn) {
                        lifecycle.forkAt(chat, turn);
                    }
                });
        transcript.setOnStopSubagent(run -> chat.agentSession().cancelSubagent(run)); // Stop on a subagent's card
        transcript.turnCards().setAsker(new AdeRecapAsker(chatActions.recapHost(chat), text -> {
            composer.draft(text); // a recap reply that is not its label is read before Enter sends it (C22)
            composer.focusInput();
        }));
        transcript
                .turnCards()
                .setOnDraft(
                        text -> { // Ask the Agent to verify (H6): drafted, never sent (D5)
                            composer.draft(text);
                            composer.focusInput();
                        });
        transcript.setOnAvailabilityChanged(() -> {
            if (sides.focused.view == transcript) {
                availabilityChanged.run();
            }
        });
        transcript.attach();
        transcript.dock().setStuck(stuckCard(chat)); // a turn that looks stuck shows its card again (H7)
        VBox.setVgrow(transcript, Priority.ALWAYS);
        sides.focused.view = transcript;
        availabilityChanged.run();
        sides.focused.shows(chat.id);
        sides.focused.shownChat = chat;
        sinceYouLeft(sides.focused, chat, record);
        restoreDraft(chat.id);
        chatActions.follow(chat, sides.focused.composer); // its @ and / lists, prompts, queue, context and usage
        sides.focused.composer.setBusy(chat.transcript().busy());
        AgentSession running = chat.session;
        // A chat shown again while its Stop waits for the agent to start shows Stop waiting.
        sides.focused.composer.setStopping(chat.transcript().busy() && running != null && running.stopWaitsForStart());
        sides.focused.composer.setAgent(
                chat.ide != null ? tr("ade.composer.agentInIde", chat.agentName()) : chat.agentName());
        showChoices(sides.focused.composer, chat);
        places.show(sides.focused.composer, chat); // before its first prompt: where it runs (G18)
        sides.focused.center.setTop(sides.focused.top);
        sides.focused.center.setCenter(transcript);
        sides.focused.center.setBottom(sides.focused.composer);
        objectiveCards(); // under the header (O1)
        sides.focused.composer.setDock(transcript.dock()); // what blocks its agent docks on the composer (P3)
        AdePane.Context context = chat.context(record);
        sides.focused.header.show(record, context.folder()); // this side's header
        sides.focused.header.chapters().follow(transcript); // its Chapters list (G9)
        // On the other side's chat, followFocused points the panes and the watch at the focused side's.
        if (!sides.inParked()) {
            panes.followChat(context);
            prWatch.follow(record, context.folder());
        }
        showInTitle(record);
        if (record.unread()) {
            update(record.id(), r -> r.withUnread(false));
        }
        String waiting = unsent.remove(chat.id);
        if (waiting != null) {
            String typed = sides.focused.composer.text();
            sides.focused.composer.setText(typed.isBlank() ? waiting : typed + "\n\n" + waiting);
            echo.say(tr("ade.plan.notSent"));
        }
        chatLineFollows();
        splitTitles();
        idle.changed();
    }

    /**
     * A chat's line in the echo area ("Stopping the turn…", a refused mode) goes once neither side shows that chat
     * (ADE re-check 2026-12-11, observation 1).
     */
    private void chatLineFollows() {
        String focusedId = sides.focused.shownId;
        String otherId = sides.otherShownId();
        AdeChat focusedChat = focusedId == null ? null : chats.get(focusedId);
        AdeChat otherChat = otherId == null ? null : chats.get(otherId);
        owner.chatsShown(
                p -> (focusedChat != null && focusedChat.place == p) || (otherChat != null && otherChat.place == p));
    }

    private void showClosed(SessionRecord record) {
        if (shownOnOtherSide(record.id())) {
            return;
        }
        keepDraft();
        detachView();
        if (!sides.inParked()) {
            panes.followChat(previewContext(record)); // the folder panes show the folder the preview names (W4)
        }
        sides.focused.shows(record.id());
        // Shown read-only from its transcript log; Open, or a first prompt, resumes it (U17).
        // Open reads the record again: a pick on the chips since it showed is in it.
        sides.focused.header.chapters().follow(null); // the closed view's own line has its Chapters list
        AdePastChat past =
                logs.closedView(record, () -> open(record(record.id()).orElse(record)), view -> {
                    view.setView(record.extras().transcriptView());
                    view.setAlwaysExpandWork(shared.getSettings().isAdeAlwaysExpandWork()); // P2
                    view.setReadingWidth(readingWidth()); // P12
                    view.setProposalActions(proposals.actionsFor(record.id()));
                });
        VBox.setVgrow(past, Priority.ALWAYS);
        sides.focused.center.setTop(null);
        sides.focused.center.setCenter(past);
        restoreDraft(record.id());
        sides.focused.composer.setBusy(false);
        sides.focused.composer.setAgent(AcpAgentRegistry.from(record.agentId()).displayName());
        // Its model and mode, not the last chat's (or none, on the first chat the window shows).
        showChoices(sides.focused.composer, record);
        places.show(sides.focused.composer, null);
        sides.focused.center.setBottom(sides.focused.composer);
        objectiveCards(); // over the read-only view, which has its own header (O1)
        showInTitle(record);
        chatLineFollows();
        splitTitles();
        idle.changed();
    }

    /** Whether the empty state shown is the first run's, with the recent projects (no session at all; G18). */
    private boolean firstRunShown;

    /** The empty state's place for the first run's recent projects, while it shows; filled once they are read. */
    private @Nullable VBox recentProjects;

    /**
     * Fills the empty state's recent projects (G18) when the ADE has no session at all, once the catalog has said so,
     * or empties them once one exists. Changed in place: the empty state is not made again, so nothing in it (the
     * AI-off card, a focused button) is replaced under the user. FX thread.
     */
    private void fillRecent() {
        VBox recent = recentProjects;
        if (recent == null || sides.focused.shownId != null || sides.focused.view != null) {
            return; // no empty state shown: the next one fills its own
        }
        boolean first = listedOnce && records.all().isEmpty();
        if (first == firstRunShown) {
            return;
        }
        firstRunShown = first;
        if (!first) {
            recent.getChildren().clear();
            recent.setVisible(false);
            recent.setManaged(false);
            return;
        }
        List<com.editora.config.Project> projects = shared.projects().list();
        List<Path> files = List.copyOf(shared.recentFiles().getList());
        AdeRecentProjects.load(projects, files, rows -> {
            if (recentProjects == recent && firstRunShown && !disposed()) { // still the first run's empty state
                recent.getChildren()
                        .setAll(AdeRecentProjects.section(
                                rows, this::newSessionAt, this::otherFolder, this::newProject));
                recent.setVisible(true);
                recent.setManaged(true);
            }
        });
    }

    /** Test seam: asks for Other folder…'s folder over a window, as the New session dialog's does. */
    Function<@Nullable Window, java.io.@Nullable File> chooseFolder = w -> {
        javafx.stage.DirectoryChooser chooser = new javafx.stage.DirectoryChooser();
        chooser.setTitle(tr("ade.newSession.project"));
        return chooser.showDialog(w);
    };

    /**
     * The first-run screen's pick (G18): New session on {@code folder}, the keys in First prompt, as a project
     * heading's + starts one. A folder that is no project is offered as a plain folder.
     */
    void newSessionAt(Path folder) {
        AdeNewSessionDialog.Places all = places(null, true);
        List<AdeNewSessionDialog.Choice> choices = new ArrayList<>(all.choices());
        AdeNewSessionDialog.Choice chosen =
                choices.stream().filter(c -> c.is(folder)).findFirst().orElse(null);
        if (chosen == null) {
            chosen = AdeNewSessionDialog.Choice.folder(folder);
            choices.add(0, chosen);
        }
        newSession(new AdeNewSessionDialog.Places(choices, chosen, true));
    }

    /** The first-run screen's Other folder…: a folder chooser, then New session on the folder picked. */
    private void otherFolder() {
        java.io.File picked = chooseFolder.apply(window);
        if (picked != null) {
            newSessionAt(picked.toPath().toAbsolutePath().normalize());
        }
    }

    // --- New Project (docs/ade-projects.md, "New Project") ---------------------------------------------------------

    /** The IDE's New Project wizards over this window, built by the first New Project that runs one. */
    private @Nullable AdeProjectWizards wizards;

    /** {@code ade.newProject}: the New Project form; the project it makes gets the start screen ({@link #projectCreated}). */
    void newProject() {
        if (disposed()) {
            return;
        }
        new AdeNewProject(newProjectHost()).show();
    }

    /**
     * A project New Project made: the echo area says so, its heading is selected and the start screen shows on it, the
     * focus in the prompt, as New Session Here on its heading does.
     */
    void projectCreated(com.editora.config.Project project, String note) {
        if (disposed()) {
            return;
        }
        projectsChanged(); // listed now, not at the project list's next change
        list.selectGroup(AdeSessionList.projectKey(project));
        newSessionInProject(project);
        echo.say(note);
    }

    /** New Session in {@code project}: the start screen with it chosen, even while the sidebar folds it away. */
    private void newSessionInProject(com.editora.config.Project project) {
        AdeNewSessionDialog.Places base = places(null, true);
        Path root = project.rootPath();
        if (root == null) {
            newSession(base);
            return;
        }
        AdeNewSessionDialog.Choice chosen = base.choices().stream()
                .filter(c -> c.is(root))
                .findFirst()
                .orElse(new AdeNewSessionDialog.Choice(project.name(), root, true));
        newSession(new AdeNewSessionDialog.Places(base.choices(), chosen, true));
    }

    /** Where a new project goes by default: beside the window's project, else the IDE's active one, else home. */
    Path suggestedProjectParent() {
        Path at = windowProject.get();
        if (at == null) {
            com.editora.config.Project active = shared.projects().active();
            at = active == null || active.remote() ? null : active.rootPath();
        }
        Path parent = at == null ? null : at.toAbsolutePath().normalize().getParent();
        return parent != null ? parent : Path.of(System.getProperty("user.home", "."));
    }

    /** The IDE's New Project wizards over this window, built on first use. */
    AdeProjectWizards wizards() {
        AdeProjectWizards w = wizards;
        if (w == null) {
            w = new AdeProjectWizards(new AdeProjectWizards.Host() {
                @Override
                public SharedConfig shared() {
                    return shared;
                }

                @Override
                public KeymapManager keymap() {
                    return keymap;
                }

                @Override
                public @Nullable OverlayHost overlay() {
                    return overlay;
                }

                @Override
                public javafx.stage.@Nullable Stage stage() {
                    return window instanceof javafx.stage.Stage s ? s : null;
                }

                @Override
                public AdeWindow.Echo echo() {
                    return echo;
                }

                @Override
                public com.editora.template.@Nullable TemplateRegistry openTemplates() {
                    return windows.openTemplates();
                }

                @Override
                public void openUrl(String url) {
                    windows.openUrlFromAde(url);
                }
            });
            wizards = w;
        }
        return w;
    }

    private AdeNewProject.Host newProjectHost() {
        return new AdeNewProject.Host() {
            @Override
            public @Nullable OverlayHost overlay() {
                return overlay;
            }

            @Override
            public KeymapManager keymap() {
                return keymap;
            }

            @Override
            public com.editora.config.Settings settings() {
                return shared.getSettings();
            }

            @Override
            public com.editora.config.ProjectManager projects() {
                return shared.projects();
            }

            @Override
            public void saveProjects() {
                shared.saveProjectsQueued();
            }

            @Override
            public Path suggestedParent() {
                return suggestedProjectParent();
            }

            @Override
            public java.io.@Nullable File chooseFolder(Path start) {
                javafx.stage.DirectoryChooser chooser = new javafx.stage.DirectoryChooser();
                chooser.setTitle(tr("ade.newProject.location"));
                java.io.File at = TemplateCoordinator.nearestFolder(start);
                if (at != null) {
                    chooser.setInitialDirectory(at);
                }
                return chooser.showDialog(window);
            }

            @Override
            public AdeWindow.Echo echo() {
                return echo;
            }

            @Override
            public void startWizard(AdeNewProject.Kind kind, Path parent, Consumer<com.editora.config.Project> made) {
                wizards().start(kind, parent, made);
            }

            @Override
            public void created(com.editora.config.Project project, String note) {
                projectCreated(project, note);
            }
        };
    }

    /** The transcript every unopened chat's preview gives the panes: empty, as nothing of the chat runs here. */
    private final TranscriptModel previewTranscript = new TranscriptModel();

    /**
     * What the side panes follow while an unopened chat's preview shows: its folder and record, no session (M6 Windows
     * smoke W4: Files, Run / Test and Problems said no session was open beside a preview that names the folder).
     */
    private AdePane.Context previewContext(SessionRecord record) {
        return new AdePane.Context(previewTranscript, AdeChat.folderOf(record), null, record);
    }

    private void showEmpty() {
        closeReview(); // nothing to review
        keepDraft();
        detachView();
        sides.focused.shows(null);
        objectiveCards();
        places.show(sides.focused.composer, null);
        Region keymapCard = shared.getSettings().isKeymapChosen()
                ? null
                : AdeEmptyStates.keymapCard(keymap.activeName(), windows::chooseKeymapFromAde);
        // The first run (G18): no session at all, once the catalog has said so, lists the recent IDE projects.
        VBox recent = new VBox();
        recent.setVisible(false);
        recent.setManaged(false);
        recentProjects = recent;
        firstRunShown = false;
        // The start screen (P5): what the empty state was, with the composer to start a session by typing.
        AdeStartScreen screen = startScreen();
        screen.uncover();
        screen.refreshPlaces(places(null, false));
        screen.firstRun(
                firstRun.card(true, tools -> echo.say(tr(tools ? "ade.ai.turnedOnWithTools" : "ade.ai.turnedOn"))),
                recent,
                firstRun.agentsLine(),
                keymapCard);
        screen.sessions(records.all(), System.currentTimeMillis());
        fillRecent();
        sides.focused.center.setTop(null);
        sides.focused.center.setCenter(screen);
        sides.focused.center.setBottom(null);
        showInTitle(null);
        chatLineFollows();
        splitTitles();
        idle.changed();
    }

    /** Whether {@code side}'s middle column shows the start screen or Mission Control over a session. */
    private boolean covered(BorderPane side) {
        AdeStartScreen start = startScreens.get(side);
        AdeMissionControl mission = missionControls.get(side);
        return (start != null && start.covering() && side.getCenter() == start)
                || (mission != null && mission.covering() && side.getCenter() == mission);
    }

    /** Each side's Mission Control, by the side's middle column: made the first time it shows, kept after (O7). */
    private final Map<BorderPane, AdeMissionControl> missionControls = new java.util.IdentityHashMap<>();

    /** The focused side's Mission Control, or null while objectives are off or it never showed (tests). */
    @Nullable
    AdeMissionControl missionControl() {
        return missionControls.get(sides.focused.center);
    }

    /**
     * Mission Control (O7) over the focused side: it covers the session or the start screen shown there until an
     * objective is opened or Esc puts it back. The keyboard goes to its search.
     */
    void showMissionControl() {
        AdeObjectives watched = objectives;
        if (watched == null || disposed()) {
            return;
        }
        closeReview(); // review mode hides the middle column it would cover (P8): it gives way
        BorderPane side = sides.focused.center;
        AdeMissionControl mission =
                missionControls.computeIfAbsent(side, s -> new AdeMissionControl(missionHost(watched)));
        if (side.getCenter() != mission) {
            AdeStartScreen start = startScreens.get(side);
            if (start != null && side.getCenter() == start && start.covering()) {
                start.goBack(); // the start screen over a session: that session is what Mission Control covers
            }
            String shown = sides.focused.shownId;
            String title = shown == null
                    ? null
                    : record(shown).map(AdeSessionList::titleOf).orElse(tr("ade.session.untitled"));
            AdeComposer composer = sides.focused.composer;
            SessionRecord before = shown == null ? null : record(shown).orElse(null);
            mission.cover(side, title, () -> {
                if (shown != null) {
                    uncovered(side, shown, before);
                }
                if (side.getBottom() == composer) {
                    composer.focusInput();
                }
            });
        } else {
            mission.refresh();
        }
        mission.focusSearch();
    }

    /** The objectives changed: each Mission Control shown lists them again (O7). */
    private void missionControlsChanged() {
        for (AdeMissionControl mission : missionControls.values()) {
            if (mission.getScene() != null) {
                mission.refresh();
            }
        }
    }

    /** What Mission Control asks of the window (O7). */
    private AdeMissionControl.Host missionHost(AdeObjectives watched) {
        return new AdeMissionControl.Host() {
            @Override
            public List<com.editora.objective.Objective> objectives() {
                return watched.every();
            }

            @Override
            public String projectOf(com.editora.objective.Objective o) {
                return placeName(o.projectFolder());
            }

            @Override
            public String branchOf(com.editora.objective.Objective o) {
                return watched.branchOf(o);
            }

            @Override
            public String endingOf(com.editora.objective.Objective o) {
                return watched.ending(o);
            }

            @Override
            public int sharedFilesOf(com.editora.objective.Objective o) {
                return com.editora.objective.ConflictRadar.changed(
                        watched.coordination().overlaps(o));
            }

            @Override
            public void open(com.editora.objective.Objective o) {
                watched.open(o.id(), AdeObjectives.Focus.OVERVIEW, "");
            }

            @Override
            public void openDecision(com.editora.objective.Objective o, String decisionId) {
                watched.open(o.id(), AdeObjectives.Focus.DECISION, decisionId);
            }

            @Override
            public void answer(
                    com.editora.objective.Objective o,
                    com.editora.objective.Decision d,
                    com.editora.objective.Decision.Status status,
                    String text) {
                watched.answer(o, d, status, text);
            }

            @Override
            public long now() {
                return System.currentTimeMillis();
            }

            @Override
            public String keptFilter() {
                return watched.missionFilter();
            }

            @Override
            public boolean keptDense() {
                return watched.missionDense();
            }

            @Override
            public void keep(AdeMissionControl.Filter filter, boolean dense) {
                watched.keepMission(filter.name(), dense);
            }

            @Override
            public void metrics(
                    java.util.function.Consumer<java.util.Map<String, com.editora.objective.ObjectiveMetrics>> then) {
                watched.metrics(then);
            }
        };
    }

    /** Each side's start screen, by the side's middle column: made the first time it shows, kept after (P5). */
    private final Map<BorderPane, AdeStartScreen> startScreens = new java.util.IdentityHashMap<>();

    /** The focused side's start screen. */
    AdeStartScreen startScreen() {
        return startScreens.computeIfAbsent(sides.focused.center, side -> {
            Settings s = shared.getSettings();
            AdeNewSessionDialog.StartModel model = new AdeNewSessionDialog.StartModel(
                    places(null, false),
                    AcpAgentRegistry.from(s.getAgentClient()),
                    folder -> AdeWorktreeChoice.remembered(records.all(), folder)
                            .withPrefix(AgentWorktrees.prefixOf(shared.getSettings())),
                    agent -> AdeAgentChoices.offer(shared.getSettings(), agent));
            return new AdeStartScreen(startHost(), model, firstRun);
        });
    }

    /** What the start screens ask of the window (P5). */
    private AdeStartScreen.Host startHost() {
        return new AdeStartScreen.Host() {
            @Override
            public AdeNewSessionDialog.Places places() {
                return AdeSessions.this.places(null, false);
            }

            @Override
            public boolean objectives() {
                return objectives != null;
            }

            @Override
            public AdeObjectiveComposer.@Nullable Recipes recipes() {
                return recipes;
            }

            @Override
            public void saveDraft(Path folder, AdeObjectives.Draft draft) {
                AdeObjectives o = objectives;
                if (o != null) {
                    o.saveDraft(folder.toString(), draft); // C2
                }
            }

            public void start(AdeNewSessionDialog.Request request, AdeChatLifecycle.WorktreeRefused refused) {
                lifecycle.start(request, null, null, refused);
            }

            @Override
            public boolean moreOptions(
                    AdeNewSessionDialog.Places offered,
                    AcpAgentRegistry.AgentDef agent,
                    String draft,
                    List<AgentMention> attachments) {
                return askInDialog(
                        new AdeNewSessionDialog.Places(offered.choices(), offered.chosen(), true),
                        agent,
                        draft,
                        attachments);
            }

            @Override
            public void open(SessionRecord record) {
                openFromStart(record);
            }

            @Override
            public java.io.@Nullable File chooseFolder() {
                return AdeSessions.this.chooseFolder.apply(window);
            }

            @Override
            public void newProject() {
                AdeSessions.this.newProject();
            }

            @Override
            public @Nullable List<String> agentsFound() {
                return firstRun.found();
            }

            @Override
            public void pickIssue(Path folder, Consumer<AgentMention> picked) {
                AdeIssuePicker.show(window, folder, forge, picked);
            }
        };
    }

    /** The catalog was listed: each start screen shown lists its sessions again (P5). */
    private void startScreensListed() {
        long now = System.currentTimeMillis();
        for (AdeStartScreen screen : startScreens.values()) {
            if (screen.getScene() != null) {
                screen.sessions(records.all(), now);
            }
        }
    }

    /**
     * A session card of the start screen: shows {@code record} as its sidebar row does, and the keyboard goes to its
     * composer (or the list, for a session not running). The session the screen covers comes back as it was.
     */
    private void openFromStart(SessionRecord record) {
        AdeStartScreen screen = startScreens.get(sides.focused.center);
        if (screen != null && screen.covering() && record.id().equals(sides.focused.shownId)) {
            screen.goBack();
            return;
        }
        SessionRecord selected = list.selected();
        if (selected != null && selected.id().equals(record.id())) {
            show(record(record.id()).orElse(record)); // selected already: the list hears no change
        } else if (!list.select(record.id())) {
            show(record(record.id()).orElse(record)); // a filter hides its row
        }
        attention.focusChat();
    }

    /**
     * New Session (P5): the start screen in the focused side, on {@code places}' project, the keyboard in its field.
     * Over a session shown there it covers it until a session starts or Esc puts it back.
     */
    private void showStart(AdeNewSessionDialog.Places places) {
        closeReview(); // review mode hides the middle column the screen would cover (P8): it gives way
        AdeStartScreen screen = startScreen();
        String shown = sides.focused.shownId;
        if (shown == null) {
            if (sides.focused.center.getCenter() != screen) {
                showEmpty();
            }
        } else {
            BorderPane side = sides.focused.center;
            AdeComposer composer = sides.focused.composer;
            SessionRecord covered = record(shown).orElse(null);
            String title = covered == null ? tr("ade.session.untitled") : AdeSessionList.titleOf(covered);
            screen.sessions(records.all(), System.currentTimeMillis());
            screen.dropRecentProjects(); // the first run's list, from an empty state shown before any session (G18)
            screen.cover(side, title, () -> {
                uncovered(side, shown, covered);
                if (side.getBottom() == composer) {
                    composer.focusInput();
                }
            });
        }
        screen.choose(places);
        screen.focusInput();
    }

    /**
     * The start screen or Mission Control over session {@code id} on {@code side} was put back: the session shows as it is now when its
     * record is no longer {@code before}, the one it was covered with, and what it did meanwhile is seen.
     */
    private void uncovered(BorderPane side, String id, @Nullable SessionRecord before) {
        SessionRecord now = record(id).orElse(null);
        if (now == null || now.equals(before) || side != sides.focused.center || !id.equals(sides.focused.shownId)) {
            return;
        }
        show(now);
        if (now.unread() && sides.focused.shownChat != null) { // show leaves it for a chat whose transcript is back
            update(id, r -> r.withUnread(false));
        }
    }

    @Override
    public void settingsApplied() {
        AdeMotion.setReduceMotion(shared.getSettings().isAdeReduceMotion()); // "Reduce motion in the ADE" (P11)
        if (!disposed()) {
            AdeTray.get().settingsApplied(shared.getSettings()); // "Show an icon in the system tray" turned on or off
        }
        firstRun.refresh(); // AI turned on or off here or in an IDE window: the empty state's card follows
        CommandTips.refresh(); // the composer chips' chords follow a keymap switch (C19)
        if (!disposed()) {
            for (AdeChat chat : List.copyOf(chats.values())) {
                AgentSession s = chat.session;
                if (s != null) {
                    holdAwake(s); // keep-awake turned on or off while a turn runs (W4)
                }
            }
        }
        if (!disposed()) {
            boolean expand = shared.getSettings().isAdeAlwaysExpandWork();
            double reading = readingWidth();
            for (AdeTranscript view : java.util.Arrays.asList(sides.focused.view, sides.parked.view)) {
                if (view != null) {
                    view.setAlwaysExpandWork(expand); // "Always expand the agent's work" turned on or off (P2)
                    view.motionChanged(); // "Reduce motion in the ADE" turned on or off (P11)
                    view.setReadingWidth(reading); // "Reading width" changed (P12)
                }
            }
        }
        if (!disposed()) {
            list.setNewSessionChord(keymap.displayChord(NEW_SESSION)); // a keymap switch (P15)
            list.setDigitChord(keymap.chordFor(GO_TO_SESSION + 1));
            list.chordsChanged(); // the row actions' tooltips (P6)
        }
        if (!disposed() && sides.focused.shownId == null) {
            showEmpty(); // the New session chord, and the keymap question once it is answered
        }
        if (!disposed() && sides.middle.isOpen() && sides.parked.shownId == null) {
            onParked(this::showEmpty);
        }
    }

    private void detachView() {
        leave(sides.focused, null);
        sides.focused.shownChat = null;
        sides.focused.composer.unfollow(); // what is attached waits for the chat it was attached for
        unfollowBusy();
        AdeTranscript old = sides.focused.view;
        if (old != null) {
            old.detach();
            sides.focused.view = null;
            availabilityChanged.run();
        }
        sides.focused.header.show(null, null); // this side's header
        if (!sides.inParked()) { // the PR watch and the panes follow the focused side only
            panes.follow(null);
            prWatch.follow(null, null);
        }
    }

    /**
     * {@code side} stops showing its chat ({@code next} is shown in its place, null for none): the chat keeps where it
     * was, for its Since you left line when it is shown again (H12), and the side's line goes.
     */
    private void leave(AdeChatSide side, @Nullable AdeChat next) {
        dropSince(side);
        AdeChat was = side.shownChat;
        if (was != null && was != next) {
            was.awayTurn = was.transcript().turn();
            was.awayBusy = was.transcript().busy();
        }
    }

    /**
     * {@code chat} is shown on {@code side} again: when it changed while it was not, one line over its transcript says
     * what (H12: turns ended, files changed, the newest chip, what waits on you); where it was is then forgotten.
     */
    private void sinceYouLeft(AdeChatSide side, AdeChat chat, SessionRecord record) {
        int away = chat.awayTurn;
        chat.awayTurn = -1;
        if (away < 0) {
            return;
        }
        TranscriptModel model = chat.transcript();
        AdeSinceYouLeft.Waiting waiting;
        if (model.pendingPermissions() > 0) {
            waiting = AdeSinceYouLeft.Waiting.ANSWER;
        } else if (model.planWaits()) {
            waiting = AdeSinceYouLeft.Waiting.PLAN;
        } else if (looksStuck.stuck(chat.id) != null) {
            waiting = AdeSinceYouLeft.Waiting.STUCK;
        } else if (record.status() == SessionRecord.Status.FAILED && !model.busy()) {
            waiting = AdeSinceYouLeft.Waiting.FAILED;
        } else {
            waiting = AdeSinceYouLeft.Waiting.NONE;
        }
        AdeSinceYouLeft.Summary s = AdeSinceYouLeft.since(
                model.entries(), away, chat.awayBusy, model.turn(), model.busy(), model.lastReply(), waiting);
        if (s == null) {
            return;
        }
        javafx.scene.Node strip = AdeSinceYouLeft.strip(s, () -> dropSince(side));
        side.since = strip;
        side.top.getChildren().add(strip);
    }

    /** Takes {@code side}'s Since you left line away, if it shows one. */
    private static void dropSince(AdeChatSide side) {
        javafx.scene.Node strip = side.since;
        if (strip != null) {
            side.top.getChildren().remove(strip);
            side.since = null;
        }
    }

    /**
     * The composer's Send/Stop follows the shown chat's turns from its transcript: a chat an IDE window runs tells
     * the ADE nothing else, so its turns would leave the composer as it was when shown (ADE review 2026-12, M2).
     */
    private void followBusy(AdeChat chat) {
        unfollowBusy();
        TranscriptModel model = chat.transcript();
        // This side's, which stays with it when the focus moves to the other side.
        AdeComposer side = sides.focused.composer;
        AdeSessionHeader sideHeader = sides.focused.header; // and its header
        AdeChatSide shownOn = sides.focused; // its Since you left line goes once a turn starts (H12)
        // attach replays what the chat kept (answered requests, the last Busy): showChat sets the composer and the
        // choices itself, so only live events act (ADE full review 2026-12-10, T1: a replayed settle moved on to
        // another waiting chat; T2: a replayed Busy(false) read git and the PR for the chat being left).
        boolean[] replaying = {true};
        TranscriptView follow = event -> {
            if (replaying[0]) {
                return;
            }
            if (event instanceof TranscriptEvent.Busy busy) {
                side.setBusy(busy.busy());
                if (busy.busy()) {
                    dropSince(shownOn);
                }
                if (!busy.busy()) {
                    sideHeader.refresh(); // the turn ended: its branch may have moved
                    pr.turnEnded(chat); // either side's: a merge seen during its turn archives it now
                }
            } else if (event instanceof TranscriptEvent.ModeLabel
                    || event instanceof TranscriptEvent.ModelLabel
                    || event instanceof TranscriptEvent.AgentLabel) {
                showChoices(side, chat); // a pick, the agent's own switch, a session that opened or ended
            } else if (event instanceof TranscriptEvent.PermissionSettled settled && settled.optionId() != null) {
                // After the model's broadcast: moving on detaches this very view.
                Platform.runLater(() -> attention.answered(chat));
            }
        };
        try {
            model.attach(follow);
        } finally {
            replaying[0] = false;
        }
        sides.focused.busyUnfollow = () -> model.detach(follow);
    }

    private void unfollowBusy() {
        Runnable stop = sides.focused.busyUnfollow;
        sides.focused.busyUnfollow = null;
        if (stop != null) {
            stop.run();
        }
    }

    // --- opening, starting, sending ------------------------------------------------------------------------------

    /** Opens {@code record} ({@link AdeChatLifecycle#open}). */
    void open(SessionRecord record) {
        lifecycle.open(record);
    }

    /**
     * {@code agent.newSession}: asks for a project, an agent and a first prompt, then starts the chat. From a heading
     * the list has the keys on, the dialog opens on its project with the keys in First prompt.
     */
    void newSession() {
        if (!records.isOpen()) {
            echo.say(tr("ade.catalog.opening"));
            records.retryIfFailed();
            return;
        }
        newSession(places(null, list.headingFocused()));
    }

    /**
     * New Session on {@code places}' project: the start screen (P5), or, with the test seam set, its answer, as the
     * user's would be.
     */
    private void newSession(AdeNewSessionDialog.Places places) {
        if (!records.isOpen()) {
            echo.say(tr("ade.catalog.opening"));
            return;
        }
        lastPlaces = places;
        Function<List<Path>, Optional<AdeNewSessionDialog.Request>> asked = askNewSession;
        if (asked != null) {
            asked.apply(places.folders()).ifPresent(this::start);
            return;
        }
        showStart(places);
    }

    /** {@code ade.newSessionDialog}: the New session dialog, the full keyboard form (P5). */
    void newSessionDialog() {
        if (!records.isOpen()) {
            echo.say(tr("ade.catalog.opening"));
            records.retryIfFailed();
            return;
        }
        askInDialog(places(null, true), null, "", List.of());
    }

    /**
     * The New session dialog on {@code places}, with {@code agent} (null: the settings' agent) and First prompt holding
     * {@code draft}; its Start starts the session ({@link #start}). The test seam answers in its place.
     */
    private boolean askInDialog(
            AdeNewSessionDialog.Places places,
            AcpAgentRegistry.@Nullable AgentDef agent,
            String draft,
            List<AgentMention> attachments) {
        if (!records.isOpen()) {
            echo.say(tr("ade.catalog.opening"));
            return false;
        }
        lastPlaces = places;
        Function<List<Path>, Optional<AdeNewSessionDialog.Request>> asked = askNewSession;
        // The test seam answers as the dialog's Start would: with what the dialog was given attached.
        Optional<AdeNewSessionDialog.Request> request = asked != null
                ? asked.apply(places.folders()).map(r -> r.withAttachments(attachments))
                : AdeNewSessionDialog.ask(
                        window,
                        places,
                        agent != null
                                ? agent
                                : AcpAgentRegistry.from(shared.getSettings().getAgentClient()),
                        folder -> AdeWorktreeChoice.remembered(records.all(), folder)
                                .withPrefix(AgentWorktrees.prefixOf(shared.getSettings())),
                        a -> AdeAgentChoices.offer(shared.getSettings(), a),
                        firstRun,
                        null,
                        draft,
                        attachments,
                        (folder, picked) -> AdeIssuePicker.show(window, folder, forge, picked));
        request.ifPresent(this::start);
        return request.isPresent();
    }

    /** Starts the chat {@code request} asks for ({@link AdeChatLifecycle#start}). */
    void start(AdeNewSessionDialog.Request request) {
        lifecycle.start(request);
    }

    /** The folders the New session dialog offers: the window's project, the IDE's open projects, then known ones. */
    List<Path> suggestedFolders() {
        return owner.suggestedFolders();
    }

    /** Sends {@code text} to the chat shown. FX thread. */
    void send(String text) {
        lifecycle.send(text);
    }

    /** Sends {@code prompt}, with what it attached, to the chat shown. FX thread. */
    void send(AgentPanel.Outgoing prompt) {
        lifecycle.send(prompt);
    }

    /**
     * Each chat's draft while another is shown, by chat id: what was typed, a rewound prompt as edited, or a rewind's
     * prompt for a chat no side shows. Kept for the window's life, not in the record.
     */
    private final Map<String, String> drafts = new HashMap<>();

    /**
     * Before the composer shows another chat (or none): what it holds stays with the chat it was written for instead
     * of going along, where Send would send it to the wrong chat (smoke S1 of the M6 checks).
     */
    private void keepDraft() {
        String owner = sides.focused.shownId;
        String text = sides.focused.composer.text();
        if (owner != null && !text.isBlank()) {
            drafts.put(owner, text);
        }
        sides.focused.composer.setText("");
    }

    /** After the composer shows {@code id}'s chat: its draft is back. */
    private void restoreDraft(String id) {
        String text = drafts.remove(id);
        if (text != null) {
            sides.focused.composer.setText(text);
        }
    }

    /**
     * Pins {@code text}, one of the user's messages in {@code chat}, into its Decisions (H9, D6): the Plan pane lists it,
     * and the agent is sent it again after it compacts its context. Says so, or that it was pinned already.
     */
    void pin(AdeChat chat, String text) {
        echo.say(tr(decisions.pin(chat.id, text) ? "ade.decisions.pinned" : "ade.decisions.alreadyPinned"));
    }

    /** The app's Decisions (tests). */
    AdeDecisions decisions() {
        return decisions;
    }

    /** The objective strips in the IDE windows (C12); null while objectives are switched off. */
    private final @Nullable AdeHybrid hybrid;

    /** The title bar's IDE | ADE | Hybrid switch (C12); null until the window is built, and with no objectives. */
    private @Nullable PerspectiveSwitch perspectives;

    @Override
    public @Nullable Region perspectives(Runnable showIde) {
        AdeObjectives watched = objectives;
        if (watched == null) {
            return null;
        }
        PerspectiveSwitch made = new PerspectiveSwitch(PerspectiveSwitch.View.ADE, view -> {
            if (view == PerspectiveSwitch.View.IDE) {
                showIde.run();
            } else {
                watched.hybridOfShown();
            }
        });
        perspectives = made;
        return made;
    }

    /** {@code ide}'s window asks for the strip of the objective that works in its folder (C12). */
    void askHybrid(MainController ide) {
        AdeHybrid strips = hybrid;
        if (strips != null) {
            strips.askedIn(ide);
        }
    }

    /** The objective strips in the IDE windows (tests). */
    @Nullable
    AdeHybrid hybrid() {
        return hybrid;
    }

    /** The strips and the switch follow the objectives, the session shown and the IDE windows (C12). */
    private void hybridChanged() {
        AdeHybrid strips = hybrid;
        AdeObjectives watched = objectives;
        if (strips == null || watched == null) {
            return;
        }
        strips.changed();
        PerspectiveSwitch views = perspectives;
        if (views != null) {
            String shown = sides.focused.shownId;
            views.hybridUnavailable(shown != null && watched.openFor(shown) != null ? null : tr("ade.objective.none"));
        }
    }

    /** The window's objectives; null while they are switched off (tests). */
    @Nullable
    AdeObjectives objectives() {
        return objectives;
    }

    /** The side panes' objective parts, by pane (C1): empty while objectives are switched off. */
    private final Map<String, AdeObjectiveSection> objectiveSections = new java.util.HashMap<>();

    /** View {@code v}'s objective part, in its side pane (tests). */
    AdeObjectiveSection objectiveSection(AdeObjectiveWorkspace.View v) {
        return java.util.Objects.requireNonNull(objectiveSections.get(java.util.Objects.requireNonNull(v.pane)));
    }

    /** View {@code v}'s objective part, its pane shown first when the session shown has an objective (tests). */
    AdeObjectiveSection objectiveView(AdeObjectiveWorkspace.View v) {
        AdeObjectiveSection part = objectiveSection(v);
        com.editora.objective.Objective o = part.shown();
        AdeObjectives watched = objectives;
        if (part.getScene() == null && o != null && watched != null) {
            watched.showView(o, v);
        }
        return part;
    }

    /** The focused side's objective card while it shows one, else null (tests). */
    @Nullable
    AdeObjectiveCard objectiveCard() {
        AdeObjectiveCard card = sides.focused.objective;
        return card != null && card.getScene() != null && card.isVisible() ? card : null;
    }

    /** Stops the turn of the chat shown; its queue, if it has one, pauses (decision 1 of the UI/UX review, C14). */
    void stop() {
        chatActions.pause(sides.focused.shownId);
        lifecycle.stop();
    }

    // --- Rewind, the recap's buttons, the plan actions (docs/ade-transcript.md; AdeChatActions) ------------------

    /** Rewinds {@code chat} to before prompt turn {@code turn} (tests; {@link AdeChatActions#rewind}). */
    void rewind(AdeChat chat, int turn) {
        chatActions.rewind(chat, turn);
    }

    /** Sends {@code prompt} to {@code chat} now or once its turn ends (tests; {@link AdeChatActions#sendAfterTurn}). */
    void sendAfterTurn(AdeChat chat, String prompt) {
        chatActions.sendAfterTurn(chat, prompt);
    }

    /** What Rewind, the recap and the plan actions ask of the window. */
    private AdeChatActions.Host chatActionsHost() {
        return new AdeChatActions.Host() {
            @Override
            public void count(AttentionStats.Kind kind) {
                attentionStats().add(kind);
            }

            @Override
            public AdeWindow.Echo echo() {
                return echo;
            }

            @Override
            public @Nullable Window window() {
                return window;
            }

            @Override
            public @Nullable OverlayHost overlay() {
                return overlay;
            }

            @Override
            public @Nullable CommandRegistry registry() {
                return registry;
            }

            @Override
            public Optional<SessionRecord> record(String id) {
                return AdeSessions.this.record(id);
            }

            @Override
            public void sendTo(AdeChat chat, String prompt) {
                lifecycle.sendTo(chat, prompt);
            }

            @Override
            public void sendTo(AdeChat chat, AgentPanel.Outgoing prompt) {
                lifecycle.sendTo(chat, prompt);
            }

            @Override
            public boolean steer(
                    AdeChat chat,
                    AgentPanel.Outgoing prompt,
                    java.util.function.Consumer<AgentPanel.Outgoing> notTaken) {
                return lifecycle.steer(chat, prompt, notTaken);
            }

            @Override
            public boolean enterSteers() {
                return Settings.ADE_ENTER_STEER.equals(shared.getSettings().getAdeEnterDuringTurn());
            }

            @Override
            public void giveBack(AdeChat chat, String prompt) {
                lifecycle.giveBack(chat, prompt);
            }

            @Override
            public @Nullable AdeComposer composerOf(String id) {
                return AdeSessions.this.composerOf(id);
            }

            @Override
            public boolean disposed() {
                return AdeSessions.this.disposed();
            }

            @Override
            public boolean focusOn(String id) {
                if (!id.equals(sides.focused.shownId) && id.equals(sides.parked.shownId)) {
                    focusSide(sides.parked.center); // a recap button of the other side's session acts on it
                }
                return id.equals(sides.focused.shownId);
            }

            @Override
            public @Nullable String unavailableFor(String command, String id) {
                return AdeSessions.this.unavailableFor(command, id);
            }
        };
    }

    @Override
    public @Nullable Region taskCard() {
        return sides.taskCard();
    }

    /** The region cycle enters a side's transcript, not the session header over it. */
    @Override
    public @Nullable Region centerEntry(Region target) {
        return sides.centerEntry(target);
    }

    private void step(int direction) {
        list.move(direction);
        list.focusList();
    }

    // --- the list's grouping (attention, Ctrl+1…9 and the notifications: AdeAttention) -----------------------------

    private void answer(String kind) {
        AdeTranscript shown = sides.focused.view;
        if (shown == null || !shown.answerPermission(kind)) {
            echo.say(tr("ade.permission.none"));
        }
    }

    // --- the session header, the ways back, Hand off (docs/ade-worktrees.md; AdeHeaderActions) ---------------------

    /** What the header's commands ask of the window. */
    private AdeHeaderActions.Host headerActionsHost() {
        return new AdeHeaderActions.Host() {
            @Override
            public AdeWindow.Echo echo() {
                return echo;
            }

            @Override
            public @Nullable CommandRegistry registry() {
                return registry;
            }

            @Override
            public Optional<SessionRecord> record(String id) {
                return AdeSessions.this.record(id);
            }

            @Override
            public List<SessionRecord> records() {
                return records.all();
            }

            @Override
            public void update(String id, UnaryOperator<SessionRecord> change) {
                AdeSessions.this.update(id, change);
            }

            @Override
            public void archive(SessionRecord record, boolean archived) {
                AdeSessions.this.archive(record, archived);
            }

            @Override
            public @Nullable AdeSessionHeader headerOf(String id) {
                return AdeSessions.this.headerOf(id);
            }

            @Override
            public void moveChat(AdeChat chat, Path folder, UnaryOperator<SessionRecord> change, String line) {
                lifecycle.moveChat(chat, folder, change, line);
            }
        };
    }

    /** What the header asks of the window: a folder's changes and branch, off the FX thread, and its commands. */
    private AdeSessionHeader.Host headerHost() {
        return new AdeSessionHeader.Host() {
            @Override
            public void changes(
                    Path folder,
                    com.editora.git.GitService.ChangesBase base,
                    java.util.function.Consumer<com.editora.git.GitChanges.Result> done) {
                owner.folderChanges(folder, base, done);
            }

            @Override
            public @Nullable String unavailable(String id) {
                return AdeSessions.this.unavailable(id);
            }

            @Override
            public void branchOf(Path folder, java.util.function.Consumer<String> done) {
                AdeWorktrees.Git git = waysBack.git;
                com.editora.perf.OffFx.then(
                        AdeWaysBackFlow.SITE,
                        () -> {
                            var r = git.run(folder, false, "symbolic-ref", "--short", "-q", "HEAD");
                            return r.ok() ? r.out().strip() : "";
                        },
                        answer -> done.accept(answer.value() == null ? "" : answer.value()));
            }

            @Override
            public void run(String id) {
                CommandRegistry commands = registry;
                if (commands != null) {
                    commands.run(id);
                }
            }

            @Override
            public AdeSessionHeader.Family family(SessionRecord shown) {
                return sideSessions.family(shown);
            }

            @Override
            public void openChat(String id) {
                record(id).ifPresent(r -> {
                    open(r);
                    list.select(r.id());
                });
            }

            @Override
            public void copy(String branch, String said) {
                AdeSessionHeader.Host.super.copy(branch, said);
                echo.say(said);
            }

            @Override
            public boolean checksFailing() {
                return !pr.watch.now().status().failing().isEmpty();
            }

            @Override
            public void rename(SessionRecord shown, String title) {
                // Named by hand, as the row's Rename names it: the agent's set_title leaves it alone (G7).
                retitle(shown, title, true);
            }

            @Override
            public AdeUsageRing ring() {
                return planUsage.ring();
            }

            @Override
            public AdeRowMarks.@Nullable Pr pr(SessionRecord shown) {
                return list.prOf(shown); // the row's pull request, as the watch last read it (P8's ship track)
            }

            @Override
            public String planText(SessionRecord shown) {
                AdeChat chat = chats.get(shown.id());
                return chat == null ? "" : AdeOutsideTask.planText(chat.transcript());
            }

            @Override
            public void undoFile(SessionRecord shown, Path file, AdeOutsideTask.Item item, Runnable done) {
                AdeChat chat = chats.get(shown.id());
                if (chat == null) {
                    echo.say(tr("ade.outside.undo.notOpen"));
                    done.run();
                    return;
                }
                AdeDiffPane.undoHunks(
                        echo,
                        chat.agentSession(),
                        file,
                        String.valueOf(file.getFileName()),
                        AdeHunks.hunks(item.diff()),
                        done);
            }

            @Override
            public void showLeftBehind(AdeLeftBehind.Item item) {
                panes.reviewLine(item.file(), item.line());
            }

            @Override
            public void askAgent(String prompt) {
                draftFromPane(prompt);
            }
        };
    }

    /**
     * A file link in {@code chat}'s transcript (ADE UI/UX review 2026-12-11, C4): the Diff pane on the file, when the
     * chat is the one the panes follow and its agent changed the file since it was last reviewed. False otherwise: the
     * link then opens the file in the IDE.
     */
    boolean showChange(AdeChat chat, com.editora.agent.AcpJson.Location location) {
        if (!chat.id.equals(sides.focused.shownId)) {
            return false;
        }
        AgentChangeSets changes = chat.agentSession().changes();
        if (changes == null) {
            return false;
        }
        Path file;
        try {
            file = Path.of(location.path()).toAbsolutePath().normalize();
        } catch (RuntimeException e) {
            return false;
        }
        java.util.Set<Path> changed = changes.sinceReview().keySet();
        if (!changed.contains(file) && !changed.contains(Path.of(location.path()))) {
            return false;
        }
        panes.reviewFile(changed.contains(file) ? file : Path.of(location.path()));
        return true;
    }

    /** What a side session's note card's buttons do: show it, show it beside, or open the Diff pane on it. */
    AdeSideNoteCard.Actions sideNoteActions() {
        return new AdeSideNoteCard.Actions() {
            @Override
            public void open(String childId) {
                openSide(childId, false);
            }

            @Override
            public void openBeside(String childId) {
                openSide(childId, true);
            }

            @Override
            public java.util.Optional<SessionRecord> record(String childId) {
                return AdeSessions.this.record(childId);
            }

            @Override
            public void review(String childId) {
                if (openSide(childId, false)) {
                    CommandRegistry commands = registry;
                    if (commands != null) {
                        commands.run(SESSION_REVIEW); // the Diff pane on the chat now shown
                    }
                }
            }
        };
    }

    /**
     * Shows chat {@code id}, in the split view's other side when {@code beside} (the split opens if it is closed);
     * false when the catalog no longer has it, which the echo area says.
     */
    boolean openSide(String id, boolean beside) {
        SessionRecord r = record(id).orElse(null);
        if (r == null) {
            echo.say(tr("ade.sideNote.gone"));
            return false;
        }
        if (beside && !sides.showing(id)) {
            if (sides.middle.isOpen()) {
                focusSide(sides.parked.center);
            } else {
                toggleSplit();
            }
        }
        open(r);
        list.select(id);
        return true;
    }

    /** The Clean Up Worktrees… list shown now, if any (tests). */
    @Nullable
    AdeWorktreeCleanupDialog cleanup;

    /**
     * {@code ade.cleanupWorktrees} (G15): the agent worktrees Editora made, across projects, to remove
     * ({@link AdeWorktreeCleanupDialog}).
     */
    void cleanUpWorktrees() {
        if (disposed()) {
            return;
        }
        if (!records.isOpen()) {
            echo.say(tr("ade.catalog.opening"));
            return;
        }
        AdeWorktreeCleanupDialog.Host host = new AdeWorktreeCleanupDialog.Host() {
            @Override
            public List<SessionRecord> records() {
                return records.all();
            }

            @Override
            public List<Path> roots() {
                List<Path> out = new ArrayList<>();
                for (com.editora.config.Project p :
                        AdeProjects.local(shared.projects().list())) {
                    Path f = AdeProjects.pathOf(AdeProjects.folderOf(p));
                    if (f != null) {
                        out.add(f);
                    }
                }
                return out;
            }

            @Override
            public Set<String> live() {
                return lifecycle.liveIds();
            }

            @Override
            public void changed(SessionRecord now) {
                lifecycle.worktreeChanged(now);
            }

            @Override
            public AdeWindow.Echo echo() {
                return echo;
            }

            @Override
            public javafx.stage.@Nullable Window window() {
                return window;
            }
        };
        Function<AdeWorktreeCleanupDialog.Host, AdeWorktreeCleanupDialog> shows = showCleanup;
        cleanup = shows != null ? shows.apply(host) : AdeWorktreeCleanupDialog.show(host, worktrees);
    }

    /** Shows Clean Up Worktrees… in place of the dialog (a test seam: a test builds the list alone); null: the dialog. */
    @Nullable
    Function<AdeWorktreeCleanupDialog.Host, AdeWorktreeCleanupDialog> showCleanup;

    /** {@code ade.toggleDone}: marks {@code r} done, or not done again (G11); the echo area says which. */
    void toggleDone(SessionRecord r) {
        boolean done = !r.markedDone();
        update(r.id(), x -> x.withMarkedDone(done));
        echo.say(tr(done ? "ade.session.markedDone" : "ade.session.markedNotDone", titleOf(r)));
    }

    /**
     * {@code ade.openBeside}: shows {@code r} on the split view's other side, the split opening if it is closed, and
     * opens it there (G11). The side that showed it goes back to the session it showed before, if any.
     */
    void openBeside(SessionRecord r) {
        BorderPane other = sides.middle.isOpen()
                ? sides.parked.center
                : sides.focused.center == sides.middle.left() ? sides.middle.right() : sides.middle.left();
        if (showOn(r.id(), other)) {
            open(r);
        }
    }

    /** Where a sidebar row dragged over the middle column lands (G11): the split view's sides. */
    private AdeSessionDrag.Zone dropZone() {
        return new AdeSessionDrag.Zone() {
            /** What the focused side showed before the press selected the dragged row (and showed it there). */
            private @Nullable String shownAtPress;

            @Override
            public void pressed(String id) {
                shownAtPress = disposed() ? null : sides.focused.shownId;
            }

            @Override
            public boolean over(String id, double sceneX, double sceneY) {
                BorderPane side = disposed() ? null : sides.middle.dropSideAt(sceneX, sceneY);
                sides.middle.showDrop(side);
                return side != null;
            }

            @Override
            public boolean drop(String id, double sceneX, double sceneY) {
                BorderPane side = disposed() ? null : sides.middle.dropSideAt(sceneX, sceneY);
                sides.middle.showDrop(null);
                return side != null && showOn(id, side, shownAtPress);
            }

            @Override
            public void cancel() {
                sides.middle.showDrop(null);
            }
        };
    }

    /**
     * Shows chat {@code id} on the side whose pane is {@code target} (G11: a sidebar row dropped there, or Open
     * Beside), without starting its agent; that side takes the focus and the sidebar selects the chat. With the split
     * closed, it opens: onto the empty half, the chat shown stays where it is; onto the half that chat fills, the chat
     * shown moves to the new side. A chat shows on one side only, so the side that showed it goes back to the session
     * it showed before (or none). False when the catalog no longer has it, which the echo area says.
     */
    boolean showOn(String id, BorderPane target) {
        return showOn(id, target, sides.focused.shownId);
    }

    /**
     * {@link #showOn(String, BorderPane)}, where {@code before} is the chat the focused side showed before the gesture
     * began: a press on a sidebar row already showed the dragged chat there, so with the split closed the chat to move
     * aside is the one shown before the press.
     */
    private boolean showOn(String id, BorderPane target, @Nullable String before) {
        SessionRecord r = record(id).orElse(null);
        if (r == null || disposed()) {
            echo.say(tr("ade.sideNote.gone"));
            return false;
        }
        if (!sides.middle.isOpen()) {
            BorderPane filled = sides.focused.center;
            String was = id.equals(before) ? null : before;
            if (target == filled && was == null) {
                focusSide(target);
                showHere(id);
                return true; // dropped where it already was (or nothing else to move aside): the split stays shut
            }
            toggleSplit(); // the focus is on the new, empty side now
            if (target == filled) {
                BorderPane fresh = sides.focused.center;
                focusSide(target);
                showHere(id); // the chat that was shown leaves this side...
                focusSide(fresh);
                showHere(was); // ...for the new one
                focusSide(target);
                list.select(id);
                return true;
            }
        }
        AdeChatSide holder = sides.sideOf(id);
        if (holder != null && holder.center == target) {
            focusSide(target);
            return true;
        }
        if (holder != null) {
            AdeChatSide other = holder == sides.focused ? sides.parked : sides.focused;
            String back = holder.previousId;
            if (back != null
                    && (back.equals(id)
                            || back.equals(other.shownId)
                            || record(back).isEmpty())) {
                back = null;
            }
            focusSide(holder.center);
            showHere(back);
        }
        focusSide(target);
        showHere(id);
        return true;
    }

    /** Shows chat {@code id} on the focused side, selecting it in the sidebar; {@code null}: the empty state. */
    private void showHere(@Nullable String id) {
        SessionRecord r = id == null ? null : record(id).orElse(null);
        if (r == null) {
            list.clearSelection();
            if (sides.focused.shownId != null) {
                showEmpty();
            }
            return;
        }
        if (!list.select(r.id()) || !r.id().equals(sides.focused.shownId)) {
            show(r); // filtered out of the list, or already selected there for the other side
        }
    }

    /** The chat the focused side shows, else the one selected in the sidebar; null for none. */
    private @Nullable SessionRecord shownOrSelected() {
        String shown = sides.focused.shownId;
        SessionRecord r = shown == null ? null : record(shown).orElse(null);
        return r != null ? r : list.selected();
    }

    /** What side sessions ask of the window (docs/ade-side-sessions.md). */
    AdeSideSessions.Host sideSessionsHost() {
        return new AdeSideSessions.Host() {
            @Override
            public Optional<SessionRecord> record(String id) {
                return AdeSessions.this.record(id);
            }

            @Override
            public @Nullable SessionCatalog catalog() {
                return records.catalog();
            }

            @Override
            public void update(String id, UnaryOperator<SessionRecord> change) {
                AdeSessions.this.update(id, change);
            }

            @Override
            public @Nullable TranscriptModel liveTranscript(String id) {
                AdeChat chat = chats.get(id);
                return chat == null ? null : chat.transcript();
            }

            @Override
            public boolean showing(String id) {
                return sides.showing(id);
            }

            @Override
            public void appendToLog(String id, TranscriptEvent event) {
                logs.append(id, event);
            }

            @Override
            public AdeWindow.Echo echo() {
                return echo;
            }

            @Override
            public Optional<AdeNewSessionDialog.Request> ask(AdeSideSessions.Offer offer) {
                return askSideSession(offer);
            }

            @Override
            public void start(AdeNewSessionDialog.Request request, String parentId) {
                lifecycle.start(request, parentId);
            }

            @Override
            public @Nullable Window window() {
                return window;
            }

            @Override
            public boolean wake(String parentId) {
                return lifecycle.wake(parentId);
            }
        };
    }

    /** What the chats' agents' side-session tools ask of the window (docs/ade-side-sessions.md, S3). */
    AdeSessionTools.Host sessionToolsHost() {
        return new AdeSessionTools.Host() {
            @Override
            public @Nullable Path folderOf(String id) {
                AdeChat chat = chats.get(id);
                SessionRecord r = record(id).orElse(null);
                return chat == null || r == null ? null : chat.context(r).folder();
            }

            @Override
            public void changes(
                    Path folder,
                    com.editora.git.GitService.ChangesBase base,
                    java.util.function.Consumer<com.editora.git.GitChanges.Result> done) {
                owner.folderChanges(folder, base, done);
            }

            @Override
            public boolean closed() {
                return disposed();
            }

            @Override
            public @Nullable SessionCatalog catalog() {
                return records.catalog();
            }

            @Override
            public Optional<SessionRecord> record(String id) {
                return AdeSessions.this.record(id);
            }

            @Override
            public @Nullable AgentSession live(String id) {
                AdeChat chat = chats.get(id);
                return chat == null ? null : chat.session;
            }

            @Override
            public boolean worktreeCapReached(Path project) {
                return lifecycle.worktreeCapReached(project);
            }

            @Override
            public void start(
                    AdeNewSessionDialog.Request request,
                    String parentId,
                    String title,
                    Consumer<AdeSessionTools.Outcome> done) {
                lifecycle.startForAgent(request, parentId, title, done);
            }

            @Override
            public @Nullable String prompt(String childId, String text) {
                AdeChat chat = chats.get(childId);
                if (chat == null || chat.session == null) {
                    return null; // not open in this window: the user opens it
                }
                AgentPanel.Outgoing out = new AgentPanel.Outgoing(text, List.of(), false);
                if (chat.transcript().busy()) {
                    chatActions.queue(chat, out); // after its running turn, in its queue
                    return "queued";
                }
                lifecycle.sendTo(chat, out); // a released chat is resumed first
                return "prompted";
            }

            @Override
            public void noteToParent(String childId, String message) {
                sideSessions.messageToParent(childId, message);
            }

            @Override
            public boolean panesFollow(String id) {
                return id.equals(sides.focused.shownId) && sides.focused.view != null;
            }

            @Override
            public void showPane(String pane) {
                showSidePane(pane);
            }

            @Override
            public void revealFile(Path file, int line) {
                panes.revealFile(file, line);
            }

            @Override
            public void retitle(String id, String title) {
                record(id).ifPresent(r -> AdeSessions.this.retitle(r, title, false));
            }

            @Override
            public AdeProposals proposals() {
                return proposals;
            }
        };
    }

    /**
     * New Side Session, filled from {@code offer}: the parent's project (fixed), agent, model and mode, and a new
     * worktree cut from the parent's branch, with the keys in First prompt.
     */
    private Optional<AdeNewSessionDialog.Request> askSideSession(AdeSideSessions.Offer offer) {
        Function<AdeSideSessions.Offer, Optional<AdeNewSessionDialog.Request>> seam = askSideSession;
        if (seam != null) {
            return seam.apply(offer);
        }
        Path folder = offer.folder();
        AdeNewSessionDialog.Choice project = folder == null
                ? AdeNewSessionDialog.Choice.none()
                : new AdeNewSessionDialog.Choice(AdeSessionHeader.projectName(offer.parent()), folder, true);
        String base = offer.base();
        return AdeNewSessionDialog.ask(
                window,
                new AdeNewSessionDialog.Places(List.of(project), project, true),
                offer.agent(),
                f -> new AdeWorktreeChoice.Remembered(
                        true, base.isBlank() ? null : base, AgentWorktrees.prefixOf(shared.getSettings())),
                agent -> {
                    AdeNewSessionDialog.Offer known = AdeAgentChoices.offer(shared.getSettings(), agent);
                    return agent.id().equals(offer.agent().id())
                            ? new AdeNewSessionDialog.Offer(known.models(), offer.model(), known.modes(), offer.mode())
                            : known;
                },
                firstRun,
                new AdeNewSessionDialog.Side(
                        AdeSessionList.titleOf(offer.parent()),
                        offer.parentTree(),
                        // Start with this session's conversation (G6): a Claude Code parent that has an agent session.
                        offer.agent().claudeCli() ? offer.parent().acpSessionId() : null));
    }

    /** What every chat this window runs asks of the window (tests: a chat's place built by hand). */
    AdeChatOwner chatOwner() {
        return owner;
    }

    /** The header over the transcript (tests). */
    AdeSessionHeader header() {
        return sides.focused.header;
    }

    // --- the catalog ---------------------------------------------------------------------------------------------

    /** Changes chat {@code id} in the catalog, off the FX thread; the list hears it back. */
    void update(String id, UnaryOperator<SessionRecord> change) {
        records.update(id, change);
    }

    private Optional<SessionRecord> record(String id) {
        return records.record(id);
    }

    /**
     * Each side's objective card: the one its chat works on, under the session header, or none (O1). Updated in
     * place, so a click on it keeps its focus. FX thread.
     */
    private void objectiveCards() {
        AdeObjectives watched = objectives;
        if (watched == null) {
            return;
        }
        hybridChanged(); // C12
        String focusedId = sides.focused.shownId;
        com.editora.objective.Objective focusedObjective = focusedId == null ? null : watched.shownFor(focusedId);
        objectiveSections.values().forEach(s -> s.show(focusedObjective)); // the panes follow the focused side (C1)
        for (AdeChatSide side : List.of(sides.focused, sides.parked)) {
            String id = side.shownId;
            com.editora.objective.Objective shown = id == null ? null : watched.shownFor(id);
            AdeObjectiveCard card = side.objective;
            if (shown == null) {
                if (card != null) {
                    side.top.getChildren().remove(card);
                    if (side.center.getTop() == card) {
                        side.center.setTop(null);
                    }
                }
                continue;
            }
            if (card == null) {
                card = new AdeObjectiveCard(watched);
                side.objective = card;
            }
            card.show(shown);
            if (side.center.getCenter() instanceof AdeStartScreen
                    || side.center.getCenter() instanceof AdeMissionControl) {
                continue; // covered: the card comes back with what the screen puts back (a draft saved there, C2)
            }
            // A live chat's side shows its header box, where the card goes under the header; a closed chat's
            // read-only view has its own header and no box over it, so the card is the side's top alone.
            boolean closed = side.center.getTop() != side.top;
            if (closed) {
                side.top.getChildren().remove(card);
                if (side.center.getTop() != card) {
                    side.center.setTop(card);
                }
            } else if (!side.top.getChildren().contains(card)) {
                side.top.getChildren().add(Math.min(1, side.top.getChildren().size()), card);
            }
        }
    }

    /** Shows side pane {@code pane}, the keyboard left where it was; nothing when it shows already. */
    private void showSidePane(String pane) {
        CommandRegistry commands = registry;
        if (commands == null || pane.equals(panes.shown())) {
            return;
        }
        javafx.scene.Scene scene = list.getScene();
        javafx.scene.Node keys = scene == null ? null : scene.getFocusOwner();
        commands.run(AdeWindow.paneCommand(pane));
        if (keys != null && keys.getScene() == scene) {
            keys.requestFocus(); // the pane's command focuses it: the keyboard goes back to where it was
        }
    }

    /** The name of the project {@code folder} is, else the folder's own name (O7). */
    private String placeName(String folder) {
        for (AdeSessionList.Group g : list.headings()) {
            if (g.kind() == AdeSessionList.Kind.PROJECT && g.folder().equals(folder)) {
                return g.name(); // a project's name; a folder heading's is its whole path
            }
        }
        Path name = Path.of(folder).getFileName();
        return name == null ? folder : name.toString();
    }

    /** What the window's objectives ask of it. */
    private AdeObjectives.Host objectivesHost() {
        java.util.function.UnaryOperator<String> redact = AdeChatLogs.redactor(shared.getSettings());
        return new AdeObjectives.Host() {
            @Override
            public AdeObjectiveComposer.@Nullable Recipes recipes() {
                return recipes;
            }

            @Override
            public Optional<SessionRecord> record(String id) {
                return AdeSessions.this.record(id);
            }

            @Override
            public @Nullable String shownId() {
                return sides.focused.shownId;
            }

            @Override
            public AdeWindow.Echo echo() {
                return echo;
            }

            @Override
            public javafx.stage.@Nullable Window window() {
                return window;
            }

            @Override
            public void changed() {
                if (!disposed()) {
                    objectiveCards();
                    missionControlsChanged();
                }
            }

            @Override
            public void showHybrid(com.editora.objective.Objective o) {
                AdeHybrid strips = hybrid;
                if (strips != null) {
                    strips.open(o);
                }
            }

            @Override
            public void sayInHybrid(com.editora.objective.Objective o, String text) {
                AdeHybrid strips = hybrid;
                if (strips != null) {
                    strips.say(o, text);
                }
            }

            @Override
            public java.util.function.UnaryOperator<String> redact() {
                return redact;
            }

            @Override
            public KeymapManager keymap() {
                return keymap;
            }

            @Override
            public void holdPlan(String id) {
                AdeChat chat = chat(id);
                if (chat != null && chat.session != null) {
                    chat.session.holdPlan();
                }
            }

            @Override
            public @Nullable Boolean hasPlanMode(String id) {
                AdeChat chat = chat(id);
                AgentSession session = chat == null ? null : chat.session;
                if (session == null || session.modes().isEmpty()) {
                    return null;
                }
                return session.modes().stream().anyMatch(AdePlanApproval::isPlanMode);
            }

            @Override
            public com.editora.project.ProjectServicesRegistry.@Nullable Lease lease(Path folder) {
                // O4: the folder's test runs are heard while an open objective works there; a lease builds nothing
                return windows.projectServices().acquire(folder, "ade-objectives:" + folder);
            }

            @Override
            public com.editora.project.ObservedRuns runs() {
                return windows.observedRuns(); // C4: the IDE windows' builds, analyses and test runs
            }

            @Override
            public AdeCheckRunner checks() {
                // C4: Run Check, with the folder's build tool and its own language servers
                return new AdeCheckRunner(
                        AdeWorktrees.SYSTEM,
                        com.editora.project.TestRunTracker::buildService,
                        shared::getSettings,
                        folder -> AdeLanguageFiles.of(windows, shared, folder),
                        new AdeDiagnosticsCheck());
            }

            @Override
            public AdeFailBefore failBefore() {
                // O5: a test class run on an objective's base, in a scratch worktree under the system's temp folder
                return new AdeFailBefore(
                        AdeWorktrees.SYSTEM,
                        com.editora.project.TestRunTracker::buildService,
                        shared::getSettings,
                        Path.of(System.getProperty("java.io.tmpdir")));
            }

            @Override
            public void missionControl() {
                showMissionControl();
            }

            @Override
            public boolean showRun(String id) {
                Optional<SessionRecord> run = record(id);
                if (run.isEmpty() || disposed()) {
                    return false;
                }
                AdeMissionControl mission = missionControls.get(sides.focused.center);
                if (mission != null && mission.covering()) {
                    if (id.equals(sides.focused.shownId)) {
                        mission.goBack(); // the session it covers: put back as it was
                        attention.focusChat();
                        return true;
                    }
                    mission.forget();
                }
                openFromStart(run.get());
                return true;
            }

            @Override
            public void focusCard(AdeObjectives.Focus focus, String decisionId) {
                // The card fills on the next change; its controls take the keyboard once it is laid out.
                Platform.runLater(() -> {
                    AdeObjectiveCard card = sides.focused.objective;
                    if (card != null && card.getScene() != null) {
                        card.focus(focus, decisionId);
                    }
                });
            }

            @Override
            public void showPane(@Nullable String pane) {
                if (pane != null) {
                    showSidePane(pane);
                    return;
                }
                panes.hide(); // as the column's hide button does (W21)
            }

            @Override
            public void showChange(Path file) {
                panes.reviewObjectiveFile(file, 0); // O8: a review group's file
            }

            @Override
            public void showChange(Path file, int line) {
                panes.reviewObjectiveFile(file, line); // C7: a hunk of it
            }

            @Override
            public void openInEditor(Path folder, Path file, int line) {
                windows.openInIdeOn(folder, file, line);
            }

            @Override
            public AdeHunkInspector.@Nullable Files languageFiles(Path folder) {
                return AdeLanguageFiles.of(windows, shared, folder);
            }

            @Override
            public void showFile(String id, Path file) {
                if (id.equals(sides.focused.shownId) || showRun(id)) {
                    showSidePane("files");
                    panes.revealFile(file, 1);
                }
            }

            @Override
            public void showTurn(String id, int turn) {
                if (id.equals(sides.focused.shownId) || showRun(id)) {
                    panes.reviewObjectiveTurn(turn);
                }
            }

            @Override
            public void showComparison(Path folder, String from, String to, String label) {
                panes.reviewComparison(folder, from, to, label); // C10
            }

            @Override
            public boolean worksIn(Path folder) {
                Path at = folder.toAbsolutePath().normalize();
                return records.all().stream()
                        .filter(r -> r.status() == SessionRecord.Status.WORKING
                                || r.status() == SessionRecord.Status.NEEDS_YOU)
                        .map(AdeChat::folderOf)
                        .filter(java.util.Objects::nonNull)
                        .map(f -> f.toAbsolutePath().normalize())
                        .anyMatch(f -> f.startsWith(at) || at.startsWith(f));
            }

            @Override
            public void fork(String id, AdeChatLifecycle.Fork fork) {
                AdeChat chat = chat(id);
                if (chat != null) {
                    lifecycle.fork(chat, fork); // C10
                }
            }

            @Override
            public String placeName(String folder) {
                return AdeSessions.this.placeName(folder);
            }

            @Override
            public boolean runsHere(String id) {
                AdeChat chat = chat(id);
                return chat != null && chat.session != null;
            }

            @Override
            public @Nullable SessionRecord startRole(
                    AdeNewSessionDialog.Request request,
                    AdeWorktrees.@Nullable Made tree,
                    String parentId,
                    String title) {
                return lifecycle.startRole(request, tree, parentId, title); // O10, C8
            }

            @Override
            public @Nullable SessionRecord handOff(
                    AdeNewSessionDialog.Request request,
                    AdeWorktrees.@Nullable Made tree,
                    String title,
                    boolean plans) {
                return lifecycle.startHandedOff(request, tree, title, plans); // C13
            }

            @Override
            public void adopt(List<String> ids, String parentId) {
                if (ids.isEmpty()) {
                    return;
                }
                SessionCatalogs.of(shared)
                        .run(
                                c -> { // after the new lead's own record, on the same chain
                                    for (String id : ids) {
                                        try {
                                            c.update(id, r -> r.withParent(parentId, r.startedBy()));
                                        } catch (SessionCatalog.FamilyRefused archived) {
                                            // it stays the earlier lead's: it reports nothing more
                                        }
                                    }
                                });
            }

            @Override
            public void line(String id, String text) {
                TranscriptEvent.Line line = new TranscriptEvent.Line(text);
                AdeChat chat = chat(id);
                if (chat != null) {
                    chat.transcript().add(line);
                } else {
                    logs.append(id, line);
                }
            }

            @Override
            public void lastReply(String id, Consumer<String> then) {
                AdeChat chat = chat(id);
                if (chat == null) {
                    logs.lastReply(id, then);
                    return;
                }
                String said = chat.transcript().lastReply();
                then.accept(said == null ? "" : said);
            }

            @Override
            public @Nullable List<String> agentsFound() {
                return firstRun.found();
            }

            @Override
            public void roleWorktree(
                    Path project,
                    String title,
                    String base,
                    Consumer<AdeWorktrees.Made> made,
                    Consumer<String> failed) {
                lifecycle.roleWorktree(project, title, base, made, failed);
            }

            @Override
            public boolean worktreeCapReached(Path project) {
                return lifecycle.worktreeCapReached(project);
            }

            @Override
            public int unsavedUnder(Path folder) {
                return owner.unsavedUnder(folder);
            }

            @Override
            public boolean inPlanMode(String id) {
                AdeChat chat = chat(id);
                AgentSession session = chat == null ? null : chat.session;
                return session != null && AdePlanApproval.planMode(session.modes(), session.modeId()) != null;
            }

            @Override
            public boolean planWaits(String id) {
                AdeChat chat = chat(id);
                return chat != null && chat.transcript().planWaits();
            }

            @Override
            public @Nullable TranscriptModel transcript(String id) {
                AdeChat chat = chat(id);
                return chat == null ? null : chat.transcript();
            }

            @Override
            public @Nullable Path selectedInFiles() {
                return panes.selectedInFiles();
            }

            @Override
            public int contextPercent(String id) {
                AdeChat chat = chat(id);
                return chat == null ? -1 : chat.transcript().contextPercent();
            }

            @Override
            public void commit(String id, Consumer<Boolean> done) {
                if (!showRun(id)) {
                    done.accept(false);
                    return;
                }
                headerActions.commit(null, done); // C2: the header's Commit, on the lead shown
            }

            @Override
            public void openPr(String id) {
                if (showRun(id)) {
                    pr.openShown(); // C2: the catalog's PR number completes the objective
                }
            }

            @Override
            public void startDraft(com.editora.objective.Objective o) {
                Path folder = Path.of(o.projectFolder());
                AdeNewSessionDialog.Places p = places(null, false);
                AdeNewSessionDialog.Choice chosen = p.choices().stream()
                        .filter(c -> c.is(folder))
                        .findFirst()
                        .orElse(AdeNewSessionDialog.Choice.folder(folder));
                AdeMissionControl mission = missionControls.get(sides.focused.center);
                if (mission != null && mission.covering()) {
                    mission.forget();
                }
                showStart(new AdeNewSessionDialog.Places(p.choices(), chosen, true));
                startScreen().fillDraft(o); // C2: Send starts it
            }

            @Override
            public void stopTurn(String id) {
                AdeChat chat = chat(id);
                if (chat != null) {
                    chatActions.pause(chat.id); // as Stop does: a queue waits rather than going on
                    lifecycle.stop(chat);
                }
            }

            @Override
            public List<com.editora.agent.AcpJson.ModelInfo> models(String id) {
                AdeChat chat = chat(id);
                AgentSession live = chat == null ? null : chat.session;
                return live == null ? List.of() : live.models();
            }

            @Override
            public void notify(String id, boolean needsYou, String title, String body, Runnable clicked) {
                if (disposed()) {
                    return;
                }
                Settings settings = shared.getSettings();
                AgentAttention.Mode mode = AgentAttention.Mode.of(
                        needsYou ? settings.getAdeNotifyNeedsYou() : settings.getAdeNotifyDone());
                if (!AgentAttention.posts(mode, attention.viewing(id))) {
                    return;
                }
                AdeAttention.poster.post(
                        title,
                        body,
                        tr("ade.notify.open"),
                        () -> Platform.runLater(() -> {
                            if (!disposed()) {
                                attention.toFront();
                                clicked.run();
                            }
                        }));
            }

            @Override
            public boolean prompt(String id, String text) {
                AgentPanel.Outgoing out = new AgentPanel.Outgoing(text, List.of(), false);
                AdeChat chat = chat(id);
                if (chat != null && chat.session != null) {
                    if (chat.transcript().busy()) {
                        chatActions.queue(chat, out); // after its running turn, in its queue
                    } else {
                        lifecycle.sendTo(chat, out); // a released chat is resumed first
                    }
                    return true;
                }
                SessionRecord closed = AdeSessions.this.record(id).orElse(null);
                if (closed == null || closed.archived()) {
                    return false;
                }
                AdeMissionControl mission = missionControls.get(sides.focused.center);
                if (mission != null && !mission.covering()) {
                    mission = null;
                }
                lifecycle.openThenSend(closed, out); // a closed chat (after a restart): resumed, then the answer goes
                if (mission != null && sides.focused.center.getCenter() != mission) {
                    showMissionControl(); // C6: answered from there, with more to answer: opening the chat left it
                    mission.inbox().focusRow(true);
                }
                return true;
            }

            @Override
            public void decisionAsked(String id, String question) {
                AdeChat chat = chat(id);
                if (chat != null) {
                    chat.transcript().add(new TranscriptEvent.Line(tr("ade.objective.decision.askedLine", question)));
                }
            }
        };
    }

    private static String titleOf(SessionRecord r) {
        return AdeSessionList.titleOf(r);
    }

    void rename(SessionRecord record) {
        owner.promptText(tr("ade.session.rename.title"), tr("ade.session.rename.label"), titleOf(record), name -> {
            String clean = name == null ? "" : name.strip();
            if (!clean.isEmpty()) {
                retitle(record, clean, true); // named by hand: the agent's set_title leaves it alone (G7)
            }
        });
    }

    /**
     * Retitles {@code record} {@code title}: in the catalog, and in the mirror an older build reads after a downgrade
     * (docs/ade-sessions.md). {@code byUser}: named by hand (Rename), which the agent's {@code set_title} then leaves
     * alone; else the agent's, which never overwrites one named by hand.
     */
    void retitle(SessionRecord record, String title, boolean byUser) {
        if (!records.isOpen()) {
            return;
        }
        SessionCatalogs.of(shared)
                .run(c -> c.update(record.id(), r -> {
                    if (!byUser && r.titleSetByUser()) {
                        return r; // named by hand meanwhile: it stays
                    }
                    SessionRecord named = r.withTitle(title);
                    return byUser ? named.withExtras(named.extras().withTitleSetByUser(true)) : named;
                }));
        String acpId = record.acpSessionId();
        if (acpId != null) {
            shared.agentSessions(h -> h.rename(acpId, title));
        }
    }

    // --- the transcript's view and export (docs/ade-transcript.md; G9) ---------------------------------------

    // --- what each session costs (T6 of docs/ade-ide-tools.md) ---------------------------------------------------

    /** {@code ade.session.activity}: the shown session's Activity popover under the header's ⋯, or closes it. */
    private void toggleActivity() {
        String id = sides.focused.shownId;
        AdeActivityPopover popover = activityPopover();
        if (popover.isShowing()) {
            popover.hide();
            return;
        }
        if (id == null) {
            echo.say(tr("ade.session.noneOpen"));
            return;
        }
        popover.showSession(id, sides.focused.header.menu());
    }

    /** {@code ade.activity.all}: every session of the window by memory, heaviest first; or closes the list. */
    private void toggleAllActivity() {
        AdeActivityPopover popover = activityPopover();
        if (popover.isShowing()) {
            popover.hide();
            return;
        }
        popover.showAll(column);
    }

    private AdeActivityPopover activityPopover() {
        AdeActivityPopover made = activity;
        if (made == null) {
            made = new AdeActivityPopover(costs);
            activity = made;
        }
        return made;
    }

    /** The Activity popover, once made (tests). */
    @Nullable
    AdeActivityPopover activityForTest() {
        return activity;
    }

    private AdeSessionCosts.Host costsHost() {
        return new AdeSessionCosts.Host() {
            @Override
            public List<AdeSessionActivity.Session> sessions() {
                Set<String> ids = new java.util.LinkedHashSet<>(chats.keySet());
                String focusedId = sides.focused.shownId;
                String parkedId = sides.parked.shownId;
                if (focusedId != null) {
                    ids.add(focusedId);
                }
                if (parkedId != null) {
                    ids.add(parkedId);
                }
                List<AdeSessionActivity.Session> out = new ArrayList<>();
                for (String id : ids) {
                    SessionRecord r = record(id).orElse(null);
                    if (r != null && r.archived()) {
                        continue;
                    }
                    Path folder = r == null ? null : AdeChat.folderOf(r);
                    AdeChat chat = chats.get(id);
                    AdeChatPlace place = chat == null ? null : chat.place;
                    if (folder == null && place != null) {
                        folder = place.folder();
                    }
                    out.add(new AdeSessionActivity.Session(id, folder));
                }
                return out;
            }

            @Override
            public Map<Long, Path> shellPids() {
                return panes.terminalPids();
            }

            @Override
            public String titleOf(String id) {
                return record(id).map(AdeSessions::titleOf).orElse(id);
            }

            @Override
            public @Nullable String whyNotRelease(String id) {
                return idle.whyNotRelease(id);
            }

            @Override
            public @Nullable String release(String id) {
                return idle.releaseNow(id);
            }

            @Override
            public void show(String id) {
                record(id).ifPresent(r -> {
                    AdeSessions.this.show(r);
                    list.select(id);
                });
            }
        };
    }

    /** The shown session's record (the focused side's), or null for none. */
    private @Nullable SessionRecord shownRecord() {
        String id = sides.focused.shownId;
        return id == null ? null : record(id).orElse(null);
    }

    /** The transcript the focused side shows: a live chat's, or a closed one's once its log is read; or null. */
    @Nullable
    AdeTranscript shownTranscript() {
        AdeTranscript view = sides.focused.view;
        if (view != null) {
            return view;
        }
        return sides.focused.center.getCenter() instanceof AdePastChat past ? past.transcript() : null;
    }

    /** How the shown transcript shows (Normal when none shows). */
    String shownView() {
        AdeTranscript view = shownTranscript();
        if (view != null) {
            return view.view();
        }
        SessionRecord r = shownRecord();
        return r == null ? SessionExtras.NORMAL : r.extras().transcriptView();
    }

    /** {@code ade.transcript.view}: the shown transcript's next view, Normal → Every step → Summary → Normal. */
    void nextTranscriptView() {
        List<String> views = SessionExtras.VIEWS;
        setShownView(views.get((views.indexOf(shownView()) + 1) % views.size()));
    }

    /** Shows the shown session's transcript in {@code view}, remembered for that session. */
    void setShownView(String view) {
        SessionRecord r = shownRecord();
        if (r == null) {
            echo.say(tr("ade.session.noneOpen"));
            return;
        }
        AdeTranscript t = shownTranscript();
        if (t != null) {
            t.setView(view);
        }
        if (!r.extras().transcriptView().equals(view)) {
            update(r.id(), x -> x.withExtras(x.extras().withTranscriptView(view)));
        }
        echo.say(tr("ade.transcript.viewSaid", tr("ade.transcript.view." + view)));
    }

    /** What an export needs of the window. */
    private AdeTranscriptExport.Host exportHost() {
        return new AdeTranscriptExport.Host() {
            @Override
            public @Nullable Path logOf(String id) {
                return logs.fileOf(id);
            }

            @Override
            public void flushThen(Runnable then) {
                logs.flushAll();
                afterWrites(() -> Platform.runLater(then));
            }

            @Override
            public String titleOf(SessionRecord r) {
                return AdeSessions.titleOf(r);
            }

            @Override
            public @Nullable Window window() {
                return window;
            }

            @Override
            public void say(String text) {
                echo.say(text);
            }

            @Override
            public void error(String text) {
                echo.error(text);
            }
        };
    }

    /** What proposals need of the window. */
    private AdeProposals.Host proposalsHost() {
        return new AdeProposals.Host() {
            @Override
            public Optional<SessionRecord> record(String id) {
                return AdeSessions.this.record(id);
            }

            @Override
            public @Nullable SessionCatalog catalog() {
                return records.catalog();
            }

            @Override
            public void update(String id, UnaryOperator<SessionRecord> change) {
                AdeSessions.this.update(id, change);
            }

            @Override
            public void start(AdeNewSessionDialog.Request request, String parentId, String title) {
                lifecycle.start(request, parentId, title);
            }

            @Override
            public void say(String text) {
                echo.say(text);
            }

            @Override
            public List<AdeTranscript> transcripts(String id) {
                List<AdeTranscript> out = new ArrayList<>(2);
                for (AdeChatSide side : List.of(sides.focused, sides.parked)) {
                    if (id.equals(side.shownId)) {
                        AdeTranscript view = side.view;
                        if (view == null && side.center.getCenter() instanceof AdePastChat past) {
                            view = past.transcript();
                        }
                        if (view != null) {
                            out.add(view);
                        }
                    }
                }
                return out;
            }
        };
    }

    /** Archives {@code record}, or brings it back ({@link AdeChatLifecycle#archive}). */
    void archive(SessionRecord record, boolean archived) {
        lifecycle.archive(record, archived);
    }

    // --- the pull request (AdeSessionPr) ---------------------------------------------------------------------------

    /** The chat's pull request merged: archived, with Undo (tests; {@link AdeSessionPr#archiveOnMerge}). */
    void archiveOnMerge(SessionRecord record) {
        pr.archiveOnMerge(record);
    }

    /** The banner over the transcript (tests). */
    AdePrBanner prBanner() {
        return pr.banner;
    }

    /** What the pull request asks of the window. */
    private AdeSessionPr.Host prHost() {
        return new AdeSessionPr.Host() {
            @Override
            public AdeWindow.Echo echo() {
                return echo;
            }

            @Override
            public @Nullable Window window() {
                return window;
            }

            @Override
            public @Nullable CommandRegistry registry() {
                return registry;
            }

            @Override
            public Optional<SessionRecord> record(String id) {
                return AdeSessions.this.record(id);
            }

            @Override
            public void update(String id, UnaryOperator<SessionRecord> change) {
                AdeSessions.this.update(id, change);
            }

            @Override
            public List<SessionRecord> records() {
                return records.all();
            }

            @Override
            public boolean catalogOpen() {
                return records.isOpen();
            }

            @Override
            public boolean mayEndTerminalsOf(String id, String header, String action) {
                return lifecycle.mayEndTerminalsOf(id, header, action);
            }

            @Override
            public void letGo(SessionRecord record) {
                lifecycle.letGo(record);
            }

            @Override
            public @Nullable AdeComposer composerOf(String id) {
                return AdeSessions.this.composerOf(id);
            }

            @Override
            public AdeAutofix.@Nullable ChatNow chatNow(String id) {
                return autofixChatNow(id);
            }

            @Override
            public boolean fire(String id, String prompt, String about) {
                boolean started = lifecycle.autofix(id, prompt, about);
                if (started) {
                    list.setAutofixFixing(id, true);
                }
                return started;
            }

            @Override
            public void notice(String id, AdeAutofix.Notice kind, String text) {
                autofixNotice(id, kind, text);
            }

            @Override
            public String redact(String text) {
                return AdeChatLogs.redactor(shared.getSettings()).apply(text);
            }
        };
    }

    /**
     * What Auto-fix did for chat {@code id} by itself (docs/ade-autofix.md, "Notifications"): a desktop notification
     * as Settings say; a turn's result or a stop as the result line in the chat, when it is open here; a stop also in
     * the echo area; and a hold or a stop marks the chat unread unless you look at it.
     */
    void autofixNotice(String id, AdeAutofix.Notice kind, String text) {
        String title = record(id).map(AdeSessionList::titleOf).orElse("");
        String said = switch (kind) {
            case STOPPED -> tr("ade.autofix.status.stopped", text);
            default -> text;
        };
        if (kind == AdeAutofix.Notice.STOPPED) {
            echo.say(tr("ade.autofix.notify.stopped", title, text));
        }
        if (kind == AdeAutofix.Notice.PUSHED
                || kind == AdeAutofix.Notice.NO_CHANGE
                || kind == AdeAutofix.Notice.STOPPED) {
            AdeChat chat = chats.get(id);
            if (chat != null && chat.session != null) {
                chat.transcript()
                        .add(new TranscriptEvent.AutofixResult(
                                said, kind != AdeAutofix.Notice.PUSHED && kind != AdeAutofix.Notice.NO_CHANGE));
            }
        }
        if ((kind == AdeAutofix.Notice.HELD || kind == AdeAutofix.Notice.STOPPED) && !attention.viewing(id)) {
            records.update(id, r -> r.withUnread(true));
        }
        attention.autofix(id, kind == AdeAutofix.Notice.STARTED, said);
    }

    /**
     * Chat {@code id} as Auto-fix's gate needs it (docs/ade-autofix.md, "Waking the chat"): whether a turn runs or a
     * prompt of the user's waits, whether it waits on the user, whether its agent runs here, and whether every live
     * external agent slot is held by a busy chat. Null when the catalog has no such chat.
     */
    private AdeAutofix.@Nullable ChatNow autofixChatNow(String id) {
        if (record(id).isEmpty()) {
            return null;
        }
        AdeChat chat = chats.get(id);
        boolean busy = headerActions.holdsPrompts(id) != null
                || !chatActions.queued(id).isEmpty();
        boolean waiting = false;
        boolean released = true;
        if (chat != null && (chat.session != null || chat.ide != null)) {
            TranscriptModel t = chat.transcript();
            busy |= t.busy();
            waiting = chat.waiting || t.pendingPermissions() > 0 || t.planWaits();
            released = chat.ide == null && (chat.session == null || !chat.session.isLive());
        }
        int liveBusy = 0;
        for (AdeChat c : chats.values()) {
            AgentSession s = c.session;
            if (s != null
                    && s.hasClient()
                    && !s.agent().inProcess()
                    && s.transcript().busy()) {
                liveBusy++;
            }
        }
        return new AdeAutofix.ChatNow(busy, waiting, released, liveBusy >= AdeIdleAgents.LIVE_EXTERNAL_CAP);
    }

    /** Deletes a chat for good, after asking ({@link AdeChatLifecycle#delete}). */
    void delete(SessionRecord record) {
        lifecycle.delete(record);
    }

    /** An IDE window closed: the chats shown from it are let go ({@link AdeChatLifecycle#ideWindowClosed}). */
    void ideWindowClosed(AgentCoordinator ide) {
        lifecycle.ideWindowClosed(ide);
    }

    // --- AdeChatOwner.Events: what a chat reports ---------------------------------------------------------------

    @Override
    public void reviewChanges(AgentSession session, AgentChangeSets.@Nullable Turn turn) {
        AdeChat chat = lifecycle.chatOf(session);
        if (chat != null && chat.id.equals(sides.focused.shownId)) {
            openReview(turn == null ? null : turn.number()); // a turn's Review: review mode on it (P8)
        }
    }

    // --- review mode (P8) ---------------------------------------------------------------------------------------

    /** The middle column: the transcripts ({@link AdeSides#middle}), and review mode over them while it shows. */
    private final StackPane column;

    /** Review mode's view, made the first time it opens; null before. */
    private @Nullable AdeReviewMode reviewMode;

    /** Whether review mode shows over the middle column. */
    private boolean reviewing;

    /** Told as review mode opens (true) and closes (false): the window hides the side pane column meanwhile. */
    private Consumer<Boolean> onReviewMode = on -> {};

    /** What the Diff pane and review mode of this window keep about the chats they show: one for both. */
    private final AdeDiffPane.Memory diffMemory = new AdeDiffPane.Memory();

    @Override
    public void setOnReviewMode(Consumer<Boolean> changed) {
        this.onReviewMode = changed;
    }

    @Override
    public void closeReviewMode() {
        closeReview();
    }

    /** Session: Review Changes and the header's Review: review mode, or back to the transcript when it shows. */
    void toggleReview() {
        if (reviewing) {
            closeReview();
        } else {
            openReview(null);
        }
    }

    /**
     * Opens review mode over the middle column on the session shown (P8): turn {@code turn}'s changes when given (a
     * turn summary's Review), else the scope the Diff pane would pick. The side pane column closes meanwhile.
     */
    void openReview(@Nullable Integer turn) {
        String why = headerActions.reason(SESSION_REVIEW);
        if (why != null) {
            echo.say(why);
            return;
        }
        // The start screen over the session (P5) gives way: one thing covers the middle column at a time, and Esc from
        // review mode goes back to the transcript, not to a start screen left under it.
        AdeStartScreen start = startScreens.get(sides.focused.center);
        if (start != null && start.covering()) {
            start.goBack();
        }
        AdeReviewMode mode = reviewMode;
        if (mode == null) {
            mode = new AdeReviewMode(reviewHost(), diffHost());
            reviewMode = mode;
        }
        if (!reviewing) {
            reviewing = true;
            sides.middle.setVisible(false);
            sides.middle.setManaged(false);
            column.getChildren().add(mode.view());
            panes.setReview(mode); // it follows the chat shown from now on
            onReviewMode.accept(true);
            availabilityChanged.run();
        }
        if (turn != null) {
            mode.review(turn);
        }
        mode.focus();
    }

    /**
     * Opens review mode on commit {@code commit} of the repository at {@code folder}, read-only: the PR pane's Enter on
     * a commit (T10 of docs/ade-ide-tools.md). Refused, saying why, as Review Changes is.
     */
    void openReviewCommit(Path folder, AdePrCommits.Commit commit) {
        openReview(null);
        AdeReviewMode mode = reviewMode;
        if (reviewing && mode != null) {
            mode.reviewCommit(folder, commit.hash(), commit.shortHash(), commit.subject());
        }
    }

    /**
     * What the PR pane's commit rows do in this window (T10): a turn's link scrolls the shown session's transcript to
     * it, leaving review mode first; Enter opens the commit in review mode.
     */
    private AdePrPane.CommitActions prCommitActions() {
        return new AdePrPane.CommitActions() {
            @Override
            public boolean showTurn(int turn) {
                AdeTranscript view = sides.focused.view;
                if (view == null) {
                    return false;
                }
                closeReview();
                return view.jumpToTurn(turn);
            }

            @Override
            public void openCommit(Path folder, AdePrCommits.Commit commit) {
                openReviewCommit(folder, commit);
            }

            @Override
            public void say(String text) {
                echo.say(text);
            }
        };
    }

    /** Back to the transcript from review mode (Esc, Back, Review again); the side pane comes back as it was. */
    void closeReview() {
        AdeReviewMode mode = reviewMode;
        if (!reviewing || mode == null) {
            return;
        }
        reviewing = false;
        boolean focused = mode.view().getScene() != null
                && mode.view().getScene().getFocusOwner() instanceof javafx.scene.Node n
                && isInside(mode.view(), n);
        panes.setReview(null); // it reads nothing while closed
        column.getChildren().remove(mode.view());
        sides.middle.setManaged(true);
        sides.middle.setVisible(true);
        onReviewMode.accept(false);
        availabilityChanged.run();
        if (focused) {
            sides.focused.composer.focusInput();
        }
    }

    private static boolean isInside(javafx.scene.Node root, javafx.scene.Node n) {
        for (javafx.scene.Node at = n; at != null; at = at.getParent()) {
            if (at == root) {
                return true;
            }
        }
        return false;
    }

    /** Review mode's Commit, Push and Open PR follow what the window may do now. */
    private void reviewActionsChanged() {
        AdeReviewMode mode = reviewMode;
        if (reviewing && mode != null) {
            mode.refreshActions();
        }
    }

    /** Review mode, while it shows (tests); null otherwise. */
    @Nullable
    AdeReviewMode reviewShown() {
        return reviewing ? reviewMode : null;
    }

    /** What review mode asks of the window. */
    private AdeReviewMode.Host reviewHost() {
        return new AdeReviewMode.Host() {
            @Override
            public void close() {
                closeReview();
            }

            @Override
            public void run(String id) {
                CommandRegistry commands = registry;
                if (commands != null) {
                    commands.run(id);
                }
            }

            @Override
            public @Nullable String unavailable(String id) {
                return AdeSessions.this.unavailable(id);
            }

            @Override
            public void commit(String message) {
                headerActions.commit(message);
            }

            @Override
            public AdeWindow.Echo echo() {
                return echo;
            }
        };
    }

    /** What the Diff pane needs from the window: the IDE, a folder's git, the echo area. */
    private AdeDiffPane.Host diffHost() {
        return new AdeDiffPane.Host() {
            @Override
            public @Nullable OverlayHost overlayHost() {
                return AdeSessions.this.overlayHost();
            }

            @Override
            public void openInIde(Path file, int line) {
                windows.openInIde(file, line);
            }

            @Override
            public void changes(
                    Path folder,
                    com.editora.git.GitService.ChangesBase base,
                    java.util.function.Consumer<com.editora.git.GitChanges.Result> done) {
                owner.folderChanges(folder, base, done);
            }

            @Override
            public void commitChanges(
                    Path folder, String hash, java.util.function.Consumer<com.editora.git.GitChanges.Result> done) {
                owner.commitChanges(folder, hash, done);
            }

            @Override
            public void treeChanges(
                    Path folder,
                    String from,
                    String to,
                    java.util.function.Consumer<com.editora.git.GitChanges.Result> done) {
                owner.treeChanges(folder, from, to, done);
            }

            @Override
            public AdeWindow.Echo echo() {
                return echo;
            }

            @Override
            public void update(String recordId, UnaryOperator<SessionRecord> change) {
                AdeSessions.this.update(recordId, change);
            }

            @Override
            public void reviewThreads(
                    Path folder,
                    java.util.function.BiConsumer<@Nullable Path, List<com.editora.config.ReviewThread>> done) {
                reviews.threads(folder, done);
            }

            @Override
            public boolean send(String prompt) {
                return sendFromPane(prompt);
            }

            @Override
            public AdeDiffPane.Memory memory() {
                return diffMemory;
            }

            @Override
            public void openReview() {
                AdeSessions.this.openReview(null);
            }

            @Override
            public void addComment(
                    Path folder, Path file, int line, String body, java.util.function.Consumer<@Nullable String> done) {
                reviews.add(folder, file, line, body, null, done);
            }

            @Override
            public void addFindings(
                    Path folder,
                    List<com.editora.review.AiReview.Finding> findings,
                    String agent,
                    java.util.function.Consumer<AdeAiReview.Stored> done) {
                reviews.addFindings(folder, findings, agent, done);
            }

            @Override
            public void dismissThread(
                    Path folder, String threadId, java.util.function.Consumer<@Nullable String> done) {
                reviews.dismiss(folder, threadId, done);
            }

            @Override
            public AdeFileHistory.Store fileHistory() {
                return owner.fileHistory();
            }

            @Override
            public void tellAgent(AgentSession session, String note) {
                AdeSessions.this.tellAgent(session, note);
            }

            @Override
            public @Nullable AdeTurnCheckpoints checkpoints(AgentSession session) {
                for (AdeChat chat : chats.values()) {
                    if (chat.agentSession() == session) {
                        return chat.place == null ? null : chat.place.turnCheckpoints();
                    }
                }
                return null;
            }
        };
    }

    /**
     * {@code note} goes with the next prompt of the chat {@code session} runs, after what a rewind put back (a file's
     * History restored one file, decision D3 of docs/ade-ide-tools.md). Nothing when no chat here runs it.
     */
    void tellAgent(AgentSession session, String note) {
        for (AdeChat chat : chats.values()) {
            if (chat.agentSession() == session) {
                chat.rewindNote = AdeChatLifecycle.joined(chat.rewindNote, note);
                return;
            }
        }
    }

    /** The review threads as the IDE keeps them, for the Diff pane's Send comments. */
    private final AdeReviewThreads reviews;

    /**
     * Sends {@code prompt} from a side pane to the chat shown, as the composer's Send does; false, having said why,
     * when it cannot go now: no chat, or a turn running (the agent takes one prompt at a time).
     */
    boolean sendFromPane(String prompt) {
        String id = sides.focused.shownId;
        AdeChat chat = id == null ? null : chats.get(id);
        if (chat == null) {
            echo.say(tr("ade.session.noneOpen"));
            return false;
        }
        if (chat.transcript().busy()) {
            echo.say(tr("ade.diff.sendBusy"));
            return false;
        }
        String draft = sides.focused.composer.text();
        send(prompt);
        if (!sides.focused.composer.text().equals(prompt)) {
            return true;
        }
        // Not sent (the agent is off, the folder untrusted, the chat resuming): send left it in the composer. A draft
        // you were writing comes back; else the prompt waits there for Send.
        if (!draft.isBlank()) {
            sides.focused.composer.setText(draft);
        } else {
            echo.say(tr("ade.diff.sendInComposer"));
        }
        return false;
    }

    /**
     * Holds the computer awake while {@code session}'s turn runs, unless the window is gone or keep-awake is off in
     * Settings ({@code adeKeepAwake}, ADE UI/UX review 2026-12-11, W4); lets it go otherwise.
     */
    private void holdAwake(AgentSession session) {
        KeepAwake.set(
                session,
                session.transcript().busy()
                        && !disposed()
                        && shared.getSettings().isAdeKeepAwake());
    }

    /** How many sessions wait on you: the window's header pill and title bar (W5). */
    @Override
    public javafx.beans.value.ObservableIntegerValue waiting() {
        return attention.waiting();
    }

    /** The folder a chat works in: its worktree, else its project. */
    static Path workFolder(SessionRecord r) {
        String f = r.worktreeFolder() != null ? r.worktreeFolder() : r.projectFolder();
        return Path.of(f);
    }

    /**
     * Attach Selection to Prompt (G12): {@code mention}, terminal text, on the shown session's prompt; null says the
     * terminal had nothing to take.
     */
    void attachFromPane(@Nullable AgentMention mention) {
        if (sides.focused.shownId == null) {
            echo.say(tr("ade.session.noneOpen"));
            return;
        }
        if (mention == null) {
            echo.say(tr("ade.terminal.attachNothing"));
            return;
        }
        sides.focused.composer.addMention(mention);
        sides.focused.composer.focusInput();
        echo.say(tr("ade.terminal.attached"));
    }

    /**
     * Ask the Agent from a side pane (W24): {@code prompt} goes into the shown session's composer, after what is written
     * there, with the focus, for the user to read and send; nothing is sent. As Fix checks drafts its prompt.
     */
    void draftFromPane(String prompt) {
        if (sides.focused.shownId == null) {
            echo.say(tr("ade.session.noneOpen"));
            return;
        }
        sides.focused.composer.draft(prompt);
        sides.focused.composer.focusInput();
        echo.say(tr("ade.ask.drafted"));
    }

    @Override
    public boolean shown(AgentSession session) {
        return !disposed(); // every chat the ADE runs keeps its transcript, shown or not
    }

    @Override
    public void show(AgentSession session, boolean ask) {
        AdeChat chat = lifecycle.chatOf(session);
        if (ask && chat != null && !sides.showing(chat.id)) {
            record(chat.id).ifPresent(r -> echo.warn(tr("ade.session.needsYou", titleOf(r))));
        }
    }

    @Override
    public void busyChanged(AgentSession session) {
        holdAwake(session);
        AdeChat chat = lifecycle.chatOf(session);
        AdeComposer side = chat == null ? null : composerOf(chat.id);
        if (side != null) {
            side.setBusy(session.transcript().busy());
        }
        if (chat != null && !session.transcript().busy()) {
            lifecycle.stopEnded(chat);
        }
        if (chat != null) {
            idle.touch(chat.id); // a turn (or a resume) began or ended
            idle.changed();
            looksStuck.turnChanged(chat); // the loop watch starts again; a stuck card goes with the turn (H7)
        }
    }

    /**
     * What a chat's agent runs with no prompt's turn changed: the chat's row says it works while a background command
     * or a turn of the agent's own runs, and the idle release keeps its agent (docs/ade-sessions.md, "Idle release").
     */
    @Override
    public void backgroundChanged(AgentSession session, AcpJson.Background was) {
        AdeChat chat = lifecycle.chatOf(session);
        if (chat == null || disposed()) {
            return;
        }
        lifecycle.backgroundChanged(chat, session, was);
        idle.touch(chat.id);
        idle.changed();
    }

    /** A live tool call update of a chat's turn: the loop watch reads it (H7); the Editora Agent keeps its own. */
    @Override
    public void toolCall(AgentSession session, AcpJson.Update update) {
        AdeChat chat = lifecycle.chatOf(session);
        if (chat != null && !session.agent().inProcess()) {
            looksStuck.toolCall(chat, update);
        }
    }

    /** What Looks stuck asks of the window (H7). */
    private AdeLooksStuck.Host looksStuckHost() {
        return new AdeLooksStuck.Host() {
            @Override
            public void changed(String id) {
                looksStuckChanged(id);
            }

            @Override
            public void stop(AdeChat chat) {
                chatActions.pause(chat.id); // as Stop does: a queue waits rather than going on
                lifecycle.stop(chat);
            }

            @Override
            public boolean nudge(AdeChat chat, String note) {
                return chatActions.nudge(chat, note);
            }

            @Override
            public void began(AdeChat chat, com.editora.agent.LoopWatch.Rule rule) {
                attentionStats().add(AttentionStats.Kind.LOOKS_STUCK); // H12
                attention.notice(chat, AgentAttention.Notice.LOOKS_STUCK);
            }
        };
    }

    /** The window's chat lifecycle: starting, sending to and stopping its chats (tests). */
    AdeChatLifecycle lifecycle() {
        return lifecycle;
    }

    /** The Attention counts of this window's config folder (H12). */
    private AttentionStats attentionStats() {
        return AttentionStats.in(shared.getConfigDir());
    }

    /** Chat {@code id} began or stopped looking stuck: its row, the waiting count and its dock's card follow. */
    private void looksStuckChanged(String id) {
        if (disposed()) {
            return;
        }
        list.setStuck(looksStuck.stuckIds());
        attention.listed(records.all());
        AdeChatSide side = sides.sideOf(id);
        AdeChat chat = chats.get(id);
        AdeTranscript view = side == null ? null : side.view;
        if (view != null && chat != null) {
            view.dock().setStuck(stuckCard(chat));
        }
    }

    /** The Looks stuck card of {@code chat}'s dock, or null when its turn does not look stuck. */
    private AdeDecisionDock.@Nullable Stuck stuckCard(AdeChat chat) {
        AgentSession own = chat.session;
        return looksStuck.card(chat, own != null && own.takesPromptsDuringTurn());
    }

    @Override
    public void started(AgentSession session) {
        AdeChat chat = lifecycle.chatOf(session);
        AdeComposer side = chat == null ? null : composerOf(chat.id);
        if (side != null) {
            side.setAgent(session.agent().displayName());
        }
        if (!disposed() && AdeAgentChoices.learn(shared.getSettings(), session)) {
            shared.saveSettings(); // what New session offers for this agent before it runs
        }
        if (side != null && chat != null) {
            showChoices(side, chat);
        }
        if (chat != null) {
            idle.unmarkReleased(chat.id); // it runs again, whoever started it
            idle.release(); // one more live agent: over the cap, the least recently used idle one goes
        }
    }

    @Override
    public void activity(AgentSession session, @Nullable String text, boolean needsYou) {
        AdeChat chat = lifecycle.chatOf(session);
        if (chat == null) {
            return;
        }
        if (needsYou && !chat.waiting) {
            chat.waiting = true;
            chat.waitingSince = System.currentTimeMillis();
            attentionStats().add(AttentionStats.Kind.ASKED); // H12
            attention.notice(chat, AgentAttention.Notice.NEEDS_YOU);
            sideSessions.needsYou(chat.id); // its parent's note: only you answer it (D8)
        } else if (!needsYou) {
            if (chat.waiting && chat.waitingSince > 0) {
                attentionStats().add(AttentionStats.Kind.WAITED_MILLIS, System.currentTimeMillis() - chat.waitingSince);
            }
            chat.waiting = false;
            chat.waitingSince = 0;
        }
        if (needsYou) {
            idle.touch(chat.id);
            update(chat.id, r -> r.withStatus(SessionRecord.Status.NEEDS_YOU));
        } else if (session.transcript().busy()) {
            update(
                    chat.id,
                    r -> r.status() == SessionRecord.Status.WORKING ? r : r.withStatus(SessionRecord.Status.WORKING));
        }
    }

    @Override
    public void remember(AgentSession session, String acpSessionId, String cwd, String label, String agentId) {
        AdeChat chat = lifecycle.chatOf(session);
        if (chat == null) {
            return;
        }
        long now = System.currentTimeMillis();
        update(chat.id, r -> r.withAcpSessionId(acpSessionId).withUpdatedAt(now));
        // The IDE's Chats list reads the catalog; agent-sessions.json is kept as a mirror for a downgrade.
        shared.agentSessions(
                h -> h.remember(acpSessionId, cwd, label, Instant.now().getEpochSecond(), agentId));
    }

    /**
     * {@code session}'s mode or model changed: its record keeps them, for a relaunch, and its agent is put in them again
     * each time it starts (an idle release, a hand off). The chips follow.
     */
    @Override
    public void choicesChanged(AgentSession session) {
        AdeChat chat = lifecycle.chatOf(session);
        if (chat == null || disposed()) {
            return;
        }
        session.startWith(session.modelId(), session.modeId());
        startChoicesChanged(chat);
        AdeObjectives o = objectives;
        if (o != null) {
            o.modeChanged(); // C2: a plan approved takes a gated objective out of planning
        }
    }

    @Override
    public com.editora.mcp.McpChats.@Nullable Sessions sessionTools(String chatId) {
        return sessionTools.forChat(chatId);
    }

    @Override
    public @Nullable String worktreeFolder(String chatId) {
        return record(chatId).map(SessionRecord::worktreeFolder).orElse(null);
    }

    /** Chat {@code chatId}'s extra folders, as its record keeps them (G16). */
    @Override
    public List<String> extraFolders(String chatId) {
        return record(chatId).map(SessionRecord::extraFolders).orElse(List.of());
    }

    /**
     * Starts chat {@code id}'s agent again so it takes its folders (G16): an idle live one is let go now and resumes on
     * the next prompt, with them; a busy one after its turn. True when it waits for the turn.
     */
    boolean restartForFolders(String id) {
        AdeChat chat = chats.get(id);
        AgentSession s = chat == null ? null : chat.session;
        if (s == null || !s.isLive()) {
            return false; // not running: it starts with them
        }
        if (s.transcript().busy()) {
            restartAfterTurn.add(id);
            return true;
        }
        restartNow(id);
        return false;
    }

    private void restartNow(String id) {
        AdeChat chat = chats.get(id);
        AgentSession s = chat == null ? null : chat.session;
        if (s != null && s.isLive() && !s.transcript().busy()) {
            s.dispose();
            idle.markReleased(id); // resumed from its session file on the next prompt, with --add-dir
        }
    }

    /** Whether {@code chat}'s agent has a debug session of its own alive on its folder. Builds nothing. FX thread. */
    private boolean debugsItself(AdeChat chat) {
        AdeChatPlace place = chat.place;
        String starter = place == null ? null : place.debugStarter();
        Path folder = place == null ? null : place.folder();
        if (starter == null || folder == null) {
            return false;
        }
        com.editora.project.ProjectServices live = windows.projectServices().live(folder);
        com.editora.project.FolderDebugger d = live == null ? null : live.debuggerIfBuilt();
        return d != null && d.startedBy(starter) != null;
    }

    /** The window's live chats with the folder each works in: where a debug stop's Paused card goes. */
    private List<AdeDebugStops.Chat> debugChats() {
        List<AdeDebugStops.Chat> out = new ArrayList<>();
        for (Map.Entry<String, AdeChat> e : chats.entrySet()) {
            AdeChat chat = e.getValue();
            SessionRecord r = record(e.getKey()).orElse(null);
            if (chat.session == null || r == null) {
                continue;
            }
            Path folder = chat.context(r).folder();
            out.add(new AdeDebugStops.Chat(
                    e.getKey(),
                    folder == null ? null : folder.toAbsolutePath().normalize(),
                    chat.transcript(),
                    chat.place == null ? null : chat.place.debugStarter()));
        }
        return out;
    }

    /** Shows the Debug pane, or focuses it when it shows already. */
    private void showDebugPane() {
        if ("debug".equals(panes.shown())) {
            panes.focus();
            return;
        }
        CommandRegistry commands = registry;
        if (commands != null) {
            commands.run(AdeWindow.paneCommand("debug"));
        }
    }

    /** The Paused cards and pause marks (tests). */
    @Nullable
    AdeDebugStops debugStops() {
        return debugStops;
    }

    /** The focused side's chat and header, for the folders and Tools commands. */
    @Nullable
    AdeChat focusedChat() {
        return sides.focused.view == null ? null : sides.focused.shownChat;
    }

    AdeSessionHeader focusedHeader() {
        return sides.focused.header;
    }

    SharedConfig sharedConfig() {
        return shared;
    }

    AdeWindow.Echo echoArea() {
        return echo;
    }

    @Nullable
    Window ownerWindow() {
        return window;
    }

    Optional<SessionRecord> recordOf(String id) {
        return record(id);
    }

    /** {@code session}'s agent refused mode {@code modeId}: the next New session does not offer it as the last used. */
    @Override
    public void modeRefused(AgentSession session, String modeId) {
        if (!disposed()) {
            lifecycle.forgetStartMode(session.agent().id(), modeId);
        }
    }

    /** {@code chat}'s start choices are its record's model and mode now; the side showing it shows them. */
    private void startChoicesChanged(AdeChat chat) {
        AgentSession session = chat.agentSession();
        String model = session.startModelId();
        String mode = session.startModeId();
        update(
                chat.id,
                r -> java.util.Objects.equals(r.model(), model) && java.util.Objects.equals(r.mode(), mode)
                        ? r
                        : r.withModelAndMode(model, mode));
        AdeComposer side = composerOf(chat.id);
        if (side != null) {
            showChoices(side, chat);
        }
    }

    /** Shows {@code chat}'s model and mode in {@code composer}'s chips. */
    private void showChoices(AdeComposer composer, AdeChat chat) {
        composer.setChoices(
                choices.state(AdeAgentChoices.Kind.MODEL, chat), choices.state(AdeAgentChoices.Kind.MODE, chat));
        composer.setEffort(choices.effortState(chat)); // where the agent offers an effort level (U13)
    }

    /** Shows the model and mode {@code record}, a chat shown read-only from its log, starts with (U17). */
    private void showChoices(AdeComposer composer, SessionRecord record) {
        composer.setChoices(
                choices.state(AdeAgentChoices.Kind.MODEL, record), choices.state(AdeAgentChoices.Kind.MODE, record));
        composer.setEffort(null); // offered only while an agent runs
    }

    /**
     * A pick on the chips of the chat {@code side} shows read-only from its log: kept in its record, which Open, or a
     * prompt, resumes it with (ADE re-check 2026-12-11: the preview showed no chips at all).
     */
    private void pickForPreview(AdeChatSide side, AdeAgentChoices.Kind kind, String id) {
        String shownId = side.shownId;
        SessionRecord record = shownId == null || kind == AdeAgentChoices.Kind.EFFORT
                ? null
                : record(shownId).orElse(null);
        if (record == null || disposed() || lifecycle.current(record) != null) {
            return;
        }
        SessionRecord picked = AdeAgentChoices.withChoice(record, kind, id);
        records.put(picked); // read as it is before the catalog lists it back
        update(record.id(), r -> AdeAgentChoices.withChoice(r, kind, id));
        showChoices(side.composer, picked);
        echo.say(tr(
                kind == AdeAgentChoices.Kind.MODE ? "ade.choice.mode.later" : "ade.choice.model.later",
                choices.state(kind, picked).name()));
    }

    /** What the chats' modes and models ask of the window. */
    private AdeAgentChoices.Host choicesHost() {
        return new AdeAgentChoices.Host() {
            @Override
            public Settings settings() {
                return shared.getSettings();
            }

            @Override
            public void say(String text) {
                echo.say(text);
            }

            @Override
            public @Nullable OverlayHost overlay() {
                return overlay;
            }

            @Override
            public @Nullable Window window() {
                return window;
            }

            @Override
            public void startChoicesChanged(AdeChat chat) {
                AdeSessions.this.startChoicesChanged(chat);
            }
        };
    }

    /** Shows the chat this window runs live as {@code acpSessionId}; false when none ({@link AdeChatLifecycle#showLive}). */
    boolean showLive(String acpSessionId) {
        return lifecycle.showLive(acpSessionId);
    }

    // --- the split view (docs/ade-sessions.md, "Split view") ----------------------------------------------------

    /** Runs {@code task} on the other side, as though it were focused; the focus stays where it is. */
    private void onParked(Runnable task) {
        try {
            sides.onParked(task);
        } finally {
            followFocused();
        }
    }

    /**
     * The side panes, the PR banner and watch, and the window's title follow the focused side's chat. The banner is
     * one node: it moves to the focused side when that side shows a chat.
     */
    private void followFocused() {
        String id = sides.focused.shownId;
        SessionRecord r = id == null ? null : record(id).orElse(null);
        AdeChat chat = id == null ? null : chats.get(id);
        if (pr.banner.getParent() != sides.focused.top) { // the one PR banner goes under the focused side's header
            sides.parked.top.getChildren().remove(pr.banner);
            sides.focused.top.getChildren().add(pr.banner);
        }
        if (chat != null && r != null && sides.focused.view != null) {
            AdePane.Context context = chat.context(r);
            panes.followChat(context);
            prWatch.follow(r, context.folder());
        } else if (r != null) {
            panes.followChat(previewContext(r)); // an unopened chat's preview: its folder
            prWatch.follow(null, null);
        } else {
            panes.follow(null);
            prWatch.follow(null, null);
        }
        showInTitle(r);
        availabilityChanged.run(); // the card commands act on the focused side's cards
    }

    /**
     * The side holding {@code side} takes the focus (a click or the keyboard went into it): the sidebar selects its
     * chat and fills it from now on, and the side panes follow its chat. Nothing when it has the focus already.
     */
    void focusSide(BorderPane side) {
        if (disposed() || !sides.focus(side)) {
            return;
        }
        followFocused();
        String id = sides.focused.shownId;
        if (id == null || !list.select(id)) {
            list.clearSelection(); // the sidebar's selection is always the focused side's chat
        }
    }

    /**
     * {@code ade.toggleSplit}: a second side opens beside the chat, focused and empty; or the other side closes. The
     * side that stays is the focused one, unless it is empty and the other shows a session: open then close at once
     * (a peek, or the chord pressed by mistake) left "No session open", and the session worked in went from view (ADE
     * UI/UX review 2026-12-11, V2).
     */
    void toggleSplit() {
        if (sides.middle.isOpen()) {
            if (sides.focused.shownId == null && sides.parked.shownId != null) {
                boolean keys = keysIn(sides.middle.sideOf(sides.focused.center));
                focusSide(sides.parked.center); // the side with a session stays, and the sidebar selects it
                if (keys) { // the keyboard was in the side that closes: it goes to the one that stays
                    sides.focused.composer.focusInput();
                }
            }
            onParked(this::keepDraft); // the closing side's draft stays with its chat
            sides.clearParked();
            sides.middle.close(sides.focused.center);
            idle.changed();
            echo.say(tr("ade.split.closed"));
            return;
        }
        sides.middle.open();
        focusSide(sides.parked.center);
        showEmpty();
        splitTitles();
        list.focusList();
        echo.say(tr("ade.split.opened"));
        splitHint = true;
    }

    /** Whether the keyboard focus is in {@code region} now. */
    private static boolean keysIn(Region region) {
        javafx.scene.Scene scene = region.getScene();
        for (javafx.scene.Node n = scene == null ? null : scene.getFocusOwner(); n != null; n = n.getParent()) {
            if (n == region) {
                return true;
            }
        }
        return false;
    }

    /**
     * The split view's strips name the session each side shows (ADE UI/UX review 2026-12-11, W8): run whenever a side
     * shows another session or a title may have changed. Nothing is drawn when no title changed.
     */
    private void splitTitles() {
        sides.middle.setTitles(titleOn(sides.middle.left()), titleOn(sides.middle.right()));
    }

    /** The title of the session side {@code pane} shows, or null for none. */
    private @Nullable String titleOn(BorderPane pane) {
        String id = (pane == sides.focused.center ? sides.focused : sides.parked).shownId;
        return id == null ? null : record(id).map(AdeSessions::titleOf).orElse(null);
    }

    /** Whether the echo area still says {@code ade.split.opened}: cleared once a chat is picked for that side. */
    private boolean splitHint;

    /** Whether the split view is open (tests). */
    boolean splitOpen() {
        return sides.middle.isOpen();
    }

    /** The middle column (tests). */
    AdeSplitView split() {
        return sides.middle;
    }

    /** The chat the side the focus is not on shows, or null (tests). */
    @Nullable
    AdeChat otherShownChat() {
        return sides.middle.isOpen() ? sides.parked.shownChat : null;
    }

    /** The chat the side the focus is not on shows, or null (tests). */
    @Nullable
    String otherShownId() {
        return sides.otherShownId();
    }

    /**
     * Whether the other side shows chat {@code id}: a chat shows on one side only, so the focus moves there instead,
     * and the echo area says so.
     */
    private boolean shownOnOtherSide(String id) {
        if (!sides.otherShows(id)) {
            return false;
        }
        focusSide(sides.parked.center);
        echo.say(tr("ade.split.otherSide"));
        return true;
    }

    /** The session header of the side showing chat {@code id}, or null when none does. */
    private @Nullable AdeSessionHeader headerOf(String id) {
        AdeChatSide side = sides.sideOf(id);
        return side == null ? null : side.header;
    }

    /** The composer of the side showing chat {@code id}, or null when none does. */
    private @Nullable AdeComposer composerOf(String id) {
        AdeChatSide side = sides.sideOf(id);
        return side == null ? null : side.composer;
    }

    /** Chat {@code id} left the window: the side showing it shows the empty state. */
    private void unshow(String id) {
        idle.forget(id);
        if (id.equals(sides.focused.shownId)) {
            showEmpty();
        } else if (sides.otherShows(id)) {
            onParked(this::showEmpty);
        }
    }

    @Override
    public List<@Nullable Region> centerRegions() {
        AdeReviewMode mode = reviewMode;
        if (reviewing && mode != null) {
            List<@Nullable Region> out = new ArrayList<>();
            out.add(mode.view()); // review mode is the middle column's one region while it shows (P8)
            out.add(null);
            return out;
        }
        return sides.centerRegions();
    }

    @Override
    public Region focusedCenter() {
        AdeReviewMode mode = reviewMode;
        return reviewing && mode != null ? mode.view() : sides.focusedCenter();
    }

    @Override
    public void saveState(com.editora.config.AdeWindowState state) {
        state.collapsedGroups = list.collapsedKeys();
        state.allProjectsOpen = list.allProjectsOpen();
        state.hideDoneSessions = list.hidesDone();
        com.editora.config.AdeWindowState pending = restoreSplit;
        if (pending != null) {
            // Not listed yet: what was read is kept as it was.
            state.split = pending.split;
            state.splitDivider = pending.splitDivider;
            state.splitChats = pending.splitChats;
            state.splitFocus = pending.splitFocus;
            return;
        }
        sides.save(state);
    }

    @Override
    public void restoreState(com.editora.config.AdeWindowState state) {
        list.setFolds(state.collapsedGroups, state.allProjectsOpen);
        list.setHideDone(state.hideDoneSessions);
        sides.middle.setDivider(state.splitDivider);
        if (state.split || !state.splitChats.get(0).isEmpty()) {
            restoreSplit = state;
            restoreSplitWhenListed();
        }
    }

    /**
     * Opens the split view {@code ade-state.json} kept, with its chats, once the catalog has listed them; with the
     * split closed, shows the one chat it kept, unless a chat is shown by then.
     */
    private void restoreSplitWhenListed() {
        com.editora.config.AdeWindowState saved = restoreSplit;
        if (saved == null || !records.isOpen() || disposed()) {
            return;
        }
        restoreSplit = null;
        if (!saved.split) {
            Optional<SessionRecord> kept = record(saved.splitChats.get(0));
            if (sides.focused.shownId == null && kept.isPresent()) {
                list.select(kept.get().id()); // shows it, as a click does: no agent starts
            }
            return;
        }
        if (!sides.middle.isOpen()) {
            sides.middle.open();
        }
        // The left side is the one the fields hold now: the right is filled on the other.
        record(saved.splitChats.get(0)).ifPresent(this::show);
        Optional<SessionRecord> right = record(saved.splitChats.get(1));
        onParked(() -> right.ifPresentOrElse(this::show, this::showEmpty));
        if (saved.splitFocus == 1) {
            focusSide(sides.parked.center);
        } else {
            String id = sides.focused.shownId;
            if (id != null) {
                list.select(id);
            }
        }
    }

    // --- idle release (docs/ade-sessions.md, "Idle release"; AdeIdleRelease) -------------------------------------

    /** Releases the chats idle past the delay, and those over the cap (tests; {@link AdeIdleRelease#release}). */
    void releaseIdle() {
        idle.release();
    }

    /** Whether chat {@code id}'s agent was released while idle (tests). */
    boolean releasedIdle(String id) {
        return idle.isReleased(id);
    }

    /** Puts {@code clock} (nanoseconds), {@code delay} and {@code cap} into the idle release (tests). */
    void idleForTest(java.util.function.LongSupplier clock, long delayNanos, int cap) {
        idle.forTest(clock, delayNanos, cap);
    }

    // --- for tests -------------------------------------------------------------------------------------------------

    /** Chat {@code id}'s kept draft while it is not shown, or null. */
    @Nullable
    String draftOf(String id) {
        return drafts.get(id);
    }

    /** The window's motion clock (tests, screenshots). */
    AdeMotion.Clock motion() {
        return motion;
    }

    AdeSessionList list() {
        return list;
    }

    AdeComposer composer() {
        return sides.focused.composer;
    }

    /** The composer of the side showing chat {@code id}, either side of the split view; null when none does (tests). */
    @Nullable
    AdeComposer composerShowing(String id) {
        return composerOf(id);
    }

    @Nullable
    AdeTranscript view() {
        return sides.focused.view;
    }

    /** Whether a side of the middle column shows its transcript from {@code chat}, that very object (tests). */
    boolean showsFrom(@Nullable AdeChat chat) {
        return chat != null
                && (sides.focused.shownChat == chat && sides.focused.view != null
                        || sides.middle.isOpen() && sides.parked.shownChat == chat && sides.parked.view != null);
    }

    @Nullable
    String shownId() {
        return sides.focused.shownId;
    }

    @Nullable
    AdeChat chat(String id) {
        return chats.get(id);
    }

    /** The side panes' folder services: the Run pane's runs, for the agents' {@code apply_changes}. */
    AdePaneServices paneServices() {
        return paneServices;
    }

    /** What the agents are told of the configurations the Run pane started (tests). */
    AdeRunNotes runNotes() {
        return paneServices.runNotes;
    }

    /** The chats' Auto-fix switches (tests). */
    AdeAutofixSwitch autofix() {
        return pr.autofix;
    }

    /** Queues {@code text} on chat {@code id}, as Send does while its turn runs (tests). */
    void queueForTest(String id, String text) {
        chatActions.queue(
                java.util.Objects.requireNonNull(chats.get(id)), new AgentPanel.Outgoing(text, List.of(), false));
    }

    /** Send now on the first row of chat {@code id}'s queue, as its button does. */
    void sendQueuedForTest(String id) {
        AdeChat chat = java.util.Objects.requireNonNull(chats.get(id));
        chatActions.sendNow(chat, chatActions.queued(id).getFirst());
    }

    boolean queuePausedForTest(String id) {
        return chatActions.paused(id);
    }

    @Nullable
    SessionCatalog catalog() {
        return records.catalog();
    }

    /** The catalog's records as this window last heard them. */
    List<SessionRecord> records() {
        return records.all();
    }

    /** Runs {@code then} after every catalog change queued so far is written. */
    void afterWrites(Runnable then) {
        SessionCatalogs.of(shared).run(c -> then.run());
    }
}
