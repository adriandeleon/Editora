package com.editora.ui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.command.CommandRegistry;
import com.editora.editor.CaretLook;
import com.editora.editor.EditorBuffer;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Editing commands, motions and typing assists at every caret, run through the real commands and keys. The carets are
 * written into the text: {@code ^} is a caret, {@code <} and {@code >} are the two ends of a selection, and {@code /}
 * in a CSV row is a line break. Every edit must be undone by one Undo.
 */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MultiCaretCommandsFxTest {

    private FxWindowFixture fx;
    private CommandRegistry registry;

    @BeforeAll
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        fx = FxWindowFixture.create();
        registry = FxTestSupport.field(fx.controller, "registry");
    }

    @AfterAll
    void tearDown() throws Exception {
        if (fx != null) {
            fx.dispose();
        }
    }

    @ParameterizedTest(name = "{0}: {1}")
    @CsvSource(
            delimiter = ';',
            value = {
                // lines
                "edit.duplicateLine; a^b/cd/e^f; ab/a^b/cd/ef/e^f",
                "edit.moveLineDown; a^/b^/c; c/a^/b^",
                "edit.moveLineUp; a/^b/c/^d; ^b/a/^d/c",
                "edit.deleteLine; a/b^/c^; a^",
                "edit.transposeLines; a/b^/c/d^; b/a/^d/c^",
                "edit.toggleComment; a^/b/c^; // a^/b/// c^",
                "edit.toggleComment; // a^/// b^; a^/b^",
                "edit.toggleComment; a^b^; // a^b^",
                // case
                "edit.upcaseWord; ^ab cd/^ef gh; AB^ cd/EF^ gh",
                "edit.capitalizeWord; ^ab cd/^ef gh; Ab^ cd/Ef^ gh",
                "edit.upcaseRegion; <ab> cd <ef>; AB^ cd EF^",
                "edit.case.snake; fooB^ar x/bazQ^ux; <foo_bar> x/<baz_qux>",
                "edit.case.snake; fo^oB^ar; <foo_bar>",
                "edit.transposeChars; ab^/cd^; ba^/dc^",
                "edit.transposeWords; aa^ bb/cc^ dd; bb aa^/dd cc^",
                // kills and deletes
                "edit.killWord; ^ab cd/^ef gh; ^ cd/^ gh",
                "edit.killWord; ^a^bc d; ^ d",
                "edit.backwardKillWord; ab cd^/ef gh^; ab ^/ef ^",
                "edit.backwardKillWord; ab^cd^ e; ^ e",
                "edit.killLine; a^b/c^d; a^/c^",
                "edit.killWholeLine; a^/b/c^/d; ^b/^d",
                "edit.killSexp; f^(a) g^(b); f^ g^",
                "edit.deleteSubwordForward; ^fooBar ^bazQux; ^Bar ^Qux",
                "edit.deleteSubwordBackward; fooBar^ bazQux^; foo^ baz^",
                "edit.deleteChar; ^ab ^cd; ^b ^d",
                "edit.deleteHorizontalSpace; a ^ b/c ^ d; a^b/c^d",
                "edit.justOneSpace; a ^  b/c ^  d; a ^b/c ^d",
                "edit.openLine; a^b/c^d; a^/b/c^/d",
                // every selection's lines
                "edit.sortLinesAsc; <b/a>/x/<d/c>; <a/b>/x/<c/d>",
            })
    void editsAtEveryCaretAsOneUndoStep(String command, String before, String after) throws Exception {
        EditorBuffer b = open(lines(before), "java");
        String text = content(b);
        run(b, command);
        assertEquals(lines(after), shown(b));
        run(b, "edit.undo");
        assertEquals(text, content(b), "one undo takes all of it back");
    }

    @ParameterizedTest(name = "{0}: {1}")
    @CsvSource(
            delimiter = ';',
            value = {
                "nav.subwordForward; ^fooBar ^bazQux; foo^Bar baz^Qux",
                "nav.subwordBackward; fooBar^ bazQux^; foo^Bar baz^Qux",
                "nav.lineStart; '  ab^/  cd^'; '  ^ab/  ^cd'",
                "nav.lineEnd; ^ab/^cd; ab^/cd^",
                "nav.backToIndentation; '  ab^/  cd^'; '  ^ab/  ^cd'",
                "nav.paragraphForward; ^a//b/^c; a/^/b/c^",
                "nav.forwardSexp; ^(a) (^(b)); (a)^ ((b)^)",
                "nav.backwardSexp; (a)^ (b)^; ^(a) ^(b)",
                "nav.matchingBracket; ^(a) ^[b]; (a^) [b^]",
                "edit.markSexp; ^(a) ^(b); <(a)> <(b)>",
                "edit.selectToBracket; ^(a) ^[b]; <(a)> <[b]>",
                "edit.expandSelection; a^a bb c^c; <aa> bb <cc>",
            })
    void movesAndSelectsAtEveryCaret(String command, String before, String after) throws Exception {
        EditorBuffer b = open(before.replace('/', '\n'), "java");
        run(b, command);
        assertEquals(after.replace('/', '\n'), shown(b));
    }

    @Test
    void theMarkExtendsEveryCaretsSelection() throws Exception {
        EditorBuffer b = open("^fooBar\n^bazQux", "java");
        run(b, "edit.setMark");
        run(b, "nav.subwordForward");
        assertEquals("<foo>Bar\n<baz>Qux", shown(b));
        run(b, "edit.cancel");
    }

    @Test
    void shrinkSelectionGoesBackAtEveryCaret() throws Exception {
        EditorBuffer b = open("a^a bb\nc^c", "java");
        run(b, "edit.expandSelection");
        run(b, "edit.expandSelection");
        run(b, "edit.shrinkSelection");
        assertEquals("<aa> bb\n<cc>", shown(b));
        run(b, "edit.shrinkSelection");
        assertEquals("a^a bb\nc^c", shown(b));
    }

    @Test
    void aKillAtSeveralCaretsIsYankedBackToEach() throws Exception {
        EditorBuffer b = open("^ab cd x\n^ef gh y", "java");
        run(b, "edit.killWord");
        run(b, "edit.killWord"); // goes on from the first: one entry, longer at each caret
        assertEquals("^ x\n^ y", shown(b));
        run(b, "nav.lineEnd");
        run(b, "edit.paste");
        assertEquals(" xab cd^\n yef gh^", shown(b));
    }

    @Test
    void wholeLinesKilledAtSeveralCaretsComeBackAsLines() throws Exception {
        EditorBuffer b = open("^a\nx\n^b\ny", "java");
        run(b, "edit.killWholeLine");
        assertEquals("^x\n^y", shown(b));
        run(b, "edit.paste");
        assertEquals("a\n^x\nb\n^y", shown(b));
    }

    @Test
    void shrinkSelectionForgetsItsStepsAfterAnEdit() throws Exception {
        EditorBuffer b = open("a^a b^b\ncc dd ee", "java");
        run(b, "edit.expandSelection");
        run(b, "edit.expandSelection"); // both reach the line: one selection, and the step back is two carets
        List<int[]> wide = FxTestSupport.callOnFx(b::caretSelections);
        FxTestSupport.runOnFx(() -> b.getArea().deleteText(6, b.getArea().getLength())); // below the selection
        run(b, "edit.shrinkSelection");
        assertEquals(wide.size(), FxTestSupport.callOnFx(b::caretSelections).size(), "the text it knew is gone");
    }

    // --- typing --------------------------------------------------------------------------------

    @Test
    void enterIndentsAtEveryCaret() throws Exception {
        EditorBuffer b = open("if (a) {^\n}\n    if (b) {^\n    }", "java");
        press(b, KeyCode.ENTER);
        assertEquals("if (a) {\n    ^\n}\n    if (b) {\n        ^\n    }", shown(b));
        run(b, "edit.undo");
        assertEquals("if (a) {\n}\n    if (b) {\n    }", content(b), "one undo takes all of it back");
    }

    @Test
    void enterReplacesSelectionsAndIndents() throws Exception {
        EditorBuffer b = open("    a<bc>\n    d<ef>", "java");
        press(b, KeyCode.ENTER);
        assertEquals("    a\n    ^\n    d\n    ^", shown(b));
        run(b, "edit.undo");
        assertEquals("    abc\n    def", content(b));
    }

    @Test
    void bracketsPairAndAreTypedOverAtEveryCaret() throws Exception {
        EditorBuffer b = open("f^\ng^", "java");
        type(b, "(");
        assertEquals("f(^)\ng(^)", shown(b));
        type(b, "x");
        assertEquals("f(x^)\ng(x^)", shown(b));
        type(b, ")");
        assertEquals("f(x)^\ng(x)^", shown(b));
    }

    @Test
    void aBracketPairsOnlyWhereOneCaretWouldPairIt() throws Exception {
        EditorBuffer b = open("f^\ng^x", "java");
        type(b, "(");
        assertEquals("f(^)\ng(^x", shown(b));
    }

    @Test
    void aBracketWrapsEverySelection() throws Exception {
        EditorBuffer b = open("<ab> <cd>", "java");
        type(b, "(");
        assertEquals("(<ab>) (<cd>)", shown(b));
    }

    @Test
    void backspaceTakesEmptyPairsAndIndentation() throws Exception {
        EditorBuffer b = open("f(^)\ng(^)", "java");
        press(b, KeyCode.BACK_SPACE);
        assertEquals("f^\ng^", shown(b));
        EditorBuffer plain = open("ab^\ncd^", "java");
        press(plain, KeyCode.BACK_SPACE);
        assertEquals("a^\nc^", shown(plain));
    }

    @Test
    void aClosingBraceAlignsEveryLine() throws Exception {
        EditorBuffer b = open("if (a) {\n    ^\nif (b) {\n    ^", "java");
        type(b, "}");
        assertEquals("if (a) {\n}^\nif (b) {\n}^", shown(b));
        run(b, "edit.undo");
        assertEquals("if (a) {\n    \nif (b) {\n    ", content(b));
    }

    @Test
    void enterContinuesMarkdownItemsAtEveryCaret() throws Exception {
        EditorBuffer b = open("- a^\n\ntext\n\n- b^", "markdown");
        press(b, KeyCode.ENTER);
        assertEquals("- a\n- ^\n\ntext\n\n- b\n- ^", shown(b));
    }

    @Test
    void aReplayedMacroTypesAtEveryCaret() throws Exception {
        EditorBuffer b = open("f^\ng^", "java");
        FxTestSupport.runOnFx(() -> b.typeString("(x)"));
        assertEquals("f(x)^\ng(x)^", shown(b));
    }

    @Test
    void tabIndentsLinesTwoSelectionsShareOnce() throws Exception {
        EditorBuffer b = open("<a1\nb>2 <x\nc3>\nd4", "java");
        press(b, KeyCode.TAB);
        assertEquals("    a1\n    b2 x\n    c3\nd4", content(b));
    }

    // --- rig -----------------------------------------------------------------------------------

    /** A CSV row's text: {@code /} is a line break, {@code //} a comment, {@code ///} a break and a comment. */
    private static String lines(String row) {
        return row.replace("///", "\n\u0001")
                .replace("//", "\u0001")
                .replace('/', '\n')
                .replace("\u0001", "//");
    }

    private void run(EditorBuffer b, String id) throws Exception {
        FxTestSupport.runOnFx(() -> registry.run(id));
        if (id.equals("edit.toggleComment")) {
            String before = content(b);
            FxTestSupport.awaitFxCondition(() -> !b.getContent().equals(before) || b.isDirty(), "the comment edit");
        }
        FxTestSupport.awaitFxCondition(() -> !CaretLook.busy(b.getArea()), "the search to land");
    }

    private static String content(EditorBuffer b) throws Exception {
        return FxTestSupport.callOnFx(b::getContent);
    }

    /** A buffer of {@code marked}'s text in the window, its carets and selections where the marks are. */
    private EditorBuffer open(String marked, String language) throws Exception {
        StringBuilder text = new StringBuilder();
        List<int[]> carets = new ArrayList<>();
        int start = -1;
        for (char c : marked.toCharArray()) {
            if (c == '^') {
                carets.add(new int[] {text.length(), text.length()});
            } else if (c == '<') {
                start = text.length();
            } else if (c == '>') {
                carets.add(new int[] {start, text.length()});
            } else {
                text.append(c);
            }
        }
        return FxTestSupport.callOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setContent(text.toString());
            b.setLanguageOverride(language);
            FxTestSupport.call(fx.controller, "addBuffer", new Class[] {EditorBuffer.class, boolean.class}, b, true);
            b.setMultiCaretEnabled(true);
            b.markClean();
            b.getArea().requestFocus();
            b.placeOccurrenceCarets(carets, carets.get(0)[0]);
            assertEquals(carets.size(), b.caretSelections().size(), "the rig placed every caret");
            assertFalse(b.isDirty());
            return b;
        });
    }

    /** The text with every caret and selection marked in it. */
    private static String shown(EditorBuffer b) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            StringBuilder out = new StringBuilder(b.getContent());
            List<int[]> carets = new ArrayList<>(b.caretSelections());
            carets.sort(
                    Comparator.comparingInt((int[] c) -> Math.min(c[0], c[1])).reversed());
            for (int[] c : carets) {
                if (c[0] == c[1]) {
                    out.insert(c[0], '^');
                } else {
                    out.insert(Math.max(c[0], c[1]), '>');
                    out.insert(Math.min(c[0], c[1]), '<');
                }
            }
            return out.toString();
        });
    }

    private static void type(EditorBuffer b, String text) throws Exception {
        FxTestSupport.runOnFx(() -> {
            CodeArea area = b.getArea();
            area.fireEvent(new KeyEvent(KeyEvent.KEY_TYPED, text, text, KeyCode.UNDEFINED, false, false, false, false));
        });
    }

    private static void press(EditorBuffer b, KeyCode code) throws Exception {
        FxTestSupport.runOnFx(() ->
                b.getArea().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false)));
    }
}
