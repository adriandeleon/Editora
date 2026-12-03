package com.editora.editorconfig;

import java.net.URI;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A file on another file system — a remote host's, here a zip file system standing in for SFTP — gets its
 * {@code .editorconfig} rules too, read once a minute at most, and at once after the config is saved
 * ({@link EditorConfig#forget}).
 */
class EditorConfigRemoteTest {

    @AfterEach
    void forgetEverything() {
        EditorConfig.clearCache();
    }

    @Test
    void aRemoteFileHasItsRulesKeptAMinuteAndForgottenWhenTheConfigIsSaved(@TempDir Path dir) throws Exception {
        try (FileSystem remote = FileSystems.newFileSystem(
                URI.create("jar:" + dir.resolve("host.zip").toUri()), Map.of("create", "true"))) {
            Path config = remote.getPath("/srv/app/.editorconfig");
            Files.createDirectories(remote.getPath("/srv/app/src"));
            Files.writeString(config, "root = true\n[*.py]\nindent_style = space\nindent_size = 4\n");
            Path file = Files.writeString(remote.getPath("/srv/app/src/main.py"), "x = 1\n");

            EditorConfigProperties rules = EditorConfig.resolveFor(file);
            assertEquals(Boolean.TRUE, rules.insertSpaces());
            assertEquals(4, rules.indentSize());

            Files.writeString(config, "root = true\n[*.py]\nindent_style = tab\n");
            assertEquals(Boolean.TRUE, EditorConfig.resolveFor(file).insertSpaces(), "kept: no round trips");

            EditorConfig.forget(config); // the config was saved in Editora
            assertEquals(Boolean.FALSE, EditorConfig.resolveFor(file).insertSpaces());
        }
    }
}
