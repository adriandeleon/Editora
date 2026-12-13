package com.editora.ui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Labeled;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;

import com.editora.agent.AcpJson;
import com.editora.session.SessionExtras;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptLog;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import static com.editora.i18n.Messages.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The transcript's views, chapters, proposal cards and export (docs/ade-transcript.md; G7 and G9), on a real
 * {@link AdeTranscript}: Every step opens the calls, Summary folds each run of tool steps into an "N steps" line that
 * opens on a click, and a switch on a 2,000-entry chat builds next to nothing (its times and counts are printed as
 * {@code PERF-BUDGET ade_transcript_view.*} lines); the Chapters button shows from two chapters and jumps; a proposal
 * card's Start and Dismiss reach its actions and the card folds to a line; Export writes the log as Markdown.
 */
@Tag("fx")
@ExtendWith(OffFxInPlace.class)
class AdeTranscriptViewFxTest {

    /** Nodes a view switch on a 2,000-entry chat may build: a screenful, not the chat (measured: see the PR). */
    static final int NODES_BUILT_BY_A_SWITCH = 60;

    @TempDir
    Path dir;

    private @Nullable Stage stage;

    @BeforeAll
    static void boot() throws Exception {
        FxTestSupport.bootToolkit();
    }

    @AfterEach
    void close() throws Exception {
        Stage s = stage;
        if (s != null) {
            FxTestSupport.runOnFx(s::close);
        }
    }

    private AdeTranscript show(TranscriptModel model, java.util.function.Consumer<AdeTranscript> prepare)
            throws Exception {
        AdeTranscript view = FxTestSupport.callOnFx(() -> {
            AdeTranscript t = new AdeTranscript(model, location -> {});
            t.setAlwaysExpandWork(true); // the views are about the steps of a turn's open work (P2)
            prepare.accept(t);
            Stage s = new Stage();
            s.setScene(new Scene(new StackPane(t), 900, 700));
            s.show();
            stage = s;
            t.attach();
            return t;
        });
        FxTestSupport.awaitFxCondition(() -> view.nodesBuilt() > 0, "the flow's first layout");
        return view;
    }

    private static AcpJson.ToolCall call(String id, String title, String status) {
        return new AcpJson.ToolCall(id, title, "read", status, List.of(), "", null);
    }

    /** A turn: its prompt, {@code steps} tool calls, and its reply. */
    private static void turn(TranscriptModel model, int i, int steps) {
        model.add(new TranscriptEvent.UserPrompt("Question " + i, null, false));
        for (int s = 0; s < steps; s++) {
            model.add(new TranscriptEvent.ToolCall(call(i + "-" + s, "Read F" + s + ".java", "completed")));
        }
        model.add(new TranscriptEvent.AgentText("Answer " + i));
    }

    private static long kinds(List<AdeTranscriptEntry> shown, Class<?> kind) {
        return shown.stream().filter(kind::isInstance).count();
    }

