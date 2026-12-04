package com.editora.ui;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import javafx.scene.control.Tab;

import com.editora.collab.CollabCodec;
import com.editora.collab.CollabLink;
import com.editora.collab.GuestEndpoint;
import com.editora.collab.GuestShare;
import com.editora.collab.Handshake;
import com.editora.collab.SessionMessage;
import com.editora.collab.net.CollabConnector;
import com.editora.collab.net.GuestSession;
import com.editora.editor.EditorBuffer;
import com.editora.editor.collab.BufferCollab;
import com.editora.editor.collab.PresenceOverlay;
import com.editora.i18n.Messages;
import com.editora.text.LanguageRegistry;
import org.jspecify.annotations.Nullable;

/**
 * A session this window joined: the {@link GuestShare} on the connection, a tab for each shared file opened here
 * (a copy that the host saves: Save asks it to, and the tab shows the host's unsaved marker), reconnecting when the
 * connection drops, and what the Collaboration tool window shows — who is here, and for a shared project its
 * folders as the host lists them.
 */
final class CollabJoined implements GuestShare.Listener {

    private final MainController mc;
    private final GuestSession session;
    private final String hostName;
    private final String what;
    private final GuestShare share;
    private final Runnable changed;
    private final CollabCoordinator owner;
    /** This window's copies, by document id. */
    private final Map<String, EditorBuffer> copies = new LinkedHashMap<>();
    /** Folder listings as the host last sent them, by folder ("" is the root). */
    private final Map<String, List<SessionMessage.Entry>> folders = new LinkedHashMap<>();

    private @Nullable Consumer<String> folderChanged;

    /**
     * Where this session's copies are known to the language features: a made-up folder that names nothing on disk,
     * each copy under it at its id ({@code src/Main.java}).
     */
    private final Path lspBase;

    /** Where to put the caret in a copy once its text arrives, by document id: a jump to a file not open yet. */
    private final Map<String, int[]> landing = new LinkedHashMap<>();

    private @Nullable String status;

    CollabJoined(MainController mc, GuestSession session, CollabConnector.Joined joined, CollabCoordinator owner) {
        this.mc = mc;
        this.owner = owner;
        this.session = session;
        this.hostName = joined.hostName();
        this.changed = owner::changed;
        Handshake.Welcome w = joined.welcome();
        this.what = w.doc();
        this.lspBase = Path.of(System.getProperty("java.io.tmpdir"), "editora-collab-" + java.util.UUID.randomUUID())
                .resolve(CollabCodec.isName(w.doc()) ? w.doc() : "shared");
        this.share = new GuestShare(
                w.peer(),
                Handshake.VIEWER.equals(w.role()),
                w.project() ? w.doc() : null,
                joined.link(),
                this::copy,
                this);
        if (w.project()) {
            share.list("");
        } else {
            share.open(w.doc());
        }
    }

    GuestShare share() {
        return share;
    }

    String hostName() {
        return hostName;
    }

    /** The project's name, or the one shared file's. */
    String title() {
        return what;
    }

    boolean isProject() {
        return share.project() != null;
    }

    boolean isEnded() {
        return share.isEnded();
    }

    /** "Reconnecting…", or null while connected. */
    @Nullable
    String status() {
        return status;
    }

    /** The folder listing the host last sent for {@code dir}, or null if it has not been asked for. */
    @Nullable
    List<SessionMessage.Entry> folder(String dir) {
        return folders.get(dir);
    }

    /** Runs {@code r} with a folder's id when its listing arrives or changes. */
    void onFolder(@Nullable Consumer<String> r) {
        folderChanged = r;
    }

    /** The document id of {@code buffer}, if it is one of this session's copies. */
    @Nullable
    String idOf(@Nullable EditorBuffer buffer) {
        if (buffer == null) {
            return null;
        }
        for (var e : copies.entrySet()) {
            if (e.getValue() == buffer) {
                return e.getKey();
            }
        }
        return null;
    }

    @Nullable
    EditorBuffer copyOf(String doc) {
        return copies.get(doc);
    }

    boolean holds(EditorBuffer buffer) {
        return copies.containsValue(buffer);
    }

    /** The made-up path {@code doc}'s copy is known by to the language features, open or not. */
    Path lspPathOf(String doc) {
        return lspBase.resolve(doc);
    }

    /** The shared file {@code path} names ({@link #lspPathOf}), or null when it is not one of this session's. */
    @Nullable
    String docOfLspPath(Path path) {
        if (!path.startsWith(lspBase) || path.equals(lspBase)) {
            return null;
        }
        StringBuilder doc = new StringBuilder();
        for (Path segment : lspBase.relativize(path)) {
            doc.append(doc.isEmpty() ? "" : "/").append(segment);
        }
        return doc.toString();
    }

    /** Opens {@code doc} with the caret at a 0-based line and column, once its text is here: a jump into it. */
    void openAt(String doc, int line, int column) {
        open(doc, true);
        EditorBuffer copy = copies.get(doc);
        BufferCollab side = copy == null ? null : BufferCollab.of(copy);
        if (copy != null && side != null) {
            side.whenStarted(() -> LspNavigation.gotoInBuffer(copy, line, column));
        } else {
            landing.put(doc, new int[] {line, column});
        }
    }

    /** Opens {@code doc} here (or brings its tab forward); {@code select} puts it in front. */
    void open(String doc, boolean select) {
        if (doc.equals(making)) {
            // Asked again while its copy is being made: putting the copy's tab in front moves the host's focus,
            // which runs Follow, which asks for the file it is following into. A second copy would share the
            // first one's channel and be left behind, orphaned.
            return;
        }
        EditorBuffer have = copies.get(doc);
        if (have != null && !have.isDisposed() && BufferCollab.of(have) != null) {
            if (select) {
                Tab tab = mc.tabFor(have);
                if (tab != null) {
                    mc.editorArea.select(tab);
                }
            }
            return;
        }
        selectNext = select;
        if (share.open(doc) == null) {
            mc.setStatus(Messages.tr("collab.status.reconnecting"));
        }
    }

