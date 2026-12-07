package com.editora.ui;

import static com.editora.i18n.Messages.tr;

/**
 * What a review beside the chat shows, picked on the switch at its top ({@link ReviewScopeBar}): the agent's last
 * turn, what agents changed since you last reviewed, every uncommitted change, or what the branch changes since it
 * left the default branch. Each is a review the window could already open; the switch puts them in one place.
 */
enum ReviewScope {
    LAST_TURN("review.scope.lastTurn"),
    SINCE_REVIEW("review.scope.sinceReview"),
    UNCOMMITTED("review.scope.uncommitted"),
    BRANCH("review.scope.branch");

    private final String key;

    ReviewScope(String key) {
        this.key = key;
    }

    /** The switch's label for it. */
    String label() {
        return tr(key);
    }
}
