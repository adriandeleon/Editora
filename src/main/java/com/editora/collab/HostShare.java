package com.editora.collab;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.jspecify.annotations.Nullable;

/**
 * The host's side of a shared project (or of one shared file, a project of one): each guest's connection, split
 * by a {@link LinkMux} into one channel per document it has open, and a {@link HostEndpoint} per document anyone
 * has open. The host's editor answers the guests' requests through {@link Files} — the folders, opening a file
 * (which shares its buffer), saving one — and tells this share what changes on its side: a shared file closed,
 * its unsaved state, a folder's contents, the file the host is looking at.
 *
 * <p>A guest coming back after a dropped connection is not told which documents it had: it asks again for each
 * one on a fresh channel ({@link CollabMessage.Rejoin}, or {@link CollabMessage.Resync} for one it had no text
 * for yet), and is taken back into that document's endpoint if the host still shares it, or told it is closed.
 *
 * <p>A guest that sends what only a host sends is disconnected; a viewer asking to save is refused, and so is anyone
 * asking to save a file that runs code on the host ({@link #runsWhenSaved}). A guest may have at most
 * {@link #MAX_DOCS_PER_GUEST} documents open and {@link #MAX_PENDING_PER_GUEST} requests in the host's hands; more are
 * refused ({@link SessionMessage#REFUSED_LIMIT}).
 *
 * <p>Single-threaded: driven from the owner thread (the FX thread), which the connections deliver on.
 */
public final class HostShare {

    private static final Logger LOG = Logger.getLogger(HostShare.class.getName());

    /** A guest's request to open a file, answered: the document's endpoint, or why not. */
    public record Opened(
            @Nullable HostEndpoint endpoint, @Nullable String refused) {
        public static Opened of(HostEndpoint endpoint) {
            return new Opened(endpoint, null);
        }

        public static Opened refused(String reason) {
            return new Opened(null, reason);
        }
    }

    /** What the host's editor does for guests. Every answer comes back on the owner thread. */
    public interface Files {
        /** The shared entries of folder {@code dir} ("" is the root). */
        void list(String dir, Consumer<SessionMessage.Listing> answer);

        /** Opens {@code doc} on the host (a background tab) and shares it, or says why not. */
        void open(String doc, Consumer<Opened> answer);

        /** Saves {@code doc}, open and shared, as the host would; {@code done} hears whether it was saved. */
        void save(String doc, Consumer<Boolean> done);

        /**
         * Guest {@code peer} asked to save {@code doc}, which {@linkplain #runsWhenSaved runs code when saved}, and
         * was refused: the host may check the edits and save it themselves.
         */
        default void saveRefused(String peer, String doc) {}

        /**
         * No guest has {@code doc} open any more (the last one closed its copy, or sharing stopped): a background tab
         * opened only for guests may close.
         */
        default void unused(String doc) {}
    }

    /**
     * The most documents one guest may have open, or be waiting for, at once: a person reads a handful; a script
     * asking for every file would otherwise open a tab for each on the host.
     */
    public static final int MAX_DOCS_PER_GUEST = 64;

    /** The most folder listings and file opens one guest may have the host working on at once. */
    public static final int MAX_PENDING_PER_GUEST = 8;

    /** Folders whose files configure what runs on the host: Editora's own, VS Code's tasks and launches, Maven's. */
    private static final Set<String> RUNS_FOLDERS = Set.of(".editora", ".vscode", ".mvn");

    /**
     * Files a build tool, a language server's build import or the Run and Debug commands execute, or that say what
     * to execute: saving one may run its code on the host's machine (jdtls re-imports a saved {@code build.gradle},
     * which runs it).
     */
    private static final Set<String> RUNS_NAMES = Set.of(
            "build.gradle",
            "build.gradle.kts",
            "settings.gradle",
            "settings.gradle.kts",
            "init.gradle",
            "gradle.properties",
            "gradle-wrapper.properties",
            "gradlew",
            "gradlew.bat",
            "pom.xml",
            "mvnw",
            "mvnw.cmd",
            "package.json",
            "build.sbt",
            "build.sc",
            "cargo.toml",
            "build.rs",
            "deps.edn",
            "project.clj",
            "bb.edn",
            "mix.exs",
            "build.zig",
            "cmakelists.txt",
            "makefile",
            ".envrc");

