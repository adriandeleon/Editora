package com.editora.lsp;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

/**
 * Pure: the settings Editora gives a language server, chosen <b>per server id</b>.
 *
 * <p>Two channels carry them: the {@code workspace/didChangeConfiguration} push after {@code initialized}
 * ({@link #push}) and the answers to the server's own {@code workspace/configuration} requests
 * ({@link #answer}). Neither is harmless to a server it was not written for, which is why nothing here is
 * global:
 *
 * <ul>
 *   <li>vscode-json-language-server reads <i>any</i> pushed object lacking {@code json.validate.enable} —
 *       even {@code {}} — as "validation off", so a push meant for Pyright and jdtls silenced every JSON
 *       diagnostic. Servers we have no settings for get <b>no push at all</b>.</li>
 *   <li>vscode-css-language-server (and the HTML server's embedded-CSS mode) hands a {@code null}
 *       configuration answer straight to a validator that throws on it, so their own sections are answered
 *       with an empty object. The HTML server's {@code js/ts} section is the exception: {@code {}} there makes
 *       its JavaScript mode throw, so it stays {@code null}. Its {@code html} section is VS Code's defaults
 *       ({@link HtmlServerSettings}): {@code {}} there switched off the formatter's {@code <pre>} protection.</li>
 *   <li>Pyright sets {@code autoSearchPaths = !!analysis.autoSearchPaths} as soon as an {@code analysis}
 *       object is present, so a partial object switches its default-on {@code src/} search path off. Every
 *       analysis object built here therefore carries {@code autoSearchPaths}.</li>
 *   <li>Pyright analyses with the interpreter in {@code python.pythonPath}; without one it runs whatever
 *       {@code python3} is first on PATH, so a project's virtual environment was never seen and every
 *       installed package was an unresolved import. The session's resolved interpreter is sent in
 *       both channels. A project's own {@code pyrightconfig.json} / {@code [tool.pyright] venv} still wins
 *       inside Pyright.</li>
 * </ul>
 */
final class LspServerSettings {

    private static final String PYTHON_SERVER_ID = "python";
    private static final String CSS_SERVER_ID = "css";
    private static final String HTML_SERVER_ID = "html";
    private static final String BASH_SERVER_ID = "bash";

    private static Map<String, Object> bashSection(@Nullable BashIdeConfig bashIde) {
        return (bashIde == null ? BashIdeConfig.defaults() : bashIde).toSection();
    }

    private LspServerSettings() {}

    /**
     * The settings object to push to {@code serverId} after {@code initialized}, or {@code null} when that
     * server must not be pushed anything.
     */
    static @Nullable Map<String, Object> push(String serverId, boolean javaOnTypeFormatting) {
        return push(serverId, javaOnTypeFormatting, null);
    }

    /**
     * As {@link #push(String, boolean)}, with bash-language-server's {@code bashIde} section ({@code null} = its
     * defaults) for the Bash server.
     */
    static @Nullable Map<String, Object> push(
            String serverId, boolean javaOnTypeFormatting, @Nullable BashIdeConfig bashIde) {
        return push(serverId, javaOnTypeFormatting, bashIde, null);
    }

    /**
     * As {@link #push(String, boolean, BashIdeConfig)}, with the Python interpreter ({@code null}/blank = let the
     * server pick its own) for the Python server.
     */
    static @Nullable Map<String, Object> push(
            String serverId,
            boolean javaOnTypeFormatting,
            @Nullable BashIdeConfig bashIde,
            @Nullable String pythonPath) {
        return push(serverId, javaOnTypeFormatting, bashIde, pythonPath, false);
    }

    /**
     * As {@link #push(String, boolean, BashIdeConfig, String)}, with whether the Python server checks every file of
     * its project ({@code python.analysis.diagnosticMode = "workspace"}) rather than the open ones: Problems →
     * Whole project. It is a client setting; a {@code pyrightconfig.json} cannot set it.
     */
    static @Nullable Map<String, Object> push(
            String serverId,
            boolean javaOnTypeFormatting,
            @Nullable BashIdeConfig bashIde,
            @Nullable String pythonPath,
            boolean pythonWorkspace) {
        if (SpringBootServer.SERVER_ID.equals(serverId)) {
            return SpringBootServer.settings();
        }
        if (BASH_SERVER_ID.equals(serverId)) {
            Map<String, Object> settings = new HashMap<>();
            settings.put(BashIdeConfig.SECTION, bashSection(bashIde));
            return settings;
        }
        if (PYTHON_SERVER_ID.equals(serverId)) {
            Map<String, Object> settings = new HashMap<>();
            settings.put("python", pythonSection(pythonPath, pythonWorkspace));
            return settings;
        }
        if (LspServerRegistry.JAVA_SERVER_ID.equals(serverId)) {
            Map<String, Object> settings = new HashMap<>();
            settings.put("java", javaSettings(javaOnTypeFormatting));
            return settings;
        }
        if (JsonServer.SERVER_ID.equals(serverId)) {
            return JsonServer.settings(); // bundled package.json/tsconfig schemas, validation kept on
        }
        CustomServers.Server custom = CustomServers.byId(serverId);
        // language-servers.json's "settings", for a server that reads didChangeConfiguration rather than asking
        return custom == null ? null : custom.settings();
    }

