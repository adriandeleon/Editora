package com.editora.ui;

import java.nio.file.Path;

import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.editor.EditorBuffer;
import com.editora.snippet.Snippet;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tab expands an Emmet abbreviation in an HTML file where no snippet matches; a word stays a word. */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class EmmetTabFxTest {

    @BeforeAll
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static EditorBuffer html(String typed, boolean emmet) {
        EditorBuffer b = new EditorBuffer();
        b.setPath(Path.of("/nonexistent/editora-emmet/page.html"));
        b.setSnippetProvider(
                (lang, prefix) -> "pg".equals(prefix) ? new Snippet("p", "pg", "<p>snip</p>", "", lang) : null);
        b.setEmmet(emmet);
        b.setContent(typed);
        b.getArea().moveTo(typed.length());
        return b;
    }

    private static String tab(String typed, boolean emmet) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            EditorBuffer b = html(typed, emmet);
            b.getArea().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.TAB, false, false, false, false));
            return b.getArea().getText();
        });
    }

    @Test
    void tabExpandsAnAbbreviationIndentedWithTheLine() throws Exception {
        // the line's own indent, then the buffer's unit (4 spaces) per level
        assertEquals("  <ul>\n      <li></li>\n      <li></li>\n  </ul>", tab("  ul>li*2", true));
        assertEquals("<p>Hello world</p>", tab("p{Hello world}", true), "a space in the text");
        assertEquals("<div><p>x</p>", tab("<div>p{x}", true), "right after a tag");
    }

    @Test
    void aSnippetStillWinsAndAWordIsLeftAlone() throws Exception {
        assertEquals("<p>snip</p>", tab("pg", true));
        assertFalse(tab("hello", true).contains("<hello>"), "a word, not an element");
        assertFalse(tab("ul>li", false).contains("<ul>"), "Emmet off");
    }

    @Test
    void theCommandExpandsWhatTabLeavesAlone() throws Exception {
        String out = FxTestSupport.callOnFx(() -> {
            EditorBuffer b = html("my-card", true);
            assertTrue(b.expandEmmetAtCaret());
            return b.getArea().getText();
        });
        assertEquals("<my-card></my-card>", out);
        assertFalse(FxTestSupport.callOnFx(() -> html("  ", true).expandEmmetAtCaret()));
    }
}
