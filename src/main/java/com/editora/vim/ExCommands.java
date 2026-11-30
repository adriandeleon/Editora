package com.editora.vim;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * The {@code :} command line: a range ({@code %}, {@code .,$}, {@code 'a,'b}, {@code '<,'>}, {@code /pat/},
 * numbers and offsets), then a command. The editing commands ({@code :s}, {@code :g}, {@code :d}, {@code :m},
 * {@code :t}, {@code :sort}, {@code :normal}, …) are done here; file and window commands run Editora's commands.
 */
final class ExCommands {

    private ExCommands() {}

    /** A command's full name and the shortest abbreviation Vim accepts. */
    private record Name(String full, int min) {}

    private static final List<Name> NAMES = List.of(
            new Name("write", 1),
            new Name("wall", 2),
            new Name("wq", 2),
            new Name("wqall", 3),
            new Name("quit", 1),
            new Name("qall", 2),
            new Name("quitall", 5),
            new Name("xit", 1),
            new Name("xall", 2),
            new Name("exit", 3),
            new Name("update", 2),
            new Name("edit", 1),
            new Name("enew", 3),
            new Name("split", 2),
            new Name("vsplit", 2),
            new Name("new", 3),
            new Name("vnew", 3),
            new Name("substitute", 1),
            new Name("global", 1),
            new Name("vglobal", 1),
            new Name("delete", 1),
            new Name("yank", 1),
            new Name("move", 1),
            new Name("copy", 2),
            new Name("t", 1),
            new Name("join", 1),
            new Name("nohlsearch", 3),
            new Name("set", 2),
            new Name("sort", 3),
            new Name("normal", 4),
            new Name("bnext", 2),
            new Name("bprevious", 2),
            new Name("bNext", 2),
            new Name("tabnext", 4),
            new Name("tabprevious", 4),
            new Name("tabNext", 4),
            new Name("tabnew", 6),
            new Name("tabclose", 4),
            new Name("bdelete", 2),
            new Name("close", 3),
            new Name("undo", 1),
            new Name("redo", 3),
            new Name("cmd", 3),
            new Name("put", 2),
            new Name("mark", 2),
            new Name("k", 1),
            new Name("only", 2),
            new Name("retab", 3),
            new Name("help", 1),
            new Name("registers", 3),
            new Name("display", 2),
            new Name("marks", 5));

    /**
     * Runs one command line; whatever goes wrong in it (a range past the end, a count too big) is said, never thrown
     * out of the key that ran it.
     */
    static void execute(VimEngine engine, VimHost host, String line) {
        try {
            run(engine, host, line);
        } catch (RuntimeException e) {
            engine.say(host, "error.commandFailed", true, line.strip());
        }
    }

