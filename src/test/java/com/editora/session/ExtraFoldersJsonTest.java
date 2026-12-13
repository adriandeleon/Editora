package com.editora.session;

import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A chat's optional {@code extraFolders} in the session index (G16): written only when there are any, read back as
 * written, kept by every change of the record, and anything but an absolute folder dropped as it is read.
 */
class ExtraFoldersJsonTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static String abs(String name) {
        return java.nio.file.Path.of(System.getProperty("java.io.tmpdir"), name)
                .toAbsolutePath()
                .toString();
    }

    @Test
    void extraFoldersRoundTripAndSurviveOtherChanges() throws Exception {
        List<String> folders = List.of(abs("shared-lib"), abs("docs"));
        SessionRecord r = SessionRecord.create("claude-cli", abs("app"), "Wire the lib", 1L)
                .withExtraFolders(folders)
                .withTitle("Renamed")
                .withPinned(true)
                .withAutofix(null);
        assertEquals(folders, r.extraFolders(), "every with… keeps them");
        JsonNode json = MAPPER.readTree(MAPPER.writeValueAsString(SessionCatalogJson.writeRecord(r)));
        assertEquals(2, json.path("extraFolders").size());
        SessionRecord back = SessionCatalogJson.readRecord(json);
        assertNotNull(back);
        assertEquals(r, back);
    }

    @Test
    void noneIsLeftOutAndOnlyAbsoluteFoldersAreRead() throws Exception {
        SessionRecord plain = SessionRecord.create("claude-cli", abs("app"), "t", 1L);
        assertTrue(plain.extraFolders().isEmpty());
        assertFalse(SessionCatalogJson.writeRecord(plain).has("extraFolders"), "an older reader sees what it knew");

        String json = "{\"id\":\"c1\",\"agentId\":\"claude-cli\",\"projectFolder\":\"/p\",\"title\":\"t\","
                + "\"extraFolders\":[" + MAPPER.writeValueAsString(abs("lib")) + ",\"relative\",7,\"\","
                + MAPPER.writeValueAsString(abs("lib")) + "]}";
        SessionRecord read = SessionCatalogJson.readRecord(MAPPER.readTree(json));
        assertNotNull(read);
        assertEquals(List.of(abs("lib")), read.extraFolders(), "absolute folders, once each");
    }
}
