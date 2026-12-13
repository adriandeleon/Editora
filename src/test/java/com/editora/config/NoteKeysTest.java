package com.editora.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import java.util.function.Supplier;

import com.editora.io.FileIdentity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class NoteKeysTest {

    /** Every real file "still exists" — the production predicate. */
    private static final Predicate<String> ON_DISK = p -> !p.isBlank() && Files.exists(Path.of(p));

    @Test
    void findKeyByIdentityMatchesByCanonicalPathAcrossBucketKeys(@TempDir Path tmp) throws IOException {
        Path f = Files.writeString(tmp.resolve("note.md"), "body");
        FileIdentity id = FileIdentity.of(f);
        PersonalNote note = PersonalNote.create(id, NoteScope.LINE, null, "n", List.of());
        Map<String, List<PersonalNote>> map = Map.of(
                "other-key", List.of(),
                "the-key", List.of(note));
        assertEquals("the-key", NoteKeys.findKeyByIdentity(map, id, ON_DISK));
        assertNull(NoteKeys.findKeyByIdentity(map, null, ON_DISK));
        // A different file (different identity) → no match.
        Path g = Files.writeString(tmp.resolve("z.md"), "elsewhere");
        assertNull(NoteKeys.findKeyByIdentity(map, FileIdentity.of(g), ON_DISK));
    }

    /**
     * Two different files can hold identical bytes — a {@code cp config.yaml config.backup.yaml}, a
     * duplicated LICENSE, the boilerplate {@code index.ts} of every package in a monorepo. The caller
     * re-keys onto whatever this returns, so answering "same file" there <b>moved the notes off the file
     * they were written on and deleted them from it</b>. Merely opening the copy was enough.
     */
    @Test
    void identicalContentIsNotIdentityWhileTheOriginalStillExists(@TempDir Path tmp) throws IOException {
        Path original = Files.writeString(tmp.resolve("web-index.ts"), "export {};\n");
        Path copy = Files.writeString(tmp.resolve("api-index.ts"), "export {};\n");
        FileIdentity idOriginal = FileIdentity.of(original);
        assertEquals(
                FileIdentity.Match.CONTENT_HASH,
                FileIdentity.match(idOriginal, FileIdentity.of(copy)),
                "same bytes, different files");
        Map<String, List<PersonalNote>> map = Map.of(
                original.toString(), List.of(PersonalNote.create(idOriginal, NoteScope.LINE, null, "n", List.of())));
        assertNull(
                NoteKeys.findKeyByIdentity(map, FileIdentity.of(copy), ON_DISK),
                "the original is still on disk — this is a copy, not a rename");
    }

    /** The case the re-key exists for: renamed outside Editora, so the old path is gone. */
    @Test
    void aContentMatchIsTrustedOnceTheOriginalIsGone(@TempDir Path tmp) throws IOException {
        Path original = Files.writeString(tmp.resolve("old-name.ts"), "export const x = 1;\n");
        FileIdentity idOriginal = FileIdentity.of(original);
        Map<String, List<PersonalNote>> map = Map.of(
                original.toString(), List.of(PersonalNote.create(idOriginal, NoteScope.LINE, null, "n", List.of())));
        Path renamed = tmp.resolve("new-name.ts");
        Files.move(original, renamed);
        assertEquals(
                original.toString(),
                NoteKeys.findKeyByIdentity(map, FileIdentity.of(renamed), ON_DISK),
                "the old path is gone and the bytes match — a rename; the notes must follow");
    }

    /**
     * Restoring notes asks this on every file open whenever any note exists, and hashing reads the whole file
     * (up to 5 MB) on the FX thread. The hash is needed only to recognise a rename: a stored note whose file is
     * gone and was the same size.
     */
    @Test
    void theContentHashIsComputedOnlyForAGoneFileOfTheSameSize(@TempDir Path tmp) throws IOException {
        Path annotated = Files.writeString(tmp.resolve("annotated.ts"), "export const a = 1;\n");
        Path opened = Files.writeString(tmp.resolve("opened.ts"), "export const b = 22;\n");
        Map<String, List<PersonalNote>> map = new LinkedHashMap<>();
        map.put(
                annotated.toString(),
                List.of(PersonalNote.create(FileIdentity.of(annotated), NoteScope.LINE, null, "n", List.of())));
        AtomicInteger hashed = new AtomicInteger();
        Supplier<String> hash = () -> {
            hashed.incrementAndGet();
            return FileIdentity.hashOf(opened);
        };

        assertNull(NoteKeys.findKeyByIdentity(map, FileIdentity.unhashed(opened), hash, ON_DISK));
        assertEquals(0, hashed.get(), "the annotated file is still on disk: no rename to look for");

        Path renamed = tmp.resolve("renamed.ts");
        Files.move(annotated, renamed);
        assertNull(NoteKeys.findKeyByIdentity(map, FileIdentity.unhashed(opened), hash, ON_DISK));
        assertEquals(0, hashed.get(), "gone, but a different size: these cannot be the same bytes");

        Supplier<String> renamedHash = () -> {
            hashed.incrementAndGet();
            return FileIdentity.hashOf(renamed);
        };
        assertEquals(
                annotated.toString(),
                NoteKeys.findKeyByIdentity(map, FileIdentity.unhashed(renamed), renamedHash, ON_DISK),
                "gone and the same size: hashed, matched, a rename");
        assertEquals(1, hashed.get());
        assertEquals(FileIdentity.of(renamed).hash(), FileIdentity.hashOf(renamed));
        assertEquals(FileIdentity.of(renamed), FileIdentity.unhashed(renamed).withHash(FileIdentity.hashOf(renamed)));
    }
}
