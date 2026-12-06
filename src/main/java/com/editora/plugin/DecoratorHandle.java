package com.editora.plugin;

import java.nio.file.Path;

/** A registered {@link Decorator}: asks it again, or takes it away. Every method may be called from any thread. */
public interface DecoratorHandle {

    /** Asks the decorator again about every file it applies to: the plugin's own data changed. */
    void refresh();

    /** Asks the decorator again about {@code file}, if it is open in this window. */
    void refresh(Path file);

    /** Removes the decorator and everything it drew. */
    void remove();
}
