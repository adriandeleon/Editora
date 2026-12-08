package com.editora.build;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;

/**
 * Spring Initializr (start.spring.io): what it offers a new Spring Boot project, read from its metadata API, and
 * the address of the project it makes from the choices made. The New Spring Boot Project wizard asks for the
 * metadata, shows it, and downloads the zip {@link #starterZip} names. Pure.
 */
public final class SpringInitializr {

    /** The public Initializr. */
    public static final String DEFAULT_URL = "https://start.spring.io";

    /** The metadata format this reads: the newest at the time of writing, which every Initializr since 2023 answers. */
    public static final String METADATA_ACCEPT = "application/vnd.initializr.v2.3+json";

    /** Bigger than any metadata answer (78 KB, December 2026) is likely to grow to. */
    public static final long MAX_METADATA_BYTES = 4L * 1024 * 1024;

    /** Bigger than any generated project (15 KB for one with two starters) is likely to grow to. */
    public static final long MAX_ZIP_BYTES = 32L * 1024 * 1024;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final Pattern PACKAGE = Pattern.compile("[A-Za-z_$][A-Za-z0-9_$]*(\\.[A-Za-z_$][A-Za-z0-9_$]*)*");

    private SpringInitializr() {}

    /** One value of a choice: its id (what the request sends) and its name (what the wizard shows). */
    public record Option(String id, String name) {}

    /** A choice and the value it starts on. */
    public record Choice(List<Option> values, String defaultId) {
        public Choice {
            values = List.copyOf(values);
        }

        /** The default, or the first value when the default is not one of them; null when there are none. */
        public @Nullable Option initial() {
            for (Option o : values) {
                if (o.id().equals(defaultId)) {
                    return o;
                }
            }
            return values.isEmpty() ? null : values.get(0);
        }
    }

