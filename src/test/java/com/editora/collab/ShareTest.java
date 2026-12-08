package com.editora.collab;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Consumer;

import com.editora.collab.EndpointsTest.Queue;
import com.editora.collab.EndpointsTest.StringPort;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A shared project over in-memory links: several files over one connection per guest, folders listed, files opened,
 * refused, saved and closed, who is in which file, and guests coming back after a dropped connection to every file
 * they had open. Every editor is a plain string; every frame goes through the codec and a queue the test drains.
 */
class ShareTest {

    /** The host's side: files on "disk", the share, and its open documents. */
    static final class Project {
        final Queue q = new Queue();
        final Map<String, String> disk = new LinkedHashMap<>();
        final Map<String, StringPort> hostDocs = new LinkedHashMap<>();
        final List<String> saved = new ArrayList<>();
        final List<String> saveRefused = new ArrayList<>();
        final List<String> unused = new ArrayList<>();
        int opens;
        final HostShare share = new HostShare("Hana", "proj", new HostShare.Files() {
            @Override
            public void list(String dir, Consumer<SessionMessage.Listing> answer) {
                if (!dir.isEmpty() && disk.keySet().stream().noneMatch(path -> path.startsWith(dir + "/"))) {
                    q.execute(() -> answer.accept(
                            new SessionMessage.Listing(dir, List.of(), SessionMessage.REFUSED_NOT_SHARED)));
                    return;
                }
                List<SessionMessage.Entry> entries = new ArrayList<>();
                for (String path : disk.keySet()) {
                    String prefix = dir.isEmpty() ? "" : dir + "/";
                    if (path.startsWith(prefix)) {
                        String rest = path.substring(prefix.length());
                        int slash = rest.indexOf('/');
                        SessionMessage.Entry e = slash < 0
                                ? new SessionMessage.Entry(rest, false)
                                : new SessionMessage.Entry(rest.substring(0, slash), true);
                        if (!entries.contains(e)) {
                            entries.add(e);
                        }
                    }
                }
                q.execute(() -> answer.accept(new SessionMessage.Listing(dir, entries, null)));
            }

            @Override
            public void open(String doc, Consumer<HostShare.Opened> answer) {
                q.execute(
                        () -> { // the host reads the file later, as a background open does
                            String text = disk.get(doc);
                            if (text == null) {
                                answer.accept(HostShare.Opened.refused(SessionMessage.REFUSED_MISSING));
                                return;
                            }
                            opens++;
                            StringPort port = new StringPort(text);
                            hostDocs.put(doc, port);
                            answer.accept(HostShare.Opened.of(new HostEndpoint(doc, "Hana", port, 1_000)));
                        });
            }

            @Override
            public void saveRefused(String peer, String doc) {
                saveRefused.add(peer + " " + doc);
            }

            @Override
            public void unused(String doc) {
                unused.add(doc);
            }

            @Override
            public void save(String doc, Consumer<Boolean> done) {
                saved.add(doc);
                disk.put(doc, hostDocs.get(doc).text);
                share.dirty(doc, false);
                done.accept(true);
            }
        });

        final Map<String, Guest> guests = new LinkedHashMap<>();

        Project file(String path, String text) {
            disk.put(path, text);
            return this;
        }

        Guest join(String name, boolean viewer) {
            Guest g = new Guest(name, viewer);
            guests.put(name, g);
            InMemoryLink.Pair pair = InMemoryLink.pair(q);
            share.join(name, pair.a(), viewer);
            g.link = pair.b();
            g.share = new GuestShare(name, viewer, "proj", pair.b(), g::opened, g);
            return g;
        }

        void drop(String name) {
            guests.get(name).link.close();
            drain();
        }

        void resume(String name) {
            Guest g = guests.get(name);
            InMemoryLink.Pair pair = InMemoryLink.pair(q);
            share.join(name, pair.a(), g.viewer);
            g.link = pair.b();
            g.share.resume(pair.b());
            drain();
        }

        /** The host edits {@code doc}: an insert at the start. */
        void hostTypes(String doc, String text) {
            StringPort p = hostDocs.get(doc);
            TextOp op = TextOp.builder().insert(text).retain(p.text.length()).build();
            p.text = op.apply(p.text);
            share.endpoint(doc).localEdit(op, null);
        }

