package com.editora.dap;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.editora.i18n.Messages;
import com.editora.io.PathKeys;
import com.editora.lsp.AsyncPipeWriter;
import com.editora.process.ProcessKind;
import com.editora.process.ProcessLabel;
import com.editora.process.ProcessRegistry;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.eclipse.lsp4j.debug.Breakpoint;
import org.eclipse.lsp4j.debug.BreakpointEventArguments;
import org.eclipse.lsp4j.debug.BreakpointEventArgumentsReason;
import org.eclipse.lsp4j.debug.BreakpointNotVerifiedReason;
import org.eclipse.lsp4j.debug.Capabilities;
import org.eclipse.lsp4j.debug.CapabilitiesEventArguments;
import org.eclipse.lsp4j.debug.CompletionItem;
import org.eclipse.lsp4j.debug.CompletionsArguments;
import org.eclipse.lsp4j.debug.ConfigurationDoneArguments;
import org.eclipse.lsp4j.debug.ContinueArguments;
import org.eclipse.lsp4j.debug.ContinuedEventArguments;
import org.eclipse.lsp4j.debug.DataBreakpoint;
import org.eclipse.lsp4j.debug.DataBreakpointAccessType;
import org.eclipse.lsp4j.debug.DataBreakpointInfoArguments;
import org.eclipse.lsp4j.debug.DisassembleArguments;
import org.eclipse.lsp4j.debug.DisassembledInstruction;
import org.eclipse.lsp4j.debug.DisconnectArguments;
import org.eclipse.lsp4j.debug.EvaluateArguments;
import org.eclipse.lsp4j.debug.ExceptionBreakMode;
import org.eclipse.lsp4j.debug.ExceptionBreakpointsFilter;
import org.eclipse.lsp4j.debug.ExceptionDetails;
import org.eclipse.lsp4j.debug.ExceptionInfoArguments;
import org.eclipse.lsp4j.debug.ExceptionInfoResponse;
import org.eclipse.lsp4j.debug.ExitedEventArguments;
import org.eclipse.lsp4j.debug.FunctionBreakpoint;
import org.eclipse.lsp4j.debug.GotoArguments;
import org.eclipse.lsp4j.debug.GotoTarget;
import org.eclipse.lsp4j.debug.GotoTargetsArguments;
import org.eclipse.lsp4j.debug.InitializeRequestArguments;
import org.eclipse.lsp4j.debug.InstructionBreakpoint;
import org.eclipse.lsp4j.debug.LoadedSourceEventArguments;
import org.eclipse.lsp4j.debug.LoadedSourceEventArgumentsReason;
import org.eclipse.lsp4j.debug.LoadedSourcesArguments;
import org.eclipse.lsp4j.debug.ModuleEventArguments;
import org.eclipse.lsp4j.debug.ModuleEventArgumentsReason;
import org.eclipse.lsp4j.debug.ModulesArguments;
import org.eclipse.lsp4j.debug.NextArguments;
import org.eclipse.lsp4j.debug.OutputEventArguments;
import org.eclipse.lsp4j.debug.PauseArguments;
import org.eclipse.lsp4j.debug.ReadMemoryArguments;
import org.eclipse.lsp4j.debug.RestartFrameArguments;
import org.eclipse.lsp4j.debug.ReverseContinueArguments;
import org.eclipse.lsp4j.debug.RunInTerminalRequestArguments;
import org.eclipse.lsp4j.debug.RunInTerminalResponse;
import org.eclipse.lsp4j.debug.Scope;
import org.eclipse.lsp4j.debug.ScopesArguments;
import org.eclipse.lsp4j.debug.SetBreakpointsArguments;
import org.eclipse.lsp4j.debug.SetBreakpointsResponse;
import org.eclipse.lsp4j.debug.SetDataBreakpointsArguments;
import org.eclipse.lsp4j.debug.SetExceptionBreakpointsArguments;
import org.eclipse.lsp4j.debug.SetExpressionArguments;
import org.eclipse.lsp4j.debug.SetFunctionBreakpointsArguments;
import org.eclipse.lsp4j.debug.SetInstructionBreakpointsArguments;
import org.eclipse.lsp4j.debug.SetVariableArguments;
import org.eclipse.lsp4j.debug.Source;
import org.eclipse.lsp4j.debug.SourceArguments;
import org.eclipse.lsp4j.debug.SourceBreakpoint;
import org.eclipse.lsp4j.debug.SourcePresentationHint;
import org.eclipse.lsp4j.debug.StackFrame;
import org.eclipse.lsp4j.debug.StackTraceArguments;
import org.eclipse.lsp4j.debug.StartDebuggingRequestArguments;
import org.eclipse.lsp4j.debug.StartDebuggingRequestArgumentsType;
import org.eclipse.lsp4j.debug.StepBackArguments;
import org.eclipse.lsp4j.debug.StepInArguments;
import org.eclipse.lsp4j.debug.StepInTarget;
import org.eclipse.lsp4j.debug.StepInTargetsArguments;
import org.eclipse.lsp4j.debug.StepOutArguments;
import org.eclipse.lsp4j.debug.SteppingGranularity;
import org.eclipse.lsp4j.debug.StoppedEventArguments;
import org.eclipse.lsp4j.debug.TerminateArguments;
import org.eclipse.lsp4j.debug.TerminatedEventArguments;
import org.eclipse.lsp4j.debug.ThreadEventArguments;
import org.eclipse.lsp4j.debug.ValueFormat;
import org.eclipse.lsp4j.debug.Variable;
import org.eclipse.lsp4j.debug.VariablesArguments;
import org.eclipse.lsp4j.debug.VariablesArgumentsFilter;
import org.eclipse.lsp4j.debug.WriteMemoryArguments;
import org.eclipse.lsp4j.debug.launch.DSPLauncher;
import org.eclipse.lsp4j.debug.services.IDebugProtocolClient;
import org.eclipse.lsp4j.debug.services.IDebugProtocolServer;
import org.eclipse.lsp4j.jsonrpc.Launcher;
import org.eclipse.lsp4j.jsonrpc.RemoteEndpoint;
import org.eclipse.lsp4j.jsonrpc.ResponseErrorException;
import org.eclipse.lsp4j.jsonrpc.messages.ResponseError;
import org.eclipse.lsp4j.jsonrpc.messages.ResponseErrorCode;
import org.eclipse.lsp4j.jsonrpc.services.JsonNotification;
import org.jspecify.annotations.Nullable;

/**
 * One Debug Adapter Protocol session over a TCP socket to the Microsoft java-debug adapter (started inside
 * jdtls via {@code vscode.java.startDebugSession}, which returns the port). Mirrors {@code LanguageServerSession}:
 * it implements {@link IDebugProtocolClient} to receive events, drives the DAP handshake
 * ({@code initialize} → on the {@code initialized} event send {@code setBreakpoints}/{@code setExceptionBreakpoints}
 * → {@code configurationDone}), and exposes the control + inspection requests.
 *
 * <p>Pure of JavaFX: event callbacks fire on the launcher's reader thread, so the {@link Host} — the one
 * {@link DapManager} makes for each session, bound to its epoch — marshals to the FX thread. Requests return raw
 * futures.
 *
 * <p><b>Multi-session adapters.</b> vscode-js-debug never debugs the program on the connection that
 * launched it. That first ("root") session only starts the launcher; for every debuggee it then sends the
 * reverse request {@code startDebugging} and waits for a <em>second</em> connection to the same port whose
 * {@code launch}/{@code attach} carries the configuration it supplied (including {@code __pendingTargetId}).
 * Breakpoints, stops, stepping and output all live on that child session. A root client therefore owns
 * its children: it opens one per {@code startDebugging}, gives each the current breakpoints and exception
 * filters, forwards their events to the one {@link Host}, addresses inspection and control requests to the
 * child that last stopped ({@link #target()}), and disposes them with itself. To the manager it remains a
 * single session.
 */
public final class DapClient implements IDebugProtocolClient {

