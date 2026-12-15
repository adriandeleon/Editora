package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import javafx.event.ActionEvent;
import javafx.event.EventType;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextField;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;

import com.editora.dap.ConsoleEvaluation;
import com.editora.dap.DapManager;
import com.editora.dap.DapModels;
import com.editora.editor.ControlNames;
import com.editora.run.StackTraceLinks;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Debug panel's variables tree as the user works it: watches added, edited and removed, a value set, a
 * large array paged, the row menu — and the stack, the evaluate field and the toolbar around it. The
 * adapter is a scripted {@link DebugPanel.Actions}; the prompt is answered by the test.
 */
@Tag("fx")
class DebugPanelWatchesFxTest {

    private static final int LOCALS = 1000;
    private static final int ARRAY = 2000;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    /** Plays the adapter: canned children per reference, canned watch results, and a record of what was asked. */
    private static final class Adapter implements DebugPanel.Actions {
        final Map<Integer, List<DapModels.VariableInfo>> children = new HashMap<>();
        final Map<String, DapModels.EvalResult> watchResults = new HashMap<>();
        final List<String> calls = new ArrayList<>();
        final List<DapModels.StackFrameInfo> frames = new ArrayList<>();
        int arrayLength;

        @Override
        public void start() {
            calls.add("start");
        }

        @Override
        public void pause() {
            calls.add("pause");
        }

        @Override
        public void stepOver() {
            calls.add("stepOver");
        }

        @Override
        public void stepInto() {
            calls.add("stepInto");
        }

        @Override
        public void stepOut() {
            calls.add("stepOut");
        }

        @Override
        public void runToCursor() {
            calls.add("runToCursor");
        }

        @Override
        public void stop() {
            calls.add("stop");
        }

        @Override
        public void restart() {
            calls.add("restart");
        }

        @Override
        public void selectThread(int threadId) {
            calls.add("thread " + threadId);
        }

        @Override
        public void selectFrame(DapModels.StackFrameInfo frame) {
            frames.add(frame);
        }

        @Override
        public void loadChildren(int ref, Consumer<List<DapModels.VariableInfo>> cb) {
            calls.add("children " + ref);
            cb.accept(children.getOrDefault(ref, List.of()));
        }

        @Override
        public void loadChildrenPage(
                int ref, boolean indexed, int start, int count, Consumer<List<DapModels.VariableInfo>> cb) {
            calls.add("page " + ref + (indexed ? " indexed " + start + "+" + count : " named"));
            List<DapModels.VariableInfo> out = new ArrayList<>();
            if (indexed) {
                for (int i = start; i < Math.min(arrayLength, start + count); i++) {
                    out.add(new DapModels.VariableInfo("[" + i + "]", Integer.toString(i), "int", 0));
                }
            } else {
                out.add(new DapModels.VariableInfo("length", Integer.toString(arrayLength), "int", 0));
            }
            cb.accept(out);
        }

        @Override
        public void evaluate(String expression, int frameId, Consumer<ConsoleEvaluation> cb) {
            calls.add("evaluate " + expression + " @" + frameId);
            cb.accept(
                    expression.startsWith("null")
                            ? null
                            : expression.startsWith("boom")
                                    ? ConsoleEvaluation.failure(expression)
                                    : ConsoleEvaluation.value("val(" + expression + ")"));
        }

        @Override
        public void evaluateWatch(String expression, int frameId, Consumer<DapModels.EvalResult> cb) {
            calls.add("watch " + expression);
            cb.accept(
                    watchResults.getOrDefault(expression, new DapModels.EvalResult("w(" + expression + ")", 0, null)));
        }

        @Override
        public void setVariable(int parentRef, String name, String value, Consumer<String> cb) {
            calls.add("set " + parentRef + " " + name + "=" + value);
            cb.accept("<" + value + ">"); // what the adapter says the value now is
        }

        @Override
        public void setExpression(String expression, String value, int variableRef, int frameId, Consumer<String> cb) {
            calls.add("setExpression " + expression + "=" + value + " in " + variableRef + " @" + frameId);
            cb.accept("<" + value + ">");
        }

        @Override
        public void sendInput(String line) {
            calls.add("input " + line);
        }

        @Override
        public void endInput() {
            calls.add("endInput");
        }
    }

    private Adapter adapter;
    private DebugPanel panel;
    private final List<String> prompts = new ArrayList<>();
    private String promptAnswer;
    private int watchChanges;

    @BeforeEach
    void setUp() throws Exception {
        adapter = new Adapter();
        adapter.children.put(
                LOCALS,
                List.of(
                        new DapModels.VariableInfo("count", "3", "int", 0),
                        new DapModels.VariableInfo("name", "\"Ada\"", null, 0),
                        new DapModels.VariableInfo("items", "int[250]", "int[]", ARRAY, 1, 250)));
        adapter.arrayLength = 250;
        prompts.clear();
        watchChanges = 0;
        panel = FxTestSupport.callOnFx(() -> {
            DebugPanel p = new DebugPanel(adapter);
            p.setPrompt((title, label, initial, onAccept) -> {
                prompts.add(title + "|" + label + "|" + initial);
                onAccept.accept(promptAnswer);
            });
            p.setOnWatchesChanged(() -> watchChanges++);
            return p;
        });
    }

    // --- harness --------------------------------------------------------------------------------------

    private TreeView<DebugPanel.VarRow> tree() {
        return FxTestSupport.field(panel, "variables");
    }

    /** Suspends on a two-frame stack and shows the Locals scope, expanded. FX thread. */
    private void stopWithLocals() {
        panel.setState(DapManager.State.SUSPENDED);
        panel.setCallStack(List.of(
                new DapModels.StackFrameInfo(1, "work", Path.of("loop.py"), 2, 1),
                new DapModels.StackFrameInfo(2, "<module>", Path.of("loop.py"), 9, 1)));
        panel.setScopes(List.of(new DapModels.ScopeInfo("Locals", LOCALS, false)));
    }

