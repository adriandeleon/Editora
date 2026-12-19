package com.editora.objective;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;

/**
 * A workflow recipe (O9, docs/design/ade/objectives.md): a project's {@code .editora/workflows/<name>.json}, read and
 * checked. It names stages, in order, each with what checks it: an acceptance criterion met by tests or by hand, and a
 * sign-off the developer gives. An objective started with it gets those criteria after the developer's own, the
 * recipe's constraints after theirs, and its stages in the brief. Pure.
 *
 * <p>A recipe can only narrow: its autonomy caps the one the developer chose ({@link #cap}), never raises it, and it
 * has no field for the agent's permissions, mode, tools or commands. A field it does not know refuses the whole file, so
 * nothing in it is silently taken for something it is not. It is used only once its folder is trusted and this very
 * file (by {@link #fingerprint}) approved: it goes into the agent's prompt.
 *
 * @param name what the composer lists it as, on one line, at most {@link #MAX_NAME} characters
 * @param description what it is for, at most {@link #MAX_DESCRIPTION} characters; empty for none
 * @param autonomy the most autonomy it allows; null for no cap
 * @param constraints what the agent must not do, at most {@link #MAX_CONSTRAINTS} characters; empty for none
 * @param stages one to {@link #MAX_STAGES}, in order
 */
