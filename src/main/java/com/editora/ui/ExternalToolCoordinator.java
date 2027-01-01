package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;

import com.editora.command.Command;
import com.editora.command.CommandRegistry;
import com.editora.editops.LineEndings;
import com.editora.editor.EditorBuffer;
import com.editora.editor.MenuChords;
import com.editora.externaltool.ExternalTool;
import com.editora.externaltool.ExternalToolService;
import com.editora.externaltool.ToolContext;
import com.editora.externaltool.ToolInvocation;
import com.editora.process.ExecTarget;
import com.editora.process.ExecTargets;
import com.editora.process.ProcessRunner;
import com.editora.run.StackTraceLinks;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The External Tools feature (user-defined CLI commands run on the active file/buffer), extracted from
 * {@link MainController} via the {@link CoordinatorHost} pattern. Owns the {@link ExternalToolService} +
 * the console {@link ExternalToolPanel} + the run/output logic + the {@code externalTool.*} commands; the
 * {@link ToolWindow} itself stays in {@code MainController} (built with {@link #panel()} as content), like
 * the other coordinators. Reaches the window through the shared host plus a small {@link Ops} extension.
 */
final class ExternalToolCoordinator {

    /** Window hooks beyond {@link CoordinatorHost} that this feature needs. */
    interface Ops {
        /** The active window's project root, or {@code null} when no project is open. */
        @Nullable
        Path projectRoot();

        /** Opens (and focuses) the External Tools console tool window. */
        void openConsole();

        /** Handles a clicked file path in the console output (jump to it). */
        void onOutputLink(StackTraceLinks.Link link);
    }

    private final CoordinatorHost host;
    private final Ops ops;
    private final ExternalToolService service = new ExternalToolService();
    /** The console panel, built on its first use (normally the tool window's first open). */
    private @Nullable ExternalToolPanel panel;
    /** The console font to apply when the panel is built (set by every settings apply, panel or not). */
    private @Nullable String outputFontFamily;

    private int outputFontSize;
    private @Nullable CommandRegistry registry;
    /** The last external tool run, for {@code externalTool.rerunLast}: its name, re-resolved on rerun, so a
     *  deleted/edited tool can't be re-run stale. */
    private @Nullable String lastToolName;

    /** One-off shell commands on the selection: they share this feature's runner, console and rules. */
    private final ShellCommandActions shell;

    ExternalToolCoordinator(CoordinatorHost host, Ops ops) {
        this.host = host;
        this.ops = ops;
        this.shell = new ShellCommandActions(host, new ShellOps(), () -> service);
    }

    private final class ShellOps implements ShellCommandActions.Ops {
        @Override
        public boolean enabled() {
            return isEnabled();
        }

        @Override
        public boolean mayLeave(EditorBuffer buffer) {
            return plaintextOut.test(buffer);
        }

        @Override
        public @Nullable Path folder() {
            return defaultDir();
        }

        @Override
        public void console(String command, ProcessRunner.Result r, String note) {
            ops.openConsole();
            panel().show(command, "$ " + command, r.out(), note.isEmpty() ? r.err() : note + "\n" + r.err(), r.exit());
        }
    }

    /** The console panel — used as the External Tools tool window's content (owned by {@code MainController}). */
    ExternalToolPanel panel() {
        if (panel == null) {
            panel = new ExternalToolPanel();
            panel.setOnLink(ops::onOutputLink); // double-clicked path in output → jump
            if (outputFontFamily != null) {
                panel.setOutputFont(outputFontFamily, outputFontSize);
            }
        }
        return panel;
    }

    /** Matches the console font to the editor font; remembered for a panel not built yet. */
    void setOutputFont(String family, int size) {
        outputFontFamily = family;
        outputFontSize = size;
        if (panel != null) {
            panel.setOutputFont(family, size);
        }
    }

    /** External Tools are disabled in Simple UI mode (mirrors the other heavy features). */
    boolean isEnabled() {
        return !host.simpleModeActive();
    }

    /** Registers the static + per-tool dynamic commands; call once from {@code MainController.registerCommands}. */
    void registerCommands(CommandRegistry registry) {
        this.registry = registry;
        registry.register(Command.of("externalTool.run", this::runPicker));
        registry.register(Command.of("externalTool.clearOutput", () -> panel().clearConsole()));
        registry.register(Command.of("externalTool.rerunLast", this::rerunLast));
        registry.register(Command.of("shell.filter", shell::filter));
        registry.register(Command.of("shell.insertOutput", shell::insertOutput));
        registry.register(Command.of("shell.sendSelection", shell::sendSelection));
        registerToolCommands(registry);
    }

    /** Registers one {@code externalTool.run.<slug>} command per enabled tool (palette- and key-bindable). */
    private void registerToolCommands(CommandRegistry registry) {
        for (ExternalTool t : enabledTools()) {
            ExternalTool tool = t;
            registry.register(Command.of(ExternalTool.commandIdFor(t.getName()), t.getName(), () -> run(tool)));
        }
    }

    /** Drops stale {@code externalTool.run.*} commands and re-registers the current set (this window). */
    void refreshCommands() {
        CommandRegistry registry = this.registry;
        if (registry == null) {
            return;
        }
        List<String> stale = new ArrayList<>();
        for (Command c : registry.all()) {
            if (c.id().startsWith("externalTool.run.")) {
                stale.add(c.id());
            }
        }
        stale.forEach(registry::remove);
        registerToolCommands(registry);
    }

    /** Right-click "External Tools" submenu for the editor context menu: one item per enabled tool, each
     *  running it on the active buffer. Empty when the feature is off (Simple UI) or no tool is enabled —
     *  so the menu shows nothing (mirrors the plugin contributor). */
    List<MenuItem> editorMenuItems() {
        if (!isEnabled()) {
            return List.of();
        }
        List<ExternalTool> tools = enabledTools();
        if (tools.isEmpty()) {
            return List.of();
        }
        Menu submenu = new Menu(tr("editmenu.externalTools"));
        submenu.setGraphic(Icons.tools());
        for (ExternalTool t : tools) {
            ExternalTool tool = t;
            // The tool's own command runs it too, so a chord the user gave that command shows here.
            MenuItem item = MenuChords.tag(new MenuItem(t.getName()), ExternalTool.commandIdFor(t.getName()));
            item.setOnAction(e -> run(tool));
            submenu.getItems().add(item);
        }
        return List.of(submenu);
    }

    private List<ExternalTool> enabledTools() {
        List<ExternalTool> out = new ArrayList<>();
        for (ExternalTool t : host.settings().getExternalTools()) {
            if (t.isEnabled() && !t.getName().isBlank()) {
                out.add(t);
            }
        }
        return out;
    }

    private void runPicker() {
        if (!isEnabled()) {
            return;
        }
        if (enabledTools().isEmpty()) {
            host.setStatus(tr("status.externalTool.none"));
            return;
        }
        QuickOpen<ExternalTool> picker = new QuickOpen<>(
                tr("command.externalTool.run"),
                tr("palette.externalTool.runPrompt"),
                () -> new ArrayList<>(enabledTools()),
                ExternalTool::getName,
                t -> tr("externalTool.output." + t.getOutput().name()),
                this::run);
        picker.setOverlayHost(host.overlayHost());
        picker.show(host.window());
    }

    private void rerunLast() {
        // Re-resolve by name against the live list: holding the ExternalTool instance meant rerun happily ran
        // a tool the user had since deleted or disabled, and — because the Settings page persists fresh
        // copies — an edited tool re-ran with its pre-edit command.
        ExternalTool tool = lastToolName == null ? null : findEnabled(lastToolName);
        if (tool == null) {
            host.setStatus(tr("status.externalTool.noLast"));
            return;
        }
        run(tool);
    }

    /** The enabled tool with this name, or null (deleted, disabled, or renamed since it was last run). */
    private @Nullable ExternalTool findEnabled(String name) {
        for (ExternalTool t : enabledTools()) {
            if (t.getName() != null && t.getName().equals(name)) {
                return t;
            }
        }
        return null;
    }

    /** Asked before a tool runs on the active buffer — an encrypted file's text goes to it unencrypted. */
    volatile Predicate<EditorBuffer> plaintextOut = buffer -> true;

    /** Runs an external tool against the active buffer; applies its output per the tool's {@code OutputTarget}. */
    private void run(ExternalTool tool) {
        if (!isEnabled() || tool == null || !tool.isEnabled()) {
            return;
        }
        if (!plaintextOut.test(host.activeBuffer())) {
            return;
        }
        // A tool runs where the file is: on its host for a remote file (ProcessRunner starts it on the working
        // folder's ExecTarget), with that host's paths in its macros. Where nothing may run (running commands
        // on remote hosts is off, the host was not allowed, or the connection is gone) it says so and stops.
        EditorBuffer active = host.activeBuffer();
        Path dir = defaultDir();
        if (!RemoteExec.runsFor(dir)) {
            host.setStatus(tr("status.externalTool.hostCannotRun", tool.getName()));
            return;
        }
        ExecTarget target = ExecTargets.forPath(dir);
        ToolInvocation inv = ToolInvocation.of(tool, buildContext(target), dir, target::toPath);
        if (inv.isEmpty()) {
            host.setStatus(tr("status.externalTool.noCommand", tool.getName()));
            return;
        }
        lastToolName = tool.getName();
        host.setStatus(tr("status.externalTool.running", tool.getName()));
        // Capture the buffer the tool ran ON, plus its docVersion. applyResult used to write stdout into
        // whatever tab happened to be active when the subprocess finished — switch tabs during a 600 ms
        // `black -` run and REPLACE_BUFFER overwrote the whole of an unrelated file.
        Launch launch = Launch.of(active);
        if (tool.getOutput() == ExternalTool.OutputTarget.CONSOLE) {
            ops.openConsole(); // now, not on completion: a slow tool's console shows it running
        }
        panel().started(tool.getName());
        service.run(inv, ExternalToolService.DEFAULT_TIMEOUT, r -> {
            panel().ended(); // the service always calls back, an Error included, so the spinner always stops
            applyResult(tool, inv, r, launch);
        });
    }

    /**
     * What a tool was started on: the buffer, its {@code docVersion}, and the selection its {@code $SELECTION}
     * / stdin was taken from. A "replace selection" result goes back into <em>that</em> range. The version
     * check only says the text is unchanged — selecting something else while a slow filter runs does not bump
     * it, and replacing the live selection then overwrote the newly selected text with the transform of the
     * old one.
     */
    record Launch(@Nullable EditorBuffer target, long version, int selectionStart, int selectionEnd) {
        static Launch of(@Nullable EditorBuffer target) {
            if (target == null) {
                return new Launch(null, -1, 0, 0);
            }
            var selection = target.getArea().getSelection();
            return new Launch(target, target.docVersion(), selection.getStart(), selection.getEnd());
        }
    }

    /**
     * Captures the macro/stdin context from the active buffer (file fields empty for an unsaved buffer), with its
     * paths as {@code target}, the machine the tool runs on, sees them: a remote file's are paths on its host.
     */
    private ToolContext buildContext(ExecTarget target) {
        EditorBuffer b = host.activeBuffer();
        Path projectRoot = ops.projectRoot();
        // The project's folder only when the tool runs on the same machine as the project: a remote file opened
        // beside a local project gets its own folder for $ProjectFileDir$.
        String proj =
                projectRoot != null && ExecTargets.forPath(projectRoot).id().equals(target.id())
                        ? onTarget(target, projectRoot)
                        : "";
        if (b == null) {
            return new ToolContext("", "", "", "", "", 1, 1, proj, "");
        }
        Path path = b.getPath();
        String filePath = "";
        String fileDir = "";
        String fileName = "";
        String baseName = "";
        if (path != null) {
            filePath = onTarget(target, path);
            Path parent = path.toAbsolutePath().getParent();
            fileDir = parent == null ? "" : onTarget(target, parent);
            Path name = path.getFileName();
            fileName = name == null ? "" : name.toString();
            int dot = fileName.lastIndexOf('.');
            baseName = dot > 0 ? fileName.substring(0, dot) : fileName;
        }
        var area = b.getArea();
        String projectFileDir = !proj.isEmpty() ? proj : fileDir;
        return new ToolContext(
                filePath,
                fileDir,
                fileName,
                baseName,
                area.getSelectedText(),
                area.getCurrentParagraph() + 1,
                area.getCaretColumn() + 1,
                projectFileDir,
                b.getContent());
    }

    /** {@code path} as {@code target} names it: the host's path for a remote file, the local one otherwise. */
    private static String onTarget(ExecTarget target, Path path) {
        return target.toTargetPath(path.toAbsolutePath());
    }

    /** Default working dir for a tool with a blank workingDir: the file's parent, else the project root. */
    private @Nullable Path defaultDir() {
        EditorBuffer b = host.activeBuffer();
        if (b != null && b.getPath() != null) {
            Path parent = b.getPath().toAbsolutePath().getParent();
            if (parent != null) {
                return parent;
            }
        }
        return ops.projectRoot();
    }

    /** Applies a finished tool's result on the FX thread (console / replace selection / buffer / insert). */
    private void applyResult(ExternalTool tool, ToolInvocation inv, ProcessRunner.Result r, Launch launch) {
        if (tool.getOutput() == ExternalTool.OutputTarget.CONSOLE) {
            ops.openConsole();
            panel().show(tool.getName(), inv.displayCommand(), r.out(), r.err(), r.exit());
            host.setStatus(
                    r.ok()
                            ? tr("status.externalTool.done", tool.getName())
                            : tr("status.externalTool.failed", tool.getName(), r.message()));
            return;
        }
        // Text-target modes: apply stdout only on success; otherwise surface the error in the console.
        if (!r.ok()) {
            ops.openConsole();
            panel().show(tool.getName(), inv.displayCommand(), r.out(), r.err(), r.exit());
            host.setStatus(tr("status.externalTool.failed", tool.getName(), r.message()));
            return;
        }
        if (outputIncomplete(r)) {
            // ProcessRunner keeps only the first 10 MB of stdout. Applying that would replace the buffer or
            // selection with a silently cut-off prefix of the tool's real output — and the next save would
            // make the loss permanent. Refuse, and put what there is in the console with the reason.
            String message = tr("status.externalTool.outputTruncated", tool.getName());
            ops.openConsole();
            panel().show(tool.getName(), inv.displayCommand(), r.out(), message + "\n" + r.err(), r.exit());
            host.setError(message);
            return;
        }
        if (r.out().isEmpty()) {
            // A successful run with nothing on stdout is not a failure — `sed 's|//.*||'` over a
            // comment-only selection legitimately produces "". Reporting "<tool> failed: " with a blank
            // reason was a lie; still don't apply it, so a silent tool can't blank the buffer.
            host.setStatus(tr("status.externalTool.noOutput", tool.getName()));
            return;
        }
        EditorBuffer b = launch.target();
        if (b == null || !b.isEditable()) {
            host.setStatus(tr("status.externalTool.notEditable"));
            return;
        }
        if (b.docVersion() != launch.version()) {
            // The file changed while the tool ran — its stdout was computed from text that no longer exists,
            // so applying it would silently revert the edits made meanwhile.
            ops.openConsole();
            panel().show(tool.getName(), inv.displayCommand(), r.out(), r.err(), r.exit());
            host.setStatus(tr("status.externalTool.bufferChanged", tool.getName()));
            return;
        }
        if (!NoUndoGuard.allow(b, tool.getName())) {
            return; // no undo here and no safety copy could be taken: the guard said why
        }
        var area = b.getArea();
        switch (tool.getOutput()) {
            // stdin was getContent() (the whole file), so the result replaces the whole file: widen first.
            case REPLACE_BUFFER -> b.replaceWholeDocumentLater(r.out(), applied -> {}); // the span worked out off FX
            // The range selected at launch (the text is unchanged, so its offsets still hold) — not whatever
            // is selected now.
            case REPLACE_SELECTION -> {
                String replacement = LineEndings.toLf(stripOneTrailingNewline(r.out()));
                area.replaceText(launch.selectionStart(), launch.selectionEnd(), replacement);
                area.moveTo(launch.selectionStart() + replacement.length());
            }
            case INSERT_AT_CARET -> area.insertText(area.getCaretPosition(), stripOneTrailingNewline(r.out()));
            default -> {}
        }
        host.setStatus(tr("status.externalTool.done", tool.getName()));
    }

    /**
     * Whether a finished tool's stdout is only part of what it wrote (the capture cap was hit), so it must
     * never be applied to a document. The console target shows it regardless — a console is a view, not text
     * the user is about to save.
     */
    static boolean outputIncomplete(ProcessRunner.Result r) {
        return r.outTruncated();
    }

    /** CLI tools usually append a trailing newline; drop one for selection/caret inserts (not whole-buffer). */
    private static String stripOneTrailingNewline(String s) {
        if (s.endsWith("\r\n")) {
            return s.substring(0, s.length() - 2);
        }
        if (s.endsWith("\n") || s.endsWith("\r")) {
            return s.substring(0, s.length() - 1);
        }
        return s;
    }

    /** Stops the external-tool worker thread (window close). */
    public void shutdown() {
        service.shutdown();
    }
}
