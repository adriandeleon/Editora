package com.editora.command;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import javafx.scene.input.KeyCode;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.json.JsonReadFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.jspecify.annotations.Nullable;

/**
 * The user's key rules: keys that run a command only where a condition holds ({@link KeyCondition}), over whatever the
 * keymap binds them to. Of several rules for a key whose condition holds, the last one counts. Pure.
 */
public final class KeyRules {

    /** {@code key} as the keymaps write it ({@code C-c C-c}); a blank {@code command} leaves the key unbound there. */
    public record Rule(String key, KeyCondition when, String command) {}

    /** What a file came to: its usable rules, and a line for each that is not ("2: selecton"). */
    public record Parsed(KeyRules rules, List<String> problems) {}

    public static final KeyRules NONE = new KeyRules(List.of());

    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(JsonReadFeature.ALLOW_JAVA_COMMENTS, JsonReadFeature.ALLOW_TRAILING_COMMA)
            .build();

    private final Map<String, List<Rule>> byKey = new HashMap<>();

    public KeyRules(List<Rule> rules) {
        for (Rule rule : rules) {
            byKey.computeIfAbsent(rule.key(), k -> new ArrayList<>()).add(rule);
        }
    }

    public boolean isEmpty() {
        return byKey.isEmpty();
    }

    /** The command {@code sequence} runs by a rule that holds here, {@code ""} for none at all; null: no rule holds. */
    public @Nullable String commandFor(String sequence, Function<String, String> value) {
        List<Rule> rules = byKey.get(sequence);
        if (rules == null) {
            return null;
        }
        for (Rule rule : rules.reversed()) {
            if (rule.when().holds(value)) {
                return rule.command();
            }
        }
        return null;
    }

    /** Whether a rule that holds here has a key that goes on after {@code sequence}. */
    public boolean isPrefix(String sequence, Function<String, String> value) {
        String head = sequence + " ";
        for (List<Rule> rules : byKey.values()) {
            for (Rule rule : rules) {
                if (rule.key().startsWith(head)
                        && !rule.command().isEmpty()
                        && rule.when().holds(value)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** {@code bindings} with the rules that hold here over them, for showing what a key does. */
    public Map<String, String> over(Map<String, String> bindings, Function<String, String> value) {
        if (isEmpty()) {
            return bindings;
        }
        Map<String, String> out = new LinkedHashMap<>(bindings);
        for (String key : byKey.keySet()) {
            String command = commandFor(key, value);
            if (command != null) {
                out.put(key, command);
            }
        }
        return out;
    }

    /** Reads a rules file: a JSON list of {@code {"key", "when", "command"}}, comments and trailing commas allowed. */
    public static Parsed parse(String json) {
        List<Rule> rules = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        try {
            JsonNode root = JSON.readTree(json);
            if (root == null || root.isMissingNode()) {
                return new Parsed(NONE, problems); // an empty file
            }
            if (!root.isArray()) {
                return new Parsed(NONE, List.of("[ ]"));
            }
            int number = 0;
            for (JsonNode node : root) {
                number++;
                String written = node.path("key").asText("").strip();
                try {
                    String key = canonical(written);
                    if (key == null || KeybindingEdits.typesText(key)) {
                        throw new IllegalArgumentException("key \"" + written + "\"");
                    }
                    if (!node.path("command").isTextual()) {
                        throw new IllegalArgumentException("command");
                    }
                    KeyCondition when = KeyCondition.parse(node.path("when").asText(""));
                    rules.add(new Rule(key, when, node.path("command").asText().strip()));
                } catch (IllegalArgumentException bad) {
                    problems.add(number + ": " + bad.getMessage());
                }
            }
        } catch (JsonProcessingException e) {
            var where = e.getLocation();
            problems.add(
                    where == null
                            ? e.getOriginalMessage()
                            : where.getLineNr() + ":" + where.getColumnNr() + " " + e.getOriginalMessage());
            return new Parsed(NONE, problems);
        }
        return new Parsed(new KeyRules(rules), problems);
    }

    /** Every key name the dispatcher can report. */
    private static final Set<String> KEY_NAMES =
            Arrays.stream(KeyCode.values()).map(KeyDispatcher::keyName).collect(Collectors.toUnmodifiableSet());

    /**
     * {@code written} as the dispatcher spells it, in lower case and with the modifiers in its order ({@code M-C-F4}
     * is {@code C-M-f4}), or null when it names a key there is not. Spelled another way it would never fire.
     */
    private static @Nullable String canonical(String written) {
        List<String> tokens = new ArrayList<>();
        for (String token : written.split("\\s+")) {
            String key = token;
            Set<String> held = new HashSet<>();
            boolean more = true;
            while (more) {
                more = false;
                for (String modifier : MODIFIERS) {
                    if (key.startsWith(modifier) && key.length() > modifier.length()) {
                        key = key.substring(modifier.length());
                        held.add(modifier);
                        more = true;
                    }
                }
            }
            key = key.toLowerCase(Locale.ROOT);
            if (!KEY_NAMES.contains(key)) {
                return null;
            }
            StringBuilder spelled = new StringBuilder();
            MODIFIERS.stream().filter(held::contains).forEach(spelled::append);
            tokens.add(spelled.append(key).toString());
        }
        return String.join(" ", tokens);
    }

    /** The modifiers in the order the dispatcher writes them. */
    private static final List<String> MODIFIERS = List.of("C-", "M-", "Cmd-", "S-");
}
