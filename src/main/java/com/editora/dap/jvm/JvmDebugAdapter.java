package com.editora.dap.jvm;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.editora.process.ProcessRegistry;
import com.editora.process.ProcessRunner;
import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.sun.jdi.AbsentInformationException;
import com.sun.jdi.ArrayReference;
import com.sun.jdi.Bootstrap;
import com.sun.jdi.ClassNotPreparedException;
import com.sun.jdi.Field;
import com.sun.jdi.IncompatibleThreadStateException;
import com.sun.jdi.InvalidStackFrameException;
import com.sun.jdi.LocalVariable;
import com.sun.jdi.Location;
import com.sun.jdi.Method;
import com.sun.jdi.ObjectCollectedException;
import com.sun.jdi.ObjectReference;
import com.sun.jdi.PrimitiveValue;
import com.sun.jdi.ReferenceType;
import com.sun.jdi.StringReference;
import com.sun.jdi.ThreadReference;
import com.sun.jdi.VMDisconnectedException;
import com.sun.jdi.Value;
import com.sun.jdi.VirtualMachine;
import com.sun.jdi.connect.AttachingConnector;
import com.sun.jdi.connect.Connector;
import com.sun.jdi.connect.IllegalConnectorArgumentsException;
import com.sun.jdi.connect.ListeningConnector;
import com.sun.jdi.event.BreakpointEvent;
import com.sun.jdi.event.ClassPrepareEvent;
import com.sun.jdi.event.Event;
import com.sun.jdi.event.EventSet;
import com.sun.jdi.event.ExceptionEvent;
import com.sun.jdi.event.MethodExitEvent;
import com.sun.jdi.event.StepEvent;
import com.sun.jdi.event.VMStartEvent;
import com.sun.jdi.request.BreakpointRequest;
import com.sun.jdi.request.ClassPrepareRequest;
import com.sun.jdi.request.EventRequest;
import com.sun.jdi.request.EventRequestManager;
import com.sun.jdi.request.ExceptionRequest;
import com.sun.jdi.request.MethodExitRequest;
import com.sun.jdi.request.StepRequest;
import org.eclipse.lsp4j.debug.Breakpoint;
import org.eclipse.lsp4j.debug.BreakpointEventArguments;
import org.eclipse.lsp4j.debug.BreakpointEventArgumentsReason;
import org.eclipse.lsp4j.debug.Capabilities;
import org.eclipse.lsp4j.debug.ConfigurationDoneArguments;
import org.eclipse.lsp4j.debug.ContinueArguments;
import org.eclipse.lsp4j.debug.ContinueResponse;
import org.eclipse.lsp4j.debug.DisconnectArguments;
import org.eclipse.lsp4j.debug.EvaluateArguments;
import org.eclipse.lsp4j.debug.EvaluateResponse;
import org.eclipse.lsp4j.debug.ExceptionBreakpointsFilter;
import org.eclipse.lsp4j.debug.ExitedEventArguments;
import org.eclipse.lsp4j.debug.InitializeRequestArguments;
import org.eclipse.lsp4j.debug.NextArguments;
import org.eclipse.lsp4j.debug.OutputEventArguments;
import org.eclipse.lsp4j.debug.PauseArguments;
import org.eclipse.lsp4j.debug.RunInTerminalRequestArguments;
import org.eclipse.lsp4j.debug.RunInTerminalRequestArgumentsKind;
import org.eclipse.lsp4j.debug.Scope;
import org.eclipse.lsp4j.debug.ScopesArguments;
import org.eclipse.lsp4j.debug.ScopesResponse;
import org.eclipse.lsp4j.debug.SetBreakpointsArguments;
import org.eclipse.lsp4j.debug.SetBreakpointsResponse;
import org.eclipse.lsp4j.debug.SetExceptionBreakpointsArguments;
import org.eclipse.lsp4j.debug.SetExceptionBreakpointsResponse;
import org.eclipse.lsp4j.debug.Source;
import org.eclipse.lsp4j.debug.SourceBreakpoint;
import org.eclipse.lsp4j.debug.StackFrame;
import org.eclipse.lsp4j.debug.StackFramePresentationHint;
import org.eclipse.lsp4j.debug.StackTraceArguments;
import org.eclipse.lsp4j.debug.StackTraceResponse;
import org.eclipse.lsp4j.debug.StepInArguments;
import org.eclipse.lsp4j.debug.StepOutArguments;
import org.eclipse.lsp4j.debug.StoppedEventArguments;
import org.eclipse.lsp4j.debug.StoppedEventArgumentsReason;
import org.eclipse.lsp4j.debug.TerminateArguments;
import org.eclipse.lsp4j.debug.TerminatedEventArguments;
import org.eclipse.lsp4j.debug.Thread;
import org.eclipse.lsp4j.debug.ThreadsResponse;
import org.eclipse.lsp4j.debug.Variable;
import org.eclipse.lsp4j.debug.VariablesArguments;
import org.eclipse.lsp4j.debug.VariablesResponse;
import org.eclipse.lsp4j.debug.services.IDebugProtocolClient;
import org.eclipse.lsp4j.debug.services.IDebugProtocolServer;
import org.eclipse.lsp4j.jsonrpc.ResponseErrorException;
import org.eclipse.lsp4j.jsonrpc.messages.ResponseError;
import org.eclipse.lsp4j.jsonrpc.messages.ResponseErrorCode;
import org.jspecify.annotations.Nullable;

/**
 * A Debug Adapter Protocol server for programs in any JVM language — Editora's own, built on JDI, for the
 * languages no other adapter covers (Groovy first). See {@link JvmSourceMap} for why java-debug cannot.
 *
 * <p><b>Launch.</b> The {@code launch} request names the program's command line ({@code argv}), folder, extra
 * environment, and the environment variable that carries JVM options to its JVM ({@code jvmOptionsVariable},
 * {@code JAVA_OPTS} for Groovy). The adapter listens for the JVM on a loopback port, puts
 * {@code -agentlib:jdwp=…,server=n,suspend=y,address=127.0.0.1:<port>} in that variable, and has the client
 * start the program ({@code runInTerminal}, so its output, input and exit code go wherever the client shows
 * them) — or starts it itself and forwards its output, for a client that does not offer that. The JVM
 * connects back before it runs anything, so breakpoints are in place when the first line runs. A program that
 * {@code java} starts itself (a compiled Kotlin program's {@code java -jar}) takes the agent on its command line
 * instead ({@code jvmOptionsInArgv}): {@code JDK_JAVA_OPTIONS} would work too, but the launcher announces it on
 * stderr.
 *
 * <p><b>Attach.</b> The {@code attach} request names a JVM listening for a debugger ({@code hostName},
 * {@code port}) — one a build tool started with {@code -agentlib:jdwp=…,server=y} — and connects to it. Ending
 * the session detaches and leaves that JVM running unless the client asks to terminate it.
 *
 * <p><b>Breakpoints</b> bind by source name: in every loaded class compiled from the file, and in each such
 * class as it loads ({@code ClassPrepareRequest.addSourceNameFilter}).
 *
 * <p><b>Inspection</b> is what JDI gives without running code in the program: threads, frames, locals,
 * {@code this}, fields and array elements, and {@code evaluate} of a variable or field path. Nothing is invoked
 * in the program: a watch or a value never runs {@code toString()}, so looking cannot change what it looks at.
 *
 * <p>JDI work runs on one thread ({@link #jdi}); the event loop has its own.
 */
public final class JvmDebugAdapter implements IDebugProtocolServer {

    private static final Logger LOG = Logger.getLogger(JvmDebugAdapter.class.getName());

    /** Exception filter ids, as the Debug panel's catalog names them. */
    public static final String FILTER_UNCAUGHT = "uncaught";

    public static final String FILTER_CAUGHT = "caught";

    /** How long the program has to start and connect back before the launch fails. */
    private static final long CONNECT_TIMEOUT_MS = 60_000;

    /**
     * How long this launch's program has to connect back: {@link #CONNECT_TIMEOUT_MS}, or the launch's own
     * {@code connectTimeoutMs} — Scala CLI compiles first, and on a first run downloads the compiler.
     */
    private volatile long connectTimeoutMs = CONNECT_TIMEOUT_MS;

