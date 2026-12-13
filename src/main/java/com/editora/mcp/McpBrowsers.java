package com.editora.mcp;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

import com.editora.browser.BrowserTools;
import com.editora.browser.ChatBrowsers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;

/**
 * The MCP server's way to the ADE's browser tools (docs/ade-browser.md, B3): the app's {@link ChatBrowsers} and its
 * {@link BrowserTools}, made on the first browser call and never before, so an IDE-only start loads nothing of the
 * browser ({@code AdeClassesNotLoadedTest}). Shared by every request's copy of {@link McpTools}.
 */
final class McpBrowsers {

    private volatile @Nullable Path configDir;

    /** The browser named in Settings, blank to find one; the window sets it ({@link McpServer#browserProgram}). */
    private volatile Supplier<String> program = () -> "";

    private @Nullable BrowserTools tools; // guarded by this
    private @Nullable Map<String, JsonNode> schemas; // guarded by this

    /** The config folder whose browser profile the tools use. */
    void configDir(Path dir) {
        configDir = dir;
    }

    void program(Supplier<String> setting) {
        program = setting;
    }

    /** The tools, made now on the first call: the app's browser, which starts nothing until a tab is asked for. */
    synchronized BrowserTools tools(ObjectMapper m) {
        BrowserTools made = tools;
        if (made == null) {
            Path dir = configDir;
            made = new BrowserTools(() -> browsers(dir), m);
            tools = made;
        }
        return made;
    }

    /**
     * The app's browser for config folder {@code dir}; with none (tools made in a test without a server), only one a
     * test installed ({@link ChatBrowsers#setAppForTest}), never a profile in the user's own config folder.
     */
    private ChatBrowsers browsers(@Nullable Path dir) {
        if (dir != null) {
            return ChatBrowsers.app(dir, () -> program.get());
        }
        ChatBrowsers made = ChatBrowsers.ifMade();
        if (made == null) {
            throw new IllegalStateException("The MCP server has no config folder for a browser profile.");
        }
        return made;
    }

    /** Each browser tool's {@code inputSchema.properties}, by name, for the server's argument check. */
    synchronized Map<String, JsonNode> schemas(ObjectMapper m) {
        Map<String, JsonNode> made = schemas;
        if (made == null) {
            made = new HashMap<>();
            for (JsonNode tool : BrowserTools.schemas(m)) {
                made.put(tool.get("name").asText(), tool.get("inputSchema").get("properties"));
            }
            schemas = made;
        }
        return made;
    }
}
