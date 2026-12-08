package com.editora.snippet;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.editora.text.HtmlElements;
import org.jspecify.annotations.Nullable;

/**
 * Emmet abbreviations for HTML: {@code ul>li.item$*3} expands to a list of three numbered items, as in VS Code and
 * the Emmet plugins. The expansion is a snippet body (VS Code's syntax, a tab for each indent level): an empty
 * attribute or element is a tab stop, so Tab walks through what is left to fill in.
 *
 * <p>The abbreviation syntax: an element name (none: {@code div}, or the child its parent implies — {@code li} in a
 * {@code ul}, {@code td} in a {@code tr}), then {@code #id}, {@code .class}, {@code [attr=value attr2]} and {@code
 * {text}}; {@code >} goes into the element, {@code +} adds a sibling, {@code ^} climbs out, {@code *N} repeats, and
 * {@code (…)} groups. In names, values and text {@code $} numbers a repeated element ({@code $$} pads to two digits,
 * {@code $@3} starts at 3, {@code $@-} counts down). {@code !} is an HTML5 page. Pure.
 */
public final class Emmet {

    private Emmet() {}

    /** The snippet {@link #expand} makes of {@code abbreviation}, for the language {@code html}; null when none. */
    public static @Nullable Snippet snippet(String abbreviation) {
        String body = expand(abbreviation);
        return body == null ? null : new Snippet("Emmet", abbreviation, body, abbreviation, "html");
    }

    /** {@code abbreviation} expanded to a snippet body, or null when it is not one. */
    public static @Nullable String expand(String abbreviation) {
        if (abbreviation.equals("!")) {
            return HTML5;
        }
        Node root;
        try {
            root = new Parser(abbreviation).parse();
        } catch (IllegalArgumentException e) {
            return null;
        }
        Renderer r = new Renderer();
        r.children(root, 0, 1, 1, false, r.out);
        String body = r.out.toString();
        return body.isEmpty() ? null : body;
    }

    /**
     * Whether Tab should expand {@code abbreviation} by itself, in the middle of writing: it is {@code !}, or it parses,
     * every element it names is an HTML element (or a custom one, with a {@code -}, when the abbreviation uses an
     * operator), and it uses an operator or names a single known element. Prose such as {@code hello}, {@code
     * file.txt} or a hyphenated word ({@code self-contained}, a lone custom element such as {@code my-card}: release
     * review EDIT-3) is left alone; the command expands any abbreviation.
     */
    public static boolean expandsOnTab(String abbreviation) {
        if (abbreviation.equals("!")) {
            return true;
        }
        Node root;
        try {
            root = new Parser(abbreviation).parse();
        } catch (IllegalArgumentException e) {
            return false;
        }
        boolean operator = false;
        for (int i = 0; i < abbreviation.length() && !operator; i++) {
            operator = ">+^*.#[{(".indexOf(abbreviation.charAt(i)) >= 0;
        }
        if (!allKnown(root, operator)) {
            return false;
        }
        return operator
                || root.children.size() == 1 && !root.children.get(0).name.isEmpty();
    }