    @Test
    void summaryFoldsEachRunOfStepsIntoALineThatOpensAndEveryStepOpensTheCalls() throws Exception {
        TranscriptModel model = new TranscriptModel();
        FxTestSupport.runOnFx(() -> {
            turn(model, 1, 3);
            turn(model, 2, 1);
        });
        AdeTranscript view = show(model, t -> {});
        List<AdeTranscriptEntry> normal = FxTestSupport.callOnFx(view::shownEntries);
        assertEquals(4, kinds(normal, AdeTranscriptEntry.Tool.class));
        assertEquals(0, kinds(normal, AdeTranscriptEntry.Steps.class), "Normal shows no steps lines");

        FxTestSupport.runOnFx(() -> view.setView(SessionExtras.SUMMARY));
        List<AdeTranscriptEntry> summary = FxTestSupport.callOnFx(view::shownEntries);
        assertEquals(0, kinds(summary, AdeTranscriptEntry.Tool.class), "the calls are folded away");
        List<String> lines = new ArrayList<>();
        for (AdeTranscriptEntry e : summary) {
            if (e instanceof AdeTranscriptEntry.Steps s) {
                lines.add(s.text());
            }
        }
        assertEquals(List.of(tr("ade.steps.folded", 3), tr("ade.steps.folded", 1)), lines);

        AdeTranscriptEntry.Steps first = (AdeTranscriptEntry.Steps) summary.stream()
                .filter(AdeTranscriptEntry.Steps.class::isInstance)
                .findFirst()
                .orElseThrow();
        FxTestSupport.runOnFx(() -> view.toggleSteps(first));
        List<AdeTranscriptEntry> opened = FxTestSupport.callOnFx(view::shownEntries);
        assertEquals(3, kinds(opened, AdeTranscriptEntry.Tool.class), "a click opens its run, not the others");
        assertEquals(
                opened.indexOf(first) + 1,
                opened.indexOf(opened.stream()
                        .filter(AdeTranscriptEntry.Tool.class::isInstance)
                        .findFirst()
                        .orElseThrow()),
                "its steps show under its line");
        assertEquals(tr("ade.steps.open", 3), first.text());

        FxTestSupport.runOnFx(() -> view.setView(SessionExtras.EVERY_STEP));
        assertEquals(normal, FxTestSupport.callOnFx(view::shownEntries), "Every step shows what Normal shows");
        OnFx.pulses(2);
        List<AgentToolCard> cards = FxTestSupport.callOnFx(() -> {
            List<AgentToolCard> out = new ArrayList<>();
            for (AdeTranscriptEntry e : view.shownEntries()) {
                if (e.node instanceof AgentToolCard c) {
                    out.add(c);
                }
            }
            return out;
        });
        assertFalse(cards.isEmpty());
        for (AgentToolCard c : cards) {
            assertTrue(FxTestSupport.callOnFx(c::expanded), "every call open");
        }
        FxTestSupport.runOnFx(() -> turn(model, 3, 1));
        OnFx.pulses(2);
        AgentToolCard later = FxTestSupport.callOnFx(() -> {
            for (AdeTranscriptEntry e : view.shownEntries().reversed()) {
                if (e.node instanceof AgentToolCard c) {
                    return c;
                }
            }
            return null;
        });
        assertNotNull(later);
        assertTrue(FxTestSupport.callOnFx(later::expanded), "a call that comes later opens too");

        FxTestSupport.runOnFx(() -> view.setView(SessionExtras.NORMAL));
        assertFalse(FxTestSupport.callOnFx(later::expanded), "back to Normal: folded as it was");
    }

    @Test
    void aViewSwitchOnALongChatRebuildsNothing() throws Exception {
        TranscriptModel model = new TranscriptModel();
        // 400 turns of a prompt, three calls and a reply: 2,000 entries.
        FxTestSupport.runOnFx(() -> {
            for (int i = 0; i < 400; i++) {
                turn(model, i, 3);
            }
        });
        AdeTranscript view = show(model, t -> {});
        OnFx.pulses(1);
        int before = FxTestSupport.callOnFx(view::nodesBuilt);
        List<String> printed = new ArrayList<>();
        for (String v : List.of(
                SessionExtras.EVERY_STEP,
                SessionExtras.SUMMARY,
                SessionExtras.NORMAL,
                SessionExtras.SUMMARY,
                SessionExtras.EVERY_STEP)) {
            long[] nanos = new long[1];
            FxTestSupport.runOnFx(() -> {
                long start = System.nanoTime();
                view.setView(v);
                view.applyCss(); // the switch and the layout it needs, as the next pulse would do them
                view.layout();
                nanos[0] = System.nanoTime() - start;
            });
            OnFx.pulses(1);
            printed.add(v + "=" + nanos[0] / 1_000 + "us");
            print("switch_to_" + v + "_ms", nanos[0] / 1e6);
            assertTrue(FxTestSupport.callOnFx(view::atEnd), "a view that followed the end still does: " + v);
        }
        int built = FxTestSupport.callOnFx(view::nodesBuilt) - before;
        print("entries", FxTestSupport.callOnFx(() -> model.entries().size()));
        print("nodes_built_by_five_switches", built);
        System.out.println("view switches on 2,000 entries: " + printed);
        assertTrue(built <= NODES_BUILT_BY_A_SWITCH * 5, "nodes built by five switches: " + built);
    }

