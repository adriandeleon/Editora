package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import javafx.geometry.Orientation;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;

import com.editora.command.KeymapManager;
import com.editora.command.TextInputKeymap;
import com.editora.config.Project;
import com.editora.config.ProjectManager;
import com.editora.config.RecentFiles;
import com.editora.editor.EditorBuffer;
import com.editora.editor.TabContent;
import com.editora.editor.UiZoom;
import com.editora.editor.fold.FoldTree;
import com.editora.editor.fold.NarrowLines;
import com.editora.editor.markdown.PreviewMenu;
import com.editora.editor.undo.UndoHistory;
import com.editora.fold.FoldRegions;
import com.editora.io.PathKeys;
import com.editora.perf.Looked;
import com.editora.perf.OffFx;
import com.editora.search.RelatedFiles;
import com.editora.snippet.Snippet;
import com.editora.snippet.SnippetManager;
import com.editora.snippet.SnippetPreview;
import com.editora.snippet.SurroundSnippets;
import com.editora.template.NewFileContent;
import org.fxmisc.richtext.CodeArea;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/** Owns navigation pickers, history and folding actions. */
final class NavigationCoordinator {
    interface Host {
        WindowSessionCoordinator sessions();

        WindowChromeCoordinator chrome();

        FileWorkflowCoordinator fileWorkflows();

        EditorArea editorArea();

        Stage stage();

        KeymapManager keymap();

        OverlayHost overlayHost();

        SnippetManager snippets();

        ProjectManager projects();

        /** This window's project, or null (none, or Projects switched off). */
        @Nullable
        Project windowProject();

        ToolWindowManager toolWindows();

        StructurePanel structurePanel();

        RecentFiles recentFiles();

        boolean projectsEnabled();

        void navigateToLine(int line);

        void activateAndFocusTab(Tab tab);

        List<Tab> openTabsForSwitcher();

        String homeCollapsed(String full);

        EditingCoordinator editing();

        GitCoordinator git();

        IndexCoordinator indexCoordinator();

        LspCoordinator lspCoordinator();

        void openAndGoto(@Nullable Path file, int line0, int col0);

        Map<String, String> invertBindings();

        void splitEditorGroup(Orientation orientation);

        void setStatus(String message);

        @Nullable
        EditorBuffer activeBuffer();

        List<UndoHistory.Checkpoint> undoHistoryCheckpoints();

        void restoreUndoCheckpoint(UndoHistory.Checkpoint c);

        @Nullable
        CodeArea activeArea();

        Tab addBuffer(EditorBuffer buffer);

        Tab addBuffer(EditorBuffer buffer, boolean select);

        Tab addBuffer(EditorBuffer buffer, boolean select, boolean resolvePathSettings);

        void openRecent(Path file);

        void openPathPreview(@Nullable Path file);

        @Nullable
        EditorBuffer bufferOf(Tab tab);

        @Nullable
        Tab tabForPath(@Nullable Path file);

        void persistFolds(EditorBuffer buffer);
    }

    QuickOpen<Snippet> snippetPalette;
    private final Host host;

    NavigationCoordinator(Host host) {
        this.host = host;
    }

    /** Back/forward jump list of visited editor locations. */
    final NavigationHistory navHistory = new NavigationHistory();

    /** True while a back/forward jump is executing — suppresses re-recording the jump into history. */
    boolean navigating;

    /** True while {@code openAndGoto} drives {@code gotoInFile} — so only the outer call records the jump. */
    boolean suppressNavRecord;

    QuickOpen<Path> recentPalette;

    QuickOpen<StructurePanel.Outline> structurePalette;

    QuickOpen<Tab> openFilesPalette;

    QuickOpen<ToolWindow> toolWindowPalette;

    QuickOpen<ToolWindow> splitToolWindowPalette;

    QuickOpen<UndoHistory.Checkpoint> undoHistoryPalette;

    QuickOpen<NavigationHistory.Location> recentLocationsPalette;

    QuickOpen<Path> relatedPalette;

    FileFinder fileFinder;

    @Nullable
    FileFinder folderFinder;

