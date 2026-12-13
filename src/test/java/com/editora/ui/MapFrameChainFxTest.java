package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import com.editora.dap.DapModels;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Map gaps round 4, item 1: the debugger's frame chain. A stop opens the cards of the frames that called the one shown,
 * each marking its call in grey and joined to its callee's card by an arrow, and every frame's card paints its locals;
 * a card a step leaves stays as an earlier stop's, dimmed with its values (the latest three), a resume unmarks them, and "Show Callers as Cards" off leaves only the
 * stop card.
 */
@Tag("fx")
class MapFrameChainFxTest {

    private static final String CALC = String.join(
            "\n",
            "package app;", // 0
            "", // 1
            "public class Calc {", // 2
            "    int add(int a, int b) {", // 3
            "        int sum = a + b;", // 4
            "        return sum;", // 5
            "    }", // 6
            "", // 7
            "    int twice(int a) {", // 8
            "        return add(a, a);", // 9
            "    }", // 10
            "}", // 11
            "");

    private static final String MAIN = String.join(
            "\n",
            "package app;", // 0
            "", // 1
            "public class Main {", // 2
            "    public static void main(String[] args) {", // 3
            "        int r = new Calc().twice(2);", // 4
            "        System.out.println(r);", // 5
            "    }", // 6
            "}", // 7
            "");

    @TempDir
    Path temp;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static DapModels.StackFrameInfo frame(int id, String name, Path file, int line) {
        return new DapModels.StackFrameInfo(id, name, file, line, 0, null, "", null, null);
    }

    /** Each frame's locals, answered at once: {@code a} holds the frame's id. */
    private static final MapDebugStop.FrameValues VALUES =
            (frame, answer) -> answer.accept(Map.of("a", String.valueOf(frame.id())));

