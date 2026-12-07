package com.editora.lsp;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Function;

import javafx.application.Platform;

import com.editora.completion.CompletionEngine;
import com.editora.completion.CompletionResult;
import com.editora.completion.CompletionTrace;
import com.editora.completion.InlineSuggestion;
import com.editora.text.LinkedEditRanges;
import com.editora.text.LspTextEdit;
import com.editora.text.OccurrenceSpan;
import org.eclipse.lsp4j.CompletionContext;
import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionTriggerKind;
import org.eclipse.lsp4j.DocumentHighlightKind;
import org.eclipse.lsp4j.Hover;
import org.eclipse.lsp4j.InlineCompletionContext;
import org.eclipse.lsp4j.InlineCompletionTriggerKind;
import org.eclipse.lsp4j.MarkupKind;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.SelectedCompletionInfo;
import org.eclipse.lsp4j.SignatureHelp;
import org.eclipse.lsp4j.TextEdit;
import org.jspecify.annotations.Nullable;

/**
 * The requests that help while typing, for {@link LspManager}: completion and its lazy resolution, signature help,
 * document highlights, hover, and the trigger characters that fire them. Results reach their callbacks on the FX
 * thread; an unserved file answers empty.
 */
final class LspAssists {

    private final LspManager m;

    LspAssists(LspManager m) {
        this.m = m;
    }

    public void completion(Path file, int line, int character, Consumer<List<CompletionItem>> cb) {
        LanguageServerSession s = m.sessionFor(file);
        if (s == null) {
            cb.accept(List.of());
            return;
        }
        s.completion(LspManager.uri(file), new Position(line, character)).whenComplete((result, error) -> {
            List<CompletionItem> items = error == null ? CompletionMapper.itemsOf(result) : List.of();
            Platform.runLater(() -> cb.accept(items));
        });
    }

    /** Maps and ranks off FX; cancellation is wired to the original JSON-RPC future. */
    public Runnable completion(
            Path file,
            int line,
            int character,
            int triggerKind,
            @Nullable String triggerCharacter,
            Function<CompletionItem, @Nullable Runnable> onAccept,
            Consumer<CompletionResult> cb) {
        LanguageServerSession session = m.sessionFor(file);
        if (session == null) {
            cb.accept(CompletionResult.EMPTY);
            return () -> {};
        }
        var context = new CompletionContext(CompletionTriggerKind.forValue(triggerKind));
        context.setTriggerCharacter(triggerCharacter);
        long sent = CompletionTrace.now();
        String uri = LspManager.uri(file);
        var request = session.completion(uri, new Position(line, character), context);
        if (sent != 0) request.whenComplete((r, e) -> CompletionTrace.elapsed("server", sent));
        var cancelled = new AtomicBoolean();
        var companion = companionCompletion(uri, line, character, context);
        request.thenCombine(
                        companion.items(), (result, extra) -> java.util.Map.entry(Optional.ofNullable(result), extra))
                .whenCompleteAsync((both, error) -> {
                    if (cancelled.get()) return;
                    long mapping = CompletionTrace.now();
                    var result = both == null ? null : both.getKey().orElse(null);
                    var items = error == null && result != null
                            ? serverItems(session, file, line, character, result)
                            : List.<CompletionItem>of();
                    var extra = both == null ? List.<CompletionItem>of() : both.getValue();
                    if (!extra.isEmpty()) {
                        m.companions.rememberItems(uri, extra);
                        items = new ArrayList<>(items);
                        items.addAll(extra); // the primary's first: the companion's add to them
                    }
                    var mapped = CompletionEngine.sortLspByRelevance(CompletionMapper.map(items, onAccept));
                    boolean incomplete = error == null && incomplete(result);
                    var batch = new CompletionResult(mapped, incomplete);
                    CompletionTrace.elapsed("map-and-rank", mapping);
                    Platform.runLater(() -> {
                        if (!cancelled.get() && m.sessionFor(file) == session) cb.accept(batch);
                    });
                });
        return () -> {
            cancelled.set(true);
            request.cancel(true);
            companion.request().cancel(true); // the JSON-RPC future: its cancel is what reaches the server
        };
    }