    /** Builds the keyboard "Jump to…" pickers (recent files, structure) — command-palette-style popups. */
    @Initializer
    void setupJumpPickers() {
        recentPalette = new QuickOpen<>(
                tr("nav.recentFiles.title"),
                tr("nav.recentFiles.prompt"),
                () -> List.copyOf(host.recentFiles().getList()),
                p -> p.getFileName() == null ? p.toString() : p.getFileName().toString(),
                p -> p.getParent() == null ? "" : p.getParent().toString(),
                host::openRecent);
        recentPalette.setPlaceholder(tr("menu.noRecentFiles"));
        recentPalette.setItemIcon(p -> FileIcons.forFileName(
                p.getFileName() == null ? p.toString() : p.getFileName().toString()));
        structurePalette = new QuickOpen<>(
                tr("nav.structure.title"),
                tr("nav.structure.prompt"),
                () -> {
                    StructurePanel panel = host.structurePanel();
                    // With the Structure window closed the server outline is fetched on demand: show what
                    // there is now and take the server's when it arrives.
                    panel.setOnHiddenOutlineChanged(() -> {
                        if (structurePalette != null) {
                            structurePalette.reload();
                        }
                    });
                    return panel.outline();
                },
                StructurePanel.Outline::label,
                o -> Objects.requireNonNullElse(o.kind(), ""),
                entry -> host.navigateToLine(entry.line()));
        openFilesPalette = new QuickOpen<>(
                tr("nav.openFiles.title"),
                tr("nav.openFiles.prompt"),
                host::openTabsForSwitcher,
                tab -> (isTabDirty(tab) ? "• " : "") + bufferTitle(tab), // dirty marker, like the tab
                tab -> bufferParentDir(tab),
                tab -> bufferTitle(tab), // search by the plain name (no "• " prefix)
                host::activateAndFocusTab);
        openFilesPalette.setItemStyleClass(
                tab -> isTabDirty(tab) ? "dirty-name" : null); // amber/italic, like a dirty tab
        openFilesPalette.setItemIcon(tab -> FileIcons.forFileName(bufferTitle(tab))); // file-type glyph
        openFilesPalette.setFixedListHeight(FileFinder.LIST_HEIGHT); // same card size as C-x C-f
        toolWindowPalette = new QuickOpen<>(
                tr("nav.toolWindows.title"),
                tr("toolwindow.splitPrompt"),
                () -> host.toolWindows().getRegisteredToolWindows().stream()
                        .filter(tw -> host.git().isEnabled() || !"tool.commit".equals(tw.getCommandId()))
                        .filter(tw -> host.projectsEnabled() || !"tool.project".equals(tw.getCommandId()))
                        .collect(Collectors.toCollection(ArrayList::new)),
                ToolWindow::getTitle,
                tw -> host.invertBindings().getOrDefault(tw.getCommandId(), ""),
                host.toolWindows()::open);
        splitToolWindowPalette = new QuickOpen<>(
                tr("toolwindow.openInSplit"),
                tr("toolwindow.splitPrompt"),
                () -> host.toolWindows().getRegisteredToolWindows().stream()
                        .filter(host.toolWindows()::canSplitWith)
                        .collect(Collectors.toCollection(ArrayList::new)),
                ToolWindow::getTitle,
                tw -> host.invertBindings().getOrDefault(tw.getCommandId(), ""),
                host.toolWindows()::openInSplit);
        undoHistoryPalette = new QuickOpen<>(
                tr("toolwindow.undoHistory"),
                tr("undoHistory.popupPrompt"),
                host::undoHistoryCheckpoints,
                c -> c.linePreview().isEmpty() ? tr("undoHistory.blankLine") : c.linePreview(),
                NavigationCoordinator::undoCheckpointTime, // detail column = the capture time
                host::restoreUndoCheckpoint);
        recentLocationsPalette = new QuickOpen<>(
                tr("nav.recentLocations.title"),
                tr("nav.recentLocations.prompt"),
                () -> new ArrayList<>(navHistory.recent()),
                loc -> loc.snippet().isEmpty() ? tr("nav.recentLocations.blankLine") : loc.snippet(),
                NavigationCoordinator::locationLabel, // detail column = file:line
                // Matching the snippet alone would make "the file I was in" unfindable, and matching the
                // label alone would make "the line about X" unfindable; the row shows both, so both match.
                loc -> loc.snippet() + " " + locationLabel(loc),
                loc -> host.openAndGoto(loc.path(), loc.line(), loc.column()));
        recentLocationsPalette.setPreview(this::previewLocation, this::restorePreviewOrigin);
        relatedPalette = new QuickOpen<>(
                tr("related.title"),
                tr("related.prompt"),
                () -> new ArrayList<>(relatedCandidates),
                path -> path.getFileName().toString(),
                path -> host.homeCollapsed(path.toString()),
                host.fileWorkflows()::openPath);
        relatedPalette.setOverlayHost(host.overlayHost());
        snippetPalette = new QuickOpen<>(
                tr("nav.snippets.title"),
                tr("nav.snippets.prompt"),
                () -> {
                    EditorBuffer b = host.activeBuffer();
                    var all = host.snippets().forLanguage(b == null ? "global" : b.snippetLanguage(b.getLanguage()));
                    if (b == null) {
                        return new ArrayList<>(all);
                    }
                    var area = b.getFocusedArea(); // over a selection only what wraps it (AN4)
                    var sel = area.getSelection();
                    return new ArrayList<>(
                            SurroundSnippets.forSelection(all, area.getText(), sel.getStart(), sel.getEnd()));
                },
                SnippetPreview::label,
                SnippetPreview::detail,
                s -> s.prefix() + " " + s.name() + " " + s.description(),
                s -> {
                    EditorBuffer b = host.activeBuffer();
                    if (b != null) {
                        b.insertSnippet(s);
                    }
                });
        fileFinder = new FileFinder(this::finderStartDir, this::findFileChosen);
    }

