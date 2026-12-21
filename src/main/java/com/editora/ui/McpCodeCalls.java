package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;

import com.editora.editops.LineEndings;
import com.editora.lsp.JdtlsGenerate;
import com.editora.lsp.JdtlsRefactor;
import com.editora.lsp.LspManager;
import com.editora.lsp.SpringBootUpgrade;
import com.editora.lsp.WorkspaceEditHazards;
import com.editora.lsp.WorkspaceEditMapper;
import com.editora.lsp.XmlServer;
import com.editora.mcp.McpBridge;
import com.editora.text.LspTextEdit;
import org.eclipse.lsp4j.CodeAction;
import org.eclipse.lsp4j.Command;
import org.jspecify.annotations.Nullable;

/**
 * The language-server half of the structure and refactoring tools (docs/mcp-refactor-tools.md), shared by the IDE
 * window's bridge ({@link WindowMcpBridge}) and a session folder's ({@link WindowlessMcpBridge}): each asks the same
 * {@link LspManager} methods the editor's own commands use, on the FX thread, and waits for the answer on the calling
 * MCP thread. Places are 1-based here and 0-based on the wire.
 */
final class McpCodeCalls {

    private McpCodeCalls() {}

    /** How long one language-server answer may take. */
    static final long WAIT_SECONDS = 10;

    /** The deepest hierarchy an agent may ask for, and the most nodes one answer lists. */
    static final int MAX_DEPTH = 5;

    static final int MAX_NODES = 50;

    // --- lookups --------------------------------------------------------------------------------------------------

    /** {@code lsp_implementations} or {@code lsp_type_definition} at a 1-based place of {@code file}. */
    static List<McpBridge.Location> implementations(
            LspManager lsp, Path file, int line, int column, boolean typeDefinition) {
        CompletableFuture<List<LspManager.Target>> f = new CompletableFuture<>();
        WindowMcpBridge.mcpOnFx(() -> {
            if (typeDefinition) {
                lsp.typeDefinition(file, line - 1, Math.max(0, column - 1), f::complete);
            } else {
                lsp.implementation(file, line - 1, Math.max(0, column - 1), f::complete);
            }
            return null;
        });
        List<McpBridge.Location> out = new ArrayList<>();
        for (LspManager.Target t : await(f, typeDefinition ? "the type definition" : "the implementations")) {
            if (t.file() != null) {
                out.add(new McpBridge.Location(t.file().toString(), t.line() + 1, t.character() + 1));
            } else if (t.classFileUri() != null) {
                out.add(new McpBridge.Location(t.classFileUri(), t.line() + 1, t.character() + 1));
            }
        }
        return out;
    }

    /**
     * A call or type hierarchy, walked depth first from the symbol at a 1-based place: the anchor at depth 0, then
     * each level's children, at most {@code cap} nodes in all. {@code up} null: the Hierarchy window's own direction
     * (callers; for a type, subtypes of an interface and supertypes of anything else).
     */
    static List<McpBridge.HierarchyItem> hierarchy(
            LspManager lsp, Path file, int line, int column, boolean calls, @Nullable Boolean up, int depth, int cap) {
        boolean supported = WindowMcpBridge.mcpOnFx(
                () -> calls ? lsp.supportsCallHierarchy(file) : lsp.supportsTypeHierarchy(file));
        if (!supported) {
            throw new IllegalStateException(
                    "The language server of this file has no " + (calls ? "call" : "type") + " hierarchy.");
        }
        CompletableFuture<List<LspManager.HierarchyNode>> roots = new CompletableFuture<>();
        WindowMcpBridge.mcpOnFx(() -> {
            if (calls) {
                lsp.prepareCallHierarchy(
                        file,
                        line - 1,
                        Math.max(0, column - 1),
                        roots::complete,
                        why -> roots.completeExceptionally(new IllegalStateException(why)));
            } else {
                lsp.prepareTypeHierarchy(file, line - 1, Math.max(0, column - 1), roots::complete);
            }
            return null;
        });
        List<LspManager.HierarchyNode> anchors = await(roots, "the hierarchy");
        if (anchors.isEmpty()) {
            throw new IllegalStateException("The language server found no symbol there to show a hierarchy of.");
        }
        boolean primary =
                up != null ? up : calls || !HierarchyPanel.opensOnSubtypes(HierarchyPanel.Mode.TYPES, anchors);
        Walk walk = new Walk(
                node -> children(lsp, file, node, calls, primary),
                Math.max(1, Math.min(MAX_DEPTH, depth)),
                Math.max(1, Math.min(MAX_NODES, cap)));
        for (LspManager.HierarchyNode anchor : anchors) {
            walk.visit(anchor, 0);
        }
        return walk.out;
    }

