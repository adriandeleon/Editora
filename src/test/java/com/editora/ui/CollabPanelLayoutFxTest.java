package com.editora.ui;

import java.util.ArrayList;
import java.util.List;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

import com.editora.collab.SessionMessage;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * COLLAB-13: the Live Collab tool window at a narrow width keeps people's names and its buttons' labels whole (it cut
 * them to "…", "Copy Invitat…", "F…"), and every icon button has a name for its tooltip and screen readers.
 */
@Tag("fx")
class CollabPanelLayoutFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static final CollabPanel.Actions NOTHING = new CollabPanel.Actions() {
        @Override
        public List<CollabHosting> hostings() {
            return List.of();
        }

        @Override
        public List<CollabJoined> joins() {
            return List.of();
        }

        @Override
        public void copyInvite(CollabHosting h) {}

        @Override
        public void stop(CollabHosting h) {}

        @Override
        public void remove(CollabHosting h, String peer) {}

        @Override
        public void leave(CollabJoined j) {}

        @Override
        public void follow(@Nullable Object session, @Nullable String peer) {}

        @Override
        public boolean following(Object session, String peer) {
            return false;
        }

        @Override
        public void shareProject() {}

        @Override
        public void join() {}
    };

    /** Lays {@code node} out {@code width} pixels wide, as a docked tool window would. */
    private static void layOut(Parent node, double width) {
        new Scene(node, width, 400);
        node.applyCss();
        node.resize(width, 400);
        node.layout();
    }

    private static <T extends Node> List<T> all(Node root, Class<T> type) {
        List<T> out = new ArrayList<>();
        collect(root, type, out);
        return out;
    }

    private static <T extends Node> void collect(Node node, Class<T> type, List<T> out) {
        if (type.isInstance(node)) {
            out.add(type.cast(node));
        }
        if (node instanceof Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) {
                collect(child, type, out);
            }
        }
    }

    private static boolean whole(javafx.scene.control.Control c) {
        return c.getWidth() + 0.5 >= c.prefWidth(-1);
    }

    @Test
    void aPersonsNameAndButtonsStayWholeInANarrowWindow() throws Exception {
        FxTestSupport.runOnFx(() -> {
            CollabPanel panel = new CollabPanel(NOTHING);
            SessionMessage.Who ada =
                    new SessionMessage.Who("Ada", false, false, "src/main/java/com/example/deep/package/Main.java");
            Node row = (Node) FxTestSupport.call(
                    panel,
                    "person",
                    new Class<?>[] {Object.class, SessionMessage.Who.class, boolean.class, Runnable.class, String.class
                    },
                    new Object(),
                    ada,
                    false,
                    (Runnable) () -> {},
                    null);
            VBox box = new VBox(row);
            layOut(box, 220);
            Label name = all(row, Label.class).stream()
                    .filter(l -> l.getStyleClass().contains("collab-person-name"))
                    .findFirst()
                    .orElseThrow();
            assertTrue(whole(name), "the name is not cut: " + name.getWidth() + " < " + name.prefWidth(-1));
            List<ButtonBase> buttons = all(row, ButtonBase.class);
            assertFalse(buttons.isEmpty(), "Follow and Remove");
            for (ButtonBase b : buttons) {
                assertTrue(whole(b), "a button is not cut: " + b.getAccessibleText());
                assertNotNull(b.getAccessibleText(), "an icon button has a name");
                assertNotNull(com.editora.editor.ControlNames.tipText(b), "and a tooltip");
                assertTrue(b.getAccessibleText().contains("Ada"), b.getAccessibleText());
            }
        });
    }

    @Test
    void theButtonsWrapRatherThanBeingCut() throws Exception {
        FxTestSupport.runOnFx(() -> {
            CollabPanel panel = new CollabPanel(NOTHING); // nothing shared: Share Project and Join…
            layOut(panel, 150);
            List<ButtonBase> buttons = all(panel, ButtonBase.class);
            assertFalse(buttons.isEmpty());
            for (ButtonBase b : buttons) {
                assertTrue(whole(b), "\"" + b.getText() + "\" is cut: " + b.getWidth() + " < " + b.prefWidth(-1));
            }
        });
    }

    /**
     * COLLAB-9: a guest whose connection dropped was not listed, so it could not be Removed, while its resume secret
     * still let it back in. The host's section lists it as reconnecting.
     */
    @Test
    void aGuestWhoseConnectionDroppedIsStillListed() {
        var people = List.of(
                new SessionMessage.Who("Hana", true, false, null), new SessionMessage.Who("Ana", false, false, null));
        var participants = List.of(
                new com.editora.collab.net.HostSession.Participant("Ana", "SHA256:a", false, "r1", true),
                new com.editora.collab.net.HostSession.Participant("Ben", "SHA256:b", true, "r2", false));
        var away = CollabPanel.away(people, participants);
        org.junit.jupiter.api.Assertions.assertEquals(
                List.of("Ben"),
                away.stream()
                        .map(com.editora.collab.net.HostSession.Participant::peer)
                        .toList());
    }
}
