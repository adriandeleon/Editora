package com.editora.dap;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import javafx.application.Platform;

import com.editora.i18n.Messages;
import org.eclipse.lsp4j.debug.Capabilities;
import org.eclipse.lsp4j.debug.CapabilitiesEventArguments;
import org.eclipse.lsp4j.debug.EvaluateResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link InspectionRequests}: what the Debug window gets for each question about a stopped program — with no
 * session, from a live one, when the adapter refuses, times out or answers nothing, and when the session (or the
 * stop) moved on before the answer came. The adapter is {@link FakeDebugAdapter} over a real loopback socket; the
 * manager's session state is set directly, as the session would have left it.
 *
 * <p>A dropped answer is witnessed, not waited out: every reply the manager hands the FX thread passes through its
 * callback wrapper, which counts it down once it has run.
 */
@Tag("fx")
class InspectionRequestsFxTest {

    private static final long WAIT_SECONDS = 10;

    @BeforeAll
    static void bootToolkit() throws Exception {
        Messages.init("en"); // the refusals are shown in the UI's language
        FxToolkit.registerPrimaryStage();
    }

    private FakeDebugAdapter adapter;
    private FakeDebugAdapter.Session session;
    private DapClient client;
    private DapManager dap;
    private InspectionRequests inspect;
    private final List<String> errors = new CopyOnWriteArrayList<>();

    /** Counted down after each FX reply wrapped while it is set (see {@link #dropped}). */
    private volatile CountDownLatch watching;

    private static final DapClient.Host QUIET = new DapClient.Host() {
        @Override
        public void onStopped(int threadId, String reason) {}

        @Override
        public void onContinued() {}

        @Override
        public void onOutput(String text, String category) {}

        @Override
        public void onTerminated() {}

        @Override
        public void onError(String message) {}
    };

    @BeforeEach
    void setUp() throws Exception {
        adapter = new FakeDebugAdapter(false);
        adapter.loadedSources = List.of(FakeDebugAdapter.Session.source("gen.js", "", 5));
        adapter.modules = List.of(FakeDebugAdapter.Session.module("1", "libc.so", "/lib/libc.so", "loaded"));
        adapter.delayedStackTraceLoading = true; // it pages the stack, as moreFrames asks
        client = new DapClient(QUIET);
        client.connect(adapter.port(), "python").get(WAIT_SECONDS, TimeUnit.SECONDS);
        session = adapter.awaitSession();
        // The client answers the adapter's initialized event with configurationDone: settled before a test asks.
        assertTrue(session.configured.await(WAIT_SECONDS, TimeUnit.SECONDS));

        dap = new DapManager(null);
        dap.setListener(new DapManager.Listener() {
            @Override
            public void onState(DapManager.State state) {}

            @Override
            public void onStopped(int threadId, String reason, List<DapModels.StackFrameInfo> frames) {}

            @Override
            public void onOutput(String text, String category) {}

            @Override
            public void onError(String message) {
                errors.add(message);
            }
        });
        dap.setCallbackWrapper(r -> {
            CountDownLatch w = watching;
            return () -> {
                try {
                    r.run();
                } finally {
                    if (w != null) {
                        w.countDown();
                    }
                }
            };
        });
        dap.client = client;
        dap.sessionLanguage = "python"; // not java-debug: no string repair
        dap.state = DapManager.State.SUSPENDED;
        inspect = new InspectionRequests(dap);
    }

    @AfterEach
    void tearDown() throws Exception {
        CompletableFuture<EvaluateResponse> gate = adapter.evaluateGate;
        if (gate != null) {
            gate.complete(null);
        }
        client.dispose();
        adapter.close();
    }

    // --- harness --------------------------------------------------------------------------------------------

