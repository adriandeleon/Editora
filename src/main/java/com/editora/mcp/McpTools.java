package com.editora.mcp;

import java.net.URI;
import java.nio.file.FileSystemNotFoundException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * The MCP tool set: schemas for {@code tools/list} and dispatch for {@code tools/call}. Bridge result
 * records are mapped to JSON <em>by hand</em> (never via Jackson reflection on {@code mcp} types), so
 * the package needs no {@code module-info opens}. Each tool returns the standard MCP result shape
 * {@code {"content":[{"type":"text","text":<json>}],"isError":<bool>}}.
 */
final class McpTools {

    private final McpBridge bridge;
    private final ObjectMapper m;

    /** The app's browser tools, shared by every copy of these tools; made on the first browser call. */
    private final McpBrowsers browsers;

    /** The folder the chat works in ({@link McpServer#ROOT_HEADER}); null for none. */
    private final @Nullable Path chatFolder;

    /**
     * Each tool's published {@code inputSchema.properties}, by tool name: {@link #callTool} checks the
     * arguments it is given against the very schema {@code tools/list} advertises, so the two cannot drift. Built once
     * and shared, unchanged, by the copies made per request ({@link #scopedTo}, {@link #forChat}).
     */
    private final Map<String, JsonNode> argumentSchemas;

    /**
     * The ADE chat this request comes from, known by its token ({@link McpChats}): its agent is offered the chat's
     * browser tools and, when it has them, its side-session tools. Null for every other client, which neither sees nor
     * may call them.
     */
    private final McpChats.@Nullable Chat chat;

    McpTools(McpBridge bridge, ObjectMapper m) {
        this(bridge, m, new McpBrowsers());
    }

    McpTools(McpBridge bridge, ObjectMapper m, McpBrowsers browsers) {
        this.bridge = bridge;
        this.m = m;
        this.browsers = browsers;
        this.chat = null;
        this.chatFolder = null;
        this.listedActions = new ConcurrentHashMap<>();
        Map<String, JsonNode> schemas = new HashMap<>();
        for (JsonNode tool : new McpToolCatalog(m).listToolsResult(true, true).get("tools")) {
            schemas.put(tool.get("name").asText(), tool.get("inputSchema").get("properties"));
        }
        this.argumentSchemas = Map.copyOf(schemas);
    }

    private McpTools(
            McpBridge bridge,
            ObjectMapper m,
            Map<String, JsonNode> argumentSchemas,
            McpBrowsers browsers,
            McpChats.@Nullable Chat chat,
            @Nullable Path chatFolder,
            Map<String, ListedAction> listedActions) {
        this.bridge = bridge;
        this.m = m;
        this.argumentSchemas = argumentSchemas;
        this.browsers = browsers;
        this.chat = chat;
        this.chatFolder = chatFolder;
        this.listedActions = listedActions;
    }

    /**
     * These tools for one request of a client that works in {@code root} ({@link McpBridge#scopedTo}): the catalog is
     * shared, not built again.
     */
    McpTools scopedTo(Path root) {
        McpBridge scoped = bridge.scopedTo(root);
        return scoped == bridge && (chat == null || root.equals(chatFolder))
                ? this
                : new McpTools(scoped, m, argumentSchemas, browsers, chat, chat == null ? null : root, listedActions);
    }

    /**
     * These tools for one request of ADE chat {@code chat}'s agent, working in {@code folder} (null: none): the chat's
     * browser tools are offered too, on its tab (docs/ade-browser.md, B3), and its side-session tools when it has them.
     */
    McpTools forChat(McpChats.Chat chat, @Nullable Path folder) {
        return new McpTools(bridge, m, argumentSchemas, browsers, chat, folder, listedActions);
    }

    // --- initialize + tools/list (the catalog: no bridge needed) --------------------------------

    ObjectNode initializeResult(@Nullable String requested) {
        return new McpToolCatalog(m, chat != null, sessions() != null).initializeResult(requested);
    }

    ObjectNode discoverResult() {
        return new McpToolCatalog(m, chat != null, sessions() != null).discoverResult();
    }

    ObjectNode listToolsResult() {
        McpChats.Sessions sessions = sessions();
        return new McpToolCatalog(m, chat != null)
                .listToolsResult(sessions != null, sessions != null && sessions.objectives());
    }

    // --- resources ------------------------------------------------------------------------------

    /** The diagnostics of every open file, as one JSON resource. */
    static final String DIAGNOSTICS_URI = "editora://diagnostics";

    /** The window's Git status, as one JSON resource. */
    static final String GIT_STATUS_URI = "editora://git/status";

    /** A resource that is not there, or not one this client may read; the dispatcher picks the era's code. */
    static final class ResourceNotFound extends RuntimeException {
        ResourceNotFound(String message) {
            super(message);
        }
    }

    /** Each open file's change stamp, by path (see {@link McpBridge#bufferStamps}). */
    Map<String, Long> bufferStamps() {
        return bridge.bufferStamps();
    }

    /** {@code resources/list}: each open file that has a path (its live text), the diagnostics, the Git status. */
    ObjectNode listResourcesResult() {
        ArrayNode list = m.createArrayNode();
        for (McpBridge.OpenFile f : bridge.listOpenFiles()) {
            if (f.path() == null) {
                continue; // an untitled buffer has no URI; read_buffer still reaches it
            }
            ObjectNode r = list.addObject();
            r.put("uri", fileUri(f.path()));
            r.put("name", f.title());
            r.put("title", f.title());
            r.put("description", "The live text of this open file" + (f.dirty() ? ", with unsaved changes" : ""));
            r.put("mimeType", mimeType(f.language()));
        }
        ObjectNode d = list.addObject();
        d.put("uri", DIAGNOSTICS_URI);
        d.put("name", "diagnostics");
        d.put("title", "Diagnostics");
        d.put("description", "Language-server diagnostics of every open file, by path.");
        d.put("mimeType", "application/json");
        ObjectNode rv = list.addObject();
        rv.put("uri", REVIEWS_URI);
        rv.put("name", "reviews");
        rv.put("title", "Review Comments");
        rv.put(
                "description",
                "The open review threads of the window's repository, as list_review_comments lists them.");
        rv.put("mimeType", "application/json");
        ObjectNode g = list.addObject();
        g.put("uri", GIT_STATUS_URI);
        g.put("name", "git-status");
        g.put("title", "Git Status");
        g.put("description", "Branch, upstream, ahead/behind and changed files of the window's repository.");
        g.put("mimeType", "application/json");
        ObjectNode r = m.createObjectNode();
        r.set("resources", list);
        return r;
    }

    /** {@code resources/read}: an open file's live text, or one of the JSON resources. */
    ObjectNode readResourceResult(@Nullable String uri) {
        if (uri == null || uri.isEmpty()) {
            throw new ResourceNotFound("Missing resource uri.");
        }
        String mimeType;
        String text;
        if (uri.equals(DIAGNOSTICS_URI)) {
            mimeType = "application/json";
            text = pretty(allDiagnostics());
        } else if (uri.equals(GIT_STATUS_URI)) {
            mimeType = "application/json";
            text = contentText(gitStatusResult());
        } else if (uri.equals(REVIEWS_URI)) {
            mimeType = "application/json";
            text = reviewsText();
        } else {
            String path = filePath(uri);
            if (path == null) {
                throw new ResourceNotFound("Unknown resource: " + uri);
            }
            McpBridge.BufferContent b = bridge.readBuffer(path);
            if (b == null) {
                throw new ResourceNotFound("Not an open file: " + uri + ". Only files open in Editora are resources.");
            }
            String left = leftOut(b.path());
            if (left != null) {
                throw new ResourceNotFound(left);
            }
            mimeType = mimeType(b.language());
            text = b.text();
        }
        ObjectNode c = m.createObjectNode();
        c.put("uri", uri);
        c.put("mimeType", mimeType);
        c.put("text", text);
        ObjectNode r = m.createObjectNode();
        r.putArray("contents").add(c);
        return r;
    }

    private ObjectNode allDiagnostics() {
        ObjectNode byPath = m.createObjectNode();
        for (McpBridge.OpenFile f : bridge.listOpenFiles()) {
            if (f.path() != null) {
                ArrayNode arr = byPath.putArray(f.path());
                for (McpBridge.Diagnostic d : bridge.getDiagnostics(f.path())) {
                    ObjectNode o = arr.addObject();
                    o.put("line", d.line());
                    o.put("col", d.col());
                    o.put("endLine", d.endLine());
                    o.put("endCol", d.endCol());
                    o.put("severity", d.severity());
                    o.put("message", d.message());
                    o.put("origin", d.origin());
                }
            }
        }
        return byPath;
    }

    /** A digest of what {@code uri} reads now, cheap for an open file (its change stamp, not its text). */
    @Nullable
    String resourceStamp(String uri, Map<String, Long> bufferStamps) {
        if (uri.equals(DIAGNOSTICS_URI)) {
            return pretty(allDiagnostics());
        }
        if (uri.equals(GIT_STATUS_URI)) {
            return contentText(gitStatusResult());
        }
        if (uri.equals(REVIEWS_URI)) {
            return reviewsText();
        }
        // By URI, as resourceUris names them: turning the URI back into a path can spell it otherwise than the
        // window does (on Windows a "/tmp/a" key comes back as "C:\\tmp\\a"), and the file would never update.
        for (Map.Entry<String, Long> e : bufferStamps.entrySet()) {
            if (fileUri(e.getKey()).equals(uri)) {
                return Long.toString(e.getValue());
            }
        }
        return null;
    }

    /** The open files' URIs, as {@code resources/list} lists them (for telling when the list changed). */
    Set<String> resourceUris(Map<String, Long> bufferStamps) {
        Set<String> uris = new TreeSet<>();
        bufferStamps.keySet().forEach(p -> uris.add(fileUri(p)));
        uris.add(DIAGNOSTICS_URI);
        uris.add(REVIEWS_URI);
        uris.add(GIT_STATUS_URI);
        return uris;
    }

