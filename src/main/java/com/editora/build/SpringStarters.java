package com.editora.build;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;

/**
 * <i>Add Starters</i> to an existing Spring Boot build (Spring Boot plan, M5): what Spring Initializr says a starter
 * is for a Boot version (its {@code /dependencies} answer: coordinates, scope, BOM, repository), and the build file
 * with the starters chosen added, as Initializr would have written them: a {@code pom.xml}'s {@code <dependency>}
 * elements, BOM imports and repositories, or a Gradle build's {@code dependencies}, {@code dependencyManagement}
 * and {@code repositories} lines in the Groovy or Kotlin DSL. The rest of the file is left as it was written.
 *
 * <p>Pure: a light scan of the build file's elements or blocks, not a Maven or Gradle model.
 */
public final class SpringStarters {

    private SpringStarters() {}

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** A build file's kind. */
    public enum Kind {
        MAVEN,
        GRADLE_GROOVY,
        GRADLE_KOTLIN;

        /** The kind of the build file named {@code file}, or null when it is not one. */
        public static @Nullable Kind of(@Nullable Path file) {
            String name = file == null || file.getFileName() == null
                    ? ""
                    : file.getFileName().toString().toLowerCase(Locale.ROOT);
            return switch (name) {
                case "pom.xml" -> MAVEN;
                case "build.gradle" -> GRADLE_GROOVY;
                case "build.gradle.kts" -> GRADLE_KOTLIN;
                default -> null;
            };
        }
    }

    /**
     * A starter's dependency: its coordinates, its scope ({@code compile}, {@code runtime}, {@code test},
     * {@code provided}, {@code annotationProcessor}), the version when the Boot BOM does not manage it, and the ids
     * of the BOM and repository it needs (null: none).
     */
    public record Coordinates(
            String groupId,
            String artifactId,
            String scope,
            @Nullable String version,
            @Nullable String bom,
            @Nullable String repository) {}

    /** A BOM a starter's version comes from, and the repositories it needs. */
    public record Bom(String groupId, String artifactId, String version, List<String> repositories) {
        public Bom {
            repositories = List.copyOf(repositories);
        }
    }

    /** A repository a starter or BOM is published to. */
    public record Repository(String name, String url, boolean snapshots) {}

    /** Initializr's {@code /dependencies} answer for one Boot version: every starter that works with it. */
    public record Dependencies(
            String bootVersion,
            Map<String, Coordinates> starters,
            Map<String, Bom> boms,
            Map<String, Repository> repositories) {
        public Dependencies {
            starters = Map.copyOf(starters);
            boms = Map.copyOf(boms);
            repositories = Map.copyOf(repositories);
        }
    }

    /** Reads the {@code /dependencies} answer. */
    public static Dependencies parse(String json) throws IOException {
        JsonNode root = MAPPER.readTree(json);
        if (root == null || !root.isObject() || !root.path("dependencies").isObject()) {
            throw new IOException("not Initializr dependencies");
        }
        Map<String, Coordinates> starters = new LinkedHashMap<>();
        root.path("dependencies").properties().forEach(e -> {
            JsonNode d = e.getValue();
            String group = d.path("groupId").asText("");
            String artifact = d.path("artifactId").asText("");
            if (!group.isEmpty() && !artifact.isEmpty()) {
                starters.put(
                        e.getKey(),
                        new Coordinates(
                                group,
                                artifact,
                                d.path("scope").asText("compile"),
                                text(d, "version"),
                                text(d, "bom"),
                                text(d, "repository")));
            }
        });
        Map<String, Bom> boms = new LinkedHashMap<>();
        root.path("boms").properties().forEach(e -> {
            JsonNode b = e.getValue();
            List<String> repos = new ArrayList<>();
            b.path("repositories").forEach(r -> repos.add(r.asText()));
            String group = b.path("groupId").asText("");
            String artifact = b.path("artifactId").asText("");
            String version = b.path("version").asText("");
            if (!group.isEmpty() && !artifact.isEmpty() && !version.isEmpty()) {
                boms.put(e.getKey(), new Bom(group, artifact, version, repos));
            }
        });
        Map<String, Repository> repositories = new LinkedHashMap<>();
        root.path("repositories").properties().forEach(e -> {
            JsonNode r = e.getValue();
            String url = r.path("url").asText("");
            if (!url.isEmpty()) {
                repositories.put(
                        e.getKey(),
                        new Repository(
                                r.path("name").asText(e.getKey()),
                                url,
                                r.path("snapshotEnabled").asBoolean(false)));
            }
        });
        return new Dependencies(root.path("bootVersion").asText(""), starters, boms, repositories);
    }

    private static @Nullable String text(JsonNode node, String field) {
        String s = node.path(field).asText("");
        return s.isBlank() ? null : s;
    }

    // --- Reading the build ---------------------------------------------------------------------------

