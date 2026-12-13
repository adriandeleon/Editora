package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.UnaryOperator;

import com.editora.session.SessionCatalog;
import com.editora.session.SessionExtras;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Side sessions an agent proposes (docs/ade-side-sessions.md, "Proposals"; G7) against a fake window: kept in the
 * record, at most three open, gone after seven days, nothing started until Start, and Start is New Side Session with
 * the brief; plus {@code show_pane}'s pane names and its confinement of a file to the session's folder.
 */
class AdeProposalsTest {

    private static final long DAY = 24L * 60 * 60 * 1000;

    @TempDir
    Path dir;

    /** A window of chats kept in a map, that records what it started and said. */
    static final class FakeHost implements AdeProposals.Host {
        final Map<String, SessionRecord> records = new LinkedHashMap<>();
        final List<String> said = new ArrayList<>();
        final List<String> started = new ArrayList<>();
        AdeNewSessionDialog.@Nullable Request lastRequest;
        /** Writes held until {@link #land}, as the window's run off the FX thread. */
        boolean deferred;

        final List<Runnable> held = new ArrayList<>();

        void land() {
            held.forEach(Runnable::run);
            held.clear();
        }

        @Override
        public Optional<SessionRecord> record(String id) {
            return Optional.ofNullable(records.get(id));
        }

        @Override
        public @Nullable SessionCatalog catalog() {
            return null;
        }

        @Override
        public void update(String id, UnaryOperator<SessionRecord> change) {
            Runnable write = () -> records.computeIfPresent(id, (k, r) -> change.apply(r));
            if (deferred) {
                held.add(write);
            } else {
                write.run();
            }
        }

        @Override
        public void start(AdeNewSessionDialog.Request request, String parentId, String title) {
            lastRequest = request;
            started.add(parentId + " " + title);
        }

        @Override
        public void say(String text) {
            said.add(text);
        }

        @Override
        public List<AdeTranscript> transcripts(String id) {
            return List.of();
        }
    }

    private final AtomicLong now = new AtomicLong(100 * DAY);
    private final FakeHost host = new FakeHost();
    private final AdeProposals proposals = new AdeProposals(host, now::get);

    private SessionRecord chat() {
        SessionRecord r = SessionRecord.create("claude-cli", dir.toString(), "Parent", 1);
        host.records.put(r.id(), r);
        return r;
    }

    @Test
    void aProposalIsKeptAndStartsNothingUntilStart() {
        SessionRecord parent = chat();
        assertNull(proposals.refusal(parent));
        TranscriptEvent.Proposal event = proposals.propose(parent.id(), "Docs", "Write the docs", true);
        assertTrue(event.id().startsWith("p-"));
        assertEquals(List.of(), host.started, "proposing starts nothing");
        SessionExtras.Proposal kept = host.records.get(parent.id()).extras().proposal(event.id());
        assertNotNull(kept);
        assertEquals("Write the docs", kept.brief());
        assertTrue(proposals.actionsFor(parent.id()).open(event.id()));

        proposals.actionsFor(parent.id()).start(event.id());
        assertEquals(List.of(parent.id() + " Docs"), host.started, "Start: a side session of the chat, titled");
        AdeNewSessionDialog.Request request = host.lastRequest;
        assertNotNull(request);
        assertEquals("Write the docs", request.prompt(), "the brief is its first prompt");
        assertTrue(request.worktree(), "in a worktree, as proposed");
        assertNull(host.records.get(parent.id()).extras().proposal(event.id()), "a started proposal goes");
        assertFalse(proposals.actionsFor(parent.id()).open(event.id()));

        proposals.start(parent.id(), event.id());
        assertEquals(1, host.started.size(), "a second Start starts nothing");
        assertEquals(tr("ade.proposal.gone"), host.said.getLast());
    }

    /**
     * The window writes a record off the FX thread, so an agent proposing several at once is checked against a record
     * that does not hold the last ones yet: the cap counts those too. It let a fourth through on CI.
     */
    @Test
    void theCapCountsProposalsWhoseWriteHasNotLanded() {
        SessionRecord parent = chat();
        host.deferred = true;
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < SessionExtras.MAX_PROPOSALS; i++) {
            assertNull(proposals.refusal(host.records.get(parent.id())), "proposal " + i);
            ids.add(proposals.propose(parent.id(), "T" + i, "B" + i, false).id());
        }
        assertEquals(List.of(), host.records.get(parent.id()).extras().proposals(), "none written yet");
        assertNotNull(proposals.refusal(host.records.get(parent.id())), "a fourth is refused before the writes land");

        host.land();
        assertEquals(3, host.records.get(parent.id()).extras().proposals().size());
        assertNotNull(proposals.refusal(host.records.get(parent.id())), "and after");

