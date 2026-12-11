package com.editora.browser;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;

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
        session = id;
        return id;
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
