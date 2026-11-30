package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import javafx.animation.PauseTransition;
import javafx.util.Duration;

import com.editora.dap.DapManager;
import com.editora.dap.DapModels;
import com.editora.editor.EditorBuffer;
import com.editora.editor.debug.InlineValuesOverlay.Piece;
import com.editora.lsp.LspInlineValues.Span;
import com.editora.lsp.LspManager;
import org.fxmisc.richtext.CodeArea;
import org.jspecify.annotations.Nullable;

/**
 * The debugger's inline values from the file's language server ({@code textDocument/inlineValue}), where it offers
 * them, for {@link DebugCoordinator}: the server says which names on which lines are the stopped frame's variables
 * (or which text to show), and its answer is painted in place of Editora's own guess ({@code InlineValueScope}, which
 * reads scopes from the text). The guess is painted when the server answers null, fails, or is slow.
 *
 * <p>One request per stop, frame, refresh or stale view; each supersedes the last (and cancels it on the wire). An
 * answer is dropped when the stop, the frame or the document changed meanwhile. A {@link Span} is resolved off the
 * FX thread by the adapter: a variable lookup in the frame's scopes ({@code variables}, shared with the Variables
 * view per stop), an expression by {@code evaluate} with context {@code hover} — only an expression that evaluating
 * cannot change anything with ({@link TypeRenderers#safeToRepeat}), as nobody asked for it.
 */
final class ServerInlineValues {

    /** How long the guess waits for the server before it is painted anyway (the server's answer still replaces it). */
    static final Duration FALLBACK_AFTER = Duration.millis(1000);

    /** How long an edit or a scroll past the lines asked for waits before they are asked for again. */
    static final Duration ASK_AGAIN_AFTER = Duration.millis(300);

    /** The most expressions evaluated for one answer; the rest are not shown. */
    static final int MAX_EVALUATIONS = 40;

    /** The most lines one request covers, around the viewport. */
    static final int MAX_WINDOW_LINES = 400;

    /** The most scopes read for variable lookups (cheap ones only). */
    static final int MAX_SCOPES = 4;

    /** What the coordinator knows that this needs. */
    interface Host {
        DapManager dap();

        /** The focused session's stop count: an answer for an earlier stop is dropped. */
        int stopSerial();

        /** The frame the Variables view and the editor show (its id), -1 when none. */
        int selectedFrameId();

        /** Whether the focused session is the one the editor shows. */
        boolean shown();
    }

    /** One stop's inline values as asked: everything needed to ask again (an edit, a refresh) and to paint. */
    private record Ask(
            DapManager dap,
            DapModels.StackFrameInfo frame,
            List<DapModels.ScopeInfo> scopes,
            EditorBuffer buffer,
            Path file,
            Map<String, String> guess,
            int frameLine,
            int stopSerial) {}

    private final Host host;
    private final LspManager lsp;
    private int generation;
    private @Nullable CompletableFuture<?> inFlight;
    private @Nullable PauseTransition fallback;
    private @Nullable PauseTransition again;
    private @Nullable Ask last;

    ServerInlineValues(Host host, LspManager lsp) {
        this.host = host;
        this.lsp = lsp;
    }

    /** Whether {@code b}'s server computes inline values (and the buffer is one it can be asked about). */
    boolean offered(EditorBuffer b) {
        Path file = b.getPath();
        return file != null && !b.isNarrowed() && lsp.supportsInlineValues(file);
    }

    /**
     * Paints {@code frame}'s inline values in {@code b}: the server's when it answers, else {@code guess} (name →
     * value) as {@code setInlineValues} would. {@code frameLine} is the 0-based line the frame stopped on.
     */
    void show(
            DapModels.StackFrameInfo frame,
            List<DapModels.ScopeInfo> scopes,
            EditorBuffer b,
            Map<String, String> guess,
            int frameLine) {
        Path file = b.getPath();
        if (file == null) {
            b.setInlineValues(guess, frameLine);
            return;
        }
        last = new Ask(
                host.dap(), frame, List.copyOf(scopes), b, file, Map.copyOf(guess), frameLine, host.stopSerial());
        ask(last, true);
    }

    /** Forgets the stop: nothing in flight is painted, nothing is asked again. */
    void clear() {
        generation++;
        last = null;
        cancelInFlight();
        stop(fallback);
        stop(again);
    }

    /** {@code workspace/inlineValue/refresh} from {@code file}'s server: asked again when it is the file shown. */
    void refresh(Path file) {
        Ask a = last;
        if (a != null && a.file.equals(file) && current(a)) {
            ask(a, false);
        }
    }

    private void askAgainSoon() {
        Ask a = last;
        if (a == null) {
            return;
        }
        if (again == null) {
            again = new PauseTransition(ASK_AGAIN_AFTER);
        }
        PauseTransition t = again;
        t.setOnFinished(e -> {
            Ask now = last;
            if (now == a && current(a)) {
                ask(a, false);
            }
        });
        t.playFromStart();
    }