    /** Longest text of a string value shown before it is cut. */
    private static final int MAX_STRING = 500;

    private final ExecutorService jdi = Executors.newSingleThreadExecutor(r -> {
        java.lang.Thread t = new java.lang.Thread(r, "jvm-debug-jdi");
        t.setDaemon(true);
        return t;
    });

    private volatile @Nullable IDebugProtocolClient client;
    private volatile boolean clientRunsTerminal;
    private volatile @Nullable VirtualMachine vm;
    private volatile @Nullable Process process; // only when the adapter started the program itself
    private volatile boolean disposed;
    private final java.util.concurrent.atomic.AtomicBoolean terminatedSent =
            new java.util.concurrent.atomic.AtomicBoolean();
    private volatile String language = "";
    private volatile List<String> stepFilters = JvmSourceMap.stepFilters("");
    private volatile List<Path> sourceRoots = List.of();

    /** Looks at candidate source files under {@link #sourceRoots}, each at most once in a few seconds (D5). */
    private final SourceLooks sourceLooks = new SourceLooks();

    /** Files the program is made of that may have no breakpoint (the launched file): frames find their source. */
    private volatile List<Path> sourceFiles = List.of();

    /** The package each known source file declares, read once ({@link JvmSourceMap#declaredPackage}). */
    private final Map<Path, String> packages = new ConcurrentHashMap<>();

    /** Whether the session attached to a JVM someone else started: ending it detaches instead of exiting it. */
    private volatile boolean attached;

    /** Breakpoints by file, in the order the client set them. JDI thread only. */
    private final Map<Path, List<Bp>> breakpoints = new LinkedHashMap<>();

    /** The files with breakpoints, for the event thread (a copy, replaced whenever {@link #breakpoints} is). */
    private volatile List<Path> breakpointFiles = List.of();

    /** One class-prepare watch per source file name with breakpoints. */
    private final Map<String, ClassPrepareRequest> prepareWatches = new HashMap<>();

    private final AtomicInteger nextBreakpointId = new AtomicInteger(1);
    private @Nullable ExceptionRequest exceptionRequest;
    private volatile boolean stopOnUncaught;
    private volatile boolean stopOnCaught;

    /** DAP thread ids ↔ JDI threads (DAP ids are ints, JDI's are longs). */
    private final Map<Long, Integer> threadIds = new ConcurrentHashMap<>();

    private final Map<Integer, ThreadReference> threadsById = new ConcurrentHashMap<>();
    private final AtomicInteger nextThreadId = new AtomicInteger(1);

    /** Frame and variable handles, valid while the program is stopped (cleared on every resume). */
    private final Map<Integer, Object> handles = new ConcurrentHashMap<>();

    private final AtomicInteger nextHandle = new AtomicInteger(1);

    /** A breakpoint; {@code refused} says why one with a condition or a log message is not set. */
    private record Bp(
            int id,
            int line,
            List<BreakpointRequest> requests,
            boolean[] verified,
            @Nullable String refused) {}

    /** Said on a breakpoint with a condition, hit count or log message: those need code run in the program. */
    static final String CONDITIONS_UNSUPPORTED =
            "Conditions, hit counts and log messages are not supported by this debugger yet";

    private record FrameHandle(ThreadReference thread, int index) {}

    private record LocalsHandle(FrameHandle frame) {}

    /**
     * The method a Step Over or Step Out started in, watched for its own exit on that thread: {@code depth} is the
     * thread's frame count there (a recursive call of the same method exits deeper, and is not it).
     */
    private record ReturnWatch(ThreadReference thread, Method method, int depth, MethodExitRequest request) {}

    /** The watch of the step under way, or null. */
    private volatile @Nullable ReturnWatch returnWatch;

    /** What the stepped-from method returned, shown first in its caller's Locals at the step's stop, or null. */
    private record ReturnValue(
            ThreadReference thread, String method, @Nullable Value value) {}

    private volatile @Nullable ReturnValue lastReturn;

    private record ObjectHandle(ObjectReference object) {}

    /** Called by {@link JvmDebugServer} once the client is connected. */
    void connect(IDebugProtocolClient client) {
        this.client = client;
    }

    // --- lifecycle ---------------------------------------------------------------------------------

    @Override
    public CompletableFuture<Capabilities> initialize(InitializeRequestArguments args) {
        clientRunsTerminal = args != null && Boolean.TRUE.equals(args.getSupportsRunInTerminalRequest());
        Capabilities caps = new Capabilities();
        caps.setSupportsConfigurationDoneRequest(true);
        caps.setSupportsTerminateRequest(true);
        caps.setSupportsEvaluateForHovers(true);
        caps.setExceptionBreakpointFilters(new ExceptionBreakpointsFilter[] {
            filter(FILTER_UNCAUGHT, "Uncaught exceptions", true), filter(FILTER_CAUGHT, "Caught exceptions", false)
        });
        return CompletableFuture.completedFuture(caps);
    }

    private static ExceptionBreakpointsFilter filter(String id, String label, boolean on) {
        ExceptionBreakpointsFilter f = new ExceptionBreakpointsFilter();
        f.setFilter(id);
        f.setLabel(label);
        f.setDefault_(on);
        return f;
    }

    @Override
    public CompletableFuture<Void> launch(Map<String, Object> args) {
        return CompletableFuture.runAsync(() -> launchNow(args), jdi);
    }

    /** What a launch and an attach both say: the language, where its sources are, the files it is made of. */
    private void configure(Map<String, Object> args, String cwd) {
        language = string(args.get("language"));
        List<String> filters = new ArrayList<>(JvmSourceMap.stepFilters(language));
        filters.addAll(strings(args.get("skipClasses"))); // the user's Don't step into classes (StepFilters)
        stepFilters = List.copyOf(filters);
        if (args.get("connectTimeoutMs") instanceof Number timeout && timeout.longValue() > 0) {
            connectTimeoutMs = timeout.longValue();
        }
        List<Path> roots = new ArrayList<>();
        for (String root : strings(args.get("sourceRoots"))) {
            roots.add(Path.of(root));
        }
        if (!cwd.isBlank()) {
            roots.add(Path.of(cwd));
        }
        sourceRoots = List.copyOf(roots);
        sourceLooks.clear();
        List<Path> files = new ArrayList<>();
        for (String file : strings(args.get("sourceFiles"))) {
            files.add(Path.of(file).toAbsolutePath().normalize());
        }
        sourceFiles = List.copyOf(files);
    }

