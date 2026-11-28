package com.editora.io;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.CopyOption;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Saving a document must replace it atomically — but the two obvious ways to get that wrong would each be
 * worse than the truncating write it replaces: following a symlink turns the link into a regular file, and a
 * fresh temp file loses the original's permissions (a shell script silently stops being executable).
 */
class AtomicFileWriteTest {

    @TempDir
    Path dir;

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void writesTheContentAndLeavesNoTempFileBehind() throws IOException {
        Path file = dir.resolve("a.txt");
        Files.writeString(file, "old\n");

        AtomicFileWrite.write(file, bytes("new\n"));

        assertEquals("new\n", Files.readString(file));
        try (var entries = Files.list(dir)) {
            assertEquals(1, entries.count(), "the temp file was moved into place, not left lying around");
        }
    }

    @Test
    void createsAFileThatDidNotExist() throws IOException {
        Path file = dir.resolve("new.txt");
        AtomicFileWrite.write(file, bytes("hello\n"));
        assertEquals("hello\n", Files.readString(file));
    }

    @Test
    void savingThroughASymlinkKeepsItASymlink() throws IOException {
        // The dotfiles case: ~/.zshrc is a symlink into a git repo. Moving a temp file over the LINK would
        // replace it with a regular file and quietly detach it from the repo.
        Path real = dir.resolve("real.txt");
        Files.writeString(real, "original\n");
        Path link = dir.resolve("link.txt");
        try {
            Files.createSymbolicLink(link, real);
        } catch (UnsupportedOperationException | IOException noSymlinks) {
            Assumptions.abort("symlinks not supported here");
        }

        AtomicFileWrite.write(link, bytes("edited\n"));

        assertTrue(Files.isSymbolicLink(link), "still a symlink");
        assertEquals("edited\n", Files.readString(real), "and the edit landed in the real file");
    }

    @Test
    void anExecutableFileStaysExecutable() throws IOException {
        // Editing a shell script must not silently drop its +x bit.
        Path script = dir.resolve("run.sh");
        Files.writeString(script, "#!/bin/sh\necho old\n");
        try {
            Files.setPosixFilePermissions(script, PosixFilePermissions.fromString("rwxr-xr-x"));
        } catch (UnsupportedOperationException notPosix) {
            Assumptions.abort("not a POSIX filesystem");
        }

        AtomicFileWrite.write(script, bytes("#!/bin/sh\necho new\n"));

        Set<PosixFilePermission> perms = Files.getPosixFilePermissions(script, LinkOption.NOFOLLOW_LINKS);
        assertTrue(perms.contains(PosixFilePermission.OWNER_EXECUTE), "owner can still run it");
        assertTrue(perms.contains(PosixFilePermission.GROUP_EXECUTE), "and so can the group");
        assertTrue(perms.contains(PosixFilePermission.OTHERS_READ), "other permissions carried over too");
        assertEquals("#!/bin/sh\necho new\n", Files.readString(script));
    }

    @Test
    void aFailedWriteLeavesTheOriginalIntact() throws IOException {
        // Fail after a real target's staging file has been partially written. This exercises the valuable
        // target itself rather than an unrelated invalid child path.
        Path file = dir.resolve("keep.txt");
        Files.writeString(file, "precious\n");
        AtomicFileWrite.FileOperations files = new DelegatingFileOperations() {
            @Override
            public void write(Path path, byte[] content) throws IOException {
                assertFalse(path.equals(file), "the original must never be opened for a staged write");
                Files.write(path, Arrays.copyOf(content, 2));
                throw new IOException("simulated short staged write");
            }
        };

        IOException failure = assertThrows(
                IOException.class, () -> AtomicFileWrite.writeIf(file, bytes("replacement"), () -> true, files));

        assertEquals("simulated short staged write", failure.getMessage());
        assertEquals("precious\n", Files.readString(file), "the existing file is untouched by a failed write");
        assertEquals(1, entryCount(), "the failed staging file was cleaned up");
    }

