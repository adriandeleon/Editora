package com.editora.editor.highlight;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

import com.editora.perf.BlockingSites;
import com.editora.perf.OffFx;
import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import org.eclipse.tm4e.core.grammar.IGrammar;
import org.eclipse.tm4e.core.grammar.IStateStack;
import org.fxmisc.richtext.model.StyleSpan;
import org.fxmisc.richtext.model.StyleSpans;
import org.jspecify.annotations.Nullable;

/**
 * Colours short pieces of code outside an editor: a change in an agent's tool card, a tool's output, a code block
 * still arriving in an agent's reply (docs/ade-transcript.md, "Syntax colours"). It is the editor's engine: the
 * TextMate grammar from {@link GrammarRegistry} and {@link TextMateHighlighter}'s token classes, which {@code
 * syntax.css} and the editor themes colour, so a snippet follows the theme as the editor does.
 *
 * <p>Tokenizing never runs on the FX thread (tm4e must not, and PERF-01, Pauta 6.2.0). A caller asks on the FX thread
 * and shows the code plain; one worker, started through {@link OffFx} at {@link #SITE}, tokenizes the queue in order
 * and hands each answer back on the FX thread. What it worked out is kept by content ({@link #CACHE}, bounded in
 * characters), so a card built again for the same code is coloured at once. The same code asked for twice before the
 * first answer is tokenized once.
 *
 * <p>A code block that is still arriving ({@link #streaming}) is tokenized from where its last pass ended, with the
 * grammar state that line ended in: each pass costs the new lines, not the whole block, and a pass waiting in the
 * queue takes the latest text, so a block is tokenized at most once per render tick whatever the tokens' rate.
 */
public final class SnippetHighlighter {

    /** Where the tokenizing runs, for {@link BlockingSites} and the worker thread's name. */
    public static final String SITE = "SnippetHighlighter.tokenize";

    /** Past this many characters a snippet stays plain. */
    public static final int MAX_CHARS = 32_000;

    /** Past this many lines a snippet stays plain. */
    public static final int MAX_LINES = 800;

    /** Most characters of code whose tokens are remembered (the keys hold the code, so this bounds the memory). */
    static final int CACHE_CHARS = 1_000_000;

    /** Most code blocks still arriving whose tokenizing state is kept. */
    static final int STREAMS = 16;

    private SnippetHighlighter() {}

    /** A run of one line: its text and the token classes ({@code .text.<class>}) it carries; none when plain. */
    public record Span(String text, List<String> classes) {}

    /**
     * A language to colour with: {@code id} names it for the queue; {@code cached} answers the grammar only when it is
     * loaded already (safe on the FX thread); {@code load} loads it (the worker only). {@code accepts}, when given,
     * looks at the code on the worker first, and the code stays plain when it says no (a guess that was wrong).
     */
    public record Lang(
            String id,
            Supplier<@Nullable IGrammar> cached,
            Supplier<@Nullable IGrammar> load,
            @Nullable Predicate<String> accepts) {

        /**
         * The language of a file named {@code fileName}, found by its name as the editor finds it
         * ({@link GrammarRegistry#forFileName}); null when no grammar is bundled for it (nothing is loaded to say).
         */
        public static @Nullable Lang ofFile(@Nullable String fileName) {
            if (fileName == null || fileName.isBlank()) {
                return null;
            }
            String name = fileName.replace('\\', '/');
            name = name.substring(name.lastIndexOf('/') + 1);
            GrammarRegistry reg = GrammarRegistry.shared();
            if (name.isEmpty() || !reg.hasGrammarFor(name)) {
                return null;
            }
            String file = name;
            return new Lang(
                    "file:" + file.toLowerCase(Locale.ROOT),
                    () -> reg.cachedForFileName(file),
                    () -> reg.forFileName(file),
                    null);
        }

        /** As {@link #ofFile} for a guess ({@link CodeSniff}): JSON is checked to be JSON before it is coloured. */
        public static @Nullable Lang ofGuess(@Nullable String fileName) {
            Lang lang = ofFile(fileName);
            if (lang == null || fileName == null || !fileName.endsWith(".json")) {
                return lang;
            }
            return new Lang("guess:" + lang.id(), lang.cached(), lang.load(), SnippetHighlighter::isJson);
        }
    }

    // --- whole snippets -------------------------------------------------------------------------------------------

