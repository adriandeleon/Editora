package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import com.editora.config.SharedConfig;
import com.editora.git.GitService;
import com.editora.lsp.LspManager;
import com.editora.project.HeadlessLsp;
import com.editora.project.ProjectDiagnostics;
import com.editora.project.ProjectServices;
import com.editora.testkit.Await;

/**
 * A Java folder no window has, with a real jdtls behind its {@link WindowlessMcpBridge}: the bridge an ADE session
 * folder's agents get, here for the refactoring benchmark ({@code harness/RefactorBenchProbeFxTest}). Local History and
 * the jdtls workspace live under {@code configDir}, so nothing of the user's is touched. The folder is trusted, as a
 * project its user opened would be, so jdtls imports its build.
 */
public final class JdtlsBenchFolder implements AutoCloseable {

    private final WindowlessMcpBridge bridge;
    /** The managers the folder's services built: closed with the folder, which stops jdtls. */
    private final List<LspManager> built;

    private JdtlsBenchFolder(WindowlessMcpBridge bridge, List<LspManager> built) {
        this.bridge = bridge;
        this.built = built;
    }

    /** Where a jdtls is installed here: Editora's own copy first, then the usual places; {@code ""} when none. */
    public static String jdtls() {
        String home = System.getProperty("user.home");
        for (String candidate : List.of(
                home + "/.editora/plugins/lsp/java/bin/jdtls",
                home + "/.editora-dev/plugins/lsp/java/bin/jdtls",
                "/opt/homebrew/bin/jdtls",
                "/usr/local/bin/jdtls")) {
            if (Files.isExecutable(Path.of(candidate))) {
                return candidate;
            }
        }
        return "";
    }

    /** The folder {@code root} (canonical) with its bridge; the FX toolkit is started if it was not. */
    public static JdtlsBenchFolder open(Path root, Path configDir) throws Exception {
        FxTestSupport.bootToolkit();
        String jdtls = jdtls();
        if (jdtls.isBlank()) {
            throw new IllegalStateException("No jdtls installed");
        }
        SharedConfig shared = new SharedConfig(Files.createDirectories(configDir), false);
        Path workspaces = Files.createDirectories(configDir.resolve("jdtls-workspaces"));
        List<LspManager> built = new CopyOnWriteArrayList<>();
        HeadlessLsp lsp = new HeadlessLsp() {
            @Override
            public LspManager build(Path folder, ProjectDiagnostics diagnostics) {
                LspManager m = new LspManager(diagnostics::accept, (type, message) -> {});
                m.setFolderTrust(f -> true);
                m.setJdtlsWorkspaceBase(workspaces);
                m.setOpenDocumentDiagnosticsOnly(true);
                m.configure(true, Map.of("java", jdtls));
                built.add(m);
                return m;
            }

            @Override
            public void close(LspManager manager) {
                FxTestSupport.runOnFxUnchecked(manager::close);
            }
        };
        ProjectServices services = new ProjectServices(root, GitService::new, lsp, new WindowlessWriters(shared, null));
        return new JdtlsBenchFolder(new WindowlessMcpBridge(services, shared, shared::getSettings), built);
    }

    public WindowlessMcpBridge bridge() {
        return bridge;
    }

    /**
     * Opens {@code file} on jdtls and waits until it finds {@code symbol} across the project (the import is done), then
     * closes what it opened, so an agent starts as a new chat would, with the server already up. Not timed by the
     * benchmark: a user's IDE has its server running before they ask.
     */
    public void awaitReady(Path file, String symbol, Duration limit) throws InterruptedException {
        Await.until(
                () -> {
                    bridge.openForLanguageServer(file.toString());
                    try {
                        return !bridge.workspaceSymbols(symbol).isEmpty(); // waits on jdtls up to its own limit
                    } catch (RuntimeException notYet) {
                        return false; // still starting or importing the build
                    }
                },
                "jdtls to find " + symbol + " in " + file.getParent(),
                limit);
        bridge.releaseLanguageServerFiles();
    }

    @Override
    public void close() {
        bridge.close();
        FxTestSupport.runOnFxUnchecked(() -> built.forEach(LspManager::close));
    }
}
