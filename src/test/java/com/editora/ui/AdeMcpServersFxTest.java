package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import javafx.scene.Node;
import javafx.scene.control.CheckBox;

import com.editora.agent.AcpAgentRegistry;
import com.editora.config.Settings;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The session's Tools popover (G17): the servers Claude Code reports with their state and a switch each, which asks the
 * CLI and reads the list again; another agent's "not reported"; a stopped agent's "not running"; and the line on
 * Editora's own tools.
 */
@Tag("fx")
class AdeMcpServersFxTest {

    private static final ObjectMapper M = new ObjectMapper();

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static final class Fake implements AdeMcpServers.Host, AdeMcpServers.Agent {
        AdeMcpServers.@Nullable Target target;
        final List<CompletableFuture<JsonNode>> statuses = new ArrayList<>();
        final List<String> toggles = new ArrayList<>();
        final List<CompletableFuture<JsonNode>> toggled = new ArrayList<>();
        final List<String> said = new ArrayList<>();

        @Override
        public AdeMcpServers.@Nullable Target shown() {
            return target;
        }

        @Override
        public String editoraLine(AdeMcpServers.Target session) {
            return "editora line";
        }

        @Override
        public @Nullable Node anchor() {
            return null;
        }

        @Override
        public void say(String text) {
            said.add(text);
        }

        @Override
        public synchronized CompletableFuture<JsonNode> status(AdeMcpServers.Target session) {
            CompletableFuture<JsonNode> f = new CompletableFuture<>();
            statuses.add(f);
            return f;
        }

        @Override
        public synchronized CompletableFuture<JsonNode> toggle(AdeMcpServers.Target session, String name, boolean on) {
            toggles.add(name + "=" + on);
            CompletableFuture<JsonNode> f = new CompletableFuture<>();
            toggled.add(f);
            return f;
        }
    }

    private static JsonNode servers(String notesState) throws Exception {
        return M.readTree("{\"mcpServers\":[{\"name\":\"editora\",\"status\":\"connected\"},"
                + "{\"name\":\"notes\",\"status\":\"" + notesState + "\",\"error\":\"Connection closed\"},"
                + "{\"name\":\"tracker\",\"status\":\"needs-auth\"},{\"status\":\"connected\"}]}");
    }

    @Test
    void claudeCodesServersShowWithAToggleThatAsksTheCli() throws Exception {
        Fake fake = new Fake();
        AdeMcpServers tools = FxTestSupport.callOnFx(() -> new AdeMcpServers(fake, fake, javafx.stage.Popup::new));
        fake.target = new AdeMcpServers.Target(null, AcpAgentRegistry.AgentDef.CLAUDE_CLI, true);
        FxTestSupport.runOnFx(() -> tools.load(fake.target));
        assertEquals(tr("ade.tools.asking"), FxTestSupport.callOnFx(tools::noteText));
        assertEquals("editora line", FxTestSupport.callOnFx(tools::editoraText));

        fake.statuses.getFirst().complete(servers("failed"));
        FxTestSupport.drainFx();
        assertEquals(
                List.of(
                        "editora | " + tr("ade.tools.state.connected") + " | on",
                        "notes | " + tr("ade.tools.state.failed") + " | on",
                        "tracker | " + tr("ade.tools.state.needs_auth") + " | on"),
                FxTestSupport.callOnFx(tools::rowsText),
                "a server with no name is skipped");
        assertEquals(tr("ade.tools.keptPerFolder"), FxTestSupport.callOnFx(tools::noteText), "says where it is kept");

        FxTestSupport.runOnFx(() -> {
            CheckBox notes = tools.toggleOf("notes");
            assertNotNull(notes);
            notes.fire();
        });
        assertEquals(List.of("notes=false"), fake.toggles);
        fake.toggled.getFirst().complete(M.createObjectNode());
        FxTestSupport.drainFx();
        assertEquals(tr("ade.tools.turnedOff", "notes"), fake.said.getLast());
        assertEquals(2, fake.statuses.size(), "the list is read again");
        fake.statuses.get(1).complete(servers("disabled"));
        FxTestSupport.drainFx();
        assertEquals(
                "notes | " + tr("ade.tools.state.disabled") + " | off",
                FxTestSupport.callOnFx(tools::rowsText).get(1));

        // A toggle the CLI refuses puts the switch back.
        FxTestSupport.runOnFx(() -> tools.toggleOf("tracker").fire());
        fake.toggled.get(1).completeExceptionally(new java.io.IOException("no such server"));
        FxTestSupport.drainFx();
        assertTrue(FxTestSupport.callOnFx(() -> tools.toggleOf("tracker").isSelected()), "back on");
        assertEquals(tr("ade.tools.toggleFailed", "tracker", "no such server"), fake.said.getLast());
    }