    /** Runs one command line (without its {@code :}). */
    private static void run(VimEngine engine, VimHost host, String line) {
        String text = line.strip();
        while (text.startsWith(":")) {
            text = text.substring(1).stripLeading();
        }
        if (text.isEmpty() || text.startsWith("\"")) {
            return;
        }
        if (text.matches("[a-zA-Z]+(\\.[a-zA-Z0-9]+)+") && host.run(text)) {
            return; // an Editora command id: edit.toggleComment (and <Cmd>edit.format<CR> in a mapping)
        }
        Parser p = new Parser(engine, host, text);
        int @Nullable [] range;
        try {
            range = p.range();
        } catch (IllegalArgumentException e) {
            engine.say(host, "error.invalidRange", true);
            return;
        }
        p.skipBlanks();
        String name = p.name();
        boolean bang = p.peek() == '!';
        if (bang && !name.isEmpty()) {
            p.at++;
        }
        String args = p.rest();
        VimBuffer b = host.buffer();
        int current = b.lineOf(host.caret());
        boolean hasRange = range != null;
        int first = range != null ? range[0] : current;
        int last = range != null ? range[1] : current;
        if (hasRange && (first < 0 || last >= b.lineCount() || first > last)) {
            if (first > last && first < b.lineCount() && last >= 0) {
                int t = first;
                first = last;
                last = t; // Vim asks "Backwards range given, OK to swap"; swapping is the answer people give
            } else {
                engine.say(host, "error.invalidRange", true);
                return;
            }
        }
        if (name.isEmpty()) {
            if (hasRange) {
                gotoLine(engine, host, last);
            } else if (!args.isEmpty()) {
                engine.say(host, "error.notEditorCommand", true, text);
            }
            return;
        }
        if (VimConfig.isMapCommand(name)) {
            String problem = VimConfig.runMap(engine, host, name, bang, args, ":");
            if (problem != null) {
                engine.say(host, "error.badArgument", true, problem);
            }
            return;
        }
        if (name.equals("let")) {
            String problem = VimConfig.runLet(engine, host, args);
            if (problem != null) {
                engine.say(host, "error.badArgument", true, problem);
            }
            return;
        }
        if (name.equals("so") || name.equals("source")) {
            String path = args.isEmpty() || args.equals("%") ? "%" : args;
            String content = host.readFile(path);
            if (content == null) {
                engine.say(host, "error.cannotOpen", true, path);
                return;
            }
            List<String> skipped = VimConfig.load(engine, host, content, path, 0);
            engine.say(host, "info.sourced", false, path, skipped.size());
            return;
        }
        if (name.equals("&") || name.equals("&&")) {
            substitute(engine, host, first, last, name.equals("&&") ? "&" + args : args, true);
            return;
        }
        if (name.equals(">") || name.equals("<")) {
            int levels = 1;
            while (args.startsWith(name)) {
                levels++;
                args = args.substring(1).stripLeading();
            }
            int lv = name.equals(">") ? levels : -levels;
            int f = first;
            int l = last;
            engine.change(host, () -> {
                StringBuilder out = new StringBuilder();
                for (int i = f; i <= l; i++) {
                    if (i > f) {
                        out.append('\n');
                    }
                    out.append(VimEdits.shift(b.line(i), lv, host.indentUnit(), host.tabWidth()));
                }
                b.replace(b.lineStart(f), b.lineEnd(l), out.toString());
                engine.caretTo(host, Motions.firstNonBlank(b, l));
            });
            return;
        }
        String full = resolve(name);
        if (full == null) {
            if (text.indexOf('.') > 0 && !text.contains(" ") && host.run(text)) {
                return; // :edit.toggleComment — an Editora command id
            }
            engine.say(host, "error.notEditorCommand", true, text);
            return;
        }
        boolean wholeDefault = !hasRange;
        switch (full) {
            case "write", "update" -> {
                if (!args.isEmpty()) {
                    engine.say(host, "error.notSupported", true, ":w " + args);
                    return;
                }
                host.run("file.save");
            }
            case "wall" -> host.run("file.saveAll");
            case "wq", "xit", "exit" -> {
                if (host.run("file.save")) {
                    host.run("buffer.close");
                }
            }
            case "wqall", "xall" -> {
                host.run("file.saveAll");
                host.run("app.quit");
            }
            case "quit", "close", "bdelete", "tabclose" -> host.run("buffer.close");
            case "qall", "quitall" -> host.run("app.quit");
            case "only" -> host.run("buffer.closeOthers");
            case "edit" -> {
                if (args.isEmpty()) {
                    if (bang) {
                        host.run("file.revert");
                    }
                    return;
                }
                if (!host.open(args)) {
                    engine.say(host, "error.cannotOpen", true, args);
                }
            }
            case "enew", "tabnew" -> host.run("file.new");
            case "split", "new" -> {
                host.run("view.splitHorizontal");
                if (full.equals("new")) {
                    host.run("file.new");
                }
            }
            case "vsplit", "vnew" -> {
                host.run("view.splitVertical");
                if (full.equals("vnew")) {
                    host.run("file.new");
                }
            }
            case "bnext", "tabnext" -> host.run("buffer.next");
            case "bprevious", "bNext", "tabprevious", "tabNext" -> host.run("buffer.previous");
            case "undo" -> host.run("edit.undo");
            case "redo" -> host.run("edit.redo");
            case "nohlsearch" -> engine.noHighlight(host);
            case "set" -> set(engine, host, args);
            case "substitute" -> substitute(engine, host, first, last, args, false);
            case "global", "vglobal" ->
                global(
                        engine,
                        host,
                        wholeDefault ? 0 : first,
                        wholeDefault ? b.lineCount() - 1 : last,
                        args,
                        full.equals("vglobal") || bang);
            case "delete", "yank" -> {
                char reg = '"';
                String a = args;
                if (!a.isEmpty() && !Character.isDigit(a.charAt(0)) && VimRegisters.writable(a.charAt(0))) {
                    reg = a.charAt(0);
                    a = a.substring(1).strip();
                }
                int f = first;
                int l = last;
                if (!a.isEmpty() && a.chars().allMatch(Character::isDigit)) {
                    f = last; // :d 3 deletes 3 lines from the range's last line
                    l = Math.min(b.lineCount() - 1, last + count(a) - 1);
                }
                lines(engine, host, f, l, reg, full.equals("delete"));
            }
            case "move", "copy", "t" -> {
                int @Nullable [] to;
                try {
                    to = new Parser(engine, host, args.isEmpty() ? "." : args).range();
                } catch (IllegalArgumentException e) {
                    to = null;
                }
                if (to == null) {
                    engine.say(host, "error.invalidRange", true);
                    return;
                }
                moveOrCopy(engine, host, first, last, to[1], full.equals("move"));
            }
            case "join" -> {
                int l = hasRange && last > first ? last : Math.min(first + 1, b.lineCount() - 1);
                if (!args.isEmpty() && args.chars().allMatch(Character::isDigit)) {
                    l = Math.min(b.lineCount() - 1, last + count(args) - 1);
                }
                int f = first;
                int end = l;
                engine.change(host, () -> {
                    String joined = b.line(f);
                    int col = 0;
                    for (int i = f + 1; i <= end; i++) {
                        String[] r = VimEdits.join(joined, b.line(i), !bang);
                        joined = r[0];
                        col = Integer.parseInt(r[1]);
                    }
                    b.replace(b.lineStart(f), b.lineEnd(end), joined);
                    engine.caretTo(host, Motions.firstNonBlank(b, f));
                });
            }
            case "sort" ->
                sort(engine, host, wholeDefault ? 0 : first, wholeDefault ? b.lineCount() - 1 : last, args, bang);
            case "normal" -> {
                List<String> keys = new ArrayList<>();
                args.codePoints().forEach(cp -> keys.add(new String(Character.toChars(cp))));
                int f = first;
                int l = last;
                engine.change(host, () -> {
                    if (!hasRange) {
                        engine.normal(host, keys);
                        return;
                    }
                    int lines = b.lineCount();
                    // Line by line number, as Vim's: a line the keys delete is not visited again.
                    for (int i = f; i <= l && i < b.lineCount(); i++) {
                        host.setCaret(b.lineStart(i));
                        engine.normal(host, keys);
                    }
                    if (lines != b.lineCount()) {
                        engine.caretTo(host, host.caret());
                    }
                });
            }
            case "put" -> {
                char reg = args.isEmpty() ? '"' : args.charAt(0);
                VimRegisters.Entry entry = engine.registers().get(reg);
                if (entry == null) {
                    engine.say(host, "error.registerEmpty", true, reg);
                    return;
                }
                String t = entry.text().endsWith("\n") ? entry.text() : entry.text() + "\n";
                int l = last;
                boolean above = bang;
                engine.change(host, () -> {
                    if (!above && l == b.lineCount() - 1) {
                        b.replace(b.length(), b.length(), "\n" + t.substring(0, t.length() - 1));
                    } else {
                        int at = above ? b.lineStart(l) : b.lineStart(l + 1);
                        b.replace(at, at, t);
                    }
                    engine.caretTo(host, Motions.firstNonBlank(b, Math.min(above ? l : l + 1, b.lineCount() - 1)));
                });
            }
            case "mark", "k" -> {
                if (args.length() == 1 && Character.isLetter(args.charAt(0))) {
                    engine.markLine(host, args.charAt(0), last);
                } else {
                    engine.say(host, "error.badArgument", true, args);
                }
            }
            case "cmd" -> {
                if (args.isEmpty() || !host.run(args.strip())) {
                    engine.say(host, "error.noSuchCommand", true, args);
                }
            }
            case "retab" -> host.run(host.indentUnit().equals("\t") ? "edit.tabify" : "edit.untabify");
            case "help" -> host.run("help.documentation");
            case "registers", "display" -> {
                List<java.util.Map.Entry<Character, VimRegisters.Entry>> regs =
                        engine.registers().list();
                if (regs.isEmpty()) {
                    engine.say(host, "info.noRegisters", false);
                    return;
                }
                List<String[]> rows = new ArrayList<>();
                for (var e : regs) {
                    rows.add(new String[] {
                        "\"" + e.getKey(), preview(e.getValue().text())
                    });
                }
                host.pick(
                        "pick.registers",
                        rows,
                        i -> engine.normal(
                                host, List.of("\"", String.valueOf(regs.get(i).getKey()), "p")));
            }
            case "marks" -> {
                List<Character> names = engine.markNames();
                if (names.isEmpty()) {
                    engine.say(host, "info.noMarks", false);
                    return;
                }
                List<String[]> rows = new ArrayList<>();
                List<Character> shown = new ArrayList<>();
                for (char c : names) {
                    int[] pos = engine.mark(host, c);
                    if (pos != null) {
                        int l = Math.min(pos[0], b.lineCount() - 1);
                        rows.add(new String[] {
                            String.valueOf(c),
                            (l + 1) + ":" + (pos[1] + 1) + "  "
                                    + preview(b.line(l).strip())
                        });
                        shown.add(c);
                    }
                }
                host.pick("pick.marks", rows, i -> engine.normal(host, List.of("`", String.valueOf(shown.get(i)))));
            }
            default -> engine.say(host, "error.notEditorCommand", true, text);
        }
    }

