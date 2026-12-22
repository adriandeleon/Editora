package com.editora.ui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SortedSet;
import java.util.stream.Collectors;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.editora.agent.AcpJson;
import com.editora.editor.ControlNames;
import com.editora.editor.UiZoom;
import com.editora.objective.Objective;
import com.editora.objective.ObjectiveContext;
import com.editora.objective.ObjectiveContext.Mark;
import com.editora.perf.OffFx;
import com.editora.session.ContextTrail;
import com.editora.session.SessionRecord;
import com.editora.session.TranscriptEvent;
import com.editora.session.TranscriptModel;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * An objective's Context view, over the Files pane (C11, docs/design/ade/objectives.md): how full the context of the
 * session shown is and what fills it, the files pinned for its runs and those left out, the files its tools named with
 * the turns they did, the times it compacted, and the brief as its agent is told it. What its agent reports is shown as
 * such; every other count is an estimate and says so. FX thread; files are read off it.
 */
final class AdeObjectiveContext extends VBox {

    /** Where the files are read (tests replace it). */
    static final String SITE = "AdeObjectiveContext.files";

    /** The files listed at first. */
    static final int LISTED = 12;

    private final AdeObjectives objectives;
    private final AdeContextParts parts = new AdeContextParts();

    /** What was last shown, to fill it again only when it changed. */
    private @Nullable Shown shown;

    /** The objective whose files are all listed; empty for none. */
    private String all = "";

    private final Set<String> briefOpen = new HashSet<>();
    private AdeContextFiles.Found found = AdeContextFiles.Found.NONE;

    /** Counts each reading of the files: one that ends after another began is dropped. */
    private int reading;

    /**
     * What the view is made from. {@code open}: its transcript is in this window. {@code turn} and {@code busy}: a turn
     * that begins or ends.
     */
    private record Shown(
            Objective objective,
            String run,
            boolean open,
            int turn,
            boolean busy,
            TranscriptEvent.@Nullable ContextUse use,
            ContextTrail trail) {}

    AdeObjectiveContext(AdeObjectives objectives) {
        this.objectives = objectives;
        getStyleClass().add("ade-objective-context");
        UiZoom.spacing(this, 6);
    }

    /**
     * Shows {@code o}'s context in the session shown, or in its lead's when that is none of its runs. {@code reread}: its
     * pane was just shown, so its files may have changed.
     */
    void show(Objective o, boolean reread) {
        String run = objectives.runShown(o);
        TranscriptModel transcript = objectives.transcript(run);
        int turn = transcript == null ? 0 : transcript.turn();
        boolean busy = transcript != null && transcript.busy();
        TranscriptEvent.ContextUse use = transcript == null ? null : transcript.contextUse();
        Shown was = shown;
        boolean same = was != null
                && was.run().equals(run)
                && was.open() == (transcript != null)
                && was.turn() == turn
                && was.busy() == busy
                && Objects.equals(was.use(), use);
        if (was != null && same && !reread && was.objective().equals(o)) {
            return;
        }
        if (was == null || !was.run().equals(run)) {
            found = AdeContextFiles.Found.NONE;
        }
        Path folder = folder(run);
        ContextTrail trail = was != null && same && !reread
                ? was.trail()
                : transcript == null ? ContextTrail.NONE : ContextTrail.of(transcript.entries(), folder, real(folder));
        Shown now = new Shown(o, run, transcript != null, turn, busy, use, trail);
        shown = now;
        fill(now);
        if (folder != null) {
            readFiles(now, folder);
        }
    }

    /** The folder {@link #real} last resolved, and its real path. */
    private @Nullable Path realOf;

    private @Nullable Path real;

    /**
     * {@code folder}'s real path, which an agent names its files by (macOS: {@code /private/var} for {@code /var}):
     * resolved once per folder, as the view is filled again at each change of the run.
     */
    private @Nullable Path real(@Nullable Path folder) {
        if (folder == null) {
            return null;
        }
        if (!folder.equals(realOf)) {
            realOf = folder;
            real = AdeWorktrees.real(folder);
        }
        return real;
    }

    private @Nullable Path folder(String run) {
        SessionRecord r = objectives.record(run);
        return r == null ? null : AdeChat.folderOf(r);
    }

    private void readFiles(Shown now, Path folder) {
        int mine = ++reading;
        Set<String> paths = new LinkedHashSet<>(now.objective().context().pinned());
        paths.addAll(now.objective().context().leftOut());
        listed(now).forEach(f -> paths.add(f.path()));
        // what the estimate adds up, beyond the files listed
        now.trail().files().stream()
                .filter(f -> f.current() && !f.read().isEmpty())
                .limit(200)
                .forEach(f -> paths.add(f.path()));
        var redact = objectives.redaction();
        OffFx.then(SITE, () -> AdeContextFiles.read(folder, paths, redact), answer -> {
            AdeContextFiles.Found read = answer.value();
            Shown still = shown;
            if (mine == reading && read != null && still != null && !read.equals(found)) {
                found = read;
                fill(still);
            }
        });
    }