    /** Shows the snippet picker under {@code title}; {@code onCancelled} runs when it closes with no choice. */
    void showSnippetPalette(String title, Runnable onCancelled, Window owner) {
        snippetPalette.setTitle(title);
        snippetPalette.setOnCancelled(onCancelled);
        snippetPalette.show(owner);
    }

    /** Start directory for the keyboard file finder: the active file's folder, else this window's project, else home. */
    @Nullable
    Path finderStartDir() {
        EditorBuffer buffer = host.activeBuffer();
        Path path = buffer == null ? null : buffer.getPath();
        if (path != null && path.getParent() != null) {
            return path.getParent();
        }
        Project project = host.windowProject(); // not the ProjectManager's active one: the window opened last
        if (project != null) {
            return project.rootPath();
        }
        return Path.of(System.getProperty("user.home", "."));
    }

    /** Opens an existing file, or creates a new buffer for a not-yet-existing path (written on save). */
    void findFileChosen(Path target) {
        if (RemoteReadFailure.connectionClosed(target)) { // closed: openPath says so
            host.fileWorkflows().openPath(target);
            return;
        }
        // there already? looked at off the FX thread (PERF-01, Pauta 6.2.0); on a host it is a round trip
        OffFx.then("find-file-look", () -> Files.isRegularFile(target), there -> {
            if (there.or(false)) {
                host.fileWorkflows().openPath(target);
            } else {
                newFileChosen(target);
            }
        });
    }

    private void newFileChosen(Path target) {
        Tab existing = host.tabForPath(target);
        if (existing != null) {
            TabFocus.select(host.editorArea(), existing); // an image or PDF too
            return;
        }
        EditorBuffer buffer = new EditorBuffer();
        buffer.setPath(target);
        host.addBuffer(buffer);
        host.setStatus(tr("status.newFile", target.getFileName()));
    }

    String bufferTitle(Tab tab) {
        EditorBuffer b = host.bufferOf(tab);
        if (b != null) {
            return b.getTitle();
        }
        // Non-buffer tabs (the Welcome tab) carry their title in the TabContent (the tab text is empty
        // because the title lives in a draggable graphic header).
        return tab != null && tab.getUserData() instanceof TabContent tc ? tc.title() : "";
    }

    String bufferParentDir(Tab tab) {
        EditorBuffer b = host.bufferOf(tab);
        RestorePlaceholder placeholder = b == null ? RestorePlaceholder.of(tab) : null;
        Path p = b != null ? b.getPath() : placeholder == null ? null : placeholder.path();
        return p == null || p.getParent() == null ? "" : p.getParent().toString();
    }

    /** Whether {@code tab}'s buffer has unsaved changes (used to mark dirty files in the pickers). */
    boolean isTabDirty(Tab tab) {
        EditorBuffer b = host.bufferOf(tab);
        return b != null && b.isDirty();
    }

    /** The active file-backed buffer's current caret location (0-based), or {@code null} when none. */
    NavigationHistory.@Nullable Location captureCurrent() {
        EditorBuffer b = host.activeBuffer();
        if (b == null || b.getPath() == null) {
            return null;
        }
        CodeArea a = b.getArea();
        return a == null
                ? null
                : new NavigationHistory.Location(
                        b.getPath(), documentLine(b, a.getCurrentParagraph()), a.getCaretColumn());
    }

    /**
     * The 0-based <b>document</b> line for a line of {@code buffer}'s text area. They differ only while the
     * buffer is narrowed: the area then holds just the region, so its line numbers are region-relative.
     * Everything that names a place in the file — the jump history, a search hit, a Problems entry — is in
     * document lines, and crosses into area lines through {@link #areaLine} at the moment of the jump.
     */
    int documentLine(EditorBuffer buffer, int areaLine) {
        return buffer.isNarrowed()
                ? areaLine + NarrowLines.firstLine(buffer.getContent(), buffer.narrowStart())
                : areaLine;
    }

    /**
     * The text-area line to move to for 0-based {@code documentLine} of {@code buffer}. A narrowed buffer is
     * rebased by its region's first line; when the target lies outside the region the buffer is <b>widened
     * first</b> (what Emacs does for a jump from outside, {@code widen-automatically}) — the alternative was
     * landing on whatever region line happened to carry that number, or silently not moving at all.
     */
    int areaLine(@Nullable EditorBuffer buffer, int documentLine) {
        if (buffer == null || !buffer.isNarrowed()) {
            return documentLine;
        }
        int first = NarrowLines.firstLine(buffer.getContent(), buffer.narrowStart());
        int local =
                NarrowLines.toRegionLine(first, buffer.getArea().getParagraphs().size(), documentLine);
        if (local >= 0) {
            return local;
        }
        buffer.widen(); // the narrow-changed hook reconciles the status chip, title, LSP and git
        host.setStatus(tr("status.narrow.widened"));
        return documentLine;
    }

    /** Records a jump to the start of {@code areaLine} of {@code buffer} (a file-backed buffer's area line). */
    void recordJumpToLine(NavigationHistory.@Nullable Location origin, EditorBuffer buffer, int areaLine) {
        recordJump(origin, new NavigationHistory.Location(buffer.getPath(), documentLine(buffer, areaLine), 0));
    }

