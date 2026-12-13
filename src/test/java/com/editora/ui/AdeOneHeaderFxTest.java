package com.editora.ui;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;

import com.editora.claudecli.ClaudePlanUsage;
import com.editora.claudecli.ClaudeStream;
import com.editora.editor.ControlNames;
import com.editora.git.GitChanges;
import com.editora.git.GitService;
import com.editora.session.SessionRecord;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * P9 of docs/ade-redesign-proposals-2026-12-12.md, "One header, not three rows of chrome": the session header on its
 * own, over a host of the test's own. The title edited in place (Enter saves, Esc cancels), the breadcrumb chip and its
 * Branch menu, the state pill (working with a clock that advances, needs you, done) and its clock laying out nothing
 * but its label, Review's count of files, the usage ring, and ⋯ holding every action the header had. The window's half
 * (the title bar, the echo area) is in {@link AdeSessionHeaderFxTest}.
 */
@Tag("fx")
class AdeOneHeaderFxTest {

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    /** A host that records what the header asks, answering the counts with {@code files} changed files. */
    private static final class FakeHost implements AdeSessionHeader.Host {
        final List<String> ran = new ArrayList<>();
        final List<String> renamed = new ArrayList<>();
        final List<String> copied = new ArrayList<>();
        int files;
        boolean failing;
        AdeSessionHeader.Family family = AdeSessionHeader.Family.NONE;

        @Nullable
        AdeUsageRing ring;

        @Override
        public void changes(Path folder, GitService.ChangesBase base, Consumer<GitChanges.Result> done) {
            List<GitChanges.FileDiff> diffs = new ArrayList<>();
            for (int i = 0; i < files; i++) {
                diffs.add(new GitChanges.FileDiff("f" + i + ".txt", 'M', List.of(), List.of(), 2, 1, false, false));
            }
            done.accept(new GitChanges.Result(diffs, false, ""));
        }

        @Override
        public void branchOf(Path folder, Consumer<String> done) {
            done.accept("main");
        }

        @Override
        public void run(String id) {
            ran.add(id);
        }

        @Override
        public void copy(String branch, String said) {
            copied.add(branch);
        }

        @Override
        public boolean checksFailing() {
            return failing;
        }

        @Override
        public AdeSessionHeader.Family family(SessionRecord shown) {
            return family;
        }

        @Override
        public void rename(SessionRecord shown, String title) {
            renamed.add(title);
        }

        @Override
        public AdeUsageRing ring() {
            AdeUsageRing made = ring;
            return made != null ? made : new AdeUsageRing();
        }
    }

    private static SessionRecord worktreeSession(String title) {
        return SessionRecord.create("claude", "/p/shop", title, 1L).withWorktree("/p/shop-agent-x", "agent/x", "main");
    }

    /** {@code header} in a laid-out scene of {@code width}, so its controls have skins and sizes. */
    private static StackPane laidOut(AdeSessionHeader header, double width) {
        StackPane root = new StackPane(header);
        Scene scene = new Scene(root, width, 60);
        for (String sheet : AdeChrome.sheets()) {
            scene.getStylesheets().add(sheet);
        }
        root.applyCss();
        for (int i = 0; i < 5 && (i == 0 || root.isNeedsLayout()); i++) {
            root.layout();
        }
        return root;
    }

    private static void press(javafx.scene.Node target, KeyCode code) {
        target.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }

