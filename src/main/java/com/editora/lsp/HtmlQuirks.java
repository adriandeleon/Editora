package com.editora.lsp;

import java.util.Map;

import org.eclipse.lsp4j.ConfigurationItem;
import org.jspecify.annotations.Nullable;

/**
 * The HTML server's quirks: its settings come from {@link HtmlServerSettings} — pushed when they change, which makes
 * it drop every document's cached answer and ask again (D3), and answered per document with that document's wrap
 * column and final newline.
 */
final class HtmlQuirks implements ServerQuirks {

    @Override
    public void settingChanged(LanguageServerSession session, Setting setting) {
        if (setting == Setting.HTML && session.ready()) {
            session.pushConfiguration();
        }
    }

    /** VS Code's defaults and the user's; the server re-asks per document. */
    @Override
    public Map<String, Object> settingsPush(LanguageServerSession session) {
        return session.settings().htmlSettings().push();
    }

    /** Per document: its wrap column and final newline. */
    @Override
    public @Nullable Object configurationAnswer(LanguageServerSession session, ConfigurationItem item) {
        return session.settings().htmlSettings().answer(item.getSection(), session.indentForUri(item.getScopeUri()));
    }
}
