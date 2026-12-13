package com.editora.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;

import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.TreeItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;

import com.editora.agent.AcpJson;
import com.editora.build.BuildService;
import com.editora.command.CommandRegistry;
import com.editora.command.KeymapManager;
import com.editora.config.Settings;
import com.editora.git.GitService;
import com.editora.project.ProjectServices;
import com.editora.project.ProjectServicesRegistry;
import com.editora.project.TestRunTracker;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import com.editora.terminal.FakeConnector;
import com.editora.terminal.TerminalPalette;
import com.editora.terminal.TerminalPalettes;
import com.editora.testkit.Await;
import com.editora.text.LspDiagnostic;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE's folder panes (docs/ade-side-panes.md): Terminal, Files, Run / Test and Problems show the folder of the chat
 * shown, move to the next chat's folder, open what they show in the IDE, and hold no listener, watcher, lease or extra
 * terminal while they are hidden or after the chat is gone.
 */
@Tag("fx")
@Tag("windows-fx")
class AdeFolderPanesFxTest {

    @TempDir
    Path tmp;

    private Path one;
    private Path two;
    private final FakeHost host = new FakeHost();
    private final List<Stage> stages = new ArrayList<>();

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @BeforeEach
    void setUp() throws IOException {
        tmp = tmp.toRealPath();
        one = Files.createDirectories(tmp.resolve("one"));
        two = Files.createDirectories(tmp.resolve("two"));
    }

    @AfterEach
    void tearDown() throws Exception {
        FxTestSupport.runOnFx(() -> stages.forEach(Stage::close));
        host.registry.closeAll();
    }

    /** One opened shell: where it was opened, and its fake connection. */
    record Shell(@Nullable Path dir, FakeConnector connector) {}

    /** A host whose IDE records what it was asked, whose shells are fakes and whose test runs are played by hand. */
    static final class FakeHost implements AdePaneHost {
        final Settings settings = new Settings();
        final List<String> opened = new ArrayList<>();
        final List<Shell> shells = new CopyOnWriteArrayList<>();
        final Set<Path> live = new HashSet<>();
        /** Folders whose shells fail to start. */
        final Set<Path> failing = new HashSet<>();

        final Set<Path> ideWindows = new HashSet<>();
        final List<Path> leased = new ArrayList<>();
        BuildService.@Nullable Listener build;
        final ProjectServicesRegistry registry = new ProjectServicesRegistry(
                root -> new ProjectServices(
                        root, GitService::new, null, null, r -> new TestRunTracker(r, new Builds(), () -> settings)),
                (delay, task) -> () -> {});

        final class Builds implements TestRunTracker.Builds {
            @Override
            public void run(Path dir, List<String> argv, BuildService.Listener l) {
                build = l;
                l.onStart(String.join(" ", argv));
            }

            @Override
            public void stop() {}

            @Override
            public void shutdown() {}
        }

        @Override
        public ProjectServicesRegistry.Lease lease(Path folder) {
            leased.add(folder);
            return registry.acquire(folder, "test");
        }

        ProjectServices services(Path folder) {
            ProjectServicesRegistry.Lease lease = registry.acquire(folder, "test-reader");
            ProjectServices services = lease.services(); // read before the close: a released lease hands out nothing
            lease.close();
            return services;
        }

        @Override
        public void openInIde(Path folder, Path file, int line) {
            // with / on every OS, so one expectation holds on Windows too
            opened.add("file " + folder.getFileName() + " "
                    + folder.relativize(file).toString().replace('\\', '/') + ":" + line);
        }

        @Override
        public void showInIde(Path folder, String toolWindow) {
            opened.add("tool " + folder.getFileName() + " " + toolWindow);
        }

        @Override
        public boolean ideWindowOn(Path folder) {
            return ideWindows.contains(folder);
        }

        @Override
        public void openUrl(String url) {}

        @Override
        public TerminalPanel.Shells shells() {
            return (dir, shell) -> (columns, rows) -> {
                if (dir != null && failing.contains(dir)) {
                    throw new IOException("no such shell");
                }
                FakeConnector connector = new FakeConnector();
                shells.add(new Shell(dir, connector));
                return connector;
            };
        }

        /** What Settings say for terminals now (a test changes it, then applies settings). */
        TerminalPanel.Config config = TerminalPanel.Config.defaults();

        TerminalPalette palette = TerminalPalettes.EDITORA_DARK;

        @Override
        public TerminalPanel.Config terminalConfig() {
            return config;
        }

        @Override
        public TerminalPalette terminalPalette() {
            return palette;
        }

        @Override
        public boolean confirmClose(String title, List<String> programs) {
            return true;
        }

        @Override
        public Set<Path> liveFolders() {
            return Set.copyOf(live);
        }

        @Override
        public Executor io() {
            return Runnable::run;
        }
    }

    private AdePanes panes() {
        AdePanes panes = new AdePanes(new KeymapManager(), host);
        Stage stage = new Stage();
        stage.setScene(new Scene(panes.view(), 500, 700));
        stage.show();
        stages.add(stage);
        return panes;
    }

