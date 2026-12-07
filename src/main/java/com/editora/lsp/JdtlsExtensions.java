package com.editora.lsp;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.eclipse.lsp4j.Command;
import org.eclipse.lsp4j.ExecuteCommandParams;
import org.eclipse.lsp4j.MessageType;
import org.jspecify.annotations.Nullable;

/**
 * What a {@link LanguageServerSession} does with JDT LS's JSON-RPC extensions — {@code language/status},
 * {@code language/progressReport}, {@code language/eventNotification}, {@code language/actionableNotification} (and
 * lemminx's {@code xml/actionableNotification}, the same shape) and {@code workspace/executeClientCommand} — and what
 * it keeps of them: jdtls's start-up lines and its legacy progress. The session's annotated endpoint methods hand the
 * notifications here, whichever server sent them: like any client, the session answers an extension whoever its
 * server is.
 */
final class JdtlsExtensions {

    private final LanguageServerSession session;

    /** Active JDT legacy progress ids; intermediate reports are intentionally coalesced like standard
     *  {@code $/progress} reports so a cold import cannot flood the FX queue. */
    private final Map<String, String> jdtProgressIds = new ConcurrentHashMap<>(); // id -> task

    /** jdtls's last "Starting" line, and whether it has said itself that it is ready (its import done). */
    private volatile @Nullable String lastStarting;

    private volatile boolean saidReady;

    private volatile @Nullable String startupError;

    JdtlsExtensions(LanguageServerSession session) {
        this.session = session;
    }

    /** A new process started: the last one's progress ended with it. */
    void processStarted() {
        jdtProgressIds.clear();
    }

    /** Forgets the {@code language/progressReport} tasks still open (see {@code forgetUnendedProgress}). */
    void forgetOpenProgress() {
        jdtProgressIds.clear();
    }

    /** Whether a {@code language/progressReport} task is still open. */
    boolean progressOpen() {
        return !jdtProgressIds.isEmpty();
    }

    /** Whether an open {@code language/progressReport} task is indexing ("Java indexing..."). */
    boolean indexing() {
        return jdtProgressIds.values().stream().anyMatch(LanguageServerSession::indexingTitle);
    }

    /** The first line of a {@code language/status} Error jdtls sent before it said it is ready, or null. */
    @Nullable
    String startupError() {
        return startupError;
    }

    /** Whether jdtls said it is ready ({@code language/status}). */
    boolean saidReady() {
        return saidReady;
    }

    /** jdtls's last "Starting" line, or null. */
    @Nullable
    String lastStarting() {
        return lastStarting;
    }

    /** JDT LS sends a non-standard {@code language/status} notification with start/ready/progress text
     *  (e.g. "Ready", "X% Starting Java Language Server"). Surface its message so the UI can show the
     *  server's loading/ready state; also stops LSP4J logging it as an "unsupported notification". */
    void languageStatus(LanguageServerSession.@Nullable LanguageStatus status) {
        if (status != null) {
            String message = status.message == null ? "" : status.message.strip();
            String type = status.type == null ? "" : status.type;
            if (type.equalsIgnoreCase("Starting")) {
                lastStarting = message;
            } else if (type.toLowerCase(Locale.ROOT).contains("ready")) {
                saidReady = true;
            } else if (type.equalsIgnoreCase("Error") && !saidReady && !message.isEmpty()) {
                startupError = LanguageServerSession.firstLine(message); // an import that threw, then "ready"
            }
            session.status(type, message);
        }
    }

