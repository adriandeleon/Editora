package com.editora.objective;

import java.util.ArrayList;
import java.util.List;

/**
 * The recipe an objective was started with (O9), as it keeps it: the file, the fingerprint the developer approved, its
 * name, and its stages, each with the ids of the criteria made for it. Pure.
 *
 * @param file the file's name in {@code .editora/workflows/}; empty for {@link #NONE}
 * @param fingerprint the SHA-256 of the text approved ({@link Recipe#fingerprint})
 * @param name its name then
 * @param stages its stages then, in order
 */
public record RecipeUse(String file, String fingerprint, String name, List<Stage> stages) {

    /** No recipe. */
    public static final RecipeUse NONE = new RecipeUse("", "", "", List.of());

    public RecipeUse {
        stages = List.copyOf(stages);
    }

    /**
     * One stage as the objective keeps it.
     *
     * @param title what it does
     * @param check the id of the criterion that checks it; empty for none
     * @param signOff the id of the developer's sign-off criterion; empty for none
     */
    public record Stage(String title, String check, String signOff) {

        /** Its criteria's ids, the check first. */
        public List<String> criteria() {
            List<String> out = new ArrayList<>();
            if (!check.isEmpty()) {
                out.add(check);
            }
            if (!signOff.isEmpty()) {
                out.add(signOff);
            }
            return out;
        }

        /**
         * Whether {@code objective} met it: it has criteria and each is there and met. A criterion edited away leaves
         * it not met.
         */
        public boolean met(Objective objective) {
            List<String> ids = criteria();
            return !ids.isEmpty()
                    && ids.stream()
                            .allMatch(id ->
                                    objective.criterion(id).map(Criterion::met).orElse(false));
        }
    }

    /** Whether there is one. */
    public boolean exists() {
        return !file.isEmpty();
    }

    /** What an objective starts with once {@code chosen} is applied to what the developer typed. */
    public record Applied(List<Criterion> criteria, String constraints, ObjectivePolicy policy, RecipeUse use) {}

    /**
     * {@code chosen} applied to the developer's {@code criteria}, {@code constraints} and {@code policy}: the recipe's
     * criteria after theirs, numbered on; its constraints after theirs; the autonomy capped ({@link Recipe#cap}), never
     * raised. A stage's check is met by hand or by what Editora observes, as the recipe says; its sign-off is the developer's.
     */
    public static Applied apply(
            Recipe.Chosen chosen, List<Criterion> criteria, String constraints, ObjectivePolicy policy) {
        Recipe recipe = chosen.recipe();
        List<Criterion> out = new ArrayList<>(criteria);
        int next = 0;
        for (Criterion c : criteria) {
            next = Math.max(next, number(c.id()));
        }
        List<Stage> stages = new ArrayList<>();
        for (Recipe.Stage s : recipe.stages()) {
            String check = "";
            String signOff = "";
            if (!s.check().isEmpty()) {
                check = "c" + (++next);
                out.add(new Criterion(check, s.check(), s.evidence(), s.target(), Criterion.Status.UNVERIFIED, 0));
            }
            if (!s.signOff().isEmpty()) {
                signOff = "c" + (++next);
                out.add(Criterion.manual(signOff, s.signOff()));
            }
            stages.add(new Stage(s.title(), check, signOff));
        }
        String joined = constraints.isEmpty()
                ? recipe.constraints()
                : recipe.constraints().isEmpty() ? constraints : constraints + "; " + recipe.constraints();
        ObjectivePolicy capped = new ObjectivePolicy(Recipe.cap(policy.autonomy(), recipe.autonomy()));
        return new Applied(
                out, joined, capped, new RecipeUse(chosen.file(), chosen.fingerprint(), recipe.name(), stages));
    }

    /** The number of criterion id {@code cN}; 0 for another id. */
    private static int number(String id) {
        if (id.length() > 1 && id.charAt(0) == 'c') {
            try {
                return Integer.parseInt(id.substring(1));
            } catch (NumberFormatException e) {
                return 0;
            }
        }
        return 0;
    }
}