    private static TranscriptEvent.ToolCall edit(Path file) {
        return new TranscriptEvent.ToolCall(new AcpJson.ToolCall(
                "call-" + file.getFileName(),
                "Edit " + file.getFileName(),
                "edit",
                "completed",
                List.of(new AcpJson.Location(file.toString(), 1)),
                "",
                null));
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    // --- Terminal --------------------------------------------------------------------------------------------------

    @Test
    void theTerminalPaneKeepsOneTerminalPerChatFolderWhileTheChatLives() throws Exception {
        TranscriptModel first = new TranscriptModel();
        TranscriptModel second = new TranscriptModel();
        host.live.addAll(List.of(one, two));
        AdePanes panes = FxTestSupport.callOnFx(() -> {
            AdePanes p = panes();
            p.follow(first, one);
            p.show("terminal");
            return p;
        });
        AdeTerminalPane pane =
                FxTestSupport.callOnFx(() -> assertInstanceOf(AdeTerminalPane.class, panes.pane("terminal")));
        Await.until(() -> host.shells.size() == 1, "the first chat's shell started");
        assertEquals(one, host.shells.getFirst().dir(), "in the chat's folder");
        TerminalPanel firstTerminal = FxTestSupport.callOnFx(pane::shownTerminal);
        assertNotNull(firstTerminal);
        assertEquals(tr("ade.terminalPane.name", one.toString()), firstTerminal.getAccessibleText());

        FxTestSupport.runOnFx(() -> panes.follow(second, two));
        Await.until(() -> host.shells.size() == 2, "the second chat's shell started");
        assertEquals(two, host.shells.get(1).dir());
        FxTestSupport.runOnFx(() -> {
            assertNotSame(firstTerminal, pane.shownTerminal(), "each folder its own terminal");
            assertEquals(2, pane.terminals().size(), "the first chat's terminal is kept while it lives");
            panes.follow(first, one);
            assertSame(firstTerminal, pane.shownTerminal(), "back on the first chat, its shell as it was");

            pane.openInIde();
            assertEquals(List.of("tool one terminal"), host.opened, "Open in IDE: the IDE's Terminal tool window");

            panes.show(null); // hidden: the terminal leaves the scene and stays
            assertNull(firstTerminal.getScene());
            assertEquals(2, pane.terminals().size());

            host.live.remove(two); // the second chat was deleted
            panes.chatsChanged();
            assertEquals(Set.of(one), pane.terminals().keySet(), "a folder no live chat works in loses its shell");
        });
        Await.until(() -> !host.shells.get(1).connector().isConnected(), "the second shell ended");
        assertTrue(host.shells.getFirst().connector().isConnected(), "the first chat's shell runs on");

        FxTestSupport.runOnFx(panes::dispose);
        Await.until(() -> !host.shells.getFirst().connector().isConnected(), "the window closed: every shell ended");
        FxTestSupport.runOnFx(() -> assertTrue(pane.terminals().isEmpty()));
    }

    /**
     * Gap G12: Attach Selection to Prompt puts the terminal's text on the shown session's prompt as a "Terminal: …"
     * chip, sent as a fenced block; {@code terminal_read} reads the calling chat's folder's terminal with secrets
     * hidden, and is refused for a folder the pane keeps no terminal for or a chat it does not know.
     */
    @Test
    void theTerminalsTextGoesToThePromptAndToTerminalRead() throws Exception {
        TranscriptModel first = new TranscriptModel();
        host.live.add(one);
        List<@Nullable AgentMention> attached = new CopyOnWriteArrayList<>();
        CommandRegistry registry = new CommandRegistry();
        AdePanes panes = FxTestSupport.callOnFx(() -> {
            AdePanes p = panes();
            p.setAttachToPrompt(attached::add);
            p.register(registry);
            p.follow(first, one);
            p.show("terminal");
            return p;
        });
        Await.until(() -> host.shells.size() == 1, "the chat's shell started");
        String token = "ghp_" + "a".repeat(36);
        host.shells.getFirst().connector().emit("$ printenv\r\nGH_TOKEN=" + token + "\r\nHOME=/home/ada\r\n$ ");
        AdeTerminalPane pane = FxTestSupport.callOnFx(() -> (AdeTerminalPane) panes.pane("terminal"));
        TerminalPanel shown = Objects.requireNonNull(FxTestSupport.callOnFx(pane::shownTerminal));
        Await.until(() -> onFx(() -> shown.activeView() != null), "the terminal");
        var view = Objects.requireNonNull(FxTestSupport.callOnFx(shown::activeView));
        Await.until(() -> view.tailText(5).contains("HOME="), "the output");

        FxTestSupport.runOnFx(() -> registry.run(AdeTerminalPane.ATTACH));
        Await.until(() -> attached.size() == 1, "attached");
        AgentMention m = Objects.requireNonNull(attached.getFirst());
        assertEquals(AgentMention.Kind.TERMINAL, m.kind());
        assertEquals(tr("ade.terminal.attachChip", "$ printenv"), m.label());
        String text = Objects.requireNonNull(m.text());
        assertTrue(text.contains("```console\n$ printenv\n"), text);
        assertTrue(text.strip().endsWith("```"), text);
        List<AcpJson.Attachment> sent = AgentCoordinator.readAttachments(List.of(m), one, false, why -> {}, null, null);
        assertEquals("editora:terminal", sent.getFirst().uri());
        assertEquals(text, sent.getFirst().text(), "sent as the fenced block");

        AdeTerminalReads reads = new AdeTerminalReads(
                id -> switch (id) {
                    case "chat-one" -> one;
                    case "chat-two" -> two;
                    default -> null;
                },
                panes::terminalTabs,
                java.util.Map.of());
        com.editora.mcp.McpChats.Reply<com.editora.mcp.McpTerminals.Read> read = reads.read("chat-one", 10, null);
        com.editora.mcp.McpTerminals.Read r = Objects.requireNonNull(read.value(), String.valueOf(read.refusal()));
        assertEquals(one.toString(), r.folder());
        assertEquals(1, r.tabs().size());
        assertTrue(r.tabs().getFirst().active());
        assertTrue(r.text().contains("HOME=/home/ada"), r.text());
        assertFalse(r.text().contains(token), "the token is hidden");
        assertTrue(r.hidden() >= 1);

        assertNull(reads.read("chat-one", 10, "no such tab").value(), "a tab that is not there");
        assertTrue(Objects.requireNonNull(reads.read("chat-two", 10, null).refusal())
                .contains("no terminal open"));
        assertNull(reads.read("chat-gone", 10, null).value(), "a chat the window does not run");
    }

    /**
     * ADE review 2026-12-10, T7: the Terminal pane's terminals kept the font and colours they were made with; a theme,
     * font or terminal-settings change now reaches every kept terminal, shown or not, as it reaches the IDE's.
     */
    @Test
    void theTerminalPaneFollowsATerminalSettingsOrThemeChange() throws Exception {
        TranscriptModel first = new TranscriptModel();
        TranscriptModel second = new TranscriptModel();
        host.live.addAll(List.of(one, two));
        AdePanes panes = FxTestSupport.callOnFx(() -> {
            AdePanes p = panes();
            p.follow(first, one);
            p.show("terminal");
            return p;
        });
        AdeTerminalPane pane = FxTestSupport.callOnFx(() -> (AdeTerminalPane) panes.pane("terminal"));
        Await.until(() -> host.shells.size() == 1, "the first chat's shell started");
        FxTestSupport.runOnFx(() -> panes.follow(second, two));
        Await.until(() -> host.shells.size() == 2, "the second chat's shell started");
        FxTestSupport.runOnFx(() -> {
            TerminalPanel kept = Objects.requireNonNull(pane.terminals().get(one));
            assertSame(TerminalPalettes.EDITORA_DARK, kept.palette());
            TerminalPanel.Config was = host.config;
            host.config = new TerminalPanel.Config(
                    was.fontFamily(),
                    21,
                    was.scrollback(),
                    was.cursor(),
                    was.bell(),
                    was.shell(),
                    was.ideCommands(),
                    was.confirmClose());
            host.palette = TerminalPalettes.EDITORA_LIGHT;
            panes.settingsApplied();
            for (TerminalPanel panel : pane.terminals().values()) {
                assertSame(TerminalPalettes.EDITORA_LIGHT, panel.palette(), "the new colours, shown or kept");
                assertEquals(21, panel.activeView().getFontSize(), 0.01, "and the new font size");
            }
        });
    }

    private static String noteText(AdeFolderPane pane) {
        try {
            return FxTestSupport.callOnFx(() -> pane.note.getText());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void aTerminalsStartErrorStaysWithItsFolderAndNotTheNextChat() throws Exception {
        // ADE review round 2, T1: one folder's "could not start" stayed under every other chat's working terminal.
        TranscriptModel first = new TranscriptModel();
        TranscriptModel second = new TranscriptModel();
        host.live.addAll(List.of(one, two));
        host.failing.add(one);
        AdePanes panes = FxTestSupport.callOnFx(() -> {
            AdePanes p = panes();
            p.follow(first, one);
            p.show("terminal");
            return p;
        });
        AdeTerminalPane pane =
                FxTestSupport.callOnFx(() -> assertInstanceOf(AdeTerminalPane.class, panes.pane("terminal")));
        Await.until(() -> !noteText(pane).isEmpty(), "the first folder's error");

        FxTestSupport.runOnFx(() -> panes.follow(second, two));
        Await.until(() -> host.shells.size() == 1, "the second chat's shell started");
        FxTestSupport.runOnFx(() -> {
            assertEquals("", pane.note.getText(), "the second chat's terminal works: no note");
            assertFalse(pane.note.isVisible());
            panes.follow(first, one);
            assertFalse(pane.note.getText().isEmpty(), "back on the first chat, its error again");
        });
        FxTestSupport.runOnFx(panes::dispose);
    }

    @Test
    void theTerminalPaneTakesTheKeyboardAndSaysWhenNoSessionIsShown() throws Exception {
        TranscriptModel chat = new TranscriptModel();
        AdePanes panes = FxTestSupport.callOnFx(() -> {
            AdePanes p = panes();
            p.show("terminal");
            AdeTerminalPane pane = (AdeTerminalPane) Objects.requireNonNull(p.pane("terminal"));
            assertEquals(tr("ade.folderPane.noSession"), pane.placeholderText());
            // M6 smoke S15: the head said "This chat has no folder." over the body's "No session is open…".
            assertEquals("", pane.where.getText(), "no session: the head says nothing, the body says why");
            assertEquals(tr("ade.folderPane.noSession"), pane.where.getAccessibleText());
            assertTrue(pane.openInIde.isDisabled(), "no folder: nothing to open");
            p.focus();
            return p;
        });
        FxTestSupport.runOnFx(() -> panes.follow(chat, one));
        Await.until(() -> host.shells.size() == 1, "the shell started");
        FxTestSupport.runOnFx(panes::focus);
        Await.until(
                () -> onFx(() -> {
                    Node owner = panes.view().getScene().getFocusOwner();
                    for (Node n = owner; n != null; n = n.getParent()) {
                        if (n instanceof TerminalPanel) {
                            return true;
                        }
                    }
                    return false;
                }),
                "the region cycle's focus lands in the terminal");
    }

    @Test
    void aTerminalLetsTheRegionCycleOutAsTheAdeConfigSays() {
        TerminalPanel.Config ide = TerminalPanel.Config.defaults();
        assertFalse(
                com.editora.terminal.TerminalKeys.reachesEditora(
                        "M-pagedown", "window.other", ide.ideCommands(), false),
                "the IDE's terminal keeps it");
        List<String> ade = new ArrayList<>(ide.ideCommands());
        ade.addAll(AdePaneServices.ADE_TERMINAL_COMMANDS);
        assertTrue(com.editora.terminal.TerminalKeys.reachesEditora("M-pagedown", "window.other", ade, false));
        assertTrue(com.editora.terminal.TerminalKeys.reachesEditora("M-pageup", "window.otherReverse", ade, false));
        assertTrue(
                com.editora.terminal.TerminalKeys.reachesEditora("S-escape", AdePanes.TERMINAL_OUT, ade, false),
                "Shift+Escape always leaves a terminal");
    }

    /**
     * ADE full review 2026-12-10, U8: the ADE's own commands pass from its Terminal pane by default, even on a chord a
     * shell would use; the IDE's terminal is unchanged, and Shift+Esc still leaves.
     */
    @Test
    void theAdeTerminalPassesTheWindowsOwnCommandsByDefault() {
        List<String> ide = TerminalPanel.Config.defaults().ideCommands();
        List<String> ade = AdeTerminalPane.PASS_THROUGH;
        for (String command : List.of(
                AdeSessions.TOGGLE_SPLIT,
                AdeSessions.IMPLEMENT_PLAN,
                AdeSessions.REWIND,
                AdeSessions.ALLOW,
                AdeSessions.ALLOW_ALWAYS,
                AdeSessions.REJECT,
                "tool.adePlan")) {
            assertTrue(
                    com.editora.terminal.TerminalKeys.reachesEditora("C-M-k", command, ide, ade, false),
                    command + " passes on a C-M chord");
            assertFalse(
                    com.editora.terminal.TerminalKeys.reachesEditora("C-M-k", command, ide, false),
                    command + " stays with the IDE terminal's shell");
        }
        for (String command : List.of(
                AdeSessions.NEW_SESSION,
                AdeSessions.FOCUS_CHAT,
                "agent.toggleChats",
                AdeSessions.PREVIOUS_CHAT,
                AdeSessions.NEXT_CHAT,
                AdeSessions.SELECT_MODE)) {
            assertTrue(
                    com.editora.terminal.TerminalKeys.reachesEditora("C-S-n", command, ide, ade, false),
                    command + " passes: the chat chords are in the decided set (F4, 2026-12-11)");
        }
        assertFalse(
                com.editora.terminal.TerminalKeys.reachesEditora("C-S-n", AdeSessions.SELECT_MODEL, ide, ade, false),
                "a chat command outside the set stays with the shell");
        List<String> kept = new ArrayList<>(ide);
        kept.add("-ade.*");
        assertFalse(com.editora.terminal.TerminalKeys.reachesEditora("C-M-k", AdeSessions.REWIND, kept, ade, false));
        assertTrue(
                com.editora.terminal.TerminalKeys.reachesEditora("S-escape", AdePanes.TERMINAL_OUT, kept, ade, false));
    }

    // --- Files -----------------------------------------------------------------------------------------------------

    private static @Nullable TreeItem<Path> child(TreeItem<Path> parent, String name) {
        for (TreeItem<Path> c : parent.getChildren()) {
            if (name.equals(String.valueOf(c.getValue().getFileName()))) {
                return c;
            }
        }
        return null;
    }

    @Test
    void theFilesPaneShowsTheFolderMarksTouchedFilesAndOpensThemInTheIde() throws Exception {
        Path src = Files.createDirectories(one.resolve("src"));
        Path a = Files.writeString(src.resolve("A.java"), "class A {\n  int x;\n}\n");
        Files.writeString(src.resolve("B.java"), "class B {}\n");
        Files.writeString(one.resolve("README.md"), "# one\n");
        Files.createDirectories(one.resolve(".git"));
        TranscriptModel chat = new TranscriptModel();
        chat.add(edit(a));
        AdePanes panes = FxTestSupport.callOnFx(() -> {
            AdePanes p = panes();
            p.follow(chat, one);
            p.show("files");
            return p;
        });
        AdeFilesPane pane = FxTestSupport.callOnFx(() -> (AdeFilesPane) panes.pane("files"));
        Await.until(() -> onFx(() -> pane.tree().getRoot().getChildren().size() == 2), "the folder listed");
        FxTestSupport.runOnFx(() -> {
            TreeItem<Path> rootItem = pane.tree().getRoot();
            assertEquals(one, rootItem.getValue());
            assertNull(child(rootItem, ".git"), "Git's own folder is left out");
            AdeFilesPane.Entry srcItem = (AdeFilesPane.Entry) child(rootItem, "src");
            assertNotNull(srcItem, "folders first");
            assertSame(srcItem, rootItem.getChildren().getFirst());
            assertEquals("•", pane.mark(srcItem), "a folder that holds a touched file is marked by shape");
            assertEquals(tr("ade.filesPane.row.dirTouched", "src"), pane.spoken(srcItem));
            assertEquals(tr("ade.filesPane.touched", 1), pane.summaryText());
            srcItem.setExpanded(true);
        });
        Await.until(
                () -> onFx(() -> pane.loaded(src) != null
                        && pane.loaded(src).getChildren().size() == 2),
                "src");
        FxTestSupport.runOnFx(() -> {
            AdeFilesPane.Entry aItem = (AdeFilesPane.Entry) child(Objects.requireNonNull(pane.loaded(src)), "A.java");
            AdeFilesPane.Entry bItem = (AdeFilesPane.Entry) child(Objects.requireNonNull(pane.loaded(src)), "B.java");
            assertNotNull(aItem);
            assertNotNull(bItem);
            assertEquals("✎", pane.mark(aItem));
            assertEquals(tr("ade.filesPane.row.touched", "A.java"), pane.spoken(aItem), "and in words");
            assertEquals("", pane.mark(bItem), "an untouched file has no mark");
            assertEquals("B.java", pane.spoken(bItem));
            pane.tree().getSelectionModel().select(aItem);
        });
        Await.until(() -> onFx(() -> pane.viewerText().startsWith("class A")), "the viewer shows the file");
        FxTestSupport.runOnFx(() -> {
            assertFalse(pane.viewer().isEditable(), "read-only");
            pane.viewer().moveTo(pane.viewerText().indexOf("int"));
            Event.fireEvent(
                    pane.tree(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
            assertEquals(List.of("file one src/A.java:2"), host.opened, "Enter: the IDE, at the viewer's line");
        });

        // The agent makes a new file: its folder is read again, and the file is marked.
        Path c = Files.writeString(src.resolve("C.java"), "class C {}\n");
        FxTestSupport.runOnFx(() -> chat.add(edit(c)));
        Await.until(
                () -> onFx(() -> child(Objects.requireNonNull(pane.loaded(src)), "C.java") != null),
                "the new file is listed without a file watcher");
        FxTestSupport.runOnFx(() -> {
            assertEquals(tr("ade.filesPane.touched", 2), pane.summaryText());
            assertEquals(a, pane.tree().getSelectionModel().getSelectedItem().getValue(), "a new file keeps the row");
            // The agent edits the file shown: the viewer shows its new text.
            try {
                Files.writeString(a, "class A2 {}\n");
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
            chat.add(new TranscriptEvent.ToolCall(new AcpJson.ToolCall(
                    "again", "Edit", "edit", "completed", List.of(new AcpJson.Location(a.toString(), 1)), "", null)));
        });
        // A file already touched is not new: the viewer follows a refresh, which the pane's command runs.
        FxTestSupport.runOnFx(pane::refresh);
        Await.until(() -> onFx(() -> pane.viewerText().startsWith("class A2")), "Refresh reads the file again");

        FxTestSupport.runOnFx(() -> {
            panes.show(null);
            assertEquals(0, chat.viewCount(), "hidden: the pane listens to no transcript");
            panes.show("files");
            assertEquals(1, chat.viewCount());
            pane.tree().getSelectionModel().clearSelection();
            pane.openInIde();
            assertEquals("tool one project", host.opened.getLast(), "no file selected: the IDE's Project tree");
        });
    }

    /**
     * ADE UI/UX review 2026-12-11, W26: the Files pane's filter lists the folder's files whose path matches, whatever
     * the tree has read, and Changed only lists the files the agent changed; with neither, the tree is back.
     */
    @Test
    void theFilesPaneFiltersByPathAndListsTheChangedFilesOnly() throws Exception {
        Path deep = Files.createDirectories(one.resolve("src/main/java/ex"));
        Path greeter = Files.writeString(deep.resolve("Greeter.java"), "class Greeter {}\n");
        Files.writeString(deep.resolve("Main.java"), "class Main {}\n");
        Path readme = Files.writeString(one.resolve("README.md"), "# one\n");
        Files.createDirectories(one.resolve("build"));
        Files.writeString(one.resolve("build/Greeter.class"), "x");
        Files.writeString(one.resolve(".gitignore"), "build/\n");
        TranscriptModel chat = new TranscriptModel();
        chat.add(edit(readme));
        AdePanes panes = FxTestSupport.callOnFx(() -> {
            AdePanes p = panes();
            p.follow(chat, one);
            p.show("files");
            return p;
        });
        AdeFilesPane pane = FxTestSupport.callOnFx(() -> (AdeFilesPane) panes.pane("files"));
        FxTestSupport.runOnFx(() -> {
            assertTrue(pane.filterField().isVisible());
            assertFalse(pane.filtering());
            pane.filterField().setText("greet");
            pane.applyFilter(); // as the pause after typing does
        });
        Await.until(() -> onFx(() -> pane.matches().getItems().size() == 1), "the match, found off the FX thread");
        FxTestSupport.runOnFx(() -> {
            assertEquals(greeter, pane.matches().getItems().getFirst(), "ignored build output left out");
            assertTrue(pane.filtering());
            pane.matches().getSelectionModel().select(0);
            Event.fireEvent(
                    pane.matches(),
                    new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
            assertTrue(host.opened.getLast().startsWith("file one src/main/java/ex/Greeter.java:"), "Enter opens it");

            pane.filterField().setText("");
            pane.changedOnlyButton().setSelected(true);
            assertEquals(List.of(readme), pane.matches().getItems(), "Changed only: the agent's files");
            pane.filterField().setText("nothing like it");
            pane.applyFilter();
            assertTrue(pane.matches().getItems().isEmpty());
            assertEquals(
                    tr("ade.filesPane.noMatch"),
                    ((javafx.scene.control.Label) pane.matches().getPlaceholder()).getText());

            chat.add(edit(greeter));
            pane.filterField().setText("");
            pane.applyFilter();
            assertEquals(2, pane.matches().getItems().size(), "a newly changed file joins the list");

            pane.changedOnlyButton().setSelected(false);
            assertFalse(pane.filtering());
            assertTrue(pane.matches().getItems().isEmpty(), "neither on: the tree again");
        });
    }

    @Test
    void theFilesPaneMovesToTheNextChatsFolder() throws Exception {
        Files.writeString(one.resolve("one.txt"), "1");
        Files.writeString(two.resolve("two.txt"), "2");
        TranscriptModel first = new TranscriptModel();
        TranscriptModel second = new TranscriptModel();
        AdePanes panes = FxTestSupport.callOnFx(() -> {
            AdePanes p = panes();
            p.follow(first, one);
            p.show("files");
            return p;
        });
        AdeFilesPane pane = FxTestSupport.callOnFx(() -> (AdeFilesPane) panes.pane("files"));
        Await.until(() -> onFx(() -> child(pane.tree().getRoot(), "one.txt") != null), "the first folder");
        FxTestSupport.runOnFx(() -> {
            panes.follow(second, two);
            assertEquals(0, first.viewCount(), "the old chat's transcript is let go");
            assertEquals(1, second.viewCount());
            assertEquals(two, pane.tree().getRoot().getValue());
        });
        Await.until(() -> onFx(() -> child(pane.tree().getRoot(), "two.txt") != null), "the second folder");
        FxTestSupport.runOnFx(() -> {
            panes.follow(null, null);
            assertNull(pane.tree().getRoot());
            assertEquals(tr("ade.folderPane.noSession"), pane.summaryText());
            assertEquals(0, second.viewCount());
        });
    }

    /**
     * ADE review 2026-12-10, T8: a 2,000-entry folder was listed by 2,000 single inserts, each a change the tree
     * walked, chosen by an O(n²) diff on the FX thread. A listing, and a refresh that finds a new file, is one change
     * now, and the selected row and the viewer stay on their file.
     */
    @Test
    void aBigFolderIsListedInOneChangeAndARefreshKeepsTheSelectedFile() throws Exception {
        int entries = AdeFilesPane.MAX_ENTRIES - 1; // the new file below makes it full, with none left out
        for (int i = 0; i < entries; i++) {
            Files.writeString(one.resolve(String.format("f%04d.txt", i)), "x" + i);
        }
        TranscriptModel chat = new TranscriptModel();
        java.util.concurrent.atomic.AtomicInteger changes = new java.util.concurrent.atomic.AtomicInteger();
        AdePanes panes = FxTestSupport.callOnFx(() -> {
            AdePanes p = panes();
            p.follow(chat, one);
            p.show("files");
            AdeFilesPane pane = (AdeFilesPane) Objects.requireNonNull(p.pane("files"));
            pane.tree().getRoot().getChildren().addListener((javafx.collections.ListChangeListener<TreeItem<Path>>)
                    c -> {
                        while (c.next()) {
                            changes.incrementAndGet();
                        }
                    });
            return p;
        });
        AdeFilesPane pane = FxTestSupport.callOnFx(() -> (AdeFilesPane) panes.pane("files"));
        Await.until(() -> onFx(() -> pane.tree().getRoot().getChildren().size() == entries), "listed");
        TreeItem<Path> picked = FxTestSupport.callOnFx(() -> {
            assertEquals(1, changes.get(), "the folder's entries arrive in one change");
            TreeItem<Path> item = pane.tree().getRoot().getChildren().get(100);
            pane.tree().getSelectionModel().select(item);
            return item;
        });
        Await.until(() -> onFx(() -> "x100".equals(pane.viewerText())), "the viewer shows the file");
        Files.writeString(one.resolve("a-new.txt"), "new");
        FxTestSupport.runOnFx(pane::refresh);
        Await.until(
                () -> onFx(() -> pane.tree().getRoot().getChildren().size() == entries + 1), "the new file is listed");
        FxTestSupport.runOnFx(() -> {
            assertEquals(2, changes.get(), "a refresh that finds a new file is one change too");
            assertSame(picked, pane.tree().getSelectionModel().getSelectedItem(), "the selected row stays");
            assertEquals(picked.getValue(), pane.viewing(), "and the viewer with it");
            assertEquals(
                    one.resolve("a-new.txt"),
                    pane.tree().getRoot().getChildren().getFirst().getValue());
        });
    }

    /** T8: a few rows in or out change one by one; a first listing, many changes or a new order set the rows whole. */
    @Test
    void aRefreshChangesAFewRowsOneByOneAndElseSetsThemWhole() {
        List<TreeItem<Path>> items = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            items.add(new TreeItem<>(one.resolve("f" + i)));
        }
        TreeItem<Path> a = items.get(0);
        TreeItem<Path> b = items.get(1);
        TreeItem<Path> c = items.get(2);
        TreeItem<Path> d = new TreeItem<>(one.resolve("d"));
        assertTrue(AdeFilesPane.few(List.of(a, b, c), List.of(a, c, d), identity(List.of(a, c, d))), "one out, one in");
        assertTrue(AdeFilesPane.few(List.of(a, b, c), List.of(a), identity(List.of(a))), "the last rows go");
        assertFalse(AdeFilesPane.few(List.of(), List.of(a), identity(List.of(a))), "a first listing");
        assertFalse(
                AdeFilesPane.few(List.of(a, b), List.of(b, a), identity(List.of(a, b))), "the rows that stay moved");
        assertFalse(AdeFilesPane.few(List.of(a), items, identity(items)), "39 new rows");
    }

    private static Set<TreeItem<Path>> identity(List<TreeItem<Path>> items) {
        Set<TreeItem<Path>> set = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        set.addAll(items);
        return set;
    }

    @Test
    void theViewerSaysWhyAFileIsNotShown() throws IOException {
        Path binary = Files.write(tmp.resolve("x.bin"), new byte[] {0, 1, 2, 0, 0, 3});
        assertEquals(new AdeFilesPane.Shown(tr("ade.filesPane.binary"), null), AdeFilesPane.readShown(binary));
        assertEquals(
                new AdeFilesPane.Shown(tr("ade.filesPane.gone"), null),
                AdeFilesPane.readShown(tmp.resolve("missing.txt")));
        Path big = Files.write(tmp.resolve("big.txt"), new byte[AdeFilesPane.MAX_VIEW_BYTES + 1]);
        assertEquals(
                new AdeFilesPane.Shown(tr("ade.filesPane.tooLarge", AdeFilesPane.MAX_VIEW_BYTES / 1024), null),
                AdeFilesPane.readShown(big),
                "a sentence of why is never coloured as the file's language");
    }

    /**
     * adl 2026-12-11: the Files pane showed bare names and its viewer plain text. Each row now carries the Project
     * tree's glyph for its type (a folder its folder glyph), and the viewer colours the file with the editor's grammar.
     */
    @Test
    void theFilesPaneShowsFileGlyphsAndColoursTheViewer() throws Exception {
        Path src = Files.createDirectories(one.resolve("src"));
        Path a = Files.writeString(src.resolve("A.java"), "class A {\n  int x = 1; // one\n}\n");
        Files.writeString(one.resolve("pom.xml"), "<project/>\n");
        Path notes = Files.writeString(one.resolve("notes.txt"), "plain words\n");
        AdePanes panes = FxTestSupport.callOnFx(() -> {
            AdePanes p = panes();
            p.follow(new TranscriptModel(), one);
            p.show("files");
            return p;
        });
        AdeFilesPane pane = FxTestSupport.callOnFx(() -> (AdeFilesPane) panes.pane("files"));
        Await.until(() -> onFx(() -> pane.tree().getRoot().getChildren().size() == 3), "the folder listed");
        Await.until(
                () -> onFx(() -> {
                    pane.tree().layout();
                    return glyphOf(pane.tree(), "pom.xml") != null && glyphOf(pane.tree(), "src") != null;
                }),
                "the rows drawn");
        FxTestSupport.runOnFx(() -> {
            Node pom = Objects.requireNonNull(glyphOf(pane.tree(), "pom.xml"));
            assertTrue(pom.getStyleClass().contains("ade-file-icon"), "a file wears its type's glyph");
            assertFalse(pom.lookupAll(".toolbar-icon").isEmpty(), "drawn as the Project tree draws it");
            Node folder = Objects.requireNonNull(glyphOf(pane.tree(), "src"));
            assertTrue(folder.getStyleClass().contains("ade-folder-icon"), "a folder its folder glyph");
            assertEquals(
                    FileIcons.iconKeyFor("pom.xml"),
                    AdeFilesPane.glyphKey("pom.xml", false),
                    "the glyph is the IDE's for the type");
            assertEquals("/", AdeFilesPane.glyphKey("src", true));
            assertTrue(
                    AdeFilesPane.glyphKey("notes.md.gpg", false).endsWith("+lock"),
                    "an encrypted file of a known type keeps the IDE's lock, so a reused cell redraws it");
            assertTrue(pane.viewer().getStyleClass().contains("editor-area"), "the editor theme's ground and ink");
            Objects.requireNonNull(child(pane.tree().getRoot(), "src")).setExpanded(true);
        });
        Await.until(() -> onFx(() -> pane.loaded(src) != null), "src listed");
        FxTestSupport.runOnFx(() ->
                pane.tree().getSelectionModel().select(child(Objects.requireNonNull(pane.loaded(src)), "A.java")));
        Await.until(() -> onFx(() -> pane.viewerText().startsWith("class A")), "the viewer shows the file");
        FxTestSupport.runOnFx(() -> {
            assertEquals(a, pane.viewing());
            String text = pane.viewerText();
            assertTrue(
                    pane.viewer().getStyleAtPosition(text.indexOf("class") + 1).contains("keyword"),
                    "Java's keyword in the editor's token class: "
                            + pane.viewer().getStyleAtPosition(1));
            assertTrue(
                    pane.viewer().getStyleAtPosition(text.indexOf("// one") + 2).contains("comment"),
                    "and its comment");
            pane.tree().getSelectionModel().select(child(pane.tree().getRoot(), "notes.txt"));
        });
        Await.until(() -> onFx(() -> pane.viewerText().startsWith("plain")), "a plain text file");
        FxTestSupport.runOnFx(() -> {
            assertEquals(notes, pane.viewing());
            pane.filterField().setText("A.java");
            pane.applyFilter();
        });
        Await.until(() -> onFx(() -> pane.matches().getItems().size() == 1), "the match");
        Await.until(
                () -> onFx(() -> {
                    pane.matches().layout();
                    return pane.matches().lookupAll(".list-cell").stream()
                            .anyMatch(c -> c instanceof javafx.scene.control.ListCell<?> cell
                                    && cell.getGraphic() != null
                                    && cell.getGraphic().getStyleClass().contains("ade-file-icon"));
                }),
                "a match wears its glyph too");
    }

    /**
     * A file past {@link AdeFilesPane#COLOUR_BEFORE_SHOWN} is shown at once and coloured after (its tokens take a few
     * hundred ms on the panes' one I/O thread); another file starts at its top, not at the caret the last one had.
     */
    @Test
    void aBigFileIsShownThenColouredAndAnotherFileStartsAtItsTop() throws Exception {
        StringBuilder code = new StringBuilder("class Big {\n");
        while (code.length() <= AdeFilesPane.COLOUR_BEFORE_SHOWN) {
            code.append("    int field").append(code.length()).append(" = 1; // note\n");
        }
        code.append("}\n");
        Files.writeString(one.resolve("Big.java"), code.toString());
        Files.writeString(one.resolve("Small.java"), "class Small {}\n");
        AdePanes panes = FxTestSupport.callOnFx(() -> {
            AdePanes p = panes();
            p.follow(new TranscriptModel(), one);
            p.show("files");
            return p;
        });
        AdeFilesPane pane = FxTestSupport.callOnFx(() -> (AdeFilesPane) panes.pane("files"));
        Await.until(() -> onFx(() -> pane.tree().getRoot().getChildren().size() == 2), "the folder listed");
        FxTestSupport.runOnFx(
                () -> pane.tree().getSelectionModel().select(child(pane.tree().getRoot(), "Big.java")));
        Await.until(() -> onFx(() -> pane.viewerText().startsWith("class Big")), "the big file shown");
        Await.until(
                () -> onFx(() -> pane.viewer().getStyleAtPosition(2).contains("keyword")),
                "and coloured once its tokens come");
        FxTestSupport.runOnFx(() -> {
            pane.viewer().moveTo(pane.viewerText().length() - 3);
            pane.tree().getSelectionModel().select(child(pane.tree().getRoot(), "Small.java"));
        });
        Await.until(() -> onFx(() -> pane.viewerText().startsWith("class Small")), "the next file");
        FxTestSupport.runOnFx(() -> assertEquals(0, pane.viewer().getCaretPosition(), "another file: its top"));
    }

    @Test
    void theViewersColoursStopAtTheCapAndAtAnUnknownLanguage() {
        Path java = tmp.resolve("A.java");
        assertNotNull(AdeFilesPane.colours(java, "class A {}\n"), "a known language is coloured");
        assertNull(AdeFilesPane.colours(tmp.resolve("x.unknown-type"), "words\n"), "no grammar: plain");
        assertNull(AdeFilesPane.colours(java, ""), "nothing to colour");
        assertNull(
                AdeFilesPane.colours(java, "x".repeat(AdeFilesPane.MAX_HIGHLIGHT_CHARS + 1)),
                "past the cap: plain, so a big file costs no tokenizing");
    }

    /** The glyph of the tree row named {@code name}: the first child of the cell's graphic, or null. */
    private static @Nullable Node glyphOf(javafx.scene.control.TreeView<Path> tree, String name) {
        for (Node n : tree.lookupAll(".tree-cell")) {
            if (n instanceof javafx.scene.control.TreeCell<?> cell
                    && name.equals(cell.getText())
                    && cell.getGraphic() instanceof javafx.scene.Parent g
                    && !g.getChildrenUnmodifiable().isEmpty()) {
                return g.getChildrenUnmodifiable().getFirst();
            }
        }
        return null;
    }

    // --- Run / Test ------------------------------------------------------------------------------------------------

    /**
     * ADE re-check 2026-12-11, F5: "No test run in this folder yet." kept the bold of a run's result line and read as a
     * third heading under Running and Last test run. With no run it is plain text.
     */
    @Test
    void theRunTestPanesNoRunTextIsNotBoldLikeARunsResult() throws Exception {
        TranscriptModel chat = new TranscriptModel();
        AdePanes panes = FxTestSupport.callOnFx(() -> {
            AdePanes p = new AdePanes(new KeymapManager(), host);
            Stage stage = new Stage();
            Scene scene = new Scene(p.view(), 400, 400);
            scene.getStylesheets()
                    .addAll(
                            AdeRunTestPane.class
                                    .getResource("/com/editora/styles/ui-font.css")
                                    .toExternalForm(),
                            AdeRunTestPane.class
                                    .getResource("/com/editora/styles/app.css")
                                    .toExternalForm(),
                            AdeRunTestPane.class.getResource(AdeChrome.ADE_CSS).toExternalForm());
            stage.setScene(scene);
            stage.show();
            stages.add(stage);
            p.follow(chat, one);
            p.show("runTest");
            return p;
        });
        FxTestSupport.runOnFx(() -> {
            AdeRunTestPane pane = (AdeRunTestPane) panes.pane("runTest");
            pane.view().applyCss();
            javafx.scene.control.Label summary =
                    (javafx.scene.control.Label) pane.view().lookup(".ade-run-summary");
            assertEquals(tr("ade.runTestPane.none"), summary.getText());
            assertFalse(
                    summary.getFont()
                            .getStyle()
                            .toLowerCase(java.util.Locale.ROOT)
                            .contains("bold"),
                    "plain, not bold: " + summary.getFont());
            assertTrue(
                    summary.getStyleClass().contains("ade-run-none"),
                    summary.getStyleClass().toString());
        });
    }

    @Test
    void theRunTestPaneShowsTheAgentsRunLiveAndOpensTheIdesTestResults() throws Exception {
        Files.writeString(one.resolve("go.mod"), "module ex\n");
        TranscriptModel chat = new TranscriptModel();
        host.ideWindows.add(two);
        AdePanes panes = FxTestSupport.callOnFx(() -> {
            AdePanes p = panes();
            p.stripe(id -> {});
            p.follow(chat, one);
            p.show("runTest");
            return p;
        });
        AdeRunTestPane pane = FxTestSupport.callOnFx(() -> (AdeRunTestPane) panes.pane("runTest"));
        javafx.scene.control.ProgressIndicator badge =
                FxTestSupport.callOnFx(() -> Objects.requireNonNull(panes.badge("runTest")));
        ProjectServices services = host.services(one);
        FxTestSupport.runOnFx(() -> {
            assertEquals(tr("ade.runTestPane.none"), pane.summaryText(), "no run yet");
            // M6 smoke S10: "The run reported no tests." under "No test run in this folder yet." said it twice.
            assertEquals("", pane.placeholderText(), "no run yet: the summary alone says so");
            assertFalse(badge.isVisible(), "nothing under way");
            assertEquals("", pane.noteText(), "no IDE window on the folder");
            assertEquals(1, services.testWatcherCount(), "the pane on screen watches the folder's runs");
            assertEquals(1, host.registry.leaseCount(one), "and holds a lease on its services");
            // The agent's run_tests, through the folder's windowless runs.
            assertNull(services.tests().run(null, 0, false));
        });
        BuildService.Listener build = Objects.requireNonNull(host.build);
        Await.until(
                () -> onFx(() -> pane.summaryText().startsWith("◐ " + tr("ade.runTestPane.state.running"))),
                "the run shows as it starts");
        FxTestSupport.runOnFx(() -> {
            build.onOutput("{\"Action\":\"run\",\"Package\":\"ex\",\"Test\":\"TestGreet\"}", false);
            build.onOutput("{\"Action\":\"pass\",\"Package\":\"ex\",\"Test\":\"TestGreet\",\"Elapsed\":0.01}", false);
            build.onOutput("{\"Action\":\"run\",\"Package\":\"ex\",\"Test\":\"TestShout\"}", false);
        });
        Await.until(() -> onFx(() -> pane.rows().size() == 2), "results show live, before the run ends");
        FxTestSupport.runOnFx(() -> assertTrue(badge.isVisible(), "the stripe badges the run under way (TABS-22)"));
        FxTestSupport.runOnFx(() -> {
            build.onOutput(
                    "{\"Action\":\"output\",\"Package\":\"ex\",\"Test\":\"TestShout\",\"Output\":\"want HI\\n\"}",
                    false);
            build.onOutput("{\"Action\":\"fail\",\"Package\":\"ex\",\"Test\":\"TestShout\",\"Elapsed\":0.02}", false);
            build.onExit(1);
        });
        Await.until(() -> onFx(() -> pane.summaryText().startsWith("✖")), "the run ended failed");
        FxTestSupport.runOnFx(() -> {
            assertFalse(badge.isVisible(), "the run ended: no badge");
            assertEquals(
                    tr( // the catalog's pattern, not a glyph glued on in code (UI/UX review 2026-12-11, W15)
                            "ade.runTestPane.shown",
                            "✖",
                            tr(
                                    "ade.runTestPane.summary",
                                    tr("ade.runTestPane.state.failed"),
                                    tr("ade.runTestPane.counts", 1, 1, 0))),
                    pane.summaryText(),
                    "how it went, in a glyph and in words");
            List<AdeRunTestPane.Row> rows = pane.rows();
            assertEquals(com.editora.test.TestStatus.FAILED, rows.getFirst().status(), "failures first");
            assertTrue(rows.getFirst().name().contains("TestShout"), rows.toString());
            pane.list().getSelectionModel().select(0);
            assertTrue(pane.detailText().contains("want HI"), "the failure's output under the list");
            pane.openSelected();
            assertEquals(List.of("tool one testResults"), host.opened, "no source named: the IDE's Test Results");
            assertTrue(pane.copySelected());

            panes.show("plan");
            assertEquals(0, services.testWatcherCount(), "hidden: no watcher");
            assertEquals(0, host.registry.leaseCount(one), "and no lease");
            panes.show("runTest");
            assertEquals(1, services.testWatcherCount());
            panes.follow(chat, two);
            assertEquals(0, services.testWatcherCount(), "another folder: the first one's runs are let go");
            assertEquals(0, host.registry.leaseCount(one));
            assertEquals(tr("ade.runTestPane.none"), pane.summaryText());
            assertEquals(tr("ade.runTestPane.ideNote"), pane.noteText(), "an IDE window runs that folder's tests");
        });
    }

    /**
     * ADE UI/UX review 2026-12-11, W24: the Run pane has Run Tests, which runs the folder's tests and says why when it
     * cannot, and Ask the Agent on a failed test, which drafts a prompt with the test and its failure. V9: no run, no
     * empty list.
     */
    @Test
    void runTestsRunsTheFolderAndAskTheAgentDraftsAFailedTestsPrompt() throws Exception {
        Files.writeString(one.resolve("go.mod"), "module ex\n");
        TranscriptModel chat = new TranscriptModel();
        List<String> drafted = new ArrayList<>();
        AdePanes panes = FxTestSupport.callOnFx(() -> {
            AdePanes p = panes();
            p.setAskAgent(drafted::add);
            p.follow(chat, one);
            p.show("runTest");
            return p;
        });
        AdeRunTestPane pane = FxTestSupport.callOnFx(() -> (AdeRunTestPane) panes.pane("runTest"));
        FxTestSupport.runOnFx(() -> {
            assertFalse(pane.list().isVisible() || pane.list().isManaged(), "V9: no run, no empty list");
            assertFalse(pane.askAgent(), "no failed test: nothing to ask");
            assertTrue(drafted.isEmpty());
            // P7: with no run yet, Run Tests is the empty pane's next action, and the heading's own waits for a run.
            assertFalse(pane.runTestsButton().isVisible());
            Button next = pane.nextActions().getFirst();
            assertTrue(next.isVisible());
            assertEquals(tr("ade.runTestPane.runTests"), next.getText());
            next.fire();
        });
        BuildService.Listener build = Objects.requireNonNull(host.build, "Run Tests started the folder's run");
        FxTestSupport.runOnFx(() -> {
            build.onOutput("{\"Action\":\"run\",\"Package\":\"ex\",\"Test\":\"TestShout\"}", false);
            build.onOutput(
                    "{\"Action\":\"output\",\"Package\":\"ex\",\"Test\":\"TestShout\",\"Output\":\"want HI\\n\"}",
                    false);
            build.onOutput("{\"Action\":\"fail\",\"Package\":\"ex\",\"Test\":\"TestShout\",\"Elapsed\":0.02}", false);
            build.onExit(1);
        });
        Await.until(() -> onFx(() -> pane.summaryText().startsWith("✖")), "the run ended failed");
        FxTestSupport.runOnFx(() -> {
            assertFalse(pane.runTestsButton().isDisabled(), "the run ended: it can run again");
            assertTrue(pane.list().isVisible());
            assertFalse(pane.askButton().isVisible(), "no row selected: no failure shown to ask about");
            pane.list().getSelectionModel().select(0);
            assertTrue(pane.askButton().isVisible(), "a failed test's detail has Ask the Agent");
            pane.askButton().fire();
            assertEquals(1, drafted.size());
            AdeRunTestPane.Row row = pane.rows().getFirst();
            String prompt = drafted.getFirst();
            assertTrue(
                    prompt.startsWith(tr("ade.ask.testPrompt", row.name()))
                            || prompt.startsWith(
                                    tr("ade.ask.testAtPrompt", row.name(), "x").split("x")[0]),
                    prompt);
            assertTrue(prompt.contains("want HI"), "the failure's output goes with it: " + prompt);

            panes.follow(chat, two); // no build there
            pane.runTestsButton().fire();
        });
        Await.until(() -> onFx(() -> !pane.runNoteText().isEmpty()), "why it could not run");
    }

    /**
     * ADE review round 2, K2: a run heard for the new folder joined a refresh still queued for the old one, which was
     * then dropped as stale, so the pane said "No test run" over a run under way until the next change.
     */
    @Test
    void aRefreshQueuedForTheOldFolderDrawsTheNewFoldersRun() throws Exception {
        Files.writeString(two.resolve("go.mod"), "module ex\n");
        TranscriptModel chat = new TranscriptModel();
        AdePanes panes = FxTestSupport.callOnFx(() -> {
            AdePanes p = panes();
            p.follow(chat, one);
            p.show("runTest");
            return p;
        });
        AdeRunTestPane pane = FxTestSupport.callOnFx(() -> (AdeRunTestPane) panes.pane("runTest"));
        ProjectServices services = host.services(two);
        FxTestSupport.runOnFx(() -> {
            pane.refreshSoon(); // a change of the first folder, not drawn yet
            panes.follow(chat, two);
            assertEquals(tr("ade.runTestPane.none"), pane.summaryText());
            assertNull(services.tests().run(null, 0, false)); // the agent's run in the new folder joins that refresh
            assertTrue(pane.refreshQueued());
        });
        Await.until(
                () -> onFx(() -> pane.summaryText().startsWith("◐ " + tr("ade.runTestPane.state.running"))),
                "the run under way shows");
    }

    /**
     * ADE review 2026-12-10, T13: a run under way was rebuilt and redrawn whole every pulse (up to 1,000 rows). It is
     * drawn at most once per {@link AdeRunTestPane#THROTTLE}, a change heard sooner waits for the interval's end and
     * then shows, and a read that finds nothing changed draws nothing.
     */
    @Test
    void aRunUnderWayIsDrawnOncePerIntervalAndNotAgainWhenNothingChanged() throws Exception {
        Files.writeString(one.resolve("go.mod"), "module ex\n");
        TranscriptModel chat = new TranscriptModel();
        AdePanes panes = FxTestSupport.callOnFx(() -> {
            AdePanes p = panes();
            p.follow(chat, one);
            p.show("runTest");
            return p;
        });
        AdeRunTestPane pane = FxTestSupport.callOnFx(() -> (AdeRunTestPane) panes.pane("runTest"));
        ProjectServices services = host.services(one);
        long[] now = {System.nanoTime() + 1_000_000_000L};
        FxTestSupport.runOnFx(() -> {
            pane.clock(() -> now[0]);
            assertNull(services.tests().run(null, 0, false));
        });
        BuildService.Listener build = Objects.requireNonNull(host.build);
        Await.until(() -> onFx(() -> pane.summaryText().startsWith("◐")), "the run's start is drawn at once");
        int drawn = FxTestSupport.callOnFx(pane::draws);
        for (int batch = 0; batch < 3; batch++) {
            int b = batch;
            FxTestSupport.runOnFx(() -> {
                for (int i = 0; i < 5; i++) {
                    String test = "Test" + b + "x" + i;
                    build.onOutput("{\"Action\":\"run\",\"Package\":\"ex\",\"Test\":\"" + test + "\"}", false);
                    build.onOutput(
                            "{\"Action\":\"pass\",\"Package\":\"ex\",\"Test\":\"" + test + "\",\"Elapsed\":0.01}",
                            false);
                }
            });
            Await.until(() -> onFx(pane::drawWaiting), "the change waits for the interval's end");
            FxTestSupport.runOnFx(() -> {
                assertEquals(drawn, pane.draws(), "within the interval nothing is drawn");
                assertTrue(pane.rows().isEmpty());
            });
        }
        FxTestSupport.runOnFx(() -> now[0] += AdeRunTestPane.THROTTLE.toNanos() + 1);
        Await.until(() -> onFx(() -> pane.rows().size() == 15), "the interval ends: the run as it is then");
        FxTestSupport.runOnFx(() -> {
            assertEquals(drawn + 1, pane.draws(), "three batches, one draw");
            assertFalse(pane.drawWaiting());
            now[0] += AdeRunTestPane.THROTTLE.toNanos() * 4;
            pane.refresh();
            assertEquals(drawn + 1, pane.draws(), "nothing changed: nothing drawn");
            build.onExit(0);
        });
        FxTestSupport.runOnFx(() -> now[0] += AdeRunTestPane.THROTTLE.toNanos() * 4);
        Await.until(() -> onFx(() -> pane.summaryText().startsWith("✔")), "the run's end shows");
    }

    @Test
    void aTestsSourceResolvesAgainstTheFolder() {
        AdeRunTestPane.Row row =
                new AdeRunTestPane.Row("A.b", com.editora.test.TestStatus.FAILED, 1, null, null, "src/a_test.go", 7);
        assertEquals(one.resolve("src/a_test.go"), AdeRunTestPane.sourceOf(row, one));
        assertNull(AdeRunTestPane.sourceOf(
                new AdeRunTestPane.Row("A.b", com.editora.test.TestStatus.FAILED, 1, null, null, null, 0), one));
    }

    @Test
    void theRunTestPanesKeysAndMouseOpenATestAndAPassingRunSaysSo() throws Exception {
        Files.writeString(one.resolve("go.mod"), "module ex\n");
        TranscriptModel chat = new TranscriptModel();
        AdePanes panes = FxTestSupport.callOnFx(() -> {
            AdePanes p = panes();
            p.follow(chat, one);
            p.show("runTest");
            return p;
        });
        AdeRunTestPane pane = FxTestSupport.callOnFx(() -> (AdeRunTestPane) panes.pane("runTest"));
        ProjectServices services = host.services(one);
        FxTestSupport.runOnFx(() -> assertNull(services.tests().run(null, 0, false)));
        BuildService.Listener build = Objects.requireNonNull(host.build);
        FxTestSupport.runOnFx(() -> {
            build.onOutput("{\"Action\":\"run\",\"Package\":\"ex\",\"Test\":\"TestA\"}", false);
            build.onOutput("{\"Action\":\"pass\",\"Package\":\"ex\",\"Test\":\"TestA\",\"Elapsed\":0.01}", false);
            build.onOutput("{\"Action\":\"run\",\"Package\":\"ex\",\"Test\":\"TestB\"}", false);
        });
        Await.until(() -> onFx(() -> pane.rows().size() == 2), "two rows");
        FxTestSupport.runOnFx(() -> {
            pane.focus();
            assertSame(pane.list(), pane.list().getScene().getFocusOwner(), "focus goes to the list");
            assertEquals(0, pane.list().getSelectionModel().getSelectedIndex(), "with its first row selected");
            pane.list().getSelectionModel().select(1);
            build.onOutput("{\"Action\":\"pass\",\"Package\":\"ex\",\"Test\":\"TestB\",\"Elapsed\":0.01}", false);
            build.onExit(0);
        });
        Await.until(() -> onFx(() -> pane.summaryText().startsWith("✔")), "the run passed");
        FxTestSupport.runOnFx(() -> {
            assertEquals(
                    tr(
                            "ade.runTestPane.shown",
                            "✔",
                            tr(
                                    "ade.runTestPane.summary",
                                    tr("ade.runTestPane.state.passed"),
                                    tr("ade.runTestPane.counts", 2, 0, 0))),
                    pane.summaryText());
            AdeRunTestPane.Row selected = pane.list().getSelectionModel().getSelectedItem();
            assertNotNull(selected, "a refresh keeps the selected test");
            Event.fireEvent(
                    pane.list(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
            Event.fireEvent(pane.list(), doubleClick());
            assertEquals(
                    List.of("tool one testResults", "tool one testResults"), host.opened, "Enter and a double-click");
            pane.list().getSelectionModel().clearSelection();
            assertFalse(pane.copySelected(), "nothing selected: nothing copied");
        });
    }

    private static javafx.scene.input.MouseEvent doubleClick() {
        return new javafx.scene.input.MouseEvent(
                javafx.scene.input.MouseEvent.MOUSE_CLICKED,
                0,
                0,
                0,
                0,
                javafx.scene.input.MouseButton.PRIMARY,
                2,
                false,
                false,
                false,
                false,
                true,
                false,
                false,
                false,
                false,
                false,
                null);
    }

    @Test
    void aChatsContextReachesTheFolderPanesWithItsFolderNormalized() throws Exception {
        Files.writeString(one.resolve("A.java"), "class A {}\n");
        TranscriptModel chat = new TranscriptModel();
        FxTestSupport.runOnFx(() -> {
            AdePanes panes = panes();
            panes.show("files");
            panes.followChat(new AdePane.Context(chat, one.resolve("src/.."), null, null));
            AdeFilesPane pane = (AdeFilesPane) panes.pane("files");
            assertEquals(one.toAbsolutePath().normalize(), panes.folder(), "the context's folder, normalized");
            assertEquals(one.toAbsolutePath().normalize(), pane.folder, "reaches the folder pane");
            assertEquals(1, chat.viewCount(), "with its transcript");
            panes.follow(chat);
            assertEquals(
                    one.toAbsolutePath().normalize(), panes.folder(), "the same chat by its transcript alone keeps it");
            panes.followChat(null);
            assertNull(pane.folder);
            assertEquals(0, chat.viewCount());
        });
    }

    @Test
    void aPaneShownAndFocusedInOneEventTakesTheFocus() throws Exception {
        Files.writeString(one.resolve("A.java"), "class A {}\n");
        TranscriptModel chat = new TranscriptModel();
        FxTestSupport.runOnFx(() -> {
            AdePanes panes = panes();
            panes.follow(chat, one);
            // tool.adeFiles shows the pane and focuses it in the same event, before a pulse makes the skins.
            panes.show("files");
            panes.focus();
            AdeFilesPane pane = (AdeFilesPane) panes.pane("files");
            assertSame(
                    pane.tree(), panes.view().getScene().getFocusOwner(), "the tree inside the split takes the focus");
        });
    }

    @Test
    void theFilesPanesKeysAndMouseToggleFoldersAndOpenFiles() throws Exception {
        Path src = Files.createDirectories(one.resolve("src"));
        Path a = Files.writeString(src.resolve("A.java"), "class A {}\n");
        Path gone = Files.writeString(one.resolve("gone.txt"), "x\n");
        TranscriptModel chat = new TranscriptModel();
        AdePanes panes = FxTestSupport.callOnFx(() -> {
            AdePanes p = panes();
            p.follow(chat, one);
            p.show("files");
            return p;
        });
        AdeFilesPane pane = FxTestSupport.callOnFx(() -> (AdeFilesPane) panes.pane("files"));
        Await.until(() -> onFx(() -> child(pane.tree().getRoot(), "gone.txt") != null), "the folder is listed");
        FxTestSupport.runOnFx(() -> {
            TreeItem<Path> srcItem = Objects.requireNonNull(child(pane.tree().getRoot(), "src"));
            pane.tree().getSelectionModel().select(srcItem);
            KeyEvent enter = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false);
            Event.fireEvent(pane.tree(), enter);
            assertTrue(srcItem.isExpanded(), "Enter on a folder opens it");
            Event.fireEvent(pane.tree(), enter.copyFor(pane.tree(), pane.tree()));
            assertFalse(srcItem.isExpanded(), "and closes it");
            Event.fireEvent(pane.tree(), doubleClick());
            assertEquals(List.of(), host.opened, "a double-click on a folder opens nothing in the IDE");
            srcItem.setExpanded(true);
        });
        Await.until(
                () -> onFx(() -> pane.loaded(src) != null
                        && !pane.loaded(src).getChildren().isEmpty()),
                "src");
        FxTestSupport.runOnFx(() -> {
            pane.tree().getSelectionModel().select(child(Objects.requireNonNull(pane.loaded(src)), "A.java"));
            Event.fireEvent(pane.tree(), doubleClick());
            pane.openInIde();
            assertEquals(
                    List.of("file one src/A.java:1", "file one src/A.java:1"),
                    host.opened,
                    "a double-click and" + " Open in IDE open the file selected");
            assertTrue(pane.copySelected());
            assertEquals(a, pane.viewing());
        });
        Files.delete(gone);
        FxTestSupport.runOnFx(pane::refresh);
        Await.until(
                () -> onFx(() -> child(pane.tree().getRoot(), "gone.txt") == null), "a deleted file leaves on refresh");
        FxTestSupport.runOnFx(() -> {
            panes.follow(null, null);
            pane.openInIde();
            pane.openSelected();
            assertEquals(2, host.opened.size(), "no folder: nothing to open");
        });
    }

    @Test
    void theNoHostDoesNothing() throws Exception {
        AdePaneHost none = AdePaneHost.NONE;
        assertNull(none.lease(one));
        none.openInIde(one, one.resolve("A.java"), 1);
        none.showInIde(one, AdePaneHost.TERMINAL);
        none.openUrl("https://example.com");
        assertFalse(none.ideWindowOn(one));
        assertTrue(none.liveFolders().isEmpty());
        assertTrue(none.confirmClose("t", List.of()), "nothing asks: a tab closes");
        assertNotNull(none.terminalConfig());
        assertNotNull(none.terminalPalette());
        List<String> ran = new ArrayList<>();
        none.io().execute(() -> ran.add("ran"));
        assertEquals(List.of("ran"), ran);
        assertThrows(IOException.class, () -> none.shells().open(one, "").open(80, 24));
    }

    // --- Problems --------------------------------------------------------------------------------------------------

    private static LspDiagnostic diagnostic(int line, LspDiagnostic.Severity severity, String message) {
        return new LspDiagnostic(line, 0, line, 1, severity, message, "", "test");
    }

    @Test
    void theProblemsPaneListsTheTouchedFilesDiagnosticsLiveAndOpensTheLine() throws Exception {
        Path a = Files.writeString(one.resolve("A.java"), "class A {}\n");
        Path b = Files.writeString(one.resolve("B.java"), "class B {}\n");
        Path c = Files.writeString(one.resolve("C.java"), "class C {}\n");
        TranscriptModel chat = new TranscriptModel();
        chat.add(edit(a));
        ProjectServices services = host.services(one);
        services.diagnostics().accept(a, List.of(diagnostic(2, LspDiagnostic.Severity.WARNING, "unused x")));
        services.diagnostics().accept(b, List.of(diagnostic(0, LspDiagnostic.Severity.ERROR, "not ours")));
        AdePanes panes = FxTestSupport.callOnFx(() -> {
            AdePanes p = panes();
            p.follow(chat, one);
            p.show("problems");
            return p;
        });
        AdeProblemsPane pane = FxTestSupport.callOnFx(() -> (AdeProblemsPane) panes.pane("problems"));
        FxTestSupport.runOnFx(() -> {
            assertEquals(1, pane.rows().size(), "only the files the chat touched");
            assertEquals(a, pane.rows().getFirst().file());
            // No language server runs here (tests): the problems' own source says who found them (W25).
            assertEquals(tr("ade.problemsPane.summaryBy", 0, 1, 0, 1, "test"), pane.summaryText());
            assertEquals(
                    tr("ade.problemsPane.row", tr("ade.problemsPane.severity.warning"), "A.java", 3, "unused x"),
                    pane.spoken(pane.rows().getFirst()),
                    "a row in words: severity, file, line");
            assertEquals(1, services.diagnostics().watcherCount());

            chat.add(edit(c)); // the agent touches another file
            services.diagnostics().accept(c, List.of(diagnostic(4, LspDiagnostic.Severity.ERROR, "boom")));
        });
        Await.until(() -> onFx(() -> pane.rows().size() == 2), "the new file's problem shows live");
        FxTestSupport.runOnFx(() -> {
            assertEquals(c, pane.rows().getFirst().file(), "errors first");
            assertEquals("✖", AdeProblemsPane.glyph(LspDiagnostic.Severity.ERROR));
            assertEquals("⚠", AdeProblemsPane.glyph(LspDiagnostic.Severity.WARNING));
            pane.focus();
            Event.fireEvent(
                    pane.list(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
            assertEquals(List.of("file one C.java:5"), host.opened, "Enter: the file at the line, in the IDE");
            pane.openInIde();
            assertEquals("tool one problems", host.opened.getLast());

            panes.show(null);
            assertEquals(0, services.diagnostics().watcherCount(), "hidden: no watcher");
            assertEquals(0, chat.viewCount(), "no transcript listener");
            assertEquals(0, host.registry.leaseCount(one), "no lease");
        });
        // A report while hidden does no work: nothing is queued for the pane.
        services.diagnostics().accept(a, List.of());
        FxTestSupport.runOnFx(() -> {
            assertFalse(pane.refreshQueued(), "a hidden pane queued nothing for the report");
            panes.show("problems");
            assertEquals(1, pane.rows().size(), "shown again, it reads what changed");
        });
    }

    /**
     * ADE review round 2, L4: each refresh, every pulse while reports came, read the real path of every touched file
     * on the FX thread. The keys are worked out once per folder followed; a file not made yet is read again until it
     * is, and its problems then show.
     */
    @Test
    void theProblemsPaneWorksOutEachTouchedFilesKeyOnce() throws Exception {
        Path a = Files.writeString(one.resolve("A.java"), "class A {}\n");
        Path b = Files.writeString(one.resolve("B.java"), "class B {}\n");
        Path later = one.resolve("sub/C.java");
        TranscriptModel chat = new TranscriptModel();
        chat.add(edit(a));
        chat.add(edit(b));
        chat.add(edit(later));
        ProjectServices services = host.services(one);
        services.diagnostics().accept(a, List.of(diagnostic(0, LspDiagnostic.Severity.ERROR, "a")));
        AdePanes panes = FxTestSupport.callOnFx(() -> {
            AdePanes p = panes();
            p.follow(chat, one);
            p.show("problems");
            return p;
        });
        AdeProblemsPane pane = FxTestSupport.callOnFx(() -> (AdeProblemsPane) panes.pane("problems"));
        FxTestSupport.runOnFx(() -> {
            int first = pane.keyReads();
            assertEquals(3, first, "each touched file's key, once");
            for (int i = 0; i < 5; i++) {
                pane.refresh();
            }
            assertEquals(first + 5, pane.keyReads(), "only the file not made yet is read again");
            assertEquals(1, pane.rows().size());
        });
        Files.createDirectories(later.getParent());
        Files.writeString(later, "class C {}\n");
        services.diagnostics().accept(later, List.of(diagnostic(1, LspDiagnostic.Severity.ERROR, "c")));
        Await.until(() -> onFx(() -> pane.rows().size() == 2), "the new file's problem shows");
        FxTestSupport.runOnFx(() -> {
            int now = pane.keyReads();
            pane.refresh();
            assertEquals(now, pane.keyReads(), "every key known: no disk read");
            panes.follow(chat, two);
            panes.follow(chat, one);
            assertEquals(now + 6, pane.keyReads(), "each folder followed works the keys out again");
        });
    }

    @Test
    void theProblemsPaneSaysWhenTheChatChangedNothing() throws Exception {
        TranscriptModel chat = new TranscriptModel();
        FxTestSupport.runOnFx(() -> {
            AdePanes p = panes();
            p.follow(chat, one);
            p.show("problems");
            AdeProblemsPane pane = (AdeProblemsPane) Objects.requireNonNull(p.pane("problems"));
            assertEquals(tr("ade.problemsPane.noFiles"), pane.summaryText());
            assertTrue(pane.rows().isEmpty());

            // ADE review 2026-12-10, U14: a clean chat read "No problems in the files this chat changed (1)." over a
            // list that said "No problems." again. One sentence now.
            chat.add(edit(one.resolve("A.java")));
            pane.refresh();
            // ADE UI/UX review 2026-12-11, W25: with no language server for the file, "No problems" read as a clean
            // bill when nothing had looked. It says so now; with one, it names who checked.
            assertEquals(tr("ade.problemsPane.unchecked", 1), pane.summaryText());
            assertEquals("", ((javafx.scene.control.Label) pane.list().getPlaceholder()).getText());
            assertFalse(pane.list().isVisible() || pane.list().isManaged(), "V9: no problem, no empty list");
            assertFalse(pane.askButton().isVisible(), "nothing to ask about");
            pane.servers(services -> List.of("Eclipse JDT", "SonarLint"));
            pane.refresh();
            assertEquals(tr("ade.problemsPane.cleanBy", 1, "Eclipse JDT, SonarLint"), pane.summaryText());
        });
    }

    /** W25: who checked the files is the servers that run, else the sources the problems name, else nobody. */
    @Test
    void whoCheckedIsTheRunningServersElseTheProblemsSources() {
        Path a = one.resolve("A.java");
        List<AdeProblemsPane.Row> rows = List.of(
                new AdeProblemsPane.Row(a, diagnostic(0, LspDiagnostic.Severity.ERROR, "x")),
                new AdeProblemsPane.Row(a, new LspDiagnostic(1, 0, 1, 1, LspDiagnostic.Severity.ERROR, "y", "", " ")),
                new AdeProblemsPane.Row(a, diagnostic(2, LspDiagnostic.Severity.ERROR, "z")));
        assertEquals("test", AdeProblemsPane.checkedBy(List.of(), rows), "each source once, blanks left out");
        assertEquals("jdtls", AdeProblemsPane.checkedBy(List.of("jdtls"), rows), "the servers running say it");
        assertEquals("", AdeProblemsPane.checkedBy(List.of(), List.of()));
        assertEquals(List.of(), AdeProblemsPane.serversOf(host.services(one)), "no language server started");
    }

    /**
     * ADE UI/UX review 2026-12-11, W24: Ask the Agent on a problem drafts a prompt with its severity, file, line and
     * message for the session's composer; nothing is sent, and with no session nothing is drafted.
     */
    @Test
    void askTheAgentDraftsAProblemsPromptWithItsFileAndLine() throws Exception {
        Path a = Files.createDirectories(one.resolve("src")).resolve("A.java");
        Files.writeString(a, "class A {}\n");
        TranscriptModel chat = new TranscriptModel();
        chat.add(edit(a));
        ProjectServices services = host.services(one);
        services.diagnostics().accept(a, List.of(diagnostic(6, LspDiagnostic.Severity.ERROR, "cannot find x")));
        List<String> drafted = new ArrayList<>();
        AdePanes panes = FxTestSupport.callOnFx(() -> {
            AdePanes p = panes();
            p.setAskAgent(drafted::add);
            p.follow(chat, one);
            p.show("problems");
            return p;
        });
        FxTestSupport.runOnFx(() -> {
            AdeProblemsPane pane = (AdeProblemsPane) Objects.requireNonNull(panes.pane("problems"));
            assertTrue(pane.list().isVisible() && pane.askButton().isVisible());
            com.editora.command.CommandRegistry registry = new com.editora.command.CommandRegistry();
            panes.register(registry);
            registry.run(AdePanes.ASK_AGENT); // nothing selected: the first problem
            assertEquals(
                    List.of(AdeAskAgent.problem(
                            tr("ade.problemsPane.severity.error"), "src/A.java", 7, "cannot find x", "test")),
                    drafted);
            assertTrue(drafted.getFirst().contains("src/A.java:7")
                    && drafted.getFirst().contains("cannot find x"));
            pane.askButton().fire();
            assertEquals(2, drafted.size(), "the button under the list does the same");
            panes.follow((TranscriptModel) null, one);
            pane.askAgent();
            assertEquals(2, drafted.size(), "no session: nothing drafted");
        });
    }

    // --- the touched files ------------------------------------------------------------------------------------------

    @Test
    void touchedFilesComeFromWritingToolCallsAndTurnSummariesOnly() throws Exception {
        FxTestSupport.runOnFx(() -> {
            List<@Nullable Path> heard = new ArrayList<>();
            AdeTouchedFiles touched = new AdeTouchedFiles(heard::add);
            TranscriptModel chat = new TranscriptModel();
            chat.add(edit(one.resolve("a.txt")));
            chat.add(new TranscriptEvent.ToolCall(new AcpJson.ToolCall(
                    "r", "Read", "read", "completed", List.of(new AcpJson.Location("b.txt", 1)), "", null)));
            touched.follow(chat, one);
            assertEquals(Set.of(one.resolve("a.txt")), touched.files(), "a read touches nothing");
            assertTrue(heard.isEmpty(), "the replay is read in one go, with nothing heard per event");

            chat.add(new TranscriptEvent.ToolCall(new AcpJson.ToolCall(
                    "m", "Move", "move", "completed", List.of(new AcpJson.Location("sub/../c.txt", null)), "", null)));
            chat.add(new TranscriptEvent.TurnFiles(
                    1, List.of(new TranscriptEvent.FileChange(one.resolve("d.txt"), true, 3, 0))));
            assertEquals(
                    List.of(one.resolve("c.txt"), one.resolve("d.txt")), heard, "relative paths read in the folder");
            chat.add(new TranscriptEvent.Cleared());
            assertTrue(touched.files().isEmpty());
            assertNull(heard.getLast(), "a cleared chat is heard as null");
            touched.follow(null, null);
            assertEquals(0, chat.viewCount());
            assertNull(AdeTouchedFiles.resolve("rel.txt", null), "a relative path with no folder is none");
            assertNull(AdeTouchedFiles.resolve(" ", one));
        });
    }

    /**
     * ADE review 2026-12-10, U14: after Rewind to here put a file back, the Files pane still counted and marked it.
     * A file only rewound turns touched leaves the touched files; one an earlier turn touched too stays.
     */
    @Test
    void aFileOnlyRewoundTurnsTouchedIsNoLongerTouched() throws Exception {
        FxTestSupport.runOnFx(() -> {
            List<@Nullable Path> heard = new ArrayList<>();
            AdeTouchedFiles touched = new AdeTouchedFiles(heard::add);
            TranscriptModel chat = new TranscriptModel();
            chat.add(new TranscriptEvent.UserPrompt("one", null, false));
            chat.add(edit(one.resolve("a.txt")));
            chat.add(new TranscriptEvent.UserPrompt("two", null, false));
            chat.add(edit(one.resolve("a.txt")));
            chat.add(edit(one.resolve("b.txt")));
            touched.follow(chat, one);
            assertEquals(Set.of(one.resolve("a.txt"), one.resolve("b.txt")), touched.files());

            chat.add(new TranscriptEvent.Rewound(2, 2, "rewound"));
            assertEquals(Set.of(one.resolve("a.txt")), touched.files(), "turn 1 changed a.txt too: it stays");
            assertNull(heard.getLast(), "files leaving are heard as null");
            touched.follow(chat, one);
            assertEquals(Set.of(one.resolve("a.txt")), touched.files(), "the replay agrees");

            chat.add(new TranscriptEvent.Rewound(1, 1, "rewound"));
            assertTrue(touched.files().isEmpty());
            chat.add(new TranscriptEvent.UserPrompt("three", null, false));
            chat.add(edit(one.resolve("b.txt")));
            assertEquals(Set.of(one.resolve("b.txt")), touched.files(), "a later turn touches it again");
        });
    }

    /**
     * ADE review 2026-12-10, U14: the Files pane's head kept "Changed by the agent in this chat: 1" and the folder's dot
     * after the rewind, and the line was cut off ("(marked…") at the pane's width.
     */
    @Test
    void theFilesPaneDropsARewoundFilesMarksAndItsHeadIsNeverCutOff() throws Exception {
        Path src = Files.createDirectories(one.resolve("src"));
        Path a = Files.writeString(src.resolve("A.java"), "class A {}\n");
        TranscriptModel chat = new TranscriptModel();
        chat.add(new TranscriptEvent.UserPrompt("one", null, false));
        chat.add(edit(a));
        AdePanes panes = FxTestSupport.callOnFx(() -> {
            AdePanes p = new AdePanes(new KeymapManager(), host);
            Stage stage = new Stage();
            Scene scene = new Scene(p.view(), com.editora.config.AdeWindowState.MIN_PANE_WIDTH, 260);
            scene.getStylesheets()
                    .addAll(
                            AdeFilesPane.class
                                    .getResource("/com/editora/styles/ui-font.css")
                                    .toExternalForm(),
                            AdeFilesPane.class
                                    .getResource("/com/editora/styles/app.css")
                                    .toExternalForm(),
                            AdeFilesPane.class.getResource(AdeChrome.ADE_CSS).toExternalForm());
            stage.setScene(scene);
            stage.show();
            stages.add(stage);
            p.follow(chat, one);
            p.show("files");
            return p;
        });
        AdeFilesPane pane = FxTestSupport.callOnFx(() -> (AdeFilesPane) panes.pane("files"));
        Await.until(() -> onFx(() -> child(pane.tree().getRoot(), "src") != null), "listed");
        FxTestSupport.runOnFx(() -> {
            pane.view().applyCss();
            pane.view().layout();
            javafx.scene.control.Label head =
                    (javafx.scene.control.Label) pane.view().lookup(".ade-files-summary");
            assertEquals(tr("ade.filesPane.touched", 1), head.getText());
            assertTrue(
                    head.getHeight() >= head.prefHeight(head.getWidth()) - 0.5,
                    "every wrapped line shows: " + head.getHeight() + " < " + head.prefHeight(head.getWidth()));
            AdeFilesPane.Entry srcItem = (AdeFilesPane.Entry) child(pane.tree().getRoot(), "src");
            assertEquals("•", pane.mark(srcItem));

            chat.add(new TranscriptEvent.Rewound(1, 1, "rewound"));
            assertEquals(tr("ade.filesPane.noneTouched"), pane.summaryText(), "the rewind put the file back");
            assertEquals("", pane.mark(srcItem), "and its folder's dot goes");
        });
    }

    /**
     * ADE review 2026-12-10, U14: a pane about the chat's run said "No session is open" over an unopened chat's
     * preview, which shows; it says to open the session. U11: with no chat each folder pane shows its sentence alone,
     * no head, list or tree, and they come back with a chat.
     */
    @Test
    void aPreviewSaysToOpenTheSessionAndNoChatShowsNoControls() throws Exception {
        TranscriptModel chat = new TranscriptModel();
        com.editora.session.SessionRecord record =
                com.editora.session.SessionRecord.create("claude", one.toString(), "x", 1L);
        AdePanes panes = FxTestSupport.callOnFx(this::panes);
        FxTestSupport.runOnFx(() -> {
            panes.show("terminal");
            AdeTerminalPane terminal = (AdeTerminalPane) Objects.requireNonNull(panes.pane("terminal"));
            panes.followChat(new AdePane.Context(chat, one, null, record));
            assertEquals(tr("ade.terminalPane.preview"), terminal.placeholderText());
            panes.followChat(null);
            assertEquals(tr("ade.folderPane.noSession"), terminal.placeholderText(), "no chat: no session is open");

            // The Plan pane says the same of a preview, not that no session is open while the chat shows (U14).
            panes.followChat(null);
            panes.show("plan");
            AdePlanPane plan = (AdePlanPane) Objects.requireNonNull(panes.pane("plan"));
            assertEquals(tr("ade.pane.noSession"), plan.placeholderText());
            panes.followChat(new AdePane.Context(chat, one, null, record));
            assertEquals(tr("ade.pane.unopened"), plan.placeholderText());
            panes.followChat(new AdePane.Context(chat, one, null, null));
            assertEquals(tr("ade.planPane.empty"), plan.placeholderText(), "a chat with a session: its plan");
            panes.followChat(new AdePane.Context(chat, one, null, record));
            assertEquals(tr("ade.pane.unopened"), plan.placeholderText(), "from a chat to a preview");

            panes.followChat(null);
            for (String id : List.of("terminal", "files", "runTest", "problems")) {
                panes.show(id);
                AdeFolderPane pane = (AdeFolderPane) Objects.requireNonNull(panes.pane(id));
                assertEquals(List.of(), visibleControls(pane.view()), id + ": its sentence alone");
                pane.focus();
            }
            panes.follow(chat, one);
            for (String id : List.of("files", "runTest", "problems")) {
                panes.show(id);
                AdeFolderPane pane = (AdeFolderPane) Objects.requireNonNull(panes.pane(id));
                assertTrue(
                        pane.openInIde.isVisible() && pane.openInIde.getParent().isVisible(), id + ": its head");
                assertFalse(visibleControls(pane.view()).isEmpty(), id + ": its controls are back");
            }
        });
    }

    /** The controls shown under {@code root}, labels apart: what a pane offers besides its sentences. */
    static List<String> visibleControls(javafx.scene.Parent root) {
        List<String> out = new ArrayList<>();
        for (Node child : root.getChildrenUnmodifiable()) {
            if (!child.isVisible()) {
                continue;
            }
            if (child instanceof javafx.scene.control.Control c && !(c instanceof javafx.scene.control.Label)) {
                out.add(c.getClass().getSimpleName());
            } else if (child instanceof javafx.scene.Parent p) {
                out.addAll(visibleControls(p));
            }
        }
        return out;
    }

    // --- every folder pane -----------------------------------------------------------------------------------------

    @Test
    void switchingChatsMovesEveryPaneAndLeavesNothingBehind() throws Exception {
        TranscriptModel first = new TranscriptModel();
        TranscriptModel second = new TranscriptModel();
        host.live.addAll(List.of(one, two));
        AdePanes panes = FxTestSupport.callOnFx(this::panes);
        for (String id : List.of("files", "runTest", "problems")) {
            FxTestSupport.runOnFx(() -> {
                panes.follow(first, one);
                panes.show(id);
                panes.follow(second, two);
                assertEquals(0, first.viewCount(), id + ": the old chat's transcript is let go");
                assertEquals(0, host.registry.leaseCount(one), id + ": the old folder's lease is let go");
                assertEquals(0, host.services(one).testWatcherCount(), id);
                assertEquals(0, host.services(one).diagnostics().watcherCount(), id);
                AdeFolderPane pane = (AdeFolderPane) Objects.requireNonNull(panes.pane(id));
                assertEquals(two, pane.folder, id + " follows the new folder");
                assertEquals(tr("ade.folderPane.where", two.toString()), pane.where.getAccessibleText());
                assertFalse(pane.openInIde.isDisabled(), id + ": its Open in IDE is available");
            });
        }
        FxTestSupport.runOnFx(() -> {
            panes.dispose();
            assertEquals(0, second.viewCount(), "a closed window leaves no transcript listener");
            assertEquals(0, host.registry.leaseCount(two), "and no lease");
        });
    }

    @Test
    void theFolderPanesCommandsActOnThePaneThatShows() throws Exception {
        Path a = Files.writeString(one.resolve("A.java"), "class A {}\n");
        TranscriptModel chat = new TranscriptModel();
        chat.add(edit(a));
        host.services(one).diagnostics().accept(a, List.of(diagnostic(0, LspDiagnostic.Severity.ERROR, "x")));
        FxTestSupport.runOnFx(() -> {
            AdePanes panes = panes();
            CommandRegistry registry = new CommandRegistry();
            panes.register(registry);
            panes.follow(chat, one);
            registry.run(AdePanes.OPEN_IN_IDE); // no pane: nothing
            assertTrue(host.opened.isEmpty());
            panes.show("problems");
            registry.run(AdePanes.OPEN_IN_IDE);
            assertEquals(List.of("tool one problems"), host.opened);
            AdeProblemsPane pane = (AdeProblemsPane) Objects.requireNonNull(panes.pane("problems"));
            pane.list().getSelectionModel().select(0);
            registry.run(AdePanes.OPEN_SELECTED);
            assertEquals("file one A.java:1", host.opened.getLast());
            registry.run(AdePanes.COPY_SELECTED);
            registry.run(AdePanes.REFRESH_FILES); // not the Files pane: nothing
            assertEquals(2, host.opened.size());
        });
    }
}
