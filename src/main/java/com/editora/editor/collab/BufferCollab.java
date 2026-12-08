package com.editora.editor.collab;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.LongSupplier;

import javafx.application.Platform;
import javafx.beans.value.ChangeListener;

import com.editora.collab.CollabLink;
import com.editora.collab.DocumentPort;
import com.editora.collab.Frames;
import com.editora.collab.GuestEndpoint;
import com.editora.collab.HostEndpoint;
import com.editora.collab.Selection;
import com.editora.collab.TextOp;
import com.editora.editor.EditorBuffer;
import com.editora.editor.minimap.Minimap;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.MultiChangeBuilder;
import org.fxmisc.richtext.model.PlainTextChange;
import org.fxmisc.richtext.model.TwoDimensional.Bias;
import org.jspecify.annotations.Nullable;
import org.reactfx.Subscription;

/**
 * One buffer taking part in a live-collaboration session, as the host or as a guest: the editor's half of the
 * {@link DocumentPort}.
 *
 * <ul>
 *   <li>Each batch of local changes ({@code multiPlainChanges}: one per typed key, multi-caret edit, format…)
 *       becomes one {@link TextOp}, recorded for this person's own undo and sent to the endpoint with the carets
 *       after it.
 *   <li>A remote edit is applied as one multi-change, never with {@code replaceText} — that throws the caret to the
 *       edit; the multi-change carries carets, selections and the viewport along (phase-0 spike). A caret with no
 *       selection that an insert landed on is collapsed again past it: the multi-change would select the inserted
 *       text, and the next key would replace it.
 *   <li>The area's undo manager is a {@link CollabUndoManager} for the session; the editor's own (empty) comes back
 *       when the session ends.
 *   <li>Other people's carets and their fresh text are drawn by a {@link PresenceOverlay}.
 * </ul>
 *
 * <p>No listener of this class exists on a buffer that is not shared. FX thread only.
 */
public final class BufferCollab implements DocumentPort {

    /** Undo groups kept per person, as the editor's own history keeps ({@code BufferUndo.UNDO_HISTORY}). */
    private static final int UNDO_CAPACITY = 300;
    /** Guest edits the host remembers for a guest whose edit is in flight. */
    private static final int HOST_LOG = 10_000;

    private static final Map<EditorBuffer, BufferCollab> SESSIONS = new WeakHashMap<>();

    /** The most separate stretches of attributed text kept; the oldest go first (each edit carries them all). */
    static final int MAX_AUTHORED = 2_000;

    /** A message key saying why {@code buffer} cannot be shared, or null when it can. */
    public static @Nullable String cannotShare(EditorBuffer buffer) {
        if (buffer.encryption().isEncrypted()) {
            return "collab.cannot.encrypted";
        }
        if (buffer.isLargeFile() || tooLargeToSend(buffer.getArea().getLength(), buffer.getArea()::getText)) {
            return "collab.cannot.large";
        }
        if (buffer.isNarrowed() || buffer.isLogFiltered()) {
            return "collab.cannot.partial";
        }
        if (!buffer.isEditable() || buffer.isReadOnly()) {
            return "collab.cannot.readOnly";
        }
        return null;
    }

    /**
     * Whether a document of {@code length} characters, {@code text}, is too large to share: its snapshot would take
     * more than {@link Frames#MAX_SHARED_BYTES} (12 million CJK characters are 36 MB of UTF-8, past a frame, though
     * not a large file by its character count). Measured only when its length says it might be.
     */
    static boolean tooLargeToSend(int length, java.util.function.Supplier<String> text) {
        return (long) length * 6 > Frames.MAX_SHARED_BYTES && Frames.jsonLength(text.get()) > Frames.MAX_SHARED_BYTES;
    }

    /** The session {@code buffer} is in, or null. */
    public static @Nullable BufferCollab of(EditorBuffer buffer) {
        return SESSIONS.get(buffer);
    }

    /** Shares {@code buffer} as its host, known to guests as {@code self}. */
    public static BufferCollab host(EditorBuffer buffer, String doc, String self, LongSupplier clock) {
        BufferCollab c = new BufferCollab(buffer, clock);
        c.hostEnd = new HostEndpoint(doc, self, c, HOST_LOG);
        c.start();
        return c;
    }

    /**
     * Makes {@code buffer} a guest's copy of the host's {@code doc} over {@code link}. It cannot be edited until the
     * document arrives (it shows as loading).
     */
    public static BufferCollab guest(
            EditorBuffer buffer, String doc, String self, CollabLink link, LongSupplier clock) {
        return guest(buffer, doc, self, link, clock, false);
    }

