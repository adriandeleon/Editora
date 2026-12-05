package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;

import com.editora.editor.EditorBuffer;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Editora Agent's language-server lookups open files in background tabs: the user's active tab never changes,
 * the tabs close when the turn ends, and a file outside the project is never opened.
 */
@Tag("fx")
class AgentBackgroundTabsFxTest {

    private FxWindowFixture fx;
    private Path root;

    @BeforeEach
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        fx = FxWindowFixture.create();
        root = fx.useProject().toRealPath();
    }

    @AfterEach
    void tearDown() throws Exception {
        if (fx != null) {
            fx.dispose();
        }
    }

    private static <T> T onFx(Callable<T> c) throws Exception {
        return FxTestSupport.callOnFx(c);
    }

    private EditorBuffer active() throws Exception {
        return onFx(() -> (EditorBuffer) FxTestSupport.call(fx.controller, "activeBuffer", new Class<?>[] {}));
    }

    private int tabs() throws Exception {
        return onFx(() -> fx.controller.editorArea.tabs().size());
    }

    private EditorBuffer openShown(Path file) throws Exception {
        FxTestSupport.runOnFx(() -> fx.controller.openAndNavigate(file, 0));
        Await.until(
                () -> {
                    try {
                        EditorBuffer b = active();
                        return b != null && file.equals(b.getPath()) && !b.isLoading();
                    } catch (Exception e) {
                        return false;
                    }
                },
                "the user's file opened");
        return active();
    }

    @Test
    void aLookupOpensABackgroundTabThatClosesWhenTheTurnEnds() throws Exception {
        Path mine = Files.writeString(root.resolve("Mine.java"), "class Mine {}\n");
        Path other = Files.writeString(root.resolve("Other.java"), "class Other {}\n");
        EditorBuffer user = openShown(mine);
        int before = tabs();

        assertNull(fx.controller.mcpBridge.openForLanguageServer(other.toString()));

        assertEquals(before + 1, tabs(), "a tab for the lookup");
        assertEquals(user, active(), "the user's active tab is unchanged");
        assertNotNull(onFx(() -> fx.controller.mcpBridge.openBufferForPath(other.toString())));

        fx.controller.mcpBridge.releaseLanguageServerFiles();
        assertEquals(before, tabs(), "closed when the turn ends");
        assertEquals(user, active());
    }

    @Test
    void aFileTheUserAlreadyHasOpenIsLeftOpen() throws Exception {
        Path mine = Files.writeString(root.resolve("Mine.java"), "class Mine {}\n");
        openShown(mine);
        int before = tabs();
        assertNull(fx.controller.mcpBridge.openForLanguageServer(mine.toString()));
        fx.controller.mcpBridge.releaseLanguageServerFiles();
        assertEquals(before, tabs(), "the user's own tab is not the agent's to close");
    }

    @Test
    void aFileOutsideTheProjectIsRefused(@org.junit.jupiter.api.io.TempDir Path elsewhere) throws Exception {
        Path outside = Files.writeString(elsewhere.resolve("Secret.java"), "class Secret {}\n");
        int before = tabs();
        String refusal = fx.controller.mcpBridge.openForLanguageServer(outside.toString());
        assertNotNull(refusal);
        assertEquals(before, tabs());
        assertTrue(!refusal.isBlank());
    }
}
