package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.AcpJson;
import com.editora.agent.FakeAcpAgent;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An ADE session's proposed edit, end to end (2026-12-13): the session's agent calls {@code propose_edit} through its
 * relay and Editora's MCP server, as the Claude Code CLI does; the change waits on a card in the session's own
 * transcript (the decision dock), with the diff, Accept and Reject; Accept writes it, Reject changes nothing, and the
 * agent reads which. Before, the proposal opened as a tab in an IDE window, out of sight, and timed out after 4
 * minutes.
 */
@Tag("fx")
class AdeProposalCardFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        if (fx != null) {
            FxTestSupport.runOnFx(() -> {
                AdeController ade = fx.ade();
                if (ade != null) {
                    ade.saveForQuit();
                    ade.stage().close();
                }
            });
            fx.dispose();
        }
        assertNull(MainController.mcpServer, "no MCP server outlives the test");
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    /** Every {@code MCPCALL[[…]]} the chat's agent answered, in order. */
    private static List<String> calls(AdeSessions sessions, String id) {
        String text;
        try {
            text = FxTestSupport.callOnFx(() -> {
                StringBuilder out = new StringBuilder();
                for (TranscriptEvent e : sessions.chat(id).transcript().entries()) {
                    if (e instanceof TranscriptEvent.AgentText t) {
                        out.append(t.text());
                    }
                }
                return out.toString();
            });
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        Matcher m = Pattern.compile("MCPCALL\\[\\[(.*?)]](?!])", Pattern.DOTALL).matcher(text);
        List<String> out = new ArrayList<>();
        while (m.find()) {
            out.add(m.group(1));
        }
        return out;
    }

    /** The newest card waiting in chat {@code id}'s transcript. */
    private static TranscriptEvent.Permission awaitCard(AdeSessions sessions, String id, int count) throws Exception {
        AtomicReference<TranscriptEvent.Permission> card = new AtomicReference<>();
        Await.until(
                () -> onFx(() -> {
                    TranscriptModel t = sessions.chat(id).transcript();
                    if (t.pendingPermissions() == 0) {
                        return false;
                    }
                    int seen = 0;
                    for (TranscriptEvent e : t.entries()) {
                        if (e instanceof TranscriptEvent.Permission p) {
                            card.set(p);
                            seen++;
                        }
                    }
                    return seen == count;
                }),
                "proposal card " + count + " in " + id);
        return card.get();
    }

    private static String proposeCall(Path file, String oldText, String newText, String reason) {
        String path = file.toString().replace("\\", "\\\\");
        return "#mcpcall propose_edit {\"path\":\"" + path + "\",\"old_text\":\"" + oldText + "\",\"new_text\":\""
                + newText + "\",\"reason\":\"" + reason + "\"}";
    }

    @Test
    void aProposalWaitsOnTheSessionsCardAndAcceptWritesItAndRejectDoesNot() throws Exception {
        Path project = Files.createDirectories(dir.resolve("project")).toRealPath();
        Path file = Files.writeString(project.resolve("A.java"), "class A {\n  int a;\n  int b;\n}\n");
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            s.setMcpSupport(true);
            shared.getTrustStore().trust(project);
        });
        FxTestSupport.runOnFx(() -> fx.windowManager.lastWindowClosed = () -> {});
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> fx.ade() != null
                        && fx.ade().isBuilt()
                        && fx.ade().content() instanceof AdeSessions s
                        && s.catalog() != null),
                "the ADE window built and its session list read");
        AdeSessions sessions =
                FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, "#mcp"));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id);
        Await.until(
                () -> onFx(() -> sessions.chat(id).transcript().entries().stream()
                                .anyMatch(e -> e instanceof TranscriptEvent.AgentText t
                                        && t.text().contains("MCP[["))
                        && !sessions.chat(id).transcript().busy()),
                "the chat's first turn done");

        FxTestSupport.runOnFx(() -> sessions.send(proposeCall(file, "int a;", "int alpha;", "clearer name") + "\n"
                + proposeCall(file, "int b;", "int beta;", "also clearer")));

        // The first proposal waits on a card in the session: the agent's reason, the diff, Accept and Reject.
        TranscriptEvent.Permission first = awaitCard(sessions, id, 1);
        assertEquals(
                tr("ade.editProposal.titleWhy", "A.java", "clearer name"),
                first.request().title());
        assertEquals(
                List.of(tr("ade.editProposal.accept"), tr("ade.editProposal.reject")),
                first.request().options().stream()
                        .map(AcpJson.PermissionOption::name)
                        .toList());
        AcpJson.ToolCall call = first.request().toolCall();
        assertNotNull(call);
        assertEquals(file.toString(), call.diffs().getFirst().path());
        assertEquals(1, call.diffs().getFirst().added());
        assertEquals(1, call.diffs().getFirst().removed());
        assertEquals("class A {\n  int a;\n  int b;\n}\n", Files.readString(file), "nothing written before Accept");
        FxTestSupport.runOnFx(
                () -> sessions.chat(id).transcript().settlePermission(first.id(), AdeSessionTools.EDIT_ACCEPT_OPTION));

        // Accepted: written. The second one waits on its own card; Reject changes nothing.
        TranscriptEvent.Permission second = awaitCard(sessions, id, 2);
        assertEquals("class A {\n  int alpha;\n  int b;\n}\n", Files.readString(file));
        assertEquals(
                tr("ade.editProposal.titleWhy", "A.java", "also clearer"),
                second.request().title());
        FxTestSupport.runOnFx(
                () -> sessions.chat(id).transcript().settlePermission(second.id(), AdeSessionTools.EDIT_REJECT_OPTION));

        Await.until(() -> calls(sessions, id).size() == 2, "the agent's two calls answered");
        List<String> calls = calls(sessions, id);
        assertTrue(calls.get(0).replaceAll("\\s", "").contains("\"outcome\":\"accepted\""), calls.get(0));
        assertTrue(calls.get(1).replaceAll("\\s", "").contains("\"outcome\":\"rejected\""), calls.get(1));
        assertEquals("class A {\n  int alpha;\n  int b;\n}\n", Files.readString(file), "the rejected one unwritten");
    }
}
