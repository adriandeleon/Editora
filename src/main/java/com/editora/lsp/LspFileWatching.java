package com.editora.lsp;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;

import javafx.application.Platform;

import com.editora.lsp.LspManager.WatchedFile;
import com.editora.lsp.LspManager.WatchedKind;
import com.editora.process.ExecTargets;
import org.eclipse.lsp4j.FileChangeType;
import org.eclipse.lsp4j.FileEvent;
import org.eclipse.lsp4j.TextDocumentIdentifier;

/**
 * File changes made outside the editor, on their way to the servers, for {@link LspManager}: the watchers of local
 * server roots and the scanners of remote ones, {@code workspace/didChangeWatchedFiles} to every session whose root
 * holds a change, lemminx told of an open grammar rewritten on disk, and jdtls given the project style again when
 * a file it is read from changes (#677).
 */
final class LspFileWatching {

    private final LspManager m;

    LspFileWatching(LspManager m) {
        this.m = m;
    }

    /** Root → its watcher; at most {@link #MAX_ROOT_WATCHERS}, closed with the manager. */
    private final Map<Path, RootWatcher> rootWatchers = new ConcurrentHashMap<>();

    static final int MAX_ROOT_WATCHERS = 8;

    /**
     * The grammar files lemminx registers to be told of ({@code **}{@code /*.xsd}, {@code *.dtd}, {@code *.rng},
     * {@code *.rnc}), plus the DTD fragments it reads ({@code .ent}, {@code .mod}).
     */
    private static final Set<String> XML_GRAMMAR_EXTENSIONS = Set.of("xsd", "dtd", "rng", "rnc", "ent", "mod");

    /** Whether a file is one an XML server revalidates its documents against when it changes. */
    static boolean xmlGrammarFile(Path file) {
        Path name = file.getFileName();
        String n = name == null ? "" : name.toString();
        int dot = n.lastIndexOf('.');
        return dot > 0 && XML_GRAMMAR_EXTENSIONS.contains(n.substring(dot + 1).toLowerCase(Locale.ROOT));
    }

    /** The build files jdtls updates a project's configuration from when told they changed. */
    private static final Set<String> JAVA_BUILD_FILES =
            Set.of("pom.xml", "build.gradle", "build.gradle.kts", "settings.gradle", "settings.gradle.kts");

    /**
     * Whether a file is one a server rebuilds its model from when it changes: an XML grammar or a
     * Java build file.
     */
    static boolean modelFile(Path file) {
        Path name = file.getFileName();
        return xmlGrammarFile(file) || (name != null && JAVA_BUILD_FILES.contains(name.toString()));
    }

    /**
     * Starts watching a local server's {@code root}, the whole tree, when nothing watches it yet (any thread). The
     * Project panel watches only the folders it shows expanded, so a file changed by git, a terminal or another
     * editor in a collapsed one never reached the servers: a schema regenerated there left lemminx's errors stale
     *, a module's pom.xml left jdtls's classpath stale, a sourced library left
     * the Bash server's lines and functions stale. The panel's own events are forwarded only for
     * the files this watcher does not report ({@link #reportsChangesTo}). One watcher per root, none for a root
     * inside one already watched, at most {@link #MAX_ROOT_WATCHERS}; each bounded by {@link RootWatcher#MAX_DIRS}
     * folders, skipping hidden, dependency and {@code .gitignore}d ones.
     */
    void ensureRootWatcher(Path root, String serverId) {
        if (m.isClosed() || root == null || !ExecTargets.runsHere(root) || RootResolver.isBroadRoot(root)) {
            return;
        }
        Path key = root.toAbsolutePath().normalize();
        synchronized (rootWatchers) {
            if (!wantsWatcher(key)) {
                return;
            }
        }
        Consumer<List<WatchedFile>> sink = batch -> Platform.runLater(() -> {
            notifyWatchedFiles(batch);
            m.onWatchedFiles.accept(batch);
        });
        // The walk of up to RootWatcher.MAX_DIRS folders and their .gitignore files is made outside the lock, which
        // closing the watchers takes on the FX thread (LSP/DAP review 2026-12-06, M5).
        RootWatcher w = RootWatcher.start(key, sink);
        if (w == null) {
            return;
        }
        synchronized (rootWatchers) {
            if (!wantsWatcher(key)) {
                w.close(); // another start got there first, or the cap was reached meanwhile
                return;
            }
            rootWatchers
                    .entrySet()
                    .removeIf(
                            e -> { // a root inside this one: its events would go out twice
                                boolean inside = e.getKey().startsWith(key);
                                if (inside) {
                                    e.getValue().close();
                                }
                                return inside;
                            });
            rootWatchers.put(key, w);
        }
        if (m.isClosed()) {
            closeRootWatchers();
        }
    }