    /**
     * The lines of {@code code} coloured as {@code lang}: at once when they are known, else null, and {@code then}
     * gets them on the FX thread once the worker has them. Null and no call either when the code is empty, past
     * {@link #MAX_CHARS} or {@link #MAX_LINES}, or {@code lang} turned it down. Call on the FX thread.
     */
    public static @Nullable List<List<Span>> lines(Lang lang, String code, Consumer<List<List<Span>>> then) {
        if (!fits(code)) {
            return null;
        }
        IGrammar loaded = lang.cached().get();
        if (loaded != null) {
            List<List<Span>> known = CACHE.get(cacheKey(lang, loaded, code));
            if (known != null) {
                return known.isEmpty() ? null : known; // empty: tokenized before and found not to be this language
            }
        }
        enqueue(lang.id() + '\u0000' + code, () -> compute(lang, code), then);
        return null;
    }

    /** Whether {@code code} is small enough to colour: not empty, at most {@link #MAX_CHARS} and {@link #MAX_LINES}. */
    public static boolean fits(String code) {
        if (code.isEmpty() || code.length() > MAX_CHARS) {
            return false;
        }
        int lines = 1;
        for (int i = code.indexOf('\n'); i >= 0; i = code.indexOf('\n', i + 1)) {
            if (++lines > MAX_LINES) {
                return false;
            }
        }
        return true;
    }

    /** The worker's half of {@link #lines}: tokenizes, remembers, and answers null when it stays plain. */
    private static @Nullable List<List<Span>> compute(Lang lang, String code) {
        IGrammar grammar = lang.load().get();
        if (grammar == null) {
            return null;
        }
        String key = cacheKey(lang, grammar, code);
        List<List<Span>> known = CACHE.get(key);
        if (known == null) {
            Predicate<String> accepts = lang.accepts();
            known = accepts != null && !accepts.test(code) ? List.of() : tokenize(code, grammar);
            CACHE.put(key, known);
        }
        return known.isEmpty() ? null : known;
    }

    private static String cacheKey(Lang lang, IGrammar grammar, String code) {
        return (lang.accepts() == null ? "" : "?") + grammar.getScopeName() + '\u0000' + code;
    }

    /** {@code code}'s lines, tokenized with {@code grammar}; one list of runs per line, CR left out. Worker only. */
    static List<List<Span>> tokenize(String code, IGrammar grammar) {
        TextMateHighlighter.IncrementalAnalysis a = TextMateHighlighter.analyzeFrom(code, grammar, 0, null);
        return a == null ? plainLines(code) : toLines(code, 0, a.spans());
    }

    /** {@code text}'s lines as plain runs (an empty line has none). Pure. */
    public static List<List<Span>> plainLines(String text) {
        List<List<Span>> lines = new ArrayList<>();
        int from = 0;
        while (true) {
            int nl = text.indexOf('\n', from);
            int end = nl < 0 ? text.length() : nl;
            int cut = end > from && text.charAt(end - 1) == '\r' ? end - 1 : end;
            lines.add(cut > from ? List.of(new Span(text.substring(from, cut), List.of())) : List.of());
            if (nl < 0) {
                return lines;
            }
            from = nl + 1;
        }
    }

    /**
     * Pure: the lines of {@code text} from offset {@code from}, each a list of runs, cut from {@code spans} (which
     * start at {@code from}); text the spans do not reach is plain. A line's CR is left out.
     */
    static List<List<Span>> toLines(String text, int from, @Nullable StyleSpans<Collection<String>> spans) {
        List<List<Span>> lines = new ArrayList<>();
        List<Span> line = new ArrayList<>();
        int pos = from;
        if (spans != null) {
            for (StyleSpan<Collection<String>> span : spans) {
                int end = Math.min(text.length(), pos + span.getLength());
                List<String> classes = List.copyOf(span.getStyle());
                while (pos < end) {
                    int nl = text.indexOf('\n', pos);
                    boolean breaks = nl >= 0 && nl < end; // the line ends inside this run (not just after it)
                    int stop = breaks ? nl : end;
                    addRun(line, text, pos, stop, classes);
                    if (breaks) {
                        lines.add(List.copyOf(line));
                        line.clear();
                        pos = nl + 1;
                    } else {
                        pos = stop;
                    }
                }
            }
        }
        while (true) { // what the spans did not reach
            int nl = text.indexOf('\n', pos);
            addRun(line, text, pos, nl < 0 ? text.length() : nl, List.of());
            if (nl < 0) {
                break;
            }
            lines.add(List.copyOf(line));
            line.clear();
            pos = nl + 1;
        }
        lines.add(List.copyOf(line));
        return lines;
    }

    private static void addRun(List<Span> line, String text, int from, int to, List<String> classes) {
        int end = to > from && text.charAt(to - 1) == '\r' ? to - 1 : to;
        if (end > from) {
            line.add(new Span(text.substring(from, end), classes));
        }
    }

