package com.editora.config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What {@link Settings} makes of a value a hand-edited or synced file stored: odd entries read as the default. */
class SettingsStoredValuesTest {

    @Test
    void unknownChoicesReadAsTheirDefault() {
        Settings s = new Settings();
        s.setMarkdownUpdateLinksOnRename("sometimes");
        assertEquals("ask", s.getMarkdownUpdateLinksOnRename());
        s.setMarkdownUpdateLinksOnRename(null);
        assertEquals("ask", s.getMarkdownUpdateLinksOnRename());
        s.setMarkdownUpdateLinksOnRename("never");
        assertEquals("never", s.getMarkdownUpdateLinksOnRename());
        s.setMarkdownPreviewTheme("neon");
        assertEquals("", s.getMarkdownPreviewTheme());
        s.setMarkdownPreviewTheme("dark");
        assertEquals("dark", s.getMarkdownPreviewTheme());
        s.setDebugHotCodeReplace(" ");
        assertEquals("auto", s.getDebugHotCodeReplace());
        s.setDebugHotCodeReplace(null);
        assertEquals("auto", s.getDebugHotCodeReplace());
        s.setBashShfmtDialect("fish");
        assertEquals("auto", s.getBashShfmtDialect());
        s.setSpellLanguage(" ");
        assertEquals("en_US", s.getSpellLanguage());
        s.setXmlSymbolLimit(0);
        assertEquals(Settings.XML_SYMBOL_LIMIT_DEFAULT, s.getXmlSymbolLimit());
        s.setXmlSymbolLimit(Integer.MAX_VALUE);
        assertEquals(Settings.XML_SYMBOL_LIMIT_MAX, s.getXmlSymbolLimit());
        s.setPdfCodeFontSize(30);
        assertEquals(Settings.DEFAULT_PDF_CODE_FONT_SIZE, s.getPdfCodeFontSize());
        s.setXmlSchemaDownloads("sometimes");
        assertEquals("trusted", s.getXmlSchemaDownloads());
    }

    /** tsserver's heap: 0 (or less) is Node's default, anything else is kept within 1–64 GB. */
    @Test
    void theTypescriptHeapIsNodesDefaultOrWithinItsRange() {
        Settings s = new Settings();
        assertEquals(0, s.getTypescriptMaxMemory(), "Node's default unless set");
        s.setTypescriptMaxMemory(8192);
        assertEquals(8192, s.getTypescriptMaxMemory());
        s.setTypescriptMaxMemory(-1);
        assertEquals(0, s.getTypescriptMaxMemory());
        s.setTypescriptMaxMemory(300);
        assertEquals(Settings.TYPESCRIPT_MIN_MEMORY, s.getTypescriptMaxMemory());
        s.setTypescriptMaxMemory(1 << 20);
        assertEquals(Settings.TYPESCRIPT_MAX_MEMORY, s.getTypescriptMaxMemory());
    }

    @Test
    void aBlankAuthorFollowsTheOsUser() {
        Settings s = new Settings();
        s.setAuthorName(" ");
        assertEquals(System.getProperty("user.name", ""), s.getAuthorName());
        assertEquals(" ", s.getAuthorNameRaw());
        s.setAuthorName("Ada");
        assertEquals("Ada", s.getAuthorName());
    }

    @Test
    void imageNamesThatCannotBeFileNamesFallBack() {
        String fallback = Settings.DEFAULT_MARKDOWN_IMAGE_NAME;
        assertEquals(fallback, Settings.normalizeImageName(null));
        assertEquals(fallback, Settings.normalizeImageName("  "));
        assertEquals(fallback, Settings.normalizeImageName("x".repeat(81)));
        assertEquals(fallback, Settings.normalizeImageName(".hidden"));
        assertEquals(fallback, Settings.normalizeImageName("trailing."));
        assertEquals(fallback, Settings.normalizeImageName("a/b"));
        assertEquals(fallback, Settings.normalizeImageName("tab\there"));
        assertEquals(fallback, Settings.normalizeImageName("what?"));
        assertEquals("shot-{n}", Settings.normalizeImageName(" shot-{n} "));
    }

