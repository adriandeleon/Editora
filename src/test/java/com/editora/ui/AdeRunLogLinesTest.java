package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.editora.logviewer.LogLevel;
import com.editora.run.StackTraceLinks;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The lines of an app's output in the Run pane (docs/ade-ide-tools.md, T9): levels as the log viewer reads them, Java
 * and Python traces as numbered blocks that count as errors, the frames' source locations, and the excerpt Ask the
 * Agent takes.
 */
class AdeRunLogLinesTest {

    @TempDir
    Path tmp;

    private static List<AdeRunLogLines.Line> read(String... lines) {
        AdeRunLogLines reader = new AdeRunLogLines();
        List<AdeRunLogLines.Line> out = new ArrayList<>();
        for (String l : lines) {
            out.add(reader.next(l));
        }
        return out;
    }

    static final String[] JAVA = {
        "2026-12-13 10:00:00 INFO  com.example.App - starting",
        "2026-12-13 10:00:01 ERROR com.example.App - failed to start",
        "java.lang.IllegalStateException: boom",
        "\tat com.example.App.run(App.java:12)",
        "\tat com.example.App.main(App.java:5)",
        "Caused by: java.io.IOException: disk full",
        "\t... 2 more",
        "plain output after it",
    };

    static final String[] PYTHON = {
        "serving on 8000",
        "Traceback (most recent call last):",
        "  File \"/srv/app/app.py\", line 10, in <module>",
        "    main()",
        "  File \"/srv/app/app.py\", line 4, in main",
        "    raise ValueError('bad')",
        "ValueError: bad",
        "after",
    };

    @Test
    void aJavaTraceIsOneErrorBlockWithItsFramesLinked() {
        List<AdeRunLogLines.Line> lines = read(JAVA);
        assertEquals(LogLevel.INFO, lines.get(0).level());
        assertEquals(LogLevel.ERROR, lines.get(1).level());
        assertEquals(0, lines.get(1).trace(), "the logger's line is not the trace");
        for (int i = 2; i <= 6; i++) {
            assertEquals(
                    1, lines.get(i).trace(), "in the trace: " + lines.get(i).text());
            assertEquals(LogLevel.ERROR, lines.get(i).level());
        }
        StackTraceLinks.Link frame = lines.get(3).link();
        assertNotNull(frame);
        assertEquals("App.java", frame.file());
        assertEquals(12, frame.line());
        assertEquals("com/example/App.java", StackTraceLinks.javaSourcePath(frame), "the class says where the file is");
        assertNull(lines.get(2).link(), "the exception's own line names no file");
        assertEquals(0, lines.get(7).trace());
        assertNull(lines.get(7).level(), "what follows a trace is not part of the record that threw");
        assertEquals("java.lang.IllegalStateException: boom", AdeRunLogLines.exceptionLine(lines, 1));
    }

    @Test
    void aPythonTracebackHasNoLevelWordsAndStillCountsAsAnError() {
        List<AdeRunLogLines.Line> lines = read(PYTHON);
        assertNull(lines.get(0).level());
        for (int i = 1; i <= 6; i++) {
            assertEquals(1, lines.get(i).trace(), lines.get(i).text());
            assertTrue(
                    lines.get(i).atLeast(LogLevel.ERROR),
                    "the Errors filter keeps it: " + lines.get(i).text());
        }
        StackTraceLinks.Link frame = lines.get(2).link();
        assertNotNull(frame);
        assertEquals("/srv/app/app.py", frame.file());
        assertEquals(10, frame.line());
        assertEquals(0, lines.get(7).trace(), "the exception's line ends it");
        assertFalse(lines.get(7).atLeast(LogLevel.WARN));
        assertEquals("ValueError: bad", AdeRunLogLines.exceptionLine(lines, 1));
    }

