package com.editora.ui;

import java.nio.file.Path;
import java.util.List;

import com.editora.mcp.McpBridge;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The bean index and the running app as the {@code spring_*} tools answer them. */
class SpringBootMcpTest {

    @Test
    void eachBeanSaysWhatItInjectsWhoInjectsItAndItsMappings() {
        List<McpBridge.SpringBean> beans = SpringBootMcp.beans(ProjectMapSpringTest.shop(), null);
        assertEquals(6, beans.size());
        McpBridge.SpringBean controller = beans.get(0);
        assertEquals("controller", controller.stereotype());
        assertEquals(4, controller.line(), "1-based");
        assertEquals(
                List.of(new McpBridge.SpringInjection("orders", "com.shop.OrderService", List.of("orderServiceImpl"))),
                controller.injects());
        assertEquals(List.of("GET /orders/{id}", "* /orders"), controller.mappings());
        assertEquals(List.of("orderController"), beans.get(1).injectedInto());
        assertEquals(List.of("orderServiceImpl", "clockConfig"), beans.get(2).injectedInto());
        assertEquals("", beans.get(5).path(), "a library's bean");
    }

    @Test
    void aQueryMatchesNameOrTypeIgnoringCase() {
        assertEquals(
                List.of("orderServiceImpl"),
                SpringBootMcp.beans(ProjectMapSpringTest.shop(), " serviceimpl ").stream()
                        .map(McpBridge.SpringBean::name)
                        .toList());
        assertEquals(
                List.of("clockConfig"),
                SpringBootMcp.beans(ProjectMapSpringTest.shop(), "com.shop.Clock").stream()
                        .map(McpBridge.SpringBean::name)
                        .toList());
    }

    @Test
    void theMappingsAreSortedByPathAndFilteredByPathOrHandler() {
        List<McpBridge.SpringMapping> all = SpringBootMcp.mappings(ProjectMapSpringTest.shop(), null);
        assertEquals(
                List.of("/orders", "/orders/{id}"),
                all.stream().map(McpBridge.SpringMapping::path).toList());
        assertEquals("", all.get(0).methods(), "any method");
        assertEquals("orderController", all.get(0).bean());
        assertEquals(17, all.get(0).line());
        assertEquals(
                List.of("/orders/{id}"),
                SpringBootMcp.mappings(ProjectMapSpringTest.shop(), "GET()").stream()
                        .map(McpBridge.SpringMapping::path)
                        .toList());
    }

    @Test
    void theRunningAppsRowsAreFiltered() {
        var rows =
                new SpringBootCoordinator.LiveRows(Path.of("/work/shop"), 42, List.of("server.port = 8080", "a = b"));
        McpBridge.SpringLive live = SpringBootMcp.live(rows, "properties", "PORT");
        assertEquals(List.of("server.port = 8080"), live.rows());
        assertEquals(42, live.pid());
        assertEquals("properties", live.endpoint());
        assertEquals(2, SpringBootMcp.live(rows, "properties", null).rows().size());
    }
}
