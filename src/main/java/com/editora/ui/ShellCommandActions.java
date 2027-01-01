package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

import com.editora.base.Os;
import com.editora.editops.Indenter;
import com.editora.editor.EditorBuffer;
import com.editora.externaltool.ExternalToolService;
import com.editora.externaltool.ShellLine;
import com.editora.externaltool.ToolInvocation;
import com.editora.process.ExecTargets;
import com.editora.process.ProcessRunner;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * A one-off shell command on the document's text (Emacs' {@code M-|} and {@code M-!}, Vim's {@code !}): filter the
 * selections through it, insert what it prints, or only show that. It runs where the file is, like an external tool,
 * and its output is held to the same rules: nothing is applied from a command that failed, printed nothing, printed
 * more than is kept, or finished after the text had changed.
 */
final class ShellCommandActions {

    /** More selections than this are not filtered: each one is a process of its own. */
    static final int MAX_SELECTIONS = 200;

    /** What the commands need of the External Tools feature. */
    interface Ops {
        boolean enabled();

        /** Asks before an encrypted file's text leaves Editora; false: it must not. */
        boolean mayLeave(EditorBuffer buffer);

        @Nullable
        Path folder();

        void console(String command, ProcessRunner.Result result, String note);
    }

    private final CoordinatorHost host;
    private final Ops ops;
    private final Supplier<ExternalToolService> service;
    /** The command typed last, offered again. */
    private String last = "";

    ShellCommandActions(CoordinatorHost host, Ops ops, Supplier<ExternalToolService> service) {
        this.host = host;
        this.ops = ops;
        this.service = service;
    }

    /** What a command was started on: its output goes back to these places, and only if the text is unchanged. */
    private record Launch(EditorBuffer buffer, long version, List<int[]> ranges) {
        static Launch of(EditorBuffer buffer) {
            List<int[]> ranges = new ArrayList<>();
            for (int[] c : buffer.caretSelections()) {
                ranges.add(new int[] {Math.min(c[0], c[1]), Math.max(c[0], c[1])});
            }
            ranges.sort(Comparator.comparingInt(r -> r[0]));
            return new Launch(buffer, buffer.docVersion(), ranges);
        }
    }

    /** Replaces every selection, or the whole file when nothing is selected, with what the command makes of it. */
    void filter() {
        EditorBuffer b = editable();
        if (b != null) {
            ask(b, "command.shell.filter", command -> runFilter(b, command));
        }
    }

    /** Puts what the command prints at every caret, in place of a selection there. */
    void insertOutput() {
        EditorBuffer b = editable();
        if (b != null) {
            ask(b, "command.shell.insertOutput", command -> runInsert(b, command));
        }
    }

    /** Gives the command the selection (or the whole file) and shows what it prints; the file is left alone. */
    void sendSelection() {
        EditorBuffer b = host.activeBuffer();
        if (b != null && ops.enabled()) {
            ask(b, "command.shell.sendSelection", command -> {
                if (ops.mayLeave(b)) {
                    String selected = b.getFocusedArea().getSelectedText();
                    run(command, selected.isEmpty() ? b.getContent() : selected, result -> {
                        ops.console(command, result, "");
                        host.setStatus(
                                result.ok()
                                        ? tr("status.externalTool.done", command)
                                        : tr("status.externalTool.failed", command, result.message()));
                    });
                }
            });
        }
    }

    private @Nullable EditorBuffer editable() {
        EditorBuffer b = host.activeBuffer();
        if (b == null || !ops.enabled()) {
            return null;
        }
        if (!b.isEditable()) {
            host.setStatus(tr("status.externalTool.notEditable"));
            return null;
        }
        return b;
    }

    private void ask(EditorBuffer b, String titleKey, Consumer<String> run) {
        host.promptText(tr(titleKey).replace("…", ""), tr("dialog.shellCommand.label"), last, typed -> {
            String command = typed.strip();
            if (!command.isEmpty() && !b.isDisposed()) {
                last = command;
                run.accept(command);
            }
        });
    }

