package com.editora.lsp;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.jspecify.annotations.Nullable;

/**
 * Live data from a running Spring Boot app, as the Spring Boot server reads it over JMX: the commands that find the
 * app among the local JVMs, connect to it and ask it for an endpoint, and what their answers mean as plain rows. The
 * app must run with the actuator and the options {@code build.SpringBootRun} adds. Pure.
 */
public final class SpringBootLive {

    /** Lists the local JVMs the server sees, each {@code {processKey, label, projectName}}. */
    public static final String LIST = "sts/livedata/listProcesses";

    /** Connects to one, by its process key (a local app's pid). */
    public static final String CONNECT = "sts/livedata/connect";

    /** Disconnects from one. */
    public static final String DISCONNECT = "sts/livedata/disconnect";

    /** Reads one endpoint of a connected app. */
    public static final String GET = "sts/livedata/get";

    /** The endpoints the Running app view shows, in its order. */
    public enum Endpoint {
        MAPPINGS("mappings"),
        BEANS("beans"),
        PROPERTIES("properties");

        /** The endpoint's name in the {@link #GET} command. */
        public final String id;

        Endpoint(String id) {
            this.id = id;
        }
    }

    private SpringBootLive() {}

    /** The argument that names the app {@code pid} to the server: {@code {processKey: "<pid>"}}. */
    public static List<Object> process(long pid) {
        JsonObject args = new JsonObject();
        args.addProperty("processKey", Long.toString(pid));
        return List.of(args);
    }

    /** The argument of {@link #GET}: the app and the endpoint. */
    public static List<Object> get(long pid, Endpoint endpoint) {
        JsonObject args = new JsonObject();
        args.addProperty("processKey", Long.toString(pid));
        args.addProperty("endpoint", endpoint.id);
        return List.of(args);
    }

    /** Whether the server's process list ({@link #LIST}'s answer) has the app {@code pid}. */
    public static boolean lists(@Nullable Object answer, long pid) {
        JsonElement json = json(answer);
        if (json == null || !json.isJsonArray()) {
            return false;
        }
        for (JsonElement e : json.getAsJsonArray()) {
            if (e.isJsonObject() && Long.toString(pid).equals(string(e.getAsJsonObject(), "processKey"))) {
                return true;
            }
        }
        return false;
    }

    /** A request mapping of the running app: its methods (empty: any), its paths, and the method that handles it. */
    public record Mapping(List<String> methods, List<String> paths, String handler) {
        public Mapping {
            methods = List.copyOf(methods);
            paths = List.copyOf(paths);
        }

        /** {@code GET /orders/{id}  →  OrderController#get(Long)}, as the view lists it (and a screen reader says it). */
        public String label() {
            String m = methods.isEmpty() ? "*" : String.join(",", methods);
            return m + " " + target();
        }

        /** {@code /orders/{id}  →  OrderController#get(Long)}: the row's text after its method badges. */
        public String target() {
            return String.join(", ", paths) + "  →  " + handler;
        }
    }

    /** {@code {GET [/greeting]}}, {@code {GET [/actuator], produces [...]}}, {@code { [/a, /b]}}. */
    private static final Pattern PREDICATE = Pattern.compile("\\{\\s*([A-Z, ]*?)\\s*\\[([^\\]]*)\\]");

