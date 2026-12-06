package com.editora.lsp;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

import org.jspecify.annotations.Nullable;

/**
 * The per-server settings {@link LspManager} hands every {@link LanguageServerSession}: jdtls's, Pyright's,
 * bash-language-server's, lemminx's, the HTML server's and typescript-language-server's. Every session keeps every
 * value, whichever server it runs, because the manager hands them all to each session and reads some back; which of
 * them a server is sent, and when a change is pushed, is its {@link ServerQuirks}' business. Each setter answers
 * whether the value changed.
 */
final class SessionSettings {

    /**
     * Whether jdtls should format as you type ({@code java.format.onType.enabled}), mirroring
     * {@code Settings.lspOnTypeFormatting}. jdtls registers its on-type formatting provider dynamically and
     * only while this preference is on, so without it the feature is dead for Java however the editor's own
     * gate is set.
     */
    private volatile boolean javaOnTypeFormatting;

    /** bash-language-server's {@code bashIde} section for this session (null until the manager sets it). */
    private volatile @Nullable BashIdeConfig bashIde;

    /** The Python interpreter this session's Pyright analyses with (null = the server's own choice). */
    private volatile @Nullable String pythonPath;

    /** Whether this Python session checks its whole project, not only the open files. */
    private volatile boolean pythonWorkspaceDiagnostics;

    /** The interpreter each joined Python folder analyses with ("" = none found), by normalized folder. */
    private final Map<Path, String> folderPythonPaths = new ConcurrentHashMap<>();

    /** jdtls's {@code java.cleanup.actions}: the clean-ups {@code java/cleanup} runs (Settings → Java clean-ups). */
    private volatile List<String> javaCleanups = List.of();

    /** jdtls's {@code java.completion.filteredTypes}: types never offered or imported (Settings → Java). */
    private volatile List<String> javaFilteredTypes = LspServerSettings.FILTERED_TYPES;

    /**
     * jdtls's {@code java.configuration.runtimes} (with its default JDK), sent in every settings push: a push
     * without them left the start's, so a changed Default JDK never reached a running jdtls (Java debug review 2,
     * B102). Empty: none known (not a Java server).
     */
    private volatile List<Map<String, Object>> javaRuntimes = List.of();

    /** Whether jdtls downloads every dependency's sources at import (Maven and Gradle). */
    private volatile boolean javaDownloadSources;

    /** lemminx's {@code xml} object for this session's root ({@link XmlServerSettings#section}; null: none yet). */
    private volatile java.util.@Nullable Map<String, Object> xmlSettings;

    /** The HTML server's settings for this session's root ({@link HtmlServerSettings}). */
    private volatile HtmlServerSettings htmlSettings = HtmlServerSettings.defaults();

    /** typescript-language-server's {@code javascript}/{@code typescript} settings (null: none to send). */
    private volatile java.util.@Nullable Map<String, Object> typeScriptSettings;

    /** Sets {@link #javaOnTypeFormatting}; true when it changed. */
    boolean setJavaOnTypeFormatting(boolean enabled) {
        boolean changed = javaOnTypeFormatting != enabled;
        javaOnTypeFormatting = enabled;
        return changed;
    }

    /** See {@link #javaOnTypeFormatting}. */
    boolean javaOnTypeFormatting() {
        return javaOnTypeFormatting;
    }

    /** Sets {@link #bashIde} (already made remote where it has to be); true when it changed. */
    boolean setBashIde(@Nullable BashIdeConfig next) {
        boolean changed = !Objects.equals(bashIde, next);
        bashIde = next;
        return changed;
    }

    /**
     * The {@code bashIde} section a session on {@code root} sends: what it was given (else the server's defaults),
     * with background analysis off when the workspace is a folder nobody should walk — home, the temp folder or a
     * filesystem root, which is what a loose {@code ~/.bashrc} or {@code /tmp/x.sh} gets as its root.
     */
    BashIdeConfig effectiveBashIde(Path root) {
        BashIdeConfig base = bashIde == null ? BashIdeConfig.defaults() : bashIde;
        return RootResolver.isBroadRoot(root) ? base.withBackgroundAnalysisMaxFiles(0) : base;
    }

    /** Sets {@link #pythonPath} (blank = none); true when it changed. */
    boolean setPythonPath(@Nullable String path) {
        String next = path == null || path.isBlank() ? null : path;
        boolean changed = !Objects.equals(pythonPath, next);
        pythonPath = next;
        return changed;
    }

