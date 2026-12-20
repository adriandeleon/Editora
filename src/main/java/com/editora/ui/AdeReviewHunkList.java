package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicBoolean;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.mcp.McpBridge;
import com.editora.objective.Objective;
import com.editora.objective.ReviewGroup;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * One review group's changes, line by line (C7, docs/design/ade/objectives.md): under each of its files the hunks its
 * turns made, each with the turns, its lines, the groups and hunks it hangs together with, Open in Editor, and Inspect:
 * the problems its language server has on those lines and who uses what they declare. Built again with the review's
 * rows; what Inspect found is kept beside them ({@link Inspections}). FX thread.
 */
final class AdeReviewHunkList extends VBox {

    /** Most hunks listed; the rest are counted, and seen in the Diff pane. */
    static final int HUNKS_SHOWN = 20;

    /** Most lines of one hunk. */
    static final int LINES_SHOWN = 40;

    /** Most references listed under a hunk; the rest are counted. */
    static final int REFERENCES_SHOWN = 10;

    private final AdeObjectives objectives;
    private final Objective o;
    private final ReviewGroup group;
    private final List<ReviewGroup> groups;
    private final Inspections inspections;
    private final Map<String, Node> stops = new LinkedHashMap<>();
    private final List<HunkBox> boxes = new ArrayList<>();
    private final List<String> notes = new ArrayList<>();

    AdeReviewHunkList(
            AdeObjectives objectives,
            Objective o,
            ReviewGroup group,
            List<ReviewGroup> groups,
            AdeReviewHunks.@Nullable Changes changes,
            Inspections inspections) {
        this.objectives = objectives;
        this.o = o;
        this.group = group;
        this.groups = groups;
        this.inspections = inspections;
        getStyleClass().add("review-hunks");
        UiZoom.spacing(this, 4);
        if (changes == null) {
            getChildren().add(note(tr("ade.objective.review.hunks.reading")));
            return;
        }
        int left = 0;
        for (String file : group.files()) {
            AdeReviewHunks.FileChange change = changes.files().get(file);
            if (change == null) {
                continue; // a file of a turn kept since the reading: the next one has it
            }
            List<AdeReviewHunks.Item> items = changes.of(group, file);
            if (boxes.size() >= HUNKS_SHOWN) {
                left += items.size();
                continue;
            }
            getChildren().add(fileHead(file, change, items.isEmpty()));
            for (AdeReviewHunks.Item item : items) {
                if (boxes.size() >= HUNKS_SHOWN) {
                    left++;
                    continue;
                }
                HunkBox box = new HunkBox(item, change.gone(), changes);
                boxes.add(box);
                getChildren().add(box);
            }
        }
        if (left > 0) {
            getChildren().add(note(tr("ade.objective.review.hunks.more", left)));
        }
    }

    /** What can have the keyboard, each by a name that stays as the list is built again. */
    Map<String, Node> stops() {
        return stops;
    }

    private Node fileHead(String file, AdeReviewHunks.FileChange change, boolean none) {
        Hyperlink name = new Hyperlink(file);
        name.getStyleClass().add("review-file");
        ControlNames.tip(name, tr("ade.objective.review.file.tip"));
        name.setOnAction(e -> objectives.showReviewFile(o, file));
        stops.put("hunkfile|" + group.key() + "|" + file, name);
        HBox head = UiZoom.spacing(new HBox(name), 6);
        head.setAlignment(Pos.CENTER_LEFT);
        String say = switch (change.state()) {
            case BINARY -> tr("ade.objective.review.hunks.binary");
            case SKIPPED -> tr("ade.objective.review.hunks.skipped");
            case UNKNOWN -> tr("ade.objective.review.hunks.unknown");
            case READ ->
                none
                        ? tr("ade.objective.review.hunks.none")
                        : change.gone() ? tr("ade.objective.review.hunks.deleted") : "";
        };
        if (!say.isEmpty()) {
            head.getChildren().add(note(say));
        }
        return head;
    }

    private Label note(String text) {
        notes.add(text);
        return quiet(text);
    }

