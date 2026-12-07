package com.editora.lsp;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.editora.text.LspTextEdit;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.jspecify.annotations.Nullable;

/**
 * The Spring Boot server's offer to upgrade a Maven project to the latest patch of its Spring Boot version (Spring Boot
 * plan, the Boot upgrade lens).
 *
 * <p>The server makes the offer as an inlay hint on the {@code <version>} of a {@code pom.xml}'s
 * {@code spring-boot-starter-parent}: <i>Upgrade to the Latest Patch</i>, whose command is
 * {@code sts/upgrade/spring-boot-patch} with the project's URI, the target version and whether to ask for a preview.
 * Run, the command upgrades every {@code org.springframework.boot} version in the build file with OpenRewrite and
 * sends the result back as a {@code workspace/applyEdit}, which Editora shows as a diff to accept or reject. Only
 * Maven projects, and only patch upgrades (3.5.3 → 3.5.16), are offered by the server.
 *
 * <p>Pure: reading the server's answer, the lens's texts and the edit's result are tested without a server.
 */
public final class SpringBootUpgrade {

    private SpringBootUpgrade() {}

    /** The server's command that upgrades the project's Spring Boot version. */
    public static final String COMMAND = "sts/upgrade/spring-boot-patch";

    /** Where a Spring Boot version's release notes are; the version follows. */
    static final String RELEASE_NOTES = "https://github.com/spring-projects/spring-boot/releases/tag/v";

    /** How many lines of the pom the inlay hints are asked for: all of any real one. */
    static final int LINES = 100_000;

    /**
     * An offer: upgrade the project at {@code projectUri} to {@code version}, made at {@code line} (zero-based) of the
     * pom, where its Spring Boot version is written.
     */
    public record Offer(String projectUri, String version, int line) {

        /** The command's arguments: the project, the version, and no preview of the server's own. */
        public List<Object> arguments() {
            return List.of(projectUri, version, false);
        }

        /** The release notes of the version offered. */
        public String releaseNotes() {
            return RELEASE_NOTES + version;
        }
    }

    /** The lens the offer is shown as, on the pom's Spring Boot version. */
    public record Lens(Offer offer) {}

    /** The {@code textDocument/inlayHint} parameters that cover the whole document {@code uri}. */
    public static Map<String, Object> inlayHintParams(String uri) {
        return Map.of(
                "textDocument",
                Map.of("uri", uri),
                "range",
                Map.of(
                        "start", Map.of("line", 0, "character", 0),
                        "end", Map.of("line", LINES, "character", 0)));
    }

    /** The upgrade offered among the server's inlay hints {@code answer} (decoded JSON), or null when there is none. */
    public static @Nullable Offer parse(@Nullable Object answer) {
        if (!(answer instanceof JsonArray hints)) {
            return null;
        }
        for (JsonElement hint : hints) {
            if (!(hint instanceof JsonObject h) || !(h.get("label") instanceof JsonArray parts)) {
                continue;
            }
            int line = h.get("position") instanceof JsonObject p && p.get("line") instanceof JsonElement l
                    ? l.getAsInt()
                    : -1;
            for (JsonElement part : parts) {
                Offer offer = part instanceof JsonObject o && o.get("command") instanceof JsonObject c
                        ? offer(c, line)
                        : null;
                if (offer != null) {
                    return offer;
                }
            }
        }
        return null;
    }

    private static @Nullable Offer offer(JsonObject command, int line) {
        if (line < 0
                || !(command.get("command") instanceof JsonElement name)
                || !COMMAND.equals(name.getAsString())
                || !(command.get("arguments") instanceof JsonArray args)
                || args.size() < 2
                || !args.get(0).isJsonPrimitive()
                || !args.get(1).isJsonPrimitive()) {
            return null;
        }
        String project = args.get(0).getAsString();
        String version = args.get(1).getAsString();
        return project.isBlank() || version.isBlank() ? null : new Offer(project, version, line);
    }

    private static final Pattern VERSION = Pattern.compile("<version>\\s*([^<\\s]+)\\s*</version>");

    /** The version written on {@code line} of the pom ({@code <version>3.5.3</version>}), or null. */
    public static @Nullable String writtenVersion(String pom, int line) {
        String[] lines = pom.split("\n", -1);
        if (line < 0 || line >= lines.length) {
            return null;
        }
        Matcher m = VERSION.matcher(lines[line]);
        return m.find() ? m.group(1) : null;
    }

    /**
     * {@code text} (LF line ends) with {@code edits} applied; their positions are zero-based lines and UTF-16 columns
     * of {@code text}, and none overlap. What the diff shows as the result of the server's edit.
     */
    public static String apply(String text, List<LspTextEdit> edits) {
        int[] starts = lineStarts(text);
        List<LspTextEdit> last = new ArrayList<>(edits);
        last.sort(Comparator.comparingInt(LspTextEdit::startLine)
                .thenComparingInt(LspTextEdit::startCol)
                .reversed());
        StringBuilder out = new StringBuilder(text);
        for (LspTextEdit e : last) {
            int from = offset(text, starts, e.startLine(), e.startCol());
            int to = offset(text, starts, e.endLine(), e.endCol());
            out.replace(from, Math.max(from, to), e.newText());
        }
        return out.toString();
    }

    private static int[] lineStarts(String text) {
        List<Integer> starts = new ArrayList<>();
        starts.add(0);
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') {
                starts.add(i + 1);
            }
        }
        return starts.stream().mapToInt(Integer::intValue).toArray();
    }

    private static int offset(String text, int[] starts, int line, int column) {
        if (line >= starts.length) {
            return text.length(); // past the last line: the end, as LSP clients take it
        }
        int end = line + 1 < starts.length ? starts[line + 1] - 1 : text.length();
        return Math.min(starts[line] + Math.max(0, column), end);
    }
}
