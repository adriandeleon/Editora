package com.editora.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** {@code diff.reviewWalkthrough}: the agent first, AI Actions when it is off, and a status naming what to turn on. */
class ReviewWalkthroughRouteTest {

    @Test
    void theAgentWinsWhenItIsOn() {
        assertEquals(ReviewWalkthrough.Route.AGENT, ReviewWalkthrough.route(true, true));
        assertEquals(ReviewWalkthrough.Route.AGENT, ReviewWalkthrough.route(true, false));
    }

    @Test
    void aiActionsTakeItWhenTheAgentIsOff() {
        assertEquals(ReviewWalkthrough.Route.AI_ACTIONS, ReviewWalkthrough.route(false, true));
    }

    @Test
    void neitherOnMeansNoRoute() {
        assertEquals(ReviewWalkthrough.Route.NONE, ReviewWalkthrough.route(false, false));
    }

    @Test
    void theNoRouteStatusNamesTheSwitchThatIsOff() {
        assertEquals("status.ai.masterDisabled", ReviewWalkthrough.noRouteKey(false, false));
        assertEquals("status.ai.masterDisabled", ReviewWalkthrough.noRouteKey(false, true));
        assertEquals("status.ai.simpleMode", ReviewWalkthrough.noRouteKey(true, true));
        assertEquals("status.review.walkthroughNoAi", ReviewWalkthrough.noRouteKey(true, false));
    }
}
