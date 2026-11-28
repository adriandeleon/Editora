package com.editora.i18n;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

import org.jspecify.annotations.Nullable;

/**
 * Tiny UI-localization catalog. Strings live in {@code resources/com/editora/i18n/messages.properties}
 * (English, the base/fallback) plus {@code messages_<lang>.properties} overlays, loaded once at startup
 * via {@code getResourceAsStream} + a UTF-8 reader — the same resource-loading style as the keymap and
 * snippets, so no {@code module-info} {@code opens} is needed (we read our own module's resources).
 *
 * <p>{@link #tr(String)} returns the active language's value, falling back to English, then to the key
 * itself (so a missing key is visible, never an exception). {@link #tr(String, Object...)} applies
 * {@link MessageFormat} (e.g. {@code status.saved = Saved {0}}). The active language is chosen once by
 * {@code App.start} (after config load, before any UI is built); the UI is fully relabeled on restart.
 */
public final class Messages {

    /** Bundled UI languages: code → endonym (its own name). English is the base catalog. */
    private static final Map<String, String> LANGUAGES = new LinkedHashMap<>();

    static {
        LANGUAGES.put("en", "English");
        LANGUAGES.put("it", "Italiano");
        LANGUAGES.put("es", "Español");
        LANGUAGES.put("fr", "Français");
        LANGUAGES.put("pt", "Português");
        LANGUAGES.put("de", "Deutsch");
    }

    private static Map<String, String> base = Map.of();
    private static Map<String, String> active = Map.of();
    private static String currentLang = "en";
    private static volatile int generation;

    private Messages() {}

    /** Every catalog key (the English base defines the full set). */
    public static Set<String> keys() {
        return Collections.unmodifiableSet(base.keySet());
    }

    /** Changes whenever {@link #init} reloads the catalog, so a cache derived from it knows to rebuild. */
    public static int generation() {
        return generation;
    }

    /** The English base catalog parsed ahead by {@link #warmBase}; null until then. A bundled file: never stale. */
    private static volatile @Nullable Map<String, String> parsedBase;

    /**
     * Parses the English base catalog now, on the calling thread, for the next {@link #init} to use: a launch does it
     * on a thread of its own while the settings that pick the language are still being read (startup R3).
     */
    public static void warmBase() {
        if (parsedBase == null) {
            parsedBase = load("en");
        }
    }

    /** Loads the English base + the chosen language overlay (falling back to English for an unknown code). */
    public static synchronized void init(String lang) {
        Map<String, String> warmed = parsedBase;
        base = warmed != null ? warmed : load("en");
        currentLang = LANGUAGES.containsKey(lang) ? lang : "en";
        active = "en".equals(currentLang) ? base : load(currentLang);
        generation++;
    }

    private static Map<String, String> load(String lang) {
        String name = "en".equals(lang)
                ? "/com/editora/i18n/messages.properties"
                : "/com/editora/i18n/messages_" + lang + ".properties";
        Properties p = new Properties();
        try (InputStream in = Messages.class.getResourceAsStream(name)) {
            if (in != null) {
                p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            }
        } catch (IOException ignored) {
            // missing/unreadable bundle → empty map; tr() falls back to English/key
        }
        Map<String, String> m = new HashMap<>();
        for (String key : p.stringPropertyNames()) {
            m.put(key, p.getProperty(key));
        }
        return m;
    }

    /** The localized string for {@code key} (active → English → the key itself). */
    public static String tr(String key) {
        String v = active.get(key);
        if (v == null) {
            v = base.get(key);
        }
        return v != null ? v : key;
    }

    /**
     * The localized string for {@code key} with {@link MessageFormat} arguments.
     *
     * <p><b>One rule decides how a catalog value is written:</b> a value that contains an argument placeholder
     * ({@code {0}}, {@code {1,number,#}}, …) is a {@code MessageFormat} pattern, so a literal apostrophe in it is
     * doubled ({@code l''onglet {0}}); a value without one is shown exactly as written, with a single
     * apostrophe. The rule follows the <em>value</em>, not the call: a translation that leaves the placeholder
     * out is returned as is even though the caller passed arguments, instead of having {@code MessageFormat}
     * silently drop its apostrophes. {@code MessagesTest} enforces both halves for every catalog.
     *
     * <p>A plain {@code {0}} formats an integer with the locale's digit grouping ("12,345"), which is wrong
     * for a line number, a port, a pull-request number or an exit code: those patterns use
     * {@code {0,number,#}}.
     */
    public static String tr(String key, @Nullable Object... args) {

        String pattern = tr(key);
        if (args == null || args.length == 0 || pattern.indexOf('{') < 0) {
            return pattern;
        }
        try {
            return MessageFormat.format(pattern, args);
        } catch (RuntimeException e) {
            return pattern; // a malformed pattern shouldn't crash the UI
        }
    }

    /** The active language code (e.g. {@code "es"}). */
    public static String current() {
        return currentLang;
    }

    /** Bundled languages: code → endonym, in display order (English first). */
    public static Map<String, String> available() {
        return new LinkedHashMap<>(LANGUAGES);
    }

    /** The endonym for a language code (e.g. {@code "es"} → {@code "Español"}); the code itself if unknown. */
    public static String languageName(String code) {
        return LANGUAGES.getOrDefault(code, code);
    }

    /**
     * The locale that writes dates and numbers, which is the JVM's default once the editor has started. It keeps
     * the system's region: with no language chosen ({@code pref} is not a bundled code) it is the system's
     * locale whole, whatever language the menus end up in; with the system's own language chosen, it is still
     * the system's locale; only with another language chosen is it that bare language. {@code system} is the
     * locale the JVM started with and {@code systemFormat} its locale for formats, which the operating system
     * can set apart (an English system with German dates). Pure, for unit testing.
     */
    public static Locale locale(@Nullable String pref, Locale system, Locale systemFormat) {
        if (pref == null || !LANGUAGES.containsKey(pref)) {
            return systemFormat;
        }
        if (pref.equals(system.getLanguage()) || pref.equals(systemFormat.getLanguage())) {
            return systemFormat;
        }
        return Locale.of(pref);
    }

    /**
     * The effective UI language: the explicit {@code pref} if bundled, else the {@code systemLang} if
     * bundled, else English. Pure (no toolkit / no I/O) for unit testing.
     */
    public static String resolve(String pref, Set<String> available, String systemLang) {
        if (pref != null && available.contains(pref)) {
            return pref;
        }
        if (systemLang != null && available.contains(systemLang)) {
            return systemLang;
        }
        return "en";
    }
}