    private static final Pattern GRADLE_BOOT = Pattern.compile(
            "id\\s*\\(?\\s*['\"]org\\.springframework\\.boot['\"]\\s*\\)?\\s*version\\s*\\(?\\s*['\"]([^'\"]+)['\"]");

    /**
     * The Spring Boot version the build uses: a {@code pom.xml}'s {@code spring-boot-starter-parent} or imported
     * {@code spring-boot-dependencies} (a {@code ${property}} read from its {@code <properties>}), or a Gradle build's
     * {@code org.springframework.boot} plugin version. Null when the build does not say (a company parent pom).
     */
    public static @Nullable String bootVersion(Kind kind, String text) {
        if (kind != Kind.MAVEN) {
            Matcher m = GRADLE_BOOT.matcher(text);
            return m.find() ? m.group(1) : null;
        }
        Xml xml = new Xml(text);
        for (String path : List.of("project/parent", "project/dependencyManagement/dependencies/dependency")) {
            for (Element e : xml.all(path)) {
                String artifact = xml.childText(e, "artifactId");
                if ("spring-boot-starter-parent".equals(artifact) || "spring-boot-dependencies".equals(artifact)) {
                    String version = xml.childText(e, "version");
                    return version == null ? null : resolve(xml, version);
                }
            }
        }
        return null;
    }

    private static @Nullable String resolve(Xml xml, String version) {
        if (!version.startsWith("${") || !version.endsWith("}")) {
            return version;
        }
        String name = version.substring(2, version.length() - 1);
        Element properties = xml.first("project/properties");
        String value = properties == null ? null : xml.childText(properties, name);
        return value == null || value.startsWith("${") ? null : value;
    }

    /** Whether the build already has {@code c}: its {@code groupId:artifactId} named in a dependency. */
    public static boolean present(Kind kind, String text, Coordinates c) {
        return present(kind, text, c, Map.of());
    }

    /**
     * As {@link #present(Kind, String, Coordinates)}; a Gradle build may also name {@code c} through its version
     * catalog ({@code libs.spring.boot.starter.web}): {@code catalog} is the catalog's libraries, alias →
     * {@code group:artifact} ({@link #catalogLibraries}). An accessor spelled as the artifact's name counts without
     * the catalog (RUN-9: such a starter was offered again, and added twice).
     */
    public static boolean present(Kind kind, String text, Coordinates c, Map<String, String> catalog) {
        if (kind != Kind.MAVEN) {
            if (gradleNames(text, c.groupId(), c.artifactId()) || catalogNamed(text, c.artifactId())) {
                return true;
            }
            String coordinates = c.groupId() + ":" + c.artifactId();
            for (Map.Entry<String, String> e : catalog.entrySet()) {
                if (e.getValue().equals(coordinates) && catalogNamed(text, e.getKey())) {
                    return true;
                }
            }
            return false;
        }
        Xml xml = new Xml(text);
        for (Element e : xml.all("project/dependencies/dependency")) {
            if (c.groupId().equals(xml.childText(e, "groupId"))
                    && c.artifactId().equals(xml.childText(e, "artifactId"))) {
                return true;
            }
        }
        return false;
    }

    /** Whether {@code text} uses the catalog accessor of {@code alias} ({@code libs.spring.boot.starter.web}). */
    private static boolean catalogNamed(String text, String alias) {
        String accessor = alias.replaceAll("[-_.]", ".");
        // Not inside a dotted name or a string ('io.freefair.lombok' is a plugin id, not libs.lombok).
        return Pattern.compile("(?<![\\w.'\"])\\w+\\." + Pattern.quote(accessor) + "(?![\\w.])")
                .matcher(text)
                .find();
    }

    private static final Pattern TOML_SECTION = Pattern.compile("^\\s*\\[([^\\]]+)]");
    private static final Pattern TOML_LIBRARY = Pattern.compile("^\\s*([\\w.\\-]+)\\s*=\\s*(.+?)\\s*$");
    private static final Pattern TOML_COORDINATES = Pattern.compile("^['\"]([^:'\"]+):([^:'\"]+)(?::[^'\"]*)?['\"]");
    private static final Pattern TOML_MODULE = Pattern.compile("\\bmodule\\s*=\\s*['\"]([^:'\"]+):([^:'\"]+)['\"]");
    private static final Pattern TOML_GROUP = Pattern.compile("\\bgroup\\s*=\\s*['\"]([^'\"]+)['\"]");
    private static final Pattern TOML_NAME = Pattern.compile("\\bname\\s*=\\s*['\"]([^'\"]+)['\"]");

