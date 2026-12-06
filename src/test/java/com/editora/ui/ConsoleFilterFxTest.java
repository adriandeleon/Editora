package com.editora.ui;

import com.editora.logviewer.LogLevel;
import com.editora.logviewer.LogQuery;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Run console's filter ({@link ConsoleFilter}): a level floor and patterns over a Spring Boot run's output, kept
 * by record so a stack trace stays with its ERROR line, following output as it arrives, and following the console
 * when it drops its oldest lines or is cleared.
 */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ConsoleFilterFxTest {

    private static final String[] RUN = {
        "2026-12-06T10:30:45.100+01:00  INFO 4242 --- [demo] [           main] c.e.d.DemoApplication : Starting",
        "2026-12-06T10:30:45.200+01:00 DEBUG 4242 --- [demo] [           main] c.e.d.Pool : pool size 4",
        "2026-12-06T10:30:45.300+01:00 ERROR 4242 --- [demo] [           main] c.e.d.Pool : connect failed",
        "java.net.ConnectException: Connection refused",
        "\tat c.e.d.Pool.open(Pool.java:42)",
        "2026-12-06T10:30:45.400+01:00  INFO 4242 --- [demo] [           main] c.e.d.DemoApplication : Started",
    };

    @BeforeAll
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private static RunPanel run() throws Exception {
        RunPanel p = FxTestSupport.callOnFx(() -> new RunPanel(() -> {}));
        FxTestSupport.runOnFx(() -> {
            p.started("java -jar demo.jar");
            for (String line : RUN) {
                p.appendOutput(line, false);
            }
        });
        return p;
    }

    /** The text on screen, once the filter's pass for what was appended so far has run. */
    private static String shown(RunPanel p) throws Exception {
        FxTestSupport.runOnFx(() -> {}); // the filter's pass is queued behind the appends
        return FxTestSupport.callOnFx(() -> p.shownArea().getText());
    }

    private static void filter(RunPanel p, LogLevel level, LogQuery query) throws Exception {
        FxTestSupport.runOnFx(() -> {
            if (!p.filter().isOpen()) {
                p.toggleFilter();
            }
            p.filter().setFilter(level, query);
        });
    }

    @Test
    void levelFloorKeepsTheErrorWithItsTrace() throws Exception {
        RunPanel p = run();
        filter(p, LogLevel.ERROR, LogQuery.NONE);
        assertEquals(RUN[2] + "\n" + RUN[3] + "\n" + RUN[4] + "\n", shown(p));
        CodeArea filtered = FxTestSupport.field(p, "filtered");
        assertSame(filtered, FxTestSupport.callOnFx(p::shownArea), "the filtered lines stand in for the console");
        // The lines keep their colours: the level token is drawn as in the console.
        assertTrue(
                FxTestSupport.callOnFx(() -> filtered.getStyleOfChar(RUN[2].indexOf("ERROR") + 1))
                        .contains("log-level-error"),
                "the ERROR token keeps its colour");

        // Output that arrives while the filter is set is filtered as it comes.
        String warn = "2026-12-06T10:30:46.000+01:00  WARN 4242 --- [demo] [           main] c.e.d.Pool : slow";
        String error = "2026-12-06T10:30:47.000+01:00 ERROR 4242 --- [demo] [           main] c.e.d.Pool : gave up";
        FxTestSupport.runOnFx(() -> {
            p.appendOutput(warn, false);
            p.appendOutput(error, false);
        });
        assertTrue(shown(p).endsWith(RUN[4] + "\n" + error + "\n"), shown(p));

        // Closing the bar shows all of the output again.
        FxTestSupport.runOnFx(p::toggleFilter);
        CodeArea output = FxTestSupport.field(p, "output");
        assertSame(output, FxTestSupport.callOnFx(p::shownArea));
        assertTrue(shown(p).contains(warn));
    }

    @Test
    void patternKeepsTheWholeRecordItMatches() throws Exception {
        RunPanel p = run();
        filter(p, null, LogQuery.including("refused"));
        assertEquals(RUN[2] + "\n" + RUN[3] + "\n" + RUN[4] + "\n", shown(p));
        filter(p, null, new LogQuery(null, "DemoApplication", false));
        assertFalse(shown(p).contains("DemoApplication"), shown(p));
        assertTrue(shown(p).contains("pool size 4"));
    }

    @Test
    void aNewRunStartsTheFilteredLinesAfresh() throws Exception {
        RunPanel p = run();
        filter(p, LogLevel.INFO, LogQuery.NONE);
        assertTrue(shown(p).contains("Starting"));
        FxTestSupport.runOnFx(() -> {
            p.started("java -jar demo.jar");
            p.appendOutput(RUN[5], false);
        });
        assertEquals(RUN[5] + "\n", shown(p));
    }

    @Test
    void linesTheConsoleDropsLeaveTheFilteredViewToo() throws Exception {
        RunPanel p = run();
        filter(p, LogLevel.ERROR, LogQuery.NONE);
        String filler = "2026-12-06T10:30:48.000+01:00  INFO 4242 --- [demo] [main] c.e.d.Pool : " + "x".repeat(100);
        FxTestSupport.runOnFx(() -> {
            for (int i = 0; i < 2500; i++) { // past the console's 200,000-character cap
                p.appendOutput(filler, false);
            }
        });
        CodeArea output = FxTestSupport.field(p, "output");
        assertFalse(FxTestSupport.callOnFx(output::getText).contains("connect failed"), "the console dropped it");
        assertEquals("", shown(p), "so did the filtered lines");
        String late = "2026-12-06T10:31:00.000+01:00 ERROR 4242 --- [demo] [main] c.e.d.Pool : late";
        FxTestSupport.runOnFx(() -> p.appendOutput(late, false));
        assertEquals(late + "\n", shown(p));
    }
}