    @Test
    void lintRulesTurnOnAndOffInTheListThatGovernsThem() {
        Settings s = new Settings();
        assertTrue(s.isMarkdownLintRuleOn("md001"));
        assertFalse(s.isMarkdownLintRuleOn("MD013"), "off until enabled");
        assertTrue(s.isMarkdownLintRuleOn(null), "no code: an unknown rule is on");
        s.setMarkdownLintRuleOn(" md013 ", true);
        assertTrue(s.isMarkdownLintRuleOn("MD013"));
        assertEquals(List.of("MD013"), s.getMarkdownLintEnabledRules());
        s.setMarkdownLintRuleOn("MD013", false);
        assertFalse(s.isMarkdownLintRuleOn("MD013"));
        s.setMarkdownLintRuleOn("MD001", false);
        assertFalse(s.isMarkdownLintRuleOn("md001"));
        s.setMarkdownLintRuleOn("md001", true);
        assertTrue(s.isMarkdownLintRuleOn("MD001"));
        s.setMarkdownLintEnabledRules(new ArrayList<>(Arrays.asList(null, " md033 ")));
        assertTrue(s.isMarkdownLintRuleOn("MD033"), "a stored null and spaces are tolerated");
        s.setMarkdownLintRuleOn("MD033", false);
        assertEquals(List.of(), s.getMarkdownLintEnabledRules(), "the null goes with it");
        s.setMarkdownLintEnabledRules(null);
        assertEquals(List.of(), s.getMarkdownLintEnabledRules());
    }

    @Test
    void lintSeveritiesStoreOnlyWhatIsNotTheDefault() {
        Settings s = new Settings();
        assertEquals("warning", s.markdownLintSeverity("MD001"));
        assertEquals("warning", s.markdownLintSeverity(null));
        s.setMarkdownLintSeverity("md001", " ERROR ");
        assertEquals(Map.of("MD001", "error"), s.getMarkdownLintSeverities());
        assertEquals("error", s.markdownLintSeverity(" Md001 "));
        s.setMarkdownLintSeverity("MD001", "warning");
        assertEquals(Map.of(), s.getMarkdownLintSeverities(), "the default is no entry");
        s.setMarkdownLintSeverity("MD002", null);
        assertEquals(Map.of(), s.getMarkdownLintSeverities());
        Map<String, String> stored = new HashMap<>();
        stored.put(null, "error");
        stored.put("MD003", null);
        stored.put("MD004", "loud");
        stored.put("md005", "hint");
        s.setMarkdownLintSeverities(stored);
        assertEquals("warning", s.markdownLintSeverity("MD003"));
        assertEquals("warning", s.markdownLintSeverity("MD004"), "an unknown severity reads as a warning");
        assertEquals("hint", s.markdownLintSeverity("MD005"));
        s.setMarkdownLintSeverity("MD006", "hint");
        assertFalse(s.getMarkdownLintSeverities().containsKey(null), "a null key is dropped on the next write");
        s.setMarkdownLintSeverities(null);
        assertEquals(Map.of(), s.getMarkdownLintSeverities());
    }

    @Test
    void containerBindingsAndXmlListsDropBlanks() {
        Settings s = new Settings();
        Map<String, String> bindings = new LinkedHashMap<>();
        bindings.put(" /work ", " box ");
        bindings.put("", "x");
        bindings.put("/a", " ");
        bindings.put(null, "y");
        bindings.put("/b", null);
        s.setContainerBindings(bindings);
        assertEquals(Map.of("/work", "box"), s.getContainerBindings());
        s.setContainerBindings(null);
        assertEquals(Map.of(), s.getContainerBindings());

        s.setXmlCatalogs(Arrays.asList(" cat.xml ", null, " "));
        assertEquals(List.of("cat.xml"), s.getXmlCatalogs());
        Map<String, String> assoc = new LinkedHashMap<>();
        assoc.put(" *.xml ", " s.xsd ");
        assoc.put(" ", "s.xsd");
        assoc.put("*.a", " ");
        assoc.put(null, "s");
        assoc.put("*.b", null);
        s.setXmlFileAssociations(assoc);
        assertEquals(Map.of("*.xml", "s.xsd"), s.getXmlFileAssociations());
        s.setXmlFormatPreserveSpace(Arrays.asList(" pre ", "pre", null, ""));
        assertEquals(List.of("pre"), s.getXmlFormatPreserveSpace());
    }

    @Test
    void recentRecipientsKeepTheNewestTwenty() {
        Settings s = new Settings();
        s.rememberEncryptionRecipients(List.of("a", "b"));
        s.rememberEncryptionRecipients(List.of("c", "a"));
        assertEquals(List.of("c", "a", "b"), s.getEncryptionRecentRecipients());
        List<String> many = new ArrayList<>();
        for (int i = 0; i < 25; i++) {
            many.add("k" + i);
        }
        s.rememberEncryptionRecipients(many);
        assertEquals(20, s.getEncryptionRecentRecipients().size());
        assertEquals("k0", s.getEncryptionRecentRecipients().get(0));
    }

