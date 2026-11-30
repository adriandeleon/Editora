package com.editora.vim;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.jspecify.annotations.Nullable;

/**
 * A vimrc, as far as Vim mode reads one: {@code set}, {@code let mapleader}, the {@code map} family
 * ({@code nnoremap}, {@code imap}, {@code unmap}, {@code mapclear}, …), {@code source}, and {@code if has('editora')}
 * blocks. Plugin and display lines ({@code syntax}, {@code colorscheme}, {@code Plug}, {@code autocmd}, …) are passed
 * over quietly; anything else is reported back, so one vimrc can serve Vim, Neovim and Editora.
 */
public final class VimConfig {

    private VimConfig() {}

    /** Sources nested deeper than this stop (a file that sources itself). */
    public static final int MAX_DEPTH = 5;

    /** Lines a vimrc may hold that mean nothing here and are not worth a word: display, plugins, events. */
    private static final Set<String> QUIET = Set.of(
            "syntax",
            "syn",
            "filetype",
            "filet",
            "colorscheme",
            "colo",
            "highlight",
            "hi",
            "autocmd",
            "au",
            "augroup",
            "aug",
            "packadd",
            "pa",
            "plug",
            "call",
            "runtime",
            "ru",
            "language",
            "lang",
            "scriptencoding",
            "scripte",
            "setlocal",
            "setl",
            "setglobal",
            "setg",
            "command",
            "com",
            "nohlsearch",
            "noh",
            "sign",
            "redraw",
            "silent",
            "sil",
            "echo",
            "echom",
            "echomsg",
            "unlet",
            "execute",
            "exe",
            "lua",
            "python",
            "py",
            "python3",
            "py3",
            "sethandler");

    /** A map command: the modes it covers, and what it does. */
    private record MapCommand(String full, int min, Set<VimMappings.MapMode> modes, Kind kind, boolean noremap) {
        enum Kind {
            MAP,
            UNMAP,
            CLEAR
        }
    }

    private static final Set<VimMappings.MapMode> NVO =
            EnumSet.of(VimMappings.MapMode.NORMAL, VimMappings.MapMode.VISUAL, VimMappings.MapMode.OPERATOR);
    private static final Set<VimMappings.MapMode> N = EnumSet.of(VimMappings.MapMode.NORMAL);
    private static final Set<VimMappings.MapMode> V = EnumSet.of(VimMappings.MapMode.VISUAL);
    private static final Set<VimMappings.MapMode> O = EnumSet.of(VimMappings.MapMode.OPERATOR);
    private static final Set<VimMappings.MapMode> I = EnumSet.of(VimMappings.MapMode.INSERT);
    private static final Set<VimMappings.MapMode> C = EnumSet.of(VimMappings.MapMode.COMMAND_LINE);
    /** {@code map!}'s modes: insert and the command line. */
    private static final Set<VimMappings.MapMode> IC =
            EnumSet.of(VimMappings.MapMode.INSERT, VimMappings.MapMode.COMMAND_LINE);

    private static final List<MapCommand> MAP_COMMANDS = List.of(
            new MapCommand("map", 3, NVO, MapCommand.Kind.MAP, false),
            new MapCommand("noremap", 2, NVO, MapCommand.Kind.MAP, true),
            new MapCommand("nmap", 2, N, MapCommand.Kind.MAP, false),
            new MapCommand("nnoremap", 2, N, MapCommand.Kind.MAP, true),
            new MapCommand("vmap", 2, V, MapCommand.Kind.MAP, false),
            new MapCommand("vnoremap", 2, V, MapCommand.Kind.MAP, true),
            new MapCommand("xmap", 2, V, MapCommand.Kind.MAP, false),
            new MapCommand("xnoremap", 2, V, MapCommand.Kind.MAP, true),
            new MapCommand("omap", 2, O, MapCommand.Kind.MAP, false),
            new MapCommand("onoremap", 3, O, MapCommand.Kind.MAP, true),
            new MapCommand("imap", 2, I, MapCommand.Kind.MAP, false),
            new MapCommand("inoremap", 3, I, MapCommand.Kind.MAP, true),
            new MapCommand("cmap", 2, C, MapCommand.Kind.MAP, false),
            new MapCommand("cnoremap", 3, C, MapCommand.Kind.MAP, true),
            new MapCommand("unmap", 3, NVO, MapCommand.Kind.UNMAP, false),
            new MapCommand("nunmap", 3, N, MapCommand.Kind.UNMAP, false),
            new MapCommand("vunmap", 2, V, MapCommand.Kind.UNMAP, false),
            new MapCommand("xunmap", 2, V, MapCommand.Kind.UNMAP, false),
            new MapCommand("ounmap", 2, O, MapCommand.Kind.UNMAP, false),
            new MapCommand("iunmap", 2, I, MapCommand.Kind.UNMAP, false),
            new MapCommand("cunmap", 2, C, MapCommand.Kind.UNMAP, false),
            new MapCommand("mapclear", 4, NVO, MapCommand.Kind.CLEAR, false),
            new MapCommand("nmapclear", 5, N, MapCommand.Kind.CLEAR, false),
            new MapCommand("vmapclear", 5, V, MapCommand.Kind.CLEAR, false),
            new MapCommand("xmapclear", 5, V, MapCommand.Kind.CLEAR, false),
            new MapCommand("omapclear", 5, O, MapCommand.Kind.CLEAR, false),
            new MapCommand("imapclear", 5, I, MapCommand.Kind.CLEAR, false),
            new MapCommand("cmapclear", 5, C, MapCommand.Kind.CLEAR, false));

