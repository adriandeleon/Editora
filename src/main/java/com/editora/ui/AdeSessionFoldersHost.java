package com.editora.ui;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.UnaryOperator;

import javafx.scene.Node;
import javafx.stage.DirectoryChooser;
import javafx.stage.Window;

import com.editora.config.PathDisplay;
import com.editora.config.Settings;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The window's side of a session's extra folders ({@link AdeSessionFolders}, G16) and of its Tools popover
 * ({@link Tools}, {@link AdeMcpServers}, G17): the focused side's session, the catalog, trust, the dialogs and the
 * echo area. FX thread.
 */
final class AdeSessionFoldersHost implements AdeSessionFolders.Host {

    /** Test seam: answers the folder chooser instead of a dialog. */
    static java.util.function.@Nullable Function<@Nullable Path, @Nullable Path> chooseForTest;

    /** Test seam: answers which folder to remove instead of a dialog. */
    static java.util.function.@Nullable Function<List<String>, @Nullable String> removeForTest;

    private final AdeSessions sessions;

    AdeSessionFoldersHost(AdeSessions sessions) {
        this.sessions = sessions;
    }

    @Override
    public @Nullable SessionRecord shown() {
        AdeChat chat = sessions.focusedChat();
        return chat == null ? null : sessions.recordOf(chat.id).orElse(null);
    }

    @Override
    public boolean inIde(String id) {
        AdeChat chat = sessions.focusedChat();
        return chat != null && chat.id.equals(id) && chat.ide != null;
    }

    @Override
    public void update(String id, UnaryOperator<SessionRecord> change) {
        sessions.update(id, change);
    }

    @Override
    public boolean trust(Path folder) {
        return sessions.chatOwner().trust(folder);
    }

    @Override
    public @Nullable Path chooseFolder(@Nullable Path from) {
        var seam = chooseForTest;
        if (seam != null) {
            return seam.apply(from);
        }
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle(tr("ade.folders.chooseTitle"));
        if (from != null && Files.isDirectory(from)) {
            chooser.setInitialDirectory(from.toFile());
        }
        File picked = chooser.showDialog(sessions.ownerWindow());
        return picked == null ? null : picked.toPath();
    }

    @Override
    public void chooseRemoval(List<String> folders, java.util.function.Consumer<String> chosen) {
        var seam = removeForTest;
        if (seam != null) {
            String picked = seam.apply(folders);
            if (picked != null) {
                chosen.accept(picked);
            }
            return;
        }
        OverlayHost layer = sessions.overlayHost();
        Window owner = sessions.ownerWindow();
        if (layer == null || owner == null) {
            return; // not built into a window yet: nowhere to show the picker
        }
        QuickOpen<String> picker = new QuickOpen<>(
                tr("command." + AdeSessionFolders.REMOVE),
                tr("ade.folders.removeWhich"),
                () -> folders,
                PathDisplay::collapseHome,
                f -> "",
                f -> {
                    if (f != null) {
                        chosen.accept(f);
                    }
                });
        picker.setOverlayHost(layer);
        picker.show(owner);
    }

    @Override
    public boolean restart(String id) {
        return sessions.restartForFolders(id);
    }

    @Override
    public void say(String text) {
        sessions.echoArea().say(text);
    }

    /** The Tools popover's side ({@link AdeMcpServers.Host}). */
    static final class Tools implements AdeMcpServers.Host {
        private final AdeSessions sessions;

        Tools(AdeSessions sessions) {
            this.sessions = sessions;
        }

        @Override
        public AdeMcpServers.@Nullable Target shown() {
            AdeChat chat = sessions.focusedChat();
            AgentSession s = chat == null ? null : chat.session;
            return s == null ? null : AdeMcpServers.Target.of(s);
        }

        @Override
        public String editoraLine(AdeMcpServers.Target session) {
            return editoraLine(session.agent(), sessions.sharedConfig().getSettings());
        }

        /** Whether an agent session gets Editora's tools, in words: built in, given, or off and where. Pure. */
        static String editoraLine(com.editora.agent.AcpAgentRegistry.AgentDef agent, Settings settings) {
            if (agent.inProcess()) {
                return tr("ade.tools.editora.builtIn");
            }
            if (!settings.isMcpSupport()) {
                return tr("ade.tools.editora.serverOff");
            }
            return settings.isAgentEditoraTools() ? tr("ade.tools.editora.on") : tr("ade.tools.editora.off");
        }

        @Override
        public @Nullable Node anchor() {
            AdeSessionHeader header = sessions.focusedHeader();
            return header.isVisible() ? header : null;
        }

        @Override
        public void say(String text) {
            sessions.echoArea().say(text);
        }
    }
}
