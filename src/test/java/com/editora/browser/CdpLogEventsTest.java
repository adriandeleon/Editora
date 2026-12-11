package com.editora.browser;

import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Chrome's console and network events into a {@link PageLog} (B4), from messages as Chrome 158 sends them. */
class CdpLogEventsTest {

    private static final ObjectMapper M = new ObjectMapper();
    private static final String TARGET = "8E1F0C2B";

    private static void apply(PageLog log, String method, String params) throws Exception {
        assertTrue(CdpLogEvents.wanted(method), method);
        CdpLogEvents.apply(log, TARGET, method, M.readTree(params));
    }

    @Test
    void consoleCallsBecomeLinesWithTheirFormatFilledAndWhereTheyCameFrom() throws Exception {
        PageLog log = new PageLog();
        apply(log, "Runtime.consoleAPICalled", """
                {"type":"log","timestamp":1797000000123.5,"executionContextId":1,
                 "args":[{"type":"string","value":"%s has %d items%c, see"},{"type":"string","value":"cart"},
                         {"type":"number","value":3,"description":"3"},{"type":"string","value":"color: red"},
                         {"type":"object","className":"Object","description":"Object","objectId":"1"},
                         {"type":"number","unserializableValue":"NaN","description":"NaN"},
                         {"type":"undefined"},{"type":"boolean","value":true}],
                 "stackTrace":{"callFrames":[{"functionName":"add","url":"http://localhost:5173/cart.js",
                   "lineNumber":41,"columnNumber":6}]}}""");
        apply(log, "Runtime.consoleAPICalled", """
                {"type":"assert","timestamp":1797000000124,"args":[{"type":"string","value":"total > 0"}],
                 "stackTrace":{"callFrames":[{"functionName":"","url":"http://localhost:5173/a.js","lineNumber":0,
                   "columnNumber":0},{"functionName":"outer","url":"http://localhost:5173/a.js","lineNumber":9,
                   "columnNumber":2}]}}""");
        apply(log, "Runtime.consoleAPICalled", """
                {"type":"warning","timestamp":1797000000125,"args":[{"type":"string","value":"100%% sure %x"}]}""");
        apply(log, "Runtime.consoleAPICalled", """
                {"type":"assert","timestamp":1797000000126,"args":[]}""");

        List<PageLog.Message> m = log.messages();
        assertEquals("cart has 3 items, see Object NaN undefined true", m.get(0).text());
        assertEquals(PageLog.Level.LOG, m.get(0).level());
        assertEquals(1797000000123L, m.get(0).time());
        assertEquals("http://localhost:5173/cart.js:42:7", m.get(0).where(), "counted from 1");
        assertTrue(m.get(0).stack().isEmpty(), "a plain log keeps no stack");
        assertEquals("Assertion failed: total > 0", m.get(1).text());
        assertEquals(PageLog.Level.ERROR, m.get(1).level());
        assertEquals(
                List.of("http://localhost:5173/a.js:1:1", "outer (http://localhost:5173/a.js:10:3)"),
                m.get(1).stack());
        assertEquals("100% sure %x", m.get(2).text());
        assertEquals("", m.get(2).where());
        assertEquals("Assertion failed", m.get(3).text());
    }

    @Test
    void anUncaughtExceptionIsAnErrorWithItsFirstLineAndStack() throws Exception {
        PageLog log = new PageLog();
        apply(log, "Runtime.exceptionThrown", """
                {"timestamp":1797000000200,"exceptionDetails":{"exceptionId":1,"text":"Uncaught","lineNumber":4,
                 "columnNumber":10,"url":"http://localhost:5173/main.js","scriptId":"5",
                 "stackTrace":{"callFrames":[{"functionName":"render","url":"http://localhost:5173/main.js",
                   "lineNumber":4,"columnNumber":10}]},
                 "exception":{"type":"object","subtype":"error","className":"TypeError",
                   "description":"TypeError: x is undefined\\n    at render (http://localhost:5173/main.js:5:11)"}}}""");
        apply(log, "Runtime.exceptionThrown", """
                {"timestamp":1797000000201,"exceptionDetails":{"exceptionId":2,"text":"Uncaught","lineNumber":0,
                 "columnNumber":0,"exception":{"type":"string","value":"a string"},
                 "stackTrace":{"callFrames":[{"functionName":"","url":"http://localhost:5173/s.js",
                   "lineNumber":2,"columnNumber":3}]}}}""");
        apply(log, "Runtime.exceptionThrown", """
                {"timestamp":1797000000202,"exceptionDetails":{"exceptionId":3,
                 "text":"Uncaught SyntaxError: Unexpected token '}'","lineNumber":0,"columnNumber":0}}""");

        List<PageLog.Message> m = log.messages();
        assertEquals("Uncaught TypeError: x is undefined", m.get(0).text());
        assertEquals(PageLog.Level.ERROR, m.get(0).level());
        assertEquals("http://localhost:5173/main.js:5:11", m.get(0).where());
        assertEquals(
                List.of("render (http://localhost:5173/main.js:5:11)"), m.get(0).stack());
        assertEquals("Uncaught a string", m.get(1).text());
        assertEquals("http://localhost:5173/s.js:3:4", m.get(1).where(), "from the stack when it has no url");
        assertEquals("Uncaught SyntaxError: Unexpected token '}'", m.get(2).text());
        assertEquals("", m.get(2).where());
        assertEquals(3, log.view().errors().size());
    }