    private static void gotoLine(VimEngine engine, VimHost host, int line) {
        VimBuffer b = host.buffer();
        host.recordJump(host.caret());
        engine.markJump(host);
        engine.caretTo(host, Motions.firstNonBlank(b, Math.clamp(line, 0, b.lineCount() - 1)));
    }

    /** One line of a register or a mark's line, short: line breaks shown, at most 80 characters. */
    static String preview(String text) {
        String one = text.replace("\n", "⏎").replace("\t", "→");
        return one.length() > 80 ? one.substring(0, 79) + "…" : one;
    }

    /** The full name {@code typed} abbreviates, or null. */
    static @Nullable String resolve(String typed) {
        for (Name n : NAMES) {
            if (n.full().equals(typed)) {
                return n.full();
            }
        }
        for (Name n : NAMES) {
            if (typed.length() >= n.min() && n.full().startsWith(typed)) {
                return n.full();
            }
        }
        return null;
    }

    /** Completes a command name for Tab: the first full name the text starts, or null. */
    static @Nullable String complete(String text) {
        if (text.isEmpty() || text.contains(" ") || !text.chars().allMatch(Character::isLetter)) {
            return null;
        }
        return NAMES.stream()
                .map(Name::full)
                .filter(n -> n.startsWith(text) && !n.equals(text))
                .min(Comparator.comparingInt(String::length).thenComparing(Comparator.naturalOrder()))
                .orElse(null);
    }

