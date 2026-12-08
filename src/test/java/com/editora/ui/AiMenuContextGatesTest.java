package com.editora.ui;

import java.util.Set;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The AI menu's rows are grayed when they have nothing to act on (no selection, no problem at the caret, no agent
 * turn running, no agent changes…) and lit when they do — while the AI switches are on. Before this, every AI row
 * was lit whenever AI was on, and choosing one only said on the status line why it could not run.
 */
class AiMenuContextGatesTest {

    /** Every feature on: what is grayed here is grayed for the context, not for a switched-off feature. */
    private static final Chrome.PaletteGates ALL_ON = new Chrome.PaletteGates(
            true, true, true, true, true, true, true, true, Set.of(), true, true, true, true, true, true, true, true,
            true, true, true, true, true, true, true, true, true, true, true, true, false);

    /** A plain editable file, caret on a name, nothing selected, no problem, nothing running, no agent changes. */
    private static final Chrome.AiContext IDLE = new Chrome.AiContext(
            true, true, false, false, true, false, false, false, false, false, false, false, false);

    /** Everything an AI row could want. */
    private static final Chrome.AiContext BUSY =
            new Chrome.AiContext(true, true, true, true, true, true, true, true, true, true, true, true, true);

    private static Chrome.PaletteContext ctx(boolean buffer, boolean repo, boolean selection, Chrome.AiContext ai) {
        return new Chrome.PaletteContext(
                buffer, repo, false, false, false, false, false, false, false, true, false, false, buffer, selection,
                false, false, false, false, false, false, null, ai);
    }

    private static @Nullable String reason(String id, Chrome.PaletteContext c) {
        Chrome.DisabledReason r = Chrome.disabledReason(id, ALL_ON, c);
        return r == null ? null : r.messageKey();
    }

    @Test
    void selectionActionsGrayWithoutASelection() {
        Chrome.PaletteContext none = ctx(true, true, false, IDLE);
        Chrome.PaletteContext some = ctx(true, true, true, IDLE);
        for (String id : new String[] {
            "ai.explainSelection", "ai.reviewSelection", "ai.generateTests", "ai.rewriteSelection",
            "ai.simplifySelection", "ai.addTypes", "ai.convertSelection", "ai.addDocs"
        }) {
            assertEquals("palette.disabled.needsSelection", reason(id, none), id);
            assertNull(reason(id, some), id);
        }
    }

    @Test
    void rewritesGrayInAReadOnlyFileButReadsStayLit() {
        Chrome.AiContext readOnly = new Chrome.AiContext(
                true, false, true, true, true, false, false, false, false, false, false, false, false);
        Chrome.PaletteContext c = ctx(true, true, true, readOnly);
        assertEquals("palette.disabled.readOnly", reason("ai.rewriteSelection", c));
        assertEquals("palette.disabled.readOnly", reason("ai.fixSelection", c));
        assertNull(reason("ai.explainSelection", c));
    }

    @Test
    void encryptedFileGraysEveryActionThatSendsItsText() {
        Chrome.AiContext encrypted = new Chrome.AiContext(
                false, true, true, true, true, false, false, false, false, false, false, false, false);
        Chrome.PaletteContext c = ctx(true, true, true, encrypted);
        for (String id : new String[] {"ai.explainSelection", "ai.fixSelection", "ai.explainError", "ai.suggestName"}) {
            assertEquals("palette.disabled.encryptedNoAi", reason(id, c), id);
        }
    }

    @Test
    void fixAndExplainErrorTakeAProblemAtTheCaretOrASelection() {
        Chrome.AiContext problem = new Chrome.AiContext(
                true, true, true, true, true, false, false, false, false, false, false, false, false);
        assertEquals(
                "palette.disabled.needsProblemOrSelection", reason("ai.fixSelection", ctx(true, true, false, IDLE)));
        assertEquals(
                "palette.disabled.needsProblemOrSelection", reason("ai.explainError", ctx(true, true, false, IDLE)));
        assertNull(reason("ai.fixSelection", ctx(true, true, false, problem)));
        assertNull(reason("ai.explainError", ctx(true, true, false, problem)));
        assertEquals(
                "palette.disabled.needsProblemAtCaret",
                reason("agent.fixProblemAtCaret", ctx(true, true, false, IDLE)));
        assertNull(reason("agent.fixProblemAtCaret", ctx(true, true, false, problem)));
    }

    @Test
    void endpointKeyAndCompletionModelGrayForAProviderThatSignsInOnItsOwn() {
        // AI-6: with the Claude Code CLI or Codex selected, Set API Key dropped the key silently and Set Endpoint
        // wrote the Anthropic endpoint
        Chrome.AiContext cli = new Chrome.AiContext(
                true, true, false, false, true, false, false, false, false, false, false, false, false, true);
        for (String id : new String[] {"ai.setEndpoint", "ai.setApiKey", "ai.setCompletionModel"}) {
            assertEquals("palette.disabled.aiProviderOwnsLogin", reason(id, ctx(true, true, false, cli)), id);
            assertEquals("palette.disabled.aiProviderOwnsLogin", reason(id, ctx(false, false, false, cli)), id);
            assertNull(reason(id, ctx(true, true, false, IDLE)), id);
        }
        assertNull(reason("ai.setModel", ctx(true, true, false, cli)), "the CLI takes a model");
        assertNull(reason("ai.testConnection", ctx(true, true, false, cli)));
    }

