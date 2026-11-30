package com.editora.editor.undo;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javafx.application.Platform;

import com.editora.testkit.PropertyRuns;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.undo.UndoManager;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Randomized model-based tests of the editor's undo history ({@link CompletionUndoFactory#forDocument}, the manager
 * every buffer gets) on a real {@link CodeArea}: random edits, multi-caret edits, grouped edits, undos and redos,
 * checked against a model that is just the list of texts the document has had.
 *
 * <p>Each case prints its seed when it fails; replay it with {@code -Deditora.propertySeed=<seed>}, and run more
 * cases with {@code -Deditora.propertyCases=<n>} ({@link PropertyRuns}).
 */
@Tag("fx")
class UndoRedoPropertyFxTest {

    private static final int CASES = 120;
    private static final int OPS = 40;
    /** What {@code BufferUndo} gives a buffer. */
    private static final int CAPACITY = 300;

    private static final String[] PIECES = {"a", "bc", " ", "\n", "\t", "é", "\uD83D\uDE00", "x\ny"};

    enum Kind {
        INSERT,
        DELETE,
        REPLACE,
        MULTI,
        SPAN,
        COMPLETION_GROUP,
        UNDO,
        REDO
    }

    /** One operation; positions are taken modulo the text length when it runs, so any sub-list is a valid case. */
    record Op(Kind kind, int a, int b, long sub, String s) {
        @Override
        public String toString() {
            return switch (kind) {
                case UNDO, REDO -> kind.name().toLowerCase(java.util.Locale.ROOT);
                case MULTI, SPAN, COMPLETION_GROUP -> kind.name().toLowerCase(java.util.Locale.ROOT) + "(" + sub + ")";
                default -> kind.name().toLowerCase(java.util.Locale.ROOT) + "(" + a + "," + b + "," + quote(s) + ")";
            };
        }
    }

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    /**
     * Every edit is its own undo step (merging prevented): after each undo and redo the text is exactly the state
     * the model says, undo and redo answer false exactly when there is nothing to undo or redo, and a new edit
     * after undos drops what could have been redone.
     */
    @Test
    void undoAndRedoStepThroughTheTextsTheDocumentHad() throws Exception {
        runOnFx(() -> PropertyRuns.check("undo/redo steps", CASES, r -> {
            String initial = randomText(r);
            List<Op> ops = randomOps(r, true);
            return new PropertyRuns.Case<>(quote(initial), ops, list -> stepwise(initial, list));
        }));
    }

    /**
     * With merging left on, as typing has it: undoing everything gives back the original text, redoing everything
     * gives the final text, and every text on the way is one the document had, in order.
     */
    @Test
    void undoingEverythingGivesTheOriginalAndRedoingEverythingTheFinalText() throws Exception {
        runOnFx(() -> PropertyRuns.check("undo all / redo all", CASES, r -> {
            String initial = randomText(r);
            List<Op> ops = randomOps(r, false);
            return new PropertyRuns.Case<>(quote(initial), ops, list -> allTheWay(initial, list));
        }));
    }

    // --- the runs ------------------------------------------------------------------------------------------------

