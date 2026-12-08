package com.editora.ui;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;

import com.editora.collab.SessionMessage;
import com.editora.collab.net.HostSession;
import com.editora.editor.collab.PresenceOverlay;
import com.editora.i18n.Messages;
import org.jspecify.annotations.Nullable;

/**
 * The Live Collab tool window: each session of this window — shared or joined — with who is in it, the file each
 * person is looking at, Follow (and for the host, Remove), the session's own actions, and for a joined project the
 * host's folders, opened from here, with a dot of each person's colour on the file they are in.
 */
final class CollabPanel extends VBox implements ToolWindowContent {

    /** What the panel asks the window to do. */
    interface Actions {
        List<CollabHosting> hostings();

        List<CollabJoined> joins();

        void copyInvite(CollabHosting h);

        void stop(CollabHosting h);

        void remove(CollabHosting h, String peer);

        void leave(CollabJoined j);

        /** Follows {@code peer} of {@code session} (a hosting or a join); null stops following. */
        void follow(@Nullable Object session, @Nullable String peer);

        boolean following(Object session, String peer);

        /** Live Collab: Share Project. */
        void shareProject();

        /** Live Collab: Join. */
        void join();
    }

    private final Actions actions;
    private final VBox sections = new VBox(12);
    private final Label empty = new Label(Messages.tr("collab.panel.empty"));
    /** With nothing shared or joined: what to do, and the two ways to start. */
    private final VBox emptyState;
    /** Each joined project's tree, kept across rebuilds so what is expanded stays expanded. */
    private final Map<CollabJoined, TreeView<String>> trees = new IdentityHashMap<>();

    CollabPanel(Actions actions) {
        this.actions = actions;
        getStyleClass().add("collab-panel");
        empty.getStyleClass().add("tool-window-placeholder");
        empty.setWrapText(true);
        Button share = new Button(Messages.tr("collab.panel.shareProject"));
        share.setOnAction(e -> actions.shareProject());
        Button joinButton = new Button(Messages.tr("collab.panel.join"));
        joinButton.setOnAction(e -> actions.join());
        emptyState = new VBox(8, empty, buttons(share, joinButton));
        ScrollPane scroll = new ScrollPane(sections);
        scroll.setFitToWidth(true);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        sections.getStyleClass().add("collab-sections");
        getChildren().add(scroll);
        refresh();
    }

    @Override
    public void focusFirstItem() {
        for (Node n : sections.lookupAll(".button")) {
            n.requestFocus();
            return;
        }
    }

    /** Rebuilds the sessions' sections from what they hold now. */
    void refresh() {
        List<Node> all = new ArrayList<>();
        for (CollabHosting h : actions.hostings()) {
            all.add(hostingSection(h));
        }
        trees.keySet().retainAll(actions.joins());
        for (CollabJoined j : actions.joins()) {
            all.add(joinedSection(j));
        }
        if (all.isEmpty()) {
            all.add(emptyState);
        }
        sections.getChildren().setAll(all);
    }

    /** The narrowest a person's name is cut to. */
    private static final double NAME_MIN_WIDTH = 80;
    /** How far a person's second line starts in: past the dot and the gap after it. */
    private static final double DOT_INDENT = 14;

    /** A row of buttons that wraps to the next line rather than cutting a label short. */
    private static FlowPane buttons(Button... buttons) {
        FlowPane row = new FlowPane(6, 6, buttons);
        for (Button b : buttons) {
            b.setMinWidth(Region.USE_PREF_SIZE);
        }
        return row;
    }

    private Node hostingSection(CollabHosting h) {
        Label title = new Label(
                Messages.tr(h.root() != null ? "collab.panel.sharingProject" : "collab.panel.sharingFile", h.title()));
        title.getStyleClass().add("collab-section-title");
        title.setWrapText(true);
        Button invite = new Button(Messages.tr("collab.panel.invite"));
        invite.setOnAction(e -> actions.copyInvite(h));
        Button stop = new Button(Messages.tr("collab.panel.stop"));
        stop.setOnAction(e -> actions.stop(h));
        VBox box = new VBox(6, title, buttons(invite, stop));
        List<SessionMessage.Who> people = h.share().people();
        for (SessionMessage.Who w : people) {
            // An agent leaves with its owner: Remove is for people.
            boolean removable = !w.host() && w.agentOf() == null;
            box.getChildren().add(person(h, w, w.host(), removable ? () -> actions.remove(h, w.name()) : null, null));
        }
        for (HostSession.Participant p : away(people, h.session().participants())) {
            // Its connection dropped; it may come back at any moment with its resume secret, so it can be Removed.
            SessionMessage.Who w = new SessionMessage.Who(p.peer(), false, p.viewer(), null);
            box.getChildren()
                    .add(person(
                            h, w, true, () -> actions.remove(h, p.peer()), Messages.tr("collab.panel.reconnecting")));
        }
        box.getStyleClass().add("collab-section");
        return box;
    }