    /** Whether {@code key} still needs a watcher of its own (under the lock). */
    private boolean wantsWatcher(Path key) {
        return !rootWatchers.containsKey(key)
                && rootWatchers.size() < MAX_ROOT_WATCHERS
                && rootWatchers.values().stream().noneMatch(w -> key.startsWith(w.root()) && w.watches(key));
    }

    /**
     * Closes the watchers (and remote scanners) of roots no session serves any more: a server stopped or evicted.
     * They were only ever closed with the window, so after {@link #MAX_ROOT_WATCHERS} roots in a day the next root
     * got no watching at all, while the old ones went on holding inotify watches (LSP/DAP review 2026-12-06, M5).
     */
    void releaseUnused(Set<Path> liveRoots) {
        synchronized (rootWatchers) {
            rootWatchers.entrySet().removeIf(e -> {
                boolean used = liveRoots.stream().anyMatch(r -> r.startsWith(e.getKey()));
                if (!used) {
                    e.getValue().close();
                }
                return !used;
            });
            remoteScanners.entrySet().removeIf(e -> {
                Path key = e.getKey();
                boolean used =
                        liveRoots.stream().anyMatch(r -> r.getFileSystem() == key.getFileSystem() && r.startsWith(key));
                if (!used) {
                    e.getValue().close();
                }
                return !used;
            });
        }
    }

    void closeRootWatchers() {
        synchronized (rootWatchers) {
            rootWatchers.values().forEach(RootWatcher::close);
            rootWatchers.clear();
            remoteScanners.values().forEach(RemoteRootScanner::close);
            remoteScanners.clear();
        }
    }

    /** Remote root → its scanner ({@link RemoteRootScanner}); at most {@link #MAX_ROOT_WATCHERS}. */
    private final Map<Path, RemoteRootScanner> remoteScanners = new ConcurrentHashMap<>();

    /**
     * Starts listing a server's folder on another machine — an SSH host, WSL, a container — when the window comes
     * to the front, so a file {@code git pull} created there reaches the server. Any thread.
     */
    void ensureRemoteScanner(Path root) {
        if (m.isClosed() || root == null) {
            return;
        }
        synchronized (rootWatchers) {
            remoteScanners
                    .entrySet()
                    .removeIf(
                            e -> { // a dropped connection's: its tabs moved to the new one
                                boolean gone = !e.getKey().getFileSystem().isOpen();
                                if (gone) {
                                    e.getValue().close();
                                }
                                return gone;
                            });
            if (remoteScanners.containsKey(root)
                    || remoteScanners.size() >= MAX_ROOT_WATCHERS
                    || remoteScanners.keySet().stream() // paths of two connections cannot be compared
                            .anyMatch(k -> k.getFileSystem() == root.getFileSystem() && root.startsWith(k))) {
                return;
            }
            remoteScanners.put(
                    root,
                    new RemoteRootScanner(
                                    root,
                                    batch -> Platform.runLater(() -> {
                                        if (!m.isClosed()) {
                                            notifyWatchedFiles(batch);
                                            m.onWatchedFiles.accept(batch);
                                        }
                                    }),
                                    () -> m.windowFocused.getAsBoolean())
                            .start());
        }
    }

    /** The remote roots being listed (tests). */
    Set<Path> scannedRemoteRoots() {
        return Set.copyOf(remoteScanners.keySet());
    }

    /**
     * Whether a watcher of this manager's own reports changes to {@code file}, a build file or a grammar: one that
     * watches the file's own folder, not merely its root, which a large tree is watched only in part of (thirteenth
     * review CK3).
     */
    public boolean watchesModelFile(Path file) {
        return modelFile(file.toAbsolutePath().normalize()) && reportsChangesTo(file);
    }

    private static boolean watches(RootWatcher w, Path file) {
        return file.startsWith(w.root()) && file.getParent() != null && w.watches(file.getParent());
    }

    /**
     * Whether a watcher of this manager's own reports changes to {@code file} (its folder is watched): the Project
     * panel's own event for it would go out twice.
     */
    public boolean reportsChangesTo(Path file) {
        Path at = file.toAbsolutePath().normalize();
        return rootWatchers.values().stream().anyMatch(w -> watches(w, at));
    }

    /** The roots watched by this manager itself (tests). */
    Set<Path> watchedRoots() {
        return Set.copyOf(rootWatchers.keySet());
    }

