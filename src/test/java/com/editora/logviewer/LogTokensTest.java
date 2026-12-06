package com.editora.logviewer;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LogTokensTest {

    /** Each token's text → its class, in line order. */
    private static Map<String, String> parts(String line) {
        Map<String, String> out = new LinkedHashMap<>();
        List<LogTokens.Token> tokens = LogTokens.of(line);
        int last = 0;
        for (LogTokens.Token t : tokens) {
            assertTrue(t.start() >= last && t.end() > t.start() && t.end() <= line.length(), "ordered: " + tokens);
            last = t.end();
            out.put(line.substring(t.start(), t.end()), t.styleClass());
        }
        return out;
    }

    @Test
    void springBoot3Line() {
        Map<String, String> p = parts("2026-12-06T10:30:45.123+01:00  INFO 4242 --- [demo] [           main] "
                + "c.e.d.DemoApplication                    : Started DemoApplication in 1.9 seconds");
        assertEquals("log-timestamp", p.get("2026-12-06T10:30:45.123+01:00"));
        assertEquals("log-level-info", p.get("INFO"));
        assertEquals("log-pid", p.get("4242"));
        assertEquals("log-punctuation", p.get("---"));
        assertEquals("log-thread", p.get("[demo]"));
        assertEquals("log-thread", p.get("[           main]"));
        assertEquals("log-logger", p.get("c.e.d.DemoApplication"));
        assertEquals("log-punctuation", p.get(":"));
        assertEquals(8, p.size(), p.toString()); // nothing in the message
    }

    @Test
    void springBoot2ErrorWithException() {
        Map<String, String> p = parts("2024-01-15 10:30:45.123 ERROR 12345 --- [nio-8080-exec-1] "
                + "o.a.c.c.C.[.[.[/].[dispatcherServlet]    : Servlet.service() threw java.lang.NullPointerException");
        assertEquals("log-level-error", p.get("ERROR"));
        assertEquals("log-thread", p.get("[nio-8080-exec-1]"));
        assertEquals("log-exception", p.get("java.lang.NullPointerException"));
    }

    @Test
    void logbackLayout() {
        Map<String, String> p = parts("10:30:45.123 [main] WARN  com.example.Foo - disk almost full");
        assertEquals("log-timestamp", p.get("10:30:45.123"));
        assertEquals("log-thread", p.get("[main]"));
        assertEquals("log-level-warn", p.get("WARN"));
        assertEquals("log-logger", p.get("com.example.Foo"));
        assertEquals("log-punctuation", p.get("-"));
    }

    @Test
    void log4jLayout() {
        Map<String, String> p = parts("2024-01-15 10:30:45,123 DEBUG [worker-2] com.example.Cache: miss key=user:42");
        assertEquals("log-level-debug", p.get("DEBUG"));
        assertEquals("log-thread", p.get("[worker-2]"));
        assertEquals("log-logger", p.get("com.example.Cache"));
        assertEquals("log-key", p.get("key"));
    }

    @Test
    void mavenLineKeepsItsMessageColonOutOfTheHeader() {
        Map<String, String> p = parts("[INFO] Downloading from central: https://repo.maven.apache.org/x.pom");
        assertEquals(Map.of("[INFO]", "log-level-info"), p);
    }

    @Test
    void stackTrace() {
        Map<String, String> p = parts("\tat com.example.Foo.bar(Foo.java:12)");
        assertEquals("log-frame", p.get("at com.example.Foo.bar("));
        assertEquals("log-location", p.get("Foo.java:12"));
        assertEquals("log-frame", p.get(")"));
        assertEquals("log-frame", parts("\t... 42 more").get("... 42 more"));
        Map<String, String> cause = parts("Caused by: java.io.IOException: Broken pipe");
        assertEquals("log-exception-cause", cause.get("Caused by:"));
        assertEquals("log-exception", cause.get("java.io.IOException"));
        assertEquals("log-frame", parts("  File \"app.py\", line 3, in main").get("File \"app.py\", line 3, in main"));
    }

    @Test
    void bannerAndPlainText() {
        assertEquals(
                "log-banner",
                parts(" :: Spring Boot ::                (v3.4.0)")
                        .values()
                        .iterator()
                        .next());
        assertTrue(LogTokens.of("hello world").isEmpty());
        assertTrue(LogTokens.of("").isEmpty());
        // A lowercase "error" in prose is not a level, nor a file name with a level word in it.
        assertTrue(LogTokens.of("no error here").isEmpty());
        assertTrue(LogTokens.of("see ERROR_CODES.md").isEmpty());
    }

    @Test
    void timestampWithoutLevelIsStillDrawn() {
        assertEquals(
                Map.of("Dec 06, 2026 10:30:45 AM", "log-timestamp"),
                parts("Dec 06, 2026 10:30:45 AM com.example.Foo main"));
        assertEquals("log-level-info", parts("INFO: Server started").get("INFO"));
    }

    @Test
    void longLineCostsOnlyItsPrefix() {
        String line = "2024-01-15 10:30:45 ERROR x - " + "a".repeat(100_000) + " java.lang.IllegalStateException";
        Map<String, String> p = parts(line);
        assertEquals("log-level-error", p.get("ERROR"));
        assertTrue(!p.containsKey("java.lang.IllegalStateException"), "past the scan limit");
    }
}
