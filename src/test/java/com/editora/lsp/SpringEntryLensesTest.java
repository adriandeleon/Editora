package com.editora.lsp;

import java.util.List;
import java.util.function.IntFunction;

import com.editora.lsp.LspManager.CodeLensKind;
import com.editora.lsp.LspManager.CodeLensSpan;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/** jdtls's "0 references" lenses on a Spring app's entry points are hidden; every other lens stays (U15). */
class SpringEntryLensesTest {

    private static final String APP = """
            package com.example;

            import org.springframework.boot.SpringApplication;
            import org.springframework.boot.autoconfigure.SpringBootApplication;

            @SpringBootApplication
            public class DemoApplication {

                public static void main(String[] args) {
                    SpringApplication.run(DemoApplication.class, args);
                }
            }
            """;

    private static final String CONTROLLER = """
            package com.example;

            @RestController
            @RequestMapping("/orders")
            public class OrderController {

                private final OrderService service;

                /** Lists the orders. @param none */
                @GetMapping
                public List<Order> list() {
                    return service.all();
                }

                @org.springframework.web.bind.annotation.PostMapping(
                        value = "/",
                        consumes = "application/json")
                public Order create(@RequestBody Order order) {
                    return service.save(order);
                }

                public int helper(@RequestBody String s) {
                    return 0;
                }

                @Bean public Clock clock() { return Clock.systemUTC(); }

                @Scheduled(fixedRate = 1000)
                // every second
                void tick() {}

                @EventListener
                void ready(ApplicationReadyEvent e) {}
            }
            """;

    private static final String PLAIN = """
            public class Tool {
                public static void main(String[] args) {}

                @Override
                public String toString() { return ""; }
            }
            """;

    private static IntFunction<String> lines(String text) {
        String[] all = text.split("\n", -1);
        return i -> i >= 0 && i < all.length ? all[i] : "";
    }

    /** The 0-based line of the first line containing {@code text}, and the column of {@code name} on it. */
    private static CodeLensSpan lens(String source, String text, String name, String title) {
        String[] all = source.split("\n", -1);
        for (int i = 0; i < all.length; i++) {
            if (all[i].contains(text)) {
                return new CodeLensSpan(i, all[i].indexOf(name), title, CodeLensKind.REFERENCES);
            }
        }
        throw new AssertionError(text);
    }

    private static List<String> shown(String source, List<CodeLensSpan> spans) {
        return SpringEntryLenses.shown(spans, lines(source)).stream()
                .map(s -> s.line() + " " + s.title())
                .toList();
    }

    @Test
    void theApplicationClassAndItsMainHideTheirZeroReferences() {
        CodeLensSpan type = lens(APP, "class DemoApplication", "DemoApplication", "0 references");
        CodeLensSpan main = lens(APP, "void main", "main", "0 references");
        assertEquals(List.of(), shown(APP, List.of(type, main)));
    }

    @Test
    void mappingsBeansAndListenersHideTheirZeroReferences() {
        List<CodeLensSpan> spans = List.of(
                lens(CONTROLLER, "class OrderController", "OrderController", "0 references"),
                lens(CONTROLLER, "List<Order> list()", "list", "0 references"),
                lens(CONTROLLER, "Order create(", "create", "0 references"),
                lens(CONTROLLER, "Clock clock()", "clock", "0 references"),
                lens(CONTROLLER, "void tick()", "tick", "0 references"),
                lens(CONTROLLER, "void ready(", "ready", "0 references"));
        assertEquals(List.of(), shown(CONTROLLER, spans));
    }

    @Test
    void otherLensesStay() {
        CodeLensSpan used = lens(CONTROLLER, "List<Order> list()", "list", "2 references");
        CodeLensSpan impl =
                new CodeLensSpan(used.line(), used.col(), "0 implementations", CodeLensKind.IMPLEMENTATIONS);
        // a parameter's @RequestBody is after the name: not the method's annotation
        CodeLensSpan helper = lens(CONTROLLER, "int helper(", "helper", "0 references");
        // a field after the class's annotations: the walk stops at the class's brace
        CodeLensSpan field = lens(CONTROLLER, "OrderService service;", "service", "0 references");
        assertEquals(
                List.of(
                        used.line() + " 2 references",
                        used.line() + " 0 implementations",
                        helper.line() + " 0 references",
                        field.line() + " 0 references"),
                shown(CONTROLLER, List.of(used, impl, helper, field)));
    }

    @Test
    void aMainOutsideASpringBootApplicationKeepsItsLens() {
        List<CodeLensSpan> spans = List.of(
                lens(PLAIN, "void main", "main", "0 references"),
                lens(PLAIN, "String toString", "toString", "0 references"));
        assertSame(spans, SpringEntryLenses.shown(spans, lines(PLAIN)), "nothing hidden: the same list");
    }

    @Test
    void javadocTagsAboveAMethodAreNotItsAnnotations() {
        String source = """
                class A {
                    /**
                     * @Bean is mentioned here
                     */
                    void m() {}
                }
                """;
        List<CodeLensSpan> spans = List.of(lens(source, "void m()", "m", "0 references"));
        assertEquals(List.of("4 0 references"), shown(source, spans));
    }
}