    /**
     * The libraries of a Gradle version catalog ({@code gradle/libs.versions.toml}): alias → {@code group:artifact},
     * from {@code "g:a:v"}, {@code { module = "g:a" }} or {@code { group = "g", name = "a" }}. Pure.
     */
    public static Map<String, String> catalogLibraries(String toml) {
        Map<String, String> out = new LinkedHashMap<>();
        boolean libraries = false;
        for (String raw : toml.split("\\R")) {
            String line = raw.contains("#") ? raw.substring(0, raw.indexOf('#')) : raw;
            Matcher section = TOML_SECTION.matcher(line);
            if (section.find()) {
                libraries = section.group(1).strip().equals("libraries");
                continue;
            }
            Matcher e = libraries ? TOML_LIBRARY.matcher(line) : null;
            if (e == null || !e.matches()) {
                continue;
            }
            String value = e.group(2);
            Matcher m = TOML_COORDINATES.matcher(value);
            if (!m.find()) {
                m = TOML_MODULE.matcher(value);
                if (!m.find()) {
                    Matcher g = TOML_GROUP.matcher(value);
                    Matcher n = TOML_NAME.matcher(value);
                    if (g.find() && n.find()) {
                        out.put(e.group(1), g.group(1) + ":" + n.group(1));
                    }
                    continue;
                }
            }
            out.put(e.group(1), m.group(1) + ":" + m.group(2));
        }
        return out;
    }

    /**
     * The libraries of the version catalog of the Gradle build {@code build} ({@code gradle/libs.versions.toml} in its
     * root build's folder, else its own); none for a Maven build or a build without one. Reads files: off the FX thread.
     */
    public static Map<String, String> catalogFor(Path build) {
        Kind kind = Kind.of(build);
        Path dir = build.toAbsolutePath().normalize().getParent();
        if (kind == null || kind == Kind.MAVEN || dir == null) {
            return Map.of();
        }
        Path top = SpringBootVersion.gradleRoot(dir);
        Path catalog = (top != null ? top : dir).resolve("gradle/libs.versions.toml");
        try {
            return Files.isRegularFile(catalog) ? catalogLibraries(Files.readString(catalog)) : Map.of();
        } catch (IOException | RuntimeException unreadable) {
            return Map.of();
        }
    }

    private static boolean gradleNames(String text, String group, String artifact) {
        return Pattern.compile("['\"]" + Pattern.quote(group + ":" + artifact) + "(['\":])")
                .matcher(text)
                .find();
    }

    // --- Writing the build ---------------------------------------------------------------------------

    /**
     * {@code text} with {@code chosen} added (those {@linkplain #present already there} are skipped), with the BOMs
     * and repositories they need that the build does not have yet. {@code deps} names those BOMs and repositories.
     */
    public static String add(Kind kind, String text, List<Coordinates> chosen, Dependencies deps) {
        List<Coordinates> missing = new ArrayList<>();
        for (Coordinates c : chosen) {
            if (!present(kind, text, c) && !missing.contains(c)) {
                missing.add(c);
            }
        }
        if (missing.isEmpty()) {
            return text;
        }
        Set<Bom> boms = new LinkedHashSet<>();
        Set<Repository> repos = new LinkedHashSet<>();
        for (Coordinates c : missing) {
            Bom bom = c.bom() == null ? null : deps.boms().get(c.bom());
            if (bom != null) {
                boms.add(bom);
                for (String r : bom.repositories()) {
                    Repository repo = deps.repositories().get(r);
                    if (repo != null) {
                        repos.add(repo);
                    }
                }
            }
            Repository repo =
                    c.repository() == null ? null : deps.repositories().get(c.repository());
            if (repo != null) {
                repos.add(repo);
            }
        }
        List<Coordinates> processorsInBuild = new ArrayList<>();
        for (Coordinates c : deps.starters().values()) {
            if (c.scope().equals("annotationProcessor")
                    && !missing.contains(c)
                    && !processorsInBuild.contains(c)
                    && present(kind, text, c)) {
                processorsInBuild.add(c);
            }
        }
        return kind == Kind.MAVEN
                ? Maven.add(text, missing, List.copyOf(boms), List.copyOf(repos), processorsInBuild)
                : Gradle.add(text, kind == Kind.GRADLE_KOTLIN, missing, List.copyOf(boms), List.copyOf(repos));
    }

    /** Leading whitespace of the line {@code offset} is on, up to {@code offset}; "" when text precedes it. */
    static String indentAt(String text, int offset) {
        int start = text.lastIndexOf('\n', offset - 1) + 1;
        String before = text.substring(start, offset);
        return before.isBlank() ? before : "";
    }

    private static boolean atLineStart(String text, int offset) {
        int start = text.lastIndexOf('\n', offset - 1) + 1;
        return text.substring(start, offset).isBlank();
    }

    /**
     * {@code text} with {@code lines} (each already indented, without line ends) put just before the closer at
     * {@code close} (a {@code </tag>} or {@code }}), whose own indent is {@code closeIndent}.
     */
    static String insertBefore(String text, int close, String closeIndent, List<String> lines) {
        String block = String.join("\n", lines) + "\n";
        if (atLineStart(text, close)) {
            int lineStart = text.lastIndexOf('\n', close - 1) + 1;
            return text.substring(0, lineStart) + block + text.substring(lineStart);
        }
        return text.substring(0, close) + "\n" + block + closeIndent + text.substring(close);
    }

