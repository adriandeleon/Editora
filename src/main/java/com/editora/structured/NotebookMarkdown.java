package com.editora.structured;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.editora.structured.Notebook.Cell;
import com.editora.structured.Notebook.Output;

/**
 * A notebook as one Markdown document, which the Markdown preview renders, prints and exports: each Markdown cell as
 * it is (its attachments made {@code data:} images), each code cell as a fenced block in the notebook's language
 * under its {@code In [n]}, and its outputs after it (its value under {@code Out [n]}) — printed text and values as plain blocks, images as {@code
 * data:} images, an error as its traceback. An output the preview cannot draw (HTML with no text form, a widget) is
 * named instead. Nothing in a notebook is run: HTML in it goes through the Markdown preview's own safe subset. Pure.
 */
public final class NotebookMarkdown {

    private NotebookMarkdown() {}

    /** The image types a value is drawn as, best first. */
    private static final List<String> IMAGES = List.of("image/png", "image/jpeg", "image/gif", "image/svg+xml");

    private static final Pattern ATTACHMENT = Pattern.compile("\\(attachment:([^)\\s]+)");

    private static final Pattern TAG = Pattern.compile("<[^>]*>");

    /** {@code nb} as Markdown. {@code placeholders} are the texts naming what is not shown (translated). */
    public static String of(Notebook nb, Placeholders placeholders) {
        StringBuilder md = new StringBuilder();
        for (Cell cell : nb.cells()) {
            switch (cell.kind()) {
                case MARKDOWN ->
                    md.append(withAttachments(cell.source(), cell.attachments()).strip());
                case RAW -> fence(md, "", cell.source());
                case CODE -> {
                    md.append('*')
                            .append(cell.executionCount() == null ? "In [ ]:" : "In [" + cell.executionCount() + "]:")
                            .append("*\n\n");
                    fence(md, nb.language(), cell.source());
                    for (Output out : cell.outputs()) {
                        md.append("\n\n");
                        if (out.result()) { // the cell's value, marked as Jupyter does: not read as one more cell
                            md.append('*')
                                    .append(
                                            cell.executionCount() == null
                                                    ? "Out [ ]:"
                                                    : "Out [" + cell.executionCount() + "]:")
                                    .append("*\n\n");
                        }
                        output(md, out, placeholders);
                    }
                }
            }
            md.append("\n\n");
        }
        return md.toString();
    }

    /** The texts for what the preview does not draw. */
    public record Placeholders(String html, String widget, String other) {}

    private static void output(StringBuilder md, Output out, Placeholders placeholders) {
        switch (out.kind()) {
            case STREAM -> fence(md, out.name().equals("stderr") ? "stderr" : "", out.text());
            case ERROR -> fence(md, "", out.text());
            case DATA -> data(md, out.data(), placeholders);
        }
    }

    private static void data(StringBuilder md, Map<String, String> data, Placeholders placeholders) {
        for (String type : IMAGES) {
            String v = data.get(type);
            if (v != null && !v.isBlank()) {
                String base64 = type.equals("image/svg+xml")
                        ? Base64.getEncoder().encodeToString(v.getBytes(StandardCharsets.UTF_8))
                        : v.replaceAll("\\s", "");
                md.append("![](data:")
                        .append(type)
                        .append(";base64,")
                        .append(base64)
                        .append(')');
                return;
            }
        }
        String markdown = data.get("text/markdown");
        if (markdown != null) {
            md.append(markdown.strip());
            return;
        }
        String plain = data.get("text/plain");
        if (plain != null) {
            fence(md, "", plain);
            return;
        }
        String json = data.get("application/json");
        if (json != null) {
            fence(md, "json", json);
            return;
        }
        String html = data.get("text/html");
        if (html != null) {
            String text =
                    TAG.matcher(html).replaceAll(" ").replaceAll("[ \\t]+", " ").strip();
            md.append('*').append(placeholders.html()).append('*');
            if (!text.isEmpty()) {
                md.append("\n\n");
                fence(md, "", text);
            }
            return;
        }
        boolean widget = data.keySet().stream().anyMatch(k -> k.contains("jupyter.widget"));
        md.append('*')
                .append(widget ? placeholders.widget() : placeholders.other())
                .append('*');
    }

    /** {@code text} as a fenced block in {@code language}, its fence longer than any run of backticks in it. */
    public static void fence(StringBuilder md, String language, String text) {
        int longest = 0;
        int run = 0;
        for (int i = 0; i < text.length(); i++) {
            run = text.charAt(i) == '`' ? run + 1 : 0;
            longest = Math.max(longest, run);
        }
        String fence = "`".repeat(Math.max(3, longest + 1));
        String body = text.endsWith("\n") ? text : text + "\n";
        md.append(fence).append(language).append('\n').append(body).append(fence);
    }

    /** A Markdown cell's {@code attachment:name} images made {@code data:} URIs from its attachments. */
    static String withAttachments(String source, Map<String, Map<String, String>> attachments) {
        if (attachments.isEmpty() || !source.contains("attachment:")) {
            return source;
        }
        Matcher m = ATTACHMENT.matcher(source);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            Map<String, String> bundle = attachments.get(m.group(1));
            String replacement = m.group();
            if (bundle != null) {
                for (Map.Entry<String, String> e : bundle.entrySet()) {
                    if (e.getKey().startsWith("image/")) {
                        replacement = "(data:" + e.getKey() + ";base64,"
                                + e.getValue().replaceAll("\\s", "");
                        break;
                    }
                }
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        m.appendTail(sb);
        return sb.toString();
    }
}
