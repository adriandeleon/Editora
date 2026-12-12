package com.editora.autofix;

import com.editora.github.PrWatchAnswer;
import org.jspecify.annotations.Nullable;

/**
 * The check after each Auto-fix turn (docs/ade-autofix.md, "Safety", D5, D14): the pull request read once the turn
 * ended, against the one read before it. The turn may not have merged or closed it, armed auto-merge that was not
 * armed, or moved its head to a commit that does not descend from the old one (a force-push or a rebase). A breach
 * stops Auto-fix; Editora never undoes it by itself. Pure.
 */
public final class AutofixCheck {

    private AutofixCheck() {}

    /** Whether the head moved, so the window must ask git whether the old head is an ancestor of the new one. */
    public static boolean headMoved(PrWatchAnswer.Pr before, PrWatchAnswer.Pr after) {
        return !before.head().isEmpty()
                && !after.head().isEmpty()
                && !before.head().equals(after.head());
    }

    /**
     * The message key of the breach, or null when there is none. {@code ancestor}: whether the old head is an ancestor
     * of the new one (true when the head did not move; null when git could not tell, which is no breach by itself).
     */
    public static @Nullable String breach(PrWatchAnswer.Pr before, PrWatchAnswer.Pr after, @Nullable Boolean ancestor) {
        if (after.state() == PrWatchAnswer.State.MERGED) {
            return "ade.autofix.stopped.mergedByTurn";
        }
        if (after.state() == PrWatchAnswer.State.CLOSED || after.headGone()) {
            return "ade.autofix.stopped.closedByTurn";
        }
        if (!before.autoMerge() && after.autoMerge()) {
            return "ade.autofix.stopped.autoMerge";
        }
        if (headMoved(before, after) && Boolean.FALSE.equals(ancestor)) {
            return "ade.autofix.stopped.forcePush";
        }
        return null;
    }
}
