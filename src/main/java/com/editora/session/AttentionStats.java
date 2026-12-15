package com.editora.session;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.IsoFields;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.editora.io.AtomicFileWrite;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jspecify.annotations.Nullable;

/**
 * How much of the user's attention the ADE's sessions took, counted per ISO week on this computer only
 * (docs/ade-harness-wants.md, H12; decision D7): the times a session asked you something and how long it waited on
 * you, the turns you stopped and rewound, the turns that ended "Not verified" (H6) and the ones that looked stuck (H7).
 * The Activity view shows this week's against last week's. Nothing leaves the machine.
 *
 * <p>One small file per week, {@code attention/2026-W51.json} under the config folder, rewritten off the FX thread
 * after a change (at most one write queued at a time); files older than {@link #KEEP_WEEKS} weeks are removed. The
 * files are read on the writer thread too, so nothing here touches the disk on the caller's thread: counts added
 * before the read lands are added to what it finds. Thread-safe.
 */
public final class AttentionStats {

    private static final Logger LOG = Logger.getLogger(AttentionStats.class.getName());

    /** The folder under the config folder that holds the weekly files. */
    public static final String FOLDER = "attention";

    /** How many weeks of files are kept; older ones are removed as a week's file is written. */
    static final int KEEP_WEEKS = 26;

    /** What is counted; each is a number of events except {@link #WAITED_MILLIS}. */
    public enum Kind {
        /** A session started waiting on you: a permission, a question, a plan to approve. */
        ASKED("asked"),
        /** How long sessions waited on you, in milliseconds, summed. */
        WAITED_MILLIS("waitedMillis"),
        /** A turn you stopped while it ran. */
        STOPPED("stopped"),
        /** A Rewind to Here that put files (and maybe the conversation) back. */
        REWOUND("rewound"),
        /** A turn that ended "Not verified" (H6). */
        NOT_VERIFIED("notVerified"),
        /** A turn that looked stuck (H7). */
        LOOKS_STUCK("looksStuck");

        /** The key in the week's file. */
        final String key;

        Kind(String key) {
            this.key = key;
        }
    }

    /** One week's counts, {@code week} its key ({@code 2026-W51}). */
    public record Week(String week, Map<Kind, Long> counts) {
        /** No week, nothing counted. */
        public static final Week NONE = new Week("", Map.of());

        public Week {
            counts = Map.copyOf(counts);
        }

        /** The count of {@code kind}, 0 when none. */
        public long get(Kind kind) {
            return counts.getOrDefault(kind, 0L);
        }

        /** Whether anything was counted. */
        public boolean isEmpty() {
            return counts.values().stream().allMatch(v -> v == 0);
        }
    }

    private static final Map<Path, AttentionStats> BY_FOLDER = new ConcurrentHashMap<>();

    /** The stats kept under config folder {@code configDir}: one per folder for the whole process. */
    public static AttentionStats in(Path configDir) {
        return BY_FOLDER.computeIfAbsent(
                configDir.toAbsolutePath().normalize(),
                dir -> new AttentionStats(
                        dir.resolve(FOLDER),
                        Clock.systemDefaultZone(),
                        Executors.newSingleThreadExecutor(
                                Thread.ofVirtual().name("attention-stats").factory())));
    }

    private final Path dir;
    private final Clock clock;
    /** Runs the reads and writes, one after the other, in order: a week's read lands before its first write. */
    private final Executor io;

    private final ObjectMapper mapper = new ObjectMapper();

    /** The weeks known, by key: what the file held (once read) plus what was added since. Guarded by this. */
    private final Map<String, EnumMap<Kind, Long>> weeks = new HashMap<>();
    /** The weeks whose file was read (or found missing). Guarded by this. */
    private final java.util.Set<String> read = new java.util.HashSet<>();
    /** The weeks with a write queued and not yet started. Guarded by this. */
    private final java.util.Set<String> queued = new java.util.HashSet<>();

    /** Stats in {@code dir} (the {@code attention} folder itself), weeks by {@code clock}, the disk on {@code io}. */
    AttentionStats(Path dir, Clock clock, Executor io) {
        this.dir = dir;
        this.clock = clock;
        this.io = io;
        String now = weekOf(today());
        load(now);
        load(previous(now));
    }

    /** Counts one {@code kind} this week. */
    public void add(Kind kind) {
        add(kind, 1);
    }

    /** Adds {@code amount} to this week's {@code kind} (nothing for 0 or less). */
    public void add(Kind kind, long amount) {
        if (amount <= 0) {
            return;
        }
        String week = weekOf(today());
        boolean write;
        synchronized (this) {
            weeks.computeIfAbsent(week, k -> new EnumMap<>(Kind.class)).merge(kind, amount, Long::sum);
            if (!read.contains(week)) {
                load(week); // a week that began while Editora ran: its file, if another instance wrote one
            }
            write = queued.add(week);
        }
        if (write) {
            io.execute(() -> write(week));
        }
    }

