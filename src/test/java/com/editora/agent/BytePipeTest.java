package com.editora.agent;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import com.editora.testkit.Await;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BytePipeTest {

    private static byte[] readAll(BytePipe pipe) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        pipe.source.transferTo(out);
        return out.toByteArray();
    }

    @Test
    void bytesArriveInOrderAndTheRestIsReadAfterTheWriterCloses() throws Exception {
        BytePipe pipe = new BytePipe();
        pipe.sink.write("hello ".getBytes(StandardCharsets.UTF_8));
        pipe.sink.write('w');
        pipe.sink.write("orld".getBytes(StandardCharsets.UTF_8));
        pipe.sink.close();
        assertEquals("hello world", new String(readAll(pipe), StandardCharsets.UTF_8));
        assertEquals(-1, pipe.source.read(), "then end of stream, every time");
    }

    @Test
    void theBufferGrowsAndCompactsAcrossManyPartialReads() throws Exception {
        BytePipe pipe = new BytePipe();
        byte[] expected = new byte[100_000];
        for (int i = 0; i < expected.length; i++) {
            expected[i] = (byte) (i * 31);
        }
        ByteArrayOutputStream got = new ByteArrayOutputStream();
        byte[] chunk = new byte[777];
        for (int written = 0; written < expected.length; ) {
            int n = Math.min(5_000, expected.length - written);
            pipe.sink.write(expected, written, n);
            written += n;
            int r = pipe.source.read(chunk, 0, chunk.length); // read less than written: data shifts and grows
            got.write(chunk, 0, r);
        }
        pipe.sink.close();
        got.write(readAll(pipe));
        assertArrayEquals(expected, got.toByteArray());
    }

    @Test
    void aBlockedReaderWakesForTheNextWrite() throws Exception {
        BytePipe pipe = new BytePipe();
        CompletableFuture<Integer> read = CompletableFuture.supplyAsync(() -> {
            try {
                return pipe.source.read();
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        });
        pipe.sink.write(42);
        assertEquals(42, read.get(30, TimeUnit.SECONDS));
    }

    @Test
    void closingTheReaderFailsBothEndsAtOnce() throws Exception {
        BytePipe pipe = new BytePipe();
        pipe.sink.write(1);
        pipe.source.close();
        assertTrue(pipe.isReaderClosed());
        assertThrows(IOException.class, pipe.source::read, "a stopped agent's reads fail");
        assertThrows(IOException.class, () -> pipe.sink.write(2), "and so do writes to it");
    }

    @Test
    void closingTheReaderReleasesABlockedRead() throws Exception {
        BytePipe pipe = new BytePipe();
        CompletableFuture<Throwable> failure = new CompletableFuture<>();
        Thread reader = new Thread(() -> {
            try {
                pipe.source.read();
            } catch (IOException e) {
                failure.complete(e);
            }
        });
        reader.start();
        Await.until(() -> reader.getState() == Thread.State.WAITING, "the reader to block");
        pipe.source.close();
        assertTrue(failure.get(30, TimeUnit.SECONDS) instanceof IOException);
    }

    @Test
    void anInterruptedReadThrowsAndKeepsTheInterrupt() throws Exception {
        BytePipe pipe = new BytePipe();
        CompletableFuture<Boolean> interruptedAfter = new CompletableFuture<>();
        Thread reader = new Thread(() -> {
            try {
                pipe.source.read();
            } catch (InterruptedIOException e) {
                interruptedAfter.complete(Thread.currentThread().isInterrupted());
            } catch (IOException e) {
                interruptedAfter.completeExceptionally(e);
            }
        });
        reader.start();
        Await.until(() -> reader.getState() == Thread.State.WAITING, "the reader to block");
        reader.interrupt();
        assertTrue(interruptedAfter.get(30, TimeUnit.SECONDS));
    }

    @Test
    void writesAfterTheWriterClosedFail() throws Exception {
        BytePipe pipe = new BytePipe();
        pipe.sink.close();
        assertThrows(IOException.class, () -> pipe.sink.write(1));
    }
}
