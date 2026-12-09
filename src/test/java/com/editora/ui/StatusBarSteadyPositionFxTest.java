package com.editora.ui;

import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;

import com.editora.command.CommandRegistry;
import com.editora.config.Settings;
import com.editora.editor.EditorBuffer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The caret position segment changes text on every keystroke. A change that keeps its width must lay out the
 * segment alone, not the window: JavaFX's {@code Label.setText} asks every ancestor for a layout pass, which made
 * the window's root and its outer panes lay out once per key typed ({@link SteadyLabelBox}).
 */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class StatusBarSteadyPositionFxTest {

    @BeforeAll
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
    }

    /** A status bar in a laid-out window, its caret at {@code caret} of a long first line. */
    private record Bar(StatusBar bar, EditorBuffer buffer, StackPane root, Label position) {}

    private static Bar bar(int caret) {
        Settings settings = new Settings();
        EditorBuffer buffer = new EditorBuffer();
        buffer.setContent("x".repeat(200) + "\nsecond\n");
        StatusBar sb = new StatusBar(() -> buffer, new CommandRegistry(), () -> settings);
        sb.attach(buffer);
        buffer.getArea().moveTo(caret);
        FxTestSupport.call(sb, "refreshCaretSegments", new Class<?>[] {});
        StackPane root = new StackPane(sb);
        new Scene(root, 1400, 40);
        root.applyCss();
        for (int i = 0; i < 5 && (i == 0 || root.isNeedsLayout()); i++) {
            root.layout(); // the first pass places what the next one measures
        }
        return new Bar(sb, buffer, root, FxTestSupport.field(sb, "position"));
    }

    private static void moveCaret(Bar b, int caret) {
        b.buffer().getArea().moveTo(caret);
        FxTestSupport.call(b.bar(), "refreshCaretSegments", new Class<?>[] {});
    }

    @Test
    void aCaretMoveThatKeepsTheDigitCountDoesNotLayOutTheWindow() throws Exception {
        boolean[] dirty = FxTestSupport.callOnFx(() -> {
            Bar b = bar(40); // Col 41
            boolean before = b.root().isNeedsLayout();
            moveCaret(b, 43); // Col 44: another text, the same digits' width
            boolean rootDirty = b.root().isNeedsLayout();
            boolean labelDirty = b.position().isNeedsLayout();
            return new boolean[] {
                before,
                rootDirty,
                labelDirty,
                "Ln 1, Col 44".equals(b.position().getText())
            };
        });
        assertFalse(dirty[0], "laid out to start with");
        assertFalse(dirty[1], "the new Ln/Col text must not ask the window's root for a layout pass");
        assertTrue(dirty[2], "the label itself is laid out again, to place its new text");
        assertTrue(dirty[3], "and the text did change");
    }

    @Test
    void aCaretMoveThatAddsADigitWidensTheSegment() throws Exception {
        double[] widths = FxTestSupport.callOnFx(() -> {
            Bar b = bar(8); // Col 9
            double narrow = b.position().getWidth();
            moveCaret(b, 98); // Col 99
            boolean dirty = b.root().isNeedsLayout();
            b.root().layout();
            double same = b.position().getWidth();
            moveCaret(b, 120); // Col 121
            boolean widerDirty = b.root().isNeedsLayout();
            b.root().layout();
            double wider = b.position().getWidth();
            return new double[] {narrow, same, wider, b.position().prefWidth(-1), dirty ? 1 : 0, widerDirty ? 1 : 0};
        });
        assertTrue(
                widths[1] > widths[0],
                "Col 9 to Col 99 adds a digit, so the segment widens: " + widths[0] + " → " + widths[1]);
        assertTrue(widths[2] > widths[1], "and Col 121 one more: " + widths[1] + " → " + widths[2]);
        assertTrue(widths[2] >= widths[3] - 0.5, "the label is never narrower than its text: " + widths[2]);
        assertEquals(1, widths[4], "a wider text asks the bar for a layout");
        assertEquals(1, widths[5], "every time");
    }

    /**
     * Shift+arrows change the selection suffix on every key, " (9 selected)" and on: a count that gains a digit widens
     * the segment, one that keeps its digits lays out the segment alone.
     */
    @Test
    void theSelectionCountWidensTheSegmentOnlyWhenItGainsADigit() throws Exception {
        Object[] seen = FxTestSupport.callOnFx(() -> {
            Bar b = bar(0);
            select(b, 9); // "Ln 1, Col 10 (9 selected)"
            settle(b);
            double nine = b.position().getWidth();
            select(b, 10); // "Ln 1, Col 11 (10 selected)": a digit more
            boolean tenDirty = b.root().isNeedsLayout();
            settle(b);
            double ten = b.position().getWidth();
            select(b, 11); // "Ln 1, Col 12 (11 selected)": the same digits
            boolean elevenDirty = b.root().isNeedsLayout();
            return new Object[] {nine, ten, tenDirty, elevenDirty, b.position().getText()};
        });
        assertTrue((double) seen[1] > (double) seen[0], "10 selected is wider than 9: " + seen[0] + " → " + seen[1]);
        assertEquals(true, seen[2], "a digit more asks the bar for a layout");
        assertEquals(false, seen[3], "the same digits do not lay out the window");
        assertEquals("Ln 1, Col 12 (11 selected)", seen[4]);
    }

    private static void select(Bar b, int end) {
        b.buffer().getArea().selectRange(0, end);
        FxTestSupport.call(b.bar(), "refreshCaretSegments", new Class<?>[] {});
    }

    private static void settle(Bar b) {
        for (int i = 0; i < 5 && b.root().isNeedsLayout(); i++) {
            b.root().layout();
        }
    }

    @Test
    void digitsBecomeTheWidestDigitAndNothingElseChanges() {
        assertEquals(
                "Ln 4444, Col 44 (44 selected)", SteadyLabelBox.digitTemplate("Ln 1001, Col 57 (12 selected)", '4'));
        assertEquals("Ln 4, Col 4", SteadyLabelBox.digitTemplate("Ln 4, Col 4", '4'));
        assertEquals("", SteadyLabelBox.digitTemplate("", '0'));
    }
}
