package com.editora.session;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.UnaryOperator;

import com.editora.agent.AcpJson;
import com.editora.agent.AcpQuestions;
import com.editora.agent.DiffPreview;
import com.editora.agent.TranscriptImage;
import com.fasterxml.jackson.core.JacksonException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * A chat's transcript log, {@code sessions/<id>.jsonl} ({@link SessionCatalog#transcriptFile}): one JSON object per
 * line, one line per entry the transcript showed, so a closed chat can be read without starting its agent, searched,
 * and resumed with what it showed (docs/ade-sessions.md, "Transcript log"; ADE review 2026-12-10, U17).
 *
 * <p>What is kept: prompts (with the uuid each was sent under, and whether it was sent during a turn), the
 * uuids of the agent's own messages ({@code mark}, where a rewind of the conversation resumes), replies, thoughts,
 * tool calls (their state when written; a later state of the same call is another line, and a reader merges them), tool lines, lines, failures, permission requests, plans asked for
 * and how they were answered, the agent's questions and how they were answered, turn summaries, rewinds, chapters, compactions and proposed side sessions; a prompt and a reply keep when they were shown ({@code "at"}). Not kept: the state (title, agent, model, mode, usage, plan), which the catalog record or the next turn
 * carries. Every text goes through the writer's redaction first ({@code redact}), so a secret an agent printed is not
 * kept on disk. A prompt's or a tool call's pictures are named, never held: each is a file in the session's picture
 * folder, named by its content hash ({@link TranscriptImageStore}; docs/ade-transcript.md, "Images").
 *
 * <p>Appends only, never rewrites: a line that cannot be read back (a write cut short, a newer kind) is skipped. Pure
 * apart from {@link #append} and {@link #read}, which touch the disk; neither is for the FX thread.
 */
public final class TranscriptLog {

    private TranscriptLog() {}

    /** The format's version, written on every line. */
    static final int VERSION = 1;

    private static final ObjectMapper M = new ObjectMapper();

    /**
     * One entry a reader shows for what has no event of its own: a permission request, a turn's changed files
     * ({@code files}), a plan asked for and how it was answered ({@code id} names the plan in the log; ADE UI/UX review
     * 2026-12-11, C12), the agent's questions ({@code question}: their JSON, {@link AcpQuestions#parse}) and how they
     * were answered ({@code answered}: the option the card settled with, {@link AcpQuestions#answered} or
     * {@link AcpQuestions#DECLINE_OPTION}).
     */
    public record Note(String kind, String text, long id, List<TranscriptEvent.FileChange> files) {
        public Note {
            files = List.copyOf(files);
        }

        public Note(String kind, String text) {
            this(kind, text, 0, List.of());
        }
    }

    /**
     * Whether {@code request} asks to approve a plan: a request to leave plan mode ({@code switch_mode}), as the ADE's
     * plan card takes it.
     */
    static boolean isPlan(AcpJson.PermissionRequest request) {
        AcpJson.ToolCall call = request.toolCall();
        return call != null && "switch_mode".equals(call.kind());
    }

    /**
     * {@code event} as a log line, its texts through {@code redact}; null for what the log does not keep (state, a
     * settled permission, an empty chunk).
     */
    public static @Nullable String line(TranscriptEvent event, UnaryOperator<String> redact) {
        ObjectNode n = M.createObjectNode().put("v", VERSION);
        switch (event) {
            case TranscriptEvent.UserPrompt p -> {
                n.put("type", "prompt").put("text", redact.apply(p.text()));
                if (p.context() != null) {
                    n.put("context", redact.apply(p.context()));
                }
                if (p.autofix() != null) { // an older build reads it as the user's prompt
                    n.put("origin", "autofix").put("about", redact.apply(p.autofix()));
                }
                putAt(n, p.at());
                if (p.messageId() != null) {
                    n.put("id", p.messageId()); // the uuid the agent keeps the message under (G6)
                }
                if (p.duringTurn()) {
                    n.put("during", true); // sent into the turn that ran (G4)
                }
                putImages(n, p.images());
            }
            case TranscriptEvent.AgentText t -> {
                if (t.text().isEmpty()) {
                    return null;
                }
                n.put("type", "reply").put("text", redact.apply(t.text()));
                putAt(n, t.at());
            }
            case TranscriptEvent.Thought t -> {
                if (t.text().isEmpty()) {
                    return null;
                }
                n.put("type", "thought").put("text", redact.apply(t.text()));
            }
            case TranscriptEvent.MessageMark mark -> n.put("type", "mark").put("id", mark.id());
            case TranscriptEvent.ToolCall c -> writeCall(n.put("type", "tool"), c.call(), redact);
            case TranscriptEvent.ToolLine l -> n.put("type", "toolLine").put("text", redact.apply(l.command()));
            case TranscriptEvent.Line l -> n.put("type", "line").put("text", redact.apply(l.text()));
            case TranscriptEvent.Paused p -> // the card's action means nothing after a restart: a plain line
                n.put("type", "line").put("text", redact.apply(p.logLine()));
            case TranscriptEvent.AutofixResult r -> // an older build drops it
                n.put("type", "autofixResult")
                        .put("text", redact.apply(r.text()))
                        .put("stopped", r.stopped());
            case TranscriptEvent.Failure f -> n.put("type", "failure").put("text", redact.apply(f.message()));
            case TranscriptEvent.Permission p
            when p.request().isQuestion() -> {
                // The agent's questions: shown again as the question card, answered as it was ({@code answered}).
                n.put("type", "question")
                        .put("id", p.id())
                        .put("title", redact.apply(p.request().title()));
                n.set("questions", AcpQuestions.toJson(M, redacted(p.request().questions(), redact)));
            }
            case TranscriptEvent.PermissionSettled s
            when AcpQuestions.answersOf(s.optionId()) != null || AcpQuestions.DECLINE_OPTION.equals(s.optionId()) -> {
                // A question answered: what was picked, or that it was declined. Other settled requests: not kept.
                n.put("type", "answered").put("id", s.id());
                java.util.Map<String, String> answers = AcpQuestions.answersOf(s.optionId());
                if (answers == null) {
                    n.put("declined", true);
                } else {
                    ObjectNode a = n.putObject("answers");
                    answers.forEach((q, answer) -> a.put(redact.apply(q), redact.apply(answer)));
                }
            }
            case TranscriptEvent.Permission p
            when isPlan(p.request()) -> {
                // A plan to approve: shown again as its plan card, not "Asked for permission" (C12).
                AcpJson.ToolCall call =
                        java.util.Objects.requireNonNull(p.request().toolCall());
                n.put("type", "plan")
                        .put("id", p.id())
                        .put("title", redact.apply(p.request().title()))
                        .put("text", redact.apply(call.output().strip()));
            }
            case TranscriptEvent.Permission p ->
                n.put("type", "permission").put("text", redact.apply(p.request().title()));
            // A turn that ended in plan mode: its plan is the reply above, so the line holds none (C12).
            case TranscriptEvent.PlanWait w ->
                n.put("type", "plan").put("id", w.id()).put("text", "").put("wait", true);
            // A plan the agent wrote: its text as last written (an older build drops the line).
            case TranscriptEvent.PlanText t -> {
                n.put("type", "planText").put("id", t.planId()).put("text", redact.apply(t.markdown()));
                if (t.asked()) {
                    n.put("asked", true);
                }
            }
            case TranscriptEvent.PlanRemoved r -> n.put("type", "planRemoved").put("id", r.planId());
            case TranscriptEvent.PlanAnswered a ->
                n.put("type", "planAnswered")
                        .put("id", a.id())
                        .put("outcome", a.outcome().name());
            case TranscriptEvent.TurnSummary s -> n.put("type", "summary").put("files", s.fileCount());
            case TranscriptEvent.TurnFiles f -> {
                n.put("type", "files");
                ArrayNode files = n.putArray("files");
                for (TranscriptEvent.FileChange c : f.files()) {
                    files.addObject()
                            .put("path", c.file().toString())
                            .put("created", c.created())
                            .put("added", c.added())
                            .put("removed", c.removed());
                }
            }
            case TranscriptEvent.Rewound r ->
                n.put("type", "rewound")
                        .put("from", r.fromTurn())
                        .put("to", r.toTurn())
                        .put("text", redact.apply(r.note()));
            case TranscriptEvent.SideNote note -> {
                n.put("type", "sideNote")
                        .put("child", note.childId())
                        .put("title", redact.apply(note.title()))
                        .put("status", note.status().name())
                        .put("text", redact.apply(note.quote()))
                        .put("added", note.added())
                        .put("removed", note.removed())
                        .put("at", note.at());
                if (note.branch() != null) {
                    n.put("branch", note.branch());
                }
            }
            case TranscriptEvent.Chapter c -> {
                n.put("type", "chapter").put("text", redact.apply(c.title()));
                putAt(n, c.at());
            }
            case TranscriptEvent.Compacted c -> {
                n.put("type", "compacted").put("trigger", c.trigger());
                if (c.preTokens() > 0) {
                    n.put("preTokens", c.preTokens());
                }
                putAt(n, c.at());
            }
            case TranscriptEvent.Proposal p -> {
                n.put("type", "proposal")
                        .put("id", p.id())
                        .put("title", redact.apply(p.title()))
                        .put("text", redact.apply(p.brief()))
                        .put("worktree", p.worktree());
                putAt(n, p.at());
            }
            case TranscriptEvent.SideStarted started ->
                n.put("type", "sideStarted")
                        .put("child", started.childId())
                        .put("title", redact.apply(started.title()))
                        .put("at", started.at());
            default -> {
                return null; // state, a settled permission, a clear: not entries of the log
            }
        }
        return n.toString();
    }

    /**
     * Whether {@code event} is an entry the log keeps (what {@link #line} writes a line for), without making the line:
     * cheap, and it reads no picture. Pure.
     */
    public static boolean keeps(TranscriptEvent event) {
        return switch (event) {
            case TranscriptEvent.AgentText t -> !t.text().isEmpty();
            case TranscriptEvent.Thought t -> !t.text().isEmpty();
            case TranscriptEvent.PlanText t -> !t.markdown().isBlank();
            case TranscriptEvent.UserPrompt _,
                    TranscriptEvent.ToolCall _,
                    TranscriptEvent.ToolLine _,
                    TranscriptEvent.Line _,
                    TranscriptEvent.Paused _,
                    TranscriptEvent.Failure _,
                    TranscriptEvent.Permission _,
                    TranscriptEvent.PlanWait _,
                    TranscriptEvent.PlanAnswered _,
                    TranscriptEvent.PlanRemoved _,
                    TranscriptEvent.TurnSummary _,
                    TranscriptEvent.TurnFiles _,
                    TranscriptEvent.Rewound _,
                    TranscriptEvent.AutofixResult _,
                    TranscriptEvent.SideNote _,
                    TranscriptEvent.SideStarted _,
                    TranscriptEvent.Chapter _,
                    TranscriptEvent.Compacted _,
                    TranscriptEvent.Proposal _,
                    TranscriptEvent.MessageMark _ -> true;
            // A question's answer, or that it was declined: other settled requests are not kept (as in line).
            case TranscriptEvent.PermissionSettled s ->
                AcpQuestions.answersOf(s.optionId()) != null || AcpQuestions.DECLINE_OPTION.equals(s.optionId());
            default -> false;
        };
    }

    /**
     * Writes {@code images} as references ({@code "images"}): each its file's name in the session's picture folder (its
     * content hash, {@link TranscriptImageStore}), type, size and dimensions; one not kept says so ({@code "kept":
     * false}). Never the bytes: a log stays small (docs/ade-transcript.md, "Images"). A picture's hash must be known
     * (the store ran first); one whose hash is not is written as not kept.
     */
    private static void putImages(ObjectNode n, List<TranscriptImage> images) {
        if (images.isEmpty()) {
            return;
        }
        ArrayNode out = n.putArray("images");
        for (TranscriptImage image : images) {
            ObjectNode o = out.addObject().put("type", image.mimeType());
            if (!image.name().isEmpty()) {
                o.put("name", image.name());
            }
            String hash = image.knownHash();
            if (!image.kept() || hash == null) {
                o.put("kept", false);
                continue;
            }
            o.put("file", hash + "." + image.extension()).put("size", image.size());
            if (image.width() > 0 && image.height() > 0) {
                o.put("w", image.width()).put("h", image.height());
            }
        }
    }

    /** A picture's file name as a log writes it: its content hash (SHA-256, hex) and a known extension. */
    private static final java.util.regex.Pattern IMAGE_FILE =
            java.util.regex.Pattern.compile("[0-9a-f]{64}\\.(png|jpg|gif|bmp|webp)");

    /**
     * The pictures line {@code n} references, in folder {@code images} (null: not known, so each reads as not kept). A
     * name that is not a content hash's is never resolved: a log line cannot point outside the folder.
     */
    private static List<TranscriptImage> readImages(JsonNode n, @Nullable Path images) {
        JsonNode list = n.path("images");
        if (!list.isArray() || list.isEmpty()) {
            return List.of();
        }
        List<TranscriptImage> out = new ArrayList<>();
        for (JsonNode o : list) {
            String type = o.path("type").asText("image/png");
            String name = o.path("name").asText("");
            String file = o.path("file").asText("");
            if (!o.path("kept").asBoolean(true) || !IMAGE_FILE.matcher(file).matches()) {
                out.add(TranscriptImage.notKept(name, type));
                continue;
            }
            out.add(TranscriptImage.stored(
                    images == null ? null : images.resolve(file),
                    name,
                    type,
                    file.substring(0, file.indexOf('.')),
                    o.path("size").asLong(-1),
                    o.path("w").asInt(0),
                    o.path("h").asInt(0)));
        }
        return out;
    }

    /** {@code questions} with every text through {@code redact}. */
    private static List<AcpQuestions.Question> redacted(
            List<AcpQuestions.Question> questions, UnaryOperator<String> redact) {
        List<AcpQuestions.Question> out = new ArrayList<>();
        for (AcpQuestions.Question q : questions) {
            List<AcpQuestions.Option> options = new ArrayList<>();
            for (AcpQuestions.Option o : q.options()) {
                options.add(new AcpQuestions.Option(
                        redact.apply(o.label()),
                        redact.apply(o.description()),
                        o.preview() == null ? null : redact.apply(o.preview())));
            }
            out.add(q.with(redact.apply(q.header()), redact.apply(q.question()), options));
        }
        return out;
    }

    private static void writeCall(ObjectNode n, AcpJson.ToolCall call, UnaryOperator<String> redact) {
        n.put("id", call.id());
        putImages(n, call.images());
        putIf(n, "title", call.title(), redact);
        putIf(n, "kind", call.kind(), s -> s);
        putIf(n, "status", call.status(), s -> s);
        putIf(n, "command", call.command(), redact);
        if (!call.output().isEmpty()) {
            n.put("output", redact.apply(call.output()));
        }
        if (!call.locations().isEmpty()) {
            ArrayNode locations = n.putArray("locations");
            for (AcpJson.Location l : call.locations()) {
                ObjectNode o = locations.addObject().put("path", l.path());
                if (l.line() != null) {
                    o.put("line", l.line());
                }
            }
        }
        if (!call.diffs().isEmpty()) {
            ArrayNode diffs = n.putArray("diffs");
            for (DiffPreview d : call.diffs()) {
                ObjectNode o = diffs.addObject()
                        .put("path", d.path())
                        .put("created", d.created())
                        .put("added", d.added())
                        .put("removed", d.removed())
                        .put("more", d.more());
                ArrayNode lines = o.putArray("lines");
                for (DiffPreview.Line l : d.lines()) {
                    lines.addObject()
                            .put("k", String.valueOf(l.kind()))
                            .put("t", redact.apply(l.text()))
                            .put("n", l.number());
                }
            }
        }
    }

    /** Writes when an entry was shown ({@code "at"}, epoch milliseconds) when it is known. */
    private static void putAt(ObjectNode n, long at) {
        if (at > 0) {
            n.put("at", at);
        }
    }

    /** When line {@code n}'s entry was shown, or {@link TranscriptEvent#UNKNOWN_TIME} (a log from before times). */
    private static long at(JsonNode n) {
        long at = n.path("at").asLong(TranscriptEvent.UNKNOWN_TIME);
        return at > 0 ? at : TranscriptEvent.UNKNOWN_TIME;
    }

    private static void putIf(ObjectNode n, String key, @Nullable String value, UnaryOperator<String> redact) {
        if (value != null && !value.isEmpty()) {
            n.put(key, redact.apply(value));
        }
    }

    /**
     * What line {@code text} of a log shows: an event, a {@link Note} for a permission request or a turn's files, or
     * null for a line that cannot be read (cut short, of a kind this build does not know).
     */
    public static @Nullable Object parse(String text) {
        return parse(text, null);
    }

    /**
     * As {@link #parse(String)}, the pictures a line references read from folder {@code images}, the session's picture
     * folder ({@link TranscriptImageStore#folderOf}); null: each shows as not kept.
     */
    public static @Nullable Object parse(String text, @Nullable Path images) {
        JsonNode n;
        try {
            n = M.readTree(text);
        } catch (JacksonException e) {
            return null;
        }
        if (n == null || !n.isObject()) {
            return null;
        }
        String s = n.path("text").asText("");
        return switch (n.path("type").asText("")) {
            case "prompt" -> {
                TranscriptEvent.UserPrompt p = TranscriptEvent.UserPrompt.sentAt(
                                s, n.hasNonNull("context") ? n.get("context").asText() : null, true, at(n))
                        .withImages(readImages(n, images))
                        .sentAs(
                                n.hasNonNull("id") ? n.get("id").asText() : null,
                                n.path("during").asBoolean(false));
                yield "autofix".equals(n.path("origin").asText(""))
                        ? p.byAutofix(n.path("about").asText(""))
                        : p;
            }
            case "mark" ->
                n.hasNonNull("id") ? new TranscriptEvent.MessageMark(n.get("id").asText()) : null;
            case "reply" -> new TranscriptEvent.AgentText(s, at(n));
            case "thought" -> new TranscriptEvent.Thought(s);
            case "tool" -> n.hasNonNull("id") ? new TranscriptEvent.ToolCall(readCall(n, images)) : null;
            case "toolLine" -> new TranscriptEvent.ToolLine(s);
            case "line" -> new TranscriptEvent.Line(s);
            case "autofixResult" ->
                new TranscriptEvent.AutofixResult(s, n.path("stopped").asBoolean());
            case "failure" -> new TranscriptEvent.Failure(s, null);
            case "permission" -> new Note("permission", s);
            case "question" ->
                new Note(
                        "question", n.path("questions").toString(), n.path("id").asLong(), List.of());
            case "answered" -> {
                java.util.Map<String, String> answers = new java.util.LinkedHashMap<>();
                for (java.util.Map.Entry<String, JsonNode> e : n.path("answers").properties()) {
                    answers.put(e.getKey(), e.getValue().asText(""));
                }
                String option = n.path("declined").asBoolean(false) || answers.isEmpty()
                        ? AcpQuestions.DECLINE_OPTION
                        : AcpQuestions.answered(answers);
                yield new Note("answered", option, n.path("id").asLong(), List.of());
            }
            case "summary" ->
                new Note("summary", Integer.toString(n.path("files").asInt()));
            case "files" -> new Note("files", fileNames(n.path("files")), 0, fileChanges(n.path("files")));
            case "plan" -> {
                String plan = s.isEmpty() ? n.path("title").asText("") : s;
                yield new Note("plan", plan, n.path("id").asLong(), List.of());
            }
            case "planText" ->
                n.hasNonNull("id") && !s.isBlank()
                        ? new TranscriptEvent.PlanText(
                                n.get("id").asText(), s, n.path("asked").asBoolean(false))
                        : null;
            case "planRemoved" ->
                n.hasNonNull("id") ? new TranscriptEvent.PlanRemoved(n.get("id").asText()) : null;
            case "planAnswered" ->
                new Note(
                        "planAnswered",
                        n.path("outcome").asText(""),
                        n.path("id").asLong(),
                        List.of());
            case "rewound" ->
                new TranscriptEvent.Rewound(n.path("from").asInt(), n.path("to").asInt(), s);
            case "sideNote" -> sideNote(n, s);
            case "chapter" -> new TranscriptEvent.Chapter(s, at(n));
            // An older build skips this line (default), so a log stays readable after a downgrade.
            case "compacted" ->
                new TranscriptEvent.Compacted(
                        n.path("trigger").asText(""), n.path("preTokens").asLong(0), at(n));
            case "proposal" ->
                n.hasNonNull("id")
                        ? new TranscriptEvent.Proposal(
                                n.get("id").asText(),
                                n.path("title").asText(""),
                                s,
                                n.path("worktree").asBoolean(true),
                                at(n))
                        : null;
            // An older build skips this line (default), so a log stays readable after a downgrade.
            case "sideStarted" ->
                n.hasNonNull("child") && !n.path("child").asText("").isBlank()
                        ? new TranscriptEvent.SideStarted(
                                n.path("child").asText(),
                                n.path("title").asText(""),
                                n.path("at").asLong())
                        : null;
            default -> null;
        };
    }

    /** A side session's note as line {@code n} has it ({@code quote} its text); null when it names no chat. */
    private static TranscriptEvent.@Nullable SideNote sideNote(JsonNode n, String quote) {
        String child = n.path("child").asText("");
        if (!SessionRecord.isValidId(child)) {
            return null;
        }
        SessionRecord.Status status;
        try {
            status = SessionRecord.Status.valueOf(n.path("status").asText(""));
        } catch (IllegalArgumentException e) {
            status = SessionRecord.Status.DONE; // a status a later build added: the turn ended
        }
        return new TranscriptEvent.SideNote(
                child,
                n.path("title").asText(""),
                status,
                quote,
                n.hasNonNull("branch") ? n.get("branch").asText() : null,
                n.path("added").asInt(-1),
                n.path("removed").asInt(-1),
                n.path("at").asLong(0));
    }

    /** A turn's changed files as line {@code files} has them: paths, created, lines added and removed. */
    private static List<TranscriptEvent.FileChange> fileChanges(JsonNode files) {
        List<TranscriptEvent.FileChange> out = new ArrayList<>();
        for (JsonNode f : files) {
            String path = f.path("path").asText("");
            if (path.isEmpty()) {
                continue;
            }
            try {
                out.add(new TranscriptEvent.FileChange(
                        Path.of(path),
                        f.path("created").asBoolean(),
                        f.path("added").asInt(),
                        f.path("removed").asInt()));
            } catch (java.nio.file.InvalidPathException e) {
                // a path this system cannot name: its name still shows in the line's text
            }
        }
        return out;
    }

    private static String fileNames(JsonNode files) {
        StringBuilder sb = new StringBuilder();
        for (JsonNode f : files) {
            if (!sb.isEmpty()) {
                sb.append(", ");
            }
            Path p = Path.of(f.path("path").asText(""));
            sb.append(p.getFileName() == null ? p.toString() : p.getFileName().toString());
        }
        return sb.toString();
    }

    private static AcpJson.ToolCall readCall(JsonNode n, @Nullable Path images) {
        List<AcpJson.Location> locations = new ArrayList<>();
        for (JsonNode l : n.path("locations")) {
            locations.add(new AcpJson.Location(
                    l.path("path").asText(""),
                    l.hasNonNull("line") ? l.get("line").asInt() : null));
        }
        List<DiffPreview> diffs = new ArrayList<>();
        for (JsonNode d : n.path("diffs")) {
            List<DiffPreview.Line> lines = new ArrayList<>();
            for (JsonNode l : d.path("lines")) {
                String k = l.path("k").asText(" ");
                lines.add(new DiffPreview.Line(
                        k.isEmpty() ? ' ' : k.charAt(0),
                        l.path("t").asText(""),
                        l.path("n").asInt()));
            }
            diffs.add(new DiffPreview(
                    d.path("path").asText(""),
                    d.path("created").asBoolean(),
                    d.path("added").asInt(),
                    d.path("removed").asInt(),
                    lines,
                    d.path("more").asInt()));
        }
        return new AcpJson.ToolCall(
                n.path("id").asText(),
                text(n, "title"),
                text(n, "kind"),
                text(n, "status"),
                locations,
                n.path("output").asText(""),
                text(n, "command"),
                diffs,
                null,
                readImages(n, images));
    }

    private static @Nullable String text(JsonNode n, String key) {
        return n.hasNonNull(key) ? n.get(key).asText() : null;
    }

    /**
     * Appends {@code lines} to {@code file}, made readable and writable by the owner alone on a POSIX file system when
     * it is new (a chat holds what its agent read). Off the FX thread.
     */
    public static void append(Path file, List<String> lines) throws IOException {
        if (lines.isEmpty()) {
            return;
        }
        Files.createDirectories(file.getParent());
        if (!Files.exists(file)) {
            try {
                if (file.getFileSystem().supportedFileAttributeViews().contains("posix")) {
                    Files.createFile(
                            file, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
                } else {
                    Files.createFile(file);
                }
            } catch (java.nio.file.FileAlreadyExistsException e) {
                // made meanwhile: appended to below
            }
        }
        StringBuilder sb = new StringBuilder();
        for (String l : lines) {
            sb.append(l).append('\n');
        }
        Files.writeString(file, sb, StandardCharsets.UTF_8, StandardOpenOption.APPEND);
    }

    /** Whether {@code file} holds anything: a log was written for its chat. Off the FX thread. */
    public static boolean hasContent(Path file) {
        try {
            return Files.size(file) > 0;
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * What {@code file} shows, oldest first: events and {@link Note}s, unreadable lines skipped; empty when there is no
     * log. Off the FX thread.
     */
    public static List<Object> read(Path file) throws IOException {
        List<Object> out = new ArrayList<>();
        Path images = TranscriptImageStore.folderOf(file);
        try (BufferedReader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            for (String l; (l = r.readLine()) != null; ) {
                if (!l.isBlank()) {
                    Object shown = parse(l, images);
                    if (shown != null) {
                        out.add(shown);
                    }
                }
            }
        } catch (NoSuchFileException e) {
            return List.of();
        }
        return out;
    }

    /** One place a search found its words: the entry's kind and a short piece of its text around them. */
    public record Hit(String kind, String snippet) {}

    /** Characters of text shown either side of a hit. */
    static final int SNIPPET_SIDE = 40;

    /**
     * The entries of {@code file} whose text holds {@code query}, ignoring case, oldest first, at most {@code max}.
     * Reads the file line by line; off the FX thread.
     */
    public static List<Hit> search(Path file, String query, int max) throws IOException {
        List<Hit> hits = new ArrayList<>();
        String q = query.strip().toLowerCase(Locale.ROOT);
        if (q.isEmpty() || max <= 0) {
            return hits;
        }
        for (Object shown : read(file)) {
            String kind;
            String text;
            switch (shown) {
                case TranscriptEvent.UserPrompt p -> {
                    kind = "prompt";
                    text = p.text();
                }
                case TranscriptEvent.AgentText t -> {
                    kind = "reply";
                    text = t.text();
                }
                case TranscriptEvent.Thought t -> {
                    kind = "thought";
                    text = t.text();
                }
                case TranscriptEvent.ToolCall c -> {
                    kind = "tool";
                    text = String.valueOf(c.call().title()) + "\n" + c.call().output();
                }
                case TranscriptEvent.ToolLine l -> {
                    kind = "tool";
                    text = l.command();
                }
                case TranscriptEvent.Line l -> {
                    kind = "line";
                    text = l.text();
                }
                case TranscriptEvent.Failure f -> {
                    kind = "line";
                    text = f.message();
                }
                case TranscriptEvent.Chapter c -> {
                    kind = "line";
                    text = c.title();
                }
                case Note note
                when note.kind().equals("planAnswered") -> {
                    continue; // how a plan was answered: a word of the app's, not the chat's
                }
                case Note note -> {
                    kind = note.kind();
                    text = note.text();
                }
                default -> {
                    continue;
                }
            }
            int at = text.toLowerCase(Locale.ROOT).indexOf(q);
            if (at >= 0) {
                hits.add(new Hit(kind, snippet(text, at, q.length())));
                if (hits.size() >= max) {
                    break;
                }
            }
        }
        return hits;
    }

    /** The text around {@code [at, at + length)} on one line, with "…" where it was cut. Pure. */
    static String snippet(String text, int at, int length) {
        int from = Math.max(0, at - SNIPPET_SIDE);
        int to = Math.min(text.length(), at + length + SNIPPET_SIDE);
        String piece = text.substring(from, to).replaceAll("\\s+", " ").strip();
        return (from > 0 ? "…" : "") + piece + (to < text.length() ? "…" : "");
    }
}
