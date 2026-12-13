package com.editora.ui;

import java.util.List;
import java.util.Map;

import com.editora.agent.AcpAgentRegistry;
import com.editora.claudecli.ClaudeCli;
import com.editora.config.Settings;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the ADE's mode and model chips show and offer, worked out from plain data ({@link AdeAgentChoices}). */
class AdeAgentChoicesTest {

    private static final AdeAgentChoices.Kind MODE = AdeAgentChoices.Kind.MODE;
    private static final AdeAgentChoices.Kind MODEL = AdeAgentChoices.Kind.MODEL;

    private static final List<AdeAgentChoices.Option> MODES = List.of(
            new AdeAgentChoices.Option("ask", "Ask", ""),
            new AdeAgentChoices.Option("edit", "Edit", ""),
            new AdeAgentChoices.Option("plan", "Plan", ""),
            new AdeAgentChoices.Option("auto", "Auto", ""));

    @Test
    void aLiveAgentOffersItsOwnListWithTheOneInForce() {
        AdeAgentChoices.State s = AdeAgentChoices.state(MODE, "Claude", true, MODES, "plan", true, List.of(), "auto");
        assertTrue(s.enabled());
        assertEquals("Plan", s.name());
        assertEquals("plan", s.current(), "the agent's mode, not the start choice");
        assertEquals(MODES, s.options());
        assertFalse(s.later());
        assertFalse(s.risky());
        assertTrue(AdeAgentChoices.state(MODE, "Claude", true, MODES, "auto", true, List.of(), null)
                .risky());
        assertEquals(
                tr("ade.choice.unlistedMode", "x-new"),
                AdeAgentChoices.state(MODE, "Claude", true, MODES, "x-new", true, List.of(), null)
                        .name(),
                "a mode the list lacks says it is the agent's, its id in brackets (U13)");
    }

    @Test
    void aLiveAgentWithNoListIsDisabledAndSaysSo() {
        AdeAgentChoices.State s = AdeAgentChoices.state(MODEL, "Gemini", true, List.of(), null, true, MODES, null);
        assertFalse(s.enabled());
        assertEquals(tr("ade.choice.noModels", "Gemini"), s.why());
    }

    @Test
    void anAgentNotRunningOffersWhatItLastOfferedAndThePickWaits() {
        AdeAgentChoices.State s = AdeAgentChoices.state(MODE, "Claude", false, List.of(), null, true, MODES, "edit");
        assertTrue(s.enabled());
        assertTrue(s.later());
        assertEquals("Edit", s.name());
        assertEquals("", s.options().getFirst().id(), "the agent's default comes first");
        assertEquals(tr("ade.choice.default"), s.options().getFirst().name());
        assertEquals(5, s.options().size());

        AdeAgentChoices.State gone =
                AdeAgentChoices.state(MODE, "Claude", false, List.of(), null, true, MODES, "removed");
        assertEquals("removed", gone.options().getLast().id(), "a start choice no longer listed stays, by its id");

        AdeAgentChoices.State nothingKnown =
                AdeAgentChoices.state(MODE, "Claude", false, List.of(), null, true, List.of(), null);
        assertFalse(nothingKnown.enabled());
        assertEquals(tr("ade.choice.noAgentModes", "Claude"), nothingKnown.why());

        AdeAgentChoices.State ideChat =
                AdeAgentChoices.state(MODE, "Claude", false, List.of(), null, false, MODES, null);
        assertFalse(ideChat.enabled(), "a chat an IDE window runs cannot keep a pick for later");
    }

    @Test
    void autoBypassYoloAndFullAccessSkipApprovalPromptsEditDoesNot() {
        for (String id : List.of("auto", "AUTO", "bypassPermissions", "yolo", "full-access")) {
            assertTrue(AdeAgentChoices.risky(id), id);
        }
        for (String id : List.of("ask", "default", "edit", "acceptEdits", "autoEdit", "plan", "code", "dontAsk")) {
            assertFalse(AdeAgentChoices.risky(id), id);
        }
        assertFalse(AdeAgentChoices.risky(null));
    }

    @Test
    void nextModeWrapsAndHasNothingToDoWithOneOrNone() {
        AdeAgentChoices.State plan = AdeAgentChoices.state(MODE, "C", true, MODES, "plan", true, List.of(), null);
        assertEquals("auto", AdeAgentChoices.next(plan).id());
        AdeAgentChoices.State auto = AdeAgentChoices.state(MODE, "C", true, MODES, "auto", true, List.of(), null);
        assertEquals("ask", AdeAgentChoices.next(auto).id(), "wraps");
        AdeAgentChoices.State unknown = AdeAgentChoices.state(MODE, "C", true, MODES, null, true, List.of(), null);
        assertEquals("ask", AdeAgentChoices.next(unknown).id());
        AdeAgentChoices.State waiting = AdeAgentChoices.state(MODE, "C", false, List.of(), null, true, MODES, null);
        assertEquals("ask", AdeAgentChoices.next(waiting).id(), "from the agent's default to its first mode");
        assertNull(AdeAgentChoices.next(
                AdeAgentChoices.state(MODE, "C", true, MODES.subList(0, 1), "ask", true, List.of(), null)));
        assertNull(
                AdeAgentChoices.next(AdeAgentChoices.state(MODE, "C", true, List.of(), null, true, List.of(), null)));
    }