    /**
     * The running app's request mappings ({@code mappings}'s answer): the app's own first, then Spring's (such as
     * {@code /error}), then the actuator's, each sorted by path.
     */
    public static List<Mapping> mappings(@Nullable Object answer) {
        JsonElement json = json(answer);
        List<Ranked> out = new ArrayList<>();
        if (json == null || !json.isJsonArray()) {
            return List.of();
        }
        for (JsonElement e : json.getAsJsonArray()) {
            JsonObject map = e.isJsonObject() ? object(object(e.getAsJsonObject(), "data"), "map") : null;
            String predicate = map == null ? null : string(map, "predicate");
            Matcher m = predicate == null ? null : PREDICATE.matcher(predicate);
            if (map == null || m == null || !m.find()) {
                continue;
            }
            List<String> methods = new ArrayList<>();
            for (String method : m.group(1).split("[,\\s]+")) {
                if (!method.isBlank()) {
                    methods.add(method.toUpperCase(Locale.ROOT));
                }
            }
            List<String> paths = new ArrayList<>();
            for (String path : m.group(2).split(",")) {
                if (!path.isBlank()) {
                    paths.add(path.strip());
                }
            }
            String handler = string(map, "handler");
            String raw = handler == null ? "" : handler;
            int rank = paths.stream().anyMatch(p -> p.startsWith("/actuator")) || raw.startsWith("Actuator")
                    ? 2
                    : raw.startsWith("org.springframework.") ? 1 : 0;
            out.add(new Ranked(rank, new Mapping(methods, paths, shortHandler(raw))));
        }
        out.sort((a, b) -> a.rank() != b.rank()
                ? Integer.compare(a.rank(), b.rank())
                : String.join(",", a.mapping().paths())
                        .compareTo(String.join(",", b.mapping().paths())));
        return out.stream().map(Ranked::mapping).toList();
    }

    /** A mapping and where it sorts: the app's own (0), Spring's (1), the actuator's (2). */
    private record Ranked(int rank, Mapping mapping) {}

    /** {@code com.example.shop.OrderController#get(Long)} → {@code OrderController#get(Long)}. */
    static String shortHandler(String handler) {
        int hash = handler.indexOf('#');
        String type = hash < 0 ? handler : handler.substring(0, hash);
        int dot = type.lastIndexOf('.');
        return dot < 0 || type.contains(" ") ? handler : handler.substring(dot + 1);
    }

    /** The running app's bean names ({@code beans}'s answer), sorted, the app's own (no dots) first. */
    public static List<String> beans(@Nullable Object answer) {
        JsonElement json = json(answer);
        List<String> out = new ArrayList<>();
        if (json == null || !json.isJsonArray()) {
            return out;
        }
        for (JsonElement e : json.getAsJsonArray()) {
            if (e.isJsonPrimitive()) {
                out.add(e.getAsString());
            }
        }
        out.sort((a, b) -> {
            boolean ad = a.contains(".");
            boolean bd = b.contains(".");
            return ad != bd ? Boolean.compare(ad, bd) : a.compareToIgnoreCase(b);
        });
        return out;
    }

    /** One property of the running app's environment: where it comes from, its name, its value (masked or not). */
    public record Property(String source, String name, String value) {
        /** {@code server.port = 8080   (application.properties)}, as the view lists it. */
        public String label() {
            return name + " = " + value + "   (" + source + ")";
        }
    }

    /** The running app's environment ({@code properties}'s answer), source by source, in the app's own order. */
    public static List<Property> properties(@Nullable Object answer) {
        JsonElement json = json(answer);
        List<Property> out = new ArrayList<>();
        JsonArray sources = json != null
                        && json.isJsonObject()
                        && json.getAsJsonObject().has("sources")
                        && json.getAsJsonObject().get("sources").isJsonArray()
                ? json.getAsJsonObject().getAsJsonArray("sources")
                : new JsonArray();
        for (JsonElement s : sources) {
            if (!s.isJsonObject()
                    || !s.getAsJsonObject().has("properties")
                    || !s.getAsJsonObject().get("properties").isJsonArray()) {
                continue;
            }
            String sourceName = string(s.getAsJsonObject(), "sourceName");
            for (JsonElement p : s.getAsJsonObject().getAsJsonArray("properties")) {
                if (!p.isJsonObject()) {
                    continue;
                }
                String name = string(p.getAsJsonObject(), "property");
                String value = string(p.getAsJsonObject(), "value");
                if (name != null) {
                    out.add(new Property(sourceName == null ? "" : sourceName, name, value == null ? "" : value));
                }
            }
        }
        return out;
    }

    private static @Nullable JsonElement json(@Nullable Object answer) {
        return answer instanceof JsonElement e ? e : answer == null ? null : new Gson().toJsonTree(answer);
    }

    private static @Nullable JsonObject object(@Nullable JsonObject json, String key) {
        return json != null && json.has(key) && json.get(key).isJsonObject() ? json.getAsJsonObject(key) : null;
    }

    private static @Nullable String string(JsonObject json, String key) {
        return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsString() : null;
    }
}
