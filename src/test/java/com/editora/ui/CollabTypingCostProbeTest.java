package com.editora.ui;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.collab.DocumentPort;
import com.editora.collab.GuestEndpoint;
import com.editora.collab.InMemoryLink;
import com.editora.collab.Selection;
import com.editora.collab.TextOp;
import com.editora.editor.EditorBuffer;
import com.editora.editor.collab.BufferCollab;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * What a live-collaboration session adds to typing, measured on the FX thread in one process: a key typed into a
 * 10,000-line Java buffer with no session, the same with the buffer shared with one guest, and one remote edit
 * applied to it. The guest is an endpoint over a plain string, as if on another machine, so its own work is not
 * counted; the host's handling of the guest's acks is. Then the same over TLS on the loopback interface: a host's key
 * with a networked guest, and a guest's key's trip to the host's buffer. Opt-in ({@code -Dgroups=probe}); prints a table, asserts
 * nothing. Not a substitute for {@code scripts/perf-ab.sh}, which cannot run a session against a build without one.
 */
@Tag("probe")
@Tag("fx")
class CollabTypingCostProbeTest {

    private static final int LINES = 10_000;
    private static final int WARM = 300;
    private static final int KEYS = 1_000;

    /** A guest's document as a string: enough of an editor for the host to have a real peer. */
    private static final class StringPort implements DocumentPort {
        String text = "";

        @Override
        public String text() {
            return text;
        }

        @Override
        public void applyRemote(TextOp op, String peer) {
            text = op.apply(text);
        }

        @Override
        public void reset(String text) {
            this.text = text;
        }

        @Override
        public void peers(Map<String, Selection> selections) {}

        @Override
        public void ended() {}
    }

    @Test
    void typingCostWithAndWithoutASession() throws Exception {
        FxTestSupport.bootToolkit();
        FxWindowFixture fx = FxWindowFixture.create();
        try {
            StringBuilder text = new StringBuilder("class Big {\n");
            for (int i = 0; i < LINES; i++) {
                text.append("    int field").append(i).append(" = ").append(i).append("; // a comment\n");
            }
            String source = text.append("}\n").toString();
            EditorBuffer b = FxTestSupport.callOnFx(() -> {
                EditorBuffer buf = new EditorBuffer();
                buf.setLanguageOverride("java");
                FxTestSupport.call(
                        fx.controller, "addBuffer", new Class[] {EditorBuffer.class, boolean.class}, buf, true);
                buf.setContent(source);
                buf.getArea().moveTo(LINES / 2, 10);
                buf.getArea().requestFocus();
                return buf;
            });
            OnFx.pulses(5);
            List<String> rows = new ArrayList<>();

            typeTimed(b, WARM, null);
            rows.add(row("no session: a key", typeTimed(b, KEYS, null)));

            ArrayDeque<Runnable> wire = new ArrayDeque<>();
            StringPort guestText = new StringPort();
            GuestEndpoint[] guest = new GuestEndpoint[1];
            FxTestSupport.runOnFx(() -> {
                BufferCollab host = BufferCollab.host(b, "doc", "Host", System::currentTimeMillis);
                InMemoryLink.Pair link = InMemoryLink.pair(wire::addLast);
                guest[0] = new GuestEndpoint("doc", "Ana", guestText, link.b());
                host.hostEndpoint().join("Ana", link.a());
                drain(wire);
            });
            typeTimed(b, WARM, wire);
            rows.add(row("shared with one guest: a key", typeTimed(b, KEYS, wire)));

            // The guest types a key at a time near the host's caret; each is applied to the host's buffer.
            List<Long> remote = new ArrayList<>();
            for (int i = 0; i < KEYS; i++) {
                FxTestSupport.runOnFx(() -> {
                    int at = guestText.text.indexOf("field" + (LINES / 2 + 3));
                    TextOp op = TextOp.builder()
                            .retain(at)
                            .insert("y")
                            .retain(guestText.text.length() - at)
                            .build();
                    guestText.text = op.apply(guestText.text);
                    guest[0].localEdit(op, Selection.caret(at + 1));
                    long t0 = System.nanoTime();
                    drain(wire); // the host applies it (and acks); the guest's own handling is a string
                    remote.add(System.nanoTime() - t0);
                });
            }
            rows.add(row("a remote key applied to it", remote));
            String hostText = FxTestSupport.callOnFx(() -> b.getArea().getText());
            rows.add("in step afterwards: " + hostText.equals(guestText.text));
            rows.forEach(r -> System.out.println("COLLAB-COST " + r));
        } finally {
            fx.dispose();
        }
    }

