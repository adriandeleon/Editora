package com.editora.project;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javafx.application.Platform;

import com.editora.dap.ConsoleEvaluation;
import com.editora.dap.DapManager;
import com.editora.dap.DapModels;
import com.editora.dap.FakeDebugAdapter;
import com.editora.i18n.Messages;
import com.editora.lsp.LspManager;
import com.editora.mcp.McpBridge;
import com.editora.testkit.Await;
import org.eclipse.lsp4j.debug.SetBreakpointsArguments;
import org.eclipse.lsp4j.debug.SourceBreakpoint;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A folder's debugger with no window (docs/ade-debugger.md §2a, §2b, §2c, §3c): a session against {@link
 * FakeDebugAdapter}, speaking real DAP over a loopback socket, fills its {@link DebugModel} at a stop, steps,
 * evaluates and ends; the folder's breakpoints reach the adapter at the start and after a change; the caps refuse
 * rather than end a session; and a stop, a failed launch, a lost adapter or the set's close each leave no session, no
 * lease and no count behind.
 */
@Tag("fx")
class FolderDebuggerTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        Messages.init("en");
        FxToolkit.registerPrimaryStage();
    }

    @TempDir
    Path dir;

    private FakeDebugAdapter adapter;
    private LspManager lsp;
    private FolderDebugger debugger;
    private final FakeBreakpoints store = new FakeBreakpoints();
    private final FolderDebugger.AppCap cap = new FolderDebugger.AppCap();
    private final List<String> leases = new CopyOnWriteArrayList<>();
    private final List<DapManager> managers = new CopyOnWriteArrayList<>();

    @BeforeEach
    void setUp() throws Exception {
        adapter = FakeDebugAdapter.javaDebug();
        lsp = new LspManager((f, d) -> {}, (t, m) -> {});
        debugger = new FolderDebugger(dir, new FolderDebugger.Setup() {
            private @Nullable DapManager template;

            @Override
            public DapManager manager() { // as the app makes them: sessions of one manager, which share its settings
                DapManager first = template;
                if (first == null) {
                    first = new DapManager(lsp);
                    first.configure(true, dir.resolve("no-plugin-here").toString());
                    template = first;
                }
                DapManager m = first.newSession();
                managers.add(m);
                return m;
            }

            @Override
            public FolderBreakpoints breakpoints() {
                return store;
            }

            @Override
            public AutoCloseable keepAlive() {
                leases.add("held");
                return () -> leases.add("released");
            }

            @Override
            public FolderDebugger.AppCap cap() {
                return cap;
            }
        });
    }

    @AfterEach
    void forgetAsTheAppDoes() {
        FolderDebugger.useForgetting(Duration.ofMinutes(30), (delay, check) -> {});
    }

    @AfterEach
    void tearDown() throws Exception {
        onFx(() -> {
            debugger.stopAll();
            return null;
        });
        adapter.close();
        lsp.shutdownAll();
    }

    // --- a session ------------------------------------------------------------------------------------

    @Test
    void aStopFillsTheModelAndTheSessionStepsEvaluatesAndEndsLeavingNothingBehind() throws Exception {
        DebugModel model = onFx(() -> debugger.start(attach("ShelfTest.py:12"), "bridge:1"));
        assertEquals(DebugModel.STARTING, onFx(model::state), "a session is starting from the moment it is asked");
        assertEquals(List.of("held"), leases, "the debugger leases the folder's services while a session lives");
        assertEquals(1, cap.live());
        assertSame(model, onFx(() -> debugger.startedBy("bridge:1")));
        assertNull(onFx(() -> debugger.startedBy("bridge:2")), "another chat's bridge started nothing");

        FakeDebugAdapter.Session session = adapter.awaitSession();
        session.awaitRequest("attach");
        session.frames = List.of(
                FakeDebugAdapter.Session.frame(
                        7, "Shelf.total", dir.resolve("shelf.py").toString(), 42),
                FakeDebugAdapter.Session.frame(
                        8, "test_total", dir.resolve("test_shelf.py").toString(), 12));
        session.variables.put(
                FakeDebugAdapter.Session.LOCALS,
                List.of(
                        FakeDebugAdapter.Session.variable("count", "3", 0),
                        FakeDebugAdapter.Session.variable("items", "[1, 2]", 0)));
        session.stop(1, "breakpoint");
        await("the stop with its variables", () -> {
            McpBridge.DebugState s = model.snapshot(50);
            return "SUSPENDED".equals(s.state()) && s.variables().size() == 3;
        });

        McpBridge.DebugState s = onFx(() -> model.snapshot(50));
        assertEquals(2, s.frames().size());
        assertEquals("Shelf.total", s.frames().get(0).name());
        assertEquals(42, s.frames().get(0).line());
        assertEquals(7, s.selectedFrame(), "the top frame is the one shown");
        assertEquals(
                List.of(
                        new McpBridge.Variable(0, "Locals", "", ""),
                        new McpBridge.Variable(1, "count", "", "3"),
                        new McpBridge.Variable(1, "items", "", "[1, 2]")),
                s.variables());
        assertEquals(2, onFx(() -> model.snapshot(2)).variables().size(), "a snapshot keeps to the rows asked for");
        assertTrue(onFx(model::stopStamp) > onFx(model::startStamp), "the stop is stamped after the start");

        CompletableFuture<ConsoleEvaluation> answer = new CompletableFuture<>();
        onFx(() -> {
            model.evaluate("count * 2", answer::complete, why -> answer.completeExceptionally(new AssertionError(why)));
            return null;
        });
        assertEquals("val(count * 2)", answer.get(10, TimeUnit.SECONDS).text());

        assertTrue(onFx(model::stepOver));
        session.awaitRequest("next");

        onFx(() -> {
            model.stop();
            return null;
        });
        await("the end", model::ended);
        assertTrue(onFx(debugger::sessions).isEmpty());
        assertEquals(List.of("held", "released"), leases, "the lease goes with the last session");
        assertEquals(0, cap.live());
        assertFalse(onFx(model::stepOver), "an ended session takes no step");
    }

    /** Each step and Continue go to the adapter only while paused, and each new stop is told with a newer stamp. */
    @Test
    void stepsIntoOutAndContinueEachRunFromAStop() throws Exception {
        DebugModel model = onFx(() -> debugger.start(attach("ShelfTest.py:12"), "bridge:1"));
        FakeDebugAdapter.Session session = adapter.awaitSession();
        session.awaitRequest("attach");
        session.frames = List.of(FakeDebugAdapter.Session.frame(
                7, "total", dir.resolve("shelf.py").toString(), 4));
        List<org.eclipse.lsp4j.debug.Variable> many = new ArrayList<>();
        for (int i = 0; i < DebugModel.VARIABLE_ROWS + 10; i++) {
            many.add(FakeDebugAdapter.Session.variable("v" + i, Integer.toString(i), 0));
        }
        many.get(0).setType("int");
        session.variables.put(FakeDebugAdapter.Session.LOCALS, many);
        long last = 0;
        for (String step : List.of("stepIn", "stepOut", "continue")) {
            session.stop(1, "step");
            long before = last;
            await("a stop after " + step, () -> "SUSPENDED".equals(model.state()) && model.stopStamp() > before);
            last = onFx(model::stopStamp);
            assertEquals("step", onFx(model::stopReason));
            await("the stop's rows", () -> model.snapshot(500).variables().size() == DebugModel.VARIABLE_ROWS);
            List<McpBridge.Variable> rows = onFx(() -> model.snapshot(500)).variables();
            assertEquals(new McpBridge.Variable(1, "v0", "int", "0"), rows.get(1), "a row keeps its type");
            assertEquals(
                    "v" + (DebugModel.VARIABLE_ROWS - 2),
                    rows.get(rows.size() - 1).name(),
                    "the scope's row and the first variables, up to the cap");
            boolean took = onFx(() -> switch (step) {
                case "stepIn" -> model.stepInto();
                case "stepOut" -> model.stepOut();
                default -> model.resume();
            });
            assertTrue(took, step);
            session.awaitRequest(step);
            await("running after " + step, () -> !"SUSPENDED".equals(model.state()));
            assertFalse(onFx(model::stepInto), "no step while it runs");
            assertFalse(onFx(model::stepOut));
            assertFalse(onFx(model::resume));
        }
        onFx(() -> {
            model.stop();
            return null;
        });
        await("the end", model::ended);
    }

    @Test
    void controlsAndEvaluateAreRefusedWhileTheProgramRuns() throws Exception {
        DebugModel model = onFx(() -> debugger.start(attach("app.py:1"), FolderDebugger.USER));
        adapter.awaitSession().awaitRequest("attach");
        await("running", () -> "RUNNING".equals(model.state()));
        assertFalse(onFx(model::resume));
        assertFalse(onFx(model::stepInto));
        List<String> refused = new ArrayList<>();
        onFx(() -> {
            model.evaluate("x", e -> refused.add("answered"), refused::add);
            return null;
        });
        assertEquals(List.of("The program is not paused: evaluate needs a paused frame."), refused);
    }

    // --- breakpoints ----------------------------------------------------------------------------------

    @Test
    void theStoredBreakpointsAreSentAtTheStartAndAChangeReachesTheLiveSession() throws Exception {
        Path shelf = Files.writeString(dir.resolve("shelf.py"), "a = 1\nb = 2\nc = 3\n");
        store.put(shelf, 1);
        DebugModel model = onFx(() -> debugger.start(attach("shelf.py:2"), "bridge:1"));
        FakeDebugAdapter.Session session = adapter.awaitSession();
        session.awaitRequest("setBreakpoints");
        assertEquals(List.of(2), lines(last(session, shelf)), "the store's breakpoint, as DAP's 1-based line");
        assertEquals(1, store.watchers.size(), "a live session watches the folder's breakpoints");

        store.put(shelf, 2); // set elsewhere: an IDE window, another chat
        store.changed(shelf);
        session.awaitRequests("setBreakpoints", 2);
        assertEquals(List.of(2, 3), lines(last(session, shelf)));

        store.clear(shelf);
        store.changed(null); // several files: every file's set again, an emptied one with none
        session.awaitRequests("setBreakpoints", 3);
        assertEquals(List.of(), lines(last(session, shelf)));

        onFx(() -> {
            model.stop();
            return null;
        });
        await("the end", model::ended);
        assertTrue(store.watchers.isEmpty(), "nothing watches the store once no session lives");
    }

    @Test
    void twoSessionsOfAFolderEachGetItsBreakpointsAndEachChange() throws Exception {
        try (FakeDebugAdapter second = FakeDebugAdapter.javaDebug()) {
            Path shelf = Files.writeString(dir.resolve("shelf.py"), "a = 1\nb = 2\nc = 3\n");
            store.put(shelf, 0);
            DebugModel a = onFx(() -> debugger.start(attach("a", adapter), "bridge:1"));
            FakeDebugAdapter.Session first = adapter.awaitSession();
            first.awaitRequest("setBreakpoints");
            DebugModel b = onFx(() -> debugger.start(attach("b", second), "bridge:2"));
            FakeDebugAdapter.Session other = second.awaitSession();
            other.awaitRequest("setBreakpoints");
            // The managers share one supplier (DapManager.newSession): the second start must not leave the first
            // session answering from a set that is no longer the folder's.
            assertEquals(List.of(1), lines(last(first, shelf)));
            assertEquals(List.of(1), lines(last(other, shelf)));

            store.put(shelf, 2);
            store.changed(shelf);
            first.awaitRequests("setBreakpoints", 2);
            other.awaitRequests("setBreakpoints", 2);
            assertEquals(List.of(1, 3), lines(last(first, shelf)));
            assertEquals(List.of(1, 3), lines(last(other, shelf)));
            assertEquals(2, onFx(debugger::sessions).size());
            assertSame(b, onFx(debugger::focused), "the newest session is the folder's focused one");
            assertSame(a, onFx(() -> debugger.startedBy("bridge:1")));
        }
    }

    @Test
    void aSuspensionReadsAsAStopOnlyOnceItsStackHasCome() throws Exception {
        DapManager dap = new DapManager(lsp);
        DebugModel model = onFx(() -> new DebugModel(dir, "bridge:1", "t", dap, m -> {}));
        onFx(() -> {
            model.onState(DapManager.State.RUNNING);
            // The manager can say SUSPENDED before the stopped event's stack: a reader that took that for the stop
            // (debug_test waits for SUSPENDED and a new stop stamp) would describe an empty frame.
            model.onState(DapManager.State.SUSPENDED);
            assertEquals("RUNNING", model.state(), "no stop until its stack has come");
            model.onStopped(1, "breakpoint", List.of());
            assertEquals("SUSPENDED", model.state());
            model.onState(DapManager.State.RUNNING);
            model.onState(DapManager.State.SUSPENDED);
            assertEquals("RUNNING", model.state(), "a step's suspension waits for its own stack too");
            return null;
        });
        dap.shutdown();
    }

    // --- caps -------------------------------------------------------------------------------------------

    @Test
    void aFolderStartsAtMostFourSessionsAndEndsNoneToMakeRoom() throws Exception {
        List<DebugModel> started = new ArrayList<>();
        for (int i = 0; i < FolderDebugger.MAX_PER_FOLDER; i++) {
            int n = i;
            started.add(onFx(() -> debugger.start(waiting("t" + n), "bridge:" + n)));
        }
        IllegalStateException refused =
                assertThrows(IllegalStateException.class, () -> onFx(() -> debugger.start(waiting("t5"), "bridge:9")));
        assertTrue(refused.getMessage().contains("already has 4 debug sessions"), refused.getMessage());
        assertEquals(4, onFx(debugger::sessions).size());
        assertTrue(started.stream().noneMatch(DebugModel::ended), "no session was ended to make room");
        assertEquals(4, cap.live());
        assertEquals(List.of("held"), leases, "one lease for all the folder's sessions");
    }

    @Test
    void theAppCountsEightLiveSessionsAndGivesBackWhatEnds() {
        FolderDebugger.AppCap app = new FolderDebugger.AppCap();
        for (int i = 0; i < FolderDebugger.AppCap.MAX; i++) {
            assertTrue(app.take());
        }
        assertFalse(app.take(), "the ninth is refused");
        app.give();
        assertTrue(app.take(), "a session that ended makes room");
        for (int i = 0; i < 20; i++) {
            app.give();
        }
        assertEquals(0, app.live(), "never below none");
    }

    // --- endings that leave nothing behind --------------------------------------------------------------

    @Test
    void aLaunchThatFailsEndsWithItsReasonAndReleasesEverything() throws Exception {
        DebugLaunch failing = new DebugLaunch() {
            @Override
            public String label() {
                return "ShelfTest.java:12";
            }

            @Override
            public @Nullable Runnable start(DapManager dap, Consumer<String> failed) {
                Thread.ofVirtual().start(() -> failed.accept("The test run ended before its JVM waited."));
                return null;
            }
        };
        DebugModel model = onFx(() -> debugger.start(failing, "bridge:1"));
        await("the failure", model::ended);
        assertEquals("The test run ended before its JVM waited.", onFx(model::endReason));
        assertEquals("TERMINATED", onFx(model::state));
        assertTrue(onFx(model::console).contains("[error] The test run ended before its JVM waited."));
        assertTrue(onFx(debugger::sessions).isEmpty());
        assertEquals(List.of("held", "released"), leases);
        assertEquals(0, cap.live());
    }

    @Test
    void stoppingBeforeTheProgramStartedEndsWhatTheLaunchStarted() throws Exception {
        List<String> owner = new CopyOnWriteArrayList<>();
        DebugLaunch build = new DebugLaunch() {
            @Override
            public String label() {
                return "ShelfTest.java:12";
            }

            @Override
            public @Nullable Runnable start(DapManager dap, Consumer<String> failed) {
                owner.add("build started");
                return () -> owner.add("build stopped"); // a build still forking the test JVM
            }
        };
        DebugModel model = onFx(() -> debugger.start(build, "bridge:1"));
        await("the launch", () -> owner.contains("build started")); // after the breakpoints were read
        onFx(() -> {
            model.stop();
            return null;
        });
        await("the end", model::ended);
        assertEquals(
                List.of("build started", "build stopped"), owner, "Stop ends the build that would have forked the JVM");
        assertEquals("Stopped before the program started.", onFx(model::endReason));
        assertEquals(List.of("held", "released"), leases);
    }

    @Test
    void aLaunchThatFailsBeforeItReturnsStillEndsWhatItStarted() throws Exception {
        List<String> owner = new CopyOnWriteArrayList<>();
        DebugLaunch failsAtOnce = new DebugLaunch() {
            @Override
            public String label() {
                return "test_shelf.py:3";
            }

            @Override
            public @Nullable Runnable start(DapManager dap, Consumer<String> failed) {
                failed.accept("debugpy is not installed."); // on the FX thread, before start returns
                return () -> owner.add("stopped");
            }
        };
        DebugModel model = onFx(() -> debugger.start(failsAtOnce, "bridge:1"));
        await("the failure", model::ended);
        await("what it started ended", () -> owner.contains("stopped"));
        assertEquals(List.of("stopped"), owner, "once");
        assertEquals(List.of("held", "released"), leases);
    }

    @Test
    void anAdapterThatGoesAwayEndsTheSession() throws Exception {
        DebugModel model = onFx(() -> debugger.start(attach("app.py:1"), "bridge:1"));
        FakeDebugAdapter.Session session = adapter.awaitSession();
        session.awaitRequest("attach");
        await("running", () -> "RUNNING".equals(model.state()));
        session.dropConnection();
        await("the end", model::ended);
        assertTrue(onFx(debugger::sessions).isEmpty());
        assertEquals(List.of("held", "released"), leases);
        assertEquals(0, cap.live());
    }

    @Test
    void closingTheSetEndsEverySessionAndRefusesNewOnes() throws Exception {
        DebugModel model = onFx(() -> debugger.start(attach("app.py:1"), "bridge:1"));
        adapter.awaitSession().awaitRequest("attach");
        debugger.close(); // the set's idle close or app exit, off the FX thread
        await("the end", model::ended);
        assertEquals(0, cap.live());
        IllegalStateException refused =
                assertThrows(IllegalStateException.class, () -> onFx(() -> debugger.start(waiting("t"), "bridge:1")));
        assertEquals("The folder's services have closed.", refused.getMessage());
    }

    @Test
    void projectServicesBuildTheDebuggerOnFirstUseAndRefuseWithoutAFactory() {
        ProjectServices without = ProjectServicesRegistry.newServices(dir);
        assertNull(without.debuggerIfBuilt());
        IllegalStateException refused = assertThrows(IllegalStateException.class, without::debugger);
        assertTrue(refused.getMessage().startsWith("No debugger for"), refused.getMessage());

        List<ProjectServices> built = new ArrayList<>();
        ProjectServices with = new ProjectServices(dir, com.editora.git.GitService::new, null, null, null, services -> {
            built.add(services);
            return debuggerSetupForBuildOnly();
        });
        assertNull(with.debuggerIfBuilt(), "nothing is built before the first debug action");
        FolderDebugger first = with.debugger();
        assertSame(first, with.debugger());
        assertSame(first, with.debuggerIfBuilt());
        assertEquals(List.of(with), built);
        with.close();
        assertNull(with.debuggerIfBuilt());
    }

    // --- the forgotten-session rule (decision 8) ---------------------------------------------------------

    /**
     * A session paused 30 minutes with nobody acting on it, reading it or showing it ends, and says why; one a pane
     * shows, or one read since, is left to run; each new stop arms one check, however many changes follow it.
     */
    @Test
    void aSessionPausedHalfAnHourWithNobodyLookingEndsAndSaysWhy() throws Exception {
        List<Runnable> checks = new CopyOnWriteArrayList<>();
        List<Duration> delays = new CopyOnWriteArrayList<>();
        FolderDebugger.useForgetting(Duration.ofMinutes(30), (delay, check) -> {
            delays.add(delay);
            checks.add(check);
        });
        long[] now = {0};
        List<@Nullable DebugModel> ended = new CopyOnWriteArrayList<>();
        Runnable unwatch = onFx(() -> debugger.watch(() -> {
            DebugModel gone = debugger.lastEnded();
            if (gone != null) {
                ended.add(gone);
            }
        }));
        DebugModel model = onFx(() -> {
            DebugModel m = debugger.start(attach("ShelfTest.py:12"), "bridge:1");
            m.useClock(() -> now[0]);
            return m;
        });
        FakeDebugAdapter.Session session = adapter.awaitSession();
        session.awaitRequest("attach");
        session.frames = List.of(FakeDebugAdapter.Session.frame(
                7, "total", dir.resolve("shelf.py").toString(), 4));
        session.stop(1, "breakpoint");
        await(
                "the stop",
                () -> "SUSPENDED".equals(model.state()) && !model.frames().isEmpty());
        await("its check is armed", () -> checks.size() == 1);
        assertEquals(Duration.ofMinutes(30), delays.get(0));
        session.output("progress\n", "stdout"); // a change after the stop arms nothing more
        await("the output", () -> model.console().contains("progress"));
        assertEquals(1, checks.size(), "one check per stop");

        // Shown in a pane the whole time: it is looked at, and waits again.
        now[0] = Duration.ofMinutes(31).toNanos();
        onFx(() -> {
            model.view(true);
            checks.get(0).run();
            return null;
        });
        assertFalse(onFx(model::ended), "a pane shows it");
        assertEquals(2, checks.size(), "it waits again");

        // The pane let it go and the agent read it 10 minutes ago: 20 more minutes.
        onFx(() -> {
            model.view(false);
            return null;
        });
        now[0] += Duration.ofMinutes(20).toNanos();
        onFx(() -> {
            model.snapshot(5); // a debug tool's read 10 minutes before the check
            return null;
        });
        now[0] += Duration.ofMinutes(10).toNanos();
        onFx(() -> {
            checks.get(1).run();
            return null;
        });
        assertFalse(onFx(model::ended), "read 10 minutes ago");
        assertEquals(Duration.ofMinutes(20), delays.get(2), "the rest of the half hour");

        now[0] += Duration.ofMinutes(20).toNanos();
        onFx(() -> {
            checks.get(2).run();
            return null;
        });
        await("the forgotten session ends", model::ended);
        assertTrue(onFx(model::forgotten));
        assertTrue(
                onFx(model::console).stream().anyMatch(l -> l.contains("30 minutes with nobody looking")),
                onFx(model::console).toString());
        assertTrue(onFx(debugger::sessions).isEmpty());
        await("the watcher heard which one ended", () -> ended.contains(model));
        assertNull(onFx(debugger::lastEnded), "only while the end is told");
        onFx(() -> {
            unwatch.run();
            return null;
        });
    }

    /** A Python session takes no hot code replace: an agent's write of a Java file leaves it as it runs. */
    @Test
    void aWrittenJavaFileLeavesASessionThatCannotReplaceCodeAlone() throws Exception {
        DebugModel model = onFx(() -> debugger.start(attach("ShelfTest.py:12"), "bridge:1"));
        FakeDebugAdapter.Session session = adapter.awaitSession();
        session.awaitRequest("attach");
        await("running", () -> "RUNNING".equals(model.state()));
        onFx(() -> {
            debugger.sourceWritten(dir.resolve("Shelf.java"), DapManager.CodeReplaceMode.MANUAL);
            debugger.sourceWritten(dir.resolve("Shelf.java"), DapManager.CodeReplaceMode.AUTO);
            return null;
        });
        assertFalse(onFx(model::codeChangesWaiting));
        assertNull(onFx(model::takeCodeReplaceNote));
        assertFalse(session.requests.contains("redefineClasses"));
    }

    // --- harness --------------------------------------------------------------------------------------

    /** A launch that attaches to {@link #adapter} as a debugpy listening for a debugger. */
    private DebugLaunch attach(String label) {
        return attach(label, adapter);
    }

    /** A launch that attaches to {@code to} as a debugpy listening for a debugger. */
    private DebugLaunch attach(String label, FakeDebugAdapter to) {
        return new DebugLaunch() {
            @Override
            public String label() {
                return label;
            }

            @Override
            public @Nullable Runnable start(DapManager dap, Consumer<String> failed) {
                dap.startPythonAttach(dir, "localhost", to.port());
                return null;
            }
        };
    }

    /** A launch that never gets as far as the manager: its session stays starting. */
    private static DebugLaunch waiting(String label) {
        return new DebugLaunch() {
            @Override
            public String label() {
                return label;
            }

            @Override
            public @Nullable Runnable start(DapManager dap, Consumer<String> failed) {
                return null;
            }
        };
    }

    private static FolderDebugger.Setup debuggerSetupForBuildOnly() {
        return new FolderDebugger.Setup() {
            @Override
            public DapManager manager() {
                throw new UnsupportedOperationException();
            }

            @Override
            public FolderBreakpoints breakpoints() {
                return new FakeBreakpoints();
            }

            @Override
            public AutoCloseable keepAlive() {
                return () -> {};
            }
        };
    }

    private static SetBreakpointsArguments last(FakeDebugAdapter.Session session, Path file) {
        SetBreakpointsArguments found = null;
        for (SetBreakpointsArguments a : session.breakpoints) {
            if (file.toString().equals(a.getSource().getPath())) {
                found = a;
            }
        }
        if (found == null) {
            throw new AssertionError("no setBreakpoints for " + file);
        }
        return found;
    }

    private static List<Integer> lines(SetBreakpointsArguments args) {
        SourceBreakpoint[] bps = args.getBreakpoints() == null ? new SourceBreakpoint[0] : args.getBreakpoints();
        return Arrays.stream(bps).map(SourceBreakpoint::getLine).toList();
    }

    /** Waits until {@code condition}, read on the FX thread, holds. */
    private static void await(String what, BooleanSupplier condition) throws InterruptedException {
        Await.until(
                () -> {
                    try {
                        return onFx(condition::getAsBoolean);
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                },
                what,
                Duration.ofSeconds(20));
    }

    private static <T> T onFx(Supplier<T> task) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(task.get());
            } catch (Throwable t) {
                result.completeExceptionally(t);
            }
        });
        try {
            return result.get(20, TimeUnit.SECONDS);
        } catch (java.util.concurrent.ExecutionException e) {
            if (e.getCause() instanceof RuntimeException r) {
                throw r;
            }
            throw e;
        }
    }

    /** The folder's breakpoints as a map: line indexes (0-based) by file. */
    static final class FakeBreakpoints implements FolderBreakpoints {
        final Map<Path, List<Integer>> lines = new ConcurrentHashMap<>();
        final List<Consumer<@Nullable Path>> watchers = new CopyOnWriteArrayList<>();

        void put(Path file, int index) {
            lines.compute(file, (f, now) -> {
                List<Integer> next = new ArrayList<>(now == null ? List.of() : now);
                next.add(index);
                return List.copyOf(next);
            });
        }

        void clear(Path file) {
            lines.remove(file);
        }

        void changed(@Nullable Path file) {
            watchers.forEach(w -> w.accept(file));
        }

        @Override
        public List<DapModels.FileBreakpoints> forAdapter() {
            List<DapModels.FileBreakpoints> out = new ArrayList<>();
            lines.keySet().forEach(f -> out.add(of(f)));
            return out;
        }

        @Override
        public DapModels.FileBreakpoints of(Path file) {
            List<DapModels.LineBreakpoint> bps = new ArrayList<>();
            for (int i : lines.getOrDefault(file, List.of())) {
                bps.add(new DapModels.LineBreakpoint(i, null, null, null, 0));
            }
            return new DapModels.FileBreakpoints(file, bps);
        }

        @Override
        public List<Line> list(@Nullable Path file) {
            List<Line> out = new ArrayList<>();
            lines.forEach((f, ls) -> {
                if (file == null || file.equals(f)) {
                    ls.forEach(i -> out.add(new Line(f, i + 1, true, "")));
                }
            });
            return out;
        }

        @Override
        public @Nullable String set(Path file, int line) {
            put(file, line - 1);
            return null;
        }

        @Override
        public boolean remove(Path file, int line) {
            return false;
        }

        @Override
        public Runnable watch(Consumer<@Nullable Path> changed) {
            watchers.add(changed);
            return () -> watchers.remove(changed);
        }
    }
}
