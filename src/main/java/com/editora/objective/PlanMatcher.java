package com.editora.objective;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;

/**
 * Gives the steps of a plan sent afresh the ids they had (O6). An agent's plan list carries no ids: each update is the
 * whole list again, perhaps reworded, reordered, grown or cut. A step keeps its id when its text is the same (case and
 * spacing aside), else when it reads much the same (character pairs in common), a little less so at the same place in
 * the list. A step no longer sent is kept as dropped, so its id is never given to another. Pure.
 */
public final class PlanMatcher {

    /**
     * One step as sent.
     *
     * @param id the id it says it has ({@code objective_plan} may give one); empty for none. An id the plan does not
     *     have is ignored
     * @param text what it does
     * @param status what its agent says of it
     * @param priority {@code high}, {@code medium}, {@code low} or empty
     * @param dependsOn the 1-based places in the same list of the steps it waits for; null when not given (its agent's
     *     plan list gives none: the step keeps those it had)
     * @param criterion the criterion that checks it; null when not given (kept as it was)
     * @param owner the run that does it, empty for the lead; null when not given (kept as it was) (C5)
     * @param intent what it is for; null when not given (kept as it was) (C7)
     * @param why why it is done this way; null when not given (kept as it was) (C7)
     * @param files the files it is expected to change; null when not given (kept as it was) (C8)
     * @param stage the recipe's stage it belongs to, from 1; null when not given (kept as it was) (C9)
     */
    public record Input(
            String id,
            String text,
            PlanStep.Status status,
            String priority,
            @Nullable List<Integer> dependsOn,
            @Nullable String criterion,
            @Nullable String owner,
            @Nullable String intent,
            @Nullable String why,
            @Nullable List<String> files,
            @Nullable Integer stage) {

        /** A step whose stage is not given. */
        public Input(
                String id,
                String text,
                PlanStep.Status status,
                String priority,
                @Nullable List<Integer> dependsOn,
                @Nullable String criterion,
                @Nullable String owner,
                @Nullable String intent,
                @Nullable String why,
                @Nullable List<String> files) {
            this(id, text, status, priority, dependsOn, criterion, owner, intent, why, files, null);
        }

        /** A step whose files are not given. */
        public Input(
                String id,
                String text,
                PlanStep.Status status,
                String priority,
                @Nullable List<Integer> dependsOn,
                @Nullable String criterion,
                @Nullable String owner,
                @Nullable String intent,
                @Nullable String why) {
            this(id, text, status, priority, dependsOn, criterion, owner, intent, why, null);
        }

        /** A step whose intent and reason are not given. */
        public Input(
                String id,
                String text,
                PlanStep.Status status,
                String priority,
                @Nullable List<Integer> dependsOn,
                @Nullable String criterion,
                @Nullable String owner) {
            this(id, text, status, priority, dependsOn, criterion, owner, null, null);
        }

        /** A step whose owner is not given. */
        public Input(
                String id,
                String text,
                PlanStep.Status status,
                String priority,
                @Nullable List<Integer> dependsOn,
                @Nullable String criterion) {
            this(id, text, status, priority, dependsOn, criterion, null);
        }

        /** A step of an agent's plan list: no id, dependencies or check. */
        public static Input listed(String text, String status, String priority) {
            return new Input("", text, PlanStep.Status.parse(status), priority, null, null);
        }
    }

    /**
     * The plan after matching.
     *
     * @param steps the live steps in the order sent, then the dropped ones
     * @param next the last id number given
     * @param added steps new, or back after being dropped
     * @param dropped steps live before and not sent now
     * @param reworded steps kept whose text changed
     */
    public record Matched(List<PlanStep> steps, int next, int added, int dropped, int reworded) {}

    /** Texts this alike, by their character pairs in common (Sørensen–Dice), are one step reworded. */
    static final double SAME_STEP = 0.7;

    /** What being at the same place in the list adds to two texts' likeness. */
    static final double SAME_PLACE = 0.15;

    private PlanMatcher() {}

