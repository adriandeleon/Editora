package com.editora.harness;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import com.editora.mcp.McpBridge;
import com.fasterxml.jackson.databind.JsonNode;
import org.jspecify.annotations.Nullable;

/**
 * The Editora Agent's read-only tools (milestone 3). They lead with what an editor knows that a terminal agent has
 * to grep for: a file's outline, one symbol's body, definitions, references and hover types from the language
 * server, and its diagnostics. Plain reads, search and a file list are there for the rest.
 *
 * <p>Every path is resolved against the chat's folder and must stay inside it. Language-server lookups open the
 * file in a background tab (never the user's active one) through {@link McpBridge#openForLanguageServer}.
 */
public final class ReadTools {

    /** A read without a range shows at most this many lines. */
    static final int DEFAULT_READ_LINES = 400;

    /** At most this many search hits, references or listed files. */
    static final int MAX_HITS = 100;

    static final int MAX_LISTED_FILES = 500;

    /** Folders a file list never walks into: build output, dependencies, tool state. */
    static final Set<String> SKIPPED_DIRS = Set.of(
            ".git",
            ".hg",
            ".svn",
            "node_modules",
            "target",
            "build",
            "dist",
            "out",
            ".gradle",
            ".idea",
            ".venv",
            "venv",
            "__pycache__",
            ".mvn",
            ".next",
            ".cache",
            "bin",
            "obj");

    private ReadTools() {}

    public static List<Tool> all() {
        return List.of(
                outline(),
                readSymbol(),
                definition(),
                references(),
                hover(),
                workspaceSymbols(),
                readFile(),
                search(),
                listFiles(),
                diagnostics(),
                gitStatus());
    }

    // --- the tools -----------------------------------------------------------------------------------------

    static Tool outline() {
        return tool(
                "outline",
                "read",
                "The structure of a file from its language server: classes, methods, fields and the lines each spans."
                        + " Use it first to find your way in a file instead of reading it whole.",
                List.of(Tool.Param.string("path", true, "The file, relative to the project folder.")),
                a -> "Outline " + a.path("path").asText(),
                (a, ctx) -> {
                    Path file = path(ctx, a, "path");
                    List<McpBridge.Symbol> symbols = symbols(ctx, file);
                    StringBuilder sb = new StringBuilder();
                    render(symbols, 0, sb, new int[] {0});
                    return sb.isEmpty()
                            ? "The language server reports no symbols in " + rel(ctx, file) + "."
                            : sb.toString();
                });
    }

    static Tool readSymbol() {
        return tool(
                "read_symbol",
                "read",
                "The source of one symbol (a method, class or field), with line numbers. Name it as the outline does,"
                        + " or qualified with its container: \"bar\" or \"Foo.bar\".",
                List.of(
                        Tool.Param.string("path", true, "The file, relative to the project folder."),
                        Tool.Param.string("symbol", true, "The symbol's name, optionally Container.name.")),
                a -> "Read " + a.path("symbol").asText() + " in "
                        + a.path("path").asText(),
                (a, ctx) -> {
                    Path file = path(ctx, a, "path");
                    String wanted = a.path("symbol").asText().strip();
                    List<McpBridge.Symbol> found = new ArrayList<>();
                    find(symbols(ctx, file), wanted, "", found);
                    if (found.isEmpty()) {
                        throw new Tool.Failure("No symbol \"" + wanted + "\" in " + rel(ctx, file)
                                + ". Call outline to see the names.");
                    }
                    McpBridge.Symbol s = found.get(0);
                    String text = ctx.readFile(file);
                    String body = numbered(text, s.line(), s.endLine());
                    return found.size() == 1
                            ? body
                            : body + "\n(" + (found.size() - 1) + " more symbols are named " + wanted
                                    + "; qualify it, as Container." + wanted + ")";
                });
    }

    static Tool definition() {
        return lookup(
                "definition",
                "Where a symbol used on a line is defined, from the language server, with that line of source.",
                "Definition of ",
                (ctx, at) -> {
                    List<McpBridge.Location> locs =
                            bridge(ctx).navigate(at.file().toString(), at.line(), at.column(), false);
                    return locations(ctx, locs, "No definition found.");
                });
    }

