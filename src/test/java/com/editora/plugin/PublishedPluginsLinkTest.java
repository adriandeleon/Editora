package com.editora.plugin;

import java.io.IOException;
import java.io.InputStream;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.constantpool.ClassEntry;
import java.lang.classfile.constantpool.FieldRefEntry;
import java.lang.classfile.constantpool.MemberRefEntry;
import java.lang.classfile.constantpool.PoolEntry;
import java.lang.invoke.MethodType;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.stream.Stream;

import com.editora.download.Unzip;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every plugin the registry published, as released (built against older Editoras), still loads and links against
 * this one: the promise that a plugin survives Editora's releases while the plugin API stays the same, checked on
 * the plugins users actually have. For each archive under {@code published/}, the plugin is discovered and built
 * as at a launch, and every method, field and class its code refers to outside its own jars — the plugin API,
 * JavaFX, the JDK — must still exist here with the same signature. A removed or changed one would otherwise show
 * only when the user ran that command ({@code NoSuchMethodError}).
 */
class PublishedPluginsLinkTest {

    /** Every reference into Editora that was checked (and resolved or not), to show the check looked. */
    private final Set<String> checked = new HashSet<>();

    @TempDir
    Path sandbox;

    @Test
    void everyPublishedPluginStillLoadsAndLinks() throws Exception {
        Path plugins = Files.createDirectories(sandbox.resolve("plugins"));
        List<Path> archives = archives();
        assertTrue(archives.size() >= 17, "the published archives are here: " + archives);
        for (Path zip : archives) {
            String id = zip.getFileName().toString().replaceFirst("-[0-9][^-]*\\.zip$", "");
            try (InputStream in = Files.newInputStream(zip)) {
                Unzip.extract(in, plugins.resolve(id));
            }
        }

        PluginManager pm = new PluginManager(plugins, id -> true);
        pm.discover();
        try {
            assertEquals(archives.size(), pm.launchSet().size());
            List<String> broken = new ArrayList<>();
            for (PluginDescriptor d : pm.launchSet()) {
                assertNull(d.loadError(), d.id() + ": " + d.loadError());
                assertTrue(PluginApi.supports(d.manifest().apiVersion), d.id());
                if (!d.hasJavaEntry()) {
                    continue;
                }
                ClassLoader loader = Objects.requireNonNull(d.classLoader(), d.id());
                for (String jar : d.jars()) {
                    broken.addAll(unresolved(d.id(), d.dir().resolve(jar), loader));
                }
                assertNotNull(pm.instantiate(d), d.id() + ": " + pm.runtimeProblem(d.id()));
            }
            assertEquals(List.of(), broken, "references the published plugins make that this Editora no longer has");
            assertTrue(
                    checked.contains("com/editora/plugin/PluginContext.registerCommand"
                            + "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/Runnable;)V"),
                    "the plugins' calls into the API were looked at: " + checked);
        } finally {
            pm.closeAll();
        }
    }

    private static List<Path> archives() throws IOException, URISyntaxException {
        Path dir = Path.of(Objects.requireNonNull(PublishedPluginsLinkTest.class.getResource("published"))
                .toURI());
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(p -> p.toString().endsWith(".zip")).sorted().toList();
        }
    }

    /** What {@code jar}'s classes refer to outside the plugin that does not resolve through {@code loader}. */
    private List<String> unresolved(String id, Path jar, ClassLoader loader) throws IOException {
        List<String> out = new ArrayList<>();
        Set<String> own = new HashSet<>();
        List<ClassModel> models = new ArrayList<>();
        try (JarFile jf = new JarFile(jar.toFile())) {
            for (JarEntry e : jf.stream().toList()) {
                if (e.getName().endsWith(".class") && !e.getName().startsWith("META-INF/")) {
                    try (InputStream in = jf.getInputStream(e)) {
                        ClassModel m = ClassFile.of().parse(in.readAllBytes());
                        models.add(m);
                        own.add(m.thisClass().asInternalName());
                    }
                }
            }
        }
        for (ClassModel m : models) {
            for (PoolEntry entry : m.constantPool()) {
                String problem = null;
                if (entry instanceof MemberRefEntry ref
                        && !own.contains(ref.owner().asInternalName())) {
                    if (ref.owner().asInternalName().startsWith("com/editora/")) {
                        checked.add(describe(ref));
                    }
                    problem = resolve(ref, loader);
                } else if (entry instanceof ClassEntry c
                        && !c.asInternalName().startsWith("[")
                        && !own.contains(c.asInternalName())) {
                    problem = load(c.asInternalName(), loader) == null ? "missing class" : null;
                }
                if (problem != null) {
                    out.add(id + " " + m.thisClass().asInternalName() + " → " + describe(entry) + ": " + problem);
                }
            }
        }
        return out;
    }

    private static String describe(PoolEntry e) {
        return e instanceof MemberRefEntry r
                ? r.owner().asInternalName() + "." + r.name().stringValue()
                        + r.type().stringValue()
                : ((ClassEntry) e).asInternalName();
    }

    private static Class<?> load(String internalName, ClassLoader loader) {
        try {
            return Class.forName(internalName.replace('/', '.'), false, loader);
        } catch (ClassNotFoundException | LinkageError e) {
            return null;
        }
    }

    /** Null when {@code ref} resolves, else why not. */
    private static String resolve(MemberRefEntry ref, ClassLoader loader) {
        String ownerName = ref.owner().asInternalName();
        if (ownerName.startsWith("[")) {
            return null; // an array's clone()
        }
        Class<?> owner = load(ownerName, loader);
        if (owner == null) {
            return "missing class";
        }
        String name = ref.name().stringValue();
        String descriptor = ref.type().stringValue();
        for (Class<?> c : hierarchy(owner)) {
            if (ref instanceof FieldRefEntry) {
                for (Field f : c.getDeclaredFields()) {
                    if (f.getName().equals(name)
                            && f.getType().descriptorString().equals(descriptor)) {
                        return null;
                    }
                }
            } else if (name.equals("<init>")) {
                for (Constructor<?> k : c.getDeclaredConstructors()) {
                    if (MethodType.methodType(void.class, k.getParameterTypes())
                            .toMethodDescriptorString()
                            .equals(descriptor)) {
                        return null;
                    }
                }
                return "missing constructor"; // constructors are not inherited
            } else {
                for (Method mt : c.getDeclaredMethods()) {
                    if (mt.getName().equals(name)
                            && MethodType.methodType(mt.getReturnType(), mt.getParameterTypes())
                                    .toMethodDescriptorString()
                                    .equals(descriptor)) {
                        return null;
                    }
                }
            }
        }
        return ref instanceof FieldRefEntry ? "missing field" : "missing method";
    }

    /** {@code c}, its superclasses and every interface any of them has, nearest first. */
    private static List<Class<?>> hierarchy(Class<?> c) {
        List<Class<?>> out = new ArrayList<>();
        Deque<Class<?>> todo = new ArrayDeque<>(List.of(c));
        Set<Class<?>> seen = new HashSet<>();
        while (!todo.isEmpty()) {
            Class<?> k = todo.poll();
            if (!seen.add(k)) {
                continue;
            }
            out.add(k);
            if (k.getSuperclass() != null) {
                todo.add(k.getSuperclass());
            }
            todo.addAll(List.of(k.getInterfaces()));
        }
        if (c.isInterface()) {
            out.add(Object.class); // an interface's calls to toString/equals resolve against Object
        }
        return out;
    }
}
