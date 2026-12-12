package com.editora.ui;

import java.util.ArrayList;
import java.util.List;

import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The recap's buttons (docs/ade-transcript.md, "Recap buttons"): the agent's offer parsed from the end of its reply,
 * a reply button sending its text, an allowed command run, an unknown command shown as text and never run, and
 * Editora's own Review and Undo when the agent offers none.
 */
@Tag("fx")
class AdeRecapAskerFxTest {

    private final List<Stage> stages = new ArrayList<>();

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void close() throws Exception {
        FxTestSupport.runOnFx(() -> stages.forEach(Stage::close));
    }

    /** What the buttons did. */
    static final class Host implements AdeRecapAsker.Host {
        @Nullable
        String reply;

        final List<String> sent = new ArrayList<>();
        final List<String> ran = new ArrayList<>();
        final List<String> said = new ArrayList<>();
        /** Why a command cannot act now, by id; none by default. */
        final java.util.Map<String, String> blocked = new java.util.HashMap<>();

        @Override
        public @Nullable String unavailable(String id) {
            return blocked.get(id);
        }

        @Override
        public void say(String text) {
            said.add(text);
        }

        @Override
        public @Nullable String lastReply() {
            return reply;
        }

        @Override
        public void reply(String text) {
            sent.add(text);
        }

        @Override
        public boolean run(String id) {
            ran.add(id);
            return true;
        }
    }

    private static final String OFFER =
            "Done.\n\n<!-- editora:ask {\"question\": \"Run the tests now?\", \"buttons\": ["
                    + "{\"label\": \"Yes, run them\", \"reply\": \"Yes, run the tests.\"},"
                    + "{\"label\": \"Open Diff\", \"command\": \"tool.adeDiff\"},"
                    + "{\"label\": \"Third\", \"reply\": \"never\"}]} -->\n";

    @Test
    void theOfferAtTheEndOfTheReplyIsParsedToAQuestionAndTwoButtons() {
        AdeRecapAsker.Offer offer = AdeRecapAsker.parse(OFFER);
        assertEquals("Run the tests now?", offer.question());
        assertEquals(
                List.of(
                        new AdeRecapAsker.Button("Yes, run them", "Yes, run the tests.", null),
                        new AdeRecapAsker.Button("Open Diff", null, "tool.adeDiff")),
                offer.buttons(),
                "at most two");
    }

    @Test
    void onlyAWellFormedOfferThatEndsTheReplyCounts() {
        assertEquals(AdeRecapAsker.Offer.NONE, AdeRecapAsker.parse(null));
        assertEquals(AdeRecapAsker.Offer.NONE, AdeRecapAsker.parse("no offer here"));
        assertEquals(AdeRecapAsker.Offer.NONE, AdeRecapAsker.parse(OFFER + "\nand more text after it"));
        assertEquals(AdeRecapAsker.Offer.NONE, AdeRecapAsker.parse("<!-- editora:ask {not json} -->"));
        assertEquals(AdeRecapAsker.Offer.NONE, AdeRecapAsker.parse("<!-- a plain comment -->"));
        AdeRecapAsker.Offer longLabel =
                AdeRecapAsker.parse("<!-- editora:ask {\"buttons\": [{\"label\": \"" + "x".repeat(200) + "\"}]} -->");
        assertEquals(AdeRecapAsker.MAX_LABEL, longLabel.buttons().get(0).label().length(), "cut");
        assertEquals(
                longLabel.buttons().get(0).label(),
                longLabel.buttons().get(0).label().strip());
    }

    @Test
    void aReplyButtonSendsItsTextAndAnAllowedCommandRuns() {
        Host host = new Host();
        host.reply = OFFER;
        AdeTurnCards.Ask ask = new AdeRecapAsker(host).ask(recap(null));
        assertEquals("Run the tests now?", ask.question());
        ask.actions().get(0).run().run();
        ask.actions().get(1).run().run();
        assertEquals(List.of("Yes, run the tests."), host.sent);
        assertEquals(List.of("tool.adeDiff"), host.ran);
        assertTrue(AdeRecapAsker.ALLOWED.containsAll(List.of("tool.adeDiff", "tool.adePr", "tool.adeRunTest")));
    }