    /** The map command {@code name} abbreviates, or null. */
    private static @Nullable MapCommand mapCommand(String name) {
        for (MapCommand c : MAP_COMMANDS) {
            if (c.full().equals(name)) {
                return c;
            }
        }
        for (MapCommand c : MAP_COMMANDS) {
            if (name.length() >= c.min() && c.full().startsWith(name)) {
                return c;
            }
        }
        return null;
    }

    /** Whether {@code name} is one of the map commands (for {@code :} and a vimrc alike). */
    static boolean isMapCommand(String name) {
        return mapCommand(name) != null;
    }

    /**
     * Runs one map command ({@code nnoremap <leader>w :w<CR>}, {@code unmap x}, {@code mapclear}, or {@code map}
     * with nothing more, which reports how many there are). A bang ({@code map!}, {@code noremap!}) is insert mode and
     * the command line, as in Vim.
     * Returns a problem to report, or null.
     */
    static @Nullable String runMap(
            VimEngine engine, VimHost host, String name, boolean bang, String args, String source) {
        MapCommand c = mapCommand(name);
        if (c == null) {
            return "not a map command";
        }
        Set<VimMappings.MapMode> modes = bang && c.modes() == NVO ? IC : c.modes();
        VimMappings maps = engine.mappings();
        String rest = args.strip();
        // <silent>, <buffer>, <nowait>, <unique>: accepted and dropped. <expr>: the right-hand side is an expression.
        boolean expr = false;
        while (rest.startsWith("<")) {
            int close = rest.indexOf('>');
            String special = close < 0 ? "" : rest.substring(0, close + 1).toLowerCase(Locale.ROOT);
            if (special.equals("<expr>")) {
                expr = true;
                rest = rest.substring(close + 1).stripLeading();
                continue;
            }
            if (!Set.of("<silent>", "<buffer>", "<nowait>", "<unique>", "<special>", "<script>")
                    .contains(special)) {
                break;
            }
            rest = rest.substring(close + 1).stripLeading();
        }
        switch (c.kind()) {
            case CLEAR -> {
                maps.clear(modes);
                return null;
            }
            case UNMAP -> {
                if (rest.isEmpty()) {
                    return "unmap needs a key";
                }
                maps.unmap(modes, rest);
                return null;
            }
            case MAP -> {
                int space = firstBlank(rest);
                if (rest.isEmpty()) {
                    int count = 0;
                    for (VimMappings.MapMode m : modes) {
                        count += maps.all(m).size();
                    }
                    host.message("info.mappingCount", false, count);
                    return null;
                }
                if (space < 0) {
                    VimMappings.Mapping found = null;
                    for (VimMappings.MapMode m : modes) {
                        VimMappings.Mapping x = maps.get(m, maps.keys(rest));
                        if (x != null) {
                            found = x;
                        }
                    }
                    if (found == null) {
                        host.message("info.noMapping", false, rest);
                    } else {
                        host.message("info.mapping", false, rest, VimKeys.render(found.rhs()));
                    }
                    return null;
                }
                String lhs = rest.substring(0, space);
                String rhs = rest.substring(space).strip();
                if (rhs.equalsIgnoreCase("<Nop>")) {
                    rhs = "";
                }
                maps.map(modes, lhs, rhs, c.noremap(), source, expr);
                return null;
            }
        }
        return null;
    }