    /** How long a completion waits for a document's companion server before going on with its primary's items. */
    static final long COMPANION_COMPLETION_MILLIS = 400;

    /**
     * How long it waits instead while the companion is slow (its last completion ran out of time, as it does while
     * the Spring Boot server indexes a project): the primary's items are not held back on every keystroke.
     */
    static final long SLOW_COMPANION_COMPLETION_MILLIS = 50;

    /** How long a companion counts as slow after a completion of it ran out of time. */
    static final long SLOW_COMPANION_NANOS = TimeUnit.SECONDS.toNanos(10);

    /** Until when each companion that ran out of time counts as slow ({@link System#nanoTime}). */
    private final Map<LanguageServerSession, Long> slowCompanions = Collections.synchronizedMap(new WeakHashMap<>());

    /** The marker a companion's completion gives when its wait runs out: compared by identity. */
    private static final List<CompletionItem> TIMED_OUT = new ArrayList<>(0);

    /** How long a completion waits for {@code companion} now. */
    long companionWaitMillis(LanguageServerSession companion) {
        Long until = slowCompanions.get(companion);
        if (until != null && System.nanoTime() - until < 0) {
            return SLOW_COMPANION_COMPLETION_MILLIS;
        }
        return COMPANION_COMPLETION_MILLIS;
    }

    /** A companion's completion: its items, never failing, and the request on the wire, for cancelling. */
    private record CompanionAsk(CompletableFuture<List<CompletionItem>> items, CompletableFuture<?> request) {}

    private static final CompanionAsk NO_COMPANION =
            new CompanionAsk(CompletableFuture.completedFuture(List.of()), CompletableFuture.completedFuture(null));

    /**
     * The items {@code uri}'s companion server offers at a position ({@link LspCompanions}), or none at once when it
     * has no companion. Never fails and never takes longer than {@link #companionWaitMillis}: the primary's items are
     * not held back by a slow or broken companion. A request that runs out of time is cancelled on the server
     * ({@code $/cancelRequest}), so a busy server's queue does not grow by one with every keystroke.
     */
    private CompanionAsk companionCompletion(String uri, int line, int character, CompletionContext context) {
        LanguageServerSession companion = m.companions.of(uri);
        if (companion == null) {
            return NO_COMPANION;
        }
        long wait = companionWaitMillis(companion);
        var request = companion.completion(uri, new Position(line, character), context);
        var items = request.handle(
                        (result, error) -> error == null ? CompletionMapper.itemsOf(result) : List.<CompletionItem>of())
                .completeOnTimeout(TIMED_OUT, wait, TimeUnit.MILLISECONDS)
                .thenApply(list -> {
                    if (list == TIMED_OUT) {
                        slowCompanions.put(companion, System.nanoTime() + SLOW_COMPANION_NANOS);
                        request.cancel(true);
                        return List.<CompletionItem>of();
                    }
                    slowCompanions.remove(companion); // answered in time: it is not slow (any more)
                    return list;
                });
        return new CompanionAsk(items, request);
    }

    /** The session that resolves {@code item} of {@code file}: its companion when the item came from there. */
    private @Nullable LanguageServerSession resolverOf(Path file, CompletionItem item) {
        String uri = LspManager.uri(file);
        LanguageServerSession companion = m.companions.of(uri);
        return companion != null && m.companions.ownsItem(uri, item) ? companion : m.sessionFor(file);
    }

    /**
     * The server's completion items at a position, as the server sent them (Bash's ranked, every item given the
     * server's commit characters), and whether the list is incomplete — what a guest of a shared file is sent, to map
     * on its side as {@link #completion} maps them here. FX thread; returns what cancels the request.
     */
    public Runnable completionItems(
            Path file,
            int line,
            int character,
            int triggerKind,
            @Nullable String triggerCharacter,
            java.util.function.BiConsumer<List<CompletionItem>, Boolean> cb) {
        LanguageServerSession session = m.sessionFor(file);
        if (session == null) {
            cb.accept(List.of(), false);
            return () -> {};
        }
        var context = new CompletionContext(CompletionTriggerKind.forValue(triggerKind));
        context.setTriggerCharacter(triggerCharacter);
        var request = session.completion(LspManager.uri(file), new Position(line, character), context);
        var cancelled = new AtomicBoolean();
        request.whenCompleteAsync((result, error) -> {
            if (cancelled.get()) return;
            var items = error == null ? serverItems(session, file, line, character, result) : List.<CompletionItem>of();
            boolean incomplete = error == null && incomplete(result);
            Platform.runLater(() -> {
                if (!cancelled.get()) cb.accept(items, incomplete);
            });
        });
        return () -> {
            cancelled.set(true);
            request.cancel(true);
        };
    }