    @Test
    void theTitleIsEditedInPlaceEnterSavesAndEscCancels() throws Exception {
        FakeHost host = new FakeHost();
        FxTestSupport.runOnFx(() -> {
            AdeSessionHeader header = new AdeSessionHeader(host);
            header.show(worktreeSession("Trim the spaces"), Path.of("/p/shop-agent-x"));
            laidOut(header, 1000);
            assertEquals("Trim the spaces", header.titleLabel().getText(), "the header shows the session's title");
            assertTrue(header.titleLabel().isFocusTraversable(), "Tab reaches the title, so F2 can rename it");

            // A click turns the title into a field holding it; Enter saves through the window's rename.
            header.titleLabel()
                    .fireEvent(new javafx.scene.input.MouseEvent(
                            javafx.scene.input.MouseEvent.MOUSE_CLICKED,
                            1,
                            1,
                            1,
                            1,
                            javafx.scene.input.MouseButton.PRIMARY,
                            1,
                            false,
                            false,
                            false,
                            false,
                            true,
                            false,
                            false,
                            true,
                            false,
                            true,
                            null));
            assertTrue(header.editing(), "a click edits the title");
            assertEquals("Trim the spaces", header.titleField().getText());
            header.titleField().setText("  Trim the shelf  ");
            press(header.titleField(), KeyCode.ENTER);
            assertFalse(header.editing(), "Enter ends the edit");
            assertEquals(List.of("Trim the shelf"), host.renamed, "saved, stripped, as named by hand");
            assertEquals("Trim the shelf", header.titleLabel().getText(), "shown at once");

            // F2 on the title edits it again; Esc drops what was typed.
            press(header.titleLabel(), KeyCode.F2);
            assertTrue(header.editing(), "F2 edits the title");
            header.titleField().setText("Something else");
            press(header.titleField(), KeyCode.ESCAPE);
            assertFalse(header.editing(), "Esc ends the edit");
            assertEquals(List.of("Trim the shelf"), host.renamed, "Esc renames nothing");
            assertEquals("Trim the shelf", header.titleLabel().getText());

            // A blank or unchanged title renames nothing.
            press(header.titleLabel(), KeyCode.ENTER);
            header.titleField().setText("   ");
            press(header.titleField(), KeyCode.ENTER);
            assertEquals(List.of("Trim the shelf"), host.renamed, "a blank title renames nothing");
        });
    }

    @Test
    void theBreadcrumbNamesWhereTheSessionWorksAndOpensTheBranchActions() throws Exception {
        FakeHost host = new FakeHost();
        FxTestSupport.runOnFx(() -> {
            AdeSessionHeader header = new AdeSessionHeader(host);
            header.show(worktreeSession("t"), Path.of("/p/shop-agent-x"));
            assertEquals("shop · agent/x ← main", header.crumb().getText());
            String tip = ControlNames.tipText(header.crumb());
            assertNotNull(tip);
            assertTrue(
                    tip.startsWith(tr("ade.worktree.made", "agent/x", "main")),
                    "what the status bar said is the chip's tooltip: " + tip);
            header.crumb().getOnShowing().handle(new Event(Menu.ON_SHOWING));
            assertEquals(
                    List.of(
                            AdeSessions.COPY_BRANCH, // was the branch link
                            AdeSessions.COMMIT,
                            AdeSessions.MERGE,
                            AdeSessions.CHERRY_PICK,
                            AdeSessions.PUSH,
                            AdeSessions.OPEN_PR,
                            AdeSessions.FIX_CHECKS,
                            AdeSessions.HAND_OFF_TO_PROJECT,
                            AdeSessions.SESSION_OPEN_IN_IDE),
                    ids(header.crumb().getItems()));
            row(header.crumb().getItems(), AdeSessions.COPY_BRANCH).fire();
            assertEquals(List.of("agent/x"), host.copied, "Copy Branch Name copies this header's branch");
            row(header.crumb().getItems(), AdeSessions.MERGE).fire();
            assertEquals(List.of(AdeSessions.MERGE), host.ran, "a row runs its command");
            MenuItem fix = row(header.crumb().getItems(), AdeSessions.FIX_CHECKS);
            assertFalse(fix.isVisible(), "no failing check: no Fix Checks");
            host.failing = true;
            header.crumb().getOnShowing().handle(new Event(Menu.ON_SHOWING));
            assertTrue(fix.isVisible(), "a failing check: Fix Checks");

            // In the project folder: the project and the branch checked out there.
            header.show(SessionRecord.create("claude", "/p/shop", "t", 1L), Path.of("/p/shop"));
            assertEquals("shop · main", header.crumb().getText());
            assertEquals(
                    tr("ade.header.crumb.project", "main"),
                    ControlNames.tipText(header.crumb()).lines().findFirst().orElse(""));
            assertEquals(
                    List.of(
                            AdeSessions.COPY_BRANCH,
                            AdeSessions.COMMIT,
                            AdeSessions.HAND_OFF_TO_WORKTREE,
                            AdeSessions.SESSION_OPEN_IN_IDE),
                    ids(header.crumb().getItems()));
        });
    }