    /** C22, decision 7: a reply that is not its label is put in the composer, read before Enter sends it. */
    @Test
    void aReplyThatDiffersFromItsLabelGoesToTheComposerAndOneThatIsItsLabelSends() {
        Host host = new Host();
        List<String> drafted = new ArrayList<>();
        host.reply = OFFER;
        AdeTurnCards.Ask ask = new AdeRecapAsker(host, drafted::add).ask(recap(null));
        AdeTurnCards.Action yes = ask.actions().get(0);
        assertEquals(tr("ade.recap.draftHelp", "Yes, run the tests."), yes.help(), "its tooltip says what it sends");
        yes.run().run();
        assertEquals(List.of("Yes, run the tests."), drafted);
        assertTrue(host.sent.isEmpty(), "not sent unseen");

        host.reply = "<!-- editora:ask {\"buttons\": [{\"label\": \"Go on\", \"reply\": \"go ON\"}]} -->";
        AdeTurnCards.Action same =
                new AdeRecapAsker(host, drafted::add).ask(recap(null)).actions().get(0);
        same.run().run();
        assertEquals(List.of("go ON"), host.sent, "the label is what it sends (but for case and spaces): sent");
        assertTrue(AdeRecapAsker.sendsLabel("Yes", " yes "));
        assertFalse(AdeRecapAsker.sendsLabel("Yes", "Yes, and run the tests"));
    }

    @Test
    void anUnknownCommandIsShownAsTextAndNeverRun() {
        Host host = new Host();
        host.reply = "<!-- editora:ask {\"buttons\": [{\"label\": \"Delete it all\", \"command\": \"file.deleteAll\"},"
                + "{\"label\": \"Quit\", \"command\": \"app.quit\"}]} -->";
        AdeTurnCards.Ask ask = new AdeRecapAsker(host).ask(recap(null));
        for (AdeTurnCards.Action a : ask.actions()) {
            assertNull(a.run(), a.label() + " has nothing to run");
            assertTrue(a.help().contains(a.label().equals("Quit") ? "app.quit" : "file.deleteAll"));
        }
        assertTrue(host.ran.isEmpty());
    }

    @Test
    void withNoOfferTheRecapKeepsEditorasOwnReviewAndUndo() {
        Host host = new Host();
        host.reply = "All done. <!-- editora:ask {\"question\": \"Anything else?\"} -->";
        List<String> did = new ArrayList<>();
        TranscriptEvent.TurnActions actions = new TranscriptEvent.TurnActions(
                () -> did.add("keep"), () -> did.add("review"), () -> did.add("undo"), () -> did.add("save"));
        AdeTurnCards.Ask ask = new AdeRecapAsker(host).ask(recap(actions));
        assertEquals("Anything else?", ask.question(), "the agent's question with Editora's own buttons");
        assertEquals(
                List.of(tr("agent.summary.review"), tr("agent.summary.undo")),
                ask.actions().stream().map(AdeTurnCards.Action::label).toList());
        host.reply = "No offer.";
        assertNull(new AdeRecapAsker(host).ask(recap(null)).question());
        assertTrue(new AdeRecapAsker(host).ask(recap(null)).actions().isEmpty());
    }