    /** {@code inputs} matched to {@code current}'s steps at {@code now}. */
    public static Matched match(Plan current, List<Input> inputs, long now) {
        // A step the developer cancelled is no one's: what reads like it is a new step (C5).
        List<PlanStep> old = current.steps().stream()
                .filter(s -> s.mark() != PlanStep.Mark.CANCELLED)
                .toList();
        List<PlanStep> oldLive = current.live();
        int n = inputs.size();
        PlanStep[] matched = new PlanStep[n];
        Set<String> used = new HashSet<>();
        // 1. An id the step says it has.
        for (int i = 0; i < n; i++) {
            String id = inputs.get(i).id().strip();
            if (!id.isEmpty() && !used.contains(id)) {
                for (PlanStep s : old) {
                    if (s.id().equals(id)) {
                        matched[i] = s;
                        used.add(id);
                        break;
                    }
                }
            }
        }
        // 2. The same text, live steps first, in order.
        for (int i = 0; i < n; i++) {
            if (matched[i] == null) {
                String key = normal(inputs.get(i).text());
                PlanStep found = first(oldLive, used, key);
                if (found == null) {
                    found = first(old, used, key);
                }
                if (found != null) {
                    matched[i] = found;
                    used.add(found.id());
                }
            }
        }
        // 3. Much the same text: the likeliest pairs first.
        record Pair(int input, PlanStep step, double score) {}
        List<Pair> pairs = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            if (matched[i] != null) {
                continue;
            }
            Set<String> a = pairs(inputs.get(i).text());
            for (PlanStep s : old) {
                if (used.contains(s.id())) {
                    continue;
                }
                double score = dice(a, pairs(s.text()));
                int place = oldLive.indexOf(s);
                if (place == i) {
                    score += SAME_PLACE;
                }
                if (score >= SAME_STEP) {
                    pairs.add(new Pair(i, s, score));
                }
            }
        }
        pairs.sort((x, y) -> Double.compare(y.score(), x.score()));
        for (Pair p : pairs) {
            if (matched[p.input()] == null && !used.contains(p.step().id())) {
                matched[p.input()] = p.step();
                used.add(p.step().id());
            }
        }
        // The steps, in the order sent: kept ones with their ids, new ones numbered on.
        int next = current.next();
        String[] ids = new String[n];
        for (int i = 0; i < n; i++) {
            ids[i] = matched[i] != null ? matched[i].id() : "s" + (++next);
        }
        List<PlanStep> out = new ArrayList<>();
        int added = 0;
        int reworded = 0;
        for (int i = 0; i < n; i++) {
            Input in = inputs.get(i);
            PlanStep was = matched[i];
            List<String> deps = dependencies(in, i, ids, was);
            String criterion = in.criterion() != null ? in.criterion() : was == null ? "" : was.criterion();
            String givenOwner = in.owner();
            String owner = givenOwner != null ? givenOwner : was == null ? "" : was.owner();
            String intent = kept(in.intent(), was == null ? "" : was.intent());
            String why = kept(in.why(), was == null ? "" : was.why());
            List<String> givenFiles = in.files();
            List<String> files = givenFiles != null ? givenFiles : was == null ? List.of() : was.files();
            Integer givenStage = in.stage();
            int stage = givenStage != null ? givenStage : was == null ? 0 : was.stage();
            if (was == null) {
                out.add(new PlanStep(
                        ids[i],
                        in.text(),
                        in.status(),
                        in.priority(),
                        deps,
                        criterion,
                        false,
                        now,
                        owner,
                        PlanStep.Mark.NONE,
                        null,
                        intent,
                        why,
                        files,
                        stage));
                added++;
            } else {
                if (was.dropped()) {
                    added++;
                } else if (!PlanStep.oneLine(in.text()).equals(was.text())) {
                    reworded++;
                }
                out.add(was.with(
                        in.text(), in.status(), in.priority(), deps, criterion, owner, intent, why, files, stage, now));
            }
        }
        // A step the developer added and not sent stays, after the step it followed (C5).
        String previous = "";
        for (PlanStep s : oldLive) {
            if (s.mark() == PlanStep.Mark.ADDED && used.add(s.id())) {
                int at = 0;
                for (int i = 0; i < out.size(); i++) {
                    if (out.get(i).id().equals(previous)) {
                        at = i + 1;
                    }
                }
                out.add(at, s);
            }
            if (used.contains(s.id())) {
                previous = s.id();
            }
        }
        // Live steps not sent are dropped; dropped ones stay so, oldest first, and the oldest go past the cap.
        int dropped = 0;
        List<PlanStep> gone = new ArrayList<>();
        for (PlanStep s : current.steps()) {
            if (!used.contains(s.id()) && s.dropped()) {
                gone.add(s);
            }
        }
        for (PlanStep s : old) {
            if (!used.contains(s.id()) && !s.dropped()) {
                dropped++;
                gone.add(s.drop());
            }
        }
        while (out.size() + gone.size() > Plan.MAX_KEPT && !gone.isEmpty()) {
            gone.removeFirst();
        }
        out.addAll(gone);
        // A dependency on a step no longer live is gone.
        Set<String> live = new HashSet<>();
        out.stream().filter(s -> !s.dropped()).forEach(s -> live.add(s.id()));
        out.replaceAll(s -> s.dependsOn().stream().allMatch(live::contains)
                ? s
                : s.withDependsOn(s.dependsOn().stream().filter(live::contains).toList()));
        return new Matched(out, next, added, dropped, reworded);
    }

    private static String kept(@Nullable String given, String was) {
        return given == null ? was : given;
    }

    private static List<String> dependencies(Input in, int place, String[] ids, @Nullable PlanStep was) {
        if (in.dependsOn() == null) {
            return was == null ? List.of() : was.dependsOn();
        }
        List<String> deps = new ArrayList<>();
        for (int p : in.dependsOn()) {
            if (p >= 1 && p <= ids.length && p - 1 != place && !deps.contains(ids[p - 1])) {
                deps.add(ids[p - 1]);
            }
        }
        return deps;
    }

    private static @Nullable PlanStep first(List<PlanStep> steps, Set<String> used, String key) {
        for (PlanStep s : steps) {
            if (!used.contains(s.id()) && normal(s.text()).equals(key)) {
                return s;
            }
        }
        return null;
    }

    /** {@code text} as matched: lower case, white space folded, trailing punctuation gone. */
    static String normal(String text) {
        return text.strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").replaceAll("[.!:;,]+$", "");
    }

    /** {@code text}'s character pairs, of its normal form. */
    static Set<String> pairs(String text) {
        String t = normal(text);
        Set<String> out = new HashSet<>();
        for (int i = 0; i + 1 < t.length(); i++) {
            out.add(t.substring(i, i + 2));
        }
        return out;
    }

    /** How alike two pair sets are: 1 the same, 0 nothing in common. */
    static double dice(Set<String> a, Set<String> b) {
        if (a.isEmpty() && b.isEmpty()) {
            return 1;
        }
        int common = 0;
        for (String p : a) {
            if (b.contains(p)) {
                common++;
            }
        }
        return 2.0 * common / (a.size() + b.size());
    }

    /**
     * Whether the dependencies {@code inputs} give go round in a circle: a step that waits, through others, for
     * itself.
     */
    public static boolean circular(List<Input> inputs) {
        Map<Integer, List<Integer>> after = new HashMap<>();
        for (int i = 0; i < inputs.size(); i++) {
            List<Integer> deps = inputs.get(i).dependsOn();
            after.put(
                    i, deps == null ? List.of() : deps.stream().map(p -> p - 1).toList());
        }
        int[] mark = new int[inputs.size()]; // 0 not seen, 1 on the path, 2 done
        for (int i = 0; i < inputs.size(); i++) {
            if (cycleFrom(i, after, mark)) {
                return true;
            }
        }
        return false;
    }

    private static boolean cycleFrom(int i, Map<Integer, List<Integer>> after, int[] mark) {
        if (i < 0 || i >= mark.length || mark[i] == 2) {
            return false;
        }
        if (mark[i] == 1) {
            return true;
        }
        mark[i] = 1;
        for (int d : after.getOrDefault(i, List.of())) {
            if (d != i && cycleFrom(d, after, mark)) {
                return true;
            }
        }
        mark[i] = 2;
        return false;
    }
}