    /** The items of a completion answer: Bash's ranked, and each given the server's commit characters. */
    private static List<CompletionItem> serverItems(
            LanguageServerSession session,
            Path file,
            int line,
            int character,
            org.eclipse.lsp4j.jsonrpc.messages.Either<List<CompletionItem>, org.eclipse.lsp4j.CompletionList> result) {
        var items = CompletionMapper.itemsOf(result);
        if (BashCompletions.SERVER_ID.equals(session.serverId())) {
            // ranked by the server's own categories, and variables only after `$`
            items = BashCompletions.adjust(
                    items, BashCompletions.lineBefore(session.documentSnapshot(LspManager.uri(file)), line, character));
        }
        var options =
                session.capabilities() == null ? null : session.capabilities().getCompletionProvider();
        if (options != null && options.getAllCommitCharacters() != null) {
            for (var item : items) {
                if (item != null && item.getCommitCharacters() == null)
                    item.setCommitCharacters(options.getAllCommitCharacters());
            }
        }
        return items;
    }

    private static boolean incomplete(
            org.eclipse.lsp4j.jsonrpc.messages.@Nullable Either<List<CompletionItem>, org.eclipse.lsp4j.CompletionList>
                    result) {
        return result != null
                && result.isRight()
                && result.getRight() != null
                && result.getRight().isIncomplete();
    }

    /**
     * Resolves {@code item} (for {@code file}) and delivers its {@code additionalTextEdits} — the extra
     * edits a completion implies, e.g. a TypeScript auto-import's {@code import} line — to {@code cb} on
     * the FX thread (empty list if none or unresolved).
     */
    public void resolveCompletion(Path file, CompletionItem item, Consumer<List<LspTextEdit>> cb) {
        LanguageServerSession s = item == null ? null : resolverOf(file, item);
        if (s == null || item == null) {
            Platform.runLater(() -> cb.accept(List.of()));
            return;
        }
        s.resolveCompletion(item).whenComplete((resolved, error) -> {
            List<LspTextEdit> edits = new ArrayList<>();
            CompletionItem use = error == null && resolved != null ? resolved : item;
            if (use.getAdditionalTextEdits() != null) {
                for (TextEdit e : use.getAdditionalTextEdits()) {
                    if (e != null && e.getRange() != null) {
                        edits.add(new LspTextEdit(
                                e.getRange().getStart().getLine(),
                                e.getRange().getStart().getCharacter(),
                                e.getRange().getEnd().getLine(),
                                e.getRange().getEnd().getCharacter(),
                                e.getNewText() == null ? "" : e.getNewText()));
                    }
                }
            }
            Platform.runLater(() -> cb.accept(edits));
        });
    }

    /**
     * Resolves the documentation for a completion item (the opaque {@code token} is the LSP
     * {@code CompletionItem} from {@link CompletionMapper}) and delivers its markdown/plain-text body to
     * {@code cb} on the FX thread — {@code null} when there is none. Short-circuits when the item already
     * carries its documentation (many servers send it eagerly), else issues {@code completionItem/resolve}.
     * Drives the IntelliJ-style documentation side-popup.
     */
    public void resolveCompletionDoc(Path file, Object token, Consumer<String> cb) {
        if (!(token instanceof CompletionItem item)) {
            Platform.runLater(() -> cb.accept(null));
            return;
        }
        String existing = documentationOf(item);
        LanguageServerSession s = resolverOf(file, item);
        if (existing != null || s == null) {
            Platform.runLater(() -> cb.accept(existing));
            return;
        }
        String before = item.getDetail();
        String fence = TypeScriptServer.SERVER_ID.equals(s.serverId()) ? "typescript" : "";
        s.resolveCompletion(item).whenComplete((resolved, error) -> {
            String doc = (error == null && resolved != null)
                    ? withResolvedDetail(before, resolved.getDetail(), documentationOf(resolved), fence)
                    : null;
            Platform.runLater(() -> cb.accept(doc));
        });
    }

