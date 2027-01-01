package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import com.editora.editor.EditorBuffer;
import com.editora.externaltool.ExternalToolService;
import com.editora.process.ProcessRunner;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** One-off shell commands on the selection, run for real. */
@Tag("fx")
@DisabledOnOs(value = OS.WINDOWS, disabledReason = "the commands are POSIX shell lines")
class ShellCommandActionsFxTest {

    private final Host host = new Host();
    private final List<String> console = new ArrayList<>();
    private final List<EditorBuffer> buffers = new ArrayList<>();
    private final ExternalToolService service = new ExternalToolService();
    private boolean mayLeave = true;
    private final ShellCommandActions shell = new ShellCommandActions(
            host,
            new ShellCommandActions.Ops() {
                @Override
                public boolean enabled() {
                    return true;
                }

                @Override
                public boolean mayLeave(EditorBuffer buffer) {
                    return mayLeave;
                }

                @Override
                public Path folder() {
                    return null;
                }

                @Override
                public void console(String command, ProcessRunner.Result result, String note) {
                    console.add(result.out() + note);
                }
            },
            () -> service);

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        service.shutdown();
        FxTestSupport.runOnFx(() -> buffers.forEach(EditorBuffer::dispose));
    }

    private EditorBuffer open(String text) throws Exception {
        EditorBuffer b = FxTestSupport.callOnFx(() -> {
            EditorBuffer created = new EditorBuffer();
            created.setContent(text);
            created.setMultiCaretEnabled(true);
            return created;
        });
        buffers.add(b);
        host.active = b;
        return b;
    }

    private static String text(EditorBuffer b) throws Exception {
        return FxTestSupport.callOnFx(b::getContent);
    }

    /** Types {@code command} at the prompt {@code ask} opens and waits for the status that ends the run. */
    private String run(Runnable ask, String command) throws Exception {
        host.typed.add(command);
        FxTestSupport.runOnFx(ask::run);
        return host.ended(command);
    }

    @Test
    void theSelectionIsReplacedWithWhatTheCommandMakesOfIt() throws Exception {
        EditorBuffer b = open("top\nc\na\nb\nend\n");
        FxTestSupport.runOnFx(() -> b.getArea().selectRange(4, 10));
        assertEquals(tr("status.externalTool.done", "sort"), run(shell::filter, "sort"));
        assertEquals("top\na\nb\nc\nend\n", text(b));
        FxTestSupport.runOnFx(() -> b.getArea().undo());
        assertEquals("top\nc\na\nb\nend\n", text(b), "one undo takes it back");
    }

    @Test
    void everySelectionIsFilteredOnItsOwnAsOneUndoStep() throws Exception {
        EditorBuffer b = open("ab x cd");
        FxTestSupport.runOnFx(() -> b.placeOccurrenceCarets(List.of(new int[] {0, 2}, new int[] {5, 7}), 0));
        run(shell::filter, "tr a-z A-Z");
        assertEquals("AB x CD", text(b));
        FxTestSupport.runOnFx(() -> b.getArea().undo());
        assertEquals("ab x cd", text(b));
    }

    @Test
    void withoutASelectionTheWholeFileIsFiltered() throws Exception {
        EditorBuffer b = open("b\na\n");
        run(shell::filter, "sort");
        FxTestSupport.awaitFxCondition(() -> "a\nb\n".equals(b.getContent()), "the sorted file");
        assertEquals("a\nb\n", text(b));
    }

    @Test
    void aFailedCommandChangesNothingAndShowsItsOutput() throws Exception {
        EditorBuffer b = open("keep");
        FxTestSupport.runOnFx(() -> b.getArea().selectAll());
        run(shell::filter, "echo half; exit 3");
        assertEquals("keep", text(b));
        assertTrue(console.get(0).startsWith("half"), console.toString());
    }

    @Test
    void aFileEditedMeanwhileKeepsItsEdit() throws Exception {
        EditorBuffer b = open("b\na\n");
        host.typed.add("sleep 0.3; sort");
        FxTestSupport.runOnFx(() -> {
            shell.filter();
            b.getArea().appendText("new\n");
        });
        assertEquals(tr("status.externalTool.bufferChanged", "sleep 0.3; sort"), host.ended("sleep 0.3; sort"));
        assertEquals("b\na\nnew\n", text(b));
    }

    @Test
    void outputIsInsertedAtEveryCaret() throws Exception {
        EditorBuffer b = open("a\nb");
        FxTestSupport.runOnFx(() -> b.placeOccurrenceCarets(List.of(new int[] {1, 1}, new int[] {3, 3}), 1));
        run(shell::insertOutput, "echo !");
        assertEquals("a!\nb!", text(b));
    }

    @Test
    void sendingTheSelectionOnlyShowsTheOutput() throws Exception {
        EditorBuffer b = open("one two");
        FxTestSupport.runOnFx(() -> b.getArea().selectRange(0, 3));
        run(shell::sendSelection, "wc -c | tr -d ' '");
        assertEquals("3\n", console.get(0));
        assertEquals("one two", text(b));
    }

    @Test
    void anEncryptedFilesTextDoesNotLeaveWithoutAYes() throws Exception {
        EditorBuffer b = open("secret");
        mayLeave = false;
        host.typed.add("rev");
        FxTestSupport.runOnFx(shell::filter);
        host.typed.add("rev");
        FxTestSupport.runOnFx(shell::sendSelection);
        assertTrue(host.statuses.isEmpty(), "nothing was started");
        assertEquals("secret", text(b));
    }

    private static final class Host extends CoordinatorHostStub {
        final BlockingQueue<String> statuses = new LinkedBlockingQueue<>();
        final Deque<String> typed = new ArrayDeque<>();
        volatile EditorBuffer active;

        @Override
        public EditorBuffer activeBuffer() {
            return active;
        }

        @Override
        public void promptText(String title, String label, String initial, Consumer<String> onAccept) {
            onAccept.accept(typed.remove());
        }

        @Override
        public void setStatus(String message) {
            statuses.add(message);
        }

        String ended(String command) throws InterruptedException {
            String status;
            do {
                status = statuses.poll(20, TimeUnit.SECONDS);
                assertNotNull(status, "the command did not end");
            } while (status.equals(tr("status.externalTool.running", command)));
            return status;
        }
    }
}
