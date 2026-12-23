package com.editora.lsp;

import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.WorkspaceFoldersOptions;
import org.jspecify.annotations.Nullable;

/**
 * Multi-root {@code workspaceFolders}: which language servers may serve several roots of one window from one
 * process, and the pure decisions around it. A server that says it takes workspace-folder changes
 * ({@code workspace.workspaceFolders.supported} with {@code changeNotifications}, or a dynamic registration of
 * {@code workspace/didChangeWorkspaceFolders}) is told about a second root with
 * {@code workspace/didChangeWorkspaceFolders} instead of a second process being started; see
 * {@code docs/subsystems/lsp-and-dap.md}, "Multi-root: one process, several workspace folders".
 */
final class MultiRootFolders {

    private MultiRootFolders() {}

    /** The JVM system property that turns multi-root sessions off ({@code -Deditora.lsp.multiRoot=false}). */
    static final String KILL_SWITCH = "editora.lsp.multiRoot";

    private static final String PYTHON_SERVER_ID = "python";

    /** The method a server registers dynamically to hear workspace-folder changes. */
    static final String DID_CHANGE_FOLDERS = "workspace/didChangeWorkspaceFolders";

    /**
     * Servers kept one per root whatever they advertise, because what they start with depends on the root and a
     * notification cannot change it: jdtls (a {@code -data} workspace per root, shared across windows, the build
     * import gated by the root's trust), lemminx and the pom server (per-root trust, catalogs and Maven
     * workspace), the HTML server (a site root's settings), bash-language-server (per-root analysis limits; it
     * shares one loose-files root already), typescript-language-server and astro-ls (the TypeScript SDK and
     * tsserver are chosen from the root's own {@code node_modules} when it is trusted), and the Spring Boot server
     * (started with {@code -Dspring.boot.ls.project.dir} set to its root: it models that project, not the folders it is
     * sent).
     */
    private static final Set<String> ONE_PER_ROOT = Set.of(
            LspServerRegistry.JAVA_SERVER_ID,
            LspServerRegistry.MAVEN_POM_SERVER_ID,
            XmlServerSettings.SERVER_ID,
            HtmlServerSettings.SERVER_ID,
            "bash",
            TypeScriptServer.SERVER_ID,
            ServerInitOptions.ASTRO_SERVER_ID,
            SpringBootServer.SERVER_ID);

    /** Whether the kill switch leaves multi-root sessions on (the default). */
    static boolean enabledByDefault() {
        return !"false".equalsIgnoreCase(System.getProperty(KILL_SWITCH, "true").strip());
    }

    /** Whether {@code serverId} may serve several roots from one process at all (its capability decides the rest). */
    static boolean eligible(@Nullable String serverId) {
        return serverId != null && !ONE_PER_ROOT.contains(serverId);
    }

    /**
     * Whether {@code root} may be one more folder of a {@code serverId} server that has {@code folders}. A Python
     * root inside another, or around one, may not: Pyright runs a program per folder, the outer one's takes in the
     * inner folder's files too, and both publish for them, so a package only the inner root's virtual environment
     * has ends as an unresolved import. Its {@code python.analysis.exclude} cannot keep them apart: a project's
     * {@code pyrightconfig.json} switches it off. Side by side they never share a file. Pure.
     */
    static boolean mayShare(String serverId, List<Path> folders, Path root) {
        if (!PYTHON_SERVER_ID.equals(serverId)) {
            return true;
        }
        Path at = root.toAbsolutePath().normalize();
        for (Path folder : folders) {
            Path f = folder.toAbsolutePath().normalize();
            if (at.startsWith(f) || f.startsWith(at)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Whether {@code capabilities} say the server takes {@code workspace/didChangeWorkspaceFolders}: folders
     * {@code supported}, and {@code changeNotifications} {@code true} or a registration id (the server then
     * registers it itself). Pure.
     */
    static boolean supportsChanges(@Nullable ServerCapabilities capabilities) {
        if (capabilities == null || capabilities.getWorkspace() == null) {
            return false;
        }
        WorkspaceFoldersOptions folders = capabilities.getWorkspace().getWorkspaceFolders();
        if (folders == null || !Boolean.TRUE.equals(folders.getSupported())) {
            return false;
        }
        var changes = folders.getChangeNotifications();
        if (changes == null) {
            return false;
        }
        return changes.isRight()
                ? Boolean.TRUE.equals(changes.getRight())
                : changes.getLeft() != null && !changes.getLeft().isBlank();
    }

    /** The deepest of {@code folders} that holds {@code file} (path-component containment), or null. Pure. */
    static @Nullable Path deepestHolding(List<Path> folders, @Nullable Path file) {
        if (file == null) {
            return null;
        }
        Path at = file.toAbsolutePath().normalize();
        Path best = null; // the folder as the caller holds it, so it matches their keys on every OS
        int bestDepth = -1;
        for (Path folder : folders) {
            Path f = folder.toAbsolutePath().normalize();
            if (at.startsWith(f) && f.getNameCount() > bestDepth) {
                best = folder;
                bestDepth = f.getNameCount();
            }
        }
        return best;
    }

    /** {@code uri} (a {@code file:} URI) as a path, or null when it is not one. Pure. */
    static @Nullable Path pathOf(@Nullable String uri) {
        if (uri == null || !uri.startsWith("file:")) {
            return null;
        }
        try {
            return Path.of(URI.create(uri));
        } catch (IllegalArgumentException | java.nio.file.FileSystemNotFoundException e) {
            return null;
        }
    }
}
