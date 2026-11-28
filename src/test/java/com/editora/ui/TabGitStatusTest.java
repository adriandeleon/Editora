package com.editora.ui;

import java.net.URI;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.util.Map;

import com.editora.git.GitFileStatus;
import com.editora.i18n.Messages;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Which status colour class a tab gets for its file. */
class TabGitStatusTest {

    private static final Path ROOT = Path.of("repo").toAbsolutePath().normalize();

    private static final Map<Path, GitFileStatus> STATUS = Map.of(
            ROOT.resolve("src/Changed.java"), GitFileStatus.MODIFIED,
            ROOT.resolve("New.java"), GitFileStatus.UNTRACKED,
            ROOT.resolve("Both.java"), GitFileStatus.CONFLICT);

    @Test
    void aChangedFileTakesTheClassTheProjectTreeUses() {
        assertEquals("git-status-modified", TabGitStatus.classFor(ROOT.resolve("src/Changed.java"), STATUS));
        assertEquals("git-status-untracked", TabGitStatus.classFor(ROOT.resolve("New.java"), STATUS));
        assertEquals("git-status-conflict", TabGitStatus.classFor(ROOT.resolve("Both.java"), STATUS));
        assertEquals(
                "git-status-modified",
                TabGitStatus.classFor(ROOT.resolve("src/../src/Changed.java"), STATUS),
                "compared by normalized path, like the tree");
    }

    @Test
    void aCleanOrPathlessFileAndAnEmptyStatusGetNone() {
        assertNull(TabGitStatus.classFor(ROOT.resolve("Clean.java"), STATUS));
        assertNull(TabGitStatus.classFor(null, STATUS), "an untitled buffer");
        assertNull(TabGitStatus.classFor(ROOT.resolve("src/Changed.java"), Map.of()), "Git off / Simple UI mode");
        assertNull(TabGitStatus.classFor(ROOT.resolve("src/Changed.java"), null));
    }

    @Test
    void aFileIsOnlyEverInARepositoryOnItsOwnFilesystem(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        URI zip = URI.create("jar:" + dir.resolve("host.zip").toUri());
        try (FileSystem host = FileSystems.newFileSystem(zip, Map.of("create", "true"))) {
            Path remoteFile = host.getPath("/repo/src/Changed.java");
            Map<Path, GitFileStatus> remoteStatus = Map.of(remoteFile, GitFileStatus.MODIFIED);

            assertEquals("git-status-modified", TabGitStatus.classFor(remoteFile, remoteStatus), "a remote repository");
            assertNull(TabGitStatus.classFor(remoteFile, STATUS), "a remote tab beside a local repository");
            assertNull(
                    TabGitStatus.classFor(ROOT.resolve("src/Changed.java"), remoteStatus),
                    "a local tab beside a remote repository");
        }
    }

    @Test
    void aStatusIsNamedInWords() {
        assertEquals(GitFileStatus.MODIFIED, TabGitStatus.statusFor(ROOT.resolve("src/Changed.java"), STATUS));
        assertNull(TabGitStatus.statusFor(ROOT.resolve("Clean.java"), STATUS));
        Messages.init("en");
        assertEquals("Git: modified", TabGitStatus.words(GitFileStatus.MODIFIED));
        for (GitFileStatus status : GitFileStatus.values()) {
            assertEquals(-1, TabGitStatus.words(status).indexOf("git.fileStatus"), status + " has its word");
        }
    }
}
