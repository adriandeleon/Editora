package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;

import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import com.editora.config.Settings;
import com.editora.editor.EditorBuffer;
import com.editora.editor.todo.TodoMark;
import com.editora.editor.todo.TodoMatcher;
import com.editora.todo.TodoComment;
import com.editora.todo.TodoEdit;
import com.editora.todo.TodoGrouping;
import com.editora.todo.TodoMatch;
import com.editora.todo.TodoPartColors;
import com.editora.todo.TodoPattern;
import com.editora.todo.TodoPatterns;
import com.editora.todo.TodoScanner;
import com.editora.todo.TodoService;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * TODO / highlight-pattern feature (in-editor highlight matcher + the tool-window project/open-files scan +
 * the {@code todo.*} commands), extracted from {@link MainController} via the {@link CoordinatorHost} pattern.
 * Owns the {@link TodoService} + the {@link TodoPanel}; {@code MainController} keeps the {@code ToolWindow}
 * (built with {@link #panel()}) plus the {@code view.toggleTodoHighlight} command (it routes through the
 * generic {@code toggleSetting} helper and just delegates its apply to {@link #applyHighlight()}).
 */
final class TodoCoordinator {

    /** Window hooks beyond {@link CoordinatorHost} (project root, open-in-editor, the TODO tool window). */
    interface Ops {
        /** This window's project root, or {@code null} for the no-project window (scan the active tab only). */
        @Nullable
        Path projectRoot();

        /** Opens {@code file} and jumps to {@code line}/{@code col} (a clicked TODO result). */
        void openMatch(Path file, int line, int col);

        boolean isToolWindowOpen();

        void toggleToolWindow();

        /** Home-collapsed display form of an absolute path (shared with the search-scope label). */
        String homeCollapsed(String absolutePath);

        /**
         * Opens {@code file}, and if its 1-based {@code line} still reads exactly {@code expectedLine}, replaces
         * that paragraph with {@code newLine} as one undoable edit (marks the buffer dirty), then runs
         * {@code afterApply}. A no-op with a status message when the line changed since the scan.
         */
        void applyLineEdit(Path file, int line, String expectedLine, String newLine, Runnable afterApply);
    }

    private final CoordinatorHost host;
    private final Ops ops;
    private final TodoService service = new TodoService();
    /** The TODO panel, built on its first use (the tool window's first open, or a scan). */
    private @Nullable TodoPanel panel;

    private final TodoPanel.Actions panelActions;
    /** State pushed to the panel while it did not exist, replayed when it is built. */
    private @Nullable Path activeFile;

    private List<String> keywords = List.of();

    private @Nullable CommandRegistry registry;
    /** The compiled-pattern matcher pushed to every buffer; rebuilt on init + each settings apply. */
    private TodoMatcher matcher = text -> List.of();
    /** Effective highlight on/off (Settings.todoHighlight). */
    private boolean highlightOn;

    TodoCoordinator(CoordinatorHost host, Ops ops) {
        this.host = host;
        this.ops = ops;
        this.panelActions = new TodoPanel.Actions() {
            @Override
            public void openMatch(Path file, int line, int col) {
                ops.openMatch(file, line, col);
            }

            @Override
            public void refresh() {
                runScan();
            }

            @Override
            public void setPriority(Path file, TodoMatch m, @Nullable String priority) {
                TodoComment parsed = m.parsed(); // the panel's edit menu needs one
                if (parsed != null) {
                    applyEdit(file, m, TodoEdit.withPriority(m.lineText(), m.col() - 1, parsed, priority));
                }
            }

            @Override
            public void setKeyword(Path file, TodoMatch m, String keyword) {
                TodoComment parsed = m.parsed();
                if (parsed != null) {
                    applyEdit(file, m, TodoEdit.withKeyword(m.lineText(), m.col() - 1, parsed, keyword));
                }
            }

            @Override
            public void editDescription(Path file, TodoMatch m) {
                TodoComment parsed = m.parsed();
                if (parsed == null) {
                    return;
                }
                host.promptText(
                        tr("todo.editDescription.title"),
                        tr("todo.editDescription.label"),
                        parsed.description(),
                        text -> applyEdit(file, m, TodoEdit.withDescription(m.lineText(), m.col() - 1, parsed, text)));
            }
        };
    }

    /** True while {@link #restoreGroupByOnce} is programmatically setting the group-by (suppresses re-saving). */
    private boolean restoringGroupBy;

    private boolean groupByRestored;

    /** Restores the persisted "Group by" dimension once, on the first {@link #applyHighlight} (config is ready). */
    private void restoreGroupByOnce() {
        if (groupByRestored) {
            return;
        }
        groupByRestored = true;
        if (panel != null) {
            applyGroupBy(panel); // else when the panel is built
        }
    }

    /** Sets the panel's group-by from the persisted setting without re-saving it. */
    private void applyGroupBy(TodoPanel panel) {
        restoringGroupBy = true;
        panel.setGroupBy(parseGroupBy(host.settings().getTodoGroupBy()));
        restoringGroupBy = false;
    }

    /** Parses a persisted "Group by" name back to the enum, defaulting to {@code FILE} for anything unknown. */
    private static TodoGrouping.GroupBy parseGroupBy(String name) {
        try {
            return TodoGrouping.GroupBy.valueOf(name);
        } catch (IllegalArgumentException | NullPointerException e) {
            return TodoGrouping.GroupBy.FILE;
        }
    }

    /** Rewrites the match's source line (undoable) via the controller, then re-scans if the panel is open. */
    private void applyEdit(Path file, TodoMatch m, String newLine) {
        if (m.parsed() == null || newLine.equals(m.lineText())) {
            return;
        }
        ops.applyLineEdit(file, m.line(), m.lineText(), newLine, this::refreshPanelIfOpen);
    }

    TodoPanel panel() {
        if (panel == null) {
            panel = new TodoPanel(panelActions);
            // Persist any group-by change the user makes. The lambda reads settings lazily (config isn't set
            // when the coordinator is constructed — it is a MainController field), and the restore is guarded
            // so it doesn't re-save the value it just restored.
            panel.setGroupByChangeHandler(g -> {
                if (restoringGroupBy) {
                    return;
                }
                host.settings().setTodoGroupBy(g.name());
                host.requestSave();
            });
            if (groupByRestored) {
                applyGroupBy(panel);
            }
            panel.setKeywords(keywords);
            panel.setActiveFile(activeFile);
            refreshScope();
        }
        return panel;
    }

    /** Sorts the TODO tree so the active file's group is on top (pass the normalized path; on tab switch).
     *  In the no-project window the panel shows only the active tab, so a switch re-scans it instead. */
    void setActiveFile(java.nio.file.@Nullable Path normalizedActive) {
        activeFile = normalizedActive;
        if (panel != null) {
            panel.setActiveFile(normalizedActive);
        }
        if (activeTabOnly()) {
            refreshScope();
            refreshPanelIfOpenQuietly();
        }
    }

    /** True in the no-project window, where the TODO tool window lists only the active tab's matches and
     *  is hidden while that tab has none. A project window scans its whole tree and is always available. */
    boolean activeTabOnly() {
        return ops.projectRoot() == null;
    }

    /**
     * Whether the TODO tool window should be offered for {@code b} (the active buffer): always in a project
     * window; in the no-project window only for a saved buffer whose own TODO highlight found something
     * (the panel's scan skips untitled buffers, so offering one would open an empty window).
     */
    boolean availableFor(@Nullable EditorBuffer b) {
        if (b == null) {
            return false;
        }
        return !activeTabOnly() || (b.getPath() != null && !b.todoMarks().isEmpty());
    }

    /** The active tab's TODO lines (line + text) at the panel's last scan in the no-project window, so a
     *  debounced edit that leaves them alone (typing elsewhere) does not rebuild the panel. */
    private @Nullable List<String> lastActiveTabKey;

    private static List<String> todoLinesKey(@Nullable EditorBuffer b) {
        if (b == null) {
            return List.of();
        }
        List<String> key = new ArrayList<>(b.todoMarks().size());
        for (TodoMark m : b.todoMarks()) {
            key.add(m.line() + ":" + m.lineText());
        }
        return key;
    }

    /**
     * The active buffer's TODO highlight was re-scanned (the buffer's debounced pass). In the no-project
     * window the open panel follows the tab's edits live — a one-file scan — but only when a TODO line was
     * added, removed, moved or changed, and without the status-bar chatter of an explicit refresh.
     */
    void activeBufferTodosChanged(EditorBuffer b) {
        if (!activeTabOnly() || !ops.isToolWindowOpen() || todoLinesKey(b).equals(lastActiveTabKey)) {
            return;
        }
        runScan(true);
    }

    /** Re-scans the open panel without the status-bar messages of an explicit refresh. */
    void refreshPanelIfOpenQuietly() {
        if (ops.isToolWindowOpen()) {
            runScan(true);
        }
    }

    /** {@code tool.todo}: in the no-project window a tab without TODOs has no window to show — say so. */
    private void toggleToolWindow() {
        if (!ops.isToolWindowOpen() && activeTabOnly() && !availableFor(host.activeBuffer())) {
            host.setStatus(tr("status.todo.none"));
            return;
        }
        ops.toggleToolWindow();
    }

    void registerCommands(CommandRegistry registry) {
        this.registry = registry;
        registry.register(Command.of("tool.todo", this::toggleToolWindow));
        registry.register(Command.of("todo.refresh", () -> {
            if (!ops.isToolWindowOpen()) {
                if (activeTabOnly() && !availableFor(host.activeBuffer())) {
                    host.setStatus(tr("status.todo.none"));
                    return;
                }
                ops.toggleToolWindow();
            }
            runScan();
        }));
        registry.register(Command.of("todo.addPattern", this::promptAddPattern));
        registry.register(Command.of("todo.next", () -> jumpTodo(true)));
        registry.register(Command.of("todo.previous", () -> jumpTodo(false)));
    }

    /** Moves the caret to the next/previous TODO match in the active buffer (wrapping). */
    private void jumpTodo(boolean forward) {
        EditorBuffer b = host.activeBuffer();
        boolean found = b != null && (forward ? b.jumpToNextTodo() : b.jumpToPreviousTodo());
        if (!found) {
            host.setStatus(tr("status.todo.none"));
        }
    }

    /** Compiles the configured patterns and pushes the highlight matcher + on/off to every buffer. On by
     *  default; the project / open-files scan in the TODO tool window is lazy (refreshed on demand). */
    void applyHighlight() {
        restoreGroupByOnce(); // first apply (init) runs after config is set — safe to read the saved group-by
        Settings s = host.settings();
        highlightOn = s.isTodoHighlight();
        List<TodoPatterns.Compiled> compiled = highlightOn ? TodoPatterns.compile(s.getTodoPatterns()) : List.of();
        TodoPartColors partColors = TodoPartColors.of(
                s.getTodoTagColor(),
                s.getTodoPriorityCriticalColor(),
                s.getTodoPriorityHighColor(),
                s.getTodoPriorityMediumColor(),
                s.getTodoPriorityLowColor());
        matcher = text -> toTodoMarks(TodoScanner.scan(text, compiled), partColors);
        host.forEachBuffer(this::applyToBuffer);
        // The panel offers these when reopening a DONE item (mark-done overwrote whatever it was).
        List<String> names = new ArrayList<>();
        for (TodoPatterns.Compiled c : compiled) {
            names.add(c.name());
        }
        keywords = names;
        if (panel != null) {
            panel.setKeywords(names);
        }
        refreshPanelIfOpen();
    }

    /** Pushes the current matcher + enabled state to one buffer (used by applyHighlight + addBuffer). */
    void applyToBuffer(EditorBuffer b) {
        if (b == null) {
            return;
        }
        b.setTodoMatcher(matcher);
        b.setTodoHighlightEnabled(highlightOn);
    }

    /**
     * Maps pure scanner matches to the editor's neutral highlight marks: the keyword offsets + 0-based line +
     * color, plus the absolute {@code [tag]} / {@code (priority)} spans (with their part colors) when the
     * comment parsed structurally, so the overlay can color each part. Part offsets are line-relative in the
     * parse, so they're rebased to absolute via the line start ({@code keywordStart − (col − 1)}).
     */
    private static List<TodoMark> toTodoMarks(List<TodoMatch> matches, TodoPartColors partColors) {
        List<TodoMark> out = new ArrayList<>(matches.size());
        for (TodoMatch m : matches) {
            int line0 = Math.max(0, m.line() - 1);
            TodoComment p = m.parsed();
            if (p == null) {
                out.add(new TodoMark(m.start(), m.end(), line0, m.lineText(), m.color()));
                continue;
            }
            int lineStart = m.start() - (m.col() - 1); // absolute offset of the line's first char
            int tagStart = p.hasTag() ? lineStart + p.tagStart() : -1;
            int tagEnd = p.hasTag() ? lineStart + p.tagEnd() : -1;
            int priStart = p.hasPriority() ? lineStart + p.priorityStart() : -1;
            int priEnd = p.hasPriority() ? lineStart + p.priorityEnd() : -1;
            String priority = p.priority();
            out.add(new TodoMark(
                    m.start(),
                    m.end(),
                    line0,
                    m.lineText(),
                    m.color(),
                    tagStart,
                    tagEnd,
                    p.hasTag() ? partColors.tag() : null,
                    priStart,
                    priEnd,
                    priority == null ? null : partColors.priorityColor(priority)));
        }
        return out;
    }

    /** Re-runs the TODO tool-window scan if it's open (e.g. after the patterns changed). */
    void refreshPanelIfOpen() {
        if (ops.isToolWindowOpen()) {
            runScan();
        }
    }

    /** Scans for TODO/highlight matches and fills the tool window: the open project's tree when a project
     *  is open, else just the active tab. Off-thread (TodoService); no-op when the feature is off. */
    void runScan() {
        runScan(false);
    }

    /** {@link #runScan()}; {@code quiet} (an automatic re-scan) leaves the status bar alone. */
    private void runScan(boolean quiet) {
        refreshScope(); // keep the panel's "scanning in" label in step with what we scan
        Settings s = host.settings();
        if (!s.isTodoHighlight()) {
            panel().setResults(new TodoService.Outcome(List.of(), 0, 0, false));
            return;
        }
        List<TodoPatterns.Compiled> compiled = TodoPatterns.compile(s.getTodoPatterns());
        // Scope: THIS window's project tree (Ops.projectRoot) plus the open buffers' unsaved text, else (the
        // "No Project" window) only the active tab — the global window must not inherit a project root from
        // another window, and its panel lists the file being edited rather than every tab.
        Path root = ops.projectRoot();
        Map<Path, String> open = new HashMap<>();
        if (root == null) {
            EditorBuffer b = host.activeBuffer();
            lastActiveTabKey = todoLinesKey(b);
            if (b != null && b.getPath() != null) {
                open.put(b.getPath().toAbsolutePath().normalize(), b.getContent());
            }
        } else {
            host.forEachBuffer(b -> {
                if (b.getPath() != null) {
                    open.put(b.getPath().toAbsolutePath().normalize(), b.getContent());
                }
            });
        }
        service.setRespectGitignore(s.isSearchRespectGitignore()); // same "exclude .gitignore" setting as search
        if (!quiet) {
            host.setStatus(tr("todo.scanning"));
        }
        Consumer<TodoService.Outcome> done = outcome -> {
            if (root != null) {
                onProjectTodos.accept(outcome); // the Project Map marks the project's TODOs too
            }
            if (panel == null && !ops.isToolWindowOpen()) {
                return; // asked for the Map alone: no window to fill, nothing to say
            }
            panel().setResults(outcome);
            if (!quiet) {
                host.setStatus(
                        outcome.totalMatches() == 0
                                ? tr("todo.none")
                                : tr("todo.summary", outcome.totalMatches(), outcome.fileCount()));
            }
        };
        if (root != null) {
            service.scanProject(compiled, root, open, done); // remembered: the Map's next ask merges into it
        } else {
            service.scan(compiled, null, open, done);
        }
    }

    /** The open buffers with a path, by their normalized path, as the scans read them. */
    private Map<Path, String> openContents() {
        Map<Path, String> open = new HashMap<>();
        host.forEachBuffer(b -> {
            if (b.getPath() != null) {
                open.put(b.getPath().toAbsolutePath().normalize(), b.getContent());
            }
        });
        return open;
    }

    /** Told each project scan's outcome (the Project Map's TODO marks); nothing by default. */
    private Consumer<TodoService.Outcome> onProjectTodos = outcome -> {};

    /** Where each project scan's outcome goes besides the TODO window: the Project Map (Map gaps round 3, item 5). */
    void setOnProjectTodos(@Nullable Consumer<TodoService.Outcome> sink) {
        onProjectTodos = sink == null ? outcome -> {} : sink;
    }

    /**
     * The Project Map asks for the project's TODOs: a quiet project scan, whose outcome fills the TODO window too
     * when it is open (one scan for both: the service drops a scan a newer one supersedes). Nothing without a
     * project, and an empty answer while TODO highlighting is off. {@code changed} null asks for a whole scan (the
     * Map shown, its folder changed); else only those folders are read again and merged into the last project scan
     * (a save, a file come or gone: MAP-2), which is a whole scan only when there is none to merge into.
     */
    void scanForMap(@Nullable Set<Path> changed) {
        Path root = ops.projectRoot();
        if (root == null) {
            return;
        }
        Settings s = host.settings();
        if (!s.isTodoHighlight()) {
            onProjectTodos.accept(new TodoService.Outcome(List.of(), 0, 0, false));
            return;
        }
        if (changed == null) {
            runScan(true);
            return;
        }
        service.setRespectGitignore(s.isSearchRespectGitignore());
        service.rescan(TodoPatterns.compile(s.getTodoPatterns()), root, changed, openContents(), outcome -> {
            onProjectTodos.accept(outcome);
            if (panel != null || ops.isToolWindowOpen()) {
                panel().setResults(outcome); // the same answer a whole scan would have given the window
            }
        });
    }

    /** One-off TODO scan for the MCP bridge — same scope/patterns as {@link #runScan} but delivering the
     *  raw {@link TodoService.Outcome} to {@code cb} (no panel/status side-effects). Empty when the feature
     *  is off. An encrypted buffer is left out. FX-thread call; {@code cb} fires on the FX thread. */
    void scanForMcp(Consumer<TodoService.Outcome> cb) {
        scanForMcp(null, cb);
    }

    /** {@link #scanForMcp(Consumer)} of {@code folder} (one of the project's) instead of the project, when given. */
    void scanForMcp(@Nullable Path folder, Consumer<TodoService.Outcome> cb) {
        Settings s = host.settings();
        if (!s.isTodoHighlight()) {
            cb.accept(new TodoService.Outcome(List.of(), 0, 0, false));
            return;
        }
        List<TodoPatterns.Compiled> compiled = TodoPatterns.compile(s.getTodoPatterns());
        Map<Path, String> open = new HashMap<>();
        host.forEachBuffer(b -> {
            if (b.getPath() != null) {
                // An encrypted buffer's text stays in Editora (ADR 0017): it is scanned as empty, so neither its
                // decrypted lines nor the file on disk reach the client (MCP review 2026-11-29, finding 7).
                open.put(
                        b.getPath().toAbsolutePath().normalize(), b.encryption().isEncrypted() ? "" : b.getContent());
            }
        });
        service.setRespectGitignore(s.isSearchRespectGitignore());
        service.scan(compiled, folder != null ? folder : ops.projectRoot(), open, cb);
    }

    /** Pushes the current TODO scan scope to the panel's label: this window's project tree (when one is
     *  open), else the active tab's file — matching what {@link #runScan} actually scans. */
    private void refreshScope() {
        if (panel == null) {
            return; // applied when the panel is built
        }
        Path root = ops.projectRoot();
        if (root == null) {
            EditorBuffer b = host.activeBuffer();
            Path file = b == null ? null : b.getPath();
            if (file == null) {
                panel.setScope(tr("todo.scopeCurrentFile"), null);
            } else {
                String full = file.toAbsolutePath().normalize().toString();
                panel.setScope(ops.homeCollapsed(full), full);
            }
            return;
        }
        String full = root.toString();
        panel.setScope(ops.homeCollapsed(full), full);
    }

    /** Quick-add a highlight pattern from the palette (name → regex); full editing is in Settings. */
    private void promptAddPattern() {
        host.promptText(tr("todo.addPattern.title"), tr("todo.addPattern.nameLabel"), "", name -> {
            if (name == null || name.isBlank()) {
                return;
            }
            String suggested = "\\b" + Pattern.quote(name.strip()) + "\\b";
            host.promptText(tr("todo.addPattern.title"), tr("todo.addPattern.regexLabel"), suggested, regex -> {
                if (regex == null || regex.isBlank()) {
                    return;
                }
                Settings s = host.settings();
                List<TodoPattern> list = new ArrayList<>(s.getTodoPatterns());
                // caseSensitive=true, like every pattern in TodoPatterns.defaults(): a quick-added \bREVIEW\b
                // matching "review" in ordinary prose is not what the built-ins do, and a case-insensitive
                // \bDONE\b would break the panel's exact-case done detection.
                list.add(new TodoPattern(name.strip(), regex.strip(), TodoPatterns.DEFAULT_COLOR, true, true));
                s.setTodoPatterns(list);
                host.requestSave();
                applyHighlight();
                host.syncSettingsWindow();
                host.setStatus(tr("status.todo.patternAdded", name.strip()));
            });
        });
    }

    void shutdown() {
        service.shutdown();
    }
}
