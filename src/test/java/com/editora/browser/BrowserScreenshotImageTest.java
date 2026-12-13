package com.editora.browser;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;

import com.editora.agent.AcpJson;
import com.editora.agent.TranscriptImage;
import com.editora.claudecli.ClaudeStream;
import com.editora.claudecli.ClaudeUpdates;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Editora's own {@code browser_screenshot} reaches the user (ADE vs Claude Code Desktop gap G5): its MCP result's
 * picture, however the agent passes it on, is the call's picture in the transcript, byte for byte.
 */
class BrowserScreenshotImageTest {

    private final ObjectMapper m = new ObjectMapper();

    private static byte[] screenshot() throws Exception {
        BufferedImage img = new BufferedImage(160, 100, BufferedImage.TYPE_INT_RGB);
        img.setRGB(3, 4, 0xFF0000);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    /** The tool call {@code update} (a {@code tool_call_update}) shows. */
    private AcpJson.ToolCall shown(ObjectNode update) {
        ObjectNode params = m.createObjectNode().put("sessionId", "s");
        params.set("update", update);
        AcpJson.ToolCall call = AcpJson.parseUpdate(params).toolCall();
        assertNotNull(call);
        return call;
    }

    /** {@code content} as the Claude Code CLI's stream-json writes a tool's result, through the CLI agent. */
    private AcpJson.ToolCall throughClaudeCode(JsonNode content) {
        ObjectNode line = m.createObjectNode().put("type", "user");
        ObjectNode block = line.putObject("message").putArray("content").addObject();
        block.put("type", "tool_result").put("tool_use_id", "toolu_shot");
        block.set("content", content);
        ClaudeStream.ToolResults results =
                assertInstanceOf(ClaudeStream.ToolResults.class, ClaudeStream.parse(m, line.toString()));
        return shown(new ClaudeUpdates(m).toolResult(results.results().getFirst(), null));
    }

    @Test
    void theScreenshotsPictureIsTheCallsPictureWhicheverWayItCame() throws Exception {
        byte[] png = screenshot();
        ObjectNode result = BrowserTools.screenshotResult(m, png, "A screenshot of the page, 160 × 100 pixels.");
        ArrayNode mcp = (ArrayNode) result.get("content");

        // 1. The CLI passing the MCP blocks on as they are.
        AcpJson.ToolCall asIs = throughClaudeCode(mcp);
        // 2. The CLI turning them into the Messages API's blocks.
        ArrayNode api = m.createArrayNode();
        ObjectNode image = api.addObject().put("type", "image");
        image.putObject("source")
                .put("type", "base64")
                .put("media_type", "image/png")
                .put("data", mcp.get(0).get("data").asText());
        api.add(mcp.get(1));
        AcpJson.ToolCall asApi = throughClaudeCode(api);
        // 3. An ACP agent wrapping each block as a tool call's content.
        ObjectNode update = m.createObjectNode()
                .put("sessionUpdate", "tool_call_update")
                .put("toolCallId", "t1")
                .put("status", "completed");
        ArrayNode content = update.putArray("content");
        for (JsonNode b : mcp) {
            content.addObject().put("type", "content").set("content", b);
        }
        AcpJson.ToolCall asAcp = shown(update);

        for (AcpJson.ToolCall call : java.util.List.of(asIs, asApi, asAcp)) {
            assertEquals(1, call.images().size());
            TranscriptImage picture = call.images().getFirst();
            assertArrayEquals(png, picture.read());
            assertEquals(160, picture.width());
            assertEquals(100, picture.height());
            assertEquals("image/png", picture.mimeType());
            assertTrue(call.output().contains("A screenshot of the page"));
            picture.drop();
        }
    }
}