    /**
     * Whether saving {@code doc} may run code on the host: a build script or wrapper, or a file in a folder of run
     * settings ({@code .editora}, {@code .vscode}, {@code .mvn}). A guest may edit these, but only the host saves
     * them. Letter case is ignored (on macOS and Windows {@code Build.Gradle} is {@code build.gradle}).
     */
    public static boolean runsWhenSaved(String doc) {
        String lower = doc.toLowerCase(java.util.Locale.ROOT);
        String[] names = lower.split("/", -1);
        for (int i = 0; i < names.length - 1; i++) {
            if (RUNS_FOLDERS.contains(names[i])) {
                return true;
            }
        }
        String name = names[names.length - 1];
        return RUNS_NAMES.contains(name)
                || name.endsWith(".gradle")
                || name.endsWith(".gradle.kts")
                || name.endsWith(".sbt");
    }

    /** A guest connected now. */
    private static final class Guest {
        final String peer;
        final LinkMux mux;
        final boolean viewer;

        @Nullable
        String focus;

        /** Its listings and opens the host is still working on. */
        int pending;

        Guest(String peer, LinkMux mux, boolean viewer) {
            this.peer = peer;
            this.mux = mux;
            this.viewer = viewer;
        }
    }

    private final String self;
    private final @Nullable String project;
    private final Files files;
    private final Map<String, Guest> guests = new LinkedHashMap<>();
    private final Map<String, HostEndpoint> docs = new LinkedHashMap<>();
    private final Map<String, Boolean> dirty = new HashMap<>();
    /** Guests waiting for a file the host is opening, by document. */
    private final Map<String, List<String>> opening = new HashMap<>();
    /** Folders some guest has listed: the ones worth watching. */
    private final Set<String> listed = new LinkedHashSet<>();

    private final List<Runnable> onChange = new ArrayList<>();
    private @Nullable String hostFocus;

    /** An AI agent working through someone's Editora: whose it is, and the file it last edited. */
    private record Agent(String owner, String doc) {}

    /** The AI agents that have edited a shared file, by their participant name. */
    private final Map<String, Agent> agents = new java.util.LinkedHashMap<>();

    private boolean stopped;

    /** Shares a project called {@code project} (null: a single file) as the host known to guests as {@code self}. */
    public HostShare(String self, @Nullable String project, Files files) {
        this.self = self;
        this.project = project;
        this.files = files;
    }

    public String self() {
        return self;
    }

    /** The shared project's name, or null when one file is shared. */
    public @Nullable String project() {
        return project;
    }

    public boolean isStopped() {
        return stopped;
    }

    /** Runs {@code r} whenever who is here, or who is in which file, changes. */
    public void onChange(Runnable r) {
        onChange.add(r);
    }

    /** Everyone here now, the host first. */
    public List<SessionMessage.Who> people() {
        List<SessionMessage.Who> all = new ArrayList<>(guests.size() + 1);
        all.add(new SessionMessage.Who(self, true, false, hostFocus));
        addAgents(all, self);
        for (Guest g : guests.values()) {
            all.add(new SessionMessage.Who(g.peer, false, g.viewer, g.focus));
            addAgents(all, g.peer);
        }
        return all.size() > SessionMessage.MAX_PARTICIPANTS ? all.subList(0, SessionMessage.MAX_PARTICIPANTS) : all;
    }

    private void addAgents(List<SessionMessage.Who> all, String owner) {
        agents.forEach((name, a) -> {
            if (a.owner().equals(owner)) {
                all.add(new SessionMessage.Who(name, false, false, a.doc(), owner));
            }
        });
    }

