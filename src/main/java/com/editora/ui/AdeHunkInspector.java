package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import com.editora.mcp.McpBridge;
import org.jspecify.annotations.Nullable;

/**
 * Asks a file's language server about one hunk under review (C7, docs/design/ade/objectives.md): the errors and warnings
 * on its lines, and who uses what it declares, or what it is in when it declares nothing. Blocking: off the FX thread.
 */
final class AdeHunkInspector {

    /** Most references given. */
    static final int MAX_REFERENCES = 50;

    /** A folder's files on its language servers ({@link AdeLanguageFiles}); tests fake it. */
    interface Files extends AdeDiagnosticsCheck.Files {
        /** What {@code file} declares, nested. Throws {@link IllegalStateException} when its server does not say. */
        List<McpBridge.Symbol> symbols(Path file);

        /** Who uses the name at 1-based {@code line} and {@code column} of {@code file}. Throws as {@link #symbols}. */
        List<McpBridge.Location> references(Path file, int line, int column);
    }

    /**
     * What it found.
     *
     * @param served false when no language server checks the file; nothing else is known then
     * @param complete false when its server had not finished in time: {@code problems} may lack some
     * @param problems the errors and warnings on the hunk's lines
     * @param symbol what the references are to; empty when the hunk is in nothing the server names
     * @param references who uses it, its own declaration left out, at most {@link #MAX_REFERENCES}; null when the
     *     server could not say
     * @param more how many were left out
     */
    record Found(
            boolean served,
            boolean complete,
            List<McpBridge.Diagnostic> problems,
            String symbol,
            @Nullable List<McpBridge.Location> references,
            int more) {}

    private final long patience;

    AdeHunkInspector() {
        this(2 * 60_000);
    }

    /** It waits {@code patience} ms at most for the server's report. */
    AdeHunkInspector(long patience) {
        this.patience = patience;
    }

    /**
     * Asks {@code files} about lines {@code from} to {@code to} (1-based) of {@code file}, whose text is {@code text};
     * null when {@code stopped} says so meanwhile.
     */
    @Nullable
    Found run(Files files, Path file, String text, int from, int to, BooleanSupplier stopped) {
        AdeDiagnosticsCheck.Asked asked = files.ask(file);
        if (asked == null) {
            return new Found(false, true, List.of(), "", List.of(), 0);
        }
        long deadline = System.nanoTime() + patience * 1_000_000;
        boolean done = false;
        while (!done && System.nanoTime() < deadline) {
            if (stopped.getAsBoolean()) {
                return null;
            }
            done = asked.answered().getAsBoolean() && asked.settled().getAsBoolean();
            if (!done) {
                try {
                    Thread.sleep(50);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return null;
                }
            }
        }
        List<McpBridge.Diagnostic> problems = files.problems(file).stream()
                .filter(d ->
                        d.severity().equalsIgnoreCase("ERROR") || d.severity().equalsIgnoreCase("WARNING"))
                .filter(d -> d.line() <= to && Math.max(d.line(), d.endLine()) >= from)
                .toList();
        String name = "";
        List<McpBridge.Location> users = new ArrayList<>();
        int more = 0;
        try {
            McpBridge.Symbol symbol = symbolFor(files.symbols(file), from, to);
            if (symbol != null) {
                name = bare(symbol.name());
                List<String> lines = AdeHunks.lines(text);
                int at = symbol.line() >= 1 && symbol.line() <= lines.size()
                        ? column(lines.get(symbol.line() - 1), name)
                        : 0;
                if (at > 0) {
                    for (McpBridge.Location l : files.references(file, symbol.line(), at)) {
                        boolean itself =
                                l.line() == symbol.line() && Path.of(l.path()).equals(file);
                        if (!itself && users.size() < MAX_REFERENCES) {
                            users.add(l);
                        } else if (!itself) {
                            more++;
                        }
                    }
                }
            }
        } catch (IllegalStateException unsaid) {
            return new Found(true, done, problems, name, null, 0);
        }
        return new Found(true, done, problems, name, users, more);
    }

    /**
     * What a hunk at lines {@code from} to {@code to} is about: the first thing declared on them (a class with its
     * members is the class), else the innermost thing around them; null for none.
     */
    static McpBridge.@Nullable Symbol symbolFor(List<McpBridge.Symbol> outline, int from, int to) {
        McpBridge.Symbol declared = declared(outline, from, to);
        return declared != null ? declared : around(outline, from);
    }

    private static McpBridge.@Nullable Symbol declared(List<McpBridge.Symbol> outline, int from, int to) {
        McpBridge.Symbol first = null;
        for (McpBridge.Symbol s : outline) {
            boolean on = s.line() >= from && s.line() <= to;
            McpBridge.Symbol inner = on ? null : declared(s.children(), from, to);
            McpBridge.Symbol own = on ? s : inner; // a class declared here, its members with it: the class
            if (own != null && (first == null || own.line() < first.line())) {
                first = own;
            }
        }
        return first;
    }

    private static McpBridge.@Nullable Symbol around(List<McpBridge.Symbol> outline, int line) {
        for (McpBridge.Symbol s : outline) {
            if (s.line() <= line && s.endLine() >= line) {
                McpBridge.Symbol inner = around(s.children(), line);
                return inner != null ? inner : s;
            }
        }
        return null;
    }

    /** {@code retry(int) : void} as its name is in the text: {@code retry}. */
    static String bare(String name) {
        int end = 0;
        while (end < name.length()
                && (Character.isUnicodeIdentifierPart(name.charAt(end)) || "$-#@.".indexOf(name.charAt(end)) >= 0)) {
            end++;
        }
        return end == 0 ? name : name.substring(0, end);
    }

    /** The 1-based column {@code name} starts at in {@code line} as a whole word; 0 when it is not there. */
    static int column(String line, String name) {
        for (int at = line.indexOf(name); at >= 0 && !name.isEmpty(); at = line.indexOf(name, at + 1)) {
            int end = at + name.length();
            if ((at == 0 || !Character.isUnicodeIdentifierPart(line.charAt(at - 1)))
                    && (end >= line.length() || !Character.isUnicodeIdentifierPart(line.charAt(end)))) {
                return at + 1;
            }
        }
        return 0;
    }
}
