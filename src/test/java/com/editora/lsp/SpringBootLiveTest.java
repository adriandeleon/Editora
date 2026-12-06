package com.editora.lsp;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Reading a running app's live data, as the Spring Boot server gave it for {@code samples/spring-boot}. */
class SpringBootLiveTest {

    private static JsonObject fixture() throws Exception {
        try (InputStream in = SpringBootLiveTest.class.getResourceAsStream("spring-boot-live.json")) {
            return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8))
                    .getAsJsonObject();
        }
    }

    @Test
    void theAppsOwnMappingsComeFirstTheActuatorsLast() throws Exception {
        List<SpringBootLive.Mapping> mappings =
                SpringBootLive.mappings(fixture().get("mappings"));
        SpringBootLive.Mapping greeting = mappings.get(0);
        assertEquals(List.of("GET"), greeting.methods());
        assertEquals(List.of("/greeting"), greeting.paths());
        assertEquals("GreetingController#greeting(String)", greeting.handler());
        assertEquals("GET /greeting  →  GreetingController#greeting(String)", greeting.label());
        assertTrue(mappings.get(mappings.size() - 1).paths().get(0).startsWith("/actuator"), mappings.toString());
        assertTrue(mappings.stream().anyMatch(m -> m.handler().equals("Actuator root web endpoint")));
    }

    @Test
    void beansTheAppsOwnFirstThenTheQualifiedOnes() throws Exception {
        List<String> beans = SpringBootLive.beans(fixture().get("beans"));
        assertFalse(beans.isEmpty());
        int firstQualified = beans.indexOf(
                beans.stream().filter(b -> b.contains(".")).findFirst().orElseThrow());
        assertTrue(beans.subList(0, firstQualified).stream().noneMatch(b -> b.contains(".")));
        assertTrue(beans.subList(firstQualified, beans.size()).stream().allMatch(b -> b.contains(".")));
    }

    @Test
    void theEnvironmentIsReadSourceBySourceValuesAsTheAppShowsThem() throws Exception {
        List<SpringBootLive.Property> properties =
                SpringBootLive.properties(fixture().get("properties"));
        assertEquals(new SpringBootLive.Property("server.ports", "local.server.port", "******"), properties.get(0));
        assertTrue(properties.stream().anyMatch(p -> p.name().equals("spring.application.name")));
        assertEquals(
                "local.server.port = ******   (server.ports)", properties.get(0).label());
    }

    @Test
    void theAppIsFoundInTheProcessListByItsPid() {
        var list = JsonParser.parseString(
                "[{\"processKey\":\"12\",\"label\":\"x\"},{\"processKey\":\"4242\",\"label\":\"Shop (pid: 4242)\"}]");
        assertTrue(SpringBootLive.lists(list, 4242));
        assertFalse(SpringBootLive.lists(list, 42));
        assertFalse(SpringBootLive.lists(null, 4242));
        assertEquals(
                "{\"processKey\":\"4242\",\"endpoint\":\"beans\"}",
                SpringBootLive.get(4242, SpringBootLive.Endpoint.BEANS).get(0).toString());
        assertEquals(
                "{\"processKey\":\"4242\"}", SpringBootLive.process(4242).get(0).toString());
    }

    @Test
    void anythingElseReadsAsNothing() {
        assertEquals(List.of(), SpringBootLive.mappings(JsonParser.parseString("{}")));
        assertEquals(List.of(), SpringBootLive.mappings(JsonParser.parseString("[{\"data\":{}}, 3]")));
        assertEquals(List.of(), SpringBootLive.beans(null));
        assertEquals(List.of(), SpringBootLive.properties(JsonParser.parseString("[]")));
        assertEquals("OrderController#get(Long)", SpringBootLive.shortHandler("com.shop.OrderController#get(Long)"));
        assertEquals("Actuator root web endpoint", SpringBootLive.shortHandler("Actuator root web endpoint"));
    }
}
