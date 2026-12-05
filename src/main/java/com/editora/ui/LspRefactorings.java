package com.editora.ui;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

import javafx.animation.PauseTransition;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.util.Duration;

import com.editora.editor.EditorBuffer;
import com.editora.editor.MenuTitles;
import com.editora.editor.UiZoom;
import com.editora.lsp.FormattingIndent;
import com.editora.lsp.JdtlsGenerate;
import com.editora.lsp.JdtlsRefactor;
import com.editora.lsp.LspManager;
import com.editora.lsp.RenamePreview;
import com.editora.lsp.WorkspaceEditHazards;
import com.editora.lsp.WorkspaceEditMapper;
import com.editora.perf.OffFx;
import com.editora.text.LspDiagnostic;
import com.editora.ui.LspCoordinator.WorkspaceFileOperations;
import com.editora.vfs.Vfs;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import org.fxmisc.richtext.CodeArea;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The refactorings {@link LspCoordinator} drives itself: Rename (prepare, prompt, the preview of the files it
 * changes, the check for conflicts it introduced) and the jdtls code actions the client has to carry out — the
 * source-generation prompts ({@link JdtlsGenerate}) and Move, Extract and Change Signature ({@link JdtlsRefactor}),
 * which ask the user what or where before the server's edit is requested. Their edits are applied and reported by
 * {@link LspWorkspaceEdits}. FX thread.
 */
final class LspRefactorings {

    /** What the refactorings need of {@link LspCoordinator}, resolved when called. */
    interface Host {
        /** The active buffer when its server manages it; otherwise says so and returns null. */
        @Nullable
        EditorBuffer activeLspBuffer();

        @Nullable
        Path lspPath(EditorBuffer buffer);

        /** The project's settings scope (indentation for a refactoring's edit). */
        ProjectScope projectScope();

        /** Diagnostics by canonical file, for the files a rename touched. */
        Map<Path, List<LspDiagnostic>> problems();
    }

    private final CoordinatorHost host;
    private final LspManager lspManager;
    private final LspCoordinator.Ops ops;
    private final Host lsp;
    private final LspWorkspaceEdits edits;
    private final LspRefactoringUndo undo;

    LspRefactorings(
            CoordinatorHost host,
            LspManager lspManager,
            LspCoordinator.Ops ops,
            Host lsp,
            LspWorkspaceEdits edits,
            LspRefactoringUndo undo) {
        this.host = host;
        this.lspManager = lspManager;
        this.ops = ops;
        this.lsp = lsp;
        this.edits = edits;
        this.undo = undo;
    }

    /**
     * Runs a jdtls source-generation prompt (#741) if {@code item} is one, and reports whether it took over.
     *
     * <p>These actions must <b>not</b> reach {@code applyCodeAction}: their command is a client-side
     * {@code java.action.*Prompt}, so sending it as {@code workspace/executeCommand} fails and the user sees
     * "code action failed". Instead we run the server's {@code java/check…} request, show the member picker,
     * and run {@code java/generate…} with what was chosen.
     */
    boolean runGeneratePrompt(Path path, LspManager.CodeActionItem item) {
        Object params = LspManager.commandArgument(item.raw());
        JdtlsGenerate.Kind kind = JdtlsGenerate.forCommand(LspManager.commandIdOf(item.raw()));
        if (kind == null || params == null) {
            return false;
        }
        if (kind == JdtlsGenerate.Kind.DELEGATE_METHODS) {
            runDelegatePrompt(path, item, params);
            return true;
        }
        lspManager.jdtlsGenerateCandidates(path, kind, params, plan -> {
            List<JdtlsGenerate.Candidate> candidates = plan.candidates();
            List<JdtlsGenerate.Candidate> constructors = kind == JdtlsGenerate.Kind.CONSTRUCTORS
                    ? JdtlsGenerate.constructorCandidates(plan.status())
                    : List.of();
            if (candidates.isEmpty() && constructors.isEmpty()) {
                host.setStatus(tr("status.lsp.generateNothing", item.title()));
                return;
            }
            // Constructors are a two-step choice: which super constructors to call (each one becomes a
            // generated constructor), then which fields to initialise. A class with no fields — the usual
            // exception subclass — still has constructors to generate.
            Consumer<List<JdtlsGenerate.Candidate>> withConstructors = superChosen -> {
                Consumer<List<JdtlsGenerate.Candidate>> apply = chosen -> {
                    edits.beginReportedEdit();
                    JsonElement status = plan.status(); // none: JsonNull, read as no constructors
                    lspManager.jdtlsGenerateApply(
                            path,
                            kind,
                            params,
                            status != null ? status : JsonNull.INSTANCE,
                            item.expectedDocuments(),
                            chosen,
                            superChosen,
                            ok -> edits.reportEdit(
                                    ok,
                                    tr("status.lsp.codeActionApplied", LspCoordinator.bareTitle(item.title())),
                                    tr("status.lsp.codeActionFailed", item.title())));
                };
                if (candidates.isEmpty()) {
                    apply.accept(List.of());
                } else {
                    MultiSelectPicker.show(host.overlayHost(), item.title(), pickerRows(candidates), apply);
                }
            };
            if (constructors.size() > 1) {
                MultiSelectPicker.show(
                        host.overlayHost(),
                        tr("picker.generate.superConstructors", item.title()),
                        pickerRows(constructors),
                        withConstructors);
            } else {
                withConstructors.accept(null);
            }
        });
        return true;
    }

