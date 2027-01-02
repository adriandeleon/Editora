package com.editora.mcp;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The structure and refactoring tools (docs/mcp-refactor-tools.md) over a fake bridge: what each asks the bridge, a
 * change planned and then only described ({@code dry_run}), asked about or applied, the user's answer kept to, and
 * code action ids that outlive the request that listed them.
 */
class McpRefactorToolsTest {

    private static final ObjectMapper M = new ObjectMapper();

    /** A bridge that records what the tools asked and answers what each test sets. */
    static final class RefactorBridge extends McpToolsTest.StubBridge {
        boolean approval;
        boolean movesFiles;

        @Nullable
        String command;

        ChangeReview review = new ChangeReview("accepted", null, "");
        final List<String> calls = new ArrayList<>();

        @Nullable
        List<String> appliedKept;

        int applied;
        int reviewed;

        @Nullable
        Boolean up;

        int depth;

        @Override
        public boolean editsNeedApproval() {
            return approval;
        }

        @Override
        public List<Location> implementations(@Nullable String path, int line, int column, boolean typeDefinition) {
            calls.add((typeDefinition ? "type " : "impl ") + path + ":" + line + ":" + column);
            return List.of(new Location("/p/Impl.java", 3, 14));
        }

        @Override
        public List<HierarchyItem> hierarchy(
                @Nullable String path, int line, int column, boolean calls, @Nullable Boolean up, int depth, int cap) {
            this.up = up;
            this.depth = depth;
            return List.of(
                    new HierarchyItem(0, "total", "()", "method", "/p/A.java", 4, 9, 0),
                    new HierarchyItem(1, "main", "(String[])", "method", "/p/B.java", 7, 5, 2));
        }

        @Override
        public List<CodeActionInfo> codeActions(
                @Nullable String path,
                int startLine,
                int startColumn,
                int endLine,
                int endColumn,
                @Nullable List<String> kinds) {
            calls.add("actions " + startLine + ":" + startColumn + "-" + endLine + ":" + endColumn + " " + kinds);
            return List.of(
                    new CodeActionInfo("Import java.util.List", "quickfix", true, "h1"),
                    new CodeActionInfo("Organize imports", "source.organizeImports", false, "h2"));
        }

        private PlannedChange change(String what, String path) {
            return new PlannedChange(
                    what,
                    path,
                    List.of(
                            new ChangedFile("/p/A.java", 2, movesFiles ? "/p/B.java" : null, null, "a", "b"),
                            new ChangedFile("/p/C.java", 1, null, null, "c", "d")),
                    movesFiles,
                    command,
                    what);
        }

        @Override
        public PlannedChange planRename(@Nullable String path, int line, int column, String newName) {
            calls.add("rename " + path + ":" + line + ":" + column + " " + newName);
            return change("Rename to " + newName, String.valueOf(path));
        }

        @Override
        public PlannedChange planFormat(@Nullable String path, int startLine, int endLine) {
            calls.add("format " + startLine + "-" + endLine);
            return change("Format A.java", String.valueOf(path));
        }

        @Override
        public PlannedChange planCodeAction(@Nullable String path, Object handle) {
            calls.add("plan " + handle);
            return change("action " + handle, String.valueOf(path));
        }

        @Override
        public String applyChange(PlannedChange change, @Nullable List<String> kept, String agent) {
            applied++;
            appliedKept = kept;
            return change.what() + ": done.";
        }

        @Override
        public ChangeReview reviewChange(PlannedChange change, @Nullable String why, String agent) {
            reviewed++;
            return review;
        }
    }

    /** An ADE chat whose card answers {@link #answer}, in permission mode {@link #mode}. */
    static final class Card implements McpChats.Sessions {
        String answer = McpChats.EDIT_ACCEPTED;

        @Nullable
        String mode;

        int asked;

        @Override
        public @Nullable String mode() {
            return mode;
        }

        @Override
        public McpChats.Reply<McpChats.Started> start(McpChats.Start request, java.util.function.BooleanSupplier c) {
            return McpChats.Reply.refused("no");
        }

        @Override
        public McpChats.Reply<String> send(String session, String message) {
            return McpChats.Reply.refused("no");
        }

        @Override
        public McpChats.Reply<List<McpChats.Member>> list() {
            return McpChats.Reply.refused("no");
        }

        @Override
        public McpChats.Reply<String> reviewChange(McpBridge.PlannedChange change, @Nullable String why) {
            asked++;
            return McpChats.Reply.ok(answer);
        }
    }

