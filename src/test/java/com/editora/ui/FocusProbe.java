package com.editora.ui;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;

import javafx.beans.value.ChangeListener;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.stage.Window;

import com.editora.testkit.Await;

import static org.junit.jupiter.api.Assertions.fail;

/**
 * A focus request a test waits on, which says why when the focus never came. {@code requestFocus} drops a request
 * for a node that is out of the scene, hidden or disabled without a word, and anything can take the focus after it;
 * the DiffCodeIntel tests waited 30 s on macOS CI for a focus that never came, and nothing reproduced it here. The
 * failure now names the node's state when it was asked and when the wait ended, the window's focus, and every
 * focus move in between with the code that made it.
 */
final class FocusProbe {

    private final Node node;
    private final String asked;
    private final List<String> moves = new CopyOnWriteArrayList<>();
    private final ChangeListener<Node> listener;
    private final Scene scene;

    private FocusProbe(Node node) {
        this.node = node;
        this.scene = node.getScene();
        this.listener = (o, was, now) -> moves.add(describe(was) + " -> " + describe(now) + " by " + caller());
        if (scene != null) {
            scene.focusOwnerProperty().addListener(listener);
        }
        node.requestFocus();
        this.asked = state(node);
    }

    /**
     * Waits until {@code node} is in a window that is showing: a node asked for the keyboard before that never gets
     * it (macOS CI: "asked: … inScene=false", then in a focused window with no focus owner and no move since).
     */
    static void untilInWindow(Node node, String what) throws Exception {
        Await.until(
                () -> {
                    try {
                        return FxTestSupport.callOnFx(() -> node.getScene() != null
                                && node.getScene().getWindow() != null
                                && node.getScene().getWindow().isShowing());
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                },
                what + " is in a window");
    }

    /** FX thread: asks for the focus on {@code node} and watches what becomes of it. */
    static FocusProbe request(Node node) {
        return new FocusProbe(node);
    }

    /** Waits until {@code focused} (read on the FX thread) holds; on a timeout, fails saying why. */
    void await(Callable<Boolean> focused, String what) throws Exception {
        boolean held = Await.holdsWithin(
                () -> {
                    try {
                        return FxTestSupport.callOnFx(focused);
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                },
                Await.DEFAULT_TIMEOUT);
        String report = FxTestSupport.callOnFx(() -> {
            if (scene != null) {
                scene.focusOwnerProperty().removeListener(listener);
            }
            return "asked: " + asked + "; now: " + state(node) + "; owner now: "
                    + describe(scene == null ? null : scene.getFocusOwner()) + "; moves since: " + moves;
        });
        if (!held) {
            fail("Timed out after " + Await.DEFAULT_TIMEOUT.toMillis() + " ms waiting for " + what + " (" + report
                    + ")");
        }
    }

    /** Whether {@code n} could take the focus, and if not what stops it: no scene, a hidden or disabled ancestor. */
    private static String state(Node n) {
        StringBuilder out = new StringBuilder(describe(n)).append(" focused=").append(n.isFocused());
        Scene s = n.getScene();
        Window w = s == null ? null : s.getWindow();
        out.append(" inScene=")
                .append(s != null)
                .append(" windowFocused=")
                .append(w == null ? null : w.isFocused())
                .append(" windowShowing=")
                .append(w == null ? null : w.isShowing())
                .append(" disabled=")
                .append(n.isDisabled());
        for (Node p = n; p != null; p = p.getParent()) {
            if (!p.isVisible()) {
                out.append(" hiddenBy=").append(describe(p));
            }
            if (p.isDisable()) {
                out.append(" disabledBy=").append(describe(p));
            }
        }
        return out.toString();
    }

    private static String describe(Node n) {
        return n == null ? "null" : n.getClass().getSimpleName() + n.getStyleClass();
    }

    /** The first frames of Editora's own code that moved the focus. */
    private static String caller() {
        StringBuilder out = new StringBuilder();
        int kept = 0;
        for (StackTraceElement e : new Throwable().getStackTrace()) {
            if (e.getClassName().startsWith("com.editora.")
                    && !e.getClassName().startsWith(FocusProbe.class.getName())) {
                out.append(kept == 0 ? "" : " < ")
                        .append(e.getClassName().substring("com.editora.".length()))
                        .append('.')
                        .append(e.getMethodName())
                        .append(':')
                        .append(e.getLineNumber());
                if (++kept == 4) {
                    break;
                }
            }
        }
        return kept == 0 ? "JavaFX (focus cleanup or traversal)" : out.toString();
    }
}
