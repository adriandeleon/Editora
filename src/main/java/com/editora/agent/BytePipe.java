package com.editora.agent;

import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;

/**
 * A one-way, thread-safe byte pipe: whatever is written to {@link #sink} is read from {@link #source}, in order.
 * Unlike {@link java.io.PipedInputStream} it has no tie to the threads that use it (a piped stream reports a
 * "broken pipe" once the thread that last wrote has ended), and a write never blocks: the buffer grows up to
 * {@link #MAX_BUFFERED} and a write past that fails, as a stalled process pipe would.
 *
 * <p>Closing the sink ends the stream: the reader gets the buffered rest, then end of stream. Closing the source
 * makes every later read and write fail at once, which is how a stopped agent releases its peer.
 */
final class BytePipe {

    /** The most a reader may fall behind by before writes fail. */
    static final int MAX_BUFFERED = 64 * 1024 * 1024;

    private final Object lock = new Object();
    private byte[] buf = new byte[8192];
    private int head;
    private int count;
    private boolean writerClosed;
    private boolean readerClosed;

    /** Closes the reading end: every later read and write fails, and a blocked read is released. */
    void closeSource() {
        synchronized (lock) {
            readerClosed = true;
            count = 0;
            head = 0;
            lock.notifyAll();
        }
    }

    /** Closes the writing end: the reader gets what is buffered, then end of stream. */
    void closeSink() {
        synchronized (lock) {
            writerClosed = true;
            lock.notifyAll();
        }
    }

    /** Whether the reading end was closed (a stopped agent), as opposed to the stream simply ending. */
    boolean isReaderClosed() {
        synchronized (lock) {
            return readerClosed;
        }
    }

    final InputStream source = new InputStream() {
        @Override
        public int read() throws IOException {
            byte[] one = new byte[1];
            return read(one, 0, 1) < 0 ? -1 : one[0] & 0xff;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            java.util.Objects.checkFromIndexSize(off, len, b.length);
            if (len == 0) {
                return 0;
            }
            synchronized (lock) {
                while (count == 0 && !writerClosed && !readerClosed) {
                    try {
                        lock.wait();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new InterruptedIOException("Interrupted while reading the pipe");
                    }
                }
                if (readerClosed) {
                    throw new IOException("Pipe closed");
                }
                if (count == 0) {
                    return -1;
                }
                int n = Math.min(len, count);
                System.arraycopy(buf, head, b, off, n);
                head += n;
                count -= n;
                if (count == 0) {
                    head = 0;
                }
                return n;
            }
        }

        @Override
        public int available() {
            synchronized (lock) {
                return count;
            }
        }

        @Override
        public void close() {
            closeSource();
        }
    };

    final OutputStream sink = new OutputStream() {
        @Override
        public void write(int b) throws IOException {
            write(new byte[] {(byte) b}, 0, 1);
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            java.util.Objects.checkFromIndexSize(off, len, b.length);
            synchronized (lock) {
                if (writerClosed || readerClosed) {
                    throw new IOException("Pipe closed");
                }
                if (len > MAX_BUFFERED - count) {
                    throw new IOException("Pipe full: the reader is " + count + " bytes behind");
                }
                if (head + count + len > buf.length) {
                    byte[] target = count + len > buf.length
                            ? new byte[Math.min(MAX_BUFFERED, Math.max(buf.length * 2, count + len))]
                            : buf;
                    System.arraycopy(buf, head, target, 0, count);
                    buf = target;
                    head = 0;
                }
                System.arraycopy(b, off, buf, head + count, len);
                count += len;
                lock.notifyAll();
            }
        }

        @Override
        public void close() {
            closeSink();
        }
    };
}
