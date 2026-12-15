package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;

import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;

import com.editora.ade.AdeController;
import com.editora.agent.AcpAgentRegistry;
import com.editora.agent.FakeAcpAgent;
import com.editora.editor.RowReasons;
import com.editora.session.SessionCatalog;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.testkit.Await;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE session header, the local ways back and Hand off in the window (docs/ade-sessions.md, "The session header";
 * docs/ade-worktrees.md, "Ways back" and "Hand off"): what the header shows for a worktree chat and for a chat in its
 * project folder, its counts read once per quiet spell; Merge into base marking the chat merged and remembering its
 * style; a conflict refused with the base untouched; a push to a temporary bare remote; Hand off both ways with its
 * refusals; and no git command on the FX thread.
 */
@Tag("fx")
@Tag("windows-fx")
class AdeSessionHeaderFxTest {

    @TempDir
    Path dir;

    private FxWindowFixture fx;
    private Path project;
    /** Git commands the flows ran on the FX thread: none may. */
    private final List<String> onFxThread = new CopyOnWriteArrayList<>();

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void tearDown() throws Exception {
        if (fx != null) {
            FxTestSupport.runOnFx(() -> {
                AdeController ade = fx.ade();
                if (ade != null) {
                    ade.saveForQuit();
                    ade.stage().close();
                }
            });
            fx.dispose();
        }
        assertEquals(List.of(), onFxThread, "no git on the FX thread");
    }

    /** A trusted Git project with one commit, and the ADE open on it, its git watched for the FX thread. */
    private AdeSessions openAde() throws Exception {
        project = Files.createDirectories(dir.resolve("project"));
        git(project, "init", "-q", "-b", "main");
        git(project, "config", "core.autocrlf", "false"); // Git for Windows says true: checkouts write CRLF
        git(project, "config", "user.email", "editora-test@example.invalid");
        git(project, "config", "user.name", "Editora Test");
        git(project, "config", "commit.gpgsign", "false");
        Files.writeString(project.resolve("a.txt"), "one\ntwo\n", StandardCharsets.UTF_8);
        git(project, "add", "a.txt");
        git(project, "commit", "-q", "-m", "first");
        fx = FxWindowFixture.create(dir.resolve("config"), shared -> {
            var s = shared.getSettings();
            s.setKeymap("cua");
            s.setAiEnabled(true);
            s.setAgentSupport(true);
            s.setAgentCommand(FakeAcpAgent.commandLine("ok"));
            shared.getTrustStore().trust(project);
        });
        FxTestSupport.runOnFx(() -> fx.windowManager.openAde(project));
        Await.until(
                () -> onFx(() -> {
                    AdeController ade = fx.ade();
                    return ade != null
                            && ade.isBuilt()
                            && ade.content() instanceof AdeSessions s
                            && s.catalog() != null;
                }),
                "the ADE window built and its session list read");
        AdeSessions sessions =
                FxTestSupport.callOnFx(() -> (AdeSessions) fx.ade().content());
        AdeWorktrees.Git watched = (at, slow, env, args) -> {
            if (Platform.isFxApplicationThread()) {
                onFxThread.add(String.join(" ", args));
            }
            return AdeWorktrees.SYSTEM.run(at, slow, env, args);
        };
        FxTestSupport.runOnFx(() -> {
            sessions.waysBack.git = watched;
            sessions.worktrees.git = watched;
        });
        return sessions;
    }

    private static boolean onFx(Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    /** Starts a chat with no prompt (its agent does not start), in a worktree {@code agent/<name>} or not. */
    private SessionRecord start(AdeSessions sessions, String name, boolean worktree, String prompt) throws Exception {
        String before = FxTestSupport.callOnFx(sessions::shownId);
        FxTestSupport.runOnFx(() -> {
            sessions.askNewSession = folders -> Optional.of(
                    new AdeNewSessionDialog.Request(project, AcpAgentRegistry.AgentDef.CLAUDE, prompt, worktree, name));
            fx.ade().registry().run(AdeSessions.NEW_SESSION);
        });
        Await.until(
                () -> onFx(
                        () -> sessions.shownId() != null && !sessions.shownId().equals(before)),
                "the chat started");
        String id = FxTestSupport.callOnFx(sessions::shownId);
        Await.until(() -> onFx(() -> recordOf(sessions, id) != null), "the chat recorded");
        return recordOf(sessions, id);
    }

    private static SessionRecord recordOf(AdeSessions sessions, String id) {
        SessionCatalog catalog = sessions.catalog();
        assertNotNull(catalog);
        return catalog.find(id).orElse(null);
    }

    private void run(String command) throws Exception {
        FxTestSupport.runOnFx(() -> fx.ade().registry().run(command));
    }

    private String echo() throws Exception {
        return FxTestSupport.callOnFx(() -> fx.ade().echoText());
    }

    private static Label labelWithText(AdeSessionHeader header, String text) {
        return header.getChildren().stream()
                .filter(n -> n instanceof Label l && l.getText().equals(text))
                .map(Label.class::cast)
                .findFirst()
                .orElseThrow(() -> new AssertionError("no label " + text));
    }

    /** The ADE menu bar's Session row for {@code command} (in a submenu or not), its menu opened once so its rows are built and gated. */
    private MenuItem sessionRow(String command) throws Exception {
        return FxTestSupport.callOnFx(() -> {
            MenuBar bar = (MenuBar) fx.ade().stage().getScene().lookup(".ade-menu-bar");
            Menu session = bar.getMenus().stream()
                    .filter(m -> m.getText()
                            .replace("_", "")
                            .equals(tr("ade.menu.session").replace("_", "")))
                    .findFirst()
                    .orElseThrow();
            session.getOnShowing().handle(new Event(Menu.ON_SHOWING));
            String title = com.editora.editor.MenuTitles.forCommand(command, tr("command." + command));
            java.util.List<MenuItem> rows = new java.util.ArrayList<>(session.getItems());
            for (MenuItem item : session.getItems()) {
                if (item instanceof Menu sub) {
                    rows.addAll(sub.getItems()); // the Branch, Pull Request and Plan and Turn submenus
                }
            }
            return rows.stream()
                    .filter(i -> i instanceof CustomMenuItem c
                            && c.getContent().getAccessibleText() != null
                            && c.getContent().getAccessibleText().startsWith(title))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("no Session row " + title));
        });
    }