        void drain() {
            while (q.step()) {
                // deliver everything in flight
            }
        }
    }

    /** A guest's side: its share and its copies. */
    static final class Guest implements GuestShare.Listener {
        final String name;
        final boolean viewer;
        GuestShare share;
        InMemoryLink link;
        final Map<String, StringPort> copies = new LinkedHashMap<>();
        final Map<String, GuestEndpoint> endpoints = new LinkedHashMap<>();
        final List<String> heard = new ArrayList<>();
        List<SessionMessage.Who> people = List.of();
        boolean ended;

        Guest(String name, boolean viewer) {
            this.name = name;
            this.viewer = viewer;
        }

        GuestEndpoint opened(String doc, CollabLink channel) {
            StringPort p = new StringPort("");
            copies.put(doc, p);
            GuestEndpoint e = new GuestEndpoint(doc, name, p, channel, true);
            endpoints.put(doc, e);
            return e;
        }

        void types(String doc, String text) {
            StringPort p = copies.get(doc);
            TextOp op = TextOp.builder().retain(p.text.length()).insert(text).build();
            p.text = op.apply(p.text);
            endpoints.get(doc).localEdit(op, null);
        }

        @Override
        public void listing(SessionMessage.Listing listing) {
            heard.add("listing " + listing.dir() + " " + listing.entries());
        }

        @Override
        public void changed(String dir) {
            heard.add("changed " + dir);
        }

        @Override
        public void refused(String doc, String reason) {
            heard.add("refused " + doc + " " + reason);
        }

        @Override
        public void state(String doc, boolean dirty) {
            heard.add("state " + doc + " " + dirty);
        }

        @Override
        public void people(List<SessionMessage.Who> people) {
            this.people = people;
        }

        @Override
        public void disconnected() {
            heard.add("disconnected");
        }

        @Override
        public void reconnected() {
            heard.add("reconnected");
        }

        @Override
        public void ended() {
            ended = true;
        }
    }

    private static Project project() {
        return new Project()
                .file("README.md", "# readme\n")
                .file("src/Main.java", "class Main {}\n")
                .file("src/util/Text.java", "class Text {}\n");
    }

    @Test
    void aGuestOpensTwoFilesAndEditsBothWaysOverOneConnection() {
        Project p = project();
        Guest ana = p.join("Ana", false);
        ana.share.open("README.md");
        ana.share.open("src/Main.java");
        p.drain();
        assertEquals("# readme\n", ana.copies.get("README.md").text);
        assertEquals("class Main {}\n", ana.copies.get("src/Main.java").text);

        ana.types("README.md", "more\n");
        p.hostTypes("src/Main.java", "// hi\n");
        p.drain();
        assertEquals("# readme\nmore\n", p.hostDocs.get("README.md").text);
        assertEquals("// hi\nclass Main {}\n", ana.copies.get("src/Main.java").text);
        assertEquals(List.of("README.md", "src/Main.java"), ana.share.documents());
        assertEquals(2, p.opens, "each file opened on the host once");
    }

    @Test
    void twoGuestsAskingForAFileWhileTheHostOpensItBothGetIt() {
        Project p = project();
        Guest ana = p.join("Ana", false);
        Guest ben = p.join("Ben", false);
        ana.share.open("src/Main.java");
        ben.share.open("src/Main.java");
        p.drain();
        assertEquals(1, p.opens);
        ana.types("src/Main.java", "a");
        ben.types("src/Main.java", "b");
        p.drain();
        String host = p.hostDocs.get("src/Main.java").text;
        assertEquals(host, ana.copies.get("src/Main.java").text);
        assertEquals(host, ben.copies.get("src/Main.java").text);
        assertTrue(host.endsWith("ab") || host.endsWith("ba"), host);
    }

    @Test
    void aFileTheHostCannotOpenIsRefusedAndTheCopyEnds() {
        Project p = project();
        Guest ana = p.join("Ana", false);
        GuestEndpoint e = ana.share.open("nope.txt");
        p.drain();
        assertNotNull(e);
        assertTrue(e.isEnded());
        assertTrue(ana.heard.contains("refused nope.txt missing"), ana.heard.toString());
        assertNull(ana.share.document("nope.txt"));
    }

