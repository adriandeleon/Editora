package com.editora.objective;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Whether the roles of an objective keep to their own work (C8): the files a writing role changed that are not its
 * steps'. Nothing stops such an edit; it is shown to the developer, who lets it be or has it undone. Pure.
 */
public final class Ownership {

    private Ownership() {}

    /**
     * A file a role changed outside its steps.
     *
     * @param runId the role
     * @param file the file, as {@link TurnRecord#files} names it
     * @param owner the run whose step names it, empty for the lead; null when no step does
     */
    public record Outside(
            String runId,
            String file,
            @org.jspecify.annotations.Nullable String owner) {}

    /**
     * The files {@code o}'s writing roles changed outside their steps, by role, then as they were first changed:
     * <ul>
     *   <li>a role whose steps name files is held to those;
     *   <li>one whose steps name none is held off the files of the others' steps alone: nothing says what is its own;
     *   <li>a file the developer allowed it, or one another run changed at the same time in the same folder, is not
     *       listed: whose edit that was is not known.
     * </ul>
     */
    public static List<Outside> of(Objective o) {
        Map<String, Outside> out = new LinkedHashMap<>();
        for (Role role : o.roles()) {
            if (role.kind().reads()) {
                continue; // held in Plan mode: what changed in its turn is someone else's
            }
            String run = role.runId();
            List<String> own = new ArrayList<>();
            o.plan().steps().stream().filter(s -> s.owner().equals(run)).forEach(s -> own.addAll(s.files()));
            for (TurnRecord t : o.review().turns()) {
                if (!t.runId().equals(run)) {
                    continue;
                }
                for (String file : t.files()) {
                    if (FilePatterns.match(own, file)
                            || role.allowed().contains(file)
                            || (!role.apart() && alsoChanged(o, t, file))) {
                        continue;
                    }
                    String owner = ownerOf(o, run, file);
                    if (owner != null || !own.isEmpty()) {
                        out.putIfAbsent(run + "\n" + file, new Outside(run, file, owner));
                    }
                }
            }
        }
        return List.copyOf(out.values());
    }

    /** The run whose live step, not {@code run}'s, names {@code file}; null for none. */
    private static @org.jspecify.annotations.Nullable String ownerOf(Objective o, String run, String file) {
        for (PlanStep s : o.plan().live()) {
            if (!s.owner().equals(run) && FilePatterns.match(s.files(), file)) {
                return s.owner();
            }
        }
        return null;
    }

    /** Whether a turn of another run that shares its folder changed {@code file} while {@code turn} ran. */
    private static boolean alsoChanged(Objective o, TurnRecord turn, String file) {
        return o.review().turns().stream()
                .filter(t -> !t.runId().equals(turn.runId()) && t.files().contains(file))
                .filter(t -> o.role(t.runId()).map(r -> !r.apart()).orElse(true))
                .anyMatch(t -> t.startedAt() <= turn.endedAt() && t.endedAt() >= turn.startedAt());
    }
}
