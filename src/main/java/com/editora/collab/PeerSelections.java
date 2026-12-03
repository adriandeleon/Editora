package com.editora.collab;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** The other participants' selections, kept in one document's terms: every edit applied there moves them. */
final class PeerSelections {

    private final Map<String, Selection> byPeer = new LinkedHashMap<>();

    void put(String peer, Selection selection) {
        byPeer.put(peer, selection);
    }

    void remove(String peer) {
        byPeer.remove(peer);
    }

    void clear() {
        byPeer.clear();
    }

    /** Carries every selection through {@code op}; one that no longer fits (it should always) is dropped. */
    void transform(TextOp op) {
        for (var it = byPeer.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if (e.getValue().fits(op.baseLength())) {
                e.setValue(e.getValue().transform(op));
            } else {
                it.remove();
            }
        }
    }

    Map<String, Selection> view() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(byPeer));
    }
}
