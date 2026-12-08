package com.editora.ui;

import java.io.IOException;
import java.net.InetAddress;
import java.nio.file.ClosedWatchServiceException;
import java.nio.file.Path;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.security.GeneralSecurityException;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.util.Duration;

import com.editora.collab.HostEndpoint;
import com.editora.collab.HostShare;
import com.editora.collab.Invite;
import com.editora.collab.SessionMessage;
import com.editora.collab.net.HostSession;
import com.editora.collab.net.KeyVerifier;
import com.editora.editor.EditorBuffer;
import com.editora.editor.collab.BufferCollab;
import com.editora.editor.collab.PresenceOverlay;
import com.editora.i18n.Messages;
import com.editora.io.WatchServices;
import com.editora.vfs.Vfs;
import org.jspecify.annotations.Nullable;

/**
 * One thing this window shares over the network: its project, or one file. It answers the guests' requests for the
 * {@link HostShare} — folder listings (read off the FX thread, through {@link CollabShareRules}), opening a file
 * (a background tab here, its buffer shared), saving one (the window's own Save, with the host's settings) — and
 * tells the share what happens here: a shared file's unsaved state, its tab closed, a listed folder changing on
 * disk, the file the host is looking at.
 */
final class CollabHosting {

    private static final Logger LOG = Logger.getLogger(CollabHosting.class.getName());

    private final MainController mc;
    private final String hostName;
    private final @Nullable CollabShareRules rules;
    private final @Nullable String singleDoc;
    private final HostShare share;
    private final HostSession session;
    /** The shared buffers, by document id. */
    private final Map<String, EditorBuffer> buffers = new LinkedHashMap<>();
    /**
     * Background tabs opened here only because a guest asked for the file, and not looked at by the host since: they
     * close again, unless changed, when no guest has the file open any more.
     */
    private final Set<EditorBuffer> openedForGuests =
            java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    private final Map<EditorBuffer, ChangeListener<Boolean>> dirtyWatch = new LinkedHashMap<>();
    private final Runnable changed;
    private final CollabCoordinator owner;
    private @Nullable WatchService watcher;
    private final Map<WatchKey, String> watched = new ConcurrentHashMap<>();
    private final Set<String> pendingChanges = new LinkedHashSet<>();
    private final PauseTransition settle = new PauseTransition(Duration.millis(300));
    /** The SSH host this session is reached through, if it is (phase 3d). */
    private CollabRelay.@Nullable Listening relay;

    /** The library files the host's server pointed guests at, which they may read. */
    private final CollabLanguage.Libraries libraries;

    private CollabHosting(
            MainController mc,
            String hostName,
            @Nullable CollabShareRules rules,
            @Nullable String singleDoc,
            String what,
            KeyVerifier verifier,
            HostSession.Admitter admitter,
            CollabCoordinator owner) {
        this.mc = mc;
        this.owner = owner;
        this.hostName = hostName;
        this.rules = rules;
        this.singleDoc = singleDoc;
        this.libraries = new CollabLanguage.Libraries();
        this.changed = owner::changed;
        this.share = new HostShare(hostName, rules == null ? null : what, new Files());
        this.session = new HostSession(
                share, what, hostName, Platform::runLater, verifier, admitter, System::currentTimeMillis);
        session.onChange(this.changed);
        share.onChange(this.changed);
        settle.setOnFinished(e -> flushChanges());
    }

    /** Shares the project at {@code root}, listening on {@code bind} and {@code port} (0: any free one). */
    static CollabHosting project(
            MainController mc,
            Path root,
            String hostName,
            KeyVerifier verifier,
            HostSession.Admitter admitter,
            InetAddress bind,
            int port,
            CollabCoordinator owner)
            throws IOException, GeneralSecurityException {
        String name = root.getFileName() == null
                ? root.toString()
                : root.getFileName().toString();
        CollabHosting h =
                new CollabHosting(mc, hostName, new CollabShareRules(root), null, name, verifier, admitter, owner);
        h.session.listen(bind, port);
        return h;
    }

    /** Shares {@code buffer} alone, as {@code doc}, listening on {@code bind} and {@code port} (0: any free one). */
    static CollabHosting file(
            MainController mc,
            EditorBuffer buffer,
            String doc,
            String hostName,
            KeyVerifier verifier,
            HostSession.Admitter admitter,
            InetAddress bind,
            int port,
            CollabCoordinator owner)
            throws IOException, GeneralSecurityException {
        CollabHosting h = new CollabHosting(mc, hostName, null, doc, doc, verifier, admitter, owner);
        HostEndpoint endpoint = h.shareBuffer(doc, buffer);
        if (endpoint == null) {
            throw new IOException("cannot share");
        }
        h.session.listen(bind, port);
        return h;
    }

