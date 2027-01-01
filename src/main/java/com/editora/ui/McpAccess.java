package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;

import com.editora.agent.AcpFsGuard;
import com.editora.io.PathContainment;
import com.editora.vfs.Vfs;
import org.jspecify.annotations.Nullable;

/**
 * Which files an MCP client may bring into the editor and which it may write — the MCP counterpart of
 * {@link AcpFsGuard}, which confines the ACP agent's file requests.
 *
 * <p>An MCP client works on what the user has open. {@code open_file} was the one tool that named a file by
 * path and had the editor fetch it: with nothing confining that path, a client could open
 * {@code ~/.ssh/id_rsa} and read it with {@code read_buffer}, or open {@code ~/.bashrc}, edit it and
 * {@code save_buffer} it — none of which the enable-MCP notice ("read and edit your open files") describes,
 * and all of which the agent channel already refuses. The rules:
 *
 * <ul>
 *   <li>{@code open_file} opens a file that is canonically inside the window's project folder
 *       ({@link PathContainment}: a link in the project that leads out of it is outside), or selects one that
 *       is already open in the window. A window with no project opens nothing new by this rule; for a file no
 *       window has, {@link McpWindowRouter} asks {@link #onDemand}: a file of a Git repository opens with that
 *       repository as a project, in a window the user sees.
 *   <li>No write tool ({@code edit_buffer}, {@code save_buffer}) touches a buffer whose file is in the
 *       editor's configuration directory or in version-control metadata, wherever that file is and whoever
 *       opened it: settings, keymaps, plugins and Git hooks can make the editor or Git run commands.
 *   <li>Nor one whose file is in a project's own {@code .editora/} folder (by name, anywhere on its path, links
 *       resolved): its language-server commands and shared run configurations run at the user's next Restart or
 *       Run, unasked (MCP review 2026-11-29, finding 23). Reading it stays allowed.
 * </ul>
 *
 * <p>Both answers are a message the client can read, or {@code null} when the request is allowed. Touches the
 * filesystem only to canonicalize; unit-tested against a temp directory.
 */
final class McpAccess {

    private McpAccess() {}

    /** Why {@code file} may not be opened for a client of a window whose project folder is {@code root}. */
    static @Nullable String openRefusal(@Nullable Path root, Path file, boolean alreadyOpen) {
        if (alreadyOpen) {
            return null;
        }
        if (root == null) {
            return "Refused: this window has no project open, so open_file can only select a file that is"
                    + " already open in it. Ask the user to open " + file + ".";
        }
        if (!PathContainment.isWithin(root, file)) {
            return "Refused: " + file + " is outside the project folder " + root + ". open_file opens the"
                    + " project's files; a file elsewhere has to be opened by the user.";
        }
        return null;
    }

    /**
     * What a client may have opened for it when no window has {@code file} open or in its project: the Git repository
     * that holds it ({@code repo}, opened as a project in a window of its own), or why not ({@code refusal}).
     */
    record OnDemand(@Nullable Path repo, @Nullable String refusal) {}

    /**
     * Whether {@code open_file} or {@code add_review_comment} may open {@code file} although no window has it: only a
     * local file of a Git repository, opened with that repository as its project, in a window the user sees. That is
     * what a client reviewing a checkout or worktree needs, while {@code ~/.ssh/id_rsa} or {@code ~/.bashrc} stay
     * out of its reach (see the class comment): a file in no repository, in a repository that holds the home folder
     * (a dotfiles repository would hold all of it), in version-control metadata or in the editor's configuration
     * directory is refused. Resolves links on disk: ask it off the FX thread.
     */
    static OnDemand onDemand(Path file, @Nullable Path configDir, @Nullable Path userHome) {
        if (!Vfs.isLocal(file)) {
            return refused("Refused: " + file + " is not a local file, and no window has it open. Ask the user to"
                    + " open it.");
        }
        Path real;
        try {
            real = PathContainment.realOrNearest(file.toAbsolutePath().normalize());
        } catch (IOException | RuntimeException e) {
            return refused("Refused: " + file + " cannot be read.");
        }
        Path repo = nearestRepository(real);
        if (repo == null) {
            return refused("Refused: " + file + " is in no window's project and in no Git repository. open_file"
                    + " opens a file of a Git repository by itself; a file elsewhere has to be opened by the user.");
        }
        if (userHome != null && PathContainment.isWithin(repo, userHome)) {
            return refused("Refused: the Git repository " + repo + " holds the home folder, so it is not opened on"
                    + " an MCP client's behalf. Ask the user to open " + file + ".");
        }
        if (configDir != null && PathContainment.isWithin(configDir, real)) {
            return refused("Refused: " + file + " is inside the editor's configuration directory, which is not"
                    + " opened on an MCP client's behalf.");
        }
        if (AcpFsGuard.isVcsMetadata(real)) {
            return refused("Refused: " + file + " is version-control metadata, which is not opened on an MCP"
                    + " client's behalf.");
        }
        return new OnDemand(repo, null);
    }

    private static OnDemand refused(String why) {
        return new OnDemand(null, why);
    }