    private void launchNow(Map<String, Object> args) {
        List<String> argv = new ArrayList<>(strings(args.get("argv")));
        if (argv.isEmpty()) {
            throw failure("Nothing to launch: the request names no command");
        }
        String cwd = string(args.get("cwd"));
        configure(args, cwd);
        Map<String, String> env = new LinkedHashMap<>(stringMap(args.get("env")));
        ListeningConnector connector = Bootstrap.virtualMachineManager().listeningConnectors().stream()
                .filter(c -> "dt_socket".equals(c.transport().name()))
                .findFirst()
                .orElseThrow(() -> failure("This Java runtime has no socket debugging transport"));
        Map<String, Connector.Argument> connect = connector.defaultArguments();
        setArgument(connect, "localAddress", "127.0.0.1");
        setArgument(connect, "port", "0");
        setArgument(connect, "timeout", String.valueOf(connectTimeoutMs));
        try {
            String address = connector.startListening(connect);
            String port = address.substring(address.lastIndexOf(':') + 1);
            String agent = "-agentlib:jdwp=transport=dt_socket,server=n,suspend=y,address=127.0.0.1:" + port;
            // A tool that takes JVM options on its command line (Scala CLI's --java-opt) names the argument the
            // agent goes in; `java` itself (a Kotlin program) takes it first; the Clojure CLI as -J<option>; the
            // others are handed it in the variable their launcher passes to the JVM.
            String agentArgument = string(args.get("agentArgument"));
            if (!agentArgument.isBlank() && argv.contains(agentArgument)) {
                argv = argv.stream()
                        .map(a -> a.equals(agentArgument) ? agent : a)
                        .toList();
            } else if (Boolean.parseBoolean(string(args.get("jvmOptionsInArgv")))) {
                argv.add(1, agent); // java <agent> -jar … : the launcher's own option, read by this JVM only
            } else if (!string(args.get("jvmOptionPrefix")).isBlank()) {
                argv = withArgument(argv, string(args.get("jvmOptionPrefix")) + agent);
            } else {
                String variable = string(args.get("jvmOptionsVariable"));
                if (variable.isBlank()) {
                    variable = "JAVA_TOOL_OPTIONS";
                }
                String inherited = env.containsKey(variable) ? env.get(variable) : System.getenv(variable);
                env.put(variable, inherited == null || inherited.isBlank() ? agent : inherited.strip() + " " + agent);
            }
            startProgram(argv, cwd, env);
            Process own = process;
            if (own != null) {
                // A program that dies before connecting (a typo in its command) must not leave the launch waiting
                // out the whole timeout: closing the listener ends accept().
                own.onExit().thenRun(() -> {
                    if (vm == null) {
                        stopListening(connector, connect);
                    }
                });
            }
            stopPendingListen = () -> stopListening(connector, connect); // a Stop now ends the accept below
            if (disposed) {
                stopListening(connector, connect);
                throw failure("The debug session was stopped");
            }
            VirtualMachine machine = connector.accept(connect);
            stopPendingListen = null;
            stopListening(connector, connect);
            if (disposed) {
                // Stopped while the program was starting (a Scala or Gradle build compiling first): the JVM that
                // connected now would wait suspended for a debugger that is gone, for good (M3).
                try {
                    machine.exit(1);
                } catch (RuntimeException gone) {
                    LOG.log(Level.FINEST, "already gone", gone);
                }
                throw failure("The debug session was stopped");
            }
            vm = machine;
            machine.setDebugTraceMode(VirtualMachine.TRACE_NONE);
            java.lang.Thread loop = new java.lang.Thread(this::eventLoop, "jvm-debug-events");
            loop.setDaemon(true);
            loop.start();
        } catch (IOException | IllegalConnectorArgumentsException e) {
            stopListening(connector, connect);
            Process own = process;
            if (own != null && !own.isAlive()) {
                throw failure("The program exited (code " + own.exitValue() + ") before the debugger could attach");
            }
            throw failure("The program did not connect to the debugger: " + e.getMessage());
        }
        IDebugProtocolClient c = client;
        if (c != null) {
            c.initialized(); // breakpoints, exception filters, then configurationDone — which starts the program
        }
    }

    /** {@code argv} with {@code argument} right after the executable. */
    static List<String> withArgument(List<String> argv, String argument) {
        List<String> out = new ArrayList<>(argv);
        out.add(Math.min(1, out.size()), argument);
        return List.copyOf(out);
    }

    @Override
    public CompletableFuture<Void> attach(Map<String, Object> args) {
        return CompletableFuture.runAsync(() -> attachNow(args), jdi);
    }

    /** Connects to a JVM already listening for a debugger ({@code hostName}, {@code port}). */
    private void attachNow(Map<String, Object> args) {
        configure(args, string(args.get("cwd")));
        String host = string(args.get("hostName"));
        int port;
        try {
            port = (int) Double.parseDouble(string(args.get("port")));
        } catch (NumberFormatException e) {
            throw failure("Nothing to attach to: the request names no port");
        }
        AttachingConnector connector = Bootstrap.virtualMachineManager().attachingConnectors().stream()
                .filter(c -> "dt_socket".equals(c.transport().name()))
                .findFirst()
                .orElseThrow(() -> failure("This Java runtime has no socket debugging transport"));
        Map<String, Connector.Argument> connect = connector.defaultArguments();
        setArgument(connect, "hostname", host.isBlank() ? "127.0.0.1" : host);
        setArgument(connect, "port", String.valueOf(port));
        setArgument(connect, "timeout", String.valueOf(CONNECT_TIMEOUT_MS));
        try {
            VirtualMachine machine = connector.attach(connect);
            attached = true;
            vm = machine;
            machine.setDebugTraceMode(VirtualMachine.TRACE_NONE);
            java.lang.Thread loop = new java.lang.Thread(this::eventLoop, "jvm-debug-events");
            loop.setDaemon(true);
            loop.start();
        } catch (IOException | IllegalConnectorArgumentsException e) {
            throw failure("Could not attach to " + (host.isBlank() ? "127.0.0.1" : host) + ":" + port + ": "
                    + e.getMessage());
        }
        IDebugProtocolClient c = client;
        if (c != null) {
            c.initialized(); // breakpoints, exception filters, then configurationDone — which resumes it
        }
    }

    private static void setArgument(Map<String, Connector.Argument> args, String name, String value) {
        Connector.Argument a = args.get(name);
        if (a != null) {
            a.setValue(value);
        }
    }

    private static void stopListening(ListeningConnector connector, Map<String, Connector.Argument> args) {
        try {
            connector.stopListening(args);
        } catch (IOException | IllegalConnectorArgumentsException | RuntimeException e) {
            LOG.log(Level.FINEST, "listener already closed", e);
        }
    }

    /** Has the client start the program (its console, its input, its exit code); else starts it here. */
    private void startProgram(List<String> argv, String cwd, Map<String, String> env) throws IOException {
        IDebugProtocolClient c = client;
        if (clientRunsTerminal && c != null) {
            RunInTerminalRequestArguments run = new RunInTerminalRequestArguments();
            run.setKind(RunInTerminalRequestArgumentsKind.INTEGRATED);
            run.setTitle("Debug");
            run.setCwd(cwd);
            run.setArgs(argv.toArray(new String[0]));
            run.setEnv(new HashMap<>(env));
            try {
                c.runInTerminal(run).get(connectTimeoutMs, TimeUnit.MILLISECONDS);
                return;
            } catch (ExecutionException e) {
                Throwable cause = e.getCause() == null ? e : e.getCause();
                throw failure("Could not start the program: " + cause.getMessage());
            } catch (TimeoutException e) {
                throw failure("The client did not start the program");
            } catch (InterruptedException e) {
                java.lang.Thread.currentThread().interrupt();
                throw failure("Interrupted");
            }
        }
        ProcessBuilder pb = new ProcessBuilder(argv);
        if (!cwd.isBlank()) {
            pb.directory(Path.of(cwd).toFile());
        }
        ProcessRunner.applyUserEnv(pb); // the user's program: their locale, the augmented PATH
        pb.environment().putAll(env);
        Process p = pb.start();
        process = p;
        // Ended when Editora quits, and reaped at the next start if it crashed, like every program it starts (M3).
        ProcessRegistry.track(p);
        pump(p.getInputStream(), "stdout");
        pump(p.getErrorStream(), "stderr");
    }

