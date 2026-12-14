package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.editora.config.Settings;
import com.editora.install.ElixirServerInstall;
import com.editora.install.MavenServerInstall;
import com.editora.install.PowerShellServerInstall;
import com.editora.install.TypeScriptServerInstall;
import com.editora.install.WebServerInstall;
import com.editora.install.XmlServerInstall;
import com.editora.lsp.CustomServers;
import com.editora.lsp.JvmServerCommand;
import com.editora.lsp.LspServerRegistry;
import com.editora.lsp.SpringBootServer;
import com.editora.perf.ProbeCache;
import com.editora.process.ProcessRunner;
import org.jspecify.annotations.Nullable;

/** The language server ids Editora knows and each one's configured command from {@link com.editora.config.Settings}. Pure. */
final class LspServerCommands {
    private LspServerCommands() {}

    /** Known LSP server ids (the configure/detect/gating loops iterate these). */
    static final String[] SERVER_IDS = {
        "java",
        "typescript",
        "python",
        "xml",
        "json",
        "bash",
        "yaml",
        "go",
        "rust",
        "php",
        "ruby",
        "clangd",
        "html",
        "css",
        "kotlin",
        "groovy",
        "scala",
        "clojure",
        "lua",
        "dockerfile",
        "sql",
        "terraform",
        "toml",
        "csharp",
        "typst",
        "astro",
        "dart",
        "elixir",
        "powershell",
        LspServerRegistry.MAVEN_POM_SERVER_ID,
        SpringBootServer.SERVER_ID
    };

    /**
     * Every known server's configured command, keyed by server id — what {@link LspManager#configure} needs.
     *
     * <p><b>Derived from {@link #SERVER_IDS}, never hand-listed.</b> This used to be a literal
     * {@code Map.ofEntries(...)} of 22 entries against a 23-entry {@code SERVER_IDS}, and the one it omitted
     * was {@code maven-pom} — whose registry default command is deliberately blank (it is only known after
     * install). So {@code commandFor} returned an empty argv, {@code available()} said false, and the
     * Maven-aware {@code pom.xml} server could <em>never</em> start, while the Settings row, the in-app
     * installer and Doctor (which all read {@code Settings} directly) reported it present and configured
     * (#723). Building the map from the same array the detect/gating loops walk makes that drift
     * unrepresentable; {@code LspCoordinatorServerIdsTest} pins it.
     *
     * <p>A {@code HashMap} rather than {@code Map.ofEntries} on purpose: it tolerates a null command from a
     * config where the field was explicitly nulled, which {@code Map.ofEntries} would turn into an NPE
     * escaping {@code applySupport} — i.e. LSP silently dead for the session.
     */
    static Map<String, String> commandsForAllServers(Settings s) {
        Map<String, String> commands = new HashMap<>();
        for (String serverId : SERVER_IDS) {
            commands.put(serverId, serverCommand(s, serverId));
        }
        return commands;
    }

    /** Pure: {@code serverId}'s configured command from {@code s} — the id→Settings-field mapping, kept
     *  static so {@link #commandsForAllServers} (and its guard test) need no window/host (#723). */
    static String serverCommand(Settings s, String serverId) {
        if (CustomServers.byId(serverId) != null) {
            return ""; // language-servers.json holds its command (LspServerRegistry.commandFor reads it there)
        }
        return switch (serverId) {
            case "typescript" -> s.getTypescriptLspCommand();
            case "python" -> s.getPythonLspCommand();
            // A Java lemminx (the pom.xml server's, where the native build cannot run) runs on the Maven JDK too.
            case "xml" -> JvmServerCommand.withJdk(s.getXmlLspCommand(), s.getMavenJdkHome());
            case "json" -> s.getJsonLspCommand();
            case "bash" -> s.getBashLspCommand();
            case "yaml" -> s.getYamlLspCommand();
            case "go" -> s.getGoLspCommand();
            case "rust" -> s.getRustLspCommand();
            case "php" -> s.getPhpLspCommand();
            case "ruby" -> s.getRubyLspCommand();
            case "clangd" -> s.getClangdLspCommand();
            case "html" -> s.getHtmlLspCommand();
            case "css" -> s.getCssLspCommand();
            case "kotlin" -> s.getKotlinLspCommand();
            case "groovy" -> JvmServerCommand.withJdk(s.getGroovyLspCommand(), s.getMavenJdkHome());
            case "spring-boot" -> JvmServerCommand.withJdk(s.getSpringBootLspCommand(), s.getMavenJdkHome());
            case "scala" -> JvmServerCommand.withJdk(s.getScalaLspCommand(), s.getMavenJdkHome());
            case "clojure" -> s.getClojureLspCommand();
            case "lua" -> s.getLuaLspCommand();
            case "dart" -> s.getDartLspCommand();
            case "elixir" -> s.getElixirLspCommand();
            case "powershell" -> s.getPowershellLspCommand();
            case "dockerfile" -> s.getDockerfileLspCommand();
            case "sql" -> s.getSqlLspCommand();
            case "terraform" -> s.getTerraformLspCommand();
            case "toml" -> s.getTomlLspCommand();
            case "csharp" -> s.getCsharpLspCommand();
            case "typst" -> s.getTypstLspCommand();
            case "astro" -> s.getAstroLspCommand();
            // The stored command starts with a bare `java`: run it on the Maven JDK like groovy/scala.
            case "maven-pom" -> JvmServerCommand.withJdk(s.getMavenPomLspCommand(), s.getMavenJdkHome());
            default -> s.getJavaLspCommand();
        };
    }