    @Test
    void registryUrlsMustBeHttpsWithAHost() {
        assertTrue(Settings.isAcceptableRegistryUrl(null));
        assertTrue(Settings.isAcceptableRegistryUrl(" "));
        assertTrue(Settings.isAcceptableRegistryUrl(" HTTPS://h.example/index.json "));
        assertFalse(Settings.isAcceptableRegistryUrl("http://h.example/index.json"));
        assertFalse(Settings.isAcceptableRegistryUrl("https:///index.json"));
        assertFalse(Settings.isAcceptableRegistryUrl("https://bad host/"));
    }

    @Test
    void theMavenCatalogFollowsTheDefaultWhenBlank() {
        Settings s = new Settings();
        s.setMavenArchetypeCatalogUrl(" ");
        assertEquals(Settings.DEFAULT_MAVEN_ARCHETYPE_CATALOG, s.getMavenArchetypeCatalogUrl());
        s.setMavenArchetypeCatalogUrl("https://mirror/catalog.xml");
        assertEquals("https://mirror/catalog.xml", s.getMavenArchetypeCatalogUrl());
        s.setMavenArchetypeCatalogUrl(Settings.DEFAULT_MAVEN_ARCHETYPE_CATALOG);
        assertEquals("", s.getMavenArchetypeCatalogUrlRaw());
    }

    @Test
    void onlyKnownOwnersOfAVimCtrlKeyAreKept() {
        Settings s = new Settings();
        Map<String, String> stored = new LinkedHashMap<>();
        stored.put("C-a", "vim");
        stored.put("C-b", "editora");
        stored.put("C-c", "emacs");
        stored.put("C-d", null);
        stored.put(null, "vim");
        s.setVimCtrlKeys(stored);
        assertEquals(Map.of("C-a", "vim", "C-b", "editora"), s.getVimCtrlKeys());
        s.setVimCtrlKeys(null);
        assertEquals(Map.of(), s.getVimCtrlKeys());
    }

    @Test
    void aCollaborationPortOutsideTheRangeIsAnyPort() {
        Settings s = new Settings();
        s.setCollabPort(-1);
        assertEquals(0, s.getCollabPort());
        s.setCollabPort(65_536);
        assertEquals(0, s.getCollabPort());
        s.setCollabPort(65_535);
        assertEquals(65_535, s.getCollabPort());
    }

    @Test
    void alwaysAllowRulesAreKeptOncePerProject() {
        Settings s = new Settings();
        assertFalse(s.agentAlwaysAllows("p", "Bash(ls)"));
        assertTrue(s.addAgentAllowRule("p", "Bash(ls)"));
        assertFalse(s.addAgentAllowRule("p", "Bash(ls)"), "already kept");
        assertTrue(s.addAgentAllowRule("p", "Read"));
        assertTrue(s.agentAlwaysAllows("p", "Bash(ls)"));
        assertFalse(s.removeAgentAllowRule("q", "Read"), "no such project");
        assertFalse(s.removeAgentAllowRule("p", "Write"), "no such rule");
        assertTrue(s.removeAgentAllowRule("p", "Read"));
        assertEquals(Map.of("p", List.of("Bash(ls)")), s.getAgentAllowRules());
        assertTrue(s.removeAgentAllowRule("p", "Bash(ls)"));
        assertEquals(Map.of(), s.getAgentAllowRules(), "a project left with no rule is dropped");
        s.setAgentAllowRules(null);
        assertEquals(Map.of(), s.getAgentAllowRules());
    }

    @Test
    void anAllowedMcpCommandIsRecordedOnce() {
        Settings s = new Settings();
        s.setMcpCommandsNeedApproval(true);
        assertFalse(s.mcpMayRunUnasked("file.save"));
        s.allowMcpCommand("file.save");
        s.allowMcpCommand("file.save");
        assertEquals(List.of("file.save"), s.getMcpAllowedCommands());
        assertTrue(s.mcpMayRunUnasked("file.save"));
        s.setMcpCommandsNeedApproval(false);
        assertTrue(s.mcpMayRunUnasked("anything"));
        s.setMcpAllowedCommands(null);
        assertEquals(List.of(), s.getMcpAllowedCommands());
    }

    /** The one agent key field older versions kept, with no vault open: it goes to its provider when first read. */
    @Test
    void theAgentKeyOfAnOlderFileMovesToTheProviderItWasEnteredFor() {
        Settings s = new Settings();
        s.setRawApiKey(KeySlot.AGENT, "sk-or-v1-abc");
        assertEquals("", s.getAgentApiKey("deepseek"), "never another provider's");
        assertEquals("sk-or-v1-abc", s.getAgentApiKey("openrouter"));
        assertEquals("", s.rawApiKey(KeySlot.AGENT), "moved, not copied");

        Settings lm = new Settings();
        lm.setAgentProvider("lmstudio");
        lm.setRawApiKey(KeySlot.AGENT, "shapeless");
        lm.setAgentApiKey("custom", "c");
        assertEquals("shapeless", lm.getAgentApiKey("lmstudio"), "a key with no shape: the provider selected");
        assertEquals("c", lm.getAgentApiKey("custom"));
    }

