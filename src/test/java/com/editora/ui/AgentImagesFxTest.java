package com.editora.ui;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.imageio.ImageIO;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import com.editora.agent.AcpJson;
import com.editora.agent.TranscriptImage;
import com.editora.editor.PressableBox;
import com.editora.perf.BlockingSites;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptLog;
import com.editora.session.TranscriptModel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pictures in the transcript (ADE vs Claude Code Desktop gap G5, docs/ade-transcript.md "Images"): a tool's screenshot
 * shows as a thumbnail in its card, a prompt's attachment on its card, in the ADE window and the IDE's AI Agent panel;
 * a thumbnail opens the picture whole in the viewer (Copy Image, Save As…, Esc); pictures are decoded small and off
 * the FX thread; a closed session shows them from its log's folder; and fifty screenshots cost the heap little.
 */
@Tag("fx")
class AgentImagesFxTest {

    @TempDir
    Path dir;

    private final List<Stage> stages = new ArrayList<>();

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @BeforeEach
    void freshCache() throws Exception {
        FxTestSupport.runOnFx(AgentImages::clearCache);
    }

    @AfterEach
    void closeStages() throws Exception {
        BlockingSites.listenForTest(null);
        AgentImageViewer.saveTargetForTest = null;
        FxTestSupport.runOnFx(() -> {
            stages.forEach(Stage::close);
            AgentImageViewer v = AgentImageViewer.last();
            if (v != null) {
                v.stage().close();
            }
        });
    }