    /** Records a jump into the back/forward history: the {@code origin} we left, then the {@code dest}. */
    void recordJump(NavigationHistory.@Nullable Location origin, NavigationHistory.Location dest) {
        if (dest == null) {
            return;
        }
        if (origin != null) {
            navHistory.record(withSnippet(origin));
        }
        navHistory.record(withSnippet(dest));
    }

    /** Cap on a recorded line's text, so one minified line can't sit in the history at full length. */
    static final int MAX_LOCATION_SNIPPET = 120;

    /**
     * Attaches the location's line text, so a recent-locations list can show what is there rather than
     * only where it is. Both call sites record after the target buffer is on screen, so the line is
     * readable; a location whose file is not open keeps an empty snippet rather than putting a disk read
     * on the navigation path.
     */
    NavigationHistory.Location withSnippet(NavigationHistory.Location loc) {
        if (loc == null || !loc.snippet().isEmpty()) {
            return loc;
        }
        return new NavigationHistory.Location(loc.path(), loc.line(), loc.column(), lineTextAt(loc.path(), loc.line()));
    }

    /** The trimmed, length-capped text of {@code line} in an open buffer for {@code path}; "" if not open. */
    String lineTextAt(@Nullable Path path, int line) {
        Tab tab = host.tabForPath(path);
        EditorBuffer buffer = tab == null ? null : host.bufferOf(tab);
        CodeArea area = buffer == null ? null : buffer.getArea();
        if (buffer != null
                && area != null
                && buffer.isNarrowed()) { // a recorded line is a document line; the area is the region
            line -= documentLine(buffer, 0);
        }
        if (area == null || line < 0 || line >= area.getParagraphs().size()) {
            return "";
        }
        String text = area.getParagraph(line).getText().strip();
        return text.length() <= MAX_LOCATION_SNIPPET ? text : text.substring(0, MAX_LOCATION_SNIPPET) + "…";
    }

    /**
     * The second half of {@code openAndGoto}, a pulse after its {@code openPath}: moves the caret once the
     * file's text has landed and records the jump exactly once, from the {@code origin} captured before the
     * open. Whether to record is decided here, before the wait — a back/forward jump must stay unrecorded
     * even though {@link #navigating} is released now (a load that fails never runs the continuation, and
     * must not leave every later jump unrecorded).
     */
    void landJump(NavigationHistory.@Nullable Location origin, @Nullable Path file, int line0, int col0) {
        boolean record = !navigating;
        navigating = false;
        host.fileWorkflows().whenLoaded(file, () -> {
            suppressNavRecord = true; // this outer call owns the recording, not the nested gotoInFile
            try {
                host.sessions().gotoInFile(file, line0 + 1, col0 + 1);
            } finally {
                suppressNavRecord = false;
            }
            if (record) {
                recordJump(origin, new NavigationHistory.Location(file, line0, col0));
            }
        });
    }

    /** {@code nav.back}: return to the previous location in the jump list. */
    void navBack() {
        NavigationHistory.Location loc = navHistory.back();
        if (loc == null) {
            host.setStatus(tr("status.nav.noBack"));
            return;
        }
        navigating = true;
        host.openAndGoto(loc.path(), loc.line(), loc.column()); // landJump clears `navigating`
    }

    /** {@code nav.forward}: go to the next location in the jump list (after going back). */
    void navForward() {
        NavigationHistory.Location loc = navHistory.forward();
        if (loc == null) {
            host.setStatus(tr("status.nav.noForward"));
            return;
        }
        navigating = true;
        host.openAndGoto(loc.path(), loc.line(), loc.column());
    }

    /**
     * {@code nav.recentLocations}: a picker over the places visited in this session, newest first.
     *
     * <p>The counterpart to Recent Files, and a different question: recent files answers "which file",
     * this answers "where in it" — which is what you actually lost when a jump took you elsewhere. It
     * reads the same trail Back walks, so the two can never disagree about where you have been.
     */
    void showRecentLocations() {
        if (navHistory.recent().isEmpty()) {
            host.setStatus(tr("status.nav.noRecentLocations"));
            return;
        }
        previewOrigin = captureCurrent();
        if (recentLocationsPalette != null) {
            recentLocationsPalette.show(host.stage());
        }
    }

    /** Where the editor was when a previewing picker opened, so cancelling can put it back. */
    NavigationHistory.@Nullable Location previewOrigin;