    /**
     * Generate Delegate Methods: a field first (only asked when several can be delegated to), then the
     * methods of that field to forward.
     */
    private void runDelegatePrompt(Path path, LspManager.CodeActionItem item, Object params) {
        JdtlsGenerate.Kind kind = JdtlsGenerate.Kind.DELEGATE_METHODS;
        lspManager.jdtlsRequest(path, kind.checkRequest(), params, status -> {
            List<JdtlsGenerate.DelegateField> fields = JdtlsGenerate.delegateFields(status);
            if (fields.isEmpty()) {
                host.setStatus(tr("status.lsp.generateNothing", item.title()));
                return;
            }
            Consumer<JdtlsGenerate.DelegateField> withField = field -> MultiSelectPicker.show(
                    host.overlayHost(),
                    item.title() + " — " + field.label(),
                    pickerRows(field.methods()),
                    chosen -> applyJdtlsEdit(
                            path,
                            item,
                            kind.generateRequest(),
                            JdtlsGenerate.delegateParams(LspManager.asJson(params), field, chosen)));
            if (fields.size() == 1) {
                withField.accept(fields.get(0));
            } else {
                LspCoordinator.pickOne(
                        host,
                        item.title(),
                        tr("picker.generate.delegateField"),
                        fields,
                        f -> f.label(),
                        f -> "",
                        withField);
            }
        });
    }

    /** Sends a {@code java/…} request that answers with an edit, applies it, and reports the outcome. */
    private void applyJdtlsEdit(Path path, LspManager.CodeActionItem item, String method, Object params) {
        applyJdtlsEdit(path, item, method, params, null);
    }

    /** As above; {@code onRename} gets the place of the new name the server suggests renaming. */
    private void applyJdtlsEdit(
            Path path,
            LspManager.CodeActionItem item,
            String method,
            Object params,
            java.util.function.@Nullable Consumer<JdtlsRefactor.RenameAt> onRename) {
        edits.beginReportedEdit();
        lspManager.jdtlsApplyEdit(path, method, params, item.expectedDocuments(), null, onRename, (ok, refused) -> {
            if (!ok && refused != null) {
                host.setError(refused); // the server's own reason beats "could not apply"
                return;
            }
            edits.reportEdit(
                    ok,
                    tr("status.lsp.codeActionApplied", LspCoordinator.bareTitle(item.title())),
                    tr("status.lsp.codeActionFailed", item.title()));
        });
    }

    /**
     * Carries out a jdtls refactoring the client has to drive — Move, Extract Interface, Change Signature
     * ({@link JdtlsRefactor}) — if {@code item} is one, and reports whether it took over.
     *
     * <p>Like the generate prompts these must not reach {@code applyCodeAction}: their command,
     * {@code java.action.applyRefactoringCommand}, is not one the server executes.
     */
    boolean runRefactorCommand(Path path, LspManager.CodeActionItem item) {
        JdtlsRefactor.Request request =
                JdtlsRefactor.parse(LspManager.commandIdOf(item.raw()), LspManager.commandArguments(item.raw()));
        if (request == null) {
            return false;
        }
        String uri = request.documentUri();
        switch (request.name()) {
            case JdtlsRefactor.MOVE_FILE -> {
                String source = request.info("uri") == null ? uri : request.info("uri");
                moveTo(
                        path,
                        item,
                        "moveResource",
                        source,
                        null,
                        tr("picker.refactor.package"),
                        r -> JdtlsRefactor.packages(r, false));
            }
            case JdtlsRefactor.MOVE_INSTANCE_METHOD ->
                moveTo(
                        path,
                        item,
                        "moveInstanceMethod",
                        uri,
                        request.params(),
                        tr("picker.refactor.moveTarget"),
                        JdtlsRefactor::instanceTargets);
            case JdtlsRefactor.MOVE_STATIC_MEMBER -> moveToType(path, item, "moveStaticMember", request);
            case JdtlsRefactor.MOVE_TYPE -> moveType(path, item, request);
            case JdtlsRefactor.EXTRACT_INTERFACE -> extractInterface(path, item, request);
            case JdtlsRefactor.CHANGE_SIGNATURE -> changeSignature(path, item, request);
            default -> extractRefactor(path, item, request);
        }
        return true;
    }