    /**
     * As above; a {@code resumable} guest (one on the network) keeps its copy and unsent edits through a dropped
     * connection, read-only, until the session layer {@linkplain GuestEndpoint#resume resumes} or abandons it.
     */
    public static BufferCollab guest(
            EditorBuffer buffer, String doc, String self, CollabLink link, LongSupplier clock, boolean resumable) {
        BufferCollab c = new BufferCollab(buffer, clock);
        buffer.setLoading(true); // not editable, no banner, until the document arrives
        buffer.setSessionCopy(true); // the host saves it: never unsaved here while the session lasts
        c.start();
        c.guestEnd = new GuestEndpoint(doc, self, c, link, resumable);
        return c;
    }

    private final EditorBuffer buffer;
    private final CodeArea area;
    private final LongSupplier clock;
    private final CollabUndoManager undo;
    private final PresenceOverlay overlay;
    private @Nullable HostEndpoint hostEnd;
    private @Nullable GuestEndpoint guestEnd;
    private @Nullable Subscription changes;
    private final ChangeListener<Integer> caretMoved = (o, a, b) -> caretMoved();
    private Map<String, Selection> peers = Map.of();
    private final Map<String, Long> activeAt = new HashMap<>();

    /** The AI agent making the edits now (set around them, {@link #byAgent}), or null for the person. */
    private @Nullable String agent;

    private List<PresenceOverlay.Wash> washes = new ArrayList<>();
    /** Text the others changed this session, by colour, kept through every edit: the overlay's line bars. */
    private List<PresenceOverlay.Wash> authored = new ArrayList<>();

    private final List<Runnable> onEnded = new ArrayList<>();
    private final List<Runnable> onDisconnected = new ArrayList<>();
    private final List<Runnable> onReconnected = new ArrayList<>();
    private final List<java.util.function.BiConsumer<String, String>> onUnsentLost = new ArrayList<>();
    private final List<java.util.function.Consumer<Map<String, Selection>>> onPeers = new ArrayList<>();
    private boolean applying;
    private boolean presencePending;
    private boolean closed;
    /** A guest's copy: whether the host's copy has unsaved changes (shown on the tab as the copy's own would be). */
    private boolean hostDirty;
    /** The colours of the people looking at this file now, for the tab's dots. */
    private List<Integer> present = List.of();
    /** What Save does for a guest's copy (asks the host to save), or null: the editor's own Save. */
    private @Nullable Runnable saver;

    private BufferCollab(EditorBuffer buffer, LongSupplier clock) {
        if (SESSIONS.containsKey(buffer)) {
            throw new IllegalStateException("already shared");
        }
        this.buffer = buffer;
        this.area = buffer.getArea();
        this.clock = clock;
        this.undo = new CollabUndoManager(UNDO_CAPACITY, area::getText, this::applyUndo, clock);
        this.overlay = new PresenceOverlay(area, clock);
    }

    private void start() {
        SESSIONS.put(buffer, this);
        buffer.useUndoManager(undo);
        buffer.attachPresenceOverlay(overlay);
        changes = area.multiPlainChanges().subscribe(this::localBatch);
        area.caretPositionProperty().addListener(caretMoved);
        area.anchorProperty().addListener(caretMoved);
        buffer.onDispose(this::close);
    }

    public @Nullable HostEndpoint hostEndpoint() {
        return hostEnd;
    }

    public @Nullable GuestEndpoint guestEndpoint() {
        return guestEnd;
    }

    public CollabUndoManager undoManager() {
        return undo;
    }

    public PresenceOverlay overlay() {
        return overlay;
    }

    /** The other participants' selections, as drawn. */
    public Map<String, Selection> peers() {
        return peers;
    }

    public boolean isClosed() {
        return closed;
    }

    private java.util.function.@Nullable BiConsumer<String, GuestEndpoint.Positions> onLanguage;

    /** A guest's: what the host's language server says about the document, handed to {@code r} (FX thread). */
    public void onLanguage(java.util.function.BiConsumer<String, GuestEndpoint.Positions> r) {
        onLanguage = r;
    }

    @Override
    public void language(String state, GuestEndpoint.Positions positions) {
        var l = onLanguage;
        if (l != null) {
            l.accept(state, positions);
        }
    }

    /** The text area whose text is the shared document. */
    public CodeArea area() {
        return area;
    }

    /** Runs {@code r} once when the session ends for this buffer, however it ends. */
    public void onEnded(Runnable r) {
        onEnded.add(r);
    }