    /** A screenshot-like picture of {@code w} × {@code h}, its pixel at (0, 0) set to {@code seed}. */
    static byte[] png(int w, int h, int seed) throws Exception {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = img.createGraphics();
        g.setColor(new java.awt.Color(0xF4F6F8));
        g.fillRect(0, 0, w, h);
        g.setColor(new java.awt.Color(0x2A6FDB));
        for (int y = 40; y < h; y += 36) {
            g.fillRect(24, y, (w - 48) * ((y * 7 + seed) % 10 + 1) / 11, 14);
        }
        g.dispose();
        img.setRGB(0, 0, seed & 0xFFFFFF);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    private static AcpJson.ToolCall shotCall(String id, byte[] png) {
        TranscriptImage image =
                TranscriptImage.ofBase64("", "image/png", Base64.getEncoder().encodeToString(png));
        return new AcpJson.ToolCall(
                id,
                "Take browser screenshot",
                "other",
                "completed",
                List.of(),
                "A screenshot of the page",
                null,
                List.of(),
                null,
                List.of(java.util.Objects.requireNonNull(image)));
    }

    private AdeTranscript shown(TranscriptModel model) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, location -> {});
            t.setAlwaysExpandWork(true); // the turns' cards shown, not folded into their work lines (P2)
            Stage stage = new Stage();
            stage.setScene(new Scene(new StackPane(t), 900, 700));
            stage.show();
            stages.add(stage);
            t.attach();
            return t;
        });
    }

    private static List<PressableBox> thumbs(Node root) {
        List<PressableBox> out = new ArrayList<>();
        for (Node n : root.lookupAll("." + AgentImages.THUMB_CLASS)) {
            out.add((PressableBox) n);
        }
        return out;
    }

    private static boolean landed(PressableBox thumb) {
        return thumb.lookup(".image-view") instanceof ImageView v && v.getImage() != null;
    }

    private static AgentToolCard card(AdeTranscript view, String id) {
        for (AdeTranscriptEntry e : view.entries()) {
            if (e instanceof AdeTranscriptEntry.Tool t && t.id.equals(id) && t.node instanceof AgentToolCard c) {
                return c;
            }
        }
        throw new AssertionError("no card for " + id);
    }

    @Test
    void aToolsScreenshotIsAThumbnailInItsClosedCardDecodedSmallAndOffTheFxThread() throws Exception {
        Set<String> onFx = ConcurrentHashMap.newKeySet();
        Set<String> heard = ConcurrentHashMap.newKeySet();
        BlockingSites.listenForTest((site, thread) -> {
            if (site.equals(AgentImages.DECODE_SITE) || site.equals(TranscriptImage.READ_SITE)) {
                heard.add(site);
                if (Platform.isFxApplicationThread()) {
                    onFx.add(site);
                }
            }
        });
        TranscriptModel model = new TranscriptModel();
        AdeTranscript view = shown(model);
        byte[] png = png(1280, 800, 1);
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.UserPrompt("Check the page", null, false));
            model.add(new TranscriptEvent.ToolCall(shotCall("t1", png)));
            view.flow().layout();
        });
        AgentToolCard card = FxTestSupport.callOnFx(() -> card(view, "t1"));
        FxTestSupport.runOnFx(() -> {
            assertFalse(card.expanded(), "a screenshot shows without opening the card");
            assertNotNull(card.imageStrip());
            PressableBox thumb = thumbs(card).getFirst();
            assertEquals("Take browser screenshot screenshot", thumb.getAccessibleText());
            assertTrue(thumb.isFocusTraversable(), "a Tab stop");
        });
        FxTestSupport.awaitFxCondition(() -> landed(thumbs(card).getFirst()), "the thumbnail's decode");
        FxTestSupport.runOnFx(() -> {
            ImageView v = (ImageView) thumbs(card).getFirst().lookup(".image-view");
            assertTrue(v.getImage().getWidth() <= AgentImages.THUMB_WIDTH * 2, "decoded small");
            assertEquals(1280.0 / 800.0, v.getImage().getWidth() / v.getImage().getHeight(), 0.02, "aspect kept");
            assertTrue(v.getFitWidth() <= com.editora.editor.UiZoom.px(AgentImages.THUMB_WIDTH));
            assertTrue(v.getFitHeight() <= com.editora.editor.UiZoom.px(AgentImages.THUMB_HEIGHT));
        });
        assertTrue(heard.contains(AgentImages.DECODE_SITE));
        assertEquals(Set.of(), onFx, "no picture is read or decoded on the FX thread");

        // Built again (scrolled back): shown at once from the kept thumbnail, not decoded again.
        int decodes = AgentImages.decodes();
        FxTestSupport.runOnFx(() -> {
            AdeTranscriptEntry.Tool tool = (AdeTranscriptEntry.Tool) view.entries().stream()
                    .filter(e -> e instanceof AdeTranscriptEntry.Tool)
                    .findFirst()
                    .orElseThrow();
            Node rebuilt = tool.build(view);
            assertTrue(landed(thumbs(rebuilt).getFirst()));
        });
        assertEquals(decodes, AgentImages.decodes());
    }

    @Test
    void aThumbnailOpensTheViewerWhichCopiesSavesAndClosesOnEsc() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTranscript view = shown(model);
        byte[] png = png(640, 400, 2);
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.ToolCall(shotCall("t1", png)));
            view.flow().layout();
            thumbs(card(view, "t1")).getFirst().fire();
        });
        AgentImageViewer viewer = FxTestSupport.callOnFx(AgentImageViewer::last);
        assertNotNull(viewer);
        FxTestSupport.awaitFxCondition(() -> viewer.shown() != null, "the whole picture");
        FxTestSupport.runOnFx(() -> {
            assertTrue(viewer.stage().isShowing());
            assertEquals(stages.getFirst(), viewer.stage().getOwner(), "owned by the window the thumbnail is in");
            assertEquals(640, viewer.shown().getWidth(), "whole, not the thumbnail");
            assertEquals("Take browser screenshot screenshot", viewer.view().getAccessibleText());
            assertTrue(viewer.view().isPreserveRatio(), "fitted to the window, its aspect kept");
            viewer.copyImage();
            assertTrue(Clipboard.getSystemClipboard().hasImage());
        });
        Path saved = dir.resolve("saved.png");
        AgentImageViewer.saveTargetForTest = saved;
        FxTestSupport.runOnFx(viewer::saveAs);
        FxTestSupport.awaitFxCondition(() -> Files.exists(saved) && Files.size(saved) == png.length, "the save");
        assertArrayEquals(png, Files.readAllBytes(saved));
        FxTestSupport.runOnFx(() -> {
            assertEquals("image.png", viewer.fileName());
            Node target = viewer.stage().getScene().getRoot();
            javafx.event.Event.fireEvent(
                    target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
            assertFalse(viewer.stage().isShowing(), "Esc closes it");
            assertNull(viewer.shown(), "the whole picture is let go with its window");
        });
    }

    private static String status(AgentImageViewer viewer) {
        return ((Label) viewer.stage().getScene().getRoot().lookup(".agent-image-viewer-status")).getText();
    }

    private static KeyEvent shortcut(KeyCode code) {
        boolean mac = System.getProperty("os.name", "").startsWith("Mac");
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, !mac, false, mac);
    }

    @Test
    void theViewerSaysWhenAPictureIsGoneFollowsItsOwnersLookAndItsKeysCopyAndSave() throws Exception {
        // a picture dropped by the cap, and an attachment deleted since: each says so, nothing to copy or save
        AgentImageViewer dropped = FxTestSupport.callOnFx(
                () -> AgentImageViewer.show(null, TranscriptImage.notKept("old.png", "image/png"), "old.png"));
        Path goneFile = dir.resolve("gone.png");
        AgentImageViewer gone = FxTestSupport.callOnFx(() ->
                AgentImageViewer.show(null, TranscriptImage.ofFile(goneFile, "gone.png", "image/png"), "gone.png"));
        FxTestSupport.awaitFxCondition(() -> status(gone).contains("not kept"), "the missing file is told");
        Path nowhere = dir.resolve("nowhere.png");
        AgentImageViewer.saveTargetForTest = nowhere;
        FxTestSupport.runOnFx(gone::saveAs);
        FxTestSupport.awaitFxCondition(() -> status(gone).contains(nowhere.toString()), "the failed save is told");
        assertFalse(Files.exists(nowhere));
        FxTestSupport.runOnFx(() -> {
            assertEquals("old.png: not kept", status(dropped));
            assertNull(dropped.shown());
            dropped.stage().close();
            gone.stage().close();
        });

        // over a window: its look is followed, and Ctrl/Cmd+C and +S copy and save
        Stage owner = FxTestSupport.callOnFx(() -> {
            Stage stage = new Stage();
            stage.setScene(new Scene(new StackPane(), 200, 100));
            stage.show();
            stages.add(stage);
            return stage;
        });
        byte[] png = png(120, 80, 9);
        AgentImageViewer viewer = FxTestSupport.callOnFx(
                () -> AgentImageViewer.show(owner, TranscriptImage.ofBytes("shot", "image/png", png), "shot"));
        FxTestSupport.awaitFxCondition(() -> viewer.shown() != null, "the whole picture");
        Path saved = dir.resolve("keyed.png");
        AgentImageViewer.saveTargetForTest = saved;
        FxTestSupport.runOnFx(() -> {
            assertEquals("shot.png", viewer.fileName(), "its name, with its type's extension");
            owner.getScene().getStylesheets().add("data:text/css,.root{}");
            assertEquals(
                    owner.getScene().getStylesheets(), viewer.stage().getScene().getStylesheets());
            Clipboard.getSystemClipboard().clear();
            Node root = viewer.stage().getScene().getRoot();
            javafx.event.Event.fireEvent(root, shortcut(KeyCode.C));
            assertTrue(Clipboard.getSystemClipboard().hasImage(), "Shortcut+C copies the picture");
            javafx.event.Event.fireEvent(root, shortcut(KeyCode.S));
        });
        FxTestSupport.awaitFxCondition(() -> Files.exists(saved) && Files.size(saved) == png.length, "Shortcut+S");
        assertArrayEquals(png, Files.readAllBytes(saved));
    }

    @Test
    void aPromptsPictureIsAThumbnailOnItsCardNamedByItsFileInTheAdeAndTheIdePanel() throws Exception {
        Path file = dir.resolve("mockup.png");
        Files.write(file, png(300, 200, 3));
        TranscriptModel model = new TranscriptModel();
        AgentPanel panel = FxTestSupport.callOnFx(() -> {
            AgentPanel p = new AgentPanel(() -> {}, () -> {}, () -> {}, () -> {}, () -> {}, () -> {}, path -> {});
            model.attach(new AgentPanelView(p, model));
            Stage stage = new Stage();
            stage.setScene(new Scene(p, 600, 700)); // its transcript is in a scroll pane: there once it has a skin
            stage.show();
            stages.add(stage);
            return p;
        });
        AdeTranscript view = shown(model);
        List<AgentMention> attached = List.of(AgentMention.upload(file), AgentMention.upload(dir.resolve("notes.txt")));
        AcpJson.ToolCall shot = shotCall("t9", png(200, 100, 4));
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.UserPrompt("Build this", null, false)
                    .withImages(AgentCoordinator.attachedImages(attached)));
            model.add(new TranscriptEvent.ToolCall(shot));
            view.flow().layout();
        });
        FxTestSupport.runOnFx(() -> {
            AdeTranscriptEntry.Prompt prompt =
                    (AdeTranscriptEntry.Prompt) view.entries().getFirst();
            assertEquals(1, prompt.images.size(), "only the picture: a text file is no thumbnail");
            List<PressableBox> onCard = thumbs(prompt.node);
            assertEquals(1, onCard.size());
            assertEquals("mockup.png", onCard.getFirst().getAccessibleText());
            panel.applyCss();
            panel.layout();
            List<PressableBox> inPanel = thumbs(panel);
            assertEquals(2, inPanel.size(), "the IDE panel shows the prompt's and the tool's");
            assertEquals("mockup.png", inPanel.getFirst().getAccessibleText());
            assertEquals("Take browser screenshot screenshot", inPanel.get(1).getAccessibleText());
        });
        FxTestSupport.awaitFxCondition(() -> thumbs(panel).stream().allMatch(AgentImagesFxTest::landed), "decodes");
    }

    /**
     * A picture attached to the prompt and not sent yet is a square composer tile: the square is there before the
     * picture lands (no jump), the picture fits inside it, and it is decoded apart from the transcript's thumbnail of
     * the same picture (another size), off the FX thread.
     */
    @Test
    void aComposerTileIsASquareWithThePictureFittedInsideDecodedOffTheFxThread() throws Exception {
        Path file = dir.resolve("wide.png");
        Files.write(file, png(1200, 400, 7));
        Set<String> onFx = ConcurrentHashMap.newKeySet();
        BlockingSites.listenForTest((site, thread) -> {
            if (site.equals(AgentImages.DECODE_SITE) && Platform.isFxApplicationThread()) {
                onFx.add(site);
            }
        });
        TranscriptImage image = TranscriptImage.ofFile(file, "wide.png", "image/png");
        int before = AgentImages.decodes();
        StackPane tile = FxTestSupport.callOnFx(() -> {
            StackPane t = AgentImages.tile(image, "wide.png", () -> {});
            Stage stage = new Stage();
            stage.setScene(new Scene(new StackPane(t), 300, 300));
            stage.show();
            stages.add(stage);
            Node frame = t.lookup(".agent-image-frame");
            double side = com.editora.editor.UiZoom.px(AgentImages.TILE_SIDE);
            assertEquals(side, frame.prefWidth(-1), 0.5, "square before the picture lands");
            assertEquals(side, frame.prefHeight(-1), 0.5);
            return t;
        });
        FxTestSupport.awaitFxCondition(
                () -> tile.lookup(".image-view") instanceof ImageView v && v.getImage() != null, "the tile's picture");
        FxTestSupport.runOnFx(() -> {
            ImageView view = (ImageView) tile.lookup(".image-view");
            double side = com.editora.editor.UiZoom.px(AgentImages.TILE_SIDE);
            assertTrue(
                    view.getImage().getWidth() <= side * 2 + 1,
                    "decoded small: " + view.getImage().getWidth());
            assertEquals(side, view.getFitWidth(), 0.5);
            assertEquals(side, view.getFitHeight(), 0.5);
        });
        assertEquals(before + 1, AgentImages.decodes());
        assertTrue(onFx.isEmpty(), "never decoded on the FX thread");
    }

    @Test
    void aPictureNotKeptShowsAPlaceholderWithItsName() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTranscript view = shown(model);
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.UserPrompt("x", null, false)
                    .withImages(List.of(TranscriptImage.notKept("old.png", "image/png"))));
            view.flow().layout();
            PressableBox thumb = thumbs(view.entries().getFirst().node).getFirst();
            assertTrue(thumb.getStyleClass().contains("not-kept"));
            Label l = (Label) thumb.lookup(".agent-image-placeholder");
            assertTrue(l.getText().contains("old.png"), l.getText());
        });
    }

    @Test
    void aClosedSessionShowsItsPicturesFromItsFolderAndDeletingItDeletesThem() throws Exception {
        SessionCatalog catalog = SessionCatalog.open(dir);
        SessionRecord r = SessionRecord.create("claude", dir.toString(), "chat", 1);
        catalog.add(r);
        byte[] shot = png(500, 300, 5);
        Path attachedFile = dir.resolve("drawing.png");
        Files.write(attachedFile, png(120, 90, 6));
        TranscriptEvent.UserPrompt prompt = new TranscriptEvent.UserPrompt("go", null, false)
                .withImages(List.of(TranscriptImage.ofFile(attachedFile, "drawing.png", "image/png")));
        AcpJson.ToolCall call = shotCall("t1", shot);
        AdeChatLogs.write(
                catalog,
                r.id(),
                new AdeTranscriptLog.Batch(List.of(), List.of(prompt, new TranscriptEvent.ToolCall(call)), s -> s));
        assertFalse(call.images().getFirst().inMemory(), "kept on disk: let go from memory");
        Path folder = catalog.imagesFolder(r.id());
        try (var files = Files.list(folder)) {
            assertEquals(2, files.count());
        }
        assertTrue(Files.readString(catalog.transcriptFile(r.id())).length() < 2_000, "the log names, never holds");

        // Closed and shown again from its log (as AdePastChat does).
        List<Object> read = TranscriptLog.read(catalog.transcriptFile(r.id()));
        Files.delete(attachedFile); // the user's file gone: the log's copy shows
        TranscriptModel model = new TranscriptModel();
        AdeTranscript view = shown(model);
        FxTestSupport.runOnFx(() -> {
            AdeChatLogs.feed(model, "chat", read, true);
            view.flow().layout();
        });
        FxTestSupport.awaitFxCondition(
                () -> {
                    List<PressableBox> all = new ArrayList<>();
                    for (AdeTranscriptEntry e : view.entries()) {
                        if (e.node != null) {
                            all.addAll(thumbs(e.node));
                        }
                    }
                    return all.size() == 2 && all.stream().allMatch(AgentImagesFxTest::landed);
                },
                "both thumbnails from the session's folder");

        assertTrue(catalog.delete(r.id()));
        assertFalse(Files.exists(folder), "deleting the session deletes its pictures");
    }

    @Test
    void openLatestImageOpensTheNewestPictureOrSaysThereIsNone() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTranscript view = shown(model);
        FxTestSupport.runOnFx(() -> assertFalse(AdeSessions.openLatestImage(view)));
        byte[] first = png(100, 80, 7);
        byte[] second = png(140, 80, 8);
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.ToolCall(shotCall("a", first)));
            model.add(new TranscriptEvent.ToolCall(shotCall("b", second)));
            assertTrue(AdeSessions.openLatestImage(view));
        });
        AgentImageViewer viewer = FxTestSupport.callOnFx(AgentImageViewer::last);
        FxTestSupport.awaitFxCondition(() -> viewer.shown() != null, "the newest picture");
        FxTestSupport.runOnFx(() -> assertEquals(140, viewer.shown().getWidth()));
    }

    private static long usedHeap() {
        for (int i = 0; i < 4; i++) {
            // Each round waits on the collector itself: until an object let go is gone.
            java.lang.ref.WeakReference<Object> gone = new java.lang.ref.WeakReference<>(new Object());
            while (gone.get() != null) {
                System.gc();
            }
        }
        return ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed();
    }

    /**
     * Fifty 1280 × 800 screenshots in one session, every card built: the heap grows by their thumbnails and their
     * compressed bytes, not by fifty decoded screenshots (about 200 MB). Printed as {@code PERF-BUDGET} lines.
     */
    @Test
    void fiftyScreenshotsCostTheHeapLittle() throws Exception {
        int shots = 50;
        List<byte[]> pngs = new ArrayList<>();
        for (int i = 0; i < shots; i++) {
            pngs.add(png(1280, 800, 100 + i));
        }
        long pngBytes = pngs.stream().mapToLong(b -> b.length).sum();

        long before = usedHeap();
        TranscriptModel plain = new TranscriptModel();
        AdeTranscript plainView = shown(plain);
        fill(plain, plainView, shots, null);
        long withoutImages = usedHeap() - before;

        long before2 = usedHeap();
        TranscriptModel model = new TranscriptModel();
        AdeTranscript view = shown(model);
        fill(model, view, shots, pngs);
        FxTestSupport.awaitFxCondition(
                () -> {
                    int landed = 0;
                    for (AdeTranscriptEntry e : view.entries()) {
                        if (e.node instanceof AgentToolCard c
                                && landed(thumbs(c).getFirst())) {
                            landed++;
                        }
                    }
                    return landed == shots;
                },
                "every thumbnail",
                java.time.Duration.ofSeconds(60));
        long withImages = usedHeap() - before2;
        long decodedWhole = (long) shots * 1280 * 800 * 4;
        System.out.println("PERF-BUDGET agent_images.fifty_shots.png_bytes=" + pngBytes);
        System.out.println("PERF-BUDGET agent_images.fifty_shots.heap_without_images=" + withoutImages);
        System.out.println("PERF-BUDGET agent_images.fifty_shots.heap_with_images=" + withImages);
        System.out.println("PERF-BUDGET agent_images.fifty_shots.decoded_whole_would_be=" + decodedWhole);
        assertTrue(
                withImages - withoutImages < 80L * 1024 * 1024,
                "fifty screenshots added " + (withImages - withoutImages) + " bytes of heap");
        FxTestSupport.runOnFx(() -> {
            plainView.detach();
            view.detach();
        });
        for (AdeTranscriptEntry e : FxTestSupport.callOnFx(view::entries)) {
            if (e instanceof AdeTranscriptEntry.Tool t && t.state != null) {
                t.state.images().forEach(TranscriptImage::drop);
            }
        }
    }

    /** {@code shots} tool calls, each with its screenshot when {@code pngs} is given; every card built. */
    private static void fill(TranscriptModel model, AdeTranscript view, int shots, List<byte[]> pngs) throws Exception {
        for (int i = 0; i < shots; i++) {
            int n = i;
            AcpJson.ToolCall call = pngs == null
                    ? new AcpJson.ToolCall(
                            "c" + n, "Take browser screenshot", "other", "completed", List.of(), "A shot", null)
                    : shotCall("c" + n, pngs.get(n));
            FxTestSupport.runOnFx(() -> {
                model.add(new TranscriptEvent.ToolCall(call));
                view.flow().showAsFirst(view.entries().size() - 1);
                view.flow().layout();
            });
        }
    }

    @Test
    void namesSayWhatThePictureIs() {
        TranscriptImage named = TranscriptImage.notKept("a.png", "image/png");
        TranscriptImage unnamed = TranscriptImage.notKept("", "image/png");
        assertEquals("a.png", AgentImages.accessibleName(named, null, 0, 1));
        assertEquals("Image", AgentImages.accessibleName(unnamed, null, 0, 1));
        assertEquals("Read file image", AgentImages.accessibleName(unnamed, "Read file", 0, 1));
        assertEquals("Read file image, 2 of 3", AgentImages.accessibleName(unnamed, "Read file", 1, 3));
        double[] box = AgentImages.box(TranscriptImage.stored(null, "", "image/png", "0".repeat(64), 1, 1000, 4000));
        assertEquals(60, box[0], 0.5, "a tall page is cut to the thumbnail's height, its aspect kept");
        assertEquals(AgentImages.THUMB_HEIGHT, box[1]);
        assertInstanceOf(double[].class, AgentImages.box(unnamed));
    }
}
