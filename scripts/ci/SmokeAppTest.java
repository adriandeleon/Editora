package ci;

import static lib.Assert.assertEquals;
import static lib.Assert.assertThrows;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import lib.TempDir;
import lib.Test;

class SmokeAppTest implements AutoCloseable {

    private final TempDir temp = new TempDir();

    @Override
    public void close() {
        temp.close();
    }

    @Test
    void aCleanSessionHasNoProblems() {
        String log = """
                Picked up JAVA_TOOL_OPTIONS: -Duser.home=/tmp/h
                Nov 29, 2026 8:08:04 PM com.editora.ui.WindowManager reportSoftwareRendering
                WARNING: JavaFX fell back to software rendering (prism.order=es2,sw)
                20:08:03.077  INFO  McpServer: MCP server listening on http://127.0.0.1:34913/mcp
                20:08:04.042  WARNING  WindowManager: JavaFX fell back to software rendering
                [perf] first-paint      3204  (+116)
                """;
        assertEquals(List.of(), SmokeApp.problems(log));
    }

    @Test
    void severeRecordsFromTheConsoleAndTheSessionLogAreProblems() {
        String log = """
                SEVERE: could not save
                20:08:04.042  SEVERE  FileOps: could not save
                20:08:04.042  INFO  FileOps: SEVERE is only a word here
                """;
        assertEquals(
                List.of("SEVERE: could not save", "20:08:04.042  SEVERE  FileOps: could not save"),
                SmokeApp.problems(log));
    }

    @Test
    void anUncaughtExceptionAndAStackTraceInAnyOtherRecordAreProblemsOnce() {
        String log = """
                20:08:04.042  SEVERE  uncaught: Uncaught exception in thread "JavaFX Application Thread"
                java.lang.NoClassDefFoundError: com/editora/editor/Foo$1
                \tat com.editora.editor.Foo.key(Foo.java:10)
                Caused by: java.lang.ClassNotFoundException: com.editora.editor.Foo$1
                \tat java.base/Loader.load(Loader.java:2)
                20:08:05.000  WARNING  Lsp: server failed
                java.io.IOException: broken pipe
                \tat com.editora.lsp.Session.send(Session.java:5)
                \tat com.editora.lsp.Session.run(Session.java:9)
                INFO: next record
                Exception in thread "main" java.lang.IllegalStateException
                \tat com.editora.App.main(App.java:1)
                """;
        assertEquals(
                List.of(
                        "20:08:04.042  SEVERE  uncaught: Uncaught exception in thread \"JavaFX Application Thread\"",
                        "stack trace: java.io.IOException: broken pipe at com.editora.lsp.Session.send(Session.java:5)",
                        "Exception in thread \"main\" java.lang.IllegalStateException"),
                SmokeApp.problems(log));
    }

    @Test
    void theLauncherIsFoundInsideTheImage() throws Exception {
        Path image = temp.resolve("Editora");
        Files.createDirectories(image.resolve("bin"));
        Path launcher = Files.writeString(image.resolve("bin/Editora"), "");
        assertEquals(launcher, SmokeApp.launcher(image));
        assertEquals(launcher, SmokeApp.launcher(launcher));
        assertThrows(IllegalArgumentException.class, () -> SmokeApp.launcher(temp.resolve("missing")));
    }

    @Test
    void theSchemaVersionIsReadFromSettings() {
        assertEquals(194, SmokeApp.schemaVersion("    public static final int SCHEMA_VERSION = 194;\n"));
        assertThrows(IllegalStateException.class, () -> SmokeApp.schemaVersion("no version here"));
    }
}
