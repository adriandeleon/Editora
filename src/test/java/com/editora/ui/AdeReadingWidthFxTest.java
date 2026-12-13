package com.editora.ui;

import java.time.Instant;
import java.time.InstantSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import com.editora.agent.AcpJson;
import com.editora.config.Settings;
import com.editora.editor.UiZoom;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The transcript's reading width (P12 of docs/ade-redesign-proposals-2026-12-12.md; docs/ade-ui-design.md, "Density and
 * reading width"): Settings' Narrow, Normal, Wide and Full set the answer column's width, the prompt's bubble and the
 * work line keep to the same column, the ticker too, and the column grows with the UI zoom (125 % → 900 px at
 * Normal).
 */
@Tag("fx")
class AdeReadingWidthFxTest {

    private final List<Stage> stages = new ArrayList<>();
    private final AtomicLong now = new AtomicLong(1_000_000L);

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void close() throws Exception {
        FxTestSupport.runOnFx(() -> stages.forEach(Stage::close));
        DefaultUiZoom.restore();
    }

    private TranscriptModel model() {
        InstantSource clock = () -> Instant.ofEpochMilli(now.get());
        return new TranscriptModel(clock);
    }

    /** A transcript of {@code model} in a window {@code width} wide, with the ADE's stylesheets, attached. */
    private AdeTranscript shown(TranscriptModel model, double width) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, location -> {});
            t.setWallClock(now::get);
            Stage stage = new Stage();
            Scene scene = new Scene(new StackPane(t), width, 760);
            scene.getStylesheets()
                    .addAll(
                            css("/com/editora/styles/ui-font.css"),
                            css("/com/editora/styles/app.css"),
                            css(AdeChrome.ADE_CSS));
            stage.setScene(scene);
            stage.show();
            stages.add(stage);
            t.attach();
            return t;
        });
    }

    private static String css(String path) {
        return Objects.requireNonNull(AdeReadingWidthFxTest.class.getResource(path))
                .toExternalForm();
    }

    private static void layout(AdeTranscript view) {
        view.applyCss();
        view.layout();
        view.flow().layout();
    }

    /** A finished turn: a long prompt, one read, a long answer. */
    private void turn(TranscriptModel model) {
        model.add(new TranscriptEvent.Busy(true));
        model.add(new TranscriptEvent.UserPrompt("ask ".repeat(60), null, false));
        model.add(new TranscriptEvent.ToolCall(new AcpJson.ToolCall(
                "r1",
                "read /p/A.java",
                "read",
                "completed",
                List.of(new AcpJson.Location("/p/A.java", null)),
                "",
                null,
                List.of(),
                null,
                List.of())));
        model.add(new TranscriptEvent.AgentText("word ".repeat(150)));
        now.addAndGet(5_000);
        model.add(new TranscriptEvent.Busy(false));
    }

    private static Region node(AdeTranscript view, Class<? extends AdeTranscriptEntry> kind) {
        AdeTranscriptEntry entry = view.shownEntries().stream()
                .filter(kind::isInstance)
                .findFirst()
                .orElseThrow(() -> new AssertionError("no " + kind.getSimpleName()));
        return assertInstanceOf(Region.class, view.nodeFor(entry));
    }

    /** The prompt's card, inside its bubble row. */
    private static Region card(AdeTranscript view) {
        Node entry = node(view, AdeTranscriptEntry.Prompt.class);
        return Objects.requireNonNull(AdeTranscriptEntry.Prompt.card(entry), "the prompt's card");
    }

    @Test
    void eachReadingWidthSetsTheColumnAndTheBubbleAndWorkLineFollowIt() throws Exception {
        TranscriptModel model = model();
        AdeTranscript view = shown(model, 1500);
        FxTestSupport.runOnFx(() -> turn(model));
        FxTestSupport.awaitFxCondition(() -> !view.rendering(), "the reply's render");
        OnFx.pulses(2);
        for (String choice : Settings.ADE_READING_WIDTH_CHOICES) {
            FxTestSupport.runOnFx(() -> {
                double logical = Settings.adeReadingColumn(choice);
                view.setReadingWidth(logical);
                layout(view);
                Region reply = node(view, AdeTranscriptEntry.Reply.class);
                Region work = node(view, AdeTranscriptEntry.Work.class);
                Region prompt = node(view, AdeTranscriptEntry.Prompt.class);
                double flow = view.flow().getWidth();
                if (Settings.ADE_READING_FULL.equals(choice)) {
                    assertEquals(Double.MAX_VALUE, reply.getMaxWidth(), choice + ": no cap");
                    assertTrue(reply.getWidth() > 1200, choice + ": the transcript's width, " + reply.getWidth());
                } else {
                    double column = UiZoom.px(logical);
                    for (Region r : List.of(reply, work, prompt)) {
                        assertEquals(column, r.getMaxWidth(), 0.5, choice + ": " + r.getStyleClass());
                        assertTrue(r.getWidth() <= column + 0.5, choice + ": in the column, " + r.getWidth());
                    }
                    assertEquals(column, reply.getWidth(), 0.5, choice + ": a long answer fills the column");
                    assertTrue(flow > column, "the window is wider than the column");
                }
                assertEquals(reply.getMaxWidth(), view.ticker().getMaxWidth(), 0.5, choice + ": the ticker too");
                // The prompt's row gets the column the answer gets; its bubble takes at most its share of it.
                Region card = card(view);
                AdeTranscriptEntry.BubbleRow row =
                        assertInstanceOf(AdeTranscriptEntry.BubbleRow.class, card.getParent());
                assertEquals(reply.getMaxWidth(), prompt.getMaxWidth(), 0.5, choice + ": the prompt's column");
                assertTrue(prompt.getWidth() > 0, choice + ": the prompt is on screen");
                assertEquals(reply.getWidth(), prompt.getWidth(), 0.5, choice + ": the same column");
                assertTrue(
                        card.getWidth() <= row.getWidth() * AdeTranscriptEntry.BubbleRow.BUBBLE_SHARE + 1,
                        choice + ": the bubble keeps its share, " + card.getWidth() + " of " + row.getWidth());
                assertTrue(card.getWidth() > row.getWidth() * 0.7, choice + ": a long prompt wraps at it");
            });
        }
        FxTestSupport.runOnFx(() -> {
            view.setReadingWidth(Settings.adeReadingColumn(Settings.ADE_READING_NARROW));
            layout(view);
            double narrow = node(view, AdeTranscriptEntry.Reply.class).getWidth();
            view.setReadingWidth(Settings.adeReadingColumn(Settings.ADE_READING_WIDE));
            layout(view);
            Region reply = node(view, AdeTranscriptEntry.Reply.class);
            double wide = reply.getWidth();
            assertEquals(600, narrow, 0.5);
            assertEquals(960, wide, 0.5);
            // The text itself, not only its row: the Markdown renderer's own 860 px cap does not hold it back.
            Region text = assertInstanceOf(Region.class, reply.lookup(".markdown-preview"), "the rendered answer");
            assertTrue(text.getWidth() > 900, "the answer's text takes the Wide column: " + text.getWidth());
        });
    }

    @Test
    void theColumnGrowsWithTheUiZoom() throws Exception {
        TranscriptModel model = model();
        AdeTranscript view = shown(model, 1500);
        FxTestSupport.runOnFx(() -> turn(model));
        FxTestSupport.awaitFxCondition(() -> !view.rendering(), "the reply's render");
        OnFx.pulses(2);
        FxTestSupport.runOnFx(() -> {
            layout(view);
            assertEquals(AdeTranscript.COLUMN_WIDTH, view.readingWidth(), "Normal by default");
            assertEquals(720, node(view, AdeTranscriptEntry.Reply.class).getMaxWidth(), 0.5);
            Themes.applyUiZoom(125);
            layout(view);
            assertEquals(900, node(view, AdeTranscriptEntry.Reply.class).getMaxWidth(), 0.5, "125 % of 720");
            assertEquals(900, view.ticker().getMaxWidth(), 0.5, "the ticker too");
            // The width chosen at this zoom: Wide is 960 × 1.25.
            view.setReadingWidth(Settings.adeReadingColumn(Settings.ADE_READING_WIDE));
            assertEquals(1200, node(view, AdeTranscriptEntry.Reply.class).getMaxWidth(), 0.5);
            assertEquals(1200, node(view, AdeTranscriptEntry.Work.class).getMaxWidth(), 0.5);
            Themes.applyUiZoom(Settings.DEFAULT_UI_ZOOM);
            assertEquals(960, node(view, AdeTranscriptEntry.Reply.class).getMaxWidth(), 0.5, "and back with it");
        });
        // A node built later takes the width in force, at the zoom in force.
        FxTestSupport.runOnFx(() -> {
            Themes.applyUiZoom(125);
            model.add(new TranscriptEvent.AgentText("later"));
        });
        OnFx.pulses(2);
        FxTestSupport.runOnFx(() -> {
            AdeTranscriptEntry last = view.shownEntries().getLast();
            Region built = assertInstanceOf(Region.class, view.nodeFor(last));
            assertNotNull(built);
            assertEquals(1200, built.getMaxWidth(), 0.5);
        });
    }

    /** The setting's values, pure: Narrow 600, Normal 720, Wide 960, Full no cap; anything else Normal. */
    @Test
    void theChoicesAreTheirWidths() {
        assertEquals(600, Settings.adeReadingColumn(Settings.ADE_READING_NARROW));
        assertEquals(AdeTranscript.COLUMN_WIDTH, Settings.adeReadingColumn(Settings.ADE_READING_NORMAL));
        assertEquals(960, Settings.adeReadingColumn(Settings.ADE_READING_WIDE));
        assertEquals(Double.MAX_VALUE, Settings.adeReadingColumn(Settings.ADE_READING_FULL));
        assertEquals(AdeTranscript.COLUMN_WIDTH, Settings.adeReadingColumn("huge"));
        assertEquals(AdeTranscript.COLUMN_WIDTH, Settings.adeReadingColumn(null));
    }
}
