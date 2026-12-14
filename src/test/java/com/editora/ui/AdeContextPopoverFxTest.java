package com.editora.ui;

import java.util.ArrayList;
import java.util.List;

import javafx.scene.Scene;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import com.editora.agent.AcpJson;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The composer's context popover (docs/ade-sessions.md, "Context and usage"): what fills the context window, as
 * Claude Code's {@code /context} lists it. Before it, the ADE showed only a ring, and for a Claude Code chat an empty
 * one: the CLI's usage said no window size.
 */
@Tag("fx")
class AdeContextPopoverFxTest {

    private final List<Stage> stages = new ArrayList<>();

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void close() throws Exception {
        FxTestSupport.runOnFx(() -> stages.forEach(Stage::close));
    }

    /** What the Claude Code CLI said of a new chat in the Editora repository (CLI 2.1.346, haiku). */
    static List<AcpJson.ContextPart> parts(long messages) {
        long used = 3_809 + 23_167 + 9_302 + 6_579 + messages;
        return List.of(
                new AcpJson.ContextPart("system_prompt", "System prompt", 3_809, "used"),
                new AcpJson.ContextPart("system_tools", "System tools", 23_167, "used"),
                new AcpJson.ContextPart("system_tools_deferred", "System tools (deferred)", 22_136, "deferred"),
                new AcpJson.ContextPart("memory_files", "Memory files", 9_302, "used"),
                new AcpJson.ContextPart("skills", "Skills", 6_579, "used"),
                new AcpJson.ContextPart("messages", "Messages", messages, "used"),
                new AcpJson.ContextPart("autocompact_buffer", "Autocompact buffer", 33_000, "buffer"),
                new AcpJson.ContextPart("free_space", "Free space", 200_000 - used - 33_000, "free"));
    }

    @Test
    void theRowsNameEachPartWithItsTokensAndShareAndLeaveTheDeferredOut() {
        List<AdeContextPopover.Row> rows = AdeContextPopover.rows(200_000, parts(1_549));
        assertEquals(
                List.of(
                        "system_prompt",
                        "system_tools",
                        "memory_files",
                        "skills",
                        "messages",
                        "autocompact_buffer",
                        "free_space"),
                rows.stream().map(AdeContextPopover.Row::id).toList(),
                "deferred tools take no room");
        assertEquals(tr("ade.context.part.memory_files"), rows.get(2).name());
        assertEquals(9_302 / 200_000.0, rows.get(2).share(), 1e-9);
        assertEquals("ade-context-system", rows.get(0).tone());
        assertEquals("ade-context-added", rows.get(2).tone());
        assertEquals("ade-context-messages", rows.get(4).tone());
        assertEquals("ade-context-buffer", rows.get(5).tone());
        assertEquals("ade-context-free", rows.get(6).tone());
        assertEquals(tr("ade.context.share.small"), AdeContextPopover.percent(1_549 / 200_000.0));
        assertEquals(tr("ade.context.percent", 12), AdeContextPopover.percent(23_167 / 200_000.0));
        assertEquals(
                "Plugin things",
                AdeContextPopover.name(new AcpJson.ContextPart("plugin_things", "Plugin things", 10, "used")),
                "a part Editora does not know keeps the agent's name");
        assertTrue(AdeContextPopover.rows(0, parts(1)).isEmpty(), "no window: no rows");
    }

    @Test
    void theRingOpensThePopoverWithTheTotalsTheBarAndARowPerPart() throws Exception {
        FxTestSupport.runOnFx(() -> {
            TranscriptModel model = new TranscriptModel();
            AdeComposer composer = show();
            composer.follow("one", model);
            assertFalse(composer.toggleContext(), "nothing to show before the agent says");

            long used = 3_809 + 23_167 + 9_302 + 6_579 + 1_549;
            model.add(new TranscriptEvent.ContextUse(used, 200_000, parts(1_549)));
            assertTrue(composer.meterText().contains(tr("ade.context.clickTip")), composer.meterText());
            composer.ring().fireEvent(click(composer.ring()));
            AdeContextPopover p = composer.contextPopover();
            assertTrue(p.isShowing(), "a click on the ring opens it");
            assertEquals(tr("agent.contextMeter", "44k", "200k", Math.round(100.0 * used / 200_000)), p.summaryText());
            assertEquals(7, p.rowsText().size());
            assertEquals(
                    tr("ade.context.row", tr("ade.context.part.memory_files"), "9.3k", tr("ade.context.percent", 5)),
                    p.rowsText().get(2));
            assertEquals(
                    List.of(
                            "ade-context-system",
                            "ade-context-system",
                            "ade-context-added",
                            "ade-context-added",
                            "ade-context-messages",
                            "ade-context-buffer"),
                    p.barTones(),
                    "the free space is the bar's track");
            assertEquals("", p.noteText());

            // During the next turn the usage moves without parts: the totals follow, the parts stay and say so.
            model.add(new TranscriptEvent.ContextUse(used + 20_000, 200_000));
            assertEquals(7, p.rowsText().size());
            assertEquals(tr("ade.context.stale"), p.noteText());
            assertTrue(p.summaryText().startsWith(tr("agent.contextMeter", "64k", "200k", 32)), p.summaryText());

            assertTrue(composer.toggleContext(), "the command closes it again");
            assertFalse(p.isShowing());
            assertTrue(composer.toggleContext());
            model.clear();
            assertFalse(p.isShowing(), "a cleared chat closes it");
            assertFalse(composer.toggleContext(), "and has nothing to show");
        });
    }

    @Test
    void anAgentThatGivesOnlyTheTotalsGetsTheTotalsAndALineThatSaysSo() throws Exception {
        FxTestSupport.runOnFx(() -> {
            TranscriptModel model = new TranscriptModel();
            AdeComposer composer = show();
            composer.follow("one", model);
            model.add(new TranscriptEvent.ContextUse(170_000, 200_000));
            assertTrue(composer.toggleContext());
            AdeContextPopover p = composer.contextPopover();
            assertTrue(p.summaryText().endsWith(tr("ade.context.warn")), "85 % warns: " + p.summaryText());
            assertTrue(p.rowsText().isEmpty());
            assertEquals(tr("ade.context.noParts"), p.noteText());
            assertEquals(List.of("ade-context-messages"), p.barTones(), "one segment: what is in use");
            composer.follow("two", new TranscriptModel());
            assertFalse(p.isShowing(), "another chat closes it");
        });
    }

    private AdeComposer show() {
        AdeComposer composer = new AdeComposer(p -> {}, () -> {});
        Stage stage = new Stage();
        Scene scene = new Scene(new VBox(composer), 700, 300);
        scene.getStylesheets().setAll(AdeChrome.sheets());
        stage.setScene(scene);
        stage.show();
        stages.add(stage);
        composer.applyCss();
        composer.layout();
        return composer;
    }

    private static javafx.scene.input.MouseEvent click(javafx.scene.Node target) {
        return new javafx.scene.input.MouseEvent(
                javafx.scene.input.MouseEvent.MOUSE_CLICKED,
                1,
                1,
                1,
                1,
                javafx.scene.input.MouseButton.PRIMARY,
                1,
                false,
                false,
                false,
                false,
                true,
                false,
                false,
                false,
                false,
                true,
                null);
    }
}