    /**
     * Pure: {@code line} without its first {@code n} characters (indentation a view leaves out), the runs cut where
     * they cross that point.
     */
    public static List<Span> dropChars(List<Span> line, int n) {
        if (n <= 0) {
            return line;
        }
        List<Span> out = new ArrayList<>(line.size());
        int left = n;
        for (Span s : line) {
            if (left >= s.text().length()) {
                left -= s.text().length();
            } else {
                out.add(left == 0 ? s : new Span(s.text().substring(left), s.classes()));
                left = 0;
            }
        }
        return out;
    }

    // --- code still arriving --------------------------------------------------------------------------------------

    /** What a code block still arriving has had tokenized: the code, its lines, and the state each line ended in. */
    private static final class Stream {
        String scope = "";
        String code = "";
        List<List<Span>> lines = List.of();
        List<IStateStack> ends = List.of();
        /** The latest code asked for, and who to tell; null when no pass is waiting. */
        @Nullable
        String wanted;

        @Nullable
        Consumer<List<List<Span>>> then;
    }

    /** Streams by their key, the least recently asked for let go first. Guarded by {@link #LOCK}. */
    private static final LinkedHashMap<String, Stream> STREAM_STATE = new LinkedHashMap<>(16, 0.75f, true);

    /**
     * Lines of {@code code}, a code block still arriving under {@code key} (one per block, stable across renders), that
     * can be shown coloured now: those of an earlier pass over a text {@code code} starts with, its last line left out
     * (it may have grown). The caller shows the rest plain. A pass over the whole of {@code code} is queued, or a
     * waiting one takes this text instead; {@code then} gets its lines on the FX thread. Nothing is queued past
     * {@link #MAX_CHARS} or {@link #MAX_LINES}. Call on the FX thread.
     */
    public static List<List<Span>> streaming(String key, Lang lang, String code, Consumer<List<List<Span>>> then) {
        if (!fits(code)) {
            return List.of();
        }
        List<List<Span>> known;
        boolean queue;
        synchronized (LOCK) {
            Stream s = STREAM_STATE.get(key);
            if (s == null) {
                s = new Stream();
                STREAM_STATE.put(key, s);
                if (STREAM_STATE.size() > STREAMS) {
                    var eldest = STREAM_STATE.entrySet().iterator();
                    eldest.next();
                    eldest.remove();
                }
            }
            known = code.startsWith(s.code) && !s.lines.isEmpty() ? s.lines.subList(0, s.lines.size() - 1) : List.of();
            queue = s.wanted == null;
            s.wanted = code;
            s.then = then;
        }
        if (queue) {
            enqueue("stream\u0000" + key, () -> streamPass(key, lang), null);
        }
        return known;
    }

    /** One pass over a stream's latest text, from the line its previous pass may not have finished. Worker only. */
    private static @Nullable List<List<Span>> streamPass(String key, Lang lang) {
        String code;
        String scope;
        List<List<Span>> before;
        List<IStateStack> ends;
        String prev;
        synchronized (LOCK) {
            Stream s = STREAM_STATE.get(key);
            if (s == null || s.wanted == null) {
                return null;
            }
            code = s.wanted;
            prev = s.code;
            scope = s.scope;
            before = s.lines;
            ends = s.ends;
        }
        IGrammar grammar = lang.load().get();
        List<List<Span>> lines = null;
        List<IStateStack> newEnds = List.of();
        if (grammar != null) {
            boolean resume = grammar.getScopeName().equals(scope) && code.startsWith(prev) && !before.isEmpty();
            int fromLine = resume ? before.size() - 1 : 0;
            IStateStack start = fromLine == 0 ? null : ends.get(fromLine - 1);
            TextMateHighlighter.IncrementalAnalysis a = TextMateHighlighter.analyzeFrom(code, grammar, fromLine, start);
            if (a != null) {
                lines = new ArrayList<>(before.subList(0, fromLine));
                lines.addAll(toLines(code, a.fromOffset(), a.spans()));
                List<IStateStack> all = new ArrayList<>(ends.subList(0, fromLine));
                all.addAll(a.endStates());
                newEnds = all;
            }
        }
        Consumer<List<List<Span>>> then;
        synchronized (LOCK) {
            Stream s = STREAM_STATE.get(key);
            if (s == null) {
                return null;
            }
            then = s.then;
            if (lines != null && grammar != null) {
                s.scope = grammar.getScopeName();
                s.code = code;
                s.lines = List.copyOf(lines);
                s.ends = newEnds;
            }
            if (code.equals(s.wanted)) {
                s.wanted = null;
                s.then = null;
            } else if (s.wanted != null) {
                enqueueLocked("stream\u0000" + key, () -> streamPass(key, lang), null); // more came meanwhile
            }
        }
        if (lines == null || then == null) {
            return null;
        }
        List<List<Span>> done = List.copyOf(lines);
        OffFx.onFx(() -> then.accept(done));
        return null;
    }

