package com.editora.build;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.editora.build.SpringStarters.Element;
import com.editora.build.SpringStarters.Kind;
import com.editora.build.SpringStarters.Xml;
import org.jspecify.annotations.Nullable;

/**
 * The Spring Boot version a build really uses, for <i>Add Starters</i>: the build file's own parent, BOM import or
 * plugin version, and when it does not say, what the build inherits it from: a Maven module's parent poms (by
 * {@code <relativePath>}, their properties included), or a Gradle subproject's root build, {@code settings.gradle}'s
 * {@code pluginManagement}, the version catalog ({@code gradle/libs.versions.toml}) and {@code gradle.properties}.
 *
 * <p>Null when none of those names it, so the caller asks rather than guess: Initializr's default is a newer major
 * whose starters may not exist in the build's Boot BOM. Reads files: off the FX thread.
 */
public final class SpringBootVersion {

    private SpringBootVersion() {}

    /** A version, and the file it was read from. */
    public record Found(String version, Path from) {}

    /** How many parent poms, or folders up to a Gradle root, are followed. */
    private static final int MAX_LEVELS = 8;

    /**
     * The Spring Boot version of the build {@code build}, whose current text (perhaps not saved) is {@code text}.
     */
    public static @Nullable Found of(Path build, String text) {
        Kind kind = Kind.of(build);
        if (kind == null) {
            return null;
        }
        return kind == Kind.MAVEN ? maven(build, text) : gradle(build, text);
    }

    // --- Maven ---------------------------------------------------------------------------------------

    private static @Nullable Found maven(Path pom, String text) {
        List<Path> files = new ArrayList<>();
        List<Xml> chain = new ArrayList<>();
        Path file = pom;
        Xml xml = new Xml(text);
        for (int level = 0; level < MAX_LEVELS; level++) {
            files.add(file);
            chain.add(xml);
            Element parent = xml.first("project/parent");
            if (parent == null) {
                break;
            }
            String relative = xml.childText(parent, "relativePath");
            String path = relative == null ? "../pom.xml" : relative;
            if (path.isEmpty() || file.getParent() == null) {
                break; // <relativePath/>: from a repository, not on disk
            }
            Path next = file.getParent().resolve(path).normalize();
            if (Files.isDirectory(next)) {
                next = next.resolve("pom.xml");
            }
            String nextText = read(next);
            if (nextText == null) {
                break;
            }
            Xml nextXml = new Xml(nextText);
            if (!names(nextXml, xml.childText(parent, "artifactId"))) {
                break; // an aggregator above, not the parent
            }
            file = next;
            xml = nextXml;
        }
        // A property is the nearest pom's: a module's own, else its parent's.
        Map<String, String> properties = new HashMap<>();
        for (Xml x : chain) {
            Element props = x.first("project/properties");
            if (props == null) {
                continue;
            }
            for (Element e : x.elements) {
                if (e.start() >= props.openEnd()
                        && e.end() <= props.closeStart()
                        && e.path().startsWith(props.path() + "/")
                        && e.path().indexOf('/', props.path().length() + 1) < 0) {
                    String name = e.path().substring(props.path().length() + 1);
                    properties.putIfAbsent(
                            name, x.text.substring(e.openEnd(), e.closeStart()).strip());
                }
            }
        }
        for (int i = 0; i < chain.size(); i++) {
            Xml x = chain.get(i);
            for (String path : List.of("project/parent", "project/dependencyManagement/dependencies/dependency")) {
                for (Element e : x.all(path)) {
                    String artifact = x.childText(e, "artifactId");
                    if ("spring-boot-starter-parent".equals(artifact) || "spring-boot-dependencies".equals(artifact)) {
                        String version = expand(x.childText(e, "version"), properties);
                        if (version != null) {
                            return new Found(version, files.get(i));
                        }
                    }
                }
            }
        }
        for (String name : List.of("spring-boot.version", "spring.boot.version", "springBootVersion")) {
            String version = expand(properties.get(name), properties);
            if (version != null) {
                return new Found(version, files.get(0));
            }
        }
        return null;
    }

