package com.editora.ui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;

import com.editora.agent.AcpJson;
import com.editora.command.KeymapManager;
import com.editora.process.ListeningProcess;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An agent-started app's output in the Run pane (docs/ade-ide-tools.md, T9; D9): Show Log opens the file the agent's
 * command wrote under the app's row, follows it while the pane shows and stops when it hides; Errors, Warnings and All
 * filter it; a Java and a Python frame open in the Files pane at the line (a file outside the folder in the IDE); Ask
 * the Agent drafts the trace with the 20 lines before it, unsent; and a rotated or truncated file starts again from its
 * first line.
 */
@Tag("fx")
class AdeRunLogFxTest {

    @TempDir
    Path tmp;

    private Path folder;
    private Path file;
    private final AdeRunningSectionFxTest.Host host = new AdeRunningSectionFxTest.Host();
    private final List<Stage> stages = new ArrayList<>();
    private final List<AdePanes> made = new ArrayList<>();
    private final List<String> drafts = new CopyOnWriteArrayList<>();

    private AdePanes panes;
    private AdeRunningSection section;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @BeforeEach
    void setUp() throws IOException {
        folder = Files.createDirectories(tmp.toRealPath().resolve("app"));
        file = folder.resolve("server.log");
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTestSupport.runOnFx(() -> {
            made.forEach(AdePanes::dispose);
            stages.forEach(Stage::close);
        });
    }

    private static TranscriptEvent.ToolCall bash(String id, String command) {
        return new TranscriptEvent.ToolCall(
                new AcpJson.ToolCall(id, "Run " + command, "execute", "completed", List.of(), "", command));
    }

    /** The Run pane on screen with the agent's {@code node server.js > server.log} running, and its output shown. */
    private AdeRunLog open(String text) throws Exception {
        Files.writeString(file, text);
        host.agents = Set.of(42L);
        host.found = List.of(new ListeningProcess(10, List.of(8081), List.of("node", "/x/server.js"), folder));
        TranscriptModel chat = new TranscriptModel();
        chat.add(bash("c1", "node server.js > server.log 2>&1 &"));
        panes = FxTestSupport.callOnFx(() -> {
            AdePanes p = new AdePanes(new KeymapManager(), host);
            p.setAskAgent(drafts::add);
            Stage stage = new Stage();
            stage.setScene(new Scene(p.view(), 640, 800));
            stage.show();
            stages.add(stage);
            made.add(p);
            p.follow(chat, folder);
            p.show("runTest");
            return p;
        });
        section = FxTestSupport.callOnFx(() -> ((AdeRunTestPane) panes.pane("runTest")).apps());
        scan();
        FxTestSupport.runOnFx(() -> {
            AdeRunningApps.App app = Objects.requireNonNull(section.apps()).getFirst();
            assertEquals(file, app.log(), "the file the agent's command wrote");
            assertTrue(section.showLog(app));
            assertEquals(List.of(), host.opened, "not in the IDE window any more (D9)");
        });
        return shownLog();
    }

    /** Runs the section's next scan and waits until it is drawn. */
    private void scan() throws Exception {
        int before = FxTestSupport.callOnFx(section::scans);
        FxTestSupport.runOnFx(section::tick);
        FxTestSupport.awaitFxCondition(() -> !host.queued.isEmpty() || section.scans() > before, "a scan queued");
        host.runQueued();
        FxTestSupport.awaitFxCondition(() -> !section.inFlight() && section.apps() != null, "the scan drawn");
    }

    /** The output shown, once its file was read and is followed. */
    private AdeRunLog shownLog() throws Exception {
        FxTestSupport.awaitFxCondition(
                () -> section.log() != null && section.log().following(), "the output read and followed");
        return FxTestSupport.callOnFx(() -> Objects.requireNonNull(section.log()));
    }

    private static List<String> texts(List<AdeRunLogLines.Line> lines) {
        return lines.stream().map(AdeRunLogLines.Line::text).toList();
    }

    private void append(String text) throws IOException {
        Files.writeString(file, text, StandardCharsets.UTF_8, StandardOpenOption.APPEND);
    }