    // --- Maven ---------------------------------------------------------------------------------------

    /** An element's span: its start tag ({@code start}–{@code openEnd}) and end tag ({@code closeStart}–{@code end}). */
    record Element(String path, int start, int openEnd, int closeStart, int end) {}

    /** A light scan of an XML document's elements and their paths ({@code project/dependencies/dependency}). */
    static final class Xml {
        private static final Pattern TOKEN = Pattern.compile(
                "<!--.*?-->|<!\\[CDATA\\[.*?]]>|<[?!][^>]*>|<(/?)([A-Za-z_][\\w.\\-:]*)[^>]*?(/?)>", Pattern.DOTALL);

        final String text;
        final List<Element> elements = new ArrayList<>();

        Xml(String text) {
            this.text = text;
            List<String> names = new ArrayList<>();
            List<int[]> opens = new ArrayList<>();
            Matcher m = TOKEN.matcher(text);
            while (m.find()) {
                String name = m.group(2);
                if (name == null) {
                    continue; // a comment, CDATA, declaration or processing instruction
                }
                if (!m.group(1).isEmpty()) {
                    int at = names.lastIndexOf(name);
                    if (at < 0) {
                        continue; // unbalanced: ignored
                    }
                    String path = String.join("/", names.subList(0, at + 1));
                    int[] open = opens.get(at);
                    elements.add(new Element(path, open[0], open[1], m.start(), m.end()));
                    names.subList(at, names.size()).clear();
                    opens.subList(at, opens.size()).clear();
                } else if (!m.group(3).isEmpty()) {
                    names.add(name);
                    elements.add(new Element(String.join("/", names), m.start(), m.end(), m.end(), m.end()));
                    names.removeLast();
                } else {
                    names.add(name);
                    opens.add(new int[] {m.start(), m.end()});
                }
            }
            elements.sort((a, b) -> Integer.compare(a.start(), b.start()));
        }

        List<Element> all(String path) {
            return elements.stream().filter(e -> e.path().equals(path)).toList();
        }

        @Nullable
        Element first(String path) {
            List<Element> found = all(path);
            return found.isEmpty() ? null : found.get(0);
        }

        /** Elements named {@code name} anywhere. */
        List<Element> named(String name) {
            return elements.stream()
                    .filter(e -> e.path().equals(name) || e.path().endsWith("/" + name))
                    .toList();
        }

        /** The trimmed text of {@code parent}'s direct child {@code name}, or null. */
        @Nullable
        String childText(Element parent, String name) {
            String path = parent.path() + "/" + name;
            for (Element e : elements) {
                if (e.path().equals(path) && e.start() >= parent.openEnd() && e.end() <= parent.closeStart()) {
                    return text.substring(e.openEnd(), e.closeStart()).strip();
                }
            }
            return null;
        }
    }

    private static final class Maven {

        /**
         * {@code processorsInBuild}: the annotation processors Initializr knows that the build has already, which go
         * in processor paths the build gets for the first time, so that they keep running.
         */
        static String add(
                String text,
                List<Coordinates> deps,
                List<Bom> boms,
                List<Repository> repos,
                List<Coordinates> processorsInBuild) {
            String unit = unit(text);
            String out = text;
            List<List<String>> dependencies = new ArrayList<>();
            for (Coordinates c : deps) {
                dependencies.add(dependency(c, unit));
            }
            out = addChildren(out, "project/dependencies", dependencies, unit);
            List<List<String>> imports = new ArrayList<>();
            for (Bom b : boms) {
                if (!importsBom(out, b)) {
                    imports.add(List.of(
                            "<dependency>",
                            unit + tag("groupId", b.groupId()),
                            unit + tag("artifactId", b.artifactId()),
                            unit + tag("version", b.version()),
                            unit + tag("type", "pom"),
                            unit + tag("scope", "import"),
                            "</dependency>"));
                }
            }
            out = addChildren(out, "project/dependencyManagement/dependencies", imports, unit);
            List<List<String>> repositories = new ArrayList<>();
            for (Repository r : repos) {
                if (!out.contains(r.url())) {
                    List<String> lines = new ArrayList<>(List.of(
                            "<repository>",
                            unit + tag("id", id(r)),
                            unit + tag("name", r.name()),
                            unit + tag("url", r.url())));
                    if (!r.snapshots()) {
                        lines.addAll(List.of(
                                unit + "<snapshots>", unit + unit + tag("enabled", "false"), unit + "</snapshots>"));
                    }
                    lines.add("</repository>");
                    repositories.add(lines);
                }
            }
            out = addChildren(out, "project/repositories", repositories, unit);
            List<Coordinates> processors = new ArrayList<>();
            for (Coordinates c : deps) {
                if (c.scope().equals("annotationProcessor")) {
                    processors.add(c);
                }
            }
            if (processors.isEmpty()) {
                return out;
            }
            if (new Xml(out).named("annotationProcessorPaths").isEmpty()) {
                List<Coordinates> all = new ArrayList<>(processorsInBuild);
                all.addAll(processors);
                return addProcessorPaths(out, all, unit);
            }
            for (Coordinates c : processors) {
                out = addProcessorPath(out, c, unit);
            }
            return out;
        }

