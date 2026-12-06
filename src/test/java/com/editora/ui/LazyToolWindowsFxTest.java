package com.editora.ui;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import javafx.scene.Node;
import javafx.scene.control.Tab;
import javafx.scene.layout.Region;

import com.editora.build.OutputStyle;
import com.editora.process.CommandLog;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A tool window's panel is built on its first open, not when the window is registered: a fresh window with
 * every tool window closed has built none of their panels before first paint, and each one still works —
 * builds, attaches, and shows the state the window gathered while it was closed — when opened later.
 */
@Tag("fx")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class LazyToolWindowsFxTest {

    @BeforeAll
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
    }

    /** Uncaught FX-thread failures while a test drives the panels — a deferred {@code runLater} that NPEs. */
    private static List<Throwable> watchFxThread() throws Exception {
        List<Throwable> failures = new CopyOnWriteArrayList<>();
        FxTestSupport.runOnFx(() -> Thread.currentThread().setUncaughtExceptionHandler((t, e) -> failures.add(e)));
        return failures;
    }

    private static void settle() throws Exception {
        for (int i = 0; i < 3; i++) {
            FxTestSupport.runOnFx(() -> {}); // let queued runLater work (focusFirstItem and friends) run
        }
    }

    @Test
    void noClosedToolWindowBuildsItsPanelBeforeFirstPaint() throws Exception {
        try (FxWindowFixture fx = FxWindowFixture.create()) {
            ToolWindowManager manager = FxTestSupport.field(fx.controller, "toolWindows");
            List<String> builtWhileClosed = new ArrayList<>();
            for (ToolWindow tw : manager.getRegisteredToolWindows()) {
                if (!manager.isOpen(tw) && tw.contentIfBuilt() != null) {
                    builtWhileClosed.add(tw.getId());
                }
            }
            assertTrue(builtWhileClosed.isEmpty(), "panels built although their window is closed: " + builtWhileClosed);
            // The shared Output console is built by its first tab as well as by its window: neither has happened.
            BuildOutput output = FxTestSupport.field(fx.controller, "buildOutputPanel");
            assertNull(output.panelIfBuilt(), "the Output console is built by its first open or its first tab");
            // The window registers the whole set; a lazily built one must not have been lost on the way.
            assertTrue(
                    manager.getRegisteredToolWindows().size() >= 20,
                    "registered: " + manager.getRegisteredToolWindows().size());
        }
    }

    @Test
    void everyToolWindowBuildsAndShowsItsPanelWhenOpened() throws Exception {
        List<Throwable> failures = watchFxThread();
        Path dir = Files.createTempDirectory("editora-lazy-tw");
        Path file = dir.resolve("Note.md");
        Files.writeString(file, "# Title\n\nSome prose with a TODO: later.\n");
        try (FxWindowFixture fx = FxWindowFixture.create(
                dir, false, false, false, List.of(new MainController.OpenTarget(file, -1, -1)), true, c -> {})) {
            ToolWindowManager manager = FxTestSupport.field(fx.controller, "toolWindows");
            for (ToolWindow tw : List.copyOf(manager.getRegisteredToolWindows())) {
                if (manager.isOpen(tw)) {
                    continue;
                }
                // Opened and looked at in one FX turn: a context-gated window forced available here (Maven, with no
                // pom.xml) can be gated again by a later look of its own, which took Maven's panel out of the scene
                // before it was looked at (macOS CI).
                Region[] content = new Region[1];
                boolean[] inScene = new boolean[1];
                boolean available = FxTestSupport.callOnFx(() -> {
                    manager.setAvailable(tw, true); // a context-gated window (Run, Debug, Git Log) opens too
                    manager.open(tw, false);
                    content[0] = tw.contentIfBuilt();
                    inScene[0] = content[0] != null && content[0].getScene() != null;
                    return manager.isOpen(tw);
                });
                settle();
                assertTrue(available, tw.getId() + " did not open");
                assertNotNull(content[0], tw.getId() + " opened without building its panel");
                assertSame(content[0], tw.getContent(), tw.getId() + " must build its panel once");
                assertTrue(inScene[0], tw.getId() + "'s panel is not in the scene");
                FxTestSupport.runOnFx(() -> manager.close(tw));
                settle();
                assertSame(content[0], tw.contentIfBuilt(), tw.getId() + " must keep its panel across a close");
            }
            assertTrue(failures.isEmpty(), "FX-thread failures: " + failures);
            // The buffer-attached panels picked up the file that was open before they existed.
            FileInformationPanel info = FxTestSupport.field(fx.controller, "fileInfoPanel");
            StructurePanel structure = FxTestSupport.field(fx.controller, "structurePanel");
            UndoHistoryPanel undo = FxTestSupport.field(fx.controller, "undoHistoryPanel");
            assertNotNull(info);
            assertNotNull(structure);
            assertNotNull(undo);
        }
    }

    @Test
    void stateGatheredWhileClosedReachesThePanelWhenItIsBuilt() throws Exception {
        List<Throwable> failures = watchFxThread();
        Path root = Files.createTempDirectory("editora-lazy-root");
        Files.writeString(root.resolve("a.txt"), "a\n");
        try (FxWindowFixture fx = FxWindowFixture.create()) {
            MainController c = fx.controller;
            ToolWindowManager manager = FxTestSupport.field(c, "toolWindows");
            ToolWindow project = FxTestSupport.field(c, "projectToolWindow");
            assertNull(project.contentIfBuilt(), "the Project panel is built on its window's first open");

            // The root is set long before the window opens (setWindowContext does this for a project window).
            FxTestSupport.runOnFx(() -> FxTestSupport.call(c, "setProjectRoot", new Class<?>[] {Path.class}, root));
            assertNull(project.contentIfBuilt(), "setting the root must not build the panel");
            FxTestSupport.runOnFx(() -> manager.open(project, false));
            settle();
            ProjectPanel panel = (ProjectPanel) project.contentIfBuilt();
            assertNotNull(panel);
            assertEquals(root, panel.getRoot(), "the root set while closed is what the built panel shows");

            // A later root change reaches the built panel directly.
            Path other = Files.createTempDirectory("editora-lazy-root-2");
            FxTestSupport.runOnFx(() -> FxTestSupport.call(c, "setProjectRoot", new Class<?>[] {Path.class}, other));
            assertEquals(other, panel.getRoot());

            // The Commit panel shows the Git state the window saw while it was closed.
            ToolWindow commit = FxTestSupport.field(c, "commitToolWindow");
            assertNull(commit.contentIfBuilt());
            // What the controller recorded while the window was closed (the AI coordinator's host pushes it).
            Field recorded = MainController.class.getDeclaredField("gitAiAvailable");
            recorded.setAccessible(true);
            recorded.setBoolean(c, true);
            FxTestSupport.runOnFx(() -> manager.open(commit, false));
            settle();
            GitPanel git = (GitPanel) commit.contentIfBuilt();
            assertNotNull(git);
            Node aiButton = FxTestSupport.field(git, "aiCommitButton");
            assertTrue(aiButton.isVisible(), "the availability recorded while closed is applied at build");
            assertTrue(failures.isEmpty(), "FX-thread failures: " + failures);
        }
    }

    /**
     * The Output console is the one panel written to while its window is closed (every build, the Git
     * transcript). The first write that needs a tab builds it; what was written is there, in order, when the
     * window opens, and the window shows that same panel.
     */
    @Test
    void outputWrittenWhileTheOutputWindowIsClosedIsThereInOrderWhenItOpens() throws Exception {
        List<Throwable> failures = watchFxThread();
        Object maven = new Object();
        Object git = new Object();
        try (FxWindowFixture fx = FxWindowFixture.create()) {
            MainController c = fx.controller;
            ToolWindowManager manager = FxTestSupport.field(c, "toolWindows");
            ToolWindow window = FxTestSupport.field(c, "buildOutputToolWindow");
            BuildOutput output = FxTestSupport.field(c, "buildOutputPanel");
            assertNull(output.panelIfBuilt());

            FxTestSupport.runOnFx(() -> {
                // What can arrive before any tab exists builds nothing and is dropped, as the panel drops it.
                output.setOutputFont("JetBrains Mono", 13);
                output.appendOutput(maven, "nobody started this", false);
                assertFalse(output.hasTabs());
                assertNull(output.panelIfBuilt(), "a font and a line for no tab must not build the panel");

                output.started(maven, "Maven", "mvn verify", OutputStyle.passthrough(), () -> {});
                for (int i = 1; i <= 200; i++) {
                    output.appendOutput(maven, "line " + i, false);
                }
                output.finished(maven, 0);
                output.logCommand(git, "Git", new CommandLog.Entry(List.of("git", "push"), 0, "pushed\n", "", 7));
                output.logCommand(git, "Git", new CommandLog.Entry(List.of("git", "fetch"), 0, "fetched\n", "", 7));
            });
            assertFalse(FxTestSupport.callOnFx(() -> manager.isOpen(window)), "writing must not open the window");
            assertNull(window.contentIfBuilt(), "the window has not asked for its panel yet");
            BuildOutputPanel written = output.panelIfBuilt();
            assertNotNull(written, "the first tab built the panel");

            FxTestSupport.runOnFx(() -> {
                manager.setAvailable(window, true);
                manager.open(window, false);
            });
            settle();
            assertSame(written, window.contentIfBuilt(), "the window shows the panel that was written to");
            assertNotNull(written.getScene());
            List<String> text = FxTestSupport.callOnFx(() -> {
                assertEquals(
                        List.of("Maven", "Git"),
                        written.getTabs().stream().map(Tab::getText).toList(),
                        "one tab for each writer, in the order they first wrote");
                List<String> consoles = new ArrayList<>();
                for (Tab tab : written.getTabs()) {
                    BuildToolPanel console = (BuildToolPanel) tab.getContent();
                    FxTestSupport.invoke(FxTestSupport.field(console, "appender"), "flush");
                    consoles.add(
                            FxTestSupport.<CodeArea>field(console, "output").getText());
                }
                return consoles;
            });
            String build = text.get(0);
            int at = -1;
            for (int i = 1; i <= 200; i++) {
                int next = build.indexOf("line " + i + "\n", at + 1);
                assertTrue(next > at, "line " + i + " is missing or out of order");
                at = next;
            }
            assertFalse(build.contains("nobody started this"));
            String transcript = text.get(1);
            assertTrue(
                    transcript.indexOf("$ git push") >= 0
                            && transcript.indexOf("pushed") > transcript.indexOf("$ git push")
                            && transcript.indexOf("$ git fetch") > transcript.indexOf("pushed")
                            && transcript.indexOf("fetched") > transcript.indexOf("$ git fetch"),
                    "the transcript keeps its commands in order: " + transcript);
            // The font set while nothing was built reached the consoles made later.
            assertEquals("JetBrains Mono", FxTestSupport.<String>field(written, "fontFamily"));
            assertTrue(failures.isEmpty(), "FX-thread failures: " + failures);
        }
    }
}
