package com.editora.dap.jvm;

import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;

/**
 * A one-way byte pipe between two threads of this process: what is written to {@link #out()} is read from
 * {@link #in()}, in order. Closing either end ends the pipe: a reader then gets end-of-stream once the bytes
 * already written are read, and a writer an {@link IOException}.
 *
 * <p>{@link java.io.PipedInputStream} is not used: it fails a read with "Write end dead" once the thread that
 * last wrote has ended, and lsp4j writes from whichever thread sends.
 */
final class MemoryPipe {

    private byte[] buffer = new byte[8192];
    private int start;
    private int length;
    private boolean closed;

    private final InputStream in = new InputStream() {
        @Override
        public int read() throws IOException {
            byte[] one = new byte[1];
            int n = read(one, 0, 1);
            return n < 0 ? -1 : one[0] & 0xff;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            if (len == 0) {
                return 0;
            }
            synchronized (MemoryPipe.this) {
                while (length == 0 && !closed) {
                    try {
                        MemoryPipe.this.wait();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new InterruptedIOException("interrupted while reading the pipe");
                    }
                }
                if (length == 0) {
                    return -1;
                }
                int n = Math.min(len, length);
                int first = Math.min(n, buffer.length - start);
                System.arraycopy(buffer, start, b, off, first);
                System.arraycopy(buffer, 0, b, off + first, n - first);
                start = (start + n) % buffer.length;
                length -= n;
                return n;
            }
        }

        @Override
        public int available() {
            synchronized (MemoryPipe.this) {
                return length;
            }
        }

        @Override
        public void close() {
            MemoryPipe.this.close();
        }
    };

    private final OutputStream out = new OutputStream() {
        @Override
        public void write(int b) throws IOException {
            write(new byte[] {(byte) b}, 0, 1);
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            synchronized (MemoryPipe.this) {
                if (closed) {
                    throw new IOException("pipe closed");
                }
                if (length + len > buffer.length) {
                    byte[] bigger = new byte[Math.max(buffer.length * 2, length + len)];
                    int first = Math.min(length, buffer.length - start);
                    System.arraycopy(buffer, start, bigger, 0, first);
                    System.arraycopy(buffer, 0, bigger, first, length - first);
                    buffer = bigger;
                    start = 0;
                }
                int end = (start + length) % buffer.length;
                int first = Math.min(len, buffer.length - end);
                System.arraycopy(b, off, buffer, end, first);
                System.arraycopy(b, off + first, buffer, 0, len - first);
                length += len;
                MemoryPipe.this.notifyAll();
            }
        }

        @Override
        public void close() {
            MemoryPipe.this.close();
        }
    };

    InputStream in() {
        return in;
    }

    OutputStream out() {
        return out;
    }

    synchronized void close() {
        closed = true;
        notifyAll();
    }
}
