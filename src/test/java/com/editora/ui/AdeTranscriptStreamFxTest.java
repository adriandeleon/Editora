package com.editora.ui;

import java.util.ArrayList;
import java.util.List;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import com.editora.agent.AcpJson;
import com.editora.editor.markdown.MarkdownRenderer;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What a streaming reply and a tool call cost the ADE transcript (ADE review 2026-12-10, B10): a long reply is
 * parsed about once over, not whole on every render (T3); a tool call's output counts toward the bound and only its
 * merged state is kept (T4); diagram surfaces are unique across transcripts (T6); a rebuilt long reply shows a capped
 * preview until its render lands (T14).
 */
@Tag("fx")
@ExtendWith(OffFxInPlace.class) // the parses land in place
class AdeTranscriptStreamFxTest {

    private final List<Stage> stages = new ArrayList<>();

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void closeStages() throws Exception {
        FxTestSupport.runOnFx(() -> stages.forEach(Stage::close));
    }

    private AdeTranscript shown(TranscriptModel model) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, location -> {});
            Stage stage = new Stage();
            stage.setScene(new Scene(new StackPane(t), 900, 700));
            stage.show();
            stages.add(stage);
            t.attach();
            return t;
        });
    }

    /** A paragraph of a long answer, with a code block now and then: about 120 characters. */
    private static String paragraph(int i) {
        if (i % 10 == 9) {
            return "```java\nint x" + i + " = compute(" + i + ");\nSystem.out.println(x" + i + ");\n```\n\n";
        }
        return "Paragraph " + i
                + " explains **one** step of the fix, with `code` and a [link](https://example.com).\n\n";
    }

    @Test
    void aLongStreamedReplyParsesOnlyItsTailAndEndsAsOneWholeRender() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTranscript view = shown(model);
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.Busy(true));
            model.add(new TranscriptEvent.UserPrompt("Explain", null, false));
        });
        StringBuilder all = new StringBuilder();
        int ticks = 600;
        for (int i = 0; i < ticks; i++) {
            String chunk = paragraph(i);
            all.append(chunk);
            FxTestSupport.runOnFx(() -> {
                model.add(new TranscriptEvent.AgentText(chunk));
                view.flow().layout(); // the reply's cell is built, so it renders
                view.renderStreaming(); // what the throttle does every 120 ms
            });
        }
        FxTestSupport.runOnFx(() -> model.add(new TranscriptEvent.Busy(false)));
        FxTestSupport.awaitFxCondition(() -> !view.rendering(), "the finished reply's render");
        FxTestSupport.runOnFx(() -> {
            long length = all.length();
            assertTrue(length > 50_000, "a long reply: " + length);
            assertTrue(view.tailRenders() > ticks / 2, "the renders rebuilt the tail only: " + view.tailRenders());
            // Whole on every tick would be about length × ticks / 2 (≈ 15 million); the tail only stays near length.
            assertTrue(
                    view.charsParsed() < 4 * length,
                    "characters parsed " + view.charsParsed() + " for a reply of " + length);
            AdeTranscriptEntry.Reply reply = view.entries().stream()
                    .filter(e -> e instanceof AdeTranscriptEntry.Reply)
                    .map(AdeTranscriptEntry.Reply.class::cast)
                    .findFirst()
                    .orElseThrow();
            assertEquals(all.length(), reply.renderedChars);
            Node whole = MarkdownRenderer.renderDocument(
                    MarkdownRenderer.parseToDocument(all.toString()),
                    null,
                    null,
                    MarkdownRenderer.ImagePolicy.DATA_ONLY);
            assertEquals(
                    textOf(whole),
                    textOf(java.util.Objects.requireNonNull(AdeTranscriptEntry.Reply.content(reply.node))),
                    "the kept blocks and the rest read as one whole render");
        });
    }

    @Test
    void repliesInTwoTranscriptsNameTheirDiagramsApart() throws Exception {
        TranscriptModel a = new TranscriptModel();
        TranscriptModel b = new TranscriptModel();
        AdeTranscript one = shown(a);
        AdeTranscript two = shown(b);
        FxTestSupport.runOnFx(() -> {
            a.add(new TranscriptEvent.AgentText("one"));
            b.add(new TranscriptEvent.AgentText("two"));
            AdeTranscriptEntry.Reply first =
                    (AdeTranscriptEntry.Reply) one.entries().getFirst();
            AdeTranscriptEntry.Reply second =
                    (AdeTranscriptEntry.Reply) two.entries().getFirst();
            assertNotEquals(first.surface, second.surface, "one key per reply across the window");
        });
    }

    @Test
    void aRebuiltLongReplyShowsACappedPreviewUntilItsRenderLands() throws Exception {
        AdeTranscriptEntry.Reply reply = new AdeTranscriptEntry.Reply("s:");
        reply.append("word ".repeat(40_000)); // 200,000 characters
        reply.open = false;
        TranscriptModel model = new TranscriptModel();
        AdeTranscript view = shown(model);
        FxTestSupport.runOnFx(() -> {
            VBox node = AdeTranscriptEntry.Reply.content(reply.build(view)); // inside the card with its hover row
            assertNotNull(node);
            Label plain = assertInstanceOf(Label.class, node.getChildren().getFirst());
            assertTrue(
                    plain.getText().length() <= AdeTranscriptEntry.Reply.PREVIEW_CHARS + 1,
                    "the preview is capped: " + plain.getText().length());
            assertEquals(-1, reply.renderedChars, "nothing rendered yet");
        });
    }

    @Test
    void aToolCallsOutputCountsAndOnlyItsMergedStateIsKept() throws Exception {
        TranscriptModel model = new TranscriptModel();
        AdeTranscript view = shown(model);
        String output = "line\n".repeat(4_000); // 20,000 characters
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.ToolCall(
                    new AcpJson.ToolCall("t", "mvn test", "execute", "pending", List.of(), "", null)));
            model.add(new TranscriptEvent.ToolCall(
                    new AcpJson.ToolCall("t", null, null, "in_progress", List.of(), output, null)));
            model.add(new TranscriptEvent.ToolCall(
                    new AcpJson.ToolCall("t", null, null, "completed", List.of(), "", null)));
            AdeTranscriptEntry.Tool tool =
                    (AdeTranscriptEntry.Tool) view.entries().getFirst();
            assertTrue(view.chars() >= output.length(), "the output counts: " + view.chars());
            AcpJson.ToolCall state = tool.state;
            assertEquals("completed", state.status());
            assertEquals(output, state.output());
            assertEquals("mvn test", tool.copyText());
            AgentToolCard card = assertInstanceOf(AgentToolCard.class, tool.build(view));
            assertEquals("completed", card.status());
            assertEquals("mvn test", card.titleText());
        });
    }

    /** The text under {@code node}: a label's own text, not its skin's again. */
    private static String textOf(Node node) {
        StringBuilder out = new StringBuilder();
        collect(node, out);
        return out.toString();
    }

    private static void collect(Node node, StringBuilder out) {
        if (node instanceof javafx.scene.control.Labeled l) {
            out.append(l.getText());
        } else if (node instanceof javafx.scene.text.Text t) {
            out.append(t.getText());
        } else if (node instanceof javafx.scene.Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) {
                collect(child, out);
            }
        }
    }
}