    private static @Nullable String stepwise(String initial, List<Op> ops) {
        CodeArea area = area(initial);
        UndoManager<?> undo = area.getUndoManager();
        List<String> states = new ArrayList<>(List.of(initial));
        int at = 0;
        for (int i = 0; i < ops.size(); i++) {
            Op op = ops.get(i);
            String before = area.getText();
            switch (op.kind) {
                case UNDO -> {
                    boolean did = undo.undo();
                    trace("undo " + did + " -> " + quote(area.getText()));
                    if (did != (at > 0)) {
                        return "op #" + i + " undo returned " + did + " with " + at + " step(s) to undo";
                    }
                    at = did ? at - 1 : at;
                }
                case REDO -> {
                    boolean did = undo.redo();
                    if (did != (at < states.size() - 1)) {
                        return "op #" + i + " redo returned " + did + " with " + (states.size() - 1 - at)
                                + " step(s) to redo";
                    }
                    at = did ? at + 1 : at;
                }
                default -> {
                    String expected = edit(area, op);
                    undo.preventMerge();
                    if (!expected.equals(area.getText())) {
                        return "op #" + i + " " + op + " on " + quote(before) + ": expected " + quote(expected)
                                + ", got " + quote(area.getText());
                    }
                    if (!expected.equals(before)) {
                        states.subList(at + 1, states.size()).clear();
                        states.add(expected);
                        at++;
                    }
                }
            }
            if (!states.get(at).equals(area.getText())) {
                return "op #" + i + " " + op + ": expected " + quote(states.get(at)) + ", got " + quote(area.getText())
                        + " (history " + states.size() + ", at " + at + ")";
            }
        }
        return null;
    }

    private static @Nullable String allTheWay(String initial, List<Op> ops) {
        CodeArea area = area(initial);
        UndoManager<?> undo = area.getUndoManager();
        List<String> states = new ArrayList<>(List.of(initial));
        for (Op op : ops) {
            String before = area.getText();
            String expected = edit(area, op);
            if (!expected.equals(area.getText())) {
                return op + " on " + quote(before) + ": expected " + quote(expected) + ", got " + quote(area.getText());
            }
            if (!expected.equals(before)) {
                states.add(expected);
            }
        }
        String last = area.getText();
        int seen = states.size() - 1;
        int undos = 0;
        while (undo.undo()) {
            undos++;
            int found = states.subList(0, seen).lastIndexOf(area.getText());
            if (found < 0 || undos > states.size()) {
                return "undo #" + undos + " gave " + quote(area.getText()) + ", not an earlier text of the document";
            }
            seen = found;
        }
        if (!initial.equals(area.getText())) {
            return "after " + undos + " undos: expected the original " + quote(initial) + ", got "
                    + quote(area.getText());
        }
        int redos = 0;
        seen = 0;
        while (undo.redo()) {
            redos++;
            int found = states.subList(seen + 1, states.size()).indexOf(area.getText());
            if (found < 0 || redos > undos) {
                return "redo #" + redos + " gave " + quote(area.getText()) + ", not a later text of the document";
            }
            seen += found + 1;
        }
        if (redos != undos || !last.equals(area.getText())) {
            return "after " + redos + " redos (of " + undos + " undos): expected the final " + quote(last) + ", got "
                    + quote(area.getText());
        }
        return null;
    }

    private static final boolean TRACE = Boolean.getBoolean("editora.propertyTrace");

    private static void trace(String what) {
        if (TRACE) {
            System.out.println("[trace] " + what);
        }
    }

    /** Applies an edit operation to the area and returns the text the model expects afterwards. */
    private static String edit(CodeArea area, Op op) {
        String result = editUntraced(area, op);
        trace(op + " -> " + quote(area.getText()));
        return result;
    }

