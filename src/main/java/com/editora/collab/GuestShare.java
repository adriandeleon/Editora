package com.editora.collab;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.jspecify.annotations.Nullable;

/**
 * A guest's side of a shared project (or of one shared file): the connection to the host, split by a
 * {@link LinkMux} into one channel per document open here, and a {@link GuestEndpoint} for each. The guest's editor
 * opens and closes documents, lists folders, asks the host to save, and says which file it is looking at; it hears
 * back through {@link Listener}.
 *
 * <p>A dropped connection leaves every document's copy waiting ({@link Listener#disconnected}); {@link #resume}
 * takes each one back on the new connection — it says which revision it has and is replayed what it missed — and
 * {@link #abandon} gives up. The session is over when the host says so ({@link SessionMessage.Bye}) or the guest
 * {@link #leave}s.
 *
 * <p>Single-threaded: driven from the owner thread (the FX thread), which the connection delivers on.
 */
public final class GuestShare implements Resumable {

    private static final Logger LOG = Logger.getLogger(GuestShare.class.getName());

    /** Makes this guest's copy of a document: the editor's buffer and its endpoint, on {@code channel}. */
    @FunctionalInterface
    public interface Docs {
        GuestEndpoint opened(String doc, CollabLink channel);
    }

    /** What the guest's editor hears from the session, on the owner thread. */
    public interface Listener {
        default void listing(SessionMessage.Listing listing) {}

        default void changed(String dir) {}

        /** A request about {@code doc} was refused (its copy, if any, has ended). */
        default void refused(String doc, String reason) {}

        default void state(String doc, boolean dirty) {}

        default void people(List<SessionMessage.Who> people) {}

        default void disconnected() {}

        default void reconnected() {}

        default void ended() {}
    }

    private final String self;
    private final boolean viewer;
    private final @Nullable String project;
    private final Docs factory;
    private final Listener listener;
    private final Map<String, GuestEndpoint> docs = new LinkedHashMap<>();
    private final Map<String, Boolean> dirty = new HashMap<>();
    private List<SessionMessage.Who> people = List.of();
    private LinkMux mux;
    private @Nullable String focus;
    private boolean disconnected;
    private boolean ended;
    private boolean hostEnded;

    public GuestShare(
            String self, boolean viewer, @Nullable String project, CollabLink link, Docs factory, Listener listener) {
        this.self = self;
        this.viewer = viewer;
        this.project = project;
        this.factory = factory;
        this.listener = listener;
        this.mux = attach(link);
        mux.start(); // after mux is set: frames already here are delivered now, and only to the current mux
    }

    /** This guest's name in the session. */
    public String self() {
        return self;
    }

    public boolean isViewer() {
        return viewer;
    }

    /** The shared project's name, or null when the host shares one file. */
    public @Nullable String project() {
        return project;
    }

    @Override
    public boolean isEnded() {
        return ended;
    }

    public boolean isDisconnected() {
        return disconnected;
    }

    /** Everyone in the session, as the host last said. */
    public List<SessionMessage.Who> people() {
        return people;
    }

    /** Whether the host's copy of {@code doc} has unsaved changes, as it last said. */
    public boolean isDirty(String doc) {
        return Boolean.TRUE.equals(dirty.get(doc));
    }

    /** This guest's copy of {@code doc}, if it has one still going. */
    public @Nullable GuestEndpoint document(String doc) {
        GuestEndpoint e = docs.get(doc);
        if (e != null && e.isEnded()) {
            docs.remove(doc);
            return null;
        }
        return e;
    }

    /** The documents open here. */
    public List<String> documents() {
        docs.values().removeIf(GuestEndpoint::isEnded);
        return List.copyOf(docs.keySet());
    }

    /**
     * Opens {@code doc}: its copy is made now and fills in when the host sends the text. Returns the copy already
     * open, or null while the connection is down or the session is over.
     */
    public @Nullable GuestEndpoint open(String doc) {
        GuestEndpoint e = document(doc);
        if (e != null) {
            return e;
        }
        if (ended || disconnected) {
            return null;
        }
        e = factory.opened(doc, mux.channel(doc));
        docs.put(doc, e);
        mux.send(new SessionMessage.Open(doc));
        return e;
    }