    /**
     * The answer to {@code serverId} asking {@code workspace/configuration} for {@code section}; {@code null}
     * (the server keeps its own default) for every section that is not that server's own.
     */
    static @Nullable Object answer(String serverId, String section) {
        return answer(serverId, section, null);
    }

    /**
     * As {@link #answer(String, String)}, with the Bash server's {@code bashIde} section ({@code null} = its
     * defaults). bash-language-server asks for {@code bashIde} once it is initialized; answering {@code null}
     * left every one of its settings at the built-in default with no way to change them.
     */
    static @Nullable Object answer(String serverId, String section, @Nullable BashIdeConfig bashIde) {
        return answer(serverId, section, bashIde, null);
    }

    /** As {@link #answer(String, String, BashIdeConfig)}, with the Python server's interpreter (may be null). */
    static @Nullable Object answer(
            String serverId, String section, @Nullable BashIdeConfig bashIde, @Nullable String pythonPath) {
        return answer(serverId, section, bashIde, pythonPath, false);
    }

    /**
     * As above, with the Python server's diagnostic scope (see {@link #push(String, boolean, BashIdeConfig, String,
     * boolean)}).
     */
    static @Nullable Object answer(
            String serverId,
            String section,
            @Nullable BashIdeConfig bashIde,
            @Nullable String pythonPath,
            boolean pythonWorkspace) {
        CustomServers.Server custom = CustomServers.byId(serverId);
        if (custom != null) {
            return CustomServers.settingsAnswer(custom.settings(), section); // language-servers.json's "settings"
        }
        String s = section == null ? "" : section;
        if (SpringBootServer.SERVER_ID.equals(serverId)) {
            // the same settings it is pushed: the whole of them, or the section asked for
            Map<String, Object> all = SpringBootServer.settings();
            return s.isEmpty() ? all : all.get(s);
        }
        if (BASH_SERVER_ID.equals(serverId)) {
            return s.equals(BashIdeConfig.SECTION) ? bashSection(bashIde) : null;
        }
        if (PYTHON_SERVER_ID.equals(serverId)) {
            // However the server phrases it: the leaf key, the analysis object (python.analysis,
            // basedpyright.analysis), or the whole python object.
            if (s.endsWith("autoImportCompletions") || s.endsWith("autoSearchPaths")) {
                return Boolean.TRUE;
            }
            if (s.endsWith(".pythonPath")) {
                return blank(pythonPath) ? null : pythonPath;
            }
            if (s.endsWith(".diagnosticMode")) {
                return diagnosticMode(pythonWorkspace);
            }
            if (s.endsWith(".analysis")) {
                return pythonAnalysis(pythonWorkspace);
            }
            if (s.equals("python")) {
                return pythonSection(pythonPath, pythonWorkspace);
            }
            return null;
        }
        if (CSS_SERVER_ID.equals(serverId)) {
            return s.equals("css") || s.equals("scss") || s.equals("less") ? new HashMap<String, Object>() : null;
        }
        if (HTML_SERVER_ID.equals(serverId)) {
            // VS Code's defaults, not {}: the server has none of its own. A session answers with its
            // own settings and the document's facts; this is the answer with neither.
            return HtmlServerSettings.defaults().answer(s, null);
        }
        return null;
    }

    private static boolean blank(@Nullable String s) {
        return s == null || s.isBlank();
    }

    /** The whole {@code python} object: the analysis settings, and the interpreter when one was resolved. */
    private static Map<String, Object> pythonSection(@Nullable String pythonPath, boolean workspace) {
        Map<String, Object> python = new HashMap<>();
        python.put("analysis", pythonAnalysis(workspace));
        if (!blank(pythonPath)) {
            python.put("pythonPath", pythonPath);
        }
        return python;
    }