    /**
     * Shows a highlighted location in the editor without committing to it: no focus change, and nothing
     * recorded in the jump list, so browsing the picker cannot itself become history.
     *
     * <p>A location whose file is not open is opened into the <em>preview slot</em>, so arrowing down a
     * list of twenty locations leaves one tab rather than twenty. Before preview tabs existed this case
     * was skipped entirely, which made the feature useless for exactly the locations you had navigated
     * away from.
     */
    void previewLocation(NavigationHistory.@Nullable Location loc) {
        previewWanted = loc;
        if (loc == null) {
            return;
        }
        if (host.tabForPath(loc.path()) == null) {
            // deleted or unreadable since it was visited? answered from what was looked at off the FX thread
            // (PERF-01, Pauta 6.2.0); a place never looked at is looked at behind, and shown when it lands
            Path place = loc.path();
            if (place == null) {
                return;
            }
            if (!READABLE.knows(place)) {
                OffFx.then("recent-locations-look", () -> READABLE.get(place), looked -> {
                    if (Boolean.TRUE.equals(looked.value()) && loc.equals(previewWanted)) {
                        previewLocation(loc);
                    }
                });
                previewWanted = loc;
                return;
            }
            if (!Boolean.TRUE.equals(READABLE.get(place))) {
                return;
            }
            suppressNavRecord = true;
            try {
                host.openPathPreview(loc.path());
            } finally {
                suppressNavRecord = false;
            }
            if (host.tabForPath(loc.path()) == null) {
                return;
            }
        }
        suppressNavRecord = true;
        try {
            host.sessions().gotoInFile(loc.path(), loc.line() + 1, loc.column() + 1, false);
        } finally {
            suppressNavRecord = false;
        }
    }

    /** Puts the editor back where it was before previewing — the picker was dismissed, not used. */
    void restorePreviewOrigin() {
        NavigationHistory.Location origin = previewOrigin;
        previewOrigin = null;
        previewLocation(origin);
    }

    /**
     * {@code search.everywhere}: one picker over commands, project files and symbols.
     *
     * <p>Seeded from a single-line selection, like the find bar and Find in Files — if you have selected
     * the thing you are looking for, retyping it is busywork.
     */
    void showSearchEverywhere() {
        if (host.chrome().searchEverywherePopup == null) {
            return; // overlay host not installed yet (very early in init)
        }
        host.chrome().searchEverywherePopup.show(host.editing().singleLineSelection());
    }

    /**
     * {@code nav.gotoFile}: find a project file by name wherever it sits — Search Everywhere scoped to files.
     * What IntelliJ's Ctrl+Shift+N and VS Code's and Sublime's Ctrl+P are bound to: those used to run {@code
     * file.find}, a path prompt relative to the project root, where a bare class name found nothing and Enter made
     * a new empty buffer of that name. A window with no project (or no index) has no files to search, so there it
     * is that prompt, {@code findFile}.
     */
    void gotoFile(Runnable findFile) {
        if (host.chrome().searchEverywherePopup == null) {
            return; // overlay host not installed yet (very early in init)
        }
        if (host.windowProject() == null || !host.indexCoordinator().isEnabled()) {
            findFile.run();
            return;
        }
        host.chrome().searchEverywherePopup.showFiles();
    }

    /**
     * {@code nav.relatedFile}: jump between a file and its counterpart — a test and its subject, a header
     * and its implementation, a component and its stylesheet.
     *
     * <p>The candidate names come from the pure {@link com.editora.search.RelatedFiles}; this half decides
     * which of them exist. A counterpart rarely sits beside its partner (a test lives under
     * {@code src/test}, a header under {@code include}), so the sibling directory is only the first place
     * looked — the project index knows every file, and matching on name there finds the rest for free.
     *
     * <p>One match opens; several offer a picker, since {@code Foo.css} and {@code Foo.scss} can both
     * exist and only the user knows which was meant.
     *
     * <p>An HTML page also offers the stylesheets and scripts it loads, first, and a stylesheet or script the
     * project's pages that load it ({@link HtmlRelated}): names alone never reach the usual
     * {@code css/} and {@code js/} folders.
     */
    void gotoRelatedFile() {
        EditorBuffer b = host.activeBuffer();
        Path current = b == null ? null : b.getPath();
        if (current == null) {
            host.setStatus(tr("status.related.noFile"));
            return;
        }
        List<String> names = RelatedFiles.candidates(current.getFileName().toString());
        if (names.isEmpty() && !HtmlRelated.isPage(current) && !HtmlRelated.isAsset(current)) {
            host.setStatus(tr("status.related.none", current.getFileName()));
            return;
        }
        String text = b == null ? "" : b.text();
        host.indexCoordinator()
                .ensureBuilt(() -> HtmlRelated.assetsOfLater( // scanned and stat-ed off the FX thread (PERF-01)
                        text,
                        current,
                        host.indexCoordinator().indexedRoot(),
                        assets -> openRelated(current, names, assets)));
    }

    void openRelated(Path current, List<String> names) {
        openRelated(current, names, List.of());
    }

    /** Whether a visited place is readable: looked at off the FX thread, answered from memory as rows move. */
    private static final Looked<Path, Boolean> READABLE =
            new Looked<>("NavigationCoordinator.readable", Files::isReadable);

    /** The Recent Locations row last highlighted: a look that lands for another one shows nothing. */
    private NavigationHistory.@Nullable Location previewWanted;

