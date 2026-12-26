package com.editora.harness;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import org.jspecify.annotations.Nullable;

/**
 * The tools offered to the model and the one way they are called. Cheap models get tool calls wrong often, so
 * nothing a model sends can fail the turn: an unknown tool gets the nearest real name, arguments that are not JSON,
 * miss a required field or have the wrong type get the schema back, and a tool that fails says why. Every answer is
 * capped at {@link #MAX_RESULT_CHARS}. Pure apart from the tools themselves; unit-tested.
 */
public final class ToolRegistry {

    /** A tool's answer past this many characters is cut, with a note on how to ask for less. */
    static final int MAX_RESULT_CHARS = 20_000;

    /** What a call produced: the text for the model, whether it worked, and the panel row's title. */
    public record Outcome(String text, boolean ok, String title) {}

    private final ObjectMapper m = new ObjectMapper();
    private final Map<String, Tool> tools = new LinkedHashMap<>();

    public ToolRegistry(List<Tool> tools) {
        for (Tool t : tools) {
            this.tools.put(t.name(), t);
        }
    }

    public List<Tool> tools() {
        return List.copyOf(tools.values());
    }

    public @Nullable Tool tool(String name) {
        return tools.get(name);
    }

    /** The {@code tools} array of a request. */
    public ArrayNode definitions() {
        ArrayNode a = m.createArrayNode();
        tools.values().forEach(t -> a.add(t.definition(m)));
        return a;
    }

    /** The parsed arguments, or null when they are not a JSON object (a blank string counts as {@code {}}). */
    @Nullable
    JsonNode parseArguments(String arguments) {
        if (arguments == null || arguments.isBlank()) {
            return m.createObjectNode();
        }
        try {
            JsonNode n = m.readTree(arguments);
            return n != null && n.isObject() ? n : null;
        } catch (Exception e) {
            return null;
        }
    }

    /** The panel title for a call, before it runs. */
    public String title(String name, String arguments) {
        Tool t = tools.get(name);
        JsonNode args = parseArguments(arguments);
        if (t == null || args == null) {
            return name;
        }
        try {
            return t.title(args);
        } catch (RuntimeException e) {
            return name;
        }
    }

    public Outcome call(String name, String arguments, Tool.Context ctx) {
        return call(name, arguments, ctx, null);
    }

    /**
     * Runs tool {@code name}, its result passed through {@code redactor} (when given) before it is capped, so the
     * cap never cuts a secret in two and leaves half of it for the redactor to miss. A result in which values were
     * hidden ends with {@link SecretRedactor#note}.
     */
    public Outcome call(String name, String arguments, Tool.Context ctx, @Nullable SecretRedactor redactor) {
        Outcome out = run(name, arguments, ctx, redactor);
        if (redactor == null || out.ok()) {
            return out; // a successful result was redacted before its cap
        }
        SecretRedactor.Result r = redactor.redact(out.text()); // a failure's message
        return r.hidden() == 0 ? out : new Outcome(r.text() + SecretRedactor.note(r.hidden()), out.ok(), out.title());
    }

    private Outcome run(String name, String arguments, Tool.Context ctx, @Nullable SecretRedactor redactor) {
        Tool t = tools.get(name);
        if (t == null) {
            String near = nearest(name);
            return new Outcome(
                    "There is no tool named \"" + name + "\"." + (near == null ? "" : " Did you mean " + near + "?")
                            + " The tools are: " + String.join(", ", tools.keySet()) + ".",
                    false,
                    name);
        }
        JsonNode args = parseArguments(arguments);
        if (args == null) {
            return new Outcome(
                    "The arguments are not a JSON object: " + clip(arguments, 300) + "\nExpected: " + schemaText(t),
                    false,
                    name);
        }
        String problem = argumentProblem(t, args);
        String title = title(name, arguments);
        if (problem != null) {
            return new Outcome(problem + "\nExpected: " + schemaText(t), false, title);
        }
        com.editora.agent.AgentLimits.Tool does = does(t);
        String limited =
                does == null ? null : com.editora.agent.AgentLimits.refusal(ctx.sessionId(), does, file(args, ctx));
        if (limited == null && "read".equals(t.kind())) { // C11: a file left out of its objective
            limited = com.editora.agent.AgentLimits.readRefusal(ctx.sessionId(), file(args, ctx));
        }
        if (limited != null) {
            return new Outcome(limited, false, title); // C9: before it runs or asks, in every mode
        }
        try {
            String text = t.run(args, ctx);
            if (redactor == null) {
                return new Outcome(cap(text), true, title);
            }
            SecretRedactor.Result r = redactor.redact(text);
            String capped = cap(r.text());
            return new Outcome(r.hidden() == 0 ? capped : capped + SecretRedactor.note(r.hidden()), true, title);
        } catch (Tool.Failure f) {
            return new Outcome(String.valueOf(f.getMessage()), false, title);
        } catch (RuntimeException e) {
            String why = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            return new Outcome(name + " failed: " + why, false, title);
        }
    }

