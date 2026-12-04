package com.editora.collab;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

/**
 * A link between two participants in one process: every frame is handed to the other end through
 * {@code delivery} — {@code Platform::runLater} for two editors, so a frame arrives on a later turn of the FX
 * thread, as it would from a socket, never inside the sender's own edit. Frames still go through the codec, so
 * the wire format is exercised as it will be over the network.
 *
 * <p>Single-threaded: both ends are used from the thread {@code delivery} runs on.
 */
public final class InMemoryLink implements CollabLink {

    /** Both ends of one link. */
    public record Pair(InMemoryLink a, InMemoryLink b) {}

    private final Executor delivery;
    private final ArrayDeque<String> held = new ArrayDeque<>();
    private final List<Runnable> onClose = new ArrayList<>();
    private @Nullable InMemoryLink other;
    private @Nullable Consumer<String> receiver;
    private boolean open = true;

    private InMemoryLink(Executor delivery) {
        this.delivery = delivery;
    }

    /** Two joined ends; each delivers to the other through {@code delivery}. */
    public static Pair pair(Executor delivery) {
        InMemoryLink a = new InMemoryLink(delivery);
        InMemoryLink b = new InMemoryLink(delivery);
        a.other = b;
        b.other = a;
        return new Pair(a, b);
    }

    @Override
    public void send(String frame) {
        InMemoryLink to = other;
        if (!open || to == null) {
            return;
        }
        delivery.execute(() -> to.arrive(frame));
    }

    private void arrive(String frame) {
        if (!open) {
            return;
        }
        if (receiver == null) {
            held.addLast(frame);
        } else {
            receiver.accept(frame);
        }
    }

    @Override
    public void onReceive(Consumer<String> receiver) {
        this.receiver = receiver;
        while (open && !held.isEmpty()) {
            receiver.accept(held.removeFirst());
        }
    }

    @Override
    public void onClose(Runnable closed) {
        onClose.add(closed);
    }

    @Override
    public void close() {
        if (!open) {
            return;
        }
        shut();
        InMemoryLink to = other;
        if (to != null) {
            delivery.execute(to::shut); // after the frames already on their way
        }
    }

    private void shut() {
        if (!open) {
            return;
        }
        open = false;
        held.clear();
        for (Runnable r : List.copyOf(onClose)) {
            r.run();
        }
    }

    @Override
    public boolean isOpen() {
        return open;
    }
}
