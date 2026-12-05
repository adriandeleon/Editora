package com.editora.github;

import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

import com.editora.github.RunListParser.RunState;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;

/**
 * A workflow run's jobs ({@code gh run view <id> --json jobs}) and artifacts ({@code gh api
 * repos/{owner}/{repo}/actions/runs/<id>/artifacts}), read with the same tolerant, throw-free {@code readTree} as
 * {@link RunListParser}: bad input is an empty list. Pure — unit-tested.
 */
public final class RunJobsParser {

    private RunJobsParser() {}

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * One job of a run.
     *
     * @param id the job's id, for {@code gh run view --job}
     * @param startedAt when it started (ISO-8601), "" when it has not
     * @param completedAt when it ended (ISO-8601), "" while it runs
     */
    public record Job(
            long id, String name, String status, String conclusion, String startedAt, String completedAt, String url) {

        /** Its state, as a run's ({@link RunState#of}). */
        public RunState state() {
            return RunState.of(status, conclusion);
        }

        /** How long it ran, or null when it has not both started and ended. */
        public @Nullable Duration duration() {
            try {
                if (startedAt.isBlank() || completedAt.isBlank()) {
                    return null;
                }
                Duration d = Duration.between(Instant.parse(startedAt), Instant.parse(completedAt));
                return d.isNegative() ? null : d;
            } catch (DateTimeParseException e) {
                return null;
            }
        }
    }

    /**
     * One artifact a run uploaded.
     *
     * @param expired whether GitHub has deleted its files (past the retention days): it can no longer be downloaded
     */
    public record Artifact(long id, String name, long sizeBytes, boolean expired) {}

    /** The jobs of {@code gh run view <id> --json jobs}, in the order GitHub lists them. */
    public static List<Job> jobs(@Nullable String json) {
        List<Job> out = new ArrayList<>();
        try {
            JsonNode root = json == null || json.isBlank() ? null : MAPPER.readTree(json);
            if (root == null) {
                return out;
            }
            for (JsonNode n : root.path("jobs")) {
                long id = n.path("databaseId").asLong(0);
                if (id <= 0) {
                    continue;
                }
                out.add(new Job(
                        id,
                        text(n, "name"),
                        text(n, "status"),
                        text(n, "conclusion"),
                        text(n, "startedAt"),
                        text(n, "completedAt"),
                        text(n, "url")));
            }
        } catch (Exception e) {
            return List.of();
        }
        return out;
    }

    /** The artifacts of the REST {@code …/actions/runs/<id>/artifacts} answer. */
    public static List<Artifact> artifacts(@Nullable String json) {
        List<Artifact> out = new ArrayList<>();
        try {
            JsonNode root = json == null || json.isBlank() ? null : MAPPER.readTree(json);
            if (root == null) {
                return out;
            }
            for (JsonNode n : root.path("artifacts")) {
                String name = text(n, "name");
                if (name.isBlank()) {
                    continue;
                }
                out.add(new Artifact(
                        n.path("id").asLong(0),
                        name,
                        n.path("size_in_bytes").asLong(0),
                        n.path("expired").asBoolean(false)));
            }
        } catch (Exception e) {
            return List.of();
        }
        return out;
    }

    /** {@code d} as a short duration: {@code 45s}, {@code 3m 07s}, {@code 1h 02m}. Pure. */
    public static String shortDuration(Duration d) {
        long s = d.toSeconds();
        if (s < 60) {
            return s + "s";
        }
        if (s < 3600) {
            return (s / 60) + "m " + String.format("%02d", s % 60) + "s";
        }
        return (s / 3600) + "h " + String.format("%02d", (s % 3600) / 60) + "m";
    }

    private static String text(JsonNode node, String field) {
        JsonNode v = node.get(field);
        return v != null && v.isTextual() ? v.asText() : "";
    }
}