    /**
     * A refactoring whose edit is one {@code java/getRefactorEdit} away, after at most two questions: which
     * expression, when it was offered at a bare caret ({@code java/inferSelection}), and where an extracted
     * field is initialized. Most refactorings ask neither.
     */
    private void extractRefactor(Path path, LspManager.CodeActionItem item, JdtlsRefactor.Request request) {
        BiConsumer<@Nullable String, JdtlsRefactor.@Nullable Selection> apply = (scope, selection) -> applyJdtlsEdit(
                path,
                item,
                "java/getRefactorEdit",
                refactorEdit(request, JdtlsRefactor.extractArguments(scope, selection)),
                at -> renameExtracted(path, at));
        if (!JdtlsRefactor.needsInferredSelection(request)) {
            chooseInitializeScope(item, JdtlsRefactor.initializedScopes(request), scope -> apply.accept(scope, null));
            return;
        }
        lspManager.jdtlsRequest(
                path,
                "java/inferSelection",
                JdtlsRefactor.inferSelectionParams(request.name(), request.params()),
                answer -> {
                    List<JdtlsRefactor.Selection> found = JdtlsRefactor.selections(answer);
                    if (found.isEmpty()) {
                        host.setStatus(tr("status.lsp.refactorNoExpression", item.title()));
                        return;
                    }
                    Consumer<JdtlsRefactor.Selection> chosen = selection -> chooseInitializeScope(
                            item, selection.initializedScopes(), scope -> apply.accept(scope, selection));
                    if (found.size() == 1) {
                        chosen.accept(found.get(0));
                    } else {
                        LspCoordinator.pickOne(
                                host,
                                item.title(),
                                tr("picker.refactor.expression"),
                                found,
                                JdtlsRefactor.Selection::label,
                                selection -> "",
                                chosen);
                    }
                });
    }

    /**
     * After an extract, Rename on the name the server picked ({@code d}, {@code getTotal}, {@code string}), as
     * IntelliJ and vscode-java start an in-place rename there. Only in the file the
     * refactoring started from, while it is still the active tab; the selection the edit left is cleared.
     */
    private void renameExtracted(Path path, JdtlsRefactor.RenameAt at) {
        EditorBuffer b = host.activeBuffer();
        if (b == null || !path.equals(lsp.lspPath(b)) || !path.equals(lspManager.pathForServerUri(path, at.uri()))) {
            return;
        }
        CodeArea area = b.getFocusedArea();
        if (at.offset() < 0 || at.offset() + at.length() > area.getLength()) {
            return;
        }
        area.moveTo(at.offset());
        area.requestFollowCaret();
        rename();
    }

    /** Asks where a field is initialized when the server offers more than one place; none or one is not asked. */
    private void chooseInitializeScope(
            LspManager.CodeActionItem item, List<String> scopes, Consumer<@Nullable String> then) {
        if (scopes.size() <= 1) {
            then.accept(scopes.isEmpty() ? null : scopes.get(0));
            return;
        }
        LspCoordinator.pickOne(
                host,
                item.title(),
                tr("picker.refactor.initializeIn"),
                scopes,
                LspRefactorings::initializeScopeLabel, // jdtls's scope names, translated
                s -> "",
                then::accept);
    }

    /** jdtls's {@code InitializeScope} name in the UI language; the English value is what goes back (DN5). */
    static String initializeScopeLabel(String scope) {
        return switch (scope) {
            case "Field declaration" -> tr("picker.refactor.scope.field");
            case "Current method" -> tr("picker.refactor.scope.method");
            case "Class constructors" -> tr("picker.refactor.scope.constructors");
            default -> scope;
        };
    }

    /**
     * {@code java/move} with {@code params}. When jdtls finds problems it answers with them and a token instead
     * of an edit; the user sees them and the move is applied only if they continue.
     */
    private void applyJdtlsMove(Path path, LspManager.CodeActionItem item, JsonObject params) {
        applyJdtlsMove(path, item, params, () -> {});
    }

    /** As above; {@code onApplied} runs once the move is applied. */
    private void applyJdtlsMove(Path path, LspManager.CodeActionItem item, JsonObject params, Runnable onApplied) {
        edits.beginReportedEdit();
        lspManager.jdtlsApplyEdit(
                path,
                "java/move",
                params,
                item.expectedDocuments(),
                (problems, proceed) -> {
                    if (moveProblemsConfirmer.test(problems)) {
                        proceed.run();
                    } else {
                        host.setStatus(tr("status.lsp.refactorCancelled", item.title()));
                    }
                },
                null,
                refactorPreview(item.title()),
                (ok, refused) -> {
                    if (!ok && refused != null) {
                        host.setError(refused);
                        return;
                    }
                    if (ok) {
                        onApplied.run();
                    }
                    edits.reportEdit(
                            ok,
                            tr("status.lsp.codeActionApplied", LspCoordinator.bareTitle(item.title())),
                            tr("status.lsp.codeActionFailed", item.title()));
                });
    }

    /** Asks whether to move despite the problems jdtls found; a field so a test can answer. */
    Predicate<String> moveProblemsConfirmer = this::confirmMoveProblems;

