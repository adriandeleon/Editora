package com.editora.packaging;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.WildcardType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.sun.jna.Library;
import com.sun.jna.Structure;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Keeps the native image's metadata for Editora's own classes in step with the code.
 *
 * <p>GraalVM's closed world has no reflection on a class nobody registered, so a config store Jackson binds or a
 * JNA interface that is missing from the metadata ends the native app at start. Listed by hand, the metadata fell a
 * dozen stores behind while nothing failed (the native image is not built in CI). This reads the classes out of the
 * source instead: every type given to Jackson to read or merge into, with all the app types inside it, and every
 * interface given to {@code Native.load} or wrapped in a proxy, the Settings pages whose controls are found by reflection,
 * and the C signatures the Linux and macOS bindings call.
 *
 * <p>After adding a store or a binding, write the file again and commit it:
 *
 * <pre>
 *   mvn test -Dtest=NativeMetadataTest -Deditora.writeNativeMetadata=true
 * </pre>
 */
@Tag("guard")
class NativeMetadataTest {

    private static final Path REPO = Path.of(System.getProperty("user.dir"));
    private static final Path MAIN = REPO.resolve("src/main/java");
    private static final Path FILE =
            REPO.resolve("src/native/resources/META-INF/native-image/com.editora/generated/reachability-metadata.json");

    /** {@code readVersioned(file, mapper, new Store(), …)} and the private {@code read(file, new Store(), SCHEMA)}s. */
    private static final Pattern STORE = Pattern.compile("new ([A-Z][\\w.]*)\\(\\),\\s*ConfigSchema\\.");

    private static final Pattern BOUND =
            Pattern.compile("(?:readValue|treeToValue|convertValue|readerFor)\\([^;]*?\\b([A-Z][\\w.]*)\\.class\\)");

    private static final Pattern UPDATED = Pattern.compile("readerForUpdating\\(new ([A-Z][\\w.]*)\\(");

    private static final Pattern NATIVE = Pattern.compile("Native\\.load\\([^;]*?\\b([A-Z]\\w*)\\.class\\)");

    /** The listener types {@code DebugCoordinator} wraps in a proxy. */
    private static final Pattern PROXIED = Pattern.compile("inSessionProxy\\(\\s*([A-Z][\\w.]*)\\.class");

    /**
     * A C signature; one held in a constant ({@code HANDLER = FunctionDescriptor.of(…)}) or given to
     * {@code upcallStub} is a callback's.
     */
    private static final Pattern DESCRIPTOR = Pattern.compile(
            "(?<callback>[A-Z]+ = |upcallStub\\(\\w+, )?FunctionDescriptor\\.of(?<void>Void)?\\((?<types>[^)]*)\\)"
                    + "(?:,\\s*Linker\\.Option\\.firstVariadicArg\\((?<variadic>\\d+)\\))?");

    /** The names the Linux and macOS bindings give their C types, as the metadata writes those types. */
    private static final Map<String, String> C_TYPES = Map.ofEntries(
            Map.entry("PTR", "void*"),
            Map.entry("INT", "jint"),
            Map.entry("i", "jint"),
            Map.entry("LONG", "jlong"),
            Map.entry("l", "jlong"),
            Map.entry("CHAR", "jbyte"),
            Map.entry("JAVA_BYTE", "jbyte"),
            Map.entry("P", "void*"),
            Map.entry("ptr", "void*"),
            Map.entry("ADDRESS", "void*"),
            Map.entry("u32", "jint"),
            Map.entry("JAVA_INT", "jint"),
            Map.entry("JAVA_LONG", "jlong"),
            Map.entry("JAVA_DOUBLE", "jdouble"),
            Map.entry("NSSIZE", "struct(jdouble,jdouble)"));

    /** Types Jackson only ever writes: no call names their class, so the patterns above cannot see them. */
    private static final List<String> WRITTEN_ONLY = List.of("com.editora.config.HistoryStore$Snapshot");

