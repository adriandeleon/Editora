package com.editora.lsp;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Reading the Spring Boot server's structure answer, as it gave it for {@code samples/spring-boot}. */
class SpringBootStructureTest {

    private static JsonElement fixture() throws Exception {
        try (InputStream in = SpringBootStructureTest.class.getResourceAsStream("spring-boot-structure.json")) {
            return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    private static void rows(List<SpringBootStructure.Node> nodes, String indent, List<String> out) {
        for (var n : nodes) {
            out.add(indent + n.text());
            rows(n.children(), indent + "  ", out);
        }
    }

    @Test
    void theSamplesStructureIsReadIntoATree() throws Exception {
        List<SpringBootStructure.Node> tree = SpringBootStructure.parse(fixture());
        List<String> rows = new ArrayList<>();
        rows(tree, "", rows);
        assertEquals(
                List.of(
                        "greeting",
                        "  com.example.greeting",
                        "    Request Mappings (Spring Web)",
                        "      @/greeting -- GET",
                        "    Configuration classes (Spring)",
                        "      c.e.g.GreetingApplication",
                        "    Controllers (Spring Web)",
                        "      c.e.g.GreetingController",
                        "        @/greeting -- GET",
                        "    Services (Spring)",
                        "      c.e.g.GreetingService"),
                rows);
        var mapping = tree.get(0).children().get(0).children().get(0).children().get(0);
        assertTrue(mapping.isMapping());
        assertEquals(
                Path.of("/work/greeting/src/main/java/com/example/greeting/GreetingApplication.java"), mapping.file());
        assertTrue(mapping.line() > 0, "its 0-based line");
        var group = tree.get(0).children().get(0).children().get(0);
        assertNull(group.file(), "a group's reference is no place to open (a jar's stereotype definition)");
        assertFalse(group.isMapping());
    }

    @Test
    void anythingElseIsAnEmptyTree() {
        assertEquals(List.of(), SpringBootStructure.parse(null));
        assertEquals(List.of(), SpringBootStructure.parse(JsonParser.parseString("{}")));
        assertEquals(List.of(), SpringBootStructure.parse(JsonParser.parseString("[{\"attributes\":{}}, 3]")));
        // an answer that arrived as plain Java objects rather than Gson's tree is read the same way
        assertEquals(
                "x",
                SpringBootStructure.parse(List.of(java.util.Map.of("attributes", java.util.Map.of("text", "x"))))
                        .get(0)
                        .text());
    }

    @Test
    void aMappingLabelBecomesAnHttpClientRequest() {
        var get = SpringBootStructure.Mapping.parse("@/orders/{id} -- GET");
        assertEquals(new SpringBootStructure.Mapping("/orders/{id}", List.of("GET")), get);
        assertEquals("GET http://localhost:8081/orders/{id}", get.httpRequest("http://localhost:8081/"));

        var post = SpringBootStructure.Mapping.parse("@/orders -- POST,PUT");
        assertEquals(List.of("POST", "PUT"), post.methods());
        assertEquals(
                "POST http://localhost:8080/orders\nContent-Type: application/json\n\n{\n}",
                post.httpRequest("http://localhost:8080"));

        assertEquals(
                "GET http://localhost:8080/health",
                SpringBootStructure.Mapping.parse("@/health").httpRequest("http://localhost:8080"));
        assertNull(SpringBootStructure.Mapping.parse("c.e.g.GreetingController"));
        assertNull(SpringBootStructure.Mapping.parse("@+ 'shop' Shop"), "a bean, not a mapping");
        assertNull(SpringBootStructure.Mapping.parse(null));
    }

    @Test
    void theCommandAsksForAFreshIndex() {
        assertEquals("sts/spring-boot/structure", SpringBootStructure.COMMAND);
        assertEquals(
                "{\"updateMetadata\":true}",
                SpringBootStructure.arguments().get(0).toString());
    }
}
