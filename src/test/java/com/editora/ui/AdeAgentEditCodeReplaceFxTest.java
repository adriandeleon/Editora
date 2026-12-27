package com.editora.ui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.dap.DapManager;
import com.editora.dap.FakeDebugAdapter;
import com.editora.lsp.FakeLanguageServer;
import com.editora.lsp.LspManager;
import com.editora.lsp.LspTestHooks;
import com.editora.project.DebugLaunch;
import com.editora.project.DebugModel;
import com.editora.project.FolderDebugger;
import com.editora.project.ProjectServices;
import com.editora.project.ProjectServicesRegistry;
import com.editora.session.SessionRecord;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Hot code replace of an ADE chat's edits (docs/ade-debugger.md §2h, decision 10), whichever way its agent writes: by
 * itself, as Claude Code, Codex and OpenCode do, or through the client's {@code fs/write_text_file}. Only edits made
 * with Editora's MCP tools reached the folder's running Java program; after any other the agent went on debugging the
 * old code and was not told. The chat is a real one on {@link FakeAcpAgent}; jdtls is a fake and the adapter {@link
 * FakeDebugAdapter}.
 */
@Tag("fx")
class AdeAgentEditCodeReplaceFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;
    private Path file;
    private FakeDebugAdapter adapter;
    private ProjectServicesRegistry.@Nullable Lease lease;
    private List<FakeLanguageServer> servers = List.of();

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        if (fx != null) {
            FxTestSupport.runOnFx(() -> {
                if (lease != null) {
                    lease.services().debugger().stopAll();
                }
                AdeController ade = fx.ade();
                if (ade != null) {
                    ade.saveForQuit(); // ends its chats' agents without asking
                    ade.stage().close();
                }
            });
            if (lease != null) {
                lease.close();
            }
            fx.dispose();
        }
        if (adapter != null) {
            adapter.close();
        }
    }

    @Test
    void anEditTheAgentWroteToTheDiskItselfReachesTheRunningProgram() throws Exception {
        FakeDebugAdapter.Session session = debugging();

        startChat("#diskedit " + file);

        session.awaitRequest("redefineClasses");
        assertEquals(
                "edited on disk\n",
                servers.get(0).changed.getLast().getContentChanges().getLast().getText(),
                "jdtls has the file open, so it hears the new text before it builds");
        assertAgentIsTold();
    }

    @Test
    void anEditThroughTheClientsFileWriteReachesTheRunningProgram() throws Exception {
        FakeDebugAdapter.Session session = debugging();

        startChat("#write " + file);

        session.awaitRequest("redefineClasses");
        assertAgentIsTold();
    }

    @Test
    void withHotCodeReplaceOffTheProgramKeepsItsCode() throws Exception {
        FakeDebugAdapter.Session session = debugging();
        FxTestSupport.runOnFx(() -> fx.shared.getSettings().setDebugHotCodeReplace("off"));
        Path marker = project.resolve("src/main/java/Other.java");
        Files.writeString(marker, "class Other {}\n");

        String chat = startChat("#diskedit " + file);
        Await.until(
                () -> ListedChats.recordOf(sessions(), chat).status() == SessionRecord.Status.DONE
                        && read(file).equals("edited on disk\n"),
                "the turn ended with the edit made");

        // The setting is the user's again: this edit is the first the program may take.
        FxTestSupport.runOnFx(() -> fx.shared.getSettings().setDebugHotCodeReplace("auto"));
        FxTestSupport.runOnFx(
                () -> new AdeChatPlace(sessions().chatOwner(), project).ops().reloadUnmodified(marker));
        session.awaitRequest("redefineClasses");
        assertEquals(
                1,
                session.requests.stream().filter("redefineClasses"::equals).count(),
                "nothing was loaded for the edit made while it was off");
        String note = awaitNote();
        assertTrue(note.contains("Other.java"), note);
        assertFalse(note.contains("App.java"), note);
    }

    /**
     * {@code apply_changes} (docs/ade-apply-changes.md): a file a shell command changed in the middle of a turn, which
     * no chat has reported, is loaded by the call, and the answer says so. A second call has nothing more to load.
     */
    @Test
    void applyChangesLoadsAFileNobodyReportedAndSaysSo() throws Exception {
        FakeDebugAdapter.Session session = debugging();
        WindowlessMcpBridge bridge = fx.windowManager.windowlessBridge(lease.services());
        Files.writeString(file, "public class App { int edited; }\n");
        Files.setLastModifiedTime(
                file,
                java.nio.file.attribute.FileTime.from(java.time.Instant.now().plusSeconds(1)));

        String said = bridge.applyToDebugged(30, () -> false);

        assertTrue(session.requests.contains("redefineClasses"), session.requests.toString());
        assertTrue(said.contains("App.java") && said.contains("now has the edits"), said);

        Files.setLastModifiedTime(file, java.nio.file.attribute.FileTime.from(java.time.Instant.EPOCH));
        long loads = session.requests.stream().filter("redefineClasses"::equals).count();
        assertEquals(
                "The debugged program (App) already runs every Java edit.", bridge.applyToDebugged(30, () -> false));
        assertEquals(
                loads,
                session.requests.stream().filter("redefineClasses"::equals).count(),
                "nothing was loaded again");
    }

    /** The user's setting stands: with hot code replace manual or off, {@code apply_changes} loads nothing. */
    @Test
    void applyChangesLeavesTheProgramToTheUsersSetting() throws Exception {
        FakeDebugAdapter.Session session = debugging();
        WindowlessMcpBridge bridge = fx.windowManager.windowlessBridge(lease.services());
        Files.writeString(file, "public class App { int edited; }\n");
        FxTestSupport.runOnFx(() -> fx.shared.getSettings().setDebugHotCodeReplace("off"));
        assertTrue(bridge.applyToDebugged(30, () -> false).contains("turned hot code replace off"));
        FxTestSupport.runOnFx(() -> fx.shared.getSettings().setDebugHotCodeReplace("manual"));
        assertTrue(bridge.applyToDebugged(30, () -> false).contains("Ask them to press Apply Code Changes"));
        assertFalse(session.requests.contains("redefineClasses"));
    }

    // --- harness --------------------------------------------------------------------------------------

    private void assertAgentIsTold() throws Exception {
        String note = awaitNote();
        assertTrue(note.contains("App.java") && note.contains("now has the edits"), note);
    }

    /** What the next debug tool result would tell the agent about its edits. */
    private String awaitNote() throws Exception {
        DebugModel model = FxTestSupport.callOnFx(
                () -> lease.services().debugger().sessions().get(0));
        String[] note = {null};
        Await.until(
                () -> {
                    note[0] = onFx(model::takeCodeReplaceNote);
                    return note[0] != null;
                },
                "the replace's outcome kept for the agent");
        return note[0];
    }

    /** Opens the ADE alone on a Java project whose program runs under the folder's own debugger. */
    private FakeDebugAdapter.Session debugging() throws Exception {
        project = Files.createDirectories(dir.toRealPath().resolve("project"));
        file = project.resolve("src/main/java/App.java");
        Files.createDirectories(file.getParent());
        String source = "public class App {\n  public static void main(String[] a) {}\n}\n";
        Files.writeString(file, source);
        Path classes = Files.createDirectories(project.resolve("target/classes"));
        Files.writeString(classes.resolve("App.class"), "compiled");
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            shared.getTrustStore().trust(project);
        });
        FxTestSupport.runOnFx(() -> {
            fx.windowManager.lastWindowClosed = () -> {};
            fx.windowManager.openAde(project);
        });
        Await.until(
                () -> onFx(() -> {
                    AdeController ade = fx.ade();
                    return ade != null
                            && ade.isBuilt()
                            && ade.content() instanceof AdeSessions s
                            && s.catalog() != null;
                }),
                "the ADE window built and its session list read");
        FxTestSupport.runOnFx(() -> assertTrue(fx.windowManager.requestClose(fx.controller)));

        adapter = new FakeDebugAdapter(false);
        lease = fx.windowManager.projectServices().acquire(project, "test");
        ProjectServices services = lease.services();
        LspManager lsp = services.lsp();
        Map<String, Object> replies = Map.of(
                "vscode.java.startDebugSession", adapter.port(),
                "vscode.java.resolveMainClass",
                        List.of(Map.of("mainClass", "App", "projectName", "proj", "filePath", file.toString())),
                "vscode.java.resolveClasspath", List.of(List.of(), List.of(classes.toString())),
                "vscode.java.resolveJavaExecutable", "/opt/jdk/bin/java");
        servers = LspTestHooks.useFakeSessionsWithRawRequests(lsp, LspTestHooks.caps(), fake -> {
            fake.executeCommandHandler = params -> replies.get(params.getCommand());
            fake.rawHandler = raw -> "java/buildWorkspace".equals(raw.method()) ? 1 : null;
        });
        FxTestSupport.runOnFx(() -> {
            lsp.configure(true, Map.of("java", "jdtls"));
            lsp.openDocument(file, project, "java", source); // as an attach leaves it: open in jdtls
        });
        DebugModel model = FxTestSupport.callOnFx(() -> services.debugger()
                .start(
                        new DebugLaunch() {
                            @Override
                            public String label() {
                                return "App";
                            }

                            @Override
                            public @Nullable Runnable start(DapManager dap, Consumer<String> failed) {
                                dap.configure(
                                        true, dir.resolve("no-plugin-here").toString());
                                dap.setServerProvidesJavaDebug(true);
                                dap.startLaunch(file, "java", (o, c) -> c.accept(null), "", project);
                                return null;
                            }
                        },
                        FolderDebugger.USER));
        FakeDebugAdapter.Session session = adapter.awaitSession();
        session.redefineAnswer = Map.of("changedClasses", List.of("App"));
        session.awaitRequest("launch");
        Await.until(() -> onFx(() -> "RUNNING".equals(model.state())), "the program is running");
        return session;
    }

    private AdeSessions sessions() {
        return (AdeSessions) fx.ade().content();
    }

    /** Starts a chat in the project with {@code prompt} through the New session command; its record id. */
    private String startChat(String prompt) throws Exception {
        FxTestSupport.runOnFx(() -> {
            sessions().askNewSession = folders ->
                    Optional.of(new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, prompt));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        String chat = FxTestSupport.callOnFx(() -> sessions().shownId());
        assertNotNull(chat);
        return chat;
    }

    private static <T> T onFx(java.util.concurrent.Callable<T> task) {
        try {
            return FxTestSupport.callOnFx(task);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (java.io.IOException e) {
            return "";
        }
    }
}