    @Test
    void theStatePillReflectsTheSessionAndItsClockAdvances() throws Exception {
        AtomicLong now = new AtomicLong(1_000_000L);
        FxTestSupport.runOnFx(() -> {
            AdeStatePill pill = new AdeStatePill(now::get);
            pill.show(SessionRecord.Status.WORKING, now.get() - 7_000);
            assertEquals(tr("ade.state.workingFor", "0:07"), pill.text());
            assertTrue(pill.getStyleClass().contains("ade-state-working"));
            now.addAndGet(5_000);
            pill.tick();
            assertEquals(tr("ade.state.workingFor", "0:12"), pill.text(), "the clock advances");
            now.addAndGet(3_600_000);
            pill.tick();
            assertEquals(tr("ade.state.workingFor", "1:00:12"), pill.text());
            pill.show(SessionRecord.Status.NEEDS_YOU, 0);
            assertEquals(tr("ade.state.needsYou"), pill.text());
            assertTrue(pill.getStyleClass().contains("ade-state-needs-you"));
            assertFalse(pill.getStyleClass().contains("ade-state-working"), "one state at a time");
            pill.show(SessionRecord.Status.DONE, 0);
            assertEquals(tr("ade.state.done"), pill.text());
            pill.show(SessionRecord.Status.FAILED, 0);
            assertEquals(tr("ade.state.failed"), pill.text());
            pill.show(SessionRecord.Status.IDLE, 0);
            assertEquals(tr("ade.state.idle"), pill.text());
            assertFalse(pill.ticking(), "only a working session's clock ticks");
            assertEquals("12:30", AdeStatePill.clock(750_000));
        });

        // In the header: the record's status, the working turn timed from its start, and the clock really running.
        FakeHost host = new FakeHost();
        AdeSessionHeader[] made = new AdeSessionHeader[1];
        FxTestSupport.runOnFx(() -> {
            AdeSessionHeader header = new AdeSessionHeader(host);
            made[0] = header;
            SessionRecord working = worktreeSession("t")
                    .withStatus(SessionRecord.Status.WORKING)
                    .withUpdatedAt(System.currentTimeMillis() - 7_000);
            header.show(working, Path.of("/p/shop-agent-x"));
            laidOut(header, 1000);
            assertTrue(
                    header.statePill().text().startsWith(tr("ade.state.working")),
                    header.statePill().text());
            assertTrue(header.statePill().ticking(), "a working session's clock ticks while the header shows");
            // A later write to the record (its agent's id) during the turn keeps the turn's start.
            long since = header.statePill().since();
            header.show(working.withUpdatedAt(System.currentTimeMillis()), Path.of("/p/shop-agent-x"));
            assertEquals(since, header.statePill().since(), "the same turn keeps its time");
        });
        int ticked = FxTestSupport.callOnFx(() -> made[0].statePill().ticks());
        FxTestSupport.awaitFxCondition(() -> made[0].statePill().ticks() > ticked, "the clock ticked by itself");
        FxTestSupport.runOnFx(() -> {
            AdeSessionHeader header = made[0];
            header.show(worktreeSession("t").withStatus(SessionRecord.Status.NEEDS_YOU), Path.of("/p/shop-agent-x"));
            assertEquals(tr("ade.state.needsYou"), header.statePill().text());
            assertFalse(header.statePill().ticking(), "no clock while it waits on you");
            header.show(worktreeSession("t").withStatus(SessionRecord.Status.DONE), Path.of("/p/shop-agent-x"));
            assertEquals(tr("ade.state.done"), header.statePill().text());
            header.dispose();
        });
    }