    /** As {@link #openRelated(Path, List)}, with {@code linked} — a page's own stylesheets and scripts — first. */
    void openRelated(Path current, List<String> names, List<Path> linked) {
        Path dir = current.getParent();
        // Beside the file first: when a counterpart IS a sibling that is nearly always the right one, and it costs a
        // single exists(); then the project index by name, searched on the index as it is now. Both off the FX thread
        // (PERF-01, Pauta 6.2.0).
        IndexCoordinator.Corpus corpus = host.indexCoordinator().corpus();
        boolean asset = HtmlRelated.isAsset(current);
        OffFx.then(
                "related-look",
                () -> {
                    List<Path> found = new ArrayList<>(linked);
                    for (String name : names) {
                        Path sibling = dir == null ? null : dir.resolve(name);
                        if (sibling != null
                                && Files.isRegularFile(sibling)
                                && !sibling.equals(current)
                                && !found.contains(sibling)) {
                            found.add(sibling);
                        }
                        for (IndexCoordinator.FileHit hit : corpus.searchFiles(name, 20)) {
                            if (hit.file().getFileName().toString().equals(name)
                                    && !hit.file().equals(current)
                                    && !found.contains(hit.file())) {
                                found.add(hit.file());
                            }
                        }
                    }
                    List<Path> pages =
                            asset ? corpus.filesMatching(HtmlRelated::isPage, HtmlRelated.MAX_PAGES) : List.of();
                    return new Related(found, pages);
                },
                looked -> openRelated(current, looked.or(new Related(new ArrayList<>(linked), List.of())), corpus));
    }

    /** What Related File found: the counterparts by name, and the pages that may link a stylesheet or script. */
    private record Related(List<Path> found, List<Path> pages) {}

    private void openRelated(Path current, Related related, IndexCoordinator.Corpus corpus) {
        List<Path> found = related.found();
        List<Path> pages = related.pages();
        if (pages.isEmpty()) {
            showRelated(current, found);
            return;
        }
        HtmlRelated.pagesLinking(current, pages, corpus.indexedRoot(), linking -> {
            List<Path> all = new ArrayList<>(linking); // the pages that load this stylesheet or script lead
            for (Path p : found) {
                if (!all.contains(p)) {
                    all.add(p);
                }
            }
            showRelated(current, all);
        });
    }

    /** Opens the one counterpart found, offers a picker over several, or says there is none. */
    private void showRelated(Path current, List<Path> found) {
        if (found.isEmpty()) {
            Path test = RelatedFiles.testFor(current);
            if (test == null) {
                host.setStatus(tr("status.related.none", current.getFileName()));
                return;
            }
            // there already? looked at off the FX thread (PERF-01, Pauta 6.2.0)
            OffFx.then("related-look", () -> Files.exists(test), there -> {
                if (!there.or(true) && createTestConfirmer.test(test)) {
                    createTest(test);
                } else {
                    host.setStatus(tr("status.related.none", current.getFileName()));
                }
            });
            return;
        }
        if (found.size() == 1) {
            host.fileWorkflows().openPath(found.get(0));
            return;
        }
        relatedCandidates = found;
        if (relatedPalette != null) {
            relatedPalette.show(host.stage());
        }
    }

    List<Path> relatedCandidates = List.of();

    /** Asks whether to create the missing test {@code test}; a field so a test can answer. */
    Predicate<Path> createTestConfirmer = this::confirmCreateTest;

    private boolean confirmCreateTest(Path test) {
        ButtonType create = new ButtonType(tr("dialog.related.createTest.create"), ButtonBar.ButtonData.OK_DONE);
        Alert ask = Dialogs.styled(new Alert(
                Alert.AlertType.CONFIRMATION,
                tr("dialog.related.createTest.body", host.homeCollapsed(test.toString())),
                create,
                ButtonType.CANCEL));
        ask.initOwner(host.stage());
        ask.setTitle(tr("dialog.related.createTest.title"));
        ask.setHeaderText(null);
        return Dialogs.showAndWait(ask).orElse(ButtonType.CANCEL) == create;
    }

    /**
     * Creates the JUnit 5 test a class has none of, where Maven and Gradle look for it, and opens it — IntelliJ's
     * Navigate ▸ Test ▸ Create New Test.
     */
    private void createTest(Path test) {
        String name = test.getFileName().toString();
        String className = name.substring(0, name.length() - ".java".length());
        Path dir = test.getParent();
        if (dir == null) {
            return; // testFor always answers a path inside a src/test/java
        }
        // written off the FX thread (PERF-01, Pauta 6.2.0)
        OffFx.run(
                "create-test",
                () -> {
                    Files.createDirectories(dir);
                    Files.writeString(
                            test,
                            NewFileContent.junitTest(NewFileContent.packageFor(dir), className),
                            StandardOpenOption.CREATE_NEW);
                },
                failure -> {
                    if (failure != null) {
                        host.setStatus(tr("status.related.testNotCreated", name, String.valueOf(failure.getMessage())));
                    } else {
                        host.fileWorkflows().openPath(test);
                    }
                });
    }