    private boolean confirmMoveProblems(String problems) {
        ButtonType proceed = new ButtonType(tr("dialog.lsp.moveProblems.continue"), ButtonBar.ButtonData.OK_DONE);
        ButtonType cancel = Dialogs.cancel();
        Alert confirm = Dialogs.styled(new Alert(Alert.AlertType.WARNING, problems, cancel, proceed));
        confirm.initOwner(host.window());
        confirm.setTitle(tr("dialog.lsp.moveProblems.title"));
        confirm.setHeaderText(tr("dialog.lsp.moveProblems.header"));
        UiZoom.minWidth(confirm.getDialogPane(), 520);
        // The move may break code: Enter cancels.
        Dialogs.defaultTo(confirm, cancel);
        return Dialogs.showAndWait(confirm).orElse(cancel) == proceed;
    }

    private JsonObject refactorEdit(JdtlsRefactor.Request request, com.google.gson.@Nullable JsonArray arguments) {
        EditorBuffer buffer = lsp.activeLspBuffer();
        FormattingIndent indent = buffer == null
                ? new FormattingIndent(lsp.projectScope().tabSize(host.settings()), true)
                : LspDocumentFacts.indent(buffer);
        return JdtlsRefactor.refactorEditParams(
                request.name(), request.params(), indent.tabSize(), indent.insertSpaces(), arguments);
    }

    /** Asks the server where {@code source} can move, lets the user choose, and moves it there. */
    private void moveTo(
            Path path,
            LspManager.CodeActionItem item,
            String moveKind,
            @Nullable String source,
            com.google.gson.@Nullable JsonElement params,
            String prompt,
            Function<JsonElement, List<JdtlsRefactor.Destination>> read) {
        lspManager.jdtlsRequest(
                path, "java/getMoveDestinations", JdtlsRefactor.moveParams(moveKind, source, params, null), answer -> {
                    String refused = JdtlsRefactor.errorMessage(answer);
                    List<JdtlsRefactor.Destination> targets = read.apply(answer);
                    if (refused != null || targets.isEmpty()) {
                        host.setError(refused != null ? refused : tr("status.lsp.refactorNoTarget", item.title()));
                        return;
                    }
                    String sourceRoot =
                            "moveResource".equals(moveKind) ? JdtlsRefactor.currentSourceRoot(answer) : null;
                    List<JdtlsRefactor.Destination> rows = new ArrayList<>(targets);
                    if (!JdtlsRefactor.inTestRoot(path.toString())) {
                        // main code does not move into src/test: those packages are for tests (B20)
                        rows.removeIf(d -> JdtlsRefactor.inTestRoot(d.detail()));
                    }
                    JdtlsRefactor.Destination newPackage =
                            new JdtlsRefactor.Destination(tr("picker.refactor.newPackage"), "", JsonNull.INSTANCE);
                    if (sourceRoot != null && !Vfs.isRemote(path)) {
                        rows.add(newPackage); // a package that does not exist yet
                    }
                    pickDestination(item, prompt, rows, target -> {
                        if (target == newPackage && sourceRoot != null) {
                            moveToNewPackage(path, item, source, Path.of(sourceRoot));
                        } else {
                            applyJdtlsMove(
                                    path, item, JdtlsRefactor.moveParams(moveKind, source, params, target.raw()));
                        }
                    });
                });
    }

    /**
     * Move into a package that does not exist yet, typed as IntelliJ's Move Class takes it: its folder is
     * created under the current source root and announced to the server, which moves the file there by URI.
     * Before, the package's folder had to be made in the Project tree first.
     */
    private void moveToNewPackage(Path path, LspManager.CodeActionItem item, @Nullable String source, Path root) {
        host.promptText(item.title(), tr("prompt.refactor.newPackage"), "", typed -> {
            String name = typed == null ? "" : typed.strip();
            if (!JdtlsRefactor.isPackageName(name)) {
                host.setError(tr("status.lsp.refactorBadPackage", name));
                return;
            }
            Path folder = root.resolve(name.replace('.', File.separatorChar));
            // made off the FX thread (PERF-01, Pauta 6.2.0); never a folder tree somewhere else (BN2)
            OffFx.then(
                    "refactor-new-package",
                    () -> {
                        if (!Files.isDirectory(root)) {
                            return Boolean.FALSE;
                        }
                        Files.createDirectories(folder);
                        return Boolean.TRUE;
                    },
                    made -> {
                        if (!made.ok()) {
                            host.setError(tr("status.lsp.refactorPackageNotCreated", name, made.why()));
                        } else if (!made.or(false)) {
                            host.setError(tr("status.lsp.refactorPackageNotCreated", name, root.toString()));
                        } else {
                            moveIntoNewPackage(path, item, source, root, folder);
                        }
                    });
        });
    }

    private void moveIntoNewPackage(
            Path path, LspManager.CodeActionItem item, @Nullable String source, Path root, Path folder) {
        lspManager.notifyWatchedFiles(List.of(new LspManager.WatchedFile(folder, LspManager.WatchedKind.CREATED)));
        JsonObject params = JdtlsRefactor.moveParams("moveResource", source, null, null);
        params.addProperty("destination", folder.toUri().toString());
        LspRefactoringUndo.AppliedEdit before = undo.lastAppliedEdit();
        applyJdtlsMove(path, item, params, () -> undo.newPackageFolder(before, folder, root));
    }

