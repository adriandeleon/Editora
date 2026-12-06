package com.editora.lsp;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import org.eclipse.lsp4j.CodeAction;
import org.eclipse.lsp4j.Command;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.jsonrpc.messages.Either;

/**
 * bash-language-server's quirks: its {@code bashIde} section pushed with every open document sent again (5.6
 * re-lints only the one it heard of last, B8), every open document sent again once its first configuration is
 * answered, ShellCheck's code-point columns turned into UTF-16 ones (B2), and Find References asked with the
 * declaration (it reads {@code includeDeclaration: false} as "without the requested occurrence").
 */
final class BashQuirks implements ServerQuirks {

    /** Whether the Bash server's first {@code workspace/configuration} has been answered. */
    private final AtomicBoolean configuredOnce = new AtomicBoolean();

    /**
     * A running Bash server gets a changed {@code bashIde} pushed; it re-reads its configuration, and every open
     * document is sent again: 5.6 re-lints only the document it heard of last (B8).
     */
    @Override
    public void settingChanged(LanguageServerSession session, Setting setting) {
        if (setting == Setting.BASH_IDE && session.ready()) {
            session.pushConfiguration();
            // 5.6 re-lints only the document it heard of last; every other tab kept what the old settings said (B8)
            session.resyncOpenDocuments();
        }
    }

    /**
     * bash-language-server lints nothing that arrives before it has its configuration and then only the document it
     * heard of last, so every tab opened while it started — a restored session, several files opened at once, a
     * restart — showed no problems until it was edited. Each open document is sent again, unchanged, once, which the
     * server lints like any change.
     */
    @Override
    public void configurationAnswered(LanguageServerSession session) {
        if (configuredOnce.compareAndSet(false, true)) {
            session.clientThread().execute(session::resyncOpenDocuments);
        }
    }

    /** ShellCheck's fixes count code points (B2). */
    @Override
    public void adjustCodeActions(
            LanguageServerSession session, String uri, List<Either<Command, CodeAction>> actions) {
        BashShims.codeActionsToUtf16(actions, session.wireUri(uri), session.shadow(uri));
    }

    /** ShellCheck's columns are code points (B2). */
    @Override
    public void adjustDiagnostics(LanguageServerSession session, PublishDiagnosticsParams diagnostics) {
        BashShims.diagnosticsToUtf16(diagnostics.getDiagnostics(), session.shadowOfWire(diagnostics.getUri()));
    }

    @Override
    public boolean dropsRequestedOccurrence() {
        return true;
    }
}