    /** This week's counts as known now (the file's once read, plus what was added since). */
    public Week thisWeek() {
        return week(weekOf(today()));
    }

    /** Last week's counts. */
    public Week lastWeek() {
        return week(previous(weekOf(today())));
    }

    /** The counts of week {@code key}. */
    synchronized Week week(String key) {
        EnumMap<Kind, Long> counts = weeks.get(key);
        return new Week(key, counts == null ? Map.of() : counts);
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }

    /** Pure: the ISO week {@code day} falls in, as {@code 2026-W51} (week-based year, so 2027-01-01 is 2026-W53). */
    static String weekOf(LocalDate day) {
        return String.format(
                java.util.Locale.ROOT,
                "%d-W%02d",
                day.get(IsoFields.WEEK_BASED_YEAR),
                day.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR));
    }

    /** Pure: the week before {@code week} ({@code 2026-W01} → {@code 2025-W52}, or W53 in a long year). */
    static String previous(String week) {
        return weekOf(monday(week).minusWeeks(1));
    }

    /** Pure: the Monday of {@code week}; {@link IllegalArgumentException} when it is not a week key. */
    static LocalDate monday(String week) {
        java.util.regex.Matcher m =
                java.util.regex.Pattern.compile("(\\d{4})-W(\\d{2})").matcher(week);
        if (!m.matches()) {
            throw new IllegalArgumentException("Not a week: " + week);
        }
        return LocalDate.of(Integer.parseInt(m.group(1)), 1, 4) // the 4th of January is always in week 1
                .with(IsoFields.WEEK_OF_WEEK_BASED_YEAR, Long.parseLong(m.group(2)))
                .with(java.time.DayOfWeek.MONDAY);
    }

    /** The file of {@code week}. */
    Path fileOf(String week) {
        return dir.resolve(week + ".json");
    }

    /** Reads {@code week}'s file on the writer thread, adding what it holds to what was counted meanwhile. */
    private void load(String week) {
        synchronized (this) {
            if (!read.add(week)) {
                return;
            }
        }
        io.execute(() -> {
            Map<Kind, Long> found = readFile(fileOf(week));
            synchronized (this) {
                EnumMap<Kind, Long> counts = weeks.computeIfAbsent(week, k -> new EnumMap<>(Kind.class));
                found.forEach((kind, n) -> counts.merge(kind, n, Long::sum));
            }
        });
    }

    /** What {@code file} holds; nothing when it is missing or unreadable (logged). */
    private Map<Kind, Long> readFile(Path file) {
        if (!Files.isRegularFile(file)) {
            return Map.of();
        }
        try {
            JsonNode root = mapper.readTree(Files.readString(file, StandardCharsets.UTF_8));
            Map<Kind, Long> out = new EnumMap<>(Kind.class);
            for (Kind kind : Kind.values()) {
                JsonNode n = root == null ? null : root.get(kind.key);
                if (n != null && n.canConvertToLong() && n.asLong() > 0) {
                    out.put(kind, n.asLong());
                }
            }
            return out;
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.WARNING, "Could not read " + file, e);
            return Map.of();
        }
    }

    /** Writes {@code week}'s counts as they are now; then removes the files of weeks too old to keep. */
    private void write(String week) {
        Map<Kind, Long> counts;
        synchronized (this) {
            queued.remove(week);
            EnumMap<Kind, Long> now = weeks.get(week);
            counts = now == null ? Map.of() : new EnumMap<>(now);
        }
        ObjectNode root = mapper.createObjectNode();
        root.put("week", week);
        for (Kind kind : Kind.values()) {
            root.put(kind.key, counts.getOrDefault(kind, 0L));
        }
        try {
            Files.createDirectories(dir);
            AtomicFileWrite.write(fileOf(week), mapper.writeValueAsBytes(root));
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Could not write " + fileOf(week), e);
            return;
        }
        prune(week);
    }

    /** Removes the week files more than {@link #KEEP_WEEKS} weeks before {@code week}. */
    private void prune(String week) {
        LocalDate oldest = monday(week).minusWeeks(KEEP_WEEKS);
        try (DirectoryStream<Path> files = Files.newDirectoryStream(dir, "*-W*.json")) {
            for (Path f : files) {
                String name = f.getFileName().toString();
                String key = name.substring(0, name.length() - ".json".length());
                try {
                    if (monday(key).isBefore(oldest)) {
                        Files.deleteIfExists(f);
                    }
                } catch (IllegalArgumentException | java.time.DateTimeException notOurs) {
                    // another file in the folder: left alone
                }
            }
        } catch (IOException e) {
            LOG.log(Level.FINE, "Could not list " + dir, e);
        }
    }

    /** Waits until the reads and writes queued so far have run (tests). */
    void settle() {
        java.util.concurrent.CompletableFuture<@Nullable Void> done = new java.util.concurrent.CompletableFuture<>();
        io.execute(() -> done.complete(null));
        done.join();
    }
}