    /** The guests let in whose connection is down now: not among {@code people}, who are here. */
    static List<HostSession.Participant> away(
            List<SessionMessage.Who> people, List<HostSession.Participant> participants) {
        java.util.Set<String> here = new java.util.HashSet<>();
        for (SessionMessage.Who w : people) {
            here.add(w.name());
        }
        return participants.stream()
                .filter(p -> !p.connected() && !here.contains(p.peer()))
                .toList();
    }

    private Node joinedSection(CollabJoined j) {
        Label title = new Label(Messages.tr(
                j.isProject() ? "collab.panel.joinedProject" : "collab.panel.joinedFile", j.title(), j.hostName()));
        title.getStyleClass().add("collab-section-title");
        title.setWrapText(true);
        Button leave = new Button(Messages.tr("collab.panel.leave"));
        leave.setOnAction(e -> actions.leave(j));
        VBox box = new VBox(6, title);
        String status = j.status();
        if (status != null) {
            Label s = new Label(status);
            s.getStyleClass().add("collab-status");
            box.getChildren().add(s);
        }
        box.getChildren().add(buttons(leave));
        String self = j.share().self();
        for (SessionMessage.Who w : j.share().people()) {
            box.getChildren().add(person(j, w, w.name().equals(self), null, null));
        }
        if (j.isProject()) {
            TreeView<String> tree = trees.computeIfAbsent(j, this::tree);
            tree.refresh(); // the dots
            VBox.setVgrow(tree, Priority.ALWAYS);
            box.getChildren().add(tree);
        }
        box.getStyleClass().add("collab-section");
        return box;
    }

    /**
     * One participant: their colour and name on the first line, with Follow for the others and Remove for the host's
     * guests as icon buttons (named by tooltip and for screen readers); their role and file on a second line. The
     * name keeps its room, and the file, which can be long, is what is cut. {@code noFollow}: no Follow (yourself, or
     * someone not connected); {@code roleOverride}: what the second line says instead of the role.
     */
    private Node person(
            Object session,
            SessionMessage.Who w,
            boolean noFollow,
            @Nullable Runnable remove,
            @Nullable String roleOverride) {
        Label name = new Label(w.name());
        name.getStyleClass().add("collab-person-name");
        name.setMinWidth(NAME_MIN_WIDTH); // it fills the line anyway (grows): only a very long name is cut
        name.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(name, Priority.ALWAYS);
        String role = roleOverride != null
                ? roleOverride
                : w.agentOf() != null
                        ? Messages.tr("collab.panel.agent", w.agentOf())
                        : w.host()
                                ? Messages.tr("collab.panel.host")
                                : w.viewer() ? Messages.tr("collab.panel.viewer") : Messages.tr("collab.panel.editor");
        Label where = new Label(role + (w.doc() != null ? " · " + w.doc() : ""));
        where.getStyleClass().add("collab-person-where");
        where.setMinWidth(0);
        where.setTextOverrun(javafx.scene.control.OverrunStyle.CENTER_ELLIPSIS); // the role and the file's name stay
        HBox top = new HBox(6, dot(w.name()), name);
        top.setAlignment(Pos.CENTER_LEFT);
        if (!noFollow) {
            ToggleButton follow = new ToggleButton();
            follow.setGraphic(Icons.locateFile());
            follow.getStyleClass().addAll("flat", "collab-follow");
            Icons.name(follow, Messages.tr("collab.panel.followA11y", w.name()));
            follow.setMinWidth(Region.USE_PREF_SIZE);
            follow.setSelected(actions.following(session, w.name()));
            follow.setOnAction(e -> actions.follow(follow.isSelected() ? session : null, w.name()));
            top.getChildren().add(follow);
        }
        if (remove != null) {
            Button out = Icons.button(
                    Icons.closeSmall(),
                    Messages.tr("collab.panel.removeA11y", w.name()),
                    remove,
                    "flat",
                    "collab-remove");
            out.setMinWidth(Region.USE_PREF_SIZE);
            top.getChildren().add(out);
        }
        VBox row = new VBox(1, top, where);
        where.setPadding(new javafx.geometry.Insets(0, 0, 0, DOT_INDENT)); // under the name, past the dot
        row.getStyleClass().add("collab-person");
        return row;
    }

    /** A dot in {@code name}'s colour, the colour of their caret. */
    static Circle dot(String name) {
        Circle c = new Circle(4);
        c.getStyleClass().addAll("collab-dot", "collab-lane-" + PresenceOverlay.laneOf(name));
        return c;
    }

