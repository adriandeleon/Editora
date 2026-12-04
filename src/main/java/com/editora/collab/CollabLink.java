package com.editora.collab;

import java.util.function.Consumer;

/**
 * One end of a connection between two participants: text frames in order, each one {@link CollabCodec} message.
 * The network transport (phase 3) and {@link InMemoryLink} (two editors in one process) both implement it.
 *
 * <p>Frames are delivered in the order sent, on the owner's thread (the FX thread for an editor).
 */
public interface CollabLink {

    /** Sends a frame; does nothing once the link is closed. */
    void send(String frame);

    /** Where received frames go. Frames that arrive before this is set are held and handed over when it is. */
    void onReceive(Consumer<String> receiver);

    /** Runs once when the link closes, from either end. */
    void onClose(Runnable closed);

    /** Closes both ends. */
    void close();

    boolean isOpen();
}
