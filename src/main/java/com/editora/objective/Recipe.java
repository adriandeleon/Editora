package com.editora.objective;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import com.fasterxml.jackson.databind.JsonNode;
import org.jspecify.annotations.Nullable;

/**
 * A workflow recipe (O9, docs/design/ade/objectives.md): a project's {@code .editora/workflows/<name>.json}, read and
 * checked. It names stages, in order, each with what checks it: an acceptance criterion met by tests or by hand, and a
 * sign-off the developer gives. An objective started with it gets those criteria after the developer's own, the
 * recipe's constraints after theirs, and its stages in the brief. Pure.
 *
 * <p>A recipe can only narrow: its autonomy caps the one the developer chose ({@link #cap}), never raises it; a stage's
 * tools ({@link ToolLimit}, C9) take some away and give none; and it has no field for the agent's permissions, mode or
 * commands. A field it does not know refuses the whole file, so nothing in it is silently taken for something it is not. It is used only once its folder is trusted and this very
 * file (by {@link #fingerprint}) approved: it goes into the agent's prompt.
 *
 * @param name what the composer lists it as, on one line, at most {@link #MAX_NAME} characters
 * @param description what it is for, at most {@link #MAX_DESCRIPTION} characters; empty for none
 * @param autonomy the most autonomy it allows; null for no cap
 * @param constraints what the agent must not do, at most {@link #MAX_CONSTRAINTS} characters; empty for none
 * @param stages one to {@link #MAX_STAGES}, in order
 * @param ordered whether its stages are held to that order (C9: from version {@link #ORDERED})
 */
