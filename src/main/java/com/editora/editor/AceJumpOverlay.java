package com.editora.editor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;

import com.editora.editops.AceLabels;
import org.fxmisc.richtext.CodeArea;
import org.jspecify.annotations.Nullable;

/**
 * AceJump (avy-goto-char): press the trigger, type a character, and a short label is drawn over every
 * visible occurrence; type the label to move the caret there. {@code Esc}/{@code C-g} cancels.
 *
 * <p>Modal: while active it owns the editor's keys (consumes {@code KEY_TYPED}/{@code KEY_PRESSED} on
 * the {@link CodeArea} so nothing is inserted and no chord fires, plus the {@code editora.ownsKeys}
 * property). A mouse-transparent {@link Canvas} draws the labels; visible-only; scrolling cancels.
 */
final class AceJumpOverlay extends Region implements SecondaryPane.Followed, TabSurface {

    /**
     * A jump label: the theme's accent as a pill, in whichever of black or white reads on it (not peach: amber means
     * a warning, ICON-18). The theme's, through {@link OverlayPalette}, re-read on a theme change.
     */
    private OverlayPalette.Colors colors = OverlayPalette.of(Color.WHITE);

    private final CodeArea area;
    private Canvas canvas = new Canvas(1, 1);
    private final Font font = Font.font("monospace", FontWeight.BOLD, 12);
    private final Map<String, Integer> labelToOffset = new LinkedHashMap<>();

    private boolean active;
    private boolean awaitingChar;
    private String typed = "";
    private boolean redrawPending;
    /** Runs the repaint after the layout pass, and looks again after it (see {@link AfterLayoutPaint}). */
    private final AfterLayoutPaint afterLayout;
    /** False while this overlay's tab is in the background — see {@link #setRenderingActive}. */
    private boolean rendering = true;
    /** The overlay of the split's second view; a jump started while that view has focus runs there. */
    private @Nullable AceJumpOverlay follower;

    AceJumpOverlay(CodeArea area) {
        this.area = area;
        this.afterLayout = new AfterLayoutPaint(
                this,
                area,
                () -> {
                    redrawPending = false;
                    redraw();
                },
                this::drawable);
        getStyleClass().add("acejump-overlay");
        setMouseTransparent(true);
        setVisible(false);
        getChildren().add(canvas);
        OverlayPalette.track(area, getChildren(), palette -> colors = palette);
        // Scrolling/edits move offsets out from under the labels — cancel rather than mis-jump.
        area.viewportDirtyEvents().subscribe(ignore -> {
            if (active && !awaitingChar) {
                exit();
            }
        });
        area.addEventFilter(KeyEvent.KEY_PRESSED, this::onKeyPressed);
        area.addEventFilter(KeyEvent.KEY_TYPED, this::onKeyTyped);
    }

    /** Jump labels for a split's second {@code view}. */
    @Override
    public AceJumpOverlay follower(CodeArea view) {
        follower = new AceJumpOverlay(view);
        follower.setRenderingActive(rendering);
        return follower;
    }

    /**
     * A jump cannot outlive its tab's time on screen: hiding the tab ends it and releases the canvas (the
     * labels are drawn for one viewport, and the keys must not stay owned on a tab the user cannot see).
     * Driven by {@code EditorBuffer.setRenderingActive}.
     */
    @Override
    public void setRenderingActive(boolean on) {
        if (follower != null) {
            follower.setRenderingActive(on);
        }
        if (rendering == on) {
            return;
        }
        rendering = on;
        if (on) {
            requestLayout();
        } else {
            if (active) {
                exit();
            }
            canvas = CanvasGuards.released(canvas, getChildren());
        }
    }

    /** Whether there are labels to paint; the canvas is 1x1 (no viewport texture) whenever there are not. */
    private boolean drawable() {
        return active && !awaitingChar && rendering;
    }

    /** Begins AceJump: the next typed character chooses the targets. */
    void start() {
        if (follower != null && follower.area.isFocused()) {
            follower.start();
            return;
        }
        if (active) {
            return;
        }
        active = true;
        awaitingChar = true;
        typed = "";
        labelToOffset.clear();
        setVisible(true);
        area.getProperties().put("editora.ownsKeys", Boolean.TRUE);
    }

    /** Begins AceJump line-mode (avy-goto-line): every visible line is labeled immediately (no char step);
     *  typing a label jumps the caret to that line's first non-whitespace character. */
    void startLine() {
        if (follower != null && follower.area.isFocused()) {
            follower.startLine();
            return;
        }
        startLabeled(this::visibleLineStarts);
    }

    /** Begins AceJump word-mode (avy-goto-word-0, Vim easymotion's {@code w}): every visible word's start is labeled
     *  at once; typing a label jumps the caret there. */
    void startWord() {
        if (follower != null && follower.area.isFocused()) {
            follower.startWord();
            return;
        }
        startLabeled(this::visibleWordStarts);
    }