    /** One node's children in the walk's direction, asked of the server and waited for. */
    private static List<LspManager.HierarchyNode> children(
            LspManager lsp, Path anchor, LspManager.HierarchyNode node, boolean calls, boolean primary) {
        CompletableFuture<List<LspManager.HierarchyNode>> f = new CompletableFuture<>();
        WindowMcpBridge.mcpOnFx(() -> {
            if (calls) {
                lsp.callHierarchyChildren(
                        anchor,
                        node.raw(),
                        primary,
                        f::complete,
                        why -> f.completeExceptionally(new IllegalStateException(why)));
            } else {
                lsp.typeHierarchyChildren(anchor, node.raw(), primary, f::complete);
            }
            return null;
        });
        return await(f, "the hierarchy");
    }

    /**
     * The depth-first walk of {@link #hierarchy}, with its children source as a function so a test can give it a
     * tree without a server. A level whose children pass the cap lists what fits and counts the rest in its parent's
     * {@code more}.
     */
    static final class Walk {
        private final Function<LspManager.HierarchyNode, List<LspManager.HierarchyNode>> children;
        private final int depth;
        private final int cap;
        final List<McpBridge.HierarchyItem> out = new ArrayList<>();

        Walk(Function<LspManager.HierarchyNode, List<LspManager.HierarchyNode>> children, int depth, int cap) {
            this.children = children;
            this.depth = depth;
            this.cap = cap;
        }

        void visit(LspManager.HierarchyNode node, int level) {
            if (out.size() >= cap) {
                return;
            }
            int at = out.size();
            out.add(item(node, level, 0));
            if (level >= depth) {
                return;
            }
            List<LspManager.HierarchyNode> kids = children.apply(node);
            int shown = 0;
            for (LspManager.HierarchyNode kid : kids) {
                if (out.size() >= cap) {
                    break;
                }
                visit(kid, level + 1);
                shown++;
            }
            if (shown < kids.size()) {
                out.set(at, item(node, level, kids.size() - shown));
            }
        }
    }

    /** A hierarchy node as the tools list it. Pure. */
    static McpBridge.HierarchyItem item(LspManager.HierarchyNode node, int level, int more) {
        String where = node.file() != null ? node.file().toString() : Objects.requireNonNullElse(node.libraryUri(), "");
        return new McpBridge.HierarchyItem(
                level,
                node.name(),
                node.detail(),
                node.kindName().toLowerCase(Locale.ROOT),
                where,
                node.line() + 1,
                node.col() + 1,
                more);
    }

    // --- code actions ---------------------------------------------------------------------------------------------

    /** The code actions over a 1-based range, preferred first, without those an agent cannot answer for. */
    static List<McpBridge.CodeActionInfo> codeActions(
            LspManager lsp,
            Path file,
            int startLine,
            int startColumn,
            int endLine,
            int endColumn,
            @Nullable List<String> kinds) {
        CompletableFuture<List<LspManager.CodeActionItem>> f = new CompletableFuture<>();
        WindowMcpBridge.mcpOnFx(() -> {
            lsp.codeActions(
                    file,
                    startLine - 1,
                    Math.max(0, startColumn - 1),
                    endLine - 1,
                    Math.max(0, endColumn - 1),
                    kinds == null || kinds.isEmpty() ? null : kinds,
                    f::complete);
            return null;
        });
        List<McpBridge.CodeActionInfo> out = new ArrayList<>();
        for (LspManager.CodeActionItem item : await(f, "the code actions")) {
            if (forAgents(item.raw())) {
                out.add(new McpBridge.CodeActionInfo(item.title(), item.kind(), item.preferred(), item));
            }
        }
        return out;
    }

