package com.editora.mcp;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * The server's notifications: the event streams agents hold open, and the watch that tells them when the resources
 * change. A legacy client holds a GET stream and subscribes with {@code resources/subscribe}; a modern one holds the
 * response of {@code subscriptions/listen}, which names what it wants and gets every notification tagged with that
 * request's id.
 *
 * <p>The watch runs only while a stream is open: once a second it asks the window for each open file's change stamp
 * (a number, no text) and, for a subscribed diagnostics or Git status resource, reads that resource. Nothing runs, and
 * nothing is asked of the FX thread, while no agent listens; the watch's thread ends with the last stream.
 */
final class McpNotifier {

    private static final Logger LOG = Logger.getLogger(McpNotifier.class.getName());

    /** How often the watch looks. */
    static final long WATCH_MILLIS = 1_000;

    /**
     * The resources that cost work to read (a {@code git status} process; every review thread's file) are read
     * once every this many looks, not every second (MCP review 2026-11-29, finding 9): a subscribed Git status ran
     * {@code git status} once a second, on the lane the user's own refreshes wait on.
     */
    static final int SLOW_EVERY = 5;

    /** A comment line this often keeps an idle stream from being taken for a dead one. */
    static final long KEEP_ALIVE_MILLIS = 15_000;

    /**
     * How many notifications a stream may hold unsent. A client that stops reading fills it and is then dropped,
     * rather than growing the queue for good (MCP review 2026-11-29, finding 16); one that reads never comes near.
     */
    static final int QUEUE_LIMIT = 256;

    /**
     * How many legacy clients may hold subscriptions at once. Only a client that names a session and subscribes
     * without ever opening a stream keeps an entry past its stream, so the cap only bounds such leftovers.
     */
    static final int MAX_LEGACY_CLIENTS = 64;

    /** The legacy client that sends no {@code Mcp-Session-Id}: every such client shares it. */
    static final String ANONYMOUS = "";

    /** One open event stream and what it asked for. */
    final class Stream {
        private final BlockingQueue<ObjectNode> queue = new LinkedBlockingQueue<>(QUEUE_LIMIT);
        /** The {@code subscriptions/listen} request id (modern), or null for a legacy GET stream. */
        final @Nullable JsonNode subscriptionId;

        final boolean resourcesListChanged;
        /** The URIs it watches: a modern stream's own, or, for a legacy one, null (its client's subscriptions). */
        final @Nullable Set<String> uris;
        /** A legacy stream's client ({@code Mcp-Session-Id}, or {@link #ANONYMOUS}); null for a modern stream. */
        final @Nullable String client;
        /** What let the stream in (the server's token): a New Token closes the streams the old one opened. */
        final @Nullable Object credential;

        private volatile boolean closing;
        /** Dropped (it stopped reading): the pump is interrupted out of a write that may never return. */
        private volatile boolean dropped;
        /** The thread pumping this stream, while it does; guarded by this. */
        private @Nullable Thread pumpThread;

        Stream(
                @Nullable JsonNode subscriptionId,
                boolean resourcesListChanged,
                @Nullable Set<String> uris,
                @Nullable String client,
                @Nullable Object credential) {
            this.subscriptionId = subscriptionId;
            this.resourcesListChanged = resourcesListChanged;
            this.uris = uris;
            this.client = client;
            this.credential = credential;
        }

        Set<String> watched() {
            if (uris != null) {
                return uris;
            }
            Set<String> own = client == null ? null : legacySubscriptions.get(client);
            return own == null ? Set.of() : own;
        }

        /** TEST SEAM — the notifications waiting to be written. */
        int queuedForTest() {
            return queue.size();
        }

        void offer(ObjectNode notification) {
            if (!closing && !queue.offer(notification)) {
                drop(); // the client stopped reading: drop it rather than hold its notifications for good
            }
        }

