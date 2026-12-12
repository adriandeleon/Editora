package com.editora.config;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Secrets in a Git remote URL. Settings Sync refuses a URL that carries one, and a configuration export strips it.
 * Pure.
 */
public final class UrlCredentials {

    private UrlCredentials() {}

    /**
     * Whether {@code url} carries a secret: a password after the user name ({@code https://me:TOKEN@host/…}), or
     * a user name that is itself an access token ({@code https://ghp_…@github.com/…}). Settings Sync refuses
     * such a URL — it would sit in plain text in the settings file, its exports and the clone's
     * {@code .git/config}. An SSH user ({@code git@host:…}, {@code ssh://git@host/…}) is never a secret. Pure.
     */
    public static boolean hasCredentials(String url) {
        if (url == null) {
            return false;
        }
        Matcher m =
                Pattern.compile("^\\s*([A-Za-z][A-Za-z0-9+.-]*)://([^/@?#]*)@").matcher(url);
        if (!m.find()) {
            return false; // no scheme (scp-like git@host:path) or no user-info
        }
        String scheme = m.group(1).toLowerCase(Locale.ROOT);
        String userInfo = m.group(2);
        int colon = userInfo.indexOf(':');
        if (colon >= 0) {
            return colon < userInfo.length() - 1; // "user:secret"
        }
        return (scheme.equals("http") || scheme.equals("https")) && looksLikeToken(userInfo);
    }

    /**
     * {@code url} without the secret {@link #hasCredentials} finds: {@code https://me:TOKEN@host/r.git} becomes
     * {@code https://me@host/r.git}, and {@code https://ghp_…@host/r.git} becomes {@code https://host/r.git}. Git
     * then asks the credential helper (or SSH) for what the URL no longer carries. Anything else is returned as
     * it is. Pure.
     */
    public static String withoutCredentials(String url) {
        if (!hasCredentials(url)) {
            return url;
        }
        Matcher m =
                Pattern.compile("^(\\s*[A-Za-z][A-Za-z0-9+.-]*://)([^/@?#]*)@").matcher(url);
        m.find(); // hasCredentials matched the same prefix
        String userInfo = m.group(2);
        int colon = userInfo.indexOf(':');
        String user = colon >= 0 ? userInfo.substring(0, colon) : "";
        if (looksLikeToken(user)) {
            user = ""; // "ghp_…:x-oauth-basic": the user name is the token
        }
        return m.group(1) + (user.isEmpty() ? "" : user + "@") + url.substring(m.end());
    }

    private static boolean looksLikeToken(String user) {
        return user.matches("(ghp|gho|ghu|ghs|ghr)_\\w+|github_pat_\\w+|glpat-[\\w-]+") || user.matches("[\\w-]{30,}");
    }
}