    HostSession session() {
        return session;
    }

    HostShare share() {
        return share;
    }

    MainController window() {
        return mc;
    }

    String hostName() {
        return hostName;
    }

    /** The shared project's root, or null for a shared file. */
    @Nullable
    Path root() {
        return rules == null ? null : rules.root();
    }

    /** The name guests see: the project's, or the file's. */
    String title() {
        return share.project() != null ? share.project() : singleDoc == null ? "" : singleDoc;
    }

    boolean isStopped() {
        return session.isStopped();
    }

    /** The document id of {@code buffer} in this share: shared now, or a file of the project guests may open. */
    @Nullable
    String idOf(@Nullable EditorBuffer buffer) {
        if (buffer == null) {
            return null;
        }
        for (var e : buffers.entrySet()) {
            if (e.getValue() == buffer) {
                return e.getKey();
            }
        }
        return rules == null ? null : rules.idOf(buffer.getPath());
    }

    /** The shared buffer of {@code doc}, if it is shared now. */
    @Nullable
    EditorBuffer buffer(String doc) {
        return buffers.get(doc);
    }

    boolean holds(EditorBuffer buffer) {
        return buffers.containsValue(buffer);
    }

    /** The host is looking at {@code buffer} now (null: none of this window's files). */
    void focus(@Nullable EditorBuffer buffer) {
        if (buffer != null) {
            openedForGuests.remove(buffer); // the host has looked at it: theirs now
        }
        share.hostFocus(idOf(buffer));
    }

    /** Puts the participants' colour dots on the shared tabs. */
    void refreshDots() {
        List<SessionMessage.Who> people = share.people();
        for (var e : buffers.entrySet()) {
            BufferCollab side = BufferCollab.of(e.getValue());
            if (side == null) {
                continue;
            }
            List<Integer> lanes = people.stream()
                    .filter(w -> !w.host() && e.getKey().equals(w.doc()))
                    .map(w -> PresenceOverlay.laneOf(w.name()))
                    .toList();
            if (!lanes.equals(side.present())) {
                side.setPresent(lanes);
                var tab = mc.tabFor(e.getValue());
                if (tab != null) {
                    mc.updateTabMeta(tab, e.getValue());
                }
            }
        }
    }

    /** From now on, guests reach this session through {@code l}'s SSH host; it closes when sharing stops. */
    void throughRelay(CollabRelay.Listening l) {
        if (session.isStopped()) {
            l.close();
        } else {
            relay = l;
        }
    }

    /** The SSH host this session is reached through, or null when guests connect to it directly. */
    CollabRelay.@Nullable Listening relay() {
        return relay;
    }

    /** A fresh invitation for one guest: to {@code address}, or through the SSH host when there is one. */
    Invite invite(String address) {
        CollabRelay.Listening l = relay;
        return l != null ? l.invite(session.invite("127.0.0.1")) : session.invite(address);
    }

    private void closeRelay() {
        CollabRelay.Listening l = relay;
        relay = null;
        if (l != null) {
            l.close();
        }
    }

    /**
     * Stops sharing: every guest is told and disconnected, every shared buffer is the host's alone again, and the tabs
     * opened only for guests close (unless changed or looked at).
     */
    void stop() {
        stop(true);
    }

    /** As {@link #stop()}; with {@code closeGuestTabs} false (the window is closing) every tab stays. */
    void stop(boolean closeGuestTabs) {
        List<EditorBuffer> forGuests = closeGuestTabs ? List.copyOf(openedForGuests) : List.of();
        openedForGuests.clear();
        session.stop();
        closeRelay();
        closeWatcher();
        for (EditorBuffer b : List.copyOf(buffers.values())) {
            BufferCollab side = BufferCollab.of(b);
            if (side != null) {
                side.close();
            }
        }
        buffers.clear();
        for (EditorBuffer b : forGuests) {
            closeUntouched(b);
        }
        changed.run();
    }

    /**
     * Closes {@code b}'s tab if it was opened only for guests and is as it was read: unchanged, not pinned, not the tab
     * the host is looking at.
     */
    private void closeIfUntouched(EditorBuffer b) {
        if (openedForGuests.remove(b)) {
            closeUntouched(b);
        }
    }

