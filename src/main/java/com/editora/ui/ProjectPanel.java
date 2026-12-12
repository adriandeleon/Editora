package com.editora.ui;

import java.io.IOException;
import java.nio.file.ClosedWatchServiceException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import javafx.animation.Animation;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableValue;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.TextAlignment;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import javafx.util.Duration;

import com.editora.command.KeyDispatcher;
import com.editora.config.PathDisplay;
import com.editora.config.PathKeys;
import com.editora.config.PersonalNote;
import com.editora.config.WorkspaceState;
import com.editora.coverage.CoverageReport;
import com.editora.dap.DapModels;
import com.editora.editor.ControlNames;
import com.editora.editor.MenuChords;
import com.editora.editor.RowReasons;
import com.editora.editor.UiZoom;
import com.editora.editor.notes.NoteDraft;
import com.editora.editor.notes.PersonalNoteTooltip;
import com.editora.git.BlameParser;
import com.editora.git.GitChanges;
import com.editora.git.GitFileStatus;
import com.editora.git.GitService;
import com.editora.git.LineHistory;
import com.editora.index.SymbolIndex;
import com.editora.io.Trash;
import com.editora.io.WatchServices;
import com.editora.lsp.JavaProjectSettings;
import com.editora.lsp.LspManager;
import com.editora.lsp.SymbolNode;
import com.editora.perf.BlockingSites;
import com.editora.perf.OffFx;
import com.editora.process.BlockingTasks;
import com.editora.process.ExecTargets;
import com.editora.search.FileResult;
import com.editora.search.GitignoreFilter;
import com.editora.search.LineMatch;
import com.editora.search.ProjectFileList;
import com.editora.search.RelatedFiles;
import com.editora.search.SearchQuery;
import com.editora.search.SearchService;
import com.editora.template.NewFileCatalog;
import com.editora.template.NewFileType;
import com.editora.text.EncryptedNames;
import com.editora.text.FoldRegions;
import com.editora.text.LspDiagnostic;
import com.editora.todo.TodoService;
import com.editora.vfs.Vfs;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The Project tool window: a filter box over a lazy file tree or spatial map rooted at the active project's
 * folder. The Canvas map is an alternate navigation surface and shares the tree's context-menu actions.
 * Typing in the filter runs a bounded, debounced project-wide name search (dot-dirs skipped, capped)
 * and shows matches as a flat list; clearing it restores the lazy tree. Emacs-style keyboard nav
 * (C-n/C-p, C-f/C-b, Enter) like the Structure panel; Enter/double-click opens a file; a right-click
 * menu renames/deletes files. Acts as a mini file manager: multi-select (Ctrl/Cmd- and Shift-click),
 * drag a file/folder (or the whole selection) onto a folder to <b>move</b> it there, and delete the whole
 * selection at once. (Project switch/close/delete live on the toolbar project combo and the
 * {@code project.*} palette commands — each window is one project, named in the window title.)
 */
public class ProjectPanel extends VBox implements ToolWindowContent {

    /** Exact pre-delete bytes for every file whose content was captured during preparation. */
    public record DeleteApproval(boolean permitted, Map<Path, byte[]> expectedBytes) {

        public DeleteApproval {
            Map<Path, byte[]> copy = new LinkedHashMap<>();
            if (expectedBytes != null) {
                expectedBytes.forEach((path, bytes) -> {
                    if (path != null && bytes != null) {
                        copy.put(path, bytes.clone());
                    }
                });
            }
            expectedBytes = Collections.unmodifiableMap(copy);
        }

        static DeleteApproval approved() {
            return new DeleteApproval(true, Map.of());
        }

        static DeleteApproval denied() {
            return new DeleteApproval(false, Map.of());
        }
    }

    @FunctionalInterface
    public interface DeletePreparation {
        void prepare(List<Path> files, Consumer<DeleteApproval> completion);
    }

    public interface DeleteOperations {

        DeleteOperations SYSTEM = new DeleteOperations() {
            @Override
            public byte[] readAllBytes(Path file) throws IOException {
                return Files.readAllBytes(file);
            }

            @Override
            public void delete(Path file) throws IOException {
                Files.delete(file);
            }

            @Override
            public boolean movesToTrash(Path file) {
                return Trash.system().accepts(file);
            }

            @Override
            public void moveToTrash(Path file) throws IOException {
                Trash.system().trash(file);
            }
        };

        byte[] readAllBytes(Path file) throws IOException;

        /** Deletes {@code file} for good. */
        void delete(Path file) throws IOException;

        /**
         * Whether deleting {@code file} moves it to the operating system's trash, where it can be restored,
         * rather than deleting it for good. The confirmation tells the user which of the two will happen.
         */
        default boolean movesToTrash(Path file) {
            return false;
        }

        /** Moves {@code file} to the trash, or throws leaving it in place. Never deletes. */
        default void moveToTrash(Path file) throws IOException {
            throw new IOException("No trash is available for " + file);
        }
    }

    record DeleteResult(boolean prepared, int deleted, List<Path> failed) {
        DeleteResult {
            failed = List.copyOf(failed);
        }
    }

    private static final Logger LOG = Logger.getLogger(ProjectPanel.class.getName());

    private static final int MAX_MATCHES = 300;
    /** The shortest query the Map searches the whole project for; a shorter one filters what is loaded. */
    static final int MIN_MAP_SEARCH_LENGTH = 2;

    private final Consumer<Path> onOpenFile;
    private final BiConsumer<Path, Path> onFileRenamed;
    private final Consumer<Path> onFileDeleted;
    private final Predicate<Path> isModified;
    private final Predicate<Path> isOpen;
    /** Git working-tree status per file (absolute normalized path → status), for IntelliJ-style tree coloring;
     *  empty when Git is off / not a repo. Pushed by the Git coordinator on each status refresh. */
    private Map<Path, GitFileStatus> gitStatus = Map.of();
    /** Files with agent changes you have not reviewed: an amber marker after the name. */
    private Set<Path> agentPending = Set.of();
    /** The root {@link #gitStatus} was given for: the same status under a new root is applied again. */
    private @Nullable Path gitStatusRoot;
    /** Directories that contain at least one Git-changed descendant (colored to hint at nested changes). */
    private Set<Path> gitChangedDirs = Set.of();
    /** Resolves dirty buffers and durable history before any selected file is deleted. */
    private DeletePreparation deletePreparation = (files, completion) -> completion.accept(DeleteApproval.approved());
    /** Filesystem boundary for guarded deletion and deterministic failure testing. */
    private DeleteOperations deleteOperations = DeleteOperations.SYSTEM;
    /** Injected by MainController: show a transient status-bar message (drag-move / multi-delete feedback). */
    private Consumer<String> onStatus = m -> {};
    /** Notified after the filesystem watcher picks up an <em>external</em> change (not the app's own edit), so
     *  the window can refresh things anchored to the working tree — Git status / the Commit stripe, build-tool
     *  markers, open diffs — which otherwise only re-evaluate on focus-regain / tab switch (#529). */
    private Consumer<ProjectWatchChanges.Plan> onExternalChange = plan -> {};
    /** Raw watcher events (path + kind), forwarded to LSP as didChangeWatchedFiles (#677); null = off. */
    private volatile java.util.function.@Nullable Consumer<List<FsChange>> fsChangeSink;
    /** Injected by MainController: "New From Template…" on a folder, given the target directory. */
    private @Nullable Consumer<Path> onNewFromTemplate;
    /** Injected by MainController: "New ▸ &lt;type&gt;" on a folder, given the target dir and the file kind. */
    private @Nullable BiConsumer<Path, NewFileType> onNewFile;

    private @Nullable Consumer<Path> onNewMavenProject;
    private @Nullable Consumer<Path> onNewSpringBootProject;

    /** Supplies the Maven submenu for a folder, or null when that folder holds no Maven project. */
    private java.util.function.@Nullable Function<Path, javafx.scene.control.@Nullable Menu> mavenMenu;

    /** The Maven submenu for a folder, or null — built fresh per right-click, since a folder gains or
     *  loses its pom while the tree is open. */
    javafx.scene.control.@Nullable Menu mavenMenuFor(Path dir) {
        return mavenMenu == null ? null : mavenMenu.apply(dir);
    }

    public void setMavenMenu(Function<Path, javafx.scene.control.@Nullable Menu> supplier) {
        this.mavenMenu = supplier;
    }
    /** Injected by MainController: reveal a path in the OS file manager. Args: (path, isDirectory). */
    private @Nullable BiConsumer<Path, Boolean> onReveal;
    /** Injected by MainController: open a terminal at a path's folder. Args: (path, isDirectory). */
    private @Nullable BiConsumer<Path, Boolean> onOpenTerminal;
    /** Injected by MainController: per-file Local History + Git actions for the cell menu (files only). */
    private @Nullable FileActions fileActions;
    /** The last card switcher shown on the Map, for tests. */
    private @Nullable QuickOpen<MapCards.OpenCard> cardSwitcher;
    /** Injected by MainController: file-level entry points into the line-anchored bookmark/note stores. */
    private @Nullable MarkerActions markerActions;
    /** Injected by MainController: whether Simple UI mode is on, which trims the cell menu. */
    private BooleanSupplier simpleMode = () -> false;

    /**
     * File-scoped actions the Project tree's cell menu offers — Local History and Git. Injected by
     * {@code MainController} so the panel stays decoupled from the editor/history/git internals. The
     * {@code *Enabled} flags gate (disable) the corresponding menu entries to match the feature toggles.
     */
    public interface FileActions {
        boolean localHistoryEnabled();

        /** Encrypt…: opens {@code file} and asks who to encrypt it for (writes {@code file.gpg} beside it). */
        default void encrypt(Path file) {}

        void showLocalHistory(Path file);

        /**
         * Which repository {@code path} belongs to: none (or Git is off) — the Git submenu is disabled; the
         * window's active one — the tree's status colouring describes it; or another one (a nested
         * repository, a submodule, a second worktree), whose status is only known once git is asked.
         */
        GitPathScope gitScope(Path path);

        void gitShowFileHistory(Path file);

        void gitCompareWithHead(Path file);

        /** Diff {@code file} against its version on a branch chosen from the repo. */
        void gitCompareWithBranch(Path file);

        /** Diff {@code file} or folder against its version at a tag chosen from the repo. */
        void gitCompareWithTag(Path file);

        /** Diff {@code file} against a commit chosen from its history. */
        void gitCompareWithRevision(Path file);

        /** Open {@code file} and show inline blame annotations (enables blame if it's off). */
        void gitAnnotate(Path file);

        void gitStage(Path file);

        void gitUnstage(Path file);

        /** Revert local changes to {@code file} (git checkout / clean an untracked file); confirms first. */
        void gitRevert(Path file);

        /** Add {@code file} (a directory gets a trailing {@code /}) to the repo-root {@code .gitignore}. */
        void gitAddToGitignore(Path file);

        /** Find in Folder…: the Find in Files popup, its folder set to {@code folder}. */
        default void findInFolder(Path folder) {}

        /**
         * The Map's text search ({@code %text}, Map code browser gap 10): {@code query} in the files under {@code
         * folder}, open buffers' unsaved text included, as Find in Files searches; the outcome given once on the FX
         * thread, null when nothing searched. A newer text search drops this one's answer.
         */
        default void searchText(SearchQuery query, Path folder, Consumer<SearchService.@Nullable Outcome> answer) {
            answer.accept(null);
        }

        /** A folder's Git ▸ Show Git History: the log of the commits that touch it. */
        default void gitShowFolderHistory(Path folder) {}

        /**
         * Follows code from the Project Map: opens {@code file} in the editor with the caret at the
         * 0-based {@code line} and {@code column} — or, with a negative column, on {@code name} in that line — and
         * runs the command {@code commandId} there (Go to Definition, Find Usages, …).
         */
        default void followCode(Path file, int line, int column, @Nullable String name, String commandId) {}

        /** Opens {@code url} in the browser, through the window's link choke point (a Map card's Quick Documentation). */
        default void openExternalUrl(String url) {}

        /** Go to File typed on the Map, for a file the Map cannot show: opened in the editor as its finder would. */
        default void openPicked(Path file) {}

        /** Go to Symbol typed on the Map, for a symbol the Map cannot show (a library's): opened in the editor. */
        default void openWorkspaceSymbol(Path anchor, LspManager.WorkspaceSymbolMatch match) {}

        /**
         * The commit that last changed {@code file} — with {@code startLine >= 0}, its 0-based lines {@code
         * startLine..endLine} — for a Map card's status line (Map explore round, position 9); null, on the FX thread,
         * when Git is off or knows none.
         */
        default void gitLastChange(
                Path file, int startLine, int endLine, Consumer<GitService.@Nullable LastChange> found) {
            found.accept(null);
        }

        /**
         * Every commit that changed {@code file}'s 0-based lines {@code startLine..endLine}, newest first, at most
         * {@code max}, for a Map history card (gap 12); on the FX thread, unavailable when Git is off.
         */
        default void gitLineHistory(
                Path file, int startLine, int endLine, int max, Consumer<LineHistory.Result> found) {
            found.accept(LineHistory.Result.unavailable());
        }

        /** Who last changed each line of {@code file} in the repository at {@code root}; on the FX thread. */
        default void gitBlame(Path root, Path file, Consumer<List<BlameParser.BlameLine>> found) {
            found.accept(List.of());
        }

        /** Opens commit {@code hash}'s diff of the repository-relative {@code path} in the repository at {@code root}. */
        default void gitOpenCommitFile(Path root, String hash, String path, @Nullable String previousPath) {}

        /**
         * The working tree's changes against HEAD below {@code folder}, for the Map's Changes card; on the FX
         * thread, unavailable when Git is off.
         */
        default void gitWorkingChanges(Path folder, Consumer<GitChanges.Result> found) {
            found.accept(GitChanges.Result.UNAVAILABLE);
        }

        /** As above, against {@code base}. */
        default void gitWorkingChanges(Path folder, GitService.ChangesBase base, Consumer<GitChanges.Result> found) {
            if (base.head()) {
                gitWorkingChanges(folder, found);
            } else {
                found.accept(GitChanges.Result.UNAVAILABLE);
            }
        }

        /** The branches the Changes card may compare with; on the FX thread, none when Git is off. */
        default void gitReviewRefs(Path folder, Consumer<GitService.ReviewRefs> found) {
            found.accept(GitService.ReviewRefs.NONE);
        }

        /** Opens the editor's diff of {@code file} against the commit {@code ref}, named {@code label} there. */
        default void gitCompareWithRef(Path file, String ref, String label) {}

        /** The permalink of a file (its lines) or folder at HEAD; on the FX thread, none when Git is off. */
        default void gitPermalink(Path target, int startLine, int endLine, Consumer<GitService.Permalink> found) {
            found.accept(new GitService.Permalink(GitService.Permalink.Status.NO_REPOSITORY, "", false));
        }
    }

    /** Bookmark/note state and actions shared by the classic tree and Canvas map. */
    public interface MarkerActions {
        boolean personalNotesEnabled();

        boolean hasBookmarks(Path file);

        boolean hasPersonalNotes(Path file);

        /** Tooltip text for notes attached directly to {@code path}, or blank when it has none. */
        default String personalNotesTooltip(Path path) {
            return "";
        }

        void addBookmark(Path file);

        void addPersonalNote(Path file);

        default void addBookmark(Path file, int line) {
            addBookmark(file);
        }

        default void addPersonalNote(Path file, NoteDraft draft) {
            addPersonalNote(file);
        }

        /**
         * As {@link #addPersonalNote(Path, NoteDraft)}, asked from a Project Map card: the prompt shows in
         * {@code over} (the Map window's overlay), where the user is, and names the file and lines.
         */
        default void addPersonalNote(Path file, NoteDraft draft, OverlayHost over) {
            addPersonalNote(file, draft);
        }

        default List<PersonalNote> personalNotes(Path path) {
            return List.of();
        }

        default void updatePersonalNote(Path path, PersonalNote note, String body) {}

        /**
         * Every path that may carry a bookmark or a Personal Note (the stores' keys). The Map uses it to mark
         * the collapsed folders that hold such files; {@link #hasBookmarks} / {@link #hasPersonalNotes} still
         * decide each one, so a superset is fine. Must not touch the filesystem.
         */
        default Collection<Path> markedPaths() {
            return List.of();
        }
    }

    /** Parses stored path keys, dropping any this platform cannot parse. For {@link MarkerActions#markedPaths}. */
    static List<Path> pathsOf(Collection<String> first, Collection<String> second) {
        List<Path> result = new ArrayList<>(first.size() + second.size());
        for (Collection<String> keys : List.of(first, second)) {
            for (String key : keys) {
                try {
                    result.add(Path.of(key));
                } catch (RuntimeException unparseable) {
                    // a remote or foreign-platform key: it cannot be under a local project root anyway
                }
            }
        }
        return result;
    }

    /** In-scene single-line prompt (injected by MainController) used to rename a file/folder. */
    private OverlayInput.@Nullable Prompt prompt;

    private final TextField filterField = new TextField();
    /** Opens the Project Map in its own window (or brings that window forward). */
    private final Button mapButton = new Button(tr("project.view.map"));
    /** Filter row: the text field plus a trailing clear ("✕") button shown only while there's text. */
    private final HBox filterBar = new HBox();

    private final TreeView<Path> tree = new TreeView<>();
    /**
     * The Project Map's view and its window, built by the first open of the Map or the first caller that needs them
     * ({@link #mapView()}), not with the panel: the Project panel is built before the first paint whenever it was
     * open last time, and most sessions never open the Map (PERF-14, Pauta 6.2.0). State pushed to the Map before
     * then waits in {@link #mapPending}.
     */
    private @Nullable ProjectMapView mapView;
    /** What the Map's previews read an open buffer through, kept for the Map's build. */
    private final Function<Path, ProjectMapPreview.@Nullable Content> mapPreviewContent;
    /**
     * State pushed to the Map before it was built, by kind, applied in the order of the last push of each when it
     * is: only the latest of each push matters, as a setter called again would have replaced the earlier value.
     */
    private final Map<String, Runnable> mapPending = new LinkedHashMap<>();
    /** The Map's own search field, in its window above the Map (the panel's field filters the tree). */
    private @Nullable TextField mapFilterFieldNode;
    /** The Map window's own status line, under the Map: every Map message lands there. */
    private @Nullable ProjectMapStatusLine mapStatusLineNode;
    /** Under the Map's search row: "3 of 49", previous / next and the list of matches. */
    private @Nullable ProjectMapResultsStrip mapResultsStrip;

    private final PauseTransition mapFilterDebounce = new PauseTransition(Duration.millis(150));
    /** Bumped by every Map search and by the Map window closing, so a stale result has nowhere to land. */
    private final AtomicLong mapSearchGen = new AtomicLong();
    /**
     * The project index (Map refactor stage 2): the names of the Project's and the Map's files and folders, listed
     * on first use on the search thread and kept current from the watcher. The Map search, Search Everywhere's file
     * results and the tree's filter all search it, and rank alike.
     */
    private final ProjectFileIndex projectIndex;
    /** Where {@code @name} queries look declarations up (the symbol index and the language servers). */
    private ProjectMapSymbolSearch.@Nullable Source mapSymbols;
    /** The open editor files: a language server that runs for one of them answers {@code @name} queries. */
    private Supplier<Collection<Path>> mapOpenFiles = List::of;
    /** The window the Map always opens in; built with the Map ({@link #mapView}). */
    private @Nullable ProjectMapWindow mapWindow;
    /** The editor window this panel belongs to, for when the panel itself is not on screen. */
    private Supplier<javafx.stage.@Nullable Window> editorWindow = () -> null;
    /**
     * The workspace remembered the Map window as open, or the project it showed closed under it: reopen it once
     * there is a project and a window.
     */
    private boolean reopenMap;
    /**
     * The folder the Map shows: {@link #root}, except in a window whose root follows the active tab (the No
     * Project window), where an open Map stays on the folder it was opened on (see {@link #setMapRootPinned}).
     */
    private @Nullable Path mapRoot;
    /** The window's language servers: Go to Symbol typed on the Map asks them ({@link #mapGotoSymbol}). */
    private com.editora.lsp.@Nullable LspManager mapServers;
    /** Whether this window's root follows its active tab, so an open Map keeps its own root. */
    private BooleanSupplier mapRootPinned = () -> false;
    /** When the Map last asked to create a file in a folder (New ▸ from a Map row), to reveal the result. */
    private @Nullable Path mapNewFileFolder;

    private long mapNewFileAt;

    private Runnable onFocusEditor = () -> {};
    /** The tree currently holds the lazy project tree (not flat filter results) built for {@link #root}. */
    private boolean treeShowsProject;
    /** Told when the user opens or closes the Map window, so the workspace can remember it. */
    private Consumer<Boolean> onMapWindowChanged = open -> {};

    private final StackPane placeholderPane;
    /** Shown instead of the placeholder while the window's project is on a host that is not connected. */
    private final StackPane disconnectedPane;

    private final Label disconnectedLabel = new Label();
    private final Button reconnectButton = new Button();
    private boolean disconnected;
    private final PauseTransition filterDebounce = new PauseTransition(Duration.millis(150));