    // ---- a joined project's folders --------------------------------------------------------------------------------

    /** A file or folder of the shared project, by its id; a folder's children come when it is first opened. */
    private static final class Entry extends TreeItem<String> {
        final boolean folder;
        boolean listed;

        Entry(String id, boolean folder) {
            super(id);
            this.folder = folder;
            if (folder) {
                getChildren().add(new TreeItem<>("")); // the arrow, until the host's listing replaces it
            }
        }

        @Override
        public boolean isLeaf() {
            return !folder;
        }
    }

    private TreeView<String> tree(CollabJoined j) {
        Entry root = new Entry("", true);
        TreeView<String> tree = new TreeView<>(root);
        tree.setShowRoot(false);
        tree.getStyleClass().add("collab-tree");
        tree.setAccessibleText(Messages.tr("collab.panel.tree", j.title()));
        tree.setPrefHeight(320);
        root.setExpanded(true);
        fill(root, j);
        j.onFolder(dir -> {
            Entry e = find(root, dir);
            if (e != null) {
                fill(e, j);
            }
        });
        tree.setCellFactory(v -> new TreeCell<>() {
            @Override
            protected void updateItem(@Nullable String id, boolean emptyCell) {
                super.updateItem(id, emptyCell);
                if (emptyCell || id == null || id.isEmpty() || !(getTreeItem() instanceof Entry e)) {
                    setText(emptyCell || id == null || !id.isEmpty() ? null : "…");
                    setGraphic(null);
                    return;
                }
                setText(id.substring(id.lastIndexOf('/') + 1));
                HBox g = new HBox(3, e.folder ? Icons.project() : FileIcons.forFileName(getText()));
                g.setAlignment(Pos.CENTER_LEFT);
                for (SessionMessage.Who w : j.share().people()) {
                    if (id.equals(w.doc()) && !w.name().equals(j.share().self())) {
                        g.getChildren().add(dot(w.name()));
                    }
                }
                setGraphic(g);
            }
        });
        tree.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                openSelected(tree, j);
            }
        });
        javafx.scene.control.MenuItem open = new javafx.scene.control.MenuItem(Messages.tr("collab.panel.open"));
        open.setOnAction(e -> openSelected(tree, j));
        javafx.scene.control.MenuItem refresh = new javafx.scene.control.MenuItem(Messages.tr("collab.panel.refresh"));
        refresh.setOnAction(e -> {
            TreeItem<String> item = tree.getSelectionModel().getSelectedItem();
            String dir = item instanceof Entry en && en.folder ? en.getValue() : "";
            j.share().list(dir);
        });
        tree.setContextMenu(new javafx.scene.control.ContextMenu(open, refresh));
        tree.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                openSelected(tree, j);
                e.consume();
            }
        });
        return tree;
    }

    private static void openSelected(TreeView<String> tree, CollabJoined j) {
        if (tree.getSelectionModel().getSelectedItem() instanceof Entry e && !e.folder) {
            j.open(e.getValue(), true);
        }
    }

    /** Puts the host's listing of {@code e}'s folder under it, keeping what was expanded; asks for it if unknown. */
    private static void fill(Entry e, CollabJoined j) {
        if (!e.listed) {
            e.listed = true;
            e.expandedProperty().addListener((o, was, is) -> {
                if (is) {
                    j.share().list(e.getValue()); // fresh each time it is opened
                }
            });
        }
        List<SessionMessage.Entry> entries = j.folder(e.getValue());
        if (entries == null) {
            if (e.getValue().isEmpty()) {
                j.share().list("");
            }
            return;
        }
        Map<String, Entry> before = new java.util.HashMap<>();
        for (TreeItem<String> c : e.getChildren()) {
            if (c instanceof Entry old) {
                before.put(old.getValue(), old);
            }
        }
        List<TreeItem<String>> now = new ArrayList<>(entries.size());
        for (SessionMessage.Entry entry : entries) {
            String id = e.getValue().isEmpty() ? entry.name() : e.getValue() + "/" + entry.name();
            Entry kept = before.get(id);
            now.add(kept != null && kept.folder == entry.folder() ? kept : new Entry(id, entry.folder()));
        }
        e.getChildren().setAll(now);
    }

    private static @Nullable Entry find(Entry from, String id) {
        if (from.getValue().equals(id)) {
            return from;
        }
        if (!id.startsWith(from.getValue())) {
            return null;
        }
        for (TreeItem<String> c : from.getChildren()) {
            if (c instanceof Entry e && e.folder && (id.equals(e.getValue()) || id.startsWith(e.getValue() + "/"))) {
                return find(e, id);
            }
        }
        return null;
    }
}