    /** Moves a static member or a nested type into another type of the same project. */
    private void moveToType(Path path, LspManager.CodeActionItem item, String moveKind, JdtlsRefactor.Request request) {
        lspManager.jdtlsRequest(
                path, "java/searchSymbols", JdtlsRefactor.searchTypesParams(request.info("projectName")), answer -> {
                    List<JdtlsRefactor.Destination> types =
                            JdtlsRefactor.types(answer, request.info("enclosingTypeName"));
                    if (types.isEmpty()) {
                        host.setError(tr("status.lsp.refactorNoTarget", item.title()));
                        return;
                    }
                    pickDestination(
                            item,
                            tr("picker.refactor.class"),
                            types,
                            target -> applyJdtlsMove(
                                    path,
                                    item,
                                    JdtlsRefactor.moveParams(
                                            moveKind, request.documentUri(), request.params(), target.raw())));
                });
    }

    /** Move Type: into a file of its own, or into another class — asked only when both are possible. */
    private void moveType(Path path, LspManager.CodeActionItem item, JdtlsRefactor.Request request) {
        Runnable newFile = () -> applyJdtlsMove(
                path,
                item,
                JdtlsRefactor.moveParams("moveTypeToNewFile", request.documentUri(), request.params(), null));
        Runnable otherClass = () -> moveToType(path, item, "moveTypeToClass", request);
        boolean toFile = request.supportsDestination("newFile");
        boolean toClass = request.supportsDestination("class");
        if (toFile && toClass) {
            String fileLabel = tr("picker.refactor.moveType.newFile");
            LspCoordinator.pickOne(
                    host,
                    item.title(),
                    tr("picker.refactor.moveTarget"),
                    List.of(fileLabel, tr("picker.refactor.moveType.class")),
                    s -> s,
                    s -> "",
                    chosen -> (chosen.equals(fileLabel) ? newFile : otherClass).run());
        } else if (toClass) {
            otherClass.run();
        } else {
            newFile.run();
        }
    }

    private void pickDestination(
            LspManager.CodeActionItem item,
            String prompt,
            List<JdtlsRefactor.Destination> targets,
            Consumer<JdtlsRefactor.Destination> onChoose) {
        // Which rows name a folder that is there is looked at off the FX thread before the picker shows (PERF-01,
        // Pauta 6.2.0), not once per row as it is drawn.
        OffFx.then("refactor-destinations-look", () -> existingDetails(targets), there -> {
            Set<String> exist = there.or(Set.of());
            LspCoordinator.pickOne(
                    host,
                    item.title(),
                    prompt,
                    targets,
                    JdtlsRefactor.Destination::label,
                    d -> d.detail() == null ? "" : destinationDetail(d.detail(), exist),
                    onChoose);
        });
    }

    /** The details of {@code targets} that are absolute paths of folders that exist: off the FX thread. */
    private static Set<String> existingDetails(List<JdtlsRefactor.Destination> targets) {
        Set<String> out = new HashSet<>();
        for (JdtlsRefactor.Destination d : targets) {
            String detail = d.detail();
            if (detail == null) {
                continue;
            }
            try {
                Path p = Path.of(detail);
                if (p.isAbsolute() && Files.exists(p)) {
                    out.add(detail);
                }
            } catch (InvalidPathException e) {
                // not a path: shown as given
            }
        }
        return out;
    }

    /** A destination's folder relative to the project when it is a path there, else as given. */
    private String destinationDetail(String detail, Set<String> existing) {
        return existing.contains(detail) ? projectRelative(Path.of(detail)) : detail;
    }

    /** Extract Interface: which methods, the interface's name, and the package it is created in. */
    private void extractInterface(Path path, LspManager.CodeActionItem item, JdtlsRefactor.Request request) {
        lspManager.jdtlsRequest(path, "java/checkExtractInterfaceStatus", request.params(), status -> {
            List<JdtlsGenerate.Candidate> members = JdtlsRefactor.interfaceMembers(status);
            List<JdtlsRefactor.Destination> offered = JdtlsRefactor.interfacePackages(status);
            List<JdtlsRefactor.Destination> mainOnly = JdtlsRefactor.inTestRoot(path.toString())
                    ? offered
                    : offered.stream()
                            .filter(d -> !JdtlsRefactor.inTestRoot(d.detail()))
                            .toList();
            // main code's interface is not offered src/test/java, as Move already does
            List<JdtlsRefactor.Destination> packages = mainOnly.isEmpty() ? offered : mainOnly;
            if (members.isEmpty() || packages.isEmpty()) {
                host.setStatus(tr("status.lsp.generateNothing", item.title()));
                return;
            }
            String subType = JdtlsRefactor.subTypeName(status);
            MultiSelectPicker.show(
                    host.overlayHost(),
                    item.title(),
                    pickerRows(members),
                    chosen -> host.promptText(
                            item.title(),
                            tr("prompt.refactor.interfaceName"),
                            subType == null ? "" : subType + "Interface",
                            typed -> {
                                String name = typed.strip();
                                if (!JdtlsRefactor.isTypeName(name)) {
                                    host.setError(tr("status.lsp.refactorBadName", name));
                                    return;
                                }
                                Consumer<JdtlsRefactor.Destination> create = pkg -> applyJdtlsEdit(
                                        path,
                                        item,
                                        "java/getRefactorEdit",
                                        refactorEdit(
                                                request, JdtlsRefactor.extractInterfaceArguments(chosen, name, pkg)));
                                if (packages.size() == 1) {
                                    create.accept(packages.get(0));
                                } else {
                                    pickDestination(item, tr("picker.refactor.package"), packages, create);
                                }
                            }));
        });
    }

