package com.editora.mcp;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The MCP resources on {@link McpTools} (no HTTP): what is listed, what reads, and the stamps the watch compares. */
class McpResourcesTest {

    private final ObjectMapper m = new ObjectMapper();
    private final McpToolsTest.StubBridge bridge = new McpToolsTest.StubBridge();
    private final McpTools tools = new McpTools(bridge, m);
    private final String path = Path.of(System.getProperty("java.io.tmpdir"))
            .toAbsolutePath()
            .resolve("a.md")
            .toString();

    @Test
    void anUntitledBufferIsNotAResourceAndEveryListedFileHasAType() {
        bridge.openFiles = List.of(
                new McpBridge.OpenFile(null, "Untitled-1", "plain", true, true),
                new McpBridge.OpenFile(path, "a.md", "markdown", true, false));
        JsonNode list = tools.listResourcesResult().get("resources");
        assertEquals(4, list.size(), "the file, the diagnostics, the reviews, the Git status: " + list);
        JsonNode file = list.get(0);
        assertEquals(McpTools.fileUri(path), file.get("uri").asText());
        assertEquals("text/markdown", file.get("mimeType").asText());
        assertTrue(file.get("description").asText().contains("unsaved"));
    }

    @Test
    void theDiagnosticsResourceGroupsThemByOpenFile() throws Exception {
        bridge.openFiles = List.of(new McpBridge.OpenFile(path, "a.md", "markdown", false, true));
        bridge.diagnostics = List.of(new McpBridge.Diagnostic(3, 7, "warning", "Unused", "markdownlint"));
        ObjectNode read = tools.readResourceResult(McpTools.DIAGNOSTICS_URI);
        JsonNode byPath = m.readTree(read.at("/contents/0/text").asText());
        assertEquals("Unused", byPath.get(path).get(0).get("message").asText());
        assertEquals(3, byPath.get(path).get(0).get("line").asInt());

        Map<String, Long> stamps = Map.of(path, 5L);
        String before = tools.resourceStamp(McpTools.DIAGNOSTICS_URI, stamps);
        bridge.diagnostics = List.of();
        assertNotEquals(before, tools.resourceStamp(McpTools.DIAGNOSTICS_URI, stamps), "a fixed warning is a change");
        assertEquals("5", tools.resourceStamp(McpTools.fileUri(path), stamps), "a file: its stamp, not its text");
        assertNull(tools.resourceStamp(McpTools.fileUri(path + ".gone"), stamps), "a file no longer open");
        assertTrue(tools.resourceStamp(McpTools.GIT_STATUS_URI, stamps).contains("repo"));
        assertEquals(
                Set.of(McpTools.fileUri(path), McpTools.DIAGNOSTICS_URI, McpTools.REVIEWS_URI, McpTools.GIT_STATUS_URI),
                tools.resourceUris(stamps));
    }

    @Test
    void onlyAnOpenFileOrOneOfTheJsonResourcesReads() {
        assertThrows(McpTools.ResourceNotFound.class, () -> tools.readResourceResult(null));
        assertThrows(McpTools.ResourceNotFound.class, () -> tools.readResourceResult(""));
        assertThrows(McpTools.ResourceNotFound.class, () -> tools.readResourceResult("https://example.com/a"));
        McpTools.ResourceNotFound notOpen =
                assertThrows(McpTools.ResourceNotFound.class, () -> tools.readResourceResult(McpTools.fileUri(path)));
        assertTrue(notOpen.getMessage().contains("Only files open in Editora"), notOpen.getMessage());
        assertNull(McpTools.filePath("not a uri at all"));
        assertNull(McpTools.filePath("editora://diagnostics"));
        assertEquals(path, McpTools.filePath(McpTools.fileUri(path)));
    }

    @Test
    void eachLanguageGetsAMediaType() {
        Map<String, String> expected = Map.of(
                "markdown", "text/markdown",
                "json", "application/json",
                "html", "text/html",
                "xml", "application/xml",
                "css", "text/css",
                "javascript", "text/javascript",
                "yaml", "application/yaml",
                "java", "text/plain");
        expected.forEach((language, type) -> assertEquals(type, McpTools.mimeType(language), language));
    }

    /**
     * Regression: a stamp was looked up by the path its URI turns back into, which can be spelled otherwise than the
     * window's key (on Windows "/tmp/a" comes back as "C:\\tmp\\a"; here a trailing slash), so the file never updated.
     */
    @Test
    void aFilesStampIsFoundByItsUriWhateverThePathKeyLooksLike() {
        String key = path + "/"; // the same file, spelled otherwise
        Map<String, Long> stamps = Map.of(key, 7L);
        assertEquals("7", tools.resourceStamp(McpTools.fileUri(key), stamps));
        assertTrue(tools.resourceUris(stamps).contains(McpTools.fileUri(key)));
    }
    /**
     * MCP review 2026-11-29, finding 9: a subscribed Git status ran {@code git status} at every look of the watch,
     * once a second. The resources that cost work are read once every {@link McpNotifier#SLOW_EVERY} looks; an
     * open file's stamp (a number) is still compared at every one.
     */
    @Test
    void theWatchReadsTheGitStatusOnlyEverySoManyLooks() {
        java.util.concurrent.atomic.AtomicInteger gitReads = new java.util.concurrent.atomic.AtomicInteger();
        McpToolsTest.StubBridge counting = new McpToolsTest.StubBridge() {
            @Override
            public GitState gitStatus() {
                gitReads.incrementAndGet();
                return super.gitStatus();
            }
        };
        McpTools watched = new McpTools(counting, m);
        McpNotifier notifier = new McpNotifier(m, () -> watched);
        notifier.openWithoutWatchForTest(Set.of(McpTools.GIT_STATUS_URI, McpTools.DIAGNOSTICS_URI));
        int looks = 3 * McpNotifier.SLOW_EVERY;
        for (int i = 0; i < looks; i++) {
            notifier.tick();
        }
        assertEquals(3, gitReads.get(), "one read every " + McpNotifier.SLOW_EVERY + " looks, not " + looks);
        assertTrue(McpNotifier.slow(McpTools.REVIEWS_URI));
        assertTrue(!McpNotifier.slow(McpTools.DIAGNOSTICS_URI) && !McpNotifier.slow(McpTools.fileUri(path)));
    }
}