    @Test
    void foldersAreListedAndAChangeInOneListedIsAnnounced() {
        Project p = project();
        Guest ana = p.join("Ana", false);
        ana.share.list("");
        ana.share.list("src");
        p.drain();
        assertTrue(
                ana.heard.contains("listing  [Entry[name=README.md, folder=false], Entry[name=src, folder=true]]"),
                ana.heard.toString());
        assertTrue(
                ana.heard.contains("listing src [Entry[name=Main.java, folder=false], Entry[name=util, folder=true]]"),
                ana.heard.toString());
        p.share.changed("src");
        p.share.changed("src/util"); // never listed: nobody to tell
        p.drain();
        assertTrue(ana.heard.contains("changed src"));
        assertFalse(ana.heard.contains("changed src/util"));
        assertEquals(java.util.Set.of("", "src"), p.share.listedFolders());
    }

    @Test
    void onlyAFolderThatIsSharedIsWatched() {
        // COLLAB-5: a folder was taken for watching before the host had checked it.
        Project p = project();
        Guest ana = p.join("Ana", false);
        ana.share.list("src");
        ana.share.list("no/such/folder");
        p.drain();
        assertTrue(ana.heard.contains("listing no/such/folder []"), ana.heard.toString());
        assertEquals(java.util.Set.of("src"), p.share.listedFolders());
    }

    @Test
    void aGuestHasOnlySoManyRequestsInTheHostsHands() {
        // COLLAB-5: every request started work on the host (a thread, a background tab), without limit.
        Project p = new Project();
        int asked = HostShare.MAX_PENDING_PER_GUEST + 4;
        for (int i = 0; i < asked; i++) {
            p.file("f" + i + ".txt", "text " + i);
        }
        Guest ana = p.join("Ana", false);
        for (int i = 0; i < asked; i++) {
            ana.share.open("f" + i + ".txt");
        }
        p.drain();
        assertEquals(HostShare.MAX_PENDING_PER_GUEST, p.opens, "the rest are refused, not queued");
        assertTrue(
                ana.heard.contains("refused f" + (asked - 1) + ".txt " + SessionMessage.REFUSED_LIMIT),
                ana.heard.toString());
        assertEquals("text 0", ana.copies.get("f0.txt").text);
        // Answered, they are out of the host's hands: she may ask again.
        ana.share.open("f" + (asked - 1) + ".txt");
        p.drain();
        assertEquals("text " + (asked - 1), ana.copies.get("f" + (asked - 1) + ".txt").text);
    }

    @Test
    void aGuestHasOnlySoManyFilesOpen() {
        // COLLAB-5: a script asking for every file opened a host tab for each.
        Project p = new Project();
        int files = HostShare.MAX_DOCS_PER_GUEST + 1;
        for (int i = 0; i < files; i++) {
            p.file("f" + i + ".txt", "text " + i);
        }
        Guest ana = p.join("Ana", false);
        for (int i = 0; i < files; i++) {
            ana.share.open("f" + i + ".txt");
            p.drain(); // one at a time: the limit on requests in flight is not what is tested here
        }
        assertEquals(HostShare.MAX_DOCS_PER_GUEST, p.opens);
        assertTrue(
                ana.heard.contains("refused f" + (files - 1) + ".txt " + SessionMessage.REFUSED_LIMIT),
                ana.heard.toString());
        ana.share.close("f0.txt"); // closing one makes room
        p.drain();
        ana.share.open("f" + (files - 1) + ".txt");
        p.drain();
        assertEquals("text " + (files - 1), ana.copies.get("f" + (files - 1) + ".txt").text);
    }

    @Test
    void aFileNoGuestHasOpenAnyMoreIsReleasedOnTheHost() {
        // COLLAB-5: the host's background tabs for guests' files were never closed.
        Project p = project();
        Guest ana = p.join("Ana", false);
        Guest ben = p.join("Ben", false);
        ana.share.open("README.md");
        ben.share.open("README.md");
        p.drain();
        ana.share.close("README.md");
        p.drain();
        assertEquals(List.of(), p.unused, "Ben still has it");
        ben.share.close("README.md");
        p.drain();
        assertEquals(List.of("README.md"), p.unused, "nobody has it now");
    }