    private enum FailureStage {
        TEMP_CREATION,
        BOTH_MOVES,
        CLEANUP
    }

    @ParameterizedTest(name = "{0} failure preserves the original")
    @EnumSource(FailureStage.class)
    void replacementStageFailuresAreReportedWithoutChangingTheOriginal(FailureStage stage) throws IOException {
        Path file = Files.writeString(dir.resolve("valuable-" + stage + ".txt"), "original");
        AtomicFileWrite.FileOperations files = new DelegatingFileOperations() {
            @Override
            public Path createTempFile(Path directory, String prefix, String suffix, FileAttribute<?>... attributes)
                    throws IOException {
                if (stage == FailureStage.TEMP_CREATION) {
                    throw new IOException("staging denied");
                }
                return super.createTempFile(directory, prefix, suffix, attributes);
            }

            @Override
            public void move(Path source, Path target, CopyOption... options) throws IOException {
                if (stage == FailureStage.BOTH_MOVES) {
                    throw new IOException(
                            hasOption(options, StandardCopyOption.ATOMIC_MOVE)
                                    ? "atomic move failed"
                                    : "fallback move failed");
                }
                super.move(source, target, options);
            }

            @Override
            public boolean deleteIfExists(Path path) throws IOException {
                if (stage == FailureStage.CLEANUP) {
                    throw new IOException("cleanup failed");
                }
                return super.deleteIfExists(path);
            }
        };

        assertThrows(
                IOException.class,
                () -> AtomicFileWrite.writeIf(file, bytes("replacement"), () -> stage != FailureStage.CLEANUP, files));

        assertEquals("original", Files.readString(file));
        if (stage != FailureStage.CLEANUP) {
            assertEquals(1, entryCount(), "failed replacement staging must be cleaned up when possible");
        }
    }

    @Test
    void aNewFileCanStillBeCreatedWhenStagingIsUnavailable() throws IOException {
        Path file = dir.resolve("new-without-staging.txt");
        AtomicFileWrite.FileOperations files = new DelegatingFileOperations() {
            @Override
            public Path createTempFile(Path directory, String prefix, String suffix, FileAttribute<?>... attributes)
                    throws IOException {
                throw new IOException("staging denied");
            }
        };

        assertTrue(AtomicFileWrite.writeIf(file, bytes("new content"), () -> true, files));

        assertEquals("new content", Files.readString(file));
    }