    /** Whether {@code a} is still the stop and frame shown. */
    private boolean current(Ask a) {
        return last == a
                && host.shown()
                && host.dap() == a.dap
                && a.dap.state() == DapManager.State.SUSPENDED
                && host.stopSerial() == a.stopSerial
                && host.selectedFrameId() == a.frame.id();
    }

    private void ask(Ask a, boolean newStop) {
        int gen = ++generation;
        cancelInFlight();
        stop(again);
        EditorBuffer b = a.buffer;
        CodeArea area = b.getArea();
        int lines = area.getParagraphs().size();
        if (lines == 0 || !offered(b)) {
            paintGuess(a);
            return;
        }
        int[] window = window(firstVisible(area), lastVisible(area), a.frameLine, lines);
        long version = b.docVersion();
        if (newStop) {
            // The guess waits a moment for the server, so a quick answer replaces it without a flash.
            if (fallback == null) {
                fallback = new PauseTransition(FALLBACK_AFTER);
            }
            PauseTransition t = fallback;
            t.setOnFinished(e -> {
                if (gen == generation && current(a)) {
                    paintGuess(a);
                }
            });
            t.playFromStart();
        }
        String lastLine = area.getParagraph(lines - 1).getText();
        inFlight = lsp.requestInlineValues(
                a.file,
                window[0],
                window[1],
                lines,
                lastLine.length(),
                a.frame.id(),
                a.frameLine,
                Math.max(0, a.frame.column() - 1),
                spans -> {
                    if (gen != generation || !current(a) || b.docVersion() != version) {
                        return; // another stop, frame or request, resumed, or the text edited meanwhile
                    }
                    inFlight = null;
                    if (spans == null) {
                        stop(fallback);
                        paintGuess(a); // the server answered nothing or failed: the guess stays
                        return;
                    }
                    resolve(a, spans, gen, version, window);
                });
    }

    private void resolve(Ask a, List<Span> spans, int gen, long version, int[] window) {
        CodeArea area = a.buffer.getArea();
        List<Resolved> out = new ArrayList<>();
        List<Span> lookups = new ArrayList<>();
        Map<String, List<Span>> expressions = new LinkedHashMap<>();
        for (Span span : spans) {
            if (span.line() < 0 || span.line() >= area.getParagraphs().size()) {
                continue;
            }
            switch (span.kind()) {
                case TEXT -> out.add(new Resolved(span, new Piece(null, span.text() == null ? "" : span.text())));
                case LOOKUP -> lookups.add(span);
                case EXPRESSION -> {
                    String expression = span.text() != null ? span.text() : textAt(area, span);
                    if (expression != null
                            && TypeRenderers.safeToRepeat(expression)
                            && (expressions.containsKey(expression) || expressions.size() < MAX_EVALUATIONS)) {
                        expressions
                                .computeIfAbsent(expression, k -> new ArrayList<>())
                                .add(span);
                    }
                }
            }
        }
        Runnable done = () -> {
            if (gen == generation && current(a) && a.buffer.docVersion() == version) {
                paint(a, out, window);
            }
        };
        int[] pending = {1 + expressions.size()};
        Runnable oneDone = () -> {
            if (--pending[0] == 0) {
                done.run();
            }
        };
        variables(a, lookups.isEmpty() ? List.of() : a.scopes, vars -> {
            for (Span span : lookups) {
                String name = span.text() != null ? span.text() : textAt(area, span);
                DapModels.VariableInfo v = name == null ? null : lookup(vars, name, span.caseSensitive());
                if (v != null) {
                    out.add(new Resolved(span, new Piece(v.name(), DebugValues.display(v.value()))));
                }
            }
            oneDone.run();
        });
        for (var e : expressions.entrySet()) {
            a.dap.evaluateHover(e.getKey(), a.frame.id(), value -> {
                if (value != null && !value.isBlank()) {
                    for (Span span : e.getValue()) {
                        out.add(new Resolved(span, new Piece(e.getKey(), DebugValues.display(value))));
                    }
                }
                oneDone.run();
            });
        }
    }

    /** A span and what to paint for it. */
    private record Resolved(Span span, Piece piece) {}

    /** The variables of the frame's cheap scopes, in scope order, read one after the other; then {@code cb}. */
    private static void variables(Ask a, List<DapModels.ScopeInfo> scopes, Consumer<List<DapModels.VariableInfo>> cb) {
        List<DapModels.ScopeInfo> cheap = scopes.stream()
                .filter(s -> !s.expensive() && s.variablesReference() > 0)
                .limit(MAX_SCOPES)
                .toList();
        List<DapModels.VariableInfo> all = new ArrayList<>();
        readScopes(a.dap, cheap, 0, all, cb);
    }

