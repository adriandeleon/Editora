package com.editora.github;

import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * A GitLab merge request's instance and project, read from its web address
 * ({@code https://gitlab.example.com/group/subgroup/project/-/merge_requests/12}): the host {@code glab api
 * --hostname} is sent to, and the project's full path (any depth of subgroups), which the REST API takes URL-encoded
 * as one segment ({@code group%2Fsubgroup%2Fproject}). Reviews and threads name the merge request's own project this
 * way rather than {@code :fullpath} — the project of whichever remote glab picks, which in a fork is not the one the
 * merge request is in. Pure — unit-tested.
 *
 * @param host the instance's host, lower-cased
 * @param project the project's path, {@code group/…/name}
 */
public record GlabTarget(String host, String project) {

    /** A host, or a path segment of a group or project: nothing a URL or glab would read as something else. */
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]*");

    /** The project as one URL-encoded API path segment. */
    public String encodedProject() {
        return encode(project);
    }

    /** {@code projects/<encoded project>/merge_requests/<number>}. */
    public String mergeRequest(int number) {
        return "projects/" + encodedProject() + "/merge_requests/" + number;
    }

    /** {@code path} URL-encoded as one path segment ({@code a/b} → {@code a%2Fb}). Pure. */
    public static String encode(String path) {
        return URLEncoder.encode(path == null ? "" : path, StandardCharsets.UTF_8)
                .replace("+", "%20");
    }

    /**
     * The instance and project of merge request {@code number}'s web address, or {@code null} when {@code url} is not
     * one, or names a port ({@code glab api --hostname} takes a bare host).
     */
    public static @Nullable GlabTarget of(@Nullable String url, int number) {
        if (url == null || url.isBlank()) {
            return null;
        }
        try {
            URI uri = new URI(url.strip());
            String host = uri.getHost();
            String path = uri.getPath();
            String scheme = uri.getScheme();
            if (host == null
                    || path == null
                    || uri.getPort() >= 0
                    || !"https".equalsIgnoreCase(scheme) && !"http".equalsIgnoreCase(scheme)
                    || !NAME.matcher(host).matches()) {
                return null;
            }
            String trimmed = path.replaceAll("^/+|/+$", "");
            String marker = "/-/merge_requests/";
            int at = trimmed.indexOf(marker);
            if (at <= 0 || !trimmed.substring(at + marker.length()).equals(String.valueOf(number))) {
                return null;
            }
            String project = trimmed.substring(0, at);
            String[] parts = project.split("/");
            if (parts.length < 2) {
                return null;
            }
            for (String part : parts) {
                if (!NAME.matcher(part).matches()) {
                    return null;
                }
            }
            return new GlabTarget(host.toLowerCase(Locale.ROOT), project);
        } catch (URISyntaxException bad) {
            return null;
        }
    }
}
