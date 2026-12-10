package com.editora.ui;

import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TreeItem;

import com.editora.activity.ActivitySampler;
import com.editora.activity.ActivitySnapshot;
import com.editora.command.CommandRegistry;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code view.activity} in a real window: one Activity tab, sampling only while that tab is the one shown, and a
 * sample filling its rows. The "only while shown" part is the performance promise: a closed or hidden tab runs no
 * thread at all.
 */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ActivityTabFxTest {

    @BeforeAll
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @Test
    void theCommandOpensOneTabThatSamplesOnlyWhileShown() throws Exception {
        FxWindowFixture fx = FxWindowFixture.create();
        try {
            ActivityCoordinator activity = FxTestSupport.field(fx.controller, "activityCoordinator");
            CommandRegistry registry = FxTestSupport.field(fx.controller, "registry");
            TabPane tabPane = FxTestSupport.field(fx.controller, "tabPane");
            assertFalse(activity.samplingForTest(), "a window that never opened Activity samples nothing");

            FxTestSupport.runOnFx(() -> registry.run("view.activity"));
            int tabs = FxTestSupport.callOnFx(() -> tabPane.getTabs().size());
            Tab activityTab =
                    FxTestSupport.callOnFx(() -> tabPane.getSelectionModel().getSelectedItem());
            assertTrue(activityTab.getUserData() instanceof ActivityPane);
            assertTrue(FxTestSupport.callOnFx(activity::samplingForTest), "the shown tab samples");

            FxTestSupport.runOnFx(() -> registry.run("view.activity"));
            assertEquals(
                    tabs, (int) FxTestSupport.callOnFx(() -> tabPane.getTabs().size()), "no second tab");

            // Another tab in front: sampling stops; back to Activity: it starts again.
            FxTestSupport.runOnFx(() -> registry.run("file.new"));
            assertFalse(FxTestSupport.callOnFx(activity::samplingForTest), "a hidden tab samples nothing");
            FxTestSupport.runOnFx(() -> tabPane.getSelectionModel().select(activityTab));
            assertTrue(FxTestSupport.callOnFx(activity::samplingForTest));

            // Closed: nothing runs, and no plugin call is timed any more.
            FxTestSupport.runOnFx(() -> {
                tabPane.getTabs().remove(activityTab);
                if (activityTab.getOnClosed() != null) {
                    activityTab.getOnClosed().handle(null);
                }
            });
            assertFalse(FxTestSupport.callOnFx(activity::samplingForTest));
            assertEquals(0, com.editora.activity.PluginTimings.start(), "closing the tab ends plugin timing");
        } finally {
            fx.dispose();
        }
    }

    @Test
    void aSampleFillsTheGroupsAndTheFigures() throws Exception {
        FxWindowFixture fx = FxWindowFixture.create();
        try {
            ActivityCoordinator activity = FxTestSupport.field(fx.controller, "activityCoordinator");
            ActivityPane pane = FxTestSupport.callOnFx(activity::pane);
            ActivitySnapshot snapshot = ActivitySampler.forThisProcess().sample();

            FxTestSupport.runOnFx(() -> activity.apply(snapshot));

            TreeItem<ActivityRows.Row> root =
                    FxTestSupport.callOnFx(() -> pane.tableForTest().getRoot());
            ActivityRows.Row first =
                    FxTestSupport.callOnFx(() -> root.getChildren().get(0).getValue());
            assertEquals(ActivityRows.PROCESSES, first.key());
            ActivityRows.Row self = FxTestSupport.callOnFx(
                    () -> root.getChildren().get(0).getChildren().get(0).getValue());
            assertEquals(ActivityRows.Type.SELF, self.type());
            assertEquals(Long.toString(ProcessHandle.current().pid()), self.pid());

            // A second sample keeps the same tree items, so expansion and selection survive a refresh.
            TreeItem<ActivityRows.Row> before =
                    FxTestSupport.callOnFx(() -> root.getChildren().get(0));
            FxTestSupport.runOnFx(() -> pane.tableForTest()
                    .getSelectionModel()
                    .select(before.getChildren().get(0)));
            FxTestSupport.runOnFx(() -> activity.apply(snapshot));
            assertTrue(before == FxTestSupport.callOnFx(() -> root.getChildren().get(0)));
            assertEquals(
                    ActivityRows.Type.SELF,
                    FxTestSupport.callOnFx(() -> pane.tableForTest()
                            .getSelectionModel()
                            .getSelectedItem()
                            .getValue()
                            .type()));

            // The cards show the sample: Memory a size, Heap its use; nothing reads as unknown but what is.
            java.util.List<String> values = FxTestSupport.callOnFx(() -> pane.cardsForTest().stream()
                    .map(ActivityGraphics.Card::valueForTest)
                    .toList());
            assertEquals(7, values.size(), values.toString());
            assertTrue(values.get(1).endsWith("B"), "Memory: " + values);
            assertTrue(values.get(2).endsWith("B"), "Heap: " + values);
            assertTrue(
                    FxTestSupport.callOnFx(() -> pane.cardsForTest().get(1).getAccessibleText())
                            .startsWith("Memory:"),
                    "a card reads as its figure's sentence");

            // Editora's own row draws a bar under its memory, and its name carries an icon (shown, so it has cells).
            CommandRegistry registry = FxTestSupport.field(fx.controller, "registry");
            FxTestSupport.runOnFx(() -> registry.run("view.activity"));
            FxTestSupport.runOnFx(() -> activity.apply(snapshot));
            FxTestSupport.runOnFx(() -> {
                pane.applyCss();
                pane.layout();
            });
            boolean bar = FxTestSupport.callOnFx(() -> pane.tableForTest().lookupAll(".activity-usage").stream()
                    .anyMatch(n -> n instanceof ActivityGraphics.UsageBar u
                            && u.textForTest().endsWith("B")));
            assertTrue(bar, "a usage bar shows a memory figure");
            boolean icon = FxTestSupport.callOnFx(() -> pane.tableForTest().lookupAll(".activity-cell-name").stream()
                    .anyMatch(n -> n instanceof javafx.scene.control.Labeled l
                            && "Editora".equals(l.getText())
                            && l.getGraphic() != null));
            assertTrue(icon, "Editora's row carries an icon");

            String report = FxTestSupport.callOnFx(pane::report);
            assertTrue(report.contains("Heap:"), report);
            assertTrue(report.contains("Programs Editora started"), report);
        } finally {
            fx.dispose();
        }
    }

    @Test
    void everyFilledCellHasANameForAScreenReader() throws Exception {
        // A group row and a task leave PID, CPU and Memory blank; a blank filled cell read as nothing
        // (NamedControlsSweepFxTest).
        FxWindowFixture fx = FxWindowFixture.create();
        try {
            ActivityCoordinator activity = FxTestSupport.field(fx.controller, "activityCoordinator");
            CommandRegistry registry = FxTestSupport.field(fx.controller, "registry");
            FxTestSupport.runOnFx(() -> registry.run("view.activity"));
            ActivityPane pane = FxTestSupport.callOnFx(activity::pane);
            ActivitySnapshot snapshot = ActivitySampler.forThisProcess().sample();
            FxTestSupport.runOnFx(() -> activity.apply(snapshot));

            AccessibleNames names = new AccessibleNames();
            FxTestSupport.runOnFx(() -> names.scene(pane.getScene(), "Activity"));
            assertTrue(names.controls > 0);
            assertEquals(
                    java.util.List.of(),
                    names.unnamed().keySet().stream()
                            .filter(k -> k.contains("activity"))
                            .toList());
        } finally {
            fx.dispose();
        }
    }

    @Test
    void theStatusBarBusyIndicatorOpensActivity() throws Exception {
        FxWindowFixture fx = FxWindowFixture.create();
        try {
            TabPane tabPane = FxTestSupport.field(fx.controller, "tabPane");
            BackgroundTasks tasks = fx.controller.backgroundTasks();
            BackgroundTasks.Handle h = FxTestSupport.callOnFx(() -> tasks.start("Indexing…"));
            StatusBar bar = FxTestSupport.field(fx.controller, "statusBar");
            StatusSegment segment = FxTestSupport.field(bar, "backgroundTasks");

            FxTestSupport.runOnFx(segment::fire);

            Object shown = FxTestSupport.callOnFx(
                    () -> tabPane.getSelectionModel().getSelectedItem().getUserData());
            assertTrue(shown instanceof ActivityPane);
            FxTestSupport.runOnFx(h::done);
        } finally {
            fx.dispose();
        }
    }
}