    /**
     * {@code lsp.gotoDefinitionInSplit}: open the definition beside the code that referenced it.
     *
     * <p>The pair you want on screen together is the call and the thing called — comparing them is the
     * usual reason for going there at all. Splitting after the jump puts the definition in the new group
     * and leaves the origin where it was.
     *
     * <p>A definition in the SAME file is jumped to without splitting: there is only one tab, so the split
     * would move it and leave the group it came from empty.
     */
    void gotoDefinitionInSplit() {
        EditorBuffer origin = host.activeBuffer();
        Path originPath = origin == null ? null : origin.getPath();
        host.lspCoordinator().gotoDefinition(() -> {
            EditorBuffer landed = host.activeBuffer();
            Path landedPath = landed == null ? null : landed.getPath();
            if (landedPath != null && !PathKeys.samePath(landedPath, originPath)) {
                host.splitEditorGroup(Orientation.HORIZONTAL);
            }
        });
    }

    /** {@code file.java:214} — a location's file and 1-based line, for a picker's detail column. */
    static String locationLabel(NavigationHistory.Location loc) {
        Path path = loc.path();
        return (path == null ? "" : path.getFileName()) + ":" + (loc.line() + 1);
    }

    void foldAll() {
        EditorBuffer buffer = host.activeBuffer();
        if (buffer != null) {
            if (!buffer.previewFoldCommand(PreviewMenu.Fold.FOLD_ALL)) {
                buffer.foldAll();
            }
            host.setStatus(tr("status.foldedAll"));
        }
    }

    void unfoldAll() {
        EditorBuffer buffer = host.activeBuffer();
        if (buffer != null) {
            if (!buffer.previewFoldCommand(PreviewMenu.Fold.UNFOLD_ALL)) {
                buffer.unfoldAll();
            }
            host.setStatus(tr("status.unfoldedAll"));
        }
    }

    void foldAtCaret() {
        EditorBuffer buffer = host.activeBuffer();
        if (buffer != null && !buffer.previewFoldCommand(PreviewMenu.Fold.FOLD)) {
            buffer.getFoldManager().foldAtCaret();
        }
    }

    void unfoldAtCaret() {
        EditorBuffer buffer = host.activeBuffer();
        if (buffer != null && !buffer.previewFoldCommand(PreviewMenu.Fold.UNFOLD)) {
            buffer.getFoldManager().unfoldAtCaret();
        }
    }

    void toggleFoldAtCaret() {
        EditorBuffer buffer = host.activeBuffer();
        if (buffer != null && !buffer.previewFoldCommand(PreviewMenu.Fold.TOGGLE)) {
            buffer.getFoldManager().toggleFoldAtCaret();
        }
    }

    /** Folds every region at the given fold level (1-based); see {@code FoldManager.foldLevel}. */
    void foldLevel(int level) {
        EditorBuffer buffer = host.activeBuffer();
        if (buffer != null) {
            buffer.getFoldManager().foldLevel(level);
            host.setStatus(tr("status.foldLevel", level));
        }
    }

