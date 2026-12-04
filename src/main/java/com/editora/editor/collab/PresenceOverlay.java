package com.editora.editor.collab;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Bounds;
import javafx.geometry.VPos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.util.Duration;

import com.editora.collab.Selection;
import com.editora.editor.AfterLayoutPaint;
import com.editora.editor.CanvasGuards;
import com.editora.editor.SecondaryPane;
import com.editora.editor.TabSurface;
import com.editora.editor.ThemeProbes;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.model.TwoDimensional.Bias;
import org.jspecify.annotations.Nullable;

/**
 * Other people in a live-collaboration session, drawn over the text: each one's selections as a tint in their
 * colour, their carets as a bar, a name flag over their main caret while they are active, text they just typed
 * washed in their colour and fading out, and a tick at the right edge on the line each one is on.
 *
 * <p>A mouse-transparent canvas the size of the viewport, painted once per pulse after layout
 * ({@link AfterLayoutPaint}), visible paragraphs only, released to 1×1 while nobody else is in the session. A
 * {@link Timeline} ticks ten times a second only while a flag or a wash is fading.
 */
public final class PresenceOverlay extends Region implements SecondaryPane.Followed, TabSurface {

    /** How long a name flag stays up after its owner last typed or moved (Settings → Collaboration). */
    private static volatile long flagMillis = 3_000;
    /** How long text someone else typed stays washed in their colour (Settings → Collaboration). */
    private static volatile long washMillis = 2_500;

    /** Sets how long name flags stay up and the wash lasts, in milliseconds, for every overlay. */
    public static void setTimings(long flag, long wash) {
        flagMillis = Math.max(0, flag);
        washMillis = Math.max(0, wash);
    }

    static long flagMillis() {
        return flagMillis;
    }

    static long washMillis() {
        return washMillis;
    }

    private static final Font FLAG_FONT = Font.font(11);

    /**
     * One other participant as drawn: name, colour (one of the theme's categorical {@code lane} hues, see
     * {@link #laneOf}), selection, and when they last did something.
     */
    public record Peer(String name, int lane, Selection selection, long activeAt) {}

    /** Text someone else just inserted: {@code [start, end)} in their lane's colour, since {@code bornAt}. */
    public record Wash(int start, int end, int lane, long bornAt) {}

    /**
     * The colour a participant is drawn in: one of the theme's categorical hues ({@link ThemeProbes#LANES}, the Git
     * log's lanes), none of them the red, amber or green of a state (ICON-18, Pauta 6.2.0), read from the theme
     * (ICON-08). A name always gets the same one, so everyone sees a person in the same colour.
     */
    public static int laneOf(String peer) {
        return Math.floorMod(peer.hashCode(), ThemeProbes.LANES);
    }

    private final CodeArea area;
    private final LongSupplier clock;
    private final AfterLayoutPaint afterLayout;
    private final Timeline fading = new Timeline(new KeyFrame(Duration.millis(100), e -> fadeTick()));
    private final Map<String, Double> flagWidths = new HashMap<>();
    private Canvas canvas = new Canvas(1, 1);
    private final ThemeProbes probes;
    private List<Peer> peers = List.of();
    private List<Wash> washes = List.of();
    /** Lines other people changed this session (a {@link Wash} whose time is when), barred at the text's edge. */
    private List<Wash> authored = List.of();

    private boolean redrawPending;
    private boolean disposed;
    /** False while this overlay's tab is in the background: the canvas is released then. */
    private boolean rendering = true;
    /** The twin over a split's second view, handed everything this one is (see {@link #follower}). */
    private @Nullable PresenceOverlay follower;

