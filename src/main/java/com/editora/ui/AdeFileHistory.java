package com.editora.ui;

import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import com.editora.editops.LineEndings;
import com.editora.history.HistoryRevision;
import org.jspecify.annotations.Nullable;

import static com.editora.i18n.Messages.tr;

/**
 * A file's history by turn (T3 of docs/ade-ide-tools.md), the pure part: the points of the Diff pane's History strip,
 * oldest first. "Before the session" is the file before the first turn that changed it, each such turn is the file as
 * that turn left it, "changed outside" is a version someone else wrote between two turns (or after the last), and
 * "now" is the file now.
 *
 * <ul>
 *   <li>A turn's text before it comes from the chat's change sets, else from Local History's version from before that
 *       turn ({@link AdeRewind#pick}), as Rewind to here finds it.
 *   <li>The text a turn left is its end checkpoint's (H4), else the first version after it whose hash is the one the
 *       agent left the file with ({@link
 *       AgentRewindBook.Mark#after}): a Local History copy saved after the turn, the next turn's text before it, or
 *       the file now. With no hash (it could not be read), the first version after it is taken as the turn's. Every
 *       version after the turn that differs from the point before it is "changed outside": a restore back to the
 *       turn's text keeps the versions it replaced on the strip.
 *   <li>Local History copies saved while a turn ran are the agent's own (the copy before its first write) and are not
 *       points. Two versions in a row with the same text are one point.
 * </ul>
 */
final class AdeFileHistory {

    /** The most Local History copies between the session's turns that are read for "changed outside" points. */
    static final int MAX_SAVED = 50;

    private AdeFileHistory() {}

    /** What a point of the strip is. */
    enum Kind {
        /** The file before the first turn that changed it. */
        BEFORE,
        /** The file as a turn left it. */
        TURN,
        /** A version written outside the session, between two of its turns or after the last. */
        OUTSIDE,
        /** The file now. */
        NOW
    }

    /**
     * One point: what it is, the turn it belongs to (BEFORE: the first turn; TURN: its own; OUTSIDE: the turn before
     * it; NOW: 0), when it was (epoch millis; 0 when unknown), its text (null: kept by neither the change sets nor Local
     * History), and whether the file existed then (false: before a turn that created it, or gone now).
     */
    record Point(Kind kind, int turn, long at, @Nullable String text, boolean exists) {}

    /**
     * One turn that changed the file, as the rewind book and the change sets know it: its prompt turn, when it ran,
     * whether it created the file, its text before the turn ({@code beforeKnown}: the change sets keep it; null text
     * there means the turn created it), the hash the agent left the file with (null: unknown), and the text the turn's
     * end checkpoint holds (H4 of docs/ade-harness-wants.md; null: none, or no repository).
     */
    record TurnIn(
            int turn,
            long startedAt,
            long endedAt,
            boolean created,
            boolean beforeKnown,
            @Nullable String before,
            @Nullable Long after,
            @Nullable String atEnd) {

        /** A turn with no end checkpoint. */
        TurnIn(
                int turn,
                long startedAt,
                long endedAt,
                boolean created,
                boolean beforeKnown,
                @Nullable String before,
                @Nullable Long after) {
            this(turn, startedAt, endedAt, created, beforeKnown, before, after, null);
        }
    }

    /** A Local History copy of the file and its text. */
    record Saved(HistoryRevision revision, String text) {}

    /** Local History for the History strip: the window's store. FX thread unless said. */
    interface Store {
        /** The file's Local History copies, under {@code folder}'s project. */
        List<HistoryRevision> revisions(@Nullable Path folder, Path file);

        /** A copy's text, or null when it cannot be read; completes on any thread. */
        CompletableFuture<@Nullable String> text(HistoryRevision revision);

        /**
         * Files {@code text}, what {@code file} holds before a restore, as a Local History copy under {@code folder}'s
         * project; {@code done} gets whether it is kept (or was rightly skipped), on the FX thread.
         */
        void copy(@Nullable Path folder, Path file, String text, Consumer<Boolean> done);

        /** No Local History: no copies, and a copy is skipped as kept. */
        Store NONE = new Store() {
            @Override
            public List<HistoryRevision> revisions(@Nullable Path folder, Path file) {
                return List.of();
            }

            @Override
            public CompletableFuture<@Nullable String> text(HistoryRevision revision) {
                return CompletableFuture.completedFuture(null);
            }

            @Override
            public void copy(@Nullable Path folder, Path file, String text, Consumer<Boolean> done) {
                done.accept(true);
            }
        };
    }