    /** Creates a manual fold range from the selection and collapses it (VS Code parity). */
    void createFoldFromSelection() {
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null) {
            return;
        }
        if (buffer.createManualFoldFromSelection()) {
            host.persistFolds(buffer);
            host.setStatus(tr("status.fold.manualCreated"));
        } else {
            host.setStatus(tr("status.fold.manualNeedsSelection"));
        }
    }

    /** Removes every manual fold range in the active buffer, after a question that names how many there are. */
    void removeManualFolds() {
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null) {
            return;
        }
        int folds = buffer.getFoldManager().manualRegions().size();
        if (folds > 0 && !Confirm.ask(host.stage(), removeManualFoldsQuestion(folds, buffer.getTitle()))) {
            return;
        }
        int n = buffer.removeManualFolds();
        host.persistFolds(buffer);
        host.setStatus(tr("status.fold.manualRemoved", n));
    }

    /** The question before the {@code folds} manual fold ranges of the file titled {@code file} are removed. Pure. */
    static Confirm.Question removeManualFoldsQuestion(int folds, String file) {
        return new Confirm.Question(
                tr("dialog.removeManualFolds.title"),
                null,
                tr("dialog.removeManualFolds.confirm", folds, file),
                tr("confirm.action.remove"));
    }

    void foldAllExcept() {
        EditorBuffer buffer = host.activeBuffer();
        if (buffer != null) {
            buffer.getFoldManager().foldAllExceptCaret();
        }
    }

    void unfoldAllExcept() {
        EditorBuffer buffer = host.activeBuffer();
        if (buffer != null) {
            buffer.getFoldManager().unfoldAllExceptCaret();
        }
    }

    void foldAllBlockComments() {
        EditorBuffer buffer = host.activeBuffer();
        if (buffer != null) {
            buffer.getFoldManager().foldAllBlockComments(n -> host.setStatus(tr("status.fold.comments", n)));
        }
    }

    void foldAllMarkerRegions() {
        EditorBuffer buffer = host.activeBuffer();
        if (buffer != null) {
            buffer.getFoldManager().foldAllMarkerRegions(n -> host.setStatus(tr("status.fold.markers", n)));
        }
    }

    void unfoldAllMarkerRegions() {
        EditorBuffer buffer = host.activeBuffer();
        if (buffer != null) {
            buffer.getFoldManager().unfoldAllMarkerRegions(n -> host.setStatus(tr("status.fold.markersUnfolded", n)));
        }
    }

    void foldRecursively() {
        EditorBuffer buffer = host.activeBuffer();
        if (buffer != null) {
            buffer.getFoldManager().foldRecursivelyAtCaret();
        }
    }

    void unfoldRecursively() {
        EditorBuffer buffer = host.activeBuffer();
        if (buffer != null) {
            buffer.getFoldManager().unfoldRecursivelyAtCaret();
        }
    }

    /** Moves the caret to {@code target}'s header line, revealing it if it's hidden inside a fold. */
    void gotoFold(FoldRegions.@Nullable Region target) {
        EditorBuffer buffer = host.activeBuffer();
        if (buffer == null) {
            return;
        }
        if (target == null) {
            host.setStatus(tr("status.fold.noTarget"));
            return;
        }
        int line = target.startLine();
        buffer.getFoldManager().unfoldContaining(line);
        CodeArea area = host.activeArea();
        if (area != null) {
            area.moveTo(line, 0);
            buffer.jumps().revealIfHidden(area, line);
        }
    }

    void gotoParentFold() {
        EditorBuffer buffer = host.activeBuffer();
        CodeArea area = host.activeArea();
        if (buffer != null && area != null) {
            gotoFold(FoldTree.parentFold(buffer.getFoldManager().regions(), area.getCurrentParagraph()));
        }
    }

    void gotoNextFold() {
        EditorBuffer buffer = host.activeBuffer();
        CodeArea area = host.activeArea();
        if (buffer != null && area != null) {
            gotoFold(FoldTree.nextFold(buffer.getFoldManager().regions(), area.getCurrentParagraph()));
        }
    }

    void gotoPreviousFold() {
        EditorBuffer buffer = host.activeBuffer();
        CodeArea area = host.activeArea();
        if (buffer != null && area != null) {
            gotoFold(FoldTree.previousFold(buffer.getFoldManager().regions(), area.getCurrentParagraph()));
        }
    }

    /** Prompts for a 1-based line number and moves the caret there (clamped to the document). */
    void goToLine() {
        CodeArea area = host.activeArea();
        if (area == null) {
            return;
        }
        int total = area.getParagraphs().size();
        // Sits near the top like the palette and every other overlay card (it used to be centered in the
        // middle of the window, which made it jump relative to the rest), with a muted note re-reminding
        // the user of the line:column notation.
        Label promptLabel = new Label(tr("dialog.goToLine.content", total));
        TextField field = new TextField(String.valueOf(area.getCurrentParagraph() + 1));
        field.setPrefColumnCount(32);
        TextInputKeymap.install(field, host.keymap());
        Label note = new Label(tr("dialog.goToLine.header"));
        note.getStyleClass().add("overlay-note");
        note.setWrapText(true);
        VBox body = UiZoom.spacing(new VBox(promptLabel, field, note), 6);
        OverlayInput.show(
                host.overlayHost(),
                tr("dialog.goToLine.title"),
                body,
                field,
                tr("dialog.goToLine.button"),
                null,
                () -> handleGoToLine(field.getText(), area, total),
                null,
                false,
                false);
    }

    /** Parses {@code input} as {@code line} or {@code line:column} and moves the caret there. */
    void handleGoToLine(String input, CodeArea area, int total) {
        {
            String text = input.trim();
            String[] parts = text.split(":", 2);
            try {
                int line = Math.max(1, Math.min(total, Integer.parseInt(parts[0].trim()))) - 1;
                int column = 0; // 0-based; default to the start of the line
                if (parts.length > 1 && !parts[1].trim().isEmpty()) {
                    int lineLen = area.getParagraphLength(line);
                    column = Math.max(1, Math.min(lineLen + 1, Integer.parseInt(parts[1].trim()))) - 1;
                }
                int targetLine = line;
                int targetColumn = column;
                EditorBuffer buffer = host.activeBuffer();
                if (buffer != null) {
                    buffer.getFoldManager().unfoldContaining(targetLine);
                    area.moveTo(targetLine, targetColumn);
                    buffer.jumps().revealIfHidden(area, targetLine);
                } else {
                    host.editing().moveAndFollow(a -> a.moveTo(targetLine, targetColumn));
                }
                host.setStatus(tr("status.gotoResult", targetLine + 1, targetColumn + 1));
            } catch (NumberFormatException e) {
                host.setStatus(tr("status.gotoInvalid", input));
            }
        }
    }

    /** The checkpoint's capture time as {@code HH:mm:ss} for the popup's detail column. */
    static String undoCheckpointTime(UndoHistory.Checkpoint c) {
        return UNDO_TIME.format(Instant.ofEpochMilli(c.epochMillis()));
    }

    private static final DateTimeFormatter UNDO_TIME =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());
}
