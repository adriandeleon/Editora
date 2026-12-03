package com.editora.ui;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicLong;

import javafx.scene.control.Tab;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;

import com.editora.collab.InMemoryLink;
import com.editora.collab.Selection;
import com.editora.command.CommandRegistry;
import com.editora.editor.EditorBuffer;
import com.editora.editor.collab.BufferCollab;
import com.editora.editor.collab.CollabUndoManager;
import com.editora.editor.collab.PresenceOverlay;
import com.editora.editor.minimap.Minimap;
import org.fxmisc.richtext.CodeArea;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Two real editor buffers in one live-collaboration session, joined by an in-memory link whose frames the test
 * delivers: the text stays the same in both, a remote edit leaves the local caret and selection where they were,
 * Undo takes back only one's own edits, the typing helpers stand aside for a remote edit, other people's carets
 * reach the overlay, and closing the host's tab ends the guest's session. Then the Mirror into New Window command
 * end to end in a window.
 */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CollabBuffersFxTest {

    private static final String TEXT = "line zero\nline one\nline two\n";

    private FxWindowFixture fx;
    private final AtomicLong clock = new AtomicLong(1_000);
    private final List<EditorBuffer> opened = new ArrayList<>();

    /** The link's frames, delivered when the test says so. */
    private final ArrayDeque<Runnable> wire = new ArrayDeque<>();

    private final Executor deliver = wire::addLast;

    @BeforeAll
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        fx = FxWindowFixture.create();
    }

    @AfterAll
    void tearDown() throws Exception {
        FxTestSupport.runOnFx(() -> opened.forEach(EditorBuffer::dispose));
        if (fx != null) {
            fx.dispose();
        }
    }

    private record Pair(EditorBuffer host, BufferCollab hostSide, EditorBuffer guest, BufferCollab guestSide) {}

    private Pair session() throws Exception {
        Pair p = FxTestSupport.callOnFx(() -> {
            EditorBuffer host = buffer(TEXT);
            EditorBuffer guest = buffer("");
            BufferCollab hostSide = BufferCollab.host(host, "doc", "Host", clock::get);
            InMemoryLink.Pair link = InMemoryLink.pair(deliver);
            BufferCollab guestSide = BufferCollab.guest(guest, "doc", "Ana", link.b(), clock::get);
            hostSide.hostEndpoint().join("Ana", link.a());
            return new Pair(host, hostSide, guest, guestSide);
        });
        pump();
        return p;
    }

    private EditorBuffer buffer(String text) {
        EditorBuffer b = new EditorBuffer();
        b.setContent(text);
        b.getNode();
        opened.add(b);
        return b;
    }

    /** Delivers every frame on the wire and every caret update the buffers queued, until nothing moves. */
    private void pump() throws Exception {
        for (int round = 0; round < 20; round++) {
            FxTestSupport.drainFx(); // the coalesced caret updates go out on a later turn
            boolean moved = FxTestSupport.callOnFx(() -> {
                boolean any = !wire.isEmpty();
                while (!wire.isEmpty()) {
                    wire.removeFirst().run();
                }
                return any;
            });
            if (!moved) {
                FxTestSupport.drainFx();
                if (FxTestSupport.callOnFx(wire::isEmpty)) {
                    return;
                }
            }
        }
        throw new AssertionError("the session never went quiet");
    }

    private static void type(EditorBuffer b, String text) {
        for (char c : text.toCharArray()) {
            String s = String.valueOf(c);
            b.getArea()
                    .fireEvent(new KeyEvent(KeyEvent.KEY_TYPED, s, s, KeyCode.UNDEFINED, false, false, false, false));
        }
    }

    private static String content(EditorBuffer b) throws Exception {
        return FxTestSupport.callOnFx(() -> b.getArea().getText());
    }

    @Test
    void theGuestStartsFromTheHostsTextAndTypingShowsOnBothSides() throws Exception {
        Pair p = session();
        assertEquals(TEXT, content(p.guest()));
        assertFalse(FxTestSupport.callOnFx(p.guest()::isLoading), "editable once the document arrived");
        assertTrue(FxTestSupport.callOnFx(p.guest()::isEditable));

        FxTestSupport.runOnFx(() -> {
            p.host().getArea().moveTo(0, 4);
            type(p.host(), "X");
            p.guest().getArea().moveTo(2, 4);
            type(p.guest(), "Y");
        });
        pump();
        String expected = "lineX zero\nline one\nlineY two\n";
        assertEquals(expected, content(p.host()));
        assertEquals(expected, content(p.guest()));
    }

    @Test
    void aRemoteEditLeavesMyCaretAndSelectionWhereTheyWere() throws Exception {
        Pair p = session();
        FxTestSupport.runOnFx(() -> {
            CodeArea g = p.guest().getArea();
            g.selectRange(g.getAbsolutePosition(2, 0), g.getAbsolutePosition(2, 4)); // "line" of line two
            p.host().getArea().insertText(0, "new\n");
        });
        pump();
        FxTestSupport.runOnFx(() -> {
            CodeArea g = p.guest().getArea();
            assertEquals("line", g.getSelectedText(), "the same text is still selected");
            assertEquals(3, g.getCurrentParagraph(), "one line lower: the host added a line above");
        });
    }

    /** The spike found an insert exactly at a collapsed caret selected the inserted text. */
    @Test
    void anInsertExactlyAtMyCaretDoesNotSelectIt() throws Exception {
        Pair p = session();
        FxTestSupport.runOnFx(() -> {
            p.guest().getArea().moveTo(1, 4);
            p.host().getArea().moveTo(1, 4);
            type(p.host(), "ABC");
        });
        pump();
        FxTestSupport.runOnFx(() -> {
            CodeArea g = p.guest().getArea();
            assertEquals(g.getAnchor(), g.getCaretPosition(), "nothing selected");
            assertEquals("", g.getSelectedText());
        });
    }

    /** The spike's undo case: Undo took the other person's line out. Now it takes out only my typing. */
    @Test
    void undoTakesBackOnlyMyOwnTyping() throws Exception {
        Pair p = session();
        FxTestSupport.runOnFx(() -> {
            p.guest().getArea().moveTo(1, 4);
            type(p.guest(), "abc");
        });
        pump();
        FxTestSupport.runOnFx(() -> p.host().getArea().insertText(0, "REMOTE\n"));
        pump();
        FxTestSupport.runOnFx(() -> p.guest().getArea().undo());
        pump();
        String expected = "REMOTE\n" + TEXT;
        assertEquals(expected, content(p.guest()));
        assertEquals(expected, content(p.host()), "the undo reached the host as an edit");

        FxTestSupport.runOnFx(() -> p.guest().getArea().redo());
        pump();
        assertEquals("REMOTE\nline zero\nlineabc one\nline two\n", content(p.host()));
        assertInstanceOf(
                CollabUndoManager.class,
                FxTestSupport.callOnFx(() -> p.guest().getArea().getUndoManager()));
    }

    /** Tag mirroring, auto-close, snippets and completion skip a change made while this is true. */
    @Test
    void aRemoteEditIsAppliedAsNotTypedHere() throws Exception {
        Pair p = session();
        List<Boolean> seen = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            CodeArea g = p.guest().getArea();
            g.plainTextChanges().subscribe(c -> seen.add(g.getUndoManager().isPerformingAction()));
            p.host().getArea().moveTo(0, 0);
            type(p.host(), "x");
        });
        pump();
        assertEquals(List.of(true), seen);
        FxTestSupport.runOnFx(() -> {
            seen.clear();
            type(p.guest(), "y");
        });
        pump();
        assertEquals(List.of(false), seen, "my own typing is typing");
    }

    /**
     * Anything that re-applies the buffer's undo mode mid-session (leaving read-only, a mode toggle) put the
     * editor's own history back, and remote edits went into it again.
     */
    @Test
    void theSessionsHistorySurvivesAnUndoModeReset() throws Exception {
        Pair p = session();
        FxTestSupport.runOnFx(() -> p.guest().setReadOnly(false)); // re-applies the undo mode
        assertInstanceOf(
                CollabUndoManager.class,
                FxTestSupport.callOnFx(() -> p.guest().getArea().getUndoManager()));
    }

    @Test
    void otherPeoplesCaretsAndFreshTextReachTheOverlay() throws Exception {
        Pair p = session();
        FxTestSupport.runOnFx(() -> p.host().getArea().moveTo(1, 2));
        pump();
        FxTestSupport.runOnFx(() -> {
            int at = p.guest().getArea().getAbsolutePosition(1, 2);
            assertEquals(Selection.caret(at), p.guestSide().peers().get("Host"));
            assertEquals(1, p.guestSide().overlay().peers().size());
            assertTrue(p.guestSide().overlay().isFading(), "the host's name flag is up and will fade");
        });
        FxTestSupport.runOnFx(() -> type(p.host(), "hey"));
        pump();
        FxTestSupport.runOnFx(() -> {
            var authored = p.guestSide().overlay().authored();
            assertEquals(1, authored.size(), "the line the host changed is barred");
            Minimap minimap = FxTestSupport.field(p.guest(), "minimap");
            assertEquals(
                    List.of(1),
                    minimap.peerMarks().stream().map(Minimap.PeerMark::line).toList(),
                    "and the minimap marks the host's line");
        });
        FxTestSupport.runOnFx(() -> {
            var washes = p.guestSide().overlay().washes();
            assertEquals(1, washes.size(), "a word typed letter by letter is one wash");
            int start = p.guest().getArea().getAbsolutePosition(1, 2);
            assertEquals(
                    List.of(start, start + 3),
                    List.of(washes.getFirst().start(), washes.getFirst().end()));
        });
    }

    /** A split's second view shows the other people too, and loses them with the session. */
    @Test
    void aSplitsSecondViewShowsTheOthersToo() throws Exception {
        Pair p = session();
        FxTestSupport.runOnFx(() -> p.guest().setSplit(EditorBuffer.Split.SIDE_BY_SIDE));
        FxTestSupport.runOnFx(() -> p.host().getArea().moveTo(1, 2));
        pump();
        PresenceOverlay twin =
                FxTestSupport.callOnFx(() -> p.guestSide().overlay().twin());
        assertNotNull(twin, "the second view has its own overlay");
        FxTestSupport.runOnFx(() -> {
            assertEquals(1, twin.peers().size());
            assertEquals("Host", twin.peers().getFirst().name());
            assertNotNull(twin.getParent(), "laid over the second view");
        });
        FxTestSupport.runOnFx(() -> p.host().dispose());
        pump();
        FxTestSupport.runOnFx(() -> {
            assertNull(twin.getParent(), "taken away with the session");
            assertTrue(twin.peers().isEmpty());
        });
    }

    /**
     * Narrowing makes the area hold part of the document. That must end the session, not reach the others as an
     * edit deleting everything outside the part shown.
     */
    @Test
    void narrowingASharedBufferEndsTheSessionWithoutTouchingTheOthers() throws Exception {
        Pair p = session();
        FxTestSupport.runOnFx(() -> assertTrue(p.host().narrowTo(10, 19), "line one narrowed"));
        pump();
        assertTrue(p.hostSide().isClosed(), "the host stopped sharing");
        assertTrue(p.guestSide().isClosed(), "and the guest was told");
        assertEquals(TEXT, content(p.guest()), "the guest's copy is whole");
    }

    /**
     * A guest that falls out of step while its edit is still on its way asks for the document again, and is
     * handed back what it had, so the edit can be taken back rather than vanish.
     */
    @Test
    void aGuestReloadedWithUnsentEditsIsHandedThemBack() throws Exception {
        List<String> lost = new ArrayList<>();
        List<String> toHost = new ArrayList<>();
        InMemoryLink.Pair link = InMemoryLink.pair(deliver);
        EditorBuffer guest = FxTestSupport.callOnFx(() -> {
            EditorBuffer g = buffer("");
            BufferCollab side = BufferCollab.guest(g, "doc", "Ana", link.b(), clock::get);
            side.onUnsentEditsLost((now, yours) -> lost.add(now + "|" + yours));
            link.a().onReceive(toHost::add); // the test plays the host
            link.a().send("{\"t\":\"snapshot\",\"d\":\"doc\",\"r\":3,\"text\":\"abc\"}");
            return g;
        });
        pump();
        FxTestSupport.runOnFx(() -> guest.getArea().insertText(3, "X")); // on its way, not acknowledged
        pump();
        assertEquals(1, toHost.size(), "the edit went out");
        FxTestSupport.runOnFx(() -> link.a().send("{\"t\":\"edit\",\"d\":\"doc\",\"r\":4,\"p\":\"Host\",\"op\":[99]}"));
        pump();
        assertTrue(toHost.getLast().contains("resync"), "an edit that does not fit: the guest asks again");
        assertTrue(FxTestSupport.callOnFx(guest::isLoading), "and takes no edits meanwhile");
        FxTestSupport.runOnFx(() -> link.a().send("{\"t\":\"snapshot\",\"d\":\"doc\",\"r\":9,\"text\":\"fresh\"}"));
        pump();
        assertEquals("fresh", content(guest));
        assertEquals(List.of("fresh|abcX"), lost, "its unsent X is handed back");
        assertFalse(FxTestSupport.callOnFx(guest::isLoading));
    }

    @Test
    void closingTheHostsTabEndsTheGuestsSession() throws Exception {
        Pair p = session();
        FxTestSupport.runOnFx(() -> p.host().dispose());
        pump();
        assertTrue(p.hostSide().isClosed());
        assertTrue(p.guestSide().isClosed());
        FxTestSupport.runOnFx(() -> {
            assertFalse(p.guest().getArea().getUndoManager() instanceof CollabUndoManager, "its own history is back");
            assertNull(BufferCollab.of(p.guest()));
            assertTrue(p.guestSide().overlay().peers().isEmpty());
            assertFalse(p.guestSide().overlay().isFading());
            Minimap minimap = FxTestSupport.field(p.guest(), "minimap");
            assertTrue(minimap.peerMarks().isEmpty(), "the minimap's marks go too");
        });
    }

    @Test
    void aBufferInViewModeCannotBeShared() throws Exception {
        FxTestSupport.runOnFx(() -> {
            EditorBuffer b = buffer("x");
            b.setViewMode(true);
            assertEquals("collab.cannot.readOnly", BufferCollab.cannotShare(b));
            assertNull(BufferCollab.cannotShare(buffer("y")));
        });
    }

    @Test
    void mirrorIntoNewWindowOpensASyncedCopy() throws Exception {
        EditorBuffer source = FxTestSupport.callOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            FxTestSupport.call(fx.controller, "addBuffer", new Class[] {EditorBuffer.class, boolean.class}, b, true);
            b.setContent("mirror me\n");
            return b;
        });
        CommandRegistry registry = FxTestSupport.field(fx.controller, "registry");
        int windowsBefore = FxTestSupport.callOnFx(() -> Stage.getWindows().size());
        FxTestSupport.runOnFx(() -> registry.run("collab.mirrorToNewWindow"));
        FxTestSupport.drainFx();
        FxTestSupport.drainFx();
        assertTrue(FxTestSupport.callOnFx(() -> Stage.getWindows().size()) > windowsBefore, "a new window");
        BufferCollab hostSide = FxTestSupport.callOnFx(() -> BufferCollab.of(source));
        assertNotNull(hostSide);
        assertEquals(1, hostSide.hostEndpoint().guests().size());
        EditorBuffer copy = FxTestSupport.callOnFx(this::theMirror);
        assertNotNull(copy, "the copy is a tab of the new window");
        OnFx.until(() -> "mirror me\n".equals(copy.getArea().getText()), "the copy has the text");
        FxTestSupport.runOnFx(() -> {
            source.getArea().moveTo(0, 0);
            type(source, ">");
        });
        OnFx.until(() -> ">mirror me\n".equals(copy.getArea().getText()), "the copy follows the source");
        FxTestSupport.runOnFx(() -> {
            copy.getArea().moveTo(copy.getArea().getLength());
            type(copy, "!");
        });
        OnFx.until(() -> ">mirror me\n!".equals(source.getArea().getText()), "the source follows the copy");
        assertFalse(FxTestSupport.callOnFx(copy::isDirty), "the copy is the host's to save: never unsaved here");
        MainController copyWindow = FxTestSupport.callOnFx(() -> windowOf(copy));
        EditorArea copyTabs = FxTestSupport.field(copyWindow, "editorArea");
        int tabsBefore = FxTestSupport.callOnFx(() -> copyTabs.tabs().size());
        FxTestSupport.runOnFx(() -> BufferCollab.of(copy).unsentEditsLost(">mirror me\n!lost"));
        OnFx.until(() -> copyTabs.tabs().size() == tabsBefore + 1, "a diff of the unsent edits opens beside the copy");
        java.util.Set<String> transientKeys = FxTestSupport.field(fx.windowManager, "transientWindows");
        assertEquals(1, FxTestSupport.callOnFx(transientKeys::size), "the mirror's window is never restored");
        if (System.getProperty("editora.test.shots") != null) {
            FxTestSupport.runOnFx(() -> {
                source.getArea().selectRange(1, 7); // "mirror", selected on the host's side
                copy.getArea().moveTo(copy.getArea().getLength());
                type(copy, " typed in the copy");
            });
            OnFx.until(() -> source.getArea().getText().endsWith("copy"), "the copy's typing arrives");
            OnFx.pulses(3);
            FxTestSupport.drainFx();
            shot(copy, "collab-mirror-copy");
            shot(source, "collab-mirror-source");
        }
        FxTestSupport.runOnFx(source::dispose);
        OnFx.until(() -> BufferCollab.of(copy) == null, "closing the source ends the copy's session");
        assertTrue(FxTestSupport.callOnFx(copy::isDirty), "then the text is the copy's own, and unsaved");
    }

    /** A screenshot of {@code b}'s window for a human to look at; written only with {@code -Deditora.test.shots=<dir>}. */
    private static void shot(EditorBuffer b, String name) throws Exception {
        String dir = System.getProperty("editora.test.shots");
        if (dir != null) {
            javafx.scene.Scene scene = FxTestSupport.callOnFx(() -> b.getArea().getScene());
            FxTestSupport.writeShot(scene, java.nio.file.Path.of(dir, name + ".png"));
        }
    }

    /** The window whose tabs hold {@code b}. */
    private @Nullable MainController windowOf(EditorBuffer b) {
        for (Object holder : FxTestSupport.<List<?>>field(fx.windowManager, "windows")) {
            MainController c = (MainController) FxTestSupport.call(holder, "controller", new Class<?>[] {});
            EditorArea area = FxTestSupport.field(c, "editorArea");
            for (Tab tab : area.tabs()) {
                if (tab.getUserData() == b) {
                    return c;
                }
            }
        }
        return null;
    }

    /** The buffer the mirror command put in another window. */
    private @Nullable EditorBuffer theMirror() {
        for (Object holder : FxTestSupport.<List<?>>field(fx.windowManager, "windows")) {
            MainController c = (MainController) FxTestSupport.call(holder, "controller", new Class<?>[] {});
            if (c == fx.controller) {
                continue;
            }
            EditorArea area = FxTestSupport.field(c, "editorArea");
            Tab tab = area.selectedTab();
            if (tab != null && tab.getUserData() instanceof EditorBuffer b && BufferCollab.of(b) != null) {
                return b;
            }
        }
        return null;
    }
}