    private static Label quiet(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("review-hunk-note");
        label.setWrapText(true);
        label.setMinHeight(Region.USE_PREF_SIZE);
        return label;
    }

    /** One hunk. */
    final class HunkBox extends VBox {
        final AdeReviewHunks.Item item;
        final Button open = new Button(tr("ade.objective.review.hunk.open"));
        final Button inspect = new Button(tr("ade.objective.review.hunk.inspect"));
        final Button explain = new Button(tr("ade.explain"));
        final List<String> said = new ArrayList<>();
        final List<Hyperlink> links = new ArrayList<>();

        HunkBox(AdeReviewHunks.Item item, boolean gone, AdeReviewHunks.Changes changes) {
            this.item = item;
            getStyleClass().addAll("agent-diff", "review-hunk");
            AdeHunks.Hunk h = item.made().hunk();
            Label where = new Label(tr("agent.diff.hunk", item.line()));
            where.getStyleClass().add("ade-diff-hunk-line");
            where.setMinWidth(Region.USE_PREF_SIZE);
            String who = who(o, item.made());
            Region gap = new Region();
            HBox.setHgrow(gap, Priority.ALWAYS);
            HBox head = UiZoom.spacing(new HBox(where), 6);
            for (Node n : AgentDiffView.counts(h.added(), h.removed())) {
                ((Label) n).setMinWidth(Region.USE_PREF_SIZE);
                head.getChildren().add(n);
            }
            head.getChildren().add(gap);
            head.setAlignment(Pos.CENTER_LEFT);
            head.getStyleClass().add("ade-diff-hunk-head");
            if (!o.state().terminal()) { // C13: asked of its lead
                explain.getStyleClass().addAll("flat", "small");
                explain.setMinWidth(Region.USE_PREF_SIZE);
                ControlNames.tip(explain, tr("ade.explain.tip"));
                explain.setAccessibleText(explain.getText() + ": " + item.file() + ", " + where.getText());
                explain.setOnAction(e -> objectives.explain(o, item.file(), item.line()));
                stops.put("explain|" + group.key() + "|" + item.id(), explain);
                head.getChildren().add(explain);
            }
            if (!gone) {
                for (Button b : List.of(open, inspect)) {
                    b.getStyleClass().addAll("flat", "small");
                    b.setMinWidth(Region.USE_PREF_SIZE);
                    head.getChildren().add(b);
                }
                ControlNames.tip(open, tr("ade.objective.review.hunk.open.tip"));
                ControlNames.tip(inspect, tr("ade.objective.review.hunk.inspect.tip"));
                String at = item.file() + ", " + where.getText();
                open.setAccessibleText(open.getText() + ": " + at);
                inspect.setAccessibleText(inspect.getText() + ": " + at);
                open.setOnAction(e -> objectives.openReviewFile(o, item.file(), item.line()));
                inspect.setOnAction(e -> inspections.ask(o, item));
                stops.put("open|" + group.key() + "|" + item.id(), open);
                stops.put("inspect|" + group.key() + "|" + item.id(), inspect);
            }
            getChildren().add(head);
            say(who); // on a line of its own: a narrow pane wraps it
            addLines(h);
            List<ReviewGroup> also = AdeReviewHunks.Changes.alsoIn(group, item, groups);
            if (!also.isEmpty()) {
                say(tr(
                        "ade.objective.review.hunk.alsoIn",
                        String.join(
                                ", ",
                                also.stream()
                                        .map(g -> AdeObjectiveReview.shortTitle(o, g))
                                        .toList())));
            }
            addLinked(changes);
            addFound();
            setAccessibleText(item.file() + ", " + where.getText() + ", " + who);
        }

        private void say(String text) {
            said.add(text);
            getChildren().add(quiet(text));
        }

