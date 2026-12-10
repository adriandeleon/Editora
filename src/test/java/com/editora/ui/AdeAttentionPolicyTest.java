package com.editora.ui;

import java.util.ArrayList;
import java.util.List;

import com.editora.config.Settings;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The pure parts of the ADE's attention follow-ups (docs/ade-sessions.md, "Attention"): when a notice is posted, the
 * settings behind it, and the keep-awake hook's hold and release. No OS notification and no OS call is made.
 */
class AdeAttentionPolicyTest {

    @Test
    void eachModePostsWhenItSays() {
        assertFalse(AgentAttention.posts(AgentAttention.Mode.OFF, false));
        assertFalse(AgentAttention.posts(AgentAttention.Mode.OFF, true));
        assertTrue(AgentAttention.posts(AgentAttention.Mode.NOT_VIEWING, false));
        assertFalse(AgentAttention.posts(AgentAttention.Mode.NOT_VIEWING, true), "you are looking at it");
        assertTrue(AgentAttention.posts(AgentAttention.Mode.ALWAYS, false));
        assertTrue(AgentAttention.posts(AgentAttention.Mode.ALWAYS, true));
    }

    @Test
    void theSettingsNameTheModesAndAnythingElseIsTheDefault() {
        assertEquals(AgentAttention.Mode.OFF, AgentAttention.Mode.of(Settings.ADE_NOTIFY_OFF));
        assertEquals(AgentAttention.Mode.NOT_VIEWING, AgentAttention.Mode.of(Settings.ADE_NOTIFY_NOT_VIEWING));
        assertEquals(AgentAttention.Mode.ALWAYS, AgentAttention.Mode.of(Settings.ADE_NOTIFY_ALWAYS));
        assertEquals(AgentAttention.Mode.NOT_VIEWING, AgentAttention.Mode.of(null));

        Settings s = new Settings();
        assertEquals(Settings.ADE_NOTIFY_NOT_VIEWING, s.getAdeNotifyNeedsYou());
        assertEquals(Settings.ADE_NOTIFY_NOT_VIEWING, s.getAdeNotifyDone());
        assertEquals(Settings.ADE_NOTIFY_NOT_VIEWING, s.getAdeNotifyFailed());
        assertTrue(s.isAdeAutoAdvance());
        assertEquals(Settings.ADE_SORT_PROJECT, s.getAdeSidebarSort(), "grouped by project unless asked");
        s.setAdeNotifyDone("loudly");
        assertEquals(Settings.ADE_NOTIFY_NOT_VIEWING, s.getAdeNotifyDone(), "a hand edit's typo");
        s.setAdeNotifyFailed(Settings.ADE_NOTIFY_ALWAYS);
        assertEquals(Settings.ADE_NOTIFY_ALWAYS, s.getAdeNotifyFailed());
        // Decision 3 of docs/ade-projects.md: By status went; a "status" kept from before reads as the project tree.
        s.setAdeSidebarSort("status");
        assertEquals(Settings.ADE_SORT_PROJECT, s.getAdeSidebarSort());
        s.setAdeSidebarSort("mood");
        assertEquals(Settings.ADE_SORT_PROJECT, s.getAdeSidebarSort());
    }

    @Test
    void theIdeWindowsNoticesAreUnchanged() {
        assertNull(AgentAttention.notice(null, AgentActivity.State.NEEDS_YOU, true), "focused: you see it");
        assertEquals(
                AgentAttention.Notice.NEEDS_YOU, AgentAttention.notice(null, AgentActivity.State.NEEDS_YOU, false));
        assertEquals(AgentAttention.Notice.DONE, AgentAttention.notice(AgentActivity.State.WORKING, null, false));
    }

    @Test
    void theMachineIsHeldAwakeFromTheFirstTurnToTheLast() {
        List<Boolean> calls = new ArrayList<>();
        KeepAwake.Inhibitor real = KeepAwake.inhibitor;
        KeepAwake.inhibitor = calls::add;
        Object a = new Object();
        Object b = new Object();
        try {
            KeepAwake.set(a, true);
            KeepAwake.set(b, true);
            KeepAwake.set(a, true); // said twice: no second hold
            assertTrue(KeepAwake.held());
            KeepAwake.set(a, false);
            assertTrue(KeepAwake.held(), "one still works");
            KeepAwake.set(b, false);
            KeepAwake.set(b, false);
            assertFalse(KeepAwake.held());
            assertEquals(List.of(true, false), calls, "one hold, one release");
        } finally {
            KeepAwake.set(a, false);
            KeepAwake.set(b, false);
            KeepAwake.inhibitor = real;
        }
    }
}