    @Test
    void aStopOpensItsCallersCardsJoinedByArrowsWithTheirLocals() throws Exception {
        Path project = Files.createDirectories(temp.resolve("project")).toRealPath();
        Path calc = project.resolve("app/Calc.java");
        Path main = project.resolve("app/Main.java");
        Files.createDirectories(calc.getParent());
        Files.writeString(calc, CALC);
        Files.writeString(main, MAIN);
        DapModels.StackFrameInfo add = frame(1, "Calc.add", calc, 4);
        DapModels.StackFrameInfo twice = frame(2, "Calc.twice", calc, 9);
        DapModels.StackFrameInfo library =
                new DapModels.StackFrameInfo(3, "Method.invoke", null, 0, 0, null, "", null, null);
        DapModels.StackFrameInfo mainFrame = frame(4, "Main.main", main, 4);
        List<DapModels.StackFrameInfo> stack = List.of(add, twice, library, mainFrame);
        Stage[] stage = new Stage[1];
        ProjectMapView view = FxTestSupport.callOnFx(() -> {
            ProjectMapView made = new ProjectMapView(path -> {}, path -> false, path -> false);
            stage[0] = new Stage();
            // 900 high, not 1000: JavaFX's headless screen is 1000 x 1000, and a window reaching past its last row
            // makes
            // HeadlessWindow.blit throw IndexOutOfBoundsException on the FX thread for every frame it copies.
            Scene scene = new Scene(new StackPane(made), 1600, 900);
            scene.getStylesheets()
                    .add(MapFrameChainFxTest.class
                            .getResource("/com/editora/styles/app.css")
                            .toExternalForm());
            stage[0].setScene(scene);
            stage[0].show();
            made.setRoot(project);
            return made;
        });
        try {
            assertTrue(FxTestSupport.callOnFx(view::isCallerCards), "on by default");

            // Stopped in add(): its card, then twice()'s and main()'s — the library frame between has none.
            FxTestSupport.runOnFx(() -> view.setDebugStop(new MapDebugStop(add, stack, false, VALUES)));
            waitFor(() -> view.debugFrameChain().size() == 3);
            List<MapCardLinks.ChainFrame> chain = FxTestSupport.callOnFx(view::debugFrameChain);
            ProjectMapPreview addCard = chain.get(0).card();
            ProjectMapPreview twiceCard = chain.get(1).card();
            ProjectMapPreview mainCard = chain.get(2).card();
            FxTestSupport.runOnFx(() -> {
                assertSame(view.debugStopCard(), addCard, "the top frame's card is the stop card");
                assertEquals(
                        List.of(1, 2, 4),
                        chain.stream().map(f -> f.frame().id()).toList());
                assertEquals(
                        List.of(0, 1, 3),
                        chain.stream().map(MapCardLinks.ChainFrame::index).toList());
                assertTrue(
                        twiceCard.range().symbol().startsWith("twice"),
                        twiceCard.range().symbol());
                assertTrue(
                        mainCard.range().symbol().startsWith("main"),
                        mainCard.range().symbol());

                assertFalse(addCard.executionCaller());
                assertTrue(addCard.getStyleClass().contains(ProjectMapPreview.DEBUG_STOP_STYLE));
                assertTrue(twiceCard.executionCaller(), "a caller's mark");
                assertEquals(9, twiceCard.executionLine());
                assertTrue(twiceCard.getStyleClass().contains(ProjectMapPreview.DEBUG_FRAME_STYLE));
                assertFalse(twiceCard.getStyleClass().contains(ProjectMapPreview.DEBUG_STOP_STYLE));
                assertEquals(
                        List.of("exec-line", "exec-history"),
                        List.copyOf(twiceCard
                                .editor()
                                .getParagraph(twiceCard.executionParagraph())
                                .getParagraphStyle()),
                        "grey, as an earlier frame's line");
                assertEquals(4, mainCard.executionLine());

                assertEquals(Map.of("a", "1"), addCard.frameValues(), "each card paints its own frame's locals");
                assertEquals(Map.of("a", "2"), twiceCard.frameValues());
                assertEquals(Map.of("a", "4"), mainCard.frameValues());
            });

            // The arrows: twice() → add() solid, main() → twice() dashed (Method.invoke lies between).
            waitFor(() -> {
                view.drawConnectorsNow();
                return view.debugFrameChainDrawn().size() == 2;
            });
            FxTestSupport.runOnFx(() -> {
                List<double[]> arrows = view.debugFrameChainDrawn();
                assertEquals(1, arrows.get(0)[4], "twice() called add() directly");
                assertEquals(0, arrows.get(1)[4], "main() reached twice() through library code");
                double[] add0 = MapCards.drawnBounds(addCard);
                double[] arrow = arrows.get(0);
                assertTrue(
                        touches(add0, arrow[2], arrow[3]),
                        "the arrow ends on the callee's card: " + List.of(arrow[2], arrow[3]));
            });

            // A step out of add() into twice(): its card is the stop card now, and main()'s stays its caller.
            DapModels.StackFrameInfo twice2 = frame(12, "Calc.twice", calc, 9);
            DapModels.StackFrameInfo main2 = frame(14, "Main.main", main, 4);
            FxTestSupport.runOnFx(
                    () -> view.setDebugStop(new MapDebugStop(twice2, List.of(twice2, library, main2), false, VALUES)));
            waitFor(() -> view.debugFrameChain().size() == 2 && view.debugStopCard() == twiceCard);
            FxTestSupport.runOnFx(() -> {
                assertFalse(twiceCard.executionCaller());
                assertTrue(twiceCard.getStyleClass().contains(ProjectMapPreview.DEBUG_STOP_STYLE));
                assertEquals(Map.of("a", "12"), twiceCard.frameValues());
                assertSame(mainCard, view.debugFrameChain().get(1).card(), "the same caller card");
                assertEquals(Map.of("a", "14"), mainCard.frameValues());
                assertTrue(addCard.earlierStop(), "add() left: an earlier stop's card");
                assertTrue(addCard.getStyleClass().contains(ProjectMapPreview.DEBUG_EARLIER_STYLE));
                assertEquals(4, addCard.executionLine(), "its line stays marked");
                assertTrue(addCard.executionCaller(), "grey");
                assertEquals(Map.of("a", "1"), addCard.frameValues(), "with the values it had");
                assertEquals(List.of(addCard), view.debugEarlierStops());
            });

            // A stop main() is not on: its card is kept as an earlier stop; add()'s is the stop card again, live.
            DapModels.StackFrameInfo add3 = frame(21, "Calc.add", calc, 5);
            DapModels.StackFrameInfo twice3 = frame(22, "Calc.twice", calc, 9);
            FxTestSupport.runOnFx(
                    () -> view.setDebugStop(new MapDebugStop(add3, List.of(add3, twice3), false, VALUES)));
            waitFor(() -> mainCard.earlierStop());
            FxTestSupport.runOnFx(() -> {
                assertEquals(2, view.debugFrameChain().size());
                assertNotSame(mainCard, view.debugFrameChain().get(1).card());
                assertNotNull(mainCard.getParent(), "kept");
                assertEquals(Map.of("a", "14"), mainCard.frameValues());
                assertSame(addCard, view.debugStopCard());
                assertFalse(addCard.earlierStop(), "shown again: live");
                assertEquals(Map.of("a", "21"), addCard.frameValues());
                assertEquals(List.of(mainCard), view.debugEarlierStops());
            });

            // Resumed: the marks and the values go; the cards stay for the next stop.
            ProjectMapPreview caller =
                    FxTestSupport.callOnFx(() -> view.debugFrameChain().get(1).card());
            FxTestSupport.runOnFx(() -> view.setDebugStop(MapDebugStop.RUNNING));
            waitFor(() -> caller.executionLine() < 0);
            FxTestSupport.runOnFx(() -> {
                assertEquals(Map.of(), caller.frameValues());
                assertNotNull(caller.getParent(), "kept until a stop does not want it");
                view.drawConnectorsNow();
                assertTrue(view.debugFrameChainDrawn().isEmpty(), "no arrows while running");
            });

            // "Show Callers as Cards" off: the stop card alone, still with its locals; the caller's preview closes.
            FxTestSupport.runOnFx(() -> {
                view.setCallerCards(false);
                view.setDebugStop(new MapDebugStop(add3, List.of(add3, twice3), false, VALUES));
            });
            waitFor(() ->
                    view.debugFrameChain().size() == 1 && view.debugStopCard().executionLine() == 5);
            FxTestSupport.runOnFx(() -> {
                ProjectMapPreview stop = view.debugStopCard();
                assertSame(stop, view.debugFrameChain().getFirst().card());
                assertEquals(Map.of("a", "21"), stop.frameValues());
                if (caller != stop) {
                    assertNull(caller.getParent(), "the caller's preview this stop does not show is closed");
                }
                assertNull(mainCard.getParent(), "the earlier stops go too");
                assertTrue(view.debugEarlierStops().isEmpty());
            });
        } finally {
            FxTestSupport.runOnFx(() -> {
                view.dispose();
                stage[0].close();
            });
        }
    }