    /**
     * Whether the repository {@code repo} is a checkout agents make and remove: a linked Git worktree, or one in the
     * system's temporary folder. Opened for a client, it is not added to the user's Projects list. Reads the disk: ask
     * it off the FX thread.
     */
    static boolean throwaway(Path repo) {
        return throwaway(repo, Path.of(System.getProperty("java.io.tmpdir")));
    }

    /** {@link #throwaway(Path)} with {@code temp} as the system's temporary folder. */
    static boolean throwaway(Path repo, Path temp) {
        return AdeRunningApps.worktreeRoot(repo) || PathContainment.isWithin(temp, repo);
    }

    /** The nearest folder at or above {@code path} that holds a {@code .git} (a folder, or a worktree's file). */
    static @Nullable Path nearestRepository(Path path) {
        for (Path dir = path; dir != null; dir = dir.getParent()) {
            if (Files.exists(dir.resolve(".git"), LinkOption.NOFOLLOW_LINKS)) {
                return dir;
            }
        }
        return null;
    }

    /**
     * TEST SEAM — run at each {@link #writeRefusal}, on the thread that asks; a test checks that it is never the FX
     * thread (MCP review 2026-11-29, finding 24).
     */
    static volatile @Nullable Runnable writeCheckProbe;

    /**
     * Why a client may not change or save the buffer of {@code file} ({@code null} for an untitled one). Resolves
     * links on disk for a local file: ask it on the MCP call's own thread, never on the FX thread (PERF-01, Pauta
     * 6.2.0).
     */
    static @Nullable String writeRefusal(@Nullable Path configDir, @Nullable Path file) {
        Runnable probe = writeCheckProbe;
        if (probe != null) {
            probe.run();
        }
        if (file == null) {
            return null;
        }
        if (configDir != null && Vfs.isLocal(file) && PathContainment.isWithin(configDir, file)) {
            return "Refused: " + file + " is inside the editor's configuration directory, which is not written"
                    + " on an MCP client's behalf.";
        }
        // A remote file is judged by its name alone: canonicalizing it is a network round trip.
        boolean metadata =
                Vfs.isLocal(file) ? AcpFsGuard.isVcsMetadata(file) : AcpFsGuard.hasVcsMetadataName(file.normalize());
        if (metadata) {
            return "Refused: " + file + " is version-control metadata, which is not written on an MCP client's"
                    + " behalf.";
        }
        boolean projectConfig = Vfs.isLocal(file)
                ? AcpFsGuard.isProjectConfig(file)
                : AcpFsGuard.hasProjectConfigName(file.normalize());
        if (projectConfig) {
            return "Refused: " + file + " is in a project's " + AcpFsGuard.PROJECT_CONFIG + " folder (server"
                    + " commands, run configurations, reviews), which is not written on an MCP client's behalf.";
        }
        return null;
    }

    /**
     * The commands that decide what an MCP client, or an agent, may do unasked: whether its edits and commands are
     * asked about, whether the server and the Claude Code connection run at all, whether the in-app agent gets
     * Editora's tools, and the safety nets an edit relies on (read-only, Local History, crash recovery, the kept undo history, admin save,
     * remote execution, remote images). An agent that could run one could approve itself: one {@code Run} on a
     * harmless-looking toggle, or none at all with command asking off, and its next edits land unseen
     * (MCP review 2026-11-29, finding 1). {@code mcp.forgetAllowedCommands} only makes it stricter and is not here.
     */
    static final Set<String> SAFETY_COMMANDS = Set.of(
            "mcp.toggleEditApproval",
            "mcp.toggleCommandApproval",
            "view.toggleMcp",
            "claudeIde.toggleTrial",
            "agent.toggleEditoraTools",
            "view.toggleReadOnly",
            "view.toggleLocalHistory",
            "view.toggleCrashRecovery",
            "view.toggleSavedUndoHistory",
            "view.toggleAdminSave",
            "file.saveAsAdmin",
            "remote.toggleExecution",
            "view.toggleMarkdownRemoteImages");

    /**
     * Why an MCP client may not run command {@code id}, or null. A prompt-injected agent with the MCP token
     * could otherwise turn plugins on (re-arming every earlier consent at the next launch), turn off the
     * registry signature check, install or remove plugins, trust a folder's settings, point New Spring Boot Project
     * at an Initializr of its choosing (whose project's build wrapper then runs), or turn off the asking that
     * guards its own edits and commands ({@link #SAFETY_COMMANDS}) — each a security decision that is the user's
     * alone, made in Settings or the palette.
     */
    static @Nullable String commandRefusal(String id) {
        if (id == null) {
            return null;
        }
        boolean security = id.equals("view.togglePlugins")
                || id.startsWith("plugins.")
                || id.equals("springBoot.setInitializrUrl")
                || id.toLowerCase(Locale.ROOT).contains("trust");
        if (security) {
            return "Refused: " + id + " changes a security setting (plugins, trust or where new projects come from),"
                    + " which is not done on an MCP client's behalf. Ask the user to run it.";
        }
        if (SAFETY_COMMANDS.contains(id) || id.startsWith("mcp.toggle")) {
            return "Refused: " + id + " changes what an agent may do without asking (approval, MCP or a safety"
                    + " net), which is not done on an MCP client's behalf. Ask the user to run it.";
        }
        return null;
    }
}