    /** What {@code t} does, as a session's limits name it (C9); null for a tool they are not about. */
    static com.editora.agent.AgentLimits.@Nullable Tool does(Tool t) {
        return switch (t.name()) {
            case "breakpoints" -> null; // marks lines, changes no file
            case "start_session", "send_to_session" ->
                com.editora.agent.AgentLimits.Tool.RUN; // another agent, which these limits do not hold
            default -> com.editora.agent.AgentLimits.Tool.ofKind(t.kind());
        };
    }

    /** The file a call is of, by its {@code path}; null when it names none. */
    private static java.nio.file.@Nullable Path file(JsonNode args, Tool.Context ctx) {
        String path = args.path("path").asText("");
        try {
            return path.isBlank() ? null : ctx.root().resolve(path);
        } catch (java.nio.file.InvalidPathException e) {
            return null; // the tool says so itself
        }
    }

    /** A missing required field, an unknown one, or one of the wrong type; null when the arguments fit. */
    static @Nullable String argumentProblem(Tool t, JsonNode args) {
        for (Tool.Param p : t.params()) {
            JsonNode v = args.get(p.name());
            if (v == null || v.isNull()) {
                if (p.required()) {
                    return "Missing required argument \"" + p.name() + "\".";
                }
                continue;
            }
            boolean fits = switch (p.type()) {
                case "integer" -> (v.isIntegralNumber() && v.canConvertToInt()) || isIntText(v);
                case "boolean" ->
                    v.isBoolean() || (v.isTextual() && List.of("true", "false").contains(v.asText()));
                default -> v.isTextual() || v.isNumber();
            };
            if (!fits) {
                return "Argument \"" + p.name() + "\" must be a " + p.type() + ", not " + v + ".";
            }
        }
        var names = args.fieldNames();
        while (names.hasNext()) {
            String n = names.next();
            if (t.params().stream().noneMatch(p -> p.name().equals(n))) {
                return "Unknown argument \"" + n + "\".";
            }
        }
        return null;
    }

    private static boolean isIntText(JsonNode v) {
        return v.isTextual() && v.asText().strip().matches("-?\\d{1,9}");
    }

    private String schemaText(Tool t) {
        StringBuilder sb = new StringBuilder(t.name()).append('(');
        for (int i = 0; i < t.params().size(); i++) {
            Tool.Param p = t.params().get(i);
            sb.append(i == 0 ? "" : ", ")
                    .append(p.name())
                    .append(p.required() ? "" : "?")
                    .append(": ")
                    .append(p.type());
        }
        return sb.append(')').toString();
    }

    /** The tool name closest to {@code name} (case and separators ignored, then edit distance ≤ 3). */
    @Nullable
    String nearest(String name) {
        String key = squash(name);
        String best = null;
        int bestDistance = 4;
        for (String candidate : tools.keySet()) {
            String c = squash(candidate);
            if (c.equals(key) || c.contains(key) && key.length() >= 4) {
                return candidate;
            }
            int d = distance(c, key);
            if (d < bestDistance) {
                bestDistance = d;
                best = candidate;
            }
        }
        return best;
    }

    private static String squash(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private static int distance(String a, String b) {
        int[] prev = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            prev[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            int[] cur = new int[b.length() + 1];
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int sub = prev[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1);
                cur[j] = Math.min(sub, Math.min(prev[j] + 1, cur[j - 1] + 1));
            }
            prev = cur;
        }
        return prev[b.length()];
    }

    static String cap(String text) {
        if (text.length() <= MAX_RESULT_CHARS) {
            return text;
        }
        return text.substring(0, MAX_RESULT_CHARS) + "\n…(cut at " + MAX_RESULT_CHARS + " of " + text.length()
                + " characters: ask for a smaller part, such as a line range or one symbol)";
    }

    private static String clip(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }
}
