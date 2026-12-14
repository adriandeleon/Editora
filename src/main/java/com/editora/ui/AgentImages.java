package com.editora.ui;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.StackPane;
import javafx.stage.Screen;
import javafx.stage.Window;

import com.editora.agent.TranscriptImage;
import com.editora.editor.LazyTooltip;
import com.editora.editor.PressableBox;
import com.editora.editor.UiZoom;
import com.editora.perf.BlockingSites;
import com.editora.perf.OffFx;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The pictures of a transcript as thumbnails (docs/ade-transcript.md, "Images"): a tool's screenshot in its card, a
 * prompt's attachment on its card, in the ADE window and in the IDE's AI Agent panel alike. A thumbnail is at most
 * {@link #THUMB_WIDTH} by {@link #THUMB_HEIGHT}, its aspect kept; it is a button (click, Enter or Space) that opens the
 * picture whole in {@link AgentImageViewer}.
 *
 * <p>Cost: a picture is decoded off the FX thread ({@link #DECODE_SITE}), and decoded small: the decoder scales it as
 * it reads, so no card holds a picture at full size. Thumbnails are kept by picture, up to {@link #CACHE_BYTES} of
 * pixels, so a card built again (scrolled back) shows its thumbnail at once. Its box is sized from the picture's header
 * before it lands, so the transcript does not jump. FX thread, but for {@link #decode}.
 */
final class AgentImages {

    private AgentImages() {}

    /** The name a picture's decode is heard by ({@link BlockingSites}): never on the FX thread. */
    static final String DECODE_SITE = "AgentImages.decode";

    /** A thumbnail's widest, in logical pixels. */
    static final double THUMB_WIDTH = 320;

    /** A thumbnail's tallest, in logical pixels: a whole-page screenshot is cut to this. */
    static final double THUMB_HEIGHT = 240;

    /** Most pixel bytes of thumbnails kept, across every transcript. */
    static final long CACHE_BYTES = 24L * 1024 * 1024;

    /** The style class of a thumbnail (tests, CSS). */
    static final String THUMB_CLASS = "agent-image-thumb";

    /**
     * A composer tile's side, in logical pixels: a picture attached to the prompt and not sent yet shows as a square
     * this size, the picture fitted inside it, as Claude Code shows one.
     */
    static final double TILE_SIDE = 96;

    /** The style class of a composer tile (tests, CSS). */
    static final String TILE_CLASS = "agent-image-tile";

    private static final LinkedHashMap<String, Image> CACHE = new LinkedHashMap<>(16, 0.75f, true);
    private static long cacheBytes;

    /** Decodes asked for and not landed yet, by key: a second card asking for the same picture waits for the first. */
    private static final Map<String, List<Consumer<@Nullable Image>>> WAITING = new java.util.HashMap<>();

    /** How many decodes ran (tests: a thumbnail built again is not decoded again). */
    private static final java.util.concurrent.atomic.AtomicInteger DECODES =
            new java.util.concurrent.atomic.AtomicInteger();

    static int decodes() {
        return DECODES.get();
    }

    /** Empties the thumbnail cache (tests). */
    static void clearCache() {
        CACHE.clear();
        cacheBytes = 0;
    }

    /**
     * A row of thumbnails for {@code images}, or null for none. {@code toolTitle} names a tool's pictures ("Take
     * Screenshot screenshot"); null for a prompt's, named by their files.
     */
    static @Nullable Node strip(List<TranscriptImage> images, @Nullable String toolTitle) {
        if (images.isEmpty()) {
            return null;
        }
        FlowPane row = new FlowPane();
        row.getStyleClass().add("agent-image-strip");
        row.setHgap(UiZoom.px(6));
        row.setVgap(UiZoom.px(6));
        for (int i = 0; i < images.size(); i++) {
            row.getChildren().add(thumbnail(images.get(i), accessibleName(images.get(i), toolTitle, i, images.size())));
        }
        return row;
    }

    /**
     * What a screen reader calls a thumbnail: the file's name for a prompt's picture, else the tool's title and
     * "screenshot" (a tool whose title says screenshot) or "image", numbered when the call returned more than one.
     */
    static String accessibleName(TranscriptImage image, @Nullable String toolTitle, int index, int count) {
        if (toolTitle == null || toolTitle.isBlank()) {
            return image.name().isEmpty() ? tr("agent.image.unnamed") : image.name();
        }
        String title = toolTitle.strip();
        boolean shot = title.toLowerCase(Locale.ROOT).contains("screenshot");
        String name = tr(shot ? "agent.image.toolScreenshot" : "agent.image.tool", title);
        return count > 1 ? tr("agent.image.numbered", name, index + 1, count) : name;
    }

    /** The thumbnail's box for {@code image}, in logical pixels: its aspect fitted into the thumbnail's bounds. */
    static double[] box(TranscriptImage image) {
        double w = image.width();
        double h = image.height();
        if (w <= 0 || h <= 0) {
            return new double[] {THUMB_WIDTH * 0.5, THUMB_HEIGHT * 0.5};
        }
        double scale = Math.min(1, Math.min(THUMB_WIDTH / w, THUMB_HEIGHT / h));
        return new double[] {Math.max(16, Math.round(w * scale)), Math.max(16, Math.round(h * scale))};
    }

    /** One thumbnail: a button that opens the picture whole. Its picture is decoded off the FX thread. */
    static PressableBox thumbnail(TranscriptImage image, String name) {
        StackPane frame = new StackPane();
        frame.getStyleClass().add("agent-image-frame");
        double[] box = box(image);
        frame.setMinSize(UiZoom.px(box[0]), UiZoom.px(box[1]));
        frame.setPrefSize(UiZoom.px(box[0]), UiZoom.px(box[1]));
        frame.setMaxSize(UiZoom.px(box[0]), UiZoom.px(box[1]));
        PressableBox button = new PressableBox(() -> {});
        button.getStyleClass().add(THUMB_CLASS);
        button.setAlignment(Pos.CENTER);
        button.getChildren().add(frame);
        button.setAccessibleRole(AccessibleRole.BUTTON);
        button.setAccessibleText(name);
        button.setAccessibleHelp(tr("agent.image.openHelp"));
        LazyTooltip.install(button, () -> name);
        button.setAction(() -> AgentImageViewer.show(windowOf(button), image, name));
        if (!image.kept()) {
            frame.getChildren().setAll(placeholder(tr("agent.image.notKept", shownName(image, name))));
            button.getStyleClass().add("not-kept");
            return button;
        }
        Label loading = placeholder("");
        frame.getChildren().setAll(loading);
        load(image, scale(), thumb -> {
            if (thumb == null) {
                frame.getChildren().setAll(placeholder(tr("agent.image.notKept", shownName(image, name))));
                button.getStyleClass().add("not-kept");
                return;
            }
            ImageView view = new ImageView(thumb);
            view.setPreserveRatio(true);
            view.setSmooth(true);
            view.setFitWidth(UiZoom.px(box[0]));
            view.setFitHeight(UiZoom.px(box[1]));
            frame.getChildren().setAll(view);
        });
        return button;
    }

    /**
     * A picture attached to the prompt and not sent yet, as the composer shows it: a {@link #TILE_SIDE} square with
     * the picture fitted inside (a button that opens it whole, as a transcript's thumbnail), and a × in its corner
     * that takes it off through {@code remove}. Its square does not wait for the picture, so the composer does not
     * jump when it lands. Decoded off the FX thread, kept apart from the transcript's thumbnails.
     */
    static StackPane tile(TranscriptImage image, String name, Runnable remove) {
        double side = UiZoom.px(TILE_SIDE);
        StackPane frame = new StackPane();
        frame.getStyleClass().add("agent-image-frame");
        frame.setMinSize(side, side);
        frame.setPrefSize(side, side);
        frame.setMaxSize(side, side);
        PressableBox open = new PressableBox(() -> {});
        open.getStyleClass().add("agent-image-tile-open");
        open.setAlignment(Pos.CENTER);
        open.getChildren().add(frame);
        open.setAccessibleRole(AccessibleRole.BUTTON);
        open.setAccessibleText(name);
        open.setAccessibleHelp(tr("agent.image.openHelp"));
        LazyTooltip.install(open, () -> name);
        open.setAction(() -> AgentImageViewer.show(windowOf(open), image, name));
        frame.getChildren().setAll(placeholder(""));
        double scale = scale();
        load(image, scale, new double[] {TILE_SIDE, TILE_SIDE}, "#tile", thumb -> {
            if (thumb == null) {
                frame.getChildren().setAll(placeholder(shownName(image, name)));
                return;
            }
            ImageView view = new ImageView(thumb);
            view.setPreserveRatio(true);
            view.setSmooth(true);
            view.setFitWidth(side);
            view.setFitHeight(side);
            frame.getChildren().setAll(view);
        });
        Button off = new Button("×");
        off.getStyleClass().addAll("flat", "agent-image-tile-remove");
        Icons.name(off, tr("agent.removeChip", name));
        off.setOnAction(e -> remove.run());
        StackPane tile = new StackPane(open, off);
        tile.getStyleClass().add(TILE_CLASS);
        StackPane.setAlignment(off, Pos.TOP_RIGHT);
        tile.setMaxSize(StackPane.USE_PREF_SIZE, StackPane.USE_PREF_SIZE);
        return tile;
    }

    private static String shownName(TranscriptImage image, String name) {
        return image.name().isEmpty() ? name : image.name();
    }

    private static Label placeholder(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("agent-image-placeholder");
        l.setWrapText(true);
        return l;
    }

    private static @Nullable Window windowOf(Node node) {
        return node.getScene() == null ? null : node.getScene().getWindow();
    }

    /** The screen's output scale, at most 2: thumbnails are decoded that much larger, so they are sharp. */
    private static double scale() {
        try {
            return Math.clamp(Screen.getPrimary().getOutputScaleX(), 1, 2);
        } catch (RuntimeException e) {
            return 1;
        }
    }

    private static String key(TranscriptImage image, double scale) {
        return image.origin() + "@" + scale;
    }

    /** The thumbnail of {@code image} kept from an earlier decode, or null (tests). */
    static @Nullable Image cached(TranscriptImage image) {
        return CACHE.get(key(image, scale()));
    }

    /**
     * Gives {@code then} the thumbnail of {@code image}, on the FX thread: at once when one is kept, else once it was
     * decoded off the FX thread (null: it cannot be read or decoded).
     */
    static void load(TranscriptImage image, double scale, Consumer<@Nullable Image> then) {
        load(image, scale, box(image), "", then);
    }

    /**
     * As {@link #load(TranscriptImage, double, Consumer)}, decoded to fit {@code box} (logical pixels); {@code kind}
     * keeps thumbnails of one picture at other sizes apart in the cache ("" for the transcript's).
     */
    private static void load(
            TranscriptImage image, double scale, double[] box, String kind, Consumer<@Nullable Image> then) {
        String key = key(image, scale) + kind;
        Image kept = CACHE.get(key);
        if (kept != null) {
            then.accept(kept);
            return;
        }
        List<Consumer<@Nullable Image>> waiting = WAITING.get(key);
        if (waiting != null) {
            waiting.add(then);
            return;
        }
        List<Consumer<@Nullable Image>> list = new ArrayList<>();
        list.add(then);
        WAITING.put(key, list);
        OffFx.then(DECODE_SITE, () -> decode(image, box[0] * scale, box[1] * scale), answer -> {
            Image thumb = answer.value();
            if (thumb != null) {
                keep(key, thumb);
            }
            List<Consumer<@Nullable Image>> all = WAITING.remove(key);
            for (Consumer<@Nullable Image> c : all == null ? List.<Consumer<@Nullable Image>>of() : all) {
                c.accept(thumb);
            }
        });
    }

    private static void keep(String key, Image thumb) {
        Image was = CACHE.put(key, thumb);
        if (was != null) {
            cacheBytes -= bytes(was);
        }
        cacheBytes += bytes(thumb);
        var it = CACHE.entrySet().iterator();
        while (cacheBytes > CACHE_BYTES && CACHE.size() > 1 && it.hasNext()) {
            Map.Entry<String, Image> oldest = it.next();
            cacheBytes -= bytes(oldest.getValue());
            it.remove();
        }
    }

    private static long bytes(Image image) {
        return ((long) image.getWidth()) * ((long) image.getHeight()) * 4;
    }

    /**
     * {@code image} decoded to fit {@code maxWidth} by {@code maxHeight} pixels (0 for no bound), its aspect kept; null
     * when it cannot be read or is not a picture JavaFX decodes. Never on the FX thread.
     */
    static @Nullable Image decode(TranscriptImage image, double maxWidth, double maxHeight) {
        BlockingSites.enter(DECODE_SITE);
        DECODES.incrementAndGet();
        byte[] bytes = image.read();
        if (bytes == null) {
            return null;
        }
        Image decoded = new Image(new ByteArrayInputStream(bytes), maxWidth, maxHeight, true, true);
        return decoded.isError() || decoded.getWidth() <= 0 ? null : decoded;
    }
}