    /** The interpreter last given to this session (null = none). */
    @Nullable
    String pythonPath() {
        return pythonPath;
    }

    /** Sets {@link #pythonWorkspaceDiagnostics}; true when it changed. */
    boolean setPythonWorkspaceDiagnostics(boolean workspace) {
        boolean changed = pythonWorkspaceDiagnostics != workspace;
        pythonWorkspaceDiagnostics = workspace;
        return changed;
    }

    /** See {@link #pythonWorkspaceDiagnostics}. */
    boolean pythonWorkspaceDiagnostics() {
        return pythonWorkspaceDiagnostics;
    }

    /** Sets the interpreter of the joined folder {@code key} (normalized; blank = none found); true when it changed. */
    boolean setFolderPythonPath(Path key, @Nullable String path) {
        String next = path == null || path.isBlank() ? "" : path;
        String prev = folderPythonPaths.put(key, next);
        return !next.equals(prev);
    }

    /** The interpreter of the joined folder {@code key} ("" = none found), or null when it was never set. */
    @Nullable
    String folderPythonPath(Path key) {
        return folderPythonPaths.get(key);
    }

    /** Forgets the interpreter of the joined folder {@code key}: it left the workspace. */
    void forgetFolderPythonPath(Path key) {
        folderPythonPaths.remove(key);
    }

    /** Sets {@link #javaFilteredTypes}; true when they changed. */
    boolean setJavaFilteredTypes(@Nullable List<String> types) {
        List<String> next = types == null ? List.of() : List.copyOf(types);
        boolean changed = !next.equals(javaFilteredTypes);
        javaFilteredTypes = next;
        return changed;
    }

    /** See {@link #javaFilteredTypes}. */
    List<String> javaFilteredTypes() {
        return javaFilteredTypes;
    }

    /** Sets {@link #javaCleanups}; true when they changed. */
    boolean setJavaCleanups(@Nullable List<String> cleanups) {
        List<String> next = cleanups == null ? List.of() : List.copyOf(cleanups);
        boolean changed = !next.equals(javaCleanups);
        javaCleanups = next;
        return changed;
    }

    /** See {@link #javaCleanups}. */
    List<String> javaCleanups() {
        return javaCleanups;
    }

    /** Sets {@link #javaRuntimes}; true when they changed. */
    boolean setJavaRuntimes(@Nullable List<Map<String, Object>> runtimes) {
        List<Map<String, Object>> next = runtimes == null ? List.of() : List.copyOf(runtimes);
        boolean changed = !next.equals(javaRuntimes);
        javaRuntimes = next;
        return changed;
    }

    /** {@link #javaRuntimes}: the JDKs jdtls was told about, the default one marked. */
    List<Map<String, Object>> javaRuntimes() {
        return javaRuntimes;
    }

    /** Sets {@link #javaDownloadSources}; true when it changed. */
    boolean setJavaDownloadSources(boolean enabled) {
        boolean changed = javaDownloadSources != enabled;
        javaDownloadSources = enabled;
        return changed;
    }

    /** See {@link #javaDownloadSources}. */
    boolean javaDownloadSources() {
        return javaDownloadSources;
    }

    /** Sets lemminx's {@code xml} object; true when it changed. */
    boolean setXmlSettings(java.util.@Nullable Map<String, Object> settings) {
        boolean changed = !Objects.equals(xmlSettings, settings);
        xmlSettings = settings;
        return changed;
    }

    /** The {@code xml} object this session was last given (null: none). */
    java.util.@Nullable Map<String, Object> xmlSettings() {
        return xmlSettings;
    }

    /** Sets the HTML server's settings (null: the defaults); true when they changed. */
    boolean setHtmlSettings(@Nullable HtmlServerSettings settings) {
        HtmlServerSettings next = settings == null ? HtmlServerSettings.defaults() : settings;
        boolean changed = !next.equals(htmlSettings);
        htmlSettings = next;
        return changed;
    }

    /** The HTML server's settings this session was last given (the defaults until then). */
    HtmlServerSettings htmlSettings() {
        return htmlSettings;
    }

    /** Sets the TypeScript settings ({@link TypeScriptServer#settings}); true when they changed. */
    boolean setTypeScriptSettings(java.util.@Nullable Map<String, Object> settings) {
        boolean changed = !Objects.equals(typeScriptSettings, settings);
        typeScriptSettings = settings;
        return changed;
    }

    /** See {@link #typeScriptSettings}. */
    java.util.@Nullable Map<String, Object> typeScriptSettings() {
        return typeScriptSettings;
    }
}