    // --- :s ----------------------------------------------------------------------------------------------------

    private static void substitute(VimEngine engine, VimHost host, int first, int last, String args, boolean repeat) {
        String pattern;
        String replacement;
        String flags;
        String rest;
        if (repeat || args.isEmpty() || Character.isLetterOrDigit(args.charAt(0)) || args.charAt(0) == '&') {
            // :s, :&, :&& — the last pattern and replacement, with these flags.
            pattern = engine.lastSubstitutePattern();
            replacement = engine.lastSubstituteReplacement();
            if (pattern == null || replacement == null) {
                engine.say(host, "error.noPreviousSubstitute", true);
                return;
            }
            String f = args.strip();
            flags = f.startsWith("&") ? engine.lastSubstituteFlags() + f.substring(1) : f;
            rest = "";
        } else {
            char delim = args.charAt(0);
            List<String> parts = split(args.substring(1), delim);
            pattern = parts.get(0);
            replacement = parts.size() > 1 ? parts.get(1) : "";
            String tail = parts.size() > 2 ? parts.get(2).strip() : "";
            int i = 0;
            while (i < tail.length() && "&cegiInp#lr".indexOf(tail.charAt(i)) >= 0) {
                i++;
            }
            flags = tail.substring(0, i);
            if (flags.startsWith("&")) {
                flags = engine.lastSubstituteFlags() + flags.substring(1);
            }
            rest = tail.substring(i).strip();
            if (pattern.isEmpty()) {
                pattern = engine.lastSearch();
                if (pattern == null) {
                    engine.say(host, "error.noPreviousPattern", true);
                    return;
                }
            }
            replacement = VimPattern.withPrevious(replacement, engine.lastSubstituteReplacement());
        }
        VimBuffer b = host.buffer();
        if (!rest.isEmpty() && rest.chars().allMatch(Character::isDigit)) {
            first = last;
            last = Math.min(b.lineCount() - 1, last + count(rest) - 1);
        }
        boolean confirm = flags.indexOf('c') >= 0 && flags.indexOf('n') < 0;
        if (confirm && engine.globalDepth > 0) {
            engine.say(host, "error.notSupported", true, ":g with :s///c");
            return;
        }
        engine.substituteMemory(pattern, replacement, flags);
        boolean ignore = flags.indexOf('i') >= 0 || (flags.indexOf('I') < 0 && engine.options().ignoreCase);
        Pattern p = VimPattern.compile(
                pattern, ignore, flags.indexOf('i') < 0 && flags.indexOf('I') < 0 && engine.options().smartCase, false);
        if (p == null) {
            engine.say(host, "error.badPattern", true, pattern);
            return;
        }
        boolean global = flags.indexOf('g') >= 0;
        boolean countOnly = flags.indexOf('n') >= 0;
        String vimReplacement = replacement;
        if (confirm) {
            if (engine.options().hlsearch) {
                host.highlight(p);
            }
            SubstituteConfirm session =
                    new SubstituteConfirm(engine, p, vimReplacement, replacement, global, first, last);
            if (!engine.startConfirm(host, session) && flags.indexOf('e') < 0) {
                engine.say(host, "error.patternNotFound", true, pattern);
            }
            return;
        }
        StringBuilder out = new StringBuilder();
        int substitutions = 0;
        int changedLines = 0;
        int lastChangedRow = 0; // the changed line's row in the new text, counted from the range's first line
        int rows = 0;
        for (int l = first; l <= last; l++) {
            String line = b.line(l);
            Matcher m = p.matcher(line);
            int here = 0;
            StringBuilder replaced = new StringBuilder();
            while (m.find()) {
                here++;
                m.appendReplacement(replaced, Matcher.quoteReplacement(VimPattern.expand(vimReplacement, m)));
                if (!global) {
                    break;
                }
            }
            if (l > first) {
                out.append('\n');
                rows++;
            }
            if (here > 0) {
                m.appendTail(replaced);
                out.append(replaced);
                rows += (int) replaced.chars().filter(ch -> ch == '\n').count();
                lastChangedRow = rows; // the caret goes to the last line the substitution left
                substitutions += here;
                changedLines++;
            } else {
                out.append(line);
            }
        }
        if (substitutions == 0) {
            if (flags.indexOf('e') < 0) {
                engine.say(host, "error.patternNotFound", true, pattern);
            }
            return;
        }
        if (engine.options().hlsearch) {
            host.highlight(p);
        }
        if (countOnly) {
            engine.say(host, "info.matches", false, substitutions, changedLines);
            return;
        }
        int f = first;
        int l = last;
        int lastLine = first + lastChangedRow;
        engine.change(host, () -> {
            b.replace(b.lineStart(f), b.lineEnd(l), out.toString());
            engine.caretTo(host, Motions.firstNonBlank(b, Math.min(lastLine, b.lineCount() - 1)));
        });
        if (changedLines > 1 || substitutions > 2) {
            engine.say(host, "info.substitutions", false, substitutions, changedLines);
        }
    }