    /** Labels {@code targets} at once (no char step); one target is jumped to straight away. */
    private void startLabeled(java.util.function.Supplier<List<Integer>> targets) {
        if (active) {
            return;
        }
        active = true;
        typed = "";
        labelToOffset.clear();
        setVisible(true);
        area.getProperties().put("editora.ownsKeys", Boolean.TRUE);
        List<Integer> offsets = targets.get();
        if (offsets.isEmpty()) {
            exit();
            return;
        }
        if (offsets.size() == 1) {
            jump(offsets.get(0));
            return;
        }
        List<String> labels = AceLabels.labels(offsets.size(), AceLabels.DEFAULT_ALPHABET);
        for (int i = 0; i < labels.size(); i++) {
            labelToOffset.put(labels.get(i), offsets.get(i));
        }
        awaitingChar = false; // labels are already assigned — skip the char-selection step
        scheduleRedraw();
    }

    private void exit() {
        active = false;
        awaitingChar = false;
        typed = "";
        labelToOffset.clear();
        area.getProperties().remove("editora.ownsKeys");
        setVisible(false);
        canvas = CanvasGuards.released(canvas, getChildren()); // nothing to show: no viewport texture either
    }

    private void onKeyPressed(KeyEvent e) {
        if (!active) {
            return;
        }
        if (e.getCode() == KeyCode.ESCAPE || (e.getCode() == KeyCode.G && e.isControlDown())) {
            exit();
        }
        e.consume(); // block caret movement / chords while modal; characters arrive via KEY_TYPED
    }

    private void onKeyTyped(KeyEvent e) {
        if (!active) {
            return;
        }
        e.consume();
        String s = e.getCharacter();
        if (s == null || s.isEmpty() || s.charAt(0) < 0x20) {
            return;
        }
        char c = s.charAt(0);
        if (awaitingChar) {
            chooseTargets(c);
        } else {
            typeLabel(c);
        }
    }

    private void chooseTargets(char c) {
        List<Integer> offsets = visibleOccurrences(c);
        if (offsets.isEmpty()) {
            exit();
            return;
        }
        if (offsets.size() == 1) {
            jump(offsets.get(0));
            return;
        }
        List<String> labels = AceLabels.labels(offsets.size(), AceLabels.DEFAULT_ALPHABET);
        labelToOffset.clear();
        for (int i = 0; i < labels.size(); i++) {
            labelToOffset.put(labels.get(i), offsets.get(i));
        }
        awaitingChar = false;
        typed = "";
        scheduleRedraw();
    }

    private void typeLabel(char c) {
        typed += Character.toLowerCase(c);
        Integer exact = labelToOffset.get(typed);
        if (exact != null) {
            jump(exact);
            return;
        }
        boolean anyPrefix = labelToOffset.keySet().stream().anyMatch(k -> k.startsWith(typed));
        if (!anyPrefix) {
            exit();
            return;
        }
        scheduleRedraw();
    }

    private void jump(int offset) {
        exit();
        area.moveTo(offset);
        area.requestFollowCaret();
        area.requestFocus();
    }

    private List<Integer> visibleOccurrences(char c) {
        List<Integer> out = new ArrayList<>();
        try {
            int total = area.getParagraphs().size();
            int first = Math.max(0, area.firstVisibleParToAllParIndex());
            int last = Math.min(total - 1, area.lastVisibleParToAllParIndex());
            char target = Character.toLowerCase(c);
            for (int p = first; p <= last; p++) {
                if (area.isFolded(p)) {
                    continue;
                }
                String line = area.getParagraph(p).getText();
                for (int i = 0; i < line.length(); i++) {
                    if (Character.toLowerCase(line.charAt(i)) == target) {
                        out.add(area.getAbsolutePosition(p, i));
                    }
                }
            }
        } catch (RuntimeException ignored) {
            // viewport mid-layout
        }
        return out;
    }

    /** The start of every word on the visible, unfolded lines (a letter, digit or _ after anything else). */
    private List<Integer> visibleWordStarts() {
        List<Integer> out = new ArrayList<>();
        try {
            int total = area.getParagraphs().size();
            int first = Math.max(0, area.firstVisibleParToAllParIndex());
            int last = Math.min(total - 1, area.lastVisibleParToAllParIndex());
            for (int p = first; p <= last; p++) {
                if (area.isFolded(p)) {
                    continue;
                }
                int base = area.getAbsolutePosition(p, 0);
                for (int col : wordStarts(area.getParagraph(p).getText())) {
                    out.add(base + col);
                }
            }
        } catch (RuntimeException ignored) {
            // viewport mid-layout
        }
        return out;
    }

