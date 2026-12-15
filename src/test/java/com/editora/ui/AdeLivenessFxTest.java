package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ListCell;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import com.editora.git.GitChanges;
import com.editora.git.GitService;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * P11 of docs/ade-redesign-proposals-2026-12-12.md, "Liveness you can feel" (docs/ade-ui-design.md, "Motion"): the
 * working rows and the header's state pill pulse on one clock for the whole window, however many rows work; the clock
 * stops when nothing works and while the window is iconified or hidden; a background session that finishes or begins
 * waiting flashes its row once; reduced motion makes every animation instant; and something new arriving never moves
 * what the user reads further up.
 */
@Tag("fx")
class AdeLivenessFxTest {

    private static final long NOW = 1_800_000_000_000L;

    private final List<Stage> stages = new ArrayList<>();

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void cleanUp() throws Exception {
        FxTestSupport.runOnFx(() -> {
            stages.forEach(Stage::close);
            AdeMotion.setReduceMotion(false);
            AdeMotion.setSystemReducedForTest(null);
        });
    }

    private static final class Quiet implements AdeSessionList.Actions {
        @Override
        public void selected(@Nullable SessionRecord record) {}

        @Override
        public void open(SessionRecord record) {}

        @Override
        public void rename(SessionRecord record) {}

        @Override
        public void archive(SessionRecord record, boolean archived) {}

        @Override
        public void delete(SessionRecord record) {}

        @Override
        public void togglePin(SessionRecord record) {}

        @Override
        public void toggleUnread(SessionRecord record) {}

        @Override
        public void newSession() {}
    }

    /** A header host that reads nothing: the header's state pill is what these tests look at. */
    private static final class StillHost implements AdeSessionHeader.Host {
        @Override
        public void changes(Path folder, GitService.ChangesBase base, Consumer<GitChanges.Result> done) {}

        @Override
        public void branchOf(Path folder, Consumer<String> done) {}

        @Override
        public void run(String id) {}
    }

    private static SessionRecord chat(String title, SessionRecord.Status status, int minutesAgo) {
        return SessionRecord.create("claude", "/src/alpha", title, NOW - minutesAgo * 60_000L)
                .withStatus(status);
    }

    private static List<SessionRecord> working(int n) {
        List<SessionRecord> out = new ArrayList<>();
        for (int i = 1; i <= n; i++) {
            out.add(chat("working " + i, SessionRecord.Status.WORKING, i));
        }
        return out;
    }

    /** {@code root} shown on a stage of its own, laid out, so a list's rows are cells. */
    private Stage shown(javafx.scene.Parent root, double w, double h) {
        Stage stage = new Stage();
        Scene scene = new Scene(root, w, h);
        scene.getStylesheets().addAll(AdeChrome.sheets());
        stage.setScene(scene);
        stage.show();
        root.applyCss();
        root.layout();
        stages.add(stage);
        return stage;
    }

    private static Node dotOf(AdeSessionList list, SessionRecord r) {
        ListCell<?> cell = list.rowOf(r.id());
        assertNotNull(cell, "a row shows " + r.title());
        return cell.lookup(".ade-dot");
    }

    /** The row's flash: its strength (0 when it shows none) and its kind. */
    private static double flashOf(AdeSessionList list, SessionRecord r) {
        ListCell<?> cell = list.rowOf(r.id());
        assertNotNull(cell, "a row shows " + r.title());
        Node f = cell.lookup(".ade-row-flash");
        return f == null || !f.isVisible() ? 0 : f.getOpacity();
    }

    private static boolean flashKind(AdeSessionList list, SessionRecord r, String kind) {
        ListCell<?> cell = list.rowOf(r.id());
        Node f = cell == null ? null : cell.lookup(".ade-row-flash");
        return f != null && f.getStyleClass().contains("ade-row-flash-" + kind);
    }