    @Test
    void savingGoesToTheHostAndItsUnsavedStateComesBack() {
        Project p = project();
        Guest ana = p.join("Ana", false);
        Guest vic = p.join("Vic", true);
        ana.share.open("README.md");
        vic.share.open("README.md");
        p.drain();
        ana.types("README.md", "x");
        p.drain();
        p.share.dirty("README.md", true); // the host's buffer turned dirty
        p.drain();
        assertTrue(ana.share.isDirty("README.md"));
        assertTrue(vic.share.isDirty("README.md"));

        vic.share.save("README.md");
        p.drain();
        assertTrue(vic.heard.contains("refused README.md viewer"), "a viewer cannot save");
        assertTrue(p.saved.isEmpty());
        assertFalse(vic.endpoints.get("README.md").isEnded(), "and keeps watching");

        ana.share.save("README.md");
        p.drain();
        assertEquals(List.of("README.md"), p.saved);
        assertEquals("# readme\nx", p.disk.get("README.md"));
        assertFalse(ana.share.isDirty("README.md"));
        assertFalse(vic.share.isDirty("README.md"));
    }

    /**
     * COLLAB-4: a guest may edit a build script or Editora's settings but not save them: saved, jdtls's build import
     * or the next Run would run their code on the host. The host is told, and its copy keeps the edits.
     */
    @Test
    void aGuestCannotSaveAFileThatRunsCodeOnTheHost() {
        Project p = project().file("build.gradle", "plugins {}\n").file(".editora/debug-adapters.json", "{}\n");
        Guest ana = p.join("Ana", false);
        for (String doc : List.of("build.gradle", ".editora/debug-adapters.json")) {
            ana.share.open(doc);
            p.drain();
            ana.types(doc, "x");
            p.drain();
            ana.share.save(doc);
            p.drain();
            assertTrue(
                    ana.heard.contains("refused " + doc + " " + SessionMessage.REFUSED_RUNS),
                    String.valueOf(ana.heard));
            assertTrue(p.saveRefused.contains("Ana " + doc), "the host is told");
            assertTrue(p.hostDocs.get(doc).text.endsWith("x"), "the edits stay in the host's copy");
        }
        assertTrue(p.saved.isEmpty(), "nothing was written");
        assertEquals("plugins {}\n", p.disk.get("build.gradle"));

        ana.share.open("README.md");
        p.drain();
        ana.share.save("README.md");
        p.drain();
        assertEquals(List.of("README.md"), p.saved, "other files save as before");
    }

    @Test
    void filesThatRunCodeWhenSavedAreKnownByNameAndFolder() {
        for (String doc : List.of(
                "build.gradle",
                "app/build.gradle.kts",
                "settings.gradle",
                "gradle/wrapper/gradle-wrapper.properties",
                "gradle.properties",
                "pom.xml",
                "module/POM.XML",
                "Build.Gradle",
                "package.json",
                "Cargo.toml",
                "build.rs",
                "project.clj",
                "deps.edn",
                "build.sbt",
                "project/plugins.sbt",
                "mix.exs",
                "CMakeLists.txt",
                "Makefile",
                "gradle/deps.gradle",
                ".editora/run-configurations.json",
                ".editora/debug-adapters.json",
                ".vscode/tasks.json",
                ".vscode/launch.json",
                ".mvn/jvm.config")) {
            assertTrue(HostShare.runsWhenSaved(doc), doc);
        }
        for (String doc :
                List.of("README.md", "src/Main.java", "src/build.gradle.md", "docs/pom.xml.txt", "editora/x")) {
            assertFalse(HostShare.runsWhenSaved(doc), doc);
        }
    }

    @Test
    void aGuestOpeningADirtyFileIsToldItIsUnsaved() {
        Project p = project();
        Guest ana = p.join("Ana", false);
        ana.share.open("README.md");
        p.drain();
        p.share.dirty("README.md", true);
        Guest ben = p.join("Ben", false);
        ben.share.open("README.md");
        p.drain();
        assertTrue(ben.share.isDirty("README.md"));
    }