        /**
         * {@code text}, which configures no processor paths, with {@code processors} as the compiler's: since JDK 23
         * javac runs no processor found on the class path alone. A build without {@code maven-compiler-plugin} gets
         * the plugin as Initializr writes it, one with the plugin gets paths in its configuration.
         */
        private static String addProcessorPaths(String text, List<Coordinates> processors, String unit) {
            List<String> paths = new ArrayList<>();
            paths.add("<annotationProcessorPaths>");
            for (Coordinates c : processors) {
                paths.add(unit + "<path>");
                paths.add(unit + unit + tag("groupId", c.groupId()));
                paths.add(unit + unit + tag("artifactId", c.artifactId()));
                paths.add(unit + "</path>");
            }
            paths.add("</annotationProcessorPaths>");
            Xml xml = new Xml(text);
            for (Element plugin : xml.all("project/build/plugins/plugin")) {
                if (!"maven-compiler-plugin".equals(xml.childText(plugin, "artifactId"))
                        || plugin.openEnd() == plugin.end()) {
                    continue;
                }
                Element configuration = null;
                for (Element e : xml.all(plugin.path() + "/configuration")) {
                    if (e.start() > plugin.start() && e.end() < plugin.end() && e.openEnd() != e.end()) {
                        configuration = e;
                        break;
                    }
                }
                List<String> lines = new ArrayList<>();
                Element into = configuration;
                if (into == null) {
                    lines.add("<configuration>");
                    for (String l : paths) {
                        lines.add(unit + l);
                    }
                    lines.add("</configuration>");
                    into = plugin;
                } else {
                    lines.addAll(paths);
                }
                String closeIndent = indentAt(text, into.closeStart());
                return insertBefore(text, into.closeStart(), closeIndent, indented(List.of(lines), closeIndent + unit));
            }
            List<String> plugin = new ArrayList<>(List.of(
                    "<plugin>",
                    unit + tag("groupId", "org.apache.maven.plugins"),
                    unit + tag("artifactId", "maven-compiler-plugin"),
                    unit + "<executions>"));
            for (String[] execution : List.of(
                    new String[] {"default-compile", "compile", "compile"},
                    new String[] {"default-testCompile", "test-compile", "testCompile"})) {
                String u3 = unit + unit + unit;
                plugin.add(unit + unit + "<execution>");
                plugin.add(u3 + tag("id", execution[0]));
                plugin.add(u3 + tag("phase", execution[1]));
                plugin.add(u3 + "<goals>");
                plugin.add(u3 + unit + tag("goal", execution[2]));
                plugin.add(u3 + "</goals>");
                plugin.add(u3 + "<configuration>");
                paths.forEach(l -> plugin.add(u3 + unit + l));
                plugin.add(u3 + "</configuration>");
                plugin.add(unit + unit + "</execution>");
            }
            plugin.add(unit + "</executions>");
            plugin.add("</plugin>");
            return addChildren(text, "project/build/plugins", List.of(plugin), unit);
        }

        /** A repository's id, made from its name: {@code Shibboleth Releases Repository} → {@code shibboleth-releases-repository}. */
        private static String id(Repository r) {
            String s = r.name().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-");
            s = s.replaceAll("^-+|-+$", "");
            return s.isEmpty() ? "repository" : s;
        }

        private static boolean importsBom(String text, Bom b) {
            Xml xml = new Xml(text);
            for (Element e : xml.all("project/dependencyManagement/dependencies/dependency")) {
                if (b.groupId().equals(xml.childText(e, "groupId"))
                        && b.artifactId().equals(xml.childText(e, "artifactId"))) {
                    return true;
                }
            }
            return false;
        }

        private static List<String> dependency(Coordinates c, String unit) {
            List<String> lines = new ArrayList<>(List.of(
                    "<dependency>", unit + tag("groupId", c.groupId()), unit + tag("artifactId", c.artifactId())));
            if (c.version() != null) {
                lines.add(unit + tag("version", c.version()));
            }
            switch (c.scope()) {
                case "runtime", "test", "provided" -> lines.add(unit + tag("scope", c.scope()));
                case "annotationProcessor", "compileOnly" -> lines.add(unit + tag("optional", "true"));
                default -> {} // compile: Maven's own default
            }
            lines.add("</dependency>");
            return lines;
        }

        private static String tag(String name, String value) {
            return "<" + name + ">" + escape(value) + "</" + name + ">";
        }