    /** JDT LS's legacy progress channel, enabled by {@code progressReportProvider}. Recent servers still
     *  emit it alongside standard work-done progress for project import and builds. */
    void languageProgressReport(LanguageServerSession.@Nullable LanguageProgressReport report) {
        if (report == null) {
            return;
        }
        String id = report.id == null ? String.valueOf(report.task) : report.id;
        if (report.complete) {
            if (jdtProgressIds.remove(id) != null) {
                session.status("ProgressEnd", LanguageServerSession.endText(report.status));
            }
            return;
        }
        if (jdtProgressIds.putIfAbsent(id, String.valueOf(report.task)) != null) {
            session.reportActivity(); // a step of work already begun
            return;
        }
        Integer percentage = report.totalWork > 0
                ? Math.max(0, Math.min(100, (int) Math.round(report.workDone * 100.0 / report.totalWork)))
                : null;
        String detail = report.subTask == null || report.subTask.isBlank() ? report.status : report.subTask;
        if (detail != null && detail.strip().matches("\\d+%")) {
            detail = null; // percentage already appears in the structured suffix
        }
        session.status("Progress", LanguageServerSession.progressText(report.task, detail, percentage));
    }

    /**
     * A JDT project-model event. Editora refreshes the project from diagnostics and watched files; the one it acts on
     * is SourceInvalidated, a library that got sources after its class file was read, whose open tabs then show them.
     */
    void languageEventNotification(LanguageServerSession.@Nullable LanguageEventNotification event) {
        Set<String> roots = event == null ? Set.of() : JavaLibrarySources.invalidatedRoots(event.eventType, event.data);
        if (!roots.isEmpty()) {
            session.sourcesInvalidated(roots);
        }
    }

    /**
     * JDT's actionable message: its commands become the buttons of a non-modal question, and the one chosen is
     * run through {@code workspace/executeCommand}. Only commands the server itself executes are offered — some
     * name client commands of VS Code's extension ("learn more" pages, settings editors) that mean nothing
     * here. Without a command to offer, or without a window to ask in, the message is echoed as before. Before
     * this, "A build file was modified. Do you want to synchronize the Java classpath/configuration?" could not
     * be answered.
     */
    void actionableNotification(LanguageServerSession.@Nullable LanguageActionableNotification notification) {
        if (notification == null || notification.message == null || notification.message.isBlank()) {
            return;
        }
        String message = notification.message.strip();
        List<Command> runnable = new ArrayList<>();
        Set<String> executable = session.executableCommands();
        if (notification.commands != null) {
            for (Command c : notification.commands) {
                if (c != null
                        && c.getTitle() != null
                        && c.getCommand() != null
                        && (executable.contains(c.getCommand()) || session.clientRuns(c.getCommand()))) {
                    runnable.add(c);
                }
            }
        }
        LspClientUi ui = session.clientUi();
        if (ui == null || runnable.isEmpty() || session.isDisposed()) {
            session.status("Message", message);
            return;
        }
        List<String> titles = runnable.stream().map(Command::getTitle).toList();
        ui.chooseAction(
                        session.serverId(),
                        notification.severity == null ? MessageType.Info : notification.severity,
                        message,
                        titles)
                .thenAccept(chosen -> {
                    if (chosen == null || session.isDisposed()) {
                        return;
                    }
                    for (Command c : runnable) {
                        if (chosen.equals(c.getTitle())) {
                            List<Object> args = c.getArguments() == null ? List.of() : c.getArguments();
                            if (session.clientRuns(c.getCommand())) {
                                ui.clientCommand(session.serverId(), c.getCommand(), args);
                            } else {
                                session.executeCommand(c.getCommand(), args);
                            }
                            return;
                        }
                    }
                });
    }