    @Test
    void otherAgentsAndStoppedAgentsSaySo() throws Exception {
        Fake fake = new Fake();
        AdeMcpServers tools = FxTestSupport.callOnFx(() -> new AdeMcpServers(fake, fake, javafx.stage.Popup::new));
        FxTestSupport.runOnFx(tools::open);
        assertEquals(tr("ade.session.noneOpen"), fake.said.getLast(), "no session shown");

        AdeMcpServers.Target gemini = new AdeMcpServers.Target(null, AcpAgentRegistry.AgentDef.GEMINI, true);
        FxTestSupport.runOnFx(() -> tools.load(gemini));
        fake.statuses.getFirst().completeExceptionally(new java.io.IOException("Method not found"));
        FxTestSupport.drainFx();
        assertEquals(
                tr("ade.tools.notReported", AcpAgentRegistry.AgentDef.GEMINI.displayName()),
                FxTestSupport.callOnFx(tools::noteText));

        AdeMcpServers.Target stopped = new AdeMcpServers.Target(null, AcpAgentRegistry.AgentDef.CLAUDE_CLI, false);
        FxTestSupport.runOnFx(() -> tools.load(stopped));
        assertEquals(tr("ade.tools.notRunning"), FxTestSupport.callOnFx(tools::noteText));
        assertEquals(1, fake.statuses.size(), "a stopped agent is not asked");

        AdeMcpServers.Target codex = new AdeMcpServers.Target(null, AcpAgentRegistry.AgentDef.CODEX, true);
        FxTestSupport.runOnFx(() -> tools.load(codex));
        fake.statuses.get(1).complete(servers("connected"));
        FxTestSupport.drainFx();
        assertTrue(FxTestSupport.callOnFx(tools::rowsText).getFirst().endsWith(" | -"), "no switch for another agent");
    }

    @Test
    void editorasOwnLineSaysWhetherTheAgentHasItsTools() {
        Settings s = new Settings();
        s.setMcpSupport(true);
        s.setAgentEditoraTools(true);
        assertEquals(
                tr("ade.tools.editora.on"),
                AdeSessionFoldersHost.Tools.editoraLine(AcpAgentRegistry.AgentDef.CLAUDE_CLI, s));
        assertEquals(
                tr("ade.tools.editora.builtIn"),
                AdeSessionFoldersHost.Tools.editoraLine(AcpAgentRegistry.AgentDef.EDITORA, s));
        s.setAgentEditoraTools(false);
        assertEquals(
                tr("ade.tools.editora.off"),
                AdeSessionFoldersHost.Tools.editoraLine(AcpAgentRegistry.AgentDef.CLAUDE_CLI, s));
        s.setMcpSupport(false);
        assertEquals(
                tr("ade.tools.editora.off"),
                AdeSessionFoldersHost.Tools.editoraLine(AcpAgentRegistry.AgentDef.CLAUDE_CLI, s),
                "MCP off no longer decides it: the chats' own setting does (H1)");
        s.setAgentEditoraTools(true);
        assertEquals(
                tr("ade.tools.editora.on"),
                AdeSessionFoldersHost.Tools.editoraLine(AcpAgentRegistry.AgentDef.CLAUDE_CLI, s),
                "MCP off, the chats' tools on: given, through the server for the chats alone");
        assertEquals(AdeMcpServers.State.NEEDS_AUTH, AdeMcpServers.State.of("needs-auth"));
        assertEquals(AdeMcpServers.State.UNKNOWN, AdeMcpServers.State.of("brand-new"));
        assertEquals(0, AdeMcpServers.parse(null).size());
    }

    /**
     * Before: the popover's box carried only {@code hover-card}, a class no sheet styles, so a Popup (which draws
     * nothing of its own) showed its text on nothing, unreadable in a dark theme. Both ADE popovers draw the paper
     * with a hairline ring.
     */
    @Test
    void theToolsAndContextPopoversDrawTheirOwnSurface() throws Exception {
        Fake fake = new Fake();
        FxTestSupport.runOnFx(() -> {
            AdeMcpServers tools = new AdeMcpServers(fake, fake, javafx.stage.Popup::new);
            AdeContextPopover context = new AdeContextPopover(javafx.stage.Popup::new);
            for (javafx.scene.layout.Region box : List.of(tools.box, context.box)) {
                javafx.scene.Scene scene = new javafx.scene.Scene(new javafx.scene.layout.StackPane(box), 400, 300);
                scene.getStylesheets().setAll(AdeChrome.sheets());
                box.applyCss();
                javafx.scene.layout.Background ground = box.getBackground();
                assertNotNull(ground, box.getStyleClass() + " has a background");
                assertTrue(
                        ground.getFills().stream()
                                .anyMatch(f -> f.getFill() instanceof javafx.scene.paint.Color c && c.getOpacity() > 0),
                        box.getStyleClass() + " fills it");
                assertNotNull(box.getBorder(), box.getStyleClass() + " has a hairline ring");
            }
        });
    }
}