    /**
     * Whether {@code serverId}'s own enable toggle is on in {@code s}, under the global LSP switch (a project's
     * {@code .editora/settings.json} may still turn it off): the mirror of {@link #setServerEnabled}.
     */
    static boolean globalEnabled(Settings s, String serverId) {
        CustomServers.Server custom = CustomServers.byId(serverId);
        if (custom != null) {
            return custom.enabled(); // language-servers.json's "enabled" (the Java default below is not its)
        }
        return switch (serverId) {
            case "typescript" -> s.isTypescriptLspEnabled();
            case "python" -> s.isPythonLspEnabled();
            case "xml" -> s.isXmlLspEnabled();
            case "json" -> s.isJsonLspEnabled();
            case "bash" -> s.isBashLspEnabled();
            case "yaml" -> s.isYamlLspEnabled();
            case "go" -> s.isGoLspEnabled();
            case "rust" -> s.isRustLspEnabled();
            case "php" -> s.isPhpLspEnabled();
            case "ruby" -> s.isRubyLspEnabled();
            case "clangd" -> s.isClangdLspEnabled();
            case "html" -> s.isHtmlLspEnabled();
            case "css" -> s.isCssLspEnabled();
            case "kotlin" -> s.isKotlinLspEnabled();
            case "groovy" -> s.isGroovyLspEnabled();
            case "spring-boot" -> s.isSpringBootLspEnabled();
            case "scala" -> s.isScalaLspEnabled();
            case "clojure" -> s.isClojureLspEnabled();
            case "lua" -> s.isLuaLspEnabled();
            case "dart" -> s.isDartLspEnabled();
            case "elixir" -> s.isElixirLspEnabled();
            case "powershell" -> s.isPowershellLspEnabled();
            case "dockerfile" -> s.isDockerfileLspEnabled();
            case "sql" -> s.isSqlLspEnabled();
            case "terraform" -> s.isTerraformLspEnabled();
            case "toml" -> s.isTomlLspEnabled();
            case "csharp" -> s.isCsharpLspEnabled();
            case "typst" -> s.isTypstLspEnabled();
            case "astro" -> s.isAstroLspEnabled();
            case "maven-pom" -> s.isMavenPomLspEnabled();
            default -> s.isJavaLspEnabled();
        };
    }