    private static String editUntraced(CodeArea area, Op op) {
        String text = area.getText();
        int len = text.length();
        int x = op.a % (len + 1);
        int y = op.b % (len + 1);
        int from = Math.min(x, y);
        int to = Math.max(x, y);
        switch (op.kind) {
            case INSERT -> {
                area.insertText(x, op.s);
                return text.substring(0, x) + op.s + text.substring(x);
            }
            case DELETE -> {
                area.deleteText(from, to);
                return text.substring(0, from) + text.substring(to);
            }
            case REPLACE -> {
                area.replaceText(from, to, op.s);
                return text.substring(0, from) + op.s + text.substring(to);
            }
            case MULTI -> {
                // Disjoint replacements in old-text offsets, ascending, as multi-caret edits make them.
                List<int[]> spans = spans(text, op.sub);
                List<String> with = new ArrayList<>();
                SplittableRandom r = new SplittableRandom(op.sub ^ 0x5DEECE66DL);
                for (int k = 0; k < spans.size(); k++) {
                    with.add(PIECES[r.nextInt(PIECES.length)]);
                }
                var change = area.createMultiChange(spans.size());
                StringBuilder model = new StringBuilder(text);
                for (int k = 0; k < spans.size(); k++) {
                    change.replaceText(spans.get(k)[0], spans.get(k)[1], with.get(k));
                    trace("  multi replace(" + spans.get(k)[0] + "," + spans.get(k)[1] + "," + quote(with.get(k))
                            + ")");
                }
                for (int k = spans.size() - 1; k >= 0; k--) {
                    model.replace(spans.get(k)[0], spans.get(k)[1], with.get(k));
                }
                if (!model.toString().equals(text)) {
                    change.commit();
                    return model.toString();
                }
                return text; // every replacement an identity: nothing to commit
            }
            default -> {
                // A few edits made as one undo step: a span (a command's edits), or a completion's group.
                Runnable end = op.kind == Kind.SPAN
                        ? CompletionUndoManager.beginSpan(area, null)
                        : CompletionUndoManager.begin(area, null);
                SplittableRandom r = new SplittableRandom(op.sub);
                String model = text;
                int edits = 1 + r.nextInt(3);
                for (int k = 0; k < edits; k++) {
                    int at = r.nextInt(model.length() + 1);
                    int until = Math.min(model.length(), at + r.nextInt(3));
                    String s = PIECES[r.nextInt(PIECES.length)];
                    area.replaceText(at, until, s);
                    trace("  group replace(" + at + "," + until + "," + quote(s) + ") on " + quote(model));
                    model = model.substring(0, at) + s + model.substring(until);
                }
                if (model.equals(text)) {
                    // Edits that put the text back are still a step, one the model cannot see: make it visible.
                    area.insertText(0, "a");
                    model = "a" + model;
                }
                end.run();
                return model;
            }
        }
    }

    private static List<int[]> spans(String text, long seed) {
        SplittableRandom r = new SplittableRandom(seed);
        int n = 1 + r.nextInt(3);
        int[] points = new int[n * 2];
        for (int i = 0; i < points.length; i++) {
            points[i] = r.nextInt(text.length() + 1);
        }
        java.util.Arrays.sort(points);
        List<int[]> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            out.add(new int[] {points[2 * i], points[2 * i + 1]});
        }
        return out;
    }

    private static CodeArea area(String initial) {
        CodeArea area = new CodeArea(initial);
        area.setUndoManager(CompletionUndoFactory.forDocument(area, () -> area, CAPACITY, UndoMerge.PAUSE));
        return area;
    }

    private static List<Op> randomOps(SplittableRandom r, boolean withUndo) {
        List<Op> ops = new ArrayList<>();
        Kind[] kinds = Kind.values();
        for (int i = 0; i < OPS; i++) {
            Kind kind = kinds[r.nextInt(withUndo ? kinds.length : kinds.length - 2)];
            String s = PIECES[r.nextInt(PIECES.length)];
            ops.add(new Op(kind, r.nextInt(1 << 20), r.nextInt(1 << 20), r.nextLong(), s));
        }
        return ops;
    }

    private static String randomText(SplittableRandom r) {
        StringBuilder sb = new StringBuilder();
        int pieces = r.nextInt(12);
        for (int i = 0; i < pieces; i++) {
            sb.append(PIECES[r.nextInt(PIECES.length)]);
        }
        return sb.toString();
    }

    private static String quote(String s) {
        return '"' + s.replace("\\", "\\\\").replace("\n", "\\n").replace("\t", "\\t") + '"';
    }

    private static void runOnFx(Runnable task) throws Exception {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                task.run();
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                done.countDown();
            }
        });
        assertTrue(done.await(120, TimeUnit.SECONDS), "FX task timed out");
        if (failure.get() instanceof Error e) {
            throw e;
        }
        if (failure.get() instanceof Exception e) {
            throw e;
        }
    }
}
