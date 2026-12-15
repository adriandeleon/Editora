package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

import javafx.scene.Scene;
import javafx.scene.control.Button;

import com.editora.command.KeymapManager;
import com.editora.git.GitChanges;
import com.editora.git.GitService;
import com.editora.project.ProjectServicesRegistry;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.terminal.TerminalPalette;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Untested changes in the ADE (T2 of docs/ade-ide-tools.md), through the window's panes: the Run pane's section lists
 * the session's changed lines its coverage report has no hits for, with the report's age, a line showing its hunk in
 * the Diff pane and Ask the Agent drafting "add tests for these lines"; a file changed after the report is marked
 * stale; with no report it says where one would come from; the Run rail badge counts the lines with the pane closed;
 * and a closed pane listens to nothing while the badge alone keeps the reading.
 */
@Tag("fx")
class AdeRunPaneCoverageFxTest {

    @TempDir
    Path dir;

    /** When the report was written, in milliseconds. */
    private static final long REPORT_TIME = 1_700_000_000_000L;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void forget() {
        AdeUntestedChanges.forget();
    }

    private static final String DIFF = """
            diff --git a/src/math.ts b/src/math.ts
            --- a/src/math.ts
            +++ b/src/math.ts
            @@ -1,3 +1,6 @@
             export function add(a, b) {
            +  if (a < 0) {
            +    throw new Error("negative");
            +  }
               return a + b;
             }
            """;

    private Path source;

    /** A folder whose change adds lines 2–4 of src/math.ts, and a report where line 3 never ran. */
    private void folderWithReport() throws Exception {
        source = Files.createDirectories(dir.resolve("src")).resolve("math.ts");
        Files.writeString(
                source,
                "export function add(a, b) {\n  if (a < 0) {\n    throw new Error(\"negative\");\n"
                        + "  }\n  return a + b;\n}\n");
        Files.setLastModifiedTime(source, FileTime.fromMillis(REPORT_TIME - 60_000));
        Path lcov = Files.createDirectories(dir.resolve("coverage")).resolve("lcov.info");
        Files.writeString(lcov, "SF:src/math.ts\nDA:1,2\nDA:2,2\nDA:3,0\nDA:4,2\nDA:5,2\nend_of_record\n");
        Files.setLastModifiedTime(lcov, FileTime.fromMillis(REPORT_TIME));
    }

    @Test
    void theRunPaneListsTheLinesNoTestRanAndTheBadgeCountsThem() throws Exception {
        folderWithReport();
        Window w = FxTestSupport.callOnFx(() -> new Window(dir));
        FxTestSupport.drainFx();
        AdeUntestedChanges.Result read =
                FxTestSupport.callOnFx(() -> w.panes.untested().result());
        assertNotNull(read, "the badge listens with every pane closed");
        assertEquals(1, read.untested());
        assertEquals(1, w.diff.reads, "read once for the session shown");
        AdePaneBadges.Badge badge = FxTestSupport.callOnFx(() -> w.panes.rail().badge("runTest"));
        assertEquals(
                new AdePaneBadges.Badge("1", AdePaneBadges.Tone.AMBER, tr("ade.rail.untested", 1)),
                badge,
                "the Run badge counts the lines, in amber");

        FxTestSupport.runOnFx(() -> w.panes.show("runTest"));
        FxTestSupport.drainFx();
        AdeRunTestPane run = (AdeRunTestPane) FxTestSupport.callOnFx(() -> w.panes.pane("runTest"));
        assertNotNull(run);
        AdeUntestedSection section = run.untested();
        assertTrue(FxTestSupport.callOnFx(section::showing));
        long now = REPORT_TIME / 1000 + 300;
        FxTestSupport.runOnFx(() -> {
            section.setClock(() -> now);
            section.draw(null); // drawn again with the clock
            section.draw(w.panes.untested().result());
        });
        assertEquals(
                tr("ade.untested.summary", 1, 1, AgentCoordinator.relativeTimeLabel(REPORT_TIME / 1000, now)),
                FxTestSupport.callOnFx(section::summary),
                "how many, in how many files, and how old the report is");
        assertEquals(
                List.of("src/math.ts | 3", "3  throw new Error(\"negative\");"),
                FxTestSupport.callOnFx(section::rowsText));

        // A line shows its hunk in the Diff pane (the window's command, then the pane at the line).
        FxTestSupport.runOnFx(() -> section.lineButtons().get(0).fire());
        FxTestSupport.drainFx();
        assertEquals("diff", FxTestSupport.callOnFx(w.panes::shown), "the Diff pane shows");
        AdeDiffPane diffPane = (AdeDiffPane) FxTestSupport.callOnFx(() -> w.panes.pane("diff"));
        assertNotNull(diffPane);
        assertEquals(
                java.util.Map.of(source, Set.of(3)),
                FxTestSupport.callOnFx(diffPane::untestedMarks),
                "its gutter marks the line");

        // Ask the Agent drafts "add tests for these lines", naming them, and sends nothing.
        FxTestSupport.runOnFx(() -> w.panes.show("runTest"));
        FxTestSupport.drainFx();
        Button ask = FxTestSupport.callOnFx(section::askButton);
        assertNotNull(ask);
        FxTestSupport.runOnFx(ask::fire);
        assertEquals(1, w.drafts.size());
        String prompt = w.drafts.get(0);
        assertTrue(prompt.startsWith(tr("ade.untested.prompt")), prompt);
        assertTrue(prompt.contains("src/math.ts: 3\n  3  throw new Error(\"negative\");"), prompt);
        assertTrue(w.diff.sent.isEmpty(), "a draft, never sent");
    }