    private static void commitIn(Path at, String file, String text, String message) throws Exception {
        Files.writeString(at.resolve(file), text, StandardCharsets.UTF_8);
        git(at, "add", ".");
        git(at, "commit", "-q", "-m", message);
    }

    /**
     * ADE review 2026-12-10, U7: after a hunk's Undo (or a rewind) put the file back, the header kept its +N −M until
     * a later refresh. A put-back now reads the counts again.
     */
    @Test
    void aFilePutBackReadsTheHeadersCountsAgain() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = start(sessions, "putback", true, "");
        AdeSessionHeader header = FxTestSupport.callOnFx(sessions::header);
        Await.until(() -> onFx(() -> "+0 −0".equals(header.countsText())), "nothing changed yet");
        Path tree = Path.of(r.worktreeFolder());
        Path a = tree.resolve("a.txt");
        String was = Files.readString(a, StandardCharsets.UTF_8);
        FxTestSupport.runOnFx(() -> sessions.send("#write " + a));
        Await.until(() -> onFx(() -> !"+0 −0".equals(header.countsText())), "the agent's write counted");
        Await.until(() -> onFx(() -> !sessions.chat(r.id()).transcript().busy()), "the turn ended");
        Await.until(() -> onFx(header::idle), "no read left to come");
        String written = Files.readString(a, StandardCharsets.UTF_8);
        int before = FxTestSupport.callOnFx(header::reads);
        FxTestSupport.runOnFx(() -> {
            AgentSession session = sessions.chat(r.id()).session;
            assertNotNull(session);
            session.putBack(a, written, was); // as the Diff pane's Undo and Rewind put a file back
        });
        Await.until(() -> onFx(() -> "+0 −0".equals(header.countsText())), "the header read the put-back");
        assertTrue(FxTestSupport.callOnFx(header::reads) > before, "a read after the put-back");
    }

    @Test
    void aWorktreeChatsHeaderShowsItsBranchesAndCountsReadOncePerQuietSpell() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = start(sessions, "counts", true, "");
        AdeSessionHeader header = FxTestSupport.callOnFx(sessions::header);
        Await.until(() -> onFx(() -> "+0 −0".equals(header.countsText())), "nothing changed yet");
        FxTestSupport.runOnFx(() -> {
            assertTrue(header.isVisible());
            assertEquals("project", header.projectText());
            assertEquals("main", header.baseText());
            assertEquals("agent/counts", header.branchText());
            assertTrue(header.reviewRow().isVisible(), "Review offered in ⋯, whether or not its button fits");
            assertEquals(
                    List.of(
                            AdeSessions.COPY_BRANCH, // was the branch link (P9)
                            AdeSessions.COMMIT,
                            AdeSessions.MERGE,
                            AdeSessions.CHERRY_PICK,
                            AdeSessions.PUSH,
                            AdeSessions.OPEN_PR, // in the Branch menu after Push (W17)
                            AdeSessions.FIX_CHECKS, // shown only while a check fails
                            AdeSessions.HAND_OFF_TO_PROJECT,
                            AdeSessions.SESSION_OPEN_IN_IDE),
                    commands(header));
            // Each row wears its command's menu bar glyph, so it looks the same here and in the Session menu.
            for (javafx.scene.control.MenuItem row : header.crumb().getItems()) {
                String command = com.editora.editor.MenuChords.commandOf(row);
                javafx.scene.Node want = command == null ? null : MenuBarIcons.forCommand(command);
                if (want != null) {
                    assertEquals(
                            AdeSessionListFxTest.glyph(want), AdeSessionListFxTest.glyph(row.getGraphic()), command);
                }
            }
            for (String command : List.of(
                    AdeSessions.COPY_BRANCH,
                    AdeSessions.COMMIT,
                    AdeSessions.MERGE,
                    AdeSessions.PUSH,
                    AdeSessions.OPEN_PR,
                    AdeSessions.SESSION_OPEN_IN_IDE)) {
                assertNotNull(MenuBarIcons.forCommand(command), command + " has an icon");
            }
            // Copy Branch Name copies it, with a word in the echo area; it opens no IDE window (W17).
            run(header.crumb().getItems(), AdeSessions.COPY_BRANCH);
            assertEquals(
                    "agent/counts",
                    javafx.scene.input.Clipboard.getSystemClipboard().getString());
            assertEquals(
                    tr("ade.header.branch.copied", "agent/counts"), fx.ade().echoText());
        });

        Path tree = Path.of(r.worktreeFolder());
        commitIn(tree, "b.txt", "b1\nb2\nb3\n", "add b");
        Files.writeString(tree.resolve("a.txt"), "one\nTWO\n"); // uncommitted: counted too
        int before = FxTestSupport.callOnFx(header::reads);
        FxTestSupport.runOnFx(() -> {
            for (int i = 0; i < 25; i++) {
                header.changedSoon(); // a burst of writes
            }
        });
        Await.until(() -> onFx(() -> "+4 −1".equals(header.countsText())), "the counts read again");
        Await.until(() -> onFx(header::idle), "no read left to come");
        assertEquals(before + 1, (int) FxTestSupport.callOnFx(header::reads), "one read for the whole burst");

        run(AdeSessions.SESSION_REVIEW);
        // P8 (decision D4): Review opens review mode over the middle column; the Diff pane stays the quick glance.
        assertNotNull(FxTestSupport.callOnFx(sessions::reviewShown), "Review opens review mode");
    }

    @Test
    void aProjectFolderChatsHeaderShowsTheProjectAndItsBranchOnly() throws Exception {
        AdeSessions sessions = openAde();
        start(sessions, "", false, "");
        AdeSessionHeader header = FxTestSupport.callOnFx(sessions::header);
        Await.until(() -> onFx(() -> "main".equals(header.branchText())), "the branch read");
        FxTestSupport.runOnFx(() -> {
            assertEquals("project", header.projectText());
            assertEquals("", header.baseText(), "no base → branch");
            assertEquals("", header.countsText(), "no counts");
            assertFalse(header.reviewButton().isVisible());
            assertEquals(
                    List.of(
                            AdeSessions.COPY_BRANCH,
                            AdeSessions.COMMIT,
                            AdeSessions.PUSH,
                            AdeSessions.HAND_OFF_TO_WORKTREE,
                            AdeSessions.SESSION_OPEN_IN_IDE),
                    commands(header),
                    "a project-folder session commits and pushes too (G3)");
        });
        run(AdeSessions.MERGE);
        assertEquals(tr("ade.back.noWorktree"), echo(), "no way back without a worktree");
    }

    /**
     * M6 smoke S6 and the header's part of S2, in P9's one header: a narrow header (a split view's side) gives way —
     * the usage ring, the side sessions, Review (still in ⋯) — and the title and the breadcrumb shrink; the state pill
     * and ⋯ stay inside it.
     */
    @Test
    void aNarrowHeaderKeepsTheBreadcrumbTheStateAndMore() throws Exception {
        AdeSessions sessions = openAde();
        start(sessions, "a-branch-worth-keeping", true, "");
        AdeSessionHeader header = FxTestSupport.callOnFx(sessions::header);
        Await.until(() -> onFx(() -> "+0 −0".equals(header.countsText())), "the counts read");
        FxTestSupport.runOnFx(() -> {
            javafx.scene.control.MenuButton crumb = header.crumb();
            javafx.scene.control.MenuButton more = header.menu();
            double room = header.minWidth(-1) + 40;
            header.resize(room, header.getHeight());
            header.layout();
            assertTrue(crumb.isVisible() && crumb.getWidth() > 0, "the breadcrumb shrinks, never goes");
            assertTrue(header.statePill().isVisible(), "the state stays");
            assertTrue(more.isVisible(), "⋯ stays");
            assertTrue(more.getBoundsInParent().getMaxX() <= room + 0.5, "inside the header, not clipped");
            assertFalse(header.reviewButton().isVisible(), "Review gave way");
            assertTrue(header.reviewRow().isVisible(), "and is still in ⋯");
            // M6 Pauta P12 (KBD-16): the counts take no focus; the header says them.
            assertTrue(
                    header.getAccessibleText().contains(tr("ade.header.counts.accessible", 0, 0, 0)),
                    header.getAccessibleText());
            header.resize(1400, header.getHeight());
            header.layout();
            assertTrue(header.reviewButton().isVisible(), "wide again, Review is back");
        });
    }

    /**
     * P9: the title bar no longer repeats the session ("project · title" went): the session header is the one place
     * for it, and the window's own title (the taskbar's) still names it.
     */
    @Test
    void theTitleBarDoesNotRepeatTheSession() throws Exception {
        AdeSessions sessions = openAde();
        start(sessions, "title-bar", true, "Trim the shelf sample");
        Await.until(
                () -> onFx(() -> !sessions.header().titleLabel().getText().isBlank()), "the header shows the title");
        FxTestSupport.runOnFx(() -> {
            String title = sessions.header().titleLabel().getText();
            javafx.scene.Node bar = fx.ade().stage().getScene().lookup(".ade-header");
            assertNotNull(bar, "the title bar's own part");
            List<String> texts = new ArrayList<>();
            collectTexts(bar, texts);
            assertTrue(
                    texts.stream().noneMatch(t -> t.contains(title) || t.contains("project")),
                    "the title bar names neither the session nor its project: " + texts);
            assertTrue(texts.contains(tr("ade.title")), "it keeps the ADE mark: " + texts);
            assertTrue(fx.ade().stage().getTitle().contains(title), "the window's title still names the session");
        });
    }

    private static void collectTexts(javafx.scene.Node node, List<String> out) {
        if (node instanceof javafx.scene.control.Labeled l && l.isVisible() && l.getText() != null) {
            out.add(l.getText());
        }
        if (node instanceof javafx.scene.Parent p) {
            for (javafx.scene.Node child : p.getChildrenUnmodifiable()) {
                collectTexts(child, out);
            }
        }
    }

    /**
     * P9: the title edited in place renames the session in the catalog, as named by hand; Esc leaves it. And the status
     * bar no longer says "Worktree on X, cut from Y.": the breadcrumb's tooltip does, and the Message Log keeps it.
     */
    @Test
    void theHeaderRenamesInPlaceAndTheStatusBarStopsEchoingTheWorktree() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = start(sessions, "rename-me", true, "");
        String made = tr("ade.worktree.made", "agent/rename-me", "main");
        FxTestSupport.runOnFx(() -> {
            assertFalse(
                    fx.ade().echoText().contains(made),
                    "the status bar does not repeat it: " + fx.ade().echoText());
            assertTrue(fx.ade().messages().stream().anyMatch(e -> e.text().equals(made)), "the Message Log keeps it");
            String tip =
                    com.editora.editor.ControlNames.tipText(sessions.header().crumb());
            assertTrue(tip != null && tip.startsWith(made), "the breadcrumb's tooltip says it: " + tip);

            AdeSessionHeader header = sessions.header();
            header.titleLabel()
                    .fireEvent(new javafx.scene.input.KeyEvent(
                            javafx.scene.input.KeyEvent.KEY_PRESSED,
                            "",
                            "",
                            javafx.scene.input.KeyCode.F2,
                            false,
                            false,
                            false,
                            false));
            assertTrue(header.editing(), "F2 edits the title");
            header.titleField().setText("Named by hand");
            header.titleField()
                    .fireEvent(new javafx.scene.input.KeyEvent(
                            javafx.scene.input.KeyEvent.KEY_PRESSED,
                            "",
                            "",
                            javafx.scene.input.KeyCode.ENTER,
                            false,
                            false,
                            false,
                            false));
        });
        Await.until(
                () -> onFx(
                        () -> "Named by hand".equals(recordOf(sessions, r.id()).title())),
                "the catalog renamed it");
        assertTrue(recordOf(sessions, r.id()).titleSetByUser(), "as named by hand: the agent's set_title leaves it");
        FxTestSupport.runOnFx(() -> {
            AdeSessionHeader header = sessions.header();
            header.startRename();
            header.titleField().setText("Not this");
            header.titleField()
                    .fireEvent(new javafx.scene.input.KeyEvent(
                            javafx.scene.input.KeyEvent.KEY_PRESSED,
                            "",
                            "",
                            javafx.scene.input.KeyCode.ESCAPE,
                            false,
                            false,
                            false,
                            false));
            assertFalse(header.editing(), "Esc ends the edit");
            assertEquals("Named by hand", header.titleLabel().getText());
        });
        FxTestSupport.drainFx();
        assertEquals("Named by hand", recordOf(sessions, r.id()).title(), "Esc renamed nothing");
    }

    /** P9: every action in ⋯ and in the breadcrumb runs a command the window registered, so the palette lists it. */
    @Test
    void everyHeaderActionIsAWindowCommand() throws Exception {
        AdeSessions sessions = openAde();
        start(sessions, "commands", true, "");
        FxTestSupport.runOnFx(() -> {
            AdeSessionHeader header = sessions.header();
            header.fillMoreForTest();
            List<String> ids =
                    new ArrayList<>(AdeOneHeaderFxTest.ids(header.menu().getItems()));
            ids.addAll(AdeOneHeaderFxTest.ids(header.crumb().getItems()));
            assertTrue(ids.size() > 10, ids.toString());
            for (String id : ids) {
                assertTrue(fx.ade().registry().get(id).isPresent(), "a window command: " + id);
            }
        });
        run(AdeSessions.COPY_BRANCH);
        assertEquals(tr("ade.header.branch.copied", "agent/commands"), echo(), "Copy Branch Name is a command too");
    }

    @Test
    void mergeIntoBaseMarksTheChatMergedAndRemembersTheStyle() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = start(sessions, "merge-me", true, "");
        Path tree = Path.of(r.worktreeFolder());
        commitIn(tree, "b.txt", "b\n", "add b");
        commitIn(tree, "c.txt", "c\n", "add c");
        List<AdeWaysBackFlow.Words> asked = new ArrayList<>();
        FxTestSupport.runOnFx(() -> sessions.waysBack.answer = words -> {
            asked.add(words);
            return Optional.of(SessionRecord.WayBack.SQUASH);
        });
        run(AdeSessions.MERGE);
        Await.until(() -> onFx(() -> recordOf(sessions, r.id()).merged() != null), "the chat marked as merged");
        SessionRecord merged = recordOf(sessions, r.id());
        assertEquals(SessionRecord.WayBack.SQUASH, merged.wayBack());
        assertEquals(git(tree, "rev-parse", "HEAD").strip(), merged.mergedHead());
        assertEquals("b\n", Files.readString(project.resolve("b.txt")), "main, checked out in the project, moved");
        assertEquals(1, asked.size());
        AdeWaysBackFlow.Words words = asked.get(0);
        assertTrue(words.styles());
        assertEquals(SessionRecord.WayBack.MERGE, words.style(), "a merge commit until a squash was chosen");
        assertEquals(tr("ade.back.merge.header", "agent/merge-me", "main"), words.header());
        assertTrue(
                words.lines().contains(tr("ade.back.ask.commits", 2)),
                words.lines().toString());
        assertTrue(
                words.lines()
                        .contains(tr(
                                "ade.back.ask.checkedOutClean",
                                "main",
                                project.toRealPath().toString())),
                words.lines().toString());
        Await.until(
                () -> onFx(() -> tr("ade.back.archiveAndRemove").equals(fx.ade().echoActionText())),
                "the echo area offers to archive it and remove its worktree");
        assertEquals(tr("ade.back.squashed", "agent/merge-me", "main", 1), echo());
        AdeSessionHeader header = FxTestSupport.callOnFx(sessions::header);
        Await.until(
                () -> onFx(() -> tr("ade.header.merged.squash", "main").equals(header.mergedText())),
                "the header says so");
        // M6 smoke S12: the squashed change is in main now, so the header does not count it again; work done after
        // the squash is counted.
        Await.until(() -> onFx(() -> "+0 −0".equals(header.countsText())), "nothing new since the squash");
        commitIn(tree, "d.txt", "d\n", "after the squash");
        FxTestSupport.runOnFx(header::refresh);
        Await.until(() -> onFx(() -> "+1 −0".equals(header.countsText())), "the commit after the squash counted");
        // M6 Pauta P9 (ICON-18): "Squashed into main" is a fact, not a pass, so it is muted like the base, not green.
        FxTestSupport.runOnFx(() -> {
            Label note = labelWithText(header, header.mergedText());
            Label crumb = (Label) header.crumb().lookup(".label");
            assertEquals(crumb.getTextFill(), note.getTextFill(), "muted like the breadcrumb's branches");
        });
        List<SessionRecord> all =
                FxTestSupport.callOnFx(() -> sessions.catalog().list());
        assertEquals(
                SessionRecord.WayBack.SQUASH,
                AdeWaysBackFlow.remembered(all, project.toString()),
                "the project's next merge offers a squash first");
    }

    /**
     * Linux re-check 2026-12-10 (S12, partly fixed): after a squash the header went to {@code +0 −0} at once, but the
     * Diff pane's Branch scope kept listing the squashed file until Refresh. It reads again as the header does.
     */
    @Test
    void aSquashEmptiesTheDiffPanesBranchScopeWithoutARefresh() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = start(sessions, "squash-me", true, "");
        Path tree = Path.of(r.worktreeFolder());
        commitIn(tree, "b.txt", "b\n", "add b");
        AdePanes panes = FxTestSupport.callOnFx(sessions::sidePanes);
        if (!"diff".equals(FxTestSupport.callOnFx(panes::shown))) {
            run(AdeWindow.paneCommand("diff"));
        }
        run(AdeDiffPane.REFRESH); // the commit came after the chat's first reading
        Await.until(
                () -> onFx(() -> panes.pane("diff") instanceof AdeDiffPane pane
                        && pane.scope() != null
                        && pane.scope().kind() == AdeDiffPane.Kind.BRANCH
                        && !pane.rows().isEmpty()),
                "the Diff pane lists the branch's file");
        FxTestSupport.runOnFx(() -> sessions.waysBack.answer = words -> Optional.of(SessionRecord.WayBack.SQUASH));
        run(AdeSessions.MERGE);
        Await.until(() -> onFx(() -> recordOf(sessions, r.id()).merged() != null), "the chat marked as merged");
        Await.until(
                () -> onFx(() -> ((AdeDiffPane) panes.pane("diff")).rows().isEmpty()),
                "the squashed file left the Branch scope with no Refresh");
    }

    @Test
    void aConflictIsRefusedBeforeAskingAndTheBaseIsUntouched() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = start(sessions, "clash", true, "");
        Path tree = Path.of(r.worktreeFolder());
        commitIn(tree, "a.txt", "one\nagent\n", "agent edits a");
        commitIn(project, "a.txt", "one\nbase\n", "base edits a");
        String mainBefore = git(project, "rev-parse", "main").strip();
        List<AdeWaysBackFlow.Words> asked = new ArrayList<>();
        FxTestSupport.runOnFx(() -> sessions.waysBack.answer = words -> {
            asked.add(words);
            return Optional.of(SessionRecord.WayBack.MERGE);
        });
        run(AdeSessions.MERGE);
        String refusal = tr("ade.back.conflicts", "a.txt");
        Await.until(() -> onFx(() -> refusal.equals(fx.ade().echoText())), "the conflict is said");
        run(AdeSessions.CHERRY_PICK);
        String picked = tr("ade.back.pickConflicts", "agent edits a", "a.txt");
        Await.until(() -> onFx(() -> picked.equals(fx.ade().echoText())), "the cherry-pick refuses too");
        assertTrue(asked.isEmpty(), "nothing asked");
        assertEquals(mainBefore, git(project, "rev-parse", "main").strip());
        assertEquals("", git(project, "status", "--porcelain").strip());
        assertNull(recordOf(sessions, r.id()).merged());
    }

    @Test
    void aPushGoesToATemporaryBareRemote() throws Exception {
        AdeSessions sessions = openAde();
        Path remote = Files.createDirectories(dir.resolve("remote.git"));
        git(remote, "init", "-q", "--bare");
        git(project, "remote", "add", "origin", remote.toString());
        SessionRecord r = start(sessions, "pushed", true, "");
        Path tree = Path.of(r.worktreeFolder());
        Files.writeString(tree.resolve("b.txt"), "b\n"); // uncommitted: committed first, as the title
        FxTestSupport.runOnFx(() -> sessions.waysBack.answer = words -> Optional.of(SessionRecord.WayBack.MERGE));
        run(AdeSessions.PUSH);
        String pushed = tr("ade.back.pushed", "agent/pushed", "origin");
        Await.until(() -> onFx(() -> pushed.equals(fx.ade().echoText())), "pushed");
        assertEquals(
                git(tree, "rev-parse", "HEAD").strip(),
                git(remote, "rev-parse", "agent/pushed").strip(),
                "the remote has the branch with the committed file");
        assertEquals("", git(tree, "status", "--porcelain").strip());
        assertNull(recordOf(sessions, r.id()).merged(), "a push is no merge");
    }

    @Test
    void handOffMovesTheChatToAWorktreeAndBackWithItsChanges() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = start(sessions, "", false, "");
        Files.writeString(project.resolve("a.txt"), "one\nmine\n");
        List<AdeWaysBackFlow.Words> asked = new ArrayList<>();
        FxTestSupport.runOnFx(() -> sessions.waysBack.answer = words -> {
            asked.add(words);
            return Optional.of(SessionRecord.WayBack.MERGE);
        });

        run(AdeSessions.HAND_OFF_TO_WORKTREE);
        Await.until(
                () -> onFx(() -> recordOf(sessions, r.id()).worktreeFolder() != null), "the chat moved to a worktree");
        SessionRecord moved = recordOf(sessions, r.id());
        Path tree = Path.of(moved.worktreeFolder());
        String branch = AgentWorktrees.BRANCH_PREFIX + AgentWorktrees.name(tr("ade.session.untitled"));
        assertEquals(branch, moved.branch(), "named from the chat's title");
        assertEquals("main", moved.baseBranch());
        assertEquals(project.toString(), moved.projectFolder(), "it stays under its project");
        assertEquals("one\nmine\n", Files.readString(tree.resolve("a.txt")), "the change moved with it");
        assertEquals("", git(project, "status", "--porcelain").strip(), "and left the project folder");
        assertEquals("", git(project, "stash", "list").strip());
        Await.until(
                () -> onFx(() -> {
                    AdeChat chat = sessions.chat(r.id());
                    return chat != null && chat.place != null && tree.equals(chat.place.folder());
                }),
                "the chat goes on in the worktree");
        assertEquals(tr("ade.handoff.toWorktree.header", branch), asked.get(0).header());
        AdeSessionHeader header = FxTestSupport.callOnFx(sessions::header);
        Await.until(() -> onFx(() -> branch.equals(header.branchText())), "the header follows");
        assertTrue(Files.exists(tree), "made");
        Await.until(() -> onFx(() -> fx.shared.getTrustStore().isTrusted(tree)), "trusted with its trusted project");

        // Back: refused while the project folder has a change of its own.
        Files.writeString(tree.resolve("b.txt"), "b\n");
        Files.writeString(project.resolve("mine.txt"), "mine\n");
        run(AdeSessions.HAND_OFF_TO_PROJECT);
        String dirty = tr("ade.handoff.projectDirty", project.toRealPath().toString(), 1, "mine.txt");
        // Windows smoke 2026-12-11: the status line cuts a message at 200 characters, and a Windows temp path made
        // this one longer than that; the whole message is in the Message Log.
        Await.until(
                () -> onFx(() -> !fx.ade().messages().isEmpty()
                        && dirty.equals(fx.ade().messages().getFirst().text())),
                "refused: the project is dirty");
        assertEquals(
                StatusBar.echoLine(dirty), FxTestSupport.callOnFx(() -> fx.ade().echoText()), "on the status line");
        assertNotNull(recordOf(sessions, r.id()).worktreeFolder(), "still in the worktree");

        Files.delete(project.resolve("mine.txt"));
        run(AdeSessions.HAND_OFF_TO_PROJECT);
        Await.until(() -> onFx(() -> recordOf(sessions, r.id()).worktreeFolder() == null), "the chat moved back");
        SessionRecord back = recordOf(sessions, r.id());
        assertNull(back.branch());
        assertNull(back.baseBranch());
        assertEquals("one\nmine\n", Files.readString(project.resolve("a.txt")));
        assertEquals("b\n", Files.readString(project.resolve("b.txt")));
        Await.until(
                () -> onFx(() -> {
                    AdeChat chat = sessions.chat(r.id());
                    return chat != null && chat.place != null && project.equals(chat.place.folder());
                }),
                "the chat goes on in the project folder");
        Await.until(
                () -> onFx(
                        () -> tr("ade.handoff.removeWorktree").equals(fx.ade().echoActionText())),
                "the worktree's removal is offered");
        assertTrue(Files.exists(tree), "and not done without asking");
        // Merge rehearsal 2026-12-09 (#2199 × #2204): the removal took the chat, live again in the project folder, for
        // one that came back to its worktree (W2) and never removed it.
        Confirm.answerWith(q -> true);
        try {
            FxTestSupport.runOnFx(() -> fx.ade().fireEchoAction());
            Await.until(() -> !Files.exists(tree), "removed once agreed");
        } finally {
            Confirm.answerWith(null);
        }
    }

    /**
     * Merge rehearsal 2026-12-09 (#2204 × #2205): the hand off's "takes no prompt until it has moved" guard was in
     * send() only, so a recap reply or a plan card action (sendAfterTurn) reached the agent the hand off then ended.
     */
    @Test
    void aRecapReplyPressedDuringAHandOffWaitsInTheComposer() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = start(sessions, "", false, "");
        Files.writeString(project.resolve("a.txt"), "one\nmine\n");
        List<Long> sentDuring = new ArrayList<>();
        FxTestSupport.runOnFx(() -> sessions.waysBack.answer = words -> {
            AdeChat chat = sessions.chat(r.id());
            sessions.sendAfterTurn(chat, "too soon"); // a recap reply button, pressed while the hand off runs
            sentDuring.add(chat.transcript().entries().stream()
                    .filter(e -> e instanceof TranscriptEvent.UserPrompt p
                            && p.text().equals("too soon"))
                    .count());
            return Optional.of(SessionRecord.WayBack.MERGE);
        });
        run(AdeSessions.HAND_OFF_TO_WORKTREE);
        Await.until(() -> onFx(() -> recordOf(sessions, r.id()).worktreeFolder() != null), "the chat moved");
        assertEquals(List.of(0L), sentDuring, "no prompt reached the agent the hand off ends");
        assertEquals(
                "too soon", FxTestSupport.callOnFx(() -> sessions.composer().text()), "it waits in the composer");
    }

    /**
     * ADE full review 2026-12-10, W1: a prompt sent while a way back runs for the chat waits in the composer (the turn
     * it starts would write files the way back commits), and the way back says why it holds it.
     */
    @Test
    void aPromptSentDuringAWayBackWaitsInTheComposer() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = start(sessions, "held", true, "");
        Path tree = Path.of(r.worktreeFolder());
        commitIn(tree, "b.txt", "b\n", "add b");
        List<Long> sentDuring = new ArrayList<>();
        List<String> said = new ArrayList<>();
        FxTestSupport.runOnFx(() -> sessions.waysBack.answer = words -> {
            AdeChat chat = sessions.chat(r.id());
            sessions.sendAfterTurn(chat, "too soon");
            said.add(fx.ade().echoText());
            sentDuring.add(chat.transcript().entries().stream()
                    .filter(e -> e instanceof TranscriptEvent.UserPrompt p
                            && p.text().equals("too soon"))
                    .count());
            return Optional.empty(); // Cancel: the hold ends with the way back
        });
        run(AdeSessions.MERGE);
        Await.until(() -> onFx(() -> !sessions.waysBack.busy() && !said.isEmpty()), "the way back ended");
        assertEquals(List.of(0L), sentDuring, "no prompt reached the agent");
        assertEquals(List.of(tr("ade.back.wayBackUnderWay")), said);
        assertEquals(
                "too soon", FxTestSupport.callOnFx(() -> sessions.composer().text()), "it waits in the composer");
    }

    /**
     * #2204 × #2207 (merge rehearsal 2026-12-09, item 8): a hand off that landed while its chat sat on the split
     * view's other side left that side showing the ended chat's transcript; it shows the chat that moved.
     */
    @Test
    void aHandOffThatLandsWhileItsChatIsOnTheOtherSideShowsItThere() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = start(sessions, "", false, "");
        Files.writeString(project.resolve("a.txt"), "one\nmine\n");
        FxTestSupport.runOnFx(() -> sessions.waysBack.answer = words -> {
            sessions.toggleSplit(); // the focus goes to a new, empty side while the hand off runs
            return Optional.of(SessionRecord.WayBack.MERGE);
        });
        run(AdeSessions.HAND_OFF_TO_WORKTREE);
        Await.until(
                () -> onFx(() -> {
                    SessionRecord now = recordOf(sessions, r.id());
                    AdeChat chat = sessions.chat(r.id());
                    return now.worktreeFolder() != null
                            && chat != null
                            && chat.place != null
                            && Path.of(now.worktreeFolder()).equals(chat.place.folder());
                }),
                "the chat goes on in the worktree");
        FxTestSupport.runOnFx(() -> {
            // Asked before the focus goes back: focusing that side selects the chat in the list, which shows it anew.
            assertEquals(r.id(), sessions.otherShownId(), "still on the side the focus left");
            assertTrue(
                    sessions.showsFrom(sessions.chat(r.id())),
                    "that side shows the chat that moved, not the one that ended");
        });
    }

    @Test
    void handOffIsRefusedForAChatWhoseAgentCannotReopenElsewhere() throws Exception {
        AdeSessions sessions = openAde();
        SessionRecord r = start(sessions, "", false, "hello #echo");
        Await.until(
                () -> onFx(() -> {
                    SessionRecord now = recordOf(sessions, r.id());
                    return now.acpSessionId() != null && now.status() == SessionRecord.Status.DONE;
                }),
                "the agent answered");
        run(AdeSessions.HAND_OFF_TO_WORKTREE);
        String why = tr("status.agent.moveOnlyEditora", AcpAgentRegistry.AgentDef.CLAUDE.displayName());
        assertEquals(why, echo());
        assertNull(recordOf(sessions, r.id()).worktreeFolder());
        // M6 Pauta P5 (KBD-04): the header's Branch menu grays the row with the reason as it opens.
        FxTestSupport.runOnFx(() -> {
            javafx.scene.control.MenuButton menu = sessions.header().crumb();
            menu.getOnShowing().handle(new Event(javafx.scene.control.MenuButton.ON_SHOWING));
            MenuItem row = menu.getItems().stream()
                    .filter(i -> AdeSessions.HAND_OFF_TO_WORKTREE.equals(i.getUserData()))
                    .findFirst()
                    .orElseThrow();
            assertTrue(row.isDisable(), "grayed");
            assertEquals(why, RowReasons.reasonOf(row), "saying why");
        });
    }

    /** M6 Pauta P5 (KBD-04): the Session menu's ways back and Hand off rows are grayed with a reason, not just refused. */
    @Test
    void theSessionMenuGraysWaysBackThatCannotActWithTheReason() throws Exception {
        org.junit.jupiter.api.Assumptions.assumeFalse(
                com.editora.command.KeymapManager.isMac(), "the macOS system menu bar can only disable a row");
        AdeSessions sessions = openAde();
        start(sessions, "", false, "");
        MenuItem merge = sessionRow(AdeSessions.MERGE);
        MenuItem back = sessionRow(AdeSessions.HAND_OFF_TO_PROJECT);
        MenuItem away = sessionRow(AdeSessions.HAND_OFF_TO_WORKTREE);
        FxTestSupport.runOnFx(() -> {
            assertTrue(
                    merge.getStyleClass().contains(MainMenuBar.UNAVAILABLE), "Merge grayed on a project-folder chat");
            assertEquals(
                    tr("ade.back.noWorktree"),
                    ((CustomMenuItem) merge).getContent().getAccessibleHelp());
            assertEquals(
                    tr("ade.handoff.notInWorktree"),
                    ((CustomMenuItem) back).getContent().getAccessibleHelp());
            assertFalse(away.getStyleClass().contains(MainMenuBar.UNAVAILABLE), "Hand Off to Worktree can act");
        });
        // Chosen anyway, a grayed row says why in the echo area instead of running.
        FxTestSupport.runOnFx(merge::fire);
        assertEquals(
                tr("status.commandUnavailable", tr("command.ade.session.merge"), tr("ade.back.noWorktree")), echo());
    }

    /**
     * ACC-01: every control of the header has a name, for a project-folder chat, a worktree chat (with its Branch
     * menu's rows) and a worktree whose branch is not known; the window's sweep opens no chat, so never meets it.
     */
    @Test
    void everyControlOfTheHeaderHasAName() throws Exception {
        AdeSessions sessions = openAde();
        AccessibleNames names = new AccessibleNames();
        start(sessions, "", false, "");
        Await.until(() -> onFx(() -> !sessions.header().branchText().isEmpty()), "the project's branch read");
        FxTestSupport.runOnFx(() -> {
            names.scene(sessions.header().getScene(), "the header of a project-folder chat");
            sessions.header().crumb().getOnShowing().handle(new Event(Menu.ON_SHOWING));
            names.rows(sessions.header().crumb().getItems(), "the Branch menu of a project-folder chat");
            sessions.header().fillMoreForTest();
            names.rows(sessions.header().menu().getItems(), "⋯ of a project-folder chat");
        });
        SessionRecord tree = start(sessions, "named", true, "");
        FxTestSupport.runOnFx(() -> {
            names.scene(sessions.header().getScene(), "the header of a worktree chat");
            sessions.header().crumb().getOnShowing().handle(new Event(Menu.ON_SHOWING));
            names.rows(sessions.header().crumb().getItems(), "the Branch menu of a worktree chat");
            sessions.header().fillMoreForTest();
            names.rows(sessions.header().menu().getItems(), "⋯ of a worktree chat");
            // A worktree whose branch the record does not know: no empty link to tab to.
            sessions.header()
                    .show(
                            tree.withWorktree(tree.worktreeFolder(), null, tree.baseBranch()),
                            Path.of(java.util.Objects.requireNonNull(tree.worktreeFolder())));
            names.scene(sessions.header().getScene(), "the header of a worktree with no branch");
        });
        assertTrue(names.controls > 5, "the walk found the header's controls: " + names.controls);
        assertEquals(java.util.Map.of(), names.unnamed(), "every header control has an accessible name (ACC-01)");
    }

    @Test
    void eachCommandSaysWhyWhenItDoesNotApply() throws Exception {
        AdeSessions sessions = openAde();
        run(AdeSessions.SESSION_REVIEW);
        assertEquals(tr("ade.session.noneOpen"), echo(), "no chat shown");

        SessionRecord here = start(sessions, "", false, "");
        run(AdeSessions.MERGE);
        assertEquals(tr("ade.back.noWorktree"), echo());
        run(AdeSessions.HAND_OFF_TO_PROJECT);
        assertEquals(tr("ade.handoff.notInWorktree"), echo());

        SessionRecord tree = start(sessions, "w", true, "");
        run(AdeSessions.HAND_OFF_TO_WORKTREE);
        assertEquals(tr("status.agent.moveAlready", tree.branch()), echo());
        FxTestSupport.runOnFx(() -> sessions.chat(tree.id()).transcript().add(new TranscriptEvent.Busy(true)));
        run(AdeSessions.CHERRY_PICK);
        assertEquals(tr("ade.back.turnRunning"), echo(), "never while its turn runs");
        // Push too: it would commit the files the turn is still writing (ADE full review 2026-12-10, W1).
        run(AdeSessions.PUSH);
        assertEquals(tr("ade.back.turnRunning"), echo(), "no push while its turn runs");
        run(AdeSessions.HAND_OFF_TO_PROJECT);
        assertEquals(tr("status.agent.moveBusy"), echo());
        FxTestSupport.runOnFx(() -> sessions.chat(tree.id()).transcript().add(new TranscriptEvent.Busy(false)));
        assertNull(recordOf(sessions, here.id()).wayBack(), "nothing went back");
        assertEquals(tree.worktreeFolder(), recordOf(sessions, tree.id()).worktreeFolder(), "nothing moved");
    }

    @Test
    void wordsOfAPushAndAHandOffSayWhatHappens() {
        AdeWaysBack.Plan push = new AdeWaysBack.Plan(
                AdeWaysBack.Kind.PUSH,
                Path.of("/r"),
                "agent/x",
                "main",
                "h",
                "b",
                List.of(new AdeWaysBack.Commit("1", "one")),
                List.of(),
                List.of("u.txt"),
                null,
                List.of(),
                "origin",
                "",
                1,
                null);
        AdeWaysBackFlow.Words words = AdeWaysBackFlow.words(push, SessionRecord.WayBack.MERGE, "Fix it");
        assertFalse(words.styles());
        assertEquals(tr("ade.back.push.header", "agent/x", "origin"), words.header());
        assertEquals(
                List.of(
                        tr("ade.back.ask.commits", 1),
                        "  • one",
                        tr("ade.back.ask.uncommitted", 1),
                        "  • u.txt", // named, not only counted (W11)
                        tr("ade.back.ask.pushNew", "agent/x", "origin")),
                words.lines());
        assertEquals("Fix it", words.message(), "the commit message asked for, prefilled with the title (W16)");

        AdeHandOff.ToProject back = new AdeHandOff.ToProject(List.of(), null);
        assertEquals(
                List.of(tr("ade.handoff.ask.noFiles", "agent/x"), tr("ade.handoff.ask.keeps", "agent/x")),
                AdeWaysBackFlow.toProjectWords(back, "agent/x", Path.of("/p")).lines());
        assertEquals("+3 −1", AdeSessionHeader.counts(3, 1, false));
        assertEquals("+3+ −1+", AdeSessionHeader.counts(3, 1, true));
    }

    private static void run(List<MenuItem> rows, String id) {
        rows.stream()
                .filter(i -> id.equals(i.getUserData()))
                .findFirst()
                .orElseThrow()
                .fire();
    }

    /** The breadcrumb's Branch menu, by command. */
    private static List<String> commands(AdeSessionHeader header) {
        List<String> out = new ArrayList<>();
        for (MenuItem item : header.crumb().getItems()) {
            if (item.getUserData() instanceof String id) {
                out.add(id);
            }
        }
        return out;
    }

    static String git(Path dir, String... args) throws Exception {
        return AdeWaysBackTest.git(dir, args);
    }
}
