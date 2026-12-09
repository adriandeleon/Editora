package com.editora.lsp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import javafx.application.Platform;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A tsserver that runs out of memory (VS Code's repository on Node's 4 GB heap) is said as that and not restarted:
 * typescript-language-server's {@code [tsserver] Exited. Code: null. Signal: SIGABRT}, or V8's "JavaScript heap out of
 * memory" from the server itself, ends the session with an out-of-memory notice and no crash notice, so the crash path
 * does not fork it twice more into the same heap (docs/ade-lsp-memory-2026-12.md). And the heap setting reaches the
 * server as {@code maxTsServerMemory}, which typescript-language-server passes to tsserver as Node's
 * {@code --max-old-space-size}.
 */
@Tag("fx")
@DisabledOnOs(OS.WINDOWS) // the fake server is launched through a shell script
class TypeScriptOutOfMemoryFxTest {

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @TempDir
    Path dir;

    private static void drainFx() throws Exception {
        CompletableFuture<Void> drained = new CompletableFuture<>();
        Platform.runLater(() -> drained.complete(null));
        drained.get(5, TimeUnit.SECONDS);
    }

    /**
     * A global npm folder whose typescript-language-server is {@link OutOfMemoryLanguageServerMain} in {@code mode},
     * beside a TypeScript 5.9 with a tsserver (so the server is started). Returns its command.
     */
    private String fakeServer(String mode, Path log) throws Exception {
        Path global = dir.resolve("lib/node_modules");
        Path cli = global.resolve("typescript-language-server/lib/cli.mjs");
        Files.createDirectories(cli.getParent());
        String java = ProcessHandle.current().info().command().orElse("java");
        Files.writeString(
                cli,
                "#!/bin/sh\nexec '" + java + "' -cp '" + System.getProperty("java.class.path") + "' "
                        + OutOfMemoryLanguageServerMain.class.getName() + " " + mode + " '" + log + "'\n");
        cli.toFile().setExecutable(true);
        Path typescript = Files.createDirectories(global.resolve("typescript/lib"));
        Files.writeString(typescript.resolve("tsserver.js"), "");
        Files.writeString(global.resolve("typescript/package.json"), "{\"version\": \"5.9.3\"}");
        return cli + " --stdio";
    }

    private Path project() throws Exception {
        Path root = Files.createDirectories(dir.resolve("app"));
        Files.writeString(root.resolve("package.json"), "{}");
        return Files.writeString(root.resolve("main.ts"), "export const x = 1;\n");
    }

    private static long starts(Path log) throws Exception {
        return Files.readAllLines(log).stream().filter("start"::equals).count();
    }

    private void endsAsOutOfMemoryAndIsNotRestarted(String mode) throws Exception {
        Path log = dir.resolve("server.log");
        String command = fakeServer(mode, log);
        Path file = project();
        Path root = file.getParent();
        LspManager manager = new LspManager((f, d) -> {}, (type, message) -> {});
        try {
            manager.configure(true, Map.of("typescript", command));
            CompletableFuture<String> ended = new CompletableFuture<>();
            AtomicInteger crashes = new AtomicInteger();
            manager.setOnOutOfMemory(
                    (serverId, sessionRoot) -> ended.complete("out of memory: " + serverId + " " + sessionRoot));
            manager.setOnSessionCrashed((serverId, sessionRoot) -> {
                crashes.incrementAndGet();
                ended.complete("crashed: " + serverId + " " + sessionRoot); // what the coordinator restarts
            });

            Platform.runLater(() -> manager.openDocument(file, root, "typescript", "export const x = 1;\n"));

            assertEquals("out of memory: typescript " + root, ended.get(30, TimeUnit.SECONDS));
            drainFx();
            assertEquals(0, crashes.get(), "out of memory is no crash: nothing restarts it into the same heap");
            assertFalse(manager.hasSession("typescript", root), "the server that ran out is ended");
            assertEquals(1, starts(log), "started once");
        } finally {
            manager.shutdownAll();
        }
    }

    @Test
    void tsserverAbortedAtItsHeapLimitEndsTheServerWithoutARestart() throws Exception {
        endsAsOutOfMemoryAndIsNotRestarted("log");
    }

    @Test
    void theServerItselfOutOfMemoryOnStderrIsNoCrashEither() throws Exception {
        endsAsOutOfMemoryAndIsNotRestarted("stderr");
    }

    @Test
    void theHeapSettingReachesTheServerAsMaxTsServerMemory() throws Exception {
        Path log = dir.resolve("server.log");
        String command = fakeServer("log", log);
        Path file = project();
        LspManager manager = new LspManager((f, d) -> {}, (type, message) -> {});
        try {
            manager.configure(true, Map.of("typescript", command));
            manager.setSlotsForTest(LspSlots.unlimited()); // not waiting behind this machine's other heavy servers
            manager.setTypeScriptStart(false, "", 8192);
            CompletableFuture<Path> ended = new CompletableFuture<>();
            manager.setOnOutOfMemory((serverId, sessionRoot) -> ended.complete(sessionRoot));
            manager.setOnSessionCrashed((serverId, sessionRoot) -> ended.complete(sessionRoot));

            Platform.runLater(
                    () -> manager.openDocument(file, file.getParent(), "typescript", "export const x = 1;\n"));

            ended.get(30, TimeUnit.SECONDS); // initialized by then
            List<String> said = Files.readAllLines(log);
            String initialize = said.stream()
                    .filter(l -> l.contains("\"initialize\""))
                    .findFirst()
                    .orElseThrow();
            assertTrue(initialize.contains("\"maxTsServerMemory\":8192"), initialize);
            assertEquals(8192, manager.typeScriptMaxMemory());
        } finally {
            manager.shutdownAll();
        }
    }
}