    private boolean selectNext = true;

    /** The document whose copy {@link #copy} is making now, or null. */
    private @Nullable String making;

    /** The copy of {@code doc}: a tab of this window, filled in when the host's text arrives. */
    private GuestEndpoint copy(String doc, CollabLink channel) {
        String was = making;
        making = doc;
        try {
            return makeCopy(doc, channel);
        } finally {
            making = was;
        }
    }

    private GuestEndpoint makeCopy(String doc, CollabLink channel) {
        EditorBuffer copy = new EditorBuffer();
        String name = doc.substring(doc.lastIndexOf('/') + 1);
        copy.setLanguageOverride(LanguageRegistry.forFileName(name));
        mc.addBuffer(copy, selectNext);
        selectNext = true;
        copy.setDisplayName(name);
        BufferCollab side = BufferCollab.guest(copy, doc, share.self(), channel, System::currentTimeMillis, true);
        if (share.isViewer()) {
            copy.setViewMode(true, Messages.tr("collab.join.viewer", hostName));
        }
        side.setSaver(() -> {
            if (share.isViewer()) {
                mc.setStatus(Messages.tr("collab.save.viewer"));
            } else {
                share.save(doc);
                mc.setStatus(Messages.tr("collab.save.asked", name, hostName));
            }
        });
        side.onPeers(sel -> owner.peersMoved(copy, sel));
        side.onUnsentEditsLost((now, yours) -> CollabMirror.showUnsent(mc, name, now, yours));
        // Its language features are the host's server's: completion, hover, navigation, problems (phase 3c).
        Path lspPath = lspPathOf(doc);
        CollabLanguage.Guest language =
                new CollabLanguage.Guest(side.area(), side::guestEndpoint, this::lspPathOf, lspPath, answersChanged -> {
                    if (answersChanged) {
                        mc.lspCoordinator.syncBuffer(copy);
                    } else {
                        var served = mc.lspManager.remote(lspPath);
                        if (served != null) {
                            mc.lspManager.remoteDiagnostics(lspPath, served.diagnostics()); // only the problems
                        }
                    }
                });
        side.onLanguage(language::language);
        Runnable unserve = mc.lspCoordinator.serveCollabCopy(copy, lspPath, language);
        int[] land = landing.remove(doc);
        if (land != null) {
            side.whenStarted(() -> LspNavigation.gotoInBuffer(copy, land[0], land[1]));
        }
        side.onEnded(() -> {
            unserve.run();
            copies.remove(doc, copy);
            share.close(doc);
            if (!copy.isDisposed()) {
                Tab tab = mc.tabFor(copy);
                if (tab != null) {
                    mc.updateTabMeta(tab, copy);
                }
            }
            changed.run();
        });
        copies.put(doc, copy);
        CollabCoordinator.joined(copy, this);
        focus(mc.activeBuffer()); // its tab was put in front before it was known as this session's copy
        changed.run();
        GuestEndpoint e = side.guestEndpoint();
        if (e == null) {
            throw new IllegalStateException("a guest's copy has a guest endpoint");
        }
        return e;
    }

    /** This window's active tab changed: tell the others which shared file is in front here, if any. */
    void focus(@Nullable EditorBuffer active) {
        share.focus(idOf(active));
    }

    /** Puts the participants' colour dots on this session's tabs. */
    void refreshDots() {
        for (var e : copies.entrySet()) {
            BufferCollab side = BufferCollab.of(e.getValue());
            if (side == null) {
                continue;
            }
            List<Integer> lanes = share.people().stream()
                    .filter(w -> !w.name().equals(share.self()) && e.getKey().equals(w.doc()))
                    .map(w -> PresenceOverlay.laneOf(w.name()))
                    .toList();
            boolean dirty = share.isDirty(e.getKey());
            if (!lanes.equals(side.present()) || dirty != side.hostDirty()) {
                side.setPresent(lanes);
                side.setHostDirty(dirty);
                Tab tab = mc.tabFor(e.getValue());
                if (tab != null) {
                    mc.updateTabMeta(tab, e.getValue());
                }
            }
        }
    }

    /** Leaves the session: the copies stay open as this person's own text. */
    void leave() {
        session.leave();
        share.leave();
    }

    // ---- GuestShare.Listener ------------------------------------------------------------------------------------

    @Override
    public void listing(SessionMessage.Listing listing) {
        folders.put(listing.dir(), listing.entries());
        Consumer<String> r = folderChanged;
        if (r != null) {
            r.accept(listing.dir());
        }
    }

    @Override
    public void changed(String dir) {
        if (folders.containsKey(dir)) {
            share.list(dir);
        }
    }

    @Override
    public void refused(String doc, String reason) {
        mc.setStatus(Messages.tr("collab.refused." + reason, doc));
    }

    @Override
    public void state(String doc, boolean dirty) {
        refreshDots();
    }

    @Override
    public void people(List<SessionMessage.Who> people) {
        refreshDots();
        changed.run();
    }

    @Override
    public void disconnected() {
        status = Messages.tr("collab.status.reconnecting");
        session.reconnect(share, state -> changed.run());
        changed.run();
    }

    @Override
    public void reconnected() {
        status = null;
        for (String dir : List.copyOf(folders.keySet())) {
            share.list(dir); // what came and went while away
        }
        changed.run();
    }

    @Override
    public void ended() {
        status = null;
        session.leave();
        mc.setStatus(Messages.tr("collab.join.ended", hostName));
        changed.run();
    }
}