    static String fileUri(String path) {
        return Path.of(path).toUri().toString();
    }

    /** The absolute path a {@code file:} URI names, or null for any other URI. */
    static @Nullable String filePath(String uri) {
        try {
            URI u = URI.create(uri);
            if (!"file".equalsIgnoreCase(u.getScheme())) {
                return null;
            }
            return Path.of(u).toString();
        } catch (IllegalArgumentException | FileSystemNotFoundException e) {
            return null;
        }
    }

    static String mimeType(String language) {
        return switch (language) {
            case "markdown" -> "text/markdown";
            case "json" -> "application/json";
            case "html" -> "text/html";
            case "xml" -> "application/xml";
            case "css" -> "text/css";
            case "javascript" -> "text/javascript";
            case "yaml" -> "application/yaml";
            default -> "text/plain";
        };
    }

    private String pretty(JsonNode node) {
        try {
            return m.writerWithDefaultPrettyPrinter().writeValueAsString(node);
        } catch (Exception e) {
            return node.toString();
        }
    }

    /** The window's open review threads as JSON; an empty list when it has no repository. */
    private String reviewsText() {
        try {
            return pretty(reviewsJson(bridge.listReviews(null, false)));
        } catch (IllegalStateException e) {
            return "[]";
        }
    }

    private static String contentText(ObjectNode toolResult) {
        return toolResult.path("content").path(0).path("text").asText();
    }

    // --- prompts ----------------------------------------------------------------------------------

    /** A prompt that cannot be given (unknown, or nothing to build it from); answered as invalid params. */
    static final class PromptUnavailable extends RuntimeException {
        PromptUnavailable(String message) {
            super(message);
        }
    }

    ObjectNode promptsListResult() {
        return new McpToolCatalog(m).promptsListResult();
    }

    /** {@code prompts/get}: the prompt's one user message, built from the window as it is now. */
    ObjectNode getPromptResult(@Nullable JsonNode params) {
        String name = text(params, "name");
        JsonNode args = params == null ? null : params.get("arguments");
        String text = switch (name == null ? "" : name) {
            case "review_changes" -> reviewChangesPrompt(text(args, "focus"), text(args, "root"));
            case "fix_open_comments" -> fixOpenCommentsPrompt(text(args, "path"), text(args, "root"));
            case "explain_selection" -> explainSelectionPrompt();
            default -> throw new PromptUnavailable("Unknown prompt: " + name);
        };
        ObjectNode r = m.createObjectNode();
        for (JsonNode p : promptsListResult().get("prompts")) {
            if (p.get("name").asText().equals(name)) {
                r.put("description", p.get("description").asText());
            }
        }
        ObjectNode message = r.putArray("messages").addObject();
        message.put("role", "user");
        ObjectNode content = message.putObject("content");
        content.put("type", "text");
        content.put("text", text);
        return r;
    }

    private String reviewChangesPrompt(@Nullable String focus, @Nullable String root) {
        McpBridge.GitState g;
        try {
            g = bridge.gitStatus(root);
        } catch (IllegalStateException e) {
            throw new PromptUnavailable(String.valueOf(e.getMessage()));
        }
        if (!g.repo()) {
            throw new PromptUnavailable(
                    root == null ? "The window has no Git repository to review." : "Not in a Git repository: " + root);
        }
        StringBuilder p = new StringBuilder("Review the uncommitted changes in the Git repository at ")
                .append(g.root())
                .append(g.branch() == null ? "" : " (branch " + g.branch() + ")")
                .append(".\n\n");
        if (g.files().isEmpty()) {
            p.append("There are no uncommitted changes: say so, and review nothing.\n");
            return p.toString();
        }
        p.append("Changed files (index, worktree):\n");
        for (McpBridge.GitFileState f : g.files()) {
            p.append("- ").append(f.index()).append(f.worktree()).append(' ').append(f.path());
            if (f.origPath() != null) {
                p.append(" (from ").append(f.origPath()).append(')');
            }
            p.append('\n');
        }
        p.append("\nRead each change with `git diff` (and `git diff --cached` for the staged ones) in that folder.")
                .append(" First call list_review_comments with state \"all\" and root \"")
                .append(g.root())
                .append("\": do not raise again what the user dismissed.")
                .append(" For each problem you find, call add_review_comment on its lines of the file as it is now,")
                .append(" with a severity (blocker, important, minor or nit), a category, and a suggestion when you")
                .append(" can write the fix. Do not edit any file. End with a short summary of what you found.");
        if (focus != null && !focus.isBlank()) {
            p.append("\n\nLook most at: ").append(focus.strip()).append('.');
        }
        return p.toString();
    }

    private String fixOpenCommentsPrompt(@Nullable String path, @Nullable String root) {
        List<McpBridge.ReviewThreadInfo> threads;
        try {
            threads = bridge.listReviews(path, false, root);
        } catch (IllegalStateException e) {
            throw new PromptUnavailable(String.valueOf(e.getMessage()));
        }
        if (threads.isEmpty()) {
            return "There are no open review comments" + (path == null ? "" : " on " + path)
                    + ". Say so, and change nothing.";
        }
        StringBuilder p = new StringBuilder("Do what each of these open review comments asks.\n");
        for (McpBridge.ReviewThreadInfo t : threads) {
            p.append("\n## Thread ").append(t.id()).append(": ").append(t.path());
            p.append(
                    t.startLine() == t.endLine()
                            ? ", line " + t.startLine()
                            : ", lines " + t.startLine() + "-" + t.endLine());
            if (t.outdated()) {
                p.append(" (outdated: those lines changed since)");
            }
            p.append('\n');
            if (t.severity() != null) {
                p.append("Severity: ").append(t.severity());
                if (t.category() != null) {
                    p.append(" (").append(t.category()).append(')');
                }
                p.append('\n');
            }
            for (McpBridge.ReviewCommentInfo c : t.comments()) {
                p.append(c.authorKind().equals("user") ? "The user" : c.author())
                        .append(": ")
                        .append(c.body().strip())
                        .append('\n');
                if (c.suggestion() != null) {
                    p.append("Suggested replacement:\n```\n")
                            .append(c.suggestion())
                            .append("\n```\n");
                }
            }
        }
        p.append("\nFor each thread, change the code to do what it asks, then call resolve_review_comment with its")
                .append(" thread_id and a note saying what you changed. If you disagree with one, change nothing for")
                .append(" it and say why with reply_to_review_comment instead.");
        return p.toString();
    }

    private String explainSelectionPrompt() {
        McpBridge.Selection sel = bridge.getSelection();
        if (sel == null) {
            throw new PromptUnavailable("No file is open in the editor.");
        }
        String code = sel.selectedText();
        int from = sel.selStartLine();
        int to = sel.selEndLine();
        if (code.isEmpty()) {
            McpBridge.BufferContent b = bridge.readBuffer(sel.path());
            String[] lines = b == null ? new String[0] : b.text().split("\n", -1);
            int i = sel.caretLine() - 1;
            code = i >= 0 && i < lines.length ? lines[i] : "";
            from = sel.caretLine();
            to = sel.caretLine();
        }
        String where = sel.path() == null ? sel.title() : sel.path();
        return "Explain this code from " + where + (from == to ? ", line " + from : ", lines " + from + "-" + to)
                + ":\n\n```\n" + code + "\n```\n\nSay what it does, why it may be written this way, and"
                + " anything in it that could surprise a reader. Change nothing.";
    }

    // --- review comments --------------------------------------------------------------------------

    /** A hook's event ({@code /hook}): {@code event}, {@code session}, {@code path} from its JSON body. */
    void hookEvent(JsonNode body) {
        String event = body.path("event").asText("");
        if (!event.isEmpty()) {
            bridge.agentHookEvent(
                    event, body.hasNonNull("session") ? body.get("session").asText() : null, text(body, "path"));
        }
    }

    /** The reviews' JSON resource. */
    static final String REVIEWS_URI = "editora://reviews";

    /** A review tool's result, or a tool error with the reason the bridge gave (no repository, a refused file). */
    private ObjectNode reviewTool(Supplier<ObjectNode> call) {
        try {
            return call.get();
        } catch (IllegalStateException e) {
            return errorResult(String.valueOf(e.getMessage()));
        }
    }

    /** A required argument's text; a missing or blank one is a tool error (thrown to {@link #reviewTool}). */
    private static String req(@Nullable JsonNode args, String field) {
        String v = text(args, field);
        if (v == null || v.isBlank()) {
            throw new IllegalStateException(field + " is required.");
        }
        return v;
    }

    private ObjectNode done(@Nullable String error) {
        return error == null ? textResult(m.createObjectNode().put("done", true)) : errorResult(error);
    }

    /**
     * Who is calling, for the comments it writes: the client's name a modern request carries in {@code _meta}
     * ({@code io.modelcontextprotocol/clientInfo}), else "Agent".
     */
    static String agentName(@Nullable JsonNode params) {
        JsonNode info = params == null ? null : params.path("_meta").path("io.modelcontextprotocol/clientInfo");
        String name =
                info == null ? "" : info.path("title").asText(info.path("name").asText(""));
        name = name.strip();
        return name.isEmpty() ? "Agent" : name.length() > 64 ? name.substring(0, 64) : name;
    }

    private ObjectNode reviewsResult(@Nullable JsonNode args) {
        boolean all = "all".equalsIgnoreCase(String.valueOf(text(args, "state")));
        return textResult(reviewsJson(bridge.listReviews(text(args, "path"), all, text(args, "root"))));
    }

