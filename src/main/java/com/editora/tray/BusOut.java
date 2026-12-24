package com.editora.tray;

import java.io.IOException;

/**
 * Where a D-Bus message body is written, value by value, as sd-bus's append calls take it. {@link SdBus.Out} writes
 * into a real message; a test writes into text, so the shapes {@link SniWire} writes are checked without a bus.
 */
interface BusOut {

    /** Opens a container: {@code a} (array), {@code r} (struct), {@code e} (dict entry) or {@code v} (variant). */
    void open(char type, String contents) throws IOException;

    /** Closes the container opened last. */
    void close() throws IOException;

    void string(String value) throws IOException;

    void objectPath(String value) throws IOException;

    void int32(int value) throws IOException;

    void uint32(int value) throws IOException;

    void bool(boolean value) throws IOException;

    /** An {@code ay}: the array of bytes in one piece. */
    void bytes(byte[] value) throws IOException;
}
