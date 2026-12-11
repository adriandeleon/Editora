package com.editora.ui;

import java.util.ArrayList;
import java.util.List;

import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.layout.Region;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

import com.editora.editor.highlight.CodeSniff;
import com.editora.editor.highlight.SnippetHighlighter;
import com.editora.editor.highlight.SnippetHighlighter.Lang;
import com.editora.editor.highlight.SnippetHighlighter.Span;
import com.editora.editor.markdown.MarkdownRenderer;
import org.jspecify.annotations.Nullable;

/**
 * Syntax colours for the code an agent's tool cards and the ADE's Diff pane show (docs/ade-transcript.md, "Syntax
 * colours"): a change's lines, coloured by its file's language, and a tool's output when it plainly is JSON, XML or
 * HTML. The tokens come from {@link SnippetHighlighter}, off the FX thread; each run is a {@link Text} with the editor's
 * {@code text} and token classes, so {@code syntax.css} and the editor theme colour it. Plain until the colours come,
 * and plain for good when the language is not known or the code is past the highlighter's caps. FX thread.
 */
final class CodeSnippets {

    private CodeSnippets() {}

    /** The {@link Text} runs of one line, each with the editor's token classes. */
    static List<Text> texts(List<Span> line) {
        List<Text> out = new ArrayList<>(line.size());
        for (Span s : line) {
            out.add(text(s.text(), s.classes()));
        }
        return out;
    }

    private static Text text(String text, List<String> classes) {
        Text t = new Text(text);
        t.getStyleClass().add("text"); // token rules are `.text.<class>`; a plain run gets `.agent-code .text`
        t.getStyleClass().addAll(classes);
        return t;
    }