    /** Sets {@code serverId}'s per-server enable toggle in {@code s} — the mirror of the window's enable read. */
    static void setServerEnabled(Settings s, String serverId, boolean on) {
        if (CustomServers.byId(serverId) != null) {
            return; // its "enabled" is in language-servers.json; the Java toggle below is not its
        }
        switch (serverId) {
            case "typescript" -> s.setTypescriptLspEnabled(on);
            case "python" -> s.setPythonLspEnabled(on);
            case "xml" -> s.setXmlLspEnabled(on);
            case "json" -> s.setJsonLspEnabled(on);
            case "bash" -> s.setBashLspEnabled(on);
            case "yaml" -> s.setYamlLspEnabled(on);
            case "go" -> s.setGoLspEnabled(on);
            case "rust" -> s.setRustLspEnabled(on);
            case "php" -> s.setPhpLspEnabled(on);
            case "ruby" -> s.setRubyLspEnabled(on);
            case "clangd" -> s.setClangdLspEnabled(on);
            case "html" -> s.setHtmlLspEnabled(on);
            case "css" -> s.setCssLspEnabled(on);
            case "kotlin" -> s.setKotlinLspEnabled(on);
            case "groovy" -> s.setGroovyLspEnabled(on);
            case "spring-boot" -> s.setSpringBootLspEnabled(on);
            case "scala" -> s.setScalaLspEnabled(on);
            case "clojure" -> s.setClojureLspEnabled(on);
            case "lua" -> s.setLuaLspEnabled(on);
            case "dart" -> s.setDartLspEnabled(on);
            case "elixir" -> s.setElixirLspEnabled(on);
            case "powershell" -> s.setPowershellLspEnabled(on);
            case "dockerfile" -> s.setDockerfileLspEnabled(on);
            case "sql" -> s.setSqlLspEnabled(on);
            case "terraform" -> s.setTerraformLspEnabled(on);
            case "toml" -> s.setTomlLspEnabled(on);
            case "csharp" -> s.setCsharpLspEnabled(on);
            case "typst" -> s.setTypstLspEnabled(on);
            case "astro" -> s.setAstroLspEnabled(on);
            case "maven-pom" -> s.setMavenPomLspEnabled(on);
            default -> s.setJavaLspEnabled(on);
        }
    }

    /**
     * {@link #SERVER_IDS} and then the user's own servers ({@code language-servers.json}): what the configure, detect
     * and gating loops walk.
     */
    static List<String> allServerIds() {
        List<String> custom = CustomServers.ids();
        if (custom.isEmpty()) {
            return List.of(SERVER_IDS);
        }
        List<String> all = new java.util.ArrayList<>(List.of(SERVER_IDS));
        all.addAll(custom);
        return all;
    }

    /**
     * Whether {@code argv}'s program is there: an executable file for a path, or a bare name the augmented PATH
     * resolves ({@code DoctorProbes.resolvedPath}'s rule, looked at now rather than remembered). Off the FX thread.
     */
    static boolean resolves(List<String> argv) {
        if (argv.isEmpty() || argv.get(0).isBlank()) {
            return false;
        }
        String exe = argv.get(0);
        if (exe.indexOf('/') >= 0 || exe.indexOf('\\') >= 0) {
            try {
                Path file = Path.of(exe);
                return java.nio.file.Files.isRegularFile(file) && java.nio.file.Files.isExecutable(file);
            } catch (RuntimeException e) {
                return false;
            }
        }
        return !ProcessRunner.resolveExecutable(argv).get(0).equals(exe);
    }

    /** Known server ids in Settings-page order (read by the Doctor screen's check catalog). */
    static List<String> serverIds() {
        return List.of(SERVER_IDS);
    }

    /** {@code command} for {@code serverId}: Editora's own copy, kept outside PATH, for a blank XML, pom, HTML, CSS,
     *  JSON or Elixir command, on the Maven JDK ({@code jdkHome}). Pure but for file lookups. */
    static String withOwnCopy(
            String serverId, @Nullable String command, @Nullable Path configDir, @Nullable String jdkHome) {
        return OWN_COPIES.get(
                new OwnCopyKey(serverId, command == null ? "" : command, configDir, jdkHome == null ? "" : jdkHome));
    }

    /** Whether {@link #withOwnCopy} for these has an answer kept (it then answers from memory). */
    static boolean ownCopyKnown(
            String serverId, @Nullable String command, @Nullable Path configDir, @Nullable String jdkHome) {
        return OWN_COPIES.knows(key(serverId, command, configDir, jdkHome));
    }

    /** Looks {@link #withOwnCopy}'s answer up now, on this thread (off the FX thread), and keeps it. */
    static void prepareOwnCopy(
            String serverId, @Nullable String command, @Nullable Path configDir, @Nullable String jdkHome) {
        OWN_COPIES.prepare(key(serverId, command, configDir, jdkHome));
    }

    private static OwnCopyKey key(
            String serverId, @Nullable String command, @Nullable Path configDir, @Nullable String jdkHome) {
        return new OwnCopyKey(serverId, command == null ? "" : command, configDir, jdkHome == null ? "" : jdkHome);
    }