    /** Fills the view; the button the keyboard was on keeps it. */
    private void fill(Shown s) {
        Node owner = getScene() == null ? null : getScene().getFocusOwner();
        String focused = null;
        for (Node n = owner; n != null && n != this; n = n.getParent()) {
            if (n == owner && n.getUserData() instanceof String id) {
                focused = id;
            }
        }
        List<Node> out = new ArrayList<>(window(s));
        out.addAll(marked(s));
        if (s.open()) { // closed here, its transcript is not read: it says neither
            out.addAll(named(s));
            out.addAll(compactions(s));
        }
        out.add(heading(tr("ade.objective.context.told.heading")));
        out.add(AdeObjectiveSection.unfolding(
                note(tr("ade.objective.context.told")),
                briefOpen,
                s.objective().id(),
                tr("ade.objective.context.told.show"),
                tr("ade.objective.context.told.hide"),
                tr("ade.objective.context.told.heading"),
                then -> then.accept(objectives.briefText(s.objective(), s.run()))));
        getChildren().setAll(out);
        if (focused != null) {
            focus(focused);
        }
    }

    /** Puts the keyboard on the button of {@code id}, {@code <what> <path>}, else on the first one of its file. */
    private void focus(String id) {
        List<Button> buttons = buttons();
        String path = id.substring(id.indexOf(' ') + 1);
        buttons.stream()
                .filter(b -> id.equals(b.getUserData()))
                .findFirst()
                .or(() -> buttons.stream()
                        .filter(b -> String.valueOf(b.getUserData()).endsWith(" " + path))
                        .findFirst())
                .ifPresent(Button::requestFocus);
    }

    // --- how full it is -----------------------------------------------------------------------------------------

    private List<Node> window(Shown s) {
        Objective o = s.objective();
        List<Node> out = new ArrayList<>();
        out.add(heading(tr("ade.objective.context.heading", AdeObjectivePlan.ownerText(o, s.run()))));
        TranscriptModel transcript = objectives.transcript(s.run());
        if (transcript == null) {
            out.add(note(tr("ade.objective.context.closed")));
        } else {
            TranscriptEvent.ContextUse use = s.use();
            TranscriptEvent.ContextUse whole = transcript.contextParts();
            parts.set(
                    use == null ? 0 : use.used(),
                    use == null ? 0 : use.size(),
                    whole == null ? List.of() : whole.parts(),
                    whole == null ? 0 : whole.used());
            out.add(parts);
            String estimate = estimate(s, whole);
            if (!estimate.isEmpty()) {
                out.add(note(estimate));
            }
            Double cost = transcript.cost();
            if (cost != null && cost > 0) {
                out.add(note(tr("ade.objective.context.cost", AdeObjectiveCard.money(cost))));
            }
        }
        for (String run : o.runIds()) {
            int full = run.equals(s.run()) ? -1 : objectives.contextPercent(run);
            if (full >= 0) {
                Hyperlink other =
                        new Hyperlink(tr("ade.objective.context.other", AdeObjectivePlan.ownerText(o, run), full));
                other.getStyleClass().add("ade-timeline-link");
                other.setOnAction(e -> objectives.showRun(run));
                out.add(other);
            }
        }
        return out;
    }

    /** What its messages are made of, in estimated tokens since the last compaction; empty before the first prompt. */
    private String estimate(Shown s, TranscriptEvent.@Nullable ContextUse whole) {
        ContextTrail t = s.trail();
        long prompts = ContextTrail.tokens(t.promptChars());
        long replies = ContextTrail.tokens(t.replyChars());
        if (prompts + replies == 0) {
            return "";
        }
        long brief =
                ContextTrail.tokens(objectives.briefText(s.objective(), s.run()).length());
        long files = t.files().stream()
                .filter(f -> f.current() && !f.read().isEmpty())
                .map(f -> found.stats().get(f.path()))
                .filter(x -> x != null && x.tokens() > 0)
                .mapToLong(AdeContextFiles.Stat::tokens)
                .sum();
        String text = tr("ade.objective.context.estimate", count(prompts), count(replies), count(brief), count(files));
        long messages = whole == null
                ? 0
                : whole.parts().stream()
                        .filter(p -> p.id().equals("messages"))
                        .mapToLong(AcpJson.ContextPart::tokens)
                        .sum();
        long rest = messages - prompts - replies - brief - files;
        return rest > 0 ? text + " " + tr("ade.objective.context.estimate.rest", count(rest)) : text;
    }

    private static String count(long tokens) {
        return AgentCoordinator.compactCount(tokens);
    }