    @Test
    void showLogTailsTheFileUnderItsRowAndTheFilterKeepsErrorsOrWarnings() throws Exception {
        AdeRunLog log = open("""
                2026-12-13 10:00:00 INFO  com.example.App - starting
                2026-12-13 10:00:00 DEBUG com.example.App - config read
                2026-12-13 10:00:01 WARN  com.example.App - slow disk
                2026-12-13 10:00:02 ERROR com.example.App - request failed
                java.lang.IllegalStateException: boom
                \tat com.example.App.run(App.java:12)
                2026-12-13 10:00:03 INFO  com.example.App - still serving
                """);
        FxTestSupport.runOnFx(() -> {
            assertEquals(7, log.lines().size(), texts(log.lines()).toString());
            assertEquals(tr("ade.runLog.title", "node server.js"), log.titleText());
            javafx.scene.Parent rows = log.view.getParent();
            assertNotNull(rows, "in the section");
            int at = rows.getChildrenUnmodifiable().indexOf(log.view);
            assertEquals(1, at, "right under the app's row");
            assertTrue(log.list().isFocused(), "the keyboard went to the output");
            assertEquals("ade-log-error", AdeRunLog.styleOf(log.lines().get(4)), "a trace line is an error");
            assertEquals("ade-log-warn", AdeRunLog.styleOf(log.lines().get(2)));
            assertEquals("ade-log-debug", AdeRunLog.styleOf(log.lines().get(1)));

            log.pick(AdeRunLog.Filter.ERRORS);
            assertEquals(
                    List.of(
                            "2026-12-13 10:00:02 ERROR com.example.App - request failed",
                            "java.lang.IllegalStateException: boom",
                            "\tat com.example.App.run(App.java:12)"),
                    texts(log.shownLines()));
            log.pick(AdeRunLog.Filter.WARNINGS);
            assertEquals(4, log.shownLines().size());
            log.pick(AdeRunLog.Filter.ALL);
            assertEquals(7, log.shownLines().size());
            log.pick(AdeRunLog.Filter.ERRORS);
        });

        append("2026-12-13 10:00:04 ERROR com.example.App - later\n2026-12-13 10:00:04 INFO  com.example.App - ok\n");
        FxTestSupport.awaitFxCondition(() -> log.lines().size() == 9, "the lines written since, followed");
        FxTestSupport.runOnFx(() -> assertEquals(
                "2026-12-13 10:00:04 ERROR com.example.App - later",
                log.shownLines().getLast().text(),
                "the filter keeps the new error, not the info"));

        append("INFO unfinished");
        FxTestSupport.awaitFxCondition(
                () -> log.lines().getLast().text().equals("INFO unfinished"), "a line still being written shows");
        append(" line\n");
        FxTestSupport.awaitFxCondition(
                () -> log.lines().getLast().text().equals("INFO unfinished line"), "then is read whole");
        FxTestSupport.runOnFx(() -> assertEquals(10, log.lines().size(), "once"));

        // The app ends: its output stays, saying so.
        host.found = List.of();
        scan();
        FxTestSupport.runOnFx(() -> {
            assertSame(log, section.log());
            assertEquals(tr("ade.runLog.titleEnded", "node server.js"), log.titleText());
            assertNotNull(log.view.getScene(), "still shown");
        });

        // Hidden, it follows nothing; shown again, it is back.
        FxTestSupport.runOnFx(() -> panes.show("problems"));
        FxTestSupport.runOnFx(() -> {
            assertNull(section.log());
            assertFalse(log.following(), "no follow while the pane is hidden");
        });
        FxTestSupport.runOnFx(() -> panes.show("runTest"));
        AdeRunLog again = shownLog();
        FxTestSupport.runOnFx(() -> {
            assertEquals(10, again.lines().size());
            again.closeButton().fire();
            assertNull(section.log(), "closed");
            assertFalse(again.following());
            again.openInIdeButton().fire();
            assertEquals(List.of(file + ":0"), host.opened, "Open in IDE, as Show Log did before");
        });
    }

    @Test
    void aJavaAndAPythonFrameOpenInTheFilesPaneAtTheirLine() throws Exception {
        Path java = Files.createDirectories(folder.resolve("src/main/java/com/example"))
                .resolve("App.java");
        Files.writeString(java, "package com.example;\n".repeat(20));
        Path py = Files.createDirectories(folder.resolve("tools")).resolve("job.py");
        Files.writeString(py, "x = 1\n".repeat(10));
        Path outside = Files.createDirectories(tmp.toRealPath().resolve("lib")).resolve("lib.py");
        Files.writeString(outside, "y = 2\n".repeat(10));
        AdeRunLog log = open("java.lang.IllegalStateException: boom\n"
                + "\tat com.example.App.run(App.java:12)\n"
                + "Traceback (most recent call last):\n"
                + "  File \"" + py + "\", line 3, in main\n"
                + "  File \"" + outside + "\", line 5, in helper\n"
                + "  File \"/nowhere/gone.py\", line 7, in gone\n"
                + "ValueError: bad\n");
        FxTestSupport.runOnFx(() -> {
            assertNotNull(log.lines().get(1).link(), "the Java frame links");
            assertNotNull(log.lines().get(3).link(), "the Python frame links");
            log.list().getSelectionModel().select(1);
            log.list().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
        });
        FxTestSupport.awaitFxCondition(() -> "files".equals(panes.shown()), "the Files pane shows");
        FxTestSupport.awaitFxCondition(
                () -> java.equals(((AdeFilesPane) panes.pane("files")).viewing()), "the Java frame's file, found");
        FxTestSupport.awaitFxCondition(
                () -> ((AdeFilesPane) panes.pane("files")).viewer().getCurrentParagraph() == 11, "at its line");
        FxTestSupport.runOnFx(() -> assertFalse(log.following(), "the Run pane hid: its output follows nothing"));

        FxTestSupport.runOnFx(() -> panes.show("runTest"));
        AdeRunLog back = shownLog();
        FxTestSupport.runOnFx(() -> {
            back.list().getSelectionModel().select(3);
            assertTrue(back.openSelected());
        });
        FxTestSupport.awaitFxCondition(
                () -> "files".equals(panes.shown()) && py.equals(((AdeFilesPane) panes.pane("files")).viewing()),
                "the Python frame's file");

        FxTestSupport.runOnFx(() -> panes.show("runTest"));
        AdeRunLog third = shownLog();
        FxTestSupport.runOnFx(() -> {
            third.list().getSelectionModel().select(4);
            assertTrue(third.openSelected());
        });
        FxTestSupport.awaitFxCondition(() -> host.opened.contains(outside + ":5"), "outside the folder: the IDE");
        FxTestSupport.runOnFx(() -> {
            assertEquals("runTest", panes.shown(), "the Run pane stays");
            third.list().getSelectionModel().select(5);
            assertTrue(third.openSelected());
        });
        FxTestSupport.awaitFxCondition(
                () -> third.noteText().equals(tr("ade.runLog.notFound", "/nowhere/gone.py")), "not found, said");
        FxTestSupport.runOnFx(() -> {
            third.list().getSelectionModel().select(0);
            assertFalse(third.openSelected(), "the exception's own line names no file");
        });
    }

