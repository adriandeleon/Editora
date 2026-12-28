package com.editora.mcp;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import com.editora.harness.FakeBridge;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@code apply_changes} (docs/ade-apply-changes.md): which app it restarts, what it waits for, and what it says. */
class AppCallsTest {

    /** Apps as told, and a restarted app whose looks are played in order, the last one again and again. */
    private static final class Apps extends FakeBridge {
        List<RunningApp> running = List.of();
        final List<Long> restarted = new ArrayList<>();
        final Deque<AppRun> looks = new ArrayDeque<>();

        @Nullable
        String refuses;

        @Nullable
        String debugged;

        @Override
        public List<RunningApp> runningApps() {
            return running;
        }

        @Override
        public RestartedApp restartApp(long pid) {
            if (refuses != null) {
                throw new IllegalStateException(refuses);
            }
            restarted.add(pid);
            return () -> looks.size() > 1 ? looks.poll() : looks.peek();
        }

        @Override
        public @Nullable String applyToDebugged(int timeoutSeconds, java.util.function.BooleanSupplier stopped) {
            return debugged;
        }
    }

    private final Apps bridge = new Apps();
    private final AtomicBoolean stop = new AtomicBoolean();
    private final List<String> asked = new ArrayList<>();

    private final DebugCalls.Caller caller = new DebugCalls.Caller() {
        @Override
        public boolean stopped() {
            return stop.get();
        }

        @Override
        public String relative(String path) {
            return path;
        }

        @Override
        public String testRun(McpBridge.TestSummary run) {
            return "";
        }
    };

    private String apply(@Nullable String app, boolean force, int timeout) throws DebugCalls.Refused {
        return AppCalls.apply(bridge, app, force, timeout, caller, a -> asked.add(a.name()));
    }

    private String refused(@Nullable String app, boolean force, int timeout) {
        return assertThrows(DebugCalls.Refused.class, () -> apply(app, force, timeout))
                .why();
    }

    private static McpBridge.RunningApp app(long pid, String name, int changed, Integer... ports) {
        List<String> latest = changed == 0 ? List.of() : List.of("Shop.java");
        return new McpBridge.RunningApp(
                pid, name, "started from the Run pane", Arrays.asList(ports), true, false, changed, latest);
    }

    private static McpBridge.RunningApp outside(int changed) {
        return new McpBridge.RunningApp(
                9, "tool", "started outside Editora", List.of(9000), false, false, changed, List.of());
    }

    private static McpBridge.RunningApp vite() {
        return new McpBridge.RunningApp(8, "web", "started from the Run pane", List.of(5173), true, true, 0, List.of());
    }

    private static McpBridge.AppRun up(long pid, Integer... ports) {
        return new McpBridge.AppRun(false, false, pid, null, Arrays.asList(ports), "/tmp/api.log", "");
    }

    @Test
    void theOneAppBehindIsRestartedAndTheAnswerWaitsForItsPort() throws Exception {
        bridge.running = List.of(app(1, "api", 3, 8080), app(2, "worker", 0), vite(), outside(4));
        bridge.looks.add(new McpBridge.AppRun(true, false, 0, null, List.of(), "", ""));
        bridge.looks.add(up(11));
        bridge.looks.add(up(11, 8080));

        String said = apply(null, false, 30);

        assertEquals(List.of(1L), bridge.restarted);
        assertEquals(List.of("api"), asked);
        assertEquals(1, bridge.looks.size(), "it looked until the port was there");
        assertTrue(said.startsWith("Restarted api (process 11, before 1). It listens on port 8080 after "), said);
        assertTrue(said.endsWith("Its output goes to /tmp/api.log."), said);
    }

    @Test
    void nothingBehindRestartsNothingAndSaysWhy() throws Exception {
        assertTrue(apply(null, false, 1).startsWith("No app runs from this folder"));
        bridge.running = List.of(app(1, "api", 0, 8080), vite(), outside(2));
        assertEquals("""
                api (process 1, port 8080, started from the Run pane): no source file changed since it started.
                web (process 8, port 5173, started from the Run pane): it reloads changed files by itself.
                tool (process 9, port 9000, started outside Editora): 2 files changed since it started. Editora cannot \
                restart it; restart it the way it was started.""", apply(null, false, 1));
        assertTrue(bridge.restarted.isEmpty());
        assertTrue(asked.isEmpty());
    }