    /** Whether every element under {@code node} is an HTML element, or a custom one when {@code custom}. */
    private static boolean allKnown(Node node, boolean custom) {
        for (Node child : node.children) {
            if (!child.name.isEmpty() && !KNOWN.contains(child.name) && !(custom && child.name.indexOf('-') >= 0)) {
                return false;
            }
            if (!allKnown(child, custom)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Where the abbreviation that ends {@code before} (the text up to the caret) starts, or -1: the run of abbreviation
     * characters, with anything inside {@code {}} and {@code []} (spaces included) and balanced {@code ()}, stopping at
     * whitespace, a {@code <} or a {@code >} that closes a tag. Pure.
     */
    public static int abbreviationStart(String before) {
        int depthBrace = 0;
        int depthBracket = 0;
        int depthParen = 0;
        int i = before.length();
        while (i > 0) {
            char c = before.charAt(i - 1);
            if (depthBrace > 0) {
                if (c == '}') {
                    depthBrace++;
                } else if (c == '{') {
                    depthBrace--;
                }
            } else if (depthBracket > 0) {
                if (c == ']') {
                    depthBracket++;
                } else if (c == '[') {
                    depthBracket--;
                }
            } else if (c == '}') {
                depthBrace++;
            } else if (c == ']') {
                depthBracket++;
            } else if (c == ')') {
                depthParen++;
            } else if (c == '(') {
                if (depthParen == 0) {
                    break; // a ( the abbreviation does not close: what came before it is not ours
                }
                depthParen--;
            } else if (c == '<') {
                // inside a tag the caret's line began (<p>ul>li): the abbreviation starts after that tag ends
                int close = before.indexOf('>', i);
                i = close < 0 ? before.length() : close + 1;
                break;
            } else if (Character.isWhitespace(c) || !isAbbreviationChar(c)) {
                break;
            } else if (c == '>' && i >= 2 && (before.charAt(i - 2) == '"' || before.charAt(i - 2) == '\'')) {
                break; // the end of a tag (<a href="x">), not a child operator
            }
            i--;
        }
        if (depthBrace > 0 || depthBracket > 0 || depthParen > 0 || i == before.length()) {
            return -1;
        }
        // A tag whose < is before the start and whose > is in the run (<div class=x>ul): the run starts after it.
        int lt = i > 0 ? before.lastIndexOf('<', i - 1) : -1;
        if (lt >= 0) {
            int gt = before.indexOf('>', lt);
            if (gt >= i) {
                i = gt + 1;
            }
        }
        return i < before.length() ? i : -1;
    }

    private static boolean isAbbreviationChar(char c) {
        return Character.isLetterOrDigit(c) || "-_:!.#>+^*$@()".indexOf(c) >= 0;
    }

    // --- The tree ---------------------------------------------------------------------------------------------

    private static final class Node {
        String name = "";

        @Nullable
        String id;

        final List<String> classes = new ArrayList<>();
        final Map<String, @Nullable String> attrs = new LinkedHashMap<>();

        @Nullable
        String text;

        int repeat = 1;
        boolean group;
        final List<Node> children = new ArrayList<>();

        @Nullable
        Node parent;

        boolean isText() {
            return !group && name.isEmpty() && id == null && classes.isEmpty() && attrs.isEmpty() && text != null;
        }

        Node add(Node child) {
            child.parent = this;
            children.add(child);
            return child;
        }
    }

    private static final class Parser {
        private final String s;
        private int at;

        Parser(String s) {
            this.s = s;
        }

        Node parse() {
            Node root = new Node();
            root.group = true;
            seq(root);
            if (at != s.length()) {
                throw new IllegalArgumentException("unexpected " + s.charAt(at));
            }
            if (root.children.isEmpty()) {
                throw new IllegalArgumentException("empty");
            }
            return root;
        }

        /** A sequence of terms joined by operators, its first term a child of {@code into}. */
        private void seq(Node into) {
            Node context = into;
            Node last = term(context);
            while (at < s.length()) {
                char c = s.charAt(at);
                if (c == '>') {
                    at++;
                    if (last.group) {
                        throw new IllegalArgumentException("> after a group");
                    }
                    context = last;
                    last = term(context);
                } else if (c == '+') {
                    at++;
                    last = term(context);
                } else if (c == '^') {
                    while (at < s.length() && s.charAt(at) == '^') {
                        at++;
                        if (context != into && context.parent != null) {
                            context = context.parent;
                        }
                    }
                    last = term(context);
                } else {
                    return; // a ) or the end: the caller checks
                }
            }
        }

        private Node term(Node context) {
            Node node;
            if (at < s.length() && s.charAt(at) == '(') {
                at++;
                node = new Node();
                node.group = true;
                seq(node);
                expect(')');
                context.add(node);
            } else {
                node = context.add(element());
            }
            if (at < s.length() && s.charAt(at) == '*') {
                at++;
                int start = at;
                while (at < s.length() && Character.isDigit(s.charAt(at))) {
                    at++;
                }
                if (at == start) {
                    throw new IllegalArgumentException("* without a count");
                }
                node.repeat = Integer.parseInt(s.substring(start, Math.min(at, start + 4)));
                if (node.repeat < 1 || node.repeat > 1000) {
                    throw new IllegalArgumentException("count");
                }
            }
            return node;
        }

        private Node element() {
            Node n = new Node();
            int start = at;
            while (at < s.length() && isNameChar(s.charAt(at), at == start)) {
                at++;
            }
            n.name = s.substring(start, at).toLowerCase(java.util.Locale.ROOT);
            boolean any = !n.name.isEmpty();
            while (at < s.length()) {
                char c = s.charAt(at);
                if (c == '#') {
                    at++;
                    n.id = ident();
                } else if (c == '.') {
                    at++;
                    n.classes.add(ident());
                } else if (c == '[') {
                    at++;
                    attributes(n);
                } else if (c == '{') {
                    at++;
                    int end = s.indexOf('}', at);
                    if (end < 0) {
                        throw new IllegalArgumentException("unclosed {");
                    }
                    n.text = s.substring(at, end);
                    at = end + 1;
                } else {
                    break;
                }
                any = true;
            }
            if (!any) {
                throw new IllegalArgumentException("no element at " + at);
            }
            return n;
        }

        private void attributes(Node n) {
            while (true) {
                while (at < s.length() && s.charAt(at) == ' ') {
                    at++;
                }
                if (at < s.length() && s.charAt(at) == ']') {
                    at++;
                    return;
                }
                int start = at;
                while (at < s.length() && " =]".indexOf(s.charAt(at)) < 0) {
                    at++;
                }
                String name = s.substring(start, at);
                if (name.isEmpty()) {
                    throw new IllegalArgumentException("attribute");
                }
                String value = null;
                if (at < s.length() && s.charAt(at) == '=') {
                    at++;
                    if (at < s.length() && (s.charAt(at) == '"' || s.charAt(at) == '\'')) {
                        char q = s.charAt(at++);
                        int end = s.indexOf(q, at);
                        if (end < 0) {
                            throw new IllegalArgumentException("unclosed quote");
                        }
                        value = s.substring(at, end);
                        at = end + 1;
                    } else {
                        int vs = at;
                        while (at < s.length() && " ]".indexOf(s.charAt(at)) < 0) {
                            at++;
                        }
                        value = s.substring(vs, at);
                    }
                }
                n.attrs.put(name, value);
                if (at >= s.length()) {
                    throw new IllegalArgumentException("unclosed [");
                }
            }
        }

        private String ident() {
            int start = at;
            while (at < s.length() && isIdentChar(s.charAt(at))) {
                at++;
            }
            if (at == start || Character.isDigit(s.charAt(start))) {
                throw new IllegalArgumentException("name");
            }
            return s.substring(start, at);
        }

        private void expect(char c) {
            if (at >= s.length() || s.charAt(at) != c) {
                throw new IllegalArgumentException("expected " + c);
            }
            at++;
        }

        private static boolean isNameChar(char c, boolean first) {
            return first ? Character.isLetter(c) : Character.isLetterOrDigit(c) || c == '-' || c == ':' || c == '_';
        }

        private static boolean isIdentChar(char c) {
            return Character.isLetterOrDigit(c) || c == '-' || c == '_' || c == '$' || c == '@' || c == ':';
        }
    }

    // --- Rendering --------------------------------------------------------------------------------------------

    private static final class Renderer {
        final StringBuilder out = new StringBuilder();
        int stop;

        /** {@code parent}'s children, each repeat counted with {@code index} of {@code count} for {@code $}. */
        void children(Node parent, int depth, int index, int count, boolean inline, StringBuilder into) {
            List<Item> items = new ArrayList<>();
            for (Node child : parent.children) {
                collect(child, index, count, parent, items);
            }
            boolean allInline = items.stream().allMatch(it -> inlineAll(it.node, it.context));
            for (int k = 0; k < items.size(); k++) {
                Item it = items.get(k);
                if (!(inline || allInline) && (k > 0 || depth > 0)) {
                    into.append('\n').append("\t".repeat(depth));
                }
                element(it.node, it.context, depth, it.index, it.count, into);
            }
        }

        /** {@code child} repeated, a group's members in its place (groups in groups too), each with its index. */
        private static void collect(Node child, int index, int count, Node context, List<Item> items) {
            for (int i = 1; i <= child.repeat; i++) {
                int idx = child.repeat > 1 ? i : index;
                int cnt = child.repeat > 1 ? child.repeat : count;
                if (child.group) {
                    for (Node member : child.children) {
                        collect(member, idx, cnt, context, items);
                    }
                } else {
                    items.add(new Item(child, idx, cnt, context));
                }
            }
        }

        private record Item(Node node, int index, int count, Node context) {}

        private void element(Node n, Node context, int depth, int index, int count, StringBuilder into) {
            if (n.isText()) {
                into.append(escape(number(n.text == null ? "" : n.text, index, count)));
                return;
            }
            String name = n.name.isEmpty() ? implicitName(context) : n.name;
            into.append('<').append(name);
            Map<String, @Nullable String> attrs = new LinkedHashMap<>();
            if (n.id != null) {
                attrs.put("id", n.id);
            }
            if (!n.classes.isEmpty()) {
                attrs.put("class", String.join(" ", n.classes));
            }
            Map<String, @Nullable String> defaults = DEFAULT_ATTRS.getOrDefault(name, Map.of());
            defaults.forEach((k, v) -> {
                if (!n.attrs.containsKey(k) && !attrs.containsKey(k)) {
                    attrs.put(k, v);
                }
            });
            attrs.putAll(n.attrs);
            attrs.forEach((k, v) -> {
                into.append(' ').append(k).append("=\"");
                if (v == null || v.isEmpty()) {
                    into.append("${").append(++stop).append('}');
                } else {
                    into.append(escape(number(v, index, count)));
                }
                into.append('"');
            });
            into.append('>');
            if (HtmlElements.VOID.contains(name)) {
                return;
            }
            boolean hasChildren = !n.children.isEmpty();
            if (n.text != null) {
                into.append(escape(number(n.text, index, count)));
            }
            if (hasChildren) {
                boolean inline = n.children.stream().allMatch(c -> inlineAll(c, n));
                children(n, depth + 1, index, count, inline, into);
                if (!inline) {
                    into.append('\n').append("\t".repeat(depth));
                }
            } else if (n.text == null) {
                into.append("${").append(++stop).append('}');
            }
            into.append("</").append(name).append('>');
        }

        /** Whether {@code n} and everything in it stays on one line (inline elements and text only). */
        private static boolean inlineAll(Node n, Node context) {
            if (n.isText()) {
                return true;
            }
            if (n.group) {
                return n.children.stream().allMatch(c -> inlineAll(c, context));
            }
            String name = n.name.isEmpty() ? implicitName(context) : n.name;
            if (!INLINE.contains(name)) {
                return false;
            }
            return n.children.stream().allMatch(c -> inlineAll(c, n));
        }

        private static String implicitName(Node context) {
            Node p = context;
            while (p != null && p.group) {
                p = p.parent;
            }
            // the parent's own name, or the one its parent implies (table>.r>.c: .r is a tr, so .c is a td)
            String parent = p == null || p.parent == null && p.group
                    ? ""
                    : p.name.isEmpty() && p.parent != null ? implicitName(p.parent) : p.name;
            return switch (parent) {
                case "ul", "ol" -> "li";
                case "table", "tbody", "thead", "tfoot" -> "tr";
                case "tr" -> "td";
                case "select", "optgroup" -> "option";
                case "dl" -> "dt";
                case "colgroup" -> "col";
                case "audio", "video" -> "source";
                case "map" -> "area";
                default -> INLINE.contains(parent) ? "span" : "div";
            };
        }

        /** {@code s} with each run of {@code $} (and its {@code @N} or {@code @-}) replaced by the index. */
        private static String number(String s, int index, int count) {
            if (s.indexOf('$') < 0) {
                return s;
            }
            StringBuilder b = new StringBuilder();
            int i = 0;
            while (i < s.length()) {
                char c = s.charAt(i);
                if (c != '$') {
                    b.append(c);
                    i++;
                    continue;
                }
                int run = 0;
                while (i < s.length() && s.charAt(i) == '$') {
                    run++;
                    i++;
                }
                int value = index;
                if (i < s.length() && s.charAt(i) == '@') {
                    i++;
                    boolean down = i < s.length() && s.charAt(i) == '-';
                    if (down) {
                        i++;
                    }
                    int start = 1;
                    int ns = i;
                    while (i < s.length() && Character.isDigit(s.charAt(i))) {
                        i++;
                    }
                    if (i > ns) {
                        start = Integer.parseInt(s.substring(ns, Math.min(i, ns + 6)));
                    }
                    value = down ? start + count - index : start + index - 1;
                }
                String digits = Integer.toString(value);
                b.append("0".repeat(Math.max(0, run - digits.length()))).append(digits);
            }
            return b.toString();
        }

        /** Literal text in a snippet body: {@code $}, {@code \} and {@code }} are escaped. */
        private static String escape(String s) {
            StringBuilder b = new StringBuilder(s.length());
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c == '$' || c == '\\' || c == '}') {
                    b.append('\\');
                }
                b.append(c);
            }
            return b.toString();
        }
    }

    /** Attributes Emmet writes for an element unless the abbreviation sets them (null: a stop to fill in). */
    private static final Map<String, Map<String, @Nullable String>> DEFAULT_ATTRS = defaults();

    private static Map<String, Map<String, @Nullable String>> defaults() {
        Map<String, Map<String, @Nullable String>> m = new LinkedHashMap<>();
        m.put("a", attrs("href", null));
        m.put("img", attrs("src", null, "alt", null));
        m.put("link", attrs("rel", "stylesheet", "href", null));
        m.put("form", attrs("action", null));
        m.put("label", attrs("for", null));
        m.put("input", attrs("type", "text"));
        m.put("iframe", attrs("src", null));
        m.put("embed", attrs("src", null));
        m.put("source", attrs("src", null));
        m.put("object", attrs("data", null));
        m.put("area", attrs("shape", null, "coords", null, "href", null, "alt", null));
        m.put("bdo", attrs("dir", null));
        m.put("abbr", attrs("title", null));
        return m;
    }

    private static Map<String, @Nullable String> attrs(@Nullable String... kv) {
        Map<String, @Nullable String> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            m.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return m;
    }

    /** Elements Emmet keeps on one line with their siblings. */
    private static final Set<String> INLINE = Set.of(
            "a",
            "abbr",
            "b",
            "bdi",
            "bdo",
            "br",
            "button",
            "cite",
            "code",
            "data",
            "del",
            "dfn",
            "em",
            "i",
            "img",
            "input",
            "ins",
            "kbd",
            "label",
            "mark",
            "q",
            "s",
            "samp",
            "select",
            "small",
            "span",
            "strong",
            "sub",
            "sup",
            "textarea",
            "time",
            "u",
            "var",
            "wbr");

    /** The HTML elements (the living standard's, and a few still in use) Tab expands without an operator. */
    static final Set<String> KNOWN = Set.of(
            "a",
            "abbr",
            "address",
            "area",
            "article",
            "aside",
            "audio",
            "b",
            "base",
            "bdi",
            "bdo",
            "blockquote",
            "body",
            "br",
            "button",
            "canvas",
            "caption",
            "cite",
            "code",
            "col",
            "colgroup",
            "data",
            "datalist",
            "dd",
            "del",
            "details",
            "dfn",
            "dialog",
            "div",
            "dl",
            "dt",
            "em",
            "embed",
            "fieldset",
            "figcaption",
            "figure",
            "footer",
            "form",
            "h1",
            "h2",
            "h3",
            "h4",
            "h5",
            "h6",
            "head",
            "header",
            "hgroup",
            "hr",
            "html",
            "i",
            "iframe",
            "img",
            "input",
            "ins",
            "kbd",
            "label",
            "legend",
            "li",
            "link",
            "main",
            "map",
            "mark",
            "menu",
            "meta",
            "meter",
            "nav",
            "noscript",
            "object",
            "ol",
            "optgroup",
            "option",
            "output",
            "p",
            "picture",
            "pre",
            "progress",
            "q",
            "rp",
            "rt",
            "ruby",
            "s",
            "samp",
            "script",
            "search",
            "section",
            "select",
            "slot",
            "small",
            "source",
            "span",
            "strong",
            "style",
            "sub",
            "summary",
            "sup",
            "svg",
            "table",
            "tbody",
            "td",
            "template",
            "textarea",
            "tfoot",
            "th",
            "thead",
            "time",
            "title",
            "tr",
            "track",
            "u",
            "ul",
            "var",
            "video",
            "wbr");

    /** {@code !}: an HTML5 page. */
    static final String HTML5 = """
            <!DOCTYPE html>
            <html lang="${1:en}">
            <head>
            \t<meta charset="UTF-8">
            \t<meta name="viewport" content="width=device-width, initial-scale=1.0">
            \t<title>${2:Document}</title>
            </head>
            <body>
            \t$0
            </body>
            </html>""";
}
