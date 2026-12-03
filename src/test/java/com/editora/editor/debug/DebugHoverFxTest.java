package com.editora.editor.debug;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import javafx.animation.Animation;
import javafx.animation.PauseTransition;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;
import javafx.util.Duration;

import com.editora.editor.EditorBuffer;
import com.editora.editor.EditorFx;
import com.editora.testkit.Await;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The debugger's value popup: a name in a string or a comment is not evaluated, the
 * mouse must rest on a word before it is, and Show Value at Caret does it from the keyboard.
 */
@Tag("fx")
class DebugHoverFxTest {

    private static final String SOURCE = "total = other.depth + 1  # depth of total\nlabel = \"depth\"\n";

    @org.junit.jupiter.api.BeforeAll
    static void boot() throws Exception {
        EditorFx.boot(); // alone in a fork, nothing else has started the toolkit
    }

    @AfterEach
    void restore() {
        DebugHover.setDebounceForTest(null);
    }

    private static MouseEvent moveTo(EditorBuffer buffer, int offset) {
        CodeArea area = buffer.getArea();
        Bounds screen = area.getCharacterBoundsOnScreen(offset, offset + 1).orElseThrow();
        Point2D local = area.screenToLocal(screen.getCenterX(), screen.getCenterY());
        return EditorFx.mouseWithShortcut(
                MouseEvent.MOUSE_MOVED, local.getX(), local.getY(), screen.getCenterX(), screen.getCenterY(), false, 0);
    }

    private static EditorBuffer buffer(List<String> asked) {
        EditorBuffer buffer = new EditorBuffer();
        buffer.setLanguageOverride("python");
        buffer.getArea().replaceText(SOURCE);
        int comment = SOURCE.indexOf('#');
        buffer.getArea().setStyle(comment, SOURCE.indexOf('\n'), List.of("comment"));
        int string = SOURCE.indexOf("\"depth\"");
        buffer.getArea().setStyle(string, string + 7, List.of("string"));
        buffer.setDebugHoverEvaluator((expr, sink) -> {
            asked.add(expr);
            sink.accept("v(" + expr + ")");
        });
        return buffer;
    }

    @Test
    void aNameInACommentOrAStringIsNotEvaluatedAndAnAttributeIsEvaluatedWithItsObject() throws Exception {
        DebugHover.setDebounceForTest(Duration.ZERO);
        EditorFx.onFx(() -> {
            List<String> asked = new ArrayList<>();
            EditorBuffer buffer = buffer(asked);
            Stage stage = EditorFx.show(buffer, 700, 300);
            buffer.setDebugHoverActive(true);
            buffer.getArea().fireEvent(moveTo(buffer, SOURCE.indexOf("depth", SOURCE.indexOf('#')) + 1));
            buffer.getArea().fireEvent(moveTo(buffer, SOURCE.indexOf("\"depth\"") + 2));
            assertEquals(List.of(), asked, "words in a comment and in a string are not evaluated");
            buffer.getArea().fireEvent(moveTo(buffer, SOURCE.indexOf("depth") + 1));
            assertEquals(List.of("other.depth"), asked, "the attribute together with its object");
            stage.close();
            buffer.dispose();
        });
    }

    @Test
    void theMouseMustRestOnAWordBeforeItIsEvaluated() throws Exception {
        DebugHover.setDebounceForTest(Duration.millis(150));
        List<String> asked = new CopyOnWriteArrayList<>();
        EditorBuffer[] holder = new EditorBuffer[1];
        Stage[] stage = new Stage[1];
        EditorFx.onFx(() -> {
            holder[0] = buffer(asked);
            stage[0] = EditorFx.show(holder[0], 700, 300);
            holder[0].setDebugHoverActive(true);
            // Crossing three words on the way: none of them is worth an evaluate on its own.
            holder[0].getArea().fireEvent(moveTo(holder[0], 1)); // total
            holder[0].getArea().fireEvent(moveTo(holder[0], SOURCE.indexOf("other") + 1));
            holder[0].getArea().fireEvent(moveTo(holder[0], SOURCE.indexOf("depth") + 1)); // rests here
            assertEquals(List.of(), asked, "nothing evaluated while the mouse is moving");
        });
        Await.until(() -> !asked.isEmpty(), "the word the mouse rested on is evaluated");
        // and nothing else arrives after the one it rested on: the one rest timer has run out, no other is armed
        assertEquals(
                Animation.Status.STOPPED,
                EditorFx.callFx(
                        () -> EditorFx.<PauseTransition>field(EditorFx.field(holder[0], "debugHover"), "pending")
                                .getStatus()));
        assertEquals(List.of("other.depth"), asked);
        EditorFx.onFx(() -> {
            stage[0].close();
            holder[0].dispose();
        });
    }

