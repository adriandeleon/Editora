package com.editora.sync;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import com.editora.config.Settings;
import com.editora.macro.Macro;
import com.editora.macro.MacroStep;
import com.editora.macro.MacroStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MacrosFileTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static Macro macro(String id, String name, String typed) {
        return new Macro(id, name, List.of(MacroStep.text(typed)));
    }

    private static String file(Macro... macros) throws IOException {
        MacroStore store = new MacroStore();
        store.macros = new ArrayList<>(List.of(macros));
        for (Macro m : macros) {
            if (m.name().isEmpty()) {
                store.lastId = m.id();
            }
        }
        return MAPPER.writeValueAsString(store);
    }

    private static MacroStore store(String text) throws IOException {
        return MAPPER.readValue(text, MacroStore.class);
    }

    private static SyncMerge.FileResult merge(String base, String mine, String theirs) {
        return SyncMerge.merge(SyncCategory.MACROS, MacrosFile.PATH, base, mine, theirs);
    }

    @Test
    void theRepositoryFormHasNoLastRecording() throws IOException {
        String text =
                SyncMerge.normalize(SyncCategory.MACROS, file(macro("a", "A", "x"), macro("unnamed-macro", "", "pw")));
        assertNotNull(text);
        assertFalse(text.contains("pw") || text.contains("lastId") || text.contains("unnamed"), text);
        assertNull(SyncMerge.normalize(SyncCategory.MACROS, file(macro("unnamed-macro", "", "pw"))));
    }

    @Test
    void macrosMergeOneByOneAndThisComputersVersionWins() throws IOException {
        SyncMerge.FileResult r = merge(
                file(macro("a", "A", "1"), macro("b", "B", "1")),
                file(macro("a", "A", "mine"), macro("b", "B", "1"), macro("c", "C", "1")),
                file(macro("a", "A", "theirs"), macro("d", "D", "1")));
        assertEquals(List.of("A"), r.conflicts());
        assertEquals(List.of("B", "D"), r.received());
        assertEquals(List.of("A", "C"), r.sent());
        assertEquals(
                List.of("A", "C", "D"),
                store(r.text()).macros.stream().map(Macro::name).toList());
        assertTrue(r.text().contains("mine"));
    }

    @Test
    void differentMacrosWithOneIdAreBothKeptOnAFirstSync() throws IOException {
        SyncMerge.FileResult r =
                merge(null, file(macro("unnamed-macro", "Mine", "1")), file(macro("unnamed-macro", "Theirs", "2")));
        assertTrue(r.conflicts().isEmpty());
        MacroStore both = store(r.text());
        assertEquals("Mine", both.findById("unnamed-macro").name());
        assertEquals("Theirs", both.findById("unnamed-macro-2").name());
        // Once synced, the same id is the same macro: a rename is a change, not a second macro.
        SyncMerge.FileResult renamed = merge(r.text(), r.text(), r.text().replace("\"Mine\"", "\"Renamed\""));
        assertEquals(2, store(renamed.text()).macros.size());
    }

    @Test
    void writingHereKeepsTheLastRecordingUnderAFreeId() throws IOException {
        String current = file(macro("unnamed-macro", "", "pw"));
        String local = MacrosFile.local(file(macro("unnamed-macro", "Theirs", "2")), current);
        MacroStore written = store(local);
        assertEquals(2, written.macros.size());
        assertEquals("unnamed-macro-2", written.lastId);
        assertEquals("pw", written.placeholder().steps().get(0).value());
        assertEquals(1, store(MacrosFile.local(null, current)).macros.size(), "the others were removed, not this");
        assertNull(MacrosFile.local(null, null));
        String synced = file(macro("a", "A", "1"));
        assertEquals(synced, MacrosFile.local(synced, "not json"));
    }

    @Test
    void aNewerOrBrokenFileIsLeftAloneAndAnOldOneIsRead() throws IOException {
        String mine = file(macro("a", "A", "1"));
        assertEquals(
                SyncMerge.Skip.REMOTE_NEWER,
                merge(null, mine, "{\"schemaVersion\":99,\"macros\":[]}").skip());
        assertEquals(
                SyncMerge.Skip.REMOTE_UNREADABLE,
                merge(null, mine, "{\"macros\":3}").skip());
        assertEquals(SyncMerge.Skip.LOCAL_UNREADABLE, merge(null, "[", mine).skip());
        String v1 = "{\"schemaVersion\":1,\"macros\":[{\"name\":\"Old one\",\"steps\":[]}]}";
        assertEquals(
                List.of("Old one"),
                store(merge(null, v1, null).text()).macros.stream()
                        .map(Macro::name)
                        .toList());
    }

    @Test
    void aComputerThatAlreadySyncsDoesNotStartSendingMacros() throws IOException {
        Settings upgraded = MAPPER.readValue("{\"schemaVersion\":223,\"syncEnabled\":true}", Settings.class);
        assertFalse(upgraded.isSyncMacros());
    }
}
