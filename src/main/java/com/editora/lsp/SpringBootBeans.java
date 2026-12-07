package com.editora.lsp;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.jspecify.annotations.Nullable;

/**
 * The Spring Boot server's index of a project's beans ({@code spring/index/beans}), read from the source without
 * running the app: each bean's name, type, stereotype and place, what it injects (its constructor parameters, fields
 * and setters) and the request mappings it declares; and which bean an injection is wired to, as Spring wires it, by
 * type. The index is asked by the server's name for the project, which {@code sts/spring-boot/bootProjectInfo} gives
 * for its folder. Pure.
 */
public final class SpringBootBeans {

    /** The request that answers with a project's beans: {@code {projectName}}. */
    public static final String REQUEST = "spring/index/beans";

    /** The command that answers with what the server knows of a project folder, its {@code name} among it. */
    public static final String PROJECT_INFO = "sts/spring-boot/bootProjectInfo";

    /**
     * The server's notification that its index of some projects changed: once its first index is done, after a Java
     * file is saved, after a file is created or deleted. Its {@code affectedProjects} are the projects' names as
     * {@link #PROJECT_INFO} gives them.
     */
    public static final String UPDATED = "spring/index/updated";

    /** What kind of bean it is, from its stereotype annotation: the first that applies, in this order. */
    public enum Stereotype {
        /** {@code @Controller}, {@code @RestController}: it answers web requests. */
        CONTROLLER,
        /** {@code @Repository}, or a Spring Data repository interface: it stores and finds data. */
        REPOSITORY,
        /** {@code @Service}. */
        SERVICE,
        /** {@code @Configuration}, {@code @SpringBootApplication}: it declares beans and settings. */
        CONFIGURATION,
        /** Any other bean ({@code @Component}, a {@code @Bean} method's). */
        COMPONENT
    }

    /** Something a bean injects: the field, parameter or setter's name, its declared type, and its 0-based line. */
    public record Injection(String name, String type, int line) {}

    /**
     * A request mapping a bean declares: its HTTP methods (none: any), its path, the handler method's signature
     * ({@code com.example.OrderController.get(java.lang.Long) : Order}), and its 0-based line.
     */
    public record Endpoint(List<String> methods, String path, String handler, int line) {
        public Endpoint {
            methods = List.copyOf(methods);
        }

        /** {@code GET /orders/{id}}; {@code * /x} for any method. */
        public String label() {
            return (methods.isEmpty() ? "*" : String.join(",", methods)) + " " + path;
        }
    }

    /**
     * A bean: its name, its type (fully qualified), its stereotype, where it is declared (the file, or null when not
     * a file on disk; a 0-based line and column), the types it can be injected as besides its own, whether it is an
     * interface (a Spring Data repository), what it injects, and the request mappings it declares.
     */
    public record Bean(
            String name,
            String type,
            Stereotype stereotype,
            @Nullable Path file,
            int line,
            int character,
            List<String> supertypes,
            boolean isInterface,
            List<Injection> injections,
            List<Endpoint> endpoints) {
        public Bean {
            supertypes = List.copyOf(supertypes);
            injections = List.copyOf(injections);
            endpoints = List.copyOf(endpoints);
        }

        /** Whether an injection of {@code wanted} (generic arguments ignored) can be given this bean. */
        public boolean provides(String wanted) {
            String raw = raw(wanted);
            return !raw.isEmpty()
                    && (raw.equals(raw(type)) || supertypes.stream().anyMatch(s -> raw.equals(raw(s))));
        }

        /** The type's simple name: {@code com.example.OrderService} → {@code OrderService}. */
        public String simpleType() {
            return simpleName(type);
        }
    }

    /** One wire of the application: bean {@code from} injects {@code to} at {@code at}. */
    public record Wire(Bean from, Injection at, Bean to) {}

    private SpringBootBeans() {}

