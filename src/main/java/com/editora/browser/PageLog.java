package com.editora.browser;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Logger;

import org.jspecify.annotations.Nullable;

/**
 * One tab's console and network, as its pages made them (docs/ade-browser.md, B4): what {@code browser_console} and
 * {@code browser_network} report, and what the Preview pane's strip and its stripe count show. An engine fills it
 * ({@link BrowserTab#log}); nothing fills one before it is asked for, so a page nobody asks about costs nothing.
 *
 * <p><b>Bounded.</b> It keeps the last {@link #CONSOLE_MAX} messages and the last {@link #NETWORK_MAX} requests, and
 * cuts each text, address and header list to a size, so a page that logs or fetches without end does not grow it: the
 * oldest go. Each message and request has a number ({@link Message#seq}, {@link Request#seq}) that only grows, so a
 * reader that keeps the last number it saw gets what came since, and learns how many were dropped in between.
 *
 * <p><b>Secrets.</b> The {@code Authorization}, {@code Proxy-Authorization}, {@code Cookie} and {@code Set-Cookie}
 * headers are kept as {@link #REDACTED}: their values never reach this object, so no reader can show them.
 *
 * <p><b>The current page.</b> The Preview pane shows the errors and failed requests of the page the tab is on now, as a
 * browser's console does: a new main-frame document starts a new page ({@link #view}), and the user's Clear does too.
 * The agent's tools read by number instead, across pages. Thread-safe: the engine records on its connection's thread,
 * the tools and the pane read on theirs.
 */
public final class PageLog {

    private static final Logger LOG = Logger.getLogger(PageLog.class.getName());

    /** The most console messages kept; the oldest go first. */
    public static final int CONSOLE_MAX = 500;

    /** The most requests kept; the oldest go first. */
    public static final int NETWORK_MAX = 300;

    /** A message's text, at most (characters); longer is cut with an ellipsis. */
    static final int TEXT_MAX = 2_000;

    /** An address, at most. */
    static final int URL_MAX = 2_048;

    /** The most stack frames kept with a message. */
    static final int STACK_MAX = 5;

    /** A request's headers each way, at most (characters of names and values). */
    static final int HEADERS_MAX = 4_096;

    /** What a secret header's value is kept as. */
    public static final String REDACTED = "[redacted]";

    /** The headers whose values are never kept (lower case). */
    static final Set<String> SECRET_HEADERS = Set.of("authorization", "proxy-authorization", "cookie", "set-cookie");

    /** A console message's level, the most serious first. */
    public enum Level {
        ERROR,
        WARNING,
        INFO,
        LOG,
        DEBUG;

        /** Its name as the tools write it: {@code error}, {@code warning}, … */
        public String word() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /**
     * A console message, or an exception the page did not catch: its number, when ({@code time}, ms since the epoch),
     * its level and text, where it came from ({@code url:line:column}, or "") and the top of its stack. {@code
     * network}: the browser's own line about a request ("Failed to load resource: … 404"), which the strip leaves to
     * the request's row.
     */
    public record Message(
            long seq, long time, Level level, String text, String where, List<String> stack, boolean network) {}

    /** A header as kept: its name, and its value or {@link #REDACTED}. */
    public record Header(String name, String value) {}

    /**
     * A request: its number, when it was sent (ms since the epoch), the method, address and kind ({@code Document},
     * {@code Fetch}, {@code Script}, …), the response's status and status text (0 and "" while none came), why it
     * failed ({@code net::ERR_CONNECTION_REFUSED}; null when it did not), whether it was cancelled, how long it took
     * (ms; -1 while it runs), and the headers sent and received.
     */
    public record Request(
            long seq,
            long time,
            String method,
            String url,
            String type,
            int status,
            String statusText,
            @Nullable String failure,
            boolean canceled,
            double millis,
            List<Header> sent,
            List<Header> received) {

        /** Whether it is over: finished, failed or cancelled. */
        public boolean done() {
            return millis >= 0 || failure != null || canceled;
        }

        /** Whether it failed: no answer (other than a cancel), or an HTTP error status (400 and up). */
        public boolean failed() {
            return !canceled && (failure != null || status >= 400);
        }
    }

    /** The current page's errors and failed requests, for the Preview pane's strip, oldest first. */
    public record View(List<Message> errors, List<Request> failed) {

        /** How many problems: the stripe's count. */
        public int count() {
            return errors.size() + failed.size();
        }
    }

    /** A request on its way: what {@link Request} snapshots. Guarded by the log. */
    private static final class Pending {
        final long seq;
        final String id;
        final long time;
        final double start;
        final String method;
        final String url;
        final String type;
        final List<Header> sent;
        int status;
        String statusText = "";

        @Nullable
        String failure;

        boolean canceled;
        double millis = -1;
        List<Header> received = List.of();

