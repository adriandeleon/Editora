package com.editora.browser;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Predicate;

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

    /**
     * The tab's navigation rule ({@link #guard}) and who hears what it stopped; null while the tab has none. Kept so a
     * session attached again ({@link #detached}) turns it on again.
     */
    private volatile @Nullable Guard guard;

    /** What stops the guard's listener; null before the first {@link #guard}. */
    private final AtomicReference<@Nullable Runnable> guardListener = new AtomicReference<>();

    private record Guard(Predicate<String> allowed, Consumer<String> blocked) {}

    /** The {@link #watch}es open now: a navigation the guard stops ends their wait. */
    private final List<CompletableFuture<Void>> settling = new CopyOnWriteArrayList<>();

    /** The console and network, once something asked ({@link #log}); null before, when no such event is asked for. */
    private volatile @Nullable PageLog log;

    /** What stops the log's listener; null before the first {@link #log}. */
    private final AtomicReference<@Nullable Runnable> logListener = new AtomicReference<>();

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

    /**
     * Ends the navigations waiting now: their load will never be heard. A {@link #watch} settling after an action ends
     * too (normally: the tool's next read finds the tab gone and says so).
     */
    private void ended(String why) {
        for (CompletableFuture<Void> w : waits) {
            w.completeExceptionally(new BrowserException(BrowserException.Reason.EXITED, why));
        }
        settling.forEach(done -> done.complete(null));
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
        if (guard != null) {
            intercept(id); // a session attached again keeps the guard
        }
        session = id;
        PageLog kept = log;
        if (kept != null) { // a session attached again keeps the log; what the browser replays is not taken twice
            kept.reattached();
            recordLog(id);
        }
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

    /** The colour scheme set on the tab ({@link #colorScheme(String)}); null for the system's. */
    private volatile @Nullable String colorScheme;

    @Override
    public void colorScheme(@Nullable String scheme) throws BrowserException {
        ObjectNode media = engine.params();
        media.putArray("features")
                .addObject()
                .put("name", "prefers-color-scheme")
                .put("value", scheme == null ? "" : scheme); // empty: the browser's own
        engine.call(session(), "Emulation.setEmulatedMedia", media);
        colorScheme = scheme;
    }

    @Override
    public @Nullable String colorScheme() {
        return colorScheme;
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
        Runnable guarding = guardListener.getAndSet(null);
        if (guarding != null) {
            guarding.run();
        }
        Runnable logging = logListener.getAndSet(null);
        if (logging != null) {
            logging.run();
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
        m.put("button", button(event).cdp);
        m.put("buttons", event.buttons());
        m.put("clickCount", event.clicks());
        m.put("modifiers", event.modifiers());
        engine.call(session(), "Input.dispatchMouseEvent", m);
    }

    /**
     * The button the browser is told of: a move's held button (left first, then middle, then right), as a drag's moves
     * must name it. A move that names none is a hover to Chromium even with {@code buttons} set: the page's scrollbar
     * ignored its drag, so the preview's scrollbar could not be dragged.
     */
    static Button button(MouseEvent event) {
        if (event.action() != MouseAction.MOVED || event.button() != Button.NONE) {
            return event.button();
        }
        for (Button held : List.of(Button.LEFT, Button.MIDDLE, Button.RIGHT)) {
            if ((event.buttons() & held.bit) != 0) {
                return held;
            }
        }
        return Button.NONE;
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

    // --- B3: the agent's tools ---------------------------------------------------------------------------------------

    /** The roles left out of {@link #elements}: the text boxes inside a text node, and line breaks. */
    private static final Set<String> NOISE = Set.of("InlineTextBox", "LineBreak");

    /** The AX properties {@link #elements} reports, as a state when true and as {@code name=value} otherwise. */
    private static final Set<String> STATES = Set.of(
            "focused",
            "checked",
            "pressed",
            "selected",
            "expanded",
            "disabled",
            "required",
            "readonly",
            "invalid",
            "level",
            "modal",
            "multiselectable");

    @Override
    public List<Element> elements() throws BrowserException {
        JsonNode nodes =
                engine.call(session(), "Accessibility.getFullAXTree", null).path("nodes");
        Map<String, JsonNode> byId = new HashMap<>();
        for (JsonNode n : nodes) {
            byId.put(n.path("nodeId").asText(), n);
        }
        List<Element> out = new ArrayList<>();
        for (JsonNode n : nodes) {
            if (!n.hasNonNull("parentId")
                    || !byId.containsKey(n.path("parentId").asText())) {
                walk(n, 0, byId, out, new HashSet<>());
            }
        }
        return out;
    }

    /** Adds {@code n} (unless ignored) and its children, depth first. {@code seen} stops a cycle. */
    private static void walk(JsonNode n, int depth, Map<String, JsonNode> byId, List<Element> out, Set<String> seen) {
        if (!seen.add(n.path("nodeId").asText())) {
            return;
        }
        String role = n.path("role").path("value").asText("");
        boolean shown = !n.path("ignored").asBoolean(false) && !NOISE.contains(role);
        if (shown) {
            List<String> states = new ArrayList<>();
            for (JsonNode p : n.path("properties")) {
                String name = p.path("name").asText("");
                if (!STATES.contains(name)) {
                    continue;
                }
                JsonNode v = p.path("value").path("value");
                if (v.isBoolean()) {
                    if (v.asBoolean()) {
                        states.add(name);
                    }
                } else if (!v.isMissingNode() && !v.asText("").isEmpty() && !"false".equals(v.asText())) {
                    states.add(v.asText().equals("true") ? name : name + "=" + v.asText());
                }
            }
            out.add(new Element(
                    n.path("backendDOMNodeId").asInt(0),
                    role,
                    n.path("name").path("value").asText(""),
                    n.path("value").path("value").asText(""),
                    depth,
                    List.copyOf(states)));
        }
        for (JsonNode child : n.path("childIds")) {
            JsonNode c = byId.get(child.asText());
            if (c != null) {
                walk(c, shown ? depth + 1 : depth, byId, out, seen);
            }
        }
    }

    @Override
    public @Nullable Rect scrollTo(int ref) throws BrowserException {
        String s = session();
        ObjectNode node = engine.params();
        node.put("backendNodeId", ref);
        try {
            engine.call(s, "DOM.scrollIntoViewIfNeeded", node);
            JsonNode quads = engine.call(s, "DOM.getContentQuads", node).path("quads");
            for (JsonNode q : quads) {
                double minX = Double.MAX_VALUE;
                double minY = Double.MAX_VALUE;
                double maxX = -Double.MAX_VALUE;
                double maxY = -Double.MAX_VALUE;
                for (int i = 0; i + 1 < q.size(); i += 2) {
                    minX = Math.min(minX, q.get(i).asDouble());
                    maxX = Math.max(maxX, q.get(i).asDouble());
                    minY = Math.min(minY, q.get(i + 1).asDouble());
                    maxY = Math.max(maxY, q.get(i + 1).asDouble());
                }
                if (maxX - minX >= 1 && maxY - minY >= 1) {
                    return new Rect(minX, minY, maxX - minX, maxY - minY);
                }
            }
            return null;
        } catch (BrowserException e) {
            if (e.reason() == BrowserException.Reason.PROTOCOL) {
                return null; // no such node now, or none laid out
            }
            throw e;
        }
    }

    @Override
    public boolean focus(int ref) throws BrowserException {
        ObjectNode node = engine.params();
        node.put("backendNodeId", ref);
        try {
            engine.call(session(), "DOM.focus", node);
            return true;
        } catch (BrowserException e) {
            if (e.reason() == BrowserException.Reason.PROTOCOL) {
                return false;
            }
            throw e;
        }
    }

    @Override
    public boolean password(int ref) throws BrowserException {
        ObjectNode node = engine.params();
        node.put("backendNodeId", ref);
        JsonNode described;
        try {
            described = engine.call(session(), "DOM.describeNode", node).path("node");
        } catch (BrowserException e) {
            if (e.reason() == BrowserException.Reason.PROTOCOL) {
                return false;
            }
            throw e;
        }
        if (!"INPUT".equalsIgnoreCase(described.path("nodeName").asText(""))) {
            return false;
        }
        JsonNode attributes = described.path("attributes"); // name, value, name, value, ...
        for (int i = 0; i + 1 < attributes.size(); i += 2) {
            if ("type".equalsIgnoreCase(attributes.get(i).asText())
                    && "password".equals(attributes.get(i + 1).asText().strip().toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    @Override
    public Picture screenshot(@Nullable Rect clip, int maxSide) throws BrowserException {
        String s = session();
        JsonNode metrics = engine.call(s, "Page.getLayoutMetrics", null);
        JsonNode viewport = metrics.path("cssVisualViewport");
        double pageX = viewport.path("pageX").asDouble();
        double pageY = viewport.path("pageY").asDouble();
        Rect area = clip != null
                ? clip
                : new Rect(
                        0,
                        0,
                        viewport.path("clientWidth").asDouble(),
                        viewport.path("clientHeight").asDouble());
        double longer = Math.max(1, Math.max(area.width(), area.height()));
        double scale = Math.min(1, Math.max(1, maxSide) / longer);
        ObjectNode shot = engine.params();
        shot.put("format", "png");
        ObjectNode c = shot.putObject("clip");
        c.put("x", area.x() + pageX); // the clip is in page coordinates, the box in the viewport's
        c.put("y", area.y() + pageY);
        c.put("width", Math.max(1, area.width()));
        c.put("height", Math.max(1, area.height()));
        c.put("scale", scale);
        byte[] png = Base64.getDecoder()
                .decode(engine.call(s, "Page.captureScreenshot", shot)
                        .path("data")
                        .asText(""));
        return new Picture(png, (int) Math.max(1, Math.round(area.width() * scale)), (int)
                Math.max(1, Math.round(area.height() * scale)));
    }

    @Override
    public void guard(Predicate<String> allowed, Consumer<String> blocked) throws BrowserException {
        String s = session();
        boolean first = guard == null;
        guard = new Guard(allowed, blocked);
        listenForGuard();
        if (first) {
            intercept(s);
        }
    }

    @Override
    public boolean selectAll(int ref) throws BrowserException {
        String s = session();
        ObjectNode node = engine.params();
        node.put("backendNodeId", ref);
        String object;
        try {
            object = engine.call(s, "DOM.resolveNode", node)
                    .path("object")
                    .path("objectId")
                    .asText("");
        } catch (BrowserException e) {
            if (e.reason() == BrowserException.Reason.PROTOCOL) {
                return false;
            }
            throw e;
        }
        if (object.isEmpty()) {
            return false;
        }
        ObjectNode call = engine.params();
        call.put("objectId", object);
        // Editora's own script, never the agent's (there is no tool that runs one): a field's select(), else the
        // editing host's select-all.
        call.put(
                "functionDeclaration",
                "function(){this.focus();if(typeof this.select==='function'){this.select();}"
                        + "else{document.execCommand('selectAll');}}");
        engine.call(s, "Runtime.callFunctionOn", call);
        return true;
    }

    @Override
    public Watch watch() throws BrowserException {
        String s = session();
        CompletableFuture<Void> started = new CompletableFuture<>();
        CompletableFuture<Void> done = new CompletableFuture<>();
        settling.add(done);
        Runnable stop = engine.listen(e -> {
            if (!s.equals(e.sessionId())) {
                return;
            }
            JsonNode p = e.params();
            String frame = p.path("frameId").asText("");
            String main = mainFrame;
            boolean mainFrameEvent = frame.isEmpty() || frame.equals(main) || frame.equals(targetId);
            switch (e.method()) {
                case "Page.frameRequestedNavigation", "Page.frameStartedLoading" -> {
                    if (mainFrameEvent) {
                        started.complete(null);
                    }
                }
                case "Page.frameStoppedLoading", "Page.navigatedWithinDocument" -> {
                    if (mainFrameEvent) {
                        started.complete(null);
                        done.complete(null);
                    }
                }
                case "Page.loadEventFired" -> done.complete(null);
                default -> {
                    // not a navigation's
                }
            }
        });
        return new Watch() {
            @Override
            public boolean settle(Duration start, Duration load) throws InterruptedException {
                try {
                    CompletableFuture.anyOf(started, done).get(Math.max(1, start.toMillis()), TimeUnit.MILLISECONDS);
                } catch (TimeoutException | ExecutionException quiet) {
                    return false; // nothing started (the futures only ever complete normally)
                }
                try {
                    done.get(Math.max(1, load.toMillis()), TimeUnit.MILLISECONDS);
                } catch (TimeoutException | ExecutionException stillLoading) {
                    // still loading: the agent reads what is there
                }
                return true;
            }

            @Override
            public void close() {
                settling.removeIf(f -> f == done);
                stop.run();
            }
        };
    }

    // --- B4: console and network ------------------------------------------------------------------------------------

    @Override
    public synchronized PageLog log() throws BrowserException {
        PageLog kept = log;
        if (kept != null) {
            return kept;
        }
        String s = session();
        PageLog made = new PageLog();
        log = made; // before the domains go on: the messages the browser replays as they do are this log's
        listenForLog();
        try {
            recordLog(s);
        } catch (BrowserException e) {
            log = null;
            throw e;
        }
        return made;
    }

    @Override
    public @Nullable PageLog loggedSoFar() {
        return log;
    }

    /**
     * Turns on session {@code s}'s console and network events. {@code Runtime.enable} has the browser replay the
     * console messages of the page it shows. The network keeps no response bodies for Editora ({@code
     * maxTotalBufferSize} 0: the tools report none), and sends no request bodies.
     */
    private void recordLog(String s) throws BrowserException {
        engine.call(s, "Runtime.enable", null);
        engine.call(s, "Log.enable", null);
        ObjectNode network = engine.params();
        network.put("maxTotalBufferSize", 0);
        network.put("maxResourceBufferSize", 0);
        network.put("maxPostDataSize", 0);
        engine.call(s, "Network.enable", network);
    }

    /** Starts the log's one listener, if it has none yet. */
    private void listenForLog() throws BrowserException {
        if (logListener.get() != null) {
            return;
        }
        logListener.set(engine.listen(e -> {
            if (!CdpLogEvents.wanted(e.method())) {
                return;
            }
            PageLog l = log;
            String s = session;
            if (l != null && s != null && s.equals(e.sessionId())) {
                CdpLogEvents.apply(l, targetId, e.method(), e.params());
            }
        }));
    }

    /** Asks session {@code s} to pause every document request, for the guard to let through or stop. */
    private void intercept(String s) throws BrowserException {
        ObjectNode fetch = engine.params();
        ObjectNode pattern = fetch.putArray("patterns").addObject();
        pattern.put("urlPattern", "*");
        pattern.put("resourceType", "Document");
        pattern.put("requestStage", "Request");
        engine.call(s, "Fetch.enable", fetch);
    }

    /** Starts the guard's one listener, if it has none yet. */
    private synchronized void listenForGuard() throws BrowserException {
        if (guardListener.get() != null) {
            return;
        }
        guardListener.set(engine.listen(e -> {
            Guard g = guard;
            if (g == null) {
                return;
            }
            String s = session;
            if ("Target.targetCreated".equals(e.method())) {
                JsonNode info = e.params().path("targetInfo");
                if (targetId.equals(info.path("openerId").asText(""))) {
                    String url = info.path("url").asText("");
                    ObjectNode which = params();
                    if (which != null) {
                        which.put("targetId", info.path("targetId").asText(""));
                        engine.send(null, "Target.closeTarget", which); // a window the page opened
                    }
                    // Made blank, its address comes after: say what it was where it is known.
                    g.blocked()
                            .accept(
                                    url.isEmpty() || url.equals("about:blank")
                                            ? "a new window"
                                            : url + " in a new window");
                }
                return;
            }
            if (!"Fetch.requestPaused".equals(e.method()) || s == null || !s.equals(e.sessionId())) {
                return;
            }
            JsonNode p = e.params();
            String url = p.path("request").path("url").asText("");
            String frame = p.path("frameId").asText("");
            String main = mainFrame;
            boolean mainFrameDocument = main == null || main.equals(frame) || targetId.equals(frame);
            ObjectNode answer = params();
            if (answer == null) {
                return;
            }
            answer.put("requestId", p.path("requestId").asText(""));
            if (mainFrameDocument && !g.allowed().test(url)) {
                answer.put("errorReason", "Aborted"); // aborted, not failed: no error page, the page stays
                engine.send(s, "Fetch.failRequest", answer);
                g.blocked().accept(url);
                settling.forEach(done -> done.complete(null));
            } else {
                engine.send(s, "Fetch.continueRequest", answer);
            }
        }));
    }

    /** A new params object, or null when the browser went (an event listener's answer is then moot). */
    private @Nullable ObjectNode params() {
        try {
            return engine.params();
        } catch (BrowserException gone) {
            return null;
        }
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