    @Test
    void theAgentKeyOfAnOlderFileNeverOverwritesOneSetSince() {
        Settings s = new Settings();
        s.setRawApiKey(KeySlot.AGENT_DEEPSEEK, "mine");
        s.setRawApiKey(KeySlot.AGENT, "sk-0123456789abcdef0123456789abcdef");
        assertEquals("mine", s.getAgentApiKey("deepseek"));
        assertEquals("", s.rawApiKey(KeySlot.AGENT), "the old key is dropped");
        s.setAgentApiKey("deepseek", " ");
        assertEquals("", s.getAgentApiKey("deepseek"), "a blank key takes the session's away");
        s.setAgentProvider("custom");
        s.setAgentApiKey("k");
        assertEquals("k", s.getAgentApiKey());
        assertEquals("", s.getAgentApiKey("deepseek"));
        assertEquals(ApiKeyVault.Storage.SESSION_ONLY, s.apiKeyStorage());
        assertEquals("", s.apiKeyStoreName(), "no vault, no keychain name");
    }

    @Test
    void aMissingAgentProviderOrCostCapReadsAsTheDefault() {
        Settings s = new Settings();
        s.setAgentProvider(null);
        assertEquals("deepseek", s.getAgentProvider());
        s.setAgentProvider(" ");
        assertEquals("deepseek", s.getAgentProvider());
        s.setAgentCostCapUsd(Double.NaN);
        assertEquals(0.50, s.getAgentCostCapUsd());
        s.setAgentCostCapUsd(Double.POSITIVE_INFINITY);
        assertEquals(0.50, s.getAgentCostCapUsd());
        s.setAgentCostCapUsd(-1);
        assertEquals(0.50, s.getAgentCostCapUsd());
        s.setAgentCostCapUsd(0);
        assertEquals(0.0, s.getAgentCostCapUsd(), "0 is no cap");
    }

    @Test
    void lintRuleListsWithBlankOrOddEntries() {
        Settings s = new Settings();
        s.setMarkdownLintDisabledRules(new ArrayList<>(Arrays.asList(null, " md001 ")));
        assertFalse(s.isMarkdownLintRuleOn("MD001"), "listed in another case, with blanks");
        assertTrue(s.isMarkdownLintRuleOn("MD002"));
        assertTrue(s.isMarkdownLintRuleOn(null), "no code is no rule switched off");
        s.setMarkdownLintRuleOn("md001", true);
        assertEquals(List.of(), s.getMarkdownLintDisabledRules(), "the null entry goes too");
        s.setMarkdownLintEnabledRules(new ArrayList<>(Arrays.asList((String) null)));
        assertFalse(s.isMarkdownLintRuleOn("MD013"));
        s.setMarkdownLintRuleOn("MD013", true);
        assertTrue(s.isMarkdownLintRuleOn("md013"));
        assertEquals("warning", s.markdownLintSeverity(null));
        s.setMarkdownLintSeverities(null);
        assertEquals("warning", s.markdownLintSeverity("MD001"));
        Map<String, String> severities = new HashMap<>();
        severities.put("MD001", "fatal");
        severities.put(null, "error");
        severities.put("MD002", null);
        s.setMarkdownLintSeverities(severities);
        assertEquals("warning", s.markdownLintSeverity("md001"), "an unknown severity");
        assertEquals("warning", s.markdownLintSeverity("MD002"));
    }

    @Test
    void anInitializrUrlNeedsAHostAndNoQueryOrFragment() {
        assertFalse(Settings.isAcceptableInitializrUrl("https://start.example/?a=1"));
        assertFalse(Settings.isAcceptableInitializrUrl("https://start.example/#top"));
        assertFalse(Settings.isAcceptableInitializrUrl("file:///tmp/x"));
        assertFalse(Settings.isAcceptableInitializrUrl("http://start.example"), "plain http only to this computer");
        assertTrue(Settings.isAcceptableInitializrUrl("http://127.0.0.1:8080"));
        assertTrue(Settings.isAcceptableInitializrUrl("https://start.example"));
    }

    @Test
    void aBlankAuthorFollowsTheSystemUser() {
        Settings s = new Settings();
        s.setAuthorName("  ");
        assertEquals(System.getProperty("user.name", ""), s.getAuthorName());
        assertEquals("  ", s.getAuthorNameRaw());
        s.setAuthorName(null);
        assertEquals(System.getProperty("user.name", ""), s.getAuthorName());
        s.setAuthorName("Ada");
        assertEquals("Ada", s.getAuthorName());
    }
}