    /** No performance regression: a tick changes one label, and the header is not laid out again for it. */
    @Test
    void theClockLaysOutItsLabelAloneNotTheHeader() throws Exception {
        FxTestSupport.runOnFx(() -> {
            AdeSessionHeader header = new AdeSessionHeader(new FakeHost());
            SessionRecord working = worktreeSession("t")
                    .withStatus(SessionRecord.Status.WORKING)
                    .withUpdatedAt(System.currentTimeMillis() - 11_000);
            header.show(working, Path.of("/p/shop-agent-x"));
            StackPane root = laidOut(header, 1000);
            header.statePill().tick();
            root.layout(); // a "0:11" to "0:12" may still be the first wider digit: settle once
            int layouts = header.layouts();
            for (int i = 0; i < 5; i++) {
                header.statePill().tick();
                assertFalse(root.isNeedsLayout(), "a tick must not ask the scene's root for a layout pass");
                root.layout();
            }
            assertEquals(layouts, header.layouts(), "the header was not laid out again by its clock");
            header.dispose();
        });
    }

    @Test
    void reviewShowsTheNumberOfFilesToReview() throws Exception {
        FakeHost host = new FakeHost();
        host.files = 3;
        FxTestSupport.runOnFx(() -> {
            AdeSessionHeader header = new AdeSessionHeader(host);
            header.show(worktreeSession("t"), Path.of("/p/shop-agent-x"));
            assertEquals("3", header.reviewCountText(), "Review's badge counts the files changed against the base");
            assertEquals("+6 −3", header.countsText());
            assertEquals(
                    tr("ade.header.review.accessible", 3), header.reviewButton().getAccessibleText());
            assertTrue(
                    ControlNames.tipText(header.reviewButton()).contains("+6 −3"), "the +N −M are in Review's tooltip");
            header.reviewButton().fire();
            assertEquals(List.of(AdeSessions.SESSION_REVIEW), host.ran);

            host.files = 0;
            header.show(worktreeSession("u"), Path.of("/p/shop-agent-u"));
            assertEquals("", header.reviewCountText(), "nothing to review: no badge");
        });
    }

    @Test
    void theUsageRingShowsThePlansShareOnASessionThatBillsIt() throws Exception {
        Instant at = Instant.parse("2026-12-11T12:00:00Z");
        ClaudePlanUsage store = new ClaudePlanUsage(Clock.fixed(at, ZoneOffset.UTC));
        AdePlanUsage[] usage = new AdePlanUsage[1];
        FakeHost host = new FakeHost();
        AdeSessionHeader[] header = new AdeSessionHeader[1];
        FxTestSupport.runOnFx(() -> {
            usage[0] = new AdePlanUsage(store, () -> at, (text, refused) -> {});
            host.ring = usage[0].ring();
            header[0] = new AdeSessionHeader(host);
            header[0].show(worktreeSession("t"), Path.of("/p/shop-agent-x"));
            assertFalse(header[0].usageRing().isVisible(), "no figures yet: no ring");
        });
        long later = at.plusSeconds(7200).getEpochSecond();
        store.observe(new ClaudeStream.RateLimit(
                "allowed",
                "five_hour",
                List.of(
                        new ClaudeStream.LimitWindow("five_hour", 0.34, later, "allowed", Double.NaN),
                        new ClaudeStream.LimitWindow("seven_day", 0.59, later, "allowed", Double.NaN)),
                false,
                "",
                false));
        FxTestSupport.awaitFxCondition(() -> header[0].usageRing().isVisible(), "the ring shows the figures");
        FxTestSupport.runOnFx(() -> {
            AdeUsageRing ring = header[0].usageRing();
            assertTrue(ring.share() > 0.3 && ring.share() < 0.6, "the share of the window nearest its limit");
            String tip = ControlNames.tipText(ring);
            assertNotNull(tip);
            assertTrue(tip.contains(tr("ade.planUsage.window.session")), tip);
            assertTrue(tip.contains(tr("ade.planUsage.window.week")), tip);
            assertTrue(usage[0].view().isVisible(), "the sidebar's foot keeps its display");
            // A session whose agent does not bill the Claude plan has no ring (C16).
            header[0].show(
                    SessionRecord.create("gemini", "/p/shop", "g", 1L)
                            .withWorktree("/p/shop-agent-g", "agent/g", "main"),
                    Path.of("/p/shop-agent-g"));
            assertFalse(ring.isVisible(), "another agent: no ring");
            usage[0].dispose();
        });
    }

