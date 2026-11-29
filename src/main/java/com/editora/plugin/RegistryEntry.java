package com.editora.plugin;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * One plugin listed in a remote registry's {@code index.json}. A lenient Jackson POJO (unknown fields
 * ignored), like {@link PluginManifest}. The {@code download} URL points at a {@code .zip} whose top level
 * is the plugin folder contents ({@code plugin.json} + jar + asset dirs), and {@code sha256} is that zip's
 * lowercase-hex SHA-256 (verified before unpacking). The {@code com.editora.plugin} package is opened to
 * jackson.databind in {@code module-info}.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class RegistryEntry {

    /** Stable plugin id (matches the installed folder name / the manifest id). */
    public String id = "";

    public String name = "";
    public String version = "";
    public String description = "";
    public String author = "";
    /** Project/home page (shown in the install dialog), optional. */
    public String homepage = "";
    /** HTTPS URL of the distributable {@code .zip} (e.g. a GitHub release asset). */
    public String download = "";
    /** Lowercase-hex SHA-256 of the downloaded zip — mandatory; a mismatch aborts the install. */
    public String sha256 = "";
    /**
     * The plugin API level the plugin needs ({@link PluginApi}; 1 when the entry names none): Browse offers it when
     * this Editora's level is the same or newer. This, not Editora's own version, decides, so a plugin keeps
     * installing on every new release until the API it was built for is gone.
     */
    public int apiVersion = 1;

    /**
     * The oldest Editora the plugin was built for, or blank. Not checked: Editoras from before {@link #apiVersion}
     * read it, so a registry keeps it for them. Compared to the app's version, it made every plugin uninstallable
     * on a release numbered below what the registry wrote, while the API it needs had not changed.
     */
    public String minEditoraVersion = "";
    /**
     * Why the plugin should no longer be installed (its feature is built in now, it is unmaintained), or blank.
     * Browse shows it and still lets the user install; the registry keeps such entries for older Editoras.
     */
    public String deprecated = "";
}