    /**
     * Whether an agent can apply a code action: a server's {@link CodeAction} or {@link Command}, but not one the
     * editor drives with the user's choices (jdtls's generators and Move or Change Signature, lemminx's binding
     * wizard) nor one of another source (ESLint's own fixes). Pure.
     */
    static boolean forAgents(@Nullable Object raw) {
        if (raw == null || (!(raw instanceof CodeAction) && !(raw instanceof Command))) {
            return false;
        }
        String command = LspManager.commandIdOf(raw);
        return JdtlsGenerate.forCommand(command) == null
                && JdtlsRefactor.parse(command, LspManager.commandArguments(raw)) == null
                && !XmlServer.BINDING_WIZARD.equals(command);
    }

    // --- planned changes ------------------------------------------------------------------------------------------

    /**
     * The files of {@code mapped} as a {@link McpBridge.PlannedChange} lists them, each with its text before and
     * after. {@code current} gives a file's text now (an open buffer's, else the disk's); a file it cannot read keeps
     * the request-time text the edit carries, else empty.
     */
    static List<McpBridge.ChangedFile> files(
            WorkspaceEditMapper.Mapped mapped, Function<Path, @Nullable String> current) {
        List<McpBridge.ChangedFile> out = new ArrayList<>();
        List<WorkspaceEditHazards.Hazard> hazards =
                WorkspaceEditHazards.of(mapped, WorkspaceEditHazards.Disk.ASSUME_FILES);
        List<Path> listed = new ArrayList<>();
        for (WorkspaceEditMapper.FileEdit fe : mapped.edits()) {
            String before = fe.expectedText() != null ? fe.expectedText() : current.apply(fe.file());
            before = before == null ? "" : before;
            Path to = movedTo(mapped, fe.file());
            out.add(new McpBridge.ChangedFile(
                    fe.file().toString(),
                    fe.edits().size(),
                    to == null ? null : to.toString(),
                    loss(hazards, fe.file()),
                    before,
                    SpringBootUpgrade.apply(before, fe.edits())));
            listed.add(fe.file());
        }
        for (WorkspaceEditMapper.FileRename r : mapped.renames()) {
            if (!listed.contains(r.from())) {
                String text = Objects.requireNonNullElse(current.apply(r.from()), "");
                out.add(new McpBridge.ChangedFile(
                        r.from().toString(), 0, r.to().toString(), loss(hazards, r.to()), text, text));
                listed.add(r.from());
            }
        }
        for (WorkspaceEditMapper.FileCreate c : mapped.creates()) {
            if (!listed.contains(c.file())) {
                out.add(new McpBridge.ChangedFile(c.file().toString(), 0, null, loss(hazards, c.file()), "", ""));
                listed.add(c.file());
            }
        }
        for (WorkspaceEditHazards.Hazard h : hazards) {
            if (!listed.contains(h.path())) {
                String text = h.kind() == WorkspaceEditHazards.Kind.DELETE_DIRECTORY
                        ? ""
                        : Objects.requireNonNullElse(current.apply(h.path()), "");
                out.add(new McpBridge.ChangedFile(h.path().toString(), 0, null, lossName(h.kind()), text, text));
                listed.add(h.path());
            }
        }
        return out;
    }

    /** Where {@code file} moves in {@code mapped}, or null. */
    private static @Nullable Path movedTo(WorkspaceEditMapper.Mapped mapped, Path file) {
        for (WorkspaceEditMapper.FileRename r : mapped.renames()) {
            if (r.from().equals(file)) {
                return r.to();
            }
        }
        return null;
    }

    private static @Nullable String loss(List<WorkspaceEditHazards.Hazard> hazards, Path file) {
        for (WorkspaceEditHazards.Hazard h : hazards) {
            if (h.path().equals(file)) {
                return lossName(h.kind());
            }
        }
        return null;
    }

    /** How a {@link McpBridge.ChangedFile} names a loss. Pure. */
    static String lossName(WorkspaceEditHazards.Kind kind) {
        return switch (kind) {
            case DELETE_FILE -> "deleted";
            case DELETE_DIRECTORY -> "folder deleted";
            case OVERWRITE -> "replaced";
        };
    }

    /** Whether {@code mapped} moves, creates or deletes any file. */
    static boolean movesFiles(WorkspaceEditMapper.Mapped mapped) {
        return !mapped.renames().isEmpty()
                || !mapped.creates().isEmpty()
                || !mapped.deletes().isEmpty();
    }