    @Test
    void withSeveralAppsBehindItAsksWhichOneAndTheNamedOneIsRestarted() throws Exception {
        bridge.running = List.of(app(1, "api", 3, 8080), app(2, "worker", 1));
        String why = refused(null, false, 1);
        assertTrue(why.contains("name one with app") && why.contains("api (") && why.contains("worker ("), why);
        assertTrue(bridge.restarted.isEmpty());

        bridge.looks.add(up(21));
        String said = apply("WORKER", false, 30); // by name, whatever its case; it had no port
        assertEquals(List.of(2L), bridge.restarted);
        assertTrue(said.contains("does not say that it is ready"), said);

        bridge.looks.clear();
        bridge.looks.add(up(12, 8080));
        apply("1", false, 30);
        assertEquals(List.of(2L, 1L), bridge.restarted, "by process id");
        assertTrue(refused("db", false, 1).startsWith("No app \"db\" runs from this folder."));
    }

    @Test
    void forceRestartsAnAppThatIsNotBehindButNeverOneEditoraCannotStart() throws Exception {
        bridge.running = List.of(app(1, "api", 0, 8080), outside(2));
        bridge.looks.add(up(11, 8080));
        assertTrue(apply("api", false, 30).contains("no source file changed"));
        assertTrue(bridge.restarted.isEmpty());
        apply(null, true, 30);
        assertEquals(List.of(1L), bridge.restarted);
        assertTrue(refused("tool", true, 30).contains("Editora cannot restart it"));
    }

    @Test
    void anAppThatEndsAfterItsRestartIsAnErrorWithItsExitCodeAndOutput() {
        bridge.running = List.of(app(1, "api", 1, 8080));
        bridge.looks.add(new McpBridge.AppRun(false, true, 0, 1, List.of(), "/tmp/api.log", "SyntaxError: line 3\n"));
        assertEquals(
                "api was restarted and ended with exit code 1, so it does not run now. Its output goes to"
                        + " /tmp/api.log.\nThe end of its output:\nSyntaxError: line 3",
                refused(null, false, 30));
    }

    @Test
    void anAppOnAnotherPortIsUpOnceThatPortStays() throws Exception {
        bridge.running = List.of(app(1, "api", 1, 40001));
        bridge.looks.add(up(11, 40002));
        String said = apply(null, false, 30);
        assertTrue(said.contains("listens on port 40002") && said.contains("Before, it listened on port 40001"), said);
    }

    @Test
    void anAppThatDoesNotComeUpInTimeAndOneThatIsNotRestartedAreErrors() {
        bridge.running = List.of(app(1, "api", 1, 8080));
        bridge.looks.add(up(11));
        String late = refused(null, false, 1);
        assertTrue(late.contains("after 1 s it does not listen on port 8080 yet"), late);

        bridge.refuses = "it did not end.";
        assertEquals("api was not restarted: it did not end.", refused(null, false, 1));
    }

    @Test
    void aStopEndsTheWait() {
        bridge.running = List.of(app(1, "api", 1, 8080));
        bridge.looks.add(up(11));
        String why = assertThrows(
                        DebugCalls.Refused.class,
                        () -> AppCalls.apply(bridge, null, false, 30, caller, a -> stop.set(true)))
                .why();
        assertTrue(why.startsWith("Stopped by the user.") && why.contains("restarted already"), why);
    }

    @Test
    void aDebuggedProgramIsToldOfFirstAndNotWhenAnAppIsNamed() throws Exception {
        bridge.debugged = "Hot code replace: the running program now has the edits to App.java.";
        assertEquals(bridge.debugged, apply(null, false, 1));
        bridge.running = List.of(app(1, "api", 1, 8080));
        bridge.looks.add(up(11, 8080));
        assertTrue(apply(null, false, 30).startsWith(bridge.debugged + "\nRestarted api"));
        assertTrue(apply("api", false, 30).startsWith("Restarted api"));
        bridge.running = List.of(app(1, "api", 1, 8080), app(2, "worker", 1));
        assertTrue(refused(null, false, 1).startsWith(bridge.debugged + "\nSeveral apps"), "neither answer is lost");
    }

    @Test
    void theMcpToolTakesItsArgumentsAndSaysAnErrorAsOne() throws Exception {
        ObjectMapper m = new ObjectMapper();
        McpTools tools = new McpTools(bridge, m);
        bridge.running = List.of(app(1, "api", 0, 8080));
        bridge.looks.add(up(11, 8080));
        ObjectNode params = m.createObjectNode().put("name", "apply_changes");
        params.set("arguments", m.readTree("{\"app\":\"api\",\"force\":true,\"timeout\":5}"));
        ObjectNode done = tools.callTool(params);
        assertFalse(done.path("isError").asBoolean(), done.toString());
        assertTrue(done.at("/content/0/text").asText().startsWith("Restarted api"), done.toString());

        params.set("arguments", m.readTree("{\"app\":\"db\"}"));
        assertTrue(tools.callTool(params).path("isError").asBoolean());
        assertEquals(com.editora.agent.AgentLimits.Tool.RUN, McpToolCatalog.does("apply_changes"));
    }
}