        private static String escape(String s) {
            return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        }

        /**
         * {@code text} with {@code children} (each an element's lines, relative to the parent's child indent) added
         * to the element at {@code path}, which is made, with any missing ancestor, when the file has none.
         */
        private static String addChildren(String text, String path, List<List<String>> children, String unit) {
            if (children.isEmpty()) {
                return text;
            }
            Xml xml = new Xml(text);
            Element parent = xml.first(path);
            if (parent != null) {
                String closeIndent = indentAt(text, parent.closeStart());
                String childIndent = closeIndent + unit;
                if (parent.openEnd() == parent.end()) { // <dependencies/>: opened up
                    String name = path.substring(path.lastIndexOf('/') + 1);
                    String indent = indentAt(text, parent.start());
                    List<String> lines = new ArrayList<>();
                    lines.add(indent + "<" + name + ">");
                    lines.addAll(indented(children, indent + unit));
                    lines.add(indent + "</" + name + ">");
                    int lineStart = text.lastIndexOf('\n', parent.start() - 1) + 1;
                    int lineEnd = text.indexOf('\n', parent.end());
                    boolean ownLine = atLineStart(text, parent.start())
                            && text.substring(parent.end(), lineEnd < 0 ? text.length() : lineEnd)
                                    .isBlank();
                    return ownLine
                            ? text.substring(0, lineStart)
                                    + String.join("\n", lines)
                                    + text.substring(lineEnd < 0 ? text.length() : lineEnd)
                            : text.substring(0, parent.start())
                                    + String.join("\n", lines).strip()
                                    + text.substring(parent.end());
                }
                return insertBefore(text, parent.closeStart(), closeIndent, indented(children, childIndent));
            }
            // No such element: wrap the children in it and add that to its parent, before the first sibling it
            // goes before in Initializr's order.
            int slash = path.lastIndexOf('/');
            String name = path.substring(slash + 1);
            String parentPath = path.substring(0, slash);
            List<String> wrapped = new ArrayList<>();
            wrapped.add("<" + name + ">");
            wrapped.addAll(indented(children, unit));
            wrapped.add("</" + name + ">");
            if (!parentPath.equals("project")) {
                return addChildren(text, parentPath, List.of(wrapped), unit);
            }
            Element project = xml.first("project");
            if (project == null || project.openEnd() == project.end()) {
                return text; // not a pom we can write to
            }
            int before = -1;
            for (String sibling : siblingsAfter(name)) {
                Element s = xml.first("project/" + sibling);
                if (s != null) {
                    before = s.start();
                    break;
                }
            }
            String projectIndent = indentAt(text, project.closeStart());
            if (before < 0 || !atLineStart(text, before)) {
                return insertBefore(
                        text,
                        project.closeStart(),
                        projectIndent,
                        withBlankLine(indented(List.of(wrapped), projectIndent + unit)));
            }
            String indent = indentAt(text, before);
            int lineStart = text.lastIndexOf('\n', before - 1) + 1;
            List<String> lines = indented(List.of(wrapped), indent);
            return text.substring(0, lineStart) + String.join("\n", lines) + "\n\n" + text.substring(lineStart);
        }

        private static List<String> withBlankLine(List<String> lines) {
            List<String> out = new ArrayList<>();
            out.add("");
            out.addAll(lines);
            return out;
        }

        /** The project-level elements that come after {@code name} in a pom Initializr writes. */
        private static List<String> siblingsAfter(String name) {
            return switch (name) {
                case "dependencies" -> List.of("dependencyManagement", "build", "repositories", "pluginRepositories");
                case "dependencyManagement" -> List.of("build", "repositories", "pluginRepositories");
                case "build" -> List.of("repositories", "pluginRepositories");
                default -> List.of("pluginRepositories");
            };
        }

        private static List<String> indented(List<List<String>> children, String indent) {
            List<String> lines = new ArrayList<>();
            for (List<String> child : children) {
                for (String l : child) {
                    lines.add(indent + l);
                }
            }
            return lines;
        }

        /**
         * {@code text} with {@code c} in every {@code <annotationProcessorPaths>} that does not list it yet: with
         * paths configured, the compiler runs only the processors named there.
         */
        private static String addProcessorPath(String text, Coordinates c, String unit) {
            String out = text;
            for (int i = new Xml(out).named("annotationProcessorPaths").size() - 1; i >= 0; i--) {
                Xml xml = new Xml(out);
                Element paths = xml.named("annotationProcessorPaths").get(i);
                boolean listed = false;
                for (Element p : xml.all(paths.path() + "/path")) {
                    if (p.start() > paths.start()
                            && p.end() < paths.end()
                            && c.artifactId().equals(xml.childText(p, "artifactId"))) {
                        listed = true;
                    }
                }
                if (listed || paths.openEnd() == paths.end()) {
                    continue;
                }
                String closeIndent = indentAt(out, paths.closeStart());
                String indent = closeIndent + unit;
                out = insertBefore(
                        out,
                        paths.closeStart(),
                        closeIndent,
                        List.of(
                                indent + "<path>",
                                indent + unit + tag("groupId", c.groupId()),
                                indent + unit + tag("artifactId", c.artifactId()),
                                indent + "</path>"));
            }
            return out;
        }