    @Test
    void aChainedTracebackIsOneTraceAndTheNextExceptionAnother() {
        List<AdeRunLogLines.Line> lines = read(
                "Traceback (most recent call last):",
                "  File \"/a.py\", line 1, in <module>",
                "KeyError: 'x'",
                "",
                "During handling of the above exception, another exception occurred:",
                "",
                "Traceback (most recent call last):",
                "  File \"/a.py\", line 3, in <module>",
                "RuntimeError: wrapped",
                "ok",
                "java.lang.NullPointerException",
                "\tat A.b(A.java:1)",
                "java.lang.IllegalArgumentException: two",
                "\tat A.c(A.java:2)");
        for (int i = 0; i <= 8; i++) {
            assertEquals(1, lines.get(i).trace(), lines.get(i).text());
        }
        assertEquals(0, lines.get(9).trace());
        assertEquals(2, lines.get(10).trace());
        assertEquals(2, lines.get(11).trace());
        assertEquals(3, lines.get(12).trace(), "a second exception straight after the first is its own");
        assertEquals("RuntimeError: wrapped", AdeRunLogLines.exceptionLine(lines, 1), "the last exception raised");
    }

    @Test
    void wordsInsideAMessageAreNotATrace() {
        List<AdeRunLogLines.Line> lines = read(
                "Handled an error: com.example.FooException was caught",
                "Traceback is a word too",
                "WARN  disk at 90%",
                "   indented, after a warning");
        for (AdeRunLogLines.Line l : lines) {
            assertEquals(0, l.trace(), l.text());
        }
        assertEquals(LogLevel.WARN, lines.get(2).level());
        assertEquals(LogLevel.WARN, lines.get(3).level(), "a line with no level continues the record before it");
    }

    @Test
    void peekReadsTheUnfinishedLastLineWithoutMovingOn() {
        AdeRunLogLines reader = new AdeRunLogLines();
        reader.next("java.lang.IllegalStateException: boom");
        AdeRunLogLines.Line peeked = reader.peek("plain");
        assertEquals(0, peeked.trace());
        AdeRunLogLines.Line frame = reader.next("\tat A.b(A.java:1)");
        assertEquals(1, frame.trace(), "the peek did not end the trace");
        reader.reset();
        assertEquals(0, reader.next("\tat A.b(A.java:1)").trace(), "a reset file starts with no trace open");
    }

    @Test
    void theExcerptTakesTheTraceAndTheLinesBeforeIt() {
        List<String> text = new ArrayList<>();
        for (int i = 1; i <= 30; i++) {
            text.add("INFO line " + i);
        }
        text.add("java.lang.IllegalStateException: boom");
        text.add("\tat A.b(A.java:1)");
        text.add("INFO after");
        List<AdeRunLogLines.Line> lines = read(text.toArray(String[]::new));
        String excerpt = AdeRunLogLines.excerpt(lines, 1, 20);
        List<String> got = excerpt.lines().toList();
        assertEquals(22, got.size(), excerpt);
        assertEquals("INFO line 11", got.getFirst());
        assertEquals("\tat A.b(A.java:1)", got.getLast());
        assertEquals("", AdeRunLogLines.excerpt(lines, 7, 20), "no such trace");
        assertEquals("", AdeRunLogLines.excerpt(lines, 0, 20));
    }

    @Test
    void aFrameIsFoundUnderTheFolder() throws Exception {
        Path folder = tmp.toRealPath();
        Path java = Files.createDirectories(folder.resolve("src/main/java/com/example"))
                .resolve("App.java");
        Files.writeString(java, "package com.example;\n");
        Path py = Files.writeString(folder.resolve("app.py"), "print(1)\n");
        Path nested = Files.createDirectories(folder.resolve("web")).resolve("server.js");
        Files.writeString(nested, "1\n");

        assertEquals(
                java,
                AdeRunLogLines.resolve(
                        folder, new StackTraceLinks.Link("App.java", 12, "\tat com.example.App.run(App.java:12)")));
        assertEquals(py, AdeRunLogLines.resolve(folder, new StackTraceLinks.Link(py.toString(), 3)));
        assertEquals(py, AdeRunLogLines.resolve(folder, new StackTraceLinks.Link("app.py", 3)));
        assertEquals(
                nested,
                AdeRunLogLines.resolve(folder, new StackTraceLinks.Link("/home/runner/work/x/x/web/server.js", 1)),
                "a CI runner's path, shortened");
        assertNull(AdeRunLogLines.resolve(folder, new StackTraceLinks.Link("Missing.java", 1)));
    }
}
