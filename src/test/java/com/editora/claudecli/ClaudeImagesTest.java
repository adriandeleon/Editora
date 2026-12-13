package com.editora.claudecli;

import java.util.Base64;
import java.util.List;

import com.editora.agent.AcpJson;
import com.editora.agent.TranscriptImage;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A Claude Code tool result's pictures (ADE vs Claude Code Desktop gap G5, docs/ade-transcript.md "Images"): the
 * stream-json {@code tool_result}'s {@code image} blocks, in the Messages API's shape and in an MCP server's, reach
 * the call's card as ACP image content; the replay file keeps the result's words, not its pictures.
 */
class ClaudeImagesTest {

    private final ObjectMapper m = new ObjectMapper();

    /** A 1 × 1 PNG. */
    static final byte[] PNG = Base64.getDecoder()
            .decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAYAAjCB0C8AAAAASUVORK5CYII=");

    private static final String DATA = Base64.getEncoder().encodeToString(PNG);

    private ClaudeStream.ToolResults results(String contentJson) {
        String line = """
                {"type": "user", "message": {"role": "user", "content": [
                  {"type": "tool_result", "tool_use_id": "toolu_1", "content": %s}]}}
                """.formatted(contentJson).replace("\n", " ");
        return assertInstanceOf(ClaudeStream.ToolResults.class, ClaudeStream.parse(m, line));
    }

    @Test
    void theMessagesApiShapeAndTheMcpShapeAreBothPictures() {
        ClaudeStream.ToolResult api = results("""
                [{"type": "image", "source": {"type": "base64", "media_type": "image/png", "data": "%s"}},
                 {"type": "text", "text": "A screenshot of the page"}]""".formatted(DATA)).results().getFirst();
        assertEquals("A screenshot of the page", api.text());
        assertEquals(List.of(new ClaudeStream.Image("image/png", DATA)), api.images());

        ClaudeStream.ToolResult mcp = results("""
                [{"type": "image", "mimeType": "image/png", "data": "%s"}]""".formatted(DATA)).results().getFirst();
        assertEquals(List.of(new ClaudeStream.Image("image/png", DATA)), mcp.images());

        ClaudeStream.ToolResult url = results("""
                [{"type": "image", "source": {"type": "url", "url": "https://example.com/x.png"}}]""").results().getFirst();
        assertTrue(url.images().isEmpty(), "a picture by URL is never fetched");
        assertTrue(results("\"plain text\"").results().getFirst().images().isEmpty());
    }

    @Test
    void aResultsPicturesBecomeItsCallsImagesInTheTranscript() {
        ClaudeUpdates u = new ClaudeUpdates(m);
        ClaudeStream.ToolResult r = results("""
                [{"type": "image", "source": {"type": "base64", "media_type": "image/png", "data": "%s"}},
                 {"type": "text", "text": "shot"}]""".formatted(DATA)).results().getFirst();
        ObjectNode update = u.toolResult(r, null);
        ObjectNode params = m.createObjectNode().put("sessionId", "s");
        params.set("update", update);
        AcpJson.ToolCall call = AcpJson.parseUpdate(params).toolCall();
        assertNotNull(call);
        assertEquals("shot", call.output());
        assertEquals(1, call.images().size());
        TranscriptImage image = call.images().getFirst();
        assertArrayEquals(PNG, image.read());
        assertEquals(1, image.width());
        image.drop();
    }

    @Test
    void theReplayFileKeepsTheWordsNotThePictures() {
        ClaudeUpdates u = new ClaudeUpdates(m);
        ClaudeStream.ToolResult r = results("""
                [{"type": "image", "mimeType": "image/png", "data": "%s"}, {"type": "text", "text": "shot"}]""".formatted(DATA)).results().getFirst();
        ObjectNode update = u.toolResult(r, null);
        ObjectNode kept = ClaudeTranscript.withoutImages(update);
        assertEquals(1, kept.path("content").size());
        assertEquals(
                "shot", kept.path("content").get(0).path("content").path("text").asText());
        assertEquals(2, update.path("content").size(), "the update itself is not changed");
        ObjectNode none = m.createObjectNode().put("sessionUpdate", "tool_call_update");
        assertSame(none, ClaudeTranscript.withoutImages(none));
    }
}
