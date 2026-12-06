package com.editora.lsp;

import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

import org.eclipse.lsp4j.ConfigurationItem;
import org.jspecify.annotations.Nullable;

/**
 * typescript-language-server's quirks: its settings are {@link TypeScriptServer#settings}'s and its
 * {@code workspace/configuration} answers {@link TypeScriptServer#answer}'s, its source actions are asked for by
 * kind, and a tsserver that died is made the crash it is.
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
     * crash-loop cap) and said in the status line.
     */
    @Override
    public void onLogMessage(LanguageServerSession session, @Nullable String message) {
        if (!session.isDisposed() && TypeScriptServer.tsserverDied(message)) {
            LOG.warning("[" + session.serverId() + "] " + message + " — restarting the server");
            session.destroyProcess();
        }
    }
}