    /** The one {@code python.analysis} object, so the push and both answer shapes cannot drift apart. */
    private static Map<String, Object> pythonAnalysis(boolean workspace) {
        Map<String, Object> analysis = new HashMap<>();
        analysis.put("autoImportCompletions", true);
        analysis.put("autoSearchPaths", true); // Pyright's own default, lost once this object exists
        analysis.put("diagnosticMode", diagnosticMode(workspace));
        return analysis;
    }

    private static String diagnosticMode(boolean workspace) {
        return workspace ? "workspace" : "openFilesOnly";
    }

    /** The {@code java} object pushed to jdtls; {@code LspManager} sends the same keys at {@code initialize}. */
    static Map<String, Object> javaSettings(boolean onTypeFormatting) {
        // jdtls ADVERTISES signatureHelpProvider but its handler returns an empty result unless
        // `java.signatureHelp.enabled` is set — it ships OFF (VS Code's Java extension sets it in its
        // own defaults, which is why it "just works" there). Verified by driving a real jdtls: same
        // position, same params — 0 signatures before this flag, both overloads after (#674). Same
        // class of bug as #468's provideFormatter.
        Map<String, Object> signatureHelp = new HashMap<>();
        signatureHelp.put("enabled", true);
        // The Javadoc in the popup. jdtls reads `java.signatureHelp.description.enabled`; a bare
        // `description: true` resolved to no key at all, so the description never came.
        signatureHelp.put("description", Map.of("enabled", true));
        // Same shape of gate for smart-semicolon detection (#746): jdtls advertises
        // java.edit.smartSemicolonDetection unconditionally, but its handler answers null until this
        // preference is set — verified against a real jdtls (null for every argument shape before,
        // the target position after). Editora then gates the *behaviour* on its own setting, so
        // enabling the server-side capability here costs nothing when the feature is off.
        Map<String, Object> smartSemicolon = new HashMap<>();
        smartSemicolon.put("enabled", true);
        Map<String, Object> edit = new HashMap<>();
        edit.put("smartSemicolonDetection", smartSemicolon);
        Map<String, Object> java = new HashMap<>();
        java.put("signatureHelp", signatureHelp);
        java.put("edit", edit);
        // On-type formatting: jdtls only registers textDocument/onTypeFormatting while this is on (it
        // merges the pushed keys into its preferences and re-syncs its dynamic registrations).
        java.put("format", Map.of("onType", Map.of("enabled", onTypeFormatting)));
        // Code lenses are computed only when a client asks for them, and Editora asks only while its own
        // setting is on — so the server side stays enabled. Without the second key jdtls has no
        // implementations lens at all.
        java.put("referencesCodeLens", Map.of("enabled", true));
        java.put("implementationCodeLens", "all");
        // The rest are preferences vscode-java sends from its own defaults, which jdtls's defaults assume a
        // client provides. Each was verified against a real jdtls by
        // JdtlsClientSettingsProbeTest.
        //
        // jdtls holds a default type filter but installs it only when the client sends one: without it
        // JDK internals (sun.*, com.sun.*, jdk.internal.*) filled completion and the import quick fixes.
        // favoriteStaticMembers: `assertEquals`, `mock` and the like are offered (and imported statically) without an
        // import, as IntelliJ's second completion does; jdtls has no list of its own.
        // chain: in an argument or an assignment, completion also offers a call chain that yields the expected type
        // — `Collectors.toList()` inside `collect(` — as IntelliJ's second Smart Type completion does.
        java.put(
                "completion",
                Map.of(
                        "filteredTypes",
                        FILTERED_TYPES,
                        "favoriteStaticMembers",
                        FAVORITE_STATICS,
                        "chain",
                        Map.of("enabled", true)));
        // Null analysis from the project's own annotations (JSpecify, javax, Spring, Eclipse), as IntelliJ's
        // @Nullable inspections. jdtls knows no annotation names unless sent, so it never ran; vscode-java's mode,
        // "interactive", asks through a command only vscode-java can run, so it is "automatic" here: on in a
        // project that has the annotations, off in one that has none.
        Map<String, Object> nullAnalysis = new HashMap<>();
        nullAnalysis.put("mode", "automatic");
        nullAnalysis.put("nonnull", NONNULL);
        nullAnalysis.put("nullable", NULLABLE);
        nullAnalysis.put("nonnullbydefault", NONNULL_BY_DEFAULT);
        java.put("compile", Map.of("nullAnalysis", nullAnalysis));
        // ...but not ECJ's checks a NullAway build never makes: an unannotated JDK or library value "needs
        // unchecked conversion" to every @NonNull type, so a @NullMarked project lit up on each Path.of and
        // System.out, and an override of an unannotated library method (JavaFX's Application.start) was an
        // "illegal redefinition". Real misuse (dereferencing a @Nullable, returning null) is still reported.
        Path prefs = JavaProjectSettings.contentAddressed(
                NULL_NOISE_PREFS.getBytes(StandardCharsets.UTF_8), "jdt-core-null-noise.prefs");
        if (prefs != null) {
            java.put("settings", Map.of("url", prefs.toUri().toString()));
        }
        // Inlay hints are requested only while Settings.inlayHints is on, so the server side can be generous:
        // every parameter name (InlayHintFilter applies Editora's literals/all mode on top — jdtls's own
        // default, "literals", made the "all" mode a no-op), and the inferred types of `var` and lambda
        // parameters, which jdtls leaves off by default.
        Map<String, Object> inlayHints = new HashMap<>();
        inlayHints.put("parameterNames", Map.of("enabled", "all", "suppressWhenSameNameNumbered", true));
        inlayHints.put("variableTypes", Map.of("enabled", true));
        inlayHints.put("parameterTypes", Map.of("enabled", true));
        java.put("inlayHints", inlayHints);
        // workspace/symbol answers types only unless asked for methods too.
        java.put("symbols", Map.of("includeSourceMethodDeclarations", true));
        // A pom.xml or build.gradle change reaches the classpath on its own. jdtls's default, "interactive",
        // asks a question per change, and a pom edit never took effect until it was answered.
        java.put("configuration", Map.of("updateBuildConfiguration", "automatic"));
        return java;
    }

