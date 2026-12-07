package com.editora.ui;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import com.editora.lsp.SpringBootBeans;
import com.editora.lsp.SpringBootBeans.Stereotype;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Project Map's Spring layer (Spring Boot plan, M6): beans counted below the root, and the files' wiring. */
class ProjectMapSpringTest {

    private static final Path ROOT = Path.of("/work/shop").toAbsolutePath();

    static SpringBootBeans.Bean bean(
            String name,
            String type,
            Stereotype stereotype,
            String rel,
            List<String> supertypes,
            List<SpringBootBeans.Injection> injections,
            List<SpringBootBeans.Endpoint> endpoints) {
        return new SpringBootBeans.Bean(
                name,
                type,
                stereotype,
                rel == null ? null : ROOT.resolve(rel),
                3,
                0,
                supertypes,
                false,
                injections,
                endpoints);
    }

    /** A controller in web/ injecting the OrderService interface, its implementation in core/, a repository there. */
    static List<SpringBootBeans.Bean> shop() {
        return List.of(
                bean(
                        "orderController",
                        "com.shop.web.OrderController",
                        Stereotype.CONTROLLER,
                        "src/web/OrderController.java",
                        List.of(),
                        List.of(new SpringBootBeans.Injection("orders", "com.shop.OrderService", 8)),
                        List.of(
                                new SpringBootBeans.Endpoint(List.of("GET"), "/orders/{id}", "get()", 12),
                                new SpringBootBeans.Endpoint(List.of(), "/orders", "all()", 16))),
                bean(
                        "orderServiceImpl",
                        "com.shop.OrderServiceImpl",
                        Stereotype.SERVICE,
                        "src/core/OrderServiceImpl.java",
                        List.of("com.shop.OrderService"),
                        List.of(new SpringBootBeans.Injection("repo", "com.shop.OrderRepository", 6)),
                        List.of()),
                bean(
                        "orderRepository",
                        "com.shop.OrderRepository",
                        Stereotype.REPOSITORY,
                        "src/core/OrderRepository.java",
                        List.of(),
                        List.of(),
                        List.of()),
                bean(
                        "clockConfig",
                        "com.shop.ClockConfig",
                        Stereotype.CONFIGURATION,
                        "src/core/OrderServiceImpl.java", // a second bean in the same file
                        List.of(),
                        List.of(new SpringBootBeans.Injection("repo", "com.shop.OrderRepository", 30)),
                        List.of()),
                bean(
                        "outside",
                        "x.Outside",
                        Stereotype.COMPONENT,
                        "../elsewhere/X.java",
                        List.of(),
                        List.of(),
                        List.of()),
                new SpringBootBeans.Bean(
                        "lib", "lib.Thing", Stereotype.COMPONENT, null, 0, 0, List.of(), false, List.of(), List.of()));
    }

    @Test
    void beansAreCountedPerFileAndFoldersAddThemUpBelowTheRoot() {
        ProjectMapSpring spring = new ProjectMapSpring(shop(), ROOT);
        assertEquals(1, spring.of(ROOT.resolve("src/web/OrderController.java")));
        assertEquals(2, spring.of(ROOT.resolve("src/core/OrderServiceImpl.java")));
        assertEquals(3, spring.of(ROOT.resolve("src/core")));
        assertEquals(4, spring.of(ROOT));
        assertEquals(0, spring.of(ROOT.getParent()), "nothing above the root, nor outside it, nor in a library");
        assertEquals(
                List.of(
                        ROOT.resolve("src/core/OrderRepository.java"),
                        ROOT.resolve("src/core/OrderServiceImpl.java"),
                        ROOT.resolve("src/web/OrderController.java")),
                spring.files());
        assertEquals(
                "@Controller OrderController (GET /orders/{id}, * /orders)",
                spring.describe(ROOT.resolve("src/web/OrderController.java")));
        assertEquals(
                "@Service OrderServiceImpl, @Configuration ClockConfig",
                spring.describe(ROOT.resolve("src/core/OrderServiceImpl.java")));
        assertEquals("", spring.describe(ROOT.resolve("src/core")));
        assertTrue(ProjectMapSpring.NONE.isEmpty());
        assertFalse(ProjectMapSpring.NONE.has(ROOT));
    }

    @Test
    void theWiringIsByFileAndAFolderCountsOnlyTheFilesOutsideIt() {
        ProjectMapSpring spring = new ProjectMapSpring(shop(), ROOT);
        Path controller = ROOT.resolve("src/web/OrderController.java");
        Path service = ROOT.resolve("src/core/OrderServiceImpl.java");
        Path repository = ROOT.resolve("src/core/OrderRepository.java");
        assertEquals(Set.of(service), spring.wired(controller, false, false), "the interface's implementation");
        assertEquals(Set.of(), spring.wired(controller, false, true));
        assertEquals(Set.of(repository), spring.wired(service, false, false), "both beans of the file, once");
        assertEquals(Set.of(controller), spring.wired(service, false, true));
        assertEquals(Set.of(service), spring.wired(repository, false, true));
        assertEquals(Set.of(), spring.wired(ROOT.resolve("src/core"), true, false), "its own files left out");
        assertEquals(Set.of(controller), spring.wired(ROOT.resolve("src/core"), true, true));
    }

    @Test
    void theDependencyOverlayAddsTheWiringToTheImports() {
        // No import at all between the files: Spring wires by type.
        ProjectMapDependencies none = new ProjectMapDependencies(
                List.of(
                        "src/web/OrderController.java",
                        "src/core/OrderServiceImpl.java",
                        "src/core/OrderRepository.java"),
                List.of(),
                false);
        Path service = ROOT.resolve("src/core/OrderServiceImpl.java");
        MapDependencyOverlay overlay =
                MapDependencyOverlay.of(none, ROOT, service, false, new ProjectMapSpring(shop(), ROOT));
        assertEquals(MapDependencyOverlay.USES, overlay.mark(ROOT.resolve("src/core/OrderRepository.java")));
        assertEquals(MapDependencyOverlay.USED_BY, overlay.mark(ROOT.resolve("src/web/OrderController.java")));
        assertEquals(MapDependencyOverlay.USED_BY, overlay.mark(ROOT.resolve("src/web")), "its folder too");
        assertEquals(1, overlay.uses());
        assertEquals(1, overlay.users());
        assertTrue(overlay.read());
        assertEquals(0, MapDependencyOverlay.of(none, ROOT, service, false).uses(), "without the layer: nothing");
    }
}