    private static void onFx(Runnable r) throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                r.run();
                done.complete(null);
            } catch (Throwable t) {
                done.completeExceptionally(t);
            }
        });
        done.get(WAIT_SECONDS, TimeUnit.SECONDS);
    }

    /** Asks on the FX thread and waits for the answer (which may be null). */
    private <T> T answer(Consumer<Consumer<T>> request) throws Exception {
        return answer(request, () -> {});
    }

    /** As {@link #answer(Consumer)}, running {@code then} in the same FX turn as the request: before any reply. */
    private <T> T answer(Consumer<Consumer<T>> request, Runnable then) throws Exception {
        AtomicReference<T> got = new AtomicReference<>();
        CountDownLatch called = new CountDownLatch(1);
        onFx(() -> {
            request.accept(v -> {
                got.set(v);
                called.countDown();
            });
            then.run();
        });
        assertTrue(called.await(WAIT_SECONDS, TimeUnit.SECONDS), "no answer came");
        return got.get();
    }

    /**
     * Asks on the FX thread, runs {@code then} in the same turn (the session or stop moves on), waits until
     * {@code replies} replies have reached the FX thread, and says whether the callback was called.
     */
    private <T> boolean dropped(Consumer<Consumer<T>> request, Runnable then, int replies) throws Exception {
        AtomicBoolean called = new AtomicBoolean();
        CountDownLatch witness = new CountDownLatch(replies);
        watching = witness;
        try {
            onFx(() -> {
                request.accept(v -> called.set(true));
                then.run();
            });
            assertTrue(witness.await(WAIT_SECONDS, TimeUnit.SECONDS), "the reply never reached the FX thread");
        } finally {
            watching = null;
        }
        return !called.get();
    }

    private <T> boolean dropped(Consumer<Consumer<T>> request) throws Exception {
        return dropped(request, this::sessionEnds, 1);
    }

    /** The session the request was made in is gone: the manager has another (or none). */
    private void sessionEnds() {
        dap.client = null;
    }

    /** Capabilities the adapter announces later (DAP's {@code capabilities} event). */
    private void announce(Consumer<Capabilities> set) {
        Capabilities c = new Capabilities();
        set.accept(c);
        CapabilitiesEventArguments args = new CapabilitiesEventArguments();
        args.setCapabilities(c);
        client.capabilities(args);
    }

    private static EvaluateResponse noResult() {
        return new org.eclipse.lsp4j.jsonrpc.json.MessageJsonHandler(java.util.Map.of())
                .getGson()
                .fromJson("{\"variablesReference\":0}", EvaluateResponse.class);
    }

    private DapModels.VariableInfo row(String name, String value) {
        return new DapModels.VariableInfo(name, value, "int", 0, 0, 0, false);
    }

    // --- no session -------------------------------------------------------------------------------------------

    @Test
    void withNoSessionEveryQuestionIsAnsweredEmptyAtOnce() throws Exception {
        dap.client = null;
        DapModels.LoadedSource src = new DapModels.LoadedSource("gen.js", "", null, 5, null);
        DapModels.VariableInfo row = row("n", "1");

        assertEquals(List.of(), this.<List<DapModels.LoadedSource>>answer(inspect::loadedSources));
        assertEquals(List.of(), this.<List<DapModels.ModuleInfo>>answer(inspect::modules));
        assertEquals(
                List.of(),
                this.<List<DapModels.BreakpointStatus>>answer(
                        cb -> inspect.updateReferenceBreakpoints(src, List.of(), cb)));
        assertNull(this.<String>answer(cb -> inspect.sourceContent(src, cb)));
        assertEquals(List.of(), this.<List<DapModels.ThreadStack>>answer(inspect::threadStacks));
        assertEquals(List.of(), this.<List<DapModels.StackFrameInfo>>answer(cb -> inspect.stackTrace(7, cb)));
        assertSame(DapModels.StackPage.EMPTY, this.<DapModels.StackPage>answer(cb -> inspect.moreFrames(7, 1, cb)));
        assertEquals(List.of(), this.<List<DapModels.ScopeInfo>>answer(cb -> inspect.scopes(1, cb)));
        assertEquals(List.of(), this.<List<DapModels.VariableInfo>>answer(cb -> inspect.variables(1, null, 0, 0, cb)));
        assertNull(this.<List<DapModels.VariableInfo>>answer(cb -> inspect.consoleVariables(null, 5, cb)));
        assertSame(row, this.<DapModels.VariableInfo>answer(cb -> inspect.loadValue(row, cb)));
        assertEquals(
                ConsoleEvaluation.value(""),
                this.<ConsoleEvaluation>answer(cb -> inspect.evaluate("x", 1, "repl", cb)));
        assertEquals(
                new DapModels.EvalResult("", 0, null),
                this.<DapModels.EvalResult>answer(cb -> inspect.evaluateFull("x", 1, "watch", cb)));
        assertNull(this.<String>answer(cb -> inspect.evaluateHover("x", 1, cb)));
        assertEquals(0, dap.consoleEvaluations, "nothing was asked, nothing is running");
    }

    @Test
    void withNoSessionNothingIsSetAndNothingIsSaid() throws Exception {
        dap.client = null;
        List<String> set = new CopyOnWriteArrayList<>();
        onFx(() -> {
            inspect.setVariable(1000, "n", "5", "n", 1, set::add);
            inspect.setExpression("n", "5", 1, 1000, set::add);
            inspect.assignValue("n", "n", "5", 1, set::add);
        });
        assertEquals(List.of(), set);
        assertEquals(List.of(), errors);
        assertEquals(List.of("initialize", "configurationDone"), session.requests, "nothing was sent");
    }

    @Test
    void hexValuesAreKeptForTheNextSessionWhenThereIsNone() throws Exception {
        dap.client = null;
        onFx(() -> inspect.setHexValues(true));
        assertTrue(dap.shared.hexValues);
        onFx(() -> inspect.setHexValues(false));
        assertFalse(dap.shared.hexValues);
    }

    // --- loaded sources, modules, reference breakpoints, source text ----------------------------------------

    @Test
    void loadedSourcesAndModulesComeFromTheSession() throws Exception {
        List<DapModels.LoadedSource> sources = answer(inspect::loadedSources);
        assertEquals(
                List.of("gen.js"),
                sources.stream().map(DapModels.LoadedSource::name).toList());
        List<DapModels.ModuleInfo> modules = answer(inspect::modules);
        assertEquals(
                List.of("libc.so"),
                modules.stream().map(DapModels.ModuleInfo::name).toList());
    }

    @Test
    void listingsForASessionThatEndedAreDropped() throws Exception {
        assertTrue(this.<List<DapModels.LoadedSource>>dropped(inspect::loadedSources));
        dap.client = client;
        assertTrue(this.<List<DapModels.ModuleInfo>>dropped(inspect::modules));
    }

    @Test
    void referenceBreakpointsAreSetOnTheSourceAndTheirStatusesComeBack() throws Exception {
        session.breakpointAnswer =
                args -> List.of(FakeDebugAdapter.Session.breakpoint(1, true, args.getBreakpoints()[0].getLine(), null));
        DapModels.LoadedSource src = new DapModels.LoadedSource("gen.js", "", null, 5, null);
        List<DapModels.LineBreakpoint> lines = List.of(new DapModels.LineBreakpoint(3, null, null, null, 0, false));

        List<DapModels.BreakpointStatus> statuses = answer(cb -> inspect.updateReferenceBreakpoints(src, lines, cb));

        assertEquals(1, statuses.size());
        assertTrue(statuses.getFirst().verified());
        assertEquals(5, session.breakpoints.getLast().getSource().getSourceReference());

        dap.client = client;
        assertTrue(this.<List<DapModels.BreakpointStatus>>dropped(
                cb -> inspect.updateReferenceBreakpoints(src, lines, cb)));
    }

    @Test
    void aSourcesTextIsTheAdaptersOrNullWhenItCannotSay() throws Exception {
        adapter.sourceTexts.put(5, "console.log(1)");
        assertEquals(
                "console.log(1)",
                this.<String>answer(
                        cb -> inspect.sourceContent(new DapModels.LoadedSource("gen.js", "", null, 5, null), cb)));
        assertNull(
                this.<String>answer(
                        cb -> inspect.sourceContent(new DapModels.LoadedSource("other.js", "", null, 6, null), cb)),
                "refused: no text");
    }

    // --- stacks -----------------------------------------------------------------------------------------------

    @Test
    void aThreadDumpForASessionThatEndedMeanwhileIsDropped() throws Exception {
        // The thread listing comes back first; the session ends before the stacks do.
        CountDownLatch listed = new CountDownLatch(1);
        AtomicBoolean called = new AtomicBoolean();
        CountDownLatch stacks = new CountDownLatch(2);
        dap.setCallbackWrapper(r -> () -> {
            r.run();
            if (listed.getCount() > 0) {
                listed.countDown();
                dap.client = null; // after the listing, before the stacks
            }
            stacks.countDown();
        });
        onFx(() -> inspect.threadStacks(v -> called.set(true)));
        assertTrue(stacks.await(WAIT_SECONDS, TimeUnit.SECONDS), "both replies reached the FX thread");
        assertFalse(called.get(), "a dump of a session that ended is not shown");
        assertEquals(1, session.stackTraceRequests.size(), "the one thread was asked for its stack");
    }

    @Test
    void moreFramesAreThePagePastTheLoadedOnes() throws Exception {
        session.frames = List.of(
                FakeDebugAdapter.Session.frame(1, "top", null, 1),
                FakeDebugAdapter.Session.frame(2, "middle", null, 2),
                FakeDebugAdapter.Session.frame(3, "bottom", null, 3));

        DapModels.StackPage page = answer(cb -> inspect.moreFrames(7, 1, cb));

        assertEquals(
                List.of("middle", "bottom"),
                page.frames().stream().map(DapModels.StackFrameInfo::name).toList());
        assertEquals(3, page.depth());
        assertFalse(page.more());
        assertEquals(1, session.stackTraceRequests.getLast().getStartFrame());
    }

    @Test
    void moreFramesAreNoneWhenNotSuspendedOrAtTheLimit() throws Exception {
        dap.state = DapManager.State.RUNNING;
        assertSame(DapModels.StackPage.EMPTY, this.<DapModels.StackPage>answer(cb -> inspect.moreFrames(7, 1, cb)));
        dap.state = DapManager.State.SUSPENDED;
        assertSame(
                DapModels.StackPage.EMPTY,
                this.<DapModels.StackPage>answer(cb -> inspect.moreFrames(7, DapClient.STACK_FRAME_LIMIT, cb)));
        assertEquals(0, session.stackTraceRequests.size(), "nothing was asked");
    }

    @Test
    void moreFramesForAStopThatMovedOnAreNone() throws Exception {
        assertSame(
                DapModels.StackPage.EMPTY,
                this.<DapModels.StackPage>answer(cb -> inspect.moreFrames(7, 1, cb), () -> dap.client = null),
                "the session ended");
        dap.client = client;
        assertSame(
                DapModels.StackPage.EMPTY,
                this.<DapModels.StackPage>answer(cb -> inspect.moreFrames(7, 1, cb), () -> dap.stopCount++),
                "it stopped again");
        assertSame(
                DapModels.StackPage.EMPTY,
                this.<DapModels.StackPage>answer(
                        cb -> inspect.moreFrames(7, 1, cb), () -> dap.state = DapManager.State.RUNNING),
                "it runs");
        dap.state = DapManager.State.SUSPENDED;
        session.runningThreads.add(9);
        assertSame(
                DapModels.StackPage.EMPTY,
                this.<DapModels.StackPage>answer(cb -> inspect.moreFrames(9, 1, cb)),
                "the adapter refused");
        assertEquals(4, session.stackTraceRequests.size(), "each was asked");
    }

    // --- scopes, variables, console values, a value loaded on a click ------------------------------------------

    @Test
    void scopesAndVariablesOfAStopThatMovedOnAreDropped() throws Exception {
        assertTrue(this.<List<DapModels.ScopeInfo>>dropped(cb -> inspect.scopes(1, cb), () -> dap.stopCount++, 1));
        session.variables.put(1000, List.of(FakeDebugAdapter.Session.variable("n", "1", 0)));
        assertTrue(this.<List<DapModels.VariableInfo>>dropped(
                cb -> inspect.variables(1000, null, 0, 0, cb), () -> dap.stopCount++, 1));
    }

    @Test
    void consoleValuesComeFromTheirSourceOrTheSession() throws Exception {
        session.variables.put(41, List.of(FakeDebugAdapter.Session.variable("x", "2", 0)));
        List<DapModels.VariableInfo> fromSession = answer(cb -> inspect.consoleVariables(null, 41, cb));
        assertEquals(
                List.of("x"),
                fromSession.stream().map(DapModels.VariableInfo::name).toList());

        DapModels.VariablesSource output =
                ref -> CompletableFuture.completedFuture(List.of(row("from-output-" + ref, "3")));
        List<DapModels.VariableInfo> fromOutput = answer(cb -> inspect.consoleVariables(output, 8, cb));
        assertEquals(
                List.of("from-output-8"),
                fromOutput.stream().map(DapModels.VariableInfo::name).toList());
        assertEquals(1, session.variableRequests.size(), "the output event's session was asked, not this one");
    }

    @Test
    void consoleValuesAreNullWithoutAReferenceOnFailureOrOnceTheSessionEnded() throws Exception {
        assertNull(this.<List<DapModels.VariableInfo>>answer(cb -> inspect.consoleVariables(null, 0, cb)));
        DapModels.VariablesSource forgotten =
                ref -> CompletableFuture.failedFuture(new IllegalStateException("reference no longer known"));
        assertNull(this.<List<DapModels.VariableInfo>>answer(cb -> inspect.consoleVariables(forgotten, 8, cb)));
        session.variables.put(41, List.of(FakeDebugAdapter.Session.variable("x", "2", 0)));
        assertNull(
                this.<List<DapModels.VariableInfo>>answer(
                        cb -> inspect.consoleVariables(null, 41, cb), this::sessionEnds),
                "the session ended: null, not its values");
    }

    @Test
    void aValueLoadedOnAClickIsTheRowOrDroppedOnceTheSessionEnded() throws Exception {
        DapModels.VariableInfo row = row("n", "1");
        assertEquals(row, this.<DapModels.VariableInfo>answer(cb -> inspect.loadValue(row, cb)));
        assertTrue(this.<DapModels.VariableInfo>dropped(cb -> inspect.loadValue(row, cb)));
    }

    // --- evaluate -----------------------------------------------------------------------------------------------

    @Test
    void aConsoleEvaluationInPowerShellIsSentAsAWatch() throws Exception {
        dap.sessionLanguage = "powershell";
        ConsoleEvaluation got = answer(cb -> inspect.evaluate("$x", 1, "repl", cb));
        assertEquals(ConsoleEvaluation.value("val($x)"), got);
        assertEquals("watch", session.evaluateRequests.getLast().getContext());
        assertEquals(0, dap.consoleEvaluations, "no longer running");

        dap.sessionLanguage = "python";
        this.<ConsoleEvaluation>answer(cb -> inspect.evaluate("x", 1, "repl", cb));
        assertEquals("repl", session.evaluateRequests.getLast().getContext(), "elsewhere repl stays repl");
    }

    @Test
    void aRefusedEvaluationSaysWhyAndATimedOutOneThatItIsStillRunning() throws Exception {
        ConsoleEvaluation refused = answer(cb -> inspect.evaluate("bad1", 1, "watch", cb));
        assertTrue(refused.failed());
        assertTrue(refused.text().contains("Cannot evaluate: bad1"), refused.text());

        adapter.evaluateGate = new CompletableFuture<>(); // never answered
        client.setEvaluationWait(Duration.ofMillis(1));
        ConsoleEvaluation slow = answer(cb -> inspect.evaluate("loop()", 1, "repl", cb));
        assertEquals(ConsoleEvaluation.failure(DapManager.stillEvaluating(0)), slow);
        assertEquals(0, dap.consoleEvaluations);
    }

    @Test
    void anEvaluationAnsweredWithoutAResultIsEmpty() throws Exception {
        adapter.evaluateGate = CompletableFuture.completedFuture(noResult());
        assertEquals(
                ConsoleEvaluation.value("", 0),
                this.<ConsoleEvaluation>answer(cb -> inspect.evaluate("x", 1, "repl", cb)));
        adapter.evaluateGate = CompletableFuture.completedFuture(null);
        assertEquals(
                ConsoleEvaluation.value("", 0),
                this.<ConsoleEvaluation>answer(cb -> inspect.evaluate("x", 1, "repl", cb)));
    }

    @Test
    void anEvaluationForASessionThatEndedIsDropped() throws Exception {
        assertTrue(this.<ConsoleEvaluation>dropped(cb -> inspect.evaluate("x", 1, "repl", cb)));
        dap.client = client;
        assertTrue(this.<DapModels.EvalResult>dropped(cb -> inspect.evaluateFull("x", 1, "repl", cb)));
        dap.client = client;
        assertTrue(this.<String>dropped(cb -> inspect.evaluateHover("x", 1, cb)));
    }

    @Test
    void aFullEvaluationAnswersTheResultOrWhyNot() throws Exception {
        DapModels.EvalResult ok = answer(cb -> inspect.evaluateFull("x", 1, "repl", cb));
        assertEquals("val(x)", ok.result());
        assertFalse(ok.failed());
        assertEquals(0, dap.consoleEvaluations, "the code ran and is done");

        DapModels.EvalResult refused = answer(cb -> inspect.evaluateFull("bad2", 1, "watch", cb));
        assertTrue(refused.failed());
        assertTrue(refused.result().contains("Cannot evaluate: bad2"), refused.result());

        DapModels.EvalResult refusedCode = answer(cb -> inspect.evaluateFull("bad4", 1, "repl", cb));
        assertTrue(refusedCode.result().contains("Cannot evaluate: bad4"), "refused, not still running");
        assertEquals(0, dap.consoleEvaluations, "the refused code is not running either");

        adapter.evaluateGate = CompletableFuture.completedFuture(null);
        assertEquals(
                new DapModels.EvalResult("", 0, null),
                this.<DapModels.EvalResult>answer(cb -> inspect.evaluateFull("x", 1, "watch", cb)),
                "no answer: an empty value");
    }

    @Test
    void aTimedOutFullEvaluationIsStillRunningOnlyWhenItWasCodeTheUserRan() throws Exception {
        adapter.evaluateGate = new CompletableFuture<>(); // never answered
        client.setEvaluationWait(Duration.ofMillis(1));
        DapModels.EvalResult code = answer(cb -> inspect.evaluateFull("loop()", 1, "repl", cb));
        assertEquals(DapModels.EvalResult.failure(DapManager.stillEvaluating(0)), code);
        DapModels.EvalResult watch = answer(cb -> inspect.evaluateFull("loop()", 1, "watch", cb));
        assertTrue(watch.failed());
        assertNotEquals(DapManager.stillEvaluating(0), watch.result(), "a watch that timed out says it got no answer");
    }

    @Test
    void aHoverShowsTheValueOrNothing() throws Exception {
        assertEquals("val(x)", this.<String>answer(cb -> inspect.evaluateHover("x", 1, cb)));
        assertEquals("hover", session.evaluateRequests.getLast().getContext());
        assertNull(this.<String>answer(cb -> inspect.evaluateHover("bad3", 1, cb)), "a keyword: nothing, no error");
        adapter.evaluateGate = CompletableFuture.completedFuture(null);
        assertNull(this.<String>answer(cb -> inspect.evaluateHover("x", 1, cb)));
        assertEquals(List.of(), errors);
    }

    // --- set value ----------------------------------------------------------------------------------------------

    @Test
    void aVariableIsSetByTheAdapter() throws Exception {
        assertEquals("5", this.<String>answer(cb -> inspect.setVariable(1000, "n", "5", null, -1, cb)));
        assertTrue(session.requests.contains("setVariable"));
    }

    @Test
    void aTypeTheAdapterCannotSetIsAssignedByEvaluationWhereThereIsAFrame() throws Exception {
        session.setVariableFailure = "Set value is not supported yet for type java.lang.Integer";
        assertEquals(
                "val(boxed = 5)", this.<String>answer(cb -> inspect.setVariable(1000, "boxed", "5", "boxed", 2, cb)));
        assertEquals("boxed = 5", session.evaluateRequests.getLast().getExpression());
        assertEquals(2, session.evaluateRequests.getLast().getFrameId());
        assertEquals("repl", session.evaluateRequests.getLast().getContext());
    }

    @Test
    void aTypeTheAdapterCannotSetWithNowhereToAssignItIsSaid() throws Exception {
        session.setVariableFailure = "Set value is not supported yet for type java.lang.Integer";
        AtomicBoolean set = new AtomicBoolean();
        CountDownLatch replies = new CountDownLatch(2);
        watching = replies;
        onFx(() -> {
            inspect.setVariable(1000, "boxed", "5", null, 2, v -> set.set(true));
            inspect.setVariable(1000, "boxed", "5", "boxed", -1, v -> set.set(true));
        });
        assertTrue(replies.await(WAIT_SECONDS, TimeUnit.SECONDS));
        watching = null;
        assertFalse(set.get());
        String unsupported = Messages.tr("debug.setValue.unsupported", "boxed");
        assertEquals(List.of(unsupported, unsupported), errors);
        assertEquals(0, session.evaluateRequests.size(), "nothing was evaluated");
    }

    @Test
    void anyOtherRefusalIsSaidAsTheAdapterWordedIt() throws Exception {
        session.setVariableFailure = "Variable is read-only";
        assertTrue(this.<String>dropped(cb -> inspect.setVariable(1000, "n", "5", "n", 2, cb), () -> {}, 1));
        assertEquals(1, errors.size());
        assertTrue(errors.getFirst().contains("Variable is read-only"), errors.getFirst());
    }

    @Test
    void aSetForASessionThatEndedIsNeitherShownNorSaid() throws Exception {
        assertTrue(this.<String>dropped(cb -> inspect.setVariable(1000, "n", "5", null, -1, cb)));
        assertEquals(List.of(), errors);
    }

    @Test
    void anAdapterThatDoesNotSetVariablesHasTheAssignmentEvaluatedOrSaysItIsNotOffered() throws Exception {
        announce(c -> c.setSupportsSetVariable(false));
        assertFalse(client.supportsSetVariable());

        assertEquals("val(n = 5)", this.<String>answer(cb -> inspect.setVariable(1000, "n", "5", "n", 1, cb)));
        assertFalse(session.requests.contains("setVariable"), "not sent to an adapter that does not offer it");

        List<String> set = new CopyOnWriteArrayList<>();
        onFx(() -> {
            inspect.setVariable(1000, "n", "5", null, 1, set::add);
            inspect.setVariable(1000, "n", "5", "n", -1, set::add);
        });
        assertEquals(List.of(), set);
        String notOffered = Messages.tr("debug.setValue.notOffered", "n");
        assertEquals(List.of(notOffered, notOffered), errors);
    }

    @Test
    void aWatchIsSetByExpressionWhereTheAdapterOffersIt() throws Exception {
        announce(c -> c.setSupportsSetExpression(true));
        assertEquals("set(5)", this.<String>answer(cb -> inspect.setExpression("box.n", "5", 3, 0, cb)));
        assertEquals("box.n", session.setExpressions.getLast().getExpression());
        assertEquals(3, session.setExpressions.getLast().getFrameId());

        assertTrue(this.<String>dropped(cb -> inspect.setExpression("bad.n", "5", 3, 0, cb), () -> {}, 1));
        assertEquals(1, errors.size());
        assertTrue(errors.getFirst().contains("Cannot assign to bad.n"), errors.getFirst());

        assertTrue(this.<String>dropped(cb -> inspect.setExpression("box.n", "6", 3, 0, cb)), "the session ended");
        assertEquals(1, errors.size(), "and nothing more was said");
    }

    @Test
    void elseAWatchNamingAVariableIsSetAsOneAndAnyOtherIsAssigned() throws Exception {
        assertFalse(client.supportsSetExpression());
        assertEquals("7", this.<String>answer(cb -> inspect.setExpression(" n ", "7", 3, 1000, cb)));
        assertEquals(List.of(), session.setExpressions);
        assertEquals(0, session.evaluateRequests.size());
        assertTrue(session.requests.contains("setVariable"));

        assertEquals("val(box.n = 7)", this.<String>answer(cb -> inspect.setExpression("box.n", "7", 3, 0, cb)));
        assertEquals("box.n = 7", session.evaluateRequests.getLast().getExpression());
    }

    @Test
    void anAssignedValueIsTheNewValueOrWhyNot() throws Exception {
        assertEquals("val(r.x = 4)", this.<String>answer(cb -> inspect.assignValue("x", "r.x", "4", 2, cb)));

        assertTrue(this.<String>dropped(cb -> inspect.assignValue("x", "bad.x", "4", 2, cb), () -> {}, 1));
        assertEquals(1, errors.size());
        assertTrue(errors.getFirst().contains("Cannot evaluate: bad.x = 4"), errors.getFirst());

        adapter.evaluateGate = CompletableFuture.completedFuture(null);
        assertTrue(this.<String>dropped(cb -> inspect.assignValue("x", "r.x", "4", 2, cb), () -> {}, 1));
        assertEquals(Messages.tr("debug.setValue.failed", "x", ""), errors.get(1), "no answer, no reason");

        adapter.evaluateGate = null;
        assertTrue(this.<String>dropped(cb -> inspect.assignValue("x", "r.x", "4", 2, cb)));
        assertEquals(2, errors.size(), "a session that ended says nothing");
    }
}
