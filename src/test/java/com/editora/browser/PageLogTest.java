package com.editora.browser;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A tab's console and network log (B4), pure: bounded however much a page logs or fetches, secret headers never kept,
 * the current page's problems for the strip, and who hears what changed. The browser's own events into it: {@link
 * CdpLogEventsTest}; a real page: {@link PageLogChromeTest}.
 */
class PageLogTest {

    private static List<Map.Entry<String, String>> raw(String... pairs) {
        List<Map.Entry<String, String>> out = new ArrayList<>();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            out.add(Map.entry(pairs[i], pairs[i + 1]));
        }
        return out;
    }

    @Test
    void aPageThatLogsAndFetchesWithoutEndKeepsTheLastAndNoMore() {
        PageLog log = new PageLog();
        String longText = "x".repeat(50_000);
        String longUrl = "http://localhost/" + "p".repeat(50_000);
        List<Map.Entry<String, String>> many = new ArrayList<>();
        for (int i = 0; i < 1_000; i++) {
            many.add(Map.entry("X-Header-" + i, "v".repeat(1_000)));
        }
        List<PageLog.Header> headers = PageLog.headers(many);
        List<String> deep = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            deep.add("f" + i + " (" + longUrl + ")");
        }
        long bound = 0;
        for (int round = 0; round < 3; round++) {
            for (int i = 0; i < 2_000; i++) {
                log.message(i, PageLog.Level.ERROR, longText, longUrl, deep);
                String id = "r" + round + "-" + i;
                log.sent(id, i, i, "GET", longUrl, "Fetch", headers, false);
                log.responded(id, 500, "Server Error", headers);
                if (i % 2 == 0) {
                    log.finished(id, i + 1);
                }
            }
            assertEquals(PageLog.CONSOLE_MAX, log.messages().size());
            assertEquals(PageLog.NETWORK_MAX, log.requests().size());
            if (round == 0) {
                bound = log.chars();
            } else {
                assertEquals(bound, log.chars(), "full, it stays the same size");
            }
        }
        // What one full log holds at most: each text, address, stack frame and header list cut to its size.
        long most = PageLog.CONSOLE_MAX * (long) (PageLog.TEXT_MAX + PageLog.URL_MAX * (1 + PageLog.STACK_MAX))
                + PageLog.NETWORK_MAX * (long) (PageLog.URL_MAX + 40 + 2 * PageLog.HEADERS_MAX + 1_000);
        assertTrue(bound <= most, bound + " > " + most);
        PageLog.Message last = log.messages().getLast();
        assertEquals(6_000, last.seq(), "numbers keep growing");
        assertTrue(last.text().length() <= PageLog.TEXT_MAX && last.text().endsWith("…"));
        assertEquals(PageLog.STACK_MAX, last.stack().size());
        assertTrue(log.requests().getLast().url().length() <= PageLog.URL_MAX);
    }

    @Test
    void secretHeadersAreNeverKeptAndTheRestIsCut() {
        List<PageLog.Header> kept = PageLog.headers(raw(
                "Authorization", "Bearer s3cret",
                "cookie", "a=b",
                "Set-Cookie", "id=1; HttpOnly",
                " PROXY-AUTHORIZATION ", "Basic x",
                "Accept", "text/html",
                "X-Long", "y".repeat(2_000)));
        assertEquals(
                List.of(
                        new PageLog.Header("Authorization", PageLog.REDACTED),
                        new PageLog.Header("cookie", PageLog.REDACTED),
                        new PageLog.Header("Set-Cookie", PageLog.REDACTED),
                        new PageLog.Header(" PROXY-AUTHORIZATION ", PageLog.REDACTED)),
                kept.subList(0, 4));
        assertEquals(new PageLog.Header("Accept", "text/html"), kept.get(4));
        assertEquals(512, kept.get(5).value().length(), "a value is cut");
        assertFalse(kept.toString().contains("s3cret") || kept.toString().contains("HttpOnly"));

        List<Map.Entry<String, String>> lots = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            lots.add(Map.entry("H" + i, "v".repeat(100)));
        }
        List<PageLog.Header> cut = PageLog.headers(lots);
        assertEquals("…", cut.getLast().name());
        assertTrue(cut.getLast().value().endsWith("more left out"), "" + cut.getLast());
        assertTrue(cut.size() < 50);
    }

    @Test
    void aTextIsCutOutsideASurrogatePair() {
        assertEquals("abc", PageLog.cap("abc", 3));
        assertEquals("ab…", PageLog.cap("abcd", 3));
        String emoji = "a😀b"; // a, 😀, b
        assertEquals("a…", PageLog.cap(emoji, 3), "the pair is not split");
    }

    @Test
    void requestsGoThroughRedirectsAnswersFailuresAndCancels() {
        PageLog log = new PageLog();
        log.sent("1", 1_000, 10.0, "GET", "http://localhost/a", "Document", List.of(), true);
        log.redirected("1", 302, "Found", List.of(), 10.005);
        log.sent("1", 1_005, 10.005, "GET", "http://localhost/b", "Document", List.of(), true);
        log.responded("1", 200, "OK", List.of());
        log.finished("1", 10.025);
        log.sent("2", 1_010, 10.03, "POST", "http://localhost/api", "XHR", List.of(), false);
        log.failed("2", "net::ERR_CONNECTION_REFUSED", false, 10.04);
        log.sent("3", 1_020, 10.05, "GET", "http://localhost/gone", "Fetch", List.of(), false);
        log.failed("3", "net::ERR_ABORTED", true, 10.06);
        log.sent("4", 1_030, 10.07, "GET", "http://localhost/slow", "Fetch", List.of(), false);
        log.responded("4", 200, "", List.of());
        log.responded("nobody", 500, "", List.of()); // sent before the log started: ignored
        log.finished("nobody", 1);
        log.failed("nobody", "x", false, 1);
        log.redirected("nobody", 301, "", List.of(), 1);

        List<PageLog.Request> r = log.requests();
        assertEquals(5, r.size());
        assertEquals(302, r.get(0).status());
        assertEquals(5, Math.round(r.get(0).millis()), "a hop ends at its redirect");
        assertTrue(r.get(0).done() && !r.get(0).failed());
        assertEquals("http://localhost/b", r.get(1).url());
        assertEquals(20, Math.round(r.get(1).millis()));
        assertEquals("net::ERR_CONNECTION_REFUSED", r.get(2).failure());
        assertTrue(r.get(2).failed() && r.get(2).done());
        assertTrue(r.get(3).canceled() && r.get(3).done() && !r.get(3).failed(), "a cancel is not a failure");
        assertFalse(r.get(4).done(), "answered, still loading");
        assertEquals(1, log.view().failed().size());
        log.failed("5", "", false, 1); // no such request
        log.sent("5", 1_040, 11, "GET", "http://localhost/x", "Fetch", List.of(), false);
        log.failed("5", "", false, 11.5);
        assertEquals("failed", log.requests().getLast().failure(), "a failure without words still says so");
    }

    @Test
    void aRequestThatLeftTheLogIsForgottenByItsId() {
        PageLog log = new PageLog();
        for (int i = 0; i <= PageLog.NETWORK_MAX; i++) {
            log.sent("r" + i, i, i, "GET", "http://localhost/" + i, "Fetch", List.of(), false);
        }
        log.responded("r0", 500, "", List.of()); // the first was dropped: its answer changes nothing
        assertTrue(log.requests().stream().noneMatch(r -> r.status() == 500));
        assertEquals("http://localhost/1", log.requests().getFirst().url());
    }

    @Test
    void theViewIsTheCurrentPagesErrorsAndFailedRequestsSinceAClear() {
        PageLog log = new PageLog();
        AtomicInteger heard = new AtomicInteger();
        Runnable stop = log.onChange(heard::incrementAndGet);
        log.onChange(() -> {
            throw new IllegalStateException("a failing listener does not stop the others");
        });
        log.message(1, PageLog.Level.LOG, "hello", "", List.of());
        log.message(2, PageLog.Level.WARNING, "careful", "", List.of());
        assertEquals(0, heard.get(), "nothing for the strip");
        log.message(3, PageLog.Level.ERROR, "Uncaught Error: a", "http://localhost/app.js:1:1", List.of());
        log.message(
                4,
                PageLog.Level.ERROR,
                "Failed to load resource: the server responded with a status of 404",
                "",
                List.of(),
                true);
        assertEquals(1, heard.get(), "the browser's line about a request is the request's");
        log.sent("1", 5, 5, "GET", "http://localhost/api", "Fetch", List.of(), false);
        log.responded("1", 404, "Not Found", List.of());
        assertEquals(2, heard.get());
        PageLog.View view = log.view();
        assertEquals(
                List.of("Uncaught Error: a"),
                view.errors().stream().map(PageLog.Message::text).toList());
        assertEquals(1, view.failed().size());
        assertEquals(2, view.count());

        log.sent("2", 6, 6, "GET", "http://localhost/next", "Document", List.of(), true);
        assertEquals(3, heard.get(), "a new page");
        assertEquals(0, log.view().count(), "the old page's problems are gone from the strip");
        log.message(7, PageLog.Level.ERROR, "Uncaught Error: b", "", List.of());
        assertEquals(1, log.view().count());
        log.clear();
        assertEquals(5, heard.get());
        assertEquals(0, log.view().count());
        assertEquals(5, log.messages().size(), "the tools still have them all");

        assertEquals(2, log.listenerCount());
        stop.run();
        assertEquals(1, log.listenerCount());
        log.message(8, PageLog.Level.ERROR, "c", "", List.of());
        assertEquals(5, heard.get(), "stopped");
        assertTrue(log.started() > 0);
    }

    @Test
    void aSessionAttachedAgainDoesNotTakeTheReplayedMessagesTwice() {
        PageLog log = new PageLog();
        log.message(1_000, PageLog.Level.LOG, "one", "", List.of());
        log.message(2_000, PageLog.Level.LOG, "two", "", List.of());
        log.reattached();
        log.message(1_000, PageLog.Level.LOG, "one", "", List.of()); // replayed
        log.message(2_000, PageLog.Level.LOG, "two", "", List.of());
        log.message(3_000, PageLog.Level.LOG, "three", "", List.of());
        assertEquals(
                List.of("one", "two", "three"),
                log.messages().stream().map(PageLog.Message::text).toList());
        new PageLog().reattached(); // nothing kept yet: nothing to skip
    }

    @Test
    void levelsReadFromTheBrowsersWords() {
        assertEquals(PageLog.Level.ERROR, PageLog.level("error"));
        assertEquals(PageLog.Level.ERROR, PageLog.level("assert"));
        assertEquals(PageLog.Level.WARNING, PageLog.level("warning"));
        assertEquals(PageLog.Level.WARNING, PageLog.level("WARN"));
        assertEquals(PageLog.Level.INFO, PageLog.level("info"));
        assertEquals(PageLog.Level.DEBUG, PageLog.level("verbose"));
        assertEquals(PageLog.Level.DEBUG, PageLog.level("debug"));
        assertEquals(PageLog.Level.LOG, PageLog.level("log"));
        assertEquals(PageLog.Level.LOG, PageLog.level("table"));
        assertEquals("warning", PageLog.Level.WARNING.word());
    }
}
