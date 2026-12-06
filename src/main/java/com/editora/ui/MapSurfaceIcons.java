package com.editora.ui;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import javafx.animation.AnimationTimer;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.transform.Transform;

import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

/**
 * The Project Map's row icons: styled glyph nodes snapshotted once each and drawn on the Canvas from then on. Owns
 * the cache, the off-screen node they are styled and snapshotted in (a child of the surface, so the theme's CSS
 * reaches it), and the warm-up that rasterises them a few per pulse ahead of need.
 *
 * <p>A snapshot runs the window's CSS, layout and synchronisation. Inside the window's own layout pass (the
 * surface's draw from {@code layoutChildren}) that synchronisation is nested in the pass. When it was the scene's
 * first one, a node that changed bounds during it was marked dirty while the scene had no dirty list yet, and
 * JavaFX never listed it again: the map's card area stopped reaching the screen, and every card closed after that
 * stayed held in its list of removed children (MapIconSnapshotFxTest, MapCardCostFxTest's "19 of 24"). So an icon
 * a draw needs inside a layout pass is owed: the warm-up rasterises it at the next pulse, outside any pass, and asks
 * for another draw.
 */
final class MapSurfaceIcons {

    record IconKey(String kind, String statusClass) {}

    static final String FOLDER_ICON = "folder";

    /** How many icons the warm-up rasterises per pulse: a few milliseconds, spread out. */
    private static final int ICONS_PER_PULSE = 4;

    private static final double ICON_RASTER_SCALE = 2;

    private final double iconSize;
    /** The surface may rasterise now: it is shown, in a scene, and not drawing print/PDF output. */
    private final BooleanSupplier mayWarm;
    /** The surface is inside its layout pass. */
    private final BooleanSupplier laying;
    /** Asks the surface for one more draw. */
    private final Runnable redraw;

    private final StackPane rasterizer = new StackPane();
    private final Map<IconKey, Image> images = new HashMap<>();
    /** The icons still to rasterise ahead of need (A8). */
    private final Deque<IconKey> warmup = new ArrayDeque<>();
    /** Icons a draw inside a layout pass needed and did not have, with how to draw each. */
    private final Map<IconKey, Supplier<Image>> owed = new LinkedHashMap<>();

    private final AnimationTimer warmupTimer = new AnimationTimer() {
        @Override
        public void handle(long now) {
            warmSome();
        }
    };

    MapSurfaceIcons(double iconSize, BooleanSupplier mayWarm, BooleanSupplier laying, Runnable redraw) {
        this.iconSize = iconSize;
        this.mayWarm = mayWarm;
        this.laying = laying;
        this.redraw = redraw;
        rasterizer.setManaged(false);
        rasterizer.setMouseTransparent(true);
        UiZoom.minSize(rasterizer, iconSize, iconSize);
        UiZoom.prefSize(rasterizer, iconSize, iconSize);
        UiZoom.maxSize(rasterizer, iconSize, iconSize);
        UiZoom.follow(rasterizer, () -> {
            rasterizer.resize(UiZoom.px(iconSize), UiZoom.px(iconSize));
            rasterizer.relocate(-UiZoom.px(iconSize) * 2, -UiZoom.px(iconSize) * 2);
        });
    }

    /** The node the glyphs are styled and snapshotted in: the surface keeps it among its children. */
    StackPane rasterizer() {
        return rasterizer;
    }

    /** The cache itself: cleared on a theme change, swapped for print/PDF output. */
    Map<IconKey, Image> images() {
        return images;
    }

    /** {@code key}'s icon, rasterised now unless a layout pass is running: then null, and owed to the next pulse. */
    @Nullable
    Image icon(IconKey key, Supplier<Image> draw) {
        Image cached = images.get(key);
        if (cached != null) {
            return cached;
        }
        if (laying.getAsBoolean()) {
            owed.putIfAbsent(key, draw);
            warmupTimer.start();
            return null;
        }
        Image image = draw.get();
        images.put(key, image);
        return image;
    }

