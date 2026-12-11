package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.stage.Stage;

import com.editora.agent.AcpJson;
import com.editora.agent.DiffPreview;
import com.editora.editor.highlight.SnippetHighlighter;
import com.editora.editor.highlight.SnippetHighlighter.Lang;
import com.editora.editor.highlight.SnippetHighlighter.Span;
import com.editora.perf.BlockingSites;
import com.editora.perf.OffFx;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Syntax colours in the agent's transcript (docs/ade-transcript.md, "Syntax colours"): a change's lines by its file's
 * language, a tool's JSON output, an agent's fenced blocks, closed and still arriving; the caps; and the tokenizing
 * done off the FX thread.
 */
@Tag("fx")
class CodeSnippetsFxTest {

    private final List<Stage> stages = new ArrayList<>();

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void cleanUp() throws Exception {
        OffFx.runnerForTest(null);
        BlockingSites.listenForTest(null);
        FxTestSupport.runOnFx(() -> stages.forEach(Stage::close));
    }

    /**
     * Swaps the worker's runner once no worker an earlier step started is still running: a job queued meanwhile would
     * join that worker's queue and be answered later, on its thread, not by {@code runner}.
     */
    private static void runner(java.util.function.BiConsumer<String, Runnable> runner) throws InterruptedException {
        com.editora.testkit.Await.until(SnippetHighlighter::idle, "the worker idle");
        OffFx.runnerForTest(runner);
    }

    /** The worker runs in place, on the caller's thread. */
    private static void inPlace() throws InterruptedException {
        runner((name, task) -> task.run());
    }

    /** Code no other test has asked for, so the cache cannot answer it. */
    private static String fresh() {
        return "_" + System.nanoTime();
    }

    private static List<CodeSnippets.CodeLine> codeLines(Node root) {
        List<CodeSnippets.CodeLine> out = new ArrayList<>();
        root.lookupAll(".agent-diff-line").forEach(n -> {
            if (n instanceof CodeSnippets.CodeLine c) {
                out.add(c);
            }
        });
        return out;
    }

    private static boolean has(CodeSnippets.CodeLine line, String cls) {
        return line.classes().stream().anyMatch(c -> c.contains(cls));
    }

    @Test
    void aJavaChangeGetsKeywordAndStringColoursOffTheFxThreadAndKeepsItsGutter() throws Exception {
        Set<Thread> threads = ConcurrentHashMap.newKeySet();
        BlockingSites.listenForTest((site, thread) -> {
            if (SnippetHighlighter.SITE.equals(site)) {
                threads.add(thread);
            }
        });
        String tag = fresh();
        DiffPreview diff = DiffPreview.of(
                "/p/src/User" + tag + ".java",
                "class User {\n    String name = \"old\";\n}\n",
                "class User {\n    String name = \"new" + tag + "\";\n}\n");
        VBox view = FxTestSupport.callOnFx(() -> (VBox) AgentDiffView.of(diff, l -> {}, null, 12));
        List<CodeSnippets.CodeLine> rows = FxTestSupport.callOnFx(() -> codeLines(view));
        assertEquals(2, rows.size(), "one removed, one added");
        FxTestSupport.awaitFxCondition(() -> rows.stream().allMatch(CodeSnippets.CodeLine::coloured), "coloured");
        FxTestSupport.runOnFx(() -> {
            CodeSnippets.CodeLine removed = rows.get(0);
            CodeSnippets.CodeLine added = rows.get(1);
            assertTrue(removed.getStyleClass().contains("removed"), "the removed line keeps its ground");
            assertTrue(added.getStyleClass().contains("added"));
            assertTrue(has(removed, "string"), "a removed line is coloured too: " + removed.classes());
            assertTrue(has(added, "string"), () -> "added: " + added.classes());
            assertTrue(has(added, "type"), "String is a type: " + added.classes());
            assertEquals("- String name = \"old\";", removed.lineText(), "the gutter says the kind, not colour");
            assertTrue(added.lineText().startsWith("+ "));
        });
        assertFalse(threads.isEmpty(), "the worker ran");
        for (Thread t : threads) {
            assertFalse(t.getName().contains("JavaFX Application Thread"), "tokenized on " + t);
        }
    }