    static Tool references() {
        return lookup(
                "references",
                "Every place a symbol used on a line is referenced, from the language server, each with its line of"
                        + " source. Better than search for code: it finds uses, not text.",
                "References of ",
                (ctx, at) -> {
                    List<McpBridge.Location> locs =
                            bridge(ctx).navigate(at.file().toString(), at.line(), at.column(), true);
                    return locations(ctx, locs, "No references found.");
                });
    }

    static Tool hover() {
        return lookup(
                "hover",
                "The language server's hover for a symbol on a line: its resolved type, signature and documentation,"
                        + " without reading the file that declares it.",
                "Hover ",
                (ctx, at) -> {
                    String text = bridge(ctx).hover(at.file().toString(), at.line(), at.column());
                    return text == null || text.isBlank() ? "The language server has no hover there." : text.strip();
                });
    }

    static Tool workspaceSymbols() {
        return tool(
                "workspace_symbols",
                "search",
                "Find classes, methods and other symbols by name across the project, from the language server of the"
                        + " active file.",
                List.of(Tool.Param.string("query", true, "The name, or part of it.")),
                a -> "Symbols matching " + a.path("query").asText(),
                (a, ctx) -> {
                    List<McpBridge.WorkspaceSymbol> found =
                            bridge(ctx).workspaceSymbols(a.path("query").asText());
                    if (found.isEmpty()) {
                        return "No symbols match.";
                    }
                    StringBuilder sb = new StringBuilder();
                    int n = 0;
                    for (McpBridge.WorkspaceSymbol s : found) {
                        if (n++ == MAX_HITS) {
                            sb.append("…(").append(found.size() - MAX_HITS).append(" more)\n");
                            break;
                        }
                        sb.append(s.kind().toLowerCase(java.util.Locale.ROOT))
                                .append(' ')
                                .append(s.name());
                        if (!s.container().isBlank()) {
                            sb.append(" in ").append(s.container());
                        }
                        if (!s.path().isBlank()) {
                            sb.append(" — ").append(relString(ctx, s.path()));
                            if (s.line() > 0) {
                                sb.append(':').append(s.line());
                            }
                        }
                        sb.append('\n');
                    }
                    return sb.toString().strip();
                });
    }

    static Tool readFile() {
        return tool(
                "read_file",
                "read",
                "A file's text with line numbers (unsaved changes included). Without a range it shows the first "
                        + DEFAULT_READ_LINES + " lines. For code, outline and read_symbol usually need far less.",
                List.of(
                        Tool.Param.string("path", true, "The file, relative to the project folder."),
                        Tool.Param.integer("start_line", false, "The first line to show (1-based)."),
                        Tool.Param.integer("end_line", false, "The last line to show.")),
                a -> "Read " + a.path("path").asText() + range(a),
                (a, ctx) -> {
                    Path file = path(ctx, a, "path");
                    // Keys are hidden in the whole file before a range is cut: a range inside a key's body has
                    // no BEGIN or END marker left for the redactor to see.
                    String text = SecretRedactor.hideKeyLines(ctx.readFile(file));
                    int total = lineCount(text);
                    int from = Math.max(1, a.path("start_line").asInt(1));
                    int to = a.hasNonNull("end_line")
                            ? a.path("end_line").asInt()
                            : Math.min(total, from + DEFAULT_READ_LINES - 1);
                    if (total == 0) {
                        return "(" + rel(ctx, file) + " is empty)";
                    }
                    if (from > total) {
                        throw new Tool.Failure(rel(ctx, file) + " has " + total + " lines.");
                    }
                    String body = numbered(text, from, Math.min(to, total));
                    return to < total
                            ? body + "\n(" + rel(ctx, file) + " has " + total + " lines; ask for start_line " + (to + 1)
                                    + " to go on)"
                            : body;
                });
    }

