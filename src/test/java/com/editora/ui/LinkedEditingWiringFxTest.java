package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import javafx.event.Event;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.config.Settings;
import com.editora.editor.EditorBuffer;
import com.editora.lsp.FakeLanguageServer;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspServerRegistry;
import com.editora.lsp.LspTestHooks;
import org.eclipse.lsp4j.LinkedEditingRanges;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.ServerCapabilities;
import org.fxmisc.richtext.CodeArea;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Linked editing through the real wiring: {@link LspCoordinator} hands a TSX buffer the requester, a caret resting in
 * a tag name reaches the language server as {@code textDocument/linkedEditingRange} (after the document's pending
 * change), and its answer links the tag names as the user types.
 */
@Tag("fx")
@org.junit.jupiter.api.extension.ExtendWith(OffFxInPlace.class) // the root lookup is off FX in the app
class LinkedEditingWiringFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @TempDir
    Path root;

    private LspManager manager;

    private static final class FakeHost extends CoordinatorHostStub {
        final Settings settings = new Settings();
        final List<EditorBuffer> buffers = new ArrayList<>();
        EditorBuffer active;

        @Override
        public Settings settings() {
            return settings;
        }

        @Override
        public void forEachBuffer(Consumer<EditorBuffer> action) {
            new ArrayList<>(buffers).forEach(action);
        }

        @Override
        public EditorBuffer activeBuffer() {
            return active;
        }
    }

    @AfterEach
    void tearDown() throws Exception {
        if (manager != null) {
            FxTestSupport.runOnFx(manager::close);
        }
    }

    private static Range range(int line, int from, int to) {
        return new Range(new Position(line, from), new Position(line, to));
    }

    @Test
    void aRestingCaretAsksTheServerAndTypingFollowsItsRanges() throws Exception {
        String text = "export const A = () => <div className=\"a\">x</div>;\n";
        ServerCapabilities caps = LspTestHooks.caps();
        caps.setLinkedEditingRangeProvider(true);
        manager = new LspManager((f, d) -> {}, (t, m) -> {});
        List<FakeLanguageServer> fakes = LspTestHooks.useFakeSessions(manager, caps);
        String serverId = LspServerRegistry.serverIdFor("typescriptreact");
        manager.configure(true, Map.of(serverId, "fake-ts"));
        FakeHost host = new FakeHost();
        host.settings.setAutoRenameTag(true);
        Files.writeString(root.resolve("package.json"), "{}");
        Path file = root.resolve("App.tsx");
        Files.writeString(file, text);

        EditorBuffer b = FxTestSupport.callOnFx(() -> {
            LspCoordinator coordinator = new LspCoordinator(host, manager, new LspOpsStub());
            coordinator.setServerAvailableForTest(serverId, true);
            EditorBuffer buffer = new EditorBuffer();
            buffer.setPath(file);
            buffer.setContent(text);
            buffer.setAutoRenameTag(true);
            buffer.getNode();
            host.buffers.add(buffer);
            host.active = buffer;
            coordinator.wireBuffer(buffer);
            return buffer;
        });
        FxTestSupport.awaitFxCondition(() -> !fakes.isEmpty() && manager.supportsLinkedEditing(file), "the server");
        FakeLanguageServer fake = fakes.getFirst();
        fake.linkedEditingResponse =
                new LinkedEditingRanges(List.of(range(0, 24, 27), range(0, 45, 48)), "[a-zA-Z0-9:\\-\\._$]*");

        FxTestSupport.runOnFx(() -> {
            CodeArea area = FxTestSupport.field(b, "area");
            area.requestFocus();
            area.moveTo(27); // <div|
        });
        FxTestSupport.awaitFxCondition(() -> !fake.linkedEditingRanges.isEmpty(), "the linkedEditingRange request");
        assertEquals(new Position(0, 27), fake.linkedEditingRanges.getFirst().getPosition());
        assertTrue(
                fake.linkedEditingRanges.getFirst().getTextDocument().getUri().endsWith("App.tsx"),
                fake.linkedEditingRanges.getFirst().getTextDocument().getUri());
        FxTestSupport.drainFx(); // the answer lands on the FX thread

        FxTestSupport.runOnFx(() -> {
            CodeArea area = FxTestSupport.field(b, "area");
            for (String ch : new String[] {"x", "y"}) {
                Event.fireEvent(
                        area, new KeyEvent(KeyEvent.KEY_TYPED, ch, ch, KeyCode.UNDEFINED, false, false, false, false));
            }
        });
        assertEquals(
                "export const A = () => <divxy className=\"a\">x</divxy>;\n", FxTestSupport.callOnFx(b::getContent));
    }
}