    @Test
    void theHostClosingAFileEndsTheCopiesOfThatFileOnly() {
        Project p = project();
        Guest ana = p.join("Ana", false);
        ana.share.open("README.md");
        ana.share.open("src/Main.java");
        p.drain();
        p.share.closed("README.md");
        p.drain();
        assertTrue(ana.endpoints.get("README.md").isEnded());
        assertFalse(ana.endpoints.get("src/Main.java").isEnded());
        ana.types("src/Main.java", "!");
        p.drain();
        assertEquals("class Main {}\n!", p.hostDocs.get("src/Main.java").text);
        assertEquals(List.of("src/Main.java"), ana.share.documents());
    }

    @Test
    void aGuestClosingItsCopyLeavesTheFileToTheOthersAndCanOpenItAgain() {
        Project p = project();
        Guest ana = p.join("Ana", false);
        Guest ben = p.join("Ben", false);
        ana.share.open("README.md");
        ben.share.open("README.md");
        p.drain();
        ana.share.close("README.md");
        p.drain();
        assertEquals(List.of("Ben"), p.share.endpoint("README.md").guests());
        ben.types("README.md", "b");
        p.drain();
        ana.share.open("README.md");
        p.drain();
        assertEquals("# readme\nb", ana.copies.get("README.md").text, "a fresh copy with what happened meanwhile");
        ana.types("README.md", "a");
        p.drain();
        assertEquals("# readme\nba", p.hostDocs.get("README.md").text);
        assertEquals("# readme\nba", ben.copies.get("README.md").text);
    }

    @Test
    void everyoneSeesWhoIsInWhichFile() {
        Project p = project();
        Guest ana = p.join("Ana", false);
        Guest vic = p.join("Vic", true);
        ana.share.focus("src/Main.java");
        p.share.hostFocus("README.md");
        p.drain();
        List<SessionMessage.Who> expected = List.of(
                new SessionMessage.Who("Hana", true, false, "README.md"),
                new SessionMessage.Who("Ana", false, false, "src/Main.java"),
                new SessionMessage.Who("Vic", false, true, null));
        assertEquals(expected, p.share.people());
        assertEquals(expected, vic.people);
        assertEquals(expected, ana.people);
        p.drop("Vic");
        assertEquals(2, ana.people.size(), "a guest that dropped is not listed");
    }

    @Test
    void aGuestComingBackTakesUpEveryFileItHadOpenWithNothingLost() {
        Project p = project();
        Guest ana = p.join("Ana", false);
        ana.share.open("README.md");
        ana.share.open("src/Main.java");
        ana.share.focus("README.md");
        p.drain();
        p.drop("Ana");
        assertTrue(ana.share.isDisconnected());
        assertTrue(ana.endpoints.get("README.md").isDisconnected());

        ana.types("README.md", "[ana away]"); // kept, sent on return
        p.hostTypes("src/Main.java", "[host meanwhile]");
        p.hostTypes("README.md", "[host too]");
        assertNull(ana.share.open("src/util/Text.java"), "nothing new opens while away");
        p.resume("Ana");

        assertFalse(ana.share.isDisconnected());
        assertTrue(ana.heard.contains("reconnected"));
        for (String doc : List.of("README.md", "src/Main.java")) {
            assertEquals(p.hostDocs.get(doc).text, ana.copies.get(doc).text, doc);
            assertFalse(ana.copies.get(doc).outOfStep, doc);
            assertTrue(ana.endpoints.get(doc).isSynchronized(), doc);
        }
        assertEquals("[host too]# readme\n[ana away]", p.hostDocs.get("README.md").text);
        assertEquals("README.md", p.share.people().get(1).doc(), "its focus told again");
    }

    @Test
    void aFileTheHostClosedWhileTheGuestWasAwayIsRefusedOnItsReturn() {
        Project p = project();
        Guest ana = p.join("Ana", false);
        ana.share.open("README.md");
        ana.share.open("src/Main.java");
        p.drain();
        p.drop("Ana");
        p.share.closed("README.md");
        p.resume("Ana");
        assertTrue(ana.endpoints.get("README.md").isEnded());
        assertTrue(ana.heard.contains("refused README.md closed"), ana.heard.toString());
        assertFalse(ana.endpoints.get("src/Main.java").isEnded());
    }

