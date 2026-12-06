package com.editora.lsp;

import java.nio.file.Path;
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
 * The Spring Boot server's view of a project ({@code sts/spring-boot/structure}), read into a plain tree: project,
 * package, then its groups (Request Mappings, Configuration classes, Controllers, Services, …) and their elements,
 * each with the place in the source it stands for. Also turns a request mapping's label ({@code @/orders/{id} --
 * GET}) into the request the HTTP Client sends. Pure.
 */
public final class SpringBootStructure {

    /** The command that answers with the project's structure. */
    public static final String COMMAND = "sts/spring-boot/structure";

    /** The structure command's argument: index the project again first (its metadata may have changed). */
    public static List<Object> arguments() {
        JsonObject args = new JsonObject();
        args.addProperty("updateMetadata", true);
        return List.of(args);
    }

    /**
     * One node of the tree: what it is called, the server's icon name for it ({@code project}, {@code library},
     * {@code globe}, {@code symbol-class}, {@code symbol-method}, …), the source it stands for (a file URI and a
     * 0-based line and column, or none for a project, package or group), and its children.
     */
    public record Node(String text, String icon, @Nullable String uri, int line, int character, List<Node> children) {
        public Node {
            children = List.copyOf(children);
        }

        /** The file this node stands for, or null when it stands for none (or not a file on disk). */
        public @Nullable Path file() {
            return uri == null || !uri.startsWith("file:") ? null : DocumentUris.toPath(uri);
        }

        /** Whether this node is a request mapping ({@code @/path -- METHOD}). */
        public boolean isMapping() {
            return Mapping.parse(text) != null;
        }
    }

    private SpringBootStructure() {}

    /**
     * The tree in the server's answer: a JSON array of nodes, each {@code {attributes: {text, icon, location: {uri,
     * range}}, children: [...]}}. Anything else (no answer, an error's null) is an empty tree. A node with no text is
     * left out with its children.
     */
    public static List<Node> parse(@Nullable Object result) {
        JsonElement json = result instanceof JsonElement e ? e : result == null ? null : new Gson().toJsonTree(result);
        if (json == null || !json.isJsonArray()) {
            return List.of();
        }
        return nodes(json.getAsJsonArray());
    }

    private static List<Node> nodes(JsonArray array) {
        List<Node> out = new ArrayList<>();
        for (JsonElement e : array) {
            Node n = e.isJsonObject() ? node(e.getAsJsonObject()) : null;
            if (n != null) {
                out.add(n);
            }
        }
        return out;
    }

    private static @Nullable Node node(JsonObject json) {
        JsonObject attributes = object(json, "attributes");
        if (attributes == null) {
            return null;
        }
        String text = string(attributes, "text");
        if (text == null || text.isBlank()) {
            return null;
        }
        String icon = string(attributes, "icon");
        JsonObject location = object(attributes, "location");
        String uri = location == null ? null : string(location, "uri");
        int line = 0;
        int character = 0;
        JsonObject start = location == null ? null : object(object(location, "range"), "start");
        if (start != null) {
            line = integer(start, "line");
            character = integer(start, "character");
        }
        JsonArray children = json.has("children") && json.get("children").isJsonArray()
                ? json.getAsJsonArray("children")
                : new JsonArray();
        return new Node(text, icon == null ? "" : icon, uri, line, character, nodes(children));
    }

    private static @Nullable JsonObject object(@Nullable JsonObject json, String key) {
        return json != null && json.has(key) && json.get(key).isJsonObject() ? json.getAsJsonObject(key) : null;
    }

    private static @Nullable String string(JsonObject json, String key) {
        return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsString() : null;
    }

    private static int integer(JsonObject json, String key) {
        return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsInt() : 0;
    }

    /** A request mapping: its path and the HTTP methods it answers (none listed means any). */
    public record Mapping(String path, List<String> methods) {

        /** {@code @/orders/{id} -- GET}, {@code @/ -- GET,POST}, {@code @/health}: Spring's mapping labels. */
        private static final Pattern LABEL = Pattern.compile("@(/\\S*)(?:\\s+--\\s+(.+))?");

        /** The mapping a label names, or null when it is not a mapping's. */
        public static @Nullable Mapping parse(@Nullable String label) {
            Matcher m = label == null ? null : LABEL.matcher(label.strip());
            if (m == null || !m.matches()) {
                return null;
            }
            List<String> methods = new ArrayList<>();
            if (m.group(2) != null) {
                for (String method : m.group(2).split("[,\\s]+")) {
                    if (method.matches("[A-Za-z]+")) {
                        methods.add(method.toUpperCase(Locale.ROOT));
                    }
                }
            }
            return new Mapping(m.group(1), methods);
        }

        /**
         * The HTTP Client request for this mapping on {@code baseUrl} ({@code http://localhost:8080}): its first method
         * (GET when it lists none) and URL, with a JSON body to fill in for a method that sends one. Path variables
         * ({@code {id}}) are left for the user, as the HTTP Client reads {@code {{…}}} only.
         */
        public String httpRequest(String baseUrl) {
            String method = methods.isEmpty() ? "GET" : methods.get(0);
            String base = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
            String request = method + " " + base + path;
            if (method.equals("POST") || method.equals("PUT") || method.equals("PATCH")) {
                request += "\nContent-Type: application/json\n\n{\n}";
            }
            return request;
        }
    }
}