    @Test
    void showValueAtCaretShowsTheNameAtTheCaret() throws Exception {
        DebugHover.setDebounceForTest(Duration.ZERO);
        EditorFx.onFx(() -> {
            List<String> asked = new ArrayList<>();
            EditorBuffer buffer = buffer(asked);
            Stage stage = EditorFx.show(buffer, 700, 300);
            buffer.getArea().moveTo(SOURCE.indexOf("depth") + 5); // just after "depth"
            assertFalse(buffer.showDebugValueAtCaret(), "not paused: nothing to show");
            buffer.setDebugHoverActive(true);
            assertTrue(buffer.showDebugValueAtCaret());
            Tooltip tip = ((DebugHover) EditorFx.field(buffer, "debugHover")).tooltip();
            assertNotNull(tip);
            assertEquals("other.depth = v(other.depth)", tip.getText());
            buffer.getArea().moveTo(SOURCE.indexOf("=")); // "total |= ...": a space before, an operator after
            assertFalse(buffer.showDebugValueAtCaret(), "on an operator there is no name");
            stage.close();
            buffer.dispose();
        });
    }

    /** Debug: Quick Evaluate at Caret is Alt+click at the caret: the selection, or the expression there, in the popup. */
    @Test
    void quickEvaluateAtCaretShowsTheCaretsExpressionOrTheSelection() throws Exception {
        DebugHover.setDebounceForTest(Duration.ZERO);
        EditorFx.onFx(() -> {
            EditorBuffer buffer = buffer(new ArrayList<>());
            Presenter presenter = new Presenter();
            buffer.setDebugValuePresenter(presenter);
            Stage stage = EditorFx.show(buffer, 700, 300);
            buffer.getArea().moveTo(SOURCE.indexOf("depth") + 2);
            assertFalse(buffer.quickEvaluateAtCaret(), "not paused: nothing to evaluate");
            buffer.setDebugHoverActive(true);
            assertTrue(buffer.quickEvaluateAtCaret());
            assertEquals("key other.depth", presenter.calls.getLast(), "the expression at the caret, as Alt+click");
            int at = SOURCE.indexOf("depth");
            buffer.getArea().selectRange(at, at + "depth".length());
            assertTrue(buffer.quickEvaluateAtCaret());
            assertEquals("key depth", presenter.calls.getLast(), "the caret is in the selection: the selection");
            buffer.setDebugHoverActive(false);
            stage.close();
            buffer.dispose();
        });
    }

    /** Records what the hover asks of an expandable value popup (follow-up 6). */
    private static final class Presenter implements DebugValuePresenter {
        final List<String> calls = new ArrayList<>();
        boolean showing;
        boolean inside;

        @Override
        public void show(CodeArea area, String expression, double x, double y, boolean keyboard) {
            calls.add((keyboard ? "key " : "hover ") + expression);
            showing = true;
        }

        @Override
        public void hide() {
            calls.add("hide");
            showing = false;
        }

        @Override
        public void mouseLeft() {
            calls.add("left");
        }

        @Override
        public boolean mouseInside() {
            return inside;
        }

        @Override
        public boolean isShowing() {
            return showing;
        }
    }

    /**
     * Follow-up 6: with an expandable popup the hover hands it the expression; leaving the word only tells it (the
     * mouse may be on its way into the popup), and a word crossed while the mouse is inside it is not shown.
     */
    @Test
    void anExpandablePopupIsShownLeftAndNotReplacedWhileTheMouseIsInIt() throws Exception {
        DebugHover.setDebounceForTest(Duration.ZERO);
        EditorFx.onFx(() -> {
            List<String> asked = new ArrayList<>();
            EditorBuffer buffer = buffer(asked);
            Presenter presenter = new Presenter();
            buffer.setDebugValuePresenter(presenter);
            Stage stage = EditorFx.show(buffer, 700, 300);
            buffer.setDebugHoverActive(true);
            buffer.getArea().fireEvent(moveTo(buffer, SOURCE.indexOf("depth") + 1));
            assertEquals(List.of("left", "hover other.depth"), presenter.calls);
            presenter.calls.clear();
            buffer.getArea().fireEvent(moveTo(buffer, SOURCE.indexOf("="))); // off the word
            assertEquals(List.of("left"), presenter.calls, "leaving the word does not close it at once");
            presenter.calls.clear();
            presenter.inside = true;
            buffer.getArea().fireEvent(moveTo(buffer, 1)); // "total", crossed on the way into the popup
            assertEquals(List.of("left"), presenter.calls, "not replaced while the mouse is in the popup");
            presenter.inside = false;
            buffer.getArea().moveTo(SOURCE.indexOf("depth") + 2);
            assertTrue(buffer.showDebugValueAtCaret());
            assertTrue(presenter.calls.contains("key other.depth"), "Show Value at Caret opens it for the keyboard");
            assertEquals(List.of(), asked, "the popup evaluates; the tooltip's evaluator is not asked");
            buffer.setDebugHoverActive(false);
            assertEquals("hide", presenter.calls.getLast(), "resuming closes it");
            stage.close();
            buffer.dispose();
        });
    }
}