    /**
     * The same over the network: the project shared and joined over TLS on the loopback interface, in one window. A
     * key typed by the host (its cost on the FX thread, sending included), and a guest's key arriving in the host's
     * buffer (wall time from the guest's edit to the host's text changing: encode, TLS both ways, decode, apply).
     */
    @Test
    void typingCostOverTheNetwork(@org.junit.jupiter.api.io.TempDir java.nio.file.Path root) throws Exception {
        FxTestSupport.bootToolkit();
        StringBuilder text = new StringBuilder("class Big {\n");
        for (int i = 0; i < LINES; i++) {
            text.append("    int field").append(i).append(" = ").append(i).append("; // a comment\n");
        }
        java.nio.file.Files.writeString(
                root.resolve("Big.java"), text.append("}\n").toString());
        FxWindowFixture fx = FxWindowFixture.create();
        System.setProperty("editora.collab.bind", "127.0.0.1");
        CollabCoordinator.admitForTest = r -> java.util.concurrent.CompletableFuture.completedFuture(
                com.editora.collab.net.HostSession.Answer.EDITOR);
        try {
            FxTestSupport.runOnFx(() -> FxTestSupport.call(
                    fx.controller, "setProjectRoot", new Class<?>[] {java.nio.file.Path.class}, root));
            com.editora.command.CommandRegistry registry = FxTestSupport.field(fx.controller, "registry");
            FxTestSupport.runOnFx(() -> registry.run("collab.shareProject"));
            CollabHosting h = FxTestSupport.callOnFx(() -> fx.controller.collab.projectHosting());
            com.editora.collab.Invite invite =
                    FxTestSupport.callOnFx(() -> h.session().invite("127.0.0.1"));
            CollabNetworkFxTest.Ed25519Key key = new CollabNetworkFxTest.Ed25519Key();
            FxTestSupport.runOnFx(() -> fx.controller.collab.joinWith(invite, "Ana", key));
            OnFx.until(() -> !fx.controller.collab.joins().isEmpty(), "joined");
            CollabJoined j =
                    FxTestSupport.callOnFx(() -> fx.controller.collab.joins().getFirst());
            FxTestSupport.runOnFx(() -> j.open("Big.java", true));
            OnFx.until(
                    () -> j.copyOf("Big.java") != null && j.copyOf("Big.java").isEditable(), "the copy");
            EditorBuffer copy = FxTestSupport.callOnFx(() -> j.copyOf("Big.java"));
            EditorBuffer host = FxTestSupport.callOnFx(() -> fx.controller.openBufferFor(root.resolve("Big.java")));
            FxTestSupport.runOnFx(() -> {
                fx.controller.editorArea.select(fx.controller.tabFor(host));
                host.getArea().moveTo(LINES / 2, 10);
                host.getArea().requestFocus();
            });
            OnFx.pulses(5);
            List<String> rows = new ArrayList<>();
            typeTimed(host, WARM, null);
            rows.add(row("over TLS: a host key", typeTimed(host, KEYS, null)));

            List<Long> trip = new ArrayList<>();
            for (int i = 0; i < KEYS / 4; i++) {
                java.util.concurrent.CountDownLatch arrived = new java.util.concurrent.CountDownLatch(1);
                long[] t0 = new long[1];
                FxTestSupport.runOnFx(() -> {
                    int before = host.getArea().getLength();
                    host.getArea().lengthProperty().addListener(new javafx.beans.value.ChangeListener<>() {
                        @Override
                        public void changed(
                                javafx.beans.value.ObservableValue<? extends Integer> o, Integer was, Integer now) {
                            if (now > before) {
                                o.removeListener(this);
                                arrived.countDown();
                            }
                        }
                    });
                    t0[0] = System.nanoTime();
                    copy.getArea().insertText(copy.getArea().getAbsolutePosition(LINES / 2 + 3, 4), "y");
                });
                if (!arrived.await(10, java.util.concurrent.TimeUnit.SECONDS)) {
                    throw new AssertionError("a guest's key never reached the host");
                }
                trip.add(System.nanoTime() - t0[0]);
            }
            rows.add(row("over TLS: a guest key to the host", trip));
            OnFx.until(() -> host.getArea().getText().equals(copy.getArea().getText()), "in step afterwards");
            rows.forEach(r -> System.out.println("COLLAB-COST " + r));
        } finally {
            CollabCoordinator.admitForTest = null;
            System.clearProperty("editora.collab.bind");
            FxTestSupport.runOnFx(() -> fx.controller.collab.closeAll());
            fx.dispose();
        }
    }

    /** Types {@code keys} keys one per FX turn, timing each dispatch (and the link's traffic, when shared). */
    private static List<Long> typeTimed(EditorBuffer b, int keys, @Nullable ArrayDeque<Runnable> wire)
            throws Exception {
        List<Long> out = new ArrayList<>(keys);
        for (int i = 0; i < keys; i++) {
            char c = (char) ('a' + (i % 26));
            FxTestSupport.runOnFx(() -> {
                String s = String.valueOf(c);
                long t0 = System.nanoTime();
                b.getArea()
                        .fireEvent(
                                new KeyEvent(KeyEvent.KEY_TYPED, s, s, KeyCode.UNDEFINED, false, false, false, false));
                if (wire != null) {
                    drain(wire);
                }
                out.add(System.nanoTime() - t0);
            });
            if (i % 50 == 49) {
                OnFx.pulses(1); // let layout and the debounced work run now and then, as between real keystrokes
            }
        }
        return out;
    }

    private static void drain(ArrayDeque<Runnable> wire) {
        while (!wire.isEmpty()) {
            wire.removeFirst().run();
        }
    }

    private static String row(String what, List<Long> nanos) {
        List<Long> sorted = new ArrayList<>(nanos);
        Collections.sort(sorted);
        return String.format(
                "%-32s median %6.1f µs   p95 %7.1f µs   max %8.1f µs",
                what,
                sorted.get(sorted.size() / 2) / 1e3,
                sorted.get(sorted.size() * 95 / 100) / 1e3,
                sorted.getLast() / 1e3);
    }
}
