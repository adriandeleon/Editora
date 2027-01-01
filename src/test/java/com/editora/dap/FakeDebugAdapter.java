package com.editora.dap;

import java.io.IOException;
import java.lang.reflect.Field;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import org.eclipse.lsp4j.debug.Breakpoint;
import org.eclipse.lsp4j.debug.BreakpointEventArguments;
import org.eclipse.lsp4j.debug.BreakpointEventArgumentsReason;
import org.eclipse.lsp4j.debug.Capabilities;
import org.eclipse.lsp4j.debug.CapabilitiesEventArguments;
import org.eclipse.lsp4j.debug.CompletionItem;
import org.eclipse.lsp4j.debug.CompletionsArguments;
import org.eclipse.lsp4j.debug.CompletionsResponse;
import org.eclipse.lsp4j.debug.ConfigurationDoneArguments;
import org.eclipse.lsp4j.debug.ContinueArguments;
import org.eclipse.lsp4j.debug.ContinueResponse;
import org.eclipse.lsp4j.debug.ContinuedEventArguments;
import org.eclipse.lsp4j.debug.DataBreakpointInfoArguments;
import org.eclipse.lsp4j.debug.DataBreakpointInfoResponse;
import org.eclipse.lsp4j.debug.DisassembleArguments;
import org.eclipse.lsp4j.debug.DisassembleResponse;
import org.eclipse.lsp4j.debug.DisassembledInstruction;
import org.eclipse.lsp4j.debug.DisconnectArguments;
import org.eclipse.lsp4j.debug.EvaluateArguments;
import org.eclipse.lsp4j.debug.EvaluateResponse;
import org.eclipse.lsp4j.debug.ExceptionInfoArguments;
import org.eclipse.lsp4j.debug.ExceptionInfoResponse;
import org.eclipse.lsp4j.debug.ExitedEventArguments;
import org.eclipse.lsp4j.debug.GotoArguments;
import org.eclipse.lsp4j.debug.GotoTarget;
import org.eclipse.lsp4j.debug.GotoTargetsArguments;
import org.eclipse.lsp4j.debug.GotoTargetsResponse;
import org.eclipse.lsp4j.debug.InitializeRequestArguments;
import org.eclipse.lsp4j.debug.InstructionBreakpoint;
import org.eclipse.lsp4j.debug.LoadedSourceEventArguments;
import org.eclipse.lsp4j.debug.LoadedSourceEventArgumentsReason;
import org.eclipse.lsp4j.debug.LoadedSourcesArguments;
import org.eclipse.lsp4j.debug.LoadedSourcesResponse;
import org.eclipse.lsp4j.debug.ModuleEventArguments;
import org.eclipse.lsp4j.debug.ModuleEventArgumentsReason;
import org.eclipse.lsp4j.debug.ModulesArguments;
import org.eclipse.lsp4j.debug.ModulesResponse;
import org.eclipse.lsp4j.debug.NextArguments;
import org.eclipse.lsp4j.debug.OutputEventArguments;
import org.eclipse.lsp4j.debug.PauseArguments;
import org.eclipse.lsp4j.debug.ReadMemoryArguments;
import org.eclipse.lsp4j.debug.ReadMemoryResponse;
import org.eclipse.lsp4j.debug.RestartFrameArguments;
import org.eclipse.lsp4j.debug.ReverseContinueArguments;
import org.eclipse.lsp4j.debug.RunInTerminalRequestArguments;
import org.eclipse.lsp4j.debug.RunInTerminalRequestArgumentsKind;
import org.eclipse.lsp4j.debug.RunInTerminalResponse;
import org.eclipse.lsp4j.debug.Scope;
import org.eclipse.lsp4j.debug.ScopesArguments;
import org.eclipse.lsp4j.debug.ScopesResponse;
import org.eclipse.lsp4j.debug.SetBreakpointsArguments;
import org.eclipse.lsp4j.debug.SetBreakpointsResponse;
import org.eclipse.lsp4j.debug.SetDataBreakpointsArguments;
import org.eclipse.lsp4j.debug.SetDataBreakpointsResponse;
import org.eclipse.lsp4j.debug.SetExceptionBreakpointsArguments;
import org.eclipse.lsp4j.debug.SetExceptionBreakpointsResponse;
import org.eclipse.lsp4j.debug.SetExpressionArguments;
import org.eclipse.lsp4j.debug.SetExpressionResponse;
import org.eclipse.lsp4j.debug.SetFunctionBreakpointsArguments;
import org.eclipse.lsp4j.debug.SetFunctionBreakpointsResponse;
import org.eclipse.lsp4j.debug.SetInstructionBreakpointsArguments;
import org.eclipse.lsp4j.debug.SetInstructionBreakpointsResponse;
import org.eclipse.lsp4j.debug.SetVariableArguments;
import org.eclipse.lsp4j.debug.SetVariableResponse;
import org.eclipse.lsp4j.debug.Source;
import org.eclipse.lsp4j.debug.SourceArguments;
import org.eclipse.lsp4j.debug.SourceResponse;
import org.eclipse.lsp4j.debug.StackFrame;
import org.eclipse.lsp4j.debug.StackTraceArguments;
import org.eclipse.lsp4j.debug.StackTraceResponse;
import org.eclipse.lsp4j.debug.StartDebuggingRequestArguments;
import org.eclipse.lsp4j.debug.StartDebuggingRequestArgumentsType;
import org.eclipse.lsp4j.debug.StepBackArguments;
import org.eclipse.lsp4j.debug.StepInArguments;
import org.eclipse.lsp4j.debug.StepInTarget;
import org.eclipse.lsp4j.debug.StepInTargetsArguments;
import org.eclipse.lsp4j.debug.StepInTargetsResponse;
import org.eclipse.lsp4j.debug.StepOutArguments;
import org.eclipse.lsp4j.debug.StoppedEventArguments;
import org.eclipse.lsp4j.debug.TerminatedEventArguments;
import org.eclipse.lsp4j.debug.ThreadsResponse;
import org.eclipse.lsp4j.debug.Variable;
import org.eclipse.lsp4j.debug.VariablesArguments;
import org.eclipse.lsp4j.debug.VariablesResponse;
import org.eclipse.lsp4j.debug.WriteMemoryArguments;
import org.eclipse.lsp4j.debug.WriteMemoryResponse;
import org.eclipse.lsp4j.debug.launch.DSPLauncher;
import org.eclipse.lsp4j.debug.services.IDebugProtocolClient;
import org.eclipse.lsp4j.debug.services.IDebugProtocolServer;
import org.eclipse.lsp4j.jsonrpc.RemoteEndpoint;
import org.eclipse.lsp4j.jsonrpc.ResponseErrorException;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.eclipse.lsp4j.jsonrpc.messages.ResponseError;
import org.eclipse.lsp4j.jsonrpc.messages.ResponseErrorCode;
import org.jspecify.annotations.Nullable;

/**
 * An in-process debug adapter listening on a loopback port, speaking real DAP over real sockets. Every
 * connection is a session that records the requests it receives; a test then plays the adapter's side
 * (stops, output, termination) through {@link Session}.
 *
 * <p>With {@code multiSession} it behaves like vscode-js-debug's {@code dapDebugServer.js}: the first
 * connection is a root session that debugs nothing. After its {@code launch} it sends the reverse request
 * {@code startDebugging} and expects a <em>second</em> connection whose {@code launch} carries the
 * {@code __pendingTargetId} it handed out — that child session is where breakpoints and stops live.
 *
 * <p>{@link #javaDebug()} makes it behave as Microsoft's java-debug 0.53.2 does where the client can tell
 * (each point read from that adapter's request handlers):
 * <ul>
 *   <li>{@code initialized} is sent from the {@code launch}/{@code attach} handler — once the debuggee exists,
 *       just before that request is answered — not after {@code initialize};
 *   <li>until then, {@code setBreakpoints}, {@code setExceptionBreakpoints} and {@code configurationDone}
 *       are refused with {@value #EMPTY_DEBUG_SESSION}, as there is no debug session yet;
 *   <li>{@code stackTrace} honours {@code startFrame}/{@code levels} although the adapter does not advertise
 *       {@code supportsDelayedStackTraceLoading}.
 * </ul>
 * The default keeps the older, simpler order (and pages only when it advertises paging), which the
 * transport and js-debug-style tests are written against.
 */
public final class FakeDebugAdapter implements AutoCloseable {

    /** The id js-debug uses to bind a new connection to the target it asked a session for. */
    public static final String PENDING_TARGET = "target-1";

    /** java-debug's answer to a configuration request that arrives before its debug session exists. */
    public static final String EMPTY_DEBUG_SESSION = "Empty debug session.";