    @Test
    void stoppingEndsTheSessionForEveryGuest() {
        Project p = project();
        Guest ana = p.join("Ana", false);
        Guest ben = p.join("Ben", false); // has nothing open: told all the same
        ana.share.open("README.md");
        p.drain();
        p.share.stop();
        p.drain();
        assertTrue(ana.ended);
        assertTrue(ben.ended);
        assertTrue(ana.endpoints.get("README.md").isEnded());
        assertTrue(ana.copies.get("README.md").ended);
    }

    @Test
    void aGuestSendingWhatOnlyAHostSendsIsDisconnected() {
        Project p = project();
        Guest ana = p.join("Ana", false);
        p.drain();
        ana.link.send(CollabCodec.encode(new SessionMessage.Bye()));
        p.drain();
        assertTrue(ana.share.isDisconnected() || ana.ended);
        assertEquals(1, p.share.people().size());
    }

    /**
     * The host says who is here the moment a guest joins; over a socket that can reach the guest before its share is
     * built, and the link holds it. It used to be handed over inside {@link LinkMux}'s constructor, before anyone
     * listened, and dropped: the guest saw nobody (so Follow found no one to follow) until someone moved.
     */
    @Test
    void whoIsHereReachesAGuestWhoseShareIsBuiltAfterItArrived() {
        Project p = new Project().file("a.txt", "a");
        Guest ana = new Guest("Ana", false);
        p.guests.put("Ana", ana);
        InMemoryLink.Pair pair = InMemoryLink.pair(p.q);
        p.share.join("Ana", pair.a(), false);
        p.drain(); // the host's Participants is at the guest's end, held there
        ana.link = pair.b();
        ana.share = new GuestShare("Ana", false, "proj", pair.b(), ana::opened, ana);
        p.drain();
        assertEquals(
                List.of("Hana", "Ana"),
                ana.share.people().stream().map(SessionMessage.Who::name).toList(),
                "the guest knows who is here");
        assertEquals(2, ana.people.size(), "and its listener heard");
    }

    /** A frame that arrived before the mux was started goes to the handlers set before {@link LinkMux#start}. */
    @Test
    void framesHeldBeforeTheMuxStartsGoToItsHandlers() {
        Queue q = new Queue();
        InMemoryLink.Pair pair = InMemoryLink.pair(q);
        pair.b().send(CollabCodec.encode(new SessionMessage.Changed("src")));
        while (q.step()) {}
        LinkMux mux = new LinkMux(pair.a());
        List<String> got = new ArrayList<>();
        mux.onSession(m -> got.add("session " + m));
        assertEquals(List.of(), got, "nothing is delivered before it starts");
        mux.start();
        assertEquals(List.of("session Changed[dir=src]"), got);
    }

    @Test
    void framesAreRoutedByDocumentAndGarbageClosesTheConnection() {
        Queue q = new Queue();
        InMemoryLink.Pair pair = InMemoryLink.pair(q);
        LinkMux mux = new LinkMux(pair.a());
        mux.start();
        List<String> got = new ArrayList<>();
        mux.channel("a.txt").onReceive(f -> got.add("a " + f.length()));
        mux.onUnknown((doc, f) -> got.add("unknown " + doc));
        mux.onSession(m -> got.add("session " + m));
        pair.b().send(CollabCodec.encode(new CollabMessage.Ack("a.txt", 3)));
        pair.b().send(CollabCodec.encode(new CollabMessage.Ack("b.txt", 3)));
        pair.b().send(CollabCodec.encode(new SessionMessage.Changed("src")));
        while (q.step()) {}
        assertEquals(3, got.size(), got.toString());
        assertTrue(got.get(0).startsWith("a "));
        assertEquals("unknown b.txt", got.get(1));
        assertEquals("session Changed[dir=src]", got.get(2));

        pair.b().send("{\"t\":\"ack\"}"); // no document
        while (q.step()) {}
        assertFalse(mux.isOpen());
    }