    /**
     * The Local History copies whose text the strip needs, of {@code revisions}: the version from before each turn
     * whose text the change sets do not keep, and the newest {@link #MAX_SAVED} saved after the first turn began and
     * while no turn ran. Pure.
     */
    static List<HistoryRevision> wanted(List<TurnIn> turns, List<HistoryRevision> revisions) {
        Set<HistoryRevision> out = new LinkedHashSet<>();
        if (turns.isEmpty()) {
            return List.of();
        }
        for (TurnIn t : turns) {
            if (!t.beforeKnown() && !t.created()) {
                HistoryRevision picked = AdeRewind.pick(revisions, t.startedAt(), t.endedAt());
                if (picked != null) {
                    out.add(picked);
                }
            }
        }
        List<HistoryRevision> between = revisions.stream()
                .filter(r -> r.timestamp() > turns.getFirst().startedAt() && !during(turns, r.timestamp()))
                .sorted(Comparator.comparingLong(HistoryRevision::timestamp).reversed())
                .limit(MAX_SAVED)
                .toList();
        out.addAll(between);
        return List.copyOf(out);
    }

    /** Whether {@code at} falls while one of {@code turns} ran. */
    private static boolean during(List<TurnIn> turns, long at) {
        for (TurnIn t : turns) {
            if (at >= t.startedAt() && at <= t.endedAt()) {
                return true;
            }
        }
        return false;
    }

    /**
     * The strip's points, oldest first, from the turns that changed the file (oldest first), the Local History copies
     * read ({@link #wanted}) and the file's text now (null: gone). None without a turn. Pure.
     */
    static List<Point> points(List<TurnIn> turns, List<Saved> saved, @Nullable String now) {
        if (turns.isEmpty()) {
            return List.of();
        }
        List<HistoryRevision> revisions = saved.stream().map(Saved::revision).toList();
        List<Point> out = new ArrayList<>();
        TurnIn first = turns.getFirst();
        out.add(new Point(
                Kind.BEFORE, first.turn(), first.startedAt(), before(first, saved, revisions), !first.created()));
        for (int i = 0; i < turns.size(); i++) {
            TurnIn t = turns.get(i);
            TurnIn next = i + 1 < turns.size() ? turns.get(i + 1) : null;
            // The versions after the turn, in time: copies saved before the next turn (or since), then the next turn's
            // text before it, or the file now.
            List<Point> after = new ArrayList<>();
            for (Saved s : saved.stream()
                    .filter(s -> s.revision().timestamp() > t.endedAt()
                            && (next == null || s.revision().timestamp() < next.startedAt())
                            && !during(turns, s.revision().timestamp()))
                    .sorted(Comparator.comparingLong(s -> s.revision().timestamp()))
                    .toList()) {
                after.add(new Point(Kind.OUTSIDE, t.turn(), s.revision().timestamp(), s.text(), true));
            }
            Point end = next != null
                    ? new Point(
                            Kind.OUTSIDE,
                            t.turn(),
                            next.startedAt(),
                            next.created() ? "" : before(next, saved, revisions),
                            !next.created())
                    : new Point(Kind.NOW, 0, 0, now == null ? "" : now, now != null);
            after.add(end);
            // The version the turn left: its end checkpoint's, else the first one after it with the hash the agent
            // left; with no hash, the first one after it.
            Long hash = t.after();
            String atEnd = t.atEnd();
            Point left = atEnd != null && (hash == null || AgentRewindBook.hash(atEnd) == hash)
                    ? new Point(Kind.TURN, t.turn(), t.endedAt(), atEnd, true)
                    : hash == null ? after.getFirst() : null;
            for (int k = 0; hash != null && left == null && k < after.size(); k++) {
                Point p = after.get(k);
                if (p.exists() && p.text() != null && AgentRewindBook.hash(p.text()) == hash) {
                    left = p;
                }
            }
            out.add(
                    left != null
                            ? new Point(Kind.TURN, t.turn(), t.endedAt(), left.text(), left.exists())
                            : new Point(Kind.TURN, t.turn(), t.endedAt(), null, true));
            // Every version after it, in time: one that differs from the point before it was changed outside (a
            // copy that still holds the turn's text is the turn's own).
            for (Point p : after) {
                if (p.kind() == Kind.NOW) {
                    break; // the file now is the last point, always
                }
                if (p.text() != null && !same(out.getLast(), p)) { // an unknown text is no version to show
                    out.add(p);
                }
            }
        }
        out.add(new Point(Kind.NOW, 0, 0, now == null ? "" : now, now != null));
        return List.copyOf(out);
    }

