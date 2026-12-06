package com.editora.lsp;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.eclipse.lsp4j.DidChangeWorkspaceFoldersParams;
import org.eclipse.lsp4j.WorkspaceFolder;
import org.eclipse.lsp4j.WorkspaceFoldersChangeEvent;
import org.jspecify.annotations.Nullable;

/**
 * The pom server's quirks (lemminx with lemminx-maven): lemminx's, plus the poms it was told to leave out of its
 * workspace, and its logged warnings written without their stacks.
 */
final class MavenPomQuirks extends LemminxQuirks {

    /** The session's own logger: what the Debug Log shows of a session stays under one name. */
    private static final Logger LOG = Logger.getLogger(LanguageServerSession.class.getName());

    /** The poms this session's lemminx-maven was told to leave out of its workspace, by wire URI. */
    private final Map<String, Path> leftOutOfWorkspace = new ConcurrentHashMap<>();

    /** Its log reaches us since E21: no stack per start. */
    @Override
    public @Nullable String loggedText(@Nullable String message) {
        return LanguageServerSession.withoutStack(message);
    }

    /**
     * Takes {@code poms} (pom files by wire URI) out of {@code session}'s server's workspace: a
     * {@code workspace/didChangeWorkspaceFolders} that removes each file, which lemminx-maven applies to every
     * workspace pom under the removed path — so to that one pom. Returns the ones newly left out: none while the
     * server is not ready, when nothing can be sent (E Gaps). They stay out for this session: lemminx-maven
     * never rebuilds a closed pom, so one put back would bring its failed build back with it.
     */
    List<Path> leaveOutOfWorkspace(LanguageServerSession session, Map<String, Path> poms) {
        if (!session.ready()) {
            return List.of();
        }
        Map<String, Path> fresh = new LinkedHashMap<>();
        poms.forEach((uri, pom) -> {
            if (!leftOutOfWorkspace.containsKey(uri)) {
                fresh.put(uri, pom);
            }
        });
        if (fresh.isEmpty()) {
            return List.of();
        }
        try {
            session.server()
                    .getWorkspaceService()
                    .didChangeWorkspaceFolders(new DidChangeWorkspaceFoldersParams(new WorkspaceFoldersChangeEvent(
                            List.of(),
                            fresh.keySet().stream()
                                    .map(u -> new WorkspaceFolder(u, u.substring(u.lastIndexOf('/') + 1)))
                                    .toList())));
        } catch (RuntimeException e) {
            LOG.log(Level.FINE, "didChangeWorkspaceFolders failed", e);
            return List.of();
        }
        leftOutOfWorkspace.putAll(fresh);
        return List.copyOf(fresh.values());
    }

    /** Whether {@code uri} (a wire URI) was left out of the workspace ({@link #leaveOutOfWorkspace}). */
    boolean leftOutOfWorkspace(String uri) {
        return leftOutOfWorkspace.containsKey(uri);
    }

    /** Every pom left out of the workspace ({@link #leaveOutOfWorkspace}). */
    List<Path> leftOutOfWorkspace() {
        return List.copyOf(leftOutOfWorkspace.values());
    }
}