    private void closeUntouched(EditorBuffer b) {
        if (b.isDirty() || b == mc.activeBuffer()) {
            return;
        }
        var tab = mc.tabFor(b);
        if (tab != null && !mc.pinned.contains(tab)) {
            mc.closeTab(tab);
        }
    }

    // ---- sharing a buffer -----------------------------------------------------------------------------------------

    /** Shares {@code b} as {@code doc}; its endpoint, or null when it cannot be shared. */
    private @Nullable HostEndpoint shareBuffer(String doc, EditorBuffer b) {
        BufferCollab side = BufferCollab.of(b);
        if (side != null) {
            return buffers.get(doc) == b ? side.hostEndpoint() : null; // in another session: not twice
        }
        if (BufferCollab.cannotShare(b) != null) {
            return null;
        }
        side = BufferCollab.host(b, doc, hostName, System::currentTimeMillis);
        side.onPeers(sel -> owner.peersMoved(b, sel));
        buffers.put(doc, b);
        CollabCoordinator.hosted(b, this);
        ChangeListener<Boolean> dirty = (o, was, is) -> share.dirty(doc, b.isDirty());
        b.dirtyProperty().addListener(dirty);
        dirtyWatch.put(b, dirty);
        side.onEnded(() -> {
            buffers.remove(doc, b);
            openedForGuests.remove(b);
            ChangeListener<Boolean> l = dirtyWatch.remove(b);
            if (l != null) {
                b.dirtyProperty().removeListener(l);
            }
            CollabCoordinator.unhosted(b);
            share.closed(doc);
            if (doc.equals(singleDoc) && !session.isStopped()) {
                session.stop(); // a shared file's tab closed: nothing is left to share
                closeRelay();
            }
            changed.run();
        });
        HostEndpoint endpoint = side.hostEndpoint();
        if (endpoint != null) {
            share.shared(doc, endpoint);
            share.dirty(doc, b.isDirty());
            // The guests ask this window's language server about it, and hear its problems (phase 3c) — at once,
            // though a file a guest opened is a background tab here, which would otherwise wait to be shown.
            mc.lspCoordinator.syncShared(b);
            Path lspPath = mc.lspCoordinator.lspPath(b);
            if (lspPath != null) {
                endpoint.setLanguage(new CollabLanguage.Host(mc.lspManager, lspPath, side.area(), rules, libraries));
                side.onEnded(mc.lspManager.watchDiagnostics(lspPath, d -> endpoint.languageChanged()));
            }
        }
        Platform.runLater(changed); // its tab's dots: who asked for it may be in it already
        return endpoint;
    }

    /** The guests' requests, answered on the FX thread. */
    private final class Files implements HostShare.Files {

        @Override
        public void list(String dir, Consumer<SessionMessage.Listing> answer) {
            CollabShareRules r = rules;
            if (r == null) {
                answer.accept(new SessionMessage.Listing(dir, List.of(), SessionMessage.REFUSED_NOT_SHARED));
                return;
            }
            Thread.ofVirtual().name("collab-list").start(() -> {
                SessionMessage.Listing listing;
                try {
                    List<SessionMessage.Entry> entries = r.list(dir);
                    listing = entries == null
                            ? new SessionMessage.Listing(dir, List.of(), SessionMessage.REFUSED_NOT_SHARED)
                            : new SessionMessage.Listing(dir, entries, null);
                    if (entries != null) {
                        watch(dir);
                    }
                } catch (IOException | RuntimeException e) {
                    listing = new SessionMessage.Listing(dir, List.of(), SessionMessage.REFUSED_MISSING);
                }
                SessionMessage.Listing done = listing;
                Platform.runLater(() -> answer.accept(done));
            });
        }