    /** Whether {@code xml} is the project with artifactId {@code artifact} (null: any). */
    private static boolean names(Xml xml, @Nullable String artifact) {
        Element project = xml.first("project");
        if (project == null) {
            return false;
        }
        String own = xml.childText(project, "artifactId");
        return artifact == null || own == null || artifact.equals(own);
    }

    private static final Pattern PROPERTY = Pattern.compile("\\$\\{([^}]+)}");

    /** {@code version} with its {@code ${property}}s filled in; null when one is unknown or it is blank. */
    private static @Nullable String expand(@Nullable String version, Map<String, String> properties) {
        String v = version;
        for (int i = 0; v != null && v.contains("${") && i < 5; i++) {
            Matcher m = PROPERTY.matcher(v);
            StringBuilder out = new StringBuilder();
            while (m.find()) {
                String value = properties.get(m.group(1));
                if (value == null) {
                    return null;
                }
                m.appendReplacement(out, Matcher.quoteReplacement(value));
            }
            m.appendTail(out);
            v = out.toString();
        }
        return v == null || v.isBlank() || v.contains("${") ? null : v.strip();
    }

    // --- Gradle --------------------------------------------------------------------------------------

    private static final Pattern PLUGIN = Pattern.compile(
            "id\\s*\\(?\\s*['\"]org\\.springframework\\.boot['\"]\\s*\\)?\\s*version\\s*\\(?\\s*['\"]([^'\"]+)['\"]");
    private static final Pattern BOM =
            Pattern.compile("['\"]org\\.springframework\\.boot:spring-boot-dependencies:([^'\"]+)['\"]");
    private static final Pattern GROOVY_PROPERTY = Pattern.compile("^\\$\\{?([\\w.]+)}?$");
    private static final List<String> PROPERTY_NAMES =
            List.of("springBootVersion", "spring-boot.version", "bootVersion");

    private static @Nullable Found gradle(Path build, String text) {
        Path dir = build.toAbsolutePath().getParent();
        if (dir == null) {
            return null;
        }
        Path root = gradleRoot(dir);
        Path top = root != null ? root : dir;
        Map<String, String> properties = new HashMap<>();
        for (Path d : top.equals(dir) ? List.of(dir) : List.of(dir, top)) {
            String props = read(d.resolve("gradle.properties"));
            if (props != null) {
                for (String line : props.split("\\R")) {
                    int eq = line.indexOf('=');
                    if (eq > 0 && !line.strip().startsWith("#")) {
                        properties.putIfAbsent(
                                line.substring(0, eq).strip(),
                                line.substring(eq + 1).strip());
                    }
                }
            }
        }
        List<Path> files = new ArrayList<>();
        List<String> texts = new ArrayList<>();
        files.add(build);
        texts.add(text);
        if (root != null) {
            for (String name : List.of("build.gradle", "build.gradle.kts", "settings.gradle", "settings.gradle.kts")) {
                Path f = root.resolve(name);
                String t = f.equals(build) ? null : read(f);
                if (t != null) {
                    files.add(f);
                    texts.add(t);
                }
            }
        }
        for (int i = 0; i < files.size(); i++) {
            for (Pattern p : List.of(PLUGIN, BOM)) {
                Matcher m = p.matcher(texts.get(i));
                while (m.find()) {
                    String version = gradleValue(m.group(1), properties);
                    if (version != null) {
                        return new Found(version, files.get(i));
                    }
                }
            }
        }
        Path catalog = top.resolve("gradle/libs.versions.toml");
        String toml = read(catalog);
        String fromCatalog = toml == null ? null : catalog(toml);
        if (fromCatalog != null) {
            return new Found(fromCatalog, catalog);
        }
        for (String name : PROPERTY_NAMES) {
            String version = properties.get(name);
            if (version != null && !version.isBlank()) {
                return new Found(version, top.resolve("gradle.properties"));
            }
        }
        return null;
    }

