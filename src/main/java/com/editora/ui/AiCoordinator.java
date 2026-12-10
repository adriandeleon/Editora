package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import javafx.animation.PauseTransition;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.util.Duration;

import com.editora.agent.AcpAgentRegistry;
import com.editora.ai.AiClient;
import com.editora.ai.AiEndpoints;
import com.editora.ai.AiProvider;
import com.editora.ai.AiRequests;
import com.editora.ai.AiService;
import com.editora.ai.AiStop;
import com.editora.base.Os;
import com.editora.editops.LineEndings;
import com.editora.editor.EditorBuffer;
import com.editora.github.Forge;
import com.editora.harness.SecretRedactor;
import com.editora.text.LspDiagnostic;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.model.TwoDimensional.Bias;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Owns the direct-API AI actions (the {@code CoordinatorHost} feature-coordinator pattern): commit-message
 * generation from the staged diff, explain-selection and the review walkthrough into a Markdown buffer, and rewrite-selection as an
 * undoable edit — each one streamed through an API provider or Codex via {@link AiService} (no SDK, no
 * agent loop; the embedded ACP agent is the separate {@code AgentCoordinator}). The API key comes from
 * {@code Settings.aiApiKey}, falling back — for the Anthropic provider only — to the
 * {@code ANTHROPIC_API_KEY} environment variable (see {@link #effectiveKey}).
 * {@code MainController} keeps the {@code ai.*} command registrations and delegates here.
 */
final class AiCoordinator {

    /** The default model for all AI actions (user-overridable via Settings / {@code ai.setModel}). */
    static final String DEFAULT_MODEL = "claude-opus-4-8";

    /** The default model for inline completion — the fastest tier, since latency is the whole game. */
    static final String DEFAULT_COMPLETION_MODEL = "claude-haiku-4-5";

    /** The AI-specific window services beyond {@link CoordinatorHost}. */
    interface Ops {
        /** The active Git repo root, or null (Git off / not a repo). */
        @Nullable
        Path repoRoot();

        /** Fetches {@code git diff --cached} off-thread; delivers the diff (or null on failure) on FX. */
        void stagedDiff(Path root, Consumer<String> onResult);

        /** Puts {@code message} into the Commit tool window's message box. */
        void setCommitMessage(String message);

        /** Opens the Commit tool window and focuses the message box. */
        void openCommitWindow();

        /** Opens {@code buffer} in a new, selected editor tab. */
        void openTab(EditorBuffer buffer);

        /** Shows/hides the Commit tool window's "Generate Commit Message" (AI) button. */
        void setCommitAiAvailable(boolean available);

        // The actions added after the first three: no-ops by default, so a window (or test) without them still builds.

        /** Fetches {@code git diff base...HEAD} off-thread; delivers the diff (or null on failure) on FX. */
        default void branchDiff(Path root, String base, Consumer<@Nullable String> onResult) {
            onResult.accept(null);
        }

        /** Whether the active buffer's language server can rename the symbol under the caret. */
        default boolean canRenameSymbol() {
            return false;
        }

        /** Starts the language server's rename of the symbol under the caret, its prompt holding {@code suggested}. */
        default void renameSymbol(String suggested) {}

        /** Opens the editor's Find bar on {@code pattern} with regular expressions on. */
        default void findWithRegex(String pattern) {}

        /** Closes {@code buffer}'s tab, which holds nothing to save, if it is still open. */
        default void closeTab(EditorBuffer buffer) {}

        /**
         * Types {@code command} at the terminal's prompt without running it; false (after opening a terminal) when
         * none was ready to take it.
         */
        default boolean typeInTerminal(String command) {
            return false;
        }

        /** Opens the forge's create-PR form with its description being written by AI. */
        default void createPrWithAi() {}

        /**
         * Shows or hides the AI entry points outside the editor's selection: the Find bar's and the terminal's AI
         * buttons, and Fix with AI among the quick fixes.
         */
        default void setToolAiAvailable(boolean available) {}
    }

    private final CoordinatorHost host;
    private final Ops ops;
    /** One HTTP client for the three services below: they differ in what they cancel, not in where they connect. */
    private final AiClient client = new AiClient();

    private final AiService service = new AiService(client);
    /** Inline completion streams on its own service so it can never cancel (or be cancelled by) an
     *  explicit action like commit-message generation; each keystroke's request supersedes the last. */
    private final AiService completionService = new AiService(client);

    private final AiService probeService = new AiService(client);

    private boolean busy;

    /**
     * The callbacks of the AI Action generating now, until it ends; null when idle. {@link #cancel} ends it with
     * {@code onDone("cancelled")} itself, because the service drops every later callback of a cancelled generation
     * (a "Generating…" spinner would otherwise stay up for good). FX thread.
     */
    private AiService.@Nullable Callbacks inFlight;
    /** Cached result of the last connectivity probe (see {@link #applySupport}) — never re-checked per
     *  selection/keystroke, only at init and (debounced) on a Settings edit. Backs the floating selection
     *  Explain/Rewrite bar's availability. */
    private boolean connected;
    /** The provider/endpoint/key/model combination the last probe (scheduled or completed) was for — lets
     *  {@link #applySupport} tell "the AI config actually changed" from "some unrelated Settings field was
     *  edited", so typing in, say, the tab-size field doesn't re-ping the network. */
    private @Nullable String probeSignature;
    /** Debounces the network probe after a config edit (matches the Settings page's own AI-status
     *  debounce): a keystroke in the endpoint/key/model field must not ping the server per character. */
    private final PauseTransition probeDebounce = new PauseTransition(Duration.millis(600));

    AiCoordinator(CoordinatorHost host, Ops ops) {
        this.host = host;
        this.ops = ops;
        probeDebounce.setOnFinished(e -> probeNow());
    }

    /** Whether the AI actions are enabled (the master AI kill switch + the feature's own setting,
     *  suppressed in Simple UI mode). */
    boolean isEnabled() {
        return host.settings().isAiEnabled() && host.settings().isAiSupport() && !host.simpleModeActive();
    }

    /** Why {@link #isEnabled()} is false, naming the switch that is actually off. */
    private String disabledReason() {
        return disabledReason(host.settings().isAiEnabled(), host.settings().isAiSupport());
    }

    /**
     * The message for disabled AI actions. With the master "Enable AI" switch off, the Settings page used
     * to say "enable them in Settings → AI Actions" right under an AI Actions checkbox that the master
     * switch had greyed out. With both switches on, what is left is Simple UI mode.
     */
    static String disabledReason(boolean masterOn, boolean actionsOn) {
        if (!masterOn) {
            return tr("status.ai.masterDisabled");
        }
        return actionsOn ? tr("status.ai.simpleMode") : tr("status.ai.disabled");
    }

    /** The effective gate for the floating selection Explain/Rewrite bar: enabled + last-known reachable. */
    boolean isActionsAvailable() {
        return isEnabled() && connected;
    }

    /**
     * Pushes the cached selection-actions-bar availability to every open buffer, and — only when the
     * provider/endpoint/key/model actually changed since the last probe — (re)schedules a debounced
     * connectivity re-probe. Called at init and on every settings apply, mirroring
     * {@code MermaidCoordinator}/{@code HtmlPreviewCoordinator}'s detect-then-gate idiom, but this one is
     * itself debounced: {@code apply()} fires on every keystroke in <em>any</em> Settings field (not just
     * AI's), so a naive re-probe here would ping the network while the user types in an unrelated field —
     * or, worse, once per character while editing the AI endpoint/key/model fields themselves.
     */
    void applySupport() {
        if (!isEnabled()) {
            probeDebounce.stop();
            connected = false;
            probeSignature = null; // force a fresh probe the next time AI is (re)enabled
            pushAvailability();
            return;
        }
        pushAvailability(); // reflect the cached result now
        String signature = connectionSignature();
        if (!signature.equals(probeSignature)) {
            connected = false;
            pushAvailability();
            probeSignature = signature;
            probeDebounce.playFromStart();
        }
    }

    /** Pushes {@link #isActionsAvailable()} to every open buffer's selection bar + the Commit window's
     *  "Generate Commit Message" button. */
    private void pushAvailability() {
        boolean available = isActionsAvailable();
        host.forEachBuffer(b -> b.setAiActionsEnabled(available));
        ops.setCommitAiAvailable(available);
        ops.setToolAiAvailable(available);
    }

    private void probeNow() {
        checkConnection(false, (ok, message) -> {}); // a check the Settings page just made answers
    }

    /** The effective inline-completion gate: master + sub-toggle + a key when the provider needs one. */
    boolean isInlineCompletionEnabled() {
        return isEnabled()
                && !provider().ownsLogin()
                && host.settings().isAiInlineCompletion()
                && (!provider().requiresApiKey() || !apiKey().isEmpty());
    }

    /** {@code EditorBuffer.AiCompletionProvider}: one short, stop-at-newline completion per idle pause.
     *  Errors are silent by design — an inline suggester must never nag; the buffer's generation guard
     *  drops a stale result. */
    void inlineComplete(String language, String prefix, String suffix, Consumer<String> onResult) {
        if (!isInlineCompletionEnabled()) {
            return;
        }
        StringBuilder out = new StringBuilder();
        completionService.generate(
                provider(),
                endpoint(),
                apiKey(),
                completionModel(),
                AiRequests.completionSystem(),
                AiRequests.completionUser(language, prefix, suffix),
                AiRequests.COMPLETION_MAX_TOKENS,
                List.of("\n"),
                new AiService.Callbacks() {
                    @Override
                    public void onText(String delta) {
                        out.append(delta);
                    }

                    @Override
                    public void onDone(String stopReason) {
                        onResult.accept(out.toString());
                    }

                    @Override
                    public void onError(String message) {
                        // silent — see the method note
                    }
                });
    }

    private String completionModel() {
        String configured = host.settings().getAiCompletionModelFor(provider());
        if (configured != null && !configured.isBlank()) {
            return configured.trim();
        }
        // OpenAI-compatible: a blank model is omitted from the request (LM Studio serves the loaded model).
        return provider() == AiProvider.ANTHROPIC
                ? DEFAULT_COMPLETION_MODEL
                : provider() == AiProvider.LMSTUDIO || provider() == AiProvider.AGENT ? model() : "";
    }

    /** The configured wire dialect (Anthropic vs an OpenAI-compatible local server). */
    private AiProvider provider() {
        return AiProvider.from(host.settings().getAiProvider());
    }

    /** The configured endpoint, or the provider's default (Anthropic's API / LM Studio's local port). */
    private String endpoint() {
        String configured = host.settings().getAiEndpointFor(provider());
        return AiEndpoints.resolve(provider(), configured);
    }

    /** Marks an AI Action as generating or done, and has the menu's Cancel row follow. */
    private void setBusy(boolean now) {
        if (busy != now) {
            busy = now;
            host.refreshMenuEnablement();
        }
    }

    /** Whether an AI Action is generating now, for {@code ai.cancel}'s row. FX thread. */
    boolean isBusy() {
        return busy;
    }

    /** {@code ai.cancel}: drop the in-flight generation. */
    void cancel() {
        AiService.Callbacks running = inFlight;
        inFlight = null;
        service.cancel();
        if (running != null) {
            running.onDone("cancelled"); // what the action does when it ends cancelled: spinner off, status
        }
        setBusy(false);
        host.setStatus(tr("status.ai.cancelled"));
    }

    // --- ai.generateCommitMessage ---------------------------------------------------------------------

    void generateCommitMessage() {
        ifReady(() -> {
            Path root = ops.repoRoot();
            if (root == null) {
                host.setStatus(tr("status.ai.noRepo"));
                return;
            }
            ops.stagedDiff(root, diff -> {
                if (diff == null || diff.isBlank()) {
                    host.setStatus(tr("status.ai.nothingStaged"));
                    return;
                }
                StringBuilder out = new StringBuilder();
                start(tr("status.ai.generatingCommit"));
                generate(
                        AiRequests.commitMessageSystem(),
                        withoutSecrets(AiRequests.commitMessageUser(diff)),
                        new AiService.Callbacks() {
                            @Override
                            public void onText(String delta) {
                                out.append(delta);
                            }

                            @Override
                            public void onDone(String stopReason) {
                                setBusy(false);
                                // The message box may hold the user's own draft: only a whole answer replaces it.
                                if (!usable(stopReason, out.toString())) {
                                    return;
                                }
                                ops.setCommitMessage(out.toString().strip());
                                ops.openCommitWindow();
                                host.setStatus(tr("status.ai.commitReady"));
                            }

                            @Override
                            public void onError(String message) {
                                fail(message);
                            }
                        });
            });
        });
    }

    // --- ai.explainSelection --------------------------------------------------------------------------

    void explainSelection() {
        ifReady(() -> {
            EditorBuffer b = host.activeBuffer();
            if (b != null && b.encryption().isEncrypted()) {
                host.setStatus(tr("encryption.status.noAi")); // ADR 0017: decrypted text is not sent anywhere
                return;
            }
            String selection = b == null ? "" : b.getFocusedArea().getSelectedText();
            if (b == null || selection.isEmpty()) {
                host.setStatus(tr("status.ai.needSelection"));
                return;
            }
            streamToMarkdown(
                    "explanation.md",
                    tr("status.ai.explaining"),
                    AiRequests.explainSystem(),
                    AiRequests.explainUser(b.getLanguage(), selection),
                    "status.ai.explainIncomplete");
        });
    }

    // --- the Project Map's Explain with AI (Map gaps round 3, item 7) ----------------------------------

    /**
     * Explains {@code code} (in {@code language}) for the Project Map: the answer so far goes to {@code soFar} as it
     * streams, with the provenance line once it is whole; the status line says how it ended. False, and nothing
     * started, when AI is not ready or busy (the status says why).
     */
    boolean explainCodeForMap(String language, String code, Consumer<String> soFar) {
        return explainForMap(AiRequests.explainSystem(), AiRequests.explainUser(language, code), soFar);
    }

    /** Explains a project folder for the Project Map from its listing and README, as {@link #explainCodeForMap}. */
    boolean explainFolderForMap(String name, List<String> entries, @Nullable String readme, Consumer<String> soFar) {
        return explainForMap(
                AiRequests.explainFolderSystem(), AiRequests.explainFolderUser(name, entries, readme), soFar);
    }

    /** False when it did not start: AI not ready, or busy (the status says why). */
    private boolean explainForMap(String system, String user, Consumer<String> soFar) {
        if (!checkReady()) {
            return false;
        }
        {
            start(tr("status.ai.explaining"));
            StringBuilder out = new StringBuilder();
            AiProvider actionProvider = provider();
            String[] usedModel = {model()};
            generate(system, withoutSecrets(user), new AiService.Callbacks() {
                @Override
                public void onModel(String model) {
                    if (model != null && !model.isBlank()) {
                        usedModel[0] = model.trim();
                    }
                }

                @Override
                public void onText(String delta) {
                    out.append(delta);
                    soFar.accept(out.toString());
                }

                @Override
                public void onDone(String stopReason) {
                    setBusy(false);
                    switch (AiStop.classify(stopReason)) {
                        case COMPLETE -> {
                            out.append(explanationProvenance(actionProvider, usedModel[0]));
                            soFar.accept(out.toString());
                            host.setStatus(tr("status.ai.done"));
                        }
                        case REFUSED -> host.setStatus(tr("status.ai.refused"));
                        case CANCELLED -> host.setStatus(tr("status.ai.cancelled"));
                        default -> host.setStatus(tr("status.ai.explainIncomplete"));
                    }
                }

                @Override
                public void onError(String message) {
                    fail(message);
                }
            });
        }
        return true;
    }

    // --- diff.reviewWalkthroughAi ---------------------------------------------------------------------

    /**
     * Streams a walkthrough of a review into a new {@code walkthrough.md} buffer, like Explain does. {@code prompt}
     * is the request with each file's diff ({@code ReviewWalkthrough.prompt}, built and bounded off the FX thread).
     */
    void reviewWalkthrough(String prompt) {
        ifReady(() -> streamToMarkdown(
                "walkthrough.md",
                tr("status.ai.walkingThrough"),
                AiRequests.reviewWalkthroughSystem(),
                AiRequests.reviewWalkthroughUser(prompt),
                "status.ai.walkthroughIncomplete"));
    }

    /**
     * Opens a new Markdown buffer named {@code displayName} in preview and streams the model's answer into it, with
     * a spinner until it ends and a provenance line when it completes; {@code incompleteKey} is the status for an
     * answer that was cut off.
     */
    private void streamToMarkdown(
            String displayName, String startStatus, String system, String user, String incompleteKey) {
        EditorBuffer target = new EditorBuffer();
        target.setDisplayName(displayName);
        ops.openTab(target);
        target.setMarkdownViewMode(EditorBuffer.MarkdownViewMode.PREVIEW);
        // A fast continuous stream may never hit the preview's 250ms debounce quiet period, so the
        // preview can stay blank for the whole generation with no feedback — show a spinner over it
        // until generation ends (success or failure), whichever comes first.
        target.setPreviewLoading(true, tr("markdown.preview.generating"));
        start(startStatus);
        AiProvider actionProvider = provider();
        String[] usedModel = {model()};
        generate(system, withoutSecrets(user), new AiService.Callbacks() {
            @Override
            public void onModel(String model) {
                if (model != null && !model.isBlank()) {
                    usedModel[0] = model.trim();
                }
            }

            @Override
            public void onText(String delta) {
                target.getArea().appendText(delta);
            }

            @Override
            public void onDone(String stopReason) {
                setBusy(false);
                target.setPreviewLoading(false, null);
                if (AiStop.classify(stopReason) != AiStop.Outcome.COMPLETE) {
                    closeIfEmpty(target);
                }
                // The text streamed into its own buffer and stays there; only say what it is.
                switch (AiStop.classify(stopReason)) {
                    case COMPLETE -> {
                        target.getArea().appendText(explanationProvenance(actionProvider, usedModel[0]));
                        host.setStatus(tr("status.ai.done"));
                    }
                    case REFUSED -> host.setStatus(tr("status.ai.refused"));
                    case CANCELLED -> host.setStatus(tr("status.ai.cancelled"));
                    default -> host.setStatus(tr(incompleteKey));
                }
            }

            @Override
            public void onError(String message) {
                target.setPreviewLoading(false, null);
                closeIfEmpty(target);
                fail(message);
            }
        });
    }

    /**
     * Closes an action's result tab when nothing came into it (the request failed, was declined or cancelled before
     * the first words): an empty untitled tab would be all that is left, with the reason only on the status line.
     */
    private void closeIfEmpty(EditorBuffer target) {
        if (target.getArea().getLength() == 0) {
            ops.closeTab(target);
        }
    }

    static String explanationProvenance(AiProvider provider, String model) {
        String agent = switch (provider) {
            case LMSTUDIO -> "LM Studio / Bionic";
            case CODEX -> "Codex";
            case CLAUDE_CLI -> "Claude Code CLI";
            case ANTHROPIC -> "Anthropic";
            case OPENAI -> "OpenAI-compatible";
            case AGENT -> "Editora Agent";
        };
        String usedModel = model == null || model.isBlank() ? tr("ai.explanation.unknownModel") : model.trim();
        return "\n\n---\n\n**" + tr("ai.explanation.agent") + ":** " + agent + "  \n**" + tr("ai.explanation.model")
                + ":** " + usedModel + "\n";
    }

    // --- ai.rewriteSelection and the preset rewrites (Fix, Simplify, Add Types, Convert) ---------------------

    /** A selection an action replaces: where it is and the text it held when the action started. */
    private record Target(EditorBuffer buffer, CodeArea area, int start, int end, String text) {}

    /**
     * The active buffer's selection, when an AI action may replace it (an editable, unencrypted buffer; a selection
     * small enough to send whole); otherwise null, with the status saying why.
     */
    private @Nullable Target editableSelection() {
        EditorBuffer b = host.activeBuffer();
        if (b == null || !b.isEditable()) {
            host.setStatus(tr("status.ai.needSelection"));
            return null;
        }
        if (b.encryption().isEncrypted()) {
            host.setStatus(tr("encryption.status.noAi"));
            return null;
        }
        CodeArea area = b.getFocusedArea();
        var sel = area.getSelection();
        String selection = area.getSelectedText();
        if (selection.isEmpty()) {
            host.setStatus(tr("status.ai.needSelection"));
            return null;
        }
        // The request carries at most MAX_INPUT_CHARS of the selection, but the answer replaces all of
        // it: sending the head would trade the rest of the selection for a rewrite of its beginning.
        if (!AiRequests.fitsInput(selection)) {
            host.setStatus(tr("status.ai.cannotRewriteLarge", selection.length(), AiRequests.MAX_INPUT_CHARS));
            return null;
        }
        return new Target(b, area, sel.getStart(), sel.getEnd(), selection);
    }

    void rewriteSelection() {
        ifReady(() -> {
            Target t = editableSelection();
            if (t == null) {
                return;
            }
            host.promptText(tr("command.ai.rewriteSelection"), tr("ai.rewritePrompt"), "", instruction -> {
                if (instruction == null || instruction.isBlank()) {
                    return;
                }
                rewrite(t, "command.ai.rewriteSelection", instruction.strip());
            });
        });
    }

    /** {@code ai.fixSelection}: fixes the selection, or the lines of the problem under the caret, using the
     *  language server's diagnostics there. */
    void fixSelection() {
        ifReady(() -> {
            EditorBuffer b = host.activeBuffer();
            if (b != null && b.getFocusedArea().getSelection().getLength() == 0) {
                selectProblemLines(b);
            }
            Target t = editableSelection();
            if (t == null) {
                return;
            }
            int firstLine = t.area().offsetToPosition(t.start(), Bias.Forward).getMajor();
            int lastLine = t.area().offsetToPosition(t.end(), Bias.Backward).getMajor();
            List<String> problems = problemLines(t.buffer().lspDiagnostics(), firstLine, lastLine);
            rewrite(t, "command.ai.fixSelection", AiRequests.fixInstruction(problems));
        });
    }

    /** With no selection, selects the whole lines of the problems on the caret's line; nothing when there are none. */
    private static void selectProblemLines(EditorBuffer b) {
        CodeArea area = b.getFocusedArea();
        int caretLine = area.getCurrentParagraph();
        int first = Integer.MAX_VALUE;
        int last = -1;
        for (LspDiagnostic d : b.lspDiagnostics()) {
            if (!d.tagOnlyHint() && d.startLine() <= caretLine && caretLine <= d.endLine()) {
                first = Math.min(first, d.startLine());
                last = Math.max(last, d.endLine());
            }
        }
        int paragraphs = area.getParagraphs().size();
        if (last < 0 || first >= paragraphs) {
            return;
        }
        last = Math.min(last, paragraphs - 1);
        area.selectRange(
                area.getAbsolutePosition(first, 0), area.getAbsolutePosition(last, area.getParagraphLength(last)));
    }

    /**
     * The problems reported on lines {@code firstLine}..{@code lastLine} (0-based), one line each for the Fix prompt:
     * "line N: message (source: code)", N counted from the selection's first line. Tag-only hints (unused, deprecated)
     * are left out. Pure.
     */
    static List<String> problemLines(List<LspDiagnostic> diagnostics, int firstLine, int lastLine) {
        List<String> out = new ArrayList<>();
        for (LspDiagnostic d : diagnostics) {
            if (d.tagOnlyHint() || d.endLine() < firstLine || d.startLine() > lastLine) {
                continue;
            }
            String origin = d.origin();
            out.add("line " + (Math.max(d.startLine(), firstLine) - firstLine + 1) + ": "
                    + d.message().strip() + (origin.isEmpty() ? "" : " (" + origin + ")"));
        }
        return out;
    }

    /** {@code ai.simplifySelection}. */
    void simplifySelection() {
        presetRewrite("command.ai.simplifySelection", AiRequests.simplifyInstruction());
    }

    /** {@code ai.addTypes}. */
    void addTypes() {
        presetRewrite("command.ai.addTypes", AiRequests.addTypesInstruction());
    }

    /** A conversion Convert offers: its label's key and the target the model is told to convert to. */
    record Conversion(String labelKey, String target) {}

    /** Convert's choices, in the picker's order; the last asks for a target of the user's own. */
    static final List<Conversion> CONVERSIONS = List.of(
            new Conversion("ai.convert.functional", "a functional style (map, filter, streams or comprehensions)"),
            new Conversion("ai.convert.loops", "plain loops and conditionals"),
            new Conversion("ai.convert.async", "async/await"),
            new Conversion("ai.convert.json", "JSON"),
            new Conversion("ai.convert.yaml", "YAML"),
            new Conversion("ai.convert.other", ""));

    /** {@code ai.convertSelection}: a picker of conversions, then the rewrite. */
    void convertSelection() {
        ifReady(() -> {
            Target t = editableSelection();
            if (t == null) {
                return;
            }
            LspCoordinator.pickOne(
                    host,
                    tr("command.ai.convertSelection"),
                    tr("ai.convert.prompt"),
                    CONVERSIONS,
                    c -> tr(c.labelKey()),
                    c -> "",
                    c -> {
                        if (!c.target().isEmpty()) {
                            rewrite(t, "command.ai.convertSelection", AiRequests.convertInstruction(c.target()));
                            return;
                        }
                        host.promptText(tr("command.ai.convertSelection"), tr("ai.convert.otherPrompt"), "", to -> {
                            if (to != null && !to.isBlank()) {
                                rewrite(t, "command.ai.convertSelection", AiRequests.convertInstruction(to.strip()));
                            }
                        });
                    });
        });
    }

    private void presetRewrite(String titleKey, String instruction) {
        ifReady(() -> {
            Target t = editableSelection();
            if (t != null) {
                rewrite(t, titleKey, instruction);
            }
        });
    }

    /**
     * Rewrites {@code t}'s selection by {@code instruction} and replaces it with the answer as one undoable edit —
     * only a whole answer, and only while the selection still holds the text that was sent. {@code titleKey} names
     * the action for the no-undo guard.
     */
    private void rewrite(Target t, String titleKey, String instruction) {
        if (!checkReady()) {
            return; // a picker or prompt stood open while another action started
        }
        EditorBuffer b = t.buffer();
        CodeArea area = t.area();
        int start = t.start();
        int end = t.end();
        String selection = t.text();
        StringBuilder out = new StringBuilder();
        start(tr("status.ai.rewriting"));
        generate(
                AiRequests.rewriteSystem(),
                AiRequests.rewriteUser(b.getLanguage(), instruction, selection),
                new AiService.Callbacks() {
                    @Override
                    public void onText(String delta) {
                        out.append(delta);
                    }

                    @Override
                    public void onDone(String stopReason) {
                        setBusy(false);
                        // The document stores CRLF as one newline: the selection below is measured on the LF
                        // form.
                        String replacement = LineEndings.toLf(AiRequests.stripCodeFence(out.toString()));
                        // Only a whole, non-empty answer may replace the selection: a reply cut off at the
                        // output limit or by a closed connection is the start of a rewrite, not a rewrite.
                        if (!usable(stopReason, replacement)) {
                            return;
                        }
                        // Abort if the buffer changed under us — the range no longer means the same text.
                        if (area.getLength() < end || !area.getText(start, end).equals(selection)) {
                            host.setStatus(tr("status.ai.bufferChanged"));
                            return;
                        }
                        if (!NoUndoGuard.allow(b, tr(titleKey))) {
                            return; // no undo here and no safety copy could be taken: the guard said why
                        }
                        area.replaceText(start, end, replacement);
                        area.selectRange(start, start + replacement.length());
                        host.setStatus(ChordHint.tr("status.ai.rewritten", "edit.undo"));
                    }

                    @Override
                    public void onError(String message) {
                        fail(message);
                    }
                });
    }

    // --- ai.addDocs -----------------------------------------------------------------------------------------

    /** Where a doc comment goes: above the selection's first line, or (Python) inside, after its first line. */
    enum DocPlacement {
        ABOVE,
        AFTER_FIRST_LINE
    }

    static DocPlacement docPlacement(String language) {
        return language != null && language.toLowerCase(java.util.Locale.ROOT).startsWith("python")
                ? DocPlacement.AFTER_FIRST_LINE
                : DocPlacement.ABOVE;
    }

    /**
     * The indentation of a Python docstring for a definition whose first line is indented {@code defIndent}: the
     * indentation of {@code bodyLine} (the next non-blank line), when that is deeper, else four spaces more. Pure.
     */
    static String bodyIndent(String defIndent, @Nullable String bodyLine) {
        if (bodyLine != null && !bodyLine.isBlank()) {
            String indent = leadingWhitespace(bodyLine);
            if (indent.length() > defIndent.length()) {
                return indent;
            }
        }
        return defIndent + "    ";
    }

    private static String leadingWhitespace(String line) {
        int i = 0;
        while (i < line.length() && (line.charAt(i) == ' ' || line.charAt(i) == '\t')) {
            i++;
        }
        return line.substring(0, i);
    }

    /** {@code ai.addDocs}: writes the selection's doc comment and inserts it as one undoable edit. */
    void addDocs() {
        ifReady(() -> {
            Target t = editableSelection();
            if (t == null) {
                return;
            }
            EditorBuffer b = t.buffer();
            CodeArea area = t.area();
            String language = b.getLanguage();
            StringBuilder out = new StringBuilder();
            start(tr("status.ai.documenting"));
            generate(
                    AiRequests.docCommentSystem(),
                    AiRequests.docCommentUser(language, t.text()),
                    new AiService.Callbacks() {
                        @Override
                        public void onText(String delta) {
                            out.append(delta);
                        }

                        @Override
                        public void onDone(String stopReason) {
                            setBusy(false);
                            String reply = LineEndings.toLf(out.toString());
                            if (!usable(stopReason, reply)) {
                                return;
                            }
                            if (area.getLength() < t.end()
                                    || !area.getText(t.start(), t.end()).equals(t.text())) {
                                host.setStatus(tr("status.ai.bufferChanged"));
                                return;
                            }
                            int line = area.offsetToPosition(t.start(), Bias.Forward)
                                    .getMajor();
                            String first = area.getParagraph(line).getText();
                            int at;
                            String comment;
                            if (docPlacement(language) == DocPlacement.AFTER_FIRST_LINE) {
                                String next = line + 1 < area.getParagraphs().size()
                                        ? area.getParagraph(line + 1).getText()
                                        : null;
                                comment = AiRequests.indentedComment(reply, bodyIndent(leadingWhitespace(first), next));
                                at = area.getAbsolutePosition(line, first.length());
                                comment = "\n" + comment.substring(0, Math.max(0, comment.length() - 1));
                            } else {
                                comment = AiRequests.indentedComment(reply, leadingWhitespace(first));
                                at = area.getAbsolutePosition(line, 0);
                            }
                            if (comment.isBlank()) {
                                host.setStatus(tr("status.ai.cannotApplyEmpty"));
                                return;
                            }
                            if (!NoUndoGuard.allow(b, tr("command.ai.addDocs"))) {
                                return;
                            }
                            area.insertText(at, comment);
                            host.setStatus(ChordHint.tr("status.ai.documented", "edit.undo"));
                        }

                        @Override
                        public void onError(String message) {
                            fail(message);
                        }
                    });
        });
    }

    // --- ai.generateTests, ai.reviewSelection, ai.explainError ----------------------------------------------

    /** The selection of the active buffer when it may be sent (unencrypted, non-empty), else null with the status. */
    private @Nullable String readableSelection(@Nullable EditorBuffer b) {
        if (b != null && b.encryption().isEncrypted()) {
            host.setStatus(tr("encryption.status.noAi")); // ADR 0017: decrypted text is not sent anywhere
            return null;
        }
        String selection = b == null ? "" : b.getFocusedArea().getSelectedText();
        if (selection.isEmpty()) {
            host.setStatus(tr("status.ai.needSelection"));
            return null;
        }
        return selection;
    }

    /** {@code ai.generateTests}: unit tests for the selection, streamed into a new tab named like its test file. */
    void generateTests() {
        ifReady(() -> {
            EditorBuffer b = host.activeBuffer();
            String selection = readableSelection(b);
            if (b == null || selection == null) {
                return;
            }
            Path path = b.getPath();
            String fileName = path != null ? String.valueOf(path.getFileName()) : b.getDisplayName();
            String extension = fileName == null || fileName.lastIndexOf('.') < 0
                    ? null
                    : fileName.substring(fileName.lastIndexOf('.') + 1);
            EditorBuffer target = new EditorBuffer();
            target.setDisplayName(AiRequests.testFileName(fileName, extension));
            ops.openTab(target);
            start(tr("status.ai.writingTests"));
            StringBuilder out = new StringBuilder();
            generate(
                    AiRequests.testsSystem(),
                    AiRequests.testsUser(b.getLanguage(), fileName, selection),
                    new AiService.Callbacks() {
                        @Override
                        public void onText(String delta) {
                            out.append(delta);
                            target.getArea().appendText(delta);
                        }

                        @Override
                        public void onDone(String stopReason) {
                            setBusy(false);
                            if (AiStop.classify(stopReason) != AiStop.Outcome.COMPLETE) {
                                closeIfEmpty(target);
                            }
                            switch (AiStop.classify(stopReason)) {
                                case COMPLETE -> {
                                    // the model fenced it after all: the tab holds code, so drop the fence
                                    String code = LineEndings.toLf(AiRequests.stripCodeFence(out.toString()));
                                    if (!code.equals(target.getArea().getText())) {
                                        target.getArea().replaceText(code + "\n");
                                    }
                                    host.setStatus(tr("status.ai.testsReady"));
                                }
                                case REFUSED -> host.setStatus(tr("status.ai.refused"));
                                case CANCELLED -> host.setStatus(tr("status.ai.cancelled"));
                                default -> host.setStatus(tr("status.ai.testsIncomplete"));
                            }
                        }

                        @Override
                        public void onError(String message) {
                            closeIfEmpty(target);
                            fail(message);
                        }
                    });
        });
    }

    /** {@code ai.reviewSelection}: a short review of the selection in a new Markdown tab. */
    void reviewSelection() {
        ifReady(() -> {
            EditorBuffer b = host.activeBuffer();
            String selection = readableSelection(b);
            if (b == null || selection == null) {
                return;
            }
            streamToMarkdown(
                    "review.md",
                    tr("status.ai.reviewing"),
                    AiRequests.reviewSelectionSystem(),
                    AiRequests.reviewSelectionUser(b.getLanguage(), selection),
                    "status.ai.reviewIncomplete");
        });
    }

    /** How many lines either side of a problem Explain Error sends with it. */
    static final int ERROR_CONTEXT_LINES = 12;

    /**
     * {@code ai.explainError}: explains the problem under the caret (the worst one on its line) with the code around
     * it; with none there, the selection is taken as the error (a stack trace, a compiler message).
     */
    void explainError() {
        ifReady(() -> {
            EditorBuffer b = host.activeBuffer();
            if (b == null) {
                host.setStatus(tr("status.ai.noError"));
                return;
            }
            if (b.encryption().isEncrypted()) {
                host.setStatus(tr("encryption.status.noAi"));
                return;
            }
            CodeArea area = b.getFocusedArea();
            LspDiagnostic d = worstOnLine(b.lspDiagnostics(), area.getCurrentParagraph());
            String error;
            String code;
            if (d != null) {
                String origin = d.origin();
                error = d.message().strip() + (origin.isEmpty() ? "" : " (" + origin + ")");
                int paragraphs = area.getParagraphs().size();
                int from = Math.max(0, d.startLine() - ERROR_CONTEXT_LINES);
                int to = Math.min(paragraphs - 1, d.endLine() + ERROR_CONTEXT_LINES);
                code = from > to ? "" : area.getText(from, 0, to, area.getParagraphLength(to));
            } else {
                String selection = area.getSelectedText();
                if (selection.isBlank()) {
                    host.setStatus(tr("status.ai.noError"));
                    return;
                }
                error = selection;
                code = "";
            }
            streamToMarkdown(
                    "error.md",
                    tr("status.ai.explainingError"),
                    AiRequests.explainErrorSystem(),
                    AiRequests.explainErrorUser(b.getLanguage(), error, code),
                    "status.ai.explainIncomplete");
        });
    }

    /** The most severe problem on {@code line} (0-based), tag-only hints left out; null when there is none. Pure. */
    static @Nullable LspDiagnostic worstOnLine(List<LspDiagnostic> diagnostics, int line) {
        LspDiagnostic worst = null;
        for (LspDiagnostic d : diagnostics) {
            if (d.tagOnlyHint() || line < d.startLine() || line > d.endLine()) {
                continue;
            }
            if (worst == null || d.severity().ordinal() < worst.severity().ordinal()) {
                worst = d;
            }
        }
        return worst;
    }

    // --- ai.suggestName -------------------------------------------------------------------------------------

    /** How many lines either side of the caret Suggest Name sends as context. */
    static final int NAME_CONTEXT_LINES = 25;

    /**
     * {@code ai.suggestName}: names for the symbol under the caret in a picker; the chosen one goes into the
     * language server's rename (all its uses), or onto the clipboard where no server can rename.
     */
    void suggestName() {
        ifReady(() -> {
            EditorBuffer b = host.activeBuffer();
            if (b == null) {
                host.setStatus(tr("status.ai.needSymbol"));
                return;
            }
            if (b.encryption().isEncrypted()) {
                host.setStatus(tr("encryption.status.noAi"));
                return;
            }
            CodeArea area = b.getFocusedArea();
            String current = LspCoordinator.wordAtCaret(area);
            if (current.isBlank()) {
                host.setStatus(tr("status.ai.needSymbol"));
                return;
            }
            int caretLine = area.getCurrentParagraph();
            int from = Math.max(0, caretLine - NAME_CONTEXT_LINES);
            int to = Math.min(area.getParagraphs().size() - 1, caretLine + NAME_CONTEXT_LINES);
            String context = area.getText(from, 0, to, area.getParagraphLength(to));
            StringBuilder out = new StringBuilder();
            start(tr("status.ai.naming", current));
            generate(
                    AiRequests.nameSystem(),
                    AiRequests.nameUser(b.getLanguage(), current, context),
                    new AiService.Callbacks() {
                        @Override
                        public void onText(String delta) {
                            out.append(delta);
                        }

                        @Override
                        public void onDone(String stopReason) {
                            setBusy(false);
                            if (!usable(stopReason, out.toString())) {
                                return;
                            }
                            List<String> names = AiRequests.parseNames(out.toString(), current);
                            if (names.isEmpty()) {
                                host.setStatus(tr("status.ai.noNames"));
                                return;
                            }
                            host.setStatus("");
                            LspCoordinator.pickOne(
                                    host,
                                    tr("command.ai.suggestName"),
                                    tr("ai.suggestName.prompt", current),
                                    names,
                                    n -> n,
                                    n -> "",
                                    chosen -> {
                                        if (host.activeBuffer() == b && ops.canRenameSymbol()) {
                                            ops.renameSymbol(chosen);
                                        } else {
                                            copyToClipboard(chosen);
                                            host.setStatus(tr("status.ai.nameCopied", chosen));
                                        }
                                    });
                        }

                        @Override
                        public void onError(String message) {
                            fail(message);
                        }
                    });
        });
    }

    // --- ai.regexFromDescription, ai.shellCommandFromDescription ----------------------------------------------

    /** {@code ai.regexFromDescription}: a regular expression from a description, opened in the Find bar. */
    void regexFromDescription() {
        ifReady(() -> host.promptText(tr("command.ai.regexFromDescription"), tr("ai.regex.prompt"), "", description -> {
            if (description == null || description.isBlank() || !checkReady()) {
                return;
            }
            oneLineAnswer(
                    tr("status.ai.writingRegex"),
                    AiRequests.regexSystem(),
                    AiRequests.regexUser(description.strip()),
                    pattern -> {
                        if (!validRegex(pattern)) {
                            copyToClipboard(pattern);
                            host.setStatus(tr("status.ai.badRegex", pattern));
                            return;
                        }
                        ops.findWithRegex(pattern);
                        host.setStatus(tr("status.ai.regexReady"));
                    });
        }));
    }

    /** Whether {@code pattern} compiles as a Java regular expression. Pure. */
    static boolean validRegex(String pattern) {
        try {
            Pattern.compile(pattern);
            return true;
        } catch (PatternSyntaxException e) {
            return false;
        }
    }

    /**
     * {@code ai.shellCommandFromDescription}: a shell command from a description, typed at the terminal's prompt
     * without being run, or put on the clipboard when no terminal is ready for it.
     */
    void shellCommandFromDescription() {
        ifReady(() -> host.promptText(
                tr("command.ai.shellCommandFromDescription"), tr("ai.shell.prompt"), "", description -> {
                    if (description == null || description.isBlank() || !checkReady()) {
                        return;
                    }
                    oneLineAnswer(
                            tr("status.ai.writingCommand"),
                            AiRequests.shellCommandSystem(),
                            AiRequests.shellCommandUser(shellName(Os.isWindows(), Os.isMac()), description.strip()),
                            command -> {
                                if (ops.typeInTerminal(command)) {
                                    host.setStatus(tr("status.ai.commandTyped"));
                                } else {
                                    copyToClipboard(command);
                                    host.setStatus(tr("status.ai.commandCopied"));
                                }
                            });
                }));
    }

    /** The shell the terminal runs by default on the platform, as the prompt names it. Pure. */
    static String shellName(boolean windows, boolean mac) {
        if (windows) {
            return "PowerShell on Windows";
        }
        return mac ? "zsh on macOS" : "bash on Linux";
    }

    /** Generates a one-line answer ({@link AiRequests#oneLine}) and hands it to {@code onLine} when it is whole. */
    private void oneLineAnswer(String status, String system, String user, Consumer<String> onLine) {
        StringBuilder out = new StringBuilder();
        start(status);
        generate(system, user, new AiService.Callbacks() {
            @Override
            public void onText(String delta) {
                out.append(delta);
            }

            @Override
            public void onDone(String stopReason) {
                setBusy(false);
                String line = AiRequests.oneLine(out.toString());
                if (usable(stopReason, line)) {
                    onLine.accept(line);
                }
            }

            @Override
            public void onError(String message) {
                fail(message);
            }
        });
    }

    private static void copyToClipboard(String text) {
        ClipboardContent content = new ClipboardContent();
        content.putString(text);
        Clipboard.getSystemClipboard().setContent(content);
    }

    // --- ai.generatePrDescription and the create-PR form's Write with AI -------------------------------------

    /** {@code ai.generatePrDescription}: opens the create-PR form with its description being written. */
    void generatePrDescription() {
        ifReady(ops::createPrWithAi);
    }

    /**
     * The forge {@code ai.generatePrDescription} opens its form on: GitLab only when it is the one turned on (the
     * form's own Write with AI button serves either). Pure.
     */
    static Forge prForge(boolean githubOn, boolean gitlabOn) {
        return gitlabOn && !githubOn ? Forge.GITLAB : Forge.GITHUB;
    }

    /** The create-PR form's {@link GitHubCoordinator.PrDescriber}: AI writes the description of the branch's diff. */
    GitHubCoordinator.PrDescriber prDescriber() {
        return new GitHubCoordinator.PrDescriber() {
            @Override
            public boolean available() {
                return isActionsAvailable();
            }

            @Override
            public void describe(Path root, String baseRef, String log, Consumer<@Nullable String> onBody) {
                describePr(root, baseRef, log, onBody);
            }
        };
    }

    private void describePr(Path root, String baseRef, String log, Consumer<@Nullable String> onBody) {
        if (!checkReady()) {
            onBody.accept(null);
            return;
        }
        ops.branchDiff(root, baseRef, diff -> {
            if (diff == null || diff.isBlank()) {
                host.setStatus(tr("status.ai.noBranchChanges", baseRef));
                onBody.accept(null);
                return;
            }
            if (!checkReady()) {
                onBody.accept(null);
                return;
            }
            StringBuilder out = new StringBuilder();
            start(tr("status.ai.writingPr"));
            generate(
                    AiRequests.prDescriptionSystem(),
                    withoutSecrets(AiRequests.prDescriptionUser(baseRef, log, diff)),
                    new AiService.Callbacks() {
                        @Override
                        public void onText(String delta) {
                            out.append(delta);
                        }

                        @Override
                        public void onDone(String stopReason) {
                            setBusy(false);
                            // The form may hold the user's own text: only a whole answer replaces it.
                            if (!usable(stopReason, out.toString())) {
                                onBody.accept(null);
                                return;
                            }
                            host.setStatus(tr("status.ai.prReady"));
                            onBody.accept(out.toString().strip());
                        }

                        @Override
                        public void onError(String message) {
                            fail(message);
                            onBody.accept(null);
                        }
                    });
        });
    }

    /**
     * {@code user} as a read-only action sends it (AI-7): secrets hidden as the Editora Agent hides them (its API key,
     * secret-named environment variables, well-known token formats, {@code password=…}), with a line telling the
     * model so. Rewrites do not use it: their answer replaces the text, and a placeholder must never be written back.
     */
    private String withoutSecrets(String user) {
        String key = apiKey();
        return withoutSecrets(user, key.isEmpty() ? List.of() : List.of(key), System.getenv());
    }

    /** {@link #withoutSecrets(String)} with the known keys and environment given. Pure. */
    static String withoutSecrets(String user, List<String> keys, Map<String, String> env) {
        SecretRedactor.Result r = SecretRedactor.of(keys, env).redact(user);
        if (r.hidden() == 0) {
            return user;
        }
        return r.text() + "\n\n(" + r.hidden() + (r.hidden() == 1 ? " secret value was" : " secret values were")
                + " hidden as [REDACTED:…] before sending. Do not guess them; refer to them by their placeholder.)";
    }

    private void generate(String system, String user, AiService.Callbacks action) {
        AiService.Callbacks callbacks = new AiService.Callbacks() {
            @Override
            public void onModel(String model) {
                action.onModel(model);
            }

            @Override
            public void onText(String delta) {
                action.onText(delta);
            }

            @Override
            public void onDone(String stopReason) {
                if (inFlight == this) {
                    inFlight = null;
                }
                action.onDone(stopReason);
            }

            @Override
            public void onError(String message) {
                if (inFlight == this) {
                    inFlight = null;
                }
                action.onError(message);
            }
        };
        inFlight = callbacks;
        if (provider() == AiProvider.CODEX) {
            service.generateCodex(codexCommand(), model(), system, user, callbacks);
        } else if (provider() == AiProvider.CLAUDE_CLI) {
            List<String> command = claudeCliCommand();
            service.generateClaudeCli(
                    () -> AgentCoordinator.locateClaude(command),
                    claudeCliExtra(command),
                    model(),
                    system,
                    user,
                    callbacks);
        } else {
            service.generate(provider(), endpoint(), apiKey(), model(), system, user, callbacks);
        }
    }

    private List<String> codexCommand() {
        return AcpAgentRegistry.commandFor(
                "codex", Map.of("codex", host.settings().getCodexAgentCommand()));
    }

    /**
     * The Claude Code CLI's command: the AI Agent's Claude Code CLI setting, so one place says where {@code claude}
     * is. Its first word is the program ({@code claude} when blank), the rest goes after it.
     */
    private List<String> claudeCliCommand() {
        return AcpAgentRegistry.commandFor(
                "claude-cli", Map.of("claude-cli", host.settings().getClaudeCliAgentCommand()));
    }

    private static List<String> claudeCliExtra(List<String> command) {
        return command.size() > 1 ? List.copyOf(command.subList(1, command.size())) : List.of();
    }

    private String connectionSignature() {
        return switch (provider()) {
            case CODEX -> "codex|" + codexCommand() + "|" + model();
            case CLAUDE_CLI -> "claude_cli|" + claudeCliCommand() + "|" + model();
            default -> provider() + "|" + endpoint() + "|" + apiKey() + "|" + model();
        };
    }

    /** The model aliases the Claude Code CLI takes ({@code --model sonnet}); {@code [1m]} may follow one. */
    private static final Set<String> CLAUDE_CLI_ALIASES =
            Set.of("default", "best", "sonnet", "opus", "haiku", "opusplan", "fable");

    /**
     * Whether the Claude Code CLI can take {@code model}: blank (its default), one of its aliases, a model name
     * ({@code claude-…}), or a provider's own id (a Bedrock ARN or a {@code vendor/model} name, which hold {@code :},
     * {@code /} or {@code .}). A misspelt alias ({@code sonet}) is not. Pure.
     */
    static boolean claudeCliModelKnown(String model) {
        String m = model.strip().toLowerCase(Locale.ROOT);
        if (m.isEmpty() || m.contains("claude") || m.contains(":") || m.contains("/") || m.contains(".")) {
            return true;
        }
        if (m.endsWith("[1m]")) {
            m = m.substring(0, m.length() - "[1m]".length());
        }
        return CLAUDE_CLI_ALIASES.contains(m);
    }

    // --- helpers --------------------------------------------------------------------------------------

    private void ifReady(Runnable action) {
        if (checkReady()) {
            action.run();
        }
    }

    /**
     * Whether an AI action may start now (enabled, a key when the provider needs one, nothing else running);
     * otherwise sets the status that says why not and returns false.
     */
    boolean checkReady() {
        if (!isEnabled()) {
            host.setStatus(disabledReason());
            return false;
        }
        if (provider().requiresApiKey() && apiKey().isEmpty()) {
            host.setStatus(tr("status.ai.noApiKey"));
            return false;
        }
        if (busy) {
            host.setStatus(tr("status.ai.busy"));
            return false;
        }
        return true;
    }

    private void start(String statusMessage) {
        setBusy(true);
        host.setStatus(statusMessage);
    }

    private void fail(String message) {
        setBusy(false);
        host.setStatus(tr("status.ai.failed", message));
    }

    /**
     * Whether {@code text} may be applied: the generation ended with an explicit normal stop and produced
     * something. Otherwise sets the status that says why nothing was applied and returns false.
     */
    private boolean usable(String stopReason, String text) {
        String refusal = refusalKey(stopReason, text);
        if (refusal == null) {
            return true;
        }
        host.setStatus("status.ai.cannotApplyStopped".equals(refusal) ? tr(refusal, stopReason) : tr(refusal));
        return false;
    }

    /**
     * The message key explaining why a generation's text must not be applied, or {@code null} when it may
     * be ({@link AiStop#usable}). Pure.
     */
    static @Nullable String refusalKey(String stopReason, String text) {
        return switch (AiStop.classify(stopReason)) {
            case COMPLETE -> text == null || text.isBlank() ? "status.ai.cannotApplyEmpty" : null;
            case TRUNCATED -> "status.ai.cannotApplyTruncated";
            case INCOMPLETE -> "status.ai.cannotApplyIncomplete";
            case REFUSED -> "status.ai.refused";
            case CANCELLED -> "status.ai.cancelled";
            case OTHER -> "status.ai.cannotApplyStopped";
        };
    }

    /** The API key: the current provider's Settings override, else the {@code ANTHROPIC_API_KEY} environment
     *  variable (Anthropic only). Per-provider, so a key configured for one provider is never sent to the
     *  other's endpoint. */
    private String apiKey() {
        return effectiveKey(host.settings().getApiKeyFor(provider()), provider(), System.getenv("ANTHROPIC_API_KEY"));
    }

    /**
     * The key to send: {@code configured} if set, else {@code anthropicEnvKey} — but <b>only</b> for
     * {@link AiProvider#ANTHROPIC}. Pure, so it is unit-tested without touching the real environment.
     *
     * <p>The environment fallback must stay tied to the provider the variable belongs to. It is Anthropic's
     * credential by name and it is exported on most developer machines, while the OpenAI-compatible provider
     * points at a <em>user-supplied</em> endpoint (LM Studio, a LAN proxy, any host at all) and its
     * {@link AiProvider#requiresApiKey()} is false precisely because a local server needs none. Handing that
     * provider the environment's Anthropic key sent it there as a bearer token with the Settings key field
     * empty — nothing on screen suggested a credential was in play — and inline completion ships it on every
     * idle pause, unprompted. It also let a blank-field user past the "no key configured" gate.
     */
    static String effectiveKey(String configured, AiProvider provider, String anthropicEnvKey) {
        if (provider.ownsLogin()) {
            return "";
        }
        if (configured != null && !configured.isBlank()) {
            return configured.trim();
        }
        if (provider != AiProvider.ANTHROPIC || anthropicEnvKey == null) {
            return "";
        }
        return anthropicEnvKey.trim();
    }

    private String model() {
        String configured = host.settings().getAiModelFor(provider());
        if (configured != null && !configured.isBlank()) {
            return configured.trim();
        }
        return provider() == AiProvider.ANTHROPIC ? DEFAULT_MODEL : "";
    }

    /** How long a finished connection check answers for the same provider/endpoint/key/model. */
    static final long CHECK_REUSE_NANOS = TimeUnit.MINUTES.toNanos(3);

    /** A finished check: what it checked ({@link #connectionSignature}), its answer, and when (nanoTime). */
    private record CheckResult(String signature, boolean ok, String message, long at) {}

    private @Nullable CheckResult lastCheck;

    /** Callers waiting on the request in flight for each signature: a second caller joins, no new request. */
    private final Map<String, List<BiConsumer<Boolean, String>>> pending = new HashMap<>();

    /**
     * Runs a live connection check for the configured provider/endpoint/key/model and delivers
     * {@code (ok, message)} on the FX thread — green when the endpoint accepts a minimal request, red
     * with the error otherwise. Reports the gate state (disabled / no key) without a network call. A check
     * already in flight for the same configuration is joined rather than repeated.
     */
    void checkConnection(BiConsumer<Boolean, String> onResult) {
        checkConnection(true, onResult);
    }

    /**
     * {@link #checkConnection(java.util.function.BiConsumer)}, but unless {@code fresh} a check of the same
     * configuration that finished within {@link #CHECK_REUSE_NANOS} answers without a request — what the
     * Settings page uses when it is shown, so opening it does not spend a request each time.
     */
    void checkConnection(boolean fresh, BiConsumer<Boolean, String> onResult) {
        if (!isEnabled()) {
            onResult.accept(false, disabledReason());
            return;
        }
        if (provider().requiresApiKey() && apiKey().isEmpty()) {
            onResult.accept(false, tr("status.ai.noApiKey"));
            return;
        }
        // The CLI's check is `claude auth status`, which never sees the model: a typo would pass it and fail every
        // action (AI-9).
        if (provider() == AiProvider.CLAUDE_CLI && !claudeCliModelKnown(model())) {
            onResult.accept(false, tr("settings.ai.claudeCli.unknownModel", model()));
            return;
        }
        String signature = connectionSignature();
        CheckResult last = lastCheck;
        if (!fresh
                && last != null
                && last.signature().equals(signature)
                && System.nanoTime() - last.at() < CHECK_REUSE_NANOS) {
            onResult.accept(last.ok(), last.message());
            return;
        }
        var waiting = pending.get(signature);
        if (waiting != null) {
            waiting.add(onResult);
            return;
        }
        waiting = new ArrayList<>(List.of(onResult));
        pending.put(signature, waiting);
        Consumer<AiService.Ping> result = ping -> {
            var callers = pending.remove(signature);
            String message = ping.ok() ? tr("settings.ai.connected") : ping.message();
            lastCheck = new CheckResult(signature, ping.ok(), message, System.nanoTime());
            // Both automatic and manual checks refresh action visibility. Stale provider results cannot
            // re-enable controls after a settings change or feature disable.
            if (isEnabled() && signature.equals(connectionSignature())) {
                connected = ping.ok();
                pushAvailability();
                if (callers != null) {
                    callers.forEach(c -> c.accept(ping.ok(), message));
                }
            }
        };
        if (provider() == AiProvider.CODEX) {
            probeService.pingCodex(codexCommand(), model(), result);
        } else if (provider() == AiProvider.CLAUDE_CLI) {
            List<String> command = claudeCliCommand();
            probeService.pingClaudeCli(() -> AgentCoordinator.locateClaude(command), claudeCliExtra(command), result);
        } else {
            probeService.ping(provider(), endpoint(), apiKey(), model(), result);
        }
    }

    /** {@code ai.testConnection}: run the check and echo the result to the status bar. */
    void testConnection() {
        host.setStatus(tr("status.ai.testing"));
        checkConnection((ok, message) ->
                host.setStatus(ok ? tr("status.ai.connected") : tr("status.ai.connectFailed", message)));
    }

    /** Window close: cancel any stream + stop the worker threads. */
    void shutdown() {
        probeDebounce.stop();
        service.shutdown();
        completionService.shutdown();
        probeService.shutdown();
        client.close();
    }
}
