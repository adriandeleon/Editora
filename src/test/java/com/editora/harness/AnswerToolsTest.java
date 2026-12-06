package com.editora.harness;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import com.editora.mcp.McpBridge;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnswerToolsTest {

    @TempDir
    Path root;

    private final FakeBridge bridge = new FakeBridge();
    private final ToolRegistry tools = new ToolRegistry(AnswerTools.all());
    private final AtomicBoolean stop = new AtomicBoolean();
    private Tool.Context ctx;

    @BeforeEach
    void setUp() throws Exception {
        root = root.toRealPath();
        Files.writeString(root.resolve("A.java"), "class A {}\n");
        ctx = new Tool.Context() {
            @Override
            public Path root() {
                return root;
            }

            @Override
            public McpBridge bridge() {
                return bridge;
            }

            @Override
            public String readFile(Path file) throws Tool.Failure {
                throw new Tool.Failure("not here");
            }

            @Override
            public boolean stopped() {
                return stop.get();
            }
        };
    }

    private ToolRegistry.Outcome call(String name, String json) {
        return tools.call(name, json, ctx);
    }

    @Test
    void aReviewCommentLandsOnTheLinesAsTheEditoraAgents() {
        ToolRegistry.Outcome out = call(
                "add_review_comment",
                "{\"path\":\"A.java\",\"start_line\":3,\"end_line\":4,\"body\":\"Null here\",\"severity\":\"Important\"}");
        assertTrue(out.ok(), out.text());
        assertEquals("Comment t1 added on A.java:3-4.", out.text());
        assertEquals(List.of(root.resolve("A.java") + ":3-4 important Editora Agent: Null here"), bridge.reviews);
    }

    @Test
    void aBadReviewCommentIsRefused() {
        assertFalse(call("add_review_comment", "{\"path\":\"A.java\",\"start_line\":0,\"body\":\"x\"}")
                .ok());
        assertFalse(call("add_review_comment", "{\"path\":\"A.java\",\"start_line\":3,\"body\":\" \"}")
                .ok());
        assertFalse(call(
                        "add_review_comment",
                        "{\"path\":\"A.java\",\"start_line\":3,\"body\":\"x\",\"severity\":\"huge\"}")
                .ok());
        assertFalse(call("add_review_comment", "{\"path\":\"../B.java\",\"start_line\":3,\"body\":\"x\"}")
                .ok());
        ToolRegistry.Outcome refused =
                call("add_review_comment", "{\"path\":\"x.bin\",\"start_line\":1,\"body\":\"x\"}");
        assertEquals("Not in a Git repository.", refused.text());
        assertTrue(bridge.reviews.isEmpty());
    }

    @Test
    void threadsAreListedRepliedToAndResolved() {
        assertEquals("No review comments.", call("list_review_comments", "{}").text());
        call("add_review_comment", "{\"path\":\"A.java\",\"start_line\":3,\"body\":\"Rename this\"}");
        String list = call("list_review_comments", "{}").text();
        // FakeBridge's thread is on /p/A.java, outside the project, so it is listed by its absolute path: \p\A.java on
        // Windows.
        assertTrue(list.startsWith("t1: " + Path.of("/p/A.java") + ":3-4 [open] minor"), list);
        assertTrue(list.contains("Editora Agent: Rename this"), list);
        assertEquals(
                "Replied.",
                call("reply_review_comment", "{\"thread_id\":\"t1\",\"body\":\"Done\"}")
                        .text());
        assertFalse(call("reply_review_comment", "{\"thread_id\":\"t9\",\"body\":\"x\"}")
                .ok());
        assertEquals(
                "Resolved.",
                call("resolve_review_comment", "{\"thread_id\":\"t1\",\"note\":\"renamed\"}")
                        .text());
        assertEquals(List.of("reply t1: Done", "resolve t1: renamed"), bridge.replies);
    }

    @Test
    void aProposalOpensTheFileAndSaysWhatTheUserDecided() {
        String json = "{\"path\":\"A.java\",\"old_text\":\"A\",\"new_text\":\"B\",\"why\":\"clearer\"}";
        assertTrue(call("propose_edit", json).text().startsWith("The user accepted the edit"));
        assertEquals(List.of(root.resolve("A.java") + ":0"), bridge.shown, "the file is opened for the diff");
        assertEquals(List.of(root.resolve("A.java") + ": A -> B (clearer)"), bridge.proposals);

        bridge.proposalAnswer = new McpBridge.ProposalOutcome("rejected", "keep A");
        assertEquals(
                "The user rejected the edit: keep A", call("propose_edit", json).text());
        bridge.proposalAnswer = new McpBridge.ProposalOutcome("refused", "old_text not found in the buffer.");
        ToolRegistry.Outcome refused = call("propose_edit", json);
        assertFalse(refused.ok());
        assertEquals("old_text not found in the buffer.", refused.text());
    }

    @Test
    void stopClosesAProposalTheUserHasNotAnswered() {
        bridge.proposalAnswer = null; // the user has not answered
        stop.set(true);
        ToolRegistry.Outcome out = call("propose_edit", "{\"path\":\"A.java\",\"old_text\":\"A\",\"new_text\":\"B\"}");
        assertFalse(out.ok());
        assertTrue(out.text().contains("the proposal was closed"), out.text());
    }

    @Test
    void aTourOnTheMapTakesItsStopsInOrder() {
        ToolRegistry.Outcome out = call(
                "show_on_map",
                "{\"title\":\"How it flows\",\"stops\":\"A.java:3-9 | Starts | the value is made\\n\\nsrc/B.java:12\\n"
                        + "README.md | Docs\"}");
        assertTrue(out.ok(), out.text());
        assertEquals("Showing 3 stops on the Project Map; the user steps through them with the trail bar.", out.text());
        assertEquals("How it flows", bridge.mapTitle);
        assertEquals(
                List.of(
                        new McpBridge.MapStop(root.resolve("A.java").toString(), 3, 9, "Starts", "the value is made"),
                        new McpBridge.MapStop(root.resolve("src/B.java").toString(), 12, 12, "", ""),
                        new McpBridge.MapStop(root.resolve("README.md").toString(), 0, 0, "Docs", "")),
                bridge.mapStops);
    }

    @Test
    void aBadTourIsRefused() {
        assertFalse(call("show_on_map", "{\"title\":\"t\",\"stops\":\" \"}").ok());
        assertFalse(call("show_on_map", "{\"title\":\"t\",\"stops\":\"A.java:9-3\"}")
                .ok());
        assertFalse(call("show_on_map", "{\"title\":\"t\",\"stops\":\"../out.java:1\"}")
                .ok());
        assertEquals(null, bridge.mapStops);
    }
}