    @Test
    void theMetadataNamesEveryClassTheAppReflectsOn() throws Exception {
        String expected = generate();
        if (Boolean.getBoolean("editora.writeNativeMetadata")) {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, expected);
        }
        assertEquals(
                expected,
                Files.exists(FILE) ? Files.readString(FILE).replace("\r\n", "\n") : "",
                "a class that Jackson or JNA reflects on was added or removed; run"
                        + " mvn test -Dtest=NativeMetadataTest -Deditora.writeNativeMetadata=true and commit the file");
    }

    /** The scan is a set of patterns over the source: a rename that stops one matching must not pass as "no classes". */
    @Test
    void theScanFindsStoresOfEveryKind() throws Exception {
        String metadata = generate();
        for (String name : List.of(
                "com.editora.config.Settings", // read(file, new Settings(), ConfigSchema.SETTINGS)
                "com.editora.config.RecentFiles$Stored", // a nested store
                "com.editora.config.HistoryStore$Limits", // a record inside a store
                "com.editora.plugin.PluginManifest", // readValue(in, PluginManifest.class)
                "com.editora.snippet.UserSnippetFile$Reader", // @JsonDeserialize(using = …)
                "com.editora.ui.SettingsAiPages", // SettingsWindow.controlOwners()
                "com.editora.ui.DebugPanel$Actions", // inSessionProxy(DebugPanel.Actions.class, …)
                "com.editora.secrets.LinuxSecretServiceStore$GLib", // Native.load("glib-2.0", GLib.class)
                "com.editora.secrets.MacKeychainStore$Security")) {
            assertTrue(metadata.contains('"' + name + '"'), name);
        }
    }

    private static String generate() throws Exception {
        Map<String, Class<?>> bound = new TreeMap<>();
        Map<String, Class<?>> libraries = new TreeMap<>();
        Map<String, Class<?>> structures = new TreeMap<>();
        Map<String, String> proxied = new TreeMap<>(); // by interface: the class that makes the proxy
        for (String written : WRITTEN_ONLY) {
            addWithContents(Class.forName(written, false, NativeMetadataTest.class.getClassLoader()), bound);
        }
        for (Path file : sources()) {
            String source = Files.readString(file);
            for (Pattern pattern : List.of(STORE, BOUND, UPDATED)) {
                for (Class<?> type : named(pattern, source, file)) {
                    addWithContents(type, bound);
                }
            }
            for (Class<?> type : named(PROXIED, source, file)) {
                proxied.put(type.getName(), className(file));
            }
            for (Class<?> type : named(NATIVE, source, file)) {
                assertTrue(Library.class.isAssignableFrom(type), type + " is not a JNA library");
                libraries.put(type.getName(), type);
                for (Class<?> nested : type.getNestHost().getDeclaredClasses()) {
                    if (Structure.class.isAssignableFrom(nested)) {
                        structures.put(nested.getName(), nested);
                    }
                }
            }
        }
        List<Map<String, Object>> reflection = new ArrayList<>();
        for (String name : bound.keySet()) {
            Map<String, Object> entry = entry("com.fasterxml.jackson.databind.ObjectMapper", name);
            entry.put("allDeclaredConstructors", true);
            entry.put("allPublicMethods", true);
            entry.put("allDeclaredFields", true);
            reflection.add(entry);
        }
        for (String name : settingsControlOwners()) {
            Map<String, Object> entry = entry("com.editora.ui.SettingsWindow", name);
            entry.put("allDeclaredFields", true);
            reflection.add(entry);
        }
        for (Map.Entry<String, Class<?>> library : libraries.entrySet()) {
            String host = library.getValue().getNestHost().getName();
            reflection.add(entry(host, Map.of("proxy", List.of(library.getKey()))));
            Map<String, Object> methods = entry(host, library.getKey());
            methods.put("allPublicMethods", true);
            reflection.add(methods);
        }
        for (Map.Entry<String, String> proxy : proxied.entrySet()) {
            reflection.add(entry(proxy.getValue(), Map.of("proxy", List.of(proxy.getKey()))));
            Map<String, Object> methods = entry(proxy.getValue(), proxy.getKey());
            methods.put("allPublicMethods", true);
            reflection.add(methods);
        }
        for (Map.Entry<String, Class<?>> structure : structures.entrySet()) {
            String host = structure.getValue().getNestHost().getName();
            Map<String, Object> entry = entry(host, structure.getKey());
            entry.put("allDeclaredConstructors", true);
            entry.put("allDeclaredFields", true);
            reflection.add(entry);
            reflection.add(entry(host, structure.getKey() + "[]")); // a Structure[] field is made reflectively
        }
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("reflection", reflection);
        metadata.put("foreign", foreignCalls());
        return new ObjectMapper()
                        .enable(SerializationFeature.INDENT_OUTPUT)
                        .writeValueAsString(metadata)
                        .replace("\r\n", "\n")
                + "\n";
    }

    /**
     * The signatures of the C functions the Linux and macOS bindings call, and of the callbacks they pass. The Windows
     * ones are not covered: nobody has built and run that image with them.
     */
    private static Map<String, Object> foreignCalls() throws IOException {
        Map<String, Object> downcalls = new TreeMap<>();
        Map<String, Object> upcalls = new TreeMap<>();
        for (Path file : sources()) {
            String name = file.getFileName().toString();
            String source = Files.readString(file);
            boolean covered = name.startsWith("Linux") || name.equals("SdBus.java") || name.startsWith("Mac");
            if (!covered || !source.contains("FunctionDescriptor.")) {
                continue;
            }
            Matcher call = DESCRIPTOR.matcher(source);
            while (call.find()) {
                List<String> types = new ArrayList<>();
                for (String argument : call.group("types").split(",")) {
                    String type = C_TYPES.get(argument.strip().replaceFirst("^.*\\.", ""));
                    assertTrue(type != null, name + ": unknown C type " + argument.strip() + "; add it to C_TYPES");
                    types.add(type);
                }
                boolean returnsVoid = call.group("void") != null;
                Map<String, Object> signature = new LinkedHashMap<>();
                signature.put("returnType", returnsVoid ? "void" : types.removeFirst());
                signature.put("parameterTypes", types);
                if (call.group("variadic") != null) {
                    signature.put("options", Map.of("firstVariadicArg", Integer.valueOf(call.group("variadic"))));
                }
                (call.group("callback") != null ? upcalls : downcalls).put(signature.toString(), signature);
            }
        }
        Map<String, Object> foreign = new LinkedHashMap<>();
        foreign.put("downcalls", List.copyOf(downcalls.values()));
        foreign.put("upcalls", List.copyOf(upcalls.values()));
        return foreign;
    }

    /** The Settings window and its page classes: {@code SettingsModified} finds their controls by reflection. */
    private static Set<String> settingsControlOwners() throws Exception {
        Class<?> window =
                Class.forName("com.editora.ui.SettingsWindow", false, NativeMetadataTest.class.getClassLoader());
        Matcher owners = Pattern.compile("List<Object> controlOwners\\(\\) \\{\\s*return List\\.of\\(([^)]*)\\);")
                .matcher(Files.readString(MAIN.resolve("com/editora/ui/SettingsWindow.java")));
        assertTrue(owners.find(), "SettingsWindow.controlOwners() has changed shape: update this scan");
        Set<String> names = new TreeSet<>();
        for (String owner : owners.group(1).split(",")) {
            String field = owner.strip();
            names.add(
                    field.equals("this")
                            ? window.getName()
                            : window.getDeclaredField(field).getType().getName());
        }
        return names;
    }

    private static Map<String, Object> entry(String reached, Object type) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("condition", Map.of("typeReached", reached));
        entry.put("type", type);
        return entry;
    }

    private static List<Path> sources() throws IOException {
        try (Stream<Path> files = Files.walk(MAIN)) {
            return files.filter(f -> f.toString().endsWith(".java")).sorted().toList();
        }
    }

    private static String className(Path file) {
        String path = MAIN.relativize(file).toString().replace('\\', '/').replace('/', '.');
        return path.substring(0, path.length() - ".java".length());
    }

    /** The app classes {@code pattern} names in {@code source}; one from a library or the JDK is left out. */
    private static List<Class<?>> named(Pattern pattern, String source, Path file) {
        TreeSet<String> names = new TreeSet<>();
        Matcher match = pattern.matcher(source);
        while (match.find()) {
            names.add(match.group(1));
        }
        String outer = className(file);
        List<Class<?>> found = new ArrayList<>();
        for (String name : names) {
            Class<?> type = resolve(name, outer, source);
            if (type != null) {
                found.add(type);
            }
        }
        return found;
    }

    /** {@code name} as {@code outer}'s source sees it: nested in it, imported, or in its package. */
    private static @Nullable Class<?> resolve(String name, String outer, String source) {
        String binary = name.replace('.', '$');
        int dot = binary.indexOf('$');
        String first = dot < 0 ? binary : binary.substring(0, dot);
        List<String> candidates = new ArrayList<>(List.of(outer + "$" + binary));
        Matcher imported = Pattern.compile("import (com\\.editora\\.[\\w.]+)\\." + first + ";")
                .matcher(source);
        if (imported.find()) {
            String owner = imported.group(1);
            boolean nested = Character.isUpperCase(owner.charAt(owner.lastIndexOf('.') + 1));
            candidates.add(owner + (nested ? "$" : ".") + binary);
        }
        candidates.add(outer.substring(0, outer.lastIndexOf('.') + 1) + binary);
        for (String candidate : candidates) {
            try {
                return Class.forName(candidate, false, NativeMetadataTest.class.getClassLoader());
            } catch (ClassNotFoundException e) {
                // the next place
            }
        }
        return null;
    }

    /** Adds {@code type} and the app types Jackson meets inside it: its superclass, fields and getters. */
    private static void addWithContents(Type type, Map<String, Class<?>> into) {
        switch (type) {
            case ParameterizedType generic -> {
                addWithContents(generic.getRawType(), into);
                for (Type argument : generic.getActualTypeArguments()) {
                    addWithContents(argument, into);
                }
            }
            case WildcardType wildcard -> addWithContents(wildcard.getUpperBounds()[0], into);
            case GenericArrayType array -> addWithContents(array.getGenericComponentType(), into);
            case Class<?> c when c.isArray() -> addWithContents(c.getComponentType(), into);
            case Class<?> c
            when c.getName().startsWith("com.editora.") && into.putIfAbsent(c.getName(), c) == null -> {
                JsonDeserialize custom = c.getAnnotation(JsonDeserialize.class);
                if (custom != null) {
                    addWithContents(custom.using(), into);
                }
                if (c.getSuperclass() != null) {
                    addWithContents(c.getSuperclass(), into);
                }
                for (Field field : c.getDeclaredFields()) {
                    // A @JsonIgnore field counts: Snapshots copies a store field by field, those too.
                    if ((field.getModifiers() & (Modifier.STATIC | Modifier.TRANSIENT)) == 0) {
                        addWithContents(field.getGenericType(), into);
                    }
                }
                for (Method method : c.getDeclaredMethods()) {
                    if (Modifier.isPublic(method.getModifiers())
                            && !Modifier.isStatic(method.getModifiers())
                            && method.getParameterCount() == 0
                            && method.getName().matches("(get|is)[A-Z].*")
                            && !method.isAnnotationPresent(JsonIgnore.class)) {
                        addWithContents(method.getGenericReturnType(), into);
                    }
                }
            }
            default -> {} // a JDK or library type, a type variable, or one already added
        }
    }
}
