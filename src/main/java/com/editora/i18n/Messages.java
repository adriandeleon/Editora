package com.editora.i18n;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.ChoiceFormat;
import java.text.FieldPosition;
import java.text.Format;
import java.text.MessageFormat;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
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
        LANGUAGES.put("nl", "Nederlands");
        LANGUAGES.put("pl", "Polski");
        LANGUAGES.put("ru", "Русский");
        LANGUAGES.put("zh", "简体中文");
        LANGUAGES.put("hi", "हिन्दी");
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
        com.editora.http.support.Messages.warmBase();
    }

    /**
     * Loads the English base + the chosen language overlay (falling back to English for an unknown code), and has
     * the {@code .http} engine (the editora-http library, which keeps a catalog of its own) speak the same language.
     */
    public static synchronized void init(String lang) {
        Map<String, String> warmed = parsedBase;
        base = warmed != null ? warmed : load("en");
        currentLang = LANGUAGES.containsKey(lang) ? lang : "en";
        active = "en".equals(currentLang) ? base : load(currentLang);
        generation++;
        com.editora.http.support.Messages.init(currentLang);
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

    /** Whether the English catalog has {@code key} — every key the app shows is there first. */
    public static boolean has(String key) {
        return base.containsKey(key);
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
            return format(pattern, currentLang, Locale.getDefault(Locale.Category.FORMAT), args);
        } catch (RuntimeException e) {
            return pattern; // a malformed pattern shouldn't crash the UI
        }
    }

    /**
     * Formats a catalog {@code pattern} written in {@code lang}. Polish and Russian counts have three forms, chosen
     * by the last digits ("2 pliki", "5 plików", "22 pliki", "12 plików"; "1 файл", "21 файл", "11 файлов"), which
     * a {@link ChoiceFormat}'s ranges cannot express. Their catalogs write a count as four limbs,
     * {@code 0#…|1#…|2#…|5#…}, and each such choice here sees the count already mapped to 0, 1, 2 or 5 by {@link
     * #pluralLimit}. Other choices, and other languages, are formatted as written. Pure, for unit testing.
     */
    public static String format(String pattern, String lang, Locale locale, @Nullable Object... args) {
        MessageFormat mf = new MessageFormat(pattern, locale);
        if (LAST_DIGIT_PLURALS.contains(lang) && pattern.contains(",choice,")) {
            Format[] formats = mf.getFormats();
            for (int i = 0; i < formats.length; i++) {
                if (formats[i] instanceof ChoiceFormat choice && isLastDigitPluralChoice(choice)) {
                    mf.setFormat(i, new LastDigitPluralChoice(choice, lang));
                }
            }
        }
        return mf.format(args);
    }

    /** Languages whose counts take the form their last digits call for: one, few (2–4) and many. */
    private static final Set<String> LAST_DIGIT_PLURALS = Set.of("pl", "ru");

    /** True for a choice whose limits are exactly the one/few/many limbs: 1, 2 and 5, and maybe 0. */
    private static boolean isLastDigitPluralChoice(ChoiceFormat choice) {
        double[] limits = choice.getLimits();
        Set<Double> set = new HashSet<>();
        for (double limit : limits) {
            set.add(limit);
        }
        return set.containsAll(Set.of(1.0, 2.0, 5.0))
                && Set.of(0.0, 1.0, 2.0, 5.0).containsAll(set);
    }

    /**
     * The limb a count {@code n} takes in {@code lang} ({@code "pl"} or {@code "ru"}): 0 (none, when the choice has a
     * 0 limb), 1 for the "one" form, 2 for the "few" form (ends in 2–4, but not 12–14) or 5 for the "many" form.
     * Polish says "one" for 1 alone ("21 plików"); Russian for every count that ends in 1 but not 11 ("21 файл").
     * A fraction or a negative number is left as it is.
     */
    static double pluralLimit(String lang, double n, boolean hasZeroLimb) {
        if (n < 0 || n != Math.rint(n) || n > Long.MAX_VALUE) {
            return n;
        }
        long v = (long) n;
        if (v == 0) {
            return hasZeroLimb ? 0 : 5;
        }
        long lastDigit = v % 10;
        long lastTwo = v % 100;
        if ("ru".equals(lang) ? lastDigit == 1 && lastTwo != 11 : v == 1) {
            return 1;
        }
        return lastDigit >= 2 && lastDigit <= 4 && (lastTwo < 12 || lastTwo > 14) ? 2 : 5;
    }

    /**
     * A choice that maps the count to its one/few/many limb first. It stays a {@link ChoiceFormat}, because that is
     * what makes {@link MessageFormat} format a limb's own {@code {0}} with the original arguments.
     */
    private static final class LastDigitPluralChoice extends ChoiceFormat {
        private static final long serialVersionUID = 1L;
        private final boolean hasZeroLimb;
        private final String lang;

        LastDigitPluralChoice(ChoiceFormat choice, String lang) {
            super(choice.getLimits(), (String[]) choice.getFormats());
            this.hasZeroLimb = Arrays.stream(choice.getLimits()).anyMatch(l -> l == 0.0);
            this.lang = lang;
        }

        @Override
        public StringBuffer format(double number, StringBuffer toAppendTo, FieldPosition status) {
            return super.format(pluralLimit(lang, number, hasZeroLimb), toAppendTo, status);
        }

        /** {@link ChoiceFormat} formats a {@code long} without going through the {@code double} overload. */
        @Override
        public StringBuffer format(long number, StringBuffer toAppendTo, FieldPosition status) {
            return format((double) number, toAppendTo, status);
        }

        @Override
        public boolean equals(@Nullable Object obj) {
            return obj instanceof LastDigitPluralChoice other
                    && other.hasZeroLimb == hasZeroLimb
                    && other.lang.equals(lang)
                    && super.equals(obj);
        }

        @Override
        public int hashCode() {
            return super.hashCode();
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
