package com.editora.download;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.jspecify.annotations.Nullable;

/**
 * Bounded HTTPS downloads: the URL check and the capped, deadline-bound body read that plugin installs, Install's
 * tool downloads and the update check all use. A leaf package, so the packages that download need not depend on one
 * another for it.
 */
public final class Downloads {

    private Downloads() {}

    /** The message of the IOException a capped read throws at its deadline. */
    public static final String DEADLINE = "response not complete within ";

    /**
     * Reads an input stream fully but aborts if it exceeds {@code max} bytes, so a hostile/oversized HTTP
     * response can't exhaust memory. Throws {@link java.io.IOException} when the cap is exceeded.
     */
    public static byte[] readCapped(InputStream in, long max) throws IOException {
        return readCapped(in, max, null);
    }

    /** The exception {@link #readCapped} throws when the body is over its cap. */
    public static final class TooLargeException extends IOException {
        TooLargeException(long max) {
            super("response exceeds " + max + " bytes");
        }
    }

    /**
     * As {@link #readCapped(java.io.InputStream, long)}, and also aborts once {@code deadline} (null: none) has
     * passed since the read began. The JDK's request timeout ends when the headers arrive; a server that then
     * sends a byte every few seconds kept Browse "Fetching…" for minutes.
     *
     * <p>The deadline holds while a read is blocked too: a watchdog closes {@code in} when it passes, so a server
     * that sends its headers and then nothing at all ends in the same timeout instead of holding the single
     * worker — and with it every later Browse or install — for ever.
     */
    public static byte[] readCapped(InputStream in, long max, @Nullable Duration deadline) throws IOException {
        if (deadline == null) {
            return readCappedUntil(in, max, Long.MAX_VALUE, null, null);
        }
        long end = System.nanoTime() + deadline.toNanos();
        AtomicBoolean expired = new AtomicBoolean();
        ScheduledFuture<?> watchdog = Watchdog.TIMER.schedule(
                () -> {
                    expired.set(true);
                    try {
                        in.close(); // wakes a read blocked on a stalled server: it throws, or ends the stream
                    } catch (IOException | RuntimeException ignored) {
                        // closing is all it can do
                    }
                },
                Math.max(1, deadline.toNanos()),
                TimeUnit.NANOSECONDS);
        try {
            return readCappedUntil(in, max, end, deadline, expired);
        } catch (IOException e) {
            if (expired.get() && !(e instanceof TooLargeException)) {
                throw deadlinePassed(deadline);
            }
            throw e;
        } finally {
            watchdog.cancel(false);
        }
    }

    private static byte[] readCappedUntil(
            InputStream in, long max, long end, @Nullable Duration deadline, @Nullable AtomicBoolean expired)
            throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        long total = 0;
        int n;
        while ((n = in.read(buf)) > 0) {
            total += n;
            if (total > max) {
                throw new TooLargeException(max);
            }
            out.write(buf, 0, n);
            if (deadline != null && System.nanoTime() - end > 0) {
                throw deadlinePassed(deadline);
            }
        }
        if (deadline != null && expired != null && expired.get()) {
            throw deadlinePassed(deadline); // the watchdog's close ended the stream: what came is not all of it
        }
        return out.toByteArray();
    }

    private static IOException deadlinePassed(Duration deadline) {
        long ms = deadline.toMillis();
        return new IOException(DEADLINE + (ms < 1000 ? ms + " ms" : deadline.toSeconds() + " s"));
    }

    /** One daemon timer for every capped read's deadline; built by the first read that has one. */
    private static final class Watchdog {
        static final ScheduledThreadPoolExecutor TIMER = timer();

        private static ScheduledThreadPoolExecutor timer() {
            ScheduledThreadPoolExecutor t = new ScheduledThreadPoolExecutor(1, r -> {
                Thread th = new Thread(r, "capped-read-deadline");
                th.setDaemon(true);
                return th;
            });
            t.setRemoveOnCancelPolicy(true); // a read that ends in time leaves nothing queued
            return t;
        }
    }

    /** Whether {@code url} is a usable HTTPS address (a registry, a download). Pure — unit-tested. */
    public static boolean isHttps(@Nullable String url) {
        if (url == null) {
            return false;
        }
        String u = url.strip();
        if (!u.toLowerCase(Locale.ROOT).startsWith("https://")) {
            return false;
        }
        try {
            String host = URI.create(u).getHost(); // "https://not a url" and "https:///x" are not addresses
            return host != null && !host.isBlank();
        } catch (IllegalArgumentException notAUri) {
            return false;
        }
    }
}
