package com.editora.editor;

import java.util.List;

import javafx.geometry.Bounds;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;

import org.fxmisc.richtext.CodeArea;
import org.jspecify.annotations.Nullable;

/**
 * Plugins' washes ({@link PluginMarkup.Wash}) behind the text, in the theme's colours: the accent, the status
 * colours, or a muted one. Never touches the style spans.
 *
 * <p>A structural clone of {@code OccurrenceHighlightOverlay}: a mouse-transparent {@link Canvas} sized to the
 * viewport, redraws coalesced to one per pulse on scroll, edit and resize, visible lines only, and released to a 1×1
 * texture while there is nothing to wash or the tab is in the background. Washes are line and column ranges, mapped
 * to the text as it is at paint time (the markup itself follows edits, {@link PluginMarkup#edited}).
 */
final class PluginHighlightOverlay extends Region implements SecondaryPane.Followed, TabSurface {

    private OverlayPalette.Colors colors = OverlayPalette.of(Color.WHITE);

    private final CodeArea area;
    private Canvas canvas = new Canvas(1, 1);
    private List<PluginMarkup.Wash> washes = List.of();

    private boolean active;
    private boolean redrawPending;
    private final AfterLayoutPaint afterLayout;
    private boolean rendering = true;
    private @Nullable PluginHighlightOverlay follower;

    PluginHighlightOverlay(CodeArea area) {
        this.area = area;
        this.afterLayout = new AfterLayoutPaint(
                this,
                area,
                () -> {
                    redrawPending = false;
                    redraw();
                },
                this::drawable);
        getStyleClass().add("plugin-highlight-overlay");
        setMouseTransparent(true);
        setVisible(false);
        getChildren().add(canvas);
        OverlayPalette.track(area, getChildren(), palette -> {
            colors = palette;
            scheduleRedraw();
        });
        area.viewportDirtyEvents().subscribe(ignore -> scheduleRedraw());
        area.estimatedScrollXProperty().addListener((o, a, b) -> scheduleRedraw());
        area.estimatedScrollYProperty().addListener((o, a, b) -> scheduleRedraw());
    }

    @Override
    public PluginHighlightOverlay follower(CodeArea view) {
        PluginHighlightOverlay second = new PluginHighlightOverlay(view);
        second.setRenderingActive(rendering);
        second.setWashes(washes);
        follower = second;
        return second;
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

    private boolean drawable() {
        return active && rendering;
    }

    /** The washes to draw; empty hides the overlay and releases its texture. */
    void setWashes(List<PluginMarkup.Wash> next) {
        if (follower != null) {
            follower.setWashes(next);
        }
        this.washes = next == null ? List.of() : next;
        boolean show = !this.washes.isEmpty();
        if (active != show) {
            active = show;
            setVisible(show);
        }
        if (show) {
            requestLayout();
            scheduleRedraw();
        } else {
            canvas = CanvasGuards.released(canvas, getChildren());
        }
    }

    List<PluginMarkup.Wash> washes() {
        return washes;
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
            for (PluginMarkup.Wash x : washes) {
                if (x.endLine() < first || x.startLine() > last) {
                    continue;
                }
                paint(g, x, first, last, total, w, h);
            }
        } catch (RuntimeException ignored) {
            // Viewport mid-layout — skip this frame; a later event will redraw.
        }
    }

    private void paint(GraphicsContext g, PluginMarkup.Wash x, int first, int last, int total, double w, double h) {
        g.setFill(fill(x.tint()));
        int to = Math.min(Math.min(x.endLine(), last), total - 1);
        for (int line = Math.max(x.startLine(), first); line <= to; line++) {
            if (area.isFolded(line)) {
                continue;
            }
            int len = area.getParagraph(line).getText().length();
            int c0 = line == x.startLine() ? Math.min(x.startCol(), len) : 0;
            int c1 = line == x.endLine() ? Math.min(x.endCol(), len) : len;
            if (c1 <= c0) {
                continue; // an empty piece (a range ending at the start of a line draws nothing there)
            }
            Bounds b = toLocal(area.getCharacterBoundsOnScreen(
                            area.getAbsolutePosition(line, c0), area.getAbsolutePosition(line, c1))
                    .orElse(null));
            if (b == null || b.getMaxX() < 0 || b.getMinX() > w || b.getMaxY() < 0 || b.getMinY() > h) {
                continue;
            }
            g.fillRect(b.getMinX(), b.getMinY(), b.getWidth(), b.getHeight());
        }
    }

    /** The wash colour of {@code tint}: its theme colour, faint enough for text to read over it. */
    Color fill(String tint) {
        boolean dark = OverlayPalette.isDark(colors.ground());
        return switch (tint) {
            case "accent" -> colors.searchMatch();
            case "info" -> wash(colors.info(), dark);
            case "success" -> wash(colors.success(), dark);
            case "warning" -> wash(colors.warning(), dark);
            case "error" -> wash(colors.error(), dark);
            default -> colors.occurrenceRead(); // muted
        };
    }

    private static Color wash(Color c, boolean dark) {
        return Color.color(c.getRed(), c.getGreen(), c.getBlue(), dark ? 0.24 : 0.28);
    }

    private @Nullable Bounds toLocal(@Nullable Bounds screen) {
        return screen == null ? null : canvas.screenToLocal(screen);
    }
}
