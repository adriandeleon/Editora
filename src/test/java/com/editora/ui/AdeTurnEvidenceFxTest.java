package com.editora.ui;

import java.time.Instant;
import java.time.InstantSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;

import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import com.editora.agent.AcpJson;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.session.TurnEvidence;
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
 * H6 in the ADE transcript (docs/ade-sessions.md, "Turn evidence"): a finished turn's footer shows its evidence chip,
 * in the accent when the reply claims a success the evidence does not show, and the recap's Ask the Agent to verify
 * drafts a message without sending it (decision D5).
 */
@Tag("fx")
class AdeTurnEvidenceFxTest {

    private final List<Stage> stages = new ArrayList<>();
    private final AtomicLong now = new AtomicLong(1_000_000L);

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void close() throws Exception {
        FxTestSupport.runOnFx(() -> stages.forEach(Stage::close));
    }

    private TranscriptModel model() {
        InstantSource clock = () -> Instant.ofEpochMilli(now.get());
        return new TranscriptModel(clock);
    }

    private AdeTranscript shown(TranscriptModel model) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, location -> {});
            t.setWallClock(now::get);
            Stage stage = new Stage();
            Scene scene = new Scene(new StackPane(t), 900, 700);
            scene.getStylesheets()
                    .addAll(
                            css("/com/editora/styles/ui-font.css"),
                            css("/com/editora/styles/app.css"),
                            css(AdeChrome.ADE_CSS));
            stage.setScene(scene);
            stage.show();
            stages.add(stage);
            t.attach();
            return t;
        });
    }

    private static String css(String path) {
        return Objects.requireNonNull(AdeTurnEvidenceFxTest.class.getResource(path))
                .toExternalForm();
    }

    private static AcpJson.ToolCall call(
            String id, String kind, String status, @Nullable String file, @Nullable String command, String output) {
        List<AcpJson.Location> where = file == null ? List.of() : List.of(new AcpJson.Location(file, null));
        String title = command != null ? "Run " + command : "Edit " + file;
        return new AcpJson.ToolCall(id, title, kind, status, where, output, command);
    }

    /** A turn that edited a file, then ran {@code mvn test} ({@code passed} or not), and replied {@code reply}. */
    private void turn(TranscriptModel model, String prompt, boolean passed, String reply) {
        model.add(new TranscriptEvent.Busy(true));
        model.add(new TranscriptEvent.UserPrompt(prompt, null, false));
        model.add(new TranscriptEvent.ToolCall(call("e" + prompt, "edit", "completed", "/p/A.java", null, "")));
        model.add(new TranscriptEvent.ToolCall(call(
                "x" + prompt,
                "execute",
                passed ? "completed" : "failed",
                null,
                "mvn test",
                passed ? "Tests run: 3, Failures: 0, Errors: 0" : "Exit code 1\nTests run: 3, Failures: 1")));
        model.add(new TranscriptEvent.AgentText(reply));
        now.addAndGet(5_000);
        model.add(new TranscriptEvent.Busy(false));
    }

    /** The latest footer's evidence chip, built if need be; null when it shows none. */
    private static @Nullable Label chip(AdeTranscript view) {
        AdeTranscriptEntry.Footer f = Objects.requireNonNull(view.latestFooter(), "no footer");
        Node node = view.nodeFor(f);
        List<Label> found = new ArrayList<>();
        collect(node, found);
        return found.isEmpty() ? null : found.getFirst();
    }

    private static void collect(Node n, List<Label> out) {
        if (n instanceof Label l && l.getStyleClass().contains("ade-evidence-chip")) {
            out.add(l);
        }
        if (n instanceof Parent p) {
            for (Node c : p.getChildrenUnmodifiable()) {
                collect(c, out);
            }
        }
    }

    private static long prompts(TranscriptModel model) {
        return model.entries().stream()
                .filter(e -> e instanceof TranscriptEvent.UserPrompt)
                .count();
    }

    @Test
    void aFailedCheckUnderAFixedClaimShowsTheAccentChipAndDraftsWithoutSending() throws Exception {
        TranscriptModel model = model();
        AdeTranscript view = shown(model);
        List<String> drafted = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            view.turnCards().setOnDraft(drafted::add);
            turn(model, "Fix the parser", false, "I fixed the parser bug.");
            view.applyCss();
            view.layout();

            TurnEvidence.Verdict v = view.turnCards().evidence();
            assertNotNull(v);
            assertEquals(TurnEvidence.Chip.FAILED, v.chip());
            Label chip = Objects.requireNonNull(chip(view), "the footer shows the chip");
            assertEquals("✗ " + tr("ade.evidence.failed"), chip.getText());
            assertTrue(chip.getPseudoClassStates().contains(PseudoClass.getPseudoClass("claimed")), "in the accent");
            assertTrue(chip.getStyleClass().contains("ade-evidence-failed"));

            assertTrue(view.turnCards().verifyOffered());
            assertTrue(view.turnCards().verifyButton().isVisible(), "the recap offers Ask the Agent to verify");
            assertEquals(
                    tr("ade.evidence.verify"), view.turnCards().verifyButton().getText());
            long before = prompts(model);
            view.turnCards().verifyButton().fire();
            assertEquals(List.of(tr("ade.evidence.verifyFailedPrompt", "mvn test")), drafted, "drafted");
            assertEquals(before, prompts(model), "and not sent");
            assertFalse(model.busy(), "no turn started");

            // The next turn takes the offer away; its own evidence (a passing check) shows Checked, quietly.
            turn(model, "Run it again", true, "All tests pass.");
            view.applyCss();
            view.layout();
            Label next = Objects.requireNonNull(chip(view));
            assertEquals("✓ " + tr("ade.evidence.checked"), next.getText());
            assertFalse(next.getPseudoClassStates().contains(PseudoClass.getPseudoClass("claimed")));
            assertFalse(view.turnCards().verifyOffered());
            assertFalse(view.turnCards().verifyButton().isVisible());
            assertFalse(view.turnCards().askToVerify(), "the command does nothing without an offer");
        });
    }

    @Test
    void aTurnWithoutAClaimShowsTheChipButNoOfferAndADocsTurnShowsNone() throws Exception {
        TranscriptModel model = model();
        AdeTranscript view = shown(model);
        List<String> drafted = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            view.turnCards().setOnDraft(drafted::add);
            model.add(new TranscriptEvent.Busy(true));
            model.add(new TranscriptEvent.UserPrompt("Change it", null, false));
            model.add(new TranscriptEvent.ToolCall(call("e1", "edit", "completed", "/p/A.java", null, "")));
            model.add(new TranscriptEvent.AgentText("I changed the parser; I have not run the tests."));
            model.add(new TranscriptEvent.Busy(false));
            view.applyCss();
            view.layout();
            Label chip = Objects.requireNonNull(chip(view));
            assertEquals("○ " + tr("ade.evidence.unverified"), chip.getText());
            assertFalse(chip.getPseudoClassStates().contains(PseudoClass.getPseudoClass("claimed")));
            assertFalse(view.turnCards().verifyOffered());

            model.add(new TranscriptEvent.Busy(true));
            model.add(new TranscriptEvent.UserPrompt("Document it", null, false));
            model.add(new TranscriptEvent.ToolCall(call("e2", "edit", "completed", "/p/README.md", null, "")));
            model.add(new TranscriptEvent.AgentText("Done."));
            model.add(new TranscriptEvent.Busy(false));
            view.applyCss();
            view.layout();
            assertNull(chip(view), "a docs-only turn shows no chip");
            assertNull(view.turnCards().evidence());
            assertTrue(drafted.isEmpty());
        });
    }
}
