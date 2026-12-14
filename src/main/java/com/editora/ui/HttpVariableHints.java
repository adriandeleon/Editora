package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.application.Platform;

import com.editora.editor.EditorBuffer;
import com.editora.editor.lsp.CodeAction;
import com.editora.http.HttpEnv;
import com.editora.http.HttpEnvironments;
import com.editora.http.HttpVariableIndex;
import com.editora.markdown.MarkdownLint;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Feeds a {@code .http} buffer's unresolved-variable squiggles and its {@code {{} completion from
 * {@link HttpVariableIndex}: the selected environment of the file (both env files of the folder
 * {@link HttpEnvironments} finds), the {@code .env} beside it, and the document text. The check runs on its
 * own worker thread after an edit settles (the buffer asks), and again when the environment choice or the env
 * files change (the coordinator tells {@link #refresh}); the result is applied on the FX thread.
 */
final class HttpVariableHints {

    /** Where a buffer's environment comes from (the HTTP Client coordinator). */
    interface Source {
        /** The environment selected for the buffer's file ({@code ""}: none). */
        String environment(EditorBuffer buffer);

        /** The folder whose env files apply to the buffer as last read, or null; FX thread, no file access. */
        @Nullable
        Path envDir(EditorBuffer buffer);

        /** Selects {@code environment} for the buffer's file (the "Use environment dev" quick fix). */
        default void choose(EditorBuffer buffer, String environment) {}
    }

    private final Source source;

    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "http-variable-hints");
        t.setDaemon(true);
        return t;
    });

    /** Each buffer's last context (FX thread only) — what completion offers until the next check. */
    private final Map<EditorBuffer, HttpVariableIndex.Context> contexts = new WeakHashMap<>();

    /** What each buffer was last checked against, so a refresh that changes nothing does not check again. */
    private final Map<EditorBuffer, String> fingerprints = new WeakHashMap<>();

    /** Which environments define each variable name, as the buffer's last check read them (FX thread only). */
    private final Map<EditorBuffer, Map<String, List<String>>> definers = new WeakHashMap<>();

    HttpVariableHints(Source source) {
        this.source = source;
    }

    /** Gives {@code buffer} its check and its completion context (the buffer itself decides when it is on). */
    void wire(EditorBuffer buffer) {
        buffer.setHttpHooks(buffer.httpHooks()
                .withVariables(
                        (text, done) -> check(buffer, text, done),
                        () -> contexts.getOrDefault(buffer, HttpVariableIndex.Context.EMPTY))
                .withVariableFixes(marks -> fixes(buffer, marks)));
    }

    /**
     * The quick fixes for {@code marks} of {@code buffer}: "Use environment dev" for each environment that defines a
     * marked variable while none, or another, is selected (U3). Each action's token applies it. FX thread.
     */
    List<CodeAction> fixes(EditorBuffer buffer, List<MarkdownLint.Diagnostic> marks) {
        Map<String, List<String>> defined = definers.get(buffer);
        if (defined == null || defined.isEmpty() || marks == null || marks.isEmpty()) {
            return List.of();
        }
        String selected = source.environment(buffer);
        Set<String> envs = new LinkedHashSet<>();
        for (MarkdownLint.Diagnostic d : marks) {
            envs.addAll(HttpEnvChoice.fixesFor(d.code(), selected, defined));
        }
        List<CodeAction> out = new ArrayList<>(envs.size());
        for (String env : envs) {
            Runnable apply = () -> source.choose(buffer, env);
            out.add(new CodeAction(tr("http.fix.useEnvironment", env), "quickfix", out.isEmpty(), apply));
        }
        return out;
    }

    /**
     * Checks {@code buffer} again if its environment, env files or {@code .env} changed since the last check. The
     * files are looked at on the worker (after any check already queued), the answer acted on on the FX thread.
     */
    void refresh(EditorBuffer buffer) {
        // After shutdown (the window closed) an env-file read still answering, or a buffer's hook, may call in: the
        // worker would reject it, on the FX thread, as an uncaught exception.
        if (buffer == null || !buffer.isHttpFile() || worker.isShutdown()) {
            return;
        }
        String env = source.environment(buffer);
        Path envDir = source.envDir(buffer);
        Path dir = folderOf(buffer);
        submit(() -> {
            String now = fingerprint(env, envDir, dir);
            Platform.runLater(() -> {
                if (!now.equals(fingerprints.get(buffer))) {
                    buffer.refreshHttpVariableLint();
                }
            });
        });
    }

    void forget(EditorBuffer buffer) {
        contexts.remove(buffer);
        fingerprints.remove(buffer);
        definers.remove(buffer);
    }

    void shutdown() {
        worker.shutdownNow();
    }

    /**
     * Hands {@code task} to the worker, or drops it when the worker was shut down: also between the caller's
     * {@code isShutdown()} look and this call, when {@link #shutdown()} runs on another thread (CI, 2026-12-14).
     */
    private void submit(Runnable task) {
        try {
            worker.execute(task);
        } catch (RejectedExecutionException closed) {
            // the window closed meanwhile: nothing shows the marks any more
        }
    }

    private void check(EditorBuffer buffer, String text, Consumer<List<MarkdownLint.Diagnostic>> done) {
        if (worker.isShutdown()) {
            return; // the window closed: nothing shows the marks any more (see refresh)
        }
        String env = source.environment(buffer);
        Path envDir = source.envDir(buffer); // as last read: no file access here
        Path dir = folderOf(buffer);
        submit(() -> {
            String checkedAgainst = fingerprint(env, envDir, dir); // what this check reads, before it reads it
            HttpVariableIndex.Context ctx = HttpVariableIndex.Context.EMPTY;
            Map<String, List<String>> defined = Map.of();
            List<MarkdownLint.Diagnostic> marks;
            try {
                HttpEnvironments.EnvFiles files = HttpEnvironments.read(envDir);
                defined = HttpEnvChoice.definedIn(files);
                ctx = context(env, files, dir, text);
                marks = diagnostics(HttpVariableIndex.unresolved(text, ctx, ZonedDateTime.now()), env, defined);
            } catch (Throwable unexpected) { // also an Error (a StackOverflowError on a pathological file)
                // Never leave the previous marks standing as if they were current: clear them instead (the
                // completion keeps the context, if that much was read).
                Logger.getLogger(HttpVariableHints.class.getName())
                        .log(Level.WARNING, "{{variable}} check failed", unexpected);
                marks = List.of();
            }
            HttpVariableIndex.Context checked = ctx;
            Map<String, List<String>> definedNow = defined;
            List<MarkdownLint.Diagnostic> result = marks;
            Platform.runLater(() -> {
                fingerprints.put(buffer, checkedAgainst);
                contexts.put(buffer, checked);
                definers.put(buffer, definedNow);
                done.accept(result);
            });
        });
    }

    /**
     * The context for environment {@code env} of the env files in {@code envDir}, with {@code $dotenv} in {@code dir}
     * and the names the script files {@code text} runs set (resolved in {@code dir}). Reads files: the worker's.
     */
    static HttpVariableIndex.Context context(String env, Path envDir, Path dir, String text) {
        return context(env, HttpEnvironments.read(envDir), dir, text);
    }

    /** {@link #context(String, Path, Path, String)} with the env files already read. */
    static HttpVariableIndex.Context context(
            String env, HttpEnvironments.EnvFiles files, @Nullable Path dir, String text) {
        boolean selected = env != null && !env.isEmpty();
        return new HttpVariableIndex.Context(
                selected ? files.variables(env) : Map.of(),
                dir,
                HttpVariableIndex.Context.readDotenvKeys(dir),
                selected ? Map.of() : HttpEnvChoice.definedIn(files),
                files.problems(),
                HttpVariableIndex.scriptFileNames(text, dir));
    }

    /** One amber squiggle per problem (lint diagnostics are 1-based); the tooltip reads {@code {{name}}: reason}. */
    static List<MarkdownLint.Diagnostic> diagnostics(List<HttpVariableIndex.Problem> problems) {
        return diagnostics(problems, "", Map.of());
    }

    /**
     * {@link #diagnostics(List)}, a plain "not defined" reason naming the environments that define the variable when
     * another one, {@code env}, is selected ({@link HttpEnvChoice#reason}).
     */
    static List<MarkdownLint.Diagnostic> diagnostics(
            List<HttpVariableIndex.Problem> problems, String env, Map<String, List<String>> defined) {
        List<MarkdownLint.Diagnostic> out = new ArrayList<>(problems.size());
        for (HttpVariableIndex.Problem p : problems) {
            String reason = HttpEnvChoice.reason(p.reference(), p.reason(), env, defined);
            out.add(new MarkdownLint.Diagnostic(
                    p.line() + 1, p.column() + 1, p.length(), "warning", p.reference(), reason));
        }
        return out;
    }

    private static @Nullable Path folderOf(EditorBuffer buffer) {
        return buffer.getPath() == null
                ? null
                : buffer.getPath().toAbsolutePath().getParent();
    }

    /** The environment name and the modification times of the files a check reads. Stats files: on the worker. */
    private static String fingerprint(String env, @Nullable Path envDir, @Nullable Path dir) {
        return env
                + "|" + envDir
                + "|" + stamp(envDir == null ? null : envDir.resolve(HttpEnv.PUBLIC_FILE))
                + "|" + stamp(envDir == null ? null : envDir.resolve(HttpEnv.PRIVATE_FILE))
                + "|" + stamp(dir == null ? null : dir.resolve(".env"));
    }

    private static String stamp(@Nullable Path file) {
        try {
            return file != null && Files.isRegularFile(file)
                    ? Files.getLastModifiedTime(file) + "/" + Files.size(file)
                    : "-";
        } catch (IOException e) {
            return "?";
        }
    }
}
