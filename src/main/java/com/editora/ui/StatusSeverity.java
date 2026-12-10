package com.editora.ui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import com.editora.i18n.Messages;
import org.jspecify.annotations.Nullable;

/**
 * Decides how loudly a status message is shown, from the catalog key it was built from.
 *
 * <p>The status bar has an error channel (danger colour, an unread marker that survives until the message
 * log is opened), but most failures were reported through the plain channel — "PDF export failed" as
 * muted echo text that the next message replaced. Rather than depend on ~90 call sites each choosing the
 * right method, the rule lives here and is applied where every plain status message lands:
 *
 * <ul>
 *   <li>a {@code status.*} key whose last segment contains {@code fail} or {@code error} is an
 *       <b>error</b> ({@code status.pdf.exportFailed}, {@code status.debug.error}, {@code status.failedOpen});
 *   <li>one containing {@code cannot} or {@code invalid} is a <b>warning</b> — the user asked for something
 *       that is not possible here ({@code status.narrow.cannot}, {@code status.gotoInvalid}).
 * </ul>
 *
 * <p>The key's name decides, with no list of exceptions: a message that mentions a failure without being one
 * is named for what it says ({@code status.testrunner.filterNotPassed}, "Showing failed tests only").
 *
 * <p>Name a new failure message accordingly and it is routed for free. The message text is mapped back to
 * its key through the active catalog (placeholders become wildcards), so the rule holds in every language
 * and for messages that reach the status bar through a callback rather than a direct call.
 */
final class StatusSeverity {

    private static final Pattern ERROR_WORD = Pattern.compile("(?i)fail|error");
    private static final Pattern WARN_WORD = Pattern.compile("(?i)cannot|invalid");

    /**
     * Less literal text than this and a pattern is too vague to identify a message by. Counted in characters, but a
     * Chinese or Japanese character counts as {@link #IDEOGRAPH_WEIGHT}: "{0} 失败" is as specific as "{0} failed".
     */
    private static final int MIN_LITERAL = 6;

    /** What one Han, Hiragana or Katakana character counts for in {@link #MIN_LITERAL}: about a short word. */
    static final int IDEOGRAPH_WEIGHT = 3;

    private record Rule(String prefix, Pattern pattern, MessageLog.Severity severity, int literalLength) {}

    private record Index(int generation, Map<String, MessageLog.Severity> exact, List<Rule> rules) {}

    private static volatile @Nullable Index index;

    private StatusSeverity() {}

    /** The severity a catalog key implies (see the class comment). Pure. */
    static MessageLog.Severity ofKey(String key) {
        if (key == null || !key.startsWith("status.")) {
            return MessageLog.Severity.INFO;
        }
        String last = key.substring(key.lastIndexOf('.') + 1);
        if (ERROR_WORD.matcher(last).find()) {
            return MessageLog.Severity.ERROR;
        }
        return WARN_WORD.matcher(last).find() ? MessageLog.Severity.WARN : MessageLog.Severity.INFO;
    }

    /** The severity of a message already translated by {@code tr(...)}; INFO when it is not a failure. */
    static MessageLog.Severity of(@Nullable String message) {
        if (message == null || message.isBlank()) {
            return MessageLog.Severity.INFO;
        }
        Index idx = index();
        MessageLog.Severity exact = idx.exact().get(message);
        if (exact != null) {
            return exact;
        }
        for (Rule rule : idx.rules()) {
            if (message.startsWith(rule.prefix())
                    && rule.pattern().matcher(message).matches()) {
                return rule.severity();
            }
        }
        return MessageLog.Severity.INFO;
    }

