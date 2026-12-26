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
            if (!c.check().isEmpty()) {
                cn.put("check", c.check());
            }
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
        if (o.base().known()) {
            n.putObject("base")
                    .put("head", o.base().head())
                    .put("tree", o.base().tree());
        }
        if (!o.evidence().isEmpty()) {
            ArrayNode evidence = n.putArray("evidence");
            for (Evidence e : o.evidence()) {
                evidence.add(writeEvidence(e));
            }
        }
        if (o.plan().exists()) {
            n.set("plan", writePlan(o.plan()));
        }
        if (o.review().exists() || !o.review().marks().isEmpty()) {
            n.set("review", writeReview(o.review()));
        }
        if (!o.roles().isEmpty()) {
            n.set("roles", writeRoles(o.roles()));
        }
        if (!o.budget().equals(Budget.NONE)) {
            n.set("budget", writeBudget(o.budget()));
        }
        if (!o.recipe().equals(RecipeUse.NONE)) {
            n.set("recipe", writeRecipe(o.recipe()));
        }
        if (!o.suggested().isEmpty()) {
            ArrayNode suggested = n.putArray("suggested");
            o.suggested().forEach(suggested::add);
        }
        if (!o.artifacts().isEmpty()) { // C8
            ArrayNode artifacts = n.putArray("artifacts");
            for (Artifact a : o.artifacts()) {
                artifacts
                        .addObject()
                        .put("id", a.id())
                        .put("kind", a.kind().name())
                        .put("runId", a.runId())
                        .put("turn", a.turn())
                        .put("title", a.title())
                        .put("at", a.at());
            }
        }
        writeHistory(n, o.history());
        if (!o.context().equals(ObjectiveContext.NONE)) { // C11
            ObjectNode c = n.putObject("context");
            o.context().pinned().forEach(c.putArray("pinned")::add);
            o.context().leftOut().forEach(c.putArray("leftOut")::add);
            o.context().untold().forEach(c.putArray("untold")::add);
        }
        writeHandover(n, o.handover());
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
        if (!d.affects().isEmpty()) { // C6
            d.affects().forEach(n.putArray("affects")::add);
        }
        if (!d.blocks().isEmpty()) {
            d.blocks().forEach(n.putArray("blocks")::add);
        }
        if (d.expiresAt() > 0) {
            n.put("expiresAt", d.expiresAt());
        }
        n.put("status", d.status().name());
        if (!d.answer().isEmpty()) {
            n.put("answer", d.answer());
        }
        n.put("askedAt", d.askedAt());
        if (d.answeredAt() > 0) {
            n.put("answeredAt", d.answeredAt());
        }
        if (!d.adr().isEmpty()) {
            n.put("adr", d.adr());
        }
        return n;
    }

    /** The source a run on the base is written with (O5): one no O4 build knows. */
    static final String BASE_SOURCE = "BASE";

    static ObjectNode writeEvidence(Evidence e) {
        ObjectNode n = MAPPER.createObjectNode();
        n.put("id", e.id());
        FailBefore before = e.failBefore();
        // A run on the base is written as source BASE: an O4 build reads a source it does not know as reported, so it
        // never takes this run of other code for a run of the files as they are (and never meets a criterion by it).
        n.put("source", before == null ? e.source().name() : BASE_SOURCE);
        if (before != null) {
            ObjectNode fb = n.putObject("failBefore");
            fb.put("result", before.result().name());
            if (!before.reason().isEmpty()) {
                fb.put("reason", before.reason());
            }
            fb.put("base", before.base());
            fb.put("test", before.test());
        }
        if (!e.runId().isEmpty()) {
            n.put("runId", e.runId());
        }
        n.put("command", e.command());
        if (!e.folder().isEmpty()) {
            n.put("folder", e.folder());
        }
        if (e.whole()) {
            n.put("whole", true);
        }
        n.put("exitCode", e.exitCode());
        n.put("passed", e.passed());
        n.put("failed", e.failed());
        n.put("skipped", e.skipped());
        if (e.kind() != Evidence.Kind.TEST) { // C4
            n.put("kind", e.kind().name());
        }
        if (e.kind() == Evidence.Kind.DIAGNOSTICS) {
            n.putObject("issues")
                    .put("errors", e.issues().errors())
                    .put("warnings", e.issues().warnings())
                    .put("fresh", e.issues().fresh());
        }
        if (!e.methods().isEmpty()) {
            ArrayNode methods = n.putArray("methods");
            for (Evidence.MethodResult m : e.methods()) {
                methods.addObject()
                        .put("class", m.className())
                        .put("name", m.method())
                        .put("passed", m.passed())
                        .put("failed", m.failed());
            }
        }
        if (e.output()) {
            n.put("output", true);
        }
        if (!e.classes().isEmpty()) {
            ArrayNode classes = n.putArray("classes");
            for (Evidence.ClassResult c : e.classes()) {
                classes.addObject()
                        .put("name", c.name())
                        .put("passed", c.passed())
                        .put("failed", c.failed());
            }
        }
        if (e.revision().known()) {
            n.putObject("revision")
                    .put("head", e.revision().head())
                    .put("tree", e.revision().tree());
        }
        if (e.moved()) {
            n.put("moved", true);
        }
        n.put("startedAt", e.startedAt());
        n.put("finishedAt", e.finishedAt());
        if (e.stale()) {
            n.put("stale", true);
            n.put("staleAt", e.staleAt());
        }
        if (e.apart()) { // C8
            n.put("apart", true);
        }
        return n;
    }

    static Evidence readEvidence(JsonNode n) {
        List<Evidence.ClassResult> classes = new ArrayList<>();
        for (JsonNode c : n.path("classes")) {
            classes.add(new Evidence.ClassResult(
                    c.path("name").asText(""),
                    c.path("passed").asInt(0),
                    c.path("failed").asInt(0)));
        }
        List<Evidence.MethodResult> methods = new ArrayList<>();
        for (JsonNode m : n.path("methods")) {
            methods.add(new Evidence.MethodResult(
                    m.path("class").asText(""),
                    m.path("name").asText(""),
                    m.path("passed").asInt(0),
                    m.path("failed").asInt(0)));
        }
        JsonNode issues = n.path("issues");
        JsonNode rev = n.path("revision");
        JsonNode fb = n.path("failBefore");
        boolean onBase = BASE_SOURCE.equals(text(n, "source"));
        FailBefore before = onBase && fb.isObject()
                ? new FailBefore(
                        FailBefore.result(text(fb, "result")),
                        fb.path("reason").asText(""),
                        fb.path("base").asText(""),
                        fb.path("test").asText(""))
                : null;
        return new Evidence(
                required(n, "id"),
                before != null ? Evidence.Source.OBSERVED : Evidence.Source.parse(text(n, "source")),
                n.path("runId").asText(""),
                n.path("command").asText(""),
                n.path("folder").asText(""),
                n.path("whole").asBoolean(false),
                n.path("exitCode").asInt(-1),
                n.path("passed").asInt(0),
                n.path("failed").asInt(0),
                n.path("skipped").asInt(0),
                classes,
                new WorkspaceRevision(
                        rev.path("head").asText(""), rev.path("tree").asText("")),
                n.path("moved").asBoolean(false),
                n.path("startedAt").asLong(0),
                n.path("finishedAt").asLong(0),
                n.path("stale").asBoolean(false),
                n.path("staleAt").asLong(0),
                before,
                Evidence.Kind.parse(text(n, "kind")),
                issues.isObject()
                        ? new Evidence.Issues(
                                issues.path("errors").asInt(0),
                                issues.path("warnings").asInt(0),
                                issues.path("fresh").asInt(Evidence.Issues.UNKNOWN))
                        : Evidence.Issues.NONE,
                methods,
                n.path("output").asBoolean(false),
                n.path("apart").asBoolean(false));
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
                texts(n.path("affects")),
                texts(n.path("blocks")),
                n.path("expiresAt").asLong(0),
                Decision.Status.parse(text(n, "status")),
                n.path("answer").asText(""),
                n.path("askedAt").asLong(0),
                n.path("answeredAt").asLong(0),
                n.path("adr").asText(""));
    }

    private static List<String> texts(JsonNode array) {
        List<String> out = new ArrayList<>();
        array.forEach(t -> out.add(t.asText("")));
        return out;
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
                    c.path("check").asText(""),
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
        List<Evidence> evidence = new ArrayList<>();
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (JsonNode e : n.path("evidence")) {
            try {
                Evidence read = readEvidence(e);
                if (ids.add(read.id())) {
                    evidence.add(read);
                }
            } catch (RuntimeException unreadable) {
                // one that cannot be read is dropped: the criteria it decided are read again from the rest below
            }
        }
        // A criterion that evidence decides takes the status the kept evidence gives, never a stored one alone.
        criteria.replaceAll(c -> c.byEvidence() ? c.withStatus(EvidenceRules.status(c, evidence), c.checkedAt()) : c);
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
                evidence,
                new WorkspaceRevision(
                        n.path("base").path("head").asText(""),
                        n.path("base").path("tree").asText("")),
                readPlan(n.path("plan")),
                readReview(n.path("review")),
                readRecipe(n.path("recipe")),
                readRoles(n.path("roles")),
                readBudget(n.path("budget")),
                readSuggested(n.path("suggested")),
                readArtifacts(n.path("artifacts")),
                readHistory(n.path("history")),
                readContext(n.path("context")),
                readHandover(n.path("handover")),
                Math.max(1, n.path("revision").asInt(1)),
                Math.max(0, n.path("seq").asLong(0)),
                n.path("createdAt").asLong(0),
                n.path("updatedAt").asLong(0));
    }

    /** Its pinned and left-out files (C11): a path this build would not keep is dropped. */
    static ObjectiveContext readContext(JsonNode n) {
        ObjectiveContext out = ObjectiveContext.NONE;
        for (ObjectiveContext.Mark mark : List.of(ObjectiveContext.Mark.PINNED, ObjectiveContext.Mark.LEFT_OUT)) {
            for (String given : texts(n.path(mark == ObjectiveContext.Mark.PINNED ? "pinned" : "leftOut"))) {
                String path = ObjectiveContext.normal(given);
                if (path != null && out.refusal(path, mark) == null) {
                    out = out.with(path, mark, List.of());
                }
            }
        }
        return new ObjectiveContext(out.pinned(), out.leftOut(), texts(n.path("untold")));
    }

    private static void writeHandover(ObjectNode to, Handover h) { // C12
        if (h.equals(Handover.NONE)) {
            return;
        }
        ObjectNode n = to.putObject("handover");
        Handover.Taken t = h.taken();
        if (t != null) {
            n.putObject("taken")
                    .put("at", t.at())
                    .put("ready", t.ready())
                    .put("tree", t.tree())
                    .put("goOn", t.goOn());
        }
        Handover.Returned r = h.returned();
        if (r != null) {
            ObjectNode one = n.putObject("returned")
                    .put("at", r.at())
                    .put("known", r.known())
                    .put("count", r.count());
            r.files().forEach(one.putArray("files")::add);
            r.untold().forEach(one.putArray("untold")::add);
        }
    }

    /** Who has its files (C12). */
    static Handover readHandover(JsonNode n) {
        JsonNode t = n.path("taken");
        JsonNode r = n.path("returned");
        return new Handover(
                t.isObject()
                        ? new Handover.Taken(
                                t.path("at").asLong(0),
                                t.path("ready").asBoolean(false),
                                t.path("tree").asText(""),
                                t.path("goOn").asBoolean(true))
                        : null,
                r.isObject()
                        ? new Handover.Returned(
                                r.path("at").asLong(0),
                                r.path("known").asBoolean(false),
                                Math.max(0, r.path("count").asInt(0)),
                                texts(r.path("files")),
                                texts(r.path("untold")))
                        : null);
    }

    private static void writeHistory(ObjectNode to, ObjectiveHistory h) { // C10
        if (h.equals(ObjectiveHistory.NONE)) {
            return;
        }
        ObjectNode n = to.putObject("history");
        ArrayNode restores = n.putArray("restores");
        for (ObjectiveHistory.Restore r : h.restores()) {
            ObjectNode one = restores.addObject()
                    .put("id", r.id())
                    .put("at", r.at())
                    .put("target", r.target())
                    .put("tree", r.tree())
                    .put("files", r.files());
            ArrayNode reopened = one.putArray("reopened");
            r.reopened().forEach(s -> putCheckpoint(reopened.addObject().put("step", s.step()), s.by()));
            r.untold().forEach(one.putArray("untold")::add);
        }
        ObjectiveHistory.Origin origin = h.origin();
        if (origin != null) {
            n.putObject("origin").put("objective", origin.objectiveId()).put("point", origin.point());
        }
    }

    /** Its history (C10): a restore with no id of this build's kind, or none of its files, is dropped. */
    static ObjectiveHistory readHistory(JsonNode n) {
        List<ObjectiveHistory.Restore> restores = new ArrayList<>();
        for (JsonNode r : n.path("restores")) {
            String id = r.path("id").asText("");
            String tree = r.path("tree").asText("");
            if (id.matches("k[0-9]{1,6}")
                    && !tree.isBlank()
                    && restores.size() < ObjectiveHistory.MAX
                    && restores.stream().noneMatch(x -> x.id().equals(id))) {
                restores.add(new ObjectiveHistory.Restore(
                        id,
                        r.path("at").asLong(0),
                        r.path("target").asText(""),
                        tree,
                        r.path("files").asInt(0),
                        readReopened(r.path("reopened")),
                        texts(r.path("untold"))));
            }
        }
        String from = n.path("origin").path("objective").asText("");
        return new ObjectiveHistory(
                restores,
                from.isBlank()
                        ? null
                        : new ObjectiveHistory.Origin(
                                from, n.path("origin").path("point").asText("")));
    }

    /** Its artifacts (C8): one of a kind this build does not know, or with no id of its own, is dropped. */
    static List<Artifact> readArtifacts(JsonNode n) {
        List<Artifact> out = new ArrayList<>();
        for (JsonNode a : n) {
            Artifact.Kind kind = Artifact.Kind.parse(text(a, "kind"));
            String id = a.path("id").asText("");
            if (kind != null
                    && !id.isBlank()
                    && out.size() < Artifact.MAX
                    && out.stream().noneMatch(x -> x.id().equals(id))) {
                out.add(new Artifact(
                        id,
                        kind,
                        a.path("runId").asText(""),
                        a.path("turn").asInt(0),
                        a.path("title").asText(""),
                        a.path("at").asLong(0)));
            }
        }
        return out;
    }

    /** Suggested criteria (C3): texts, anything else skipped; none when absent (an index older than schema 9). */
    static List<String> readSuggested(JsonNode n) {
        List<String> out = new ArrayList<>();
        if (n.isArray()) {
            for (JsonNode t : n) {
                if (t.isTextual()) {
                    out.add(t.asText());
                }
            }
        }
        return out;
    }

    /** An objective's plan (O6). */
    static ObjectNode writePlan(Plan plan) {
        ObjectNode n = MAPPER.createObjectNode();
        n.put("revision", plan.revision());
        n.put("source", plan.source().name());
        n.put("next", plan.next());
        ArrayNode steps = n.putArray("steps");
        for (PlanStep s : plan.steps()) {
            ObjectNode step = steps.addObject();
            step.put("id", s.id());
            step.put("text", s.text());
            step.put("status", s.status().name());
            if (!s.priority().isEmpty()) {
                step.put("priority", s.priority());
            }
            if (!s.dependsOn().isEmpty()) {
                ArrayNode deps = step.putArray("dependsOn");
                s.dependsOn().forEach(deps::add);
            }
            if (!s.criterion().isEmpty()) {
                step.put("criterion", s.criterion());
            }
            if (s.dropped()) {
                step.put("dropped", true);
            }
            step.put("changedAt", s.changedAt());
            if (!s.owner().isEmpty()) { // C5
                step.put("owner", s.owner());
            }
            if (s.mark() != PlanStep.Mark.NONE) {
                step.put("mark", s.mark().name());
            }
            if (!s.intent().isEmpty()) { // C7
                step.put("intent", s.intent());
            }
            if (!s.why().isEmpty()) {
                step.put("why", s.why());
            }
            if (!s.files().isEmpty()) { // C8
                s.files().forEach(step.putArray("files")::add);
            }
            if (s.stage() > 0) { // C9
                step.put("stage", s.stage());
            }
            PlanStep.Checkpoint kept = s.checkpoint();
            if (kept != null) {
                putCheckpoint(step, kept);
            }
        }
        Plan.Change c = plan.change();
        if (c != null) {
            n.putObject("change")
                    .put("revision", c.revision())
                    .put("added", c.added())
                    .put("dropped", c.dropped())
                    .put("reworded", c.reworded())
                    .put("material", c.material())
                    .put("at", c.at())
                    .put("byYou", c.byYou());
        }
        if (!plan.untold().isEmpty()) { // C5
            ArrayNode untold = n.putArray("untold");
            for (PlanEdit e : plan.untold()) {
                ObjectNode edit = untold.addObject()
                        .put("revision", e.revision())
                        .put("kind", e.kind().name())
                        .put("step", e.stepId())
                        .put("value", e.value());
                if (!e.by().isEmpty()) { // C8
                    edit.put("by", e.by());
                }
            }
        }
        return n;
    }

    private static void putCheckpoint(ObjectNode to, PlanStep.Checkpoint c) {
        to.putObject("checkpoint").put("runId", c.runId()).put("turn", c.turn()).put("tree", c.tree());
    }

    /** The steps a restore reopened (C10); one with no id, or none of its files, is dropped. */
    private static List<ObjectiveHistory.Reopened> readReopened(JsonNode n) {
        List<ObjectiveHistory.Reopened> out = new ArrayList<>();
        for (JsonNode s : n) {
            String step = s.path("step").asText("");
            PlanStep.Checkpoint by = readCheckpoint(s.path("checkpoint"));
            if (!step.isBlank() && by != null) {
                out.add(new ObjectiveHistory.Reopened(step, by));
            }
        }
        return out;
    }

    private static PlanStep.@Nullable Checkpoint readCheckpoint(JsonNode n) {
        String tree = n.path("tree").asText("");
        return tree.isEmpty()
                ? null
                : new PlanStep.Checkpoint(
                        n.path("runId").asText(""), n.path("turn").asInt(0), tree);
    }

    /** A plan as {@link #writePlan} wrote it; {@link Plan#NONE} for none, or one that cannot be read. */
    static Plan readPlan(JsonNode n) {
        if (!n.isObject()) {
            return Plan.NONE;
        }
        try {
            List<PlanStep> steps = new ArrayList<>();
            for (JsonNode s : n.path("steps")) {
                List<String> deps = new ArrayList<>();
                for (JsonNode d : s.path("dependsOn")) {
                    deps.add(d.asText());
                }
                steps.add(new PlanStep(
                        required(s, "id"),
                        s.path("text").asText(""),
                        PlanStep.Status.parse(text(s, "status")),
                        s.path("priority").asText(""),
                        deps,
                        s.path("criterion").asText(""),
                        s.path("dropped").asBoolean(false),
                        s.path("changedAt").asLong(0),
                        s.path("owner").asText(""),
                        PlanStep.Mark.parse(text(s, "mark")),
                        readCheckpoint(s.path("checkpoint")),
                        s.path("intent").asText(""),
                        s.path("why").asText(""),
                        texts(s.path("files")),
                        Math.max(0, s.path("stage").asInt(0))));
            }
            JsonNode c = n.path("change");
            Plan.Change change = c.isObject()
                    ? new Plan.Change(
                            c.path("revision").asInt(0),
                            c.path("added").asInt(0),
                            c.path("dropped").asInt(0),
                            c.path("reworded").asInt(0),
                            c.path("material").asBoolean(false),
                            c.path("at").asLong(0),
                            c.path("byYou").asBoolean(false))
                    : null;
            List<PlanEdit> untold = new ArrayList<>();
            for (JsonNode e : n.path("untold")) {
                PlanEdit.Kind kind = PlanEdit.Kind.parse(text(e, "kind"));
                if (kind != null) {
                    untold.add(new PlanEdit(
                            e.path("revision").asInt(0),
                            kind,
                            e.path("step").asText(""),
                            e.path("value").asText(""),
                            e.path("by").asText("")));
                }
            }
            int revision = n.path("revision").asInt(0);
            if (revision <= 0) {
                return Plan.NONE;
            }
            return new Plan(
                    revision,
                    Plan.Source.parse(text(n, "source")),
                    steps,
                    Math.max(0, n.path("next").asInt(0)),
                    change,
                    untold);
        } catch (RuntimeException unreadable) {
            return Plan.NONE; // the objective is kept; its agent's next plan list makes one again
        }
    }

    /** What review knows of an objective (O8): its turns' files and steps, and what was said of its groups. */
    static ObjectNode writeReview(ObjectiveReview review) {
        ObjectNode n = MAPPER.createObjectNode();
        ArrayNode turns = n.putArray("turns");
        for (TurnRecord t : review.turns()) {
            ObjectNode tn = turns.addObject();
            tn.put("runId", t.runId());
            tn.put("turn", t.turn());
            tn.put("endedAt", t.endedAt());
            ArrayNode files = tn.putArray("files");
            t.files().forEach(files::add);
            ArrayNode steps = tn.putArray("steps");
            t.steps().forEach(steps::add);
            if (t.hasTrees()) { // C7
                tn.put("startedAt", t.startedAt());
                tn.put("startTree", t.startTree());
                tn.put("endTree", t.endTree());
            }
        }
        ArrayNode marks = n.putArray("marks");
        for (GroupReview m : review.marks()) {
            ObjectNode mn = marks.addObject();
            mn.put("key", m.key());
            mn.put("status", m.status().name());
            if (!m.note().isEmpty()) {
                mn.put("note", m.note());
            }
            ObjectNode prints = mn.putObject("fingerprints");
            m.fingerprints().forEach(prints::put);
            mn.put("at", m.at());
        }
        return n;
    }

    /**
     * What {@link #writeReview} wrote; {@link ObjectiveReview#NONE} for none. A turn or mark that cannot be read is
     * dropped alone: the rest is kept, and the objective with it.
     */
    static ObjectiveReview readReview(JsonNode n) {
        if (!n.isObject()) {
            return ObjectiveReview.NONE;
        }
        List<TurnRecord> turns = new ArrayList<>();
        java.util.Set<String> turnKeys = new java.util.HashSet<>();
        for (JsonNode t : n.path("turns")) {
            try {
                List<String> files = new ArrayList<>();
                t.path("files").forEach(f -> files.add(f.asText()));
                List<String> steps = new ArrayList<>();
                t.path("steps").forEach(f -> steps.add(f.asText()));
                int number = t.path("turn").asInt(0);
                if (number <= 0) {
                    continue;
                }
                TurnRecord read = new TurnRecord(
                        required(t, "runId"),
                        number,
                        t.path("endedAt").asLong(0),
                        files,
                        steps,
                        t.path("startedAt").asLong(0),
                        t.path("startTree").asText(""),
                        t.path("endTree").asText(""));
                if (!read.files().isEmpty() && turnKeys.add(read.key())) {
                    turns.add(read);
                }
            } catch (RuntimeException unreadable) {
                // dropped alone: its files are not grouped
            }
        }
        while (turns.size() > ObjectiveReview.MAX_TURNS) {
            turns.removeFirst();
        }
        List<GroupReview> marks = new ArrayList<>();
        java.util.Set<String> markKeys = new java.util.HashSet<>();
        for (JsonNode m : n.path("marks")) {
            try {
                String key = required(m, "key");
                GroupReview.Status status = GroupReview.Status.parse(text(m, "status"));
                if (status == null || !ReviewGroup.validKey(key) || !markKeys.add(key)) {
                    continue;
                }
                java.util.Map<String, String> prints = new java.util.TreeMap<>();
                m.path("fingerprints")
                        .properties()
                        .forEach(e -> prints.put(e.getKey(), e.getValue().asText()));
                marks.add(new GroupReview(
                        key,
                        status,
                        m.path("note").asText(""),
                        prints,
                        m.path("at").asLong(0)));
            } catch (RuntimeException unreadable) {
                // dropped alone: its group is to be reviewed again
            }
        }
        return new ObjectiveReview(turns, marks);
    }

    /** The runs that work beside the lead (O10). */
    static ArrayNode writeRoles(List<Role> roles) {
        ArrayNode a = MAPPER.createArrayNode();
        for (Role r : roles) {
            ObjectNode n = a.addObject();
            n.put("runId", r.runId());
            n.put("kind", r.kind().key());
            if (!r.model().isEmpty()) {
                n.put("model", r.model());
            }
            n.put("addedAt", r.addedAt());
            if (r.apart()) { // C8
                n.put("folder", r.folder());
                n.put("base", r.base());
                n.put("mergedAt", r.mergedAt());
            }
            if (!r.allowed().isEmpty()) {
                r.allowed().forEach(n.putArray("allowed")::add);
            }
            if (r.profile().exists()) { // C9
                n.set("profile", writeProfile(r.profile()));
            }
        }
        return a;
    }

    /** What {@link #writeRoles} wrote; a role of a kind this build does not know, or with no run, is dropped. */
    static List<Role> readRoles(JsonNode a) {
        List<Role> out = new ArrayList<>();
        for (JsonNode n : a) {
            Role.Kind kind = Role.Kind.parse(n.path("kind").asText(""));
            String run = n.path("runId").asText("");
            if (kind != null
                    && !run.isBlank()
                    && out.stream().noneMatch(r -> r.runId().equals(run))) {
                out.add(new Role(
                        run,
                        kind,
                        n.path("model").asText(""),
                        n.path("addedAt").asLong(0),
                        n.path("folder").asText(""),
                        n.path("base").asText(""),
                        n.path("mergedAt").asLong(0),
                        texts(n.path("allowed")),
                        readProfile(n.path("profile"))));
            }
        }
        return out;
    }

    /** Its limits and what was spent (O10). */
    static ObjectNode writeBudget(Budget b) {
        ObjectNode n = MAPPER.createObjectNode();
        n.put("maxTurns", b.maxTurns());
        n.put("maxMinutes", b.maxMinutes());
        n.put("maxCost", b.maxCost());
        n.put("turns", b.turns());
        n.put("workedMs", b.workedMs());
        ArrayNode costs = n.putArray("costs");
        for (Budget.RunCost c : b.costs()) {
            costs.addObject().put("runId", c.runId()).put("total", c.total()).put("last", c.last());
        }
        return n;
    }

    /** What {@link #writeBudget} wrote; {@link Budget#NONE} for none. */
    static Budget readBudget(JsonNode n) {
        if (!n.isObject()) {
            return Budget.NONE;
        }
        List<Budget.RunCost> costs = new ArrayList<>();
        for (JsonNode c : n.path("costs")) {
            String run = c.path("runId").asText("");
            if (!run.isBlank()) {
                costs.add(new Budget.RunCost(
                        run, c.path("total").asDouble(0), c.path("last").asDouble(0)));
            }
        }
        return new Budget(
                n.path("maxTurns").asInt(0),
                n.path("maxMinutes").asInt(0),
                n.path("maxCost").asDouble(0),
                n.path("turns").asInt(0),
                n.path("workedMs").asLong(0),
                costs);
    }

    /** The recipe an objective was started with (O9). */
    static ObjectNode writeRecipe(RecipeUse recipe) {
        ObjectNode n = MAPPER.createObjectNode();
        n.put("file", recipe.file());
        n.put("fingerprint", recipe.fingerprint());
        n.put("name", recipe.name());
        ArrayNode stages = n.putArray("stages");
        for (RecipeUse.Stage s : recipe.stages()) {
            ObjectNode sn = stages.addObject();
            sn.put("title", s.title());
            if (!s.check().isEmpty()) {
                sn.put("check", s.check());
            }
            if (!s.signOff().isEmpty()) {
                sn.put("signOff", s.signOff());
            }
            putTools(sn, s.tools()); // C9
            if (!s.artifacts().isEmpty()) {
                s.artifacts().forEach(sn.putArray("artifacts")::add);
            }
            if (s.failsFirst()) {
                sn.put("failsFirst", true);
            }
        }
        if (recipe.ordered()) {
            n.put("ordered", true);
            n.put("at", recipe.at());
            n.put("since", recipe.since());
        }
        if (!recipe.policies().isEmpty()) {
            ArrayNode policies = n.putArray("policies");
            for (Policy.Use p : recipe.policies()) {
                ObjectNode pn = policies.addObject();
                pn.put("file", p.file());
                pn.put("fingerprint", p.fingerprint());
                pn.put("name", p.name());
                putTools(pn, p.tools());
                if (!p.protect().isEmpty()) {
                    p.protect().forEach(pn.putArray("protect")::add);
                }
            }
        }
        if (recipe.lead().exists()) {
            n.set("lead", writeProfile(recipe.lead()));
        }
        return n;
    }

    private static void putTools(ObjectNode n, ToolLimit tools) {
        if (tools.set()) {
            tools.keys().forEach(n.putArray("tools")::add);
        }
    }

    private static ToolLimit readTools(JsonNode n) {
        return ToolLimit.ofKeys(n.has("tools") ? texts(n.path("tools")) : null);
    }

    /** The agent file a run works by (C9). */
    private static ObjectNode writeProfile(AgentProfile.Use p) {
        ObjectNode n = MAPPER.createObjectNode();
        n.put("file", p.file());
        n.put("fingerprint", p.fingerprint());
        n.put("name", p.name());
        n.put("instructions", p.instructions());
        putTools(n, p.tools());
        return n;
    }

    private static AgentProfile.Use readProfile(JsonNode n) {
        String file = n.path("file").asText("");
        return file.isBlank()
                ? AgentProfile.Use.NONE
                : new AgentProfile.Use(
                        file,
                        n.path("fingerprint").asText(""),
                        n.path("name").asText(""),
                        n.path("instructions").asText(""),
                        readTools(n));
    }

    /**
     * What {@link #writeRecipe} wrote; {@link RecipeUse#NONE} for none. A stage with no title is
     * dropped alone, its criteria the objective's still; in a recipe held to its order it keeps its place, as the stage
     * the objective is in is kept by its place.
     */
    static RecipeUse readRecipe(JsonNode n) {
        if (!n.isObject()) {
            return RecipeUse.NONE;
        }
        List<RecipeUse.Stage> stages = new ArrayList<>();
        boolean ordered = n.path("ordered").asBoolean(false);
        for (JsonNode s : n.path("stages")) {
            if (!ordered && s.path("title").asText("").isBlank()) {
                continue;
            }
            stages.add(new RecipeUse.Stage(
                    s.path("title").asText("").strip(),
                    s.path("check").asText(""),
                    s.path("signOff").asText(""),
                    readTools(s),
                    texts(s.path("artifacts")),
                    s.path("failsFirst").asBoolean(false)));
        }
        List<Policy.Use> policies = new ArrayList<>();
        for (JsonNode p : n.path("policies")) {
            policies.add(new Policy.Use(
                    p.path("file").asText(""),
                    p.path("fingerprint").asText(""),
                    p.path("name").asText(""),
                    readTools(p),
                    texts(p.path("protect"))));
        }
        boolean recipe = !n.path("file").asText("").isBlank();
        return new RecipeUse(
                recipe ? n.path("file").asText("") : "",
                n.path("fingerprint").asText(""),
                n.path("name").asText(""),
                recipe ? stages : List.of(),
                recipe && ordered,
                n.path("at").asInt(0),
                n.path("since").asLong(0),
                policies,
                readProfile(n.path("lead")));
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
