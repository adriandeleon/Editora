package com.editora.ui;

import java.lang.ref.WeakReference;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.beans.value.ChangeListener;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.stage.Window;

import com.editora.command.CommandRegistry;
import com.editora.config.Settings;
import com.editora.csv.CsvParser;
import com.editora.editops.PythonScan;
import com.editora.editor.ControlNames;
import com.editora.editor.EditorBuffer;
import com.editora.editor.UiZoom;
import com.editora.editor.crypto.EncryptionState;
import com.editora.editorconfig.EditorConfigCharset;
import com.editora.git.GitOperation;
import com.editora.github.ChecksParser;
import com.editora.github.Forge;
import com.editora.perf.BlockingSites;
import com.editora.perf.OffFx;
import com.editora.text.LanguageNames;
import com.editora.text.LanguageRegistry;
import com.editora.vfs.Vfs;
import org.fxmisc.richtext.CodeArea;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The bottom status bar: a transient "echo area" message on the left (driven by
 * {@link com.editora.ui.MainController#setStatus}) and right-aligned, clickable segments showing
 * the active buffer's cursor position/selection, language, indentation, line endings, and encoding.
 *
 * <p>Clickable segments dispatch a registered {@link com.editora.command.Command} (per the project's
 * command-driven convention) rather than wiring logic directly. Segments update live: the bar
 * re-binds its listeners to the active buffer via {@link #attach(EditorBuffer)} on every tab switch,
 * mirroring {@link FileInformationPanel}.
 */
public final class StatusBar extends HBox {

    private final Supplier<EditorBuffer> activeBuffer;
    private final CommandRegistry registry;
    private final Supplier<Settings> settings;

    /**
     * The echo line. Deliberately <b>empty</b> when idle rather than showing a standing "Ready": a
     * placeholder that is present on every frame but says nothing trains the eye to skip the one region of
     * the bar that real messages land in.
     */
    private final StatusSegment echo = new StatusSegment(() -> registry().run("view.messageLog"));
    /** In-memory, session-only history of echo messages, shown by clicking the echo area. */
    private final MessageLog messageLog = new MessageLog();

    /**
     * Count of errors recorded since the log was last opened. Stays up after the echo has moved on, so a
     * failure the user was not looking at leaves something behind that says so.
     */
    private final StatusSegment unreadErrors =
            new StatusSegment(() -> registry().run("view.messageLog"));

    /**
     * What background work is running, so an operation that takes a minute is distinguishable from a hang.
     * Hidden entirely when idle — a permanently-present empty segment would be chrome that earns nothing.
     */
    private final Label backgroundTasks = new Label();

    private final ProgressBar backgroundProgress = new ProgressBar(0);

    /** Built by {@link #messageLogPopup()} the first time the Message Log is opened. */
    private @Nullable MessageLogPopup messageLogPopup;

    private @Nullable Runnable onOpenDoctor;
    private @Nullable OverlayHost messageLogHost;
    /** Git branch + ahead/behind, "No Git" outside a repository, "Git off" when disabled; opens the dropdown. */
    private final Label git = segment("git.switchBranch", tr("statusbar.tip.gitSwitch"));
    /** The node id of the checks segment — the checks list card anchors itself to it. */
    static final String GITHUB_CHECKS_ID = "status-github-checks";

    /** GitHub PR CI checks roll-up (✓/✗/○ + PR number + counts); clickable → the list of checks. Hidden
     *  unless the current branch has a PR with checks. */
    private final Label githubChecks = checksSegment();

    /** The forge whose checks the segment shows; its click runs that forge's Show Checks. */
    private Forge checksForge = Forge.GITHUB;

    /** The last roll-up each forge gave (absent: none), so one forge's "none" does not hide the other's. */
    private final java.util.EnumMap<Forge, ChecksParser.ChecksSummary> forgeChecks =
            new java.util.EnumMap<>(Forge.class);

    private final java.util.EnumMap<Forge, Integer> forgeCheckPrs = new java.util.EnumMap<>(Forge.class);

    /** The checks segment: its click runs the Show Checks of the forge it shows. */
    private StatusSegment checksSegment() {
        StatusSegment label = new StatusSegment(() -> registry().run(checksForge.cmd("showChecks")));
        label.getStyleClass().add("status-segment");
        String hint = tr("statusbar.tip.githubChecks");
        label.setAccessibleHelp(hint);
        ControlNames.tip(label, hint);
        return label;
    }
    /**
     * The active file's language server and its state ("LSP: jdtls · working"); clicking opens its menu (restart, log,
     * Problems, Doctor, settings). Shown while the file is served, and while its server is stopped or failed, marked
     * as a problem: it used to vanish the moment a server crashed (LSP/DAP review 2026-12-06, U3).
     */
    private final StatusSegment lsp = lspSegment();

    private Runnable onLspClicked = () -> registry().run("tool.problems");

    private StatusSegment lspSegment() {
        StatusSegment label = new StatusSegment(() -> this.onLspClicked.run());
        label.getStyleClass().addAll("status-segment", "status-lsp");
        String hint = tr("statusbar.tip.lsp");
        label.setAccessibleHelp(hint);
        ControlNames.tip(label, hint);
        return label;
    }

    /** Sets what clicking the language-server segment does (its menu). */
    public void setOnLspClicked(Runnable action) {
        this.onLspClicked = action == null ? () -> registry().run("tool.problems") : action;
    }

    /** The language-server segment, so its menu can anchor to it. */
    public javafx.scene.Node lspSegmentNode() {
        return lsp;
    }

    /** The state shown after the server's name ("working"), or empty; and whether it is a problem (stopped). */
    private String lspState = "";

    private boolean lspProblem;
    /**
     * The active {@code .http} file's environment ("Env: dev", "No environment"); clicking opens its environment menu
     * above the segment. Hidden for every other buffer and while the HTTP Client is off.
     */
    private final StatusSegment httpEnv = new StatusSegment(() -> this.onHttpEnvClicked.run());
    /** What clicking {@link #httpEnv} does (the controller opens the environment menu at the segment). */
    private Runnable onHttpEnvClicked = () -> {};
    /** The active Markdown buffer's lint issue count; click opens the Markdown Lint tool window. */
    private final Label markdownLint = segment("tool.markdownLint", tr("statusbar.tip.markdownLint"));
    /** Indeterminate progress shown while a language server is starting/loading; hidden once ready. */
    // Starts determinate (0) — an *indeterminate* ProgressBar runs an animation timeline that pulses the
    // whole scene continuously (even while hidden), starving nearby repaints. setLspLoading() flips it to
    // indeterminate only while a server is actually loading.
    private final ProgressBar lspProgress = new ProgressBar(0);
    /** Debugger state for the current session (e.g. "Debug: running"); clickable → Debug window. Hidden
     *  when there's no active debug session. */
    private final Label debug = segment("tool.debug", tr("statusbar.tip.debug"));
    /** Indeterminate progress while the debug session is starting; hidden once running/suspended. */
    private final ProgressBar debugProgress = new ProgressBar(0);

    /** "Update available" indicator; clickable → open the release page (and dismiss the notice). Hidden unless a
     *  newer, non-dismissed release is known. */
    private final Label update = segment("help.updateEditora", tr("statusbar.tip.update"));
    /** "Sync" problem marker; clickable → Settings ▸ Sync. Hidden unless the last settings sync failed. */
    private final Label syncProblem = segment("sync.setup", tr("statusbar.tip.syncProblem"));
    /** MCP server running indicator; clickable → copy the connection command. Hidden when the server is off. */
    private final Label mcp = segment("mcp.copyEndpoint", tr("statusbar.tip.mcp"));
    /** What the AI Agent is doing while a turn runs, amber while it waits for the user; opens the panel. */
    private final Label agent = segment("tool.agent", tr("statusbar.tip.agent"));
    /** How many files have agent changes you have not reviewed; a click goes to the next one. */
    private final Label agentReview = segment("agent.reviewNext", tr("statusbar.tip.agentReview"));
    /** In the agent layout, the chat's line: its mode, how full its context is, what it used. A click goes to it. */
    private final Label agentLayoutLine = segment("agent.focusChat", tr("statusbar.tip.agentLayout"));
    /**
     * Vim mode's line: the mode ({@code NORMAL}, {@code INSERT}, …), the half-typed command and a {@code q}
     * recording, or the {@code :} command line being typed. Shown only while Vim mode is on; clickable → Settings.
     */
    private final Label vim = segment("vim.settings", tr("statusbar.tip.vim"));
    /** "● REC" indicator shown only while a keyboard macro is being recorded; clickable → stop recording. */
    private final Label macroRec = segment("macro.stopRecording", tr("statusbar.tip.macroRec"));
    /** Remote-file indicator (⇅ SFTP); shown only for a remote buffer, clickable → manage connections. Its
     *  tooltip carries the {@code host:/path}. */
    private final Label remote = segment("remote.manageConnections", tr("statusbar.tip.remote"));

    private final Label position = segment("nav.goToLine", tr("statusbar.tip.goToLine"));
    /** What the bar lays out for {@link #position}: its text changes on every keystroke ({@link SteadyLabelBox}). */
    private final SteadyLabelBox positionBox = new SteadyLabelBox(position);
    /** CSV/TSV column indicator ("Field N of M"); clickable → copy the file as a Markdown table. */
    private final Label csvField = segment("csv.copyAsMarkdownTable", tr("statusbar.tip.csvField"));

    private final Label language = segment("buffer.setLanguage", tr("statusbar.tip.setLanguage"));
    /** The Python interpreter of the active Python file; click to pick another ({@code python.selectInterpreter}). */
    private final Label pythonInterpreter = segment("python.selectInterpreter", "");
    /** The active file's line coverage ("Coverage 82%"); click goes to the next missed or partly covered line. */
    private final Label coverage = segment("coverage.nextUncoveredLine", "");
    /** Lock + "Encrypted · 2" on an encrypted file; opens the encryption details card. */
    private final Label encryption = segment(EncryptionCoordinator.SHOW_INFO, "");
    /** The dictionary the active buffer is spell-checked with ({@code en-US}); clickable → the language
     *  picker. Hidden when the buffer is not being checked, so its presence also says that it is. */
    private final Label spell = segment("spell.setLanguage", tr("statusbar.tip.spell"));

    private final Label indent = segment("buffer.setTabSize", tr("statusbar.tip.setTabSize"));
    private final Label endings = segment("buffer.convertLineEndings", tr("statusbar.tip.convertEndings"));
    /** File size; clicking it toggles the File Information tool window. */
    private final Label size = segment("tool.fileInformation", tr("statusbar.tip.fileSize"));

    /** Words in a prose buffer (or in its selection); see {@link StatusWordCount}. */
    final StatusWordCount wordCount;

    /** The active file's encoding; clicking it offers Reopen / Save with Encoding. */
    private final Label encoding = segment("buffer.chooseEncoding", tr("statusbar.tip.encoding"));

    /**
     * Indent, line endings and encoding as ONE segment ({@code Tab 4 · LF · UTF-8}).
     *
     * <p>Three facts about how the same file is written to disk, which were three separately-divided
     * segments of an eleven-segment bar. Grouped, they read as the one thing they are and the eye has two
     * fewer boundaries to cross — while each part keeps its own click target and tooltip, so nothing is
     * traded away for the compaction (which is why this is a group and not a single relabelled segment
     * behind a menu: they run three different commands).
     */
    private final HBox formatGroup = formatGroup();
    /** Shown when an {@code .editorconfig} governs the active buffer; clickable → open that file. */
    private final Label editorConfig = segment("editorConfig.openActive", tr("statusbar.tip.editorConfig"));

    private final Label narrowed = segment("edit.widen", tr("statusbar.tip.narrowed"));
    /** "Snippet 2/3" while a snippet's tab stops are being filled in; clickable → leave the session. */
    private final Label snippet = segment("snippets.endSession", tr("statusbar.tip.snippet"));
    /** Read-only ("View mode") indicator; shown only when the active buffer is non-editable. */
    private final Label readOnly = segment("view.toggleReadOnly", tr("statusbar.tip.readOnly"));
    /** Text-zoom percentage (clickable to reset to 100%). */
    private final StatusSegment zoomPercent = new StatusSegment(() -> registry().run("view.textZoomReset"));

    private @Nullable EditorBuffer attached;
    /** Simple UI mode hides the git / language / tab-size / line-ending / encoding / LSP segments (size is kept). */
    private boolean simpleMode;
    /** Git feature on (setGitEnabled) and the active file actually in a repo (setGitBranch) — both gate the
     *  branch segment's visibility, so it's hidden for files outside any repo (or the no-file Welcome tab). */
    private boolean gitFeatureEnabled = true;

    private boolean gitInRepo;
    /** Latest GitHub PR check roll-up (null = hidden), so Simple-mode toggling can re-apply its visibility. */
    private ChecksParser.@Nullable ChecksSummary githubChecksSummary;
    /** Latest LSP server name + loading state, so Simple-mode toggling can re-apply their visibility. */
    private String lspServerName = "";

    private boolean lspLoadingState;
    /** Whether the app-wide MCP server is running, so Simple-mode toggling can re-apply its visibility. */
    private boolean mcpRunning;
    /** Caret / selection changes update only the cheap caret-dependent segments (Ln/Col + the CSV field) —
     *  NOT the file-size segment, which is O(document) and doesn't change when the caret moves. One key
     *  moves both the caret and the selection (and a drag moves them every mouse event), so the refresh is
     *  coalesced to one per pulse rather than run for each property (see {@link #scheduleCaretRefresh}). */
    private final InvalidationListener caretListener = obs -> scheduleCaretRefresh();

    private boolean caretRefreshPending;
    /** How many times the caret segments were recomputed (tests). */
    int caretRefreshes;
    /** Supersedes an in-flight background size count (a newer count, or another buffer). */
    private long sizeGen;
    /** The buffer the size segment currently describes; another buffer's size is never left showing. */
    private WeakReference<EditorBuffer> sizedBuffer = new WeakReference<>(null);
    /** A split has two views of the buffer, each with its own caret: follow the one the user is in. */
    private final ChangeListener<CodeArea> viewListener = (obs, old, now) -> {
        trackCaret(old, false);
        trackCaret(now, true);
        refreshCaretSegments();
    };
    /** The debounced edit subscription that recomputes the (O(n)) file-size segment once per typing burst. */
    private org.reactfx.@Nullable Subscription sizeSub;

    public StatusBar(Supplier<EditorBuffer> activeBuffer, CommandRegistry registry, Supplier<Settings> settings) {
        this.activeBuffer = activeBuffer;
        this.registry = registry;
        this.settings = settings;
        this.wordCount = new StatusWordCount(settings);

        getStyleClass().add("status-bar");
        echo.getStyleClass().add("status-message");
        echo.setAccessibleHelp(tr("statusbar.tip.messageLog"));
        ControlNames.tip(echo, tr("statusbar.tip.messageLog"));
        echo.setAccessibleText(tr("statusbar.tip.messageLog")); // until the first message: see setMessage
        unreadErrors.getStyleClass().add("status-unread-errors");
        unreadErrors.setAccessibleHelp(tr("statusbar.tip.unreadErrors"));
        ControlNames.tip(unreadErrors, tr("statusbar.tip.unreadErrors"));
        unreadErrors.setVisible(false);
        unreadErrors.setManaged(false);
        backgroundTasks.getStyleClass().add("status-segment");
        UiZoom.prefWidth(backgroundProgress, 60);
        setBackgroundTasks(null, 0);

        // Narrowing hides part of the file, so the indicator is not optional — without it a narrowed
        // buffer just looks like a truncated one. Clicking it widens.
        narrowed.getStyleClass().add("status-narrowed");
        narrowed.setText(tr("statusbar.narrowed"));
        narrowed.setVisible(false);
        narrowed.setManaged(false);
        // Tab is doing something else while a session runs, so that too is said where the eye checks.
        snippet.getStyleClass().add("status-snippet");
        snippet.setVisible(false);
        snippet.setManaged(false);

        editorConfig.getStyleClass().add("status-editorconfig");
        editorConfig.setText(tr("statusbar.editorConfig"));
        editorConfig.setVisible(false); // shown only when an .editorconfig governs the active buffer
        editorConfig.setManaged(false);

        readOnly.setText(tr("statusbar.readOnly"));
        readOnly.getStyleClass().add("status-readonly");

        git.getStyleClass().add("status-git");
        git.setText(tr("statusbar.noGit")); // always shown; updated by setGitBranch

        githubChecks.getStyleClass().add("status-git");
        githubChecks.setId(GITHUB_CHECKS_ID);
        githubChecks.setVisible(false); // shown only when the current branch's PR has checks
        githubChecks.setManaged(false);

        httpEnv.getStyleClass().addAll("status-segment", "status-http-env");
        httpEnv.setAccessibleHelp(tr("statusbar.tip.httpEnv"));
        ControlNames.tip(httpEnv, tr("statusbar.tip.httpEnv"));
        httpEnv.setVisible(false); // shown only for an .http buffer with the HTTP Client on
        httpEnv.setManaged(false);

        pythonInterpreter.getStyleClass().add("status-python");
        coverage.getStyleClass().add("status-coverage");
        coverage.setVisible(false); // shown only for a file a coverage report speaks of
        coverage.setManaged(false);
        encryption.getStyleClass().add("status-encryption");
        encryption.setVisible(false); // shown only on an encrypted file
        encryption.setManaged(false);
        pythonInterpreter.setVisible(false); // shown only on a Python file
        pythonInterpreter.setManaged(false);
        lsp.getStyleClass().add("status-lsp");
        lsp.setVisible(false); // shown only when the active file is served by a language server
        lsp.setManaged(false);

        mcp.getStyleClass().add("status-mcp");
        update.getStyleClass().add("status-update");
        update.setVisible(false); // shown only when a newer, non-dismissed release is available
        update.setManaged(false);
        syncProblem.setText(tr("statusbar.syncProblem"));
        syncProblem.getStyleClass().add("status-update");
        syncProblem.setVisible(false);
        syncProblem.setManaged(false);

        mcp.setText(tr("statusbar.mcp"));
        mcp.setVisible(false); // shown only while the MCP server is running
        mcp.setManaged(false);
        agentReview.getStyleClass().add("status-agent-change");
        agentReview.setVisible(false);
        agentReview.setManaged(false);
        agentLayoutLine.getStyleClass().add("status-agent-layout");
        agentLayoutLine.setVisible(false); // shown only in the agent layout
        agentLayoutLine.setManaged(false);
        agent.getStyleClass().add("status-agent");
        agent.setVisible(false); // shown only while an agent turn runs
        agent.setManaged(false);
        agent.setMaxWidth(320);

        vim.getStyleClass().add("status-vim");
        vim.setVisible(false); // shown only while Vim mode is on
        vim.setManaged(false);

        macroRec.getStyleClass().add("status-macro-rec");
        macroRec.setText(tr("statusbar.macroRec"));
        macroRec.setVisible(false); // shown only while a macro is being recorded
        macroRec.setManaged(false);

        remote.getStyleClass().add("status-remote");
        remote.setText(tr("statusbar.remote"));
        remote.setVisible(false); // shown only for a remote (SFTP) buffer
        remote.setManaged(false);

        lspProgress.getStyleClass().add("status-lsp-progress");
        UiZoom.prefWidth(lspProgress, 90);
        UiZoom.maxHeight(lspProgress, 10);
        lspProgress.setVisible(false); // shown only while a language server is loading
        lspProgress.setManaged(false);
        ControlNames.tip(lspProgress, tr("statusbar.tip.lspLoading"));
        debugProgress.getStyleClass().add("status-lsp-progress");
        UiZoom.prefWidth(debugProgress, 90);
        UiZoom.maxHeight(debugProgress, 10);
        debugProgress.setVisible(false);
        debugProgress.setManaged(false);
        ControlNames.tip(debugProgress, tr("statusbar.tip.debugLoading"));
        debug.setVisible(false);
        debug.setManaged(false);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        getChildren()
                .addAll(
                        vim,
                        agentLayoutLine,
                        echo,
                        unreadErrors,
                        spacer,
                        backgroundProgress,
                        backgroundTasks,
                        update,
                        syncProblem,
                        macroRec,
                        remote,
                        debugProgress,
                        debug,
                        lspProgress,
                        git,
                        githubChecks,
                        lsp,
                        markdownLint,
                        coverage,
                        httpEnv,
                        agentReview,
                        agent,
                        mcp,
                        readOnly,
                        zoomGroup(),
                        positionBox,
                        csvField,
                        pythonInterpreter,
                        encryption,
                        language,
                        spell,
                        narrowed,
                        snippet,
                        editorConfig,
                        formatGroup,
                        wordCount.label(),
                        size);
        pinSegmentWidths();
        refresh();
    }

    /**
     * Makes the echo line the <em>only</em> child that gives up space, so a long message can never squeeze
     * or shove the state segments beside it.
     *
     * <p>An {@link HBox} whose children don't fit shrinks each of them from its preferred toward its minimum
     * width, sharing the deficit out — and a {@link Label}'s minimum is just its ellipsis, so every segment
     * is shrinkable. A 200-character message (the {@link #MAX_ECHO_CHARS} cap) therefore ate into
     * {@code LSP: jdtls}, {@code Editable}, the caret position and the rest, or pushed them past the right
     * edge. Pinning every segment's minimum to its preferred width leaves the echo — explicitly shrinkable
     * to nothing — as the sole donor, so it ellipsizes and the segments stay whole; the full text is still
     * one click away in the message log. (Same fix as the Doctor pane's row labels.)
     */
    private void pinSegmentWidths() {
        echo.setMinWidth(0); // the one child that gives: it ellipsizes rather than displacing anything
        for (Node child : getChildren()) {
            if (child != echo && child instanceof Region region && HBox.getHgrow(region) != Priority.ALWAYS) {
                region.setMinWidth(Region.USE_PREF_SIZE); // never shrink a state segment
            }
        }
    }

    /**
     * The bar asks for no width of its own, though its segments do: they are pinned (see
     * {@link #pinSegmentWidths}), and an {@link HBox}'s minimum is the sum of its children's, so the bar's
     * would be every segment laid end to end — about 1160 px with a file open.
     *
     * <p>That number set the <em>window's</em> width. The bar sits in the window's {@code BorderPane}, which
     * lays out no narrower than its widest row, so in a narrower window (a full-screen one at 150% scaling
     * is only 1280 px) the whole layout ran past the right edge. The extended window's header is in that
     * layout and reserves room for the system buttons at its own right edge, which was then off-screen: the
     * title ran under the minimise / maximise / close buttons. Now the segments that don't fit run off the
     * end of the bar instead, and nothing else moves.
     */
    @Override
    protected double computeMinWidth(double height) {
        return snappedLeftInset() + snappedRightInset();
    }

    /**
     * Builds the file-format group: {@code Tab 4 · LF · UTF-8}.
     *
     * <p>Mirrors {@link #zoomGroup()}: the group carries the segment divider and the members drop their
     * own, so the three read as one segment. The separators are plain labels rather than {@code Separator}
     * controls — they are punctuation between words on one line, not a structural division.
     */
    private HBox formatGroup() {
        for (Label part : new Label[] {indent, endings, encoding}) {
            part.getStyleClass().add("status-format-part");
        }
        HBox group = new HBox(indent, formatSeparator(), endings, formatSeparator(), encoding);
        group.getStyleClass().add("status-format-group");
        return group;
    }

    private Label formatSeparator() {
        Label dot = new Label("\u00b7");
        dot.getStyleClass().add("status-format-sep");
        return dot;
    }

    /** The text-zoom control: {@code [ −  100%  + ]}, dispatching the zoom commands. */
    private HBox zoomGroup() {
        Button out = zoomButton("−", "view.textZoomOut");
        Button in = zoomButton("+", "view.textZoomIn");
        zoomPercent.setText("100%");
        zoomPercent.getStyleClass().addAll("status-segment", "text-zoom-percent");
        zoomPercent.setAccessibleHelp(tr("statusbar.tip.zoomReset"));
        ControlNames.tip(zoomPercent, tr("statusbar.tip.zoomReset"));
        HBox group = new HBox(out, zoomPercent, in);
        group.getStyleClass().add("text-zoom");
        return group;
    }

    /** A "−" or "+" that runs {@code commandId}, named after it: the command's title and its chord. */
    private Button zoomButton(String text, String commandId) {
        Button b = new Button(text);
        b.getStyleClass().addAll("text-zoom-button", "flat");
        b.setFocusTraversable(false);
        CommandTips.name(b, commandId);
        b.setOnAction(e -> registry.run(commandId));
        return b;
    }

    /** Builds a clickable segment that runs {@code commandId} when clicked, from the keyboard or a screen reader. */
    private StatusSegment segment(String commandId, String hint) {
        StatusSegment label = new StatusSegment(() -> registry().run(commandId));
        label.getStyleClass().add("status-segment");
        if (hint != null && !hint.isBlank()) {
            label.setAccessibleHelp(hint); // what a screen reader says it does (C112)
        }
        ControlNames.tip(label, hint);
        return label;
    }

    /** The registry, for a segment built in a field initializer before the constructor has set it. */
    private CommandRegistry registry() {
        return registry;
    }

    /**
     * Adds a plugin-contributed segment (text + optional command) at the right end of the status bar, with
     * {@code hint} ("Plugin: command") as its tooltip and accessible help. A segment with a command is a
     * keyboard-reachable button (Tab, then Enter or Space), not a mouse-only label.
     *
     * @return the segment, for {@link #removePluginSegment}
     */
    public Node addPluginSegment(String text, @Nullable String commandId, String hint) {
        Label seg = commandId != null && !commandId.isBlank()
                ? new StatusSegment(() -> registry.run(commandId))
                : new Label();
        seg.setText(text == null ? "" : text);
        seg.getStyleClass().add("status-segment");
        if (hint != null && !hint.isBlank()) {
            seg.setAccessibleHelp(hint);
            ControlNames.tip(seg, hint);
        }
        getChildren().add(seg);
        return seg;
    }

    /** Live collaboration's item: the active file's session (null hides it). */
    private @Nullable StatusSegment collab;

    private @Nullable Runnable collabAction;

    /**
     * Shows the active file's live-collaboration session ({@code text} null hides the item). With {@code onClick}
     * the item is a keyboard-reachable button (the host's: another invitation); without, a plain label.
     */
    public void setCollab(@Nullable String text, @Nullable String hint, @Nullable Runnable onClick) {
        if (text == null) {
            if (collab != null) {
                collab.setVisible(false);
                collab.setManaged(false);
            }
            collabAction = null;
            return;
        }
        if (collab == null) {
            StatusSegment seg = new StatusSegment(() -> {
                Runnable a = collabAction;
                if (a != null) {
                    a.run();
                }
            });
            seg.getStyleClass().add("status-segment");
            getChildren().add(seg);
            collab = seg;
        }
        collabAction = onClick;
        collab.setText(text);
        collab.setFocusTraversable(onClick != null);
        if (hint != null) {
            collab.setAccessibleHelp(hint);
            ControlNames.tip(collab, hint);
        }
        collab.setVisible(true);
        collab.setManaged(true);
    }

    /** Takes back a segment {@link #addPluginSegment} added (its plugin failed to start). */
    public void removePluginSegment(Node segment) {
        getChildren().remove(segment);
    }

    /**
     * Sets the transient echo-area message (called by MainController.setStatus) and logs it for the session.
     * The echo shows a single line only (a Label renders embedded newlines as line breaks, so a multi-line
     * message — e.g. a compiler error dump — would grow the whole status bar); the full text goes to the
     * message log, whose rows wrap and are copyable.
     *
     * <p>Shows {@code message} with the severity its catalog key implies: a {@code status.*Failed} /
     * {@code *Error} message is an error whichever of the ~90 call sites reported it through the plain
     * status channel (see {@link StatusSeverity}); everything else is ordinary echo text.
     */
    public void setMessage(@Nullable String message) {
        setMessage(message, StatusSeverity.of(message));
    }

    /**
     * Shows {@code message} in the echo line and records it with {@code severity}.
     *
     * <p>The echo shows one message and is replaced by the next, so an error that lands while the user is
     * mid-keystroke is overwritten moments later. Colouring it is half the answer; the other half is
     * {@link #refreshUnreadErrors()}, which keeps a marker up until someone opens the log — so a failure can
     * never disappear entirely unnoticed without the echo line being hijacked to hold it.
     */
    public void setMessage(@Nullable String message, MessageLog.Severity severity) {
        String line = echoLine(message);
        echo.setText(line);
        // Idle, the line is empty and the button reads as what it opens; with a message, as the message.
        echo.setAccessibleText(line.isBlank() ? tr("statusbar.tip.messageLog") : null);
        if (!line.isBlank()) {
            echo.announce(); // a screen reader reads the new message out (ACC-02, Pauta 6.2.0)
        }
        echo.getStyleClass().removeAll("status-echo-warn", "status-echo-error");
        if (severity == MessageLog.Severity.ERROR) {
            echo.getStyleClass().add("status-echo-error");
        } else if (severity == MessageLog.Severity.WARN) {
            echo.getStyleClass().add("status-echo-warn");
        }
        messageLog.add(message, severity, System.currentTimeMillis()); // no-ops for null/blank
        refreshUnreadErrors();
    }

    /** Shows or hides the unread-error marker beside the echo line. */
    private void refreshUnreadErrors() {
        int unread = messageLog.unreadErrors();
        unreadErrors.setText(unread == 0 ? "" : String.valueOf(unread));
        unreadErrors.setVisible(unread > 0);
        unreadErrors.setManaged(unread > 0);
    }

    /**
     * Shows the running background work: the oldest task's label, plus a count when others queue behind it.
     * Null or zero hides both the label and its bar.
     *
     * <p>The bar is indeterminate only while something runs. An indeterminate {@code ProgressBar} drives an
     * animation timeline that keeps pulsing the scene, so leaving one spinning when idle would burn repaints
     * for nothing — the same reason the LSP bar sits at a fixed value when it has nothing to say.
     */
    public void setBackgroundTasks(@Nullable String label, int count) {
        boolean busy = count > 0 && label != null && !label.isBlank();
        backgroundTasks.setText(busy ? (count > 1 ? label + "  (" + count + ")" : label) : "");
        backgroundTasks.setVisible(busy);
        backgroundTasks.setManaged(busy);
        backgroundProgress.setProgress(busy ? ProgressBar.INDETERMINATE_PROGRESS : 0);
        backgroundProgress.setVisible(busy);
        backgroundProgress.setManaged(busy);
    }

    /** Clears the unread-error marker — the user has opened the log and had a chance to see them. */
    public void markMessagesRead() {
        messageLog.markRead();
        refreshUnreadErrors();
    }

    /** Maximum characters shown in the echo line; longer messages are truncated with an ellipsis. */
    static final int MAX_ECHO_CHARS = 200;

    /** First line of {@code message}, capped at {@link #MAX_ECHO_CHARS}, with {@code …} marking anything
     *  cut (more lines or overlength). Pure — tested. */
    static String echoLine(@Nullable String message) {
        if (message == null) {
            return "";
        }
        int nl = message.indexOf('\n');
        int cr = message.indexOf('\r');
        int cut = nl < 0 ? cr : (cr < 0 ? nl : Math.min(nl, cr));
        String line = (cut < 0 ? message : message.substring(0, cut)).stripTrailing();
        boolean truncated = cut >= 0;
        if (line.length() > MAX_ECHO_CHARS) {
            line = line.substring(0, MAX_ECHO_CHARS);
            truncated = true;
        }
        return truncated ? line + " …" : line;
    }

    /** Gives the message-log popup an "Open Doctor" button running {@code action}. */
    public void setOnOpenDoctor(Runnable action) {
        onOpenDoctor = action;
        if (messageLogPopup != null) {
            messageLogPopup.setOnOpenDoctor(action);
        }
    }

    /** Injects the shared in-scene overlay host into the message-log popup. */
    public void setOverlayHost(OverlayHost overlayHost) {
        messageLogHost = overlayHost;
        if (messageLogPopup != null) {
            messageLogPopup.setOverlayHost(overlayHost);
        }
    }

    /** The message-log popup, built now if this is its first use, with what was injected before it existed. */
    private MessageLogPopup messageLogPopup() {
        MessageLogPopup popup = messageLogPopup;
        if (popup == null) {
            popup = new MessageLogPopup();
            if (onOpenDoctor != null) {
                popup.setOnOpenDoctor(onOpenDoctor);
            }
            if (messageLogHost != null) {
                popup.setOverlayHost(messageLogHost);
            }
            messageLogPopup = popup;
        }
        return popup;
    }

    /** Message Log: Clear: empties the session's message log, open or not. */
    public void clearMessageLog() {
        messageLog.clear();
        if (messageLogPopup != null) {
            messageLogPopup.clear();
        }
    }

    /** Toggles the session message-log popup (anchored just above the echo area). */
    public void showMessageLog() {
        Window owner = getScene() == null ? null : getScene().getWindow();
        if (owner != null) {
            messageLogPopup().toggle(owner, echo, messageLog);
            markMessagesRead(); // opening the log is the user having had a chance to see them
        }
    }

    /** Copies the messages selected in the open Message Log; false when it is closed or nothing is selected. */
    public boolean copySelectedMessages() {
        return messageLogPopup != null && messageLogPopup.copySelection();
    }

    /**
     * Shows the active {@code .http} file's environment ({@code text}: "Env: dev"; {@code none}: muted, as for "No
     * environment"), or hides the segment ({@code text} null).
     */
    public void setHttpEnvironment(@Nullable String text, boolean none) {
        boolean shown = text != null;
        httpEnv.setText(shown ? text : "");
        httpEnv.pseudoClassStateChanged(PseudoClass.getPseudoClass("none"), shown && none);
        httpEnv.setVisible(shown);
        httpEnv.setManaged(shown);
    }

    /** Sets what clicking the environment segment does. */
    public void setOnHttpEnvironmentClicked(Runnable action) {
        this.onHttpEnvClicked = action == null ? () -> {} : action;
    }

    /** The environment segment, so its menu can anchor to it. */
    public Node httpEnvSegmentNode() {
        return httpEnv;
    }

    /** The Git branch segment node, so the branch dropdown can anchor itself to it. */
    public Node gitSegmentNode() {
        return git;
    }

    /**
     * Enables/disables the Git VCS segment. When Git support is off the segment is shown disabled
     * ("Git off", greyed, non-clickable); when on, {@link #setGitBranch} repopulates it.
     */
    public void setGitEnabled(boolean enabled) {
        gitFeatureEnabled = enabled;
        git.setDisable(!enabled);
        if (!enabled) {
            gitInRepo = false;
            git.setText(tr("statusbar.gitOff"));
            ControlNames.tip(git, tr("statusbar.tip.gitDisabled"));
        } else if (!gitInRepo) {
            showNoVcs();
        }
        applyGitVisibility();
    }

    /**
     * "No Git": Git is on but there is no repository here. Clicking opens the dropdown's Clone / Init. A
     * folder git <em>refuses</em> to work in says so instead, with git's reason in the tooltip.
     */
    private void showNoVcs() {
        if (gitRefusal.isEmpty()) {
            git.setText(tr("statusbar.noGit"));
            ControlNames.tip(git, tr("statusbar.tip.gitNoVcs"));
        } else {
            git.setText(tr("statusbar.gitRefused"));
            ControlNames.tip(git, tr("statusbar.tip.gitRefused", gitRefusal));
        }
    }

    /** The branch part of the segment ({@code ⎇ main  ↑1}); the operation label is appended to it. */
    private String gitBranchText = "";
    /** The merge / rebase / cherry-pick / revert / bisect in progress, shown after the branch. */
    private GitOperation gitOperation = GitOperation.NONE;
    /** Git's reason for refusing to work in the folder, or {@code ""}. */
    private String gitRefusal = "";

    /**
     * Updates the Git branch segment: {@code ⎇ branch} with optional {@code ↑ahead ↓behind} inside a
     * repository, "No Git" for a {@code null}/blank {@code branch} (no version control for this file, or no
     * file). While Git is off the segment keeps saying so.
     */
    public void setGitBranch(@Nullable String branch, int ahead, int behind) {
        if (branch == null || branch.isBlank()) {
            gitInRepo = false;
            gitBranchText = "";
            if (gitFeatureEnabled) {
                showNoVcs();
            }
            applyGitVisibility();
            return;
        }
        StringBuilder sb = new StringBuilder("⎇ ").append(branch); // ⎇
        if (ahead > 0) {
            sb.append("  ↑").append(ahead); // ↑
        }
        if (behind > 0) {
            sb.append("  ↓").append(behind); // ↓
        }
        gitBranchText = sb.toString();
        gitInRepo = true;
        renderGitBranch();
        applyGitVisibility();
    }

    /**
     * Shows the operation the repository is in the middle of after the branch — {@code ⎇ main · MERGING} —
     * so a half-finished merge or rebase is visible without opening the Commit window.
     */
    public void setGitOperation(GitOperation operation) {
        gitOperation = operation == null ? GitOperation.NONE : operation;
        if (gitInRepo && gitFeatureEnabled) {
            renderGitBranch();
        }
    }

    /**
     * Git's reason for refusing to work in this folder (dubious ownership, a bare repository, …), or
     * {@code ""}: outside a repository the segment then reads "Git: refused" with the reason in its tooltip
     * rather than "No Git", which sent people looking for a repository that was there all along.
     */
    public void setGitRefusal(String reason) {
        gitRefusal = reason == null ? "" : reason.strip();
        if (!gitInRepo && gitFeatureEnabled) {
            showNoVcs();
        }
    }

    private void renderGitBranch() {
        String label = gitOperationLabel(gitOperation.kind());
        git.setText(label.isEmpty() ? gitBranchText : gitBranchText + " · " + label);
        ControlNames.tip(
                git,
                label.isEmpty()
                        ? tr("statusbar.tip.gitBranch")
                        : tr("statusbar.tip.gitOperation", GitCoordinator.operationName(gitOperation.kind())));
    }

    /** The segment's label for an operation in progress ({@code MERGING}, …); {@code ""} for none. */
    static String gitOperationLabel(GitOperation.Kind kind) {
        return switch (kind) {
            case NONE -> "";
            case MERGE -> tr("statusbar.git.merging");
            case REBASE -> tr("statusbar.git.rebasing");
            case CHERRY_PICK -> tr("statusbar.git.cherryPicking");
            case REVERT -> tr("statusbar.git.reverting");
            case BISECT -> tr("statusbar.git.bisecting");
        };
    }

    /**
     * The segment is part of the bar in every Git state — branch, "No Git" or "Git off" — so the dropdown
     * (and with it Clone and Init) is always one click away. Simple UI mode has no Git at all and hides it.
     */
    private void applyGitVisibility() {
        boolean vis = !simpleMode;
        git.setVisible(vis);
        git.setManaged(vis);
    }

    /**
     * Updates the GitHub PR CI-checks roll-up. A {@code null} summary (or one with no meaningful runs) hides
     * the segment; otherwise it shows the overall status. Hidden in Simple UI mode.
     */
    public void setGitHubChecks(ChecksParser.@Nullable ChecksSummary summary) {
        setGitHubChecks(0, summary);
    }

    /**
     * As {@link #setGitHubChecks(com.editora.github.ChecksParser.ChecksSummary)}, naming the pull request the
     * checks belong to ({@code prNumber <= 0}: unknown, not shown) — the branch name beside it does not say
     * which pull request that is. The tooltip carries the full roll-up.
     */
    public void setGitHubChecks(int prNumber, ChecksParser.@Nullable ChecksSummary summary) {
        setForgeChecks(Forge.GITHUB, prNumber, summary);
    }

    /**
     * {@link #setGitHubChecks(int, ChecksParser.ChecksSummary)} for {@code forge}'s roll-up. The segment shows the
     * forge that has one (GitHub when both do — a repository with a remote on each); the other forge clearing its own
     * leaves it alone.
     */
    public void setForgeChecks(Forge forge, int prNumber, ChecksParser.@Nullable ChecksSummary summary) {
        boolean none = summary == null || summary.overall() == ChecksParser.Overall.NONE;
        if (none && !forgeChecks.containsKey(forge) && forge != checksForge) {
            return; // a forge with nothing shown clears nothing: every tab switch tells the one that is off
        }
        if (none) {
            forgeChecks.remove(forge);
            forgeCheckPrs.remove(forge);
        } else {
            forgeChecks.put(forge, summary);
            forgeCheckPrs.put(forge, prNumber);
        }
        Forge shown = forgeChecks.containsKey(Forge.GITHUB)
                ? Forge.GITHUB
                : forgeChecks.isEmpty()
                        ? forge
                        : forgeChecks.keySet().iterator().next();
        checksForge = shown;
        showChecks(forgeCheckPrs.getOrDefault(shown, 0), forgeChecks.get(shown), shown);
    }

    private void showChecks(int prNumber, ChecksParser.@Nullable ChecksSummary summary, Forge forge) {
        githubChecksSummary = summary == null || summary.overall() == ChecksParser.Overall.NONE ? null : summary;
        if (summary != null && githubChecksSummary != null) {
            githubChecks.setText(checksText(prNumber, githubChecksSummary, tr("statusbar.checks"), forge));
            githubChecks.setAccessibleHelp(forge.tr("statusbar.tip.githubChecks")); // GitLab's words for GitLab
            ControlNames.tip(
                    githubChecks,
                    forge.tr(
                            "statusbar.tip.githubChecksRollup",
                            summary.pass(),
                            summary.fail(),
                            summary.pending(),
                            summary.skipped()));
        }
        applyChecksVisibility();
    }

    /**
     * The segment's text: {@code ✓ #12 Checks}, {@code ✗ #12 Checks 2} (how many failed) or
     * {@code ○ #12 Checks 5/9} (how many of the checks that will run have finished). Pure.
     */
    static String checksText(int prNumber, ChecksParser.ChecksSummary summary, String word) {
        return checksText(prNumber, summary, word, Forge.GITHUB);
    }

    /** {@link #checksText(int, ChecksParser.ChecksSummary, String)}, the number written as {@code forge} writes it. */
    static String checksText(int prNumber, ChecksParser.ChecksSummary summary, String word, Forge forge) {
        String glyph = switch (summary.overall()) {
            case PASS -> "✓"; // ✓
            case FAIL -> "✗"; // ✗
            case PENDING -> "○"; // ○
            case NONE -> "";
        };
        StringBuilder text = new StringBuilder(glyph);
        if (prNumber > 0) {
            text.append(' ').append(forge.numberMark()).append(prNumber);
        }
        text.append(' ').append(word);
        if (summary.fail() > 0) {
            text.append(' ').append(summary.fail());
        } else if (summary.pending() > 0) {
            int done = summary.pass();
            text.append(' ').append(done).append('/').append(done + summary.pending());
        }
        return text.toString();
    }

    private void applyChecksVisibility() {
        boolean vis = githubChecksSummary != null && !simpleMode;
        githubChecks.setVisible(vis);
        githubChecks.setManaged(vis);
    }

    /**
     * Shows the Markdown-lint issue count of the active buffer ("3 lint issues"; the tooltip splits it by
     * severity), or hides the segment when {@code errors} is negative (not a linted buffer) or nothing is wrong.
     */
    public void setMarkdownLint(int errors, int warnings, int hints) {
        int total = Math.max(0, errors) + warnings + hints;
        boolean show = errors >= 0 && total > 0 && !simpleMode;
        markdownLint.setText(show ? tr("statusbar.markdownLint", total) : "");
        ControlNames.tip(markdownLint, show ? tr("statusbar.tip.markdownLintCounts", errors, warnings, hints) : null);
        markdownLint.setVisible(show);
        markdownLint.setManaged(show);
    }

    /**
     * Shows/updates the LSP segment for the active file. {@code serverName} non-blank → "LSP: name"
     * (segment shown); null/blank → the segment is hidden (no language server for this file).
     */
    public void setLsp(@Nullable String serverName) {
        setLsp(serverName, null, false);
    }

    /**
     * As {@link #setLsp(String)}, with the server's {@code state} after its name ("starting", "not responding") and
     * whether that is a {@code problem} (the segment is marked: stopped, failed, not responding).
     */
    public void setLsp(@Nullable String serverName, @Nullable String state, boolean problem) {
        lspServerName = serverName == null ? "" : serverName;
        lspState = state == null ? "" : state;
        lspProblem = problem;
        applyLspStatusVisibility();
    }

    /**
     * The encryption item: on an encrypted file a lock and the number of people it is encrypted for (or
     * "Passphrase"), with "unsaved" while a recipient change waits for the next save. Kept in Simple mode: it
     * says something about the file that matters there too.
     */
    private void refreshEncryption(EditorBuffer buffer) {
        EncryptionState state = buffer == null ? null : buffer.encryption().state();
        boolean show = state != null;
        encryption.setVisible(show);
        encryption.setManaged(show);
        if (state == null) {
            return;
        }
        if (encryption.getGraphic() == null) {
            encryption.setGraphic(Icons.lock());
        }
        encryption.setText(EncryptionViews.chipText(state));
        ControlNames.tip(encryption, EncryptionViews.chipTooltip(state));
    }

    /** The encryption item, which the encryption details card is anchored to. */
    Node encryptionNode() {
        return encryption;
    }

    /** Shows the coverage item ({@code text}, hover {@code tooltip}); {@code null} hides it. */
    public void setCoverage(@Nullable String text, @Nullable String tooltip) {
        boolean show = text != null && !text.isBlank() && !simpleMode;
        coverage.setText(show ? text : "");
        coverage.setAccessibleHelp(show ? tooltip : null);
        ControlNames.tip(coverage, show && tooltip != null ? tooltip : null);
        coverage.setVisible(show);
        coverage.setManaged(show);
    }

    /** Shows the Python interpreter item ({@code text}, hover {@code tooltip}); {@code null} hides it. */
    public void setPythonInterpreter(@Nullable String text, @Nullable String tooltip) {
        boolean show = text != null && !text.isBlank() && !simpleMode;
        pythonInterpreter.setText(show ? text : "");
        pythonInterpreter.setAccessibleHelp(show ? tooltip : null); // what a screen reader says it does (C112)
        ControlNames.tip(pythonInterpreter, show && tooltip != null ? tooltip : null);
        pythonInterpreter.setVisible(show);
        pythonInterpreter.setManaged(show);
    }

    /** Shows/hides the indeterminate progress bar while a language server is starting/loading. */
    public void setLspLoading(boolean loading) {
        lspLoadingState = loading;
        applyLspStatusVisibility();
    }

    /** Applies the LSP segment + loading-bar visibility from the stored state — the segment is suppressed in
     *  Simple mode, the loading bar is not: it is transient, and without it nothing showed that a language server
     *  (jdtls takes over a gigabyte) was importing. The progress bar is only set indeterminate
     *  while actually shown; a fixed value otherwise stops the animation timeline (which would keep pulsing the
     *  scene and starve repaints — see field comment). */
    private void applyLspStatusVisibility() {
        boolean showLsp = !lspServerName.isBlank() && !simpleMode;
        lsp.setText(
                lspServerName.isBlank()
                        ? ""
                        : lspState.isBlank()
                                ? tr("statusbar.lsp", lspServerName)
                                : tr("statusbar.lspState", lspServerName, lspState));
        lsp.pseudoClassStateChanged(PseudoClass.getPseudoClass("warning"), lspProblem && !lspServerName.isBlank());
        lsp.setVisible(showLsp);
        lsp.setManaged(showLsp);
        boolean showProgress = lspLoadingState;
        lspProgress.setProgress(showProgress ? ProgressBar.INDETERMINATE_PROGRESS : 0);
        lspProgress.setVisible(showProgress);
        lspProgress.setManaged(showProgress);
    }

    /** Shows the "update available" indicator for {@code version} (e.g. "Update: 1.0.0"), or hides it. Shown even
     *  in Simple UI mode — an available update is worth surfacing regardless of chrome. */
    public void setUpdateAvailable(boolean available, String version) {
        if (available) {
            update.setText(tr("statusbar.update", version));
        }
        update.setVisible(available);
        update.setManaged(available);
    }

    /** Shows/hides the marker for a settings sync that is failing (shown in every UI mode, like the update one). */
    public void setSyncProblem(boolean problem) {
        syncProblem.setVisible(problem);
        syncProblem.setManaged(problem);
    }

    /**
     * Shows what the AI Agent is doing ({@code text}, null hides the segment): amber when {@code needsYou} (it waits
     * for a permission answer), accent otherwise.
     */
    public void setAgentActivity(@Nullable String text, boolean needsYou) {
        boolean show = text != null;
        if (text != null) {
            agent.setText(text);
        }
        agent.getStyleClass().remove("needs-you");
        if (needsYou) {
            agent.getStyleClass().add("needs-you");
        }
        agent.setVisible(show);
        agent.setManaged(show);
    }

    /** Shows the chat's line in the agent layout ({@code text}; null hides the segment: the layout is off). */
    public void setAgentLayoutLine(@Nullable String text) {
        boolean show = text != null;
        if (text != null) {
            agentLayoutLine.setText(text);
        }
        agentLayoutLine.setVisible(show);
        agentLayoutLine.setManaged(show);
    }

    /** The agent layout's line, "" when hidden (tests). */
    String agentLayoutLineText() {
        return agentLayoutLine.isVisible() ? agentLayoutLine.getText() : "";
    }

    /** Shows how many files have agent changes to review ({@code text}; null hides the segment). */
    public void setAgentReview(@Nullable String text) {
        boolean show = text != null;
        if (text != null) {
            agentReview.setText(text);
        }
        agentReview.setVisible(show);
        agentReview.setManaged(show);
    }

    /** The review segment's text, "" when hidden (tests). */
    String agentReviewText() {
        return agentReview.isVisible() ? agentReview.getText() : "";
    }

    /** The agent segment's text, "" when hidden (tests). */
    String agentText() {
        return agent.isVisible() ? agent.getText() : "";
    }

    /** Shows/hides the MCP-server-running indicator (suppressed in Simple UI mode). */
    public void setMcpRunning(boolean running) {
        mcpRunning = running;
        applyMcpStatusVisibility();
    }

    private void applyMcpStatusVisibility() {
        boolean show = mcpRunning && !simpleMode;
        mcp.setVisible(show);
        mcp.setManaged(show);
    }

    /** Shows Vim mode's line ({@code null} hides the segment: Vim mode is off). */
    public void setVim(@Nullable String text) {
        boolean show = text != null;
        if (text != null && !text.equals(vim.getText())) {
            vim.setText(text);
        }
        if (vim.isVisible() != show) {
            vim.setVisible(show);
            vim.setManaged(show);
        }
    }

    /** The Vim segment's text (tests). */
    String vimText() {
        return vim.isVisible() ? vim.getText() : "";
    }

    /** Shows/hides the "● REC" macro-recording indicator (shown only while a macro is being recorded). */
    public void setMacroRecording(boolean recording) {
        macroRec.setVisible(recording);
        macroRec.setManaged(recording);
    }

    /** Shows/updates the Debug segment ({@code state} non-blank → "Debug: state"; null/blank → hidden). */
    public void setDebug(@Nullable String state) {
        boolean show = state != null && !state.isBlank();
        debug.setText(show ? tr("statusbar.debug", state) : "");
        debug.setVisible(show);
        debug.setManaged(show);
    }

    /** Shows/hides the indeterminate progress bar while a debug session is starting. */
    public void setDebugLoading(boolean loading) {
        debugProgress.setProgress(loading ? ProgressBar.INDETERMINATE_PROGRESS : 0);
        debugProgress.setVisible(loading);
        debugProgress.setManaged(loading);
    }

    private void trackCaret(CodeArea view, boolean on) {
        if (view == null) {
            return;
        }
        view.caretPositionProperty().removeListener(caretListener);
        view.selectionProperty().removeListener(caretListener);
        if (on) {
            view.caretPositionProperty().addListener(caretListener);
            view.selectionProperty().addListener(caretListener);
        }
    }

    /** Refreshes the segments when the attached buffer's editability changes (View mode on or off). */
    private final ChangeListener<Boolean> editableListener = (obs, was, now) -> refresh();

    /** Re-binds live listeners to {@code buffer} (or none) and refreshes the segments. */
    public void attach(@Nullable EditorBuffer buffer) {
        if (attached != null) {
            attached.focusedAreaProperty().removeListener(viewListener);
            attached.getArea().editableProperty().removeListener(editableListener);
            trackCaret(attached.getFocusedArea(), false);
        }
        if (sizeSub != null) {
            sizeSub.unsubscribe();
            sizeSub = null;
        }
        attached = buffer;
        sizeGen++; // a count still running for the previous buffer must not land on this one
        if (buffer != null) {
            // Ln/Col + the CSV field track the caret cheaply (no full-document scan).
            trackCaret(buffer.getFocusedArea(), true);
            buffer.focusedAreaProperty().addListener(viewListener);
            // View mode set after the tab was shown (a library file Go to Definition opened) must not leave
            // "Editable" in the status bar.
            buffer.getArea().editableProperty().addListener(editableListener);
            // The file size only changes on an EDIT — and computing it materializes the whole document (an
            // O(n) String + byte[]), so it must not run per keystroke. It was previously bound to textProperty
            // (which itself re-materializes the whole document per keystroke) AND recomputed on every caret
            // move; now it's a debounced plainTextChanges pulse — once per typing burst, delta-based.
            sizeSub = buffer.getArea()
                    .plainTextChanges()
                    .successionEnds(Duration.ofMillis(200))
                    .subscribe(ignore -> {
                        EditorBuffer b = activeBuffer.get();
                        if (b != null) {
                            refreshSize(b);
                            refreshIndent(b);
                        }
                    });
        }
        refresh();
    }

    /**
     * The tab-size segment, which in a Python file also warns of tabs and spaces mixed the way Python rejects
     * ({@code TabError}): the file runs nowhere and, drawn at this tab width, may not even look wrong (review 2
     * A108). Called on attach/refresh and once per typing burst; a file without a tab costs one scan for one.
     */
    private void refreshIndent(EditorBuffer buffer) {
        long gen = ++indentGen;
        if (!buffer.isPython()) {
            showIndent(buffer, -1);
            return;
        }
        // The buffer's shared text; scanned here when small, else off the FX thread (PERF-08, Pauta 6.2.0).
        String text = buffer.text();
        if (text.length() <= INLINE_INDENT_CHARS) {
            showIndent(buffer, PythonScan.inconsistentTabLine(text));
            return;
        }
        sizeCounter.execute(() -> {
            int bad = PythonScan.inconsistentTabLine(text);
            Platform.runLater(() -> {
                if (gen == indentGen && activeBuffer.get() == buffer) {
                    showIndent(buffer, bad);
                }
            });
        });
    }

    /** A Python file up to this many chars is checked for mixed indentation inline; a larger one off the thread. */
    static final int INLINE_INDENT_CHARS = 256 * 1024;

    /** Which {@link #refreshIndent} is the latest: an older scan that lands later is dropped. */
    private long indentGen;

    private void showIndent(EditorBuffer buffer, int bad) {
        indent.setText(tr(bad < 0 ? "statusbar.tabSizeShort" : "statusbar.tabSizeMixed", buffer.getTabSize()));
        ControlNames.tip(indent, bad < 0 ? tr("statusbar.tip.setTabSize") : tr("statusbar.tip.indentMixed", bad + 1));
        if ((bad >= 0) != indent.getStyleClass().contains("status-encoding-assumed")) {
            if (bad >= 0) {
                indent.getStyleClass().add("status-encoding-assumed"); // the format group's warning colour
            } else {
                indent.getStyleClass().remove("status-encoding-assumed");
            }
        }
    }

    /** Recomputes every segment from the active buffer's current state. */
    public void refresh() {
        EditorBuffer buffer = activeBuffer.get();
        boolean hasBuffer = buffer != null;
        // Remote-file (SFTP) indicator: shown for a remote buffer, with host:/path in its tooltip.
        Path path = hasBuffer ? buffer.getPath() : null;
        boolean isRemote = Vfs.isRemote(path) && !simpleMode;
        remote.setVisible(isRemote);
        remote.setManaged(isRemote);
        ControlNames.tip(remote, isRemote && path != null ? Vfs.displayLabel(path) : null);
        positionBox.setVisible(hasBuffer);
        positionBox.setManaged(hasBuffer); // the box: the label inside stays unmanaged
        // Narrowing is a property of the buffer, not of the window: re-derive the chip on every tab switch, or
        // it stays lit on tabs that are not narrowed (and after the narrowed tab is closed).
        setNarrowed(hasBuffer && buffer.isNarrowed());
        // Ln/Col and the file size follow buffer presence even in Simple mode (kept visible there).
        size.setVisible(hasBuffer);
        size.setManaged(hasBuffer);
        // Simple UI mode hides these; otherwise they follow buffer presence. The format group goes with
        // them: indent and encoding used to show with no buffer open, where they described the global
        // default rather than any file on screen — two segments of the Welcome tab that meant nothing.
        language.setVisible(hasBuffer && !simpleMode);
        language.setManaged(hasBuffer && !simpleMode);
        formatGroup.setVisible(hasBuffer && !simpleMode);
        formatGroup.setManaged(hasBuffer && !simpleMode);
        boolean spellChecked = hasBuffer && !simpleMode && buffer.spell().isActive();
        spell.setVisible(spellChecked);
        spell.setManaged(spellChecked);
        if (spellChecked) {
            spell.setText(SpellCoordinator.languageTag(buffer.getSpellLanguage()));
        }
        refreshEncryption(buffer);
        // The git segment has its own gate (feature on + active file in a repo + not Simple mode).
        applyGitVisibility();
        // The read-only segment is a toggle: always shown (when there's a buffer), reflecting and
        // flipping the state. "Read-Only" (amber/active) ⇄ "Editable" (muted); click runs the command.
        // A locked encrypted file says "Locked" in its own item; "Read-Only" beside it would say it twice.
        boolean readOnlyShown = hasBuffer && !buffer.encryption().isLocked();
        readOnly.setVisible(readOnlyShown);
        readOnly.setManaged(readOnlyShown);
        if (hasBuffer) {
            boolean ro = !buffer.isEditable();
            // A large or long-lined file edits without undo; the status line said so once, this says it while
            // it is true.
            boolean noUndo = !ro && buffer.isLargeFile();
            readOnly.setText(
                    tr(ro ? "statusbar.readOnly" : noUndo ? "statusbar.editableNoUndo" : "statusbar.editable"));
            if (ro) {
                if (!readOnly.getStyleClass().contains("active")) {
                    readOnly.getStyleClass().add("active");
                }
            } else {
                readOnly.getStyleClass().remove("active");
            }
            ControlNames.tip(
                    readOnly,
                    tr(
                            ro
                                    ? "statusbar.tip.readOnly"
                                    : noUndo ? "statusbar.tip.editableNoUndo" : "statusbar.tip.editable"));
        }

        // Indent + encoding reflect the active buffer's effective values (an .editorconfig can override
        // the global tab size / charset per file), else the global default.
        if (hasBuffer) {
            refreshIndent(buffer);
        } else {
            indent.setText(tr("statusbar.tabSizeShort", settings.get().getTabSize()));
        }
        boolean assumed = hasBuffer && buffer.isCharsetAssumed();
        encoding.setText(hasBuffer ? EditorConfigCharset.displayName(buffer.getEffectiveCharset()) : "UTF-8");
        // An assumed encoding is a stand-in that keeps the bytes, not what the file is in: say so where it shows.
        if (assumed != encoding.getStyleClass().contains("status-encoding-assumed")) {
            if (assumed) {
                encoding.getStyleClass().add("status-encoding-assumed");
            } else {
                encoding.getStyleClass().remove("status-encoding-assumed");
            }
        }
        ControlNames.tip(
                encoding,
                assumed
                        ? tr(
                                "statusbar.tip.encodingAssumed",
                                EditorConfigCharset.displayName(buffer.getDetectedCharset()))
                        : tr("statusbar.tip.encoding"));
        // Show the EditorConfig indicator only when an .editorconfig actually applies to the active buffer
        // (the buffer's resolved properties are non-empty). Hidden in Simple UI mode.
        var ecProps = hasBuffer ? buffer.getEditorConfigProps() : null;
        boolean ecActive = ecProps != null && !ecProps.isEmpty() && !simpleMode;
        editorConfig.setVisible(ecActive);
        editorConfig.setManaged(ecActive);
        zoomPercent.setText(Math.round(settings.get().getFontZoom() * 100) + "%");
        if (!hasBuffer) {
            csvField.setVisible(false);
            csvField.setManaged(false);
            wordCount.document(null, null, simpleMode);
            return;
        }
        refreshPositionAndCsv(buffer, buffer.getFocusedArea());
        language.setText(displayLanguage(buffer.getLanguage()));
        endings.setText(MixedLineEndings.label(buffer)); // "Mixed (LF)" while the file on disk mixes them
        refreshSize(buffer);
    }

    /**
     * Coalesces the caret segments' refresh to whichever comes first: the next pulse, before its layout, or a
     * {@code runLater}. A key moves the caret between pulses; when the pulse that renders the keystroke runs before
     * the {@code runLater}, the new Ln/Col would otherwise be laid out and drawn in a pulse and a frame of its own.
     */
    private void scheduleCaretRefresh() {
        if (caretRefreshPending) {
            return;
        }
        caretRefreshPending = true;
        Scene scene = getScene();
        if (scene != null) {
            caretRefreshScene = scene;
            scene.addPreLayoutPulseListener(caretRefreshNow);
        }
        Platform.runLater(caretRefreshNow);
    }

    private final Runnable caretRefreshNow = this::flushCaretRefresh;
    /** The scene whose next pulse runs a pending caret refresh, or null. */
    private javafx.scene.@Nullable Scene caretRefreshScene;

    private void flushCaretRefresh() {
        if (caretRefreshScene != null) {
            caretRefreshScene.removePreLayoutPulseListener(caretRefreshNow);
            caretRefreshScene = null;
        }
        if (!caretRefreshPending) {
            return; // the pulse or the runLater got there first
        }
        caretRefreshPending = false;
        refreshCaretSegments();
    }

    /** Updates only the caret-dependent segments for the active buffer (the {@link #caretListener} target). */
    private void refreshCaretSegments() {
        EditorBuffer b = activeBuffer.get();
        if (b != null) {
            refreshPositionAndCsv(b, b.getFocusedArea());
        }
    }

    /** The caret-dependent segments — Ln/Col (+ selection) and the CSV "Field N of M" readout. Cheap: only
     *  single-line scans, no full-document materialization, so it's safe on the per-caret-move path (updated
     *  by {@link #caretListener} without recomputing the O(n) file size). */
    private void refreshPositionAndCsv(EditorBuffer buffer, CodeArea area) {
        caretRefreshes++;
        int line = area.getCurrentParagraph() + 1 + buffer.narrowFirstLine(); // a narrowed view keeps the file's lines
        int col = area.getCaretColumn() + 1;
        int selected = area.getSelection().getLength();
        String text = "Ln " + line + ", Col " + col;
        if (selected > 0) {
            // From the selection's two ends, not from its text: copying a select-all to count its lines
            // made every Shift+arrow O(selection).
            var sel = area.getCaretSelectionBind();
            long lines =
                    selectedLines(sel.getStartParagraphIndex(), sel.getEndParagraphIndex(), sel.getEndColumnPosition());
            text += lines > 1 ? " (" + selected + " selected, " + lines + " lines)" : " (" + selected + " selected)";
        }
        position.setText(text);
        ControlNames.tip(position, tr("statusbar.tip.offset", area.getCaretPosition()));
        wordCount.selection(area);

        // CSV/TSV column readout — "Field N of M". Two single-line scans (the header row for the column count,
        // the caret's line up to the caret for the field index). Approximation: a field whose quotes span
        // multiple physical lines is counted per line (RFC-4180 multi-line fields are rare in practice).
        boolean csv = buffer.isCsv() && !simpleMode;
        csvField.setVisible(csv);
        csvField.setManaged(csv);
        if (csv) {
            String header = area.getText(0); // always ≥ 1 paragraph, even for an empty file
            char delim = CsvParser.detectDelimiter(header);
            int total = CsvParser.fieldCount(header, delim);
            String cur = area.getText(area.getCurrentParagraph());
            int idx = CsvParser.fieldIndexAt(cur, delim, area.getCaretColumn());
            csvField.setText(tr("statusbar.csvField", idx, total));
        }
    }

    /**
     * How many lines a non-empty selection covers, as {@code selectedText.lines().count()} gave it: one per
     * line break inside it, plus the text after the last one — nothing when it ends right after a break.
     */
    static long selectedLines(int startParagraph, int endParagraph, int endColumn) {
        int breaks = endParagraph - startParagraph;
        return breaks > 0 && endColumn == 0 ? breaks : breaks + 1;
    }

    /** The UTF-8 length of {@code text} — {@code getBytes(UTF_8).length} without building the bytes. */
    static long utf8Length(CharSequence text) {
        long bytes = 0;
        int n = text.length();
        for (int i = 0; i < n; i++) {
            char c = text.charAt(i);
            if (c < 0x80) {
                bytes++;
            } else if (c < 0x800) {
                bytes += 2;
            } else if (Character.isHighSurrogate(c) && i + 1 < n && Character.isLowSurrogate(text.charAt(i + 1))) {
                bytes += 4;
                i++;
            } else {
                bytes += Character.isSurrogate(c) ? 1 : 3; // an unpaired surrogate is encoded as '?'
            }
        }
        return bytes;
    }

    /**
     * Where the document's size is counted: off the FX thread, whatever the size (PERF-01, Pauta 6.2.0: a count
     * over the whole text is a pass over the user's data). Heard by {@link com.editora.perf.BlockingSites}.
     */
    static final String SIZE_SITE = "StatusBar.size";

    /** The file-size segment: the document's UTF-8 byte count. Kept OFF the per-caret / per-keystroke path —
     *  computed only on a full {@link #refresh()} (tab switch / state change) and a debounced edit pulse,
     *  never per caret move (it doesn't change on one). The text is the buffer's shared snapshot, counted on
     *  a background thread; the count is shown only if it is still the latest ask and the document is the
     *  version it was taken from, and the last count stays on screen meanwhile. */
    private void refreshSize(EditorBuffer buffer) {
        long gen = ++sizeGen;
        String content = buffer.getContent();
        long version = buffer.docVersion();
        wordCount.document(buffer, content, simpleMode);
        if (sizedBuffer.get() != buffer) {
            size.setText(""); // until the count arrives, rather than the previous tab's size
        }
        sizeCounter.execute(() -> {
            BlockingSites.enter(SIZE_SITE);
            long bytes = utf8Length(content);
            OffFx.onFx(() -> {
                if (gen == sizeGen && buffer.docVersion() == version) {
                    showSize(buffer, bytes);
                }
            });
        });
    }

    private void showSize(EditorBuffer buffer, long bytes) {
        sizedBuffer = new WeakReference<>(buffer);
        size.setText(formatSize(bytes));
    }

    /** Where the document's size is counted (where {@code OffFx} runs work); replaceable so a test can hold it back. */
    Executor sizeCounter = task -> OffFx.start("status-size", task);

    /** Shows "Snippet position/count" while a snippet session runs in the active buffer; a count of 0 hides it. */
    public void setSnippetSession(int position, int count) {
        boolean on = count > 0;
        if (on) {
            snippet.setText(tr("statusbar.snippet", position, count));
        }
        snippet.setVisible(on);
        snippet.setManaged(on);
    }

    /** Shows the narrowing indicator. Deliberately visible in Simple mode too — it is not chrome. */
    public void setNarrowed(boolean on) {
        narrowed.setVisible(on);
        narrowed.setManaged(on);
    }

    /** Simple UI mode: hide the git / language / tab-size / line-ending / encoding segments (size is kept). */
    public void setSimpleMode(boolean simpleMode) {
        if (this.simpleMode != simpleMode) {
            this.simpleMode = simpleMode;
            refresh();
            applyLspStatusVisibility(); // the LSP segment + loading bar are event-driven, not in refresh()
            applyMcpStatusVisibility(); // the MCP segment is event-driven too
            applyChecksVisibility(); // the GitHub checks segment is event-driven too
        }
    }

    /** Human-readable byte size (e.g. {@code 512 B}, {@code 1.2 kB}, {@code 3.4 MB}). */
    static String formatSize(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        if (bytes < 1024 * 1024) {
            return String.format(Locale.ROOT, "%.1f kB", bytes / 1024.0);
        }
        return String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0));
    }

    /** A language id as it reads in the status bar ({@code "java"} → {@code "Java"}; see {@code LanguageNames}). */
    private static String displayLanguage(String name) {
        if (name == null || name.isEmpty() || LanguageRegistry.PLAINTEXT.equals(name)) {
            return tr("statusbar.plainText"); // not "Plaintext"
        }
        return LanguageNames.display(name);
    }
}