    /**
     * Forwards external file changes to every live session whose root contains them
     * ({@code workspace/didChangeWatchedFiles}) — how a git checkout / CLI build / external editor reaches
     * the servers' project models instead of leaving them stale until restart (#677). Callers coalesce
     * bursts (a branch switch touches hundreds of files); one notification per session per batch.
     */
    public void notifyWatchedFiles(List<WatchedFile> changes) {
        if (!m.isEnabled() || changes == null || changes.isEmpty()) {
            return;
        }
        for (LanguageServerSession s : m.sessionsByRoot.values()) {
            List<FileEvent> events = s.folderCount() == 1
                    ? eventsUnderRoot(changes, s.root(), s.uris())
                    : eventsUnderFolders(changes, s.folderRoots(), s.uris()); // multi-root: every folder's
            // A server two windows share hears each change from both windows' watchers: once is enough (S11).
            List<FileEvent> fresh = events.isEmpty() ? events : s.firstHearing(events, hearing);
            if (!fresh.isEmpty()) {
                List<WatchedFile> heard = fresh.size() == events.size() ? changes : heardOnly(changes, fresh, s.uris());
                s.didChangeWatchedFiles(fresh);
                buildFilesChanged(s, heard);
                m.bashReanalysis.changed(s, heard); // the Bash server ignores the notification
                openGrammarsChanged(s, heard);
            }
        }
        changes.stream().map(WatchedFile::file).filter(f -> f != null).forEach(this::projectStyleChanged);
        if (PythonLibraryWatchers.touchesEnvironment(changes)) {
            m.pythonEnvironmentChanged(); // python -m venv .venv after the server started
        }
    }

    /** This window's watching, as {@link LanguageServerSession#firstHearing} tells windows apart. */
    private final Object hearing = new Object();

    /** Pure: the {@code changes} that {@code events} (made of them by {@code uris}) still hold. */
    static List<WatchedFile> heardOnly(List<WatchedFile> changes, List<FileEvent> events, WireUris uris) {
        Set<String> kept = new HashSet<>();
        for (FileEvent e : events) {
            kept.add(e.getUri());
        }
        return changes.stream()
                .filter(c -> c != null
                        && c.file() != null
                        && kept.contains(uris.toWire(
                                DocumentUris.of(c.file().toAbsolutePath().normalize()))))
                .toList();
    }

    /** How long a Java project's build files stay unchanged before jdtls is made to update their projects. */
    static final long BUILD_SETTLE_MS = 2000;

    /** Runs a task after a delay in milliseconds; tests run the tasks themselves. */
    private volatile BiConsumer<Long, Runnable> buildSettleScheduler = (ms, task) ->
            CompletableFuture.delayedExecutor(ms, TimeUnit.MILLISECONDS).execute(task);

    /** The build files changed in a burst not yet settled, per Java session. */
    private final Map<LanguageServerSession, SettlingBuildFiles> settlingBuildFiles = new ConcurrentHashMap<>();

    private static final class SettlingBuildFiles {
        final Set<Path> files = new LinkedHashSet<>();
        long generation;
    }

    void setBuildSettleSchedulerForTest(BiConsumer<Long, Runnable> scheduler) {
        buildSettleScheduler = scheduler;
    }

    /**
     * Build files of a Java session's project changed on disk: once they have stayed unchanged for {@link
     * #BUILD_SETTLE_MS}, jdtls is made to update their projects ({@code java/projectConfigurationsUpdate}, which
     * updates even a project whose build file reads as it did). jdtls reads a changed pom when it gets to the event,
     * and skips one whose contents it has seen before: a checkout and a pull a second apart (main, back to 0.1.0, then
     * forward to 0.2.3) left the parent and two modules on the versions in between, and every import of a sibling
     * module red with the build itself fine.
     */
    private void buildFilesChanged(LanguageServerSession s, List<WatchedFile> changes) {
        if (!LspServerRegistry.JAVA_SERVER_ID.equals(s.serverId()) || s.root() == null) {
            return;
        }
        Path root = s.root().toAbsolutePath().normalize();
        List<Path> build = changes.stream()
                .filter(c -> c != null && c.file() != null && c.kind() != WatchedKind.DELETED)
                .map(c -> c.file().toAbsolutePath().normalize())
                .filter(p -> p.startsWith(root)
                        && p.getFileName() != null
                        && JAVA_BUILD_FILES.contains(p.getFileName().toString()))
                .toList();
        if (build.isEmpty()) {
            return;
        }
        SettlingBuildFiles settling = settlingBuildFiles.computeIfAbsent(s, k -> new SettlingBuildFiles());
        long generation;
        synchronized (settling) {
            settling.files.addAll(build);
            generation = ++settling.generation;
        }
        buildSettleScheduler.accept(BUILD_SETTLE_MS, () -> buildFilesSettled(s, settling, generation));
    }

