package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import com.editora.editor.EditorBuffer;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * After an agent that writes the disk itself (the Claude Code CLI) changed a file, its open buffer is reloaded at once
 * when it has no unsaved text, and left alone when it has some.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@Tag("fx")
class AgentReloadUnmodifiedFxTest {

    private FxWindowFixture fx;
    private Path root;

    @BeforeAll
    void setUp() throws Exception {
        FxTestSupport.bootToolkit();
        fx = FxWindowFixture.create();
        root = Files.createDirectories(fx.configDir.resolve("work")).toRealPath();
    }

    @AfterAll
    void tearDown() throws Exception {
        if (fx != null) {
            fx.dispose();
        }
    }

    private EditorBuffer open(Path file) throws Exception {
        FxTestSupport.runOnFx(() -> fx.controller.fileWorkflows.openPath(file));
        Await.until(
                () -> {
                    try {
                        return FxTestSupport.callOnFx(() -> {
                            EditorBuffer b = fx.controller.activeBuffer();
                            return b != null && file.equals(b.getPath());
                        });
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                },
                file.getFileName() + " open",
                Duration.ofSeconds(20));
        return FxTestSupport.callOnFx(fx.controller::activeBuffer);
    }

    private String text(EditorBuffer b) throws Exception {
        return FxTestSupport.callOnFx(b::getVisibleContent);
    }

    @Test
    void aCleanBufferTakesTheAgentsChangeAndAnUnsavedOneIsLeftAlone() throws Exception {
        Path clean = Files.writeString(root.resolve("clean.txt"), "hello world\n");
        EditorBuffer cleanBuffer = open(clean);
        Files.writeString(clean, "goodbye world\n");
        FxTestSupport.runOnFx(() -> new AgentOpsHost(fx.controller).reloadUnmodified(clean));
        Await.until(
                () -> {
                    try {
                        return text(cleanBuffer).equals("goodbye world\n");
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                },
                "the clean buffer reloaded",
                Duration.ofSeconds(20));
        assertFalse(FxTestSupport.callOnFx(cleanBuffer::isDirty), "and is still clean");

        Path unsaved = Files.writeString(root.resolve("unsaved.txt"), "mine\n");
        EditorBuffer unsavedBuffer = open(unsaved);
        FxTestSupport.runOnFx(unsavedBuffer::markUnsaved);
        Files.writeString(unsaved, "theirs\n");
        FxTestSupport.runOnFx(() -> new AgentOpsHost(fx.controller).reloadUnmodified(unsaved));
        FxTestSupport.drainFx(); // an unsaved buffer is turned away before any read is started
        assertEquals("mine\n", text(unsavedBuffer), "unsaved text is never replaced");

        FxTestSupport.runOnFx(() -> new AgentOpsHost(fx.controller).reloadUnmodified(root.resolve("not-open.txt")));
    }
}