    @Test
    void theBrowsersOwnLinesAreKeptAndThoseAboutARequestMarked() throws Exception {
        PageLog log = new PageLog();
        apply(log, "Log.entryAdded", """
                {"entry":{"source":"network","level":"error","timestamp":1797000000300,
                 "text":"Failed to load resource: the server responded with a status of 404 (Not Found)",
                 "url":"http://localhost:5173/api/x","networkRequestId":"7"}}""");
        apply(log, "Log.entryAdded", """
                {"entry":{"source":"intervention","level":"warning","timestamp":1797000000301,
                 "text":"Slow network is detected","url":"http://localhost:5173/","lineNumber":3}}""");
        apply(log, "Log.entryAdded", """
                {"entry":{"source":"other","level":"verbose","timestamp":1797000000302,"text":"quiet"}}""");
        List<PageLog.Message> m = log.messages();
        assertTrue(m.get(0).network());
        assertEquals("http://localhost:5173/api/x", m.get(0).where());
        assertEquals(PageLog.Level.WARNING, m.get(1).level());
        assertFalse(m.get(1).network());
        assertEquals("http://localhost:5173/:4", m.get(1).where());
        assertEquals(PageLog.Level.DEBUG, m.get(2).level());
        assertEquals(0, log.view().count(), "the request's own row says it");
    }

    @Test
    void requestsAreFollowedFromSentToFinishedThroughARedirectAndAFailure() throws Exception {
        PageLog log = new PageLog();
        apply(log, "Network.requestWillBeSent", """
                {"requestId":"L1","loaderId":"L1","documentURL":"http://localhost:5173/","frameId":"8E1F0C2B",
                 "request":{"url":"http://localhost:5173/","method":"GET","headers":{"Cookie":"a=b","Accept":"*/*"}},
                 "timestamp":100.0,"wallTime":1797000000.5,"type":"Document","initiator":{"type":"other"}}""");
        assertEquals(1, log.requests().size());
        apply(log, "Network.requestWillBeSent", """
                {"requestId":"L1","loaderId":"L1","frameId":"8E1F0C2B",
                 "request":{"url":"http://localhost:5173/home","urlFragment":"#top","method":"GET","headers":{}},
                 "redirectResponse":{"status":301,"statusText":"Moved Permanently","headers":{"Location":"/home",
                   "Set-Cookie":"s=1"}},
                 "timestamp":100.01,"wallTime":1797000000.51,"type":"Document"}""");
        apply(log, "Network.responseReceived", """
                {"requestId":"L1","type":"Document","timestamp":100.02,
                 "response":{"url":"http://localhost:5173/home","status":200,"statusText":"OK","headers":{}}}""");
        apply(log, "Network.loadingFinished", """
                {"requestId":"L1","timestamp":100.03,"encodedDataLength":512}""");
        apply(log, "Network.requestWillBeSent", """
                {"requestId":"9.2","loaderId":"L1","frameId":"CHILD","type":"Fetch",
                 "request":{"url":"http://localhost:5173/api","method":"POST","headers":{"authorization":"x"}},
                 "timestamp":100.1,"wallTime":1797000000.6}""");
        apply(log, "Network.loadingFailed", """
                {"requestId":"9.2","timestamp":100.2,"type":"Fetch","errorText":"net::ERR_BLOCKED_BY_CLIENT",
                 "canceled":false,"blockedReason":"inspector"}""");
        apply(log, "Network.requestWillBeSent", """
                {"requestId":"L2","loaderId":"L2","frameId":"OTHERFRAME","type":"Document",
                 "request":{"url":"http://localhost:5173/frame","headers":{}},"timestamp":101,"wallTime":1797000001}""");

        List<PageLog.Request> r = log.requests();
        assertEquals(4, r.size(), "" + r);
        assertEquals(301, r.get(0).status());
        assertTrue(r.get(0).sent().contains(new PageLog.Header("Cookie", PageLog.REDACTED)));
        assertTrue(r.get(0).received().contains(new PageLog.Header("Set-Cookie", PageLog.REDACTED)));
        assertEquals(1797000000500L, r.get(0).time());
        assertEquals("http://localhost:5173/home#top", r.get(1).url());
        assertEquals(200, r.get(1).status());
        assertEquals(20, Math.round(r.get(1).millis()));
        assertEquals("POST", r.get(2).method());
        assertEquals("net::ERR_BLOCKED_BY_CLIENT (blocked: inspector)", r.get(2).failure());
        assertTrue(r.get(2).sent().contains(new PageLog.Header("authorization", PageLog.REDACTED)));
        assertEquals("GET", r.get(3).method(), "a request with no method is a GET");

        // A subframe's document is not a new page: the main frame's was.
        assertEquals(1, log.view().failed().size(), "the failed fetch, on the page the main frame loaded");
    }

    @Test
    void otherEventsAreNotTheLogs() throws Exception {
        assertFalse(CdpLogEvents.wanted("Page.screencastFrame"));
        assertFalse(CdpLogEvents.wanted("Network.dataReceived"));
        PageLog log = new PageLog();
        CdpLogEvents.apply(log, TARGET, "Network.dataReceived", M.readTree("{\"requestId\":\"1\"}"));
        assertTrue(log.messages().isEmpty() && log.requests().isEmpty());
        JsonNode empty = M.readTree("{}");
        assertEquals(List.of(), CdpLogEvents.headers(empty));
        assertEquals(List.of(), CdpLogEvents.headers(M.readTree("[]")));
        assertEquals("undefined", CdpLogEvents.remote(empty));
        assertEquals("", CdpLogEvents.format(List.of()));
        assertEquals("50% a b", CdpLogEvents.format(List.of("50%% %s", "a", "b")));
        assertEquals("%s alone", CdpLogEvents.format(List.of("%s alone")), "no argument left for it");
    }
}
