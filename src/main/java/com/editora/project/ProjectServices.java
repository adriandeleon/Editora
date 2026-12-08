package com.editora.project;

import java.nio.file.Path;
import java.util.function.Supplier;

import com.editora.git.GitService;
import com.editora.process.CommandLog;
import org.jspecify.annotations.Nullable;

/**
 * The services of one canonical project folder, shared by every holder of a lease on it
 * ({@link ProjectServicesRegistry}): an IDE window on the folder and the ADE's agent sessions working there. Each part
 * is built the first time it is asked for, so a lease costs nothing until a tool needs a part.
 *
 * <p><b>Git.</b> {@link #git()} is one {@code GitService} for the folder. Its command log is a
 * {@link CommandLogMulticast}: a holder that shows commands subscribes with {@link #subscribeGitLog}, and never calls
 * {@code GitService.setCommandLog} or {@code shutdown} on it — only {@link #close} stops it. Its "latest call wins"
 * methods ({@code refresh}, {@code refreshDiff}, the log and blame reads, auto-fetch) supersede each other per
 * service, so they belong to the folder's one IDE window ({@code WindowManager} keeps one window per project); a
 * windowless holder uses the calls that answer each caller ({@code status}, {@code diff}, …).
 *
 * <p>Thread-safe: parts are built under this object's lock.
 */
public final class ProjectServices {

    private final Path root;
    private final Supplier<GitService> gitFactory;
    private final CommandLogMulticast gitLog = new CommandLogMulticast();

    private @Nullable GitService git;
    private boolean closed;

    /** The services of {@code root}, a canonical folder ({@link ProjectServicesRegistry#key}). */
    ProjectServices(Path root, Supplier<GitService> gitFactory) {
        this.root = root;
        this.gitFactory = gitFactory;
    }

    /** The canonical folder these services are for: the registry's key. */
    public Path root() {
        return root;
    }

    /**
     * The folder's {@code GitService}, built on first use. Its calls take the repository root each time, so it also
     * answers for files outside the folder, as a window's own service did.
     *
     * @throws IllegalStateException once the set is closed
     */
    public synchronized GitService git() {
        if (closed) {
            throw new IllegalStateException("Project services closed: " + root);
        }
        GitService service = git;
        if (service == null) {
            service = gitFactory.get();
            service.setCommandLog(gitLog);
            git = service;
        }
        return service;
    }

    /** The Git service if one was built, without building it. */
    synchronized @Nullable GitService gitIfBuilt() {
        return git;
    }

    /**
     * Adds {@code log} to the Git command-log multicast: it gets every user command the folder's Git service runs,
     * whoever started it. Running the returned handle removes it.
     */
    public Runnable subscribeGitLog(CommandLog log) {
        return gitLog.subscribe(log);
    }

    /** The multicast the folder's Git service logs to (tests). */
    CommandLogMulticast gitLogForTest() {
        return gitLog;
    }

    /** Whether {@link #close} ran. */
    public synchronized boolean isClosed() {
        return closed;
    }

    /**
     * Stops every part that was built. Called by the registry once the last lease has been gone for
     * {@link ProjectServicesRegistry#IDLE_CLOSE}; a holder never calls it.
     */
    synchronized void close() {
        if (closed) {
            return;
        }
        closed = true;
        GitService service = git;
        git = null;
        if (service != null) {
            service.shutdown();
        }
    }
}
