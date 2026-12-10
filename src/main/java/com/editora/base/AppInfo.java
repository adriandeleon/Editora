package com.editora.base;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Properties;

import com.editora.perf.BlockingSites;

/**
 * Single source of the app name, version, and build timestamp — shared by the {@code --version} CLI
 * output and the About dialog so they never drift apart.
 */
public final class AppInfo {

    public static final String NAME = "Editora";
    /** The version — the single source is {@code pom.xml}'s {@code <version>}, Maven-filtered into
     *  {@code build-info.properties} and read here, so a bump touches only the pom. Between releases the
     *  pom (and so this) carries a {@code -SNAPSHOT} suffix — see {@link #isSnapshot()}. */
    public static final String VERSION;

    private static final Properties BUILD_INFO;

    static {
        BUILD_INFO = readBuildInfo();
        VERSION = loadVersion();
    }
    /** Maven's marker for an unreleased development version, appended to the pom right after each release. */
    private static final String SNAPSHOT_SUFFIX = "-SNAPSHOT";
    /** Project home page (the website's custom domain). */
    public static final String HOMEPAGE = "https://editora-project.dev";

    /**
     * The documentation site for THIS build — {@code <homepage>/docs/v-<version>}.
     *
     * <p>Versioned rather than a bare {@code /docs} link, so a build never points at documentation for a
     * different release. Lives here rather than in the UI because both the Help menu and the command
     * palette's per-command help need the same base, and a second copy of the path is a second thing to
     * update when the site moves.
     */
    public static String docsUrl() {
        return HOMEPAGE + "/docs/v-" + releaseVersion();
    }

    /**
     * The Pauta edition this app works toward (pauta-project.dev): {@code pauta.version} in {@code pom.xml},
     * Maven-filtered into {@code build-info.properties} like the version. About and the Pauta window show it;
     * no edition number is written anywhere else in the code.
     */
    public static final String PAUTA_EDITION = loadProperty("pauta.version", "unknown");

    /**
     * The edition's own address, which never changes: {@code https://pauta-project.dev/<edition>/}, never
     * {@code latest/}, which moves on to newer editions.
     */
    public static String pautaUrl() {
        return "https://pauta-project.dev/" + PAUTA_EDITION + "/";
    }

    /** The user guide's page on this version's Pauta conformance and exceptions: {@code <docs>/pauta/}. */
    public static String pautaDocsUrl() {
        return docsUrl() + "/pauta/";
    }

    /** Copyright notice (matches the bundled {@code LICENSE} file). */
    public static final String COPYRIGHT = "© 2026 Adrián Arturo De León Saldivar";
    /** Short license name; full terms are in the bundled {@code LICENSE} file. */
    public static final String LICENSE = "MIT License";
    /** The GitHub repository ({@code owner/name}) that publishes releases — the update-check source. */
    public static final String GITHUB_REPO = "adriandeleon/Editora";
    /** GitHub API endpoint for the latest published (non-prerelease, non-draft) release. */
    public static final String LATEST_RELEASE_API = "https://api.github.com/repos/" + GITHUB_REPO + "/releases/latest";
    /** Human-facing releases page (fallback link when the API response has no {@code html_url}). */
    public static final String RELEASES_PAGE = "https://github.com/" + GITHUB_REPO + "/releases/latest";

    private AppInfo() {}

    /** This build's release notes: its own release page, or the latest release for a development build
     *  (or an unfiltered {@code 0.0.0}) that has no tag of its own. */
    public static String releaseNotesUrl() {
        return releaseNotesUrl(VERSION);
    }

    static String releaseNotesUrl(String version) {
        if (version == null || version.isBlank() || isSnapshot(version) || "0.0.0".equals(version)) {
            return RELEASES_PAGE;
        }
        return "https://github.com/" + GITHUB_REPO + "/releases/tag/v" + version;
    }

    /**
     * The bundled {@code build-info.properties}, read once, when this class is first used (empty when it is
     * missing). The launch first uses the class on its config-prefetch thread ({@link #load()}), so the version,
     * the edition and the build time are in memory before the FX thread asks.
     */
    private static Properties readBuildInfo() {
        BlockingSites.enter("AppInfo build-info");
        Properties props = new Properties();
        try (InputStream in = AppInfo.class.getResourceAsStream("/com/editora/build-info.properties")) {
            if (in != null) {
                props.load(in);
            }
        } catch (IOException ignored) {
            // the fallbacks below serve
        }
        return props;
    }

