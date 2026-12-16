package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.UnaryOperator;

import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import com.editora.command.KeymapManager;
import com.editora.github.ChecksParser;
import com.editora.github.Forge;
import com.editora.github.PrDraft;
import com.editora.process.ProcessRunner;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptModel;
import com.editora.testkit.Await;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ADE's PR pane, banner, watch and Open PR (docs/ade-side-panes.md, "The PR pane") against a fake forge: what the
 * pane shows with and without a pull request, Open PR's question and each way it can fail, the banner and its Fix
 * checks, the merge seen, and no poll while the chat or the window is out of sight.
 */
@Tag("fx")
class AdePrFxTest {

    private static final Path FOLDER = Path.of("/work/agent-fix");

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    private final FakePrHost host = new FakePrHost();
    private final AtomicBoolean focused = new AtomicBoolean(true);
    private final List<String> events = new ArrayList<>();

    private static boolean onFx(java.util.concurrent.Callable<Boolean> check) {
        try {
            return FxTestSupport.callOnFx(check);
        } catch (Exception e) {
            return false;
        }
    }

    private AdePrWatch watch() {
        AdePrWatch w = new AdePrWatch(host, focused::get, new AdePrWatch.Events() {
            @Override
            public void adopt(SessionRecord record, int number, Forge forge) {
                events.add("adopt " + number + " " + forge.id());
            }

            @Override
            public void merged(SessionRecord record) {
                events.add("merged " + record.id());
            }
        });
        w.delayForTest = 20;
        return w;
    }

    private static SessionRecord chat(int pr) {
        return SessionRecord.create("claude", "/work/p", "Fix the parser", 1L)
                .withWorktree(FOLDER.toString(), "agent/fix", "main")
                .withLastRecap("Fixed the off-by-one.")
                .withPullRequest(pr, pr > 0 ? "github" : null);
    }

    /** An echo area that keeps what it was told. */
    static final class Echo implements AdeWindow.Echo {
        final List<String> said = new ArrayList<>();
        final List<String> errors = new ArrayList<>();

        @Override
        public void say(@Nullable String text) {
            if (text != null) {
                said.add(text);
            }
        }

        @Override
        public void sayWithAction(String text, String action, Runnable run) {
            said.add(text);
        }

        @Override
        public void error(String text) {
            errors.add(text);
        }
    }

    // --- the pane --------------------------------------------------------------------------------------------------

    private static String visibleText(AdePrPane pane) {
        StringBuilder out = new StringBuilder();
        pane.view().lookupAll(".label").forEach(n -> {
            if (n instanceof Label l && l.isVisible() && l.getText() != null) {
                out.append(l.getText()).append('\n');
            }
        });
        return out.toString();
    }

    @Test
    void withNoPullRequestThePaneShowsTheBranchAgainstItsBaseAndOpenPr() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdePrWatch w = watch();
            AdePrPane pane = new AdePrPane(w, host, s -> {});
            pane.follow(new TranscriptModel());
            String empty = visibleText(pane);
            assertTrue(empty.contains(tr("ade.folderPane.noSession")), empty);

            host.branch = new AdePr.Branch(null, "agent/fix", "main", 3, 1, "", 0, "origin", "");
            w.follow(chat(0), FOLDER);
            String text = visibleText(pane);
            assertTrue(text.contains(tr("ade.pr.branch.against", "agent/fix", "main", 3, 1)), text);
            assertTrue(text.contains(tr("ade.pr.branch.notPushed", "origin")), text);
            assertTrue(text.contains(tr("ade.pr.none")), text);
            assertTrue(pane.view().lookupAll(".button").stream()
                    .anyMatch(n -> n.isVisible()
                            && n instanceof javafx.scene.control.Button b
                            && b.getText().equals(tr("ade.pr.openPr"))));

