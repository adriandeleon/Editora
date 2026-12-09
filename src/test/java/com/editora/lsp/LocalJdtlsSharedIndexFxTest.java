package com.editora.lsp;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javafx.application.Platform;

import com.editora.testkit.Await;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxToolkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A local jdtls keeps its library indexes in one folder for every workspace,
 * {@code -Djdt.core.sharedIndexLocation=<config>/jdtls-shared-index}, passed through its launcher. The "jdtls" is a
 * Python stand-in next to a {@code jdtls.py}, as the real launcher has, that logs its argv. A remote jdtls never
 * gets the folder: {@link RemoteJdtlsFxTest}.
 */
@Tag("fx")
@DisabledOnOs(OS.WINDOWS)
class LocalJdtlsSharedIndexFxTest {

    /** Logs its argv, then answers initialize and shutdown. */
    private static final String SERVER = """
            #!/usr/bin/env python3
            import json, os, sys
            log = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "jdtls.log"), "a", buffering=1)
            log.write(json.dumps({"argv": sys.argv[1:]}) + "\\n")
            def read():
                length = 0
                while True:
                    line = sys.stdin.buffer.readline()
                    if not line:
                        sys.exit(0)
                    line = line.strip()
                    if not line:
                        break
                    if line.lower().startswith(b"content-length:"):
                        length = int(line.split(b":")[1])
                return json.loads(sys.stdin.buffer.read(length))
            def send(msg):
                body = json.dumps(msg).encode("utf-8")
                sys.stdout.buffer.write(b"Content-Length: %d\\r\\n\\r\\n" % len(body) + body)
                sys.stdout.buffer.flush()
            while True:
                msg = read()
                if msg.get("method") == "initialize":
                    send({"jsonrpc": "2.0", "id": msg["id"], "result": {"capabilities": {"textDocumentSync": 1}}})
                elif msg.get("method") == "exit":
                    sys.exit(0)
                elif "id" in msg and "method" in msg:
                    send({"jsonrpc": "2.0", "id": msg["id"], "result": None})
            """;

    @BeforeAll
    static void bootToolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    @TempDir
    Path dir;

    private LspManager manager;

    @AfterEach
    void tearDown() {
        if (manager != null) {
            manager.shutdownAll();
        }
    }

    @Test
    void aLocalJdtlsKeepsItsLibraryIndexesInTheSharedFolder() throws Exception {
        Path bin = Files.createDirectories(dir.resolve("jdtls/bin"));
        Path launcher = Files.writeString(bin.resolve("jdtls"), SERVER);
        Files.setPosixFilePermissions(launcher, PosixFilePermissions.fromString("rwxr-xr-x"));
        Files.writeString(bin.resolve("jdtls.py"), "# the real launcher's script\n");
        Path log = dir.resolve("jdtls.log");
        Path config = Files.createDirectories(dir.resolve("config"));
        Path root = Files.createDirectories(dir.resolve("project"));
        Path file = Files.writeString(root.resolve("Main.java"), "class Main {}\n");

        manager = new LspManager((f, d) -> {}, (type, message) -> {});
        manager.setJdtlsWorkspaceBase(config.resolve("jdtls-workspaces"));
        manager.configure(true, Map.of("java", launcher.toString()));
        CountDownLatch opened = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                manager.openDocument(file, root, "java", "class Main {}\n");
            } finally {
                opened.countDown();
            }
        });
        assertTrue(opened.await(20, TimeUnit.SECONDS));

        List<String> argv = argv(log);
        Path shared = config.resolve("jdtls-shared-index").toAbsolutePath();
        assertTrue(argv.contains("--jvm-arg=-Djdt.core.sharedIndexLocation=" + shared), argv.toString());
        assertEquals(
                1,
                argv.stream()
                        .filter(a -> a.contains(JavaServerEnvironment.SHARED_INDEX_PROPERTY))
                        .count(),
                argv.toString());
        assertTrue(Files.isDirectory(shared), "made before jdtls starts");
        int data = argv.indexOf("-data");
        assertTrue(data >= 0, argv.toString());
        assertEquals(
                config.resolve("jdtls-workspaces")
                        .resolve(LspServerRegistry.workspaceDirName(root))
                        .toString(),
                argv.get(data + 1),
                "each folder keeps its own workspace");
    }

    /** The stand-in's argv: it is another process writing a file, so nothing in this JVM announces the line. */
    static List<String> argv(Path log) throws InterruptedException {
        AtomicReference<List<String>> found = new AtomicReference<>();
        Await.until(
                () -> {
                    try {
                        if (!Files.exists(log)) {
                            return false;
                        }
                        for (String line : Files.readAllLines(log)) {
                            var json = JsonParser.parseString(line).getAsJsonObject();
                            if (json.has("argv")) {
                                found.set(json.getAsJsonArray("argv").asList().stream()
                                        .map(e -> e.getAsString())
                                        .toList());
                                return true;
                            }
                        }
                        return false;
                    } catch (IOException | RuntimeException halfWritten) {
                        return false; // a line still being written: look again
                    }
                },
                "jdtls to log its argv",
                Duration.ofSeconds(30));
        return found.get();
    }
}
