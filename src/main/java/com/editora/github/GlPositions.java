package com.editora.github;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * Where a line comment drafted in Editora lands on a GitLab merge request's diff. GitLab places a diff note by both
 * line numbers: the old file's for a removed line, the new file's for an added one, and <em>both</em> for an unchanged
 * line — which a draft, written on one side of the side-by-side diff, does not know. So the merge request's own hunks
 * ({@code diff} of {@code …/diffs}) are walked to find the other number. A range names its first and last lines by
 * GitLab's {@code line_code} ({@code sha1(path)_old_new}). Pure — unit-tested.
 */
public final class GlPositions {

    private GlPositions() {}

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final Pattern HUNK = Pattern.compile("^@@ -(\\d+)(?:,\\d+)? \\+(\\d+)(?:,\\d+)? @@");

    /** One line of a diff: its number in the old file and in the new one, 0 on the side it is not on. */
    public record DiffLine(int oldLine, int newLine) {
        /** {@code new} for an added line, {@code old} for a removed or unchanged one — GitLab's {@code type}. */
        String type() {
            return oldLine == 0 ? "new" : newLine == 0 ? "old" : "";
        }
    }

    /** Every line of {@code hunks} (one file's hunks, as GitLab's {@code diff} holds them), in order. */
    public static List<DiffLine> lines(@Nullable String hunks) {
        List<DiffLine> out = new ArrayList<>();
        if (hunks == null) {
            return out;
        }
        int oldNo = 0;
        int newNo = 0;
        boolean inHunk = false;
        for (String line : hunks.split("\n")) { // no trailing empty element: the final newline ends a line
            Matcher m = HUNK.matcher(line);
            if (m.find()) {
                oldNo = Integer.parseInt(m.group(1));
                newNo = Integer.parseInt(m.group(2));
                inHunk = true;
                continue;
            }
            if (!inHunk || line.startsWith("\\")) {
                continue; // a header, or "\ No newline at end of file"
            }
            if (line.startsWith("+")) {
                out.add(new DiffLine(0, newNo++));
            } else if (line.startsWith("-")) {
                out.add(new DiffLine(oldNo++, 0));
            } else if (line.startsWith(" ") || line.isEmpty()) {
                out.add(new DiffLine(oldNo++, newNo++)); // a blank context line whose space was stripped too
            }
        }
        return out;
    }

    /**
     * The diff line a draft's {@code line} on its side ({@code left}: the old file) is: both its numbers. A line the
     * hunks do not show (outside them) is taken as unchanged only on its own side — GitLab then refuses it, which
     * says so.
     */
    public static DiffLine find(List<DiffLine> lines, boolean left, int line) {
        for (DiffLine d : lines) {
            if (left ? d.oldLine() == line : d.newLine() == line) {
                return d;
            }
        }
        return left ? new DiffLine(line, 0) : new DiffLine(0, line);
    }

    /** GitLab's {@code line_code} of {@code line} in the file at {@code path}: {@code sha1(path)_old_new}. */
    static String lineCode(String path, DiffLine line) {
        try {
            byte[] sha = MessageDigest.getInstance("SHA-1").digest(path.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(sha) + "_" + line.oldLine() + "_" + line.newLine();
        } catch (NoSuchAlgorithmException absent) {
            throw new IllegalStateException(absent); // every JDK has SHA-1
        }
    }

    /**
     * The body of {@code POST …/merge_requests/:iid/discussions} for {@code draft}: the comment and its
     * {@code position} on the diff of {@code refs}, the line found in {@code hunks} (the file's diff). A range carries
     * its {@code line_range}.
     */
    public static String discussion(
            PrLineDraft draft, GlabJson.DiffRefs refs, String oldPath, String newPath, @Nullable String hunks) {
        List<DiffLine> all = lines(hunks);
        boolean left = "LEFT".equalsIgnoreCase(draft.side());
        DiffLine end = find(all, left, draft.line());
        ObjectNode json = MAPPER.createObjectNode();
        json.put("body", draft.body());
        ObjectNode pos = json.putObject("position");
        pos.put("position_type", "text");
        pos.put("base_sha", refs.baseSha());
        pos.put("start_sha", refs.startSha());
        pos.put("head_sha", refs.headSha());
        pos.put("old_path", oldPath.isEmpty() ? newPath : oldPath);
        pos.put("new_path", newPath.isEmpty() ? oldPath : newPath);
        if (end.oldLine() > 0) {
            pos.put("old_line", end.oldLine());
        }
        if (end.newLine() > 0) {
            pos.put("new_line", end.newLine());
        }
        if (draft.startLine() > 0 && draft.startLine() < draft.line()) {
            DiffLine start = find(all, left, draft.startLine());
            String codePath = newPath.isEmpty() ? oldPath : newPath;
            ObjectNode range = pos.putObject("line_range");
            rangeEnd(range.putObject("start"), codePath, start);
            rangeEnd(range.putObject("end"), codePath, end);
        }
        return json.toString();
    }

    private static void rangeEnd(ObjectNode node, String path, DiffLine line) {
        node.put("line_code", lineCode(path, line));
        String type = line.type();
        if (type.isEmpty()) {
            node.putNull("type");
        } else {
            node.put("type", type);
        }
        if (line.oldLine() > 0) {
            node.put("old_line", line.oldLine());
        }
        if (line.newLine() > 0) {
            node.put("new_line", line.newLine());
        }
    }
}
