package com.editora.command;

import java.util.List;

/** Helpers for tests that need a key chord with no meaning of its own. */
public final class KeymapTestSupport {

    /** Unusual chords to try, in order; any of them may be taken by a later default binding. */
    private static final List<String> CANDIDATES =
            List.of("C-M-S-F11", "C-M-S-F12", "C-M-S-F7", "C-M-S-F8", "C-M-S-9", "C-M-S-0");

    private KeymapTestSupport() {}

    /**
     * A chord that no bundled keymap binds by default on either platform. Tests that bind a chord and then expect
     * it to be free again ask for one here instead of naming one, so a new default binding (as {@code C-M-9} became
     * the Preview pane's) moves the test to another chord instead of breaking it.
     */
    public static String unboundChord() {
        for (String chord : CANDIDATES) {
            if (KeymapManager.AVAILABLE.keySet().stream()
                    .noneMatch(name -> KeymapManager.defaults(name, false).containsKey(chord)
                            || KeymapManager.defaults(name, true).containsKey(chord))) {
                return chord;
            }
        }
        throw new AssertionError("every candidate chord is bound by some bundled keymap: " + CANDIDATES);
    }
}
