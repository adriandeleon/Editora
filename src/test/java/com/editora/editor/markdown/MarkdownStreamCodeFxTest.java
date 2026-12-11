package com.editora.editor.markdown;

import java.util.List;

import javafx.scene.text.Text;

import com.editora.editor.highlight.SnippetHighlighter.Span;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * An agent's code blocks (docs/ade-transcript.md, "Syntax colours"): the runs of a block still arriving, coloured
 * as far as a pass reached and built with few nodes, and the language word an untagged block is given.
 */
@Tag("fx")
class MarkdownStreamCodeFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    private static Span span(String text, String... classes) {
        return new Span(text, List.of(classes));
    }

    private static String shown(List<Text> nodes) {
        StringBuilder out = new StringBuilder();
        nodes.forEach(t -> out.append(t.getText()));
        return out.toString();
    }

    @Test
    void aPassColoursItsEndedLinesWithFewNodesAndLeavesTheRestPlain() {
        String code = "int a = 1;\n    return a;\nint b";
        List<List<Span>> pass = List.of(
                List.of(span("int", "keyword"), span(" a = "), span("1", "number"), span(";")),
                List.of(span("    "), span("return", "keyword"), span(" a;")),
                List.of(span("int", "keyword"), span(" b")));
        List<Text> nodes = MarkdownRenderer.streamNodes(code, pass);
        assertEquals(code, shown(nodes), "every character, once");
        assertEquals(
                List.of("int", " a = ", "1", ";\n    ", "return", " a;\nint b"),
                nodes.stream().map(Text::getText).toList(),
                "a line break and an indent join the run before; the growing last line is plain");
        assertEquals(List.of("text", "keyword"), nodes.get(4).getStyleClass());
        assertEquals(List.of("text"), nodes.get(5).getStyleClass());
    }

    @Test
    void aLineThatChangedSinceThePassIsPlainFromThere() {
        String code = "int a = 1;\nint c = 3;\n";
        List<List<Span>> pass = List.of(List.of(span("int", "keyword"), span(" a = 1;")), List.of(span("int b")));
        List<Text> nodes = MarkdownRenderer.streamNodes(code, pass);
        assertEquals(code, shown(nodes));
        assertEquals(
                List.of("int", " a = 1;\nint c = 3;\n"),
                nodes.stream().map(Text::getText).toList());
        assertEquals(List.of("text"), nodes.getLast().getStyleClass());
        assertEquals(
                List.of(code),
                MarkdownRenderer.streamNodes(code, List.of()).stream()
                        .map(Text::getText)
                        .toList(),
                "nothing known: one plain run");
    }

    @Test
    void aLandingPassReplacesOnlyTheRunsThatChanged() {
        String code = "int a;\nint b;\n";
        javafx.scene.text.TextFlow flow = new javafx.scene.text.TextFlow();
        List<List<Span>> first = List.of(List.of(span("int", "keyword"), span(" a;")));
        flow.getChildren().setAll(MarkdownRenderer.streamNodes(code, first));
        javafx.scene.Node kept = flow.getChildren().getFirst();
        List<List<Span>> both = List.of(first.getFirst(), List.of(span("int", "keyword"), span(" b;")));
        MarkdownRenderer.replaceChangedRuns(flow, MarkdownRenderer.streamNodes(code, both));
        assertEquals(
                List.of("int", " a;\n", "int", " b;\n"),
                flow.getChildren().stream().map(n -> ((Text) n).getText()).toList());
        org.junit.jupiter.api.Assertions.assertSame(kept, flow.getChildren().getFirst(), "the same run is kept");
        javafx.scene.Node second = flow.getChildren().get(2);
        MarkdownRenderer.replaceChangedRuns(flow, MarkdownRenderer.streamNodes(code, both));
        org.junit.jupiter.api.Assertions.assertSame(
                second, flow.getChildren().get(2), "nothing changed, nothing moved");
    }

    @Test
    void anUntaggedBlockIsNamedOnlyWhenItPlainlyIsCode() {
        assertEquals("json", MarkdownRenderer.sniffedInfo("{\"a\": [1, 2]}"));
        assertEquals("", MarkdownRenderer.sniffedInfo("{\"a\": oops}"), "JSON is checked whole");
        assertEquals("xml", MarkdownRenderer.sniffedInfo("<?xml version=\"1.0\"?>\n<a/>"));
        assertEquals("html", MarkdownRenderer.sniffedInfo("<div><p>x</p></div>"));
        assertEquals("", MarkdownRenderer.sniffedInfo("mvn -q test"));
        assertNotNull(MarkdownRenderer.fenceLang("java"));
        assertNull(MarkdownRenderer.fenceLang("nosuchlang"));
        assertNull(MarkdownRenderer.fenceLang(null));
    }
}