        private void addLines(AdeHunks.Hunk h) {
            AdeHunkOrigins.Core core = AdeHunkOrigins.Core.of(h);
            List<CodeSnippets.Row> lines = new ArrayList<>();
            h.oldLines().subList(0, core.head()).forEach(l -> lines.add(line(' ', l)));
            h.oldLines().subList(core.head(), h.oldLines().size() - core.tail()).forEach(l -> lines.add(line('-', l)));
            h.newLines().subList(core.head(), h.newLines().size() - core.tail()).forEach(l -> lines.add(line('+', l)));
            h.oldLines()
                    .subList(h.oldLines().size() - core.tail(), h.oldLines().size())
                    .forEach(l -> lines.add(line(' ', l)));
            List<CodeSnippets.Row> shown = lines.subList(0, Math.min(LINES_SHOWN, lines.size()));
            shown.forEach(r -> getChildren().add(r.node()));
            if (lines.size() > shown.size()) {
                Label more = new Label(tr("agent.diff.more", lines.size() - shown.size()));
                more.getStyleClass().add("agent-diff-more");
                getChildren().add(more);
            }
            CodeSnippets.colour(item.file(), List.copyOf(shown));
        }

        private static CodeSnippets.Row line(char kind, String text) {
            String body = text.endsWith("\n") ? text.substring(0, text.length() - 1) : text;
            return new CodeSnippets.Row(kind, body, 0, AgentDiffView.codeLine(kind, body, false));
        }

        /** The other hunks that share a new name with it, each a link to its change. */
        private void addLinked(AdeReviewHunks.Changes changes) {
            Map<AdeReviewHunks.Item, Set<String>> linked = changes.linked(item);
            if (linked.isEmpty()) {
                return;
            }
            FlowPane row = new FlowPane(UiZoom.px(6), UiZoom.px(2));
            row.getStyleClass().add("review-linked");
            Label label = quiet(tr("ade.objective.review.hunk.linked"));
            said.add(label.getText());
            row.getChildren().add(label);
            linked.forEach((other, names) -> {
                Hyperlink link = new Hyperlink(Path.of(other.file()).getFileName() + ":" + other.line() + " ("
                        + String.join(", ", names) + ")");
                link.getStyleClass().add("review-file");
                ControlNames.tip(link, tr("ade.objective.review.file.tip"));
                link.setOnAction(e -> objectives.showReviewFile(o, other.file(), other.line()));
                links.add(link);
                stops.put("linked|" + group.key() + "|" + item.id() + ">" + other.id(), link);
                row.getChildren().add(link);
            });
            getChildren().add(row);
        }

        /** What Inspect found, or that it is asked. */
        private void addFound() {
            if (inspections.asking(item)) {
                inspect.setDisable(true);
                say(tr("ade.objective.review.inspect.asking"));
                return;
            }
            Inspections.Answer answer = inspections.answer(item);
            if (answer == null) {
                return;
            }
            AdeHunkInspector.Found found = answer.found();
            if (found == null || !found.served()) {
                say(tr(found == null ? "ade.objective.review.inspect.off" : "ade.objective.review.inspect.none"));
                return;
            }
            say(
                    found.problems().isEmpty()
                            ? tr("ade.objective.review.inspect.noProblems")
                            : tr(
                                    "ade.objective.review.inspect.problems",
                                    found.problems().size()));
            for (McpBridge.Diagnostic d : found.problems()) {
                boolean error = d.severity().equalsIgnoreCase("ERROR");
                Label row = quiet(tr(
                        error ? "ade.objective.review.inspect.error" : "ade.objective.review.inspect.warning",
                        d.line(),
                        d.message().strip().replaceAll("\\s+", " ")));
                row.getStyleClass().add(error ? "review-problem-error" : "review-problem-warning");
                said.add(row.getText());
                getChildren().add(row);
            }
            if (!found.complete()) {
                say(tr("ade.objective.review.inspect.late"));
            }
            List<McpBridge.Location> users = found.references();
            if (found.symbol().isEmpty()) {
                say(tr(
                        users == null
                                ? "ade.objective.review.inspect.unsaid"
                                : "ade.objective.review.inspect.noSymbol"));
                return;
            }
            if (users == null) {
                say(tr("ade.objective.review.inspect.noReferences", found.symbol()));
                return;
            }
            say(tr("ade.objective.review.inspect.references", found.symbol(), users.size() + found.more()));
            FlowPane row = new FlowPane(UiZoom.px(6), UiZoom.px(2));
            row.getStyleClass().add("review-linked");
            Path folder = objectives.reviewFolder(o);
            for (McpBridge.Location l : users.subList(0, Math.min(REFERENCES_SHOWN, users.size()))) {
                Hyperlink link = new Hyperlink(AdeReviewed.key(folder, Path.of(l.path())) + ":" + l.line());
                link.getStyleClass().add("review-file");
                ControlNames.tip(link, tr("ade.objective.review.hunk.open.tip"));
                link.setOnAction(e -> objectives.openReviewFile(o, l.path(), l.line()));
                links.add(link);
                stops.put("reference|" + group.key() + "|" + item.id() + ">" + l.path() + ":" + l.line(), link);
                row.getChildren().add(link);
            }
            int more = users.size() + found.more() - Math.min(REFERENCES_SHOWN, users.size());
            if (more > 0) {
                row.getChildren().add(quiet(tr("ade.objective.review.inspect.more", more)));
            }
            if (!row.getChildren().isEmpty()) {
                getChildren().add(row);
            }
        }
    }