    private static final String OPS = String.join(
            "\n",
            "package app;", // 0
            "", // 1
            "public class Ops {", // 2
            "    int one() {", // 3
            "        return 1;", // 4
            "    }", // 5
            "    int two() {", // 6
            "        return 2;", // 7
            "    }", // 8
            "    int three() {", // 9
            "        return 3;", // 10
            "    }", // 11
            "    int four() {", // 12
            "        return 4;", // 13
            "    }", // 14
            "    int five() {", // 15
            "        return 5;", // 16
            "    }", // 17
            "}", // 18
            "");

    @Test
    void earlierStopsStayDimmedTheLatestThreeOnly() throws Exception {
        Path project = Files.createDirectories(temp.resolve("ops")).toRealPath();
        Path ops = project.resolve("Ops.java");
        Files.writeString(ops, OPS);
        Stage[] stage = new Stage[1];
        ProjectMapView view = FxTestSupport.callOnFx(() -> {
            ProjectMapView made = new ProjectMapView(path -> {}, path -> false, path -> false);
            stage[0] = new Stage();
            // 900 high, not 1000: JavaFX's headless screen is 1000 x 1000, and a window reaching past its last row
            // makes
            // HeadlessWindow.blit throw IndexOutOfBoundsException on the FX thread for every frame it copies.
            stage[0].setScene(new Scene(new StackPane(made), 1600, 900));
            stage[0].show();
            made.setRoot(project);
            return made;
        });
        try {
            List<ProjectMapPreview> stops = new ArrayList<>();
            for (int i = 0; i < 5; i++) {
                DapModels.StackFrameInfo at = frame(100 + i, "Ops.m" + i, ops, 4 + 3 * i);
                int line = at.line();
                FxTestSupport.runOnFx(() -> view.setDebugStop(new MapDebugStop(at, List.of(at), false, VALUES)));
                waitFor(() ->
                        view.debugStopCard() != null && view.debugStopCard().executionLine() == line);
                stops.add(FxTestSupport.callOnFx(view::debugStopCard));
            }
            FxTestSupport.runOnFx(() -> {
                assertEquals(List.of(stops.get(3), stops.get(2), stops.get(1)), view.debugEarlierStops());
                assertNull(stops.get(0).getParent(), "the oldest of four earlier stops closed");
                for (int i = 1; i < 4; i++) {
                    assertTrue(stops.get(i).earlierStop());
                    assertEquals(
                            Map.of("a", String.valueOf(100 + i)), stops.get(i).frameValues());
                }
                assertFalse(stops.get(4).earlierStop(), "the stop card itself");
            });

            // Off: the earlier stops go.
            DapModels.StackFrameInfo first = frame(200, "Ops.one", ops, 4);
            FxTestSupport.runOnFx(() -> {
                view.setCallerCards(false);
                view.setDebugStop(new MapDebugStop(first, List.of(first), false, VALUES));
            });
            waitFor(() -> view.debugStopCard() != null && view.debugStopCard().executionLine() == 4);
            FxTestSupport.runOnFx(() -> {
                assertTrue(view.debugEarlierStops().isEmpty());
                for (int i = 1; i < 5; i++) {
                    assertNull(stops.get(i).getParent(), "closed: " + i);
                }
            });
        } finally {
            FxTestSupport.runOnFx(() -> {
                view.dispose();
                stage[0].close();
            });
        }
    }

