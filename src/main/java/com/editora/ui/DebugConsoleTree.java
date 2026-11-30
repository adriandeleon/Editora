package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Pattern;

import com.editora.dap.DapModels;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.model.Paragraph;
import org.fxmisc.richtext.model.StyleSpansBuilder;
import org.fxmisc.richtext.model.StyledDocument;
import org.fxmisc.richtext.model.TwoDimensional;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * The structure inside the Debug console's text: values whose fields open in place (a {@code console.log} of an
 * object, an expression typed in the console), groups of lines ({@code console.group}) that fold under their
 * label, and the source line that printed an output event, which one click opens.
 *
 * <p>The console stays one text area, so find, copy, links and the output cap work as before. A value or group line
 * starts with a triangle; its characters carry a style class naming the node ({@code dbg-node-<id>}), which is how a
 * click, or Enter on the line, finds it again wherever earlier output has moved it. Opening a value inserts its
 * fields as lines below it, indented, each one openable in turn; closing it removes them. Folding a group cuts its
 * lines out into the group (with their styles) and puts them back when it is unfolded. A group can be folded once it
 * has ended; one that was opened collapsed ({@code console.groupCollapsed}) folds by itself then, so a program paused
 * inside it still shows what it printed.
 *
 * <p>FX thread only.
 */
final class DebugConsoleTree {

    /** Reads a value's fields; {@code cb} (FX thread) gets null when they cannot be read any more. */
    interface Loader {
        void load(int variablesReference, Consumer<@Nullable List<DapModels.VariableInfo>> cb);
    }

    static final String TWISTY = "debug-console-twisty";
    static final String NAME = "debug-console-name";
    static final String GROUP = "debug-console-group";
    static final String LOCATION = "debug-console-location";
    static final String CLOSED = "▸"; // ▸
    static final String OPEN = "▾"; // ▾

    /** The most fields one value shows; the rest are counted on a line of their own. */
    static final int MAX_FIELDS = 200;

    /** Nodes remembered; the oldest are forgotten (their lines are long gone under the output cap). */
    private static final int MAX_NODES = 4096;

    private static final String NODE = "dbg-node-";
    private static final String STEP = "  ";
    private static final Pattern ARG = Pattern.compile("arg\\d+");

    private enum Kind {
        VALUE,
        GROUP,
        LOCATION
    }

    private static final class Node {
        final int id;
        final Kind kind;
        /** The column of the line's triangle. */
        final int depth;
        /** The group the line is in, or null. */
        final @Nullable Node group;

        // VALUE
        int ref;

        @Nullable
        Loader loader;
        /** Lines the value's own text takes; its fields go below the last. */
        int headerLines = 1;
        /** An output event's value: js-debug wraps its arguments in a container or two (see {@link #wrapper}). */
        boolean unwrap;

        boolean expanded;
        boolean loading;
        /** Lines inserted directly below the value (fields and notes, not the fields' own open fields). */
        int lines;

        final List<Node> fields = new ArrayList<>();
        List<String> twistyStyle = List.of();

        // GROUP
        boolean open = true;
        boolean foldAtEnd;
        /** Lines below the label that belong to the group, while it is unfolded. */
        int shown;

        @Nullable
        StyledDocument<Collection<String>, String, Collection<String>> folded;

        // LOCATION
        @Nullable
        Path file;

        int line;

        Node(int id, Kind kind, int depth, @Nullable Node group) {
            this.id = id;
            this.kind = kind;
            this.depth = depth;
            this.group = group;
        }

        String styleClass() {
            return NODE + id;
        }
    }

    private final CodeArea console;
    private final ConsoleAppender appender;
    private final Consumer<StackLocation> opener;

    /** Where a location link points. */
    record StackLocation(Path file, int line) {}

    private int nextId = 1;