    @Test
    void anUnknownLanguageStaysPlain() throws Exception {
        DiffPreview diff = DiffPreview.of("/p/notes" + fresh() + ".unknownext", null, "class X { \"y\" }\n");
        VBox view = FxTestSupport.callOnFx(() -> (VBox) AgentDiffView.of(diff, l -> {}, null, 12));
        long jobs = SnippetHighlighter.jobsRun();
        FxTestSupport.runOnFx(() -> {
            List<CodeSnippets.CodeLine> rows = codeLines(view);
            assertEquals(1, rows.size());
            assertFalse(rows.get(0).coloured());
            assertEquals("+ class X { \"y\" }", rows.get(0).lineText());
        });
        assertEquals(jobs, SnippetHighlighter.jobsRun(), "nothing was queued for it");
    }

    @Test
    void aPermissionRequestsRowsWrapAndACardsAreCut() throws Exception {
        DiffPreview diff = DiffPreview.of("/p/A" + fresh() + ".java", null, "int x = 1;\n");
        FxTestSupport.runOnFx(() -> {
            assertTrue(codeLines(AgentDiffView.wrapped(diff, l -> {})).get(0).wraps());
            assertFalse(codeLines(AgentDiffView.of(diff, l -> {})).get(0).wraps());
        });
    }

    @Test
    void theDiffPanesRowsAreColouredWithTheirContext() throws Exception {
        inPlace();
        String tag = fresh();
        FxTestSupport.runOnFx(() -> {
            VBox box = new VBox();
            List<CodeSnippets.Row> rows = List.of(
                    new CodeSnippets.Row(' ', "if (ready" + tag + ") {", 0, AgentDiffView.codeLine(' ', "a", false)),
                    new CodeSnippets.Row('-', "    return 1;", 0, AgentDiffView.codeLine('-', "b", false)),
                    new CodeSnippets.Row('+', "    return \"two\";", 0, AgentDiffView.codeLine('+', "c", false)));
            rows.forEach(r -> box.getChildren().add(r.node()));
            CodeSnippets.colour("/p/Pane.java", rows);
            assertTrue(
                    has(rows.get(0).node(), "keyword"),
                    "context: " + rows.get(0).node().classes());
            assertTrue(
                    has(rows.get(1).node(), "keyword"),
                    "removed: " + rows.get(1).node().classes());
            assertTrue(
                    has(rows.get(2).node(), "string"),
                    "added: " + rows.get(2).node().classes());
        });
    }

    // --- tool output ------------------------------------------------------------------------------------------------

    private static AgentToolCard card(String output) {
        AgentToolCard card = new AgentToolCard("t" + fresh(), System::nanoTime, l -> {});
        card.apply(new AcpJson.ToolCall("t", "curl", "execute", "completed", List.of(), output, "curl -s x"));
        card.setExpanded(true);
        return card;
    }

    private static Node shownOutput(AgentToolCard card) {
        VBox body = (VBox) card.lookup(".agent-tool-body");
        return body.getChildren().stream()
                .filter(n -> n.getStyleClass().contains("agent-tool-output"))
                .findFirst()
                .orElseThrow();
    }

    private static boolean textHas(Node node, String cls) {
        return node instanceof Parent p
                && p.getChildrenUnmodifiable().stream()
                        .anyMatch(n -> n instanceof Text && n.getStyleClass().contains(cls));
    }

    @Test
    void aJsonOutputIsColouredAndALogStaysPlain() throws Exception {
        String json = "{\n  \"id\": 42,\n  \"name\": \"Ada" + fresh() + "\",\n  \"active\": true\n}";
        AgentToolCard card = FxTestSupport.callOnFx(() -> card(json));
        FxTestSupport.awaitFxCondition(() -> shownOutput(card) instanceof TextFlow, "the coloured output");
        FxTestSupport.runOnFx(() -> {
            TextFlow flow = (TextFlow) shownOutput(card);
            assertTrue(textHas(flow, "string"), "keys and strings");
            assertTrue(textHas(flow, "number"), "42");
            assertEquals(json, flow.getAccessibleText(), "read as it is");
            assertFalse(
                    flow.getChildren().getFirst() instanceof Text t
                            && t.getText().equals("\n"),
                    "no blank line");
        });
        AgentToolCard log = FxTestSupport.callOnFx(() -> card("[INFO] Building\n[INFO] Done" + fresh()));
        FxTestSupport.runOnFx(() -> assertInstanceOf(Label.class, shownOutput(log)));
        inPlace(); // the check lands before the card is read
        AgentToolCard bad = FxTestSupport.callOnFx(() -> card("{\"almost\": json" + fresh() + "}"));
        FxTestSupport.runOnFx(() -> assertInstanceOf(Label.class, shownOutput(bad), "not JSON after all"));
    }

