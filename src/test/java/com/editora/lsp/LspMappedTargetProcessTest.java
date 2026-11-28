package com.editora.lsp;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import com.editora.process.ExecTargets;
import com.editora.process.MappedTestTarget;
import com.editora.testkit.Await;
import org.eclipse.lsp4j.DidChangeConfigurationParams;
import org.eclipse.lsp4j.DidChangeTextDocumentParams;
import org.eclipse.lsp4j.DidChangeWatchedFilesParams;
import org.eclipse.lsp4j.DidCloseTextDocumentParams;
import org.eclipse.lsp4j.DidOpenTextDocumentParams;
import org.eclipse.lsp4j.DidSaveTextDocumentParams;
import org.eclipse.lsp4j.InitializeParams;
import org.eclipse.lsp4j.InitializeResult;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.launch.LSPLauncher;
import org.eclipse.lsp4j.services.LanguageServer;
import org.eclipse.lsp4j.services.TextDocumentService;
import org.eclipse.lsp4j.services.WorkspaceService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A language server for a folder of this machine whose tools run elsewhere (a container, WSL): it is started
 * on that target, is not given this machine's process id, and knows the folder and its documents only by the
 * target's names for them.
 */
@DisabledOnOs(OS.WINDOWS) // the stand-in target is a symlink
class LspMappedTargetProcessTest {

    /** Writes what it is told: the root, the client's process id, each opened document. */
    public static final class RecordingServer implements LanguageServer, TextDocumentService, WorkspaceService {

        private final Path log;

        RecordingServer(Path log) {
            this.log = log;
        }

        public static void main(String[] args) throws Exception {
            LSPLauncher.createServerLauncher(new RecordingServer(Path.of(args[0])), System.in, System.out)
                    .startListening()
                    .get();
        }

        private void record(String line) {
            try {
                Files.writeString(log, line + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        @Override
        public CompletableFuture<InitializeResult> initialize(InitializeParams params) {
            record("root " + params.getRootUri());
            record("pid " + params.getProcessId());
            return CompletableFuture.completedFuture(new InitializeResult(new ServerCapabilities()));
        }

        @Override
        public CompletableFuture<Object> shutdown() {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public void exit() {
            Runtime.getRuntime().halt(0);
        }

        @Override
        public void didOpen(DidOpenTextDocumentParams params) {
            record("open " + params.getTextDocument().getUri());
        }

        @Override
        public void didChange(DidChangeTextDocumentParams params) {}

        @Override
        public void didClose(DidCloseTextDocumentParams params) {}

        @Override
        public void didSave(DidSaveTextDocumentParams params) {}

        @Override
        public void didChangeConfiguration(DidChangeConfigurationParams params) {}

        @Override
        public void didChangeWatchedFiles(DidChangeWatchedFilesParams params) {}

        @Override
        public TextDocumentService getTextDocumentService() {
            return this;
        }

        @Override
        public WorkspaceService getWorkspaceService() {
            return this;
        }
    }

    private static List<String> lines(Path log, String prefix) throws Exception {
        // Another process writes the file: nothing in this JVM announces a line.
        List<String> found = new ArrayList<>();
        Await.holdsWithin(
                () -> {
                    try {
                        if (Files.exists(log)) {
                            found.clear();
                            Files.readAllLines(log).stream()
                                    .filter(l -> l.startsWith(prefix))
                                    .forEach(found::add);
                        }
                        return !found.isEmpty();
                    } catch (IOException e) {
                        return false; // half-written: look again
                    }
                },
                Duration.ofSeconds(10));
        return List.copyOf(found);
    }

    @Test
    void aServerForAMappedFolderRunsThereAndSeesItsNamesThere(@TempDir Path dir) throws Exception {
        Path base = dir.toRealPath();
        Path folder = Files.createDirectories(base.resolve("app"));
        Path log = base.resolve("server.log");
        Path alias = base.resolve("mounted");
        ExecTargets.setRemoteEnabled(() -> true);
        MappedTestTarget target = MappedTestTarget.register(folder, alias);
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        var spec = new LspServerRegistry.ServerSpec(
                "test",
                List.of(
                        java,
                        "-cp",
                        System.getProperty("java.class.path"),
                        RecordingServer.class.getName(),
                        log.toString()),
                List.of());
        CountDownLatch ready = new CountDownLatch(1);
        var session = new LanguageServerSession(spec, folder, d -> {}, (type, message) -> {
            if ("ServiceReady".equals(type)) {
                ready.countDown();
            }
        });
        try {
            assertTrue(session.start(), "the test server did not launch");
            assertTrue(ready.await(60, TimeUnit.SECONDS), "the test server never finished initialize");
            session.didOpen(DocumentUris.of(folder.resolve("A.java")), "java", "class A {}");

            assertEquals(List.of("root " + DocumentUris.ofDirectory(alias)), lines(log, "root "));
            assertEquals(List.of("pid null"), lines(log, "pid "), "this machine's pid means nothing there");
            assertEquals(List.of("open " + DocumentUris.of(alias.resolve("A.java"))), lines(log, "open "));
            assertFalse(target.started().isEmpty(), "started on the mapped target");
            // No pid to watch there, and lemminx ignores the end of its stdin: started long-lived, so on an SSH
            // host the PosixShell watchdog ends it with the connection that started it.
            assertEquals(List.of(true), target.longLived(), "a server is started long-lived on another target");
            assertEquals(List.of(), target.leaks());
        } finally {
            session.dispose();
            target.unregister();
            ExecTargets.setRemoteEnabled(null);
        }
    }
}
