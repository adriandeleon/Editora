package com.editora.ui;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import javafx.event.Event;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.editor.EditorBuffer;
import com.editora.text.LinkedEditRanges;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.multi.MultiCaretManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Server-driven linked editing through a real {@link EditorBuffer}: a caret resting in a tag name asks the wired
 * requester (as the LSP coordinator wires {@code textDocument/linkedEditingRange}), and typing inside the answered
 * ranges edits them all, as one undo step, until an edit leaves the ranges or the word pattern. The built-in HTML
 * pairing stays the fallback while the server has not answered.
 */
@org.junit.jupiter.api.extension.ExtendWith(OffFxInPlace.class) // the heuristic's pair is found off FX in the app
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class LinkedEditingFxTest {

    /** {@code export const A = () => <div className="a">x</div>;}: "div" at 24..27 and 45..48. */
    private static final String TSX = "export const A = () => <div className=\"a\">x</div>;";

    private static final String TS_WORD = "[a-zA-Z0-9:\\-\\._$]*";

    @BeforeAll
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
    }

    /** One ask the buffer made: where, and the callback the server's answer goes to. */
    private record Ask(int line, int column, Consumer<LinkedEditRanges> answer) {}

    /** The current test's asks; an earlier test's buffer, whose caret timer may still fire, records nothing. */
    private final List<Ask> asks = new ArrayList<>();

    private volatile @org.jspecify.annotations.Nullable EditorBuffer current;

    private EditorBuffer buffer(String language, String text, boolean offers) throws Exception {
        synchronized (asks) {
            asks.clear();
        }
        EditorBuffer made = FxTestSupport.callOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setLanguageOverride(language);
            b.setContent(text);
            b.setAutoRenameTag(true);
            b.getNode();
            b.setLspActive(true);
            b.setLinkedEditingRequester(() -> offers, (line, column, answer) -> {
                synchronized (asks) {
                    if (b == current) {
                        asks.add(new Ask(line, column, answer));
                    }
                }
            });
            return b;
        });
        current = made;
        return made;
    }

    /** The caret move armed no resting-caret ask: the debounce is not running, so no ask can follow. */
    private static void assertNoAskArmed(EditorBuffer b) throws Exception {
        javafx.animation.PauseTransition ask =
                FxTestSupport.callOnFx(() -> FxTestSupport.field(FxTestSupport.field(b, "tagRename"), "linkAsk"));
        assertTrue(
                FxTestSupport.callOnFx(() -> ask.getStatus() != javafx.animation.Animation.Status.RUNNING),
                "no linkedEditingRange ask on its way");
    }

    private static CodeArea area(EditorBuffer b) {
        return FxTestSupport.field(b, "area");
    }

    /** Puts the caret at {@code offset} and waits for the resting caret's ask. */
    private Ask restAt(EditorBuffer b, int offset) throws Exception {
        int before;
        synchronized (asks) {
            before = asks.size();
        }
        FxTestSupport.runOnFx(() -> {
            area(b).requestFocus();
            area(b).moveTo(offset);
        });
        FxTestSupport.awaitFxCondition(
                () -> {
                    synchronized (asks) {
                        return asks.size() > before;
                    }
                },
                "the resting caret's linkedEditingRange ask");
        synchronized (asks) {
            return asks.getLast();
        }
    }

    private static LinkedEditRanges ranges(@org.jspecify.annotations.Nullable String word, int... lineStartEnd) {
        var spans = new ArrayList<LinkedEditRanges.Span>();
        for (int i = 0; i < lineStartEnd.length; i += 3) {
            spans.add(new LinkedEditRanges.Span(
                    lineStartEnd[i], lineStartEnd[i + 1], lineStartEnd[i], lineStartEnd[i + 2]));
        }
        return new LinkedEditRanges(spans, word);
    }

    private static void type(CodeArea area, String text) {
        for (int i = 0; i < text.length(); i++) {
            String ch = String.valueOf(text.charAt(i));
            Event.fireEvent(
                    area, new KeyEvent(KeyEvent.KEY_TYPED, ch, ch, KeyCode.UNDEFINED, false, false, false, false));
        }
    }

    private static void backspace(CodeArea area) {
        Event.fireEvent(
                area, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.BACK_SPACE, false, false, false, false));
    }

    @Test
    void typingInAJsxOpenerRenamesTheCloserFromTheServersRanges() throws Exception {
        EditorBuffer b = buffer("typescriptreact", TSX, true);
        Ask ask = restAt(b, 27); // <div|
        assertEquals(0, ask.line());
        assertEquals(27, ask.column());
        FxTestSupport.runOnFx(() -> {
            ask.answer().accept(ranges(TS_WORD, 0, 24, 27, 0, 45, 48));
            type(area(b), "xy");
        });
        assertEquals("export const A = () => <divxy className=\"a\">x</divxy>;", FxTestSupport.callOnFx(b::getContent));
        assertEquals(29, (int) FxTestSupport.callOnFx(() -> area(b).getCaretPosition()), "after the typed text");
    }

    @Test
    void typingInACloserRenamesTheOpenerAndKeepsTheCaret() throws Exception {
        EditorBuffer b = buffer("typescriptreact", TSX, true);
        Ask ask = restAt(b, 48); // </div|
        FxTestSupport.runOnFx(() -> {
            ask.answer().accept(ranges(TS_WORD, 0, 24, 27, 0, 45, 48));
            type(area(b), "xy");
            backspace(area(b));
        });
        assertEquals("export const A = () => <divx className=\"a\">x</divx>;", FxTestSupport.callOnFx(b::getContent));
        assertEquals(
                "export const A = () => <divx className=\"a\">x</divx".length(),
                (int) FxTestSupport.callOnFx(() -> area(b).getCaretPosition()),
                "the opener above grew by one: the caret moved with it");
    }

    @Test
    void oneUndoRevertsAKeystrokeAndItsLinkedEditTogether() throws Exception {
        EditorBuffer b = buffer("typescriptreact", TSX, true);
        Ask ask = restAt(b, 27);
        FxTestSupport.runOnFx(() -> {
            ask.answer().accept(ranges(TS_WORD, 0, 24, 27, 0, 45, 48));
            area(b).replaceText(27, 27, "x");
            area(b).replaceText(28, 28, "y");
        });
        assertEquals("export const A = () => <divxy className=\"a\">x</divxy>;", FxTestSupport.callOnFx(b::getContent));
        FxTestSupport.runOnFx(() -> area(b).undo());
        assertEquals("export const A = () => <divx className=\"a\">x</divx>;", FxTestSupport.callOnFx(b::getContent));
        FxTestSupport.runOnFx(() -> area(b).undo());
        assertEquals(TSX, FxTestSupport.callOnFx(b::getContent));
        FxTestSupport.runOnFx(() -> area(b).redo());
        assertEquals("export const A = () => <divx className=\"a\">x</divx>;", FxTestSupport.callOnFx(b::getContent));
    }

    @Test
    void aFragmentsEmptyRangesTakeANewName() throws Exception {
        String text = "const f = () => <><b>x</b></>;";
        EditorBuffer b = buffer("typescriptreact", text, true);
        Ask ask = restAt(b, 17); // <|>
        FxTestSupport.runOnFx(() -> {
            ask.answer().accept(ranges(TS_WORD, 0, 17, 17, 0, 28, 28));
            type(area(b), "Fragment");
        });
        assertEquals("const f = () => <Fragment><b>x</b></Fragment>;", FxTestSupport.callOnFx(b::getContent));
    }

    @Test
    void aSpaceLeavesTheWordPatternAndEndsTheLink() throws Exception {
        EditorBuffer b = buffer("typescriptreact", TSX, true);
        Ask ask = restAt(b, 27);
        FxTestSupport.runOnFx(() -> {
            ask.answer().accept(ranges(TS_WORD, 0, 24, 27, 0, 45, 48));
            type(area(b), " id"); // an attribute, not a longer name
        });
        assertEquals("export const A = () => <div id className=\"a\">x</div>;", FxTestSupport.callOnFx(b::getContent));
    }

    @Test
    void anEditOutsideTheRangesEndsTheLink() throws Exception {
        EditorBuffer b = buffer("typescriptreact", TSX, true);
        Ask ask = restAt(b, 27);
        FxTestSupport.runOnFx(() -> {
            ask.answer().accept(ranges(TS_WORD, 0, 24, 27, 0, 45, 48));
            area(b).replaceText(0, 0, "\n"); // above the tags: the ranges are dropped, not shifted and reused
            area(b).moveTo(28);
            type(area(b), "x");
        });
        assertEquals("\nexport const A = () => <divx className=\"a\">x</div>;", FxTestSupport.callOnFx(b::getContent));
    }

    @Test
    void anAnswerToAnOlderDocumentIsDropped() throws Exception {
        EditorBuffer b = buffer("typescriptreact", TSX, true);
        Ask ask = restAt(b, 27);
        FxTestSupport.runOnFx(() -> {
            area(b).replaceText(27, 27, "x"); // typed before the answer came: it describes the old text
            ask.answer().accept(ranges(TS_WORD, 0, 24, 27, 0, 45, 48));
            type(area(b), "y");
        });
        assertEquals("export const A = () => <divxy className=\"a\">x</div>;", FxTestSupport.callOnFx(b::getContent));
    }

    @Test
    void rangesWhoseTextDiffersAreRefused() throws Exception {
        EditorBuffer b = buffer("typescriptreact", TSX, true);
        Ask ask = restAt(b, 27);
        FxTestSupport.runOnFx(() -> {
            ask.answer().accept(ranges(TS_WORD, 0, 24, 27, 0, 44, 47)); // "/di" is not "div": a wrong answer
            type(area(b), "x");
        });
        assertEquals("export const A = () => <divx className=\"a\">x</div>;", FxTestSupport.callOnFx(b::getContent));
    }

    @Test
    void theAutoRenameTagSettingTurnsItOff() throws Exception {
        EditorBuffer b = buffer("typescriptreact", TSX, true);
        Ask ask = restAt(b, 27);
        FxTestSupport.runOnFx(() -> {
            ask.answer().accept(ranges(TS_WORD, 0, 24, 27, 0, 45, 48));
            b.setAutoRenameTag(false);
            type(area(b), "x");
        });
        assertEquals("export const A = () => <divx className=\"a\">x</div>;", FxTestSupport.callOnFx(b::getContent));
        int asked;
        synchronized (asks) {
            asked = asks.size();
        }
        FxTestSupport.runOnFx(() -> area(b).moveTo(25));
        assertNoAskArmed(b);
        synchronized (asks) {
            assertEquals(asked, asks.size(), "no ask while the setting is off");
        }
    }

    @Test
    void aCaretOutsideATagNameDoesNotAsk() throws Exception {
        EditorBuffer b = buffer("typescriptreact", TSX, true);
        FxTestSupport.runOnFx(() -> {
            area(b).requestFocus();
            area(b).moveTo(30); // inside className
        });
        assertNoAskArmed(b);
        synchronized (asks) {
            assertTrue(asks.isEmpty(), "asked: " + asks);
        }
    }

    @Test
    void aServerWithoutTheCapabilityIsNotAsked() throws Exception {
        EditorBuffer b = buffer("html", "<div>text</div>", false);
        FxTestSupport.runOnFx(() -> {
            area(b).requestFocus();
            area(b).moveTo(4);
        });
        assertNoAskArmed(b);
        synchronized (asks) {
            assertTrue(asks.isEmpty(), "asked: " + asks);
        }
        FxTestSupport.runOnFx(() -> type(area(b), "x"));
        assertEquals("<divx>text</divx>", FxTestSupport.callOnFx(b::getContent), "the built-in pairing");
    }

    @Test
    void htmlFallsBackToTheBuiltInPairingUntilTheServerAnswers() throws Exception {
        EditorBuffer b = buffer("html", "<div>text</div>", true);
        restAt(b, 4); // asked, never answered
        FxTestSupport.runOnFx(() -> type(area(b), "x"));
        assertEquals("<divx>text</divx>", FxTestSupport.callOnFx(b::getContent));
    }

    @Test
    void anHtmlServerSayingNothingIsLinkedThereWins() throws Exception {
        EditorBuffer b = buffer("html", "<div>text</div>", true);
        Ask ask = restAt(b, 4);
        FxTestSupport.runOnFx(() -> {
            ask.answer().accept(LinkedEditRanges.NONE);
            type(area(b), "x");
        });
        assertEquals("<divx>text</div>", FxTestSupport.callOnFx(b::getContent));
    }

    @Test
    void severalCaretsNeitherAskNorLink() throws Exception {
        EditorBuffer b = buffer("typescriptreact", TSX, true);
        Ask ask = restAt(b, 27);
        FxTestSupport.runOnFx(() -> {
            ask.answer().accept(ranges(TS_WORD, 0, 24, 27, 0, 45, 48));
            b.setMultiCaretEnabled(true);
            area(b).moveTo(27);
            Object multi = FxTestSupport.field(FxTestSupport.field(b, "caretOps"), "multiCaret");
            MultiCaretManager<?, ?, ?> manager =
                    (MultiCaretManager<?, ?, ?>) FxTestSupport.call(multi, "getManager", new Class<?>[] {});
            manager.addCaretAt(48);
            area(b).requestFocus();
            type(area(b), "z");
        });
        assertEquals("export const A = () => <divz className=\"a\">x</divz>;", FxTestSupport.callOnFx(b::getContent));
        FxTestSupport.runOnFx(() -> type(area(b), "q"));
        assertEquals(
                "export const A = () => <divzq className=\"a\">x</divzq>;",
                FxTestSupport.callOnFx(b::getContent),
                "each caret typed once: nothing mirrored on top");
    }

    @Test
    void theLinkFollowsSeveralEditsAndAFreshAnswerReplacesIt() throws Exception {
        EditorBuffer b = buffer("typescriptreact", TSX, true);
        Ask ask = restAt(b, 27);
        FxTestSupport.runOnFx(() -> {
            ask.answer().accept(ranges(TS_WORD, 0, 24, 27, 0, 45, 48));
            for (int i = 0; i < 3; i++) {
                backspace(area(b));
            }
            type(area(b), "section");
        });
        String renamed = "export const A = () => <section className=\"a\">x</section>;";
        assertEquals(renamed, FxTestSupport.callOnFx(b::getContent));
        // The typing re-armed the resting-caret ask: it comes for the new document.
        Ask again = FxTestSupport.awaitFxValue(
                () -> {
                    synchronized (asks) {
                        return asks.size() > 1 ? asks.getLast() : null;
                    }
                },
                "the re-ask after typing",
                Duration.ofSeconds(5));
        assertEquals(31, again.column());
    }
}