        /** The file's indent step: a tab when its elements are indented with tabs, else its smallest space run. */
        static String unit(String text) {
            int smallest = Integer.MAX_VALUE;
            for (String line : text.split("\n")) {
                if (line.startsWith("\t")) {
                    return "\t";
                }
                int n = 0;
                while (n < line.length() && line.charAt(n) == ' ') {
                    n++;
                }
                if (n > 0 && n < line.length() && line.charAt(n) == '<') {
                    smallest = Math.min(smallest, n);
                }
            }
            return smallest == Integer.MAX_VALUE ? "    " : " ".repeat(smallest);
        }
    }

    // --- Gradle --------------------------------------------------------------------------------------

    /** A {@code name { … }} block of a Gradle build: its name, its braces' offsets, and the block it is in (-1). */
    record Block(String name, int open, int close, int parent) {}

    /** The blocks of a Gradle build, outermost first in each place; strings and comments are skipped. */
    static List<Block> blocks(String text) {
        List<Block> found = new ArrayList<>();
        List<Integer> stack = new ArrayList<>(); // indexes into found, or -1 for an unnamed brace
        int i = 0;
        int n = text.length();
        while (i < n) {
            char ch = text.charAt(i);
            if (text.startsWith("//", i)) {
                int end = text.indexOf('\n', i);
                i = end < 0 ? n : end;
            } else if (text.startsWith("/*", i)) {
                int end = text.indexOf("*/", i + 2);
                i = end < 0 ? n : end + 2;
            } else if (text.startsWith("\"\"\"", i) || text.startsWith("'''", i)) {
                String q = text.substring(i, i + 3);
                int end = text.indexOf(q, i + 3);
                i = end < 0 ? n : end + 3;
            } else if (ch == '"' || ch == '\'') {
                int j = i + 1;
                while (j < n && text.charAt(j) != ch && text.charAt(j) != '\n') {
                    j += text.charAt(j) == '\\' ? 2 : 1;
                }
                i = Math.min(n, j + 1);
            } else if (ch == '{') {
                int parent = -1;
                for (int s = stack.size() - 1; s >= 0; s--) {
                    if (stack.get(s) >= 0) {
                        parent = stack.get(s);
                        break;
                    }
                }
                String name = nameBefore(text, i);
                if (name != null) {
                    found.add(new Block(name, i, -1, parent));
                    stack.add(found.size() - 1);
                } else {
                    stack.add(-1);
                }
                i++;
            } else if (ch == '}') {
                if (!stack.isEmpty()) {
                    int top = stack.removeLast();
                    if (top >= 0) {
                        Block b = found.get(top);
                        found.set(top, new Block(b.name(), b.open(), i, b.parent()));
                    }
                }
                i++;
            } else {
                i++;
            }
        }
        return found.stream().filter(b -> b.close() >= 0).toList();
    }

    /** The identifier just before a {@code {} (whitespace between), or null: {@code dependencies {}. */
    private static @Nullable String nameBefore(String text, int brace) {
        int j = brace - 1;
        while (j >= 0 && Character.isWhitespace(text.charAt(j))) {
            j--;
        }
        int end = j + 1;
        while (j >= 0 && (Character.isLetterOrDigit(text.charAt(j)) || text.charAt(j) == '_')) {
            j--;
        }
        return end > j + 1 ? text.substring(j + 1, end) : null;
    }

    private static final class Gradle {

        static String add(String text, boolean kotlin, List<Coordinates> deps, List<Bom> boms, List<Repository> repos) {
            String unit = text.contains("\n\t") ? "\t" : "    ";
            boolean managed = text.contains("io.spring.dependency-management");
            List<String> lines = new ArrayList<>();
            for (Bom b : boms) {
                if (!managed && !gradleNames(text, b.groupId(), b.artifactId())) {
                    String coords = b.groupId() + ":" + b.artifactId() + ":" + b.version();
                    lines.add(
                            kotlin
                                    ? "implementation(platform(\"" + coords + "\"))"
                                    : "implementation platform('" + coords + "')");
                }
            }
            for (Coordinates c : deps) {
                for (String configuration : configurations(c.scope())) {
                    String coords = c.groupId() + ":" + c.artifactId() + (c.version() == null ? "" : ":" + c.version());
                    lines.add(kotlin ? configuration + "(\"" + coords + "\")" : configuration + " '" + coords + "'");
                }
            }
            String out = addLines(text, "dependencies", null, lines, unit, null);
            if (managed) {
                List<String> imports = new ArrayList<>();
                for (Bom b : boms) {
                    if (!gradleNames(out, b.groupId(), b.artifactId())) {
                        String coords = b.groupId() + ":" + b.artifactId() + ":" + b.version();
                        imports.add(kotlin ? "mavenBom(\"" + coords + "\")" : "mavenBom '" + coords + "'");
                    }
                }
                out = addLines(out, "dependencyManagement", "imports", imports, unit, "dependencies");
            }
            List<String> repositories = new ArrayList<>();
            for (Repository r : repos) {
                if (!out.contains(r.url())) {
                    repositories.add(
                            kotlin
                                    ? "maven { url = uri(\"" + r.url() + "\") }"
                                    : "maven { url = uri('" + r.url() + "') }");
                }
            }
            return addRepositories(out, repositories, unit);
        }

