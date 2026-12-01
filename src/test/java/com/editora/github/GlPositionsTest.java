package com.editora.github;

import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Where a drafted line comment lands on a GitLab diff: both line numbers, and a range's line codes. */
class GlPositionsTest {

    private static final String HUNKS =
            "@@ -10,4 +10,5 @@ class A\n line10\n-old11\n+new11\n+new12\n line12\n line13\n";
    private static final GlabJson.DiffRefs REFS = new GlabJson.DiffRefs("base", "start", "head");

    @Test
    void walksTheHunksForBothNumbers() {
        List<GlPositions.DiffLine> lines = GlPositions.lines(HUNKS);
        assertEquals(
                List.of(
                        new GlPositions.DiffLine(10, 10),
                        new GlPositions.DiffLine(11, 0),
                        new GlPositions.DiffLine(0, 11),
                        new GlPositions.DiffLine(0, 12),
                        new GlPositions.DiffLine(12, 13),
                        new GlPositions.DiffLine(13, 14)),
                lines);
        assertEquals(new GlPositions.DiffLine(12, 13), GlPositions.find(lines, false, 13), "unchanged: both numbers");
        assertEquals(new GlPositions.DiffLine(0, 11), GlPositions.find(lines, false, 11), "added: the new one only");
        assertEquals(new GlPositions.DiffLine(11, 0), GlPositions.find(lines, true, 11), "removed: the old one only");
    }

    @Test
    void aCommentOnAnUnchangedLineNamesBothSides() throws Exception {
        PrLineDraft draft = new PrLineDraft("d", "src/A.java", false, 13, 13, "Why?");
        JsonNode json =
                new ObjectMapper().readTree(GlPositions.discussion(draft, REFS, "src/A.java", "src/A.java", HUNKS));
        assertEquals("Why?", json.path("body").asText());
        JsonNode pos = json.path("position");
        assertEquals("text", pos.path("position_type").asText());
        assertEquals("head", pos.path("head_sha").asText());
        assertEquals(12, pos.path("old_line").asInt());
        assertEquals(13, pos.path("new_line").asInt());
        assertFalse(pos.has("line_range"));
    }

    @Test
    void aRangeCarriesItsLineCodes() throws Exception {
        PrLineDraft draft = new PrLineDraft("d", "src/A.java", false, 11, 13, "These");
        JsonNode pos = new ObjectMapper()
                .readTree(GlPositions.discussion(draft, REFS, "src/A.java", "src/A.java", HUNKS))
                .path("position");
        JsonNode start = pos.path("line_range").path("start");
        JsonNode end = pos.path("line_range").path("end");
        // sha1("src/A.java")
        String sha = GlPositions.lineCode("src/A.java", new GlPositions.DiffLine(0, 0))
                .replace("_0_0", "");
        assertEquals(40, sha.length());
        assertEquals(sha + "_0_11", start.path("line_code").asText());
        assertEquals("new", start.path("type").asText());
        assertEquals(sha + "_12_13", end.path("line_code").asText());
        assertTrue(end.path("type").isNull(), "an unchanged line has no type");
    }

    @Test
    void aCommentOnTheBaseSideIsOnTheOldFile() throws Exception {
        PrLineDraft draft = new PrLineDraft("d", "old/A.java", true, 11, 11, "Removed?");
        JsonNode pos = new ObjectMapper()
                .readTree(GlPositions.discussion(draft, REFS, "old/A.java", "new/A.java", HUNKS))
                .path("position");
        assertEquals("old/A.java", pos.path("old_path").asText());
        assertEquals("new/A.java", pos.path("new_path").asText());
        assertEquals(11, pos.path("old_line").asInt());
        assertFalse(pos.has("new_line"));
    }
}