    /**
     * Rasterises the theme's icon set, a few per pulse, while the Map shows. A big search used to meet a
     * hundred icon kinds it had not drawn yet in one paint and snapshot each of them on the spot, which
     * froze every window for a visible moment. Statuses other than plain (and the
     * selection's on-accent ink) stay on demand: they are a few rows at a time.
     */
    void warm() {
        warmup.clear();
        warmup.add(new IconKey(FOLDER_ICON, ""));
        warmup.add(new IconKey(FOLDER_ICON, "git-status-dir-changed"));
        for (String glyph : FileIcons.iconKeys()) {
            warmup.add(new IconKey(glyph, ""));
        }
        warmupTimer.start();
    }

    private void warmSome() {
        if (!mayWarm.getAsBoolean()) {
            warmupTimer.stop(); // shown again (setShowing, a new scene) starts it over
            return;
        }
        int done = 0;
        boolean owedDrawn = false;
        // The icons a draw is waiting for come first. Each snapshot here lays the window out, and a draw in that
        // pass may owe more: they join the map and are taken in turn.
        while (done < ICONS_PER_PULSE && !owed.isEmpty()) {
            Map.Entry<IconKey, Supplier<Image>> next =
                    owed.entrySet().iterator().next();
            owed.remove(next.getKey());
            if (!images.containsKey(next.getKey())) {
                images.put(next.getKey(), next.getValue().get());
                done++;
            }
            owedDrawn = true;
        }
        while (done < ICONS_PER_PULSE && !warmup.isEmpty()) {
            IconKey key = warmup.removeFirst();
            if (images.containsKey(key)) {
                continue;
            }
            images.put(key, rasterizeKind(key.kind(), key.statusClass()));
            done++;
        }
        if (owedDrawn) {
            redraw.run(); // the rows that went without their icon
        }
        if (warmup.isEmpty() && owed.isEmpty()) {
            warmupTimer.stop();
        }
    }

    /** The image for an icon kind, as {@link #rasterizeIcon} draws it for a file of that kind. */
    private Image rasterizeKind(String kind, String statusClass) {
        if (kind.equals(FOLDER_ICON)) {
            return rasterize(FileIcons.forProjectItem("", true), "folder-cell", statusClass);
        }
        return rasterize(FileIcons.forIconKey(kind), "file-cell", statusClass);
    }

    /** Snapshots the shared Project-tree SVG once; subsequent Canvas paints only blit the cached image. */
    Image rasterizeIcon(String fileName, boolean directory, String statusClass) {
        return rasterize(
                FileIcons.forProjectItem(fileName, directory), directory ? "folder-cell" : "file-cell", statusClass);
    }

    Image rasterize(Node glyph, String cellClass, String statusClass) {
        StackPane cell = new StackPane(glyph);
        cell.getStyleClass().add(cellClass);
        if (statusClass != null && !statusClass.isBlank()) {
            cell.getStyleClass().add(statusClass);
        }
        double side = UiZoom.px(iconSize); // the glyph is at the UI zoom; the map draws its image at iconSize
        cell.setMinSize(side, side);
        cell.setPrefSize(side, side);
        cell.setMaxSize(side, side);
        rasterizer.getChildren().setAll(cell);
        rasterizer.applyCss();
        rasterizer.layout();

        SnapshotParameters parameters = new SnapshotParameters();
        parameters.setFill(Color.TRANSPARENT);
        parameters.setViewport(new Rectangle2D(0, 0, side, side));
        parameters.setTransform(Transform.scale(ICON_RASTER_SCALE, ICON_RASTER_SCALE));
        WritableImage image = new WritableImage((int) (side * ICON_RASTER_SCALE), (int) (side * ICON_RASTER_SCALE));
        cell.snapshot(parameters, image);
        rasterizer.getChildren().clear();
        return image;
    }
}