    private static void readScopes(
            DapManager dap,
            List<DapModels.ScopeInfo> scopes,
            int i,
            List<DapModels.VariableInfo> all,
            Consumer<List<DapModels.VariableInfo>> cb) {
        if (i == scopes.size()) {
            cb.accept(all);
            return;
        }
        dap.variables(scopes.get(i).variablesReference(), vars -> {
            all.addAll(vars);
            readScopes(dap, scopes, i + 1, all, cb);
        });
    }

    private void paint(Ask a, List<Resolved> resolved, int[] window) {
        stop(fallback);
        a.buffer.setInlineValues(a.guess, a.frameLine);
        a.buffer.setServerInlineValues(byLine(resolved), window[0], window[1], this::askAgainSoon);
    }

    private void paintGuess(Ask a) {
        a.buffer.setInlineValues(a.guess, a.frameLine);
    }

    private void cancelInFlight() {
        CompletableFuture<?> f = inFlight;
        inFlight = null;
        if (f != null) {
            f.cancel(true);
        }
    }

    private static void stop(@Nullable PauseTransition t) {
        if (t != null) {
            t.stop();
        }
    }

    // --- pure helpers ---------------------------------------------------------------------------------------------

    /** Pure: the pieces by line, each line's in column order, a piece repeated on a line shown once. */
    private static Map<Integer, List<Piece>> byLine(List<Resolved> resolved) {
        List<Resolved> sorted = new ArrayList<>(resolved);
        sorted.sort(Comparator.comparingInt((Resolved r) -> r.span().line())
                .thenComparingInt(r -> r.span().startColumn()));
        Map<Integer, List<Piece>> out = new HashMap<>();
        for (Resolved r : sorted) {
            List<Piece> line = out.computeIfAbsent(r.span().line(), k -> new ArrayList<>());
            if (!line.contains(r.piece())) {
                line.add(r.piece());
            }
        }
        return out;
    }

    /** Pure, for tests: {@link #byLine} over (span, piece) pairs. */
    static Map<Integer, List<Piece>> byLineForTest(List<Span> spans, List<Piece> pieces) {
        List<Resolved> resolved = new ArrayList<>();
        for (int i = 0; i < spans.size(); i++) {
            resolved.add(new Resolved(spans.get(i), pieces.get(i)));
        }
        return byLine(resolved);
    }

    /**
     * Pure: variable {@code name} among {@code vars} (scope order: the first match wins), compared with or without
     * case as the server asked; null when the frame has none.
     */
    static DapModels.@Nullable VariableInfo lookup(
            List<DapModels.VariableInfo> vars, String name, boolean caseSensitive) {
        for (DapModels.VariableInfo v : vars) {
            if (caseSensitive ? v.name().equals(name) : v.name().equalsIgnoreCase(name)) {
                return v;
            }
        }
        return null;
    }

    /**
     * Pure: the lines {@code [from, to]} (0-based, inclusive) to ask about: the viewport {@code [first, last]} and as
     * much again either side, when the stop line is in it; else lines around the stop (the editor is about to scroll
     * there). At most {@link #MAX_WINDOW_LINES}, within a document of {@code lines} lines.
     */
    static int[] window(int first, int last, int frameLine, int lines) {
        int maxLine = Math.max(0, lines - 1);
        int from;
        int to;
        if (first >= 0 && last >= first && frameLine >= first && frameLine <= last) {
            int pad = Math.min(last - first + 1, MAX_WINDOW_LINES / 4);
            from = first - pad;
            to = last + pad;
        } else {
            from = frameLine - MAX_WINDOW_LINES / 2;
            to = frameLine + MAX_WINDOW_LINES / 4;
        }
        if (to - from + 1 > MAX_WINDOW_LINES) {
            from = Math.max(from, frameLine - MAX_WINDOW_LINES / 2);
            to = from + MAX_WINDOW_LINES - 1;
        }
        return new int[] {Math.max(0, Math.min(from, maxLine)), Math.max(0, Math.min(to, maxLine))};
    }

    /** The document's text over a one-line {@code span} (a lookup or expression named by its place); null if none. */
    private static @Nullable String textAt(CodeArea area, Span span) {
        if (span.endLine() != span.line()) {
            return null;
        }
        String text = area.getParagraph(span.line()).getText();
        int from = Math.min(span.startColumn(), text.length());
        int to = Math.min(Math.max(from, span.endColumn()), text.length());
        String s = text.substring(from, to).strip();
        return s.isEmpty() ? null : s;
    }

    private static int firstVisible(CodeArea area) {
        try {
            return area.firstVisibleParToAllParIndex();
        } catch (RuntimeException e) {
            return -1; // not laid out yet
        }
    }

    private static int lastVisible(CodeArea area) {
        try {
            return area.lastVisibleParToAllParIndex();
        } catch (RuntimeException e) {
            return -1;
        }
    }
}
