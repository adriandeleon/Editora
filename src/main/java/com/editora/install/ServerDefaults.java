package com.editora.install;

import java.util.List;

/**
 * The commands Editora's built-in language servers run when the user leaves the Settings field blank, keyed by server
 * id. They live here, below {@code lsp}, because Install's own checks compare a configured command with them (is it
 * still the default, so Editora's own copy may take its place?) and Install must not depend on the language-server
 * package that launches what it installs. {@code LspServerRegistry} reads its defaults from {@link #forId}.
 */
public final class ServerDefaults {

    private ServerDefaults() {}

    public static final String DEFAULT_JAVA_COMMAND = "jdtls";

    public static final String DEFAULT_TYPESCRIPT_COMMAND = "typescript-language-server --stdio";
    public static final String DEFAULT_PYTHON_COMMAND = "pyright-langserver --stdio";
    public static final String DEFAULT_XML_COMMAND = "lemminx";
    public static final String DEFAULT_JSON_COMMAND = "vscode-json-language-server --stdio";
    public static final String DEFAULT_BASH_COMMAND = "bash-language-server start";
    public static final String DEFAULT_YAML_COMMAND = "yaml-language-server --stdio";
    public static final String DEFAULT_GO_COMMAND = "gopls";
    public static final String DEFAULT_RUST_COMMAND = "rust-analyzer";
    public static final String DEFAULT_PHP_COMMAND = "phpactor language-server";
    public static final String DEFAULT_RUBY_COMMAND = "ruby-lsp";
    public static final String DEFAULT_CLANGD_COMMAND = "clangd";
    public static final String DEFAULT_HTML_COMMAND = "vscode-html-language-server --stdio";
    public static final String DEFAULT_CSS_COMMAND = "vscode-css-language-server --stdio";
    /**
     * JetBrains' Kotlin LSP as its Homebrew formula names it; Editora's own install writes its launcher's path
     * into Settings instead. fwcd's {@code kotlin-language-server} still works as a configured command.
     */
    public static final String DEFAULT_KOTLIN_COMMAND = "kotlin-lsp --stdio";

    public static final String DEFAULT_LUA_COMMAND = "lua-language-server";

    /** The Dart analysis server, which the Dart SDK (and so Flutter's) ships: {@code dart} is all it needs. */
    public static final String DEFAULT_DART_COMMAND = "dart language-server --protocol=lsp";

    /**
     * ElixirLS (its {@code language_server.sh}) as Homebrew and most packages name it. A blank command finds Editora's
     * own install first, the one Settings → Debugging puts its debug adapter in ({@link ElixirServerInstall}).
     */
    public static final String DEFAULT_ELIXIR_COMMAND = "elixir-ls";
    /**
     * PowerShell Editor Services, started by {@code pwsh} from its {@code Start-EditorServices.ps1}: the bare default
     * finds it as the debugger does ({@code dap.PowerShellServerInstall}) and adds its arguments.
     */
    public static final String DEFAULT_POWERSHELL_COMMAND = "pwsh";

    /**
     * The Groovy server (gvy's {@code gls}, a fat jar) has no default command, like the pom.xml server: it is
     * {@code java -jar <jar>} with the jar under the config dir, which the installer writes into Settings. Blank
     * means "not installed".
     */
    public static final String DEFAULT_GROOVY_COMMAND = "";

    /**
     * Metals has no default command either: it is {@code java … -cp "<lib>/*" scala.meta.metals.Main} over the
     * classpath coursier resolved under the config dir, which the installer writes into Settings.
     */
    public static final String DEFAULT_SCALA_COMMAND = "";

    /** clojure-lsp, a native binary, from PATH unless the installer wrote its own copy's path into Settings. */
    public static final String DEFAULT_CLOJURE_COMMAND = "clojure-lsp";

    public static final String DEFAULT_DOCKERFILE_COMMAND = "docker-langserver --stdio";
    public static final String DEFAULT_SQL_COMMAND = "sqls";
    public static final String DEFAULT_TERRAFORM_COMMAND = "terraform-ls serve";
    public static final String DEFAULT_TOML_COMMAND = "taplo lsp stdio";
    public static final String DEFAULT_CSHARP_COMMAND = "csharp-ls";
    public static final String DEFAULT_TYPST_COMMAND = "tinymist lsp";
    public static final String DEFAULT_ASTRO_COMMAND = "astro-ls --stdio";

