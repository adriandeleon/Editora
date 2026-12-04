package com.editora.update;

/**
 * A published release, parsed from the GitHub releases API — the normalized {@code version} (the tag with any
 * leading {@code v} stripped, e.g. {@code 0.9.5}), the human-facing release page {@code url}, the release
 * {@code name} (may be blank) and its {@code notes}, the release's Markdown body ("" when it has none, or when this
 * was rebuilt from what an earlier check kept). Pure data, toolkit-free.
 */
public record ReleaseInfo(String version, String url, String name, String notes) {

    /** A release whose notes are not known. */
    public ReleaseInfo(String version, String url, String name) {
        this(version, url, name, "");
    }
}
