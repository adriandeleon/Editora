package com.editora.ui;

import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import java.util.function.IntFunction;
import java.util.stream.Collectors;

import javafx.animation.AnimationTimer;
import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.Tab;
import javafx.scene.control.TextField;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Paint;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.stage.Stage;

import com.editora.command.CommandRegistry;
import com.editora.config.Breakpoint;
import com.editora.dap.DapClient;
import com.editora.dap.DapManager;
import com.editora.dap.DapModels;
import com.editora.dap.DapTestSettings;
import com.editora.dap.FakeDebugAdapter;
import com.editora.editor.EditorBuffer;
import com.editora.editor.debug.BreakpointManager;
import com.editora.editor.debug.BreakpointManager.LiveState;
import org.eclipse.lsp4j.debug.BreakpointNotVerifiedReason;
import org.eclipse.lsp4j.debug.ExceptionInfoResponse;
import org.eclipse.lsp4j.debug.SetBreakpointsArguments;
import org.eclipse.lsp4j.debug.SourceBreakpoint;
import org.eclipse.lsp4j.debug.VariablesArguments;
import org.eclipse.lsp4j.debug.VariablesArgumentsFilter;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Debug panel and its editor surfaces in a real window, against a scripted adapter: what a stop, a step,
 * an expanded variable, a rejected value and a renamed file do to what the user sees and to what is stored.
 */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@org.junit.jupiter.api.extension.ExtendWith(OffFxInPlace.class)
class DebugUiFlowFxTest {

    private static final String UTIL =
            "def work(n):\n    x = n + 1\n    y = x * 2\n    return y\n\n\ndef go():\n    return work(0)\n";

    private FxWindowFixture fx;
    private DapManager manager;
    private DebugCoordinator debug;
    private DebugPanel panel;
    private int files;