        /**
         * Writes this stream's events to {@code out} until the client goes away or the server stops; {@code
         * last}, if any, is written before a stop (a modern stream's final response). Blocks the calling thread.
         */
        void pump(OutputStream out, @Nullable ObjectNode first, Supplier<@Nullable ObjectNode> last) {
            synchronized (this) {
                pumpThread = Thread.currentThread();
            }
            try {
                if (first != null) {
                    writeEvent(out, first);
                }
                while (!closing) {
                    ObjectNode next = queue.poll(KEEP_ALIVE_MILLIS, TimeUnit.MILLISECONDS);
                    if (closing) {
                        break;
                    }
                    if (next == null) {
                        out.write(": keep-alive\n\n".getBytes(StandardCharsets.UTF_8));
                        out.flush();
                    } else {
                        writeEvent(out, next);
                    }
                }
                ObjectNode end = dropped ? null : last.get();
                if (end != null) {
                    writeEvent(out, end);
                }
            } catch (IOException e) {
                // the client closed the stream (for a modern one that is the end of the subscription), or was dropped
            } catch (InterruptedException e) {
                if (!dropped) {
                    Thread.currentThread().interrupt();
                }
            } finally {
                synchronized (this) {
                    pumpThread = null;
                }
                if (dropped) {
                    Thread.interrupted(); // the drop's interrupt is not left for the pooled thread's next request
                }
                remove(this);
            }
        }

        private void close() {
            closing = true;
            queue.offer(mapper.createObjectNode()); // wakes the pump (a full queue wakes it anyway)
        }

        /** Ends a stream whose client stopped reading, even when its pump is stuck in a write. */
        private void drop() {
            dropped = true;
            closing = true;
            synchronized (this) {
                if (pumpThread != null) {
                    pumpThread.interrupt(); // an interruptible socket write closes the connection and returns
                }
            }
            LOG.fine("MCP event stream dropped: its client stopped reading");
        }
    }

    private final ObjectMapper mapper;
    private final Supplier<McpTools> tools;
    private final CopyOnWriteArrayList<Stream> streams = new CopyOnWriteArrayList<>();
    /** What a stream's end notifies ({@link #awaitNoStreams}). */
    private final Object streamsGone = new Object();
    /**
     * What legacy clients subscribed to with {@code resources/subscribe}, by client: its {@code Mcp-Session-Id}, or
     * {@link #ANONYMOUS}. A client's subscriptions go to its own streams only and end with its last stream (MCP
     * review 2026-11-29, finding 14): they were one shared set, sent to every stream and never cleared.
     */
    private final Map<String, Set<String>> legacySubscriptions = new ConcurrentHashMap<>();

    /** The watch, while a stream is open: made with the first and shut down with the last; guarded by this. */
    private @Nullable ScheduledExecutorService watch;

    /** The watch's thread, once one was made (a test checks that it ends). */
    private volatile @Nullable Thread watchThread;

    /** Serializes the looks: the scheduled ones, a test's, and a new watch's while an old one finishes its last. */
    private final Object lookLock = new Object();
    /** Bumped when the watch stops, so the next watch's first look starts from nothing seen. */
    private volatile long watchGeneration;

    /** The generation the look state below belongs to; guarded by {@link #lookLock}. */
    private long lookGeneration;

    /** What the watch saw last; guarded by {@link #lookLock}. */
    private @Nullable Set<String> lastUris;

    private final Map<String, String> lastStamps = new HashMap<>();

    /** The looks taken since the watch started; guarded by {@link #lookLock}. */
    private long looks;

    McpNotifier(ObjectMapper mapper, Supplier<McpTools> tools) {
        this.mapper = mapper;
        this.tools = tools;
    }

    /** Opens a modern stream; the watch starts with the first stream. */
    Stream open(
            @Nullable JsonNode subscriptionId,
            boolean resourcesListChanged,
            @Nullable Set<String> uris,
            @Nullable Object credential) {
        return add(new Stream(subscriptionId, resourcesListChanged, uris, null, credential), true);
    }