    private void pump(InputStream in, String category) {
        java.lang.Thread t = new java.lang.Thread(
                () -> {
                    byte[] buf = new byte[8192];
                    try (in) {
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            output(new String(buf, 0, n, StandardCharsets.UTF_8), category);
                        }
                    } catch (IOException e) {
                        LOG.log(Level.FINEST, "program output closed", e);
                    }
                },
                "jvm-debug-" + category);
        t.setDaemon(true);
        t.start();
    }

    private void output(String text, String category) {
        IDebugProtocolClient c = client;
        if (c != null && !disposed) {
            OutputEventArguments o = new OutputEventArguments();
            o.setCategory(category);
            o.setOutput(text);
            c.output(o);
        }
    }

    @Override
    public CompletableFuture<Void> configurationDone(ConfigurationDoneArguments args) {
        return CompletableFuture.runAsync(
                () -> {
                    VirtualMachine machine = vm;
                    if (machine != null) {
                        machine.resume(); // the VM waited, suspended, since it connected (suspend=y)
                    }
                },
                jdi);
    }

    @Override
    public CompletableFuture<Void> disconnect(DisconnectArguments args) {
        boolean terminate = args != null && Boolean.TRUE.equals(args.getTerminateDebuggee());
        return CompletableFuture.runAsync(attached && !terminate ? this::detach : this::endProgram, jdi);
    }

    /** Leaves an attached JVM running: its breakpoints go, and it carries on without a debugger. */
    private void detach() {
        VirtualMachine machine = vm;
        if (machine != null) {
            try {
                machine.dispose();
            } catch (VMDisconnectedException e) {
                LOG.log(Level.FINEST, "already gone", e);
            }
        }
        sendTerminated();
    }

    @Override
    public CompletableFuture<Void> terminate(TerminateArguments args) {
        return CompletableFuture.runAsync(this::endProgram, jdi);
    }

    /** TEST SEAM: the program this adapter started, or null. */
    @Nullable
    Process processForTest() {
        return process;
    }

    /** Ends the accept {@link #launchNow} is waiting in, when it is; set only while it waits. */
    private volatile @Nullable Runnable stopPendingListen;

    /** Ends the program: the VM exits; a program this adapter started is destroyed if it lingers. */
    private void endProgram() {
        VirtualMachine machine = vm;
        if (machine != null) {
            try {
                machine.exit(1);
            } catch (VMDisconnectedException | IllegalStateException e) {
                LOG.log(Level.FINEST, "already gone", e);
            }
        }
        Process own = process;
        if (own != null) {
            try {
                if (!own.waitFor(2, TimeUnit.SECONDS)) {
                    own.destroyForcibly(); // the launcher only: a build daemon it started is not the program's
                }
            } catch (InterruptedException e) {
                java.lang.Thread.currentThread().interrupt();
            }
        }
        sendTerminated();
    }

    /** Releases everything; called when the client's connection closes. */
    void dispose() {
        if (disposed) {
            return;
        }
        disposed = true;
        Runnable listening = stopPendingListen;
        if (listening != null) {
            listening.run(); // the program has not connected yet: it never will
        }
        VirtualMachine machine = vm;
        if (machine != null) {
            try {
                if (attached) {
                    // The connection closed before a queued detach ran: the attached JVM is someone else's,
                    // and goes on without a debugger, never exited.
                    machine.dispose();
                } else {
                    machine.exit(1);
                }
            } catch (RuntimeException e) {
                LOG.log(Level.FINEST, "already gone", e);
            }
        }
        Process own = process;
        if (own != null && own.isAlive()) {
            // The launcher only: the JVM exits above, or never connects once the listener is closed; a build
            // daemon the launcher started (Gradle's) is the build's, not this session's.
            own.destroyForcibly();
        }
        if (own != null) {
            ProcessRegistry.untrack(own);
        }
        jdi.shutdownNow();
    }

    private void sendTerminated() {
        if (!terminatedSent.compareAndSet(false, true)) {
            return; // endProgram on the JDI thread and the event loop's end can both get here
        }
        IDebugProtocolClient c = client;
        if (c == null) {
            return;
        }
        Process own = process;
        if (own != null) {
            try {
                if (own.waitFor(2, TimeUnit.SECONDS)) {
                    ExitedEventArguments exited = new ExitedEventArguments();
                    exited.setExitCode(own.exitValue());
                    c.exited(exited);
                }
            } catch (InterruptedException e) {
                java.lang.Thread.currentThread().interrupt();
            }
        }
        c.terminated(new TerminatedEventArguments());
    }

    // --- events ------------------------------------------------------------------------------------

    /**
     * A stop one event of a set asks for. {@code rank} orders the events of one set that stop at once (a step that
     * lands on a breakpoint's line): the breakpoint is the stop shown, then an exception, then the step.
     */
    private record Stop(
            ThreadReference thread, String reason, @Nullable String text, int rank) {}

    private void eventLoop() {
        VirtualMachine machine = vm();
        try {
            while (!disposed) {
                EventSet set = machine.eventQueue().remove();
                Stop stop = null;
                boolean hold = false;
                boolean stepEnded = false;
                for (Event event : set) {
                    stepEnded |= event instanceof StepEvent;
                    hold |= event instanceof VMStartEvent; // suspended until configurationDone resumes it
                    Stop s = handle(event);
                    if (s != null && (stop == null || s.rank() < stop.rank())) {
                        stop = s;
                    }
                }
                if (stop != null) {
                    // One stop per set, whatever else it holds; any stop ends a step under way — a step that a
                    // breakpoint or an exception cut short would otherwise stop the next Continue a line on. Only
                    // the step's own end keeps what its method returned.
                    boolean keepReturn = stepEnded;
                    onJdi(() -> cancelSteps(keepReturn));
                    if (set.suspendPolicy() != EventRequest.SUSPEND_ALL) {
                        // An exception is looked at with only its thread stopped (the runtime throws many that are
                        // no stop); one the user asked for stops the whole program, as a breakpoint does.
                        machine.suspend();
                        vmSuspends.incrementAndGet();
                    }
                    heldSets.add(set); // each held set's suspension is undone by the next resume
                    stopped(stop.thread(), stop.reason(), stop.text());
                } else if (!hold) {
                    set.resume();
                }
            }
        } catch (VMDisconnectedException e) {
            LOG.log(Level.FINEST, "program ended", e);
        } catch (InterruptedException e) {
            java.lang.Thread.currentThread().interrupt();
        } finally {
            sendTerminated();
        }
    }

    /** Handles one event on the event thread: the stop it asks for, or null when it asks for none. */
    private @Nullable Stop handle(Event event) {
        if (event instanceof ClassPrepareEvent prepared) {
            onJdi(() -> bindPrepared(prepared.referenceType()));
            return null; // resumed once bound: onJdi waits
        }
        if (event instanceof BreakpointEvent hit) {
            return new Stop(hit.thread(), StoppedEventArgumentsReason.BREAKPOINT, null, 0);
        }
        if (event instanceof MethodExitEvent exit) {
            noteReturn(exit);
            return null;
        }
        if (event instanceof StepEvent step) {
            return new Stop(step.thread(), StoppedEventArgumentsReason.STEP, null, 2);
        }
        if (event instanceof ExceptionEvent thrown && shouldStopOn(thrown)) {
            return new Stop(
                    thrown.thread(), StoppedEventArgumentsReason.EXCEPTION, exceptionText(thrown.exception()), 1);
        }
        return null;
    }

    /** Event sets that stopped the program and are still suspended: the next resume resumes each. */
    private final List<EventSet> heldSets = java.util.Collections.synchronizedList(new ArrayList<>());

    /** Suspensions of the whole VM made here ({@link #pause}, an exception's stop) the next resume undoes. */
    private final AtomicInteger vmSuspends = new AtomicInteger();

    /**
     * Ends every step under way (the step's request and its return watch). {@code keepReturn}: the stop is the
     * step's own end, whose method's return value is shown; any other stop forgets it. JDI thread.
     */
    private void cancelSteps(boolean keepReturn) {
        EventRequestManager erm = vm().eventRequestManager();
        for (StepRequest old : new ArrayList<>(erm.stepRequests())) {
            try {
                erm.deleteEventRequest(old);
            } catch (RuntimeException e) {
                LOG.log(Level.FINEST, "step already gone", e);
            }
        }
        clearReturnWatch();
        if (!keepReturn) {
            setLastReturn(null);
        }
    }

    /** Keeps the return value of the watched method when {@code exit} is its own exit (not a recursive call's). */
    private void noteReturn(MethodExitEvent exit) {
        ReturnWatch watch = returnWatch;
        if (watch == null || exit.request() != watch.request() || !exit.method().equals(watch.method())) {
            return;
        }
        try {
            if (exit.thread().frameCount() == watch.depth()) {
                boolean none = "void".equals(exit.method().returnTypeName())
                        || exit.method().isConstructor();
                Value value = none ? null : exit.returnValue();
                if (value instanceof ObjectReference object) {
                    // The thread runs on to the step's end: an object only the return held could be collected
                    // before it is shown. Kept until the value is forgotten (setLastReturn).
                    object.disableCollection();
                }
                setLastReturn(
                        none
                                ? null
                                : new ReturnValue(exit.thread(), exit.method().name(), value));
            }
        } catch (IncompatibleThreadStateException | RuntimeException e) {
            LOG.log(Level.FINEST, "return value unreadable", e);
        }
    }

    /** Replaces the return value shown; the one it replaces may be garbage-collected again. */
    private void setLastReturn(@Nullable ReturnValue value) {
        ReturnValue old = lastReturn;
        lastReturn = value;
        if (old != null
                && old.value() instanceof ObjectReference object
                && (value == null || !object.equals(value.value()))) {
            try {
                object.enableCollection();
            } catch (RuntimeException e) {
                LOG.log(Level.FINEST, "return value already gone", e);
            }
        }
    }

    /** Drops the step's return watch (its request too). JDI thread. */
    private void clearReturnWatch() {
        ReturnWatch watch = returnWatch;
        returnWatch = null;
        if (watch != null) {
            try {
                vm().eventRequestManager().deleteEventRequest(watch.request());
            } catch (RuntimeException e) {
                LOG.log(Level.FINEST, "return watch already gone", e);
            }
        }
    }

    /** Runs {@code work} on the JDI thread and waits for it (handles touch state the requests also touch). */
    private void onJdi(Runnable work) {
        try {
            jdi.submit(work).get(30, TimeUnit.SECONDS);
        } catch (ExecutionException | TimeoutException e) {
            LOG.log(Level.FINE, "JVM debugger work failed", e);
        } catch (InterruptedException e) {
            java.lang.Thread.currentThread().interrupt();
        } catch (RejectedExecutionException e) {
            LOG.log(Level.FINEST, "disposed", e);
        }
    }

    private void stopped(ThreadReference thread, String reason, @Nullable String text) {
        handles.clear();
        IDebugProtocolClient c = client;
        if (c == null) {
            return;
        }
        StoppedEventArguments s = new StoppedEventArguments();
        s.setReason(reason);
        s.setThreadId(threadId(thread));
        s.setAllThreadsStopped(true);
        if (text != null) {
            s.setText(text);
            s.setDescription(text);
        }
        c.stopped(s);
    }

    /**
     * Whether an exception stop is one the user asked for. "Uncaught" means no code of the program catches it:
     * either nothing does, or only the runtime does (Groovy's script runner catches everything to print it, so
     * a JVM-level "uncaught" never fires for a script). "Caught" means a frame of the program catches it after
     * it passed through the program. An exception the runtime throws and catches inside itself — Groovy's
     * dispatch does that constantly — touches no frame of the program and is never a stop.
     */
    private boolean shouldStopOn(ExceptionEvent thrown) {
        if (!stopOnUncaught && !stopOnCaught) {
            return false;
        }
        try {
            List<com.sun.jdi.StackFrame> frames = thrown.thread().frames();
            int firstUser = -1;
            int lastUser = -1;
            for (int i = 0; i < frames.size(); i++) {
                if (isProgram(frames.get(i).location().declaringType())) {
                    if (firstUser < 0) {
                        firstUser = i; // frames are newest first: the newest program frame
                    }
                    lastUser = i; // … and the oldest
                }
            }
            if (lastUser < 0) {
                return false; // the runtime's own business
            }
            Location catcher = thrown.catchLocation();
            int catchFrame = -1;
            if (catcher != null) {
                for (int i = 0; i < frames.size(); i++) {
                    if (frames.get(i).location().method().equals(catcher.method())) {
                        catchFrame = i;
                        break;
                    }
                }
            }
            // It unwinds frames 0..catchFrame. Caught before it reaches the program (the runtime catching its own,
            // above the program) is no stop at all.
            if (catchFrame >= 0 && catchFrame < firstUser) {
                return false;
            }
            if (alreadyReported(thrown.exception())) {
                return false; // the same exception, rethrown or wrapped on its way out: stopped for at its throw
            }
            // Caught by the program is "caught". Escaping every program frame is "uncaught" — and so is a catch by
            // the runtime between two program frames (a method handle's or reflection's), which passes the
            // exception on: Groovy's dynamic dispatch catches and rethrows every exception a call throws.
            boolean caught = catchFrame >= 0 && catchFrame <= lastUser && isProgram(catcher.declaringType());
            boolean stop = caught ? stopOnCaught : stopOnUncaught;
            if (stop) {
                reported.add(thrown.exception().uniqueID());
            }
            return stop;
        } catch (IncompatibleThreadStateException | RuntimeException e) {
            return stopOnUncaught;
        }
    }

    private boolean filtered(String className) {
        for (String pattern : stepFilters) {
            if (pattern.endsWith("*")
                    ? className.startsWith(pattern.substring(0, pattern.length() - 1))
                    : className.equals(pattern)) {
                return true;
            }
        }
        return false;
    }

    /** Exceptions already stopped for (ids), so a rethrow or a wrapper of one is not a second stop. */
    private final Set<Long> reported = ConcurrentHashMap.newKeySet();

    /** Whether {@code exception}, or an exception it wraps (its cause chain), was already stopped for. */
    private boolean alreadyReported(ObjectReference exception) {
        ObjectReference current = exception;
        for (int depth = 0; current != null && depth < 16; depth++) {
            if (reported.contains(current.uniqueID())) {
                return true;
            }
            Field cause = current.referenceType().fieldByName("cause");
            Value next = cause == null ? null : current.getValue(cause);
            current = next instanceof ObjectReference o && !o.equals(current) ? o : null;
        }
        return false;
    }

    /** Which loaded classes are the program's own: answered once per class (an exception asks for every frame). */
    private final Map<ReferenceType, Boolean> programTypes = new ConcurrentHashMap<>();

    /**
     * Whether {@code type} is the program's own code: not runtime or library code ({@link #filtered}), and
     * compiled from a source file that is here — one with breakpoints, or under the program's folder. A
     * library on the classpath, or a parser bundled inside Groovy, has no source here and so does not count.
     */
    private boolean isProgram(ReferenceType type) {
        return programTypes.computeIfAbsent(type, t -> {
            if (filtered(t.name())) {
                return false;
            }
            try {
                return JvmSourceMap.resolve(
                                t.sourcePaths(null).isEmpty()
                                        ? null
                                        : t.sourcePaths(null).get(0),
                                knownFiles(),
                                this::packageOf,
                                sourceRoots,
                                sourceLooks::exists,
                                language)
                        != null;
            } catch (AbsentInformationException | RuntimeException | InternalError e) {
                return false; // InternalError: an SMAP JDI cannot parse (see compiledFrom)
            }
        });
    }

    private static String exceptionText(ObjectReference exception) {
        String type = exception.referenceType().name();
        String message = null;
        Field detail = exception.referenceType().fieldByName("detailMessage");
        if (detail != null && exception.getValue(detail) instanceof StringReference s) {
            message = s.value();
        }
        return message == null ? type : type + ": " + message;
    }

    // --- breakpoints -------------------------------------------------------------------------------

    @Override
    public CompletableFuture<SetBreakpointsResponse> setBreakpoints(SetBreakpointsArguments args) {
        return CompletableFuture.supplyAsync(() -> setBreakpointsNow(args), jdi);
    }

    private SetBreakpointsResponse setBreakpointsNow(SetBreakpointsArguments args) {
        Path file = Path.of(args.getSource().getPath()).toAbsolutePath().normalize();
        if (vm == null) {
            throw failure("The program is not running");
        }
        EventRequestManager erm = vm.eventRequestManager();
        for (Bp old : breakpoints.getOrDefault(file, List.of())) {
            for (BreakpointRequest r : old.requests()) {
                erm.deleteEventRequest(r);
            }
        }
        List<Bp> now = new ArrayList<>();
        SourceBreakpoint[] wanted = args.getBreakpoints() == null ? new SourceBreakpoint[0] : args.getBreakpoints();
        for (SourceBreakpoint sb : wanted) {
            // A condition or a log message left out would turn into a plain stop — a logpoint would halt the
            // program. Not set at all, and said so, until this adapter evaluates expressions.
            boolean qualified =
                    notBlank(sb.getCondition()) || notBlank(sb.getHitCondition()) || notBlank(sb.getLogMessage());
            now.add(new Bp(
                    nextBreakpointId.getAndIncrement(),
                    sb.getLine(),
                    new ArrayList<>(),
                    new boolean[1],
                    qualified ? CONDITIONS_UNSUPPORTED : null));
        }
        breakpoints.put(file, now);
        breakpointFiles = List.copyOf(breakpoints.keySet());
        String name = JvmSourceMap.sourceName(file);
        if (!now.isEmpty() && !prepareWatches.containsKey(name)) {
            ClassPrepareRequest watch = erm.createClassPrepareRequest();
            watch.addSourceNameFilter(name);
            watch.setSuspendPolicy(EventRequest.SUSPEND_EVENT_THREAD); // bound before the class runs
            watch.enable();
            prepareWatches.put(name, watch);
        }
        packages.remove(file); // read again: an edit may have moved the file to another package
        programTypes.clear(); // a class of a file that now has a breakpoint is the program's (isProgram)
        for (ReferenceType type : vm.allClasses()) {
            if (compiledFrom(type, file)) {
                bind(type, now);
            }
        }
        Breakpoint[] out = new Breakpoint[now.size()];
        for (int i = 0; i < now.size(); i++) {
            out[i] = describe(now.get(i), args.getSource());
        }
        SetBreakpointsResponse response = new SetBreakpointsResponse();
        response.setBreakpoints(out);
        return response;
    }

    private void bindPrepared(ReferenceType type) {
        for (Map.Entry<Path, List<Bp>> e : breakpoints.entrySet()) {
            if (!compiledFrom(type, e.getKey())) {
                continue;
            }
            for (Bp bp : e.getValue()) {
                boolean was = bp.verified()[0];
                bind(type, List.of(bp));
                if (!was && bp.verified()[0]) {
                    Source source = new Source();
                    source.setPath(e.getKey().toString());
                    BreakpointEventArguments changed = new BreakpointEventArguments();
                    changed.setReason(BreakpointEventArgumentsReason.CHANGED);
                    changed.setBreakpoint(describe(bp, source));
                    IDebugProtocolClient c = client;
                    if (c != null) {
                        c.breakpoint(changed);
                    }
                }
            }
        }
    }

    private void bind(ReferenceType type, List<Bp> bps) {
        EventRequestManager erm = vm().eventRequestManager();
        for (Bp bp : bps) {
            if (bp.refused() != null) {
                continue;
            }
            try {
                for (Location at : type.locationsOfLine(bp.line())) {
                    if (bp.requests().stream().anyMatch(r -> r.location().equals(at))) {
                        continue; // bound already: a class prepared while the breakpoints were being set
                    }
                    BreakpointRequest request = erm.createBreakpointRequest(at);
                    request.setSuspendPolicy(EventRequest.SUSPEND_ALL);
                    request.enable();
                    bp.requests().add(request);
                    bp.verified()[0] = true;
                }
            } catch (AbsentInformationException | ClassNotPreparedException | InternalError e) {
                LOG.log(Level.FINEST, "no line table in " + type.name(), e);
            }
        }
    }

    /**
     * Whether {@code type} was compiled from {@code file}. Asked of every class the program has loaded.
     *
     * <p>Every read of a class's source information (its source name, paths, line table, a location's line)
     * here also catches {@link InternalError}: that is what JDI throws for a class whose SourceDebugExtension
     * (SMAP) it cannot parse, rather than {@link AbsentInformationException}. Kotlin 2.4.10's compiler loads
     * two such classes (shaded kotlin-reflect: {@code …impl.km.Attributes},
     * {@code …impl.types.AnnotationsTypeAttributeKt}), so once a Kotlin script had run, every breakpoint
     * change failed with "Internal error". Such a class is treated as one without source information.
     */
    private boolean compiledFrom(ReferenceType type, Path file) {
        try {
            if (!JvmSourceMap.sourceName(file).equals(type.sourceName())) {
                return false;
            }
            String pkg = packageOf(file);
            for (String path : type.sourcePaths(null)) {
                if (JvmSourceMap.compiledFrom(path, file, pkg, language)) {
                    return true;
                }
            }
            return false;
        } catch (AbsentInformationException | InternalError e) {
            return false;
        }
    }

    /** The package {@code file} declares, read from disk once; {@code ""} when it cannot be read. */
    private String packageOf(Path file) {
        return packages.computeIfAbsent(file, f -> {
            try {
                return JvmSourceMap.declaredPackage(Files.readString(f));
            } catch (IOException | RuntimeException e) {
                return "";
            }
        });
    }

    /** The source files known by name: those with breakpoints, then the program's own. */
    private List<Path> knownFiles() {
        List<Path> known = breakpointFiles;
        List<Path> own = sourceFiles;
        if (own.isEmpty()) {
            return known;
        }
        List<Path> all = new ArrayList<>(known);
        for (Path p : own) {
            if (!all.contains(p)) {
                all.add(p);
            }
        }
        return all;
    }

    private static Breakpoint describe(Bp bp, Source source) {
        Breakpoint b = new Breakpoint();
        b.setId(bp.id());
        b.setLine(bp.line());
        b.setVerified(bp.verified()[0]);
        b.setSource(source);
        if (bp.refused() != null) {
            b.setMessage(bp.refused());
        }
        return b;
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    @Override
    public CompletableFuture<SetExceptionBreakpointsResponse> setExceptionBreakpoints(
            @Nullable SetExceptionBreakpointsArguments args) {

        return CompletableFuture.supplyAsync(
                () -> {
                    List<String> filters =
                            args == null || args.getFilters() == null ? List.of() : List.of(args.getFilters());
                    stopOnUncaught = filters.contains(FILTER_UNCAUGHT);
                    stopOnCaught = filters.contains(FILTER_CAUGHT);
                    EventRequestManager erm = vm().eventRequestManager();
                    if (exceptionRequest != null) {
                        erm.deleteEventRequest(exceptionRequest);
                        exceptionRequest = null;
                    }
                    if (stopOnUncaught || stopOnCaught) {
                        // Both kinds from JDI: which one an exception is depends on who catches it (shouldStopOn).
                        exceptionRequest = erm.createExceptionRequest(null, true, true);
                        // Only the throwing thread while it is looked at: the runtime throws and catches many that
                        // are no stop (class loading, Groovy's dispatch). A stop suspends the rest (eventLoop).
                        exceptionRequest.setSuspendPolicy(EventRequest.SUSPEND_EVENT_THREAD);
                        exceptionRequest.enable();
                    }
                    return new SetExceptionBreakpointsResponse();
                },
                jdi);
    }

    // --- execution control -------------------------------------------------------------------------

    @Override
    public CompletableFuture<ContinueResponse> continue_(ContinueArguments args) {
        return CompletableFuture.supplyAsync(
                () -> {
                    resume();
                    ContinueResponse r = new ContinueResponse();
                    r.setAllThreadsContinued(true);
                    return r;
                },
                jdi);
    }

    @Override
    public CompletableFuture<Void> next(NextArguments args) {
        return CompletableFuture.runAsync(() -> step(args.getThreadId(), StepRequest.STEP_OVER), jdi);
    }

    @Override
    public CompletableFuture<Void> stepIn(StepInArguments args) {
        return CompletableFuture.runAsync(() -> step(args.getThreadId(), StepRequest.STEP_INTO), jdi);
    }

    @Override
    public CompletableFuture<Void> stepOut(StepOutArguments args) {
        return CompletableFuture.runAsync(() -> step(args.getThreadId(), StepRequest.STEP_OUT), jdi);
    }

    @Override
    public CompletableFuture<Void> pause(PauseArguments args) {
        return CompletableFuture.runAsync(
                () -> {
                    vm().suspend();
                    vmSuspends.incrementAndGet(); // undone by the next resume, with the sets held
                    cancelSteps(false); // a step paused before it ended would stop the next Continue a line on
                    ThreadReference thread = threadsById.get(args.getThreadId());
                    if (thread == null) {
                        thread = vm().allThreads().stream()
                                .filter(t -> "main".equals(t.name()))
                                .findFirst()
                                .orElse(
                                        vm().allThreads().isEmpty()
                                                ? null
                                                : vm().allThreads().get(0));
                    }
                    if (thread != null) {
                        stopped(thread, StoppedEventArgumentsReason.PAUSE, null);
                    }
                },
                jdi);
    }

    private void step(int threadId, int depth) {
        ThreadReference thread = threadsById.get(threadId);
        if (thread == null) {
            throw failure("No such thread");
        }
        EventRequestManager erm = vm().eventRequestManager();
        for (StepRequest old : new ArrayList<>(erm.stepRequests())) {
            if (old.thread().equals(thread)) {
                erm.deleteEventRequest(old);
            }
        }
        clearReturnWatch();
        setLastReturn(null);
        if (depth != StepRequest.STEP_INTO) {
            watchReturn(erm, thread); // a step that leaves the method shows what it returned
        }
        StepRequest step = erm.createStepRequest(thread, StepRequest.STEP_LINE, depth);
        for (String pattern : stepFilters) {
            step.addClassExclusionFilter(pattern);
        }
        step.addCountFilter(1);
        step.setSuspendPolicy(EventRequest.SUSPEND_ALL);
        step.enable();
        resume();
    }

    /**
     * Resumes the program: every event set that stopped it and every suspension made here, each once. Two
     * threads that hit a breakpoint at once leave two sets, each a suspension of the whole VM; one
     * {@code vm.resume()} would undo only one of them and leave the program frozen while the client shows it
     * running. With nothing held (the VM's start, which configurationDone resumes), the VM itself is resumed.
     */
    private void resume() {
        handles.clear();
        if (returnWatch == null) {
            setLastReturn(null); // a step keeps its watch's value until it stops; any other run forgets it
        }
        List<EventSet> held;
        synchronized (heldSets) {
            held = new ArrayList<>(heldSets);
            heldSets.clear();
        }
        int suspends = vmSuspends.getAndSet(0);
        if (held.isEmpty() && suspends == 0) {
            vm().resume();
            return;
        }
        for (EventSet set : held) {
            try {
                set.resume();
            } catch (VMDisconnectedException e) {
                LOG.log(Level.FINEST, "program ended", e);
                return;
            }
        }
        for (int i = 0; i < suspends; i++) {
            vm().resume();
        }
    }

    /**
     * Watches {@code thread}'s top method for its own exit, as IntelliJ shows a returned value after a step (only
     * the method being stepped from: watching every call a line makes would slow each step down). Its class is the
     * filter, so other classes' returns cost nothing. JDI thread, the thread suspended.
     */
    private void watchReturn(EventRequestManager erm, ThreadReference thread) {
        if (!vm().canGetMethodReturnValues()) {
            return;
        }
        try {
            Method method = thread.frame(0).location().method();
            MethodExitRequest exit = erm.createMethodExitRequest();
            exit.addThreadFilter(thread);
            exit.addClassFilter(method.declaringType());
            exit.setSuspendPolicy(EventRequest.SUSPEND_EVENT_THREAD); // the frame count is read at the event
            exit.enable();
            returnWatch = new ReturnWatch(thread, method, thread.frameCount(), exit);
        } catch (IncompatibleThreadStateException | RuntimeException e) {
            LOG.log(Level.FINEST, "no return watch", e);
        }
    }

    // --- inspection --------------------------------------------------------------------------------

    @Override
    public CompletableFuture<ThreadsResponse> threads() {
        return CompletableFuture.supplyAsync(
                () -> {
                    List<Thread> out = new ArrayList<>();
                    VirtualMachine machine = vm;
                    if (machine != null) {
                        for (ThreadReference t : machine.allThreads()) {
                            Thread d = new Thread();
                            try {
                                d.setName(t.name());
                            } catch (ObjectCollectedException e) {
                                continue; // ended since the list was read: one row less, not a failed request
                            }
                            d.setId(threadId(t));
                            out.add(d);
                        }
                    }
                    ThreadsResponse r = new ThreadsResponse();
                    r.setThreads(out.toArray(new Thread[0]));
                    return r;
                },
                jdi);
    }

    private int threadId(ThreadReference thread) {
        int id = threadIds.computeIfAbsent(thread.uniqueID(), k -> nextThreadId.getAndIncrement());
        threadsById.put(id, thread);
        return id;
    }

    @Override
    public CompletableFuture<StackTraceResponse> stackTrace(StackTraceArguments args) {
        return CompletableFuture.supplyAsync(() -> stackTraceNow(args), jdi);
    }

    private StackTraceResponse stackTraceNow(StackTraceArguments args) {
        ThreadReference thread = threadsById.get(args.getThreadId());
        StackTraceResponse r = new StackTraceResponse();
        if (thread == null) {
            r.setStackFrames(new StackFrame[0]);
            return r;
        }
        try {
            int total = thread.frameCount();
            int start = args.getStartFrame() == null ? 0 : args.getStartFrame();
            int levels = args.getLevels() == null || args.getLevels() <= 0 ? total : args.getLevels();
            int end = Math.min(total, start + levels);
            List<Path> known = knownFiles();
            List<StackFrame> out = new ArrayList<>();
            // One JDWP round trip for the whole page: frame(i) fetches and caches one frame at a time (D5).
            List<com.sun.jdi.StackFrame> page = start < end ? thread.frames(start, end - start) : List.of();
            for (int i = start; i < end; i++) {
                Location at = page.get(i - start).location();
                StackFrame f = new StackFrame();
                f.setId(handle(new FrameHandle(thread, i)));
                f.setName(JvmSourceMap.frameName(
                        at.declaringType().name(), at.method().name(), sourceNameOf(at), language));
                f.setLine(Math.max(0, lineOf(at)));
                f.setColumn(1);
                Path file = sourceOf(at, known);
                if (file != null) {
                    Source s = new Source();
                    s.setPath(file.toString());
                    s.setName(file.getFileName().toString());
                    f.setSource(s);
                }
                if (filtered(at.declaringType().name())) {
                    f.setPresentationHint(StackFramePresentationHint.SUBTLE);
                }
                out.add(f);
            }
            r.setStackFrames(out.toArray(new StackFrame[0]));
            r.setTotalFrames(total);
            return r;
        } catch (IncompatibleThreadStateException | IllegalThreadStateException e) {
            throw failure("The thread is not stopped");
        } catch (ObjectCollectedException e) {
            r.setStackFrames(new StackFrame[0]); // the thread ended
            return r;
        }
    }

    private @Nullable Path sourceOf(Location at, List<Path> known) {
        try {
            return JvmSourceMap.resolve(
                    at.sourcePath(null), known, this::packageOf, sourceRoots, sourceLooks::exists, language);
        } catch (AbsentInformationException | InternalError e) {
            return null;
        }
    }

    private static @Nullable String sourceNameOf(Location at) {
        try {
            return at.sourceName(null);
        } catch (AbsentInformationException | InternalError e) {
            return null;
        }
    }

    /** The location's line, or -1 when its class has an SMAP JDI cannot parse (see {@link #compiledFrom}). */
    private static int lineOf(Location at) {
        try {
            return at.lineNumber();
        } catch (InternalError e) {
            return -1;
        }
    }

    @Override
    public CompletableFuture<ScopesResponse> scopes(ScopesArguments args) {
        return CompletableFuture.supplyAsync(
                () -> {
                    ScopesResponse r = new ScopesResponse();
                    if (!(handles.get(args.getFrameId()) instanceof FrameHandle frame)) {
                        r.setScopes(new Scope[0]);
                        return r;
                    }
                    Scope locals = new Scope();
                    locals.setName("Locals");
                    locals.setPresentationHint("locals");
                    locals.setVariablesReference(handle(new LocalsHandle(frame)));
                    r.setScopes(new Scope[] {locals});
                    return r;
                },
                jdi);
    }

    @Override
    public CompletableFuture<VariablesResponse> variables(VariablesArguments args) {
        return CompletableFuture.supplyAsync(() -> variablesNow(args), jdi);
    }

    private VariablesResponse variablesNow(VariablesArguments args) {
        Object h = handles.get(args.getVariablesReference());
        List<Variable> out = new ArrayList<>();
        try {
            if (h instanceof LocalsHandle locals) {
                com.sun.jdi.StackFrame frame =
                        locals.frame().thread().frame(locals.frame().index());
                ReturnValue returned = lastReturn;
                if (returned != null
                        && locals.frame().index() == 0
                        && returned.thread().equals(locals.frame().thread())) {
                    out.add(variable("(return) " + returned.method() + "()", returned.value())); // as debugpy names it
                }
                ObjectReference self = frame.thisObject();
                if (self != null) {
                    out.add(variable("this", self));
                }
                try {
                    for (LocalVariable v : frame.visibleVariables()) {
                        out.add(variable(v.name(), frame.getValue(v)));
                    }
                } catch (AbsentInformationException e) {
                    List<Value> values = frame.getArgumentValues();
                    for (int i = 0; i < values.size(); i++) {
                        out.add(variable("arg" + i, values.get(i)));
                    }
                }
            } else if (h instanceof ObjectHandle object) {
                if (object.object() instanceof ArrayReference array) {
                    int start = args.getStart() == null ? 0 : args.getStart();
                    int count = args.getCount() == null || args.getCount() <= 0
                            ? array.length() - start
                            : Math.min(args.getCount(), array.length() - start);
                    List<Value> values = count <= 0 ? List.of() : array.getValues(start, count);
                    for (int i = 0; i < values.size(); i++) {
                        out.add(variable("[" + (start + i) + "]", values.get(i)));
                    }
                } else {
                    ObjectReference o = object.object();
                    for (Field field : o.referenceType().allFields()) {
                        if (!field.isStatic() && !JvmSourceMap.hiddenField(field.name(), language)) {
                            out.add(variable(field.name(), o.getValue(field)));
                        }
                    }
                }
            }
        } catch (IncompatibleThreadStateException | InvalidStackFrameException | IllegalThreadStateException e) {
            throw failure("The program is running");
        } catch (ObjectCollectedException e) {
            throw failure("The object was garbage-collected");
        }
        VariablesResponse r = new VariablesResponse();
        r.setVariables(out.toArray(new Variable[0]));
        return r;
    }

    private Variable variable(String name, @Nullable Value value) {
        Variable v = new Variable();
        v.setName(name);
        try {
            v.setValue(display(value));
        } catch (ObjectCollectedException e) {
            v.setValue("(garbage-collected)"); // this row only: the rest of the request still answers
            return v;
        }
        v.setType(value == null ? null : value.type().name());
        v.setVariablesReference(
                value instanceof ObjectReference object && expandable(object) ? handle(new ObjectHandle(object)) : 0);
        if (value instanceof ArrayReference array) {
            v.setIndexedVariables(array.length());
        }
        return v;
    }

    private static boolean expandable(ObjectReference value) {
        if (value instanceof ArrayReference array) {
            return array.length() > 0;
        }
        return !(value instanceof StringReference) && boxed(value) == null;
    }

    /** What a value shows: a string quoted, a boxed number as its number, an object as its type and id. */
    static String display(@Nullable Value value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof PrimitiveValue p) {
            return p.toString();
        }
        if (value instanceof StringReference s) {
            String text = s.value();
            if (text.length() > MAX_STRING) {
                text = text.substring(0, MAX_STRING) + "…";
            }
            return "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\"";
        }
        String boxed = boxed(value);
        if (boxed != null) {
            return boxed;
        }
        if (value instanceof ArrayReference array) {
            String type = array.type().name();
            int bracket = type.indexOf('[');
            return (bracket > 0 ? type.substring(0, bracket) : type) + "[" + array.length() + "]";
        }
        ObjectReference o = (ObjectReference) value;
        String type = o.referenceType().name();
        int dot = type.lastIndexOf('.');
        return (dot >= 0 ? type.substring(dot + 1) : type) + " (id=" + o.uniqueID() + ")";
    }

    /** A boxed primitive's value ({@code Integer 5} → {@code 5}), read from its field; null otherwise. */
    private static @Nullable String boxed(Value value) {
        if (!(value instanceof ObjectReference o)) {
            return null;
        }
        String type = o.referenceType().name();
        if (!type.startsWith("java.lang.")) {
            return null;
        }
        switch (type) {
            case "java.lang.Integer",
                    "java.lang.Long",
                    "java.lang.Short",
                    "java.lang.Byte",
                    "java.lang.Double",
                    "java.lang.Float",
                    "java.lang.Boolean",
                    "java.lang.Character" -> {
                Field field = o.referenceType().fieldByName("value");
                Value v = field == null ? null : o.getValue(field);
                return v == null ? null : v.toString();
            }
            default -> {
                return null;
            }
        }
    }

    @Override
    public CompletableFuture<EvaluateResponse> evaluate(EvaluateArguments args) {
        return CompletableFuture.supplyAsync(() -> evaluateNow(args), jdi);
    }

    /**
     * A variable, {@code this}, or a field path from one ({@code order.lines.size}); anything else is refused
     * rather than run, so a hover or a watch never executes code in the program.
     */
    private EvaluateResponse evaluateNow(EvaluateArguments args) {
        String expression =
                args.getExpression() == null ? "" : args.getExpression().strip();
        if (!expression.matches("[A-Za-z_$][\\w$]*(\\.[A-Za-z_$][\\w$]*)*")) {
            throw failure("Only variables and their fields can be evaluated here");
        }
        Object h = args.getFrameId() == null ? null : handles.get(args.getFrameId());
        if (!(h instanceof FrameHandle frameHandle)) {
            throw failure("No frame to evaluate in");
        }
        try {
            com.sun.jdi.StackFrame frame = frameHandle.thread().frame(frameHandle.index());
            String[] parts = expression.split("\\.");
            Value value;
            int i = 1;
            if ("this".equals(parts[0])) {
                value = frame.thisObject();
            } else {
                LocalVariable local = null;
                try {
                    local = frame.visibleVariableByName(parts[0]);
                } catch (AbsentInformationException e) {
                    LOG.log(Level.FINEST, "no local variable table", e);
                }
                if (local != null) {
                    value = frame.getValue(local);
                } else if (frame.thisObject() != null) {
                    value = field(frame.thisObject(), parts[0]);
                    if (value == null && frame.thisObject().referenceType().fieldByName(parts[0]) == null) {
                        throw failure("'" + parts[0] + "' is not a variable here");
                    }
                } else {
                    throw failure("'" + parts[0] + "' is not a variable here");
                }
            }
            for (; i < parts.length; i++) {
                if (!(value instanceof ObjectReference o)) {
                    throw failure("'" + parts[i - 1] + "' has no fields");
                }
                if (o.referenceType().fieldByName(parts[i]) == null) {
                    throw failure("'" + parts[i] + "' is not a field of "
                            + o.referenceType().name());
                }
                value = field(o, parts[i]);
            }
            Variable v = variable(expression, value);
            EvaluateResponse r = new EvaluateResponse();
            r.setResult(v.getValue());
            r.setType(v.getType());
            r.setVariablesReference(v.getVariablesReference());
            return r;
        } catch (IncompatibleThreadStateException | InvalidStackFrameException e) {
            throw failure("The program is running");
        }
    }

    private static @Nullable Value field(ObjectReference o, String name) {
        Field f = o.referenceType().fieldByName(name);
        return f == null ? null : o.getValue(f);
    }

    // --- helpers -----------------------------------------------------------------------------------

    private int handle(Object target) {
        int id = nextHandle.getAndIncrement();
        handles.put(id, target);
        return id;
    }

    /** The connected JVM. Every request but launch and attach comes after one of them has set it. */
    private VirtualMachine vm() {
        VirtualMachine machine = vm;
        if (machine == null) {
            throw failure("No program is being debugged");
        }
        return machine;
    }

    private static RuntimeException failure(String message) {
        return new ResponseErrorException(new ResponseError(ResponseErrorCode.RequestFailed, message, null));
    }

    private static String string(@Nullable Object o) {
        if (o instanceof JsonPrimitive p) {
            return p.getAsString();
        }
        return o == null || o instanceof JsonNull ? "" : o.toString();
    }

    @SuppressWarnings("unchecked")
    private static List<String> strings(@Nullable Object o) {
        List<String> out = new ArrayList<>();
        if (o instanceof List<?> list) {
            for (Object item : list) {
                out.add(item == null ? "" : item instanceof JsonPrimitive p ? p.getAsString() : item.toString());
            }
        } else if (o instanceof JsonArray array) {
            array.forEach(e -> out.add(e.isJsonNull() ? "" : e.getAsString()));
        }
        return out;
    }

    private static Map<String, String> stringMap(@Nullable Object o) {
        Map<String, String> out = new LinkedHashMap<>();
        if (o instanceof Map<?, ?> map) {
            map.forEach((k, v) -> out.put(
                    String.valueOf(k),
                    v == null ? null : v instanceof JsonPrimitive p ? p.getAsString() : v.toString()));
        } else if (o instanceof JsonObject object) {
            object.entrySet()
                    .forEach(e -> out.put(
                            e.getKey(),
                            e.getValue().isJsonNull() ? null : e.getValue().getAsString()));
        }
        return out;
    }
}
