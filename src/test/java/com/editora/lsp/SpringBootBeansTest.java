package com.editora.lsp;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Reading the Spring Boot server's bean index, as it gave it for {@code samples/spring-boot}. */
class SpringBootBeansTest {

    private static JsonElement fixture() throws Exception {
        try (InputStream in = SpringBootBeansTest.class.getResourceAsStream("spring-boot-beans.json")) {
            return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    @Test
    void theSamplesBeansAreReadWithTheirStereotypesInjectionsAndMappings() throws Exception {
        List<SpringBootBeans.Bean> beans = SpringBootBeans.parse(fixture());
        assertEquals(
                List.of("greetingApplication", "greetingService", "greetingController"),
                beans.stream().map(SpringBootBeans.Bean::name).toList());
        assertEquals(
                List.of(
                        SpringBootBeans.Stereotype.CONFIGURATION,
                        SpringBootBeans.Stereotype.SERVICE,
                        SpringBootBeans.Stereotype.CONTROLLER),
                beans.stream().map(SpringBootBeans.Bean::stereotype).toList());

        SpringBootBeans.Bean controller = beans.get(2);
        assertEquals("com.example.greeting.GreetingController", controller.type());
        assertEquals("GreetingController", controller.simpleType());
        assertEquals(
                Path.of("/work/greeting/src/main/java/com/example/greeting/GreetingApplication.java"),
                controller.file());
        assertEquals(30, controller.line());
        assertEquals(
                List.of(new SpringBootBeans.Injection("service", "com.example.greeting.GreetingService", 34)),
                controller.injections());
        assertEquals(1, controller.endpoints().size());
        SpringBootBeans.Endpoint greeting = controller.endpoints().get(0);
        assertEquals("GET /greeting", greeting.label());
        assertEquals(38, greeting.line());
        assertTrue(greeting.handler().startsWith("com.example.greeting.GreetingController.greeting("));

        // the controller is wired to the service; the service's @Value String is given no bean
        List<SpringBootBeans.Wire> wires = SpringBootBeans.wires(beans);
        assertEquals(1, wires.size());
        assertEquals("greetingController", wires.get(0).from().name());
        assertEquals("greetingService", wires.get(0).to().name());
        assertEquals("service", wires.get(0).at().name());
    }

    /** A controller injecting an interface, its implementation, and a Spring Data repository it uses. */
    private static final String SHOP = """
            [
             {"name": "orderController", "type": "com.shop.web.OrderController",
              "location": {"uri": "file:///work/shop/src/main/java/com/shop/web/OrderController.java",
                           "range": {"start": {"line": 9, "character": 13}}},
              "annotations": [{"annotationName": "RestController"}, {"annotationName": "Controller"},
                              {"annotationName": "Component"}],
              "injectionPoints": [{"name": "orders", "type": "com.shop.OrderService",
                                   "location": {"range": {"start": {"line": 12, "character": 4}}}}],
              "children": [{"path": "/orders/{id}", "httpMethods": ["GET"],
                            "methodSignature": "com.shop.web.OrderController.get(java.lang.Long) : com.shop.Order",
                            "range": {"start": {"line": 17, "character": 4}}},
                           {"path": "", "httpMethods": [], "methodSignature": "x()",
                            "range": {"start": {"line": 20, "character": 4}}},
                           {"name": "not a mapping", "children": [
                             {"path": "/deep", "httpMethods": ["POST", "PUT"], "range": {"start": {"line": 30}}}]}]},
             {"name": "orderServiceImpl", "type": "com.shop.OrderServiceImpl",
              "location": {"uri": "file:///work/shop/src/main/java/com/shop/OrderServiceImpl.java",
                           "range": {"start": {"line": 5, "character": 6}}},
              "annotations": [{"annotationName": "Service"}, {"annotationName": "Component"}],
              "supertypes": ["com.shop.OrderService", "java.lang.Object"],
              "injectionPoints": [{"name": "repo", "type": "com.shop.OrderRepository"},
                                  {"name": "clock", "type": "java.time.Clock"},
                                  {"name": "self", "type": "com.shop.OrderService"}]},
             {"name": "orderRepository", "type": "com.shop.OrderRepository", "isInterface": true,
              "location": {"uri": "file:///work/shop/src/main/java/com/shop/OrderRepository.java",
                           "range": {"start": {"line": 3, "character": 17}}},
              "supertypes": ["org.springframework.data.repository.CrudRepository<com.shop.Order, java.lang.Long>"]},
             {"name": "lib", "type": "com.lib.Thing",
              "location": {"uri": "jdt://contents/lib.jar/com.lib/Thing.class"}},
             {"name": "", "type": "x"}, {"type": "y"}, 3
            ]
            """;

    @Test
    void anInterfaceInjectionIsWiredToItsImplementationAndARepositoryIsKnownByItsSpringDataRoot() {
        List<SpringBootBeans.Bean> beans = SpringBootBeans.parse(JsonParser.parseString(SHOP));
        assertEquals(4, beans.size(), "a bean without a name or a type is left out");
        assertEquals(SpringBootBeans.Stereotype.CONTROLLER, beans.get(0).stereotype());
        assertEquals(SpringBootBeans.Stereotype.SERVICE, beans.get(1).stereotype());
        assertEquals(SpringBootBeans.Stereotype.REPOSITORY, beans.get(2).stereotype());
        assertEquals(SpringBootBeans.Stereotype.COMPONENT, beans.get(3).stereotype());
        assertNull(beans.get(3).file(), "a library's bean has no file on disk");

        assertEquals(
                List.of("GET /orders/{id}", "* /", "POST,PUT /deep"),
                beans.get(0).endpoints().stream()
                        .map(SpringBootBeans.Endpoint::label)
                        .toList(),
                "mappings at any depth; an empty path is the root");

        assertEquals(
                List.of("orderController.orders -> orderServiceImpl", "orderServiceImpl.repo -> orderRepository"),
                SpringBootBeans.wires(beans).stream()
                        .map(w -> w.from().name() + "." + w.at().name() + " -> " + w.to().name())
                        .toList(),
                "by type and supertype, generics ignored; never to itself; Clock is Boot's own");
        assertTrue(beans.get(2).provides("org.springframework.data.repository.CrudRepository"));
        assertFalse(beans.get(2).provides(""));
        assertEquals(List.of(), SpringBootBeans.candidates(beans, "java.time.Clock"));
    }

    @Test
    void anythingElseIsNoBeansAndTheProjectInfoGivesTheServersName() {
        assertEquals(List.of(), SpringBootBeans.parse(null));
        assertEquals(List.of(), SpringBootBeans.parse(JsonParser.parseString("{}")));
        assertEquals("greeting", SpringBootBeans.projectName(JsonParser.parseString("{\"name\":\"greeting\"}")));
        assertNull(SpringBootBeans.projectName(JsonParser.parseString("{\"name\":\" \"}")));
        assertNull(SpringBootBeans.projectName(null));
        assertEquals(
                "{\"projectName\":\"greeting\"}",
                SpringBootBeans.params("greeting").toString());
        assertEquals("Repo", SpringBootBeans.simpleName("com.x.Repo<com.x.Order>"));
        assertEquals("Inner", SpringBootBeans.simpleName("com.x.Outer$Inner"));
    }

    @Test
    void theIndexUpdateNamesTheProjectsThatChanged() {
        // as the real server sends it after a saved Java file
        assertEquals(
                java.util.Set.of("greeting"),
                SpringBootBeans.affectedProjects(JsonParser.parseString("{\"affectedProjects\":[\"greeting\"]}")));
        assertEquals(
                java.util.Set.of("a", "b"),
                SpringBootBeans.affectedProjects(
                        JsonParser.parseString("{\"affectedProjects\":[\"a\",\"\",\"b\",3,null]}")));
        assertTrue(
                SpringBootBeans.affectedProjects(JsonParser.parseString("{}")).isEmpty());
        assertTrue(SpringBootBeans.affectedProjects(null).isEmpty());
        assertTrue(SpringBootBeans.affectedProjects(JsonParser.parseString("[\"greeting\"]"))
                .isEmpty());
    }
}
