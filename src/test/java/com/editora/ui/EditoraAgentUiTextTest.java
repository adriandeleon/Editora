package com.editora.ui;

import com.editora.agent.AcpJson;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** The pure text the Editora Agent's settings and the panel's usage label show. */
class EditoraAgentUiTextTest {

    @Test
    void usageShowsCostThenTokensOfTheWindow() {
        assertEquals(
                "$0.0031 · 12k / 128k tokens",
                AgentCoordinator.usageText(new AcpJson.Usage(12_345, 128_000, 0.0031, "USD")));
        assertEquals("$1.50 · 950 tokens", AgentCoordinator.usageText(new AcpJson.Usage(950, 0, 1.5, "USD")));
        assertEquals("2.1M tokens", AgentCoordinator.usageText(new AcpJson.Usage(2_100_000, 0, null, "USD")));
    }

    @Test
    void countsAreCompact() {
        assertEquals("999", AgentCoordinator.compactCount(999));
        assertEquals("1.2k", AgentCoordinator.compactCount(1_234));
        assertEquals("45k", AgentCoordinator.compactCount(45_678));
    }

    @Test
    void theCostCapAcceptsDollarsAndCommasAndRefusesNonsense() {
        assertEquals(0.5, SettingsAiPages.parseCostCap(" $0.50 "));
        assertEquals(2.0, SettingsAiPages.parseCostCap("2,0"));
        assertEquals(0.0, SettingsAiPages.parseCostCap(""), "blank is no cap");
        assertNull(SettingsAiPages.parseCostCap("-1"));
        assertNull(SettingsAiPages.parseCostCap("lots"));
    }
}