    public PresenceOverlay(CodeArea area, LongSupplier clock) {
        this.area = area;
        this.clock = clock;
        this.afterLayout = new AfterLayoutPaint(
                this,
                area,
                () -> {
                    redrawPending = false;
                    redraw();
                },
                this::drawable);
        fading.setCycleCount(Timeline.INDEFINITE);
        getStyleClass().add("presence-overlay");
        setMouseTransparent(true);
        setVisible(false);
        getChildren().add(canvas);
        probes = new ThemeProbes(getChildren(), this::scheduleRedraw, ThemeProbes.laneNames());
        area.viewportDirtyEvents().subscribe(ignore -> scheduleRedraw());
        area.estimatedScrollXProperty().addListener((o, a, b) -> scheduleRedraw());
        area.estimatedScrollYProperty().addListener((o, a, b) -> scheduleRedraw());
    }

    /** What to draw now, keeping the lines already attributed. Empty lists hide the overlay. */
    public void show(List<Peer> peers, List<Wash> washes) {
        show(peers, washes, authored);
    }

    /**
     * What to draw now: the others, the text they just typed (fading), and the text they changed this session
     * ({@code authored}, a bar beside each line of it). Nothing at all hides the overlay and releases its canvas.
     */
    public void show(List<Peer> peers, List<Wash> washes, List<Wash> authored) {
        if (disposed) {
            return;
        }
        if (follower != null) {
            follower.show(peers, washes, authored);
        }
        this.peers = List.copyOf(peers);
        this.washes = List.copyOf(washes);
        this.authored = List.copyOf(authored);
        boolean show = !this.peers.isEmpty() || !this.washes.isEmpty() || !this.authored.isEmpty();
        setVisible(show);
        if (show) {
            requestLayout();
            scheduleRedraw();
        } else {
            canvas = CanvasGuards.released(canvas, getChildren());
        }
        updateFading();
    }

    /** What is drawn now (tests). */
    public List<Peer> peers() {
        return peers;
    }

    /** The text attributed to other people this session (tests). */
    public List<Wash> authored() {
        return authored;
    }

    /** The colour the theme gives {@code lane}: what the minimap marks a participant in, too. */
    public Color laneColor(int lane) {
        return color(lane);
    }

    /** The washes drawn now (tests). */
    public List<Wash> washes() {
        return washes;
    }

    /** Whether the fade timer is running (tests: it must stop when nothing fades). */
    public boolean isFading() {
        return fading.getStatus() == javafx.animation.Animation.Status.RUNNING;
    }

