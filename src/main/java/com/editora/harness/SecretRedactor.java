package com.editora.harness;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Hides secrets from what the Editora Agent sends its model: every tool result, the editor-state block and attached
 * files pass through {@link #redact} first, so a key in a {@code .env} file, a token in a command's output or a
 * private key in a read file stays on this machine. A secret becomes {@code [REDACTED:<kind>]}; the model is told
 * values were hidden and that it does not have them, and a write that would put a placeholder back into a file is
 * refused ({@link #hasPlaceholder}), so a hidden value is never overwritten with its stand-in.
 *
 * <p>What counts as a secret: the values of keys this editor knows (its own API keys) and of environment variables
 * whose names say secret (they show up in {@code env}, {@code printenv} and in config files); well-known token formats
 * (cloud, Git hosting, AI providers, chat and payment services, JWTs, private-key blocks, passwords in URLs); and a
 * value assigned to a name that says secret ({@code password=…}, {@code "api_key": "…"}) when it looks like one, not
 * a placeholder or a reference to another variable. Pure; unit-tested.
 */
final class SecretRedactor {

    /** The start of every placeholder. */
    static final String MARK = "[REDACTED:";

    /** Known values shorter than this are not matched exactly: too likely to be ordinary text. */
    static final int MIN_KNOWN = 8;

    /** What {@link #redact} produced: the text with secrets hidden, and how many it hid. */
    record Result(String text, int hidden) {}

    /** One well-known format: its kind (in the placeholder) and its pattern. */
    private record Format(String kind, Pattern pattern) {}

    private static final List<Format> FORMATS = List.of(
            new Format(
                    "private-key",
                    Pattern.compile("-----BEGIN [A-Z0-9 ]*PRIVATE KEY(?: BLOCK)?-----[\\s\\S]*?"
                            + "-----END [A-Z0-9 ]*PRIVATE KEY(?: BLOCK)?-----")),
            new Format("aws-key", Pattern.compile("\\b(?:AKIA|ASIA)[0-9A-Z]{16}\\b")),
            new Format(
                    "github-token",
                    Pattern.compile("\\b(?:gh[pousr]_[A-Za-z0-9]{36,255}|github_pat_[A-Za-z0-9_]{22,255})\\b")),
            new Format("gitlab-token", Pattern.compile("\\bglpat-[A-Za-z0-9_-]{20,}")),
            new Format("anthropic-key", Pattern.compile("\\bsk-ant-[A-Za-z0-9_-]{20,}")),
            new Format("api-key", Pattern.compile("\\bsk-(?:proj-|or-v1-)?[A-Za-z0-9_-]{20,}")),
            new Format("slack-token", Pattern.compile("\\bxox[abposr]-[A-Za-z0-9-]{10,}")),
            new Format("google-api-key", Pattern.compile("\\bAIza[0-9A-Za-z_-]{35}")),
            new Format("stripe-key", Pattern.compile("\\b(?:sk|rk)_(?:live|test)_[0-9A-Za-z]{16,}")),
            new Format("jwt", Pattern.compile("\\beyJ[A-Za-z0-9_-]{8,}\\.eyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}")));

    /** {@code scheme://user:password@host}: the password. */
    private static final Pattern URL_PASSWORD = Pattern.compile("(?<=://)([^/\\s:@]{1,64}):([^/\\s@]{4,})(?=@)");

    /** Words in a name that say its value is secret. */
    private static final String SECRET_NAME =
            "(?:password|passwd|pwd|secret|token|api[_-]?key|apikey|access[_-]?key|private[_-]?key"
                    + "|client[_-]?secret|auth[_-]?token|credentials?)";

    /**
     * {@code name = value}, {@code name: value}, {@code "name": "value"} where the name holds {@link #SECRET_NAME}:
     * group 1 is everything before the value, group 2 its quote (if any), group 3 the value.
     */
    private static final Pattern ASSIGNMENT =
            Pattern.compile("(?im)((?:^|[\\s{,;(])(?:export\\s+)?[\"']?[A-Za-z0-9_.-]*" + SECRET_NAME
                    + "[A-Za-z0-9_.-]*[\"']?\\s*[:=]\\s*)([\"']?)([^\\s\"'`#,;]{8,})\\2");

    private static final Pattern ENV_SECRET_NAME =
            Pattern.compile("(?i).*(?:KEY|TOKEN|SECRET|PASSWORD|PASSWD|CREDENTIAL|AUTH).*");

    private final List<String> known;

    SecretRedactor(Collection<String> known) {
        Set<String> values = new LinkedHashSet<>();
        for (String v : known) {
            if (v != null && v.strip().length() >= MIN_KNOWN) {
                values.add(v.strip());
            }
        }
        List<String> sorted = new ArrayList<>(values);
        sorted.sort(Comparator.comparingInt(String::length).reversed()); // a longer one first: never half of it
        this.known = List.copyOf(sorted);
    }

    /** One hiding {@code keys} and the values of {@code env}'s variables whose names say secret. */
    static SecretRedactor of(Collection<String> keys, Map<String, String> env) {
        List<String> all = new ArrayList<>(keys);
        env.forEach((name, value) -> {
            if (ENV_SECRET_NAME.matcher(name).matches() && looksSecret(value)) {
                all.add(value);
            }
        });
        return new SecretRedactor(all);
    }

    /** {@code text} with its secrets replaced by placeholders. */
    Result redact(String text) {
        if (text == null || text.isEmpty()) {
            return new Result(text == null ? "" : text, 0);
        }
        int[] hidden = {0};
        String out = text;
        for (String value : known) {
            for (int at = out.indexOf(value); at >= 0; at = out.indexOf(value, at + 1)) {
                hidden[0]++;
            }
            out = out.replace(value, placeholder("known-key"));
        }
        for (Format f : FORMATS) {
            out = replaceAll(out, f.pattern(), m -> placeholder(f.kind()), hidden);
        }
        out = replaceAll(out, URL_PASSWORD, m -> m.group(1) + ":" + placeholder("password"), hidden);
        out = replaceAll(
                out,
                ASSIGNMENT,
                m -> looksSecret(m.group(3)) && !m.group(3).startsWith(MARK)
                        ? m.group(1) + m.group(2) + placeholder("secret") + m.group(2)
                        : null,
                hidden);
        return new Result(out, hidden[0]);
    }

    /** What the model is told after a result in which {@code hidden} values were hidden. */
    static String note(int hidden) {
        return "\n(" + hidden + (hidden == 1 ? " secret value was" : " secret values were")
                + " hidden as " + MARK + "…]. You do not have them: never write a placeholder into a file; change"
                + " only the lines around them with edit_file.)";
    }

    /** Whether {@code text} holds a placeholder (which must never be written into a file). */
    static boolean hasPlaceholder(String text) {
        return text != null && text.contains(MARK);
    }

    private static String placeholder(String kind) {
        return MARK + kind + "]";
    }

    /**
     * Whether {@code value} looks like a secret rather than a placeholder, a reference or a word: at least 8
     * characters, not an interpolation ({@code ${X}}, {@code $X}, {@code %X%}), not an angle-bracketed or repeated
     * stand-in ({@code <key>}, {@code xxxx}, {@code ****}, {@code changeme}, {@code your_key_here}), not a call or a
     * dotted reference ({@code getToken()}, {@code process.env.KEY}), and either long or mixing letters and digits.
     */
    static boolean looksSecret(String value) {
        if (value == null) {
            return false;
        }
        String v = value.strip();
        if (v.length() < MIN_KNOWN || v.startsWith(MARK)) {
            return false;
        }
        String lower = v.toLowerCase(Locale.ROOT);
        if (v.startsWith("$") || v.startsWith("%") || v.startsWith("<") || v.startsWith("{") || v.contains("(")) {
            return false;
        }
        if (lower.matches("(.)\\1*") || lower.matches("[x*.]+")) {
            return false;
        }
        if (lower.contains("changeme")
                || lower.contains("example")
                || lower.contains("placeholder")
                || lower.startsWith("your")
                || lower.contains("dummy")
                || lower.contains("redacted")
                || lower.equals("password")
                || lower.equals("required")
                || lower.equals("optional")) {
            return false;
        }
        if (v.matches("[A-Za-z_][A-Za-z0-9_]*(?:\\.[A-Za-z_][A-Za-z0-9_]*)+")) {
            return false; // a dotted reference: process.env.KEY, settings.token, os.environ
        }
        if (v.matches("(?i)true|false|null|none|undefined")) {
            return false;
        }
        boolean letters = v.chars().anyMatch(Character::isLetter);
        boolean digits = v.chars().anyMatch(Character::isDigit);
        return v.length() >= 16 || (letters && digits);
    }

    /** {@code text} with each match of {@code pattern} replaced by {@code with} (null keeps it), counting them. */
    private static String replaceAll(
            String text,
            Pattern pattern,
            java.util.function.Function<Matcher, @org.jspecify.annotations.Nullable String> with,
            int[] hidden) {
        Matcher m = pattern.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String r = with.apply(m);
            if (r == null) {
                r = m.group();
            } else {
                hidden[0]++;
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(r));
        }
        m.appendTail(sb);
        return sb.toString();
    }
}
