package com.editora.ui;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;

import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.layout.Region;

import com.editora.agent.AcpJson;
import com.editora.command.KeymapManager;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE's side panes (docs/ade-side-panes.md): the Plan pane follows the shown chat's plan live, the Tasks pane
 * lists the chat's task lists newest first, switching chats switches the model a pane listens to, and a pane that is
 * not on screen listens to no model at all.
 */
@Tag("fx")
class AdePanesFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static AcpJson.PlanEntry entry(String content, String status) {
        return new AcpJson.PlanEntry(content, status);
    }

    private static TranscriptEvent.Plan plan(AcpJson.PlanEntry... entries) {
        return new TranscriptEvent.Plan(List.of(entries));
    }

    private static TranscriptEvent.UserPrompt prompt(String text) {
        return new TranscriptEvent.UserPrompt(text, null, false);
    }

    /** Lays {@code region} out in a scene of its own, so its lists make their cells. */
    private static void layout(Region region) {
        if (region.getScene() == null) {
            new Scene(region, 420, 600);
        }
        region.applyCss();
        region.layout();
    }

    /** The filled cells of the lists under {@code region}, top to bottom. */
    private static List<ListCell<?>> cells(Region region) {
        layout(region);
        List<ListCell<?>> out = new ArrayList<>();
        for (Node n : region.lookupAll(".list-cell")) {
            if (n instanceof ListCell<?> cell && !cell.isEmpty() && cell.getItem() != null && cell.isVisible()) {
                out.add(cell);
            }
        }
        out.sort((a, b) -> Integer.compare(a.getIndex(), b.getIndex()));
        return out;
    }

    /**
     * M6 audit P10 (TBAR-12) and P15 (TBAR-03): a stripe button's right-click menu shows its pane, or hides it when it
     * shows, with the chord of the pane's command; and after a keymap switch the button's tooltip and name carry the
     * new chord, not the one read when the stripe was built.
     */
    @Test
    void aStripeButtonHasAShowOrHideMenuAndFollowsAKeymapSwitch() throws Exception {
        FxTestSupport.runOnFx(() -> {
            com.editora.command.KeymapManager keymap = new com.editora.command.KeymapManager();
            keymap.loadNamed("cua");
            AdePanes panes = new AdePanes(keymap);
            List<String> pressed = new ArrayList<>();
            panes.stripe(pressed::add);
            javafx.scene.control.Button diff = panes.button("diff");
            assertNotNull(diff);
            javafx.scene.control.ContextMenu menu = diff.getContextMenu();
            assertNotNull(menu, "the stripe button has a right-click menu");
            javafx.scene.control.MenuItem row = menu.getItems().getFirst();
            menu.getOnShowing().handle(new javafx.stage.WindowEvent(menu, javafx.stage.WindowEvent.WINDOW_SHOWING));
            assertEquals(tr("ade.pane.menu.show"), row.getText());
            assertEquals(
                    com.editora.ade.AdeController.paneCommand("diff"),
                    com.editora.editor.MenuChords.commandOf(row),
                    "the row shows the pane command's chord");
            row.fire();
            assertEquals(List.of("diff"), pressed, "it runs what the button runs");
            panes.show("diff");
            menu.getOnShowing().handle(new javafx.stage.WindowEvent(menu, javafx.stage.WindowEvent.WINDOW_SHOWING));
            assertEquals(tr("toolwindow.hide"), row.getText(), "shown: Hide");

            String command = com.editora.ade.AdeController.paneCommand("diff");
            String chord = "C-S-F9";
            assertFalse(diff.getAccessibleText().contains(keymap.display(chord)), diff.getAccessibleText());
            java.util.Map<String, String> rebind = new java.util.HashMap<>();
            String was = keymap.chordFor(command);
            if (was != null) {
                rebind.put(was, com.editora.command.KeymapManager.UNBIND);
            }
            rebind.put(chord, command);
            keymap.applyOverrides(rebind); // a keymap switch, as Settings applies it
            panes.settingsApplied();
            assertTrue(diff.getAccessibleText().contains(keymap.display(chord)), diff.getAccessibleText());
            String tip = com.editora.editor.ControlNames.tipText(diff);
            assertTrue(tip != null && tip.contains(keymap.display(chord)), String.valueOf(tip));
        });
    }

    @Test
    void thePlanPaneFollowsTheShownChatsPlanLive() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdePanes panes = new AdePanes(new KeymapManager());
            TranscriptModel chat = new TranscriptModel();
            panes.follow(chat);
            panes.show("plan");
            AdePlanPane pane = assertInstanceOf(AdePlanPane.class, panes.pane("plan"));
            assertEquals(tr("ade.planPane.empty"), pane.placeholderText(), "a chat with no plan says so");
            assertEquals("", pane.progressText());

            chat.add(prompt("fix the build"));
            chat.add(plan(entry("Read the log", "in_progress"), entry("Fix the test", "pending")));
            assertEquals(tr("ade.planPane.progress", 0, 2), pane.progressText());

            chat.add(plan(
                    entry("Read the log", "completed"),
                    entry("Fix the test", "in_progress"),
                    new AcpJson.PlanEntry("Run it ten times", "pending", "high")));
            assertEquals(tr("ade.planPane.progress", 1, 3), pane.progressText(), "N of M follows each update");
            List<ListCell<?>> rows = cells(panes.view());
            assertEquals(3, rows.size());
            // Each status has a glyph of its own shape, beside its colour class (ACC-05).
            assertEquals("☑", glyph(rows.get(0)));
            assertEquals("◐", glyph(rows.get(1)));
            assertEquals("☐", glyph(rows.get(2)));
            assertTrue(rows.get(0).getStyleClass().contains("plan-entry-completed"));
            assertEquals(
                    tr(
                            "ade.planPane.row.priority",
                            tr("ade.plan.status.pending"),
                            "Run it ten times",
                            tr("ade.plan.priority.high")),
                    rows.get(2).getAccessibleText(),
                    "a screen reader hears the status and priority in words");
            assertTrue(rows.get(2).lookupAll(".ade-plan-priority").stream()
                    .anyMatch(n ->
                            n instanceof Label l && l.isVisible() && l.getText().equals(tr("ade.plan.priority.high"))));
            assertTrue(
                    rows.get(0).lookupAll(".ade-plan-priority").stream().noneMatch(Node::isVisible),
                    "no priority sent, none shown");

            chat.add(prompt("next"));
            assertTrue(pane.plan().isEmpty(), "a plan is its turn's");
            assertEquals("", pane.progressText());
        });
    }

    @Test
    void aPaneAttachedLateShowsTheCurrentPlanAndNoneAfterAPrompt() throws Exception {
        FxTestSupport.runOnFx(() -> {
            TranscriptModel chat = new TranscriptModel();
            chat.add(prompt("one"));
            chat.add(plan(entry("a", "completed"), entry("b", "completed")));
            AdePanes panes = new AdePanes(new KeymapManager());
            panes.show("plan");
            AdePlanPane pane = (AdePlanPane) panes.pane("plan");
            assertNotNull(pane);
            assertEquals(tr("ade.pane.noSession"), pane.placeholderText(), "no chat shown");

            panes.follow(chat);
            assertEquals(tr("ade.planPane.progress", 2, 2), pane.progressText());

            TranscriptModel next = new TranscriptModel();
            next.add(plan(entry("old", "pending")));
            next.add(prompt("two"));
            panes.follow(next);
            assertTrue(pane.plan().isEmpty(), "the replay ends after a prompt: that turn has no plan yet");
        });
    }

    @Test
    void switchingChatsSwitchesTheModelWithNoStaleUpdates() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdePanes panes = new AdePanes(new KeymapManager());
            TranscriptModel first = new TranscriptModel();
            TranscriptModel second = new TranscriptModel();
            panes.show("plan");
            panes.follow(first);
            first.add(plan(entry("first's task", "in_progress")));
            assertEquals(1, first.viewCount());

            panes.follow(second);
            assertEquals(0, first.viewCount(), "the old chat's model has no listener of the pane left");
            assertEquals(1, second.viewCount());
            AdePlanPane pane = (AdePlanPane) panes.pane("plan");
            assertNotNull(pane);
            assertTrue(pane.plan().isEmpty(), "the second chat has no plan");

            first.add(plan(entry("first's task", "completed"), entry("more", "pending")));
            assertTrue(pane.plan().isEmpty(), "an update of the chat no longer shown does not reach the pane");
            second.add(plan(entry("second's task", "pending")));
            assertEquals("second's task", pane.plan().getFirst().content());

            panes.follow(null);
            assertEquals(0, second.viewCount());
            assertEquals(tr("ade.pane.noSession"), pane.placeholderText());

            panes.follow(second);
            panes.dispose();
            assertEquals(0, second.viewCount(), "a closed window leaves no listener behind (PERF-13)");
        });
    }

    @Test
    void aPaneNotOnScreenListensToNoModel() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdePanes panes = new AdePanes(new KeymapManager());
            TranscriptModel chat = new TranscriptModel();
            panes.follow(chat);
            assertEquals(0, chat.viewCount(), "the column is hidden: no pane is built or attached");
            assertNull(panes.pane("plan"), "panes build on first show (PERF-14/15)");

            panes.show("plan");
            assertEquals(1, chat.viewCount());
            panes.show("tasks");
            assertEquals(1, chat.viewCount(), "only the pane on screen listens");
            AdePlanPane plan = (AdePlanPane) panes.pane("plan");
            assertNotNull(plan);
            chat.add(plan(entry("while hidden", "pending")));
            assertTrue(plan.plan().isEmpty(), "the hidden Plan pane did no work for the event");

            panes.show(null);
            assertEquals(0, chat.viewCount(), "the column hidden: nothing listens");
            panes.show("diff");
            assertEquals(0, chat.viewCount(), "a pane that arrives later listens to nothing");

            panes.show("plan");
            assertEquals("while hidden", plan.plan().getFirst().content(), "shown again, it catches up from the model");
        });
    }

    @Test
    void aLateAttachRedrawsEachListOnceNotPerReplayedEvent() throws Exception {
        FxTestSupport.runOnFx(() -> {
            TranscriptModel chat = new TranscriptModel();
            for (int i = 0; i < 500; i++) {
                chat.add(prompt("turn " + i));
                chat.add(plan(entry("t" + i, "in_progress")));
                chat.add(new TranscriptEvent.AgentText("reply " + i));
                chat.add(plan(entry("t" + i, "completed")));
            }
            AdePanes panes = new AdePanes(new KeymapManager());
            panes.show("plan");
            panes.show("tasks");
            AdePlanPane plan = (AdePlanPane) panes.pane("plan");
            AdeTasksPane tasks = (AdeTasksPane) panes.pane("tasks");
            assertNotNull(plan);
            assertNotNull(tasks);
            int[] changes = new int[2];
            plan.list().getItems().addListener((javafx.collections.ListChangeListener<AcpJson.PlanEntry>)
                    c -> changes[0]++);
            tasks.list().getItems().addListener((javafx.collections.ListChangeListener<TranscriptModel.PlanRun>)
                    c -> changes[1]++);

            panes.follow(chat); // Tasks is on screen
            assertEquals(1, changes[1], "the Tasks pane read the kept plans in one change");
            assertEquals(TranscriptModel.MAX_PLANS, tasks.runs().size());
            panes.show("plan");
            assertEquals(1, changes[0], "the Plan pane drew the replay's last plan once");
            assertEquals("t499", plan.plan().getFirst().content());

            chat.add(new TranscriptEvent.AgentText("more text"));
            chat.add(new TranscriptEvent.Thought("thinking"));
            assertEquals(1, changes[0], "reply and thought chunks cost the Plan pane no redraw");
        });
    }

    @Test
    void theTasksPaneListsEveryTaskListNewestFirst() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AtomicLong now =
                    new AtomicLong(Instant.parse("2026-12-08T10:00:00Z").toEpochMilli());
            TranscriptModel chat = new TranscriptModel(() -> Instant.ofEpochMilli(now.get()));
            chat.add(prompt("one"));
            chat.add(plan(entry("a", "completed"), entry("b", "pending")));
            chat.add(new TranscriptEvent.Busy(false));
            AdePanes panes = new AdePanes(new KeymapManager());
            panes.follow(chat);
            panes.show("tasks");
            AdeTasksPane pane = assertInstanceOf(AdeTasksPane.class, panes.pane("tasks"));
            assertEquals(1, pane.runs().size(), "what the chat had before the pane showed");

            now.addAndGet(60_000);
            chat.add(prompt("two"));
            chat.add(new TranscriptEvent.Busy(true));
            chat.add(plan(entry("c", "in_progress")));
            now.addAndGet(60_000);
            chat.add(plan(entry("c", "completed"), entry("d", "in_progress"))); // the same turn, updated in place
            List<TranscriptModel.PlanRun> runs = pane.runs();
            assertEquals(2, runs.size());
            assertEquals(
                    List.of(2, 1),
                    runs.stream().map(TranscriptModel.PlanRun::turn).toList(),
                    "newest first");
            assertEquals(1, runs.getFirst().done());
            assertTrue(pane.current(runs.get(0)), "the running turn's list is still working");
            assertFalse(pane.current(runs.get(1)));
            assertEquals(AdeTasksPane.State.WORKING, AdeTasksPane.state(runs.get(0), true));
            assertEquals(AdeTasksPane.State.STOPPED, AdeTasksPane.state(runs.get(1), false), "turn one left b undone");

            List<ListCell<?>> rows = cells(panes.view());
            assertEquals(2, rows.size());
            assertTrue(rows.get(0).getAccessibleText().contains(tr("ade.tasksPane.state.working")));
            assertTrue(rows.get(1).getAccessibleText().contains(tr("ade.tasksPane.state.stopped")));
            assertEquals(pane.head(runs.get(0)), rows.get(0).getAccessibleText());
            assertTrue(
                    pane.head(runs.get(0))
                            .endsWith(tr("ade.tasksPane.head", "", "", 1, 2).substring(4)),
                    "how far it got: " + pane.head(runs.get(0)));

            chat.add(plan(entry("c", "completed"), entry("d", "completed")));
            chat.add(new TranscriptEvent.Busy(false));
            assertEquals(
                    AdeTasksPane.State.FINISHED, AdeTasksPane.state(pane.runs().getFirst(), false));
            assertTrue(cells(panes.view()).getFirst().getAccessibleText().contains(tr("ade.tasksPane.state.finished")));

            chat.clear();
            assertTrue(pane.runs().isEmpty(), "a new chat starts a new history");
            assertEquals(tr("ade.tasksPane.empty"), pane.placeholderText());
        });
    }

    @Test
    void theTasksPaneKeepsAtMostTheModelsBound() throws Exception {
        FxTestSupport.runOnFx(() -> {
            TranscriptModel chat = new TranscriptModel();
            AdePanes panes = new AdePanes(new KeymapManager());
            panes.follow(chat);
            panes.show("tasks");
            AdeTasksPane pane = (AdeTasksPane) panes.pane("tasks");
            assertNotNull(pane);
            for (int i = 0; i < TranscriptModel.MAX_PLANS + 3; i++) {
                chat.add(prompt("turn " + i));
                chat.add(plan(entry("t" + i, "completed")));
            }
            assertEquals(TranscriptModel.MAX_PLANS, pane.runs().size());
            assertEquals(TranscriptModel.MAX_PLANS + 3, pane.runs().getFirst().turn());
            assertEquals(chat.plans().reversed(), pane.runs(), "the pane mirrors the model, newest first");
        });
    }

    @Test
    void aTimeIsTheTimeAloneTodayAndTheDateBeforeThat() {
        Instant at = Instant.parse("2026-12-08T14:05:00Z");
        String today = AdeTasksPane.when(at, LocalDate.of(2026, 12, 8), ZoneOffset.UTC, Locale.UK);
        String earlier = AdeTasksPane.when(at, LocalDate.of(2026, 12, 9), ZoneOffset.UTC, Locale.UK);
        assertEquals("14:05", today);
        assertTrue(earlier.contains("14:05") && earlier.length() > today.length(), earlier);
        assertEquals("◌", AdeTasksPane.glyph(AdeTasksPane.State.STOPPED));
    }

    @Test
    void theStripeNamesEachPaneAndMarksTheOneShown() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdePanes panes = new AdePanes(new KeymapManager());
            List<String> pressed = new ArrayList<>();
            Region stripe = panes.stripe(pressed::add);
            assertEquals(tr("ade.panes.stripe"), stripe.getAccessibleText());
            panes.show("tasks");
            var tasks = panes.button("tasks");
            var plan = panes.button("plan");
            assertNotNull(tasks);
            assertNotNull(plan);
            assertTrue(tasks.getPseudoClassStates().contains(PseudoClass.getPseudoClass("open")));
            assertFalse(plan.getPseudoClassStates().contains(PseudoClass.getPseudoClass("open")));
            assertTrue(
                    plan.getAccessibleText().startsWith(tr("ade.pane.plan")), "TBAR-12: " + plan.getAccessibleText());
            assertFalse(plan.isFocusTraversable(), "TBAR-02: stripe buttons stay out of Tab");
            plan.fire();
            assertEquals(List.of("plan"), pressed, "a button runs its pane's command, through the window");

            assertEquals(tr("ade.pane.tasks"), panes.view().getAccessibleText(), "the column is named for its pane");
            panes.show("pr");
            AdePanes.Later later = assertInstanceOf(AdePanes.Later.class, panes.pane("pr"));
            assertEquals(tr("ade.pane.later", tr("ade.pane.pr")), later.text());
            assertTrue(later.view().lookupAll(".ade-placeholder").stream().allMatch(Node::isFocusTraversable));
            assertSame(later, panes.pane("pr"), "built once");
        });
    }

    @Test
    void theListsCopyTheirRowsAsAMarkdownChecklist() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdePanes panes = new AdePanes(new KeymapManager());
            com.editora.command.CommandRegistry registry = new com.editora.command.CommandRegistry();
            panes.register(registry);
            TranscriptModel chat = new TranscriptModel();
            chat.add(prompt("go"));
            chat.add(plan(
                    entry("Read the log", "completed"),
                    new AcpJson.PlanEntry("Fix the test", "in_progress", "high"),
                    entry("Run it", "pending")));
            panes.follow(chat);
            panes.show("plan");
            AdePlanPane plan = (AdePlanPane) panes.pane("plan");
            assertNotNull(plan);
            var menu = plan.list().getContextMenu();
            assertNotNull(menu, "MENU-05: the Plan list has a right-click menu");
            menu.getOnShowing().handle(null);
            assertTrue(menu.getItems().getFirst().isDisable(), "nothing selected: Copy Task says why it cannot run");

            plan.list().getSelectionModel().select(1);
            menu.getOnShowing().handle(null);
            menu.getItems().getFirst().fire();
            assertEquals(
                    "- [ ] Fix the test (" + tr("ade.plan.status.in_progress") + ", " + tr("ade.plan.priority.high")
                            + ")\n",
                    javafx.scene.input.Clipboard.getSystemClipboard().getString());
            registry.run(AdePanes.COPY_PLAN);
            assertEquals(
                    "- [x] Read the log\n- [ ] Fix the test (" + tr("ade.plan.status.in_progress") + ", "
                            + tr("ade.plan.priority.high") + ")\n- [ ] Run it\n",
                    javafx.scene.input.Clipboard.getSystemClipboard().getString());

            registry.run(AdePanes.COPY_TASK_LIST); // the Tasks pane is not shown: nothing happens
            panes.show("tasks");
            AdeTasksPane tasks = (AdeTasksPane) panes.pane("tasks");
            assertNotNull(tasks);
            assertNotNull(tasks.list().getContextMenu(), "MENU-05: the Tasks list has a right-click menu");
            tasks.list().getSelectionModel().select(0);
            registry.run(AdePanes.COPY_TASK_LIST);
            String copied = javafx.scene.input.Clipboard.getSystemClipboard().getString();
            assertTrue(copied.startsWith(tasks.head(tasks.runs().getFirst()) + "\n\n- [x] Read the log"), copied);
            registry.run(AdePanes.COPY_TASK); // the Plan pane is not shown: the clipboard keeps the task list
            assertEquals(
                    copied, javafx.scene.input.Clipboard.getSystemClipboard().getString());
        });
    }

    private static String glyph(ListCell<?> cell) {
        return cell.lookupAll(".ade-plan-glyph").stream()
                .map(n -> ((Label) n).getText())
                .findFirst()
                .orElse("");
    }
}