    /** AI agent {@code agent} of {@code owner} edited {@code doc}: it is a participant, in that file. */
    private void agentSeen(String owner, String agent, String doc) {
        if (stopped || (!owner.equals(self) && !guests.containsKey(owner))) {
            return;
        }
        Agent was = agents.put(agent, new Agent(owner, doc));
        if (was == null || !was.doc().equals(doc)) {
            peopleChanged();
        }
    }

    /** The documents shared now, by id. */
    public Map<String, HostEndpoint> documents() {
        return Map.copyOf(docs);
    }

    /** The endpoint of shared document {@code doc}, if it is shared. */
    public @Nullable HostEndpoint endpoint(String doc) {
        return docs.get(doc);
    }

    /** The folders guests have listed, so the host can watch them. */
    public Set<String> listedFolders() {
        return Set.copyOf(listed);
    }

    // ---- the host's side ------------------------------------------------------------------------------------------

    /** The host shares {@code doc} through {@code endpoint} (a file shared up front, or opened for a guest). */
    public void shared(String doc, HostEndpoint endpoint) {
        if (stopped) {
            endpoint.close();
            return;
        }
        endpoint.onMisbehaving(this::disconnect); // its whole connection, not just this document's channel
        endpoint.onAgent((owner, agent) -> agentSeen(owner, agent, doc));
        HostEndpoint old = docs.put(doc, endpoint);
        if (old != null && old != endpoint) {
            old.close();
        }
    }

    /** The host closed {@code doc}: every guest's copy of it ends. */
    public void closed(String doc) {
        HostEndpoint e = docs.remove(doc);
        dirty.remove(doc);
        if (e != null) {
            e.close();
        }
    }

    /** Whether the host's copy of {@code doc} has unsaved changes; guests with it open are told. */
    public void dirty(String doc, boolean isDirty) {
        if (!docs.containsKey(doc) || Boolean.valueOf(isDirty).equals(dirty.get(doc))) {
            return;
        }
        dirty.put(doc, isDirty);
        for (Guest g : guests.values()) {
            if (g.mux.has(doc)) {
                g.mux.send(new SessionMessage.State(doc, isDirty));
            }
        }
    }

    /** Something came, went or was renamed in folder {@code dir}: guests that listed it list it again. */
    public void changed(String dir) {
        if (listed.contains(dir)) {
            broadcast(new SessionMessage.Changed(dir));
        }
    }

    /** The shared file the host is looking at now, or none. */
    public void hostFocus(@Nullable String doc) {
        if (!java.util.Objects.equals(doc, hostFocus)) {
            hostFocus = doc;
            peopleChanged();
        }
    }

    /** Stops sharing: every document's copies end, every guest is told the session is over and disconnected. */
    public void stop() {
        if (stopped) {
            return;
        }
        stopped = true;
        for (HostEndpoint e : List.copyOf(docs.values())) {
            e.close();
        }
        docs.clear();
        for (Guest g : List.copyOf(guests.values())) {
            g.mux.send(new SessionMessage.Bye());
            g.mux.close();
        }
        guests.clear();
        opening.clear();
        changed();
    }

    /** {@code doc} may be released on the host if no guest has it open or is waiting for it now. */
    private void maybeUnused(String doc) {
        if (stopped || opening.containsKey(doc) || !docs.containsKey(doc)) {
            return;
        }
        for (Guest g : guests.values()) {
            if (g.mux.has(doc)) {
                return;
            }
        }
        files.unused(doc);
    }

    /** How many documents {@code g} has open or is waiting for. */
    private int documentsOf(Guest g) {
        int n = g.mux.documents().size();
        for (List<String> waiting : opening.values()) {
            if (waiting.contains(g.peer)) {
                n++;
            }
        }
        return n;
    }

    // ---- guests ---------------------------------------------------------------------------------------------------

