package com.editora.harness;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.editora.mcp.McpBridge;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Editora Agent's {@code apply_changes}: saved first, asked before a restart, nothing restarted on a no. */
class AppToolsTest {

    @TempDir
    Path root;

    private final List<String> did = new ArrayList<>();
    private String refuse;

    private final FakeBridge bridge = new FakeBridge() {
        @Override
        public List<RunningApp> runningApps() {
            did.add("list");
            return List.of(new RunningApp(
                    1, "api", "started from the Run pane", List.of(8080), true, false, 7, List.of("Shop.java")));
        }

        @Override
        public RestartedApp restartApp(long pid) {
            did.add("restart " + pid);
            return () -> new AppRun(false, false, 2, null, List.of(8080), "", "");
        }
    };

    private ToolRegistry.Outcome call(String json) {
        return new ToolRegistry(AppTools.all()).call("apply_changes", json, new Tool.Context() {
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

            @Override
            public String saveEdits() {
                did.add("save");
                return "Saved Shop.java.";
            }

            @Override
            public void allowAction(String title, String key, String kind) throws Tool.Failure {
                did.add(key + " | " + title);
                if (refuse != null) {
                    throw new Tool.Failure(refuse);
                }
            }

            @Override
            public boolean stopped() {
                return false;
            }
        });
    }

    @Test
    void editsAreSavedThenTheUserIsAskedForThatAppThenItRestarts() {
        ToolRegistry.Outcome out = call("{}");
        assertTrue(out.ok(), out.text());
        assertTrue(out.text().startsWith("Saved Shop.java.\nRestarted api (process 2, before 1)"), out.text());
        assertEquals(
                List.of(
                        "save",
                        "list",
                        "restart=api | Restart api: 7 files changed since it started (Shop.java, …)",
                        "restart 1"),
                did);
    }

    @Test
    void aNoRestartsNothing() {
        refuse = "The user declined.";
        ToolRegistry.Outcome out = call("{\"app\":\"api\"}");
        assertFalse(out.ok());
        assertEquals("The user declined.", out.text());
        assertFalse(did.contains("restart 1"), did.toString());
    }
}
