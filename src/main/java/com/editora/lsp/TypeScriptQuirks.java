package com.editora.lsp;

import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

import org.eclipse.lsp4j.ConfigurationItem;
import org.jspecify.annotations.Nullable;

/**
 * typescript-language-server's quirks: its settings are {@link TypeScriptServer#settings}'s and its
 * {@code workspace/configuration} answers {@link TypeScriptServer#answer}'s, its source actions are asked for by
 * kind, a tsserver that died is made the crash it is, and one that ran out of memory is ended as that, which is not
 * restarted.
 */
final class TypeScriptQuirks implements ServerQuirks {

    /** The session's own logger: what the Debug Log shows of a session stays under one name. */
    private static final Logger LOG = Logger.getLogger(LanguageServerSession.class.getName());

    @Override
    public void settingChanged(LanguageServerSession session, Setting setting) {
        if (setting == Setting.TYPESCRIPT && session.ready()) {
            session.pushConfiguration();
        }
    }

    @Override
    public @Nullable Map<String, Object> settingsPush(LanguageServerSession session) {
        return session.settings().typeScriptSettings();
    }

    @Override
    public @Nullable Object configurationAnswer(LanguageServerSession session, ConfigurationItem item) {
        return TypeScriptServer.answer(
                item.getSection(), item.getScopeUri() == null ? null : session.indentForUri(item.getScopeUri()));
    }

    /**
     * typescript-language-server offers its source actions (fix all, add missing imports, organize) only when they
     * are asked for by kind.
     */
    @Override
    public List<String> defaultCodeActionKinds() {
        return TypeScriptServer.CODE_ACTION_KINDS;
    }

    /**
     * typescript-language-server outlives its tsserver and then answers everything empty: no diagnostics, hover,
     * outline or colours, and nothing said so. Ending it makes this the crash it is: restarted (within the
     * crash-loop cap) and said in the status line. A tsserver that ran out of memory is ended too, but marked: the
     * same project would fill the same heap again after every restart (three 4.6 GB bursts on VS Code's repository
     * before "keeps crashing"), so the manager says why and offers a larger heap instead
     * ({@link LspManager#setOnOutOfMemory}).
     */
    @Override
    public void onLogMessage(LanguageServerSession session, @Nullable String message) {
        if (session.isDisposed()) {
            return;
        }
        if (TypeScriptServer.tsserverOutOfMemory(message)) {
            LOG.warning("[" + session.serverId() + "] " + message + " — tsserver ran out of memory; not restarting it");
            session.markOutOfMemory();
            session.destroyProcess();
        } else if (TypeScriptServer.tsserverDied(message)) {
            LOG.warning("[" + session.serverId() + "] " + message + " — restarting the server");
            session.destroyProcess();
        }
    }

    /** typescript-language-server itself out of memory: V8's last words on its stderr, before the process ends. */
    @Override
    public void onStderr(LanguageServerSession session, String line) {
        if (TypeScriptServer.tsserverOutOfMemory(line)) {
            session.markOutOfMemory();
        }
    }
}
