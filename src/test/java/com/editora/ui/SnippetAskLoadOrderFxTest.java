package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.editora.config.ConfigManager;
import com.editora.snippet.SnippetManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An ask on the FX thread for a language's snippets starts their load on the snippet thread and then answers from
 * what is loaded. Nothing orders the two: a snippet thread with nothing else to do can finish the load before the
 * answer is read. {@code StoresOffFxThreadFxTest} assumed it never did, and passed only on a rerun in CI run
 * 46288468313; it now holds the snippet thread. Both orders are made certain here.
 */
@Tag("fx")
class SnippetAskLoadOrderFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @Test
    void aLoadThatLandsBeforeTheAnswerIsInIt(@TempDir Path dir) throws Exception {
        SnippetManager manager = new SnippetManager(new ConfigManager(dir));
        // A snippet thread that finishes the load before the FX thread goes on: the CI run's order.
        manager.fileWork = work -> {
            Thread t = Thread.ofPlatform().start(work);
            try {
                t.join();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        };
        assertNotNull(
                FxTestSupport.callOnFx(() -> manager.byTabTrigger("python", "def")),
                "the load started by the ask landed first, so the answer has it");
    }

    @Test
    void aHeldSnippetThreadLeavesTheAnswerToWhatIsLoaded(@TempDir Path dir) throws Exception {
        SnippetManager manager = new SnippetManager(new ConfigManager(dir));
        List<Runnable> held = new ArrayList<>();
        manager.fileWork = held::add;
        assertNull(
                FxTestSupport.callOnFx(() -> manager.byTabTrigger("python", "def")),
                "not loaded yet: nothing of python");
        assertTrue(!held.isEmpty(), "and its load was started");
        held.forEach(Runnable::run);
        assertTrue(manager.isLoaded("python"));
        assertNotNull(FxTestSupport.callOnFx(() -> manager.byTabTrigger("python", "def")));
    }
}
