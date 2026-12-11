package com.editora.ui;

import java.util.List;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import com.editora.agent.AcpJson;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What a long chat costs the ADE transcript: a model holding the most entries it keeps ({@link
 * TranscriptModel#MAX_ENTRIES}, 20,000) is shown with a few dozen nodes, scrolling through all of it holds no more
 * than the node cache, and a chat that goes on past the bound keeps the view within it. Counts, not times, as
 * {@link PerfBudgetFxTest}'s budgets are, so it holds on a shared runner; each value is printed as a
 * {@code PERF-BUDGET ade_transcript.*} line (the attach time too, unbudgeted).
 */
@Tag("fx")
@ExtendWith(OffFxInPlace.class)
class AdeTranscriptCostFxTest {

    /** Nodes built to show the end of a 20,000-entry chat in a 900×700 window (measured 39 on 2026-12-08). */
    static final int NODES_BUILT_AT_ATTACH = 50;
    /** Scene-graph nodes under the transcript then (measured 430 on 2026-12-08, Linux, headless). */
    static final int SCENE_NODES = 540;
    /**
     * Entries holding a node after a jump to the start, the middle and back to the end (measured 117): a screenful
     * each, within the cache, which is the bound.
     */
    static final int NODES_HELD_AFTER_JUMPS = AdeTranscript.NODE_CACHE;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    /**
     * A chat of {@code turns} turns, numbered from {@code from}, of four model entries each: prompt, thought, a call
     * (started and done, kept as one merged entry), reply.
     */
    static void fill(TranscriptModel model, int from, int turns) {
        for (int i = from; i < from + turns; i++) {
            model.add(new TranscriptEvent.UserPrompt("Question " + i + " about the build", null, false));
            model.add(new TranscriptEvent.Thought("Looking at the log " + i));
            String id = "call-" + i;
            model.add(new TranscriptEvent.ToolCall(
                    new AcpJson.ToolCall(id, "Read File" + i + ".java", "read", "pending", List.of(), "", null)));
            model.add(new TranscriptEvent.ToolCall(
                    new AcpJson.ToolCall(id, null, null, "completed", List.of(), "", null)));
            model.add(new TranscriptEvent.AgentText("Answer **" + i + "**: run `mvn test` again."));
        }
    }

    @Test
    void aChatAtTheModelsBoundIsShownWithFewNodes() throws Exception {
        TranscriptModel model = new TranscriptModel();
        FxTestSupport.runOnFx(() -> fill(model, 0, TranscriptModel.MAX_ENTRIES / 4));
        assertEquals(
                TranscriptModel.MAX_ENTRIES,
                FxTestSupport.callOnFx(() -> model.entries().size()));

        Stage[] stage = new Stage[1];
        long[] attachNanos = new long[1];
        AdeTranscript view = FxTestSupport.callOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, location -> {});
            stage[0] = new Stage();
            stage[0].setScene(new Scene(new StackPane(t), 900, 700));
            stage[0].show();
            long start = System.nanoTime();
            t.attach();
            attachNanos[0] = System.nanoTime() - start;
            return t;
        });
        try {
            FxTestSupport.awaitFxCondition(() -> view.nodesBuilt() > 0, "the flow's first layout");
            OnFx.pulses(1); // and one more, so a pass that builds more cells would have built them
            int entries = FxTestSupport.callOnFx(() -> view.entries().size());
            int built = FxTestSupport.callOnFx(view::nodesBuilt);
            int nodes = FxTestSupport.callOnFx(() -> countNodes(view));
            print("entries", entries);
            print("attach_ms", attachNanos[0] / 1e6);
            print("nodes_built_at_attach", built);
            print("scene_nodes", nodes);
            assertEquals(
                    TranscriptModel.MAX_ENTRIES,
                    entries,
                    "four entries a turn (the call's two updates are one) and the last turn's wrap-up card, within the"
                            + " bound");
            assertTrue(FxTestSupport.callOnFx(view::atEnd), "a late view opens at the end of the chat");
            assertTrue(built > 0 && built <= NODES_BUILT_AT_ATTACH, "nodes built to show the end: " + built);
            assertTrue(nodes <= SCENE_NODES, "scene nodes: " + nodes);

            // Jumping to the start, the middle and back holds the cache's worth of nodes at most.
            for (int index : new int[] {0, entries / 2, entries - 1}) {
                FxTestSupport.runOnFx(() -> view.flow().showAsFirst(index));
                FxTestSupport.awaitFxCondition(
                        () -> view.flow().getFirstVisibleIndex() == index
                                || view.flow().getLastVisibleIndex() == entries - 1,
                        "the flow at entry " + index);
            }
            int held = FxTestSupport.callOnFx(view::nodesHeld);
            print("nodes_held_after_jumps", held);
            assertTrue(held <= NODES_HELD_AFTER_JUMPS, "nodes held: " + held);
        } finally {
            FxTestSupport.runOnFx(stage[0]::close);
        }
    }

    @Test
    void aChatThatGoesOnPastTheBoundKeepsTheViewWithinIt() throws Exception {
        TranscriptModel model = new TranscriptModel();
        Stage[] stage = new Stage[1];
        AdeTranscript view = FxTestSupport.callOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, location -> {});
            stage[0] = new Stage();
            stage[0].setScene(new Scene(new StackPane(t), 900, 700));
            stage[0].show();
            t.attach();
            return t;
        });
        try {
            for (int batch = 0; batch < 6; batch++) { // 6 × 1,000 turns live: 24,000 entries offered
                int from = batch * 1_000;
                FxTestSupport.runOnFx(() -> fill(model, from, 1_000));
                OnFx.pulses(1);
            }
            FxTestSupport.runOnFx(() -> {
                print("live_entries", view.entries().size());
                print("live_nodes_held", view.nodesHeld());
                assertEquals(TranscriptModel.MAX_ENTRIES, view.entries().size(), "the oldest go past the bound");
                assertTrue(view.chars() <= TranscriptModel.MAX_CHARS);
                assertTrue(view.nodesHeld() <= AdeTranscript.NODE_CACHE, "nodes held: " + view.nodesHeld());
                assertTrue(view.following() && view.atEnd(), "it kept following the end");
            });
        } finally {
            FxTestSupport.runOnFx(stage[0]::close);
        }
    }

    private static void print(String name, double value) {
        System.out.println("PERF-BUDGET ade_transcript." + name + " " + value);
    }

    private static int countNodes(Node n) {
        int c = 1;
        if (n instanceof Parent p) {
            for (Node k : p.getChildrenUnmodifiable()) {
                c += countNodes(k);
            }
        }
        return c;
    }
}
