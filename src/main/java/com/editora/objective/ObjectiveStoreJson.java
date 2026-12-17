package com.editora.objective;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * The objective index ({@code objectives/index.json}) and event lines as JSON, field by field with Jackson's tree
 * model, as {@code SessionCatalogJson} reads the session index: unknown fields are ignored, a missing optional one
 * takes its default, and an entry that cannot be read is skipped and counted.
 */
final class ObjectiveStoreJson {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private ObjectiveStoreJson() {}

    /** What an index held. */
    record Parsed(int schemaVersion, List<Objective> objectives, int skipped) {}

    static ObjectNode write(int schemaVersion, List<Objective> objectives) {
        ObjectNode root = MAPPER.createObjectNode();
        root.put("schemaVersion", schemaVersion);
        ArrayNode list = root.putArray("objectives");
        for (Objective o : objectives) {
            list.add(writeObjective(o));
        }
        return root;
    }

    static ObjectNode writeObjective(Objective o) {
        ObjectNode n = MAPPER.createObjectNode();
        n.put("id", o.id());
        n.put("projectFolder", o.projectFolder());
        n.put("outcome", o.outcome());
        if (!o.constraints().isEmpty()) {
            n.put("constraints", o.constraints());
        }
        ArrayNode criteria = n.putArray("criteria");
        for (Criterion c : o.criteria()) {
            ObjectNode cn = criteria.addObject();
            cn.put("id", c.id());
            cn.put("text", c.text());
            cn.put("kind", c.kind().name());
            cn.put("status", c.status().name());
            if (c.checkedAt() > 0) {
                cn.put("checkedAt", c.checkedAt());
            }
        }
        n.putObject("policy").put("autonomy", o.policy().autonomy().name());
        n.put("state", o.state().name());
        if (o.stateReason() != null) {
            n.put("stateReason", o.stateReason());
        }
        ArrayNode runs = n.putArray("runIds");
        o.runIds().forEach(runs::add);
        if (!o.decisions().isEmpty()) {
            ArrayNode decisions = n.putArray("decisions");
            for (Decision d : o.decisions()) {
                decisions.add(writeDecision(d));
            }
        }
        n.put("revision", o.revision());
        n.put("seq", o.seq());
        n.put("createdAt", o.createdAt());
        n.put("updatedAt", o.updatedAt());
        return n;
    }

    static ObjectNode writeDecision(Decision d) {
        ObjectNode n = MAPPER.createObjectNode();
        n.put("id", d.id());
        n.put("runId", d.runId());
        n.put("question", d.question());
        if (!d.context().isEmpty()) {
            n.put("context", d.context());
        }
        ArrayNode options = n.putArray("options");
        for (Decision.Option option : d.options()) {
            ObjectNode on = options.addObject();
            on.put("label", option.label());
            if (!option.tradeoffs().isEmpty()) {
                on.put("tradeoffs", option.tradeoffs());
            }
        }
        if (d.recommended() >= 0) {
            n.put("recommended", d.recommended());
        }
        if (!d.risk().isEmpty()) {
            n.put("risk", d.risk());
        }
        n.put("status", d.status().name());
        if (!d.answer().isEmpty()) {
            n.put("answer", d.answer());
        }
        n.put("askedAt", d.askedAt());
        if (d.answeredAt() > 0) {
            n.put("answeredAt", d.answeredAt());
        }
        return n;
    }

    static Decision readDecision(JsonNode n) {
        List<Decision.Option> options = new ArrayList<>();
        for (JsonNode o : n.path("options")) {
            options.add(new Decision.Option(
                    o.path("label").asText(""), o.path("tradeoffs").asText("")));
        }
        return new Decision(
                required(n, "id"),
                required(n, "runId"),
                required(n, "question"),
                n.path("context").asText(""),
                options,
                n.path("recommended").asInt(-1),
                n.path("risk").asText(""),
                Decision.Status.parse(text(n, "status")),
                n.path("answer").asText(""),
                n.path("askedAt").asLong(0),
                n.path("answeredAt").asLong(0));
    }

    static Parsed read(JsonNode root) {
        int version = root.path("schemaVersion").asInt(0);
        List<Objective> out = new ArrayList<>();
        int skipped = 0;
        for (JsonNode n : root.path("objectives")) {
            try {
                out.add(readObjective(n));
            } catch (RuntimeException e) {
                skipped++;
            }
        }
        return new Parsed(version, out, skipped);
    }

    static Objective readObjective(JsonNode n) {
        List<Criterion> criteria = new ArrayList<>();
        for (JsonNode c : n.path("criteria")) {
            criteria.add(new Criterion(
                    required(c, "id"),
                    c.path("text").asText(""),
                    Criterion.Kind.parse(text(c, "kind")),
                    Criterion.Status.parse(text(c, "status")),
                    c.path("checkedAt").asLong(0)));
        }
        List<String> runs = new ArrayList<>();
        for (JsonNode r : n.path("runIds")) {
            if (r.isTextual() && !r.asText().isBlank()) {
                runs.add(r.asText());
            }
        }
        List<Decision> decisions = new ArrayList<>();
        for (JsonNode d : n.path("decisions")) {
            decisions.add(readDecision(d)); // one that cannot be read skips the objective, as a bad criterion does
        }
        return new Objective(
                required(n, "id"),
                n.path("projectFolder").asText(""),
                required(n, "outcome"),
                n.path("constraints").asText(""),
                criteria,
                new ObjectivePolicy(ObjectivePolicy.Autonomy.parse(text(n.path("policy"), "autonomy"))),
                ObjectiveState.parse(text(n, "state")),
                text(n, "stateReason"),
                runs,
                decisions,
                Math.max(1, n.path("revision").asInt(1)),
                Math.max(0, n.path("seq").asLong(0)),
                n.path("createdAt").asLong(0),
                n.path("updatedAt").asLong(0));
    }

    /** One event as a log line's JSON. */
    static ObjectNode writeEvent(ObjectiveEvent e) {
        ObjectNode n = MAPPER.createObjectNode();
        n.put("v", 1);
        n.put("seq", e.seq());
        n.put("at", e.at());
        n.put("kind", e.kind().name());
        if (e.from() != null) {
            n.put("from", e.from().name());
        }
        if (e.to() != null) {
            n.put("to", e.to().name());
        }
        if (!e.detail().isEmpty()) {
            n.put("detail", e.detail());
        }
        return n;
    }

    static ObjectiveEvent readEvent(JsonNode n) {
        if (!n.hasNonNull("seq") || !n.hasNonNull("kind")) {
            throw new IllegalArgumentException("Not an objective event");
        }
        String from = text(n, "from");
        String to = text(n, "to");
        return new ObjectiveEvent(
                n.path("seq").asLong(),
                n.path("at").asLong(0),
                ObjectiveEvent.Kind.parse(text(n, "kind")),
                from == null ? null : ObjectiveState.parse(from),
                to == null ? null : ObjectiveState.parse(to),
                n.path("detail").asText(""));
    }

    private static @Nullable String text(JsonNode n, String key) {
        return n.hasNonNull(key) ? n.get(key).asText() : null;
    }

    private static String required(JsonNode n, String key) {
        String value = text(n, key);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Missing " + key);
        }
        return value;
    }
}