    /**
     * {@code workspace/executeClientCommand}: a command jdtls asks the client to carry out while it waits for the
     * answer (declared by {@code executeClientCommandSupport}). {@link LanguageServerSession#CHOOSE_IMPORTS} asks,
     * for each simple name with several candidates, which class is meant; the answer is the chosen candidates, and a
     * name the user skips is left unimported while the rest still applies. Before this the request failed, jdtls
     * cancelled the whole Organize Imports, and nothing was organized. Any other command is answered null.
     */
    CompletableFuture<Object> executeClientCommand(@Nullable ExecuteCommandParams params) {
        LspClientUi ui = session.clientUi();
        if (params != null && LanguageServerSession.RELOAD_BUNDLES.equals(params.getCommand())) {
            return CompletableFuture.completedFuture(List.of()); // null logged an error in jdtls's log (CN6)
        }
        if (params == null
                || !LanguageServerSession.CHOOSE_IMPORTS.equals(params.getCommand())
                || ui == null
                || session.isDisposed()) {
            return CompletableFuture.completedFuture(null);
        }
        List<Object> args = params.getArguments();
        JsonElement doc = args == null || args.isEmpty() ? null : LspManager.asJson(args.get(0));
        if (doc != null && doc.isJsonPrimitive() && session.quietImportChoices.contains(doc.getAsString())) {
            return CompletableFuture.completedFuture(List.of()); // on save: an ambiguous name is skipped, not asked
        }
        List<ImportChoice> choices = ImportChoice.of(params.getArguments());
        List<Object> chosen = new CopyOnWriteArrayList<>();
        CompletableFuture<Void> chain = CompletableFuture.completedFuture(null);
        for (ImportChoice choice : choices) {
            chain = chain.thenCompose(ignored -> session.isDisposed()
                    ? CompletableFuture.completedFuture(null)
                    : session.asking(ui.chooseImport(
                                    session.serverId(), choice.simpleName(), choice.line(), choice.items()))
                            .thenAccept(id -> {
                                Object candidate =
                                        id == null ? null : choice.candidates().get(id);
                                if (candidate != null) {
                                    chosen.add(candidate);
                                }
                            }));
        }
        CompletableFuture<Object> answer = chain.handle((ignored, error) -> List.copyOf(chosen));
        // The server gave up on the request that asked: the picker still open asks for nothing (DV1).
        answer.whenComplete((value, error) -> {
            if (answer.isCancelled()) {
                session.closeQuestions();
            }
        });
        return answer;
    }

    /**
     * One name {@link LanguageServerSession#CHOOSE_IMPORTS} asks about, read from jdtls's {@code ImportSelection}
     * ({@code {candidates: [{fullyQualifiedName, id}], range}}): the candidates by id, as the server sent them.
     */
    record ImportChoice(String simpleName, int line, List<LspClientUi.PickItem> items, Map<String, Object> candidates) {

        static List<ImportChoice> of(@Nullable List<Object> arguments) {
            List<ImportChoice> out = new ArrayList<>();
            if (arguments == null || arguments.size() < 2) {
                return out;
            }
            JsonElement selections = LspManager.asJson(arguments.get(1));
            if (selections == null || !selections.isJsonArray()) {
                return out;
            }
            for (JsonElement e : selections.getAsJsonArray()) {
                if (!e.isJsonObject() || !e.getAsJsonObject().has("candidates")) {
                    continue;
                }
                JsonObject selection = e.getAsJsonObject();
                List<LspClientUi.PickItem> items = new ArrayList<>();
                Map<String, Object> byId = new LinkedHashMap<>();
                String simple = "";
                for (JsonElement c : selection.getAsJsonArray("candidates")) {
                    if (!c.isJsonObject() || !c.getAsJsonObject().has("fullyQualifiedName")) {
                        continue;
                    }
                    String fqn = c.getAsJsonObject().get("fullyQualifiedName").getAsString();
                    String id = c.getAsJsonObject().has("id")
                            ? c.getAsJsonObject().get("id").getAsString()
                            : fqn;
                    int dot = fqn.lastIndexOf('.');
                    simple = dot < 0 ? fqn : fqn.substring(dot + 1);
                    items.add(new LspClientUi.PickItem(id, fqn, dot < 0 ? null : fqn.substring(0, dot), null));
                    byId.put(id, c);
                }
                int line = 0;
                JsonElement range = selection.get("range");
                if (range != null
                        && range.isJsonObject()
                        && range.getAsJsonObject().has("start")) {
                    line = range.getAsJsonObject()
                            .getAsJsonObject("start")
                            .get("line")
                            .getAsInt();
                }
                if (!items.isEmpty()) {
                    out.add(new ImportChoice(simple, line, List.copyOf(items), Map.copyOf(byId)));
                }
            }
            return out;
        }
    }
}