    /**
     * The Maven-aware {@code pom.xml} server (JVM lemminx + the lemminx-maven extension). It has <b>no</b>
     * built-in default command: unlike the other servers it is a Java launcher whose classpath points at the
     * install directory (under the config dir), which is only known at runtime — the install recipe writes the
     * concrete {@code java -cp "<dir>/*" org.eclipse.lemminx.XMLServerLauncher} command into Settings. Blank
     * means "not installed", so it stays unavailable and {@code pom.xml} falls back to the native XML server.
     */
    public static final String DEFAULT_MAVEN_POM_COMMAND = "";

    /**
     * The Spring Boot server (Spring Tools' standalone jar) has no default command either: it is
     * {@code java <options> -jar <jar>} with the jar under the config dir, which the installer writes into Settings.
     * Blank means "not installed", and a Spring Boot configuration file then stays on its plain language's server.
     */
    public static final String DEFAULT_SPRING_BOOT_COMMAND = "";

    /**
     * The JVM options the Spring Boot server is started with, as Spring's own VS Code launcher passes them in standalone mode:
     * a 1 GB heap; its own {@code application.properties} only (a project's must not configure the server); the
     * zip check its nested jars need on recent JDKs; and no web application, which keeps the bundled Tomcat and
     * MCP server from opening a port.
     */
    public static final List<String> SPRING_BOOT_JVM_OPTIONS = List.of(
            "-Xmx1024m",
            "-Dspring.config.location=classpath:/application.properties",
            "-Djdk.util.zip.disableZip64ExtraFieldValidation=true",
            "-Dspring.main.web-application-type=NONE",
            "-Xlog:jni+resolve=off");

    /** The default command for built-in server {@code serverId}; blank when it has none or is not built in. Pure. */
    public static String forId(String serverId) {
        return switch (serverId) {
            case "java" -> DEFAULT_JAVA_COMMAND;
            case "typescript" -> DEFAULT_TYPESCRIPT_COMMAND;
            case "python" -> DEFAULT_PYTHON_COMMAND;
            case "xml" -> DEFAULT_XML_COMMAND;
            case "json" -> DEFAULT_JSON_COMMAND;
            case "bash" -> DEFAULT_BASH_COMMAND;
            case "yaml" -> DEFAULT_YAML_COMMAND;
            case "go" -> DEFAULT_GO_COMMAND;
            case "rust" -> DEFAULT_RUST_COMMAND;
            case "php" -> DEFAULT_PHP_COMMAND;
            case "ruby" -> DEFAULT_RUBY_COMMAND;
            case "clangd" -> DEFAULT_CLANGD_COMMAND;
            case "html" -> DEFAULT_HTML_COMMAND;
            case "css" -> DEFAULT_CSS_COMMAND;
            case "kotlin" -> DEFAULT_KOTLIN_COMMAND;
            case "groovy" -> DEFAULT_GROOVY_COMMAND;
            case "scala" -> DEFAULT_SCALA_COMMAND;
            case "clojure" -> DEFAULT_CLOJURE_COMMAND;
            case "lua" -> DEFAULT_LUA_COMMAND;
            case "dockerfile" -> DEFAULT_DOCKERFILE_COMMAND;
            case "sql" -> DEFAULT_SQL_COMMAND;
            case "terraform" -> DEFAULT_TERRAFORM_COMMAND;
            case "toml" -> DEFAULT_TOML_COMMAND;
            case "csharp" -> DEFAULT_CSHARP_COMMAND;
            case "typst" -> DEFAULT_TYPST_COMMAND;
            case "astro" -> DEFAULT_ASTRO_COMMAND;
            case "dart" -> DEFAULT_DART_COMMAND;
            case "elixir" -> DEFAULT_ELIXIR_COMMAND;
            case "powershell" -> DEFAULT_POWERSHELL_COMMAND;
            case "maven-pom" -> DEFAULT_MAVEN_POM_COMMAND;
            case "spring-boot" -> DEFAULT_SPRING_BOOT_COMMAND;
            default -> "";
        };
    }
}