    /**
     * {@code doc} led by the signature {@code completionItem/resolve} brought, as a fenced code block, when it says
     * more than the item's own detail ({@code before}): typescript-language-server puts a member's signature, and an
     * auto-import's "Auto import from './math.js'", only in the resolved {@code detail}, which the doc pane never
     * showed. Null when there is neither. Pure.
     */
    static @Nullable String withResolvedDetail(
            @Nullable String before, @Nullable String resolved, @Nullable String doc, String fence) {
        String detail = resolved == null ? "" : resolved.strip();
        if (detail.isEmpty() || detail.equals(before == null ? "" : before.strip())) {
            return doc;
        }
        String block = "```" + fence + "\n" + detail + "\n```";
        return doc == null || doc.isBlank() ? block : block + "\n\n" + doc;
    }

    /**
     * The item's documentation as Markdown for the doc popup, or null/blank → null. Text marked {@code plaintext}
     * is escaped first, as a hover's is, so a {@code *} or {@code <tag>} in it shows as written.
     */
    static @Nullable String documentationOf(CompletionItem item) {
        var doc = item.getDocumentation();
        if (doc == null) {
            return null;
        }
        var markup = doc.isRight() ? doc.getRight() : null;
        String s = doc.isLeft() ? doc.getLeft() : (markup == null ? null : markup.getValue());
        if (s == null || s.isBlank()) {
            return null;
        }
        return markup != null && MarkupKind.PLAINTEXT.equals(markup.getKind()) ? HoverMarkdown.escapePlainText(s) : s;
    }

    /** True if {@code file}'s server is ready and advertises signature help (#674). */
    public boolean supportsSignatureHelp(Path file) {
        LanguageServerSession s = m.sessionFor(file);
        return s != null && signatureHelpProvider(s.capabilities());
    }

    /** Pure: whether a server's capabilities include {@code signatureHelpProvider} (null-safe). */
    static boolean signatureHelpProvider(org.eclipse.lsp4j.@Nullable ServerCapabilities caps) {
        return caps != null && caps.getSignatureHelpProvider() != null;
    }

    /** The signature-help trigger characters {@code file}'s server advertised (usually {@code (} and
     *  {@code ,}), retrigger characters included; empty when not ready / none. */
    public Set<Character> signatureTriggerCharacters(Path file) {
        LanguageServerSession s = m.sessionFor(file);
        return s == null ? Set.of() : signatureTriggerCharsOf(s.capabilities());
    }

    /** Pure extraction of signature-help trigger + retrigger characters (null-safe). */
    static Set<Character> signatureTriggerCharsOf(org.eclipse.lsp4j.@Nullable ServerCapabilities caps) {
        if (caps == null || caps.getSignatureHelpProvider() == null) {
            return Set.of();
        }
        Set<Character> out = new HashSet<>();
        addFirstChars(out, caps.getSignatureHelpProvider().getTriggerCharacters());
        addFirstChars(out, caps.getSignatureHelpProvider().getRetriggerCharacters());
        return out;
    }

    private static void addFirstChars(Set<Character> out, List<String> tokens) {
        if (tokens != null) {
            for (String t : tokens) {
                if (t != null && !t.isEmpty()) {
                    out.add(t.charAt(0));
                }
            }
        }
    }

    /**
     * Requests signature help at a 0-based position; the raw lsp4j result (or null) arrives on the FX thread
     * — resolved for display via {@link SignatureFormat#resolve}. {@code triggerChar} is the character that
     * fired it ({@code null} = the explicit command), {@code retrigger} that a popup is already open (#725).
     */
    public void signatureHelp(
            Path file, int line, int character, String triggerChar, boolean retrigger, Consumer<SignatureHelp> cb) {
        signatureHelp(file, line, character, triggerChar, retrigger, null, cb);
    }

