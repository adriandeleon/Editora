package com.editora.lsp;

import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

import com.editora.config.PathKeys;
import com.editora.process.ExecTargets;
import com.editora.text.LspTextEdit;
import org.eclipse.lsp4j.CreateFile;
import org.eclipse.lsp4j.DeleteFile;
import org.eclipse.lsp4j.RenameFile;
import org.eclipse.lsp4j.SnippetTextEdit;
import org.eclipse.lsp4j.TextDocumentEdit;
import org.eclipse.lsp4j.TextEdit;
import org.eclipse.lsp4j.WorkspaceEdit;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.jspecify.annotations.Nullable;

/**
 * Maps an LSP {@link WorkspaceEdit} — a quick fix's changes, possibly across several files — into neutral
 * per-file {@link LspTextEdit} batches the editor can apply ({@code EditorBuffer.applyLspEdits}, one undo
 * unit per file). Handles both wire shapes: the legacy {@code changes} URI→edits map and the modern
 * {@code documentChanges} list of {@link TextDocumentEdit}s (what jdtls sends once the client declares
 * {@code workspaceEdit.documentChanges}).
 *
 * <p><b>All-or-nothing:</b> returns {@code null} when the edit contains anything that can't be applied
 * faithfully — a non-{@code file:} URI, a {@link SnippetTextEdit}, a text edit with a missing range or a
 * negative position, or a text edit trailing a {@code RenameFile} — because applying <i>half</i> a refactoring corrupts the
 * workspace; the caller then answers {@code applied=false} so the server knows nothing happened.
 * Create, rename, and delete resource operations retain their overwrite/ignore/recursive options; rename and
 * delete are terminal because a following text edit would address the post-operation filesystem. Pure of
 * JavaFX; unit-tested.
 */
public final class WorkspaceEditMapper {

    private WorkspaceEditMapper() {}

    /**
     * One file's share of a workspace edit, with what it may be applied to.
     *
     * <p>{@code version} and {@code expectedText} guard a document the server had open: the protocol version
     * it named, and the text it had been sent when the request went out. {@code diskPreimageAt} guards a file
     * the server did <em>not</em> have open — it computed the edit from the file on disk, so the edit is
     * valid only for a clean buffer whose file has not been modified since that instant (epoch millis, the
     * moment the request was sent). Null when the target was open on the server.
     */
    public record FileEdit(
            Path file,
            List<LspTextEdit> edits,
            @Nullable Integer version,
            @Nullable String expectedText,
            @Nullable Long diskPreimageAt) {
        public FileEdit(Path file, List<LspTextEdit> edits) {
            this(file, edits, null, null, null);
        }

        public FileEdit(Path file, List<LspTextEdit> edits, Integer version, String expectedText) {
            this(file, edits, version, expectedText, null);
        }
    }

    /**
     * Timestamps coarser than a second (FAT, older ext3/HFS+) can record a write made after the request as
     * if it happened before it; a whole-second timestamp therefore has to predate the request by this much.
     */
    static final long COARSE_TIMESTAMP_MARGIN_MILLIS = 2000;

    /**
     * Whether a file last modified at {@code lastModifiedMillis} is certain not to have changed since a
     * request sent at {@code sentAtMillis} — the condition under which the file's current content is the
     * content the server computed its edit from. False for an unknown request time ({@code <= 0}) or a
     * missing file ({@code < 0}), so anything that cannot be shown is refused.
     */
    public static boolean unchangedSince(long lastModifiedMillis, long sentAtMillis) {
        if (sentAtMillis <= 0 || lastModifiedMillis < 0) {
            return false;
        }
        long margin = lastModifiedMillis % 1000 == 0 ? COARSE_TIMESTAMP_MARGIN_MILLIS : 0;
        return lastModifiedMillis + margin < sentAtMillis;
    }