    // --- the files ----------------------------------------------------------------------------------------------

    private List<Node> marked(Shown s) {
        ObjectiveContext context = s.objective().context();
        List<Node> out = new ArrayList<>();
        out.add(heading(tr("ade.objective.context.marked")));
        if (!found.rules().isEmpty()) {
            out.add(note(tr("ade.objective.context.rules", String.join(", ", found.rules()))));
        }
        if (!context.any()) {
            out.add(note(tr("ade.objective.context.marked.none")));
            return out;
        }
        Map<String, ContextTrail.FileUse> used =
                s.trail().files().stream().collect(Collectors.toMap(ContextTrail.FileUse::path, f -> f, (a, b) -> a));
        List<String> paths = new ArrayList<>(context.pinned());
        paths.addAll(context.leftOut());
        paths.forEach(p -> out.add(row(s, p, true, used.get(p))));
        out.add(note(tr("ade.objective.context.marked.note")));
        return out;
    }

    private List<Node> named(Shown s) {
        List<Node> out = new ArrayList<>();
        out.add(heading(tr("ade.objective.context.files")));
        List<ContextTrail.FileUse> files = listed(s);
        if (files.isEmpty()) {
            out.add(note(tr("ade.objective.context.files.none")));
            return out;
        }
        files.forEach(f -> out.add(row(s, f.path(), f.inside(), f)));
        int more = files(s).size() - files.size();
        if (more > 0) {
            Button older = new Button(tr("ade.timeline.older"));
            older.getStyleClass().addAll("flat", "ade-objective-output-toggle");
            older.setAccessibleText(tr("ade.objective.context.files") + ", " + tr("ade.timeline.older"));
            older.setOnAction(e -> {
                all = s.objective().id();
                show(s.objective(), true);
            });
            out.add(older);
        }
        return out;
    }

    /** The files its tools named, but for folders listed and those marked, which have rows of their own. */
    private List<ContextTrail.FileUse> files(Shown s) {
        ObjectiveContext context = s.objective().context();
        return s.trail().files().stream()
                .filter(f -> !context.pinned().contains(f.path())
                        && !context.leftOut().contains(f.path()))
                .filter(f -> {
                    AdeContextFiles.Stat stat = found.stats().get(f.path());
                    return stat == null || !stat.folder();
                })
                .toList();
    }

    private List<ContextTrail.FileUse> listed(Shown s) {
        List<ContextTrail.FileUse> files = files(s);
        return all.equals(s.objective().id()) ? files : files.subList(0, Math.min(LISTED, files.size()));
    }

    private Node row(Shown s, String path, boolean inside, ContextTrail.@Nullable FileUse use) {
        Objective o = s.objective();
        Mark mark = inside ? o.context().markOf(path) : Mark.NONE;
        if (o.context().leftOut().contains(path)) {
            mark = Mark.LEFT_OUT; // a folder too
        }
        Label name = new Label(path);
        name.getStyleClass().add("ade-context-file");
        name.setTextOverrun(javafx.scene.control.OverrunStyle.LEADING_ELLIPSIS); // the file's name is at its end
        name.setMinWidth(0);
        ControlNames.tip(name, path);
        Label meta = new Label(meta(o, path, mark, inside, use));
        meta.getStyleClass().add("ade-context-file-meta");
        meta.setWrapText(true);
        meta.setMinHeight(Region.USE_PREF_SIZE);
        AdeContextFiles.Stat stat = found.stats().get(path);
        if (stat != null && stat.secrets() > 0) {
            ControlNames.tip(meta, tr("ade.objective.context.secrets.tip"));
            meta.setAccessibleHelp(tr("ade.objective.context.secrets.tip"));
        }
        VBox words = new VBox(name, meta);
        words.setMinWidth(0);
        HBox.setHgrow(words, Priority.ALWAYS);
        HBox row = UiZoom.spacing(new HBox(words), 4);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("ade-context-file-row");
        if (!o.state().terminal()) {
            if (stat == null || !stat.folder()) {
                row.getChildren().add(action(o, path, inside, mark == Mark.PINNED, Mark.PINNED));
            }
            row.getChildren().add(action(o, path, inside, mark == Mark.LEFT_OUT, Mark.LEFT_OUT));
        }
        return row;
    }