    @Test
    void askTheAgentDraftsTheTraceWithTheTwentyLinesBeforeIt() throws Exception {
        StringBuilder text = new StringBuilder();
        for (int i = 1; i <= 25; i++) {
            text.append("INFO line ").append(i).append('\n');
        }
        text.append("Traceback (most recent call last):\n")
                .append("  File \"/srv/app.py\", line 4, in main\n")
                .append("    raise ValueError('bad')\n")
                .append("ValueError: bad\n")
                .append("INFO after\n");
        AdeRunLog log = open(text.toString());
        FxTestSupport.runOnFx(() -> {
            assertTrue(log.askButton().isVisible(), "there is an exception to ask about");
            log.askButton().fire();
            assertEquals(1, drafts.size(), "one prompt, in the composer");
            String prompt = drafts.getFirst();
            StringBuilder excerpt = new StringBuilder();
            for (int i = 6; i <= 25; i++) {
                excerpt.append("INFO line ").append(i).append('\n');
            }
            excerpt.append("Traceback (most recent call last):\n")
                    .append("  File \"/srv/app.py\", line 4, in main\n")
                    .append("    raise ValueError('bad')\n")
                    .append("ValueError: bad");
            assertEquals(
                    AdeAskAgent.exception("node server.js", "server.log", "ValueError: bad", excerpt.toString()),
                    prompt);
            assertTrue(prompt.startsWith(
                    tr("ade.ask.exceptionNamedPrompt", "node server.js", "server.log", "ValueError: bad")));
            assertFalse(prompt.contains("INFO line 5\n"), "20 lines before it, no more");
            assertFalse(prompt.contains("INFO after"), "nothing after it");

            // The pane's Ask the Agent, with the keyboard in the output, asks about it too.
            log.list().requestFocus();
            assertTrue(panes.pane("runTest").askAgent());
            assertEquals(2, drafts.size());
            assertEquals(prompt, drafts.getLast());
        });
    }

    @Test
    void outputWithoutAnExceptionHasNoAskTheAgent() throws Exception {
        AdeRunLog log = open("INFO up\nWARN slow\n");
        FxTestSupport.runOnFx(() -> {
            assertFalse(log.askButton().isVisible());
            assertFalse(log.askAgent());
            assertEquals(List.of(), drafts);
        });
    }

    @Test
    void aRotatedOrTruncatedFileStartsAgainFromItsFirstLine() throws Exception {
        AdeRunLog log = open("INFO old 1\nINFO old 2\nINFO old 3\n");
        FxTestSupport.runOnFx(() -> assertEquals(3, log.lines().size()));

        // logrotate's way: the file moves aside, a new one takes its name.
        Files.move(file, folder.resolve("server.log.1"), StandardCopyOption.ATOMIC_MOVE);
        Files.writeString(file, "INFO new 1\n");
        FxTestSupport.awaitFxCondition(
                () -> texts(log.lines()).equals(List.of("INFO new 1")), "the new file, from its first line");
        FxTestSupport.runOnFx(() -> {
            assertTrue(log.rotations() >= 1);
            assertTrue(log.following(), "still followed");
        });

        append("INFO new 2\n");
        FxTestSupport.awaitFxCondition(
                () -> texts(log.lines()).equals(List.of("INFO new 1", "INFO new 2")), "followed after the rotation");

        // Truncated in place to less than was read.
        Files.writeString(file, "ERROR t\n");
        FxTestSupport.awaitFxCondition(
                () -> texts(log.lines()).equals(List.of("ERROR t")), "the truncated file, from its first line");
        FxTestSupport.runOnFx(() -> assertEquals(tr("ade.runLog.rotated"), log.noteText()));
    }
}
