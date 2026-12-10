package com.editora.ui;

import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.editora.activity.ActivitySnapshot;
import com.editora.activity.ActivityText;
import com.editora.activity.PluginTimings;
import com.editora.activity.ProcessNode;
import com.editora.process.ProcessKind;
import com.editora.process.ProcessLabel;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * Turns one Activity sample, the windows' background tasks and the plugins' timings into the rows the Activity
 * tab shows. Pure: no JavaFX, so what each row says is unit-tested without a window.
 */
final class ActivityRows {

    /** What a row is, which says which actions it offers. */
    enum Type {
        GROUP,
        /** Editora's own process. */
        SELF,
        /** A process Editora started and tracks: it can be stopped. */
        TRACKED,
        /** A child of a tracked process, or of Editora, that nobody tracked: shown, never stopped from here. */
        PROCESS,
        REMOTE,
        TASK,
        PLUGIN
    }

    /**
     * One row. {@code key} names it across samples, so its tree item, expansion and selection survive a refresh.
     *
     * @param pid the process id for a process row, else -1
     * @param commandLine the full command line for a process row, else ""
     * @param label what Editora started a tracked process as, else null
     * @param task the running task for a task row, else null
     * @param cpuValue the CPU percentage behind {@code cpu} (of one core), else -1
     * @param memoryValue the resident bytes behind {@code memory}, else -1
     */
    record Row(
            String key,
            Type type,
            String name,
            String details,
            String pid,
            String cpu,
            String memory,
            String time,
            long pidValue,
            String commandLine,
            @Nullable ProcessLabel label,
            BackgroundTasks.@Nullable Task task,
            double cpuValue,
            long memoryValue) {

        static Row group(String key, String title) {
            return new Row(key, Type.GROUP, title, "", "", "", "", "", -1, "", null, null, -1, -1);
        }

        /** What a process row was started as, for its icon; null for every other row. */
        @Nullable
        ProcessKind kind() {
            return label == null ? null : label.kind();
        }

        boolean stoppable() {
            return type == Type.TRACKED;
        }

        boolean restartable() {
            return type == Type.TRACKED
                    && label != null
                    && label.kind() == ProcessKind.LANGUAGE_SERVER
                    && label.featureId() != null;
        }

        boolean cancellable() {
            return type == Type.TASK && task != null && task.cancellable();
        }
    }

    /** A row with the rows under it. */
    record Node(Row row, List<Node> children) {}

    /** The background tasks of one window. */
    record WindowTasks(String window, List<BackgroundTasks.Task> tasks) {}

    /** A running plugin, named. */
    record PluginName(String id, String name) {}

    /** Group keys, also the order of the groups. */
    static final String PROCESSES = "group:processes";

    static final String UNTRACKED = "group:untracked";
    static final String REMOTE = "group:remote";
    static final String TASKS = "group:tasks";
    static final String PLUGINS = "group:plugins";

    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");

    private ActivityRows() {}

    /**
     * The tab's groups: the processes Editora started (Editora itself first), the children nobody tracked (only
     * when there are any), remote processes (only when there are any), background work, and plugins (only when
     * a plugin runs).
     *
     * @param nowNanos {@link System#nanoTime()} now, for the tasks' running time
     * @param nowMillis wall time now, for the processes' uptime
     */
    static List<Node> build(
            ActivitySnapshot snapshot,
            List<WindowTasks> windows,
            List<PluginName> plugins,
            List<PluginTimings.Stats> timings,
            @Nullable Instant timedSince,
            long nowNanos,
            long nowMillis) {
        List<Node> groups = new ArrayList<>();

        List<Node> processes = new ArrayList<>();
        processes.add(new Node(selfRow(snapshot, nowMillis), List.of()));
        for (ProcessNode n : snapshot.processes().tracked()) {
            processes.add(processNode(n, nowMillis));
        }
        groups.add(new Node(
                Row.group(
                        PROCESSES,
                        tr(
                                "activity.group.processes",
                                snapshot.processes().tracked().size())),
                processes));

        List<ProcessNode> untracked = snapshot.processes().untracked();
        if (!untracked.isEmpty()) {
            List<Node> rows = new ArrayList<>();
            for (ProcessNode n : untracked) {
                rows.add(processNode(n, nowMillis));
            }
            groups.add(new Node(Row.group(UNTRACKED, tr("activity.group.untracked", untracked.size())), rows));
        }

        if (!snapshot.remote().isEmpty()) {
            List<Node> rows = new ArrayList<>();
            int i = 0;
            for (ProcessLabel label : snapshot.remote()) {
                String key = "remote:" + i++ + ":" + label.kind() + ":" + label.name();
                rows.add(new Node(
                        new Row(
                                key,
                                Type.REMOTE,
                                label.name().isBlank() ? tr(label.kind().messageKey()) : label.name(),
                                details(label, 1),
                                "",
                                ActivityText.UNKNOWN,
                                ActivityText.UNKNOWN,
                                ActivityText.UNKNOWN,
                                -1,
                                "",
                                label,
                                null,
                                -1,
                                -1),
                        List.of()));
            }
            groups.add(new Node(Row.group(REMOTE, tr("activity.group.remote", rows.size())), rows));
        }

        List<Node> tasks = new ArrayList<>();
        for (WindowTasks w : windows) {
            for (BackgroundTasks.Task t : w.tasks()) {
                tasks.add(new Node(
                        new Row(
                                "task:" + w.window() + ":" + t.id(),
                                Type.TASK,
                                t.label(),
                                w.window(),
                                "",
                                "",
                                "",
                                ActivityText.elapsed((nowNanos - t.startedNanos()) / 1_000_000),
                                -1,
                                "",
                                null,
                                t,
                                -1,
                                -1),
                        List.of()));
            }
        }
        groups.add(new Node(Row.group(TASKS, tr("activity.group.tasks", tasks.size())), tasks));

        if (!plugins.isEmpty()) {
            Map<String, PluginTimings.Stats> byId = new HashMap<>();
            for (PluginTimings.Stats s : timings) {
                byId.put(s.pluginId(), s);
            }
            List<Node> rows = new ArrayList<>();
            for (PluginName p : plugins) {
                PluginTimings.Stats s = byId.get(p.id());
                rows.add(new Node(pluginRow(p, s), List.of()));
            }
            // The busiest plugin first, the same order the processes take.
            rows.sort((a, b) -> Long.compare(totalOf(byId, b.row()), totalOf(byId, a.row())));
            String since = timedSince == null
                    ? ""
                    : LocalTime.ofInstant(timedSince, ZoneId.systemDefault()).format(CLOCK);
            String title = since.isEmpty()
                    ? tr("activity.group.plugins", rows.size())
                    : tr("activity.group.pluginsSince", rows.size(), since);
            groups.add(new Node(Row.group(PLUGINS, title), rows));
        }
        return groups;
    }