    /** Change Signature: the method's signature is edited as one line of text. */
    private void changeSignature(Path path, LspManager.CodeActionItem item, JdtlsRefactor.Request request) {
        lspManager.jdtlsRequest(path, "java/getChangeSignatureInfo", request.params(), info -> {
            String refused = JdtlsRefactor.errorMessage(info);
            String signature = JdtlsRefactor.signatureText(info);
            if (refused != null || signature.isEmpty()) {
                host.setError(refused != null ? refused : tr("status.lsp.codeActionFailed", item.title()));
                return;
            }
            host.promptText(item.title(), tr("prompt.refactor.signature"), signature, typed -> {
                if (typed.strip().equals(signature)) {
                    return; // nothing changed
                }
                JsonArray arguments = JdtlsRefactor.changeSignatureArguments(info, typed);
                if (arguments == null) {
                    host.setError(tr("status.lsp.refactorBadSignature"));
                    return;
                }
                edits.beginReportedEdit();
                lspManager.jdtlsApplyEdit(
                        path,
                        "java/getRefactorEdit",
                        refactorEdit(request, arguments),
                        item.expectedDocuments(),
                        null,
                        null,
                        refactorPreview(item.title()),
                        (ok, why) -> {
                            if (!ok && why != null) {
                                host.setError(why);
                                return;
                            }
                            edits.reportEdit(
                                    ok,
                                    tr("status.lsp.codeActionApplied", LspCoordinator.bareTitle(item.title())),
                                    tr("status.lsp.codeActionFailed", item.title()));
                        });
            });
        });
    }

    /**
     * The preview step of a refactoring that changes files the user cannot see — Change Signature updating
     * every caller, Move rewriting imports — which before applied unseen. The rename
     * preview's card: each file ticked, untick to leave it out; an edit confined to this file applies at once.
     */
    private BiConsumer<WorkspaceEditMapper.Mapped, Consumer<WorkspaceEditMapper.Mapped>> refactorPreview(String title) {
        return (mapped, apply) -> edits.withDiskView(WorkspaceEditFiles.resourcePaths(mapped), files -> {
            if (!RenamePreview.worthPreviewing(mapped, WorkspaceEditFiles.workspaceDisk(files))) {
                apply.accept(mapped);
                return;
            }
            List<MultiSelectPicker.Item<Path>> rows = new ArrayList<>();
            Set<Path> listed = new LinkedHashSet<>();
            for (RenamePreview.FileChange change :
                    RenamePreview.summarise(mapped, WorkspaceEditFiles.workspaceDisk(files))) {
                rows.add(new MultiSelectPicker.Item<>(previewLabel(change), true, change.file()));
                listed.add(change.file());
            }
            MultiSelectPicker.show(
                    host.overlayHost(),
                    tr(
                            "lsp.refactor.previewTitle",
                            title.replaceAll("\\.\\.\\.$|…$", ""),
                            RenamePreview.totalEdits(mapped),
                            rows.size()),
                    rows,
                    tr("picker.hint.apply"),
                    keep -> {
                        var kept = new LinkedHashSet<>(keep);
                        WorkspaceEditMapper.Mapped filtered = Objects.requireNonNull(
                                RenamePreview.filter(mapped, kept, listed), "filter is null only for a null edit");
                        List<Path> covered = RenamePreview.excludedButDeleted(filtered, kept, listed);
                        if (!covered.isEmpty()) {
                            edits.editRefused(
                                    covered,
                                    tr(
                                            "status.lsp.renameDeleteCoversKept",
                                            LspWorkspaceEdits.blockedFileNames(covered)));
                            return;
                        }
                        apply.accept(filtered);
                    });
        });
    }

    private static List<MultiSelectPicker.Item<JdtlsGenerate.Candidate>> pickerRows(
            List<JdtlsGenerate.Candidate> candidates) {
        List<MultiSelectPicker.Item<JdtlsGenerate.Candidate>> rows = new ArrayList<>();
        for (JdtlsGenerate.Candidate c : candidates) {
            rows.add(new MultiSelectPicker.Item<>(c.label(), c.preselected(), c));
        }
        return rows;
    }

    /**
     * Rename the symbol under the caret (#676): validate via {@code prepareRename} when the server supports
     * it (jdtls does — it also supplies the placeholder), prompt pre-filled with the current name, then
     * {@code textDocument/rename} — whose workspace edit (including a class rename's {@code RenameFile})
     * applies through {@link #applyWorkspaceEdits}.
     */
    void rename() {
        rename(null);
    }