    /** This guest closed its copy of {@code doc}. */
    public void close(String doc) {
        GuestEndpoint e = docs.remove(doc);
        dirty.remove(doc);
        if (e != null) {
            e.close();
        }
    }

    /** Asks for what is in folder {@code dir}; the answer comes to {@link Listener#listing}. */
    public void list(String dir) {
        if (!ended && !disconnected) {
            mux.send(new SessionMessage.ListDir(dir));
        }
    }

    /** Asks the host to save {@code doc}. */
    public void save(String doc) {
        if (!ended && !disconnected && docs.containsKey(doc)) {
            mux.send(new SessionMessage.Save(doc));
        }
    }

    /** The shared file this guest is looking at now, or none. */
    public void focus(@Nullable String doc) {
        if (Objects.equals(doc, focus)) {
            return;
        }
        focus = doc;
        if (!ended && !disconnected) {
            mux.send(new SessionMessage.Focus(doc));
        }
    }

    /** Leaves the session. */
    public void leave() {
        if (ended) {
            return;
        }
        for (GuestEndpoint e : List.copyOf(docs.values())) {
            e.close();
        }
        mux.close();
        end();
    }

    @Override
    public void resume(CollabLink link) {
        if (ended || !disconnected) {
            throw new IllegalStateException("not waiting to resume");
        }
        mux = attach(link);
        disconnected = false;
        for (Map.Entry<String, GuestEndpoint> d : List.copyOf(docs.entrySet())) {
            GuestEndpoint e = d.getValue();
            if (e.isEnded()) {
                docs.remove(d.getKey());
            } else if (e.isDisconnected()) {
                e.resume(mux.channel(d.getKey()));
            }
        }
        mux.start(); // once the documents' channels are back: what already arrived for them goes to them
        if (focus != null) {
            mux.send(new SessionMessage.Focus(focus));
        }
        listener.reconnected();
    }

    @Override
    public void abandon() {
        if (!disconnected) {
            return;
        }
        for (GuestEndpoint e : List.copyOf(docs.values())) {
            e.abandon();
        }
        end();
    }

    private LinkMux attach(CollabLink link) {
        LinkMux m = new LinkMux(link);
        m.onSession(msg -> {
            if (m == mux) {
                session(msg);
            }
        });
        m.onPart(doc -> {
            if (m == mux) {
                parted(doc);
            }
        });
        m.onClose(() -> {
            if (m == mux) {
                dropped();
            }
        });
        return m;
    }

    private void session(SessionMessage m) {
        if (ended) {
            return;
        }
        switch (m) {
            case SessionMessage.Listing l -> listener.listing(l);
            case SessionMessage.Changed c -> listener.changed(c.dir());
            case SessionMessage.Refused r -> {
                GuestEndpoint e = docs.get(r.doc());
                boolean dropsCopy = !SessionMessage.REFUSED_SAVE.equals(r.reason())
                        && !SessionMessage.REFUSED_VIEWER.equals(r.reason());
                if (e != null && dropsCopy) {
                    docs.remove(r.doc());
                    e.close();
                }
                listener.refused(r.doc(), r.reason());
            }
            case SessionMessage.State s -> {
                dirty.put(s.doc(), s.dirty());
                listener.state(s.doc(), s.dirty());
            }
            case SessionMessage.Participants p -> {
                people = p.people();
                listener.people(people);
            }
            case SessionMessage.Bye b -> {
                hostEnded = true;
                for (GuestEndpoint e : List.copyOf(docs.values())) {
                    e.close();
                }
                mux.close(); // → dropped() → end()
            }
            default -> {
                LOG.log(Level.WARNING, "Leaving: a host does not send " + m);
                mux.close();
            }
        }
    }

    /** The host closed {@code doc}'s channel without ending it (a protocol error there): ask for it again. */
    private void parted(String doc) {
        GuestEndpoint e = docs.get(doc);
        if (e != null && !e.isEnded() && e.isDisconnected() && mux.isOpen()) {
            e.resume(mux.channel(doc));
        }
    }

    private void dropped() {
        if (ended) {
            return;
        }
        if (hostEnded) {
            end();
            return;
        }
        disconnected = true;
        listener.disconnected();
    }

    private void end() {
        if (ended) {
            return;
        }
        ended = true;
        disconnected = false;
        listener.ended();
    }
}
