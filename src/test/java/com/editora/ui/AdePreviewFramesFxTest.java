package com.editora.ui;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import javax.imageio.ImageIO;

import com.editora.browser.BrowserTab;
import com.editora.browser.FakeBrowserEngine;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The Preview pane's frames (docs/ade-browser.md, "Performance and memory"): decoded off the FX thread, at most one
 * waiting for it, a frame replaced before it was drawn acknowledged at once, and one drawn acknowledged only after it
 * was drawn. Each executor is run by hand, so the order is the test's.
 */
@Tag("fx")
class AdePreviewFramesFxTest {

    private final Queue<Runnable> decodes = new ArrayDeque<>();
    private final Queue<Runnable> fx = new ArrayDeque<>();
    private final List<String> log = new ArrayList<>();
    private FakeBrowserEngine.Tab tab;
    private AdePreviewFrames frames;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit(); // an Image decodes with the toolkit up
    }

    private void setUp() throws Exception {
        tab = (FakeBrowserEngine.Tab) new FakeBrowserEngine().openTab();
        frames = new AdePreviewFrames(
                decodes::add,
                fx::add,
                (image, w, h) -> log.add("show " + (int) image.getWidth() + "x" + (int) image.getHeight() + " of "
                        + (int) w + "x" + (int) h + " after acks " + tab.acks));
    }

    static byte[] jpeg(int width, int height) throws Exception {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "jpg", out);
        return out.toByteArray();
    }

    private static void runAll(Queue<Runnable> queue) {
        for (Runnable r; (r = queue.poll()) != null; ) {
            r.run();
        }
    }

    @Test
    void aFrameIsAcknowledgedOnlyAfterItWasDrawn() throws Exception {
        setUp();
        var to = frames.receiver(tab, frames.start());
        to.accept(new BrowserTab.Frame(jpeg(40, 30), 1, 400, 300));
        runAll(decodes);
        assertEquals(List.of(), tab.acks, "decoded, not yet drawn");
        runAll(fx);
        assertEquals(List.of("show 40x30 of 400x300 after acks []"), log, "drawn before its acknowledgement");
        assertEquals(List.of(), tab.acks, "not acknowledged on the FX thread");
        assertEquals(1, decodes.size(), "but on the decoder's");
        runAll(decodes);
        assertEquals(List.of(1), tab.acks);
        assertEquals(1, frames.drawn());
        assertEquals(1, frames.received());
    }

    @Test
    void aNewerFrameReplacesOneNotDecodedOrNotDrawnAndTheReplacedOneIsAcknowledged() throws Exception {
        setUp();
        var to = frames.receiver(tab, frames.start());
        to.accept(new BrowserTab.Frame(jpeg(10, 10), 1, 10, 10));
        to.accept(new BrowserTab.Frame(jpeg(20, 20), 2, 20, 20)); // before the first was decoded
        assertEquals(List.of(1), tab.acks, "the first, never decoded, lets the browser go on");
        assertEquals(1, decodes.size(), "one decode queued, not one per frame");
        runAll(decodes);
        to.accept(new BrowserTab.Frame(jpeg(30, 30), 3, 30, 30));
        runAll(decodes); // the third replaces the second, decoded but not drawn
        assertEquals(List.of(1, 2), tab.acks);
        assertEquals(1, fx.size(), "at most one frame waits for the FX thread");
        runAll(fx);
        runAll(decodes);
        assertEquals(List.of("show 30x30 of 30x30 after acks [1, 2]"), log);
        assertEquals(List.of(1, 2, 3), tab.acks);
        assertEquals(2, frames.dropped());
        assertEquals(1, frames.drawn());
    }

    @Test
    void aFrameOfAStoppedScreencastIsAcknowledgedAndNeverDrawn() throws Exception {
        setUp();
        var to = frames.receiver(tab, frames.start());
        to.accept(new BrowserTab.Frame(jpeg(10, 10), 7, 10, 10));
        runAll(decodes);
        frames.stop(); // the pane hid, or moved to another chat, with the frame on its way
        runAll(fx);
        runAll(decodes);
        to.accept(new BrowserTab.Frame(jpeg(10, 10), 8, 10, 10)); // late, from the old cast
        runAll(decodes);
        runAll(fx);
        assertEquals(List.of(), log);
        assertEquals(List.of(7, 8), tab.acks);
    }

    @Test
    void aFrameThatDoesNotDecodeIsSkippedWithoutStallingTheCast() throws Exception {
        setUp();
        var to = frames.receiver(tab, frames.start());
        to.accept(new BrowserTab.Frame(new byte[] {1, 2, 3}, 4, 10, 10));
        runAll(decodes);
        runAll(fx);
        assertEquals(List.of(), log);
        assertEquals(List.of(4), tab.acks);
    }

    /**
     * A frame on its way when the pane was closed (its decoder shut down) is let go, and acknowledged: before, the
     * decoder's rejection was thrown into the browser connection's thread.
     */
    @Test
    void aFrameThatArrivesAfterThePaneClosedIsLetGoQuietly() throws Exception {
        tab = (FakeBrowserEngine.Tab) new FakeBrowserEngine().openTab();
        java.util.concurrent.ExecutorService closed = java.util.concurrent.Executors.newSingleThreadExecutor();
        closed.shutdown();
        frames = new AdePreviewFrames(closed, fx::add, (image, w, h) -> log.add("show"));
        var to = frames.receiver(tab, frames.start());
        to.accept(new BrowserTab.Frame(jpeg(10, 10), 1, 10, 10));
        to.accept(new BrowserTab.Frame(jpeg(10, 10), 2, 10, 10));
        assertEquals(List.of(), log);
        assertEquals(2, frames.received());
        assertEquals(2, frames.dropped(), "neither is drawn, and neither waits");
        assertEquals(List.of(1, 2), tab.acks);
    }
}
