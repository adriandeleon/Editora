package com.editora.session;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.editora.agent.AcpJson;
import com.editora.agent.DiffPreview;
import com.editora.agent.TranscriptImage;
import org.jspecify.annotations.Nullable;

/**
 * What one chat's History lists (docs/ade-history.md): every prompt it was sent, and the artifacts its turns left —
 * the files they changed, the pictures attached or returned, the plans asked for and the links the agent gave. Built
 * from what a transcript log shows ({@link TranscriptLog#read}: {@link TranscriptEvent}s and {@link TranscriptLog.Note}s),
 * one entry at a time ({@link #add}), so a log that grew is read on from where it was ({@link ChatHistoryReader}).
 *
 * <p>Each prompt keeps its place: its number among the chat's prompts ({@link Prompt#ordinal}), the turn it started or
 * joined, and when it was sent, which is how the transcript finds its card again. An artifact keeps the prompt it came
 * under. A file is listed once per chat, with the lines its turns' summaries counted and the newest turn that changed
 * it; a picture once per stored file; a link once per address. Pure and not thread-safe: one reader adds, and hands
 * out {@link #snapshot}s.
 */
public final class ChatHistory {

    /** Characters of a prompt kept: a pasted log is listed and found by its start. */
    public static final int MAX_PROMPT_CHARS = 20_000;

    /** Links kept per chat: past this, an agent that printed a page of addresses adds no more. */
    public static final int MAX_LINKS = 200;

    /**
     * A prompt the chat was sent. {@code ordinal}: its place among the chat's prompts, from 0; {@code turn}: the turn it
     * started (or joined, when {@code duringTurn}), from 1; {@code at}: when it was sent, epoch milliseconds, not known
     * when not above 0; {@code autofix}: Auto-fix sent it, not the user; {@code images}: the pictures attached.
     */
    public record Prompt(
            String text, long at, int ordinal, int turn, boolean autofix, boolean duringTurn, int images) {}

    /** What an artifact is. */
    public enum Kind {
        /** A file a turn changed or created. */
        FILE,
        /** A picture: attached to a prompt, or a tool's result (a screenshot). */
        IMAGE,
        /** A plan the agent asked to have approved. */
        PLAN,
        /** An address the agent gave in a reply. */
        LINK
    }

    /**
     * One thing a chat's turns left. {@code name}: what its row says (a file's name, a plan's first line, a link's
     * address); {@code text}: what Copy takes (a path, the plan, the address); {@code file}: the file changed, or the
     * picture's stored file; {@code image}: the picture; {@code prompt}: the ordinal of the prompt it came under (-1:
     * before any); {@code turn}: that prompt's turn; {@code at}: that prompt's time. A file's {@code created},
     * {@code added} and {@code removed} sum its turns' summaries, and {@code turns} counts the turns that changed it.
     */
    public record Artifact(
            Kind kind,
            String name,
            String text,
            @Nullable Path file,
            @Nullable TranscriptImage image,
            int prompt,
            int turn,
            long at,
            boolean created,
            int added,
            int removed,
            int turns) {}

    /** A chat's prompts and artifacts at one moment, oldest first. */
    public record Snapshot(List<Prompt> prompts, List<Artifact> artifacts) {
        public Snapshot {
            prompts = List.copyOf(prompts);
            artifacts = List.copyOf(artifacts);
        }

        /** Nothing: a chat with no log. */
        public static final Snapshot EMPTY = new Snapshot(List.of(), List.of());
    }

    /** An address in a reply: up to a space, a quote or a bracket; trailing punctuation is the sentence's. */
    private static final Pattern URL = Pattern.compile("https?://[^\\s<>()\\[\\]{}\"'`]+");

    private final List<Prompt> prompts = new ArrayList<>();
    /** Every artifact, in the order first seen; a file's or a link's place is kept as it is seen again. */
    private final Map<String, Artifact> artifacts = new LinkedHashMap<>();
    /** Files the current turn already counted: a second summary or diff of it in the same turn is not a turn more. */
    private final java.util.Set<String> turnFiles = new java.util.HashSet<>();

    private int turn;
    private int links;

    /** Adds one entry a log showed: a {@link TranscriptEvent} or a {@link TranscriptLog.Note}; others are ignored. */
    public void add(Object shown) {
        switch (shown) {
            case TranscriptEvent.UserPrompt p -> prompt(p);
            case TranscriptEvent.AgentText t -> links(t.text());
            case TranscriptEvent.ToolCall c -> call(c.call());
            case TranscriptLog.Note n
            when n.kind().equals("files") -> {
                for (TranscriptEvent.FileChange f : n.files()) {
                    file(f.file(), f.created(), f.added(), f.removed(), true);
                }
            }
            case TranscriptLog.Note n when n.kind().equals("plan") -> plan(n);
            // A plan the agent wrote: one artifact per plan, its latest text (a rewrite replaces it in place). One
            // whose
            // approval the agent asked for is that request's plan, listed already.
            case TranscriptEvent.PlanText t when t.asked() -> artifacts.remove("plan:written:" + t.planId());
            case TranscriptEvent.PlanText t -> plan("plan:written:" + t.planId(), t.markdown());
            default -> {
                // replies' thoughts, lines, chapters, notes of other kinds: not prompts, not artifacts
            }
        }
    }

    /** Its prompts and artifacts now. */
    public Snapshot snapshot() {
        return new Snapshot(prompts, List.copyOf(artifacts.values()));
    }

    /** Builds the history of {@code shown}, a log as {@link TranscriptLog#read} gives it. */
    public static ChatHistory of(List<?> shown) {
        ChatHistory h = new ChatHistory();
        for (Object o : shown) {
            h.add(o);
        }
        return h;
    }

