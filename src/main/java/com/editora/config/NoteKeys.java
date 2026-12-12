package com.editora.config;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;

import com.editora.io.FileIdentity;
import org.jspecify.annotations.Nullable;

/** Finds the notes of a file that was renamed or moved outside Editora, by its {@link FileIdentity}. Pure. */
public final class NoteKeys {

    private NoteKeys() {}

    /**
     * The bucket key holding the notes that belong to {@code id}'s file, when it is keyed under a different
     * path — i.e. the file was renamed or moved outside Editora. Returns {@code null} for a null {@code id}
     * or no match. The caller re-keys the notes onto the new path, so a wrong answer here <b>moves a note
     * off the file it was written on</b>.
     *
     * <p>A canonical-path match is identity. A <b>content-hash match is not</b>: two files can hold the same
     * bytes without being the same file — a {@code cp config.yaml config.backup.yaml}, a duplicated
     * {@code LICENSE}, the boilerplate {@code index.ts} in each package of a monorepo. Accepting it meant
     * merely *opening* such a file moved the other file's notes onto it and deleted them from the original.
     * So a hash match is only trusted when the candidate's own file is <b>gone</b> from disk, which is what
     * a rename actually looks like; {@code stillExists} decides that (injected so this stays pure).
     */
    public static @Nullable String findKeyByIdentity(
            Map<String, List<PersonalNote>> map, FileIdentity id, Predicate<String> stillExists) {
        return findKeyByIdentity(map, id, id == null ? () -> "" : id::hash, stillExists);
    }

    /**
     * As {@link #findKeyByIdentity(Map, FileIdentity, Predicate)}, with {@code id}'s content hash asked of
     * {@code hash} (at most once) instead of read from {@code id}. Hashing reads the whole file, and almost every
     * lookup — a file opened while notes exist for others — never needs it: it is asked for only when a stored
     * note's file is gone and had the same size (equal bytes have equal sizes) and a hash to compare with.
     */
    public static @Nullable String findKeyByIdentity(
            Map<String, List<PersonalNote>> map,
            FileIdentity id,
            Supplier<String> hash,
            Predicate<String> stillExists) {
        if (id == null) {
            return null;
        }
        String hashCandidate = null;
        String ours = null;
        for (var entry : map.entrySet()) {
            for (PersonalNote n : entry.getValue()) {
                FileIdentity theirs = n.file();
                if (theirs == null) {
                    continue;
                }
                if (!theirs.canonicalPath().isBlank() && theirs.canonicalPath().equals(id.canonicalPath())) {
                    return entry.getKey(); // the same file — no ambiguity
                }
                if (hashCandidate == null
                        && !theirs.hash().isBlank()
                        && theirs.size() == id.size()
                        && !stillExists.test(theirs.canonicalPath())
                        && !stillExists.test(theirs.path())) {
                    if (ours == null) {
                        String computed = hash.get();
                        ours = computed == null ? "" : computed;
                    }
                    if (!ours.isBlank() && ours.equals(theirs.hash())) {
                        hashCandidate = entry.getKey(); // same bytes AND the original is gone ⇒ a rename
                    }
                }
            }
        }
        return hashCandidate;
    }
}
