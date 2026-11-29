package com.editora.command;

import javafx.scene.input.KeyEvent;

/**
 * A modal layer in front of the keymap (Vim mode): {@link KeyDispatcher} offers it every key before the keymap sees
 * it. What it takes is consumed and goes no further; what it leaves is dispatched as usual. It is also asked about
 * the keys a keyboard macro replays, so a macro recorded in Vim's normal mode replays as one.
 */
public interface ModalKeys {

    /** A key press; true when the layer used it. */
    boolean pressed(KeyEvent event);

    /** A typed character (the press it came from was not used); true when the layer used it. */
    boolean typed(KeyEvent event);
}
