package com.editora.session;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.editora.agent.AcpJson;
import org.jspecify.annotations.Nullable;

/**
 * A chat's transcript as Markdown (docs/ade-transcript.md, "Export"), made from what its log keeps
 * ({@link TranscriptLog#read}), whose texts were redacted as they were written: so an export never holds a secret the
 * log does not. Prompts and replies are sections; thoughts and tool calls are folded {@code <details>} blocks (a call's
 * later states merged into its first place); a permission asked, a plan and how it was answered, a turn's files, a
 * side session's note and a line are one line each; chapters are headings. The log keeps no pictures, so there are no
 * picture links. Pure.
 */
public final class TranscriptMarkdown {

    private TranscriptMarkdown() {}

    /** The words of the export, in English as the log's other words are (the file is for anyone who reads it). */
    static final String YOU = "You";

    static final String AGENT = "Agent";

    /**
     * {@code shown} (a log as {@link TranscriptLog#read} gives it) as a Markdown document titled {@code title}, saying
     * it was exported at {@code exportedAt} (epoch milliseconds) in {@code zone}.
     */
    public static String of(String title, List<Object> shown, long exportedAt, ZoneId zone) {
        StringBuilder md = new StringBuilder();
        md.append("# ")
                .append(oneLine(title.isBlank() ? "Untitled session" : title))
                .append("\n\n");
        md.append("_Exported from Editora on ")
                .append(time(exportedAt, zone, true))
                .append(". Secrets were redacted when the transcript was written._\n");
        for (Object o : merged(shown)) {
            block(md, o, zone);
        }
        return md.toString().stripTrailing() + "\n";
    }

    /** {@code shown} with each tool call's states merged into its first place. */
    static List<Object> merged(List<Object> shown) {
        Map<String, Integer> at = new LinkedHashMap<>();
        List<Object> out = new ArrayList<>(shown.size());
        for (Object o : shown) {
            if (o instanceof TranscriptEvent.ToolCall c) {
                Integer i = at.get(c.call().id());
                if (i != null && out.get(i) instanceof TranscriptEvent.ToolCall before) {
                    out.set(i, new TranscriptEvent.ToolCall(TranscriptEvent.ToolCall.merged(before.call(), c.call())));
                    continue;
                }
                at.put(c.call().id(), out.size());
            }
            out.add(o);
        }
        return out;
    }

    private static void block(StringBuilder md, Object o, ZoneId zone) {
        switch (o) {
            case TranscriptEvent.UserPrompt p -> {
                section(md, YOU, p.at(), zone);
                md.append(p.text().strip()).append('\n');
                String context = p.context();
                if (context != null && !context.isBlank()) {
                    details(md, "Context", fenced(context.strip(), ""));
                }
            }
            case TranscriptEvent.AgentText t -> {
                section(md, AGENT, t.at(), zone);
                md.append(t.text().strip()).append('\n');
            }
            case TranscriptEvent.Thought t -> details(md, "Thought", t.text().strip());
            case TranscriptEvent.ToolCall c -> tool(md, c.call());
            case TranscriptEvent.ToolLine l ->
                line(md, "⚙ `" + l.command().strip().replace("`", "'") + "`");
            case TranscriptEvent.Line l -> line(md, "_" + oneLine(l.text()) + "_");
            case TranscriptEvent.Failure f -> line(md, "**The turn failed:** " + oneLine(f.message()));
            case TranscriptEvent.Rewound r -> line(md, "↶ " + oneLine(r.note()));
            case TranscriptEvent.SideNote n -> {
                String quote = n.quote().isBlank() ? "" : ": “" + oneLine(n.quote()) + "”";
                line(md, "⑂ Side session “" + oneLine(n.title()) + "”, " + status(n.status()) + quote);
            }
            case TranscriptEvent.Chapter c -> {
                md.append("\n## ").append(oneLine(c.title()));
                if (c.at() > 0) {
                    md.append(" · ").append(time(c.at(), zone, false));
                }
                md.append('\n');
            }
            case TranscriptEvent.Compacted _ -> line(md, "_The agent compacted its context here._");
            case TranscriptEvent.Proposal p -> {
                line(md, "⑂ Proposed side session: **" + oneLine(p.title()) + "**");
                details(md, "Brief", p.brief().strip());
            }
            case TranscriptLog.Note n -> note(md, n);
            default -> {}
        }
    }