    @Test
    void unstagedCreationCannotOverwriteAFileThatAppearsAfterTheExistenceCheck() throws IOException {
        Path file = dir.resolve("raced-new-file.txt");
        AtomicFileWrite.FileOperations files = new DelegatingFileOperations() {
            @Override
            public Path createTempFile(Path directory, String prefix, String suffix, FileAttribute<?>... attributes)
                    throws IOException {
                throw new IOException("staging denied");
            }

            @Override
            public boolean exists(Path path, LinkOption... options) {
                boolean exists = super.exists(path, options);
                try {
                    Files.writeString(path, "created concurrently");
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
                return exists;
            }
        };

        assertThrows(
                FileAlreadyExistsException.class,
                () -> AtomicFileWrite.writeIf(file, bytes("editor content"), () -> true, files));

        assertEquals("created concurrently", Files.readString(file));
    }

    @Test
    void atomicMoveFailureUsesTheNonAtomicReplacementFallback() throws IOException {
        Path file = Files.writeString(dir.resolve("fallback.txt"), "original");
        AtomicInteger moves = new AtomicInteger();
        AtomicFileWrite.FileOperations files = new DelegatingFileOperations() {
            @Override
            public void move(Path source, Path target, CopyOption... options) throws IOException {
                moves.incrementAndGet();
                if (hasOption(options, StandardCopyOption.ATOMIC_MOVE)) {
                    throw new IOException("atomic move unsupported");
                }
                super.move(source, target, options);
            }
        };

        assertTrue(AtomicFileWrite.writeIf(file, bytes("replacement"), () -> true, files));

        assertEquals(2, moves.get());
        assertEquals("replacement", Files.readString(file));
        assertEquals(1, entryCount());
    }

    @Test
    void supersededWriteBetweenMoveAttemptsDoesNotUseTheFallback() throws IOException {
        Path file = Files.writeString(dir.resolve("superseded.txt"), "original");
        AtomicBoolean current = new AtomicBoolean(true);
        AtomicInteger moves = new AtomicInteger();
        AtomicFileWrite.FileOperations files = new DelegatingFileOperations() {
            @Override
            public void move(Path source, Path target, CopyOption... options) throws IOException {
                moves.incrementAndGet();
                current.set(false);
                throw new IOException("atomic move failed");
            }
        };

        assertFalse(AtomicFileWrite.writeIf(file, bytes("obsolete"), current::get, files));

        assertEquals(1, moves.get(), "the obsolete write must not attempt the non-atomic move");
        assertEquals("original", Files.readString(file));
        assertEquals(1, entryCount());
    }

    @Test
    void cleanupCannotTurnAnAlreadyCommittedWriteIntoAFailure() throws IOException {
        Path file = Files.writeString(dir.resolve("committed.txt"), "original");
        AtomicFileWrite.FileOperations files = new DelegatingFileOperations() {
            @Override
            public boolean deleteIfExists(Path path) throws IOException {
                throw new IOException("cleanup should not run after the staging file was moved");
            }
        };

        assertTrue(AtomicFileWrite.writeIf(file, bytes("committed"), () -> true, files));

        assertEquals("committed", Files.readString(file));
    }

    @Test
    void strictReplacementMoveFailureLeavesTheExpectedSourceIntact() throws IOException {
        Path file = Files.writeString(dir.resolve("strict.txt"), "expected");
        AtomicFileWrite.FileOperations files = new DelegatingFileOperations() {
            @Override
            public void move(Path source, Path target, CopyOption... options) throws IOException {
                throw new IOException("move failed");
            }
        };

        assertThrows(
                IOException.class,
                () -> AtomicFileWrite.replaceIfUnchanged(
                        file, bytes("expected"), bytes("replacement"), () -> true, files));

        assertEquals("expected", Files.readString(file));
        assertEquals(1, entryCount());
    }

    @Test
    void strictReplacementRefusesWhenTheSourceChangedBeforeCommit() throws IOException {
        Path file = Files.writeString(dir.resolve("strict-conflict.txt"), "changed concurrently");

        assertFalse(AtomicFileWrite.replaceIfUnchanged(file, bytes("expected"), bytes("replacement"), () -> true));

        assertEquals("changed concurrently", Files.readString(file));
        assertEquals(1, entryCount(), "the refused staging file is removed");
    }

    @Test
    void obsoleteStagedWriteDoesNotReplaceTheTarget() throws IOException {
        Path file = dir.resolve("keep.txt");
        Files.writeString(file, "current\n");

        assertFalse(AtomicFileWrite.writeIf(file, bytes("obsolete\n"), () -> false));

        assertEquals("current\n", Files.readString(file));
        try (var entries = Files.list(dir)) {
            assertEquals(1, entries.count(), "the refused staged file was cleaned up");
        }
    }

    @Test
    void strictReplacementRefusesWhenNoStagingDirectoryExists() throws IOException {
        Path original = Files.writeString(dir.resolve("original.txt"), "precious");
        Path impossible = original.resolve("child.txt");

        Assertions.assertThrows(
                IOException.class,
                () -> AtomicFileWrite.replaceIfUnchanged(impossible, bytes("precious"), bytes("changed"), () -> true));

        assertEquals("precious", Files.readString(original));
    }

    // --- writeDocument: the editor's save, with a backed-up in-place write where no replacement is possible

    @TempDir
    Path backups;

    private Path fileInAReadOnlyDirectory(String name, String content) throws IOException {
        Assumptions.assumeTrue(dir.getFileSystem().supportedFileAttributeViews().contains("posix"));
        Path locked = Files.createDirectory(dir.resolve("locked-" + name));
        Path file = Files.writeString(locked.resolve(name), content);
        Files.setPosixFilePermissions(locked, PosixFilePermissions.fromString("r-xr-xr-x"));
        Assumptions.assumeFalse(Files.isWritable(locked), "running as a user the mode does not bind (root)");
        return file;
    }

    private static void unlock(Path file) throws IOException {
        Files.setPosixFilePermissions(file.getParent(), PosixFilePermissions.fromString("rwxr-xr-x"));
    }

    @Test
    void aWritableFileInADirectoryThatCannotBeWrittenIsSavedInPlace() throws IOException {
        Path file = fileInAReadOnlyDirectory("w.txt", "one\n");
        try {
            assertThrows(
                    IOException.class,
                    () -> AtomicFileWrite.writeIf(file, bytes("strict\n"), () -> true),
                    "the strict write still refuses: only the editor's save may overwrite in place");
            assertEquals("one\n", Files.readString(file));

            assertEquals(
                    AtomicFileWrite.Outcome.IN_PLACE,
                    AtomicFileWrite.writeDocument(file, bytes("two\n"), () -> true, backups));

            assertEquals("two\n", Files.readString(file));
            try (var kept = Files.list(backups)) {
                assertEquals(0, kept.count(), "the backup of the previous bytes is removed after a good write");
            }
        } finally {
            unlock(file);
        }
    }

    @Test
    void anObsoleteInPlaceWriteLeavesTheFileAlone() throws IOException {
        Path file = fileInAReadOnlyDirectory("obsolete.txt", "one\n");
        try {
            assertEquals(
                    AtomicFileWrite.Outcome.SKIPPED,
                    AtomicFileWrite.writeDocument(file, bytes("two\n"), () -> false, backups));
            assertEquals("one\n", Files.readString(file));
        } finally {
            unlock(file);
        }
    }

    @Test
    void aFailedInPlaceWritePutsThePreviousBytesBack() throws IOException {
        Path file = fileInAReadOnlyDirectory("torn.txt", "precious\n");
        AtomicInteger overwrites = new AtomicInteger();
        AtomicFileWrite.FileOperations files = new DelegatingFileOperations() {
            @Override
            public void overwrite(Path path, byte[] content) throws IOException {
                if (overwrites.incrementAndGet() == 1) {
                    Files.write(path, Arrays.copyOf(content, 2)); // the torn write: truncated, two bytes in
                    throw new IOException("simulated full disk");
                }
                super.overwrite(path, content);
            }
        };
        try {
            IOException failure = assertThrows(
                    IOException.class,
                    () -> AtomicFileWrite.writeDocument(file, bytes("replacement\n"), () -> true, backups, files));

            assertTrue(failure.getMessage().contains("restored"), failure.getMessage());
            assertEquals("precious\n", Files.readString(file));
        } finally {
            unlock(file);
        }
    }

    @Test
    void anInPlaceWriteThatCannotBeUndoneKeepsAndNamesTheBackup() throws IOException {
        Path file = fileInAReadOnlyDirectory("lost.txt", "precious\n");
        AtomicFileWrite.FileOperations files = new DelegatingFileOperations() {
            @Override
            public void overwrite(Path path, byte[] content) throws IOException {
                Files.write(path, new byte[0]);
                throw new IOException("simulated device error");
            }
        };
        try {
            IOException failure = assertThrows(
                    IOException.class,
                    () -> AtomicFileWrite.writeDocument(file, bytes("replacement\n"), () -> true, backups, files));

            Path backup;
            try (var kept = Files.list(backups)) {
                backup = kept.filter(entry -> entry.toString().endsWith(SaveBackups.SUFFIX))
                        .findFirst()
                        .orElseThrow();
            }
            assertEquals("precious\n", Files.readString(backup), "the previous bytes survive the torn write");
            assertEquals(
                    file.toString(), SaveBackups.scan(backups).get(0).target(), "and the note says whose they are");
            assertTrue(failure.getMessage().contains(backup.toString()), failure.getMessage());
        } finally {
            unlock(file);
        }
    }

    @Test
    void aFileThatCannotBeBackedUpIsNotOverwritten() throws IOException {
        Path file = fileInAReadOnlyDirectory("nobackup.txt", "precious\n");
        AtomicFileWrite.FileOperations files = new DelegatingFileOperations() {
            @Override
            public Path createTempFile(Path directory, String prefix, String suffix, FileAttribute<?>... attributes)
                    throws IOException {
                throw new IOException("no room here");
            }

            @Override
            public Path createTempFile(String prefix, String suffix, FileAttribute<?>... attributes)
                    throws IOException {
                throw new IOException("no room there either");
            }
        };
        try {
            assertThrows(
                    IOException.class,
                    () -> AtomicFileWrite.writeDocument(file, bytes("replacement\n"), () -> true, backups, files));
            assertEquals("precious\n", Files.readString(file));
        } finally {
            unlock(file);
        }
    }

    @Test
    void aFileThatCannotBeRenamedOverIsSavedInPlace() throws IOException {
        // EBUSY on a bind-mounted file, EPERM in a sticky directory: staging works, neither move does.
        Path file = Files.writeString(dir.resolve("busy.txt"), "one\n");
        AtomicFileWrite.FileOperations files = new DelegatingFileOperations() {
            @Override
            public void move(Path source, Path target, CopyOption... options) throws IOException {
                throw new FileSystemException(target.toString(), null, "Device or resource busy");
            }
        };

        assertEquals(
                AtomicFileWrite.Outcome.IN_PLACE,
                AtomicFileWrite.writeDocument(file, bytes("two\n"), () -> true, backups, files));

        assertEquals("two\n", Files.readString(file));
        assertEquals(1, entryCount(), "the unused staging file is removed");
    }

    @Test
    void savingAHardLinkedFileKeepsItsOtherNameOnTheSameContent() throws IOException {
        Path file = Files.writeString(dir.resolve("a.txt"), "one\n");
        Path other;
        try {
            other = Files.createLink(dir.resolve("hard.txt"), file);
        } catch (UnsupportedOperationException | IOException noHardLinks) {
            Assumptions.abort("hard links are unavailable here");
            return;
        }
        Assumptions.assumeTrue(dir.getFileSystem().supportedFileAttributeViews().contains("unix"));

        assertEquals(
                AtomicFileWrite.Outcome.IN_PLACE,
                AtomicFileWrite.writeDocument(file, bytes("two\n"), () -> true, backups));

        assertEquals("two\n", Files.readString(other));
        assertTrue(Files.isSameFile(file, other), "the two names are still one file");
    }

    @Test
    void anOrdinaryDocumentIsStillReplacedNotOverwritten() throws IOException {
        Path file = Files.writeString(dir.resolve("plain.txt"), "one\n");
        AtomicFileWrite.FileOperations files = new DelegatingFileOperations() {
            @Override
            public void overwrite(Path path, byte[] content) {
                throw new AssertionError("an ordinary save must never truncate the file in place");
            }
        };

        assertEquals(
                AtomicFileWrite.Outcome.REPLACED,
                AtomicFileWrite.writeDocument(file, bytes("two\n"), () -> true, backups, files));
        assertEquals("two\n", Files.readString(file));
    }

    @Test
    void aFileWithAVeryLongNameCanBeSaved() throws IOException {
        Path file;
        try {
            file = Files.writeString(dir.resolve("n".repeat(240) + ".txt"), "one\n");
        } catch (IOException nameTooLongHere) {
            Assumptions.abort("this filesystem does not allow a 244-byte name");
            return;
        }

        assertTrue(AtomicFileWrite.writeIf(file, bytes("two\n"), () -> true));

        assertEquals("two\n", Files.readString(file));
        assertEquals(1, entryCount());
    }

    @Test
    void aStagingNameNeverSplitsACharacter() {
        String name = AtomicFileWrite.boundedName(Path.of("\uD83D\uDE00".repeat(80) + ".txt"));

        assertEquals("\uD83D\uDE00".repeat(24), name, "96 bytes of four-byte characters, whole");
        assertEquals("short.txt", AtomicFileWrite.boundedName(Path.of("dir", "short.txt")));
    }

    private long entryCount() throws IOException {
        try (var entries = Files.list(dir)) {
            return entries.count();
        }
    }

    private static boolean hasOption(CopyOption[] options, CopyOption expected) {
        return Arrays.asList(options).contains(expected);
    }

    @Test
    void aNewFileGetsTheOrdinaryNewFileModeNotTheTempFilesOwnerOnlyOne() throws IOException {
        // The reference is whatever this process's umask gives a file created the ordinary way.
        Path reference = Files.createFile(dir.resolve("reference.txt"));
        Set<PosixFilePermission> expected;
        try {
            expected = Files.getPosixFilePermissions(reference);
        } catch (UnsupportedOperationException notPosix) {
            Assumptions.abort("not a POSIX filesystem");
            return;
        }
        Path created = dir.resolve("first-save.txt");

        AtomicFileWrite.write(created, bytes("hello\n"));

        assertEquals(expected, Files.getPosixFilePermissions(created), "a first save must honour the umask");
        assertEquals("hello\n", Files.readString(created));
    }

    @Test
    void anExistingFilesModeIsStillCopiedNotReset() throws IOException {
        Path secret = dir.resolve("secret.txt");
        Files.writeString(secret, "old");
        try {
            Files.setPosixFilePermissions(secret, PosixFilePermissions.fromString("rw-------"));
        } catch (UnsupportedOperationException notPosix) {
            Assumptions.abort("not a POSIX filesystem");
        }

        AtomicFileWrite.write(secret, bytes("new"));

        assertEquals(PosixFilePermissions.fromString("rw-------"), Files.getPosixFilePermissions(secret));
    }

    @Test
    void theStagedBytesAreForcedToDiskBeforeTheyReplaceTheTarget() throws IOException {
        Path file = dir.resolve("durable.txt");
        Files.writeString(file, "old");
        List<String> order = new ArrayList<>();
        AtomicFileWrite.FileOperations files = new DelegatingFileOperations() {
            @Override
            public void write(Path path, byte[] content) throws IOException {
                order.add("write");
                super.write(path, content);
            }

            @Override
            public void force(Path path) throws IOException {
                order.add("force " + (path.equals(file) ? "target" : "staged"));
            }

            @Override
            public void move(Path source, Path target, CopyOption... options) throws IOException {
                order.add("move");
                super.move(source, target, options);
            }
        };

        assertTrue(AtomicFileWrite.writeIf(file, bytes("new"), () -> true, files));
        assertTrue(AtomicFileWrite.replaceIfUnchanged(file, bytes("new"), bytes("newer"), () -> true, files));

        assertEquals(List.of("write", "force staged", "move", "write", "force staged", "move"), order);
        assertEquals("newer", Files.readString(file));
    }

    @Test
    void aFailedSyncLeavesTheOriginalInPlace() throws IOException {
        Path file = dir.resolve("unsynced.txt");
        Files.writeString(file, "old");
        AtomicFileWrite.FileOperations files = new DelegatingFileOperations() {
            @Override
            public void force(Path path) throws IOException {
                throw new IOException("fsync failed");
            }
        };

        assertThrows(IOException.class, () -> AtomicFileWrite.writeIf(file, bytes("new"), () -> true, files));

        assertEquals("old", Files.readString(file), "bytes that may not be durable never replace the document");
        try (var entries = Files.list(dir)) {
            assertEquals(1, entries.count(), "and the staging file is cleaned up");
        }
    }

    @Test
    void theSystemOperationsSyncARealFile() throws IOException {
        Path file = Files.writeString(dir.resolve("sync.txt"), "data");
        AtomicFileWrite.systemFileOperations().force(file); // must not throw, and must not truncate
        assertEquals("data", Files.readString(file));
    }
}