    /**
     * As {@link #unchangedSince(long, long)}, for a modification time stamped by the clock of the machine
     * {@code file} lives on. A remote host's clock is converted to the latest local instant it can stand for
     * (after rounding a whole-second time up by the coarse margin, as SFTP reports whole seconds), so a skewed
     * host clock cannot pass off a write made after the request as one made before it. A host whose clock
     * cannot be read proves nothing.
     */
    public static boolean unchangedSince(Path file, long lastModifiedMillis, long sentAtMillis) {
        if (file == null || file.getFileSystem() == FileSystems.getDefault()) {
            return unchangedSince(lastModifiedMillis, sentAtMillis);
        }
        if (sentAtMillis <= 0 || lastModifiedMillis < 0) {
            return false;
        }
        long margin = lastModifiedMillis % 1000 == 0 ? COARSE_TIMESTAMP_MARGIN_MILLIS : 0;
        long local = ExecTargets.forPath(file).latestLocalTime(lastModifiedMillis + margin);
        return local >= 0 && local < sentAtMillis;
    }

    /** A {@code RenameFile} resource operation — jdtls emits one when a public class is renamed (the
     *  {@code .java} file must move too). {@code overwrite} mirrors the op's option (#676). */
    public record FileRename(Path from, Path to, boolean overwrite) {}

    public record FileCreate(Path file, boolean overwrite, boolean ignoreIfExists) {}

    public record FileDelete(Path file, boolean recursive, boolean ignoreIfNotExists) {}

    /** A whole workspace edit: per-file text batches plus its filesystem operations. */
    public record Mapped(
            List<FileEdit> edits, List<FileRename> renames, List<FileCreate> creates, List<FileDelete> deletes) {
        public Mapped(List<FileEdit> edits, List<FileRename> renames) {
            this(edits, renames, List.of(), List.of());
        }
    }

    /**
     * See the class doc: insertion-ordered per-file batches plus create/rename/delete operations, or
     * {@code null} for a non-file URI, snippet edit, or text edit after a rename/delete. Create may precede
     * edits to the newly created file, which is the standard LSP shape, or follow edits to other files.
     * An empty edit is a valid no-op.
     */
    public static @Nullable Mapped map(WorkspaceEdit edit) {
        return map(edit, DocumentUris::toPath);
    }

