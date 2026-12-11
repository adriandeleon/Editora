package com.editora.ui;

import java.io.ByteArrayInputStream;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import javafx.scene.image.Image;

import com.editora.browser.BrowserTab;
import org.jspecify.annotations.Nullable;

/**
 * The Preview pane's frames on their way from the browser to the screen (docs/ade-browser.md, "Performance and
 * memory"): each JPEG is decoded off the FX thread, at most one decoded frame waits for the FX thread (a newer one
 * replaces it, and the replaced one is acknowledged at once), and a frame is acknowledged only after it was drawn, so
 * a slow pane slows the browser down instead of queueing frames. The FX thread does nothing per frame but set the
 * image.
 *
 * <p>Every screencast gets a generation ({@link #start}); a frame of an older one, still on its way when the pane
 * moved to another chat or size, is acknowledged and dropped, never drawn.
 */
final class AdePreviewFrames {

    /** Where a frame is drawn. FX thread. */
    interface Sink {
        /** Shows {@code image}, a frame of a page {@code pageWidth} × {@code pageHeight} CSS pixels. */
        void show(Image image, double pageWidth, double pageHeight);
    }

    /** A frame as it arrived, with the screencast it belongs to. */
    private record Raw(BrowserTab tab, long generation, BrowserTab.Frame frame) {}

    /** A frame decoded, ready to draw. */
    private record Decoded(BrowserTab tab, long generation, int ack, Image image, double width, double height) {}

    private final Executor decoder;
    private final Consumer<Runnable> fx;
    private final Sink sink;

    private final AtomicLong generation = new AtomicLong();
    private final AtomicReference<@Nullable Raw> arrived = new AtomicReference<>();
    private final AtomicReference<@Nullable Decoded> ready = new AtomicReference<>();
    private final AtomicBoolean decodeQueued = new AtomicBoolean();
    private final AtomicBoolean drawQueued = new AtomicBoolean();

    /** Frames drawn, and frames dropped for a newer one (tests, and the A/B). */
    private final AtomicLong drawn = new AtomicLong();

    private final AtomicLong dropped = new AtomicLong();

    /** Frames that came from the browser, drawn or not. */
    private final AtomicLong received = new AtomicLong();

    /**
     * {@code decoder} decodes, one frame at a time; {@code fx} runs on the FX thread ({@code Platform::runLater});
     * {@code sink} draws. A frame drawn is acknowledged on {@code decoder}; one let go, where it was let go.
     */
    AdePreviewFrames(Executor decoder, Consumer<Runnable> fx, Sink sink) {
        this.decoder = decoder;
        this.fx = fx;
        this.sink = sink;
    }

    /** A new screencast starts: frames of an earlier one are no longer drawn. Returns its generation. */
    long start() {
        return generation.incrementAndGet();
    }

    /** No screencast: nothing on its way is drawn. */
    void stop() {
        generation.incrementAndGet();
    }

    /** What the tab's screencast hands frames to, for generation {@code of}. Any thread; returns at once. */
    Consumer<BrowserTab.Frame> receiver(BrowserTab tab, long of) {
        return frame -> arrived(new Raw(tab, of, frame));
    }

    private void arrived(Raw raw) {
        received.incrementAndGet();
        Raw older = arrived.getAndSet(raw);
        if (older != null) {
            drop(older.tab(), older.frame().ack()); // never decoded: a newer one came first
        }
        if (decodeQueued.compareAndSet(false, true)) {
            try {
                decoder.execute(this::decode);
            } catch (RejectedExecutionException closed) {
                decodeQueued.set(false); // the pane was closed with the frame on its way: nothing will draw it
                Raw left = arrived.getAndSet(null);
                if (left != null) {
                    drop(left.tab(), left.frame().ack());
                }
            }
        }
    }

    private void decode() {
        decodeQueued.set(false);
        Raw raw = arrived.getAndSet(null);
        if (raw == null) {
            return;
        }
        if (raw.generation() != generation.get()) {
            ack(raw.tab(), raw.frame().ack());
            return;
        }
        Image image = new Image(new ByteArrayInputStream(raw.frame().jpeg()));
        if (image.isError()) {
            ack(raw.tab(), raw.frame().ack()); // a frame that does not decode is skipped, never stalls the cast
            return;
        }
        Decoded older = ready.getAndSet(new Decoded(
                raw.tab(),
                raw.generation(),
                raw.frame().ack(),
                image,
                raw.frame().pageWidth(),
                raw.frame().pageHeight()));
        if (older != null) {
            drop(older.tab(), older.ack()); // decoded but not drawn in time: the newer one is drawn instead
        }
        if (drawQueued.compareAndSet(false, true)) {
            fx.accept(this::draw);
        }
    }

    /** FX thread: draws the frame waiting, if it is still the current screencast's, then acknowledges it. */
    private void draw() {
        drawQueued.set(false);
        Decoded d = ready.getAndSet(null);
        if (d == null) {
            return;
        }
        if (d.generation() == generation.get()) {
            sink.show(d.image(), d.width(), d.height());
            drawn.incrementAndGet();
        }
        // The acknowledgement is a message to write and send: off the FX thread, which only sets the image.
        BrowserTab tab = d.tab();
        int ack = d.ack();
        try {
            decoder.execute(() -> ack(tab, ack));
        } catch (RejectedExecutionException closed) {
            ack(tab, ack); // the pane closed: the browser still needs it
        }
    }

    private void drop(BrowserTab tab, int ack) {
        dropped.incrementAndGet();
        ack(tab, ack);
    }

    private static void ack(BrowserTab tab, int ack) {
        tab.frameShown(ack);
    }

    long drawn() {
        return drawn.get();
    }

    long dropped() {
        return dropped.get();
    }

    long received() {
        return received.get();
    }
}