    /** {@link #REQUEST}'s parameter for the server's project {@code projectName}. */
    public static JsonObject params(String projectName) {
        JsonObject params = new JsonObject();
        params.addProperty("projectName", projectName);
        return params;
    }

    /** {@link #PROJECT_INFO}'s arguments for the project folder at {@code uri}. */
    public static List<Object> projectInfoArguments(String uri) {
        return List.of(uri);
    }

    /** The names of the projects {@link #UPDATED}'s {@code params} says changed; none when it names none. */
    public static Set<String> affectedProjects(@Nullable Object params) {
        JsonElement json = json(params);
        JsonElement names =
                json != null && json.isJsonObject() ? json.getAsJsonObject().get("affectedProjects") : null;
        if (names == null || !names.isJsonArray()) {
            return Set.of();
        }
        Set<String> out = new java.util.LinkedHashSet<>();
        for (JsonElement name : names.getAsJsonArray()) {
            if (name != null
                    && name.isJsonPrimitive()
                    && name.getAsJsonPrimitive().isString()
                    && !name.getAsString().isBlank()) {
                out.add(name.getAsString());
            }
        }
        return Set.copyOf(out);
    }

    /** The server's name for the project in {@link #PROJECT_INFO}'s answer, or null when it knows none. */
    public static @Nullable String projectName(@Nullable Object answer) {
        JsonElement json = json(answer);
        String name = json != null && json.isJsonObject() ? string(json.getAsJsonObject(), "name") : null;
        return name == null || name.isBlank() ? null : name;
    }

    /**
     * The beans in {@link #REQUEST}'s answer, in its order. Anything else is none; a bean without a name or type is
     * left out.
     */
    public static List<Bean> parse(@Nullable Object answer) {
        JsonElement json = json(answer);
        List<Bean> out = new ArrayList<>();
        if (json == null || !json.isJsonArray()) {
            return out;
        }
        for (JsonElement e : json.getAsJsonArray()) {
            Bean b = e.isJsonObject() ? bean(e.getAsJsonObject()) : null;
            if (b != null) {
                out.add(b);
            }
        }
        return out;
    }

    /** The beans an injection of {@code type} can be given, in the index's order. */
    public static List<Bean> candidates(List<Bean> beans, String type) {
        return beans.stream().filter(b -> b.provides(type)).toList();
    }

    /**
     * Every wire between the beans: each injection given each bean it can be given, a bean never wired to itself.
     * An injection no bean provides (a {@code @Value}, a bean Spring Boot configures itself, or a missing one) has
     * none.
     */
    public static List<Wire> wires(List<Bean> beans) {
        List<Wire> out = new ArrayList<>();
        for (Bean from : beans) {
            for (Injection at : from.injections()) {
                for (Bean to : candidates(beans, at.type())) {
                    if (to != from) {
                        out.add(new Wire(from, at, to));
                    }
                }
            }
        }
        return out;
    }

    /** {@code com.example.Repo<Order>} → {@code com.example.Repo}. */
    static String raw(String type) {
        int lt = type.indexOf('<');
        return (lt < 0 ? type : type.substring(0, lt)).strip();
    }

    /** {@code com.example.Repo<Order>} → {@code Repo}; a nested {@code Outer$Inner} → {@code Inner}. */
    public static String simpleName(String type) {
        String raw = raw(type);
        int cut = Math.max(raw.lastIndexOf('.'), raw.lastIndexOf('$'));
        return cut < 0 ? raw : raw.substring(cut + 1);
    }

    /** Stereotype annotations, by simple name, with Spring Data's repository roots. */
    private static final Set<String> CONTROLLER = Set.of("Controller", "RestController");

    private static final String DATA_PACKAGE = "org.springframework.data.";