    /** The columns where words start in {@code line}. Pure. */
    static List<Integer> wordStarts(String line) {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            boolean word = Character.isLetterOrDigit(c) || c == '_';
            char before = i == 0 ? ' ' : line.charAt(i - 1);
            if (word && !(Character.isLetterOrDigit(before) || before == '_')) {
                out.add(i);
            }
        }
        return out;
    }

    /** The offset of the first non-whitespace character of each visible, non-folded line (line start for a
     *  blank/all-whitespace line) — the jump targets for line-mode. */
    private List<Integer> visibleLineStarts() {
        List<Integer> out = new ArrayList<>();
        try {
            int total = area.getParagraphs().size();
            int first = Math.max(0, area.firstVisibleParToAllParIndex());
            int last = Math.min(total - 1, area.lastVisibleParToAllParIndex());
            for (int p = first; p <= last; p++) {
                if (area.isFolded(p)) {
                    continue;
                }
                String line = area.getParagraph(p).getText();
                int col = 0;
                while (col < line.length() && Character.isWhitespace(line.charAt(col))) {
                    col++;
                }
                out.add(area.getAbsolutePosition(p, Math.min(col, line.length())));
            }
        } catch (RuntimeException ignored) {
            // viewport mid-layout
        }
        return out;
    }

    @Override
    protected void layoutChildren() {
        canvas.relocate(0, 0);
        if (!drawable()) {
            return; // stay 1x1 / no texture while idle (the usual state) or backgrounded
        }
        CanvasGuards.fit(this, canvas);
        scheduleRedraw();
    }

    private void scheduleRedraw() {
        if (!drawable() || redrawPending) {
            return;
        }
        redrawPending = true;
        afterLayout.request();
    }

    private void redraw() {
        GraphicsContext g = canvas.getGraphicsContext2D();
        g.clearRect(0, 0, canvas.getWidth(), canvas.getHeight());
        if (!drawable() || !CanvasGuards.paintable(getWidth(), getHeight())) {
            CanvasGuards.shrink(canvas);
            return;
        }
        CanvasGuards.fit(this, canvas); // grown here as well: labels are assigned without a layout pass
        double w = canvas.getWidth();
        double h = canvas.getHeight();
        g.setFont(font);
        for (Map.Entry<String, Integer> entry : labelToOffset.entrySet()) {
            String label = entry.getKey();
            if (!label.startsWith(typed)) {
                continue;
            }
            Bounds b = labelBounds(entry.getValue());
            if (b == null || b.getMaxX() < 0 || b.getMinX() > w || b.getMaxY() < 0 || b.getMinY() > h) {
                continue;
            }
            double pillW = label.length() * 8.0 + 6;
            g.setFill(colors.jumpPill());
            g.fillRoundRect(b.getMinX(), b.getMinY(), pillW, b.getHeight(), 4, 4);
            g.setFill(colors.jumpInk());
            g.fillText(label, b.getMinX() + 3, b.getMinY() + b.getHeight() * 0.78);
        }
    }

    /**
     * Where the label for the target at offset {@code at} goes, in canvas coordinates.
     *
     * <p>A line-mode target on the document's last line can be the end of the document, where there is no
     * character to its right. Asking {@code getCharacterBoundsOnScreen} for that empty range makes
     * RichTextFX build a throwaway {@code CaretNode} whose blink timer is never stopped — one leaked pulse
     * receiver per repaint. So, as {@code BufferRuler.caretBounds} does, the last character's right edge is
     * measured instead, and an empty last line takes its row from the paragraph and its x from the text's
     * left edge.
     */
    private @Nullable Bounds labelBounds(int at) {
        if (at < area.getLength()) {
            return toLocal(area.getCharacterBoundsOnScreen(at, at + 1).orElse(null));
        }
        int last = area.getParagraphs().size() - 1;
        if (area.getParagraphLength(last) > 0) {
            Bounds b = toLocal(area.getCharacterBoundsOnScreen(at - 1, at).orElse(null));
            return b == null ? null : new BoundingBox(b.getMaxX(), b.getMinY(), 0, b.getHeight());
        }
        Bounds row = toLocal(area.getParagraphBoundsOnScreen(last).orElse(null));
        double x = textLeftX();
        return row == null || Double.isNaN(x) ? null : new BoundingBox(x, row.getMinY(), 0, row.getHeight());
    }

    /** The canvas x of the text's left edge, from the first character of a visible non-empty line (or NaN). */
    private double textLeftX() {
        try {
            int first = Math.max(0, area.firstVisibleParToAllParIndex());
            int last = Math.min(area.getParagraphs().size() - 1, area.lastVisibleParToAllParIndex());
            for (int p = first; p <= last; p++) {
                if (!area.isFolded(p) && area.getParagraphLength(p) > 0) {
                    int abs = area.getAbsolutePosition(p, 0);
                    Bounds b = toLocal(
                            area.getCharacterBoundsOnScreen(abs, abs + 1).orElse(null));
                    if (b != null) {
                        return b.getMinX();
                    }
                }
            }
        } catch (RuntimeException ignored) {
            // viewport mid-layout
        }
        return Double.NaN;
    }

    private @Nullable Bounds toLocal(@Nullable Bounds screen) {
        return screen == null ? null : canvas.screenToLocal(screen);
    }
}