    @Test
    void noFileGraysTheBufferActions() {
        Chrome.PaletteContext c = ctx(false, true, false, IDLE);
        assertEquals("palette.disabled.needsBuffer", reason("ai.explainSelection", c));
        assertEquals("palette.disabled.needsBuffer", reason("ai.suggestName", c));
        assertEquals("palette.disabled.needsBuffer", reason("agent.addSelection", c));
    }

    @Test
    void runningAndAnswerRowsFollowTheirState() {
        Chrome.PaletteContext idle = ctx(true, true, false, IDLE);
        Chrome.PaletteContext busy = ctx(true, true, false, BUSY);
        assertEquals("palette.disabled.needsAiRunning", reason("ai.cancel", idle));
        assertEquals("palette.disabled.needsAgentTurn", reason("agent.stop", idle));
        assertEquals("palette.disabled.needsAgentAnswer", reason("agent.copyLastAnswer", idle));
        assertNull(reason("ai.cancel", busy));
        assertNull(reason("agent.stop", busy));
        assertNull(reason("agent.copyLastAnswer", busy));
    }

    @Test
    void agentChangeRowsGrayWithoutAgentChanges() {
        Chrome.PaletteContext idle = ctx(true, true, false, IDLE);
        Chrome.PaletteContext busy = ctx(true, true, false, BUSY);
        assertEquals("palette.disabled.needsAgentChanges", reason("agent.reviewChanges", idle));
        assertEquals("palette.disabled.needsAgentChanges", reason("agent.revertTurn", idle));
        assertEquals("palette.disabled.needsAgentChanges", reason("agent.reviewSinceLastReview", idle));
        assertEquals("palette.disabled.needsAgentReview", reason("agent.reviewNext", idle));
        assertEquals("palette.disabled.needsAgentChangesInFile", reason("agent.keepFile", idle));
        assertEquals("palette.disabled.needsAgentChangeHere", reason("agent.peekChange", idle));
        for (String id : new String[] {
            "agent.reviewChanges",
            "agent.revertTurn",
            "agent.reviewSinceLastReview",
            "agent.reviewNext",
            "agent.nextChange",
            "agent.keepFile",
            "agent.undoFile",
            "agent.peekChange",
            "agent.keepChange",
            "agent.undoChange"
        }) {
            assertNull(reason(id, busy), id);
        }
    }

    @Test
    void gitWritersNeedARepositoryAndDescriptionsAndSettingsStayLit() {
        Chrome.PaletteContext noRepo = ctx(false, false, false, IDLE);
        assertEquals("palette.disabled.needsRepo", reason("ai.generateCommitMessage", noRepo));
        assertEquals("palette.disabled.needsRepo", reason("ai.generatePrDescription", noRepo));
        assertEquals("palette.disabled.needsRepo", reason("agent.reviewUncommitted", noRepo));
        assertEquals("palette.disabled.needsRepo", reason("agent.reviewBranch", noRepo));
        assertNull(reason("agent.reviewUncommitted", ctx(false, true, false, IDLE)), "no agent turn needed");
        assertNull(reason("agent.reviewBranch", ctx(false, true, false, IDLE)));
        for (String id : new String[] {
            "ai.regexFromDescription",
            "ai.shellCommandFromDescription",
            "ai.setProvider",
            "ai.testConnection",
            "agent.newSession",
            "agent.resumeSession",
            "agent.selectModel"
        }) {
            assertNull(reason(id, noRepo), id);
        }
    }

    @Test
    void aContextThatSaysNothingAboutAiGraysNoAiRow() {
        assertNull(reason("agent.stop", Chrome.PaletteContext.all()));
        assertNull(reason("ai.cancel", Chrome.PaletteContext.all()));
    }

    @Test
    void everyNewReasonHasAnEnglishSentence() {
        for (String key : new String[] {
            "palette.disabled.readOnly",
            "palette.disabled.encryptedNoAi",
            "palette.disabled.needsProblemOrSelection",
            "palette.disabled.needsSymbol",
            "palette.disabled.needsAiRunning",
            "palette.disabled.needsProblemAtCaret",
            "palette.disabled.needsAgentTurn",
            "palette.disabled.needsAgentAnswer",
            "palette.disabled.needsAgentChanges",
            "palette.disabled.needsAgentReview",
            "palette.disabled.needsAgentChangesInFile",
            "palette.disabled.needsAgentChangeHere"
        }) {
            String sentence = com.editora.i18n.Messages.tr(key);
            org.junit.jupiter.api.Assertions.assertTrue(sentence.startsWith("Unavailable"), key + " → " + sentence);
        }
    }
}
