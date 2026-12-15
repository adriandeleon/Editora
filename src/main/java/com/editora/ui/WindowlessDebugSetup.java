package com.editora.ui;

import java.nio.file.Path;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import com.editora.config.Settings;
import com.editora.config.SharedConfig;
import com.editora.dap.DapManager;
import com.editora.dap.JavaDebugSettings;
import com.editora.dap.PythonTemplates;
import com.editora.project.FolderBreakpoints;
import com.editora.project.FolderDebugger;
import com.editora.project.ProjectServices;
import com.editora.project.ProjectServicesRegistry;
import org.jspecify.annotations.Nullable;

/**
 * The app's parts of a folder's debugger with no window (docs/ade-debugger.md §2a): each session's {@link DapManager}
 * on the folder's headless language-server manager, configured from the Debugging settings as a window's {@code
 * DebugCoordinator.applySupport} configures its own; the folder's breakpoints in the app's store; and the lease that
 * keeps the folder's services open while a session lives. Settings changed while a debugger lives reach its next
 * session.
 *
 * <p>Left to the IDE in v1 (§2i): a program run in a terminal, subprocess sessions, a trusted project's own debugger
 * paths, and the exception filters a window keeps per language.
 */
final class WindowlessDebugSetup implements ProjectServices.DebuggerFactory {

    private final SharedConfig shared;
    private final Supplier<ProjectServicesRegistry> registry;
    private final Consumer<MarkMerge.Change> broadcast;
    private final Function<Consumer<MarkMerge.Change>, Runnable> listen;

    /**
     * @param shared the app's settings and breakpoint store
     * @param registry the app's project services, for the debugger's own lease
     * @param broadcast tells every IDE window that a file's breakpoints changed
     * @param listen adds a listener to that broadcast; the handle removes it
     */
    WindowlessDebugSetup(
            SharedConfig shared,
            Supplier<ProjectServicesRegistry> registry,
            Consumer<MarkMerge.Change> broadcast,
            Function<Consumer<MarkMerge.Change>, Runnable> listen) {
        this.shared = shared;
        this.registry = registry;
        this.broadcast = broadcast;
        this.listen = listen;
    }

    @Override
    public FolderDebugger.Setup build(ProjectServices services) {
        Path root = services.root();
        StoreBreakpoints breakpoints = new StoreBreakpoints(root, shared, broadcast, listen);
        return new FolderDebugger.Setup() {
            /** Every session's manager shares its settings and what detection found (FX thread). */
            private @Nullable DapManager template;

            @Override
            public DapManager manager() {
                DapManager first = template;
                if (first == null) {
                    first = new DapManager(services.lsp());
                    configure(first, shared.getSettings());
                    template = first;
                }
                DapManager session = first.newSession();
                session.setStepFilters(shared.getSettings().getDebugStepFilterList());
                return session;
            }

            @Override
            public FolderBreakpoints breakpoints() {
                return breakpoints;
            }

            @Override
            public AutoCloseable keepAlive() {
                return registry.get().acquire(root, "debug");
            }
        };
    }

    /** {@code dap}'s shared settings, from the Debugging settings (the parts §2i does not leave to the IDE). */
    static void configure(DapManager dap, Settings s) {
        boolean on = s.isDebugSupport();
        dap.configure(
                on,
                s.getJavaDebugPluginPath(),
                s.isPythonDebugEnabled(),
                s.getPythonDebugCommand(),
                s.isJsDebugEnabled(),
                s.getJsDebugPath());
        dap.setProgramConsole(s.isDebugProgramConsole()); // never in a terminal: the ADE has no program terminal
        dap.setPythonSubprocesses(false); // a subprocess session needs the IDE's Debug window (§2i)
        dap.setPythonTemplates(PythonTemplates.Mode.of(s.getDebugPythonTemplates()));
        dap.setEvaluationTimeLimit(s.getDebugEvaluationTimeLimit());
        dap.setNodePath(s.getNodePath());
        dap.setJavaDebugSettings(new JavaDebugSettings(
                s.isDebugStepFilters(),
                s.isDebugShowStatics(),
                JavaDebugSettings.parseExceptionTypes(s.getDebugExceptionTypes()),
                s.isDebugShowToString(),
                s.isDebugSuspendAllThreads()));
    }
}
