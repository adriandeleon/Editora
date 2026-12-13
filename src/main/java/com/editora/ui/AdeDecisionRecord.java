package com.editora.ui;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;

import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

import com.editora.editor.UiZoom;
import org.jspecify.annotations.Nullable;

/**
 * The one line the ADE transcript keeps where a decision was asked (P3, the decision dock): "! Waiting on you: Allow
 * {@code mvn test}?" while it waits in the dock over the composer, then how it was answered, "✓ Allowed {@code mvn
 * test} once · 14:02", "✗ Rejected {@code mvn test}: use Gradle", "✓ Answered: Color: Blue". A command shows as code.
 * Also the dock's helpers for such text: a sentence with one slot, filled with code or plain words. FX thread.
 */
final class AdeDecisionRecord extends HBox {

    /** What {@code tr(key, SLOT, …)} leaves where the command or title goes ({@link #flow}). */
    static final String SLOT = "\u0001";

    private static final PseudoClass WAITING = PseudoClass.getPseudoClass("waiting");
    private static final PseudoClass REJECTED = PseudoClass.getPseudoClass("rejected");

    private final Label glyph = new Label();
    private final HBox text = new HBox();
    private final Label time = new Label();

    AdeDecisionRecord() {
        getStyleClass().add("ade-decision-record");
        setAccessibleRole(AccessibleRole.TEXT);
        glyph.getStyleClass().add("ade-decision-glyph");
        glyph.setMinWidth(Region.USE_PREF_SIZE);
        text.setMinWidth(0);
        HBox.setHgrow(text, Priority.ALWAYS);
        time.getStyleClass().add("ade-decision-time");
        time.setMinWidth(Region.USE_PREF_SIZE);
        time.managedProperty().bind(time.visibleProperty());
        setAlignment(Pos.TOP_LEFT);
        UiZoom.spacing(this, 6);
        getChildren().addAll(glyph, text, time);
    }

    /**
     * Shows {@code line} after {@code mark} (✓ allowed or answered, ✗ rejected or declined, · not answered, ! waiting),
     * and when it was answered ({@code atMillis}, epoch; 0: not known, as for a request answered before the view
     * showed the chat).
     */
    void show(String mark, TextFlow line, long atMillis, boolean waiting) {
        glyph.setText(mark);
        line.getStyleClass().add("ade-decision-text");
        text.getChildren().setAll(line);
        time.setVisible(atMillis > 0);
        time.setText(atMillis > 0 ? "· " + clock(atMillis) : "");
        pseudoClassStateChanged(WAITING, waiting);
        pseudoClassStateChanged(REJECTED, "✗".equals(mark));
        setAccessibleText(text() + (atMillis > 0 ? " " + time.getText() : ""));
    }

    /** The line as plain text, its mark first (tests, and the screen reader). */
    String text() {
        StringBuilder sb = new StringBuilder(glyph.getText()).append(' ');
        for (Node n : text.getChildren()) {
            if (n instanceof TextFlow f) {
                sb.append(text(f));
            }
        }
        return sb.toString();
    }

    /** When it was answered, as shown ("· 14:02"), or "" (tests). */
    String timeText() {
        return time.isVisible() ? time.getText() : "";
    }

    /** {@code epochMillis} as the locale's short time of day: "14:02", "2:02 PM". */
    static String clock(long epochMillis) {
        return DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
                .withLocale(Locale.getDefault())
                .format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()));
    }

    /**
     * {@code sentence} (a catalog text whose argument was {@link #SLOT}) as a text flow, {@code fill} in the slot: as
     * code ({@code code}) or as plain words. A sentence with no slot shows as it is, {@code fill} left out.
     */
    static TextFlow flow(String sentence, String fill, boolean code) {
        int at = sentence.indexOf(SLOT);
        if (at < 0) {
            return plain(sentence);
        }
        TextFlow flow = new TextFlow();
        String before = sentence.substring(0, at);
        String after = sentence.substring(at + SLOT.length());
        if (!before.isEmpty()) {
            flow.getChildren().add(words(before));
        }
        Text slot = new Text(fill);
        slot.getStyleClass().add(code ? "ade-decision-code" : "ade-decision-words");
        flow.getChildren().add(slot);
        if (!after.isEmpty()) {
            flow.getChildren().add(words(after));
        }
        return flow;
    }

    /** {@code sentence} as a text flow of plain words. */
    static TextFlow plain(String sentence) {
        return new TextFlow(words(sentence));
    }

    private static Text words(String s) {
        Text t = new Text(s);
        t.getStyleClass().add("ade-decision-words");
        return t;
    }

    /** What {@code flow} says, as plain text. */
    static String text(TextFlow flow) {
        StringBuilder sb = new StringBuilder();
        for (Node n : flow.getChildren()) {
            if (n instanceof Text t) {
                sb.append(t.getText());
            }
        }
        return sb.toString();
    }

    /** The line's text node, or null before {@link #show} (tests). */
    @Nullable
    TextFlow line() {
        return text.getChildren().isEmpty()
                ? null
                : (TextFlow) text.getChildren().getFirst();
    }
}