    /**
     * Runs {@code r} with the document now and as it was before, when the host's copy replaced this guest's while
     * edits made here had not reached it (so they can be shown and taken back).
     */
    public void onUnsentEditsLost(java.util.function.BiConsumer<String, String> r) {
        onUnsentLost.add(r);
    }

    /** Runs {@code r} each time a guest's connection drops (the session layer then tries to reconnect). */
    public void onDisconnected(Runnable r) {
        onDisconnected.add(r);
    }

    /** Runs {@code r} each time a guest is back in step after a drop. */
    public void onReconnected(Runnable r) {
        onReconnected.add(r);
    }

    /** Runs {@code r} with the other participants' selections each time any of them changes. */
    public void onPeers(java.util.function.Consumer<Map<String, Selection>> r) {
        onPeers.add(r);
    }

    /** A guest's copy: whether the host's copy has unsaved changes. */
    public boolean hostDirty() {
        return hostDirty;
    }

    public void setHostDirty(boolean dirty) {
        hostDirty = dirty;
    }

    /** The colours ({@link PresenceOverlay#laneOf}) of the people looking at this file now. */
    public List<Integer> present() {
        return present;
    }

    public void setPresent(List<Integer> lanes) {
        present = List.copyOf(lanes);
    }

    /** What Save does for this buffer instead of writing it, or null (a guest's copy asks the host). */
    public @Nullable Runnable saver() {
        return closed ? null : saver;
    }

    public void setSaver(@Nullable Runnable saver) {
        this.saver = saver;
    }