        Pending(
                long seq,
                String id,
                long time,
                double start,
                String method,
                String url,
                String type,
                List<Header> sent) {
            this.seq = seq;
            this.id = id;
            this.time = time;
            this.start = start;
            this.method = method;
            this.url = url;
            this.type = type;
            this.sent = sent;
        }

        Request snapshot() {
            return new Request(
                    seq, time, method, url, type, status, statusText, failure, canceled, millis, sent, received);
        }

        boolean failed() {
            return !canceled && (failure != null || status >= 400);
        }

        void end(double at) {
            if (millis < 0) {
                millis = Math.max(0, (at - start) * 1000);
            }
        }
    }

    private final ArrayDeque<Message> messages = new ArrayDeque<>(); // guarded by this
    private final ArrayDeque<Pending> requests = new ArrayDeque<>(); // guarded by this
    /** The requests kept by the engine's id; at most {@link #NETWORK_MAX}, as each is also in {@link #requests}. */
    private final Map<String, Pending> byId = new HashMap<>(); // guarded by this

    private long messageSeq; // guarded by this
    private long requestSeq; // guarded by this
    /** The first numbers of the current page's messages and requests (a new document or a Clear moves them). */
    private long pageMessages = 1; // guarded by this

    private long pageRequests = 1; // guarded by this
    /** Console messages at or before this time are not taken again: a session attached again replays them. */
    private long replayFloor = Long.MIN_VALUE; // guarded by this

    private final long started = System.currentTimeMillis();
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();

    /** When it started recording, ms since the epoch. */
    public long started() {
        return started;
    }

    // --- recording (the engine) ------------------------------------------------------------------------------------

    /** A console message or an uncaught exception, at {@code time} (ms since the epoch). */
    void message(long time, Level level, String text, String where, List<String> stack) {
        message(time, level, text, where, stack, false);
    }

    /** As {@link #message(long, Level, String, String, List)}; {@code network}: the browser's line about a request. */
    void message(long time, Level level, String text, String where, List<String> stack, boolean network) {
        boolean problem = level == Level.ERROR && !network;
        synchronized (this) {
            if (time <= replayFloor) {
                return; // already kept, before the session was attached again
            }
            List<String> top = new ArrayList<>(Math.min(stack.size(), STACK_MAX));
            for (int i = 0; i < stack.size() && i < STACK_MAX; i++) {
                top.add(cap(stack.get(i), URL_MAX));
            }
            messages.addLast(new Message(
                    ++messageSeq, time, level, cap(text, TEXT_MAX), cap(where, URL_MAX), List.copyOf(top), network));
            while (messages.size() > CONSOLE_MAX) {
                messages.removeFirst();
            }
        }
        if (problem) {
            changed();
        }
    }

    /**
     * The session is attached again: the console messages the browser replays then are not taken twice (those up to
     * the last kept one's time).
     */
    synchronized void reattached() {
        Message last = messages.peekLast();
        if (last != null) {
            replayFloor = last.time();
        }
    }

    /**
     * Request {@code id} was sent at {@code start} (seconds on the engine's clock) and {@code time} (ms since the
     * epoch). {@code newPage}: it is the main frame's new document, so the current page starts here.
     */
    void sent(
            String id,
            long time,
            double start,
            String method,
            String url,
            String type,
            List<Header> headers,
            boolean newPage) {
        synchronized (this) {
            Pending p = new Pending(++requestSeq, id, time, start, method, cap(url, URL_MAX), type, headers);
            if (newPage) {
                pageRequests = p.seq;
                pageMessages = messageSeq + 1;
            }
            requests.addLast(p);
            byId.put(id, p);
            while (requests.size() > NETWORK_MAX) {
                Pending gone = requests.removeFirst();
                byId.remove(gone.id, gone);
            }
        }
        if (newPage) {
            changed();
        }
    }

    /** Request {@code id} was answered: its status, status text and headers. */
    void responded(String id, int status, String statusText, List<Header> headers) {
        boolean problem;
        synchronized (this) {
            Pending p = byId.get(id);
            if (p == null) {
                return; // dropped already, or sent before the log started
            }
            p.status = status;
            p.statusText = cap(statusText, 200);
            p.received = headers;
            problem = p.failed();
        }
        if (problem) {
            changed();
        }
    }

    /** Request {@code id} was redirected at {@code at} with {@code status}: that hop is over; the next is sent. */
    void redirected(String id, int status, String statusText, List<Header> headers, double at) {
        synchronized (this) {
            Pending p = byId.get(id);
            if (p == null) {
                return;
            }
            p.status = status;
            p.statusText = cap(statusText, 200);
            p.received = headers;
            p.end(at);
            byId.remove(id, p);
        }
    }

    /** Request {@code id} finished loading at {@code at}. */
    void finished(String id, double at) {
        synchronized (this) {
            Pending p = byId.get(id);
            if (p != null) {
                p.end(at);
            }
        }
    }

