package com.editora.objective;

import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import org.jspecify.annotations.Nullable;

/**
 * A project's policy (C9): an {@code .editora/policies/<name>.json}, read and checked. It holds every objective it is
 * used for, whatever its recipe: constraints for the brief, the most autonomy, the tools permitted, and the files no
 * agent may change. It can only narrow, and it is used only once its folder is trusted and this very file approved, as a
 * {@link Recipe} is. Pure.
 *
 * @param name what the composer lists it as, on one line
 * @param description what it is for; empty for none
 * @param autonomy the most autonomy it allows; null for no cap
 * @param constraints what the agent must not do; empty for none
 * @param tools the tools it permits
 * @param protect the files no agent may change ({@link FilePatterns}); empty for none
 */
public record Policy(
        String name,
        String description,
        ObjectivePolicy.@Nullable Autonomy autonomy,
        String constraints,
        ToolLimit tools,
        List<String> protect) {

    /** The version of the file this build reads. */
    public static final int VERSION = 1;

    /** The fields a policy has; any other refuses it. */
    static final List<String> FIELDS =
            List.of("version", "name", "description", "autonomy", "constraints", "tools", "protect");

    public Policy {
        protect = List.copyOf(protect);
    }

    /** A policy the developer chose: its file's name in {@code .editora/policies/} and the fingerprint approved. */
    public record Chosen(String file, String fingerprint, Policy policy) {}

    /**
     * A policy as an objective keeps it: what still holds it while it runs. Its constraints are the objective's own, its
     * autonomy already capped that of the objective.
     */
    public record Use(String file, String fingerprint, String name, ToolLimit tools, List<String> protect) {
        public Use {
            protect = List.copyOf(protect);
        }

        static Use of(Chosen c) {
            return new Use(
                    c.file(),
                    c.fingerprint(),
                    c.policy().name(),
                    c.policy().tools(),
                    c.policy().protect());
        }
    }

    /** {@code text} as a policy, or what is wrong with it. */
    static Policy parse(String text) throws ProjectJson.Wrong {
        JsonNode root = ProjectJson.root(text);
        ProjectJson.unknown(root, FIELDS, "");
        ProjectJson.version(root, VERSION);
        return new Policy(
                ProjectJson.line(root, "name", "name", Recipe.MAX_NAME, true),
                ProjectJson.text(root, "description", "description", Recipe.MAX_DESCRIPTION, false),
                ProjectJson.autonomy(root),
                ProjectJson.text(root, "constraints", "constraints", Recipe.MAX_CONSTRAINTS, false),
                ProjectJson.tools(root, "tools"),
                ProjectJson.paths(root, "protect", "protect", FilePatterns.MAX, true));
    }
}