    /**
     * One working row or ten, the list is one client of the window's one clock: no row has a timer of its own. Every
     * working row's dot and the header's state glyph show the same pulse at the same frame; a row that does not work
     * stays at full opacity.
     */
    @Test
    void oneClockPulsesEveryWorkingRowAndThePillHoweverManyWork() throws Exception {
        long[] t = {AdeMotion.PULSE_MILLIS * 4}; // a beat begins
        AdeSessionList list = FxTestSupport.callOnFx(() -> new AdeSessionList(new Quiet(), null));
        AdeSessionHeader header = FxTestSupport.callOnFx(() -> new AdeSessionHeader(new StillHost()));
        FxTestSupport.runOnFx(() -> {
            AdeMotion.Clock clock = new AdeMotion.Clock();
            clock.millis = () -> t[0];
            list.setMotion(clock);
            header.setMotion(clock);
            list.setRecords(working(1));
            Stage stage = shown(new javafx.scene.layout.VBox(header, list), 360, 900);
            clock.follow(stage);
            assertTrue(clock.running(), "a chat works in a window that shows: the clock runs");
            assertEquals(1, clock.clients(), "one working row: the list is one client");

            SessionRecord idle = chat("idle", SessionRecord.Status.DONE, 0);
            List<SessionRecord> ten = new ArrayList<>(working(10));
            ten.add(idle);
            list.setRecords(ten);
            header.show(ten.getFirst(), Path.of("/src/alpha"));
            list.applyCss();
            list.layout();
            assertSame(clock, list.motion(), "the list pulses on the clock it was given");
            assertEquals(
                    2, clock.clients(), "ten working rows and the pill: still the list's one client, and the pill's");
            assertTrue(header.statePulses(), "the header's state glyph pulses while its session works");

            t[0] += AdeMotion.PULSE_MILLIS / 2; // halfway through a beat: the dimmest
            int frames = clock.frames();
            clock.frame();
            assertEquals(frames + 1, clock.frames(), "one frame for every row");
            double level = AdeMotion.pulseLevel(t[0]);
            assertTrue(level < 0.5, "halfway, the pulse is dim: " + level);
            int onScreen = 0;
            for (SessionRecord r : ten.subList(0, 10)) {
                if (list.rowOf(r.id()) != null) {
                    onScreen++;
                    assertEquals(
                            level, dotOf(list, r).getOpacity(), 1e-9, "every working row in one beat: " + r.title());
                }
            }
            assertTrue(onScreen >= 5, "most working rows on screen: " + onScreen);
            assertEquals(level, header.statePill().glyph().getOpacity(), 1e-9, "the pill's glyph in the same beat");
            assertEquals(1, header.statePill().opacityProperty().get(), 1e-9, "the pill's words do not pulse");
            if (list.rowOf(idle.id()) != null) {
                assertEquals(1, dotOf(list, idle).getOpacity(), 1e-9, "a row that does not work stays still");
            }
        });
    }

    /**
     * The clock runs only while something works in a window that can be seen: it stops when the last chat stops
     * working, while the window is iconified or hidden, and comes back with it; stopped, every dot is at full opacity.
     */
    @Test
    void theClockStopsWhenNothingWorksAndWhileTheWindowIsIconifiedOrHidden() throws Exception {
        AdeSessionList list = FxTestSupport.callOnFx(() -> new AdeSessionList(new Quiet(), null));
        List<SessionRecord> chats = working(2);
        Stage stage = FxTestSupport.callOnFx(() -> {
            list.setRecords(chats);
            return shown(list, 320, 600);
        });
        FxTestSupport.runOnFx(() -> {
            AdeMotion.Clock clock = list.motion();
            assertSame(stage, clock.window(), "the list's own clock follows the list's window");
            assertTrue(clock.running());
            stage.hide();
            assertFalse(clock.running(), "a hidden window: no frames");
            stage.show();
            assertTrue(clock.running(), "shown again: it pulses again");
            stage.setIconified(true);
        });
        if (FxTestSupport.callOnFx(stage::isIconified)) { // where the platform minimises at all
            FxTestSupport.runOnFx(() -> {
                assertFalse(list.motion().running(), "an iconified window: no frames");
                stage.setIconified(false);
                assertTrue(list.motion().running(), "restored: it pulses again");
            });
        }
        FxTestSupport.runOnFx(() -> {
            AdeMotion.Clock clock = list.motion();
            clock.frame();
            list.setRecords(List.of(
                    chats.get(0).withStatus(SessionRecord.Status.IDLE),
                    chats.get(1).withStatus(SessionRecord.Status.IDLE)));
            list.applyCss();
            list.layout();
            assertFalse(clock.running(), "nothing works: the clock stops");
            assertEquals(0, clock.clients());
            assertEquals(1, dotOf(list, chats.get(0)).getOpacity(), 1e-9, "the dot settles at full opacity");
        });
    }

