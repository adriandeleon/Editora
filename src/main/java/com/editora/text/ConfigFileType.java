package com.editora.text;

import java.util.Locale;
import java.util.Set;

import org.jspecify.annotations.Nullable;

/**
 * Resolves a file name or full path to a language id when the type is determined by the file's
 * <em>name or location</em> rather than a plain extension (e.g. {@code Dockerfile}, {@code ~/.ssh/config},
 * {@code /etc/hosts}, {@code .git/config}).
 *
 * <p>Pure (no toolkit), so it is unit-tested, and shared by {@link LanguageRegistry} (which needs the
 * language <em>name</em>) and {@code GrammarRegistry} (which needs the TextMate <em>scope</em>) so the two
 * can never disagree about which files are special. Returns {@code null} when the name/path is not one of
 * these cases — the caller then falls back to its extension map.
 *
 * <p>Accepts either a bare file name or a full path. Rules that depend on a parent directory (an SSH
 * {@code config} under {@code .ssh/}, {@code hosts} under {@code etc/}, a Git {@code config} under
 * {@code .git/}) only fire when a path is supplied; with a bare name they are skipped, which is why
 * {@code EditorBuffer.setPath} passes the full path.
 */
public final class ConfigFileType {

    private ConfigFileType() {}

    /**
     * Every language id {@link #resolve} returns ({@code UserLanguagesTest} holds it to the method's source). A user
     * language may not take one ({@link LanguageRegistry#builtInNames}).
     */
    static final Set<String> LANGUAGES = Set.of(
            "apt-sources",
            "caddyfile",
            "clojure",
            "crontab",
            "deb822",
            "debian-changelog",
            "dockerfile",
            "dotenv",
            "fstab",
            "gitattributes",
            "git-config",
            "groovy",
            "hosts",
            "ignore",
            "ini",
            "interfaces",
            "json",
            "just",
            "makefile",
            "pip-requirements",
            "python",
            "ruby",
            "shell",
            "ssh-config",
            "starlark",
            "toml",
            "xml",
            "yaml");

