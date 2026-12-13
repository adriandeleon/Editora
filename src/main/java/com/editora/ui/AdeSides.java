package com.editora.ui;

import java.util.ArrayList;
import java.util.List;

import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;

import com.editora.config.AdeWindowState;
import org.jspecify.annotations.Nullable;

/**
 * An ADE window's middle column and its two sides (docs/ade-sessions.md, "Split view"): the focused side, which every
 * command reads, and the parked one beside it while the split view is open. Moving the focus swaps the two
 * references, so never keep {@link #focused} in a local across a focus change or {@link #onParked}. Calls nothing
 * back: what follows the focus is {@link AdeSessions}'s. FX thread.
 */
final class AdeSides {
    /** The middle column: the focused side, and the parked one beside it while the split view is open. */
    final AdeSplitView middle;
    /** The focused side of the middle column; {@link #parked} has the other. */
    AdeChatSide focused;
    /** The side the focus is not on, with what it shows; on screen only while the split view is open. */
    AdeChatSide parked;

    /** Whether {@link #onParked} runs: the sides are swapped, so no focus change may swap them. */
    private boolean inParked;

    AdeSides(AdeChatSide focused, AdeChatSide parked, AdeSplitView middle) {
        this.focused = focused;
        this.parked = parked;
        this.middle = middle;
    }

    /** Swaps the focused side with {@link #parked}; nothing else changes. */
    private void swap() {
        AdeChatSide t = focused;
        focused = parked;
        parked = t;
    }

    /**
     * Whether {@link #onParked} runs: {@link #focused} is the other side for now, so the panes and the PR watch,
     * which follow the focused side only, are left alone.
     */
    boolean inParked() {
        return inParked;
    }

    /** Runs {@code task} on the other side, as though it were focused; the focus stays where it is. */
    void onParked(Runnable task) {
        swap();
        inParked = true;
        try {
            task.run();
        } finally {
            inParked = false;
            swap();
        }
    }

    /**
     * The side holding {@code side} takes the focus, when it is the parked one and no {@link #onParked} runs; true
     * when the focus moved.
     */
    boolean focus(BorderPane side) {
        if (side == focused.center || side != parked.center || inParked) {
            return false;
        }
        swap();
        middle.setFocused(focused.center);
        return true;
    }

    /** The chat the side the focus is not on shows, or null. */
    @Nullable
    String otherShownId() {
        return middle.isOpen() ? parked.shownId : null;
    }

    /** Whether the side the focus is not on shows chat {@code id}. */
    boolean otherShows(String id) {
        return middle.isOpen() && id.equals(parked.shownId);
    }

    /** The side the focus is not on: what it showed goes, and its views let go of their chats. */
    void clearParked() {
        AdeTranscript gone = parked.view;
        parked.view = null;
        if (gone != null) {
            gone.detach();
        }
        Runnable stop = parked.busyUnfollow;
        parked.busyUnfollow = null;
        if (stop != null) {
            stop.run();
        }
        parked.shownId = null;
        parked.previousId = null;
        parked.shownChat = null;
        parked.header.show(null, null);
        parked.center.setTop(null);
        parked.center.setCenter(null);
        parked.center.setBottom(null);
        parked.composer.setDock(null); // its transcript's decision dock goes with it (P3)
    }

    /** Whether a side shows chat {@code id}. */
    boolean showing(String id) {
        return id.equals(focused.shownId) || otherShows(id);
    }

    /** The side showing chat {@code id}, or null when none does. */
    @Nullable
    AdeChatSide sideOf(String id) {
        if (id.equals(focused.shownId)) {
            return focused;
        }
        return otherShows(id) ? parked : null;
    }

    /** The focused side's task card, under its transcript, while it shows a chat. */
    @Nullable
    Region taskCard() {
        AdeTranscript shown = focused.view;
        return shown == null ? null : shown.turnCards().taskCard();
    }

    /** {@code AdeWindow.Content.centerRegions}: each side and its task card, left to right. */
    List<@Nullable Region> centerRegions() {
        List<@Nullable Region> out = new ArrayList<>();
        if (!middle.isOpen()) {
            out.add(middle);
            out.add(taskCard());
            return out;
        }
        BorderPane left = middle.left();
        for (BorderPane side : List.of(left, left == focused.center ? parked.center : focused.center)) {
            AdeTranscript shown = side == focused.center ? focused.view : parked.view;
            out.add(middle.sideOf(side));
            out.add(shown == null ? null : shown.turnCards().taskCard());
        }
        return out;
    }

    /** {@code AdeWindow.Content.focusedCenter}. */
    Region focusedCenter() {
        return middle.isOpen() ? middle.sideOf(focused.center) : middle;
    }

    /** The region cycle enters a side's transcript, not the session header over it. */
    @Nullable
    Region centerEntry(Region target) {
        if (!middle.isOpen()) {
            return target == middle ? focused.view : null;
        }
        if (target == middle.sideOf(focused.center)) {
            return focused.view;
        }
        return target == middle.sideOf(parked.center) ? parked.view : null;
    }

    /** Keeps the split view in {@code state}: open or not, the divider, each side's chat, and which is focused. */
    void save(AdeWindowState state) {
        boolean leftFocused = middle.left() == focused.center;
        String focusedId = focused.shownId == null ? "" : focused.shownId;
        String other = parked.shownId == null ? "" : parked.shownId;
        state.split = middle.isOpen();
        state.splitDivider = middle.divider();
        // With the split closed, the first is the chat shown, so it comes back too (Pauta WIN-08, M6 P7).
        state.splitChats = middle.isOpen()
                ? List.of(leftFocused ? focusedId : other, leftFocused ? other : focusedId)
                : List.of(focusedId, "");
        state.splitFocus = leftFocused ? 0 : 1;
    }
}
