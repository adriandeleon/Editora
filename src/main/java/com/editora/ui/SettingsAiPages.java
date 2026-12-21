package com.editora.ui;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import javafx.util.StringConverter;

import com.editora.agent.AcpAgentRegistry;
import com.editora.ai.AiProvider;
import com.editora.config.ApiKeyVault;
import com.editora.config.ConfigManager;
import com.editora.config.Settings;
import com.editora.editor.UiZoom;
import com.editora.process.BlockingTasks;
import com.editora.tray.Autostart;
import com.editora.ui.SettingsWindow.Card;
import com.editora.ui.SettingsWindow.Category;
import com.editora.ui.SettingsWindow.McpActions;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Settings → AI (the master switch), AI Agent (the ACP clients and their commands), AI Actions (provider, endpoint,
 * model, key and the connection check) and MCP Server. The pages' controls, their load and the injected AI hooks
 * live here; {@link SettingsWindow} builds them with the other pages and forwards its setters to them.
 */
final class SettingsAiPages {

    private final SettingsWindow w;
    private final ConfigManager config;

    /** The start-at-login entry of this machine; a test swaps it for one over a folder of its own. */
    static Supplier<Autostart> autostart = Autostart::here;

    /** The start-at-login switch and the note beside it, once built. */
    private @Nullable CheckBox loginCheck;

    private @Nullable Label loginNote;
    /** Whether the switch is being set to what the entry says, not changed by the user. */
    private boolean showingLogin;

    /** "Test the tray icon": its button and what the last test found, once built. */
    private @Nullable Button trayTestButton;

    private @Nullable Label trayTestNote;

    SettingsAiPages(SettingsWindow w, ConfigManager config) {
        this.w = w;
        this.config = config;
    }