    /** As {@link #map(WorkspaceEdit)}, reading the edit's URIs with {@code toPath} (the answering server's). */
    static @Nullable Mapped map(WorkspaceEdit edit, Function<String, @Nullable Path> toPath) {
        if (edit == null) {
            return new Mapped(List.of(), List.of(), List.of(), List.of());
        }
        Map<Path, List<LspTextEdit>> byFile = new LinkedHashMap<>();
        Map<Path, Integer> versions = new LinkedHashMap<>();
        List<FileRename> renames = new ArrayList<>();
        List<FileCreate> creates = new ArrayList<>();
        List<FileDelete> deletes = new ArrayList<>();
        boolean terminalResourceOperation = false;
        boolean sawTextEdit = false;
        int resourcePhase = 0; // create=0, rename=1, delete=2; application stages in that order
        if (edit.getDocumentChanges() != null) {
            for (var change : edit.getDocumentChanges()) {
                if (change == null) {
                    return null;
                }
                if (change.isLeft()) {
                    if (terminalResourceOperation) {
                        return null; // an edit after rename/delete addresses a changed filesystem world
                    }
                    TextDocumentEdit tde = change.getLeft();
                    List<TextEdit> plain = plainEdits(tde.getEdits());
                    if (tde.getTextDocument() == null
                            || plain == null
                            || !addEdits(byFile, toPath, tde.getTextDocument().getUri(), plain)) {
                        return null;
                    }
                    Path file = toPath.apply(tde.getTextDocument().getUri());
                    if (file == null) {
                        return null; // addEdits above has already refused this URI
                    }
                    Integer version = tde.getTextDocument().getVersion();
                    if (versions.containsKey(file) && !Objects.equals(versions.get(file), version)) {
                        return null; // contradictory versions for one document cannot be applied atomically
                    }
                    versions.put(file, version);
                    sawTextEdit = true;
                } else if (change.getRight() instanceof RenameFile rf) {
                    if (resourcePhase > 1) {
                        return null; // grouped staging cannot preserve a rename after a delete
                    }
                    resourcePhase = 1;
                    Path from = toPath.apply(rf.getOldUri());
                    Path to = toPath.apply(rf.getNewUri());
                    if (from == null || to == null) {
                        return null;
                    }
                    boolean overwrite = rf.getOptions() != null
                            && Boolean.TRUE.equals(rf.getOptions().getOverwrite());
                    renames.add(new FileRename(from, to, overwrite));
                    terminalResourceOperation = true;
                } else if (change.getRight() instanceof CreateFile cf) {
                    if (resourcePhase > 0) {
                        return null; // grouped staging applies every create before every rename/delete
                    }
                    Path file = toPath.apply(cf.getUri());
                    if (file == null) {
                        return null;
                    }
                    // Staging applies every create before every text edit. A create that follows text edits
                    // can be hoisted there without changing meaning unless one of those edits already
                    // addressed this path. jdtls's package rename is [edits…, CreateFile, RenameFile…,
                    // DeleteFile]; refusing the order outright made a Java package impossible to rename.
                    if (sawTextEdit && byFile.containsKey(file)) {
                        return null;
                    }
                    boolean overwrite = cf.getOptions() != null
                            && Boolean.TRUE.equals(cf.getOptions().getOverwrite());
                    boolean ignore = cf.getOptions() != null
                            && Boolean.TRUE.equals(cf.getOptions().getIgnoreIfExists());
                    creates.add(new FileCreate(file, overwrite, ignore));
                } else if (change.getRight() instanceof DeleteFile df) {
                    resourcePhase = 2;
                    Path file = toPath.apply(df.getUri());
                    if (file == null) {
                        return null;
                    }
                    boolean recursive = df.getOptions() != null
                            && Boolean.TRUE.equals(df.getOptions().getRecursive());
                    boolean ignore = df.getOptions() != null
                            && Boolean.TRUE.equals(df.getOptions().getIgnoreIfNotExists());
                    deletes.add(new FileDelete(file, recursive, ignore));
                    terminalResourceOperation = true;
                } else {
                    return null;
                }
            }
        } else if (edit.getChanges() != null) {
            for (var entry : edit.getChanges().entrySet()) {
                if (!addEdits(byFile, toPath, entry.getKey(), entry.getValue())) {
                    return null;
                }
            }
        }
        List<FileEdit> out = new ArrayList<>(byFile.size());
        byFile.forEach(
                (file, edits) -> out.add(new FileEdit(file, List.copyOf(edits), versions.get(file), null, null)));
        if (!independentRenames(renames)) {
            return null;
        }
        return new Mapped(out, List.copyOf(renames), List.copyOf(creates), List.copyOf(deletes));
    }

    /**
     * The first URI in {@code edit} that names no file this client can place — lemminx's "Generate missing file"
     * sends a relative {@code tmp/…/nothere.xsd} — or null when every URI resolves. Lets a refused edit say why
     * instead of only "Could not apply".
     */
    static @Nullable String unresolvedUri(@Nullable WorkspaceEdit edit, Function<String, @Nullable Path> toPath) {
        if (edit == null) {
            return null;
        }
        List<String> uris = new ArrayList<>();
        if (edit.getDocumentChanges() != null) {
            for (var change : edit.getDocumentChanges()) {
                if (change == null) {
                    continue;
                }
                if (change.isLeft()) {
                    if (change.getLeft().getTextDocument() != null) {
                        uris.add(change.getLeft().getTextDocument().getUri());
                    }
                } else if (change.getRight() instanceof RenameFile rf) {
                    uris.add(rf.getOldUri());
                    uris.add(rf.getNewUri());
                } else if (change.getRight() instanceof CreateFile cf) {
                    uris.add(cf.getUri());
                } else if (change.getRight() instanceof DeleteFile df) {
                    uris.add(df.getUri());
                }
            }
        } else if (edit.getChanges() != null) {
            uris.addAll(edit.getChanges().keySet());
        }
        for (String uri : uris) {
            if (uri == null || toPath.apply(uri) == null) {
                return String.valueOf(uri);
            }
        }
        return null;
    }