        /** The Gradle configurations a starter's scope goes in, as Initializr writes them. */
        private static List<String> configurations(String scope) {
            return switch (scope) {
                case "runtime" -> List.of("runtimeOnly");
                case "test" -> List.of("testImplementation");
                case "provided", "compileOnly" -> List.of("compileOnly");
                case "annotationProcessor" -> List.of("compileOnly", "annotationProcessor");
                default -> List.of("implementation");
            };
        }

        private static @Nullable Block top(String text, String name) {
            for (Block b : blocks(text)) {
                if (b.parent() < 0 && b.name().equals(name)) {
                    return b;
                }
            }
            return null;
        }

        /**
         * {@code text} with {@code lines} in the top-level block {@code name} (or in its {@code inner} block when
         * given), each made when missing: a new top-level block goes after the block {@code after}, else at the end.
         */
        private static String addLines(
                String text,
                String name,
                @Nullable String inner,
                List<String> lines,
                String unit,
                @Nullable String after) {
            if (lines.isEmpty()) {
                return text;
            }
            Block outer = top(text, name);
            if (outer == null) {
                List<String> body = new ArrayList<>();
                body.add(name + " {");
                if (inner != null) {
                    body.add(unit + inner + " {");
                    lines.forEach(l -> body.add(unit + unit + l));
                    body.add(unit + "}");
                } else {
                    lines.forEach(l -> body.add(unit + l));
                }
                body.add("}");
                Block anchor = after == null ? null : top(text, after);
                if (anchor != null) {
                    int at = anchor.close() + 1;
                    return text.substring(0, at) + "\n\n" + String.join("\n", body) + text.substring(at);
                }
                String base = text.endsWith("\n") || text.isEmpty() ? text : text + "\n";
                return base + (base.isBlank() ? "" : "\n") + String.join("\n", body) + "\n";
            }
            Block target = outer;
            if (inner != null) {
                Block found = null;
                List<Block> all = blocks(text);
                int outerIndex = all.indexOf(outer);
                for (Block b : all) {
                    if (b.parent() == outerIndex && b.name().equals(inner)) {
                        found = b;
                    }
                }
                if (found == null) {
                    String closeIndent = indentAt(text, outer.close());
                    List<String> body = new ArrayList<>();
                    body.add(closeIndent + unit + inner + " {");
                    lines.forEach(l -> body.add(closeIndent + unit + unit + l));
                    body.add(closeIndent + unit + "}");
                    return insertBefore(text, outer.close(), closeIndent, body);
                }
                target = found;
            }
            String closeIndent = indentAt(text, target.close());
            String indent = childIndent(text, target, closeIndent + unit);
            List<String> indented = lines.stream().map(l -> indent + l).toList();
            return insertBefore(text, target.close(), closeIndent, indented);
        }

        /** The indent of the block's first line of its own, else {@code fallback}. */
        private static String childIndent(String text, Block b, String fallback) {
            for (String line : text.substring(b.open() + 1, b.close()).split("\n")) {
                if (!line.isBlank()) {
                    int n = 0;
                    while (n < line.length() && Character.isWhitespace(line.charAt(n))) {
                        n++;
                    }
                    String indent = line.substring(0, n);
                    return indent.isEmpty() ? fallback : indent;
                }
            }
            return fallback;
        }

        private static String addRepositories(String text, List<String> lines, String unit) {
            if (lines.isEmpty()) {
                return text;
            }
            if (top(text, "repositories") != null) {
                return addLines(text, "repositories", null, lines, unit, null);
            }
            Block deps = top(text, "dependencies");
            if (deps == null) {
                return addLines(text, "repositories", null, lines, unit, null);
            }
            List<String> body = new ArrayList<>();
            body.add("repositories {");
            body.add(unit + "mavenCentral()");
            lines.forEach(l -> body.add(unit + l));
            body.add("}");
            int lineStart = text.lastIndexOf('\n', deps.open() - 1) + 1;
            return text.substring(0, lineStart) + String.join("\n", body) + "\n\n" + text.substring(lineStart);
        }
    }
}
