package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import javafx.event.ActionEvent;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.dap.ConsoleEvaluation;
import com.editora.dap.DapManager;
import com.editora.dap.DapModels;
import com.editora.run.StackTraceLinks;
import org.fxmisc.richtext.CodeArea;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Structured output in the Debug console: an output event's value opens its fields in place (through js-debug's
 * argument wrappers), and they open in turn; a console evaluation's object opens the same way; a group indents its
 * lines and folds under its label, a collapsed one by itself when it ends; and an output event's source line is a
 * link after its text.
 */
@Tag("fx")
class DebugConsoleTreeFxTest {

    private static final Path FILE = Path.of("/work/web/app.js");

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static final class Adapter implements DebugPanel.Actions {
        final Map<Integer, List<DapModels.VariableInfo>> fields = new HashMap<>();
        final List<String> asked = new ArrayList<>();

        @Nullable
        ConsoleEvaluation evaluation;

        @Override
        public void start() {}

        @Override
        public void pause() {}

        @Override
        public void stepOver() {}

        @Override
        public void stepInto() {}

        @Override
        public void stepOut() {}

        @Override
        public void runToCursor() {}

        @Override
        public void stop() {}

        @Override
        public void restart() {}

        @Override
        public void selectThread(int threadId) {}

        @Override
        public void selectFrame(DapModels.StackFrameInfo frame) {}

        @Override
        public void loadChildren(int ref, Consumer<List<DapModels.VariableInfo>> cb) {
            cb.accept(List.of());
        }

        @Override
        public void consoleVariables(
                DapModels.@Nullable VariablesSource source,
                int ref,
                Consumer<@Nullable List<DapModels.VariableInfo>> cb) {
            asked.add((source == null ? "repl " : "output ") + ref);
            cb.accept(fields.get(ref));
        }

        @Override
        public void evaluate(String expression, int frameId, Consumer<ConsoleEvaluation> cb) {
            cb.accept(evaluation == null ? ConsoleEvaluation.value("") : evaluation);
        }

        @Override
        public void evaluateWatch(String expression, int frameId, Consumer<DapModels.EvalResult> cb) {}

        @Override
        public void setVariable(int parentRef, String name, String value, Consumer<String> cb) {}
    }

    private Adapter adapter;
    private DebugPanel panel;
    private final List<StackTraceLinks.Link> opened = new ArrayList<>();

    @BeforeEach
    void setUp() throws Exception {
        adapter = new Adapter();
        opened.clear();
        panel = FxTestSupport.callOnFx(() -> {
            DebugPanel p = new DebugPanel(adapter);
            p.setOnLink(opened::add);
            return p;
        });
    }

    private CodeArea console() {
        return FxTestSupport.field(panel, "console");
    }

    private DebugConsoleTree tree() {
        return FxTestSupport.field(panel, "consoleTree");
    }

    private List<String> lines() {
        String text = console().getText();
        List<String> out = new ArrayList<>(List.of(text.split("\n", -1)));
        if (!out.isEmpty() && out.getLast().isEmpty()) {
            out.removeLast();
        }
        return out;
    }

    /** Opens or closes the value or group on the line that reads {@code line}. */
    private void activate(String line) {
        int par = lines().indexOf(line);
        assertTrue(par >= 0, "no line '" + line + "' in " + lines());
        assertTrue(tree().activateLine(par), "nothing to open on '" + line + "'");
    }

    private static DapModels.OutputDetail at(int line) {
        return new DapModels.OutputDetail(0, null, FILE, line, null);
    }

    private static DapModels.OutputDetail group(DapModels.OutputGroup g, int line) {
        return new DapModels.OutputDetail(0, g, g == DapModels.OutputGroup.END ? null : FILE, line, null);
    }

    private static DapModels.VariableInfo field(String name, String value, int ref) {
        return new DapModels.VariableInfo(name, value, "", ref);
    }

    @Test
    void aLoggedObjectOpensItsFieldsThroughTheArgumentWrappers() throws Exception {
        adapter.fields.put(10, List.of(field("", "object {a: 1, nested: {…}}", 11)));
        adapter.fields.put(11, List.of(field("arg1", "{a: 1, nested: {…}}", 12)));
        adapter.fields.put(12, List.of(field("a", "1", 0), field("nested", "{b: 2}", 13)));
        adapter.fields.put(13, List.of(field("b", "2", 0)));
        FxTestSupport.runOnFx(() -> {
            panel.appendOutput(
                    "object {a: 1, nested: {…}}\n",
                    "stdout",
                    new DapModels.OutputDetail(10, null, FILE, 3, ref -> null));
            assertEquals(List.of("▸ object {a: 1, nested: {…}}  app.js:3"), lines());

            activate("▸ object {a: 1, nested: {…}}  app.js:3");
            assertEquals(List.of("output 10", "output 11", "output 12"), adapter.asked, "both wrappers passed");
            assertEquals(List.of("▾ object {a: 1, nested: {…}}  app.js:3", "    a: 1", "  ▸ nested: {b: 2}"), lines());

            activate("  ▸ nested: {b: 2}");
            assertEquals(
                    List.of("▾ object {a: 1, nested: {…}}  app.js:3", "    a: 1", "  ▾ nested: {b: 2}", "      b: 2"),
                    lines());

            activate("▾ object {a: 1, nested: {…}}  app.js:3");
            assertEquals(List.of("▸ object {a: 1, nested: {…}}  app.js:3"), lines(), "closed with its open field");
        });
    }