    private static long totalOf(Map<String, PluginTimings.Stats> byId, Row row) {
        PluginTimings.Stats s = byId.get(row.key().substring("plugin:".length()));
        return s == null ? 0 : s.totalNanos();
    }

    private static Row selfRow(ActivitySnapshot snapshot, long nowMillis) {
        ProcessNode self = snapshot.self();
        return new Row(
                "self",
                Type.SELF,
                tr("activity.self"),
                tr("activity.self.details"),
                Long.toString(self.pid()),
                ActivityText.percent(self.cpuPercent()),
                ActivityText.bytes(self.sample().rssBytes()),
                uptime(self.sample().startMillis(), nowMillis),
                self.pid(),
                self.sample().command(),
                null,
                null,
                self.cpuPercent(),
                self.sample().rssBytes());
    }

    private static Node processNode(ProcessNode n, long nowMillis) {
        List<Node> children = new ArrayList<>();
        for (ProcessNode child : n.children()) {
            children.add(processNode(child, nowMillis));
        }
        ProcessLabel label = n.label();
        Type type = label != null ? Type.TRACKED : Type.PROCESS;
        String name = label != null && !label.name().isBlank()
                ? label.name()
                : programName(n.sample().command());
        if (name.isBlank()) {
            name = tr("activity.unnamedProcess");
        }
        String details = label != null
                ? details(label, n.processCount())
                : shortCommand(n.sample().command());
        Row row = new Row(
                "pid:" + n.pid() + ":" + n.sample().startMillis(),
                type,
                name,
                details,
                Long.toString(n.pid()),
                ActivityText.percent(n.totalCpuPercent()),
                ActivityText.bytes(n.totalRssBytes()),
                uptime(n.sample().startMillis(), nowMillis),
                n.pid(),
                n.sample().command(),
                label,
                null,
                n.totalCpuPercent(),
                n.totalRssBytes());
        return new Node(row, children);
    }

    private static Row pluginRow(PluginName p, PluginTimings.@Nullable Stats s) {
        String details;
        String time;
        if (s == null || (s.calls() == 0 && s.failures() == 0)) {
            details = tr("activity.plugin.noCalls");
            time = ActivityText.UNKNOWN;
        } else {
            details = s.failures() > 0
                    ? tr(
                            "activity.plugin.callsFailed",
                            s.calls(),
                            ActivityText.millis(s.slowestNanos() / 1e6),
                            s.failures())
                    : tr("activity.plugin.calls", s.calls(), ActivityText.millis(s.slowestNanos() / 1e6));
            time = s.calls() == 0 ? ActivityText.UNKNOWN : ActivityText.millis(s.totalNanos() / 1e6);
        }
        return new Row(
                "plugin:" + p.id(),
                Type.PLUGIN,
                p.name(),
                details,
                "",
                "",
                ActivityText.UNKNOWN,
                time,
                -1,
                "",
                null,
                null,
                -1,
                -1);
    }

    /** "Language server · editora", plus "· 3 processes" when the row stands for several. */
    static String details(ProcessLabel label, int processCount) {
        StringBuilder out = new StringBuilder(tr(label.kind().messageKey()));
        Path root = label.root();
        Path folder = root == null ? null : root.getFileName();
        if (folder != null) {
            out.append(" · ").append(folder);
        }
        if (processCount > 1) {
            out.append(" · ").append(tr("activity.processCount", processCount));
        }
        return out.toString();
    }

    /** The program's file name from a command line ("/usr/bin/java -jar x" → "java"). */
    static String programName(String commandLine) {
        String trimmed = commandLine.strip();
        if (trimmed.isEmpty()) {
            return "";
        }
        int space = trimmed.indexOf(' ');
        String program = space < 0 ? trimmed : trimmed.substring(0, space);
        int slash = Math.max(program.lastIndexOf('/'), program.lastIndexOf('\\'));
        return slash >= 0 ? program.substring(slash + 1) : program;
    }

    /** A command line cut to fit a column; the whole of it is what Copy Command Line copies. */
    static String shortCommand(String commandLine) {
        String one = commandLine.strip().replaceAll("\\s+", " ");
        return one.length() <= 120 ? one : one.substring(0, 119) + "…";
    }

    private static String uptime(long startMillis, long nowMillis) {
        return startMillis < 0 ? ActivityText.UNKNOWN : ActivityText.elapsed(nowMillis - startMillis);
    }
}
