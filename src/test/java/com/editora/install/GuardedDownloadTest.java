package com.editora.install;

import java.io.IOException;
import java.io.InputStream;
import java.net.ConnectException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;

import com.editora.i18n.Messages;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A download that stops sending ends instead of hanging the installer for good, Cancel ends one at once, and its
 * progress is reported (LSP/DAP review 2026-12-06, M18); a connection that cannot be made is said as one (U11).
 */
class GuardedDownloadTest {

    private final long stallBefore = GuardedDownload.STALL_MILLIS;
    private final long progressBefore = GuardedDownload.PROGRESS_MILLIS;

    @AfterEach
    void restore() {
        GuardedDownload.STALL_MILLIS = stallBefore;
        GuardedDownload.PROGRESS_MILLIS = progressBefore;
    }

    /** A body that sends {@code first} and then nothing, until it is closed. */
    private static final class Silent extends InputStream {
        private final CountDownLatch closed = new CountDownLatch(1);
        private int left;

        Silent(int first) {
            left = first;
        }

        @Override
        public int read() throws IOException {
            if (left > 0) {
                left--;
                return 'x';
            }
            try {
                closed.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            throw new IOException("closed");
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            if (left > 0) {
                int n = Math.min(len, left);
                left -= n;
                return n;
            }
            read();
            return -1;
        }

        @Override
        public void close() {
            closed.countDown();
        }
    }

    @Test
    void aDownloadThatStopsSendingEndsAsStalled() {
        GuardedDownload.STALL_MILLIS = 300;
        var d = new GuardedDownload(new Silent(10), 100, null);
        var failure = assertThrows(IOException.class, () -> d.readAllBytes(), "it ends instead of waiting forever");
        assertEquals(GuardedDownload.Ended.STALLED, d.ended(), String.valueOf(failure));
    }

    @Test
    void cancelEndsADownloadAtOnce() throws Exception {
        var d = new GuardedDownload(new Silent(0), -1, null);
        var reader = new Thread(() -> {
            try {
                d.readAllBytes();
            } catch (IOException expected) {
                // the cancel
            }
        });
        reader.start();
        d.cancel();
        reader.join(10_000);
        assertFalse(reader.isAlive(), "the read under way returned");
        assertEquals(GuardedDownload.Ended.CANCELLED, d.ended());
    }

    @Test
    void aQuickDownloadReportsNoProgress() throws Exception {
        List<Long> seen = new CopyOnWriteArrayList<>();
        try (var d = new GuardedDownload(
                new java.io.ByteArrayInputStream(new byte[1024]), 1024, (done, total) -> seen.add(done))) {
            d.readAllBytes();
        }
        assertTrue(seen.isEmpty(), "over before the first report is due: no \"0.0 MB of 0.0 MB\" line");
    }

    @Test
    void progressIsReportedAgainstTheSize() throws Exception {
        GuardedDownload.PROGRESS_MILLIS = 0; // every read is due a report here
        List<Long> seen = new CopyOnWriteArrayList<>();
        var body = new java.io.ByteArrayInputStream(new byte[1024]);
        try (var d = new GuardedDownload(body, 1024, (done, total) -> {
            seen.add(done);
            assertEquals(1024L, total);
        })) {
            d.readAllBytes();
        }
        assertFalse(seen.isEmpty(), "the first read is reported");
        assertTrue(seen.get(0) > 0);
    }

    @Test
    void aConnectionThatCannotBeMadeIsSaidAsOne() {
        String said =
                InstallService.failureText(new IOException("wrapped", new ConnectException("Connection refused")));
        assertEquals(Messages.tr("install.error.unreachable", "Connection refused"), said);
        assertEquals("other", InstallService.failureText(new IllegalStateException("other")));
    }
}