    // Filter searches walk the filesystem off the FX thread; a generation guard drops stale results.
    private final ExecutorService searchExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "project-filter-search");
        t.setDaemon(true);
        return t;
    });
    private final AtomicLong searchGen = new AtomicLong();
    // Folder listings get their own thread: on the filter's they queued behind whatever walk was in flight,
    // so expanding a folder waited for a search nobody was waiting for any more.
    private final ExecutorService listExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "project-tree-list");
        t.setDaemon(true);
        return t;
    });

    {
        projectIndex = new ProjectFileIndex(
                searchExecutor,
                Platform::runLater,
                () -> new ProjectFileList.Settings(this.respectGitignore, this.showHidden),
                () -> this.disposed,
                relisted -> Platform.runLater(this::searchMapAgain)); // a list that changed answers again
    }

    private @Nullable Path pendingTreeSelection;
    private @Nullable Path pendingTreeReveal;
    /** Test seam for holding directory I/O without blocking the JavaFX thread. */
    volatile @Nullable Runnable beforeDirectoryListForTest;

    // Filesystem watcher: auto-refresh the tree when files change on disk. Watches only the root + currently
    // -expanded directories (re-synced on expand/collapse and after each refresh) so it's cheap even on huge
    // trees; a daemon thread drains events and a debounce coalesces bursts into one tick that re-lists just
    // the directories whose entries came or went (applyWatchChanges). Local roots
    // only (a remote SFTP root has no local WatchService). On macOS the JDK uses a polling watcher, so external
    // changes may take a few seconds to show (the focus-regain refresh covers the immediate case).
    private java.nio.file.@Nullable WatchService watchService;
    private @Nullable Thread watchThread;
    /** The folders watched, by key: changed on {@link #watchWork} only, read by the watch loop too. */
    private final Map<WatchKey, Path> watchKeys = new ConcurrentHashMap<>();

    /**
     * Where the watches are registered and cancelled, in order: a registration is a system call (and with the
     * polling watcher a listing of the folder), off the FX thread (PERF-01, Pauta 6.2.0).
     */
    private final ExecutorService watchPool = Executors.newSingleThreadExecutor(
            r -> Thread.ofPlatform().daemon().name("project-watch").unstarted(r));

    /** Where {@link #watchPool}'s work is handed. TEST SEAM: a test may register in place. */
    Executor watchWork = watchPool;

    private final PauseTransition watchDebounce = new PauseTransition(Duration.millis(250));
    private volatile boolean disposed;
    // In-app rename/delete update the tree directly (instantly); the watcher then re-fires for that same
    // change (the OS delivers the event a beat later — ~1 s on macOS) and would run a redundant full
    // refreshTree() rebuild that reads as the edit "settling" a second later. The paths an in-app operation
    // touched (path -> when) are recorded, and for a short window the watcher's events for them — and only
    // them — are taken for that operation's echo. Somebody else's change landing in the same window is not.
    private final Map<Path, Long> localChanges = new HashMap<>();

    private static final long SELF_CHANGE_WINDOW_MS = 1500;
    // What the watcher reported since the last debounce tick, by directory (FX thread only).
    private final ProjectWatchChanges watchChanges = new ProjectWatchChanges();
    // Files Editora saved a moment ago (path -> when): the watcher reports the atomic rename as the file being
    // created, which is neither an external change nor, for a file the tree already shows, a reason to re-list.
    private final Map<Path, Long> localWrites = new HashMap<>();
    /**
     * How often the JDK's polling watcher looks at a directory ({@code sun.nio.fs.PollingWatchService}, the
     * only one there is on macOS): the events of a write arrive up to this long after it.
     */
    static final long POLLING_WATCH_INTERVAL_MS = 2000;
    // How long after a save its watch events are still that save's; set with the watcher (see below).
    long localWriteWindowMs = SELF_CHANGE_WINDOW_MS;
    /** The clock the saved-a-moment-ago window is measured on; a test moves it instead of waiting. */
    LongSupplier localWriteClockForTest = System::currentTimeMillis;
    // A file that is merely rewritten (a log, a build output) changes no tree, and the Git/diff refresh it
    // asks for is coalesced to one per interval rather than one per write.
    private static final long MODIFY_THROTTLE_MS = 2000;
    private final PauseTransition externalThrottle = new PauseTransition();
    private final List<FsChange> queuedExternal = new ArrayList<>();
    private boolean queuedUnknown;
    private long lastExternalNotifyMs;
    /** The clock the external-change throttle is measured on; a test fixes it instead of racing the throttle. */
    LongSupplier externalThrottleClockForTest = System::currentTimeMillis;
    /** Counts whole-tree refreshes and single-directory listings; read by tests. */
    int treeRefreshCountForTest;

    int directoryListCountForTest;

    private @Nullable Path root;
    private boolean filtering;
    private boolean loading;
    /** Show hidden (dot) files/folders in the tree + filter search. Toggled from Settings. */
    private boolean showHidden;
    /** Skip {@code .gitignore}d files/folders in the filter search (default on; the shared Search setting). */
    private boolean respectGitignore = true;
    /** The paths being drag-moved (in-panel drag onto a folder); empty when no drag is in progress. */
    private List<Path> draggedPaths = List.of();
    /** The active file (absolute normalized path), or {@code null} when none is active. */
    private @Nullable Path activeFile;

    public ProjectPanel(
            Consumer<Path> onOpenFile,
            BiConsumer<Path, Path> onFileRenamed,
            Consumer<Path> onFileDeleted,
            Predicate<Path> isModified) {
        this(onOpenFile, onFileRenamed, onFileDeleted, isModified, path -> false);
    }

    public ProjectPanel(
            Consumer<Path> onOpenFile,
            BiConsumer<Path, Path> onFileRenamed,
            Consumer<Path> onFileDeleted,
            Predicate<Path> isModified,
            Predicate<Path> isOpen) {
        this(onOpenFile, onFileRenamed, onFileDeleted, isModified, isOpen, path -> null);
    }

    public ProjectPanel(
            Consumer<Path> onOpenFile,
            BiConsumer<Path, Path> onFileRenamed,
            Consumer<Path> onFileDeleted,
            Predicate<Path> isModified,
            Predicate<Path> isOpen,
            Function<Path, ProjectMapPreview.@Nullable Content> previewContent) {
        this.onOpenFile = onOpenFile;
        this.onFileRenamed = onFileRenamed;
        this.onFileDeleted = onFileDeleted;
        this.isModified = isModified;
        this.isOpen = isOpen == null ? path -> false : isOpen;
        this.mapPreviewContent = previewContent;
        getStyleClass().add("project-panel");
        getProperties().put("editora.ownsKeys", Boolean.TRUE);
        UiZoom.spacing(this, 4);

        buildFilter();

        tree.setShowRoot(true);
        tree.getStyleClass().add("project-tree");
        tree.setAccessibleText(tr("toolwindow.project"));
        // Multi-select (Ctrl/Cmd- and Shift-click) so several files can be dragged/deleted at once, like a
        // file manager. Keyboard nav (onKey) uses clearAndSelect, so arrows still move a single selection.
        tree.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        tree.setCellFactory(t -> new PathCell());
        RowContextMenu.install(tree); // Menu key / Shift+F10 open the selected row's menu (cells are not focusable)
        // A pom's Maven submenu: maven.updateVersions and the others run its row for the selected row's pom.
        FocusCommands.menu(tree, () -> {
            TreeItem<Path> item = tree.getSelectionModel().getSelectedItem();
            Menu maven = item == null || item.getValue() == null || simpleMode.getAsBoolean()
                    ? null
                    : mavenMenuFor(item.getValue());
            return maven == null ? null : List.<MenuItem>of(maven);
        });
        // F2 / Delete / Alt+Insert are row actions here (see onKey), even in keymaps that bind them to a global
        // command: the IntelliJ keymap's Alt+Insert is Generate in the editor and New in the Project view (EN1).
        tree.getProperties()
                .put(
                        KeyDispatcher.CLAIMED_KEYS,
                        Set.of("f2", "delete", "M-insert", "Cmd-n")); // ⌘N: the same on macOS (EN7)
        VBox.setVgrow(tree, Priority.ALWAYS);
        tree.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                openSelected();
            }
        });
        // Expanding/collapsing a folder changes which directories we need to watch.
        EventHandler<TreeItem.TreeModificationEvent<Path>> onExpanded = e -> {
            // A folder that was listed, collapsed (so no longer watched) and is opened again may have changed
            // meanwhile: look again, in the background, keeping the rows that are still right.
            if (e.getTreeItem() instanceof PathItem item) {
                item.refresh();
            }
            syncWatches();
        };
        EventHandler<TreeItem.TreeModificationEvent<Path>> onCollapsed = e -> syncWatches();
        // On the root item, not on the TreeView: a TreeItem's events travel up its parent items and stop at
        // the root — they never reach the control, where these two handlers used to sit unheard.
        tree.rootProperty().addListener((obs, old, now) -> {
            if (old != null) {
                old.removeEventHandler(TreeItem.<Path>branchExpandedEvent(), onExpanded);
                old.removeEventHandler(TreeItem.<Path>branchCollapsedEvent(), onCollapsed);
            }
            if (now != null) {
                now.addEventHandler(TreeItem.<Path>branchExpandedEvent(), onExpanded);
                now.addEventHandler(TreeItem.<Path>branchCollapsedEvent(), onCollapsed);
            }
        });
        // A coalesced filesystem-change event re-scans the tree (preserving expansion + selection) — unless
        // we just made the change ourselves (in-app rename/delete already updated the tree instantly).
        watchDebounce.setOnFinished(e -> applyWatchChanges());
        externalThrottle.setOnFinished(e -> flushExternal());

        Label placeholder = new Label(tr("project.placeholder"));
        placeholder.getStyleClass().add("tool-window-placeholder");
        placeholderPane = new StackPane(placeholder);
        placeholderPane.setAlignment(Pos.CENTER);
        VBox.setVgrow(placeholderPane, Priority.ALWAYS);
        disconnectedLabel.getStyleClass().add("tool-window-placeholder");
        disconnectedLabel.setWrapText(true);
        disconnectedLabel.setTextAlignment(TextAlignment.CENTER);
        VBox disconnectedBox = UiZoom.spacing(new VBox(disconnectedLabel, reconnectButton), 10);
        disconnectedBox.setAlignment(Pos.CENTER);
        UiZoom.padding(disconnectedBox, 16);
        disconnectedPane = new StackPane(disconnectedBox);
        VBox.setVgrow(disconnectedPane, Priority.ALWAYS);

        addEventFilter(KeyEvent.KEY_PRESSED, this::onKey);
        setRoot(null);
    }

    private void buildFilter() {
        filterField.setPromptText(tr("project.filterPrompt"));
        filterField.setAccessibleText(tr("project.filterPrompt"));
        filterField.getStyleClass().add("project-filter");
        filterField.textProperty().addListener((o, w, n) -> {
            if (!loading) {
                filterDebounce.playFromStart();
            }
        });
        filterDebounce.setOnFinished(e -> rebuildBody());
        // Focus lands on the filter field (focusFirstItem); Down moves into the results and Enter opens the
        // selected (or first) match, so the whole flow is keyboard-only (shared with Structure/Bookmarks/Notes).
        FilterFieldNav.install(filterField, tree, this::openSelected);
        // C-n / C-p move the selection from this field (FilterFieldNav); outside Emacs the keymap binds them
        // to New File / Print / Find File, which would run instead.
        filterField.getProperties().put(KeyDispatcher.CLAIMED_KEYS, Set.of("C-n", "C-p"));

        // Trailing clear button — visible only while the filter has text; clicking it empties the filter
        // (which restores the lazy tree via the debounce) and returns focus to the field.
        Button clear = new Button("✕");
        clear.getStyleClass().add("project-filter-clear");
        clear.setFocusTraversable(false);
        Icons.name(clear, tr("project.filterClear"));
        clear.setOnAction(e -> {
            filterField.clear();
            filterField.requestFocus();
        });
        clear.visibleProperty().bind(filterField.textProperty().isEmpty().not());
        ClearableField.command(filterField, clear);
        clear.managedProperty().bind(clear.visibleProperty()); // reclaim its width when hidden

        mapButton.getStyleClass().add("project-view-toggle");
        ControlNames.tip(mapButton, tr("project.view.map.tooltip"));
        // Reachable by Tab: without it opening the Map was mouse-only (project.toggleMapView aside).
        mapButton.setFocusTraversable(true);
        mapButton.setOnAction(e -> openMapWindow(true));
        HBox viewModes = new HBox(mapButton);
        viewModes.getStyleClass().add("project-view-modes");
        // The search field gives way in a narrow panel; the button never truncates to "M…".
        mapButton.setMinWidth(Region.USE_PREF_SIZE);
        viewModes.setMinWidth(Region.USE_PREF_SIZE);

        HBox.setHgrow(filterField, Priority.ALWAYS);
        filterBar.getStyleClass().add("project-filter-bar");
        filterBar.setAlignment(Pos.CENTER);
        filterBar.getChildren().setAll(filterField, clear, viewModes);
    }

    /** The Map's view, built now if it is not yet (with its window, and what was pushed to it meanwhile). */
    ProjectMapView mapView() {
        ProjectMapView view = mapView;
        return view != null ? view : buildMap();
    }

    /** The Map's window (its stage, its content), built with the Map. */
    ProjectMapWindow mapWindow() {
        mapView();
        return Objects.requireNonNull(mapWindow);
    }

    /** Whether the Map is built: before then it shows nothing, and has nothing to refresh. */
    boolean mapBuilt() {
        return mapView != null;
    }

    /** Runs {@code push} on the Map now when it is built, else at its build: the last push of each {@code kind}. */
    private void toMap(String kind, Runnable push) {
        if (mapView != null) {
            push.run();
        } else {
            mapPending.remove(kind); // re-added last, so the pushes run in the order of their latest calls
            mapPending.put(kind, push);
        }
    }

    /** Runs {@code work} on the Map only when it is built: a refresh or a step an unbuilt Map needs nothing for. */
    private void ifMapBuilt(Consumer<ProjectMapView> work) {
        ProjectMapView view = mapView;
        if (view != null) {
            work.accept(view);
        }
    }

    /** Renames made before the Map was built, each kept in order for its build. */
    private int mapRenamesPending;

    /** A file or folder renamed or moved: the Map's open folders, selection and cards follow it, built or not. */
    private void mapPathRenamed(Path from, Path to) {
        toMap("rename" + mapRenamesPending++, () -> mapView().pathRenamed(from, to));
    }

    /** Whether the Map's window has the keyboard (false while the Map is not built). */
    private boolean mapFocused() {
        ProjectMapWindow window = mapWindow;
        return window != null && window.isFocused();
    }

    private ProjectMapView buildMap() {
        mapFilterFieldNode = new TextField();
        mapStatusLineNode = new ProjectMapStatusLine();
        ProjectMapView view = new ProjectMapView(this::openFromMap, isOpen, isModified, mapPreviewContent);
        mapView = view;
        view.setShowing(false); // nothing is listed for the Map until its window first shows
        view.setShowHidden(showHidden);
        view.setSearchSkipsIgnored(respectGitignore);
        view.setOverviewFileSource(this::layoutOverviewFiles); // the Overview card counts the search's list
        view.setOnExpandedChanged(this::syncWatches);
        view.setContextMenuFactory(entry -> raisingEditorWindow(contextMenuFor(
                new MapRowItem(entry.path()), entry.directory(), entry.path().equals(mapRoot))));
        // F2 / Delete on the map's selection run the tree's row actions (see onKey), with the same limits.
        view.setRowActions(
                entry -> {
                    if (!entry.path().equals(mapRoot)) {
                        renameItem(new MapRowItem(entry.path()));
                    }
                },
                entry -> deleteSelected(new MapRowItem(entry.path())));
        view.setEscapeActions(mapFilterField()::clear, this::leaveMap);
        // Working sets and trails ask for names and notes in the Map window, where their menu is.
        view.setViewsPrompt(this::viewsPrompt);
        view.setOnRevealActiveFile(this::revealActiveFileInMap); // the crosshair by the breadcrumb (E9)
        ProjectMapWindow window = new ProjectMapWindow(buildMapWindowContent(view));
        mapWindow = window;
        window.setOnShowing(view::setShowing); // refreshes, polls and loads follow the window
        window.setOnHidden(this::mapWindowHidden);
        window.setOnUserClosed(() -> onMapWindowChanged.accept(false));
        List<Runnable> pending = List.copyOf(mapPending.values());
        mapPending.clear();
        pending.forEach(Runnable::run);
        updateMapWindowTitle();
        return view;
    }

    /**
     * The Project Map window's content: its own search row over the Map. The Map searches the whole project
     * as the tree's filter does, but the two fields are separate — each window filters what it shows.
     */
    private VBox buildMapWindowContent(ProjectMapView mapView) {
        mapFilterField().setPromptText(tr("project.map.filterPrompt"));
        mapFilterField().setAccessibleText(tr("project.map.filterPrompt"));
        mapFilterField().getStyleClass().add("project-filter");
        mapFilterField().setId("project-map-filter");
        mapFilterField().textProperty().addListener((o, w, n) -> {
            if (!loading) {
                mapFilterDebounce.playFromStart();
            }
        });
        mapFilterDebounce.setOnFinished(e -> searchMap());
        // Down / C-n / C-p hand navigation to the Canvas surface; Enter / Shift+Enter / F3 / Shift+F3 step
        // through the matches and Ctrl/Cmd+Enter opens the current one. Outside Emacs the keymap
        // binds C-n / C-p to New File / Print / Find File, and F3 to Find, which would run instead.
        mapFilterField()
                .getProperties()
                .put(
                        KeyDispatcher.CLAIMED_KEYS,
                        Set.of("C-n", "C-p", "f3", "S-f3", "enter", "S-enter", "C-enter", "Cmd-enter"));
        mapFilterField().addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            switch (e.getCode()) {
                case DOWN -> {
                    mapView.focusMap();
                    e.consume();
                }
                case ENTER -> {
                    resultsEnter(e);
                    e.consume();
                }
                case F3 -> {
                    if (!e.isControlDown() && !e.isAltDown() && !e.isMetaDown()) {
                        if (!resultsSearchNow()) {
                            mapView.resultsStep(e.isShiftDown() ? -1 : 1);
                        }
                        e.consume();
                    }
                }
                case N -> {
                    if (e.isControlDown()) {
                        mapView.moveSelection(1);
                        e.consume();
                    }
                }
                case P -> {
                    if (e.isControlDown()) {
                        mapView.moveSelection(-1);
                        e.consume();
                    }
                }
                default -> {}
            }
        });

        HBox filterRow = new HBox(mapFilterField(), ClearableField.clearButton(mapFilterField()));
        filterRow.getStyleClass().add("project-filter-bar");
        filterRow.setAlignment(Pos.CENTER);
        HBox.setHgrow(mapFilterField(), Priority.ALWAYS);
        ProjectMapResultsStrip strip = new ProjectMapResultsStrip(mapView, mapFilterField()::getText);
        mapResultsStrip = strip;
        mapView.setOnResultsChanged(strip::refresh);
        mapFilterField().textProperty().addListener((o, w, n) -> strip.refresh());
        // Everything the Map says goes to its own window's status line, never the editor's (A2).
        mapView.setOnStatus(mapStatusLine()::show);
        mapView.setOnSwitchCard(this::mapSwitchCard);
        mapView.setPicker(this::mapPick); // the lists the Map's commands pick from: working sets, trails, crumbs
        mapView.setOnSearchNotice(mapStatusLine()::showSearch);
        VBox content = new VBox(filterRow, strip, mapView, mapStatusLine());
        content.getStyleClass().add("project-map-window");
        VBox.setVgrow(mapView, Priority.ALWAYS);
        // The usual find keys reach the Map's search (B17): Find (Ctrl+F, Cmd+F, Emacs C-s) focuses the field,
        // Find Backward steps to the previous match. A card's own handler is asked first.
        content.getProperties().put(KeyDispatcher.HANDLED_COMMANDS, (Predicate<String>) this::resultsFindCommand);
        return content;
    }

    /** Enter in the Map's search field: the next match, Shift the previous, Ctrl/Cmd the current one opened. */
    private void resultsEnter(KeyEvent e) {
        if (resultsSearchNow()) {
            return; // typed faster than the search waits: Enter searches, and lands on the first match
        }
        if (e.isShortcutDown()) {
            mapView().resultsOpenCurrent();
        } else if (mapView().resultsStep(e.isShiftDown() ? -1 : 1)) {
            return;
        } else if (mapFilterField().getText().isBlank() || mapView().resultsAnswered()) {
            mapView().openSelection(); // nothing to step to: Enter opens the selection, as before
        }
    }

    /**
     * A key that steps through the matches came while the search was still waiting for typing to pause: the
     * Map still holds the previous query's matches, so the query typed is searched now instead. Whether it was.
     */
    private boolean resultsSearchNow() {
        if (mapFilterDebounce.getStatus() != Animation.Status.RUNNING) {
            return false;
        }
        mapFilterDebounce.stop();
        searchMap();
        return true;
    }

    /** {@code find.show} and {@code find.showBackward} while the Map window has the keyboard. */
    private boolean resultsFindCommand(String commandId) {
        switch (commandId) {
            case "find.show" -> {
                mapFilterField().requestFocus();
                mapFilterField().selectAll();
                return true;
            }
            case "find.showBackward" -> {
                if (!mapView().resultsStep(-1)) {
                    mapFilterField().requestFocus();
                    mapFilterField().selectAll();
                }
                return true;
            }
            case "file.find", "nav.gotoFile" -> { // Go to File (C-S-n, C-p) in the Map is its own file finder
                return mapGotoFile();
            }
            case "search.inFiles", "search.inFilesPopup" -> {
                return mapFindText(null); // Find in Files on the Map: the files' text, hits as cards (gap 10)
            }
            case "lsp.gotoSymbol" -> {
                return mapGotoSymbol();
            }
            case "git.nextChange", "git.previousChange" -> {
                // On the Map: the next hunk of the working tree's changes, in the Changes card.
                mapView().stepChange("git.nextChange".equals(commandId));
                return true;
            }
            case "todo.next", "todo.previous" -> {
                // On the Map: the next TODO of the whole project (Map gaps round 3, item 5).
                mapView().stepTodo("todo.next".equals(commandId));
                return true;
            }
            case "lsp.nextProblem", "lsp.previousProblem" -> {
                // On the Map (a card answers inside its own file first): the next problem of the whole project.
                mapView().stepProblem("lsp.nextProblem".equals(commandId));
                return true;
            }
            case "recent.jump", "buffer.jump" -> {
                return mapSwitchCard(); // Recent Files and Switch File on the Map: its open cards
            }
            default -> {
                // Go to Implementation, Find Usages… on a selected declaration row: answered as cards on the Map.
                return mapView().runRowNavigation(commandId);
            }
        }
    }

    /**
     * Go to File typed on the Map (Map code navigation): the editor's file finder over the Map window, starting in
     * the folder of the card the keyboard is in (or of the selected row); the file picked opens as a card on the Map,
     * and Back in it returns to that card. A file outside the Map's root, or a new one typed, goes to the editor.
     */
    private boolean mapGotoFile() {
        Path root = mapRoot;
        Stage owner = mapWindow().stage();
        if (root == null || owner == null) {
            return false;
        }
        ProjectMapPreview from = mapView().focusedCard();
        Path anchor = mapView().gotoAnchor(from);
        // where the finder starts, and whether the picked file is there, are looked at off the FX thread (PERF-01,
        // Pauta 6.2.0)
        OffFx.then(
                "map-goto-look",
                () -> anchor == null ? root : Files.isDirectory(anchor) ? anchor : anchor.getParent(),
                looked -> {
                    Path start = looked.value();
                    Path startDir = start == null ? root : start;
                    FileFinder finder = new FileFinder(
                            () -> startDir,
                            picked -> OffFx.then("map-goto-look", () -> Files.exists(picked), there -> {
                                if (!there.or(false) || !mapView().showOnMap(from, picked, -1, null)) {
                                    FileActions actions = fileActions;
                                    if (actions != null) {
                                        actions.openPicked(picked);
                                        raiseEditorWindow();
                                    }
                                }
                            }));
                    finder.setOverlayHost(mapWindow().overlayHost());
                    finder.show(owner);
                });
        return true;
    }

    /**
     * Recent Files or Switch File typed on the Map: a picker over the Map window of its open
     * cards in sight, the most recently used first, starting on the one before the card the keyboard is in, so Enter
     * goes back to it; typing filters them by name. The card picked comes into view with the keyboard in it. With no
     * card open, the status line says so.
     */
    boolean mapSwitchCard() {
        Stage owner = mapWindow().stage();
        if (owner == null) {
            return false;
        }
        List<MapCards.OpenCard> open = mapView().switchableCards();
        if (open.isEmpty()) {
            mapStatusLine().show(tr("project.map.switch.none"));
            return true;
        }
        MapCards.OpenCard start = mapView().switcherStart(open);
        QuickOpen<MapCards.OpenCard> switcher = new QuickOpen<>(
                tr("project.map.switch.title"),
                tr("project.map.switch.prompt"),
                () -> open,
                MapCards.OpenCard::label,
                mapView()::switcherDetail,
                mapView()::switchToCard);
        switcher.setItemIcon(ProjectMapView::switcherIcon);
        if (start != null) {
            switcher.setCurrentItem(() -> start);
        }
        switcher.setOverlayHost(mapWindow().overlayHost());
        switcher.show(owner);
        cardSwitcher = switcher;
        return true;
    }

    /**
     * A list to pick from over the Map window, for the Map's commands ({@link ProjectMapView.Picker}): {@code rows}
     * under {@code title}, starting on row {@code current}, the one picked handed to {@code chosen} by its index.
     */
    private void mapPick(String title, List<String> rows, int current, IntConsumer chosen) {
        Stage owner = mapWindow().stage();
        if (owner == null) {
            return;
        }
        List<Integer> indexes = IntStream.range(0, rows.size()).boxed().toList();
        QuickOpen<Integer> picker = new QuickOpen<>(
                title, tr("project.map.pick.prompt"), () -> indexes, rows::get, index -> "", chosen::accept);
        if (current >= 0 && current < rows.size()) {
            picker.setCurrentItem(() -> current);
        }
        picker.setOverlayHost(mapWindow().overlayHost());
        picker.show(owner);
    }

    /** The last card switcher shown, or null. For tests. */
    @Nullable
    QuickOpen<MapCards.OpenCard> cardSwitcher() {
        return cardSwitcher;
    }

    /**
     * Go to Symbol typed on the Map (Map code navigation): the editor's workspace-symbol picker over the Map window,
     * asked of the language server of the card the keyboard is in (or of the selected row's file), its one-line
     * selection the query as in the editor; the symbol picked opens as a card on the Map, its name selected, and Back
     * in it returns to that card. A library symbol goes to the editor. Without a server that answers, the Map's own
     * search is offered for an {@code @name} query.
     */
    private boolean mapGotoSymbol() {
        if (mapRoot == null) {
            return false;
        }
        ProjectMapPreview from = mapView().focusedCard();
        Path anchor = mapView().gotoAnchor(from);
        LspManager servers = mapServers;
        if (servers == null || anchor == null || !servers.supportsWorkspaceSymbols(anchor)) {
            mapStatusLine().show(tr("project.map.goto.symbolSearch"));
            mapFilterField().requestFocus();
            mapFilterField().setText("@");
            mapFilterField().end();
            return true;
        }
        Path asked = anchor;
        String selected = from == null ? null : from.editor().getSelectedText();
        String seed = selected != null && !selected.isBlank() && !selected.contains("\n") ? selected.strip() : "";
        new WorkspaceSymbolPopup(mapWindow().overlayHost(), new WorkspaceSymbolPopup.Ops() {
                    @Override
                    public Runnable query(
                            String text,
                            Consumer<List<LspManager.WorkspaceSymbolMatch>> partial,
                            Consumer<List<LspManager.WorkspaceSymbolMatch>> done) {
                        return servers.streamWorkspaceSymbols(
                                asked,
                                text,
                                ms -> partial.accept(SymbolRanking.withoutExcluded(ms, servers.javaFilteredTypes())),
                                ms -> done.accept(SymbolRanking.withoutExcluded(ms, servers.javaFilteredTypes())));
                    }

                    @Override
                    public void resolve(
                            LspManager.WorkspaceSymbolMatch match, Consumer<LspManager.WorkspaceSymbolMatch> cb) {
                        servers.resolveWorkspaceSymbol(match, cb);
                    }

                    @Override
                    public void open(LspManager.WorkspaceSymbolMatch match) {
                        Path file = match.file();
                        if (file != null && mapView().showOnMap(from, file, match.line(), match.name())) {
                            return;
                        }
                        FileActions actions = fileActions;
                        if (actions != null) {
                            actions.openWorkspaceSymbol(asked, match);
                            raiseEditorWindow();
                        }
                    }
                })
                .show(seed);
        return true;
    }

    /**
     * A file operation's outcome (move, undo, delete): told in the Map window's status line when the Map window
     * is the one in use — the operation was started there — else in the editor window's.
     */
    private void fileOpStatus(String message) {
        if (mapFocused()) {
            mapStatusLine().show(message);
        } else {
            onStatus.accept(message);
        }
    }

    /** The Map window's status line, built with the Map. */
    ProjectMapStatusLine mapStatusLine() {
        mapView();
        return Objects.requireNonNull(mapStatusLineNode);
    }

    /** The Map window's search field, built with the Map. */
    private TextField mapFilterField() {
        mapView();
        return Objects.requireNonNull(mapFilterFieldNode);
    }

    /** The Map window's results strip (tests). */
    ProjectMapResultsStrip mapResultsStrip() {
        ProjectMapResultsStrip strip = mapResultsStrip;
        if (strip == null) {
            throw new IllegalStateException("the Map window's content is built in the constructor");
        }
        return strip;
    }

    /**
     * Opens the Project Map in its own window, or brings that window forward when it is open already. The Map
     * never shows inside the Project tool window: it wants the room of a document, not of a side panel.
     */
    public void openMapWindow(boolean focus) {
        showMapWindow(focus, true);
    }

    /** {@code remember}: whether opening it is the user's choice to store (not a restore of what was stored). */
    private void showMapWindow(boolean focus, boolean remember) {
        boolean wasShowing = isMapShowing();
        if (!wasShowing) {
            if (root == null) {
                return;
            }
            // Opened (not brought forward): the Map maps what the tree shows now. Only an open Map keeps a
            // root of its own, in the window whose tree follows the active tab.
            if (!PathKeys.samePath(mapRoot, root)) {
                applyMapRoot(root);
            }
        }
        reopenMap = false;
        updateMapWindowTitle();
        mapWindow().show(editorWindow()); // its showing drives the Map's first load (and every reload on reopen)
        if (!wasShowing) {
            syncWatches();
            if (remember) {
                onMapWindowChanged.accept(true);
            }
            revealActiveFileOnOpen();
        }
        if (focus) {
            mapView().focusMap();
        }
    }

    /** Opened with nothing chosen on it (the root alone is selected): the Map starts at the file being edited. */
    private void revealActiveFileOnOpen() {
        Path selected = mapView().windowSelectedPath();
        if (activeFile != null && (selected == null || PathKeys.samePath(selected, mapRoot))) {
            mapView().revealPath(activeFile);
        }
    }

    /** Points the Map at {@code next}, which clears what it showed of the previous folder (its search too). */
    private void applyMapRoot(@Nullable Path next) {
        mapRoot = next;
        if (!mapBuilt()) {
            toMap(
                    "root",
                    () -> { // in its place among the other pushes, as it was made
                        mapView().setRoot(next);
                        mapView().setGitStatus(gitStatus);
                    });
            return;
        }
        mapView().setRoot(next);
        mapView().setGitStatus(gitStatus); // recompute changed-directory ancestry against the new root
        loading = true;
        mapFilterField().clear();
        loading = false;
        mapView().setQuery("");
        updateMapWindowTitle();
    }

    /**
     * Whether this window's tree root follows its active tab (the No Project window, with no remote folder
     * mounted). There an open Map keeps the folder it was opened on: opening a file from it, or switching to
     * a tab in another folder or to one with no folder at all, leaves it as it is. It takes the tree's root
     * again only when it is opened anew, or when {@link #revealActiveFileInMap} needs a file it does not hold.
     */
    public void setMapRootPinned(BooleanSupplier pinned) {
        mapRootPinned = pinned == null ? () -> false : pinned;
    }

    /** The folder the Map shows (it differs from {@link #getRoot()} only while pinned; tests). */
    @Nullable
    Path mapRoot() {
        return mapRoot;
    }

    /**
     * {@code projectMap.revealActiveFile}: opens the Map window (or brings it forward) and selects the active
     * file on it. A pinned Map that does not hold the file takes the tree's root first. Says so when there is
     * no file to reveal.
     */
    public void revealActiveFileInMap() {
        revealFileInMap(activeFile, true);
    }

    /**
     * Search Everywhere's Show in Map: a file row's file, or a symbol row's, selected on
     * the Map as the active file is by {@link #revealActiveFileInMap}. False for a row with no file.
     */
    public boolean showInMap(Object payload) {
        Path file = payload instanceof Path path ? path : payload instanceof SymbolIndex.Hit hit ? hit.file() : null;
        if (file == null) {
            return false;
        }
        revealFileInMap(file, false);
        return true;
    }

    /**
     * Opens (or raises) the Map window and selects {@code file} on it, re-rooting a pinned Map that lacks it;
     * {@code active}: the file is the active tab's, which the status names when there is none to show.
     */
    private void revealFileInMap(@Nullable Path file, boolean active) {
        if (file != null
                && root != null
                && mapRoot != null
                && !PathKeys.isAtOrUnder(file, mapRoot)
                && PathKeys.isAtOrUnder(file, root)) {
            applyMapRoot(root); // the open Map's pinned folder does not hold the file the user asked for
        }
        showMapWindow(true, true);
        if (!isMapShowing()) {
            return;
        }
        if (file == null || mapRoot == null || !PathKeys.isAtOrUnder(file, mapRoot)) {
            mapStatusLine()
                    .show( // said in the window that is now in front
                            active || file == null
                                    ? tr("status.projectMap.noActiveFile")
                                    : tr("project.map.status.notInMap", PathDisplay.fileName(file)));
            return;
        }
        mapView().revealPath(file);
    }

    /**
     * {@code project.toggleMapView}: opens the Map window, or closes it when it is the window in use — so the
     * one key both summons the Map and puts it away.
     */
    public void toggleMapView() {
        if (mapFocused()) {
            mapWindow().closeByUser();
            leaveMap();
        } else {
            openMapWindow(true);
        }
    }

    /** Whether the Project Map's window is open. */
    public boolean isMapShowing() {
        ProjectMapWindow window = mapWindow;
        return window != null && window.isShowing();
    }

    /**
     * The editor window this panel belongs to — the window holding the panel, or, while the Project tool
     * window is closed, the one the controller names. The Map window copies its look and closes with it.
     */
    void setEditorWindow(Supplier<javafx.stage.@Nullable Window> window) {
        editorWindow = window == null ? () -> null : window;
        toMap("editorFont", () -> mapView().setEditorFontSource(this::editorWindow)); // the cards use its editor font
    }

    /** What the Map window's scene gets, as the editor window's did: its key dispatcher. */
    void setMapSceneSetup(Consumer<Scene> setup) {
        toMap("sceneSetup", () -> mapWindow().setSceneSetup(setup));
    }

    private javafx.stage.@Nullable Window editorWindow() {
        Window own = getScene() == null ? null : getScene().getWindow();
        return own != null ? own : editorWindow.get();
    }

    private void updateMapWindowTitle() {
        Path name = mapRoot == null ? null : mapRoot.getFileName();
        mapWindow()
                .setTitle(
                        name == null
                                ? tr("project.map.windowTitleNoName")
                                : tr("project.map.windowTitle", name.toString()));
    }

    /** The Map window stopped showing (closed by the user, its editor window, or the project going away). */
    private void mapWindowHidden() {
        mapSearchGen.incrementAndGet(); // a search still in flight has nowhere to land
        syncWatches(); // the Map's open folders need no watching now; its cards keep their place
    }

    /**
     * Runs the Map window's search. Files and folders are matched in memory against the project's file list
     * ({@link com.editora.search.ProjectFileList}), built off the FX thread on the first search and kept current
     * from the watcher, so a search covers the whole project and a keystroke costs a scan, not a walk (Project
     * Map review 3 A1, A3). An {@code @name} query looks declarations up instead ({@link #searchMapSymbols}).
     */
    private void searchMap() {
        long gen = mapSearchGen.incrementAndGet(); // invalidate any in-flight Map search
        String q = mapFilterField().getText().trim();
        mapStatusLine().clearSearch(); // the previous query's notice
        mapView().setQuery(q);
        syncWatches();
        Path searchRoot = mapRoot;
        if (q.isEmpty() || searchRoot == null || !isMapShowing()) {
            return;
        }
        ProjectMapSearch.Query parsed = ProjectMapSearch.Query.parse(q);
        String text = parsed.text();
        if (!parsed.contents()) {
            mapTextScope = null; // Find in Folder's folder is the text search's
        }
        if (parsed.contents() && text.codePointCount(0, text.length()) < MIN_MAP_SEARCH_LENGTH) {
            mapView().setSearchMatches(q, List.of(), 0, false);
            mapStatusLine().showSearch(tr("project.map.status.textPrompt", textScopeName(searchRoot)));
            return;
        }
        if (text.codePointCount(0, text.length()) < MIN_MAP_SEARCH_LENGTH) {
            // One character matches most of a project: opening the folders of 300 matches and drawing them
            // stalled every window for a third of a second on a mid-size repository. It filters the rows already
            // on the map instead, and the status says how to search the whole project.
            mapView().setSearchMatches(q, List.of(), 0, false);
            mapStatusLine().showSearch(tr("project.map.status.searchTooShort", MIN_MAP_SEARCH_LENGTH));
            return;
        }
        if (parsed.symbols()) {
            searchMapSymbols(gen, q, text, searchRoot);
            return;
        }
        if (parsed.contents()) {
            searchMapText(gen, q, text, searchRoot);
            return;
        }
        BooleanSupplier superseded = () -> gen != mapSearchGen.get();
        resultsSayListingHost(searchRoot);
        submitUnlessDisposed(searchExecutor, () -> {
            if (superseded.getAsBoolean()) {
                return; // a newer keystroke is queued behind this one: its answer is the one to show
            }
            // A list marked out of date answers now and is listed again after (and the query asked again).
            ProjectMapSearchResult found = projectIndex.search(
                    searchRoot,
                    q,
                    ProjectIndex.Kinds.FILES_AND_FOLDERS,
                    ProjectMapSearch.MAX_MATCHES,
                    ProjectIndex.Freshness.AS_LISTED,
                    superseded);
            if (found == null) {
                return;
            }
            Platform.runLater(() -> {
                if (gen != mapSearchGen.get() || !isMapShowing()) {
                    return;
                }
                mapStatusLine().clearSearch(); // "listing the files on host…" is over
                mapView().setSearchMatches(found);
            });
        });
    }

    /**
     * Keeps the project index current: each path an in-app operation or a watch event touched is looked at again,
     * on the search thread (it touches the disk). Any thread.
     */
    private void searchFilesChanged(Collection<Path> paths) {
        projectIndex.changed(paths);
    }

    /** The watcher's view of a batch: what came or went (a rewritten file changes no name). */
    private void searchFilesChanged(List<FsChange> batch, boolean overflow) {
        if (overflow) {
            projectIndex.markStale(); // events were lost: only a new listing knows what changed
        }
        List<Path> touched = new ArrayList<>();
        for (FsChange change : batch) {
            if (change.kind() != FsKind.CHANGED) {
                touched.add(change.path());
            }
        }
        searchFilesChanged(touched);
    }

    // --- The Map's text search (%text; Map code browser gap 10) ----------------------------------------------------

    /** The folder Find in Folder… limited the text search to; null: the Map's whole folder. */
    private @Nullable Path mapTextScope;

    /**
     * Find in Files typed in the Map window, or a folder row's Find in Folder…: the Map's search set to the files'
     * text ({@code %}), limited to {@code folder} (null: the Map's folder), what was typed in the field searched for.
     */
    boolean mapFindText(@Nullable Path folder) {
        Path root = mapRoot;
        if (root == null) {
            return false;
        }
        Path scope = folder == null ? null : folder.toAbsolutePath().normalize();
        mapTextScope = scope != null && !scope.equals(root) && scope.startsWith(root) ? scope : null;
        String typed = mapFilterField().getText().strip();
        // What was typed carries over: the text of a text search, or a name searched for (its @ or # dropped).
        String text =
                typed.startsWith(ProjectMapSearch.CONTENTS_SIGIL) || typed.startsWith("@") || typed.startsWith("#")
                        ? typed.substring(1).strip()
                        : typed;
        String query = ProjectMapSearch.CONTENTS_SIGIL + text;
        mapFilterField().setText(query);
        mapFilterField().requestFocus();
        mapFilterField().positionCaret(query.length());
        mapFilterDebounce.stop();
        searchMap(); // the prompt, or the search again in the new folder
        return true;
    }

    /** Where the text search looks: Find in Folder's folder, while it is under {@code root}; else {@code root}. */
    private Path textScope(Path root) {
        Path scope = mapTextScope;
        return scope != null && scope.startsWith(root) ? scope : root;
    }

    /** How the status line names where the text search looks: the folder's project path, or the Map's folder. */
    private String textScopeName(Path root) {
        Path scope = textScope(root);
        return scope.equals(root)
                ? PathDisplay.fileName(root)
                : root.relativize(scope).toString().replace('\\', '/');
    }

    /**
     * Searches the files' text for {@code text} — any case unless it has a capital, as typed — under the Map's folder
     * or Find in Folder's, through the window's Find in Files: each line found a match, the files holding them
     * standing out on the map; stepping opens each line's card (gap 10).
     */
    private void searchMapText(long gen, String q, String text, Path root) {
        FileActions ops = fileActions;
        Path scope = textScope(root);
        if (ops == null) {
            mapView().setSearchMatches(new ProjectMapSearchResult(q, List.of(), 0, false));
            return;
        }
        String where = textScopeName(root);
        if (!scope.equals(root)) {
            mapStatusLine().showSearch(tr("project.map.status.textIn", where));
        }
        boolean caseSensitive = !text.equals(text.toLowerCase(Locale.ROOT));
        ops.searchText(new SearchQuery(text, caseSensitive, false, false), scope, outcome -> {
            if (gen != mapSearchGen.get() || !isMapShowing()) {
                return;
            }
            mapView().setSearchMatches(textMatches(q, root, outcome)); // the notice says when it stopped short
        });
    }

    /**
     * A text search's {@code outcome} as the Map's search answer for {@code query}: each line found under {@code
     * root} one match (its file, 0-based line and its text, trimmed), in the order found, at most {@link
     * ProjectMapSearch#MAX_MATCHES}; empty for none. Pure.
     */
    static ProjectMapSearchResult textMatches(String query, Path root, SearchService.@Nullable Outcome outcome) {
        if (outcome == null) {
            return new ProjectMapSearchResult(query, List.of(), 0, false);
        }
        List<ProjectMapSearchResult.Match> matches = new ArrayList<>();
        for (FileResult file : outcome.files()) {
            Path path = file.file().toAbsolutePath().normalize();
            if (!path.startsWith(root)) {
                continue; // an open buffer outside the Map's folder
            }
            String relative = root.relativize(path).toString().replace('\\', '/');
            for (LineMatch line : file.matches()) {
                if (matches.size() == ProjectMapSearch.MAX_MATCHES) {
                    break;
                }
                String shown = line.lineText().strip();
                if (shown.length() > MAX_TEXT_MATCH) {
                    shown = shown.substring(0, MAX_TEXT_MATCH) + "…";
                }
                matches.add(ProjectMapSearchResult.Match.text(path, relative, line.line() - 1, shown));
            }
        }
        return new ProjectMapSearchResult(query, matches, outcome.totalMatches(), outcome.truncated());
    }

    /** How much of a found line a results row shows. */
    static final int MAX_TEXT_MATCH = 160;

    /**
     * An {@code @name} query: declarations from the symbol index and the language servers (Project Map review 3
     * E2). The index is built on the first such query; the status says so meanwhile.
     */
    private void searchMapSymbols(long gen, String q, String text, Path root) {
        ProjectMapSymbolSearch.Source source = mapSymbols;
        if (source == null) {
            mapView().setSearchMatches(new ProjectMapSearchResult(q, List.of(), 0, false));
            return;
        }
        source.find(
                root,
                text,
                mapOpenFiles.get(),
                (matches, done) -> {
                    if (gen != mapSearchGen.get() || !isMapShowing()) {
                        return;
                    }
                    mapView().setSearchMatches(new ProjectMapSearchResult(q, matches, matches.size(), false));
                },
                message -> {
                    if (gen == mapSearchGen.get()) {
                        mapStatusLine().showSearch(message);
                    }
                });
    }

    /**
     * The first search of a remote project lists its files on the host first, which takes a moment: the status
     * line says so meanwhile. Nothing when the list is in hand or the project is local.
     */
    private void resultsSayListingHost(Path root) {
        if (Vfs.isLocal(root) || projectIndex.held(root) != null) {
            return;
        }
        String host = null;
        try {
            host = root.toUri().getHost();
        } catch (RuntimeException unavailable) {
            // no URI for this file system: the notice names no host
        }
        mapStatusLine()
                .showSearch(
                        host == null || host.isBlank()
                                ? tr("project.map.status.searchingRemote")
                                : tr("project.map.status.searchingHost", host));
    }

    /** The window's AI, for the Map's Explain with AI on cards and folder rows (Map gaps round 3, item 7). */
    void setMapAi(ProjectMapView.MapAi ai) {
        toMap("ai", () -> mapView().setMapAi(ai));
    }

    /** The editor's coverage report, for the Map's rows and cards (Map gaps round 3, item 8). */
    void setMapCoverage(CoverageReport report) {
        toMap("coverage", () -> mapView().setCoverage(report));
    }

    /** A scan of the project's TODO comments (the TODO window's), for the Map's rows. */
    void setMapTodos(TodoService.Outcome outcome) {
        toMap("todos", () -> mapView().setTodos(outcome));
    }

    /**
     * The Spring Boot server's bean index of {@code folder} (the Map's, when it asked), for the Map's Spring layer;
     * {@code waiting} while the server running for it has not read the project yet.
     */
    void setMapSpring(Path folder, List<com.editora.lsp.SpringBootBeans.Bean> beans, boolean waiting) {
        toMap("spring", () -> mapView().setSpring(folder, beans, waiting));
    }

    /** The Spring Boot server's bean index of {@code project} changed: the Map asks again when it shows that project. */
    void mapSpringIndexUpdated(Path project) {
        ifMapBuilt(view -> view.springIndexUpdated(project));
    }

    /** What the Map runs to ask for its folder's bean index, while it shows. */
    void setOnMapWantsSpring(Consumer<Path> ask) {
        toMap("springAsk", () -> mapView().setOnWantSpring(ask));
    }

    /**
     * What the Map runs to ask for a new scan of the project's TODOs, while it shows: given the folders whose files
     * changed, or null for a whole scan.
     */
    void setOnMapWantsTodos(Consumer<@Nullable Set<Path>> ask) {
        toMap("todosAsk", () -> mapView().setOnWantTodos(ask));
    }

    /** The errors and warnings of the editor's Problems window, for the Map's rows. */
    void setMapProblems(Map<Path, List<LspDiagnostic>> byFile) {
        toMap("problems", () -> mapView().setProblems(byFile));
    }

    /** Where the Map's code cards read which of the editor's reading aids to show. */
    void setMapCardAids(Supplier<MapCardAids> aids) {
        toMap("cardAids", () -> mapView().setCardAids(aids));
    }

    /** The editor's settings changed: the Map's code cards follow them. */
    void applyMapCardAids() {
        ifMapBuilt(ProjectMapView::applyCardAids);
    }

    /** Where the Map's {@code @name} queries look declarations up; without one they find none. */
    void setMapSymbolSearch(ProjectMapSymbolSearch.@Nullable Source source) {
        mapSymbols = source;
    }

    /**
     * Shares the window's indexes both ways: the Map's {@code @name} queries ask the symbol index and the language
     * servers, Show References / Callers as Cards ask the servers and the file list, and Search Everywhere's file
     * results come from this panel's project index (Map refactor stage 2).
     */
    void shareIndexes(IndexCoordinator index, com.editora.lsp.@Nullable LspManager lsp) {
        mapServers = lsp;
        setMapSymbolSearch(new ProjectMapSymbolSearch(index, lsp)::find);
        // Show References / Callers as Cards
        toMap("linkSource", () -> mapView().setLinkSource(new ProjectMapLinkSearch(lsp, projectIndex)));
        index.setFileIndex(projectIndex);
        toMap(
                "closedFileSymbols",
                () -> mapView().setClosedFileSymbols(lsp == null ? null : cardsClosedFileSymbols(lsp)));
    }

    /**
     * The Map's outlines of files with no tab from a language server already running in this window (Map explore
     * round, position 10): it is asked, never started.
     */
    private static ProjectMapStructure.ClosedFileSymbols cardsClosedFileSymbols(LspManager lsp) {
        return new ProjectMapStructure.ClosedFileSymbols() {
            @Override
            public boolean serves(Path file) {
                return lsp.outlinesClosedFile(file);
            }

            @Override
            public void symbols(Path file, String text, Consumer<java.util.@Nullable List<SymbolNode>> found) {
                lsp.closedFileSymbols(file, text, found);
            }
        };
    }

    /** The project index the Map search, Search Everywhere's files and the tree's filter share. */
    ProjectIndex projectIndex() {
        return projectIndex;
    }

    /**
     * The Map search's file list of {@code root}, made on the search thread if there is none yet, for the Map's
     * Overview card and folder tooltips. Called off the FX thread; null when gone.
     */
    private ProjectFileList.@Nullable Snapshot layoutOverviewFiles(Path root) {
        try {
            return searchExecutor.submit(() -> projectIndex.snapshot(root)).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (ExecutionException | RejectedExecutionException e) {
            return null;
        }
    }

    /** The Map search's file list as it is now (tests); null before the first search. */
    com.editora.search.@Nullable ProjectFileList mapFileListForTest() {
        Path current = mapRoot;
        return current == null ? null : projectIndex.heldForTest(current);
    }

    /** Re-runs a Map search on show, after a setting changed what it finds. */
    private void searchMapAgain() {
        if (mapRoot != null && isMapShowing() && !mapFilterField().getText().isBlank()) {
            searchMap();
        }
    }

    /** Escape on the Map with nothing left to dismiss: back to the editor, in the editor window. */
    private void leaveMap() {
        raiseEditorWindow();
        onFocusEditor.run();
    }

    /** A file opened from the Map (its rows or a preview card): opened in the editor, which comes forward. */
    private void openFromMap(Path file) {
        onOpenFile.accept(file);
        raiseEditorWindow();
    }

    /**
     * Brings the editor window in front of the Map window when the user is working in the Map — what they
     * asked for (a file, a diff, a prompt for a name) happens there, and the Map window may be covering it.
     */
    private void raiseEditorWindow() {
        if (mapFocused() && editorWindow() instanceof Stage editor) {
            editor.toFront();
            editor.requestFocus();
        }
    }

    /** Property on a menu item whose action stays in the Map window (its own dialog, or nothing to show). */
    static final String STAYS_IN_MAP = "editora.project.staysInMap";

    /**
     * The Map window's copy of a row's context menu: each item that does its work in the editor window
     * brings that window forward first. Rename, New Folder and Delete stay: they ask over the Map.
     */
    private ContextMenu raisingEditorWindow(ContextMenu menu) {
        raiseFromItems(menu.getItems());
        // Some items are filled in as the menu opens; wrap those too.
        menu.addEventHandler(WindowEvent.WINDOW_SHOWN, e -> raiseFromItems(menu.getItems()));
        return menu;
    }

    private void raiseFromItems(List<MenuItem> items) {
        for (MenuItem item : items) {
            if (item instanceof Menu sub) {
                raiseFromItems(sub.getItems());
                if (sub.getProperties().putIfAbsent(STAYS_IN_MAP + ".hooked", Boolean.TRUE) == null) {
                    sub.addEventHandler(Menu.ON_SHOWN, e -> raiseFromItems(sub.getItems()));
                }
                continue;
            }
            EventHandler<ActionEvent> action = item.getOnAction();
            if (action == null || item.getProperties().containsKey(STAYS_IN_MAP)) {
                continue;
            }
            item.getProperties().put(STAYS_IN_MAP, Boolean.FALSE); // wrapped once, never twice
            item.setOnAction(e -> {
                raiseEditorWindow();
                action.handle(e);
            });
        }
    }

    /**
     * Where a name is asked for: in the Map window's own overlay while the user works there; else in the
     * editor window's.
     */
    private OverlayInput.@Nullable Prompt activePrompt() {
        Function<OverlayHost, OverlayInput.Prompt> in = promptIn;
        if (mapFocused() && in != null) {
            return in.apply(mapWindow().overlayHost());
        }
        return prompt;
    }

    /** The in-scene prompt shown in a given overlay host — the Map window's, while the user works there. */
    private java.util.function.@Nullable Function<OverlayHost, OverlayInput.Prompt> promptIn;

    /** Injects how a name is asked for in another window's overlay host (the Map window's). */
    public void setPromptIn(Function<OverlayHost, OverlayInput.Prompt> promptIn) {
        this.promptIn = promptIn;
    }

    /** Where the Map's working sets and trails ask for a name or a note: the Map window's overlay. */
    private void viewsPrompt(String title, String label, String initial, Consumer<String> onAccept) {
        Function<OverlayHost, OverlayInput.Prompt> in = promptIn;
        OverlayInput.Prompt shown = in != null ? in.apply(mapWindow().overlayHost()) : prompt;
        if (shown != null) {
            shown.show(title, label, initial, onAccept);
        }
    }

    /** Test seam for {@link #promptIn}: the one prompt, whichever window asks. */
    void setMapPromptForTest(OverlayInput.Prompt prompt) {
        Objects.requireNonNull(prompt, "prompt");
        this.promptIn = host -> prompt;
    }

    /** Whose window a file-operation dialog belongs over: the Map's while the user works there. */
    private javafx.stage.@Nullable Window dialogOwner() {
        if (mapFocused()) {
            return mapWindow().stage();
        }
        return getScene() == null ? editorWindow() : getScene().getWindow();
    }

    /** Open editor files, so the Map's Open / Modified chips can mark the collapsed folders that hold them. */
    public void setOpenFiles(Supplier<Collection<Path>> openFiles) {
        toMap("openFiles", () -> mapView().setOpenFiles(openFiles));
        mapOpenFiles = openFiles == null ? List::of : openFiles;
    }

    /** Re-renders the visible tree cells so each file's modified marker/color reflects current state. */
    public void refreshModified() {
        tree.refresh();
        ifMapBuilt(ProjectMapView::refreshStates);
    }

    /** Refreshes the Map's open-tab markers after the editor's tab membership changes. */
    public void refreshOpenFiles() {
        tree.refresh();
        ifMapBuilt(ProjectMapView::refreshStates);
    }

    /** Re-renders bookmark and Personal Note indicators in both Project views. */
    public void refreshMarkers() {
        tree.refresh();
        ifMapBuilt(view -> {
            view.refreshStates();
            view.refreshCardGutters();
        });
    }

    /** Where the Map cards' gutters read breakpoints, bookmarks, ▶ and change bars. */
    void setCardGutterSource(MapCardGutter.Source source) {
        toMap(
                "cardGutterSource",
                () -> mapView().setCardGutterSource(new MapCardGutter.Source() {
                    @Override
                    public MapCardGutter.Marks marks(Path file) {
                        return source.marks(file);
                    }

                    @Override
                    public void changes(Path file, Consumer<MapCardGutter.@Nullable Changes> found) {
                        source.changes(file, found);
                    }

                    @Override
                    public void toggleBreakpoint(Path file, int line, String text) {
                        source.toggleBreakpoint(file, line, text);
                    }

                    @Override
                    public void run(Path file, MapCardGutter.Run run) {
                        source.run(file, run);
                        raiseEditorWindow(); // the run's output is in the editor window
                    }
                }));
    }

    /** A breakpoint or a bookmark was stored: the Map cards' gutters show it. */
    void refreshCardGutters() {
        ifMapBuilt(ProjectMapView::refreshCardGutters);
    }

    /** The debugger shows {@code stop}: the Map follows it, when it is set to. */
    void setDebugStop(MapDebugStop stop) {
        toMap("debugStop", () -> mapView().setDebugStop(stop));
    }

    /** Where a frame picked in the Map's call stack goes: the debugger, which shows it. */
    void setOnDebugFramePicked(Consumer<DapModels.StackFrameInfo> pick) {
        toMap("debugFramePicked", () -> mapView().setOnDebugFramePicked(pick));
    }

    /** Updates the active-file marker used for current-file emphasis in the tree. */
    public void setActiveFile(@Nullable Path file) {
        Path next = file == null ? null : file.toAbsolutePath().normalize();
        if (PathKeys.samePath(activeFile, next)) {
            return;
        }
        activeFile = next;
        tree.refresh();
        ifMapBuilt(ProjectMapView::refreshStates);
        if (next != null && isMapShowing() && mapRoot != null && PathKeys.isAtOrUnder(next, mapRoot)) {
            if (mapView().isFollowActiveFile() || createdFromMap(next)) {
                mapView().revealPath(next); // "Always select opened file", or the file New ▸ just made from the Map
            }
        }
    }

    /** How long after New ▸ on a Map row the file it opens is taken to be that one (the name prompt is open). */
    private static final long MAP_NEW_FILE_WINDOW_MS = 5 * 60_000L;

    /** Whether {@code file} is the one New ▸ on a Map row asked for: opened in that folder since. Once only. */
    private boolean createdFromMap(Path file) {
        Path folder = mapNewFileFolder;
        if (folder == null || System.currentTimeMillis() - mapNewFileAt > MAP_NEW_FILE_WINDOW_MS) {
            return false;
        }
        // an opened tab's path is a file: no look at the disk needed (PERF-01, Pauta 6.2.0)
        if (!PathKeys.isAtOrUnder(file, folder)) {
            return false;
        }
        mapNewFileFolder = null;
        return true;
    }

    /** A folder or file just created from a Map row: shown and selected on the Map, as the tree reveals it. */
    private void revealCreatedOnMap(TreeItem<Path> origin, Path created) {
        if (origin instanceof MapRowItem && isMapShowing()) {
            mapView().revealPath(created);
        }
    }

    /**
     * A Map row's stand-in for the tree item the shared row actions take: a detached item, so expanding it
     * reveals nothing; what it was made for is the Map, which reveals the result itself.
     */
    private static final class MapRowItem extends TreeItem<Path> {
        MapRowItem(Path path) {
            super(path);
        }
    }

    /** Reveals and selects a file or folder in the project tree. */
    public void revealPath(Path path) {
        if (path == null || root == null) {
            return;
        }
        Path target = path.toAbsolutePath().normalize();
        if (!(tree.getRoot() instanceof PathItem item)
                || !PathKeys.isAtOrUnder(target, root.toAbsolutePath().normalize())) {
            return;
        }
        pendingTreeReveal = target;
        continuePendingReveal(item);
    }

    /** Continues an asynchronous tree reveal as each directory level finishes loading. */
    private void continuePendingReveal(PathItem rootItem) {
        Path target = pendingTreeReveal;
        Path projectRoot = root; // set whenever a reveal is pending (setRoot clears both)
        if (target == null || projectRoot == null) {
            return;
        }
        TreeItem<Path> current = rootItem;
        current.setExpanded(true);
        Path relative = projectRoot.toAbsolutePath().normalize().relativize(target);
        for (Path segment : relative) {
            TreeItem<Path> next = current.getChildren().stream()
                    .filter(child -> child.getValue().getFileName().equals(segment))
                    .findFirst()
                    .orElse(null);
            if (next == null) {
                if (current instanceof PathItem pathItem && !pathItem.childrenReady) {
                    return;
                }
                pendingTreeReveal = null;
                return;
            }
            current = next;
            if (!current.isLeaf()) {
                current.setExpanded(true);
            }
        }
        tree.getSelectionModel().select(current);
        tree.scrollTo(tree.getRow(current));
        tree.requestFocus();
        pendingTreeReveal = null;
    }

    /** Clears the tree's filter and reveals {@code path} in the project tree. */
    public void revealPathInTree(Path path) {
        loading = true;
        filterField.clear();
        loading = false;
        rebuildBody();
        revealPath(path);
    }

    /** Marks {@code files} as having agent changes you have not reviewed, and redraws the rows. */
    public void setAgentPending(Set<Path> files) {
        Set<Path> given = files == null ? Set.of() : Set.copyOf(files);
        if (!given.equals(agentPending)) {
            agentPending = given;
            tree.refresh();
        }
    }

    /**
     * Sets the per-file Git working-tree status (absolute normalized path → {@link com.editora.git.GitFileStatus},
     * from {@code GitFileStatus.byPath}) used to color the tree IntelliJ-style, and re-renders the cells. Also
     * derives the set of directories that contain a changed descendant (so folders hint at nested changes).
     * Pushed by the Git coordinator on each status refresh; an empty map clears the coloring (Git off / clean).
     */
    public void setGitStatus(Map<Path, GitFileStatus> byPath) {
        Map<Path, GitFileStatus> given = byPath == null ? Map.of() : byPath;
        if (given.equals(gitStatus) && Objects.equals(root, gitStatusRoot)) {
            ifMapBuilt(
                    ProjectMapView
                            ::activityGitRefreshed); // a commit or pull on a clean tree still moves HEAD: one rev-parse
            return; // an unchanged status (most Git refreshes): no ancestor walk, no tree redraw, no Map push
        }
        gitStatusRoot = root;
        gitStatus = given;
        Set<Path> dirs = new HashSet<>();
        for (Path file : gitStatus.keySet()) {
            for (Path dir = file.getParent();
                    dir != null && !dir.equals(root) && root != null && dir.startsWith(root);
                    dir = dir.getParent()) {
                if (!dirs.add(dir)) {
                    break; // this ancestor (and everything above it) is already recorded
                }
            }
        }
        gitChangedDirs = dirs;
        tree.refresh();
        Map<Path, GitFileStatus> status = gitStatus;
        toMap("gitStatus", () -> mapView().setGitStatus(status));
    }

    /**
     * Re-scans the tree against the current filesystem so files/folders added or removed outside Editora
     * show up. Preserves the expanded folders and the selection. No-op while filtering or with no project.
     * Cheap: only re-lists directories that are currently expanded. Called on window focus-regain. The Map,
     * while its window is open, reloads too.
     */
    public void refreshTree() {
        refreshTree(false);
    }

    /**
     * As {@link #refreshTree()}, for a real focus regain (Editora came back from another program): the Map
     * keeps each watched folder's listing whose modification time did not move instead of listing it again.
     */
    public void refreshTreeOnRegain() {
        refreshTree(true);
    }

    private void refreshTree(boolean regain) {
        treeRefreshCountForTest++;
        if (regain) {
            // What changed in folders nobody watches, found by their modification times before the next search
            // (F4): a whole walk of the project after every focus regain made the filter wait for it.
            projectIndex.revalidate();
        } else {
            projectIndex.markStale(); // a refresh asked for: the next search lists again
        }
        GitPathScope.learnRemote(root, false); // a repository made or removed there since (at most once a minute)
        if (isMapShowing()) {
            if (regain) {
                mapView().revalidate();
            } else {
                mapView().refresh();
            }
        }
        if (root == null || filtering || !(tree.getRoot() instanceof PathItem rootItem)) {
            return;
        }
        List<PathItem> expanded = new ArrayList<>();
        collectExpandedItems(rootItem, expanded);
        expanded.forEach(PathItem::refresh);
    }

    /** Re-lists just {@code dirs} (those the tree currently shows expanded); the rest of the tree is untouched. */
    private void refreshDirectories(Collection<Path> dirs) {
        if (isMapShowing()) {
            mapView().refresh(dirs); // the Map lists these again and reuses the rest
        }
        if (root == null || filtering || !(tree.getRoot() instanceof PathItem rootItem)) {
            return;
        }
        for (Path dir : dirs) {
            if (findVisible(rootItem, dir) instanceof PathItem item && item.isExpanded()) {
                item.refresh();
            }
        }
    }

    /** Whether the tree already has a row for {@code path} (so a save of it adds nothing to show). */
    private boolean treeShows(Path path) {
        return !filtering && tree.getRoot() instanceof PathItem rootItem && findVisible(rootItem, path) != null;
    }

    /**
     * Records that Editora itself just wrote {@code file} (a completed save), so the watch events that write
     * produces are not taken for an external change. FX thread.
     */
    public void noteLocalWrite(Path file) {
        if (file != null) {
            searchFilesChanged(List.of(file)); // a first save adds a name to the Map search's file list
        }
        if (file == null || watchService == null || !Vfs.isLocal(file)) {
            return;
        }
        long now = localWriteClockForTest.getAsLong();
        localWrites.values().removeIf(at -> now - at >= localWriteWindowMs);
        localWrites.put(file.toAbsolutePath().normalize(), now);
        Path parent = file.toAbsolutePath().normalize().getParent();
        if (parent != null) {
            ifMapBuilt(
                    view -> view.listingsChanged(List.of(parent))); // its size and time changed; no entry came or went
        }
    }

    /**
     * How long after Editora wrote a file the watcher's events for that file are taken for the write. It has
     * to outlast the watcher's own delay: a polling watcher reports a save up to a whole interval later, which
     * is longer than the window a native one needs — so on macOS a save Editora made itself came back as
     * somebody else's change, and refreshed Git, the diffs and the index after it.
     */
    static long localWriteWindowMs(boolean pollingWatcher) {
        return SELF_CHANGE_WINDOW_MS + (pollingWatcher ? POLLING_WATCH_INTERVAL_MS : 0);
    }

    /** Whether {@code service} is the JDK's polling watcher rather than one the OS notifies. */
    static boolean isPollingWatcher(WatchService service) {
        return service != null
                && "PollingWatchService".equals(service.getClass().getSimpleName());
    }

    /** {@link #noteLocalWrite(Path)} for a caller whose window may have no panel (a test host). */
    static void noteLocalWriteIfAny(ProjectPanel panel, Path file) {
        if (panel != null) {
            panel.noteLocalWrite(file);
        }
    }

    private boolean recentlyWrittenLocally(Path path) {
        Long at = localWrites.get(path.toAbsolutePath().normalize());
        return at != null && localWriteClockForTest.getAsLong() - at < localWriteWindowMs;
    }

    /** The debounced half of the watcher: applies what accumulated since the last tick. FX thread. */
    private void applyWatchChanges() {
        if (disposed) {
            return;
        }
        // Events for what an in-app rename, move, delete or create touched are its echo: that operation already
        // refreshed the tree. Everything else in the batch is applied as usual.
        ProjectWatchChanges.Plan plan = watchChanges.drain(this::recentlyWrittenLocally, this::changedLocally);
        if (plan.relistAll()) {
            refreshTree();
        } else {
            Set<Path> dirs = new LinkedHashSet<>(plan.relistDirs());
            for (Path written : plan.localWrites()) {
                if (written.getParent() != null && (isMapShowing() || !treeShows(written))) {
                    dirs.add(written.getParent()); // a first save of a new file: the row is still missing
                }
            }
            if (!dirs.isEmpty()) {
                refreshDirectories(dirs);
            }
        }
        syncWatches(); // a newly-created folder that's expanded would need watching
        if (plan.hasExternal()) {
            Set<Path> rewritten = new HashSet<>();
            for (FsChange change : plan.external()) {
                if (change.kind() == FsKind.CHANGED && change.path().getParent() != null) {
                    rewritten.add(change.path().getParent());
                }
            }
            ifMapBuilt(view -> {
                view.listingsChanged(rewritten); // a rewritten file's size and time, read with its next listing
                view.filesChangedOnDisk(); // a Map preview card re-reads a file that was rewritten
            });
            // An external change → refresh Git/Commit stripe, build markers, diffs (#529).
            queuedExternal.addAll(plan.external());
            queuedUnknown |= plan.unknown();
            long sinceLast = externalThrottleClockForTest.getAsLong() - lastExternalNotifyMs;
            // Entries that came or went are listed above at once; what they cost Git, the build tools and the diffs
            // waits for the throttle like a rewrite does (F2), with a flush at its end.
            if (ProjectWatchChanges.flushNow(plan.unknown(), sinceLast, MODIFY_THROTTLE_MS)) {
                flushExternal();
            } else if (externalThrottle.getStatus() != Animation.Status.RUNNING) {
                externalThrottle.setDuration(Duration.millis((double) (MODIFY_THROTTLE_MS - sinceLast)));
                externalThrottle.playFromStart();
            }
        }
    }

    private void flushExternal() {
        externalThrottle.stop();
        if (disposed || (queuedExternal.isEmpty() && !queuedUnknown)) {
            return;
        }
        watchIgnoreFor(root, queuedExternal);
        ProjectWatchChanges.Plan plan =
                new ProjectWatchChanges.Plan(false, Set.of(), List.of(), List.copyOf(queuedExternal), queuedUnknown);
        queuedExternal.clear();
        queuedUnknown = false;
        lastExternalNotifyMs = externalThrottleClockForTest.getAsLong();
        onExternalChange.accept(plan);
    }

    /** The root's {@code .gitignore} rules as git reads them, for {@link #mayChangeGitStatus}; loaded off FX. */
    private volatile GitignoreFilter watchIgnore = GitignoreFilter.NONE;
    /** The root {@link #watchIgnore} was loaded for (FX thread). */
    private @Nullable Path watchIgnoreRoot;

    /** Keeps {@link #watchIgnore} for {@code root}: (re)loaded off FX for a new root or a changed .gitignore. */
    private void watchIgnoreFor(@Nullable Path root, List<FsChange> changes) {
        boolean stale = !Objects.equals(root, watchIgnoreRoot);
        for (int i = 0; !stale && i < changes.size(); i++) {
            stale = ".gitignore".equals(String.valueOf(changes.get(i).path().getFileName()));
        }
        if (!stale) {
            return;
        }
        watchIgnoreRoot = root;
        watchIgnore = GitignoreFilter.NONE; // every change counts until the rules are read
        if (root == null || !Vfs.isLocal(root)) {
            return;
        }
        watchWork.execute(() -> {
            GitignoreFilter loaded = GitignoreFilter.load(root, false);
            Platform.runLater(() -> {
                if (root.equals(watchIgnoreRoot)) {
                    watchIgnore = loaded;
                }
            });
        });
    }

    /**
     * Whether external {@code changes} may change {@code git status} (see
     * {@link ProjectWatchChanges#mayChangeGitStatus}): the window leaves Git alone for a batch wholly inside
     * gitignored paths, such as a build's output folder.
     */
    public boolean mayChangeGitStatus(List<FsChange> changes, boolean complete) {
        return ProjectWatchChanges.mayChangeGitStatus(changes, complete, root, watchIgnore);
    }

    /** Every expanded directory row whose children are loaded, parents before children. */
    private static void collectExpandedItems(TreeItem<Path> item, List<PathItem> out) {
        if (!item.isExpanded() || !(item instanceof PathItem dir)) {
            return;
        }
        out.add(dir);
        for (TreeItem<Path> child : item.getChildren()) {
            collectExpandedItems(child, out);
        }
    }

    /** Collects the paths of every currently-expanded directory (children are already loaded). */
    private static void collectExpanded(TreeItem<Path> item, Set<Path> out) {
        if (!item.isExpanded()) {
            return;
        }
        out.add(item.getValue());
        for (TreeItem<Path> child : item.getChildren()) {
            collectExpanded(child, out);
        }
    }

    /** Finds a (visible) tree item for {@code target} among the expanded items, or null if gone. */
    private static @Nullable TreeItem<Path> findVisible(TreeItem<Path> item, Path target) {
        if (PathKeys.samePath(target, item.getValue())) {
            return item;
        }
        if (!item.isExpanded()) {
            return null;
        }
        for (TreeItem<Path> child : item.getChildren()) {
            TreeItem<Path> found = findVisible(child, target);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    /** Points the tree at {@code root} (a project folder), or shows the placeholder when {@code null}. */
    public void setRoot(@Nullable Path root) {
        this.root = root;
        lastMove = List.of(); // an undo must not reach back into the project that was open before
        pendingTreeSelection = null;
        pendingTreeReveal = null;
        loading = true;
        filterField.clear();
        loading = false;
        // In the No Project window the tree follows the active tab, but the Map does not: an open Map keeps the
        // folder it shows (a local one), and a closed one takes the tree's root when it is next opened
        // (showMapWindow), so its cards survive the tab switches in between.
        boolean pinned = mapRootPinned.getAsBoolean();
        boolean keepMapRoot = pinned && (!isMapShowing() || mapRoot != null && Vfs.isLocal(mapRoot));
        if (!keepMapRoot) {
            if (root == null && isMapShowing()) {
                mapWindow().closeQuietly(); // the project closed under it: it comes back with the next, as at startup
                reopenMap = !pinned;
            }
            applyMapRoot(root);
        }
        ensureWatchOrStop(); // start a watcher for a local root (or stop it for remote/none)
        rebuildBody(); // ends with syncWatches() — registers the new root's dirs, cancels the old root's
        if (root == null && isMapShowing()) {
            syncWatches(); // the placeholder registers nothing: keep watching what the pinned Map shows
        }
        GitPathScope.learnRemote(root, true); // a remote project: where its repositories are, for the menus
        reopenMapWhenReady();
    }

    /**
     * Says, in place of the tree, that this window's project is on a host that is not connected, with a
     * button that reconnects. Takes effect while there is no root; {@link #clearDisconnected} takes it away.
     */
    public void showDisconnected(String message, String buttonText, Runnable reconnect) {
        disconnected = true;
        disconnectedLabel.setText(message);
        reconnectButton.setText(buttonText);
        reconnectButton.setOnAction(e -> reconnect.run());
        FocusCommands.press(this, "remote.reconnectProject", reconnectButton); // hidden, so refused, when connected
        if (root == null) {
            rebuildBody();
        }
    }

    public void clearDisconnected() {
        if (disconnected) {
            disconnected = false;
            if (root == null) {
                rebuildBody();
            }
        }
    }

    /** Whether the not-connected message is what the panel shows (tests). */
    boolean showsDisconnected() {
        return disconnected && root == null;
    }

    /** The folder the tree is currently rooted at, or {@code null} when showing the placeholder. */
    public @Nullable Path getRoot() {
        return root;
    }

    /** Show/hide hidden (dot) files and folders; rebuilds the tree when the value changes. */
    public void setShowHidden(boolean showHidden) {
        if (this.showHidden == showHidden) {
            return;
        }
        this.showHidden = showHidden;
        toMap(
                "showHidden",
                () -> mapView().setShowHidden(showHidden)); // each Map column's default, and what the Map loads
        if (root != null) {
            rebuildBody(); // recreate the tree (PathItems capture the flag) with the new visibility
            searchMapAgain();
        }
    }

    /**
     * Whether the filter search skips {@code .gitignore}d files/folders (the shared {@code searchRespectGitignore}
     * Setting, default on). Only affects the filtered results — the full lazy tree still shows every file.
     */
    public void setRespectGitignore(boolean respectGitignore) {
        if (this.respectGitignore == respectGitignore) {
            return;
        }
        this.respectGitignore = respectGitignore;
        toMap("searchSkipsIgnored", () -> mapView().setSearchSkipsIgnored(respectGitignore));
        if (root != null && filtering) {
            rebuildBody(); // re-run the current filter with the new exclusion
        }
        searchMapAgain();
    }

    /** Rebuilds the body: placeholder (no project), filtered flat results, or the lazy tree. */
    private void rebuildBody() {
        long gen = searchGen.incrementAndGet(); // invalidate any in-flight search
        if (root == null) {
            getChildren().setAll(disconnected ? disconnectedPane : placeholderPane);
            return;
        }
        String q = filterField.getText().trim();
        treeShowsProject = q.isEmpty();
        if (q.isEmpty()) {
            filtering = false;
            PathItem rootItem = new PathItem(root, showHidden, true);
            rootItem.setExpanded(true);
            tree.setRoot(rootItem);
        } else {
            filtering = true;
            // The project index's files, ranked as the Map ranks them, off the FX thread (Map refactor stage 2);
            // results are applied back under the gen guard.
            Path searchRoot = root;
            boolean includeHidden = showHidden;
            PathItem pending = new PathItem(root, includeHidden, true, true);
            pending.setExpanded(true);
            tree.setRoot(pending);
            submitUnlessDisposed(searchExecutor, () -> {
                ProjectMapSearchResult found = projectIndex.search(
                        searchRoot,
                        q,
                        ProjectIndex.Kinds.FILES,
                        MAX_MATCHES,
                        ProjectIndex.Freshness.CURRENT, // it used to walk every time: never an out-of-date list
                        () -> gen != searchGen.get());
                List<Path> matches = found == null ? List.of() : found.paths();
                Platform.runLater(() -> {
                    if (gen != searchGen.get()) {
                        return; // a newer query (or a tree switch) superseded this one
                    }
                    PathItem rootItem = new PathItem(searchRoot, includeHidden, true, true);
                    rootItem.setExpanded(true);
                    for (Path match : matches) {
                        rootItem.getChildren().add(new PathItem(match, includeHidden, false));
                    }
                    tree.setRoot(rootItem);
                    if (!rootItem.getChildren().isEmpty()) {
                        // Highlight the first match. Enter in the filter field opens the highlighted row: with
                        // none it did nothing, and Down first landed on the project's own row.
                        tree.getSelectionModel().select(rootItem.getChildren().get(0));
                    }
                });
            });
        }
        getChildren().setAll(filterBar, tree);
        syncWatches(); // register the (new) tree's directories with the filesystem watcher
    }

    // --- filesystem watcher (auto-refresh on disk changes) ---------------------------------------

    /**
     * Starts the watcher for a local root, or cancels all watches for a remote/absent root. A remote root
     * whose host may run commands is watched there ({@link RemoteWatcher}); its reports join the same
     * pipeline as a local watcher's.
     */
    private void ensureWatchOrStop() {
        if (root != null && !watchedOnTarget(root)) {
            stopRemoteWatch();
            ensureWatchService();
        } else {
            cancelAllWatches();
            ensureRemoteWatch();
        }
    }

    /**
     * Whether {@code dir} is watched where its tools run rather than by this machine's watcher: a remote
     * folder, or a local one whose target says this machine is not told of its changes (a WSL distribution's,
     * once its tools run there). No I/O.
     */
    static boolean watchedOnTarget(Path dir) {
        return !Vfs.isLocal(dir) || !ExecTargets.forPath(dir).localWatchSeesChanges();
    }

    /** The watcher on the host of a remote root, and the root it watches. */
    private @Nullable RemoteWatcher remoteWatcher;

    private @Nullable Path remoteWatched;

    private void ensureRemoteWatch() {
        if (root == null || disposed || !watchedOnTarget(root)) {
            stopRemoteWatch();
            return;
        }
        if (remoteWatcher != null && root.equals(remoteWatched) && remoteWatcher.isRunning()) {
            return;
        }
        stopRemoteWatch();
        Path watched = root;
        remoteWatcher = RemoteWatcher.start(
                watched,
                batch -> Platform.runLater(() -> {
                    if (!disposed && watched.equals(root)) {
                        onRemoteChanges(batch);
                    }
                }));
        remoteWatched = remoteWatcher == null ? null : watched;
    }

    private void stopRemoteWatch() {
        RemoteWatcher w = remoteWatcher;
        remoteWatcher = null;
        remoteWatched = null;
        if (w != null) {
            w.stop();
        }
    }

    /**
     * A batch from the host: what the local watch loop does with a batch of events, for paths that were
     * reported one by one rather than per watched directory. A reported directory is re-listed itself (on a
     * host without inotifywait that is how a deletion shows: the folder changed).
     */
    private void onRemoteChanges(List<FsChange> batch) {
        searchFilesChanged(batch, false);
        var sink = fsChangeSink;
        if (sink != null) {
            sink.accept(batch);
        }
        Map<Path, List<FsChange>> byDir = new LinkedHashMap<>();
        for (FsChange change : batch) {
            Path dir = change.path().getParent();
            if (dir != null) {
                byDir.computeIfAbsent(dir, d -> new ArrayList<>()).add(change);
            }
        }
        byDir.forEach((dir, changes) -> watchChanges.add(dir, changes, false));
        watchDebounce.playFromStart();
    }

    /**
     * Watches the root where it should be watched after what may run where changed — the user agreed to
     * commands on a host or in a WSL distribution, or withdrew it, or switched remote commands on or off: a
     * remote root on its host or not at all, a WSL one in the distribution or back on this machine's watcher.
     */
    public void refreshRemoteWatch() {
        if (root != null && !disposed) {
            ensureWatchOrStop();
            syncWatches();
        }
    }

    /** Whether the host of this remote root is being watched (tests). */
    boolean watchesRemotely() {
        return remoteWatcher != null && remoteWatcher.isRunning();
    }

    /** Lazily creates the {@link java.nio.file.WatchService} + its daemon drain thread (once per panel). */
    private void ensureWatchService() {
        if (watchService != null || disposed) {
            return;
        }
        // The system's watcher, or a polling one when it refuses (on Linux: the user's inotify instances are
        // used up). The tree used to stop following the disk without a word then.
        watchService = WatchServices.open();
        localWriteWindowMs = localWriteWindowMs(isPollingWatcher(watchService));
        watchThread = new Thread(this::watchLoop, "project-fs-watch");
        watchThread.setDaemon(true);
        watchThread.start();
    }

    /** Folders watched only for the project's Java style (DN4): the tree does not show them, so no refresh. */
    private volatile Set<Path> styleOnlyDirs = Set.of();

    /**
     * Registers the root + currently-expanded directories with the watcher and cancels watches for
     * directories no longer present/expanded. Runs on the FX thread (it reads the tree). Cheap: the set is
     * just the visible folders.
     */
    private void syncWatches() {
        if (watchService == null) {
            return;
        }
        if (root != null && watchedOnTarget(root)) {
            cancelAllWatches(); // watched where its tools run: this machine's watcher would see nothing, or twice
            toMap("watched", () -> mapView().setWatchedDirectories(Set.of()));
            return;
        }
        Set<Path> wanted = new HashSet<>();
        if (root != null) {
            wanted.add(root);
        }
        if (tree.getRoot() instanceof PathItem rootItem) {
            collectExpanded(rootItem, wanted); // expanded directories (root included)
        }
        if (isMapShowing()) {
            wanted.addAll(mapView().expandedDirectories());
        }
        Path styleRoot = root != null && !Vfs.isRemote(root) ? root : null;
        WatchService service = watchService;
        boolean hidden = showHidden;
        // Registering a folder is a call into the system (the polling watcher lists it and stats every entry), and
        // the Java style's folders are read from the build: made off the FX thread (PERF-01, Pauta 6.2.0), and a
        // folder that changed before it landed is listed again. Until it lands the Map treats the new folders as
        // not watched, as it does any folder no watch covers.
        try {
            watchWork.execute(() -> {
                List<Path> added = new ArrayList<>();
                Set<Path> followed = registerWatches(service, wanted, styleRoot, added);
                // Watched a moment after the folder was listed: what came or went in between sent no event. What
                // each newly watched folder holds now is listed here, and compared with its rows below.
                Map<Path, Set<Path>> now = new HashMap<>();
                for (Path dir : added) {
                    Set<Path> names = new HashSet<>();
                    listDir(dir, hidden).forEach(e -> names.add(e.path()));
                    now.put(dir, names);
                }
                Platform.runLater(() -> {
                    if (disposed) {
                        return;
                    }
                    toMap("watched", () -> mapView().setWatchedDirectories(followed));
                    relistWhereRowsDiffer(now);
                });
            });
        } catch (RejectedExecutionException disposedMeanwhile) {
            // the window closed: nothing to watch
        }
    }

    /**
     * Lists again each folder in {@code now} whose loaded rows are not the entries it holds — that folder alone, not
     * the whole tree.
     */
    private void relistWhereRowsDiffer(Map<Path, Set<Path>> now) {
        TreeItem<Path> top = tree.getRoot();
        if (top == null || now.isEmpty() || filtering || isMapShowing()) {
            return; // a filtered tree, or the Map's own rows, do not show a folder whole
        }
        boolean any = false;
        for (Map.Entry<Path, Set<Path>> e : now.entrySet()) {
            TreeItem<Path> item = findVisible(top, e.getKey());
            if (!(item instanceof PathItem dir) || !dir.childrenReady) {
                continue; // not listed yet: its own listing comes after the watch
            }
            Set<Path> rows = new HashSet<>();
            for (TreeItem<Path> child : dir.getChildren()) {
                rows.add(child.getValue());
            }
            if (!rows.equals(e.getValue())) {
                // This folder changed somehow (a batch that names nothing): it is listed again, and only it. Recorded
                // as an overflow, it rebuilt the whole tree — a first save made just after a folder was expanded or
                // the project opened did that.
                watchChanges.add(e.getKey(), List.of(), false);
                any = true;
            }
        }
        if (any) {
            watchDebounce.playFromStart();
        }
    }

    /**
     * Registers {@code desired} (and the Java style's folders under {@code styleRoot}) with {@code service} and
     * cancels the rest, on {@link #watchWork}; the folders whose changes the Map follows. Each folder watched anew
     * goes into {@code added}.
     */
    private Set<Path> registerWatches(
            WatchService service, Set<Path> desired, @Nullable Path styleRoot, List<Path> added) {
        BlockingSites.enter("ProjectPanel.watch"); // a system call per folder; polling lists each
        // The folders the project's Java style is read from, open in the tree or not: an outside edit to a profile
        // in .settings went unseen in a project window. Their changes refresh no tree.
        Set<Path> style = new HashSet<>();
        if (styleRoot != null) {
            for (Path dir : JavaProjectSettings.styleFolders(styleRoot)) {
                if (desired.add(dir)) {
                    style.add(dir);
                }
            }
        }
        styleOnlyDirs = Set.copyOf(style);
        watchKeys.entrySet().removeIf(entry -> {
            if (!desired.contains(entry.getValue())) {
                cancelWatch(entry.getKey());
                return true;
            }
            return false;
        });
        Set<Path> already = new HashSet<>(watchKeys.values());
        for (Path dir : desired) {
            if (already.contains(dir)) {
                continue;
            }
            try {
                WatchKey key = WatchServices.register(
                        dir,
                        service,
                        StandardWatchEventKinds.ENTRY_CREATE,
                        StandardWatchEventKinds.ENTRY_DELETE,
                        StandardWatchEventKinds.ENTRY_MODIFY);
                watchKeys.put(key, dir);
                added.add(dir);
            } catch (IOException | RuntimeException ignored) {
                // a dir we can't watch (perms, vanished) is simply not watched
            }
        }
        // The Map reuses a folder's listing only while this watcher would tell it the folder changed. The
        // style-only folders' events refresh nothing, so they do not count.
        added.removeAll(style); // their changes refresh no tree
        Set<Path> followed = new HashSet<>(watchKeys.values());
        followed.removeAll(style);
        return Set.copyOf(followed);
    }

    private void cancelAllWatches() {
        // in order with the registrations, on their worker
        try {
            watchWork.execute(() -> {
                for (WatchKey key : watchKeys.keySet()) {
                    cancelWatch(key);
                }
                watchKeys.clear();
            });
        } catch (RejectedExecutionException disposedMeanwhile) {
            watchKeys.clear();
        }
    }

    /**
     * Cancels {@code key} on {@link #watchWork}; a key whose watcher {@link #dispose()} is closing at that moment goes
     * with the watcher. The JDK's Linux watcher throws {@link ClosedWatchServiceException} from
     * {@link WatchKey#cancel()} then (the key was still valid when asked, and the cancel reached the watcher's own
     * thread behind the close), and a window closed while its watches were being changed sent it, uncaught, out of
     * the {@code project-watch} thread.
     */
    private static void cancelWatch(WatchKey key) {
        try {
            key.cancel();
        } catch (ClosedWatchServiceException closedMeanwhile) {
            // closing the watcher cancelled every key it had
        }
    }

    /** Daemon loop: drains watch events and schedules a single coalesced refresh on the FX thread. */
    private void watchLoop() {
        // Bind the service once: dispose() nulls the field, so re-reading it each iteration can NPE on this
        // daemon thread if dispose() lands between the !disposed test and the take(). Closing it below still
        // unblocks the take() with a ClosedWatchServiceException, which is the intended exit.
        WatchService ws = watchService;
        while (ws != null && !disposed) {
            WatchKey key;
            try {
                key = ws.take();
            } catch (InterruptedException | ClosedWatchServiceException e) {
                return; // disposed
            }
            try {
                // Inspect the events so a batch that is ONLY Editora's own throwaway temp files (the typst render
                // input, created+deleted every render) doesn't spuriously rebuild the tree (#465). Otherwise we
                // re-list from disk (individual events aren't applied) — an OVERFLOW or any real file forces it.
                List<WatchEvent<?>> events = key.pollEvents();
                Path watchedDir = key.watchable() instanceof Path p ? p : null;
                key.reset();
                boolean overflow = false;
                List<String> names = new ArrayList<>();
                List<FsChange> changes = new ArrayList<>(); // typed, for the LSP sink (#677)
                for (WatchEvent<?> ev : events) {
                    if (ev.kind() == StandardWatchEventKinds.OVERFLOW) {
                        overflow = true;
                        continue;
                    }
                    Object ctx = ev.context();
                    String name = ctx instanceof Path p ? p.getFileName().toString() : "";
                    names.add(name);
                    if (watchedDir != null && ctx instanceof Path child && !isEditoraTempName(name)) {
                        FsKind kind = ev.kind() == StandardWatchEventKinds.ENTRY_CREATE
                                ? FsKind.CREATED
                                : ev.kind() == StandardWatchEventKinds.ENTRY_DELETE ? FsKind.DELETED : FsKind.CHANGED;
                        changes.add(new FsChange(watchedDir.resolve(child), kind));
                    }
                }
                var sink = fsChangeSink;
                List<FsChange> batch = List.copyOf(changes);
                searchFilesChanged(batch, overflow);
                if (sink != null && !batch.isEmpty()) {
                    Platform.runLater(() -> {
                        if (!disposed) {
                            sink.accept(batch);
                        }
                    });
                }
                if (!watchEventsWarrantRefresh(names, overflow)) {
                    continue; // only Editora's own temp files changed — no tree rebuild
                }
                if (watchedDir != null && styleOnlyDirs.contains(watchedDir)) {
                    continue; // watched for the Java style only: the tree does not show it
                }
                boolean lost = overflow;
                Platform.runLater(() -> {
                    if (!disposed) {
                        // Carried through the debounce by directory, so the tick re-lists the folders whose
                        // entries came or went rather than the whole tree.
                        watchChanges.add(watchedDir, batch, lost);
                        watchDebounce.playFromStart();
                    }
                });
            } catch (Throwable t) {
                // A transient failure processing one batch must NOT kill the watcher thread — that would
                // silently stop live tree refresh for the rest of the session. Log and keep watching (the
                // focus-regain refreshTree() still covers any gap).
                LOG.log(Level.WARNING, "project filesystem watch loop error", t);
            }
        }
    }

    /** Whether a batch of filesystem watch events warrants a tree refresh — {@code false} only when every
     *  changed name is one of Editora's own throwaway temp files (so a typst render, which creates+deletes a
     *  {@code .editora-typst-*.typ} input beside the file, doesn't rebuild the tree). An OVERFLOW or an empty
     *  batch forces a refresh (we can't tell what changed). Pure; unit-tested (#465). */
    static boolean watchEventsWarrantRefresh(List<String> names, boolean overflow) {
        if (overflow || names.isEmpty()) {
            return true;
        }
        return names.stream().anyMatch(n -> !isEditoraTempName(n));
    }

    /** Whether {@code name} is an Editora-internal throwaway file the tree watcher should ignore. */
    static boolean isEditoraTempName(String name) {
        return ProjectWatchChanges.isInternalName(name);
    }

    /**
     * Runs {@code task} on {@code executor} unless this panel has been disposed, which shuts both executors
     * down. A tree can still be laid out once more as its window closes (a folder is then asked for its
     * children) and a filter's debounce can still fire: those threw RejectedExecutionException on the FX thread.
     */
    private void submitUnlessDisposed(ExecutorService executor, Runnable task) {
        if (disposed) {
            return;
        }
        try {
            executor.submit(task);
        } catch (RejectedExecutionException shutDown) {
            // disposed meanwhile: nothing is shown any more
        }
    }

    /** Stops the watcher + its thread; call on window close so the daemon thread + native handles are freed. */
    public void dispose() {
        disposed = true;
        stopRemoteWatch();
        watchDebounce.stop();
        externalThrottle.stop();
        watchPool.shutdownNow();
        watchKeys.clear();
        WatchService ws = watchService;
        watchService = null;
        if (ws != null) {
            try {
                ws.close(); // unblocks watchLoop's take()
            } catch (IOException ignored) {
                // closing best-effort
            }
        }
        searchExecutor.shutdownNow();
        listExecutor.shutdownNow();
        mapFilterDebounce.stop();
        ProjectMapWindow window = mapWindow;
        if (window != null) {
            window.closeQuietly(); // not owned by the editor window, so not closed with it by JavaFX
        }
        ifMapBuilt(ProjectMapView::dispose);
        mapPending.clear();
    }

    /**
     * The files under {@code root} whose name (or, with a {@code /}, path) answers {@code query}, best first, the
     * way the Map and Search Everywhere rank them ({@link ProjectMapSearch}): listed once through {@link
     * com.editora.search.ProjectFileList}, hidden files only when {@code includeHidden}. Package-visible for tests;
     * the tree's filter itself searches the panel's {@link ProjectIndex}.
     */
    static List<Path> search(Path root, String query, boolean includeHidden) {
        return search(root, query, includeHidden, GitignoreFilter.NONE);
    }

    /** As above, leaving out what {@code gitignore} ignores ({@link com.editora.search.GitignoreFilter#NONE}: nothing). */
    static List<Path> search(Path root, String query, boolean includeHidden, GitignoreFilter gitignore) {
        return search(root, query, includeHidden, gitignore, () -> false);
    }

    /** As above, giving up as soon as {@code cancelled} says so (the result is then empty and unused). */
    static List<Path> search(
            Path root, String query, boolean includeHidden, GitignoreFilter gitignore, BooleanSupplier cancelled) {
        return searchRanked(root, query, includeHidden, gitignore, cancelled).matches();
    }

    /**
     * What a filename search found: the best {@link #MAX_MATCHES} matches, best first; how many names matched
     * in all; and whether the file list stopped at its cap or depth limit before it saw the whole project.
     */
    record SearchResult(List<Path> matches, int total, boolean partial) {
        static final SearchResult NONE = new SearchResult(List.of(), 0, false);

        /** Whether more matched (or may have) than {@link #matches()} holds. */
        boolean truncated() {
            return partial || total > matches.size();
        }
    }

    /**
     * As {@link #search}, with the counts: the best {@link #MAX_MATCHES} of every file of the project (a list cut
     * short by its cap or depth limit says so in {@code partial}).
     */
    static SearchResult searchRanked(
            Path root, String query, boolean includeHidden, GitignoreFilter gitignore, BooleanSupplier cancelled) {
        if (cancelled.getAsBoolean()) {
            return SearchResult.NONE; // superseded while it sat in the queue
        }
        GitignoreFilter ignore = gitignore == null ? GitignoreFilter.NONE : gitignore;
        ProjectFileList list = ProjectFileList.build(
                root, new ProjectFileList.Settings(!ignore.isEmpty(), includeHidden), ignore, cancelled);
        ProjectMapSearchResult found = list == null
                ? null
                : ProjectMapSearch.search(
                        root,
                        list.snapshot(),
                        ProjectMapSearch.Query.parse(query).onlyFiles(),
                        MAX_MATCHES,
                        cancelled);
        return found == null ? SearchResult.NONE : new SearchResult(found.paths(), found.total(), found.partial());
    }

    // --- keyboard navigation (mirrors StructurePanel) ---

    private void onKey(KeyEvent e) {
        // F2 renames and Delete deletes the selected row — the row actions that were reachable only from
        // the right-click menu. Only while the tree itself has the key: in the filter field they are text
        // editing keys.
        boolean alt = e.isAltDown() && !e.isControlDown() && !e.isMetaDown() && !e.isShiftDown();
        boolean cmd = e.isMetaDown() && !e.isAltDown() && !e.isControlDown() && !e.isShiftDown();
        boolean rowActionKey = rowKey(e.getCode(), alt, cmd, true, true) != RowKey.NONE; // else: no lookups
        TreeItem<Path> selected = rowActionKey ? tree.getSelectionModel().getSelectedItem() : null;
        switch (rowKey(
                e.getCode(), alt, cmd, rowActionKey && inTree(e), selected != null && selected.getValue() != null)) {
            case NEW -> {
                if (selected != null) {
                    showNewMenu(selected.isLeaf() && selected.getParent() != null ? selected.getParent() : selected);
                }
                e.consume();
                return;
            }
            case RENAME -> {
                if (selected != null // RENAME needs a selected row
                        && !selected.getValue().equals(root)) { // as the menu: the project root is never renamed
                    renameItem(selected);
                }
                e.consume();
                return;
            }
            case DELETE -> {
                deleteSelected(selected); // the menu's confirmed flow: files only, the whole multi-selection
                e.consume();
                return;
            }
            default -> {}
        }
        switch (e.getCode()) {
            case ENTER -> {
                openSelected();
                e.consume();
            }
            case DOWN -> {
                move(1);
                e.consume();
            }
            case UP -> {
                move(-1);
                e.consume();
            }
            default -> {
                if (!e.isControlDown()) {
                    return;
                }
                switch (e.getCode()) {
                    case N -> {
                        move(1);
                        e.consume();
                    }
                    case P -> {
                        move(-1);
                        e.consume();
                    }
                    case F -> {
                        expandOrDescend();
                        e.consume();
                    }
                    case B -> {
                        collapseOrAscend();
                        e.consume();
                    }
                    case M -> {
                        openSelected();
                        e.consume();
                    }
                    default -> {}
                }
            }
        }
    }

    /** A row action a bare key triggers in the file tree. */
    enum RowKey {
        NONE,
        RENAME,
        DELETE,
        NEW
    }

    /**
     * Which row action a key press means: F2 renames, Delete deletes — but only for a press aimed at the tree
     * with a row selected. Anywhere else in the panel (the filter field) those keys keep their own meaning.
     * Pure — tested.
     */
    static RowKey rowKey(KeyCode code, boolean inTree, boolean hasSelection) {
        return rowKey(code, false, inTree, hasSelection);
    }

    /** As above, with Alt held: Alt+Insert is New in the selected folder, as in IntelliJ's Project view. */
    static RowKey rowKey(KeyCode code, boolean alt, boolean inTree, boolean hasSelection) {
        return rowKey(code, alt, false, inTree, hasSelection);
    }

    /** As above, with Cmd held: ⌘N is New in the selected folder, as in IntelliJ's macOS Project view (EN7). */
    static RowKey rowKey(KeyCode code, boolean alt, boolean cmd, boolean inTree, boolean hasSelection) {
        if (!inTree || !hasSelection) {
            return RowKey.NONE;
        }
        if (cmd) {
            return code == KeyCode.N ? RowKey.NEW : RowKey.NONE;
        }
        return switch (code) {
            case F2 -> alt ? RowKey.NONE : RowKey.RENAME;
            case DELETE -> alt ? RowKey.NONE : RowKey.DELETE;
            case INSERT -> alt ? RowKey.NEW : RowKey.NONE;
            default -> RowKey.NONE;
        };
    }

    /** The folder's New ▸ entries as a popup at its row (Alt+Insert in the tree). */
    private void showNewMenu(TreeItem<Path> dirItem) {
        Menu entries = newMenu(dirItem, simpleMode.getAsBoolean());
        ContextMenu popup = new ContextMenu();
        popup.getItems().setAll(new ArrayList<>(entries.getItems()));
        Bounds row = RowContextMenu.selectedRowOnScreen(tree);
        if (row != null) {
            popup.show(tree, row.getMinX() + RowContextMenu.anchorX(row.getWidth()), row.getMaxY());
        }
    }

    /** Whether a key event is aimed at the file tree (or one of its cells) rather than the filter field. */
    private boolean inTree(KeyEvent e) {
        for (Node n = e.getTarget() instanceof Node t ? t : null; n != null; n = n.getParent()) {
            if (n == tree) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void focusFirstItem() {
        // Land on the filter field so the user can type to filter immediately (IDE convention). Down / Enter
        // then move into / open the results (see the filter field's key handler in buildFilter).
        filterField.requestFocus();
    }

    private void move(int delta) {
        int rows = tree.getExpandedItemCount();
        if (rows == 0) {
            return;
        }
        int idx = tree.getSelectionModel().getSelectedIndex();
        int next = idx < 0 ? (delta > 0 ? 0 : rows - 1) : Math.floorMod(idx + delta, rows);
        tree.getSelectionModel().clearAndSelect(next); // replace (not extend) the multi-selection on arrow nav
        tree.scrollTo(next);
    }

    private void expandOrDescend() {
        TreeItem<Path> item = tree.getSelectionModel().getSelectedItem();
        if (item != null && !item.isLeaf() && !item.isExpanded()) {
            item.setExpanded(true);
        } else {
            move(1);
        }
    }

    private void collapseOrAscend() {
        TreeItem<Path> item = tree.getSelectionModel().getSelectedItem();
        if (item == null) {
            move(-1);
            return;
        }
        if (!item.isLeaf() && item.isExpanded()) {
            item.setExpanded(false);
        } else if (item.getParent() != null && item.getParent() != tree.getRoot()) {
            tree.getSelectionModel().clearSelection();
            tree.getSelectionModel().select(item.getParent());
            tree.scrollTo(tree.getSelectionModel().getSelectedIndex());
        } else {
            move(-1);
        }
    }

    /** Opens the selected file; for a directory, toggles its expansion. */
    private void openSelected() {
        TreeItem<Path> item = tree.getSelectionModel().getSelectedItem();
        if (item == null || item.getValue() == null) {
            return;
        }
        Path path = item.getValue();
        if (item instanceof PathItem pathItem ? !pathItem.isLeaf() : Files.isDirectory(path)) {
            item.setExpanded(!item.isExpanded());
        } else {
            onOpenFile.accept(path);
        }
    }

    // --- rename / delete ---

    /** Injects the in-scene prompt used to rename a file/folder (so the panel needs no overlay host). */
    public void setPrompt(OverlayInput.Prompt prompt) {
        this.prompt = prompt;
    }

    /** Injects the "New From Template…" handler (given the target folder) shown on a folder's menu. */
    public void setOnNewMavenProject(Consumer<Path> onNewMavenProject) {
        this.onNewMavenProject = onNewMavenProject;
    }

    /** The folder menu's New Spring Boot Project…: the wizard, generating into the folder. */
    public void setOnNewSpringBootProject(Consumer<Path> onNewSpringBootProject) {
        this.onNewSpringBootProject = onNewSpringBootProject;
    }

    /** Hears each folder New Folder created, FX thread (the language servers are told). */
    public void setOnFolderCreated(Consumer<Path> onFolderCreated) {
        this.onFolderCreated = onFolderCreated == null ? p -> {} : onFolderCreated;
    }

    private Consumer<Path> onFolderCreated = p -> {};

    public void setOnNewFromTemplate(Consumer<Path> onNewFromTemplate) {
        this.onNewFromTemplate = onNewFromTemplate;
    }

    /**
     * What may change before a rename: {@code (from, to, proceed)} makes the edits that go with it (a Java class
     * renamed with its file) and then calls {@code proceed} with whether to go on. By default nothing does.
     */
    public interface RenameParticipant {
        void willRename(Path from, Path to, Consumer<Boolean> proceed);

        /** A drag-move, or its Undo Move, of {@code count} items begins: its renames are one change until {@link #endMove}. */
        default void beginMove(int count) {}

        /** It is done; {@code undo} when it took the last drag-move back. Runs after the tree's own status. */
        default void endMove(boolean undo) {}

        /**
         * As {@link #endMove(boolean)}, with the tree's {@code status}: a save the move made can land after it, and the
         * participant says it again once the drag is recorded.
         */
        default void endMove(boolean undo, String status) {
            endMove(undo);
        }

        /** Whether the last {@code willRename} that answered false was the user's No, not a failure (BR4). */
        default boolean refusedByUser() {
            return true;
        }
    }

    /**
     * What the tree hands {@link RenameParticipant#willRename} as its {@code proceed}: answering it starts the move,
     * which is made off the FX thread (PERF-01, Pauta 6.2.0); {@link #whenMoved} hears when it has landed — the
     * file moved and the open tabs following it — or that it was not made.
     */
    public static final class MoveProceed implements Consumer<Boolean> {
        private final Consumer<Boolean> start;
        private final List<Consumer<Moved>> waiting = new ArrayList<>();
        private @Nullable Moved landed;

        MoveProceed(Consumer<Boolean> start) {
            this.start = start;
        }

        @Override
        public void accept(Boolean ok) {
            start.accept(ok);
        }

        /** Runs {@code then} once the move has landed: now when it has, else on the FX thread when it does. */
        public void whenMoved(Consumer<Moved> then) {
            Moved m = landed;
            if (m != null) {
                then.accept(m);
            } else {
                waiting.add(then);
            }
        }

        void land(Moved m) {
            landed = m;
            List<Consumer<Moved>> now = List.copyOf(waiting);
            waiting.clear();
            now.forEach(c -> c.accept(m));
        }
    }

    /** How a tree move landed: whether the item is at its new place (and gone from the old), and is a folder there. */
    public record Moved(boolean moved, boolean folder) {
        public static final Moved NOT = new Moved(false, false);

        /** Looks at {@code from} and {@code to} now: off the FX thread. */
        public static Moved look(Path from, Path to) {
            BlockingSites.enter("ProjectPanel.moved");
            return new Moved(!Files.exists(from) && Files.exists(to), Files.isDirectory(to));
        }
    }

    private RenameParticipant renameParticipant = (from, to, proceed) -> proceed.accept(true);

    public void setRenameParticipant(RenameParticipant participant) {
        this.renameParticipant = participant == null ? (from, to, proceed) -> proceed.accept(true) : participant;
    }

    /** Injects the dirty-buffer and durable-history gate run after confirmation but before filesystem changes. */
    public void setDeletePreparation(DeletePreparation deletePreparation) {
        this.deletePreparation = deletePreparation == null
                ? (files, completion) -> completion.accept(DeleteApproval.approved())
                : deletePreparation;
    }

    void setDeleteOperations(DeleteOperations deleteOperations) {
        this.deleteOperations = Objects.requireNonNull(deleteOperations, "deleteOperations");
    }

    /**
     * Asks before moving a folder or several items. {@code true} = go ahead. Replaceable so tests answer
     * without a modal dialog.
     */
    private Predicate<String> confirmQuestion = this::confirmMoveDialog;

    /**
     * Asks before permanently deleting what the trash refused. {@code true} = delete. Replaceable so tests
     * answer without a modal dialog.
     */
    private Predicate<String> confirmPermanentDelete = this::confirmPermanentDeleteDialog;

    /** Test seam for {@link #confirmQuestion} and {@link #confirmPermanentDelete}: one answer for both. */
    void setConfirmQuestionForTest(Predicate<String> confirm) {
        this.confirmQuestion = Objects.requireNonNull(confirm, "confirm");
        this.confirmPermanentDelete = confirm;
    }

    /** The move question: it destroys nothing (a move can be undone), so Move is not red; Cancel is the default. */
    private boolean confirmMoveDialog(String message) {
        ButtonType move = Dialogs.action(tr("confirm.action.move"));
        ButtonType cancel = Dialogs.cancel();
        Alert confirm = Dialogs.styled(new Alert(Alert.AlertType.CONFIRMATION, message, move, cancel));
        confirm.initOwner(dialogOwner());
        confirm.setTitle(tr("project.fileOperationTitle"));
        confirm.setHeaderText(null);
        Dialogs.defaultTo(confirm, cancel);
        return Dialogs.showAndWait(confirm).orElse(cancel) == move;
    }

    /** The question before deleting for good what the trash could not take. */
    private boolean confirmPermanentDeleteDialog(String message) {
        return Confirm.ask(dialogOwner(), permanentDeleteQuestion(message));
    }

    /**
     * The words of the question before what the trash refused is deleted for good: the one file of {@code refused}
     * by name, or how many, and the trash's {@code reason}.
     */
    static Confirm.Question permanentDeleteQuestion(List<Path> refused, @Nullable String reason) {
        return permanentDeleteQuestion(
                refused.size() == 1
                        ? tr("project.trashFailedBody", refused.get(0).getFileName(), reason)
                        : tr("project.trashFailedMultiBody", refused.size(), reason));
    }

    /** {@link #permanentDeleteQuestion(List, String)} for a sentence already made. */
    static Confirm.Question permanentDeleteQuestion(String message) {
        return new Confirm.Question(tr("project.fileOperationTitle"), null, message, tr("confirm.action.delete"));
    }

    /** The words of the question before {@code files} are deleted, {@code trashed} of them to the trash. */
    static Confirm.Question deleteFilesQuestion(List<Path> files, int trashed) {
        return new Confirm.Question(
                tr("project.deleteFileTitle"), null, deleteQuestion(files, trashed), tr("confirm.action.delete"));
    }

    /** Injects the status-message sink used for drag-move / multi-delete feedback. */
    public void setOnStatus(Consumer<String> onStatus) {
        this.onStatus = onStatus == null ? m -> {} : onStatus; // the Map's own messages go to its status line
    }

    /** Injects how the Project Map hands keyboard focus back to the editor (Escape with nothing left to dismiss). */
    public void setOnFocusEditor(Runnable onFocusEditor) {
        this.onFocusEditor = onFocusEditor == null ? () -> {} : onFocusEditor;
    }

    /** Restores and persists the Project Map's directional layout in workspace state. */
    public void setRememberedMapFlow(String flow, Consumer<String> onChanged) {
        toMap(
                "rememberedFlow",
                () -> mapView().setRememberedFlow(flow, value -> {
                    if (onChanged != null) {
                        onChanged.accept(value.name());
                    }
                }));
    }

    /**
     * {@link #setRememberedMapState(java.util.function.Supplier, Runnable, Runnable)} with the Map's exploration
     * left to the session's own write, as before it was saved as it changed.
     */
    public void setRememberedMapState(Supplier<WorkspaceState> state, Runnable save) {
        setRememberedMapState(state, save, () -> {});
    }

    /**
     * Restores what the workspace remembers of this panel — Tree or Map, the Map's flow, its ⋯ options and
     * "Hide unmatched" — and writes later changes back through {@code state} and {@code save}. The Map's exploration
     * (its folders, selection, zoom and the open cards with their places) changes as often as the map is panned, so
     * it goes through {@code saveLater}: a coalesced write off the FX thread, at most every 0.6 s, so a card moved is
     * on disk moments later and not only when the session ends.
     */
    public void setRememberedMapState(Supplier<WorkspaceState> state, Runnable save, Runnable saveLater) {
        WorkspaceState stored = state.get();
        setRememberedMapFlow(stored.getProjectMapFlow(), flow -> {
            state.get().setProjectMapFlow(flow);
            save.run();
        });
        // Applied to the Map when it is built: most sessions never open it (PERF-14).
        toMap("remembered", () -> {
            ProjectMapView view = mapView();
            view.setRememberedNavigation(
                    stored.isProjectMapKeepZoom(), stored.isProjectMapFocusNewColumn(), (keepZoom, focusColumn) -> {
                        state.get().setProjectMapKeepZoom(keepZoom);
                        state.get().setProjectMapFocusNewColumn(focusColumn);
                        save.run();
                    });
            // The exploration itself — folders, selection, places, zoom, cards — saved as it changes.
            view.setRememberedPlace(stored.getProjectMapState(), place -> {
                state.get().setProjectMapState(place);
                saveLater.run();
            });
            view.setRememberedWorkingSets(stored.getProjectMapWorkingSets(), sets -> {
                state.get().setProjectMapWorkingSets(sets);
                save.run();
            });
            view.setRememberedHideUnmatched(stored.isProjectMapHideUnmatched(), hide -> {
                state.get().setProjectMapHideUnmatched(hide);
                save.run();
            });
            view.setRememberedOptions(
                    stored.isProjectMapSingleClickOpens(),
                    opens -> {
                        state.get().setProjectMapSingleClickOpens(opens);
                        save.run();
                    },
                    stored.isProjectMapCompactChains(),
                    compact -> {
                        state.get().setProjectMapCompactChains(compact);
                        save.run();
                    },
                    stored.isProjectMapFollowActiveFile(),
                    follow -> {
                        state.get().setProjectMapFollowActiveFile(follow);
                        save.run();
                    });
            // The review-3 options: restored before their callbacks are set, so a restore is not written back.
            view.setCompactRows(stored.isProjectMapCompactRows());
            view.setOnCompactRowsChanged(compact -> {
                state.get().setProjectMapCompactRows(compact);
                save.run();
            });
            view.setHideIgnored(stored.isProjectMapHideIgnored());
            view.setOnHideIgnoredChanged(hide -> {
                state.get().setProjectMapHideIgnored(hide);
                save.run();
            });
            view.setShowRecentChanges(stored.isProjectMapShowRecentChanges());
            view.setOnShowRecentChangesChanged(show -> {
                state.get().setProjectMapShowRecentChanges(show);
                save.run();
            });
            view.setShowDependencies(stored.isProjectMapShowDependencies());
            view.setOnShowDependenciesChanged(show -> {
                state.get().setProjectMapShowDependencies(show);
                save.run();
            });
            view.setFollowDebugger(!stored.isProjectMapIgnoreDebugger());
            view.setOnFollowDebuggerChanged(follow -> {
                state.get().setProjectMapIgnoreDebugger(!follow);
                save.run();
            });
            view.setPushCardsAside(!stored.isProjectMapNoPushAside());
            view.setOnPushCardsAsideChanged(push -> {
                state.get().setProjectMapNoPushAside(!push);
                save.run();
            });
            view.setCardLimit(
                    stored.getProjectMapCardLimit() > 0 ? stored.getProjectMapCardLimit() : MapCards.MAX_OPEN_PREVIEWS);
            view.setOnCardLimitChanged(limit -> {
                state.get().setProjectMapCardLimit(limit == MapCards.MAX_OPEN_PREVIEWS ? 0 : limit);
                save.run();
            });
            view.setCallerCards(!stored.isProjectMapNoCallerCards());
            view.setOnCallerCardsChanged(show -> {
                state.get().setProjectMapNoCallerCards(!show);
                save.run();
            });
            view.setOverviewOnFirstShow(true); // the Overview card opens on each session's first Map open
            mapWindow()
                    .setBoundsMemory(
                            () -> state.get().getProjectMapWindowBounds(),
                            bounds -> state.get().setProjectMapWindowBounds(bounds));
            mapWindow()
                    .setMaximizedMemory(
                            () -> state.get().isProjectMapWindowMaximized(),
                            maximized -> state.get().setProjectMapWindowMaximized(maximized));
        });
        onMapWindowChanged = open -> {
            state.get().setProjectViewMode(open ? WorkspaceState.PROJECT_VIEW_MAP : WorkspaceState.PROJECT_VIEW_TREE);
            save.run();
        };
        reopenMap = WorkspaceState.PROJECT_VIEW_MAP.equals(stored.getProjectViewMode());
        reopenMapWhenReady();
    }

    /**
     * Reopens the Map window the workspace remembered as open, once there is a project to map and the editor
     * window is on screen — without taking focus from the editor, as a restored window should not.
     */
    private void reopenMapWhenReady() {
        if (!reopenMap || root == null || disposed) {
            return;
        }
        Window window = editorWindow();
        if (window == null) {
            return; // asked again when the panel is next given a root
        }
        if (window.isShowing()) {
            Platform.runLater(() -> {
                if (reopenMap && root != null && !disposed) {
                    showMapWindow(false, false);
                    window.requestFocus();
                }
            });
            return;
        }
        ChangeListener<Boolean> once = new ChangeListener<>() {
            @Override
            public void changed(ObservableValue<? extends Boolean> obs, Boolean was, Boolean showing) {
                if (showing) {
                    window.showingProperty().removeListener(this);
                    reopenMapWhenReady();
                }
            }
        };
        window.showingProperty().addListener(once);
    }

    /** Injects the window-owned print and PDF handlers for a full Project Map snapshot. */
    void setMapOutputActions(Consumer<ProjectMapOutput> print, Consumer<ProjectMapOutput> pdf) {
        toMap(
                "outputActions",
                () -> mapView()
                        .setOutputActions(
                                output -> print.accept(fromMapWindow(output)),
                                output -> pdf.accept(fromMapWindow(output))));
    }

    /** {@code output}, asked for in the Map window: its dialogs open over that window, its file named for the Map. */
    private ProjectMapOutput fromMapWindow(ProjectMapOutput output) {
        Window owner = mapWindow().stage();
        Path folder = mapRoot == null ? null : mapRoot.getFileName();
        String base = (folder == null ? "project" : folder.toString()) + "-map";
        return new ProjectMapOutput() {
            @Override
            public boolean landscape() {
                return output.landscape();
            }

            @Override
            public @Nullable Rendered render(double pageWidth, double pageHeight) {
                return output.render(pageWidth, pageHeight);
            }

            @Override
            public javafx.stage.@Nullable Window owner() {
                return owner;
            }

            @Override
            public String baseName() {
                return base;
            }
        };
    }

    /** Whether the Project Map's window is open and the Map has something to print or export. */
    public boolean isMapOutputAvailable() {
        return isMapShowing() && mapView().canOutput();
    }

    /** {@code projectMap.print}: what the map's Print… button does. */
    public void printMap() {
        ifMapBuilt(ProjectMapView::print);
    }

    /** {@code projectMap.exportPdf}: what the map's PDF… button does. */
    public void exportMapPdf() {
        ifMapBuilt(ProjectMapView::exportPdf);
    }

    /**
     * {@code projectMap.trailNext}, {@code .trailPrevious} and {@code .trailClose}: {@code 1} the playing
     * trail's next stop, {@code -1} its previous one, {@code 0} closes it. False when the Map plays no trail.
     */
    public boolean mapTrailCommand(int delta) {
        return isMapShowing() && mapView().trails.command(delta);
    }

    /**
     * {@code projectMap.showCallees} from the command palette (Map code navigation): the Callees row of the menu where
     * the Map's keyboard is ({@link MapMenuCommands}: a card's, a declaration row's, a card's Structure column's), else
     * asked in the Map's card the keyboard was last in, else of its selected declaration row. False when the Map is not
     * showing or has none of them.
     */
    public boolean mapNavigationCommand(String commandId) {
        return isMapShowing()
                && (MapMenuCommands.runOffered(mapView(), commandId, mapView().onStatus)
                        || mapView().runNavigation(commandId));
    }

    /** One filesystem watcher event: what happened to which path (#677). */
    public record FsChange(Path path, FsKind kind) {}

    /** The watcher event kinds forwarded to the sink. */
    public enum FsKind {
        CREATED,
        CHANGED,
        DELETED
    }

    /** Injects the raw watcher-event sink (invoked on the FX thread with each drained batch) — how external
     *  file changes reach the language servers (#677). {@code null} disables forwarding. */
    public void setFsChangeSink(Consumer<List<FsChange>> sink) {
        this.fsChangeSink = sink;
    }

    /** Injects the external-change hook (see {@link #onExternalChange}); {@code null} restores the no-op. */
    public void setOnExternalChange(Runnable onExternalChange) {
        this.onExternalChange = onExternalChange == null ? plan -> {} : plan -> onExternalChange.run();
    }

    /**
     * As {@link #setOnExternalChange(Runnable)}, but told what changed: the files the watcher named, and
     * whether that list is complete ({@code false} after an overflow — then anything may have changed).
     */
    public void setOnExternalChanges(BiConsumer<List<FsChange>, Boolean> onExternalChanges) {
        this.onExternalChange = onExternalChanges == null
                ? plan -> {}
                : plan -> onExternalChanges.accept(plan.external(), !plan.unknown());
    }

    /** Injects the "Reveal in File Manager" handler ({@code (path, isDirectory)}) for the cell menu. */
    public void setOnReveal(BiConsumer<Path, Boolean> onReveal) {
        this.onReveal = onReveal;
    }

    /** Injects the "Open Terminal Here" handler ({@code (path, isDirectory)}) for the cell menu. */
    public void setOnOpenTerminal(BiConsumer<Path, Boolean> onOpenTerminal) {
        this.onOpenTerminal = onOpenTerminal;
    }

    /** Injects the per-file Local History + Git actions shown on a file cell's menu. */
    public void setFileActions(FileActions fileActions) {
        this.fileActions = fileActions;
        toMap(
                "followCode",
                () -> mapView().setFollowCode(fileActions == null ? null : bearingsFollowCode(fileActions)));
    }

    /**
     * How the Map's cards and declaration rows follow the code: into the editor, where
     * the command runs at the place chosen — the editor window comes forward — and to related files on the Map.
     */
    private ProjectMapView.FollowCode bearingsFollowCode(FileActions actions) {
        return new ProjectMapView.FollowCode() {
            @Override
            public void follow(Path file, int line, int column, @Nullable String name, String commandId) {
                actions.followCode(file, line, column, name, commandId);
                raiseEditorWindow();
            }

            @Override
            public void relatedFiles(Path file, Consumer<List<Path>> found) {
                bearingsRelatedFiles(file, found);
            }

            @Override
            public void fileHistory(Path file) {
                actions.gitShowFileHistory(file);
                raiseEditorWindow();
            }

            @Override
            public void annotate(Path file) {
                actions.gitAnnotate(file);
                raiseEditorWindow();
            }

            @Override
            public void openUrl(String url) {
                actions.openExternalUrl(url);
            }

            @Override
            public void lastChange(
                    Path file, int startLine, int endLine, Consumer<GitService.@Nullable LastChange> found) {
                actions.gitLastChange(file, startLine, endLine, found);
            }

            @Override
            public void lineHistory(
                    Path file, int startLine, int endLine, int max, Consumer<LineHistory.Result> found) {
                actions.gitLineHistory(file, startLine, endLine, max, found);
            }

            @Override
            public void blame(Path root, Path file, Consumer<List<BlameParser.BlameLine>> found) {
                actions.gitBlame(root, file, found);
            }

            @Override
            public void openCommitFile(Path root, String hash, String path, @Nullable String previousPath) {
                actions.gitOpenCommitFile(root, hash, path, previousPath);
                raiseEditorWindow();
            }

            @Override
            public void copyPermalink(Path target, int startLine, int endLine) {
                actions.gitPermalink(
                        target, startLine, endLine, link -> mapStatusLine().show(GitPermalinks.copy(link)));
            }

            @Override
            public void workingChanges(Path folder, Consumer<GitChanges.Result> found) {
                actions.gitWorkingChanges(folder, found);
            }

            @Override
            public void compareWithHead(Path file) {
                actions.gitCompareWithHead(file);
                raiseEditorWindow();
            }

            @Override
            public void workingChanges(Path folder, GitService.ChangesBase base, Consumer<GitChanges.Result> found) {
                actions.gitWorkingChanges(folder, base, found);
            }

            @Override
            public void reviewRefs(Path folder, Consumer<GitService.ReviewRefs> found) {
                actions.gitReviewRefs(folder, found);
            }

            @Override
            public void compareWith(Path file, String ref, String label) {
                actions.gitCompareWithRef(file, ref, label);
                raiseEditorWindow();
            }
        };
    }

    /**
     * The files that exist among {@code file}'s related tests or subjects ({@link com.editora.search.RelatedFiles}):
     * its siblings first, then the Map's file list in the order the names are tried. Found on the search thread,
     * handed back on the FX thread; nothing outside the Map's folder.
     */
    void bearingsRelatedFiles(Path file, Consumer<List<Path>> found) {
        Path searchRoot = mapRoot;
        Path name = file.getFileName();
        List<String> names = name == null ? List.of() : RelatedFiles.candidates(name.toString());
        if (searchRoot == null || names.isEmpty()) {
            found.accept(List.of());
            return;
        }
        submitUnlessDisposed(searchExecutor, () -> {
            List<Path> out = new ArrayList<>();
            Path dir = file.getParent();
            for (String candidate : names) {
                Path sibling = dir == null ? null : dir.resolve(candidate);
                if (sibling != null && Files.isRegularFile(sibling)) {
                    out.add(sibling);
                }
            }
            ProjectFileList.Snapshot list = Vfs.isLocal(searchRoot) ? projectIndex.snapshot(searchRoot) : null;
            List<Path> elsewhere = new ArrayList<>();
            if (list != null) {
                Set<String> wanted = Set.copyOf(names);
                for (String relative : list.files()) {
                    String last = relative.substring(relative.lastIndexOf('/') + 1);
                    Path candidate = searchRoot.resolve(relative).normalize();
                    if (wanted.contains(last) && !out.contains(candidate) && !candidate.equals(file)) {
                        elsewhere.add(candidate);
                    }
                }
            }
            elsewhere.sort(Comparator.comparingInt((Path p) -> names.indexOf(String.valueOf(p.getFileName())))
                    .thenComparingInt(Path::getNameCount)
                    .thenComparing(Path::toString));
            out.addAll(elsewhere);
            Platform.runLater(() -> found.accept(List.copyOf(out)));
        });
    }

    /**
     * Injects the Simple UI mode check. While it answers true the cell menu keeps file management only — New
     * File / New Folder, Rename, Undo Move, Delete, Reveal in File Manager — as the Simple menu bar does.
     */
    public void setSimpleMode(BooleanSupplier simpleMode) {
        this.simpleMode = simpleMode;
    }

    /**
     * Where the Map's declaration cards and rows go: the file opened at a 0-based line, and the file opened
     * narrowed to a block. Either brings the editor window forward.
     */
    void setMapOpenActions(BiConsumer<Path, Integer> openAt, BiConsumer<Path, FoldRegions.Region> openNarrowed) {
        toMap(
                "openActions",
                () -> mapView()
                        .setOpenActions(
                                (file, line) -> {
                                    openAt.accept(file, line);
                                    raiseEditorWindow();
                                },
                                (file, block) -> {
                                    openNarrowed.accept(file, block);
                                    raiseEditorWindow();
                                }));
        // A library card's Open: the editor's library tab, as Go to Symbol opens a JDK or dependency symbol.
        toMap(
                "openLibrary",
                () -> mapView().setOpenLibrary((library, line) -> {
                    FileActions actions = fileActions;
                    if (actions != null) {
                        String name = LspManager.classFileTitle(library.uri()).replaceFirst("\\.class$", "");
                        actions.openWorkspaceSymbol(
                                library.anchor(),
                                new LspManager.WorkspaceSymbolMatch(name, "", "class", null, line, 0, library.uri()));
                        raiseEditorWindow();
                    }
                }));
    }

    /** The language server's outline of an open buffer, for the Map's structure columns. */
    void setMapServerSymbols(Function<Path, java.util.@Nullable List<SymbolNode>> symbols) {
        toMap("serverSymbols", () -> mapView().setServerSymbols(symbols));
    }

    /** The window's Git service, for the Map's recent changes (read on its activity lane). */
    void setMapGit(com.editora.git.@Nullable GitService service) {
        toMap("activityGit", () -> mapView().setActivityGit(service));
    }

    /** Injects bookmark/note actions and state used by both Project renderers. */
    public void setMarkerActions(MarkerActions markerActions) {
        this.markerActions = markerActions;
        toMap("markerActions", () -> {
            ProjectMapView view = mapView();
            view.setNotePreviewActions(markerActions);
            view.setPreviewMarkerActions(
                    markerActions == null
                            ? null
                            : new ProjectMapPreview.MarkerActions() {
                                @Override
                                public boolean personalNotesEnabled() {
                                    return markerActions.personalNotesEnabled();
                                }

                                @Override
                                public void addBookmark(Path file, int line) {
                                    markerActions.addBookmark(file, line);
                                }

                                @Override
                                public void addPersonalNote(Path file, NoteDraft draft) {
                                    // A card is only ever in the Map window: its prompt belongs over the Map.
                                    markerActions.addPersonalNote(
                                            file, draft, mapWindow().overlayHost());
                                }
                            });
            view.setMarkerCandidates(
                    () -> this.markerActions == null ? List.<Path>of() : this.markerActions.markedPaths());
            view.setMarkerStates(
                    path -> this.markerActions != null && this.markerActions.hasBookmarks(path),
                    path -> this.markerActions != null
                            && this.markerActions.personalNotesEnabled()
                            && this.markerActions.hasPersonalNotes(path));
        });
        refreshMarkers();
    }

    /**
     * Injects the "New ▸ &lt;type&gt;" handler ({@code (targetFolder, type)}) — creating the file itself
     * needs the window (the name prompt, opening the result, the status line), so the panel only offers
     * the menu.
     */
    public void setOnNewFile(BiConsumer<Path, NewFileType> onNewFile) {
        this.onNewFile = onNewFile;
    }

    /**
     * The folder menu's "New ▸" submenu: the generic File… and Folder… entries, the two everyday file
     * types, one submenu per {@link com.editora.template.NewFileCatalog} category, then the template
     * scaffolds.
     *
     * <p>Built from the catalog rather than written out, so a new file type appears here, in the palette
     * picker and in the tests from one table row. Each entry carries the same {@link FileIcons} glyph the
     * file will show in the tree once it exists, which is what makes a long list scannable.
     */
    private Menu newMenu(TreeItem<Path> dirItem, boolean simple) {
        Menu newMenu = new Menu(tr("newfile.menu.new"));
        newMenu.setGraphic(Icons.newFile());
        BiConsumer<Path, NewFileType> newFile = onNewFile;
        Consumer<Path> newFromTemplate = onNewFromTemplate;
        Consumer<Path> newMavenProject = onNewMavenProject;
        Consumer<Path> newSpringBootProject = onNewSpringBootProject;

        if (newFile != null) {
            newMenu.getItems().add(typeItem(NewFileCatalog.PLAIN, dirItem, newFile));
        }
        MenuItem folder =
                fileRow(ProjectRowCommands.Row.NEW_FOLDER, "project.menu.newFolder", Icons.newFolder(), dirItem, true);
        folder.getProperties().put(STAYS_IN_MAP, Boolean.TRUE); // asks over the Map window
        newMenu.getItems().add(folder);

        if (simple) {
            return newMenu; // a text file or a folder: no file-type catalog, templates or Maven project
        }
        if (newFile != null) {
            newMenu.getItems().add(new SeparatorMenuItem());
            for (NewFileType type : NewFileCatalog.topLevel()) {
                newMenu.getItems().add(typeItem(type, dirItem, newFile));
            }
            for (NewFileCatalog.Category category : NewFileCatalog.categories()) {
                Menu submenu = new Menu(tr(category.labelKey()));
                // The category's own glyph is its first member's — "Java" gets the Java icon, and so on.
                submenu.setGraphic(FileIcons.forFileName(category.types().get(0).suggestedFileName()));
                for (NewFileType type : category.types()) {
                    submenu.getItems().add(typeItem(type, dirItem, newFile));
                }
                newMenu.getItems().add(submenu);
            }
        }
        if (newFromTemplate != null || newMavenProject != null || newSpringBootProject != null) {
            newMenu.getItems().add(new SeparatorMenuItem());
        }
        if (newFromTemplate != null) {
            newMenu.getItems()
                    .add(fileRow(
                            ProjectRowCommands.Row.NEW_FROM_TEMPLATE,
                            "project.menu.newFromTemplate",
                            Icons.template(),
                            dirItem,
                            true));
        }
        if (newMavenProject != null) {
            newMenu.getItems()
                    .add(fileRow(
                            ProjectRowCommands.Row.NEW_MAVEN_PROJECT,
                            "project.menu.newMavenProject",
                            Icons.newFolder(),
                            dirItem,
                            true));
        }
        if (newSpringBootProject != null) {
            newMenu.getItems()
                    .add(fileRow(
                            ProjectRowCommands.Row.NEW_SPRING_BOOT_PROJECT,
                            "project.menu.newSpringBootProject",
                            Icons.springBoot(),
                            dirItem,
                            true));
        }
        return newMenu;
    }

    /**
     * A file type's display label: a proper name ("Python", "Dockerfile") verbatim, an ordinary word
     * ("Class", "Text File") from the i18n catalog. Shared with the palette picker so the menu and the
     * picker can never disagree about what a type is called.
     */
    static String labelFor(NewFileType type) {
        String literal = type.label(); // null unless type.hasLiteralLabel()
        return literal != null ? literal : tr(type.labelKey());
    }

    /** One "New ▸" entry: the type's label and the glyph the file will carry once it exists. */
    private MenuItem typeItem(NewFileType type, TreeItem<Path> dirItem, BiConsumer<Path, NewFileType> onNewFile) {
        MenuItem item = new MenuItem(labelFor(type));
        item.setGraphic(
                type.extension().isEmpty() && type.suggestedFileName().isEmpty()
                        ? Icons.newFile()
                        : FileIcons.forFileName(type.suggestedFileName()));
        item.setOnAction(e -> newFileOfType(dirItem, type, onNewFile));
        return item;
    }

    /** Creates a file of {@code type} in {@code dirItem}'s folder, as its "New ▸" row does. */
    private void newFileOfType(TreeItem<Path> dirItem, NewFileType type, BiConsumer<Path, NewFileType> onNewFile) {
        dirItem.setExpanded(true); // reveal where the new file will land
        if (dirItem instanceof MapRowItem) {
            mapNewFileFolder = dirItem.getValue(); // the file it opens is revealed on the Map (setActiveFile)
            mapNewFileAt = System.currentTimeMillis();
            revealCreatedOnMap(dirItem, dirItem.getValue());
        }
        onNewFile.accept(dirItem.getValue(), type);
    }

    /** Prompts for a name and creates a new subfolder inside {@code dirItem}'s directory. */
    private void newFolder(TreeItem<Path> dirItem) {
        OverlayInput.Prompt prompt = activePrompt();
        if (prompt == null) {
            return;
        }
        Path dir = dirItem.getValue();
        prompt.show(tr("project.newFolderTitle"), tr("project.newFolderContent"), "", input -> {
            String name = input.trim();
            if (name.isEmpty()) {
                return;
            }
            Path target = dir.resolve(name);
            // made off the FX thread (PERF-01, Pauta 6.2.0); the tree shows it when it is there
            OffFx.then(
                    "project-new-folder",
                    () -> {
                        if (Files.exists(target)) {
                            return Boolean.FALSE;
                        }
                        Files.createDirectories(target);
                        return Boolean.TRUE;
                    },
                    made -> {
                        if (!made.ok()) {
                            showError(tr("project.newFolderError", name, made.why()));
                            return;
                        }
                        if (!made.or(false)) {
                            showError(tr("project.newFolderExists", name));
                            return;
                        }
                        markLocalChange(List.of(target)); // tree re-listed below; the watcher skips its echo
                        onFolderCreated.accept(target);
                        dirItem.setExpanded(true); // reveal the new folder under its parent
                        refreshAfterChange();
                        revealCreatedOnMap(dirItem, target);
                    });
        });
    }

    private void renameItem(TreeItem<Path> item) {
        OverlayInput.Prompt prompt = activePrompt();
        if (prompt == null) {
            return;
        }
        Path path = item.getValue();
        prompt.show(
                tr("project.renameTitle"),
                tr("project.renameContent"),
                path.getFileName().toString(),
                input -> {
                    String name = input.trim();
                    if (name.isEmpty()) {
                        return;
                    }
                    Path target = path.resolveSibling(name);
                    if (target.equals(path)) {
                        return; // the same name: nothing to do
                    }
                    // whether the name is taken is looked at off the FX thread (PERF-01, Pauta 6.2.0)
                    OffFx.then(
                            "project-rename-look",
                            () -> Files.exists(target) && !caseOnlyRename(path, target),
                            taken -> {
                                if (taken.or(false)) {
                                    showError(tr("project.newFolderExists", name)); // taken: say so, do not just close
                                    return;
                                }
                                MoveProceed[] proceed = new MoveProceed[1];
                                proceed[0] = new MoveProceed(ok -> {
                                    if (ok) {
                                        move(path, target, proceed[0]); // says why when the file is gone by now
                                    } else {
                                        proceed[0].land(Moved.NOT);
                                    }
                                });
                                renameParticipant.willRename(path, target, proceed[0]);
                            });
                });
    }

    /**
     * Whether renaming {@code path} to {@code target} only changes the case of its name on a file system that
     * ignores case (macOS, Windows): {@code target} then "exists" — it is the file itself.
     */
    static boolean caseOnlyRename(Path path, Path target) {
        Path from = path.getFileName();
        Path to = target.getFileName();
        if (from == null || to == null || from.toString().equals(to.toString())) {
            return false;
        }
        if (!from.toString().equalsIgnoreCase(to.toString())) {
            return false;
        }
        try {
            return Files.isSameFile(path, target);
        } catch (IOException | RuntimeException unknown) {
            return false;
        }
    }

    /**
     * Renames {@code path} to {@code target}. A case-only rename goes through a temporary name in the same
     * folder: on a case-insensitive file system a direct move to the other case is a no-op or "already exists".
     */
    static void moveRenaming(Path path, Path target) throws IOException {
        if (!caseOnlyRename(path, target)) {
            Files.move(path, target);
            return;
        }
        Path step = path.resolveSibling(path.getFileName() + ".editora-rename-" + System.nanoTime());
        Files.move(path, step);
        try {
            Files.move(step, target);
        } catch (IOException ex) {
            Files.move(step, path); // put it back under the name it had
            throw ex;
        }
    }

    /**
     * Renames {@code path} to {@code target} off the FX thread (PERF-01, Pauta 6.2.0); then, on it, the tree and the
     * open tabs follow, and {@code proceed} hears that it landed.
     */
    private void move(Path path, Path target, MoveProceed proceed) {
        OffFx.then(
                "project-rename",
                () -> {
                    moveRenaming(path, target);
                    return Moved.look(path, target);
                },
                done -> {
                    Moved moved = done.value();
                    if (moved == null) {
                        showError(tr("project.renameError", path.getFileName(), done.why()));
                        proceed.land(Moved.NOT);
                        return;
                    }
                    markLocalChange(List.of(path, target)); // tree re-listed below; the watcher skips its echo
                    mapPathRenamed(path, target); // a renamed open folder stays open in the Map
                    refreshAfterChange();
                    onFileRenamed.accept(path, target);
                    proceed.land(moved);
                });
    }

    /** How many of {@code files} a delete would move to the trash rather than delete for good. */
    static int trashCount(List<Path> files, DeleteOperations operations) {
        int count = 0;
        for (Path file : files) {
            if (operations.movesToTrash(file)) {
                count++;
            }
        }
        return count;
    }

    /**
     * The text of the delete confirmation for {@code files}, {@code trashed} of which go to the trash:
     * "Move … to the trash?" when all do, the long-standing "Delete …? This cannot be undone." when none do,
     * and a sentence giving both counts when the selection is mixed. Package-visible for tests.
     */
    static String deleteQuestion(List<Path> files, int trashed) {
        int total = files.size();
        if (trashed >= total) {
            return total == 1
                    ? tr("project.trashFileBody", files.get(0).getFileName())
                    : tr("project.trashMultiBody", total);
        }
        if (trashed <= 0) {
            return total == 1
                    ? tr("project.deleteFileBody", files.get(0).getFileName())
                    : tr("project.deleteMultiBody", total);
        }
        return tr("project.deleteMixedBody", total, trashed, total - trashed);
    }

    // --- drag-to-move + multi-delete (mini file-manager) ---

    /**
     * Whether moving {@code source} into directory {@code targetDir} is valid and not a no-op: the target
     * can't be the source's current parent (already there), and can't be the source itself or a descendant of
     * it (a folder can't move into its own subtree). Pure — package-visible for tests.
     */
    static boolean canMoveInto(Path source, Path targetDir) {
        if (source == null || targetDir == null) {
            return false;
        }
        Path s = source.toAbsolutePath().normalize();
        Path t = targetDir.toAbsolutePath().normalize();
        if (t.equals(s.getParent())) {
            return false; // no-op: already in this folder
        }
        return !t.startsWith(s); // t == s (onto itself) or a descendant of s → invalid
    }

    /** True if at least one of {@code sources} can meaningfully move into {@code targetDir}. */
    static boolean canDropInto(List<Path> sources, Path targetDir) {
        return sources != null && sources.stream().anyMatch(s -> canMoveInto(s, targetDir));
    }

    /**
     * Drops any source that already lives under another source, so a selection holding both a folder and
     * something inside it moves once (the folder carries its contents along). Without this the parent moves
     * first — {@code TreeView} hands the selection back in row order — and the child's own move then fails
     * with a {@code NoSuchFileException} on a path that no longer exists. Pure — package-visible for tests.
     */
    static List<Path> pruneNestedSources(List<Path> sources) {
        if (sources == null || sources.size() < 2) {
            return sources == null ? List.of() : List.copyOf(sources);
        }
        List<Path> norm = sources.stream()
                .filter(Objects::nonNull)
                .map(p -> p.toAbsolutePath().normalize())
                .toList();
        List<Path> out = new ArrayList<>();
        for (Path p : norm) {
            boolean nested = norm.stream().anyMatch(other -> !other.equals(p) && p.startsWith(other));
            if (!nested) {
                out.add(p);
            }
        }
        return out;
    }

    /** One completed move, kept so the last drag-move can be taken back. */
    record Move(Path from, Path to) {}

    /** The moves of the most recent drag-move, in the order they were made; empty when there is none. */
    private List<Move> lastMove = List.of();

    /**
     * Whether a drag-move of {@code sources} asks first: a folder (its whole subtree is relocated, which in a
     * build tree silently breaks packages and imports) or more than one item. A single file moves at once,
     * as before. Pure over the file system — package-visible for tests.
     */
    static boolean moveNeedsConfirmation(List<Path> sources) {
        if (sources == null || sources.isEmpty()) {
            return false;
        }
        return sources.size() > 1 || Files.isDirectory(sources.get(0));
    }

    /** The question asked before a drag-move that {@link #moveNeedsConfirmation needs one}. */
    static String moveQuestion(List<Path> sources, Path targetDir) {
        Object target = targetDir.getFileName() == null ? targetDir : targetDir.getFileName();
        return sources.size() == 1
                ? tr("project.moveFolderBody", sources.get(0).getFileName(), target)
                : tr("project.moveMultiBody", sources.size(), target);
    }

    /** Moves each of {@code sources} into {@code targetDir} (drag-and-drop). Skips no-ops, name conflicts,
     *  and invalid moves (into itself); reports how many moved. A folder or a multi-selection is confirmed
     *  first — a drag that ends on a folder row is easy to make by accident. Notifies {@code onFileRenamed}
     *  per moved path so open buffers (a file, or files under a moved folder) follow, and remembers the moves
     *  so {@link #undoLastMove()} can take them back. */
    private void moveInto(List<Path> dropped, @Nullable Path targetDir) {
        List<Path> sources = pruneNestedSources(dropped);
        if (sources.isEmpty() || targetDir == null) {
            return;
        }
        if (moving) {
            // one drag at a time: a second drop during the first's jdtls answer shared its state, and lost a move
            // that it reported as cancelled
            fileOpStatus(tr("project.moveInProgress"));
            return;
        }
        moving = true;
        // What is there, what is a folder and what holds Java are looked at off the FX thread (PERF-01, Pauta 6.2.0).
        OffFx.then("project-move-look", () -> MovePlan.into(sources, targetDir), looked -> {
            MovePlan plan = looked.value();
            if (plan == null || !plan.targetIsFolder()) {
                moving = false;
                return;
            }
            moveInto(plan, targetDir);
        });
    }

    /**
     * What a drag-move or its Undo Move needs from the disk before it asks anything: the moves it can make, how many
     * it cannot, whether it asks first ({@link #moveNeedsConfirmation}) and how many of them are Java items
     * ({@link #javaItems}). Read off the FX thread.
     */
    record MovePlan(boolean targetIsFolder, List<Move> moves, int skipped, boolean needsConfirmation, int javaItems) {

        static MovePlan into(List<Path> sources, Path targetDir) {
            BlockingSites.enter("ProjectPanel.movePlan");
            if (!Files.isDirectory(targetDir)) {
                return new MovePlan(false, List.of(), 0, false, 0);
            }
            int skipped = 0;
            List<Path> movable = new ArrayList<>();
            for (Path src : sources) {
                // a file/folder of that name already there is never clobbered
                if (!canMoveInto(src, targetDir) || Files.exists(targetDir.resolve(src.getFileName()))) {
                    skipped++;
                } else {
                    movable.add(src);
                }
            }
            List<Move> planned = new ArrayList<>();
            for (Path src : movable) {
                planned.add(new Move(src, targetDir.resolve(src.getFileName())));
            }
            return new MovePlan(
                    true, planned, skipped, moveNeedsConfirmation(movable), ProjectPanel.javaItems(planned));
        }

        static MovePlan back(List<Move> moves) {
            BlockingSites.enter("ProjectPanel.movePlan");
            int stuck = 0;
            List<Move> back = new ArrayList<>();
            for (int i = moves.size() - 1; i >= 0; i--) {
                Move move = moves.get(i);
                Path parent = move.from().getParent();
                if (!Files.exists(move.to(), LinkOption.NOFOLLOW_LINKS)
                        || Files.exists(move.from(), LinkOption.NOFOLLOW_LINKS)
                        || parent == null
                        || !Files.isDirectory(parent)) {
                    stuck++;
                } else {
                    back.add(new Move(move.to(), move.from())); // moved back as moved: jdtls edits the packages back
                }
            }
            return new MovePlan(true, back, stuck, false, ProjectPanel.javaItems(back));
        }
    }

    private void moveInto(MovePlan plan, Path targetDir) {
        List<Path> movable = plan.moves().stream().map(Move::from).toList();
        if (plan.needsConfirmation() && !confirmQuestion.test(moveQuestion(movable, targetDir))) {
            moving = false;
            fileOpStatus(tr("project.moveCancelled"));
            return;
        }
        List<Move> planned = plan.moves();
        int alreadySkipped = plan.skipped();
        refused[0] = 0;
        editFailed[0] = 0;
        renameParticipant.beginMove(plan.javaItems()); // the question is about the Java items only (BV3)
        moveThrough(planned, 0, new ArrayList<>(), new int[] {0}, (done, failed) -> {
            int moved = done.size();
            if (moved > 0) {
                lastMove = List.copyOf(done); // each move was recorded as a local change when it was made
                refreshAfterChange();
            }
            int notMoved = alreadySkipped + failed - refused[0];
            String status = editFailed[0] > 0
                    // the Java server's edit no longer applied: a failure, not the user's No
                    ? tr("project.moveEditFailed", moved, editFailed[0])
                    : moved == 0 && refused[0] > 0 && notMoved == 0
                            ? tr("project.moveCancelled") // "No" to moving without edits is no conflict (BV3)
                            : notMoved == 0 && refused[0] > 0
                                    // some moved, the rest kept by that "No": said, not left out
                                    ? tr("project.movedSomeKept", moved, targetDir.getFileName(), refused[0])
                                    : notMoved == 0
                                            ? tr("project.moved", moved, targetDir.getFileName())
                                            : tr("project.movedSome", moved, notMoved);
            fileOpStatus(status);
            moving = false;
            renameParticipant.endMove(false, status);
        });
    }

    /**
     * Moves {@code moves[i…]} one after another, each through the rename participant first: a {@code .java} file
     * or package folder moved by drag-and-drop is a Move refactoring, its package line and the imports of its
     * users edited by jdtls, as a tree rename is. The next move waits for the last one's
     * edits, which must land before jdtls is asked again. {@code finish} gets the moves made and the count that
     * failed or were refused.
     */
    private void moveThrough(
            List<Move> moves, int i, List<Move> done, int[] failed, BiConsumer<List<Move>, Integer> finish) {
        if (i >= moves.size()) {
            finish.accept(done, failed[0]);
            return;
        }
        Move m = moves.get(i);
        // On the next pulse: the participant records what this move did once it has landed, and the last move's
        // finish ends the drag. Run inline, the drag ended before its last file's edit was recorded, and undoing it
        // left that file in the wrong package.
        Runnable next = () -> Platform.runLater(() -> moveThrough(moves, i + 1, done, failed, finish));
        MoveProceed[] proceed = new MoveProceed[1];
        proceed[0] = new MoveProceed(ok -> {
            if (!ok) {
                failed[0]++;
                if (renameParticipant.refusedByUser()) {
                    refused[0]++;
                } else {
                    editFailed[0]++;
                }
                proceed[0].land(Moved.NOT);
                next.run();
                return;
            }
            // the move itself off the FX thread (PERF-01, Pauta 6.2.0); then the tabs follow, then the next one
            OffFx.then(
                    "project-move",
                    () -> {
                        Files.move(m.from(), m.to());
                        return Moved.look(m.from(), m.to());
                    },
                    moved -> {
                        Moved landed = moved.value();
                        if (landed == null) {
                            showError(tr("project.moveError", m.from().getFileName(), moved.why()));
                            failed[0]++;
                            proceed[0].land(Moved.NOT);
                        } else {
                            markLocalChange(List.of(m.from(), m.to()));
                            mapPathRenamed(m.from(), m.to());
                            onFileRenamed.accept(m.from(), m.to()); // the open buffer(s) of a moved file / dir
                            done.add(m);
                            proceed[0].land(landed);
                        }
                        next.run();
                    });
        });
        renameParticipant.willRename(m.from(), m.to(), proceed[0]);
    }

    /** The moves of the drag under way that the participant refused (the user said not to move without edits). */
    private final int[] refused = {0};

    /** The moves of the drag under way whose Java edit failed to apply: not the user's choice (BR4). */
    private final int[] editFailed = {0};

    /** Whether a drag-move or its Undo Move is under way; another drop is refused until it ends (BR4). */
    private boolean moving;

    /**
     * The Java items among {@code moves}, which the participant may ask about: {@code .java} files, and folders with
     * Java in them (a folder of text files is none).
     */
    static int javaItems(List<Move> moves) {
        return (int) moves.stream()
                .filter(m -> m.from().toString().endsWith(".java") || LspManager.mayHoldJava(m.from()))
                .count();
    }

    /** Whether there is a drag-move to take back (the tree menu offers "Undo Move" while there is). */
    boolean canUndoMove() {
        return !lastMove.isEmpty();
    }

    /**
     * Takes back the most recent drag-move: every item that is still where the move put it, and whose old
     * place is still free, goes back there (never onto something that has appeared since). Open buffers
     * follow through {@code onFileRenamed}, as they did on the way out. One step: after it there is nothing
     * to undo until the next move.
     */
    void undoLastMove() {
        if (moving) {
            fileOpStatus(tr("project.undoMoveInProgress")); // not "drop again": this was Undo Move (BQ5)
            return;
        }
        List<Move> moves = lastMove;
        lastMove = List.of();
        if (moves.isEmpty()) {
            return;
        }
        moving = true;
        // Where each item is now is looked at off the FX thread (PERF-01, Pauta 6.2.0).
        OffFx.then("project-move-look", () -> MovePlan.back(moves), looked -> {
            MovePlan plan = looked.value();
            if (plan == null) {
                moving = false;
                fileOpStatus(tr("project.moveUndoneSome", 0, moves.size()));
                return;
            }
            undoMove(plan);
        });
    }

    private void undoMove(MovePlan plan) {
        List<Move> back = plan.moves();
        int alreadyStuck = plan.skipped();
        refused[0] = 0;
        editFailed[0] = 0;
        renameParticipant.beginMove(plan.javaItems());
        moveThrough(back, 0, new ArrayList<>(), new int[] {0}, (done, failed) -> {
            if (!done.isEmpty()) {
                refreshAfterChange(); // each move back was recorded as a local change when it was made
            }
            // a "No" to moving back without edits is the user's choice, not a conflict
            int notBack = alreadyStuck + failed - refused[0];
            String status = editFailed[0] > 0
                    ? tr("project.moveEditFailed", done.size(), editFailed[0])
                    : notBack == 0 && refused[0] > 0
                            ? tr("project.moveUndoneKept", done.size(), refused[0])
                            : notBack == 0
                                    ? tr("project.moveUndone", done.size())
                                    : tr("project.moveUndoneSome", done.size(), notBack);
            fileOpStatus(status);
            moving = false;
            renameParticipant.endMove(true, status);
        });
    }

    /** Undo Last Refactoring took the last drag-move back: there is nothing left for Undo Move. */
    void forgetLastMove() {
        lastMove = List.of();
    }

    /** The files to act on for a cell action: the whole multi-selection when {@code clicked} is part of it,
     *  else just {@code clicked}. Excludes the root. */
    private List<TreeItem<Path>> actionTargets(@Nullable TreeItem<Path> clicked) {
        List<TreeItem<Path>> sel = new ArrayList<>(tree.getSelectionModel().getSelectedItems());
        sel.removeIf(i -> i == null || i.getValue() == null || i.getValue().equals(root));
        if (clicked != null && sel.contains(clicked) && sel.size() > 1) {
            return sel;
        }
        return clicked == null ? List.of() : List.of(clicked);
    }

    /** Deletes the selected files (or just {@code clicked}); confirms once. Folders/root are skipped (delete
     *  is files-only, like the single-file menu). */
    private void deleteSelected(@Nullable TreeItem<Path> clicked) {
        List<Path> selected =
                actionTargets(clicked).stream().map(TreeItem::getValue).toList();
        if (selected.isEmpty() || deleting) {
            return;
        }
        // Which of them are files, and which would go to the trash, is looked at off the FX thread (PERF-01, Pauta
        // 6.2.0); then the question. A second Delete meanwhile does nothing.
        deleting = true;
        DeleteOperations operations = deleteOperations;
        OffFx.then(
                "project-delete-look",
                () -> {
                    List<Path> files = new ArrayList<>();
                    for (Path p : selected) {
                        if (Files.isRegularFile(p)) {
                            files.add(p);
                        }
                    }
                    return new DeleteLook(files, trashCount(files, operations));
                },
                looked -> {
                    deleting = false;
                    DeleteLook look = looked.value();
                    if (look == null || look.files().isEmpty()) {
                        return;
                    }
                    if (Confirm.ask(dialogOwner(), deleteFilesQuestion(look.files(), look.trashed()))) {
                        deleteConfirmed(look.files());
                    }
                });
    }

    /** The files of a Delete and how many of them go to the trash, looked at off the FX thread. */
    private record DeleteLook(List<Path> files, int trashed) {}

    /** Set while {@link #deleteSelected} looks at what it would delete. */
    private boolean deleting;

    /** Runs the post-confirmation delete transaction: preflight every file, verify every captured preimage,
     *  then perform the filesystem deletes. Package-visible completion lets integration tests await the same
     *  asynchronous boundary the UI uses without timing sleeps. */
    CompletableFuture<DeleteResult> deleteConfirmed(List<Path> requested) {
        CompletableFuture<DeleteResult> completion = new CompletableFuture<>();
        List<Path> files = requested == null
                ? List.of()
                : requested.stream().filter(Objects::nonNull).distinct().toList();
        if (files.isEmpty()) {
            completion.complete(new DeleteResult(true, 0, List.of()));
            return completion;
        }
        try {
            deletePreparation.prepare(files, approval -> onFx(() -> finishDelete(files, approval, completion)));
        } catch (RuntimeException failure) {
            completion.complete(new DeleteResult(false, 0, files));
        }
        return completion;
    }

    private void finishDelete(List<Path> files, DeleteApproval approval, CompletableFuture<DeleteResult> completion) {
        if (completion.isDone()) {
            return;
        }
        if (approval == null || !approval.permitted()) {
            completion.complete(new DeleteResult(false, 0, files));
            return;
        }
        // The check that nothing changed, the deletes and the moves to the trash (which can run `gio trash` and
        // wait for it) are made off the FX thread (PERF-01, Pauta 6.2.0); what they did is shown back on it.
        deleteWork.execute(() -> {
            DeleteOutcome outcome = deleteNow(files, approval);
            onFx(() -> afterDelete(files, outcome, completion));
        });
    }

    /** Where a confirmed delete does its file work. TEST SEAM. */
    Executor deleteWork = BlockingTasks.named("project-delete");

    /**
     * What a delete did: {@code changed} names a file that no longer holds what the user saw (nothing was then
     * deleted), else the files deleted (or trashed), how many went to the trash, the failures with their messages,
     * and the files the trash refused.
     */
    private record DeleteOutcome(
            @Nullable Path changed,
            List<Path> deleted,
            int trashed,
            @Nullable Path firstTrashed,
            Map<Path, String> failed,
            List<Path> refusedByTrash,
            @Nullable String trashRefusal) {}

    /** The delete's file work, on {@link #deleteWork}. */
    private DeleteOutcome deleteNow(List<Path> files, DeleteApproval approval) {
        BlockingSites.enter("ProjectPanel.delete");
        for (Map.Entry<Path, byte[]> expected : approval.expectedBytes().entrySet()) {
            try {
                if (!Arrays.equals(expected.getValue(), deleteOperations.readAllBytes(expected.getKey()))) {
                    return new DeleteOutcome(expected.getKey(), List.of(), 0, null, Map.of(), List.of(), null);
                }
            } catch (IOException | RuntimeException changedOrMissing) {
                return new DeleteOutcome(expected.getKey(), List.of(), 0, null, Map.of(), List.of(), null);
            }
        }
        List<Path> deleted = new ArrayList<>();
        int trashed = 0;
        Path firstTrashed = null;
        Map<Path, String> failed = new LinkedHashMap<>();
        List<Path> refusedByTrash = new ArrayList<>();
        String trashRefusal = null;
        for (Path file : files) {
            boolean toTrash = deleteOperations.movesToTrash(file);
            try {
                if (toTrash) {
                    deleteOperations.moveToTrash(file);
                    trashed++;
                    firstTrashed = firstTrashed == null ? file : firstTrashed;
                } else {
                    deleteOperations.delete(file);
                }
            } catch (IOException | RuntimeException failure) {
                if (toTrash) {
                    // The user was told "to the trash". Deleting for good instead is a different act: ask.
                    refusedByTrash.add(file);
                    trashRefusal = trashRefusal == null ? String.valueOf(failure.getMessage()) : trashRefusal;
                } else {
                    failed.put(file, String.valueOf(failure.getMessage()));
                }
                continue;
            }
            deleted.add(file);
        }
        return new DeleteOutcome(null, deleted, trashed, firstTrashed, failed, refusedByTrash, trashRefusal);
    }

    /** Shows what the delete did, asks about the files the trash refused, and completes. FX thread. */
    private void afterDelete(List<Path> files, DeleteOutcome outcome, CompletableFuture<DeleteResult> completion) {
        Path changed = outcome.changed();
        if (changed != null) {
            fileOpStatus(tr("project.deleteChanged", changed.getFileName()));
            completion.complete(new DeleteResult(false, 0, files));
            return;
        }
        List<Path> failed = new ArrayList<>();
        outcome.failed().forEach((file, message) -> {
            failed.add(file);
            showError(tr("project.deleteError", file.getFileName(), message));
        });
        outcome.deleted().forEach(onFileDeleted);
        List<Path> refusedByTrash = outcome.refusedByTrash();
        if (refusedByTrash.isEmpty()) {
            finishDeleteReport(files, outcome.deleted().size(), outcome, failed, completion);
            return;
        }
        boolean permanently = confirmPermanentDelete.test(
                permanentDeleteQuestion(refusedByTrash, outcome.trashRefusal()).message());
        if (!permanently) {
            failed.addAll(refusedByTrash); // kept, by the user's choice
            finishDeleteReport(files, outcome.deleted().size(), outcome, failed, completion);
            return;
        }
        deleteWork.execute(() -> {
            BlockingSites.enter("ProjectPanel.delete");
            List<Path> gone = new ArrayList<>();
            Map<Path, String> notGone = new LinkedHashMap<>();
            for (Path file : refusedByTrash) {
                try {
                    deleteOperations.delete(file);
                    gone.add(file);
                } catch (IOException | RuntimeException failure) {
                    notGone.put(file, String.valueOf(failure.getMessage()));
                }
            }
            onFx(() -> {
                notGone.forEach((file, message) -> {
                    failed.add(file);
                    showError(tr("project.deleteError", file.getFileName(), message));
                });
                gone.forEach(onFileDeleted);
                finishDeleteReport(files, outcome.deleted().size() + gone.size(), outcome, failed, completion);
            });
        });
    }

    private void finishDeleteReport(
            List<Path> files,
            int deleted,
            DeleteOutcome outcome,
            List<Path> failed,
            CompletableFuture<DeleteResult> completion) {
        if (deleted > 0) {
            markLocalChange(files);
            refreshAfterChange();
        }
        int trashed = outcome.trashed();
        Path firstTrashed = outcome.firstTrashed();
        if (trashed == 1 && firstTrashed != null) {
            fileOpStatus(tr("project.trashedOne", String.valueOf(firstTrashed.getFileName())));
        } else if (trashed > 1) {
            fileOpStatus(tr("project.trashedMany", trashed));
        }
        completion.complete(new DeleteResult(true, deleted, failed));
    }

    private static void onFx(Runnable action) {
        if (Platform.isFxApplicationThread()) {
            action.run();
        } else {
            Platform.runLater(action);
        }
    }

    /**
     * Records the paths an in-app filesystem change touched (a renamed or moved item at both ends, a deleted
     * one, a created folder), so the watcher's echo of that change does not refresh again for a short window.
     * Only events at or under these paths are skipped: an outside change in the same window still lands.
     */
    private void markLocalChange(Collection<Path> paths) {
        searchFilesChanged(paths); // the Map search's file list follows what the operation did
        long now = localWriteClockForTest.getAsLong();
        localChanges.values().removeIf(at -> now - at >= localWriteWindowMs);
        for (Path path : paths) {
            if (path != null) {
                localChanges.put(path.toAbsolutePath().normalize(), now);
            }
        }
    }

    private boolean changedLocally(Path path) {
        if (localChanges.isEmpty()) {
            return false;
        }
        long now = localWriteClockForTest.getAsLong();
        Path normalized = path.toAbsolutePath().normalize();
        for (Map.Entry<Path, Long> change : localChanges.entrySet()) {
            if (now - change.getValue() < localWriteWindowMs && normalized.startsWith(change.getKey())) {
                return true;
            }
        }
        return false;
    }

    /** Shows a modal error dialog when a filesystem operation (rename/delete) fails. */
    private void showError(String message) {
        Alert alert = Dialogs.styled(new Alert(Alert.AlertType.ERROR, message, ButtonType.OK));
        alert.initOwner(dialogOwner());
        alert.setTitle(tr("project.fileErrorTitle"));
        alert.setHeaderText(null);
        Dialogs.showAndWait(alert);
    }

    /**
     * Refreshes the view after an in-app rename/delete by re-scanning the live tree from disk (by path) —
     * <em>not</em> the captured {@code TreeItem}. The confirm/rename dialog is a separate window, so closing
     * it regains focus on the main window and fires its focus-regain {@link #refreshTree()}, which rebuilds
     * the tree with new node instances; the captured item is then detached and removing/reloading it would
     * be a no-op. Re-listing from disk drops the just-deleted file (and shows the renamed name) reliably.
     */
    private void refreshAfterChange() {
        if (filtering) {
            if (isMapShowing()) {
                mapView().refresh(); // refreshTree would have, but a filtered tree is re-searched instead
            }
            rebuildBody();
        } else {
            refreshTree();
        }
        if (isMapShowing() && !mapFilterField().getText().isBlank()) {
            // Re-running the search only reloads the Map when the matches changed; the refresh above covers a
            // deleted or renamed row that was not a match.
            searchMap();
        }
    }

    // --- lazy tree node ---

    /** Lazily-populated tree node: lists its directory the first time its children are requested. */
    private final class PathItem extends TreeItem<Path> {
        private boolean loaded;
        private final boolean directory;
        private final boolean showHidden;
        private boolean childrenReady;
        private long loadGeneration;

        PathItem(Path path, boolean showHidden, boolean directory) {
            this(path, showHidden, directory, false);
        }

        PathItem(Path path, boolean showHidden, boolean directory, boolean loaded) {
            super(path);
            this.showHidden = showHidden;
            this.directory = directory;
            this.loaded = loaded;
            this.childrenReady = loaded || !directory;
        }

        @Override
        public boolean isLeaf() {
            return !directory;
        }

        @Override
        public ObservableList<TreeItem<Path>> getChildren() {
            if (!loaded) {
                loaded = true;
                if (directory) {
                    childrenReady = false;
                    long generation = ++loadGeneration;
                    long treeGeneration = searchGen.get();
                    Path parent = getValue();
                    submitUnlessDisposed(listExecutor, () -> {
                        Runnable hook = beforeDirectoryListForTest;
                        if (hook != null) {
                            hook.run();
                        }
                        List<PathEntry> entries = listDir(parent, showHidden);
                        Platform.runLater(() -> {
                            if (disposed
                                    || !loaded
                                    || generation != loadGeneration
                                    || treeGeneration != searchGen.get()) {
                                return;
                            }
                            if (entries.isEmpty() && RemoteReadFailure.connectionClosed(parent)) {
                                onStatus.accept(RemoteReadFailure.unreadable(parent)); // not "an empty folder"
                            }
                            List<TreeItem<Path>> kids = new ArrayList<>(entries.size());
                            for (PathEntry child : entries) {
                                kids.add(new PathItem(child.path(), showHidden, child.directory()));
                            }
                            PathItem.super.getChildren().setAll(kids);
                            childrenReady = true;
                            restorePendingTreeSelection();
                            if (tree.getRoot() instanceof PathItem currentRoot) {
                                continuePendingReveal(currentRoot);
                            }
                            syncWatches();
                        });
                    });
                }
            }
            return super.getChildren();
        }

        /**
         * Lists this directory again off the FX thread and reconciles the rows with the result: rows for
         * entries that are still there are kept (with their expansion, their loaded children and their place
         * in the selection), and only the differences are inserted or removed. A no-op while the first
         * listing is still in flight — that one is as fresh as this would be.
         */
        void refresh() {
            if (!directory || !loaded || !childrenReady || filtering) {
                return;
            }
            long generation = ++loadGeneration;
            long treeGeneration = searchGen.get();
            Path parent = getValue();
            directoryListCountForTest++;
            submitUnlessDisposed(listExecutor, () -> {
                Runnable hook = beforeDirectoryListForTest;
                if (hook != null) {
                    hook.run();
                }
                List<PathEntry> entries = listDir(parent, showHidden);
                Platform.runLater(() -> {
                    if (disposed || !loaded || generation != loadGeneration || treeGeneration != searchGen.get()) {
                        return;
                    }
                    if (entries.isEmpty() && RemoteReadFailure.connectionClosed(parent)) {
                        onStatus.accept(RemoteReadFailure.unreadable(parent)); // not "an empty folder"
                    }
                    TreeItem<Path> selectedItem = tree.getSelectionModel().getSelectedItem();
                    Path selected = selectedItem == null ? null : selectedItem.getValue();
                    boolean changed = ChildReconciler.reconcile(
                            PathItem.super.getChildren(),
                            entries,
                            item -> new PathEntry(item.getValue(), !item.isLeaf()),
                            entry -> new PathItem(entry.path(), showHidden, entry.directory()));
                    if (!changed) {
                        return;
                    }
                    TreeItem<Path> now = tree.getSelectionModel().getSelectedItem();
                    if (selected != null && (now == null || !selected.equals(now.getValue()))) {
                        pendingTreeSelection = selected; // a wholesale replacement dropped it: put it back
                        restorePendingTreeSelection();
                        pendingTreeSelection = null;
                    }
                    syncWatches();
                });
            });
        }
    }

    private void restorePendingTreeSelection() {
        Path selected = pendingTreeSelection;
        TreeItem<Path> currentRoot = tree.getRoot();
        if (selected == null || currentRoot == null) {
            return;
        }
        TreeItem<Path> found = findVisible(currentRoot, selected);
        if (found != null) {
            tree.getSelectionModel().select(found);
            pendingTreeSelection = null;
        }
    }

    record PathEntry(Path path, boolean directory) {}

    /** Directory children: directories first then files, case-insensitive; dotfiles hidden unless
     *  {@code includeHidden}, and the repository's own {@code .git} never listed; empty on error. Package-visible
     *  for tests. */
    static List<PathEntry> listDir(Path dir, boolean includeHidden) {
        List<PathEntry> dirs = new ArrayList<>();
        List<PathEntry> files = new ArrayList<>();
        try (Stream<Path> entries = Files.list(dir)) {
            entries.forEach(p -> {
                String name = p.getFileName().toString();
                if (includeHidden ? name.equals(".git") : name.startsWith(".")) {
                    return;
                }
                boolean directory = Files.isDirectory(p);
                (directory ? dirs : files).add(new PathEntry(p, directory));
            });
        } catch (IOException | RuntimeException ex) {
            return List.of();
        }
        // The directory flag was read once, above; the comparator must not stat again per comparison.
        List<PathEntry> all = new ArrayList<>(dirs.size() + files.size());
        all.addAll(dirs);
        all.addAll(files);
        all.sort(ProjectPathOrder.forFolder(
                all, PathEntry::directory, e -> e.path().getFileName().toString()));
        return all;
    }

    /** All mutually-exclusive style classes a tree cell may carry (cleared before re-adding on each render). */
    private static final String[] CELL_CLASSES = {
        "folder-cell",
        "file-cell",
        "modified-file",
        "project-open-file",
        "project-current-open-file",
        "git-status-added",
        "git-status-modified",
        "git-status-deleted",
        "git-status-renamed",
        "git-status-untracked",
        "git-status-conflict",
        "git-status-dir-changed"
    };

    private final class PathCell extends TreeCell<Path> {
        PathCell() {
            // Build the (20-odd node, SVG-iconed) menu only when it's actually asked for. Doing it in
            // updateItem would re-allocate the whole thing for every visible row on each cell recycle —
            // i.e. on every scroll tick and every tree.refresh() from setGitStatus/refreshModified.
            setOnContextMenuRequested(e -> {
                TreeItem<Path> ti = getTreeItem();
                Path item = getItem();
                if (isEmpty() || ti == null || item == null) {
                    return;
                }
                boolean isDir = ti instanceof PathItem pi ? !pi.isLeaf() : Files.isDirectory(item);
                contextMenuFor(ti, isDir, item.equals(root)).show(this, e.getScreenX(), e.getScreenY());
                e.consume();
            });
            // Drag a file/folder (or the whole multi-selection) and drop it onto a folder to MOVE it there.
            setOnDragDetected(e -> {
                TreeItem<Path> ti = getTreeItem();
                if (filtering
                        || ti == null
                        || ti.getValue() == null
                        || ti.getValue().equals(root)) {
                    return; // no drag from the flat filtered view or from the project root
                }
                List<Path> paths = new ArrayList<>();
                for (TreeItem<Path> it : actionTargets(ti)) {
                    paths.add(it.getValue());
                }
                if (paths.isEmpty()) {
                    return;
                }
                draggedPaths = paths;
                Dragboard db = startDragAndDrop(TransferMode.MOVE);
                ClipboardContent content = new ClipboardContent();
                content.putString("project-file"); // in-panel marker; the real payload is draggedPaths
                db.setContent(content);
                SnapshotParameters params = new SnapshotParameters();
                params.setFill(Color.TRANSPARENT);
                db.setDragView(snapshot(params, null), e.getX(), e.getY());
                e.consume();
            });
            setOnDragOver(e -> {
                Path target = dropTargetDir();
                if (target != null && canDropInto(draggedPaths, target)) {
                    e.acceptTransferModes(TransferMode.MOVE);
                    if (!getStyleClass().contains("project-drop-target")) {
                        getStyleClass().add("project-drop-target");
                    }
                }
                e.consume();
            });
            setOnDragExited(e -> getStyleClass().remove("project-drop-target"));
            setOnDragDropped(e -> {
                getStyleClass().remove("project-drop-target");
                Path target = dropTargetDir();
                boolean ok = target != null && !draggedPaths.isEmpty();
                if (ok) {
                    // After the drop event: the move may ask a question, and a modal dialog opened from
                    // inside a drag-and-drop callback can leave the platform's drag session hanging.
                    List<Path> dropped = new ArrayList<>(draggedPaths);
                    Platform.runLater(() -> moveInto(dropped, target));
                }
                e.setDropCompleted(ok);
                e.consume();
            });
            setOnDragDone(e -> {
                draggedPaths = List.of();
                getStyleClass().remove("project-drop-target");
                e.consume();
            });
        }

        /** The folder this cell would drop INTO — the cell's own directory (or the root); {@code null} for a
         *  file cell or the filtered view, so drops only land on folders. */
        private @Nullable Path dropTargetDir() {
            if (filtering) {
                return null;
            }
            Path item = getItem();
            if (item == null) {
                return null;
            }
            boolean isDir = getTreeItem() instanceof PathItem pi ? !pi.isLeaf() : Files.isDirectory(item);
            return isDir ? item : null;
        }

        @Override
        protected void updateItem(Path item, boolean empty) {
            super.updateItem(item, empty);
            getStyleClass().remove("project-drop-target"); // a recycled cell must not keep a stale drop highlight
            if (empty || item == null) {
                setText(null);
                setGraphic(null);
                setAccessibleText(null);
                setContextMenu(null);
                setTooltip(null);
                getStyleClass().removeAll(CELL_CLASSES);
                return;
            }
            // Reuse the lazy tree node's cached leaf flag (avoids a Files.isDirectory stat per cell
            // render); filtered flat rows are plain TreeItems, so fall back to a stat for those.
            boolean isDir = getTreeItem() instanceof PathItem pi ? !pi.isLeaf() : Files.isDirectory(item);
            // An open file with unsaved changes: mark it like a dirty tab ("• " + amber italic).
            boolean dirty = !isDir && isModified != null && isModified.test(item);
            Path absolute = item.toAbsolutePath().normalize();
            boolean open = !isDir && ProjectPanel.this.isOpen.test(absolute);
            boolean active = !isDir && open && activeFile != null && PathKeys.samePath(absolute, activeFile);
            // Mark the cell so the stylesheet can theme the folder vs. file icon color.
            getStyleClass().removeAll(CELL_CLASSES);
            getStyleClass().add(isDir ? "folder-cell" : "file-cell");
            // The file's Git status (null for a clean/dirty file, a folder, or Git off) — drives both the
            // color class and the single-letter label prefix, matching the Commit tool window.
            GitFileStatus fileStatus = null;
            if (dirty) {
                getStyleClass().add("modified-file"); // unsaved-in-editor takes precedence over the Git color
            } else if (active) {
                getStyleClass().add("project-current-open-file");
            } else if (open) {
                getStyleClass().add("project-open-file");
            } else if (!gitStatus.isEmpty() || !gitChangedDirs.isEmpty()) {
                Path norm = item.toAbsolutePath().normalize();
                if (isDir) {
                    if (gitChangedDirs.contains(norm)) {
                        getStyleClass().add("git-status-dir-changed");
                    }
                } else {
                    fileStatus = gitStatus.get(norm);
                    if (fileStatus != null) {
                        getStyleClass().add(fileStatus.cssClass());
                    }
                }
            }
            // In filtered (flat) mode, show each match's path relative to the project root.
            boolean isRoot = item.equals(root);
            String label;
            if (filtering && !isRoot && root != null) {
                label = root.relativize(item).toString();
            } else {
                Path name = item.getFileName();
                label = name == null ? item.toString() : name.toString();
            }
            // Mark a changed file with its status letter (M/A/D/R/U), like the Commit window; an unsaved
            // (dirty) file keeps its "• " marker instead. The color comes from the git-status style class.
            // The letter goes in the graphic beside the glyph rather than into the text, so it can be bold
            // on its own (a Labeled cannot weight part of its string).
            if (dirty) {
                label = "• " + label;
            }
            setText(null);
            setAccessibleText(label);
            setContextMenu(null); // built lazily in setOnContextMenuRequested (see the PathCell constructor)
            setTooltip(null);
            Path fileName = item.getFileName();
            // Box the folder glyph in the same fixed icon column as the (already-boxed) file glyphs, so
            // folder and file rows share one icon width and every label starts at the same x.
            Node glyph = FileIcons.forProjectItem(fileName == null ? label : fileName.toString(), isDir);
            Node base = FileIcons.withStatusLetter(glyph, fileStatus == null ? null : fileStatus.letter());
            HBox graphic = UiZoom.spacing(new HBox(base), 3);
            graphic.setAlignment(Pos.CENTER_LEFT);
            Label name = new Label(label);
            name.getStyleClass().add("project-file-name");
            graphic.getChildren().add(name);
            if (!isDir
                    && !agentPending.isEmpty()
                    && agentPending.contains(item.toAbsolutePath().normalize())) {
                Label agentMarker = new Label("●");
                agentMarker.getStyleClass().add("project-agent-change");
                agentMarker.setMouseTransparent(true);
                setAccessibleText(tr("project.agentChangesA11y", label));
                graphic.getChildren().add(agentMarker);
            }
            if (active || open) {
                Label openMarker = new Label(active ? "◉" : "◌");
                openMarker.getStyleClass().add("project-open-indicator");
                openMarker.setMouseTransparent(true);
                graphic.getChildren().add(openMarker);
            }
            if (markerActions != null) {
                if (markerActions.hasBookmarks(item)) {
                    graphic.getChildren().add(smallMarker(Icons.bookmark(), "project-bookmark-indicator"));
                }
                if (markerActions.personalNotesEnabled() && markerActions.hasPersonalNotes(item)) {
                    graphic.getChildren().add(smallMarker(Icons.notes(), "project-note-indicator"));
                    if (isDir) {
                        String text = markerActions.personalNotesTooltip(item);
                        if (text != null && !text.isBlank()) {
                            Tooltip notes = PersonalNoteTooltip.create(text);
                            notes.setWrapText(true);
                            notes.setMaxWidth(UiZoom.px(420));
                            setTooltip(notes);
                        }
                    }
                }
            }
            setGraphic(graphic);
        }

        private ContextMenu contextMenuFor(TreeItem<Path> treeItem, boolean isDir, boolean isRoot) {
            return ProjectPanel.this.contextMenuFor(treeItem, isDir, isRoot);
        }
    }

    private static Node smallMarker(Node icon, String styleClass) {
        icon.getStyleClass().add(styleClass);
        icon.setScaleX(0.68);
        icon.setScaleY(0.68);
        StackPane box = new StackPane(icon);
        UiZoom.minSize(box, 12, 12);
        UiZoom.prefSize(box, 12, 12);
        UiZoom.maxSize(box, 12, 12);
        box.setMouseTransparent(true);
        return box;
    }

    /** One lazily built file-management menu shared by Tree rows and Canvas map nodes. */
    private ContextMenu contextMenuFor(TreeItem<Path> treeItem, boolean isDir, boolean isRoot) {
        // Read once: the actions below run later and use what was checked here.
        FileActions fileOps = fileActions;
        MarkerActions markerOps = markerActions;
        BiConsumer<Path, Boolean> revealer = onReveal;
        BiConsumer<Path, Boolean> terminalOpener = onOpenTerminal;
        ContextMenu menu = new ContextMenu();
        // Read per right-click (the menu is built for each one), so a Simple-mode toggle applies to the next.
        boolean simple = simpleMode.getAsBoolean();
        if (isDir) {
            menu.getItems().add(newMenu(treeItem, simple));
        }
        // Offered on a folder holding a pom and on a pom.xml row itself — the same submenu the editor's
        // right-click on that file shows. Built per right-click rather than once: a folder gains or loses
        // its pom.xml while the tree is open, and mavenMenuFor owns the whole "is there anything here?"
        // rule (it answers null for a folder with no pom, and for any file that is not a pom.xml).
        Menu maven = simple ? null : mavenMenuFor(treeItem.getValue());
        if (maven != null) {
            menu.getItems().add(maven);
        }
        // Rename is offered on every file/folder EXCEPT the project root — renaming that would move the
        // whole project folder on disk and leave the project pointing at a path that no longer exists.
        if (!isRoot) {
            MenuItem rename =
                    fileRow(ProjectRowCommands.Row.RENAME, "project.menu.rename", Icons.edit(), treeItem, isDir);
            rename.getProperties().put(STAYS_IN_MAP, Boolean.TRUE);
            menu.getItems().add(rename);
        }
        if (canUndoMove()) {
            MenuItem undoMove =
                    fileRow(ProjectRowCommands.Row.UNDO_MOVE, "project.menu.undoMove", Icons.undo(), treeItem, isDir);
            undoMove.getProperties().put(STAYS_IN_MAP, Boolean.TRUE);
            menu.getItems().add(undoMove);
        }
        if (!isDir) {
            MenuItem delete =
                    fileRow(ProjectRowCommands.Row.DELETE, "project.menu.delete", Icons.trash(), treeItem, isDir);
            delete.getStyleClass().add("danger"); // a destructive row reads red, as in every menu
            // Deletes the whole multi-file selection when this row is part of it, else just this file
            // (the confirm dialog shows the count).
            delete.getProperties().put(STAYS_IN_MAP, Boolean.TRUE);
            menu.getItems().add(delete);
            Path target = treeItem.getValue();
            if (fileOps != null && target != null && !encrypted(target)) {
                menu.getItems()
                        .add(fileRow(
                                ProjectRowCommands.Row.ENCRYPT, "project.menu.encrypt", Icons.lock(), treeItem, isDir));
            }
        }
        if (markerOps != null && !simple) {
            menu.getItems().add(new SeparatorMenuItem());
            menu.getItems()
                    .add(fileRow(
                            ProjectRowCommands.Row.BOOKMARK,
                            isDir ? "project.menu.addFolderBookmark" : "project.menu.addBookmark",
                            Icons.bookmark(),
                            treeItem,
                            isDir));
            MenuItem note = fileRow(
                    ProjectRowCommands.Row.NOTE,
                    isDir ? "project.menu.addFolderPersonalNote" : "project.menu.addPersonalNote",
                    Icons.notes(),
                    treeItem,
                    isDir);
            RowReasons.featureOn(note, markerOps.personalNotesEnabled(), "view.toggleNotes");
            menu.getItems().add(note);
        }
        boolean terminalShown = terminalOpener != null && !simple;
        if (revealer != null || terminalShown) {
            menu.getItems().add(new SeparatorMenuItem());
        }
        if (!(treeItem instanceof MapRowItem) && treeItem.getValue() != null) {
            // The tree's row on the Map (Map explore, position 18); the Map's own rows are on it already.
            if (!(revealer != null || terminalShown)) {
                menu.getItems().add(new SeparatorMenuItem());
            }
            menu.getItems()
                    .add(fileRow(
                            ProjectRowCommands.Row.REVEAL_IN_MAP,
                            "project.map.menu.revealInMap",
                            Icons.locateFile(),
                            treeItem,
                            isDir));
        }
        if (revealer != null) {
            MenuItem reveal = fileRow(
                    ProjectRowCommands.Row.REVEAL_IN_FILE_MANAGER,
                    "project.menu.revealInFileManager",
                    Icons.revealInFiles(),
                    treeItem,
                    isDir);
            reveal.getProperties().put(STAYS_IN_MAP, Boolean.TRUE);
            menu.getItems().add(reveal);
        }
        if (terminalShown) {
            menu.getItems()
                    .add(fileRow(
                            ProjectRowCommands.Row.OPEN_TERMINAL,
                            "project.menu.openTerminal",
                            Icons.terminal(),
                            treeItem,
                            isDir));
        }
        // Local History + Git act on a concrete file (not a folder).
        if (fileOps != null && !isDir && !simple) {
            Path file = treeItem.getValue();
            menu.getItems().add(new SeparatorMenuItem());

            MenuItem localHistory = fileRow(
                    ProjectRowCommands.Row.LOCAL_HISTORY,
                    "project.menu.localHistory",
                    Icons.history(),
                    treeItem,
                    isDir);
            menu.getItems().add(localHistory);

            Menu git = new Menu(tr("project.menu.git"));
            git.setGraphic(Icons.git());
            MenuItem stage = fileRow(
                    ProjectRowCommands.Row.GIT_STAGE, "project.menu.git.stage", Icons.stageAll(), treeItem, isDir);
            MenuItem unstage = fileRow(
                    ProjectRowCommands.Row.GIT_UNSTAGE, "project.menu.git.unstage", Icons.remove(), treeItem, isDir);
            MenuItem revert = fileRow(
                    ProjectRowCommands.Row.GIT_REVERT, "project.menu.git.revert", Icons.undo(), treeItem, isDir);
            revert.getStyleClass().add("danger"); // discards the file's changes
            MenuItem ignore = fileRow(
                    ProjectRowCommands.Row.GIT_IGNORE, "project.menu.git.addToGitignore", Icons.git(), treeItem, isDir);
            git.getItems()
                    .addAll(
                            stage,
                            unstage,
                            revert,
                            ignore,
                            new SeparatorMenuItem(),
                            fileRow(
                                    ProjectRowCommands.Row.COMPARE_HEAD,
                                    "project.menu.git.compareHead",
                                    Icons.diff(),
                                    treeItem,
                                    isDir),
                            fileRow(
                                    ProjectRowCommands.Row.COMPARE_BRANCH,
                                    "project.menu.git.compareBranch",
                                    Icons.diff(),
                                    treeItem,
                                    isDir),
                            fileRow(
                                    ProjectRowCommands.Row.COMPARE_TAG,
                                    "project.menu.git.compareTag",
                                    Icons.diff(),
                                    treeItem,
                                    isDir),
                            fileRow(
                                    ProjectRowCommands.Row.COMPARE_REVISION,
                                    "project.menu.git.compareRevision",
                                    Icons.diff(),
                                    treeItem,
                                    isDir),
                            fileRow(
                                    ProjectRowCommands.Row.ANNOTATE,
                                    "project.menu.git.annotate",
                                    Icons.blame(),
                                    treeItem,
                                    isDir),
                            fileRow(
                                    ProjectRowCommands.Row.GIT_HISTORY,
                                    "project.menu.git.fileHistory",
                                    Icons.gitLog(),
                                    treeItem,
                                    isDir));
            menu.getItems().add(git);

            // Disable to match the live feature toggles + the file's actual status.
            menu.setOnShowing(e -> {
                RowReasons.featureOn(localHistory, fileOps.localHistoryEnabled(), "view.toggleLocalHistory");
                GitPathScope scope = fileOps.gitScope(file);
                // Grey out the Git submenu when there's no VCS.
                RowReasons.when(git, scope != GitPathScope.NONE, "row.unavailable.notInRepo");
                RowReasons.when(revert, !nothingToRevert(fileOps, file, false), "row.unavailable.nothingToRevert");
                RowReasons.when(ignore, !notIgnorable(fileOps, file), "row.unavailable.notUntracked");
            });
        }
        // On a folder: Local History plus subtree-wide Git mutation and comparison actions.
        if (fileOps != null && isDir && !simple) {
            Path dir = treeItem.getValue();
            menu.getItems().add(new SeparatorMenuItem());
            // Exploring one folder: search only inside it, and what changed here lately.
            // On the Map: its own text search, limited to the folder, its hits cards on the Map (gap 10).
            MenuItem findInFolder = fileRow(
                    ProjectRowCommands.Row.FIND_IN_FOLDER,
                    "project.menu.findInFolder",
                    Icons.findInFiles(),
                    treeItem,
                    isDir);
            if (treeItem instanceof MapRowItem) {
                findInFolder.getProperties().put(STAYS_IN_MAP, Boolean.TRUE);
            }
            menu.getItems().add(findInFolder);
            MenuItem folderHistory = fileRow(
                    ProjectRowCommands.Row.LOCAL_HISTORY,
                    "project.menu.localHistory",
                    Icons.history(),
                    treeItem,
                    isDir);
            menu.getItems().add(folderHistory);

            Menu git = new Menu(tr("project.menu.git"));
            git.setGraphic(Icons.git());
            MenuItem revert = fileRow(
                    ProjectRowCommands.Row.GIT_REVERT, "project.menu.git.revert", Icons.undo(), treeItem, isDir);
            revert.getStyleClass().add("danger"); // discards the folder's changes
            git.getItems()
                    .addAll(
                            fileRow(
                                    ProjectRowCommands.Row.GIT_STAGE,
                                    "project.menu.git.stage",
                                    Icons.stageAll(),
                                    treeItem,
                                    isDir),
                            revert,
                            new SeparatorMenuItem(),
                            fileRow(
                                    ProjectRowCommands.Row.COMPARE_HEAD,
                                    "project.menu.git.compareHead",
                                    Icons.diff(),
                                    treeItem,
                                    isDir),
                            fileRow(
                                    ProjectRowCommands.Row.COMPARE_BRANCH,
                                    "project.menu.git.compareBranch",
                                    Icons.diff(),
                                    treeItem,
                                    isDir),
                            fileRow(
                                    ProjectRowCommands.Row.COMPARE_TAG,
                                    "project.menu.git.compareTag",
                                    Icons.diff(),
                                    treeItem,
                                    isDir),
                            fileRow(
                                    ProjectRowCommands.Row.COMPARE_REVISION,
                                    "project.menu.git.compareRevision",
                                    Icons.diff(),
                                    treeItem,
                                    isDir),
                            fileRow(
                                    ProjectRowCommands.Row.GIT_HISTORY,
                                    "project.menu.git.folderHistory",
                                    Icons.gitLog(),
                                    treeItem,
                                    isDir));
            menu.getItems().add(git);

            menu.setOnShowing(e -> {
                RowReasons.featureOn(folderHistory, fileOps.localHistoryEnabled(), "view.toggleLocalHistory");
                GitPathScope scope = fileOps.gitScope(dir);
                RowReasons.when(git, scope != GitPathScope.NONE, "row.unavailable.notInRepo");
                RowReasons.when(revert, !nothingToRevert(fileOps, dir, true), "row.unavailable.nothingToRevert");
            });
        }
        return menu;
    }

    /**
     * A row of the file menu: titled {@code textKey}, doing {@code row} to {@code treeItem}, and showing the chord of
     * the command that does the same to the selected row ({@link ProjectRowCommands}), which a right-click selects.
     */
    private MenuItem fileRow(
            ProjectRowCommands.Row row, String textKey, Node icon, TreeItem<Path> treeItem, boolean isDir) {
        MenuItem item = new MenuItem(tr(textKey));
        item.setGraphic(icon);
        item.setOnAction(e -> perform(row, treeItem, isDir));
        return MenuChords.tag(item, row.id());
    }

    /** Whether {@code file}'s name already says it is encrypted, so the menu offers no Encrypt… for it. */
    private static boolean encrypted(Path file) {
        return EncryptedNames.extensionOf(String.valueOf(file.getFileName())) != null;
    }

    /**
     * Whether Revert… has nothing to do on {@code path}: a clean file, or a folder with no change under it, of the
     * active repository. For another repository's path the tree knows no status, so the action itself reports.
     */
    private boolean nothingToRevert(FileActions fileOps, Path path, boolean dir) {
        if (fileOps.gitScope(path) != GitPathScope.ACTIVE) {
            return false;
        }
        Path key = path.toAbsolutePath().normalize();
        return dir ? !gitChangedDirs.contains(key) : gitStatus.get(key) == null;
    }

    /** Whether Add to .gitignore does not fit {@code file}: one of the active repository's that is not untracked. */
    private boolean notIgnorable(FileActions fileOps, Path file) {
        return fileOps.gitScope(file) == GitPathScope.ACTIVE
                && gitStatus.get(file.toAbsolutePath().normalize()) != GitFileStatus.UNTRACKED;
    }

    /** What {@code row} does to {@code treeItem}, from its menu row or from its command. */
    private void perform(ProjectRowCommands.Row row, TreeItem<Path> treeItem, boolean isDir) {
        Path path = treeItem.getValue();
        FileActions fileOps = fileActions;
        MarkerActions markerOps = markerActions;
        switch (row) {
            case NEW_FILE -> pickNewFileType(treeItem);
            case NEW_FOLDER -> newFolder(treeItem);
            case NEW_FROM_TEMPLATE -> {
                if (onNewFromTemplate != null) {
                    onNewFromTemplate.accept(path);
                }
            }
            case NEW_MAVEN_PROJECT -> {
                if (onNewMavenProject != null) {
                    onNewMavenProject.accept(path);
                }
            }
            case NEW_SPRING_BOOT_PROJECT -> {
                if (onNewSpringBootProject != null) {
                    onNewSpringBootProject.accept(path);
                }
            }
            case RENAME -> renameItem(treeItem);
            case UNDO_MOVE -> undoLastMove();
            case DELETE -> deleteSelected(treeItem);
            case ENCRYPT -> {
                if (fileOps != null) {
                    fileOps.encrypt(path);
                }
            }
            case BOOKMARK -> {
                if (markerOps != null) {
                    markerOps.addBookmark(path);
                }
            }
            case NOTE -> {
                if (markerOps != null) {
                    markerOps.addPersonalNote(path);
                }
            }
            case REVEAL_IN_MAP -> showInMap(path);
            case REVEAL_IN_FILE_MANAGER -> {
                if (onReveal != null) {
                    onReveal.accept(path, isDir);
                }
            }
            case OPEN_TERMINAL -> {
                if (onOpenTerminal != null) {
                    onOpenTerminal.accept(path, isDir);
                }
            }
            case FIND_IN_FOLDER -> {
                if (treeItem instanceof MapRowItem) {
                    mapFindText(path);
                } else if (fileOps != null) {
                    fileOps.findInFolder(path);
                }
            }
            default -> {
                if (fileOps != null) {
                    performGit(fileOps, row, path, isDir);
                }
            }
        }
    }

    /** The Local History and Git rows of the file menu. */
    private static void performGit(FileActions fileOps, ProjectRowCommands.Row row, Path path, boolean isDir) {
        switch (row) {
            case LOCAL_HISTORY -> fileOps.showLocalHistory(path);
            case GIT_STAGE -> fileOps.gitStage(path);
            case GIT_UNSTAGE -> fileOps.gitUnstage(path);
            case GIT_REVERT -> fileOps.gitRevert(path);
            case GIT_IGNORE -> fileOps.gitAddToGitignore(path);
            case COMPARE_HEAD -> fileOps.gitCompareWithHead(path);
            case COMPARE_BRANCH -> fileOps.gitCompareWithBranch(path);
            case COMPARE_TAG -> fileOps.gitCompareWithTag(path);
            case COMPARE_REVISION -> fileOps.gitCompareWithRevision(path);
            case ANNOTATE -> fileOps.gitAnnotate(path);
            case GIT_HISTORY -> {
                if (isDir) {
                    fileOps.gitShowFolderHistory(path);
                } else {
                    fileOps.gitShowFileHistory(path);
                }
            }
            default -> {}
        }
    }

    /**
     * New File in Selected Folder…: the picker of file types the folder menu's "New ▸" lists (in Simple mode only
     * the plain file, which it then creates without asking which type), creating the file in {@code dirItem}.
     */
    private void pickNewFileType(TreeItem<Path> dirItem) {
        BiConsumer<Path, NewFileType> newFile = onNewFile;
        if (newFile == null) {
            return;
        }
        if (simpleMode.getAsBoolean() || newFileTypePicker == null) {
            newFileOfType(dirItem, NewFileCatalog.PLAIN, newFile);
            return;
        }
        newFileTypePicker.accept(type -> newFileOfType(dirItem, type, newFile));
    }

    /**
     * Shows the picker of file types and hands the chosen one on; set by the window, which owns the overlay a
     * picker opens in.
     */
    private @Nullable Consumer<Consumer<NewFileType>> newFileTypePicker;

    void setNewFileTypePicker(Consumer<Consumer<NewFileType>> picker) {
        this.newFileTypePicker = picker;
    }

    /** A file row the menu's commands act on: the item, and whether it is a folder or the project's root. */
    record RowTarget(TreeItem<Path> item, boolean dir, boolean root) {}

    /**
     * The row the file menu's commands act on ({@link ProjectRowCommands}): the Project Map's selected row while
     * the keyboard is on the Map's rows, else, while the Map window does not have the keyboard, the Project tree's
     * selected row; null when there is none.
     */
    @Nullable
    RowTarget commandTarget() {
        if (mapFocused()) {
            ProjectMapModel.Entry entry = mapView().focusedRow();
            return entry == null
                    ? null
                    : new RowTarget(
                            new MapRowItem(entry.path()),
                            entry.directory(),
                            entry.path().equals(mapRoot));
        }
        TreeItem<Path> item = tree.getSelectionModel().getSelectedItem();
        Path path = item == null ? null : item.getValue();
        if (item == null || path == null) {
            return null;
        }
        boolean isDir = item instanceof PathItem pi ? !pi.isLeaf() : Files.isDirectory(path);
        return new RowTarget(item, isDir, path.equals(root));
    }

    /**
     * Runs {@code row} on the {@linkplain #commandTarget selected row}, as its menu row would; answers what to say on
     * the status line instead when there is no row, or when the menu would not offer that row for it (or would
     * gray it out), and null when it ran.
     */
    @Nullable
    String runRowCommand(ProjectRowCommands.Row row) {
        if (row == ProjectRowCommands.Row.UNDO_MOVE) { // takes back the last move, whatever is selected
            if (!canUndoMove()) {
                return tr("status.project.noMoveToUndo");
            }
            undoLastMove();
            return null;
        }
        RowTarget target = commandTarget();
        if (target == null) {
            return tr("status.project.selectRow");
        }
        String refusal = refusal(row, target);
        if (refusal != null) {
            return refusal;
        }
        if (target.item() instanceof MapRowItem && !row.staysInMap()) {
            raiseEditorWindow(); // as the Map's copy of the row does: the work shows in the editor window
        }
        perform(row, target.item(), target.dir());
        return null;
    }

    /** Why the menu would not offer {@code row} for {@code target}, or gray it out; null when it would run it. */
    private @Nullable String refusal(ProjectRowCommands.Row row, RowTarget target) {
        String title = DebugPanelText.bareTitle(tr("command." + row.id()));
        String unavailable = tr("status.project.rowUnavailable", title);
        Path path = target.item().getValue();
        boolean simple = simpleMode.getAsBoolean();
        FileActions fileOps = fileActions;
        MarkerActions markerOps = markerActions;
        if (row.folderOnly() && !target.dir()) {
            return tr("status.project.rowIsFile", title);
        }
        if (row.fileOnly() && target.dir()) {
            return tr("status.project.rowIsFolder", title);
        }
        return switch (row) {
            case NEW_FILE -> onNewFile == null ? unavailable : null;
            case NEW_FROM_TEMPLATE -> simple || onNewFromTemplate == null ? unavailable : null;
            case NEW_MAVEN_PROJECT -> simple || onNewMavenProject == null ? unavailable : null;
            case NEW_SPRING_BOOT_PROJECT -> simple || onNewSpringBootProject == null ? unavailable : null;
            case RENAME -> target.root() ? tr("status.project.rootCannotBeRenamed") : null;
            case ENCRYPT -> fileOps == null || encrypted(path) ? unavailable : null;
            case BOOKMARK -> markerOps == null || simple ? unavailable : null;
            case NOTE ->
                markerOps == null || simple
                        ? unavailable
                        : !markerOps.personalNotesEnabled() ? featureOff(title, "view.toggleNotes") : null;
            case REVEAL_IN_MAP -> target.item() instanceof MapRowItem ? unavailable : null;
            case REVEAL_IN_FILE_MANAGER -> onReveal == null ? unavailable : null;
            case OPEN_TERMINAL -> onOpenTerminal == null || simple ? unavailable : null;
            case FIND_IN_FOLDER -> fileOps == null || simple ? unavailable : null;
            case LOCAL_HISTORY ->
                fileOps == null || simple
                        ? unavailable
                        : !fileOps.localHistoryEnabled() ? featureOff(title, "view.toggleLocalHistory") : null;
            case NEW_FOLDER, UNDO_MOVE, DELETE -> null;
            default -> gitRefusal(fileOps, row, path, target.dir(), simple, unavailable);
        };
    }

    /** {@link #refusal} for the Git rows: no Git here, or a status that grays the row out. */
    private @Nullable String gitRefusal(
            @Nullable FileActions fileOps,
            ProjectRowCommands.Row row,
            Path path,
            boolean dir,
            boolean simple,
            String unavailable) {
        if (fileOps == null || simple) {
            return unavailable;
        }
        String title = DebugPanelText.bareTitle(tr("command." + row.id()));
        if (fileOps.gitScope(path) == GitPathScope.NONE) {
            return tr("status.commandUnavailable", title, tr("row.unavailable.notInRepo")); // as the Git submenu says
        }
        if (row == ProjectRowCommands.Row.GIT_REVERT && nothingToRevert(fileOps, path, dir)) {
            return tr("status.commandUnavailable", title, tr("row.unavailable.nothingToRevert"));
        }
        if (row == ProjectRowCommands.Row.GIT_IGNORE && notIgnorable(fileOps, path)) {
            return tr("status.commandUnavailable", title, tr("row.unavailable.notUntracked"));
        }
        return null;
    }

    /** What the status line says for row {@code title} while its feature is off: what its grayed row says. */
    private static String featureOff(String title, String toggleId) {
        return tr("status.commandUnavailable", title, tr("palette.disabled.featureOff", tr("command." + toggleId)));
    }
}