    /** {@code t}'s text before it: the change sets', else Local History's from before it; null when neither. */
    private static @Nullable String before(TurnIn t, List<Saved> saved, List<HistoryRevision> revisions) {
        if (t.created()) {
            return "";
        }
        if (t.beforeKnown()) {
            return t.before() == null ? "" : t.before();
        }
        HistoryRevision picked = AdeRewind.pick(revisions, t.startedAt(), t.endedAt());
        if (picked == null) {
            return null;
        }
        for (Saved s : saved) {
            if (s.revision().equals(picked)) {
                return s.text();
            }
        }
        return null;
    }

    /** Whether two points hold the same file: both gone, or both there with the same text (line endings aside). */
    static boolean same(Point a, Point b) {
        if (a.exists() != b.exists()) {
            return false;
        }
        if (!a.exists()) {
            return true;
        }
        return a.text() != null
                && b.text() != null
                && LineEndings.toLf(a.text()).equals(LineEndings.toLf(b.text()));
    }

    /** A point's name on the strip: "Before the session", "Turn 3", "Changed outside", "Now". Pure. */
    static String label(Point p) {
        return switch (p.kind()) {
            case BEFORE -> tr("ade.fileHistory.before");
            case TURN -> tr("ade.fileHistory.turn", p.turn());
            case OUTSIDE -> tr("ade.fileHistory.outside");
            case NOW -> tr("ade.fileHistory.now");
        };
    }

    /** A point's tooltip: when it was, and whether its text is kept or the file existed. Pure. */
    static String tip(Point p) {
        String when = p.at() > 0 ? time(p.at()) : "";
        String state = p.text() == null
                ? tr("ade.fileHistory.notKept")
                : !p.exists() ? tr(p.kind() == Kind.NOW ? "ade.fileHistory.gone" : "ade.fileHistory.noFile") : "";
        String head = switch (p.kind()) {
            case BEFORE -> tr("ade.fileHistory.tip.before", p.turn());
            case TURN -> tr("ade.fileHistory.tip.turn", p.turn(), when);
            case OUTSIDE -> tr("ade.fileHistory.tip.outside", p.turn(), when);
            case NOW -> tr("ade.fileHistory.tip.now");
        };
        return state.isEmpty() ? head : head + "\n" + state;
    }

    /** {@code millis} as the wall clock's "HH:mm:ss". */
    static String time(long millis) {
        return DateTimeFormatter.ofPattern("HH:mm:ss")
                .format(LocalTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault()));
    }

    /**
     * Why {@code p} cannot be restored over the file now ({@code now}), or null when it can: the file now, a version
     * not kept, one from before the file existed, the file gone, or the same text. Pure.
     */
    static @Nullable String refusal(Point p, Point now, String name) {
        if (p.kind() == Kind.NOW) {
            return tr("ade.fileHistory.restore.isNow");
        }
        if (p.text() == null) {
            return tr("ade.fileHistory.restore.notKept");
        }
        if (!p.exists()) {
            return tr("ade.fileHistory.restore.noFile", name);
        }
        if (!now.exists()) {
            return tr("ade.fileHistory.restore.gone", name);
        }
        if (same(p, now)) {
            return tr("ade.fileHistory.restore.same", name);
        }
        return null;
    }

    /**
     * The one line the agent's next prompt carries after the user restored {@code file} to {@code p} (decision D3 of
     * docs/ade-ide-tools.md), so it does not put its own version back from memory. {@code file} is named from
     * {@code root} when inside it. Pure.
     */
    static String agentNote(Point p, Path file, @Nullable Path root) {
        String name = AdeRewind.shown(file, root);
        return switch (p.kind()) {
            case BEFORE -> tr("ade.fileHistory.agent.before", name, p.turn());
            case TURN -> tr("ade.fileHistory.agent.turn", name, p.turn());
            default -> tr("ade.fileHistory.agent.outside", name, p.turn());
        };
    }
}