    /**
     * A background chat whose turn finished flashes its row once, in the accent: up, held, and gone after {@link
     * AdeMotion#FLASH_MILLIS}; listed again unchanged, it does not flash again. One that begins waiting flashes amber;
     * one that failed, red. The chat the window shows does not flash: the change is in front of the user already.
     */
    @Test
    void aBackgroundSessionThatFinishesFlashesItsRowOnce() throws Exception {
        long[] t = {50_000};
        SessionRecord shownChat = chat("shown", SessionRecord.Status.WORKING, 1);
        SessionRecord finishes = chat("finishes", SessionRecord.Status.WORKING, 2);
        SessionRecord waits = chat("waits", SessionRecord.Status.WORKING, 3);
        SessionRecord fails = chat("fails", SessionRecord.Status.WORKING, 4);
        AdeSessionList list = FxTestSupport.callOnFx(() -> new AdeSessionList(new Quiet(), null));
        FxTestSupport.runOnFx(() -> {
            list.motion().millis = () -> t[0];
            list.setRecords(List.of(shownChat, finishes, waits, fails));
            shown(list, 320, 600);
            assertTrue(list.select(shownChat.id()));
            list.setRecords(List.of(
                    shownChat.withStatus(SessionRecord.Status.DONE),
                    finishes.withStatus(SessionRecord.Status.DONE),
                    waits.withStatus(SessionRecord.Status.NEEDS_YOU),
                    fails.withStatus(SessionRecord.Status.FAILED)));
            list.applyCss();
            list.layout();
            AdeMotion.Clock clock = list.motion();
            assertEquals(
                    java.util.Set.of(finishes.id(), waits.id(), fails.id()),
                    list.flashes().keys(),
                    "the three background chats flash; the one shown does not");
            assertTrue(clock.running(), "nothing works now, but rows flash: the clock runs for them");

            t[0] += AdeMotion.FLASH_RISE_MILLIS + 100; // risen, held
            clock.frame();
            assertEquals(1, flashOf(list, finishes), 1e-9, "at its height");
            assertTrue(flashKind(list, finishes, "done"), "a finished turn flashes in the accent");
            assertTrue(flashKind(list, waits, "needs-you"), "waiting on you flashes amber");
            assertTrue(flashKind(list, fails, "failed"), "a failure flashes red");
            assertEquals(0, flashOf(list, shownChat), 1e-9);

            t[0] += AdeMotion.FLASH_HOLD_MILLIS + AdeMotion.FLASH_FALL_MILLIS / 2;
            clock.frame();
            double fading = flashOf(list, finishes);
            assertTrue(fading > 0 && fading < 1, "fading: " + fading);

            t[0] += AdeMotion.FLASH_MILLIS;
            clock.frame();
            assertEquals(0, flashOf(list, finishes), 1e-9, "settled: no flash");
            assertTrue(list.flashes().keys().isEmpty());
            assertFalse(clock.running(), "nothing works or flashes: the clock stops");

            list.setRecords(List.of(
                    shownChat.withStatus(SessionRecord.Status.DONE),
                    finishes.withStatus(SessionRecord.Status.DONE).withUnread(true),
                    waits.withStatus(SessionRecord.Status.NEEDS_YOU),
                    fails.withStatus(SessionRecord.Status.FAILED)));
            assertTrue(list.flashes().keys().isEmpty(), "listed again, unchanged: no second flash");
            assertFalse(clock.running());
        });
    }