    private ArrayNode reviewsJson(List<McpBridge.ReviewThreadInfo> threads) {
        ArrayNode arr = m.createArrayNode();
        for (McpBridge.ReviewThreadInfo t : threads) {
            ObjectNode o = arr.addObject();
            o.put("id", t.id());
            o.put("path", t.path());
            o.put("start_line", t.startLine());
            o.put("end_line", t.endLine());
            o.put("outdated", t.outdated());
            o.put("state", t.state());
            if (t.stateNote() != null) {
                o.put("state_note", t.stateNote());
            }
            if (t.severity() != null) {
                o.put("severity", t.severity());
            }
            if (t.category() != null) {
                o.put("category", t.category());
            }
            ArrayNode comments = o.putArray("comments");
            for (McpBridge.ReviewCommentInfo c : t.comments()) {
                ObjectNode co = comments.addObject();
                co.put("id", c.id());
                co.put("author_kind", c.authorKind());
                co.put("author", c.authorKind().equals("user") ? "user" : c.author());
                co.put("body", c.body());
                if (c.suggestion() != null) {
                    co.put("suggestion", c.suggestion());
                }
                co.put("created", Instant.ofEpochMilli(c.createdAt()).toString());
            }
        }
        return arr;
    }

    private ObjectNode addReviewResult(@Nullable JsonNode args, String agent) {
        McpBridge.ReviewAdded added = bridge.addReview(
                req(args, "path"),
                intArg(args, "start_line"),
                intArg(args, "end_line"),
                req(args, "body"),
                text(args, "suggestion"),
                text(args, "severity"),
                text(args, "category"),
                agent);
        if (added.id() == null) {
            return errorResult(added.error() == null ? "Not added." : added.error());
        }
        ObjectNode o = m.createObjectNode();
        o.put("id", added.id());
        o.put("start_line", added.startLine());
        o.put("end_line", added.endLine());
        return textResult(o);
    }

    // --- tools/call -------------------------------------------------------------------------------

    /**
     * Whether {@code tools/call} with {@code params} may wait for the user: {@code propose_edit} always, and
     * {@code edit_buffer} while every agent edit needs approval. A modern client that takes tasks gets one for these.
     */
    boolean waitsForUser(@Nullable JsonNode params) {
        String name = params == null ? "" : params.path("name").asText("");
        return switch (name) {
            case "propose_edit" -> reviewsHere();
            case "edit_buffer" -> reviewsHere() && editsNeedApproval();
            // A planned change may ask (D3: one that moves files asks in more modes): a task, unless it only previews.
            case "rename_symbol", "apply_code_action", "format_buffer" ->
                params != null
                        && reviewsHere()
                        && bridge.editsNeedApproval()
                        && !params.path("arguments").path("dry_run").asBoolean(false);
            case "start_session" -> sessions() != null; // its start card waits for the user
            default -> false;
        };
    }

    /**
     * A {@code tools/call} naming no tool of ours: a protocol error (-32602), not a tool result, in every revision
     * from 2024-11-05 to 2026-07-28 (MCP review 2026-11-29, finding 20).
     */
    static final class UnknownTool extends RuntimeException {
        UnknownTool(String name) {
            super("Unknown tool: " + name);
        }
    }

    /**
     * Dispatches {@code tools/call} params {@code {name, arguments}} → an MCP tool result node; throws {@link
     * UnknownTool} for a name that is not a tool.
     */
    ObjectNode callTool(@Nullable JsonNode params) {
        if (params == null || !params.hasNonNull("name")) {
            return errorResult("Missing tool name.");
        }
        String name = params.get("name").asText();
        JsonNode args = params.get("arguments");
        String limited = limited(name, args);
        if (limited != null) {
            return errorResult(limited);
        }
        if (name.startsWith(com.editora.browser.BrowserTools.PREFIX)) {
            return browserTool(name, args);
        }
        if (name.equals(McpTerminals.TOOL)) {
            McpChats.Chat caller = chat;
            if (caller == null) {
                throw new UnknownTool(name); // offered to an ADE chat's agent only, as its browser tools are
            }
            return McpTerminals.call(m, caller.id(), args);
        }
        McpChats.Sessions sessions = sessions();
        if (McpChats.TOOLS.contains(name) && sessions == null) {
            throw new UnknownTool(name); // offered to an ADE chat's agent only: no other client learns of them
        }
        if (McpChats.OBJECTIVE_TOOLS.contains(name) && (sessions == null || !sessions.objectives())) {
            throw new UnknownTool(name); // a window with objectives switched off offers none (O3)
        }
        String invalid = argumentError(name, args);
        if (invalid != null) {
            return errorResult(invalid);
        }
        if (sessions != null && McpChats.TOOLS.contains(name)) {
            return new McpSessionTools(m, sessions).call(name, args);
        }
        return switch (name) {
            case "list_open_files" -> openFilesResult();
            case "read_buffer" -> readBufferResult(text(args, "path"));
            case "get_diagnostics" -> diagnosticsResult(text(args, "path"));
            case "find_in_files" -> reviewTool(() -> findResult(args));
            case "list_commands" -> commandsResult();
            case "execute_command" -> executeResult(text(args, "id"), params);
            case "open_file" -> openFileResult(args);
            case "edit_buffer" -> editBufferResult(args, params);
            case "propose_edit" -> proposeEditResult(args, params);
            case "save_buffer" -> saveBufferResult(text(args, "path"));
            case "get_selection" -> selectionResult();
            case "document_symbols" -> symbolsResult(text(args, "path"));
            case "lsp_definition" ->
                reviewTool(() -> locations(
                        bridge.navigate(text(args, "path"), place(args, "line"), place(args, "column"), false)));
            case "lsp_references" ->
                reviewTool(() -> locations(
                        bridge.navigate(text(args, "path"), place(args, "line"), place(args, "column"), true)));
            case "lsp_hover" ->
                reviewTool(() -> textResult(m.createObjectNode()
                        .put("hover", bridge.hover(text(args, "path"), place(args, "line"), place(args, "column")))));
            case "workspace_symbols" -> reviewTool(() -> workspaceSymbolsResult(req(args, "query")));
            case "lsp_implementations" -> reviewTool(() -> implementationsResult(args, false));
            case "lsp_type_definition" -> reviewTool(() -> implementationsResult(args, true));
            case "call_hierarchy" -> reviewTool(() -> hierarchyResult(args, true));
            case "type_hierarchy" -> reviewTool(() -> hierarchyResult(args, false));
            case "code_actions" -> reviewTool(() -> codeActionsResult(args));
            case "apply_code_action" -> reviewTool(() -> applyCodeActionResult(args, params));
            case "rename_symbol" ->
                reviewTool(() -> changeResult(
                        () -> bridge.planRename(
                                text(args, "path"), place(args, "line"), place(args, "column"), newName(args)),
                        args,
                        params));
            case "format_buffer" ->
                reviewTool(() -> changeResult(
                        () -> bridge.planFormat(
                                text(args, "path"), intArg(args, "start_line"), intArg(args, "end_line")),
                        args,
                        params));
            case "local_history" -> reviewTool(() -> localHistoryResult(args));
            case "test_results" -> reviewTool(() -> testResultsResult(bool(args, "include_passed")));
            case "debug_state" -> reviewTool(this::debugStateResult);
            case "debug_test" -> debugCall(() -> debugTestText(args));
            case "debug_step" ->
                debugCall(() ->
                        DebugCalls.step(bridge, req(args, "action").strip().toLowerCase(Locale.ROOT), DEBUG));
            case "evaluate" ->
                debugCall(() ->
                        DebugCalls.evaluate(bridge, req(args, "expression").strip()));
            case "debug_stop" -> debugCall(() -> DebugCalls.stop(bridge));
            case "apply_changes" ->
                debugCall(() -> AppCalls.apply(
                        bridge, text(args, "app"), bool(args, "force"), intArg(args, "timeout"), DEBUG, app -> {}));
            case "breakpoints" -> debugCall(() -> breakpointsText(args));
            case "spring_beans" -> reviewTool(() -> springBeansResult(text(args, "query")));
            case "spring_mappings" -> reviewTool(() -> springMappingsResult(text(args, "query")));
            case "spring_live" -> reviewTool(() -> springLiveResult(req(args, "endpoint"), text(args, "query")));
            case "git_status" -> reviewTool(() -> gitStatusResult(text(args, "root")));
            case "list_tabs" -> tabsResult();
            case "todo_scan" ->
                bool(args, "added_by_session")
                        ? leftBehindResult(sessions)
                        : reviewTool(() -> todoScanResult(text(args, "root")));
            case "list_review_comments" -> reviewTool(() -> reviewsResult(args));
            case "add_review_comment" -> reviewTool(() -> addReviewResult(args, agentName(params)));
            case "reply_to_review_comment" ->
                reviewTool(() -> done(bridge.replyReview(
                        req(args, "thread_id"), req(args, "body"), text(args, "suggestion"), agentName(params))));
            case "resolve_review_comment" ->
                reviewTool(
                        () -> done(bridge.resolveReview(req(args, "thread_id"), req(args, "note"), agentName(params))));
            default -> throw new UnknownTool(name);
        };
    }

    /** Why the calling chat's limits refuse it tool {@code name} (C9); null when they do not, or it has none. */
    private @Nullable String limited(String name, @Nullable JsonNode args) {
        com.editora.agent.AgentLimits.Tool does = McpToolCatalog.does(name);
        McpChats.Sessions caller = does == null ? null : sessions();
        if (does == null || caller == null) {
            return null;
        }
        String path = args == null ? "" : args.path("path").asText("");
        Path folder = chatFolder;
        Path file = null;
        try {
            file = path.isBlank() ? null : folder == null ? Path.of(path) : folder.resolve(path);
        } catch (java.nio.file.InvalidPathException e) {
            // the tool says so itself
        }
        return caller.limited(does, folder, file);
    }