    /** A count or line number as typed: digits, clamped so that no sum with it overflows. */
    static int count(String digits) {
        String d = digits.strip();
        if (d.length() > 9) {
            return 100_000_000;
        }
        return Math.min(Integer.parseInt(d), 100_000_000);
    }

    /** Splits {@code s/a/b/g}'s {@code a/b/g} at unescaped {@code delim}s; {@code \/} becomes {@code /}. */
    static List<String> split(String text, char delim) {
        List<String> parts = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\\' && i + 1 < text.length()) {
                char n = text.charAt(i + 1);
                if (n == delim) {
                    cur.append(delim == '/' || !"\\.*$^~[]".contains(String.valueOf(n)) ? String.valueOf(n) : "\\" + n);
                } else {
                    cur.append(c).append(n);
                }
                i++;
            } else if (c == delim && parts.size() < 2) {
                parts.add(cur.toString());
                cur.setLength(0);
            } else {
                cur.append(c);
            }
        }
        parts.add(cur.toString());
        return parts;
    }

    // --- :g ----------------------------------------------------------------------------------------------------

    private static void global(VimEngine engine, VimHost host, int first, int last, String args, boolean invert) {
        if (args.isEmpty()) {
            engine.say(host, "error.badArgument", true, args);
            return;
        }
        char delim = args.charAt(0);
        List<String> parts = split(args.substring(1), delim);
        String pattern = parts.get(0).isEmpty() ? engine.lastSearch() : parts.get(0);
        if (pattern == null) {
            engine.say(host, "error.noPreviousPattern", true);
            return;
        }
        String command = parts.size() > 1
                ? String.join(String.valueOf(delim), parts.subList(1, parts.size()))
                        .strip()
                : "";
        Pattern p = VimPattern.compile(pattern, engine.options().ignoreCase, engine.options().smartCase, false);
        if (p == null) {
            engine.say(host, "error.badPattern", true, pattern);
            return;
        }
        VimBuffer b = host.buffer();
        List<Integer> marked = new ArrayList<>();
        for (int l = first; l <= last; l++) {
            if (p.matcher(b.line(l)).find() != invert) {
                marked.add(l);
            }
        }
        engine.searched(pattern);
        if (marked.isEmpty()) {
            engine.say(host, "error.patternNotFound", true, pattern);
            return;
        }
        String cmd = command.isEmpty() ? "p" : command;
        if (cmd.equals("p") || cmd.equals("print") || cmd.equals("#") || cmd.equals("nu")) {
            engine.say(host, "info.matches", false, marked.size(), marked.size());
            return;
        }
        engine.globalDepth++;
        try {
            globalAt(engine, host, b, marked, cmd);
        } finally {
            engine.globalDepth--;
        }
    }

    private static void globalAt(VimEngine engine, VimHost host, VimBuffer b, List<Integer> marked, String cmd) {
        engine.change(host, () -> {
            // Vim's way: every matching line is marked first, the marks follow the command's edits (a line it
            // deletes or moves below loses or keeps its mark), and the command runs at each mark still there.
            engine.markGlobalLines(marked);
            try {
                for (int at = engine.nextGlobalLine(); at >= 0; at = engine.nextGlobalLine()) {
                    if (at >= b.lineCount()) {
                        continue;
                    }
                    host.setCaret(b.lineStart(at));
                    execute(engine, host, cmd);
                }
            } finally {
                engine.clearGlobalLines();
            }
        });
    }

    // --- line commands -----------------------------------------------------------------------------------------

    private static void lines(VimEngine engine, VimHost host, int first, int last, char reg, boolean delete) {
        VimBuffer b = host.buffer();
        StringBuilder text = new StringBuilder();
        for (int l = first; l <= last; l++) {
            text.append(b.line(l)).append('\n');
        }
        if (!delete) {
            engine.registers().yank(reg, text.toString(), VimRange.Kind.LINE);
            return;
        }
        engine.registers().delete(reg, text.toString(), VimRange.Kind.LINE);
        engine.change(host, () -> {
            int start;
            int end;
            if (last < b.lineCount() - 1) {
                start = b.lineStart(first);
                end = b.lineStart(last + 1);
            } else if (first > 0) {
                start = b.lineEnd(first - 1);
                end = b.length();
            } else {
                start = 0;
                end = b.length();
            }
            b.replace(start, end, "");
            engine.caretTo(host, Motions.firstNonBlank(b, Math.min(first, b.lineCount() - 1)));
        });
    }

    /** {@code :m} and {@code :t}: lines {@code first}–{@code last} below line {@code to} (-1: above the first). */
    private static void moveOrCopy(VimEngine engine, VimHost host, int first, int last, int to, boolean move) {
        VimBuffer b = host.buffer();
        if (move && to >= first && to < last) {
            engine.say(host, "error.moveIntoItself", true);
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (int l = first; l <= last; l++) {
            if (l > first) {
                sb.append('\n');
            }
            sb.append(b.line(l));
        }
        String block = sb.toString();
        int count = last - first + 1;
        engine.change(host, () -> {
            int target = to;
            if (move) {
                if (first == 0 && last == b.lineCount() - 1) {
                    return; // the whole buffer: nowhere else for it to go
                }
                // Delete first, then insert where the target line now is.
                int start;
                int end;
                if (last < b.lineCount() - 1) {
                    start = b.lineStart(first);
                    end = b.lineStart(last + 1);
                } else {
                    start = b.lineEnd(first - 1);
                    end = b.length();
                }
                b.replace(start, end, "");
                if (target > last) {
                    target -= count;
                }
            }
            int landed;
            if (target < 0) {
                b.replace(0, 0, block + "\n");
                landed = count - 1;
            } else if (target >= b.lineCount() - 1) {
                b.replace(b.length(), b.length(), "\n" + block);
                landed = b.lineCount() - 1;
            } else {
                int at = b.lineStart(target + 1);
                b.replace(at, at, block + "\n");
                landed = target + count;
            }
            engine.caretTo(host, Motions.firstNonBlank(b, Math.min(landed, b.lineCount() - 1)));
        });
    }

    private static final Pattern NUMBER = Pattern.compile("-?\\d+");

    private static void sort(VimEngine engine, VimHost host, int first, int last, String args, boolean reverse) {
        VimBuffer b = host.buffer();
        boolean numeric = args.contains("n");
        boolean ignoreCase = args.contains("i");
        boolean unique = args.contains("u");
        List<String> lines = new ArrayList<>();
        for (int l = first; l <= last; l++) {
            lines.add(b.line(l));
        }
        Comparator<String> order;
        if (numeric) {
            order = Comparator.comparingLong(s -> {
                Matcher m = NUMBER.matcher(s);
                return m.find() ? parseLong(m.group()) : Long.MIN_VALUE;
            });
        } else if (ignoreCase) {
            order = Comparator.comparing(s -> s.toLowerCase(Locale.ROOT));
        } else {
            order = Comparator.naturalOrder();
        }
        lines.sort(reverse ? order.reversed() : order);
        if (unique) {
            List<String> kept = new ArrayList<>();
            LinkedHashSet<String> seen = new LinkedHashSet<>();
            for (String s : lines) {
                if (seen.add(ignoreCase ? s.toLowerCase(Locale.ROOT) : s)) {
                    kept.add(s);
                }
            }
            lines = kept;
        }
        String joined = String.join("\n", lines);
        engine.change(host, () -> {
            b.replace(b.lineStart(first), b.lineEnd(last), joined);
            engine.caretTo(host, b.lineStart(first));
        });
    }

    private static long parseLong(String s) {
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return s.startsWith("-") ? Long.MIN_VALUE + 1 : Long.MAX_VALUE;
        }
    }

    // --- :set --------------------------------------------------------------------------------------------------

    private static void set(VimEngine engine, VimHost host, String args) {
        args = VimConfig.withoutComment(args);
        if (args.isBlank()) {
            return;
        }
        for (String token : args.strip().split("\\s+")) {
            setOne(engine, host, token);
        }
    }

    private static void setOne(VimEngine engine, VimHost host, String token) {
        VimOptions o = engine.options();
        String name = token;
        Boolean value = Boolean.TRUE;
        boolean query = false;
        boolean toggle = false;
        String assigned = null;
        int eq = token.indexOf('=');
        if (eq > 0) {
            name = token.substring(0, eq);
            assigned = token.substring(eq + 1);
        } else if (token.endsWith("?")) {
            name = token.substring(0, token.length() - 1);
            query = true;
        } else if (token.endsWith("!")) {
            name = token.substring(0, token.length() - 1);
            toggle = true;
        } else if (token.startsWith("inv")) {
            name = token.substring(3);
            toggle = true;
        } else if (token.startsWith("no") && !token.equals("number") && !token.equals("nu")) {
            name = token.substring(2);
            value = Boolean.FALSE;
        }
        if (name.equals("timeoutlen") || name.equals("tm")) {
            if (query || assigned == null) {
                engine.say(host, "info.optionValue", false, "timeoutlen", o.timeoutLen);
                return;
            }
            try {
                o.timeoutLen = Math.clamp(Integer.parseInt(assigned.strip()), 0, 10_000);
            } catch (NumberFormatException e) {
                engine.say(host, "error.badArgument", true, token);
            }
            return;
        }
        String canonical = switch (name) {
            case "ignorecase", "ic" -> "ignorecase";
            case "smartcase", "scs" -> "smartcase";
            case "hlsearch", "hls" -> "hlsearch";
            case "incsearch", "is" -> "incsearch";
            case "wrapscan", "ws" -> "wrapscan";
            case "clipboard", "cb" -> "clipboard";
            case "number", "nu" -> "number";
            case "wrap" -> "wrap";
            case "surround" -> "surround";
            case "sneak" -> "sneak";
            case "easymotion" -> "easymotion";
            default -> null;
        };
        if (canonical == null) {
            engine.say(host, "error.unknownOption", true, name);
            return;
        }
        if (canonical.equals("clipboard")) {
            if (query || assigned == null) {
                engine.say(
                        host,
                        "info.optionValue",
                        false,
                        "clipboard",
                        engine.registers().unnamedPlus() ? "unnamedplus" : "");
                return;
            }
            engine.registers().setUnnamedPlus(assigned.contains("unnamed"));
            return;
        }
        if (assigned != null) {
            engine.say(host, "error.badArgument", true, token);
            return;
        }
        boolean current = switch (canonical) {
            case "ignorecase" -> o.ignoreCase;
            case "smartcase" -> o.smartCase;
            case "hlsearch" -> o.hlsearch;
            case "incsearch" -> o.incsearch;
            case "wrapscan" -> o.wrapscan;
            case "surround" -> o.surround;
            case "sneak" -> o.sneak;
            case "easymotion" -> o.easymotion;
            default -> Boolean.TRUE.equals(host.option(canonical));
        };
        if (query) {
            engine.say(host, current ? "info.optionOn" : "info.optionOff", false, canonical);
            return;
        }
        boolean on = toggle ? !current : value;
        switch (canonical) {
            case "ignorecase" -> o.ignoreCase = on;
            case "smartcase" -> o.smartCase = on;
            case "hlsearch" -> {
                o.hlsearch = on;
                if (!on) {
                    host.highlight(null);
                }
            }
            case "incsearch" -> o.incsearch = on;
            case "wrapscan" -> o.wrapscan = on;
            case "surround" -> o.surround = on;
            case "sneak" -> o.sneak = on;
            case "easymotion" -> engine.setEasymotion(on);
            default -> {
                if (!host.setOption(canonical, on)) {
                    engine.say(host, "error.unknownOption", true, name);
                }
            }
        }
    }

    // --- ranges ------------------------------------------------------------------------------------------------

    /** Reads a range and a command name off a command line. */
    private static final class Parser {
        private final VimEngine engine;
        private final VimHost host;
        private final String text;
        int at;

        Parser(VimEngine engine, VimHost host, String text) {
            this.engine = engine;
            this.host = host;
            this.text = text;
        }

        char peek() {
            return at < text.length() ? text.charAt(at) : '\0';
        }

        void skipBlanks() {
            while (at < text.length() && text.charAt(at) == ' ') {
                at++;
            }
        }

        /** {@code {first, last}} zero-based, or null when there is no range; -1 is "above the first line". */
        int @Nullable [] range() {
            skipBlanks();
            if (peek() == '%') {
                at++;
                return new int[] {0, host.buffer().lineCount() - 1};
            }
            Integer first = address();
            if (first == null) {
                if (peek() == ',' || peek() == ';') {
                    first = current();
                } else {
                    return null;
                }
            }
            skipBlanks();
            if (peek() == ',' || peek() == ';') {
                if (peek() == ';') {
                    relativeTo = first; // ;: the second address counts from the first
                }
                at++;
                skipBlanks();
                Integer second = address();
                return new int[] {first, second == null ? current() : second};
            }
            return new int[] {first, first};
        }

        /** The line addresses count from: the caret's, or the first address after a {@code ;}. */
        private @Nullable Integer relativeTo;

        private int current() {
            Integer r = relativeTo;
            return r != null ? r : host.buffer().lineOf(host.caret());
        }

        /** One address with its offsets, or null when there is none here. */
        private @Nullable Integer address() {
            skipBlanks();
            VimBuffer b = host.buffer();
            Integer base = null;
            char c = peek();
            if (c == '.') {
                at++;
                base = current();
            } else if (c == '$') {
                at++;
                base = b.lineCount() - 1;
            } else if (Character.isDigit(c)) {
                int start = at;
                while (Character.isDigit(peek())) {
                    at++;
                }
                base = count(text.substring(start, at)) - 1;
            } else if (c == '\'') {
                if (at + 1 >= text.length()) {
                    throw new IllegalArgumentException();
                }
                char mark = text.charAt(at + 1);
                at += 2;
                int[] pos = engine.mark(host, mark);
                if (pos == null) {
                    throw new IllegalArgumentException();
                }
                base = pos[0];
            } else if (c == '/' || c == '?') {
                at++;
                int end = text.indexOf(c, at);
                String pattern = end < 0 ? text.substring(at) : text.substring(at, end);
                at = end < 0 ? text.length() : end + 1;
                Pattern p = VimPattern.compile(pattern, engine.options().ignoreCase, engine.options().smartCase, false);
                if (p == null) {
                    throw new IllegalArgumentException();
                }
                int line = current();
                int n = b.lineCount();
                Integer found = null;
                for (int i = 1; i <= n; i++) {
                    int l = c == '/' ? (line + i) % n : ((line - i) % n + n) % n;
                    if (p.matcher(b.line(l)).find()) {
                        found = l;
                        break;
                    }
                }
                if (found == null) {
                    throw new IllegalArgumentException();
                }
                base = found;
            }
            // Offsets: +3, -2, a bare + or -.
            while (peek() == '+' || peek() == '-') {
                boolean plus = peek() == '+';
                at++;
                int start = at;
                while (Character.isDigit(peek())) {
                    at++;
                }
                int n = start == at ? 1 : count(text.substring(start, at));
                base = (base == null ? current() : base) + (plus ? n : -n);
            }
            return base;
        }

        /** The command name: letters, or one of {@code & < > !}. */
        String name() {
            skipBlanks();
            int start = at;
            char c = peek();
            if (c == '&') {
                at++;
                if (peek() == '&') {
                    at++;
                }
                return text.substring(start, at);
            }
            if (c == '<' || c == '>') {
                at++;
                return String.valueOf(c);
            }
            while (at < text.length() && Character.isLetter(text.charAt(at))) {
                at++;
            }
            String name = text.substring(start, at);
            // :s/…/ and :g/…/ take the delimiter straight after the name; "substitute" may be shortened anywhere.
            return name;
        }

        String rest() {
            String r = text.substring(Math.min(at, text.length()));
            return r.startsWith(" ") ? r.strip() : r.stripTrailing();
        }
    }
}
