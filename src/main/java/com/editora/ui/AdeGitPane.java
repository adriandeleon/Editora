package com.editora.ui;

import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

import javafx.animation.PauseTransition;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableBooleanValue;
import javafx.beans.value.ObservableValue;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import javafx.util.Duration;

import com.editora.agent.AcpJson;
import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.git.GitService;
import com.editora.project.ProjectServicesRegistry;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptView;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The ADE's Git pane (docs/ade-side-panes.md, "Git"): the repository the shown chat works in, read-only. A summary —
 * the branch (or the commit a detached HEAD is at), how far it is from its upstream, a merge or rebase in progress, and
 * what is uncommitted — over a tree of sections: the uncommitted files, the recent commits, the local branches, the
 * remotes, the stashes, the work trees and the tags ({@link AdeGitInfo}). Enter opens a file in the IDE window on the
 * folder, or a remote's web page; Copy copies a path, hash, name or URL; Open in IDE shows that window's Git Log.
 *
 * <p>It reads through the folder's {@code GitService} (a lease on its services while it shows), with the calls that
 * answer each caller, never the IDE window's "latest call wins" ones. It reads again when it shows, when the agent
 * changed files or the branch, when an agent's turn ends or one of its tool calls that writes or runs something ends
 * (the agent commits and switches branches from its shell), when the window comes back to the front (the user ran Git
 * somewhere else), and on Refresh — a burst of those makes one reading ({@link #SETTLE}), and a reading asked for while
 * one runs follows it rather than dropping it. Hidden, it holds no listener and no lease. FX thread.
 */
final class AdeGitPane extends AdeFolderPane implements TranscriptView {

    /** How long the pane waits after a change it heard before it reads: one reading for a burst of tool calls. */
    static final Duration SETTLE = Duration.millis(400);

    /** The ACP tool kinds whose end may have changed the repository: a write, or a command run (git commit). */
    private static final Set<String> CHANGING_KINDS = Set.of("edit", "delete", "move", "execute");

    private final Label head = new Label();
    private final Label upstream = new Label();
    private final Label operation = new Label();
    private final Label changes = new Label();
    private final Label rootLine = new Label();
    private final Button refresh = new Button();
    /** The summary's lines: what the pane focuses when it has no section to show. */
    private final VBox summary;

    private final TreeView<Object> tree = new TreeView<>(new TreeItem<>());
    private final PauseTransition settle = new PauseTransition(SETTLE);
    private final ReadOnlyBooleanWrapper busy = new ReadOnlyBooleanWrapper(this, "busy");

    /** The sections the user folded; kept across readings and folders while the window lives. */
    private final Set<AdeGitInfo.Section> folded = EnumSet.noneOf(AdeGitInfo.Section.class);

    /** Whether the window the pane is in has the focus: a return to the front reads again. */
    private final ObservableValue<Boolean> windowFocused = root.sceneProperty()
            .flatMap(Scene::windowProperty)
            .flatMap(Window::focusedProperty)
            .orElse(false);

    private final ChangeListener<Boolean> onWindowFocus = (o, was, now) -> {
        if (now) {
            settle.playFromStart();
        }
    };

    private ProjectServicesRegistry.@Nullable Lease lease;
    private @Nullable AdeGitInfo info;

    /** The reading the pane waits for; a result of an older one is dropped (the folder changed). */
    private long generation;

    private boolean reading;
    /** A reading was asked for while one ran: it follows that one. */
    private boolean again;

    private boolean replaying;
    private int reads;

    AdeGitPane(AdePaneHost host) {
        super(host, tr("ade.gitPane.openTip"));
        head.getStyleClass().add("ade-git-head");
        head.setMaxWidth(Double.MAX_VALUE);
        head.setMinWidth(0);
        head.setWrapText(true);
        HBox.setHgrow(head, Priority.ALWAYS);
        refresh.setGraphic(Icons.refresh());
        refresh.getStyleClass().addAll("button-icon", "flat", "ade-git-refresh");
        refresh.setMinWidth(Region.USE_PREF_SIZE);
        Icons.name(refresh, tr("ade.gitPane.refresh"));
        refresh.setOnAction(e -> refresh());
        HBox top = UiZoom.spacing(new HBox(head, refresh), 6);
        top.setAlignment(Pos.CENTER_LEFT);
        for (Label line : List.of(upstream, operation, changes, rootLine)) {
            line.getStyleClass().add("ade-git-line");
            line.setWrapText(true);
            line.setMinHeight(Region.USE_PREF_SIZE);
        }
        operation.getStyleClass().add("ade-git-operation-banner");
        rootLine.getStyleClass().add("ade-git-root");
        summary = UiZoom.spacing(new VBox(top, upstream, operation, changes, rootLine), 2);
        summary.getStyleClass().add("ade-git-summary");
        summary.setFocusTraversable(true); // reachable, so a screen reader reads the summary
        summary.setAccessibleRole(AccessibleRole.TEXT);
        tree.setShowRoot(false);
        tree.getStyleClass().add("ade-git-tree");
        tree.setAccessibleText(tr("ade.gitPane.tree"));
        tree.setCellFactory(v -> new Cell());
        tree.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER && selectedRow() != null) {
                openSelected();
                e.consume();
            }
        });
        tree.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2 && selectedRow() != null) {
                openSelected();
            }
        });
        RowMenus.install(
                tree,
                () -> selectedRow() != null,
                RowMenus.row(AdePanes.OPEN_SELECTED, Icons.git(), this::openSelected),
                RowMenus.row(AdePanes.COPY_SELECTED, "edit.copy", Icons.copy(), this::copySelected));
        RowMenus.onCopyKey(tree, this::copySelected);
        VBox.setVgrow(tree, Priority.ALWAYS);
        root.getChildren().addAll(summary, tree);
        settle.setOnFinished(e -> read());
        enter();
    }

    @Override
    void leave() {
        generation++; // a reading under way for the old folder is dropped
        reading = false;
        again = false;
        settle.stop();
        windowFocused.removeListener(onWindowFocus);
        if (model != null) {
            model.detach(this);
        }
        ProjectServicesRegistry.Lease held = lease;
        lease = null;
        if (held != null) {
            held.close();
        }
        info = null;
        busy.set(false);
    }

    @Override
    void enter() {
        Path f = folder;
        if (f != null) {
            lease = host.lease(f);
            windowFocused.addListener(onWindowFocus);
            if (model != null) {
                replaying = true;
                try {
                    model.attach(this); // the replay says nothing new: the reading below covers it
                } finally {
                    replaying = false;
                }
            }
        }
        draw();
        read();
    }

    @Override
    public void apply(TranscriptEvent event) {
        if (replaying) {
            return;
        }
        boolean changed = switch (event) {
            case TranscriptEvent.Busy b -> !b.busy();
            case TranscriptEvent.ToolCall call -> ended(call.call());
            case TranscriptEvent.TurnFiles _ -> true;
            default -> false;
        };
        if (changed) {
            settle.playFromStart();
        }
    }

    /** Whether {@code call} is a tool call that writes or runs something and has just ended. */
    private static boolean ended(AcpJson.ToolCall call) {
        String status = call.status();
        boolean done = "completed".equals(status) || "failed".equals(status);
        return done && (call.kind() == null || CHANGING_KINDS.contains(call.kind()));
    }

    @Override
    public void filesChanged() {
        settle.playFromStart();
    }

    /** Reads the repository again now (Refresh). */
    @Override
    void refresh() {
        settle.stop();
        read();
    }

    /** Starts a reading of the folder's repository, or has one follow the reading under way. */
    private void read() {
        Path f = folder;
        ProjectServicesRegistry.Lease held = lease;
        if (f == null || held == null) {
            draw();
            return;
        }
        if (reading) {
            again = true;
            return;
        }
        GitService git;
        try {
            git = held.services().git();
        } catch (IllegalStateException closed) {
            return; // the services closed under the lease: the app is ending
        }
        long gen = ++generation;
        reading = true;
        reads++;
        busy.set(info == null); // the stripe's spinner only until the first reading is drawn
        git.status(f, state -> {
            if (gen != generation) {
                return;
            }
            Path top = state.root();
            if (!state.isRepo() || top == null) {
                done(gen, state.refused() ? AdeGitInfo.refused(state.refusal()) : AdeGitInfo.none());
                return;
            }
            Reading r = new Reading(gen, top, state);
            git.log(top, null, AdeGitInfo.MAX_COMMITS, c -> {
                r.commits = c;
                r.arrived();
            });
            git.branches(top, b -> {
                r.branches = b;
                r.arrived();
            });
            git.remotes(top, rs -> {
                r.remotes = rs;
                r.arrived();
            });
            git.stashList(top, st -> {
                r.stashes = st;
                r.arrived();
            });
            git.worktrees(top, w -> {
                r.worktrees = w;
                r.arrived();
            });
            git.tags(top, t -> {
                r.tags = t;
                r.arrived();
            });
        });
    }

    /** The parts of one reading as they come back, each on the FX thread: drawn once the last has come. */
    private final class Reading {
        final long gen;
        final Path top;
        final GitService.RepoState state;
        int left = 6;
        List<GitService.Commit> commits = List.of();
        GitService.Branches branches = GitService.Branches.EMPTY;
        List<com.editora.git.GitRemotes.Remote> remotes = List.of();
        List<com.editora.git.StashParser.StashEntry> stashes = List.of();
        List<com.editora.git.GitWorktrees.Worktree> worktrees = List.of();
        List<String> tags = List.of();

        Reading(long gen, Path top, GitService.RepoState state) {
            this.gen = gen;
            this.top = top;
            this.state = state;
        }

        /** A part came back: once every part has, the reading is drawn. */
        void arrived() {
            if (--left == 0) {
                done(
                        gen,
                        new AdeGitInfo(
                                AdeGitInfo.Kind.REPO,
                                top,
                                "",
                                state.status(),
                                state.operation(),
                                commits,
                                branches.local(),
                                remotes,
                                stashes,
                                worktrees,
                                tags));
            }
        }
    }

    /** Reading {@code gen} came back as {@code next}: drawn when it is still the one waited for. */
    private void done(long gen, AdeGitInfo next) {
        if (gen != generation) {
            return;
        }
        reading = false;
        info = next;
        busy.set(false);
        draw();
        if (again) {
            again = false;
            read();
        }
    }

    /** Draws {@link #info}: the summary, and the sections with the row selected kept where it still is. */
    private void draw() {
        AdeGitInfo shown = info;
        boolean has = folder != null;
        if (!has) {
            set(head, emptyText());
        } else if (shown == null) {
            set(head, tr("ade.gitPane.reading"));
        } else {
            set(head, shown.headLine());
        }
        set(upstream, shown == null ? "" : shown.upstreamLine());
        set(operation, shown == null ? "" : shown.operationLine());
        set(changes, shown == null ? "" : shown.changesLine());
        set(rootLine, shown == null ? "" : shown.rootLine(folder));
        refresh.setDisable(!has);
        shown(refresh, has);
        String keep = selectedKey();
        TreeItem<Object> top = tree.getRoot();
        top.getChildren().clear();
        List<AdeGitInfo.Part> parts = shown == null ? List.of() : shown.parts();
        TreeItem<Object> reselect = null;
        for (AdeGitInfo.Part part : parts) {
            TreeItem<Object> section = new TreeItem<>(part);
            section.setExpanded(!folded.contains(part.section()));
            section.expandedProperty().addListener((o, was, now) -> {
                if (now) {
                    folded.remove(part.section());
                } else {
                    folded.add(part.section());
                }
            });
            for (AdeGitInfo.Row row : part.rows()) {
                TreeItem<Object> item = new TreeItem<>(row);
                section.getChildren().add(item);
                if (reselect == null && Objects.equals(keep, key(row))) {
                    reselect = item;
                }
            }
            top.getChildren().add(section);
        }
        shown(tree, !parts.isEmpty());
        if (reselect != null) {
            tree.getSelectionModel().select(reselect);
        }
    }

    private static void set(Label label, String text) {
        label.setText(text);
        label.setAccessibleText(text);
        shown(label, !text.isEmpty());
    }

    private @Nullable String selectedKey() {
        TreeItem<Object> item = tree.getSelectionModel().getSelectedItem();
        return item == null ? null : item.getValue() instanceof AdeGitInfo.Row row ? key(row) : null;
    }

    private static String key(AdeGitInfo.Row row) {
        return row.section() + "\u001f" + row.copy();
    }

    private AdeGitInfo.@Nullable Row selectedRow() {
        TreeItem<Object> item = tree.getSelectionModel().getSelectedItem();
        return item != null && item.getValue() instanceof AdeGitInfo.Row row ? row : null;
    }

    @Override
    public ObservableBooleanValue busy() {
        return busy.getReadOnlyProperty();
    }

    @Override
    public void focus() {
        if (!tree.isVisible()) {
            summary.requestFocus();
            return;
        }
        tree.requestFocus();
        if (tree.getSelectionModel().isEmpty()) {
            tree.getSelectionModel().selectFirst();
        }
    }

    /** The IDE window on the folder, its Git Log in front. */
    @Override
    void openInIde() {
        Path f = folder;
        if (f != null) {
            host.showInIde(f, AdePaneHost.GIT_LOG);
        }
    }

    /**
     * The selected row: a file opens in the IDE window on the folder, a remote's web page opens in the browser, and
     * anything else (a commit, a branch) shows that window's Git Log.
     */
    @Override
    void openSelected() {
        Path f = folder;
        AdeGitInfo.Row row = selectedRow();
        if (f == null || row == null) {
            return;
        }
        Path file = row.file();
        String url = row.url();
        if (file != null) {
            host.openInIde(f, file, 0);
        } else if (url != null) {
            host.openUrl(url);
        } else {
            openInIde();
        }
    }

    @Override
    boolean copySelected() {
        AdeGitInfo.Row row = selectedRow();
        return row != null && RowMenus.copy(row.copy());
    }

    // --- for tests ---------------------------------------------------------------------------------------------------

    @Nullable
    AdeGitInfo info() {
        return info;
    }

    String headText() {
        return head.getText();
    }

    String upstreamText() {
        return upstream.getText();
    }

    String changesText() {
        return changes.getText();
    }

    String operationText() {
        return operation.getText();
    }

    TreeView<Object> tree() {
        return tree;
    }

    /** How many readings started (tests). */
    int reads() {
        return reads;
    }

    /** Whether the pane holds a lease on the folder's services (tests). */
    boolean leased() {
        return lease != null;
    }

    /** The sections whose rows carry a glyph: a status letter, a short hash, ● for the current one. */
    private static final Set<AdeGitInfo.Section> GLYPHED = EnumSet.of(
            AdeGitInfo.Section.CHANGES,
            AdeGitInfo.Section.COMMITS,
            AdeGitInfo.Section.BRANCHES,
            AdeGitInfo.Section.WORKTREES);

    /** The sections whose glyph is ● for the current one and nothing for the others. */
    private static final Set<AdeGitInfo.Section> MARKED =
            EnumSet.of(AdeGitInfo.Section.BRANCHES, AdeGitInfo.Section.WORKTREES);

    /** The sections whose titles are sentences (a commit's subject, a stash's message), cut like the detail. */
    private static final Set<AdeGitInfo.Section> LONG_TITLES =
            EnumSet.of(AdeGitInfo.Section.COMMITS, AdeGitInfo.Section.STASHES);

    /** A section's heading, or a row: its glyph, title and muted detail. */
    private static final class Cell extends TreeCell<Object> {
        private final Label glyph = new Label();
        private final Label title = new Label();
        private final Label detail = new Label();
        private final HBox box;

        Cell() {
            glyph.getStyleClass().add("ade-git-glyph");
            glyph.setMinWidth(Region.USE_PREF_SIZE);
            title.getStyleClass().add("ade-git-title");
            title.setMinWidth(0);
            detail.getStyleClass().add("ade-git-detail");
            detail.setMinWidth(0);
            HBox.setHgrow(detail, Priority.ALWAYS);
            detail.setMaxWidth(Double.MAX_VALUE);
            box = UiZoom.spacing(new HBox(glyph, title, detail), 6);
            box.setAlignment(Pos.CENTER_LEFT);
            box.setMinWidth(0);
            box.setPrefWidth(0); // cut with an ellipsis at the column's width instead of scrolling sideways
        }

        @Override
        protected void updateItem(@Nullable Object item, boolean empty) {
            super.updateItem(item, empty);
            getStyleClass().removeIf(s -> s.startsWith("ade-git-") && !s.equals("ade-git-cell"));
            if (!getStyleClass().contains("ade-git-cell")) {
                getStyleClass().add("ade-git-cell");
            }
            setText(null);
            if (empty || item == null) {
                setGraphic(null);
                setAccessibleText(null);
                ControlNames.tip(this, null);
                return;
            }
            if (item instanceof AdeGitInfo.Part part) {
                getStyleClass().add("ade-git-section");
                glyph.setText("");
                title.setText(part.title());
                detail.setText("");
                setAccessibleText(part.title());
                ControlNames.tip(this, null);
            } else if (item instanceof AdeGitInfo.Row row) {
                if (!row.mark().isEmpty()) {
                    getStyleClass().add(row.mark());
                }
                getStyleClass().add("ade-git-" + row.section().name().toLowerCase(Locale.ROOT));
                glyph.setText(row.glyph());
                title.setText(row.title());
                detail.setText(row.detail());
                setAccessibleText(row.said());
                ControlNames.tip(this, row.said());
            }
            // A section whose rows have glyphs keeps a glyph's room on a row without one (a branch not checked
            // out), so the names line up under each other.
            boolean room = item instanceof AdeGitInfo.Row r && GLYPHED.contains(r.section());
            glyph.setVisible(room);
            glyph.setManaged(room);
            // ● or nothing (a branch, a work tree): one width, so the names line up; a letter or hash: its own.
            boolean mark = item instanceof AdeGitInfo.Row r && MARKED.contains(r.section());
            glyph.setMinWidth(mark ? UiZoom.px(14) : Region.USE_PREF_SIZE);
            glyph.setPrefWidth(mark ? UiZoom.px(14) : Region.USE_COMPUTED_SIZE);
            // A name keeps its room and the muted detail is cut first; a commit's or stash's subject may be long,
            // so it gives way too.
            boolean names = item instanceof AdeGitInfo.Row r && !LONG_TITLES.contains(r.section());
            title.setMinWidth(names ? Region.USE_PREF_SIZE : 0);
            setGraphic(box);
        }
    }
}
