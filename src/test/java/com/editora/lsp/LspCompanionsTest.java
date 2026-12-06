package com.editora.lsp;

import java.nio.file.Path;
import java.util.List;

import com.editora.text.LspDiagnostic;
import org.eclipse.lsp4j.CompletionItem;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The bookkeeping of documents' companion servers ({@link LspCompanions}), with sessions that are never started. */
class LspCompanionsTest {

    private static LanguageServerSession session(String serverId) {
        return new LanguageServerSession(
                new LspServerRegistry.ServerSpec(serverId, List.of("true"), List.of()),
                Path.of("/work"),
                d -> {},
                (t, m) -> {},
                null);
    }

    private static LspDiagnostic problem(String message) {
        return new LspDiagnostic(0, 0, 0, 1, LspDiagnostic.Severity.ERROR, message, null, "", null, false, false);
    }

    @Test
    void aDocumentsCompanionIsRecordedServedUnderItsFolderAndDroppedWithItsSession() {
        var companions = new LspCompanions();
        var spring = session(SpringBootServer.SERVER_ID);
        var other = session("yaml");
        companions.put("file:///work/A.java", spring, "spring-boot|/work");
        companions.put("file:///work/B.java", spring, "spring-boot|/work/api");

        assertSame(spring, companions.of("file:///work/A.java"));
        assertTrue(companions.is("file:///work/A.java", spring));
        assertFalse(companions.is("file:///work/A.java", other));
        assertTrue(companions.serves(spring));
        assertFalse(companions.serves(other));
        assertTrue(companions.servesUnder(spring, "spring-boot|/work/api", "spring-boot|/work"));
        assertFalse(companions.servesUnder(spring, "spring-boot|/elsewhere", "spring-boot|/work"));
        assertFalse(companions.servesUnder(other, "spring-boot|/work", "spring-boot|/work"));
        assertEquals("spring-boot|/work/api", companions.folderKey("file:///work/B.java"));
        assertEquals(2, companions.documentsOf(spring).size());
        assertEquals(List.of(), companions.documentsOf(other));

        companions.drop(other); // not anyone's companion: nothing changes
        assertEquals(2, companions.documentsOf(spring).size());
        companions.drop(spring);
        assertNull(companions.of("file:///work/A.java"));
        assertNull(companions.folderKey("file:///work/B.java"));
        assertFalse(companions.serves(spring));
    }

    @Test
    void diagnosticsAreEachServersLatestThePrimarysFirst() {
        var companions = new LspCompanions();
        String uri = "file:///work/A.java";
        List<LspDiagnostic> java = List.of(problem("java"));
        assertSame(java, companions.merge(uri, false, java), "no companion: unchanged");
        assertNull(companions.primaryDiagnostics(uri));

        companions.put(uri, session(SpringBootServer.SERVER_ID), "k");
        assertEquals(List.of(), companions.primaryDiagnostics(uri));
        assertEquals(java, companions.merge(uri, false, java));
        assertEquals(
                List.of(problem("java"), problem("spring")), companions.merge(uri, true, List.of(problem("spring"))));
        assertEquals(
                List.of(problem("spring")), companions.merge(uri, false, List.of()), "the primary cleared its own");
        assertEquals(List.of(), companions.primaryDiagnostics(uri));
        assertEquals(List.of(), companions.merge(uri, true, List.of()));

        companions.remove(uri);
        assertNull(companions.primaryDiagnostics(uri));
    }

    @Test
    void aCompanionsCompletionItemIsKnownByIdentityForItsLatestCompletionOnly() {
        var companions = new LspCompanions();
        String uri = "file:///work/A.java";
        var item = new CompletionItem("server.port");
        assertFalse(companions.ownsItem(uri, item), "no completion yet");
        companions.rememberItems(uri, List.of(item));
        assertTrue(companions.ownsItem(uri, item));
        assertFalse(companions.ownsItem(uri, new CompletionItem("server.port")), "an equal item from the primary");
        companions.rememberItems(uri, List.of());
        assertFalse(companions.ownsItem(uri, item), "only the latest completion's");
        companions.clear();
        assertFalse(companions.ownsItem(uri, item));
    }

    @Test
    void hoversJoinUnderARuleAndABlankOneIsLeftOut() {
        assertEquals("a\n\n---\n\nb", LspCompanions.hover("a", "b"));
        assertEquals("a", LspCompanions.hover("a", ""));
        assertEquals("a", LspCompanions.hover("a", null));
        assertEquals("b", LspCompanions.hover(" ", "b"));
        assertEquals("b", LspCompanions.hover(null, "b"));
        assertEquals("", LspCompanions.hover(null, "  "));
        assertEquals("", LspCompanions.hover(null, null));
    }
}
