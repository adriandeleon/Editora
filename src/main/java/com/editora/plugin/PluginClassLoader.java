package com.editora.plugin;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.jspecify.annotations.Nullable;

/**
 * A plugin's class loader: its own jars first, Editora's after, except for the platform and the plugin API.
 *
 * <p>Classes of the JDK, JavaFX and Editora ({@code com.editora.*}, which holds the API) always come from Editora,
 * so the types a plugin and Editora pass each other are the same classes. Any other class comes from the plugin's
 * jars when they have it, and from Editora's only when they do not. A plugin that bundles its own Jackson, Gson or
 * commons library therefore runs with that copy whatever Editora ships: Editora updating one of its libraries no
 * longer breaks a plugin whose API did not change. (Parent-first, as a plain {@link URLClassLoader} does, gave such
 * a plugin Editora's copy of every class Editora had and its own of the rest: {@code NoSuchMethodError} or
 * {@code LinkageError} after an Editora release.) A plugin that bundles nothing sees no difference.
 */
final class PluginClassLoader extends URLClassLoader {

    static {
        registerAsParallelCapable();
    }

    /** Package prefixes that always come from Editora's side. */
    private static final List<String> PARENT_FIRST = List.of(
            "java.",
            "javax.",
            "jdk.",
            "sun.",
            "com.sun.",
            "javafx.",
            "com.editora.",
            "org.w3c.",
            "org.xml.",
            "org.ietf.jgss.");

    /** The packages of the JDK and JavaFX modules this Editora runs with (also those outside the prefixes above). */
    private static final Set<String> PLATFORM_PACKAGES = platformPackages();

    PluginClassLoader(String name, URL[] urls, ClassLoader parent) {
        super(name, urls, parent);
    }

    /** Whether class or package {@code name} (dotted) is always loaded by Editora's side. */
    static boolean parentFirst(String name) {
        for (String prefix : PARENT_FIRST) {
            if (name.startsWith(prefix)) {
                return true;
            }
        }
        int dot = name.lastIndexOf('.');
        return dot > 0 && PLATFORM_PACKAGES.contains(name.substring(0, dot));
    }

    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        if (parentFirst(name)) {
            return super.loadClass(name, resolve);
        }
        synchronized (getClassLoadingLock(name)) {
            Class<?> c = findLoadedClass(name);
            if (c == null) {
                try {
                    c = findClass(name); // the plugin's own copy, when it has one
                } catch (ClassNotFoundException notBundled) {
                    c = getParent().loadClass(name); // what Editora has
                }
            }
            if (resolve) {
                resolveClass(c);
            }
            return c;
        }
    }

    @Override
    public @Nullable URL getResource(String name) {
        if (parentFirst(resourcePackage(name))) {
            return super.getResource(name);
        }
        URL own = findResource(name);
        return own != null ? own : getParent().getResource(name);
    }

    @Override
    public Enumeration<URL> getResources(String name) throws IOException {
        if (parentFirst(resourcePackage(name))) {
            return super.getResources(name);
        }
        List<URL> all = new ArrayList<>(Collections.list(findResources(name))); // the plugin's first
        all.addAll(Collections.list(getParent().getResources(name)));
        return Collections.enumeration(all);
    }

    /** {@code a/b/C.class} → {@code a.b.C} (a class-like name whose package {@link #parentFirst} can judge). */
    private static String resourcePackage(String resource) {
        String r = resource.startsWith("/") ? resource.substring(1) : resource;
        return r.replace('/', '.');
    }

    private static Set<String> platformPackages() {
        Set<String> out = new HashSet<>();
        for (Module m : ModuleLayer.boot().modules()) {
            String n = m.getName();
            if (n.startsWith("java.") || n.startsWith("jdk.") || n.startsWith("javafx.")) {
                out.addAll(m.getPackages());
            }
        }
        return Set.copyOf(out);
    }
}
