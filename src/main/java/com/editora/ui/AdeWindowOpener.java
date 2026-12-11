package com.editora.ui;

import java.nio.file.Path;
import java.util.function.Consumer;

import javafx.stage.Stage;

import com.editora.command.KeymapManager;
import com.editora.config.SharedConfig;
import org.jspecify.annotations.Nullable;

/**
 * Opens an ADE window: the service {@code com.editora.ade} provides and {@link AdeWindows} looks up with {@link
 * java.util.ServiceLoader} when the first ADE window is asked for. It is how {@code ui} makes a window whose class it
 * does not name (see {@link AdeWindow}). The provider is registered twice, and AdeWindowOpenerTest checks the two
 * agree: in {@code module-info.java} ({@code provides}, for a launch on the module path and the jlinked app) and in
 * {@code META-INF/services} (for a launch on the class path: the fat jar and the tests).
 */
public interface AdeWindowOpener {

    /**
     * Opens an ADE window on {@code stage}: its saved state is read on a thread of its own and the window is built and
     * shown on the FX thread when it lands. {@code project} (may be {@code null}) is the folder it opens on; {@code
     * decorate} gives the stage the app's icons.
     */
    AdeWindow open(
            AdeWindow.Host host,
            SharedConfig shared,
            KeymapManager keymap,
            Stage stage,
            @Nullable Path project,
            Consumer<Stage> decorate);
}
