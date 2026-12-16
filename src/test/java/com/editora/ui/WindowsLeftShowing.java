package com.editora.ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import javafx.application.Platform;
import javafx.stage.PopupWindow;
import javafx.stage.Stage;
import javafx.stage.Window;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

/**
 * Fails a test class that leaves a window showing, and hides it, so that the next class in the JVM starts with
 * the windows it found.
 *
 * <p>A window left showing stays in {@link Window#getWindows()} for the rest of the fork: it is laid out, styled
 * and drawn on every pulse that touches it, restyled by every theme or zoom change, and walked by every test that
 * looks at all windows. Three Editora windows {@code PaletteContextFxTest} never disposed tripled the scenes
 * {@code NamedControlsSweepFxTest} walked (6,200 to 18,300) on the CI shard that ran both, and the sweep's time
 * with them, until that shard ran into its step's limit (December 2026). Floating tool windows outlive their owner
 * too: JavaFX does not hide an owned stage when its owner closes ({@link FxWindowFixture#closeOwnedWindows}).
 *
 * <p>Registered for every class through {@code META-INF/services}; a class that never starts the toolkit costs
 * nothing.
 */
public final class WindowsLeftShowing implements BeforeAllCallback, AfterAllCallback {

    private static final ExtensionContext.Namespace NAMESPACE =
            ExtensionContext.Namespace.create(WindowsLeftShowing.class);

    /** Public, with a public constructor: the service loader makes it. */
    public WindowsLeftShowing() {}

    @Override
    public void beforeAll(ExtensionContext context) throws Exception {
        Set<Window> before = onFx(WindowsLeftShowing::showing);
        // Without a toolkit yet, nothing is showing: whatever shows by the end, this class showed.
        context.getStore(NAMESPACE).put(WindowsLeftShowing.class, before == null ? identitySet() : before);
    }

    @Override
    public void afterAll(ExtensionContext context) throws Exception {
        @SuppressWarnings("unchecked")
        Set<Window> before = context.getStore(NAMESPACE).get(WindowsLeftShowing.class, Set.class);
        if (before == null) {
            return;
        }
        List<String> left = onFx(() -> hideNew(before));
        if (left != null && !left.isEmpty()) {
            throw new AssertionError(context.getDisplayName() + " left " + left.size()
                    + " window(s) showing, hidden now: dispose each FxWindowFixture (try-with-resources) and close"
                    + " each Stage it shows, owned ones too (FxWindowFixture.closeOwnedWindows):\n  "
                    + String.join("\n  ", left));
        }
    }

    /** The windows showing now. On the FX thread. */
    private static Set<Window> showing() {
        Set<Window> out = identitySet();
        for (Window w : Window.getWindows()) {
            if (w.isShowing()) {
                out.add(w);
            }
        }
        return out;
    }

    /** Hides each window showing now that was not in {@code before}, the most deeply owned first; names them. */
    private static List<String> hideNew(Set<Window> before) {
        List<Window> added = new ArrayList<>();
        for (Window w : Window.getWindows()) {
            if (w.isShowing() && !before.contains(w)) {
                added.add(w);
            }
        }
        added.sort(Comparator.comparingInt(WindowsLeftShowing::depth).reversed());
        List<String> names = new ArrayList<>();
        for (Window w : added) {
            names.add(describe(w));
            try {
                w.hide();
            } catch (RuntimeException e) {
                names.add("  (hiding it threw " + e + ")");
            }
        }
        return names;
    }

    private static int depth(Window w) {
        int depth = 0;
        for (Window at = ownerOf(w); at != null; at = ownerOf(at)) {
            depth++;
        }
        return depth;
    }

    private static @Nullable Window ownerOf(Window w) {
        return w instanceof Stage s ? s.getOwner() : w instanceof PopupWindow p ? p.getOwnerWindow() : null;
    }

    private static String describe(Window w) {
        StringBuilder out = new StringBuilder(w.getClass().getSimpleName());
        if (w instanceof Stage stage && stage.getTitle() != null) {
            out.append(" '").append(stage.getTitle()).append('\'');
        }
        if (w.getScene() != null && w.getScene().getRoot() != null) {
            out.append(" showing a ")
                    .append(w.getScene().getRoot().getClass().getSimpleName())
                    .append(w.getScene().getRoot().getStyleClass());
        }
        if (ownerOf(w) != null) {
            out.append(", owned by ").append(describe(ownerOf(w)));
        }
        return out.toString();
    }

    private static Set<Window> identitySet() {
        return Collections.newSetFromMap(new IdentityHashMap<>());
    }

    /** {@code task}'s result from the FX thread; null when the toolkit has not been started in this JVM. */
    private static <T> @Nullable T onFx(Supplier<T> task) throws Exception {
        if (Platform.isFxApplicationThread()) {
            return task.get();
        }
        CompletableFuture<T> result = new CompletableFuture<>();
        try {
            Platform.runLater(() -> {
                try {
                    result.complete(task.get());
                } catch (Throwable t) {
                    result.completeExceptionally(t);
                }
            });
        } catch (IllegalStateException toolkitNotStarted) {
            return null;
        }
        return result.get(30, TimeUnit.SECONDS);
    }
}
