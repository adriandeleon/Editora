package com.editora.lsp;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import org.eclipse.lsp4j.DiagnosticRegistrationOptions;
import org.eclipse.lsp4j.MessageParams;
import org.eclipse.lsp4j.MessageType;
import org.eclipse.lsp4j.ProgressParams;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.Registration;
import org.eclipse.lsp4j.RegistrationParams;
import org.eclipse.lsp4j.SemanticTokensLegend;
import org.eclipse.lsp4j.SemanticTokensWithRegistrationOptions;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.WorkDoneProgressBegin;
import org.eclipse.lsp4j.WorkDoneProgressEnd;
import org.eclipse.lsp4j.WorkDoneProgressNotification;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.jspecify.annotations.Nullable;

/**
 * Test-only bridge exposing {@code com.editora.lsp}'s package-private test seams to tests in other packages
 * (notably {@code com.editora.ui}, where {@code LspCoordinator} lives). Test sources only — no production
 * class references it.
 */
public final class LspTestHooks {

    private LspTestHooks() {}

    /** The {@code didChange} diff's {@link com.editora.perf.BlockingSites} name. */
    public static final String SYNC_DIFF_SITE = LazyChangeEvents.SITE;

    /** The encoding of a message on a session's writer thread, as {@link com.editora.perf.BlockingSites} hears it. */
    public static final String ENCODE_SITE = DeferredSyncConsumer.SITE;

    /**
     * Makes {@code manager} attach an in-process fake to every session it creates instead of forking a real
     * language server. Without this a coordinator test would fork whatever happens to be installed on the
     * machine running it.
     */
    public static List<FakeLanguageServer> useFakeSessions(LspManager manager) {
        return useFakeSessions(manager, caps());
    }

    public static List<FakeLanguageServer> useFakeSessions(LspManager manager, ServerCapabilities capabilities) {
        return useFakeSessions(manager, capabilities, fake -> {});
    }

    /**
     * As above, with {@code setup} given each fake before its session is attached: canned answers in place before a
     * request the code under test sends as soon as the session exists.
     */
    public static List<FakeLanguageServer> useFakeSessions(
            LspManager manager, ServerCapabilities capabilities, Consumer<FakeLanguageServer> setup) {
        List<FakeLanguageServer> created = new CopyOnWriteArrayList<>();
        manager.setSessionStarterForTest(session -> {
            FakeLanguageServer fake = new FakeLanguageServer();
            setup.accept(fake);
            created.add(fake);
            session.attachForTest(fake, capabilities);
        });
        return created; // grows as sessions are created, so a test can set canned responses on one
    }

    /**
     * As {@link #useFakeSessions(LspManager, ServerCapabilities)}, with each fake also answering the custom
     * {@code java/…} requests and notifications (which otherwise go to a launcher a fake session has not got).
     */
    public static List<FakeLanguageServer> useFakeSessionsWithRawRequests(
            LspManager manager, ServerCapabilities capabilities) {
        return useFakeSessionsWithRawRequests(manager, capabilities, fake -> {});
    }

    /** As above, with {@code setup} given each fake before its session is attached (its canned answers). */
    public static List<FakeLanguageServer> useFakeSessionsWithRawRequests(
            LspManager manager, ServerCapabilities capabilities, Consumer<FakeLanguageServer> setup) {
        List<FakeLanguageServer> created = new CopyOnWriteArrayList<>();
        manager.setSessionStarterForTest(session -> {
            FakeLanguageServer fake = new FakeLanguageServer();
            setup.accept(fake);
            created.add(fake);
            session.setRawSinkForTest(fake.rawSink());
            session.attachForTest(fake, capabilities);
        });
        return created;
    }

