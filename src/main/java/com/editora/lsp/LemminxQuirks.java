package com.editora.lsp;

import java.util.Map;

import org.eclipse.lsp4j.ClientCapabilities;
import org.eclipse.lsp4j.ConfigurationItem;
import org.eclipse.lsp4j.ExecuteCommandCapabilities;
import org.jspecify.annotations.Nullable;

/**
 * lemminx's quirks (the XML server, and the pom server, which is lemminx too — {@link MavenPomQuirks}): its commands
 * need dynamic {@code workspace/executeCommand} registration, its {@code xml} object is pushed and answered from
 * {@link XmlServerSettings}, and its client commands ({@link XmlServer#CLIENT_COMMANDS}) are carried out by the
 * window.
 */
class LemminxQuirks implements ServerQuirks {

    /**
     * lemminx registers its commands ({@code xml.validation.current.file}, {@code xml.associate.grammar.insert}, …)
     * only with a client that declares dynamic {@code workspace/executeCommand} registration, and has no static
     * {@code executeCommandProvider}, so without it none could run.
     */
    @Override
    public void adjustClientCapabilities(ClientCapabilities capabilities) {
        capabilities.getWorkspace().setExecuteCommand(new ExecuteCommandCapabilities(true));
    }

    @Override
    public void settingChanged(LanguageServerSession session, Setting setting) {
        if (setting == Setting.XML && session.ready()) {
            session.pushConfiguration();
        }
    }

    /** lemminx's own {@code xml} object once it has one; for a pom, with lemminx-maven's. */
    @Override
    public @Nullable Map<String, Object> settingsPush(LanguageServerSession session) {
        Map<String, Object> xml = session.settings().xmlSettings();
        return xml != null ? Map.of(XmlServerSettings.SECTION, xml) : ServerQuirks.super.settingsPush(session);
    }

    @Override
    public @Nullable Object configurationAnswer(LanguageServerSession session, ConfigurationItem item) {
        Object answer = ServerQuirks.super.configurationAnswer(session, item);
        if (answer == null) {
            answer = XmlServerSettings.answer(
                    session.settings().xmlSettings(),
                    item.getSection(),
                    item.getScopeUri() == null ? null : session.indentForUri(item.getScopeUri()));
        }
        return answer;
    }

    @Override
    public boolean runsClientCommand(String command) {
        return XmlServer.CLIENT_COMMANDS.contains(command);
    }
}
