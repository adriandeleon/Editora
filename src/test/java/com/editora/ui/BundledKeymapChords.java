package com.editora.ui;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.editora.command.KeymapManager;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A test that puts its own command on a chord needs a chord no bundled keymap binds, or a new default binding
 * (as {@code C-M-9} became the Preview pane's) turns its assertions into confusing ones. This checks the
 * precondition up front, so the next new binding names the chord and the keymap that took it.
 */
final class BundledKeymapChords {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private BundledKeymapChords() {}

    /** Fails, naming the keymaps and commands, when any bundled keymap (base or macOS variant) binds {@code chord}. */
    static void assertFreeInEveryBundledKeymap(String chord) {
        List<String> takenBy = new ArrayList<>();
        int read = 0;
        for (String id : KeymapManager.AVAILABLE.keySet()) {
            for (String resource : List.of(id + ".json", id + ".mac.json")) {
                Map<String, String> bindings = load("/com/editora/keymaps/" + resource);
                if (bindings == null) {
                    assertTrue(resource.endsWith(".mac.json"), "missing bundled keymap " + resource);
                    continue;
                }
                read++;
                String command = bindings.get(chord);
                if (command != null) {
                    takenBy.add(resource + " → " + command);
                }
            }
        }
        assertTrue(read >= KeymapManager.AVAILABLE.size(), "read no bundled keymaps");
        assertTrue(
                takenBy.isEmpty(),
                () -> "the test needs " + chord + " free in every bundled keymap, but " + takenBy
                        + " binds it: pick another chord");
    }

    private static Map<String, String> load(String resource) {
        try (InputStream in = BundledKeymapChords.class.getResourceAsStream(resource)) {
            return in == null ? null : MAPPER.readValue(in, new TypeReference<Map<String, String>>() {});
        } catch (Exception e) {
            throw new IllegalStateException("failed to read " + resource, e);
        }
    }
}
