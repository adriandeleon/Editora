package com.editora.ui;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;

import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.command.CommandRegistry;
import com.editora.dap.DapManager;
import com.editora.dap.DapModels;
import com.editora.dap.FakeDebugAdapter;
import com.editora.editor.EditorBuffer;
import com.editora.process.ProcessRunner;
import com.editora.testkit.Await;
import org.eclipse.lsp4j.debug.InstructionBreakpoint;
import org.eclipse.lsp4j.debug.SteppingGranularity;
import org.eclipse.lsp4j.debug.WriteMemoryArguments;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * The Disassembly and Memory views through the window, against an adapter that disassembles and reads memory as
 * CodeLLDB and Delve do ({@link FakeDebugAdapter#lowLevel}), reached as C/C++'s CodeLLDB is: the instructions around a
 * stop, steps by instruction while the view has the keyboard or from the commands, View Memory on a variable, paging,
 * and what each view says when there is nothing to show. {@code DisassemblyMemoryProbeFxTest} drives the real CodeLLDB.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@Tag("fx")
class LowLevelViewsFxTest {

    private FxWindowFixture fx;
    private DapManager manager;
    private DebugCoordinator debug;
    private FakeDebugAdapter adapter;
    private Path root;

    @BeforeAll
    void setUp() throws Exception {
        assumeFalse(File.pathSeparatorChar == ';', "the stand-ins are shell scripts");
        assumeTrue(
                Path.of(ProcessRunner.resolveExecutable(List.of("make")).getFirst())
                        .isAbsolute(),
                "needs make");
        FxTestSupport.bootToolkit();
        adapter = new FakeDebugAdapter(false);
        adapter.lowLevel = true;
        fx = FxWindowFixture.create();
        manager = FxTestSupport.field(fx.controller, "dapManager");
        debug = FxTestSupport.field(fx.controller, "debugCoordinator");
        root = Files.createDirectories(fx.configDir.resolve("shelf")).toRealPath();
        Files.writeString(root.resolve("shelf.c"), "int main(void) {\n    int x = 1;\n    return x;\n}\n");
        Files.writeString(root.resolve("Makefile"), "shelf: shelf.c\n\tprintf '\\177ELF' > shelf && chmod +x shelf\n");
        String jvm = ProcessHandle.current().info().command().orElse("java");
        Path codelldb = fx.configDir.resolve("codelldb");
        Files.writeString(
                codelldb,
                "#!/bin/sh\nexec '" + jvm + "' -cp '" + System.getProperty("java.class.path")
                        + "' com.editora.dap.RelayAdapterMain listen \"$2\" " + adapter.port() + "\n");
        assertTrue(codelldb.toFile().setExecutable(true));
        FxTestSupport.runOnFx(() -> {
            fx.shared.getSettings().setDebugSupport(true);
            fx.shared.getSettings().setRustDebugPath(codelldb.toString());
            fx.shared.getTrustStore().trust(root);
            debug.applySupport();
        });
        await("C/C++ debugging available", () -> call(() -> debug.debugEffectiveFor("cpp")));
    }

    /**
     * Each test starts from no session and empty views. A test that failed mid-session left its session running,
     * and every later test's Start then attached to nothing new ("the client never opened another connection"); one
     * that ended on a Memory page left its rows and address, read again at the next session's stop, so a later
     * test's "the memory rows" was met by the old rows before its own reads had happened.
     */
    @AfterEach
    void endLeftoverSession() throws Exception {
        if (manager != null) {
            endSession();
        }
    }

    @AfterAll
    void tearDown() throws Exception {
        if (fx != null) {
            fx.dispose();
        }
        if (adapter != null) {
            adapter.close();
        }
    }

    private interface Check<T> {
        T get() throws Exception;
    }

    private static <T> T call(Check<T> check) {
        try {
            return FxTestSupport.callOnFx(check::get);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static void await(String what, BooleanSupplier condition) throws InterruptedException {
        Await.until(condition, what, Duration.ofSeconds(30));
    }

    /** The step just sent has been acknowledged (the program runs); the adapter then stops it again. */
    private void stopAgain(FakeDebugAdapter.Session session) throws Exception {
        await("running", () -> call(manager::state) == DapManager.State.RUNNING);
        session.stop(1, "step");
        await(
                "stopped again",
                () -> call(manager::state) == DapManager.State.SUSPENDED
                        && !call(() -> debug.panel().callStack().isEmpty()));
    }

    private void run(String command) throws Exception {
        FxTestSupport.runOnFx(() -> ((CommandRegistry) FxTestSupport.field(fx.controller, "registry")).run(command));
    }

    private String placeholder(ListView<?> list) {
        return call(() -> ((Label) list.getPlaceholder()).getText());
    }

    @Test
    void theViewsShowAStopsInstructionsAndMemoryAndStepByInstruction() throws Exception {
        Path file = root.resolve("shelf.c");
        FxTestSupport.runOnFx(() -> fx.controller.fileWorkflows.openPath(file));
        await(
                "shelf.c in front",
                () -> call(() -> {
                    EditorBuffer b = fx.controller.activeBuffer();
                    return b != null && b.getPath() != null && Files.isSameFile(b.getPath(), file);
                }));
        DebugDisassemblyView disassembly = call(() -> debug.panel().disassemblyView());
        DebugMemoryView memory = call(() -> debug.panel().memoryView());
        run("debug.showDisassembly");
        assertEquals(DebugPanel.AREA_DISASSEMBLY, call(() -> debug.panel().shownArea()));
        assertEquals(tr("debugpanel.disassembly.idle"), placeholder(disassembly.list()), "nothing while idle");

        run("debug.start");
        FakeDebugAdapter.Session session = adapter.awaitSession();
        session.awaitRequest("launch");
        session.framePath = file.toString();
        session.frameLine = 2;
        await("running", () -> call(manager::state) == DapManager.State.RUNNING);
        session.stop(1, "breakpoint");
        await(
                "the instructions",
                () -> call(() -> disassembly.list().getItems().size()) == DisassemblyMemoryViews.DISASSEMBLY_COUNT);
        assertEquals(
                DisassemblyMemoryViews.DISASSEMBLY_BEFORE,
                call(() -> disassembly.list().getSelectionModel().getSelectedIndex()),
                "the instruction pointer's row");
        assertEquals(
                FakeDebugAdapter.LOW_LEVEL_IP,
                session.disassembles.getLast().getMemoryReference(),
                "from the frame's instruction pointer");
        assertEquals(
                -DisassemblyMemoryViews.DISASSEMBLY_BEFORE,
                session.disassembles.getLast().getInstructionOffset());

        // F10 with the keyboard in the view: one instruction; elsewhere: one line.
        FxTestSupport.runOnFx(() -> disassembly.list().requestFocus());
        await("the view has the keyboard", () -> call(disassembly::hasFocus));
        run("debug.stepOver");
        await("a next", () -> session.nexts.size() == 1);
        assertEquals(SteppingGranularity.INSTRUCTION, session.nexts.getLast().getGranularity());
        stopAgain(session);
        FxTestSupport.runOnFx(() -> debug.panel().requestFocus());
        await("the view has not", () -> !call(disassembly::hasFocus));
        run("debug.stepOver");
        await("another next", () -> session.nexts.size() == 2);
        assertNull(session.nexts.getLast().getGranularity(), "a line step");
        stopAgain(session);
        run("debug.stepOverInstruction");
        await("a third next", () -> session.nexts.size() == 3);
        assertEquals(SteppingGranularity.INSTRUCTION, session.nexts.getLast().getGranularity(), "the command");
        stopAgain(session);
        run("debug.stepIntoInstruction");
        await("a step in", () -> session.requests.contains("stepIn"));
        stopAgain(session);

        // Double-clicking an instruction opens its source line.
        FxTestSupport.runOnFx(() ->
                FxTestSupport.call(debug.lowLevel, "openSourceLine", new Class<?>[] {Path.class, int.class}, file, 2));
        assertEquals(2, call(() -> fx.controller.activeBuffer().getFocusedArea().getCurrentParagraph()));

        // View Memory on a variable, then the next page, then an expression with no address and an unreadable one.
        DebugPanel.Actions actions = FxTestSupport.field(debug.panel(), "actions");
        assertTrue(call(actions::canViewMemory));
        FxTestSupport.runOnFx(() -> actions.viewMemory("x"));
        await(
                "the memory rows", // not those an earlier session left
                () -> call(() -> !memory.rowList().getItems().isEmpty()
                        && memory.rowList().getItems().getFirst().startsWith("0x000000002000")));
        assertEquals(DebugPanel.AREA_MEMORY, call(() -> debug.panel().shownArea()));
        assertEquals("x", call(memory::addressText));
        String first = call(() -> memory.rowList().getItems().getFirst());
        assertTrue(first.startsWith("0x000000002000") && first.endsWith("hello..........."), first);
        assertEquals(
                DebugMemoryView.PAGE / DebugMemoryView.ROW,
                call(() -> memory.rowList().getItems().size()));
        int before = session.memoryReads.size();
        FxTestSupport.runOnFx(() -> memory.addressField().fireEvent(new ActionEvent()));
        await("read again on Enter", () -> session.memoryReads.size() > before);
        int reads = session.memoryReads.size();
        FxTestSupport.runOnFx(() -> memory.page(1));
        await("the next page", () -> session.memoryReads.size() > reads);
        assertEquals(DebugMemoryView.PAGE, (int) session.memoryReads.getLast().getOffset());
        FxTestSupport.runOnFx(() -> actions.viewMemory("noaddress"));
        await("no address", () -> tr("debugpanel.memory.noAddress", "noaddress").equals(placeholder(memory.rowList())));
        FxTestSupport.runOnFx(() -> actions.viewMemory("0xdead"));
        await(
                "unreadable",
                () -> placeholder(memory.rowList()).startsWith(tr("debugpanel.memory.failed", "0xdead", "")));

        FxTestSupport.runOnFx(manager::stop);
        await("stopped", () -> !call(manager::isActive));
        run("debug.showDisassembly");
        assertEquals(tr("debugpanel.disassembly.idle"), placeholder(disassembly.list()), "idle again");
    }

    /** The instruction breakpoints the adapter was last given. */
    private static List<String> lastSet(FakeDebugAdapter.Session session) {
        return Arrays.stream(session.instructionBreakpointSets.getLast().getBreakpoints())
                .map(InstructionBreakpoint::getInstructionReference)
                .toList();
    }

    private String status() {
        return call(() -> {
            StatusBar bar = FxTestSupport.field(fx.controller, "statusBar");
            return FxTestSupport.<Label>field(bar, "echo").getText();
        });
    }

    @Test
    void anInstructionBreakpointGoesOnFromTheViewAndItsStopShowsTheView() throws Exception {
        Path file = root.resolve("shelf.c");
        FxTestSupport.runOnFx(() -> fx.controller.fileWorkflows.openPath(file));
        run("debug.start");
        FakeDebugAdapter.Session session = adapter.awaitSession();
        session.awaitRequest("launch");
        session.framePath = file.toString();
        session.frameLine = 2;
        await("running", () -> call(manager::state) == DapManager.State.RUNNING);
        session.stop(1, "breakpoint");
        await(
                "stopped",
                () -> call(manager::state) == DapManager.State.SUSPENDED
                        && !call(() -> debug.panel().callStack().isEmpty()));
        run("debug.showDisassembly");
        DebugDisassemblyView view = call(() -> debug.panel().disassemblyView());
        await(
                "the instructions",
                () -> call(() -> view.list().getItems().size()) == DisassemblyMemoryViews.DISASSEMBLY_COUNT);
        assertTrue(call(manager::supportsInstructionBreakpoints));
        int ipRow = DisassemblyMemoryViews.DISASSEMBLY_BEFORE;
        String next = call(() -> view.list().getItems().get(ipRow + 1).address());

        // The row's Toggle Breakpoint: on, then off; each time the adapter is given the whole set.
        assertTrue(call(() -> {
            view.list().getSelectionModel().clearAndSelect(ipRow + 1);
            return view.toggleSelected();
        }));
        // The view marks the row at once and the request reaches the adapter after: wait for both.
        await(
                "set",
                () -> call(() -> view.hasBreakpoint(next))
                        && !session.instructionBreakpointSets.isEmpty()
                        && lastSet(session).equals(List.of(next)));
        assertEquals(List.of(next), call(manager::instructionBreakpoints));
        // Selected again in the same call: the stop's frame reads the instructions a second time, and that read
        // selects the instruction pointer's row, so the row selected above may be gone by now.
        assertTrue(call(() -> {
            view.list().getSelectionModel().clearAndSelect(ipRow + 1);
            return view.toggleSelected();
        }));
        await(
                "taken off",
                () -> !call(() -> view.hasBreakpoint(next)) && lastSet(session).isEmpty());

        // F9 with the keyboard in the view puts one on the selected instruction, the one the program is at.
        String ip = call(() -> view.list().getItems().get(ipRow).address());
        FxTestSupport.runOnFx(() -> {
            view.list().getSelectionModel().clearAndSelect(ipRow);
            view.list().requestFocus();
        });
        await("the view has the keyboard", () -> call(view::hasFocus));
        run("debug.toggleBreakpoint");
        await(
                "F9's",
                () -> call(() -> view.hasBreakpoint(ip)) && lastSet(session).equals(List.of(ip)));

        // One the adapter cannot set: marked hollow, and the status line says why.
        String refused = call(() -> view.list().getItems().get(ipRow + 2).address());
        adapter.unsettableInstruction = refused;
        try {
            assertTrue(call(() -> {
                view.list().getSelectionModel().clearAndSelect(ipRow + 2);
                return view.toggleSelected();
            }));
            await("its answer", () -> status().contains("no code here"));
            assertEquals(tr("status.debug.instructionBreakpointNotSet", refused, "no code here"), status());
            assertEquals(List.of(ip, refused), lastSet(session));
            assertTrue(call(() -> view.hasBreakpoint(refused)));
        } finally {
            adapter.unsettableInstruction = "";
        }

        // A request the adapter fails: the status line says so, and the marks stay as they were.
        adapter.instructionBreakpointsFail = true;
        try {
            int sets = session.instructionBreakpointSets.size();
            assertTrue(call(() -> {
                view.list().getSelectionModel().clearAndSelect(ipRow + 3);
                return view.toggleSelected();
            }));
            await("its failure", () -> status().contains("adapter fell over"));
            assertTrue(session.instructionBreakpointSets.size() > sets);
            assertTrue(
                    status().startsWith(tr("status.debug.instructionBreakpointFailed", "")
                            .strip()),
                    status());
        } finally {
            adapter.instructionBreakpointsFail = false;
        }

        // A stop at an instruction breakpoint's address shows the Disassembly view, whatever was shown.
        FxTestSupport.runOnFx(() -> debug.panel().showArea(DebugPanel.AREA_CONSOLE));
        FxTestSupport.runOnFx(manager::resume);
        await("running", () -> call(manager::state) == DapManager.State.RUNNING);
        session.stop(1, "breakpoint");
        await(
                "the view shown at the stop",
                () -> DebugPanel.AREA_DISASSEMBLY.equals(
                        call(() -> debug.panel().shownArea())));

        // The next session starts with none: an address is the process's.
        FxTestSupport.runOnFx(manager::stop);
        await("stopped", () -> !call(manager::isActive));
        assertEquals(List.of(), call(manager::instructionBreakpoints));
    }

    /** Stops a new session at shelf.c line 2 with the Disassembly view shown; its view. */
    private DebugDisassemblyView stopWithDisassembly(FakeDebugAdapter.Session[] out) throws Exception {
        Path file = root.resolve("shelf.c");
        FxTestSupport.runOnFx(() -> fx.controller.fileWorkflows.openPath(file));
        run("debug.start");
        FakeDebugAdapter.Session session = adapter.awaitSession();
        out[0] = session;
        session.awaitRequest("launch");
        session.framePath = file.toString();
        session.frameLine = 2;
        await("running", () -> call(manager::state) == DapManager.State.RUNNING);
        session.stop(1, "breakpoint");
        await(
                "stopped",
                () -> call(manager::state) == DapManager.State.SUSPENDED
                        && !call(() -> debug.panel().callStack().isEmpty()));
        run("debug.showDisassembly");
        DebugDisassemblyView view = call(() -> debug.panel().disassemblyView());
        await(
                "the instructions",
                () -> call(() -> view.list().getItems().size()) == DisassemblyMemoryViews.DISASSEMBLY_COUNT);
        return view;
    }

    @Test
    void anInstructionBreakpointTakesAConditionAndAHitCountAndIsInTheBreakpointsList() throws Exception {
        // An adapter that takes no conditions: Edit Breakpoint… says so.
        FakeDebugAdapter.Session[] s = new FakeDebugAdapter.Session[1];
        DebugDisassemblyView view = stopWithDisassembly(s);
        int row = DisassemblyMemoryViews.DISASSEMBLY_BEFORE + 1;
        assertTrue(call(() -> {
            view.list().getSelectionModel().clearAndSelect(row);
            return view.toggleSelected();
        }));
        String at = call(() -> view.list().getItems().get(row).address());
        await(
                "set",
                () -> !s[0].instructionBreakpointSets.isEmpty()
                        && lastSet(s[0]).contains(at)
                        && call(() -> view.hasBreakpoint(at)));
        try {
            // Selected again with each try: the list may be read again (and its selection lost) under the test.
            await(
                    "Edit Breakpoint… on its row",
                    () -> call(() -> {
                        view.list().getSelectionModel().clearAndSelect(row);
                        return view.editSelected();
                    }));
            assertEquals(tr("status.debug.instructionConditionsUnsupported"), status());
        } finally {
            FxTestSupport.runOnFx(manager::stop);
            await("stopped", () -> !call(manager::isActive));
        }

        // One that takes both: the condition and the hit count are asked for, sent, and listed.
        adapter.conditionalBreakpoints = true;
        try {
            DebugDisassemblyView v = stopWithDisassembly(s);
            FakeDebugAdapter.Session session = s[0];
            assertTrue(call(() -> {
                v.list().getSelectionModel().clearAndSelect(row);
                return v.toggleSelected();
            }));
            String address = call(() -> v.list().getItems().get(row).address());
            // This session's own request: the view, shared by the sessions, may still show the last one's mark.
            await(
                    "set",
                    () -> !session.instructionBreakpointSets.isEmpty()
                            && lastSet(session).contains(address)
                            && call(() -> v.hasBreakpoint(address)));
            await(
                    "Edit Breakpoint… on its row",
                    () -> call(() -> {
                        v.list().getSelectionModel().clearAndSelect(row);
                        return v.editSelected();
                    }));
            await("the condition prompt", () -> call(() -> OverlayDriver.showing(fx.controller)));
            FxTestSupport.runOnFx(() -> OverlayDriver.answer(fx.controller, "count > 3"));
            await("the hit count prompt", () -> call(() -> OverlayDriver.showing(fx.controller)));
            FxTestSupport.runOnFx(() -> OverlayDriver.answer(fx.controller, ">= 2"));
            try {
                await(
                        "sent with them",
                        () -> !session.instructionBreakpointSets.isEmpty()
                                && "count > 3"
                                        .equals(session.instructionBreakpointSets
                                                .getLast()
                                                .getBreakpoints()[0]
                                                .getCondition()));
            } catch (AssertionError e) {
                throw new AssertionError(
                        e.getMessage() + "; sets " + session.instructionBreakpointSets.size()
                                + ", requests " + session.requests + ", status " + status()
                                + ", conditions " + call(manager::instructionConditions),
                        e);
            }
            assertEquals(
                    ">= 2",
                    session.instructionBreakpointSets
                            .getLast()
                            .getBreakpoints()[0]
                            .getHitCondition());
            assertEquals(
                    new DapModels.InstructionConditions("count > 3", ">= 2"),
                    call(() -> manager.instructionConditions().get(address)));
            // The adapter's answer marks the row's dot in the conditional colour. Not waited for before, the answer
            // could land after the removal below, and the view's conditional marks went untested in some runs.
            await(
                    "the row's dot in the conditional colour",
                    () -> call(() -> {
                        OverlayDriver.layOut(v.list());
                        return v.list().lookupAll(".debug-disassembly-breakpoint-conditional").stream()
                                .anyMatch(javafx.scene.Node::isVisible);
                    }));

            // The Breakpoints list has it, with what it asks; Remove takes it off.
            BreakpointsPicker picker = call(debug.breakpointMenus::breakpointsPicker);
            BreakpointsPicker.Entry entry = call(() -> picker.entries().stream()
                    .filter(e -> address.equals(e.instruction()))
                    .findFirst()
                    .orElseThrow());
            assertEquals(tr("debug.breakpoints.instruction", address), BreakpointsPicker.label(entry));
            String detail = BreakpointsPicker.detail(entry, null, null);
            assertTrue(detail.contains("count > 3") && detail.contains(">= 2"), detail);
            FxTestSupport.runOnFx(() -> picker.remove(entry));
            await("removed", () -> call(manager::instructionBreakpoints).isEmpty());
            await("the adapter told", () -> lastSet(session).isEmpty());
            assertTrue(call(() -> picker.entries().stream().noneMatch(e -> e.instruction() != null)));
        } finally {
            adapter.conditionalBreakpoints = false;
            FxTestSupport.runOnFx(manager::stop); // a failure above must not leave the next test a live session
            await("stopped", () -> !call(manager::isActive));
        }
    }

    /** Stops a new session at shelf.c and shows the Memory view at {@code x} (0x2000). */
    private FakeDebugAdapter.Session stoppedWithMemory() throws Exception {
        Path file = root.resolve("shelf.c");
        FxTestSupport.runOnFx(() -> fx.controller.fileWorkflows.openPath(file));
        run("debug.start");
        FakeDebugAdapter.Session session = adapter.awaitSession();
        session.awaitRequest("launch");
        await("running", () -> call(manager::state) == DapManager.State.RUNNING);
        session.stop(1, "breakpoint");
        await(
                "stopped",
                () -> call(manager::state) == DapManager.State.SUSPENDED
                        && !call(() -> debug.panel().callStack().isEmpty()));
        DebugMemoryView memory = call(() -> debug.panel().memoryView());
        DebugPanel.Actions actions = FxTestSupport.field(debug.panel(), "actions");
        FxTestSupport.runOnFx(() -> actions.viewMemory("x"));
        await(
                "the memory rows",
                () -> call(() -> !memory.rowList().getItems().isEmpty()
                        && memory.rowList().getItems().getFirst().startsWith("0x000000002000")));
        return session;
    }

    /**
     * The adapter's {@code memory} event (declared at {@code initialize}): the Memory view reads its page again when
     * the change falls on it — by address, or by offset from the same reference — and not when it falls elsewhere or
     * the view is not shown. An adapter that does not watch addresses has no Add Data Breakpoint….
     */
    @Test
    void aMemoryEventReadsTheShownPageAgainWhereItChanged() throws Exception {
        FakeDebugAdapter.Session session = stoppedWithMemory();
        try {
            assertEquals(Boolean.TRUE, session.initializeArgs.getSupportsMemoryEvent());
            int reads = session.memoryReads.size();
            session.memory("0x9000", 0, 16); // another page
            session.awaitDelivered();
            FxTestSupport.drainFx();
            assertEquals(reads, session.memoryReads.size(), "not on the page shown");

            session.memory("0x2000", 0x20, 4); // on it, by offset
            await("read again", () -> session.memoryReads.size() == reads + 1);
            session.memory("0x1f00", 0x100, 1); // on it, by address
            await("read again by address", () -> session.memoryReads.size() == reads + 2);

            run("debug.showDisassembly"); // the Memory view hidden: read when it is shown again
            int hidden = session.memoryReads.size();
            session.memory("0x2000", 0, 4);
            session.awaitDelivered();
            FxTestSupport.drainFx();
            assertEquals(hidden, session.memoryReads.size(), "not while hidden");
            run("debug.showMemory"); // shown again: read for the stop (and the next test starts from Memory)
            await("read on showing", () -> session.memoryReads.size() > hidden);

            // No supportsDataBreakpointBytes: Add Data Breakpoint… says why not.
            assertTrue(!call(manager::supportsDataBreakpointBytes));
            run(AddressWatches.COMMAND);
            assertEquals(tr("status.debug.noAddressWatch"), status());
        } finally {
            endSession();
        }
    }

    /**
     * Stops the session and leaves the Disassembly view shown and idle and the Memory view empty, as the tests that read
     * them from the start of a stop expect: a listing or page left from this session would be read as the next one's.
     */
    private void endSession() throws Exception {
        if (call(manager::isActive)) {
            FxTestSupport.runOnFx(manager::stop);
        }
        await("stopped", () -> !call(manager::isActive));
        run("debug.showDisassembly");
        FxTestSupport.runOnFx(() -> {
            debug.panel().memoryView().setMessage(tr("debugpanel.memory.idle"));
            debug.s().memoryReference = null; // nor is it read again at the next stop
            debug.s().memoryOffset = 0;
        });
    }

    /** Answers the Add Data Breakpoint prompts: the address, then the bytes. */
    private void watch(String address, String bytes) throws Exception {
        run(AddressWatches.COMMAND);
        await("the address prompt", () -> call(() -> OverlayDriver.showing(fx.controller)));
        FxTestSupport.runOnFx(() -> OverlayDriver.answer(fx.controller, address));
        await("the bytes prompt", () -> call(() -> OverlayDriver.showing(fx.controller)));
        assertEquals(String.valueOf(AddressWatches.DEFAULT_BYTES), call(() -> OverlayDriver.promptText(fx.controller)));
        FxTestSupport.runOnFx(() -> OverlayDriver.answer(fx.controller, bytes));
    }

    /** The data breakpoints the adapter was last given ({@code dataId/accessType}). */
    private static List<String> lastData(FakeDebugAdapter.Session session) {
        return session.dataBreakpoints.isEmpty() ? List.of() : session.dataBreakpoints.getLast();
    }

    /**
     * A data breakpoint by address (DAP 1.66 {@code dataBreakpointInfo} with {@code asAddress} and {@code bytes}),
     * where the adapter says {@code supportsDataBreakpointBytes}: from the Memory view's selected row, asked for its
     * size, sent with {@code setDataBreakpoints}, listed in Breakpoints and removed there. One the adapter cannot watch
     * or set is said; the next run starts with none (an address is this process's).
     */
    @Test
    void aDataBreakpointOnAnAddressIsAddedFromTheMemoryViewAndListed() throws Exception {
        adapter.dataBreakpointBytes = true;
        adapter.unwatchableAddress = "0x3000";
        adapter.unsettableWatch = "0x4000";
        try {
            FakeDebugAdapter.Session session = stoppedWithMemory();
            assertTrue(call(manager::supportsDataBreakpointBytes));
            DebugMemoryView memory = call(() -> debug.panel().memoryView());
            FxTestSupport.runOnFx(() -> memory.rowList().getSelectionModel().clearAndSelect(1));
            run(AddressWatches.COMMAND);
            await("the address prompt", () -> call(() -> OverlayDriver.showing(fx.controller)));
            assertEquals("0x2010", call(() -> OverlayDriver.promptText(fx.controller)), "the row's first byte");
            FxTestSupport.runOnFx(() -> OverlayDriver.answer(fx.controller, "0x2010"));
            await("the bytes prompt", () -> call(() -> OverlayDriver.showing(fx.controller)));
            FxTestSupport.runOnFx(() -> OverlayDriver.answer(fx.controller, "8"));
            await("set", () -> lastData(session).equals(List.of("mem:0x2010:8/WRITE")));
            var info = session.dataInfoRequests.getLast();
            assertEquals(Boolean.TRUE, info.getAsAddress());
            assertEquals(8, (int) info.getBytes());
            assertEquals("0x2010", info.getName());
            await(
                    "said",
                    () -> tr("status.debug.addressWatchAdded", 8, "0x2010").equals(status()));

            // The same bytes again: already watched, nothing sent.
            int sets = session.dataBreakpoints.size();
            watch("0x2010", "8");
            await(
                    "already",
                    () -> tr("status.debug.addressWatchExists", 8, "0x2010").equals(status()));
            assertEquals(sets, session.dataBreakpoints.size());

            // Not an address; not a size; an address the adapter cannot watch; one it does not set.
            run(AddressWatches.COMMAND);
            await("the address prompt", () -> call(() -> OverlayDriver.showing(fx.controller)));
            FxTestSupport.runOnFx(() -> OverlayDriver.answer(fx.controller, "zz"));
            await(
                    "bad address",
                    () -> tr("status.debug.addressWatchBadAddress", "zz").equals(status()));
            assertTrue(!call(() -> OverlayDriver.showing(fx.controller)), "no size asked for a bad address");
            run(AddressWatches.COMMAND);
            await("the address prompt", () -> call(() -> OverlayDriver.showing(fx.controller)));
            FxTestSupport.runOnFx(() -> OverlayDriver.answer(fx.controller, "0x2000"));
            await("the bytes prompt", () -> call(() -> OverlayDriver.showing(fx.controller)));
            FxTestSupport.runOnFx(() -> OverlayDriver.answer(fx.controller, "0"));
            await(
                    "bad size",
                    () -> tr("status.debug.addressWatchBadBytes", "0", AddressWatches.MAX_BYTES)
                            .equals(status()));
            watch("0x3000", "4");
            await(
                    "unwatchable",
                    () -> tr("status.debug.addressNotWatchableWhy", "0x3000", "Cannot watch an unmapped address")
                            .equals(status()));
            watch("0x4000", "4");
            await(
                    "not set",
                    () -> tr("status.debug.addressWatchNotSet", "0x4000", "no hardware watchpoint left")
                            .equals(status()));
            assertEquals(List.of("mem:0x2010:8/WRITE", "mem:0x4000:4/WRITE"), lastData(session));

            // The Breakpoints list has both; the unset one says so; Remove takes one off.
            BreakpointsPicker picker = call(debug.breakpointMenus::breakpointsPicker);
            List<BreakpointsPicker.Entry> listed = call(() ->
                    picker.entries().stream().filter(e -> e.watch() != null).toList());
            assertEquals(2, listed.size());
            assertEquals(tr("debug.breakpoints.addressWatch", 8, "0x2010"), BreakpointsPicker.label(listed.get(0)));
            assertTrue(call(() -> debug.addressWatches.isNotSet(listed.get(1).watch())));
            FxTestSupport.runOnFx(() -> picker.toggleEnabled(listed.get(0)));
            assertEquals(tr("status.debug.addressWatchNoOff"), status());
            FxTestSupport.runOnFx(() -> picker.remove(listed.get(1)));
            await("removed", () -> lastData(session).equals(List.of("mem:0x2010:8/WRITE")));
            assertEquals(1, call(() -> manager.addressWatches().size()));

            // A stop on it is called a data breakpoint's, not a field's.
            session.stop(1, "data breakpoint");
            await(
                    "the state line",
                    () -> "debugpanel.state.dataBreakpoint"
                            .equals(call(() -> FxTestSupport.<String>field(debug.panel(), "stoppedOnMember"))));

            // The next run starts with none.
            FxTestSupport.runOnFx(manager::stop);
            await("stopped", () -> !call(manager::isActive));
            FakeDebugAdapter.Session next = stoppedWithMemory();
            assertTrue(call(() -> manager.addressWatches().isEmpty()));
            assertTrue(next.dataBreakpoints.stream().allMatch(List::isEmpty), "no address sent to the next run");
        } finally {
            if (call(() -> OverlayDriver.showing(fx.controller))) {
                FxTestSupport.runOnFx(() -> OverlayDriver.dismiss(fx.controller)); // a prompt a failure left open
            }
            adapter.dataBreakpointBytes = false;
            adapter.unwatchableAddress = "";
            adapter.unsettableWatch = "";
            endSession();
        }
    }

    /** Opens Edit Bytes… on row {@code row} of the Memory view and answers it with {@code text}. */
    private void editRow(DebugMemoryView memory, int row, String text) throws Exception {
        FxTestSupport.runOnFx(() -> memory.rowList().getSelectionModel().clearAndSelect(row));
        run(DebugMemoryView.EDIT);
        await("the Edit Memory prompt", () -> call(() -> OverlayDriver.showing(fx.controller)));
        FxTestSupport.runOnFx(() -> OverlayDriver.answer(fx.controller, text));
    }

    @Test
    void memoryIsChangedFromTheMemoryViewOnlyWhereItDiffers() throws Exception {
        Path file = root.resolve("shelf.c");
        FxTestSupport.runOnFx(() -> fx.controller.fileWorkflows.openPath(file));
        run("debug.start");
        FakeDebugAdapter.Session session = adapter.awaitSession();
        session.awaitRequest("launch");
        await("running", () -> call(manager::state) == DapManager.State.RUNNING);
        session.stop(1, "breakpoint");
        await(
                "stopped",
                () -> call(manager::state) == DapManager.State.SUSPENDED
                        && !call(() -> debug.panel().callStack().isEmpty()));
        assertTrue(call(manager::supportsWriteMemory));
        DebugMemoryView memory = call(() -> debug.panel().memoryView());
        DebugPanel.Actions actions = FxTestSupport.field(debug.panel(), "actions");
        FxTestSupport.runOnFx(() -> actions.viewMemory("x"));
        await("the memory rows", () -> !call(() -> memory.rowList().getItems().isEmpty()));

        // The row's bytes in hex to start from; quoted text writes only the byte that changed, and the page is read
        // again (the frame's variables too).
        FxTestSupport.runOnFx(() -> memory.rowList().getSelectionModel().clearAndSelect(0));
        run(DebugMemoryView.EDIT);
        await("the Edit Memory prompt", () -> call(() -> OverlayDriver.showing(fx.controller)));
        assertEquals(
                "68 65 6c 6c 6f 00 00 00 00 00 00 00 00 00 00 00", call(() -> OverlayDriver.promptText(fx.controller)));
        int reads = session.memoryReads.size();
        long scopes = session.requests.stream().filter("scopes"::equals).count();
        FxTestSupport.runOnFx(() -> OverlayDriver.answer(fx.controller, "\"J\""));
        await("written", () -> session.memoryWrites.size() == 1);
        WriteMemoryArguments write = session.memoryWrites.getLast();
        assertEquals("0x2000", write.getMemoryReference());
        assertEquals(0, (int) write.getOffset());
        assertEquals("Sg==", write.getData(), "J alone");
        await(
                "read again",
                () -> session.memoryReads.size() > reads
                        && call(() -> memory.rowList().getItems().getFirst()).endsWith("Jello..........."));
        assertEquals(tr("status.debug.memoryWritten", 1, "0x2000"), status());
        await(
                "the variables again",
                () -> session.requests.stream().filter("scopes"::equals).count() > scopes);
        assertEquals(0, call(() -> memory.rowList().getSelectionModel().getSelectedIndex()), "still selected");

        // Hex in another row: from the first byte that differs to the last.
        editRow(memory, 1, "00 00 ff 00 7f");
        await("written again", () -> session.memoryWrites.size() == 2);
        assertEquals(18, (int) session.memoryWrites.getLast().getOffset());
        assertEquals("/wB/", session.memoryWrites.getLast().getData(), "ff 00 7f");
        await("read again", () -> call(() -> memory.rowList().getItems().get(1)).contains("00 00 ff 00 7f"));

        // The same bytes: nothing written. Not bytes, and too many: said, nothing written.
        editRow(memory, 1, "00 00 ff 00 7f");
        editRow(memory, 1, "zz");
        await("not bytes", () -> status().equals(tr("status.debug.memoryBadBytes", "zz")));
        int last = DebugMemoryView.PAGE / DebugMemoryView.ROW - 1;
        editRow(memory, last, "00".repeat(17));
        await(
                "too many",
                () -> status().equals(
                                tr("status.debug.memoryTooLong", 17, 16, String.format("0x%x", 0x2000 + last * 16))));
        assertEquals(2, session.memoryWrites.size());

        // An adapter that writes only some, and one that fails.
        adapter.writeMemoryPartly = true;
        try {
            editRow(memory, 2, "aa bb");
            await("partly", () -> status().equals(tr("status.debug.memoryWrittenPartly", 1, 2, "0x2020")));
            await(
                    "read again",
                    () -> call(() -> memory.rowList().getItems().get(2)).contains(" aa 00 "));
        } finally {
            adapter.writeMemoryPartly = false;
        }
        adapter.writeMemoryFails = true;
        try {
            editRow(memory, 3, "01");
            await("its failure", () -> status().contains("Cannot access memory"));
            assertTrue(status().startsWith(tr("status.debug.memoryWriteFailed", "0x2030", "")), status());
        } finally {
            adapter.writeMemoryFails = false;
        }
        int writes = session.memoryWrites.size();

        // The view moved to another page while the prompt was open: nothing written.
        FxTestSupport.runOnFx(() -> memory.rowList().getSelectionModel().clearAndSelect(0));
        run(DebugMemoryView.EDIT);
        await("the Edit Memory prompt", () -> call(() -> OverlayDriver.showing(fx.controller)));
        int pageReads = session.memoryReads.size();
        FxTestSupport.runOnFx(() -> memory.page(1));
        await("the next page", () -> session.memoryReads.size() > pageReads);
        FxTestSupport.runOnFx(() -> OverlayDriver.answer(fx.controller, "01"));
        await("moved on", () -> status().equals(tr("status.debug.memoryMovedOn")));
        assertEquals(writes, session.memoryWrites.size());

        // F2 and a double-click open it too; with no row selected the command says so.
        await("the page shown", () -> !call(() -> memory.rowList().getItems().isEmpty()));
        FxTestSupport.runOnFx(() -> {
            memory.rowList().getSelectionModel().clearAndSelect(0);
            Event.fireEvent(
                    memory.rowList(),
                    new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.F2, false, false, false, false));
        });
        await("F2's prompt", () -> call(() -> OverlayDriver.showing(fx.controller)));
        FxTestSupport.runOnFx(() -> OverlayDriver.dismiss(fx.controller));
        FxTestSupport.runOnFx(() -> memory.rowList().getSelectionModel().clearSelection());
        run(DebugMemoryView.EDIT);
        assertEquals(tr("status.list.selectRow"), status());

        // Once the program runs, there is nothing to change.
        MemoryEdits edits = FxTestSupport.field(debug, "memoryEdits");
        FxTestSupport.runOnFx(manager::resume);
        await("running", () -> call(manager::state) == DapManager.State.RUNNING);
        FxTestSupport.runOnFx(() -> edits.edit(memory, 0));
        assertEquals(tr("status.debug.noMemoryWrite"), status());
        FxTestSupport.runOnFx(manager::stop);
        await("stopped", () -> !call(manager::isActive));
    }

    @Test
    void anAdapterThatDoesNotDisassembleOrReadMemorySaysSo() throws Exception {
        adapter.lowLevel = false;
        try {
            Path file = root.resolve("shelf.c");
            FxTestSupport.runOnFx(() -> fx.controller.fileWorkflows.openPath(file));
            run("debug.start");
            FakeDebugAdapter.Session session = adapter.awaitSession();
            session.awaitRequest("launch");
            await("running", () -> call(manager::state) == DapManager.State.RUNNING);
            session.stop(1, "breakpoint");
            await(
                    "stopped",
                    () -> call(manager::state) == DapManager.State.SUSPENDED
                            && !call(() -> debug.panel().callStack().isEmpty()));
            DebugDisassemblyView disassembly = call(() -> debug.panel().disassemblyView());
            DebugMemoryView memory = call(() -> debug.panel().memoryView());
            run("debug.showDisassembly");
            assertEquals(tr("debugpanel.disassembly.unsupported"), placeholder(disassembly.list()));
            run("debug.showMemory");
            FxTestSupport.runOnFx(
                    () -> FxTestSupport.call(debug.lowLevel, "memoryGo", new Class<?>[] {String.class}, "0x10"));
            assertEquals(tr("debugpanel.memory.unsupported"), placeholder(memory.rowList()));
            DebugPanel.Actions actions = FxTestSupport.field(debug.panel(), "actions");
            assertTrue(!call(actions::canViewMemory), "no View Memory on a variable");
            run("debug.stepOverInstruction");
            assertEquals(tr("status.debug.noInstructionStepping"), status());
            assertTrue(!call(manager::supportsInstructionBreakpoints));
            InstructionBreakpoints instructions = FxTestSupport.field(debug, "instructionBreakpoints");
            FxTestSupport.runOnFx(
                    () -> instructions.toggle(new DapModels.Instruction("0x10", "", "nop", "", null, -1)));
            assertEquals(tr("status.debug.noInstructionBreakpoints"), status(), "no instruction breakpoints either");
            FxTestSupport.runOnFx(manager::stop);
            await("stopped", () -> !call(manager::isActive));
        } finally {
            adapter.lowLevel = true;
        }
    }
}