    private static @Nullable Bean bean(JsonObject json) {
        String name = string(json, "name");
        String type = string(json, "type");
        if (name == null || name.isBlank() || type == null || type.isBlank()) {
            return null;
        }
        JsonObject location = object(json, "location");
        String uri = location == null ? null : string(location, "uri");
        Path file = uri == null || !uri.startsWith("file:") ? null : DocumentUris.toPath(uri);
        JsonObject start = location == null ? null : object(object(location, "range"), "start");
        List<String> annotations = new ArrayList<>();
        for (JsonElement a : array(json, "annotations")) {
            String n = a.isJsonObject() ? string(a.getAsJsonObject(), "annotationName") : null;
            if (n != null) {
                annotations.add(n);
            }
        }
        List<String> supertypes = new ArrayList<>();
        for (JsonElement s : array(json, "supertypes")) {
            if (s.isJsonPrimitive()) {
                supertypes.add(s.getAsString());
            }
        }
        boolean isInterface = bool(json, "isInterface");
        boolean configuration = bool(json, "isConfiguration");
        List<Injection> injections = new ArrayList<>();
        for (JsonElement i : array(json, "injectionPoints")) {
            JsonObject ij = i.isJsonObject() ? i.getAsJsonObject() : null;
            String iname = ij == null ? null : string(ij, "name");
            String itype = ij == null ? null : string(ij, "type");
            if (iname != null && itype != null) {
                JsonObject at = object(object(object(ij, "location"), "range"), "start");
                injections.add(new Injection(iname, itype, at == null ? 0 : integer(at, "line")));
            }
        }
        List<Endpoint> endpoints = new ArrayList<>();
        endpoints(array(json, "children"), endpoints);
        return new Bean(
                name,
                type,
                stereotype(annotations, supertypes, isInterface, configuration),
                file,
                start == null ? 0 : integer(start, "line"),
                start == null ? 0 : integer(start, "character"),
                supertypes,
                isInterface,
                injections,
                endpoints);
    }

    /** The request mappings among a bean's children, at any depth. */
    private static void endpoints(JsonArray children, List<Endpoint> out) {
        for (JsonElement c : children) {
            if (!c.isJsonObject()) {
                continue;
            }
            JsonObject child = c.getAsJsonObject();
            String path = string(child, "path");
            if (path != null) {
                List<String> methods = new ArrayList<>();
                for (JsonElement m : array(child, "httpMethods")) {
                    if (m.isJsonPrimitive() && !m.getAsString().isBlank()) {
                        methods.add(m.getAsString());
                    }
                }
                String handler = string(child, "methodSignature");
                JsonObject start = object(object(child, "range"), "start");
                out.add(new Endpoint(
                        methods,
                        path.isEmpty() ? "/" : path,
                        handler == null ? "" : handler,
                        start == null ? 0 : integer(start, "line")));
            }
            endpoints(array(child, "children"), out);
        }
    }

    static Stereotype stereotype(
            List<String> annotations, List<String> supertypes, boolean isInterface, boolean configuration) {
        if (annotations.stream().anyMatch(CONTROLLER::contains)) {
            return Stereotype.CONTROLLER;
        }
        if (annotations.contains("Repository")
                || isInterface && supertypes.stream().anyMatch(s -> s.startsWith(DATA_PACKAGE))) {
            return Stereotype.REPOSITORY;
        }
        if (annotations.contains("Service")) {
            return Stereotype.SERVICE;
        }
        if (configuration || annotations.contains("Configuration")) {
            return Stereotype.CONFIGURATION;
        }
        return Stereotype.COMPONENT;
    }

    private static @Nullable JsonElement json(@Nullable Object answer) {
        return answer instanceof JsonElement e ? e : answer == null ? null : new Gson().toJsonTree(answer);
    }

    private static JsonArray array(@Nullable JsonObject json, String key) {
        return json != null && json.has(key) && json.get(key).isJsonArray()
                ? json.getAsJsonArray(key)
                : new JsonArray();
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

    private static boolean bool(JsonObject json, String key) {
        return json.has(key) && json.get(key).isJsonPrimitive() && json.get(key).getAsBoolean();
    }
}