    private final ServerSocket server;
    private final boolean multiSession;

    /** Behave as java-debug 0.53.2 does (see the class doc); set before the client connects. */
    public volatile boolean javaDebugOrder;

    /**
     * When set (before the client connects), {@code disconnect} is answered only once this latch is released —
     * an adapter that is slow to end its debuggee, or that is no longer answering at all.
     */
    public volatile CountDownLatch holdDisconnect;

    /**
     * Where the fake's own asynchronous steps run (an event after a response, a child session, a held disconnect):
     * virtual threads, not the common pool. A held disconnect parked a common-pool worker until the test let it go,
     * and a test that failed before that never did, so on a small runner the pool had no worker left for the next
     * test's {@code initialized} event.
     */
    private static final ExecutorService ASYNC = Executors.newVirtualThreadPerTaskExecutor();

    private final BlockingQueue<Session> accepted = new LinkedBlockingQueue<>();
    private final List<Session> sessions = new CopyOnWriteArrayList<>();
    private volatile boolean closed;

    /**
     * When set (before the client connects), sessions advertise {@code supportsExceptionInfoRequest} and
     * answer {@code exceptionInfo} with it.
     */
    public volatile ExceptionInfoResponse exceptionInfo;

    /** When set (before the client connects), sessions advertise {@code supportsDelayedStackTraceLoading}. */
    public volatile boolean delayedStackTraceLoading;

    /** When set (before the client connects), sessions advertise {@code supportsGotoTargetsRequest}. */
    public volatile boolean gotoTargets;

    /** When set (before the client connects), sessions advertise {@code supportsBreakpointLocationsRequest}. */
    public volatile boolean breakpointLocations;

    /** When set (before the client connects), sessions advertise {@code supportsRestartFrame}, as java-debug. */
    public volatile boolean restartFrame;

    /** When set (before the client connects), sessions advertise {@code supportsStepBack} in {@code initialize}. */
    public volatile boolean stepBack;

    /**
     * When set (before the client connects), sessions advertise these exception filters and
     * {@code supportsExceptionFilterOptions}, as js-debug does (its filters take a condition).
     */
    public volatile org.eclipse.lsp4j.debug.ExceptionBreakpointsFilter @org.jspecify.annotations.Nullable []
            exceptionFilters;

    /**
     * When set (before the client connects), sessions advertise {@code disassemble}, {@code readMemory} and stepping
     * by instruction, and take instruction breakpoints, as CodeLLDB and Delve: the default frame has instruction pointer {@link #LOW_LEVEL_IP}, each
     * instruction is 4 bytes, memory reads as {@code hello} then zeros, and an expression's value has memory reference
     * {@code 0x2000} ({@code noaddress} has none).
     */
    public volatile boolean lowLevel;

    /** The default frame's instruction pointer when {@link #lowLevel}. */
    public static final String LOW_LEVEL_IP = "0x1000";

    /** An instruction breakpoint at this address is answered not verified, with the message {@code no code here}. */
    public volatile String unsettableInstruction = "";

    /** When set, the next session says it takes breakpoint conditions and hit counts. */
    public volatile boolean conditionalBreakpoints;

    /** While set, {@code setInstructionBreakpoints} fails, with the message {@code adapter fell over}. */
    public volatile boolean instructionBreakpointsFail;

    /** While set, {@code writeMemory} fails, with the message {@code Cannot access memory}. */
    public volatile boolean writeMemoryFails;

    /** While set, {@code writeMemory} answers that it wrote one byte, whatever it was given (and writes that one). */
    public volatile boolean writeMemoryPartly;

    /** When set (before the client connects), {@link #lowLevel} sessions do not advertise {@code writeMemory}. */
    public volatile boolean readOnlyMemory;

    /**
     * How many more listings asked from a byte offset come back out of step, as x86 decoded from inside an instruction
     * does: one byte into an instruction, so none of their instructions starts at the address asked about.
     */
    public volatile int outOfStepListings;

    /**
     * When set (before the client connects), sessions advertise function and data breakpoints, as java-debug, and
     * {@code dataBreakpointInfo} names the field {@code count} of every container {@code demo.Args#count}.
     */
    public volatile boolean memberBreakpoints;

    /**
     * When set (before the client connects), sessions advertise {@code supportsTerminateThreadsRequest}, as CodeLLDB
     * and netcoredbg do, and answer {@code terminateThreads} (refused for a thread listed in
     * {@link #unkillableThreads}).
     */
    public volatile boolean terminateThreads;

    /** Threads {@code terminateThreads} refuses to end. */
    public final List<Integer> unkillableThreads = new CopyOnWriteArrayList<>();

    /**
     * When set (before the client connects), sessions advertise data breakpoints with {@code supportsDataBreakpointBytes}
     * (DAP 1.66, CodeLLDB): {@code dataBreakpointInfo} with {@code asAddress} answers {@code mem:<address>:<bytes>}
     * for write and read accesses, nothing for {@link #unwatchableAddress}, and {@code setDataBreakpoints} leaves
     * unset a breakpoint on {@link #unsettableWatch}.
     */
    public volatile boolean dataBreakpointBytes;

    /** The address {@code dataBreakpointInfo} by address cannot watch (its description says why). */
    public volatile String unwatchableAddress = "";

    /** The address whose data breakpoint {@code setDataBreakpoints} does not set. */
    public volatile String unsettableWatch = "";

    /**
     * When set (before the client connects), sessions advertise {@code supportsLogPoints}, as java-debug, js-debug and
     * debugpy do; unset, as netcoredbg, the window logs a logpoint's message itself when the program stops on it.
     */
    public volatile boolean logPoints;

    /** When set (before the client connects), sessions advertise {@code supportsExceptionOptions}, as debugpy does. */
    public volatile boolean exceptionOptions;

    /** When set (before the client connects), sessions advertise {@code supportsStepInTargetsRequest}. */
    public volatile boolean stepInTargets;

    /** The sources the {@code loadedSources} request answers with; null: the request is not offered. */
    public volatile List<Source> loadedSources;

    /** The modules the {@code modules} request answers with; null: the request is not offered. */
    public volatile List<org.eclipse.lsp4j.debug.Module> modules;

    /** The text the {@code source} request answers with, by source reference. */
    public final Map<Integer, String> sourceTexts = new ConcurrentHashMap<>();

    /**
     * When set (before the client connects), sessions advertise {@code supportsCompletionsRequest} and answer
     * {@code completions} with these targets; the arguments of each request land in the session's
     * {@code completionRequests}.
     */
    public volatile List<CompletionItem> completions;

    /** When set (before the client connects), every {@code launch}/{@code attach} is refused with this message. */
    public volatile String launchFailure;

    /** The body sent with {@link #launchFailure}'s refusal (DAP's {@code {error: {…}}}), or null for none. */
    public volatile Object launchFailureBody;

    /** When set, the {@code launch} of every connection after the first (a child session) is refused with it. */
    public volatile String childLaunchFailure;

    /** When set, the adapter stops listening after the first connection: a child session's connect is refused. */
    public volatile boolean refuseChildConnections;

    // --- Fixer B (engine): java-debug's start-up order, held answers, processid, a dropped connection ------

    /** When set, {@code launch} is answered only when this completes (the adapter still starting the JVM). */
    public volatile CompletableFuture<Void> launchGate;

    /** When set, {@code setFunctionBreakpoints} and {@code setDataBreakpoints} are answered only when this completes. */
    public volatile CompletableFuture<Void> memberBreakpointGate;

    /** When set, {@code setVariable} is answered with no {@code value}, as some adapters do. */
    public volatile boolean setVariableWithoutValue;

    /** When set, every {@code threads} request is answered only when this completes (an adapter gone silent). */
    public volatile CompletableFuture<Void> threadsGate;

    /** When set, every {@code evaluate} is answered only when this completes (a slow expression). */
    public volatile CompletableFuture<EvaluateResponse> evaluateGate;

    /**
     * When set (before the client connects), what every new session's {@link Session#breakpointAnswer} starts
     * as — for the {@code setBreakpoints} a client sends as soon as it is connected, before a test can reach
     * the session.
     */
    public volatile Function<SetBreakpointsArguments, List<Breakpoint>> sessionBreakpointAnswer;

    public FakeDebugAdapter(boolean multiSession) throws IOException {
        this(multiSession, InetAddress.getLoopbackAddress());
    }

    /** A single-session adapter that orders and refuses requests as java-debug 0.53.2 does (class doc). */
    public static FakeDebugAdapter javaDebug() throws IOException {
        FakeDebugAdapter adapter = new FakeDebugAdapter(false);
        adapter.javaDebugOrder = true;
        return adapter;
    }

