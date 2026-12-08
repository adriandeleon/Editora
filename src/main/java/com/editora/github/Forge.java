package com.editora.github;

import java.util.Map;

import com.editora.config.Settings;
import com.editora.i18n.Messages;

/**
 * A code forge Editora reaches through its own command-line client: GitHub through {@code gh}, GitLab through
 * {@code glab}. The service, the tool window, the review tab, the inline review and the status bar's checks are one
 * implementation; what differs per forge is here — the client, its environment, the setting that turns it on, the
 * {@link ForgeCli} that builds its arguments and reads its answers, the {@link ForgeReview} that reads and answers
 * review threads, and the message keys its user-facing text is looked up under.
 *
 * <p>GitLab is an alpha: off by default, marked Alpha in Settings.
 */
public enum Forge {
    GITHUB(
            "github",
            "GitHub",
            "gh",
            Map.of(
                    "GH_PROMPT_DISABLED", "1",
                    "GH_NO_UPDATE_NOTIFIER", "1",
                    "GH_PAGER", "cat",
                    "CLICOLOR", "0",
                    "NO_COLOR", "1")),
    GITLAB(
            "gitlab",
            "GitLab",
            "glab",
            Map.of(
                    "GLAB_NO_PROMPT", "1",
                    "GLAB_CHECK_UPDATE", "false",
                    "GLAB_SEND_TELEMETRY", "false",
                    "GLAB_NOTIFY_SKILL_UPDATES", "false",
                    "GLAB_PAGER", "cat",
                    "GLAB_COLOR", "never",
                    "GLAB_DISPLAY_HYPERLINKS", "false",
                    "CLICOLOR", "0",
                    "NO_COLOR", "1"));

    private final String id;
    private final String displayName;
    private final String command;
    private final Map<String, String> env;

    Forge(String id, String displayName, String command, Map<String, String> env) {
        this.id = id;
        this.displayName = displayName;
        this.command = command;
        this.env = env;
    }

    /** The prefix of this forge's command ids, tool window id and message keys: {@code github}, {@code gitlab}. */
    public String id() {
        return id;
    }

    /** The forge's name as shown ({@code GitHub}, {@code GitLab}): a product name, not translated. */
    public String displayName() {
        return displayName;
    }

    /** The client's executable name ({@code gh}, {@code glab}): what is run when no path is configured. */
    public String command() {
        return command;
    }

    /**
     * The child environment of every call: never prompt, never page, never colour, never check for updates or send
     * usage data — so output parses cleanly and nothing can block waiting for a terminal.
     */
    public Map<String, String> env() {
        return env;
    }

    /** {@code id + "." + suffix}: a command id of this forge ({@code gitlab.refresh}). */
    public String cmd(String suffix) {
        return id + "." + suffix;
    }

    /** Whether this forge's integration is switched on in {@code s}. */
    public boolean enabled(Settings s) {
        return this == GITLAB ? s.isGitlabSupport() : s.isGithubSupport();
    }

    /** Switches this forge's integration on or off in {@code s}. */
    public void setEnabled(Settings s, boolean on) {
        if (this == GITLAB) {
            s.setGitlabSupport(on);
        } else {
            s.setGithubSupport(on);
        }
    }

    /** The client path the user configured for this forge ({@code ""}: the one on PATH). */
    public String configuredPath(Settings s) {
        return this == GITLAB ? s.getGlabPath() : s.getGhPath();
    }

    /** The command-line strategy for this forge's client. */
    public ForgeCli cli() {
        return this == GITLAB ? GlabCli.INSTANCE : GhCli.INSTANCE;
    }

    /** How this forge's review threads are read, replied to and resolved. */
    public ForgeReview review() {
        return this == GITLAB ? GlDiscussions.INSTANCE : PrThreads.REVIEW;
    }

    /** How the forge writes a pull request's number: {@code #12} on GitHub, {@code !12} (a merge request) on GitLab. */
    public String numberMark() {
        return this == GITLAB ? "!" : "#";
    }

    /** Whether the forge keeps a per-user "viewed" mark on each file of a pull request (GitHub does, GitLab not). */
    public boolean supportsViewedFiles() {
        return this == GITHUB;
    }

    /**
     * The message key this forge shows for {@code key}, which is always written as GitHub's. GitHub: {@code key}.
     * GitLab: the key with {@code github} spelled {@code gitlab} ({@code status.github.noPrs} →
     * {@code status.gitlab.noPrs}); a key without that word ({@code dialog.createPr.title}) is looked up as
     * {@code gitlab.<key>} when the catalog has one — the text that names a pull request — and is shared otherwise
     * ({@code dialog.createPr.titleLabel}: "Title"). A GitLab key the catalog lacks falls back to GitHub's rather
     * than show a raw key.
     */
    public String key(String key) {
        if (this == GITHUB || key == null) {
            return key;
        }
        String mapped = mappedKey(key);
        return Messages.has(mapped) ? mapped : key;
    }

    /** {@link #key}'s mapping without the catalog check: what the GitLab key is called. Pure. */
    public static String mappedKey(String key) {
        if (key.contains("github")) {
            return key.replace("github", "gitlab");
        }
        if (key.contains("Github")) {
            return key.replace("Github", "Gitlab");
        }
        return "gitlab." + key;
    }

    /** {@link Messages#tr(String, Object...)} of this forge's {@link #key}. */
    public String tr(String key, Object... args) {
        return Messages.tr(key(key), args);
    }
}
