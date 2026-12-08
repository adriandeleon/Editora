package com.editora.structured;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jspecify.annotations.Nullable;

/**
 * A Jupyter notebook ({@code .ipynb}, nbformat 4) read for its preview: its cells in order, each code cell with the
 * outputs it last produced. Text fields a notebook writes either as one string or as a list of lines are joined. Pure.
 *
 * @param language the notebook's language ({@code language_info.name}, else the kernel's), lower case; "" if none
 */
public record Notebook(String language, List<Cell> cells) {

    /** What a cell is. */
    public enum Kind {
        CODE,
        MARKDOWN,
        RAW
    }

    /**
     * One cell.
     *
     * @param executionCount the {@code In [n]} of a code cell that ran, else null
     * @param attachments a Markdown cell's attachments, name → MIME type → base64 data
     */
    public record Cell(
            Kind kind,
            String source,
            @Nullable Integer executionCount,
            List<Output> outputs,
            Map<String, Map<String, String>> attachments) {}

    /** What an output is. */
    public enum OutputKind {
        /** Printed text, {@code stdout} or {@code stderr}. */
        STREAM,
        /** A value: the cell's last expression ({@code execute_result}) or a {@code display()} call. */
        DATA,
        /** An exception. */
        ERROR
    }

    /**
     * One output of a code cell.
     *
     * @param name {@code stdout} or {@code stderr} for a stream; "" otherwise
     * @param text a stream's text, or an error's {@code ename: evalue} and traceback (colour codes taken out)
     * @param data a value's representations, MIME type → content (images base64), in the notebook's order
     * @param result whether it is the cell's value ({@code execute_result}), which Jupyter shows under {@code Out [n]}
     */
    public record Output(OutputKind kind, String name, String text, Map<String, String> data, boolean result) {}

    /** The largest notebook read; past it the preview says so instead. */
    public static final int MAX_CHARS = 64 * 1024 * 1024;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** ANSI colour and cursor codes, which tracebacks carry. */
    private static final Pattern ANSI = Pattern.compile("\u001B\\[[0-9;?]*[A-Za-z]");

    /**
     * {@code text} read as a notebook.
     *
     * @throws IllegalArgumentException when it is not JSON, not a notebook, or a notebook older than nbformat 4
     */
    public static Notebook parse(String text) {
        JsonNode root;
        try {
            root = MAPPER.readTree(text);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException(e.getOriginalMessage(), e);
        }
        if (root == null || !root.isObject() || !root.has("cells") && !root.has("nbformat")) {
            throw new IllegalArgumentException("not a Jupyter notebook");
        }
        int format = root.path("nbformat").asInt(4);
        if (format < 4) {
            throw new IllegalArgumentException("nbformat " + format + " (only 4 is shown)");
        }
        JsonNode meta = root.path("metadata");
        String language = meta.path("language_info").path("name").asText("");
        if (language.isEmpty()) {
            language = meta.path("kernelspec").path("language").asText("");
        }
        List<Cell> cells = new ArrayList<>();
        for (JsonNode c : root.path("cells")) {
            cells.add(cell(c));
        }
        return new Notebook(language.toLowerCase(Locale.ROOT), List.copyOf(cells));
    }

    private static Cell cell(JsonNode c) {
        Kind kind = switch (c.path("cell_type").asText("")) {
            case "code" -> Kind.CODE;
            case "markdown" -> Kind.MARKDOWN;
            default -> Kind.RAW;
        };
        JsonNode count = c.get("execution_count");
        Integer executionCount = count != null && count.isNumber() ? count.asInt() : null;
        List<Output> outputs = new ArrayList<>();
        for (JsonNode o : c.path("outputs")) {
            Output out = output(o);
            if (out != null) {
                outputs.add(out);
            }
        }
        Map<String, Map<String, String>> attachments = new LinkedHashMap<>();
        for (Iterator<Map.Entry<String, JsonNode>> it =
                        c.path("attachments").properties().iterator();
                it.hasNext(); ) {
            Map.Entry<String, JsonNode> a = it.next();
            attachments.put(a.getKey(), bundle(a.getValue()));
        }
        return new Cell(kind, joined(c.get("source")), executionCount, List.copyOf(outputs), Map.copyOf(attachments));
    }

    private static @Nullable Output output(JsonNode o) {
        return switch (o.path("output_type").asText("")) {
            case "stream" ->
                new Output(OutputKind.STREAM, o.path("name").asText("stdout"), joined(o.get("text")), Map.of(), false);
            case "execute_result" -> new Output(OutputKind.DATA, "", "", bundle(o.path("data")), true);
            case "display_data" -> new Output(OutputKind.DATA, "", "", bundle(o.path("data")), false);
            case "error" -> {
                StringBuilder sb = new StringBuilder();
                for (JsonNode line : o.path("traceback")) {
                    sb.append(line.asText("")).append('\n');
                }
                String tb = sb.toString().strip();
                String head =
                        o.path("ename").asText("") + ": " + o.path("evalue").asText("");
                yield new Output(OutputKind.ERROR, "", stripAnsi(tb.isEmpty() ? head : tb), Map.of(), false);
            }
            default -> null;
        };
    }

    /** A MIME bundle, MIME type → content, in its own order. */
    private static Map<String, String> bundle(JsonNode data) {
        Map<String, String> out = new LinkedHashMap<>();
        for (Iterator<Map.Entry<String, JsonNode>> it = data.properties().iterator(); it.hasNext(); ) {
            Map.Entry<String, JsonNode> e = it.next();
            JsonNode v = e.getValue();
            out.put(e.getKey(), v.isTextual() || v.isArray() ? joined(v) : v.toString());
        }
        return out;
    }

    /** A text field, which a notebook writes as one string or as a list of lines. */
    static String joined(@Nullable JsonNode v) {
        if (v == null || v.isNull()) {
            return "";
        }
        if (v.isArray()) {
            StringBuilder sb = new StringBuilder();
            for (JsonNode part : v) {
                sb.append(part.asText(""));
            }
            return sb.toString();
        }
        return v.asText("");
    }

    static String stripAnsi(String s) {
        return ANSI.matcher(s).replaceAll("");
    }
}
