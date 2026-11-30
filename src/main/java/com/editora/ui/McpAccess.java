package com.editora.ui;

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
 *       is already open in the window. A window with no project opens nothing new.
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
     * Editora's tools, and the safety nets an edit relies on (read-only, Local History, crash recovery, admin save,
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
            "view.toggleAdminSave",
            "file.saveAsAdmin",
            "remote.toggleExecution",
            "view.toggleMarkdownRemoteImages");

    /**
     * Why an MCP client may not run command {@code id}, or null. A prompt-injected agent with the MCP token
     * could otherwise turn plugins on (re-arming every earlier consent at the next launch), turn off the
     * registry signature check, install or remove plugins, trust a folder's settings, or turn off the asking that
     * guards its own edits and commands ({@link #SAFETY_COMMANDS}) — each a security decision that is the user's
     * alone, made in Settings or the palette.
     */
    static @Nullable String commandRefusal(String id) {
        if (id == null) {
            return null;
        }
        boolean security = id.equals("view.togglePlugins")
                || id.startsWith("plugins.")
                || id.toLowerCase(Locale.ROOT).contains("trust");
        if (security) {
            return "Refused: " + id + " changes a security setting (plugins or trust), which is not done on an MCP"
                    + " client's behalf. Ask the user to run it.";
        }
        if (SAFETY_COMMANDS.contains(id) || id.startsWith("mcp.toggle")) {
            return "Refused: " + id + " changes what an agent may do without asking (approval, MCP or a safety"
                    + " net), which is not done on an MCP client's behalf. Ask the user to run it.";
        }
        return null;
    }
}