    /**
     * Reduced motion, from Settings or the system: no pulse (the clock does not run, every dot at full opacity), no
     * flash, no fade (what appears shows at once, in its place), and the transcript's ticker shows a still ring in
     * place of its spinner. Turned on while things move, they stop where they end.
     */
    @Test
    void reducedMotionMakesEveryAnimationInstant() throws Exception {
        SessionRecord a = chat("a", SessionRecord.Status.WORKING, 1);
        SessionRecord b = chat("b", SessionRecord.Status.WORKING, 2);
        AdeSessionList list = FxTestSupport.callOnFx(() -> new AdeSessionList(new Quiet(), null));
        Region earlier = new Region();
        Region arriving = new Region();
        FxTestSupport.runOnFx(() -> {
            // The count of fades is the app's: one an earlier test started may still run (seen on macOS CI, count 2).
            // Turning reduced motion on ends every fade where it ends; off again, this test starts with none.
            AdeMotion.setReduceMotion(true);
            AdeMotion.setReduceMotion(false);
            assertEquals(0, AdeMotion.arriving(), "no fade left from an earlier test");
            list.setRecords(List.of(a, b));
            shown(new StackPane(list, earlier, arriving), 320, 600);
            assertTrue(list.motion().running(), "before: it pulses");
            // Fades are counted across the app, and one from another view (or an earlier test on this FX thread) can
            // still be running: count this one on top of what was already arriving.
            AdeMotion.appear(earlier, false);
            int before = AdeMotion.arriving();
            AdeMotion.appear(arriving, true);
            assertEquals(before + 1, AdeMotion.arriving(), "and something fades in");

            // Turned on while they move: they stop, in their end state.
            AdeMotion.setReduceMotion(true);
            assertFalse(list.motion().running(), "no pulse");
            assertEquals(1, dotOf(list, a).getOpacity(), 1e-9, "the dot at full opacity");
            assertEquals(0, AdeMotion.arriving(), "every fade ended, the other view's too");
            assertEquals(1, arriving.getOpacity(), 1e-9, "shown");
            assertEquals(0, arriving.getTranslateY(), 1e-9, "in its place");
            assertEquals(1, earlier.getOpacity(), 1e-9, "the other view's shown too");

            // While on: nothing starts.
            list.setRecords(List.of(a.withStatus(SessionRecord.Status.DONE), b));
            assertTrue(list.flashes().keys().isEmpty(), "no flash for a background chat that finished");
            assertFalse(list.motion().running());
            int started = AdeMotion.appearsStarted();
            Region next = new Region();
            next.setOpacity(0.2);
            AdeMotion.appear(next, true);
            assertEquals(started, AdeMotion.appearsStarted(), "no fade starts");
            assertEquals(1, next.getOpacity(), 1e-9, "it shows at once");
        });

        // The system's setting does the same with the ADE's own off; the ticker's spinner gives way to a still ring.
        TranscriptModel model = new TranscriptModel();
        AdeTranscript view = FxTestSupport.callOnFx(() -> {
            AdeMotion.setReduceMotion(false);
            AdeMotion.setSystemReducedForTest(true);
            AdeTranscript t = new AdeTranscript(model, location -> {});
            shown(new StackPane(t), 900, 500);
            t.attach();
            return t;
        });
        int started = FxTestSupport.callOnFx(AdeMotion::appearsStarted);
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.Busy(true));
            model.add(new TranscriptEvent.UserPrompt("Go", null, false));
            model.add(new TranscriptEvent.AgentText("Working on it."));
        });
        OnFx.pulses(2);
        FxTestSupport.runOnFx(() -> {
            assertFalse(view.spinnerTurns(), "the ticker shows a still ring");
            assertEquals(started, AdeMotion.appearsStarted(), "no entry faded in");
            for (Node n : view.flow().lookupAll(".ade-entry")) {
                assertEquals(1, ((StackPane) n).getChildren().getFirst().getOpacity(), 1e-9, "shown at once");
            }
            AdeMotion.setSystemReducedForTest(false);
            view.motionChanged();
            assertTrue(view.spinnerTurns(), "motion back: the spinner turns");
            model.add(new TranscriptEvent.Busy(false));
        });
    }

    /**
     * Something new at the end fades in while the transcript follows its end; once the user scrolls up to read, what
     * arrives neither moves the view nor fades in off screen: the place they read stays put.
     */
    @Test
    void nothingMovesWhileTheUserReadsFurtherUp() throws Exception {
        TranscriptModel model = new TranscriptModel();
        FxTestSupport.runOnFx(() -> AdeTranscriptCostFxTest.fill(model, 0, 30));
        AdeTranscript view = FxTestSupport.callOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, location -> {});
            shown(new StackPane(t), 900, 500);
            t.attach();
            return t;
        });
        OnFx.pulses(2);
        int before = FxTestSupport.callOnFx(AdeMotion::appearsStarted);
        FxTestSupport.runOnFx(() -> model.add(new TranscriptEvent.UserPrompt("One more question", null, false)));
        OnFx.pulses(2);
        FxTestSupport.runOnFx(() -> {
            assertTrue(view.following());
            assertTrue(AdeMotion.appearsStarted() > before, "following the end: the new prompt fades in");
        });

        // The user goes to the top (Ctrl+Home, ⌘Home on macOS): the transcript no longer follows its end.
        boolean mac = com.editora.command.KeymapManager.isMac();
        FxTestSupport.runOnFx(() -> Event.fireEvent(
                view.flow(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.HOME, false, !mac, false, mac)));
        OnFx.pulses(2);
        double[] at = new double[2];
        FxTestSupport.runOnFx(() -> {
            assertFalse(view.following());
            at[0] = view.flow().getEstimatedScrollY();
            at[1] = view.flow().getFirstVisibleIndex();
        });
        int reading = FxTestSupport.callOnFx(AdeMotion::appearsStarted);
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.AgentText("An answer arrives below."));
            model.add(new TranscriptEvent.ToolCall(new com.editora.agent.AcpJson.ToolCall(
                    "late", "Read Late.java", "read", "completed", List.of(), "", null)));
            model.add(new TranscriptEvent.Line("more"));
        });
        OnFx.pulses(3);
        FxTestSupport.runOnFx(() -> {
            assertFalse(view.following(), "still reading further up");
            assertEquals(at[0], view.flow().getEstimatedScrollY(), 0.5, "the view did not move");
            assertEquals(at[1], view.flow().getFirstVisibleIndex(), "the same entry at the top");
            assertEquals(reading, AdeMotion.appearsStarted(), "nothing faded in off screen");
        });
    }

    /**
     * Streamed text settles without jitter (P11's check of P2's path): as a reply arrives in chunks, across a bold run, a
     * list and a code block, each render lands only the reply's unsettled tail, and the reply in the answer column never
     * gets shorter on the way after its first render. A taller-then-shorter step would be a re-wrap the user sees as a
     * flicker. Measured on P2's path before P11: no such step, so P11 changes nothing there.
     */
    @Test
    void aStreamedReplyNeverShrinksAsItGrows() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTranscript view = FxTestSupport.callOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, location -> {});
            shown(new StackPane(t), 900, 700);
            t.attach();
            model.add(new TranscriptEvent.Busy(true));
            model.add(new TranscriptEvent.UserPrompt("Explain the build", null, false));
            return t;
        });
        String reply = "The build runs in **three steps**, and each one reads what the one before it wrote. First, "
                + "`mvn compile` turns the sources into classes.\n\nThen:\n\n- the tests run against them,\n- the "
                + "jar is packed,\n- and the image is made last.\n\n```java\nclass Main {\n    public static void "
                + "main(String[] args) {\n        System.out.println(\"hello\");\n    }\n}\n```\n\nThat is all "
                + "there is to it: nothing else runs, and nothing waits on the network once the cache is warm.";
        List<Double> heights = new ArrayList<>();
        int shrinks = 0;
        double worst = 0;
        double firstRender = 0;
        for (int at = 0; at < reply.length(); at += 7) {
            String chunk = reply.substring(at, Math.min(reply.length(), at + 7));
            FxTestSupport.runOnFx(() -> model.add(new TranscriptEvent.AgentText(chunk)));
            for (int step = 0; step < 2; step++) { // the frame after the chunk, then the one after its render
                if (step == 1) {
                    FxTestSupport.runOnFx(view::renderStreaming);
                    OnFx.until(() -> !view.rendering(), "the render landed");
                }
                OnFx.pulses(1);
                double h = FxTestSupport.callOnFx(() -> {
                    Node node = view.shownEntries().getLast().node;
                    return node == null ? 0.0 : node.getLayoutBounds().getHeight();
                });
                if (heights.size() == 1) {
                    firstRender = heights.getLast() - h; // the plain first chunk, then its first render
                } else if (!heights.isEmpty() && h < heights.getLast() - 0.5) {
                    shrinks++;
                    worst = Math.max(worst, heights.getLast() - h);
                }
                heights.add(h);
            }
        }
        System.out.printf(
                java.util.Locale.ROOT,
                "PERF-ADE-LIVENESS stream.frames %d stream.shrinks %d stream.worst_px %.1f stream.first_render_px %.1f%n",
                heights.size(),
                shrinks,
                worst,
                firstRender);
        FxTestSupport.runOnFx(() -> model.add(new TranscriptEvent.Busy(false)));
        assertTrue(heights.getLast() > 100, "the reply grew: " + heights.getLast());
        assertEquals(0, shrinks, "the reply got shorter " + shrinks + " times, by up to " + worst + " px");
        // Its first render may settle the first line by a pixel (line height of plain text against Markdown's); the
        // reply fades in over that frame (AdeMotion.APPEAR), so it is not seen as a jump.
        assertTrue(Math.abs(firstRender) <= 1.5, "the first render moved the reply by " + firstRender + " px");
    }
}