    /** Whether the active buffer's server can rename the symbol under the caret (an editable buffer it serves). */
    boolean canRename() {
        EditorBuffer b = lsp.activeLspBuffer();
        Path path = b == null ? null : lsp.lspPath(b);
        return path != null && lspManager.supportsRename(path) && ops.activeEditable();
    }

    /** {@link #rename()}, with the prompt pre-filled with {@code suggested} (AI: Suggest Name) when it is not null. */
    void rename(@Nullable String suggested) {
        EditorBuffer b = lsp.activeLspBuffer();
        if (b == null) {
            return;
        }
        Path path = lsp.lspPath(b);
        if (path == null) {
            return;
        }
        if (!lspManager.supportsRename(path) || !ops.activeEditable()) {
            host.setStatus(tr("status.lsp.noRename"));
            return;
        }
        CodeArea area = b.getFocusedArea();
        LspCoordinator.syncText(lspManager, b, path); // sync latest text before the request
        int line = area.getCurrentParagraph();
        int col = area.getCaretColumn();
        if (lspManager.supportsPrepareRename(path)) {
            lspManager.prepareRename(path, line, col, prep -> {
                if (!prep.allowed()) {
                    host.setStatus(tr("status.lsp.cannotRename"));
                    return;
                }
                String placeholder = !prep.placeholder().isBlank()
                        ? prep.placeholder()
                        : textInRange(b, prep.startLine(), prep.startCol(), prep.endLine(), prep.endCol());
                String old = placeholder.isBlank() ? LspCoordinator.wordAtCaret(area) : placeholder;
                // a command word (echo, cd) is no symbol of the user's: bash-language-server renamed it (C1)
                BashLspUi.beforeRename(
                        lspManager,
                        b,
                        path,
                        line,
                        col,
                        old,
                        host::setStatus,
                        rule -> promptAndRename(b, path, line, col, old, suggested, rule));
            });
        } else {
            promptAndRename(b, path, line, col, LspCoordinator.wordAtCaret(area), suggested, name -> null);
        }
    }

    private void promptAndRename(
            EditorBuffer b,
            Path path,
            int line,
            int col,
            String placeholder,
            @Nullable String suggested,
            Function<String, @Nullable String> refusal) {
        String initial = suggested == null ? placeholder : suggested;
        host.promptText(tr("dialog.lsp.rename.title"), tr("dialog.lsp.rename.label"), initial, newName -> {
            String name = newName == null ? "" : newName.trim();
            if (name.isEmpty() || name.equals(placeholder)) {
                return; // nothing to do
            }
            if (refusal.apply(name) instanceof String bad) {
                host.setStatus(bad); // not a name the language takes (a shell name)
                return;
            }
            host.setStatus(tr("status.lsp.renaming"));
            edits.beginReportedEdit();
            lspManager.previewRename(path, line, col, name, (mapped, why) -> {
                if (mapped == null) { // with the server's reason when it gave one
                    edits.reportEdit(
                            false,
                            "",
                            why == null || why.isBlank()
                                    ? tr("status.lsp.renameFailed", name)
                                    : tr("status.lsp.renameFailedWhy", name, why));
                    return;
                }
                edits.withDiskView(WorkspaceEditFiles.resourcePaths(mapped), files -> {
                    if (!RenamePreview.worthPreviewing(mapped, WorkspaceEditFiles.workspaceDisk(files))) {
                        // Confined to this file: visible on screen and one undo away, so a confirmation step
                        // here would be friction with nothing to confirm.
                        applyRename(mapped, name);
                        return;
                    }
                    previewThenApply(mapped, name, files);
                });
            });
        });
    }

    /**
     * Shows which files a rename would change and applies only the ones left ticked.
     *
     * <p>A rename edits files the user cannot see, and every desktop IDE treats showing them first as what
     * makes refactoring trustworthy. Reuses {@link MultiSelectPicker} — the same checkbox card the jdtls
     * generators use — rather than a bespoke preview pane; a per-file choice is what the filtering can
     * honour safely, and a per-hunk one would need the diff viewer and a much larger change.
     */
    private void previewThenApply(WorkspaceEditMapper.Mapped mapped, String name, WorkspaceFileOperations files) {
        List<MultiSelectPicker.Item<Path>> rows = new ArrayList<>();
        Set<Path> listed = new LinkedHashSet<>();
        for (RenamePreview.FileChange change :
                RenamePreview.summarise(mapped, WorkspaceEditFiles.workspaceDisk(files))) {
            rows.add(new MultiSelectPicker.Item<>(previewLabel(change), true, change.file()));
            listed.add(change.file());
        }
        MultiSelectPicker.show(
                host.overlayHost(),
                tr("lsp.rename.previewTitle", name, RenamePreview.totalEdits(mapped), rows.size()),
                rows,
                tr("picker.hint.apply"),
                keep -> applyPreviewed(mapped, new LinkedHashSet<>(keep), listed, name));
    }

