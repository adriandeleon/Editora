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
 * <p>Run against the real servers ({@code RevisionDocumentServersProbeFxTest}, 2026-11-29): Pyright 1.1 and
 * typescript-language-server 5 answer hover and definition in the revision and into the project's other files, and the
 * file's own diagnostics stay clean. jdtls 1.63 answers only in an imported project (a trusted folder; with imports off
 * its {@code didOpen} reads the document from disk and fails), takes the revision's type for the file's of the same name
 * (so the revision's declaration is lent renamed, {@link #lentText}), and gives no place for a declaration in the
 * revision (Go to Definition reads the revision's outline then, {@link #declaredIn}). Still only reasoned: gopls, which
 * reads the folder as one package, reports each declaration of the revision as declared twice (on the file too, until
 * the document closes a moment later); rust-analyzer answers nothing for a file outside the crate's module tree, which
 * this one is; vscode-*-language-server and clangd answer for an unsaved document.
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

    /**
     * The text a revision of {@code file} is lent to its server as. Java's is renamed: the revision declares the file's
     * own type again ({@code class App} in {@code App__editora_revision_….java}), and jdtls resolves that name to the
     * file's type, so a hover on a member only the revision has showed the file's class and Go to Definition found
     * nothing (probed against jdtls 1.63, {@code RevisionDocumentServersProbeFxTest}). The revision's declaration of it
     * is lent as {@link #javaStandIn}, a name of the same length, so no line or column moves. Other text is lent as it
     * is. Pure.
     */
    static String lentText(Path file, String text) {
        String name = javaTypeName(file);
        if (name == null) {
            return text;
        }
        int at = javaTypeDeclaration(text, name);
        return at < 0 ? text : text.substring(0, at) + javaStandIn(name) + text.substring(at + name.length());
    }

    /**
     * {@code hover}, the server's answer about a revision lent as {@link #lentText}, as it is shown: the file's own
     * type name where the stand-in was, and a link to the revision document (which is no file to open) as its text.
     * Pure.
     */
    static String shownHover(Path file, String hover) {
        String shown = hover;
        String name = javaTypeName(file);
        if (name != null) {
            shown = java.util.regex.Pattern.compile("(?<![\\p{javaJavaIdentifierPart}])"
                            + java.util.regex.Pattern.quote(javaStandIn(name))
                            + "(?![\\p{javaJavaIdentifierPart}])")
                    .matcher(shown)
                    .replaceAll(java.util.regex.Matcher.quoteReplacement(name));
        }
        return shown.replaceAll("\\[([^\\]]*)\\]\\([^)\\s]*" + MARK + "[^)\\s]*\\)", "$1");
    }

    /** A name of {@code name}'s length that is not {@code name}: its last character made {@code $} ({@code _}). */
    static String javaStandIn(String name) {
        char last = name.charAt(name.length() - 1);
        return name.substring(0, name.length() - 1) + (last == '$' ? '_' : '$');
    }

    /** The type a Java file is named after ({@code App} for {@code App.java}), or null for any other file. */
    private static @Nullable String javaTypeName(Path file) {
        Path n = file.getFileName();
        String own = n == null ? "" : n.toString();
        if (!own.endsWith(".java") || own.length() == ".java".length()) {
            return null;
        }
        String name = own.substring(0, own.length() - ".java".length());
        if (!Character.isJavaIdentifierStart(name.charAt(0))) {
            return null;
        }
        for (int i = 1; i < name.length(); i++) {
            if (!Character.isJavaIdentifierPart(name.charAt(i))) {
                return null;
            }
        }
        return name;
    }

    private static final java.util.Set<String> TYPE_KEYWORDS = java.util.Set.of("class", "interface", "enum", "record");

    /**
     * Where Java {@code text} declares a type named {@code name} ({@code class}, {@code interface}, {@code enum},
     * {@code record}, {@code @interface}): the offset of the name, or -1. Comments, strings, text blocks and character
     * literals are skipped. Pure.
     */
    static int javaTypeDeclaration(String text, String name) {
        int n = text.length();
        String previous = null;
        int i = 0;
        while (i < n) {
            char c = text.charAt(i);
            if (c == '/' && i + 1 < n && text.charAt(i + 1) == '/') {
                int end = text.indexOf('\n', i);
                i = end < 0 ? n : end;
            } else if (c == '/' && i + 1 < n && text.charAt(i + 1) == '*') {
                int end = text.indexOf("*/", i + 2);
                i = end < 0 ? n : end + 2;
                continue; // a comment between the keyword and the name keeps the keyword
            } else if (text.startsWith("\"\"\"", i)) {
                i = closing(text, i + 3, "\"\"\"");
                previous = null;
            } else if (c == '"' || c == '\'') {
                i = closing(text, i + 1, String.valueOf(c));
                previous = null;
            } else if (Character.isJavaIdentifierStart(c)) {
                int start = i;
                while (i < n && Character.isJavaIdentifierPart(text.charAt(i))) {
                    i++;
                }
                String word = text.substring(start, i);
                if (word.equals(name) && previous != null && TYPE_KEYWORDS.contains(previous)) {
                    return start;
                }
                previous = word;
            } else {
                if (!Character.isWhitespace(c)) {
                    previous = null;
                }
                i++;
            }
        }
        return -1;
    }

    /** The offset just past the unescaped {@code quote} that closes a literal from {@code from} (a line's end). */
    private static int closing(String text, int from, String quote) {
        boolean block = quote.length() > 1;
        for (int i = from; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\\') {
                i++;
            } else if (!block && c == '\n') {
                return i;
            } else if (text.startsWith(quote, i)) {
                return i + quote.length();
            }
        }
        return text.length();
    }

    /** The identifier at or just before 0-based {@code line}:{@code column} of {@code text}, or null. Pure. */
    static @Nullable String identifierAt(String text, int line, int column) {
        int start = 0;
        for (int l = 0; l < line; l++) {
            int nl = text.indexOf('\n', start);
            if (nl < 0) {
                return null;
            }
            start = nl + 1;
        }
        int end = text.indexOf('\n', start);
        String row = text.substring(start, end < 0 ? text.length() : end);
        int at = Math.min(Math.max(0, column), row.length());
        if (at == row.length() || !Character.isJavaIdentifierPart(row.charAt(at))) {
            at--; // the caret just after the name
        }
        if (at < 0 || !Character.isJavaIdentifierPart(row.charAt(at))) {
            return null;
        }
        int from = at;
        while (from > 0 && Character.isJavaIdentifierPart(row.charAt(from - 1))) {
            from--;
        }
        int to = at + 1;
        while (to < row.length() && Character.isJavaIdentifierPart(row.charAt(to))) {
            to++;
        }
        return row.substring(from, to);
    }

    /**
     * Where the revision's outline {@code symbols} declares {@code name}: the 0-based line and column of the name on
     * the first symbol of that name (a method's {@code helper()} is {@code helper}), or null. What Go to Definition goes
     * to when the server answers nothing for the revision's own declaration, as jdtls does for a document not on disk.
     * Pure.
     */
    static int @Nullable [] declaredIn(java.util.List<com.editora.lsp.SymbolNode> symbols, String name, String text) {
        java.util.List<String> lines = text.lines().toList();
        for (com.editora.lsp.SymbolNode s : symbols) {
            if (name.equals(bareName(s.name()))) {
                for (int l = s.line(); l <= Math.min(s.endLine(), lines.size() - 1); l++) {
                    int col = wordAt(lines.get(l), name);
                    if (col >= 0) {
                        return new int[] {l, col};
                    }
                }
            }
            int[] inner = declaredIn(s.children(), name, text);
            if (inner != null) {
                return inner;
            }
        }
        return null;
    }

    /** A symbol's name without what a server adds to it: {@code helper(int)}, {@code greet : String}. */
    private static String bareName(String symbol) {
        int end = 0;
        while (end < symbol.length() && Character.isJavaIdentifierPart(symbol.charAt(end))) {
            end++;
        }
        return symbol.substring(0, end);
    }

    /** The column of {@code word} as a whole identifier in {@code row}, or -1. */
    private static int wordAt(String row, String word) {
        for (int i = row.indexOf(word); i >= 0; i = row.indexOf(word, i + 1)) {
            boolean before = i > 0 && Character.isJavaIdentifierPart(row.charAt(i - 1));
            int after = i + word.length();
            if (!before && (after >= row.length() || !Character.isJavaIdentifierPart(row.charAt(after)))) {
                return i;
            }
        }
        return -1;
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