    private void buildFilesSettled(LanguageServerSession s, SettlingBuildFiles settling, long generation) {
        List<Path> files;
        synchronized (settling) {
            if (settling.generation != generation) {
                return; // changed again since: the later change's wait sends them
            }
            files = List.copyOf(settling.files);
            settling.files.clear();
        }
        settlingBuildFiles.remove(s, settling);
        if (m.isClosed() || s.isDisposed() || files.isEmpty()) {
            return;
        }
        List<TextDocumentIdentifier> identifiers = files.stream()
                .map(p -> new TextDocumentIdentifier(s.uris().toWire(DocumentUris.of(p))))
                .toList();
        s.rawNotify("java/projectConfigurationsUpdate", Map.of("identifiers", identifiers));
    }

    /**
     * lemminx revalidates the documents that use a grammar when that grammar is saved, and treats a watched-file
     * change as a save only for a file the client does not hold open: a schema open in a tab
     * and rewritten on disk by a pull or a build left every document using it with its old errors. Such a change is
     * told as the save it is on disk; the tab's own text is the editor's to reload.
     */
    private static void openGrammarsChanged(LanguageServerSession s, List<WatchedFile> changes) {
        if (!XmlServerSettings.isLemminx(s.serverId())) {
            return;
        }
        for (WatchedFile c : openGrammarChanges(changes, s::isOpen)) {
            s.didSave(LspManager.uri(c.file()), null);
        }
    }

    /** Pure: the changes to a grammar file ({@link #xmlGrammarFile}) still on disk whose document {@code open} holds. */
    static List<WatchedFile> openGrammarChanges(List<WatchedFile> changes, Predicate<String> open) {
        return changes.stream()
                .filter(c -> c != null && c.file() != null && c.kind() != WatchedKind.DELETED)
                .filter(c -> xmlGrammarFile(c.file()) && open.test(LspManager.uri(c.file())))
                .toList();
    }

    /**
     * {@code file} changed (saved here, or seen by a watcher): when it is one the project's Java style is read
     * from, the Java servers whose project holds it get the style again.
     */
    public void projectStyleChanged(Path file) {
        if (file == null || !JavaProjectSettings.isStyleSource(file)) {
            return;
        }
        Path at = file.toAbsolutePath().normalize();
        refreshStyleUnder(at);
        String name = at.getFileName() == null ? "" : at.getFileName().toString();
        if (name.equals(".settings") || name.equals("config")) {
            // the folder came, or went, with its profile: read again once the files in it have landed too (DN4)
            CompletableFuture.delayedExecutor(1, TimeUnit.SECONDS)
                    .execute(() -> Platform.runLater(() -> {
                        if (!m.isClosed()) {
                            refreshStyleUnder(at);
                        }
                    }));
        }
    }

    private void refreshStyleUnder(Path at) {
        for (Map.Entry<String, LanguageServerSession> e : m.sessionsByRoot.entrySet()) {
            LanguageServerSession s = e.getValue();
            if (e.getKey().startsWith(LspManager.sessionKeyPrefix(LspServerRegistry.JAVA_SERVER_ID))
                    && at.startsWith(s.root().toAbsolutePath().normalize())) {
                s.refreshProjectSettings();
            }
        }
    }

    /** Pure: the {@code FileEvent}s for the changes under {@code root} (path-component containment). */
    static List<FileEvent> eventsUnderRoot(List<WatchedFile> changes, Path root) {
        return eventsUnderRoot(changes, root, WireUris.LOCAL);
    }

    /**
     * Pure: the {@code FileEvent}s for the changes under any of {@code folders} (a multi-root server's), each once
     * however the folders nest.
     */
    static List<FileEvent> eventsUnderFolders(List<WatchedFile> changes, List<Path> folders, WireUris uris) {
        List<FileEvent> out = new ArrayList<>();
        for (WatchedFile c : changes) {
            Path folder = c == null || c.file() == null ? null : MultiRootFolders.deepestHolding(folders, c.file());
            if (folder != null) {
                out.addAll(eventsUnderRoot(List.of(c), folder, uris));
            }
        }
        return out;
    }

    /** As above, with each file named the way {@code uris}'s server names it. */
    static List<FileEvent> eventsUnderRoot(List<WatchedFile> changes, Path root, WireUris uris) {
        Path rootNorm = root.toAbsolutePath().normalize();
        List<FileEvent> out = new ArrayList<>();
        for (WatchedFile c : changes) {
            if (c == null || c.file() == null) {
                continue;
            }
            Path p = c.file().toAbsolutePath().normalize();
            if (!p.startsWith(rootNorm)) {
                continue;
            }
            var type = switch (c.kind()) {
                case CREATED -> FileChangeType.Created;
                case CHANGED -> FileChangeType.Changed;
                case DELETED -> FileChangeType.Deleted;
            };
            out.add(new FileEvent(uris.toWire(DocumentUris.of(p)), type));
        }
        return out;
    }
}
