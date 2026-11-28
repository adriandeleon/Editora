package com.editora.git;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * Pure parser for {@code git blame --porcelain} (or {@code --line-porcelain}) output → one {@link BlameLine}
 * per source line (in file order). Each porcelain block starts with a {@code <commit id> <orig> <final> [<n>]}
 * header, carries {@code author}/{@code author-time}/{@code summary} fields the first time (or, for
 * {@code --line-porcelain}, every time) a commit is named, and ends with the {@code \t}-prefixed content line. Lines not yet committed carry the all-zero sha → {@code uncommitted}. Unit-tested.
 */
public final class BlameParser {

    /**
     * One blamed line: the commit it last changed in, the author, commit time (epoch seconds), and subject.
     * {@code path} is the file's repo-relative name <em>in that commit</em> — blame follows whole-file renames,
     * so for a line older than a move it is the old path, the only one {@code <hash>:<path>} resolves.
     * {@code previousPath} is its name in the commit's parent ({@code null} when the commit added the file),
     * and {@code previousHash} that parent commit — together the file "as of the commit before", which is
     * what annotating the previous revision opens. {@code authorTz} is the author's zone as git writes it
     * ({@code +0100}; {@code null} when not given): the date the author saw, as the Git Log's dates are.
     */
    public record BlameLine(
            String hash,
            String author,
            long epochSeconds,
            String summary,
            boolean uncommitted,
            @Nullable String path,
            @Nullable String previousPath,
            @Nullable String previousHash,
            @Nullable String authorTz) {

        public BlameLine(
                String hash,
                String author,
                long epochSeconds,
                String summary,
                boolean uncommitted,
                @Nullable String path,
                @Nullable String previousPath,
                @Nullable String previousHash) {
            this(hash, author, epochSeconds, summary, uncommitted, path, previousPath, previousHash, null);
        }

        public BlameLine(String hash, String author, long epochSeconds, String summary, boolean uncommitted) {
            this(hash, author, epochSeconds, summary, uncommitted, null, null, null);
        }

        public BlameLine(
                String hash,
                String author,
                long epochSeconds,
                String summary,
                boolean uncommitted,
                String path,
                String previousPath) {
            this(hash, author, epochSeconds, summary, uncommitted, path, previousPath, null);
        }
    }

    /** A block header: the commit id (40 hex digits for SHA-1, 64 for SHA-256), then the line numbers. */
    private static final Pattern HEADER = Pattern.compile("^([0-9a-f]{40,64}) \\d+ \\d+");

    /** What git says about a commit; {@code --porcelain} says it once, in the commit's first block. */
    private static final class CommitInfo {
        String author = "";
        String summary = "";
        long time;

        @Nullable
        String tz;

        @Nullable
        String path;

        @Nullable
        String previousPath;

        @Nullable
        String previousHash;
    }

    private BlameParser() {}

    /**
     * The calendar date of {@code epochSeconds} in the zone {@code tz} ({@code +0100}, git's
     * {@code author-tz}), as ISO {@code yyyy-MM-dd} — the date git's own {@code --date=short} prints, so blame
     * and the Git Log agree on a commit's day. The system zone when {@code tz} is missing or unreadable.
     */
    public static String authorDate(long epochSeconds, @Nullable String tz) {
        ZoneId zone = ZoneId.systemDefault();
        if (tz != null && tz.matches("[+-]\\d{4}")) {
            try {
                zone = ZoneOffset.of(tz.substring(0, 3) + ":" + tz.substring(3));
            } catch (DateTimeException e) {
                // keep the system zone
            }
        }
        return Instant.ofEpochSecond(epochSeconds).atZone(zone).toLocalDate().toString();
    }

    /**
     * Parses {@code --porcelain} or {@code --line-porcelain} output. The former describes a commit only in
     * the first block that names it (and repeats {@code filename}/{@code previous} only for a commit that
     * touched the file under more than one path), so the fields are remembered per commit.
     */
    public static List<BlameLine> parse(String porcelain) {
        List<BlameLine> out = new ArrayList<>();
        if (porcelain == null || porcelain.isEmpty()) {
            return out;
        }
        Map<String, CommitInfo> commits = new HashMap<>();
        String hash = null;
        CommitInfo info = null;
        String blockPrevious = null;
        String blockPreviousHash = null;
        for (String line : porcelain.split("\n", -1)) {
            if (line.startsWith("\t")) {
                // The content line terminates the current block: emit it.
                if (hash != null && info != null) { // set together by the header
                    boolean uncommitted = hash.chars().allMatch(c -> c == '0');
                    out.add(new BlameLine(
                            hash,
                            info.author,
                            info.time,
                            info.summary,
                            uncommitted,
                            info.path,
                            info.previousPath,
                            info.previousHash,
                            info.tz));
                }
                hash = null;
                info = null;
                blockPrevious = null;
                blockPreviousHash = null;
                continue;
            }
            if (info == null) {
                Matcher header = line.length() >= 40 ? HEADER.matcher(line) : null;
                if (header != null && header.find()) {
                    hash = header.group(1);
                    info = commits.computeIfAbsent(hash, h -> new CommitInfo());
                }
                continue; // anything else before a header belongs to no block
            }
            if (line.startsWith("author ")) {
                info.author = line.substring("author ".length()).strip();
            } else if (line.startsWith("author-time ")) {
                try {
                    info.time = Long.parseLong(
                            line.substring("author-time ".length()).strip());
                } catch (NumberFormatException ignored) {
                    // leave time = 0
                }
            } else if (line.startsWith("author-tz ")) {
                info.tz = line.substring("author-tz ".length()).strip();
            } else if (line.startsWith("summary ")) {
                info.summary = line.substring("summary ".length()).strip();
            } else if (line.startsWith("previous ")) {
                // previous <parent commit id> <the file's path there>
                int space = line.indexOf(' ', "previous ".length());
                if (space > 0 && space + 1 < line.length()) {
                    blockPrevious = StatusParser.unquotePath(line.substring(space + 1));
                    blockPreviousHash = line.substring("previous ".length(), space);
                }
            } else if (line.startsWith("filename ")) {
                // Git writes "previous" (when there is one) immediately before "filename", as a pair.
                info.path = StatusParser.unquotePath(line.substring("filename ".length()));
                info.previousPath = blockPrevious;
                info.previousHash = blockPrevious == null ? null : blockPreviousHash;
            }
        }
        return out;
    }
}