    private static final Logger LOG = Logger.getLogger(DapClient.class.getName());
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);

    /** How long configurationDone waits for the breakpoints' and exception filters' answers (see initialized). */
    static final Duration CONFIGURATION_WAIT = Duration.ofSeconds(5);

    /** How long a request waits for the adapter's answer, in seconds (for messages that name it). */
    static long requestTimeoutSeconds() {
        return REQUEST_TIMEOUT.toSeconds();
    }

    /** Event sink (one per session, made by {@link DapManager}); calls arrive on the launcher's reader thread. */
    public interface Host {
        void onStopped(int threadId, String reason);

        /**
         * A stop, with whether the adapter suspended every thread or only {@code threadId}. java-debug
         * suspends per thread, so several threads can be stopped at once and each must be resumed.
         */
        default void onStopped(int threadId, String reason, boolean allThreadsStopped) {
            onStopped(threadId, reason);
        }

        void onContinued();

        /** A {@code continued} event for {@code threadId}, or for every thread. */
        default void onContinued(int threadId, boolean allThreadsContinued) {
            onContinued();
        }

        void onOutput(String text, String category);

        /** An output event that carries more than text (see {@link DapModels.OutputDetail}); null detail: plain. */
        default void onOutput(String text, String category, DapModels.@Nullable OutputDetail detail) {
            onOutput(text, category);
        }

        void onTerminated();

        void onError(String message);

        /** An adapter's refusal ({@link DapErrors.Detail}: whether to show it, a link); plain by default. */
        default void onError(String message, DapErrors.Detail detail) {
            onError(message);
        }

        default void onTransportClosed(@Nullable Throwable error) {
            onTerminated();
        }

        /**
         * The session ended, for {@code reason} ({@link SessionEnd}): told once per session, whichever of its
         * {@code terminated} event, its transport closing and its last child ending came first. {@code error} is what
         * closed the transport of a {@link SessionEnd.Reason#LOST lost} session (null: it closed cleanly). By default
         * {@link SessionEnd.Reason#TERMINATED} and {@link SessionEnd.Reason#CHILD_FAILED} are {@link #onTerminated},
         * {@link SessionEnd.Reason#LOST} is {@link #onTransportClosed}; a {@link SessionEnd.Reason#STOPPED} session is
         * never reported (whoever stopped it knows).
         */
        default void onEnded(SessionEnd.Reason reason, @Nullable Throwable error) {
            switch (reason) {
                case LOST -> onTransportClosed(error);
                case TERMINATED, CHILD_FAILED -> onTerminated();
                case STOPPED -> {}
            }
        }

        /**
         * What the adapter says about {@code file}'s breakpoints. {@code whole} is a {@code setBreakpoints}
         * answer, standing for every breakpoint of the file (one not listed has no answer yet); otherwise
         * the statuses are {@code breakpoint} events, each changing one breakpoint and leaving the rest.
         */
        default void onBreakpointStatus(Path file, List<DapModels.BreakpointStatus> statuses, boolean whole) {}

        /** Something the adapter wants the user told that is not program output (java-debug's
         *  {@code usernotification}: a breakpoint condition or log message it could not evaluate). */
        default void onNotice(String message, boolean error) {}

        /** The debuggee exited with {@code exitCode} (the adapter's {@code exited} event). */
        default void onExited(int exitCode) {}

        /** A thread of the program started or ended (the adapter's {@code thread} event). */
        default void onThreadsChanged() {}

        /** The conditions the user gave this session's exception filters, by filter id (none: empty). */
        default Map<String, String> exceptionFilterConditions() {
            return Map.of();
        }

        /**
         * What the client shows of the stopped program is out of date (the adapter's {@code invalidated} event):
         * {@code areas} of {@code all}, {@code stacks}, {@code threads}, {@code variables} (empty: all of them), for
         * thread {@code threadId} (null: any).
         */
        default void onInvalidated(java.util.Set<String> areas, @Nullable Integer threadId) {}

        /**
         * Memory the client may show changed (the adapter's {@code memory} event, DAP 1.49): {@code count} bytes from
         * {@code offset} bytes after {@code memoryReference}.
         */
        default void onMemoryChanged(String memoryReference, long offset, long count) {}

        /**
         * A long operation of the adapter's own (loading symbols, building, attaching): {@code progressStart},
         * {@code progressUpdate} and {@code progressEnd} by {@code id}. {@code title} is the start's (null after it),
         * {@code percent} null when not said, {@code ended} for the end.
         */
        default void onProgress(
                String id,
                @Nullable String title,
                @Nullable String message,
                @Nullable Integer percent,
                boolean ended) {}

        /** The process id of the program the adapter launched (java-debug's {@code processid} event). */
        default void onProcessId(long pid) {}

        /**
         * The adapter asks the client to start the debuggee itself ({@code runInTerminal}): {@code argv} in
         * {@code cwd} with {@code env} on top of the client's environment (a null value unsets a variable).
         * Completes with the process id. Only asked of a session that {@link #setRunsDebuggee offered} it.
         */
        default CompletableFuture<Long> onRunInTerminal(String cwd, List<String> argv, Map<String, String> env) {
            return CompletableFuture.failedFuture(new UnsupportedOperationException("runInTerminal"));
        }

        /** java-debug's {@code hotcodereplace} event: {@code changeType} (ERROR, WARNING, STARTING, END,
         *  BUILD_COMPLETE) and its message. See {@link #redefineClasses}. */
        default void onHotCodeReplace(String changeType, String message) {}
    }

    private final Host host;
    /** The root session this client is a child of, or null when it is the root (or a plain session). */
    private final @Nullable DapClient root;
    /** Root only: the live child sessions, in the order the adapter asked for them. */
    private final List<DapClient> children = new CopyOnWriteArrayList<>();

    /** TEST SEAM — {@code setBreakpoints} requests this session sent that the adapter has not answered yet. */
    private final AtomicInteger unansweredBreakpoints = new AtomicInteger();
    /** Root only: the child inspection/control requests are addressed to — the one that last stopped. */
    private volatile @Nullable DapClient focus;
    /** The port and adapter id of a socket transport, so a child can join the same adapter. */
    private volatile int port = -1;

    private volatile @Nullable String adapterId;
    private final ExecutorService executor = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "dap-session");
        t.setDaemon(true);
        return t;
    });

    // Volatile: set on a connect worker thread and read by dispose on another (the FX thread or dap-dispose).
    private volatile @Nullable Socket socket;
    /** The adapter subprocess for stdio transports (debugpy); null for socket transports. Killed on dispose. */
    private volatile @Nullable Process adapterProcess;

    private volatile @Nullable IDebugProtocolServer server;
    private volatile boolean disposed;

    /** How this session ended: every way it can end records its reason here, and the host is told once. */
    private final SessionEnd end = new SessionEnd();
    /** The breakpoints to install when the adapter signals {@code initialized} (snapshot taken on the FX
     *  thread at session start, so this never reads UI state off-thread). */
    private volatile List<DapModels.FileBreakpoints> initialBreakpoints = List.of();
    /** The chosen exception filters; null for the adapter's own defaults ({@link #defaultExceptionFilters}). */
    private volatile @Nullable List<String> exceptionFilters;

    /**
     * Filters the session sends besides the chosen ones: those exception breakpoints need (the adapter must stop on a
     * thrown exception for Editora to check its type). Not the user's choice, so not in {@link #exceptionFilters}.
     */
    private volatile List<String> extraExceptionFilters = List.of();

    /**
     * The exception types those exception breakpoints name, when the adapter can be told to stop on them alone
     * ({@link PythonExceptionTypes}): sent as {@code exceptionOptions}, in place of {@link #extraExceptionFilters}, to
     * an adapter that supports them. Empty: none, or the types cannot be told.
     */
    private volatile List<String> extraExceptionTypes = List.of();
    /** True once the adapter's {@code initialized} event installed the configuration (breakpoints +
     *  exception filters). Before that, a filter change only updates the field — {@link #initialized}
     *  will read it. After it, a change must be sent on the wire itself. */
    private volatile boolean configured;

    /** Whether this session offers {@code runInTerminal} — see {@link #setRunsDebuggee}. */
    private volatile boolean runsDebuggee;

    public DapClient(Host host) {
        this.host = host;
        this.root = null;
    }

    /**
     * Offers the adapter {@code runInTerminal} (call before {@link #connect}): a launch with
     * {@code console: integratedTerminal} then has the {@link Host} start the debuggee, which is what gives
     * it a standard input. The adapter sends no {@code output} events for such a process and does not end
     * it on {@code disconnect} (measured against java-debug 0.53.2) — both become the host's job.
     */
    public void setRunsDebuggee(boolean runsDebuggee) {
        this.runsDebuggee = runsDebuggee;
    }

    /** A child session of {@code root}; its events are folded into the root's host. */
    private DapClient(DapClient root) {
        this.root = root;
        this.host = root.childHost(this);
        this.paths = root.paths; // a child debugs on the same machine as its parent
    }

    /** How the adapter names files (call before {@link #connect}); {@link DapPaths#LOCAL} unless set. */
    private volatile DapPaths paths = DapPaths.LOCAL;

    public void setPaths(DapPaths paths) {
        this.paths = paths == null ? DapPaths.LOCAL : paths;
    }

    /** How this session's adapter names files ({@link #setPaths}). */
    DapPaths paths() {
        return paths;
    }

    public void setBreakpoints(List<DapModels.FileBreakpoints> breakpoints) {
        this.initialBreakpoints = breakpoints == null ? List.of() : List.copyOf(breakpoints);
    }

    /**
     * The session a request about the debuggee should go to: the child that last stopped, else the first
     * live child, else this client itself (every adapter that debugs on its first connection).
     */
    private DapClient target() {
        DapClient f = focus;
        if (f != null && !f.disposed) {
            return f;
        }
        for (DapClient child : children) {
            if (!child.disposed) {
                return child;
            }
        }
        return this;
    }

    /** A thread as its child session names it: the id that session's adapter gave it. */
    private record ChildThread(DapClient child, int threadId) {}

    /**
     * The first id a root gives a child's thread whose own id another child's thread already has. Above the ids
     * adapters hand out (js-debug numbers threads from 1), so a collision is rare and the usual id is kept.
     */
    static final int FIRST_SYNTHETIC_THREAD_ID = 1 << 24;

    /**
     * Root only: which child session each thread the UI knows belongs to, by the id the UI uses for it. A program's
     * child processes and workers are separate js-debug sessions, each numbering its own threads: their threads are
     * listed together, and a request about a thread goes to the session that owns it, under that session's id for it.
     * A thread keeps its own id unless another child's thread has it already; then it gets a synthetic one ({@link
     * #FIRST_SYNTHETIC_THREAD_ID} up). Before, one map keyed by the adapters' ids held both, so two children's thread 1
     * sent Continue and the steps to whichever had stopped last (LSP/DAP review 2026-12-06, D11). Guarded by itself.
     */
    private final Map<Integer, ChildThread> childThreads = new HashMap<>();

    /** Root only: the UI's id of each child thread, the reverse of {@link #childThreads}. Guarded by that map. */
    private final Map<ChildThread, Integer> uiThreadIds = new HashMap<>();

    /** Root only: the next synthetic thread id to try. Guarded by {@link #childThreads}. */
    private int nextSyntheticThreadId = FIRST_SYNTHETIC_THREAD_ID;

    /** Root only: the id the UI knows {@code child}'s thread {@code threadId} by (given it now if it has none yet). */
    private int uiThreadId(DapClient child, int threadId) {
        ChildThread key = new ChildThread(child, threadId);
        synchronized (childThreads) {
            Integer known = uiThreadIds.get(key);
            if (known != null) {
                return known;
            }
            int id = threadId;
            if (childThreads.containsKey(id)) {
                while (childThreads.containsKey(nextSyntheticThreadId)) {
                    nextSyntheticThreadId++;
                }
                id = nextSyntheticThreadId++;
            }
            childThreads.put(id, key);
            uiThreadIds.put(key, id);
            return id;
        }
    }

    /** Root only: the child thread the UI's {@code threadId} stands for, or null when it names none. */
    private @Nullable ChildThread childThread(int threadId) {
        synchronized (childThreads) {
            return childThreads.get(threadId);
        }
    }

    /**
     * The id the session a request about the UI's {@code threadId} goes to ({@link #target(int)}) knows that thread
     * by: a child's own id for it on a root, else {@code threadId} itself (a session without children, or a child).
     */
    private int childThreadId(int threadId) {
        ChildThread t = childThread(threadId);
        return t == null ? threadId : t.threadId();
    }

    /** Root only: the UI's ids of every thread of {@code child} it knows. */
    private List<Integer> uiThreadIdsOf(DapClient child) {
        List<Integer> ids = new ArrayList<>();
        synchronized (childThreads) {
            childThreads.forEach((id, t) -> {
                if (t.child() == child) {
                    ids.add(id);
                }
            });
        }
        return ids;
    }

    /** Root only: forgets the threads of {@code child}, which ended. */
    private void forgetThreadsOf(DapClient child) {
        synchronized (childThreads) {
            childThreads.values().removeIf(t -> t.child() == child);
            uiThreadIds.keySet().removeIf(t -> t.child() == child);
        }
    }

    /**
     * The session a request about {@code threadId} goes to: the child that owns it (which then becomes the focus,
     * so the frames and variables asked for next come from it too), else {@link #target()}.
     */
    private DapClient target(int threadId) {
        DapClient owner = ownerOf(threadId);
        if (owner != null) {
            focus = owner;
            return owner;
        }
        return target();
    }

    /**
     * The session a request about {@code threadId} goes to, leaving the focus where it is: for a request the user did
     * not aim at that thread (a thread dump asks every thread for its stack), after which the frames and variables
     * asked for next must still come from the session that stopped.
     */
    private DapClient targetQuietly(int threadId) {
        DapClient owner = ownerOf(threadId);
        return owner != null ? owner : target();
    }

    /** The live child session that owns {@code threadId}, or null. */
    private @Nullable DapClient ownerOf(int threadId) {
        ChildThread t = childThread(threadId);
        DapClient owner = t == null ? null : t.child();
        return owner != null && !owner.disposed && children.contains(owner) ? owner : null;
    }

    /** Live child sessions (test/diagnostic read). */
    int childCount() {
        return children.size();
    }

    /**
     * Sets the exception-breakpoint filters. Before the session starts these are installed by
     * {@link #initialized}; once it is running they must also go on the wire right away, because
     * {@code initialized} has already fired and will never read the field again — otherwise toggling
     * exception breakpoints mid-session silently does nothing while the UI reports it took effect.
     * Fire-and-forget, mirroring {@link #sendSetBreakpoints}.
     */
    public void setExceptionFilters(@Nullable List<String> filters) {
        // Under the lock, as breakpoints: initialized() may be sending the filters right now, and the new set must go
        // on the wire after that one (which it would otherwise overwrite), and reach a child that is joining.
        synchronized (configurationLock) {
            this.exceptionFilters = filters == null ? null : List.copyOf(filters);
            for (DapClient child : children) {
                child.setExceptionFilters(filters); // each session holds its own exception configuration
            }
            sendExceptionFiltersIfConfigured();
        }
    }

    /** Sends the exception filters in force when the session is configured (caller holds the lock). */
    private void sendExceptionFiltersIfConfigured() {
        IDebugProtocolServer s = server;
        if (s != null && configured) {
            try {
                ignore(timed(s.setExceptionBreakpoints(exceptionArguments())));
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "live setExceptionBreakpoints failed", e);
            }
        }
    }

    /** The adapter's {@code initialize} capabilities (kept for feature gating, e.g. Jump to Line). */
    private volatile @Nullable Capabilities capabilities;

    /**
     * The exception filters in force: the chosen ones, or — none chosen — those the adapter marks
     * {@code default: true} (debugpy: uncaught exceptions; java-debug and js-debug: none).
     */
    public List<String> effectiveExceptionFilters() {
        List<String> chosen = exceptionFilters;
        List<String> base = chosen != null ? chosen : defaultExceptionFilters(exceptionFilterOptions());
        return withExtras(base, extraExceptionFilters, exceptionFilterOptions());
    }

    /**
     * The {@code setExceptionBreakpoints} arguments in force: the filters ({@link #effectiveExceptionFilters}), or —
     * with exception types to tell an adapter that supports {@code exceptionOptions} — the chosen filters and the
     * types as options, so that it stops on those types only.
     */
    SetExceptionBreakpointsArguments exceptionArguments() {
        SetExceptionBreakpointsArguments ex = new SetExceptionBreakpointsArguments();
        List<String> types = extraExceptionTypes;
        Capabilities caps = capabilities;
        if (!types.isEmpty() && caps != null && Boolean.TRUE.equals(caps.getSupportsExceptionOptions())) {
            List<String> chosen = exceptionFilters;
            List<String> base = chosen != null ? chosen : defaultExceptionFilters(exceptionFilterOptions());
            ex.setFilters(base.toArray(new String[0]));
            ex.setExceptionOptions(PythonExceptionTypes.options(base, types));
        } else {
            ex.setFilters(effectiveExceptionFilters().toArray(new String[0]));
        }
        return withFilterConditions(ex, caps, host.exceptionFilterConditions());
    }

    /**
     * {@code ex} with each of its filters that has a condition in {@code conditions} (filter id → condition) sent as
     * a {@code filterOptions} entry instead, where the adapter takes one ({@code supportsExceptionFilterOptions}, and
     * the filter's {@code supportsCondition}): the adapter then stops only when the condition holds, as VS Code's
     * Edit Condition on an exception filter does. The condition means what the adapter says it does
     * ({@code conditionDescription}: js-debug evaluates it with the exception as {@code error}). Pure but for
     * {@code ex}, which it changes and returns.
     */
    static SetExceptionBreakpointsArguments withFilterConditions(
            SetExceptionBreakpointsArguments ex, @Nullable Capabilities caps, Map<String, String> conditions) {
        if (conditions.isEmpty()
                || caps == null
                || !Boolean.TRUE.equals(caps.getSupportsExceptionFilterOptions())
                || ex.getFilters() == null) {
            return ex;
        }
        Set<String> conditional = new HashSet<>();
        for (DapModels.ExceptionFilterOption o : exceptionFilterOptions(caps)) {
            if (o.supportsCondition()) {
                conditional.add(o.filter());
            }
        }
        List<String> plain = new ArrayList<>();
        List<org.eclipse.lsp4j.debug.ExceptionFilterOptions> options = new ArrayList<>();
        for (String filter : ex.getFilters()) {
            String condition = conditions.get(filter);
            if (condition != null && !condition.isBlank() && conditional.contains(filter)) {
                var o = new org.eclipse.lsp4j.debug.ExceptionFilterOptions();
                o.setFilterId(filter);
                o.setCondition(condition.strip());
                options.add(o);
            } else {
                plain.add(filter);
            }
        }
        if (!options.isEmpty()) {
            ex.setFilters(plain.toArray(new String[0]));
            ex.setFilterOptions(options.toArray(new org.eclipse.lsp4j.debug.ExceptionFilterOptions[0]));
        }
        return ex;
    }

    /**
     * Whether {@code ex} asks the adapter to stop on any exception: a filter, an exception option, or a filter with
     * a condition ({@code filterOptions}: with every filter on carrying one, {@code filters} is empty).
     */
    static boolean stopsOnAny(SetExceptionBreakpointsArguments ex) {
        return (ex.getFilters() != null && ex.getFilters().length > 0)
                || (ex.getExceptionOptions() != null && ex.getExceptionOptions().length > 0)
                || (ex.getFilterOptions() != null && ex.getFilterOptions().length > 0);
    }

    /** {@code base} and {@code extras} together, in the order the adapter lists its filters. Pure. */
    static List<String> withExtras(
            List<String> base, List<String> extras, List<DapModels.ExceptionFilterOption> options) {
        if (extras.isEmpty() || base.containsAll(extras)) {
            return base;
        }
        Set<String> on = new LinkedHashSet<>(base);
        on.addAll(extras);
        List<String> out = new ArrayList<>();
        for (DapModels.ExceptionFilterOption o : options) {
            if (on.remove(o.filter())) {
                out.add(o.filter());
            }
        }
        out.addAll(on); // any the adapter did not list (it had not answered yet)
        return List.copyOf(out);
    }

    /** Sets {@link #extraExceptionFilters}, and sends the filters again when the session is running. */
    public void setExtraExceptionFilters(List<String> extras) {
        setExtraExceptionFilters(extras, List.of());
    }

    /**
     * Sets {@link #extraExceptionFilters} and {@link #extraExceptionTypes}, and sends the filters again when the
     * session is running.
     */
    public void setExtraExceptionFilters(List<String> extras, List<String> types) {
        List<String> next = extras == null ? List.of() : List.copyOf(extras);
        List<String> nextTypes = types == null ? List.of() : List.copyOf(types);
        synchronized (configurationLock) { // see setExceptionFilters
            if (next.equals(extraExceptionFilters) && nextTypes.equals(extraExceptionTypes)) {
                return;
            }
            this.extraExceptionFilters = next;
            this.extraExceptionTypes = nextTypes;
            for (DapClient child : children) {
                child.setExtraExceptionFilters(next, nextTypes);
            }
            sendExceptionFiltersIfConfigured();
        }
    }

    /** The exception filters the adapter offers ({@code exceptionBreakpointFilters}); empty before it answered. */
    public List<DapModels.ExceptionFilterOption> exceptionFilterOptions() {
        return exceptionFilterOptions(capabilities);
    }

    static List<DapModels.ExceptionFilterOption> exceptionFilterOptions(@Nullable Capabilities caps) {
        if (caps == null || caps.getExceptionBreakpointFilters() == null) {
            return List.of();
        }
        List<DapModels.ExceptionFilterOption> out = new ArrayList<>();
        for (ExceptionBreakpointsFilter f : caps.getExceptionBreakpointFilters()) {
            if (f != null && f.getFilter() != null) {
                out.add(new DapModels.ExceptionFilterOption(
                        f.getFilter(),
                        f.getLabel() == null || f.getLabel().isBlank() ? f.getFilter() : f.getLabel(),
                        Boolean.TRUE.equals(f.getDefault_()),
                        Boolean.TRUE.equals(f.getSupportsCondition()),
                        f.getConditionDescription() == null ? "" : f.getConditionDescription()));
            }
        }
        return List.copyOf(out);
    }

    /** The filters of {@code options} that are on by default. */
    static List<String> defaultExceptionFilters(List<DapModels.ExceptionFilterOption> options) {
        return options.stream()
                .filter(DapModels.ExceptionFilterOption::byDefault)
                .map(DapModels.ExceptionFilterOption::filter)
                .toList();
    }

    /**
     * Whether the adapter logs a breakpoint's {@code logMessage} itself (DAP {@code supportsLogPoints}). netcoredbg
     * does not, and stops on such a breakpoint as on any other. Before the capabilities arrive it is taken to.
     */
    public boolean supportsLogPoints() {
        Capabilities caps = target().capabilities;
        return caps == null || Boolean.TRUE.equals(caps.getSupportsLogPoints());
    }

    /** Whether the adapter supports {@code gotoTargets}/{@code goto} (debugpy does; java-debug and
     *  vscode-js-debug currently do not). */
    public boolean supportsGotoTargets() {
        Capabilities caps = target().capabilities;
        return caps != null && Boolean.TRUE.equals(caps.getSupportsGotoTargetsRequest());
    }

    /**
     * Whether the adapter says where on a line a breakpoint can stop ({@code breakpointLocations}): js-debug (every
     * statement and call), java-debug (the line and its lambdas) and GDB (lines only) do; debugpy and CodeLLDB do not.
     */
    public boolean supportsBreakpointLocations() {
        Capabilities caps = target().capabilities;
        return caps != null && Boolean.TRUE.equals(caps.getSupportsBreakpointLocationsRequest());
    }

    /**
     * The 0-based columns of 0-based {@code line} of {@code file} a breakpoint can stop at, as the adapter says
     * ({@code breakpointLocations}), ascending and without repeats; those it gives no column (GDB's) or puts on another
     * line are left out.
     */
    public CompletableFuture<List<Integer>> breakpointLocations(Path file, int line) {
        DapClient session = target();
        if (session != this) {
            return session.breakpointLocations(file, line);
        }
        Source source = new Source();
        source.setName(file.getFileName().toString());
        source.setPath(paths.toAdapter(file));
        org.eclipse.lsp4j.debug.BreakpointLocationsArguments a =
                new org.eclipse.lsp4j.debug.BreakpointLocationsArguments();
        a.setSource(source);
        a.setLine(line + 1); // DAP is 1-based
        return timed(server().breakpointLocations(a))
                .thenApply(r -> columnsOn(line, r == null ? null : r.getBreakpoints()));
    }

    /** Pure: the 0-based columns of {@code locations} (1-based, as the adapter answers) on 0-based {@code line}. */
    static List<Integer> columnsOn(int line, org.eclipse.lsp4j.debug.BreakpointLocation @Nullable [] locations) {
        java.util.TreeSet<Integer> out = new java.util.TreeSet<>();
        if (locations != null) {
            for (var l : locations) {
                if (l != null && l.getLine() == line + 1 && l.getColumn() != null && l.getColumn() >= 1) {
                    out.add(l.getColumn() - 1);
                }
            }
        }
        return List.copyOf(out);
    }

    /**
     * Whether ending the session asks the adapter to end the program too (DAP {@code terminateDebuggee}). False for a
     * program the session attached to, which debugpy would otherwise kill on Stop; java-debug ignores it for an attach.
     */
    private volatile boolean terminateOnDisconnect = true;

    /** See {@link #terminateOnDisconnect}; call before the session ends. */
    public void setTerminateOnDisconnect(boolean terminate) {
        this.terminateOnDisconnect = terminate;
    }

    /**
     * Whether Stop asks the adapter to {@code terminate} its program, and waits for that (bounded), before the
     * {@code disconnect}: Flutter's adapter ends {@code flutter run} at once on a disconnect, before it has stopped the
     * app it ran, which then runs on with no parent (VS Code sends {@code terminate} first, which stops the app).
     */
    private volatile boolean terminateFirst;

    /** See {@link #terminateFirst}; call before the session ends. */
    public void setTerminateFirst(boolean terminateFirst) {
        this.terminateFirst = terminateFirst;
    }

    /** How long Stop waits for the adapter's answer to {@code terminate} ({@link #terminateFirst}). */
    static final long TERMINATE_WAIT_MILLIS = 5_000;

    /**
     * Whether the adapter ends its program by quitting, after it has answered {@code disconnect}: GDB on a debug server
     * ({@code target remote}) tells the server to end the program it started (or to let go of one it attached to) as
     * the last thing it does. Killed before that, it left gdbserver and the program behind, and it cannot quit at all
     * while the program runs. So Stop pauses a running program first, and lets the adapter exit by itself (bounded).
     */
    private volatile boolean endsProgramByQuitting;

    /** See {@link #endsProgramByQuitting}; call before the session ends. */
    public void setEndsProgramByQuitting(boolean quits) {
        this.endsProgramByQuitting = quits;
    }

    /** How long the end of the session waits for the answer to {@code disconnect} before the adapter is killed. */
    private volatile long disconnectWaitMillis = DISCONNECT_FLUSH_MILLIS;

    /**
     * Gives the adapter time to answer {@code disconnect}, since it ends its program first and nothing else would:
     * CodeLLDB on a debug server. Killed after the usual moment, it left the server and the program running. Call
     * before the session ends.
     */
    public void setEndsProgramBeforeAnswering() {
        this.disconnectWaitMillis = TERMINATE_WAIT_MILLIS;
    }

    /** When the adapter is killed though it has not quit yet ({@link System#nanoTime}); 0 before the session ends. */
    private volatile long quitDeadline;

    /** How long {@link #awaitPause} waits for a pause to stop the program before it asks again. */
    private static final long PAUSE_AGAIN_MILLIS = 500;

    /** Held to send a request that lets the program run, and to end that ({@link #awaitPause}). */
    private final Object resumeGate = new Object();

    /** Whether the program was let run and no stop has been reported since. */
    private volatile boolean resumedSinceStop;

    /**
     * Sends {@code request}, which lets the program run, unless the session is ending: a Continue still waiting for
     * its breakpoints set the program running behind Stop's back, and GDB could not quit.
     */
    private <T> CompletableFuture<T> letRun(Supplier<CompletableFuture<T>> request) {
        CompletableFuture<T> sent;
        synchronized (resumeGate) {
            if (disposed || quitDeadline != 0) {
                return CompletableFuture.failedFuture(new CancellationException("The debug session ended"));
            }
            resumedSinceStop = true; // before it is sent: the stop it leads to may come at once
            sent = request.get();
        }
        return sent.whenComplete((r, e) -> {
            if (e != null) {
                resumedSinceStop = false; // refused: still stopped, or it says so when asked
            }
        });
    }

    /** Completed by the next stop, while {@link #awaitPause} waits for one. */
    private volatile @Nullable CompletableFuture<Void> stopAwaited;

    /** What is left of the time the adapter has to quit, at least a millisecond. */
    private long quitMillisLeft() {
        return Math.max(1, TimeUnit.NANOSECONDS.toMillis(quitDeadline - System.nanoTime()));
    }

    /**
     * Starts the time the adapter has to quit, and pauses the program unless it is stopped already (it has a stack), has
     * ended, or was never reached: GDB reports a stop as soon as it has attached to a debug server.
     */
    private void awaitPause(IDebugProtocolServer s) {
        boolean letRun;
        synchronized (resumeGate) {
            quitDeadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(TERMINATE_WAIT_MILLIS);
            letRun = resumedSinceStop; // none is sent from here on
        }
        CompletableFuture<Void> stop = new CompletableFuture<>();
        stopAwaited = stop; // before asking: a stop that arrives in between counts
        int thread = lastStoppedThread;
        if (thread <= 0 || end.ended()) {
            stopAwaited = null;
            return;
        }
        try {
            StackTraceArguments top = new StackTraceArguments();
            top.setThreadId(thread);
            top.setLevels(1);
            // Not asked after a Continue: GDB answers that one before it lets the program run, and until it does a
            // stack trace is answered as if it stayed stopped (24 of 24 with GDB 16.3), so it was not paused.
            boolean stopped = !letRun
                    && s.stackTrace(top).handle((r, e) -> e == null).get(quitMillisLeft(), TimeUnit.MILLISECONDS);
            if (!stopped) {
                PauseArguments a = new PauseArguments();
                a.setThreadId(thread);
                // Again until it stops: GDB drops a pause that comes before the program is really running.
                while (!stop.isDone() && System.nanoTime() < quitDeadline) {
                    s.pause(a).get(quitMillisLeft(), TimeUnit.MILLISECONDS);
                    stop.copy()
                            .completeOnTimeout(null, PAUSE_AGAIN_MILLIS, TimeUnit.MILLISECONDS)
                            .get(quitMillisLeft(), TimeUnit.MILLISECONDS);
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException | RuntimeException e) {
            // refused (it has ended), or not stopped in time: disconnect anyway
        } finally {
            stopAwaited = null;
        }
    }

    /** Lets the adapter quit by itself until {@link #quitDeadline}. */
    private void awaitQuit(@Nullable Process adapter) {
        if (adapter == null) {
            return;
        }
        try {
            if (!adapter.waitFor(quitMillisLeft(), TimeUnit.MILLISECONDS)) {
                LOG.log(Level.WARNING, "the debugger did not quit in time; its remote program may still run");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Whether Stop first takes this session's breakpoints out of the program and resumes it, then detaches: Delve's
     * multi-client headless server keeps a client's breakpoints, and its halt, after that client leaves, so a program
     * only detached from stops at its next breakpoint with nobody there to resume it (probed with Delve 1.27).
     */
    private volatile boolean releaseBeforeDetach;

    /** See {@link #releaseBeforeDetach}; call before the session ends. */
    public void setReleaseBeforeDetach(boolean release) {
        this.releaseBeforeDetach = release;
    }

    /**
     * Clears this session's line and function breakpoints in the adapter, then continues the program: the future of the
     * {@code continue}'s answer, sent once the clears are answered (a refusal is fine: the program was running).
     */
    private CompletableFuture<?> releaseProgram(IDebugProtocolServer s) {
        List<CompletableFuture<?>> cleared = new ArrayList<>();
        try {
            for (DapModels.FileBreakpoints fb : initialBreakpoints) {
                if (fb.file() == null || fb.breakpoints().isEmpty() || !paths.owns(fb.file())) {
                    continue;
                }
                Source source = new Source();
                source.setName(String.valueOf(fb.file().getFileName()));
                source.setPath(paths.toAdapter(fb.file()));
                SetBreakpointsArguments a = new SetBreakpointsArguments();
                a.setSource(source);
                a.setBreakpoints(new SourceBreakpoint[0]);
                cleared.add(timed(s.setBreakpoints(a)));
            }
            Capabilities caps = capabilities;
            if (caps != null
                    && Boolean.TRUE.equals(caps.getSupportsFunctionBreakpoints())
                    && !memberBreakpoints.isEmpty()) {
                SetFunctionBreakpointsArguments a = new SetFunctionBreakpointsArguments();
                a.setBreakpoints(new FunctionBreakpoint[0]);
                cleared.add(timed(s.setFunctionBreakpoints(a)));
            }
        } catch (RuntimeException e) {
            LOG.log(Level.FINE, "clearing the breakpoints before a detach failed", e);
        }
        return CompletableFuture.allOf(cleared.toArray(CompletableFuture[]::new))
                .handle((v, e) -> null)
                .thenCompose(v -> {
                    ContinueArguments c = new ContinueArguments();
                    c.setThreadId(1); // Delve resumes every goroutine whatever the id
                    try {
                        return timed(s.continue_(c)).handle((r, e) -> null);
                    } catch (RuntimeException e) {
                        return CompletableFuture.completedFuture(null);
                    }
                });
    }

    /** {@link #releaseProgram}, waited for (bounded). */
    private void awaitRelease(IDebugProtocolServer s) {
        try {
            releaseProgram(s).get(TERMINATE_WAIT_MILLIS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException e) {
            // not answered in time: detach anyway
        }
    }

    /** The method breakpoints and field watchpoints in force (sent on {@code initialized} and when they change). */
    private volatile List<DapModels.MemberBreakpoint> memberBreakpoints = List.of();

    /**
     * Sets the method breakpoints and field watchpoints: remembered before the session is configured (the
     * {@code initialized} event sends them), sent at once after. An adapter that does not offer function or data
     * breakpoints is sent neither.
     */
    public void setMemberBreakpoints(@Nullable List<DapModels.MemberBreakpoint> breakpoints) {
        List<DapModels.MemberBreakpoint> list = breakpoints == null ? List.of() : List.copyOf(breakpoints);
        synchronized (configurationLock) {
            for (DapClient child : children) {
                child.setMemberBreakpoints(list); // each session holds its own breakpoints
            }
            memberBreakpoints = list;
            if (server != null && configured) {
                sendMemberBreakpointsNow();
            }
        }
    }

    /** The method breakpoints and field watchpoints this session was last given (test/diagnostic read). */
    List<DapModels.MemberBreakpoint> memberBreakpoints() {
        return memberBreakpoints;
    }

    /**
     * Sends {@code setFunctionBreakpoints} and {@code setDataBreakpoints}, each when the adapter offers it. Returns the
     * requests' answers, which {@code configurationDone} waits for as it does for the line breakpoints'.
     */
    private List<CompletableFuture<?>> sendMemberBreakpointsNow() {
        IDebugProtocolServer s = server;
        Capabilities caps = capabilities;
        List<CompletableFuture<?>> sent = new ArrayList<>();
        if (s == null || caps == null) {
            return sent;
        }
        List<DapModels.MemberBreakpoint> all = memberBreakpoints;
        try {
            if (Boolean.TRUE.equals(caps.getSupportsFunctionBreakpoints())) {
                List<FunctionBreakpoint> methods = new ArrayList<>();
                for (DapModels.MemberBreakpoint m : all) {
                    if (!m.field()) {
                        FunctionBreakpoint f = new FunctionBreakpoint();
                        f.setName(m.name());
                        f.setCondition(blankToNull(m.condition()));
                        f.setHitCondition(blankToNull(m.hitCondition()));
                        methods.add(f);
                    }
                }
                SetFunctionBreakpointsArguments a = new SetFunctionBreakpointsArguments();
                a.setBreakpoints(methods.toArray(new FunctionBreakpoint[0]));
                CompletableFuture<?> answer = timed(s.setFunctionBreakpoints(a));
                ignore(answer);
                sent.add(answer);
            }
            if (Boolean.TRUE.equals(caps.getSupportsDataBreakpoints())) {
                CompletableFuture<?> answer = sendDataBreakpoints(s, all, addressWatches);
                ignore(answer);
                sent.add(answer);
            }
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "setFunctionBreakpoints/setDataBreakpoints failed", e);
        }
        return sent;
    }

    /**
     * {@code setDataBreakpoints} with the field watchpoints of {@code members} and then {@code addresses}: the one
     * request sets them all, so each send carries both.
     */
    private CompletableFuture<org.eclipse.lsp4j.debug.SetDataBreakpointsResponse> sendDataBreakpoints(
            IDebugProtocolServer s, List<DapModels.MemberBreakpoint> members, List<DapModels.AddressWatch> addresses) {
        SetDataBreakpointsArguments a = new SetDataBreakpointsArguments();
        a.setBreakpoints(dataBreakpoints(members, addresses).toArray(new DataBreakpoint[0]));
        return timed(s.setDataBreakpoints(a));
    }

    /** The field watchpoints of {@code members}, then {@code addresses}, as {@code setDataBreakpoints} takes them. Pure. */
    static List<DataBreakpoint> dataBreakpoints(
            List<DapModels.MemberBreakpoint> members, List<DapModels.AddressWatch> addresses) {
        List<DataBreakpoint> out = new ArrayList<>();
        for (DapModels.MemberBreakpoint m : members) {
            if (m.field()) {
                DataBreakpoint d = new DataBreakpoint();
                d.setDataId(m.name());
                d.setAccessType(accessType(m.access()));
                d.setCondition(blankToNull(m.condition()));
                d.setHitCondition(blankToNull(m.hitCondition()));
                out.add(d);
            }
        }
        for (DapModels.AddressWatch w : addresses) {
            DataBreakpoint d = new DataBreakpoint();
            d.setDataId(w.dataId());
            d.setAccessType(accessType(w.access()));
            out.add(d);
        }
        return out;
    }

    /**
     * The data breakpoints on addresses of the session a request goes to ({@link #setAddressWatches}). Each session
     * (each process) has its own, and they are not kept for the next run: an address is this process's.
     */
    public List<DapModels.AddressWatch> addressWatches() {
        return target().addressWatches;
    }

    private volatile List<DapModels.AddressWatch> addressWatches = List.of();

    /**
     * Sets the data breakpoints on addresses of the session a request goes to to {@code watches}, sent with its field
     * watchpoints; the answer says which of {@code watches} the adapter set.
     */
    public CompletableFuture<List<DapModels.AddressWatchStatus>> setAddressWatches(
            List<DapModels.AddressWatch> watches) {
        DapClient session = target();
        if (session != this) {
            return session.setAddressWatches(watches);
        }
        List<DapModels.AddressWatch> list = List.copyOf(watches);
        addressWatches = list;
        List<DapModels.MemberBreakpoint> members = memberBreakpoints;
        int fields =
                (int) members.stream().filter(DapModels.MemberBreakpoint::field).count();
        return sendDataBreakpoints(server(), members, list)
                .thenApply(r -> addressResults(list, fields, r == null ? null : r.getBreakpoints()));
    }

    /**
     * What the adapter says of each of {@code watches}: the breakpoint at its index (after the {@code fields} field
     * watchpoints sent before them) of its answer, or set when it gave none. Pure.
     */
    static List<DapModels.AddressWatchStatus> addressResults(
            List<DapModels.AddressWatch> watches, int fields, Breakpoint @Nullable [] answer) {
        List<DapModels.AddressWatchStatus> out = new ArrayList<>();
        for (int i = 0; i < watches.size(); i++) {
            int at = fields + i;
            Breakpoint b = answer != null && at < answer.length ? answer[at] : null;
            boolean verified = b == null || b.isVerified();
            String message = b == null || b.getMessage() == null ? "" : b.getMessage();
            out.add(new DapModels.AddressWatchStatus(watches.get(i), verified, message));
        }
        return out;
    }

    /**
     * Whether the adapter watches memory by address ({@code supportsDataBreakpointBytes}, DAP 1.66: CodeLLDB,
     * netcoredbg), with data breakpoints at all.
     */
    public boolean supportsDataBreakpointBytes() {
        Capabilities caps = target().capabilities;
        return caps != null
                && Boolean.TRUE.equals(caps.getSupportsDataBreakpoints())
                && Boolean.TRUE.equals(caps.getSupportsDataBreakpointBytes());
    }

    /**
     * What a data breakpoint on {@code bytes} bytes at {@code address} would watch ({@code dataBreakpointInfo} with
     * {@code asAddress}): its {@code dataId} blank when the adapter cannot watch it, the description then saying why.
     */
    public CompletableFuture<DapModels.DataBreakpointTarget> addressWatchInfo(String address, int bytes) {
        DapClient session = target();
        if (session != this) {
            return session.addressWatchInfo(address, bytes);
        }
        DataBreakpointInfoArguments a = new DataBreakpointInfoArguments();
        a.setName(address);
        a.setAsAddress(true);
        a.setBytes(bytes);
        return timed(server().dataBreakpointInfo(a)).thenApply(DapClient::dataTarget);
    }

    /** {@code dataBreakpointInfo}'s answer as a target; its {@code dataId} blank when there is none. Pure. */
    static DapModels.DataBreakpointTarget dataTarget(org.eclipse.lsp4j.debug.@Nullable DataBreakpointInfoResponse r) {
        if (r == null) {
            return new DapModels.DataBreakpointTarget("", "", List.of());
        }
        List<String> types = new ArrayList<>();
        if (r.getAccessTypes() != null) {
            for (DataBreakpointAccessType t : r.getAccessTypes()) {
                if (t != null) {
                    types.add(
                            switch (t) {
                                case READ -> "read";
                                case READ_WRITE -> "readWrite";
                                default -> "write";
                            });
                }
            }
        }
        return new DapModels.DataBreakpointTarget(
                r.getDataId() == null ? "" : r.getDataId(),
                r.getDescription() == null ? "" : r.getDescription(),
                List.copyOf(types));
    }

    private static @Nullable String blankToNull(@Nullable String s) {
        return s == null || s.isBlank() ? null : s;
    }

    static DataBreakpointAccessType accessType(@Nullable String access) {
        if ("read".equals(access)) {
            return DataBreakpointAccessType.READ;
        }
        return "readWrite".equals(access) ? DataBreakpointAccessType.READ_WRITE : DataBreakpointAccessType.WRITE;
    }

    /** Whether the stopped session's adapter takes data breakpoints (java-debug: field watchpoints). */
    public boolean supportsDataBreakpoints() {
        Capabilities caps = target().capabilities;
        return caps != null && Boolean.TRUE.equals(caps.getSupportsDataBreakpoints());
    }

    /** Whether the adapter takes function breakpoints (java-debug: method breakpoints). */
    public boolean supportsFunctionBreakpoints() {
        Capabilities caps = target().capabilities;
        return caps != null && Boolean.TRUE.equals(caps.getSupportsFunctionBreakpoints());
    }

    /**
     * Asks what a data breakpoint on variable {@code name} of container {@code variablesReference} would watch;
     * empty when it can be watched by none (java-debug: anything but an object's field).
     */
    public CompletableFuture<Optional<DapModels.DataBreakpointTarget>> dataBreakpointInfo(
            int variablesReference, String name) {
        DapClient session = target();
        if (session != this) {
            return session.dataBreakpointInfo(variablesReference, name);
        }
        DataBreakpointInfoArguments a = new DataBreakpointInfoArguments();
        a.setVariablesReference(variablesReference);
        a.setName(name);
        return timed(server().dataBreakpointInfo(a)).thenApply(r -> {
            DapModels.DataBreakpointTarget t = dataTarget(r);
            return t.dataId().isBlank() ? Optional.<DapModels.DataBreakpointTarget>empty() : Optional.of(t);
        });
    }

    /**
     * Opens the socket to {@code 127.0.0.1:port} (with a few short retries — the adapter may need a moment
     * to start listening), wires the DAP launcher, and sends {@code initialize} with {@code adapterId}
     * (e.g. {@code "java"}/{@code "pwa-node"}). The returned future completes when the adapter's
     * capabilities arrive (the caller then sends {@code launch}/{@code attach}).
     *
     * <p>Used for socket transports: the jdtls-started java adapter and the {@code vscode-js-debug}
     * {@code dapDebugServer.js} (spawned by {@link DapManager}, which sets {@link #adapterProcess} via
     * {@link #setAdapterProcess} so it is killed on {@link #dispose}).
     */
    public CompletableFuture<Capabilities> connect(int port, @Nullable String adapterId) {
        return connect(LOOPBACKS, port, 50, 200, adapterId);
    }

    /**
     * {@link #connect(int, String)} to an adapter on {@code host} — another machine's, or a container's: a debug server
     * already listening there (Delve's headless one), so fewer and longer tries than for an adapter just started here.
     * A loopback name is this machine's, tried as {@link #connect(int, String)} does.
     */
    public CompletableFuture<Capabilities> connect(String host, int port, @Nullable String adapterId) {
        return isLoopback(host)
                ? connect(port, adapterId)
                : connect(new String[] {stripBrackets(host)}, port, 5, 2_000, adapterId);
    }

    /** Whether {@code host} names this machine's loopback ({@code localhost}, {@code 127.0.0.1}, {@code ::1}). */
    static boolean isLoopback(String host) {
        String h = stripBrackets(host.strip()).toLowerCase(Locale.ROOT);
        return h.isEmpty() || h.equals("localhost") || h.equals("::1") || h.startsWith("127.");
    }

    private static String stripBrackets(String host) {
        return host.startsWith("[") && host.endsWith("]") ? host.substring(1, host.length() - 1) : host;
    }

    private CompletableFuture<Capabilities> connect(
            String[] hosts, int port, int tries, int timeoutMillis, @Nullable String adapterId) {
        try {
            if (disposed) {
                return CompletableFuture.failedFuture(new CancellationException("disposed"));
            }
            // gives up early once the session is disposed
            Socket opened = openWithRetry(hosts, port, tries, timeoutMillis);
            if (disposed) {
                opened.close();
                return CompletableFuture.failedFuture(new CancellationException("disposed"));
            }
            socket = opened;
            if (disposed) {
                socket = null;
                opened.close();
                return CompletableFuture.failedFuture(new CancellationException("disposed"));
            }
            this.port = port;
            this.adapterId = adapterId;
            Launcher<IDebugProtocolServer> launcher = DSPLauncher.createClientLauncher(
                    this,
                    quietOnClose(opened.getInputStream()),
                    orderedWriter(opened.getOutputStream()),
                    executor,
                    c -> c);
            server = launcher.getRemoteProxy();
            endpoint = launcher.getRemoteEndpoint(); // java-debug's own requests (redefineClasses)
            watchTransport(launcher.startListening());
            // A socket adapter can be joined by a second connection, so child sessions are possible here.
            return timed(server.initialize(initArgs(adapterId, true, runsDebuggee)))
                    .thenApply(c -> {
                        this.capabilities = c;
                        return c;
                    });
        } catch (Exception e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt(); // a Stop interrupted the connect: keep saying so
            }
            if (!disposed) {
                LOG.log(Level.WARNING, "Failed to connect to debug adapter on port " + port, e);
            }
            return CompletableFuture.failedFuture(e);
        }
    }

    /**
     * Wires the DAP launcher to a subprocess's stdin/stdout (the stdio transport used by debugpy:
     * {@code python -m debugpy.adapter}) and sends {@code initialize} with {@code adapterId} (e.g.
     * {@code "python"}). The process is killed (with its descendants) on {@link #dispose}; its stderr
     * must be {@code Redirect.DISCARD}ed by the caller (an undrained PIPE deadlocks, like the LSP servers).
     */
    public CompletableFuture<Capabilities> connectStdio(Process process, String adapterId) {
        try {
            if (disposed) {
                ProcessRegistry.killTree(process);
                return CompletableFuture.failedFuture(new CancellationException("disposed"));
            }
            this.adapterProcess = process;
            if (disposed) {
                this.adapterProcess = null;
                ProcessRegistry.killTree(process);
                return CompletableFuture.failedFuture(new CancellationException("disposed"));
            }
            // reaped on JVM exit / next-run startup if we die without dispose()
            ProcessRegistry.track(process, ProcessLabel.of(ProcessKind.DEBUG_ADAPTER, adapterId, null));
            watchProcess(process);
            Launcher<IDebugProtocolServer> launcher = DSPLauncher.createClientLauncher(
                    this,
                    quietOnClose(process.getInputStream()),
                    orderedWriter(process.getOutputStream()),
                    executor,
                    c -> c);
            server = launcher.getRemoteProxy();
            endpoint = launcher.getRemoteEndpoint(); // java-debug's own requests (redefineClasses)
            watchTransport(launcher.startListening());
            return timed(server.initialize(initArgs(adapterId, childSessions != null, runsDebuggee)))
                    .thenApply(c -> {
                        this.capabilities = c;
                        return c;
                    });
        } catch (Exception e) {
            LOG.log(Level.WARNING, "Failed to wire stdio debug adapter", e);
            return CompletableFuture.failedFuture(e);
        }
    }

    /**
     * Wires the DAP launcher to an adapter in this process ({@code fromAdapter}/{@code toAdapter}, ended by closing
     * {@code transport}: {@link com.editora.dap.jvm.JvmDebugServer#open}) and sends {@code initialize}. No port is
     * opened, so no other local user can reach the adapter (M4). It starts no child sessions.
     */
    public CompletableFuture<Capabilities> connectStreams(
            InputStream fromAdapter, OutputStream toAdapter, AutoCloseable transport, String adapterId) {
        try {
            if (disposed) {
                transport.close();
                return CompletableFuture.failedFuture(new CancellationException("disposed"));
            }
            streamTransport = transport;
            closeOnDispose.add(transport);
            if (disposed) {
                transport.close();
                return CompletableFuture.failedFuture(new CancellationException("disposed"));
            }
            this.adapterId = adapterId;
            Launcher<IDebugProtocolServer> launcher = DSPLauncher.createClientLauncher(
                    this, quietOnClose(fromAdapter), orderedWriter(toAdapter), executor, c -> c);
            server = launcher.getRemoteProxy();
            endpoint = launcher.getRemoteEndpoint();
            watchTransport(launcher.startListening());
            return timed(server.initialize(initArgs(adapterId, false, runsDebuggee)))
                    .thenApply(c -> {
                        this.capabilities = c;
                        return c;
                    });
        } catch (Exception e) {
            LOG.log(Level.WARNING, "Failed to wire an in-process debug adapter", e);
            return CompletableFuture.failedFuture(e);
        }
    }

    /** The in-process connection {@link #connectStreams} wired, closed when the transport is cut; else null. */
    private volatile @Nullable AutoCloseable streamTransport;

    /** The ordered writer to the adapter; null until connected. */
    private volatile com.editora.lsp.@Nullable AsyncPipeWriter writer;

    /** How long {@link #dispose} lets a queued {@code disconnect} reach the adapter before closing. */
    private static final long DISCONNECT_FLUSH_MILLIS = 250;

    /**
     * What lsp4j writes to instead of the socket or pipe itself. lsp4j writes on the calling thread, and
     * Resume, Step, evaluate and the variables requests are issued from the FX thread: an adapter that has
     * stopped reading (paused, wedged, a full socket buffer) would hold the editor in that write. Requests
     * are queued in call order and one thread does the writing; an adapter that never reads again has its
     * transport cut once the backlog limit is reached, which ends the session like any lost connection.
     */
    private OutputStream orderedWriter(OutputStream transport) {
        var out = new AsyncPipeWriter(transport, "dap-writer", this::cutTransport);
        writer = out;
        return out;
    }

    private void cutTransport() {
        try {
            Socket s = socket;
            if (s != null) {
                s.close(); // also releases the writer thread blocked in the socket write
            }
            AutoCloseable streams = streamTransport;
            if (streams != null) {
                streams.close();
            }
        } catch (Exception ignored) {
            // best effort
        }
        ProcessRegistry.killTree(adapterProcess);
    }

    /** Completes when the adapter subprocess has exited; at once when Editora did not start one. */
    public CompletableFuture<?> adapterExited() {
        Process p = adapterProcess;
        return p == null ? CompletableFuture.completedFuture(null) : p.onExit();
    }

    /** Records the adapter subprocess (socket transports that spawn their own server, e.g. js-debug) so
     *  {@link #dispose} kills it and its descendants. */
    public void setAdapterProcess(Process process) {
        this.adapterProcess = process;
        if (disposed) {
            this.adapterProcess = null;
            ProcessRegistry.killTree(process);
            return;
        }
        // reaped on JVM exit / next-run startup if we die without dispose()
        String named = adapterId;
        ProcessRegistry.track(process, ProcessLabel.of(ProcessKind.DEBUG_ADAPTER, named == null ? "" : named, null));
        watchProcess(process);
    }

    /**
     * The loopback addresses an adapter may be listening on. vscode-js-debug binds {@code localhost}, which
     * on many systems resolves to {@code ::1} first — so an adapter that had started correctly was reported
     * as unreachable when only the IPv4 loopback was tried.
     */
    private static final String[] LOOPBACKS = {"127.0.0.1", "::1"};

    private Socket openWithRetry(String[] hosts, int port, int tries, int timeoutMillis) throws InterruptedException {
        for (int i = 0; i < tries; i++) {
            if (disposed) { // Stop while connecting: the retries would otherwise go on for seconds
                throw new CancellationException("disposed");
            }
            for (String address : hosts) {
                Socket s = newSocket(address);
                remoteTransport = !isLoopback(address);
                try {
                    s.connect(new InetSocketAddress(address, port), timeoutMillis);
                    return s;
                } catch (Exception e) {
                    try {
                        s.close();
                    } catch (IOException ignored) {
                        // nothing was opened
                    }
                }
            }
            Thread.sleep(40);
        }
        throw new IllegalStateException(
                hosts == LOOPBACKS
                        ? Messages.tr("debug.error.noConnection", port)
                        : Messages.tr("debug.error.noConnectionTo", hosts[0] + ":" + port));
    }

    /** An unconnected socket for {@code address}: one to another machine has {@link #keepAlive} on. */
    static Socket newSocket(String address) {
        Socket s = new Socket();
        if (!isLoopback(address)) {
            keepAlive(s);
        }
        return s;
    }

    /** Seconds a remote connection may sit idle before the first keepalive probe (M14). */
    static final int KEEPALIVE_IDLE_SECONDS = 30;

    /** Seconds between keepalive probes. */
    static final int KEEPALIVE_INTERVAL_SECONDS = 10;

    /** How many keepalive probes go unanswered before the OS drops the connection. */
    static final int KEEPALIVE_PROBES = 3;

    /**
     * Turns on TCP keepalive for a connection to another machine, with short probe timings where the platform has them:
     * a network that drops under a remote attach then closes the socket within about a minute, and the session ends as
     * the adapter lost (LSP/DAP review 2026-12-06, M14). Best effort: an option the socket refuses is left as it was.
     */
    static void keepAlive(Socket s) {
        try {
            s.setKeepAlive(true);
            var supported = s.supportedOptions();
            if (supported.contains(jdk.net.ExtendedSocketOptions.TCP_KEEPIDLE)) {
                s.setOption(jdk.net.ExtendedSocketOptions.TCP_KEEPIDLE, KEEPALIVE_IDLE_SECONDS);
            }
            if (supported.contains(jdk.net.ExtendedSocketOptions.TCP_KEEPINTERVAL)) {
                s.setOption(jdk.net.ExtendedSocketOptions.TCP_KEEPINTERVAL, KEEPALIVE_INTERVAL_SECONDS);
            }
            if (supported.contains(jdk.net.ExtendedSocketOptions.TCP_KEEPCOUNT)) {
                s.setOption(jdk.net.ExtendedSocketOptions.TCP_KEEPCOUNT, KEEPALIVE_PROBES);
            }
        } catch (IOException | UnsupportedOperationException e) {
            LOG.log(Level.FINE, "Could not set keepalive on the debug adapter connection", e);
        }
    }

    /**
     * {@code startDebugging}: whether the adapter may ask for child sessions. Declared for socket transports, where a
     * child can connect to the same port, and for a stdio adapter only with {@link #setChildSessions}: debugpy then
     * names, for each subprocess, a port of its own to attach a session to.
     */
    private static InitializeRequestArguments initArgs(
            @Nullable String adapterId, boolean startDebugging, boolean runInTerminal) {
        InitializeRequestArguments a = new InitializeRequestArguments();
        a.setSupportsStartDebuggingRequest(startDebugging);
        a.setClientID("editora");
        a.setClientName("Editora");
        a.setAdapterID(adapterId == null || adapterId.isBlank() ? "java" : adapterId);
        a.setPathFormat("path");
        a.setLinesStartAt1(true);
        a.setColumnsStartAt1(true);
        a.setSupportsRunInTerminalRequest(runInTerminal);
        // Lets the adapter report indexedVariables/namedVariables, so a huge array is fetched page by page.
        a.setSupportsVariablePaging(true);
        // Lets it give a value's address (memoryReference), which the Memory view reads from.
        a.setSupportsMemoryReferences(true);
        // Lets it say its long operations (progressStart/Update/End) and that a view went stale (invalidated).
        a.setSupportsProgressReporting(true);
        a.setSupportsInvalidatedEvent(true);
        // Lets it say memory changed (memory): an open Memory view over it is read again.
        a.setSupportsMemoryEvent(true);
        return a;
    }

    private void watchTransport(Future<Void> listening) {
        executor.submit(() -> {
            Throwable failure = null;
            try {
                listening.get();
            } catch (ExecutionException e) {
                failure = e.getCause();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (RuntimeException e) {
                failure = e;
            }
            // A child session that reported its program's exit and then closed, with no terminated of its own, ended
            // normally: only a child that closes with its program unaccounted for was lost (pass-5 review, D9).
            endWith(
                    root != null && programExited ? SessionEnd.Reason.TERMINATED : SessionEnd.Reason.LOST,
                    failure); // after a terminated (or a Stop) this changes nothing
        });
    }

    private void watchProcess(Process process) {
        if (process != null) {
            // On a thread of its own: the host may wait a moment for the adapter's last stderr lines, which must not
            // hold the thread that reports every process's exit.
            process.onExit()
                    .thenRun(() -> Thread.ofVirtual()
                            .name("dap-adapter-exit")
                            .start(() -> endWith(SessionEnd.Reason.LOST, null)));
        }
    }

    /** The adapter proxy; set by {@link #connect} / {@link #connectStdio} before any request is sent. */
    private IDebugProtocolServer server() {
        IDebugProtocolServer s = server;
        if (s == null) {
            throw new IllegalStateException("Debug adapter is not connected");
        }
        return s;
    }

    /**
     * How many requests in a row ran out of {@link #requestWait} with no answer between them before the adapter is taken
     * as lost: a remote attach whose network dropped never closes its socket, so the session would show as live forever
     * (LSP/DAP review 2026-12-06, M14). A running program with no request outstanding times nothing out.
     */
    static final int TIMEOUTS_IN_A_ROW_LOST = 3;

    /**
     * Whether this session's adapter is on another machine (a remote attach). Only there do timeouts in a row end the
     * session: a local adapter that is briefly slow — java-debug busy, three requests sent together for a stop — would
     * otherwise be cut off while healthy, and a local one that dies closes its pipe or socket anyway.
     */
    private volatile boolean remoteTransport;

    /** Treats this session's adapter as remote (tests: the fake adapter listens on loopback). */
    void setRemoteTransportForTest(boolean remote) {
        this.remoteTransport = remote;
    }

    /** Requests that ran out of {@link #requestWait} since the adapter last answered one. */
    private final AtomicInteger timeoutsInARow = new AtomicInteger();

    /** How long a request waits for the adapter's answer: {@link #REQUEST_TIMEOUT}, shorter in tests. */
    private volatile Duration requestWait = REQUEST_TIMEOUT;

    /** {@link #timeoutsInARow} (tests). */
    int timeoutsInARow() {
        return timeoutsInARow.get();
    }

    /** Sets {@link #requestWait} (tests); null restores {@link #REQUEST_TIMEOUT}. */
    void setRequestWait(@Nullable Duration wait) {
        this.requestWait = wait == null ? REQUEST_TIMEOUT : wait;
    }

    /**
     * {@code future} waited for {@link #requestWait}. Every answer (an error too) resets {@link #timeoutsInARow}; the
     * {@link #TIMEOUTS_IN_A_ROW_LOST}th timeout in a row ends the session as the adapter lost.
     */
    private <T> CompletableFuture<T> timed(CompletableFuture<T> future) {
        CompletableFuture<T> waited = withTimeout(future, requestWait);
        ignore(waited.whenComplete((r, e) -> noteAnswer(e)));
        return waited;
    }

    private void noteAnswer(@Nullable Throwable error) {
        if (!(error instanceof TimeoutException)) {
            if (!(error instanceof CancellationException)) {
                timeoutsInARow.set(0);
            }
            return;
        }
        if (!remoteTransport) {
            return; // a local adapter's slowness is not a lost network (see remoteTransport)
        }
        if (timeoutsInARow.incrementAndGet() >= TIMEOUTS_IN_A_ROW_LOST && !disposed) {
            LOG.warning("Debug adapter answered none of " + TIMEOUTS_IN_A_ROW_LOST + " requests in a row; ending");
            endWith(
                    SessionEnd.Reason.LOST,
                    new TimeoutException("no answer to " + TIMEOUTS_IN_A_ROW_LOST + " requests in a row"));
            cutTransport(); // a half-open socket is closed rather than left for the OS to notice
        }
    }

    static <T> CompletableFuture<T> withTimeout(CompletableFuture<T> future, Duration timeout) {
        return future.orTimeout(Math.max(1, timeout.toMillis()), TimeUnit.MILLISECONDS);
    }

    /** Sends the {@code launch} request (body from {@link LaunchConfig#launch}), waited for {@link #launchWait}. */
    public CompletableFuture<Void> launch(Map<String, Object> args) {
        return launchTimed(server().launch(launchDecorator.apply(args)));
    }

    /** Sends the {@code attach} request (body from {@link LaunchConfig#attach}), waited for {@link #launchWait}. */
    public CompletableFuture<Void> attach(Map<String, Object> args) {
        return launchTimed(server().attach(launchDecorator.apply(args)));
    }

    /**
     * How long a {@code launch} or {@code attach} is waited for. Most adapters answer at once; ElixirLS answers only
     * once it has compiled the project and interpreted its modules, which for a fresh Phoenix app is well past
     * {@link #REQUEST_TIMEOUT} (see {@link ElixirLaunch#LAUNCH_WAIT}).
     */
    private volatile Duration launchWait = REQUEST_TIMEOUT;

    /** Sets {@link #launchWait}. */
    public void setLaunchWait(@Nullable Duration wait) {
        this.launchWait = wait == null ? REQUEST_TIMEOUT : wait;
    }

    /** {@link #launchWait}. */
    public Duration launchWait() {
        return launchWait;
    }

    /** A request not answered within {@code seconds}: for a message that names the wait that ran out. */
    public static final class NoAnswer extends TimeoutException {
        private static final long serialVersionUID = 1L;

        /** The wait that ran out, in seconds. */
        public final long seconds;

        NoAnswer(long seconds) {
            super("no answer within " + seconds + " s");
            this.seconds = seconds;
        }
    }

    private CompletableFuture<Void> launchTimed(CompletableFuture<Void> future) {
        Duration wait = launchWait;
        future.thenRun(() -> rememberProgram(true)); // most adapters have started the program when they answer
        return withTimeout(future, wait)
                .exceptionallyCompose(e -> CompletableFuture.failedFuture(
                        e instanceof TimeoutException ? new NoAnswer(wait.toSeconds()) : e));
    }

    /** How long an {@code evaluate} is waited for: past the debugger's own time limit ({@link EvaluationLimits#wait}). */
    private volatile Duration evaluationWait = REQUEST_TIMEOUT;

    /** Sets {@link #evaluationWait}. */
    public void setEvaluationWait(Duration wait) {
        this.evaluationWait = wait == null ? REQUEST_TIMEOUT : wait;
    }

    /** How long an evaluation is waited for, in seconds. */
    public long evaluationWaitSeconds() {
        return evaluationWait.toSeconds();
    }

    /** What a launch or attach adds to its request before it is sent: Don't step into, the evaluation time limit. */
    private volatile UnaryOperator<Map<String, Object>> launchDecorator = a -> a;

    /** Sets {@link #launchDecorator} (a child session's request is its parent adapter's, and is sent as it is). */
    public void setLaunchDecorator(UnaryOperator<Map<String, Object>> decorator) {
        this.launchDecorator = decorator == null ? a -> a : decorator;
    }

    // --- IDebugProtocolClient events (launcher reader thread) -----------------------------------

    @Override
    public void initialized() {
        // The adapter is ready for configuration: install breakpoints + exception filters, then signal
        // configurationDone so it proceeds with launch/attach.
        //
        // CRITICAL: this runs on the DAP *reader* thread. We must NOT block here — a .join() would
        // deadlock, since the response we'd wait for is delivered by this same thread. So configurationDone is
        // chained after the answers instead: an adapter that handles requests concurrently (vscode-js-debug)
        // could otherwise let the program run before a breakpoint was in place — a column breakpoint, which
        // js-debug places with more work than a line one, was missed that way about one run in three. VS Code
        // waits for these answers too; an adapter that does not answer holds the program back at most
        // CONFIGURATION_WAIT.
        try {
            List<CompletableFuture<?>> configuring = new ArrayList<>();
            synchronized (configurationLock) {
                // Configured from here on: a breakpoint change made while this runs waits for the lock and then
                // goes on the wire after the set sent here, never before it (which this set would overwrite).
                configured = true;
                for (DapModels.FileBreakpoints fb : initialBreakpoints) {
                    configuring.add(setBreakpointsNow(fb));
                }
                SetExceptionBreakpointsArguments ex = exceptionArguments();
                if (stopsOnAny(ex)) {
                    CompletableFuture<?> sent = timed(server().setExceptionBreakpoints(ex));
                    ignore(sent);
                    configuring.add(sent);
                }
                if (!memberBreakpoints.isEmpty()) {
                    configuring.addAll(sendMemberBreakpointsNow());
                }
            }
            CompletableFuture.allOf(configuring.stream()
                            .map(f -> f.handle((r, e) -> null))
                            .toArray(CompletableFuture[]::new))
                    .completeOnTimeout(null, CONFIGURATION_WAIT.toMillis(), TimeUnit.MILLISECONDS)
                    .whenComplete((v, e) -> {
                        if (disposed) {
                            return;
                        }
                        try {
                            ignore(timed(server().configurationDone(new ConfigurationDoneArguments())));
                        } catch (RuntimeException failed) {
                            LOG.log(Level.WARNING, "configurationDone failed", failed);
                        }
                    });
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "configuration phase failed", e);
        }
    }

    @Override
    public void stopped(StoppedEventArguments args) {
        resumedSinceStop = false;
        rememberProgram(false);
        Integer tid = args.getThreadId();
        if (tid == null) {
            // threadId is optional: a stop that names none is of the thread that stopped last, else of the first the
            // adapter lists. As thread 0 its stack failed and Continue and the steps named a thread there is not.
            int last = lastStoppedThread;
            if (last > 0) {
                stoppedOn(last, args);
            } else {
                threads()
                        .handle((list, e) -> list == null || list.isEmpty()
                                ? 0
                                : list.getFirst().id())
                        .thenAccept(first -> stoppedOn(first, args));
            }
            return;
        }
        stoppedOn(tid, args);
    }

    /** The thread the last stop that named one was of (0: none yet). */
    private volatile int lastStoppedThread;

    /** The program is no longer running: it stopped, or the session ended. */
    private void releaseAwaitedStop() {
        CompletableFuture<Void> awaited = stopAwaited;
        if (awaited != null) {
            awaited.complete(null);
        }
    }

    private void stoppedOn(int threadId, StoppedEventArguments args) {
        releaseAwaitedStop();
        if (threadId > 0) {
            lastStoppedThread = threadId;
        }
        // Kept for exceptionInfo(): the only description of an exception stop some adapters ever give.
        String text = args.getText() != null && !args.getText().isBlank() ? args.getText() : args.getDescription();
        if (text == null || text.isBlank()) {
            stopTexts.remove(threadId);
        } else {
            stopTexts.put(threadId, text.strip());
        }
        host.onStopped(threadId, args.getReason(), Boolean.TRUE.equals(args.getAllThreadsStopped()));
    }

    // --- loaded sources and modules -------------------------------------------------------------------------------

    /** What this session's adapter said it loaded ({@code loadedSource} events), by {@link DapModels.LoadedSource#key}. */
    private final Map<String, DapModels.LoadedSource> sourcesSeen = Collections.synchronizedMap(new LinkedHashMap<>());

    /** The modules this session's adapter said were loaded ({@code module} events), by id. */
    private final Map<String, DapModels.ModuleInfo> modulesSeen = Collections.synchronizedMap(new LinkedHashMap<>());

    /** Root only: the session that listed each {@code sourceReference}, which is the one to ask for its text. */
    private final Map<Integer, DapClient> sourceOwners = new ConcurrentHashMap<>();

    @Override
    public void loadedSource(LoadedSourceEventArguments args) {
        DapModels.LoadedSource s = args == null ? null : loadedSource(args.getSource(), paths);
        if (s == null) {
            return;
        }
        if (args.getReason() == LoadedSourceEventArgumentsReason.REMOVED) {
            sourcesSeen.remove(s.key());
        } else {
            sourcesSeen.put(s.key(), s);
        }
    }

    @Override
    public void module(ModuleEventArguments args) {
        DapModels.ModuleInfo m = args == null ? null : moduleInfo(args.getModule());
        if (m == null) {
            return;
        }
        if (args.getReason() == ModuleEventArgumentsReason.REMOVED) {
            modulesSeen.remove(m.id());
        } else {
            modulesSeen.put(m.id(), m);
        }
    }

    /** {@code src} as a loaded source; null when it names nothing. */
    static DapModels.@Nullable LoadedSource loadedSource(@Nullable Source src, DapPaths paths) {
        if (src == null) {
            return null;
        }
        String raw = src.getPath() == null ? "" : src.getPath();
        int ref = src.getSourceReference() == null ? 0 : src.getSourceReference();
        Path file = null;
        if (!raw.isEmpty() && ref <= 0 && !raw.startsWith("<")) {
            Path p = paths.fromAdapter(raw);
            file = p != null && p.isAbsolute() ? p : null;
        }
        String name = src.getName();
        if (name == null || name.isBlank()) {
            name = file != null && file.getFileName() != null
                    ? file.getFileName().toString()
                    : raw;
        }
        if (raw.isEmpty() && ref <= 0 && name.isBlank()) {
            return null;
        }
        return new DapModels.LoadedSource(name, raw, file, Math.max(0, ref), src.getOrigin());
    }

    /** {@code src} as a source the adapter has only by reference (a {@code sourceReference}); null for a file. */
    static DapModels.@Nullable LoadedSource referenceOf(@Nullable Source src, DapPaths paths) {
        if (src == null || src.getSourceReference() == null || src.getSourceReference() <= 0) {
            return null;
        }
        return loadedSource(src, paths);
    }

    /** {@code m} as a module; null when it has no id and no name. */
    static DapModels.@Nullable ModuleInfo moduleInfo(org.eclipse.lsp4j.debug.@Nullable Module m) {
        if (m == null) {
            return null;
        }
        Object id = m.getId() == null ? null : m.getId().get();
        String name = m.getName();
        if ((id == null || String.valueOf(id).isEmpty()) && (name == null || name.isEmpty())) {
            return null;
        }
        return new DapModels.ModuleInfo(
                id == null ? String.valueOf(name) : String.valueOf(id),
                name,
                m.getPath(),
                m.getVersion(),
                m.getSymbolStatus(),
                m.getIsUserCode(),
                m.getIsOptimized(),
                m.getAddressRange());
    }

    /** This session and, at the root, each live child: every one lists what its own debuggee loaded. */
    private List<DapClient> listingSessions() {
        List<DapClient> out = new ArrayList<>();
        out.add(this);
        if (root == null) {
            children.stream().filter(c -> !c.disposed).forEach(out::add);
        }
        return out;
    }

    /** Whether the adapter lists loaded sources: it offers the request, or has sent one as an event. */
    public boolean listsLoadedSources() {
        for (DapClient s : listingSessions()) {
            Capabilities caps = s.capabilities;
            if ((caps != null && Boolean.TRUE.equals(caps.getSupportsLoadedSourcesRequest()))
                    || !s.sourcesSeen.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** Whether the adapter lists modules: it offers the request, or has sent one as an event (netcoredbg does). */
    public boolean listsModules() {
        for (DapClient s : listingSessions()) {
            Capabilities caps = s.capabilities;
            if ((caps != null && Boolean.TRUE.equals(caps.getSupportsModulesRequest())) || !s.modulesSeen.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Every source the debuggee has loaded, in every session of it (a js-debug program's workers too): what the
     * {@code loadedSources} request answers where the adapter offers it, and what its events said.
     */
    public CompletableFuture<List<DapModels.LoadedSource>> loadedSources() {
        List<DapClient> sessions = listingSessions();
        List<CompletableFuture<List<DapModels.LoadedSource>>> asked = new ArrayList<>();
        for (DapClient s : sessions) {
            asked.add(s.ownLoadedSources().exceptionally(e -> List.copyOf(s.sourcesSeenNow())));
        }
        return CompletableFuture.allOf(asked.toArray(CompletableFuture[]::new)).thenApply(v -> {
            Map<String, DapModels.LoadedSource> out = new LinkedHashMap<>();
            for (int i = 0; i < sessions.size(); i++) {
                for (DapModels.LoadedSource s : asked.get(i).join()) {
                    if (out.putIfAbsent(s.key(), s) == null && s.sourceReference() > 0) {
                        sourceOwners.put(s.sourceReference(), sessions.get(i));
                    }
                }
            }
            return List.copyOf(out.values());
        });
    }

    private List<DapModels.LoadedSource> sourcesSeenNow() {
        synchronized (sourcesSeen) {
            return List.copyOf(sourcesSeen.values());
        }
    }

    /** This session's loaded sources: the request's answer merged with the events. */
    private CompletableFuture<List<DapModels.LoadedSource>> ownLoadedSources() {
        List<DapModels.LoadedSource> seen = sourcesSeenNow();
        Capabilities caps = capabilities;
        IDebugProtocolServer s = server;
        if (s == null || caps == null || !Boolean.TRUE.equals(caps.getSupportsLoadedSourcesRequest())) {
            return CompletableFuture.completedFuture(seen);
        }
        return timed(s.loadedSources(new LoadedSourcesArguments())).thenApply(r -> {
            Map<String, DapModels.LoadedSource> out = new LinkedHashMap<>();
            if (r != null && r.getSources() != null) {
                for (Source src : r.getSources()) {
                    DapModels.LoadedSource one = loadedSource(src, paths);
                    if (one != null) {
                        out.putIfAbsent(one.key(), one);
                    }
                }
            }
            seen.forEach(one -> out.putIfAbsent(one.key(), one));
            return List.copyOf(out.values());
        });
    }

    /** Every module the debuggee has loaded, in every session of it: the {@code modules} request's and the events'. */
    public CompletableFuture<List<DapModels.ModuleInfo>> modules() {
        List<DapClient> sessions = listingSessions();
        List<CompletableFuture<List<DapModels.ModuleInfo>>> asked = new ArrayList<>();
        for (DapClient s : sessions) {
            asked.add(s.ownModules().exceptionally(e -> s.modulesSeenNow()));
        }
        return CompletableFuture.allOf(asked.toArray(CompletableFuture[]::new)).thenApply(v -> {
            Map<String, DapModels.ModuleInfo> out = new LinkedHashMap<>();
            for (CompletableFuture<List<DapModels.ModuleInfo>> one : asked) {
                one.join().forEach(m -> out.putIfAbsent(m.id(), m));
            }
            return List.copyOf(out.values());
        });
    }

    private List<DapModels.ModuleInfo> modulesSeenNow() {
        synchronized (modulesSeen) {
            return List.copyOf(modulesSeen.values());
        }
    }

    private CompletableFuture<List<DapModels.ModuleInfo>> ownModules() {
        List<DapModels.ModuleInfo> seen = modulesSeenNow();
        Capabilities caps = capabilities;
        IDebugProtocolServer s = server;
        if (s == null || caps == null || !Boolean.TRUE.equals(caps.getSupportsModulesRequest())) {
            return CompletableFuture.completedFuture(seen);
        }
        return timed(s.modules(new ModulesArguments())).thenApply(r -> {
            Map<String, DapModels.ModuleInfo> out = new LinkedHashMap<>();
            if (r != null && r.getModules() != null) {
                for (org.eclipse.lsp4j.debug.Module m : r.getModules()) {
                    DapModels.ModuleInfo one = moduleInfo(m);
                    if (one != null) {
                        out.putIfAbsent(one.id(), one);
                    }
                }
            }
            seen.forEach(one -> out.putIfAbsent(one.id(), one));
            return List.copyOf(out.values());
        });
    }

    /** The text of {@code source}, which is not a file: the adapter's {@code source} answer, from the session that listed it. */
    public CompletableFuture<String> sourceContent(DapModels.LoadedSource source) {
        DapClient owner = sourceOwners.get(source.sourceReference());
        DapClient session = owner != null && !owner.disposed ? owner : target();
        IDebugProtocolServer s = session.server;
        if (s == null || source.sourceReference() <= 0) {
            return CompletableFuture.failedFuture(new IllegalStateException("no source to ask for"));
        }
        Source src = new Source();
        src.setSourceReference(source.sourceReference());
        if (!source.adapterPath().isEmpty()) {
            src.setPath(source.adapterPath());
        }
        SourceArguments a = new SourceArguments();
        a.setSource(src);
        a.setSourceReference(source.sourceReference());
        return timed(s.source(a)).thenApply(r -> r == null || r.getContent() == null ? "" : r.getContent());
    }

    /** What the client shows is out of date: the view of those areas is asked for again (DAP 1.51). */
    @Override
    public void invalidated(org.eclipse.lsp4j.debug.InvalidatedEventArguments args) {
        if (disposed || args == null) {
            return;
        }
        host.onInvalidated(invalidatedAreas(args.getAreas()), args.getThreadId());
    }

    /** The areas an {@code invalidated} event names; none named is all of them. Pure. */
    static java.util.Set<String> invalidatedAreas(String @Nullable [] areas) {
        if (areas == null || areas.length == 0) {
            return java.util.Set.of("all");
        }
        java.util.Set<String> out = new java.util.LinkedHashSet<>(List.of(areas));
        return java.util.Set.copyOf(out);
    }

    @Override
    public void progressStart(org.eclipse.lsp4j.debug.ProgressStartEventArguments args) {
        if (!disposed && args != null && args.getProgressId() != null) {
            host.onProgress(
                    args.getProgressId(), args.getTitle(), args.getMessage(), percent(args.getPercentage()), false);
        }
    }

    @Override
    public void progressUpdate(org.eclipse.lsp4j.debug.ProgressUpdateEventArguments args) {
        if (!disposed && args != null && args.getProgressId() != null) {
            host.onProgress(args.getProgressId(), null, args.getMessage(), percent(args.getPercentage()), false);
        }
    }

    @Override
    public void progressEnd(org.eclipse.lsp4j.debug.ProgressEndEventArguments args) {
        if (!disposed && args != null && args.getProgressId() != null) {
            host.onProgress(args.getProgressId(), null, args.getMessage(), null, true);
        }
    }

    private static @Nullable Integer percent(@Nullable Double p) {
        return p == null ? null : (int) Math.max(0, Math.min(100, Math.round(p)));
    }

    /** Memory changed (DAP 1.49, after a {@code setVariable} or an evaluation wrote it): a Memory view over it reads again. */
    @Override
    public void memory(org.eclipse.lsp4j.debug.MemoryEventArguments args) {
        if (!disposed && args != null && args.getMemoryReference() != null) {
            host.onMemoryChanged(
                    args.getMemoryReference(),
                    args.getOffset(),
                    Math.max(0, args.getCount())); // offset may be negative
        }
    }

    /** A thread started or exited: the Threads view lists them again. */
    @Override
    public void thread(ThreadEventArguments args) {
        rememberProgram(false); // a thread started: the program the adapter runs is up
        if (!disposed) {
            host.onThreadsChanged();
        }
    }

    /**
     * The adapter changed its mind about a breakpoint after answering {@code setBreakpoints} — how java-debug
     * reports that a breakpoint was bound once its class loaded. The event names the breakpoint by id only.
     */
    @Override
    public void breakpoint(BreakpointEventArguments args) {
        Breakpoint b = args == null ? null : args.getBreakpoint();
        if (b == null || disposed || BreakpointEventArgumentsReason.REMOVED.equals(args.getReason())) {
            return;
        }
        BreakpointKey key = b.getId() == null ? null : breakpointIds.get(b.getId());
        if (key == null) {
            Path file = sourcePath(b.getSource(), paths);
            if (file == null || b.getLine() == null || b.getLine() < 1) {
                return; // nothing says which of the breakpoints this is
            }
            key = new BreakpointKey(file, b.getLine() - 1);
        }
        host.onBreakpointStatus(key.file(), List.of(status(key.line(), b)), false);
    }

    /** The body of java-debug's {@code usernotification} event (not part of the protocol). */
    public static final class UserNotification {
        @Nullable
        String notificationType;

        @Nullable
        String message;
    }

    /** java-debug's way of saying a breakpoint condition or a logpoint message failed to evaluate. */
    @JsonNotification("usernotification")
    public void userNotification(UserNotification args) {
        if (args != null && args.message != null && !args.message.isBlank() && !disposed) {
            host.onNotice(args.message.strip(), "ERROR".equalsIgnoreCase(args.notificationType));
        }
    }

    /** The body of java-debug's {@code processid} event (not part of the protocol). */
    public static final class ProcessIdNotification {
        long processId;
        long shellProcessId;
    }

    /**
     * java-debug's word on which process it launched: the debuggee it started inside jdtls. Without it a
     * session whose adapter died (jdtls crashed) could not end that program, which then ran on with nothing
     * left to stop it.
     */
    @Override
    public void process(org.eclipse.lsp4j.debug.ProcessEventArguments args) {
        rememberProgram(true); // the adapter says it started (or attached to) the program
    }

    /** When {@link #rememberProgram} last looked, so a burst of events walks the process table once. */
    private volatile long rememberedAtNanos;

    /**
     * Notes the processes this session's adapter has started (its program, and theirs), so that ending the adapter
     * ends them even once it has died ({@link ProcessRegistry#rememberDescendants}): a program a dead adapter had
     * launched ran on, holding its port (LSP/DAP review 2026-12-06, M2). {@code always}: the answer to launch or a
     * {@code process} event, each once a session; otherwise (a stop, a thread starting) at most once a second. The
     * walk runs off this thread.
     */
    private void rememberProgram(boolean always) {
        DapClient owner = root == null ? this : root;
        Process adapter = owner.adapterProcess;
        if (adapter == null || disposed) {
            return;
        }
        long now = System.nanoTime();
        if (!always && now - owner.rememberedAtNanos < TimeUnit.SECONDS.toNanos(1)) {
            return;
        }
        owner.rememberedAtNanos = now;
        ProcessRegistry.rememberDescendants(adapter);
    }

    @JsonNotification("processid")
    public void processId(ProcessIdNotification args) {
        if (args != null && args.processId > 0 && !disposed) {
            host.onProcessId(args.processId);
        }
    }

    @Override
    public void continued(ContinuedEventArguments args) {
        // "allThreadsContinued" is optional on the event and means "only this thread" when it is missing.
        host.onContinued(args.getThreadId(), Boolean.TRUE.equals(args.getAllThreadsContinued()));
    }

    @Override
    public void output(OutputEventArguments args) {
        if ("telemetry".equals(args.getCategory())) {
            return; // the protocol's "send to telemetry instead of showing it to the user" — not console text
        }
        host.onOutput(args.getOutput(), args.getCategory(), outputDetail(args));
    }

    /**
     * The event's value, group and source line, or null. The value's fields are read from this session (a child's
     * own output names a reference of the child's), not from the one that last stopped.
     */
    private DapModels.@Nullable OutputDetail outputDetail(OutputEventArguments args) {
        DapModels.OutputGroup group = args.getGroup() == null
                ? null
                : switch (args.getGroup()) {
                    case START -> DapModels.OutputGroup.START;
                    case START_COLLAPSED -> DapModels.OutputGroup.START_COLLAPSED;
                    case END -> DapModels.OutputGroup.END;
                };
        Path source = args.getSource() == null ? null : sourcePath(args.getSource(), paths);
        return DapModels.OutputDetail.of(args.getVariablesReference(), group, source, args.getLine(), ownVariables);
    }

    /** This session's {@code variables}, for the values its output events name (one object, not one per event). */
    private final DapModels.VariablesSource ownVariables = ref -> variables(ref);

    /** How long a root session that has terminated waits for its children to deliver their final events. */
    private static final long CHILD_DRAIN_MILLIS = 1_000;

    @Override
    public void terminated(TerminatedEventArguments args) {
        endWith(SessionEnd.Reason.TERMINATED, null);
    }

    /**
     * Records that this session ended for {@code reason} ({@link SessionEnd}: the first end recorded wins, a later one
     * changes nothing) and tells the host — at once, except for a root that terminated while it has children. The
     * debuggee's last output and its own {@code terminated} travel on a child's connection, and nothing orders the
     * sockets: telling the end then would dispose the child with that output still unread (measured against js-debug:
     * the root's event overtakes the child's). Its end is told when the last child ends ({@link #childEnded}), or after
     * {@link #CHILD_DRAIN_MILLIS} for a child that never says so. Recorded at once all the same: the connection closing
     * within that wait used to read as the adapter lost (LSP/DAP review 2026-12-06, D8).
     */
    private void endWith(SessionEnd.Reason reason, @Nullable Throwable error) {
        releaseAwaitedStop();
        if (!end.record(reason, error)) {
            return;
        }
        if (reason == SessionEnd.Reason.TERMINATED && root == null && !children.isEmpty()) {
            CompletableFuture.delayedExecutor(CHILD_DRAIN_MILLIS, TimeUnit.MILLISECONDS)
                    .execute(this::tellEnd);
            return;
        }
        tellEnd();
    }

    /** Tells the host how this session ended, once, unless it is disposed (Stop: nothing more is reported). */
    private void tellEnd() {
        if (disposed) {
            return;
        }
        SessionEnd.Outcome outcome = end.claimDelivery();
        if (outcome != null) {
            host.onEnded(outcome.reason(), outcome.error());
        }
    }

    /** Whether this session's adapter said its program exited (an {@code exited} event). */
    private volatile boolean programExited;

    @Override
    public void exited(ExitedEventArguments args) {
        // The debuggee process exited; the session ends on the following `terminated` event. The code is what
        // the console reports — a Python program's sys.exit(3) used to end without a word.
        programExited = true;
        if (args != null && !disposed) {
            host.onExited(args.getExitCode());
        }
    }

    /**
     * The adapter asks the client to start the debuggee (see {@link #setRunsDebuggee}). A session that did
     * not offer this — and a request naming no command — gets lsp4j's default answer, an error, as before.
     */
    @Override
    public CompletableFuture<RunInTerminalResponse> runInTerminal(RunInTerminalRequestArguments args) {
        String[] argv = args == null ? null : args.getArgs();
        if (!runsDebuggee || disposed || root != null || argv == null || argv.length == 0) {
            return IDebugProtocolClient.super.runInTerminal(args);
        }
        // A plain HashMap: the adapter may send a null value, which unsets the variable.
        Map<String, String> env = new HashMap<>();
        if (args.getEnv() != null) {
            env.putAll(args.getEnv());
        }
        return host.onRunInTerminal(args.getCwd(), List.of(argv), env).handle((pid, error) -> {
            if (error != null) {
                // Answered with the reason, which the adapter puts in its launch failure; a bare exception
                // would reach it as "Internal error.".
                Throwable cause =
                        error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
                String reason = cause.getMessage() == null ? cause.toString() : cause.getMessage();
                throw new ResponseErrorException(new ResponseError(ResponseErrorCode.RequestFailed, reason, null));
            }
            RunInTerminalResponse response = new RunInTerminalResponse();
            response.setProcessId(pid == null || pid <= 0 || pid > Integer.MAX_VALUE ? null : pid.intValue());
            return response;
        });
    }

    /**
     * The adapter asks for a child session (see the class doc). lsp4j's default throws
     * {@code UnsupportedOperationException}, which is why JavaScript debugging never attached: the request
     * failed, js-debug kept waiting for a connection that never came, and the session sat in RUNNING with
     * no debuggee behind it. A child may itself ask for children (a debuggee's subprocesses); they all join
     * the root.
     */
    @Override
    public CompletableFuture<Void> startDebugging(StartDebuggingRequestArguments args) {
        Function<Map<String, Object>, CompletableFuture<Void>> own = childSessions;
        if (root == null && own != null && args != null) {
            // A session of its own for the child (debugpy's subprocesses): the window starts it.
            Map<String, Object> configuration = new LinkedHashMap<>();
            if (args.getConfiguration() != null) {
                configuration.putAll(args.getConfiguration());
            }
            configuration.put(
                    "request", args.getRequest() == StartDebuggingRequestArgumentsType.LAUNCH ? "launch" : "attach");
            return own.apply(configuration);
        }
        DapClient owner = root == null ? this : root;
        return owner.startChild(args);
    }

    /**
     * Hands each child session the adapter asks for ({@code startDebugging}) to {@code handler}, which starts it as a
     * session of its own, instead of this client opening it as a child of its own; null: as before. Set before
     * connecting: it decides whether a stdio connection declares {@code supportsStartDebuggingRequest}.
     */
    private volatile java.util.function.@Nullable Function<Map<String, Object>, CompletableFuture<Void>> childSessions;

    public void setChildSessions(
            java.util.function.@Nullable Function<Map<String, Object>, CompletableFuture<Void>> handler) {
        this.childSessions = handler;
    }

    private CompletableFuture<Void> startChild(StartDebuggingRequestArguments args) {
        int adapterPort = port;
        if (disposed || adapterPort < 0 || args == null) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("this debug adapter transport cannot start a child session"));
        }
        boolean attach = args.getRequest() == StartDebuggingRequestArgumentsType.ATTACH;
        Map<String, Object> configuration = new LinkedHashMap<>();
        if (args.getConfiguration() != null) {
            configuration.putAll(args.getConfiguration());
        }
        CompletableFuture<Void> started = new CompletableFuture<>();
        try {
            // Off the reader thread: connecting blocks, and the child's replies arrive on its own reader.
            executor.execute(() -> connectChild(adapterPort, attach, configuration, started));
        } catch (RuntimeException rejected) {
            started.completeExceptionally(rejected); // disposed between the check and the submit
        }
        return started;
    }

    private void connectChild(
            int adapterPort, boolean attach, Map<String, Object> configuration, CompletableFuture<Void> started) {
        DapClient child = new DapClient(this);
        synchronized (configurationLock) {
            // With the copy, under the lock that a breakpoint or filter change takes: a change made now either is in
            // the copy or finds the child in the list, never neither.
            child.initialBreakpoints = initialBreakpoints;
            child.exceptionFilters = exceptionFilters;
            child.extraExceptionFilters = extraExceptionFilters;
            child.extraExceptionTypes = extraExceptionTypes;
            child.memberBreakpoints = memberBreakpoints;
            child.terminateOnDisconnect = terminateOnDisconnect; // js-debug's program runs in the child sessions
            children.add(child);
            if (mainChild == null) {
                mainChild = child; // the first the adapter asked for: the program's, however many come and go
            }
        }
        if (disposed) { // the session ended while this was queued
            children.remove(child);
            child.dispose();
            started.completeExceptionally(new CancellationException("disposed"));
            return;
        }
        child.connect(adapterPort, adapterId).whenComplete((caps, error) -> {
            if (error != null) {
                synchronized (configurationLock) {
                    if (mainChild == child) {
                        mainChild = null; // never connected: the program's child is the next that does
                    }
                }
                started.completeExceptionally(error);
                if (child.disposed || disposed) {
                    children.remove(child);
                    child.disposeInBackground();
                    return;
                }
                // Said, and ended like any child: the last one gone ends the session. It sat in RUNNING with
                // nothing to debug and nothing said (LSP/DAP review 2026-12-06, M12).
                host.onError(Messages.tr("debug.error.targetFailed", DapErrors.userText(error.getMessage())));
                child.endWith(SessionEnd.Reason.CHILD_FAILED, error); // childEnded, which disposes it in the background
                return;
            }
            // The adapter binds this connection to the pending target named in the configuration it sent.
            // Its `initialized` event (handled by the child) then installs breakpoints + configurationDone.
            CompletableFuture<Void> begun = attach ? child.attach(configuration) : child.launch(configuration);
            begun.whenComplete((v, launchError) -> {
                if (launchError == null || child.disposed) {
                    return;
                }
                if (isTimeout(launchError)) {
                    // Some adapters answer launch/attach late or only once the target ends. The session is
                    // judged by its events, not by this reply, so a missing answer must not tear it down.
                    LOG.log(Level.FINE, "child debug session did not answer launch/attach", launchError);
                    return;
                }
                host.onError(
                        Messages.tr("debug.error.targetFailed", DapErrors.userText(launchError.getMessage())),
                        DapErrors.detail(launchError));
                child.endWith(SessionEnd.Reason.CHILD_FAILED, launchError);
            });
            started.complete(null);
        });
    }

    private static boolean isTimeout(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof TimeoutException) {
                return true;
            }
        }
        return false;
    }

    /** The {@link Host} a child reports to: its events become this (root) session's events. */
    private Host childHost(DapClient child) {
        return new Host() {
            @Override
            public void onStopped(int threadId, String reason) {
                onStopped(threadId, reason, false);
            }

            @Override
            public void onStopped(int threadId, String reason, boolean allThreadsStopped) {
                focus = child; // inspection and stepping now address the session that stopped
                // A child's "all threads" are its own: beside other live children, the program's are not all stopped
                // (the Threads view showed the others' running threads as paused).
                host.onStopped(uiThreadId(child, threadId), reason, allThreadsStopped && isOnlyChild(child));
            }

            @Override
            public void onContinued() {
                DapClient f = focus;
                if (f == null || f == child) {
                    host.onContinued();
                }
            }

            @Override
            public void onContinued(int threadId, boolean allThreadsContinued) {
                for (int resumed : continuedThreads(child, threadId, allThreadsContinued)) {
                    host.onContinued(resumed, false);
                }
                if (allThreadsContinued && isOnlyChild(child)) {
                    host.onContinued(uiThreadId(child, threadId), true); // the child's threads are all the session has
                }
            }

            @Override
            public void onExited(int exitCode) {
                if (isMainChild(child)) { // a worker's or subprocess's exit is not the program's
                    host.onExited(exitCode);
                }
            }

            @Override
            public void onProcessId(long pid) {
                if (isMainChild(child)) {
                    host.onProcessId(pid);
                }
            }

            @Override
            public void onOutput(String text, String category) {
                host.onOutput(text, category);
            }

            @Override
            public void onOutput(String text, String category, DapModels.@Nullable OutputDetail detail) {
                host.onOutput(text, category, detail);
            }

            @Override
            public void onTerminated() {
                childEnded(child, SessionEnd.Reason.TERMINATED, null);
            }

            @Override
            public void onEnded(SessionEnd.Reason reason, @Nullable Throwable error) {
                childEnded(child, reason, error);
            }

            @Override
            public void onError(String message) {
                host.onError(message);
            }

            @Override
            public void onError(String message, DapErrors.Detail detail) {
                host.onError(message, detail);
            }

            @Override
            public void onTransportClosed(@Nullable Throwable error) {
                childEnded(child, SessionEnd.Reason.LOST, error);
            }

            @Override
            public void onBreakpointStatus(Path file, List<DapModels.BreakpointStatus> statuses, boolean whole) {
                host.onBreakpointStatus(file, statuses, whole);
            }

            @Override
            public void onNotice(String message, boolean error) {
                host.onNotice(message, error);
            }

            @Override
            public void onThreadsChanged() {
                host.onThreadsChanged();
            }

            @Override
            public Map<String, String> exceptionFilterConditions() {
                return host.exceptionFilterConditions(); // a child session's filters are the root's choice
            }

            @Override
            public void onInvalidated(java.util.Set<String> areas, @Nullable Integer threadId) {
                host.onInvalidated(areas, threadId == null ? null : uiThreadId(child, threadId));
            }

            @Override
            public void onMemoryChanged(String memoryReference, long offset, long count) {
                host.onMemoryChanged(memoryReference, offset, count);
            }

            @Override
            public void onProgress(
                    String id,
                    @Nullable String title,
                    @Nullable String message,
                    @Nullable Integer percent,
                    boolean ended) {
                host.onProgress(id, title, message, percent, ended);
            }
        };
    }

    /**
     * The threads a child's {@code continued} event resumed, each to be reported on its own: {@code threadId}, and for
     * {@code allThreadsContinued} every thread the child owns — "all" is that session's threads, while another
     * child's may still be stopped. Empty when the child is the only one, whose "all" is the whole session's.
     */
    private List<Integer> continuedThreads(DapClient child, int threadId, boolean allThreadsContinued) {
        int id = uiThreadId(child, threadId);
        if (!allThreadsContinued) {
            return List.of(id);
        }
        if (isOnlyChild(child)) {
            return List.of();
        }
        Set<Integer> resumed = new LinkedHashSet<>();
        resumed.add(id);
        resumed.addAll(uiThreadIdsOf(child));
        return List.copyOf(resumed);
    }

    /** Whether {@code child} is the only live child session. */
    private boolean isOnlyChild(DapClient child) {
        return children.size() <= 1 && (children.isEmpty() || children.contains(child));
    }

    /** Whether {@code child} debugs the program the session launched: the first child the adapter asked for. */
    private boolean isMainChild(DapClient child) {
        DapClient main = mainChild;
        return main == null || main == child;
    }

    /**
     * The first child session the adapter asked for, kept after it ends: before, the first child still listed was
     * taken, so once the program's own child had ended a worker's exit code was reported as the program's.
     */
    private volatile @Nullable DapClient mainChild;

    /**
     * A child session ended. The others keep running; when it was the last one the debuggee is gone, so the
     * whole session ends — the root session has nothing left to debug.
     */
    private void childEnded(DapClient child, SessionEnd.Reason reason, @Nullable Throwable error) {
        if (!children.remove(child)) {
            return; // already handled (the child's own SessionEnd tells it once; a dispose ends it quietly)
        }
        forgetThreadsOf(child);
        boolean wasFocus = focus == child;
        if (wasFocus) {
            focus = null;
        }
        try {
            if (disposed) {
                return;
            }
            if (children.isEmpty()) {
                if (end.ended()) {
                    tellEnd(); // this root terminated and was waiting for its children's last output (D8)
                } else {
                    // The last child's end is the session's: a child whose connection crashed is the adapter lost,
                    // with its stderr, not a normal end (LSP/DAP review 2026-12-06, D9).
                    endWith(reason, error);
                }
            } else {
                if (reason == SessionEnd.Reason.LOST) {
                    LOG.log(Level.WARNING, "a child debug session's connection closed without its terminated", error);
                }
                if (wasFocus) {
                    host.onContinued(); // the stop being shown belonged to the session that just ended
                }
            }
        } finally {
            // In the background, and after the host is told: this runs on the child's own reader thread, which a
            // synchronous dispose would hold for the whole disconnect wait and then interrupt (shutting the child's
            // executor down) — the host waits on it a moment for the adapter's last stderr of a lost session.
            child.disposeInBackground();
        }
    }

    // --- Requests (raw futures; DapManager marshals to FX + maps to neutral records) -------------

    /**
     * (Re)sends the breakpoints for a single file while the session runs. Before the adapter's
     * {@code initialized} event has installed the configuration the set is only remembered, because
     * {@link #initialized} sends it: java-debug refuses a {@code setBreakpoints} that arrives while it is still
     * starting the program ("Empty debug session."), and the breakpoint was then shown as rejected.
     */
    public CompletableFuture<Void> sendSetBreakpoints(DapModels.FileBreakpoints fb) {
        synchronized (configurationLock) {
            if (fb != null) {
                rememberBreakpoints(fb); // a child session started later, and initialized(), begin with this set
                if (root == null) {
                    for (DapClient child : children) { // under the lock: see connectChild
                        child.sendSetBreakpoints(fb); // each session holds its own breakpoints
                    }
                }
            }
            if (!configured) {
                return CompletableFuture.completedFuture(null);
            }
            return setBreakpointsNow(fb); // only queues the request: holding the lock here never waits on I/O
        }
    }

    /** Orders a live breakpoint change after the set {@link #initialized} installs (see there). */
    private final Object configurationLock = new Object();

    /** Sends {@code setBreakpoints} for {@code fb}'s file and reports the adapter's answer. */
    private CompletableFuture<Void> setBreakpointsNow(DapModels.FileBreakpoints fb) {
        if (server == null || fb == null || fb.file() == null || !paths.owns(fb.file())) {
            // A file on another machine: its name means nothing to this adapter (or names a different file).
            return CompletableFuture.completedFuture(null);
        }
        Source source = new Source();
        source.setName(fb.file().getFileName().toString());
        source.setPath(paths.toAdapter(fb.file()));
        SetBreakpointsArguments a = new SetBreakpointsArguments();
        a.setSource(source);
        a.setBreakpoints(sourceBreakpoints(fb.breakpoints()));
        a.setSourceModified(false);
        List<DapModels.LineBreakpoint> sent = List.copyOf(fb.breakpoints());
        unansweredBreakpoints.incrementAndGet();
        CompletableFuture<Void> answered = timed(server.setBreakpoints(a))
                .whenComplete((r, e) -> {
                    unansweredBreakpoints.decrementAndGet();
                    reportBreakpoints(fb.file(), sent, r, e);
                })
                .thenApply(r -> null);
        noteBreakpointsSent(answered);
        return answered;
    }

    /** Completes, never exceptionally, when the breakpoint changes sent so far are answered (or timed out). */
    private volatile CompletableFuture<Void> breakpointsAnswered = CompletableFuture.completedFuture(null);

    /** Orders changes to {@link #breakpointsAnswered}. */
    private final Object breakpointsAnsweredLock = new Object();

    /** How long a request that lets the program run waits for the breakpoint changes sent before it. */
    static final Duration BREAKPOINTS_BEFORE_RUN_WAIT = Duration.ofSeconds(2);

    private void noteBreakpointsSent(CompletableFuture<?> answer) {
        CompletableFuture<Void> settled = answer.handle((r, e) -> null);
        synchronized (breakpointsAnsweredLock) {
            breakpointsAnswered =
                    breakpointsAnswered.isDone() ? settled : CompletableFuture.allOf(breakpointsAnswered, settled);
        }
    }

    /**
     * Sends {@code request}, which lets the program run on, once the breakpoint changes sent before it are in place: at
     * once when none is unanswered, else after their answers, or {@link #BREAKPOINTS_BEFORE_RUN_WAIT} for an adapter
     * that gives none. An adapter may work on both at the same time: js-debug, given a cleared breakpoint and then
     * Continue, tells V8 to resume first and to remove the breakpoint second. V8 15.6 (Electron 45) ends the whole
     * program (SIGTRAP, exit code 133) when that removal reaches a function just resumed from a breakpoint on its
     * {@code return}; and in any language, the program could run past a breakpoint just added.
     */
    private <T> CompletableFuture<T> afterBreakpoints(Supplier<CompletableFuture<T>> request) {
        CompletableFuture<Void> pending = breakpointsAnswered;
        if (pending.isDone()) {
            return letRun(request);
        }
        return pending.copy()
                .completeOnTimeout(null, BREAKPOINTS_BEFORE_RUN_WAIT.toMillis(), TimeUnit.MILLISECONDS)
                .thenCompose(v -> letRun(request));
    }

    /**
     * TEST SEAM — {@code setBreakpoints} requests not answered yet, in this session and its child sessions: what a
     * test waits on before resuming, so the program runs with the breakpoints it was just given (QUAL-07).
     */
    public int unansweredBreakpointsForTest() {
        int n = unansweredBreakpoints.get();
        for (DapClient child : children) {
            n += child.unansweredBreakpointsForTest();
        }
        return n;
    }

    /**
     * Sets the breakpoints of {@code source}, code the debugger has only by reference, in the session that listed it:
     * DAP's {@code setBreakpoints} naming the {@code sourceReference}. They hold for this session only (a reference
     * means nothing to the next). The answer is one status per line; a refused request is an empty list.
     */
    public CompletableFuture<List<DapModels.BreakpointStatus>> setReferenceBreakpoints(
            DapModels.LoadedSource source, List<DapModels.LineBreakpoint> lines) {
        DapClient owner = sourceOwners.get(source.sourceReference());
        DapClient session = owner != null && !owner.disposed ? owner : target();
        IDebugProtocolServer s = session.server;
        if (s == null || source.sourceReference() <= 0) {
            return CompletableFuture.completedFuture(List.of());
        }
        Source src = new Source();
        src.setName(source.name());
        src.setSourceReference(source.sourceReference());
        if (!source.adapterPath().isEmpty()) {
            src.setPath(source.adapterPath());
        }
        SetBreakpointsArguments a = new SetBreakpointsArguments();
        a.setSource(src);
        a.setBreakpoints(sourceBreakpoints(lines));
        a.setSourceModified(false);
        List<DapModels.LineBreakpoint> sent = List.copyOf(lines);
        CompletableFuture<SetBreakpointsResponse> answer = timed(s.setBreakpoints(a));
        session.noteBreakpointsSent(answer);
        return answer.handle((r, e) -> {
            List<DapModels.BreakpointStatus> statuses = new ArrayList<>();
            if (e != null) {
                String message = adapterMessage(e);
                for (DapModels.LineBreakpoint lb : sent) {
                    statuses.add(new DapModels.BreakpointStatus(
                            lb.line(), false, message != null, message == null ? "" : message, -1));
                }
                return perLine(statuses);
            }
            Breakpoint[] answered = r == null ? null : r.getBreakpoints();
            for (int i = 0; answered != null && i < answered.length && i < sent.size(); i++) {
                if (answered[i] != null) {
                    statuses.add(status(sent.get(i).line(), answered[i]));
                }
            }
            return perLine(statuses);
        });
    }

    /** {@code lines} as the adapter takes them (1-based lines; a column, condition, log message, hit count when set). */
    private static SourceBreakpoint[] sourceBreakpoints(List<DapModels.LineBreakpoint> lines) {
        List<SourceBreakpoint> sbs = new ArrayList<>();
        for (DapModels.LineBreakpoint lb : lines) {
            SourceBreakpoint sb = new SourceBreakpoint();
            sb.setLine(lb.line() + 1); // DAP is 1-based; our model is 0-based
            if (lb.column() > 0) {
                sb.setColumn(lb.column()); // a lambda breakpoint: the lambda starting at this column
            }
            if (lb.condition() != null && !lb.condition().isBlank()) {
                sb.setCondition(lb.condition());
            }
            // A filtered breakpoint stops at every hit: Editora checks its filters, then counts it and logs its
            // message.
            boolean filtered = !lb.filters().none();
            if (lb.logMessage() != null
                    && !lb.logMessage().isBlank()
                    && !LogpointTokens.uses(lb.logMessage())
                    && !filtered) {
                // A message with $FUNCTION, $CALLSTACK…: no adapter knows those, so it stops and Editora logs it.
                sb.setLogMessage(lb.logMessage());
            }
            if (lb.hitCondition() != null && !lb.hitCondition().isBlank() && !filtered) {
                sb.setHitCondition(lb.hitCondition());
            }
            sbs.add(sb);
        }
        return sbs.toArray(new SourceBreakpoint[0]);
    }

    /** Which breakpoint an adapter-assigned id stands for: {@code breakpoint} events carry only the id. */
    private record BreakpointKey(Path file, int line) {}

    private final Map<Integer, BreakpointKey> breakpointIds = new ConcurrentHashMap<>();

    /** The text of each thread's last stop event, when it had one. */
    private final Map<Integer, String> stopTexts = new ConcurrentHashMap<>();

    /** Passes a {@code setBreakpoints} answer on: the adapter answers in the order the breakpoints were sent. */
    private void reportBreakpoints(
            Path file, List<DapModels.LineBreakpoint> sent, SetBreakpointsResponse response, Throwable error) {
        if (disposed || (root == null && !children.isEmpty())) {
            // A session that only starts child sessions (js-debug's first connection) debugs nothing: its
            // "unbound" answers would overwrite what the session that owns the program said.
            return;
        }
        List<DapModels.BreakpointStatus> statuses = new ArrayList<>();
        if (error != null) {
            String message = adapterMessage(error);
            if (message == null) {
                return; // no answer (a timeout): nothing is known, which is not the same as rejected
            }
            for (DapModels.LineBreakpoint lb : sent) {
                statuses.add(new DapModels.BreakpointStatus(lb.line(), false, true, message, -1));
            }
        } else {
            breakpointIds.values().removeIf(key -> PathKeys.samePath(key.file(), file));
            Breakpoint[] answered = response == null ? null : response.getBreakpoints();
            for (int i = 0; answered != null && i < answered.length && i < sent.size(); i++) {
                Breakpoint b = answered[i];
                if (b == null) {
                    continue;
                }
                int line = sent.get(i).line();
                if (b.getId() != null && sent.get(i).column() <= 0) {
                    breakpointIds.put(b.getId(), new BreakpointKey(file, line));
                }
                statuses.add(status(line, b));
            }
        }
        host.onBreakpointStatus(file, perLine(statuses), true);
    }

    /**
     * Pure: one status per line, the line's lambda breakpoints folded into its own — bound only when every one is,
     * refused when any is (with that one's message), and at the line the line's own answer moved it to.
     */
    static List<DapModels.BreakpointStatus> perLine(List<DapModels.BreakpointStatus> statuses) {
        Map<Integer, DapModels.BreakpointStatus> byLine = new LinkedHashMap<>();
        for (DapModels.BreakpointStatus s : statuses) {
            byLine.merge(s.line(), s, (a, b) -> {
                boolean verified = a.verified() && b.verified();
                boolean failed = a.failed() || b.failed();
                String message = !a.verified() && !a.message().isEmpty() ? a.message() : b.message();
                if (verified) {
                    message = a.message().isEmpty() ? b.message() : a.message();
                }
                return new DapModels.BreakpointStatus(
                        a.line(), verified, failed, message, a.actualLine() >= 0 ? a.actualLine() : b.actualLine());
            });
        }
        return new ArrayList<>(byLine.values());
    }

    /** Pure: one adapter breakpoint as a {@link DapModels.BreakpointStatus} for the 0-based line asked for. */
    static DapModels.BreakpointStatus status(int requestedLine, Breakpoint b) {
        boolean verified = b.isVerified();
        boolean failed = !verified && b.getReason() == BreakpointNotVerifiedReason.FAILED;
        Integer line = b.getLine();
        return new DapModels.BreakpointStatus(
                requestedLine, verified, failed, b.getMessage(), line == null || line < 1 ? -1 : line - 1);
    }

    /** What the adapter said when it refused a request, or null when the failure is not an answer at all. */
    private static @Nullable String adapterMessage(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof ResponseErrorException refused) {
                String message = refused.getResponseError() == null
                        ? refused.getMessage()
                        : DapErrors.responseText(
                                refused.getResponseError().getMessage(),
                                refused.getResponseError().getData());
                return message == null || message.isBlank() ? null : message;
            }
        }
        return null;
    }

    /**
     * The exception {@code threadId} is stopped on, or null when the adapter cannot say. Asks
     * {@code exceptionInfo} where the adapter supports it; otherwise (and when that fails) falls back to the
     * text its stop event carried.
     */
    public CompletableFuture<DapModels.ExceptionInfo> exceptionInfo(int threadId) {
        DapClient session = target(threadId);
        if (session != this) {
            return session.exceptionInfo(childThreadId(threadId));
        }
        String stopText = stopTexts.get(threadId);
        DapModels.ExceptionInfo fromStop = stopText == null ? null : new DapModels.ExceptionInfo("", stopText);
        Capabilities caps = capabilities;
        if (server == null || caps == null || !Boolean.TRUE.equals(caps.getSupportsExceptionInfoRequest())) {
            return CompletableFuture.completedFuture(fromStop);
        }
        ExceptionInfoArguments a = new ExceptionInfoArguments();
        a.setThreadId(threadId);
        return timed(server.exceptionInfo(a))
                .thenApply(r -> {
                    DapModels.ExceptionInfo info = exceptionInfo(r);
                    return info == null ? fromStop : info;
                })
                .exceptionally(e -> fromStop);
    }

    /** Pure: the type and message of an {@code exceptionInfo} answer; null when it names neither. */
    static DapModels.@Nullable ExceptionInfo exceptionInfo(ExceptionInfoResponse r) {
        if (r == null) {
            return null;
        }
        ExceptionDetails d = r.getDetails();
        String type = d != null
                        && d.getFullTypeName() != null
                        && !d.getFullTypeName().isBlank()
                ? d.getFullTypeName()
                : d != null && d.getTypeName() != null && !d.getTypeName().isBlank()
                        ? d.getTypeName()
                        : r.getExceptionId();
        String message =
                d != null && d.getMessage() != null && !d.getMessage().isBlank() ? d.getMessage() : r.getDescription();
        DapModels.ExceptionInfo info = new DapModels.ExceptionInfo(
                type,
                message,
                r.getBreakMode() == null ? "" : breakModeName(r.getBreakMode()),
                d == null ? "" : d.getStackTrace(),
                d == null ? List.of() : causes(d.getInnerException(), 0));
        return info.isEmpty() ? null : info;
    }

    /** The protocol's name of an exception break mode ({@code userUnhandled}, not lsp4j's enum constant). */
    private static String breakModeName(ExceptionBreakMode mode) {
        return switch (mode) {
            case NEVER -> "never";
            case ALWAYS -> "always";
            case UNHANDLED -> "unhandled";
            case USER_UNHANDLED -> "userUnhandled";
        };
    }

    /** At most this many causes deep: a cycle or a long chain must not run on. */
    private static final int MAX_CAUSE_DEPTH = 8;

    /** An exception's inner exceptions ("Caused by"), each with its own, to {@link #MAX_CAUSE_DEPTH}. Pure. */
    private static List<DapModels.ExceptionInfo> causes(ExceptionDetails @Nullable [] inner, int depth) {
        if (inner == null || depth >= MAX_CAUSE_DEPTH) {
            return List.of();
        }
        List<DapModels.ExceptionInfo> out = new ArrayList<>();
        for (ExceptionDetails c : inner) {
            if (c == null) {
                continue;
            }
            String type = c.getFullTypeName() != null && !c.getFullTypeName().isBlank()
                    ? c.getFullTypeName()
                    : c.getTypeName();
            DapModels.ExceptionInfo cause = new DapModels.ExceptionInfo(
                    type, c.getMessage(), "", c.getStackTrace(), causes(c.getInnerException(), depth + 1));
            if (!cause.isEmpty()) {
                out.add(cause);
            }
        }
        return out;
    }

    /**
     * Replaces {@code fb}'s file in the set installed on a session's {@code initialized} event. A file with none left is
     * dropped from it: an adapter that has not been configured has none to clear, and an empty {@code setBreakpoints}
     * would be sent for every tab told while the session started (a configured session's change is sent at once).
     */
    private void rememberBreakpoints(DapModels.FileBreakpoints fb) {
        List<DapModels.FileBreakpoints> updated = new ArrayList<>();
        for (DapModels.FileBreakpoints existing : initialBreakpoints) {
            if (!PathKeys.samePath(existing.file(), fb.file())) {
                updated.add(existing);
            }
        }
        if (!fb.breakpoints().isEmpty()) {
            updated.add(fb);
        }
        initialBreakpoints = List.copyOf(updated);
    }

    public CompletableFuture<List<DapModels.ThreadInfo>> threads() {
        if (root == null && children.size() > 1) {
            return allChildThreads();
        }
        DapClient session = target();
        if (session != this) {
            return session.threads()
                    .thenApply(list -> list.stream()
                            .map(t -> new DapModels.ThreadInfo(uiThreadId(session, t.id()), t.name()))
                            .toList());
        }
        return timed(server().threads()).thenApply(r -> {
            List<DapModels.ThreadInfo> out = new ArrayList<>();
            if (r != null && r.getThreads() != null) {
                for (org.eclipse.lsp4j.debug.Thread t : r.getThreads()) {
                    out.add(new DapModels.ThreadInfo(t.getId(), t.getName()));
                }
            }
            return out;
        });
    }

    /** Every live child's threads, in the order the children started; each thread remembered with its owner. */
    private CompletableFuture<List<DapModels.ThreadInfo>> allChildThreads() {
        List<DapClient> live = children.stream().filter(c -> !c.disposed).toList();
        List<CompletableFuture<List<DapModels.ThreadInfo>>> asked = new ArrayList<>();
        for (DapClient child : live) {
            asked.add(child.threads().exceptionally(e -> List.of()));
        }
        return CompletableFuture.allOf(asked.toArray(CompletableFuture[]::new)).thenApply(v -> {
            List<DapModels.ThreadInfo> out = new ArrayList<>();
            Set<Integer> seen = new HashSet<>();
            for (int i = 0; i < live.size(); i++) {
                for (DapModels.ThreadInfo t : asked.get(i).join()) {
                    int id = uiThreadId(live.get(i), t.id()); // two children's thread 1 are two threads (D11)
                    if (seen.add(id)) {
                        out.add(new DapModels.ThreadInfo(id, t.name()));
                    }
                }
            }
            return out;
        });
    }

    public CompletableFuture<List<DapModels.StackFrameInfo>> stackTrace(int threadId) {
        return stackTrace(threadId, true);
    }

    /**
     * The call stack of {@code threadId}. {@code focusThread}: the user looks at that thread, so the session that owns
     * it becomes the one later requests go to; false for a stack asked for in bulk (Thread Dump, Parallel Stacks).
     */
    public CompletableFuture<List<DapModels.StackFrameInfo>> stackTrace(int threadId, boolean focusThread) {
        return stackPage(threadId, focusThread, 0, STACK_FRAME_LIMIT).thenApply(DapModels.StackPage::frames);
    }

    /**
     * Frames {@code startFrame…} of {@code threadId}'s stack, at most {@code levels} of them ({@link
     * #STACK_FRAME_LIMIT} in all). A stop asks for {@link #FIRST_FRAMES}, and the rest only when the user asks for
     * them.
     */
    public CompletableFuture<DapModels.StackPage> stackPage(
            int threadId, boolean focusThread, int startFrame, int levels) {
        DapClient session = focusThread ? target(threadId) : targetQuietly(threadId);
        if (session != this) {
            return session.stackPage(childThreadId(threadId), focusThread, startFrame, levels);
        }
        int asked = Math.max(1, Math.min(levels, STACK_FRAME_LIMIT - startFrame));
        StackTraceArguments a = new StackTraceArguments();
        a.setThreadId(threadId);
        // Always a window: java-debug reads startFrame/levels without advertising supportsDelayedStackTraceLoading
        // (so the guard never applied to Java), and per the protocol an adapter that does not page ignores them.
        a.setStartFrame(startFrame);
        a.setLevels(asked);
        return timed(server().stackTrace(a)).thenApply(r -> {
            List<DapModels.StackFrameInfo> out = new ArrayList<>();
            StackFrame[] sent = r == null || r.getStackFrames() == null ? new StackFrame[0] : r.getStackFrames();
            for (StackFrame f : sent) {
                if (out.size() == STACK_FRAME_LIMIT) {
                    break; // an adapter that sent everything anyway: the innermost frames are the ones that matter
                }
                DapModels.LoadedSource reference = referenceOf(f.getSource(), paths);
                if (reference != null) {
                    // The source request about it goes to the session whose frame it is (a js-debug worker's).
                    (root == null ? this : root).sourceOwners.put(reference.sourceReference(), this);
                }
                out.add(new DapModels.StackFrameInfo(
                        f.getId(),
                        f.getName(),
                        sourcePath(f.getSource(), paths),
                        f.getLine() - 1, // back to 0-based line
                        f.getColumn(),
                        sourceUri(f.getSource()),
                        frameHint(f),
                        f.getInstructionPointerReference(),
                        reference));
            }
            return page(startFrame, asked, sent.length, out, r == null ? null : r.getTotalFrames());
        });
    }

    /**
     * The page a reply made: {@code sent} frames for a request of {@code asked} from {@code start}, {@code out} of them
     * kept. An adapter that sent more than asked does not page: what it sent is all there is to have.
     */
    static DapModels.StackPage page(
            int start, int asked, int sent, List<DapModels.StackFrameInfo> out, @Nullable Integer totalFrames) {
        int had = start + out.size();
        if (sent > asked) {
            return new DapModels.StackPage(out, totalFrames == null ? had : totalFrames, false);
        }
        if (totalFrames != null && totalFrames > 0) {
            return new DapModels.StackPage(out, totalFrames, had < Math.min(totalFrames, STACK_FRAME_LIMIT));
        }
        // No total (or 0, which DAP lets an adapter send for "unknown"): a full page may have more below it.
        return new DapModels.StackPage(out, had, sent == asked && had < STACK_FRAME_LIMIT);
    }
    /** A frame's {@link DapModels.StackFrameInfo#hint} from the adapter's presentation hints. */
    static String frameHint(StackFrame f) {
        if (f.getPresentationHint() != null) {
            switch (f.getPresentationHint()) {
                case LABEL -> {
                    return DapModels.HINT_LABEL;
                }
                case SUBTLE -> {
                    return DapModels.HINT_SUBTLE;
                }
                default -> {}
            }
        }
        Source src = f.getSource();
        return src != null && src.getPresentationHint() == SourcePresentationHint.DEEMPHASIZE
                ? DapModels.HINT_SUBTLE
                : "";
    }

    /**
     * The most frames asked for per stop. Every stop and every step fetches the stack, and without a limit
     * an adapter sends — and the client decodes and maps — all of it: tens of thousands of frames in a
     * runaway recursion, on each Step Over. The frames that matter are the innermost ones.
     */
    static final int STACK_FRAME_LIMIT = 1000;

    /**
     * The frames a stop or a step asks for first. Most stops are looked at in their top few frames; a deep stack
     * (Spring, Reactor, a recursion) fetched whole on every Step Over cost the adapter, the wire and the client
     * hundreds of frames each time. The Call Stack lists the rest when asked (its "more frames" row).
     */
    public static final int FIRST_FRAMES = 50;

    /**
     * A frame's source as a local path, or {@code null} when it has none. Adapters put strings that are not
     * file paths into {@code Source.path} — {@code <node_internals>/…}, {@code jdt://contents/…}, {@code
     * <frozen importlib>} — and on Windows those are not even legal paths: one such frame used to fail the
     * whole {@code stackTrace} response, leaving every stop with an empty call stack.
     */
    static @Nullable Path sourcePath(Source source) {
        return sourcePath(source, DapPaths.LOCAL);
    }

    /**
     * The adapter's name for a frame's source when it is a URI rather than a file path — java-debug's
     * {@code jdt://contents/java.base/java.lang/String.class?…} for a JDK or library class — else null. Kept as
     * the adapter sent it: made into a {@link Path} it loses a slash and can no longer be asked for its text.
     */
    static @Nullable String sourceUri(Source source) {
        String path = source == null ? null : source.getPath();
        return path != null && path.startsWith("jdt://") ? path : null;
    }

    /** As {@link #sourcePath(Source)}, for an adapter that names files by {@code paths}. */
    static @Nullable Path sourcePath(Source source, DapPaths paths) {
        String raw = source == null ? null : source.getPath();
        if (raw == null || raw.isBlank()) {
            return null;
        }
        if (raw.startsWith("file:")) {
            // A file URI some adapters send where a path belongs: its path, decoded (C:/a%20b.c on Windows).
            try {
                return Path.of(java.net.URI.create(raw));
            } catch (IllegalArgumentException | java.nio.file.FileSystemNotFoundException e) {
                return null;
            }
        }
        Path p = paths.fromAdapter(raw);
        // A pseudo-path (<node_internals>/events.js, jdt://…, eval-1.js) is no file of this machine: as a relative
        // path it was looked up against Editora's own working folder.
        return p == null || (paths == DapPaths.LOCAL && !p.isAbsolute()) ? null : p;
    }

    public CompletableFuture<List<DapModels.ScopeInfo>> scopes(int frameId) {
        DapClient session = target();
        if (session != this) {
            return session.scopes(frameId);
        }
        ScopesArguments a = new ScopesArguments();
        a.setFrameId(frameId);
        return timed(server().scopes(a)).thenApply(r -> {
            List<DapModels.ScopeInfo> out = new ArrayList<>();
            if (r != null && r.getScopes() != null) {
                for (Scope s : r.getScopes()) {
                    out.add(new DapModels.ScopeInfo(s.getName(), s.getVariablesReference(), s.isExpensive()));
                }
            }
            return out;
        });
    }

    public CompletableFuture<List<DapModels.VariableInfo>> variables(int variablesReference) {
        return variables(variablesReference, null, 0, 0);
    }

    /**
     * One page of a container's children: {@code filter} is {@code "indexed"}, {@code "named"} or {@code null}
     * (both), and {@code count > 0} asks for {@code count} children from {@code start} — the DAP paging
     * contract, usable for a container whose {@code indexedVariables} / {@code namedVariables} the adapter
     * reported. {@code count <= 0} asks for everything, as {@link #variables(int)} does.
     */
    public CompletableFuture<List<DapModels.VariableInfo>> variables(
            int variablesReference, @Nullable String filter, int start, int count) {
        DapClient session = target();
        if (session != this) {
            return session.variables(variablesReference, filter, start, count);
        }
        VariablesArguments a = new VariablesArguments();
        a.setVariablesReference(variablesReference);
        if ("indexed".equals(filter)) {
            a.setFilter(VariablesArgumentsFilter.INDEXED);
        } else if ("named".equals(filter)) {
            a.setFilter(VariablesArgumentsFilter.NAMED);
        }
        if (count > 0) {
            a.setStart(Math.max(0, start));
            a.setCount(count);
        }
        a.setFormat(valueFormat());
        return timed(server().variables(a)).thenApply(r -> {
            List<DapModels.VariableInfo> out = new ArrayList<>();
            if (r != null && r.getVariables() != null) {
                for (Variable v : r.getVariables()) {
                    out.add(new DapModels.VariableInfo(
                            v.getName(),
                            v.getValue(),
                            v.getType(),
                            v.getVariablesReference(),
                            count(v.getNamedVariables()),
                            count(v.getIndexedVariables()),
                            v.getPresentationHint() != null
                                    && Boolean.TRUE.equals(
                                            v.getPresentationHint().getLazy()),
                            null,
                            v.getEvaluateName()));
                }
            }
            return out;
        });
    }

    /** Numbers in hexadecimal: every variables and evaluate request asks for {@code format.hex} (a child reads its root's). */
    private volatile boolean hexValues;

    /**
     * Shows integer values in hexadecimal from the next request on (DAP {@code ValueFormat.hex}; java-debug and debugpy
     * honour it, an adapter that does not simply ignores it).
     */
    public void setHexValues(boolean on) {
        hexValues = on;
    }

    private boolean hexValues() {
        DapClient r = root;
        return r != null ? r.hexValues : hexValues;
    }

    /** The {@code format} of a request: hexadecimal numbers when asked for, else none (the adapter's default). */
    private org.eclipse.lsp4j.debug.@Nullable ValueFormat valueFormat() {
        if (!hexValues()) {
            return null;
        }
        ValueFormat f = new ValueFormat();
        f.setHex(true);
        return f;
    }

    private static int count(Integer reported) {
        return reported == null ? 0 : Math.max(0, reported);
    }

    /** Evaluates {@code expression} in {@code frameId}'s context ({@code "repl"} or {@code "watch"}). */
    public CompletableFuture<String> evaluate(String expression, int frameId, String context) {
        DapClient session = target();
        if (session != this) {
            return session.evaluate(expression, frameId, context);
        }
        EvaluateArguments a = new EvaluateArguments();
        a.setExpression(expression);
        a.setFrameId(frameId);
        a.setContext(context);
        a.setFormat(valueFormat());
        return withTimeout(server().evaluate(a), evaluationWait).thenApply(r -> r == null ? null : r.getResult());
    }

    /** Like {@link #evaluate} but keeps the full response: result + expandable children reference + type
     *  (for watches that expand into the variables tree and the hover value popup). */
    public CompletableFuture<DapModels.EvalResult> evaluateFull(String expression, int frameId, String context) {
        DapClient session = target();
        if (session != this) {
            return session.evaluateFull(expression, frameId, context);
        }
        EvaluateArguments a = new EvaluateArguments();
        a.setExpression(expression);
        a.setFrameId(frameId);
        a.setContext(context);
        a.setFormat(valueFormat());
        return withTimeout(server().evaluate(a), evaluationWait)
                .thenApply(r -> r == null
                        ? null
                        : new DapModels.EvalResult(
                                r.getResult(),
                                r.getVariablesReference(),
                                r.getType(),
                                count(r.getNamedVariables()),
                                count(r.getIndexedVariables())));
    }

    /** Whether the adapter sets a variable ({@code setVariable}): asked before Set Value is sent. */
    public boolean supportsSetVariable() {
        Capabilities caps = target().capabilities;
        return caps != null && Boolean.TRUE.equals(caps.getSupportsSetVariable());
    }

    /** Whether the adapter assigns to an expression ({@code setExpression}: a watch's Set Value). */
    public boolean supportsSetExpression() {
        Capabilities caps = target().capabilities;
        return caps != null && Boolean.TRUE.equals(caps.getSupportsSetExpression());
    }

    /**
     * Assigns {@code value} to {@code expression} in frame {@code frameId} (none when negative): DAP's {@code
     * setExpression}. The answer is the value it has now.
     */
    public CompletableFuture<String> setExpression(String expression, String value, int frameId) {
        DapClient session = target();
        if (session != this) {
            return session.setExpression(expression, value, frameId);
        }
        SetExpressionArguments a = new SetExpressionArguments();
        a.setExpression(expression);
        a.setValue(value);
        if (frameId >= 0) {
            a.setFrameId(frameId);
        }
        return timed(server().setExpression(a))
                .thenApply(r -> r == null || r.getValue() == null ? value : r.getValue());
    }

    public CompletableFuture<String> setVariable(int variablesReference, String name, String value) {
        DapClient session = target();
        if (session != this) {
            return session.setVariable(variablesReference, name, value);
        }
        SetVariableArguments a = new SetVariableArguments();
        a.setVariablesReference(variablesReference);
        a.setName(name);
        a.setValue(value);
        return timed(server().setVariable(a)).thenApply(r -> r == null || r.getValue() == null ? value : r.getValue());
    }

    /**
     * Resumes {@code threadId}. The result says whether the adapter resumed <em>every</em> thread: per the
     * protocol a missing {@code allThreadsContinued} means it did, and only an explicit {@code false} means
     * other stopped threads are still stopped.
     */
    public CompletableFuture<Boolean> resume(int threadId) {
        DapClient session = target(threadId);
        if (session != this) {
            return session.resume(childThreadId(threadId));
        }
        ContinueArguments a = new ContinueArguments();
        a.setThreadId(threadId);
        return afterBreakpoints(() -> timed(server().continue_(a)))
                .thenApply(r -> r == null || !Boolean.FALSE.equals(r.getAllThreadsContinued()));
    }

    /** Pauses a running thread; the adapter answers with a {@code stopped(reason=pause)} event. */
    public void pause(int threadId) {
        DapClient session = target(threadId);
        if (session != this) {
            session.pause(childThreadId(threadId));
            return;
        }
        PauseArguments a = new PauseArguments();
        a.setThreadId(threadId);
        ignore(timed(server().pause(a)));
    }

    /** Whether the adapter can end one thread of the program ({@code supportsTerminateThreadsRequest}). */
    public boolean supportsTerminateThreads() {
        Capabilities caps = target().capabilities;
        return caps != null && Boolean.TRUE.equals(caps.getSupportsTerminateThreadsRequest());
    }

    /**
     * Ends thread {@code threadId} ({@code terminateThreads}); the adapter reports it with a {@code thread} event. The
     * future fails with the adapter's refusal.
     */
    public CompletableFuture<Void> terminateThread(int threadId) {
        DapClient session = target(threadId);
        if (session != this) {
            return session.terminateThread(childThreadId(threadId));
        }
        org.eclipse.lsp4j.debug.TerminateThreadsArguments a = new org.eclipse.lsp4j.debug.TerminateThreadsArguments();
        a.setThreadIds(new int[] {threadId});
        return timed(server().terminateThreads(a)).thenApply(v -> null);
    }

    /**
     * Suspends every thread of the program (java-debug's own {@code pauseAll}, what VS Code's Pause sends for Java);
     * the adapter reports the stop on {@code threadId} with {@code allThreadsStopped}. A plain {@code pause} names
     * one thread, and java-debug suspends only that one: the program's other threads ran on.
     */
    public void pauseAll(int threadId) {
        DapClient session = target(threadId);
        if (session != this) {
            session.pauseAll(childThreadId(threadId));
            return;
        }
        RemoteEndpoint ep = endpoint;
        if (ep == null || disposed) {
            pause(threadId);
            return;
        }
        ignore(timed(ep.request("pauseAll", Map.of("threadId", threadId))));
    }

    /**
     * Resumes every thread of the program (java-debug's {@code continueAll}). After {@link #pauseAll} a {@code
     * continue} naming one thread resumes only that one, and the others would stay suspended for good.
     */
    public CompletableFuture<Boolean> resumeAll(int threadId) {
        DapClient session = target(threadId);
        if (session != this) {
            return session.resumeAll(childThreadId(threadId));
        }
        RemoteEndpoint ep = endpoint;
        if (ep == null || disposed) {
            return resume(threadId);
        }
        return afterBreakpoints(() -> timed(ep.request("continueAll", Map.of("threadId", threadId))))
                .thenApply(r -> true);
    }

    /** Asks the adapter for the goto targets at {@code line} (0-based) of {@code file}; the first
     *  target's id feeds {@link #gotoTarget}. Empty when the line isn't a valid jump target. */
    public CompletableFuture<List<Integer>> gotoTargets(Path file, int line) {
        DapClient session = target();
        if (session != this) {
            return session.gotoTargets(file, line);
        }
        Source source = new Source();
        source.setName(file.getFileName().toString());
        source.setPath(paths.toAdapter(file));
        GotoTargetsArguments a = new GotoTargetsArguments();
        a.setSource(source);
        a.setLine(line + 1); // DAP is 1-based
        return timed(server().gotoTargets(a)).thenApply(r -> {
            List<Integer> ids = new ArrayList<>();
            if (r != null && r.getTargets() != null) {
                for (GotoTarget t : r.getTargets()) {
                    ids.add(t.getId());
                }
            }
            return ids;
        });
    }

    /** Moves the execution pointer of {@code threadId} to a target from {@link #gotoTargets} (Jump to
     *  Line); the adapter then emits {@code stopped(reason=goto)}, refreshing the UI like any stop. */
    public CompletableFuture<Void> gotoTarget(int threadId, int targetId) {
        DapClient session = target(threadId);
        if (session != this) {
            return session.gotoTarget(childThreadId(threadId), targetId);
        }
        GotoArguments a = new GotoArguments();
        a.setThreadId(threadId);
        a.setTargetId(targetId);
        return timed(server().goto_(a));
    }

    public CompletableFuture<Void> next(int threadId) {
        return next(threadId, false);
    }

    /** Step Over; {@code instruction}: one machine instruction, when the adapter steps that finely. */
    public CompletableFuture<Void> next(int threadId, boolean instruction) {
        DapClient session = target(threadId);
        if (session != this) {
            return session.next(childThreadId(threadId), instruction);
        }
        NextArguments a = new NextArguments();
        a.setThreadId(threadId);
        if (instruction && supportsInstructionStepping()) {
            a.setGranularity(SteppingGranularity.INSTRUCTION);
        }
        return afterBreakpoints(() -> timed(server().next(a)));
    }

    public CompletableFuture<Void> stepIn(int threadId) {
        return stepIn(threadId, false);
    }

    /** Step Into; {@code instruction}: one machine instruction, when the adapter steps that finely. */
    public CompletableFuture<Void> stepIn(int threadId, boolean instruction) {
        DapClient session = target(threadId);
        if (session != this) {
            return session.stepIn(childThreadId(threadId), instruction);
        }
        StepInArguments a = new StepInArguments();
        a.setThreadId(threadId);
        if (instruction && supportsInstructionStepping()) {
            a.setGranularity(SteppingGranularity.INSTRUCTION);
        }
        return afterBreakpoints(() -> timed(server().stepIn(a)));
    }

    /** Whether the adapter steps one machine instruction at a time when asked ({@code supportsSteppingGranularity}). */
    public boolean supportsInstructionStepping() {
        Capabilities caps = target().capabilities;
        return caps != null && Boolean.TRUE.equals(caps.getSupportsSteppingGranularity());
    }

    /** Whether the adapter disassembles ({@code supportsDisassembleRequest}: CodeLLDB, Delve). */
    public boolean supportsDisassemble() {
        Capabilities caps = target().capabilities;
        return caps != null && Boolean.TRUE.equals(caps.getSupportsDisassembleRequest());
    }

    /** Whether the adapter reads the program's memory ({@code supportsReadMemoryRequest}). */
    public boolean supportsReadMemory() {
        Capabilities caps = target().capabilities;
        return caps != null && Boolean.TRUE.equals(caps.getSupportsReadMemoryRequest());
    }

    /** Whether the adapter changes the program's memory ({@code supportsWriteMemoryRequest}: CodeLLDB, GDB, Delve). */
    public boolean supportsWriteMemory() {
        Capabilities caps = target().capabilities;
        return caps != null && Boolean.TRUE.equals(caps.getSupportsWriteMemoryRequest());
    }

    /**
     * Whether the adapter takes instruction breakpoints ({@code supportsInstructionBreakpoints}: CodeLLDB, GDB,
     * Delve).
     */
    public boolean supportsInstructionBreakpoints() {
        Capabilities caps = target().capabilities;
        return caps != null && Boolean.TRUE.equals(caps.getSupportsInstructionBreakpoints());
    }

    /**
     * The instruction breakpoints of the session a request goes to: the addresses last given to
     * {@link #setInstructionBreakpoints}. Each session (each process) has its own: an address means nothing in
     * another process, nor in the next run.
     */
    public List<String> instructionBreakpoints() {
        return target().instructionBreakpoints;
    }

    private volatile List<String> instructionBreakpoints = List.of();

    /** The conditions of {@link #instructionBreakpoints}, by address (as given); an address not here asks nothing. */
    private volatile Map<String, DapModels.InstructionConditions> instructionConditions = Map.of();

    /** Whether the session's adapter takes a breakpoint's condition ({@code supportsConditionalBreakpoints}). */
    public boolean supportsConditions() {
        Capabilities caps = target().capabilities;
        return caps != null && Boolean.TRUE.equals(caps.getSupportsConditionalBreakpoints());
    }

    /** Whether it takes a hit count ({@code supportsHitConditionalBreakpoints}). */
    public boolean supportsHitConditions() {
        Capabilities caps = target().capabilities;
        return caps != null && Boolean.TRUE.equals(caps.getSupportsHitConditionalBreakpoints());
    }

    /** The conditions of the session's instruction breakpoints, by address. */
    public Map<String, DapModels.InstructionConditions> instructionConditions() {
        return target().instructionConditions;
    }

    /**
     * {@link #setInstructionBreakpoints(List)} with {@code conditions} by address: each is sent where the adapter
     * takes it ({@code supportsConditionalBreakpoints}, {@code supportsHitConditionalBreakpoints}), kept either way.
     */
    public CompletableFuture<List<DapModels.InstructionBreakpoint>> setInstructionBreakpoints(
            List<String> addresses, Map<String, DapModels.InstructionConditions> conditions) {
        DapClient session = target();
        if (session != this) {
            return session.setInstructionBreakpoints(addresses, conditions);
        }
        Map<String, DapModels.InstructionConditions> kept = new LinkedHashMap<>();
        for (String a : addresses) {
            DapModels.InstructionConditions c = conditions.get(a);
            if (c != null && !c.none()) {
                kept.put(a, c);
            }
        }
        instructionConditions = Collections.unmodifiableMap(kept);
        return sendInstructionBreakpoints(addresses);
    }

    /**
     * Sets the instruction breakpoints of the session a request goes to to {@code addresses}, each at its instruction
     * (offset 0); the answer says which the adapter could set.
     */
    public CompletableFuture<List<DapModels.InstructionBreakpoint>> setInstructionBreakpoints(List<String> addresses) {
        DapClient session = target();
        if (session != this) {
            return session.setInstructionBreakpoints(addresses);
        }
        return setInstructionBreakpoints(addresses, instructionConditions); // an address taken off loses its own
    }

    private CompletableFuture<List<DapModels.InstructionBreakpoint>> sendInstructionBreakpoints(
            List<String> addresses) {
        List<String> list = List.copyOf(addresses);
        instructionBreakpoints = list;
        Capabilities caps = capabilities;
        boolean conditions = caps != null && Boolean.TRUE.equals(caps.getSupportsConditionalBreakpoints());
        boolean hits = caps != null && Boolean.TRUE.equals(caps.getSupportsHitConditionalBreakpoints());
        InstructionBreakpoint[] wire = new InstructionBreakpoint[list.size()];
        for (int i = 0; i < wire.length; i++) {
            wire[i] = new InstructionBreakpoint();
            wire[i].setInstructionReference(list.get(i));
            wire[i].setOffset(0);
            DapModels.InstructionConditions c = instructionConditions.get(list.get(i));
            if (c != null && conditions && !c.condition().isEmpty()) {
                wire[i].setCondition(c.condition());
            }
            if (c != null && hits && !c.hitCondition().isEmpty()) {
                wire[i].setHitCondition(c.hitCondition());
            }
        }
        SetInstructionBreakpointsArguments a = new SetInstructionBreakpointsArguments();
        a.setBreakpoints(wire);
        return timed(server().setInstructionBreakpoints(a))
                .thenApply(r -> instructionResults(list, r == null ? null : r.getBreakpoints()));
    }

    /**
     * What the adapter says of each of {@code addresses}: the breakpoint at the same index of its answer, or verified
     * when it gave none (an answer without breakpoints set them all). Pure.
     */
    static List<DapModels.InstructionBreakpoint> instructionResults(
            List<String> addresses, Breakpoint @Nullable [] answer) {
        List<DapModels.InstructionBreakpoint> out = new ArrayList<>();
        for (int i = 0; i < addresses.size(); i++) {
            Breakpoint b = answer != null && i < answer.length ? answer[i] : null;
            boolean verified = b == null || b.isVerified();
            String message = b == null || b.getMessage() == null ? "" : b.getMessage();
            out.add(new DapModels.InstructionBreakpoint(addresses.get(i), verified, message));
        }
        return out;
    }

    /**
     * {@code count} instructions around {@code memoryReference} (a frame's instruction pointer), from
     * {@code instructionOffset} instructions before or after it, with their symbols and source lines.
     */
    public CompletableFuture<List<DapModels.Instruction>> disassemble(
            String memoryReference, int instructionOffset, int count) {
        return disassemble(memoryReference, 0, instructionOffset, count);
    }

    /** As {@link #disassemble(String, int, int)}, from {@code byteOffset} bytes after {@code memoryReference}. */
    public CompletableFuture<List<DapModels.Instruction>> disassemble(
            String memoryReference, long byteOffset, int instructionOffset, int count) {
        DapClient session = target();
        if (session != this) {
            return session.disassemble(memoryReference, byteOffset, instructionOffset, count);
        }
        DisassembleArguments a = new DisassembleArguments();
        a.setMemoryReference(memoryReference);
        a.setOffset(Math.toIntExact(byteOffset));
        a.setInstructionOffset(instructionOffset);
        a.setInstructionCount(count);
        a.setResolveSymbols(true);
        return timed(server().disassemble(a)).thenApply(r -> {
            List<DapModels.Instruction> out = new ArrayList<>();
            if (r == null || r.getInstructions() == null) {
                return out;
            }
            for (DisassembledInstruction i : r.getInstructions()) {
                Integer line = i.getLine();
                out.add(new DapModels.Instruction(
                        i.getAddress() == null ? "" : i.getAddress(),
                        i.getInstructionBytes() == null ? "" : i.getInstructionBytes(),
                        i.getInstruction() == null ? "" : i.getInstruction(),
                        i.getSymbol() == null ? "" : i.getSymbol(),
                        i.getLocation() == null ? null : sourcePath(i.getLocation(), paths),
                        line == null ? -1 : line - 1));
            }
            return out;
        });
    }

    /** {@code count} bytes of the program's memory at {@code memoryReference} + {@code offset}. */
    public CompletableFuture<DapModels.MemoryBlock> readMemory(String memoryReference, long offset, int count) {
        DapClient session = target();
        if (session != this) {
            return session.readMemory(memoryReference, offset, count);
        }
        MemoryAddress at = memoryAddress(memoryReference, offset);
        if (at == null) {
            return CompletableFuture.failedFuture(
                    new IllegalArgumentException(Messages.tr("debug.error.memoryOffset", offset, memoryReference)));
        }
        ReadMemoryArguments a = new ReadMemoryArguments();
        a.setMemoryReference(at.reference());
        a.setOffset(at.offset());
        a.setCount(count);
        return timed(server().readMemory(a)).thenApply(r -> {
            String data = r == null ? null : r.getData();
            byte[] bytes = data == null || data.isEmpty()
                    ? new byte[0]
                    : Base64.getDecoder().decode(data);
            Integer unreadable = r == null ? null : r.getUnreadableBytes();
            return new DapModels.MemoryBlock(
                    r == null || r.getAddress() == null ? memoryReference : r.getAddress(),
                    bytes,
                    unreadable == null ? 0 : unreadable);
        });
    }

    /**
     * Writes {@code data} to the program's memory at {@code memoryReference} + {@code offset}; the answer is how many
     * bytes the adapter wrote ({@code bytesWritten}; all of them when it does not say).
     */
    public CompletableFuture<Integer> writeMemory(String memoryReference, long offset, byte[] data) {
        DapClient session = target();
        if (session != this) {
            return session.writeMemory(memoryReference, offset, data);
        }
        MemoryAddress at = memoryAddress(memoryReference, offset);
        if (at == null) {
            return CompletableFuture.failedFuture(
                    new IllegalArgumentException(Messages.tr("debug.error.memoryOffset", offset, memoryReference)));
        }
        WriteMemoryArguments a = new WriteMemoryArguments();
        a.setMemoryReference(at.reference());
        a.setOffset(at.offset());
        a.setData(Base64.getEncoder().encodeToString(data));
        return timed(server().writeMemory(a)).thenApply(r -> {
            Integer written = r == null ? null : r.getBytesWritten();
            return written == null ? data.length : written;
        });
    }

    /** A {@code readMemory} request's {@code memoryReference} and {@code offset}. */
    record MemoryAddress(String reference, int offset) {}

    /**
     * Where {@code readMemory} reads {@code reference} + {@code offset}: DAP's offset is a 32-bit integer, so a farther
     * offset is added to the reference itself when it is an address (hex {@code 0x…} or decimal, as CodeLLDB, GDB and
     * Delve give them). Null when it is neither and the offset does not fit: an offset cast to {@code int} would wrap to
     * a negative one and read somewhere else entirely. Pure.
     */
    static @Nullable MemoryAddress memoryAddress(String reference, long offset) {
        if (offset >= Integer.MIN_VALUE && offset <= Integer.MAX_VALUE) {
            return new MemoryAddress(reference, (int) offset);
        }
        String r = reference == null ? "" : reference.strip();
        BigInteger base;
        try {
            base = r.startsWith("0x") || r.startsWith("0X") ? new BigInteger(r.substring(2), 16) : new BigInteger(r);
        } catch (NumberFormatException e) {
            return null; // an opaque reference: nothing to add the offset to
        }
        BigInteger address = base.add(BigInteger.valueOf(offset));
        if (address.signum() < 0) {
            return null;
        }
        return new MemoryAddress("0x" + address.toString(16), 0);
    }

    /**
     * The memory reference of {@code expression}'s value in frame {@code frameId} (an array's, a pointer's), or null
     * when the adapter gives none.
     */
    public CompletableFuture<@Nullable String> memoryReferenceOf(String expression, int frameId) {
        DapClient session = target();
        if (session != this) {
            return session.memoryReferenceOf(expression, frameId);
        }
        EvaluateArguments a = new EvaluateArguments();
        a.setExpression(expression);
        a.setFrameId(frameId);
        a.setContext("watch");
        return withTimeout(server().evaluate(a), evaluationWait)
                .thenApply(r -> r == null ? null : r.getMemoryReference());
    }

    public CompletableFuture<Void> stepOut(int threadId) {
        DapClient session = target(threadId);
        if (session != this) {
            return session.stepOut(childThreadId(threadId));
        }
        StepOutArguments a = new StepOutArguments();
        a.setThreadId(threadId);
        return afterBreakpoints(() -> timed(server().stepOut(a)));
    }

    /**
     * Disconnects (terminates the debuggee), closes the socket, and kills the adapter subprocess tree — all of
     * it before returning, which can take a while (see {@link #disposeInBackground}).
     */
    public void dispose() {
        IDebugProtocolServer s = server;
        if (releaseBeforeDetach && !disposed && s != null) {
            releaseBeforeDetach = false; // once: the dispose that follows detaches
            awaitRelease(s);
        }
        if (terminateFirst && !disposed && s != null) {
            terminateFirst = false; // once: the disconnect that follows ends the session (D13: was skipped here)
            awaitTerminate(s);
        }
        if (endsProgramByQuitting && quitDeadline == 0 && !disposed && s != null) {
            awaitPause(s);
        }
        CompletableFuture<Void> disconnect = beginDispose(false);
        if (disconnect != null) {
            finishDispose(disconnect);
        }
    }

    /**
     * {@link #dispose}, returning at once: the session is ended for every caller (no event of it is delivered
     * from here on, and its {@code disconnect} is queued) before this returns, while waiting for the adapter's
     * answer and closing the transport happen on a daemon thread. That wait is bounded but real — up to
     * {@link #DISCONNECT_FLUSH_MILLIS} for the answer, and {@link #CLOSE_WAIT_MILLIS} for a close, which on an
     * adapter that has died elapses in full — and the caller is the FX thread, behind Stop, Restart and every
     * session end.
     */
    public void disposeInBackground() {
        IDebugProtocolServer s = server;
        if (releaseBeforeDetach && !disposed && s != null) {
            releaseBeforeDetach = false; // once: the dispose that follows detaches
            inBackground("dap-release", () -> {
                awaitRelease(s);
                disposeInBackground();
            });
            return;
        }
        if (terminateFirst && !disposed && s != null) {
            terminateFirst = false; // once: the dispose that follows disconnects
            inBackground("dap-terminate", () -> {
                awaitTerminate(s);
                disposeInBackground();
            });
            return;
        }
        if (endsProgramByQuitting && quitDeadline == 0 && !disposed && s != null) {
            inBackground("dap-pause", () -> {
                awaitPause(s);
                disposeInBackground();
            });
            return;
        }
        CompletableFuture<Void> disconnect = beginDispose(true);
        if (disconnect != null) {
            inBackground("dap-dispose", () -> finishDispose(disconnect));
        }
    }

    /**
     * Runs a step of ending the session on a daemon thread that quitting waits for (bounded): stopped mid-way by the
     * JVM exiting, a Flutter app was left running on its device and a remote program stopped at a breakpoint with
     * nobody to resume it (LSP/DAP review 2026-12-06, D13).
     */
    private static void inBackground(String name, Runnable step) {
        CompletableFuture<Void> done = new CompletableFuture<>();
        ProcessRegistry.cleanupUnderway(done);
        Thread.ofPlatform().daemon().name(name).start(() -> {
            try {
                step.run();
            } finally {
                done.complete(null);
            }
        });
    }

    /** Asks the adapter to end the program ({@code terminate}), waiting {@link #TERMINATE_WAIT_MILLIS} at most. */
    private static void awaitTerminate(IDebugProtocolServer s) {
        try {
            s.terminate(new TerminateArguments()).get(TERMINATE_WAIT_MILLIS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException | RuntimeException e) {
            // refused, or not answered in time: disconnect and end it anyway
        }
    }

    /**
     * Marks the session ended and queues the {@code disconnect}; null when it already was. The returned
     * future is the {@code disconnect}'s answer (an already-completed one when there was none to send).
     */
    private @Nullable CompletableFuture<Void> beginDispose(boolean background) {
        if (disposed) {
            return null;
        }
        end.record(SessionEnd.Reason.STOPPED); // before disposed: a transport closing now is not "lost"
        disposed = true;
        focus = null;
        for (DapClient child : children) {
            // children live and die with the session that started them
            if (background) {
                child.disposeInBackground();
            } else {
                child.dispose();
            }
        }
        children.clear();
        CompletableFuture<Void> disconnect = CompletableFuture.completedFuture(null);
        try {
            if (server != null) {
                DisconnectArguments a = new DisconnectArguments();
                a.setTerminateDebuggee(terminateOnDisconnect);
                disconnect = timed(server.disconnect(a));
                ignore(disconnect);
            }
        } catch (RuntimeException ignored) {
            // best effort
        }
        return disconnect;
    }

    /** The slow half of {@link #dispose}: waits (bounded) for the disconnect, then closes and kills. */
    private void finishDispose(CompletableFuture<Void> disconnect) {
        AsyncPipeWriter out = writer;
        if (out != null && !disconnect.isDone()) {
            // The disconnect was only queued. Give the adapter a moment to answer it before the transport is
            // closed under it — normally a millisecond or two; bounded, so an adapter that is not reading
            // cannot hold the caller the way the direct write used to. Waiting for the answer rather than for
            // the bytes to leave matters on Windows: closing a socket that still has unread input resets the
            // connection, and a reset discards what the adapter has not read yet — the disconnect itself.
            try {
                disconnect.get(quitDeadline == 0 ? disconnectWaitMillis : quitMillisLeft(), TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (ExecutionException | TimeoutException e) {
                // refused, or not answered in time: close anyway
            }
        }
        closeSocket(socket);
        if (out != null) {
            out.close();
        }
        if (quitDeadline != 0) {
            awaitQuit(adapterProcess);
        }
        // Kill the adapter subprocess and its descendants (debugpy stdio, or a node js-debug server). Like
        // LanguageServerSession: ProcessRegistry.killTree destroys the descendant tree first (a wrapper
        // script would otherwise orphan the real adapter), escalates to a force-kill, and untracks it.
        ProcessRegistry.killTree(adapterProcess);
        for (AutoCloseable resource : closeOnDispose) {
            try {
                resource.close();
            } catch (Exception ignored) {
                // best effort
            }
        }
        executor.shutdownNow();
    }

    /** How long {@link #closeSocket} lets a close take before the caller goes on without it. */
    static final long CLOSE_WAIT_MILLIS = 2_000;

    /**
     * Ends a socket transport without letting the close hold the caller. The reader thread is always blocked
     * reading this socket, and a close must first get it out of that read; on the macOS CI runner a close that
     * never returned held a test for half an hour (twice, in two different tests) — and the caller in the app
     * is the FX thread, behind the Stop button. So: half-close first, which tells the adapter we are done (it
     * closes its end, and the read returns end-of-stream), then close on a daemon thread, waited for only so
     * long. A close that does hang leaks one parked thread instead of freezing the window.
     */
    static void closeSocket(@Nullable Socket socket) {
        if (socket == null) {
            return;
        }
        try {
            if (!socket.isClosed() && !socket.isOutputShutdown()) {
                socket.shutdownOutput();
            }
        } catch (IOException | RuntimeException ignored) {
            // already gone: the close below still runs
        }
        Thread closer = Thread.ofPlatform().daemon().name("dap-socket-close").start(() -> {
            try {
                socket.close();
            } catch (IOException | RuntimeException ignored) {
                // best effort
            }
        });
        try {
            if (!closer.join(Duration.ofMillis(CLOSE_WAIT_MILLIS))) {
                LOG.log(Level.WARNING, "a debug adapter socket did not close in time; leaving it to finish alone");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * The adapter's stream as the DAP reader reads it: once this session is disposed, a read that fails
     * because the transport was closed under it ends the stream instead. lsp4j logs a stream closed by an
     * exception — at INFO, with a stack trace — and Editora's Debug Log records INFO, so every Stop and every
     * closed window added a {@code SocketException: Socket closed} trace there. Ending the read quietly is what
     * the session wanted anyway; a failure of a session still in use is passed on as before.
     */
    private InputStream quietOnClose(InputStream in) {
        return new FilterInputStream(in) {
            @Override
            public int read() throws IOException {
                try {
                    return super.read();
                } catch (IOException e) {
                    if (disposed) {
                        return -1;
                    }
                    throw e;
                }
            }

            @Override
            public int read(byte[] b, int off, int len) throws IOException {
                try {
                    return super.read(b, off, len);
                } catch (IOException e) {
                    if (disposed) {
                        return -1;
                    }
                    throw e;
                }
            }
        };
    }

    /** What else this session holds open until it ends: the tunnel to a remote adapter's port. */
    private final List<AutoCloseable> closeOnDispose = new CopyOnWriteArrayList<>();

    /** Closes {@code resource} when the session is disposed (at once if it already is). */
    public void closeOnDispose(AutoCloseable resource) {
        closeOnDispose.add(resource);
        if (disposed) {
            try {
                resource.close();
            } catch (Exception ignored) {
                // best effort
            }
        }
    }

    // --- Java code changes and frame control: hot code replace, restart frame, smart step into ---------------

    /** The connection's generic endpoint, for java-debug's requests outside the protocol; null until connected. */
    private volatile org.eclipse.lsp4j.jsonrpc.@Nullable RemoteEndpoint endpoint;

    /** How long a {@code redefineClasses} may take: java-debug first waits for jdtls's build jobs to finish. */
    private static final Duration REDEFINE_TIMEOUT = Duration.ofSeconds(90);

    /** The body of java-debug's {@code hotcodereplace} event (not part of the protocol). */
    public static final class HotCodeReplaceNotice {
        @Nullable
        String changeType;

        @Nullable
        String message;
    }

    /**
     * java-debug reports the steps of a hot code replace with this event: the build it saw finish
     * ({@code BUILD_COMPLETE}), a replace starting or done, and why one failed ({@code ERROR}) or left the program
     * running old code somewhere ({@code WARNING}). lsp4j logged it as an unsupported notification before.
     */
    @JsonNotification("hotcodereplace")
    public void hotCodeReplace(HotCodeReplaceNotice args) {
        if (args != null && !disposed) {
            host.onHotCodeReplace(
                    args.changeType == null ? "" : args.changeType.strip(),
                    args.message == null ? "" : args.message.strip());
        }
    }

    /** The body of java-debug's {@code redefineClasses} answer. */
    public static final class RedefineClassesBody {
        String @Nullable [] changedClasses;

        @Nullable
        String errorMessage;
    }

    /**
     * Never called: it declares {@code redefineClasses} and its answer's type to lsp4j. The launcher learns the
     * methods it can read answers for from the remote interface and the local service, and the remote interface
     * is lsp4j's {@code IDebugProtocolServer}, which has no such request — for a request it has no type for,
     * lsp4j drops the answer's body (measured against java-debug 0.53.2: the answer arrived as {@code null}).
     * Declaring it here, on the local service, gives the answer its type without a launcher of our own.
     */
    @org.eclipse.lsp4j.jsonrpc.services.JsonRequest("redefineClasses")
    public CompletableFuture<RedefineClassesBody> redefineClassesTypeOnly(Object args) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("redefineClasses"));
    }

    /**
     * Asks java-debug to load the classes jdtls rebuilt since the last replace into the running program
     * ({@code redefineClasses}, what VS Code's Apply Code Changes sends). java-debug waits for jdtls's build to
     * finish, replaces every changed class the program has loaded, and drops frames running replaced methods.
     * It only knows of classes jdtls compiled: Editora runs jdtls without autobuild, so the caller builds first.
     */
    public CompletableFuture<DapModels.CodeReplace> redefineClasses() {
        DapClient session = target();
        if (session != this) {
            return session.redefineClasses();
        }
        RemoteEndpoint ep = endpoint;
        if (ep == null || disposed) {
            return CompletableFuture.failedFuture(new IllegalStateException("not connected"));
        }
        return withTimeout(ep.request("redefineClasses", new HashMap<String, Object>()), REDEFINE_TIMEOUT)
                .thenApply(DapClient::codeReplace);
    }

    /** Pure: reads a {@code redefineClasses} answer ({@code {changedClasses: [...], errorMessage}}): the typed
     *  body, or a gson tree / plain collections should lsp4j hand it over untyped. */
    static DapModels.CodeReplace codeReplace(Object body) {
        if (body instanceof RedefineClassesBody b) {
            return new DapModels.CodeReplace(
                    b.changedClasses == null ? List.of() : Arrays.asList(b.changedClasses),
                    b.errorMessage == null ? "" : b.errorMessage);
        }
        JsonElement json = body instanceof JsonElement el ? el : body == null ? null : new Gson().toJsonTree(body);
        if (json == null || !json.isJsonObject()) {
            return new DapModels.CodeReplace(List.of(), "");
        }
        JsonObject o = json.getAsJsonObject();
        List<String> classes = new ArrayList<>();
        JsonElement changed = o.get("changedClasses");
        if (changed != null && changed.isJsonArray()) {
            for (JsonElement c : changed.getAsJsonArray()) {
                if (c != null && c.isJsonPrimitive() && !c.getAsString().isBlank()) {
                    classes.add(c.getAsString());
                }
            }
        }
        JsonElement error = o.get("errorMessage");
        return new DapModels.CodeReplace(classes, error != null && error.isJsonPrimitive() ? error.getAsString() : "");
    }

    /** Whether the adapter can restart a frame ({@code restartFrame}; java-debug pops frames to it). */
    public boolean supportsRestartFrame() {
        Capabilities caps = target().capabilities;
        return caps != null && Boolean.TRUE.equals(caps.getSupportsRestartFrame());
    }

    /**
     * Restarts {@code frameId}: java-debug pops every frame above it and steps into it again, so the method runs
     * from its first line with the arguments it was called with (fields and other state keep their values).
     * The adapter then stops the thread, like the end of a step.
     */
    public CompletableFuture<Void> restartFrame(int frameId) {
        DapClient session = target();
        if (session != this) {
            return session.restartFrame(frameId);
        }
        RestartFrameArguments a = new RestartFrameArguments();
        a.setFrameId(frameId);
        return afterBreakpoints(() -> timed(server().restartFrame(a)));
    }

    /**
     * The adapter said, after {@code initialize}, that it can now run backward (a {@code capabilities} event with
     * {@code supportsStepBack}): Delve does once its launch is on rr.
     */
    private volatile boolean stepBackAnnounced;

    @Override
    public void capabilities(CapabilitiesEventArguments args) {
        Capabilities c = args == null ? null : args.getCapabilities();
        if (c != null && c.getSupportsStepBack() != null) {
            stepBackAnnounced = c.getSupportsStepBack();
        }
        if (c != null) {
            // The spec lets an adapter change any capability later (its exception filters, setExpression, …):
            // each one it names now replaces what initialize said; the rest stay.
            Capabilities before = capabilities;
            capabilities = before == null ? c : mergedCapabilities(before, c);
        }
    }

    /** {@code before} with every capability {@code later} names laid over it. Pure. */
    static Capabilities mergedCapabilities(Capabilities before, Capabilities later) {
        com.google.gson.Gson gson = new com.google.gson.Gson();
        com.google.gson.JsonObject merged = gson.toJsonTree(before).getAsJsonObject();
        gson.toJsonTree(later).getAsJsonObject().entrySet().forEach(e -> merged.add(e.getKey(), e.getValue()));
        return gson.fromJson(merged, Capabilities.class);
    }

    /**
     * Whether the adapter steps and continues backward ({@code stepBack}, {@code reverseContinue}): said in its
     * {@code initialize} answer or in a later {@code capabilities} event.
     */
    public boolean supportsStepBack() {
        DapClient session = target();
        Capabilities caps = session.capabilities;
        return session.stepBackAnnounced
                || this.stepBackAnnounced
                || (caps != null && Boolean.TRUE.equals(caps.getSupportsStepBack()));
    }

    /**
     * Runs {@code command} in the adapter's own console ({@code evaluate} in the {@code repl} context, in no frame):
     * a GDB command, for one GDB's DAP mode has no request of its own for ({@code record full}, {@code reverse-next}).
     */
    public CompletableFuture<@Nullable String> consoleCommand(String command) {
        DapClient session = target();
        if (session != this) {
            return session.consoleCommand(command);
        }
        EvaluateArguments a = new EvaluateArguments();
        a.setExpression(command);
        a.setContext("repl");
        return withTimeout(server().evaluate(a), evaluationWait).thenApply(r -> r == null ? null : r.getResult());
    }

    /** Step Back: the thread goes back over the last statement ({@code stepBack}). */
    public CompletableFuture<Void> stepBack(int threadId) {
        DapClient session = target(threadId);
        if (session != this) {
            return session.stepBack(childThreadId(threadId));
        }
        StepBackArguments a = new StepBackArguments();
        a.setThreadId(threadId);
        return timed(server().stepBack(a));
    }

    /** Reverse Continue: the program runs backward to the previous breakpoint, or to where it can go back no more. */
    public CompletableFuture<Void> reverseContinue(int threadId) {
        DapClient session = target(threadId);
        if (session != this) {
            return session.reverseContinue(childThreadId(threadId));
        }
        ReverseContinueArguments a = new ReverseContinueArguments();
        a.setThreadId(threadId);
        return timed(server().reverseContinue(a));
    }

    /** Whether the adapter can list the calls on a line to step into ({@code stepInTargets}). */
    public boolean supportsStepInTargets() {
        Capabilities caps = target().capabilities;
        return caps != null && Boolean.TRUE.equals(caps.getSupportsStepInTargetsRequest());
    }

    /** The calls on {@code frameId}'s current line that a step can go into, in the adapter's order. */
    public CompletableFuture<List<DapModels.StepTarget>> stepInTargets(int frameId) {
        DapClient session = target();
        if (session != this) {
            return session.stepInTargets(frameId);
        }
        StepInTargetsArguments a = new StepInTargetsArguments();
        a.setFrameId(frameId);
        return timed(server().stepInTargets(a)).thenApply(r -> {
            List<DapModels.StepTarget> out = new ArrayList<>();
            if (r != null && r.getTargets() != null) {
                for (StepInTarget t : r.getTargets()) {
                    if (t != null) {
                        out.add(new DapModels.StepTarget(
                                t.getId(), t.getLabel(), t.getLine() == null ? -1 : t.getLine() - 1));
                    }
                }
            }
            return List.copyOf(out);
        });
    }

    /** Steps {@code threadId} into the call {@code targetId} of {@link #stepInTargets} (smart step into). */
    public CompletableFuture<Void> stepIn(int threadId, int targetId) {
        DapClient session = target(threadId);
        if (session != this) {
            return session.stepIn(childThreadId(threadId), targetId);
        }
        StepInArguments a = new StepInArguments();
        a.setThreadId(threadId);
        a.setTargetId(targetId);
        return afterBreakpoints(() -> timed(server().stepIn(a)));
    }

    // --- completions (follow-up 5: completion in the evaluate field, watch prompt and breakpoint condition) ----

    /** Whether the adapter completes expressions ({@code completions}); java-debug and debugpy do. */
    public boolean supportsCompletions() {
        Capabilities caps = target().capabilities;
        return caps != null && Boolean.TRUE.equals(caps.getSupportsCompletionsRequest());
    }

    /**
     * The completions of {@code text} at 0-based {@code column} (sent 1-based, as this client declares), in the
     * scope of {@code frameId}: what the Debug console, the watch prompt and a breakpoint condition offer.
     */
    public CompletableFuture<List<DapModels.CompletionTarget>> completions(int frameId, String text, int column) {
        DapClient session = target();
        if (session != this) {
            return session.completions(frameId, text, column);
        }
        CompletionsArguments a = new CompletionsArguments();
        a.setFrameId(frameId);
        a.setText(text == null ? "" : text);
        a.setColumn(Math.max(0, column) + 1);
        a.setLine(1);
        return timed(server().completions(a)).thenApply(r -> {
            List<DapModels.CompletionTarget> out = new ArrayList<>();
            if (r != null && r.getTargets() != null) {
                for (CompletionItem t : r.getTargets()) {
                    if (t != null && t.getLabel() != null) {
                        out.add(new DapModels.CompletionTarget(
                                t.getLabel(),
                                t.getText(),
                                t.getType() == null
                                        ? ""
                                        : t.getType().toString().toLowerCase(Locale.ROOT),
                                t.getDetail(),
                                t.getSortText(),
                                t.getStart() == null ? -1 : t.getStart() - 1,
                                t.getLength() == null ? -1 : t.getLength()));
                    }
                }
            }
            return List.copyOf(out);
        });
    }

    private static void ignore(CompletableFuture<?> f) {
        if (f != null) {
            f.exceptionally(e -> null);
        }
    }
}