    /** Listens on {@code bindAddress} only — e.g. {@code ::1}, where js-debug ends up on many systems. */
    public FakeDebugAdapter(boolean multiSession, InetAddress bindAddress) throws IOException {
        this.multiSession = multiSession;
        this.server = new ServerSocket(0, 50, bindAddress);
        Thread acceptor = new Thread(this::acceptLoop, "fake-dap-accept");
        acceptor.setDaemon(true);
        acceptor.start();
    }

    public int port() {
        return server.getLocalPort();
    }

    /** The next connection the adapter accepts, in order; fails the test if none arrives. */
    public Session awaitSession() throws InterruptedException {
        Session next = accepted.poll(10, TimeUnit.SECONDS);
        if (next == null) {
            throw new AssertionError("the client never opened another connection to the adapter");
        }
        return next;
    }

    public int sessionCount() {
        return sessions.size();
    }

    private void acceptLoop() {
        while (!closed) {
            try {
                Socket socket = server.accept();
                Session session = new Session(socket, sessions.isEmpty());
                sessions.add(session);
                session.start();
                accepted.add(session);
                if (refuseChildConnections) {
                    server.close(); // no more connections: the next connect is refused
                    return;
                }
            } catch (IOException e) {
                return; // closed
            }
        }
    }

    /**
     * Closes like {@link DapClient#closeSocket}: half-close each session, then close everything on a daemon
     * thread waited for only so long. A close with a thread blocked in accept or read under it never returned
     * on the macOS CI runner, and held the test class until the job was killed.
     */
    @Override
    public void close() throws IOException {
        closed = true;
        CountDownLatch hold = holdDisconnect;
        if (hold != null) {
            hold.countDown(); // a disconnect still held is answered: nothing waits on it past the adapter
        }
        for (Session session : sessions) {
            try {
                session.socket.shutdownOutput();
            } catch (IOException | RuntimeException ignored) {
                // already closed
            }
        }
        Thread closer = Thread.ofPlatform().daemon().name("fake-dap-close").start(() -> {
            try {
                server.close();
            } catch (IOException ignored) {
                // best effort
            }
            for (Session session : sessions) {
                try {
                    session.socket.close();
                } catch (IOException ignored) {
                    // best effort
                }
            }
        });
        try {
            closer.join(Duration.ofSeconds(2));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** One connection to the adapter. */
    public final class Session implements IDebugProtocolServer {

        private final Socket socket;
        private final boolean first;
        private volatile IDebugProtocolClient client;

        /** Every request name, in arrival order. */
        public final List<String> requests = new CopyOnWriteArrayList<>();

        public final List<SetBreakpointsArguments> breakpoints = new CopyOnWriteArrayList<>();
        public final List<SetExceptionBreakpointsArguments> exceptionBreakpoints = new CopyOnWriteArrayList<>();
        /** The {@code terminateDebuggee} of the {@code disconnect}, once it came. */
        public volatile Boolean terminateDebuggee;
        /** The method names of every {@code setFunctionBreakpoints}. */
        public final List<List<String>> functionBreakpoints = new CopyOnWriteArrayList<>();
        /** The {@code dataId/accessType} of each breakpoint of every {@code setDataBreakpoints}. */
        public final List<List<String>> dataBreakpoints = new CopyOnWriteArrayList<>();

        public final CountDownLatch configured = new CountDownLatch(1);
        public final CountDownLatch disconnected = new CountDownLatch(1);
        public volatile InitializeRequestArguments initializeArgs;
        public volatile Map<String, Object> launchArgs;
        public volatile boolean attached;
        /** When set, every step request is refused with this message (java-debug: "thread is not suspended"). */
        public volatile String stepFailure;
        /** The {@code allThreadsContinued} of every {@code continue} response; null leaves it out. */
        public volatile Boolean allThreadsContinued;
        /** The thread id of every {@code continue} request, in arrival order. */
        public final List<Integer> continuedThreads = new CopyOnWriteArrayList<>();
        /** The source path and 1-based line of the one frame every {@code stackTrace} answers with. */
        public volatile String framePath;

        public volatile int frameLine = 3;

        /** Root only: completes when the client has answered the reverse {@code startDebugging} request. */
        public final CompletableFuture<Void> startDebuggingAnswered = new CompletableFuture<>();

        /** java-debug order (see the class doc), fixed when the connection is accepted. */
        private final boolean javaDebug = javaDebugOrder;

        /** java-debug: whether {@code launch}/{@code attach} has created the debug session yet. */
        private volatile boolean sessionCreated;

        /** Whether the client has closed its side of the connection (the session's reader saw its end). */
        public final CountDownLatch clientClosed = new CountDownLatch(1);

        private Session(Socket socket, boolean first) {
            this.socket = socket;
            this.first = first;
            this.breakpointAnswer = sessionBreakpointAnswer;
        }

        private volatile RemoteEndpoint remote;

        private void start() throws IOException {
            var launcher = DSPLauncher.createServerLauncher(this, socket.getInputStream(), socket.getOutputStream());
            client = launcher.getRemoteProxy();
            remote = launcher.getRemoteEndpoint();
            Future<Void> listening = launcher.startListening();
            Thread.ofVirtual().name("fake-dap-session-end").start(() -> {
                try {
                    listening.get();
                } catch (Exception ended) {
                    // closed either way
                } finally {
                    clientClosed.countDown();
                }
            });
        }

        /**
         * Answers {@code setBreakpoints}: one breakpoint per requested one, in order. Null answers an empty
         * response, as an adapter that says nothing about them.
         */
        public volatile Function<SetBreakpointsArguments, List<Breakpoint>> breakpointAnswer;

        /** Every {@code setBreakpoints} is answered once this completes, as an adapter still working on it. */
        public volatile CompletableFuture<Void> breakpointAnswerHeld = CompletableFuture.completedFuture(null);

        /** When set, every {@code setBreakpoints} is refused with this message. */
        public volatile String breakpointFailure;

        /** An adapter breakpoint as a {@code setBreakpoints} answer or a {@code breakpoint} event carries it. */
        public static Breakpoint breakpoint(Integer id, boolean verified, Integer line, String message) {
            Breakpoint b = new Breakpoint();
            b.setId(id);
            b.setVerified(verified);
            b.setLine(line);
            b.setMessage(message);
            return b;
        }

        /** The {@code breakpoint} event: the adapter changed its mind about one it already answered for. */
        public void breakpointChanged(Breakpoint breakpoint) {
            BreakpointEventArguments event = new BreakpointEventArguments();
            event.setReason(BreakpointEventArgumentsReason.CHANGED);
            event.setBreakpoint(breakpoint);
            client.breakpoint(event);
        }

        /** java-debug's non-standard {@code usernotification} event. */
        public void userNotification(String type, String message) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("notificationType", type);
            body.put("message", message);
            remote.notify("usernotification", body);
        }

        /** A stop event carrying the adapter's own description of it. */
        public void stop(int threadId, String reason, String description, String text) {
            StoppedEventArguments stopped = new StoppedEventArguments();
            stopped.setThreadId(threadId);
            stopped.setReason(reason);
            stopped.setDescription(description);
            stopped.setText(text);
            client.stopped(stopped);
        }

        @Override
        public CompletableFuture<ExceptionInfoResponse> exceptionInfo(ExceptionInfoArguments args) {
            record("exceptionInfo");
            return CompletableFuture.completedFuture(exceptionInfo);
        }

        private void record(String request) {
            synchronized (requests) {
                requests.add(request);
                requests.notifyAll();
            }
        }

        /** Blocks until {@code request} has been received on this session. */
        public void awaitRequest(String request) throws InterruptedException {
            awaitRequests(request, 1);
        }

        /** Blocks until {@code request} has been received {@code count} times on this session. */
        public void awaitRequests(String request, int count) throws InterruptedException {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            synchronized (requests) {
                while (Collections.frequency(requests, request) < count) {
                    long remaining = deadline - System.nanoTime();
                    if (remaining <= 0) {
                        throw new AssertionError(
                                "the adapter never received " + count + " x '" + request + "'; got " + requests);
                    }
                    TimeUnit.NANOSECONDS.timedWait(requests, remaining);
                }
            }
        }

        // --- the adapter's side, driven by the test -------------------------------------------------

        public void stop(int threadId, String reason) {
            stop(threadId, reason, null);
        }

        /** A stop that says whether every thread was suspended ({@code null} leaves the property out). */
        public void stop(int threadId, String reason, Boolean allThreadsStopped) {
            StoppedEventArguments stopped = new StoppedEventArguments();
            stopped.setThreadId(threadId);
            stopped.setReason(reason);
            stopped.setAllThreadsStopped(allThreadsStopped);
            client.stopped(stopped);
        }

        public void output(String text) {
            output(text, "stdout");
        }

        /** A {@code loadedSource} event: {@code source} was loaded (or changed, or removed). */
        public void loadedSource(Source source, LoadedSourceEventArgumentsReason reason) {
            LoadedSourceEventArguments a = new LoadedSourceEventArguments();
            a.setSource(source);
            a.setReason(reason);
            client.loadedSource(a);
        }

        /** A {@code module} event: {@code module} was loaded (or changed, or removed). */
        public void module(org.eclipse.lsp4j.debug.Module module, ModuleEventArgumentsReason reason) {
            ModuleEventArguments a = new ModuleEventArguments();
            a.setModule(module);
            a.setReason(reason);
            client.module(a);
        }

        @Override
        public CompletableFuture<LoadedSourcesResponse> loadedSources(LoadedSourcesArguments args) {
            record("loadedSources");
            LoadedSourcesResponse r = new LoadedSourcesResponse();
            List<Source> list = loadedSources;
            r.setSources(list == null ? new Source[0] : list.toArray(new Source[0]));
            return CompletableFuture.completedFuture(r);
        }

        @Override
        public CompletableFuture<ModulesResponse> modules(ModulesArguments args) {
            record("modules");
            ModulesResponse r = new ModulesResponse();
            List<org.eclipse.lsp4j.debug.Module> list = modules;
            r.setModules(
                    list == null
                            ? new org.eclipse.lsp4j.debug.Module[0]
                            : list.toArray(new org.eclipse.lsp4j.debug.Module[0]));
            return CompletableFuture.completedFuture(r);
        }

        @Override
        public CompletableFuture<SourceResponse> source(SourceArguments args) {
            record("source");
            String text = sourceTexts.get(args.getSourceReference());
            if (text == null) {
                return refused("no such source");
            }
            SourceResponse r = new SourceResponse();
            r.setContent(text);
            return CompletableFuture.completedFuture(r);
        }

        /** A source as an adapter names one: a file ({@code reference} 0) or a reference with a name. */
        public static Source source(String name, String path, int reference) {
            Source s = new Source();
            s.setName(name);
            s.setPath(path);
            if (reference > 0) {
                s.setSourceReference(reference);
            }
            return s;
        }

        /** A module as an adapter names one. */
        public static org.eclipse.lsp4j.debug.Module module(String id, String name, String path, String symbols) {
            org.eclipse.lsp4j.debug.Module m = new org.eclipse.lsp4j.debug.Module();
            m.setId(Either.forRight(id));
            m.setName(name);
            m.setPath(path);
            m.setSymbolStatus(symbols);
            return m;
        }

        /** An {@code invalidated} event for {@code areas} (none: all). */
        public void invalidated(String... areas) {
            org.eclipse.lsp4j.debug.InvalidatedEventArguments a =
                    new org.eclipse.lsp4j.debug.InvalidatedEventArguments();
            if (areas.length > 0) {
                a.setAreas(areas);
            }
            client.invalidated(a);
        }

        /** A {@code progressStart} event. */
        public void progressStart(String id, String title, Double percent) {
            org.eclipse.lsp4j.debug.ProgressStartEventArguments a =
                    new org.eclipse.lsp4j.debug.ProgressStartEventArguments();
            a.setProgressId(id);
            a.setTitle(title);
            a.setPercentage(percent);
            client.progressStart(a);
        }

        /** A {@code progressEnd} event. */
        public void progressEnd(String id) {
            org.eclipse.lsp4j.debug.ProgressEndEventArguments a =
                    new org.eclipse.lsp4j.debug.ProgressEndEventArguments();
            a.setProgressId(id);
            client.progressEnd(a);
        }

        public void output(String text, String category) {
            OutputEventArguments output = new OutputEventArguments();
            output.setOutput(text);
            output.setCategory(category);
            client.output(output);
        }

        /** An output event with a value to open ({@code ref} above 0), a group, and the source line that printed it. */
        public void output(
                String text,
                String category,
                int ref,
                org.eclipse.lsp4j.debug.@Nullable OutputEventArgumentsGroup group,
                @Nullable Path source,
                int line) {
            OutputEventArguments output = new OutputEventArguments();
            output.setOutput(text);
            output.setCategory(category);
            if (ref > 0) {
                output.setVariablesReference(ref);
            }
            output.setGroup(group);
            if (source != null) {
                org.eclipse.lsp4j.debug.Source s = new org.eclipse.lsp4j.debug.Source();
                s.setPath(source.toString());
                s.setName(source.getFileName().toString());
                output.setSource(s);
                output.setLine(line);
            }
            client.output(output);
        }

        /**
         * Returns once the client has processed everything this session sent so far: a reverse request is
         * answered only after the events written before it have been handled, on the same reader thread.
         */
        public void awaitDelivered() throws Exception {
            RunInTerminalRequestArguments ping = new RunInTerminalRequestArguments();
            ping.setArgs(new String[0]);
            ping.setCwd("");
            try {
                client.runInTerminal(ping).get(10, TimeUnit.SECONDS);
            } catch (ExecutionException answeredWithAnError) {
                // The client does not run terminals; any answer at all is the acknowledgement we wanted.
            }
        }

        /** Sends {@code exited} with {@code code} — java-debug's carries 0 whatever the program exited with. */
        public void exited(int code) {
            ExitedEventArguments args = new ExitedEventArguments();
            args.setExitCode(code);
            client.exited(args);
        }

        public void terminate() {
            client.terminated(new TerminatedEventArguments());
        }

        /** java-debug's non-standard {@code processid} event: the process it launched. */
        public void processId(long pid) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("processId", pid);
            body.put("shellProcessId", 0);
            remote.notify("processid", body);
        }

        /** The adapter vanishes (jdtls killed): the connection drops with no {@code terminated} event. */
        public void dropConnection() throws IOException {
            socket.close();
        }

        /**
         * The reverse request java-debug sends for a launch with {@code console: integratedTerminal}: the
         * client is to start {@code argv} itself. Completes with the client's answer (the process id).
         */
        public CompletableFuture<RunInTerminalResponse> runInTerminal(
                String cwd, List<String> argv, Map<String, String> env) {
            RunInTerminalRequestArguments request = new RunInTerminalRequestArguments();
            request.setKind(RunInTerminalRequestArgumentsKind.INTEGRATED);
            request.setTitle("Debug: Echo");
            request.setCwd(cwd);
            request.setArgs(argv.toArray(new String[0]));
            request.setEnv(env);
            return client.runInTerminal(request);
        }

        // --- IDebugProtocolServer -------------------------------------------------------------------

        /** The {@code completions} requests received, in order. */
        public final List<CompletionsArguments> completionRequests = new CopyOnWriteArrayList<>();

        @Override
        public CompletableFuture<CompletionsResponse> completions(CompletionsArguments args) {
            record("completions");
            completionRequests.add(args);
            CompletionsResponse r = new CompletionsResponse();
            List<CompletionItem> scripted = completions;
            r.setTargets(scripted == null ? new CompletionItem[0] : scripted.toArray(new CompletionItem[0]));
            return CompletableFuture.completedFuture(r);
        }

        @Override
        public CompletableFuture<Capabilities> initialize(InitializeRequestArguments args) {
            initializeArgs = args;
            record("initialize");
            Capabilities capabilities = new Capabilities();
            capabilities.setSupportsSetVariable(true); // it answers setVariable: said, as an adapter must
            if (exceptionInfo != null) {
                capabilities.setSupportsExceptionInfoRequest(true);
            }
            if (delayedStackTraceLoading) {
                capabilities.setSupportsDelayedStackTraceLoading(true);
            }
            if (gotoTargets) {
                capabilities.setSupportsGotoTargetsRequest(true);
            }
            if (breakpointLocations) {
                capabilities.setSupportsBreakpointLocationsRequest(true);
            }
            if (restartFrame) {
                capabilities.setSupportsRestartFrame(true);
            }
            if (exceptionFilters != null) {
                capabilities.setExceptionBreakpointFilters(exceptionFilters);
                capabilities.setSupportsExceptionFilterOptions(true);
            }
            if (stepBack) {
                capabilities.setSupportsStepBack(true);
            }
            if (conditionalBreakpoints) {
                capabilities.setSupportsConditionalBreakpoints(true);
                capabilities.setSupportsHitConditionalBreakpoints(true);
            }
            if (lowLevel) {
                capabilities.setSupportsDisassembleRequest(true);
                capabilities.setSupportsReadMemoryRequest(true);
                capabilities.setSupportsWriteMemoryRequest(!readOnlyMemory);
                capabilities.setSupportsSteppingGranularity(true);
                capabilities.setSupportsInstructionBreakpoints(true);
            }
            if (stepInTargets) {
                capabilities.setSupportsStepInTargetsRequest(true);
            }
            if (exceptionOptions) {
                capabilities.setSupportsExceptionOptions(true);
            }
            if (logPoints) {
                capabilities.setSupportsLogPoints(true);
            }
            if (memberBreakpoints) {
                capabilities.setSupportsFunctionBreakpoints(true);
                capabilities.setSupportsDataBreakpoints(true);
            }
            if (dataBreakpointBytes) {
                capabilities.setSupportsDataBreakpoints(true);
                capabilities.setSupportsDataBreakpointBytes(true);
            }
            if (terminateThreads) {
                capabilities.setSupportsTerminateThreadsRequest(true);
            }
            if (completions != null) {
                capabilities.setSupportsCompletionsRequest(true);
            }
            if (loadedSources != null) {
                capabilities.setSupportsLoadedSourcesRequest(true);
            }
            if (modules != null) {
                capabilities.setSupportsModulesRequest(true);
            }
            CompletableFuture<Capabilities> reply = CompletableFuture.completedFuture(capabilities);
            if (!javaDebug) {
                // The event follows the response, as the protocol orders them.
                CompletableFuture.runAsync(() -> client.initialized(), ASYNC);
            }
            return reply;
        }

        @Override
        public CompletableFuture<Void> launch(Map<String, Object> args) {
            launchArgs = args;
            record("launch");
            if (launchFailure != null) {
                return refused(launchFailure, launchFailureBody);
            }
            if (!first && childLaunchFailure != null) {
                return refused(childLaunchFailure);
            }
            if (multiSession && first) {
                CompletableFuture.runAsync(this::requestChildSession, ASYNC);
            }
            CompletableFuture<Void> gate = launchGate;
            if (gate == null) {
                createJavaDebugSession();
                return CompletableFuture.completedFuture(null);
            }
            return gate.thenApply(
                    v -> { // the adapter still starting the JVM until the gate opens
                        createJavaDebugSession();
                        return v;
                    });
        }

        /** java-debug: the launch/attach handler creates the session and says {@code initialized} before answering. */
        private void createJavaDebugSession() {
            if (javaDebug) {
                sessionCreated = true;
                client.initialized(); // written before this request's answer, as java-debug does
            }
        }

        /** java-debug's refusal of a configuration request before its session exists, else null. */
        private <T> CompletableFuture<T> beforeSession() {
            return javaDebug && !sessionCreated ? refused(EMPTY_DEBUG_SESSION) : null;
        }

        @Override
        public CompletableFuture<Void> attach(Map<String, Object> args) {
            launchArgs = args;
            attached = true;
            record("attach");
            if (launchFailure != null) {
                return refused(launchFailure, launchFailureBody);
            }
            createJavaDebugSession();
            return CompletableFuture.completedFuture(null);
        }

        /** The id {@code threads} names this session's main thread by (js-debug numbers threads across sessions). */
        public volatile int mainThread = 7;

        /** Root only: asks the client for another child session (a forked process, a worker). */
        public void requestChild() {
            CompletableFuture.runAsync(this::requestChildSession, ASYNC);
        }

        private void requestChildSession() {
            Map<String, Object> configuration = new LinkedHashMap<>();
            configuration.put("type", "pwa-node");
            configuration.put("name", "app.js [1234]");
            configuration.put("__pendingTargetId", PENDING_TARGET);
            StartDebuggingRequestArguments args = new StartDebuggingRequestArguments();
            args.setRequest(StartDebuggingRequestArgumentsType.LAUNCH);
            args.setConfiguration(configuration);
            client.startDebugging(args).whenComplete((v, error) -> {
                if (error != null) {
                    startDebuggingAnswered.completeExceptionally(error);
                } else {
                    startDebuggingAnswered.complete(null);
                }
            });
        }

        @Override
        public CompletableFuture<SetBreakpointsResponse> setBreakpoints(SetBreakpointsArguments args) {
            breakpoints.add(args);
            record("setBreakpoints");
            CompletableFuture<SetBreakpointsResponse> early = beforeSession();
            if (early != null) {
                return early;
            }
            if (breakpointFailure != null) {
                return refused(breakpointFailure);
            }
            SetBreakpointsResponse response = new SetBreakpointsResponse();
            var answer = breakpointAnswer;
            if (answer != null) {
                response.setBreakpoints(answer.apply(args).toArray(new Breakpoint[0]));
            }
            return breakpointAnswerHeld.thenApply(v -> response);
        }

        @Override
        public CompletableFuture<SetFunctionBreakpointsResponse> setFunctionBreakpoints(
                SetFunctionBreakpointsArguments args) {
            List<String> names = new ArrayList<>();
            for (var b : args.getBreakpoints()) {
                names.add(b.getName());
            }
            functionBreakpoints.add(names);
            record("setFunctionBreakpoints");
            CompletableFuture<Void> gate = memberBreakpointGate;
            var answer = new SetFunctionBreakpointsResponse();
            return gate == null ? CompletableFuture.completedFuture(answer) : gate.thenApply(v -> answer);
        }

        @Override
        public CompletableFuture<SetDataBreakpointsResponse> setDataBreakpoints(SetDataBreakpointsArguments args) {
            List<String> ids = new ArrayList<>();
            for (var b : args.getBreakpoints()) {
                ids.add(b.getDataId() + "/" + b.getAccessType());
            }
            dataBreakpoints.add(ids);
            record("setDataBreakpoints");
            CompletableFuture<Void> gate = memberBreakpointGate;
            var answer = new SetDataBreakpointsResponse();
            List<Breakpoint> set = new ArrayList<>();
            for (var b : args.getBreakpoints()) {
                boolean unset = !unsettableWatch.isEmpty() && b.getDataId().startsWith("mem:" + unsettableWatch + ":");
                Breakpoint one = new Breakpoint();
                one.setVerified(!unset);
                if (unset) {
                    one.setMessage("no hardware watchpoint left");
                }
                set.add(one);
            }
            answer.setBreakpoints(set.toArray(new Breakpoint[0]));
            return gate == null ? CompletableFuture.completedFuture(answer) : gate.thenApply(v -> answer);
        }

        @Override
        public CompletableFuture<DataBreakpointInfoResponse> dataBreakpointInfo(DataBreakpointInfoArguments args) {
            record("dataBreakpointInfo");
            dataInfoRequests.add(args);
            var r = new DataBreakpointInfoResponse();
            if (Boolean.TRUE.equals(args.getAsAddress())) {
                if (args.getName().equals(unwatchableAddress)) {
                    r.setDescription("Cannot watch an unmapped address");
                    return CompletableFuture.completedFuture(r);
                }
                r.setDataId("mem:" + args.getName() + ":" + args.getBytes());
                r.setDescription(args.getBytes() + " bytes at " + args.getName());
                r.setAccessTypes(new org.eclipse.lsp4j.debug.DataBreakpointAccessType[] {
                    org.eclipse.lsp4j.debug.DataBreakpointAccessType.READ,
                    org.eclipse.lsp4j.debug.DataBreakpointAccessType.WRITE
                });
                return CompletableFuture.completedFuture(r);
            }
            r.setDescription(args.getName());
            if ("count".equals(args.getName())) {
                r.setDataId("demo.Args#count");
            }
            return CompletableFuture.completedFuture(r);
        }

        @Override
        public CompletableFuture<SetExceptionBreakpointsResponse> setExceptionBreakpoints(
                SetExceptionBreakpointsArguments args) {
            exceptionBreakpoints.add(args);
            record("setExceptionBreakpoints");
            CompletableFuture<SetExceptionBreakpointsResponse> early = beforeSession();
            return early != null ? early : CompletableFuture.completedFuture(new SetExceptionBreakpointsResponse());
        }

        @Override
        public CompletableFuture<Void> configurationDone(ConfigurationDoneArguments args) {
            record("configurationDone");
            CompletableFuture<Void> early = beforeSession();
            if (early != null) {
                return early;
            }
            configured.countDown();
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletableFuture<ThreadsResponse> threads() {
            String failure = threadsFailure; // read before the request is announced: a test may clear it then
            record("threads");
            if (failure != null) {
                return refused(failure);
            }
            CompletableFuture<Void> gate = threadsGate;
            if (gate != null) {
                return gate.thenApply(v -> threadsAnswer());
            }
            return CompletableFuture.completedFuture(threadsAnswer());
        }

        private ThreadsResponse threadsAnswer() {
            List<org.eclipse.lsp4j.debug.Thread> all = new ArrayList<>();
            all.add(thread(mainThread, "main"));
            for (int id : runningThreads) {
                all.add(thread(id, "worker-" + id));
            }
            for (int id : idleThreads) {
                all.add(thread(id, "pool-" + id));
            }
            ThreadsResponse response = new ThreadsResponse();
            response.setThreads(all.toArray(new org.eclipse.lsp4j.debug.Thread[0]));
            return response;
        }

        private static org.eclipse.lsp4j.debug.Thread thread(int id, String name) {
            org.eclipse.lsp4j.debug.Thread thread = new org.eclipse.lsp4j.debug.Thread();
            thread.setId(id);
            thread.setName(name);
            return thread;
        }

        @Override
        public CompletableFuture<StackTraceResponse> stackTrace(StackTraceArguments args) {
            record("stackTrace");
            stackTraceRequests.add(args);
            beforeStackTraceAnswer.run();
            if (runningThreads.contains(args.getThreadId())) {
                return refused("Thread " + args.getThreadId() + " is not suspended");
            }
            StackTraceResponse response = new StackTraceResponse();
            List<StackFrame> scripted = threadFrames.getOrDefault(args.getThreadId(), frames);
            if (scripted != null) {
                // An adapter that pages returns the window asked for and says how many there are in all.
                int from = args.getStartFrame() == null ? 0 : Math.min(args.getStartFrame(), scripted.size());
                int levels = args.getLevels() == null || args.getLevels() == 0 ? scripted.size() : args.getLevels();
                boolean pages = delayedStackTraceLoading || javaDebug; // java-debug pages without saying so
                int to = pages ? Math.min(scripted.size(), from + levels) : scripted.size();
                response.setStackFrames(scripted.subList(pages ? from : 0, to).toArray(new StackFrame[0]));
                response.setTotalFrames(scripted.size());
                return CompletableFuture.completedFuture(response);
            }
            StackFrame frame = new StackFrame();
            frame.setId(1);
            frame.setName(first && multiSession ? "root" : "debuggee");
            frame.setLine(frameLine);
            if (lowLevel) {
                frame.setInstructionPointerReference(LOW_LEVEL_IP);
            }
            if (framePath != null) {
                Source source = new Source();
                source.setPath(framePath);
                frame.setSource(source);
            }
            response.setStackFrames(new StackFrame[] {frame});
            return CompletableFuture.completedFuture(response);
        }

        @Override
        public CompletableFuture<Void> next(NextArguments args) {
            nexts.add(args);
            record("next");
            return stepResult();
        }

        @Override
        public CompletableFuture<Void> stepIn(StepInArguments args) {
            stepIns.add(args);
            record("stepIn");
            return stepResult();
        }

        @Override
        public CompletableFuture<Void> stepOut(StepOutArguments args) {
            record("stepOut");
            return stepResult();
        }

        private CompletableFuture<Void> stepResult() {
            String failure = stepFailure;
            if (failure == null) {
                return CompletableFuture.completedFuture(null);
            }
            return CompletableFuture.failedFuture(
                    new ResponseErrorException(new ResponseError(ResponseErrorCode.RequestFailed, failure, null)));
        }

        @Override
        public CompletableFuture<ContinueResponse> continue_(ContinueArguments args) {
            continuedThreads.add(args.getThreadId());
            record("continue");
            ContinueResponse response = new ContinueResponse();
            response.setAllThreadsContinued(allThreadsContinued);
            return CompletableFuture.completedFuture(response);
        }

        @Override
        public CompletableFuture<Void> disconnect(DisconnectArguments args) {
            terminateDebuggee = args == null ? null : args.getTerminateDebuggee();
            record("disconnect");
            disconnected.countDown();
            CountDownLatch hold = holdDisconnect;
            if (hold != null) {
                return CompletableFuture.runAsync(
                        () -> {
                            try {
                                hold.await();
                            } catch (InterruptedException e) {
                                Thread.currentThread().interrupt();
                            }
                        },
                        ASYNC);
            }
            return CompletableFuture.completedFuture(null);
        }
        // --- scripted inspection: scopes, variables, evaluate, setVariable -----------------------------

        /** The reference of the one "Locals" scope every {@code scopes} request answers with. */
        public static final int LOCALS = 1000;

        /** Container reference → its children, as the test scripted them (see {@link #variable}). */
        public final Map<Integer, List<Variable>> variables = new ConcurrentHashMap<>();
        /** Container reference → the length of an int array whose {@code [i]} children are generated. */
        public final Map<Integer, Integer> arrays = new ConcurrentHashMap<>();
        /** Whether a {@code start}/{@code count} request for an array is honoured (else: every element). */
        public volatile boolean pagingHonoured = true;
        /** Every {@code variables} request, in arrival order. */
        public final List<VariablesArguments> variableRequests = new CopyOnWriteArrayList<>();
        /** When set, every {@code setVariable} is refused with this message. */
        public volatile String setVariableFailure;
        /** Every {@code stackTrace} request, in arrival order. */
        public final List<StackTraceArguments> stackTraceRequests = new CopyOnWriteArrayList<>();

        /** What happens at the adapter between a {@code stackTrace} request and its answer. */
        public volatile Runnable beforeStackTraceAnswer = () -> {};
        /** When set, {@code stackTrace} answers these frames instead of the single default one. */
        public volatile List<StackFrame> frames;
        /** A thread's own frames, in place of {@link #frames} (or the default one) for that thread. */
        public final Map<Integer, List<StackFrame>> threadFrames = new ConcurrentHashMap<>();
        /** Extra threads that are listed but not suspended: their {@code stackTrace} is refused. */
        public final List<Integer> runningThreads = new CopyOnWriteArrayList<>();
        /** Extra threads that are listed and suspended, named {@code pool-<id>}: their stack is the main thread's. */
        public final List<Integer> idleThreads = new CopyOnWriteArrayList<>();

        /** A child for {@link #variables}; {@code reference > 0} makes it expandable. */
        public static Variable variable(String name, String value, int reference) {
            Variable v = new Variable();
            v.setName(name);
            v.setValue(value);
            v.setVariablesReference(reference);
            return v;
        }

        /** An expandable array child for {@link #variables} that reports its length, as a paging adapter does. */
        public Variable array(String name, int reference, int length) {
            arrays.put(reference, length);
            Variable v = variable(name, "int[" + length + "]", reference);
            v.setIndexedVariables(length);
            return v;
        }

        /** A frame for {@link #frames}; {@code path} may be null (or not a file at all). */
        public static StackFrame frame(int id, String name, String path, int line) {
            StackFrame frame = new StackFrame();
            frame.setId(id);
            frame.setName(name);
            frame.setLine(line);
            if (path != null) {
                Source source = new Source();
                source.setPath(path);
                frame.setSource(source);
            }
            return frame;
        }

        private static <T> CompletableFuture<T> refused(String message) {
            return refused(message, null);
        }

        private static <T> CompletableFuture<T> refused(String message, Object body) {
            return CompletableFuture.failedFuture(
                    new ResponseErrorException(new ResponseError(ResponseErrorCode.RequestFailed, message, body)));
        }

        @Override
        public CompletableFuture<ScopesResponse> scopes(ScopesArguments args) {
            record("scopes");
            Scope scope = new Scope();
            scope.setName("Locals");
            scope.setVariablesReference(LOCALS);
            scope.setExpensive(false);
            ScopesResponse response = new ScopesResponse();
            response.setScopes(new Scope[] {scope});
            return CompletableFuture.completedFuture(response);
        }

        @Override
        public CompletableFuture<VariablesResponse> variables(VariablesArguments args) {
            variableRequests.add(args);
            record("variables");
            List<Variable> out = new ArrayList<>();
            Integer length = arrays.get(args.getVariablesReference());
            if (length != null) {
                int from = 0;
                int to = length;
                if (pagingHonoured && args.getCount() != null && args.getCount() > 0) {
                    from = Math.min(length, args.getStart() == null ? 0 : args.getStart());
                    to = Math.min(length, from + args.getCount());
                }
                for (int i = from; i < to; i++) {
                    out.add(variable("[" + i + "]", Integer.toString(i), 0));
                }
            } else {
                out.addAll(variables.getOrDefault(args.getVariablesReference(), List.of()));
            }
            VariablesResponse response = new VariablesResponse();
            response.setVariables(out.toArray(new Variable[0]));
            return CompletableFuture.completedFuture(response);
        }

        /** The type {@code evaluate} gives an expression's value (none for the rest). */
        public final Map<String, String> evaluateTypes = new ConcurrentHashMap<>();

        /** What {@code evaluate} answers for an expression, in place of {@code val(<expression>)}. */
        public final Map<String, String> evaluateResults = new ConcurrentHashMap<>();

        /** Evaluates to {@code val(<expression>)}; an expression starting with {@code bad} is refused. */
        @Override
        public CompletableFuture<EvaluateResponse> evaluate(EvaluateArguments args) {
            evaluateRequests.add(args);
            record("evaluate");
            if (args.getExpression().startsWith("bad")) {
                return refused("Cannot evaluate: " + args.getExpression());
            }
            var gate = evaluateGate;
            if (gate != null) {
                return gate;
            }
            EvaluateResponse response = new EvaluateResponse();
            String scripted = evaluateResults.get(args.getExpression());
            response.setResult(scripted != null ? scripted : "val(" + args.getExpression() + ")");
            response.setType(evaluateTypes.get(args.getExpression()));
            if (lowLevel && !args.getExpression().contains("noaddress")) {
                response.setMemoryReference("0x2000");
            }
            return CompletableFuture.completedFuture(response);
        }

        /** Every {@code next} request, in arrival order (its granularity). */
        public final List<NextArguments> nexts = new CopyOnWriteArrayList<>();

        /** Every {@code disassemble} request, in arrival order. */
        public final List<DisassembleArguments> disassembles = new CopyOnWriteArrayList<>();

        /** Every {@code setInstructionBreakpoints} request, in arrival order. */
        public final List<SetInstructionBreakpointsArguments> instructionBreakpointSets = new CopyOnWriteArrayList<>();

        @Override
        public CompletableFuture<SetInstructionBreakpointsResponse> setInstructionBreakpoints(
                SetInstructionBreakpointsArguments args) {
            instructionBreakpointSets.add(args);
            record("setInstructionBreakpoints");
            if (instructionBreakpointsFail) {
                return CompletableFuture.failedFuture(
                        new ResponseErrorException(new ResponseError(1, "adapter fell over", null)));
            }
            InstructionBreakpoint[] asked = args.getBreakpoints();
            Breakpoint[] out = new Breakpoint[asked.length];
            for (int i = 0; i < asked.length; i++) {
                out[i] = new Breakpoint();
                boolean refused = asked[i].getInstructionReference().equals(unsettableInstruction);
                out[i].setVerified(!refused);
                if (refused) {
                    out[i].setMessage("no code here");
                }
            }
            SetInstructionBreakpointsResponse response = new SetInstructionBreakpointsResponse();
            response.setBreakpoints(out);
            return CompletableFuture.completedFuture(response);
        }

        /** Every {@code writeMemory} request, in arrival order. */
        public final List<WriteMemoryArguments> memoryWrites = new CopyOnWriteArrayList<>();

        /** The bytes {@code writeMemory} wrote, by address: reads show them. */
        private final Map<Long, Byte> written = new ConcurrentHashMap<>();

        @Override
        public CompletableFuture<WriteMemoryResponse> writeMemory(WriteMemoryArguments args) {
            memoryWrites.add(args);
            record("writeMemory");
            if (writeMemoryFails) {
                return refused("Cannot access memory");
            }
            byte[] data = Base64.getDecoder().decode(args.getData());
            int count = writeMemoryPartly ? Math.min(1, data.length) : data.length;
            long at = Long.decode(args.getMemoryReference()) + (args.getOffset() == null ? 0 : args.getOffset());
            for (int i = 0; i < count; i++) {
                written.put(at + i, data[i]);
            }
            WriteMemoryResponse response = new WriteMemoryResponse();
            if (writeMemoryPartly) {
                response.setBytesWritten(count);
            }
            return CompletableFuture.completedFuture(response);
        }

        /** Every {@code readMemory} request, in arrival order. */
        public final List<ReadMemoryArguments> memoryReads = new CopyOnWriteArrayList<>();

        @Override
        public CompletableFuture<DisassembleResponse> disassemble(DisassembleArguments args) {
            disassembles.add(args);
            record("disassemble");
            long base = Long.decode(args.getMemoryReference());
            int bytes = args.getOffset() == null ? 0 : args.getOffset();
            base += bytes;
            if (bytes != 0 && outOfStepListings > 0) {
                outOfStepListings--;
                base += 1 - Math.floorMod(bytes, 4); // one byte into an instruction, however far back
            }
            int from = args.getInstructionOffset() == null ? 0 : args.getInstructionOffset();
            DisassembledInstruction[] out = new DisassembledInstruction[args.getInstructionCount()];
            for (int i = 0; i < out.length; i++) {
                DisassembledInstruction d = new DisassembledInstruction();
                d.setAddress(String.format("0x%08x", base + (long) (from + i) * 4));
                d.setInstruction("nop " + (from + i));
                d.setSymbol("main");
                if (framePath != null) {
                    Source source = new Source();
                    source.setPath(framePath);
                    d.setLocation(source);
                    d.setLine(frameLine + (from + i) / 4); // four instructions a line
                }
                out[i] = d;
            }
            DisassembleResponse response = new DisassembleResponse();
            response.setInstructions(out);
            return CompletableFuture.completedFuture(response);
        }

        @Override
        public CompletableFuture<ReadMemoryResponse> readMemory(ReadMemoryArguments args) {
            memoryReads.add(args);
            record("readMemory");
            if (args.getMemoryReference().equals("0xdead")) {
                return refused("Cannot access memory at address 0xdead");
            }
            byte[] data = new byte[args.getCount()];
            byte[] hello = "hello".getBytes(StandardCharsets.US_ASCII);
            if (args.getOffset() == null || args.getOffset() == 0) {
                System.arraycopy(hello, 0, data, 0, Math.min(hello.length, data.length));
            }
            ReadMemoryResponse response = new ReadMemoryResponse();
            long at = Long.decode(args.getMemoryReference()) + (args.getOffset() == null ? 0 : args.getOffset());
            for (int i = 0; i < data.length; i++) {
                Byte b = written.get(at + i);
                if (b != null) {
                    data[i] = b;
                }
            }
            response.setAddress(String.format("0x%x", at));
            response.setData(Base64.getEncoder().encodeToString(data));
            return CompletableFuture.completedFuture(response);
        }

        /** Every {@code setExpression} request, in arrival order. */
        public final List<SetExpressionArguments> setExpressions = new CopyOnWriteArrayList<>();

        /**
         * Assigns as debugpy does: answers the value it was given, as {@code set(<value>)}; an expression starting with
         * {@code bad} is refused. Answered whether or not {@code supportsSetExpression} was said (a test says it).
         */
        @Override
        public CompletableFuture<SetExpressionResponse> setExpression(SetExpressionArguments args) {
            setExpressions.add(args);
            record("setExpression");
            if (args.getExpression().startsWith("bad")) {
                return refused("Cannot assign to " + args.getExpression());
            }
            SetExpressionResponse response = new SetExpressionResponse();
            response.setValue("set(" + args.getValue() + ")");
            return CompletableFuture.completedFuture(response);
        }

        @Override
        public CompletableFuture<SetVariableResponse> setVariable(SetVariableArguments args) {
            record("setVariable");
            String failure = setVariableFailure;
            if (failure != null) {
                return refused(failure);
            }
            SetVariableResponse response = new SetVariableResponse();
            response.setValue(args.getValue());
            if (setVariableWithoutValue) {
                try { // the setter refuses null; the wire can still carry an answer without it
                    Field value = response.getClass().getDeclaredField("value");
                    value.setAccessible(true);
                    value.set(response, null);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            }
            return CompletableFuture.completedFuture(response);
        }
        // --- scripted control: pause, jump to line, continued ------------------------------------------

        /** The thread id of every {@code pause} request, in arrival order. */
        public final List<Integer> pausedThreads = new CopyOnWriteArrayList<>();
        /** The targets {@code gotoTargets} answers with; empty: the line has none. */
        public volatile List<Integer> gotoTargetIds = List.of();
        /** When set, every {@code gotoTargets} is refused with this message. */
        public volatile String gotoTargetsFailure;
        /** When set, every {@code goto} is refused with this message. */
        public volatile String gotoFailure;
        /** Every {@code gotoTargets} request, in arrival order. */
        public final List<GotoTargetsArguments> gotoTargetRequests = new CopyOnWriteArrayList<>();
        /** Every {@code goto} request, in arrival order. */
        public final List<GotoArguments> gotoRequests = new CopyOnWriteArrayList<>();
        /** When set, every {@code threads} request is refused with this message. */
        public volatile String threadsFailure;
        /** Every {@code evaluate} request, in arrival order. */
        public final List<EvaluateArguments> evaluateRequests = new CopyOnWriteArrayList<>();

        /** The {@code continued} event; {@code allThreads} null leaves the property out. */
        public void continued(int threadId, Boolean allThreads) {
            ContinuedEventArguments event = new ContinuedEventArguments();
            event.setThreadId(threadId);
            event.setAllThreadsContinued(allThreads);
            client.continued(event);
        }

        /** Every {@code dataBreakpointInfo} request, in arrival order. */
        public final List<DataBreakpointInfoArguments> dataInfoRequests = new CopyOnWriteArrayList<>();

        /** The threads {@code terminateThreads} was asked to end, in order. */
        public final List<Integer> terminatedThreads = new CopyOnWriteArrayList<>();

        @Override
        public CompletableFuture<Void> terminate(org.eclipse.lsp4j.debug.TerminateArguments args) {
            record("terminate");
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletableFuture<Void> terminateThreads(org.eclipse.lsp4j.debug.TerminateThreadsArguments args) {
            record("terminateThreads");
            for (int id : args.getThreadIds()) {
                if (unkillableThreads.contains(id)) {
                    return refused("Cannot terminate thread " + id);
                }
            }
            for (int id : args.getThreadIds()) {
                terminatedThreads.add(id);
                runningThreads.remove(Integer.valueOf(id));
                idleThreads.remove(Integer.valueOf(id));
            }
            return CompletableFuture.completedFuture(null);
        }

        /** A {@code memory} event: {@code count} bytes from {@code offset} after {@code reference} changed. */
        public void memory(String reference, int offset, int count) {
            org.eclipse.lsp4j.debug.MemoryEventArguments a = new org.eclipse.lsp4j.debug.MemoryEventArguments();
            a.setMemoryReference(reference);
            a.setOffset(offset);
            a.setCount(count);
            client.memory(a);
        }

        @Override
        public CompletableFuture<Void> pause(PauseArguments args) {
            pausedThreads.add(args.getThreadId());
            record("pause");
            return CompletableFuture.completedFuture(null);
        }

        /** The 1-based columns {@code breakpointLocations} answers on the line asked for; empty: none. */
        public volatile List<Integer> locationColumns = List.of();
        /** Every {@code breakpointLocations} request, in arrival order. */
        public final List<org.eclipse.lsp4j.debug.BreakpointLocationsArguments> locationRequests =
                new CopyOnWriteArrayList<>();

        @Override
        public CompletableFuture<org.eclipse.lsp4j.debug.BreakpointLocationsResponse> breakpointLocations(
                org.eclipse.lsp4j.debug.BreakpointLocationsArguments args) {
            locationRequests.add(args);
            record("breakpointLocations");
            List<org.eclipse.lsp4j.debug.BreakpointLocation> out = new ArrayList<>();
            for (int column : locationColumns) {
                var at = new org.eclipse.lsp4j.debug.BreakpointLocation();
                at.setLine(args.getLine());
                at.setColumn(column);
                out.add(at);
            }
            var response = new org.eclipse.lsp4j.debug.BreakpointLocationsResponse();
            response.setBreakpoints(out.toArray(new org.eclipse.lsp4j.debug.BreakpointLocation[0]));
            return CompletableFuture.completedFuture(response);
        }

        @Override
        public CompletableFuture<GotoTargetsResponse> gotoTargets(GotoTargetsArguments args) {
            gotoTargetRequests.add(args);
            record("gotoTargets");
            if (gotoTargetsFailure != null) {
                return refused(gotoTargetsFailure);
            }
            List<GotoTarget> targets = new ArrayList<>();
            for (int id : gotoTargetIds) {
                GotoTarget target = new GotoTarget();
                target.setId(id);
                target.setLabel("line " + args.getLine());
                target.setLine(args.getLine());
                targets.add(target);
            }
            GotoTargetsResponse response = new GotoTargetsResponse();
            response.setTargets(targets.toArray(new GotoTarget[0]));
            return CompletableFuture.completedFuture(response);
        }

        @Override
        public CompletableFuture<Void> goto_(GotoArguments args) {
            gotoRequests.add(args);
            record("goto");
            return gotoFailure != null ? refused(gotoFailure) : CompletableFuture.completedFuture(null);
        }

        // --- java-debug's hot code replace, restart frame and step-in targets -----------------------------

        /** Every {@code stepIn}, with its {@code targetId} (smart step into) when it has one. */
        public final List<StepInArguments> stepIns = new CopyOnWriteArrayList<>();

        /** The body every {@code redefineClasses} answers with, as java-debug words it. */
        public volatile Map<String, Object> redefineAnswer = Map.of("changedClasses", List.of());

        /** The {@code hotcodereplace} events ({changeType, message}) sent before each {@code redefineClasses} answer. */
        public volatile List<String[]> redefineNotices = List.of();

        /** When set, every {@code redefineClasses} is refused with this message. */
        public volatile String redefineFailure;

        /** When set, a {@code redefineClasses} is answered only once this completes (a replace still running). */
        public volatile CompletableFuture<Void> redefineGate;

        /** java-debug's own request: load the classes jdtls rebuilt into the running program. */
        @org.eclipse.lsp4j.jsonrpc.services.JsonRequest("redefineClasses")
        public CompletableFuture<Map<String, Object>> redefineClasses(Object args) {
            for (String[] notice : redefineNotices) {
                hotCodeReplace(notice[0], notice[1]); // java-debug reports progress and problems before answering
            }
            record("redefineClasses");
            CompletableFuture<Map<String, Object>> answer = redefineFailure != null
                    ? refused(redefineFailure)
                    : CompletableFuture.completedFuture(redefineAnswer);
            CompletableFuture<Void> gate = redefineGate;
            return gate == null ? answer : gate.thenCompose(v -> answer);
        }

        /** The thread id of a java-debug {@code pauseAll} / {@code continueAll} request's arguments. */
        private static int threadIdOf(Object args) {
            JsonElement json = args instanceof JsonElement el ? el : new Gson().toJsonTree(args);
            return json.getAsJsonObject().get("threadId").getAsInt();
        }

        /** java-debug's own request: suspend every thread (its thread id joins {@link #pausedThreads}). */
        @org.eclipse.lsp4j.jsonrpc.services.JsonRequest("pauseAll")
        public CompletableFuture<Object> pauseAll(Object args) {
            pausedThreads.add(threadIdOf(args));
            record("pauseAll");
            return CompletableFuture.completedFuture(null);
        }

        /** java-debug's own request: resume every thread (its thread id joins {@link #continuedThreads}). */
        @org.eclipse.lsp4j.jsonrpc.services.JsonRequest("continueAll")
        public CompletableFuture<Object> continueAll(Object args) {
            continuedThreads.add(threadIdOf(args));
            record("continueAll");
            return CompletableFuture.completedFuture(null);
        }

        /** java-debug's non-standard {@code hotcodereplace} event. */
        public void hotCodeReplace(String changeType, String message) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("changeType", changeType);
            body.put("message", message);
            remote.notify("hotcodereplace", body);
        }

        /** The frame id of every {@code restartFrame}. */
        public final List<Integer> restartedFrames = new CopyOnWriteArrayList<>();

        @Override
        public CompletableFuture<Void> stepBack(StepBackArguments args) {
            record("stepBack");
            return stepResult();
        }

        @Override
        public CompletableFuture<Void> reverseContinue(ReverseContinueArguments args) {
            record("reverseContinue");
            return stepResult();
        }

        /** Says, after {@code initialize}, that the session now steps back (a {@code capabilities} event, as Delve on rr). */
        public void announceStepBack() {
            Capabilities c = new Capabilities();
            c.setSupportsStepBack(true);
            CapabilitiesEventArguments args = new CapabilitiesEventArguments();
            args.setCapabilities(c);
            client.capabilities(args);
        }

        @Override
        public CompletableFuture<Void> restartFrame(RestartFrameArguments args) {
            restartedFrames.add(args.getFrameId());
            record("restartFrame");
            return stepResult();
        }

        /** The labels {@code stepInTargets} answers with; target ids are 100, 101, … in this order. */
        public volatile List<String> stepTargetLabels = List.of();

        /** The frame id of every {@code stepInTargets}. */
        public final List<Integer> stepTargetFrames = new CopyOnWriteArrayList<>();

        @Override
        public CompletableFuture<StepInTargetsResponse> stepInTargets(StepInTargetsArguments args) {
            stepTargetFrames.add(args.getFrameId());
            record("stepInTargets");
            List<StepInTarget> targets = new ArrayList<>();
            List<String> labels = stepTargetLabels;
            for (int i = 0; i < labels.size(); i++) {
                StepInTarget t = new StepInTarget();
                t.setId(100 + i);
                t.setLabel(labels.get(i));
                t.setLine(frameLine);
                targets.add(t);
            }
            StepInTargetsResponse response = new StepInTargetsResponse();
            response.setTargets(targets.toArray(new StepInTarget[0]));
            return CompletableFuture.completedFuture(response);
        }
    }
}
