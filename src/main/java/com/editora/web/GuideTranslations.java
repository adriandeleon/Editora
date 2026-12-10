package com.editora.web;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import com.editora.base.AppInfo;
import com.editora.i18n.Messages;
import org.jspecify.annotations.Nullable;

/**
 * Sends a link into the user guide to its translation on the website when the UI speaks another language and that
 * page has been translated ({@code docs/guide-i18n-design.md}).
 *
 * <p>The guide's translations live in {@code user-docs/i18n/<lang>/guide/}. The installers carry the English guide
 * only, so a translated page is read on the website, at {@code /<lang>/docs/<slug>/}: no version segment, since the
 * website translates its current release only and a versioned URL would vanish at the next one. A page with no
 * translation keeps its English link (the bundled copy, or the website), one page at a time.
 *
 * <p>Which pages are translated comes from {@value #INDEX}, written by {@code java scripts/GuideTranslations.java
 * index} and held to {@code user-docs/i18n/} by {@code UserGuideTranslationsTest}: one line per language,
 * {@code de: configuration faq getting-started …}. It is read once, by the first docs link, on the link
 * classifier's background thread ({@link AppDocs#localize}), never on the FX thread.
 */
public final class GuideTranslations {

    /**
     * Whether the website renders the translated guide. Off until it does (a later editora-website change): until
     * then a translated link would land on a 404, so every docs link stays English.
     */
    static final boolean WEBSITE_SERVES_TRANSLATIONS = false;

    /** The index of translated pages among the module's resources. */
    static final String INDEX = "/com/editora/web/guide-translations.txt";

    /** The slug of the guide's home page, which the website serves at the docs root rather than at its slug. */
    static final String HOME = "introduction";

    private static volatile @Nullable Map<String, Set<String>> index;

    private GuideTranslations() {}

    /**
     * The website's translation of the guide page {@code url} in the UI language, or null when the link should stay
     * as it is: English UI, a page with no translation, a link that is not a guide page of this version, or the
     * website not serving translations yet.
     */
    public static @Nullable String translatedUrl(@Nullable String url) {
        if (!WEBSITE_SERVES_TRANSLATIONS) {
            return null;
        }
        return translatedUrl(url, AppInfo.docsUrl(), AppInfo.HOMEPAGE, Messages.current(), index());
    }

    /**
     * {@link #translatedUrl(String)} with everything it reads passed in. Pure, for tests. {@code url} is a guide page
     * when it is {@code docsBase} itself (the home page) or {@code docsBase/<slug>}, with or without a trailing
     * slash, query or fragment; anything deeper ({@code /commands/<id>}) is not a guide page.
     */
    static @Nullable String translatedUrl(
            @Nullable String url, String docsBase, String homepage, String lang, Map<String, Set<String>> pages) {
        if (url == null || lang.equals("en") || !AppDocs.isThisVersionsDocs(url, docsBase)) {
            return null;
        }
        Set<String> translated = pages.get(lang);
        if (translated == null || translated.isEmpty()) {
            return null;
        }
        String rest = url.substring(docsBase.length());
        int cut = firstOf(rest, '?', '#');
        String path = cut < 0 ? rest : rest.substring(0, cut);
        String tail = cut < 0 ? "" : rest.substring(cut);
        String slug = trimSlashes(path);
        if (slug.contains("/")) {
            return null;
        }
        String page = slug.isEmpty() ? HOME : slug;
        if (!translated.contains(page)) {
            return null;
        }
        String where = page.equals(HOME) ? "" : page + "/";
        return homepage + "/" + lang + "/docs/" + where + tail;
    }

    /** The parsed index, read once from the module's resources; empty when the build has none. */
    static Map<String, Set<String>> index() {
        Map<String, Set<String>> read = index;
        if (read == null) {
            read = readIndex();
            index = read;
        }
        return read;
    }

    private static Map<String, Set<String>> readIndex() {
        try (InputStream in = GuideTranslations.class.getResourceAsStream(INDEX)) {
            return in == null ? Map.of() : parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            return Map.of();
        }
    }

    /**
     * The index's text as language → translated slugs. Blank lines and {@code #} comments are skipped, and so is a
     * line without a {@code :}. Pure, for tests.
     */
    static Map<String, Set<String>> parse(String text) {
        Map<String, Set<String>> out = new TreeMap<>();
        for (String raw : text.split("\n")) {
            String line = raw.strip();
            int colon = line.indexOf(':');
            if (line.isEmpty() || line.startsWith("#") || colon <= 0) {
                continue;
            }
            Set<String> slugs = new TreeSet<>();
            for (String slug : line.substring(colon + 1).strip().split("\\s+")) {
                if (!slug.isEmpty()) {
                    slugs.add(slug);
                }
            }
            out.put(line.substring(0, colon).strip(), Set.copyOf(slugs));
        }
        return Map.copyOf(out);
    }

    private static int firstOf(String s, char a, char b) {
        int i = s.indexOf(a);
        int j = s.indexOf(b);
        if (i < 0) {
            return j;
        }
        return j < 0 ? i : Math.min(i, j);
    }

    private static String trimSlashes(String path) {
        int from = 0;
        int to = path.length();
        while (from < to && path.charAt(from) == '/') {
            from++;
        }
        while (to > from && path.charAt(to - 1) == '/') {
            to--;
        }
        return path.substring(from, to);
    }
}