    /** The turns that made a hunk, by the agent that ran them: "Lead · turns: 2, 3". */
    static String who(Objective o, AdeHunkOrigins.Made made) {
        if (made.turns().isEmpty()) {
            return tr(made.outside() ? "ade.objective.review.hunk.outside" : "ade.objective.review.hunk.unknown");
        }
        Map<String, Set<Integer>> turns = new TreeMap<>();
        for (String key : made.turns()) { // <run>#<turn>
            int at = key.lastIndexOf('#');
            turns.computeIfAbsent(key.substring(0, at), k -> new TreeSet<>())
                    .add(Integer.parseInt(key.substring(at + 1)));
        }
        List<String> parts = new ArrayList<>();
        turns.forEach((run, numbers) -> parts.add(tr(
                "ade.objective.review.hunk.by",
                AdeObjectivePlan.ownerText(o, run),
                String.join(", ", numbers.stream().map(String::valueOf).toList()))));
        if (made.outside()) {
            parts.add(tr("ade.objective.review.hunk.outsideToo"));
        }
        return String.join(" · ", parts);
    }

    /** What Inspect was asked and what it found, by hunk: kept while the review shows one objective. FX thread. */
    static final class Inspections {

        /** What came back: null found when Settings have language servers off. */
        record Answer(AdeHunkInspector.@Nullable Found found) {}

        private final AdeObjectives objectives;
        private final Runnable changed;
        private final Map<String, AtomicBoolean> asked = new HashMap<>();
        private final Map<String, Answer> answers = new HashMap<>();

        Inspections(AdeObjectives objectives, Runnable changed) {
            this.objectives = objectives;
            this.changed = changed;
        }

        boolean asking(AdeReviewHunks.Item item) {
            return asked.containsKey(item.id());
        }

        @Nullable
        Answer answer(AdeReviewHunks.Item item) {
            return answers.get(item.id());
        }

        void ask(Objective o, AdeReviewHunks.Item item) {
            if (asking(item)) {
                return;
            }
            AdeHunks.Hunk h = item.made().hunk();
            AdeHunkOrigins.Core core = AdeHunkOrigins.Core.of(h);
            int from = item.line();
            int to = Math.max(from, h.newStart() + h.newLines().size() - core.tail());
            AtomicBoolean stopped = new AtomicBoolean();
            asked.put(item.id(), stopped);
            answers.remove(item.id());
            objectives.inspect(o, item.file(), from, to, stopped::get, found -> {
                asked.remove(item.id());
                answers.put(item.id(), new Answer(found));
                changed.run();
            });
            changed.run();
        }

        /** Nothing is waited for any more, what was found stays; whether anything was. */
        boolean stop() {
            boolean any = !asked.isEmpty();
            asked.values().forEach(s -> s.set(true));
            asked.clear();
            return any;
        }

        /** Forgets it all: another objective, or files that changed since they were asked about. */
        void clear() {
            stop();
            answers.clear();
        }
    }

    // ---- for tests ----

    /** The hunks shown, in order. */
    List<HunkBox> boxes() {
        return boxes;
    }

    /** What is said of the files, and instead of hunks. */
    List<String> notes() {
        return notes;
    }
}
