package com.editora.editor.markdown;

import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

/**
 * A lint asked after the service shut down (its window closed) is dropped, not thrown: a markdownlint config look that
 * answered after its window closed asked for one on the FX thread and threw RejectedExecutionException there
 * (MainControllerWindowFxTest on macOS CI).
 */
class MarkdownLintServiceShutdownTest {

    @Test
    void aLintAskedAfterShutdownIsDropped() {
        MarkdownLintService service = new MarkdownLintService();
        service.shutdown();
        assertDoesNotThrow(() -> service.validate(this, "# Title\n", Set.of(), diagnostics -> {}));
    }
}