    /** One preview row: the path, then what happens to it — deletes and replacements spelled out. */
    String previewLabel(RenamePreview.FileChange change) {
        String label = projectRelative(change.file());
        if (change.edits() > 0) {
            label += "  ·  " + tr("lsp.rename.editCount", change.edits());
        }
        if (change.renamedTo() != null) {
            // where it goes, not just its new name: a move keeps the name
            Path to = change.renamedTo();
            boolean sameFolder = Objects.equals(to.getParent(), change.file().getParent());
            label += "  ·  " + tr("lsp.rename.movesTo", sameFolder ? to.getFileName() : projectRelative(to));
        }
        if (change.overwrites()) {
            label += "  ·  " + tr("lsp.rename.overwrites");
        }
        if (change.deletion() != null) {
            label += "  ·  "
                    + tr(
                            change.deletion() == WorkspaceEditHazards.Kind.DELETE_DIRECTORY
                                    ? "lsp.rename.deletesFolder"
                                    : "lsp.rename.deletesFile");
        }
        return label;
    }

    /** {@code file} relative to the project, else with {@code ~} for the home folder: rows were absolute (B10). */
    private String projectRelative(Path file) {
        Path root = ops.lspProjectRoot();
        return root != null && file.startsWith(root) && !file.equals(root)
                ? root.relativize(file).toString()
                : ops.homeCollapsed(file.toString());
    }

    /**
     * Applies what the user left ticked. Refused when a delete that is still ticked would remove a path
     * the user unticked — a file kept in place inside a folder the edit deletes.
     */
    void applyPreviewed(WorkspaceEditMapper.Mapped mapped, Set<Path> keep, Set<Path> listed, String name) {
        WorkspaceEditMapper.Mapped filtered = Objects.requireNonNull(
                RenamePreview.filter(mapped, keep, listed), "filter is null only for a null edit");
        List<Path> covered = RenamePreview.excludedButDeleted(filtered, keep, listed);
        if (!covered.isEmpty()) {
            edits.beginReportedEdit();
            edits.editRefused(
                    covered, tr("status.lsp.renameDeleteCoversKept", LspWorkspaceEdits.blockedFileNames(covered)));
            edits.reportEdit(false, "", tr("status.lsp.renameFailed", name));
            return;
        }
        applyRename(filtered, name);
    }

    /** Applies a (possibly filtered) rename edit and reports the outcome. */
    private void applyRename(WorkspaceEditMapper.Mapped mapped, String name) {
        edits.beginReportedEdit();
        Set<String> errorsBefore = errorsIn(mapped);
        edits.applyWorkspaceEditsAsync(mapped, ok -> {
            edits.reportEdit(ok, tr("status.lsp.renamed", name), tr("status.lsp.renameFailed", name));
            if (ok) {
                checkRenameConflicts(mapped, errorsBefore);
            }
        });
    }

    /** How long after a rename its files' diagnostics are compared with what they were (B17). */
    static final Duration RENAME_CHECK_DELAY = Duration.seconds(2);

    /**
     * jdtls applies a rename onto a name that is already taken (a second local {@code canvas}) without a word: the
     * conflicts JDT finds are not part of LSP's rename. So once its files have been re-checked, an error that
     * was not there before is reported, with the way back.
     */
    private void checkRenameConflicts(WorkspaceEditMapper.Mapped mapped, Set<String> before) {
        var check = new PauseTransition(RENAME_CHECK_DELAY);
        check.setOnFinished(e -> {
            List<String> added = new ArrayList<>(renamedFilesErrors(mapped));
            added.removeAll(before);
            if (!added.isEmpty()) {
                String first = added.get(0);
                host.setError(tr(
                        "status.lsp.renameIntroducedErrors",
                        added.size(),
                        first.substring(first.indexOf('\u0000') + 1),
                        MenuTitles.of(tr("command.lsp.undoRefactoring"))));
            }
        });
        check.play();
    }

    private Set<String> errorsIn(WorkspaceEditMapper.Mapped mapped) {
        return new HashSet<>(renamedFilesErrors(mapped));
    }

    /** The error messages in {@code mapped}'s files (where its renames put them), as "file\0message". */
    private List<String> renamedFilesErrors(WorkspaceEditMapper.Mapped mapped) {
        Set<Path> files = new LinkedHashSet<>();
        for (var edit : mapped.edits()) {
            files.add(ops.canonicalize(edit.file()));
        }
        for (var rename : mapped.renames()) {
            files.add(ops.canonicalize(rename.to()));
        }
        List<String> out = new ArrayList<>();
        for (Path file : files) {
            for (LspDiagnostic d : lsp.problems().getOrDefault(file, List.of())) {
                if (d.severity() == LspDiagnostic.Severity.ERROR) {
                    out.add(file.getFileName() + "\u0000" + d.message());
                }
            }
        }
        return out;
    }

    /** The document text inside a 0-based LSP range (single-line expected), or "" when out of bounds. */
    private static String textInRange(EditorBuffer b, int sl, int sc, int el, int ec) {
        try {
            CodeArea a = b.getFocusedArea();
            int from = a.getAbsolutePosition(sl, sc);
            int to = a.getAbsolutePosition(el, ec);
            return to > from ? a.getText(from, to) : "";
        } catch (RuntimeException e) {
            return "";
        }
    }
}