    /**
     * Takes in {@code peer} over {@code link}, as an editor or a {@code viewer}. A guest already here on another
     * connection (one it gave up on) is cut off from that one first.
     */
    public void join(String peer, CollabLink link, boolean viewer) {
        if (stopped || peer.equals(self)) {
            link.close();
            return;
        }
        Guest old = guests.remove(peer);
        if (old != null) {
            old.mux.close();
        }
        LinkMux mux = new LinkMux(link);
        Guest g = new Guest(peer, mux, viewer);
        guests.put(peer, g);
        mux.onSession(m -> session(g, m));
        mux.onUnknown((doc, frame) -> comingBack(g, doc, frame));
        mux.onClose(() -> left(g));
        mux.onPart(doc -> {
            if (guests.get(g.peer) == g) {
                maybeUnused(doc);
            }
        });
        mux.start();
        peopleChanged();
    }

    /** Disconnects {@code peer} (the host removed them). */
    public void disconnect(String peer) {
        Guest g = guests.get(peer);
        if (g != null) {
            g.mux.close();
        }
    }

    private void left(Guest g) {
        if (guests.get(g.peer) != g) {
            return; // replaced by a newer connection
        }
        guests.remove(g.peer);
        for (List<String> waiting : opening.values()) {
            waiting.remove(g.peer);
        }
        agents.values().removeIf(a -> a.owner().equals(g.peer)); // its agents leave with it
        peopleChanged();
    }

    private void session(Guest g, SessionMessage m) {
        if (stopped || guests.get(g.peer) != g) {
            return;
        }
        switch (m) {
            case SessionMessage.ListDir l -> {
                if (g.pending >= MAX_PENDING_PER_GUEST) {
                    g.mux.send(new SessionMessage.Listing(l.dir(), List.of(), SessionMessage.REFUSED_LIMIT));
                    return;
                }
                g.pending++;
                files.list(l.dir(), listing -> {
                    g.pending--;
                    if (listing.refused() == null && !stopped) {
                        listed.add(l.dir()); // only a folder that is shared is worth watching
                    }
                    if (guests.get(g.peer) == g) {
                        g.mux.send(listing);
                    }
                });
            }
            case SessionMessage.Open o -> open(g, o.doc());
            case SessionMessage.Save s -> {
                if (g.viewer) {
                    g.mux.send(new SessionMessage.Refused(s.doc(), SessionMessage.REFUSED_VIEWER));
                } else if (!docs.containsKey(s.doc())) {
                    g.mux.send(new SessionMessage.Refused(s.doc(), SessionMessage.REFUSED_CLOSED));
                } else if (runsWhenSaved(s.doc())) {
                    // Saved, it could run on the host's machine: the guest's edits stay in the host's (unsaved) copy
                    // for the host to check and save.
                    g.mux.send(new SessionMessage.Refused(s.doc(), SessionMessage.REFUSED_RUNS));
                    files.saveRefused(g.peer, s.doc());
                } else {
                    files.save(s.doc(), saved -> {
                        if (!saved && guests.get(g.peer) == g) {
                            g.mux.send(new SessionMessage.Refused(s.doc(), SessionMessage.REFUSED_SAVE));
                        }
                    });
                }
            }
            case SessionMessage.Focus f -> {
                if (!java.util.Objects.equals(g.focus, f.doc())) {
                    g.focus = f.doc();
                    peopleChanged();
                }
            }
            default -> {
                LOG.log(Level.WARNING, "Disconnecting " + g.peer + ": a guest does not send " + m);
                g.mux.close();
            }
        }
    }