    /** {@code mapped} with only the files of {@code kept} (absolute paths); all of it when {@code kept} is null. */
    static WorkspaceEditMapper.Mapped keep(WorkspaceEditMapper.Mapped mapped, @Nullable List<String> kept) {
        if (kept == null) {
            return mapped;
        }
        List<Path> paths = new ArrayList<>();
        for (String k : kept) {
            paths.add(Path.of(k));
        }
        List<WorkspaceEditMapper.FileEdit> edits = new ArrayList<>();
        for (WorkspaceEditMapper.FileEdit fe : mapped.edits()) {
            if (paths.contains(fe.file())) {
                edits.add(fe);
            }
        }
        List<WorkspaceEditMapper.FileRename> renames = new ArrayList<>();
        for (WorkspaceEditMapper.FileRename r : mapped.renames()) {
            if (paths.contains(r.from())) {
                renames.add(r);
            }
        }
        List<WorkspaceEditMapper.FileCreate> creates = new ArrayList<>();
        for (WorkspaceEditMapper.FileCreate c : mapped.creates()) {
            if (paths.contains(c.file())) {
                creates.add(c);
            }
        }
        List<WorkspaceEditMapper.FileDelete> deletes = new ArrayList<>();
        for (WorkspaceEditMapper.FileDelete d : mapped.deletes()) {
            if (paths.contains(d.file())) {
                deletes.add(d);
            }
        }
        return new WorkspaceEditMapper.Mapped(edits, renames, creates, deletes);
    }

    /**
     * What the user's ticks in the change list answer: {@code chosen} holds the paths left ticked and {@code command}
     * when the server command's row is. Every row ticked is all of it ({@code kept} null); the command's row unticked
     * is a rejection, since what a command changes cannot be kept apart. Pure.
     */
    static McpBridge.ChangeReview reviewed(McpBridge.PlannedChange change, List<String> chosen, String command) {
        if (change.command() != null && !chosen.contains(command)) {
            return new McpBridge.ChangeReview("rejected", null, "The user left out the language server's command.");
        }
        List<String> files = new ArrayList<>(chosen);
        files.remove(command);
        if (files.size() == change.files().size()) {
            return new McpBridge.ChangeReview("accepted", null, "");
        }
        if (files.isEmpty()) {
            return new McpBridge.ChangeReview("rejected", null, "");
        }
        return new McpBridge.ChangeReview("accepted", List.copyOf(files), "");
    }

    /**
     * An applied change in one line: "Rename to total: 7 edits in 3 files, 1 file moved." Only the files of {@code
     * kept} count when given. Pure.
     */
    static String summary(McpBridge.PlannedChange change, @Nullable List<String> kept) {
        int edits = 0;
        int files = 0;
        int moved = 0;
        for (McpBridge.ChangedFile f : change.files()) {
            if (kept != null && !kept.contains(f.path())) {
                continue;
            }
            edits += f.edits();
            files += f.edits() > 0 ? 1 : 0;
            moved += f.movesTo() != null ? 1 : 0;
        }
        StringBuilder sb = new StringBuilder(change.what()).append(": ");
        sb.append(edits).append(edits == 1 ? " edit in " : " edits in ").append(files);
        sb.append(files == 1 ? " file" : " files");
        if (moved > 0) {
            sb.append(", ").append(moved).append(moved == 1 ? " file moved" : " files moved");
        }
        if (change.command() != null) {
            sb.append(", and ran ").append(change.command());
        }
        return sb.append('.').toString();
    }

    /** A planned formatting's one file: the text before and after {@code edits}. */
    static List<McpBridge.ChangedFile> formatted(Path file, String before, List<LspTextEdit> edits) {
        return List.of(new McpBridge.ChangedFile(
                file.toString(), edits.size(), null, null, before, SpringBootUpgrade.apply(before, edits)));
    }