    @Test
    void sessionMessagesRoundTripAndPathsLeavingTheRootAreRefused() throws Exception {
        List<SessionMessage> all = List.of(
                new SessionMessage.Part("a/b.txt"),
                new SessionMessage.ListDir(""),
                new SessionMessage.Listing(
                        "src",
                        List.of(new SessionMessage.Entry("Main.java", false), new SessionMessage.Entry("x y", true)),
                        null),
                new SessionMessage.Listing("secret", List.of(), SessionMessage.REFUSED_NOT_SHARED),
                new SessionMessage.Changed("src"),
                new SessionMessage.Open("Ölçer/ü.md"),
                new SessionMessage.Refused("a", SessionMessage.REFUSED_MISSING),
                new SessionMessage.Save("a"),
                new SessionMessage.State("a", true),
                new SessionMessage.Focus(null),
                new SessionMessage.Focus("a"),
                new SessionMessage.Participants(List.of(
                        new SessionMessage.Who("Hana", true, false, "a"),
                        new SessionMessage.Who("Ana", false, true, null))),
                new SessionMessage.Bye());
        for (SessionMessage m : all) {
            String frame = CollabCodec.encode(m);
            assertNull(CollabCodec.route(frame), m.toString());
            assertEquals(m, CollabCodec.decodeSession(frame), m.toString());
        }
        for (String bad : List.of("../etc/passwd", "/etc/passwd", "a//b", "a/./b", "a\\\\b", "a/..", "")) {
            String json = "{\"t\":\"open\",\"d\":\"" + bad + "\"}";
            assertThrows(CollabCodec.MalformedMessageException.class, () -> CollabCodec.decodeSession(json), bad);
        }
        assertThrows(
                CollabCodec.MalformedMessageException.class,
                () -> CollabCodec.decodeSession("{\"t\":\"listing\",\"d\":\"\",\"e\":[[\"../x\",false]]}"),
                "an entry is one name");
        assertEquals("doc.txt", CollabCodec.route(CollabCodec.encode(new CollabMessage.Resync("doc.txt"))));
    }

    /**
     * Random sessions: two guests, three files, edits on every side, guests opening and closing files, dropping
     * and coming back; at the end every copy still open is the host's text.
     */
    @Test
    void randomSessionsOverSeveralFilesEndInStep() {
        List<String> files = List.of("README.md", "src/Main.java", "src/util/Text.java");
        for (int seed = 0; seed < 200; seed++) {
            Random r = new Random(seed);
            Project p = project();
            List<Guest> gs = List.of(p.join("Ana", false), p.join("Ben", false));
            for (int step = 0; step < 120; step++) {
                Guest g = gs.get(r.nextInt(gs.size()));
                String doc = files.get(r.nextInt(files.size()));
                int what = r.nextInt(20);
                if (what < 2) {
                    g.share.open(doc);
                } else if (what == 2 && g.share.document(doc) != null && !g.share.isDisconnected()) {
                    g.share.close(doc);
                } else if (what == 3 && !g.share.isDisconnected()) {
                    p.drop(g.name);
                } else if (what == 4 && g.share.isDisconnected()) {
                    p.resume(g.name);
                } else if (what < 12) {
                    GuestEndpoint e = g.share.document(doc);
                    if (e != null && e.hasDocument()) { // editable, or kept while away and sent on return
                        StringPort port = g.copies.get(doc);
                        TextOp op = port.edit(r);
                        e.localEdit(op, null);
                    }
                } else if (p.hostDocs.containsKey(doc) && p.share.endpoint(doc) != null) {
                    StringPort port = p.hostDocs.get(doc);
                    TextOp op = port.edit(r);
                    p.share.endpoint(doc).localEdit(op, null);
                }
                int deliveries = r.nextInt(4);
                for (int i = 0; i < deliveries && p.q.step(); i++) {
                    // some frames arrive now, the rest later
                }
            }
            for (Guest g : gs) {
                if (g.share.isDisconnected()) {
                    p.resume(g.name);
                }
            }
            p.drain();
            for (Guest g : gs) {
                for (String doc : g.share.documents()) {
                    GuestEndpoint e = g.share.document(doc);
                    assertEquals(p.hostDocs.get(doc).text, g.copies.get(doc).text, "seed " + seed + " " + doc);
                    assertTrue(e.isSynchronized(), "seed " + seed);
                    assertFalse(g.copies.get(doc).outOfStep, "seed " + seed);
                    assertNull(g.copies.get(doc).lost, "seed " + seed + ": nothing handed back");
                }
            }
        }
    }
}