    @Test
    void aFileChangedAfterTheReportIsMarkedStaleNotHidden() throws Exception {
        folderWithReport();
        Files.setLastModifiedTime(source, FileTime.fromMillis(REPORT_TIME + 60_000));
        Window w = FxTestSupport.callOnFx(() -> new Window(dir));
        FxTestSupport.runOnFx(() -> w.panes.show("runTest"));
        FxTestSupport.drainFx();
        AdeRunTestPane run = (AdeRunTestPane) FxTestSupport.callOnFx(() -> w.panes.pane("runTest"));
        assertNotNull(run);
        assertEquals(
                List.of(
                        "src/math.ts | " + tr("ade.untested.withStale", "3", tr("ade.untested.stale")),
                        "3  throw new Error(\"negative\");"),
                FxTestSupport.callOnFx(run.untested()::rowsText));
    }

    @Test
    void withNoReportTheSectionSaysWhereOneWouldComeFrom() throws Exception {
        Files.writeString(dir.resolve("pom.xml"), "<project/>");
        Window w = FxTestSupport.callOnFx(() -> new Window(dir));
        FxTestSupport.runOnFx(() -> w.panes.show("runTest"));
        FxTestSupport.drainFx();
        AdeRunTestPane run = (AdeRunTestPane) FxTestSupport.callOnFx(() -> w.panes.pane("runTest"));
        assertNotNull(run);
        AdeUntestedSection section = run.untested();
        assertTrue(FxTestSupport.callOnFx(section::showing));
        assertEquals(
                tr("ade.untested.hint.maven", "target/site/jacoco/jacoco.xml", "mvn verify"),
                FxTestSupport.callOnFx(section::summary));
        assertNull(FxTestSupport.callOnFx(section::askButton), "nothing to ask about");
        assertNull(FxTestSupport.callOnFx(() -> w.panes.rail().badge("runTest")), "no count without a report");

        // The tests write a report; the end of the agent's turn reads it.
        folderWithReport();
        FxTestSupport.runOnFx(() -> {
            w.model.add(new TranscriptEvent.Busy(true));
            w.model.add(new TranscriptEvent.Busy(false));
        });
        FxTestSupport.drainFx();
        assertEquals(
                List.of("src/math.ts | 3", "3  throw new Error(\"negative\");"),
                FxTestSupport.callOnFx(section::rowsText));
    }

    @Test
    void aChangeThatAddsNoLineHidesTheSection() throws Exception {
        folderWithReport();
        Window w = FxTestSupport.callOnFx(() -> new Window(dir));
        w.diff.result = new GitChanges.Result(List.of(), false, "");
        FxTestSupport.runOnFx(() -> w.panes.untested().branchChanged());
        FxTestSupport.runOnFx(() -> w.panes.show("runTest"));
        FxTestSupport.drainFx();
        AdeRunTestPane run = (AdeRunTestPane) FxTestSupport.callOnFx(() -> w.panes.pane("runTest"));
        assertNotNull(run);
        assertFalse(FxTestSupport.callOnFx(run.untested()::showing));
        assertNull(FxTestSupport.callOnFx(() -> w.panes.rail().badge("runTest")));
    }

    @Test
    void aClosedPaneListensToNothingAndOnlyTheBadgeReads() throws Exception {
        folderWithReport();
        Window w = FxTestSupport.callOnFx(() -> new Window(dir, false));
        FxTestSupport.drainFx();
        assertFalse(FxTestSupport.callOnFx(w.panes.untested()::live), "no badge, no pane: nothing listens");
        FxTestSupport.runOnFx(() -> {
            w.model.add(new TranscriptEvent.Busy(true));
            w.model.add(new TranscriptEvent.Busy(false));
        });
        FxTestSupport.drainFx();
        assertEquals(0, w.diff.reads, "nothing read for a pane that is not shown");

        FxTestSupport.runOnFx(() -> w.panes.show("runTest"));
        FxTestSupport.drainFx();
        assertTrue(FxTestSupport.callOnFx(w.panes.untested()::live));
        int reads = w.diff.reads;
        assertTrue(reads >= 1, "the pane shown reads");
        FxTestSupport.runOnFx(() -> w.panes.show(null));
        FxTestSupport.drainFx();
        assertFalse(FxTestSupport.callOnFx(w.panes.untested()::live), "hidden: it listens to nothing again");
        FxTestSupport.runOnFx(() -> w.model.add(new TranscriptEvent.Busy(false)));
        FxTestSupport.drainFx();
        assertEquals(reads, w.diff.reads, "and reads nothing");
    }