    /**
     * As {@link #useFakeSessions(LspManager, ServerCapabilities)}, with each fake at the other end of a pair of pipes,
     * as a real server is: what a session sends is encoded and written on its writer thread and read by LSP4J on the
     * fake's side. The fake hears each message on LSP4J's thread, a moment after it is sent.
     */
    public static List<FakeLanguageServer> useWiredFakeSessions(LspManager manager, ServerCapabilities capabilities) {
        List<FakeLanguageServer> created = new CopyOnWriteArrayList<>();
        manager.setSessionStarterForTest(session -> {
            FakeLanguageServer fake = new FakeLanguageServer();
            created.add(fake);
            try {
                session.attachWiredForTest(fake, capabilities);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        return created;
    }

    /**
     * {@code file}'s companion server sends {@code edit} as a {@code workspace/applyEdit}, as the Spring Boot server
     * does while its upgrade command runs: the answer it gets is whether the edit was applied.
     */
    public static CompletableFuture<Boolean> companionAppliesEdit(
            LspManager manager, Path file, org.eclipse.lsp4j.WorkspaceEdit edit) {
        LanguageServerSession s = manager.companions.of(LspManager.uri(file));
        return s.applyEdit(new org.eclipse.lsp4j.ApplyWorkspaceEditParams(edit))
                .thenApply(org.eclipse.lsp4j.ApplyWorkspaceEditResponse::isApplied);
    }

    /** As {@link #companionAppliesEdit}, played by the server {@code file} is open on (it has no companion). */
    public static CompletableFuture<Boolean> ownServerAppliesEdit(
            LspManager manager, Path file, org.eclipse.lsp4j.WorkspaceEdit edit) {
        return manager.sessionForTest(file)
                .applyEdit(new org.eclipse.lsp4j.ApplyWorkspaceEditParams(edit))
                .thenApply(org.eclipse.lsp4j.ApplyWorkspaceEditResponse::isApplied);
    }

    /** Plays the server serving {@code serving} publishing {@code params} (for any file of its project). */
    public static void publishDiagnostics(LspManager manager, Path serving, PublishDiagnosticsParams params) {
        manager.sessionForTest(serving).publishDiagnostics(params);
    }

    /** Plays {@code file}'s server beginning ({@code begin}) or ending work-done progress {@code token}. */
    public static void progress(LspManager manager, Path file, String token, boolean begin) {
        org.eclipse.lsp4j.WorkDoneProgressNotification value =
                begin ? new org.eclipse.lsp4j.WorkDoneProgressBegin() : new org.eclipse.lsp4j.WorkDoneProgressEnd();
        if (value instanceof org.eclipse.lsp4j.WorkDoneProgressBegin b) {
            b.setTitle("Indexing");
        }
        manager.sessionForTest(file)
                .notifyProgress(new org.eclipse.lsp4j.ProgressParams(
                        org.eclipse.lsp4j.jsonrpc.messages.Either.forLeft(token),
                        org.eclipse.lsp4j.jsonrpc.messages.Either.forLeft(value)));
    }

    /** Makes {@code other} share {@code manager}'s servers, as a second window of the process does. */
    public static void shareServers(LspManager manager, LspManager other) {
        manager.shareServersForTest(other);
    }

    /** Opens a question from {@code file}'s server (an import to choose), answered when the result completes. */
    public static CompletableFuture<Object> openQuestion(LspManager manager, Path file) {
        return manager.sessionForTest(file).askForTest(new CompletableFuture<>());
    }

    /** The document URI the manager sends for {@code file}. */
    public static String uri(Path file) {
        return DocumentUris.of(file);
    }

    /**
     * Plays the server serving {@code file} having started on a folder that was not trusted (see {@link
     * UntrustedBuilds}): jdtls with its imports off and a build it did not load, any other gated server untrusted.
     */
    public static void startedUntrusted(LspManager manager, Path file, boolean buildPresent) {
        LanguageServerSession s = manager.sessionForTest(file);
        boolean importsOff = UntrustedBuilds.importsOff(s.serverId(), false);
        s.setStartTrust(false, importsOff, buildPresent);
    }

    /** The project root of the server serving {@code file}. */
    public static Path sessionRoot(LspManager manager, Path file) {
        return manager.sessionForTest(file).root();
    }

    /** Plays the server serving {@code file} logging an error ({@code window/logMessage}). */
    public static void logError(LspManager manager, Path file, String message) {
        manager.sessionForTest(file).logMessage(new MessageParams(MessageType.Error, message));
    }

    /** Plays jdtls's {@code language/status} Error for {@code file}'s server: an import that threw. */
    public static void statusError(LspManager manager, Path file, String message) {
        LanguageServerSession.LanguageStatus status = new LanguageServerSession.LanguageStatus();
        status.type = "Error";
        status.message = message;
        manager.sessionForTest(file).languageStatus(status);
    }

    /** Plays jdtls's SourceInvalidated event for {@code file}'s server: the libraries at {@code roots} got sources. */
    public static void sourceInvalidated(LspManager manager, Path file, String... roots) {
        LanguageServerSession.LanguageEventNotification event = new LanguageServerSession.LanguageEventNotification();
        event.eventType = 500.0; // gson reads a JSON number into an Object as a double
        Map<String, Object> paths = new LinkedHashMap<>();
        for (String r : roots) {
            paths.put(r, Boolean.TRUE);
        }
        event.data = Map.of("affectedRootPaths", paths);
        manager.sessionForTest(file).languageEventNotification(event);
    }

    /**
     * {@code serverId} counts as installed for every later detection, as a probe would say on a machine that has it:
     * a test's real settings apply then re-detects its fake server as available, whatever the machine has.
     */
    public static void cacheAvailability(LspManager manager, String serverId, boolean available) {
        manager.cacheAvailabilityForTest(serverId, available);
    }

    /**
     * Runs {@code probe} first on the start thread of every real (forked) server start, or nothing when null: a test
     * holds a start there to read what the editor shows before the start can have ended.
     */
    public static void onStartThread(LspManager manager, @Nullable Runnable probe) {
        manager.setStartProbeForTest(probe);
    }

    /** Plays the server serving {@code file} dying on its own — a crash, not a shutdown the editor asked for. */
    public static void simulateServerDeath(LspManager manager, Path file) {
        manager.sessionForTest(file).simulateServerDeathForTest();
    }

    /** Plays {@code file}'s companion server (the Spring Boot server beside jdtls) dying on its own. */
    public static void simulateCompanionDeath(LspManager manager, Path file) {
        manager.companions.of(LspManager.uri(file)).simulateServerDeathForTest();
    }

    /** Plays the server serving {@code file} dying before it was ever ready, having written {@code stderr} first. */
    public static void simulateStartupDeath(LspManager manager, Path file, String stderr) {
        manager.sessionForTest(file).simulateStartupDeathForTest(stderr);
    }

    /** Plays a server's {@code workspace/…/refresh} request of {@code kind} for {@code file}'s session. */
    public static void refresh(LspManager manager, Path file, String kind) {
        LanguageServerSession session = manager.sessionForTest(file);
        switch (kind) {
            case "diagnostics" -> session.refreshDiagnostics();
            case "semanticTokens" -> session.refreshSemanticTokens();
            case "inlayHints" -> session.refreshInlayHints();
            case "foldingRanges" -> session.refreshFoldingRanges();
            case "codeLenses" -> session.refreshCodeLenses();
            case "inlineValues" -> session.refreshInlineValues();
            default -> throw new IllegalArgumentException("not a refresh a server can ask for: " + kind);
        }
    }

    /** Plays a server's {@code $/progress} begin (a title) or end (a null title) for {@code file}'s session. */
    public static void progress(LspManager manager, Path file, String beginTitle) {
        WorkDoneProgressNotification value;
        if (beginTitle == null) {
            value = new WorkDoneProgressEnd();
        } else {
            var begin = new WorkDoneProgressBegin();
            begin.setTitle(beginTitle);
            value = begin;
        }
        manager.sessionForTest(file).notifyProgress(new ProgressParams(Either.forLeft("token"), Either.forLeft(value)));
    }

    /** The command the manager is configured to launch for {@code serverId} — what {@code configure} was given. */
    public static String configuredCommand(LspManager manager, String serverId) {
        return manager.configuredCommandForTest(serverId);
    }

    /** The argv the session serving {@code file} was launched with. */
    public static List<String> launchCommand(LspManager manager, Path file) {
        LanguageServerSession session = manager.sessionForTest(file);
        return session == null ? List.of() : session.command();
    }

    /** Plays the server side of a dynamic registration ({@code client/registerCapability}) for {@code file}. */
    public static void registerCapability(LspManager manager, Path file, String method) {
        manager.sessionForTest(file)
                .registerCapability(new RegistrationParams(List.of(new Registration("test-" + method, method))));
    }

    /** Plays jdtls's {@code language/status} notification (for instance {@code ServiceReady}) for {@code file}. */
    public static void languageStatus(LspManager manager, Path file, String type) {
        languageStatus(manager, file, type, null);
    }

    public static void languageStatus(LspManager manager, Path file, String type, String message) {
        var status = new LanguageServerSession.LanguageStatus();
        status.type = type;
        status.message = message;
        manager.sessionForTest(file).languageStatus(status);
    }

    /** Plays a server's {@code workspace/semanticTokens/refresh} request for {@code file}'s session. */
    public static void refreshSemanticTokens(LspManager manager, Path file) {
        manager.sessionForTest(file).refreshSemanticTokens();
    }

    /** Capabilities for the data the editor re-requests: pull diagnostics, folding, whole-document semantic
     *  tokens (jdtls's shape: no range requests), inlay hints, symbols and highlights. */
    public static ServerCapabilities refreshableCaps() {
        var caps = caps();
        caps.setDiagnosticProvider(new DiagnosticRegistrationOptions());
        caps.setFoldingRangeProvider(true);
        caps.setInlayHintProvider(true);
        var tokens = new SemanticTokensWithRegistrationOptions();
        tokens.setLegend(new SemanticTokensLegend(List.of("variable"), List.of()));
        tokens.setFull(Either.forLeft(true));
        caps.setSemanticTokensProvider(tokens);
        return caps;
    }

    /** Measures the production pure sync calculation without transport or server latency. */
    public static void computeSyncDiff(String before, String after) {
        var delta = TextSyncDiff.diff(before, after);
        if (delta != null) TextSyncDiff.rangeOf(before, delta.start(), delta.end());
    }

    /** Real-server launch for opt-in Gradle probes with a Gradle-compatible JVM. */
    public static void useLiveGradleServer(LspManager manager, String command, Path workspace, String gradleJava) {
        manager.setSessionStarterForTest(session -> Thread.ofVirtual().start(() -> {
            var options = new HashMap<>(ServerInitOptions.javaInitOptions(List.of()));
            if (gradleJava != null) {
                @SuppressWarnings("unchecked")
                var settings = (Map<String, Object>) options.get("settings");
                @SuppressWarnings("unchecked")
                var javaSettings = new HashMap<>((Map<String, Object>) settings.get("java"));
                javaSettings.put("import", Map.of("gradle", Map.of("java", Map.of("home", gradleJava))));
                options.put("settings", Map.of("java", javaSettings));
            }
            session.configureStart(List.of(command, "-data", workspace.toString()), () -> options);
            session.start();
        }));
    }

    /** Server capabilities advertising the providers the coordinator gates features on. */
    public static ServerCapabilities caps() {
        var caps = new ServerCapabilities();
        caps.setDocumentFormattingProvider(true);
        caps.setDocumentRangeFormattingProvider(true);
        caps.setCodeActionProvider(true);
        caps.setRenameProvider(true);
        caps.setDocumentHighlightProvider(true);
        caps.setDocumentSymbolProvider(true);
        return caps;
    }
}