        proposals.dismiss(parent.id(), ids.getFirst());
        host.land();
        assertNull(proposals.refusal(host.records.get(parent.id())), "a dismissed one makes room");
    }

    @Test
    void atMostThreeAreOpenAndAnExpiredOneMakesRoom() {
        SessionRecord parent = chat();
        for (int i = 0; i < SessionExtras.MAX_PROPOSALS; i++) {
            proposals.propose(parent.id(), "T" + i, "B" + i, false);
            now.addAndGet(DAY);
        }
        String refused = proposals.refusal(host.records.get(parent.id()));
        assertNotNull(refused, "a fourth is refused");
        assertTrue(refused.contains("3 proposals waiting"), refused);
        proposals.propose(parent.id(), "over", "the cap", false);
        assertEquals(3, host.records.get(parent.id()).extras().proposals().size(), "the cap is checked as it is kept");

        now.addAndGet(4 * DAY + DAY / 2); // the first is seven and a half days old, the second six and a half
        assertNull(proposals.refusal(host.records.get(parent.id())), "an expired one no longer counts");
        String firstId =
                host.records.get(parent.id()).extras().proposals().getFirst().id();
        assertFalse(proposals.actionsFor(parent.id()).open(firstId), "an expired card no longer opens");
        proposals.start(parent.id(), firstId);
        assertEquals(List.of(), host.started, "an expired proposal never starts");
        proposals.listed(List.copyOf(host.records.values()));
        assertEquals(2, host.records.get(parent.id()).extras().proposals().size(), "listing drops it from the record");
    }

    @Test
    void dismissDropsItAndAnArchivedChatsCardsAreClosed() {
        SessionRecord parent = chat();
        String id = proposals.propose(parent.id(), "Docs", "B", true).id();
        proposals.dismiss(parent.id(), id);
        assertTrue(host.records.get(parent.id()).extras().proposals().isEmpty());
        assertEquals(tr("ade.proposal.dismissed"), host.said.getLast());
        String other = proposals.propose(parent.id(), "More", "B", true).id();
        host.update(parent.id(), r -> r.withArchived(true));
        assertFalse(proposals.actionsFor(parent.id()).open(other));
    }

    @Test
    void aProposalInAFolderWithNoProjectStartsWithoutAWorktree() {
        SessionRecord parent = SessionRecord.create("claude-cli", "", "No folder", 1);
        host.records.put(parent.id(), parent);
        SessionExtras.Proposal p = new SessionExtras.Proposal("p-1", "t", "b", true, 0);
        assertFalse(AdeProposals.request(parent, p).worktree(), "no folder, no worktree");
    }

    @Test
    void showPaneNamesTheWindowsPanesAndConfinesAFileToTheSessionsFolder() throws Exception {
        assertEquals("runTest", AdeSessionTools.paneId("run"));
        assertEquals("diff", AdeSessionTools.paneId("diff"));
        Path folder = Files.createDirectories(dir.resolve("p")).toRealPath();
        Files.writeString(folder.resolve("A.java"), "class A {}");
        Files.writeString(dir.resolve("secret.txt"), "x");
        SessionRecord r = SessionRecord.create("claude-cli", folder.toString(), "t", 1);
        assertEquals(folder.resolve("A.java"), AdeSessionTools.fileIn(r, "A.java"));
        assertEquals(
                folder.resolve("A.java"),
                AdeSessionTools.fileIn(r, folder.resolve("A.java").toString()));
        assertNull(AdeSessionTools.fileIn(r, "../secret.txt"), "outside the folder");
        assertNull(AdeSessionTools.fileIn(r, dir.resolve("secret.txt").toString()));
        assertNull(AdeSessionTools.fileIn(r, "B.java"), "no such file");
        assertNull(AdeSessionTools.fileIn(r, "."), "a folder is no file");
        assertNull(AdeSessionTools.fileIn(SessionRecord.create("claude-cli", "", "t", 1), "A.java"), "no folder");
    }

    @Test
    void showPaneConfinesAFileToTheSessionsFolderByRealPath() throws Exception {
        Path real = Files.createDirectories(dir.resolve("real"));
        Path folder = Files.createDirectories(real.resolve("p"));
        Path a = Files.writeString(folder.resolve("A.java"), "class A {}");
        Path secret = Files.writeString(dir.resolve("secret.txt"), "x");
        Path via;
        try {
            via = Files.createSymbolicLink(dir.resolve("via"), real);
            Files.createSymbolicLink(folder.resolve("escape.txt"), secret);
        } catch (UnsupportedOperationException | java.io.IOException | SecurityException noLinks) {
            return; // Windows without the right to make links
        }
        SessionRecord r = SessionRecord.create("claude-cli", folder.toString(), "t", 1);
        assertNull(AdeSessionTools.fileIn(r, "escape.txt"), "a link in the folder that leads out");

        // macOS names its temp folder /var/..., really /private/var/...: the record and the agent may each spell it
        // either way, and the file is named under the folder as the record spells it.
        Path linked = via.resolve("p");
        SessionRecord throughLink = SessionRecord.create("claude-cli", linked.toString(), "t", 1);
        assertEquals(
                linked.resolve("A.java"),
                AdeSessionTools.fileIn(throughLink, a.toRealPath().toString()));
        assertEquals(linked.resolve("A.java"), AdeSessionTools.fileIn(throughLink, "A.java"));
        assertEquals(
                folder.resolve("A.java"),
                AdeSessionTools.fileIn(r, linked.resolve("A.java").toString()));
        assertNull(AdeSessionTools.fileIn(throughLink, "escape.txt"));
    }
}
