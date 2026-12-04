package com.editora.ui;

import java.util.ArrayDeque;
import java.util.List;

import com.editora.collab.InMemoryLink;
import com.editora.editor.EditorBuffer;
import com.editora.editor.collab.BufferCollab;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Text someone else inserts exactly at one of my extra carets leaves that caret a caret. The primary caret needed a
 * fix for this ({@code BufferCollab.applyRemote}: the multi-change moves it past the insert but leaves its anchor);
 * the fork's extra carets move whole, and this pins that they still do.
 */
@Tag("fx")
@ExtendWith(OffFxInPlace.class) // Add Carets to Line Ends works its carets out off the FX thread in the app
class CollabCaretsFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @Test
    void anInsertAtAnExtraCaretDoesNotSelectIt() throws Exception {
        ArrayDeque<Runnable> wire = new ArrayDeque<>();
        FxTestSupport.runOnFx(() -> {
            EditorBuffer host = new EditorBuffer();
            EditorBuffer guest = new EditorBuffer();
            try {
                host.setContent("ab\ncd\n");
                host.getNode();
                guest.getNode();
                guest.setMultiCaretEnabled(true);
                BufferCollab hostSide = BufferCollab.host(host, "doc", "Host", System::currentTimeMillis);
                InMemoryLink.Pair link = InMemoryLink.pair(wire::addLast);
                BufferCollab.guest(guest, "doc", "Ana", link.b(), System::currentTimeMillis);
                hostSide.hostEndpoint().join("Ana", link.a());
                drain(wire);

                guest.getArea().selectRange(0, 5);
                guest.splitSelectionIntoLines(true, n -> {}); // carets at the ends of "ab" and "cd"
                assertEquals("2-2 5-5", carets(guest));

                host.getArea().insertText(5, "X"); // exactly at the guest's second caret
                drain(wire);
                assertEquals("ab\ncdX\n", guest.getArea().getText());
                assertEquals("2-2 6-6", carets(guest), "both still carets, the second past the X");
            } finally {
                host.dispose();
                guest.dispose();
            }
        });
    }

    private static void drain(ArrayDeque<Runnable> wire) {
        while (!wire.isEmpty()) {
            wire.removeFirst().run();
        }
    }

    private static String carets(EditorBuffer b) {
        StringBuilder out = new StringBuilder();
        List<int[]> all = b.caretSelections();
        for (int[] s : all) {
            out.append(s[0]).append('-').append(s[1]).append(' ');
        }
        return out.toString().trim();
    }
}
