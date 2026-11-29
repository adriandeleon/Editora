package com.editora.ui;

import java.nio.file.Path;

import com.editora.editor.EditorBuffer;
import com.editora.lsp.LspServerRegistry;
import com.editora.text.LanguageRegistry;
import org.jspecify.annotations.Nullable;

/**
 * The temporary document a diff's revision text is lent to the file's language server as, so Show Hover and Go to
 * Definition answer on a line the file does not have (see {@link DiffCodeIntel}). Pure.
 *
 * <p>The document is named as a sibling of the file, {@code Foo__editora_revision.java} beside {@code Foo.java}, and is
 * never written: only its URI and text reach the server. A sibling, not an {@code untitled:} URI: gopls and
 * rust-analyzer serve {@code file:} documents only, jdtls finds a document's project and source folder by its path, and
 * Editora's remote and container servers translate {@code file:} paths only; a document in the file's own folder also
 * resolves imports, its package and relative paths as the file does. The name stays a valid Java type and Python module
 * name, keeps the extension (the same language, the same server) and cannot be the file's own URI.
 *
 * <p>Reasoned, not run against every server: Pyright, typescript-language-server, vscode-*-language-server and clangd
 * answer for an unsaved document like this one. jdtls reports the revision's public type as "already defined" and not
 * "in its own file", and gopls, which reads the folder as one package, reports each declaration of the revision as
 * declared twice (on the file too, until the document closes a moment later); both still answer hover and definition.
 * rust-analyzer answers nothing for a file outside the crate's module tree, which this one is.
 */
final class RevisionDocument {

    /** What a revision document's name carries before its extension. */
    static final String MARK = com.editora.lsp.LspManager.REVISION_DOCUMENT_MARK;

    /** The tokens a Go file name may end in that mean something to the build: {@code _test}, a GOOS, a GOARCH. */
    private static final java.util.Set<String> GO_SUFFIXES = java.util.Set.of(
            "test",
            "aix",
            "android",
            "darwin",
            "dragonfly",
            "freebsd",
            "hurd",
            "illumos",
            "ios",
            "js",
            "linux",
            "nacl",
            "netbsd",
            "openbsd",
            "plan9",
            "solaris",
            "wasip1",
            "windows",
            "zos",
            "386",
            "amd64",
            "amd64p32",
            "arm",
            "armbe",
            "arm64",
            "arm64be",
            "loong64",
            "mips",
            "mipsle",
            "mips64",
            "mips64le",
            "mips64p32",
            "mips64p32le",
            "ppc",
            "ppc64",
            "ppc64le",
            "riscv",
            "riscv64",
            "s390",
            "s390x",
            "sparc",
            "sparc64",
            "wasm");

    private RevisionDocument() {}

    /**
     * The temporary document for a revision of {@code file}, or null when the file has no language server or a
     * changed name would change its language (an extension-less {@code Dockerfile}, an encrypted file).
     */
    static @Nullable Path documentFor(Path file) {
        Path name = file.getFileName();
        if (name == null) {
            return null;
        }
        String own = name.toString();
        String renamed = renamed(own);
        String language = LanguageRegistry.forFileName(own);
        if (!language.equals(LanguageRegistry.forFileName(renamed))
                || LspServerRegistry.serverIdFor(language) == null) {
            return null;
        }
        return file.resolveSibling(renamed);
    }

    /**
     * {@code own} with {@link #MARK} where the name keeps what it means: before the extension, before a compound one
     * ({@code index.d.ts}: a declaration file stays one), and in a Go file before the {@code _test}, GOOS and GOARCH
     * tokens it ends in ({@code foo_test.go} stays a test file, {@code x_windows.go} keeps its build constraint). Pure.
     */
    static String renamed(String own) {
        String lower = own.toLowerCase(java.util.Locale.ROOT);
        for (String compound : new String[] {".d.ts", ".d.mts", ".d.cts"}) {
            if (lower.endsWith(compound) && own.length() > compound.length()) {
                int at = own.length() - compound.length();
                return own.substring(0, at) + MARK + own.substring(at);
            }
        }
        int dot = own.lastIndexOf('.');
        if (dot <= 0) {
            return own + MARK;
        }
        String base = own.substring(0, dot);
        if (lower.endsWith(".go")) {
            String[] tokens = base.split("_", -1);
            int keep = tokens.length;
            while (keep > 1 && GO_SUFFIXES.contains(tokens[keep - 1])) {
                keep--;
            }
            if (keep < tokens.length) {
                String head = String.join("_", java.util.Arrays.copyOfRange(tokens, 0, keep));
                String tail = String.join("_", java.util.Arrays.copyOfRange(tokens, keep, tokens.length));
                return head + MARK + "_" + tail + own.substring(dot);
            }
        }
        return base + MARK + own.substring(dot);
    }

    /**
     * As {@link #documentFor(Path)}, for the revision text {@code text}: the name also carries a short digest of the
     * text ({@code Foo__editora_revision_1a2b3c4d.java}), so two diffs of one file against different revisions never
     * share a document. They did: a loan already open for one revision was shared by a question about the other, so the
     * server answered it from the first revision's text, at the second's line and column.
     */
    static @Nullable Path documentFor(Path file, String text) {
        Path base = documentFor(file);
        if (base == null) {
            return null;
        }
        String name = String.valueOf(base.getFileName());
        int at = name.indexOf(MARK) + MARK.length();
        return base.resolveSibling(name.substring(0, at) + "_" + digest(text) + name.substring(at));
    }

    /** Eight hex digits of {@code text}'s hash. Pure. */
    static String digest(String text) {
        return String.format("%08x", text.hashCode());
    }

    /** Whether {@code path} names a revision document (its server's diagnostics for it are no one's problems). */
    static boolean is(@Nullable Path path) {
        Path name = path == null ? null : path.getFileName();
        return name != null && name.toString().contains(MARK);
    }

    /**
     * Whether a revision of {@code text}, in {@code language}, is small enough for its server: the editor's own limits,
     * a large file gets no server and the large-source tier ({@code threshold} lines, 0 for none) only up to the
     * language's limit.
     */
    static boolean fits(String text, String language, int threshold) {
        int lines = 1;
        for (int i = text.indexOf('\n'); i >= 0; i = text.indexOf('\n', i + 1)) {
            lines++;
        }
        if (EditorBuffer.largeFileMode(text.length(), lines)) {
            return false;
        }
        return LspServerRegistry.lspAllowedForSize(language, threshold > 0 && lines >= threshold, lines);
    }
}
