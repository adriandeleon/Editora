package com.editora.lsp;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.jspecify.annotations.Nullable;

/**
 * The Spring Boot language server from Spring Tools (its standalone jar, EPL): completion, hover and checks for a
 * Spring Boot project's {@code application*.properties} and {@code application*.yml}, driven by the configuration
 * metadata of the libraries on the project's classpath.
 *
 * <p>It serves only those files, and only in a Spring Boot project: they are routed to it by file name, as a
 * {@code pom.xml} is routed to the Maven server, under the route ids {@link #PROPERTIES_LANGUAGE_ID} and
 * {@link #YAML_LANGUAGE_ID} (the language ids VS Code's Spring Boot extension sends, which the server keys its
 * handling on). The buffer's editor language stays {@code properties} or {@code yaml}, so highlighting and folding
 * are untouched.
 *
 * <p>Runs in standalone mode: the server builds its own Maven or Gradle model of the project named by
 * {@code -Dspring.boot.ls.project.dir} ({@link #withProjectDir}), with no extension bundle inside jdtls. Pure.
 */
public final class SpringBootServer {

    /** The server id. */
    public static final String SERVER_ID = "spring-boot";

    /** The route (and protocol) language id of a Spring Boot {@code .properties} file. */
    public static final String PROPERTIES_LANGUAGE_ID = "spring-boot-properties";

    /**
     * The route id a Spring Boot project's {@code .java} file is opened under on the Spring Boot server, as the
     * <i>companion</i> of jdtls (see {@code LspCompanions}); the server is sent {@code java}.
     */
    public static final String JAVA_LANGUAGE_ID = "spring-boot-java";

    /**
     * The route id a Spring Boot project's {@code pom.xml} is opened under on the Spring Boot server, as the companion
     * of lemminx: the server offers the Spring Boot patch upgrade on it ({@link SpringBootUpgrade}). It is sent
     * {@code xml}.
     */
    public static final String POM_LANGUAGE_ID = "spring-boot-pom";

    /** The route (and protocol) language id of a Spring Boot {@code .yml} or {@code .yaml} file. */
    public static final String YAML_LANGUAGE_ID = "spring-boot-properties-yaml";

    /**
     * The JVM options the server is started with, as Spring's own VS Code launcher passes them in standalone mode:
     * a 1 GB heap; its own {@code application.properties} only (a project's must not configure the server); the
     * zip check its nested jars need on recent JDKs; and no web application, which keeps the bundled Tomcat and
     * MCP server from opening a port.
     */
    public static final List<String> JVM_OPTIONS = List.of(
            "-Xmx1024m",
            "-Dspring.config.location=classpath:/application.properties",
            "-Djdk.util.zip.disableZip64ExtraFieldValidation=true",
            "-Dspring.main.web-application-type=NONE",
            "-Xlog:jni+resolve=off");

    /**
     * The settings the server is sent ({@code workspace/didChangeConfiguration}, section {@code boot-java}): its
     * live data looks among all of this user's local JVMs (through the attach API, which reaches only the user's own
     * processes), not only those it recognises as Spring Boot apps by itself, so it finds the app Editora started at
     * once. It connects to none of them unless asked: Editora asks for the app it started, by its pid.
     */
    public static java.util.Map<String, Object> settings() {
        return java.util.Map.of(
                "boot-java", java.util.Map.of("live-information", java.util.Map.of("all-local-java-processes", true)));
    }

    /** The system property that names the project the standalone server models. */
    static final String PROJECT_DIR_PROPERTY = "-Dspring.boot.ls.project.dir=";

    private SpringBootServer() {}

    /**
     * Whether {@code fileName} is a Spring Boot configuration file: {@code application.properties},
     * {@code application-<profile>.yml}, {@code bootstrap.yaml} and so on (case-insensitive). Takes the bare file
     * name, not a path.
     */
    public static boolean isConfigFile(@Nullable String fileName) {
        return routeLanguageId(fileName) != null;
    }

    /** The route language id for a configuration file {@code fileName}, or null when it is not one. */
    public static @Nullable String routeLanguageId(@Nullable String fileName) {
        if (fileName == null) {
            return null;
        }
        String name = fileName.toLowerCase(Locale.ROOT);
        if (!name.startsWith("application") && !name.startsWith("bootstrap")) {
            return null;
        }
        String base = name.startsWith("application")
                ? name.substring("application".length())
                : name.substring("bootstrap".length());
        int dot = base.lastIndexOf('.');
        if (dot < 0) {
            return null;
        }
        String profile = base.substring(0, dot);
        if (!profile.isEmpty() && (profile.charAt(0) != '-' || profile.length() == 1)) {
            return null; // applicationContext.xml, application_old.properties: not Boot's naming
        }
        return switch (base.substring(dot + 1)) {
            case "properties" -> PROPERTIES_LANGUAGE_ID;
            case "yml", "yaml" -> YAML_LANGUAGE_ID;
            default -> null;
        };
    }

    /** Whether {@code languageId} is one of this server's route ids. */
    public static boolean isRouteLanguage(@Nullable String languageId) {
        return PROPERTIES_LANGUAGE_ID.equals(languageId) || YAML_LANGUAGE_ID.equals(languageId);
    }

    /**
     * {@code argv} with {@code -Dspring.boot.ls.project.dir=<root>} inserted before its {@code -jar}, replacing
     * one already there. Unchanged when it has no {@code -jar} (a command the user wrote some other way).
     */
    public static List<String> withProjectDir(List<String> argv, Path root) {
        int jar = argv.indexOf("-jar");
        if (jar < 0) {
            return argv;
        }
        List<String> out = new ArrayList<>(argv.size() + 1);
        for (int i = 0; i < argv.size(); i++) {
            if (i == jar) {
                out.add(PROJECT_DIR_PROPERTY + root.toAbsolutePath().normalize());
            }
            String arg = argv.get(i);
            if (i < jar && arg.startsWith(PROJECT_DIR_PROPERTY)) {
                continue;
            }
            out.add(arg);
        }
        return List.copyOf(out);
    }

    /** The jar a {@code java … -jar <jar>} command runs, or null when it has none. */
    public static @Nullable Path jarOf(List<String> argv) {
        int jar = argv.indexOf("-jar");
        return jar < 0 || jar + 1 >= argv.size() ? null : Path.of(argv.get(jar + 1));
    }
}
