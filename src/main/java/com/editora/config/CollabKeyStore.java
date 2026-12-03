package com.editora.config;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.jspecify.annotations.Nullable;

/**
 * Live collaboration, as the host: the guests' SSH keys this person has let in ({@code collab-keys.json}), so the
 * Admit prompt can say whether a key has been seen before, and the keys the host chose to remember are let in
 * without asking. Keyed by fingerprint ({@code SHA256:…}). Schema-versioned via
 * {@link com.editora.config.migration.ConfigSchema#COLLAB_KEYS}; an unreadable file falls back to nothing known
 * and nothing remembered, the safe direction.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class CollabKeyStore {

    public static final int SCHEMA_VERSION = 1;

    public int schemaVersion = SCHEMA_VERSION;

    /** Fingerprint → what is known about that key. */
    public Map<String, Key> keys = new LinkedHashMap<>();

    /** One guest key. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Key {
        /** The name the guest gave last time. */
        public String name = "";
        /** How many times it was let in. */
        public int admitted;
        /** Let in without asking, as an editor or (when {@link #viewer}) a viewer. */
        public boolean remembered;

        public boolean viewer;
        /** When it was last let in, epoch milliseconds. */
        public long lastSeen;
    }

    /** What is known about {@code fingerprint}, or null for a key never let in. */
    public @Nullable Key get(String fingerprint) {
        return keys.get(fingerprint);
    }

    /** Records that {@code fingerprint} was let in (and, when {@code remember}, is let in without asking). */
    public void admitted(String fingerprint, String name, boolean viewer, boolean remember, long now) {
        Key k = keys.computeIfAbsent(fingerprint, f -> new Key());
        k.name = name;
        k.admitted++;
        k.lastSeen = now;
        if (remember) {
            k.remembered = true;
            k.viewer = viewer;
        }
    }

    /** Stops letting {@code fingerprint} in without asking (Settings). */
    public void forget(String fingerprint) {
        Key k = keys.get(fingerprint);
        if (k != null) {
            k.remembered = false;
        }
    }

    /** The remembered keys' fingerprints, in the order first seen. */
    public List<String> remembered() {
        List<String> out = new ArrayList<>();
        keys.forEach((f, k) -> {
            if (k.remembered) {
                out.add(f);
            }
        });
        return out;
    }
}