    private final Map<Integer, Node> nodes = new LinkedHashMap<>(64, 0.75f, false) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Integer, Node> eldest) {
            return size() > MAX_NODES;
        }
    };

    /** The groups open now, innermost first. */
    private final Deque<Node> openGroups = new ArrayDeque<>();

    /** Whether the console's text ends at the start of a line (as far as this class has seen it). */
    private boolean atLineStart = true;

    DebugConsoleTree(CodeArea console, ConsoleAppender appender, Consumer<StackLocation> opener) {
        this.console = console;
        this.appender = appender;
        this.opener = opener;
    }

    // --- writing -------------------------------------------------------------------------------------------------

    /**
     * {@code text} as the console gets it: indented under the open groups, which count its lines. Every append to
     * the console goes through here (or through this class's own appends).
     */
    String indent(String text) {
        if (text.isEmpty()) {
            return text;
        }
        String out = text;
        if (!openGroups.isEmpty()) {
            String pad = STEP.repeat(openGroups.size());
            StringBuilder b = new StringBuilder(text.length() + pad.length() * 2);
            boolean start = atLineStart;
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                if (start && c != '\n' && c != '\r') {
                    b.append(pad);
                }
                b.append(c);
                start = c == '\n';
            }
            out = b.toString();
            count(newlines(out));
        }
        atLineStart = out.charAt(out.length() - 1) == '\n';
        return out;
    }

    /** The console's last line was emptied (a carriage return): the text after it starts a line. */
    void lineCleared() {
        atLineStart = true;
    }

    /** A value with fields: {@code text} after a closed triangle, its fields read by {@code loader} when opened. */
    void appendValue(
            String text,
            @Nullable String style,
            int variablesReference,
            Loader loader,
            boolean outputEvent,
            DapModels.@Nullable OutputDetail location) {
        startLine();
        Node n = node(Kind.VALUE, column(), currentGroup());
        n.ref = variablesReference;
        n.loader = loader;
        n.unwrap = outputEvent;
        String body = withoutNewline(text);
        n.headerLines = newlines(body) + 1;
        n.twistyStyle = with(style, TWISTY, n.styleClass());
        appendNodeLine(n, CLOSED + " ", body, with(style, n.styleClass()), location);
    }

    /** Opens a group under {@code label}; with {@code collapsed} it folds itself when it ends. */
    void startGroup(
            String label, @Nullable String style, boolean collapsed, DapModels.@Nullable OutputDetail location) {
        startLine();
        Node g = node(Kind.GROUP, column(), currentGroup());
        g.foldAtEnd = collapsed;
        g.twistyStyle = with(style, TWISTY, GROUP, g.styleClass());
        appendNodeLine(g, OPEN + " ", withoutNewline(label), with(style, GROUP, g.styleClass()), location);
        openGroups.push(g);
    }

    /** Ends the innermost open group (an end with none open is ignored). */
    void endGroup() {
        Node g = openGroups.peek();
        if (g == null) {
            return;
        }
        if (!atLineStart) {
            appender.append(indent("\n"), null); // the group's last line is the group's
        }
        openGroups.pop();
        g.open = false;
        if (g.foldAtEnd) {
            appender.flush();
            toggle(g);
        }
    }

    /** Appends a muted, clickable {@code  file:line} for {@code location} (no newline). */
    void appendLocation(DapModels.@Nullable OutputDetail location) {
        Path file = location == null ? null : location.source();
        if (location == null || file == null || location.line() <= 0) {
            return;
        }
        Node l = node(Kind.LOCATION, 0, null);
        l.file = file;
        l.line = location.line();
        Path name = file.getFileName();
        String shown = "  " + (name == null ? file : name) + ":" + l.line;
        StyleSpansBuilder<Collection<String>> b = new StyleSpansBuilder<>();
        b.add(List.of(), 2);
        b.add(List.of(LOCATION, DebugConsoleStyle.LINK, l.styleClass()), shown.length() - 2);
        appender.append(indent(shown), b.create());
    }

    /** The console was emptied: nothing it showed exists any more. */
    void reset() {
        nodes.clear();
        openGroups.clear();
        atLineStart = true;
    }

    /** The session ended: a group it left open is closed (later output is not indented under it). */
    void endSession() {
        while (!openGroups.isEmpty()) {
            openGroups.pop().open = false;
        }
    }

    private void startLine() {
        if (!atLineStart) {
            appender.append(indent("\n"), null);
        }
    }

    private int column() {
        return openGroups.size() * STEP.length();
    }

    private @Nullable Node currentGroup() {
        return openGroups.peek();
    }

    private Node node(Kind kind, int depth, @Nullable Node group) {
        Node n = new Node(nextId++, kind, depth, group);
        nodes.put(n.id, n);
        return n;
    }

    /** {@code twisty + body}, then the location and a newline; the indentation comes from {@link #indent}. */
    private void appendNodeLine(
            Node n, String twisty, String body, List<String> bodyStyle, DapModels.@Nullable OutputDetail location) {
        String text = twisty + body;
        StyleSpansBuilder<Collection<String>> b = new StyleSpansBuilder<>();
        String indented = indent(text);
        int pad = indented.length() - text.length();
        // The pad of the first line, then the triangle; later lines' pads take the body's style (one class only).
        int firstPad = Math.min(pad, n.depth);
        if (firstPad > 0) {
            b.add(List.of(), firstPad);
        }
        b.add(n.twistyStyle, 1);
        b.add(bodyStyle, indented.length() - firstPad - 1);
        appender.append(indented, b.create());
        appendLocation(location);
        appender.append(indent("\n"), null);
    }

    // --- reading back --------------------------------------------------------------------------------------------

    /** Acts on the node under character {@code index}; true when there was one. */
    boolean activate(int index) {
        if (index < 0 || index >= console.getLength()) {
            return false;
        }
        var pos = console.offsetToPosition(index, TwoDimensional.Bias.Forward);
        Paragraph<Collection<String>, String, Collection<String>> p = console.getParagraph(pos.getMajor());
        if (pos.getMinor() >= p.length()) {
            return false;
        }
        Node n = nodeIn(p.getStyleOfChar(pos.getMinor()));
        return n != null && act(n);
    }

    /** Acts on the value or group whose line {@code paragraph} is (Enter on it); true when it is one. */
    boolean activateLine(int paragraph) {
        if (paragraph < 0 || paragraph >= console.getParagraphs().size()) {
            return false;
        }
        Paragraph<Collection<String>, String, Collection<String>> p = console.getParagraph(paragraph);
        for (int i = 0; i < p.length(); i++) {
            Node n = nodeIn(p.getStyleOfChar(i));
            if (n != null && n.kind != Kind.LOCATION) {
                return act(n);
            }
        }
        return false;
    }

    private boolean act(Node n) {
        switch (n.kind) {
            case LOCATION -> {
                if (n.file != null) {
                    opener.accept(new StackLocation(n.file, n.line));
                }
            }
            case GROUP -> {
                if (!n.open) {
                    toggle(n);
                }
            }
            case VALUE -> toggle(n);
        }
        return true;
    }

    private @Nullable Node nodeIn(Collection<String> style) {
        for (String c : style) {
            if (c.startsWith(NODE)) {
                try {
                    return nodes.get(Integer.parseInt(c.substring(NODE.length())));
                } catch (NumberFormatException e) {
                    return null;
                }
            }
        }
        return null;
    }

    /** The paragraph whose triangle is {@code n}'s, or -1 (cut off by the output cap, or folded away). */
    private int paragraphOf(Node n) {
        String id = n.styleClass();
        for (int par = console.getParagraphs().size() - 1; par >= 0; par--) {
            Paragraph<Collection<String>, String, Collection<String>> p = console.getParagraph(par);
            if (p.length() > n.depth && p.getStyleOfChar(n.depth).contains(id)) {
                return par;
            }
        }
        return -1;
    }

    // --- opening and closing -------------------------------------------------------------------------------------

    private void toggle(Node n) {
        appender.flush();
        int par = paragraphOf(n);
        if (par < 0) {
            return;
        }
        if (n.kind == Kind.GROUP) {
            if (n.folded == null) {
                fold(n, par);
            } else {
                unfold(n, par);
            }
        } else if (n.expanded) {
            close(n, par);
        } else {
            open(n);
        }
    }

    private void fold(Node g, int par) {
        int start = console.getAbsolutePosition(par + 1, 0);
        int end = lineStart(par + 1 + g.shown);
        g.folded = console.subDocument(start, end);
        console.deleteText(start, end);
        grow(g.group, -g.shown);
        setTwisty(g, par, CLOSED);
    }

    private void unfold(Node g, int par) {
        var doc = g.folded;
        g.folded = null;
        if (doc != null && doc.length() > 0) {
            console.insert(console.getAbsolutePosition(par + 1, 0), doc);
        }
        grow(g.group, g.shown);
        setTwisty(g, par, OPEN);
    }

    private void open(Node n) {
        Loader loader = n.loader;
        if (n.loading || loader == null) {
            return;
        }
        n.loading = true;
        load(n, loader, n.ref, n.unwrap ? 2 : 0);
    }

    /** Loads {@code ref}'s fields, descending through up to {@code unwraps} of js-debug's single-argument wrappers. */
    private void load(Node n, Loader loader, int ref, int unwraps) {
        loader.load(ref, fields -> {
            DapModels.VariableInfo inner = unwraps > 0 && fields != null ? wrapper(fields) : null;
            if (inner != null && nodes.get(n.id) == n) {
                load(n, loader, inner.variablesReference(), unwraps - 1);
                return;
            }
            n.loading = false;
            if (nodes.get(n.id) == n && !n.expanded) {
                showFields(n, fields);
            }
        });
    }

    private void showFields(Node n, @Nullable List<DapModels.VariableInfo> fields) {
        appender.flush();
        int par = paragraphOf(n);
        if (par < 0) {
            return;
        }
        int depth = n.depth + STEP.length();
        String pad = " ".repeat(depth);
        StringBuilder text = new StringBuilder();
        StyleSpansBuilder<Collection<String>> spans = new StyleSpansBuilder<>();
        int lines = 0;
        n.fields.clear();
        if (fields == null || fields.isEmpty()) {
            String note =
                    pad + "  " + tr(fields == null ? "debugpanel.console.unavailable" : "debugpanel.console.noFields");
            text.append(note).append('\n');
            spans.add(List.of("run-command"), note.length() + 1);
            lines = 1;
        } else {
            for (int i = 0; i < fields.size() && i < MAX_FIELDS; i++) {
                DapModels.VariableInfo f = fields.get(i);
                String name = f.name() == null ? "" : f.name();
                String value = oneLine(f.value());
                boolean openable = f.variablesReference() > 0;
                Node child = null;
                if (openable) {
                    child = node(Kind.VALUE, depth, n.group);
                    child.ref = f.variablesReference();
                    child.loader = n.loader;
                    child.twistyStyle = List.of(TWISTY, child.styleClass());
                    n.fields.add(child);
                }
                List<String> rest = child == null ? List.of() : List.of(child.styleClass());
                List<String> named = child == null ? List.of(NAME) : List.of(NAME, child.styleClass());
                spans.add(List.of(), depth);
                spans.add(child == null ? List.of() : child.twistyStyle, 2);
                String label = name.isEmpty() ? "" : name + ": ";
                spans.add(named, label.length());
                spans.add(rest, value.length() + 1);
                text.append(pad)
                        .append(openable ? CLOSED + " " : "  ")
                        .append(label)
                        .append(value)
                        .append('\n');
                lines++;
            }
            if (fields.size() > MAX_FIELDS) {
                String more = pad + "  " + tr("debugpanel.console.more", fields.size() - MAX_FIELDS);
                text.append(more).append('\n');
                spans.add(List.of("run-command"), more.length() + 1);
                lines++;
            }
        }
        int at = lineStart(par + n.headerLines);
        console.insertText(at, text.toString());
        console.setStyleSpans(at, spans.create());
        n.lines = lines;
        n.expanded = true;
        grow(n.group, lines);
        setTwisty(n, par, OPEN);
    }

    private void close(Node n, int par) {
        int total = total(n);
        int start = lineStart(par + n.headerLines);
        int end = lineStart(par + n.headerLines + total);
        console.deleteText(start, end);
        forget(n);
        n.expanded = false;
        n.lines = 0;
        grow(n.group, -total);
        setTwisty(n, par, CLOSED);
    }

    /** The lines below {@code n}: its fields, and theirs where open. */
    private static int total(Node n) {
        int sum = n.lines;
        for (Node f : n.fields) {
            if (f.expanded) {
                sum += total(f);
            }
        }
        return sum;
    }

    private void forget(Node n) {
        for (Node f : n.fields) {
            forget(f);
            nodes.remove(f.id);
        }
        n.fields.clear();
    }

    /** {@code delta} more lines in {@code group} and every group around it. */
    private static void grow(@Nullable Node group, int delta) {
        for (Node g = group; g != null; g = g.group) {
            g.shown = Math.max(0, g.shown + delta);
        }
    }

    private void count(int lines) {
        if (lines > 0) {
            for (Node g : openGroups) {
                g.shown += lines;
            }
        }
    }

    /** The start of {@code paragraph}, or the console's end when it is past the last. */
    private int lineStart(int paragraph) {
        return paragraph < console.getParagraphs().size()
                ? console.getAbsolutePosition(paragraph, 0)
                : console.getLength();
    }

    private void setTwisty(Node n, int par, String twisty) {
        int at = console.getAbsolutePosition(par, n.depth);
        console.replaceText(at, at + 1, twisty);
        console.setStyle(at, at + 1, n.twistyStyle);
    }

    // --- pure helpers --------------------------------------------------------------------------------------------

    /**
     * The one field that stands for the whole of an output event's value, or null: js-debug answers a
     * {@code console.log}'s reference with a single unnamed entry, whose fields are the call's non-text arguments
     * ({@code arg0}, {@code arg1}…); with one of those, its fields are what the line shows. VS Code opens the
     * same way.
     */
    static DapModels.@Nullable VariableInfo wrapper(List<DapModels.VariableInfo> fields) {
        if (fields.size() != 1) {
            return null;
        }
        DapModels.VariableInfo only = fields.get(0);
        String name = only.name() == null ? "" : only.name().strip();
        return only.variablesReference() > 0
                        && (name.isEmpty() || ARG.matcher(name).matches())
                ? only
                : null;
    }

    static int newlines(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == '\n') {
                n++;
            }
        }
        return n;
    }

    private static String withoutNewline(String text) {
        return text.endsWith("\n") ? text.substring(0, text.length() - 1) : text;
    }

    private static String oneLine(@Nullable String value) {
        return value == null
                ? ""
                : value.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ');
    }

    private static List<String> with(@Nullable String style, String... classes) {
        List<String> out = new ArrayList<>(classes.length + 1);
        if (style != null) {
            out.add(style);
        }
        out.addAll(List.of(classes));
        return out;
    }

    /** For tests: how many groups are open. */
    int openGroupCount() {
        return openGroups.size();
    }
}