    /** Request {@code id} failed at {@code at}: {@code errorText}, or cancelled. */
    void failed(String id, String errorText, boolean canceled, double at) {
        boolean problem;
        synchronized (this) {
            Pending p = byId.get(id);
            if (p == null) {
                return;
            }
            p.failure = errorText.isEmpty() ? "failed" : cap(errorText, 200);
            p.canceled = canceled;
            p.end(at);
            problem = p.failed();
        }
        if (problem) {
            changed();
        }
    }

    // --- reading ---------------------------------------------------------------------------------------------------

    /** Every message kept, oldest first. */
    public synchronized List<Message> messages() {
        return List.copyOf(messages);
    }

    /** Every request kept, oldest first, as they are now. */
    public synchronized List<Request> requests() {
        List<Request> out = new ArrayList<>(requests.size());
        for (Pending p : requests) {
            out.add(p.snapshot());
        }
        return out;
    }

    /**
     * The current page's errors and failed requests, since its document or the last {@link #clear}. The browser's own
     * console line about a failed request is left out: the request is there.
     */
    public synchronized View view() {
        List<Message> errors = new ArrayList<>();
        for (Message m : messages) {
            if (m.seq() >= pageMessages && m.level() == Level.ERROR && !m.network()) {
                errors.add(m);
            }
        }
        List<Request> failed = new ArrayList<>();
        for (Pending p : requests) {
            if (p.seq >= pageRequests && p.failed()) {
                failed.add(p.snapshot());
            }
        }
        return new View(List.copyOf(errors), List.copyOf(failed));
    }

    /** The user cleared the strip: {@link #view} starts again from now. The tools' readings are not touched. */
    public void clear() {
        synchronized (this) {
            pageMessages = messageSeq + 1;
            pageRequests = requestSeq + 1;
        }
        changed();
    }

    /**
     * {@code listener} hears that {@link #view} may have changed (an error, a failed request, a new page, a Clear),
     * on the recording thread, until the returned stop runs. It returns at once: a page that throws a thousand errors
     * a second calls it a thousand times, so it coalesces what it does with them.
     */
    public Runnable onChange(Runnable listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    /** How many listeners hear the changes (tests: what a closed pane left behind). */
    int listenerCount() {
        return listeners.size();
    }

    /**
     * About how many characters it holds now: its texts, addresses, stacks and headers (the measurement in
     * docs/ade-browser.md, and the test that a chatty page does not grow it).
     */
    synchronized long chars() {
        long n = 0;
        for (Message m : messages) {
            n += m.text().length() + m.where().length();
            for (String s : m.stack()) {
                n += s.length();
            }
        }
        for (Pending p : requests) {
            n += p.url.length() + p.method.length() + p.type.length() + p.statusText.length();
            n += headerChars(p.sent) + headerChars(p.received);
        }
        return n;
    }

    private static long headerChars(List<Header> headers) {
        long n = 0;
        for (Header h : headers) {
            n += h.name().length() + h.value().length();
        }
        return n;
    }

    private void changed() {
        for (Runnable l : listeners) {
            try {
                l.run();
            } catch (RuntimeException e) {
                LOG.log(java.util.logging.Level.WARNING, "ADE browser: a page log listener failed", e);
            }
        }
    }

    // --- shaping ---------------------------------------------------------------------------------------------------

    /**
     * {@code raw} (name and value pairs, in order) as kept: secret values {@link #REDACTED}, each value cut, and no
     * more than {@link #HEADERS_MAX} characters in all (a last {@code …} header says some were left out).
     */
    static List<Header> headers(List<Map.Entry<String, String>> raw) {
        List<Header> out = new ArrayList<>(Math.min(raw.size(), 32));
        int used = 0;
        for (Map.Entry<String, String> h : raw) {
            String name = cap(h.getKey(), 100);
            String value = SECRET_HEADERS.contains(h.getKey().strip().toLowerCase(Locale.ROOT))
                    ? REDACTED
                    : cap(h.getValue(), 512);
            used += name.length() + value.length();
            if (used > HEADERS_MAX) {
                out.add(new Header("…", (raw.size() - out.size()) + " more left out"));
                break;
            }
            out.add(new Header(name, value));
        }
        return List.copyOf(out);
    }

    /** {@code s} at most {@code max} characters, cut with an ellipsis, never inside a surrogate pair. */
    static String cap(String s, int max) {
        if (s.length() <= max) {
            return s;
        }
        int end = max - 1;
        if (end > 0 && Character.isHighSurrogate(s.charAt(end - 1))) {
            end--;
        }
        return s.substring(0, end) + "…";
    }

    /** The console's level for a CDP or BiDi level word ({@code error}, {@code warning}, {@code verbose}, …). */
    static Level level(String word) {
        return switch (word.toLowerCase(Locale.ROOT)) {
            case "error", "assert" -> Level.ERROR;
            case "warning", "warn" -> Level.WARNING;
            case "info" -> Level.INFO;
            case "debug", "verbose" -> Level.DEBUG;
            default -> Level.LOG;
        };
    }
}