    private final RefactorBridge bridge = new RefactorBridge();
    private final McpTools tools = new McpTools(bridge, M);

    private ObjectNode call(McpTools on, String tool, String arguments) throws Exception {
        return on.callTool(M.readTree("{\"name\":\"" + tool + "\",\"arguments\":" + arguments + "}"));
    }

    private ObjectNode call(String tool, String arguments) throws Exception {
        return call(tools, tool, arguments);
    }

    private static JsonNode payload(ObjectNode result) throws Exception {
        return M.readTree(result.at("/content/0/text").asText());
    }

    private static boolean isError(ObjectNode result) {
        return result.path("isError").asBoolean(false);
    }

    private static final String AT = "{\"path\":\"/p/A.java\",\"line\":4,\"column\":9";

    // --- lookups ----------------------------------------------------------------------------------------------------

    @Test
    void implementationsAndTypeDefinitionAskTheBridgeAtThePlace() throws Exception {
        JsonNode found = payload(call("lsp_implementations", AT + "}"));
        assertEquals("/p/Impl.java", found.get(0).get("path").asText());
        assertEquals(3, found.get(0).get("line").asInt());
        call("lsp_type_definition", AT + "}");
        assertEquals(List.of("impl /p/A.java:4:9", "type /p/A.java:4:9"), bridge.calls);
    }

    @Test
    void aPlaceBelowOneIsAnErrorNotAWireOffset() throws Exception {
        ObjectNode r = call("lsp_implementations", "{\"path\":\"/p/A.java\",\"line\":0,\"column\":1}");
        assertTrue(isError(r));
        assertTrue(r.at("/content/0/text").asText().contains("1-based"), r.toString());
    }

    @Test
    void callHierarchyDefaultsToOneLevelOfCallersAndSaysWhatTheCapLeftOut() throws Exception {
        JsonNode r = payload(call("call_hierarchy", AT + "}"));
        assertEquals(Boolean.TRUE, bridge.up, "callers by default");
        assertEquals(1, bridge.depth);
        assertEquals("incoming", r.get("direction").asText());
        assertEquals(2, r.get("items").size());
        assertEquals(1, r.get("items").get(1).get("depth").asInt());
        assertEquals(2, r.get("items").get(1).get("more").asInt());
        assertFalse(r.get("items").get(0).has("more"), "nothing left out of the anchor");
    }

    @Test
    void callHierarchyOutgoingAskForCallees() throws Exception {
        payload(call("call_hierarchy", AT + ",\"direction\":\"outgoing\",\"depth\":3}"));
        assertEquals(Boolean.FALSE, bridge.up);
        assertEquals(3, bridge.depth);
    }

    @Test
    void typeHierarchyWithNoDirectionLeavesItToTheWindowsDefault() throws Exception {
        payload(call("type_hierarchy", AT + "}"));
        assertNull(bridge.up, "the Hierarchy window's own choice: subtypes of an interface");
        assertEquals(2, bridge.depth);
    }

    @Test
    void aDirectionThatIsNoneIsAnError() throws Exception {
        ObjectNode r = call("type_hierarchy", AT + ",\"direction\":\"sideways\"}");
        assertTrue(isError(r));
        assertTrue(r.at("/content/0/text").asText().contains("supertypes or subtypes"), r.toString());
    }

    // --- code actions -----------------------------------------------------------------------------------------------

    @Test
    void codeActionsAreListedWithIdsAndKindsAndARangeDefaultsToThePlace() throws Exception {
        JsonNode r =
                payload(call("code_actions", "{\"path\":\"/p/A.java\",\"line\":4,\"kinds\":\"quickfix, source\"}"));
        assertEquals(2, r.size());
        assertTrue(r.get(0).get("id").asText().startsWith("a"));
        assertTrue(r.get(0).get("preferred").asBoolean());
        assertEquals("source.organizeImports", r.get(1).get("kind").asText());
        assertEquals(List.of("actions 4:1-4:1 [quickfix, source]"), bridge.calls);
    }

