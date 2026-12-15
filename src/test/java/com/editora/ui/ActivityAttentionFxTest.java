package com.editora.ui;

import java.nio.file.Path;
import java.util.List;

import javafx.scene.Node;

import com.editora.activity.ActivityText;
import com.editora.session.AttentionStats;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Activity view's Attention row (H12 of docs/ade-harness-wants.md): hidden until the ADE counted something, then
 * one card per count with this week's figure over last week's, each named for a screen reader.
 */
@Tag("fx")
class ActivityAttentionFxTest {

    @TempDir
    Path dir;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static ActivityPane pane() {
        return new ActivityPane(new ActivityPane.Actions() {
            @Override
            public void stop(ActivityRows.Row row) {}

            @Override
            public void restart(ActivityRows.Row row) {}

            @Override
            public void cancel(ActivityRows.Row row) {}

            @Override
            public void copyReport(String report) {}

            @Override
            public void copyCommandLine(ActivityRows.Row row) {}

            @Override
            public void notOffered(String messageKey) {}
        });
    }

    @Test
    void theRowShowsOnceSomethingIsCountedWithThisWeekOverLastWeek() throws Exception {
        AttentionStats stats = AttentionStats.in(dir);
        ActivityPane pane = FxTestSupport.callOnFx(ActivityAttentionFxTest::pane);
        FxTestSupport.runOnFx(() -> {
            pane.setAttention(stats);
            assertFalse(pane.attentionForTest().isVisible(), "nothing counted: no row");
            assertFalse(pane.attentionForTest().isManaged());
        });
        stats.add(AttentionStats.Kind.ASKED);
        stats.add(AttentionStats.Kind.ASKED);
        stats.add(AttentionStats.Kind.WAITED_MILLIS, 90_000);
        FxTestSupport.runOnFx(() -> {
            pane.setAttention(stats);
            assertTrue(pane.attentionForTest().isVisible());
            List<String> spoken = pane.attentionForTest().lookupAll(".activity-attention-card").stream()
                    .map(Node::getAccessibleText)
                    .toList();
            assertEquals(AttentionStats.Kind.values().length, spoken.size(), "one card per count");
            assertEquals(tr("activity.attention.spoken", tr("activity.attention.asked"), "2", "0"), spoken.get(0));
            assertEquals(
                    tr(
                            "activity.attention.spoken",
                            tr("activity.attention.waited"),
                            ActivityText.elapsed(90_000),
                            ActivityText.elapsed(0)),
                    spoken.get(1),
                    "the time waited reads as a time");
        });
    }
}