    private void open(Guest g, String doc) {
        if (g.mux.has(doc)) {
            return; // asked twice: the first answer is on its way
        }
        List<String> waiting = opening.get(doc);
        if (waiting != null && waiting.contains(g.peer)) {
            return;
        }
        HostEndpoint e = docs.get(doc);
        boolean hostWork = e == null && waiting == null; // a file the host has to open for it
        if (documentsOf(g) >= MAX_DOCS_PER_GUEST || (hostWork && g.pending >= MAX_PENDING_PER_GUEST)) {
            g.mux.send(new SessionMessage.Refused(doc, SessionMessage.REFUSED_LIMIT));
            return;
        }
        if (e != null) {
            attach(g, doc, e);
            return;
        }
        if (waiting != null) {
            waiting.add(g.peer);
            return;
        }
        List<String> first = new ArrayList<>(List.of(g.peer));
        opening.put(doc, first);
        g.pending++;
        files.open(doc, opened -> {
            g.pending--;
            List<String> asked = opening.remove(doc);
            HostEndpoint endpoint = opened.endpoint();
            if (stopped) {
                return;
            }
            if (endpoint != null && !docs.containsKey(doc)) {
                shared(doc, endpoint);
            }
            HostEndpoint now = docs.get(doc);
            for (String peer : asked == null ? List.<String>of() : asked) {
                Guest waiter = guests.get(peer);
                if (waiter == null) {
                    continue;
                }
                if (now == null) {
                    String why = opened.refused() == null ? SessionMessage.REFUSED_CANNOT : opened.refused();
                    waiter.mux.send(new SessionMessage.Refused(doc, why));
                } else {
                    attach(waiter, doc, now);
                }
            }
            if (now != null) {
                maybeUnused(doc); // everyone who asked has gone meanwhile
            }
        });
    }

    /** Puts guest {@code g} into document {@code doc}: it is sent the text, then everyone's carets. */
    private void attach(Guest g, String doc, HostEndpoint e) {
        if (g.mux.has(doc)) {
            return;
        }
        try {
            e.join(g.peer, g.mux.channel(doc), g.viewer);
        } catch (IllegalArgumentException alreadyIn) {
            LOG.log(Level.FINE, g.peer + " is in " + doc + " already");
            return;
        }
        if (Boolean.TRUE.equals(dirty.get(doc))) {
            g.mux.send(new SessionMessage.State(doc, true));
        }
    }

    /**
     * A frame for a document the guest has no channel for: it is coming back to that document after a dropped
     * connection (or after its channel was closed on it), on a fresh channel.
     */
    private void comingBack(Guest g, String doc, String frame) {
        if (stopped || guests.get(g.peer) != g) {
            return;
        }
        CollabMessage m;
        try {
            m = CollabCodec.decode(frame);
        } catch (CollabCodec.MalformedMessageException ex) {
            LOG.log(Level.WARNING, "Disconnecting " + g.peer + ": " + ex.getMessage());
            g.mux.close();
            return;
        }
        if (!(m instanceof CollabMessage.Rejoin) && !(m instanceof CollabMessage.Resync)) {
            return; // sent before it saw the channel close; nothing to do with it now
        }
        HostEndpoint e = docs.get(doc);
        if (e == null) {
            g.mux.send(new SessionMessage.Refused(doc, SessionMessage.REFUSED_CLOSED));
            return;
        }
        if (m instanceof CollabMessage.Resync) {
            attach(g, doc, e); // sends the text
            return;
        }
        try {
            e.rejoin(g.peer, g.mux.channel(doc), g.viewer);
        } catch (IllegalArgumentException cannot) {
            g.mux.send(new SessionMessage.Refused(doc, SessionMessage.REFUSED_CLOSED));
            return;
        }
        g.mux.deliver(doc, frame); // the replay of what it missed
        if (Boolean.TRUE.equals(dirty.get(doc))) {
            g.mux.send(new SessionMessage.State(doc, true));
        }
    }

    private void peopleChanged() {
        if (!stopped) {
            broadcast(new SessionMessage.Participants(people()));
        }
        changed();
    }

    private void broadcast(SessionMessage m) {
        for (Guest g : guests.values()) {
            g.mux.send(m);
        }
    }

    private void changed() {
        for (Runnable r : List.copyOf(onChange)) {
            r.run();
        }
    }
}