    /** Opens a legacy GET stream for {@code client} ({@link #client}); the watch starts with the first stream. */
    Stream openLegacy(String client, @Nullable Object credential) {
        return add(new Stream(null, true, null, client, credential), true);
    }

    /** TEST SEAM — a stream that is open without the watch: the test runs {@link #tick} itself. */
    Stream openWithoutWatchForTest(Set<String> uris) {
        return add(new Stream(null, false, uris, null, null), false);
    }

    /** TEST SEAM — a legacy stream of {@code client} that is open without the watch. */
    Stream openLegacyWithoutWatchForTest(String client) {
        return add(new Stream(null, true, null, client, null), false);
    }

    private Stream add(Stream s, boolean watching) {
        streams.add(s);
        if (watching) {
            startWatch();
        }
        return s;
    }

    /**
     * The legacy client a request comes from: its {@code Mcp-Session-Id} when that is one (1 to 128 visible ASCII
     * characters, as the transport asks), or {@link #ANONYMOUS}. Pure.
     */
    static String client(@Nullable String sessionId) {
        if (sessionId == null || sessionId.isEmpty() || sessionId.length() > 128) {
            return ANONYMOUS;
        }
        for (int i = 0; i < sessionId.length(); i++) {
            char c = sessionId.charAt(i);
            if (c < 0x21 || c > 0x7E) {
                return ANONYMOUS;
            }
        }
        return sessionId;
    }

    void subscribeLegacy(String client, String uri) {
        if (!legacySubscriptions.containsKey(client) && legacySubscriptions.size() >= MAX_LEGACY_CLIENTS) {
            // Clients that subscribed and never opened a stream: their subscriptions reach nobody.
            legacySubscriptions.keySet().removeIf(c -> !hasLegacyStream(c));
        }
        legacySubscriptions
                .computeIfAbsent(client, c -> ConcurrentHashMap.newKeySet())
                .add(uri);
    }

    void unsubscribeLegacy(String client, String uri) {
        legacySubscriptions.computeIfPresent(client, (c, uris) -> {
            uris.remove(uri);
            return uris.isEmpty() ? null : uris;
        });
    }

    /** TEST SEAM — what {@code client} is subscribed to. */
    Set<String> legacySubscriptionsForTest(String client) {
        return Set.copyOf(legacySubscriptions.getOrDefault(client, Set.of()));
    }

    private boolean hasLegacyStream(String client) {
        for (Stream s : streams) {
            if (client.equals(s.client)) {
                return true;
            }
        }
        return false;
    }

    int streamCount() {
        return streams.size();
    }