    @Test
    void theChaptersButtonShowsFromTwoChaptersAndJumpsToOne() throws Exception {
        TranscriptModel model = new TranscriptModel();
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.Chapter("Exploring", 0));
            for (int i = 0; i < 60; i++) {
                turn(model, i, 1);
            }
        });
        AdeChaptersButton button = FxTestSupport.callOnFx(AdeChaptersButton::new);
        AdeTranscript view = show(model, button::follow);
        assertFalse(FxTestSupport.callOnFx(button::isVisible), "one chapter: no list");
        FxTestSupport.runOnFx(() -> model.add(new TranscriptEvent.Chapter("Building", 0)));
        assertTrue(FxTestSupport.callOnFx(button::isVisible), "two: the list shows");
        assertEquals(
                List.of("1. Exploring", "2. Building"),
                FxTestSupport.callOnFx(
                        () -> button.getItems().stream().map(m -> m.getText()).toList()));
        assertEquals(tr("ade.chapters.accessible", 2), FxTestSupport.callOnFx(button::getAccessibleText));
        assertTrue(FxTestSupport.callOnFx(view::atEnd));

        FxTestSupport.runOnFx(() -> button.getItems().getFirst().fire());
        OnFx.pulses(1);
        assertEquals(0, FxTestSupport.callOnFx(() -> view.flow().getFirstVisibleIndex()), "the first chapter on top");
        assertFalse(FxTestSupport.callOnFx(view::atEnd), "it stopped following the end");
        Node divider = FxTestSupport.callOnFx(() -> view.chapters().getFirst().node);
        assertNotNull(divider);
        assertEquals(tr("ade.chapter.accessible", "Exploring"), FxTestSupport.callOnFx(divider::getAccessibleText));

        FxTestSupport.runOnFx(() -> button.follow(null));
        assertFalse(FxTestSupport.callOnFx(button::isVisible), "no transcript: no list");
    }

    /** Proposal card actions that record their calls; open while not answered. */
    static final class FakeActions implements AdeProposalCard.Actions {
        final List<String> calls = new ArrayList<>();
        boolean open = true;

        @Override
        public boolean open(String id) {
            return open;
        }

        @Override
        public void start(String id) {
            calls.add("start " + id);
        }

        @Override
        public void dismiss(String id) {
            calls.add("dismiss " + id);
        }
    }

    private static List<Labeled> labeled(Node root) {
        List<Labeled> out = new ArrayList<>();
        if (root instanceof Labeled l) {
            out.add(l);
        }
        if (root instanceof Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) {
                out.addAll(labeled(child));
            }
        }
        return out;
    }

    @Test
    void aProposalCardStartsAndDismissesThroughItsActionsAndFoldsToALine() throws Exception {
        TranscriptModel model = new TranscriptModel();
        String brief = "Write the docs. ".repeat(20).strip();
        FxTestSupport.runOnFx(() -> {
            model.add(new TranscriptEvent.Proposal("p-1", "Docs", brief, true, 0));
            model.add(new TranscriptEvent.Proposal("p-2", "Tests", "Add tests", false, 0));
        });
        FakeActions actions = new FakeActions();
        AdeTranscript view = show(model, t -> t.setProposalActions(actions));
        OnFx.pulses(1);
        AdeTranscriptEntry.ProposalCard first = (AdeTranscriptEntry.ProposalCard)
                FxTestSupport.callOnFx(() -> view.shownEntries().getFirst());
        Node card = FxTestSupport.callOnFx(() -> first.node);
        assertNotNull(card);
        List<Labeled> parts = FxTestSupport.callOnFx(() -> labeled(card));
        List<String> texts = parts.stream().map(Labeled::getText).toList();
        assertTrue(texts.contains(tr("ade.proposal.title", "Docs")), texts.toString());
        assertTrue(texts.contains(tr("ade.proposal.inWorktree")), texts.toString());
        assertTrue(texts.stream().anyMatch(t -> t.endsWith("…") && t.length() < brief.length()), "the brief folded");
        Button start = (Button) parts.stream()
                .filter(l -> l.getText().equals(tr("ade.proposal.start")))
                .findFirst()
                .orElseThrow();
        assertEquals(tr("ade.proposal.start.named", "Docs"), start.getAccessibleText());
        assertTrue(start.getStyleClass().contains("accent"));
        FxTestSupport.runOnFx(start::fire);
        assertEquals(List.of("start p-1"), actions.calls);

        FxTestSupport.runOnFx(() -> view.settleProposal("p-1", AdeProposalCard.Outcome.STARTED));
        List<String> after = FxTestSupport.callOnFx(
                () -> labeled(card).stream().map(Labeled::getText).toList());
        assertEquals(List.of(tr("ade.proposal.ended.started", "Docs")), after, "one muted line");
        assertTrue(FxTestSupport.callOnFx(() -> card.getStyleClass().contains("ade-proposal-ended")));

        Node second = FxTestSupport.callOnFx(() -> view.shownEntries().get(1).node);
        Button dismiss = (Button) FxTestSupport.callOnFx(() -> labeled(second)).stream()
                .filter(l -> l.getText().equals(tr("ade.proposal.dismiss")))
                .findFirst()
                .orElseThrow();
        FxTestSupport.runOnFx(dismiss::fire);
        assertEquals(List.of("start p-1", "dismiss p-2"), actions.calls);
        assertTrue(FxTestSupport.callOnFx(() -> view.jumpToProposal("p-2")));
        assertFalse(FxTestSupport.callOnFx(() -> view.jumpToProposal("nope")));
    }

    @Test
    void aProposalNoLongerOpenIsBuiltAsItsLine() throws Exception {
        TranscriptModel model = new TranscriptModel();
        FxTestSupport.runOnFx(() -> model.add(new TranscriptEvent.Proposal("p-1", "Docs", "b", true, 0)));
        FakeActions actions = new FakeActions();
        actions.open = false; // started, dismissed or expired before this chat was shown again
        AdeTranscript view = show(model, t -> t.setProposalActions(actions));
        OnFx.pulses(1);
        Node card = FxTestSupport.callOnFx(() -> view.shownEntries().getFirst().node);
        assertNotNull(card);
        assertEquals(
                List.of(tr("ade.proposal.ended.closed", "Docs")),
                FxTestSupport.callOnFx(
                        () -> labeled(card).stream().map(Labeled::getText).toList()));
        assertTrue(FxTestSupport.callOnFx(() -> card instanceof VBox));
    }

    @Test
    void exportWritesTheLogAsMarkdownAndCopyPutsItOnTheClipboard() throws Exception {
        Path log = dir.resolve("c.jsonl");
        List<String> lines = new ArrayList<>();
        for (TranscriptEvent e : List.of(
                TranscriptEvent.UserPrompt.sentAt("Fix it", null, false, 0),
                new TranscriptEvent.Chapter("Fixing", 0),
                new TranscriptEvent.AgentText("Fixed.", 0))) {
            lines.add(TranscriptLog.line(e, s -> s));
        }
        Files.write(log, lines, StandardCharsets.UTF_8);
        List<String> said = new ArrayList<>();
        SessionRecord r = SessionRecord.create("claude-cli", dir.toString(), "Fix the parser", 1);
        SessionRecord unlogged = SessionRecord.create("claude-cli", dir.toString(), "Never ran", 1);
        AtomicReference<String> flushed = new AtomicReference<>("no");
        AdeTranscriptExport export = new AdeTranscriptExport(new AdeTranscriptExport.Host() {
            @Override
            public @Nullable Path logOf(String id) {
                return id.equals(r.id()) ? log : dir.resolve("missing.jsonl");
            }

            @Override
            public void flushThen(Runnable then) {
                flushed.set("yes");
                then.run();
            }

            @Override
            public String titleOf(SessionRecord r) {
                return r.title();
            }

            @Override
            public @Nullable Window window() {
                return null;
            }

            @Override
            public void say(String text) {
                said.add(text);
            }

            @Override
            public void error(String text) {
                said.add("error " + text);
            }
        });
        Path to = dir.resolve("out").resolve("x.md");
        Files.createDirectories(to.getParent());
        List<String> offered = new ArrayList<>();
        export.chooser = name -> {
            offered.add(name);
            return to;
        };
        AtomicReference<String> copied = new AtomicReference<>();
        export.clipboard = copied::set;

        FxTestSupport.runOnFx(() -> export.export(r));
        assertEquals("yes", flushed.get(), "a live chat's log is written first");
        assertEquals(List.of("fix-the-parser.md"), offered);
        String md = Files.readString(to);
        assertTrue(md.startsWith("# Fix the parser\n"), md);
        assertTrue(md.contains("### You\n\nFix it\n") && md.contains("\n## Fixing\n") && md.contains("Fixed."), md);
        assertEquals(tr("ade.export.done", to.toString()), said.getLast());

        FxTestSupport.runOnFx(() -> export.copy(r));
        assertEquals(
                md.substring(md.indexOf("\n### You")),
                copied.get().substring(copied.get().indexOf("\n### You")));
        assertEquals(tr("ade.export.copied"), said.getLast());

        export.chooser = name -> null; // cancelled
        Files.delete(to);
        FxTestSupport.runOnFx(() -> export.export(r));
        assertFalse(Files.exists(to), "a cancelled export writes nothing");

        copied.set(null);
        FxTestSupport.runOnFx(() -> export.copy(unlogged));
        assertNull(copied.get(), "a session with no log copies nothing");
        assertEquals(tr("ade.export.empty"), said.getLast(), "and says so");
        FxTestSupport.runOnFx(() -> export.export(null));
        assertEquals(tr("ade.session.noneOpen"), said.getLast());
    }

    private static void print(String name, Object value) {
        System.out.println("PERF-BUDGET ade_transcript_view." + name + "=" + value);
    }
}
