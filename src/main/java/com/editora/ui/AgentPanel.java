package com.editora.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.DragEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

import com.editora.agent.AcpJson;
import com.editora.editor.LazyTooltip;
import com.editora.editor.PressableLabel;
import com.editora.editor.UiZoom;
import com.editora.editor.markdown.MarkdownRenderer;
import com.editora.editor.markdown.MathImages;
import com.editora.perf.BlockingSites;
import com.editora.perf.OffFx;
import com.editora.session.SubagentRun;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The "AI Agent" tool window: a chat transcript streaming the ACP agent's replies + tool activity, a
 * multi-line prompt input (Enter sends, Shift+Enter inserts a newline), and Stop / New Session actions.
 * A {@link ToolWindowContent} modeled on {@link RunPanel}; {@link AgentCoordinator} drives it via
 * {@code appendChunk/appendLine/setBusy} on the FX thread.
 *
 * <p>The transcript is a {@link VBox} of entries, not a single control: a user prompt / tool-activity /
 * status line ({@link #appendLine}) is a plain {@link Label}, but the agent's own reply
 * ({@link #appendChunk}) is rendered as <b>Markdown</b> via {@link MarkdownRenderer} (the same renderer
 * the Markdown preview uses) — so code blocks, lists, bold, tables, and even Mermaid/math in a reply
 * render properly instead of showing raw markup. A reply streams in one chunk at a time; each chunk
 * accumulates into that message's own raw-text buffer and the message is re-rendered at a fixed pace
 * ({@link #RENDER_INTERVAL_MILLIS}): at once for the first chunk, then at most that often while chunks keep
 * arriving — so text appears as it streams rather than when the stream pauses. A streaming render parses
 * only the blocks that can still change ({@link AgentStreamSplit}); finished blocks keep their nodes.
 * {@link #appendLine} (a new prompt, a tool-call line, an error) finalizes — renders once more, as a
 * whole — whatever agent message was streaming, so the next chunk starts a fresh message
 * rather than continuing the previous one. Capped at {@link #MAX_ENTRIES} transcript nodes and
 * {@link #MAX_TRANSCRIPT_CHARS} characters (oldest dropped first), and each entry at {@link #MAX_ENTRY_CHARS}, so a
 * long session — or one tool result of megabytes — can't grow memory without bound.
 *
 * <p>Every rendered reply is also walked ({@link #wireInlineCodePaths}) to make an inline-code span that
 * looks like a file path ({@link #looksLikePath}) clickable — opens it via the injected {@code onOpenPath}
 * callback, so a path the agent mentions (e.g. "The script is at `/home/me/script.py`") is one click away
 * instead of copy-pasted into a file-open dialog.
 */
public final class AgentPanel extends VBox implements ToolWindowContent {

    /** Trim the transcript once it exceeds this many entries (keeps the most recent messages/lines). */
    private static final int MAX_ENTRIES = 2000;

    /**
     * Most characters one entry holds — a console's worth. A tool result can be megabytes; the entry keeps its
     * head and says how much was cut. A streaming reply stops taking chunks at this size.
     */
    static final int MAX_ENTRY_CHARS = 200_000;

    /**
     * Most characters the whole transcript holds; the oldest entries go first, as with the entry count. The
     * panel outlives its tool window being closed, so this is what bounds a long session's memory.
     */
    static final int MAX_TRANSCRIPT_CHARS = 1_000_000;

    /** Node property holding the characters an entry was accounted at (see {@link #account}). */
    private static final Object ENTRY_CHARS = new Object();

    /** Characters accounted across the transcript's entries. */
    private long transcriptChars;

    /** Characters of the streaming reply refused past {@link #MAX_ENTRY_CHARS}; noted when it is finalized. */
    private long currentAgentCut;

    /**
     * The longest a streamed chunk waits to be shown. This used to be a 150 ms debounce restarted by every
     * chunk — and an agent sends chunks faster than that, so a reply showed nothing until it paused.
     */
    static final int RENDER_INTERVAL_MILLIS = 120;

    private final Label status = new Label();
    /** What the session has used and cost, when the agent reports it (the Editora Agent does). */
    private final Label usageLabel = new Label();
    // The client, the model and the mode each open their picker: buttons to the keyboard and a screen reader.
    private final PressableLabel agentLabel = new PressableLabel(() -> {});
    private final PressableLabel modelLabel = new PressableLabel(() -> {});
    private final PressableLabel modeLabel = new PressableLabel(() -> {});
    private final VBox planBox = UiZoom.spacing(new VBox(), 2);
    private final VBox transcriptBox = UiZoom.spacing(new VBox(), 4);
    private final ScrollPane transcriptScroll = new ScrollPane(transcriptBox);
    private final TextArea input = new TextArea();
    private final Button sendButton = new Button();
    private final Button stopButton = new Button();
    private final Button newSessionButton = new Button();
    private final Button historyButton = new Button();
    /** In the agent layout with something open beside the chat: brings the chat back alone. */
    private final Button backToChatButton = new Button();

    private Runnable onBackToChat = () -> {};

    /**
     * The reading column's width at 100% zoom: the transcript, the header and the composer share it, centred in a
     * wider panel (docs/harness-view-review-2026-12-06.md, item 1).
     */
    static final double COLUMN_WIDTH = 880;

    /** The composer card while its prompt has the keyboard (the prompt's own border is gone inside the card). */
    private static final javafx.css.PseudoClass FOCUSED_CARD = javafx.css.PseudoClass.getPseudoClass("focused-card");

    /** The prompt's height in lines: one line, growing with what is typed up to this many. */
    static final int MAX_PROMPT_ROWS = 8;

    /** Whether the window holds this panel in the agent layout. */
    private boolean layoutOn;

    /** Hears the line the status bar shows for the chat in the agent layout (null: none). */
    private Consumer<@Nullable String> onLayoutSummary = text -> {};

    /** A Workspace link of the Chats column: a tool window beside the chat, and what it holds now ("2", "6 ✓"). */
    record WorkspaceLink(String id, String label, String count, Runnable open) {}

    /** The Chats column at the panel's left: this project's chats. */
    private final AgentSessionsSidebar chats = new AgentSessionsSidebar();

    /** The panel width from which the Chats column shows by itself (the agent layout, a wide dock). */
    static final double CHATS_AUTO_WIDTH = 760;

    /** Whether the user showed or hid the Chats column; null while it follows the panel's width. */
    private @Nullable Boolean chatsChosen;

    private final Button detachButton = new Button();
    /** Pops the panel out into (or back from) a separate window. Set by the coordinator; no-op until then. */
    private Runnable onDetach = () -> {};

    private boolean detached;
    /** Receives the prompt text when the user sends (coordinator → agent). */
    private @Nullable Consumer<String> onSend;

    private @Nullable Consumer<String> onOpenLink;
    /** Cancels the in-flight turn (the header ■ + the Send→Stop toggle + Esc all run this). */
    private final Runnable onStop;
    /** True while a prompt turn is in flight (drives the Send↔Stop toggle + the Esc-stops shortcut). */
    private boolean busy;
    /** Receives a clicked inline-code span's raw text that looks like a file path (coordinator resolves +
     *  opens it, or reports it doesn't exist). */
    private final Consumer<String> onOpenPath;
    /** The plain-text line font, applied to each new {@code agent-line} Label ({@link #setPanelFont}). */
    private @Nullable String lineFontFamily;

    private double lineFontSize = -1;
    /** The currently-streaming agent message's single-child wrapper, or null between messages. */
    private @Nullable VBox currentAgentWrapper;
    /** The transcript entry holding {@link #currentAgentWrapper} (it and the message's Copy button). */
    private @Nullable Node currentAgentEntry;
    /** The tool calls the transcript shows, by id: an update finds its card here. */
    private final Map<String, AgentToolCard> toolCards = new HashMap<>();
    /** The subagents' folded cards, by run id (docs/ade-side-sessions.md, A2: their steps are the ADE's). */
    private final Map<String, AgentSubagentCard> subagentCards = new HashMap<>();
    /** The same cards, by the id of the call that started each run: that call's updates are the card's report. */
    private final Map<String, AgentSubagentCard> subagentByCall = new HashMap<>();
    /** Show steps in the ADE on a subagent's card; null: not offered. */
    private @Nullable Runnable onShowInAde;
    /** Stop on a running subagent's card, given its run's id; null: no Stop. */
    private java.util.function.@Nullable Predicate<String> onStopSubagent;
    /** What the agent is thinking now, or null when it is not. */
    private @Nullable AgentThoughtBlock currentThought;
    /** The clock cards and thoughts time themselves with (a test sets its own). */
    private LongSupplier nanoClock = System::nanoTime;
    /** Opens a tool call's file at its line (the coordinator resolves and opens it). */
    private Consumer<AcpJson.Location> onOpenLocation = l -> {};
    /** Whether the transcript keeps showing its end as it grows: false once the user scrolls up to read. */
    private boolean followTail = true;
    /** Permission requests not answered yet, oldest first. */
    private final List<AgentPermissionCard> pendingPermissions = new ArrayList<>();
    /** The clock a permission card's grace period is measured on (the coordinator's, a test seam). */
    private LongSupplier permissionClock = System::nanoTime;
    /** Shown while the user has scrolled up: brings the end back into view and follows it again. */
    private final Button jumpButton = new Button();
    /** Raw Markdown accumulated so far for {@link #currentAgentWrapper}. */
    private final StringBuilder currentAgentMarkdown = new StringBuilder();

    /** Paces the streaming message's renders: the first chunk at once, then one per interval. */
    private final FxThrottle renderThrottle =
            new FxThrottle(RENDER_INTERVAL_MILLIS, false, () -> renderCurrentMarkdown(false));

    /** The block container of the streaming message's render, or null when it must be rendered whole. */
    private javafx.scene.layout.@Nullable Pane streamBlocks;
    /** How much of {@link #currentAgentMarkdown} is rendered into blocks that are final. */
    private int settledLength;
    /** How many of {@link #streamBlocks}' children those final blocks are. */
    private int settledBlocks;
    /** How many lines of {@link #currentAgentMarkdown} those final blocks hold: where the tail's lines start. */
    private int settledLines;

    private static final AtomicLong MESSAGES = new AtomicLong();

    /**
     * The Mermaid surface of the message streaming now: a fence's key is this plus its line in
     * the message, so each render of it — the tail at every tick, the settled block, the finished reply — drops
     * the one still queued for it instead of each running {@code mmdc}.
     */
    private String diagramSurface = "";

    private int wholeRenders;
    private int tailRenders;
    private int tailChars;

    /** Renders of a whole message — lets a test show a stream is not re-parsed from its start each time. */
    int wholeRenderCount() {
        return wholeRenders;
    }

    /** Streaming renders that parsed only the unsettled tail. */
    int tailRenderCount() {
        return tailRenders;
    }

    /** The Chats column. */
    AgentSessionsSidebar chats() {
        return chats;
    }

    /** Agent: Show Every Step: every step group, tool call and thought of the transcript open, now and to come. */
    private boolean stepDetail;

    boolean stepDetail() {
        return stepDetail;
    }

    /** Shows every step of the transcript open (on), or each as it was (off). */
    void setStepDetail(boolean on) {
        stepDetail = on;
        for (Node n : transcriptBox.getChildren()) {
            if (n instanceof AgentStepGroup g) {
                g.setDetail(on);
            } else if (n instanceof AgentToolCard c) {
                c.setDetail(on);
            } else if (n instanceof AgentThoughtBlock t) {
                t.setDetail(on);
            }
        }
    }

    /** Whether the Chats column shows. */
    boolean chatsShown() {
        return chats.isVisible();
    }

    /** Shows or hides the Chats column (the header's clock, {@code agent.toggleChats}); the choice then sticks. */
    void toggleChats() {
        chatsChosen = !chats.isVisible();
        setChatsShown(chatsChosen);
        if (chatsChosen) {
            chats.search().requestFocus();
        }
    }

    private void setChatsShown(boolean shown) {
        chats.setVisible(shown);
        historyButton.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("selected"), shown);
    }

    /** Characters parsed by those tail renders, in all. */
    int tailCharsRendered() {
        return tailChars;
    }

    public AgentPanel(
            Runnable onStop,
            Runnable onNewSession,
            Runnable onPickModel,
            Runnable onPickMode,
            Runnable onPickAgentClient,
            Runnable onResumeSession,
            Consumer<String> onOpenPath) {
        this.onOpenPath = onOpenPath;
        this.onStop = onStop;
        getStyleClass().add("agent-panel");
        getProperties().put("editora.ownsKeys", Boolean.TRUE);
        // A press anywhere in the panel (the prompt, most of all) closes a Copy menu left up, which would keep the
        // keys.
        addEventFilter(javafx.scene.input.MouseEvent.MOUSE_PRESSED, e -> {
            if (!e.isSecondaryButtonDown()) {
                hideCopyMenu();
            }
        });
        // Popped out, docked or floated: the menu belongs to the window the panel left.
        sceneProperty().addListener((obs, was, now) -> hideCopyMenu());
        UiZoom.spacing(this, 6);
        UiZoom.padding(this, 6);

        status.getStyleClass().add("agent-status");
        // The state is a dot (accent while a turn runs); its word is the dot's tooltip and what a screen reader says.
        javafx.scene.shape.Circle dot = new javafx.scene.shape.Circle(4);
        dot.getStyleClass().add("agent-status-dot");
        status.setGraphic(dot);
        status.setContentDisplay(javafx.scene.control.ContentDisplay.GRAPHIC_ONLY);
        LazyTooltip.install(status, status::getText);
        status.accessibleTextProperty().bind(status.textProperty());
        usageLabel.getStyleClass().add("agent-usage");
        usageLabel.setVisible(false);
        usageLabel.managedProperty().bind(usageLabel.visibleProperty());
        agentLabel.getStyleClass().add("agent-header-label");
        agentLabel.setAction(onPickAgentClient);
        modelLabel.getStyleClass().add("agent-header-label");
        modelLabel.setAction(onPickModel);
        modeLabel.getStyleClass().add("agent-header-label");
        modeLabel.setAction(onPickMode);
        // Each is named after its command, with the chord the keymap binds to it; this one in its own words.
        iconButton(backToChatButton, Icons.maximize(), () -> onBackToChat.run());
        CommandTips.name(backToChatButton, "agent.focusChat", () -> tr("agent.backToChat"));
        backToChatButton.setVisible(false);
        backToChatButton.managedProperty().bind(backToChatButton.visibleProperty());
        iconButton(detachButton, Icons.detach(), this::toggleDetached);
        CommandTips.name(detachButton, "agent.toggleDetached", () -> tr(detached ? "agent.redock" : "agent.detach"));
        iconButton(historyButton, Icons.history(), this::toggleChats);
        // Until the coordinator gives the Chats column its actions, "All chats…" is the history picker.
        chats.setActions(new AgentSessionsSidebar.Actions() {
            @Override
            public void open(com.editora.config.AgentSessionHistory.Entry entry) {}

            @Override
            public void rename(com.editora.config.AgentSessionHistory.Entry entry) {}

            @Override
            public void delete(com.editora.config.AgentSessionHistory.Entry entry) {}

            @Override
            public void allChats() {
                onResumeSession.run();
            }
        });
        CommandTips.name(historyButton, "agent.toggleChats");
        iconButton(newSessionButton, Icons.newFile(), onNewSession);
        CommandTips.name(newSessionButton, "agent.newSession");
        iconButton(stopButton, Icons.debugStop(), onStop);
        CommandTips.name(stopButton, "agent.stop");
        stopButton.setDisable(true);
        status.setMinWidth(Region.USE_PREF_SIZE);
        agentLabel.setMinWidth(Region.USE_PREF_SIZE);
        sessionTitle.getStyleClass().add("agent-session-title");
        sessionTitle.setMinWidth(0);
        sessionTitle.setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);
        HBox.setHgrow(sessionTitle, Priority.SOMETIMES);
        LazyTooltip.install(sessionTitle, sessionTitle::getText);
        HBox header = UiZoom.spacing(
                new HBox(
                        status,
                        agentLabel,
                        sessionTitle,
                        spacer(),
                        backToChatButton,
                        detachButton,
                        historyButton,
                        newSessionButton,
                        stopButton),
                8);
        header.setAlignment(Pos.CENTER_LEFT);
        header.getStyleClass().add("agent-header");

        planBox.setManaged(false);
        planBox.setVisible(false);

        transcriptBox.getStyleClass().add("agent-transcript");
        // One reading column: the transcript, the header over it and the composer under it share one width, centred
        // in a wide panel (the agent layout), the whole width in a narrow dock. The scroll bar stays at the edge.
        StackPane transcriptColumn = new StackPane(transcriptBox);
        transcriptColumn.setAlignment(Pos.TOP_CENTER);
        transcriptColumn.getStyleClass().add("agent-transcript-column");
        UiZoom.maxWidth(transcriptBox, COLUMN_WIDTH);
        transcriptScroll.setContent(transcriptColumn);
        transcriptScroll.setFitToWidth(true);
        transcriptScroll.getStyleClass().add("agent-transcript-scroll");
        // The end stays in view as the transcript grows, until the user scrolls up to read: then what they read
        // stays where it is, and "Jump to latest" brings the end back.
        transcriptBox.heightProperty().addListener((obs, oldV, newV) -> keepScrollPosition(oldV.doubleValue()));
        // Only the user's own scrolling stops following the end: the wheel or a trackpad, the scroll bar, or the
        // paging keys. A position the layout moves by itself (a reply re-rendered, old entries trimmed) is not the
        // user reading back, and used to stop the transcript following its end in the middle of a reply.
        transcriptScroll.addEventFilter(javafx.scene.input.ScrollEvent.SCROLL, e -> afterUserScroll());
        transcriptScroll.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_RELEASED, e -> afterUserScroll());
        transcriptScroll.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            switch (e.getCode()) {
                case PAGE_UP, PAGE_DOWN, HOME, END, UP, DOWN -> afterUserScroll();
                default -> {}
            }
        });
        jumpButton.setText(tr("agent.jumpToLatest"));
        jumpButton.getStyleClass().addAll("agent-jump-button", "small");
        jumpButton.setFocusTraversable(false);
        jumpButton.setOnAction(e -> scrollToEnd());
        jumpButton.setVisible(false);
        StackPane.setAlignment(jumpButton, Pos.BOTTOM_CENTER);
        emptyState.getStyleClass().add("agent-empty");
        emptyState.setAlignment(Pos.CENTER);
        emptyState.setFillWidth(false);
        emptyState.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        // Shown while the transcript has nothing: what the agent can do, and ways to start.
        emptyState.visibleProperty().bind(javafx.beans.binding.Bindings.isEmpty(transcriptBox.getChildren()));
        emptyState.managedProperty().bind(emptyState.visibleProperty());
        refreshEmptyState();
        StackPane transcriptStack = new StackPane(transcriptScroll, emptyState, jumpButton);

        input.setPromptText(tr("agent.inputPrompt"));
        input.setAccessibleText(tr("agent.inputPrompt"));
        input.setWrapText(true);
        input.setPrefRowCount(3);
        input.getStyleClass().add("agent-input");
        // Chat convention: Enter sends, Shift+Enter inserts a newline; Esc stops an in-flight turn. While the @ or /
        // list shows, its keys go to it. Up at the start of the prompt (Down at its end) walks the prompts sent.
        input.addEventFilter(KeyEvent.KEY_PRESSED, this::onInputKey);
        // The keymap's own editing keys (Emacs: C-a, C-e, C-f, C-b, M-f, C-k, C-y, …), as in every other prompt: the
        // panel claims its keys, so the window's dispatcher does not run them here. Added after the prompt's filter,
        // which claims what means something here first (Enter, the @ and / list, history).
        com.editora.command.TextInputKeymap.installShared(input);
        input.focusedProperty().addListener((obs, was, now) -> {
            if (now) {
                onComposerFocus.run(); // what the context chip names may have changed since
            } else {
                assist.suggestions().hide();
            }
        });
        chips.getStyleClass().add("agent-chips");
        chips.setHgap(4);
        chips.setVgap(4);
        attachButton.setText(tr("agent.attachFiles"));
        attachButton.getStyleClass().addAll("flat", "small", "agent-add-context");
        // In the Tab order, as everything in the composer: the keyboard reaches each action (AGENTUI-7).
        Icons.name(attachButton, tr("agent.attachFilesTip"));
        attachButton.setOnAction(
                e -> assist.chooseFiles(getScene() == null ? null : getScene().getWindow()));
        // Files dropped anywhere on the panel are attached; a file or a picture pasted into the prompt too.
        addEventHandler(DragEvent.DRAG_OVER, e -> {
            if (AgentPromptAssist.dropsAttachments(e.getDragboard())) {
                e.acceptTransferModes(TransferMode.COPY);
                e.consume();
            }
        });
        addEventHandler(DragEvent.DRAG_DROPPED, e -> {
            e.setDropCompleted(assist.dropAttachments(e.getDragboard()));
            e.consume();
        });
        addContextButton.setText(tr("agent.addContext"));
        addContextButton.getStyleClass().addAll("flat", "small", "agent-add-context");
        addContextButton.setOnAction(e -> {
            int at = input.getCaretPosition();
            String text = input.getText() == null ? "" : input.getText();
            boolean space = at > 0 && !Character.isWhitespace(text.charAt(at - 1));
            input.insertText(at, space ? " @" : "@");
            input.requestFocus();
        });
        meter.getStyleClass().add("agent-context-meter");
        meter.setVisible(false);
        meter.managedProperty().bind(meter.visibleProperty());
        meter.setPrefWidth(60);
        LazyTooltip.install(meter, () -> meterText);
        sendButton.setText(tr("agent.send"));
        sendButton.setDefaultButton(false);
        // The Send button doubles as Stop while a turn runs (ChatGPT/Claude convention — far more visible
        // than the header ■), so it's never disabled; it just switches action + label + danger styling.
        sendButton.getStyleClass().add("agent-send-button");
        sendButton.setMinWidth(Region.USE_PREF_SIZE); // "Send"/"Stop" whole, never "…", in a narrow dock
        FocusCommands.bindIf(
                this,
                "agent.send",
                () -> { // Send; while a turn runs the button is Stop (agent.stop)
                    if (busy) {
                        return false;
                    }
                    sendButton.fire();
                    return true;
                });
        sendButton.setOnAction(e -> {
            if (busy) {
                onStop.run();
            } else {
                send();
            }
        });
        // The composer is one card: the chips, the prompt, and under it the mode and the model (what the next message
        // goes with), the ways to add context, what the chat used, and Send. The prompt is one line that grows.
        input.getStyleClass().add("agent-input-bare");
        input.textProperty().addListener((obs, was, now) -> fitPromptRows());
        input.widthProperty().addListener((obs, was, now) -> fitPromptRows());
        // The content's width is known only after the text area lays it out, after its own width changed.
        input.skinProperty().addListener((obs, was, now) -> {
            if (input.lookup(".content") instanceof Region content) {
                content.widthProperty().addListener((o, w, n) -> fitPromptRows());
            }
        });
        fitPromptRows();
        chips.managedProperty().bind(chips.visibleProperty());
        tiles.getStyleClass().add("agent-image-tiles");
        tiles.setHgap(UiZoom.px(6));
        tiles.setVgap(UiZoom.px(6));
        tiles.managedProperty().bind(tiles.visibleProperty());
        tiles.setVisible(false);
        // The mode keeps its width; the model and the usage give way, ending in "…", only once they have a row of
        // their own: in a narrow dock they move under the buttons rather than shrink to nothing (AGENTUI-8).
        modeLabel.setMinWidth(Region.USE_PREF_SIZE);
        modelLabel.setMinWidth(0);
        usageLabel.setMinWidth(0);
        addContextButton.setMinWidth(Region.USE_PREF_SIZE);
        attachButton.setMinWidth(Region.USE_PREF_SIZE);
        meter.setMinWidth(Region.USE_PREF_SIZE);
        footer.getChildren()
                .setAll(
                        modeLabel,
                        modelLabel,
                        addContextButton,
                        attachButton,
                        footerSpacer,
                        usageLabel,
                        meter,
                        sendButton);
        UiZoom.spacing(footer, 4);
        footer.setAlignment(Pos.CENTER_LEFT);
        footer.getStyleClass().add("agent-composer-footer");
        footerMore.setHgap(4);
        footerMore.setVgap(2);
        footerMore.setAlignment(Pos.CENTER_LEFT);
        footerMore.getStyleClass().add("agent-composer-footer");
        footerMore.setVisible(false);
        footerMore.managedProperty().bind(footerMore.visibleProperty());
        VBox footerRows = UiZoom.spacing(new VBox(footer, footerMore), 2);
        footerRows.widthProperty().addListener((obs, was, now) -> fitFooter(now.doubleValue()));
        for (javafx.beans.Observable o : List.of(
                modeLabel.textProperty(),
                modelLabel.textProperty(),
                usageLabel.textProperty(),
                usageLabel.visibleProperty(),
                meter.visibleProperty())) {
            o.addListener(x -> fitFooter(footerRows.getWidth()));
        }
        VBox composer = UiZoom.spacing(new VBox(assist.suggestions().view(), tiles, chips, input, footerRows), 4);
        composer.getStyleClass().add("agent-composer");
        // The prompt's own border is gone inside the card; the card shows where the keyboard is.
        input.focusedProperty().addListener((obs, was, now) -> composer.pseudoClassStateChanged(FOCUSED_CARD, now));
        refreshChips();

        VBox.setVgrow(transcriptStack, Priority.ALWAYS);
        UiZoom.maxWidth(header, COLUMN_WIDTH);
        UiZoom.maxWidth(planBox, COLUMN_WIDTH);
        UiZoom.maxWidth(composer, COLUMN_WIDTH);
        VBox chat = UiZoom.spacing(new VBox(header, planBox, transcriptStack, composer), 6);
        chat.setAlignment(Pos.TOP_CENTER);
        chat.getStyleClass().add("agent-chat-column");
        HBox.setHgrow(chat, Priority.ALWAYS);
        chats.setVisible(false);
        chats.managedProperty().bind(chats.visibleProperty());
        HBox body = UiZoom.spacing(new HBox(chats, chat), 8);
        VBox.setVgrow(body, Priority.ALWAYS);
        // The Chats column follows the panel's width (shown when it is wide, as in the agent layout) until the user
        // shows or hides it.
        widthProperty().addListener((obs, was, now) -> {
            if (chatsChosen == null) {
                setChatsShown(now.doubleValue() >= CHATS_AUTO_WIDTH);
            }
        });
        getChildren().add(body);
        setBusy(false);
        status.setText(tr("agent.idle"));
    }

    /** Opens a changed file's change in the diff viewer, from an edit card (null: no link). */
    private @Nullable Consumer<String> onReviewDiff;

    /** Sets what an edit card's "Open diff beside the chat" does. */
    void setOnReviewDiff(@Nullable Consumer<String> onReviewDiff) {
        this.onReviewDiff = onReviewDiff;
    }

    private Runnable onTurnEnded = () -> {};

    /** Sets what runs when a turn ends (the agent layout counts its Workspace links again). */
    void setOnTurnEnded(Runnable onTurnEnded) {
        this.onTurnEnded = onTurnEnded;
    }

    /** Sets what the header's "Back to the chat" does (the window's agent layout). */
    void setOnBackToChat(Runnable onBackToChat) {
        this.onBackToChat = onBackToChat;
    }

    /** Sets who hears the status bar's line for the chat while the agent layout is on. */
    void setOnLayoutSummary(Consumer<@Nullable String> onLayoutSummary) {
        this.onLayoutSummary = onLayoutSummary;
        onLayoutSummary.accept(layoutSummary());
    }

    /**
     * How the window holds the panel: in the agent layout ({@code on}) the chat's title is the column's heading, what
     * the chat used moves to the status bar, and while something is open beside the chat ({@code !chatOnly}) the
     * header offers the way back to the chat alone.
     */
    void setLayoutState(boolean on, boolean chatOnly) {
        layoutOn = on;
        pseudoClassStateChanged(AGENT_LAYOUT, on);
        backToChatButton.setVisible(on && !chatOnly);
        refreshUsageShown();
        onLayoutSummary.accept(layoutSummary());
    }

    boolean layoutOn() {
        return layoutOn;
    }

    boolean backToChatShown() {
        return backToChatButton.isVisible();
    }

    private static final javafx.css.PseudoClass RUNNING = javafx.css.PseudoClass.getPseudoClass("running");

    private static final javafx.css.PseudoClass AGENT_LAYOUT = javafx.css.PseudoClass.getPseudoClass("agent-layout");

    /** Sets the Chats column's Workspace links. */
    void setWorkspaceLinks(List<WorkspaceLink> links) {
        chats.setWorkspaceLinks(links);
    }

    /** What the chat used shows in the composer, unless the agent layout's status bar has it. */
    private void refreshUsageShown() {
        boolean here = !layoutOn;
        usageLabel.setVisible(here && !usageLabel.getText().isEmpty());
        meter.setVisible(here && meterShown);
    }

    /**
     * The status bar's line for the chat in the agent layout: "Edit · 41.2k / 128k (32%) · 41.2k tokens · $0.03", what
     * is known of it; null when the layout is off.
     */
    @Nullable
    String layoutSummary() {
        if (!layoutOn) {
            return null;
        }
        List<String> parts = new ArrayList<>();
        if (modeName != null && !modeName.isBlank()) {
            parts.add(modeName);
        }
        // The usage says the context too when the agent reports both ("$0.03 · 32k / 128k tokens"): once is enough.
        if (meterShown && contextSize > 0 && usageLabel.getText().isEmpty()) {
            parts.add(AgentCoordinator.compactCount(contextUsed) + " / " + AgentCoordinator.compactCount(contextSize));
        }
        if (!usageLabel.getText().isEmpty()) {
            parts.add(usageLabel.getText());
        }
        return parts.isEmpty()
                ? tr("agent.layout.status")
                : tr("agent.layout.status") + " · " + String.join(" · ", parts);
    }

    /** Fits the prompt's height to its lines: one, up to {@link #MAX_PROMPT_ROWS}. */
    private void fitPromptRows() {
        int rows = promptRows(input.getText());
        String text = input.getText();
        if ((text == null || text.isEmpty()) && placeholderWraps()) {
            rows = 2; // the placeholder takes two lines in a narrow dock: show both, not half of the second
        }
        input.setPrefRowCount(rows);
    }

    /** Whether the prompt's placeholder is wider than the prompt (so it wraps). */
    private boolean placeholderWraps() {
        double width = promptTextWidth();
        if (width <= 0 || input.getPromptText() == null) {
            return false;
        }
        Text measure = new Text(input.getPromptText());
        measure.setFont(input.getFont());
        return measure.getLayoutBounds().getWidth() > width;
    }

    /**
     * The width the prompt's text wraps at: its content's, inside the text area's own insets and padding, once the
     * skin has laid it out. A fixed allowance guessed short of it, so a placeholder taking two lines was given one and
     * a half (AGENTUI-8).
     */
    private double promptTextWidth() {
        if (input.lookup(".content") instanceof Region content && content.getWidth() > 0) {
            return content.getWidth() - content.snappedLeftInset() - content.snappedRightInset();
        }
        return input.getWidth() - 24;
    }

    /** The composer's buttons row, and under it, in a narrow dock, the model and what the chat used. */
    private final HBox footer = new HBox();

    /** The model, the usage and the meter, each whole, wrapping to a line of their own when they must. */
    private final FlowPane footerMore = new FlowPane();

    private final Region footerSpacer = spacer();
    private boolean footerNarrow;

    /** Puts the model and the usage on a row of their own when the one row is narrower than all of it wants. */
    private void fitFooter(double width) {
        if (width <= 0) {
            return;
        }
        double gap = footer.getSpacing();
        double need = 0;
        int shown = 0;
        for (Region r : List.of(modeLabel, modelLabel, addContextButton, attachButton, usageLabel, meter, sendButton)) {
            if (r.isVisible()) {
                need += r.prefWidth(-1);
                shown++;
            }
        }
        need += gap * shown + footer.snappedLeftInset() + footer.snappedRightInset();
        boolean narrow = need > width;
        // On their own row a label is cut with "…" only when it is wider than the whole row.
        double room =
                narrow ? Math.max(40, width - footerMore.snappedLeftInset() - footerMore.snappedRightInset()) : -1;
        modelLabel.setMaxWidth(narrow ? room : Region.USE_COMPUTED_SIZE);
        usageLabel.setMaxWidth(narrow ? room : Region.USE_COMPUTED_SIZE);
        if (narrow == footerNarrow) {
            return;
        }
        footerNarrow = narrow;
        if (narrow) {
            footer.getChildren().setAll(modeLabel, addContextButton, attachButton, footerSpacer, sendButton);
            footerMore.getChildren().setAll(modelLabel, usageLabel, meter);
        } else {
            footerMore.getChildren().clear();
            footer.getChildren()
                    .setAll(
                            modeLabel,
                            modelLabel,
                            addContextButton,
                            attachButton,
                            footerSpacer,
                            usageLabel,
                            meter,
                            sendButton);
        }
        footerMore.setVisible(narrow);
    }

    /** Whether the model and the usage have a row of their own (tests). */
    boolean footerNarrow() {
        return footerNarrow;
    }

    /** Pure: the rows a prompt of {@code text} takes, one per line, from one to {@link #MAX_PROMPT_ROWS}. */
    static int promptRows(@Nullable String text) {
        int lines = 1;
        if (text != null) {
            for (int i = 0; i < text.length(); i++) {
                if (text.charAt(i) == '\n') {
                    lines++;
                }
            }
        }
        return Math.max(1, Math.min(MAX_PROMPT_ROWS, lines));
    }

    public void setOnSend(Consumer<String> onSend) {
        this.onSend = onSend;
    }

    /**
     * Sets what a click on a link in an answer does (the window's link choke point). Null leaves links
     * inert, which is how they were before: shown as links, doing nothing.
     */
    public void setOnOpenLink(Consumer<String> onOpenLink) {
        this.onOpenLink = onOpenLink;
    }

    /** Sets the detach/pop-out handler (coordinator moves this panel between the dock and a floating window). */
    public void setOnDetach(Runnable onDetach) {
        this.onDetach = onDetach == null ? () -> {} : onDetach;
    }

    /** Updates the detach button's name to reflect the current state (docked ⇢ pop out, floating ⇢ dock). */
    public void setDetached(boolean detached) {
        this.detached = detached;
        CommandTips.refresh(detachButton);
    }

    /** Agent: Open in Separate Window or Dock Back — as the detach button. */
    void toggleDetached() {
        onDetach.run();
    }

    private void send() {
        String text = input.getText() == null ? "" : input.getText().strip();
        if ((text.isEmpty() && assist.mentions().isEmpty()) || onSend == null) {
            return; // empty or unwired
        }
        Outgoing out = new Outgoing(text, assist.mentions(), contextIncluded);
        input.clear();
        assist.clearMentions();
        contextIncluded = true;
        remember(text);
        if (busy) {
            queued.add(out); // sent when the turn ends, each in its own turn, in the order sent (AGENTUI-3)
            refreshChips();
            return;
        }
        refreshChips();
        dispatch(out);
    }

    /** Sends the prompt that waited for a turn to end, unless another turn started first: then it waits again. */
    private void sendQueued(Outgoing next) {
        if (busy) {
            queued.addFirst(next); // still the next one
            refreshChips();
        } else {
            dispatch(next);
        }
    }

    /**
     * Sends {@code text} with {@code attached} as if typed and sent here (context included); while a turn runs it
     * waits for the turn's end. The prompt being written is left as it is.
     */
    void submit(String text, List<AgentMention> attached) {
        Outgoing out = new Outgoing(text, List.copyOf(attached), true);
        remember(text);
        if (busy) {
            queued.add(out);
            refreshChips();
        } else {
            dispatch(out);
        }
    }

    private void dispatch(Outgoing out) {
        Consumer<String> send = onSend;
        if (send != null) {
            outgoing = out;
            send.accept(out.text());
            outgoing = null;
        }
    }

    // --- empty state and errors -------------------------------------------------------------------

    /** A way to start shown on the empty transcript: its label, the prompt it sends, and what it attaches. */
    record Starter(String label, String prompt, List<AgentMention> attached) {}

    private final VBox emptyState = UiZoom.spacing(new VBox(), 10);
    private List<Starter> starters = List.of();
    /** The setup card's message and action (the Editora Agent has no API key), or null for none. */
    private @Nullable String setupMessage;

    private Runnable onSetup = () -> {};

    /** Sets the ways to start offered while the transcript is empty. */
    void setStarters(List<Starter> list) {
        if (!list.equals(starters)) {
            starters = List.copyOf(list);
            refreshEmptyState();
        }
    }

    /** Shows (message non-null) or hides the setup card on the empty transcript; its button runs {@code action}. */
    void setSetupNeeded(@Nullable String message, Runnable action) {
        if (!java.util.Objects.equals(message, setupMessage)) {
            setupMessage = message;
            onSetup = action;
            refreshEmptyState();
        }
    }

    private void refreshEmptyState() {
        emptyState.getChildren().clear();
        javafx.scene.Node icon = Icons.agent();
        icon.getStyleClass().add("agent-empty-icon");
        Label title = new Label(tr("agent.empty.title"));
        title.getStyleClass().add("agent-empty-title");
        Label lead = new Label(tr("agent.empty.lead"));
        lead.getStyleClass().add("agent-empty-lead");
        lead.setWrapText(true);
        lead.setMaxWidth(360);
        lead.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        emptyState.getChildren().addAll(icon, title, lead);
        if (setupMessage != null) {
            Label msg = new Label(setupMessage);
            msg.setWrapText(true);
            msg.setMaxWidth(340);
            msg.getStyleClass().add("agent-setup-text");
            Button setup = new Button(tr("agent.empty.setup"));
            setup.getStyleClass().add("accent");
            setup.setOnAction(e -> onSetup.run());
            VBox card = UiZoom.spacing(new VBox(msg, setup), 6);
            card.getStyleClass().add("agent-setup-card");
            card.setMaxWidth(360);
            emptyState.getChildren().add(card);
            return; // no starter works until the agent can answer
        }
        for (Starter s : starters) {
            Button b = new Button(s.label());
            b.getStyleClass().addAll("agent-starter");
            b.setMaxWidth(360);
            b.setOnAction(e -> submit(s.prompt(), s.attached()));
            emptyState.getChildren().add(b);
        }
        Label hint = new Label(tr("agent.empty.hint"));
        hint.getStyleClass().add("agent-empty-hint");
        hint.setWrapText(true);
        hint.setMaxWidth(360);
        hint.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        emptyState.getChildren().add(hint);
    }

    /** The setup card's message, or null when none shows (tests). */
    @Nullable
    String setupMessage() {
        return setupMessage;
    }

    /** The starters shown (tests). */
    List<Starter> starters() {
        return starters;
    }

    /**
     * Appends a failed turn as a card: what went wrong, and <b>Retry</b> ({@code onRetry} null: none), which sends
     * the prompt again.
     */
    public void appendError(String message, @Nullable Runnable onRetry) {
        finalizeCurrentMessage();
        endThought();
        Label text = new Label(capEntry(message));
        text.setWrapText(true);
        text.getStyleClass().add("agent-error-text");
        Label head = new Label(tr("agent.error.title"));
        head.getStyleClass().add("agent-error-title");
        VBox card = UiZoom.spacing(new VBox(head, text), 4);
        card.getStyleClass().add("agent-error");
        if (onRetry != null) {
            Button retry = new Button(tr("agent.error.retry"));
            retry.getStyleClass().add("small");
            retry.setOnAction(e -> {
                retry.setDisable(true);
                onRetry.run();
            });
            card.getChildren().add(retry);
        }
        copyMenu(card, () -> message);
        account(card, message.length());
        transcriptBox.getChildren().add(card);
        trimIfNeeded();
    }

    // --- composer: chips, @ and / suggestions, history, a queued prompt ------------------------------

    /** A prompt as sent: its text, what was attached to it, and whether the editor's context goes with it. */
    record Outgoing(String text, List<AgentMention> mentions, boolean context) {}

    /** A local {@code /} command (it runs here) or one the agent offers ({@code run} null: it is typed out). */
    record SlashCommand(
            String name, String description, @Nullable Runnable run) {}

    private final Label sessionTitle = new Label();
    private final FlowPane chips = new FlowPane();

    /** The pictures attached, as tiles above the chips (a thumbnail with a ×), as Claude Code shows them. */
    private final FlowPane tiles = new FlowPane();

    private final Button addContextButton = new Button();
    private final Button attachButton = new Button();

    private final ProgressBar meter = new ProgressBar(0);
    private String meterText = "";
    /** The @ and / lists, what is attached, and the prompts Up and Down walk: shared with the ADE's composer. */
    private final AgentPromptAssist assist = new AgentPromptAssist(input, this::refreshChips);
    /** What the context chip names (the active file, the selection), or null for nothing. */
    private @Nullable String contextLabel;
    /** Whether the editor's context goes with the next prompt (the user may take it off for one prompt). */
    private boolean contextIncluded = true;
    /** The prompts sent while a turn ran, oldest first: the first is sent when it ends, the next after that turn. */
    private final java.util.ArrayDeque<Outgoing> queued = new java.util.ArrayDeque<>();
    /** The prompt being sent now, for the coordinator to read its attachments ({@link #takeOutgoing}). */
    private @Nullable Outgoing outgoing;
    /** The prompt of the turn running now (or last sent), so a stopped turn can give it back. */
    private @Nullable Outgoing inFlight;
    /** Whether the user stopped the turn running now. */
    private boolean stopAsked;

    static final int MAX_HISTORY = AgentPromptAssist.MAX_HISTORY;

    private Runnable onComposerFocus = () -> {};

    /** The prompt being sent: its attachments and context choice; null when it was not sent from the panel. */
    @Nullable
    Outgoing takeOutgoing() {
        Outgoing out = outgoing;
        outgoing = null;
        return out;
    }

    /** Sets what the {@code @} list offers for a query (answered on the FX thread, maybe later). */
    void setMentionSource(java.util.function.BiConsumer<String, Consumer<List<AgentMention>>> source) {
        assist.setMentionSource(source);
    }

    /** Sets what the {@code /} list offers. */
    void setSlashSource(java.util.function.Supplier<List<SlashCommand>> source) {
        assist.setSlashSource(source);
    }

    /** Runs when the prompt takes the focus (the coordinator refreshes the context chip). */
    void setOnComposerFocus(Runnable onFocus) {
        this.onComposerFocus = onFocus;
    }

    /** Names the editor context the next prompt takes ("Foo.java:42"); null when there is none to send. */
    void setContextLabel(@Nullable String label) {
        if (!java.util.Objects.equals(label, contextLabel)) {
            contextLabel = label;
            refreshChips();
        }
    }

    /** The session's title in the header (its first prompt); null or blank for a new session. */
    void setSessionTitle(@Nullable String title) {
        sessionTitle.setText(title == null ? "" : title);
    }

    String sessionTitle() {
        return sessionTitle.getText();
    }

    /** How full the model's context window is: {@code used} of {@code size} tokens (size 0 hides the meter). */
    void setContextUse(long used, long size) {
        if (size <= 0) {
            meterShown = false;
            refreshUsageShown();
            onLayoutSummary.accept(layoutSummary());
            return;
        }
        contextUsed = used;
        contextSize = size;
        meter.setProgress(Math.min(1, (double) used / size));
        meterText = tr(
                "agent.contextMeter",
                AgentCoordinator.compactCount(used),
                AgentCoordinator.compactCount(size),
                Math.round(100.0 * used / size));
        meter.setAccessibleText(meterText);
        meter.getStyleClass().removeAll("context-danger", "context-warn");
        double fill = (double) used / size;
        if (fill >= 0.9) {
            meter.getStyleClass().add("context-danger");
        } else if (fill >= 0.7) {
            meter.getStyleClass().add("context-warn");
        }
        meterShown = true;
        refreshUsageShown();
        onLayoutSummary.accept(layoutSummary());
    }

    /** Whether the context meter has something to show (a size is known). */
    private boolean meterShown;

    private long contextUsed;
    private long contextSize;

    /** Attaches {@code mention} to the prompt being written (once). */
    void addMention(AgentMention mention) {
        assist.addMention(mention);
    }

    List<AgentMention> mentions() {
        return assist.mentions();
    }

    boolean contextIncluded() {
        return contextIncluded;
    }

    /** The prompt sent next when the turn ends, or null (tests). */
    @Nullable
    Outgoing queued() {
        return queued.peekFirst();
    }

    /** Every prompt waiting, oldest first (tests). */
    List<Outgoing> queuedAll() {
        return List.copyOf(queued);
    }

    AgentSuggestions suggestions() {
        return assist.suggestions();
    }

    private void refreshChips() {
        chips.getChildren().clear();
        if (contextLabel != null) {
            chips.getChildren()
                    .add(chip(
                            contextIncluded ? contextLabel : tr("agent.contextOff", contextLabel),
                            contextIncluded ? "context" : "context-off",
                            contextIncluded ? tr("agent.contextChipTip") : tr("agent.contextOffTip"),
                            () -> {
                                contextIncluded = !contextIncluded;
                                refreshChips();
                            },
                            contextIncluded));
        }
        tiles.getChildren().setAll(AgentPromptAssist.mentionTiles(assist.mentions(), assist::removeMention));
        tiles.setVisible(!tiles.getChildren().isEmpty());
        chips.getChildren()
                .addAll(AgentPromptAssist.mentionChips(assist.mentions(), assist::removeMention, assist::editMention));
        for (Outgoing waiting : queued) {
            String text = waiting.text().length() > 40 ? waiting.text().substring(0, 40) + "…" : waiting.text();
            chips.getChildren()
                    .add(chip(
                            tr("agent.queued", text),
                            "queued",
                            tr("agent.queuedTip"),
                            () -> {
                                queued.removeIf(o -> o == waiting); // this one, not an equal one
                                refreshChips();
                            },
                            true));
        }
        chips.setVisible(!chips.getChildren().isEmpty());
    }

    private static Node chip(String text, String style, String tip, Runnable action, boolean removable) {
        return AgentPromptAssist.chip(text, style, tip, action, removable);
    }

    /** Sets how a pasted picture is saved to a file to attach. */
    void setPictureSaver(
            java.util.function.BiConsumer<javafx.scene.image.Image, Consumer<java.nio.file.@Nullable Path>> saver) {
        assist.setPictureSaver(saver);
    }

    /**
     * A paste into the prompt that carries files (copied in a file manager) or a picture (a screenshot) and no text
     * attaches them instead. True when it did.
     */
    boolean pasteAttachments(Clipboard clipboard) {
        return assist.pasteAttachments(clipboard);
    }

    private void onInputKey(KeyEvent e) {
        if (assist.handleKey(e)) {
            return; // a pasted file, the @ or / list, Backspace on an attachment
        }
        if (e.getCode() == KeyCode.ENTER && !e.isShiftDown()) {
            e.consume();
            send();
        } else if (e.getCode() == KeyCode.ESCAPE && busy) {
            e.consume();
            onStop.run();
        } else {
            assist.handleHistoryKey(e);
        }
    }

    /**
     * Adds a prompt of this chat to Up and Down's history without sending it: the prompts a reopened chat replays.
     */
    void rememberPrompt(String text) {
        remember(text.strip());
    }

    /** The prompts Up walks, oldest first. For tests. */
    List<String> history() {
        return assist.history();
    }

    /**
     * The user stopped the running turn (Esc, Stop, {@code agent.stop}): when it ends, its prompt comes back to an
     * empty composer, to change and send again.
     */
    void stopRequested() {
        if (busy) {
            stopAsked = true;
        }
    }

    /** The prompt of the turn starting now, given back if the user stops it. */
    void turnStarted(Outgoing prompt) {
        inFlight = prompt;
        stopAsked = false;
    }

    /** Puts a stopped turn's prompt back in the composer, unless something else is being written or waits. */
    private void restoreStopped(@Nullable Outgoing stopped) {
        if (stopped != null && queued.isEmpty()) {
            giveBack(stopped);
        }
    }

    /**
     * Puts a prompt that was not sent (the folder is not trusted, the agent is off) back in the composer, with what
     * was attached, unless something else is being written there (AGENTUI-4). True when it was put back.
     */
    boolean refused(Outgoing prompt) {
        return giveBack(prompt);
    }

    private boolean giveBack(Outgoing stopped) {
        String now = input.getText() == null ? "" : input.getText();
        if (!now.isBlank() || !assist.mentions().isEmpty()) {
            return false;
        }
        input.setText(stopped.text());
        input.positionCaret(input.getLength());
        assist.addMentions(stopped.mentions());
        contextIncluded = stopped.context();
        refreshChips();
        return true;
    }

    private void remember(String text) {
        assist.remember(text);
    }

    /** Matches the input + plain transcript lines to the editor's font family/size (rendered Markdown
     *  replies keep their own typography — Inter for prose, JetBrains Mono for code — matching the app's
     *  Markdown preview everywhere else, so it isn't overridden here). */
    public void setPanelFont(String family, int size) {
        input.setFont(Font.font(family, size));
        lineFontFamily = family;
        lineFontSize = size;
    }

    /** Appends one streaming chunk of the agent's reply (arrives without trailing newlines). Starts a new
     *  message on the first chunk after a line/finalize; later chunks accumulate into the same message and
     *  schedule a debounced Markdown re-render. */
    public void appendChunk(String text) {
        appendChunk(text, System.currentTimeMillis());
    }

    /**
     * {@link #appendChunk(String)} for a reply begun at {@code at} (epoch milliseconds, or
     * {@link com.editora.session.TranscriptEvent#UNKNOWN_TIME}): the time its hover row shows when this chunk starts
     * a message.
     */
    public void appendChunk(String text, long at) {
        if (currentAgentWrapper == null) {
            endThought();
            VBox wrapper = new VBox();
            currentAgentWrapper = wrapper;
            diagramSurface = "agent-" + MESSAGES.incrementAndGet() + ":";
            StringBuilder markdown = currentAgentMarkdown;
            Node entry = messageEntry(
                    wrapper,
                    () -> {
                        Object kept = wrapper.getProperties().get(MESSAGE_MARKDOWN);
                        return kept instanceof String md ? md : markdown.toString();
                    },
                    at);
            currentAgentEntry = entry;
            account(entry, 0); // accounted at its final size when it is finalized
            transcriptBox.getChildren().add(entry);
            trimIfNeeded();
        }
        if (text == null || text.isEmpty()) {
            return;
        }
        int room = MAX_ENTRY_CHARS - currentAgentMarkdown.length();
        if (room <= 0) {
            currentAgentCut += text.length();
            return; // the reply is already a console's worth: the rest is counted, not kept
        }
        if (text.length() > room) {
            currentAgentCut += text.length() - room;
            text = text.substring(0, room);
        }
        currentAgentMarkdown.append(text);
        renderThrottle.request();
    }

    /** A plan the agent wrote in Markdown, as the panel shows it: its entry, where its render goes, and its text. */
    private static final class PlanBlock {
        final Node entry;
        final VBox body;
        final Label head;
        String markdown = "";

        PlanBlock(Node entry, VBox body, Label head) {
            this.entry = entry;
            this.body = body;
            this.head = head;
        }
    }

    /** The plans the agent wrote in Markdown, by their id (docs/ade-transcript.md, "Plans an agent writes"). */
    private final Map<String, PlanBlock> planBlocks = new HashMap<>();

    /**
     * Shows plan {@code planId} as the agent wrote it, in Markdown ({@code plan_update}): a message of its own, headed
     * as the agent's plan, made where the plan first comes and rendered anew, in place, each time the agent rewrites
     * it. The Markdown is parsed off the FX thread; a render that lands after a newer text is dropped. A plan whose
     * approval the agent asks for ({@code asked}) shows no message of its own: the approval card shows it.
     */
    public void planText(String planId, String markdown, boolean asked) {
        String md = capEntry(markdown.strip());
        PlanBlock block = planBlocks.get(planId);
        boolean shownAlready = block != null && transcriptBox.getChildren().contains(block.entry);
        if (block != null && shownAlready) {
            block.entry.setVisible(!asked); // asked: the approval card shows it
            block.entry.setManaged(!asked);
        }
        if (asked) {
            return;
        }
        if (block == null || !shownAlready) {
            finalizeCurrentMessage();
            endThought();
            Label head = new Label(tr("ade.planCard.written"));
            head.getStyleClass().add("agent-plan-text-head");
            VBox body = new VBox();
            VBox wrapper = new VBox(head, body);
            wrapper.getStyleClass().add("agent-plan-text");
            PlanBlock[] made = new PlanBlock[1];
            Node entry = messageEntry(
                    wrapper,
                    () -> made[0] == null ? "" : made[0].markdown,
                    com.editora.session.TranscriptEvent.UNKNOWN_TIME);
            block = new PlanBlock(entry, body, head);
            made[0] = block;
            planBlocks.put(planId, block);
            transcriptBox.getChildren().add(entry);
        } else if (block.markdown.equals(md)) {
            return;
        }
        block.markdown = md;
        account(block.entry, md.length());
        plansToRender.add(block);
        planRender.request(); // a plan streamed in snapshots is rendered at most every REWRITE_MILLIS
        trimIfNeeded();
    }

    /** Plans rewritten since they were last rendered. */
    private final java.util.Set<PlanBlock> plansToRender = new java.util.LinkedHashSet<>();

    private final FxThrottle planRender = new FxThrottle(AdePlanCard.REWRITE_MILLIS, false, this::renderPlans);

    private void renderPlans() {
        boolean math = MathImages.isEnabled();
        for (PlanBlock block : plansToRender) {
            String md = block.markdown;
            String surface = "agent-" + MESSAGES.incrementAndGet() + ":";
            OffFx.then(PARSE_SITE, () -> parsed(md, math), answer -> {
                if (block.markdown.equals(md)) { // a newer text has a render of its own coming
                    block.body.getChildren().setAll(rendered(md, answer.value(), surface, 0, false, false));
                }
            });
        }
        plansToRender.clear();
    }

    /** Plan {@code planId} was taken back by the agent: its head says so, its text stays to be read. */
    public void planRemoved(String planId) {
        PlanBlock block = planBlocks.get(planId);
        if (block != null) {
            block.head.setText(tr("ade.planCard.removed"));
        }
    }

    /** The Markdown of plan {@code planId} as the panel holds it, or null (tests). */
    @Nullable
    String planTextShown(String planId) {
        PlanBlock block = planBlocks.get(planId);
        return block == null || !transcriptBox.getChildren().contains(block.entry) || !block.entry.isVisible()
                ? null
                : block.markdown;
    }

    /** Appends {@code line} as its own plain-text entry (tool activity, prompts, status notes) — finalizes
     *  (flushes) whatever agent message was streaming first, so the next chunk starts a fresh message. */
    public void appendLine(String line) {
        finalizeCurrentMessage();
        endThought();
        String shown = capEntry(line);
        Label label = new Label(shown);
        label.getStyleClass().add("agent-line");
        label.setWrapText(true);
        applyLineFont(label);
        account(label, shown.length());
        transcriptBox.getChildren().add(label);
        trimIfNeeded();
    }

    /** {@code text} while it fits one entry, else its head and a note of how much was cut. */
    static String capEntry(String text) {
        if (text == null) {
            return "";
        }
        if (text.length() <= MAX_ENTRY_CHARS) {
            return text;
        }
        return text.substring(0, MAX_ENTRY_CHARS) + cutNote(text.length() - MAX_ENTRY_CHARS);
    }

    private static String cutNote(long cut) {
        return "\n" + tr("output.charactersCut", cut);
    }

    /** Records the characters {@code entry} holds, so the transcript's total can be kept within its budget. */
    private void account(Node entry, int chars) {
        Object previous = entry.getProperties().put(ENTRY_CHARS, chars);
        transcriptChars += chars - (previous instanceof Integer p ? p : 0);
    }

    /** Characters the transcript's entries hold, as accounted (tests). */
    long transcriptChars() {
        return transcriptChars;
    }

    /** Appends a tool-call / command line ({@code command}, glyph-prefixed) with light shell syntax
     *  highlighting — the command word, flags, quoted strings, operators, variables, and trailing comments
     *  get the editor's token colors (via {@link AgentCommandHighlighter}); plain args/paths stay default.
     *  Finalizes any streaming agent message first, like {@link #appendLine}. */
    public void appendToolLine(String command) {
        finalizeCurrentMessage();
        endThought();
        TextFlow flow = new TextFlow();
        flow.getStyleClass().add("agent-line");
        Text glyph = new Text("⚙ ");
        glyph.getStyleClass().add("agent-tool-glyph");
        applyRunFont(glyph);
        flow.getChildren().add(glyph);
        String shown = capEntry(command);
        account(flow, shown.length());
        for (AgentCommandHighlighter.Span span : AgentCommandHighlighter.spans(shown)) {
            Text run = new Text(span.text());
            if (span.styleClass() != null) {
                run.getStyleClass().addAll("text", span.styleClass()); // reuse .text.<class> token colors
            } else {
                run.getStyleClass().add("agent-cmd-plain"); // default foreground (theme-aware)
            }
            applyRunFont(run);
            flow.getChildren().add(run);
        }
        transcriptBox.getChildren().add(flow);
        trimIfNeeded();
    }

    private void applyLineFont(Label label) {
        if (lineFontFamily != null) {
            label.setFont(Font.font(lineFontFamily, lineFontSize));
        }
    }

    private void applyRunFont(Text run) {
        if (lineFontFamily != null) {
            run.setFont(Font.font(lineFontFamily, lineFontSize));
        }
    }

    private void trimIfNeeded() {
        List<Node> entries = transcriptBox.getChildren();
        // Oldest first, by count and by characters; the streaming reply is never dropped from under its render.
        while (entries.size() > 1
                && entries.get(0) != currentAgentEntry
                && (entries.size() > MAX_ENTRIES || transcriptChars > MAX_TRANSCRIPT_CHARS)) {
            Node dropped = entries.remove(0);
            if (dropped instanceof AgentStepGroup group) {
                for (AgentToolCard card : group.cards()) {
                    toolCards.remove(card.id());
                    Object chars = card.getProperties().get(ENTRY_CHARS);
                    transcriptChars -= chars instanceof Integer c ? c : 0;
                }
            } else if (dropped instanceof AgentToolCard card) {
                toolCards.remove(card.id());
            } else if (dropped instanceof AgentSubagentCard card && card.run() != null) {
                subagentCards.remove(card.run().id(), card);
                String call = card.run().toolCallId();
                if (call != null) {
                    subagentByCall.remove(call, card);
                }
            } else if (dropped instanceof AgentPermissionCard card && !card.answered()) {
                card.cancel();
            } else if (dropped == currentThought) {
                currentThought = null;
            }
            Object chars = dropped.getProperties().get(ENTRY_CHARS);
            transcriptChars -= chars instanceof Integer c ? c : 0;
        }
    }

    /**
     * The name the Markdown parse of a reply is heard by, on its own thread: a reply of up to 200,000 chars is
     * parsed off the JavaFX thread (PERF-01, Pauta 6.2.0), and only the nodes are built on it.
     */
    static final String PARSE_SITE = "AgentPanel.parse";

    /**
     * The streaming renders' parses: the latest wins, an earlier one still out is dropped. They run where
     * {@link com.editora.perf.OffFx} runs its work (a test may run it in place).
     */
    private final LatestOnly streamParse = new LatestOnly(
            task -> OffFx.then(
                    PARSE_SITE,
                    () -> {
                        task.run();
                        return Boolean.TRUE;
                    },
                    done -> {}),
            OffFx::onFx);

    /** Finished replies whose whole parse is still out. */
    private int finalParses;

    /** Whether a reply's parse is out, so what the transcript shows is not final yet (tests wait for it). */
    boolean rendering() {
        return finalParses > 0 || streamParse.pending();
    }

    /** A parse of {@code md}, or null when the parser threw (the render then falls back to plain text). */
    private static org.commonmark.node.@Nullable Node parsed(String md, boolean math) {
        BlockingSites.enter(PARSE_SITE);
        try {
            org.commonmark.node.Node ast = MarkdownRenderer.parseForRender(md, math);
            MarkdownRenderer.warmMath(ast, null); // its formulas drawn here too, not on the FX thread
            return ast;
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /**
     * The finished reply's parse: of the part past the settled blocks when {@code tailOnly} (those blocks are
     * kept), else of the whole reply.
     */
    private record FinalParse(boolean tailOnly, org.commonmark.node.@Nullable Node doc) {}

    /** Finished replies that kept their settled blocks and rebuilt only the rest. */
    private int finishTailRenders;

    int finishTailRenderCount() {
        return finishTailRenders;
    }

    /** Renders the current message in full and stops streaming it (the next {@link #appendChunk} starts a new
     *  one): the reply is parsed off the JavaFX thread and lands in its wrapper, which keeps what the stream
     *  showed until then. The blocks the stream already settled are kept and only the rest is parsed and built
     *  again, unless the reply holds what a split render cannot show the same way
     *  ({@link AgentStreamSplit#needsWholeRender}) or the stream was not block-shaped: then it is rendered
     *  whole. A no-op when nothing is streaming. */
    private void finalizeCurrentMessage() {
        renderThrottle.cancel();
        streamParse.cancel();
        VBox wrapper = currentAgentWrapper;
        if (wrapper != null) {
            if (currentAgentCut > 0) {
                currentAgentMarkdown.append(cutNote(currentAgentCut));
                currentAgentCut = 0;
            }
            String md = currentAgentMarkdown.toString();
            boolean math = MathImages.isEnabled();
            String surface = diagramSurface;
            Pane blocks = streamBlocks;
            int from = settledLength;
            int fromLine = settledLines;
            int keep = settledBlocks;
            finalParses++;
            OffFx.then(
                    PARSE_SITE,
                    () -> blocks != null && !AgentStreamSplit.needsWholeRender(md, from)
                            ? new FinalParse(true, parsed(md.substring(from), math))
                            : new FinalParse(false, parsed(md, math)),
                    answer -> {
                        finalParses--;
                        FinalParse parse = answer.value();
                        if (parse == null || !parse.tailOnly() || blocks == null) {
                            wrapper.getChildren()
                                    .setAll(rendered(md, parse == null ? null : parse.doc(), surface, 0, false, false));
                            wholeRenders++;
                            return;
                        }
                        List<Node> tail = renderBlocks(md.substring(from), parse.doc(), surface, fromLine, false);
                        if (tail == null) {
                            renderWhole(wrapper, md, math, surface); // the tail is not block-shaped
                            return;
                        }
                        List<Node> children = blocks.getChildren();
                        children.subList(Math.min(keep, children.size()), children.size())
                                .clear();
                        children.addAll(tail);
                        finishTailRenders++;
                    });
            wrapper.getProperties().put(MESSAGE_MARKDOWN, md);
            Node entry = currentAgentEntry;
            account(entry == null ? wrapper : entry, md.length());
            currentAgentWrapper = null;
            currentAgentEntry = null;
            currentAgentMarkdown.setLength(0);
            streamBlocks = null;
            trimIfNeeded(); // the finished reply's size may have put the transcript over its budget
        }
    }

    /** Parses {@code md} whole off the JavaFX thread and puts its render in {@code wrapper}. */
    private void renderWhole(VBox wrapper, String md, boolean math, String surface) {
        finalParses++;
        OffFx.then(PARSE_SITE, () -> parsed(md, math), answer -> {
            finalParses--;
            wrapper.getChildren().setAll(rendered(md, answer.value(), surface, 0, false, false));
            wholeRenders++;
        });
    }

    /**
     * Brings {@link #currentAgentWrapper} up to date with {@link #currentAgentMarkdown}: the text is parsed off
     * the JavaFX thread and the nodes are built on it when the parse lands ({@link MarkdownRenderer#renderDocument}
     * builds FX nodes), if the message is still the one streaming and nothing settled meanwhile.
     *
     * <p>While the message is streaming only its unsettled tail is parsed and rebuilt; the first render parses
     * it whole. The finished reply's unsettled part is rendered by {@link #finalizeCurrentMessage}.
     */
    private void renderCurrentMarkdown(boolean complete) {
        VBox wrapper = currentAgentWrapper;
        if (wrapper == null) {
            return;
        }
        String md = currentAgentMarkdown.toString();
        boolean math = MathImages.isEnabled();
        Pane blocks = complete ? null : streamBlocks;
        if (blocks != null) {
            int from = settledLength;
            int fromLine = settledLines;
            streamParse.submit(
                    () -> {
                        int end = AgentStreamSplit.settledEnd(md, from);
                        return new TailParse(
                                end,
                                fromLine + newlines(md, from, end),
                                end > from ? parsed(md.substring(from, end), math) : null,
                                end < md.length() ? parsed(md.substring(end), math) : null);
                    },
                    tail -> {
                        if (currentAgentWrapper == wrapper && streamBlocks == blocks && settledLength == from) {
                            renderTail(md, from, tail);
                        }
                    });
            return;
        }
        streamParse.submit(() -> parsed(md, math), doc -> {
            if (currentAgentWrapper != wrapper) {
                return; // finalized meanwhile: its own whole render lands instead
            }
            Node rendered = rendered(md, doc, diagramSurface, 0, true, false);
            wrapper.getChildren().setAll(rendered);
            wholeRenders++;
            streamBlocks = blocksOf(rendered);
            settledLength = 0;
            settledBlocks = 0;
            settledLines = 0;
        });
    }

    /**
     * The streaming tail parsed off the thread: where the settled part ends (and on which line of the message),
     * and the parses either side of it.
     */
    private record TailParse(
            int end,
            int endLine,
            org.commonmark.node.@Nullable Node settled,
            org.commonmark.node.@Nullable Node tail) {}

    /** How many newlines {@code s[from, to)} holds. */
    static int newlines(CharSequence s, int from, int to) {
        int n = 0;
        for (int i = from; i < to; i++) {
            if (s.charAt(i) == '\n') {
                n++;
            }
        }
        return n;
    }

    /**
     * Builds the nodes of a parsed message; falls back to a plain wrapped label (the parse or render threw).
     * {@code md} starts on line {@code firstLine} of the message whose diagrams are keyed by {@code surface};
     * while {@code streaming}, a code fence not closed yet is plain code; with {@code keepShown}, one already shown comes
     * back as a stand-in ({@link MarkdownRenderer#shown}).
     */
    private Node rendered(
            String md,
            org.commonmark.node.@Nullable Node doc,
            String surface,
            int firstLine,
            boolean streaming,
            boolean keepShown) {
        Node rendered;
        try {
            if (doc == null) {
                throw new IllegalStateException("not parsed");
            }
            rendered = MarkdownRenderer.renderDocument(
                    doc,
                    null,
                    onOpenLink,
                    MarkdownRenderer.ImagePolicy.DATA_ONLY,
                    line -> surface + (firstLine + line),
                    streaming,
                    keepShown);
        } catch (RuntimeException ex) {
            Label fallback = new Label(md);
            fallback.setWrapText(true);
            rendered = fallback;
        }
        if (rendered instanceof StackPane wrap && wrap.getChildren().size() == 1) {
            // The renderer centres its column for a preview page; a reply starts where the cards and prompts do.
            StackPane.setAlignment(wrap.getChildren().get(0), Pos.TOP_LEFT);
        }
        wireInlineCodePaths(rendered);
        wireCodeBlocks(rendered);
        return rendered;
    }

    /**
     * The container holding one node per top-level block of a rendered document, or null when
     * {@code rendered} is not shaped that way (the error fallback) and so cannot be extended block by block.
     */
    private static javafx.scene.layout.@Nullable Pane blocksOf(Node rendered) {
        if (rendered instanceof StackPane wrap
                && wrap.getChildren().size() == 1
                && wrap.getChildren().get(0) instanceof VBox blocks
                && blocks.getStyleClass().contains("markdown-preview")) {
            return blocks;
        }
        return null;
    }

    /**
     * Re-renders only the blocks of the streaming message that can still change, keeping the nodes of the
     * ones that cannot, from {@code parse} (of {@code md} past {@code from}). When a part is not block-shaped
     * the message is rendered whole at the next render instead.
     */
    private void renderTail(String md, int from, TailParse parse) {
        Pane stream = streamBlocks;
        if (stream == null) {
            return;
        }
        List<Node> blocks = stream.getChildren();
        int end = parse.end();
        int fromLine = settledLines;
        List<Node> settled = end > from ? renderBlocks(md.substring(from, end), parse.settled(), fromLine) : List.of();
        List<Node> tail =
                end < md.length() ? renderBlocks(md.substring(end), parse.tail(), parse.endLine()) : List.of();
        if (settled == null || tail == null) {
            streamBlocks = null;
            renderThrottle.request();
            return;
        }
        List<Node> fresh = new ArrayList<>(settled);
        fresh.addAll(tail);
        int keepFrom = Math.min(settledBlocks, blocks.size());
        // The previous tail goes, but a code block still arriving keeps its node where it is shown: moved, it would
        // cost its whole subtree's CSS again at every render (docs/ade-transcript.md).
        MarkdownRenderer.replaceBlocks(blocks, keepFrom, fresh);
        settledLength = end;
        settledLines = parse.endLine();
        settledBlocks = keepFrom + settled.size();
        tailRenders++;
        tailChars += md.length() - from;
    }

    /** The top-level block nodes of {@code md}, detached from their own container; null if not block-shaped. */
    private @Nullable List<Node> renderBlocks(String md, org.commonmark.node.@Nullable Node doc, int firstLine) {
        return renderBlocks(md, doc, diagramSurface, firstLine, true);
    }

    /** As {@link #renderBlocks(String, org.commonmark.node.Node, int)} for the message keyed by {@code surface}. */
    private @Nullable List<Node> renderBlocks(
            String md, org.commonmark.node.@Nullable Node doc, String surface, int firstLine, boolean streaming) {
        Pane rendered = blocksOf(rendered(md, doc, surface, firstLine, streaming, true));
        if (rendered == null) {
            return null;
        }
        List<Node> blocks = new ArrayList<>(rendered.getChildren().size());
        for (Node block : rendered.getChildren()) {
            blocks.add(MarkdownRenderer.shown(block)); // a code block still arriving stays where it is shown
        }
        rendered.getChildren().clear();
        return blocks;
    }

    /**
     * Walks a just-rendered Markdown node tree, making every inline-code span ({@code .md-inline-code}
     * Label) whose text {@link #looksLikePath} clickable: opens it via the injected {@code onOpenPath}
     * callback. The real "does this exist" check happens there (in the coordinator, at click time), not
     * here, so rendering a reply never touches disk — only the cheap syntactic pre-filter runs per span.
     */
    private void wireInlineCodePaths(Node node) {
        if (node instanceof Label label && label.getStyleClass().contains("md-inline-code")) {
            String text = label.getText();
            if (looksLikePath(text) && label.getParent() instanceof Pane pane) {
                // The span becomes a button that opens the file: a click, or Tab and Enter, or a screen reader.
                PressableLabel link = new PressableLabel(() -> onOpenPath.accept(text));
                link.setText(text);
                link.getStyleClass().setAll(label.getStyleClass());
                link.getStyleClass().add("agent-code-path");
                link.setAccessibleHelp(tr("agent.openFileTooltip"));
                LazyTooltip.install(link, () -> tr("agent.openFileTooltip"));
                pane.getChildren().set(pane.getChildren().indexOf(label), link);
            }
        } else if (node instanceof Parent parent) {
            for (Node child : List.copyOf(parent.getChildrenUnmodifiable())) {
                wireInlineCodePaths(child);
            }
        }
    }

    /** Puts a reply's code block in the active editor at the caret (replacing the selection), as one undoable edit. */
    private Consumer<String> onInsertCode = code -> {};

    /** Opens a reply's code block in a new tab: the code and its fence's language ("" for none). */
    private java.util.function.BiConsumer<String, String> onCodeToTab = (code, language) -> {};

    void setOnInsertCode(Consumer<String> onInsert) {
        this.onInsertCode = onInsert;
    }

    void setOnCodeToTab(java.util.function.BiConsumer<String, String> onToTab) {
        this.onCodeToTab = onToTab;
    }

    /**
     * Gives each code block of a reply, next to its Copy button, <b>Insert</b> (at the caret of the active editor) and
     * <b>New Tab</b>; they show while the pointer is over the block, as Copy does.
     */
    private void wireCodeBlocks(Node node) {
        for (Node wrap : node.lookupAll(".md-code-wrap")) {
            if (!(wrap.getProperties().get(MarkdownRenderer.CODE_KEY) instanceof String code)
                    || !(wrap instanceof StackPane pane)
                    || wrap.getProperties().containsKey(CODE_ACTIONS)) {
                continue;
            }
            String language = wrap.getProperties().get(MarkdownRenderer.LANGUAGE_KEY) instanceof String l ? l : "";
            // Read at the click: a block still arriving keeps its node, and its code grows (streamingCodeBlock)
            java.util.function.Supplier<String> now =
                    () -> wrap.getProperties().get(MarkdownRenderer.CODE_KEY) instanceof String c ? c : code;
            for (Node child : pane.getChildren()) {
                if (child.getStyleClass().contains("md-code-corner") && child instanceof HBox corner) {
                    Button insert = codeAction(
                            tr("agent.code.insert"), tr("agent.code.insertTip"), () -> onInsertCode.accept(now.get()));
                    Button toTab = codeAction(
                            tr("agent.code.newTab"),
                            tr("agent.code.newTabTip"),
                            () -> onCodeToTab.accept(now.get(), language));
                    shownOnHoverOrFocus(insert, pane);
                    shownOnHoverOrFocus(toTab, pane);
                    corner.getChildren().addAll(0, List.of(insert, toTab));
                    wrap.getProperties().put(CODE_ACTIONS, Boolean.TRUE);
                }
            }
        }
    }

    /**
     * Shows {@code control} while the pointer is over {@code area} or the keyboard is in it. It is faded out, not made
     * invisible, so Tab still reaches it and shows it (AGENTUI-7); the pointer only meets it over {@code area}.
     */
    static void shownOnHoverOrFocus(Node control, Node area) {
        control.setFocusTraversable(true);
        control.opacityProperty()
                .bind(javafx.beans.binding.Bindings.when(area.hoverProperty().or(area.focusWithinProperty()))
                        .then(1.0)
                        .otherwise(0.0));
    }

    /** Node property marking a code block that has its Insert and New Tab buttons. */
    private static final Object CODE_ACTIONS = new Object();

    private static Button codeAction(String text, String tip, Runnable action) {
        Button b = new Button(text);
        b.getStyleClass().addAll("flat", "small", "agent-code-action");
        LazyTooltip.install(b, () -> tip);
        b.setOnAction(e -> action.run());
        return b;
    }

    /** Pure: whether inline-code text looks like a file path worth offering as clickable — contains a
     *  path separator or a home-tilde, no whitespace, and isn't a URL. Package-private + static: directly
     *  unit-tested (the {@link #glyphFor} idiom). */
    static boolean looksLikePath(String text) {
        if (text == null) {
            return false;
        }
        String s = text.strip();
        return !s.isEmpty() && !s.contains(" ") && !s.contains("://") && (s.contains("/") || s.startsWith("~"));
    }

    /** Node property of a finished reply's wrapper: its Markdown, for Copy. */
    private static final Object MESSAGE_MARKDOWN = new Object();

    /**
     * The transcript entry of an agent reply: the reply, with its hover row under it (when it began, Copy, Open in a
     * New Tab; docs/agent-message-hover.md), and Copy in its context menu.
     */
    private Node messageEntry(VBox wrapper, java.util.function.Supplier<String> markdown, long at) {
        wrapper.getStyleClass().add("agent-message");
        VBox entry = new VBox(wrapper);
        entry.getStyleClass().add("agent-message-entry");
        Button copy = ChatMessageBar.action(Icons.copy(), tr("agent.copyMessage"), () -> copyText(markdown.get()));
        copy.getStyleClass().add("agent-copy-button");
        Button toTab = ChatMessageBar.action(
                Icons.newFile(), tr("agent.message.newTab"), () -> onCodeToTab.accept(markdown.get(), "md"));
        entry.getChildren().add(ChatMessageBar.create(entry, at, false, List.of(copy, toTab)));
        copyMenu(entry, markdown);
        return entry;
    }

    /**
     * The one Copy menu the transcript shows, while it shows. A context menu takes the window's keys while it is up, so
     * one left showing (its reply re-rendered under it, the panel moved to another window, a press its auto-hide missed)
     * left the prompt deaf to typing: any press in the panel and any change of window closes it.
     */
    private @Nullable ContextMenu copyMenu;

    /** Gives {@code entry} a context menu whose Copy puts {@code text} on the clipboard. */
    private void copyMenu(Node entry, java.util.function.Supplier<String> text) {
        entry.setOnContextMenuRequested(e -> {
            hideCopyMenu();
            MenuItem copy = new MenuItem(tr("agent.copyMessage"));
            copy.setOnAction(a -> copyText(text.get()));
            ContextMenu menu = new ContextMenu(copy);
            copyMenu = menu;
            menu.setOnHidden(h -> {
                if (copyMenu == menu) {
                    copyMenu = null;
                }
            });
            menu.show(entry, e.getScreenX(), e.getScreenY());
            e.consume();
        });
    }

    /** Closes the transcript's Copy menu if it shows. */
    void hideCopyMenu() {
        ContextMenu menu = copyMenu;
        copyMenu = null;
        if (menu != null) {
            menu.hide();
        }
    }

    /** Whether the transcript's Copy menu shows (tests). */
    boolean copyMenuShowing() {
        return copyMenu != null && copyMenu.isShowing();
    }

    private static void copyText(String text) {
        ClipboardContent content = new ClipboardContent();
        content.putString(text);
        Clipboard.getSystemClipboard().setContent(content);
    }

    /** The reply the transcript shows last, as Markdown; null when it shows none. */
    @Nullable
    String lastAnswer() {
        List<Node> entries = transcriptBox.getChildren();
        for (int i = entries.size() - 1; i >= 0; i--) {
            if (entries.get(i) instanceof VBox entry
                    && entry.getStyleClass().contains("agent-message-entry")
                    && entry.getChildren().get(0) instanceof VBox wrapper) {
                if (wrapper == currentAgentWrapper) {
                    return currentAgentMarkdown.toString();
                }
                return wrapper.getProperties().get(MESSAGE_MARKDOWN) instanceof String md ? md : null;
            }
        }
        return null;
    }

    /** Agent: Copy Last Answer. Says on the status line when there is none. */
    boolean copyLastAnswer() {
        String md = lastAnswer();
        if (md == null || md.isEmpty()) {
            return false;
        }
        copyText(md);
        return true;
    }

    /**
     * Appends the user's prompt as the start of a turn: "You", the text, and under it what the editor sent along
     * with it ({@code context}, null for none). The transcript follows its end again.
     */
    public void appendUserPrompt(String text, @Nullable String context) {
        appendUserPrompt(text, context, System.currentTimeMillis());
    }

    /**
     * {@link #appendUserPrompt(String, String)} for a prompt sent at {@code at} (epoch milliseconds, or
     * {@link com.editora.session.TranscriptEvent#UNKNOWN_TIME}): the time its hover row shows.
     */
    public void appendUserPrompt(String text, @Nullable String context, long at) {
        appendUserPrompt(text, context, at, List.of());
    }

    /**
     * {@link #appendUserPrompt(String, String, long)} with the pictures the user attached, shown as thumbnails under
     * the text (docs/ade-transcript.md, "Images").
     */
    public void appendUserPrompt(
            String text, @Nullable String context, long at, List<com.editora.agent.TranscriptImage> images) {
        finalizeCurrentMessage();
        endThought();
        for (AgentToolCard card : toolCards.values()) {
            card.collapseIfAutoOpened(); // the last turn's changes shown open close as the next turn starts
        }
        // The plan pinned over the chat is the turn's: an earlier turn's, all ticked, stayed over every later turn
        // that sent none (AGENTUI-10). A turn that plans sends its own.
        clearPlan();
        VBox turn = UiZoom.spacing(new VBox(), 2);
        turn.getStyleClass().add("agent-user-turn");
        Label who = new Label(tr("agent.you"));
        who.getStyleClass().add("agent-user-label");
        String shown = capEntry(text);
        Label body = new Label(shown);
        body.getStyleClass().add("agent-user-text");
        body.setWrapText(true);
        // The UI font, as a message (not the line font of tool output), at the size chosen for the panel.
        if (lineFontFamily != null && lineFontSize > 0) {
            body.setFont(Font.font(Fonts.uiFamily(), lineFontSize));
        }
        turn.getChildren().addAll(who, body);
        Node pictures = AgentImages.strip(images, null);
        if (pictures != null) {
            turn.getChildren().add(pictures);
        }
        int chars = shown.length();
        if (context != null && !context.isBlank()) {
            Label ctx = new Label(context);
            ctx.getStyleClass().add("agent-user-context");
            ctx.setWrapText(true);
            turn.getChildren().add(ctx);
            chars += context.length();
        }
        // Its hover row under the card, not in it (docs/agent-message-hover.md): when it was sent, Copy, and Edit,
        // which puts it in the prompt to change and send again.
        VBox entry = new VBox(turn);
        entry.getStyleClass().add("agent-user-entry");
        entry.getChildren()
                .add(ChatMessageBar.create(
                        entry,
                        at,
                        true,
                        List.of(
                                ChatMessageBar.action(Icons.copy(), tr("agent.copyMessage"), () -> copyText(text)),
                                ChatMessageBar.action(
                                        Icons.edit(), tr("agent.message.edit"), () -> editPrompt(text)))));
        copyMenu(entry, () -> text);
        account(entry, chars);
        transcriptBox.getChildren().add(entry);
        trimIfNeeded();
        scrollToEnd();
    }

    /**
     * Edit on a prompt's hover row: puts {@code text} in the prompt, after what is written there (never in its place),
     * caret at the end, for the user to change and send again.
     */
    void editPrompt(String text) {
        String now = input.getText() == null ? "" : input.getText().strip();
        String next = now.isEmpty() ? text : now + "\n\n" + text;
        input.setText(next);
        input.positionCaret(next.length());
        input.requestFocus();
    }

    /** Appends a chunk of what the agent is thinking, to the thought it is in or a new one. */
    public void appendThought(String chunk) {
        if (chunk == null || chunk.isEmpty()) {
            return;
        }
        AgentThoughtBlock thought = currentThought;
        if (thought == null) {
            finalizeCurrentMessage();
            thought = new AgentThoughtBlock(nanoClock);
            thought.setDetail(stepDetail);
            currentThought = thought;
            transcriptBox.getChildren().add(thought);
        }
        thought.append(chunk);
        account(thought, thought.chars());
        trimIfNeeded();
    }

    /** Ends the thought being shown, if any: its head then says how long it took. */
    private void endThought() {
        AgentThoughtBlock thought = currentThought;
        if (thought != null) {
            thought.finish();
            currentThought = null;
        }
    }

    /**
     * Shows a tool call: a new card for an id not seen yet, else the update applied to its card. A new card ends
     * the reply and the thought before it, so the next text starts a new message under the card.
     */
    public void toolCall(AcpJson.ToolCall call) {
        AgentSubagentCard sub = subagentByCall.get(call.id());
        SubagentRun subRun = sub == null ? null : sub.run();
        if (sub != null && subRun != null && !toolCards.containsKey(call.id())) {
            sub.show(subRun, call.output().isBlank() ? sub.report() : call.output(), false); // its report
            return;
        }
        AgentToolCard card = toolCards.get(call.id());
        if (card == null) {
            finalizeCurrentMessage();
            endThought();
            card = new AgentToolCard(call.id(), nanoClock, onOpenLocation);
            card.setOnReviewDiff(onReviewDiff);
            card.setDetail(stepDetail);
            toolCards.put(call.id(), card);
            card.apply(call);
            // A call that only looks joins the quiet line before it, or starts one; any other keeps its card.
            List<Node> entries = transcriptBox.getChildren();
            Node last = entries.isEmpty() ? null : entries.get(entries.size() - 1);
            if (card.quiet()) {
                AgentStepGroup group = last instanceof AgentStepGroup g && g.takesMore() ? g : null;
                if (group == null) {
                    group = new AgentStepGroup();
                    group.setDetail(stepDetail);
                    entries.add(group);
                }
                group.add(card);
            } else {
                entries.add(card);
            }
        } else {
            card.apply(call);
            if (card.getParent() != null && card.getParent().getParent() instanceof AgentStepGroup g) {
                g.refresh();
            }
        }
        account(card, card.chars());
        trimIfNeeded();
    }

    /**
     * Shows subagent {@code run}: a folded card where it was announced (under the call that started it), or the
     * change on its card. Its steps are not shown here: Show steps in the ADE opens them there.
     */
    void subagent(SubagentRun run) {
        AgentSubagentCard card = subagentCards.get(run.id());
        if (card == null) {
            finalizeCurrentMessage();
            endThought();
            java.util.function.Predicate<String> stop = onStopSubagent;
            AgentSubagentCard[] made = new AgentSubagentCard[1];
            card = new AgentSubagentCard(
                    false,
                    () -> {},
                    stop == null
                            ? null
                            : () -> {
                                if (stop.test(run.id()) && made[0] != null) {
                                    made[0].stopAsked(); // until the agent says it stopped
                                }
                            },
                    onShowInAde);
            made[0] = card;
            subagentCards.put(run.id(), card);
            transcriptBox.getChildren().add(card);
        }
        String call = run.toolCallId();
        if (call != null && subagentByCall.putIfAbsent(call, card) == null) {
            takeCallPlace(card, call);
        }
        card.show(run, card.report(), false);
        account(card, run.title().length() + run.description().length());
        trimIfNeeded();
    }

    /**
     * Puts {@code card} in the place of the card of {@code callId}, the call that started its run, as the ADE does:
     * that call's updates are then the card's report. A call in a quiet line leaves it, and the card follows the line
     * (or takes its place, when it was the line's only step).
     */
    private void takeCallPlace(AgentSubagentCard card, String callId) {
        AgentToolCard callCard = toolCards.get(callId);
        if (callCard == null) {
            return;
        }
        List<Node> entries = transcriptBox.getChildren();
        AgentStepGroup group =
                callCard.getParent() != null && callCard.getParent().getParent() instanceof AgentStepGroup g ? g : null;
        Node holder = group != null ? group : callCard;
        if (!entries.contains(holder)) {
            return;
        }
        toolCards.remove(callId);
        Object chars = callCard.getProperties().get(ENTRY_CHARS);
        transcriptChars -= chars instanceof Integer c ? c : 0;
        entries.remove(card);
        int at = entries.indexOf(holder);
        if (group == null || group.remove(callCard)) {
            entries.set(at, card);
        } else {
            entries.add(at + 1, card);
        }
    }

    /** The subagent cards shown, by run id (tests). */
    Map<String, AgentSubagentCard> subagentCards() {
        return subagentCards;
    }

    /** Sets what Show steps in the ADE on a subagent's card does; null: not offered. Before the first card. */
    void setOnShowInAde(@Nullable Runnable onShowInAde) {
        this.onShowInAde = onShowInAde;
    }

    /** Sets what Stop on a running subagent's card does with its run's id; null: no Stop. Before the first card. */
    void setOnStopSubagent(java.util.function.@Nullable Predicate<String> onStop) {
        this.onStopSubagent = onStop;
    }

    /**
     * Asks {@code request} in the transcript; {@code onAnswer} hears the chosen option's id, or null when the request
     * ends unanswered (the turn ended). The transcript shows its end, so the request is seen. Returns its card.
     */
    public AgentPermissionCard askPermission(AcpJson.PermissionRequest request, Consumer<@Nullable String> onAnswer) {
        finalizeCurrentMessage();
        endThought();
        AgentPermissionCard[] self = new AgentPermissionCard[1];
        AgentPermissionCard card = new AgentPermissionCard(request, permissionClock, onOpenLocation, id -> {
            pendingPermissions.remove(self[0]);
            onAnswer.accept(id);
        });
        self[0] = card;
        AcpJson.ToolCall call = request.toolCall();
        AgentToolCard asked = call == null || call.diffs().isEmpty() ? null : toolCards.get(call.id());
        if (asked != null) {
            asked.collapseIfAutoOpened(); // the request shows the change: the same diff twice, one above the other
        }
        pendingPermissions.add(card);
        account(card, request.title().length());
        transcriptBox.getChildren().add(card);
        trimIfNeeded();
        scrollToEnd();
        return card;
    }

    /**
     * Answers the oldest request waiting, with its first option of {@code kind} ({@code allow_once},
     * {@code allow_always} or {@code reject_once}). An allow passes over a question card, which only its own form
     * answers; a reject declines it. False when none waits, it offers no such answer, or it appeared too recently to
     * answer.
     */
    boolean answerPermission(String kind) {
        for (AgentPermissionCard card : pendingPermissions) {
            if (card.answersTo(kind)) {
                return card.answer(kind);
            }
        }
        return false;
    }

    /** Whether a permission request waits for an answer. */
    boolean permissionPending() {
        return !pendingPermissions.isEmpty();
    }

    /** The requests waiting, oldest first (tests). */
    List<AgentPermissionCard> pendingPermissions() {
        return List.copyOf(pendingPermissions);
    }

    /** Ends every request still waiting, unanswered. */
    void cancelPermissions() {
        for (AgentPermissionCard card : List.copyOf(pendingPermissions)) {
            card.cancel();
        }
        pendingPermissions.clear();
    }

    /** Sets the clock permission requests' grace period is measured on. */
    void setPermissionClock(LongSupplier clock) {
        this.permissionClock = clock;
    }

    /** Ends the turn's entries with the bar of what it changed; its file rows are filled in when known. */
    AgentTurnSummary appendTurnSummary(int fileCount, Runnable onReview, Runnable onUndo) {
        return appendTurnSummary(fileCount, () -> {}, onReview, onUndo);
    }

    /** As above, with Keep All. */
    AgentTurnSummary appendTurnSummary(int fileCount, Runnable onKeepAll, Runnable onReview, Runnable onUndo) {
        finalizeCurrentMessage();
        endThought();
        AgentTurnSummary summary = new AgentTurnSummary(fileCount, onKeepAll, onReview, onUndo, onOpenLocation);
        account(summary, 0);
        transcriptBox.getChildren().add(summary);
        trimIfNeeded();
        return summary;
    }

    /** The card of tool call {@code id}, or null (tests). */
    @Nullable
    AgentToolCard toolCard(String id) {
        return toolCards.get(id);
    }

    /** Sets what opening a tool call's file does. */
    public void setOnOpenLocation(Consumer<AcpJson.Location> onOpenLocation) {
        this.onOpenLocation = onOpenLocation;
    }

    /** Sets the clock tool cards and thoughts time themselves with (tests). */
    void setNanoClock(LongSupplier clock) {
        this.nanoClock = clock;
    }

    /** Whether the transcript follows its end (tests). */
    boolean followsTail() {
        return followTail;
    }

    /** Whether "Jump to latest" shows (tests). */
    boolean jumpShown() {
        return jumpButton.isVisible();
    }

    /** After the user scrolled (once the scroll has moved the view): follow the end only if they are at it. */
    private void afterUserScroll() {
        javafx.application.Platform.runLater(this::userScrolled);
    }

    /** The user scrolled to where the view is now: it follows the end while that is in view. */
    void userScrolled() {
        setFollowTail(atEnd());
    }

    /** Scrolls to the end and follows it again. */
    void scrollToEnd() {
        setFollowTail(true);
        transcriptScroll.setVvalue(transcriptScroll.getVmax());
    }

    private void setFollowTail(boolean follow) {
        followTail = follow;
        jumpButton.setVisible(!follow);
    }

    /** Whether the end of the transcript is in view, give or take a line. */
    private boolean atEnd() {
        double range =
                transcriptBox.getHeight() - transcriptScroll.getViewportBounds().getHeight();
        if (range <= 0) {
            return true;
        }
        double v = transcriptScroll.getVvalue() / Math.max(1e-9, transcriptScroll.getVmax());
        return (1 - v) * range <= 24;
    }

    /**
     * After the transcript's height changed from {@code oldHeight}: shows the end again when following it, else
     * keeps the same text under the user's eyes (the scroll value is a fraction, so it would drift as it grows).
     */
    private void keepScrollPosition(double oldHeight) {
        if (followTail) {
            transcriptScroll.setVvalue(transcriptScroll.getVmax());
            return;
        }
        double viewport = transcriptScroll.getViewportBounds().getHeight();
        double oldRange = oldHeight - viewport;
        double newRange = transcriptBox.getHeight() - viewport;
        if (oldRange > 0 && newRange > 0) {
            double offset = transcriptScroll.getVvalue() / Math.max(1e-9, transcriptScroll.getVmax()) * oldRange;
            transcriptScroll.setVvalue(Math.min(1, offset / newRange) * transcriptScroll.getVmax());
        }
    }

    /** Clears the transcript (a new session). */
    public void clearTranscript() {
        transcriptBox.getChildren().clear();
        transcriptChars = 0;
        currentAgentCut = 0;
        renderThrottle.cancel();
        streamParse.cancel();
        streamBlocks = null;
        currentAgentWrapper = null;
        currentAgentEntry = null;
        currentAgentMarkdown.setLength(0);
        toolCards.clear();
        planBlocks.clear();
        plansToRender.clear();
        subagentCards.clear();
        subagentByCall.clear();
        currentThought = null;
        cancelPermissions();
        sessionTitle.setText(""); // a new session has no title until its first prompt
        meterShown = false;
        refreshUsageShown();
        queued.clear();
        // Up and Down walk this chat's prompts: a reopened chat gives its own back as it replays them.
        assist.clearHistory();
        inFlight = null;
        stopAsked = false;
        refreshChips();
        scrollToEnd();
    }

    /** Toggles the running state: Stop enabled + status while a prompt turn is in flight. Also finalizes
     *  the just-completed turn's streaming message so its last chunk renders immediately rather than
     *  waiting out the debounce after the status has already flipped back to "Idle". */
    public void setBusy(boolean busy) {
        this.busy = busy;
        stopButton.setDisable(!busy); // the header ■ still enables only while running
        // The Send button becomes a red "Stop" while running (and back to "Send" when idle); never disabled.
        sendButton.setText(tr(busy ? "agent.stop" : "agent.send"));
        sendButton.getStyleClass().remove("danger");
        if (busy) {
            sendButton.getStyleClass().add("danger");
        }
        status.setText(tr(busy ? "agent.running" : "agent.idle"));
        status.pseudoClassStateChanged(RUNNING, busy);
        if (!busy) {
            finalizeCurrentMessage();
            endThought();
            for (AgentToolCard card : toolCards.values()) {
                card.abandon(); // the turn is over: a call it never finished is not running any more
            }
            cancelPermissions(); // and nothing waits for an answer any more
            onTurnEnded.run();
            Outgoing stopped = stopAsked ? inFlight : null;
            stopAsked = false;
            inFlight = null;
            restoreStopped(stopped);
            Outgoing next = queued.pollFirst();
            if (next != null) {
                refreshChips();
                javafx.application.Platform.runLater(() -> sendQueued(next));
            }
        }
    }

    /** Whether a turn runs. */
    boolean busy() {
        return busy;
    }

    /** Sets the agent-picker label's text (e.g. "Agent: Claude Code"); {@code null}/blank shows a placeholder. */
    public void setAgentLabel(String name) {
        agentLabel.setText(tr("agent.clientLabel", name == null || name.isEmpty() ? "—" : name));
    }

    /** Sets the model-picker label's text (e.g. "Model: Claude Opus"); {@code null}/blank shows a placeholder. */
    public void setModelLabel(@Nullable String name) {
        modelLabel.setText(tr("agent.modelLabel", name == null || name.isEmpty() ? "—" : name));
    }

    /** Shows what the session has used and cost ({@code null} hides it: a new chat, or an agent that never says). */
    public void setUsage(@Nullable String text) {
        boolean show = text != null && !text.isBlank();
        usageLabel.setText(show ? text : "");
        refreshUsageShown();
        onLayoutSummary.accept(layoutSummary());
    }

    /** The usage text known, empty when none (shown in the composer, or in the agent layout's status bar). For tests. */
    String usageText() {
        return usageLabel.getText();
    }

    /** Sets the mode-picker label's text (e.g. "Mode: Plan"); {@code null}/blank shows a placeholder. */
    public void setModeLabel(@Nullable String name) {
        modeName = name;
        modeLabel.setText(tr("agent.modeLabel", name == null || name.isEmpty() ? "—" : name));
        onLayoutSummary.accept(layoutSummary());
    }

    private @Nullable String modeName;

    /** The plan shows this many entries at most, and says how many it has past them (PERF-08, Pauta 6.2.0). */
    static final int MAX_PLAN_ENTRIES = 100;

    /** Renders the agent's current plan as a checklist (one line per entry, status glyph prefixed).
     *  Each {@code plan} update is a full replacement, never incremental, so this replaces the whole
     *  checklist wholesale rather than appending. */
    public void setPlan(List<AcpJson.PlanEntry> entries) {
        planBox.getChildren().clear();
        for (AcpJson.PlanEntry e : ListCap.head(entries, MAX_PLAN_ENTRIES)) {
            Label line = new Label(glyphFor(e.status()) + " " + e.content());
            line.getStyleClass()
                    .add("plan-entry-" + (e.status() == null || e.status().isEmpty() ? "pending" : e.status()));
            line.setWrapText(true);
            planBox.getChildren().add(line);
        }
        Label more = ListCap.label(entries.size(), MAX_PLAN_ENTRIES, "plan-entry-more");
        if (more != null) {
            planBox.getChildren().add(more);
        }
        boolean show = !entries.isEmpty();
        planBox.setManaged(show);
        planBox.setVisible(show);
    }

    /** Clears the plan checklist (a new session starts with no plan shown). */
    public void clearPlan() {
        setPlan(List.of());
    }

    /** The checkbox-style glyph for a plan entry's status. Package-private + static: pure, no FX toolkit
     *  needed, so it's directly unit-tested. */
    static String glyphFor(String status) {
        return switch (status == null ? "" : status) {
            case "completed" -> "☑";
            case "in_progress" -> "◐";
            default -> "☐"; // "pending" and any unrecognized status
        };
    }

    /**
     * Adds {@code block} to the prompt being written (after what is there, a blank line between) and puts the caret
     * after it, for the question to follow. Nothing is sent.
     */
    void addToPrompt(String block) {
        String now = input.getText() == null ? "" : input.getText().stripTrailing();
        input.setText(now.isEmpty() ? block.stripTrailing() + "\n\n" : now + "\n\n" + block.stripTrailing() + "\n\n");
        input.positionCaret(input.getLength());
        input.requestFocus();
    }

    /** The prompt being written. For tests. */
    String promptText() {
        return input.getText();
    }

    @Override
    public void focusFirstItem() {
        input.requestFocus();
    }

    private static Region spacer() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    /** Icon-only header button (mirrors {@code DebugPanel.btn}), out of the Tab order; the caller names it
     *  ({@code Icons.name}, or {@code CommandTips.name} when it runs a command), keeping the header compact. */
    private static void iconButton(Button b, Node icon, Runnable action) {
        b.setGraphic(icon);
        b.getStyleClass().addAll("flat", "agent-toolbar-button");
        b.setFocusTraversable(false);
        b.setOnAction(e -> action.run());
    }
}
