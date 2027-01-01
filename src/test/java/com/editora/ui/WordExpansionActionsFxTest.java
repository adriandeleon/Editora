package com.editora.ui;

import java.util.ArrayList;
import java.util.List;

import com.editora.editor.EditorBuffer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Complete Word from Open Files, pressed as a user presses it. */
@Tag("fx")
@ExtendWith(OffFxInPlace.class)
class WordExpansionActionsFxTest {

    private final List<EditorBuffer> buffers = new ArrayList<>();
    private final List<String> statuses = new ArrayList<>();
    private final WordExpansionActions words =
            new WordExpansionActions(() -> buffers.get(0), action -> buffers.forEach(action), statuses::add);

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTestSupport.runOnFx(() -> buffers.forEach(EditorBuffer::dispose));
    }

    private EditorBuffer open(String text) throws Exception {
        EditorBuffer b = FxTestSupport.callOnFx(() -> {
            EditorBuffer created = new EditorBuffer();
            created.setContent(text);
            created.setMultiCaretEnabled(true);
            return created;
        });
        buffers.add(b);
        return b;
    }

    private void press() throws Exception {
        FxTestSupport.runOnFx(words::completeWord);
        FxTestSupport.runOnFx(() -> {}); // the answer, when it comes a turn later
    }

    private static String text(EditorBuffer b) throws Exception {
        return FxTestSupport.callOnFx(b::getContent);
    }

    @Test
    void eachPressPutsTheNextWordThereAndThenWhatWasTyped() throws Exception {
        EditorBuffer b = open("alpha alpine al");
        open("also");
        FxTestSupport.runOnFx(() -> b.getArea().moveTo(15));
        List<String> seen = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            press();
            seen.add(text(b).substring(13));
        }
        assertEquals(List.of("alpine", "alpha", "also", "al", "alpine"), seen);
        assertEquals(tr("status.completeWord.shown", 1, 3), statuses.get(0));
        assertEquals(tr("status.completeWord.typed", 3), statuses.get(3));
    }

    @Test
    void movingTheCaretStartsAfresh() throws Exception {
        EditorBuffer b = open("alpha beta al be");
        FxTestSupport.runOnFx(() -> b.getArea().moveTo(13));
        press();
        FxTestSupport.runOnFx(() -> b.getArea().moveTo(b.getArea().getLength()));
        press();
        assertEquals("alpha beta alpha beta", text(b));
    }

    @Test
    void everyCaretWithTheSameWordIsCompleted() throws Exception {
        EditorBuffer b = open("total\nto\nto\nx");
        FxTestSupport.runOnFx(() ->
                b.placeOccurrenceCarets(List.of(new int[] {8, 8}, new int[] {11, 11}, new int[] {13, 13}), 8));
        press();
        assertEquals("total\ntotal\ntotal\nx", text(b));
    }

    @Test
    void withoutAWordOrAMatchNothingChangesAndTheStatusSaysWhy() throws Exception {
        EditorBuffer b = open("one tw ");
        FxTestSupport.runOnFx(() -> b.getArea().moveTo(7));
        press();
        FxTestSupport.runOnFx(() -> b.getArea().moveTo(6));
        press();
        assertEquals("one tw ", text(b));
        assertEquals(List.of(tr("status.completeWord.noWord"), tr("status.completeWord.none", "tw")), statuses);
    }
}
