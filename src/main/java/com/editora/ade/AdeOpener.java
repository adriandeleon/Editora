package com.editora.ade;

import java.nio.file.Path;
import java.util.function.Consumer;

import javafx.stage.Stage;

import com.editora.command.KeymapManager;
import com.editora.config.SharedConfig;
import com.editora.ui.AdeWindow;
import com.editora.ui.AdeWindowOpener;
import org.jspecify.annotations.Nullable;

/**
 * The {@link AdeWindowOpener} service: opens an {@link AdeController}. Registered in {@code module-info.java} and in
 * {@code META-INF/services}; {@code ui.AdeWindows} finds it there, so {@code ui} never names this package.
 */
public final class AdeOpener implements AdeWindowOpener {

    /** For {@link java.util.ServiceLoader}. */
    public AdeOpener() {}

    @Override
    public AdeWindow open(
            AdeWindow.Host host,
            SharedConfig shared,
            KeymapManager keymap,
            Stage stage,
            @Nullable Path project,
            Consumer<Stage> decorate) {
        return AdeController.open(host, shared, keymap, stage, project, decorate);
    }
}