    /** A literal version, or a {@code $name}/{@code ${name}} read from {@code gradle.properties}. */
    private static @Nullable String gradleValue(String raw, Map<String, String> properties) {
        Matcher m = GROOVY_PROPERTY.matcher(raw.strip());
        if (m.matches()) {
            String value = properties.get(m.group(1));
            return value == null || value.isBlank() ? null : value;
        }
        return raw.contains("$") ? null : raw.strip();
    }

    /** The folder with {@code settings.gradle(.kts)} at or above {@code dir}, or null. */
    private static @Nullable Path gradleRoot(@Nullable Path dir) {
        Path d = dir;
        for (int level = 0; d != null && level < MAX_LEVELS; level++, d = d.getParent()) {
            if (Files.isRegularFile(d.resolve("settings.gradle"))
                    || Files.isRegularFile(d.resolve("settings.gradle.kts"))) {
                return d;
            }
            if (Files.exists(d.resolve(".git"))) {
                break; // not above the repository
            }
        }
        return null;
    }

    private static final Pattern TOML_ENTRY = Pattern.compile("^\\s*([\\w.\\-]+)\\s*=\\s*(.+?)\\s*$");
    private static final Pattern TOML_STRING = Pattern.compile("^['\"]([^'\"]*)['\"]");
    private static final Pattern TOML_VERSION = Pattern.compile("\\bversion\\s*=\\s*['\"]([^'\"]+)['\"]");
    private static final Pattern TOML_VERSION_REF =
            Pattern.compile("\\bversion(?:\\.ref\\s*=|\\s*=\\s*\\{\\s*ref\\s*=)\\s*['\"]([^'\"]+)['\"]");

    /**
     * The Spring Boot version a version catalog names: its {@code org.springframework.boot} plugin, or the
     * {@code spring-boot-dependencies} library, with {@code version} or {@code version.ref}. Null when it names none.
     */
    static @Nullable String catalog(String toml) {
        Map<String, String> versions = new HashMap<>();
        List<String> candidates = new ArrayList<>();
        String section = "";
        for (String raw : toml.split("\\R")) {
            String line = raw.contains("#") ? raw.substring(0, raw.indexOf('#')) : raw;
            String s = line.strip();
            if (s.startsWith("[")) {
                section = s;
                continue;
            }
            Matcher e = TOML_ENTRY.matcher(line);
            if (!e.matches()) {
                continue;
            }
            String value = e.group(2);
            switch (section) {
                case "[versions]" -> {
                    Matcher str = TOML_STRING.matcher(value);
                    if (str.find()) {
                        versions.put(e.group(1), str.group(1));
                    }
                }
                case "[plugins]", "[libraries]" -> {
                    boolean boot = value.contains("org.springframework.boot")
                            && (section.equals("[plugins]") || value.contains("spring-boot-dependencies"));
                    if (boot) {
                        candidates.add(value);
                    }
                }
                default -> {}
            }
        }
        for (String value : candidates) {
            Matcher str = TOML_STRING.matcher(value);
            if (str.find()) { // "org.springframework.boot:3.5.3" or "group:artifact:version"
                String s = str.group(1);
                int colon = s.lastIndexOf(':');
                if (colon > 0 && colon + 1 < s.length() && Character.isDigit(s.charAt(colon + 1))) {
                    return s.substring(colon + 1);
                }
                continue;
            }
            Matcher ref = TOML_VERSION_REF.matcher(value);
            if (ref.find() && versions.containsKey(ref.group(1))) {
                return versions.get(ref.group(1));
            }
            Matcher literal = TOML_VERSION.matcher(value);
            if (literal.find()) {
                return literal.group(1);
            }
        }
        return null;
    }

    private static @Nullable String read(Path file) {
        try {
            return Files.isRegularFile(file) ? Files.readString(file) : null;
        } catch (IOException | RuntimeException unreadable) {
            return null;
        }
    }
}