    @Test
    void anIdListedInOneRequestIsAppliedInTheNextThoughEachRequestHasItsOwnTools() throws Exception {
        McpTools first = tools.forChat(new McpChats.Chat("p", null), Path.of("/p"));
        McpTools second = tools.forChat(new McpChats.Chat("p", null), Path.of("/p"));
        String id = payload(call(first, "code_actions", "{\"path\":\"/p/A.java\",\"line\":4}"))
                .get(1)
                .get("id")
                .asText();
        JsonNode r = payload(call(second, "apply_code_action", "{\"id\":\"" + id + "\"}"));
        assertTrue(r.get("applied").asBoolean(), r.toString());
        assertTrue(bridge.calls.contains("plan h2"), bridge.calls.toString());
        assertTrue(isError(call(second, "apply_code_action", "{\"id\":\"" + id + "\"}")), "an id is used once");
    }

    @Test
    void anUnknownIdSaysToListAgain() throws Exception {
        ObjectNode r = call("apply_code_action", "{\"id\":\"a999999\"}");
        assertTrue(isError(r));
        assertTrue(r.at("/content/0/text").asText().contains("code_actions"), r.toString());
    }

    @Test
    void aDryRunOfAnActionKeepsItsId() throws Exception {
        String id = payload(call("code_actions", "{\"path\":\"/p/A.java\",\"line\":4}"))
                .get(0)
                .get("id")
                .asText();
        payload(call("apply_code_action", "{\"id\":\"" + id + "\",\"dry_run\":true}"));
        assertEquals(0, bridge.applied);
        assertTrue(payload(call("apply_code_action", "{\"id\":\"" + id + "\"}"))
                .get("applied")
                .asBoolean());
    }

    // --- planned changes --------------------------------------------------------------------------------------------

    @Test
    void aDryRunDescribesTheChangeAndAppliesNothing() throws Exception {
        bridge.command = "Add import";
        JsonNode r = payload(call("rename_symbol", AT + ",\"new_name\":\"sum\",\"dry_run\":true}"));
        assertFalse(r.get("applied").asBoolean());
        assertEquals("Rename to sum", r.get("change").asText());
        assertEquals(3, r.get("edits").asInt());
        assertEquals("/p/C.java", r.get("files").get(1).get("path").asText());
        assertEquals("Add import", r.get("runs_command").asText());
        assertFalse(r.get("asks_user").asBoolean());
        assertEquals(0, bridge.applied);
        assertEquals(0, bridge.reviewed);
    }

    @Test
    void withoutApprovalTheChangeIsAppliedAtOnce() throws Exception {
        JsonNode r = payload(call("rename_symbol", AT + ",\"new_name\":\"sum\"}"));
        assertTrue(r.get("applied").asBoolean());
        assertEquals("Rename to sum: done.", r.get("summary").asText());
        assertEquals(1, bridge.applied);
        assertEquals(0, bridge.reviewed);
        assertNull(bridge.appliedKept);
    }

    @Test
    void anEmptyNewNameIsAnError() throws Exception {
        assertTrue(isError(call("rename_symbol", AT + ",\"new_name\":\"  \"}")));
        assertEquals(0, bridge.applied);
    }

    @Test
    void withApprovalTheWindowIsAskedAndARejectionChangesNothing() throws Exception {
        bridge.approval = true;
        bridge.review = new McpBridge.ChangeReview("rejected", null, "");
        ObjectNode r = call("format_buffer", "{\"path\":\"/p/A.java\",\"start_line\":2,\"end_line\":5}");
        assertTrue(isError(r));
        assertTrue(r.at("/content/0/text").asText().contains("rejected"), r.toString());
        assertEquals(1, bridge.reviewed);
        assertEquals(0, bridge.applied);
        assertTrue(bridge.calls.contains("format 2-5"), bridge.calls.toString());
    }

    @Test
    void theFilesTheUserLeftOutAreNotApplied() throws Exception {
        bridge.approval = true;
        bridge.review = new McpBridge.ChangeReview("accepted", List.of("/p/A.java"), "");
        JsonNode r = payload(call("rename_symbol", AT + ",\"new_name\":\"sum\"}"));
        assertTrue(r.get("applied").asBoolean());
        assertEquals(1, r.get("left_out_by_user").asInt());
        assertEquals(List.of("/p/A.java"), bridge.appliedKept);
    }

    @Test
    void aChangeThatWaitsForTheUserRunsAsATaskUnlessItOnlyPreviews() throws Exception {
        bridge.approval = true;
        assertTrue(tools.waitsForUser(M.readTree("{\"name\":\"rename_symbol\",\"arguments\":{}}")));
        assertFalse(tools.waitsForUser(M.readTree("{\"name\":\"rename_symbol\",\"arguments\":{\"dry_run\":true}}")));
        bridge.approval = false;
        assertFalse(tools.waitsForUser(M.readTree("{\"name\":\"apply_code_action\",\"arguments\":{}}")));
        assertTrue(McpTasks.TOOLS.contains("format_buffer"));
    }

