package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import com.editora.editor.PluginMarkup;
import com.editora.lsp.SpringBootBeans;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Which lines the Spring gutter marks from the bean index, and where a bean's mark says it is wired (U15). */
class SpringBootGutterMarksTest {

    private static final Path CONTROLLER = Path.of("/work/demo/src/main/java/demo/OrderController.java");
    private static final Path SERVICE = Path.of("/work/demo/src/main/java/demo/OrderService.java");

    private static SpringBootBeans.Bean bean(
            String name,
            String type,
            Path file,
            int line,
            List<SpringBootBeans.Injection> injections,
            List<SpringBootBeans.Endpoint> endpoints) {
        return new SpringBootBeans.Bean(
                name,
                type,
                SpringBootBeans.Stereotype.COMPONENT,
                file,
                line,
                13,
                List.of(),
                false,
                injections,
                endpoints);
    }

    private final SpringBootBeans.Endpoint list =
            new SpringBootBeans.Endpoint(List.of("GET"), "/orders", "demo.OrderController.list() : List", 12);
    private final SpringBootBeans.Endpoint create =
            new SpringBootBeans.Endpoint(List.of("POST"), "/orders", "demo.OrderController.create() : Order", 17);
    private final SpringBootBeans.Bean controller = bean(
            "orderController",
            "demo.OrderController",
            CONTROLLER,
            6,
            List.of(new SpringBootBeans.Injection("service", "demo.OrderService", 8)),
            List.of(list, create));
    private final SpringBootBeans.Bean service =
            bean("orderService", "demo.OrderService", SERVICE, 4, List.of(), List.of());
    private final SpringBootBeans.Bean clock = new SpringBootBeans.Bean(
            "clock",
            "java.time.Clock",
            SpringBootBeans.Stereotype.COMPONENT,
            null,
            0,
            0,
            List.of(),
            false,
            List.of(),
            List.of());

    @Test
    void beansAndTheirMappingsAreMarkedOnTheirLinesByFile() {
        Map<Path, Map<Integer, SpringBootGutterMarks.Marker>> byFile =
                SpringBootGutterMarks.byFile(List.of(controller, service, clock));
        assertEquals(2, byFile.size(), "a bean not in a file on disk has no mark");

        Map<Integer, SpringBootGutterMarks.Marker> c = byFile.get(SpringBootGutterMarks.key(CONTROLLER));
        assertEquals(List.of(6, 12, 17), List.copyOf(c.keySet()));
        assertEquals(SpringBootGutterMarks.Kind.BEAN, c.get(6).kind());
        assertNull(c.get(6).endpoint());
        assertEquals(SpringBootGutterMarks.Kind.MAPPING, c.get(12).kind());
        assertEquals(list, c.get(12).endpoint());
        assertEquals(create, c.get(17).endpoint());

        Map<Integer, SpringBootGutterMarks.Marker> s = byFile.get(SpringBootGutterMarks.key(SERVICE));
        assertEquals(Map.of(4, new SpringBootGutterMarks.Marker(4, SpringBootGutterMarks.Kind.BEAN, service, null)), s);
    }

    @Test
    void aMappingOnTheBeansOwnLineWins() {
        SpringBootBeans.Endpoint onClassLine = new SpringBootBeans.Endpoint(List.of(), "/", "", 6);
        SpringBootBeans.Bean b = bean("c", "demo.C", CONTROLLER, 6, List.of(), List.of(onClassLine));
        SpringBootGutterMarks.Marker m = SpringBootGutterMarks.byFile(List.of(b))
                .get(SpringBootGutterMarks.key(CONTROLLER))
                .get(6);
        assertEquals(SpringBootGutterMarks.Kind.MAPPING, m.kind());
    }

    @Test
    void aBeansLinksAreWhereItIsInjectedThenWhatItInjects() {
        List<SpringBootBeans.Bean> beans = List.of(controller, service);
        assertEquals(
                List.of(new SpringBootGutterMarks.Link(false, controller, "service", CONTROLLER, 8)),
                SpringBootGutterMarks.links(service, beans),
                "the service opens where the controller injects it");
        assertEquals(
                List.of(new SpringBootGutterMarks.Link(true, service, "service", SERVICE, 4)),
                SpringBootGutterMarks.links(controller, beans),
                "the controller opens the service's declaration");
        assertEquals(List.of(), SpringBootGutterMarks.links(clock, List.of(controller, service, clock)));
    }

    @Test
    void aMarkSaysWhatItIsAndIsClickable() {
        SpringBootGutterMarks.Marker bean =
                new SpringBootGutterMarks.Marker(6, SpringBootGutterMarks.Kind.BEAN, controller, null);
        PluginMarkup.Mark leaf = SpringBootGutter.mark(bean, "k");
        assertEquals("bean", leaf.icon());
        assertTrue(leaf.tooltip().contains("orderController"), leaf.tooltip());
        assertTrue(leaf.tooltip().contains("OrderController"), leaf.tooltip());
        assertEquals("k", leaf.key());

        SpringBootGutterMarks.Marker mapping =
                new SpringBootGutterMarks.Marker(12, SpringBootGutterMarks.Kind.MAPPING, controller, list);
        PluginMarkup.Mark globe = SpringBootGutter.mark(mapping, "m");
        assertEquals("globe", globe.icon());
        assertTrue(globe.tooltip().startsWith("GET /orders"), globe.tooltip());
        assertFalse(globe.tint().equals(leaf.tint()));
    }
}