    private String meta(Objective o, String path, Mark mark, boolean inside, ContextTrail.@Nullable FileUse use) {
        List<String> said = new ArrayList<>();
        if (mark == Mark.PINNED) {
            said.add(tr("ade.objective.context.meta.pinned"));
        } else if (mark == Mark.LEFT_OUT) {
            String by = o.context().leftBy(path);
            said.add(
                    by == null || by.equals(path)
                            ? tr("ade.objective.context.meta.leftOut")
                            : tr("ade.objective.context.meta.leftOutBy", by));
        }
        if (use != null) {
            turns(said, "ade.objective.context.meta.read", use.read());
            turns(said, "ade.objective.context.meta.symbols", use.symbols());
            turns(said, "ade.objective.context.meta.changed", use.changed());
            if (!use.current()) {
                said.add(tr("ade.objective.context.meta.old"));
            }
        }
        if (!inside) {
            said.add(tr("ade.objective.context.meta.outside"));
        }
        AdeContextFiles.Stat stat = found.stats().get(path);
        if (stat != null) {
            if (!stat.there()) {
                said.add(tr("ade.objective.context.meta.gone"));
            } else if (stat.tokens() >= 0) {
                said.add(tr("ade.objective.context.meta.tokens", count(stat.tokens())));
            }
            if (stat.secrets() > 0) {
                said.add(tr("ade.objective.context.meta.secrets", stat.secrets()));
            }
        }
        return String.join(" · ", said);
    }

    private static void turns(List<String> said, String key, SortedSet<Integer> turns) {
        if (!turns.isEmpty()) {
            List<String> some = turns.stream().map(String::valueOf).toList();
            int from = Math.max(0, some.size() - 5); // the newest ones
            said.add(tr(key, (from > 0 ? "…, " : "") + String.join(", ", some.subList(from, some.size()))));
        }
    }

    /** The button that marks {@code path} {@code mark}, or takes it away when it {@code has} it. */
    private Button action(Objective o, String path, boolean inside, boolean has, Mark mark) {
        boolean pin = mark == Mark.PINNED;
        Button b = new Button(tr(
                pin
                        ? has ? "ade.objective.context.unpin" : "ade.objective.context.pin"
                        : has ? "ade.objective.context.takeBack" : "ade.objective.context.leaveOut"));
        b.getStyleClass().addAll("flat", "ade-objective-output-toggle");
        b.setMinWidth(Region.USE_PREF_SIZE);
        b.setUserData(mark + " " + path);
        String why = inside ? o.context().refusal(path, has ? Mark.NONE : mark) : "contextPath";
        String leftBy = o.context().leftBy(path);
        if (why == null && !pin && has && leftBy != null && !leftBy.equals(path)) {
            why = "contextByFolder";
        }
        String tip = why == null
                ? tr(pin ? "ade.objective.context.pin.tip" : "ade.objective.context.leaveOut.tip")
                : tr("ade.objective.refused." + why);
        ControlNames.tip(b, tip);
        b.setAccessibleText(tr("ade.objective.context.action", b.getText(), path) + (why == null ? "" : ". " + tip));
        if (why != null) {
            b.getStyleClass().add("unavailable");
            b.setOnAction(e -> objectives.say(tip));
        } else {
            b.setOnAction(e -> objectives.markContext(o, path, has ? Mark.NONE : mark));
        }
        return b;
    }

    // --- compactions --------------------------------------------------------------------------------------------

    private static List<Node> compactions(Shown s) {
        List<Node> out = new ArrayList<>();
        out.add(heading(tr("ade.objective.context.compactions")));
        List<TranscriptEvent.Compacted> list = s.trail().compactions();
        if (list.isEmpty()) {
            out.add(note(tr("ade.objective.context.compactions.none")));
            return out;
        }
        for (TranscriptEvent.Compacted c : list.reversed().subList(0, Math.min(LISTED, list.size()))) {
            Label row = new Label(AdeTranscriptEntry.Compacted.label(c));
            row.getStyleClass().add("ade-objective-event");
            row.setWrapText(true);
            out.add(row);
        }
        out.add(note(tr("ade.objective.context.compactions.note")));
        return out;
    }

    private static Label heading(String text) {
        return AdeObjectiveSection.heading(text);
    }

    private static Label note(String text) {
        Label l = AdeObjectiveSection.note(text);
        l.setMinHeight(Region.USE_PREF_SIZE);
        return l;
    }

    // ---- for tests ----

    /** The lines shown, each label and button's text. */
    List<String> lines() {
        List<String> out = new ArrayList<>();
        collect(this, out);
        return out;
    }

    private static void collect(Node n, List<String> out) {
        if (n instanceof javafx.scene.control.Labeled l) {
            out.add(l.getText());
        } else if (n instanceof javafx.scene.Parent p) {
            p.getChildrenUnmodifiable().forEach(c -> collect(c, out));
        }
    }

    /** The files' buttons, each with {@code <mark> <path>} as its user data. */
    List<Button> buttons() {
        return lookupAll(".ade-objective-output-toggle").stream()
                .filter(n -> n instanceof Button && n.getUserData() instanceof String)
                .map(Button.class::cast)
                .toList();
    }

    /** How full it is, as shown. */
    AdeContextParts parts() {
        return parts;
    }
}
