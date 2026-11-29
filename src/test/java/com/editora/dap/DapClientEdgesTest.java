package com.editora.dap;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

import org.eclipse.lsp4j.debug.Capabilities;
import org.eclipse.lsp4j.debug.ExceptionBreakpointsFilter;
import org.eclipse.lsp4j.debug.Source;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Edges of the DAP client the 2026-11-29 review found: a later {@code capabilities} event, a file URI or a pseudo
 * path where a path belongs, a stop display that waited behind a hung file look, and Autos in a language whose
 * member access may call a method.
 */
class DapClientEdgesTest {

    @Test
    void aLaterCapabilitiesEventChangesWhatItNamesAndKeepsTheRest() {
        Capabilities first = new Capabilities();
        first.setSupportsSetVariable(true);
        first.setSupportsConfigurationDoneRequest(true);
        Capabilities later = new Capabilities();
        ExceptionBreakpointsFilter filter = new ExceptionBreakpointsFilter();
        filter.setFilter("uncaught");
        filter.setLabel("Uncaught");
        later.setExceptionBreakpointFilters(new ExceptionBreakpointsFilter[] {filter});
        later.setSupportsSetVariable(false);
        Capabilities merged = DapClient.mergedCapabilities(first, later);
        assertEquals(Boolean.FALSE, merged.getSupportsSetVariable(), "what it names now wins");
        assertEquals(Boolean.TRUE, merged.getSupportsConfigurationDoneRequest(), "the rest stays");
        assertEquals("uncaught", merged.getExceptionBreakpointFilters()[0].getFilter());
    }

    private static Source source(String path) {
        Source s = new Source();
        s.setPath(path);
        return s;
    }

    @Test
    void aFileUriIsItsPathAndAPseudoPathIsNoFile() {
        assertEquals(Path.of("/work/a b.js"), DapClient.sourcePath(source("file:///work/a%20b.js"), DapPaths.LOCAL));
        assertNull(DapClient.sourcePath(source("<node_internals>/events.js"), DapPaths.LOCAL));
        assertNull(DapClient.sourcePath(source("eval-3.js"), DapPaths.LOCAL), "relative: not against our folder");
        // An absolute path of this OS: on Windows /work/Main.java is not one (it has no drive), C:\work\Main.java is.
        Path main = Path.of("/work/Main.java").toAbsolutePath();
        assertEquals(main, DapClient.sourcePath(source(main.toString()), DapPaths.LOCAL));
    }

    @Test
    void aStopIsShownAlthoughALookAtOneOfItsFilesHangs() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        Predicate<Path> was = FrameFiles.look;
        FrameFiles.look = file -> {
            try {
                release.await(); // a file over a connection that hangs
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return true;
        };
        try {
            Path file = Path.of("/hung/" + System.nanoTime() + "/x.c");
            List<DapModels.StackFrameInfo> frames = List.of(new DapModels.StackFrameInfo(1, "f", file, 1, 1));
            long start = System.nanoTime();
            FrameFiles.warmWithin(frames, 200).get(10, TimeUnit.SECONDS);
            assertTrue(System.nanoTime() - start < TimeUnit.SECONDS.toNanos(5), "done without the look");
        } finally {
            release.countDown();
            FrameFiles.look = was;
        }
    }

    @Test
    void autosInRubyShowTheReceiverNotAMethodItMayCall() {
        assertEquals(List.of("user"), AutoExpressions.of("ruby", null, "user.save"));
        assertEquals(
                List.of("queue"),
                AutoExpressions.of("scala", null, "val head = queue.pop").stream()
                        .filter(e -> !e.equals("head"))
                        .toList());
        assertTrue(AutoExpressions.of("java", null, "int n = order.total;").contains("order.total"));
    }
}
