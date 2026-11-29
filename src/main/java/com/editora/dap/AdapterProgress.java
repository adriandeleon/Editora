package com.editora.dap;

import java.util.LinkedHashMap;
import java.util.Map;

import org.jspecify.annotations.Nullable;

/**
 * The debug adapter's long operations under way ({@code progressStart} / {@code progressUpdate} /
 * {@code progressEnd}: js-debug, CodeLLDB, Delve, netcoredbg loading symbols, building, attaching), and what the window
 * says of them: the latest one's title, message and percentage. Pure; one per session, FX thread.
 */
final class AdapterProgress {

    private record Op(
            String title, String message, @Nullable Integer percent) {}

    private final Map<String, Op> open = new LinkedHashMap<>();

    /**
     * Applies one event and answers what to say now: "Title — message (40%)" of the latest operation still under way,
     * null once none is. An update or an end for an id never started is ignored.
     */
    @Nullable
    String update(
            String id, @Nullable String title, @Nullable String message, @Nullable Integer percent, boolean ended) {
        if (ended) {
            open.remove(id);
        } else if (title != null) {
            open.remove(id); // a start again moves it last
            open.put(id, new Op(title, message == null ? "" : message, percent));
        } else {
            Op was = open.get(id);
            if (was != null) {
                open.put(id, new Op(was.title(), message == null ? was.message() : message, percent));
            }
        }
        return text();
    }

    /** What to say of the operations under way, or null when there are none. */
    @Nullable
    String text() {
        Op last = null;
        for (Op op : open.values()) {
            last = op;
        }
        if (last == null) {
            return null;
        }
        StringBuilder out = new StringBuilder(last.title());
        if (!last.message().isBlank()) {
            out.append(" — ").append(last.message());
        }
        if (last.percent() != null) {
            out.append(" (").append(last.percent()).append("%)");
        }
        return out.toString();
    }

    /** The session ended: nothing is under way any more. */
    void clear() {
        open.clear();
    }
}
