import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Upkeep for the user guide's translations in {@code user-docs/i18n/<lang>/guide/} ({@code docs/guide-i18n-design.md}).
 *
 * <p>Each translated page records, in its front matter, {@code source:} the first 12 hex digits of the SHA-1 of the
 * English page it was made from. A page whose English source has changed since is stale: still published, reported by
 * {@code UserGuideTranslationsTest} and by this script, never a build failure.
 *
 * <pre>
 *   java scripts/GuideTranslations.java status              language × (current, stale, missing) counts
 *   java scripts/GuideTranslations.java stale [lang]        the stale pages; with a language, the English diff since
 *   java scripts/GuideTranslations.java stamp lang slug…    record the English page's current hash in a translation
 *   java scripts/GuideTranslations.java index               rewrite src/main/resources/com/editora/web/guide-translations.txt
 *   java scripts/GuideTranslations.java hash slug…          print an English page's hash
 *   java scripts/GuideTranslations.java check [lang [slug…]] structure of translations against English (the rules
 *                                                            of UserGuideTranslationsTest; here a stale page fails too)
 * </pre>
 *
 * Run from the repository root.
 */
public final class GuideTranslations {

    static final Path GUIDE = Path.of("user-docs", "guide");
    static final Path I18N = Path.of("user-docs", "i18n");
    static final Path INDEX = Path.of("src/main/resources/com/editora/web/guide-translations.txt");
    static final Pattern SOURCE = Pattern.compile("(?m)^source:[ \\t]*\"?([0-9a-f]{12})\"?[ \\t]*$");

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            usage();
        }
        switch (args[0]) {
            case "status" -> status();
            case "stale" -> stale(args.length > 1 ? args[1] : null);
            case "stamp" -> {
                if (args.length < 3) {
                    usage();
                }
                for (int i = 2; i < args.length; i++) {
                    stamp(args[1], args[i]);
                }
            }
            case "index" -> {
                Files.writeString(INDEX, indexText(), StandardCharsets.UTF_8);
                System.out.println("wrote " + INDEX);
            }
            case "hash" -> {
                for (int i = 1; i < args.length; i++) {
                    System.out.println(args[i] + " " + hash(GUIDE.resolve(args[i] + ".md")));
                }
            }
            case "check" -> {
                int bad = check(args.length > 1 ? args[1] : null, List.of(args).subList(Math.min(2, args.length), args.length));
                if (bad > 0) {
                    System.exit(1);
                }
            }
            default -> usage();
        }
    }

    private static void usage() {
        System.err.println("usage: GuideTranslations status | stale [lang] | stamp <lang> <slug>… | index | hash <slug>… | check [lang [slug…]]");
        System.exit(2);
    }

    /** The first 12 hex digits of the SHA-1 of a file's bytes, the scheme the website's feature pages use. */
    static String hash(Path file) throws IOException {
        return hash(Files.readAllBytes(file));
    }

    static String hash(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(bytes)).substring(0, 12);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static List<String> englishSlugs() throws IOException {
        return mdNames(GUIDE);
    }

    static List<String> languages() throws IOException {
        if (!Files.isDirectory(I18N)) {
            return List.of();
        }
        try (Stream<Path> s = Files.list(I18N)) {
            return s.filter(Files::isDirectory).map(p -> p.getFileName().toString()).sorted().toList();
        }
    }

    static List<String> translated(String lang) throws IOException {
        return mdNames(I18N.resolve(lang).resolve("guide"));
    }

    private static List<String> mdNames(Path dir) throws IOException {
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> s = Files.list(dir)) {
            return s.map(p -> p.getFileName().toString())
                    .filter(n -> n.endsWith(".md"))
                    .map(n -> n.substring(0, n.length() - 3))
                    .sorted()
                    .toList();
        }
    }

    static Path page(String lang, String slug) {
        return I18N.resolve(lang).resolve("guide").resolve(slug + ".md");
    }

    /** The {@code source} hash a translated page records, or null. */
    static String recorded(Path translation) throws IOException {
        Matcher m = SOURCE.matcher(frontMatter(Files.readString(translation, StandardCharsets.UTF_8)));
        return m.find() ? m.group(1) : null;
    }

    private static String frontMatter(String text) {
        if (!text.startsWith("---\n")) {
            return "";
        }
        int end = text.indexOf("\n---\n", 3);
        return end < 0 ? "" : text.substring(4, end + 1);
    }

    private static void status() throws IOException {
        List<String> english = englishSlugs();
        System.out.printf("%-6s %8s %8s %8s%n", "lang", "current", "stale", "missing");
        for (String lang : languages()) {
            int current = 0;
            int stale = 0;
            for (String slug : english) {
                Path p = page(lang, slug);
                if (!Files.isRegularFile(p)) {
                    continue;
                }
                if (hash(GUIDE.resolve(slug + ".md")).equals(recorded(p))) {
                    current++;
                } else {
                    stale++;
                }
            }
            System.out.printf("%-6s %8d %8d %8d%n", lang, current, stale, english.size() - current - stale);
        }
    }

    private static void stale(String only) throws Exception {
        for (String lang : languages()) {
            if (only != null && !only.equals(lang)) {
                continue;
            }
            for (String slug : translated(lang)) {
                Path english = GUIDE.resolve(slug + ".md");
                if (!Files.isRegularFile(english)) {
                    continue;
                }
                String was = recorded(page(lang, slug));
                if (hash(english).equals(was)) {
                    continue;
                }
                System.out.println(lang + "/" + slug + " (source " + was + ", English now " + hash(english) + ")");
                if (only != null && was != null) {
                    String commit = commitWith(english, was);
                    if (commit == null) {
                        System.out.println("  (no commit of " + english + " has that hash; compare by hand)");
                    } else {
                        System.out.print(git("diff", commit, "--", english.toString()));
                    }
                }
            }
        }
    }

    /** The newest commit whose copy of {@code file} has the hash {@code want}, or null. */
    private static String commitWith(Path file, String want) throws Exception {
        String path = file.toString().replace('\\', '/');
        for (String commit : git("log", "--format=%H", "--", path).split("\n")) {
            if (commit.isBlank()) {
                continue;
            }
            byte[] blob = gitBytes("show", commit + ":" + path);
            if (blob != null && hash(blob).equals(want)) {
                return commit;
            }
        }
        return null;
    }

    private static String git(String... args) throws Exception {
        byte[] out = gitBytes(args);
        return out == null ? "" : new String(out, StandardCharsets.UTF_8);
    }

    private static byte[] gitBytes(String... args) throws Exception {
        List<String> cmd = new ArrayList<>();
        cmd.add("git");
        cmd.addAll(List.of(args));
        Process p = new ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        byte[] out = p.getInputStream().readAllBytes();
        return p.waitFor() == 0 ? out : null;
    }

    /** Writes the English page's current hash into the translation's front matter. */
    private static void stamp(String lang, String slug) throws IOException {
        Path p = page(lang, slug);
        String text = Files.readString(p, StandardCharsets.UTF_8);
        String fm = frontMatter(text);
        if (fm.isEmpty()) {
            throw new IllegalStateException(p + " has no front matter");
        }
        String h = hash(GUIDE.resolve(slug + ".md"));
        Matcher m = SOURCE.matcher(fm);
        String updated = m.find() ? m.replaceFirst("source: " + h) : fm + "source: " + h + "\n";
        Files.writeString(p, "---\n" + updated + text.substring(4 + fm.length()), StandardCharsets.UTF_8);
        System.out.println(p + " source: " + h);
    }

    /** The index the app reads: one line per language that has a translated page. */
    static String indexText() throws IOException {
        Map<String, TreeSet<String>> pages = new TreeMap<>();
        List<String> english = englishSlugs();
        for (String lang : languages()) {
            TreeSet<String> slugs = new TreeSet<>(translated(lang));
            slugs.retainAll(english);
            if (!slugs.isEmpty()) {
                pages.put(lang, slugs);
            }
        }
        StringBuilder sb = new StringBuilder();
        sb.append("# The user guide pages translated into each language (user-docs/i18n/<lang>/guide/).\n");
        sb.append("# Written by `java scripts/GuideTranslations.java index`; UserGuideTranslationsTest holds it to the folder.\n");
        for (var e : pages.entrySet()) {
            sb.append(e.getKey()).append(": ").append(String.join(" ", e.getValue())).append('\n');
        }
        return sb.toString();
    }

    // ---- check: keep in step with UserGuideTranslationsTest ----

    static final Pattern FENCE = Pattern.compile("^\\s*(`{3,}|~{3,})");
    static final Pattern HEADING = Pattern.compile("^(#{1,6})\\s");
    // A code span opens and closes on backtick runs of the same length that touch no other backtick (CommonMark),
    // so " ```console ` or ` ```shell` " is two spans, not one that swallows the "or".
    static final Pattern INLINE_CODE = Pattern.compile("(?<!`)(`+)(?!`)(.+?)(?<!`)\\1(?!`)");
    static final Pattern LINK_TARGET = Pattern.compile("\\]\\(\\s*<?([^)\\s>]+)");
    static final Pattern HTML_TAG = Pattern.compile("</?([a-zA-Z][a-zA-Z0-9-]*)[\\s/>]");
    static final Pattern KEY_VALUE = Pattern.compile("^([a-zA-Z]+):\\s*(.*)$");

    record Shape(List<String> headings, List<String> codeBlocks, List<String> links, List<String> inlineCode,
            List<String> tags, int tableRows) {}

    static Shape shape(String text) {
        List<String> headings = new ArrayList<>();
        List<String> blocks = new ArrayList<>();
        List<String> links = new ArrayList<>();
        List<String> code = new ArrayList<>();
        List<String> tags = new ArrayList<>();
        int tableRows = 0;
        String body = text;
        if (text.startsWith("---\n")) {
            int end = text.indexOf("\n---\n", 3);
            body = end < 0 ? text : text.substring(end + 5);
        }
        String fence = null;
        StringBuilder block = new StringBuilder();
        for (String line : body.split("\n", -1)) {
            Matcher f = FENCE.matcher(line);
            if (fence != null) {
                if (f.find() && f.group(1).charAt(0) == fence.charAt(0) && f.group(1).length() >= fence.length()
                        && line.strip().length() == f.group(1).length()) {
                    blocks.add(block.toString());
                    fence = null;
                } else {
                    block.append(line.strip()).append('\n');
                }
                continue;
            }
            if (f.find()) {
                fence = f.group(1);
                block.setLength(0);
                block.append(line.strip()).append('\n');
                continue;
            }
            Matcher h = HEADING.matcher(line);
            if (h.find()) {
                headings.add(h.group(1));
            }
            if (line.strip().startsWith("|")) {
                tableRows++;
            }
            Matcher c = INLINE_CODE.matcher(line);
            StringBuilder prose = new StringBuilder();
            while (c.find()) {
                code.add(c.group(2).strip());
                c.appendReplacement(prose, " ");
            }
            c.appendTail(prose);
            Matcher l = LINK_TARGET.matcher(prose);
            while (l.find()) {
                links.add(l.group(1));
            }
            Matcher t = HTML_TAG.matcher(prose);
            while (t.find()) {
                tags.add(t.group(0).startsWith("</") ? "/" + t.group(1) : t.group(1));
            }
        }
        links.sort(null);
        code.sort(null);
        tags.sort(null);
        return new Shape(headings, blocks, links, code, tags, tableRows);
    }

    /**
     * The {@code *} and {@code **} pairs in a page that CommonMark will not read as the writer meant: an opening run must
     * be left-flanking and a closing one right-flanking, so {@code **设置…**按钮} (a closer after punctuation and before a
     * letter) and {@code 按**`x`**} stay literal or pair up wrongly. English puts spaces around bold, so it rarely hits
     * this; Chinese does all the time. Runs are paired in order within a paragraph, per length; a paragraph with a run of
     * three or more, or an odd count, is skipped.
     */
    static List<String> brokenEmphasis(String text) {
        String body = text;
        if (text.startsWith("---\n")) {
            int end = text.indexOf("\n---\n", 3);
            body = end < 0 ? text : text.substring(end + 5);
        }
        List<String> broken = new ArrayList<>();
        StringBuilder paragraph = new StringBuilder();
        String fence = null;
        for (String line : (body + "\n\n").split("\n", -1)) {
            Matcher f = FENCE.matcher(line);
            if (fence != null) {
                if (f.find() && f.group(1).charAt(0) == fence.charAt(0) && f.group(1).length() >= fence.length()) {
                    fence = null;
                }
                continue;
            }
            if (f.find()) {
                fence = f.group(1);
            }
            if (fence != null || line.isBlank()) {
                emphasisIn(paragraph.toString(), broken);
                paragraph.setLength(0);
            } else {
                paragraph.append(line).append('\n');
            }
        }
        return broken;
    }

    private static void emphasisIn(String p, List<String> broken) {
        String masked = INLINE_CODE.matcher(p).replaceAll(m -> "x".repeat(m.group().length()));
        List<int[]> runs = new ArrayList<>();
        for (int i = 0; i < masked.length(); i++) {
            if (masked.charAt(i) != '*' || (i > 0 && masked.charAt(i - 1) == '\\')) {
                continue;
            }
            int j = i;
            while (j < masked.length() && masked.charAt(j) == '*') {
                j++;
            }
            if (j - i >= 3) {
                return;
            }
            boolean bullet = j - i == 1
                    && isSpace(charAt(p, j))
                    && masked.substring(masked.lastIndexOf('\n', i) + 1, i).isBlank();
            if (!bullet && !(isSpace(charAt(p, i - 1)) && isSpace(charAt(p, j)))) {
                runs.add(new int[] {i, j});
            }
            i = j - 1;
        }
        for (int length = 1; length <= 2; length++) {
            List<int[]> same = new ArrayList<>();
            for (int[] r : runs) {
                if (r[1] - r[0] == length) {
                    same.add(r);
                }
            }
            if (same.size() % 2 != 0) {
                continue;
            }
            for (int k = 0; k < same.size(); k++) {
                int[] r = same.get(k);
                int before = charAt(p, r[0] - 1);
                int after = charAt(p, r[1]);
                boolean ok = k % 2 == 0
                        ? !isSpace(after) && (!isPunctuation(after) || isSpace(before) || isPunctuation(before))
                        : !isSpace(before) && (!isPunctuation(before) || isSpace(after) || isPunctuation(after));
                if (!ok) {
                    broken.add(p.substring(Math.max(0, r[0] - 12), Math.min(p.length(), r[1] + 12))
                            .replace('\n', ' '));
                }
            }
        }
    }

    private static int charAt(String s, int i) {
        return i < 0 || i >= s.length() ? '\n' : s.charAt(i);
    }

    private static boolean isSpace(int c) {
        return Character.isWhitespace(c) || Character.isSpaceChar(c);
    }

    private static boolean isPunctuation(int c) {
        return switch (Character.getType(c)) {
            case Character.CONNECTOR_PUNCTUATION, Character.DASH_PUNCTUATION, Character.START_PUNCTUATION,
                    Character.END_PUNCTUATION, Character.INITIAL_QUOTE_PUNCTUATION, Character.FINAL_QUOTE_PUNCTUATION,
                    Character.OTHER_PUNCTUATION, Character.MATH_SYMBOL, Character.CURRENCY_SYMBOL,
                    Character.MODIFIER_SYMBOL, Character.OTHER_SYMBOL -> true;
            default -> false;
        };
    }

    private static int check(String only, List<String> slugs) throws IOException {
        int bad = 0;
        for (String lang : languages()) {
            if (only != null && !only.equals(lang)) {
                continue;
            }
            List<String> have = translated(lang);
            for (String slug : slugs) {
                if (!have.contains(slug)) {
                    System.out.println(lang + "/" + slug + ": no translation yet (" + page(lang, slug) + ")");
                    bad++;
                }
            }
            for (String slug : have) {
                if (!slugs.isEmpty() && !slugs.contains(slug)) {
                    continue;
                }
                String where = lang + "/" + slug;
                Path english = GUIDE.resolve(slug + ".md");
                if (!Files.isRegularFile(english)) {
                    System.out.println(where + ": no English page");
                    bad++;
                    continue;
                }
                String text = Files.readString(page(lang, slug), StandardCharsets.UTF_8);
                List<String> problems = new ArrayList<>(frontMatterProblems(where, text));
                if (!hash(english).equals(recorded(page(lang, slug)))) {
                    problems.add(where + ": stale or unstamped: run `stamp " + lang + " " + slug + "` once it is"
                            + " translated from the current English page (" + hash(english) + ")");
                }
                List<String> broken = brokenEmphasis(text);
                if (broken.size() > brokenEmphasis(Files.readString(english, StandardCharsets.UTF_8)).size()) {
                    problems.add(where + ": bold or italics CommonMark will not render as meant; put punctuation"
                            + " outside the ** or a space next to it (user-docs/i18n/README.md, zh note): " + broken);
                }
                Shape en = shape(Files.readString(english, StandardCharsets.UTF_8));
                Shape tr = shape(text);
                if (!en.headings().equals(tr.headings())) {
                    problems.add(where + ": headings differ (levels in order): " + en.headings() + " vs " + tr.headings());
                }
                for (int i = 0; i < Math.max(en.codeBlocks().size(), tr.codeBlocks().size()); i++) {
                    String a = i < en.codeBlocks().size() ? en.codeBlocks().get(i) : "(none)";
                    String b = i < tr.codeBlocks().size() ? tr.codeBlocks().get(i) : "(none)";
                    if (!a.equals(b)) {
                        problems.add(where + ": code block " + (i + 1) + " differs:\n--- English\n" + a + "--- translation\n" + b);
                        break;
                    }
                }
                diff(problems, where, "link/image targets", en.links(), tr.links());
                diff(problems, where, "inline code", en.inlineCode(), tr.inlineCode());
                diff(problems, where, "HTML tags", en.tags(), tr.tags());
                if (en.tableRows() != tr.tableRows()) {
                    problems.add(where + ": " + tr.tableRows() + " table rows, English has " + en.tableRows());
                }
                problems.forEach(System.out::println);
                bad += problems.size();
            }
        }
        System.out.println(bad == 0 ? "check: ok" : "check: " + bad + " problem(s)");
        return bad;
    }

    private static void diff(List<String> problems, String where, String what, List<String> en, List<String> tr) {
        if (en.equals(tr)) {
            return;
        }
        List<String> missing = new ArrayList<>(en);
        tr.forEach(missing::remove);
        List<String> extra = new ArrayList<>(tr);
        en.forEach(extra::remove);
        problems.add(where + ": " + what + " differ: missing " + missing + ", extra " + extra);
    }

    private static List<String> frontMatterProblems(String where, String text) {
        String fm = frontMatter(text);
        if (fm.isEmpty()) {
            return List.of(where + ": no front matter");
        }
        List<String> problems = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String line : fm.split("\n")) {
            Matcher m = KEY_VALUE.matcher(line);
            if (!m.matches()) {
                continue;
            }
            String key = m.group(1);
            String value = m.group(2);
            seen.add(key);
            boolean quoted = value.startsWith("\"") || value.startsWith("'");
            if (!quoted && (value.contains(": ") || value.matches("^[\\[{&*!|>%@`#].*"))) {
                problems.add(where + ": quote the " + key + " value (" + value + ")");
            }
            if (key.equals("category") || key.equals("order")) {
                problems.add(where + ": " + key + " comes from the English page; leave it out");
            }
        }
        for (String key : List.of("title", "description", "source")) {
            if (!seen.contains(key)) {
                problems.add(where + ": no " + key);
            }
        }
        return problems;
    }
}
