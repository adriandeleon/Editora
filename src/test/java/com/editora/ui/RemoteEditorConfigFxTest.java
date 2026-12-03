package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;

import com.editora.command.CommandRegistry;
import com.editora.editor.EditorBuffer;
import com.editora.editorconfig.EditorConfig;
import com.editora.vfs.EmbeddedSftpFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A file on an SFTP host follows the {@code .editorconfig} above it there, as a local file does: its rules are applied
 * when it opens and govern its save. Before, the rules of a remote file were never read.
 */
@Tag("fx")
@org.junit.jupiter.api.extension.ExtendWith(OffFxInPlace.class)
class RemoteEditorConfigFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void forget() {
        EditorConfig.clearCache();
    }

    @Test
    void aRemoteFileFollowsTheEditorConfigOnItsHost(@TempDir Path dir) throws Exception {
        try (AsyncTestScope async = new AsyncTestScope()) {
            EmbeddedSftpFixture sftp = async.own(EmbeddedSftpFixture.start(dir));
            Files.createDirectories(sftp.serverPath("app"));
            Files.writeString(
                    sftp.serverPath("app/.editorconfig"),
                    "root = true\n[*.txt]\nend_of_line = crlf\ntrim_trailing_whitespace = true\nindent_size = 3\n");
            Files.writeString(sftp.serverPath("app/f.txt"), "x  \ny\n");
            Path file = sftp.remotePath("app/f.txt");
            FxWindowFixture fx = async.own(FxWindowFixture.create());

            FileWorkflowCoordinator workflows = FxTestSupport.field(fx.controller, "fileWorkflows");
            CountDownLatch loaded = new CountDownLatch(1);
            EditorBuffer buffer = FxTestSupport.callOnFx(() -> {
                workflows.openPath(file); // the real open: its load thread resolves the rules
                EditorArea area = FxTestSupport.field(fx.controller, "editorArea");
                EditorBuffer opening = (EditorBuffer) area.selectedTab().getUserData();
                workflows.afterBufferLoad(opening, loaded::countDown);
                return opening;
            });
            async.await(loaded, "document load");
            async.awaitFx();
            assertEquals(
                    "crlf",
                    FxTestSupport.callOnFx(() -> buffer.getEditorConfigProps().endOfLine()));
            assertEquals(
                    3,
                    FxTestSupport.callOnFx(() -> buffer.getEditorConfigProps().indentSize()));

            FxTestSupport.runOnFx(() -> buffer.getArea().appendText("z"));
            CommandRegistry registry = FxTestSupport.field(fx.controller, "registry");
            FxTestSupport.runOnFx(() -> registry.run("file.save"));
            Map<String, ExecutorService> remoteWorkers = FxTestSupport.field(workflows, "remoteSaveExecutors");
            for (ExecutorService worker : List.copyOf(remoteWorkers.values())) {
                async.awaitWorker(worker);
            }
            async.awaitFx();

            // trailing spaces trimmed, CRLF line endings: written on the host as its .editorconfig says
            assertEquals("780d0a790d0a7a", HexFormat.of().formatHex(Files.readAllBytes(sftp.serverPath("app/f.txt"))));
        }
    }
}
