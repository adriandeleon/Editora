package com.editora.install;

import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;

import org.jspecify.annotations.Nullable;

/**
 * A download's body, watched: no byte for {@link #STALL_MILLIS} ends it (the request's own timeout ends once the
 * headers have arrived, so a stalled body used to hang the install, and every later one queued behind it, until
 * Editora was restarted), {@link #cancel} ends it at once, and each read is reported, throttled, as bytes so far
 * against the total when known (LSP/DAP review 2026-12-06, M18).
 */
final class GuardedDownload extends InputStream {

    /** How long a download may go without a byte before it is given up. */
    static long STALL_MILLIS = 60_000;

    /** How often progress is reported at most. */
    static long PROGRESS_MILLIS = 500;

    private static final ScheduledExecutorService WATCH = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "install-download-watch");
        t.setDaemon(true);
        return t;
    });

    /** Why a download ended early. */
    enum Ended {
        STALLED,
        CANCELLED
    }

    private final InputStream in;
    private final long total;
    private final BiConsumer<Long, Long> progress;
    private final ScheduledFuture<?> watch;
    private volatile long lastByteNanos = System.nanoTime();
    private volatile @Nullable Ended ended;
    private long done;
    /** When progress was last reported; the start, so a download that ends quickly reports none. */
    private long reportedNanos = System.nanoTime();

    GuardedDownload(InputStream in, long total, @Nullable BiConsumer<Long, Long> progress) {
        this.in = in;
        this.total = total;
        this.progress = progress == null ? (d, t) -> {} : progress;
        long period = Math.max(50, Math.min(5_000, STALL_MILLIS / 4));
        this.watch = WATCH.scheduleAtFixedRate(this::check, period, period, TimeUnit.MILLISECONDS);
    }

    private void check() {
        if (ended == null && System.nanoTime() - lastByteNanos > TimeUnit.MILLISECONDS.toNanos(STALL_MILLIS)) {
            end(Ended.STALLED);
        }
    }

    /** Ends the download from another thread: the read under way returns at once. */
    void cancel() {
        end(Ended.CANCELLED);
    }

    private void end(Ended why) {
        if (ended == null) {
            ended = why;
            try {
                in.close(); // unblocks the read under way
            } catch (IOException ignored) {
                // already closed
            }
        }
    }

    /** Why the download ended early, or null when it did not. */
    @Nullable
    Ended ended() {
        return ended;
    }

    @Override
    public int read() throws IOException {
        byte[] one = new byte[1];
        int n = read(one, 0, 1);
        return n < 0 ? -1 : one[0] & 0xff;
    }

    @Override
    public int read(byte[] b, int off, int len) throws IOException {
        if (ended != null) {
            throw new IOException("download " + ended.name().toLowerCase(java.util.Locale.ROOT));
        }
        int n;
        try {
            n = in.read(b, off, len);
        } catch (IOException e) {
            if (ended != null) {
                throw new IOException("download " + ended.name().toLowerCase(java.util.Locale.ROOT), e);
            }
            throw e;
        }
        if (ended != null) {
            throw new IOException("download " + ended.name().toLowerCase(java.util.Locale.ROOT));
        }
        if (n > 0) {
            lastByteNanos = System.nanoTime();
            done += n;
            if (lastByteNanos - reportedNanos > TimeUnit.MILLISECONDS.toNanos(PROGRESS_MILLIS)) {
                reportedNanos = lastByteNanos;
                progress.accept(done, total);
            }
        }
        return n;
    }

    @Override
    public void close() throws IOException {
        watch.cancel(false);
        in.close();
    }
}
