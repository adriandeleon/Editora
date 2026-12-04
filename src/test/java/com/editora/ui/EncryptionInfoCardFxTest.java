package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.VBox;

import com.editora.editor.crypto.EncryptionState;
import com.editora.editor.crypto.EncryptionState.Recipient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The card the encryption chip opens: who can read the file, with a pill for each person's key, the file's format,
 * signature and pending change, and the three actions, which close the card first and move with Up and Down.
 */
@Tag("fx")
class EncryptionInfoCardFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    /** Every label's text in the card, top to bottom (a button's too). */
    private static List<String> texts(Node node) {
        List<String> out = new ArrayList<>();
        collect(node, out);
        return out;
    }

    private static void collect(Node node, List<String> out) {
        if (node instanceof Labeled l) {
            out.add(l.getText());
        } else if (node instanceof Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) {
                collect(child, out);
            }
        }
    }

    private static List<Button> buttons(Node node) {
        List<Button> out = new ArrayList<>();
        collectButtons(node, out);
        return out;
    }

    private static void collectButtons(Node node, List<Button> out) {
        if (node instanceof Button b) {
            out.add(b);
        } else if (node instanceof Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) {
                collectButtons(child, out);
            }
        }
    }

    private static boolean hasPill(Node card, String text, String variant) {
        return card.lookupAll(".encryption-pill").stream()
                .anyMatch(n -> n instanceof Label l
                        && text.equals(l.getText())
                        && l.getStyleClass().contains(variant));
    }

    @Test
    void aPublicKeyFileListsItsReadersWithTheirKeysStateAndTheFileFacts() throws Exception {
        List<String> ran = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            EncryptionState state = new EncryptionState(
                    EncryptionState.Mode.PUBLIC_KEY,
                    List.of(
                            new Recipient("AAAA1111BBBB2222CCCC3333", "Ada", "ada@example.com", true, true, true),
                            new Recipient("DDDD4444EEEE5555FFFF6666", "Bob", "bob@example.com", false, false, true),
                            new Recipient("0123456789ABCDEF0123456789ABCDEF", "", "", false, false, false)),
                    true);
            state.setSignature("Signed by Ada");
            state.changeRecipients(EncryptionState.Mode.PUBLIC_KEY, state.recipients(), null);
            VBox card = EncryptionViews.infoCard(
                    state,
                    new EncryptionViews.InfoActions(
                            () -> ran.add("recipients"), () -> ran.add("remove"), () -> ran.add("lock")),
                    () -> ran.add("close"));

            List<String> texts = texts(card);
            assertTrue(texts.contains(tr("encryption.info.title")), texts.toString());
            assertTrue(texts.contains(tr("encryption.info.readableBy").toUpperCase(Locale.ROOT)), texts.toString());
            assertTrue(texts.contains("Ada"));
            assertTrue(texts.contains("Bob"));
            assertTrue(texts.contains("0x0123456789ABCDEF"), "a key with no name is named by its id's tail");
            assertTrue(hasPill(card, tr("encryption.pill.you"), "encryption-pill-you"));
            assertTrue(hasPill(card, tr("encryption.pill.verified"), "encryption-pill-green"));
            assertTrue(hasPill(card, tr("encryption.pill.notVerified"), "encryption-pill-amber"));
            assertTrue(hasPill(card, tr("encryption.pill.noKey"), "encryption-pill-red"));
            assertTrue(texts.contains(tr("encryption.format.armor")));
            assertTrue(texts.contains("Signed by Ada"));
            assertTrue(texts.contains(tr("encryption.info.recoveryOff")));
            assertTrue(texts.contains(tr("encryption.info.pending")), "the new recipients wait for a save");

            List<Button> buttons = buttons(card);
            assertEquals(
                    List.of(
                            tr("encryption.action.changeRecipients"),
                            tr("encryption.action.removeEncryption"),
                            tr("encryption.action.lock")),
                    buttons.stream().map(Button::getText).toList());
            assertSame(buttons.get(0), card.getProperties().get("editora.firstFocus"));

            buttons.get(1).fire();
            assertEquals(List.of("close", "remove"), ran, "the card closes, then the action runs");

            // Enter on a focused action fires it; Down and Up stop at the ends.
            Event.fireEvent(buttons.get(2), key(KeyCode.ENTER));
            assertEquals(List.of("close", "remove", "close", "lock"), ran);
            for (int i = 0; i < 3; i++) {
                Event.fireEvent(buttons.get(i), key(KeyCode.DOWN));
                Event.fireEvent(buttons.get(i), key(KeyCode.UP));
            }
            assertEquals(4, ran.size(), "moving runs nothing");
        });
    }

    @Test
    void aPassphraseFileIsReadableByAnyoneWithThePassphraseAndIsBinary() throws Exception {
        FxTestSupport.runOnFx(() -> {
            EncryptionState state = new EncryptionState(EncryptionState.Mode.PASSPHRASE, List.of(), false);
            VBox card = EncryptionViews.infoCard(
                    state, new EncryptionViews.InfoActions(() -> {}, () -> {}, () -> {}), () -> {});
            List<String> texts = texts(card);
            assertTrue(texts.contains(tr("encryption.info.anyoneWithPassphrase")), texts.toString());
            assertTrue(texts.contains(tr("encryption.format.binary")));
            assertFalse(texts.contains(tr("encryption.info.pending")));
            assertFalse(texts.contains(tr("encryption.info.signature")), "no signature row without one");
            assertTrue(card.lookupAll(".encryption-pill-you").isEmpty());
        });
    }

    @Test
    void aLongListOfReadersIsCappedAndSaysHowManyMore() throws Exception {
        FxTestSupport.runOnFx(() -> {
            List<Recipient> many = new ArrayList<>();
            for (int i = 0; i < EncryptionViews.MAX_RECIPIENTS + 3; i++) {
                many.add(new Recipient("ID" + i, "Person " + i, "", false, true, true));
            }
            EncryptionState state = new EncryptionState(EncryptionState.Mode.PUBLIC_KEY, many, true);
            VBox card = EncryptionViews.infoCard(
                    state, new EncryptionViews.InfoActions(() -> {}, () -> {}, () -> {}), () -> {});
            List<String> texts = texts(card);
            assertTrue(texts.contains("Person " + (EncryptionViews.MAX_RECIPIENTS - 1)));
            assertFalse(texts.contains("Person " + EncryptionViews.MAX_RECIPIENTS), "past the cap");
            assertEquals(1, card.lookupAll(".encryption-info-more").size(), "a line says more are not listed");
        });
    }

    private static KeyEvent key(KeyCode code) {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false);
    }
}