    private void prompt(TranscriptEvent.UserPrompt p) {
        boolean during = p.duringTurn() && turn > 0;
        if (!during) {
            turn++;
            turnFiles.clear();
        }
        String text = p.text().length() > MAX_PROMPT_CHARS ? p.text().substring(0, MAX_PROMPT_CHARS) : p.text();
        prompts.add(new Prompt(
                text,
                p.at(),
                prompts.size(),
                turn,
                p.fromAutofix(),
                during,
                p.images().size()));
        for (TranscriptImage image : p.images()) {
            image(image, image.name());
        }
    }

    private void call(AcpJson.ToolCall call) {
        for (TranscriptImage image : call.images()) {
            image(image, call.title() == null || call.title().isBlank() ? image.name() : call.title());
        }
        for (DiffPreview d : call.diffs()) {
            Path file = pathOf(d.path());
            if (file != null) {
                file(file, d.created(), 0, 0, false);
            }
        }
    }

    /**
     * A file a turn changed: a turn's summary ({@code counted}: its lines added and removed are summed) or a tool's diff
     * (only that it changed; the summary counts it).
     */
    private void file(Path path, boolean created, int added, int removed, boolean counted) {
        String key = "file:" + path;
        Artifact was = artifacts.get(key);
        boolean newTurn = turnFiles.add(key);
        Prompt p = lastPrompt();
        artifacts.put(
                key,
                new Artifact(
                        Kind.FILE,
                        path.getFileName() == null
                                ? path.toString()
                                : path.getFileName().toString(),
                        path.toString(),
                        path,
                        null,
                        p == null ? -1 : p.ordinal(),
                        turn,
                        p == null ? TranscriptEvent.UNKNOWN_TIME : p.at(),
                        created || (was != null && was.created()),
                        (was == null ? 0 : was.added()) + (counted ? added : 0),
                        (was == null ? 0 : was.removed()) + (counted ? removed : 0),
                        (was == null ? 0 : was.turns()) + (newTurn ? 1 : 0)));
    }

    private void image(TranscriptImage image, String name) {
        String id = image.fileName();
        if (id == null) {
            id = image.knownHash();
        }
        if (id == null) {
            id = Integer.toString(System.identityHashCode(image)); // in memory only: listed once as it was shown
        }
        String key = "image:" + id;
        if (artifacts.containsKey(key)) {
            return;
        }
        Prompt p = lastPrompt();
        artifacts.put(
                key,
                new Artifact(
                        Kind.IMAGE,
                        name,
                        name,
                        image.file(),
                        image,
                        p == null ? -1 : p.ordinal(),
                        turn,
                        p == null ? TranscriptEvent.UNKNOWN_TIME : p.at(),
                        false,
                        0,
                        0,
                        1));
    }

    private void plan(TranscriptLog.Note note) {
        plan("plan:" + artifacts.size(), note.text()); // empty: a turn that ended in plan mode, the reply above
    }

    /** The plan {@code text} as artifact {@code key}; one that was kept already keeps its place and turn. */
    private void plan(String key, String plan) {
        String text = plan.strip();
        if (text.isEmpty()) {
            return;
        }
        Artifact was = artifacts.get(key);
        if (was != null) {
            artifacts.put(
                    key,
                    new Artifact(
                            Kind.PLAN,
                            firstLine(text),
                            text,
                            null,
                            null,
                            was.prompt(),
                            was.turn(),
                            was.at(),
                            false,
                            0,
                            0,
                            1));
            return;
        }
        Prompt p = lastPrompt();
        artifacts.put(
                key,
                new Artifact(
                        Kind.PLAN,
                        firstLine(text),
                        text,
                        null,
                        null,
                        p == null ? -1 : p.ordinal(),
                        turn,
                        p == null ? TranscriptEvent.UNKNOWN_TIME : p.at(),
                        false,
                        0,
                        0,
                        1));
    }

    private void links(String reply) {
        if (links >= MAX_LINKS || reply.indexOf("://") < 0) {
            return;
        }
        Matcher m = URL.matcher(reply);
        while (m.find() && links < MAX_LINKS) {
            String url = trimUrl(m.group());
            if (url.length() <= "https://".length() || artifacts.containsKey("link:" + url)) {
                continue;
            }
            Prompt p = lastPrompt();
            artifacts.put(
                    "link:" + url,
                    new Artifact(
                            Kind.LINK,
                            url,
                            url,
                            null,
                            null,
                            p == null ? -1 : p.ordinal(),
                            turn,
                            p == null ? TranscriptEvent.UNKNOWN_TIME : p.at(),
                            false,
                            0,
                            0,
                            1));
            links++;
        }
    }

    /** {@code url} without the punctuation that ends the sentence it is in. Pure. */
    static String trimUrl(String url) {
        int end = url.length();
        while (end > 0 && ".,;:!?*_~".indexOf(url.charAt(end - 1)) >= 0) {
            end--;
        }
        return url.substring(0, end);
    }

    /** The first line of {@code text} that says something, without a Markdown heading's marks. Pure. */
    static String firstLine(String text) {
        for (String line : text.split("\n")) {
            String s = line.strip();
            while (s.startsWith("#")) {
                s = s.substring(1);
            }
            s = s.strip();
            if (!s.isEmpty()) {
                return s.length() > 200 ? s.substring(0, 200) + "…" : s;
            }
        }
        return text;
    }

    private @Nullable Prompt lastPrompt() {
        return prompts.isEmpty() ? null : prompts.getLast();
    }

    private static @Nullable Path pathOf(String path) {
        if (path.isBlank()) {
            return null;
        }
        try {
            return Path.of(path);
        } catch (InvalidPathException e) {
            return null;
        }
    }
}