    /** The row called {@code names…} from the top of the tree. FX thread. */
    private TreeItem<DebugPanel.VarRow> row(String... names) {
        TreeItem<DebugPanel.VarRow> item = tree().getRoot();
        for (String name : names) {
            item = item.getChildren().stream()
                    .filter(c -> c.getValue().name().equals(name))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("no row '" + name + "' in " + rowNames(tree().getRoot())));
        }
        return item;
    }

    private static List<String> rowNames(TreeItem<DebugPanel.VarRow> parent) {
        return parent.getChildren().stream()
                .map(c -> c.getValue().name()
                        + (c.getValue().value().isEmpty()
                                ? ""
                                : "=" + c.getValue().value()))
                .toList();
    }

    private List<String> watchRows() throws Exception {
        return FxTestSupport.callOnFx(
                () -> rowNames(tree().getRoot().getChildren().get(0)));
    }

    private void doubleClick(TreeItem<DebugPanel.VarRow> item) {
        tree().getSelectionModel().select(item);
        tree().fireEvent(click(MouseEvent.MOUSE_CLICKED, MouseButton.PRIMARY, 2));
    }

    private static MouseEvent click(EventType<MouseEvent> type, MouseButton button, int clicks) {
        return new MouseEvent(
                type, 5, 5, 5, 5, button, clicks, false, false, false, false, true, false, false, false, false, true,
                null);
    }

    /** The row menu's entries for the selected row, built the way showing it builds them. FX thread. */
    private List<MenuItem> menuFor(TreeItem<DebugPanel.VarRow> item) {
        tree().getSelectionModel().select(item);
        ContextMenu menu = tree().getContextMenu();
        menu.getOnShowing().handle(new WindowEvent(menu, WindowEvent.WINDOW_SHOWING));
        return List.copyOf(menu.getItems());
    }

    private static List<String> labels(List<MenuItem> items) {
        return items.stream().map(MenuItem::getText).toList();
    }

    // --- watches ----------------------------------------------------------------------------------------

    @Test
    void watchesAreListedWhileIdleAndEvaluatedOnceTheProgramStops() throws Exception {
        adapter.watchResults.put("broken(", DapModels.EvalResult.failure("Cannot evaluate: broken("));
        adapter.watchResults.put("items", new DapModels.EvalResult("int[250]", ARRAY, "int[]", 1, 250));
        FxTestSupport.runOnFx(() -> panel.setWatches(Arrays.asList("count * 2", null, "  ", "broken(", "items")));

        assertEquals(List.of("count * 2", "broken(", "items"), FxTestSupport.callOnFx(panel::getWatches));
        assertEquals(
                List.of("count * 2", "broken(", "items", tr("debugpanel.addWatch")),
                watchRows(),
                "no values while nothing is stopped");
        assertEquals(List.of(), adapter.calls);

        FxTestSupport.runOnFx(this::stopWithLocals);

        assertEquals(
                List.of(
                        "count * 2=w(count * 2)",
                        "broken(=Cannot evaluate: broken(",
                        "items=int[250]",
                        tr("debugpanel.addWatch")),
                watchRows());
        FxTestSupport.runOnFx(() -> {
            DebugPanel.VarRow failed = row(tr("debugpanel.watches"), "broken(").getValue();
            assertTrue(failed.failed(), "the adapter's message is not a value");
            DebugPanel.VarRow structured =
                    row(tr("debugpanel.watches"), "items").getValue();
            assertEquals(ARRAY, structured.ref(), "a structured result can be expanded");
            assertEquals("int[]", structured.type());
        });

        FxTestSupport.runOnFx(() -> panel.setWatches(null));
        assertEquals(List.of(tr("debugpanel.addWatch")), watchRows());
    }

    @Test
    void aWatchIsAddedEditedAndRemovedFromTheTree() throws Exception {
        FxTestSupport.runOnFx(() -> {
            stopWithLocals();
            promptAnswer = "  count * 2 ";
            doubleClick(row(tr("debugpanel.watches"), tr("debugpanel.addWatch")));
        });
        assertEquals(tr("debugpanel.addWatchTitle") + "|" + tr("debugpanel.watchExpr") + "|", prompts.get(0));
        assertEquals(List.of("count * 2"), FxTestSupport.callOnFx(panel::getWatches));
        assertEquals(List.of("count * 2=w(count * 2)", tr("debugpanel.addWatch")), watchRows());
        assertEquals(1, watchChanges, "the controller is told, so the watch is saved");

        FxTestSupport.runOnFx(() -> {
            promptAnswer = " ";
            doubleClick(row(tr("debugpanel.watches"), tr("debugpanel.addWatch")));
            promptAnswer = null;
            panel.addWatch(); // the palette command: the same prompt
        });
        assertEquals(1, watchChanges, "a blank or cancelled expression adds nothing");

        FxTestSupport.runOnFx(() -> {
            promptAnswer = "count * 3";
            doubleClick(row(tr("debugpanel.watches"), "count * 2"));
        });
        assertEquals(
                tr("debugpanel.editWatchTitle") + "|" + tr("debugpanel.watchExpr") + "|count * 2",
                prompts.get(prompts.size() - 1),
                "the edit starts from the expression as it is");
        assertEquals(List.of("count * 3"), FxTestSupport.callOnFx(panel::getWatches));
        assertEquals(2, watchChanges);

        FxTestSupport.runOnFx(() -> {
            promptAnswer = "  ";
            doubleClick(row(tr("debugpanel.watches"), "count * 3"));
        });
        assertEquals(List.of("count * 3"), FxTestSupport.callOnFx(panel::getWatches), "blanking it is not a removal");

        FxTestSupport.runOnFx(() -> {
            List<MenuItem> menu = menuFor(row(tr("debugpanel.watches"), "count * 3"));
            assertEquals(
                    Arrays.asList(
                            tr("debugpanel.editWatch"),
                            tr("debugpanel.removeWatch"),
                            tr("debugpanel.pauseWatch"),
                            tr("debugpanel.setValue"),
                            tr("debugpanel.copyValue"),
                            tr("debugpanel.copyName"),
                            tr("debugpanel.history.valueHistory"), // the stop is kept: its values can be followed
                            tr("debugpanel.showAs"),
                            null, // separator
                            tr("debugpanel.addWatch"),
                            tr("debugpanel.removeAllWatches"),
                            null,
                            tr("debugpanel.hexValues"),
                            tr("debugpanel.muteRenderers")),
                    labels(menu));
            menu.get(1).fire();
        });
        assertEquals(List.of(), FxTestSupport.callOnFx(panel::getWatches));
        assertEquals(3, watchChanges);
        assertEquals(List.of(tr("debugpanel.addWatch")), watchRows());
    }

    /** One watch removed asks nothing: Undo Last Removal puts it back in its place, paused as it was. */
    @Test
    void aRemovedWatchIsRecordedAndComesBackWhereItWasPausedAsItWas() throws Exception {
        List<String> said = new ArrayList<>();
        RemovalUndo undo = new RemovalUndo(said::add);
        boolean[] shown = {true};
        FxTestSupport.runOnFx(() -> {
            panel.setRemovalUndo(undo, () -> shown[0]);
            panel.setWatches(List.of("count", "name", "items"));
            panel.setWatchPaused("name", true);
            watchChanges = 0;
            // The Delete key on the watch's row.
            tree().getSelectionModel().select(row(tr("debugpanel.watches"), "name"));
            tree().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DELETE, false, false, false, false));
        });
        assertEquals(List.of("count", "items"), FxTestSupport.callOnFx(panel::getWatches));
        assertEquals(List.of(), FxTestSupport.callOnFx(panel::getPausedWatches));
        assertEquals(List.of("Watch “name” removed. Undo Last Removal takes this back."), said);

        FxTestSupport.runOnFx(undo::undoLast);
        assertEquals(List.of("count", "name", "items"), FxTestSupport.callOnFx(panel::getWatches), "its place");
        assertEquals(List.of("name"), FxTestSupport.callOnFx(panel::getPausedWatches), "and still paused");
        assertEquals("Watch “name” restored.", said.getLast());
        assertEquals(2, watchChanges, "the removal and the restore are both saved");

        // The row's menu, then the panel's session is closed: the window's watches are another panel's now.
        FxTestSupport.runOnFx(() -> menuFor(row(tr("debugpanel.watches"), "items")).stream()
                .filter(item -> tr("debugpanel.removeWatch").equals(item.getText()))
                .findFirst()
                .orElseThrow()
                .fire());
        assertEquals(List.of("count", "name"), FxTestSupport.callOnFx(panel::getWatches));
        shown[0] = false;
        FxTestSupport.runOnFx(undo::undoLast);
        assertEquals("This can no longer be undone: Watch “items” removed.", said.getLast());
        assertEquals(List.of("count", "name"), FxTestSupport.callOnFx(panel::getWatches), "nothing is written");
        assertEquals(3, watchChanges);
    }

    /** Remove All Watches asks first, naming how many go: the row, and its command through the same row. */
    @Test
    void removeAllWatchesAsksBeforeItEmptiesTheList() throws Exception {
        FxTestSupport.runOnFx(() -> panel.setWatches(List.of("count", "name", "items")));
        try (ConfirmAnswers questions = ConfirmAnswers.cancelling()) {
            FxTestSupport.runOnFx(() -> menuFor(row(tr("debugpanel.watches"), "name")).stream()
                    .filter(item -> tr("debugpanel.removeAllWatches").equals(item.getText()))
                    .findFirst()
                    .orElseThrow()
                    .fire());
            assertEquals(
                    List.of(new Confirm.Question(
                            "Remove All Watches", null, "Remove all 3 watches? This cannot be undone.", "Remove")),
                    questions.asked());
            assertEquals(
                    List.of("count", "name", "items"),
                    FxTestSupport.callOnFx(panel::getWatches),
                    "Cancel keeps every watch");
            assertEquals(0, watchChanges, "and nothing is saved");

            // The command runs the same row, so it asks the same question, once.
            FxTestSupport.runOnFx(() -> {
                tree().getSelectionModel().select(row(tr("debugpanel.watches"), "name"));
                assertTrue(panel.runMenuRow("debug.removeAllWatches"));
            });
            assertEquals(2, questions.asked().size());
            assertEquals(3, FxTestSupport.callOnFx(panel::getWatches).size());

            questions.answer(true);
            FxTestSupport.runOnFx(() -> {
                tree().getSelectionModel().select(row(tr("debugpanel.watches"), "name"));
                assertTrue(panel.runMenuRow("debug.removeAllWatches"));
            });
            assertEquals(3, questions.asked().size(), "asked once for the removal");
        }
        assertEquals(List.of(), FxTestSupport.callOnFx(panel::getWatches));
        assertEquals(1, watchChanges);
        assertEquals(List.of(tr("debugpanel.addWatch")), watchRows());
    }

    @Test
    void theRemoveAllWatchesQuestionNamesOneWatchAsOne() {
        assertEquals(
                "Remove the watch? This cannot be undone.",
                DebugPanel.removeAllWatchesQuestion(1).message());
        assertEquals(
                "Remove all 12 watches? This cannot be undone.",
                DebugPanel.removeAllWatchesQuestion(12).message());
        assertEquals(
                "Remove the label of the marked object? This cannot be undone.",
                DebugPanel.unmarkAllQuestion(1).message());
        assertEquals(
                new Confirm.Question(
                        "Unmark All Objects",
                        null,
                        "Remove the labels of all 4 marked objects? This cannot be undone.",
                        "Remove"),
                DebugPanel.unmarkAllQuestion(4));
    }

    @Test
    void theRowMenuOffersWhatFitsTheRowAndItsEntriesDoWhatDoubleClickDoes() throws Exception {
        FxTestSupport.runOnFx(() -> {
            panel.setWatches(List.of("count"));
            stopWithLocals();

            assertEquals(
                    Arrays.asList(
                            tr("debugpanel.addWatch"),
                            null,
                            tr("debugpanel.hexValues"),
                            tr("debugpanel.muteRenderers")),
                    labels(menuFor(row("Locals"))),
                    "a scope: only Add, the number format and Mute Type Renderers");
            List<MenuItem> onVariable = menuFor(row("Locals", "count"));
            assertEquals(
                    Arrays.asList(
                            tr("debugpanel.setValue"),
                            tr("debugpanel.copyValue"),
                            tr("debugpanel.copyName"),
                            tr("debugpanel.history.valueHistory"),
                            tr("debugpanel.copyExpression"),
                            tr("debugpanel.addToWatches", "count"),
                            tr("debugpanel.showAs"),
                            null, // separator
                            tr("debugpanel.addWatch"),
                            null,
                            tr("debugpanel.hexValues"),
                            tr("debugpanel.muteRenderers")),
                    labels(onVariable));

            promptAnswer = "7";
            onVariable.get(0).fire();
            assertEquals("<7>", row("Locals", "count").getValue().value());

            promptAnswer = "name.length()";
            onVariable.get(onVariable.size() - 4).fire(); // + Add watch…
            assertEquals(List.of("count", "name.length()"), panel.getWatches());

            promptAnswer = "count + 1";
            menuFor(row(tr("debugpanel.watches"), "count")).get(0).fire();
            assertEquals(List.of("count + 1", "name.length()"), panel.getWatches());

            tree().getSelectionModel().clearSelection();
            ContextMenu menu = tree().getContextMenu();
            menu.getOnShowing().handle(new WindowEvent(menu, WindowEvent.WINDOW_SHOWING));
            assertEquals(
                    Arrays.asList(
                            tr("debugpanel.addWatch"),
                            null,
                            tr("debugpanel.hexValues"),
                            tr("debugpanel.muteRenderers")),
                    labels(menu.getItems()),
                    "no row: still a way to add");
        });
    }

    @Test
    void withNoPromptToAskThroughNothingIsAddedOrSet() throws Exception {
        FxTestSupport.runOnFx(() -> {
            panel.setPrompt(null);
            panel.setWatches(List.of("count"));
            stopWithLocals();
            adapter.calls.clear();

            doubleClick(row(tr("debugpanel.watches"), tr("debugpanel.addWatch")));
            doubleClick(row(tr("debugpanel.watches"), "count"));
            doubleClick(row("Locals", "count"));
            panel.addWatch();
            panel.setSelectedValue();
        });

        assertEquals(List.of("count"), FxTestSupport.callOnFx(panel::getWatches));
        assertEquals(List.of(), adapter.calls);
        assertEquals(0, watchChanges);
    }

    // --- setting a value --------------------------------------------------------------------------------

    @Test
    void aWatchsValueIsSetThroughItsExpressionAndTheWatchesAreEvaluatedAgain() throws Exception {
        FxTestSupport.runOnFx(() -> {
            panel.setWatches(List.of("count", "count + 1"));
            stopWithLocals();
            adapter.calls.clear();
            promptAnswer = "41";
            tree().getSelectionModel().select(row(tr("debugpanel.watches"), "count"));
            panel.setSelectedValue();
        });
        assertEquals(tr("debugpanel.setValueTitle") + "|count|w(count)", prompts.getLast());
        assertTrue(
                adapter.calls.contains("setExpression count=41 in " + LOCALS + " @1"),
                "a watch naming a local: its scope goes too, for a debugger that can only set variables: "
                        + adapter.calls);
        assertTrue(adapter.calls.contains("watch count + 1"), "every watch evaluated again: " + adapter.calls);

        FxTestSupport.runOnFx(() -> {
            adapter.calls.clear();
            List<MenuItem> rows = menuFor(row(tr("debugpanel.watches"), "count + 1"));
            MenuItem set = rows.stream()
                    .filter(i -> tr("debugpanel.setValue").equals(i.getText()))
                    .findFirst()
                    .orElseThrow();
            promptAnswer = "5";
            set.fire();
        });
        assertTrue(adapter.calls.contains("setExpression count + 1=5 in 0 @1"), adapter.calls.toString());

        FxTestSupport.runOnFx(() -> {
            panel.setWatchPaused("count", true);
            assertTrue(
                    menuFor(row(tr("debugpanel.watches"), "count")).stream()
                            .noneMatch(i -> tr("debugpanel.setValue").equals(i.getText())),
                    "a paused watch has no value to set");
            panel.setState(DapManager.State.RUNNING);
            assertTrue(
                    menuFor(row(tr("debugpanel.watches"), "count + 1")).stream()
                            .noneMatch(i -> tr("debugpanel.setValue").equals(i.getText())),
                    "running: nothing to set");
        });
    }

    @Test
    void aLeafVariableIsSetByDoubleClickOrF2AndShowsWhatTheAdapterAnswered() throws Exception {
        FxTestSupport.runOnFx(() -> {
            panel.setWatches(List.of("count"));
            stopWithLocals();
            adapter.calls.clear();
            promptAnswer = "42";
            doubleClick(row("Locals", "count"));
        });
        assertEquals(tr("debugpanel.setValueTitle") + "|count|3", prompts.get(0));
        assertTrue(adapter.calls.contains("set " + LOCALS + " count=42"), adapter.calls.toString());
        FxTestSupport.runOnFx(() -> {
            assertEquals(
                    "<42>", row("Locals", "count").getValue().value(), "the adapter's rendering, not the typed text");
            assertEquals("int", row("Locals", "count").getValue().type());
        });
        assertTrue(adapter.calls.contains("watch count"), "a watch may depend on it: re-evaluated");

        FxTestSupport.runOnFx(() -> {
            adapter.calls.clear();
            promptAnswer = "\"Grace\"";
            tree().getSelectionModel().select(row("Locals", "name"));
            tree().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.F2, false, false, false, false));
            assertEquals("<\"Grace\">", row("Locals", "name").getValue().value());

            promptAnswer = null; // the prompt was cancelled
            adapter.calls.clear();
            panel.setSelectedValue();
            assertEquals(List.of(), adapter.calls, "a cancelled prompt sets nothing");

            prompts.clear();
            doubleClick(row("Locals", "items")); // an expandable row: double-click expands, it does not edit
            doubleClick(row("Locals"));
            tree().getSelectionModel().select(row("Locals"));
            tree().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.F2, false, false, false, false));
            tree().fireEvent(click(MouseEvent.MOUSE_CLICKED, MouseButton.PRIMARY, 1));
            assertEquals(List.of(), prompts);
        });
    }

    @Test
    void aVariablesRowShowsItsTypeWhenTheAdapterGaveOne() throws Exception {
        List<List<String>> rendered = FxTestSupport.callOnFx(() -> {
            stopWithLocals();
            List<List<String>> out = new ArrayList<>();
            for (String name : List.of("count", "name")) {
                TextFlow flow = (TextFlow) FxTestSupport.call(
                        panel,
                        "renderRow",
                        new Class<?>[] {DebugPanel.VarRow.class},
                        row("Locals", name).getValue());
                out.add(flow.getChildren().stream()
                        .map(n -> ((Text) n).getText())
                        .toList());
            }
            return out;
        });

        assertEquals(List.of("count", " = ", "3", "  int"), rendered.get(0));
        assertEquals(List.of("name", " = ", "\"Ada\""), rendered.get(1), "no type: nothing after the value");
    }

    // --- a large array is fetched a page at a time ------------------------------------------------------

    @Test
    void aLargeArrayShowsItsNamedChildrenAndOnePageWithAWayToTheNext() throws Exception {
        FxTestSupport.runOnFx(() -> {
            stopWithLocals();
            adapter.calls.clear();
            row("Locals", "items").setExpanded(true);
        });
        assertEquals(
                List.of("page " + ARRAY + " named", "page " + ARRAY + " indexed 0+100"),
                adapter.calls,
                "only the first hundred elements are asked for");

        FxTestSupport.runOnFx(() -> {
            List<TreeItem<DebugPanel.VarRow>> shown = row("Locals", "items").getChildren();
            assertEquals(102, shown.size(), "length, a hundred elements, and the row that offers more");
            assertEquals("length", shown.get(0).getValue().name());
            assertEquals("[99]", shown.get(100).getValue().name());
            TreeItem<DebugPanel.VarRow> more = shown.get(101);
            assertEquals(tr("debugpanel.showMore", 100, 150), more.getValue().name());

            tree().getSelectionModel().select(more);
            tree().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
        });
        assertEquals("page " + ARRAY + " indexed 100+100", adapter.calls.get(2));

        FxTestSupport.runOnFx(() -> {
            List<TreeItem<DebugPanel.VarRow>> shown = row("Locals", "items").getChildren();
            assertEquals(202, shown.size());
            assertEquals(
                    "[100]",
                    tree().getSelectionModel().getSelectedItem().getValue().name(),
                    "the selection stays where the row that was activated had been");
            doubleClick(shown.get(201)); // the last fifty, by double-click this time
        });
        assertEquals("page " + ARRAY + " indexed 200+50", adapter.calls.get(3));
        FxTestSupport.runOnFx(() -> {
            List<TreeItem<DebugPanel.VarRow>> shown = row("Locals", "items").getChildren();
            assertEquals(251, shown.size(), "everything is shown and nothing more is offered");
            assertEquals("[249]", shown.get(250).getValue().name());
        });
    }

    // --- stack, toolbar and the evaluate field ----------------------------------------------------------

    @Test
    void aClickOnTheFrameAlreadySelectedGoesBackToIt() throws Exception {
        ListView<DapModels.StackFrameInfo> stack = FxTestSupport.field(panel, "stack");
        FxTestSupport.runOnFx(() -> {
            stopWithLocals();
            assertEquals(1, adapter.frames.size(), "the stop itself selects the top frame");

            stack.fireEvent(click(MouseEvent.MOUSE_PRESSED, MouseButton.PRIMARY, 1));
            stack.fireEvent(click(MouseEvent.MOUSE_CLICKED, MouseButton.PRIMARY, 1));
            assertEquals(2, adapter.frames.size(), "its tab may have been closed: the click reopens it");
            assertEquals(1, adapter.frames.get(1).id());

            stack.fireEvent(click(MouseEvent.MOUSE_PRESSED, MouseButton.SECONDARY, 1));
            stack.fireEvent(click(MouseEvent.MOUSE_CLICKED, MouseButton.SECONDARY, 1));
            assertEquals(2, adapter.frames.size(), "a right click is not a request to go there");

            panel.setState(DapManager.State.RUNNING);
            stack.fireEvent(click(MouseEvent.MOUSE_PRESSED, MouseButton.PRIMARY, 1));
            stack.fireEvent(click(MouseEvent.MOUSE_CLICKED, MouseButton.PRIMARY, 1));
            assertEquals(2, adapter.frames.size(), "the program has moved on: that frame is no longer anywhere");
        });
    }

    @Test
    void whileABuildPreparesTheLaunchOnlyStopIsOffered() throws Exception {
        Button start = FxTestSupport.field(panel, "start");
        Button stop = FxTestSupport.field(panel, "stop");

        FxTestSupport.runOnFx(() -> {
            assertFalse(start.isDisabled());
            assertTrue(stop.isDisabled());

            panel.setPreparing(true);
            assertTrue(start.isDisabled(), "a second launch must not start a second build");
            assertFalse(stop.isDisabled(), "Stop cancels the build");

            panel.setPreparing(false);
            assertFalse(start.isDisabled());
            assertTrue(stop.isDisabled());
        });
    }

    @Test
    void theEvaluateFieldEvaluatesWhilePausedAndSaysOnceWhyItCannotWhileRunning() throws Exception {
        TextField eval = FxTestSupport.field(panel, "evalInput");
        CodeArea console = FxTestSupport.field(panel, "console");
        Runnable enter = () -> eval.fireEvent(new ActionEvent());

        FxTestSupport.runOnFx(() -> {
            stopWithLocals();
            adapter.calls.clear();
            eval.setText("count + 1");
            enter.run();
            eval.setText("  ");
            enter.run();
            eval.setText("nullResult");
            enter.run();
        });
        FxTestSupport.drainFx();
        assertEquals(List.of("evaluate count + 1 @1", "evaluate nullResult @1"), adapter.calls);
        assertEquals(
                "> count + 1\nval(count + 1)\n> nullResult\n\n",
                FxTestSupport.callOnFx(console::getText),
                "an expression with no result still gets its line");

        FxTestSupport.runOnFx(() -> {
            panel.clearConsole();
            panel.setState(DapManager.State.RUNNING);
            eval.setText("count");
            enter.run();
            enter.run();
            assertEquals("count", eval.getText(), "what was typed is kept for when the program pauses");
        });
        FxTestSupport.drainFx();
        assertEquals(tr("debugpanel.evalNeedsPause") + "\n", FxTestSupport.callOnFx(console::getText));
    }

    @Test
    void whenTheProgramReadsInputTheFieldSendsLinesAndControlDEndsIt() throws Exception {
        TextField eval = FxTestSupport.field(panel, "evalInput");
        KeyEvent ctrlD = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.D, false, true, false, false);

        FxTestSupport.runOnFx(() -> {
            panel.setState(DapManager.State.RUNNING);
            eval.fireEvent(ctrlD);
            assertEquals(List.of(), adapter.calls, "no program of ours is reading: Ctrl+D is only a key");

            panel.setProgramInput(true);
            assertEquals(tr("debugpanel.inputPrompt"), eval.getPromptText());
            eval.setText("Ada");
            eval.fireEvent(new ActionEvent());
            eval.setText("");
            eval.fireEvent(new ActionEvent());
            eval.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.D, true, true, false, false));
            eval.fireEvent(ctrlD);
        });

        assertEquals(List.of("input Ada", "input ", "endInput"), adapter.calls, "an empty line is a line too");
    }

    // --- review C ---------------------------------------------------------------------------------------

    /** Review C7: a value could not be copied, and Add Watch from a variable started from an empty prompt. */
    @Test
    void copyValueCopiesAStringWithoutQuotesAndAddToWatchesIsPrefilled() throws Exception {
        FxTestSupport.runOnFx(() -> {
            stopWithLocals();
            List<MenuItem> onName = menuFor(row("Locals", "name"));
            onName.stream()
                    .filter(m -> tr("debugpanel.copyValue").equals(m.getText()))
                    .findFirst()
                    .orElseThrow()
                    .fire();
            assertEquals("Ada", Clipboard.getSystemClipboard().getString());
            promptAnswer = null; // just look at what the prompt was opened with
            onName.stream()
                    .filter(m -> tr("debugpanel.addToWatches", "name").equals(m.getText()))
                    .findFirst()
                    .orElseThrow()
                    .fire();
            assertEquals(
                    tr("debugpanel.addWatchTitle") + "|" + tr("debugpanel.watchExpr") + "|name", prompts.getLast());
        });
    }

    /**
     * Review 2 C101: a real right-click on a Variables row (the control's own CONTEXT_MENU_REQUESTED path, mouse and
     * menu key) opens the row menu. It started empty, and ContextMenu.show() returns before ON_SHOWING then, so the
     * menu never opened — the tests above build it by calling the handler themselves.
     */
    @Test
    void aRealRightClickOnARowOpensItsMenu() throws Exception {
        Stage stage = FxTestSupport.callOnFx(() -> {
            Stage s = new Stage();
            s.setScene(new Scene(panel, 1100, 360));
            s.show();
            stopWithLocals();
            return s;
        });
        try {
            FxTestSupport.drainFx();
            for (boolean keyboard : List.of(false, true)) {
                FxTestSupport.runOnFx(() -> {
                    tree().getSelectionModel().select(row("Locals", "name"));
                    var b = tree().localToScreen(tree().getBoundsInLocal());
                    tree().fireEvent(new ContextMenuEvent(
                            ContextMenuEvent.CONTEXT_MENU_REQUESTED,
                            40,
                            40,
                            b.getMinX() + 40,
                            b.getMinY() + 40,
                            keyboard,
                            null));
                    ContextMenu menu = tree().getContextMenu();
                    assertTrue(menu.isShowing(), "the row menu opens (keyboard=" + keyboard + ")");
                    List<String> labels = labels(menu.getItems());
                    assertTrue(labels.contains(tr("debugpanel.copyValue")), labels.toString());
                    assertTrue(labels.contains(tr("debugpanel.addToWatches", "name")), labels.toString());
                    menu.hide();
                });
            }
        } finally {
            FxTestSupport.runOnFx(stage::close);
        }
    }

    /** Review C13: the exception row stays at the top of Variables when the scopes arrive after it. */
    @Test
    void theExceptionRowLeadsTheTreeUntilTheNextStop() throws Exception {
        FxTestSupport.runOnFx(() -> {
            panel.setWatches(List.of("count"));
            panel.setState(DapManager.State.SUSPENDED);
            panel.setStopReason("exception");
            panel.setExceptionInfo(new DapModels.ExceptionInfo("java.lang.IllegalStateException", "boom\nsecond line"));
            panel.setScopes(List.of(new DapModels.ScopeInfo("Locals", LOCALS, false)));
            TreeItem<DebugPanel.VarRow> first = tree().getRoot().getChildren().getFirst();
            assertEquals(DebugPanel.Kind.EXCEPTION, first.getValue().kind());
            assertEquals(
                    tr("debugpanel.exceptionRow", "java.lang.IllegalStateException"),
                    first.getValue().name());
            assertEquals(
                    List.of("boom", "second line"),
                    first.getChildren().stream().map(c -> c.getValue().name()).toList());
            assertEquals(
                    List.of("count=w(count)", tr("debugpanel.addWatch")),
                    rowNames(row(tr("debugpanel.watches"))),
                    "the watches are still where they were, below it");
            panel.setStopReason("breakpoint");
            panel.setScopes(List.of(new DapModels.ScopeInfo("Locals", LOCALS, false)));
            assertEquals(
                    DebugPanel.Kind.SCOPE,
                    tree().getRoot().getChildren().getFirst().getValue().kind());
        });
    }

    /** Review C15: the thread selector named JVM housekeeping threads and never said which one stopped. */
    @Test
    void theThreadListLeavesOutJvmThreadsAndMarksTheStoppedOne() throws Exception {
        FxTestSupport.runOnFx(() -> {
            panel.setState(DapManager.State.SUSPENDED);
            panel.setThreads(
                    List.of(
                            new DapModels.ThreadInfo(1, "Thread [main]"),
                            new DapModels.ThreadInfo(2, "Thread [Reference Handler]"),
                            new DapModels.ThreadInfo(3, "Thread [Signal Dispatcher]"),
                            new DapModels.ThreadInfo(9, "Thread [worker-1]")),
                    1);
            ComboBox<DapModels.ThreadInfo> threads = FxTestSupport.field(panel, "threads");
            assertEquals(
                    List.of(1, 9),
                    threads.getItems().stream().map(DapModels.ThreadInfo::id).toList());
            assertEquals(
                    tr("debugpanel.threadPaused", "main"),
                    threads.getConverter().toString(threads.getValue()));
            assertEquals(
                    "worker-1",
                    threads.getConverter().toString(threads.getItems().get(1)));
        });
    }

    private TextFlow render(DebugPanel.VarRow row) {
        return (TextFlow) FxTestSupport.call(panel, "renderRow", new Class<?>[] {DebugPanel.VarRow.class}, row);
    }

    private static String text(TextFlow flow) {
        StringBuilder sb = new StringBuilder();
        flow.getChildren().forEach(n -> sb.append(((Text) n).getText()));
        return sb.toString();
    }

    /** Review C17 / C19: a failed watch is one line; a watch with no value has no dangling " = ". */
    @Test
    void aFailedWatchIsOneLineAndAnIdleWatchHasNoEqualsSign() throws Exception {
        FxTestSupport.runOnFx(() -> {
            TextFlow failed = render(new DebugPanel.VarRow(
                    "nosuch + 1",
                    "Cannot evaluate because of\ncompilation error(s)",
                    "",
                    0,
                    0,
                    DebugPanel.Kind.WATCH,
                    0,
                    0,
                    true));
            assertEquals("nosuch + 1 = Cannot evaluate because of compilation error(s)", text(failed));
            assertEquals(Region.USE_PREF_SIZE, failed.getMinWidth(), "never wrapped into the row below");
            TextFlow idle = render(new DebugPanel.VarRow("names.size()", "", "", 0, 0, DebugPanel.Kind.WATCH));
            assertEquals("names.size()", text(idle));
        });
    }

    /** Review C19: after the program ended the state line said "Not debugging" and the outcome was gone. */
    @Test
    void theStateLineKeepsTheExitCodeUntilTheNextSession() throws Exception {
        FxTestSupport.runOnFx(() -> {
            Label state = FxTestSupport.field(panel, "status");
            panel.setState(DapManager.State.RUNNING);
            panel.setExitCode(1);
            panel.setState(DapManager.State.INACTIVE);
            assertEquals(tr("debugpanel.state.exited", 1), state.getText());
            ListView<?> stack = FxTestSupport.field(panel, "stack");
            assertEquals( // review 2 C110: how to go again, not how to set a first breakpoint
                    tr("debugpanel.endedHint"), ((Label) stack.getPlaceholder()).getText());
            panel.setState(DapManager.State.STARTING);
            assertEquals(tr("debugpanel.state.starting"), state.getText());
        });
    }

    /** Review C20: the evaluate field had no history, and its lines looked like the program's output. */
    @Test
    void theEvaluateFieldHasHistoryAndItsEchoAndErrorsAreStyled() throws Exception {
        FxTestSupport.runOnFx(() -> {
            stopWithLocals();
            TextField eval = FxTestSupport.field(panel, "evalInput");
            for (String expr : List.of("count", "boom")) {
                eval.setText(expr);
                eval.fireEvent(new ActionEvent());
            }
            eval.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.UP, false, false, false, false));
            assertEquals("boom", eval.getText());
            eval.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.UP, false, false, false, false));
            assertEquals("count", eval.getText());
            eval.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DOWN, false, false, false, false));
            assertEquals("boom", eval.getText());

            CodeArea console = FxTestSupport.field(panel, "console");
            FxTestSupport.call(FxTestSupport.field(panel, "appender"), "flush", new Class<?>[] {});
            String all = console.getText();
            int echo = all.indexOf("> count");
            int error = all.indexOf("error: boom");
            assertTrue(echo >= 0 && error >= 0, all);
            assertTrue(console.getStyleOfChar(echo + 1).contains("run-command"), "the echo is muted");
            assertTrue(console.getStyleOfChar(error + 1).contains("run-stderr"), "a failure is red");
            assertFalse(console.getStyleOfChar(all.indexOf("val(count)") + 1).contains("run-stderr"));
        });
    }

    /**
     * ADE debugger phase 3: while an ADE session debugs the folder, the window's empty call stack says so in place of
     * how to start (the window starts none there), and says how to start again once it ends.
     */
    @Test
    void theEmptyStackSaysWhileTheAdeDebugsTheFolder() throws Exception {
        java.util.concurrent.atomic.AtomicReference<@org.jspecify.annotations.Nullable String> ade =
                new java.util.concurrent.atomic.AtomicReference<>("test_shelf.py:2");
        FxTestSupport.runOnFx(() -> {
            panel.setChordLookup(id -> "debug.start".equals(id) ? "F5" : null);
            panel.setState(DapManager.State.INACTIVE);
            panel.setAdeSession(ade::get);
            ListView<?> stack = FxTestSupport.field(panel, "stack");
            assertEquals(tr("debugpanel.adeHint", "test_shelf.py:2"), ((Label) stack.getPlaceholder()).getText());
            ade.set(null);
            panel.refreshEmptyHint();
            assertEquals(tr("debugpanel.emptyHintChord", "F5"), ((Label) stack.getPlaceholder()).getText());
        });
    }

    /** Review C18 / C22: tooltips name the keymap chord; the empty stack says how to start. */
    @Test
    void tooltipsNameTheChordAndTheEmptyStackSaysHowToStart() throws Exception {
        FxTestSupport.runOnFx(() -> {
            panel.setChordLookup(id -> switch (id) {
                case "debug.stepOver" -> "F10";
                case "debug.start" -> "F5";
                default -> null;
            });
            panel.setState(DapManager.State.INACTIVE);
            Button stepOver = FxTestSupport.field(panel, "stepOver");
            assertEquals(
                    DebugPanelText.tooltip(tr("command.debug.stepOver"), "F10", "N", tr("debugpanel.inPanel")),
                    ControlNames.tipText(stepOver));
            assertEquals(
                    ControlNames.tipText(stepOver),
                    stepOver.getAccessibleText(),
                    "a screen reader says what the tooltip shows");
            ListView<?> stack = FxTestSupport.field(panel, "stack");
            assertEquals(tr("debugpanel.emptyHintChord", "F5"), ((Label) stack.getPlaceholder()).getText());
            Button start = FxTestSupport.field(panel, "start");
            assertTrue(ControlNames.tipText(start).startsWith(DebugPanelText.bareTitle(tr("command.debug.start"))));
            panel.setState(DapManager.State.SUSPENDED);
            assertTrue(
                    ControlNames.tipText(start).startsWith(DebugPanelText.bareTitle(tr("command.debug.continue"))),
                    "paused, the green button is Continue");
            assertEquals("", ((Label) stack.getPlaceholder()).getText());
        });
    }

    /** Review C21 / C9: a stack-trace line opens on one click; Tab leaves the console for the evaluate field. */
    @Test
    void oneClickOnAStackTraceLineOpensItAndTabLeavesTheConsole() throws Exception {
        List<StackTraceLinks.Link> opened = new ArrayList<>();
        Stage stage = FxTestSupport.callOnFx(() -> {
            panel.setOnLink(opened::add);
            panel.setState(DapManager.State.RUNNING);
            Stage s = new Stage();
            s.setScene(new Scene(panel, 1100, 360));
            s.show();
            panel.appendNotice("Exception in thread \"main\" java.lang.IllegalStateException: boom");
            panel.appendNotice("\tat Main.main(Main.java:22)");
            return s;
        });
        try {
            FxTestSupport.drainFx();
            FxTestSupport.runOnFx(() -> {
                CodeArea console = FxTestSupport.field(panel, "console");
                console.applyCss();
                console.layout();
                int at = console.getText().indexOf("Main.main") + 2;
                var b = console.getCharacterBoundsOnScreen(at, at + 1).orElseThrow();
                // A fired event's coordinates are taken as scene coordinates and re-localised to the target.
                var p = console.localToScene(console.screenToLocal(b.getMinX() + 1, b.getMinY() + b.getHeight() / 2));
                console.fireEvent(new MouseEvent(
                        MouseEvent.MOUSE_CLICKED,
                        p.getX(),
                        p.getY(),
                        b.getMinX(),
                        b.getMinY(),
                        MouseButton.PRIMARY,
                        1,
                        false,
                        false,
                        false,
                        false,
                        true,
                        false,
                        false,
                        true,
                        false,
                        true,
                        null));
                assertEquals(1, opened.size(), "one click opens the frame's line");
                assertEquals(22, opened.getFirst().line());
                assertTrue(console.getStyleOfChar(at).contains(DebugConsoleStyle.LINK), "drawn as a link");

                console.requestFocus();
                console.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.TAB, false, false, false, false));
                TextField eval = FxTestSupport.field(panel, "evalInput");
                assertTrue(eval.isFocused(), "Tab leaves the console for the evaluate field");
            });
        } finally {
            FxTestSupport.runOnFx(stage::close);
        }
    }
}