    static Tool search() {
        return tool(
                "search",
                "search",
                "Find text in the project's files (unsaved changes included): each hit as path:line: text. For"
                        + " where code is used, prefer references.",
                List.of(
                        Tool.Param.string("pattern", true, "The text, or a regular expression when regex is true."),
                        Tool.Param.bool("regex", "Treat pattern as a Java regular expression."),
                        Tool.Param.bool("case_sensitive", "Match case. Off by default."),
                        Tool.Param.string("glob", false, "Only files whose relative path matches, e.g. **/*.java.")),
                a -> "Search " + a.path("pattern").asText(),
                (a, ctx) -> {
                    PathMatcher glob = glob(a);
                    List<McpBridge.SearchMatch> hits = bridge(ctx)
                            .findInFiles(
                                    a.path("pattern").asText(),
                                    a.path("case_sensitive").asBoolean(false),
                                    a.path("regex").asBoolean(false),
                                    false,
                                    ctx.root().toString());
                    StringBuilder sb = new StringBuilder();
                    int shown = 0;
                    int matched = 0;
                    for (McpBridge.SearchMatch h : hits) {
                        String relPath = relString(ctx, h.file());
                        if (glob != null && !glob.matches(Path.of(relPath))) {
                            continue;
                        }
                        matched++;
                        if (shown < MAX_HITS) {
                            sb.append(relPath)
                                    .append(':')
                                    .append(h.line())
                                    .append(": ")
                                    .append(clip(hitText(ctx, h), 200))
                                    .append('\n');
                            shown++;
                        }
                    }
                    if (matched == 0) {
                        return "No matches.";
                    }
                    if (matched > shown) {
                        sb.append("…(").append(matched - shown).append(" more; narrow the pattern or the glob)");
                    }
                    return sb.toString().strip();
                });
    }

    /**
     * A search hit's line, or a placeholder when it is a line of a private key's body (one hit has no BEGIN or END
     * marker for the redactor to see, so a hit that looks like one is checked against its whole file).
     */
    private static String hitText(Tool.Context ctx, McpBridge.SearchMatch h) {
        String line = h.lineText().strip();
        if (line.length() < 16 || !line.matches("[\"']?[A-Za-z0-9+/]+={0,2}(?:\\\\n)?[\"']?,?")) {
            return line;
        }
        try {
            String[] lines =
                    SecretRedactor.hideKeyLines(ctx.readFile(Path.of(h.file()))).split("\n", -1);
            int i = h.line() - 1;
            return i >= 0 && i < lines.length && SecretRedactor.hasPlaceholder(lines[i]) ? lines[i].strip() : line;
        } catch (Tool.Failure | RuntimeException e) {
            return line;
        }
    }

