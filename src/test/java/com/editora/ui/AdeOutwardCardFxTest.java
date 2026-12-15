package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.AcpJson;
import com.editora.agent.AgentOutward;
import com.editora.agent.FakeAcpAgent;
import com.editora.agent.PermissionScopes;
import com.editora.io.PathKeys;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The outward gate in the ADE (H5 of docs/ade-harness-wants.md, D4): an ACP agent's request to run an outward command
 * becomes an outward card in the decision dock, in the agent's mode that edits unasked and over a project rule that
 * would have let the command through; Reject is sent as a reject; "Always allow" that class in the project keeps the
 * class's rule, after which the next one is allowed unasked; and an outward command an agent ran without asking is
 * flagged in the turn. The Claude Code CLI's own gate (its Bash hook, in Auto mode) is ClaudeCodeAgentTest's.
 */
@Tag("fx")
class AdeOutwardCardFxTest {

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
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private static List<AcpJson.PermissionRequest> asked(TranscriptModel t) {
        return t.entries().stream()
                .filter(e -> e instanceof TranscriptEvent.Permission)
                .map(e -> ((TranscriptEvent.Permission) e).request())
                .toList();
    }

    private static String agentText(TranscriptModel t) {
        StringBuilder sb = new StringBuilder();
        for (TranscriptEvent e : t.entries()) {
            if (e instanceof TranscriptEvent.AgentText a) {
                sb.append(a.text());
            }
        }
        return sb.toString();
    }

    /** Answers the waiting card with its first option of {@code kind}, once the card's grace period is over. */
    private static void answer(AdeSessions sessions, String id, String kind) throws Exception {
        Await.until(
                () -> onFx(() -> {
                    TranscriptModel transcript = sessions.chat(id).transcript();
                    AdeTranscript view = sessions.view();
                    if (transcript.pendingPermissions() > 0 && view != null) {
                        view.answerPermission(kind);
                    }
                    return transcript.pendingPermissions() == 0;
                }),
                "the outward card answered " + kind);
    }

    @Test
    void anOutwardCommandIsACardInEveryModeAndItsAnswersHold() throws Exception {
        Path project = Files.createDirectories(dir.resolve("project"));
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            // A kept rule that would let any push through unasked: the gate does not take it.
            s.addAgentAllowRule(PathKeys.key(project), "shell:git push");
            shared.getTrustStore().trust(project);
        });
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> {
                    AdeController ade = fx.ade();
                    return ade != null
                            && ade.isBuilt()
                            && ade.content() instanceof AdeSessions s
                            && s.catalog() != null;
                }),
                "the ADE window built and its session list read");
        AdeSessions sessions =
                FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
        FxTestSupport.runOnFx(() -> {
            // "code": the fake agent's mode that edits without asking, as Auto does.
            sessions.askNewSession = folders -> Optional.of(new AdeNewSessionDialog.Request(
                    project,
                    AcpAgentRegistry.AgentDef.CLAUDE,
                    "Push it #outwardask",
                    false,
                    "",
                    "",
                    null,
                    "code",
                    List.of(),
                    null));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String id = FxTestSupport.callOnFx(sessions::shownId);
        assertNotNull(id);
        Await.until(
                () -> onFx(() -> sessions.chat(id) != null
                        && sessions.chat(id).transcript().pendingPermissions() > 0),
                "the push to main is asked about, over the kept rule");

        String title = AgentOutward.MARK + " " + tr("agent.outward.title", AgentOutward.label(AgentOutward.Kind.PUSH));
        FxTestSupport.runOnFx(() -> {
            AcpJson.PermissionRequest card =
                    asked(sessions.chat(id).transcript()).getLast();
            assertEquals(title, card.title());
            List<String> kinds =
                    card.options().stream().map(AcpJson.PermissionOption::kind).toList();
            assertFalse(kinds.contains("allow_always"), "no standing allow of the agent's: " + kinds);
            assertTrue(
                    card.options().stream().anyMatch(o -> o.optionId().equals(AgentOutwardCards.ALWAYS_OPTION)),
                    "Always allow the class in this project is offered");
        });
        Await.until(
                () -> onFx(() -> sessions.view() != null
                        && sessions.view().dock().metaText().contains(title)),
                "the decision dock says it is an outward action");

        // Reject: the agent hears its reject.
        answer(sessions, id, "reject_once");
        Await.until(
                () -> onFx(() -> agentText(sessions.chat(id).transcript()).contains("\"optionId\":\"no\"")),
                "the agent got the reject");
        Await.until(() -> onFx(() -> !sessions.chat(id).transcript().busy()), "the turn ended");

        // Always allow pushes to other branches in this project: the class's rule is kept, the agent allowed once.
        FxTestSupport.runOnFx(() -> sessions.send("Again #outwardask"));
        Await.until(() -> onFx(() -> sessions.chat(id).transcript().pendingPermissions() > 0), "asked again");
        answer(sessions, id, PermissionScopes.ALWAYS_KIND);
        Await.until(
                () -> onFx(() -> agentText(sessions.chat(id).transcript()).contains("\"optionId\":\"once\"")),
                "the agent got its one-time allow");
        assertTrue(FxTestSupport.callOnFx(() ->
                fx.shared.getSettings().agentAlwaysAllows(PathKeys.key(project), AgentOutward.Kind.PUSH.ruleKey())));
        Await.until(() -> onFx(() -> !sessions.chat(id).transcript().busy()), "the turn ended");

        // The class is allowed now: the next one is answered unasked.
        int cards = FxTestSupport.callOnFx(
                () -> asked(sessions.chat(id).transcript()).size());
        FxTestSupport.runOnFx(() -> sessions.send("Once more #outwardask"));
        Await.until(
                () -> onFx(() -> !sessions.chat(id).transcript().busy()
                        && agentText(sessions.chat(id).transcript()).split("\"optionId\":\"once\"", -1).length == 3),
                "allowed unasked");
        assertEquals(
                cards,
                (int) FxTestSupport.callOnFx(
                        () -> asked(sessions.chat(id).transcript()).size()),
                "no new card");

        // An outward command the agent ran without asking is flagged in the turn.
        FxTestSupport.runOnFx(() -> sessions.send("Release #outwardran"));
        String flag = AgentOutward.MARK + " "
                + tr("agent.outward.unasked", AgentOutward.label(AgentOutward.Kind.FORGE), "gh release create v1.0.0");
        Await.until(
                () -> onFx(() -> sessions.chat(id).transcript().entries().stream()
                        .anyMatch(e ->
                                e instanceof TranscriptEvent.Line l && l.text().equals(flag))),
                "the unasked release is flagged");
    }
}
