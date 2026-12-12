package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

import com.editora.agent.AcpAgentRegistry;
import com.editora.config.PathDisplay;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * A session's extra folders (docs/ade-sessions.md, "More folders"; gap G16): folders the agent works in beside its own,
 * chosen in New session or with the Session menu's Add Folder…, kept in the session's record and listed in the header's
 * project tooltip. The Claude Code CLI gets each as {@code --add-dir} when it starts; the CLI has no way to add one to
 * a running session, so an idle session's agent is let go and resumes with them on the next prompt, and a busy one's
 * after its turn. Each is trusted first, asked as the session's own folder is. Other agents have no such option over
 * ACP: the commands are grayed for them, saying so. FX thread.
 */
final class AdeSessionFolders {

    /** Add Folder…: {@code command.ade.session.addFolder}. */
    static final String ADD = "ade.session.addFolder";

    /** Remove Folder…: {@code command.ade.session.removeFolder}. */
    static final String REMOVE = "ade.session.removeFolder";

    /** What the commands need from the window. */
    interface Host {
        /** The record of the session the focused side shows, or null. */
        @Nullable
        SessionRecord shown();

        /** Whether the shown session runs in an IDE window (its agent is the window's, which takes no extra folders). */
        boolean inIde(String id);

        void update(String id, UnaryOperator<SessionRecord> change);

        /** Asks to trust {@code folder}, as for a session's own folder; false when the user declined. */
        boolean trust(Path folder);

        /** Asks for a folder, starting at {@code from}; null when the user cancelled. */
        @Nullable
        Path chooseFolder(@Nullable Path from);

        /** Asks which of {@code folders} to remove, then gives it to {@code chosen}; nothing when the user cancels. */
        void chooseRemoval(List<String> folders, java.util.function.Consumer<String> chosen);

        /**
         * Starts session {@code id}'s agent again so it takes its folders: at once when it is idle, else after its
         * turn. Returns true when it waits for the turn.
         */
        boolean restart(String id);

        void say(String text);
    }

    private final Host host;

    AdeSessionFolders(Host host) {
        this.host = host;
    }

    /** Why {@code agent} takes no extra folders, or null when it does (the Claude Code CLI). Pure. */
    static @Nullable String whyNot(AcpAgentRegistry.AgentDef agent) {
        return agent.claudeCli() ? null : tr("ade.folders.why.agent", agent.displayName());
    }

    /** Why command {@code id} cannot act on the shown session now, or null; null too for a command not of this class. */
    @Nullable
    String reason(String id) {
        if (!id.equals(ADD) && !id.equals(REMOVE)) {
            return null;
        }
        SessionRecord r = host.shown();
        if (r == null) {
            return tr("ade.session.noneOpen");
        }
        if (host.inIde(r.id())) {
            return tr("ade.folders.why.ide");
        }
        String why = whyNot(AcpAgentRegistry.from(r.agentId()));
        if (why != null) {
            return why;
        }
        if (r.projectFolder().isBlank()) {
            return tr("ade.folders.why.noFolder");
        }
        return id.equals(REMOVE) && r.extraFolders().isEmpty() ? tr("ade.folders.why.none") : null;
    }

    /** Add Folder…: asks for a folder, trusts it, keeps it and has the agent start again with it. */
    void add() {
        String why = reason(ADD);
        SessionRecord r = host.shown();
        if (why != null || r == null) {
            host.say(why != null ? why : tr("ade.session.noneOpen"));
            return;
        }
        Path picked = host.chooseFolder(Path.of(r.projectFolder()).getParent());
        if (picked == null) {
            return;
        }
        Path folder = picked.toAbsolutePath().normalize();
        String own = r.worktreeFolder() != null ? r.worktreeFolder() : r.projectFolder();
        if (folder.equals(Path.of(own).toAbsolutePath().normalize())
                || r.extraFolders().contains(folder.toString())) {
            host.say(tr("ade.folders.already", PathDisplay.collapseHome(folder.toString())));
            return;
        }
        if (!host.trust(folder)) {
            host.say(tr("ade.folders.notTrusted", PathDisplay.collapseHome(folder.toString())));
            return;
        }
        List<String> next = new ArrayList<>(r.extraFolders());
        next.add(folder.toString());
        host.update(r.id(), rec -> rec.withExtraFolders(next));
        boolean later = host.restart(r.id());
        host.say(tr(
                later ? "ade.folders.addedAfterTurn" : "ade.folders.added",
                PathDisplay.collapseHome(folder.toString())));
    }

    /** Remove Folder…: asks which, forgets it and has the agent start again without it. */
    void remove() {
        String why = reason(REMOVE);
        SessionRecord r = host.shown();
        if (why != null || r == null) {
            host.say(why != null ? why : tr("ade.session.noneOpen"));
            return;
        }
        host.chooseRemoval(r.extraFolders(), gone -> {
            List<String> next = new ArrayList<>(r.extraFolders());
            next.remove(gone);
            host.update(r.id(), rec -> rec.withExtraFolders(next));
            boolean later = host.restart(r.id());
            host.say(
                    tr(later ? "ade.folders.removedAfterTurn" : "ade.folders.removed", PathDisplay.collapseHome(gone)));
        });
    }

    /** The header's project tooltip: the folder, then the extra folders when there are any. Pure. */
    static String projectTip(SessionRecord r) {
        String own = r.projectFolder().isBlank() ? tr("ade.sessions.noProject") : r.projectFolder();
        if (r.extraFolders().isEmpty()) {
            return own;
        }
        return own + "\n" + tr("ade.folders.tip", String.join("\n", r.extraFolders()));
    }
}
