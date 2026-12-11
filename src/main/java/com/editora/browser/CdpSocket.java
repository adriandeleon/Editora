package com.editora.browser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.jspecify.annotations.Nullable;

/**
 * The browser's DevTools WebSocket, through the JDK's own {@link HttpClient}: a {@link CdpConnection.Transport} that
 * sends one message at a time (the JDK's socket refuses a second send before the first is done), and puts a message
 * that came in several frames back together before {@link CdpConnection#received} reads it.
 */
final class CdpSocket implements CdpConnection.Transport, WebSocket.Listener {

    private final StringBuilder partial = new StringBuilder();
    private final Object sendLock = new Object();
    private @Nullable CdpConnection connection;
    private @Nullable WebSocket socket;
    /** The last send: the next one starts after it. */
    private CompletableFuture<?> sends = CompletableFuture.completedFuture(null);

    private CdpSocket() {}

    /** Opens {@code uri} with {@code client} and returns its connection, whose calls time out after {@code timeout}. */
    static CdpConnection connect(HttpClient client, URI uri, Duration timeout)
            throws InterruptedException, ExecutionException, TimeoutException {
        CdpSocket s = new CdpSocket();
        CdpConnection c = new CdpConnection(s, timeout);
        s.connection = c;
        s.socket = client.newWebSocketBuilder()
                .connectTimeout(timeout)
                .buildAsync(uri, s)
                .get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        return c;
    }

    @Override
    public void send(String text) {
        WebSocket ws = socket;
        if (ws == null || ws.isOutputClosed()) {
            throw new IllegalStateException("the DevTools socket is closed");
        }
        synchronized (sendLock) {
            sends = sends.handle((r, e) -> null).thenCompose(v -> ws.sendText(text, true));
        }
    }

    @Override
    public void close() {
        WebSocket ws = socket;
        if (ws != null) {
            ws.abort();
        }
    }

    @Override
    public void onOpen(WebSocket webSocket) {
        webSocket.request(1);
    }

    @Override
    public @Nullable CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
        partial.append(data);
        if (last) {
            String whole = partial.toString();
            partial.setLength(0);
            CdpConnection c = connection;
            if (c != null) {
                c.received(whole);
            }
        }
        webSocket.request(1);
        return null;
    }

    @Override
    public @Nullable CompletionStage<?> onBinary(WebSocket webSocket, ByteBuffer data, boolean last) {
        webSocket.request(1); // the protocol sends text only
        return null;
    }

    @Override
    public @Nullable CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
        closed("the DevTools socket closed (" + statusCode + (reason.isEmpty() ? "" : ", " + reason) + ")");
        return null;
    }

    @Override
    public void onError(WebSocket webSocket, Throwable error) {
        closed("the DevTools socket failed: " + error);
    }

    private void closed(String why) {
        CdpConnection c = connection;
        if (c != null) {
            c.closed(why);
        }
    }
}
