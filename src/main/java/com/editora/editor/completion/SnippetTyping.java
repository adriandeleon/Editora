package com.editora.editor.completion;

import java.nio.file.Path;
import java.util.Collection;
import java.util.function.BiFunction;

import javafx.scene.input.Clipboard;

import com.editora.editops.Commenter;
import com.editora.editops.HtmlCaretRegion;
import com.editora.editops.LineEndings;
import com.editora.editops.ShellScripts;
import com.editora.editor.EditorBuffer;
import com.editora.snippet.Emmet;
import com.editora.snippet.ParsedSnippet;
import com.editora.snippet.Snippet;
import com.editora.snippet.SnippetParser;
import com.editora.snippet.TabExpansion;
import com.editora.snippet.VariableResolver;
import com.editora.text.HtmlElements;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.model.TwoDimensional;
import org.jspecify.annotations.Nullable;

/**
 * What {@link EditorBuffer} reads off a view to expand a snippet there: the trigger before the caret, and
 * the variables of the place it expands at. Kept out of the buffer class; both are short, bounded reads.
 */
public final class SnippetTyping {

    private SnippetTyping() {}

    /**
     * The trigger Tab would expand at {@code a}'s caret — its {@link TabExpansion.Match#start()} an absolute
     * offset — or null when there is none or Tab may not expand here (see {@link TabExpansion#allowed}).
     * Looks at the caret's line only, and at no more of it than the completion prefix does.
     */
    public static TabExpansion.@Nullable Match triggerAtCaret(
            CodeArea a, String language, boolean prose, BiFunction<String, String, Snippet> provider) {
        return triggerAtCaret(a, language, prose, provider, false);
    }

    /**
     * {@code offered}: the trigger is being looked up for the completion popup or its ghost, which show what
     * they would expand — there an inline word trigger is offered in the middle of a sentence too; a bare Tab
     * expands it only when the word is alone on its line.
     */
    public static TabExpansion.@Nullable Match triggerAtCaret(
            CodeArea a, String language, boolean prose, BiFunction<String, String, Snippet> provider, boolean offered) {
        return triggerAtCaret(a, language, prose, provider, offered, false);
    }

    /**
     * {@code emmet}: in HTML (and its templates), where no snippet's trigger ends at the caret, an Emmet abbreviation
     * that Tab expands by itself ({@link Emmet#expandsOnTab}) is the trigger, its expansion the snippet.
     */
    public static TabExpansion.@Nullable Match triggerAtCaret(
            CodeArea a,
            String language,
            boolean prose,
            BiFunction<String, String, Snippet> provider,
            boolean offered,
            boolean emmet) {
        int caret = a.getCaretPosition();
        String snippetLang = snippetLanguageAt(a, caret, language); // Tab after `col` in a <style> is CSS's (B5)
        if (snippetLang == null) {
            return null;
        }
        int base =
                Math.max(a.getAbsolutePosition(a.getCurrentParagraph(), 0), caret - BufferCompletion.PREFIX_LOOKBACK);
        String before = a.getText(base, caret);
        TabExpansion.Match m = TabExpansion.find(before, prefix -> provider.apply(snippetLang, prefix));
        if (emmet && EMMET_LANGUAGES.contains(snippetLang) && !HtmlCaretRegion.inTemplateTag(before, 0)) {
            m = preferEmmet(m, emmetAt(before));
        }
        if (m == null) {
            return null;
        }
        // base is the line start unless the line is longer than the lookback — then nothing is at its start.
        boolean lineStart = base == a.getAbsolutePosition(a.getCurrentParagraph(), 0);
        boolean block = TabExpansion.blockLevel(m.snippet().body());
        if (prose && block && !(lineStart && TabExpansion.fitsInProse(before, m.start(), m.snippet()))) {
            return null;
        }
        if (prose && !block && !offered) {
            String line = a.getText(a.getCurrentParagraph());
            String after = line.substring(Math.min(a.getCaretColumn(), line.length()));
            if (!(lineStart && TabExpansion.inlineFitsInProse(before, m.start(), after))) {
                return null;
            }
        }
        // The highlighter's classes say where the trigger sits. A trigger typed a moment ago may not be
        // restyled yet, so the character before it is asked too: both are comment or string inside one.
        int start = base + m.start();
        boolean scoped = inCommentOrString(a, start) || start > base && inCommentOrString(a, start - 1);
        return TabExpansion.allowed(language, prose, scoped) ? new TabExpansion.Match(start, m.snippet()) : null;
    }

    /**
     * Which of a snippet match and an Emmet match Tab expands: the one that starts first, so takes in more of what was
     * typed, and the snippet when they start together. In {@code ul>li} the snippet lookup finds the bundled {@code
     * li} at the end, and expanding only that left {@code ul><li></li>} (release review EDIT-1); a snippet whose
     * trigger is the whole token ({@code a}, {@code pg}) still wins. Pure.
     */
    static TabExpansion.@Nullable Match preferEmmet(
            TabExpansion.@Nullable Match snippet, TabExpansion.@Nullable Match emmet) {
        if (emmet == null) {
            return snippet;
        }
        return snippet == null || emmet.start() < snippet.start() ? emmet : snippet;
    }

