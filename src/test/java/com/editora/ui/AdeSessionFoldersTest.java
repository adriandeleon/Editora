package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

import com.editora.agent.AcpAgentRegistry;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A session's extra folders (G16): Add Folder… trusts, keeps and restarts; Remove Folder… forgets; both grayed with
 * the reason for an agent that takes none, a session run in an IDE window, or (Remove) one with none; and the header's
 * tooltip lists them.
 */
class AdeSessionFoldersTest {

    @TempDir
    Path tmp;

    private final class Fake implements AdeSessionFolders.Host {
        @Nullable
        SessionRecord shown;

        boolean ide;
        boolean trusts = true;
        boolean busy;

        @Nullable
        Path pick;

        @Nullable
        String removal;

        final List<String> said = new ArrayList<>();
        final List<Path> asked = new ArrayList<>();
        final List<String> restarted = new ArrayList<>();

        @Override
        public @Nullable SessionRecord shown() {
            return shown;
        }

        @Override
        public boolean inIde(String id) {
            return ide;
        }

        @Override
        public void update(String id, UnaryOperator<SessionRecord> change) {
            SessionRecord r = shown;
            if (r != null && r.id().equals(id)) {
                shown = change.apply(r);
            }
        }

        @Override
        public boolean trust(Path folder) {
            asked.add(folder);
            return trusts;
        }

        @Override
        public @Nullable Path chooseFolder(@Nullable Path from) {
            return pick;
        }

        @Override
        public void chooseRemoval(List<String> folders, java.util.function.Consumer<String> chosen) {
            String r = removal;
            if (r != null) {
                chosen.accept(r);
            }
        }

        @Override
        public boolean restart(String id) {
            restarted.add(id);
            return busy;
        }

        @Override
        public void say(String text) {
            said.add(text);
        }
    }

    private SessionRecord session(String agent) {
        return SessionRecord.create(agent, tmp.resolve("app").toString(), "t", 1L);
    }

    @Test
    void addTrustsKeepsAndRestartsTheAgent() {
        Fake host = new Fake();
        AdeSessionFolders folders = new AdeSessionFolders(host);
        host.shown = session("claude-cli");
        Path lib = tmp.resolve("lib");
        host.pick = lib;
        assertNull(folders.reason(AdeSessionFolders.ADD));
        folders.add();
        SessionRecord after = host.shown;
        assertEquals(List.of(lib.toString()), after == null ? null : after.extraFolders());
        assertEquals(List.of(lib), host.asked, "trusted first, as the main folder");
        assertEquals(1, host.restarted.size());
        assertTrue(host.said.getLast().contains("lib"), host.said.toString());

        folders.add(); // the same folder again
        assertEquals(1, host.shown.extraFolders().size());
        assertEquals(1, host.restarted.size(), "nothing changed, nothing restarted");

        host.pick = tmp.resolve("app"); // its own folder
        folders.add();
        assertEquals(1, host.shown.extraFolders().size());

        host.pick = tmp.resolve("untrusted");
        host.trusts = false;
        folders.add();
        assertEquals(1, host.shown.extraFolders().size(), "a folder not trusted is not added");

        host.trusts = true;
        host.busy = true;
        host.pick = tmp.resolve("docs");
        folders.add();
        assertEquals(2, host.shown.extraFolders().size());
        assertEquals(
                tr(
                        "ade.folders.addedAfterTurn",
                        com.editora.config.PathDisplay.collapseHome(
                                tmp.resolve("docs").toString())),
                host.said.getLast());
        assertTrue(
                AdeSessionFolders.projectTip(host.shown).contains(lib.toString()), "the header's tooltip names them");

        host.removal = lib.toString();
        host.busy = false;
        assertNull(folders.reason(AdeSessionFolders.REMOVE));
        folders.remove();
        assertEquals(List.of(tmp.resolve("docs").toString()), host.shown.extraFolders());
    }

    @Test
    void otherAgentsAndIdeSessionsAreGrayedWithTheReason() {
        Fake host = new Fake();
        AdeSessionFolders folders = new AdeSessionFolders(host);
        assertEquals(tr("ade.session.noneOpen"), folders.reason(AdeSessionFolders.ADD));
        host.shown = session("gemini");
        String why = folders.reason(AdeSessionFolders.ADD);
        assertEquals(AdeSessionFolders.whyNot(AcpAgentRegistry.from("gemini")), why);
        assertTrue(why != null && why.contains("ACP"), why);
        folders.add();
        assertEquals(why, host.said.getLast(), "the command says why it did nothing");
        assertNull(AdeSessionFolders.whyNot(AcpAgentRegistry.AgentDef.CLAUDE_CLI));

        host.shown = session("claude-cli");
        assertEquals(tr("ade.folders.why.none"), folders.reason(AdeSessionFolders.REMOVE));
        host.ide = true;
        assertEquals(tr("ade.folders.why.ide"), folders.reason(AdeSessionFolders.ADD));
        assertNull(folders.reason("ade.session.review"), "not its command");
        assertEquals(session("claude-cli").projectFolder(), AdeSessionFolders.projectTip(session("claude-cli")));
    }
}
