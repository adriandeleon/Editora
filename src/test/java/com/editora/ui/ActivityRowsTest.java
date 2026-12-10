package com.editora.ui;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import com.editora.activity.ActivitySnapshot;
import com.editora.activity.JvmStats;
import com.editora.activity.PluginTimings;
import com.editora.activity.ProcSample;
import com.editora.activity.ProcessNode;
import com.editora.activity.ProcessTree;
import com.editora.process.ProcessKind;
import com.editora.process.ProcessLabel;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ActivityRowsTest {

    private static final long NOW_MILLIS = 1_000_000_000L;

    private static ProcessNode node(long pid, ProcessLabel label, List<ProcessNode> children) {
        ProcSample s = new ProcSample(pid, 1, "/usr/bin/prog" + pid + " --flag", 0, NOW_MILLIS - 90_000, 2048);
        return new ProcessNode(s, label, 1.5, children, 1.5, 2048);
    }

    private static ActivitySnapshot snapshot(
            List<ProcessNode> tracked, List<ProcessNode> untracked, List<ProcessLabel> remote) {
        ProcessNode self = new ProcessNode(
                new ProcSample(1, -1, "java", 0, NOW_MILLIS - 3_600_000, 800L << 20),
                null,
                3,
                List.of(),
                3,
                800L << 20);
        return new ActivitySnapshot(
                Instant.now(),
                new JvmStats(100, 200, 400, 5, 0, 0, 40),
                self,
                5,
                new ProcessTree(tracked, untracked),
                remote);
    }

    @Test
    void editoraComesFirstThenWhatItStartedWithKindAndFolder() {
        ProcessLabel jdtls = new ProcessLabel(ProcessKind.LANGUAGE_SERVER, "jdtls", Path.of("/work/editora"), "jdtls");
        List<ActivityRows.Node> groups = ActivityRows.build(
                snapshot(List.of(node(10, jdtls, List.of())), List.of(), List.of()),
                List.of(),
                List.of(),
                List.of(),
                null,
                0,
                NOW_MILLIS);

        ActivityRows.Node processes = groups.get(0);
        assertEquals(ActivityRows.PROCESSES, processes.row().key());
        assertEquals(ActivityRows.Type.SELF, processes.children().get(0).row().type());
        ActivityRows.Row server = processes.children().get(1).row();
        assertEquals("jdtls", server.name());
        assertEquals("Language server · editora", server.details());
        assertEquals("1 min", server.time());
        assertTrue(server.stoppable());
        assertTrue(server.restartable());
        // The numbers behind the text, for the bars under CPU and Memory, and the kind, for the icon.
        assertEquals(1.5, server.cpuValue());
        assertEquals(2048, server.memoryValue());
        assertEquals(ProcessKind.LANGUAGE_SERVER, server.kind());
        ActivityRows.Row editora = processes.children().get(0).row();
        assertEquals(3, editora.cpuValue());
        assertEquals(800L << 20, editora.memoryValue());
        assertEquals(null, editora.kind());
        assertEquals(-1, processes.row().cpuValue(), "a group has no numbers");
        // No untracked, remote or plugin group when there is nothing to put in it; background work always shows.
        assertEquals(
                List.of(ActivityRows.PROCESSES, ActivityRows.TASKS),
                groups.stream().map(g -> g.row().key()).toList());
    }

    @Test
    void onlyATrackedLanguageServerRestartsAndOnlyTrackedProcessesStop() {
        ProcessLabel shell = ProcessLabel.of(ProcessKind.TERMINAL, "", null);
        ProcessNode child =
                new ProcessNode(new ProcSample(21, 20, "/bin/cat", 0, NOW_MILLIS, 1), null, 0, List.of(), 0, 1);
        List<ActivityRows.Node> groups = ActivityRows.build(
                snapshot(List.of(node(20, shell, List.of(child))), List.of(node(30, null, List.of())), List.of()),
                List.of(),
                List.of(),
                List.of(),
                null,
                0,
                NOW_MILLIS);

        ActivityRows.Node terminal = groups.get(0).children().get(1);
        assertEquals("prog20", terminal.row().name(), "an unnamed label falls back to the program's name");
        assertTrue(terminal.row().stoppable());
        assertFalse(terminal.row().restartable());
        ActivityRows.Row cat = terminal.children().get(0).row();
        assertEquals(ActivityRows.Type.PROCESS, cat.type());
        assertFalse(cat.stoppable(), "a process Editora did not start is never stopped from Activity");
        assertEquals(ActivityRows.UNTRACKED, groups.get(1).row().key());
        assertEquals(
                "/usr/bin/prog30 --flag", groups.get(1).children().get(0).row().details());
    }

    @Test
    void backgroundWorkNamesItsWindowAndOnlyACancellableTaskCancels() {
        BackgroundTasks.Task search = new BackgroundTasks.Task(1, "Searching…", () -> {}, 0);
        BackgroundTasks.Task build = new BackgroundTasks.Task(2, "Building…", null, 0);
        List<ActivityRows.Node> groups = ActivityRows.build(
                snapshot(List.of(), List.of(), List.of()),
                List.of(new ActivityRows.WindowTasks("editora", List.of(search, build))),
                List.of(),
                List.of(),
                null,
                65_000_000_000L,
                NOW_MILLIS);

        ActivityRows.Node tasks = groups.get(1);
        assertEquals("Background work (2)", tasks.row().name());
        ActivityRows.Row first = tasks.children().get(0).row();
        assertEquals("editora", first.details());
        assertEquals("1 min", first.time());
        assertTrue(first.cancellable());
        assertFalse(tasks.children().get(1).row().cancellable());
    }

    @Test
    void pluginsAreListedBusiestFirstWithTheirFailures() {
        List<ActivityRows.Node> groups = ActivityRows.build(
                snapshot(List.of(), List.of(), List.of()),
                List.of(),
                List.of(new ActivityRows.PluginName("quiet", "Quiet"), new ActivityRows.PluginName("busy", "Busy")),
                List.of(new PluginTimings.Stats("busy", "Busy", 3, 90_000_000L, 60_000_000L, 1)),
                null,
                0,
                NOW_MILLIS);

        ActivityRows.Node plugins = groups.get(groups.size() - 1);
        assertEquals(ActivityRows.PLUGINS, plugins.row().key());
        ActivityRows.Row busy = plugins.children().get(0).row();
        assertEquals("Busy", busy.name());
        assertEquals("3 calls · slowest 60 ms · 1 failure", busy.details());
        assertEquals("90 ms", busy.time());
        assertEquals("No calls timed yet", plugins.children().get(1).row().details());
    }

    @Test
    void remoteProcessesHaveNoNumbers() {
        ProcessLabel remote = ProcessLabel.of(ProcessKind.TERMINAL, "ssh:devbox", null);
        List<ActivityRows.Node> groups = ActivityRows.build(
                snapshot(List.of(), List.of(), List.of(remote)), List.of(), List.of(), List.of(), null, 0, NOW_MILLIS);

        ActivityRows.Node group = groups.get(1);
        assertEquals(ActivityRows.REMOTE, group.row().key());
        ActivityRows.Row row = group.children().get(0).row();
        assertEquals("ssh:devbox", row.name());
        assertEquals("—", row.cpu());
        assertFalse(row.stoppable());
    }

    @Test
    void stoppingAsksWithTheProgramsName() {
        ActivityRows.Row row = ActivityRows.build(
                        snapshot(
                                List.of(node(20, ProcessLabel.of(ProcessKind.RUN, "SpringApp", null), List.of())),
                                List.of(),
                                List.of()),
                        List.of(),
                        List.of(),
                        List.of(),
                        null,
                        0,
                        NOW_MILLIS)
                .get(0)
                .children()
                .get(1)
                .row();
        Confirm.Question q = ActivityCoordinator.stopQuestion(row);
        assertEquals("Stop", q.action());
        assertTrue(q.message().contains("“SpringApp”"), q.message());
    }
}
