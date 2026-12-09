package com.editora.lsp;

import java.lang.management.ManagementFactory;
import java.time.Duration;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * The machine-wide caps on heavy language servers: how many may run at once, and how many may do their first (cold)
 * index at once. One instance is shared by every window's {@link LspManager} and every headless one an ADE folder's
 * services hold, so five agent worktrees on one Java repository do not start five jdtls together.
 *
 * <p>The numbers come from {@code docs/ade-lsp-memory-2026-12.md} (measured 2026-12-08, G1 on 2026-12-09):
 *
 * <ul>
 *   <li><b>Heavy</b> is jdtls (1.3 GB running, 1.6 GB indexing on G1), and Kotlin and Metals until they are
 *       measured. pyright is heavy on a large project ({@link #LARGE_PYTHON_FILES} Python files or more): the first
 *       workspace-wide request makes it parse every file, and it keeps that memory (1.5 GB on Django, 3.9 GB on Home
 *       Assistant, measured 2026-12-09). It takes a slot but never an index permit: its first diagnostics come in 2–3 s
 *       even five at once. tsserver is heavy once its heap is raised above Node's default
 *       ({@link #heavyWhenRaised}) on a project of {@link #LARGE_TYPESCRIPT_FILES} files or more: it then takes as many slots as its heap fills of the live budget
 *       ({@link #weightOf}), since VS Code's repository holds 7.7 GB of an 8 GB heap. Everything else (lemminx, a
 *       tsserver on Node's default heap, …) is outside the cap and never waits here.
 *   <li><b>Live cap</b>: the most heavy servers, at most 6, whose worst case fits in a quarter of RAM: the cold-index
 *       cap of them indexing, the rest running (a large pyright among them), and one Gradle daemon
 *       ({@link #liveCap}). 1 / 2 / 5 / 6 at 8 / 16 / 32 / 64 GB.
 *   <li><b>Cold indexes at once</b>: 1 below 32 GB or below 8 cores, 3 at 64 GB or more with 16 or more cores, else 2.
 *       Five jdtls indexing together each took 2.2–3.1× longer and gave their first diagnostics 5–9× later; in a
 *       queue the first one is ready in its own 67 s.
 * </ul>
 *
 * <p>The live cap counts slots, not servers: a server takes its weight in slots (1, or a raised tsserver's
 * {@link #weightOf}), and {@link #live()} is the slots taken.
 *
 * <p>A start over a cap waits in one FIFO queue and goes on, on the thread that freed the room, when a server ends
 * (idle eviction, shutdown, a crash) or finishes its cold index. A server shared between windows holds one slot: the
 * slot is the session's, taken by the manager that starts it and given back when the session ends. A waiter that is
 * blocked only on the index limit keeps its live slot reserved, so a later warm restart can pass it only through a
 * slot nobody earlier in the queue could use.
 *
 * <p>A cold index is over when the server has been initialized, has said it is ready and has had no work open for
 * {@link #INDEX_QUIET}, or has said nothing at all for {@link #INDEX_STALL} with work open (an End it never sent).
 *
 * <p>Thread-safe: every change is synchronized on this object, and the starts it lets go on run after the lock is
 * released, on the caller's thread.
 */
final class LspSlots {

    private static final Logger LOG = Logger.getLogger(LspSlots.class.getName());

    static final long GIB = 1L << 30;

    /** The most heavy servers that may run at once on any machine: past it the builds and the CPU are the limit. */
    static final int MAX_LIVE = 6;

    /** How long a server must have had no work open, once ready, for its cold index to count as done. */
    static final Duration INDEX_QUIET = Duration.ofSeconds(3);

    /** How long a ready server with work open may say nothing before that work is taken as over. */
    static final Duration INDEX_STALL = Duration.ofMillis(ServerStatusNarrator.STALL_MILLIS);

    /** The heavy servers, each with the language its waiting line names. */
    private static final Map<String, String> HEAVY =
            Map.of(LspServerRegistry.JAVA_SERVER_ID, "Java", "kotlin", "Kotlin", "scala", "Scala");

    /** The servers that are heavy only on a large project ({@link PythonProjectSize}), with their language. */
    private static final Map<String, String> HEAVY_WHEN_LARGE = Map.of(LspManager.PYTHON_SERVER_ID, "Python");

    /**
     * The servers that are heavy only with a heap raised above Node's default ({@link TypeScriptServer#maxMemory}),
     * with their language.
     */
    private static final Map<String, String> HEAVY_WHEN_RAISED = Map.of(TypeScriptServer.SERVER_ID, "TypeScript");

    /**
     * How many Python files make pyright count as heavy. Its workspace-wide parse holds about 1 GB at this size, 1.5 GB
     * on Django (2,900 files) and 3.9 GB on Home Assistant (21,000); with only a file open it stays near 0.5 GB.
     */
    static final int LARGE_PYTHON_FILES = 2_000;

    /**
     * How many TypeScript / JavaScript files make a tsserver with a raised heap count as heavy
     * ({@link TypeScriptProjectSize}). At about 0.56 MB a file over a 0.35 GB base (Playwright's 1,422 files held 1.15
     * GB, VS Code's 12,622 held 7.5 GB) the program fills one slot's worth near this size; a smaller project never
     * fills the heap it was given.
     */
    static final int LARGE_TYPESCRIPT_FILES = 2_000;

    /** Why a start does not go on now. */
    enum Wait {
        /** It goes on: a slot (and an index permit, when cold) is its own. */
        NONE,
        /** Every live slot is taken. */
        SLOT,
        /** A slot is free, but as many servers as may are doing their first index. */
        INDEX
    }

    /** Runs {@code task} once, {@code delayNanos} from now. */
    @FunctionalInterface
    interface Scheduler {
        void schedule(Runnable task, long delayNanos);
    }

    /** Whether {@code serverId} counts against the caps on any project. Pure. */
    static boolean heavy(String serverId) {
        return HEAVY.containsKey(serverId);
    }

    /** Whether {@code serverId} counts against the caps on a large project only (pyright). Pure. */
    static boolean heavyWhenLarge(String serverId) {
        return HEAVY_WHEN_LARGE.containsKey(serverId);
    }

    /** Whether {@code serverId} counts against the caps only with a raised heap (tsserver). Pure. */
    static boolean heavyWhenRaised(String serverId) {
        return HEAVY_WHEN_RAISED.containsKey(serverId);
    }

    /**
     * Whether a {@code serverId} server may hold or wait for a slot: {@link #heavy}, {@link #heavyWhenLarge} or
     * {@link #heavyWhenRaised}. Pure.
     */
    static boolean mayBeHeavy(String serverId) {
        return heavy(serverId) || heavyWhenLarge(serverId) || heavyWhenRaised(serverId);
    }

    /**
     * The language a heavy server's waiting line names ("Java", "Python", "TypeScript"), or the server id for any
     * other. Pure.
     */
    static String languageName(String serverId) {
        String name = HEAVY.get(serverId);
        if (name == null) {
            name = HEAVY_WHEN_LARGE.get(serverId);
        }
        return name != null ? name : HEAVY_WHEN_RAISED.getOrDefault(serverId, serverId);
    }

    /**
     * The RAM a machine is sold with, in GiB: what the OS reports, rounded up to a multiple of 4 GiB. A 16 GB laptop
     * reports 15.3–15.9 GiB (firmware and the integrated GPU keep the rest), and the plain formula would give it the
     * 8 GB tier's one slot. Unknown (0 or less) reads as 16. Pure.
     */
    static long nominalGib(long ramBytes) {
        if (ramBytes <= 0) {
            return 16;
        }
        long step = 4 * GIB;
        return (ramBytes + step - 1) / step * 4;
    }

    /**
     * What one heavy server is budgeted while it runs, in MiB: on G1 a jdtls settles at 1.1–1.2 GB after a cold index
     * and at 1.0–1.1 GB after a warm restart. A large pyright never takes an index permit, so the worst case counts it
     * here too, though after a workspace-wide request it can hold more (1.5 GB on Django, 3.3–3.9 GB on Home
     * Assistant): its slot bounds how many there are, not what each holds.
     */
    static final long RUNNING_MIB = 1300;

    /**
     * What one jdtls is budgeted while it does its cold index, in MiB: on G1 it peaked at 1.2–1.6 GB, most often
     * 1.3–1.4. ParallelGC filled its 2 GB cap (1.9–2.0 GB), which was the old 2.0 GB budget. Measured 2026-12-09;
     * {@link JavaServerEnvironment#OPTIONS} chooses G1.
     */
    static final long INDEXING_MIB = 1600;

    /** The one Gradle daemon jdtls's Gradle import leaves running on the machine, in MiB (540–700 MB). */
    static final long GRADLE_MIB = 700;

    /**
     * How many heavy servers may run at once: the most, from 1 to {@link #MAX_LIVE}, whose worst case fits in a quarter
     * of RAM — as many of them indexing as {@link #coldIndexCap} lets ({@link #INDEXING_MIB} each), the rest running
     * ({@link #RUNNING_MIB}), plus one Gradle daemon. jdtls, Kotlin, Metals and a large pyright share these slots.
     * 1 / 2 / 5 / 6 at 8 / 16 / 32 / 64 GB. Pure.
     */
    static int liveCap(long ramBytes, int cores) {
        long budget = budgetMib(ramBytes);
        int indexing = indexingAtOnce(ramBytes, cores);
        int cap = 1;
        for (int n = 2; n <= MAX_LIVE; n++) {
            int cold = Math.min(n, indexing);
            if ((n - cold) * RUNNING_MIB + cold * INDEXING_MIB + GRADLE_MIB > budget) {
                break;
            }
            cap = n;
        }
        return cap;
    }

    /**
     * How many heavy servers may do their first index at once: 1 below 32 GB or below 8 cores, 3 at 64 GB or more with
     * 16 or more cores, else 2; never more than {@link #liveCap}. {@code cores} counts hardware threads, as
     * {@link Runtime#availableProcessors()} does. Pure.
     */
    static int coldIndexCap(long ramBytes, int cores) {
        return Math.min(indexingAtOnce(ramBytes, cores), liveCap(ramBytes, cores));
    }

    /** The memory the live cap shares out, in MiB: a quarter of the RAM the machine is sold with. Pure. */
    static long budgetMib(long ramBytes) {
        return nominalGib(ramBytes) * 1024 / 4;
    }

    /**
     * How many slots a server whose heap may grow to {@code heapMib} takes, out of {@code liveCap} slots sharing
     * {@code budgetMib}: its share of the budget, rounded up, from 1 to the whole cap (so it can always start,
     * alone). An 8 GB tsserver takes 3 of 6 slots at 64 GB, all 5 at 32 GB and both at 16 GB. Pure.
     */
    static int weightOf(long heapMib, int liveCap, long budgetMib) {
        if (heapMib <= 0 || budgetMib <= 0 || liveCap <= 1) {
            return 1;
        }
        double share = Math.ceil((double) heapMib * liveCap / budgetMib);
        return (int) Math.clamp(share, 1, liveCap);
    }

    /** {@link #coldIndexCap} before the live cap bounds it. */
    private static int indexingAtOnce(long ramBytes, int cores) {
        long gib = nominalGib(ramBytes);
        if (gib < 32 || cores < 8) {
            return 1;
        }
        return gib >= 64 && cores >= 16 ? 3 : 2;
    }

    /** The slots for this machine's RAM and cores, with {@code clock} (nanoseconds) and {@code scheduler}. */
    static LspSlots forMachine(long ramBytes, int cores, LongSupplier clock, Scheduler scheduler) {
        return new LspSlots(
                liveCap(ramBytes, cores), coldIndexCap(ramBytes, cores), budgetMib(ramBytes), clock, scheduler);
    }

    /** Slots that never make anyone wait (tests that are not about the caps). */
    static LspSlots unlimited() {
        return new LspSlots(
                Integer.MAX_VALUE, Integer.MAX_VALUE, Long.MAX_VALUE, System::nanoTime, (task, delay) -> {});
    }

    /** The one instance for this process, made at the first heavy server's start (never at launch). */
    static LspSlots machine() {
        return Machine.SLOTS;
    }

    private static final class Machine {
        private static final ScheduledExecutorService TIMER = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "lsp-slots");
            t.setDaemon(true);
            return t;
        });

        static final LspSlots SLOTS = forMachine(
                totalMemory(),
                Runtime.getRuntime().availableProcessors(),
                System::nanoTime,
                (task, delay) -> TIMER.schedule(task, delay, TimeUnit.NANOSECONDS));
    }

    /** This machine's memory in bytes (a container's limit inside one); 0 when it cannot be read. */
    static long totalMemory() {
        try {
            if (ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean os) {
                return os.getTotalMemorySize();
            }
        } catch (RuntimeException | LinkageError e) {
            LOG.log(Level.FINE, "could not read the machine's memory size", e);
        }
        return 0;
    }

    /** One server's claim: queued, or holding a slot (and an index permit while its cold index runs). */
    private static final class Ticket {
        final Object owner;
        final String serverId;
        /** The slots it takes (or keeps while it waits): 1, or a raised tsserver's {@link #weightOf}. */
        int weight = 1;

        boolean cold;
        Runnable resume = () -> {};
        boolean admitted;
        boolean indexing;
        long lastActivity;
        long settledSince = -1;
        /** When the one live check of its index runs, or -1: a check scheduled for another time is stale. */
        long checkAt = -1;

        Ticket(Object owner, String serverId) {
            this.owner = owner;
            this.serverId = serverId;
        }
    }

    private final int liveCap;
    private final int indexCap;
    private final long budgetMib;
    private final LongSupplier clock;
    private final Scheduler scheduler;

    private final Map<Object, Ticket> tickets = new IdentityHashMap<>();
    private final Set<Ticket> queue = new LinkedHashSet<>();
    private int live;
    private int indexing;

    /** Caps whose slots stand for a running jdtls each ({@link #RUNNING_MIB}): a test's, or one that never waits. */
    LspSlots(int liveCap, int indexCap, LongSupplier clock, Scheduler scheduler) {
        this(liveCap, indexCap, (long) liveCap * RUNNING_MIB, clock, scheduler);
    }

    LspSlots(int liveCap, int indexCap, long budgetMib, LongSupplier clock, Scheduler scheduler) {
        this.liveCap = Math.max(1, liveCap);
        this.indexCap = Math.max(1, Math.min(indexCap, this.liveCap));
        this.budgetMib = budgetMib;
        this.clock = clock;
        this.scheduler = scheduler;
    }

    int liveCap() {
        return liveCap;
    }

    int indexCap() {
        return indexCap;
    }

    /** How many slots a server with a heap of up to {@code heapMib} takes here ({@link #weightOf}). */
    int weightFor(long heapMib) {
        return weightOf(heapMib, liveCap, budgetMib);
    }

    /** Slots taken now by heavy servers holding them (a raised tsserver takes several). */
    synchronized int live() {
        return live;
    }

    /** Heavy servers doing their first index now. */
    synchronized int indexing() {
        return indexing;
    }

    /** The owners waiting, first in line first. */
    synchronized List<Object> queued() {
        return queue.stream().map(t -> t.owner).toList();
    }

    /** Whether {@code owner} holds a slot. */
    synchronized boolean admitted(Object owner) {
        Ticket t = tickets.get(owner);
        return t != null && t.admitted;
    }

    /** Why {@code owner} waits, or {@link Wait#NONE} when it does not (it holds a slot, or never asked). */
    synchronized Wait waiting(Object owner) {
        Ticket t = tickets.get(owner);
        return t == null || !queue.contains(t) ? Wait.NONE : reason(t);
    }

    /** Whether a start waits for a live slot: an idle heavy server is then worth stopping at once. */
    synchronized boolean waitingForSlot() {
        return queue.stream().anyMatch(t -> reason(t) == Wait.SLOT);
    }

    /**
     * Asks for a slot for {@code owner}, a {@code serverId} server; {@code cold} when it will index from scratch. Returns
     * {@link Wait#NONE} when the start may go on now (asking again once admitted says so too, so a start that waited
     * can simply run again). Otherwise the start waits in line, and {@code resume} runs once it is admitted, on the
     * thread that freed the room; the start then asks again.
     */
    Wait admit(Object owner, String serverId, boolean cold, Runnable resume) {
        return admit(owner, serverId, cold, 1, resume);
    }

    /**
     * As {@link #admit(Object, String, boolean, Runnable)}, for a server that takes {@code weight} slots (from 1 to the
     * live cap; see {@link #weightFor}).
     */
    Wait admit(Object owner, String serverId, boolean cold, int weight, Runnable resume) {
        List<Ticket> started;
        Wait wait;
        synchronized (this) {
            Ticket t = tickets.get(owner);
            if (t != null && t.admitted) {
                return Wait.NONE;
            }
            if (t == null) {
                t = new Ticket(owner, serverId);
                tickets.put(owner, t);
            }
            t.cold = cold;
            t.weight = Math.clamp(weight, 1, liveCap);
            t.resume = resume;
            queue.add(t);
            started = pump();
            if (started.remove(t)) {
                wait = Wait.NONE; // it goes on here, not through its resume
            } else {
                wait = reason(t);
            }
        }
        resume(started);
        return wait;
    }

    /**
     * {@code owner}'s server said something ({@code initialized}: it has answered {@code initialize}; {@code working}:
     * it is importing or has work open). While its cold index holds a permit, this is how the end of that index is
     * found (see the class comment).
     */
    void activity(Object owner, boolean initialized, boolean working) {
        long delay;
        long at;
        synchronized (this) {
            Ticket t = tickets.get(owner);
            if (t == null || !t.indexing || !initialized) {
                return; // before the handshake is done its own timeout ends a server that says nothing
            }
            long now = clock.getAsLong();
            if (working) {
                t.settledSince = -1;
                t.lastActivity = now;
            } else if (t.settledSince < 0) {
                t.settledSince = now;
            }
            at = dueAt(t);
            if (t.checkAt >= 0 && t.checkAt <= at) {
                return; // a check comes first, and re-arms itself for the later deadline
            }
            t.checkAt = at;
            delay = Math.max(0, at - now);
        }
        scheduler.schedule(() -> check(owner, at), delay);
    }

    /** {@code owner}'s cold index is over: its permit goes to the next in line. */
    void indexDone(Object owner) {
        List<Ticket> started;
        synchronized (this) {
            Ticket t = tickets.get(owner);
            if (t == null || !t.indexing) {
                return;
            }
            t.indexing = false;
            indexing--;
            started = pump();
        }
        resume(started);
    }

    /** {@code owner}'s server has ended, or will never start: its slot, permit or place in line goes. Idempotent. */
    void released(Object owner) {
        List<Ticket> started;
        synchronized (this) {
            Ticket t = tickets.remove(owner);
            if (t == null) {
                return;
            }
            queue.remove(t);
            if (t.admitted) {
                live -= t.weight;
            }
            if (t.indexing) {
                indexing--;
            }
            started = pump();
        }
        resume(started);
    }

    private void check(Object owner, long scheduledFor) {
        boolean done;
        long delay = 0;
        long due;
        synchronized (this) {
            Ticket t = tickets.get(owner);
            if (t == null || !t.indexing || t.checkAt != scheduledFor) {
                return; // gone, done, or a check for an earlier deadline took over
            }
            due = dueAt(t);
            long now = clock.getAsLong();
            done = now >= due;
            if (done) {
                t.checkAt = -1;
            } else {
                t.checkAt = due;
                delay = due - now;
            }
        }
        if (done) {
            indexDone(owner);
        } else {
            scheduler.schedule(() -> check(owner, due), delay);
        }
    }

    /** When {@code t}'s index counts as over if nothing changes: after the quiet once settled, else after the stall. */
    private long dueAt(Ticket t) {
        return t.settledSince >= 0 ? t.settledSince + INDEX_QUIET.toNanos() : t.lastActivity + INDEX_STALL.toNanos();
    }

    private Wait reason(Ticket t) {
        if (live + t.weight > liveCap) {
            return Wait.SLOT;
        }
        int ahead = 0; // the slots kept for waiters before it that are blocked on the index limit
        for (Ticket q : queue) {
            if (q == t) {
                break;
            }
            ahead += q.weight;
        }
        if (live + ahead + t.weight > liveCap) {
            return Wait.SLOT;
        }
        return t.cold && indexing >= indexCap ? Wait.INDEX : Wait.SLOT;
    }

    /** Admits every waiter that fits, in order; returns them. Caller holds the lock. */
    private List<Ticket> pump() {
        List<Ticket> started = new ArrayList<>();
        int freeLive = liveCap - live;
        int freeIndex = indexCap - indexing;
        for (var it = queue.iterator(); it.hasNext(); ) {
            Ticket t = it.next();
            if (t.weight > freeLive) {
                break; // first come, first served: a later, smaller server does not pass a larger one
            }
            freeLive -= t.weight; // its slots: taken now, or kept for it while it waits for an index permit
            if (t.cold && freeIndex <= 0) {
                continue;
            }
            it.remove();
            t.admitted = true;
            live += t.weight;
            if (t.cold) {
                t.indexing = true;
                indexing++;
                freeIndex--;
                t.lastActivity = clock.getAsLong();
            }
            started.add(t);
        }
        return started;
    }

    private static void resume(List<Ticket> started) {
        for (Ticket t : started) {
            try {
                t.resume.run();
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, t.serverId + ": resuming a start that waited for a slot failed", e);
            }
        }
    }
}
