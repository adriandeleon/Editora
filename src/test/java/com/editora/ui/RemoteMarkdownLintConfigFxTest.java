package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;

import com.editora.editor.EditorBuffer;
import com.editora.vfs.EmbeddedSftpFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A Markdown file on an SFTP host is linted by the markdownlint config above it there, as a local file is: before,
 * a remote file's config was never read. A remote folder's answer is kept a minute; saving a config in Editora
 * applies it at once.
 */
@Tag("fx")
class RemoteMarkdownLintConfigFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void restore() {
        MarkdownLintActions.resetLookForTest();
    }

    @Test
    void aRemoteMarkdownFileFollowsTheLintConfigOnItsHost(@TempDir Path dir) throws Exception {
        MarkdownLintActions.configExec = Runnable::run; // the look in place: its answer is there when asked
        try (AsyncTestScope async = new AsyncTestScope()) {
            EmbeddedSftpFixture sftp = async.own(EmbeddedSftpFixture.start(dir));
            Files.createDirectories(sftp.serverPath("docs"));
            Files.writeString(sftp.serverPath("docs/.markdownlint.json"), "{\"MD013\": false}\n");
            Files.writeString(sftp.serverPath("docs/README.md"), "# Title\n");
            Path file = sftp.remotePath("docs/README.md");
            FxWindowFixture fx = async.own(FxWindowFixture.create());
            PreviewCoordinator previews = FxTestSupport.field(fx.controller, "previews");
            MarkdownLintActions lint = previews.lint();

            EditorBuffer buffer = FxTestSupport.callOnFx(() -> {
                EditorBuffer b = new EditorBuffer();
                b.setLanguageOverride("markdown");
                b.setPath(file);
                return b;
            });
            assertEquals(
                    tr("markdownLint.configNote", 1, ".markdownlint.json"),
                    FxTestSupport.callOnFx(() -> {
                        lint.configNote(buffer); // the first ask starts the look
                        return lint.configNote(buffer);
                    }),
                    "the host's config turns one rule off");

            // Changed on the host: a remote folder's answer is kept, so the next lints do not stat it again ...
            Files.writeString(sftp.serverPath("docs/.markdownlint.json"), "{\"MD013\": false, \"MD041\": false}\n");
            assertEquals(
                    tr("markdownLint.configNote", 1, ".markdownlint.json"),
                    FxTestSupport.callOnFx(() -> lint.configNote(buffer)));
            // ... until it is saved in Editora: then it applies at once.
            // (reflectively: the test compiles against the code before this change, and fails there on the first ask)
            java.lang.reflect.Method saved = MarkdownLintActions.class.getDeclaredMethod("configSaved", Path.class);
            saved.setAccessible(true);
            FxTestSupport.runOnFx(() -> {
                try {
                    saved.invoke(lint, file.resolveSibling(".markdownlint.json"));
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            });
            assertEquals(tr("markdownLint.configNote", 2, ".markdownlint.json"), FxTestSupport.callOnFx(() -> {
                lint.configNote(buffer);
                return lint.configNote(buffer);
            }));
        }
    }
}
