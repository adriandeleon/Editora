package com.editora.lsp;

import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import com.editora.fold.FoldRegions;
import com.editora.text.LspDiagnostic;
import com.editora.text.LspTextEdit;
import com.editora.text.OccurrenceSpan;
import com.editora.text.SemanticToken;
import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.SignatureHelp;
import org.jspecify.annotations.Nullable;

/**
 * A document whose language server runs in another Editora: a guest's copy of a file shared with it. The editor
 * asks {@link LspManager} about it as about any open file (under the made-up path it was {@linkplain
 * LspManager#serveRemotely served} with); the manager hands the questions it can answer this way — the read-only
 * ones — to this, and answers the rest as for a file no server holds.
 *
 * <p>Every call and every callback is on the FX thread; positions are 0-based lines and UTF-16 columns of the
 * document as the editor has it.
 */
public interface RemoteDocument {

    /** What the server elsewhere answers for this document. */
    enum Feature {
        HOVER,
        COMPLETION,
        SIGNATURE_HELP,
        DEFINITION,
        DECLARATION,
        TYPE_DEFINITION,
        IMPLEMENTATION,
        REFERENCES,
        HIGHLIGHTS,
        SYMBOLS,
        FOLDING,
        SEMANTIC_TOKENS,
        INLAY_HINTS
    }

    boolean supports(Feature feature);

    /** The server's id where it runs ({@code java}, {@code python}…), for the status bar; null before it says. */
    @Nullable
    String serverId();

    Set<Character> triggerCharacters();

    Set<Character> signatureTriggerCharacters();

    /** The problems the server last found in this document. */
    List<LspDiagnostic> diagnostics();

    void hover(int line, int character, Consumer<String> cb, Consumer<String> onFailure);

    /** Completion items, and whether the list is incomplete; returns what cancels the request. */
    Runnable completion(
            int line,
            int character,
            int triggerKind,
            @Nullable String triggerCharacter,
            BiConsumer<List<CompletionItem>, Boolean> cb);

    /** The extra edits {@code item} brings when accepted (an import line). */
    void resolveCompletion(CompletionItem item, Consumer<List<LspTextEdit>> cb);

    /** {@code item}'s documentation, once resolved; null for none. */
    void resolveCompletionDoc(CompletionItem item, Consumer<@Nullable String> cb);

    void signatureHelp(
            int line,
            int character,
            @Nullable String triggerCharacter,
            boolean retrigger,
            @Nullable SignatureHelp active,
            Consumer<@Nullable SignatureHelp> cb);

    /** Definition, declaration, type definition, implementation or references ({@code kind}) at a position. */
    void targets(Feature kind, int line, int character, Consumer<List<LspManager.Target>> cb);

    /** The text of a target outside the shared files ({@link LspManager.Target#classFileUri()}); null if refused. */
    void libraryText(String uri, Consumer<@Nullable String> cb);

    void highlights(int line, int character, Consumer<List<OccurrenceSpan>> cb);

    void symbols(Consumer<List<SymbolNode>> cb);

    void folding(Consumer<List<FoldRegions.Region>> cb);

    void semanticTokens(int startLine, int endLine, Consumer<List<SemanticToken>> cb);

    void inlayHints(int startLine, int endLine, Consumer<List<LspManager.InlayHintSpan>> cb);
}
