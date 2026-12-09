package com.editora.ui;

import java.io.File;
import java.util.List;

import com.editora.agent.AcpJson;
import com.editora.config.AgentSessionHistory;
import com.editora.i18n.Messages;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure tests for {@link AgentCoordinator#modelDisplayName}/{@link AgentCoordinator#modeDisplayName} —
 *  the model/mode id → display-name lookup backing the AI Agent header labels — plus the resume-history
 *  display helpers ({@code sessionLabel}/{@code relativeTimeLabel}/{@code homeCollapsed}/
 *  {@code sessionDetail}/{@code displayLabel}). */
class AgentDisplayNameTest {

    @BeforeAll
    static void initMessages() {
        Messages.init("en");
    }

    private static final List<AcpJson.ModelInfo> MODELS = List.of(
            new AcpJson.ModelInfo("opus", "Claude Opus", "Most capable"),
            new AcpJson.ModelInfo("sonnet", "Claude Sonnet", "Balanced"));

    private static final List<AcpJson.ModeInfo> MODES = List.of(
            new AcpJson.ModeInfo("default", "Default", "Standard behavior"),
            new AcpJson.ModeInfo("plan", "Plan Mode", "Planning, no execution"));

    @Test
    void modelFoundReturnsDisplayName() {
        assertEquals("Claude Opus", AgentCoordinator.modelDisplayName(MODELS, "opus"));
    }

    @Test
    void modelNotFoundFallsBackToId() {
        assertEquals("mystery-model", AgentCoordinator.modelDisplayName(MODELS, "mystery-model"));
    }

    @Test
    void modelNullIdReturnsEmpty() {
        assertEquals("", AgentCoordinator.modelDisplayName(MODELS, null));
    }

    @Test
    void modeFoundReturnsDisplayName() {
        assertEquals("Plan Mode", AgentCoordinator.modeDisplayName(MODES, "plan"));
    }

    @Test
    void modeNotFoundFallsBackToId() {
        assertEquals("acceptEdits", AgentCoordinator.modeDisplayName(MODES, "acceptEdits"));
    }

    @Test
    void modeNullIdReturnsEmpty() {
        assertEquals("", AgentCoordinator.modeDisplayName(MODES, null));
    }

    @Test
    void sessionLabelFlattensAndTruncates() {
        assertEquals("hello world", AgentCoordinator.sessionLabel("  hello\n  world  "));
        String label = AgentCoordinator.sessionLabel("x".repeat(200));
        assertEquals(81, label.length()); // 80 chars + ellipsis
        assertTrue(label.endsWith("…"));
        assertEquals("", AgentCoordinator.sessionLabel(null));
    }

    @Test
    void relativeTimeLabelBuckets() {
        long now = 1_000_000L;
        assertEquals("just now", AgentCoordinator.relativeTimeLabel(now, now));
        assertEquals("5 minutes ago", AgentCoordinator.relativeTimeLabel(now - 5 * 60, now));
        assertEquals("2 hours ago", AgentCoordinator.relativeTimeLabel(now - 2 * 3600, now));
        assertEquals("3 days ago", AgentCoordinator.relativeTimeLabel(now - 3 * 86400, now));
    }

    @Test
    void relativeTimesSayOneInTheSingular() {
        // Smoke F2: "1 minutes ago" in the ADE's sidebar and the IDE's Chats list.
        long now = 1_000_000L;
        assertEquals("1 minute ago", AgentCoordinator.relativeTimeLabel(now - 60, now));
        assertEquals("1 hour ago", AgentCoordinator.relativeTimeLabel(now - 3600, now));
        assertEquals("1 day ago", AgentCoordinator.relativeTimeLabel(now - 86400, now));
    }

    @Test
    void everyCatalogHasThePluralFormsOfTheRelativeTimes() throws Exception {
        // Smoke F2: each language's one, two and many minutes; Polish's "few" and "many" by the last digits.
        java.util.Map<String, List<String>> minutes = new java.util.LinkedHashMap<>();
        minutes.put("", List.of("1 minute ago", "2 minutes ago", "5 minutes ago"));
        minutes.put("de", List.of("vor 1 Minute", "vor 2 Minuten", "vor 5 Minuten"));
        minutes.put("es", List.of("hace 1 minuto", "hace 2 minutos", "hace 5 minutos"));
        minutes.put("fr", List.of("il y a 1 minute", "il y a 2 minutes", "il y a 5 minutes"));
        minutes.put("it", List.of("1 minuto fa", "2 minuti fa", "5 minuti fa"));
        minutes.put("nl", List.of("1 minuut geleden", "2 minuten geleden", "5 minuten geleden"));
        minutes.put("pt", List.of("há 1 minuto", "há 2 minutos", "há 5 minutos"));
        minutes.put("pl", List.of("1 minutę temu", "2 minuty temu", "5 minut temu"));
        for (var e : minutes.entrySet()) {
            java.util.Properties catalog = catalog(e.getKey());
            String pattern = catalog.getProperty("agent.time.minutesAgo");
            List<String> got = java.util.stream.LongStream.of(1, 2, 5)
                    .mapToObj(n -> com.editora.i18n.Messages.format(pattern, e.getKey(), java.util.Locale.ROOT, n))
                    .toList();
            assertEquals(e.getValue(), got, "catalog '" + e.getKey() + "'");
            for (String unit : List.of("minutes", "hours", "days", "weeks", "months", "years")) {
                String p = catalog.getProperty("agent.time." + unit + "Ago");
                String one = com.editora.i18n.Messages.format(p, e.getKey(), java.util.Locale.ROOT, 1L);
                String many = com.editora.i18n.Messages.format(p, e.getKey(), java.util.Locale.ROOT, 1234L);
                assertTrue(
                        one.contains("1") && many.contains("1234"),
                        e.getKey() + " " + unit + ": " + one + " / " + many);
            }
        }
        java.util.Properties pl = catalog("pl");
        assertEquals(
                "22 minuty temu",
                com.editora.i18n.Messages.format(
                        pl.getProperty("agent.time.minutesAgo"), "pl", java.util.Locale.ROOT, 22L));
        assertEquals(
                "12 minut temu",
                com.editora.i18n.Messages.format(
                        pl.getProperty("agent.time.minutesAgo"), "pl", java.util.Locale.ROOT, 12L));
    }

    private static java.util.Properties catalog(String lang) throws java.io.IOException {
        String name = "/com/editora/i18n/messages" + (lang.isEmpty() ? "" : "_" + lang) + ".properties";
        java.util.Properties p = new java.util.Properties();
        try (var in = AgentDisplayNameTest.class.getResourceAsStream(name);
                var reader = new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)) {
            p.load(reader);
        }
        return p;
    }

    @Test
    void homeCollapsedAbbreviatesHomePrefix() {
        String home = System.getProperty("user.home");
        assertEquals("~", AgentCoordinator.homeCollapsed(home));
        assertEquals("~" + File.separator + "proj", AgentCoordinator.homeCollapsed(home + File.separator + "proj"));
        assertEquals("/etc/x", AgentCoordinator.homeCollapsed("/etc/x"));
        assertEquals("", AgentCoordinator.homeCollapsed(null));
    }

    @Test
    void sessionDetailCombinesTimeAndPath() {
        long now = 1_000_000L;
        AgentSessionHistory.Entry e = new AgentSessionHistory.Entry("s1", "/etc/x", "Title", now - 3 * 86400, "claude");
        assertEquals("3 days ago · /etc/x", AgentCoordinator.sessionDetail(e, now));
    }

    @Test
    void displayLabelFallsBackForBlank() {
        assertEquals(
                "Title",
                AgentCoordinator.displayLabel(new AgentSessionHistory.Entry("s1", "/p", "Title", 1L, "claude")));
        assertEquals(
                "Untitled session",
                AgentCoordinator.displayLabel(new AgentSessionHistory.Entry("s1", "/p", "", 1L, "claude")));
    }

    @Test
    void agentAvailableFalseForEmptyOrMissingAbsolutePath() {
        assertFalse(AgentCoordinator.agentAvailable(null));
        assertFalse(AgentCoordinator.agentAvailable(List.of()));
        assertFalse(AgentCoordinator.agentAvailable(List.of("/definitely/not/a/real/path/xyz")));
    }
}