    @Test
    void whatAnAgentOfferedIsKeptPerAgentAndTheClaudeCliHasItsModesBeforeItRan() {
        Settings settings = new Settings();
        assertEquals(List.of(), AdeAgentChoices.known(settings, AcpAgentRegistry.AgentDef.CLAUDE, MODE));
        List<AdeAgentChoices.Option> cli = AdeAgentChoices.known(settings, AcpAgentRegistry.AgentDef.CLAUDE_CLI, MODE);
        assertEquals(
                java.util.Arrays.stream(ClaudeCli.Mode.values()).map(m -> m.id).toList(),
                cli.stream().map(AdeAgentChoices.Option::id).toList());
        assertEquals(List.of(), AdeAgentChoices.known(settings, AcpAgentRegistry.AgentDef.CLAUDE_CLI, MODEL));

        java.util.LinkedHashMap<String, String> kept = new java.util.LinkedHashMap<>();
        kept.put("b", "Bee");
        kept.put("a", "");
        settings.getAdeKnownModes().put("claude", kept);
        assertEquals(
                List.of(new AdeAgentChoices.Option("b", "Bee", ""), new AdeAgentChoices.Option("a", "a", "")),
                AdeAgentChoices.known(settings, AcpAgentRegistry.AgentDef.CLAUDE, MODE),
                "in the agent's order; a blank name shows the id");

        settings.getAdeStartModes().put("claude", "b");
        settings.getAdeStartModels().put("claude", "opus");
        AdeNewSessionDialog.Offer offer = AdeAgentChoices.offer(settings, AcpAgentRegistry.AgentDef.CLAUDE);
        assertEquals("b", offer.mode());
        assertEquals("opus", offer.model());
        assertEquals(Map.of(), settings.getAdeKnownModels());
    }

    /** ADE review 2026-12-10, U13: a model the agent did not list says it is the agent's, as a mode does. */
    @Test
    void anUnlistedModelOrEffortIsNamedAsTheAgents() {
        assertEquals(
                tr("ade.choice.unlistedModel", "m9"),
                AdeAgentChoices.nameOf(AdeAgentChoices.Kind.MODEL, List.of(), "m9"));
        assertEquals(
                tr("ade.choice.unlistedEffort", "max"),
                AdeAgentChoices.nameOf(AdeAgentChoices.Kind.EFFORT, List.of(), "max"));
        assertEquals(tr("ade.choice.default"), AdeAgentChoices.nameOf(AdeAgentChoices.Kind.MODE, MODES, null));
    }

    /** The effort chip shows only for a live agent that offers levels. */
    @Test
    void theEffortStateNeedsALiveAgentThatOffersLevels() {
        List<AdeAgentChoices.Option> levels = List.of(new AdeAgentChoices.Option("low", "Low", ""));
        assertNull(AdeAgentChoices.effortState(false, levels, "low"), "not running: hidden");
        assertNull(AdeAgentChoices.effortState(true, List.of(), null), "none offered: hidden");
        AdeAgentChoices.State s = AdeAgentChoices.effortState(true, levels, "low");
        assertEquals(AdeAgentChoices.Kind.EFFORT, s.kind());
        assertEquals("Low", s.name());
        assertTrue(s.enabled());
        assertFalse(s.risky());
    }

    /** ADE review 2026-12-10, U13: the chip's menu says what the agent says of each choice, as the picker does. */
    @Test
    void aMenuRowCarriesTheAgentsDescription() {
        assertEquals(
                tr("ade.choice.item", "Model One", "fast"),
                AdeChoiceChip.itemText(new AdeAgentChoices.Option("m1", "Model One", "fast"), false));
        assertEquals("Plan", AdeChoiceChip.itemText(new AdeAgentChoices.Option("plan", "Plan", ""), false));
        assertEquals("Auto", AdeChoiceChip.itemText(new AdeAgentChoices.Option("auto", "Auto", "auto"), false));
        assertEquals(
                tr("ade.choice.item", tr("ade.choice.riskyItem", "Auto"), "no prompts"),
                AdeChoiceChip.itemText(new AdeAgentChoices.Option("auto", "Auto", "no prompts"), true));
    }
}