    @Override
    public PresenceOverlay follower(CodeArea view) {
        PresenceOverlay twin = new PresenceOverlay(view, clock);
        twin.setRenderingActive(rendering);
        twin.show(peers, washes, authored);
        follower = twin;
        return twin;
    }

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
            scheduleRedraw();
        } else {
            canvas = CanvasGuards.released(canvas, getChildren());
        }
    }

    /** The twin over a split's second view, if one was made (tests). */
    public @Nullable PresenceOverlay twin() {
        return follower;
    }

    public void dispose() {
        if (follower != null) {
            follower.dispose();
        }
        disposed = true;
        fading.stop();
        peers = List.of();
        washes = List.of();
        authored = List.of();
        canvas = CanvasGuards.released(canvas, getChildren());
    }

    private boolean drawable() {
        return !disposed && rendering && isVisible();
    }

    @Override
    protected void layoutChildren() {
        canvas.relocate(0, 0);
        if (!drawable()) {
            return;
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

    /** Drops expired washes; keeps the timer running only while something is still fading. */
    private void fadeTick() {
        long now = clock.getAsLong();
        if (washes.stream().anyMatch(w -> now - w.bornAt() >= washMillis)) {
            washes = washes.stream().filter(w -> now - w.bornAt() < washMillis).toList();
        }
        if (peers.isEmpty() && washes.isEmpty() && authored.isEmpty()) {
            show(peers, washes, authored);
            return;
        }
        scheduleRedraw();
        updateFading();
    }

    private void updateFading() {
        long now = clock.getAsLong();
        boolean needed =
                !disposed && (!washes.isEmpty() || peers.stream().anyMatch(p -> now - p.activeAt() < flagMillis));
        if (needed && !isFading()) {
            fading.play();
        } else if (!needed && isFading()) {
            fading.stop();
            scheduleRedraw(); // the last frame without the flags
        }
    }

    private void redraw() {
        GraphicsContext g = canvas.getGraphicsContext2D();
        double w = canvas.getWidth();
        double h = canvas.getHeight();
        g.clearRect(0, 0, w, h);
        if (!drawable() || !CanvasGuards.paintable(getWidth(), getHeight())) {
            return;
        }
        try {
            int total = area.getParagraphs().size();
            if (total == 0) {
                return;
            }
            int first = Math.max(0, area.firstVisibleParToAllParIndex());
            int last = Math.min(total - 1, area.lastVisibleParToAllParIndex());
            long now = clock.getAsLong();
            for (Wash span : authored) {
                paintAuthorBar(g, span, first, last, h);
            }
            for (Wash wash : washes) {
                double fade = 1 - Math.min(1, (now - wash.bornAt()) / (double) washMillis);
                if (fade > 0) {
                    fillRange(
                            g, wash.start(), wash.end(), withAlpha(color(wash.lane()), 0.35 * fade), first, last, w, h);
                }
            }
            for (Peer p : peers) {
                for (Selection.Range r : p.selection().ranges()) {
                    if (!r.isCollapsed()) {
                        fillRange(g, r.start(), r.end(), withAlpha(color(p.lane()), 0.25), first, last, w, h);
                    }
                }
            }
            for (Peer p : peers) {
                boolean primary = true;
                for (Selection.Range r : p.selection().ranges()) {
                    Bounds caret = caretBounds(r.head());
                    if (caret != null && caret.getMaxY() >= 0 && caret.getMinY() <= h) {
                        double x = Math.round(caret.getMinX()) + 0.5;
                        g.setStroke(color(p.lane()));
                        g.setLineWidth(2);
                        g.strokeLine(x, caret.getMinY() + 1, x, caret.getMaxY() - 1);
                        if (primary && now - p.activeAt() < flagMillis) {
                            paintFlag(g, p, x, caret.getMinY(), caret.getMaxY());
                        }
                    }
                    primary = false;
                }
                paintTick(g, p, total, w, h);
            }
        } catch (RuntimeException ignored) {
            // Viewport mid-layout: skip this frame; a later event repaints.
        }
    }

    private void fillRange(
            GraphicsContext g, int start, int end, Color color, int first, int last, double w, double h) {
        int length = area.getLength();
        int s = Math.min(start, length);
        int e = Math.min(end, length);
        if (e <= s) {
            return;
        }
        var startPos = area.offsetToPosition(s, Bias.Forward);
        var endPos = area.offsetToPosition(e, Bias.Backward);
        int startLine = startPos.getMajor();
        int endLine = endPos.getMajor();
        if (endLine < first || startLine > last) {
            return;
        }
        g.setFill(color);
        for (int line = Math.max(startLine, first); line <= Math.min(endLine, last); line++) {
            if (area.isFolded(line)) {
                continue;
            }
            int lineLen = area.getParagraph(line).length();
            int c0 = line == startLine ? startPos.getMinor() : 0;
            int c1 = line == endLine ? endPos.getMinor() : lineLen;
            if (c1 <= c0) {
                continue;
            }
            Bounds b = local(area.getCharacterBoundsOnScreen(
                            area.getAbsolutePosition(line, c0), area.getAbsolutePosition(line, c1))
                    .orElse(null));
            if (b != null && b.getMaxX() >= 0 && b.getMinX() <= w && b.getMaxY() >= 0 && b.getMinY() <= h) {
                g.fillRect(b.getMinX(), b.getMinY(), b.getWidth(), b.getHeight());
            }
        }
    }

    /**
     * Where a caret at {@code offset} is drawn. Measured from a neighbouring character — never from an empty range,
     * which makes RichTextFX allocate a caret node whose blink timer is never stopped — or, on an empty line, from
     * the line's own box.
     */
    private @Nullable Bounds caretBounds(int offset) {
        int length = area.getLength();
        if (offset < 0 || offset > length) {
            return null;
        }
        var pos = area.offsetToPosition(offset, Bias.Forward);
        int line = pos.getMajor();
        if (area.isFolded(line)) {
            return null;
        }
        int lineLen = area.getParagraph(line).length();
        if (pos.getMinor() < lineLen) {
            return local(area.getCharacterBoundsOnScreen(offset, offset + 1).orElse(null));
        }
        if (lineLen > 0) {
            Bounds b = local(area.getCharacterBoundsOnScreen(offset - 1, offset).orElse(null));
            return b == null ? null : new javafx.geometry.BoundingBox(b.getMaxX(), b.getMinY(), 0, b.getHeight());
        }
        Bounds box = local(area.getParagraphBoundsOnScreen(line).orElse(null));
        return box == null ? null : new javafx.geometry.BoundingBox(box.getMinX(), box.getMinY(), 0, box.getHeight());
    }

    private void paintFlag(GraphicsContext g, Peer p, double x, double caretTop, double caretBottom) {
        double textW = flagWidths.computeIfAbsent(p.name(), name -> {
            Text t = new Text(name);
            t.setFont(FLAG_FONT);
            return t.getLayoutBounds().getWidth();
        });
        double fh = 15;
        double fw = textW + 8;
        double top = caretTop - fh;
        if (top < 0) {
            top = caretBottom; // no room above the first line shown: under it, not over the text it labels
        }
        double left = Math.max(0, Math.min(x - 1, getWidth() - fw));
        Color ground = color(p.lane());
        g.setFill(ground);
        g.fillRoundRect(left, top, fw, fh, 4, 4);
        g.setFill(textOn(ground));
        g.setFont(FLAG_FONT);
        g.setTextBaseline(VPos.CENTER);
        g.fillText(p.name(), left + 4, top + fh / 2);
    }

    /**
     * A thin bar at the text's left edge, beside the gutter, on every visible line of {@code span}: who changed this
     * line this session, in their colour.
     */
    private void paintAuthorBar(GraphicsContext g, Wash span, int first, int last, double h) {
        int length = area.getLength();
        int s = Math.min(span.start(), length);
        int e = Math.min(span.end(), length);
        if (e <= s) {
            return;
        }
        int startLine = area.offsetToPosition(s, Bias.Forward).getMajor();
        int endLine = area.offsetToPosition(e - 1, Bias.Forward).getMajor(); // a trailing newline is not the next line
        g.setFill(color(span.lane()));
        for (int line = Math.max(startLine, first); line <= Math.min(endLine, last); line++) {
            if (area.isFolded(line)) {
                continue;
            }
            Bounds b = local(area.getParagraphBoundsOnScreen(line).orElse(null));
            if (b != null && b.getMaxY() >= 0 && b.getMinY() <= h) {
                g.fillRect(0, b.getMinY(), 3, b.getHeight());
            }
        }
    }

    /** A short tick at the right edge on the line the peer's main caret is on: where they are in the file. */
    private void paintTick(GraphicsContext g, Peer p, int total, double w, double h) {
        int offset = Math.min(p.selection().ranges().getFirst().head(), area.getLength());
        int line = area.offsetToPosition(offset, Bias.Forward).getMajor();
        double y = Math.round(h * line / (double) Math.max(1, total));
        g.setFill(color(p.lane()));
        g.fillRect(w - 5, Math.min(h - 3, y), 5, 3);
    }

    private @Nullable Bounds local(@Nullable Bounds screen) {
        return screen == null ? null : canvas.screenToLocal(screen);
    }

    /** The theme's colour for {@code lane}; a mid grey where no stylesheet reaches the overlay. */
    private Color color(int lane) {
        return probes.get("lane-" + lane, Color.gray(0.5));
    }

    private static Color withAlpha(Color c, double alpha) {
        return Color.color(c.getRed(), c.getGreen(), c.getBlue(), alpha);
    }

    /** Black or white, whichever reads on {@code c}. */
    static Color textOn(Color c) {
        double luminance = 0.2126 * c.getRed() + 0.7152 * c.getGreen() + 0.0722 * c.getBlue();
        return luminance > 0.55 ? Color.gray(0) : Color.gray(1);
    }
}