    @Initializer
    void buildControls() {
        mcpCheck = new CheckBox(tr("settings.mcp.enable"));
        mcpCheck.selectedProperty().addListener((obs, was, now) -> {
            // A user-initiated enable shows a security notice first; declining reverts the checkbox.
            if (!w.loading && now && mcpConfirm != null && !mcpConfirm.getAsBoolean()) {
                boolean prev = w.loading;
                w.loading = true;
                try {
                    mcpCheck.setSelected(false);
                } finally {
                    w.loading = prev;
                }
                return;
            }
            config.getSettings().setMcpSupport(now);
            w.apply(); // starts or stops the server
            refreshMcpStatus();
        });

        aiMasterCheck = new CheckBox(tr("settings.ai.masterEnable"));
        aiMasterCheck.selectedProperty().addListener((obs, was, now) -> {
            config.getSettings().setAiEnabled(now);
            w.apply();
            scheduleAiStatus(); // the AI Actions status said "Connected" after AI was turned off
            refreshAgentClientStatus();
        });

        agentCheck = new CheckBox(tr("settings.agent.enable"));
        agentCheck.selectedProperty().addListener((obs, was, now) -> {
            config.getSettings().setAgentSupport(now);
            w.apply();
            if (now && !w.loading && agentCoordinator != null) {
                agentCoordinator.showToolWindow(); // enabling the agent turns its tool window on too
            }
            refreshAgentClientStatus(); // the pills turn red/neutral with the switch
        });
        agentClientCombo = new ComboBox<>();
        AcpAgentRegistry.all().forEach(d -> agentClientCombo.getItems().add(d.id()));
        agentClientCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(String id) {
                return id == null ? "" : tr("settings.agent.client." + id);
            }

            @Override
            public String fromString(String str) {
                return str;
            }
        });
        agentClientCombo.valueProperty().addListener((obs, was, now) -> {
            if (!w.loading && now != null && agentCoordinator != null) {
                agentCoordinator.switchAgentClient(AcpAgentRegistry.from(now));
                w.apply(); // run the standard settings-applied hook for consistency with the other rows
            }
        });
        for (AgentClientUi a : agentClientUis()) {
            TextField field = new TextField();
            field.setPromptText(a.defaultCommand());
            w.commitOnEnterOrBlur(field, a.getCommand(), now -> {
                a.setCommand().accept(now);
                w.apply();
                if (agentCoordinator != null) {
                    agentCoordinator.invalidateDetection(); // command changed -> re-probe
                }
                refreshAgentClientStatus();
            });
            agentCommandFields.put(a.id(), field);
        }
        buildEditoraAgentControls();
        agentIncludeContextCheck = new CheckBox(tr("settings.agent.includeContext"));
        agentIncludeContextCheck.selectedProperty().addListener((obs, was, now) -> {
            config.getSettings().setAgentIncludeContext(now);
            w.apply();
        });

        aiCheck = new CheckBox(tr("settings.ai.enable"));
        aiCheck.selectedProperty().addListener((obs, was, now) -> {
            config.getSettings().setAiSupport(now);
            w.apply();
            scheduleAiStatus();
        });
        aiProviderCombo = new ComboBox<>();
        aiProviderCombo.getItems().addAll(AiProvider.ids());
        aiProviderCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(String id) {
                return id == null ? "" : tr("settings.ai.provider." + id);
            }

            @Override
            public String fromString(String s) {
                return s;
            }
        });
        aiProviderCombo.valueProperty().addListener((obs, was, now) -> {
            if (!w.loading && now != null) {
                if (was != null) {
                    // Text typed but not yet committed belongs to the provider it was typed for; the fields
                    // are about to be refilled with the new provider's values.
                    commitAiFieldsFor(AiProvider.from(was));
                }
                config.getSettings().setAiProvider(now);
                // Keys are per-provider: show the newly-selected provider's key (never carry one provider's
                // credential over to the other, which would send it to that provider's endpoint).
                syncAiProviderFields();
                w.apply();
                scheduleAiStatus();
            }
        });
        aiStatusDebounce.setOnFinished(e -> refreshAiStatus(false));
        aiEndpointField = new TextField();
        aiEndpointField.setPromptText(tr("settings.ai.endpointPrompt"));
        w.commitOnEnterOrBlur(
                aiEndpointField, () -> config.getSettings().getAiEndpointFor(selectedAiProvider()), now -> {
                    config.getSettings().setAiEndpointFor(selectedAiProvider(), now);
                    w.apply();
                    scheduleAiStatus();
                });
        aiModelField = new TextField();
        aiModelField.setPromptText("claude-opus-4-8");
        w.commitOnEnterOrBlur(aiModelField, () -> config.getSettings().getAiModelFor(selectedAiProvider()), now -> {
            config.getSettings().setAiModelFor(selectedAiProvider(), now);
            w.apply();
            scheduleAiStatus();
        });
        aiApiKeyField = new PasswordField();
        aiApiKeyField.setPromptText(tr("settings.ai.apiKeyPrompt"));
        w.commitOnEnterOrBlur(aiApiKeyField, () -> config.getSettings().getApiKeyFor(selectedAiProvider()), now -> {
            // Store under the currently-selected provider so each provider keeps its own key.
            config.getSettings().setApiKeyFor(selectedAiProvider(), now);
            w.apply();
            scheduleAiStatus();
            refreshKeyNoteAfterWrites();
        });
        aiInlineCheck = new CheckBox(tr("settings.ai.inline"));
        aiInlineCheck.selectedProperty().addListener((obs, was, now) -> {
            config.getSettings().setAiInlineCompletion(now);
            w.apply();
        });
        aiCompletionModelField = new TextField();
        aiCompletionModelField.setPromptText("claude-haiku-4-5");
        w.commitOnEnterOrBlur(
                aiCompletionModelField,
                () -> config.getSettings().getAiCompletionModelFor(selectedAiProvider()),
                now -> {
                    config.getSettings().setAiCompletionModelFor(selectedAiProvider(), now);
                    w.apply();
                });
    }

    /** Security-notice confirm shown before the MCP checkbox enables the server; null = no gate. */
    private java.util.function.@Nullable BooleanSupplier mcpConfirm;

    private CheckBox mcpCheck;
    /** The AI Agent page's ADE sessions card, which the ADE's View ▸ Settings… scrolls to (W4); null until built. */
    private javafx.scene.@Nullable Node adeCard;

    /** The ADE sessions card, once the AI Agent page is built. */
    javafx.scene.@Nullable Node adeCard() {
        return adeCard;
    }

    private CheckBox aiMasterCheck;
    private CheckBox agentCheck;
    private @Nullable AgentCoordinator agentCoordinator; // injected; backs the AI Agent page's detection status rows
    private ComboBox<String> agentClientCombo;
    private ComboBox<String> editoraProviderCombo;
    private TextField editoraEndpointField;
    private TextField editoraModelField;
    private PasswordField editoraKeyField;
    private javafx.scene.control.Spinner<Double> editoraCostCapSpinner;
    private final Map<String, TextField> agentCommandFields = new LinkedHashMap<>();
    private final Map<String, ToolStatusRow> agentStatusLabels = new LinkedHashMap<>();
    private CheckBox agentIncludeContextCheck;
    private CheckBox aiCheck;
    private TextField aiModelField;
    private TextField aiApiKeyField;
    private CheckBox aiInlineCheck;
    private TextField aiCompletionModelField;
    private ComboBox<String> aiProviderCombo;
    private TextField aiEndpointField;
    private @Nullable Label aiStatusLabel;
    /** Injected by MainController: runs a live connection check, delivering (ok, message) on the FX thread.
     *  (fresh, onResult): a fresh check, or the last one when it is recent (see AiCoordinator.checkConnection). */
    private java.util.function.@Nullable BiConsumer<Boolean, BiConsumer<Boolean, String>> aiConnectionProbe;
    /** Coalesces rapid field edits into a single connection check (~600 ms after the last keystroke). */
    private final PauseTransition aiStatusDebounce = new PauseTransition(Duration.millis(600));

    /** Wires the security-notice confirm shown before the MCP checkbox enables the server. */
    public void setMcpConfirm(BooleanSupplier confirm) {
        this.mcpConfirm = confirm;
    }

    VBox mcpPage() {
        VBox p = w.page(tr("settings.cat.mcp"), tr("settings.mcp.subtitle"));
        Card c = w.card(p, null);
        w.checkRow(
                c,
                Category.MCP,
                mcpCheck,
                tr("settings.mcp.hint"),
                "mcp model context protocol agent server enable ai claude llm loopback token endpoint");
        w.switchRow(
                c,
                Category.MCP,
                "mcpEditsNeedApproval",
                true,
                Settings::isMcpEditsNeedApproval,
                Settings::setMcpEditsNeedApproval,
                "mcp agent edits approve approval accept reject propose proposal diff review claude");
        w.switchRow(
                c,
                Category.MCP,
                "mcpCommandsNeedApproval",
                true,
                Settings::isMcpCommandsNeedApproval,
                Settings::setMcpCommandsNeedApproval,
                "mcp agent command commands execute run approve approval ask allow always claude");
        w.switchRow(
                c,
                Category.MCP,
                "claudeIdeTrial",
                true,
                Settings::isClaudeIdeTrial,
                Settings::setClaudeIdeTrial,
                "claude code ide connection lock file websocket diff at mention experimental vscode jetbrains");
        mcpStatusLabel = new Label();
        mcpStatusLabel.setWrapText(true);
        mcpCopyButton = new Button(tr("settings.mcp.copy"));
        mcpCopyButton.setOnAction(e -> {
            if (mcpActions != null) { // `editora mcp` finds the server by itself: worth copying while it is off too
                mcpActions.copyCommand().run();
            }
        });
        mcpCopyHttpButton = new Button(tr("settings.mcp.copyHttp"));
        mcpCopyHttpButton.setOnAction(e -> {
            if (mcpActions != null) { // enabled only while the server runs: the command names its port and token
                mcpActions.copyHttpCommand().run();
            }
        });
        mcpNewTokenButton = FocusCommands.press(new Button(tr("settings.mcp.newToken")), "mcp.newToken");
        mcpNewTokenButton.setOnAction(e -> {
            // Every agent set up with the current token is locked out: asked first.
            if (mcpActions != null && Confirm.ask(w.stage, newTokenQuestion())) {
                mcpActions.newToken().run();
            }
            refreshMcpStatus();
        });
        w.cardRow(
                c,
                Category.MCP,
                SettingsWindow.settingRow(
                        tr("settings.mcp.status"),
                        tr("settings.mcp.status.desc"),
                        UiZoom.spacing(
                                new VBox(
                                        mcpStatusLabel,
                                        UiZoom.spacing(
                                                new HBox(mcpCopyButton, mcpCopyHttpButton, mcpNewTokenButton), 8)),
                                6)),
                "mcp status running port endpoint url copy command token new rotate claude mcp add");
        refreshMcpStatus();
        return p;
    }

    /** The question before the MCP server's token is replaced: what stops working until it is set up again. Pure. */
    static Confirm.Question newTokenQuestion() {
        return new Confirm.Question(
                tr("settings.mcp.newToken.title"),
                null,
                tr("settings.mcp.newToken.confirm"),
                tr("confirm.action.replace"));
    }

    private @Nullable McpActions mcpActions;
    private @Nullable Label mcpStatusLabel;
    private @Nullable Button mcpCopyButton;
    private @Nullable Button mcpCopyHttpButton;
    private @Nullable Button mcpNewTokenButton;

    void setMcpActions(McpActions actions) {
        this.mcpActions = actions;
        refreshMcpStatus();
    }

    /** Running at which endpoint, or off; the connect command always, the HTTP command and New Token only while it runs. */
    private void refreshMcpStatus() {
        if (mcpStatusLabel == null || mcpCopyHttpButton == null || mcpNewTokenButton == null) { // built together
            return;
        }
        String endpoint = mcpActions == null ? "" : mcpActions.endpoint().get();
        boolean running = !endpoint.isEmpty();
        mcpStatusLabel.setText(
                running
                        ? tr("settings.mcp.running", endpoint)
                        : tr(config.getSettings().isMcpSupport() ? "status.mcp.notRunning" : "settings.mcp.off"));
        mcpCopyHttpButton.setDisable(!running);
        mcpNewTokenButton.setDisable(!running);
    }

    /**
     * The AI group's landing page: the master AI kill switch. Off by default; when off, the AI Agent and
     * AI Actions pages' own enable checkboxes are disabled (their settings still exist but have no effect
     * — see {@link AgentCoordinator#isEnabled()} / {@link AiCoordinator#isEnabled()}), mirroring the
     * autocomplete master/sub-toggle pattern. Deliberately doesn't touch the separate MCP Server page —
     * that lets an *external* agent drive Editora, not Editora calling out to AI.
     */
    VBox aiGeneralPage() {
        VBox p = w.page(tr("settings.cat.aiGeneral"), tr("settings.aiGeneral.subtitle"));
        Card mainCard = w.card(p, null);
        w.checkRow(
                mainCard,
                Category.AI_GENERAL,
                aiMasterCheck,
                null,
                "ai enable disable master switch agent actions all");
        Label hint = SettingsWindow.note(tr("settings.ai.masterHint"));
        hint.setWrapText(true);
        UiZoom.maxWidth(hint, 440);
        w.cardRow(mainCard, Category.AI_GENERAL, hint, "ai enable disable master switch agent actions all off default");
        return p;
    }

    private static final String RULE_KEYWORDS =
            "ai agent permission permissions always allow allowed rules approval approve revoke remove forget command"
                    + " prefix edits project";

    /** The "Always allow" rules on the AI Agent page; null until the page is built. */
    private @Nullable AgentRulesEditor agentRules;

    VBox agentPage() {
        VBox p = w.page(tr("settings.cat.agent"), tr("settings.agent.subtitle"));
        w.dependsOn(p, aiMasterCheck);
        Card mainCard = w.card(p, null);
        SettingsDependents.bind(aiMasterCheck.selectedProperty(), mainCard.box());
        w.checkRow(mainCard, Category.AGENT, agentCheck, null, "ai agent acp claude code chat enable assistant");
        // What the agent is comes first, under its switch; each client's own setup note sits on its card.
        w.cardRow(
                mainCard,
                Category.AGENT,
                wrappedNote("settings.agent.hint"),
                "ai agent acp install npm chat tool window");
        w.cardRow(
                mainCard,
                Category.AGENT,
                w.labeledRow(tr("settings.agent.client"), agentClientCombo),
                "ai agent acp active client switch gemini copilot codex qwen opencode claude");
        w.checkRow(
                mainCard,
                Category.AGENT,
                agentIncludeContextCheck,
                null,
                "ai agent acp context cursor line selection file attach prompt");
        CheckBox editoraTools = w.switchRow(
                mainCard,
                Category.AGENT,
                "agentEditoraTools",
                true,
                Settings::isAgentEditoraTools,
                Settings::setAgentEditoraTools,
                "ai agent acp mcp tools editora buffers diagnostics review comments edits");
        // Asked of the Claude Code CLI agent only: other ACP agents have no way to be given a system prompt.
        CheckBox prefer = w.switchRow(
                mainCard,
                Category.AGENT,
                "agentPreferEditoraTools",
                true,
                Settings::isAgentPreferEditoraTools,
                Settings::setAgentPreferEditoraTools,
                "ai agent claude code cli mcp tools editora prefer system prompt diagnostics lsp grep bash");
        prefer.disableProperty().bind(editoraTools.selectedProperty().not());
        w.switchRow(
                mainCard,
                Category.AGENT,
                "agentNotify",
                true,
                Settings::isAgentNotify,
                Settings::setAgentNotify,
                "ai agent chat notification notify desktop toast worktree window finished waiting permission");
        // The ADE window's sessions (docs/ade-sessions.md): when each kind of notice is posted, and auto-advance.
        Card ade = w.card(p, tr("settings.agent.ade.title"));
        String adeKeys = "ade agentic sessions window notification notify desktop toast ";
        w.choiceRow(
                ade,
                Category.AGENT,
                "adeNotifyNeedsYou",
                true,
                Settings.ADE_NOTIFY_CHOICES,
                Settings::getAdeNotifyNeedsYou,
                Settings::setAdeNotifyNeedsYou,
                adeKeys + "waiting needs you permission question answer");
        w.choiceRow(
                ade,
                Category.AGENT,
                "adeNotifyDone",
                true,
                Settings.ADE_NOTIFY_CHOICES,
                Settings::getAdeNotifyDone,
                Settings::setAdeNotifyDone,
                adeKeys + "done finished turn end");
        w.choiceRow(
                ade,
                Category.AGENT,
                "adeNotifyFailed",
                true,
                Settings.ADE_NOTIFY_CHOICES,
                Settings::getAdeNotifyFailed,
                Settings::setAdeNotifyFailed,
                adeKeys + "failed error turn");
        w.switchRow(
                ade,
                Category.AGENT,
                "adeAutoAdvance",
                true,
                Settings::isAdeAutoAdvance,
                Settings::setAdeAutoAdvance,
                "ade agentic sessions auto advance next waiting needs you answer permission focus move on");
        w.switchRow(
                ade,
                Category.AGENT,
                "adeKeepAwake",
                true,
                Settings::isAdeKeepAwake,
                Settings::setAdeKeepAwake,
                "ade agentic sessions keep awake sleep suspend power computer machine working turn");
        w.switchRow(
                ade,
                Category.AGENT,
                "adeAlwaysExpandWork",
                true,
                Settings::isAdeAlwaysExpandWork,
                Settings::setAdeAlwaysExpandWork,
                "ade agentic sessions transcript turn work steps tools expand open fold collapse always show");
        w.switchRow(
                ade,
                Category.AGENT,
                "adeReduceMotion",
                true,
                Settings::isAdeReduceMotion,
                Settings::setAdeReduceMotion,
                "ade agentic sessions reduce reduced motion animation animations pulse flash fade accessibility calm");
        w.switchRow(
                ade,
                Category.AGENT,
                "adeTrayIcon",
                true,
                Settings::isAdeTrayIcon,
                Settings::setAdeTrayIcon,
                "ade agentic sessions tray system tray menu bar status icon notification area waiting working");
        trayTestRow(ade);
        w.switchRow(
                ade,
                Category.AGENT,
                "adeCloseToTray",
                true,
                Settings::isAdeCloseToTray,
                Settings::setAdeCloseToTray,
                "ade agentic sessions close to tray minimize hide background keep running window quit");
        startAtLoginRow(ade);
        w.switchRow(
                ade,
                Category.AGENT,
                "adeStartInTray",
                true,
                Settings::isAdeStartInTray,
                (s, v) -> {
                    if (s.isAdeStartInTray() != v) { // a sync shows the stored value: nothing to write then
                        s.setAdeStartInTray(v);
                        loginEntryFollows(v);
                    }
                },
                "ade agentic sessions start login startup boot tray minimized hidden background icon");
        // P12: the window's spacing and the transcript's reading column (docs/ade-ui-design.md, "Density and reading
        // width").
        w.choiceRow(
                ade,
                Category.AGENT,
                "adeDensity",
                true,
                Settings.ADE_DENSITY_CHOICES,
                Settings::getAdeDensity,
                Settings::setAdeDensity,
                adeKeys + "density compact comfortable dense tight spacing padding rows sidebar transcript");
        w.choiceRow(
                ade,
                Category.AGENT,
                "adeReadingWidth",
                true,
                Settings.ADE_READING_WIDTH_CHOICES,
                Settings::getAdeReadingWidth,
                Settings::setAdeReadingWidth,
                adeKeys + "reading width column narrow normal wide full transcript answer measure line length");
        w.choiceRow(
                ade,
                Category.AGENT,
                "adeEnterDuringTurn",
                true,
                Settings.ADE_ENTER_CHOICES,
                Settings::getAdeEnterDuringTurn,
                Settings::setAdeEnterDuringTurn,
                adeKeys + "enter send queue steer during turn running claude code interrupt correct");
        // A new session's worktree branch: agent/ by default, any Git ref prefix, none too (G14).
        w.textRow(
                ade,
                Category.AGENT,
                "adeBranchPrefix",
                tr("settings.adeBranchPrefix.prompt"),
                Settings::getAdeBranchPrefix,
                Settings::setAdeBranchPrefix,
                SettingCommands::branchPrefixProblem,
                "ade agentic sessions worktree branch prefix name agent git");
        w.switchRow(
                ade,
                Category.AGENT,
                "adeArchiveOnMerge",
                true,
                Settings::isAdeArchiveOnMerge,
                Settings::setAdeArchiveOnMerge,
                "ade agentic sessions archive auto pull request merge merged pr");
        this.adeCard = ade.box();
        // Auto-fix (docs/ade-autofix.md): what wakes a watched chat, its caps, and its notices.
        Card fix = w.card(p, tr("settings.agent.autofix.title"));
        String fixKeys = "ade auto-fix autofix pull request pr checks ci ";
        w.intRow(
                fix,
                Category.AGENT,
                "adeAutofixPerHour",
                1,
                10,
                1,
                Settings::getAdeAutofixPerHour,
                Settings::setAdeAutofixPerHour,
                fixKeys + "turns per hour cap limit pause");
        w.intRow(
                fix,
                Category.AGENT,
                "adeAutofixStopAfter",
                2,
                10,
                1,
                Settings::getAdeAutofixStopAfter,
                Settings::setAdeAutofixStopAfter,
                fixKeys + "stop after same failure heads pushed");
        w.switchRow(
                fix,
                Category.AGENT,
                "adeAutofixConflicts",
                true,
                Settings::isAdeAutofixConflicts,
                Settings::setAdeAutofixConflicts,
                fixKeys + "merge conflict base");
        w.choiceRow(
                fix,
                Category.AGENT,
                "adeAutofixComments",
                true,
                Settings.ADE_AUTOFIX_COMMENT_CHOICES,
                Settings::getAdeAutofixComments,
                Settings::setAdeAutofixComments,
                fixKeys + "review comments write access apps bots");
        w.textRow(
                fix,
                Category.AGENT,
                "adeAutofixIgnoredChecks",
                tr("settings.adeAutofixIgnoredChecks.prompt"),
                Settings::getAdeAutofixIgnoredChecks,
                Settings::setAdeAutofixIgnoredChecks,
                fixKeys + "ignore ignored checks glob names");
        w.switchRow(
                fix,
                Category.AGENT,
                "adeAutofixNewPrs",
                true,
                Settings::isAdeAutofixNewPrs,
                Settings::setAdeAutofixNewPrs,
                fixKeys + "new pull requests open adopt default on");
        w.choiceRow(
                fix,
                Category.AGENT,
                "adeNotifyAutofix",
                true,
                Settings.ADE_NOTIFY_CHOICES,
                Settings::getAdeNotifyAutofix,
                Settings::setAdeNotifyAutofix,
                fixKeys + "notification notify desktop pushed paused stopped held");
        w.choiceRow(
                fix,
                Category.AGENT,
                "adeNotifyAutofixStarted",
                true,
                Settings.ADE_NOTIFY_CHOICES,
                Settings::getAdeNotifyAutofixStarted,
                Settings::setAdeNotifyAutofixStarted,
                fixKeys + "notification notify desktop started fixing turn");
        // What the agent may do unasked in a project: the "Always allow in this project" answers, to take back.
        Card rules = w.card(p, tr("settings.agent.rules.title"));
        agentRules = new AgentRulesEditor(config::getSettings, w::apply);
        w.cardRow(rules, Category.AGENT, wrappedNote("settings.agent.rules.hint"), RULE_KEYWORDS);
        w.cardRow(rules, Category.AGENT, agentRules, RULE_KEYWORDS);
        Card editora = w.card(p, tr("settings.agent.editora.title"));
        SettingsDependents.bind(aiMasterCheck.selectedProperty(), editora.box());
        String keys = "ai agent editora harness model provider deepseek openrouter lm studio ";
        w.cardRow(editora, Category.AGENT, wrappedNote("settings.agent.editora.hint"), keys + "built in cheap");
        w.cardRow(
                editora,
                Category.AGENT,
                w.labeledRow(tr("settings.agent.editora.provider"), editoraProviderCombo),
                keys + "provider");
        w.cardRow(
                editora,
                Category.AGENT,
                w.labeledRow(tr("settings.agent.editora.endpoint"), editoraEndpointField),
                keys + "endpoint url server");
        w.cardRow(
                editora,
                Category.AGENT,
                w.labeledRow(tr("settings.agent.editora.model"), editoraModelField),
                keys + "model");
        w.cardRow(
                editora,
                Category.AGENT,
                w.labeledRow(tr("settings.agent.editora.apiKey"), editoraKeyField),
                keys + "api key token secret");
        w.cardRow(
                editora,
                Category.AGENT,
                w.labeledRow(tr("settings.agent.editora.costCap"), editoraCostCapSpinner),
                keys + "cost cap budget spend limit dollars money");
        // One (untitled) card per agent client, mirroring the Language Servers page: the command row
        // names the client, so a title would just repeat it in every locale.
        for (AgentClientUi a : agentClientUis()) {
            Card c = w.card(p, null);
            SettingsDependents.bind(aiMasterCheck.selectedProperty(), c.box());
            // The card of the client the combo picked says so.
            Label active = new Label(tr("settings.agent.active"));
            active.getStyleClass().addAll("settings-git-status", "settings-git-found");
            active.visibleProperty().bind(agentClientCombo.valueProperty().isEqualTo(a.id()));
            active.managedProperty().bind(active.visibleProperty());
            ToolStatusRow status = new ToolStatusRow(agentToolName(a)).lead(active);
            agentStatusLabels.put(a.id(), status);
            String title = tr(a.commandLabelKey());
            w.toolRows(c, Category.AGENT, title, null, agentCommandFields.get(a.id()), null, status, a.keywords());
            String setup = switch (a.id()) {
                case "claude" -> "settings.agent.claudeHint";
                case "codex" -> "settings.agent.codexHint";
                case "lmstudio" -> "settings.agent.lmstudioHint";
                case "claude-cli" -> "settings.agent.claudeCliHint";
                default -> null;
            };
            if (setup != null) {
                w.cardRow(c, Category.AGENT, wrappedNote(setup), a.keywords() + " install login setup local model");
            }
        }
        return p;
    }

    /** The Editora Agent's own settings: provider, endpoint, model, key and cost cap (never AI Actions'). */
    private void buildEditoraAgentControls() {
        editoraProviderCombo = new ComboBox<>();
        com.editora.ai.AgentProviders.all()
                .forEach(p -> editoraProviderCombo.getItems().add(p.id()));
        editoraProviderCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(String id) {
                return id == null ? "" : agentProviderLabel(id);
            }

            @Override
            public String fromString(String str) {
                return str;
            }
        });
        editoraProviderCombo.valueProperty().addListener((obs, was, now) -> {
            if (!w.loading && now != null) {
                config.getSettings().setAgentProvider(now);
                w.apply();
                // Each provider has its own key: show the one of the provider just chosen.
                boolean previous = w.loading;
                w.loading = true;
                try {
                    editoraKeyField.setText(config.getSettings().getAgentApiKey(now));
                } finally {
                    w.loading = previous;
                }
            }
            syncEditoraPrompts();
        });
        editoraEndpointField = new TextField();
        w.commitOnEnterOrBlur(editoraEndpointField, () -> config.getSettings().getAgentEndpoint(), now -> {
            config.getSettings().setAgentEndpoint(now.strip());
            w.apply();
        });
        editoraModelField = new TextField();
        w.commitOnEnterOrBlur(editoraModelField, () -> config.getSettings().getAgentModel(), now -> {
            config.getSettings().setAgentModel(now.strip());
            w.apply();
        });
        editoraKeyField = new PasswordField();
        editoraKeyField.setPromptText(tr("settings.ai.apiKeyPrompt"));
        w.commitOnEnterOrBlur(editoraKeyField, () -> config.getSettings().getAgentApiKey(), now -> {
            config.getSettings().setAgentApiKey(now.strip());
            w.apply();
            refreshKeyNoteAfterWrites();
        });
        // Dollars, in quarter steps; 0 = no cap. Typed text that is not an amount leaves the cap as it was.
        var factory = new javafx.scene.control.SpinnerValueFactory.DoubleSpinnerValueFactory(0, 1_000, 0.50, 0.25);
        factory.setConverter(new StringConverter<>() {
            @Override
            public String toString(Double value) {
                return value == null ? "" : String.format(java.util.Locale.ROOT, "%.2f", value);
            }

            @Override
            public Double fromString(String text) {
                Double parsed = parseCostCap(text);
                return parsed == null || parsed > 1_000 ? factory.getValue() : parsed;
            }
        });
        editoraCostCapSpinner = new javafx.scene.control.Spinner<>(factory);
        editoraCostCapSpinner.setEditable(true);
        editoraCostCapSpinner.setAccessibleText(tr("settings.agent.editora.costCap"));
        UiZoom.prefWidth(editoraCostCapSpinner, 110);
        editoraCostCapSpinner.valueProperty().addListener((obs, was, now) -> {
            if (!w.loading && now != null) {
                config.getSettings().setAgentCostCapUsd(now);
                w.apply();
            }
        });
    }

    /** An Editora Agent provider's name as lists show it: product names as they are, "Custom" translated. */
    static String agentProviderLabel(String id) {
        return id.equals(com.editora.ai.AgentProviders.CUSTOM.id())
                ? tr("settings.agent.editora.provider.custom")
                : com.editora.ai.AgentProviders.from(id).name();
    }

    /** "0.5", "$1", " 2.00 " → the amount; blank → 0 (no cap); anything else (or negative) → null. Pure. */
    static @Nullable Double parseCostCap(String text) {
        String t = text == null ? "" : text.strip().replace("$", "").replace(',', '.');
        if (t.isEmpty()) {
            return 0.0;
        }
        try {
            double v = Double.parseDouble(t);
            return Double.isFinite(v) && v >= 0 ? v : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** The endpoint and model fields show the chosen provider's defaults as their prompts. */
    private void syncEditoraPrompts() {
        var provider = com.editora.ai.AgentProviders.from(editoraProviderCombo.getValue());
        editoraEndpointField.setPromptText(
                provider.endpoint().isEmpty() ? tr("settings.ai.endpointPrompt") : provider.endpoint());
        editoraModelField.setPromptText(provider.defaultModel());
    }

    /** A grey note row of {@code key}'s text, wrapped to the kit's description width. */
    private static Label wrappedNote(String key) {
        Label l = SettingsWindow.note(tr(key));
        l.setWrapText(true);
        UiZoom.maxWidth(l, 440);
        return l;
    }

    /** Injected by MainController: backs the AI Agent page's per-client PATH-detection rows + the active-
     *  client combo (which routes through the coordinator's single switch path). */
    void setAgentCoordinator(AgentCoordinator coordinator) {
        this.agentCoordinator = coordinator;
    }

    /** A per-agent-client Settings row (data-driven; mirrors LspServerUi but with no enable flag — exactly
     *  one ACP agent is active at a time, chosen by the combo, not per-client toggles). */
    private record AgentClientUi(
            String id,
            String displayName,
            String defaultCommand,
            String commandLabelKey,
            String keywords,
            Consumer<String> setCommand,
            Supplier<String> getCommand) {}

    private List<AgentClientUi> agentClientUis() {
        Settings s = config.getSettings();
        return List.of(
                new AgentClientUi(
                        "claude",
                        "Claude Code",
                        AcpAgentRegistry.defaultCommandFor("claude"),
                        "settings.agent.command.claude",
                        "agent claude code acp command executable path",
                        s::setAgentCommand,
                        s::getAgentCommand),
                new AgentClientUi(
                        "claude-cli",
                        "Claude Code CLI",
                        AcpAgentRegistry.defaultCommandFor("claude-cli"),
                        "settings.agent.command.claude-cli",
                        "agent claude code cli subscription plan pro max login program executable path",
                        s::setClaudeCliAgentCommand,
                        s::getClaudeCliAgentCommand),
                new AgentClientUi(
                        "gemini",
                        "Gemini CLI",
                        AcpAgentRegistry.defaultCommandFor("gemini"),
                        "settings.agent.command.gemini",
                        "agent gemini cli google acp command executable path",
                        s::setGeminiAgentCommand,
                        s::getGeminiAgentCommand),
                new AgentClientUi(
                        "copilot",
                        "GitHub Copilot CLI",
                        AcpAgentRegistry.defaultCommandFor("copilot"),
                        "settings.agent.command.copilot",
                        "agent copilot github cli acp command executable path",
                        s::setCopilotAgentCommand,
                        s::getCopilotAgentCommand),
                new AgentClientUi(
                        "codex",
                        "Codex CLI",
                        AcpAgentRegistry.defaultCommandFor("codex"),
                        "settings.agent.command.codex",
                        "agent codex openai cli acp command executable path",
                        s::setCodexAgentCommand,
                        s::getCodexAgentCommand),
                new AgentClientUi(
                        "qwen",
                        "Qwen Code",
                        AcpAgentRegistry.defaultCommandFor("qwen"),
                        "settings.agent.command.qwen",
                        "agent qwen code alibaba cli acp command executable path",
                        s::setQwenAgentCommand,
                        s::getQwenAgentCommand),
                new AgentClientUi(
                        "opencode",
                        "OpenCode",
                        AcpAgentRegistry.defaultCommandFor("opencode"),
                        "settings.agent.command.opencode",
                        "agent opencode sst cli acp command executable path",
                        s::setOpencodeAgentCommand,
                        s::getOpencodeAgentCommand),
                new AgentClientUi(
                        "lmstudio",
                        "LM Studio / Bionic (OpenCode)",
                        AcpAgentRegistry.defaultCommandFor("lmstudio"),
                        "settings.agent.command.lmstudio",
                        "agent lm studio bionic local opencode acp command executable path",
                        s::setLmstudioAgentCommand,
                        s::getLmstudioAgentCommand));
    }

    /** Re-probes each ACP agent client's PATH availability (mirrors {@link SettingsLspPage#refreshLspStatus()}). */
    void refreshAgentClientStatus() {
        if (agentCoordinator == null || agentStatusLabels.isEmpty()) {
            return;
        }
        for (AgentClientUi a : agentClientUis()) {
            ToolStatusRow status = agentStatusLabels.get(a.id());
            if (status == null) {
                continue;
            }
            List<String> argv = agentArgv(a);
            status.tool(agentToolName(a));
            status.checking();
            agentCoordinator.detect(
                    a.id(),
                    found -> status.show(
                            found,
                            found ? ToolStatusRow.pathOf(argv) : "",
                            aiMasterCheck.isSelected() && agentCheck.isSelected()));
        }
    }

    private static List<String> agentArgv(AgentClientUi a) {
        return AcpAgentRegistry.commandFor(a.id(), Map.of(a.id(), a.getCommand().get()));
    }

    /** The program an agent client runs (claude-agent-acp, gemini, codex-acp, …), as its pill names it. */
    private static String agentToolName(AgentClientUi a) {
        return ToolStatusRow.toolName(agentArgv(a), a.id());
    }

    /** Injected by MainController: runs a live AI connection check (green/red status on the AI page). */
    public void setAiConnectionProbe(BiConsumer<Boolean, BiConsumer<Boolean, String>> probe) {
        this.aiConnectionProbe = probe;
    }

    /** Debounced connection re-check after a field edit (avoids a network call per keystroke). */
    private void scheduleAiStatus() {
        if (!w.loading) {
            aiStatusDebounce.playFromStart();
        }
    }

    /**
     * Checks the connection for the AI Actions page — only while that page is on screen, so opening Settings
     * sends no request. Unless {@code fresh} (Test connection) a recent result for the same configuration is
     * shown without a request. "Checking…" shows until the result lands.
     */
    private void refreshAiStatus(boolean fresh) {
        if (aiStatusLabel == null || aiConnectionProbe == null || aiStatusLabel.getScene() == null) {
            return;
        }
        aiStatusLabel.getStyleClass().setAll("settings-git-status");
        aiStatusLabel.setText(tr("settings.ai.checking"));
        aiConnectionProbe.accept(fresh, this::syncAiStatus);
    }

    /** Colors the AI status label green/red (the Git/Mermaid/LSP idiom): connected vs the error message. */
    private void syncAiStatus(boolean ok, String message) {
        if (aiStatusLabel == null) {
            return;
        }
        aiStatusLabel
                .getStyleClass()
                .setAll(
                        "settings-git-status",
                        SettingsWindow.pillClass(ok, aiMasterCheck.isSelected() && aiCheck.isSelected()));
        aiStatusLabel.setText(ok ? tr("settings.ai.connected") : tr("settings.ai.connectFailed", message));
    }

    private AiProvider selectedAiProvider() {
        return AiProvider.from(config.getSettings().getAiProvider());
    }

    /** Stores what the four per-provider fields show under {@code provider} (the caller saves and applies). */
    private void commitAiFieldsFor(AiProvider provider) {
        Settings settings = config.getSettings();
        if (provider == AiProvider.AGENT) {
            return; // read-only here: the Editora Agent card owns these
        }
        if (!provider.ownsLogin()) { // disabled for Codex and the Claude Code CLI, which own their logins
            settings.setAiEndpointFor(provider, aiEndpointField.getText());
            settings.setApiKeyFor(provider, aiApiKeyField.getText());
            settings.setAiCompletionModelFor(provider, aiCompletionModelField.getText());
        }
        settings.setAiModelFor(provider, aiModelField.getText());
    }

    /** Reload together: switching providers must not write the previous provider's fields back. */
    private void syncAiProviderFields() {
        boolean previous = w.loading;
        w.loading = true;
        try {
            var provider = selectedAiProvider();
            var settings = config.getSettings();
            aiModelField.setText(settings.getAiModelFor(provider));
            aiCompletionModelField.setText(settings.getAiCompletionModelFor(provider));
            aiEndpointField.setText(settings.getAiEndpointFor(provider));
            aiApiKeyField.setText(
                    provider == AiProvider.AGENT ? settings.getAgentApiKey() : settings.getApiKeyFor(provider));
            if (aiKeyNote != null) {
                aiKeyNote.setText(apiKeyNote(settings));
            }
        } finally {
            w.loading = previous;
        }
        updateAiProviderControls();
    }

    /**
     * The vault writes its store on its own thread (never the FX thread, SET-13): once it has, the note says where
     * the key went, which a keychain or a file that refused has changed.
     */
    private void refreshKeyNoteAfterWrites() {
        ApiKeyVault vault = config.getSettings().apiKeyVault();
        if (vault == null || aiKeyNote == null) {
            return;
        }
        CompletableFuture.runAsync(vault::awaitWrites, BlockingTasks.named("api-key-note"))
                .thenRunAsync(
                        () -> {
                            if (aiKeyNote != null) {
                                aiKeyNote.setText(apiKeyNote(config.getSettings()));
                            }
                        },
                        Platform::runLater);
    }

    /** Shown while AI Actions use the Editora Agent's provider: where those settings are. */
    private @Nullable Node aiAgentNote;
    /** Shown only when the provider is the Claude Code CLI: how it signs in and what it costs. */
    private @Nullable Node aiClaudeCliNote;
    /** Shown only when the provider is Codex: how it signs in. */
    private @Nullable Node aiCodexNote;
    /** Shown only for the OpenAI-compatible providers: how to point them at LM Studio, Bionic or another server. */
    private @Nullable Node aiLocalServerNote;

    /** The rows only an HTTP provider uses, hidden for a provider that signs in on its own (Codex, the CLI). */
    private @Nullable Node aiEndpointRow;

    private @Nullable Node aiApiKeyRow;
    private @Nullable Node aiCompletionModelRow;
    private @Nullable Node aiInlineNote;

    /** Adds {@code node} as a row of {@code card} that {@link #showProviderRow} can hide. */
    private Node providerRow(Card card, Node node, String keywords) {
        w.cardRow(card, Category.AI, node, keywords);
        return node;
    }

    /** A wrapped note row of {@code card} that {@link #showProviderRow} can hide. */
    private Node providerNote(Card card, String key, String keywords) {
        Label note = SettingsWindow.note(tr(key));
        note.setWrapText(true);
        UiZoom.maxWidth(note, 440);
        return providerRow(card, note, keywords);
    }

    /**
     * Shows or hides a provider row added by {@link #providerRow}. The row's own node goes, and the padded wrapper the
     * card put around it (which the Settings search shows and hides) loses its padding, so no empty gap is left.
     */
    static void showProviderRow(@Nullable Node row, boolean shown) {
        if (row == null) {
            return;
        }
        row.setVisible(shown);
        row.setManaged(shown);
        if (row.getParent() instanceof Region wrapper && wrapper.getStyleClass().contains("settings-row")) {
            wrapper.setStyle(shown ? "" : "-fx-padding: 0;");
        }
    }

    /** Says where the API keys are stored: the system keychain, the encrypted file, or this session only. */
    private @Nullable Label aiKeyNote;

    static String apiKeyNote(Settings settings) {
        ApiKeyVault vault = settings.apiKeyVault();
        String file = vault == null ? "" : vault.filePath().toString();
        String where = switch (settings.apiKeyStorage()) {
            case KEYCHAIN -> tr("settings.ai.apiKeyInKeychain", settings.apiKeyStoreName());
            case KEYCHAIN_UNREACHABLE -> tr("settings.ai.apiKeyKeychainUnreachable", file);
            case ENCRYPTED_FILE -> tr("settings.ai.apiKeyInEncryptedFile", file);
            case SESSION_ONLY ->
                tr(
                        "settings.ai.apiKeySessionOnly",
                        vault == null || vault.failure().isBlank() ? "-" : vault.failure());
        };
        if (vault == null) {
            return where;
        }
        return switch (vault.problem()) {
            case NONE -> where;
            case FILE_UNREADABLE -> where + " " + tr("settings.ai.apiKeyFileUnreadable", vault.problemDetail());
            case FILE_SET_ASIDE -> where + " " + tr("settings.ai.apiKeyFileSetAside", vault.problemDetail());
        };
    }

    /** Codex and the Claude Code CLI own their login/transport; inline completion remains for HTTP providers. */
    private void updateAiProviderControls() {
        var provider = AiProvider.from(aiProviderCombo.getValue());
        boolean codex = provider.ownsLogin();
        boolean agent = provider == AiProvider.AGENT;
        boolean anthropic = provider == AiProvider.ANTHROPIC;
        // The Editora Agent's values are shown, not edited, here: its card on the AI Agent page owns them.
        aiEndpointField.setDisable(codex || agent);
        aiApiKeyField.setDisable(codex || agent);
        aiModelField.setDisable(agent);
        aiInlineCheck.setDisable(codex);
        aiCompletionModelField.setDisable(codex || agent);
        showProviderRow(aiAgentNote, agent);
        showProviderRow(aiClaudeCliNote, provider == AiProvider.CLAUDE_CLI);
        showProviderRow(aiCodexNote, provider == AiProvider.CODEX);
        showProviderRow(aiLocalServerNote, provider == AiProvider.LMSTUDIO || provider == AiProvider.OPENAI);
        showProviderRow(aiEndpointRow, !codex);
        showProviderRow(aiApiKeyRow, !codex);
        showProviderRow(aiKeyNote, !codex);
        showProviderRow(aiCompletionModelRow, !codex);
        showProviderRow(aiInlineNote, !codex);
        aiModelField.setPromptText(
                anthropic
                        ? AiCoordinator.DEFAULT_MODEL
                        : tr(codex ? "settings.ai.modelDefault" : "settings.ai.localModelPrompt"));
        aiCompletionModelField.setPromptText(
                anthropic
                        ? AiCoordinator.DEFAULT_COMPLETION_MODEL
                        : tr(
                                provider == AiProvider.LMSTUDIO
                                        ? "settings.ai.lmstudioCompletionPrompt"
                                        : codex ? "settings.ai.modelDefault" : "settings.ai.localModelPrompt"));
        aiApiKeyField.setPromptText(tr(anthropic ? "settings.ai.apiKeyPrompt" : "settings.ai.localApiKeyPrompt"));
        aiEndpointField.setPromptText(provider.defaultEndpoint());
    }

    VBox aiPage() {
        VBox p = w.page(tr("settings.cat.ai"), tr("settings.ai.subtitle"));
        w.dependsOn(p, aiMasterCheck);
        Card mainCard = w.card(p, null);
        SettingsDependents.bind(aiMasterCheck.selectedProperty(), mainCard.box());
        // A switch row like every other page's enable toggle; what it turns on stays in the (i) tooltip.
        HBox aiEnable = UiZoom.spacing(
                new HBox(SettingsWindow.infoIcon(tr("settings.ai.actionsTooltip")), SettingsWindow.switchFor(aiCheck)),
                8);
        aiEnable.setAlignment(Pos.CENTER_RIGHT);
        w.cardRow(
                mainCard,
                Category.AI,
                SettingsWindow.settingRow(aiCheck.getText(), null, aiEnable),
                "ai actions anthropic claude commit message explain rewrite enable");
        aiStatusLabel = new Label(tr("settings.ai.statusUnknown"));
        aiStatusLabel.getStyleClass().add("settings-git-status");
        aiStatusLabel.setWrapText(true);
        UiZoom.maxWidth(aiStatusLabel, 440);
        // The page's own check: its answer goes on the page (ai.testConnection's goes to the status line).
        Button test = FocusCommands.press(new Button(tr("settings.ai.testConnection")), "settings.testAiConnection");
        test.setOnAction(e -> refreshAiStatus(true));
        SettingsWindow.keepWidth(test);
        HBox status = UiZoom.spacing(new HBox(aiStatusLabel, test), 8);
        status.setAlignment(Pos.CENTER_LEFT);
        w.cardRow(mainCard, Category.AI, status, "ai connection status test green red working reachable");
        p.parentProperty().addListener((o, was, now) -> Platform.runLater(() -> refreshAiStatus(false)));
        w.cardRow(
                mainCard,
                Category.AI,
                w.labeledRow(tr("settings.ai.provider"), aiProviderCombo),
                "ai provider anthropic openai local lm studio bionic ollama vllm");
        // The selected provider's own hint right under its row; the rows it does not use are hidden (AI-13).
        aiAgentNote = providerNote(
                mainCard, "settings.ai.agentHint", "ai editora agent deepseek openrouter shared provider key model");
        aiClaudeCliNote = providerNote(
                mainCard,
                "settings.ai.claudeCliHint",
                "ai claude code cli login subscription plan pro max sign in setup");
        aiCodexNote = providerNote(mainCard, "settings.ai.codexHint", "ai codex login acp agent subscription setup");
        aiEndpointRow = providerRow(
                mainCard,
                w.labeledRow(tr("settings.ai.endpoint"), aiEndpointField),
                "ai endpoint url local server lm studio ollama port");
        aiLocalServerNote =
                providerNote(mainCard, "settings.ai.providerNote", "ai provider local lm studio no api key endpoint");
        w.cardRow(
                mainCard,
                Category.AI,
                w.labeledRow(tr("settings.ai.model"), aiModelField),
                "ai model anthropic claude opus id");
        aiApiKeyRow = providerRow(
                mainCard,
                w.labeledRow(tr("settings.ai.apiKey"), aiApiKeyField),
                "ai api key anthropic token credential");
        aiKeyNote = SettingsWindow.note(apiKeyNote(config.getSettings()));
        aiKeyNote.setWrapText(true);
        UiZoom.maxWidth(aiKeyNote, 440);
        providerRow(mainCard, aiKeyNote, "ai api key keychain credential manager environment variable plain text");
        w.checkRow(
                mainCard,
                Category.AI,
                aiInlineCheck,
                null,
                "ai inline ghost completion suggestion copilot autocomplete");
        aiCompletionModelRow = providerRow(
                mainCard,
                w.labeledRow(tr("settings.ai.completionModel"), aiCompletionModelField),
                "ai inline completion model haiku fast latency");
        aiInlineNote = providerNote(mainCard, "settings.ai.inlineHint", "ai inline ghost completion tab accept cost");
        updateAiProviderControls();
        Label hint = SettingsWindow.note(tr("settings.ai.hint"));
        hint.setWrapText(true);
        UiZoom.maxWidth(hint, 440);
        w.cardRow(mainCard, Category.AI, hint, "ai commit message explain rewrite selection anthropic streaming");
        return p;
    }

    void load(Settings settings) {
        mcpCheck.setSelected(settings.isMcpSupport());
        refreshMcpStatus();
        aiMasterCheck.setSelected(settings.isAiEnabled());
        agentCheck.setSelected(settings.isAgentSupport());
        agentClientCombo.setValue(
                AcpAgentRegistry.from(settings.getAgentClient()).id());
        for (AgentClientUi a : agentClientUis()) {
            TextField field = agentCommandFields.get(a.id());
            if (field != null) {
                field.setText(a.getCommand().get());
            }
        }
        if (agentCoordinator != null) {
            agentCoordinator.invalidateDetection(); // an agent installed meanwhile is found
        }
        refreshAgentClientStatus();
        agentIncludeContextCheck.setSelected(settings.isAgentIncludeContext());
        if (agentRules != null) {
            agentRules.sync(); // a request answered "Always" since the page was built
        }
        editoraProviderCombo.setValue(
                com.editora.ai.AgentProviders.from(settings.getAgentProvider()).id());
        syncEditoraPrompts();
        editoraEndpointField.setText(settings.getAgentEndpoint());
        editoraModelField.setText(settings.getAgentModel());
        editoraKeyField.setText(settings.getAgentApiKey());
        editoraCostCapSpinner.getValueFactory().setValue(settings.getAgentCostCapUsd());
        aiCheck.setSelected(settings.isAiSupport());
        aiInlineCheck.setSelected(settings.isAiInlineCompletion());
        aiProviderCombo.setValue(AiProvider.from(settings.getAiProvider()).id());
        syncAiProviderFields();
        Platform.runLater(() -> refreshAiStatus(false)); // only if the AI page is shown
    }

    void syncMcpCheck() {
        boolean prev = w.loading;
        w.loading = true;
        try {
            mcpCheck.setSelected(config.getSettings().isMcpSupport());
        } finally {
            w.loading = prev;
        }
        refreshMcpStatus();
    }

    void syncAgentCheck() {
        boolean prev = w.loading;
        w.loading = true;
        try {
            agentCheck.setSelected(config.getSettings().isAgentSupport());
            agentClientCombo.setValue(
                    AcpAgentRegistry.from(config.getSettings().getAgentClient()).id());
        } finally {
            w.loading = prev;
        }
    }

    void syncAiCheck() {
        boolean prev = w.loading;
        w.loading = true;
        try {
            aiCheck.setSelected(config.getSettings().isAiSupport());
            aiInlineCheck.setSelected(config.getSettings().isAiInlineCompletion());
            aiProviderCombo.setValue(
                    AiProvider.from(config.getSettings().getAiProvider()).id());
            syncAiProviderFields();
        } finally {
            w.loading = prev;
        }
    }

    /**
     * "Start the ADE when you log in" (docs/ade-tray.md, "Start at login"; Pauta TRAY-06): the switch shows the OS's
     * own entry, read off the FX thread whenever the page is shown again, so an entry turned off in the desktop's own
     * startup list shows off here; turning it on or off writes or removes that entry. A run from source has nothing to
     * start, and says so (TRAY-07).
     */
    private void startAtLoginRow(Card card) {
        CheckBox check = new CheckBox(tr("settings.adeStartAtLogin"));
        check.setDisable(true); // until the entry is read
        Label note = SettingsWindow.note("");
        note.setManaged(false);
        note.setVisible(false);
        HBox box = UiZoom.spacing(new HBox(note, SettingsWindow.switchFor(check)), 8);
        box.setAlignment(Pos.CENTER_RIGHT);
        loginCheck = check;
        loginNote = note;
        w.controlRow(
                card,
                Category.AGENT,
                tr("settings.adeStartAtLogin"),
                tr("settings.adeStartAtLogin.desc"),
                box,
                "ade agentic sessions start at login startup log in boot autostart launch agent run tray");
        check.selectedProperty().addListener((o, was, now) -> {
            if (showingLogin) {
                return;
            }
            boolean minimized = config.getSettings().isAdeStartInTray();
            check.setDisable(true);
            CompletableFuture.supplyAsync(() -> autostart.get().set(now, minimized), BlockingTasks.named("autostart"))
                    .thenAccept(result -> Platform.runLater(() -> showLogin(result, false)));
        });
        w.settingSyncs.add(st -> readLogin(false));
    }

    /** Reads the entry off the FX thread and shows it; {@code keepNote} keeps a failure's note beside it. */
    private void readLogin(boolean keepNote) {
        CompletableFuture.supplyAsync(() -> autostart.get().state(), BlockingTasks.named("autostart"))
                .thenAccept(result -> Platform.runLater(() -> showLogin(result, keepNote)));
    }

    /** The "start it behind the tray icon" switch changed: an entry that is on is written again with it. */
    private void loginEntryFollows(boolean minimized) {
        CompletableFuture.runAsync(() -> autostart.get().refresh(minimized), BlockingTasks.named("autostart"));
    }

    /** Shows what the entry is: on or off, or why it cannot be (not installed, or the change failed). */
    private void showLogin(Autostart.Result result, boolean keepNote) {
        CheckBox check = loginCheck;
        Label note = loginNote;
        if (check == null || note == null) {
            return;
        }
        String says = switch (result) {
            case NOT_INSTALLED -> tr("settings.adeStartAtLogin.notInstalled");
            case FAILED -> tr("settings.adeStartAtLogin.failed");
            case ON, OFF -> "";
        };
        if (!keepNote) {
            note.setText(says);
            note.setManaged(!says.isEmpty());
            note.setVisible(!says.isEmpty());
        }
        showingLogin = true;
        try {
            if (result == Autostart.Result.ON || result == Autostart.Result.OFF) {
                check.setSelected(result == Autostart.Result.ON);
            } else if (result == Autostart.Result.NOT_INSTALLED) {
                check.setSelected(false);
            }
        } finally {
            showingLogin = false;
        }
        check.setDisable(result == Autostart.Result.NOT_INSTALLED);
        if (result == Autostart.Result.FAILED) {
            readLogin(true); // the switch goes back to what the entry is, the failure still said
        }
    }

    /**
     * "Test the tray icon" (docs/ade-tray.md, "Testing the icon"): Test shows a tray icon of its own for ten seconds,
     * with a waiting badge, and the row says what the desktop answered: the icon is up, none came and why, or no answer.
     * The button waits while a test runs.
     */
    private void trayTestRow(Card card) {
        Button test = new Button(tr("settings.adeTrayTest.button"));
        Label note = SettingsWindow.note("");
        note.setWrapText(true);
        UiZoom.maxWidth(note, 260);
        HBox box = UiZoom.spacing(new HBox(note, test), 8);
        box.setAlignment(Pos.CENTER_RIGHT);
        trayTestButton = test;
        trayTestNote = note;
        test.setOnAction(e -> {
            test.setDisable(true);
            new TrayProbe(note::setText, () -> test.setDisable(false)).start();
        });
        w.controlRow(
                card,
                Category.AGENT,
                tr("settings.adeTrayTest"),
                tr("settings.adeTrayTest.desc"),
                box,
                "ade agentic sessions tray test try check system tray menu bar icon appindicator statusnotifier");
    }
}