public record Recipe(
        String name,
        String description,
        ObjectivePolicy.@Nullable Autonomy autonomy,
        String constraints,
        List<Stage> stages,
        boolean ordered) {

    /** One of version 1, whose stages are told in order but not held to it. */
    public Recipe(
            String name,
            String description,
            ObjectivePolicy.@Nullable Autonomy autonomy,
            String constraints,
            List<Stage> stages) {
        this(name, description, autonomy, constraints, stages, false);
    }

    /** The newest version of the file this build reads. */
    public static final int VERSION = 2;

    /** The first version whose stages are worked in order (C9): one at a time, the next once its gate is open. */
    public static final int ORDERED = 2;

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

    /** Most files one stage asks for (C9). */
    public static final int MAX_ARTIFACTS = 5;

    /** The fields a recipe has; any other refuses it. */
    static final List<String> FIELDS = List.of("version", "name", "description", "autonomy", "constraints", "stages");

    /** The fields a stage has; any other refuses its recipe. */
    static final List<String> STAGE_FIELDS = List.of(
            "title", "check", "evidence", "tests", "tasks", "file", "signOff", "tools", "artifacts", "failsFirst");

    /** Those a stage has from version {@link #ORDERED} on. */
    private static final List<String> ORDERED_FIELDS = List.of("tools", "artifacts", "failsFirst");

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
     * @param tools the tools the agent may use in it, besides reading (C9)
     * @param artifacts the files it must leave, paths under the project folder: a criterion each (C9)
     * @param failsFirst whether its gate opens once its test was seen to fail, not once it passes: the stage that
     *     writes the test (C9). The criterion is still met only when it passes
     */
    public record Stage(
            String title,
            String check,
            Criterion.Kind evidence,
            String target,
            String signOff,
            ToolLimit tools,
            List<String> artifacts,
            boolean failsFirst) {

        public Stage {
            title = title.strip();
            check = check.strip();
            Objects.requireNonNull(evidence, "evidence");
            target = Criterion.cleanCheck(evidence, target);
            signOff = signOff.strip();
            Objects.requireNonNull(tools, "tools");
            artifacts = List.copyOf(artifacts);
        }

        /** One with no limit on its tools and no file it must leave. */
        public Stage(String title, String check, Criterion.Kind evidence, String target, String signOff) {
            this(title, check, evidence, target, signOff, ToolLimit.NONE, List.of(), false);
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

    /** {@code text} as a recipe, or why it is not one. */
    public static Parsed parse(String text) {
        try {
            return new Parsed(read(text), null);
        } catch (ProjectJson.Wrong w) {
            return new Parsed(null, w.problem);
        }
    }

    static Recipe read(String text) throws ProjectJson.Wrong {
        JsonNode root = ProjectJson.root(text);
        ProjectJson.unknown(root, FIELDS, "");
        boolean ordered = ProjectJson.version(root, VERSION) >= ORDERED;
        String name = ProjectJson.line(root, "name", "name", MAX_NAME, true);
        String description = ProjectJson.text(root, "description", "description", MAX_DESCRIPTION, false);
        String constraints = ProjectJson.text(root, "constraints", "constraints", MAX_CONSTRAINTS, false);
        ObjectivePolicy.Autonomy autonomy = ProjectJson.autonomy(root);
        JsonNode list = root.get("stages");
        if (list == null) {
            throw new ProjectJson.Wrong("missing", "stages");
        }
        if (!list.isArray()) {
            throw new ProjectJson.Wrong("value", "stages");
        }
        if (list.isEmpty() || list.size() > MAX_STAGES) {
            throw new ProjectJson.Wrong("stages", MAX_STAGES);
        }
        List<Stage> stages = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            stages.add(stage(list.get(i), "stages[" + (i + 1) + "]", ordered));
        }
        return new Recipe(name, description, autonomy, constraints, stages, ordered);
    }

    private static Stage stage(JsonNode n, String at, boolean ordered) throws ProjectJson.Wrong {
        if (!n.isObject()) {
            throw new ProjectJson.Wrong("value", at);
        }
        for (String f : ORDERED_FIELDS) {
            if (!ordered && n.has(f)) {
                throw new ProjectJson.Wrong("needsVersion", at + "." + f, ORDERED);
            }
        }
        ProjectJson.unknown(n, STAGE_FIELDS, at + ".");
        String title = ProjectJson.line(n, "title", at + ".title", PlanStep.MAX_TEXT, true);
        String check = ProjectJson.text(n, "check", at + ".check", PlanStep.MAX_TEXT, false);
        String evidenceName = ProjectJson.text(n, "evidence", at + ".evidence", 40, false);
        Criterion.Kind evidence = switch (evidenceName.toLowerCase(Locale.ROOT)) {
            case "", "manual" -> Criterion.Kind.MANUAL;
            case "test", "tests" -> Criterion.Kind.TEST;
            case "build" -> Criterion.Kind.BUILD;
            case "analysis" -> Criterion.Kind.ANALYSIS;
            case "diagnostics" -> Criterion.Kind.DIAGNOSTICS;
            case "artifact" -> Criterion.Kind.ARTIFACT;
            default -> throw new ProjectJson.Wrong("evidence", at + ".evidence", evidenceName);
        };
        String tests = ProjectJson.text(n, "tests", at + ".tests", Criterion.MAX_CHECK, false);
        if (!tests.isEmpty() && evidence != Criterion.Kind.TEST) {
            throw new ProjectJson.Wrong("testsWithoutTest", at + ".tests");
        }
        String tasks = ProjectJson.text(n, "tasks", at + ".tasks", Criterion.MAX_CHECK, false);
        if (!tasks.isEmpty() && evidence != Criterion.Kind.BUILD && evidence != Criterion.Kind.ANALYSIS) {
            throw new ProjectJson.Wrong("tasksWithoutBuild", at + ".tasks");
        }
        String file = ProjectJson.text(n, "file", at + ".file", Criterion.MAX_CHECK, false);
        if (!file.isEmpty() && evidence != Criterion.Kind.ARTIFACT) {
            throw new ProjectJson.Wrong("fileWithoutArtifact", at + ".file");
        }
        if (evidence == Criterion.Kind.ANALYSIS && tasks.isEmpty()) {
            throw new ProjectJson.Wrong("missing", at + ".tasks");
        }
        if (evidence == Criterion.Kind.ARTIFACT && file.isEmpty()) {
            throw new ProjectJson.Wrong("missing", at + ".file");
        }
        if (check.isEmpty() && (n.has("evidence") || !tests.isEmpty())) {
            throw new ProjectJson.Wrong("missing", at + ".check");
        }
        JsonNode fails = n.get("failsFirst");
        if (fails != null && !fails.isBoolean()) {
            throw new ProjectJson.Wrong("value", at + ".failsFirst");
        }
        boolean failsFirst = fails != null && fails.booleanValue();
        if (failsFirst && evidence != Criterion.Kind.TEST) {
            throw new ProjectJson.Wrong("testsWithoutTest", at + ".failsFirst");
        }
        String target = evidence == Criterion.Kind.DIAGNOSTICS ? Criterion.NEW_ISSUES : tests + tasks + file;
        String signOff = ProjectJson.text(n, "signOff", at + ".signOff", PlanStep.MAX_TEXT, false);
        return new Stage(
                title,
                check,
                evidence,
                target,
                signOff,
                ProjectJson.tools(n, at + ".tools"),
                ProjectJson.paths(n, "artifacts", at + ".artifacts", MAX_ARTIFACTS, false),
                failsFirst);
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