    /** What {@link #withOwnCopy} is asked: a server, its configured command, the config folder and the JDK. */
    record OwnCopyKey(String serverId, String raw, @Nullable Path configDir, String jdk) {}

    /**
     * The probes behind {@link #withOwnCopy}, kept: a window's set-up and every settings apply ask for all 26
     * servers, twice, and each probe stats files under the config folder. The launch fills it off the FX thread
     * ({@link #prepareOwnCopies}); an install {@linkplain #forgetOwnCopies forgets} it.
     */
    private static final ProbeCache<OwnCopyKey, String> OWN_COPIES =
            new ProbeCache<>("lsp-own-copies", LspServerCommands::probeOwnCopySafely);

    /** {@link #probeOwnCopy}, never throwing: a copy that cannot be looked at is not used (the command as set). */
    private static String probeOwnCopySafely(OwnCopyKey key) {
        try {
            return probeOwnCopy(key);
        } catch (RuntimeException e) {
            return key.raw();
        }
    }

    /**
     * Looks up, on the calling thread, every server's launch command for {@code s}: the launch's warm-up, which the
     * first window waits for. A probe that looks on the PATH (ElixirLS's, say) is answered from the PATH known
     * without the login shell rather than waiting for it (an interactive login shell can take most of a second), and
     * is looked at again once the full PATH is built.
     */
    static void prepareOwnCopies(Settings s, @Nullable Path configDir) {
        String jdk = s.getMavenJdkHome() == null ? "" : s.getMavenJdkHome();
        List<OwnCopyKey> provisional = new ArrayList<>();
        commandsForAllServers(s).forEach((id, command) -> {
            OwnCopyKey key = new OwnCopyKey(id, command == null ? "" : command, configDir, jdk);
            if (ProcessRunner.withoutLoginShellWait(() -> OWN_COPIES.prepare(key))) {
                provisional.add(key);
            }
        });
        if (!provisional.isEmpty()) {
            ProcessRunner.whenAugmentedPathReady(() -> provisional.forEach(OWN_COPIES::prepare));
        }
    }

    /** Looks at every kept launch command again, off the FX thread; {@code onChange} when one moved. */
    static void refreshOwnCopies(Runnable onChange) {
        OWN_COPIES.refresh(onChange);
    }

    /** Looks every kept launch command up again now, on this thread (off the FX thread): after an install. */
    static void reprobeOwnCopies() {
        OWN_COPIES.reprobeKept();
    }

    /** Drops the kept launch commands: an install or removal changed what is on disk. */
    static void forgetOwnCopies() {
        OWN_COPIES.forget();
    }

    private static String probeOwnCopy(OwnCopyKey key) {
        String serverId = key.serverId();
        String raw = key.raw();
        String jdk = key.jdk();
        Path configDir = key.configDir();
        if (LspServerRegistry.MAVEN_POM_SERVER_ID.equals(serverId) && raw.isBlank()) {
            String own = MavenServerInstall.effectiveCommand(raw, configDir);
            return own.isBlank() ? raw : JvmServerCommand.withJdk(own, jdk);
        }
        if (PowerShellServerInstall.SERVER_ID.equals(serverId)) {
            return PowerShellServerInstall.effectiveCommand(raw, configDir); // PSES's start script
        }
        if (ElixirServerInstall.SERVER_ID.equals(serverId)) {
            return ElixirServerInstall.effectiveCommand(raw, configDir); // ElixirLS's own install
        }
        if (TypeScriptServerInstall.SERVER_ID.equals(serverId)) {
            return TypeScriptServerInstall.effectiveCommand(raw, configDir); // JS review B104
        }
        return "xml".equals(serverId)
                ? XmlServerInstall.effectiveCommand(raw, configDir, jdk)
                : WebServerInstall.effectiveCommand(serverId, raw, configDir); // HTML A2
    }

    /** {@link #commandsForAllServers} as they are launched: {@link #withOwnCopy} applied to each. */
    static Map<String, String> launchCommandsForAllServers(Settings s, @Nullable Path configDir) {
        Map<String, String> commands = commandsForAllServers(s);
        commands.replaceAll((id, command) -> withOwnCopy(id, command, configDir, s.getMavenJdkHome()));
        return commands;
    }
}
