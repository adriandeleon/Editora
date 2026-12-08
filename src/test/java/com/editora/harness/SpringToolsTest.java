package com.editora.harness;

import java.nio.file.Path;
import java.util.List;

import com.editora.mcp.McpBridge;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Editora Agent's Spring Boot tools: the index and the running app, as text the model reads. */
class SpringToolsTest {

    @TempDir
    Path root;

    private final FakeBridge bridge = new FakeBridge();
    private final ToolRegistry tools = new ToolRegistry(SpringTools.all());
    private Tool.Context ctx;

    @BeforeEach
    void setUp() throws Exception {
        root = root.toRealPath();
        ctx = new Tool.Context() {
            @Override
            public Path root() {
                return root;
            }

            @Override
            public McpBridge bridge() {
                return bridge;
            }

            @Override
            public String readFile(Path file) throws Tool.Failure {
                throw new Tool.Failure("not here");
            }
        };
    }

    private ToolRegistry.Outcome call(String name, String json) {
        return tools.call(name, json, ctx);
    }

    @Test
    void theBeansSayHowTheyAreWiredAndAnInjectionNoBeanAnswers() {
        String file = root.resolve("src/OrderController.java").toString();
        bridge.springBeans = List.of(
                new McpBridge.SpringBean(
                        "orderController",
                        "com.shop.OrderController",
                        "controller",
                        file,
                        10,
                        List.of(
                                new McpBridge.SpringInjection(
                                        "orders", "com.shop.OrderService", List.of("orderServiceImpl")),
                                new McpBridge.SpringInjection("audit", "com.shop.Audit", List.of())),
                        List.of(),
                        List.of("GET /orders/{id}")),
                new McpBridge.SpringBean(
                        "orderServiceImpl",
                        "com.shop.OrderServiceImpl",
                        "service",
                        "",
                        0,
                        List.of(),
                        List.of("orderController"),
                        List.of()));

        ToolRegistry.Outcome out = call("spring_beans", "{\"query\":\"order\"}");
        assertTrue(out.ok(), out.text());
        assertEquals("""
                controller orderController : com.shop.OrderController — src/OrderController.java:10
                  injects orders : com.shop.OrderService  ← orderServiceImpl
                  injects audit : com.shop.Audit  (no bean of the project)
                  GET /orders/{id}
                service orderServiceImpl : com.shop.OrderServiceImpl
                  injected into orderController""", out.text().replace(java.io.File.separatorChar, '/'));
        assertEquals("Spring beans matching order", out.title());
        assertEquals(List.of("beans order"), bridge.springAsked);

        bridge.springBeans = List.of();
        assertEquals(
                "The project has no Spring beans.", call("spring_beans", "{}").text());
    }

    @Test
    void theMappingsListMethodPathAndHandler() {
        bridge.springMappings = List.of(
                new McpBridge.SpringMapping("", "/health", "", "health", "", 0),
                new McpBridge.SpringMapping(
                        "GET",
                        "/orders/{id}",
                        "com.shop.OrderController.get(java.lang.Long) : Order",
                        "orderController",
                        root.resolve("OrderController.java").toString(),
                        18));
        ToolRegistry.Outcome out = call("spring_mappings", "{}");
        assertTrue(out.ok(), out.text());
        assertEquals(
                "* /health  →  health\n"
                        + "GET /orders/{id}  →  com.shop.OrderController.get(java.lang.Long) : Order"
                        + " — OrderController.java:18",
                out.text());
        bridge.springMappings = List.of();
        assertEquals(
                "No request mapping matches.",
                call("spring_mappings", "{\"query\":\"/x\"}").text());
    }

    /** Spring Boot review finding 13: every mapping was listed, however many the app has. */
    @Test
    void aLongListOfMappingsIsCutAndSaysHowToNarrowIt() {
        List<McpBridge.SpringMapping> many = new java.util.ArrayList<>();
        for (int i = 0; i < McpBridge.MAX_SPRING_MAPPINGS + 7; i++) {
            many.add(new McpBridge.SpringMapping("GET", "/r" + i, "", "bean" + i, "", 0));
        }
        bridge.springMappings = many;
        String text = call("spring_mappings", "{}").text();
        assertEquals(McpBridge.MAX_SPRING_MAPPINGS + 1, text.split("\n").length, "the cap, then one line saying so");
        assertTrue(text.endsWith("… and 7 more. Pass a query (part of a path or handler) to narrow them."), text);
    }

    @Test
    void theRunningAppIsReadOrTheToolSaysWhyNot() {
        ToolRegistry.Outcome none = call("spring_live", "{\"endpoint\":\"beans\"}");
        assertFalse(none.ok());
        assertEquals("No Spring Boot app is running from Editora in this window.", none.text());

        bridge.springLive = new McpBridge.SpringLive(root.toString(), 42, "beans", List.of("orderController"));
        ToolRegistry.Outcome out = call("spring_live", "{\"endpoint\":\"beans\",\"query\":\"order\"}");
        assertTrue(out.ok(), out.text());
        assertTrue(out.text().endsWith("(pid 42), beans:\norderController"), out.text());
        assertEquals("live beans order", bridge.springAsked.get(1));
    }
}