    /**
     * Waits until every stream has ended, at most {@code timeoutMillis}; true when none is left. A wait, not a spin
     * (MCP review 2026-11-29, finding 18): {@code stop()} spun on its thread for up to the whole second.
     */
    boolean awaitNoStreams(long timeoutMillis) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
        synchronized (streamsGone) {
            while (!streams.isEmpty()) {
                long left = deadline - System.nanoTime();
                if (left <= 0) {
                    return false;
                }
                TimeUnit.NANOSECONDS.timedWait(streamsGone, left);
            }
            return true;
        }
    }

    /** Ends every stream (each writes its final event) and stops the watch. */
    synchronized void closeAll() {
        for (Stream s : streams) {
            s.close();
        }
        shutdownWatch();
    }

    /** Ends the streams whose credential {@code stale} says no longer holds (MCP review 2026-11-29, finding 42). */
    void closeWhere(Predicate<@Nullable Object> stale) {
        for (Stream s : streams) {
            if (stale.test(s.credential)) {
                s.close();
            }
        }
    }

    /** Tells every stream that the resource list may have changed (the window behind the server changed). */
    void resourcesChanged() {
        for (Stream s : streams) {
            if (s.resourcesListChanged) {
                s.offer(notification(s, "notifications/resources/list_changed", null));
            }
        }
    }

    private void remove(Stream s) {
        streams.remove(s);
        if (s.client != null && !hasLegacyStream(s.client)) {
            legacySubscriptions.remove(s.client); // a client's subscriptions end with its last stream
        }
        if (streams.isEmpty()) {
            stopWatch();
        }
        synchronized (streamsGone) {
            streamsGone.notifyAll();
        }
    }

    private synchronized void startWatch() {
        if (watch == null) {
            ScheduledExecutorService w = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "mcp-watch");
                t.setDaemon(true);
                watchThread = t;
                return t;
            });
            w.scheduleWithFixedDelay(this::tick, 0, WATCH_MILLIS, TimeUnit.MILLISECONDS);
            watch = w;
        }
    }

    private synchronized void stopWatch() {
        if (streams.isEmpty()) {
            shutdownWatch();
        }
    }

    /**
     * Shuts the watch's executor down, so no idle {@code mcp-watch} thread outlives the streams (MCP review
     * 2026-11-29, finding 17: one leaked per server, and each MCP enable makes a server). A look under way ends first.
     */
    private synchronized void shutdownWatch() {
        if (watch != null) {
            watch.shutdown(); // the periodic look is cancelled; the thread ends after a look under way
            watch = null;
            watchGeneration++;
        }
    }

    /** TEST SEAM — the watch's thread, once one was made. */
    @Nullable
    Thread watchThreadForTest() {
        return watchThread;
    }

    /** One look: list changes and updates, to the streams that asked. Package-private for tests. */
    void tick() {
        if (streams.isEmpty()) {
            return;
        }
        synchronized (lookLock) {
            if (lookGeneration != watchGeneration) {
                lookGeneration = watchGeneration; // a new watch: nothing seen yet
                lastUris = null;
                lastStamps.clear();
                looks = 0;
            }
            look();
        }
    }

    private void look() {
        try {
            McpTools t = tools.get();
            Map<String, Long> stamps = t.bufferStamps();
            Set<String> uris = t.resourceUris(stamps);
            if (lastUris != null && !lastUris.equals(uris)) {
                resourcesChanged();
            }
            lastUris = uris;
            Set<String> watched = new TreeSet<>();
            for (Stream s : streams) {
                watched.addAll(s.watched());
            }
            lastStamps.keySet().retainAll(watched);
            boolean slowLook = looks++ % SLOW_EVERY == 0;
            for (String uri : watched) {
                if (!slowLook && slow(uri) && lastStamps.containsKey(uri)) {
                    continue; // read again at the next slow look
                }
                String stamp = t.resourceStamp(uri, stamps);
                String before = lastStamps.put(uri, stamp == null ? "" : stamp);
                if (before != null && !Objects.equals(before, stamp == null ? "" : stamp)) {
                    for (Stream s : streams) {
                        if (s.watched().contains(uri)) {
                            ObjectNode params = mapper.createObjectNode().put("uri", uri);
                            s.offer(notification(s, "notifications/resources/updated", params));
                        }
                    }
                }
            }
        } catch (RuntimeException e) {
            LOG.log(Level.FINE, "MCP resource watch failed", e); // a window closing mid-look: try again next time
        }
    }

    /** Whether {@code uri} costs work to read ({@link #SLOW_EVERY}). Pure. */
    static boolean slow(String uri) {
        return uri.equals(McpTools.GIT_STATUS_URI) || uri.equals(McpTools.REVIEWS_URI);
    }

    /** A notification for {@code s}: a modern stream's carry its subscription id in {@code _meta}. */
    ObjectNode notification(Stream s, String method, @Nullable ObjectNode params) {
        return McpProtocol.notification(mapper, method, params, s.subscriptionId);
    }

    private void writeEvent(OutputStream out, ObjectNode event) throws IOException {
        out.write(("data: " + mapper.writeValueAsString(event) + "\n\n").getBytes(StandardCharsets.UTF_8));
        out.flush();
    }
}