    public void signatureHelp(
            Path file,
            int line,
            int character,
            @Nullable String triggerChar,
            boolean retrigger,
            org.eclipse.lsp4j.@Nullable SignatureHelp activeHelp,
            Consumer<SignatureHelp> cb) {
        LanguageServerSession s = m.sessionFor(file);
        if (s == null) {
            Platform.runLater(() -> cb.accept(null));
            return;
        }
        String uri = LspManager.uri(file);
        // Never joined (the context differs call to call), but a newer request still cancels the older one:
        // the popup only ever takes the latest answer.
        m.latest.issue(
                uri,
                "signatureHelp",
                new Object(),
                true,
                () -> s.signatureHelp(uri, new Position(line, character), triggerChar, retrigger, activeHelp),
                (r, e) -> Platform.runLater(() -> cb.accept(e == null ? r : null)));
    }

    /** True if {@code file}'s server is ready and advertises document highlight (occurrences — #675). */
    public boolean supportsDocumentHighlight(Path file) {
        LanguageServerSession s = m.sessionFor(file);
        return s != null && documentHighlightProvider(s.capabilities());
    }

    /** Pure: whether a server's capabilities include {@code documentHighlightProvider} (null-safe). */
    static boolean documentHighlightProvider(org.eclipse.lsp4j.@Nullable ServerCapabilities caps) {
        if (caps == null) {
            return false;
        }
        var p = caps.getDocumentHighlightProvider();
        return p != null && (p.isRight() || Boolean.TRUE.equals(p.getLeft()));
    }

    /** Occurrences of the symbol at a 0-based position, mapped to neutral {@link OccurrenceSpan}s
     *  (Write kind flagged) and delivered on the FX thread — empty when unavailable (#675). */
    public void documentHighlights(Path file, int line, int character, Consumer<List<OccurrenceSpan>> cb) {
        LanguageServerSession s = m.sessionFor(file);
        if (s == null) {
            Platform.runLater(() -> cb.accept(List.of()));
            return;
        }
        String uri = LspManager.uri(file);
        Position at = new Position(line, character);
        m.latest.issue(
                uri,
                "documentHighlight",
                LspManager.stamp(s, uri, at),
                true,
                () -> s.documentHighlight(uri, at),
                (result, error) -> {
                    List<OccurrenceSpan> spans = new ArrayList<>();
                    if (error == null && result != null) {
                        for (var h : result) {
                            if (h == null || h.getRange() == null) {
                                continue;
                            }
                            var r = h.getRange();
                            spans.add(new OccurrenceSpan(
                                    r.getStart().getLine(),
                                    r.getStart().getCharacter(),
                                    r.getEnd().getLine(),
                                    r.getEnd().getCharacter(),
                                    h.getKind() == DocumentHighlightKind.Write));
                        }
                    }
                    Platform.runLater(() -> cb.accept(spans));
                });
    }

    /** True if {@code file}'s server is ready and offers ghost-text suggestions ({@code inlineCompletionProvider}). */
    public boolean supportsInlineCompletion(Path file) {
        LanguageServerSession s = m.sessionFor(file);
        return s != null && inlineCompletionProvider(s.capabilities());
    }

    /** Pure: whether a server's capabilities include {@code inlineCompletionProvider} (null-safe). */
    static boolean inlineCompletionProvider(org.eclipse.lsp4j.@Nullable ServerCapabilities caps) {
        if (caps == null) {
            return false;
        }
        var p = caps.getInlineCompletionProvider();
        return p != null && (p.isRight() || Boolean.TRUE.equals(p.getLeft()));
    }