    /** The runs of several lines, a line break between each two. */
    static List<Text> lineTexts(List<List<Span>> lines) {
        List<Text> out = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) {
                out.add(text("\n", List.of()));
            }
            out.addAll(texts(lines.get(i)));
        }
        return out;
    }

    // --- a change's lines -------------------------------------------------------------------------------------------

    /**
     * One line of a change: its gutter ("+ ", "- " or "  ", so the kind is never colour alone) and its code, plain
     * until {@link #setRuns}. Wrapped at its width, or ({@code wrap} false) one line cut at its edge. Its accessible
     * text is the line as it reads.
     */
    static final class CodeLine extends Region {
        private final TextFlow flow = new TextFlow();
        private final Text gutter;
        private final boolean wrap;
        private final Rectangle clip = new Rectangle();

        CodeLine(String gutterText, String body, boolean wrap) {
            this.wrap = wrap;
            getStyleClass().add("agent-code");
            gutter = text(gutterText, List.of("agent-diff-gutter"));
            flow.getChildren().setAll(gutter, text(body, List.of()));
            getChildren().add(flow);
            if (!wrap) {
                setClip(clip);
            }
            setMinWidth(0);
            setMaxWidth(Double.MAX_VALUE);
            setFocusTraversable(false);
            setAccessibleRole(AccessibleRole.TEXT);
            setAccessibleText(gutterText + body);
        }

        /** Its code as runs (from {@link SnippetHighlighter}); the gutter stays. */
        void setRuns(List<Span> runs) {
            List<Node> children = new ArrayList<>(runs.size() + 1);
            children.add(gutter);
            children.addAll(texts(runs));
            flow.getChildren().setAll(children);
        }

        /** Whether its code carries any token class (tests). */
        boolean coloured() {
            return flow.getChildren().stream().anyMatch(n -> n.getStyleClass().size() > 1 && n != gutter);
        }

        /** The token classes of its runs, in order (tests). */
        List<List<String>> classes() {
            List<List<String>> out = new ArrayList<>();
            for (Node n : flow.getChildren()) {
                if (n != gutter) {
                    out.add(List.copyOf(
                            n.getStyleClass().subList(1, n.getStyleClass().size())));
                }
            }
            return out;
        }

        /** Whether it wraps at its width rather than being cut. */
        boolean wraps() {
            return wrap;
        }

        /** The line as it reads. */
        String lineText() {
            return getAccessibleText();
        }

        @Override
        public @Nullable Orientation getContentBias() {
            return wrap ? Orientation.HORIZONTAL : null;
        }

        @Override
        protected double computePrefWidth(double height) {
            Insets in = getInsets();
            return in.getLeft() + flow.prefWidth(-1) + in.getRight();
        }

        @Override
        protected double computeMinWidth(double height) {
            return 0;
        }

        @Override
        protected double computePrefHeight(double width) {
            Insets in = getInsets();
            double w = wrap && width > 0 ? Math.max(1, width - in.getLeft() - in.getRight()) : -1;
            return in.getTop() + flow.prefHeight(w) + in.getBottom();
        }

        @Override
        protected double computeMinHeight(double width) {
            return computePrefHeight(width);
        }

        @Override
        protected void layoutChildren() {
            Insets in = getInsets();
            double inner = Math.max(0, getWidth() - in.getLeft() - in.getRight());
            double w = wrap ? inner : flow.prefWidth(-1);
            double h = flow.prefHeight(wrap ? w : -1);
            flow.resizeRelocate(in.getLeft(), in.getTop(), w, h);
            clip.setWidth(getWidth());
            clip.setHeight(getHeight());
        }
    }

    /** A line of a change for {@link #colour}: its kind ('+', '-', ' '), its whole text, and the indent its row cut. */
    record Row(char kind, String text, int indent, CodeLine node) {}

    /**
     * Colours the rows of a change to {@code path}: the old side (removed and context lines) and the new side (added
     * and context lines) are each tokenized as one text, so a line reads in the context of the lines around it. At
     * once when known, else when the worker answers. Nothing when the file's language is not known.
     */
    static void colour(@Nullable String path, List<Row> rows) {
        Lang lang = Lang.ofFile(path);
        if (lang == null || rows.isEmpty()) {
            return;
        }
        side(lang, rows, false);
        side(lang, rows, true);
    }

    private static void side(Lang lang, List<Row> rows, boolean added) {
        List<Row> mine = new ArrayList<>();
        StringBuilder code = new StringBuilder();
        for (Row r : rows) {
            boolean in = r.kind() == ' ' || (added ? r.kind() == '+' : r.kind() == '-');
            if (in) {
                if (!mine.isEmpty()) {
                    code.append('\n');
                }
                mine.add(r);
                code.append(r.text());
            }
        }
        if (mine.isEmpty() || (!added && mine.stream().noneMatch(r -> r.kind() == '-'))) {
            return; // context alone takes its colours from the new side
        }
        List<List<Span>> known = SnippetHighlighter.lines(lang, code.toString(), lines -> apply(mine, lines, added));
        if (known != null) {
            apply(mine, known, added);
        }
    }

    private static void apply(List<Row> rows, List<List<Span>> lines, boolean added) {
        for (int i = 0; i < rows.size() && i < lines.size(); i++) {
            Row r = rows.get(i);
            if (r.kind() != ' ' || added) {
                r.node().setRuns(SnippetHighlighter.dropChars(lines.get(i), r.indent()));
            }
        }
    }

    // --- a tool's output
    // ----------------------------------------------------------------------------------------------

    /**
     * What of a tool's output to colour, and as what: all of it, or the inside of the one fenced block it is
     * ({@code ```json … ```}), its fence lines left plain.
     */
    record Guess(Lang lang, int from, int to) {}

    /**
     * Pure (loads nothing): the part of {@code output} to colour and its language, or null to leave it plain. A fenced
     * block's tag says the language; with no tag, or no fence, only text that plainly is JSON, XML or HTML is
     * coloured ({@link CodeSniff}).
     */
    static @Nullable Guess guess(String output) {
        String text = output.endsWith("\n") ? output.substring(0, output.length() - 1) : output;
        if (text.startsWith("```")) {
            int firstEnd = text.indexOf('\n');
            int lastStart = text.lastIndexOf('\n');
            if (firstEnd > 0
                    && lastStart > firstEnd
                    && text.substring(lastStart + 1).strip().equals("```")) {
                String tag = text.substring(3, firstEnd).strip();
                String inner = text.substring(firstEnd + 1, lastStart);
                Lang lang =
                        tag.isEmpty() ? Lang.ofGuess(CodeSniff.fileNameFor(inner)) : MarkdownRenderer.fenceLang(tag);
                return lang == null ? null : new Guess(lang, firstEnd + 1, lastStart);
            }
        }
        Lang lang = Lang.ofGuess(CodeSniff.fileNameFor(text));
        return lang == null ? null : new Guess(lang, 0, text.length());
    }

    /**
     * Pure: {@code output}'s lines, the part {@code guess} names taken from {@code inner} (its tokenized lines) and the
     * lines around it plain.
     */
    static List<List<Span>> outputLines(String output, Guess guess, List<List<Span>> inner) {
        List<List<Span>> lines = new ArrayList<>();
        if (guess.from() > 0) { // the fence's own line; plainLines ends with the empty line after its line break
            lines.addAll(SnippetHighlighter.plainLines(output.substring(0, guess.from())));
            lines.removeLast();
        }
        lines.addAll(inner);
        String after = output.substring(Math.min(output.length(), guess.to()));
        if (!after.isEmpty()) {
            List<List<Span>> rest = SnippetHighlighter.plainLines(after.substring(1)); // past the line break
            lines.addAll(rest);
        }
        return lines;
    }

    /** A tool's output as coloured runs, wrapped, with the output's style; a screen reader reads its text. */
    static TextFlow outputFlow(List<List<Span>> lines) {
        TextFlow flow = new TextFlow();
        flow.getStyleClass().addAll("agent-tool-output", "agent-code");
        List<Text> runs = lineTexts(lines);
        flow.getChildren().setAll(runs);
        StringBuilder text = new StringBuilder();
        runs.forEach(t -> text.append(t.getText()));
        flow.setAccessibleRole(AccessibleRole.TEXT);
        flow.setAccessibleText(text.toString());
        return flow;
    }
}
