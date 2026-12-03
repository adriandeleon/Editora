package com.editora.ui;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import com.editora.collab.InMemoryLink;
import com.editora.completion.Completion;
import com.editora.completion.CompletionResult;
import com.editora.completion.CompletionSource;
import com.editora.editor.EditorBuffer;
import com.editora.editor.collab.BufferCollab;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An open completion list in a shared buffer stays open while someone else types further down — it used to close on
 * every remote keystroke, as for an undo — and still closes when they type on the caret's own line, where the list's
 * coordinates no longer hold.
 */
@Tag("fx")
class CollabCompletionFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private AsyncTestScope scope;
    private EditorBuffer host;
    private EditorBuffer guest;
    private Stage stage;
    private final List<Consumer<CompletionResult>> pending = new ArrayList<>();

    @BeforeEach
    void setup() throws Exception {
        scope = new AsyncTestScope();
        FxTestSupport.runOnFx(() -> {
            host = new EditorBuffer();
            host.setLanguageOverride("python");
            host.setContent("os\n\nbelow\n");
            host.setLspActive(true);
            host.setLspTriggerChars(Set.of('.'));
            host.setCompletionDocEnabled(false);
            host.setLspCompletionSource(CompletionSource.named(() -> "Pyright", (line, col, kind, trigger, cb) -> {
                pending.add(cb);
                return () -> {};
            }));
            stage = new Stage();
            stage.setScene(new Scene(new StackPane(host.getNode()), 800, 600));
            stage.show();
            guest = new EditorBuffer();
            guest.getNode();
            BufferCollab hostSide = BufferCollab.host(host, "doc", "Host", System::currentTimeMillis);
            InMemoryLink.Pair link = InMemoryLink.pair(Platform::runLater);
            BufferCollab.guest(guest, "doc", "Ana", link.b(), System::currentTimeMillis);
            hostSide.hostEndpoint().join("Ana", link.a());
            host.getArea().moveTo(2); // after "os"
            host.getArea().requestFocus();
        });
        scope.onClose(() -> FxTestSupport.runOnFx(() -> {
            host.dispose();
            guest.dispose();
            stage.close();
        }));
        scope.awaitFx();
        OnFx.until(() -> "os\n\nbelow\n".equals(guest.getArea().getText()), "the guest has the document");
        FxTestSupport.runOnFx(() -> host.typeString("."));
        EventuallyFx.holdsWithin(Duration.ofSeconds(2), () -> !pending.isEmpty());
        FxTestSupport.runOnFx(() -> pending.getLast()
                .accept(new CompletionResult(List.of(Completion.lsp("getcwd", "getcwd", "function")), false)));
        EventuallyFx.holdsWithin(Duration.ofSeconds(2), () -> FxTestSupport.callOnFx(host::completionShowing));
    }

    @AfterEach
    void close() throws Exception {
        scope.close();
    }

    /** Lets the guest's edit reach the host, and the host's list react to it. */
    private void guestTypes(int offset, String text) throws Exception {
        FxTestSupport.runOnFx(() -> guest.getArea().insertText(offset, text));
        String expected = FxTestSupport.callOnFx(() -> guest.getArea().getText());
        OnFx.until(() -> expected.equals(host.getArea().getText()), "the guest's edit reaches the host");
        OnFx.pulses(2);
        scope.awaitFx();
    }

    @Test
    void theListStaysOpenWhileSomeoneTypesFurtherDown() throws Exception {
        guestTypes(FxTestSupport.callOnFx(() -> guest.getArea().getLength()), "more");
        guestTypes(5, "x"); // at the start of "below"
        assertTrue(FxTestSupport.callOnFx(host::completionShowing), "the list is still up");
        assertEquals(1, pending.size(), "and was not asked for again");
        FxTestSupport.runOnFx(() -> host.pressKey("ENTER"));
        scope.awaitFx();
        assertEquals("os.getcwd\n\nxbelow\nmore", FxTestSupport.callOnFx(host::text), "accepting still lands right");
    }

    @Test
    void theListClosesWhenSomeoneTypesOnTheCaretsLine() throws Exception {
        guestTypes(0, "import ");
        assertFalse(FxTestSupport.callOnFx(host::completionShowing));
    }
}