    @Test
    void theBoxDrawsAnUnknownCommandAsTextAndAReplyAsAButtonThatSends() throws Exception {
        TranscriptModel model = new TranscriptModel();
        Host host = new Host();
        AdeTranscript view = FxTestSupport.callOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, location -> {});
            t.turnCards().setAsker(new AdeRecapAsker(new AdeRecapAsker.Host() {
                @Override
                public @Nullable String lastReply() {
                    return model.lastReply();
                }

                @Override
                public void reply(String text) {
                    host.reply(text);
                }

                @Override
                public boolean run(String id) {
                    return host.run(id);
                }
            }));
            Stage stage = new Stage();
            stage.setScene(new Scene(new StackPane(t), 900, 700));
            stage.show();
            stages.add(stage);
            t.attach();
            return t;
        });
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.UserPrompt("Fix it", null, false));
            model.add(new TranscriptEvent.Busy(true));
            model.add(
                    new TranscriptEvent.AgentText(
                            "Fixed. <!-- editora:ask {\"question\": \"Push it?\", \"buttons\": ["
                                    + "{\"label\": \"Yes, push\"}, {\"label\": \"Open Settings\", \"command\": \"settings.show\"}]} -->"));
            model.add(new TranscriptEvent.Busy(false));
            AdeTurnCards box = view.turnCards();
            assertEquals(AdeTurnCards.State.DONE, box.state());
            assertEquals("Push it?", box.questionText());
            List<Button> buttons = box.askButtons();
            assertEquals(
                    List.of("Yes, push"), buttons.stream().map(Button::getText).toList());
            assertEquals(List.of("Open Settings"), box.askOffered(), "shown as text, not a button");
            assertEquals(
                    tr("ade.recap.replyHelp", "Yes, push"),
                    com.editora.editor.ControlNames.tipText(buttons.get(0)),
                    "what it sends shows on hover (C22)");
            buttons.get(0).fire();
            assertEquals(List.of("Yes, push"), host.sent, "a reply with no text sends its label");
            assertTrue(host.ran.isEmpty());

            // The next turn's recap has the same counts; its own offer is still asked for.
            model.add(new TranscriptEvent.UserPrompt("Yes, push", null, false));
            model.add(new TranscriptEvent.Busy(true));
            model.add(new TranscriptEvent.AgentText("Pushed. <!-- editora:ask {\"question\": \"Open a PR?\", "
                    + "\"buttons\": [{\"label\": \"Open PR\", \"command\": \"tool.adePr\"}]} -->"));
            model.add(new TranscriptEvent.Busy(false));
            assertEquals("Open a PR?", box.questionText());
            box.askButtons().get(0).fire();
            assertEquals(List.of("tool.adePr"), host.ran);
        });
    }

    /**
     * Gap G3 (docs/ade-ccd-gaps-2026-12-11.md, decision 2): a recap button may open Commit, Open PR, Merge into Base,
     * Fix Checks, Archive and New Side Session, by their real command ids. Each runs that command, the one its menu
     * entry runs; it is labelled with Editora's own name for it, whatever the agent called it, and its tooltip says
     * what it opens. Before G3 every one of them was shown as text, never run.
     */
    @Test
    void eachActionRunsItsOwnCommandUnderEditorasOwnName() {
        assertEquals(
                java.util.Set.of(
                        "ade.commit",
                        "ade.openPr",
                        "ade.session.merge",
                        "ade.pr.fixChecks",
                        "ade.archiveSession",
                        "ade.newSideSession"),
                AdeRecapAsker.ACTIONS,
                "the real command ids of the window");
        assertTrue(AdeRecapAsker.ALLOWED.containsAll(AdeRecapAsker.ACTIONS));
        for (String id : AdeRecapAsker.ACTIONS) {
            Host host = new Host();
            host.reply = "Done. <!-- editora:ask {\"buttons\": [{\"label\": \"Run the tests\", \"command\": \"" + id
                    + "\"}]} -->";
            AdeTurnCards.Action a =
                    new AdeRecapAsker(host).ask(recap(null)).actions().get(0);
            assertEquals(AdeRecapAsker.actionLabel(id), a.label(), id + ": never the agent's label");
            assertEquals(tr("ade.recap.help." + id), a.help(), id + ": the tooltip says what it opens");
            assertNotNull(a.blocked(), id + " can be grayed");
            assertNull(a.blocked().get(), id + " can act");
            a.run().run();
            assertEquals(List.of(id), host.ran, id + " runs its own command");
            assertTrue(host.said.isEmpty());
        }
    }

    /** A command that cannot act now: its reason grays the button, and pressing it says why and runs nothing. */
    @Test
    void anActionThatCannotActNowSaysWhyAndRunsNothing() {
        Host host = new Host();
        host.reply = "<!-- editora:ask {\"buttons\": [{\"label\": \"Merge\", \"command\": \"ade.session.merge\"},"
                + "{\"label\": \"Fix\", \"command\": \"ade.pr.fixChecks\"}]} -->";
        host.blocked.put("ade.session.merge", tr("ade.back.noWorktree"));
        host.blocked.put("ade.pr.fixChecks", tr("ade.pr.fix.noPr"));
        AdeTurnCards.Ask ask = new AdeRecapAsker(host).ask(recap(null));
        for (AdeTurnCards.Action a : ask.actions()) {
            assertNotNull(a.blocked().get());
            a.run().run();
        }
        assertTrue(host.ran.isEmpty(), "nothing ran");
        assertEquals(List.of(tr("ade.back.noWorktree"), tr("ade.pr.fix.noPr")), host.said);
        host.blocked.clear(); // the reason went (the turn ended, a pull request appeared): it runs
        ask.actions().get(0).run().run();
        assertEquals(List.of("ade.session.merge"), host.ran);
    }

    /** Push and Cherry-pick, and anything else that moves or deletes, are not on the list: text, never run. */
    @Test
    void aCommandNotOnTheListStaysTextEvenWhenTheWindowHasIt() {
        Host host = new Host();
        host.reply = "<!-- editora:ask {\"buttons\": [{\"label\": \"Push\", \"command\": \"ade.session.push\"},"
                + "{\"label\": \"Delete\", \"command\": \"ade.deleteSession\"}]} -->";
        for (AdeTurnCards.Action a : new AdeRecapAsker(host).ask(recap(null)).actions()) {
            assertNull(a.run(), a.label());
        }
        assertTrue(host.ran.isEmpty());
    }

    /**
     * The box draws a blocked action as a button grayed, its tooltip the reason; pointed at again once the reason
     * went, it is drawn as it can act, and its tooltip says what it opens.
     */
    @Test
    void theBoxGraysABlockedActionWithItsReasonAndFreesItWhenTheReasonGoes() throws Exception {
        TranscriptModel model = new TranscriptModel();
        Host host = new Host();
        host.blocked.put("ade.commit", tr("ade.back.turnRunning"));
        AdeTranscript view = FxTestSupport.callOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, location -> {});
            t.turnCards().setAsker(new AdeRecapAsker(host));
            Stage stage = new Stage();
            stage.setScene(new Scene(new StackPane(t), 900, 700));
            stage.show();
            stages.add(stage);
            t.attach();
            return t;
        });
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.UserPrompt("Fix it", null, false));
            model.add(new TranscriptEvent.Busy(true));
            String reply = "Fixed. <!-- editora:ask {\"question\": \"Commit it?\", "
                    + "\"buttons\": [{\"label\": \"Ship it\", \"command\": \"ade.commit\"}]} -->";
            host.reply = reply;
            model.add(new TranscriptEvent.AgentText(reply));
            model.add(new TranscriptEvent.Busy(false));
            AdeTurnCards box = view.turnCards();
            Button commit = box.askButtons().get(0);
            String label = tr("ade.header.commit");
            assertEquals(label, commit.getText());
            assertTrue(commit.getPseudoClassStates().contains(javafx.css.PseudoClass.getPseudoClass("blocked")));
            assertFalse(commit.isDisabled(), "still a button: its tooltip shows and the keyboard reaches it");
            String why = tr("ade.recap.blocked", label, tr("ade.back.turnRunning"));
            assertEquals(why, com.editora.editor.ControlNames.tipText(commit));
            assertEquals(why, commit.getAccessibleHelp());
            assertEquals(tr("ade.back.turnRunning"), box.recapButtonBlocked(0), "the recap command grays too");
            commit.fire();
            assertTrue(host.ran.isEmpty());
            assertEquals(List.of(tr("ade.back.turnRunning")), host.said);

            host.blocked.clear();
            box.grayBlocked(); // as the pointer comes to the buttons
            assertFalse(commit.getPseudoClassStates().contains(javafx.css.PseudoClass.getPseudoClass("blocked")));
            assertEquals(tr("ade.recap.help.ade.commit"), com.editora.editor.ControlNames.tipText(commit));
            assertNull(box.recapButtonBlocked(0));
            assertTrue(box.pressRecapButton(0));
            assertEquals(List.of("ade.commit"), host.ran);
        });
    }

    private static AdeTurnCards.Recap recap(TranscriptEvent.@Nullable TurnActions actions) {
        return new AdeTurnCards.Recap(false, 0, 0, actions == null ? 0 : 1, 0, 0, actions, null);
    }
}