    /**
     * The JDT compiler preferences sent as {@code java.settings.url}: the null check that reports the absence of
     * annotations in the JDK and libraries rather than a mistake in the project's own code. Its sibling, an
     * override of an unannotated library method, shares a switch with real violations and is dropped by
     * {@link JdtlsNullNoise} instead.
     */
    static final String NULL_NOISE_PREFS = "org.eclipse.jdt.core.compiler.problem.nullUncheckedConversion=ignore\n";

    /** vscode-java's {@code java.completion.favoriteStaticMembers} default. */
    static final List<String> FAVORITE_STATICS = List.of(
            "org.junit.Assert.*",
            "org.junit.Assume.*",
            "org.junit.jupiter.api.Assertions.*",
            "org.junit.jupiter.api.Assumptions.*",
            "org.junit.jupiter.api.DynamicContainer.*",
            "org.junit.jupiter.api.DynamicTest.*",
            "org.mockito.Mockito.*",
            "org.mockito.ArgumentMatchers.*",
            "org.mockito.Answers.*");

    /** vscode-java's {@code java.compile.nullAnalysis} annotation lists. */
    static final List<String> NONNULL = List.of(
            "javax.annotation.Nonnull",
            "org.eclipse.jdt.annotation.NonNull",
            "org.springframework.lang.NonNull",
            "org.jspecify.annotations.NonNull");

    static final List<String> NULLABLE = List.of(
            "javax.annotation.Nullable",
            "org.eclipse.jdt.annotation.Nullable",
            "org.springframework.lang.Nullable",
            "org.jspecify.annotations.Nullable");

    static final List<String> NONNULL_BY_DEFAULT = List.of(
            "javax.annotation.ParametersAreNonnullByDefault",
            "org.eclipse.jdt.annotation.NonNullByDefault",
            "org.springframework.lang.NonNullApi",
            "org.jspecify.annotations.NullMarked");

    /**
     * The default {@code java.completion.filteredTypes}, types never offered or imported: vscode-java's
     * (and jdtls's own) list, with {@code java.awt.*} for {@code List}. Settings edits it
     * ({@code javaExcludedTypes}). {@code java.beans.*}, {@code Vector} and {@code Hashtable} were in it once
     * without a decision, and their imports could then not be made at all.
     */
    public static final List<String> FILTERED_TYPES =
            List.of("java.awt.*", "com.sun.*", "sun.*", "jdk.*", "org.graalvm.*", "io.micrometer.shaded.*");

    /**
     * jdtls's {@code workspace/configuration} question for a document's indentation, asked before every code
     * action so that quick fixes and generated members are formatted like the file: the
     * answer, or null when {@code section} is not one of those two keys or the document's indent is unknown.
     */
    static @Nullable Object javaFormatAnswer(String section, @Nullable FormattingIndent indent) {
        if (indent == null) {
            return null;
        }
        return switch (section == null ? "" : section) {
            case "java.format.tabSize" -> indent.tabSize();
            case "java.format.insertSpaces" -> indent.insertSpaces();
            default -> null;
        };
    }
}