    /**
     * Why the calling chat may not see the text of the file at {@code path}, which the window answered with: left out of
     * its objective (C11); null when it may. Asked of the file found, not of the call's argument: that may name none.
     */
    private @Nullable String leftOut(@Nullable String path) {
        McpChats.Sessions caller = path == null ? null : sessions();
        if (path == null || caller == null) {
            return null;
        }
        try {
            return caller.leftOut(chatFolder, Path.of(path));
        } catch (java.nio.file.InvalidPathException e) {
            return null; // no file on disk
        }
    }

    /**
     * A {@code browser_*} call: run on the calling chat's tab by the browser package's tools ({@code
     * com.editora.browser.BrowserTools}), which load only now. A client that is no ADE chat's agent is offered none,
     * and told so if it calls one anyway.
     */
    private ObjectNode browserTool(String name, @Nullable JsonNode args) {
        McpChats.Chat caller = chat;
        if (caller == null) {
            return errorResult(name + ": the browser tools act on an ADE chat's own browser tab, and this client is"
                    + " no ADE chat's agent.");
        }
        String invalid = argumentError(name, args, browsers.schemas(m));
        if (invalid != null) {
            return errorResult(invalid);
        }
        if (!browsers.schemas(m).containsKey(name)) {
            throw new UnknownTool(name);
        }
        McpChats.Sessions asker = caller.sessions();
        return browsers.tools(m).call(caller.id(), chatFolder, name, args, siteAsk(asker));
    }

    /**
     * The browser tools' way to ask the user about a site: the chat's {@link McpChats.Sessions#askSite}, its answer as
     * the tools take it; nobody, for a chat with no side-session tools.
     */
    static com.editora.browser.BrowserTools.SiteAsk siteAsk(McpChats.@Nullable Sessions asker) {
        if (asker == null) {
            return com.editora.browser.BrowserTools.SiteAsk.NOBODY;
        }
        return (host, url) -> {
            String answer = asker.askSite(host, url);
            if (answer == null) {
                return null;
            }
            return switch (answer) {
                case McpChats.SITE_ONCE -> com.editora.browser.BrowserTools.SiteAsk.Answer.ONCE;
                case McpChats.SITE_CHAT -> com.editora.browser.BrowserTools.SiteAsk.Answer.CHAT;
                case McpChats.SITE_DENY -> com.editora.browser.BrowserTools.SiteAsk.Answer.DENY;
                default -> null;
            };
        };
    }

    /** The calling chat's side-session tools, or null: no chat, or one with none. */
    private McpChats.@Nullable Sessions sessions() {
        McpChats.Chat caller = chat;
        return caller == null ? null : caller.sessions();
    }

    private ObjectNode openFilesResult() {
        ArrayNode arr = m.createArrayNode();
        for (McpBridge.OpenFile f : bridge.listOpenFiles()) {
            ObjectNode o = m.createObjectNode();
            o.put("path", f.path());
            o.put("title", f.title());
            o.put("language", f.language());
            o.put("dirty", f.dirty());
            o.put("active", f.active());
            arr.add(o);
        }
        return textResult(arr);
    }

    private ObjectNode tabsResult() {
        ArrayNode arr = m.createArrayNode();
        for (McpBridge.TabInfo t : bridge.listTabs()) {
            ObjectNode o = m.createObjectNode();
            o.put("type", t.type());
            o.put("title", t.title());
            o.put("path", t.path());
            o.put("active", t.active());
            arr.add(o);
        }
        return textResult(arr);
    }

    /**
     * {@code todo_scan} with {@code added_by_session} (T8 of docs/ade-ide-tools.md): what the calling ADE chat's
     * changes left behind, as its ship track lists it, in todo_scan's shape. An error for a client that is no ADE
     * chat's agent, which has no session to ask about.
     */
    private ObjectNode leftBehindResult(McpChats.@Nullable Sessions asker) {
        if (asker == null) {
            return errorResult("added_by_session needs an ADE session: this client is no ADE chat's agent. Call"
                    + " todo_scan without it.");
        }
        McpChats.Reply<List<McpBridge.TodoItem>> reply;
        try {
            reply = asker.leftBehind();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return errorResult("Cancelled.");
        }
        List<McpBridge.TodoItem> items = reply.value();
        if (reply.refusal() != null || items == null) {
            return errorResult(String.valueOf(reply.refusal()));
        }
        return todoItems(items);
    }

    private ObjectNode todoScanResult(@Nullable String root) {
        return todoItems(bridge.todoScan(root));
    }

    private ObjectNode todoItems(List<McpBridge.TodoItem> items) {
        ArrayNode arr = m.createArrayNode();
        for (McpBridge.TodoItem t : items) {
            ObjectNode o = m.createObjectNode();
            o.put("file", t.file());
            o.put("line", t.line());
            o.put("col", t.col());
            o.put("keyword", t.keyword());
            o.put("tag", t.tag());
            o.put("priority", t.priority());
            o.put("text", t.text());
            arr.add(o);
        }
        return textResult(arr);
    }

    private ObjectNode readBufferResult(@Nullable String path) {
        McpBridge.BufferContent b = bridge.readBuffer(path);
        if (b == null) {
            return errorResult(path == null ? "No active buffer." : "No open buffer for: " + path);
        }
        String left = leftOut(b.path());
        if (left != null) {
            return errorResult(left);
        }
        ObjectNode o = m.createObjectNode();
        o.put("path", b.path());
        o.put("title", b.title());
        o.put("language", b.language());
        o.put("dirty", b.dirty());
        o.put("text", b.text());
        return textResult(o);
    }

    private ObjectNode diagnosticsResult(@Nullable String path) {
        ArrayNode arr = m.createArrayNode();
        for (McpBridge.Diagnostic d : bridge.getDiagnostics(path)) {
            ObjectNode o = m.createObjectNode();
            o.put("line", d.line());
            o.put("col", d.col());
            o.put("endLine", d.endLine());
            o.put("endCol", d.endCol());
            o.put("severity", d.severity());
            o.put("message", d.message());
            o.put("origin", d.origin());
            arr.add(o);
        }
        return textResult(arr);
    }

    private ObjectNode findResult(JsonNode args) {
        String query = text(args, "query");
        if (query == null || query.isEmpty()) {
            return errorResult("find_in_files requires a non-empty 'query'.");
        }
        List<McpBridge.SearchMatch> hits = bridge.findInFiles(
                query, bool(args, "caseSensitive"), bool(args, "regex"), bool(args, "wholeWord"), text(args, "root"));
        ArrayNode arr = m.createArrayNode();
        for (McpBridge.SearchMatch h : hits) {
            ObjectNode o = m.createObjectNode();
            o.put("file", h.file());
            o.put("line", h.line());
            o.put("col", h.col());
            o.put("lineText", h.lineText());
            arr.add(o);
        }
        return textResult(arr);
    }

    private ObjectNode commandsResult() {
        ArrayNode arr = m.createArrayNode();
        for (McpBridge.CommandInfo c : bridge.listCommands()) {
            ObjectNode o = m.createObjectNode();
            o.put("id", c.id());
            o.put("title", c.title());
            o.put("description", c.description());
            arr.add(o);
        }
        return textResult(arr);
    }

    private ObjectNode executeResult(@Nullable String id, @Nullable JsonNode params) {
        if (id == null || id.isEmpty()) {
            return errorResult("execute_command requires an 'id'.");
        }
        String refusal = bridge.commandRefusal(id);
        if (refusal != null) {
            return errorResult(refusal);
        }
        String denied = bridge.commandDenial(id, agentName(params)); // the user is asked first
        if (denied != null) {
            return errorResult(denied);
        }
        boolean ran = bridge.executeCommand(id);
        return ran
                ? textResult(m.createObjectNode().put("ran", true).put("id", id))
                : errorResult("No such command: " + id);
    }

    private ObjectNode openFileResult(JsonNode args) {
        String path = text(args, "path");
        if (path == null) {
            return errorResult("open_file requires a 'path'.");
        }
        String error = bridge.openFile(path, intArg(args, "line"), intArg(args, "col"));
        return error == null
                ? textResult(m.createObjectNode().put("opened", true).put("path", path))
                : errorResult(error);
    }

    /**
     * Whether this client's {@code edit_buffer} waits for the user's Accept: while every agent edit needs approval,
     * unless the client is an ADE chat's agent whose mode edits without asking ({@link McpChats#editsUnasked}), which
     * decides for it as for the agent's own file tools. Every other client keeps the setting.
     */
    private boolean editsNeedApproval() {
        if (!bridge.editsNeedApproval()) {
            return false;
        }
        McpChats.Sessions caller = sessions();
        return caller == null || !McpChats.editsUnasked(caller.mode());
    }

    /**
     * Whether a proposal of this client can be shown to the user: any client but an ADE chat's agent shows it as a tab
     * in an IDE window, and an ADE chat's agent on a card in its own transcript ({@link #chatProposal}), when the chat
     * has an ADE window to ask in. A chat with none is refused ({@link #NO_PROPOSALS_IN_ADE}) and is not offered
     * {@code propose_edit}.
     */
    private boolean reviewsHere() {
        return chat == null || sessions() != null;
    }

    /**
     * Why an ADE chat's agent with no ADE window to ask in gets no proposal ({@code propose_edit}, or {@code
     * edit_buffer} while every agent edit needs approval): its proposal would be a tab in an IDE window the user is not
     * looking at, which is how nine proposals in a row timed out after 4 minutes each (2026-12-13).
     */
    static final String NO_PROPOSALS_IN_ADE = "This agent runs in a session of Editora's ADE window, and the session"
            + " has nowhere to show a proposal. Make the change with your own file tools, under your permission mode;"
            + " the user reviews it in the session's Diff pane.";

    /** What a proposal from an ADE chat says when it names no file: the ADE has no active buffer to mean. */
    static final String NAME_THE_FILE =
            "Name the file with 'path' (an absolute path): an ADE session has no active" + " buffer.";