        @Override
        public void open(String doc, Consumer<HostShare.Opened> answer) {
            CollabShareRules r = rules;
            if (r == null) {
                answer.accept(HostShare.Opened.refused(SessionMessage.REFUSED_NOT_SHARED));
                return;
            }
            Thread.ofVirtual().name("collab-open").start(() -> {
                @Nullable Path file;
                try {
                    file = r.resolve(doc, false);
                } catch (RuntimeException e) { // whatever goes wrong, the guest hears an answer, or waits for ever
                    LOG.log(Level.FINE, "Cannot open " + doc + " for a guest: " + e.getMessage());
                    file = null;
                }
                Path found = file;
                Platform.runLater(() -> {
                    if (session.isStopped()) {
                        answer.accept(HostShare.Opened.refused(SessionMessage.REFUSED_CLOSED));
                    } else if (found == null) {
                        answer.accept(HostShare.Opened.refused(SessionMessage.REFUSED_NOT_SHARED));
                    } else {
                        EditorBuffer open = mc.openBufferFor(found);
                        if (open != null) {
                            openedOnceLoaded(doc, open, answer, true);
                        } else {
                            mc.openBackgroundBufferAsync(found, b -> {
                                if (b != null && !session.isStopped()) {
                                    openedForGuests.add(b);
                                }
                                openedOnceLoaded(doc, b, answer, true);
                            });
                        }
                    }
                });
            });
        }

        /**
         * Answers with {@code b} shared as {@code doc} — once its text is in. A tab the host is opening right now is
         * an empty read-only shell until its read lands (following the host to a file they just opened asks for it
         * then), so the answer waits for the load rather than refusing it; a load that ends without the text is a
         * refusal then.
         */
        private void openedOnceLoaded(
                String doc, @Nullable EditorBuffer b, Consumer<HostShare.Opened> answer, boolean mayWait) {
            if (b != null && b.isLoading() && mayWait && !session.isStopped()) {
                mc.fileWorkflows.afterBufferSettles(b, () -> openedOnceLoaded(doc, b, answer, false));
                return;
            }
            answer.accept(opened(doc, b));
        }

        private HostShare.Opened opened(String doc, @Nullable EditorBuffer b) {
            HostEndpoint e = b == null || session.isStopped() ? null : shareBuffer(doc, b);
            return e == null ? HostShare.Opened.refused(SessionMessage.REFUSED_CANNOT) : HostShare.Opened.of(e);
        }

        @Override
        public void save(String doc, Consumer<Boolean> done) {
            EditorBuffer b = buffers.get(doc);
            if (b == null) {
                done.accept(false);
                return;
            }
            mc.fileWorkflows.saveThen(b, done::accept);
        }

        @Override
        public void unused(String doc) {
            EditorBuffer b = buffers.get(doc);
            if (b != null) {
                closeIfUntouched(b);
            }
        }

        @Override
        public void saveRefused(String peer, String doc) {
            mc.setStatus(Messages.tr("collab.host.saveRefused", peer, doc));
        }
    }

    // ---- watching listed folders ----------------------------------------------------------------------------------

    /** Watches folder {@code dir} for files coming and going (a local project only). Off the FX thread. */
    private void watch(String dir) {
        CollabShareRules r = rules;
        if (r == null || !Vfs.isLocal(r.root()) || watched.containsValue(dir) || session.isStopped()) {
            return;
        }
        try {
            WatchService ws;
            synchronized (this) {
                ws = watcher;
                if (ws == null) {
                    ws = WatchServices.open();
                    watcher = ws;
                    WatchService loop = ws;
                    Thread.ofVirtual().name("collab-watch").start(() -> watchLoop(loop));
                }
            }
            Path p = dir.isEmpty() ? r.root() : r.root().resolve(dir);
            WatchKey key = WatchServices.register(
                    p, ws, StandardWatchEventKinds.ENTRY_CREATE, StandardWatchEventKinds.ENTRY_DELETE);
            watched.put(key, dir);
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.FINE, "Not watching " + dir + ": " + e.getMessage());
        }
    }

    private void watchLoop(WatchService ws) {
        try {
            while (true) {
                WatchKey key = ws.take();
                String dir = watched.get(key);
                key.pollEvents();
                if (!key.reset()) {
                    watched.remove(key);
                }
                if (dir != null) {
                    Platform.runLater(() -> {
                        pendingChanges.add(dir);
                        settle.playFromStart();
                    });
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ClosedWatchServiceException done) {
            // stopped sharing
        }
    }

    private void flushChanges() {
        for (String dir : List.copyOf(pendingChanges)) {
            share.changed(dir);
        }
        pendingChanges.clear();
    }

    private synchronized void closeWatcher() {
        settle.stop();
        WatchService ws = watcher;
        watcher = null;
        watched.clear();
        if (ws != null) {
            try {
                ws.close();
            } catch (IOException e) {
                LOG.log(Level.FINE, "Closing the collaboration watcher: " + e.getMessage());
            }
        }
    }
}
