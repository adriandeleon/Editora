package com.editora.build;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * Detects a Spring Boot Gradle project from its build script, so the no-jdtls Gradle Run fallback can run
 * {@code bootRun} (the Spring Boot plugin's task) instead of {@code run} (the {@code application} plugin's,
 * which a Spring Boot project often doesn't apply). Pure and unit-tested — a lightweight text sniff of the
 * Spring Boot plugin id, not a real Gradle parse.
 *
 * <p>Maven needs no equivalent: the Maven fallback launches {@code java -cp <full classpath> <mainClass>},
 * and a Spring Boot {@code @SpringBootApplication} {@code main} runs fine that way.
 *
 * <p>Also tells whether a file belongs to a Spring Boot project at all ({@link #inSpringBootProject}), which
 * decides whether its {@code application.properties} goes to the Spring Boot language server.
 */
public final class SpringBoot {

    private SpringBoot() {}

    /**
     * The Gradle build script at {@code root} ({@code build.gradle}, else {@code build.gradle.kts}) as text, for
     * the Spring Boot sniff and the application-plugin main class; {@code ""} when neither is readable.
     */
    public static String readGradleBuildFile(java.nio.file.@Nullable Path root) {
        if (root == null) {
            return "";
        }
        for (String name : List.of("build.gradle", "build.gradle.kts")) {
            Path f = root.resolve(name);
            if (Files.isRegularFile(f)) {
                try {
                    return Files.readString(f);
                } catch (IOException e) {
                    return "";
                }
            }
        }
        return "";
    }

    /** The Gradle task to run for a project whose build script is {@code buildFileText}: {@code bootRun}
     *  when the Spring Boot plugin is applied, else {@code run}. */
    public static String gradleRunTask(String buildFileText) {
        return isSpringBootGradle(buildFileText) ? "bootRun" : "run";
    }

    /** The build files whose text says whether a folder is a Spring Boot project. */
    private static final List<String> BUILD_FILES = List.of("pom.xml", "build.gradle", "build.gradle.kts");

    /** How many folders above a file {@link #inSpringBootProject} looks through for a build file. */
    private static final int MAX_LEVELS = 12;

    /**
     * A Gradle version catalog's accessor for Spring Boot: {@code libs.plugins.spring.boot} (the plugin under the
     * alias {@code spring-boot}, {@code springboot} or {@code springBoot}), {@code libs.spring.boot.starter.web} (a
     * starter). The coordinates are in {@code gradle/libs.versions.toml}; the build script names only these.
     */
    private static final java.util.regex.Pattern CATALOG_ACCESSOR =
            java.util.regex.Pattern.compile("\\b\\w+\\.(?:plugins\\.)?spring(?:\\.boot|boot|Boot)\\b");

    /**
     * Whether a Maven or Gradle build file's text uses Spring Boot: a {@code spring-boot-starter-parent} parent,
     * a Spring Boot BOM or starter dependency, or the Spring Boot Gradle plugin. Every one of those names the
     * {@code org.springframework.boot} group or a {@code spring-boot-} artifact, or (a Gradle build with a version
     * catalog) a {@linkplain #CATALOG_ACCESSOR catalog accessor} for one. Pure.
     */
    public static boolean usesSpringBoot(@Nullable String buildFileText) {
        if (buildFileText == null || buildFileText.isEmpty()) {
            return false;
        }
        return buildFileText.contains("org.springframework.boot")
                || buildFileText.contains("spring-boot-starter")
                || buildFileText.contains("spring-boot-dependencies")
                || buildFileText.contains("spring-boot-gradle-plugin")
                || CATALOG_ACCESSOR.matcher(buildFileText).find();
    }

    /** How deep below a project's root {@link #modulesUseSpringBoot} looks for a module's build file. */
    private static final int MODULE_DEPTH = 2;

    /** How many folders {@link #modulesUseSpringBoot} looks in at most: a big tree is not walked whole. */
    private static final int MAX_MODULE_FOLDERS = 400;

    /**
     * Whether a module of the project at {@code root} uses Spring Boot: a build file in a folder at most
     * {@value #MODULE_DEPTH} below it does. An aggregator {@code pom.xml} (only {@code <modules>}) or a Gradle root
     * build with Spring Boot in its subprojects alone says nothing of it itself. Hidden folders and build output are
     * skipped. Reads files: call it off the FX thread.
     */
    public static boolean modulesUseSpringBoot(@Nullable Path root) {
        if (root == null || !Files.isDirectory(root)) {
            return false;
        }
        java.util.ArrayDeque<Path> folders = new java.util.ArrayDeque<>(List.of(root));
        java.util.ArrayDeque<Integer> depths = new java.util.ArrayDeque<>(List.of(0));
        int looked = 0;
        while (!folders.isEmpty() && looked < MAX_MODULE_FOLDERS) {
            Path dir = folders.removeFirst();
            int depth = depths.removeFirst();
            looked++;
            if (depth > 0) {
                for (String name : BUILD_FILES) {
                    Path f = dir.resolve(name);
                    if (Files.isRegularFile(f) && usesSpringBoot(readQuietly(f))) {
                        return true;
                    }
                }
            }
            if (depth == MODULE_DEPTH) {
                continue;
            }
            try (java.util.stream.Stream<Path> children = Files.list(dir)) {
                for (Path child : children.sorted().toList()) {
                    String name = child.getFileName() == null
                            ? ""
                            : child.getFileName().toString();
                    if (Files.isDirectory(child, java.nio.file.LinkOption.NOFOLLOW_LINKS)
                            && !name.startsWith(".")
                            && !SKIPPED_FOLDERS.contains(name)) {
                        folders.addLast(child);
                        depths.addLast(depth + 1);
                    }
                }
            } catch (IOException | RuntimeException e) {
                // unreadable: not evidence either way
            }
        }
        return false;
    }

    /** Folders that hold no module: build output, dependencies, sources. */
    private static final java.util.Set<String> SKIPPED_FOLDERS =
            java.util.Set.of("target", "build", "out", "bin", "node_modules", "src", "gradle");

    /**
     * Whether {@code file} belongs to a Spring Boot project: a {@code pom.xml}, {@code build.gradle} or
     * {@code build.gradle.kts} in its folder or one above it ({@value #MAX_LEVELS} at most, and not above the
     * repository's root) {@linkplain #usesSpringBoot uses Spring Boot}. Looking above the nearest build file
     * finds a module whose Spring Boot parent or plugin is declared by its reactor or root build. Reads files:
     * call it off the FX thread.
     */
    public static boolean inSpringBootProject(@Nullable Path file) {
        Path dir = file == null ? null : file.toAbsolutePath().normalize().getParent();
        for (int level = 0; dir != null && level < MAX_LEVELS; level++, dir = dir.getParent()) {
            for (String name : BUILD_FILES) {
                Path f = dir.resolve(name);
                if (Files.isRegularFile(f) && usesSpringBoot(readQuietly(f))) {
                    return true;
                }
            }
            if (Files.exists(dir.resolve(".git"))) {
                return false; // the repository's root: a build above it is another project's
            }
        }
        return false;
    }

    /**
     * The project folder of {@code file}: the nearest folder at or above it with a {@code pom.xml},
     * {@code build.gradle} or {@code build.gradle.kts}, or null when there is none. Reads files: off the FX thread.
     */
    public static @Nullable Path projectRoot(@Nullable Path file) {
        Path dir = file == null ? null : file.toAbsolutePath().normalize();
        if (dir != null && !Files.isDirectory(dir)) {
            dir = dir.getParent();
        }
        for (int level = 0; dir != null && level < MAX_LEVELS; level++, dir = dir.getParent()) {
            for (String name : BUILD_FILES) {
                if (Files.isRegularFile(dir.resolve(name))) {
                    return dir;
                }
            }
        }
        return null;
    }

    /** The port a Spring Boot app listens on when its configuration names none. */
    public static final int DEFAULT_PORT = 8080;

    /**
     * The line a Spring Boot app logs when its web server is up, and the port it took: {@code Tomcat started on port
     * 8080 (http) with context path '/'} (Boot 3), {@code Tomcat started on port(s): 8080 (http)} (Boot 2), and the same
     * for Jetty, Netty and Undertow. The first number is the app's own port.
     */
    private static final Pattern STARTED_ON_PORT =
            Pattern.compile("\\b(?:Tomcat|Jetty|Netty|Undertow) started on port(?:\\(s\\))?:?\\s*(\\d{1,5})\\b");

    /**
     * The port the running app's web server says it took, from one line of its console ({@link #STARTED_ON_PORT}),
     * else null: the live port, which {@code --server.port}, a profile's file or port 0 can make differ from
     * {@link #serverPort}. Pure.
     */
    public static @Nullable Integer startedPort(String line) {
        if (!line.contains(" started on port")) { // cheap: every console line of a Spring Boot run comes here
            return null;
        }
        Matcher m = STARTED_ON_PORT.matcher(line);
        if (!m.find()) {
            return null;
        }
        int port = Integer.parseInt(m.group(1));
        return port > 0 && port <= 65_535 ? port : null;
    }

    /**
     * The port {@code project}'s app listens on with the profiles its own configuration files activate: {@link
     * #serverPort(Path, List, List)} with none named at launch.
     */
    public static int serverPort(@Nullable Path project) {
        return serverPort(project, List.of(), List.of());
    }

    /** {@link #serverPort(Path, List, List)} with no profiles included at launch. */
    public static int serverPort(@Nullable Path project, List<String> active) {
        return serverPort(project, active, List.of());
    }

    /** {@link #serverPort(Path, List, List, Function)} with nothing known about the launch's properties. */
    public static int serverPort(@Nullable Path project, List<String> active, List<String> include) {
        return serverPort(project, active, include, name -> null);
    }

    /**
     * The port {@code project}'s app listens on when it runs with the profiles {@code active} and {@code include} name
     * at launch (each empty: the project's files decide, {@link #profiles}): {@code server.port} as Spring Boot reads
     * it from {@code src/main/resources}, else {@link #DEFAULT_PORT}. A profile's {@code application-<profile>} file
     * beats the main one, the last profile's beats an earlier one's, a {@code config/} folder's file beats its
     * parent's, {@code .properties} beats YAML in one folder, and a later document of a multi-document file ({@code
     * ---}, or {@code #---} in a {@code .properties} file) beats an earlier one; a document for other profiles ({@code
     * spring.config.activate.on-profile}) is skipped. A placeholder ({@code ${PORT:8081}}) is resolved as Spring Boot
     * would: {@code launch}'s value for the name (the launch's arguments, options and environment), else the
     * configuration files' own, else its default; nested ones too. A value that is still no number, or {@code 0} (a
     * random port), counts as none, and the next file down is read. Reads files: off the FX thread.
     */
    public static int serverPort(
            @Nullable Path project,
            List<String> active,
            List<String> include,
            Function<String, @Nullable String> launch) {
        if (project == null) {
            return DEFAULT_PORT;
        }
        List<String> profiles = profiles(project, active, include);
        List<Path> files = configFiles(project, profiles);
        Function<String, @Nullable String> lookup = name -> {
            String v = launch.apply(name);
            return v != null ? v : property(files, name, profiles);
        };
        for (Path file : files) {
            Integer port =
                    port(resolve(fileValues(file, SERVER_PORT::equals, profiles).get(SERVER_PORT), lookup, 0));
            if (port != null) {
                return port;
            }
        }
        return DEFAULT_PORT;
    }

    /** The value of {@code key} in the first of {@code files} that sets it, else null. Reads files. */
    private static @Nullable String property(List<Path> files, String key, List<String> profiles) {
        for (Path file : files) {
            String v = fileValues(file, key::equals, profiles).get(key);
            if (v != null) {
                return v;
            }
        }
        return null;
    }

    /** How deep placeholders may nest, or refer to one another, before giving up (a cycle ends there). */
    private static final int MAX_PLACEHOLDER_DEPTH = 8;

    /**
     * {@code value} with a placeholder that is all of it ({@code ${NAME}} or {@code ${NAME:default}}) resolved:
     * {@code lookup}'s value for {@code NAME}, else the default, each resolved in turn; null when neither is there.
     * Any other value as it is. Pure, given {@code lookup}.
     */
    public static @Nullable String resolve(
            @Nullable String value, Function<String, @Nullable String> lookup, int depth) {
        if (value == null || !value.startsWith("${") || !value.endsWith("}")) {
            return value;
        }
        if (depth >= MAX_PLACEHOLDER_DEPTH) {
            return null;
        }
        String inner = value.substring(2, value.length() - 1);
        int colon = -1;
        for (int i = 0, nest = 0; i < inner.length() && colon < 0; i++) {
            char c = inner.charAt(i);
            if (c == '{') {
                nest++;
            } else if (c == '}') {
                nest--;
            } else if (c == ':' && nest == 0) {
                colon = i;
            }
        }
        String name = (colon < 0 ? inner : inner.substring(0, colon)).strip();
        String found = name.isEmpty() ? null : lookup.apply(name);
        if (found != null) {
            return resolve(found, lookup, depth + 1);
        }
        return colon < 0 ? null : resolve(inner.substring(colon + 1), lookup, depth + 1);
    }

    private static final String SERVER_PORT = "server.port";
    private static final String PROFILES_ACTIVE = "spring.profiles.active";
    private static final String PROFILES_INCLUDE = "spring.profiles.include";
    private static final String PROFILES_GROUP = "spring.profiles.group.";
    private static final String ON_PROFILE = "spring.config.activate.on-profile";
    private static final String LEGACY_ON_PROFILE = "spring.profiles"; // Boot 2.3 and older
    private static final List<String> EXTENSIONS = List.of("properties", "yml", "yaml"); // the first wins

    /** The profile Spring Boot activates when nothing activates one. */
    public static final String DEFAULT_PROFILE = "default";

    /**
     * The profiles {@code project}'s app runs with, the one that wins last, as Spring Boot works them out: the
     * included ones ({@code include}, else the main files' {@code spring.profiles.include}), then the active ones
     * ({@code active}, else the main files' {@code spring.profiles.active}), else {@code default}; each followed by
     * the members of its group ({@code spring.profiles.group.<name>}, in the main files), and theirs. Reads files.
     */
    public static List<String> profiles(Path project, List<String> active, List<String> include) {
        Map<String, String> main = new HashMap<>();
        List<Path> files = configFiles(project, List.of());
        for (int i = files.size() - 1; i >= 0; i--) { // the one that wins last
            main.putAll(fileValues(
                    files.get(i),
                    k -> k.equals(PROFILES_ACTIVE) || k.equals(PROFILES_INCLUDE) || k.startsWith(PROFILES_GROUP),
                    List.of()));
        }
        List<String> named =
                new ArrayList<>(include.isEmpty() ? SpringBootRun.profileNames(main.get(PROFILES_INCLUDE)) : include);
        named.addAll(active.isEmpty() ? SpringBootRun.profileNames(main.get(PROFILES_ACTIVE)) : active);
        if (named.isEmpty()) {
            named.add(DEFAULT_PROFILE);
        }
        List<String> out = new ArrayList<>();
        for (String p : named) {
            expand(p, main, out);
        }
        return out;
    }

    /** Adds {@code profile} to {@code out}, then its group's members and theirs; each once, so a cycle ends. */
    private static void expand(String profile, Map<String, String> main, List<String> out) {
        if (out.contains(profile)) {
            return;
        }
        out.add(profile);
        for (String member : SpringBootRun.profileNames(main.get(PROFILES_GROUP + profile))) {
            expand(member, main, out);
        }
    }

    /** {@code project}'s configuration files for {@code profiles}, the one that wins first. Pure (paths only). */
    static List<Path> configFiles(Path project, List<String> profiles) {
        Path resources = project.resolve("src/main/resources");
        List<Path> folders = List.of(resources.resolve("config"), resources);
        List<Path> out = new ArrayList<>();
        for (int i = profiles.size() - 1; i >= 0; i--) {
            for (Path folder : folders) {
                for (String ext : EXTENSIONS) {
                    out.add(folder.resolve("application-" + profiles.get(i) + "." + ext));
                }
            }
        }
        for (Path folder : folders) {
            for (String ext : EXTENSIONS) {
                out.add(folder.resolve("application." + ext));
            }
        }
        return out;
    }

    private static Map<String, String> fileValues(Path file, Predicate<String> wanted, List<String> active) {
        Path name = file.getFileName();
        if (name == null || !Files.isRegularFile(file)) {
            return Map.of();
        }
        String text = readQuietly(file);
        return name.toString().endsWith(".properties")
                ? propertiesValues(text, wanted, active)
                : yamlValues(text, wanted, active);
    }

    /** {@code server.port=N} (or {@code :} {@code N}) on a line of a {@code .properties} text, else null. Pure. */
    static @Nullable Integer propertiesPort(String text) {
        return port(propertiesValues(text, SERVER_PORT::equals, List.of()).get(SERVER_PORT));
    }

    /**
     * {@code port: N} indented under a {@code server:} at the start of a line of a YAML text, else null. Read line by
     * line, so no text can make it slow. Pure.
     */
    static @Nullable Integer yamlPort(String text) {
        return port(yamlValues(text, SERVER_PORT::equals, List.of()).get(SERVER_PORT));
    }

    /**
     * The {@code wanted} keys' values in a {@code .properties} text for the {@code active} profiles, each from its
     * last document ({@code #---} or {@code !---} between them) that is for them and sets it. A list's items ({@code
     * key[0]=a}, {@code key[1]=b}) are one comma-separated value. Pure.
     */
    static Map<String, String> propertiesValues(String text, Predicate<String> wanted, List<String> active) {
        Map<String, String> found = new HashMap<>();
        Map<String, String> doc = new HashMap<>();
        for (String line : (text + "\n#---").split("\\R")) {
            String s = line.strip();
            if (s.equals("#---") || s.equals("!---")) {
                endDocument(doc, active, found);
                continue;
            }
            if (s.isEmpty() || s.charAt(0) == '#' || s.charAt(0) == '!') {
                continue;
            }
            int sep = indexOfAny(s, '=', ':');
            if (sep > 0) {
                String k = s.substring(0, sep).strip();
                String value = s.substring(sep + 1).strip();
                String listed = k.endsWith("]") && k.indexOf('[') > 0 ? k.substring(0, k.indexOf('[')) : null;
                if (listed != null && wanted.test(listed)) {
                    doc.merge(listed, value, (a, b) -> a + "," + b);
                } else if (wanted.test(k) || k.equals(ON_PROFILE)) {
                    doc.put(k, value);
                }
            }
        }
        return found;
    }

    /** Ends a document: its values count when it is for the {@code active} profiles. */
    private static void endDocument(Map<String, String> doc, List<String> active, Map<String, String> found) {
        if (forProfiles(doc, active)) {
            doc.remove(ON_PROFILE);
            doc.remove(LEGACY_ON_PROFILE);
            found.putAll(doc);
        }
        doc.clear();
    }

    /** How deep a YAML key may nest and still be read: deeper ones are never a key this class looks for. */
    private static final int MAX_YAML_DEPTH = 12;

    /**
     * The {@code wanted} dotted keys' values in a YAML text for the {@code active} profiles, nested ({@code server:}
     * then an indented {@code port: N}) or dotted ({@code server.port: N}), each from its last document ({@code ---}
     * between them) that is for them and sets it. A list's items ({@code - a} lines, or {@code [a, b]}) are one
     * comma-separated value. Read line by line, so no text can make it slow. Pure.
     */
    static Map<String, String> yamlValues(String text, Predicate<String> wanted, List<String> active) {
        Map<String, String> found = new HashMap<>();
        Map<String, String> doc = new HashMap<>();
        List<int[]> indents = new ArrayList<>(); // the open parents' indents, outermost first
        List<@Nullable String> paths = new ArrayList<>(); // and their dotted paths (null: too deep to matter)
        for (String line : (text + "\n---").split("\\R")) {
            if (line.equals("---") || line.startsWith("--- ")) {
                endDocument(doc, active, found);
                indents.clear();
                paths.clear();
                continue;
            }
            String s = line.strip();
            if (s.isEmpty() || s.startsWith("#")) {
                continue;
            }
            int indent = line.length() - line.stripLeading().length();
            boolean item = s.equals("-") || s.startsWith("- ");
            // A list's items may sit at their key's own indent: only a deeper parent is closed by one.
            while (!indents.isEmpty() && indents.get(indents.size() - 1)[0] >= indent + (item ? 1 : 0)) {
                indents.remove(indents.size() - 1);
                paths.remove(paths.size() - 1);
            }
            String parent = paths.isEmpty() ? "" : paths.get(paths.size() - 1);
            if (item) {
                String value = unquote(uncomment(s.substring(1).strip()));
                if (parent != null && !parent.isEmpty() && !value.isEmpty() && wanted.test(parent)) {
                    doc.merge(parent, value, (a, b) -> a + "," + b);
                }
                continue;
            }
            int colon = s.indexOf(": ");
            boolean opens = colon < 0 && s.endsWith(":");
            if (colon < 0 && !opens) {
                continue;
            }
            String k = unquote(s.substring(0, opens ? s.length() - 1 : colon).strip());
            String path =
                    parent == null || paths.size() >= MAX_YAML_DEPTH ? null : parent.isEmpty() ? k : parent + "." + k;
            String value = opens ? "" : uncomment(s.substring(colon + 2));
            if (value.isEmpty()) {
                indents.add(new int[] {indent});
                paths.add(path);
            } else if (path != null
                    && (wanted.test(path) || path.equals(ON_PROFILE) || path.equals(LEGACY_ON_PROFILE))) {
                doc.put(path, flowList(unquote(value)));
            }
        }
        return found;
    }

    /** A YAML flow list ({@code [a, "b"]}) as one comma-separated value; any other value as it is. */
    private static String flowList(String value) {
        if (!value.startsWith("[") || !value.endsWith("]")) {
            return value;
        }
        List<String> items = new ArrayList<>();
        for (String item : value.substring(1, value.length() - 1).split(",")) {
            items.add(unquote(item.strip()));
        }
        return String.join(",", items);
    }

    /**
     * Whether a document is for the {@code active} profiles: it names none ({@code spring.config.activate.on-profile}),
     * or one of its comma-separated expressions holds, where {@code a | b} is either, {@code a & b} both and {@code !a}
     * not {@code a}.
     */
    private static boolean forProfiles(Map<String, String> doc, List<String> active) {
        String on = doc.getOrDefault(ON_PROFILE, doc.get(LEGACY_ON_PROFILE));
        if (on == null || on.isBlank()) {
            return true;
        }
        for (String expression : on.split(",")) {
            for (String either : expression.split("\\|")) {
                boolean all = true;
                for (String term : either.split("&")) {
                    String t = term.strip().replace("(", "").replace(")", "");
                    boolean not = t.startsWith("!");
                    String name = not ? t.substring(1).strip() : t;
                    all &= !name.isEmpty() && active.contains(name) != not;
                }
                if (all) {
                    return true;
                }
            }
        }
        return false;
    }

    private static int indexOfAny(String s, char a, char b) {
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == a || s.charAt(i) == b) {
                return i;
            }
        }
        return -1;
    }

    /** A YAML value without its trailing {@code # comment}. */
    private static String uncomment(String value) {
        int hash = value.indexOf(" #");
        return (hash < 0 ? value : value.substring(0, hash)).strip();
    }

    private static String unquote(String s) {
        return s.length() >= 2 && (s.charAt(0) == '"' || s.charAt(0) == '\'') && s.charAt(s.length() - 1) == s.charAt(0)
                ? s.substring(1, s.length() - 1)
                : s;
    }

    /** A literal port number (1–65535), else null: a placeholder or {@code 0} is no port. */
    private static @Nullable Integer port(@Nullable String value) {
        if (value == null) {
            return null;
        }
        String v = value.strip();
        if (v.isEmpty() || v.length() > 5 || !v.chars().allMatch(Character::isDigit)) {
            return null;
        }
        int port = Integer.parseInt(v);
        return port > 0 && port <= 65_535 ? port : null;
    }

    private static String readQuietly(Path f) {
        if (!Files.isRegularFile(f)) {
            return "";
        }
        try {
            return Files.readString(f);
        } catch (IOException | RuntimeException e) {
            return ""; // unreadable or not UTF-8: not evidence either way
        }
    }

    /** Whether {@code buildFileText} applies the Spring Boot Gradle plugin. */
    public static boolean isSpringBootGradle(String buildFileText) {
        if (buildFileText == null) {
            return false;
        }
        return buildFileText.contains("org.springframework.boot")
                || buildFileText.contains("spring-boot-gradle-plugin")
                || CATALOG_PLUGIN.matcher(buildFileText).find();
    }

    /** A version catalog's accessor for the Spring Boot Gradle plugin: {@code libs.plugins.spring.boot}. */
    private static final java.util.regex.Pattern CATALOG_PLUGIN =
            java.util.regex.Pattern.compile("\\b\\w+\\.plugins\\.spring(?:\\.boot|boot|Boot)\\b");
}
