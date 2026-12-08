package com.editora.ui;

import java.nio.file.Path;

import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.config.ConfigManager;
import com.editora.editor.EditorBuffer;
import com.editora.snippet.Snippet;
import com.editora.snippet.SnippetManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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

    @TempDir
    Path cfg;

    /**
     * Tab after {@code typed} in {@code file}, with the real bundled snippets ({@code html.json} has one for almost
     * every element name: {@code a}, {@code li}, {@code p}, …) as the app wires them.
     */
    private String tabWithBundledSnippets(String typed, String file) throws Exception {
        SnippetManager manager = new SnippetManager(new ConfigManager(cfg));
        // Read off the FX thread first: on it, a language not loaded yet is warmed in the background (no match yet).
        for (String lang : new String[] {"html", "html-template", "handlebars", "javascript", "css"}) {
            manager.byTabTrigger(lang, "a");
        }
        assertNotNull(manager.byTabTrigger("html", "li"), "the bundled li snippet");
        return FxTestSupport.callOnFx(() -> {
            EditorBuffer b = new EditorBuffer();
            b.setPath(Path.of("/nonexistent/editora-emmet/" + file));
            b.setSnippetProvider((lang, prefix) -> manager.byTabTrigger(b.snippetLanguage(lang), prefix));
            b.setEmmet(true);
            b.setContent(typed);
            b.getArea().moveTo(typed.length());
            b.getArea().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.TAB, false, false, false, false));
            return b.getArea().getText();
        });
    }

    /** EDIT-1: an abbreviation ending in an element name is Emmet's, not that element's bundled snippet. */
    @Test
    void anAbbreviationEndingInAnElementNameBeatsItsBundledSnippet() throws Exception {
        assertEquals("<ul>\n    <li></li>\n</ul>", tabWithBundledSnippets("ul>li", "page.html"));
        String nav = tabWithBundledSnippets("ul.nav>li.item*3>a", "page.html");
        assertFalse(nav.contains("ul.nav"), nav);
        assertEquals(3, nav.split("<a href=\"\">", -1).length - 1, nav);
        String card = tabWithBundledSnippets(".card>h2+p", "page.html");
        assertTrue(card.startsWith("<div class=\"card\">") && card.contains("<h2></h2>"), card);
        assertFalse(card.contains(".card"), card);
        // a whole-token snippet still wins
        assertEquals("<a href=\"\"></a>", tabWithBundledSnippets("a", "page.html"));
    }

    /** EDIT-3: no Emmet (nor HTML snippet) in a template's script, inside a tag, or on a hyphenated word. */
    @Test
    void tabLeavesScriptsTagsAndHyphenatedWordsAlone() throws Exception {
        String script = "<script>\nconst n = a.length";
        assertFalse(tabWithBundledSnippets(script, "tpl.njk").contains("<a "), "Emmet in a template's script");
        String total = "<script>\nconst total = a";
        assertFalse(tabWithBundledSnippets(total, "tpl.njk").contains("<a "), "the HTML a snippet in a script");
        assertFalse(tabWithBundledSnippets("<div class=\"x\" a.b", "tpl.ejs").contains("<a "), "inside a tag");
        assertFalse(tabWithBundledSnippets("{{ a.title", "tpl.hbs").contains("<a "), "inside a template tag");
        String prose = "<p>A self-contained";
        assertFalse(tabWithBundledSnippets(prose, "page.html").contains("<self-contained>"), "a hyphenated word");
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
