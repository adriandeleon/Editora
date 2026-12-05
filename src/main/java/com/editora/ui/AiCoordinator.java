package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import javafx.animation.PauseTransition;
import javafx.util.Duration;

import com.editora.agent.AcpAgentRegistry;
import com.editora.ai.AiClient;
import com.editora.ai.AiEndpoints;
import com.editora.ai.AiProvider;
import com.editora.ai.AiRequests;
import com.editora.ai.AiService;
import com.editora.ai.AiStop;
import com.editora.editops.LineEndings;
import com.editora.editor.EditorBuffer;
import org.fxmisc.richtext.CodeArea;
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
    }

    private void probeNow() {
        checkConnection(false, (ok, message) -> {}); // a check the Settings page just made answers
    }

    /** The effective inline-completion gate: master + sub-toggle + a key when the provider needs one. */
    boolean isInlineCompletionEnabled() {
        return isEnabled()
                && provider() != AiProvider.CODEX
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

    /** {@code ai.cancel}: drop the in-flight generation. */
    void cancel() {
        service.cancel();
        busy = false;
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
                        AiRequests.commitMessageUser(diff),
                        new AiService.Callbacks() {
                            @Override
                            public void onText(String delta) {
                                out.append(delta);
                            }

                            @Override
                            public void onDone(String stopReason) {
                                busy = false;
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
            generate(system, user, new AiService.Callbacks() {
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
                    busy = false;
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
        generate(system, user, new AiService.Callbacks() {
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
                busy = false;
                target.setPreviewLoading(false, null);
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
                fail(message);
            }
        });
    }

    static String explanationProvenance(AiProvider provider, String model) {
        String agent = switch (provider) {
            case LMSTUDIO -> "LM Studio / Bionic";
            case CODEX -> "Codex";
            case ANTHROPIC -> "Anthropic";
            case OPENAI -> "OpenAI-compatible";
            case AGENT -> "Editora Agent";
        };
        String usedModel = model == null || model.isBlank() ? tr("ai.explanation.unknownModel") : model.trim();
        return "\n\n---\n\n**" + tr("ai.explanation.agent") + ":** " + agent + "  \n**" + tr("ai.explanation.model")
                + ":** " + usedModel + "\n";
    }

    // --- ai.rewriteSelection --------------------------------------------------------------------------

    void rewriteSelection() {
        ifReady(() -> {
            EditorBuffer b = host.activeBuffer();
            if (b == null || !b.isEditable()) {
                host.setStatus(tr("status.ai.needSelection"));
                return;
            }
            if (b.encryption().isEncrypted()) {
                host.setStatus(tr("encryption.status.noAi"));
                return;
            }
            CodeArea area = b.getFocusedArea();
            var sel = area.getSelection();
            String selection = area.getSelectedText();
            if (selection.isEmpty()) {
                host.setStatus(tr("status.ai.needSelection"));
                return;
            }
            // The request carries at most MAX_INPUT_CHARS of the selection, but the answer replaces all of
            // it: sending the head would trade the rest of the selection for a rewrite of its beginning.
            if (!AiRequests.fitsInput(selection)) {
                host.setStatus(tr("status.ai.cannotRewriteLarge", selection.length(), AiRequests.MAX_INPUT_CHARS));
                return;
            }
            host.promptText(tr("command.ai.rewriteSelection"), tr("ai.rewritePrompt"), "", instruction -> {
                if (instruction == null || instruction.isBlank()) {
                    return;
                }
                int start = sel.getStart();
                int end = sel.getEnd();
                StringBuilder out = new StringBuilder();
                start(tr("status.ai.rewriting"));
                generate(
                        AiRequests.rewriteSystem(),
                        AiRequests.rewriteUser(b.getLanguage(), instruction.strip(), selection),
                        new AiService.Callbacks() {
                            @Override
                            public void onText(String delta) {
                                out.append(delta);
                            }

                            @Override
                            public void onDone(String stopReason) {
                                busy = false;
                                // The document stores CRLF as one newline: the selection below is measured on the LF
                                // form.
                                String replacement = LineEndings.toLf(AiRequests.stripCodeFence(out.toString()));
                                // Only a whole, non-empty answer may replace the selection: a reply cut off at the
                                // output limit or by a closed connection is the start of a rewrite, not a rewrite.
                                if (!usable(stopReason, replacement)) {
                                    return;
                                }
                                // Abort if the buffer changed under us — the range no longer means the same text.
                                if (area.getLength() < end
                                        || !area.getText(start, end).equals(selection)) {
                                    host.setStatus(tr("status.ai.bufferChanged"));
                                    return;
                                }
                                if (!NoUndoGuard.allow(b, tr("command.ai.rewriteSelection"))) {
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
            });
        });
    }

    private void generate(String system, String user, AiService.Callbacks callbacks) {
        if (provider() == AiProvider.CODEX) {
            service.generateCodex(codexCommand(), model(), system, user, callbacks);
        } else {
            service.generate(provider(), endpoint(), apiKey(), model(), system, user, callbacks);
        }
    }

    private List<String> codexCommand() {
        return AcpAgentRegistry.commandFor(
                "codex", Map.of("codex", host.settings().getCodexAgentCommand()));
    }

    private String connectionSignature() {
        return provider() == AiProvider.CODEX
                ? "codex|" + codexCommand() + "|" + model()
                : provider() + "|" + endpoint() + "|" + apiKey() + "|" + model();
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
        busy = true;
        host.setStatus(statusMessage);
    }

    private void fail(String message) {
        busy = false;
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
        if (provider == AiProvider.CODEX) {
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