    @Test
    void aFencedOutputTakesItsTagAndKeepsItsFencePlain() throws Exception {
        inPlace();
        String output = "```xml\n<a href=\"x" + fresh() + "\">b</a>\n```";
        CodeSnippets.Guess guess = CodeSnippets.guess(output);
        assertNotNull(guess);
        assertEquals(output.indexOf('<'), guess.from());
        AgentToolCard card = FxTestSupport.callOnFx(() -> card(output));
        FxTestSupport.runOnFx(() -> {
            TextFlow flow = assertInstanceOf(TextFlow.class, shownOutput(card));
            assertTrue(textHas(flow, "tag"), "coloured as XML");
            assertEquals(output, flow.getAccessibleText());
        });
        assertNull(CodeSnippets.guess("```\nplain words\n```"), "no tag, not code: plain");
        assertNull(CodeSnippets.guess("All tests passed."));
    }

    @Test
    void aLongOutputIsCappedAndStaysPlain() throws Exception {
        StringBuilder big = new StringBuilder("[");
        for (int i = 0; i < SnippetHighlighter.MAX_LINES + 5; i++) {
            big.append(i).append(",\n");
        }
        big.append("0]");
        long jobs = SnippetHighlighter.jobsRun();
        AgentToolCard card = FxTestSupport.callOnFx(() -> card(big.toString()));
        FxTestSupport.runOnFx(() -> assertInstanceOf(Label.class, shownOutput(card)));
        assertEquals(jobs, SnippetHighlighter.jobsRun(), "past the cap nothing is tokenized");
    }

    // --- the queue
    // ----------------------------------------------------------------------------------------------------

    @Test
    void aSnippetIsTokenizedOnceThenAnsweredFromTheCache() throws Exception {
        inPlace();
        Lang lang = Lang.ofFile("src/Shelf.java");
        assertNotNull(lang);
        String code = "class Shelf { int n = 7; } // " + fresh();
        AtomicReference<List<List<Span>>> got = new AtomicReference<>();
        FxTestSupport.runOnFx(() -> {
            long before = SnippetHighlighter.jobsRun();
            assertNull(SnippetHighlighter.lines(lang, code, got::set), "the first ask is answered by the worker");
            assertNotNull(got.get());
            assertEquals(before + 1, SnippetHighlighter.jobsRun());
            List<List<Span>> again = SnippetHighlighter.lines(lang, code, l -> {
                throw new AssertionError("no second pass");
            });
            assertEquals(got.get(), again, "kept by content");
            assertEquals(before + 1, SnippetHighlighter.jobsRun());
        });
    }