    /** Lets go of a stream's state: its block closed (tests, and a block that will not grow again). */
    public static void forgetStream(String key) {
        synchronized (LOCK) {
            STREAM_STATE.remove(key);
        }
    }

    // --- the worker -------------------------------------------------------------------------------------------------

    private static final Object LOCK = new Object();

    /** One piece of work and who waits for its answer. */
    private static final class Job {
        final String key;
        final Callable<@Nullable List<List<Span>>> work;
        final List<Consumer<List<List<Span>>>> thens = new ArrayList<>(1);

        Job(String key, Callable<@Nullable List<List<Span>>> work) {
            this.key = key;
            this.work = work;
        }
    }

    private static final ArrayDeque<Job> QUEUE = new ArrayDeque<>();
    private static final Map<String, Job> PENDING = new HashMap<>();
    private static boolean draining;

    /** Passes over the code, for tests: how many jobs the worker has run. */
    private static long jobs;

    private static void enqueue(
            String key, Callable<@Nullable List<List<Span>>> work, @Nullable Consumer<List<List<Span>>> then) {
        boolean start;
        synchronized (LOCK) {
            start = enqueueLocked(key, work, then);
        }
        if (start) {
            OffFx.start(SITE, SnippetHighlighter::drain);
        }
    }

    /** Queues a job (or adds {@code then} to the same one waiting); true when the worker must be started. */
    private static boolean enqueueLocked(
            String key, Callable<@Nullable List<List<Span>>> work, @Nullable Consumer<List<List<Span>>> then) {
        Job job = PENDING.get(key);
        if (job == null) {
            job = new Job(key, work);
            PENDING.put(key, job);
            QUEUE.add(job);
        }
        if (then != null) {
            job.thens.add(then);
        }
        if (draining) {
            return false;
        }
        draining = true;
        return true;
    }

    /** The worker: runs the queue in order until it is empty. */
    private static void drain() {
        while (true) {
            Job job;
            synchronized (LOCK) {
                job = QUEUE.poll();
                if (job == null) {
                    draining = false;
                    return;
                }
                PENDING.remove(job.key);
                jobs++;
            }
            BlockingSites.enter(SITE);
            List<List<Span>> answer;
            try {
                answer = job.work.call();
            } catch (Exception | LinkageError e) {
                answer = null; // a grammar that throws: the snippet stays plain
            }
            List<Consumer<List<List<Span>>>> thens;
            synchronized (LOCK) {
                thens = List.copyOf(job.thens);
            }
            if (answer != null && !thens.isEmpty()) {
                List<List<Span>> found = answer;
                OffFx.onFx(() -> thens.forEach(t -> t.accept(found)));
            }
        }
    }

    /** Jobs the worker has run so far (tests). */
    public static long jobsRun() {
        synchronized (LOCK) {
            return jobs;
        }
    }

    /**
     * Whether no worker is running (tests): a test that runs the worker in place waits for this first, or its job
     * joins the queue of a worker an earlier test started and is answered later, on that thread.
     */
    public static boolean idle() {
        synchronized (LOCK) {
            return !draining;
        }
    }

    // --- the cache ----------------------------------------------------------------------------------------------

    /** Tokens of snippets already coloured, by grammar and code; an empty list marks code that stays plain. */
    static final Cache CACHE = new Cache(CACHE_CHARS);

    /** A character-bounded LRU of tokenized lines. Thread-safe: filled on the worker, read on FX. */
    static final class Cache {
        private final int maxChars;
        private final LinkedHashMap<String, List<List<Span>>> map = new LinkedHashMap<>(64, 0.75f, true);
        private long chars;

        Cache(int maxChars) {
            this.maxChars = maxChars;
        }

        synchronized @Nullable List<List<Span>> get(String key) {
            return map.get(key);
        }

        synchronized void put(String key, List<List<Span>> lines) {
            if (key.length() > maxChars) {
                return;
            }
            if (map.put(key, lines) == null) {
                chars += key.length();
            }
            var it = map.entrySet().iterator();
            while (chars > maxChars && it.hasNext()) {
                chars -= it.next().getKey().length();
                it.remove();
            }
        }

        synchronized int size() {
            return map.size();
        }

        synchronized void clear() {
            map.clear();
            chars = 0;
        }
    }

    // --- JSON ---------------------------------------------------------------------------------------------------

    private static final JsonFactory JSON = new JsonFactory();

    /** Whether {@code text} is one JSON object or array and nothing else. Pure; reads it once. */
    public static boolean isJson(String text) {
        try (JsonParser p = JSON.createParser(text)) {
            JsonToken first = p.nextToken();
            if (first != JsonToken.START_OBJECT && first != JsonToken.START_ARRAY) {
                return false;
            }
            p.skipChildren();
            return p.nextToken() == null;
        } catch (IOException e) {
            return false;
        }
    }
}
