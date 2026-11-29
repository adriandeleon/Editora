package com.editora.config;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * A pull request's line comments drafted in Editora and not sent yet, kept in {@code reviews.json} under the pull
 * request's address ({@link ReviewStore#getPrDrafts}) so a crash or a kill does not lose them. {@code head} is the
 * commit {@code drafts} were written on: they are only sent with a review pinned to it. {@code earlier} are drafts
 * written on an older head, kept to be read (their lines may have moved) and never sent. A Jackson-serialized record.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record StoredPrDrafts(String head, List<Draft> drafts, List<Draft> earlier) {

    public StoredPrDrafts {
        head = head == null ? "" : head;
        drafts = drafts == null ? List.of() : List.copyOf(drafts);
        earlier = earlier == null ? List.of() : List.copyOf(earlier);
    }

    /** Whether nothing is kept. */
    public boolean isEmpty() {
        return drafts.isEmpty() && earlier.isEmpty();
    }

    /** One draft: as {@code com.editora.github.PrLineDraft} has it (lines 1-based, {@code left} the base side). */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Draft(String id, String path, boolean left, int startLine, int line, String body) {

        public Draft {
            id = id == null ? "" : id;
            path = path == null ? "" : path;
            body = body == null ? "" : body;
        }
    }
}