    /**
     * Regression (AdeSidePaneRailFxTest): Git answered after the window had shut its io executor down, and the watch's
     * hand-off threw RejectedExecutionException on the FX thread. It now drops the reading and can read again.
     */
    @Test
    void aGitAnswerAfterTheWindowClosedIsDroppedNotThrown() throws Exception {
        folderWithReport();
        java.util.concurrent.ExecutorService io = java.util.concurrent.Executors.newSingleThreadExecutor();
        io.shutdown();
        Host closing = new Host() {
            @Override
            public Executor io() {
                return io;
            }
        };
        DiffHost git = new DiffHost();
        AdeUntestedWatch watch = FxTestSupport.callOnFx(() -> new AdeUntestedWatch(git::changes, closing));
        List<Throwable> thrown = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            try {
                watch.listen(r -> {});
                watch.follow(new AdePane.Context(new TranscriptModel(), dir, null, null));
                watch.branchChanged();
            } catch (RuntimeException e) {
                thrown.add(e);
            }
        });
        assertEquals(List.of(), thrown);
        assertEquals(2, git.reads, "each reading starts: none is left waiting on one that never lands");
        assertNull(FxTestSupport.callOnFx(watch::result));
    }

    /**
     * Regression (AdeRunningSectionFxTest): a window with no Git to read with followed the transcript anyway, an extra
     * listener on every chat while the Run pane showed. With nothing it could ever read, it now follows nothing.
     */
    @Test
    void withNoGitTheWatchFollowsNoTranscript() throws Exception {
        TranscriptModel model = new TranscriptModel();
        List<AdeUntestedChanges.@Nullable Result> heard = new ArrayList<>();
        FxTestSupport.runOnFx(() -> {
            AdeUntestedWatch watch = new AdeUntestedWatch(null, new Host());
            watch.follow(new AdePane.Context(model, dir, null, null));
            Runnable stop = watch.listen(heard::add);
            assertTrue(watch.live(), "it has a listener");
            assertEquals(0, model.viewCount(), "but follows no transcript");
            assertEquals(0, watch.reads());
            stop.run();
            assertFalse(watch.live());
        });
        assertEquals(1, heard.size(), "the listener heard the (empty) reading once");
        assertNull(heard.getFirst());
    }

    /** The window's panes on a session in {@code folder}, with the rail's badges unless {@code rail} is false. */
    private static final class Window {
        final TranscriptModel model = new TranscriptModel();
        final DiffHost diff = new DiffHost();
        final List<String> drafts = new ArrayList<>();
        final AdePanes panes;

        Window(Path folder) {
            this(folder, true);
        }

        Window(Path folder, boolean rail) {
            panes = new AdePanes(new KeymapManager(), new Host(), diff);
            com.editora.command.CommandRegistry registry = new com.editora.command.CommandRegistry();
            panes.register(registry);
            for (String id : List.of("diff", "runTest")) {
                String pane = id;
                registry.register(com.editora.command.Command.of(AdeWindow.paneCommand(id), () -> panes.show(pane)));
            }
            panes.setAskAgent(drafts::add);
            new Scene(panes.view(), 600, 800);
            if (rail) {
                panes.railBadges();
            }
            panes.follow(model, folder);
        }
    }

    /** The window's Git, as the Diff pane and the watch see it: the session's change, and the readings asked. */
    private static final class DiffHost implements AdeDiffPane.Host, AdeWindow.Echo {
        GitChanges.Result result = new GitChanges.Result(GitChanges.parse(DIFF), false, "");
        int reads;
        final List<String> sent = new ArrayList<>();

        @Override
        public void openInIde(Path file, int line) {}

        @Override
        public void changes(Path folder, GitService.ChangesBase base, Consumer<GitChanges.Result> done) {
            reads++;
            done.accept(result);
        }

        @Override
        public boolean send(String prompt) {
            sent.add(prompt);
            return true;
        }

        @Override
        public AdeWindow.Echo echo() {
            return this;
        }

        @Override
        public void say(@Nullable String text) {}

        @Override
        public void sayWithAction(String text, String action, Runnable run) {}
    }

    private static class Host implements AdePaneHost {
        @Override
        public ProjectServicesRegistry.@Nullable Lease lease(Path folder) {
            return null;
        }

        @Override
        public void openInIde(Path folder, Path file, int line) {}

        @Override
        public void showInIde(Path folder, String toolWindow) {}

        @Override
        public boolean ideWindowOn(Path folder) {
            return false;
        }

        @Override
        public void openUrl(String url) {}

        @Override
        public TerminalPanel.Shells shells() {
            return AdePaneHost.NONE.shells();
        }

        @Override
        public TerminalPanel.Config terminalConfig() {
            return AdePaneHost.NONE.terminalConfig();
        }

        @Override
        public TerminalPalette terminalPalette() {
            return AdePaneHost.NONE.terminalPalette();
        }

        @Override
        public boolean confirmClose(String title, List<String> programs) {
            return true;
        }

        @Override
        public Set<Path> liveFolders() {
            return Set.of();
        }

        @Override
        public Executor io() {
            return Runnable::run;
        }
    }
}