    @Test
    void theEarlierStopsGoWhenTheSessionEndsButNotOnAResume() throws Exception {
        // MAP-7: after Stop, dimmed cards with a dead process's locals stayed on the Map.
        Path project = Files.createDirectories(temp.resolve("ended")).toRealPath();
        Path ops = project.resolve("Ops.java");
        Files.writeString(ops, OPS);
        Stage[] stage = new Stage[1];
        ProjectMapView view = FxTestSupport.callOnFx(() -> {
            ProjectMapView made = new ProjectMapView(path -> {}, path -> false, path -> false);
            stage[0] = new Stage();
            // 900 high, not 1000: JavaFX's headless screen is 1000 x 1000, and a window reaching past its last row
            // makes
            // HeadlessWindow.blit throw IndexOutOfBoundsException on the FX thread for every frame it copies.
            stage[0].setScene(new Scene(new StackPane(made), 1600, 900));
            stage[0].show();
            made.setRoot(project);
            return made;
        });
        try {
            List<ProjectMapPreview> stops = new ArrayList<>();
            for (int i = 0; i < 3; i++) {
                DapModels.StackFrameInfo at = frame(300 + i, "Ops.m" + i, ops, 4 + 3 * i);
                int line = at.line();
                FxTestSupport.runOnFx(() -> view.setDebugStop(new MapDebugStop(at, List.of(at), false, VALUES)));
                waitFor(() ->
                        view.debugStopCard() != null && view.debugStopCard().executionLine() == line);
                stops.add(FxTestSupport.callOnFx(view::debugStopCard));
            }
            FxTestSupport.runOnFx(() -> view.setDebugStop(MapDebugStop.RUNNING));
            waitFor(() -> stops.get(2).executionLine() < 0);
            FxTestSupport.runOnFx(() ->
                    assertEquals(List.of(stops.get(1), stops.get(0)), view.debugEarlierStops(), "a resume keeps them"));

            FxTestSupport.runOnFx(() -> view.setDebugStop(MapDebugStop.ENDED));
            waitFor(() -> view.debugEarlierStops().isEmpty());
            FxTestSupport.runOnFx(() -> {
                for (int i = 0; i < 2; i++) {
                    ProjectMapPreview card = stops.get(i);
                    assertFalse(card.earlierStop(), "not dimmed: " + i);
                    assertEquals(Map.of(), card.frameValues(), "no locals of the ended run: " + i);
                }
            });

            // Ended and a new run's first stop before the Map showed either: the old earlier stops still go.
            List<ProjectMapPreview> again = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                DapModels.StackFrameInfo at = frame(400 + i, "Ops.m" + i, ops, 4 + 3 * i);
                int line = at.line();
                FxTestSupport.runOnFx(() -> view.setDebugStop(new MapDebugStop(at, List.of(at), false, VALUES)));
                waitFor(() ->
                        view.debugStopCard() != null && view.debugStopCard().executionLine() == line);
                again.add(FxTestSupport.callOnFx(view::debugStopCard));
            }
            FxTestSupport.runOnFx(() -> assertEquals(List.of(again.get(0)), view.debugEarlierStops()));
            DapModels.StackFrameInfo next = frame(500, "Ops.m4", ops, 16);
            FxTestSupport.runOnFx(() -> {
                view.setDebugStop(MapDebugStop.ENDED);
                view.setDebugStop(new MapDebugStop(next, List.of(next), false, VALUES));
            });
            waitFor(() -> view.debugStopCard() != null && view.debugStopCard().executionLine() == 16);
            FxTestSupport.runOnFx(() -> assertEquals(
                    List.of(),
                    view.debugEarlierStops(),
                    "neither the ended run's earlier stop nor its last stop is an earlier stop of the new run"));
        } finally {
            FxTestSupport.runOnFx(() -> {
                view.dispose();
                stage[0].close();
            });
        }
    }

    /** Whether {@code (x, y)} lies on the edge of {@code box}, give or take a pixel. */
    private static boolean touches(double[] box, double x, double y) {
        boolean inX = x >= box[0] - 1 && x <= box[0] + box[2] + 1;
        boolean inY = y >= box[1] - 1 && y <= box[1] + box[3] + 1;
        return inX && inY;
    }

    private static void waitFor(BooleanSupplier condition) throws Exception {
        OnFx.until(condition::getAsBoolean, "the condition", Duration.ofSeconds(15));
    }
}