    /** Grouped execution can preserve only renames whose source and destination paths are disjoint. */
    private static boolean independentRenames(List<FileRename> renames) {
        Set<String> touched = new HashSet<>();
        for (FileRename rename : renames) {
            if (!touched.add(PathKeys.normalizedKey(rename.from()))
                    || !touched.add(PathKeys.normalizedKey(rename.to()))) {
                return false;
            }
        }
        return true;
    }

    /** Adds request-time document snapshots to unversioned edits so an async response can be rejected if
     *  any target changes before application. Protocol versions remain authoritative when present. */
    public static Mapped withExpectedText(Mapped mapped, Map<Path, String> expected) {
        if (mapped == null || expected == null || expected.isEmpty()) {
            return mapped;
        }
        List<FileEdit> edits = new ArrayList<>(mapped.edits().size());
        for (FileEdit edit : mapped.edits()) {
            edits.add(new FileEdit(
                    edit.file(),
                    edit.edits(),
                    edit.version(),
                    expected.getOrDefault(edit.file(), edit.expectedText()),
                    edit.diskPreimageAt()));
        }
        return new Mapped(List.copyOf(edits), mapped.renames(), mapped.creates(), mapped.deletes());
    }

    /**
     * Unwraps LSP 3.18's {@code Either<TextEdit, SnippetTextEdit>} document edits to plain ones, or
     * {@code null} if any is a {@link SnippetTextEdit}.
     *
     * <p>A snippet edit's text carries tab-stop syntax ({@code ${1:name}}) that the editor's
     * {@code applyLspEdits} would insert <em>verbatim</em>, so treating one as plain text writes the
     * placeholder markup into the user's file. Refusing the whole edit is the class's all-or-nothing rule.
     * In practice this never fires: a server may only send snippet edits once the client advertises the
     * capability, which Editora does not.
     */
    private static @Nullable List<TextEdit> plainEdits(List<Either<TextEdit, SnippetTextEdit>> edits) {
        if (edits == null) {
            return List.of();
        }
        List<TextEdit> out = new ArrayList<>(edits.size());
        for (Either<TextEdit, SnippetTextEdit> e : edits) {
            if (e == null) {
                return null; // an edit that cannot be read cannot be placed: refuse, do not drop it
            }
            if (!e.isLeft()) {
                return null;
            }
            out.add(e.getLeft());
        }
        return out;
    }

    /**
     * Accumulates one document's edits under its resolved file; false when the URI isn't a local file or
     * an edit has no usable range.
     */
    private static boolean addEdits(
            Map<Path, List<LspTextEdit>> byFile,
            Function<String, @Nullable Path> toPath,
            String uri,
            List<TextEdit> edits) {
        Path file = toPath.apply(uri);
        if (file == null) {
            return false;
        }
        List<LspTextEdit> bucket = byFile.computeIfAbsent(file, f -> new ArrayList<>());
        if (edits != null) {
            for (TextEdit e : edits) {
                // An edit with no range, or a negative coordinate, has no place in the document. Leaving
                // it out applied the rest of the refactoring and reported success; the whole edit is
                // refused instead (the class's all-or-nothing rule).
                if (e == null || e.getRange() == null) {
                    return false;
                }
                var s = e.getRange().getStart();
                var en = e.getRange().getEnd();
                if (s == null
                        || en == null
                        || s.getLine() < 0
                        || s.getCharacter() < 0
                        || en.getLine() < 0
                        || en.getCharacter() < 0) {
                    return false;
                }
                bucket.add(new LspTextEdit(
                        s.getLine(),
                        s.getCharacter(),
                        en.getLine(),
                        en.getCharacter(),
                        e.getNewText() == null ? "" : e.getNewText()));
            }
        }
        return true;
    }
}