    @BeforeAll
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        fx = FxWindowFixture.create();
        manager = FxTestSupport.field(fx.controller, "dapManager");
        debug = FxTestSupport.field(fx.controller, "debugCoordinator");
        panel = debug.panel();
        FxTestSupport.runOnFx(() -> {
            fx.shared.getSettings().setDebugSupport(true);
            fx.shared.getSettings().setPythonDebugEnabled(true);
            DapTestSettings.set(manager, "enabled", true);
            DapTestSettings.set(manager, "pythonEnabled", true);
            DapTestSettings.set(manager, "pythonAvailable", true);
            DapTestSettings.set(
                    manager,
                    "pythonCommand",
                    fx.configDir.resolve("no-such-python").toString());
            Stage stage = FxTestSupport.field(fx.controller, "stage");
            stage.setWidth(1300);
            stage.setHeight(850);
            debug.applyGating();
        });
    }

    @AfterEach
    void endSession() throws Exception {
        FxTestSupport.runOnFx(manager::stop);
        FxTestSupport.drainFx();
    }

    @AfterAll
    void tearDown() throws Exception {
        if (fx != null) {
            fx.dispose();
        }
    }

    // --- harness -----------------------------------------------------------------------------------

    private static void set(Object target, String name, Object value) {
        try {
            var f = target.getClass().getDeclaredField(name);
            f.setAccessible(true);
            f.set(target, value);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** A fresh file per test, so no test sees another's tab, breakpoints or stored state. */
    private Path file(String name, String text) throws Exception {
        Path dir = fx.configDir.resolve("case" + (++files));
        Files.createDirectories(dir);
        Path file = dir.resolve(name);
        Files.writeString(file, text);
        return file;
    }

    private EditorBuffer active() throws Exception {
        return FxTestSupport.callOnFx(
                () -> (EditorBuffer) FxTestSupport.call(fx.controller, "activeBuffer", new Class[] {}));
    }

    private EditorBuffer open(Path file) throws Exception {
        FxTestSupport.runOnFx(() -> FxTestSupport.call(
                FxTestSupport.field(fx.controller, "fileWorkflows"), "openPath", new Class[] {Path.class}, file));
        EditorBuffer b = EventuallyFx.valueOnFx("the file to open: " + file, Duration.ofSeconds(10), () -> {
            EditorBuffer a = (EditorBuffer) FxTestSupport.call(fx.controller, "activeBuffer", new Class[] {});
            return a != null && file.equals(a.getPath()) && !a.getContent().isEmpty() ? a : null;
        });
        FxTestSupport.runOnFx(debug::applyGating);
        return b;
    }

    /** Puts the window's own manager into a live session with {@code adapter}, as after a launch of {@code file}. */
    private FakeDebugAdapter.Session connect(FakeDebugAdapter adapter, Path file) throws Exception {
        long epoch =
                (Long) FxTestSupport.callOnFx(() -> FxTestSupport.call(manager, "beginSession", new Class<?>[] {}));
        DapClient client = new DapClient(
                (DapClient.Host) FxTestSupport.call(manager, "sessionHost", new Class<?>[] {long.class}, epoch));
        client.connect(adapter.port(), "python").get(10, TimeUnit.SECONDS);
        assertTrue((Boolean) FxTestSupport.call(
                manager, "publishClient", new Class<?>[] {long.class, DapClient.class}, epoch, client));
        FxTestSupport.runOnFx(() -> {
            set(manager, "debugFile", file);
            state(DapManager.State.RUNNING);
        });
        return adapter.awaitSession();
    }

    /** The manager reporting {@code state}, as its own start / end paths do. FX thread. */
    private void state(DapManager.State state) {
        FxTestSupport.call(manager, "setState", new Class<?>[] {DapManager.State.class}, state);
    }

    private void awaitState(DapManager.State wanted) throws Exception {
        await("the session never became " + wanted, () -> manager.state() == wanted);
    }

    /** Waits until {@code condition} holds on the FX thread. */
    private void await(String what, Callable<Boolean> condition) throws Exception {
        EventuallyFx.untilOnFx(what, Duration.ofSeconds(10), condition);
        FxTestSupport.drainFx();
    }

    private void stopAt(FakeDebugAdapter.Session session, Path file, int line1) throws Exception {
        session.framePath = file.toString();
        session.frameLine = line1;
        session.stop(7, "breakpoint");
        awaitState(DapManager.State.SUSPENDED);
    }

    private TreeView<DebugPanel.VarRow> tree() {
        return FxTestSupport.field(panel, "variables");
    }

    private ListView<DapModels.StackFrameInfo> stack() {
        return FxTestSupport.field(panel, "stack");
    }

    /** The row called {@code names…} from the top of the variables tree, or null. FX thread. */
    private TreeItem<DebugPanel.VarRow> row(String... names) {
        TreeItem<DebugPanel.VarRow> at = tree().getRoot();
        for (String name : names) {
            TreeItem<DebugPanel.VarRow> next = null;
            for (TreeItem<DebugPanel.VarRow> child : at.getChildren()) {
                if (child.getValue().name().equals(name)) {
                    next = child;
                    break;
                }
            }
            if (next == null) {
                return null;
            }
            at = next;
        }
        return at;
    }

    private TreeItem<DebugPanel.VarRow> awaitRow(String... names) throws Exception {
        await("no variables row " + List.of(names), () -> row(names) != null);
        return FxTestSupport.callOnFx(() -> row(names));
    }

    private String status() throws Exception {
        return FxTestSupport.callOnFx(() -> {
            Label echo = FxTestSupport.field(FxTestSupport.field(fx.controller, "statusBar"), "echo");
            return echo.getText();
        });
    }

    private List<String> statusLog() throws Exception {
        return FxTestSupport.callOnFx(() -> {
            MessageLog log = FxTestSupport.field(FxTestSupport.field(fx.controller, "statusBar"), "messageLog");
            return log.entries().stream().map(MessageLog.Entry::text).toList();
        });
    }

    private List<Tab> tabs() {
        EditorArea area = FxTestSupport.field(fx.controller, "editorArea");
        return area.tabs();
    }

    private void select(Path file) throws Exception {
        FxTestSupport.runOnFx(() -> {
            Tab tab = (Tab) FxTestSupport.call(fx.controller, "tabForPath", new Class[] {Path.class}, file);
            EditorArea area = FxTestSupport.field(fx.controller, "editorArea");
            area.select(tab);
        });
        FxTestSupport.drainFx();
    }

    private void close(Path file) throws Exception {
        FxTestSupport.runOnFx(() -> {
            Tab tab = (Tab) FxTestSupport.call(fx.controller, "tabForPath", new Class[] {Path.class}, file);
            FxTestSupport.call(fx.controller, "closeTab", new Class[] {Tab.class}, tab);
        });
        FxTestSupport.drainFx();
    }

    private boolean debugWindowOpen() {
        ToolWindowManager windows = FxTestSupport.field(fx.controller, "toolWindows");
        return windows.isOpen(FxTestSupport.<ToolWindow>field(fx.controller, "debugToolWindow"));
    }

    /** The 0-based lines carrying the execution-line highlight. */
    private List<Integer> execLines(EditorBuffer b) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            List<Integer> out = new ArrayList<>();
            var area = b.getArea();
            for (int i = 0; i < area.getParagraphs().size(); i++) {
                var style = area.getParagraph(i).getParagraphStyle();
                if (style != null && style.contains("exec-line")) {
                    out.add(i);
                }
            }
            return out;
        });
    }

    private Map<String, List<Breakpoint>> stored() {
        return FxTestSupport.<DebugCoordinator.Ops>field(debug, "ops").breakpointMap();
    }

    private List<Integer> storedLines(Path file) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            List<Breakpoint> list = stored().get(file.toString());
            return list == null ? null : list.stream().map(Breakpoint::line).toList();
        });
    }

    private String console() throws Exception {
        return FxTestSupport.callOnFx(
                () -> FxTestSupport.<CodeArea>field(panel, "console").getText());
    }

    // --- D2-1: large containers ----------------------------------------------------------------------

    /**
     * A {@code byte[65536]} in scope: expanding it asked the adapter for every element and added them to the
     * expanded tree item one by one, freezing the window. With the element count reported, only a page is
     * requested, and the next one only when asked for.
     */
    @Test
    void aLargeArrayIsRequestedAndShownAPageAtATime() throws Exception {
        Path util = file("util.py", UTIL);
        open(util);
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            FakeDebugAdapter.Session session = connect(adapter, util);
            assertEquals(Boolean.TRUE, session.initializeArgs.getSupportsVariablePaging());
            session.variables.put(
                    FakeDebugAdapter.Session.LOCALS,
                    List.of(session.array("buf", 60, 65_536), FakeDebugAdapter.Session.variable("x", "1", 0)));
            stopAt(session, util, 2);

            TreeItem<DebugPanel.VarRow> buf = awaitRow("Locals", "buf");
            FxTestSupport.runOnFx(() -> buf.setExpanded(true));
            await("the first page never arrived", () -> buf.getChildren().size() > 1);

            assertEquals(
                    DebugValues.PAGE_SIZE + 1,
                    FxTestSupport.callOnFx(() -> buf.getChildren().size()));
            VariablesArguments first = session.variableRequests.get(session.variableRequests.size() - 1);
            assertEquals(60, first.getVariablesReference());
            assertEquals(VariablesArgumentsFilter.INDEXED, first.getFilter());
            assertEquals(0, first.getStart());
            assertEquals(DebugValues.PAGE_SIZE, first.getCount());
            TreeItem<DebugPanel.VarRow> more =
                    FxTestSupport.callOnFx(() -> buf.getChildren().get(DebugValues.PAGE_SIZE));
            assertEquals(DebugPanel.Kind.MORE, more.getValue().kind());
            assertEquals(
                    tr("debugpanel.showMore", DebugValues.PAGE_SIZE, 65_536 - DebugValues.PAGE_SIZE),
                    more.getValue().name());

            // Enter on the "show more" row fetches the next page, and only that.
            FxTestSupport.runOnFx(() -> {
                tree().getSelectionModel().select(more);
                tree().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
            });
            await("the second page never arrived", () -> buf.getChildren().size() > DebugValues.PAGE_SIZE + 1);
            assertEquals(
                    2 * DebugValues.PAGE_SIZE + 1,
                    FxTestSupport.callOnFx(() -> buf.getChildren().size()));
            VariablesArguments second = session.variableRequests.get(session.variableRequests.size() - 1);
            assertEquals(DebugValues.PAGE_SIZE, second.getStart());
            assertEquals(DebugValues.PAGE_SIZE, second.getCount());
            assertEquals(
                    "[" + DebugValues.PAGE_SIZE + "]",
                    FxTestSupport.callOnFx(() -> buf.getChildren()
                            .get(DebugValues.PAGE_SIZE)
                            .getValue()
                            .name()));
        }
    }

    /**
     * A condition on the adapter's own exception filter, set while the session runs, reaches it at once as a
     * {@code filterOptions} entry of {@code setExceptionBreakpoints}; cleared, the filter goes plain again.
     */
    @Test
    void anExceptionFilterConditionIsSentAsFilterOptions() throws Exception {
        Path util = file("util.py", UTIL);
        open(util);
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            org.eclipse.lsp4j.debug.ExceptionBreakpointsFilter all =
                    new org.eclipse.lsp4j.debug.ExceptionBreakpointsFilter();
            all.setFilter("all");
            all.setLabel("Caught Exceptions");
            all.setSupportsCondition(true);
            adapter.exceptionFilters = new org.eclipse.lsp4j.debug.ExceptionBreakpointsFilter[] {all};
            FakeDebugAdapter.Session session = connect(adapter, util);
            String language = FxTestSupport.callOnFx(manager::sessionLanguage);
            FxTestSupport.runOnFx(() -> {
                manager.setExceptionFilters(language, List.of("all"));
                manager.setExceptionCondition(language, "all", "error.name == 'TypeError'");
            });
            await(
                    "sent with the condition",
                    () -> !session.exceptionBreakpoints.isEmpty()
                            && session.exceptionBreakpoints.getLast().getFilterOptions() != null
                            && "error.name == 'TypeError'"
                                    .equals(session.exceptionBreakpoints
                                            .getLast()
                                            .getFilterOptions()[0]
                                            .getCondition()));
            assertEquals(0, session.exceptionBreakpoints.getLast().getFilters().length);

            FxTestSupport.runOnFx(() -> manager.setExceptionCondition(language, "all", ""));
            await(
                    "plain again",
                    () -> session.exceptionBreakpoints.getLast().getFilterOptions() == null
                            && List.of("all")
                                    .equals(List.of(session.exceptionBreakpoints
                                            .getLast()
                                            .getFilters())));
        }
    }

    /**
     * An output event's value, group and source line reach the console: the value opens with the fields the
     * session that sent it answers, the group indents what it holds, and the line is a link after the text.
     */
    @Test
    void structuredOutputOpensInTheConsole() throws Exception {
        Path util = file("util.py", UTIL);
        open(util);
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            FakeDebugAdapter.Session session = connect(adapter, util);
            session.variables.put(
                    50,
                    List.of(
                            FakeDebugAdapter.Session.variable("a", "1", 0),
                            FakeDebugAdapter.Session.variable("b", "[2]", 51)));
            session.output("Batch\n", "stdout", 0, org.eclipse.lsp4j.debug.OutputEventArgumentsGroup.START, util, 2);
            session.output("obj {a: 1, b: [2]}\n", "stdout", 50, null, util, 3);
            session.output("", "stdout", 0, org.eclipse.lsp4j.debug.OutputEventArgumentsGroup.END, null, 0);
            session.output("done\n", "stdout");
            session.awaitDelivered();
            await("the structure shown", () -> console().contains("done"));
            assertTrue(console().contains("▾ Batch  util.py:2\n  ▸ obj {a: 1, b: [2]}  util.py:3\ndone"), console());

            FxTestSupport.runOnFx(() -> {
                DebugConsoleTree tree = FxTestSupport.field(panel, "consoleTree");
                CodeArea area = FxTestSupport.field(panel, "console");
                int line = List.of(area.getText().split("\n")).indexOf("  ▸ obj {a: 1, b: [2]}  util.py:3");
                assertTrue(tree.activateLine(line));
            });
            await("its fields from the session", () -> console().contains("      a: 1\n    ▸ b: [2]"));
            assertEquals(50, session.variableRequests.getLast().getVariablesReference());
        }
    }

    /**
     * The adapter's {@code invalidated} event: the variables shown are asked for again and their new value shown; its
     * progress events are said on the status line while they last. Both are declared at {@code initialize}.
     */
    @Test
    void anInvalidatedEventRefreshesTheValuesAndProgressIsSaid() throws Exception {
        Path util = file("util.py", UTIL);
        open(util);
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            FakeDebugAdapter.Session session = connect(adapter, util);
            assertEquals(Boolean.TRUE, session.initializeArgs.getSupportsInvalidatedEvent());
            assertEquals(Boolean.TRUE, session.initializeArgs.getSupportsProgressReporting());
            assertEquals(Boolean.TRUE, session.initializeArgs.getSupportsMemoryEvent());
            session.variables.put(
                    FakeDebugAdapter.Session.LOCALS, List.of(FakeDebugAdapter.Session.variable("x", "1", 0)));
            stopAt(session, util, 2);
            TreeItem<DebugPanel.VarRow> x = awaitRow("Locals", "x");
            assertEquals("1", FxTestSupport.callOnFx(() -> x.getValue().value()));

            session.variables.put(
                    FakeDebugAdapter.Session.LOCALS, List.of(FakeDebugAdapter.Session.variable("x", "2", 0)));
            session.invalidated("variables");
            await(
                    "the new value",
                    () -> row("Locals", "x") != null
                            && "2".equals(row("Locals", "x").getValue().value()));

            // No areas named is all of them: the stack is asked for again too.
            long stacks = session.requests.stream().filter("stackTrace"::equals).count();
            session.invalidated();
            await(
                    "the stack again",
                    () -> session.requests.stream().filter("stackTrace"::equals).count() > stacks);

            session.progressStart("p1", "Loading symbols", 40.0);
            await("said", () -> "Loading symbols (40%)".equals(status()));
            session.progressEnd("p1");
            session.awaitDelivered();
        }
    }

    /**
     * An adapter that reports no counts, or ignores {@code start}/{@code count}, sends every element. The tree
     * still takes a page of them, not 60,000 rows.
     */
    @Test
    void anAdapterThatSendsEverythingStillFillsTheTreeAPageAtATime() throws Exception {
        Path util = file("util.py", UTIL);
        open(util);
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            FakeDebugAdapter.Session session = connect(adapter, util);
            session.pagingHonoured = false;
            session.arrays.put(61, 60_000); // no count reported for this one
            session.variables.put(
                    FakeDebugAdapter.Session.LOCALS,
                    List.of(FakeDebugAdapter.Session.variable("items", "list", 61), session.array("buf", 62, 30_000)));
            stopAt(session, util, 2);

            for (String name : List.of("items", "buf")) {
                TreeItem<DebugPanel.VarRow> item = awaitRow("Locals", name);
                FxTestSupport.runOnFx(() -> item.setExpanded(true));
                await(name + " never loaded", () -> !item.getChildren().isEmpty());
                assertEquals(
                        DebugValues.PAGE_SIZE + 1,
                        FxTestSupport.callOnFx(() -> item.getChildren().size()),
                        name);
                TreeItem<DebugPanel.VarRow> more =
                        FxTestSupport.callOnFx(() -> item.getChildren().get(DebugValues.PAGE_SIZE));
                FxTestSupport.runOnFx(() -> {
                    tree().getSelectionModel().select(more);
                    tree().fireEvent(new KeyEvent(
                            KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
                });
                await(name + ": no second page", () -> item.getChildren().size() == 2 * DebugValues.PAGE_SIZE + 1);
            }
        }
    }

    // --- D2-2 / D2-17: frames without source, and the reveal's status echo ----------------------------

    /**
     * Pausing a thread that sits in JDK code: java-debug names the top frame's source as a {@code jdt:} URI.
     * Opening it flashed a tab open and closed and reported "Failed to open" as an error on every such stop.
     */
    @Test
    void aStopInAFrameWithoutSourceShowsTheNearestFrameThatHasOne() throws Exception {
        Path util = file("util.py", UTIL);
        EditorBuffer b = open(util);
        String jdt =
                "jdt://contents/java.base/java.lang/Thread.java?=demo/%5C/usr%5C/lib%5C/jvm%3Cjava.lang(Thread.class";
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            FakeDebugAdapter.Session session = connect(adapter, util);
            session.frames = List.of(
                    FakeDebugAdapter.Session.frame(1, "Thread.join", jdt, 509),
                    FakeDebugAdapter.Session.frame(2, "work", util.toString(), 3));
            List<Integer> tabCounts = new ArrayList<>();
            int before = FxTestSupport.callOnFx(() -> tabs().size());
            AnimationTimer watch = new AnimationTimer() {
                @Override
                public void handle(long now) {
                    tabCounts.add(tabs().size()); // every pulse: a tab that flashes open is seen
                }
            };
            FxTestSupport.runOnFx(watch::start);
            session.stop(7, "pause");
            awaitState(DapManager.State.SUSPENDED);
            await(
                    "the frame with source was not selected",
                    () -> stack().getSelectionModel().getSelectedIndex() == 1);
            await("no execution line", () -> !execLines(b).isEmpty());
            assertEquals(List.of(2), execLines(b));
            // A jdt:// frame is library code jdtls can show, not "no source".
            assertEquals(tr("status.debug.stoppedInLibrary", "Thread.join"), status());

            // The frame itself stays selectable: its variables load, nothing is opened, nothing fails.
            int scopes = Collections.frequency(session.requests, "scopes");
            FxTestSupport.runOnFx(() -> stack().getSelectionModel().select(0));
            await(
                    "the source-less frame's variables were not requested",
                    () -> Collections.frequency(session.requests, "scopes") > scopes);
            // B5: a jdt:// frame asks jdtls for the class's source; with none to give (no jdtls here) it says so
            assertEquals(tr("status.lsp.libraryUnavailable"), status());
            assertEquals(List.of(), execLines(b), "the line of another frame is not where this one is");
            int seen = FxTestSupport.callOnFx(tabCounts::size);
            await("a dozen more frames watched", () -> tabCounts.size() >= seen + 12);
            FxTestSupport.runOnFx(watch::stop);
            assertEquals(List.of(before), tabCounts.stream().distinct().toList(), "no tab may flash open");
            assertFalse(
                    statusLog().stream().anyMatch(m -> m.contains("jdt:")),
                    "nothing about the URI is reported: " + statusLog());
            assertFalse(
                    statusLog().contains(tr("status.alreadyOpen", "util.py")),
                    statusLog().toString());
        }
    }

    // --- D2-3 / D2-15: adapter errors -----------------------------------------------------------------

    /** A value the adapter refuses was written into the row as if it had been set, and nothing was reported. */
    @Test
    void aRejectedSetValueLeavesTheRowAndReportsTheAdaptersMessage() throws Exception {
        Path util = file("util.py", UTIL);
        open(util);
        OverlayInput.Prompt original = FxTestSupport.field(panel, "prompt");
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            FakeDebugAdapter.Session session = connect(adapter, util);
            session.variables.put(
                    FakeDebugAdapter.Session.LOCALS, List.of(FakeDebugAdapter.Session.variable("x", "1", 0)));
            stopAt(session, util, 2);
            TreeItem<DebugPanel.VarRow> x = awaitRow("Locals", "x");
            String[] typed = {"not an int"};
            FxTestSupport.runOnFx(() -> panel.setPrompt((title, label, initial, accept) -> accept.accept(typed[0])));

            session.setVariableFailure = "Failed to set variable: incompatible types";
            FxTestSupport.runOnFx(() -> {
                tree().getSelectionModel().select(x);
                panel.setSelectedValue();
            });
            session.awaitRequest("setVariable");
            await("the refusal was not reported", () -> status().contains("incompatible types"));
            assertEquals(tr("status.debug.error", "Failed to set variable: incompatible types"), status());
            assertEquals("1", FxTestSupport.callOnFx(() -> x.getValue().value()), "the debuggee still has 1");

            session.setVariableFailure = null;
            typed[0] = "5";
            FxTestSupport.runOnFx(() -> {
                tree().getSelectionModel().select(x);
                panel.setSelectedValue();
            });
            await("an accepted value must show", () -> "5".equals(x.getValue().value()));

            // The same unwrapping for a failed evaluation: the adapter's words, not the Java exception class.
            TextField eval = FxTestSupport.field(panel, "evalInput");
            FxTestSupport.runOnFx(() -> {
                eval.setText("bad + 1");
                eval.fireEvent(new ActionEvent());
            });
            await("the evaluation error never arrived", () -> console().contains("Cannot evaluate"));
            assertTrue(console().contains("error: Cannot evaluate: bad + 1\n"), console());
            assertFalse(console().contains("Exception"), console());
        } finally {
            FxTestSupport.runOnFx(() -> panel.setPrompt(original));
        }
    }

    // --- D2-4: breakpoints follow a renamed / re-saved file -------------------------------------------

    @Test
    void breakpointsFollowARenameAndASaveAs() throws Exception {
        Path a = file("a.py", UTIL);
        Path c = a.resolveSibling("c.py");
        Path d = a.resolveSibling("d.py");
        EditorBuffer b = open(a);
        FxTestSupport.runOnFx(() -> {
            b.toggleBreakpoint(1);
            b.toggleBreakpoint(3);
        });
        assertEquals(List.of(1, 3), storedLines(a));

        FxTestSupport.runOnFx(() -> FxTestSupport.call(
                fx.controller, "renameFileTo", new Class[] {EditorBuffer.class, Path.class, Path.class}, b, a, c));
        FxTestSupport.drainFx();
        assertEquals(c, FxTestSupport.callOnFx(b::getPath));
        assertEquals(List.of(1, 3), storedLines(c), "the renamed file keeps its breakpoints");
        assertNull(storedLines(a), "and the path that no longer exists is not armed in later sessions");

        FxTestSupport.runOnFx(() -> FxTestSupport.call(
                FxTestSupport.field(fx.controller, "fileWorkflows"),
                "applySaveAsTarget",
                new Class[] {EditorBuffer.class, Path.class},
                b,
                d));
        // The buffer was never dirty and the file is on disk before the save is acknowledged: until the
        // coordinator has settled the request, closing the tab asks "Save changes?" and nobody answers.
        FileWorkflowCoordinator workflows = FxTestSupport.field(fx.controller, "fileWorkflows");
        await(
                "Save As never finished",
                () -> Files.exists(d) && d.equals(b.getPath()) && !b.isDirty() && !workflows.hasPendingSave(b));
        assertEquals(List.of(1, 3), storedLines(d), "the copy has them");
        assertEquals(List.of(1, 3), storedLines(c), "and the original, still on disk, keeps its own");

        // They are there for the next open of the file, which is what was lost.
        close(d);
        EditorBuffer reopened = open(d);
        assertEquals(
                List.of(1, 3),
                FxTestSupport.callOnFx(
                        () -> List.copyOf(reopened.getBreakpointManager().lines())));
    }

    // --- D2-5 / D3-14: the panel at the default tool-window height --------------------------------------

    /** Stacked on top of each other, the three areas left the call-stack list 0 px at the default height. */
    @Test
    void theCallStackHasRowsAtTheDefaultToolWindowHeight() throws Exception {
        Path util = file("util.py", UTIL);
        open(util);
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            FakeDebugAdapter.Session session = connect(adapter, util);
            session.frames = List.of(
                    FakeDebugAdapter.Session.frame(1, "work", util.toString(), 3),
                    FakeDebugAdapter.Session.frame(2, "go", util.toString(), 8),
                    FakeDebugAdapter.Session.frame(3, "<module>", util.toString(), 8));
            FxTestSupport.runOnFx(() -> state(DapManager.State.STARTING)); // opens the Debug window, as a launch does
            FxTestSupport.runOnFx(() -> state(DapManager.State.RUNNING));
            session.stop(7, "breakpoint");
            awaitState(DapManager.State.SUSPENDED);
            await("the stack never filled", () -> stack().getItems().size() == 3);
            assertTrue(FxTestSupport.callOnFx(this::debugWindowOpen));
            FxTestSupport.runOnFx(() -> {
                Stage stage = FxTestSupport.field(fx.controller, "stage");
                stage.getScene().getRoot().applyCss();
                stage.getScene().getRoot().layout();
            });
            FxTestSupport.drainFx();
            double listHeight = FxTestSupport.callOnFx(() -> stack().getHeight());
            double rowHeight = FxTestSupport.callOnFx(() -> stack().lookupAll(".list-cell").stream()
                    .filter(Node::isVisible)
                    .mapToDouble(n -> n.getBoundsInLocal().getHeight())
                    .max()
                    .orElse(0));
            double panelHeight = FxTestSupport.callOnFx(panel::getHeight);
            assertTrue(panelHeight < 260, "this is about the default strip, not a tall window: " + panelHeight);
            assertTrue(rowHeight > 0 && rowHeight <= 24, "frame rows are dense: " + rowHeight);
            assertTrue(listHeight >= 3 * rowHeight, "all three frames fit: list " + listHeight + ", row " + rowHeight);
            assertTrue(FxTestSupport.callOnFx(() -> tree().getHeight()) >= 60);
            assertTrue(FxTestSupport.callOnFx(() ->
                            FxTestSupport.<CodeArea>field(panel, "console").getHeight())
                    >= 40);
        }
    }

    // --- D2-6 / D2-18: the window and Stop while a session starts or ends ---------------------------------

    @Test
    void theDebugWindowSurvivesATabSwitchWhileASessionStartsAndWhenItEnds() throws Exception {
        Path code = file("a.py", UTIL);
        Path notes = file("notes.txt", "one\ntwo\n");
        open(notes);
        open(code);
        FxTestSupport.runOnFx(() -> state(DapManager.State.STARTING)); // jdtls resolving / building / connecting
        assertTrue(FxTestSupport.callOnFx(this::debugWindowOpen));
        assertFalse(FxTestSupport.callOnFx(manager::isActive), "there is no adapter connection yet");
        assertTrue(FxTestSupport.callOnFx(debug::sessionLive), "but there is a session to stop");
        Chrome.PaletteContext context = FxTestSupport.callOnFx(
                () -> (Chrome.PaletteContext) FxTestSupport.call(fx.controller, "paletteContext", new Class[] {}));
        assertTrue(context.debugActive(), "Stop / Restart are offered in the menu and palette while starting");

        select(notes);
        assertTrue(FxTestSupport.callOnFx(this::debugWindowOpen), "a peek at a text file must not close it");
        select(code);
        select(notes);
        FxTestSupport.runOnFx(() -> state(DapManager.State.INACTIVE)); // the program ended, or crashed
        FxTestSupport.drainFx();
        assertTrue(FxTestSupport.callOnFx(this::debugWindowOpen), "its last output stays on screen");
    }

    // --- D2-7: the variables tree across a step ---------------------------------------------------------

    @Test
    void expandedVariablesAndTheSelectionSurviveAStep() throws Exception {
        Path util = file("util.py", UTIL);
        open(util);
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            FakeDebugAdapter.Session session = connect(adapter, util);
            session.variables.put(
                    FakeDebugAdapter.Session.LOCALS,
                    List.of(
                            FakeDebugAdapter.Session.variable("n", "0", 0),
                            FakeDebugAdapter.Session.variable("obj", "<Foo>", 5)));
            session.variables.put(
                    5,
                    List.of(
                            FakeDebugAdapter.Session.variable("a", "1", 0),
                            FakeDebugAdapter.Session.variable("inner", "<Bar>", 6)));
            session.variables.put(6, List.of(FakeDebugAdapter.Session.variable("z", "9", 0)));
            stopAt(session, util, 2);
            TreeItem<DebugPanel.VarRow> obj = awaitRow("Locals", "obj");
            FxTestSupport.runOnFx(() -> obj.setExpanded(true));
            TreeItem<DebugPanel.VarRow> inner = awaitRow("Locals", "obj", "inner");
            FxTestSupport.runOnFx(() -> {
                inner.setExpanded(true);
                tree().getSelectionModel().select(inner);
            });
            awaitRow("Locals", "obj", "inner", "z");

            TreeItem<DebugPanel.VarRow> oldRoot = FxTestSupport.callOnFx(() -> tree().getRoot());
            FxTestSupport.runOnFx(manager::stepOver);
            session.awaitRequest("next");
            stopAt(session, util, 3);
            await("the tree was not rebuilt for the new stop", () -> tree().getRoot() != oldRoot);

            TreeItem<DebugPanel.VarRow> z = awaitRow("Locals", "obj", "inner", "z");
            assertNotEquals(inner, z.getParent(), "the tree was rebuilt for the new stop");
            await(
                    "the selection did not come back",
                    () -> tree().getSelectionModel().getSelectedItem() != null);
            assertEquals(
                    "inner",
                    FxTestSupport.callOnFx(() -> tree().getSelectionModel()
                            .getSelectedItem()
                            .getValue()
                            .name()));
        }
    }

    // --- D2-8: the previous stop's frames while the program runs ------------------------------------------

    @Test
    void aStaleFrameClickedWhileRunningPaintsNoExecutionLine() throws Exception {
        Path util = file("util.py", UTIL);
        EditorBuffer b = open(util);
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            FakeDebugAdapter.Session session = connect(adapter, util);
            session.frames = List.of(
                    FakeDebugAdapter.Session.frame(1, "work", util.toString(), 3),
                    FakeDebugAdapter.Session.frame(2, "go", util.toString(), 8));
            session.variables.put(
                    FakeDebugAdapter.Session.LOCALS, List.of(FakeDebugAdapter.Session.variable("obj", "<Foo>", 5)));
            session.stop(7, "breakpoint");
            awaitState(DapManager.State.SUSPENDED);
            await("no execution line", () -> execLines(b).equals(List.of(2)));
            TreeItem<DebugPanel.VarRow> obj = awaitRow("Locals", "obj");

            FxTestSupport.runOnFx(manager::resume);
            awaitState(DapManager.State.RUNNING);
            assertEquals(List.of(), execLines(b));
            int scopes = Collections.frequency(session.requests, "scopes");
            int variables = session.variableRequests.size();
            FxTestSupport.runOnFx(() -> {
                stack().getSelectionModel().select(1);
                obj.setExpanded(true);
            });
            FxTestSupport.drainFx();
            // The adapter answers its ping after reading all the client sent before: a scopes or variables
            // request the click made has been heard by now.
            session.awaitDelivered();
            FxTestSupport.drainFx();
            assertEquals(List.of(), execLines(b), "a running program is not 'here'");
            assertEquals(scopes, Collections.frequency(session.requests, "scopes"));
            assertEquals(variables, session.variableRequests.size(), "a dead reference is not asked for");
        }
    }

    // --- D2-10 / D2-11 / D2-12 / D2-19: breakpoint bookkeeping ---------------------------------------------

    /** The debounce remembered one buffer: of two files shifted within 300 ms, only the last was written. */
    @Test
    void lineShiftsInTwoFilesAreBothPersistedAndATogglePersistsAtOnce() throws Exception {
        Path a = file("a.py", UTIL);
        Path other = file("b.py", UTIL);
        EditorBuffer ab = open(a);
        EditorBuffer bb = open(other);
        FxTestSupport.runOnFx(() -> {
            ab.toggleBreakpoint(1);
            bb.toggleBreakpoint(2);
            assertEquals(
                    List.of(1),
                    stored().get(a.toString()).stream().map(Breakpoint::line).toList());
            assertEquals(
                    List.of(2),
                    stored().get(other.toString()).stream()
                            .map(Breakpoint::line)
                            .toList());
            ab.getArea().insertText(0, "# header\n"); // one pulse: both files' breakpoints move down a line
            bb.getArea().insertText(0, "# header\n");
        });
        await("b.py's shifted breakpoint was not written", () -> List.of(3).equals(storedLines(other)));
        assertEquals(List.of(2), storedLines(a), "the first file's change must not be dropped for the second's");
    }

    @Test
    void editBreakpointOnABareLineLeavesNothingBehindWhenCancelled() throws Exception {
        Path a = file("a.py", UTIL);
        EditorBuffer b = open(a);
        CommandRegistry registry = FxTestSupport.field(fx.controller, "registry");
        FxTestSupport.runOnFx(() -> {
            b.getArea().moveTo(2, 0);
            registry.run("debug.editBreakpoint");
        });
        FxTestSupport.drainFx();
        assertEquals(
                List.of(),
                FxTestSupport.callOnFx(
                        () -> List.copyOf(b.getBreakpointManager().lines())),
                "looking at the form creates nothing");
        FxTestSupport.runOnFx(() -> {
            Stage stage = FxTestSupport.field(fx.controller, "stage");
            Node focused = stage.getScene().getFocusOwner();
            assertTrue(focused instanceof TextField, "the form is open: " + focused);
            Event.fireEvent(
                    focused, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
        });
        FxTestSupport.drainFx();
        assertEquals(
                List.of(),
                FxTestSupport.callOnFx(
                        () -> List.copyOf(b.getBreakpointManager().lines())));
        assertNull(storedLines(a));

        // Accepted, it creates the breakpoint with what was entered.
        FxTestSupport.runOnFx(() -> registry.run("debug.editBreakpoint"));
        FxTestSupport.drainFx();
        FxTestSupport.runOnFx(() -> {
            Stage stage = FxTestSupport.field(fx.controller, "stage");
            TextField condition = (TextField) stage.getScene().getFocusOwner();
            condition.setText("x > 1");
            Event.fireEvent(
                    condition, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
        });
        await(
                "the accepted breakpoint was not created",
                () -> b.getBreakpointManager().isBreakpoint(2));
        assertEquals(
                "x > 1",
                FxTestSupport.callOnFx(() -> b.getBreakpointManager().get(2).condition()));
    }

    @Test
    void aFileWithoutADebuggerGetsNoInvisibleBreakpoint() throws Exception {
        Path notes = file("notes.txt", "one\ntwo\nthree\n");
        EditorBuffer b = open(notes);
        CommandRegistry registry = FxTestSupport.field(fx.controller, "registry");
        FxTestSupport.runOnFx(() -> {
            assertFalse(b.isBreakpointsEnabled(), "a text file has no breakpoint gutter");
            b.getArea().moveTo(1, 0);
            registry.run("debug.toggleBreakpoint");
        });
        FxTestSupport.drainFx();
        assertEquals(
                List.of(),
                FxTestSupport.callOnFx(
                        () -> List.copyOf(b.getBreakpointManager().lines())));
        assertNull(storedLines(notes));
        assertEquals(tr("status.debug.noBreakpointsHere"), status());
    }

    @Test
    void undoBringsBackTheBreakpointOfADeletedLine() throws Exception {
        Path a = file("a.py", UTIL);
        EditorBuffer b = open(a);
        FxTestSupport.runOnFx(() -> {
            b.getArea().getUndoManager().forgetHistory();
            b.toggleBreakpoint(2);
            b.getBreakpointManager().setCondition(2, "x > 1");
            var area = b.getArea();
            area.deleteText(area.getAbsolutePosition(2, 0), area.getAbsolutePosition(3, 0));
        });
        FxTestSupport.drainFx();
        assertEquals(
                List.of(),
                FxTestSupport.callOnFx(
                        () -> List.copyOf(b.getBreakpointManager().lines())));
        FxTestSupport.runOnFx(() -> b.getArea().undo());
        FxTestSupport.drainFx();
        assertEquals(
                List.of(2),
                FxTestSupport.callOnFx(
                        () -> List.copyOf(b.getBreakpointManager().lines())));
        assertEquals(
                "x > 1",
                FxTestSupport.callOnFx(() -> b.getBreakpointManager().get(2).condition()));
        await("the restored breakpoint was not persisted", () -> List.of(2).equals(storedLines(a)));
    }

    // --- D2-13: a thread that is not suspended -------------------------------------------------------------

    @Test
    void pickingARunningThreadStaysOnTheStoppedOneAndSaysWhy() throws Exception {
        Path util = file("util.py", UTIL);
        EditorBuffer b = open(util);
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            FakeDebugAdapter.Session session = connect(adapter, util);
            session.runningThreads.add(8);
            stopAt(session, util, 2);
            ComboBox<DapModels.ThreadInfo> threads = FxTestSupport.field(panel, "threads");
            await("the threads never listed", () -> threads.getItems().size() == 2);
            await("no execution line", () -> execLines(b).equals(List.of(1)));

            FxTestSupport.runOnFx(() -> threads.setValue(threads.getItems().get(1)));
            await(
                    "nothing said the thread is running",
                    () -> tr("status.debug.threadRunning").equals(status()));
            await(
                    "the dropdown did not return to the stopped thread",
                    () -> threads.getValue().id() == 7);
            await("steps must go to the stopped thread again", () -> manager.currentThreadId() == 7);
            assertEquals(1, FxTestSupport.callOnFx(() -> stack().getItems().size()));
            assertEquals(List.of(1), execLines(b));
        }
    }

    /**
     * Terminate Thread (DAP {@code terminateThreads}): offered in the Threads view's menu only where the adapter says
     * {@code supportsTerminateThreadsRequest}; it asks first, sends the request for the selected thread alone, and the
     * view lists the threads again. A refusal is said on the status line; a No sends nothing.
     */
    @Test
    void terminateThreadEndsTheSelectedThreadAfterAQuestion() throws Exception {
        Path util = file("util.py", UTIL);
        open(util);
        try (FakeDebugAdapter plain = new FakeDebugAdapter(false)) {
            FakeDebugAdapter.Session session = connect(plain, util);
            session.runningThreads.add(8);
            stopAt(session, util, 2);
            assertFalse(FxTestSupport.callOnFx(manager::supportsTerminateThreads));
            FxTestSupport.runOnFx(() -> {
                panel.showThreadsView(true);
                panel.threadList().getSelectionModel().select(1);
            });
            assertFalse(
                    FxTestSupport.callOnFx(() -> panel.runMenuRow("debug.terminateSelectedThread")),
                    "not offered without the capability");
            FxTestSupport.runOnFx(() -> panel.showThreadsView(false));
        }
        FxTestSupport.runOnFx(manager::stop);
        FxTestSupport.drainFx();

        List<Confirm.Question> asked = new ArrayList<>();
        boolean[] yes = {false};
        Confirm.answerWith(q -> {
            asked.add(q);
            return yes[0];
        });
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            adapter.terminateThreads = true;
            FakeDebugAdapter.Session session = connect(adapter, util);
            session.runningThreads.addAll(List.of(8, 9));
            adapter.unkillableThreads.add(9);
            stopAt(session, util, 2);
            assertTrue(FxTestSupport.callOnFx(manager::supportsTerminateThreads));
            FxTestSupport.runOnFx(() -> panel.showThreadsView(true));
            await("the threads listed", () -> panel.threadList().getItems().size() == 3);
            FxTestSupport.runOnFx(() -> panel.threadList().getSelectionModel().select(1)); // worker-8

            // No: nothing is sent.
            FxTestSupport.runOnFx(() -> ((CommandRegistry) FxTestSupport.field(fx.controller, "registry"))
                    .run("debug.terminateSelectedThread"));
            FxTestSupport.drainFx();
            assertEquals(1, asked.size());
            assertEquals(
                    tr("debugpanel.terminateThread.confirm", "worker-8"),
                    asked.getFirst().message());
            assertEquals(tr("confirm.action.terminate"), asked.getFirst().action());
            assertTrue(session.terminatedThreads.isEmpty());

            // Yes: that thread alone ends, and the view lists the rest.
            yes[0] = true;
            assertTrue(FxTestSupport.callOnFx(() -> panel.runMenuRow("debug.terminateSelectedThread")));
            await("terminated", () -> session.terminatedThreads.equals(List.of(8)));
            await(
                    "listed again without it",
                    () -> panel.threadList().getItems().size() == 2
                            && panel.threadList().getItems().stream().noneMatch(t -> t.id() == 8));

            // A refusal is said.
            FxTestSupport.runOnFx(() -> panel.threadList().getSelectionModel().select(1)); // worker-9
            assertTrue(FxTestSupport.callOnFx(() -> panel.runMenuRow("debug.terminateSelectedThread")));
            await(
                    "the refusal said",
                    () -> tr("status.debug.terminateThreadFailed", "Cannot terminate thread 9")
                            .equals(status()));
            FxTestSupport.runOnFx(() -> panel.showThreadsView(false));
        } finally {
            Confirm.answerWith(null);
        }
    }

    // --- D2-14: the stopped file closed and reopened ---------------------------------------------------------

    @Test
    void reopeningTheStoppedFileShowsTheExecutionLineAgain() throws Exception {
        Path util = file("util.py", UTIL);
        EditorBuffer first = open(util);
        Path other = file("other.py", UTIL);
        open(other);
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            FakeDebugAdapter.Session session = connect(adapter, util);
            stopAt(session, util, 3);
            await("no execution line", () -> execLines(first).equals(List.of(2)));

            close(util);
            EditorBuffer reopened = open(util);
            assertNotEquals(first, reopened);
            await(
                    "the reopened file has no execution line",
                    () -> execLines(reopened).equals(List.of(2)));
        }
    }

    // --- D2-16 / D3-7 / D3-8 / D3-11: the console and the status ---------------------------------------------

    @Test
    void eachLaunchStartsWithAnEmptyConsoleAndColourCodesAreNotShown() throws Exception {
        Path util = file("util.py", UTIL);
        open(util);
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            FakeDebugAdapter.Session session = connect(adapter, util);
            session.output("\u001B[31mred text\u001B[0m plain\n");
            await("the output never arrived", () -> console().contains("plain"));
            assertEquals("red text plain\n", console());
        }
        FxTestSupport.runOnFx(manager::stop);
        FxTestSupport.drainFx();
        assertEquals("red text plain\n", console(), "a finished session's output stays to be read");
        FxTestSupport.runOnFx(() -> state(DapManager.State.STARTING));
        assertEquals("", console(), "the next launch does not append to the last one's output");
    }

    /** The stderr class was applied but every editor theme's {@code .editor-area .text} rule overrode its fill. */
    @Test
    void stderrIsDrawnInItsOwnColour() throws Exception {
        Path util = file("util.py", UTIL);
        open(util);
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            FakeDebugAdapter.Session session = connect(adapter, util);
            FxTestSupport.runOnFx(() -> state(DapManager.State.STARTING));
            FxTestSupport.runOnFx(() -> state(DapManager.State.RUNNING));
            session.output("plain line\n", "stdout");
            session.output("error line\n", "stderr");
            await("the output never arrived", () -> console().contains("error line"));
            FxTestSupport.runOnFx(() -> {
                Stage stage = FxTestSupport.field(fx.controller, "stage");
                stage.getScene().getRoot().applyCss();
                stage.getScene().getRoot().layout();
            });
            FxTestSupport.drainFx();
            CodeArea area = FxTestSupport.field(panel, "console");
            List<Paint> fills = FxTestSupport.callOnFx(() -> {
                area.applyCss();
                area.layout();
                Paint plain = null;
                Paint error = null;
                for (Node n : area.lookupAll(".text")) {
                    if (n instanceof Text t && t.getText().contains("line")) {
                        if (t.getStyleClass().contains("run-stderr")) {
                            error = t.getFill();
                        } else {
                            plain = t.getFill();
                        }
                    }
                }
                return Arrays.asList(plain, error);
            });
            assertTrue(fills.get(0) != null && fills.get(1) != null, "both lines are on screen: " + fills);
            assertNotEquals(fills.get(0), fills.get(1), "stderr must not be drawn in the stdout ink");
        }
    }

    @Test
    void thePanelSaysWhatItCannotDoInsteadOfIgnoringTheUser() throws Exception {
        List<String> evaluated = new ArrayList<>();
        DebugPanel idle = FxTestSupport.callOnFx(() -> new DebugPanel((DebugPanel.Actions) Proxy.newProxyInstance(
                DebugPanel.Actions.class.getClassLoader(), new Class[] {DebugPanel.Actions.class}, (p, m, a) -> {
                    if (m.getName().equals("evaluate")) {
                        evaluated.add((String) a[0]);
                    }
                    return null;
                })));
        FxTestSupport.runOnFx(() -> {
            TreeView<DebugPanel.VarRow> variables = FxTestSupport.field(idle, "variables");
            CodeArea console = FxTestSupport.field(idle, "console");
            Label state = FxTestSupport.field(idle, "status");
            TextField eval = FxTestSupport.field(idle, "evalInput");

            // D2-20: a watch added with no program suspended is in the tree, to be seen, edited and removed.
            idle.setWatches(List.of("x * 2"));
            TreeItem<DebugPanel.VarRow> watches =
                    variables.getRoot().getChildren().get(0);
            assertEquals(
                    List.of(DebugPanel.Kind.WATCH, DebugPanel.Kind.ADD_WATCH),
                    watches.getChildren().stream().map(i -> i.getValue().kind()).toList());
            assertEquals("x * 2", watches.getChildren().get(0).getValue().name());
            idle.setState(DapManager.State.INACTIVE);
            assertEquals(
                    2, variables.getRoot().getChildren().get(0).getChildren().size());

            // D3-8: Enter while the program runs evaluates nothing — and now says so, once.
            idle.setState(DapManager.State.RUNNING);
            eval.setText("hello");
            eval.fireEvent(new ActionEvent());
            eval.fireEvent(new ActionEvent());
            assertEquals(List.of(), evaluated);
            assertEquals(tr("debugpanel.evalNeedsPause") + "\n", console.getText());
            assertEquals("hello", eval.getText());

            // D3-11: an exception stop does not look like a breakpoint hit.
            idle.setState(DapManager.State.SUSPENDED);
            assertEquals(tr("debugpanel.state.suspended"), state.getText());
            idle.setStopReason("exception");
            assertEquals(tr("debugpanel.state.exception"), state.getText());
            idle.setState(DapManager.State.RUNNING);
            idle.setStopReason(null);
            idle.setState(DapManager.State.SUSPENDED);
            assertEquals(tr("debugpanel.state.suspended"), state.getText());
        });
    }

    // --- D3-16: what the adapter says about a breakpoint -------------------------------------------------------

    private static List<org.eclipse.lsp4j.debug.Breakpoint> answer(
            SetBreakpointsArguments args, IntFunction<org.eclipse.lsp4j.debug.Breakpoint> forLine1) {
        List<org.eclipse.lsp4j.debug.Breakpoint> out = new ArrayList<>();
        for (SourceBreakpoint sb : args.getBreakpoints()) {
            out.add(forLine1.apply(sb.getLine()));
        }
        return out;
    }

    private BreakpointManager.Live live(EditorBuffer b, int line) throws Exception {
        return FxTestSupport.callOnFx(() -> b.getBreakpointManager().live(line));
    }

    private void awaitLive(EditorBuffer b, int line, LiveState state) throws Exception {
        await("line " + line + " never became " + state, () -> {
            var now = b.getBreakpointManager().live(line);
            return now != null && now.state() == state;
        });
    }

    /**
     * The gutter draws {@code expected} (see {@link #gutterGlyphs}). A CI run on macOS once found no breakpoint glyph
     * at all where the breakpoints' states were already right; a miss says what the gutter looked like then.
     */
    private void assertGutter(EditorBuffer b, List<String> expected) throws Exception {
        List<String> drawn = gutterGlyphs(b);
        if (!expected.equals(drawn)) {
            String state = FxTestSupport.callOnFx(() -> "debugEnabled=" + b.isBreakpointsEnabled()
                    + " breakpoint lines=" + b.getBreakpointManager().lines()
                    + " slots=" + b.getNode().lookupAll(".breakpoint-slot").size()
                    + " gutters=" + b.getNode().lookupAll(".paragraph-box").size()
                    + " visible lines=" + b.getArea().firstVisibleParToAllParIndex() + ".."
                    + b.getArea().lastVisibleParToAllParIndex()
                    + " in a window="
                    + (b.getNode().getScene() != null
                            && b.getNode().getScene().getWindow() != null
                            && b.getNode().getScene().getWindow().isShowing()));
            assertEquals(expected, drawn, "the gutter's breakpoint glyphs; " + state);
        }
    }

    /** The style classes of the breakpoint glyphs the gutter is actually drawing, top to bottom. */
    private List<String> gutterGlyphs(EditorBuffer b) throws Exception {
        FxTestSupport.drainFx();
        // The editor has to be laid out at its size first: macOS CI read the marks with only line 0 laid out
        // ("visible lines=0..0", window showing), when the area had not been given its height yet.
        PulseChecks.untilOnFx(
                () -> {
                    var lines = b.getBreakpointManager().lines();
                    int last = lines.isEmpty() ? 0 : lines.last();
                    return b.getArea().lastVisibleParToAllParIndex()
                            >= Math.min(last, b.getArea().getParagraphs().size() - 1);
                },
                "the editor laid out down to its last breakpoint line");
        return FxTestSupport.callOnFx(() -> {
            b.getNode().applyCss();
            // The marks are ordered by where they are, so they have to be where they belong: a gutter that
            // was just redrawn has its rows placed by the next layout pass, and until a pulse brings one
            // every mark sits at the same height and the order is that of their glyphs' sizes.
            b.getNode().layout();
            List<Node> marks = new ArrayList<>(b.getNode().lookupAll(".breakpoint-marker"));
            marks.sort(Comparator.comparingDouble(
                    n -> n.localToScene(n.getBoundsInLocal()).getMinY()));
            return marks.stream()
                    .map(n -> n.getStyleClass().stream()
                            .filter(c -> c.startsWith("breakpoint-") && !c.equals("breakpoint-marker"))
                            .sorted()
                            .collect(Collectors.joining(" ")))
                    .toList();
        });
    }

    /**
     * A breakpoint on a line the debugger cannot stop at looked like any other: the answer to
     * {@code setBreakpoints} was dropped. While a session is live the gutter now shows what the adapter said —
     * a hollow dot until it binds the breakpoint, with its words on hover — and an unverified first answer is
     * a wait, not a refusal: the {@code breakpoint} event that follows fills the dot. When the session ends,
     * the breakpoints look like themselves again.
     */
    @Test
    void aBreakpointShowsWhatTheLiveSessionSaysAboutItAndForgetsItAfterwards() throws Exception {
        Path util = file("util.py", UTIL);
        EditorBuffer b = open(util);
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            FakeDebugAdapter.Session session = connect(adapter, util);
            // Line 2 binds at once; line 3 only later (java-debug: when its class loads); line 5 is blank.
            session.breakpointAnswer = args -> answer(args, line1 -> switch (line1) {
                case 2 -> FakeDebugAdapter.Session.breakpoint(12, true, 2, null);
                case 3 -> FakeDebugAdapter.Session.breakpoint(13, false, 3, "");
                default ->
                    FakeDebugAdapter.Session.breakpoint(
                            10 + line1, false, line1, "Waiting for code to be loaded to verify breakpoint.");
            });
            assertNull(live(b, 1), "no breakpoint, nothing to say");

            FxTestSupport.runOnFx(() -> {
                b.toggleBreakpoint(1);
                b.toggleBreakpoint(2);
                b.toggleBreakpoint(4);
            });
            awaitLive(b, 1, LiveState.VERIFIED);
            // Each toggle is its own request; wait for the answer to the last, which covers all three.
            await("the last answer never arrived", () -> {
                var last = b.getBreakpointManager().live(4);
                return last != null && !last.tooltip().equals(tr("debug.breakpoint.pending"));
            });

            assertEquals(LiveState.PENDING, live(b, 2).state());
            assertEquals(tr("debug.breakpoint.pending"), live(b, 2).tooltip());
            assertEquals(LiveState.PENDING, live(b, 4).state());
            assertEquals(
                    "Waiting for code to be loaded to verify breakpoint.",
                    live(b, 4).tooltip(),
                    "the adapter's own words are what the hover shows");
            assertGutter(b, List.of("", "breakpoint-unverified", "breakpoint-unverified"));
            assertFalse(
                    statusLog().toString().contains(tr("debug.breakpoint.rejected")),
                    "waiting for a class to load is not reported as a refusal");

            session.breakpointChanged(FakeDebugAdapter.Session.breakpoint(13, true, 3, ""));
            awaitLive(b, 2, LiveState.VERIFIED);
            assertGutter(b, List.of("", "", "breakpoint-unverified"));

            FxTestSupport.runOnFx(manager::stop);
            await("the session never ended", () -> manager.state() == DapManager.State.INACTIVE);
            assertNull(live(b, 4), "with no session a breakpoint is not 'unverified'");
            assertGutter(b, List.of("", "", ""));
        }
    }

    /**
     * The other half of D3-16: a condition that does not compile stops on every hit and nothing said why.
     * java-debug reports it in a {@code usernotification} at the first hit; it is now shown in the console and
     * the status bar, and the breakpoint carrying that condition is flagged until the condition is edited.
     * An adapter that refuses a breakpoint outright ({@code reason: failed}) is reported the same way.
     */
    @Test
    void aRefusedBreakpointOrConditionIsFlaggedAndReported() throws Exception {
        Path util = file("util.py", UTIL);
        EditorBuffer b = open(util);
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            FakeDebugAdapter.Session session = connect(adapter, util);
            session.breakpointAnswer = args -> answer(args, line1 -> {
                org.eclipse.lsp4j.debug.Breakpoint bp =
                        FakeDebugAdapter.Session.breakpoint(10 + line1, line1 != 5, line1, null);
                if (line1 == 5) {
                    bp.setMessage("Breakpoint added to invalid line.");
                    bp.setReason(BreakpointNotVerifiedReason.FAILED);
                }
                return bp;
            });
            FxTestSupport.runOnFx(() -> {
                b.toggleBreakpoint(1);
                b.getBreakpointManager().setCondition(1, "nosuch > 1");
                b.toggleBreakpoint(4);
            });
            awaitLive(b, 1, LiveState.VERIFIED);
            awaitLive(b, 4, LiveState.REJECTED);
            assertEquals("Breakpoint added to invalid line.", live(b, 4).tooltip());
            assertEquals(
                    tr("status.debug.breakpointInvalid", "util.py:5", "Breakpoint added to invalid line."), status());
            assertGutter(b, List.of("breakpoint-conditional", "breakpoint-rejected breakpoint-unverified"));

            String notice = "Breakpoint condition 'nosuch > 1' error: nosuch cannot be resolved to a variable.";
            session.userNotification("ERROR", notice);
            awaitLive(b, 1, LiveState.REJECTED);
            assertEquals(notice, live(b, 1).tooltip());
            assertEquals(tr("status.debug.error", notice), status());
            assertTrue(console().contains(notice), console());

            // Correcting the condition is a new breakpoint as far as that complaint goes.
            FxTestSupport.runOnFx(() -> b.getBreakpointManager().setCondition(1, "n > 1"));
            awaitLive(b, 1, LiveState.VERIFIED);
        }
    }

    /** debugpy binds a breakpoint on a blank or comment line to the next line with code and says which. */
    @Test
    void aBreakpointFollowsTheLineTheAdapterBoundItTo() throws Exception {
        Path util = file("util.py", UTIL);
        EditorBuffer b = open(util);
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            FakeDebugAdapter.Session session = connect(adapter, util);
            session.breakpointAnswer = args -> answer(
                    args, line1 -> FakeDebugAdapter.Session.breakpoint(line1, true, line1 == 5 ? 7 : line1, null));

            FxTestSupport.runOnFx(() -> b.toggleBreakpoint(4)); // the blank line 5 → "def go():" on line 7

            await("the breakpoint never moved", () -> b.getBreakpointManager().isBreakpoint(6));
            assertFalse(FxTestSupport.callOnFx(() -> b.getBreakpointManager().isBreakpoint(4)));
            awaitLive(b, 6, LiveState.VERIFIED);
            assertEquals(List.of(6), storedLines(util), "the moved breakpoint is what is stored");
            assertEquals(tr("status.debug.breakpointMoved", 5, 7), status());
            await("the adapter was not told the new line", () -> {
                var last = session.breakpoints.get(session.breakpoints.size() - 1);
                return last.getBreakpoints().length == 1 && last.getBreakpoints()[0].getLine() == 7;
            });
        }
    }

    /**
     * debugpy binds a breakpoint on a blank line to a line that has a (conditional) breakpoint already: the two
     * are one breakpoint, the one there with its condition. The moved one used to stay drawn on the blank
     * line while the adapter held an unconditional copy on the conditional one's line — which then stopped on
     * every pass.
     */
    @Test
    void aBreakpointBoundOntoAnotherMergesIntoIt() throws Exception {
        Path util = file("util.py", UTIL);
        EditorBuffer b = open(util);
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            FakeDebugAdapter.Session session = connect(adapter, util);
            session.breakpointAnswer = args -> answer(
                    args, line1 -> FakeDebugAdapter.Session.breakpoint(line1, true, line1 == 5 ? 7 : line1, null));
            FxTestSupport.runOnFx(() -> {
                b.toggleBreakpoint(6); // "def go():" on line 7
                b.getBreakpointManager().setCondition(6, "n == 3");
            });
            awaitLive(b, 6, LiveState.VERIFIED);

            FxTestSupport.runOnFx(() -> b.toggleBreakpoint(4)); // the blank line 5 → line 7, which has one

            await(
                    "the breakpoint was not merged",
                    () -> !b.getBreakpointManager().isBreakpoint(4));
            assertEquals(
                    "n == 3",
                    FxTestSupport.callOnFx(() -> b.getBreakpointManager().get(6).condition()));
            assertEquals(List.of(6), storedLines(util));
            assertEquals(tr("status.debug.breakpointMerged", 5, 7), status());
            await("the adapter still holds two breakpoints", () -> {
                var last = session.breakpoints.get(session.breakpoints.size() - 1);
                return last.getBreakpoints().length == 1
                        && last.getBreakpoints()[0].getLine() == 7
                        && "n == 3".equals(last.getBreakpoints()[0].getCondition());
            });
        }
    }

    // --- D3-11: which exception --------------------------------------------------------------------------------

    /** An exception stop said "Suspended on an exception" and nothing about which. */
    @Test
    void anExceptionStopNamesTheException() throws Exception {
        Path util = file("util.py", UTIL);
        open(util);
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            ExceptionInfoResponse info = new ExceptionInfoResponse();
            info.setExceptionId("java.lang.IllegalStateException");
            info.setDescription("\"java.lang.IllegalStateException: boom\""); // as java-debug 0.53 sends it
            adapter.exceptionInfo = info;
            FakeDebugAdapter.Session session = connect(adapter, util);
            Label state = FxTestSupport.field(panel, "status");
            session.framePath = util.toString();
            session.frameLine = 2;

            session.stop(7, "exception");
            awaitState(DapManager.State.SUSPENDED);
            await("the exception was never named", () -> state.getText().contains("IllegalStateException"));

            assertTrue(
                    FxTestSupport.callOnFx(state::getText)
                            .startsWith(tr("debugpanel.state.exceptionNamed", "IllegalStateException: boom")),
                    FxTestSupport.callOnFx(state::getText));
            assertEquals(tr("status.debug.stoppedOnException", "java.lang.IllegalStateException: boom"), status());

            // The next stop is an ordinary one: the exception of the last must not linger.
            FxTestSupport.runOnFx(manager::resume);
            session.awaitRequest("continue");
            session.stop(7, "breakpoint");
            await("the stale exception stayed", () -> state.getText().startsWith(tr("debugpanel.state.suspended")));
            assertFalse(FxTestSupport.callOnFx(state::getText).contains("IllegalStateException"));
        }
    }

    // --- D2-15: a watch that does not evaluate -----------------------------------------------------------------

    /** The adapter's message sat where the value goes, coloured like one. */
    @Test
    void aWatchThatDoesNotEvaluateIsDrawnAsAnError() throws Exception {
        Path util = file("util.py", UTIL);
        open(util);
        List<String> before = FxTestSupport.callOnFx(panel::getWatches);
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            FakeDebugAdapter.Session session = connect(adapter, util);
            FxTestSupport.runOnFx(() -> panel.setWatches(List.of("bad_expr", "n")));
            stopAt(session, util, 2);
            await("the watches never evaluated", () -> {
                var bad = row(tr("debugpanel.watches"), "bad_expr");
                var good = row(tr("debugpanel.watches"), "n");
                return bad != null
                        && bad.getValue().value().contains("Cannot evaluate")
                        && good != null
                        && good.getValue().value().startsWith("val(");
            });

            DebugPanel.VarRow bad = FxTestSupport.callOnFx(
                    () -> row(tr("debugpanel.watches"), "bad_expr").getValue());
            DebugPanel.VarRow good = FxTestSupport.callOnFx(
                    () -> row(tr("debugpanel.watches"), "n").getValue());
            assertTrue(bad.failed());
            assertFalse(good.failed());
            assertEquals(List.of("debug-val-error"), valueClasses(bad));
            assertFalse(valueClasses(good).contains("debug-val-error"));
        } finally {
            FxTestSupport.runOnFx(() -> panel.setWatches(before));
        }
    }

    /** Values were drawn in the UI's state colours, not the editor's: they now take its syntax token colours. */
    @Test
    void variableRowsUseTheEditorsSyntaxColours() throws Exception {
        FxTestSupport.callOnFx(() -> {
            DebugPanel.VarRow row = new DebugPanel.VarRow("s", "'hi'", "str", 0, 1, DebugPanel.Kind.VARIABLE);
            TextFlow flow =
                    (TextFlow) FxTestSupport.call(panel, "renderRow", new Class[] {DebugPanel.VarRow.class}, row);
            Text string = new Text("'x'");
            string.getStyleClass().addAll("text", "string"); // what the editor draws a string in
            Text plain = new Text("x");
            // A scene styled like the window's (the Debug window may be closed, or detached into its own).
            VBox box = new VBox(flow, string, plain);
            box.getStyleClass().add("debug-panel");
            Stage stage = FxTestSupport.field(fx.controller, "stage");
            new Scene(box).getStylesheets().setAll(stage.getScene().getStylesheets());
            box.applyCss();
            List<Node> runs = flow.getChildren();
            assertEquals(
                    List.of("text", "variable", DebugPanel.TOKEN),
                    List.copyOf(runs.get(0).getStyleClass()));
            assertEquals(
                    List.of("debug-val", "text", "string", DebugPanel.TOKEN), // debug-val: bold when changed
                    List.copyOf(runs.get(2).getStyleClass()));
            assertEquals(
                    List.of("text", "type", DebugPanel.TOKEN),
                    List.copyOf(runs.get(3).getStyleClass()));
            assertEquals(string.getFill(), ((Text) runs.get(2)).getFill());
            assertNotEquals(plain.getFill(), ((Text) runs.get(2)).getFill());
            // Review 2 C111: on a UI theme and an editor theme of opposite lightness the token colours give way.
            DebugPanel.setPlainValueColours(box, true);
            box.applyCss();
            assertNotEquals(string.getFill(), ((Text) runs.get(2)).getFill());
            return null;
        });
    }

    /** The style classes of the value part of a rendered variables row. */
    private List<String> valueClasses(DebugPanel.VarRow row) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            TextFlow flow =
                    (TextFlow) FxTestSupport.call(panel, "renderRow", new Class[] {DebugPanel.VarRow.class}, row);
            return List.copyOf(flow.getChildren().get(2).getStyleClass());
        });
    }

    // --- D2-9: inline values ----------------------------------------------------------------------------------

    /** The frame's values were painted on every visible line naming {@code x} or {@code n} — other functions too. */
    @Test
    void inlineValuesAreScopedToTheStoppedFunction() throws Exception {
        Path util = file(
                "scoped.py",
                "def work(n):\n    x = n + 1\n    return x\n\n\ndef other(items):\n    x = 'unrelated'\n    n = len(items)\n    return x, n\n");
        EditorBuffer b = open(util);
        try (FakeDebugAdapter adapter = new FakeDebugAdapter(false)) {
            FakeDebugAdapter.Session session = connect(adapter, util);
            session.variables.put(
                    FakeDebugAdapter.Session.LOCALS,
                    List.of(
                            FakeDebugAdapter.Session.variable("n", "0", 0),
                            FakeDebugAdapter.Session.variable("x", "1", 0)));
            stopAt(session, util, 2);
            // The overlay is attached with the first values, so wait for it as well as for them.
            await("the inline values never arrived", () -> {
                Object overlay = FxTestSupport.field(b, "inlineValues");
                return overlay != null && FxTestSupport.field(overlay, "values") != null;
            });
            Object overlay = FxTestSupport.field(b, "inlineValues");
            assertEquals(1, (int) FxTestSupport.callOnFx(() -> FxTestSupport.<Integer>field(overlay, "frameLine")));
        }
    }
}
