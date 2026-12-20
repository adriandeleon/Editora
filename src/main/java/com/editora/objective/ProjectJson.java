package com.editora.objective;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.editora.agent.AgentLimits.Tool;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;

/**
 * Reads the JSON a project keeps for objectives (O9, C9): its workflows ({@link Recipe}), policies ({@link Policy}) and
 * agents ({@link AgentProfile}), each field checked. A field a file may not set refuses the whole file, so nothing in it
 * is silently taken for something it is not. Pure.
 */
final class ProjectJson {

    private static final ObjectMapper JSON = new ObjectMapper();

    private ProjectJson() {}

    /** Thrown with what is wrong in a file. */
    static final class Wrong extends Exception {
        final transient Recipe.Problem problem;

        Wrong(String key, Object... args) {
            super(key, null, false, false);
            this.problem = Recipe.Problem.of(key, args);
        }
    }

    /** {@code text} as a JSON object, at most {@link Recipe#MAX_BYTES}. */
    static JsonNode root(String text) throws Wrong {
        if (text.getBytes(StandardCharsets.UTF_8).length > Recipe.MAX_BYTES) {
            throw new Wrong("size", Recipe.MAX_BYTES / 1024);
        }
        JsonNode root;
        try {
            root = JSON.readTree(text);
        } catch (Exception e) {
            throw new Wrong("json");
        }
        if (root == null || !root.isObject()) {
            throw new Wrong("json");
        }
        return root;
    }

    /** {@code root}'s {@code version}, from 1 to {@code newest}. */
    static int version(JsonNode root, int newest) throws Wrong {
        JsonNode version = root.get("version");
        if (version == null) {
            throw new Wrong("missing", "version");
        }
        if (!version.isInt() || version.intValue() < 1 || version.intValue() > newest) {
            throw new Wrong("version", version.asText(), newest);
        }
        return version.intValue();
    }

    /** Refuses a field of {@code n} not in {@code known}, named after {@code prefix}. */
    static void unknown(JsonNode n, List<String> known, String prefix) throws Wrong {
        Set<String> fields = Set.copyOf(known);
        for (Iterator<String> it = n.fieldNames(); it.hasNext(); ) {
            String f = it.next();
            if (!fields.contains(f)) {
                throw new Wrong("field", prefix + f, String.join(", ", known));
            }
        }
    }

    /** Field {@code field} of {@code n} as text, stripped: absent is empty, unless {@code required}. */
    static String text(JsonNode n, String field, String at, int max, boolean required) throws Wrong {
        JsonNode v = n.get(field);
        if (v == null || v.isNull()) {
            if (required) {
                throw new Wrong("missing", at);
            }
            return "";
        }
        if (!v.isTextual()) {
            throw new Wrong("value", at);
        }
        String s = v.textValue().strip();
        if (required && s.isEmpty()) {
            throw new Wrong("missing", at);
        }
        if (s.length() > max) {
            throw new Wrong("tooLong", at, max);
        }
        return s;
    }

    /** As {@link #text}, on one line. */
    static String line(JsonNode n, String field, String at, int max, boolean required) throws Wrong {
        String s = text(n, field, at, max, required);
        if (s.contains("\n") || s.contains("\r")) {
            throw new Wrong("value", at);
        }
        return s;
    }

    /** {@code root}'s {@code autonomy}; null when it has none. */
    static ObjectivePolicy.@Nullable Autonomy autonomy(JsonNode root) throws Wrong {
        if (!root.has("autonomy")) {
            return null;
        }
        String name = text(root, "autonomy", "autonomy", 40, true);
        return switch (name.toLowerCase(Locale.ROOT).replace('-', '_').replace(' ', '_')) {
            case "plan_only" -> ObjectivePolicy.Autonomy.PLAN_ONLY;
            case "collaborative" -> ObjectivePolicy.Autonomy.COLLABORATIVE;
            case "autonomous" -> ObjectivePolicy.Autonomy.AUTONOMOUS;
            default -> throw new Wrong("autonomy", name);
        };
    }

    /** {@code n}'s {@code tools}, named {@code at}: none when it has no such field, reading only for an empty list. */
    static ToolLimit tools(JsonNode n, String at) throws Wrong {
        if (!n.has("tools")) {
            return ToolLimit.NONE;
        }
        List<Tool> out = new ArrayList<>();
        for (String name : texts(n, "tools", at, Tool.values().length, 20)) {
            Tool t = Tool.parse(name.toLowerCase(Locale.ROOT));
            if (t == null) {
                throw new Wrong("tools", at, name);
            }
            out.add(t);
        }
        return ToolLimit.to(out);
    }

    /**
     * {@code n}'s {@code field}, named {@code at}, as paths under the project folder, at most {@code most}; with {@code
     * patterns}, {@code *} and {@code **} too.
     */
    static List<String> paths(JsonNode n, String field, String at, int most, boolean patterns) throws Wrong {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        for (String given : texts(n, field, at, most, Criterion.MAX_CHECK)) {
            String p = given.replace('\\', '/');
            while (p.startsWith("./")) {
                p = p.substring(2);
            }
            boolean wild = p.indexOf('*') >= 0 || p.indexOf('?') >= 0;
            if (p.isEmpty()
                    || p.startsWith("/")
                    || p.matches("[A-Za-z]:.*")
                    || List.of(p.split("/")).contains("..")
                    || (!patterns && (wild || p.endsWith("/")))) {
                throw new Wrong("path", at, given);
            }
            out.add(p);
        }
        return List.copyOf(out);
    }

    /** {@code n}'s {@code field} as texts, none blank; empty when it has none. */
    private static List<String> texts(JsonNode n, String field, String at, int most, int max) throws Wrong {
        JsonNode list = n.get(field);
        if (list == null) {
            return List.of();
        }
        if (!list.isArray()) {
            throw new Wrong("value", at);
        }
        if (list.size() > most) {
            throw new Wrong("tooMany", at, most);
        }
        List<String> out = new ArrayList<>();
        for (JsonNode v : list) {
            if (!v.isTextual() || v.textValue().isBlank()) {
                throw new Wrong("value", at);
            }
            String s = v.textValue().strip();
            if (s.length() > max) {
                throw new Wrong("tooLong", at, max);
            }
            out.add(s);
        }
        return out;
    }
}