    /**
     * Asks {@code file}'s server for ghost-text suggestions at a 0-based position ({@code textDocument/inlineCompletion}):
     * {@code invoked} for the explicit command, else after a typing pause; {@code selected} is the completion-list row
     * selected while the list is open. The suggestions reach {@code cb} on the FX thread, in the server's order; an
     * item's command runs after its accept — on the server when it lists it, in the editor ({@code editorCommand})
     * when it is one of the editor's own ({@code editor.action.triggerSuggest}…). The returned action cancels the
     * request ({@code $/cancelRequest}) and drops its answer.
     */
    public Runnable inlineCompletion(
            Path file,
            int line,
            int character,
            boolean invoked,
            InlineSuggestion.@Nullable Selected selected,
            Consumer<String> editorCommand,
            Consumer<List<InlineSuggestion>> cb) {
        LanguageServerSession s = m.sessionFor(file);
        if (s == null) {
            return () -> {};
        }
        var context = new InlineCompletionContext(
                invoked ? InlineCompletionTriggerKind.Invoked : InlineCompletionTriggerKind.Automatic);
        if (selected != null) {
            var r = selected.range();
            context.setSelectedCompletionInfo(new SelectedCompletionInfo(
                    new Range(
                            new Position(r.startLine(), r.startCharacter()),
                            new Position(r.endLine(), r.endCharacter())),
                    selected.text()));
        }
        var request = s.inlineCompletion(LspManager.uri(file), new Position(line, character), context);
        var cancelled = new AtomicBoolean();
        request.whenComplete((result, error) -> {
            if (cancelled.get()) {
                return;
            }
            List<InlineSuggestion> items = error != null
                    ? List.of()
                    : InlineCompletionMapper.map(result, command -> () -> {
                        String id = command.getCommand();
                        if (com.editora.completion.Completion.Protocol.editorCommand(id)) {
                            editorCommand.accept(id);
                        } else if (m.supportsCommand(file, id)) {
                            List<Object> args = command.getArguments() == null ? List.of() : command.getArguments();
                            m.executeCommand(file, id, args, (r, e) -> {});
                        }
                    });
            Platform.runLater(() -> {
                if (!cancelled.get() && m.sessionFor(file) == s) {
                    cb.accept(items);
                }
            });
        });
        return () -> {
            cancelled.set(true);
            request.cancel(true);
        };
    }

    /** True if {@code file}'s server is ready and advertises linked editing ranges (paired tag names). */
    public boolean supportsLinkedEditing(Path file) {
        LanguageServerSession s = m.sessionFor(file);
        return s != null && linkedEditingRangeProvider(s.capabilities());
    }

    /** Pure: whether a server's capabilities include {@code linkedEditingRangeProvider} (null-safe). */
    static boolean linkedEditingRangeProvider(org.eclipse.lsp4j.@Nullable ServerCapabilities caps) {
        if (caps == null) {
            return false;
        }
        var p = caps.getLinkedEditingRangeProvider();
        return p != null && (p.isRight() || Boolean.TRUE.equals(p.getLeft()));
    }

    /**
     * The ranges linked with the one at a 0-based position ({@code textDocument/linkedEditingRange}), delivered on
     * the FX thread: {@link LinkedEditRanges#NONE} when the server has none, failed, or sent fewer than two. A newer
     * ask for the same document cancels an unanswered older one, whose callback then never runs.
     */
    public void linkedEditingRanges(Path file, int line, int character, Consumer<LinkedEditRanges> cb) {
        LanguageServerSession s = m.sessionFor(file);
        if (s == null) {
            Platform.runLater(() -> cb.accept(LinkedEditRanges.NONE));
            return;
        }
        String uri = LspManager.uri(file);
        Position at = new Position(line, character);
        m.latest.issue(
                uri,
                "linkedEditingRange",
                LspManager.stamp(s, uri, at),
                true,
                () -> s.linkedEditingRange(uri, at),
                (result, error) -> {
                    LinkedEditRanges ranges = error == null ? linkedRanges(result) : LinkedEditRanges.NONE;
                    Platform.runLater(() -> cb.accept(ranges));
                });
    }

    /** Pure: a server's linked ranges as neutral spans; {@link LinkedEditRanges#NONE} for null or fewer than two. */
    static LinkedEditRanges linkedRanges(org.eclipse.lsp4j.@Nullable LinkedEditingRanges result) {
        if (result == null || result.getRanges() == null) {
            return LinkedEditRanges.NONE;
        }
        List<LinkedEditRanges.Span> spans = new ArrayList<>();
        for (var r : result.getRanges()) {
            if (r == null || r.getStart() == null || r.getEnd() == null) {
                return LinkedEditRanges.NONE; // a broken answer links nothing rather than a part of the pair
            }
            spans.add(new LinkedEditRanges.Span(
                    r.getStart().getLine(),
                    r.getStart().getCharacter(),
                    r.getEnd().getLine(),
                    r.getEnd().getCharacter()));
        }
        if (spans.size() < 2) {
            return LinkedEditRanges.NONE;
        }
        return new LinkedEditRanges(spans, result.getWordPattern());
    }

