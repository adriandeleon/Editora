package com.editora.ui;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class PipedInputTest {

    private static final byte[] TEXT = "naïve\n".getBytes(StandardCharsets.UTF_8);

    @Test
    void aCommandThatHasEndedIsText() throws IOException {
        InputStream in = new ByteArrayInputStream(TEXT);
        PipedInput read = PipedInput.read(millis -> in, 60_000, 1000);
        assertEquals("naïve\n", read.text());
        assertNull(read.rest());
    }

    /** The pause falls inside the two bytes of ï: the log still starts with the whole character. */
    @Test
    void aCommandStillRunningIsFollowedFromItsFirstByte() throws IOException {
        InputStream first = new ByteArrayInputStream(TEXT, 0, 3);
        InputStream later = new ByteArrayInputStream(TEXT, 3, TEXT.length - 3);
        PipedInput read = PipedInput.read(
                millis -> {
                    if (millis == 0) {
                        return later;
                    }
                    if (first.available() == 0) {
                        throw new SocketTimeoutException();
                    }
                    return first;
                },
                60_000,
                1000);
        assertNull(read.text());
        assertNotNull(read.rest());
        assertEquals("naïve\n", new String(read.rest().readAllBytes(), StandardCharsets.UTF_8));
    }

    @Test
    void moreThanTheLimitIsFollowedToo() throws IOException {
        InputStream in = new ByteArrayInputStream(new byte[300_000]);
        PipedInput read = PipedInput.read(millis -> in, 60_000, 100_000);
        assertNull(read.text());
        assertNotNull(read.rest());
        assertEquals(300_000, read.rest().readAllBytes().length);
    }
}
