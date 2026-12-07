package com.editora.lsp;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import com.editora.text.LspTextEdit;
import com.google.gson.JsonParser;
import org.eclipse.lsp4j.WorkspaceEdit;
import org.eclipse.lsp4j.jsonrpc.json.MessageJsonHandler;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The Spring Boot server's upgrade offer and edit, as the real server (2.4.0) sent them for a project on Spring Boot
 * 3.5.3: the offer read from its inlay hints on the pom, and its edit applied to the pom's text for the review.
 */
class SpringBootUpgradeTest {

    static final String POM = """
            <?xml version="1.0" encoding="UTF-8"?>
            <project xmlns="http://maven.apache.org/POM/4.0.0">
              <modelVersion>4.0.0</modelVersion>

              <parent>
                <groupId>org.springframework.boot</groupId>
                <artifactId>spring-boot-starter-parent</artifactId>
                <version>3.5.3</version>
                <relativePath/>
              </parent>
            </project>
            """;

    static String fixture(String name) throws Exception {
        try (InputStream in = SpringBootUpgradeTest.class.getResourceAsStream(name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void theOfferIsReadFromTheServersInlayHintOnThePom() throws Exception {
        SpringBootUpgrade.Offer offer =
                SpringBootUpgrade.parse(JsonParser.parseString(fixture("spring-boot-upgrade-hints.json")));
        assertNotNull(offer);
        assertEquals(new SpringBootUpgrade.Offer("file:/work/greeting/", "3.5.16", 9), offer);
        assertEquals(List.of("file:/work/greeting/", "3.5.16", false), offer.arguments(), "no preview of its own");
        assertEquals("https://github.com/spring-projects/spring-boot/releases/tag/v3.5.16", offer.releaseNotes());

        // Other hints, another command, a broken answer: no offer.
        assertNull(SpringBootUpgrade.parse(JsonParser.parseString("[]")));
        assertNull(SpringBootUpgrade.parse(null));
        assertNull(SpringBootUpgrade.parse(
                JsonParser.parseString("[{\"position\":{\"line\":3,\"character\":0},\"label\":\"String name\"},"
                        + "{\"position\":{\"line\":4,\"character\":0},\"label\":[{\"value\":\"Add Starters\","
                        + "\"command\":{\"command\":\"spring.initializr.addStarters\",\"arguments\":[]}}]},"
                        + "{\"position\":{\"line\":5,\"character\":0},\"label\":[{\"value\":\"x\",\"command\":"
                        + "{\"command\":\"sts/upgrade/spring-boot-patch\",\"arguments\":[\"file:/p/\"]}}]}]")));
    }

    @Test
    void theInlayHintsAreAskedForTheWholePom() {
        Map<String, Object> params = SpringBootUpgrade.inlayHintParams("file:///work/greeting/pom.xml");
        assertEquals(Map.of("uri", "file:///work/greeting/pom.xml"), params.get("textDocument"));
        assertEquals(
                Map.of("start", Map.of("line", 0, "character", 0), "end", Map.of("line", 100_000, "character", 0)),
                params.get("range"));
    }

    @Test
    void theServersEditIsAppliedToThePomForTheReview() throws Exception {
        WorkspaceEdit edit = new MessageJsonHandler(Map.of())
                .getGson()
                .fromJson(fixture("spring-boot-upgrade-edit.json"), WorkspaceEdit.class);
        WorkspaceEditMapper.Mapped mapped = WorkspaceEditMapper.map(edit);
        assertNotNull(mapped);
        assertEquals(1, mapped.edits().size());
        // two more blank lines: the version on line 9, as in the project the server rewrote
        String pom = POM.replace("</modelVersion>\n\n", "</modelVersion>\n\n\n\n");
        assertEquals("3.5.3", SpringBootUpgrade.writtenVersion(pom, 9), "the line the offer is made on");
        assertEquals(
                pom.replace("<version>3.5.3</version>", "<version>3.5.16</version>"),
                SpringBootUpgrade.apply(pom, mapped.edits().get(0).edits()));
        assertNull(SpringBootUpgrade.writtenVersion(pom, 8));
        assertNull(SpringBootUpgrade.writtenVersion(pom, 99));
    }

    @Test
    void severalEditsApplyFromTheLastSoEarlierPositionsHold() {
        String text = "alpha\nbeta\ngamma";
        List<LspTextEdit> edits = List.of(
                new LspTextEdit(0, 0, 0, 5, "ALPHA!"),
                new LspTextEdit(2, 1, 2, 3, "AMM"),
                new LspTextEdit(1, 4, 2, 0, " "), // joins two lines
                new LspTextEdit(9, 0, 9, 0, "\nend")); // past the end: appended
        assertEquals("ALPHA!\nbeta gAMMma\nend", SpringBootUpgrade.apply(text, edits));
    }
}