    private static int firstBlank(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == ' ' || s.charAt(i) == '\t') {
                return i;
            }
        }
        return -1;
    }

    /**
     * {@code let mapleader = " "} (also {@code "\<Space>"}, {@code ','}): the leader. {@code let g:name = expr} (or
     * {@code let name}) sets a variable an {@code <expr>} mapping can read. Returns a problem, or null.
     */
    static @Nullable String runLet(VimEngine engine, VimHost host, String args) {
        args = withoutComment(args);
        int eq = args.indexOf('=');
        if (eq < 0) {
            return "let without a value";
        }
        String name = args.substring(0, eq).strip();
        String value = args.substring(eq + 1).strip();
        if (!name.equals("mapleader") && !name.equals("g:mapleader")) {
            if (name.equals("maplocalleader") || name.equals("g:maplocalleader")) {
                return null;
            }
            String var = name.startsWith("g:") ? name : "g:" + name;
            if (!var.matches("g:[A-Za-z_][A-Za-z0-9_#]*")) {
                return "only g: variables are set";
            }
            try {
                engine.setVariable(var, VimExpr.evaluate(value, engine.exprEnv(host), new java.util.ArrayList<>()));
                return null;
            } catch (VimExpr.ExprException e) {
                return e.getMessage();
            }
        }
        String key = vimString(value);
        if (key == null) {
            return "mapleader must be a string";
        }
        engine.mappings().setLeader(key);
        return null;
    }

    /**
     * {@code args} without a trailing {@code " comment}: a {@code "} where a value could start opens a string
     * ({@code = "\\<Space>"}), and anywhere else, outside a string, starts the comment ({@code set ic " why}).
     */
    static String withoutComment(String args) {
        char quote = 0;
        for (int i = 0; i < args.length(); i++) {
            char c = args.charAt(i);
            if (quote != 0) {
                if (c == '\\' && quote == '"') {
                    i++;
                } else if (c == quote) {
                    quote = 0;
                }
                continue;
            }
            if (c == '\'') {
                quote = c;
            } else if (c == '"') {
                String before = args.substring(0, i).stripTrailing();
                char last = before.isEmpty() ? '=' : before.charAt(before.length() - 1);
                if ("=.(,?:+-*/%!&|<>[".indexOf(last) >= 0) {
                    quote = c; // a string starts here
                } else {
                    return before; // the comment
                }
            }
        }
        return args;
    }

    /** A Vimscript string literal as key notation: {@code "\<Space>"} → {@code <Space>}, {@code '\'} → {@code \}. */
    static @Nullable String vimString(String literal) {
        if (literal.length() < 2) {
            return null;
        }
        char q = literal.charAt(0);
        if ((q != '"' && q != '\'') || literal.charAt(literal.length() - 1) != q) {
            return null;
        }
        String body = literal.substring(1, literal.length() - 1);
        if (q == '\'') {
            return body.replace("''", "'").equals("<") ? "<lt>" : body.replace("''", "'");
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < body.length(); i++) {
            char c = body.charAt(i);
            if (c == '\\' && i + 1 < body.length()) {
                char n = body.charAt(++i);
                if (n == '<') {
                    out.append('<'); // "\<Space>" is the key: keep it as notation
                } else {
                    out.append(n == '\\' ? "<Bslash>" : String.valueOf(n));
                }
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    /**
     * Reads a vimrc's lines in order. Returns the lines it could not use, as {@code "line: text"}, for the user to see
     * once; display and plugin lines are passed over without a word. {@code depth} counts nested {@code source}s.
     */
    public static List<String> load(VimEngine engine, VimHost host, String text, String source, int depth) {
        List<String> skipped = new ArrayList<>();
        // if/elseif/else: {read now, a branch was taken, the block around it is read}
        Deque<boolean[]> blocks = new ArrayDeque<>();
        String[] lines = text.split("\r?\n", -1);
        String endMarker = null; // lua << EOF … EOF
        boolean inFunction = false;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].strip();
            while (i + 1 < lines.length && lines[i + 1].stripLeading().startsWith("\\")) {
                line += lines[++i].stripLeading().substring(1); // a continuation line
            }
            if (endMarker != null) {
                if (line.equals(endMarker)) {
                    endMarker = null;
                }
                continue;
            }
            if (inFunction) {
                if (line.matches("(?i)endf(u(n(c(t(i(o(n)?)?)?)?)?)?)?\\b.*") || line.equalsIgnoreCase("endf")) {
                    inFunction = false; // endfunction, not endfor
                }
                continue;
            }
            if (line.isEmpty() || line.startsWith("\"") || line.startsWith("#")) {
                continue;
            }
            String word = firstWord(line);
            String lower = word.toLowerCase(Locale.ROOT);
            boolean reading = blocks.isEmpty() || blocks.peek()[0];
            if (lower.equals("if")) {
                boolean on = reading && condition(line.substring(word.length()));
                blocks.push(new boolean[] {on, on, reading});
                continue;
            }
            if (lower.startsWith("elsei")) {
                boolean[] b = blocks.peek();
                if (b != null) {
                    b[0] = b[2] && !b[1] && condition(line.substring(word.length())); // only if no branch was taken
                    b[1] |= b[0];
                }
                continue;
            }
            if (lower.equals("else") || lower.equals("el")) {
                boolean[] b = blocks.peek();
                if (b != null) {
                    b[0] = b[2] && !b[1];
                    b[1] = true;
                }
                continue;
            }
            if (lower.startsWith("endi") || lower.equals("en")) {
                if (!blocks.isEmpty()) {
                    blocks.pop();
                }
                continue;
            }
            if (line.matches("(?i)(lua|py|python3?|perl|ruby)\\s*<<\\s*\\S+.*")) {
                // A heredoc is skipped whole, read or not: its lines (a Lua if … end) are not Vim's.
                endMarker = line.substring(line.indexOf("<<") + 2).strip();
                if (endMarker.startsWith("trim ")) {
                    endMarker = endMarker.substring(5).strip();
                }
                continue;
            }
            if (!reading) {
                continue;
            }
            if (lower.startsWith("fu")) {
                inFunction = true;
                skipped.add((i + 1) + ": " + line);
                continue;
            }
            String problem;
            try {
                problem = runLine(engine, host, line, source, depth);
            } catch (RuntimeException e) {
                problem = String.valueOf(e.getMessage()); // one bad line is skipped, the rest of the vimrc still read
            }
            if (problem != null) {
                skipped.add((i + 1) + ": " + line);
            }
        }
        if (depth == 0 && engine.options().easymotion) {
            engine.setEasymotion(true); // now that the leader the vimrc sets is known
        }
        return skipped;
    }

    /** One vimrc line; a problem to report, or null. */
    private static @Nullable String runLine(VimEngine engine, VimHost host, String line, String source, int depth) {
        String text = line.startsWith(":") ? line.substring(1).stripLeading() : line;
        String word = firstWord(text);
        boolean bang = text.length() > word.length() && text.charAt(word.length()) == '!';
        String args = text.substring(Math.min(text.length(), word.length() + (bang ? 1 : 0)));
        String lower = word.toLowerCase(Locale.ROOT);
        if (isMapCommand(lower)) {
            return runMap(engine, host, lower, bang, args, source);
        }
        switch (lower) {
            case "let" -> {
                return runLet(engine, host, args);
            }
            case "set", "se" -> {
                return engine.quietly(host, () -> ExCommands.execute(engine, host, text));
            }
            case "source", "so" -> {
                String path = args.strip();
                if (depth >= MAX_DEPTH) {
                    return "sources nested too deep";
                }
                String content = host.readFile(path);
                if (content == null) {
                    return "cannot read " + path;
                }
                List<String> inner = load(engine, host, content, path, depth + 1);
                return inner.isEmpty() ? null : path + " " + inner.getFirst();
            }
            default -> {
                if (lower.equals("plug") || lower.equals("plugin")) {
                    pluginOption(engine, text); // as IdeaVim: Plug 'justinmk/vim-sneak' turns its emulation on
                    return null;
                }
                if (QUIET.contains(lower) || lower.startsWith("plug") || lower.startsWith("call")) {
                    return null;
                }
                return "not read by Vim mode";
            }
        }
    }

    /** A plugin line naming one Vim mode builds in turns it on: vim-sneak, vim-easymotion, vim-surround. */
    static void pluginOption(VimEngine engine, String line) {
        String l = line.toLowerCase(Locale.ROOT);
        if (l.contains("vim-sneak")) {
            engine.options().sneak = true;
        } else if (l.contains("vim-easymotion")) {
            engine.options().easymotion = true; // its mappings once the whole vimrc is read: with its leader
        } else if (l.contains("vim-surround")) {
            engine.options().surround = true;
        }
    }

    private static String firstWord(String line) {
        int i = 0;
        while (i < line.length() && (Character.isLetterOrDigit(line.charAt(i)) || line.charAt(i) == ':')) {
            i++;
        }
        return line.substring(0, i);
    }

    /** An {@code if}: true for {@code has('editora')} (and IdeaVim's {@code has('ide')}), false otherwise. */
    static boolean condition(String expr) {
        String e = expr.replace(" ", "").toLowerCase(Locale.ROOT);
        boolean negated = e.startsWith("!");
        boolean editora = e.contains("has('editora')")
                || e.contains("has(\"editora\")")
                || e.contains("has('ide')")
                || e.contains("has(\"ide\")")
                || e.equals("1");
        return negated != editora;
    }
}