    private void runFilter(EditorBuffer b, String command) {
        if (!ops.mayLeave(b)) {
            return;
        }
        Launch launch = Launch.of(b);
        List<int[]> selected = launch.ranges().stream().filter(r -> r[1] > r[0]).toList();
        if (selected.size() > MAX_SELECTIONS) {
            host.setStatus(tr("status.shellCommand.tooMany", MAX_SELECTIONS));
            return;
        }
        if (selected.isEmpty()) {
            String whole = b.getContent();
            run(command, whole, result -> {
                if (usable(command, result, launch, result.out().isEmpty()) && NoUndoGuard.allow(b, command)) {
                    b.replaceWholeDocumentLater(ShellLine.replacement(whole, result.out()), applied -> {});
                    host.setStatus(tr("status.externalTool.done", command));
                }
            });
            return;
        }
        List<String> inputs = selected.stream()
                .map(r -> b.getFocusedArea().getText(r[0], r[1]))
                .toList();
        next(command, inputs, new ArrayList<>(), launch, outputs -> {
            Map<Integer, String> byStart = new HashMap<>();
            for (int i = 0; i < outputs.size(); i++) {
                byStart.put(selected.get(i)[0], outputs.get(i));
            }
            apply(command, launch, (start, end) -> end > start ? byStart.get(start) : null);
        });
    }

    /** Runs the command on the selections one after the other; the first that fails ends it, with nothing changed. */
    private void next(
            String command, List<String> inputs, List<String> outputs, Launch launch, Consumer<List<String>> done) {
        String input = inputs.get(outputs.size());
        run(command, input, result -> {
            boolean lastOne = outputs.size() == inputs.size() - 1;
            boolean nothing =
                    lastOne && result.out().isEmpty() && outputs.stream().allMatch(String::isEmpty);
            if (!usable(command, result, launch, nothing)) {
                return;
            }
            outputs.add(ShellLine.replacement(input, result.out()));
            if (lastOne) {
                done.accept(outputs);
            } else {
                next(command, inputs, outputs, launch, done);
            }
        });
    }

    private void runInsert(EditorBuffer b, String command) {
        Launch launch = Launch.of(b);
        run(command, "", result -> {
            if (usable(command, result, launch, result.out().isEmpty())) {
                String text = ShellLine.replacement("", result.out());
                apply(command, launch, (start, end) -> text);
            }
        });
    }

    /** The text for the range {@code [start, end)}; null leaves it. */
    private interface Output {
        @Nullable
        String at(int start, int end);
    }

    private void apply(String command, Launch launch, Output output) {
        EditorBuffer b = launch.buffer();
        if (!NoUndoGuard.allow(b, command)) {
            return; // no undo here and no safety copy could be taken: the guard said why
        }
        // The text is as it was, but the carets may have moved while the command ran: back to where it was started.
        int[] first = launch.ranges().get(0);
        if (launch.ranges().size() == 1) {
            b.collapseCarets();
            b.getFocusedArea().selectRange(first[0], first[1]);
        } else {
            b.placeOccurrenceCarets(launch.ranges(), first[0]);
        }
        b.atEachCaret((text, s, e) -> {
            String out = output.at(s, e);
            return out == null
                    ? new Indenter.TabEdit(s, s, "", s, e)
                    : new Indenter.TabEdit(s, e, out, e > s ? s : s + out.length(), s + out.length());
        });
        host.setStatus(tr("status.externalTool.done", command));
    }

    /** Whether a finished command's output may go into the text; says why, and shows what it printed, when not. */
    private boolean usable(String command, ProcessRunner.Result result, Launch launch, boolean nothing) {
        EditorBuffer b = launch.buffer();
        if (b.isDisposed()) {
            return false;
        }
        String problem = null;
        if (!result.ok()) {
            problem = tr("status.externalTool.failed", command, result.message());
        } else if (ExternalToolCoordinator.outputIncomplete(result)) {
            problem = tr("status.externalTool.outputTruncated", command);
        } else if (b.docVersion() != launch.version()) {
            problem = tr("status.externalTool.bufferChanged", command);
        }
        if (problem != null) {
            ops.console(command, result, problem);
            host.setStatus(problem);
            return false;
        }
        if (!b.isEditable()) {
            host.setStatus(tr("status.externalTool.notEditable"));
            return false;
        }
        if (nothing) {
            host.setStatus(tr("status.externalTool.noOutput", command));
            return false;
        }
        return true;
    }

    private void run(String command, String input, Consumer<ProcessRunner.Result> then) {
        Path folder = ops.folder();
        if (!RemoteExec.runsFor(folder)) {
            host.setStatus(tr("status.externalTool.hostCannotRun", command));
            return;
        }
        boolean local = ExecTargets.forPath(folder).isLocal();
        host.setStatus(tr("status.externalTool.running", command));
        List<String> argv = ShellLine.argv(command, local, Os.isWindows());
        service.get().run(new ToolInvocation(argv, folder, input, command), ExternalToolService.DEFAULT_TIMEOUT, then);
    }
}
