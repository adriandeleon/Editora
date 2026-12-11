package com.editora.browser;

import java.time.Duration;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * One target of a {@link CdpEngine}: its id, and the flattened session ({@code Target.attachToTarget} with {@code
 * flatten: true}) its page calls go through, attached on first use with the {@code Page} domain and its lifecycle
 * events on. A navigation waits for the {@code load} lifecycle event of its own loader, so an earlier page's load does
 * not end the wait; the tab closing, its session detaching or the browser going ends the wait at once, with {@link
 * BrowserException.Reason#EXITED}.
 */
final class CdpTab implements BrowserTab {

    private final CdpEngine engine;
    private final String targetId;
    private volatile @Nullable String session;
    private volatile boolean closed;
    /** The navigations waiting for their load now: ended at once when the tab or its session goes. */
    private final List<CompletableFuture<Void>> waits = new CopyOnWriteArrayList<>();

    /** The page's main frame, whose navigations {@link #onNavigated} reports; null until it is known. */
    private volatile @Nullable String mainFrame;

    /**
     * What stops the tab's frame listener, set by the first screencast and kept until the tab closes; null before. One
     * listener for every screencast of the tab, so no frame comes while none hears it.
     */
    private final AtomicReference<@Nullable Runnable> frameListener = new AtomicReference<>();

    /**
     * Guards the screencast's state below. The browser sends a frame only once those before it were acknowledged, and
     * counts that across a stop and a start, where an acknowledgement sent after the start is ignored: one frame left
     * unacknowledged stops the tab's frames for good. So every frame handed out is acknowledged before the next stop
     * or start, queued on the socket under this lock, ahead of it.
     */
    private final Object frameLock = new Object();

    /** Where the frames go; null while no screencast takes them, when a frame still on its way is acknowledged. */
    private @Nullable Consumer<Frame> frames; // guarded by frameLock

    /** The frames handed out and not yet acknowledged. */
    private final Set<Integer> unacked = new HashSet<>(); // guarded by frameLock

    /** Whether a screencast was started and not stopped. */
    private boolean casting; // guarded by frameLock

    CdpTab(CdpEngine engine, String targetId) {
        this.engine = engine;
        this.targetId = targetId;
    }

    @Override
    public String id() {
        return targetId;
    }

    @Override
    public void navigate(String url, Duration timeout) throws BrowserException {
        String s = session();
        long deadline = System.nanoTime() + timeout.toNanos();
        Set<String> loaded = ConcurrentHashMap.newKeySet();
        AtomicReference<@Nullable String> wanted = new AtomicReference<>();
        CompletableFuture<Void> done = new CompletableFuture<>();
        waits.add(done);
        if (closed) {
            ended("the tab " + targetId + " closed");
        }
        Runnable stop = engine.listen(e -> {
            if (!s.equals(e.sessionId())) {
                return;
            }
            switch (e.method()) {
                case "Page.lifecycleEvent" -> {
                    if ("load".equals(e.params().path("name").asText())) {
                        String loader = e.params().path("loaderId").asText("");
                        loaded.add(loader);
                        if (loader.equals(wanted.get())) {
                            done.complete(null);
                        }
                    }
                }
                case "Inspector.targetCrashed" ->
                    done.completeExceptionally(
                            new BrowserException(BrowserException.Reason.PAGE_FAILED, url + ": the page crashed"));
                default -> {
                    // not this wait's
                }
            }
        });
        try {
            ObjectNode go = engine.params();
            go.put("url", url);
            JsonNode nav = engine.call(s, "Page.navigate", go, timeout);
            String error = nav.path("errorText").asText("");
            if (!error.isEmpty()) {
                throw new BrowserException(BrowserException.Reason.PAGE_FAILED, url + ": " + error);
            }
            String loader = nav.path("loaderId").asText("");
            if (loader.isEmpty()) {
                return; // a same-document navigation (only the fragment changed): nothing loads
            }
            wanted.set(loader);
            if (loaded.contains(loader)) {
                return;
            }
            long left = deadline - System.nanoTime();
            try {
                done.get(Math.max(1, TimeUnit.NANOSECONDS.toMillis(left)), TimeUnit.MILLISECONDS);
            } catch (TimeoutException e) {
                throw new BrowserException(
                        BrowserException.Reason.TIMEOUT,
                        url + " did not finish loading in " + timeout.toMillis() + " ms",
                        e);
            } catch (ExecutionException e) {
                if (e.getCause() instanceof BrowserException b) {
                    throw b;
                }
                throw new BrowserException(BrowserException.Reason.PAGE_FAILED, url + ": " + e.getCause(), e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new BrowserException(BrowserException.Reason.TIMEOUT, url + ": interrupted", e);
            }
        } finally {
            stop.run();
            waits.removeIf(f -> f == done);
        }
    }

    @Override
    public String title() throws BrowserException {
        return info().path("title").asText("");
    }

    @Override
    public String url() throws BrowserException {
        return info().path("url").asText("");
    }

    @Override
    public boolean closed() {
        return closed;
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        ended("the tab " + targetId + " closed");
        engine.forget(targetId);
        try {
            ObjectNode which = engine.params();
            which.put("targetId", targetId);
            engine.call(null, "Target.closeTarget", which);
        } catch (BrowserException gone) {
            // the browser or the tab went first: closed either way
        }
    }

    /** The browser closed the target, or the browser went. */
    void markClosed() {
        closed = true;
        session = null;
        stopListening();
        ended("the tab " + targetId + " closed, or the browser went");
    }

    /** Session {@code sessionId} detached: the next call attaches again; a navigation waiting on it ends. */
    void detached(String sessionId) {
        if (sessionId.equals(session)) {
            session = null;
            ended("the tab " + targetId + " was detached");
        }
    }

    /** Ends the navigations waiting now: their load will never be heard. */
    private void ended(String why) {
        for (CompletableFuture<Void> w : waits) {
            w.completeExceptionally(new BrowserException(BrowserException.Reason.EXITED, why));
        }
    }

    /** The tab's session, attached (with {@code Page} and its lifecycle events on) when it has none. */
    synchronized String session() throws BrowserException {
        if (closed) {
            throw new BrowserException(BrowserException.Reason.EXITED, "the tab " + targetId + " is closed");
        }
        String s = session;
        if (s != null) {
            return s;
        }
        ObjectNode attach = engine.params();
        attach.put("targetId", targetId);
        attach.put("flatten", true);
        String id = engine.call(null, "Target.attachToTarget", attach)
                .path("sessionId")
                .asText("");
        if (id.isEmpty()) {
            throw new BrowserException(BrowserException.Reason.PROTOCOL, "Target.attachToTarget gave no sessionId");
        }
        engine.call(id, "Page.enable", null);
        ObjectNode lifecycle = engine.params();
        lifecycle.put("enabled", true);
        engine.call(id, "Page.setLifecycleEventsEnabled", lifecycle);
        mainFrame = engine.call(id, "Page.getFrameTree", null)
                .path("frameTree")
                .path("frame")
                .path("id")
                .asText(null);
        session = id;
        return id;
    }

    @Override
    public boolean go(int delta) throws BrowserException {
        String s = session();
        JsonNode history = engine.call(s, "Page.getNavigationHistory", null);
        JsonNode entries = history.path("entries");
        int at = history.path("currentIndex").asInt(-1) + delta;
        if (delta == 0 || at < 0 || at >= entries.size()) {
            return false;
        }
        ObjectNode entry = engine.params();
        entry.put("entryId", entries.get(at).path("id").asInt());
        engine.call(s, "Page.navigateToHistoryEntry", entry);
        return true;
    }

    @Override
    public void reload() throws BrowserException {
        engine.call(session(), "Page.reload", null);
    }

    @Override
    public void viewport(int width, int height, boolean mobile) throws BrowserException {
        String s = session();
        if (width <= 0 || height <= 0) {
            engine.call(s, "Emulation.clearDeviceMetricsOverride", null);
            return;
        }
        ObjectNode size = engine.params();
        size.put("width", width);
        size.put("height", height);
        size.put("deviceScaleFactor", 0); // the browser's own
        size.put("mobile", mobile);
        engine.call(s, "Emulation.setDeviceMetricsOverride", size);
    }

    @Override
    public void screencast(int maxWidth, int maxHeight, Consumer<Frame> to) throws BrowserException {
        String s = session();
        listenForFrames();
        stopCasting(s); // a screencast running is stopped first, every frame it handed out acknowledged
        ObjectNode start = engine.params();
        start.put("format", "jpeg");
        start.put("quality", 80);
        start.put("maxWidth", Math.max(1, maxWidth));
        start.put("maxHeight", Math.max(1, maxHeight));
        start.put("everyNthFrame", 1);
        synchronized (frameLock) {
            frames = to;
            casting = true;
        }
        try {
            engine.call(s, "Page.startScreencast", start);
        } catch (BrowserException e) {
            synchronized (frameLock) {
                if (frames == to) {
                    frames = null;
                }
            }
            throw e;
        }
    }

    /** Starts the tab's one frame listener, if it has none yet. */
    private synchronized void listenForFrames() throws BrowserException {
        if (frameListener.get() != null) {
            return;
        }
        frameListener.set(engine.listen(e -> {
            String s = session;
            if (!"Page.screencastFrame".equals(e.method()) || s == null || !s.equals(e.sessionId())) {
                return;
            }
            JsonNode p = e.params();
            int ack = p.path("sessionId").asInt();
            Consumer<Frame> to;
            synchronized (frameLock) {
                to = frames;
                if (to == null) {
                    sendAck(s, ack); // no one draws it: the next screencast must not wait on it
                    return;
                }
                unacked.add(ack);
            }
            JsonNode meta = p.path("metadata");
            to.accept(new Frame(
                    Base64.getDecoder().decode(p.path("data").asText("")),
                    ack,
                    meta.path("deviceWidth").asDouble(),
                    meta.path("deviceHeight").asDouble()));
        }));
    }

    @Override
    public void stopScreencast() {
        String s = session;
        if (s == null || closed) {
            synchronized (frameLock) {
                frames = null;
                unacked.clear();
                casting = false;
            }
            return;
        }
        try {
            stopCasting(s);
        } catch (BrowserException gone) {
            // the tab or the browser went: no frames either way
        }
    }

    /** Lets go of the frames' consumer, acknowledges every frame handed out, and stops a screencast that runs. */
    private void stopCasting(String s) throws BrowserException {
        boolean was;
        synchronized (frameLock) {
            frames = null;
            for (int ack : unacked) {
                sendAck(s, ack);
            }
            unacked.clear();
            was = casting;
            casting = false;
        }
        if (was) {
            engine.call(s, "Page.stopScreencast", null);
        }
    }

    /** Queues frame {@code ack}'s acknowledgement and returns at once: the connection's thread may be the caller. */
    private void sendAck(String s, int ack) {
        try {
            ObjectNode which = engine.params();
            which.put("sessionId", ack);
            engine.send(s, "Page.screencastFrameAck", which);
        } catch (BrowserException gone) {
            // the browser went with the frame
        }
    }

    /** Stops the frame listener, for good: the tab closed. */
    private void stopListening() {
        synchronized (frameLock) {
            frames = null;
            unacked.clear();
            casting = false;
        }
        Runnable stop = frameListener.getAndSet(null);
        if (stop != null) {
            stop.run();
        }
    }

    /** {@inheritDoc} Returns at once; nothing for a frame a stop or a restart already acknowledged. */
    @Override
    public void frameShown(int ack) {
        String s = session;
        if (s == null) {
            return;
        }
        synchronized (frameLock) {
            if (unacked.remove(ack)) {
                sendAck(s, ack);
            }
        }
    }

    @Override
    public void mouse(MouseEvent event) throws BrowserException {
        ObjectNode m = engine.params();
        m.put("type", event.action().cdp);
        m.put("x", event.x());
        m.put("y", event.y());
        m.put("button", event.button().cdp);
        m.put("buttons", event.buttons());
        m.put("clickCount", event.clicks());
        m.put("modifiers", event.modifiers());
        engine.call(session(), "Input.dispatchMouseEvent", m);
    }

    @Override
    public void wheel(double x, double y, double dx, double dy, int modifiers) throws BrowserException {
        ObjectNode w = engine.params();
        w.put("type", "mouseWheel");
        w.put("x", x);
        w.put("y", y);
        w.put("deltaX", dx);
        w.put("deltaY", dy);
        w.put("modifiers", modifiers);
        engine.call(session(), "Input.dispatchMouseEvent", w);
    }

    @Override
    public void key(KeyEvent event) throws BrowserException {
        ObjectNode k = engine.params();
        k.put("type", !event.down() ? "keyUp" : event.text().isEmpty() ? "rawKeyDown" : "keyDown");
        k.put("key", event.key());
        k.put("code", event.code());
        k.put("windowsVirtualKeyCode", event.keyCode());
        k.put("nativeVirtualKeyCode", event.keyCode());
        k.put("modifiers", event.modifiers());
        if (event.down() && !event.text().isEmpty()) {
            k.put("text", event.text());
            k.put("unmodifiedText", event.text());
        }
        engine.call(session(), "Input.dispatchKeyEvent", k);
    }

    @Override
    public void insertText(String text) throws BrowserException {
        ObjectNode t = engine.params();
        t.put("text", text);
        engine.call(session(), "Input.insertText", t);
    }

    @Override
    public void compose(String text, int selectionStart, int selectionEnd) throws BrowserException {
        ObjectNode c = engine.params();
        c.put("text", text);
        c.put("selectionStart", selectionStart);
        c.put("selectionEnd", selectionEnd);
        engine.call(session(), "Input.imeSetComposition", c);
    }

    @Override
    public String selection() throws BrowserException {
        ObjectNode e = engine.params();
        e.put("expression", "String(getSelection())"); // Editora's own read, never the agent's (no Runtime tool)
        e.put("returnByValue", true);
        return engine.call(session(), "Runtime.evaluate", e)
                .path("result")
                .path("value")
                .asText("");
    }

    @Override
    public Runnable onNavigated(Consumer<String> listener) throws BrowserException {
        return engine.listen(e -> {
            String s = session;
            if (s == null || !s.equals(e.sessionId())) {
                return;
            }
            JsonNode p = e.params();
            switch (e.method()) {
                case "Page.frameNavigated" -> {
                    JsonNode frame = p.path("frame");
                    if (!frame.has("parentId")) {
                        mainFrame = frame.path("id").asText(null);
                        listener.accept(frame.path("url").asText("")
                                + frame.path("urlFragment").asText(""));
                    }
                }
                case "Page.navigatedWithinDocument" -> {
                    String frame = p.path("frameId").asText("");
                    if (frame.equals(mainFrame)) {
                        listener.accept(p.path("url").asText(""));
                    }
                }
                default -> {
                    // not a navigation
                }
            }
        });
    }

    private JsonNode info() throws BrowserException {
        if (closed) {
            throw new BrowserException(BrowserException.Reason.EXITED, "the tab " + targetId + " is closed");
        }
        ObjectNode which = engine.params();
        which.put("targetId", targetId);
        return engine.call(null, "Target.getTargetInfo", which).path("targetInfo");
    }
}