            host.branch = new AdePr.Branch(null, "agent/fix", "main", 3, 0, "origin/agent/fix", 0, "origin", "");
            w.refresh();
            assertTrue(visibleText(pane).contains(tr("ade.pr.branch.pushed", "origin/agent/fix")));
            host.branch = new AdePr.Branch(null, "agent/fix", "main", 3, 0, "origin/agent/fix", 2, "origin", "");
            w.refresh();
            assertTrue(visibleText(pane).contains(tr("ade.pr.branch.unpushed", 2, "origin/agent/fix")));
            w.dispose();
        });
    }

    /**
     * P7 of docs/ade-redesign-proposals-2026-12-12.md: the empty PR pane offers Open PR as its next action only when
     * the branch has commits to propose; with none ahead of its base it shows the branch alone.
     */
    @Test
    void openPrIsOfferedOnlyWhenTheBranchHasCommits() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdePrWatch w = watch();
            AdePrPane pane = new AdePrPane(w, host, s -> {});
            pane.follow(new TranscriptModel());
            java.util.function.BooleanSupplier offered = () -> pane.view().lookupAll(".button").stream()
                    .anyMatch(n -> n.isVisible()
                            && n instanceof javafx.scene.control.Button b
                            && b.getText().equals(tr("ade.pr.openPr")));
            host.branch = new AdePr.Branch(null, "agent/fix", "main", 0, 0, "", 0, "origin", "");
            w.follow(chat(0), FOLDER);
            assertFalse(offered.getAsBoolean(), "no commit to propose: no Open PR");
            host.branch = new AdePr.Branch(null, "agent/fix", "main", 1, 0, "", 0, "origin", "");
            w.refresh();
            assertTrue(offered.getAsBoolean(), "a commit ahead: Open PR");
            w.dispose();
        });
    }

    @Test
    void withAPullRequestThePaneShowsItsTitleStateChecksAndComments() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdePrWatch w = watch();
            AdePrPane pane = new AdePrPane(w, host, s -> {});
            pane.follow(new TranscriptModel());
            host.status = FakePrHost.open(12, FakePrHost.check("build", "fail"), FakePrHost.check("lint", "pass"));
            host.branch =
                    new AdePr.Branch(Path.of("/work"), "agent/fix", "main", 1, 0, "origin/agent/fix", 0, "origin", "");
            w.follow(chat(12), FOLDER);
            assertTrue(host.calls.contains("status 12 threads"), host.calls.toString());
            String text = visibleText(pane);
            assertTrue(text.contains(tr("ade.pr.where", "#12")), text);
            assertTrue(text.contains("Fix the parser"), text);
            assertTrue(text.contains(tr("ade.pr.state.open")), text);
            ListView<?> checks =
                    (ListView<?>) pane.view().lookupAll(".list-view").toArray()[0];
            assertEquals(2, checks.getItems().size());
            assertEquals("✗", AdePrPane.glyph("fail"), "a failed check has a shape of its own");

            @SuppressWarnings("unchecked")
            ListView<com.editora.github.PrThreads.Thread> comments = (ListView<com.editora.github.PrThreads.Thread>)
                    pane.view().lookupAll(".list-view").toArray()[1];
            assertEquals(1, comments.getItems().size());
            comments.getSelectionModel().select(0);
            comments.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
            assertEquals(List.of(Path.of("/work/src/A.java") + ":7"), host.opened, "Enter opens the comment's line");

            pane.openInIde();
            assertEquals("pr github 12", host.opened.get(1), "Open in IDE goes to the IDE's PR view");
            assertTrue(pane.copySelected(), "Copy takes the selected comment");
            assertEquals(
                    AdePrPane.commentText(comments.getItems().get(0)),
                    Clipboard.getSystemClipboard().getString());
            assertNotNull(comments.getContextMenu(), "the comments have a right-click menu (MENU-05)");
            w.dispose();
        });
    }

    /**
     * What the pull request's page says shows under its state: who opened it, its size, the conflicts (in red, with a
     * glyph), its reviews, its labels, and its description folded to a few lines with Show more.
     */
    @Test
    void thePaneShowsWhatThePullRequestsPageSays() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdePrWatch w = watch();
            AdePrPane pane = new AdePrPane(w, host, s -> {});
            pane.setNowSeconds(
                    () -> java.time.Instant.parse("2026-12-16T20:31:00Z").getEpochSecond());
            pane.follow(new TranscriptModel());
            com.editora.github.PrFacts f = new com.editora.github.PrFacts(
                    "2026-12-16T18:31:00Z",
                    "2026-12-16T18:31:00Z",
                    11,
                    com.editora.github.PrWatchAnswer.Mergeable.CONFLICTING,
                    com.editora.github.PrFacts.MergeState.DIRTY,
                    com.editora.github.PrFacts.ReviewDecision.NONE,
                    List.of(),
                    List.of("lin"),
                    List.of("ade"),
                    List.of(),
                    "",
                    false);
            String body = "## What changes\n\n" + "- a line\n".repeat(20);
            com.editora.github.PrViewParser.PrDetail d = new com.editora.github.PrViewParser.PrDetail(
                    12,
                    "Fix the parser",
                    body,
                    "ada",
                    "main",
                    "agent/fix",
                    "OPEN",
                    "https://github.com/o/r/pull/12",
                    973,
                    197,
                    "abc",
                    false,
                    f);
            host.status = new AdePr.Status(d, List.of(), List.of(), "");
            w.follow(chat(12), FOLDER);
            List<String> lines = pane.factLines();
            assertTrue(lines.get(0).startsWith(tr("ade.pr.meta.openedBy", "ada")), lines.toString());
            assertEquals(AdePrPane.sizeText(Forge.GITHUB, d), lines.get(1));
            assertEquals("✗  " + tr("ade.pr.merge.dirty", "main"), lines.get(2));
            assertEquals(tr("ade.pr.review.waiting", "lin"), lines.get(3));
            assertEquals(tr("ade.pr.labels", "ade"), lines.get(4));
            Label merge = (Label) pane.view().lookup(".ade-pr-merge");
            assertTrue(
                    merge.getStyleClass().contains("ade-pr-merge-conflict"),
                    merge.getStyleClass().toString());
            assertEquals(tr("ade.pr.merge.dirty", "main"), merge.getAccessibleText(), "no glyph read aloud");

            assertTrue(visibleText(pane).contains(tr("ade.pr.description")));
            String folded = pane.descriptionShown();
            assertTrue(folded.length() < body.strip().length(), "a long description is folded: " + folded);
            assertTrue(pane.descriptionToggle().isVisible());
            pane.descriptionToggle().fire();
            assertEquals(body.strip(), pane.descriptionShown(), "Show more shows all of it");
            assertEquals(tr("github.review.showLess"), pane.descriptionToggle().getText());
            pane.descriptionToggle().fire();
            assertEquals(folded, pane.descriptionShown(), "Show less folds it again");
            pane.descriptionToggle().fire();

            w.refresh(); // the same description again: it stays as the user left it
            assertEquals(body.strip(), pane.descriptionShown());

            com.editora.github.PrViewParser.PrDetail brief = new com.editora.github.PrViewParser.PrDetail(
                    12, "Fix the parser", "One line.", "ada", "main", "agent/fix", "OPEN", "u", 1, 1, "abc", false, f);
            host.status = new AdePr.Status(brief, List.of(), List.of(), "");
            w.refresh();
            assertEquals("One line.", pane.descriptionShown(), "a short description shows whole");
            assertFalse(pane.descriptionToggle().isVisible(), "with no Show more");

            host.status = AdePr.Status.NONE;
            w.follow(chat(0), FOLDER);
            assertEquals(List.of("", "", "", "", ""), pane.factLines(), "no pull request: none of it");
            assertEquals("", pane.descriptionShown());
            assertFalse(visibleText(pane).contains(tr("ade.pr.description")));
            w.dispose();
        });
    }

    /**
     * The report's case: a chat started from one branch (its base) whose pull request goes into another. The branch
     * line said "ahead 1, behind 0" against the chat's base while GitHub counted against the pull request's; the
     * branch is now read again against the base the pull request merges into.
     */
    @Test
    void aPullRequestIntoAnotherBaseCountsTheBranchAgainstThatBase() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdePrWatch w = watch();
            AdePrPane pane = new AdePrPane(w, host, s -> {});
            pane.follow(new TranscriptModel());
            com.editora.github.PrViewParser.PrDetail d = new com.editora.github.PrViewParser.PrDetail(
                    12,
                    "Fix the parser",
                    "",
                    "ada",
                    "master",
                    "agent/fix",
                    "OPEN",
                    "https://github.com/o/r/pull/12",
                    1,
                    1,
                    "abc");
            host.status = new AdePr.Status(d, List.of(), List.of(), "");
            w.follow(chat(12), FOLDER); // the chat's base is main
            assertEquals(List.of("main", "master"), host.branchBases, "read against main, then the PR's master");
            w.refresh();
            assertEquals("master", host.branchBases.getLast(), "a refresh reads against the PR's base at once");
            int reads = host.branchBases.size();
            w.refresh();
            assertEquals(reads + 1, host.branchBases.size(), "one read per refresh, not one per answer");

            host.status = new AdePr.Status(
                    new com.editora.github.PrViewParser.PrDetail(
                            12, "Fix the parser", "", "ada", "", "agent/fix", "OPEN", "u", 1, 1, "abc"),
                    List.of(),
                    List.of(),
                    "");
            w.refresh();
            assertEquals("main", host.branchBases.getLast(), "a pull request that names no base: the chat's");
            w.dispose();
        });
    }

    private static List<String> visibleButtons(AdePrPane pane) {
        List<String> out = new ArrayList<>();
        pane.view().lookupAll(".button").forEach(n -> {
            if (n instanceof javafx.scene.control.Button b && b.isVisible() && b.isManaged()) {
                out.add(b.getText());
            }
        });
        return out;
    }

    /**
     * ADE UI/UX review 2026-12-11, W27: Enter on a check opens its log, Open in Browser opens the pull request, and Open
     * in IDE shows only with a pull request. W24: Ask the Agent on a failed check drafts Fix checks' prompt for that
     * check, with its log, in the composer; nothing is sent.
     */
    @Test
    void aChecksLogOpensWithEnterAndAskTheAgentDraftsItsFix() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdePrWatch w = watch();
            List<String> urls = new ArrayList<>();
            List<String> drafted = new ArrayList<>();
            AdePrPane pane = new AdePrPane(w, host, s -> {}, urls::add);
            pane.setAsk(drafted::add);
            pane.follow(new TranscriptModel());
            host.branch = new AdePr.Branch(null, "agent/fix", "main", 3, 1, "", 0, "origin", "");
            w.follow(chat(0), FOLDER);
            List<String> none = visibleButtons(pane);
            assertFalse(
                    none.contains(tr("ade.folderPane.openInIde")),
                    "no pull request: nothing to open in the IDE " + none);
            assertFalse(none.contains(tr("ade.pr.openInBrowser")), none.toString());
            assertFalse(pane.askAgent(), "no pull request: nothing to ask about");

            ChecksParser.CheckRun build = FakePrHost.check("build", "fail");
            host.status = FakePrHost.open(12, FakePrHost.check("lint", "pass"), build);
            host.branch =
                    new AdePr.Branch(Path.of("/work"), "agent/fix", "main", 1, 0, "origin/agent/fix", 0, "origin", "");
            host.log = "error: expected 3";
            w.follow(chat(12), FOLDER);
            List<String> some = visibleButtons(pane);
            assertTrue(some.contains(tr("ade.folderPane.openInIde")), some.toString());
            assertTrue(some.contains(tr("ade.pr.openInBrowser")), some.toString());
            pane.openInBrowser();
            assertEquals(List.of("https://github.com/o/r/pull/12"), urls);

            @SuppressWarnings("unchecked")
            ListView<ChecksParser.CheckRun> checks = (ListView<ChecksParser.CheckRun>)
                    pane.view().lookupAll(".list-view").toArray()[0];
            int lint = checks.getItems().indexOf(FakePrHost.check("lint", "pass"));
            checks.getSelectionModel().select(lint);
            checks.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
            assertEquals(build.link(), urls.getLast(), "Enter on a check opens its log");

            assertTrue(pane.askAgent(), "a passing check selected: the failed one is asked about");
            assertEquals(1, drafted.size());
            assertTrue(drafted.getFirst().startsWith(tr("ade.pr.fix.prompt", "#12", "build")), drafted.getFirst());
            assertTrue(drafted.getFirst().contains("error: expected 3"), "with its log");
            assertTrue(host.calls.contains("log 1"), "the log of that one check: " + host.calls);
            assertTrue(host.created.isEmpty() && host.calls.stream().noneMatch(c -> c.startsWith("comment")));
            w.dispose();
        });
    }

    private static com.editora.github.PrThreads.Thread thread(String id, int line, boolean resolved, boolean outdated) {
        return new com.editora.github.PrThreads.Thread(
                id,
                "src/" + id + ".java",
                false,
                line,
                line,
                resolved,
                outdated,
                List.of(new com.editora.github.PrThreads.Comment("rev", "Look at " + id, "", "")),
                5);
    }

    @Test
    void theRenderedPaneDrawsEachCheckAndCommentAndKeepsTheSelectedComment() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdePrWatch w = watch();
            AdePrPane pane = new AdePrPane(w, host, s -> {});
            javafx.scene.Scene scene = new javafx.scene.Scene(new javafx.scene.layout.StackPane(pane.view()), 420, 900);
            pane.follow(new TranscriptModel());
            AdePr.Status open = FakePrHost.open(
                    12,
                    FakePrHost.check("build", "fail"),
                    FakePrHost.check("lint", "pass"),
                    FakePrHost.check("windows", "pending"),
                    FakePrHost.check("mac", "cancel"),
                    FakePrHost.check("docs", "skipping"));
            host.status = new AdePr.Status(
                    open.pr(),
                    open.runs(),
                    List.of(
                            thread("Done", 3, true, false),
                            thread("Old", 0, false, true),
                            open.threads().get(0)),
                    "");
            w.follow(chat(12), FOLDER);
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            List<String> cells = pane.view().lookupAll(".list-cell").stream()
                    .map(n -> ((javafx.scene.control.ListCell<?>) n).getText())
                    .filter(t -> t != null && !t.isEmpty())
                    .toList();
            assertTrue(cells.contains("✗  build"), cells.toString());
            assertTrue(cells.contains("✓  lint"), cells.toString());
            assertTrue(cells.contains("○  windows"), cells.toString());
            assertTrue(cells.contains("✗  mac"), "a cancelled check: " + cells);
            assertEquals("–", AdePrPane.glyph("skipping"), "a skipped check");
            assertTrue(cells.stream().anyMatch(c -> c.contains(tr("ade.pr.comment.resolved"))), cells.toString());
            assertTrue(cells.stream().anyMatch(c -> c.contains(tr("ade.pr.comment.outdated"))), cells.toString());

            @SuppressWarnings("unchecked")
            ListView<com.editora.github.PrThreads.Thread> comments = (ListView<com.editora.github.PrThreads.Thread>)
                    pane.view().lookupAll(".list-view").toArray()[1];
            assertEquals("Done", comments.getItems().get(2).id(), "unresolved first, the resolved one last");
            pane.focus();
            assertEquals(0, comments.getSelectionModel().getSelectedIndex(), "focus selects the first comment");
            comments.getSelectionModel().select(2);
            String kept = comments.getSelectionModel().getSelectedItem().id();
            w.refresh();
            assertEquals(kept, comments.getSelectionModel().getSelectedItem().id(), "a redraw keeps the selection");

            @SuppressWarnings("unchecked")
            ListView<ChecksParser.CheckRun> checks = (ListView<ChecksParser.CheckRun>)
                    pane.view().lookupAll(".list-view").toArray()[0];
            checks.getSelectionModel().select(1);
            checks.getContextMenu().getItems().stream()
                    .filter(i ->
                            "edit.copy".equals(com.editora.editor.MenuChords.commandOf(i))) // Copy shows Copy's chord
                    .findFirst()
                    .orElseThrow()
                    .fire();
            assertEquals("lint", Clipboard.getSystemClipboard().getString(), "Copy on a check copies its name");

            comments.getSelectionModel().clearSelection();
            int before = host.opened.size();
            pane.openSelected();
            assertEquals(before, host.opened.size(), "no comment selected: nothing opens");
            assertFalse(pane.copySelected(), "nor is anything copied");
            w.dispose();
        });
    }

    /**
     * M6 Windows smoke W4: with no session the head held "No session is open. Open one to see its fold…" and pressed
     * Refresh and Open in IDE to "…". The head is empty, the note says it, and the buttons keep their words. M6 smoke
     * S10: in a repository with no remote, "The repository has no remote." and "…no remote to push to." both showed,
     * under an Open PR that looked available.
     */
    @Test
    void withNoSessionTheHeadIsEmptyAndANoRemoteIsSaidOnce() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdePrWatch w = watch();
            AdePrPane pane = new AdePrPane(w, host, s -> {});
            pane.follow(new TranscriptModel());
            Label where = FxTestSupport.field(pane, "where");
            javafx.scene.control.Button refresh = FxTestSupport.field(pane, "refresh");
            javafx.scene.control.Button openInIde = FxTestSupport.field(pane, "openInIde");
            javafx.scene.control.Button open = FxTestSupport.field(pane, "open");
            assertEquals("", where.getText(), "no session: an empty head");
            assertTrue(visibleText(pane).contains(tr("ade.folderPane.noSession")), "the note says it");
            assertEquals(javafx.scene.layout.Region.USE_PREF_SIZE, refresh.getMinWidth());
            assertEquals(javafx.scene.layout.Region.USE_PREF_SIZE, openInIde.getMinWidth());

            host.where = new AdePr.Where(null, AdePr.Problem.NO_REMOTE, "");
            host.branch = new AdePr.Branch(null, "agent/fix", "main", 1, 0, "", 0, "", "");
            w.follow(chat(0), FOLDER);
            String text = visibleText(pane);
            assertTrue(text.contains(tr("ade.pr.problem.noRemote")), text);
            assertFalse(text.contains(tr("ade.pr.branch.noRemote")), "said once: " + text);
            assertTrue(open.isDisabled(), "Open PR could only say the same again");
            w.dispose();
        });
    }

    @Test
    void theNoteSaysWhatStandsInTheWay() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdePrWatch w = watch();
            AdePrPane pane = new AdePrPane(w, host, s -> {});
            pane.follow(new TranscriptModel());

            w.follow(chat(0), null);
            assertTrue(visibleText(pane).contains(tr("ade.folderPane.noFolder")), visibleText(pane));
            pane.focus();

            host.where = new AdePr.Where(null, AdePr.Problem.NO_REMOTE, "");
            w.follow(chat(0), FOLDER);
            assertTrue(visibleText(pane).contains(tr("ade.pr.problem.noRemote")), visibleText(pane));

            host.where = AdePr.Where.on(Forge.GITHUB);
            host.branch = AdePr.Branch.failed("fatal: not a git repository");
            w.refresh();
            assertTrue(visibleText(pane).contains("fatal: not a git repository"), visibleText(pane));
            pane.focus();

            host.branch = new AdePr.Branch(null, "agent/fix", "main", 1, 0, "origin/agent/fix", 0, "origin", "");
            host.status = AdePr.Status.failed("HTTP 502\nretry later");
            w.follow(chat(12), FOLDER);
            assertTrue(visibleText(pane).contains(tr("ade.pr.statusFailed", "HTTP 502")), visibleText(pane));

            host.status = FakePrHost.open(12, FakePrHost.check("lint", "pass"));
            host.status = new AdePr.Status(host.status.pr(), host.status.runs(), List.of(), "");
            w.refresh();
            pane.focus(); // no comments, no Open PR: the checks take the focus
            for (String b : List.of("pass", "fail", "cancel", "pending", "skipping")) {
                assertFalse(AdePrPane.bucketWord(b).isBlank(), b);
            }
            assertEquals(tr("ade.pr.check.skipped"), AdePrPane.bucketWord(null));
            assertEquals("–", AdePrPane.glyph(null));
            w.dispose();
        });
    }

    @Test
    void theHiddenPaneDoesNotListenAndOnlyTheShownPaneDoes() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdePrWatch w = watch();
            AdePanes panes = new AdePanes(new KeymapManager());
            panes.prParts(w, host, s -> {}, null);
            TranscriptModel model = new TranscriptModel();
            panes.follow(model, FOLDER);
            panes.show("pr");
            AdePrPane pane = (AdePrPane) panes.pane("pr");
            assertNotNull(pane);
            assertTrue(pane.listening());
            panes.show("plan");
            assertFalse(pane.listening(), "a pane off screen listens to nothing");
            panes.show("pr");
            assertTrue(pane.listening());
            panes.show(null);
            assertFalse(pane.listening(), "the column hidden: nothing listens");
            w.dispose();
        });
    }

    // --- the watch -------------------------------------------------------------------------------------------------

    @Test
    void anOpenPullRequestIsPolledOnlyWhileItsChatIsShownAndTheWindowHasTheFocus() throws Exception {
        AdePrWatch w = FxTestSupport.callOnFx(this::watch);
        FxTestSupport.runOnFx(() -> {
            host.status = FakePrHost.open(12, FakePrHost.check("build", "pending"));
            w.follow(chat(12), FOLDER);
            assertTrue(w.polling(), "an open pull request is asked again");
        });
        Await.until(() -> host.statusCalls() >= 3, "polled twice more");

        // The window loses the focus: the poll that comes due waits.
        focused.set(false);
        long before = FxTestSupport.callOnFx(host::statusCalls); // after any poll already under way
        Await.until(() -> onFx(w::deferred), "a poll came due and waits for the focus");
        assertEquals(before, host.statusCalls(), "nothing asked while nobody looks");
        focused.set(true);
        FxTestSupport.runOnFx(w::focusChanged);
        assertTrue(host.statusCalls() > before, "the focus back: the waiting poll runs");

        // Another chat shown, then none: nothing is polled.
        FxTestSupport.runOnFx(() -> w.follow(null, null));
        assertFalse(FxTestSupport.callOnFx(w::polling), "no chat shown: no poll timer");
        assertFalse(FxTestSupport.callOnFx(w::deferred), "and none waiting for the focus");
        FxTestSupport.runOnFx(w::dispose);
    }

    @Test
    void aChatWithNoPullRequestAndNoWorktreeBranchNeverAsksTheForge() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdePrWatch w = watch();
            SessionRecord inProject = SessionRecord.create("claude", "/work/p", "t", 1L);
            w.follow(inProject, Path.of("/work/p"));
            assertEquals(0, host.statusCalls(), host.calls.toString());
            assertFalse(w.polling());
            w.dispose();
        });
    }

    @Test
    void aMergedPullRequestIsSaidOnceAndNotPolled() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdePrWatch w = watch();
            host.status = FakePrHost.withState(12, "MERGED");
            w.follow(chat(12), FOLDER);
            w.refresh();
            assertEquals(1, events.stream().filter(e -> e.startsWith("merged")).count(), events.toString());
            assertFalse(w.polling(), "merged: nothing more to ask");
            w.dispose();
        });
    }

    @Test
    void aPullRequestTheAgentOpenedOnTheWorktreeBranchIsAdopted() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdePrWatch w = watch();
            host.status = FakePrHost.open(77);
            w.follow(chat(0), FOLDER);
            assertTrue(host.calls.contains("status 0 threads"), "the branch's own pull request is looked up");
            assertEquals(List.of("adopt 77 github"), events);
            w.dispose();
        });
    }

    @Test
    void anOldMergedOrClosedPullRequestOfAReusedBranchNameIsNotAdoptedNorArchivedOn() throws Exception {
        // ADE full review 2026-12-10, W2: a new chat whose branch name an earlier, merged chat used.
        for (String state : List.of("MERGED", "CLOSED")) {
            events.clear();
            FxTestSupport.runOnFx(() -> {
                AdePrWatch w = watch();
                host.status = FakePrHost.withState(12, state);
                w.follow(chat(0), FOLDER);
                assertEquals(List.of(), events, state + ": nothing adopted, nothing archived");
                assertNull(w.now().status().pr(), state + ": not shown as the chat's pull request");
                assertEquals(0, w.now().number());
                w.dispose();
            });
        }
        assertTrue(AdePrWatch.mayAdopt(FakePrHost.open(3).pr()));
    }

    // --- the banner ------------------------------------------------------------------------------------------------

    @Test
    void theBannerShowsTheStateAndChecksAndOffersFixChecksOnlyWhenACheckFailed() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdePrWatch w = watch();
            AtomicBoolean fixed = new AtomicBoolean();
            AdePrBanner banner = new AdePrBanner(() -> fixed.set(true), () -> {});
            banner.listen(w);
            assertFalse(banner.isVisible(), "no pull request: no banner");

            host.status = FakePrHost.open(12, FakePrHost.check("build", "pass"));
            w.follow(chat(12), FOLDER);
            assertTrue(banner.isVisible());
            assertEquals(AdePr.bannerLine(Forge.GITHUB, host.status), banner.text());
            assertTrue(banner.text().contains("#12"), banner.text());
            assertFalse(banner.fixOffered(), "all passed: nothing to fix");

            host.status = FakePrHost.open(12, FakePrHost.check("build", "fail"));
            w.refresh();
            assertTrue(banner.fixOffered());
            banner.fixButton().fire();
            assertTrue(fixed.get());
            banner.dispose();
            w.dispose();
        });
    }

    // --- the app's host, with no forge client run ----------------------------------------------------------------

    @org.junit.jupiter.api.io.TempDir
    Path tmp;

    private static void git(Path dir, String... args) {
        ProcessRunner.Result r = AdeWorktrees.SYSTEM.run(dir, true, args);
        assertTrue(r.ok(), String.join(" ", args) + ": " + r.message());
    }

    /** What the app's host says of {@code folder}, with GitHub and GitLab support both off: no client is run. */
    private static <T> T ask(java.util.function.BiConsumer<AdePrServices, java.util.function.Consumer<T>> call)
            throws Exception {
        com.editora.config.Settings settings = new com.editora.config.Settings();
        settings.setGithubSupport(false);
        settings.setGitlabSupport(false);
        AdePrServices services = FxTestSupport.callOnFx(() -> new AdePrServices(null, () -> settings));
        AtomicReference<T> got = new AtomicReference<>();
        FxTestSupport.runOnFx(() -> call.accept(services, got::set));
        Await.until(() -> got.get() != null, "the host answered");
        FxTestSupport.runOnFx(services::dispose);
        return got.get();
    }

    @Test
    void theAppsHostSaysWhatTheRepositoryLacksWithoutRunningAForgeClient() throws Exception {
        Path plain = java.nio.file.Files.createDirectories(tmp.resolve("plain"));
        AdePr.Where none = ask((s, done) -> s.where(plain, done));
        assertEquals(AdePr.Problem.NO_REPO, none.problem());

        Path repo = java.nio.file.Files.createDirectories(tmp.resolve("repo"));
        git(repo, "init", "-q", "-b", "main");
        assertEquals(
                AdePr.Problem.NO_REMOTE,
                ask((AdePrServices s, java.util.function.Consumer<AdePr.Where> done) -> s.where(repo, done))
                        .problem());

        git(repo, "remote", "add", "origin", "https://github.com/o/r.git");
        AdePr.Where off = ask((s, done) -> s.where(repo, done));
        assertEquals(AdePr.Problem.NO_FORGE, off.problem());
        assertEquals(tr("ade.pr.problem.forgeOff", "GitHub"), AdePr.problemText(off), "the forge is named: it is off");

        git(repo, "remote", "set-url", "origin", "https://example.org/o/r.git");
        AdePr.Where elsewhere = ask((s, done) -> s.where(repo, done));
        assertEquals(tr("ade.pr.problem.noForge"), AdePr.problemText(elsewhere));
    }

    @Test
    void theAppsHostReadsTheBranchWithGit() throws Exception {
        Path repo = java.nio.file.Files.createDirectories(tmp.resolve("branchy"));
        git(repo, "init", "-q", "-b", "main");
        git(repo, "-c", "user.name=t", "-c", "user.email=t@t", "commit", "-q", "--allow-empty", "-m", "one");
        git(repo, "checkout", "-q", "-b", "agent/x");
        git(repo, "-c", "user.name=t", "-c", "user.email=t@t", "commit", "-q", "--allow-empty", "-m", "two");
        AdePr.Branch b = ask((s, done) -> s.branch(repo, "agent/x", "main", done));
        assertEquals("agent/x", b.name());
        assertEquals(1, b.ahead());
        assertEquals(0, b.behind());
        assertEquals("", b.remote(), "no remote");
        assertEquals(repo.toRealPath(), b.top().toRealPath());
    }

    // --- Open PR ---------------------------------------------------------------------------------------------------

    private record Opened(AdeOpenPr flow, Echo echo, List<UnaryOperator<SessionRecord>> writes) {}

    private Opened openPr(PrDraft.@Nullable Draft answer, AtomicReference<AdeOpenPr.Ask> asked) {
        Echo echo = new Echo();
        List<UnaryOperator<SessionRecord>> writes = new ArrayList<>();
        AdeOpenPr flow =
                new AdeOpenPr(host, () -> echo, () -> null, new KeymapManager(), (id, w) -> writes.add(w), () -> {});
        flow.askForTest = ask -> {
            asked.set(ask);
            return Optional.ofNullable(answer);
        };
        return new Opened(flow, echo, writes);
    }

    @Test
    void openPrAsksFirstThenPushesThenCreatesAndRecordsTheNumber() throws Exception {
        FxTestSupport.runOnFx(() -> {
            host.branch = new AdePr.Branch(null, "agent/fix", "main", 2, 0, "", 0, "origin", "");
            AtomicReference<AdeOpenPr.Ask> asked = new AtomicReference<>();
            Opened o = openPr(new PrDraft.Draft("Edited title", "Edited body"), asked);
            o.flow().open(chat(0), FOLDER);
            AdeOpenPr.Ask ask = asked.get();
            assertNotNull(ask, "asked before anything is pushed");
            assertEquals("Fix the parser", ask.draft().title(), "drafted from the chat's title");
            assertEquals("Fixed the off-by-one.", ask.draft().body(), "and its last recap");
            assertTrue(ask.push(), "the question says the branch is pushed first");
            assertEquals(List.of("where", "branch", "push agent/fix", "create main"), host.calls);
            assertEquals("Edited title", host.created.get(0).title(), "what the user edited is sent");
            assertEquals("Edited body", host.created.get(0).body());
            assertEquals(1, o.writes().size());
            SessionRecord written = o.writes().get(0).apply(chat(0));
            assertEquals(42, written.prNumber());
            assertEquals("github", written.forge());
            assertTrue(
                    o.echo().said.contains(tr("ade.pr.open.created", "#42")),
                    o.echo().said.toString());
            assertFalse(o.flow().running());
        });
    }

    /** W27: with the Draft box ticked the pull request opens as a draft. */
    @Test
    void theDraftBoxOpensTheRequestAsADraft() throws Exception {
        FxTestSupport.runOnFx(() -> {
            host.branch = new AdePr.Branch(null, "agent/fix", "main", 2, 0, "origin/agent/fix", 0, "origin", "");
            Opened o = openPr(new PrDraft.Draft("T", "B"), new AtomicReference<>());
            var seam = o.flow().askForTest;
            o.flow().askForTest = ask -> {
                o.flow().asDraft = true; // what ticking the box does
                return Objects.requireNonNull(seam).apply(ask);
            };
            o.flow().open(chat(0), FOLDER);
            assertTrue(host.created.get(0).draft(), "opened as a draft");
        });
    }

    @Test
    void theQuestionShowsTheDraftWhereItGoesAndThePushAndNeedsATitle() throws Exception {
        AtomicReference<String> content = new AtomicReference<>();
        AtomicReference<Boolean> blankDisabled = new AtomicReference<>();
        Dialogs.answerWith(q -> {
            content.set(q.content());
            javafx.scene.control.TextField title = (javafx.scene.control.TextField)
                    q.dialog().getDialogPane().getContent().lookup(".text-field");
            javafx.scene.Node go = q.dialog()
                    .getDialogPane()
                    .lookupButton(q.dialog().getDialogPane().getButtonTypes().get(0));
            title.setText("");
            blankDisabled.set(go.isDisabled());
            title.setText("  Typed title  ");
            assertNotNull(
                    q.dialog().getDialogPane().getContent().lookup(".check-box"), "W27: the question has a Draft box");
            return q.answers().get(0);
        });
        try {
            FxTestSupport.runOnFx(() -> {
                host.branch = new AdePr.Branch(null, "agent/fix", "main", 2, 0, "", 0, "origin", "");
                Opened o = openPr(null, new AtomicReference<>());
                o.flow().askForTest = null; // the real dialog, answered by the test
                o.flow().open(chat(0), FOLDER);
                assertTrue(content.get().contains("Fix the parser"), "the drafted title: " + content.get());
                assertTrue(content.get().contains(tr("ade.pr.open.willPush", "agent/fix", "origin")), content.get());
                assertTrue(blankDisabled.get(), "no title: the button is off");
                assertEquals("Typed title", host.created.get(0).title(), "the title as typed, trimmed");
                assertFalse(host.created.get(0).draft(), "the Draft box left alone: ready for review");
            });
        } finally {
            Dialogs.answerWith(null);
        }
    }

    @Test
    void noSessionAndACreateWithNoNumberAreSaid() throws Exception {
        FxTestSupport.runOnFx(() -> {
            Opened none = openPr(new PrDraft.Draft("T", "B"), new AtomicReference<>());
            none.flow().open(null, FOLDER);
            assertTrue(
                    none.echo().said.contains(tr("ade.pr.open.noSession")),
                    none.echo().said.toString());
            assertTrue(host.calls.isEmpty(), "nothing asked");

            host.create = new ProcessRunner.Result(0, "created\n", "");
            Opened o = openPr(new PrDraft.Draft("T", "B"), new AtomicReference<>());
            o.flow().open(chat(0), FOLDER);
            assertTrue(
                    o.echo().said.contains(tr("ade.pr.open.createdNoNumber")),
                    o.echo().said.toString());
            assertTrue(o.writes().isEmpty(), "no number: nothing written");
        });
    }

    @Test
    void cancellingTheQuestionPushesAndCreatesNothing() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AtomicReference<AdeOpenPr.Ask> asked = new AtomicReference<>();
            Opened o = openPr(null, asked);
            o.flow().open(chat(0), FOLDER);
            assertNotNull(asked.get());
            assertEquals(List.of("where", "branch"), host.calls, "nothing pushed, nothing created");
            assertTrue(o.writes().isEmpty());
            assertFalse(o.flow().running());
        });
    }

    @Test
    void aPushedBranchIsNotPushedAgain() throws Exception {
        FxTestSupport.runOnFx(() -> {
            host.branch = new AdePr.Branch(null, "agent/fix", "main", 2, 0, "origin/agent/fix", 0, "origin", "");
            AtomicReference<AdeOpenPr.Ask> asked = new AtomicReference<>();
            openPr(new PrDraft.Draft("T", ""), asked).flow().open(chat(0), FOLDER);
            assertFalse(asked.get().push());
            assertEquals(List.of("where", "branch", "create main"), host.calls);
        });
    }

    /** Runs Open PR with the fake as set, and returns the error it said; asserts nothing was pushed or created. */
    private String failure() throws Exception {
        return FxTestSupport.callOnFx(() -> {
            AtomicReference<AdeOpenPr.Ask> asked = new AtomicReference<>();
            Opened o = openPr(new PrDraft.Draft("T", ""), asked);
            o.flow().open(chat(0), FOLDER);
            assertTrue(o.writes().isEmpty(), "no record written");
            assertFalse(o.flow().running());
            assertEquals(1, o.echo().errors.size(), o.echo().errors.toString());
            return o.echo().errors.get(0);
        });
    }

    @Test
    void withNoForgeNoSignInNoClientOrNoRemoteOpenPrSaysWhatIsMissing() throws Exception {
        for (AdePr.Where where : List.of(
                new AdePr.Where(null, AdePr.Problem.NO_REMOTE, ""),
                new AdePr.Where(null, AdePr.Problem.NO_FORGE, ""),
                new AdePr.Where(Forge.GITLAB, AdePr.Problem.NO_FORGE, tr("ade.pr.problem.forgeOff", "GitLab")),
                new AdePr.Where(Forge.GITHUB, AdePr.Problem.NO_CLIENT, ""),
                new AdePr.Where(Forge.GITHUB, AdePr.Problem.NO_AUTH, ""))) {
            host.calls.clear();
            host.where = where;
            assertEquals(AdePr.problemText(where), failure(), where.toString());
            assertEquals(List.of("where"), host.calls, "nothing asked of git or pushed: " + where);
        }
    }

    @Test
    void aBranchWithNothingToOfferOrNoRemoteIsRefusedBeforeTheQuestion() throws Exception {
        host.branch = new AdePr.Branch(null, "agent/fix", "main", 0, 0, "", 0, "origin", "");
        assertEquals(tr("ade.pr.open.nothing", "agent/fix", "main"), failure());
        host.branch = new AdePr.Branch(null, "agent/fix", "main", 2, 0, "", 0, "", "");
        assertEquals(tr("ade.pr.problem.noRemote"), failure());
        host.branch = new AdePr.Branch(null, "", "main", 0, 0, "", 0, "origin", "");
        assertEquals(tr("ade.pr.open.noBranch"), failure());
        assertTrue(host.calls.stream().noneMatch(c -> c.startsWith("push") || c.startsWith("create")));
    }

    @Test
    void aFailedPushCreatesNothingAndAFailedCreateWritesNothing() throws Exception {
        host.branch = new AdePr.Branch(null, "agent/fix", "main", 2, 0, "", 0, "origin", "");
        host.push = new ProcessRunner.Result(1, "", "rejected: non-fast-forward\nmore");
        String pushed = failure();
        assertEquals( // a pattern, not ": " glued in code (UI/UX review 2026-12-11, W15)
                tr("ade.pr.open.withDetail", tr("ade.pr.open.pushFailed", "agent/fix"), "rejected: non-fast-forward"),
                pushed);
        assertTrue(host.calls.stream().noneMatch(c -> c.startsWith("create")));

        host.push = new ProcessRunner.Result(0, "", "");
        host.create = new ProcessRunner.Result(1, "", "a pull request already exists");
        String created = failure();
        assertTrue(created.endsWith("a pull request already exists"), created);
    }

    @Test
    void aChatThatHasAPullRequestIsToldSoAndNothingRuns() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AtomicReference<AdeOpenPr.Ask> asked = new AtomicReference<>();
            Opened o = openPr(new PrDraft.Draft("T", ""), asked);
            o.flow().open(chat(12), FOLDER);
            assertNull(asked.get());
            assertTrue(host.calls.isEmpty());
            assertEquals(List.of(tr("ade.pr.open.exists", "#12")), o.echo().said);
        });
    }
}
