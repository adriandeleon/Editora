package com.editora.browser;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.editora.web.Browsers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * A {@link BrowserEngine} over the Chrome DevTools protocol: the user's Chrome, Edge, Chromium, Brave or Vivaldi
 * ({@link ChromiumProcess}), driven through its DevTools pipe ({@link CdpPipe}; a WebSocket, {@link CdpSocket}, when a
 * developer asks for the port) and one {@link CdpConnection}. Each tab is a target with its own flattened session on
 * that one connection. Downloads are denied
 * ({@code Browser.setDownloadBehavior}, decision D4). A crash, a kill or a lost socket is noticed, ends what is left of
 * the process tree, and is reported to {@link #onExit}; the next {@link #start()} starts a new browser.
 */
public final class CdpEngine implements BrowserEngine {

    private static final Logger LOG = Logger.getLogger(CdpEngine.class.getName());

    /** How long a protocol call waits for its answer. */
    static final Duration CALL_TIMEOUT = Duration.ofSeconds(15);

    /** How long a start waits for the browser to answer. */
    static final Duration START_WAIT = Duration.ofSeconds(20);

    /**
     * How long a start waits for the last run's processes to be gone. The profile is the last run's until they are:
     * Edge and Chrome on Windows refuse a second browser on it ({@code ProcessSingleton}, exit 21), and a browser
     * ended a moment ago is often still ending.
     */
    static final Duration END_WAIT = Duration.ofSeconds(10);

    /** Finds the program to start, or says why there is none. */
    @FunctionalInterface
    interface ProgramFinder {
        String find() throws BrowserException;
    }

    /**
     * One run of the browser: its process, the connection, its number ({@link #run()}) and the tabs it opened, by target
     * id, so a tab the browser closes is marked closed. A run's tabs are its own: a run that ends late marks only its
     * tabs closed, never a newer run's.
     */
    private record Running(
            ChromiumProcess process, CdpConnection cdp, AtomicBoolean ended, long number, Map<String, CdpTab> tabs) {}

    private final ProgramFinder finder;
    private final Path profile;
    private final Duration callTimeout;
    private final List<ExitListener> exitListeners = new CopyOnWriteArrayList<>();

    /**
     * The browser that runs, written under this engine's lock and read without it ({@link #need}): a tab's frame work
     * holds its own lock while it acknowledges a frame, and {@link #close} holds this one while it marks the tabs closed.
     */
    private volatile @Nullable Running running;

    private long runs; // guarded by this
    /** The last run's processes, the browser and its helpers, until a start has seen them gone. Guarded by this. */
    private List<ProcessHandle> ending = List.of();

    /**
     * The engine of the app: the program named in Settings ({@code programSetting}, blank to find one) on the profile
     * under {@code configDir}.
     */
    public CdpEngine(Path configDir, Supplier<String> programSetting) {
        this(
                () -> ChromiumProcess.program(programSetting.get(), Browsers::chromiumPrograms, Files::isExecutable),
                ChromiumProcess.profileDir(configDir),
                CALL_TIMEOUT);
    }

    CdpEngine(ProgramFinder finder, Path profile, Duration callTimeout) {
        this.finder = finder;
        this.profile = profile;
        this.callTimeout = callTimeout;
    }

    @Override
    public synchronized void start() throws BrowserException {
        Running now = running;
        if (now != null && alive(now)) {
            return;
        }
        if (now != null) {
            end(now);
            running = null;
        }
        String program = finder.find();
        awaitEnded();
        ChromiumProcess process;
        try {
            process = ChromiumProcess.start(program, profile, START_WAIT);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BrowserException(BrowserException.Reason.TIMEOUT, "interrupted while the browser started", e);
        }
        CdpConnection cdp;
        try {
            cdp = process.connect(callTimeout);
        } catch (BrowserException e) {
            process.kill();
            throw e;
        }
        Running r = new Running(process, cdp, new AtomicBoolean(), ++runs, new ConcurrentHashMap<>());
        running = r;
        cdp.onEvent(e -> event(r, e));
        cdp.onClose(why -> lost(r, why));
        process.process().onExit().thenRun(() -> lost(r, "the browser exited with " + exitCode(process)));
        try {
            ObjectNode deny = cdp.params();
            deny.put("behavior", "deny");
            call(r, null, "Browser.setDownloadBehavior", deny);
            ObjectNode discover = cdp.params();
            discover.put("discover", true);
            call(r, null, "Target.setDiscoverTargets", discover);
        } catch (BrowserException e) {
            close();
            throw e;
        }
    }

    @Override
    public synchronized boolean running() {
        Running r = running;
        return r != null && alive(r);
    }

    @Override
    public synchronized long run() {
        return runs;
    }

    @Override
    public synchronized OptionalLong pid() {
        Running r = running;
        return r == null
                ? OptionalLong.empty()
                : OptionalLong.of(r.process().process().pid());
    }

    @Override
    public BrowserTab openTab() throws BrowserException {
        Running r = need();
        ObjectNode create = r.cdp().params();
        create.put("url", "about:blank");
        String targetId =
                call(r, null, "Target.createTarget", create).path("targetId").asText("");
        if (targetId.isEmpty()) {
            throw new BrowserException(BrowserException.Reason.PROTOCOL, "Target.createTarget gave no targetId");
        }
        CdpTab tab = new CdpTab(this, targetId);
        r.tabs().put(targetId, tab);
        try {
            tab.session(); // attached now, so its first navigation waits on nothing else
        } catch (BrowserException e) {
            tab.close();
            throw e;
        }
        return tab;
    }

    @Override
    public List<BrowserTab> tabs() throws BrowserException {
        Running r = need();
        List<BrowserTab> out = new ArrayList<>();
        for (JsonNode info : call(r, null, "Target.getTargets", null).path("targetInfos")) {
            if (!"page".equals(info.path("type").asText())) {
                continue;
            }
            String id = info.path("targetId").asText("");
            out.add(r.tabs().computeIfAbsent(id, t -> new CdpTab(this, t)));
        }
        return out;
    }

    @Override
    public void onExit(ExitListener listener) {
        exitListeners.add(listener);
    }

    @Override
    public synchronized void close() {
        Running r = running;
        running = null;
        if (r != null) {
            end(r);
        }
    }

    // --- for the tabs ------------------------------------------------------------------------------------------------

    /** Calls {@code method} on the running browser (a tab's session, or the browser's when null) and waits. */
    JsonNode call(@Nullable String sessionId, String method, @Nullable ObjectNode params) throws BrowserException {
        return call(need(), sessionId, method, params);
    }

    /** As {@link #call(String, String, ObjectNode)}, with its own timeout. */
    JsonNode call(@Nullable String sessionId, String method, @Nullable ObjectNode params, Duration within)
            throws BrowserException {
        Running r = need();
        return await(r.cdp().call(sessionId, method, params, within), method, within);
    }

    /**
     * Sends {@code method} and does not wait for the reply, which is dropped with any failure: for an event listener,
     * which runs on the connection's thread and must not block it. Nothing when no browser runs.
     */
    void send(@Nullable String sessionId, String method, @Nullable ObjectNode params) {
        try {
            need().cdp().call(sessionId, method, params).exceptionally(failed -> null);
        } catch (BrowserException gone) {
            // no browser: nothing waits for this
        }
    }

    /** A new params object. */
    ObjectNode params() throws BrowserException {
        return need().cdp().params();
    }

    /** {@code listener} hears the running browser's events until the returned stop runs. */
    Runnable listen(Consumer<CdpConnection.Event> listener) throws BrowserException {
        return need().cdp().onEvent(listener);
    }

    /** {@code targetId} was closed by Editora: it is no longer the engine's. */
    void forget(String targetId) {
        Running r;
        synchronized (this) {
            r = running;
        }
        if (r != null) {
            r.tabs().remove(targetId);
        }
    }

    // --- inside ------------------------------------------------------------------------------------------------------

    private JsonNode call(Running r, @Nullable String sessionId, String method, @Nullable ObjectNode params)
            throws BrowserException {
        return await(r.cdp().call(sessionId, method, params, callTimeout), method, callTimeout);
    }

    private Running need() throws BrowserException {
        Running r = running;
        if (r == null || !alive(r)) {
            throw new BrowserException(BrowserException.Reason.EXITED, "the browser is not running");
        }
        return r;
    }

    private static boolean alive(Running r) {
        return !r.ended().get() && r.process().process().isAlive() && !r.cdp().isClosed();
    }

    /** Waits for a call; its own timeout ends the wait. Translates the protocol's failures into reasons. */
    static JsonNode await(CompletableFuture<JsonNode> reply, String method, Duration within) throws BrowserException {
        try {
            return reply.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            reply.cancel(false);
            throw new BrowserException(BrowserException.Reason.TIMEOUT, method + " was interrupted", e);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            if (cause instanceof TimeoutException) {
                throw new BrowserException(
                        BrowserException.Reason.TIMEOUT,
                        method + " had no answer in " + within.toMillis() + " ms",
                        cause);
            }
            if (cause instanceof CdpConnection.Closed) {
                throw new BrowserException(BrowserException.Reason.EXITED, String.valueOf(cause.getMessage()), cause);
            }
            throw new BrowserException(BrowserException.Reason.PROTOCOL, String.valueOf(cause.getMessage()), cause);
        }
    }

    /**
     * A browser event: a target that went (the page closed itself) closes its tab; a session that detached is attached
     * again on the tab's next call.
     */
    private void event(Running r, CdpConnection.Event e) {
        String targetId = e.params().path("targetId").asText("");
        if (targetId.isEmpty()) {
            return;
        }
        if ("Target.targetDestroyed".equals(e.method())) {
            CdpTab tab = r.tabs().remove(targetId);
            if (tab != null) {
                tab.markClosed();
            }
        } else if ("Target.detachedFromTarget".equals(e.method())) {
            CdpTab tab = r.tabs().get(targetId);
            if (tab != null) {
                tab.detached(e.params().path("sessionId").asText(""));
            }
        }
    }

    /** The run ended without {@link #close()}: whatever is left is ended, and the listeners hear why. */
    private void lost(Running r, String why) {
        if (!r.ended().compareAndSet(false, true)) {
            return; // closed on purpose, or already reported
        }
        stop(r);
        synchronized (this) {
            if (running == r) {
                running = null;
            }
        }
        String tail = r.process().outputTail();
        BrowserException exit =
                new BrowserException(BrowserException.Reason.EXITED, tail.isEmpty() ? why : why + ":\n" + tail);
        LOG.log(Level.INFO, "ADE browser: {0}", exit.detail());
        for (ExitListener l : exitListeners) {
            try {
                l.exited(r.number(), exit);
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "ADE browser: an exit listener failed", e);
            }
        }
    }

    /** Ends a run on purpose: no report. */
    private void end(Running r) {
        if (r.ended().compareAndSet(false, true)) {
            stop(r);
        }
    }

    private void stop(Running r) {
        List<ProcessHandle> tree = r.process().tree(); // before the kill: then the helpers are still its children
        synchronized (this) {
            ending = tree;
        }
        r.cdp().close();
        r.process().kill();
        for (CdpTab tab : List.copyOf(r.tabs().values())) {
            tab.markClosed();
        }
        r.tabs().clear();
    }

    /** Waits, up to {@link #END_WAIT}, for the last run's processes to be gone, so the profile is free again. */
    private synchronized void awaitEnded() throws BrowserException {
        long deadline = System.nanoTime() + END_WAIT.toNanos();
        for (ProcessHandle p : ending) {
            long left = deadline - System.nanoTime();
            if (left <= 0) {
                LOG.log(Level.INFO, "ADE browser: the last run had not ended in {0} s", END_WAIT.toSeconds());
                break;
            }
            try {
                p.onExit().get(left, TimeUnit.NANOSECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new BrowserException(BrowserException.Reason.TIMEOUT, "interrupted while the last run ended", e);
            } catch (ExecutionException | TimeoutException stillThere) {
                // the start says why, if it cannot use the profile
            }
        }
        ending = List.of();
    }

    private static String exitCode(ChromiumProcess process) {
        try {
            return String.valueOf(process.process().exitValue());
        } catch (IllegalThreadStateException running) {
            return "?";
        }
    }
}