    @Test
    void moreHoldsEveryActionTheHeaderHadEachWithItsCommand() throws Exception {
        FakeHost host = new FakeHost();
        host.failing = true;
        SessionRecord parent = SessionRecord.create("claude", "/p/shop", "The parent", 1L);
        SessionRecord child = SessionRecord.create("claude", "/p/shop", "A side session", 1L);
        host.family = new AdeSessionHeader.Family(parent, List.of(child));
        FxTestSupport.runOnFx(() -> {
            AdeSessionHeader header = new AdeSessionHeader(host);
            header.show(worktreeSession("t"), Path.of("/p/shop-agent-x"));
            header.fillMoreForTest();
            Set<String> ids = new LinkedHashSet<>(ids(header.menu().getItems()));
            for (String id : List.of(
                    AdeSessions.SESSION_REVIEW,
                    AdeSessions.COPY_BRANCH,
                    AdeSessions.COMMIT,
                    AdeSessions.MERGE,
                    AdeSessions.CHERRY_PICK,
                    AdeSessions.PUSH,
                    AdeSessions.OPEN_PR,
                    AdeSessions.FIX_CHECKS,
                    AdeSessions.HAND_OFF_TO_PROJECT,
                    AdeSessions.SESSION_OPEN_IN_IDE,
                    AdeSessionFolders.ADD,
                    AdeMcpServers.COMMAND)) {
                assertTrue(ids.contains(id), "⋯ holds " + id + ": " + ids);
            }
            List<String> texts = texts(header.menu().getItems());
            assertTrue(texts.contains(tr("ade.header.rename")), "Rename Session: " + texts);
            assertTrue(texts.contains(tr("ade.header.openParent", "The parent")), "the way to the parent: " + texts);
            assertTrue(
                    texts.stream().anyMatch(t -> t.endsWith("A side session")),
                    "the side sessions, as their menu had them: " + texts);
            // Each row runs its command.
            row(header.menu().getItems(), AdeSessions.PUSH).fire();
            row(header.menu().getItems(), AdeMcpServers.COMMAND).fire();
            assertEquals(List.of(AdeSessions.PUSH, AdeMcpServers.COMMAND), host.ran);
            // Rename Session edits the title in place.
            header.menu().getItems().stream()
                    .filter(i -> tr("ade.header.rename").equals(i.getText()))
                    .findFirst()
                    .orElseThrow()
                    .fire();
            assertTrue(header.editing(), "Rename Session edits the title");
        });
    }

    /** The command ids of {@code rows} and their submenus', in order. */
    static List<String> ids(List<MenuItem> rows) {
        List<String> out = new ArrayList<>();
        for (MenuItem item : rows) {
            if (item instanceof Menu sub) {
                out.addAll(ids(sub.getItems()));
            } else if (item.getUserData() instanceof String id) {
                out.add(id);
            }
        }
        return out;
    }

    private static List<String> texts(List<MenuItem> rows) {
        List<String> out = new ArrayList<>();
        for (MenuItem item : rows) {
            if (item.getText() != null) {
                out.add(item.getText());
            }
            if (item instanceof Menu sub) {
                out.addAll(texts(sub.getItems()));
            }
        }
        return out;
    }

    private static MenuItem row(List<MenuItem> rows, String id) {
        for (MenuItem item : rows) {
            if (item instanceof Menu sub) {
                for (MenuItem inner : sub.getItems()) {
                    if (id.equals(inner.getUserData())) {
                        return inner;
                    }
                }
            } else if (id.equals(item.getUserData())) {
                return item;
            }
        }
        throw new AssertionError("no row " + id);
    }
}