public record Recipe(
        String name,
        String description,
        ObjectivePolicy.@Nullable Autonomy autonomy,
        String constraints,
        List<Stage> stages) {

    /** The version of the file this build reads. */
    public static final int VERSION = 1;

    /** The largest file read, in bytes. */
    public static final int MAX_BYTES = 64 * 1024;

    /** Longest {@link #name}. */
    public static final int MAX_NAME = 80;

    /** Longest {@link #description}. */
    public static final int MAX_DESCRIPTION = 300;

    /** Longest {@link #constraints}. */
    public static final int MAX_CONSTRAINTS = 500;

    /** Most stages. */
    public static final int MAX_STAGES = 12;

    /** The fields a recipe has; any other refuses it. */
    static final List<String> FIELDS = List.of("version", "name", "description", "autonomy", "constraints", "stages");

    /** The fields a stage has; any other refuses its recipe. */
    static final List<String> STAGE_FIELDS = List.of("title", "check", "evidence", "tests", "tasks", "file", "signOff");

    private static final ObjectMapper JSON = new ObjectMapper();

    public Recipe {
        name = name.strip();
        description = description.strip();
        constraints = constraints.strip();
        stages = List.copyOf(stages);
    }

    /**
     * One stage.
     *
     * @param title what it does, on one line, at most {@link PlanStep#MAX_TEXT} characters
     * @param check the criterion that checks it; empty for none
     * @param evidence what meets {@link #check}: the developer ({@link Criterion.Kind#MANUAL}), or a check Editora
     *     observes: tests, a build, static analysis, diagnostics or an artifact (C4)
     * @param target what that check names, as {@link Criterion#check} has it: a test class or method ({@code
     *     ParserTest}), a build's or an analyser's tasks, an artifact's file
     * @param signOff the criterion the developer ticks once the stage is done, in the recipe's words; empty for none
     */
    public record Stage(String title, String check, Criterion.Kind evidence, String target, String signOff) {

        public Stage {
            title = title.strip();
            check = check.strip();
            Objects.requireNonNull(evidence, "evidence");
            target = Criterion.cleanCheck(evidence, target);
            signOff = signOff.strip();
        }
    }

    /**
     * Why a file cannot be used: {@code key} names an {@code ade.recipe.problem.<key>} string, {@code args} its
     * arguments (a field's path, a number).
     */
    public record Problem(String key, List<String> args) {

        public Problem {
            args = List.copyOf(args);
        }

        static Problem of(String key, Object... args) {
            List<String> out = new ArrayList<>();
            for (Object a : args) {
                out.add(String.valueOf(a));
            }
            return new Problem(key, out);
        }
    }

    /** A file read: its recipe, or why it has none. */
    public record Parsed(@Nullable Recipe recipe, @Nullable Problem problem) {}

    /**
     * A recipe the developer chose for an objective: the file it came from (its name in {@code .editora/workflows/}),
     * the fingerprint approved, and what it said then.
     */
    public record Chosen(String file, String fingerprint, Recipe recipe) {}

    /** Thrown inside {@link #parse} with what is wrong. */
    private static final class Wrong extends Exception {
        final Problem problem;

        Wrong(Problem problem) {
            super(problem.key(), null, false, false);
            this.problem = problem;
        }
    }

    /** {@code text} as a recipe, or why it is not one. */
    public static Parsed parse(String text) {
        try {
            return new Parsed(read(text), null);
        } catch (Wrong w) {
            return new Parsed(null, w.problem);
        }
    }

    private static Recipe read(String text) throws Wrong {
        if (text.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw new Wrong(Problem.of("size", MAX_BYTES / 1024));
        }
        JsonNode root;
        try {
            root = JSON.readTree(text);
        } catch (Exception e) {
            throw new Wrong(Problem.of("json"));
        }
        if (root == null || !root.isObject()) {
            throw new Wrong(Problem.of("json"));
        }
        unknown(root, FIELDS, "");
        JsonNode version = root.get("version");
        if (version == null) {
            throw new Wrong(Problem.of("missing", "version"));
        }
        if (!version.isInt() || version.intValue() != VERSION) {
            throw new Wrong(Problem.of("version", version.asText(), VERSION));
        }
        String name = text(root, "name", "name", MAX_NAME, true);
        if (name.contains("\n") || name.contains("\r")) {
            throw new Wrong(Problem.of("value", "name"));
        }
        String description = text(root, "description", "description", MAX_DESCRIPTION, false);
        String constraints = text(root, "constraints", "constraints", MAX_CONSTRAINTS, false);
        ObjectivePolicy.Autonomy autonomy = null;
        if (root.has("autonomy")) {
            autonomy = autonomy(text(root, "autonomy", "autonomy", 40, true));
        }
        JsonNode list = root.get("stages");
        if (list == null) {
            throw new Wrong(Problem.of("missing", "stages"));
        }
        if (!list.isArray()) {
            throw new Wrong(Problem.of("value", "stages"));
        }
        if (list.isEmpty() || list.size() > MAX_STAGES) {
            throw new Wrong(Problem.of("stages", MAX_STAGES));
        }
        List<Stage> stages = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            stages.add(stage(list.get(i), "stages[" + (i + 1) + "]"));
        }
        return new Recipe(name, description, autonomy, constraints, stages);
    }

    private static Stage stage(JsonNode n, String at) throws Wrong {
        if (!n.isObject()) {
            throw new Wrong(Problem.of("value", at));
        }
        unknown(n, STAGE_FIELDS, at + ".");
        String title = text(n, "title", at + ".title", PlanStep.MAX_TEXT, true);
        if (title.contains("\n") || title.contains("\r")) {
            throw new Wrong(Problem.of("value", at + ".title"));
        }
        String check = text(n, "check", at + ".check", PlanStep.MAX_TEXT, false);
        String evidenceName = text(n, "evidence", at + ".evidence", 40, false);
        Criterion.Kind evidence = switch (evidenceName.toLowerCase(Locale.ROOT)) {
            case "", "manual" -> Criterion.Kind.MANUAL;
            case "test", "tests" -> Criterion.Kind.TEST;
            case "build" -> Criterion.Kind.BUILD;
            case "analysis" -> Criterion.Kind.ANALYSIS;
            case "diagnostics" -> Criterion.Kind.DIAGNOSTICS;
            case "artifact" -> Criterion.Kind.ARTIFACT;
            default -> throw new Wrong(Problem.of("evidence", at + ".evidence", evidenceName));
        };
        String tests = text(n, "tests", at + ".tests", Criterion.MAX_CHECK, false);
        if (!tests.isEmpty() && evidence != Criterion.Kind.TEST) {
            throw new Wrong(Problem.of("testsWithoutTest", at + ".tests"));
        }
        String tasks = text(n, "tasks", at + ".tasks", Criterion.MAX_CHECK, false);
        if (!tasks.isEmpty() && evidence != Criterion.Kind.BUILD && evidence != Criterion.Kind.ANALYSIS) {
            throw new Wrong(Problem.of("tasksWithoutBuild", at + ".tasks"));
        }
        String file = text(n, "file", at + ".file", Criterion.MAX_CHECK, false);
        if (!file.isEmpty() && evidence != Criterion.Kind.ARTIFACT) {
            throw new Wrong(Problem.of("fileWithoutArtifact", at + ".file"));
        }
        if (evidence == Criterion.Kind.ANALYSIS && tasks.isEmpty()) {
            throw new Wrong(Problem.of("missing", at + ".tasks"));
        }
        if (evidence == Criterion.Kind.ARTIFACT && file.isEmpty()) {
            throw new Wrong(Problem.of("missing", at + ".file"));
        }
        if (check.isEmpty() && (n.has("evidence") || !tests.isEmpty())) {
            throw new Wrong(Problem.of("missing", at + ".check"));
        }
        String target = evidence == Criterion.Kind.DIAGNOSTICS ? Criterion.NEW_ISSUES : tests + tasks + file;
        String signOff = text(n, "signOff", at + ".signOff", PlanStep.MAX_TEXT, false);
        return new Stage(title, check, evidence, target, signOff);
    }

    /** Refuses a field of {@code n} not in {@code known}, named after {@code prefix}. */
    private static void unknown(JsonNode n, List<String> known, String prefix) throws Wrong {
        Set<String> fields = Set.copyOf(known);
        for (Iterator<String> it = n.fieldNames(); it.hasNext(); ) {
            String f = it.next();
            if (!fields.contains(f)) {
                throw new Wrong(Problem.of("field", prefix + f));
            }
        }
    }

    /** Field {@code field} of {@code n} as text, stripped: absent is empty, unless {@code required}. */
    private static String text(JsonNode n, String field, String at, int max, boolean required) throws Wrong {
        JsonNode v = n.get(field);
        if (v == null || v.isNull()) {
            if (required) {
                throw new Wrong(Problem.of("missing", at));
            }
            return "";
        }
        if (!v.isTextual()) {
            throw new Wrong(Problem.of("value", at));
        }
        String s = v.textValue().strip();
        if (required && s.isEmpty()) {
            throw new Wrong(Problem.of("missing", at));
        }
        if (s.length() > max) {
            throw new Wrong(Problem.of("tooLong", at, max));
        }
        return s;
    }

    private static ObjectivePolicy.Autonomy autonomy(String name) throws Wrong {
        return switch (name.toLowerCase(Locale.ROOT).replace('-', '_').replace(' ', '_')) {
            case "plan_only" -> ObjectivePolicy.Autonomy.PLAN_ONLY;
            case "collaborative" -> ObjectivePolicy.Autonomy.COLLABORATIVE;
            case "autonomous" -> ObjectivePolicy.Autonomy.AUTONOMOUS;
            default -> throw new Wrong(Problem.of("autonomy", name));
        };
    }

    /**
     * The autonomy an objective gets: the developer's {@code chosen}, capped by the recipe's {@code most} (null: no
     * cap). A recipe can lower it, never raise it.
     */
    public static ObjectivePolicy.Autonomy cap(
            ObjectivePolicy.Autonomy chosen, ObjectivePolicy.@Nullable Autonomy most) {
        return most != null && most.ordinal() < chosen.ordinal() ? most : chosen;
    }

    /**
     * The fingerprint an approval is kept by: the SHA-256 (hex) of the file's text, line ends made {@code \n} first,
     * as for {@code .editora/worktree.json}, so a checkout on Windows and one elsewhere agree.
     */
    public static String fingerprint(String text) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(text.replace("\r\n", "\n").replace('\r', '\n').getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is missing", e); // every JDK has it
        }
    }
}