    public void hover(Path file, int line, int character, Consumer<String> cb) {
        hover(file, line, character, cb, failure -> cb.accept(""));
    }

    /**
     * As {@link #hover(Path, int, int, Consumer)}, but a request the server answered with a fault reaches
     * {@code onFailure} (with the server's message) instead of reading as "no documentation" — the one place
     * a user looks when hover does nothing. Both callbacks run on the FX thread.
     */
    public void hover(Path file, int line, int character, Consumer<String> cb, Consumer<String> onFailure) {
        hoverAt(file, null, line, character, cb, onFailure);
    }

    /** As above in {@code documentUri} (a {@code jdt://} library source; null for {@code anchor} itself). */
    public void hoverAt(
            Path anchor,
            @Nullable String documentUri,
            int line,
            int character,
            Consumer<String> cb,
            Consumer<String> onFailure) {
        LanguageServerSession s = m.sessionFor(anchor);
        if (s == null) {
            cb.accept("");
            return;
        }
        // The companion is asked at the same time; its answer follows the primary's (LspCompanions.hover).
        LanguageServerSession companionSession = documentUri == null ? m.companions.of(LspManager.uri(anchor)) : null;
        CompletableFuture<org.eclipse.lsp4j.Hover> companion = companionSession == null
                ? null
                : companionSession.hover(LspManager.uri(anchor), new Position(line, character));
        BashLsp.hoverDeadline(
                        s,
                        s.hover(
                                documentUri != null ? documentUri : LspManager.uri(anchor),
                                new Position(line, character)))
                .whenComplete((hover, error) -> {
                    String late = BashLsp.hoverTimedOut(s, error); // explainshell kept it waiting (B10)
                    if (late != null) {
                        Platform.runLater(() -> onFailure.accept(late));
                        return;
                    }
                    var fault = error == null ? null : RequestErrorTracker.responseError(error);
                    if (fault != null && RequestErrorTracker.serverFault(fault.getCode())) {
                        String why = RequestErrorTracker.describe(fault);
                        Platform.runLater(() -> onFailure.accept(why));
                        return;
                    }
                    String raw = error == null ? hoverText(hover) : "";
                    String text = LspServerRegistry.MAVEN_POM_SERVER_ID.equals(s.serverId())
                            ? MavenPomServer.fixHoverLinks(raw) // a plugin's "managed in" link
                            : raw;
                    if (documentUri == null && companion != null) {
                        companion
                                .handle((more, failed) -> failed == null ? hoverText(more) : "")
                                .completeOnTimeout("", COMPANION_COMPLETION_MILLIS, TimeUnit.MILLISECONDS)
                                .thenAccept(
                                        more -> Platform.runLater(() -> cb.accept(LspCompanions.hover(text, more))));
                        return;
                    }
                    Platform.runLater(() -> cb.accept(text));
                });
    }

    /**
     * The completion <em>trigger characters</em> {@code file}'s server advertised (e.g. {@code .} for Java,
     * {@code <} for HTML), or empty if the server isn't ready / advertises none. The editor fires LSP
     * completion when one of these is typed — so HTML/CSS/etc. complete like VS Code, not just on a word
     * prefix (see {@code EditorBuffer.setLspTriggerChars}).
     */
    public Set<Character> triggerCharacters(Path file) {
        LanguageServerSession s = m.sessionFor(file);
        return s == null ? Set.of() : triggerCharsOf(s.capabilities());
    }

    /** Pure extraction of completion trigger characters from a server's capabilities (null-safe). */
    static Set<Character> triggerCharsOf(org.eclipse.lsp4j.@Nullable ServerCapabilities caps) {
        if (caps == null || caps.getCompletionProvider() == null) {
            return Set.of();
        }
        List<String> triggers = caps.getCompletionProvider().getTriggerCharacters();
        if (triggers == null) {
            return Set.of();
        }
        Set<Character> out = new HashSet<>();
        for (String t : triggers) {
            if (t != null && !t.isEmpty()) {
                out.add(t.charAt(0));
            }
        }
        return out;
    }

    static String hoverText(Hover hover) {
        return HoverMarkdown.of(hover);
    }
}