    /** Leaves the session (a host stops sharing: every guest is ended). */
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        SESSIONS.remove(buffer);
        if (hostEnd != null) {
            hostEnd.close();
        }
        if (guestEnd != null) {
            guestEnd.close();
        }
        if (changes != null) {
            changes.unsubscribe();
        }
        area.caretPositionProperty().removeListener(caretMoved);
        area.anchorProperty().removeListener(caretMoved);
        overlay.dispose();
        buffer.detachOverlay(overlay);
        buffer.setPeerMarks(List.of());
        if (!buffer.isDisposed()) {
            buffer.restoreUndoHistory();
            if (hostEnd == null) {
                buffer.setLoading(false);
                buffer.setSessionCopy(false); // the text is this person's own now: unsaved, like any new buffer
            }
        }
        for (Runnable r : List.copyOf(onEnded)) {
            r.run();
        }
    }

    // ---- local edits and carets -------------------------------------------------------------------------

    private void localBatch(List<PlainTextChange> batch) {
        if (applying || closed) {
            return;
        }
        if (buffer.isNarrowed() || buffer.isLogFiltered()) {
            close(); // the area now holds part of the document: what it shows is no longer the shared text
            return;
        }
        List<TextOp.Replacement> replacements = new ArrayList<>(batch.size());
        int lengthBefore = area.getLength();
        for (PlainTextChange c : batch) {
            replacements.add(new TextOp.Replacement(c.getPosition(), c.getRemoved(), c.getInserted()));
            lengthBefore -= c.getInserted().length() - c.getRemoved().length();
        }
        TextOp op = TextOp.fromReplacements(lengthBefore, replacements);
        if (op.isNoop()) {
            return;
        }
        if (!undo.isPerformingAction()) {
            undo.recordInverse(TextOp.inverseOf(lengthBefore, replacements));
        }
        washes = moved(washes, op);
        authored = moved(authored, op);
        String by = agent;
        // An agent's caret is where its edit ended, not the person's; the person's own caret stays theirs.
        Selection after = by == null ? selection() : agentCaret(op);
        if (hostEnd != null) {
            hostEnd.localEdit(op, after, by);
        } else if (guestEnd != null) {
            guestEnd.localEdit(op, after, by);
        }
        if (by != null) {
            String name = com.editora.collab.AgentNames.clean(by);
            String owner = hostEnd != null ? hostEnd.self() : guestEnd != null ? guestEnd.self() : null;
            if (name != null && owner != null) {
                tint(op, com.editora.collab.AgentNames.of(name, owner)); // here too, as the others see it
            }
        }
        repaint();
    }

    /** Where an agent's edit left its caret: after the last text it put in, else where it took text out. */
    private static Selection agentCaret(TextOp op) {
        List<int[]> inserted = op.insertedRanges();
        return Selection.caret(inserted.isEmpty() ? op.firstChange() : inserted.getLast()[1]);
    }

    /** Washes and attributes the text {@code op} put in to {@code peer}, as {@link #applyRemote} does. */
    private void tint(TextOp op, String peer) {
        long now = clock.getAsLong();
        for (int[] r : op.insertedRanges()) {
            PresenceOverlay.Wash fresh = new PresenceOverlay.Wash(r[0], r[1], PresenceOverlay.laneOf(peer), now);
            washes = joined(washes, fresh);
            authored = joined(authored, fresh);
        }
        if (authored.size() > MAX_AUTHORED) {
            authored = new ArrayList<>(authored.subList(authored.size() - MAX_AUTHORED, authored.size()));
        }
        activeAt.put(peer, now);
    }

    /**
     * Runs {@code edit} — an AI agent's change to {@code buffer} (an MCP tool's, an accepted proposal) — as agent
     * {@code agent}'s: if the buffer is in a live session, the others see the edit as the agent's, a participant of
     * its own, and so does this person. A buffer in no session is simply edited. FX thread.
     */
    public static void byAgent(EditorBuffer buffer, @Nullable String agent, Runnable edit) {
        BufferCollab side = of(buffer);
        if (side == null || agent == null || agent.isBlank()) {
            edit.run();
            return;
        }
        String before = side.agent;
        side.agent = agent;
        try {
            edit.run();
        } finally {
            side.agent = before;
        }
    }

    private void caretMoved() {
        if (applying || closed || presencePending) {
            return;
        }
        presencePending = true;
        Platform.runLater(() -> {
            presencePending = false;
            if (closed) {
                return;
            }
            Selection now = selection();
            if (hostEnd != null) {
                hostEnd.localPresence(now);
            } else if (guestEnd != null) {
                guestEnd.localPresence(now);
            }
        });
    }

    /** Every caret here, the primary first. */
    private Selection selection() {
        List<Selection.Range> ranges = new ArrayList<>();
        for (int[] s : buffer.caretSelections()) {
            ranges.add(new Selection.Range(s[0], s[1]));
        }
        return new Selection(ranges.isEmpty() ? List.of(new Selection.Range(0, 0)) : ranges);
    }

    /** An undo or redo: applied like a remote edit (carets stay), then the caret goes to it, as Undo does. */
    private void applyUndo(TextOp op) {
        apply(op);
        int at = op.firstChange();
        List<int[]> inserted = op.insertedRanges();
        if (!inserted.isEmpty()) {
            at = inserted.getFirst()[1];
        }
        if (at >= 0) {
            area.moveTo(Math.min(at, area.getLength()));
            area.requestFollowCaret();
        }
    }

    /** Applies {@code op} as one multi-change, bottom-up, so every replacement's range is still where it was. */
    private void apply(TextOp op) {
        List<TextOp.Splice> splices = op.toSplices();
        if (splices.isEmpty()) {
            return;
        }
        MultiChangeBuilder<?, ?, ?> change = area.createMultiChange(splices.size());
        for (TextOp.Splice s : splices) {
            change.replaceTextAbsolutely(s.start(), s.end(), s.text());
        }
        change.commit();
    }

    // ---- DocumentPort ---------------------------------------------------------------------------------------

    @Override
    public String text() {
        return area.getText();
    }

    @Override
    public int length() {
        return area.getLength(); // per remote edit: never build the whole text for it
    }

    @Override
    public void applyRemote(TextOp op, String peer) {
        int caret = area.getCaretPosition();
        boolean collapsed = area.getAnchor() == caret;
        applying = true;
        undo.applyingRemote(true);
        try {
            apply(op);
            // The multi-change moves the primary caret past text inserted exactly at it but leaves its anchor: that
            // would select the other person's text, and the next key would replace it. (Extra carets move whole.)
            if (collapsed && area.getAnchor() != area.getCaretPosition()) {
                int at = op.transformPosition(caret, true);
                area.selectRange(at, at);
            }
        } finally {
            undo.applyingRemote(false);
            applying = false;
        }
        undo.rebase(op);
        long now = clock.getAsLong();
        washes = moved(washes, op);
        authored = moved(authored, op);
        for (int[] r : op.insertedRanges()) {
            PresenceOverlay.Wash fresh = new PresenceOverlay.Wash(r[0], r[1], PresenceOverlay.laneOf(peer), now);
            washes = joined(washes, fresh);
            authored = joined(authored, fresh);
        }
        if (authored.size() > MAX_AUTHORED) {
            authored = new ArrayList<>(authored.subList(authored.size() - MAX_AUTHORED, authored.size()));
        }
        activeAt.put(peer, now);
        repaint();
    }

    @Override
    public void reset(String text) {
        applying = true;
        undo.applyingRemote(true);
        try {
            if (!area.getText().equals(text)) {
                area.replaceText(0, area.getLength(), text);
                area.moveTo(0);
            }
        } finally {
            undo.applyingRemote(false);
            applying = false;
        }
        undo.forgetHistory();
        washes = new ArrayList<>();
        authored = new ArrayList<>();
        if (hostEnd == null) {
            buffer.setLoading(false);
        }
        repaint();
        List<Runnable> started = List.copyOf(onStarted);
        onStarted.clear();
        started.forEach(Runnable::run);
    }

    private final List<Runnable> onStarted = new ArrayList<>();

    /** A guest's: runs {@code r} once the host's text is here — now if it is, else when it arrives. */
    public void whenStarted(Runnable r) {
        GuestEndpoint g = guestEnd;
        if (g != null && g.hasDocument()) {
            r.run();
        } else {
            onStarted.add(r);
        }
    }

    @Override
    public void peers(Map<String, Selection> selections) {
        long now = clock.getAsLong();
        for (var e : selections.entrySet()) {
            if (!e.getValue().equals(peers.get(e.getKey()))) {
                activeAt.put(e.getKey(), now);
            }
        }
        activeAt.keySet().retainAll(selections.keySet());
        peers = selections;
        repaint();
        for (var r : List.copyOf(onPeers)) {
            r.accept(selections);
        }
    }

    @Override
    public void ended() {
        close();
    }

    @Override
    public void unsentEditsLost(String yours) {
        String now = area.getText();
        for (var r : List.copyOf(onUnsentLost)) {
            r.accept(now, yours);
        }
    }

    @Override
    public void disconnected() {
        buffer.setLoading(true); // nothing typed while the connection is down: it could not be ordered
        repaint();
        for (Runnable r : List.copyOf(onDisconnected)) {
            r.run();
        }
    }

    @Override
    public void reconnected() {
        buffer.setLoading(false);
        for (Runnable r : List.copyOf(onReconnected)) {
            r.run();
        }
    }

    @Override
    public void outOfStep() {
        buffer.setLoading(true); // until the host's fresh copy arrives
    }

    // ---- drawing -------------------------------------------------------------------------------------------

    private void repaint() {
        if (closed) {
            return;
        }
        List<PresenceOverlay.Peer> drawn = new ArrayList<>(peers.size());
        int length = area.getLength();
        peers.forEach((name, sel) -> {
            if (sel.fits(length)) {
                drawn.add(new PresenceOverlay.Peer(
                        name, PresenceOverlay.laneOf(name), sel, activeAt.getOrDefault(name, 0L)));
            }
        });
        long now = clock.getAsLong();
        washes.removeIf(w -> now - w.bornAt() >= PresenceOverlay.washMillis());
        overlay.show(drawn, washes, authored);
        List<Minimap.PeerMark> marks = new ArrayList<>(drawn.size());
        for (PresenceOverlay.Peer peer : drawn) {
            int head = peer.selection().ranges().getFirst().head();
            marks.add(new Minimap.PeerMark(
                    area.offsetToPosition(head, Bias.Forward).getMajor(), overlay.laneColor(peer.lane())));
        }
        buffer.setPeerMarks(marks);
    }

    /**
     * {@code washes} with {@code fresh} added: a wash of the same colour that it touches is taken into it, so a word
     * typed letter by letter is one wash, fading from its last letter.
     */
    static List<PresenceOverlay.Wash> joined(List<PresenceOverlay.Wash> washes, PresenceOverlay.Wash fresh) {
        List<PresenceOverlay.Wash> out = new ArrayList<>(washes.size() + 1);
        int start = fresh.start();
        int end = fresh.end();
        for (PresenceOverlay.Wash w : washes) {
            if (w.lane() == fresh.lane() && w.end() >= start && w.start() <= end) {
                start = Math.min(start, w.start());
                end = Math.max(end, w.end());
            } else {
                out.add(w);
            }
        }
        out.add(new PresenceOverlay.Wash(start, end, fresh.lane(), fresh.bornAt()));
        return out;
    }

    /** {@code washes} carried through {@code op}; one whose text is gone is dropped. */
    private static List<PresenceOverlay.Wash> moved(List<PresenceOverlay.Wash> washes, TextOp op) {
        List<PresenceOverlay.Wash> out = new ArrayList<>(washes.size());
        for (PresenceOverlay.Wash w : washes) {
            if (w.end() > op.baseLength()) {
                continue;
            }
            int start = op.transformPosition(w.start(), true);
            int end = op.transformPosition(w.end(), false);
            if (end > start) {
                out.add(new PresenceOverlay.Wash(start, end, w.lane(), w.bornAt()));
            }
        }
        return out;
    }
}