    /** Reads the build information now, on the calling thread, if nothing has yet. */
    public static void load() {
        // Calling a static method initializes the class, which is the read.
    }

    /** The Maven-filtered project version (single source: {@code pom.xml}'s {@code <version>}); falls back
     *  to {@code "0.0.0"} for an unfiltered run that bypassed Maven resource filtering (e.g. straight from
     *  an IDE) — every real build (incl. {@code mvn javafx:run} and the dist image) filters it. */
    private static String loadVersion() {
        String v = BUILD_INFO.getProperty("build.version", "");
        // Unfiltered (e.g. run straight from an IDE) leaves the literal Maven placeholder.
        return !v.isEmpty() && !v.startsWith("${") ? v : "0.0.0";
    }

    /** One Maven-filtered value of {@code build-info.properties}, or {@code fallback} for an unfiltered run. */
    private static String loadProperty(String key, String fallback) {
        String v = BUILD_INFO.getProperty(key, "");
        return !v.isBlank() && !v.startsWith("${") ? v.strip() : fallback;
    }

    /** The Maven-filtered build timestamp; falls back gracefully for unfiltered/dev runs. */
    public static String buildTime() {
        if (BUILD_INFO.isEmpty()) {
            return "unknown";
        }
        String time = BUILD_INFO.getProperty("build.time", "");
        // Unfiltered (e.g. run straight from an IDE) leaves the literal Maven placeholder.
        return time.isEmpty() || time.startsWith("${") ? "(dev build)" : formatBuildTime(time);
    }

    private static final DateTimeFormatter BUILD_TIME = DateTimeFormatter.ofPattern(
                    "yyyy-MM-dd HH:mm:ss 'UTC'", Locale.ROOT)
            .withZone(ZoneOffset.UTC);

    /**
     * {@code build.time} as shown: a reproducible build stores the commit's {@code SOURCE_DATE_EPOCH} (seconds), which
     * reads as the clock-time builds' {@code yyyy-MM-dd HH:mm:ss UTC}; anything else is shown as it is.
     */
    static String formatBuildTime(String raw) {
        if (!raw.isEmpty() && raw.length() <= 12 && raw.chars().allMatch(c -> c >= '0' && c <= '9')) {
            return BUILD_TIME.format(Instant.ofEpochSecond(Long.parseLong(raw)));
        }
        return raw;
    }

    /**
     * Whether this build runs an unreleased development version, i.e. the pom carries {@code -SNAPSHOT}.
     * The release flow bumps the pom to {@code <next>-SNAPSHOT} right after each tag, so anything built
     * off {@code master} between releases answers {@code true} and anything built from a release tag
     * answers {@code false} — which is how a test build tells itself apart from a shipped one.
     */
    public static boolean isSnapshot() {
        return isSnapshot(VERSION);
    }

    /** Pure form of {@link #isSnapshot()}, for tests. */
    static boolean isSnapshot(String version) {
        return version != null && version.strip().toUpperCase(Locale.ROOT).endsWith(SNAPSHOT_SUFFIX);
    }

    /**
     * {@link #VERSION} without any {@code -SNAPSHOT} suffix — the release this build is working toward.
     * Use it wherever a version must be a plain dotted number: the native-installer/bundle metadata
     * (jpackage rejects a non-numeric {@code --app-version}) and the versioned docs URLs.
     */
    public static String releaseVersion() {
        return releaseVersion(VERSION);
    }

    /** Pure form of {@link #releaseVersion()}, for tests. */
    static String releaseVersion(String version) {
        if (version == null) {
            return "";
        }
        String v = version.strip();
        return isSnapshot(v) ? v.substring(0, v.length() - SNAPSHOT_SUFFIX.length()) : v;
    }

    /** A one-line version string for {@code --version}, e.g. {@code "Editora 1.0.0 (built …)"}. */
    public static String versionLine() {
        return NAME + " " + VERSION + " (built " + buildTime() + ")";
    }
}
