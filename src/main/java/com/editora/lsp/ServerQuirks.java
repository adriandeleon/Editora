package com.editora.lsp;

import java.util.List;
import java.util.Map;

import org.eclipse.lsp4j.ClientCapabilities;
import org.eclipse.lsp4j.CodeAction;
import org.eclipse.lsp4j.Command;
import org.eclipse.lsp4j.ConfigurationItem;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.jspecify.annotations.Nullable;

/**
 * What one language server needs that the others do not: the points where a {@link LanguageServerSession} used to
 * branch on its server id. A session picks its quirks once, by server id ({@link #forServer}); a server with none
 * gets {@link #NONE}, whose every hook does what the session does for any server. Each hook is called where the
 * branch was, with the session it serves.
 *
 * <p>JSON-RPC extensions any server may send (jdtls's {@code language/*}, Metals' {@code metals/*}) are not here:
 * a session answers them whoever its server is ({@link JdtlsExtensions}, {@link MetalsExtensions}).
 */
interface ServerQuirks {

    /** The settings a {@link LanguageServerSession} pushes a running server when they change. */
    enum Setting {
        /** bash-language-server's {@code bashIde} section. */
        BASH_IDE,
        /** Pyright's interpreter (the session's or a joined folder's) and its diagnostics mode. */
        PYTHON,
        /** jdtls's preferences and the project's style. */
        JAVA,
        /** lemminx's {@code xml} object. */
        XML,
        /** The HTML server's settings. */
        HTML,
        /** typescript-language-server's settings. */
        TYPESCRIPT
    }

    /** A server with no quirks: every hook does what the session does for any server. */
    ServerQuirks NONE = new ServerQuirks() {};

    /** The quirks of the server {@code serverId} names: a new object per session, as some keep state. */
    static ServerQuirks forServer(@Nullable String serverId) {
        if (serverId == null) {
            return NONE;
        }
        return switch (serverId) {
            case LspServerRegistry.JAVA_SERVER_ID -> new JdtlsQuirks();
            case BashShims.SERVER_ID -> new BashQuirks();
            case PythonQuirks.SERVER_ID -> new PythonQuirks();
            case TypeScriptServer.SERVER_ID -> new TypeScriptQuirks();
            case XmlServerSettings.SERVER_ID -> new LemminxQuirks();
            case LspServerRegistry.MAVEN_POM_SERVER_ID -> new MavenPomQuirks();
            case HtmlServerSettings.SERVER_ID -> new HtmlQuirks();
            case SpringBootServer.SERVER_ID -> SpringBootQuirks.INSTANCE;
            default -> NONE;
        };
    }

    /** Adds what this server must be told it may do to the capabilities every server is told. */
    default void adjustClientCapabilities(ClientCapabilities capabilities) {}

    /**
     * {@code setting} changed on {@code session}. A server that reads it is pushed it when running (and anything
     * else the change needs); any other ignores it.
     */
    default void settingChanged(LanguageServerSession session, Setting setting) {}

    /**
     * Runs {@code push}, a settings push asked for on this thread, somewhere else when this thread must not do the
     * work; true when it was handed off (the caller then stops).
     */
    default boolean pushElsewhere(Runnable push) {
        return false;
    }

    /**
     * The settings {@code workspace/didChangeConfiguration} pushes this server, or null for none: by default
     * {@link LspServerSettings#push}'s for the server.
     */
    default @Nullable Map<String, Object> settingsPush(LanguageServerSession session) {
        SessionSettings s = session.settings();
        return LspServerSettings.push(
                session.serverId(),
                s.javaOnTypeFormatting(),
                session.effectiveBashIde(),
                s.pythonPath(),
                s.pythonWorkspaceDiagnostics());
    }

    /**
     * The answer for one {@code workspace/configuration} item, null to let the server keep its own default: by
     * default {@link LspServerSettings#answer}'s.
     */
    default @Nullable Object configurationAnswer(LanguageServerSession session, ConfigurationItem item) {
        return LspServerSettings.answer(
                session.serverId(),
                item.getSection(),
                session.effectiveBashIde(),
                session.pythonPathForScope(item.getScopeUri()),
                session.settings().pythonWorkspaceDiagnostics());
    }

    /** The server's first {@code workspace/configuration} has been answered. */
    default void configurationAnswered(LanguageServerSession session) {}

    /** The kinds a code action request asks for when the caller named none (null: whatever the server offers). */
    default @Nullable List<String> defaultCodeActionKinds() {
        return null;
    }

    /** Puts the code actions the server answered for {@code uri} (a key) into the editor's terms, in place. */
    default void adjustCodeActions(
            LanguageServerSession session, String uri, List<Either<Command, CodeAction>> actions) {}

    /** Puts published diagnostics into the editor's terms, or drops some, in place. */
    default void adjustDiagnostics(LanguageServerSession session, PublishDiagnosticsParams diagnostics) {}

    /**
     * Whether the server reads {@code includeDeclaration: false} as "without the occurrence at the request
     * position", so Find References asks with the declaration and leaves it out itself.
     */
    default boolean dropsRequestedOccurrence() {
        return false;
    }

    /** The server logged {@code message} ({@code window/logMessage}), before the session records and logs it. */
    default void onLogMessage(LanguageServerSession session, @Nullable String message) {}

    /** The server wrote {@code line} to stderr (on the session's stderr reader, before its exit is reported). */
    default void onStderr(LanguageServerSession session, String line) {}

    /** How a warning or error the server logged is written to the Debug Log. */
    default @Nullable String loggedText(@Nullable String message) {
        return message;
    }

    /** Whether {@code command} is one the window carries out for this server (a client command). */
    default boolean runsClientCommand(String command) {
        return false;
    }

    /** Whether the server imports a project after its handshake and says when that is done ({@code language/status}). */
    default boolean importsProject() {
        return false;
    }
}
