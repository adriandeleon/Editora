package com.editora.config;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.editora.io.PathKeys;
import com.editora.vfs.Vfs;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.jspecify.annotations.Nullable;

/**
 * The persisted set of <b>trusted workspace roots</b> (in {@code trusted-folders.json}) — folders whose
 * repo-shipped build wrapper ({@code ./mvnw}, {@code ./gradlew}) the user has agreed may execute with their
 * privileges. A folder is <b>untrusted by default</b>: only paths explicitly recorded {@code true} here are
 * trusted, so a fresh install, a corrupt file (which
 * {@link com.editora.config.migration.ConfigMigrations#readVersioned} fails open to defaults on), and a repo
 * cloned five minutes ago all land on the safe answer. Schema-versioned via
 * {@link com.editora.config.migration.ConfigSchema#TRUST}.
 *
 * <p>Trust is <b>inherited by subfolders</b>, the VS Code semantic: trusting {@code ~/src/app} covers the
 * Gradle build root at {@code ~/src/app/server}, so a multi-module repo asks once rather than once per
 * module. Containment is decided on {@link Path} components, never on the key strings — {@code ~/src/app2}
 * merely <em>starts with</em> the string {@code ~/src/app} and must not inherit its trust.
 *
 * <p>A remote (SFTP) folder is keyed by its {@code sftp://} URI, host included, and is only ever matched
 * against folders on that same connection.
 *
 * <p>Keys are canonical (symlink-resolved) absolute paths, so the same folder reached through a symlink is
 * one entry rather than two, and a symlink cannot be used to present an untrusted folder under a trusted
 * name.
 *
 * <p>{@link #worktreeSetups} keeps, per project, the fingerprint of the {@code .editora/worktree.json} whose
 * commands the user agreed the ADE may run in that project's new worktrees (docs/ade-worktrees.md, "Worktree
 * setup"). Trust alone does not run them: a file not yet approved, or changed since, is shown and asked about once.
 * Revoking a folder's trust forgets its approval too.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class TrustStore {

    /** v2: + {@link #worktreeSetups}. */
    public static final int SCHEMA_VERSION = 2;

    public int schemaVersion = SCHEMA_VERSION;

    /** Canonical absolute folder path → trusted. An absent path ⇒ untrusted. */
    public Map<String, Boolean> roots = new LinkedHashMap<>();

    /**
     * Project folder (stored as {@link #roots} keys are) → the SHA-256 of the {@code .editora/worktree.json} the user
     * approved for it. An absent project ⇒ nothing approved: its file is shown and asked about before anything in it
     * runs.
     */
    public Map<String, String> worktreeSetups = new LinkedHashMap<>();

    /**
     * The roots as trust was last loaded or saved, for threads other than the one that changes {@link #roots} (the
     * FX thread): Git's background commands ask on their own threads ({@code RepoFilters}).
     */
    private static volatile Map<String, Boolean> published = Map.of();

    /** {@link #worktreeSetups} as last loaded or saved, for the threads a worktree's teardown runs on. */
    private static volatile Map<String, String> publishedSetups = Map.of();

    /** Makes {@code store}'s roots the ones {@link #trustedNow} answers from: called as trust is loaded or saved. */
    public static void publish(TrustStore store) {
        Map<String, Boolean> copy = new LinkedHashMap<>();
        store.roots.forEach((k, v) -> {
            if (k != null && v != null) {
                copy.put(k, v);
            }
        });
        published = Collections.unmodifiableMap(copy);
        Map<String, String> setups = new LinkedHashMap<>();
        store.worktreeSetups.forEach((k, v) -> {
            if (k != null && v != null) {
                setups.put(k, v);
            }
        });
        publishedSetups = Collections.unmodifiableMap(setups);
    }

    /**
     * The fingerprint of the worktree setup file approved for {@code project} when trust was last loaded or saved, as
     * {@link #approvedWorktreeSetup} answers it: safe on any thread. Null when none is.
     */
    public static @Nullable String approvedWorktreeSetupNow(@Nullable Path project) {
        if (project == null) {
            return null;
        }
        TrustStore copy = new TrustStore();
        copy.worktreeSetups = new LinkedHashMap<>(publishedSetups);
        return copy.approvedWorktreeSetup(project);
    }

    /**
     * Whether {@code root} was trusted when trust was last loaded or saved, as {@link #isTrusted} answers it: safe
     * on any thread. Every change of trust is saved at once (a security decision must survive a crash).
     */
    public static boolean trustedNow(@Nullable Path root) {
        if (root == null) {
            return false;
        }
        TrustStore copy = new TrustStore();
        copy.roots = new LinkedHashMap<>(published);
        return copy.isTrusted(root);
    }

    /**
     * Whether {@code root} may run a repo-shipped wrapper: true when it, or any ancestor of it, is explicitly
     * trusted. A null path is never trusted.
     */
    public boolean isTrusted(Path root) {
        if (root == null) {
            return false;
        }
        Path key = PathKeys.canonical(root);
        for (Map.Entry<String, Boolean> e : roots.entrySet()) {
            if (!Boolean.TRUE.equals(e.getValue())) {
                continue;
            }
            Path trusted = parse(e.getKey());
            // The key as the folder resolves now: one trusted on the FX thread before its real path was known is
            // stored as it was spelled (canonical never looks there), and on macOS a temp folder's /var/… spelling
            // resolves to /private/var/… — every environment in a folder trusted that way was held back.
            trusted = trusted == null ? null : PathKeys.canonical(trusted);
            // Same filesystem only: a trusted local /srv/app says nothing about /srv/app on a server, and
            // paths of two providers cannot be compared at all.
            if (trusted != null && trusted.getFileSystem() == key.getFileSystem() && key.startsWith(trusted)) {
                return true;
            }
        }
        return false;
    }

    /** Records {@code root} (canonicalized) as trusted. */
    public void trust(Path root) {
        if (root != null) {
            roots.put(key(root), true);
        }
    }

    /**
     * Drops every explicit entry for {@code root}, and the worktree setup approved for it, whichever spelling they
     * are stored under. Note an ancestor's trust, if any, still covers it.
     *
     * <p>A folder trusted on the FX thread before its real path was known is stored as it was spelled, and
     * {@link #isTrusted} resolves that entry as it reads it. Removing only the resolved key left such an entry, and
     * the folder stayed trusted after it was revoked.
     */
    public void revoke(@Nullable Path root) {
        if (root != null) {
            roots.keySet().removeIf(stored -> names(stored, root));
            worktreeSetups.keySet().removeIf(stored -> names(stored, root));
        }
    }

    /**
     * {@link #revoke} for an entry as {@link #trustedRoots} lists it. A folder on a host is listed by its
     * {@code sftp://} URI, which is no path here, and names none at all while the host is not connected: the entry
     * itself goes either way.
     */
    public void revokeStored(String stored) {
        roots.remove(stored);
        worktreeSetups.remove(stored);
        revoke(parse(stored)); // and the same folder's entries under another spelling
    }

    /** Whether the {@code stored} key is {@code root} itself (not a folder above it), as spelled or as resolved. */
    private static boolean names(String stored, Path root) {
        String key = key(root);
        if (stored.equals(key) || stored.equals(Vfs.toStorableString(root))) {
            return true;
        }
        Path entry = parse(stored);
        return entry != null && key(entry).equals(key);
    }

    /** Drops every entry, and every worktree setup approved. */
    public void revokeAll() {
        roots.clear();
        worktreeSetups.clear();
    }

    /**
     * The fingerprint of the {@code .editora/worktree.json} approved for {@code project}, or null when none is. Only
     * the project's own entry counts: an approval is of one file, never inherited by a folder inside it. It counts
     * whichever way the project was spelled when it was approved ({@link #revoke}); of two, the later one does.
     */
    public @Nullable String approvedWorktreeSetup(Path project) {
        if (project == null) {
            return null;
        }
        String approved = null;
        for (Map.Entry<String, String> e : worktreeSetups.entrySet()) {
            if (e.getValue() != null && names(e.getKey(), project)) {
                approved = e.getValue();
            }
        }
        return approved;
    }

    /** Records that the commands of {@code project}'s worktree setup file with {@code fingerprint} may run. */
    public void approveWorktreeSetup(Path project, String fingerprint) {
        if (project != null && fingerprint != null && !fingerprint.isBlank()) {
            // One entry per project, and the newest last: the last one is what approvedWorktreeSetup answers.
            worktreeSetups.keySet().removeIf(stored -> names(stored, project));
            worktreeSetups.put(key(project), fingerprint);
        }
    }

    /** The explicitly-trusted paths, in the order they were trusted — for the Settings list. */
    public List<String> trustedRoots() {
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, Boolean> e : roots.entrySet()) {
            if (Boolean.TRUE.equals(e.getValue())) {
                out.add(e.getKey());
            }
        }
        return out;
    }

    /**
     * The stored form of {@code root}: the canonical path for a local folder (as it always was), the
     * {@code sftp://} URI for a remote one. A remote folder's bare path would be indistinguishable from the
     * local folder of the same name, and trusting one would trust the other.
     */
    private static String key(Path root) {
        return Vfs.toStorableString(PathKeys.canonical(root));
    }

    private static @Nullable Path parse(String key) {
        try {
            return Vfs.parseStorable(key); // null for a remote folder whose host is not connected
        } catch (InvalidPathException e) {
            return null; // a key written by another OS — never matches, never throws
        }
    }
}
