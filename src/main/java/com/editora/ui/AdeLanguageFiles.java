package com.editora.ui;

import java.nio.file.Path;
import java.util.List;

import com.editora.config.SharedConfig;
import com.editora.mcp.McpBridge;
import com.editora.project.ProjectServicesRegistry;
import org.jspecify.annotations.Nullable;

/**
 * A folder's files on its own language servers, for a diagnostics check (C4): a windowless bridge on a lease of the
 * folder's services, so a server starts only for the check and goes idle after it. A hunk under review asks it too, for
 * what it declares and who uses that (C7). Off the FX thread.
 */
final class AdeLanguageFiles implements AdeHunkInspector.Files {

    private final ProjectServicesRegistry.Lease lease;
    private final WindowlessMcpBridge bridge;

    private AdeLanguageFiles(ProjectServicesRegistry.Lease lease, WindowlessMcpBridge bridge) {
        this.lease = lease;
        this.bridge = bridge;
    }

    /** {@code folder}'s; null while Settings have language servers off. */
    static @Nullable AdeLanguageFiles of(WindowManager windows, SharedConfig shared, Path folder) {
        if (!shared.getSettings().isLspSupport()) {
            return null;
        }
        ProjectServicesRegistry.Lease lease = windows.projectServices().acquire(folder, "ade-check:" + folder);
        return new AdeLanguageFiles(lease, windows.windowlessBridgeOf(lease.services()));
    }

    @Override
    public AdeDiagnosticsCheck.@Nullable Asked ask(Path file) {
        return bridge.askAsOnDisk(file);
    }

    @Override
    public List<McpBridge.Diagnostic> problems(Path file) {
        return bridge.getDiagnostics(file.toString());
    }

    @Override
    public List<McpBridge.Symbol> symbols(Path file) {
        return bridge.documentSymbols(file.toString());
    }

    @Override
    public List<McpBridge.Location> references(Path file, int line, int column) {
        return bridge.navigate(file.toString(), line, column, true);
    }

    @Override
    public void close() {
        bridge.close();
        lease.close();
    }
}
