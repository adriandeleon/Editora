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

    /** The top-level blocks of a streaming render of {@code md} under {@code surface}, in order. */
    private static List<javafx.scene.Node> blocks(String md, String surface, boolean keepShown) {
        javafx.scene.Node doc = MarkdownRenderer.renderDocument(
                MarkdownRenderer.parseForRender(md, false),
                null,
                null,
                MarkdownRenderer.ImagePolicy.DATA_ONLY,
                line -> surface + line,
                true,
                keepShown);
        return List.copyOf(((javafx.scene.layout.Pane) doc.lookup(".markdown-preview")).getChildren());
    }

    /**
     * A render that keeps its blocks in place gets a stand-in for an open code block it shows already, so the block
     * is not taken from where it is shown; one that does not, and a block inside another, get the node itself.
     */
    @Test
    void aShownOpenBlockComesBackAsAStandInOnlyWhenAsked() throws Exception {
        org.testfx.api.FxToolkit.setupFixture(() -> {
            String surface = "keep-" + System.nanoTime() + ":";
            javafx.scene.Node block = blocks("```java\nint a;\n", surface, true).getFirst();
            javafx.scene.layout.VBox stream = new javafx.scene.layout.VBox(block);
            javafx.scene.Node again =
                    blocks("```java\nint a;\nint b;\n", surface, true).getFirst();
            org.junit.jupiter.api.Assertions.assertNotSame(block, again, "a stand-in");
            org.junit.jupiter.api.Assertions.assertSame(block, MarkdownRenderer.shown(again));
            org.junit.jupiter.api.Assertions.assertSame(stream, block.getParent(), "still where it is shown");
            javafx.scene.Node moved =
                    blocks("```java\nint a;\nint b;\nint c;\n", surface, false).getFirst();
            org.junit.jupiter.api.Assertions.assertSame(block, moved, "not asked: the node itself, moved");
            org.junit.jupiter.api.Assertions.assertNotSame(stream, block.getParent());
            javafx.scene.Node plain = new Text("x");
            org.junit.jupiter.api.Assertions.assertSame(plain, MarkdownRenderer.shown(plain));
            String nested = "nested-" + System.nanoTime() + ":";
            javafx.scene.Node list =
                    blocks("- item\n\n  ```java\n  int a;\n", nested, true).getFirst();
            new javafx.scene.layout.VBox(list); // shown
            javafx.scene.Node listAgain = blocks("- item\n\n  ```java\n  int a;\n  int b;\n", nested, true)
                    .getFirst();
            org.junit.jupiter.api.Assertions.assertSame(listAgain, MarkdownRenderer.shown(listAgain), "a list is new");
            org.junit.jupiter.api.Assertions.assertNotSame(list, listAgain);
        });
    }

    /** A block in both the shown list and the new one stays where it is; the rest goes or comes in order. */
    @Test
    void replaceBlocksLeavesANodeInBothWhereItIs() throws Exception {
        org.testfx.api.FxToolkit.setupFixture(() -> {
            Text a = new Text("a");
            Text b = new Text("b");
            Text code = new Text("code");
            Text b2 = new Text("b2");
            Text d = new Text("d");
            javafx.scene.layout.VBox stream = new javafx.scene.layout.VBox(a, b, code);
            int[] moves = {0};
            code.parentProperty().addListener((o, was, now) -> moves[0]++);
            MarkdownRenderer.replaceBlocks(stream.getChildren(), 1, List.of(b2, code, d));
            assertEquals(List.of(a, b2, code, d), List.copyOf(stream.getChildren()), "the tail rebuilt");
            assertEquals(0, moves[0], "the block in both never left");
            MarkdownRenderer.replaceBlocks(stream.getChildren(), 1, List.of(d, b2));
            assertEquals(List.of(a, d, b2), List.copyOf(stream.getChildren()), "out of order: moved after all");
            MarkdownRenderer.replaceBlocks(stream.getChildren(), 1, List.of());
            assertEquals(List.of(a), List.copyOf(stream.getChildren()), "an empty tail");
        });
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
