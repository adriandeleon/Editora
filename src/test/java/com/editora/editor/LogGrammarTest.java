package com.editora.editor;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

import com.editora.editor.highlight.GrammarRegistry;
import com.editora.editor.highlight.TextMateHighlighter;
import org.eclipse.tm4e.core.grammar.IGrammar;
import org.eclipse.tm4e.core.grammar.IToken;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The bundled {@code source.log} grammar draws a {@code .log} file's lines in the parts the Run and Output consoles
 * draw (com.editora.logviewer.LogTokens): timestamp, level, Spring Boot's process id, thread and logger, exceptions,
 * and a stack trace's frames with their source location.
 */
class LogGrammarTest {

    private static final IGrammar LOG = GrammarRegistry.shared().forFileName("app.log");

    /** Each non-blank token of {@code line} → its style class. */
    private static Map<String, String> styles(String line) {
        Map<String, String> out = new LinkedHashMap<>();
        var result = LOG.tokenizeLine(line + "\n", null, Duration.ofSeconds(5));
        for (IToken t : result.getTokens()) {
            int start = Math.min(t.getStartIndex(), line.length());
            int end = Math.min(t.getEndIndex(), line.length());
            if (end > start && !line.substring(start, end).isBlank()) {
                out.put(line.substring(start, end).strip(), TextMateHighlighter.styleForScopes(t.getScopes()));
            }
        }
        return out;
    }

    @Test
    void springBootLine() {
        Map<String, String> s = styles("2026-12-06T10:30:45.123+01:00  WARN 4242 --- [demo] [           main] "
                + "c.e.d.DemoApplication                    : Pool is slow");
        assertEquals("log-timestamp", s.get("2026-12-06T10:30:45.123+01:00"));
        assertEquals("log-warn", s.get("WARN"));
        assertEquals("log-pid", s.get("4242"));
        assertEquals("log-punctuation", s.get("---"));
        assertEquals("log-thread", s.get("[demo]"));
        assertEquals("log-thread", s.get("[           main]"));
        assertEquals("log-logger", s.get("c.e.d.DemoApplication"));
        assertEquals("log-punctuation", s.get(":"));
    }

    @Test
    void stackTrace() {
        Map<String, String> frame = styles("\tat com.example.Foo.bar(Foo.java:12)");
        assertEquals("log-frame", frame.get("at com.example.Foo.bar("));
        assertEquals("log-location", frame.get("Foo.java:12"));
        Map<String, String> cause = styles("Caused by: java.io.IOException: Broken pipe");
        assertEquals("log-exception-cause", cause.get("Caused by:"));
        assertEquals("log-exception", cause.get("java.io.IOException"));
        assertEquals("log-frame", styles("\t... 42 more").get("... 42 more"));
    }

    @Test
    void bracketedLevelIsNotAThread() {
        Map<String, String> s = styles("12:00:01 [ERROR] boom");
        assertEquals("log-error", s.get("ERROR"));
    }
}
