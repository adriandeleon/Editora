package com.editora.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import javafx.scene.control.Tab;

import com.editora.diff.PatchWriter;
import com.editora.perf.OffFx;
import com.editora.review.ReviewFileGroups;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * {@code diff.reviewWalkthrough} and {@code diff.reviewWalkthroughAi}: a walkthrough of the review tab in front (what
 * it does, the risky spots, an order to read it in), with each file's unified diff in review order. The first asks
 * the AI Agent when it is on and otherwise AI Actions; the second always uses AI Actions, streaming the answer into
 * a new {@code walkthrough.md} buffer. The diffs are written off the FX thread and bounded to {@link #MAX_CHARS};
 * files past it are counted, not sent.
 */
final class ReviewWalkthrough {

    /** The most diff text one walkthrough sends. */
    static final int MAX_CHARS = 80_000;

    /** Where a walkthrough goes. */
    enum Route {
        AGENT,
        AI_ACTIONS,
        NONE
    }

    private ReviewWalkthrough() {}

    /**
     * Where {@code diff.reviewWalkthrough} sends the review: the AI Agent when it is on, else AI Actions when they
     * are, else nowhere. Pure.
     */
    static Route route(boolean agentOn, boolean aiActionsOn) {
        if (agentOn) {
            return Route.AGENT;
        }
        return aiActionsOn ? Route.AI_ACTIONS : Route.NONE;
    }

    /**
     * The status key when neither the agent nor AI Actions can take the walkthrough: the master switch, Simple UI
     * mode, or else the two features. Pure.
     */
    static String noRouteKey(boolean masterOn, boolean simpleMode) {
        if (!masterOn) {
            return "status.ai.masterDisabled";
        }
        return simpleMode ? "status.ai.simpleMode" : "status.review.walkthroughNoAi";
    }

    /** {@code diff.reviewWalkthrough}: the agent when it is on, else AI Actions. */
    static void ask(MainController mc) {
        PatchReviewPane review = review(mc);
        if (review == null) {
            return;
        }
        switch (route(mc.agentCoordinator.isEnabled(), mc.aiCoordinator.isEnabled())) {
            case AGENT -> askAgent(mc, review);
            case AI_ACTIONS -> askAiActions(mc, review);
            case NONE -> {
                var settings = mc.config.getSettings();
                mc.setStatus(tr(noRouteKey(settings.isAiEnabled(), mc.chrome.simpleModeActive())));
            }
        }
    }

    /** {@code diff.reviewWalkthroughAi}: always AI Actions. */
    static void askAi(MainController mc) {
        PatchReviewPane review = review(mc);
        if (review != null) {
            askAiActions(mc, review);
        }
    }

    private static @Nullable PatchReviewPane review(MainController mc) {
        Tab tab = mc.editorArea.selectedTab();
        if (tab == null || !(tab.getUserData() instanceof PatchReviewPane review)) {
            mc.setStatus(tr("status.review.walkthroughNoReview"));
            return null;
        }
        return review;
    }

    private static void askAgent(MainController mc, PatchReviewPane review) {
        withPrompt(review, prompt -> {
            mc.toolWindows.open(mc.agentToolWindow, true);
            mc.agentCoordinator.sendPrompt(prompt);
            mc.setStatus(tr("status.review.walkthroughAsked"));
        });
    }

    private static void askAiActions(MainController mc, PatchReviewPane review) {
        if (!mc.aiCoordinator.checkReady()) {
            return; // disabled, no key or busy: the status says which, before any diff is written
        }
        withPrompt(review, mc.aiCoordinator::reviewWalkthrough);
    }

    /** Builds the prompt off the FX thread from the panes' texts (taken here, on it) and hands it over on FX. */
    private static void withPrompt(PatchReviewPane review, Consumer<String> then) {
        List<DiffViewerPane.PatchRequest> requests =
                review.panes().stream().map(DiffViewerPane::patchRequest).toList(); // the texts, taken on the FX thread
        OffFx.then("review-walkthrough", () -> prompt(requests), built -> {
            String prompt = built.value();
            if (prompt != null) {
                then.accept(prompt);
            }
        });
    }

    /** The walkthrough prompt for {@code requests}, their diffs bounded to {@link #MAX_CHARS}. Pure. */
    static String prompt(List<DiffViewerPane.PatchRequest> requests) {
        List<String> patches = new ArrayList<>();
        int used = 0;
        int omitted = 0;
        for (DiffViewerPane.PatchRequest r : requests) {
            String patch = PatchWriter.unifiedDiff(r.leftLabel(), r.rightLabel(), r.leftText(), r.rightText());
            if (used + patch.length() > MAX_CHARS) {
                omitted++;
                continue;
            }
            used += patch.length();
            patches.add(patch);
        }
        return ReviewFileGroups.walkthroughPrompt(patches, omitted);
    }
}