    private static void note(StringBuilder md, TranscriptLog.Note n) {
        switch (n.kind()) {
            case "permission" -> line(md, "Asked for permission: " + oneLine(n.text()));
            case "summary" -> line(md, "✎ " + n.text() + (n.text().equals("1") ? " file changed" : " files changed"));
            case "files" -> {
                List<String> names = new ArrayList<>();
                for (TranscriptEvent.FileChange f : n.files()) {
                    names.add("`" + f.file().toString().replace("`", "'") + "` +" + f.added() + " −" + f.removed());
                }
                line(md, "Files: " + (names.isEmpty() ? oneLine(n.text()) : String.join(", ", names)));
            }
            case "plan" -> {
                if (n.text().isBlank()) {
                    line(md, "Plan: the reply above.");
                } else {
                    details(md, "Plan", n.text().strip());
                }
            }
            case "planAnswered" -> line(md, "Plan answered: " + planOutcome(n.text()));
            default -> line(md, oneLine(n.text()));
        }
    }

    private static String planOutcome(String outcome) {
        return outcome.isBlank() ? "answered" : outcome.toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    private static String status(SessionRecord.Status status) {
        return status.name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    /** A tool call as a folded block: its title and status, then its command, the files it touched, what it returned. */
    private static void tool(StringBuilder md, AcpJson.ToolCall call) {
        String title = call.title() == null || call.title().isBlank() ? call.id() : call.title();
        String status = call.status() == null || call.status().isBlank() ? "" : " · " + call.status();
        StringBuilder body = new StringBuilder();
        String command = call.command();
        if (command != null && !command.isBlank()) {
            body.append(fenced(command.strip(), "sh")).append('\n');
        }
        for (AcpJson.Location l : call.locations()) {
            body.append("- `")
                    .append(l.path().replace("`", "'"))
                    .append(l.line() == null ? "" : ":" + l.line())
                    .append("`\n");
        }
        if (!call.output().isBlank()) {
            if (!body.isEmpty()) {
                body.append('\n');
            }
            body.append(fenced(call.output().strip(), ""));
        }
        details(md, "⚙ " + oneLine(title) + status, body.toString().strip());
    }

    private static void section(StringBuilder md, String who, long at, ZoneId zone) {
        md.append("\n### ").append(who);
        if (at > 0) {
            md.append(" · ").append(time(at, zone, false));
        }
        md.append("\n\n");
    }

    private static void line(StringBuilder md, String text) {
        md.append("\n- ").append(text).append('\n');
    }

    /** A {@code <details>} block, folded, its summary {@code summary} (escaped) and its body Markdown. */
    private static void details(StringBuilder md, String summary, String body) {
        md.append("\n<details><summary>").append(html(oneLine(summary))).append("</summary>\n\n");
        if (!body.isBlank()) {
            md.append(body).append("\n\n");
        }
        md.append("</details>\n");
    }

    private static final Pattern TICKS = Pattern.compile("`{3,}");

    /** {@code text} in a code fence longer than any run of backticks in it, so it cannot end early. */
    static String fenced(String text, String language) {
        int longest = 2;
        Matcher m = TICKS.matcher(text);
        while (m.find()) {
            longest = Math.max(longest, m.end() - m.start());
        }
        String fence = "`".repeat(longest + 1);
        return fence + language + "\n" + text + "\n" + fence + "\n";
    }

    /** {@code text} on one line: line breaks and runs of white space folded to one space. */
    static String oneLine(String text) {
        return text.strip().replaceAll("\\s+", " ");
    }

    /** {@code text} with the HTML specials escaped, for a {@code <summary>}. */
    static String html(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static String time(long at, ZoneId zone, boolean withDate) {
        DateTimeFormatter f = DateTimeFormatter.ofPattern(withDate ? "yyyy-MM-dd HH:mm" : "HH:mm", Locale.ROOT);
        return f.format(Instant.ofEpochMilli(at).atZone(zone));
    }

    /** A file name for {@code title}'s export: its words joined by dashes, {@code .md}; "session.md" for none. */
    public static String fileName(@Nullable String title) {
        String base = title == null
                ? ""
                : title.strip()
                        .toLowerCase(Locale.ROOT)
                        .replaceAll("[^\\p{L}\\p{N}]+", "-")
                        .replaceAll("^-+|-+$", "");
        if (base.length() > 60) {
            base = base.substring(0, 60).replaceAll("-+$", "");
        }
        return (base.isEmpty() ? "session" : base) + ".md";
    }
}
