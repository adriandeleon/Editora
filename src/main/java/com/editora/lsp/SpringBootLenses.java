package com.editora.lsp;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.jspecify.annotations.Nullable;

/**
 * The Spring Boot server's live notes on a Java file: what the running app it is connected to says about the code on
 * screen, pushed in its own {@code sts/highlight} notification ({@code {doc: {uri, version}, codeLenses: [...]}})
 * rather than answered to {@code textDocument/codeLens}. A bean says what it is wired to ({@code → HelloController},
 * {@code ← GreetingService}: its hover says more), a request mapping gives the running app's URL for it. Each push
 * replaces the document's notes; an empty one takes them away (the app stopped). Pure.
 */
public final class SpringBootLenses {

    /** The notification. */
    public static final String NOTIFICATION = "sts/highlight";

    /** A note's command that shows the server's hover at a position (its argument: {@code {line, character}}). */
    public static final String SHOW_HOVER = "sts.showHoverAtPosition";

    /** A note's command that opens a URL (its argument: the URL). */
    public static final String OPEN_URL = "vscode-spring-boot.open.url";

    /** What a note does when clicked. */
    public enum Action {
        /** Shows the hover at {@link Lens#line()}/{@link Lens#character()}: what the running app says of it. */
        HOVER,
        /** Opens {@link Lens#url()} in the browser. */
        OPEN_URL
    }

    /** One note: where it is, what it says, and what a click does. */
    public record Lens(
            int line,
            int character,
            String title,
            Action action,
            @Nullable String url) {}

    /** A push: the document it is for, the version of its text the notes are for (null: not said) and its notes. */
    public record Highlight(String uri, @Nullable Integer version, List<Lens> lenses) {
        public Highlight {
            lenses = List.copyOf(lenses);
        }
    }

    private SpringBootLenses() {}

    /**
     * The notes in a {@code sts/highlight} push, or null when it names no document. A note without a title, or with a
     * command Editora does not carry out, is left out.
     */
    public static @Nullable Highlight parse(@Nullable JsonObject params) {
        JsonObject doc = params == null ? null : object(params, "doc");
        String uri = doc == null ? null : string(doc, "uri");
        if (params == null || uri == null) {
            return null;
        }
        List<Lens> out = new ArrayList<>();
        JsonArray lenses = params.has("codeLenses") && params.get("codeLenses").isJsonArray()
                ? params.getAsJsonArray("codeLenses")
                : new JsonArray();
        for (JsonElement e : lenses) {
            Lens lens = e.isJsonObject() ? lens(e.getAsJsonObject()) : null;
            if (lens != null) {
                out.add(lens);
            }
        }
        JsonElement version = doc == null ? null : doc.get("version");
        Integer v = version != null
                        && version.isJsonPrimitive()
                        && version.getAsJsonPrimitive().isNumber()
                ? version.getAsInt()
                : null;
        return new Highlight(uri, v, out);
    }

    private static @Nullable Lens lens(JsonObject json) {
        JsonObject command = object(json, "command");
        JsonObject start = object(object(json, "range"), "start");
        String title = command == null ? null : string(command, "title");
        String id = command == null ? null : string(command, "command");
        if (command == null || start == null || title == null || title.isBlank() || id == null) {
            return null;
        }
        int line = integer(start, "line");
        int character = integer(start, "character");
        JsonArray args = command.has("arguments") && command.get("arguments").isJsonArray()
                ? command.getAsJsonArray("arguments")
                : new JsonArray();
        return switch (id) {
            case SHOW_HOVER -> {
                JsonObject at = !args.isEmpty() && args.get(0).isJsonObject()
                        ? args.get(0).getAsJsonObject()
                        : null;
                yield new Lens(
                        at == null ? line : integer(at, "line"),
                        at == null ? character : integer(at, "character"),
                        title,
                        Action.HOVER,
                        null);
            }
            case OPEN_URL -> {
                String url = !args.isEmpty() && args.get(0).isJsonPrimitive()
                        ? args.get(0).getAsString()
                        : null;
                yield url != null && (url.startsWith("http://") || url.startsWith("https://"))
                        ? new Lens(line, character, title, Action.OPEN_URL, url)
                        : null;
            }
            default -> null;
        };
    }

    private static @Nullable JsonObject object(@Nullable JsonObject json, String key) {
        return json != null && json.has(key) && json.get(key).isJsonObject() ? json.getAsJsonObject(key) : null;
    }

    private static @Nullable String string(JsonObject json, String key) {
        return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsString() : null;
    }

    private static int integer(JsonObject json, String key) {
        return json.has(key)
                        && json.get(key).isJsonPrimitive()
                        && json.get(key).getAsJsonPrimitive().isNumber()
                ? json.get(key).getAsInt()
                : 0;
    }
}
