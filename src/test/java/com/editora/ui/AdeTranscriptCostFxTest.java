package com.editora.ui;

import java.lang.management.ManagementFactory;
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

    /**
     * Bytes the FX thread allocates for 25 reply chunks of 51 characters each, the render they ask for not counted
     * (measured 30–60 KB, short reply or 51 KB one): the chunks' own text and the two builders that grow with the
     * reply. A render run inside the chunk that asked for it was 35 MB here at 51 KB.
     */
    static final long CHUNKS_BYTES = 512 * 1024;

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
                    "four entries a turn (the call's two updates are one), within the bound, under the line that says"
                            + " earlier turns are not shown (C11); each turn's work line and footer are the view's own");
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
                assertEquals(
                        TranscriptModel.MAX_ENTRIES + 1,
                        view.entries().size(),
                        "the oldest go past the bound; the first line says so (C11)");
                assertTrue(view.chars() <= TranscriptModel.MAX_CHARS);
                assertTrue(view.nodesHeld() <= AdeTranscript.NODE_CACHE, "nodes held: " + view.nodesHeld());
                assertTrue(view.following() && view.atEnd(), "it kept following the end");
            });
        } finally {
            FxTestSupport.runOnFx(stage[0]::close);
        }
    }

    /**
     * A subagent of 500 steps, streamed live with its card on screen (docs/ade-side-sessions.md, A2): folded, it is one
     * entry and one card however many steps it has; open, its steps are entries of their own, virtualised like the
     * rest, so the nodes held stay within the cache; folded again, they are gone.
     */
    @Test
    void aFiveHundredStepSubagentFoldedIsOneNode() throws Exception {
        TranscriptModel model = new TranscriptModel();
        Stage[] stage = new Stage[1];
        AdeTranscript view = FxTestSupport.callOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, location -> {});
            t.setAlwaysExpandWork(true); // the turn's work open: its subagent card shows (P2)
            stage[0] = new Stage();
            stage[0].setScene(new Scene(new StackPane(t), 900, 700));
            stage[0].show();
            t.attach();
            return t;
        });
        try {
            FxTestSupport.runOnFx(() -> {
                fill(model, 0, 5);
                model.add(new TranscriptEvent.ToolCall(
                        new AcpJson.ToolCall("task", "Agent: Explore", "think", "in_progress", List.of(), "", null)));
                model.subagent(new AcpJson.SubagentPatch(
                        "chat/a", "Explore", "Explore", true, "running", null, null, true, null));
                model.linkSubagent("chat/a", "task");
            });
            long start = System.nanoTime();
            for (int batch = 0; batch < 5; batch++) { // 5 × 100 steps, a pulse between, as a stream comes
                int from = batch * 100;
                FxTestSupport.runOnFx(() -> {
                    for (int i = from; i < from + 100; i++) {
                        String id = "step-" + i;
                        model.subagentStep(
                                "chat/a",
                                new TranscriptEvent.ToolCall(new AcpJson.ToolCall(
                                        id, "Read File" + i + ".java", "read", "in_progress", List.of(), "", null)));
                        model.subagentStep(
                                "chat/a",
                                new TranscriptEvent.ToolCall(
                                        new AcpJson.ToolCall(id, null, null, "completed", List.of(), "", null)));
                    }
                });
                OnFx.pulses(1);
            }
            long streamNanos = System.nanoTime() - start;
            FxTestSupport.runOnFx(() -> view.flow().layout());
            FxTestSupport.runOnFx(() -> {
                List<AdeTranscriptEntry> runs = view.entries().stream()
                        .filter(e -> e instanceof AdeTranscriptEntry.Run || e instanceof AdeTranscriptEntry.RunRow)
                        .toList();
                print("subagent_500_stream_ms", streamNanos / 1e6);
                print("subagent_500_folded_entries", runs.size());
                assertEquals(1, runs.size(), "folded: one entry for 500 steps");
                AdeTranscriptEntry.Run run = (AdeTranscriptEntry.Run) runs.getFirst();
                assertEquals(500, run.run.calls());
                AgentSubagentCard card = (AgentSubagentCard) run.node;
                assertTrue(card != null, "its card is on screen");
                int nodes = countNodes(card);
                print("subagent_500_folded_card_nodes", nodes);
                assertTrue(nodes <= 40, "the card's own nodes, whatever its steps: " + nodes);
                assertEquals("Read File499.java", card.line().getText(), "its latest step");

                view.toggleRun(run);
                assertEquals(
                        1 + 500,
                        view.entries().stream()
                                .filter(e ->
                                        e instanceof AdeTranscriptEntry.Run || e instanceof AdeTranscriptEntry.RunRow)
                                .count(),
                        "open: its 500 calls are entries of their own");
            });
            OnFx.pulses(1);
            FxTestSupport.runOnFx(() -> {
                print("subagent_500_open_nodes_held", view.nodesHeld());
                assertTrue(view.nodesHeld() <= AdeTranscript.NODE_CACHE, "nodes held: " + view.nodesHeld());
                AdeTranscriptEntry.Run run = (AdeTranscriptEntry.Run) view.entries().stream()
                        .filter(e -> e instanceof AdeTranscriptEntry.Run)
                        .findFirst()
                        .orElseThrow();
                view.toggleRun(run);
                assertTrue(view.entries().stream().noneMatch(e -> e instanceof AdeTranscriptEntry.RunRow));
            });
        } finally {
            FxTestSupport.runOnFx(stage[0]::close);
        }
    }

    /**
     * A streamed chunk costs the transcript the same however long its reply (transcript streaming cost after the F4
     * folds, 2026-12-11): a render due at once is posted, never run inside the chunk that asked for it. A paragraph
     * that never settles is rendered whole each time, 35 MB at 51 KB; run inside the chunks, renders back to back
     * charged each one that much and stretched every turn they ran in.
     */
    @Test
    void aStreamedChunkCostsTheSameHoweverLongTheReply() throws Exception {
        long[] shortReply = streamedChunks(1);
        long[] longReply = streamedChunks(1_000);
        print("chunks_25_bytes_short_reply", shortReply[0]);
        print("chunks_25_bytes_long_reply", longReply[0]);
        assertEquals(0, shortReply[1], "renders run inside the chunks, short reply");
        assertEquals(0, longReply[1], "renders run inside the chunks, 51 KB reply");
        assertTrue(shortReply[0] <= CHUNKS_BYTES, "bytes for 25 chunks, short reply: " + shortReply[0]);
        assertTrue(longReply[0] <= CHUNKS_BYTES, "bytes for 25 chunks, 51 KB reply: " + longReply[0]);
        assertTrue(longReply[2] > 0, "the posted render ran after them");
    }

    /**
     * Streams a reply of {@code before} chunks into a shown transcript, lets its node be built, then 25 more chunks
     * while a render is due at once (the throttle's first request; in a live stream, any chunk a render interval after
     * the last render). Answers the bytes the FX thread allocated for the 25, the renders run inside them, and the
     * renders run in the pulses after.
     */
    private static long[] streamedChunks(int before) throws Exception {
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
        String chunk = "Some words of the reply, with `code` and **bold**. ";
        try {
            OnFx.pulses(2);
            FxTestSupport.runOnFx(() -> {
                model.add(new TranscriptEvent.Busy(true));
                model.add(new TranscriptEvent.UserPrompt("Go", null, false));
                for (int i = 0; i < before; i++) { // its node is built at the next pulse: no render asked for yet
                    model.add(new TranscriptEvent.AgentText(chunk));
                }
            });
            OnFx.pulses(2);
            long[] out = new long[3];
            FxTestSupport.runOnFx(() -> {
                com.sun.management.ThreadMXBean mx =
                        (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
                int renders = view.renders();
                long bytes = mx.getCurrentThreadAllocatedBytes();
                for (int i = 0; i < 25; i++) {
                    model.add(new TranscriptEvent.AgentText(chunk));
                }
                out[0] = mx.getCurrentThreadAllocatedBytes() - bytes;
                out[1] = view.renders() - renders;
                out[2] = view.renders();
            });
            OnFx.pulses(2);
            out[2] = FxTestSupport.callOnFx(view::renders) - out[2];
            return out;
        } finally {
            FxTestSupport.runOnFx(() -> model.add(new TranscriptEvent.Busy(false)));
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
