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

    @Test
    void digitsBecomeTheWidestDigitAndNothingElseChanges() {
        assertEquals(
                "Ln 4444, Col 44 (44 selected)", SteadyLabelBox.digitTemplate("Ln 1001, Col 57 (12 selected)", '4'));
        assertEquals("Ln 4, Col 4", SteadyLabelBox.digitTemplate("Ln 4, Col 4", '4'));
        assertEquals("", SteadyLabelBox.digitTemplate("", '0'));
    }
}