    // --- an ADE chat: its card, its mode (D2, D3) ---------------------------------------------------------------

    @Test
    void anAdeChatIsAskedOnItsCardNotInAWindow() throws Exception {
        bridge.approval = true;
        Card card = new Card();
        McpTools ade = tools.forChat(new McpChats.Chat("p", card), null);
        assertTrue(payload(call(ade, "rename_symbol", AT + ",\"new_name\":\"sum\"}"))
                .get("applied")
                .asBoolean());
        assertEquals(1, card.asked);
        assertEquals(0, bridge.reviewed);
        card.answer = McpChats.EDIT_REJECTED;
        assertTrue(isError(call(ade, "rename_symbol", AT + ",\"new_name\":\"sum\"}")));
        assertEquals(1, bridge.applied);
    }

    @Test
    void inAutoModeATextChangeIsAppliedButOneThatMovesFilesIsStillAsked() throws Exception {
        bridge.approval = true;
        Card card = new Card();
        card.mode = "auto";
        McpTools ade = tools.forChat(new McpChats.Chat("p", card), null);
        payload(call(ade, "rename_symbol", AT + ",\"new_name\":\"sum\"}"));
        assertEquals(0, card.asked, "Auto edits without asking");
        bridge.movesFiles = true;
        payload(call(ade, "rename_symbol", AT + ",\"new_name\":\"Sum\"}"));
        assertEquals(1, card.asked, "a file move asks (D3)");
        card.mode = "bypassPermissions";
        payload(call(ade, "rename_symbol", AT + ",\"new_name\":\"Total\"}"));
        assertEquals(1, card.asked, "a mode that asks about nothing does not ask");
        assertEquals(3, bridge.applied);
    }

    /**
     * 2027-01-01: in an Ask chat these three were asked about twice, on the Claude Code CLI's permission card and then
     * on Editora's. The CLI's card is skipped exactly when {@link McpChats#asksItself} says Editora asks, so that has
     * to agree with what each tool really does: too few and the user is asked twice, too many and not at all.
     */
    @Test
    void theAgentsCardIsSkippedExactlyWhenEditoraShowsItsOwn() throws Exception {
        for (boolean setting : new boolean[] {true, false}) {
            for (String mode : Arrays.asList("ask", "default", "plan", null, "edit", "auto", "bypassPermissions")) {
                for (boolean dryRun : new boolean[] {false, true}) {
                    for (String tool : List.of("rename_symbol", "apply_code_action", "format_buffer")) {
                        bridge.approval = setting;
                        Card card = new Card();
                        card.mode = mode;
                        McpTools ade = tools.forChat(new McpChats.Chat("p", card), null);
                        ObjectNode r = call(ade, tool, arguments(ade, tool, dryRun));
                        String which = tool + " in " + mode + ", setting " + setting + ", dry run " + dryRun;
                        assertFalse(isError(r), which + ": " + r);
                        assertEquals(card.asked == 1, McpChats.asksItself(tool, dryRun, setting, true, mode), which);
                    }
                }
            }
        }
        assertTrue(McpChats.asksItself("rename_symbol", false, true, false, "auto"), "outside the ADE: the setting");
    }

    private String arguments(McpTools on, String tool, boolean dryRun) throws Exception {
        String dry = ",\"dry_run\":" + dryRun + "}";
        return switch (tool) {
            case "rename_symbol" -> AT + ",\"new_name\":\"sum\"" + dry;
            case "format_buffer" -> "{\"path\":\"/p/A.java\"" + dry;
            default ->
                "{\"id\":\""
                        + payload(call(on, "code_actions", AT + "}"))
                                .at("/0/id")
                                .asText() + "\"" + dry;
        };
    }

    @Test
    void asksNothingIsOnlyTheModesThatAskAboutNothing() {
        assertTrue(McpChats.asksNothing("bypassPermissions"));
        assertTrue(McpChats.asksNothing("yolo"));
        assertTrue(McpChats.asksNothing("full-access"));
        assertFalse(McpChats.asksNothing("auto"));
        assertFalse(McpChats.asksNothing("acceptEdits"));
        assertFalse(McpChats.asksNothing(null));
    }
}