    /** What an accepted proposal from an ADE chat says when the file changed while the user looked at the card. */
    static final String CHANGED_MEANWHILE = "The file changed while the user looked at the proposal; nothing was"
            + " applied. Read it again and propose again.";

    /**
     * A proposal, shown and waited for: an IDE window's tab ({@link McpBridge#proposeEdit}), or for an ADE chat's
     * agent a card in its transcript ({@link #chatProposal}).
     */
    private McpBridge.ProposalOutcome propose(
            @Nullable String path,
            @Nullable String oldText,
            String newText,
            boolean replaceAll,
            boolean whole,
            @Nullable String why,
            String agent) {
        if (chat == null) {
            return bridge.proposeEdit(path, oldText, newText, replaceAll, whole, why, agent);
        }
        return chatProposal(path, oldText, newText, replaceAll, whole, why, agent);
    }

    /**
     * An ADE chat's proposal (2026-12-13): the file's text is read where its edits go (the IDE window that shows it,
     * else the session's folder on disk), the change is shown on a card in the chat's transcript with Accept and
     * Reject ({@link McpChats.Sessions#reviewEdit}), and an accepted one is applied there, as one edit, unless the
     * text changed meanwhile. A tab in an IDE window would open where the user is not looking.
     */
    private McpBridge.ProposalOutcome chatProposal(
            @Nullable String path,
            @Nullable String oldText,
            String newText,
            boolean replaceAll,
            boolean whole,
            @Nullable String why,
            String agent) {
        McpChats.Sessions asker = sessions();
        if (asker == null) {
            return refusedProposal(NO_PROPOSALS_IN_ADE);
        }
        if (path == null || path.isBlank()) {
            return refusedProposal(NAME_THE_FILE);
        }
        McpBridge.BufferContent before;
        try {
            before = bridge.readBuffer(path);
        } catch (IllegalStateException e) {
            return refusedProposal(String.valueOf(e.getMessage()));
        }
        if (before == null) {
            return refusedProposal(
                    "No open buffer or file for: " + path + ". Create a new file with your own file" + " tools.");
        }
        String file = before.path() == null ? path : before.path();
        ProposedText proposed = ProposedText.of(before.text(), oldText, newText, replaceAll, whole);
        String next = proposed.next();
        if (next == null) {
            return refusedProposal(String.valueOf(proposed.refusal()));
        }
        McpChats.Reply<String> answer;
        try {
            answer = asker.reviewEdit(file, before.text(), next, why);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); // the client cancelled the call: its card is gone, nothing changes
            return new McpBridge.ProposalOutcome("closed", "");
        }
        if (answer.refusal() != null) {
            return refusedProposal(answer.refusal());
        }
        if (McpChats.EDIT_REJECTED.equals(answer.value())) {
            return new McpBridge.ProposalOutcome("rejected", "");
        }
        if (!McpChats.EDIT_ACCEPTED.equals(answer.value())) {
            return new McpBridge.ProposalOutcome("timeout", "The user did not answer in time; nothing was changed.");
        }
        if (!McpBridge.commit()) {
            return new McpBridge.ProposalOutcome("closed", ""); // cancelled before the Accept was acted on
        }
        McpBridge.BufferContent now;
        try {
            now = bridge.readBuffer(file);
        } catch (IllegalStateException e) {
            return refusedProposal(String.valueOf(e.getMessage()));
        }
        if (now == null || !now.text().equals(before.text())) {
            return refusedProposal(CHANGED_MEANWHILE);
        }
        String error = bridge.replaceBuffer(file, next, agent);
        return error == null ? new McpBridge.ProposalOutcome("accepted", "") : refusedProposal(error);
    }

    private static McpBridge.ProposalOutcome refusedProposal(String why) {
        return new McpBridge.ProposalOutcome("refused", why);
    }

    /**
     * {@code propose_edit}: the edit shown to the user as a diff to accept or reject; the answer is the user's
     * decision (and reason), or a tool error when the proposal could not be made.
     */
    private ObjectNode proposeEditResult(JsonNode args, @Nullable JsonNode params) {
        String newText = args != null && args.hasNonNull("new_text")
                ? args.get("new_text").asText()
                : null;
        if (newText == null) {
            return errorResult("propose_edit requires 'new_text'.");
        }
        String oldText = text(args, "old_text");
        boolean whole = bool(args, "replace_whole_buffer");
        if (whole && (oldText != null || bool(args, "replace_all"))) {
            return errorResult(
                    "propose_edit: 'replace_whole_buffer' cannot be combined with 'old_text' or" + " 'replace_all'.");
        }
        if (!whole && oldText == null) {
            return errorResult("propose_edit requires a non-empty 'old_text', or \"replace_whole_buffer\": true.");
        }
        McpBridge.ProposalOutcome o = propose(
                text(args, "path"),
                oldText,
                newText,
                bool(args, "replace_all"),
                whole,
                text(args, "reason"),
                agentName(params));
        if ("refused".equals(o.outcome())) {
            return errorResult(o.reason());
        }
        ObjectNode r = m.createObjectNode().put("outcome", o.outcome());
        if (!o.reason().isEmpty()) {
            r.put("reason", o.reason());
        }
        if (o.finalText() != null) {
            r.put("final_text", o.finalText()); // the user changed the proposal before accepting it: this is the buffer
        }
        return textResult(r);
    }

    /** {@code edit_buffer} while the user wants every agent edit approved: proposed, and applied only on Accept. */
    private ObjectNode approvedEdit(
            @Nullable String path,
            @Nullable String oldText,
            String newText,
            boolean replaceAll,
            boolean whole,
            @Nullable JsonNode params) {
        McpBridge.ProposalOutcome o = propose(path, oldText, newText, replaceAll, whole, null, agentName(params));
        return switch (o.outcome()) {
            case "accepted" -> textResult(m.createObjectNode().put("applied", true));
            case "accepted_with_changes" ->
                textResult(m.createObjectNode()
                        .put("applied", true)
                        .put("changed_by_user", true)
                        .put("final_text", o.finalText() == null ? "" : o.finalText()));
            case "rejected" ->
                errorResult("The user rejected the edit" + (o.reason().isEmpty() ? "." : ": " + o.reason()));
            case "timeout" -> errorResult("The user did not answer the proposed edit in time; nothing was changed.");
            case "closed" -> errorResult("The proposed edit was cancelled; nothing was changed.");
            default -> errorResult(o.reason());
        };
    }

    private ObjectNode editBufferResult(JsonNode args, @Nullable JsonNode params) {
        String newText = args != null && args.hasNonNull("new_text")
                ? args.get("new_text").asText()
                : null;
        if (newText == null) {
            return errorResult("edit_buffer requires 'new_text'.");
        }
        String path = text(args, "path");
        String oldText = text(args, "old_text"); // null when absent, JSON null, or ""
        boolean replaceAll = bool(args, "replace_all");
        String error;
        if (bool(args, "replace_whole_buffer")) {
            if (oldText != null || replaceAll) {
                return errorResult("edit_buffer: 'replace_whole_buffer' replaces the buffer's entire text, so it"
                        + " cannot be combined with 'old_text' or 'replace_all'. Pass either old_text (a targeted"
                        + " edit) or replace_whole_buffer: true, not both.");
            }
            if (editsNeedApproval()) {
                return approvedEdit(path, null, newText, false, true, params);
            }
            error = bridge.replaceBuffer(path, newText, agentName(params));
        } else if (oldText == null) {
            // An absent, misspelled or empty old_text used to mean "replace the whole buffer".
            return errorResult("edit_buffer requires a non-empty 'old_text': the exact text to replace. To replace"
                    + " the buffer's entire text instead, pass \"replace_whole_buffer\": true (and no old_text).");
        } else if (editsNeedApproval()) {
            return approvedEdit(path, oldText, newText, replaceAll, false, params);
        } else {
            error = bridge.editBuffer(path, oldText, newText, replaceAll, agentName(params));
        }
        return error == null ? textResult(m.createObjectNode().put("applied", true)) : errorResult(error);
    }

    private ObjectNode saveBufferResult(@Nullable String path) {
        String error = bridge.saveBuffer(path);
        return error == null ? textResult(m.createObjectNode().put("saved", true)) : errorResult(error);
    }

    private ObjectNode selectionResult() {
        McpBridge.Selection s = bridge.getSelection();
        if (s == null) {
            return errorResult("No active buffer.");
        }
        String left = leftOut(s.path());
        if (left != null) {
            return errorResult(left);
        }
        ObjectNode o = m.createObjectNode();
        o.put("path", s.path());
        o.put("title", s.title());
        o.put("caretLine", s.caretLine());
        o.put("caretCol", s.caretCol());
        o.put("selStartLine", s.selStartLine());
        o.put("selStartCol", s.selStartCol());
        o.put("selEndLine", s.selEndLine());
        o.put("selEndCol", s.selEndCol());
        o.put("selectedText", s.selectedText());
        return textResult(o);
    }

    private ObjectNode locations(List<McpBridge.Location> found) {
        ArrayNode arr = m.createArrayNode();
        for (McpBridge.Location l : found) {
            arr.add(m.createObjectNode()
                    .put("path", l.path())
                    .put("line", l.line())
                    .put("column", l.column()));
        }
        return textResult(arr);
    }

    // --- structure and refactoring (docs/mcp-refactor-tools.md) ------------------------------------------------------

    /**
     * The code actions {@code code_actions} listed, by the id it gave each, for {@code apply_code_action}: one table for
     * the server, shared by the copies made for each request ({@link #scopedTo}, {@link #forChat}), each id used once
     * and good for {@link #ACTION_ID_MILLIS}.
     */
    private final Map<String, ListedAction> listedActions;

    /** The last code action id given out. */
    private static final java.util.concurrent.atomic.AtomicLong ACTION_IDS =
            new java.util.concurrent.atomic.AtomicLong();

    /** The most listed actions kept: a client listing over and over must not grow the table without end. */
    static final int MAX_LISTED_ACTIONS = 500;

    /** How long a listed code action's id stays good. */
    static final long ACTION_ID_MILLIS = 5 * 60_000L;

    /** A code action as {@code code_actions} listed it: the file it was asked about, the bridge's handle, and when. */
    record ListedAction(@Nullable String path, String title, Object handle, long listedAt) {}

    /** {@code lsp_implementations} / {@code lsp_type_definition}. */
    private ObjectNode implementationsResult(@Nullable JsonNode args, boolean typeDefinition) {
        return locations(
                bridge.implementations(text(args, "path"), place(args, "line"), place(args, "column"), typeDefinition));
    }

    /** {@code call_hierarchy} / {@code type_hierarchy}: the walk as an indented list, with what the cap left out. */
    private ObjectNode hierarchyResult(@Nullable JsonNode args, boolean calls) {
        String direction = text(args, "direction");
        Boolean up = null;
        if (direction != null) {
            String d = direction.strip().toLowerCase(Locale.ROOT);
            up = switch (d) {
                case "incoming", "callers", "supertypes", "up" -> true;
                case "outgoing", "callees", "subtypes", "down" -> false;
                default ->
                    throw new IllegalStateException("direction is "
                            + (calls ? "incoming or outgoing" : "supertypes or subtypes") + ", not '" + direction
                            + "'.");
            };
        } else if (calls) {
            up = true;
        }
        int depth = intArg(args, "depth");
        List<McpBridge.HierarchyItem> items = bridge.hierarchy(
                text(args, "path"),
                place(args, "line"),
                place(args, "column"),
                calls,
                up,
                depth <= 0 ? (calls ? 1 : 2) : depth,
                HIERARCHY_CAP);
        ArrayNode arr = m.createArrayNode();
        for (McpBridge.HierarchyItem i : items) {
            ObjectNode o = arr.addObject()
                    .put("depth", i.depth())
                    .put("name", i.name())
                    .put("kind", i.kind());
            if (!i.detail().isBlank()) {
                o.put("detail", i.detail());
            }
            o.put("path", i.path()).put("line", i.line()).put("column", i.column());
            if (i.more() > 0) {
                o.put("more", i.more());
            }
        }
        ObjectNode r = m.createObjectNode();
        r.put("direction", calls ? (Boolean.FALSE.equals(up) ? "outgoing" : "incoming") : directionOf(items, up));
        r.set("items", arr);
        if (items.size() >= HIERARCHY_CAP) {
            r.put("note", "Cut at " + HIERARCHY_CAP + " nodes: ask about a node of the list for the rest.");
        }
        return textResult(r);
    }

    /** The most nodes one hierarchy answer lists. */
    static final int HIERARCHY_CAP = 50;

    /** A type hierarchy's direction as answered: the one asked for, else the window's default for the type. */
    private static String directionOf(List<McpBridge.HierarchyItem> items, @Nullable Boolean up) {
        if (up != null) {
            return up ? "supertypes" : "subtypes";
        }
        return items.isEmpty() || !"interface".equals(items.getFirst().kind()) ? "supertypes" : "subtypes";
    }

    /** {@code code_actions}: the actions, each with an id for {@code apply_code_action}. */
    private ObjectNode codeActionsResult(@Nullable JsonNode args) {
        String path = text(args, "path");
        int line = place(args, "line");
        int column = Math.max(1, intArg(args, "column"));
        int endLine = intArg(args, "end_line") <= 0 ? line : intArg(args, "end_line");
        int endColumn = intArg(args, "end_column") <= 0 ? column : intArg(args, "end_column");
        if (endLine < line) {
            throw new IllegalStateException("end_line is before line.");
        }
        String kinds = text(args, "kinds");
        List<String> only = new ArrayList<>();
        if (kinds != null) {
            for (String k : kinds.split(",")) {
                if (!k.isBlank()) {
                    only.add(k.strip());
                }
            }
        }
        List<McpBridge.CodeActionInfo> actions =
                bridge.codeActions(path, line, column, endLine, endColumn, only.isEmpty() ? null : only);
        long now = System.currentTimeMillis();
        listedActions.values().removeIf(l -> now - l.listedAt() > ACTION_ID_MILLIS);
        if (listedActions.size() + actions.size() > MAX_LISTED_ACTIONS) {
            listedActions.clear(); // the oldest went first only by age; past the cap, a fresh list is what counts
        }
        ArrayNode arr = m.createArrayNode();
        for (McpBridge.CodeActionInfo a : actions) {
            String id = "a" + ACTION_IDS.incrementAndGet();
            listedActions.put(id, new ListedAction(path, a.title(), a.handle(), now));
            ObjectNode o = arr.addObject().put("id", id).put("title", a.title());
            if (!a.kind().isEmpty()) {
                o.put("kind", a.kind());
            }
            if (a.preferred()) {
                o.put("preferred", true);
            }
        }
        return textResult(arr);
    }

    /** {@code apply_code_action}: a listed action, resolved, previewed or applied. */
    private ObjectNode applyCodeActionResult(@Nullable JsonNode args, @Nullable JsonNode params) {
        String id = req(args, "id").strip();
        ListedAction listed = listedActions.get(id);
        if (listed == null || System.currentTimeMillis() - listed.listedAt() > ACTION_ID_MILLIS) {
            return errorResult(
                    "No code action '" + id + "' is listed now: an id lasts 5 minutes. Call code_actions" + " again.");
        }
        if (!bool(args, "dry_run")) {
            listedActions.remove(id); // applied, the file has changed: its other ids may no longer fit either
        }
        return changeResult(() -> bridge.planCodeAction(listed.path(), listed.handle()), args, params);
    }

    /**
     * A change tool's answer (rename_symbol, apply_code_action, format_buffer): the change planned; with {@code
     * dry_run} only described; else asked for when edits need approval, and applied.
     */
    private ObjectNode changeResult(
            Supplier<McpBridge.PlannedChange> plan, @Nullable JsonNode args, @Nullable JsonNode params) {
        McpBridge.PlannedChange change;
        try {
            change = plan.get();
        } catch (IllegalStateException e) {
            return errorResult(String.valueOf(e.getMessage()));
        }
        if (bool(args, "dry_run")) {
            return textResult(plannedJson(change, false));
        }
        if (change.empty()) {
            return textResult(m.createObjectNode().put("applied", false).put("reason", "Nothing to change."));
        }
        List<String> kept = null;
        if (changeNeedsApproval(change)) {
            McpBridge.ChangeReview answer = askChange(change, agentName(params));
            switch (answer.outcome()) {
                case "accepted" -> kept = answer.kept();
                case "rejected" -> {
                    return errorResult("The user rejected the change"
                            + (answer.reason().isEmpty() ? "." : ": " + answer.reason()));
                }
                case "timeout" -> {
                    return errorResult("The user did not answer about the change in time; nothing was changed.");
                }
                case "closed" -> {
                    return errorResult("The change was cancelled; nothing was changed.");
                }
                default -> {
                    return errorResult(answer.reason());
                }
            }
        }
        if (!McpBridge.commit()) {
            return errorResult("The change was cancelled; nothing was changed.");
        }
        try {
            ObjectNode r = m.createObjectNode().put("applied", true);
            r.put("summary", bridge.applyChange(change, kept, agentName(params)));
            if (kept != null) {
                r.put("left_out_by_user", change.files().size() - kept.size());
            }
            return textResult(r);
        } catch (IllegalStateException e) {
            return errorResult(String.valueOf(e.getMessage()));
        }
    }

    /**
     * Whether a planned change waits for the user: as {@code edit_buffer} does (the setting; an ADE chat's mode), but a
     * change that moves, creates or deletes files asks in every mode that asks about anything (D3): undo may not bring
     * those back.
     */
    private boolean changeNeedsApproval(McpBridge.PlannedChange change) {
        if (!bridge.editsNeedApproval()) {
            return false;
        }
        McpChats.Sessions caller = sessions();
        if (caller == null) {
            return true;
        }
        return change.movesFiles() ? !McpChats.asksNothing(caller.mode()) : !McpChats.editsUnasked(caller.mode());
    }

    /** Asks the user about a planned change: an ADE chat's agent on a card in its transcript, else in the window. */
    private McpBridge.ChangeReview askChange(McpBridge.PlannedChange change, String agent) {
        if (chat == null) {
            return bridge.reviewChange(change, null, agent);
        }
        McpChats.Sessions asker = sessions();
        if (asker == null) {
            return new McpBridge.ChangeReview("refused", null, NO_PROPOSALS_IN_ADE);
        }
        McpChats.Reply<String> answer;
        try {
            answer = asker.reviewChange(change, null);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); // the client cancelled the call: its card is gone
            return new McpBridge.ChangeReview("closed", null, "");
        }
        if (answer.refusal() != null) {
            return new McpBridge.ChangeReview("refused", null, answer.refusal());
        }
        if (McpChats.EDIT_ACCEPTED.equals(answer.value())) {
            return new McpBridge.ChangeReview("accepted", null, "");
        }
        return McpChats.EDIT_REJECTED.equals(answer.value())
                ? new McpBridge.ChangeReview("rejected", null, "")
                : new McpBridge.ChangeReview("timeout", null, "");
    }

    /**
     * A planned change as a dry run answers it: what it is, each file (path, edits, where it moves, what it loses),
     * the server command it also runs, and whether it would wait for the user.
     */
    private ObjectNode plannedJson(McpBridge.PlannedChange change, boolean applied) {
        ObjectNode r = m.createObjectNode().put("applied", applied).put("change", change.what());
        r.put("edits", change.edits());
        ArrayNode files = r.putArray("files");
        for (McpBridge.ChangedFile f : change.files()) {
            ObjectNode o = files.addObject().put("path", f.path()).put("edits", f.edits());
            if (f.movesTo() != null) {
                o.put("moves_to", f.movesTo());
            }
            if (f.loss() != null) {
                o.put("loses", f.loss());
            }
        }
        if (change.command() != null) {
            r.put("runs_command", change.command());
            r.put("note", "The language server's command runs when it is applied: what it changes is known only then.");
        }
        if (change.movesFiles()) {
            r.put("moves_files", true);
        }
        r.put("asks_user", changeNeedsApproval(change));
        return r;
    }

    private ObjectNode workspaceSymbolsResult(String query) {
        ArrayNode arr = m.createArrayNode();
        for (McpBridge.WorkspaceSymbol s : bridge.workspaceSymbols(query)) {
            ObjectNode o = m.createObjectNode().put("name", s.name());
            if (!s.container().isEmpty()) {
                o.put("container", s.container());
            }
            o.put("kind", s.kind()).put("path", s.path());
            if (s.line() > 0) { // 0: the server sent it without one, and it was not resolved
                o.put("line", s.line());
            }
            arr.add(o);
        }
        return textResult(arr);
    }

    private ObjectNode springBeansResult(@Nullable String query) {
        ArrayNode arr = m.createArrayNode();
        for (McpBridge.SpringBean b : bridge.springBeans(query)) {
            ObjectNode o =
                    arr.addObject().put("name", b.name()).put("type", b.type()).put("stereotype", b.stereotype());
            if (!b.path().isEmpty()) {
                o.put("path", b.path()).put("line", b.line());
            }
            ArrayNode injects = o.putArray("injects");
            for (McpBridge.SpringInjection i : b.injects()) {
                ObjectNode n = injects.addObject().put("name", i.name()).put("type", i.type());
                i.beans().forEach(n.putArray("beans")::add);
            }
            b.injectedInto().forEach(o.putArray("injectedInto")::add);
            if (!b.mappings().isEmpty()) {
                b.mappings().forEach(o.putArray("mappings")::add);
            }
        }
        return textResult(arr);
    }

    private ObjectNode springMappingsResult(@Nullable String query) {
        ArrayNode arr = m.createArrayNode();
        List<McpBridge.SpringMapping> all = bridge.springMappings(query);
        for (McpBridge.SpringMapping s : all.subList(0, Math.min(all.size(), McpBridge.MAX_SPRING_MAPPINGS))) {
            arr.addObject()
                    .put("methods", s.methods().isEmpty() ? "*" : s.methods())
                    .put("path", s.path())
                    .put("handler", s.handler())
                    .put("bean", s.bean())
                    .put("file", s.file())
                    .put("line", s.line());
        }
        if (all.size() > McpBridge.MAX_SPRING_MAPPINGS) {
            arr.addObject()
                    .put("more", all.size() - McpBridge.MAX_SPRING_MAPPINGS)
                    .put("note", "Not listed. Pass a query (part of a path or handler) to narrow the mappings.");
        }
        return textResult(arr);
    }

    private ObjectNode springLiveResult(String endpoint, @Nullable String query) {
        McpBridge.SpringLive live = bridge.springLive(endpoint, query);
        ObjectNode o = m.createObjectNode()
                .put("project", live.project())
                .put("pid", live.pid())
                .put("endpoint", live.endpoint());
        live.rows().forEach(o.putArray("rows")::add);
        return textResult(o);
    }

    private ObjectNode testResultsResult(boolean includePassed) {
        McpBridge.TestSummary t = bridge.testResults(includePassed);
        ObjectNode o = m.createObjectNode().put("ran", t.ran());
        if (!t.ran()) {
            return textResult(o);
        }
        o.put("running", t.running()).put("exitCode", t.exitCode());
        o.putObject("counts")
                .put("total", t.total())
                .put("passed", t.passed())
                .put("failed", t.failed())
                .put("errored", t.errored())
                .put("skipped", t.skipped());
        ArrayNode tests = o.putArray("tests");
        for (McpBridge.TestCase c : t.tests()) {
            ObjectNode n = tests.addObject()
                    .put("suite", c.suite())
                    .put("name", c.name())
                    .put("status", c.status())
                    .put("millis", c.millis());
            if (!c.message().isEmpty()) {
                n.put("message", c.message());
            }
            if (!c.stackTrace().isEmpty()) {
                n.put("stackTrace", c.stackTrace());
            }
            if (!c.file().isEmpty()) {
                n.put("file", c.file());
            }
            if (c.line() > 0) {
                n.put("line", c.line());
            }
        }
        return textResult(o);
    }

    // --- the debug tools (docs/ade-debugger.md §2g): the Editora Agent's text, through DebugCalls -----------

    /** A debug tool's body: its answer, or why the call was not made. */
    @FunctionalInterface
    private interface DebugCall {
        String run() throws DebugCalls.Refused;
    }

    /** An MCP client's side of a debug call: absolute paths, its own Stop (an interrupted call), a run's counts. */
    private static final DebugCalls.Caller DEBUG = new DebugCalls.Caller() {
        @Override
        public boolean stopped() {
            return Thread.currentThread().isInterrupted();
        }

        @Override
        public String relative(String path) {
            return path;
        }

        @Override
        public String testRun(McpBridge.TestSummary run) {
            return testRunText(run);
        }
    };

    private ObjectNode debugCall(DebugCall call) {
        try {
            return plainResult(call.run());
        } catch (DebugCalls.Refused e) {
            return errorResult(e.why());
        } catch (IllegalStateException e) {
            return errorResult(String.valueOf(e.getMessage()));
        }
    }

    private String debugTestText(@Nullable JsonNode args) throws DebugCalls.Refused {
        String path = req(args, "path");
        String bad = pathProblem(path);
        if (bad != null) {
            throw new DebugCalls.Refused(bad);
        }
        int line = place(args, "line");
        List<DebugCalls.Breakpoint> breakpoints = debugBreakpoints(text(args, "breakpoints"));
        DebugCalls.checkCanStart(bridge);
        String notes = DebugCalls.setBreakpoints(bridge, breakpoints, DEBUG);
        int timeout = intArg(args, "timeout");
        return notes
                + DebugCalls.runTest(
                        bridge,
                        Path.of(path).normalize(),
                        line,
                        bool(args, "whole_class"),
                        timeout > 0 ? timeout : DebugCalls.DEFAULT_TIMEOUT_SECONDS,
                        DEBUG);
    }

    private String breakpointsText(@Nullable JsonNode args) throws DebugCalls.Refused {
        String action = req(args, "action").strip().toLowerCase(Locale.ROOT);
        String at = text(args, "at");
        return switch (action) {
            case "list" -> {
                if (at == null) {
                    yield DebugCalls.listBreakpoints(bridge, null, DEBUG);
                }
                String bad = pathProblem(at);
                if (bad != null) {
                    throw new DebugCalls.Refused(bad);
                }
                yield DebugCalls.listBreakpoints(bridge, Path.of(at).normalize(), DEBUG);
            }
            case "set", "remove" -> {
                List<DebugCalls.Breakpoint> one = debugBreakpoints(at);
                if (one.size() != 1) {
                    throw new DebugCalls.Refused("Give 'at' as one absolute path:line.");
                }
                yield action.equals("set")
                        ? DebugCalls.setBreakpoint(bridge, one.get(0), DEBUG)
                        : DebugCalls.removeBreakpoint(bridge, one.get(0), DEBUG);
            }
            default -> throw new DebugCalls.Refused("'action' is list, set or remove.");
        };
    }

    /** Parses absolute {@code path:line} pairs separated by commas. Pure. */
    static List<DebugCalls.Breakpoint> debugBreakpoints(@Nullable String spec) throws DebugCalls.Refused {
        List<DebugCalls.Breakpoint> out = new ArrayList<>();
        if (spec == null) {
            return out;
        }
        for (String raw : spec.split(",")) {
            String item = raw.strip();
            if (item.isEmpty()) {
                continue;
            }
            int colon = item.lastIndexOf(':');
            int line;
            try {
                line = colon < 0
                        ? -1
                        : Integer.parseInt(item.substring(colon + 1).strip());
            } catch (NumberFormatException e) {
                line = -1;
            }
            String path = colon < 0 ? item : item.substring(0, colon).strip();
            if (line < 1 || pathProblem(path) != null) {
                throw new DebugCalls.Refused(
                        "Breakpoint '" + item + "' is not an absolute path:line (/home/me/app/src/Foo.java:42).");
            }
            out.add(new DebugCalls.Breakpoint(Path.of(path).normalize(), line));
        }
        return out;
    }

    /** A finished test run in a few lines: its counts and each test that did not pass. Pure. */
    static String testRunText(McpBridge.TestSummary run) {
        StringBuilder sb = new StringBuilder("Tests: ")
                .append(run.total())
                .append(" run, ")
                .append(run.passed())
                .append(" passed, ")
                .append(run.failed())
                .append(" failed, ")
                .append(run.errored())
                .append(" errors, ")
                .append(run.skipped())
                .append(" skipped (exit code ")
                .append(run.exitCode())
                .append(").");
        for (McpBridge.TestCase t : run.tests()) {
            if (t.status().equals("PASSED") || t.status().equals("SKIPPED")) {
                continue;
            }
            sb.append('\n')
                    .append(t.status())
                    .append(' ')
                    .append(t.suite())
                    .append('.')
                    .append(t.name());
            if (!t.message().isBlank()) {
                sb.append(": ").append(DebugCalls.clip(t.message().replace('\n', ' '), 300));
            }
        }
        return sb.toString();
    }

    /** {@code text} as a single MCP text block, as it is (not JSON). */
    private ObjectNode plainResult(String text) {
        ObjectNode r = m.createObjectNode();
        r.putArray("content").addObject().put("type", "text").put("text", text);
        r.put("isError", false);
        return r;
    }

    private ObjectNode debugStateResult() {
        McpBridge.DebugState d = bridge.debugState();
        ObjectNode o = m.createObjectNode().put("state", d.state()).put("selectedFrame", d.selectedFrame());
        String replaced = bridge.takeCodeReplaceNote(); // whether the running program took the agent's edit (§2h)
        if (replaced != null && !replaced.isBlank()) {
            o.put("codeReplace", replaced);
        }
        ArrayNode frames = o.putArray("frames");
        for (McpBridge.Frame f : d.frames()) {
            ObjectNode n = frames.addObject().put("id", f.id()).put("name", f.name());
            if (!f.path().isEmpty()) {
                n.put("path", f.path()).put("line", f.line()).put("column", f.column());
            }
        }
        ArrayNode vars = o.putArray("variables");
        for (McpBridge.Variable v : d.variables()) {
            ObjectNode n = vars.addObject()
                    .put("depth", v.depth())
                    .put("name", v.name())
                    .put("value", v.value());
            if (!v.type().isEmpty()) {
                n.put("type", v.type());
            }
        }
        return textResult(o);
    }

    private ObjectNode localHistoryResult(@Nullable JsonNode args) {
        String path = req(args, "path");
        if (args != null && args.hasNonNull("revision")) {
            String left = leftOut(path);
            if (left != null) {
                return errorResult(left);
            }
            return textResult(m.createObjectNode()
                    .put("revision", args.get("revision").asInt())
                    .put(
                            "text",
                            bridge.localHistoryText(path, args.get("revision").asInt())));
        }
        ArrayNode arr = m.createArrayNode();
        for (McpBridge.HistoryEntry e : bridge.localHistory(path)) {
            ObjectNode o = m.createObjectNode()
                    .put("index", e.index())
                    .put("time", Instant.ofEpochMilli(e.epochMillis()).toString())
                    .put("reason", e.reason());
            if (!e.label().isBlank()) {
                o.put("label", e.label());
            }
            arr.add(o.put("size", e.size()));
        }
        return textResult(arr);
    }

    private ObjectNode symbolsResult(@Nullable String path) {

        return textResult(symbolArray(bridge.documentSymbols(path)));
    }

    private ArrayNode symbolArray(List<McpBridge.Symbol> symbols) {
        ArrayNode arr = m.createArrayNode();
        for (McpBridge.Symbol s : symbols) {
            ObjectNode o = m.createObjectNode();
            o.put("name", s.name());
            if (!s.detail().isEmpty()) {
                o.put("detail", s.detail());
            }
            o.put("kind", s.kind());
            o.put("line", s.line());
            o.put("endLine", s.endLine());
            if (!s.children().isEmpty()) {
                o.set("children", symbolArray(s.children()));
            }
            arr.add(o);
        }
        return arr;
    }

    private ObjectNode gitStatusResult() {
        return gitStatusResult(null);
    }

    /** The Git status of the repository at {@code root}, else of the window's context. */
    private ObjectNode gitStatusResult(@Nullable String root) {
        McpBridge.GitState g = bridge.gitStatus(root);
        ObjectNode o = m.createObjectNode();
        o.put("repo", g.repo());
        if (g.repo()) {
            o.put("root", g.root());
            o.put("branch", g.branch());
            o.put("upstream", g.upstream());
            o.put("ahead", g.ahead());
            o.put("behind", g.behind());
            ArrayNode files = m.createArrayNode();
            for (McpBridge.GitFileState f : g.files()) {
                ObjectNode fo = m.createObjectNode();
                fo.put("path", f.path());
                fo.put("index", f.index());
                fo.put("worktree", f.worktree());
                if (f.origPath() != null) {
                    fo.put("origPath", f.origPath());
                }
                files.add(fo);
            }
            o.set("files", files);
        }
        return textResult(o);
    }

    // --- argument checking ------------------------------------------------------------------------

    /**
     * Why {@code args} cannot be used to call {@code tool}, or {@code null} when they can.
     *
     * <p>Several tools take an optional argument whose absence <em>widens</em> what they act on: no
     * {@code path} means the active buffer; no {@code old_text} once meant the whole buffer. An argument that
     * is misspelled ({@code oldText}, {@code file}), empty or of the wrong type was silently treated as
     * absent, so a slip in the request turned a narrow edit into a broad one — and a following
     * {@code save_buffer} wrote it. Anything the published schema does not describe is therefore rejected by
     * name, and a {@code path} that is given must name something.
     */
    private @Nullable String argumentError(String tool, JsonNode args) {
        return argumentError(tool, args, argumentSchemas);
    }

    /** As {@link #argumentError(String, JsonNode)}, against {@code schemas}. */
    private static @Nullable String argumentError(String tool, @Nullable JsonNode args, Map<String, JsonNode> schemas) {
        JsonNode schema = schemas.get(tool);
        if (schema == null || args == null || args.isNull()) {
            return null; // unknown tool: reported by the dispatcher; no arguments: nothing to check
        }
        if (!args.isObject()) {
            return tool + ": 'arguments' must be a JSON object.";
        }
        for (var fields = args.fields(); fields.hasNext(); ) {
            var field = fields.next();
            String name = field.getKey();
            JsonNode value = field.getValue();
            JsonNode declared = schema.get(name);
            if (declared == null) {
                return tool + ": unknown argument '" + name + "'." + suggestion(schema, name) + " Accepted: "
                        + accepted(schema) + ".";
            }
            if (value == null || value.isNull()) {
                continue; // an explicit null is "not given"
            }
            String type = declared.path("type").asText();
            boolean typed = switch (type) {
                case "string" -> value.isTextual();
                case "boolean" -> value.isBoolean();
                case "integer" -> value.isIntegralNumber();
                default -> true;
            };
            if (!typed) {
                return tool + ": argument '" + name + "' must be a JSON " + type + ".";
            }
            // A session's show_pane takes a path relative to the session's folder, and confines it there itself.
            if ("path".equals(name) && !McpChats.TOOLS.contains(tool)) {
                String problem = pathProblem(value.asText());
                if (problem != null) {
                    return tool + ": " + problem;
                }
            }
        }
        return null;
    }

    /** Why {@code path} does not name a file, or {@code null}. Pure. */
    static @Nullable String pathProblem(String path) {
        if (path.isBlank()) {
            return "'path' is empty. Pass the absolute path of the file, or leave 'path' out altogether to mean"
                    + " the active buffer.";
        }
        boolean rooted;
        try {
            rooted = Path.of(path).getRoot() != null;
        } catch (RuntimeException e) {
            rooted = false;
        }
        // A relative path would be resolved against the editor's own working directory, not the project.
        return rooted ? null : "'path' must be an absolute path, got '" + path + "'.";
    }

    private static String accepted(JsonNode schema) {
        List<String> names = new ArrayList<>();
        schema.fieldNames().forEachRemaining(names::add);
        return names.isEmpty() ? "no arguments" : String.join(", ", names);
    }

    /** " Did you mean 'old_text'?" when {@code name} is a declared argument in another spelling. */
    private static String suggestion(JsonNode schema, String name) {
        String wanted = squash(name);
        for (var names = schema.fieldNames(); names.hasNext(); ) {
            String candidate = names.next();
            if (squash(candidate).equals(wanted)) {
                return " Did you mean '" + candidate + "'?";
            }
        }
        return "";
    }

    private static String squash(String name) {
        return name.replace("_", "").replace("-", "").toLowerCase(Locale.ROOT);
    }

    // --- result + schema helpers ------------------------------------------------------------------

    /** Wraps {@code data} (serialized to pretty JSON) as a single MCP text content block. */
    private ObjectNode textResult(JsonNode data) {
        String text;
        try {
            text = m.writerWithDefaultPrettyPrinter().writeValueAsString(data);
        } catch (Exception e) {
            return errorResult("Serialization failed: " + e.getMessage());
        }
        ObjectNode block = m.createObjectNode();
        block.put("type", "text");
        block.put("text", text);
        ObjectNode r = m.createObjectNode();
        ArrayNode content = m.createArrayNode();
        content.add(block);
        r.set("content", content);
        r.put("isError", false);
        return r;
    }

    private ObjectNode errorResult(String message) {
        ObjectNode block = m.createObjectNode();
        block.put("type", "text");
        block.put("text", message);
        ObjectNode r = m.createObjectNode();
        ArrayNode content = m.createArrayNode();
        content.add(block);
        r.set("content", content);
        r.put("isError", true);
        return r;
    }

    private static @Nullable String text(@Nullable JsonNode args, String field) {

        if (args == null || !args.hasNonNull(field)) {
            return null;
        }
        String v = args.get(field).asText();
        return v.isEmpty() ? null : v;
    }

    private static boolean bool(@Nullable JsonNode args, String field) {
        return args != null && args.hasNonNull(field) && args.get(field).asBoolean(false);
    }

    /** A required 1-based line or column; anything below 1 is a tool error. */
    private static int place(@Nullable JsonNode args, String field) {
        int v = intArg(args, field);
        if (v < 1) {
            throw new IllegalStateException(field + " is 1-based: it must be 1 or more.");
        }
        return v;
    }

    /** {@code rename_symbol}'s new name, stripped; an empty one is a tool error. */
    private static String newName(@Nullable JsonNode args) {
        String name = req(args, "new_name").strip();
        if (name.isEmpty()) {
            throw new IllegalStateException("new_name is empty.");
        }
        return name;
    }

    /** Reads an optional integer argument; 0 when absent (callers treat {@code <= 0} as "not given"). */
    private static int intArg(@Nullable JsonNode args, String field) {
        return args != null && args.hasNonNull(field) ? args.get(field).asInt(0) : 0;
    }
}
