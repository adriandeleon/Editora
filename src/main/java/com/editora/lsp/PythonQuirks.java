package com.editora.lsp;

/**
 * Pyright's quirks: its interpreter and diagnostics mode pushed when they change (it re-reads its configuration and
 * re-resolves every import), and Find References asked with the declaration, as it reads {@code
 * includeDeclaration: false} as "without the occurrence at the request position" (Python 2 C102).
 */
final class PythonQuirks implements ServerQuirks {

    /** The Python server's id. */
    static final String SERVER_ID = "python";

    @Override
    public void settingChanged(LanguageServerSession session, Setting setting) {
        if (setting == Setting.PYTHON && session.ready()) {
            session.pushConfiguration();
        }
    }

    @Override
    public boolean dropsRequestedOccurrence() {
        return true;
    }
}