    @Test
    void theSameCodeAskedTwiceBeforeTheAnswerIsTokenizedOnce() throws Exception {
        List<Runnable> held = new ArrayList<>();
        runner((name, task) -> held.add(task));
        Lang lang = Lang.ofFile("x.java");
        assertNotNull(lang);
        String code = "int same = 1; // " + fresh();
        List<Object> answers = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            SnippetHighlighter.lines(lang, code, answers::add);
            SnippetHighlighter.lines(lang, code, answers::add);
            assertEquals(1, held.size(), "one worker started");
            long before = SnippetHighlighter.jobsRun();
            held.getFirst().run();
            assertEquals(before + 1, SnippetHighlighter.jobsRun(), "one pass for both");
            assertEquals(2, answers.size(), "both told");
        });
    }

    @Test
    void aBlockStillArrivingIsTokenizedFromWhereItsLastPassEnded() throws Exception {
        inPlace();
        Lang lang = Lang.ofFile("x.java");
        assertNotNull(lang);
        String key = "test:" + fresh();
        List<List<List<Span>>> passes = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            String first = "int a = 1;\nString s = \"x";
            assertTrue(
                    SnippetHighlighter.streaming(key, lang, first, passes::add).isEmpty(), "nothing known yet");
            assertEquals(1, passes.size());
            String more = first + "yz\";\nlong b = 2;";
            List<List<Span>> known = SnippetHighlighter.streaming(key, lang, more, passes::add);
            assertEquals(1, known.size(), "the first pass's finished line shows coloured at once");
            assertEquals(2, passes.size());
            List<List<Span>> last = passes.get(1);
            assertEquals(3, last.size());
            assertTrue(
                    last.get(1).stream()
                            .anyMatch(s ->
                                    s.text().equals("\"xyz\"") && s.classes().contains("string")),
                    "the grown line tokenized again: " + last.get(1));
            assertTrue(last.get(2).stream().anyMatch(s -> s.classes().contains("keyword")));
            assertTrue(SnippetHighlighter.streaming(key, lang, "x".repeat(40_000), passes::add)
                    .isEmpty());
            assertEquals(2, passes.size(), "past the cap: nothing queued");
            SnippetHighlighter.forgetStream(key);
        });
    }

    @Test
    void aStreamAskedForAtEveryTokenIsPassedOverOncePerWait() throws Exception {
        List<Runnable> held = new ArrayList<>();
        runner((name, task) -> held.add(task));
        Lang lang = Lang.ofFile("x.java");
        assertNotNull(lang);
        String key = "test:" + fresh();
        List<List<List<Span>>> passes = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            StringBuilder code = new StringBuilder();
            for (int i = 0; i < 50; i++) { // fifty tokens before the worker runs
                code.append("int v").append(i).append(" = ").append(i).append(";\n");
                SnippetHighlighter.streaming(key, lang, code.toString(), passes::add);
            }
            long before = SnippetHighlighter.jobsRun();
            held.forEach(Runnable::run);
            assertEquals(before + 1, SnippetHighlighter.jobsRun(), "one pass, over the latest text");
            assertEquals(1, passes.size());
            assertEquals(51, passes.getFirst().size());
            SnippetHighlighter.forgetStream(key);
        });
    }

    // --- an agent's reply -------------------------------------------------------------------------------------------

    private AdeTranscript shown(TranscriptModel model) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, location -> {});
            Stage stage = new Stage();
            Scene scene = new Scene(new StackPane(t), 900, 700);
            CodeSheets.apply(scene, "Editora Dark");
            stage.setScene(scene);
            stage.show();
            stages.add(stage);
            t.attach();
            return t;
        });
    }

    private static List<Text> codeTexts(Node root) {
        List<Text> out = new ArrayList<>();
        for (Node block : root.lookupAll(".md-code-block")) {
            if (block instanceof TextFlow f) {
                f.getChildren().forEach(n -> {
                    if (n instanceof Text t) {
                        out.add(t);
                    }
                });
            }
        }
        return out;
    }

    @Test
    void aFencedJsonBlockIsColouredAndAnUnknownLanguageStaysPlain() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTranscript view = shown(model);
        String tag = fresh();
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.Busy(true));
            model.add(new TranscriptEvent.AgentText("It answers:\n\n```json\n{\"id\": 42, \"k\": \"" + tag
                    + "\"}\n```\n\nand\n\n```nosuchlang\nplain " + tag + "\n```\n"));
            model.add(new TranscriptEvent.Busy(false));
        });
        FxTestSupport.awaitFxCondition(
                () -> codeTexts(view).stream().anyMatch(t -> t.getStyleClass().contains("number")),
                "the JSON block coloured");
        FxTestSupport.runOnFx(() -> {
            assertTrue(codeTexts(view).stream().anyMatch(t -> t.getStyleClass().contains("string")));
            boolean plainLabel = view.lookupAll(".md-code-block").stream()
                    .anyMatch(n -> n instanceof Label l && l.getText().equals("plain " + tag));
            assertTrue(plainLabel, "an unknown language is plain text");
            view.getScene().getRoot().applyCss(); // the runs landed since the last pulse
            Text number = codeTexts(view).stream()
                    .filter(t -> t.getStyleClass().contains("number"))
                    .findFirst()
                    .orElseThrow();
            Text plain = codeTexts(view).stream()
                    .filter(t -> t.getStyleClass().size() == 1)
                    .findFirst()
                    .orElseThrow();
            assertFalse(number.getFill().equals(plain.getFill()), "the window's theme gives the token its colour");
        });
    }

    @Test
    void anUntaggedJsonBlockIsSniffedAndProseIsNot() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTranscript view = shown(model);
        String tag = fresh();
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.Busy(true));
            model.add(new TranscriptEvent.AgentText(
                    "```\n{\"n\": 1, \"t\": \"" + tag + "\"}\n```\n\n```\nnot { json " + tag + "\n```\n"));
            model.add(new TranscriptEvent.Busy(false));
        });
        FxTestSupport.awaitFxCondition(
                () -> codeTexts(view).stream().anyMatch(t -> t.getStyleClass().contains("number")),
                "the untagged JSON block coloured");
        FxTestSupport.runOnFx(() -> assertTrue(view.lookupAll(".md-code-block").stream()
                .anyMatch(n -> n instanceof Label l && l.getText().startsWith("not { json"))));
    }

    @Test
    void aBlockStillArrivingIsColouredAndALongOneStaysPlain() throws Exception {
        inPlace();
        TranscriptModel model = new TranscriptModel();
        AdeTranscript view = shown(model);
        String tag = fresh();
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.Busy(true));
            model.add(new TranscriptEvent.AgentText("```java\nint a" + tag + " = 1;\n"));
            view.flow().layout();
            view.renderStreaming();
            model.add(new TranscriptEvent.AgentText("String s = \"two\";\n"));
            view.renderStreaming();
        });
        FxTestSupport.awaitFxCondition(
                () -> codeTexts(view).stream().anyMatch(t -> t.getStyleClass().contains("keyword")),
                "the open block coloured as it arrives");
        FxTestSupport.runOnFx(() -> {
            Text first = codeTexts(view).stream()
                    .filter(t -> t.getStyleClass().contains("keyword"))
                    .findFirst()
                    .orElseThrow();
            javafx.scene.Parent block = first.getParent();
            int[] moves = {0};
            first.sceneProperty().addListener((o, was, now) -> moves[0]++);
            model.add(new TranscriptEvent.AgentText("long n = 3;\n"));
            view.renderStreaming();
            assertTrue(
                    first.getScene() != null && first.getParent() == block, "the next render keeps the coloured runs");
            assertEquals(0, moves[0], "and leaves the block where it is shown: taken out, it had all its CSS again");
            assertTrue(codeTexts(view).stream().anyMatch(t -> t.getText().contains("long")), "and shows the new line");
            assertEquals(1, view.lookupAll(".md-code-block").size(), "one block, not a copy beside it");
            Object copied =
                    block.getParent().getProperties().get(com.editora.editor.markdown.MarkdownRenderer.CODE_KEY);
            assertTrue(String.valueOf(copied).endsWith("long n = 3;"), "Copy copies what it shows now: " + copied);
        });
        FxTestSupport.runOnFx(() -> {
            StringBuilder lines = new StringBuilder();
            for (int i = 0; i < 200; i++) {
                lines.append("int x").append(i).append(" = ").append(i).append(";\n");
            }
            model.add(new TranscriptEvent.AgentText(lines.toString()));
            view.renderStreaming();
        });
        FxTestSupport.awaitFxCondition(
                () -> view.lookupAll(".md-code-block").stream()
                        .anyMatch(n -> n instanceof Label l && l.getText().contains("int x199")),
                "past the cap: plain until it closes");
        FxTestSupport.runOnFx(() -> model.add(new TranscriptEvent.Busy(false)));
    }

    // --- the window's sheets
    // ------------------------------------------------------------------------------------------

    @Test
    void theSheetsAreAddedOnceAndTheThemeSheetIsSwapped() throws Exception {
        FxTestSupport.runOnFx(() -> {
            Scene scene = new Scene(new StackPane());
            CodeSheets.apply(scene, "Editora Dark");
            CodeSheets.apply(scene, "Editora Dark");
            String dark = EditorThemes.stylesheetFor("Editora Dark");
            assertEquals(
                    2, scene.getStylesheets().size(), scene.getStylesheets().toString());
            assertTrue(scene.getStylesheets().getFirst().contains("syntax.css"));
            assertTrue(scene.getStylesheets().contains(dark));
            CodeSheets.apply(scene, "Editora Light");
            assertFalse(scene.getStylesheets().contains(dark), "the dark sheet went");
            assertTrue(scene.getStylesheets().contains(EditorThemes.stylesheetFor("Editora Light")));
            CodeSheets.apply(scene, "Primer Light"); // the bare theme: syntax.css alone
            assertEquals(1, scene.getStylesheets().size());
        });
    }
}