    static Tool listFiles() {
        return tool(
                "list_files",
                "search",
                "The project's files, relative to its folder, skipping build output, dependencies and hidden folders.",
                List.of(
                        Tool.Param.string("glob", false, "Only paths that match, e.g. src/**/*.java."),
                        Tool.Param.string("path", false, "A folder to list instead of the whole project.")),
                a -> "List files" + (a.hasNonNull("glob") ? " " + a.get("glob").asText() : ""),
                (a, ctx) -> {
                    Path start = a.hasNonNull("path") ? path(ctx, a, "path") : ctx.root();
                    if (!Files.isDirectory(start)) {
                        throw new Tool.Failure("Not a folder: " + rel(ctx, start));
                    }
                    PathMatcher glob = glob(a);
                    List<String> found = new ArrayList<>();
                    int[] total = {0};
                    try {
                        Files.walkFileTree(start, new SimpleFileVisitor<>() {
                            @Override
                            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                                String name = dir.getFileName() == null
                                        ? ""
                                        : dir.getFileName().toString();
                                boolean skip =
                                        !dir.equals(start) && (SKIPPED_DIRS.contains(name) || name.startsWith("."));
                                return skip ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
                            }

                            @Override
                            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                                if (!attrs.isRegularFile()) {
                                    return FileVisitResult.CONTINUE;
                                }
                                Path relative = ctx.root().relativize(file);
                                if (glob == null || glob.matches(relative)) {
                                    total[0]++;
                                    if (found.size() < MAX_LISTED_FILES) {
                                        found.add(relative.toString().replace('\\', '/'));
                                    }
                                }
                                return FileVisitResult.CONTINUE;
                            }

                            @Override
                            public FileVisitResult visitFileFailed(Path file, IOException e) {
                                return FileVisitResult.CONTINUE;
                            }
                        });
                    } catch (IOException e) {
                        throw new Tool.Failure("Could not list " + rel(ctx, start) + ": " + e.getMessage());
                    }
                    if (found.isEmpty()) {
                        return "No files.";
                    }
                    java.util.Collections.sort(found);
                    String list = String.join("\n", found);
                    return total[0] > found.size()
                            ? list + "\n…(" + (total[0] - found.size()) + " more; narrow with glob or path)"
                            : list;
                });
    }

    static Tool diagnostics() {
        return tool(
                "diagnostics",
                "read",
                "The language server's errors and warnings for a file, or for the active file when no path is given.",
                List.of(Tool.Param.string("path", false, "The file, relative to the project folder.")),
                a -> "Diagnostics" + (a.hasNonNull("path") ? " " + a.get("path").asText() : ""),
                (a, ctx) -> {
                    Path file = a.hasNonNull("path") ? path(ctx, a, "path") : null;
                    List<McpBridge.Diagnostic> ds = bridge(ctx).getDiagnostics(file == null ? null : file.toString());
                    if (ds.isEmpty()) {
                        return "No diagnostics" + (file == null ? "" : " for " + rel(ctx, file)) + ".";
                    }
                    StringBuilder sb = new StringBuilder();
                    for (McpBridge.Diagnostic d : ds) {
                        sb.append(d.line())
                                .append(':')
                                .append(d.col())
                                .append(' ')
                                .append(d.severity().toLowerCase(java.util.Locale.ROOT))
                                .append(": ")
                                .append(d.message().strip())
                                .append('\n');
                    }
                    return sb.toString().strip();
                });
    }

    static Tool gitStatus() {
        return tool(
                "git_status",
                "read",
                "The branch, its upstream and the changed files of the project's Git repository.",
                List.of(),
                a -> "Git status",
                (a, ctx) -> {
                    McpBridge.GitState g = bridge(ctx).gitStatus();
                    if (!g.repo()) {
                        return "Not a Git repository (or Git is off).";
                    }
                    StringBuilder sb =
                            new StringBuilder("Branch: ").append(g.branch() == null ? "(detached)" : g.branch());
                    if (g.upstream() != null) {
                        sb.append(", upstream ")
                                .append(g.upstream())
                                .append(" (ahead ")
                                .append(g.ahead())
                                .append(", behind ")
                                .append(g.behind())
                                .append(')');
                    }
                    sb.append('\n');
                    if (g.files().isEmpty()) {
                        return sb.append("No changes.").toString();
                    }
                    for (McpBridge.GitFileState f : g.files()) {
                        sb.append(f.index()).append(f.worktree()).append(' ').append(f.path());
                        if (f.origPath() != null) {
                            sb.append(" (from ").append(f.origPath()).append(')');
                        }
                        sb.append('\n');
                    }
                    return sb.toString().strip();
                });
    }

    // --- building blocks ------------------------------------------------------------------------------------

    @FunctionalInterface
    interface Body {
        String run(JsonNode args, Tool.Context ctx) throws Tool.Failure;
    }

    @FunctionalInterface
    interface LookupBody {
        String run(Tool.Context ctx, At at) throws Tool.Failure;
    }

    /** A place a lookup asks about: a file, a 1-based line and the 1-based column of the symbol on it. */
    record At(Path file, int line, int column) {}

    static Tool tool(
            String name,
            String kind,
            String description,
            List<Tool.Param> params,
            Function<JsonNode, String> title,
            Body body) {
        return new Tool() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public String kind() {
                return kind;
            }

            @Override
            public String description() {
                return description;
            }

            @Override
            public List<Tool.Param> params() {
                return params;
            }

            @Override
            public String title(JsonNode args) {
                return title.apply(args);
            }

            @Override
            public String run(JsonNode args, Tool.Context ctx) throws Tool.Failure {
                return body.run(args, ctx);
            }
        };
    }

    /**
     * A language-server lookup at a symbol on a line. The model names the symbol rather than a column (models count
     * columns badly); the column is where the symbol stands on that line, as a whole word when it can be.
     */
    static Tool lookup(String name, String description, String titlePrefix, LookupBody body) {
        return tool(
                name,
                "read",
                description,
                List.of(
                        Tool.Param.string("path", true, "The file, relative to the project folder."),
                        Tool.Param.integer("line", true, "The 1-based line the symbol is on."),
                        Tool.Param.string("symbol", true, "The symbol as written on that line.")),
                a -> titlePrefix + a.path("symbol").asText() + " ("
                        + a.path("path").asText() + ":" + a.path("line").asText() + ")",
                (a, ctx) -> {
                    Path file = path(ctx, a, "path");
                    int line = a.path("line").asInt();
                    String symbol = a.path("symbol").asText().strip();
                    String lineText = line(ctx.readFile(file), line);
                    if (lineText == null) {
                        throw new Tool.Failure(rel(ctx, file) + " has no line " + line + ".");
                    }
                    int column = column(lineText, symbol);
                    if (column < 0) {
                        throw new Tool.Failure("\"" + symbol + "\" is not on line " + line + " of " + rel(ctx, file)
                                + ", which reads: " + clip(lineText.strip(), 200));
                    }
                    openForLsp(ctx, file);
                    return body.run(ctx, new At(file, line, column + 1));
                });
    }

    /** Where {@code symbol} starts on {@code line}, as a whole word first; -1 when it is not there. Pure. */
    static int column(String line, String symbol) {
        if (symbol.isEmpty()) {
            return -1;
        }
        int from = 0;
        while (true) {
            int i = line.indexOf(symbol, from);
            if (i < 0) {
                break;
            }
            boolean startOk = i == 0 || !Character.isJavaIdentifierPart(line.charAt(i - 1));
            int end = i + symbol.length();
            boolean endOk = end >= line.length() || !Character.isJavaIdentifierPart(line.charAt(end));
            if (startOk && endOk) {
                return i;
            }
            from = i + 1;
        }
        return line.indexOf(symbol);
    }

    static McpBridge bridge(Tool.Context ctx) throws Tool.Failure {
        McpBridge b = ctx.bridge();
        if (b == null) {
            throw new Tool.Failure("This needs an editor window, and the agent has none.");
        }
        return b;
    }

    static void openForLsp(Tool.Context ctx, Path file) throws Tool.Failure {
        String refusal = bridge(ctx).openForLanguageServer(file.toString());
        if (refusal != null) {
            throw new Tool.Failure(refusal + " Use read_file or search instead.");
        }
    }

    static List<McpBridge.Symbol> symbols(Tool.Context ctx, Path file) throws Tool.Failure {
        openForLsp(ctx, file);
        List<McpBridge.Symbol> symbols = bridge(ctx).documentSymbols(file.toString());
        if (symbols.isEmpty()) {
            throw new Tool.Failure("No outline for " + rel(ctx, file)
                    + ": its language server gave none (it may still be starting). Use read_file instead.");
        }
        return symbols;
    }

    /** The path in {@code field}, resolved against the chat's folder; refused when it leaves it. */
    static Path path(Tool.Context ctx, JsonNode args, String field) throws Tool.Failure {
        String raw = args.path(field).asText("").strip();
        if (raw.isEmpty()) {
            throw new Tool.Failure("\"" + field + "\" is empty.");
        }
        Path root = ctx.root().toAbsolutePath().normalize();
        Path p;
        try {
            p = Path.of(raw);
        } catch (RuntimeException e) {
            throw new Tool.Failure("Not a path: " + raw);
        }
        Path resolved = ProjectPaths.inside(root, p);
        if (resolved == null) {
            throw new Tool.Failure(raw + " is outside the project folder.");
        }
        return resolved;
    }

    static String rel(Tool.Context ctx, Path file) {
        String rel = ProjectPaths.relative(ctx.root(), file);
        return rel != null ? rel : file.toString();
    }

    static String relString(Tool.Context ctx, String path) {
        try {
            return rel(ctx, Path.of(path));
        } catch (RuntimeException e) {
            return path;
        }
    }

    private static void render(List<McpBridge.Symbol> symbols, int depth, StringBuilder sb, int[] count) {
        for (McpBridge.Symbol s : symbols) {
            if (count[0]++ >= 400) {
                if (count[0] == 401) {
                    sb.append("…(more symbols; use read_symbol on a container)\n");
                }
                return;
            }
            sb.append("  ".repeat(depth))
                    .append(s.kind().toLowerCase(java.util.Locale.ROOT))
                    .append(' ')
                    .append(s.name());
            if (!s.detail().isBlank()) {
                sb.append(' ').append(clip(s.detail().strip(), 120));
            }
            sb.append(" (lines ")
                    .append(s.line())
                    .append('–')
                    .append(s.endLine())
                    .append(")\n");
            render(s.children(), depth + 1, sb, count);
        }
    }

    /** Collects the symbols named {@code wanted}, plain ("bar") or qualified ("Foo.bar"); "bar(int)" counts as bar. */
    static void find(List<McpBridge.Symbol> symbols, String wanted, String container, List<McpBridge.Symbol> out) {
        for (McpBridge.Symbol s : symbols) {
            String name = s.name();
            int paren = name.indexOf('(');
            String bare = paren > 0 ? name.substring(0, paren) : name;
            String qualified = container.isEmpty() ? bare : container + "." + bare;
            boolean qualifiedTail = wanted.contains(".") && qualified.endsWith("." + wanted);
            if (wanted.equals(name) || wanted.equals(bare) || wanted.equals(qualified) || qualifiedTail) {
                out.add(s);
            }
            find(s.children(), wanted, qualified, out);
        }
    }

    /** {@link #locations} for the other tool classes: each place with its line of source. */
    static String locationsText(Tool.Context ctx, List<McpBridge.Location> locs, String none) throws Tool.Failure {
        return locations(ctx, locs, none);
    }

    private static String locations(Tool.Context ctx, List<McpBridge.Location> locs, String none) throws Tool.Failure {
        if (locs.isEmpty()) {
            return none;
        }
        Map<String, @Nullable String> texts = new LinkedHashMap<>();
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (McpBridge.Location l : locs) {
            if (n++ == MAX_HITS) {
                sb.append("…(").append(locs.size() - MAX_HITS).append(" more)\n");
                break;
            }
            String shown = relString(ctx, l.path());
            sb.append(shown).append(':').append(l.line());
            String source = null;
            if (!l.path().contains("://") && texts.size() < 30) {
                source = texts.computeIfAbsent(l.path(), p -> {
                    try {
                        Path file = ProjectPaths.inside(ctx.root(), Path.of(p));
                        return file != null ? ctx.readFile(file) : null;
                    } catch (Tool.Failure | RuntimeException e) {
                        return null;
                    }
                });
            }
            String lineText = source == null ? null : line(source, l.line());
            if (lineText != null) {
                sb.append(": ").append(clip(lineText.strip(), 200));
            }
            sb.append('\n');
        }
        return sb.toString().strip();
    }

    /** Lines {@code from..to} (1-based, inclusive) as "  12| text". Pure. */
    static String numbered(String text, int from, int to) {
        String[] lines = text.split("\n", -1);
        int last = Math.min(to, lines.length);
        int width = Integer.toString(Math.max(1, last)).length();
        StringBuilder sb = new StringBuilder();
        for (int i = Math.max(1, from); i <= last; i++) {
            String l = lines[i - 1];
            if (l.endsWith("\r")) {
                l = l.substring(0, l.length() - 1);
            }
            sb.append(String.format(java.util.Locale.ROOT, "%" + width + "d| ", i))
                    .append(l)
                    .append('\n');
        }
        return sb.toString().stripTrailing();
    }

    static int lineCount(String text) {
        if (text.isEmpty()) {
            return 0;
        }
        int n = text.split("\n", -1).length;
        return text.endsWith("\n") ? n - 1 : n;
    }

    static @Nullable String line(String text, int line) {
        String[] lines = text.split("\n", -1);
        return line >= 1 && line <= lines.length ? lines[line - 1].replace("\r", "") : null;
    }

    private static @Nullable PathMatcher glob(JsonNode a) throws Tool.Failure {
        if (!a.hasNonNull("glob") || a.get("glob").asText().isBlank()) {
            return null;
        }
        try {
            return FileSystems.getDefault()
                    .getPathMatcher("glob:" + a.get("glob").asText().strip());
        } catch (RuntimeException e) {
            throw new Tool.Failure("Not a glob: " + a.get("glob").asText());
        }
    }

    private static String range(JsonNode a) {
        if (!a.hasNonNull("start_line") && !a.hasNonNull("end_line")) {
            return "";
        }
        return ":" + a.path("start_line").asText("1")
                + (a.hasNonNull("end_line") ? "–" + a.get("end_line").asText() : "");
    }

    private static String clip(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }
}
