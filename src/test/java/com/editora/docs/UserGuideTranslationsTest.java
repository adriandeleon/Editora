package com.editora.docs;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.editora.i18n.Messages;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The user guide's translations ({@code user-docs/i18n/<lang>/guide/<slug>.md}, {@code docs/guide-i18n-design.md})
 * against their English pages.
 *
 * <p>Fails on what breaks the website or the app: a language the app does not speak, a page with no English page, front
 * matter the site cannot read or that repeats {@code category}/{@code order} (they come from the English page), and,
 * for a translation that is current (its {@code source} is the English page's hash), any difference in what must not
 * be translated: the heading levels in order (the website gives translated headings the English ids by position, so
 * {@code #anchors} keep working), fenced code blocks, link and image targets, inline code spans, HTML tags and table
 * rows. A stale translation (the English page changed since) is only reported: an out-of-date page is better than
 * none, and {@code java scripts/GuideTranslations.java stale <lang>} shows what changed.
 */
@Tag("guard")
class UserGuideTranslationsTest {

    private static final Path GUIDE = Path.of("user-docs", "guide");
    private static final Path I18N = Path.of("user-docs", "i18n");
    private static final Path INDEX = Path.of("src/main/resources/com/editora/web/guide-translations.txt");
    private static final Pattern KEY_VALUE = Pattern.compile("^([a-zA-Z]+):\\s*(.*)$");
    private static final Pattern HASH = Pattern.compile("[0-9a-f]{12}");
    private static final Pattern FENCE = Pattern.compile("^\\s*(`{3,}|~{3,})");
    private static final Pattern HEADING = Pattern.compile("^(#{1,6})\\s");
    // A code span opens and closes on backtick runs of the same length that touch no other backtick (CommonMark),
    // so " ```console ` or ` ```shell` " is two spans, not one that swallows the "or".
    private static final Pattern INLINE_CODE = Pattern.compile("(?<!`)(`+)(?!`)(.+?)(?<!`)\\1(?!`)");
    private static final Pattern LINK_TARGET = Pattern.compile("\\]\\(\\s*<?([^)\\s>]+)");
    private static final Pattern HTML_TAG = Pattern.compile("</?([a-zA-Z][a-zA-Z0-9-]*)[\\s/>]");

    @Test
    void translationsMatchTheirEnglishPages() throws IOException {
        List<String> problems = new ArrayList<>();
        List<String> stale = new ArrayList<>();
        Set<String> english = new HashSet<>(names(GUIDE));
        for (String lang : languages()) {
            if (lang.equals("en") || !Messages.available().containsKey(lang)) {
                problems.add(lang + ": not a UI language (Messages.available())");
                continue;
            }
            for (String slug : names(I18N.resolve(lang).resolve("guide"))) {
                String where = lang + "/" + slug;
                if (!english.contains(slug)) {
                    problems.add(where + ": no English page user-docs/guide/" + slug + ".md (renamed or removed?)");
                    continue;
                }
                byte[] englishBytes = Files.readAllBytes(GUIDE.resolve(slug + ".md"));
                String text =
                        Files.readString(I18N.resolve(lang).resolve("guide").resolve(slug + ".md"));
                Map<String, String> fm = new TreeMap<>();
                problems.addAll(frontMatter(where, text, fm));
                String glossaryTitle = glossaryTitles(lang).get(slug);
                if (glossaryTitle != null && !glossaryTitle.equals(fm.get("title"))) {
                    problems.add(where + ": title \"" + fm.get("title") + "\" is not the glossary's \"" + glossaryTitle
                            + "\" (user-docs/i18n/" + lang + "/glossary.md)");
                }
                problems.addAll(literalBold(where, new String(englishBytes, StandardCharsets.UTF_8), text));
                String source = fm.get("source");
                if (source == null || !source.equals(hash(englishBytes))) {
                    stale.add(where);
                    continue;
                }
                problems.addAll(
                        compare(where, Shape.of(new String(englishBytes, StandardCharsets.UTF_8)), Shape.of(text)));
            }
        }
        if (!stale.isEmpty()) {
            System.out.println("[guide i18n] " + stale.size() + " stale translation(s), reported only: " + stale);
        }
        assertEquals(List.of(), problems);
    }

    @Test
    void theAppsIndexListsEveryTranslatedPage() throws IOException {
        String want = indexText();
        String have = Files.isRegularFile(INDEX) ? Files.readString(INDEX) : "";
        assertEquals(
                want,
                have,
                INDEX + " is out of date with user-docs/i18n/: run `java scripts/GuideTranslations.java index`");
    }

    @Test
    void aCurrentTranslationMayChangeProseButNotStructure() {
        String en = "---\ntitle: Git\n---\n\n## Staging\n\nRun `git.stage` from [the log](/docs/git#log).\n\n"
                + "```bash\ngit add .\n```\n\n| Key | What |\n| --- | --- |\n| `C-x` | <kbd>Ctrl</kbd> |\n";
        String de = "---\ntitle: Git\n---\n\n## Bereitstellen\n\n[Im Log](/docs/git#log) `git.stage` ausführen.\n\n"
                + "```bash\ngit add .\n```\n\n| Taste | Was |\n| --- | --- |\n| `C-x` | <kbd>Strg</kbd> |\n";
        assertEquals(List.of(), compare("de/git", Shape.of(en), Shape.of(de)));

        String brokenHeading = de.replace("## Bereitstellen", "### Bereitstellen");
        String brokenCode = de.replace("git add .", "git add -A");
        String brokenLink = de.replace("/docs/git#log", "/docs/git#protokoll");
        String brokenInline = de.replace("`git.stage`", "`git.bereitstellen`");
        String brokenTable = de.replace("| `C-x` | <kbd>Strg</kbd> |\n", "");
        for (String broken : List.of(brokenHeading, brokenCode, brokenLink, brokenInline, brokenTable)) {
            assertTrue(!compare("de/git", Shape.of(en), Shape.of(broken)).isEmpty(), broken);
        }
    }

    @Test
    void codeSpansHoldingBacktickRunsLeaveTheWordsBetweenThemToTranslate() {
        String en = "A ` ```console ` or ` ```shell-session ` block, and ```` ```math ```` too.\n";
        String fr = "Un bloc ` ```console ` ou ` ```shell-session `, et ```` ```math ```` aussi.\n";
        assertEquals(
                List.of("```console", "```math", "```shell-session"),
                Shape.of(en).inlineCode());
        assertEquals(List.of(), compare("fr/markdown", Shape.of(en), Shape.of(fr)));
    }

    @Test
    void boldThatCommonMarkWouldNotRenderFails() {
        String en = "The **Install…** button and **Trust.** Values.\n";
        assertEquals(1, literalBold("zh/doctor", en, "带有**安装…**按钮和**信任**。值\n").size());
        assertEquals(1, literalBold("zh/doctor", en, "带有**安装…** 按钮和**信任。**值\n").size());
        assertEquals(
                1, literalBold("zh/doctor", en, "按**`Ctrl+S`**保存，见*（已截断）*。\n").size());
        assertEquals(List.of(), literalBold("zh/doctor", en, "带有**安装…** 按钮和**信任**。值\n"));
        assertEquals(List.of(), brokenEmphasis("- item\n* item **Fold Level *n*** and `a*b` and 2 * 3\n"));
        assertEquals(List.of(), brokenEmphasis("a row's menu: *List: Open*,\n*List: Copy* and *List: Remove*.\n"));
    }

    @Test
    void frontMatterNeedsASourceAndLeavesTheSidebarKeysToEnglish() {
        Map<String, String> fm = new TreeMap<>();
        assertEquals(
                List.of("x: order comes from the English page; leave it out", "x: no source"),
                frontMatter("x", "---\ntitle: T\ndescription: D\norder: 3\n---\nbody\n", fm));
        assertEquals(
                List.of(),
                frontMatter("x", "---\ntitle: T\ndescription: \"a: b\"\nsource: 0123456789ab\n---\n", new TreeMap<>()));
    }

    /** Emphasis the translation breaks that the English page does not (see {@link #brokenEmphasis}). */
    static List<String> literalBold(String where, String english, String translation) {
        List<String> broken = brokenEmphasis(translation);
        if (broken.size() <= brokenEmphasis(english).size()) {
            return List.of();
        }
        return List.of(where + ": bold or italics CommonMark will not render as meant; put punctuation outside the **"
                + " or a space next to it (user-docs/i18n/README.md, zh note): " + broken);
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
                if (f.find()
                        && f.group(1).charAt(0) == fence.charAt(0)
                        && f.group(1).length() >= fence.length()) {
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
        String masked =
                INLINE_CODE.matcher(p).replaceAll(m -> "x".repeat(m.group().length()));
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
            case Character.CONNECTOR_PUNCTUATION,
                    Character.DASH_PUNCTUATION,
                    Character.START_PUNCTUATION,
                    Character.END_PUNCTUATION,
                    Character.INITIAL_QUOTE_PUNCTUATION,
                    Character.FINAL_QUOTE_PUNCTUATION,
                    Character.OTHER_PUNCTUATION,
                    Character.MATH_SYMBOL,
                    Character.CURRENCY_SYMBOL,
                    Character.MODIFIER_SYMBOL,
                    Character.OTHER_SYMBOL -> true;
            default -> false;
        };
    }

    /** The structure of one Markdown page, the parts a translation keeps. */
    record Shape(
            List<String> headings,
            List<String> codeBlocks,
            List<String> links,
            List<String> inlineCode,
            List<String> tags,
            int tableRows) {

        static Shape of(String text) {
            List<String> headings = new ArrayList<>();
            List<String> blocks = new ArrayList<>();
            List<String> links = new ArrayList<>();
            List<String> code = new ArrayList<>();
            List<String> tags = new ArrayList<>();
            int tableRows = 0;
            String body = stripFrontMatter(text);
            String fence = null;
            StringBuilder block = new StringBuilder();
            for (String line : body.split("\n", -1)) {
                Matcher f = FENCE.matcher(line);
                if (fence != null) {
                    if (f.find()
                            && f.group(1).charAt(0) == fence.charAt(0)
                            && f.group(1).length() >= fence.length()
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
            return new Shape(headings, blocks, sorted(links), sorted(code), sorted(tags), tableRows);
        }
    }

    static List<String> compare(String where, Shape en, Shape tr) {
        List<String> problems = new ArrayList<>();
        if (!en.headings().equals(tr.headings())) {
            problems.add(where + ": headings differ from English (levels in order): " + en.headings() + " vs "
                    + tr.headings());
        }
        if (!en.codeBlocks().equals(tr.codeBlocks())) {
            problems.add(
                    where + ": fenced code blocks differ from English" + firstDiff(en.codeBlocks(), tr.codeBlocks()));
        }
        if (!en.links().equals(tr.links())) {
            problems.add(where + ": link or image targets differ from English" + setDiff(en.links(), tr.links()));
        }
        if (!en.inlineCode().equals(tr.inlineCode())) {
            problems.add(where + ": inline code differs from English" + setDiff(en.inlineCode(), tr.inlineCode()));
        }
        if (!en.tags().equals(tr.tags())) {
            problems.add(where + ": HTML tags differ from English" + setDiff(en.tags(), tr.tags()));
        }
        if (en.tableRows() != tr.tableRows()) {
            problems.add(where + ": " + tr.tableRows() + " table rows, English has " + en.tableRows());
        }
        return problems;
    }

    private static String firstDiff(List<String> a, List<String> b) {
        for (int i = 0; i < Math.min(a.size(), b.size()); i++) {
            if (!a.get(i).equals(b.get(i))) {
                return " (block " + (i + 1) + ")";
            }
        }
        return " (" + a.size() + " blocks vs " + b.size() + ")";
    }

    /** What one multiset has that the other lacks, both ways, for the message. */
    private static String setDiff(List<String> en, List<String> tr) {
        List<String> missing = new ArrayList<>(en);
        for (String s : tr) {
            missing.remove(s);
        }
        List<String> extra = new ArrayList<>(tr);
        for (String s : en) {
            extra.remove(s);
        }
        return ": missing " + missing + ", extra " + extra;
    }

    private static List<String> sorted(List<String> list) {
        List<String> copy = new ArrayList<>(list);
        copy.sort(null);
        return copy;
    }

    /** Checks a translation's front matter and puts its values in {@code out}. */
    static List<String> frontMatter(String where, String text, Map<String, String> out) {
        if (!text.startsWith("---\n")) {
            return List.of(where + ": no front matter");
        }
        int end = text.indexOf("\n---\n", 3);
        if (end < 0) {
            return List.of(where + ": front matter is not closed");
        }
        List<String> problems = new ArrayList<>();
        for (String line : text.substring(4, end).split("\n")) {
            Matcher m = KEY_VALUE.matcher(line);
            if (!m.matches()) {
                continue;
            }
            String key = m.group(1);
            String value = m.group(2);
            boolean quoted = value.startsWith("\"") || value.startsWith("'");
            if (!quoted && (value.contains(": ") || value.matches("^[\\[{&*!|>%@`#].*"))) {
                problems.add(where + ": quote the " + key + " value (" + value + ")");
            }
            if (key.equals("category") || key.equals("order")) {
                problems.add(where + ": " + key + " comes from the English page; leave it out");
            }
            out.put(key, unquote(value));
        }
        for (String key : List.of("title", "description", "source")) {
            if (out.getOrDefault(key, "").isBlank()) {
                problems.add(where + ": no " + key);
            }
        }
        String source = out.get("source");
        if (source != null && !source.isBlank() && !HASH.matcher(source).matches()) {
            problems.add(
                    where + ": source must be 12 lowercase hex digits (java scripts/GuideTranslations.java stamp)");
        }
        return problems;
    }

    private static String unquote(String v) {
        String s = v.strip();
        if (s.length() >= 2 && (s.charAt(0) == '"' || s.charAt(0) == '\'') && s.charAt(s.length() - 1) == s.charAt(0)) {
            return s.substring(1, s.length() - 1);
        }
        return s;
    }

    private static String stripFrontMatter(String text) {
        if (!text.startsWith("---\n")) {
            return text;
        }
        int end = text.indexOf("\n---\n", 3);
        return end < 0 ? text : text.substring(end + 5);
    }

    /** The first 12 hex digits of the SHA-1 of the English page's bytes. */
    static String hash(byte[] bytes) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-1").digest(bytes))
                    .substring(0, 12);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * The page titles of a language's glossary ({@code user-docs/i18n/<lang>/glossary.md}, its table rows
     * {@code | slug | English title | translated title |}), by slug; empty when it has none.
     */
    static Map<String, String> glossaryTitles(String lang) throws IOException {
        Path glossary = I18N.resolve(lang).resolve("glossary.md");
        Map<String, String> titles = new TreeMap<>();
        if (!Files.isRegularFile(glossary)) {
            return titles;
        }
        for (String line : Files.readAllLines(glossary, StandardCharsets.UTF_8)) {
            String[] cells = line.strip().split("\\s*\\|\\s*", -1);
            // "| a | b | c |" splits into "", a, b, c, "".
            if (cells.length == 5 && cells[1].matches("[a-z0-9-]+") && !cells[1].equals("slug")) {
                titles.put(cells[1], cells[3]);
            }
        }
        return titles;
    }

    /** What {@code java scripts/GuideTranslations.java index} writes. */
    static String indexText() throws IOException {
        Set<String> english = new HashSet<>(names(GUIDE));
        StringBuilder sb = new StringBuilder();
        sb.append("# The user guide pages translated into each language (user-docs/i18n/<lang>/guide/).\n");
        sb.append("# Written by `java scripts/GuideTranslations.java index`; UserGuideTranslationsTest holds it to the"
                + " folder.\n");
        for (String lang : languages()) {
            TreeSet<String> slugs = new TreeSet<>(names(I18N.resolve(lang).resolve("guide")));
            slugs.retainAll(english);
            if (!slugs.isEmpty()) {
                sb.append(lang).append(": ").append(String.join(" ", slugs)).append('\n');
            }
        }
        return sb.toString();
    }

    private static List<String> languages() throws IOException {
        if (!Files.isDirectory(I18N)) {
            return List.of();
        }
        try (Stream<Path> s = Files.list(I18N)) {
            return s.filter(Files::isDirectory)
                    .map(p -> p.getFileName().toString())
                    .sorted()
                    .toList();
        }
    }

    private static List<String> names(Path dir) throws IOException {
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
}