    private static Index index() {
        Index idx = index;
        int generation = Messages.generation();
        if (idx == null || idx.generation() != generation) {
            Map<String, MessageLog.Severity> exact = new HashMap<>();
            List<Rule> rules = new ArrayList<>();
            for (String key : Messages.keys()) {
                MessageLog.Severity severity = ofKey(key);
                if (severity == MessageLog.Severity.INFO) {
                    continue;
                }
                String text = Messages.tr(key);
                if (text.indexOf('{') < 0) {
                    // No placeholders: tr(key) returns the text verbatim, while tr(key, args) runs it
                    // through MessageFormat, which consumes a lone apostrophe ("l'URL" → "lURL").
                    exact.put(text, severity);
                    exact.put(Messages.tr(key, ""), severity);
                } else if (literalLength(text) >= MIN_LITERAL) {
                    rules.add(new Rule(literalPrefix(text), toRegex(text), severity, literalLength(text)));
                }
            }
            // The most specific pattern first: "Cannot read {0}: not valid JSON" before "Cannot read {0}: {1}",
            // which matches it too. In key order the general one could win and give the message its severity.
            rules.sort(Comparator.comparingInt(Rule::literalLength).reversed());
            idx = new Index(generation, exact, rules);
            index = idx;
        }
        return idx;
    }

    /**
     * A regex matching every message a {@link java.text.MessageFormat} pattern can produce: each
     * {@code {…}} placeholder becomes a wildcard, {@code ''} a literal apostrophe, a {@code '…'} run
     * literal text. Pure.
     */
    static Pattern toRegex(String messagePattern) {
        StringBuilder regex = new StringBuilder();
        StringBuilder literal = new StringBuilder();
        walk(messagePattern, literal, () -> {
            regex.append(Pattern.quote(literal.toString())).append(".*");
            literal.setLength(0);
        });
        regex.append(Pattern.quote(literal.toString()));
        return Pattern.compile(regex.toString(), Pattern.DOTALL);
    }

    /** The literal text before the first placeholder (a cheap pre-check before the regex). Pure. */
    static String literalPrefix(String messagePattern) {
        StringBuilder literal = new StringBuilder();
        String[] prefix = {null};
        walk(messagePattern, literal, () -> {
            if (prefix[0] == null) {
                prefix[0] = literal.toString();
            }
        });
        return prefix[0] == null ? literal.toString() : prefix[0];
    }

    static int literalLength(String messagePattern) {
        StringBuilder literal = new StringBuilder();
        int[] total = {0};
        walk(messagePattern, literal, () -> {
            total[0] += weight(literal);
            literal.setLength(0);
        });
        return total[0] + weight(literal);
    }

    /** A literal run's length, with each ideograph counted as {@link #IDEOGRAPH_WEIGHT}. */
    private static int weight(CharSequence literal) {
        int total = 0;
        for (int i = 0; i < literal.length(); i++) {
            Character.UnicodeScript script = Character.UnicodeScript.of(literal.charAt(i));
            boolean ideograph = script == Character.UnicodeScript.HAN
                    || script == Character.UnicodeScript.HIRAGANA
                    || script == Character.UnicodeScript.KATAKANA;
            total += ideograph ? IDEOGRAPH_WEIGHT : 1;
        }
        return total;
    }

    /** Feeds a MessageFormat pattern's literal text into {@code literal}, calling back at each placeholder. */
    private static void walk(String messagePattern, StringBuilder literal, Runnable onPlaceholder) {
        boolean quoted = false;
        for (int i = 0; i < messagePattern.length(); i++) {
            char c = messagePattern.charAt(i);
            if (c == '\'') {
                if (i + 1 < messagePattern.length() && messagePattern.charAt(i + 1) == '\'') {
                    literal.append('\'');
                    i++;
                } else {
                    quoted = !quoted;
                }
            } else if (c == '{' && !quoted) {
                int depth = 1;
                while (++i < messagePattern.length() && depth > 0) {
                    char d = messagePattern.charAt(i);
                    depth += d == '{' ? 1 : d == '}' ? -1 : 0;
                }
                i--; // the loop above stopped one past the closing brace
                onPlaceholder.run();
            } else {
                literal.append(c);
            }
        }
    }
}
