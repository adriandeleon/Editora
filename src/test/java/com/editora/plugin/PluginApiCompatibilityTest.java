package com.editora.plugin;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Keeps the promise that makes a plugin survive Editora's releases: while {@link PluginApi#VERSION} stays the
 * same, the API a plugin was compiled against is all still there, with the same signatures.
 *
 * <p>{@code plugin-api.txt} lists every public member of the API types with the level it arrived at. This test
 * fails when:
 *
 * <ul>
 *   <li>a listed member is gone or its signature changed — that breaks plugins built against it (keep the old
 *       form, deprecated, as docs/plugins.md says);
 *   <li>a member is not listed — an addition: bump {@link PluginApi#VERSION} and list it at the new level, so a
 *       plugin that uses it can say it needs that level ({@code apiVersion});
 *   <li>a level has nothing listed at it, or a line names a level above {@link PluginApi#VERSION};
 *   <li>{@link Plugin}, which plugins implement, gains an abstract method — every existing plugin would fail to
 *       load with {@code AbstractMethodError}; new methods there are {@code default}.
 * </ul>
 */
@Tag("guard")
class PluginApiCompatibilityTest {

    private static final List<Class<?>> API =
            List.of(Plugin.class, PluginContext.class, ActiveEditor.class, ToolWindowSide.class, PluginApi.class);

    /** The API types a plugin implements, rather than calls. */
    private static final List<Class<?>> IMPLEMENTED_BY_PLUGINS = List.of(Plugin.class);

    @Test
    void theApiAPluginWasBuiltAgainstIsStillThere() throws IOException {
        Map<String, Integer> listed = listed();
        TreeSet<String> now = signatures();

        List<String> gone =
                listed.keySet().stream().filter(s -> !now.contains(s)).toList();
        List<String> unlisted = now.stream().filter(s -> !listed.containsKey(s)).toList();
        if (!gone.isEmpty() || !unlisted.isEmpty()) {
            fail("The plugin API changed.\n"
                    + (gone.isEmpty()
                            ? ""
                            : "Gone or changed (breaks plugins built against it; keep the old form, deprecated):\n  "
                                    + String.join("\n  ", gone) + "\n")
                    + (unlisted.isEmpty()
                            ? ""
                            : "Added (bump PluginApi.VERSION and list these at the new level in plugin-api.txt):\n  "
                                    + String.join("\n  ", unlisted) + "\n")
                    + "plugin-api.txt as the API stands now (levels to be set by hand):\n"
                    + now.stream()
                            .map(s -> listed.getOrDefault(s, PluginApi.VERSION + 1) + " " + s)
                            .collect(Collectors.joining("\n")));
        }
    }

    @Test
    void everyLevelUpToThisOneAddedSomethingAndNoneIsAhead() throws IOException {
        Map<String, Integer> listed = listed();
        for (Map.Entry<String, Integer> e : listed.entrySet()) {
            assertTrue(
                    e.getValue() >= 1 && e.getValue() <= PluginApi.VERSION,
                    "level " + e.getValue() + " is not between 1 and PluginApi.VERSION (" + PluginApi.VERSION + "): "
                            + e.getKey());
        }
        for (int level = 1; level <= PluginApi.VERSION; level++) {
            int at = level;
            assertTrue(
                    listed.containsValue(at),
                    "PluginApi.VERSION went up to " + at + " with nothing listed at that level in plugin-api.txt");
        }
    }

    @Test
    void whatPluginsImplementGainsOnlyDefaultMethods() throws IOException {
        Map<String, Integer> listed = listed();
        for (Class<?> type : IMPLEMENTED_BY_PLUGINS) {
            for (Method m : type.getDeclaredMethods()) {
                if (Modifier.isAbstract(m.getModifiers())) {
                    assertEquals(
                            1,
                            listed.getOrDefault(signature(type, m), 1),
                            "an abstract method added to " + type.getSimpleName()
                                    + " breaks every plugin built before it; make it default: " + m);
                }
            }
        }
    }

    /** {@code plugin-api.txt}: one {@code <level> <signature>} per line; {@code #} starts a comment. */
    private static Map<String, Integer> listed() throws IOException {
        Map<String, Integer> out = new LinkedHashMap<>();
        try (InputStream in = Objects.requireNonNull(
                PluginApiCompatibilityTest.class.getResourceAsStream("plugin-api.txt"), "plugin-api.txt")) {
            for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
                String l = line.strip();
                if (l.isEmpty() || l.startsWith("#")) {
                    continue;
                }
                int space = l.indexOf(' ');
                out.put(l.substring(space + 1).strip(), Integer.parseInt(l.substring(0, space)));
            }
        }
        return out;
    }

    /** Every public member of the API types, as a stable one-line signature. */
    private static TreeSet<String> signatures() {
        TreeSet<String> out = new TreeSet<>();
        for (Class<?> type : API) {
            for (Method m : type.getDeclaredMethods()) {
                if (Modifier.isPublic(m.getModifiers()) && !m.isSynthetic()) {
                    out.add(signature(type, m));
                }
            }
            for (Field f : type.getDeclaredFields()) {
                if (Modifier.isPublic(f.getModifiers()) && !f.isSynthetic()) {
                    out.add(type.getSimpleName() + (f.isEnumConstant() ? " constant " : " field ")
                            + f.getType().getName() + " " + f.getName());
                }
            }
        }
        return out;
    }

    private static String signature(Class<?> type, Method m) {
        List<String> kind = new ArrayList<>();
        if (Modifier.isStatic(m.getModifiers())) {
            kind.add("static");
        } else if (m.isDefault()) {
            kind.add("default");
        } else if (Modifier.isAbstract(m.getModifiers())) {
            kind.add("abstract");
        }
        return type.getSimpleName() + " " + String.join(" ", kind) + " "
                + m.getReturnType().getName() + " "
                + m.getName() + "("
                + Arrays.stream(m.getParameterTypes()).map(Class::getName).collect(Collectors.joining(", ")) + ")";
    }
}