    /**
     * The starters that match {@code query} (case ignored), best first: the name itself, a name that starts with it,
     * a word of the name that does, then the id, a match inside a name or id, and last the group or description.
     * Within a rank, Initializr's order. So {@code h2} puts H2 Database before OAuth2 Client. A blank query keeps all.
     */
    public static List<Starter> search(List<Starter> starters, @Nullable String query) {
        String q = query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) {
            return List.copyOf(starters);
        }
        List<List<Starter>> ranks = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            ranks.add(new ArrayList<>());
        }
        for (Starter s : starters) {
            int rank = rank(s, q);
            if (rank >= 0) {
                ranks.get(rank).add(s);
            }
        }
        List<Starter> out = new ArrayList<>();
        ranks.forEach(out::addAll);
        return out;
    }

    private static int rank(Starter s, String q) {
        String name = s.name().toLowerCase(Locale.ROOT);
        String id = s.id().toLowerCase(Locale.ROOT);
        if (name.equals(q)) {
            return 0;
        }
        if (name.startsWith(q)) {
            return 1;
        }
        if (startsAWord(name, q)) {
            return 2;
        }
        if (id.equals(q) || id.startsWith(q) || startsAWord(id, q)) {
            return 3;
        }
        if (name.contains(q)) {
            return 4;
        }
        if (id.contains(q)) {
            return 5;
        }
        return (s.group() + " " + s.description()).toLowerCase(Locale.ROOT).contains(q) ? 6 : -1;
    }

    /** Whether {@code q} is found in {@code text} just after a character that is not a letter or digit. */
    private static boolean startsAWord(String text, String q) {
        for (int i = text.indexOf(q); i >= 0; i = text.indexOf(q, i + 1)) {
            if (i == 0 || !Character.isLetterOrDigit(text.charAt(i - 1))) {
                return true;
            }
        }
        return false;
    }

    /**
     * A starter: its id, name, description, the group it is listed in, and the Boot versions it works with
     * ({@code [4.0.0,4.3.0-M1)}; blank: all).
     */
    public record Starter(String id, String name, String description, String group, String versionRange) {
        /** Whether it works with Boot {@code bootVersion}. */
        public boolean worksWith(String bootVersion) {
            return compatible(versionRange, bootVersion);
        }
    }

    /**
     * What Initializr offers: the project types (Maven, Gradle with Groovy, Gradle with Kotlin), Boot versions,
     * Java versions, languages, packagings and configuration formats, the starters, and the coordinates it
     * suggests.
     */
    public record Metadata(
            Choice types,
            Choice bootVersions,
            Choice javaVersions,
            Choice languages,
            Choice packagings,
            Choice configFormats,
            List<Starter> starters,
            String groupId,
            String artifactId) {
        public Metadata {
            starters = List.copyOf(starters);
        }
    }

    /** Reads the metadata answer. Only project types that make a whole project (a zip) are kept. */
    public static Metadata parse(String json) throws IOException {
        JsonNode root = MAPPER.readTree(json);
        if (root == null || !root.isObject()) {
            throw new IOException("not Initializr metadata");
        }
        List<Option> types = new ArrayList<>();
        for (JsonNode t : root.path("type").path("values")) {
            String format = t.path("tags").path("format").asText("");
            String action = t.path("action").asText("");
            if (format.equals("project") || (format.isEmpty() && action.endsWith(".zip"))) {
                types.add(new Option(t.path("id").asText(""), t.path("name").asText("")));
            }
        }
        List<Starter> starters = new ArrayList<>();
        for (JsonNode group : root.path("dependencies").path("values")) {
            String groupName = group.path("name").asText("");
            for (JsonNode d : group.path("values")) {
                String id = d.path("id").asText("");
                if (!id.isEmpty()) {
                    starters.add(new Starter(
                            id,
                            d.path("name").asText(id),
                            d.path("description").asText(""),
                            groupName,
                            d.path("versionRange").asText("")));
                }
            }
        }
        String typeDefault = root.path("type").path("default").asText("");
        Choice typeChoice = new Choice(types, typeDefault);
        if (types.isEmpty() || root.path("bootVersion").path("values").isEmpty()) {
            throw new IOException("Initializr metadata names no project type or Boot version");
        }
        return new Metadata(
                typeChoice,
                choice(root.path("bootVersion")),
                choice(root.path("javaVersion")),
                choice(root.path("language")),
                choice(root.path("packaging")),
                choice(root.path("configurationFileFormat")),
                starters,
                root.path("groupId").path("default").asText("com.example"),
                root.path("artifactId").path("default").asText("demo"));
    }

    private static Choice choice(JsonNode node) {
        List<Option> values = new ArrayList<>();
        for (JsonNode v : node.path("values")) {
            String id = v.path("id").asText("");
            if (!id.isEmpty()) {
                values.add(new Option(id, v.path("name").asText(id)));
            }
        }
        return new Choice(values, node.path("default").asText(""));
    }

    /** The message of an Initializr error answer ({@code {"message": "Unknown dependency 'x'"}}), or null. */
    public static @Nullable String errorMessage(@Nullable String body) {
        if (body == null || body.isBlank()) {
            return null;
        }
        try {
            JsonNode root = MAPPER.readTree(body);
            String message = root == null ? "" : root.path("message").asText("");
            return message.isBlank() ? null : message;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** What the wizard asks for: a project type, the versions and formats, its coordinates, and its starters. */
    public record Request(
            String type,
            String bootVersion,
            String javaVersion,
            String language,
            String packaging,
            String configFormat,
            String groupId,
            String artifactId,
            String packageName,
            List<String> dependencies) {
        public Request {
            dependencies = List.copyOf(dependencies);
        }

        /** The first thing wrong with it, as a field name ({@code groupId}, {@code artifactId}, {@code package}), or null. */
        public @Nullable String firstProblem() {
            if (!isValidCoordinate(groupId, true)) {
                return "groupId";
            }
            if (!isValidCoordinate(artifactId, false)) {
                return "artifactId";
            }
            if (!PACKAGE.matcher(packageName).matches()) {
                return "package";
            }
            return null;
        }
    }

    /**
     * Whether {@code s} is a usable groupId ({@code dotted}: dots between its parts) or artifactId (no dots, as it
     * also names the folder and the main class): Maven's characters, which Gradle accepts too.
     */
    static boolean isValidCoordinate(String s, boolean dotted) {
        return s != null
                && s.matches("[A-Za-z0-9_\\-.]+")
                && (dotted || !s.contains("."))
                && !s.startsWith(".")
                && !s.endsWith(".")
                && !s.contains("..");
    }

    /**
     * The package a project's code goes in, from its group and artifact ({@code com.example} and {@code
     * order-service} → {@code com.example.orderservice}), as Initializr derives it.
     */
    public static String defaultPackage(String groupId, String artifactId) {
        List<String> parts = new ArrayList<>();
        for (String part : (groupId.strip() + "." + artifactId.strip()).split("\\.")) {
            String clean = part.replaceAll("[^A-Za-z0-9_]", "").toLowerCase(Locale.ROOT);
            if (clean.isEmpty()) {
                continue;
            }
            parts.add(Character.isDigit(clean.charAt(0)) ? "_" + clean : clean);
        }
        return String.join(".", parts);
    }

    /** The address of the zip of the project {@code request} describes, unpacking into a folder named after it. */
    public static URI starterZip(String base, Request request) {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("type", request.type());
        query.put("bootVersion", request.bootVersion());
        query.put("javaVersion", request.javaVersion());
        query.put("language", request.language());
        query.put("packaging", request.packaging());
        query.put("configurationFileFormat", request.configFormat());
        query.put("groupId", request.groupId());
        query.put("artifactId", request.artifactId());
        query.put("name", request.artifactId());
        query.put("packageName", request.packageName());
        query.put("baseDir", request.artifactId());
        if (!request.dependencies().isEmpty()) {
            query.put("dependencies", String.join(",", request.dependencies()));
        }
        StringBuilder url = new StringBuilder(strip(base)).append("/starter.zip");
        char sep = '?';
        for (Map.Entry<String, String> e : query.entrySet()) {
            if (e.getValue() == null || e.getValue().isBlank()) {
                continue;
            }
            url.append(sep)
                    .append(e.getKey())
                    .append('=')
                    .append(URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8));
            sep = '&';
        }
        return URI.create(url.toString());
    }

    /**
     * The address of what each starter is for Boot {@code bootVersion} (its coordinates, scope, BOM and repository),
     * or for Initializr's default version when null.
     */
    public static URI dependencies(String base, @Nullable String bootVersion) {
        return URI.create(strip(base)
                + "/dependencies"
                + (bootVersion == null || bootVersion.isBlank()
                        ? ""
                        : "?bootVersion=" + URLEncoder.encode(bootVersion.strip(), StandardCharsets.UTF_8)));
    }

    /** The address of the metadata. */
    public static URI metadata(String base) {
        return URI.create(strip(base) + "/metadata/client");
    }

    private static String strip(String base) {
        String b = base == null || base.isBlank() ? DEFAULT_URL : base.strip();
        return b.endsWith("/") ? b.substring(0, b.length() - 1) : b;
    }

    /** The build tool of a project type ({@code maven-project} → Maven, {@code gradle-project-kotlin} → Gradle). */
    public static @Nullable BuildTool buildOf(String type) {
        String t = type == null ? "" : type.toLowerCase(Locale.ROOT);
        return t.startsWith("maven") ? BuildTool.MAVEN : t.startsWith("gradle") ? BuildTool.GRADLE : null;
    }

    // --- Boot version ranges --------------------------------------------------------------------------

    /**
     * Whether Boot {@code version} is in {@code range}: Initializr's form, {@code [4.0.0,4.3.0-M1)} with either
     * bracket, or a bare version meaning "this one or later". A blank or unreadable range allows every version.
     */
    public static boolean compatible(@Nullable String range, String version) {
        if (range == null || range.isBlank()) {
            return true;
        }
        String r = range.strip();
        if (!r.startsWith("[") && !r.startsWith("(")) {
            return compare(version, r) >= 0;
        }
        int comma = r.indexOf(',');
        if (comma < 0 || !(r.endsWith("]") || r.endsWith(")"))) {
            return true;
        }
        String low = r.substring(1, comma).strip();
        String high = r.substring(comma + 1, r.length() - 1).strip();
        if (!low.isEmpty()) {
            int c = compare(version, low);
            if (c < 0 || (c == 0 && r.startsWith("("))) {
                return false;
            }
        }
        if (!high.isEmpty()) {
            int c = compare(version, high);
            return c < 0 || (c == 0 && r.endsWith("]"));
        }
        return true;
    }

    private static final Pattern VERSION = Pattern.compile("(\\d+)(?:\\.(\\d+))?(?:\\.(\\d+))?(?:[.\\-]?(.*))?");

    /**
     * Orders two Boot versions as Initializr does: by number, then milestones before release candidates before
     * snapshots before the release ({@code 4.3.0-M1 < 4.3.0-RC1 < 4.3.0-SNAPSHOT < 4.3.0}).
     */
    static int compare(String a, String b) {
        long[] x = parts(a);
        long[] y = parts(b);
        for (int i = 0; i < x.length; i++) {
            if (x[i] != y[i]) {
                return Long.compare(x[i], y[i]);
            }
        }
        return 0;
    }

    /** major, minor, patch, qualifier rank, qualifier number. */
    private static long[] parts(String v) {
        Matcher m = VERSION.matcher(v == null ? "" : v.strip());
        if (!m.matches()) {
            return new long[] {0, 0, 0, 0, 0};
        }
        String q = m.group(4) == null ? "" : m.group(4).toUpperCase(Locale.ROOT);
        long rank;
        String rest;
        if (q.isEmpty() || q.equals("RELEASE") || q.equals("FINAL")) {
            rank = 4;
            rest = "";
        } else if (q.contains("SNAPSHOT")) {
            rank = 3;
            rest = "";
        } else if (q.startsWith("RC")) {
            rank = 2;
            rest = q.substring(2);
        } else if (q.startsWith("M")) {
            rank = 1;
            rest = q.substring(1);
        } else {
            rank = 0;
            rest = "";
        }
        return new long[] {num(m.group(1)), num(m.group(2)), num(m.group(3)), rank, num(rest)};
    }

    private static long num(@Nullable String s) {
        String digits = s == null ? "" : s.replaceAll("\\D", "");
        try {
            return digits.isEmpty() ? 0 : Long.parseLong(digits);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
