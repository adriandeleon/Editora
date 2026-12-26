package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import javafx.application.Platform;

/**
 * What the terminal is waiting for ({@code editora --wait}): each wait names the tabs or windows a launch opened, and
 * is answered once every one of them has been open and is open nowhere any more. Asked again after any tab or window
 * change, so a tab moved between editor groups, or a new file's tab taking over from the one its read failed in, does
 * not end a wait. FX thread.
 */
final class LaunchWaits {

    private static final class Wait {
        private final List<BooleanSupplier> notSeen;
        private final List<BooleanSupplier> open = new ArrayList<>();
        private final Consumer<Boolean> done;

        Wait(List<BooleanSupplier> parts, Consumer<Boolean> done) {
            this.notSeen = new ArrayList<>(parts);
            this.done = done;
        }

        /** Notes what is open now, so that it counts as closed when it is not open later. */
        void look() {
            notSeen.removeIf(part -> part.getAsBoolean() && open.add(part));
        }

        /** Whether everything has been opened and closed. */
        boolean over() {
            look();
            open.removeIf(part -> !part.getAsBoolean());
            return notSeen.isEmpty() && open.isEmpty();
        }
    }

    private final List<Wait> waits = new ArrayList<>();
    private boolean checkQueued;

    /** Answers {@code done} when all of {@code parts}, each telling whether its tab or window is open, have closed. */
    void add(List<BooleanSupplier> parts, Consumer<Boolean> done) {
        waits.add(new Wait(parts, done));
        changed();
    }

    /**
     * A tab or a window came or went. What has opened is noted at once: a key pressed while a window was being built
     * closes its tab before anything queued here runs, and a tab never seen open would be waited for forever. What has
     * closed is decided once the change has settled.
     */
    void changed() {
        waits.forEach(Wait::look);
        if (waits.isEmpty() || checkQueued) {
            return;
        }
        checkQueued = true;
        Platform.runLater(() -> {
            checkQueued = false;
            check();
        });
    }

    private void check() {
        for (Wait w : List.copyOf(waits)) {
            if (w.over() && waits.remove(w)) {
                w.done.accept(true);
            }
        }
    }

    /** The app quits, every unsaved file asked about: nothing is open any more. */
    void releaseAll() {
        List<Wait> left = List.copyOf(waits);
        waits.clear();
        left.forEach(w -> w.done.accept(true));
    }
}