    @Test
    void anObjectEvaluatedInTheConsoleOpensInPlace() throws Exception {
        adapter.evaluation = ConsoleEvaluation.value("Point@12", 30);
        adapter.fields.put(30, List.of(field("x", "1", 0), field("y", "2", 0)));
        FxTestSupport.runOnFx(() -> {
            panel.setState(DapManager.State.SUSPENDED);
            TextField input = FxTestSupport.field(panel, "evalInput");
            input.setText("point");
            input.fireEvent(new ActionEvent());
            assertEquals(List.of("> point", "▸ Point@12"), lines());
            activate("▸ Point@12");
            assertEquals(List.of("repl 30"), adapter.asked, "read from the session evaluated in, not unwrapped");
            assertEquals(List.of("> point", "▾ Point@12", "    x: 1", "    y: 2"), lines());
        });
    }

    @Test
    void aValueTheAdapterForgotSaysSo() throws Exception {
        FxTestSupport.runOnFx(() -> {
            panel.appendOutput("Error: boom\n", "stderr", new DapModels.OutputDetail(40, null, null, 0, ref -> null));
            activate("▸ Error: boom");
            assertEquals(List.of("▾ Error: boom", "    " + tr("debugpanel.console.unavailable")), lines());
        });
    }

    @Test
    void groupsIndentTheirLinesAndFoldUnderTheirLabel() throws Exception {
        FxTestSupport.runOnFx(() -> {
            panel.appendOutput("Group A\n", "stdout", group(DapModels.OutputGroup.START, 4));
            panel.appendOutput("inside A\n", "stdout", at(5));
            panel.appendOutput("Group B\n", "stdout", group(DapModels.OutputGroup.START_COLLAPSED, 6));
            panel.appendOutput("inside B\n", "stdout", at(7));
            panel.appendOutput("raw\nwrite\n", "stdout");
            panel.appendOutput("", "stdout", group(DapModels.OutputGroup.END, 0));
            assertEquals(
                    List.of("▾ Group A  app.js:4", "  inside A  app.js:5", "  ▸ Group B  app.js:6"),
                    lines(),
                    "a collapsed group folds when it ends");
            panel.appendOutput("still A\n", "stdout");
            panel.appendOutput("", "stdout", group(DapModels.OutputGroup.END, 0));
            panel.appendOutput("after\n", "stdout");
            List<String> folded = List.of(
                    "▾ Group A  app.js:4", "  inside A  app.js:5", "  ▸ Group B  app.js:6", "  still A", "after");
            assertEquals(folded, lines());

            activate("  ▸ Group B  app.js:6");
            assertEquals(
                    List.of(
                            "▾ Group A  app.js:4",
                            "  inside A  app.js:5",
                            "  ▾ Group B  app.js:6",
                            "    inside B  app.js:7",
                            "    raw",
                            "    write",
                            "  still A",
                            "after"),
                    lines());

            activate("▾ Group A  app.js:4");
            assertEquals(List.of("▸ Group A  app.js:4", "after"), lines(), "the inner group's lines fold with it");
            activate("▸ Group A  app.js:4");
            assertEquals(8, lines().size(), "and come back as they were");
            assertEquals("    write", lines().get(5));
        });
    }

    @Test
    void aGroupStillOpenDoesNotFoldAndTheSessionsEndClosesIt() throws Exception {
        FxTestSupport.runOnFx(() -> {
            panel.appendOutput("loop\n", "stdout", group(DapModels.OutputGroup.START, 4));
            panel.appendOutput("tick\n", "stdout");
            activate("▾ loop  app.js:4");
            assertEquals(List.of("▾ loop  app.js:4", "  tick"), lines(), "its lines are still coming");
            panel.setState(DapManager.State.INACTIVE);
            panel.appendOutput("next session\n", "stdout");
            assertEquals("next session", lines().getLast(), "not indented under a group nobody closed");
        });
    }

    @Test
    void anOutputEventsSourceLineOpensOnAClickOrEnter() throws Exception {
        FxTestSupport.runOnFx(() -> {
            panel.appendOutput("plain line\n", "stdout", at(2));
            assertEquals(List.of("plain line  app.js:2"), lines());
            int link = console().getText().indexOf("app.js");
            assertTrue(tree().activate(link));
            assertEquals(1, opened.size());
            assertEquals(FILE.toString(), opened.getFirst().file());
            assertEquals(2, opened.getFirst().line());
            assertTrue(!tree().activate(0), "the text itself is no link");

            panel.appendOutput("Group\n", "stdout", group(DapModels.OutputGroup.START, 9));
            panel.appendOutput("", "stdout", group(DapModels.OutputGroup.END, 0));
            console().moveTo(1, 3);
            console().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
            assertEquals("▸ Group  app.js:9", lines().get(1), "Enter folds it");
        });
    }

    @Test
    void clearingTheConsoleForgetsItsGroups() throws Exception {
        FxTestSupport.runOnFx(() -> {
            panel.appendOutput("Group\n", "stdout", group(DapModels.OutputGroup.START, 9));
            panel.clearConsole();
            panel.appendOutput("fresh\n", "stdout");
            assertEquals(List.of("fresh"), lines());
        });
    }
}