    /**
     * The indentation a session folder's file is formatted with, when no editor buffer knows it: its EditorConfig's
     * {@code indent_style} and {@code indent_size} (else {@code tab_width}), else tabs when a line of {@code text}
     * starts with one, and four columns. Pure.
     */
    static com.editora.lsp.FormattingIndent folderIndent(
            String text, com.editora.editorconfig.EditorConfigProperties ec) {
        Boolean spaces = ec.insertSpaces();
        if (spaces == null) {
            spaces = !(text.startsWith("\t") || text.contains("\n\t"));
        }
        Integer size = ec.indentSize() != null ? ec.indentSize() : ec.tabWidth();
        return new com.editora.lsp.FormattingIndent(
                size == null || size <= 0 ? 4 : size, spaces, ec.trimTrailingWhitespace(), ec.insertFinalNewline());
    }

    /** The formatting edits of a 1-based line range (whole file when {@code startLine} is 0), waited for. */
    static List<LspTextEdit> formatEdits(
            LspManager lsp,
            Path file,
            com.editora.lsp.FormattingIndent indent,
            String text,
            int startLine,
            int endLine) {
        CompletableFuture<List<LspTextEdit>> f = new CompletableFuture<>();
        boolean supported = WindowMcpBridge.mcpOnFx(
                () -> startLine > 0 ? lsp.supportsRangeFormatting(file) : lsp.supportsFormatting(file));
        if (!supported) {
            throw new IllegalStateException(
                    startLine > 0
                            ? "The language server of this file cannot format a range of lines; leave out start_line"
                                    + " to format the whole file."
                            : "The language server of this file does not format.");
        }
        WindowMcpBridge.mcpOnFx(() -> {
            if (startLine > 0) {
                String[] lines = text.split("\n", -1);
                int last = Math.max(startLine, Math.min(endLine <= 0 ? startLine : endLine, lines.length));
                lsp.rangeFormatting(
                        file,
                        startLine - 1,
                        0,
                        last - 1,
                        lines[Math.min(last, lines.length) - 1].length(),
                        indent,
                        f::complete);
            } else {
                lsp.formatDocument(file, indent, f::complete);
            }
            return null;
        });
        List<LspTextEdit> edits = await(f, "the formatting");
        if (edits.isEmpty()) {
            var failure = WindowMcpBridge.mcpOnFx(() -> lsp.formatFailure(file));
            if (failure != null) {
                throw new IllegalStateException("The language server did not format the file: " + failure.kind()
                        + (failure.detail() == null ? "." : " (" + failure.detail() + ")."));
            }
        }
        return edits;
    }

    /**
     * Code action {@code item} resolved by its server, not applied: its edit mapped against the documents as the
     * server had them (null when it has none), and the action itself as resolved, so applying it does not ask again.
     */
    record Resolved(
            LspManager.CodeActionItem item,
            WorkspaceEditMapper.@Nullable Mapped mapped,
            @Nullable String command) {}

    static Resolved resolve(LspManager lsp, Path file, LspManager.CodeActionItem item) {
        CompletableFuture<LspManager.ResolvedAction> f = new CompletableFuture<>();
        WindowMcpBridge.mcpOnFx(() -> {
            lsp.resolveCodeActionForPreview(file, item, f::complete);
            return null;
        });
        LspManager.ResolvedAction r = await(f, "the code action");
        if (r.failure() != null) {
            throw new IllegalStateException("The language server could not resolve the code action: " + r.failure());
        }
        return new Resolved(r.item(), r.mapped(), r.commandTitle());
    }

    // --- helpers --------------------------------------------------------------------------------------------------

    /** The text of {@code file} on disk with LF line ends, or null when it cannot be read. */
    static @Nullable String diskText(Path file) {
        try {
            return Files.isRegularFile(file) ? LineEndings.toLf(Files.readString(file)) : null;
        } catch (java.io.IOException | java.io.UncheckedIOException e) {
            return null;
        }
    }

    /** Waits {@link #WAIT_SECONDS} for {@code f}; a failure or a wait that ends is a tool error with the reason. */
    static <T> T await(CompletableFuture<T> f, String what) {
        try {
            return f.get(WAIT_SECONDS, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            throw new IllegalStateException("The language server did not answer " + what + " in time.");
        } catch (ExecutionException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            throw new IllegalStateException(String.valueOf(cause.getMessage()));
        } catch (java.util.concurrent.CancellationException e) {
            throw new IllegalStateException("No answer for " + what + ": it was abandoned.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted.");
        }
    }
}
