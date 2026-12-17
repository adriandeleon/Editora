package com.editora.mcp;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * MCP tasks: a {@code tools/call} that waits for the user ({@code propose_edit}, or {@code edit_buffer} while every
 * edit needs approval) answers at once with a task, and the client asks for the outcome later. So the wait is not
 * bound by a request timeout (the {@code editora mcp} relay's 5 minutes, or the client's own): the proposal waits
 * {@link McpBridge#TASK_PROPOSAL_WAIT_MILLIS} instead.
 *
 * <p>Both eras. In the <b>legacy</b> one (2025-11-25, experimental) the client asks per call ({@code params.task}),
 * the server says so in {@code capabilities.tasks} and each tool's {@code execution.taskSupport}, and
 * {@code tasks/get}, {@code tasks/result} (blocks until done), {@code tasks/list} and {@code tasks/cancel} follow. In
 * the <b>modern</b> one (2026-07-28) tasks are the {@value #EXTENSION} extension: a client that declares it in a
 * request's {@code _meta} may get a task back ({@code resultType: "task"}) where the server chooses, and polls
 * {@code tasks/get} (the result inlined once done); {@code tasks/update} and {@code tasks/cancel} answer an empty
 * acknowledgement.
 *
 * <p>Thread-safe. Each task runs on its own virtual thread; at most {@link #MAX_TASKS} are kept, and each is forgotten
 * once its time to live (from its creation) is over.
 */
final class McpTasks implements AutoCloseable {
    private static final Logger LOG = Logger.getLogger(McpTasks.class.getName());

    /** The legacy revision that has tasks. */
    static final String LEGACY_VERSION = "2025-11-25";

    /** The modern extension's name, in {@code capabilities.extensions} on both sides. */
    static final String EXTENSION = "io.modelcontextprotocol/tasks";

    /** Where a modern request carries the client's capabilities. */
    static final String META_CLIENT_CAPABILITIES = "io.modelcontextprotocol/clientCapabilities";

    /** The legacy {@code _meta} key that ties a message to its task. */
    static final String META_RELATED_TASK = "io.modelcontextprotocol/related-task";

    /** The modern error for a task method from a client that did not declare the extension. */
    static final int MISSING_CLIENT_CAPABILITY = -32021;

    /** The tools that may run as a task: those that wait for the user. */
    static final Set<String> TOOLS = Set.of(
            "propose_edit", "edit_buffer", "start_session", "rename_symbol", "apply_code_action", "format_buffer");

    /** How long a task is kept from its creation, at least: past the proposal's own wait, so its answer is read. */
    static final long MIN_TTL_MILLIS = McpBridge.TASK_PROPOSAL_WAIT_MILLIS + 10 * 60_000L;

    /** The longest time to live granted. */
    static final long MAX_TTL_MILLIS = 2 * 60 * 60_000L;

    /** How often a client is asked to poll. */
    static final long POLL_MILLIS = 2_000;

    /** How many tasks are kept; the oldest finished one goes first. */
    static final int MAX_TASKS = 64;

    /** A task's state on the wire. {@code input_required} is never used: a proposal asks the user in a tab. */
    enum Status {
        WORKING,
        COMPLETED,
        FAILED,
        CANCELLED;

        String wire() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        boolean terminal() {
            return this != WORKING;
        }
    }

    /** One task. The fields are read and written under the store's lock. */
    static final class Task {
        final String id;
        final long createdAt;
        final long ttl;
        long updatedAt;
        Status status = Status.WORKING;
        /** The tool's result once it answered (also when the task was cancelled meanwhile: then unused). */
        @Nullable
        ObjectNode result;
        /** Why the work failed, when it threw. */
        @Nullable
        String error;

        /** The call behind it: cancelled with the task, unless the user's answer has been acted on already. */
        @Nullable
        McpCall call;

        final CompletableFuture<Void> done = new CompletableFuture<>();

        Task(String id, long createdAt, long ttl) {
            this.id = id;
            this.createdAt = createdAt;
            this.updatedAt = createdAt;
            this.ttl = ttl;
        }
    }

    private final ObjectMapper m;
    private final LongSupplier clock;
    private final Map<String, Task> tasks = new LinkedHashMap<>();

    McpTasks(ObjectMapper m, LongSupplier clock) {
        this.m = m;
        this.clock = clock;
    }

    /** Whether a modern request's {@code _meta} declares the tasks extension. Pure. */
    static boolean declared(@Nullable JsonNode params) {
        JsonNode caps = params == null ? null : params.path("_meta").get(META_CLIENT_CAPABILITIES);
        return caps != null && caps.path("extensions").has(EXTENSION);
    }

    /** The time to live granted for a requested one (null: none asked), in milliseconds. Pure. */
    static long ttl(@Nullable Long requested) {
        long asked = requested == null || requested <= 0 ? MIN_TTL_MILLIS : requested;
        return Math.min(MAX_TTL_MILLIS, Math.max(MIN_TTL_MILLIS, asked));
    }

    /**
     * Starts {@code work} (a tool call; it answers a tool result) as a task, on its own virtual thread with
     * {@link McpBridge#IN_TASK} bound, and returns it at once.
     */
    Task start(Supplier<ObjectNode> work, @Nullable Long requestedTtl) {
        Task task;
        Thread thread;
        synchronized (this) {
            long now = clock.getAsLong();
            forgetExpired(now);
            makeRoom();
            Task t = new Task(UUID.randomUUID().toString(), now, ttl(requestedTtl));
            thread = Thread.ofVirtual().name("mcp-task").unstarted(() -> run(t, work));
            // The call exists before the task can be seen: a cancel at once interrupts it (it ran regardless).
            t.call = new McpCall(thread);
            tasks.put(t.id, t);
            task = t;
        }
        thread.start();
        return task;
    }

    private void run(Task t, Supplier<ObjectNode> work) {
        ObjectNode result = null;
        String error = null;
        McpCall call = callOf(t);
        try {
            result = ScopedValue.where(McpBridge.IN_TASK, Boolean.TRUE)
                    .where(McpBridge.CALL, call)
                    .call(work::get);
        } catch (RuntimeException e) {
            error = String.valueOf(e.getMessage());
        } catch (VirtualMachineError e) {
            throw e; // out of memory or stack: nothing here can recover, so the thread dies loudly (finally runs)
        } catch (Error e) {
            // Any other Error is the tool's failure, not the editor's: the task fails with it, and it is logged
            // here rather than thrown on to the virtual thread's uncaught-exception handler, which reports it a
            // second time to whatever is listening there (in tests, TestFX, which then fails an unrelated test).
            LOG.log(Level.WARNING, "An MCP task's tool failed", e);
        } finally {
            // An Error as well: the task ends (failed), and tasks/result is answered rather than waiting for good.
            if (result == null && error == null) {
                error = "The tool failed.";
            }
            call.finish();
            synchronized (this) {
                t.call = null;
                if (t.status == Status.WORKING) {
                    t.result = result;
                    t.error = result == null ? error : null;
                    t.status = result == null ? Status.FAILED : Status.COMPLETED;
                    t.updatedAt = clock.getAsLong();
                }
            }
            t.done.complete(null);
        }
    }

    private synchronized McpCall callOf(Task t) {
        return java.util.Objects.requireNonNull(t.call);
    }

    /** The task {@code id}, or null when there is none (never was, or forgotten). */
    synchronized @Nullable Task get(@Nullable String id) {
        forgetExpired(clock.getAsLong());
        return id == null ? null : tasks.get(id);
    }

    /** Every task kept, oldest first. */
    synchronized List<Task> list() {
        forgetExpired(clock.getAsLong());
        return new ArrayList<>(tasks.values());
    }

    /**
     * Cancels task {@code t}: it is {@code cancelled} at once, and its work is interrupted (a proposal's tab closes).
     * False when it had already ended, or when the user's answer is being acted on (an accepted edit is applied, and
     * the task ends with that outcome, which is what its result says).
     */
    synchronized boolean cancel(Task t) {
        if (t.status.terminal() || t.call == null || !t.call.cancel()) {
            return false;
        }
        t.status = Status.CANCELLED;
        t.updatedAt = clock.getAsLong();
        return true;
    }

    /** Waits until {@code t} has ended (or the calling thread is interrupted). */
    void await(Task t) throws InterruptedException {
        try {
            t.done.get();
        } catch (ExecutionException e) {
            // run() never completes it exceptionally
        }
    }

    /** Cancels every task still working: the server is stopping. */
    @Override
    public void close() {
        for (Task t : list()) {
            cancel(t);
        }
    }

    private void forgetExpired(long now) {
        Iterator<Task> it = tasks.values().iterator();
        while (it.hasNext()) {
            Task t = it.next();
            if (now - t.createdAt > t.ttl) {
                it.remove();
                if (!t.status.terminal() && t.call != null && t.call.cancel()) {
                    t.status = Status.CANCELLED;
                }
            }
        }
    }

    /** Below {@link #MAX_TASKS}: the oldest finished task goes, else the oldest one (cancelled). */
    private void makeRoom() {
        while (tasks.size() >= MAX_TASKS) {
            Task victim = tasks.values().stream()
                    .filter(t -> t.status.terminal())
                    .findFirst()
                    .orElse(tasks.values().iterator().next());
            tasks.remove(victim.id);
            if (!victim.status.terminal() && victim.call != null && victim.call.cancel()) {
                victim.status = Status.CANCELLED;
            }
        }
    }

    // --- the wire ---------------------------------------------------------------------------------

    /** Whether a tool result says it failed. */
    private static boolean isError(@Nullable ObjectNode result) {
        return result != null && result.path("isError").asBoolean(false);
    }

    /**
     * The task as a legacy {@code Task}: a tool result with {@code isError} makes it {@code failed} in this era.
     */
    synchronized ObjectNode legacyJson(Task t) {
        Status s = t.status == Status.COMPLETED && isError(t.result) ? Status.FAILED : t.status;
        ObjectNode o = common(t, s);
        o.put("ttl", t.ttl);
        o.put("pollInterval", POLL_MILLIS);
        return o;
    }

    /** {@code tools/call}'s legacy answer when it runs as a task: {@code {task: …}}. */
    ObjectNode legacyCreated(Task t) {
        ObjectNode r = m.createObjectNode();
        r.set("task", legacyJson(t));
        return r;
    }

    /**
     * The task as a modern {@code DetailedTask}: once {@code completed} with the tool's {@code result}, once
     * {@code failed} with the JSON-RPC {@code error}. A tool result with {@code isError} is {@code completed} here.
     */
    synchronized ObjectNode modernJson(Task t) {
        ObjectNode o = common(t, t.status);
        o.put("ttlMs", t.ttl);
        o.put("pollIntervalMs", POLL_MILLIS);
        if (t.status == Status.COMPLETED && t.result != null) {
            o.set("result", t.result.deepCopy());
        } else if (t.status == Status.FAILED) {
            ObjectNode err = o.putObject("error");
            err.put("code", JsonRpc.INTERNAL_ERROR);
            err.put("message", t.error == null ? "The tool failed." : t.error);
        }
        return o;
    }

    /** {@code tools/call}'s modern answer when it runs as a task: a {@code CreateTaskResult}. */
    synchronized ObjectNode modernCreated(Task t) {
        ObjectNode o = common(t, t.status);
        o.put("ttlMs", t.ttl);
        o.put("pollIntervalMs", POLL_MILLIS);
        return o;
    }

    private ObjectNode common(Task t, Status s) {
        ObjectNode o = m.createObjectNode();
        o.put("taskId", t.id);
        o.put("status", s.wire());
        o.put("statusMessage", statusMessage(s));
        o.put("createdAt", Instant.ofEpochMilli(t.createdAt).toString());
        o.put("lastUpdatedAt", Instant.ofEpochMilli(t.updatedAt).toString());
        return o;
    }

    private static String statusMessage(Status s) {
        return switch (s) {
            case WORKING -> "Waiting for the user's answer in the editor.";
            case COMPLETED -> "Done.";
            case FAILED -> "The tool failed.";
            case CANCELLED -> "Cancelled.";
        };
    }

    /**
     * {@code tasks/result}'s legacy answer for an ended task: the tool's result with the related-task {@code _meta};
     * a cancelled task's is a tool error saying so. Null when the work threw (the caller answers a JSON-RPC error).
     */
    synchronized @Nullable ObjectNode legacyResult(Task t) {
        ObjectNode r;
        if (t.status == Status.CANCELLED) {
            r = m.createObjectNode();
            r.putArray("content")
                    .addObject()
                    .put("type", "text")
                    .put("text", "The task was cancelled; nothing was changed.");
            r.put("isError", true);
        } else if (t.result == null) {
            return null;
        } else {
            r = t.result.deepCopy();
        }
        ObjectNode meta =
                r.has("_meta") && r.get("_meta").isObject() ? (ObjectNode) r.get("_meta") : r.putObject("_meta");
        meta.putObject(META_RELATED_TASK).put("taskId", t.id);
        return r;
    }

    /** Why task {@code t}'s work threw, for {@code tasks/result}'s error. */
    synchronized String failure(Task t) {
        return t.error == null ? "The tool failed." : t.error;
    }
}
