package com.editora.dap;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import com.editora.i18n.Messages;
import com.editora.lsp.LspManager;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * debugpy's {@code startDebugging} for a subprocess is answered by what became of its session (LSP/DAP review
 * 2026-12-06, D15): success once the session is made, the reason when it is not. It used to be answered success at once,
 * before the window had looked, even when the parent session had ended or the subprocess could not be attached to.
 */
@Tag("fx")
class PythonChildSessionAnswerFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        Messages.init("en");
        FxToolkit.registerPrimaryStage();
    }

    private LspManager lsp;
    private DapManager parent;
    private DapManager child;
    private FakeDebugAdapter adapter;

    @BeforeEach
    void setUp() throws Exception {
        lsp = new LspManager((f, d) -> {}, (t, m) -> {});
        parent = new DapManager(lsp);
        child = new DapManager(lsp);
        adapter = new FakeDebugAdapter(false);
        // The window: each subprocess's session is started in a manager of its own.
        parent.setListener(new DapManager.Listener() {
            @Override
            public void onState(DapManager.State state) {}

            @Override
            public void onStopped(int threadId, String reason, List<DapModels.StackFrameInfo> frames) {}

            @Override
            public void onOutput(String text, String category) {}

            @Override
            public void onError(@Nullable String message) {}

            @Override
            public void onChildSession(Map<String, Object> configuration, CompletableFuture<Void> started) {
                child.startPythonChild(null, configuration, started);
            }
        });
    }

    @AfterEach
    void tearDown() throws Exception {
        parent.shutdown();
        child.shutdown();
        adapter.close();
    }

    /** The parent's {@code startDebugging} handler for a session that is current (published) as {@code client}. */
    private Function<Map<String, Object>, CompletableFuture<Void>> currentSession(DapClient client) {
        long epoch = parent.beginSession();
        assertTrue(parent.publishClient(epoch, client));
        return parent.pythonSessions.childSessions(epoch, client);
    }

    private static Map<String, Object> subprocessAt(int port) {
        return Map.of(
                "name", "Subprocess 4242",
                "request", "attach",
                "connect", Map.of("host", "127.0.0.1", "port", port));
    }

    private static void assertRefused(CompletableFuture<Void> answer, String why) {
        ExecutionException e = assertThrows(ExecutionException.class, () -> answer.get(10, TimeUnit.SECONDS), why);
        assertFalse(e.getCause().getMessage().isBlank(), "the refusal says why");
    }

    @Test
    void aSubprocessWhoseSessionIsMadeIsAnsweredSuccess() throws Exception {
        DapClient client = new DapClient(parent.sessionHost(0));
        try {
            currentSession(client).apply(subprocessAt(adapter.port())).get(10, TimeUnit.SECONDS);
            adapter.awaitSession().awaitRequest("attach");
        } finally {
            client.dispose();
        }
    }

    @Test
    void aSubprocessThatCannotBeAttachedToIsRefused() {
        DapClient client = new DapClient(parent.sessionHost(0));
        try {
            Map<String, Object> noPort = Map.of("name", "Subprocess 4242", "request", "attach");
            assertRefused(currentSession(client).apply(noPort), "no port: no session will attach");
        } finally {
            client.dispose();
        }
    }

    @Test
    void aSubprocessOfASessionThatEndedIsRefused() {
        DapClient client = new DapClient(parent.sessionHost(0));
        try {
            var handler = currentSession(client);
            parent.beginSession(); // the next session began: this one is no longer current
            assertRefused(handler.apply(subprocessAt(adapter.port())), "the session it belongs to has ended");
            assertTrue(adapter.sessionCount() == 0, "nothing attached to the subprocess");
        } finally {
            client.dispose();
        }
    }
}
