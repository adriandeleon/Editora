package com.editora.command;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * When a key rule applies: {@code language == python && !selection}, {@code file == '*.test.ts' || debugging}. Names
 * are looked up in the window as the key is pressed ({@link #NAMES}); {@code *} and {@code ?} in a value stand for any
 * text and any character, and case is ignored. {@code !} binds tightest, then {@code &&}, then {@code ||}. Pure.
 */
public final class KeyCondition {

    /** What a condition can ask about: the last four are true or false. */
    public static final Set<String> NAMES =
            Set.of("language", "file", "selection", "multipleCursors", "readOnly", "debugging");

    /** Always applies. */
    public static final KeyCondition ALWAYS = new KeyCondition(names -> true);

    private static final Pattern TOKEN = Pattern.compile("\\s*(&&|\\|\\||==|!=|[!()]|'[^']*'|[^\\s&|=!()']+)");

    private final Predicate<Function<String, String>> test;

    private KeyCondition(Predicate<Function<String, String>> test) {
        this.test = test;
    }

    /** Whether the condition holds where {@code value} gives each name's value ({@code "true"} for a fact that holds). */
    public boolean holds(Function<String, String> value) {
        return test.test(value);
    }

    /** Reads a condition; null or blank is {@link #ALWAYS}. Throws {@link IllegalArgumentException} saying what is wrong. */
    public static KeyCondition parse(@Nullable String text) {
        if (text == null || text.isBlank()) {
            return ALWAYS;
        }
        List<String> tokens = new ArrayList<>();
        Matcher m = TOKEN.matcher(text.strip());
        int at = 0;
        while (at < m.regionEnd()) {
            if (!m.find(at) || m.start() != at) {
                throw new IllegalArgumentException(text.strip().substring(at));
            }
            tokens.add(m.group(1));
            at = m.end();
        }
        Parser parser = new Parser(tokens);
        Predicate<Function<String, String>> parsed = parser.or();
        if (parser.at < tokens.size()) {
            throw new IllegalArgumentException(tokens.get(parser.at));
        }
        return new KeyCondition(parsed);
    }

    private static final class Parser {
        private final List<String> tokens;
        private int at;

        Parser(List<String> tokens) {
            this.tokens = tokens;
        }

        private boolean take(String token) {
            if (at < tokens.size() && tokens.get(at).equals(token)) {
                at++;
                return true;
            }
            return false;
        }

        private String next() {
            if (at >= tokens.size()) {
                throw new IllegalArgumentException("…");
            }
            return tokens.get(at++);
        }

        Predicate<Function<String, String>> or() {
            Predicate<Function<String, String>> left = and();
            while (take("||")) {
                left = left.or(and());
            }
            return left;
        }

        private Predicate<Function<String, String>> and() {
            Predicate<Function<String, String>> left = one();
            while (take("&&")) {
                left = left.and(one());
            }
            return left;
        }

        private Predicate<Function<String, String>> one() {
            if (take("!")) {
                return one().negate();
            }
            if (take("(")) {
                Predicate<Function<String, String>> inner = or();
                if (!take(")")) {
                    throw new IllegalArgumentException(")");
                }
                return inner;
            }
            String name = next();
            if (!NAMES.contains(name)) {
                throw new IllegalArgumentException(name);
            }
            boolean equal = take("==");
            if (!equal && !take("!=")) {
                return value -> "true".equals(value.apply(name));
            }
            Pattern wanted = glob(next());
            return value -> wanted.matcher(value.apply(name)).matches() == equal;
        }

        private static Pattern glob(String value) {
            if (Set.of("&&", "||", "==", "!=", "!", "(", ")").contains(value)) {
                throw new IllegalArgumentException(value);
            }
            String text = value.startsWith("'") ? value.substring(1, value.length() - 1) : value;
            StringBuilder regex = new StringBuilder();
            for (char c : text.toLowerCase(Locale.ROOT).toCharArray()) {
                regex.append(c == '*' ? ".*" : c == '?' ? "." : Pattern.quote(String.valueOf(c)));
            }
            return Pattern.compile(regex.toString(), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        }
    }
}
