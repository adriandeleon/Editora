package com.editora.ui;

import java.util.ArrayList;
import java.util.List;

import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Editora's own passphrase card: it stays up while the attempt runs, says a wrong passphrase in place and asks
 * again, closes on success without running the cancel hook, and runs it when closed any other way. The passphrase
 * reaches the attempt as characters and the field is emptied as soon as it is read.
 */
@Tag("fx")
class PassphrasePromptFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    /** An overlay in a scene of its own, as a window's is. */
    private static OverlayHost overlay() {
        StackPane root = new StackPane();
        new Scene(root, 800, 600);
        OverlayHost host = new OverlayHost();
        host.install(root);
        return host;
    }

    private static PasswordField field(Node card) {
        return (PasswordField) card.lookup(".password-field");
    }

    private static Button button(Node card, String text) {
        return card.lookupAll(".button").stream()
                .filter(n -> n instanceof Button b && text.equals(b.getText()))
                .map(n -> (Button) n)
                .findFirst()
                .orElseThrow(() -> new AssertionError("no " + text + " button"));
    }

    private static Label error(Node card) {
        return (Label) card.lookup(".overlay-form-error");
    }

    private static KeyEvent enter() {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false);
    }

    @Test
    void aWrongPassphraseIsSaidInPlaceAndTheRightOneClosesTheCard() throws Exception {
        FxTestSupport.runOnFx(() -> {
            OverlayHost host = overlay();
            List<String> typed = new ArrayList<>();
            List<PassphrasePrompt.Result> pending = new ArrayList<>();
            int[] cancelled = {0};
            PassphrasePrompt.show(
                    host,
                    "Unlock",
                    "Passphrase for notes.md.gpg",
                    "Editora asks, not GnuPG",
                    "Decrypt",
                    (passphrase, result) -> {
                        typed.add(new String(passphrase));
                        pending.add(result);
                    },
                    () -> cancelled[0]++);
            assertTrue(host.isShowing());
            Node card = OverlayDriver.card(host);
            assertTrue(card.getStyleClass().contains("encryption-passphrase"));
            assertTrue(card.lookupAll(".overlay-note").stream()
                    .anyMatch(n -> "Editora asks, not GnuPG".equals(((Label) n).getText())));
            Button ok = button(card, "Decrypt");
            assertTrue(ok.isDisabled(), "nothing typed: nothing to submit");

            field(card).setText("wrong");
            assertFalse(ok.isDisabled());
            ok.fire();
            assertEquals(List.of("wrong"), typed);
            assertEquals("", field(card).getText(), "the field is emptied as soon as it is read");
            assertTrue(field(card).isDisabled(), "no second submit while gpg runs");
            ProgressIndicator progress = (ProgressIndicator) card.lookup(".progress-indicator");
            assertTrue(progress.isVisible());

            // Enter while the attempt runs submits nothing (the field is empty and busy).
            Event.fireEvent(field(card), enter());
            assertEquals(1, typed.size());

            pending.getFirst().failed("Bad passphrase");
            pending.getFirst().done(); // a second report is ignored
            assertTrue(host.isShowing(), "a wrong passphrase keeps the card up");
            assertTrue(error(card).isVisible());
            assertEquals("Bad passphrase", error(card).getText());
            assertFalse(field(card).isDisabled());
            assertFalse(progress.isVisible());

            // Enter in the field submits again; this time it works.
            field(card).setText("right");
            Event.fireEvent(field(card), enter());
            assertEquals(List.of("wrong", "right"), typed);
            assertFalse(error(card).isVisible(), "the old error goes while the new attempt runs");
            pending.get(1).done();
            pending.get(1).failed("late"); // after done: ignored
            assertFalse(host.isShowing(), "success closes the card");
            assertEquals(0, cancelled[0], "closing after success is not a cancel");
        });
    }

    @Test
    void cancellingRunsTheCancelHookAndAFailureWithoutAReasonSaysNothing() throws Exception {
        FxTestSupport.runOnFx(() -> {
            OverlayHost host = overlay();
            int[] cancelled = {0};
            char[][] seen = {null};
            PassphrasePrompt.show(
                    host,
                    "Unlock",
                    "Passphrase for key",
                    null,
                    "Unlock",
                    (passphrase, result) -> {
                        seen[0] = passphrase.clone();
                        result.failed(null);
                    },
                    () -> cancelled[0]++);
            Node card = OverlayDriver.card(host);
            assertTrue(card.lookupAll(".overlay-note").isEmpty(), "no note line without a note");
            field(card).setText("abc");
            button(card, "Unlock").fire();
            assertArrayEquals("abc".toCharArray(), seen[0]);
            assertEquals("", error(card).getText());
            assertTrue(error(card).isVisible());

            // Enter on Cancel is Cancel, not a submit.
            field(card).setText("typed, then cancelled");
            Event.fireEvent(button(card, tr("dialog.cancel")), enter());
            assertFalse(host.isShowing());
            assertEquals(1, cancelled[0], "closed without success: the cancel hook runs");
            assertEquals("", field(card).getText(), "the typed passphrase does not stay in the closed card");
        });
    }

    @Test
    void noOverlayShowsNothing() throws Exception {
        FxTestSupport.runOnFx(() -> PassphrasePrompt.show(
                null,
                "t",
                "m",
                null,
                "OK",
                (p, r) -> {
                    throw new AssertionError("nothing to submit");
                },
                () -> {
                    throw new AssertionError("nothing to cancel");
                }));
    }
}