    /** The snippet languages Emmet expands in: HTML and the HTML templates. */
    private static final java.util.Set<String> EMMET_LANGUAGES =
            java.util.Set.of("html", HtmlElements.TEMPLATE_LANGUAGE, HtmlElements.HANDLEBARS_LANGUAGE);

    /**
     * The Emmet abbreviation that ends at {@code a}'s caret, whatever it names ({@code emmet.expandAbbreviation}), its
     * start absolute; null when the text before the caret is none.
     */
    public static TabExpansion.@Nullable Match emmetAtCaret(CodeArea a) {
        int caret = a.getCaretPosition();
        int base =
                Math.max(a.getAbsolutePosition(a.getCurrentParagraph(), 0), caret - BufferCompletion.PREFIX_LOOKBACK);
        String before = a.getText(base, caret);
        int start = Emmet.abbreviationStart(before);
        Snippet snippet = start < 0 ? null : Emmet.snippet(before.substring(start));
        return snippet == null ? null : new TabExpansion.Match(base + start, snippet);
    }

    /** The Emmet abbreviation that ends {@code before}, as a trigger Tab expands, or null. Pure. */
    static TabExpansion.@Nullable Match emmetAt(String before) {
        int start = Emmet.abbreviationStart(before);
        if (start < 0) {
            return null;
        }
        String abbreviation = before.substring(start);
        Snippet snippet = Emmet.expandsOnTab(abbreviation) ? Emmet.snippet(abbreviation) : null;
        return snippet == null ? null : new TabExpansion.Match(start, snippet);
    }

    /**
     * The language whose snippets suit the caret of a {@code language} buffer: in an HTML buffer or an HTML template,
     * CSS in a {@code <style>}, JavaScript in a {@code <script>} and none (null) inside a tag ({@link
     * HtmlCaretRegion}); otherwise the buffer's own. Templates are HTML here too: Tab in a {@code .njk}'s script
     * expanded the HTML {@code a} snippet and Emmet (release review EDIT-3).
     */
    public static @Nullable String snippetLanguageAt(CodeArea a, int caret, String language) {
        if (!EMMET_LANGUAGES.contains(language) || caret <= 0) {
            return language;
        }
        return HtmlCaretRegion.snippetLanguage(language, HtmlCaretRegion.before(a::getText, caret));
    }

    private static boolean inCommentOrString(CodeArea a, int offset) {
        Collection<String> style = a.getStyleOfChar(offset);
        return style.contains("comment") || style.contains("string");
    }

    /**
     * The part of the selection {@code [from, to)} of {@code text} a snippet from the picker replaces. Whole
     * selected lines (Surround With) are replaced from their first line's indentation and up to, not including,
     * the last line break, so the expansion sits at their indent and the next line is not joined onto it. Pure.
     */
    public static int[] wrappedRange(String text, int from, int to) {
        if (to - 1 > from && text.charAt(to - 1) == '\n') {
            to--;
        }
        int lineStart = text.lastIndexOf('\n', from - 1) + 1;
        if (text.substring(lineStart, from).isBlank()) {
            while (from < to && (text.charAt(from) == ' ' || text.charAt(from) == '\t')) {
                from++;
            }
        }
        return new int[] {from, to};
    }

    /** The variables for a snippet replacing {@code [from, to)} of {@code a}, in file {@code path} (null = untitled). */
    static VariableResolver variables(
            CodeArea a, int from, int to, @Nullable Path path, String language, @Nullable Path workspace) {
        Path abs = path == null ? null : path.toAbsolutePath();
        String clip = Clipboard.getSystemClipboard().hasString()
                ? LineEndings.toLf(Clipboard.getSystemClipboard().getString())
                : "";
        int line = lineOf(a, from);
        String currentLine = a.getParagraph(line).getText();
        Commenter.CommentStyle comments = Commenter.styleFor(language);
        return new VariableResolver(
                        path == null ? "" : path.getFileName().toString(),
                        abs == null || abs.getParent() == null
                                ? ""
                                : abs.getParent().toString(),
                        abs == null ? "" : abs.toString(),
                        a.getSelectedText(),
                        clip,
                        line,
                        currentLine)
                .withWorkspace(workspace)
                .withCurrentWord(VariableResolver.wordAt(currentLine, to - a.getAbsolutePosition(line, 0)))
                .withComments(comments.line(), comments.blockStart(), comments.blockEnd());
    }

    /** Parses {@code snippet} for expansion over {@code [from, to)}: its {@link #body} with {@link #variables}. */
    public static ParsedSnippet parse(
            Snippet snippet, CodeArea a, int from, int to, @Nullable Path path, String language, @Nullable Path root) {
        return SnippetParser.parse(body(snippet, a, language), variables(a, from, to, path, language, root));
    }

    /**
     * The body to expand for {@code snippet} in this buffer: a shell snippet follows the script's shebang
     * ({@link ShellScripts#snippetBody}), every other one is used as written.
     */
    static String body(Snippet snippet, CodeArea a, String language) {
        if (!"shell".equals(language) || a.getParagraphs().isEmpty()) {
            return snippet.body();
        }
        return ShellScripts.snippetBody(snippet.body(), a.getParagraph(0).getText());
    }

    public static int lineOf(CodeArea a, int offset) {
        return a.offsetToPosition(offset, TwoDimensional.Bias.Forward).getMajor();
    }
}
