package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.util.Duration;

import com.editora.activity.PluginTimings;
import com.editora.editor.EditorBuffer;
import com.editora.editor.PluginMarkup;
import com.editora.plugin.Decorations;
import com.editora.plugin.Decorator;
import com.editora.plugin.DecoratorHandle;
import com.editora.plugin.DocumentInfo;
import com.editora.plugin.DocumentSnapshot;
import com.editora.text.LspDiagnostic;
import com.editora.text.SemanticToken;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Plugins' decorators in one window (plugin API level 2, {@link com.editora.plugin.PluginContext#registerDecorator}):
 * asks each about the window's files and draws the answers.
 *
 * <p><b>When.</b> A file is asked about when its tab is shown, a pause after an edit, and when the plugin asks for
 * it ({@link DecoratorHandle#refresh}). A tab in the background is asked when it is shown again. Large files,
 * narrowed buffers and untitled ones are not asked.
 *
 * <p><b>Where.</b> {@link Decorator#decorate} runs on a small shared pool, never the FX thread, one pass per decorator
 * and file at a time: a newer pass cancels the older and waits for it to return before it starts. The answer is drawn only if the text is still the one it was
 * asked about; until then what was drawn follows the text ({@link PluginMarkup#edited}, the token lane's staleness).
 *
 * <p><b>What.</b> Each answer is checked and capped on the pool ({@link #convert}) and joined with the other
 * decorators' on the FX thread: text colours go to the highlighter's plugin lane, washes, notes and marks to the
 * buffer's {@link PluginMarkup}, problems to the language server's diagnostics ({@link #joined}).
 *
 * <p><b>Failures.</b> A decorator that throws is named in the status line once per window and in the Message Log; after
 * {@link #MAX_FAILURES} failures in a row on a file it is not asked about that file again until the file is edited.
 * A pass slower than {@link #SLOW_PASS_MS} is named in the Message Log once. A pass still running after {@link
 * #HUNG_PASS_MS} is named in the status line, the decorator is not asked again (in any window) until it returns, and
 * the pool takes another thread meanwhile, so one that never returns does not hold up the others.
 *
 * <p>With no decorator registered none of this runs: the per-buffer hooks return at their first check.
 */
final class PluginDecorations {

    private static final Logger LOG = Logger.getLogger(PluginDecorations.class.getName());

    /** The pause after the last edit before files are asked again. */
    static final Duration EDIT_PAUSE = Duration.millis(400);

    /** A pass slower than this is named in the Message Log, once per decorator. */
    static final long SLOW_PASS_MS = 2_000;

    /** Failures in a row on one file after which a decorator is not asked about it until it is edited. */
    static final int MAX_FAILURES = 3;

    /** A pass running this long is named, and its decorator rests until it returns. */
    static final long HUNG_PASS_MS = 10_000;

    private static volatile long hungAfterMs = HUNG_PASS_MS;

    /** TEST SEAM: the time after which a pass counts as hung ({@code <= 0}: {@link #HUNG_PASS_MS}). */
    static void hungAfterForTest(long ms) {
        hungAfterMs = ms > 0 ? ms : HUNG_PASS_MS;
    }

    /** Decorator ids with a pass past {@link #HUNG_PASS_MS}, and how many: not asked again until those return. */
    private static final Map<String, Integer> HUNG = new ConcurrentHashMap<>();

    /** Watches the running passes for {@link #HUNG_PASS_MS}; its thread starts with the first pass. */
    private static final ScheduledExecutorService WATCH = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "plugin-decorator-watch");
        t.setDaemon(true);
        return t;
    });

    /** Every plugin that registered a decorator this session, in any window: Settings offers its switch. */
    private static final Set<String> DECORATING_PLUGINS = ConcurrentHashMap.newKeySet();

    /** Two passes at a time across all windows: plugin code is CPU work, not waiting. */
    private static final ThreadPoolExecutor POOL =
            new ThreadPoolExecutor(2, 2, 0L, TimeUnit.MILLISECONDS, new LinkedBlockingQueue<>(), r -> {
                Thread t = new Thread(r, "plugin-decorator");
                t.setDaemon(true);
                return t;
            });

    /** A hung pass holds its thread: the pool gets one more while it does ({@code by} = 1), and gives it back (-1). */
    private static synchronized void widenPool(int by) {
        if (by > 0) {
            POOL.setMaximumPoolSize(POOL.getMaximumPoolSize() + by);
            POOL.setCorePoolSize(POOL.getCorePoolSize() + by);
        } else {
            POOL.setCorePoolSize(POOL.getCorePoolSize() + by);
            POOL.setMaximumPoolSize(POOL.getMaximumPoolSize() + by);
        }
    }

    /** Whether a pass of decorator {@code id} is past {@link #HUNG_PASS_MS} (tests). */
    static boolean hung(String id) {
        return HUNG.containsKey(id);
    }

    private static @Nullable Executor executorForTest;

    /** TEST SEAM: runs passes on {@code executor} (null: the pool). */
    static void executorForTest(@Nullable Executor executor) {
        executorForTest = executor;
    }

    private static Executor executor() {
        Executor e = executorForTest;
        return e != null ? e : POOL;
    }

    /** Whether {@code pluginId} registered a decorator this session (Settings shows its switch then). */
    static boolean decorates(String pluginId) {
        return DECORATING_PLUGINS.contains(pluginId);
    }

    /** What the decorations need of the window. */
    interface Ops {
        /** The buffer in front, or null. */
        @Nullable
        EditorBuffer activeBuffer();

        /** Every buffer of the window. */
        void forEachBuffer(java.util.function.Consumer<EditorBuffer> action);

        /** The plugin ids whose decorations the user switched off. */
        Set<String> switchedOff();

        /** A buffer's problems changed: draw them again with its language server's. */
        void problemsChanged(EditorBuffer buffer);

        /** Says {@code message} in the status line as an error. */
        void error(String message);
    }

    /** One registered decorator. */
    private record Entry(
            String id,
            String pluginId,
            String pluginName,
            Decorator decorator,
            @Nullable ClassLoader loader) {}

    /** One decorator's answer for one buffer, ready to draw. */
    record Answer(
            List<SemanticToken> tokens,
            List<PluginMarkup.Wash> washes,
            List<PluginMarkup.Note> notes,
            List<PluginMarkup.Mark> marks,
            List<LspDiagnostic> problems) {

        static final Answer NONE = new Answer(List.of(), List.of(), List.of(), List.of(), List.of());
    }

    /** One buffer's state. Holds nothing that points back at the buffer (the map's keys are weak). */
    private static final class State {
        /** Each decorator's last answer, by decorator id. */
        final Map<String, Answer> answers = new LinkedHashMap<>();
        /** The pass in flight per decorator: set to cancel it. */
        final Map<String, AtomicBoolean> running = new HashMap<>();
        /** Decorators to ask again once their pass in flight returns: one pass per file at a time. */
        final Set<String> pending = new java.util.HashSet<>();
        /** Failures in a row per decorator. */
        final Map<String, Integer> failures = new HashMap<>();
        /** The text version each decorator last answered for. */
        final Map<String, Long> answeredAt = new HashMap<>();
        /** The buffer's language server's last diagnostics, which the plugins' problems are joined to. */
        List<LspDiagnostic> server = List.of();
        /** Decorators asked to answer again although the text did not change ({@link DecoratorHandle#refresh}). */
        final Set<String> owed = new java.util.HashSet<>();

        @Nullable
        PauseTransition pause;
    }

    private final Ops ops;
    private final Map<String, Entry> decorators = new LinkedHashMap<>();
    private final Map<EditorBuffer, State> states = new WeakHashMap<>();
    /** Decorators already named in the status line as failing, and in the Message Log as slow or capped. */
    private final Set<String> told = ConcurrentHashMap.newKeySet();
    /** The switched-off set last applied, to tell what {@link #settingsChanged} changed. */
    private Set<String> appliedOff = Set.of();

    PluginDecorations(Ops ops) {
        this.ops = ops;
    }

    /** Whether any decorator is registered (tests). */
    boolean active() {
        return !decorators.isEmpty();
    }

    // --- registration ----------------------------------------------------------------------------------------

    /**
     * Registers {@code decorator} as {@code id} (already namespaced) for {@code pluginId}; the same id again replaces
     * the old one. Every shown file is asked at once. FX thread.
     */
    DecoratorHandle register(
            String id, String pluginId, String pluginName, Decorator decorator, @Nullable ClassLoader loader) {
        DECORATING_PLUGINS.add(pluginId);
        if (decorators.isEmpty()) {
            appliedOff = Set.copyOf(ops.switchedOff());
        }
        Entry entry = new Entry(id, pluginId, pluginName, decorator, loader);
        Entry was = decorators.put(id, entry);
        if (was != null) {
            forget(id);
        }
        ops.forEachBuffer(b -> {
            if (shown(b)) {
                ask(b, entry);
            }
        });
        return new DecoratorHandle() {
            @Override
            public void refresh() {
                fx(() -> {
                    if (decorators.get(id) == entry) {
                        ops.forEachBuffer(b -> owe(b, entry));
                    }
                });
            }

            @Override
            public void refresh(Path file) {
                if (file == null) {
                    return;
                }
                fx(() -> {
                    if (decorators.get(id) != entry) {
                        return;
                    }
                    Path want = file.toAbsolutePath().normalize();
                    ops.forEachBuffer(b -> {
                        Path p = b.getPath();
                        if (p != null && p.toAbsolutePath().normalize().equals(want)) {
                            owe(b, entry);
                        }
                    });
                });
            }

            @Override
            public void remove() {
                fx(() -> {
                    if (decorators.get(id) == entry) {
                        decorators.remove(id);
                        forget(id);
                    }
                });
            }
        };
    }

    /** Removes every decorator {@code pluginId} registered (its contributions were taken back). FX thread. */
    void removePlugin(String pluginId) {
        List<String> ids = decorators.values().stream()
                .filter(e -> e.pluginId().equals(pluginId))
                .map(Entry::id)
                .toList();
        ids.forEach(id -> {
            decorators.remove(id);
            forget(id);
        });
    }

    /** Takes back everything {@code id} drew, on every buffer. */
    private void forget(String id) {
        ops.forEachBuffer(b -> {
            State st = states.get(b);
            if (st == null) {
                return;
            }
            AtomicBoolean running = st.running.remove(id);
            if (running != null) {
                running.set(true);
            }
            st.pending.remove(id);
            st.failures.remove(id);
            st.answeredAt.remove(id);
            st.owed.remove(id);
            if (st.answers.remove(id) != null) {
                drawWhenCurrent(b, st);
            }
        });
    }

    /** {@code b} is asked again by {@code entry}: now when it is shown, else when it is shown next. */
    private void owe(EditorBuffer b, Entry entry) {
        State st = state(b);
        st.owed.add(entry.id());
        if (shown(b)) {
            ask(b, entry);
        }
    }

    // --- when files are asked ----------------------------------------------------------------------------------

    /** A new buffer: asked when shown and a pause after each edit. Costs a check per edit while no decorator is. */
    void wire(EditorBuffer buffer) {
        buffer.setPluginClickHandler((owner, key, line) -> clicked(buffer, owner, key, line));
        buffer.getArea().plainTextChanges().subscribe(change -> {
            if (decorators.isEmpty()) {
                return;
            }
            State st = state(buffer);
            st.failures.clear(); // an edit gives a failing decorator another go
            PauseTransition pause = st.pause;
            if (pause == null) {
                pause = new PauseTransition(EDIT_PAUSE);
                pause.setOnFinished(e -> askAll(buffer));
                st.pause = pause;
            }
            pause.playFromStart();
        });
        buffer.getArea().focusedProperty().addListener((obs, was, now) -> {
            if (now) {
                shownNow(buffer);
            }
        });
    }

    /** {@code buffer}'s tab came to the front: asked about where its answers are old. */
    void shownNow(@Nullable EditorBuffer buffer) {
        if (buffer == null || decorators.isEmpty()) {
            return;
        }
        State st = state(buffer);
        long version = buffer.docVersion();
        for (Entry e : decorators.values()) {
            Long at = st.answeredAt.get(e.id());
            if (at == null || at != version || st.owed.contains(e.id())) {
                ask(buffer, e);
            }
        }
    }

    /** The user switched a plugin's decorations on or off in Settings: drawn or taken back. FX thread. */
    void settingsChanged() {
        if (decorators.isEmpty()) {
            return;
        }
        Set<String> off = Set.copyOf(ops.switchedOff());
        if (off.equals(appliedOff)) {
            return;
        }
        appliedOff = off;
        for (Entry e : List.copyOf(decorators.values())) {
            if (off.contains(e.pluginId())) {
                ops.forEachBuffer(b -> {
                    State st = states.get(b);
                    if (st != null && st.answers.remove(e.id()) != null) {
                        st.answeredAt.remove(e.id());
                        drawWhenCurrent(b, st);
                    }
                });
            } else {
                ops.forEachBuffer(b -> owe(b, e));
            }
        }
    }

    private void askAll(EditorBuffer buffer) {
        if (!shown(buffer)) {
            State st = state(buffer);
            decorators.keySet().forEach(st.owed::add); // asked when shown
            return;
        }
        decorators.values().forEach(e -> ask(buffer, e));
    }

    /** Whether {@code b} is on screen: in front, or in view in a split. */
    private boolean shown(EditorBuffer b) {
        return !b.isDisposed() && (b == ops.activeBuffer() || b.isRenderingActive());
    }

    private State state(EditorBuffer b) {
        return states.computeIfAbsent(b, k -> new State());
    }

    // --- one pass ----------------------------------------------------------------------------------------------

    /** Asks {@code entry} about {@code b} as its text is now, on the pool. FX thread. */
    private void ask(EditorBuffer b, Entry entry) {
        State st = state(b);
        Path path = b.getPath();
        if (path == null || b.isLargeFile() || b.isNarrowed() || appliedOff.contains(entry.pluginId())) {
            if (st.answers.remove(entry.id()) != null) {
                drawWhenCurrent(b, st);
            }
            return;
        }
        if (st.failures.getOrDefault(entry.id(), 0) >= MAX_FAILURES) {
            return;
        }
        if (HUNG.containsKey(entry.id())) {
            st.owed.add(entry.id()); // asked when the file is shown or edited after the hung pass returns
            return;
        }
        String language = b.getLanguage();
        Info info = new Info(path, language);
        boolean applies;
        try {
            applies = withLoader(entry, () -> entry.decorator().appliesTo(info));
        } catch (RuntimeException | LinkageError ex) {
            failed(b, st, entry, ex);
            return;
        }
        if (!applies) {
            if (st.answers.remove(entry.id()) != null) {
                drawWhenCurrent(b, st);
            }
            st.answeredAt.put(entry.id(), b.docVersion());
            st.owed.remove(entry.id());
            return;
        }
        AtomicBoolean previous = st.running.get(entry.id());
        if (previous != null) {
            // The pass in flight is told to stop, and this one starts when it returns: two passes of one decorator
            // never run on one file at once, as Decorator#decorate promises (EDIT-4).
            previous.set(true);
            st.pending.add(entry.id());
            st.owed.remove(entry.id());
            return;
        }
        AtomicBoolean cancelled = new AtomicBoolean();
        st.running.put(entry.id(), cancelled);
        st.owed.remove(entry.id());
        long version = b.docVersion();
        var text = b.documentText(); // O(1) here; the string is built on the pool
        executor().execute(() -> {
            Pass pass = cancelled.get() ? Pass.SKIPPED : run(entry, path, language, text.text(), version, cancelled);
            Answer done = pass.answer();
            Throwable failure = pass.failure();
            long ms = pass.ms();
            Platform.runLater(() -> {
                boolean again = false;
                if (st.running.get(entry.id()) == cancelled) {
                    st.running.remove(entry.id());
                    again = st.pending.remove(entry.id());
                }
                if (decorators.get(entry.id()) != entry || b.isDisposed()) {
                    return;
                }
                if (ms > SLOW_PASS_MS && told.add("slow " + entry.id())) {
                    LOG.warning("Plugin " + entry.pluginName() + ": decorating " + path.getFileName() + " took " + ms
                            + " ms (" + entry.id() + ")");
                }
                if (again || (st.owed.contains(entry.id()) && shown(b))) {
                    // The pass that waited for this one, or one owed while the decorator was hung: this answer is
                    // for older text.
                    ask(b, entry);
                    return;
                }
                if (failure != null) {
                    if (!cancelled.get()) {
                        failed(b, st, entry, failure);
                    }
                    return;
                }
                if (cancelled.get() || version != b.docVersion() || done == null) {
                    return; // the text moved on: a newer pass answers
                }
                st.failures.remove(entry.id());
                st.answeredAt.put(entry.id(), version);
                st.answers.put(entry.id(), done);
                drawWhenCurrent(b, st);
            });
        });
    }

    /** What a pass gave: an answer or a failure, and how long it took. */
    private record Pass(@Nullable Answer answer, @Nullable Throwable failure, long ms) {
        /** A pass cancelled before it began: the decorator was not asked. */
        static final Pass SKIPPED = new Pass(null, null, 0);
    }

    /** Asks {@code entry}'s decorator, on the pool, watched for {@link #HUNG_PASS_MS}. */
    private Pass run(Entry entry, Path path, String language, String text, long version, AtomicBoolean cancelled) {
        Snapshot snapshot = new Snapshot(path, language, text, version, cancelled);
        long start = System.nanoTime();
        AtomicInteger state = new AtomicInteger(); // 0 running, 1 returned, 2 named as hung
        long limit = hungAfterMs;
        ScheduledFuture<?> watch = WATCH.schedule(
                () -> {
                    if (state.compareAndSet(0, 2)) {
                        HUNG.merge(entry.id(), 1, Integer::sum);
                        widenPool(1);
                        Platform.runLater(() -> tellHung(entry, limit));
                    }
                },
                limit,
                TimeUnit.MILLISECONDS);
        try {
            Decorations raw = withLoader(entry, () -> entry.decorator().decorate(snapshot));
            Answer answer = convert(raw == null ? Decorations.none() : raw, snapshot, entry.pluginName(), entry.id());
            return new Pass(answer, null, (System.nanoTime() - start) / 1_000_000);
        } catch (RuntimeException | LinkageError ex) {
            return new Pass(null, ex, (System.nanoTime() - start) / 1_000_000);
        } finally {
            watch.cancel(false);
            if (!state.compareAndSet(0, 1)) { // it was named as hung: it may be asked again, and the thread goes back
                HUNG.computeIfPresent(entry.id(), (id, n) -> n > 1 ? n - 1 : null);
                widenPool(-1);
            }
        }
    }

    /** Names {@code entry} as hung in the status line, once per window, and in the Message Log. FX thread. */
    private void tellHung(Entry entry, long limitMs) {
        if (decorators.get(entry.id()) != entry || !told.add("hung " + entry.id())) {
            return;
        }
        LOG.warning("Plugin " + entry.pluginName() + ": its decorator " + entry.id() + " has run over " + limitMs
                + " ms; it is not asked again until it returns");
        ops.error(tr("status.plugins.decoratorHung", entry.pluginName(), Math.max(1, limitMs / 1000)));
    }

    private void failed(EditorBuffer b, State st, Entry entry, Throwable ex) {
        st.failures.merge(entry.id(), 1, Integer::sum);
        LOG.log(Level.WARNING, "Plugin " + entry.pluginName() + ": its decorator " + entry.id() + " failed", ex);
        if (told.add("failed " + entry.id())) {
            String why = ex.getMessage() == null || ex.getMessage().isBlank()
                    ? ex.getClass().getSimpleName()
                    : ex.getMessage();
            ops.error(tr("status.plugins.decoratorFailed", entry.pluginName(), why));
        }
    }

    // --- drawing -----------------------------------------------------------------------------------------------

    /**
     * Draws the answers once they are all for the text as it is now. An answer for older text is drawn in coordinates
     * the text no longer has: while its decorator is being asked again, nothing is drawn (its fresh answer draws
     * them all); when nothing will answer it (the decorator rests, or the file is not shown), it is left out. FX
     * thread.
     */
    private void drawWhenCurrent(EditorBuffer b, State st) {
        long version = b.docVersion();
        var it = st.answers.keySet().iterator();
        while (it.hasNext()) {
            String id = it.next();
            Long at = st.answeredAt.get(id);
            if (at == null || at != version) {
                if (st.running.containsKey(id)) {
                    return; // its answer for this text is on its way, and draws everything
                }
                it.remove();
            }
        }
        draw(b, st);
    }

    /** Draws every decorator's last answer on {@code b}: joined, in registration order. FX thread. */
    private void draw(EditorBuffer b, State st) {
        List<SemanticToken> tokens = new ArrayList<>();
        List<PluginMarkup.Wash> washes = new ArrayList<>();
        Map<Integer, List<PluginMarkup.Note>> notes = new HashMap<>();
        Map<Integer, PluginMarkup.Mark> marks = new HashMap<>();
        List<LspDiagnostic> problems = new ArrayList<>();
        for (String id : decorators.keySet()) {
            Answer a = st.answers.get(id);
            if (a == null) {
                continue;
            }
            tokens.addAll(a.tokens());
            washes.addAll(a.washes());
            for (PluginMarkup.Note n : a.notes()) {
                notes.computeIfAbsent(n.line(), k -> new ArrayList<>()).add(n);
            }
            for (PluginMarkup.Mark m : a.marks()) {
                marks.putIfAbsent(m.line(), m); // one mark per line: the first decorator's
            }
            problems.addAll(a.problems());
        }
        if (decorators.size() > 1) {
            tokens.sort(TOKEN_ORDER);
        }
        boolean hadProblems = !b.pluginMarkup().problems().isEmpty();
        b.setPluginMarkup(new PluginMarkup(washes, notes, marks, problems));
        b.setPluginTokens(tokens, b.docVersion());
        if (hadProblems || !problems.isEmpty()) {
            ops.problemsChanged(b);
        }
    }

    private static final Comparator<SemanticToken> TOKEN_ORDER =
            Comparator.comparingInt(SemanticToken::line).thenComparingInt(SemanticToken::startChar);

    /**
     * The language server's {@code diagnostics} for {@code buffer} with the plugins' problems added (the LSP
     * diagnostics callback calls this); remembered, so a later plugin answer is joined to them.
     */
    List<LspDiagnostic> joined(@Nullable EditorBuffer buffer, List<LspDiagnostic> diagnostics) {
        if (buffer == null) {
            return diagnostics;
        }
        List<LspDiagnostic> mine = buffer.pluginMarkup().problems();
        State st = states.get(buffer);
        if (st == null && mine.isEmpty()) {
            return diagnostics; // no plugin ever answered for it: nothing to remember
        }
        state(buffer).server = diagnostics == null ? List.of() : List.copyOf(diagnostics);
        return plus(state(buffer).server, mine);
    }

    /** The language server's last diagnostics for {@code buffer} with the plugins' problems as they are now. */
    List<LspDiagnostic> rejoined(EditorBuffer buffer) {
        State st = states.get(buffer);
        return plus(st == null ? List.of() : st.server, buffer.pluginMarkup().problems());
    }

    private static List<LspDiagnostic> plus(List<LspDiagnostic> server, List<LspDiagnostic> mine) {
        if (mine.isEmpty()) {
            return server;
        }
        List<LspDiagnostic> all = new ArrayList<>(server.size() + mine.size());
        all.addAll(server);
        all.addAll(mine);
        return all;
    }

    // --- clicks ------------------------------------------------------------------------------------------------

    private void clicked(EditorBuffer buffer, String owner, String key, int line) {
        Entry entry = decorators.get(owner);
        Path path = buffer.getPath();
        if (entry == null || path == null) {
            return;
        }
        Info info = new Info(path, buffer.getLanguage());
        try {
            withLoader(entry, () -> {
                entry.decorator().clicked(info, key, line);
                return null;
            });
        } catch (RuntimeException | LinkageError ex) {
            LOG.log(Level.WARNING, "Plugin " + entry.pluginName() + ": a click on its decoration failed", ex);
            ops.error(tr(
                    "status.plugins.decoratorFailed",
                    entry.pluginName(),
                    ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage()));
        }
    }

    // --- converting an answer (on the pool) ---------------------------------------------------------------------

    /**
     * {@code raw} checked against the text it was asked about and made ready to draw: positions clamped to the text,
     * decorations wholly outside it left out, multi-line text colours split per line, each kind cut at its cap
     * (named in the Message Log once). Pure but for that log line.
     */
    Answer convert(Decorations raw, DocumentSnapshot doc, String pluginName, String owner) {
        if (raw.isEmpty()) {
            return Answer.NONE;
        }
        int lines = doc.lineCount();
        List<SemanticToken> tokens = new ArrayList<>();
        for (Decorations.TokenStyle t : cap(raw.tokens(), Decorations.MAX_TOKENS, "tokens", owner)) {
            Decorations.Range r = t.range();
            if (r.startLine() >= lines) {
                continue;
            }
            String css = TOKEN_CLASSES.get(t.role())
                    + (t.bold() ? " plugin-bold" : "")
                    + (t.italic() ? " plugin-italic" : "");
            int last = Math.min(r.endLine(), lines - 1);
            for (int line = r.startLine(); line <= last; line++) {
                int len = doc.line(line).length();
                int from = line == r.startLine() ? Math.min(r.startCol(), len) : 0;
                int to = line == r.endLine() ? Math.min(r.endCol(), len) : len;
                if (to > from) {
                    tokens.add(new SemanticToken(line, from, to - from, css));
                }
            }
        }
        tokens.sort(TOKEN_ORDER);
        List<PluginMarkup.Wash> washes = new ArrayList<>();
        for (Decorations.Highlight h : cap(raw.highlights(), Decorations.MAX_HIGHLIGHTS, "highlights", owner)) {
            Decorations.Range r = h.range();
            if (r.startLine() < lines) {
                washes.add(new PluginMarkup.Wash(r.startLine(), r.startCol(), r.endLine(), r.endCol(), tint(h.tint())));
            }
        }
        List<PluginMarkup.Note> notes = new ArrayList<>();
        for (Decorations.InlineNote n : cap(raw.notes(), Decorations.MAX_NOTES, "notes", owner)) {
            if (n.line() < lines && !n.text().isBlank()) {
                notes.add(new PluginMarkup.Note(
                        n.line(), n.col(), oneLine(n.text()), tint(n.tint()), n.tooltip(), owner, n.key()));
            }
        }
        List<PluginMarkup.Mark> marks = new ArrayList<>();
        for (Decorations.GutterMark m : cap(raw.gutter(), Decorations.MAX_GUTTER_MARKS, "gutter marks", owner)) {
            if (m.line() < lines) {
                marks.add(new PluginMarkup.Mark(
                        m.line(),
                        m.icon().name().toLowerCase(java.util.Locale.ROOT),
                        tint(m.tint()),
                        m.tooltip(),
                        owner,
                        m.key()));
            }
        }
        List<LspDiagnostic> problems = new ArrayList<>();
        for (Decorations.Problem p : cap(raw.problems(), Decorations.MAX_PROBLEMS, "problems", owner)) {
            Decorations.Range r = p.range();
            if (r.startLine() >= lines) {
                continue;
            }
            int endLine = Math.min(r.endLine(), lines - 1);
            int endCol = r.endLine() > endLine ? doc.line(endLine).length() : r.endCol();
            problems.add(new LspDiagnostic(
                    r.startLine(),
                    r.startCol(),
                    endLine,
                    endCol,
                    LspDiagnostic.Severity.valueOf(p.severity().name()),
                    p.message(),
                    p.code(),
                    pluginName,
                    p.url(),
                    false,
                    false));
        }
        return new Answer(tokens, washes, notes, marks, problems);
    }

    /** {@code list} cut at {@code max}; a cut is named in the Message Log once per decorator and kind. */
    private <T> List<T> cap(List<T> list, int max, String kind, String owner) {
        if (list.size() <= max) {
            return list;
        }
        if (told.add("cap " + kind + " " + owner)) {
            LOG.warning(
                    "Plugin decorator " + owner + " gave " + list.size() + " " + kind + "; drawing the first " + max);
        }
        return list.subList(0, max);
    }

    private static String tint(Decorations.Tint tint) {
        return tint.name().toLowerCase(java.util.Locale.ROOT);
    }

    /** A note is drawn on one line: its line breaks become spaces. */
    private static String oneLine(String text) {
        return text.indexOf('\n') < 0 && text.indexOf('\r') < 0 ? text : text.replaceAll("[\\r\\n]+", " ");
    }

    /** The token class each role is drawn with: the grammar's own classes, and the server's for three. */
    static final Map<Decorations.TokenRole, String> TOKEN_CLASSES = Map.ofEntries(
            Map.entry(Decorations.TokenRole.KEYWORD, "keyword"),
            Map.entry(Decorations.TokenRole.STRING, "string"),
            Map.entry(Decorations.TokenRole.COMMENT, "comment"),
            Map.entry(Decorations.TokenRole.NUMBER, "number"),
            Map.entry(Decorations.TokenRole.CONSTANT, "constant"),
            Map.entry(Decorations.TokenRole.TYPE, "type"),
            Map.entry(Decorations.TokenRole.FUNCTION, "function"),
            Map.entry(Decorations.TokenRole.VARIABLE, "variable"),
            Map.entry(Decorations.TokenRole.PARAMETER, "sem-parameter"),
            Map.entry(Decorations.TokenRole.PROPERTY, "sem-property"),
            Map.entry(Decorations.TokenRole.OPERATOR, "operator"),
            Map.entry(Decorations.TokenRole.TAG, "tag"),
            Map.entry(Decorations.TokenRole.ATTRIBUTE, "attribute"),
            Map.entry(Decorations.TokenRole.ANNOTATION, "annotation"),
            Map.entry(Decorations.TokenRole.ESCAPE, "escape"),
            Map.entry(Decorations.TokenRole.REGEXP, "regexp"),
            Map.entry(Decorations.TokenRole.HEADING, "heading"),
            Map.entry(Decorations.TokenRole.DEPRECATED, "sem-deprecated"));

    // --- helpers -----------------------------------------------------------------------------------------------

    /** Runs plugin code with the plugin's class loader as the thread's context loader, as {@code start} does. */
    private static <T> T withLoader(Entry entry, java.util.function.Supplier<T> code) {
        Thread t = Thread.currentThread();
        ClassLoader was = t.getContextClassLoader();
        if (entry.loader() != null) {
            t.setContextClassLoader(entry.loader());
        }
        long started = PluginTimings.start(); // the Activity view's per-plugin time; 0 while nobody watches
        boolean failed = true;
        try {
            T answer = code.get();
            failed = false;
            return answer;
        } finally {
            PluginTimings.end(entry.pluginId(), entry.pluginName(), started, failed);
            t.setContextClassLoader(was);
        }
    }

    private static void fx(Runnable r) {
        if (Platform.isFxApplicationThread()) {
            r.run();
        } else {
            Platform.runLater(r);
        }
    }

    /** A file as a decorator is told about it. */
    private record Info(Path path, String languageId) implements DocumentInfo {}

    /** A file's text at one version, its lines found once, when first asked for. */
    static final class Snapshot implements DocumentSnapshot {
        private final Path path;
        private final String language;
        private final String text;
        private final long version;
        private final AtomicBoolean cancelled;
        private int @Nullable [] starts;

        Snapshot(Path path, String language, String text, long version, AtomicBoolean cancelled) {
            this.path = path;
            this.language = language;
            this.text = text;
            this.version = version;
            this.cancelled = cancelled;
        }

        @Override
        public Path path() {
            return path;
        }

        @Override
        public String languageId() {
            return language;
        }

        @Override
        public String text() {
            return text;
        }

        private int[] starts() {
            int[] s = starts;
            if (s == null) {
                int n = 1;
                for (int i = 0; i < text.length(); i++) {
                    if (text.charAt(i) == '\n') {
                        n++;
                    }
                }
                s = new int[n];
                int k = 1;
                for (int i = 0; i < text.length(); i++) {
                    if (text.charAt(i) == '\n') {
                        s[k++] = i + 1;
                    }
                }
                starts = s;
            }
            return s;
        }

        @Override
        public int lineCount() {
            return starts().length;
        }

        @Override
        public String line(int line) {
            int[] s = starts();
            if (line < 0 || line >= s.length) {
                throw new IndexOutOfBoundsException("line " + line + " of " + s.length);
            }
            int end = line + 1 < s.length ? s[line + 1] - 1 : text.length();
            return text.substring(s[line], end);
        }

        @Override
        public long version() {
            return version;
        }

        @Override
        public boolean cancelled() {
            return cancelled.get();
        }
    }
}