    /** The language id for a name/location-determined config file, or {@code null} if not special. */
    public static @Nullable String resolve(String fileNameOrPath) {
        if (fileNameOrPath == null || fileNameOrPath.isEmpty()) {
            return null;
        }
        String norm = fileNameOrPath.replace('\\', '/');
        int slash = norm.lastIndexOf('/');
        String base = slash >= 0 ? norm.substring(slash + 1) : norm;
        String lower = base.toLowerCase(Locale.ROOT);

        // Dockerfile / Containerfile — extension-less, or a tag suffix (e.g. Dockerfile.dev).
        if (lower.equals("dockerfile")
                || lower.equals("containerfile")
                || lower.startsWith("dockerfile.")
                || lower.startsWith("containerfile.")) {
            return "dockerfile";
        }
        // dotenv — ".env", "<name>.env", ".env.local" / ".env.production", ...
        if (lower.equals(".env") || lower.startsWith(".env.") || lower.endsWith(".env")) {
            return "dotenv";
        }
        // Makefile — extension-less ("Makefile"/"makefile"/"GNUmakefile") or a suffix form
        // ("Makefile.inc"); the .mk/.mak/.make extensions are matched by the extension map.
        if (lower.equals("makefile") || lower.equals("gnumakefile") || lower.startsWith("makefile.")) {
            return "makefile";
        }
        // Bun's text lockfile is JSON with trailing commas (JSONC), read by the JSON server as such.
        if (lower.equals("bun.lock")) {
            return "json";
        }
        // just command-runner file — "justfile"/".justfile" (case-insensitive by convention).
        if (lower.equals("justfile") || lower.equals(".justfile")) {
            return "just";
        }
        // Git attributes — ".gitattributes" anywhere, or the repo-local ".git/info/attributes".
        if (lower.equals(".gitattributes") || (lower.equals("attributes") && hasAncestor(norm, ".git"))) {
            return "gitattributes";
        }
        // SSH client/daemon config — explicit names anywhere, "config" under a .ssh dir, or any file in
        // a drop-in dir (ssh_config.d / sshd_config.d, or .ssh/config.d). A bare "config" is matched only
        // via the .ssh ancestor (too generic otherwise).
        if (lower.equals("ssh_config")
                || lower.equals("sshd_config")
                || (lower.equals("config") && hasAncestor(norm, ".ssh"))
                || hasAncestor(norm, "ssh_config.d")
                || hasAncestor(norm, "sshd_config.d")
                || (hasAncestor(norm, ".ssh") && hasAncestor(norm, "config.d"))) {
            return "ssh-config";
        }
        // Git config — ".gitconfig", "/etc/gitconfig", "<name>.gitconfig", or ".git/config".
        if (lower.equals(".gitconfig")
                || lower.equals("gitconfig")
                || lower.endsWith(".gitconfig")
                || (lower.equals("config") && hasAncestor(norm, ".git"))) {
            return "git-config";
        }
        // crontab — literal "crontab", a *.cron / *.crontab file, or any file in a cron.d drop-in dir.
        if (lower.equals("crontab")
                || lower.endsWith(".cron")
                || lower.endsWith(".crontab")
                || hasAncestor(norm, "cron.d")) {
            return "crontab";
        }
        // Caddyfile — usually the literal "Caddyfile" (or a *.caddyfile suffix).
        if (lower.equals("caddyfile") || lower.endsWith(".caddyfile")) {
            return "caddyfile";
        }
        // /etc/fstab — the literal basename, or a saved copy with a *.fstab suffix.
        if (lower.equals("fstab") || lower.endsWith(".fstab")) {
            return "fstab";
        }
        // /etc/hosts — only under an "etc" dir; a bare "hosts" collides with Ansible inventory files.
        if (lower.equals("hosts") && hasAncestor(norm, "etc")) {
            return "hosts";
        }
        // Debian/Ubuntu deb822 (RFC822 paragraphs): APT *.sources, *.dsc source control,
        // debian/control, debian/copyright, and /etc/apt/preferences{,.d}.
        if (lower.endsWith(".sources")
                || lower.endsWith(".dsc")
                || ((lower.equals("control") || lower.equals("copyright")) && hasAncestor(norm, "debian"))
                || (lower.equals("preferences") && hasAncestor(norm, "apt"))
                || hasAncestor(norm, "preferences.d")) {
            return "deb822";
        }
        // Classic one-line APT sources: /etc/apt/sources.list or a *.list under sources.list.d
        // (a *.sources there is deb822 and already matched above).
        if (lower.equals("sources.list") || hasAncestor(norm, "sources.list.d")) {
            return "apt-sources";
        }
        // Debian ifupdown network config: /etc/network/interfaces or a file under interfaces.d.
        if ((lower.equals("interfaces") && hasAncestor(norm, "network")) || hasAncestor(norm, "interfaces.d")) {
            return "interfaces";
        }
        // Debian packaging changelog: debian/changelog (or an installed changelog.Debian).
        if ((lower.equals("changelog") && hasAncestor(norm, "debian")) || lower.equals("changelog.debian")) {
            return "debian-changelog";
        }
        // .editorconfig — INI-style key/value sections.
        if (lower.equals(".editorconfig")) {
            return "ini";
        }
        // Ignore files share one glob/comment syntax: .gitignore, .dockerignore, .npmignore,
        // .eslintignore, .prettierignore, .vscodeignore, ... (any dotfile ending in "ignore").
        if (lower.startsWith(".") && lower.endsWith("ignore")) {
            return "ignore";
        }
        // Shell scripts known by name or place: startup and alias dotfiles, the system-wide /etc copies, direnv's
        // .envrc, the build wrappers, package recipes (see ShellFiles — the one list the registries share). Before
        // the generic "rc" rule below, which would read .envrc or /etc/zshrc as INI.
        if (ShellFiles.isShellName(lower, norm)) {
            return "shell";
        }
        // Ruby DSL build/config files — no extension, but pure Ruby. (Gemfile.lock / Podfile.lock are
        // their own formats and intentionally not matched here.)
        switch (lower) {
            case "gemfile":
            case "rakefile":
            case "guardfile":
            case "capfile":
            case "thorfile":
            case "berksfile":
            case "brewfile":
            case "podfile":
            case "vagrantfile":
            case "fastfile":
            case "appfile":
            case "dangerfile":
                return "ruby";
            default:
                break;
        }
        // Python packaging files: pip requirements/constraints, Pipenv's Pipfile (TOML) and lock (JSON), and the
        // TOML lock files of Poetry, uv and PDM.
        if (isPipRequirements(lower, norm)) {
            return "pip-requirements";
        }
        switch (lower) {
            case "pipfile":
            case "poetry.lock":
            case "uv.lock":
            case "pdm.lock":
                return "toml";
            case "pipfile.lock":
                return "json";
            default:
                break;
        }
        // Clojure project files: Leiningen's project.clj and Babashka's bb.edn. Their extensions already map to
        // Clojure; naming them here keeps them Clojure files whatever the extension tables say.
        if (lower.equals("project.clj") || lower.equals("bb.edn")) {
            return "clojure";
        }
        // Jenkins pipeline — Groovy (literal "Jenkinsfile" or a "Jenkinsfile.<env>" suffix).
        if (lower.equals("jenkinsfile") || lower.startsWith("jenkinsfile.")) {
            return "groovy";
        }
        // .gitmodules uses the same syntax as .gitconfig.
        if (lower.equals(".gitmodules")) {
            return "git-config";
        }
        // Lint/tool configs in INI (key=value / [section]) form — no extension.
        switch (lower) {
            case ".npmrc":
            case "pylintrc":
            case ".pylintrc":
            case ".flake8":
            case ".coveragerc":
            case ".pep8":
            case ".gitlint":
            case ".hgrc":
                return "ini";
            default:
                break;
        }
        // Tool configs in YAML form — no extension.
        switch (lower) {
            case ".clang-format":
            case ".clang-tidy":
            case ".condarc":
            case ".gemrc":
            case ".yamllint":
                return "yaml";
            default:
                break;
        }
        // JS/web tool rc files — the bare forms are JSON by convention (the explicit .json/.yaml/.js
        // variants are matched by extension; a few of these can also be YAML, but JSON is the default).
        switch (lower) {
            case ".babelrc":
            case ".eslintrc":
            case ".prettierrc":
            case ".stylelintrc":
            case ".swcrc":
            case ".bowerrc":
            // Node test, coverage and release tools: JSON (or YAML, which the JSON grammar reads acceptably), not
            // the INI the generic *rc rule below would make them.
            case ".mocharc":
            case ".nycrc":
            case ".c8rc":
            case ".lintstagedrc":
            case ".huskyrc":
            case ".releaserc":
            case ".jshintrc":
                return "json";
            default:
                break;
        }
        // Eclipse project metadata is XML.
        if (lower.equals(".classpath") || lower.equals(".project")) {
            return "xml";
        }
        // Python by another name: a PYTHONSTARTUP file and SCons build scripts are Python; Bazel and Tilt build
        // files are Starlark, a Python dialect. Before the generic rc rule, which read
        // .pythonrc as INI.
        switch (lower) {
            case ".pythonrc", "pythonrc", ".pythonstartup", "sconstruct", "sconscript" -> {
                return "python";
            }
            case "build.bazel", "workspace.bazel", "module.bazel", "tiltfile" -> {
                return "starlark";
            }
            default -> {}
        }
        if (base.equals("BUILD") || base.equals("WORKSPACE")) {
            return "starlark"; // Bazel's spelling: a lower-case `build` is far more often a shell script
        }
        // Generic "rc" config files not caught by a more specific rule above (e.g. .vimrc, .inputrc,
        // .screenrc, .nanorc, .curlrc, .wgetrc, .netrc, .mailrc, /etc/inputrc): most "rc" runtime-config
        // files are INI-style key/value, so default them to INI. Restricted to an extension-less name
        // (or a single-dot dotfile) ending in "rc" so it can't hijack ordinary files that merely contain
        // "rc" (e.g. march.txt → text via the extension map). Specific rc formats handled above win
        // (.bashrc/.envrc=shell, .npmrc=ini, .babelrc=json, .condarc=yaml, ...).
        boolean dotfileNoExt = base.startsWith(".") && base.indexOf('.', 1) < 0;
        boolean noExtension = base.indexOf('.') < 0;
        if (lower.length() > 2 && lower.endsWith("rc") && (noExtension || dotfileNoExt)) {
            return "ini";
        }
        return null;
    }

    /** True if {@code normalizedPath} (forward-slash separators) has a directory segment equal to {@code dir}. */
    private static boolean hasAncestor(String normalizedPath, String dir) {
        int slash = normalizedPath.lastIndexOf('/');
        if (slash < 0) {
            return false; // bare name: no ancestor directories to inspect
        }
        for (String seg : normalizedPath.substring(0, slash).split("/")) {
            if (seg.equals(dir)) {
                return true;
            }
        }
        return false;
    }

    /**
     * A pip requirements file: {@code requirements.txt} and its variants ({@code requirements-dev.txt},
     * {@code dev-requirements.txt}, {@code requirements.in} for pip-tools), {@code constraints*.txt},
     * {@code *.pip}, and any {@code .txt}/{@code .in} inside a {@code requirements/} folder.
     */
    static boolean isPipRequirements(String lower, String norm) {
        boolean txtOrIn = lower.endsWith(".txt") || lower.endsWith(".in");
        if (txtOrIn && (lower.contains("requirements") || lower.startsWith("constraints"))) {
            return true;
        }
        return lower.endsWith(".pip") || (txtOrIn && hasAncestor(norm, "requirements"));
    }
}
