package com.editora.editor.markdown;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

import javafx.application.Platform;

import com.editora.markdown.MarkdownLint;
import com.editora.markdown.MarkdownLintOptions;
import org.jspecify.annotations.Nullable;

/**
 * Runs the pure {@link MarkdownLint} off the FX thread and posts results back via
 * {@link Platform#runLater}, mirroring {@code MermaidService.validate}. The scan is cheap, but a
 * single daemon executor + a generation guard keep the FX thread clean and drop stale results while
 * the user is typing in a large document.
 *
 * <p>The guard is <b>per requester</b>: a request only supersedes an earlier one from the same requester
 * (the same buffer, the same tool window). One counter for everyone meant that linting several buffers in
 * one tick — toggling a rule with a few Markdown tabs open — delivered only the last buffer's result and
 * left the others showing stale squiggles.
 */
public final class MarkdownLintService {

    private final ExecutorService exec = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "markdown-lint");
        t.setDaemon(true);
        return t;
    });

    private final AtomicLong gen = new AtomicLong();
    /** The latest request number of each requester; weak keys, so a closed buffer is not kept alive. */
    private final Map<Object, Long> latest = Collections.synchronizedMap(new WeakHashMap<>());

    /** Lints {@code source} off-thread; delivers diagnostics on the FX thread (latest request wins). */
    public void validate(String source, Consumer<List<MarkdownLint.Diagnostic>> onResult) {
        validate(source, Set.of(), onResult);
    }

    /** As {@link #validate(String, Consumer)} but with a set of rule codes to suppress. */
    public void validate(String source, Set<String> disabled, Consumer<List<MarkdownLint.Diagnostic>> onResult) {
        validate(this, source, disabled, onResult);
    }

    /**
     * Lints {@code source} for {@code requester}; the result is delivered unless the same requester has
     * asked again since. Requests from different requesters never cancel one another.
     */
    public void validate(
            Object requester, String source, Set<String> disabled, Consumer<List<MarkdownLint.Diagnostic>> onResult) {
        validate(requester, source, disabled, MarkdownLintOptions.DEFAULT, onResult);
    }

    /** As above, with the project's rule {@code options} (see {@link com.editora.markdown.MarkdownLintOptions}). */
    public void validate(
            Object requester,
            String source,
            Set<String> disabled,
            MarkdownLintOptions options,
            Consumer<List<MarkdownLint.Diagnostic>> onResult) {
        validate(requester, source, disabled, options, null, onResult);
    }

    /**
     * As above, also checking relative links against {@code targets} — asked on this service's thread, so it
     * may read the file system; {@code null} leaves the link-target rules silent.
     */
    public void validate(
            Object requester,
            String source,
            Set<String> disabled,
            MarkdownLintOptions options,
            MarkdownLint.@Nullable LinkTargets targets,
            Consumer<List<MarkdownLint.Diagnostic>> onResult) {
        Object key = requester == null ? this : requester;
        long mine = gen.incrementAndGet();
        latest.put(key, mine);
        Set<String> off = disabled == null ? Set.of() : Set.copyOf(disabled);
        if (exec.isShutdown()) {
            return; // the window closed: a lint asked by a look that answered late has nothing to report to
        }
        try {
            submit(key, mine, source, off, options, targets, onResult);
        } catch (java.util.concurrent.RejectedExecutionException closedMeanwhile) {
            // shut down between the check and the submit: as above (MainControllerWindowFxTest on macOS CI threw
            // this on the FX thread from a markdownlint config look that answered after its window closed)
        }
    }

    private void submit(
            Object key,
            long mine,
            String source,
            Set<String> off,
            MarkdownLintOptions options,
            MarkdownLint.@Nullable LinkTargets targets,
            Consumer<List<MarkdownLint.Diagnostic>> onResult) {
        exec.submit(() -> {
            if (!isLatest(key, mine)) {
                return; // superseded while queued: skip the scan as well as the delivery
            }
            List<MarkdownLint.Diagnostic> diags = MarkdownLint.lint(source, off, options, targets);
            if (isLatest(key, mine)) {
                Platform.runLater(() -> {
                    if (isLatest(key, mine)) {
                        onResult.accept(diags);
                    }
                });
            }
        });
    }

    private boolean isLatest(Object key, long request) {
        Long current = latest.get(key);
        return current != null && current == request;
    }

    public void shutdown() {
        exec.shutdownNow();
    }
}
