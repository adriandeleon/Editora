package com.editora.plugin;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The {@code plugin-api} jar holds exactly the plugin API's types, and they name nothing of Editora beyond each
 * other, so a plugin compiles against that jar and JavaFX alone (the r/java review, 2026-11-28: plugins compiled
 * against Editora's whole build).
 */
@Tag("guard")
class PluginApiJarTest {

    /** The API's top-level types (as the pom lists them) and every type nested in them. */
    private static final List<Class<?>> TOP_LEVEL = List.of(
            Plugin.class,
            PluginContext.class,
            ActiveEditor.class,
            ToolWindowSide.class,
            PluginApi.class,
            Decorator.class,
            DecoratorHandle.class,
            DocumentInfo.class,
            DocumentSnapshot.class,
            Decorations.class);

    private static final List<Class<?>> API = apiTypes();

    private static List<Class<?>> apiTypes() {
        List<Class<?>> all = new ArrayList<>(TOP_LEVEL);
        for (Class<?> type : TOP_LEVEL) {
            for (Class<?> nested : type.getDeclaredClasses()) {
                if (Modifier.isPublic(nested.getModifiers())) {
                    all.add(nested);
                }
            }
        }
        return List.copyOf(all);
    }

    @Test
    void theApiTypesNameOnlyTheJdkJavafxAndEachOther() {
        List<String> leaks = new ArrayList<>();
        for (Class<?> type : API) {
            for (var c : type.getDeclaredConstructors()) {
                if (Modifier.isPublic(c.getModifiers())) {
                    for (Type t : c.getGenericParameterTypes()) {
                        check(t, type.getSimpleName() + ".new", leaks);
                    }
                }
            }
            for (Method m : type.getDeclaredMethods()) {
                if (!Modifier.isPublic(m.getModifiers()) || m.isSynthetic()) {
                    continue;
                }
                List<Type> named = new ArrayList<>(List.of(m.getGenericParameterTypes()));
                named.add(m.getGenericReturnType());
                named.addAll(List.of(m.getGenericExceptionTypes()));
                for (Type t : named) {
                    check(t, type.getSimpleName() + "." + m.getName(), leaks);
                }
            }
        }
        assertTrue(leaks.isEmpty(), "the plugin API must name only java.*, javafx.* and its own types: " + leaks);
    }

    private static void check(Type t, String where, List<String> leaks) {
        if (t instanceof ParameterizedType p) {
            check(p.getRawType(), where, leaks);
            for (Type a : p.getActualTypeArguments()) {
                check(a, where, leaks);
            }
        } else if (t instanceof Class<?> c) {
            Class<?> base = c.isArray() ? c.componentType() : c;
            String name = base.getName();
            boolean ok =
                    base.isPrimitive() || name.startsWith("java.") || name.startsWith("javafx.") || API.contains(base);
            if (!ok) {
                leaks.add(where + " -> " + name);
            }
        }
    }

    @Test
    void thePomPacksExactlyTheApiTypes() throws Exception {
        String pom = Files.readString(Path.of("pom.xml"));
        int start = pom.indexOf("<classifier>plugin-api</classifier>");
        assertTrue(start > 0, "the plugin-api jar execution in pom.xml");
        String section = pom.substring(start, pom.indexOf("</includes>", start));
        Set<String> packed = new TreeSet<>();
        var m = Pattern.compile("com/editora/plugin/([A-Za-z]+)\\.class").matcher(section);
        while (m.find()) {
            packed.add(m.group(1));
        }
        Set<String> api = new TreeSet<>();
        TOP_LEVEL.forEach(c -> api.add(c.getSimpleName()));
        assertEquals(api, packed);
        for (Class<?> type : TOP_LEVEL) {
            if (type.getDeclaredClasses().length > 0) {
                assertTrue(
                        section.contains("com/editora/plugin/" + type.getSimpleName() + "$*.class"),
                        type.getSimpleName() + "'s nested types are packed too");
            }
        }
    }
}
